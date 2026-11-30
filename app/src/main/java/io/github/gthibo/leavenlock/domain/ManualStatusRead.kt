package io.github.gthibo.leavenlock.domain

import io.github.gthibo.leavenlock.data.bluelink.BlueLinkClient
import io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus
import io.github.gthibo.leavenlock.domain.usecase.LockPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/** What a refresh on Home got: the status to show, and whether the car itself was asked. */
data class ManualStatus(
    val status: VehicleStatus,
    val askedCar: Boolean = false,
    /** The car was asked but didn't answer, so [status] is Hyundai's out-of-date snapshot. */
    val carDidNotAnswer: Boolean = false,
)

/**
 * Home's Refresh (button or pull). Reads Hyundai's saved snapshot first; when that's more than
 * [LockPolicy.MAX_STATUS_AGE_MS] old (it only updates when the car reports in, which can be a
 * day ago), asks the car directly once. That wakes the car, so it never happens on app open or
 * in the background, only when you ask. Same freshness rule as auto-lock's pre-lock read.
 */
object ManualStatusRead {
    /** Live reads wait on the car itself; the US client allows 90 s for those. */
    const val LIVE_TIMEOUT_MS = 95_000L

    /** Throws if the saved-snapshot read fails, like a plain `status()` call. */
    suspend fun read(
        client: BlueLinkClient,
        vehicleId: String,
        now: () -> Long = System::currentTimeMillis,
        onAskingCar: () -> Unit = {},
    ): ManualStatus {
        val cached = client.status(vehicleId, forceRefresh = false)
        if (LockPolicy.isFresh(cached, now())) return ManualStatus(cached)
        onAskingCar()
        return try {
            val live = withTimeout(LIVE_TIMEOUT_MS) { client.status(vehicleId, forceRefresh = true) }
            ManualStatus(live, askedCar = true)
        } catch (timeout: TimeoutCancellationException) {
            ManualStatus(cached, askedCar = true, carDidNotAnswer = true)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            ManualStatus(cached, askedCar = true, carDidNotAnswer = true)
        }
    }
}
