package io.github.gthibo.leavenlock.receiver

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.gthibo.leavenlock.domain.ActivityLog
import io.github.gthibo.leavenlock.domain.AutoLockController
import io.github.gthibo.leavenlock.domain.LogLevel
import io.github.gthibo.leavenlock.domain.RunTrigger
import io.github.gthibo.leavenlock.data.settings.SettingsRepository
import io.github.gthibo.leavenlock.service.AutoLockService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Primary "left the car" trigger: fires when the phone disconnects from the car's
 * paired Bluetooth device. Also cancels a pending lock if we reconnect (user got back in).
 */
@AndroidEntryPoint
class BluetoothStateReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepo: SettingsRepository
    @Inject lateinit var controller: AutoLockController
    @Inject lateinit var log: ActivityLog
    @Inject lateinit var locationHelper: io.github.gthibo.leavenlock.data.location.LocationHelper
    @Inject lateinit var geofenceManager: io.github.gthibo.leavenlock.data.detection.GeofenceManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        @Suppress("DEPRECATION")
        val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        val deviceMac = device?.address ?: return

        val pending = goAsync()
        scope.launch {
            try {
                val settings = settingsRepo.settings.first()
                if (!settings.enabled || !settings.useBluetoothTrigger) return@launch
                if (!deviceMac.equalsIgnoreCase(settings.carBluetoothMac)) return@launch

                when (action) {
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        // The run's first log line says this (RunTrigger.CAR_DISCONNECTED).
                        AutoLockService.start(context, RunTrigger.CAR_DISCONNECTED)
                    }
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        controller.cancel(reason = "Car Bluetooth reconnected")
                        // Arrival: register a battery-friendly geofence around the car so leaving is
                        // detected even without polling or a persistent service.
                        if (settings.useGeofence) {
                            locationHelper.currentLocation(gpsWaitMs = ARRIVAL_GPS_WAIT_MS)?.let { loc ->
                                geofenceManager.register(loc.latitude, loc.longitude, settings.geofenceRadiusMeters)
                                // Shown as the first step of the next run on Home (prelude).
                                log.add(
                                    LogLevel.INFO,
                                    "Arrived at the car — geofence armed.",
                                    prelude = true,
                                    headline = "Arrived at the car",
                                    detail = "Auto-lock starts when you walk away",
                                )
                            }
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun String.equalsIgnoreCase(other: String?): Boolean =
        other != null && this.equals(other, ignoreCase = true)

    private companion object {
        /**
         * GPS wait for the geofence centre. Kept short: this runs under `goAsync()`, and the
         * whole fix (GPS try + balanced fallback) has to finish well inside the receiver's limit.
         */
        const val ARRIVAL_GPS_WAIT_MS = 5_000L
    }
}
