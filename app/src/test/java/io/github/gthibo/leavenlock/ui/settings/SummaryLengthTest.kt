package io.github.gthibo.leavenlock.ui.settings

import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.data.settings.AppSettings
import io.github.gthibo.leavenlock.data.settings.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Worst-case summaries must fit the text column on a phone at 1.15x font scale. Measured on the
 * API 37 emulator (412dp) at 1.15x, about 37 characters fit; 35 leaves a margin.
 */
class SummaryLengthTest {
    private val max = 35

    private val names: Map<Int, String> =
        R.string::class.java.fields.associate { it.getInt(null) to it.name }

    private val strings: Map<String, String> by lazy {
        val xml = File("src/main/res/values/strings.xml").readText()
        Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml).associate { it.groupValues[1] to unescape(it.groupValues[2]) }
    }

    private fun unescape(s: String) = s.replace("\\'", "'").replace("&amp;", "&")

    private fun render(parts: List<SummaryPart>): String = parts.joinToString(SUMMARY_SEPARATOR) { part ->
        val name = names.getValue(part.res)
        String.format(Locale.US, strings.getValue(name), *part.args.toTypedArray())
    }

    private fun check(label: String, parts: List<SummaryPart>) {
        val text = render(parts)
        assertTrue("$label is ${text.length} chars: $text", text.length <= max)
    }

    private val carSet = AppSettings(
        accountEmail = "x", vehicleId = "v", vehicleNickname = "2027 IONIQ 5", carBluetoothMac = "m",
    )

    @Test fun autoLock_worstCases() {
        check("bt off", autoLockSummary(AppSettings(useBluetoothTrigger = false, graceSeconds = 180, scheduleEnabled = true)))
        check(
            "no signal",
            autoLockSummary(
                AppSettings(
                    useActivityRecognition = false, useGeofence = false,
                    requireWalkAwayConfirmation = true, graceSeconds = 180, scheduleEnabled = true,
                ),
            ),
        )
        check("both", autoLockSummary(AppSettings(graceSeconds = 180, scheduleEnabled = true)))
        check("walk + geofence, 180 s, set hours", autoLockSummary(AppSettings(useActivityRecognition = true, useGeofence = true, graceSeconds = 180, scheduleEnabled = true)))
    }

    // A long vehicleNickname is passed through as-is; it relies on NavRow's maxLines = 1 + ellipsis.
    @Test fun car_worstCases() {
        check("not signed in", carAccountSummary(AppSettings(), false))
        check("no car", carAccountSummary(AppSettings(), true))
        check("no car, no Bluetooth", carAccountSummary(AppSettings(vehicleId = null, carBluetoothMac = null), true))
        check("all set", carAccountSummary(carSet, true))
    }

    @Test fun notifications_worstCases() {
        check("all off", notificationsSummary(AppSettings(pinNotification = false, soundOnLock = false, hapticOnLock = false), true))
        check("blocked", notificationsSummary(AppSettings(), false))
    }

    @Test fun app_worstCases() {
        check("every 15", appSummary(AppSettings(themeMode = ThemeMode.SYSTEM, autoRefreshIntervalMinutes = 15)))
        check("demo", appSummary(AppSettings(demoMode = true, themeMode = ThemeMode.SYSTEM)))
    }
}
