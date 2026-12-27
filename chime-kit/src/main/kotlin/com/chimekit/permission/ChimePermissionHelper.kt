package com.chimekit.permission

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.ActivityResultCaller
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment

/**
 * Built-in Android runtime permission manager for `chime-kit`.
 *
 * Handles Android 7–15 permission differences cleanly without unchecked casts or crashes:
 * - Required: `RECORD_AUDIO`, plus `CAMERA` for video calls.
 * - Recommended (graceful degradation): `BLUETOOTH_CONNECT` (API 31+), `POST_NOTIFICATIONS` (API 33+).
 *
 * Typical usage in an `Activity` or `Fragment`:
 * ```kotlin
 * private val permissionLauncher = ChimePermissionHelper.createLauncher(
 *     caller = this,
 *     includeVideo = true
 * ) { result ->
 *     when (result) {
 *         is ChimePermissionResult.AllGranted,
 *         is ChimePermissionResult.GrantedWithDegraded -> startCall()
 *         is ChimePermissionResult.Denied -> showRationale()
 *         is ChimePermissionResult.PermanentlyDenied -> ChimePermissionHelper.openAppSettings(this)
 *     }
 * }
 * ```
 */
object ChimePermissionHelper {

    /**
     * Checks whether all strictly required permissions are currently granted.
     */
    fun hasRequiredPermissions(context: Context, includeVideo: Boolean): Boolean {
        return missingRequiredPermissions(context, includeVideo).isEmpty()
    }

    /**
     * Returns the list of required permissions that are not currently granted.
     */
    fun missingRequiredPermissions(context: Context, includeVideo: Boolean): List<String> {
        return ChimePermissions.requiredFor(includeVideo).filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Returns the list of recommended permissions that are not currently granted.
     */
    fun missingRecommendedPermissions(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): List<String> {
        return ChimePermissions.recommended(sdkInt).filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Evaluates a permission result map purely, making it straightforward to unit test across API levels.
     */
    fun evaluateResult(
        grantResults: Map<String, Boolean>,
        includeVideo: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT,
        shouldShowRationale: (String) -> Boolean = { false }
    ): ChimePermissionResult {
        val required = ChimePermissions.requiredFor(includeVideo)
        val missingRequired = required.filter { grantResults[it] != true }

        if (missingRequired.isNotEmpty()) {
            val anyRationale = missingRequired.any(shouldShowRationale)
            return if (anyRationale) {
                ChimePermissionResult.Denied(
                    missingRequired = missingRequired,
                    shouldShowRationale = true
                )
            } else {
                ChimePermissionResult.PermanentlyDenied(missingRequired = missingRequired)
            }
        }

        val missingRecommended = ChimePermissions.recommended(sdkInt)
            .filter { grantResults[it] != true }

        return if (missingRecommended.isEmpty()) {
            ChimePermissionResult.AllGranted
        } else {
            ChimePermissionResult.GrantedWithDegraded(missingRecommended = missingRecommended)
        }
    }

    /**
     * Registers an [ActivityResultContracts.RequestMultiplePermissions] launcher on an
     * [Activity] or [Fragment] (must be called before `STARTED` state).
     *
     * @param caller Hosting [ActivityResultCaller] (Activity or Fragment).
     * @param includeVideo Whether to request `CAMERA` alongside `RECORD_AUDIO`.
     * @param onResult Callback invoked on the main thread with the evaluated [ChimePermissionResult].
     */
    fun createLauncher(
        caller: ActivityResultCaller,
        includeVideo: Boolean,
        onResult: (ChimePermissionResult) -> Unit
    ): ChimePermissionLauncher {
        val permissions = ChimePermissions.allFor(includeVideo).toTypedArray()
        val launcher = caller.registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { resultMap: Map<String, Boolean> ->
            val activity = when (caller) {
                is Activity -> caller
                is Fragment -> caller.activity
                else -> null
            }
            val evaluated = evaluateResult(
                grantResults = resultMap,
                includeVideo = includeVideo,
                shouldShowRationale = { permission ->
                    activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
                }
            )
            onResult(evaluated)
        }
        return ChimePermissionLauncher { launcher.launch(permissions) }
    }

    /**
     * Opens the system App Info screen so the user can manually enable permanently denied permissions.
     */
    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    }
}
