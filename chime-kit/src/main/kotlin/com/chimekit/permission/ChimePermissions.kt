package com.chimekit.permission

import android.Manifest
import android.os.Build

/**
 * Central definition of Android runtime permissions used by `chime-kit`.
 *
 * Separates **required** permissions (without which a call cannot start) from
 * **recommended** permissions (Bluetooth labels on Android 12+ and ongoing notification
 * visibility on Android 13+) so calls degrade gracefully instead of crashing.
 */
object ChimePermissions {

    /**
     * Returns the runtime permissions strictly required before starting a call.
     *
     * @param includeVideo When `true`, includes [Manifest.permission.CAMERA].
     */
    fun requiredFor(includeVideo: Boolean): List<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (includeVideo) {
            add(Manifest.permission.CAMERA)
        }
    }

    /**
     * Returns optional runtime permissions recommended for the best call experience
     * on the given Android API level.
     *
     * @param sdkInt Android API level (defaults to [Build.VERSION.SDK_INT]).
     */
    fun recommended(sdkInt: Int = Build.VERSION.SDK_INT): List<String> = buildList {
        if (sdkInt >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /**
     * Returns the combined list of required and recommended runtime permissions.
     */
    fun allFor(includeVideo: Boolean, sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        return requiredFor(includeVideo) + recommended(sdkInt)
    }
}
