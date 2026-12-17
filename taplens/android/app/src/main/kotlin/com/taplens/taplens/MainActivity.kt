package com.taplens.taplens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {

    companion object {
        private const val CHANNEL = "com.taplens.taplens/overlay"
        private const val REQ_POST_NOTIFICATIONS = 9002
    }

    private var pendingNotifResult: MethodChannel.Result? = null

    private fun isAccessibilityEnabled(): Boolean {
        if (TapLensAccessibilityService.instance != null) return true
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val fullName = "$packageName/${TapLensAccessibilityService::class.java.name}"
        val shortName = "$packageName/.TapLensAccessibilityService"
        return enabled.split(':').any {
            it.equals(fullName, ignoreCase = true) || it.equals(shortName, ignoreCase = true)
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "checkPermissions" -> {
                        result.success(
                            mapOf(
                                "overlay" to Settings.canDrawOverlays(this),
                                "accessibility" to isAccessibilityEnabled(),
                                "bubbleVisible" to TapLensOverlayService.isBubbleVisible
                            )
                        )
                    }

                    "requestOverlayPermission" -> {
                        if (!Settings.canDrawOverlays(this)) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                            startActivity(intent)
                        }
                        result.success(Settings.canDrawOverlays(this))
                    }

                    "requestAccessibilityPermission" -> {
                        if (!isAccessibilityEnabled()) {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        result.success(isAccessibilityEnabled())
                    }

                    "requestNotificationPermission" -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED
                        ) {
                            pendingNotifResult = result
                            ActivityCompat.requestPermissions(
                                this,
                                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                REQ_POST_NOTIFICATIONS
                            )
                        } else {
                            result.success(true)
                        }
                    }

                    "showBubble" -> {
                        if (!Settings.canDrawOverlays(this)) {
                            result.success("NEED_OVERLAY")
                            return@setMethodCallHandler
                        }
                        if (!isAccessibilityEnabled()) {
                            result.success("NEED_ACCESSIBILITY")
                            return@setMethodCallHandler
                        }
                        val intent = buildServiceIntent(TapLensOverlayService.ACTION_SHOW_BUBBLE, call.arguments)
                        ContextCompat.startForegroundService(this, intent)
                        result.success("OK")
                    }

                    "hideBubble" -> {
                        val intent = Intent(this, TapLensOverlayService::class.java).apply {
                            action = TapLensOverlayService.ACTION_HIDE_BUBBLE
                        }
                        startService(intent)
                        result.success(true)
                    }

                    "openCaptureOverlay" -> {
                        if (!Settings.canDrawOverlays(this)) {
                            result.success("NEED_OVERLAY")
                            return@setMethodCallHandler
                        }
                        if (!isAccessibilityEnabled()) {
                            result.success("NEED_ACCESSIBILITY")
                            return@setMethodCallHandler
                        }
                        val intent = buildServiceIntent(TapLensOverlayService.ACTION_OPEN_CAPTURE, call.arguments)
                        ContextCompat.startForegroundService(this, intent)
                        result.success("OK")
                    }

                    "updateLanguages" -> {
                        if (TapLensOverlayService.isRunning) {
                            val intent = buildServiceIntent(TapLensOverlayService.ACTION_UPDATE_LANGUAGES, call.arguments)
                            startService(intent)
                        }
                        result.success(true)
                    }

                    "minimizeApp" -> {
                        moveTaskToBack(true)
                        result.success(true)
                    }

                    else -> result.notImplemented()
                }
            }
    }

    private fun buildServiceIntent(actionName: String, args: Any?): Intent {
        val map = args as? Map<*, *>
        return Intent(this, TapLensOverlayService::class.java).apply {
            action = actionName
            putExtra(TapLensOverlayService.EXTRA_SOURCE_CODE, (map?.get("sourceCode") as? String) ?: "EN")
            putExtra(TapLensOverlayService.EXTRA_SOURCE_NAME, (map?.get("sourceName") as? String) ?: "English")
            putExtra(TapLensOverlayService.EXTRA_TARGET_CODE, (map?.get("targetCode") as? String) ?: "HINGLISH")
            putExtra(TapLensOverlayService.EXTRA_TARGET_NAME, (map?.get("targetName") as? String) ?: "Hinglish")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIFICATIONS) {
            pendingNotifResult?.success(true)
            pendingNotifResult = null
        }
    }
}
