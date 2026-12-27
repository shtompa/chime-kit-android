package com.chimekit.permission

/**
 * Outcome of checking or requesting runtime permissions for a Chime call.
 */
sealed class ChimePermissionResult {
    /** All required and recommended permissions are granted. */
    data object AllGranted : ChimePermissionResult()

    /**
     * All required permissions are granted, so the call can proceed,
     * though one or more recommended permissions (for example, `BLUETOOTH_CONNECT`
     * or `POST_NOTIFICATIONS`) were denied.
     */
    data class GrantedWithDegraded(val missingRecommended: List<String>) : ChimePermissionResult()

    /**
     * One or more required permissions were denied.
     *
     * @property missingRequired Required permissions that are still missing.
     * @property shouldShowRationale Whether the UI should explain why the permission is needed.
     */
    data class Denied(
        val missingRequired: List<String>,
        val shouldShowRationale: Boolean
    ) : ChimePermissionResult()

    /**
     * One or more required permissions were permanently denied ("Don't ask again").
     * Direct the user to app settings via [ChimePermissionHelper.openAppSettings].
     */
    data class PermanentlyDenied(val missingRequired: List<String>) : ChimePermissionResult()

    /** Convenience flag indicating whether it is safe to start the call. */
    val canStartCall: Boolean
        get() = this is AllGranted || this is GrantedWithDegraded
}

/**
 * Handle returned by [ChimePermissionHelper.createLauncher] to trigger the system permission dialog.
 */
fun interface ChimePermissionLauncher {
    /** Launches the Android runtime permission prompt for the configured call type. */
    fun launch()
}
