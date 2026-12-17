package com.taplens.taplens

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.core.app.NotificationCompat
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlin.math.abs

class TapLensOverlayService : Service() {

    companion object {
        const val ACTION_SHOW_BUBBLE = "com.taplens.ACTION_SHOW_BUBBLE"
        const val ACTION_HIDE_BUBBLE = "com.taplens.ACTION_HIDE_BUBBLE"
        const val ACTION_OPEN_CAPTURE = "com.taplens.ACTION_OPEN_CAPTURE"
        const val ACTION_UPDATE_LANGUAGES = "com.taplens.ACTION_UPDATE_LANGUAGES"
        const val ACTION_STOP_SERVICE = "com.taplens.ACTION_STOP_SERVICE"

        const val EXTRA_SOURCE_CODE = "source_code"
        const val EXTRA_SOURCE_NAME = "source_name"
        const val EXTRA_TARGET_CODE = "target_code"
        const val EXTRA_TARGET_NAME = "target_name"

        private const val NOTIFICATION_ID = 7042
        private const val CHANNEL_ID = "taplens_overlay_channel"

        @Volatile
        var isRunning: Boolean = false

        @Volatile
        var isBubbleVisible: Boolean = false
    }

    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private var screenWidth = 1080
    private var screenHeight = 2400

    // Lang 1 (Main / From) & Lang 2 (Translated / To)
    private var sourceLangCode = "EN"
    private var sourceLangName = "English"
    private var targetLangCode = "HINGLISH"
    private var targetLangName = "Hinglish"

    // Overlay views
    private var bubbleView: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var overlayRoot: FrameLayout? = null
    private var captureView: CaptureOverlayView? = null
    private var instructionPill: LinearLayout? = null
    private var loadingToast: LinearLayout? = null
    private var loadingToastText: TextView? = null

    // Screen capture result popup views
    private var resultCard: LinearLayout? = null
    private var resultPairBadge: TextView? = null
    private var resultTextView: TextView? = null
    private var originalTextView: TextView? = null
    private var copyButton: LinearLayout? = null
    private var copyButtonLabel: TextView? = null
    private var lastTranslatedText: String = ""

    // Quick Write & Reverse-Translate (Lang 2 -> Lang 1) composer views
    private var composerCard: LinearLayout? = null
    private var composerBadge: TextView? = null
    private var composerSubtitle: TextView? = null
    private var composerEditText: EditText? = null
    private var composerActionBtn: LinearLayout? = null
    private var composerActionLabel: TextView? = null
    private var isComposerCopyMode: Boolean = false
    private var isComposerBusy: Boolean = false
    private var isProgrammaticEdit: Boolean = false

    // ML Kit multi-script recognizers
    private val latinRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val devanagariRecognizer by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }
    private val japaneseRecognizer by lazy { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) }
    private val chineseRecognizer by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }
    private val koreanRecognizer by lazy { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    private fun shortBadge(code: String): String =
        if (code.equals("HINGLISH", ignoreCase = true)) "HI-EN" else code.uppercase()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        updateScreenMetrics()
        isRunning = true
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_NOT_STICKY

        intent.getStringExtra(EXTRA_SOURCE_CODE)?.let { sourceLangCode = it.uppercase() }
        intent.getStringExtra(EXTRA_SOURCE_NAME)?.let { sourceLangName = it }
        intent.getStringExtra(EXTRA_TARGET_CODE)?.let { targetLangCode = it.uppercase() }
        intent.getStringExtra(EXTRA_TARGET_NAME)?.let { targetLangName = it }
        syncLanguageLabels()

        when (intent.action) {
            ACTION_SHOW_BUBBLE -> {
                if (Settings.canDrawOverlays(this)) {
                    startForegroundBubble()
                    showBubble()
                }
            }

            ACTION_HIDE_BUBBLE, ACTION_STOP_SERVICE -> {
                cleanupAll()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_OPEN_CAPTURE -> {
                if (Settings.canDrawOverlays(this)) {
                    startForegroundBubble()
                    showBubble()
                    openCaptureOverlay()
                }
            }

            ACTION_UPDATE_LANGUAGES -> {
                syncLanguageLabels()
            }
        }
        return START_STICKY
    }

    private fun syncLanguageLabels() {
        val srcShort = shortBadge(sourceLangCode)
        val tgtShort = shortBadge(targetLangCode)
        captureView?.sourceBadgeCode = srcShort
        captureView?.targetBadgeCode = tgtShort
        composerBadge?.text = "$tgtShort → $srcShort"
        composerSubtitle?.text = "Write in $targetLangName"
        composerEditText?.hint = "Type in $targetLangName..."
    }

    private fun startForegroundBubble() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TapLens Floating Icon",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the TapLens floating icon ready over other apps"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = Intent(this, TapLensOverlayService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val pendingStop = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("TapLens floating icon active")
            .setContentText("Tap icon to translate • No screen recording")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(0, "Turn Off", pendingStop)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
        } catch (_: Exception) {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun updateScreenMetrics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            screenWidth = bounds.width()
            screenHeight = bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            screenWidth = metrics.widthPixels
            screenHeight = metrics.heightPixels
        }
    }

    // -------------------------------------------------------------------------
    // Floating Circular App-Icon Button
    // -------------------------------------------------------------------------
    private fun showBubble() {
        if (bubbleView != null) {
            bubbleView?.visibility = View.VISIBLE
            isBubbleVisible = true
            return
        }

        val size = dp(58f)
        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#780037"))
                setStroke(dp(3.5f), Color.WHITE)
            }
            elevation = dp(10f).toFloat()
        }

        val iconSize = dp(44f)
        val iconView = ImageView(this).apply {
            setImageDrawable(packageManager.getApplicationIcon(packageName))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#780037"))
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }
        container.addView(iconView, FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - size - dp(16f)
            y = (screenHeight * 0.68f).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(6f) || abs(dy) > dp(6f)) moved = true
                    params.x = (initialX + dx).coerceIn(0, screenWidth - size)
                    params.y = (initialY + dy).coerceIn(dp(36f), screenHeight - size - dp(36f))
                    try { windowManager.updateViewLayout(container, params) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (overlayRoot != null) {
                            hideCaptureAndResult(keepBubble = true)
                        } else {
                            openCaptureOverlay()
                        }
                    } else {
                        params.x = if (params.x + size / 2 < screenWidth / 2) {
                            dp(14f)
                        } else {
                            screenWidth - size - dp(14f)
                        }
                        try { windowManager.updateViewLayout(container, params) } catch (_: Exception) {}
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = container
        bubbleParams = params
        windowManager.addView(container, params)
        isBubbleVisible = true
    }

    private fun hideBubble() {
        bubbleView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        bubbleView = null
        bubbleParams = null
        isBubbleVisible = false
    }

    // -------------------------------------------------------------------------
    // Full-Screen Overlay: Resizable Capture Frame + Quick Write Box + Result Popup
    // -------------------------------------------------------------------------
    private fun openCaptureOverlay() {
        if (overlayRoot != null) {
            captureView?.mode = CaptureOverlayView.Mode.CAPTURE
            syncLanguageLabels()
            instructionPill?.visibility = View.VISIBLE
            composerCard?.visibility = View.VISIBLE
            loadingToast?.visibility = View.GONE
            resultCard?.visibility = View.GONE
            return
        }

        updateScreenMetrics()
        val root = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    hideCaptureAndResult(keepBubble = true)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }

        // 1. Transparent All-Sides Resizable Frame View
        val cView = CaptureOverlayView(this).apply {
            sourceBadgeCode = shortBadge(sourceLangCode)
            targetBadgeCode = shortBadge(targetLangCode)
            mode = CaptureOverlayView.Mode.CAPTURE
            onSendClicked = { screenRect ->
                hideKeyboard()
                captureAndTranslateViaAccessibility(screenRect)
            }
        }
        root.addView(cView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        captureView = cView

        // 2. Top Instruction Pill (#2F3032)
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(9f), dp(12f), dp(9f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#2F3032"))
            }
            elevation = dp(8f).toFloat()
        }
        val pillIcon = TextView(this).apply {
            text = "✥"
            setTextColor(Color.parseColor("#FFB1C3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, dp(8f), 0)
        }
        val pillText = TextView(this).apply {
            text = "Drag any side or corner to resize"
            setTextColor(Color.parseColor("#F1F0F2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val pillClose = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#F1F0F2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(12f), dp(2f), dp(4f), dp(2f))
            setOnClickListener { hideCaptureAndResult(keepBubble = true) }
        }
        pill.addView(pillIcon)
        pill.addView(pillText)
        pill.addView(pillClose)

        root.addView(pill, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin = dp(20f) })
        instructionPill = pill

        // 3. Loading Toast Pill (#780037)
        val toast = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20f), dp(11f), dp(20f), dp(11f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#780037"))
            }
            elevation = dp(10f).toFloat()
            visibility = View.GONE
        }
        val toastTv = TextView(this).apply {
            text = "Translating region to $targetLangName…"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        toast.addView(toastTv)
        root.addView(toast, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = dp(36f) })
        loadingToast = toast
        loadingToastText = toastTv

        // 4. Quick Write & Reverse-Translate Card (Lang 2 -> Lang 1)
        val cCard = buildReplyComposerCard()
        root.addView(cCard, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            leftMargin = dp(16f)
            rightMargin = dp(16f)
            bottomMargin = dp(18f)
        })
        composerCard = cCard

        // 5. Screen Capture Translation Output Popup Card
        val rCard = buildTranslationResultCard()
        root.addView(rCard, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            leftMargin = dp(20f)
            rightMargin = dp(20f)
            bottomMargin = dp(24f)
        })
        resultCard = rCard

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        }

        overlayRoot = root
        windowManager.addView(root, params)
        bubbleView?.visibility = View.GONE
    }

    // -------------------------------------------------------------------------
    // Floating Reply Composer Card (Write in Lang 2 -> Send -> Sets Lang 1 Text -> Copy & Clear)
    // -------------------------------------------------------------------------
    private fun buildReplyComposerCard(): LinearLayout {
        isComposerCopyMode = false
        isComposerBusy = false

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(16f), dp(18f), dp(16f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.WHITE)
            }
            elevation = dp(16f).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badge = TextView(this).apply {
            text = "${shortBadge(targetLangCode)} → ${shortBadge(sourceLangCode)}"
            setTextColor(Color.parseColor("#574146"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#FBDAE0"))
            }
        }
        composerBadge = badge

        val subtitle = TextView(this).apply {
            text = "Write in $targetLangName"
            setTextColor(Color.parseColor("#1A1C1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setPadding(dp(10f), 0, 0, 0)
        }
        composerSubtitle = subtitle

        val spacer = View(this)

        val closeBtn = TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#1A1C1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E9E8EA"))
            }
            setOnClickListener { hideCaptureAndResult(keepBubble = true) }
        }

        header.addView(badge)
        header.addView(subtitle)
        header.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(34f), dp(34f)))
        card.addView(header)

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val editText = EditText(this).apply {
            hint = "Type in $targetLangName..."
            setHintTextColor(Color.parseColor("#8B7076"))
            setTextColor(Color.parseColor("#1A1C1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.parseColor("#F4F3F5"))
            }
        }
        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!isProgrammaticEdit && isComposerCopyMode) {
                    setComposerButtonMode(copyMode = false)
                }
            }
        })
        composerEditText = editText

        val actionBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#780037"))
            }
            setOnClickListener { handleComposerActionClick() }
        }
        val actionLabel = TextView(this).apply {
            text = "➤ Send"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        actionBtn.addView(actionLabel)
        composerActionBtn = actionBtn
        composerActionLabel = actionLabel

        inputRow.addView(editText, LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ).apply { rightMargin = dp(10f) })
        inputRow.addView(actionBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        card.addView(inputRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12f) })

        return card
    }

    private fun setComposerButtonMode(copyMode: Boolean, loading: Boolean = false) {
        isComposerCopyMode = copyMode
        isComposerBusy = loading
        val bg = composerActionBtn?.background as? GradientDrawable
        when {
            loading -> {
                composerActionLabel?.text = "…"
                bg?.setColor(Color.parseColor("#9D174D"))
            }
            copyMode -> {
                composerActionLabel?.text = "⧉ Copy"
                bg?.setColor(Color.parseColor("#004519"))
            }
            else -> {
                composerActionLabel?.text = "➤ Send"
                bg?.setColor(Color.parseColor("#780037"))
            }
        }
    }

    private fun handleComposerActionClick() {
        if (isComposerBusy) return
        val edit = composerEditText ?: return
        val currentText = edit.text?.toString()?.trim().orEmpty()

        if (isComposerCopyMode) {
            if (currentText.isNotEmpty()) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("TapLens Reply", currentText))
                Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
            isProgrammaticEdit = true
            edit.setText("")
            isProgrammaticEdit = false
            setComposerButtonMode(copyMode = false)
            return
        }

        if (currentText.isEmpty()) {
            Toast.makeText(this, "Type text in $targetLangName first", Toast.LENGTH_SHORT).show()
            return
        }

        setComposerButtonMode(copyMode = false, loading = true)
        bgExecutor.execute {
            val result = translateTextSync(
                text = currentText,
                fromCode = targetLangCode,
                toCode = sourceLangCode,
                allowAutoSource = false
            )
            mainHandler.post {
                if (overlayRoot == null) return@post
                if (result != null) {
                    isProgrammaticEdit = true
                    edit.setText(result.translatedText)
                    edit.setSelection(result.translatedText.length)
                    isProgrammaticEdit = false
                    setComposerButtonMode(copyMode = true, loading = false)
                } else {
                    setComposerButtonMode(copyMode = false, loading = false)
                    Toast.makeText(this, "Translation failed. Check internet.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Screen Capture Translation Output Popup Card
    // -------------------------------------------------------------------------
    private fun buildTranslationResultCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(22f), dp(22f), dp(22f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.WHITE)
            }
            elevation = dp(18f).toFloat()
            visibility = View.GONE
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val pairBadge = TextView(this).apply {
            text = "${shortBadge(sourceLangCode)} → ${shortBadge(targetLangCode)}"
            setTextColor(Color.parseColor("#574146"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#FBDAE0"))
            }
        }
        resultPairBadge = pairBadge

        val titleTv = TextView(this).apply {
            text = "Translation"
            setTextColor(Color.parseColor("#1A1C1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setPadding(dp(10f), 0, 0, 0)
        }

        val spacer = View(this)

        val closeBtn = TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#1A1C1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E9E8EA"))
            }
            setOnClickListener { hideCaptureAndResult(keepBubble = true) }
        }

        header.addView(pairBadge)
        header.addView(titleTv)
        header.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(36f), dp(36f)))
        card.addView(header)

        val scrollView = ScrollView(this).apply { isVerticalScrollBarEnabled = true }
        val outputBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.parseColor("#F4F3F5"))
            }
        }

        val translatedTv = TextView(this).apply {
            setTextColor(Color.parseColor("#1A1C1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setLineSpacing(dp(4f).toFloat(), 1f)
        }
        resultTextView = translatedTv

        val origTv = TextView(this).apply {
            setTextColor(Color.parseColor("#574146"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(8f), 0, 0)
        }
        originalTextView = origTv

        outputBox.addView(translatedTv)
        outputBox.addView(origTv)
        scrollView.addView(outputBox)

        scrollView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val maxH = dp(200f)
            if (v.height > maxH) {
                v.layoutParams.height = maxH
                v.requestLayout()
            }
        }
        card.addView(scrollView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(16f)
            bottomMargin = dp(16f)
        })

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val resizeBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(18f), dp(12f), dp(18f), dp(12f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#E9E8EA"))
            }
            setOnClickListener {
                resultCard?.visibility = View.GONE
                instructionPill?.visibility = View.VISIBLE
                composerCard?.visibility = View.VISIBLE
                captureView?.mode = CaptureOverlayView.Mode.CAPTURE
            }
        }
        resizeBtn.addView(TextView(this).apply {
            text = "⤢  Resize"
            setTextColor(Color.parseColor("#1A1C1D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        })

        val cBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(20f), dp(12f), dp(20f), dp(12f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#780037"))
            }
            setOnClickListener { copyTranslatedText() }
        }
        val cLabel = TextView(this).apply {
            text = "⧉  Copy"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        cBtn.addView(cLabel)
        copyButton = cBtn
        copyButtonLabel = cLabel

        footer.addView(resizeBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { rightMargin = dp(10f) })
        footer.addView(cBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        card.addView(footer)
        return card
    }

    private fun copyTranslatedText() {
        if (lastTranslatedText.isBlank()) return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("TapLens Translation", lastTranslatedText))

        copyButtonLabel?.text = "✓  Copied"
        (copyButton?.background as? GradientDrawable)?.setColor(Color.parseColor("#004519"))

        mainHandler.postDelayed({
            copyButtonLabel?.text = "⧉  Copy"
            (copyButton?.background as? GradientDrawable)?.setColor(Color.parseColor("#780037"))
        }, 2000)
    }

    private fun hideKeyboard() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            composerEditText?.windowToken?.let { imm.hideSoftInputFromWindow(it, 0) }
        } catch (_: Exception) {}
    }

    private fun hideCaptureAndResult(keepBubble: Boolean) {
        hideKeyboard()
        overlayRoot?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        overlayRoot = null
        captureView = null
        instructionPill = null
        loadingToast = null
        loadingToastText = null
        resultCard = null
        composerCard = null
        composerEditText = null

        if (keepBubble) {
            if (bubbleView != null) {
                bubbleView?.visibility = View.VISIBLE
            } else if (Settings.canDrawOverlays(this)) {
                showBubble()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Instant Zero-Prompt Capture via AccessibilityService -> OCR -> Translate
    // -------------------------------------------------------------------------
    private fun captureAndTranslateViaAccessibility(cropRect: Rect) {
        val accService = TapLensAccessibilityService.instance
        if (accService == null) {
            Toast.makeText(
                this,
                "Enable TapLens Screen Capture once in Accessibility settings",
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {}
            return
        }

        // Hide overlay briefly (~180ms) so underlying app screen is captured cleanly
        overlayRoot?.visibility = View.INVISIBLE
        bubbleView?.visibility = View.INVISIBLE

        mainHandler.postDelayed({
            accService.captureRegion(cropRect) { bitmap, fallbackText, errorMsg ->
                mainHandler.post {
                    if (overlayRoot == null) {
                        bitmap?.recycle()
                        return@post
                    }

                    overlayRoot?.visibility = View.VISIBLE
                    instructionPill?.visibility = View.GONE
                    composerCard?.visibility = View.GONE
                    captureView?.mode = CaptureOverlayView.Mode.LOADING
                    loadingToastText?.text = "Translating region to $targetLangName…"
                    loadingToast?.visibility = View.VISIBLE

                    when {
                        bitmap != null -> runMultiScriptOcr(bitmap)
                        !fallbackText.isNullOrBlank() -> translateCapturedText(fallbackText)
                        else -> {
                            loadingToast?.visibility = View.GONE
                            showResultPopup(
                                shortBadge(sourceLangCode),
                                errorMsg ?: "Could not capture screen text. Please try again.",
                                ""
                            )
                        }
                    }
                }
            }
        }, 180)
    }

    private fun runMultiScriptOcr(bitmap: Bitmap) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val tLatin = latinRecognizer.process(inputImage)
        val tJapanese = japaneseRecognizer.process(inputImage)
        val tDevanagari = devanagariRecognizer.process(inputImage)
        val tChinese = chineseRecognizer.process(inputImage)
        val tKorean = koreanRecognizer.process(inputImage)

        Tasks.whenAllComplete(tLatin, tJapanese, tDevanagari, tChinese, tKorean)
            .addOnCompleteListener {
                bitmap.recycle()
                val bestText = pickBestOcrText(
                    latin = if (tLatin.isSuccessful) tLatin.result else null,
                    japanese = if (tJapanese.isSuccessful) tJapanese.result else null,
                    devanagari = if (tDevanagari.isSuccessful) tDevanagari.result else null,
                    chinese = if (tChinese.isSuccessful) tChinese.result else null,
                    korean = if (tKorean.isSuccessful) tKorean.result else null
                )

                if (bestText.isBlank()) {
                    loadingToast?.visibility = View.GONE
                    showResultPopup(
                        shortBadge(sourceLangCode),
                        "No text detected inside the selected frame. Tap Resize and place the frame over text.",
                        ""
                    )
                    return@addOnCompleteListener
                }

                translateCapturedText(bestText)
            }
    }

    private fun translateCapturedText(bestText: String) {
        bgExecutor.execute {
            val result = translateTextSync(
                text = bestText,
                fromCode = sourceLangCode,
                toCode = targetLangCode,
                allowAutoSource = true
            )
            mainHandler.post {
                loadingToast?.visibility = View.GONE
                if (result != null) {
                    showResultPopup(result.detectedBadge, result.translatedText, bestText)
                } else {
                    showResultPopup(
                        shortBadge(sourceLangCode),
                        "Translation failed. Check your internet connection.\n\nCaptured text:\n$bestText",
                        ""
                    )
                }
            }
        }
    }

    private fun pickBestOcrText(
        latin: Text?,
        japanese: Text?,
        devanagari: Text?,
        chinese: Text?,
        korean: Text?
    ): String {
        val jaText = japanese?.text?.trim().orEmpty()
        val devText = devanagari?.text?.trim().orEmpty()
        val zhText = chinese?.text?.trim().orEmpty()
        val koText = korean?.text?.trim().orEmpty()
        val laText = latin?.text?.trim().orEmpty()

        val hasKana = jaText.any { it in '\u3040'..'\u30FF' }
        val hasDevanagari = devText.any { it in '\u0900'..'\u097F' }
        val hasHangul = koText.any { it in '\uAC00'..'\uD7AF' }
        val hasCjk = zhText.any { it in '\u4E00'..'\u9FFF' }

        return when {
            hasKana -> jaText
            hasDevanagari -> devText
            hasHangul -> koText
            hasCjk -> if (jaText.length >= zhText.length) jaText else zhText
            else -> laText.ifBlank { listOf(jaText, devText, zhText, koText).maxByOrNull { it.length }.orEmpty() }
        }
    }

    // -------------------------------------------------------------------------
    // Translation Engine (Supports Full Hinglish <-> Any Language)
    // -------------------------------------------------------------------------
    private data class TranslationResult(
        val detectedBadge: String,
        val translatedText: String
    )

    private fun translateTextSync(
        text: String,
        fromCode: String,
        toCode: String,
        allowAutoSource: Boolean
    ): TranslationResult? {
        return try {
            val isFromHinglish = fromCode.equals("HINGLISH", ignoreCase = true)
            val isToHinglish = toCode.equals("HINGLISH", ignoreCase = true)

            if (isFromHinglish && isToHinglish) {
                return TranslationResult("HI-EN", text)
            }

            val effectiveInput = if (isFromHinglish) {
                convertHinglishToDevanagari(text) ?: text
            } else {
                text
            }

            val slParam = when {
                isFromHinglish -> "hi"
                allowAutoSource -> "auto"
                else -> fromCode.lowercase()
            }
            val tlParam = if (isToHinglish) "hi" else toCode.lowercase()

            val encoded = URLEncoder.encode(effectiveInput, "UTF-8")
            val dtParams = if (isToHinglish) "dt=t&dt=rm" else "dt=t"
            val endpoint = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$slParam&tl=$tlParam&$dtParams&q=$encoded"

            val response = httpGet(endpoint) ?: return null
            val rootArr = JSONArray(response)
            val segments = rootArr.getJSONArray(0)

            val translatedSb = StringBuilder()
            val romanizedSb = StringBuilder()

            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val tPart = seg.optString(0)
                if (!tPart.isNullOrEmpty() && tPart != "null") {
                    translatedSb.append(tPart)
                }
                if (isToHinglish && seg.length() > 2) {
                    val rmPart = seg.optString(2)
                    if (!rmPart.isNullOrEmpty() && rmPart != "null") {
                        if (romanizedSb.isNotEmpty()) romanizedSb.append(" ")
                        romanizedSb.append(rmPart)
                    }
                }
            }

            val devanagariOrTranslated = translatedSb.toString().trim().ifBlank { text }
            val finalOutput = if (isToHinglish) {
                val rm = romanizedSb.toString().trim()
                if (rm.isNotBlank()) rm else devanagariToHinglish(devanagariOrTranslated)
            } else {
                devanagariOrTranslated
            }

            val detectedRaw = rootArr.optString(2, slParam).uppercase()
            val detectedBadge = if (isFromHinglish) "HI-EN" else shortBadge(detectedRaw)
            TranslationResult(detectedBadge, finalOutput)
        } catch (_: Exception) {
            null
        }
    }

    private fun convertHinglishToDevanagari(hinglish: String): String? {
        return try {
            val encoded = URLEncoder.encode(hinglish, "UTF-8")
            val url = "https://inputtools.google.com/request?text=$encoded&itc=hi-t-i0-und&num=1&cp=0&cs=1&ie=utf-8&oe=utf-8"
            val body = httpGet(url) ?: return null
            val root = JSONArray(body)
            if (root.optString(0) != "SUCCESS") return null
            val blocks = root.optJSONArray(1) ?: return null
            val sb = StringBuilder()
            for (i in 0 until blocks.length()) {
                val block = blocks.optJSONArray(i) ?: continue
                val candidates = block.optJSONArray(1)
                val top = candidates?.optString(0)?.takeIf { it.isNotBlank() } ?: block.optString(0)
                if (sb.isNotEmpty()) sb.append(" ")
                sb.append(top)
            }
            sb.toString().trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun devanagariToHinglish(input: String): String {
        val consonants = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
            'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
            'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
            'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
            'ष' to "sh", 'स' to "s", 'ह' to "h", 'क़' to "q", 'ख़' to "kh",
            'ग़' to "gh", 'ज़' to "z", 'ड़' to "r", 'ढ़' to "rh", 'फ़' to "f"
        )
        val vowels = mapOf(
            'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
            'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"
        )
        val matras = mapOf(
            'ा' to "a", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
            'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au"
        )

        val sb = StringBuilder()
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val next = input.getOrNull(i + 1)
            when {
                consonants.containsKey(ch) -> {
                    sb.append(consonants[ch])
                    when {
                        next == '्' -> i++
                        next != null && matras.containsKey(next) -> {
                            sb.append(matras[next])
                            i++
                        }
                        next != null && (consonants.containsKey(next) || next == 'ं' || next == 'ँ') -> {
                            sb.append('a')
                        }
                    }
                }
                vowels.containsKey(ch) -> sb.append(vowels[ch])
                matras.containsKey(ch) -> sb.append(matras[ch])
                ch == 'ं' || ch == 'ँ' -> sb.append('n')
                ch == 'ः' -> sb.append('h')
                ch == '।' -> sb.append('.')
                ch == '्' -> Unit
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun showResultPopup(detectedBadge: String, translated: String, original: String) {
        lastTranslatedText = translated
        captureView?.mode = CaptureOverlayView.Mode.RESULT
        instructionPill?.visibility = View.GONE
        composerCard?.visibility = View.GONE

        resultPairBadge?.text = "$detectedBadge → ${shortBadge(targetLangCode)}"
        resultTextView?.text = translated
        if (original.isNotBlank() && original != translated) {
            originalTextView?.text = original
            originalTextView?.visibility = View.VISIBLE
        } else {
            originalTextView?.visibility = View.GONE
        }

        copyButtonLabel?.text = "⧉  Copy"
        (copyButton?.background as? GradientDrawable)?.setColor(Color.parseColor("#780037"))
        resultCard?.visibility = View.VISIBLE
    }

    private fun cleanupAll() {
        hideCaptureAndResult(keepBubble = false)
        hideBubble()
        isRunning = false
    }

    override fun onDestroy() {
        cleanupAll()
        bgExecutor.shutdownNow()
        super.onDestroy()
    }
}
