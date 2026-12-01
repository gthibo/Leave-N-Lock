package io.github.gthibo.leavenlock.domain

import io.github.gthibo.leavenlock.data.bluelink.BlueLinkProvider
import io.github.gthibo.leavenlock.data.bluelink.model.CommandResult
import io.github.gthibo.leavenlock.data.settings.RunMode
import io.github.gthibo.leavenlock.data.settings.SettingsRepository
import io.github.gthibo.leavenlock.domain.detection.DetectionEvent
import io.github.gthibo.leavenlock.domain.detection.DetectionState
import io.github.gthibo.leavenlock.domain.detection.LockStateMachine
import io.github.gthibo.leavenlock.domain.usecase.LockDecision
import io.github.gthibo.leavenlock.domain.usecase.LockPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Snapshot the UI observes. */
data class AutoLockUiState(
    val detection: DetectionState = DetectionState.IDLE,
    val graceRemaining: Int = 0,
    val lastLockAtEpochMs: Long? = null,
    val statusSummary: String? = null,
    /** Why the run ended [DetectionState.NOT_LOCKED], in a few words ("vehicle status too old"). */
    val skipReason: String? = null,
)

/**
 * Single source of truth for a lock attempt. Owns timers + side effects; delegates
 * transition logic to [LockStateMachine] and the lock/skip decision to [LockPolicy].
 *
 * Called from the Bluetooth receiver, activity-recognition callbacks, and the UI.
 */
@Singleton
class AutoLockController @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val settingsRepo: SettingsRepository,
    private val provider: BlueLinkProvider,
    private val locationHelper: io.github.gthibo.leavenlock.data.location.LocationHelper,
    private val statusCache: io.github.gthibo.leavenlock.data.status.StatusCache,
    private val log: ActivityLog,
) {
    internal var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal var clock: () -> Long = { System.currentTimeMillis() }
    private val mutex = Mutex()
    // Localised words for the notification status line.
    private val summaryLabels get() = StatusSummary.Labels.from(appContext)

    private val _state = MutableStateFlow(AutoLockUiState())
    val state: StateFlow<AutoLockUiState> = _state

    private var machine: LockStateMachine? = null
    private var runJob: Job? = null
    private var parkedJob: Job? = null

    @Volatile private var skipGrace = false
    // Set when a walk-away signal (Activity Recognition or geofence) confirms you left the car.
    @Volatile private var walkAwayConfirmed = false
    // Groups this run's Activity log lines (Home shows one row per run). Null between runs.
    @Volatile private var runId: Long? = null

    /** A step of the current run. [outcome] marks the line that says how the run ended. */
    private fun note(
        level: LogLevel,
        message: String,
        outcome: Boolean = false,
        id: Long? = runId,
        headline: String? = null,
        detail: String? = null,
    ) = log.add(level, message, runId = id, outcome = outcome, headline = headline, detail = detail)

    /** A reason as a short detail: first letter capitalised, no trailing period. */
    private fun asDetail(reason: String) = reason.trimEnd('.').replaceFirstChar { it.uppercase() }

    /** Bluetooth, geofence or manual trigger: begin an evaluation. */
    fun onTriggerFired(trigger: RunTrigger = RunTrigger.MANUAL) {
        runJob?.cancel()
        runJob = scope.launch { runEvaluation(trigger) }
    }

    /** Skip the remaining grace period and lock immediately (notification "Lock now"). */
    fun lockNow() {
        skipGrace = true
        if (runJob?.isActive != true) onTriggerFired(RunTrigger.LOCK_NOW)
    }

    fun onWalkingConfirmed() = scope.launch {
        // Say why a run went ahead (the geofence logs its own line); once per run, only mid-run.
        if (_state.value.detection == DetectionState.CONFIRMING && !walkAwayConfirmed) {
            note(LogLevel.INFO, "Walking detected — confirmed you left.")
        }
        walkAwayConfirmed = true
        machine?.let { advance(it.next(_state.value.detection, DetectionEvent.WalkingConfirmed)) }
    }

    fun onMovedBeyondGeofence() = scope.launch {
        walkAwayConfirmed = true
        machine?.let { advance(it.next(_state.value.detection, DetectionEvent.MovedBeyondGeofence)) }
    }

    /**
     * Stops any running evaluation. With a [reason], a run that was actually in progress gets a
     * log line ("<reason> — auto-lock cancelled."), so it doesn't just vanish from the log.
     */
    fun cancel(reason: String? = null) {
        val wasRunning = runJob?.isActive == true
        val id = runId // read before cancelling: the run clears it as it ends
        runJob?.cancel()
        // Car Bluetooth reconnected (or the user cancelled): this wasn't a parking spot.
        parkedJob?.cancel()
        if (wasRunning && reason != null) {
            note(
                LogLevel.INFO, "$reason — auto-lock cancelled.", outcome = true, id = id,
                headline = "Cancelled", detail = reason,
            )
        }
        machine?.let { advance(it.next(_state.value.detection, DetectionEvent.UserCancelled)) }
        _state.value = _state.value.copy(detection = DetectionState.ABORTED, graceRemaining = 0)
    }

    /** Saves where the car parked (phone location at car Bluetooth disconnect). Never throws. */
    private suspend fun rememberParkedSpot(id: Long?) {
        // Runs beside the evaluation and can outlast it, so it logs under the run it started in.
        fun note(level: LogLevel, message: String) = log.add(level, message, runId = id)
        try {
            if (!locationHelper.hasPreciseLocation()) {
                note(
                    LogLevel.WARN,
                    "Location is set to approximate, so the parked spot may be far off. " +
                        "Turn on \"Use precise location\" for LEAVE/LOCK.",
                )
            }
            val place = locationHelper.currentParkedPlace()
            if (place != null) {
                settingsRepo.update { it.copy(parkedLabel = place.label, parkedLat = place.lat, parkedLng = place.lng) }
                place.label?.let { note(LogLevel.INFO, "Parked near $it.") }
            } else {
                // Usually background location ("Allow all the time") is missing. Clear the old
                // spot so the status card doesn't point at where the car used to be.
                settingsRepo.update { it.copy(parkedLabel = null, parkedLat = null, parkedLng = null) }
                note(
                    LogLevel.WARN,
                    "Couldn't get your location, so the parked spot wasn't saved. " +
                        "Check that location is set to \"Allow all the time\".",
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            note(LogLevel.WARN, "Couldn't save the parked spot (${e.javaClass.simpleName}).")
        }
    }

    /** Manual "run now" for testing from the UI. */
    fun runNow() = onTriggerFired(RunTrigger.MANUAL)

    private suspend fun runEvaluation(trigger: RunTrigger) = mutex.withLock {
        val id = clock()
        runId = id
        try {
        skipGrace = false
        walkAwayConfirmed = false
        note(LogLevel.INFO, trigger.message)
        val settings = settingsRepo.settings.first()
        if (settings.vehicleId == null) {
            note(
                LogLevel.WARN, "No car selected, so nothing was locked. Pick one in Settings.", outcome = true,
                headline = "Not locked", detail = "No car selected",
            )
            return
        }
        // Demo mode reads and "locks" a fake car; say so, or the log reads like a real run.
        if (settings.demoMode) {
            note(LogLevel.INFO, "Demo mode is on: using a simulated car, not your real one.")
        }
        // Respect the optional active-hours schedule.
        val nowMinutes = java.util.Calendar.getInstance().let {
            it.timeInMillis = clock()
            it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE)
        }
        if (!settings.isWithinSchedule(nowMinutes)) {
            notLocked("outside active hours")
            note(
                LogLevel.INFO, "Outside active hours — not locking.", outcome = true,
                headline = "Not locked", detail = "Outside active hours",
            )
            return
        }
        // Optionally remember where the car parked. Runs beside the evaluation: it can wait up to
        // ~20 s for a GPS fix, which must not hold up the confirm window or the lock.
        if (settings.rememberParkedLocation) {
            parkedJob?.cancel()
            parkedJob = scope.launch { rememberParkedSpot(id) }
        }
        // "Require walk-away confirmation" with both signals off: nothing can confirm, and locking
        // on Bluetooth alone is exactly what the setting rules out. Skip, and say why.
        if (settings.requireWalkAwayConfirmation && !settings.useActivityRecognition && !settings.useGeofence) {
            notLocked("nothing can confirm you left")
            note(
                LogLevel.WARN,
                "\"Require walk-away confirmation\" is on, but walking detection and the geofence are " +
                    "both off, so nothing can confirm you left — not locking. Turn one on in Settings.",
                outcome = true,
                headline = "Not locked",
                detail = "Nothing can confirm you left",
            )
            postWalkAwaySkip(settings, refreshStatusAfterSkip(settings))
            return
        }
        val sm = LockStateMachine(settings).also { machine = it }
        advance(sm.next(DetectionState.IDLE, DetectionEvent.CarBluetoothDisconnected))

        // Wait until confirmation signals promote us to GRACE (or abort/timeout).
        // Geofence confirmation: capture where the car is now, then watch for you walking beyond the
        // configured radius during the confirm window.
        val geoStart: android.location.Location? =
            if (settings.useGeofence) locationHelper.currentLocation() else null
        if (settings.useGeofence && geoStart == null) {
            note(
                LogLevel.WARN,
                "Geofence check skipped: no location. Check that location is set to \"Allow all the time\".",
            )
        }
        var lastGeoCheckMs = 0L
        var beyondGeofence = false
        // With confirmation required, wait longer: Activity Recognition often reports walking only
        // after 30-60 s, and the geofence needs a GPS fix plus ~20 s of walking. A car Bluetooth
        // reconnect still cancels the run at any point.
        val confirmDeadline = clock() +
            if (settings.requireWalkAwayConfirmation) REQUIRED_CONFIRM_TIMEOUT_MS else CONFIRM_TIMEOUT_MS
        while (_state.value.detection == DetectionState.CONFIRMING) {
            if (clock() > confirmDeadline) {
                // No corroboration in time. If the user requires a walk-away confirmation, don't
                // lock on the Bluetooth signal alone — skip. Otherwise proceed on BT.
                if (settings.requireWalkAwayConfirmation && !walkAwayConfirmed) {
                    notLocked("didn't confirm you walked away")
                    note(
                        LogLevel.WARN, "No walk-away confirmation within the window — not locking.", outcome = true,
                        headline = "Not locked", detail = "Didn't confirm you walked away",
                    )
                    val now = refreshStatusAfterSkip(settings)
                    // Require-confirmation can leave the car unlocked on purpose; never silently.
                    val freshlyLocked = now != null && LockPolicy.isFresh(now, clock()) &&
                        now.lockState == io.github.gthibo.leavenlock.data.bluelink.model.LockState.LOCKED
                    if (!freshlyLocked) postWalkAwaySkip(settings, now)
                    return
                }
                advance(DetectionState.GRACE)
                break
            }
            // Stop polling once beyond the geofence: one confirmation, one log line.
            if (geoStart != null && !beyondGeofence && clock() - lastGeoCheckMs > GEO_POLL_MS) {
                lastGeoCheckMs = clock()
                val here = locationHelper.currentLocation(gpsWaitMs = GEO_POLL_GPS_WAIT_MS)
                if (here != null && geoStart.distanceTo(here) >= settings.geofenceRadiusMeters) {
                    beyondGeofence = true
                    note(LogLevel.INFO, "Moved beyond the geofence — confirmed you left.")
                    walkAwayConfirmed = true
                    machine?.let { advance(it.next(_state.value.detection, DetectionEvent.MovedBeyondGeofence)) }
                }
            }
            delay(250)
        }
        if (_state.value.detection == DetectionState.ABORTED) {
            note(LogLevel.INFO, "Auto-lock cancelled.", outcome = true, headline = "Cancelled")
            return
        }

        // Grace countdown, cancellable if the user returns (job cancelled).
        for (remaining in settings.graceSeconds downTo 1) {
            if (skipGrace) {
                note(LogLevel.INFO, "Lock now requested — skipping the wait.")
                break
            }
            _state.value = _state.value.copy(detection = DetectionState.GRACE, graceRemaining = remaining)
            delay(1000)
        }
        advance(sm.next(DetectionState.GRACE, DetectionEvent.GraceElapsed))

        // Verify current lock state before acting.
        val client = provider.client(settings)
        if (!settings.demoMode && !client.ensureFreshSession()) {
            failAndNotify("Session expired — please sign in again.", NOTICE_SIGNED_OUT, "Session expired")
            return
        }
        // Read the CACHED status (carstatus/latest) — never wake the car for the pre-lock check.
        // This matches the evcc reference implementation and avoids hitting Hyundai's live-poll
        // rate limit ("temporary 503"). Manual refresh from Home remains a live poll.
        // A walk-away often coincides with the phone switching signal, so one hung request must not
        // leave the car unlocked: retry a few times with a per-try cap before giving up.
        val cachedStatus = readStatusWithRetry(client, settings.vehicleId) ?: return
        // Hyundai's cached snapshot only updates when the car reports in, which can be a day ago.
        // An old snapshot can't decide anything (a stale "Locked" once skipped an unlocked car),
        // so ask the car once for a live reading. Costs a car wake-up, but only when it's stale.
        val status = if (LockPolicy.isFresh(cachedStatus, clock())) cachedStatus
        else readLiveStatus(client, settings.vehicleId, cachedStatus)
        // Build the user-customisable status line for the notification.
        val summary = if (settings.showStatusInNotification) {
            StatusSummary.build(status, settings.notificationFields, summaryLabels).ifBlank { null }
        } else null
        _state.value = _state.value.copy(statusSummary = summary)
        statusCache.saveStatus(status, StatusSummary.build(status, settings.notificationFields, summaryLabels))

        when (val decision = LockPolicy.decide(status, dontLockIfOpen = settings.dontLockIfOpen, nowEpochMs = clock())) {
            is LockDecision.Skip -> {
                // Only a fresh "Already locked" is "already secure" (SKIPPED). A door/window skip has
                // its own state; every other skip (status too old, unknown, engine on…) leaves the
                // car NOT locked and must say so, never "already secure".
                when (decision.reason) {
                    "Already locked" ->
                        _state.value = _state.value.copy(detection = DetectionState.SKIPPED, graceRemaining = 0)
                    "A door is open", "A window is open" ->
                        _state.value = _state.value.copy(detection = DetectionState.NOT_LOCKED_OPEN, graceRemaining = 0)
                    else -> notLocked(decision.reason.replaceFirstChar { it.lowercase() })
                }
                val alreadyLocked = decision.reason == "Already locked"
                note(
                    if (alreadyLocked) LogLevel.INFO else LogLevel.WARN,
                    skipLogLine(decision.reason),
                    outcome = true,
                    headline = if (alreadyLocked) "Already locked" else "Not locked",
                    detail = if (alreadyLocked) "Nothing to do" else asDetail(decision.reason),
                )
                maybePostDeparture(settings, status, locked = false, skipReason = decision.reason)
            }
            LockDecision.Lock -> {
                if (settings.requireConfirmationBeforeLock) {
                    _state.value = _state.value.copy(detection = DetectionState.AWAITING_CONFIRM)
                    note(LogLevel.INFO, "Waiting for you to confirm the lock…")
                    val deadline = clock() + CONFIRM_LOCK_TIMEOUT_MS
                    // "Lock now" (notification/UI) flips skipGrace to confirm.
                    while (!skipGrace && clock() < deadline) delay(250)
                    if (!skipGrace) {
                        _state.value = _state.value.copy(detection = DetectionState.ABORTED, graceRemaining = 0)
                        note(
                            LogLevel.WARN, "Lock not confirmed in time — aborted.", outcome = true,
                            headline = "Cancelled", detail = "Lock not confirmed in time",
                        )
                        return
                    }
                    note(LogLevel.SUCCESS, "Lock confirmed.")
                }
                performLock(settings, client, status)
            }
        }
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (t: Throwable) {
            android.util.Log.w("AutoLockController", "evaluation failed", t)
            failAndNotify(
                "LEAVE/LOCK hit an error (${t.javaClass.simpleName})", NOTICE_ERROR,
                "Unexpected error", saidNotLocked = false,
            )
        } finally {
            if (runId == id) runId = null
        }
    }

    /**
     * Pre-lock status read with up to [STATUS_READ_ATTEMPTS] tries, each capped at
     * [STATUS_READ_TIMEOUT_MS], pausing 2 s then 4 s between tries. Null (after failing + notifying)
     * when every try fails.
     */
    /**
     * After a skip that never reached the pre-lock read, refresh `StatusCache` once so Home, the
     * widget and the notification show the car as it is now (e.g. unlocked), not the last run's
     * state. Hyundai's cached snapshot only (never wakes the car); best effort, quiet on failure.
     */
    private suspend fun refreshStatusAfterSkip(
        settings: io.github.gthibo.leavenlock.data.settings.AppSettings,
    ): io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus? {
        val vehicleId = settings.vehicleId ?: return null
        return try {
            val client = provider.client(settings)
            if (!settings.demoMode && !client.ensureFreshSession()) return null
            val status = kotlinx.coroutines.withTimeout(STATUS_READ_TIMEOUT_MS) {
                client.status(vehicleId, forceRefresh = false)
            }
            statusCache.saveStatus(status, StatusSummary.build(status, settings.notificationFields, summaryLabels))
            status
        } catch (c: kotlinx.coroutines.CancellationException) {
            if (c is kotlinx.coroutines.TimeoutCancellationException) return null
            throw c
        } catch (_: Exception) {
            // Best effort: the card keeps its last status.
            null
        }
    }

    /** The outcome line for a [LockDecision.Skip]: "Already locked." or "Not locked: <reason>.". */
    private fun skipLogLine(reason: String): String =
        if (reason == "Already locked") "Already locked. Nothing to do."
        else "Not locked: ${reason.replaceFirstChar { it.lowercase() }}."

    /** Ends the run NOT_LOCKED: the car wasn't locked, and [reason] says why (Home, notification). */
    private fun notLocked(reason: String) {
        _state.value = _state.value.copy(detection = DetectionState.NOT_LOCKED, graceRemaining = 0, skipReason = reason)
    }

    /** "Not locked" notice after a walk-away skip (gated by the departure-summary setting). */
    private suspend fun postWalkAwaySkip(
        settings: io.github.gthibo.leavenlock.data.settings.AppSettings,
        status: io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus?,
    ) {
        try {
            if (status != null) {
                maybePostDeparture(settings, status, locked = false, skipReason = NOTICE_NO_WALKAWAY)
            } else if (settings.departureSummary) {
                val ctx = appContext
                io.github.gthibo.leavenlock.service.AutoLockNotification.postDeparture(
                    ctx,
                    ctx.getString(io.github.gthibo.leavenlock.R.string.departure_title_skipped),
                    "$NOTICE_NO_WALKAWAY · ${ctx.getString(io.github.gthibo.leavenlock.R.string.departure_not_locked)}",
                )
            }
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            // A notification problem never breaks the flow.
        }
    }

    /**
     * One live status read (wakes the car) when the cached snapshot is too old to decide on.
     * Falls back to [cached] on failure, which [LockPolicy] then skips as too old.
     */
    private suspend fun readLiveStatus(
        client: io.github.gthibo.leavenlock.data.bluelink.BlueLinkClient,
        vehicleId: String,
        cached: io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus,
    ): io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus {
        val age = if (cached.timestamp > 0L) " (last report ${formatAge(clock() - cached.timestamp)} ago)" else ""
        note(LogLevel.INFO, "Hyundai's saved status is out of date$age — asking the car directly…")
        return try {
            kotlinx.coroutines.withTimeout(LIVE_STATUS_TIMEOUT_MS) {
                client.status(vehicleId, forceRefresh = true)
            }
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            note(LogLevel.WARN, "The car didn't answer within ${LIVE_STATUS_TIMEOUT_MS / 1000}s.")
            cached
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (e: Exception) {
            note(LogLevel.WARN, "Couldn't get a live status (${e.javaClass.simpleName}).")
            cached
        }
    }

    private fun formatAge(ms: Long): String {
        val minutes = ms / 60_000L
        return when {
            minutes < 60 -> "$minutes min"
            minutes < 48 * 60 -> "${minutes / 60} h"
            else -> "${minutes / (24 * 60)} days"
        }
    }

    private suspend fun readStatusWithRetry(
        client: io.github.gthibo.leavenlock.data.bluelink.BlueLinkClient,
        vehicleId: String,
    ): io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus? {
        // Exception class names only: a network error message carries the request URL, and
        // vehicles() puts the account email in it. The Activity log is saved on the phone.
        var lastError = "unknown error"
        for (attempt in 1..STATUS_READ_ATTEMPTS) {
            try {
                return kotlinx.coroutines.withTimeout(STATUS_READ_TIMEOUT_MS) {
                    client.status(vehicleId, forceRefresh = false)
                }
            } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
                lastError = "no answer within ${STATUS_READ_TIMEOUT_MS / 1000} s"
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (e: Exception) {
                lastError = e.javaClass.simpleName
            }
            if (attempt < STATUS_READ_ATTEMPTS) {
                val pauseMs = 2_000L * attempt
                note(
                    LogLevel.INFO,
                    "Couldn't reach Hyundai for the car's status (try $attempt of $STATUS_READ_ATTEMPTS: " +
                        "$lastError). Trying again…",
                )
                delay(pauseMs)
            }
        }
        failAndNotify(
            "Could not read vehicle status: $lastError", NOTICE_NO_STATUS, "Couldn't read the car's status",
        )
        return null
    }
    private suspend fun commandStillAllowed(
        original: io.github.gthibo.leavenlock.data.settings.AppSettings,
    ): Boolean {
        val current = settingsRepo.settings.first()

        val reason = when {
            !current.enabled ->
                "watching was turned off"

            current.runMode != RunMode.ARMED ->
                "you switched to Dry run"

            current.vehicleId != original.vehicleId ->
                "the selected car changed"

            current.accountEmail != original.accountEmail ->
                "you signed in to a different account"

            current.demoMode != original.demoMode ->
                "demo mode changed"

            current.dontLockIfOpen != original.dontLockIfOpen ->
                "the open-door setting changed"

            else -> null
        }

        if (reason == null) return true

        _state.value = _state.value.copy(
            detection = DetectionState.ABORTED,
            graceRemaining = 0,
        )
        note(
            LogLevel.WARN, "Lock cancelled: $reason.", outcome = true,
            headline = "Cancelled", detail = asDetail(reason),
        )
        return false
    }
    private suspend fun performLock(
        settings: io.github.gthibo.leavenlock.data.settings.AppSettings,
        client: io.github.gthibo.leavenlock.data.bluelink.BlueLinkClient,
        status: io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus,
    ) {
        _state.value = _state.value.copy(detection = DetectionState.LOCKING)
        if (settings.runMode == RunMode.DRY_RUN) {
            note(
                LogLevel.INFO, "Dry run: would have locked now. Nothing sent.", outcome = true,
                headline = "Dry run", detail = "Would have locked",
            )
            notLocked("Dry run, no lock sent")
            return
        }

        // Send the lock, retrying for up to retryWindowMinutes on retriable failures (car asleep /
        // temporary 503). The first retry re-registers the CCSP device in case a stale/throttled
        // device id is the blocker.
        val deadline = clock() + settings.retryWindowMinutes.coerceAtLeast(0) * 60_000L
        var attempt = 0
        var backoffMs = 20_000L
        while (true) {
            if (!commandStillAllowed(settings)) return

            attempt++
            when (val result = client.lock(settings.vehicleId!!)) {
                is CommandResult.Success -> {
                    note(LogLevel.INFO, "Lock sent.")
                    // Show it on the Home card, widget and notification now, like a manual lock.
                    // Hyundai's cached status lags by minutes; the cache keeps older reads from
                    // flipping it back (CachedStatus.after).
                    val locked = status.copy(
                        lockState = io.github.gthibo.leavenlock.data.bluelink.model.LockState.LOCKED,
                        anyDoorOpen = false,
                    )
                    statusCache.saveStatus(
                        locked,
                        StatusSummary.build(locked, settings.notificationFields, summaryLabels),
                        fromCommand = true,
                    )

                    if (!settings.verifyLock) {
                        _state.value = _state.value.copy(
                            detection = DetectionState.SENT_UNVERIFIED,
                            graceRemaining = 0,
                        )
                        note(
                            LogLevel.WARN,
                            "Lock sent. Not checked (lock check is off in Settings).",
                            outcome = true,
                            headline = "Lock sent",
                            detail = "Not checked: lock check is off",
                        )
                        return
                    }

                    val confirmed = verifyLocked(settings, client, status)

                    if (!confirmed) {
                        // Hyundai said the command finished, so this is "sent, not verified", not an error.
                        _state.value = _state.value.copy(detection = DetectionState.SENT_UNVERIFIED, graceRemaining = 0)
                        note(
                            LogLevel.WARN,
                            "Lock sent, but Hyundai hasn't confirmed it. Check the car.",
                            outcome = true,
                            headline = "Lock sent, not confirmed",
                            detail = "Check the car",
                        )
                        maybePostDeparture(settings, status, locked = false, notConfirmed = true)
                        return
                    }

                    if (!commandStillAllowed(settings)) return

                    onLocked(settings, status)
                    note(
                        LogLevel.SUCCESS, "Locked. Hyundai confirmed it.", outcome = true,
                        headline = "Locked", detail = "Hyundai confirmed it",
                    )
                    maybePostDeparture(settings, status, locked = true)
                    return
                }
                CommandResult.NotAuthenticated -> {
                    failAndNotify("Not signed in — please log in again.", NOTICE_SIGNED_OUT, "Not signed in")
                    return
                }
                CommandResult.RateLimited, is CommandResult.Failure -> {
                    val reason = (result as? CommandResult.Failure)?.reason ?: "rate-limited"
                    val retriable = clock() < deadline
                    if (!retriable) {
                        fail("Lock failed: $reason", asDetail(reason))
                        maybePostDeparture(settings, status, locked = false, skipReason = reason)
                        return
                    }
                    note(LogLevel.INFO, "Lock didn't go through. Retry $attempt in ${backoffMs / 1000} s (the car may be asleep)…")
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(120_000L)
                }
            }
        }
    }

    /** Reflects the confirmed lock in the UI state + notification summary (the cache already has it). */
    private fun onLocked(
        settings: io.github.gthibo.leavenlock.data.settings.AppSettings,
        status: io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus,
    ) {
        val locked = status.copy(
            lockState = io.github.gthibo.leavenlock.data.bluelink.model.LockState.LOCKED,
            anyDoorOpen = false,
        )
        val summary = if (settings.showStatusInNotification) {
            StatusSummary.build(locked, settings.notificationFields, summaryLabels).ifBlank { null }
        } else null
        _state.value = _state.value.copy(
            detection = DetectionState.LOCKED,
            lastLockAtEpochMs = clock(),
            statusSummary = summary,
        )
    }

    /**
     * Read cached status up to [VERIFY_ATTEMPTS] times, [VERIFY_PAUSE_MS] apart, because Hyundai's
     * snapshot often lags the command. If none confirms, ask the car once for a live reading
     * (wakes the car, so only as the last step). Never sends another command.
     */
    private suspend fun verifyLocked(
        settings: io.github.gthibo.leavenlock.data.settings.AppSettings,
        client: io.github.gthibo.leavenlock.data.bluelink.BlueLinkClient,
        status: io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus,
    ): Boolean {
        for (attempt in 1..VERIFY_ATTEMPTS) {
            if (attempt > 1) {
                note(LogLevel.INFO, "Checking again in ${VERIFY_PAUSE_MS / 1000} s (check $attempt of $VERIFY_ATTEMPTS)…")
                delay(VERIFY_PAUSE_MS)
            }
            if (verifyLockedOnce(settings, client, status)) return true
        }
        note(LogLevel.INFO, "Asking the car directly for a live status…")
        return verifyLockedOnce(settings, client, status, live = true)
    }

    private suspend fun verifyLockedOnce(
        settings: io.github.gthibo.leavenlock.data.settings.AppSettings,
        client: io.github.gthibo.leavenlock.data.bluelink.BlueLinkClient,
        status: io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus,
        live: Boolean = false,
    ): Boolean {
        val check = try {
            client.status(
                settings.vehicleId ?: return false,
                forceRefresh = live,
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            note(LogLevel.INFO, "Couldn't read the car's status to check the lock.")
            return false
        }

        if (
            check.lockState !=
            io.github.gthibo.leavenlock.data.bluelink.model.LockState.LOCKED
        ) {
            note(LogLevel.INFO, "Hyundai doesn't show it locked yet.")
            return false
        }

        // Reject unknown, future, or old timestamps.
        val now = clock()
        if (
            check.timestamp <= 0L ||
            check.timestamp > now ||
            now - check.timestamp > 5 * 60_000L
        ) {
            note(LogLevel.INFO, "Hyundai's status is too old to confirm the lock.")
            return false
        }

        // Require a newer snapshot than the pre-command status.
        if (check.timestamp <= status.timestamp) {
            note(LogLevel.INFO, "Hyundai hasn't updated since the lock was sent.")
            return false
        }

        return true
    }

    /** Posts the optional one-shot departure summary ("Locked ✓ · 72% · doors closed · Parked …"). */
    private suspend fun maybePostDeparture(
        settings: io.github.gthibo.leavenlock.data.settings.AppSettings,
        status: io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus,
        locked: Boolean,
        skipReason: String? = null,
        notConfirmed: Boolean = false,
    ) {
        if (!settings.departureSummary) return
        val ctx = appContext
        val parts = mutableListOf<String>()
        parts += when {
            locked -> ctx.getString(io.github.gthibo.leavenlock.R.string.departure_locked)
            notConfirmed -> ctx.getString(io.github.gthibo.leavenlock.R.string.departure_not_confirmed)
            else -> ctx.getString(io.github.gthibo.leavenlock.R.string.departure_not_locked)
        }
        status.evBatteryPercent?.let { parts += "$it%" }
        if (status.isOpenSomewhere) {
            parts += ctx.getString(io.github.gthibo.leavenlock.R.string.departure_open)
        } else if (status.anyDoorOpen == false) {
            parts += ctx.getString(io.github.gthibo.leavenlock.R.string.departure_closed)
        }
        val parked = settingsRepo.settings.first().parkedLabel
        parked?.takeIf { it.isNotBlank() }?.let { parts += ctx.getString(io.github.gthibo.leavenlock.R.string.departure_parked, it) }
        val title = if (locked) ctx.getString(io.github.gthibo.leavenlock.R.string.departure_title_locked)
        else ctx.getString(io.github.gthibo.leavenlock.R.string.departure_title_skipped)
        val body = skipReason?.takeIf { !locked }?.let { "$it · ${parts.joinToString(" · ")}" }
            ?: parts.joinToString(" · ")
        io.github.gthibo.leavenlock.service.AutoLockNotification.postDeparture(ctx, title, body)
    }

    /**
     * [fail] plus a one-off "LEAVE/LOCK" summary notification, so giving up is never silent.
     * Gated by the departure-summary setting; a notification problem never breaks the flow.
     */
    private suspend fun failAndNotify(
        message: String,
        notice: String,
        detail: String,
        saidNotLocked: Boolean = true,
    ) {
        fail(message, detail)
        try {
            if (!settingsRepo.settings.first().departureSummary) return
            val ctx = appContext
            val body = if (saidNotLocked) {
                "$notice · ${ctx.getString(io.github.gthibo.leavenlock.R.string.departure_not_locked)}"
            } else notice
            io.github.gthibo.leavenlock.service.AutoLockNotification.postDeparture(
                ctx,
                ctx.getString(io.github.gthibo.leavenlock.R.string.departure_title_skipped),
                body,
            )
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (t: Throwable) {
            android.util.Log.w("AutoLockController", "failure notice not posted", t)
        }
    }

    private fun fail(message: String, detail: String) {
        note(LogLevel.ERROR, message, outcome = true, headline = "Lock failed", detail = detail)
        _state.value = _state.value.copy(detection = DetectionState.ERROR, graceRemaining = 0)
    }

    private fun advance(next: DetectionState) {
        _state.value = _state.value.copy(detection = next)
    }

    private companion object {
        /** Confirm window when walk-away confirmation is optional (Bluetooth alone locks after it). */
        const val CONFIRM_TIMEOUT_MS = 20_000L
        /** Confirm window when walk-away confirmation is required (no confirmation → skip). */
        const val REQUIRED_CONFIRM_TIMEOUT_MS = 90_000L
        const val CONFIRM_LOCK_TIMEOUT_MS = 120_000L
        const val GEO_POLL_MS = 3_000L
        /** GPS wait per walk-away poll (the first poll warms GPS up; later ones are quick). */
        const val GEO_POLL_GPS_WAIT_MS = 3_000L
        const val STATUS_READ_ATTEMPTS = 3
        const val STATUS_READ_TIMEOUT_MS = 15_000L
        /** Live reads wait on the car itself; the US client allows 90 s for those. */
        const val LIVE_STATUS_TIMEOUT_MS = 95_000L
        const val VERIFY_ATTEMPTS = 3
        const val VERIFY_PAUSE_MS = 20_000L
        const val NOTICE_NO_WALKAWAY = "Didn't confirm you walked away"
        const val NOTICE_NO_STATUS = "Couldn't reach Hyundai to check the car"
        const val NOTICE_SIGNED_OUT = "Signed out of BlueLink — sign in again"
        const val NOTICE_ERROR = "LEAVE/LOCK hit an error — check that your car is locked"
    }
}
