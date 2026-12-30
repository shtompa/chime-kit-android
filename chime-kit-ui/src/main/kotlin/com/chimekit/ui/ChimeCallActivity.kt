package com.chimekit.ui

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import com.chimekit.ChimeCallClient
import com.chimekit.model.ChimeCallConfig
import com.chimekit.model.ChimeMeetingCredentials
import com.chimekit.permission.ChimePermissionHelper
import com.chimekit.permission.ChimePermissionLauncher
import com.chimekit.permission.ChimePermissionResult
import com.chimekit.ui.databinding.ActivityChimeCallBinding

/**
 * Turnkey drop-in call Activity provided by `:chime-kit-ui`.
 *
 * Handles runtime permissions (including rationale and Settings fallback), starts
 * [com.chimekit.service.ChimeCallService], keeps the screen on during video calls, and
 * embeds [ChimeCallFragment].
 *
 * Launch in 5 lines:
 * ```kotlin
 * ChimeCallActivity.launch(
 *     context = this,
 *     credentials = credentials,
 *     config = ChimeCallConfig(enableVideo = true, enableVoiceFocus = true)
 * )
 * ```
 */
class ChimeCallActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChimeCallBinding
    private lateinit var client: ChimeCallClient
    private var credentials: ChimeMeetingCredentials? = null
    private var config: ChimeCallConfig = ChimeCallConfig()
    private var permissionLauncher: ChimePermissionLauncher? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        binding = ActivityChimeCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        client = ChimeCallClient.getInstance(this)
        credentials = IntentCompat.getParcelableExtra(
            intent,
            EXTRA_CREDENTIALS,
            ChimeMeetingCredentials::class.java
        )
        config = IntentCompat.getParcelableExtra(
            intent,
            EXTRA_CONFIG,
            ChimeCallConfig::class.java
        ) ?: ChimeCallConfig()

        if (config.enableVideo) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        // Registered once in onCreate() — fixes the duplicate callback bug in android-main.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                moveTaskToBack(true)
            }
        })

        supportFragmentManager.setFragmentResultListener(
            ChimeCallFragment.REQUEST_KEY_CALL_ENDED,
            this
        ) { _, _ -> finish() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.chimeCallContainer, ChimeCallFragment())
                .commit()
        }

        permissionLauncher = ChimePermissionHelper.createLauncher(
            caller = this,
            includeVideo = config.enableVideo
        ) { result -> handlePermissionResult(result) }

        if (!client.isCallActive && savedInstanceState == null) {
            ensurePermissionsAndStart()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!client.isCallActive) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return

        val state = client.callState.value
        val hasVideo = config.enableVideo || state.isCameraEnabled || state.videoTiles.any { !it.isLocal }
        if (!hasVideo) return

        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(9, 16))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val fragment = supportFragmentManager.findFragmentById(R.id.chimeCallContainer)
            as? ChimeCallFragment
        fragment?.setCompactMode(isInPictureInPictureMode)
    }

    private fun ensurePermissionsAndStart() {
        val creds = credentials ?: run {
            finish()
            return
        }
        if (ChimePermissionHelper.hasRequiredPermissions(this, config.enableVideo)) {
            startCallWithReturnIntent(creds)
        } else {
            permissionLauncher?.launch()
        }
    }

    private fun handlePermissionResult(result: ChimePermissionResult) {
        val creds = credentials ?: run {
            finish()
            return
        }
        when (result) {
            is ChimePermissionResult.AllGranted,
            is ChimePermissionResult.GrantedWithDegraded -> {
                startCallWithReturnIntent(creds)
            }

            is ChimePermissionResult.Denied -> {
                AlertDialog.Builder(this)
                    .setTitle(R.string.chime_ui_permission_title)
                    .setMessage(R.string.chime_ui_permission_rationale)
                    .setPositiveButton(R.string.chime_ui_try_again) { _, _ ->
                        permissionLauncher?.launch()
                    }
                    .setNegativeButton(R.string.chime_ui_cancel) { _, _ -> finish() }
                    .setCancelable(false)
                    .show()
            }

            is ChimePermissionResult.PermanentlyDenied -> {
                AlertDialog.Builder(this)
                    .setTitle(R.string.chime_ui_permission_title)
                    .setMessage(R.string.chime_ui_permission_settings)
                    .setPositiveButton(R.string.chime_ui_open_settings) { _, _ ->
                        ChimePermissionHelper.openAppSettings(this)
                        finish()
                    }
                    .setNegativeButton(R.string.chime_ui_cancel) { _, _ -> finish() }
                    .setCancelable(false)
                    .show()
            }
        }
    }

    private fun startCallWithReturnIntent(creds: ChimeMeetingCredentials) {
        val returnIntent = Intent(this, ChimeCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = config.contentIntent ?: PendingIntent.getActivity(
            this,
            200,
            returnIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        client.startCall(creds, config.copy(contentIntent = contentIntent))
    }

    companion object {
        private const val EXTRA_CREDENTIALS = "com.chimekit.ui.extra.CREDENTIALS"
        private const val EXTRA_CONFIG = "com.chimekit.ui.extra.CONFIG"

        /**
         * Launches the turnkey call screen and handles permissions, foreground service startup,
         * and UI rendering automatically.
         */
        fun launch(
            context: Context,
            credentials: ChimeMeetingCredentials,
            config: ChimeCallConfig = ChimeCallConfig()
        ) {
            val intent = Intent(context, ChimeCallActivity::class.java).apply {
                putExtra(EXTRA_CREDENTIALS, credentials)
                putExtra(EXTRA_CONFIG, config)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }
    }
}
