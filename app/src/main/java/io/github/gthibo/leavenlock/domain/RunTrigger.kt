package io.github.gthibo.leavenlock.domain

/** What started an auto-lock run; its first Activity log line says so. */
enum class RunTrigger(val message: String) {
    CAR_DISCONNECTED("Car Bluetooth disconnected. Checking whether you've left…"),
    LEFT_GEOFENCE("You left the car's geofence. Starting auto-lock…"),
    MANUAL("Auto-lock started from the app."),
    LOCK_NOW("Lock now pressed."),
}
