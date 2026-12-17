package com.taplens.taplens

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class TapLensAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: TapLensAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: service stays dormant until user taps Send.
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun captureRegion(
        cropRect: Rect,
        onResult: (bitmap: Bitmap?, fallbackText: String?, errorMessage: String?) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        try {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                            if (hwBitmap == null) {
                                onResult(null, null, "Could not capture screen image.")
                                return
                            }
                            val softBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            if (softBitmap == null) {
                                onResult(null, null, "Could not process screen image.")
                                return
                            }

                            val left = cropRect.left.coerceIn(0, softBitmap.width - 1)
                            val top = cropRect.top.coerceIn(0, softBitmap.height - 1)
                            val w = cropRect.width().coerceIn(1, softBitmap.width - left)
                            val h = cropRect.height().coerceIn(1, softBitmap.height - top)

                            val cropped = Bitmap.createBitmap(softBitmap, left, top, w, h)
                            softBitmap.recycle()
                            onResult(cropped, null, null)
                        } catch (_: Exception) {
                            onResult(null, null, "Screen capture failed. Please try again.")
                        } finally {
                            buffer.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        val msg = if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                            "Please wait a moment and tap Send again."
                        } else {
                            "Screen capture failed (code $errorCode). Try again."
                        }
                        onResult(null, null, msg)
                    }
                }
            )
        } else {
            // Android 7-10 fallback: extract text directly from UI nodes inside cropRect
            val root = rootInActiveWindow
            if (root == null) {
                onResult(null, null, "No screen text available on this view.")
                return
            }
            val collected = StringBuilder()
            collectNodeText(root, cropRect, collected)
            val text = collected.toString().trim()
            if (text.isNotEmpty()) {
                onResult(null, text, null)
            } else {
                onResult(null, null, "No text detected inside the selected frame.")
            }
        }
    }

    private fun collectNodeText(node: AccessibilityNodeInfo?, cropRect: Rect, out: StringBuilder) {
        if (node == null) return
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (Rect.intersects(bounds, cropRect)) {
            val txt = node.text?.toString()?.trim()
            if (!txt.isNullOrEmpty()) {
                if (out.isNotEmpty()) out.append('\n')
                out.append(txt)
            }
        }
        for (i in 0 until node.childCount) {
            collectNodeText(node.getChild(i), cropRect, out)
        }
    }
}
