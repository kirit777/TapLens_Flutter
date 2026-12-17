package com.taplens.taplens

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max

class CaptureOverlayView(context: Context) : View(context) {

    enum class Mode {
        CAPTURE,
        LOADING,
        RESULT
    }

    private enum class DragHandle {
        NONE, MOVE, N, S, W, E, NW, NE, SW
    }

    var mode: Mode = Mode.CAPTURE
        set(value) {
            field = value
            invalidate()
        }

    var sourceBadgeCode: String = "EN"
        set(value) {
            field = value.uppercase()
            invalidate()
        }

    var targetBadgeCode: String = "HI-EN"
        set(value) {
            field = value.uppercase()
            invalidate()
        }

    var onSendClicked: ((Rect) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    val captureRect = RectF()
    private var initialized = false
    private var activeHandle = DragHandle.NONE
    private var lastX = 0f
    private var lastY = 0f
    private var sendPressed = false

    private val scrimPath = Path()
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#241A1C1D")
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#780037")
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }

    private val lockedBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFB1C3")
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }

    private val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(dp(3f), 0f, dp(1f), Color.parseColor("#33000000"))
    }

    private val handleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#780037")
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#780037")
        style = Paint.Style.FILL
        setShadowLayer(dp(4f), 0f, dp(2f), Color.parseColor("#33000000"))
    }

    private val capturedBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#004519")
        style = Paint.Style.FILL
        setShadowLayer(dp(4f), 0f, dp(2f), Color.parseColor("#33000000"))
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(11f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    private val sendRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(dp(8f), 0f, dp(3f), Color.parseColor("#44000000"))
    }

    private val sendFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#780037")
        style = Paint.Style.FILL
    }

    private val sendIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!initialized && w > 0 && h > 0) {
            val marginH = dp(20f)
            val topY = (h * 0.16f).coerceAtLeast(dp(110f))
            val boxH = dp(156f).coerceAtMost(h * 0.35f)
            captureRect.set(marginH, topY, w - marginH, topY + boxH)
            initialized = true
        }
    }

    private fun getSendCenter(): PointF {
        val r = dp(26f)
        val cx = captureRect.right.coerceIn(r, (width - r).coerceAtLeast(r))
        val cy = captureRect.bottom.coerceIn(r, (height - r).coerceAtLeast(r))
        return PointF(cx, cy)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val cornerR = dp(16f)

        // 1. Spotlight backdrop with transparent cutout
        scrimPath.reset()
        scrimPath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        scrimPath.addRoundRect(captureRect, cornerR, cornerR, Path.Direction.CCW)
        scrimPath.fillType = Path.FillType.EVEN_ODD
        canvas.drawPath(scrimPath, scrimPaint)

        // 2. Capture frame border
        val activeBorder = if (mode == Mode.CAPTURE) borderPaint else lockedBorderPaint
        canvas.drawRoundRect(captureRect, cornerR, cornerR, activeBorder)

        // 3. Top-left pill badge
        val badgeText = if (mode == Mode.CAPTURE) {
            "$sourceBadgeCode → $targetBadgeCode"
        } else {
            "✓ Captured"
        }
        val textW = badgeTextPaint.measureText(badgeText)
        val padH = dp(10f)
        val badgeH = dp(24f)
        val badgeW = textW + padH * 2
        val badgeTop = if (captureRect.top > dp(42f)) captureRect.top - dp(30f) else captureRect.top + dp(8f)
        val badgeLeft = captureRect.left.coerceAtMost(width - badgeW - dp(8f))
        val badgeRect = RectF(badgeLeft, badgeTop, badgeLeft + badgeW, badgeTop + badgeH)

        canvas.drawRoundRect(
            badgeRect,
            badgeH / 2f,
            badgeH / 2f,
            if (mode == Mode.CAPTURE) badgeBgPaint else capturedBadgeBgPaint
        )
        val textY = badgeRect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(badgeText, badgeRect.left + padH, textY, badgeTextPaint)

        if (mode != Mode.CAPTURE) return

        // 4. Side edge resize handles (N, S, W, E)
        val hLong = dp(32f)
        val hShort = dp(11f)
        val hRad = hShort / 2f

        drawHandlePill(canvas, captureRect.centerX() - hLong / 2f, captureRect.top - hShort / 2f, hLong, hShort, hRad)
        drawHandlePill(canvas, captureRect.centerX() - hLong / 2f, captureRect.bottom - hShort / 2f, hLong, hShort, hRad)
        drawHandlePill(canvas, captureRect.left - hShort / 2f, captureRect.centerY() - hLong / 2f, hShort, hLong, hRad)
        drawHandlePill(canvas, captureRect.right - hShort / 2f, captureRect.centerY() - hLong / 2f, hShort, hLong, hRad)

        // 5. Corner circular handles (NW, NE, SW)
        val cornerHandleR = dp(8f)
        drawCornerHandle(canvas, captureRect.left, captureRect.top, cornerHandleR)
        drawCornerHandle(canvas, captureRect.right, captureRect.top, cornerHandleR)
        drawCornerHandle(canvas, captureRect.left, captureRect.bottom, cornerHandleR)

        // 6. Bottom-right circular Send button
        val sendCenter = getSendCenter()
        val scale = if (sendPressed) 0.92f else 1f
        val outerR = dp(27f) * scale
        val innerR = dp(23f) * scale

        canvas.drawCircle(sendCenter.x, sendCenter.y, outerR, sendRingPaint)
        canvas.drawCircle(sendCenter.x, sendCenter.y, innerR, sendFillPaint)

        val s = dp(9f) * scale
        val sendPath = Path().apply {
            moveTo(sendCenter.x - s * 0.85f, sendCenter.y - s * 0.78f)
            lineTo(sendCenter.x + s * 1.05f, sendCenter.y)
            lineTo(sendCenter.x - s * 0.85f, sendCenter.y + s * 0.78f)
            lineTo(sendCenter.x - s * 0.85f, sendCenter.y + s * 0.18f)
            lineTo(sendCenter.x + s * 0.15f, sendCenter.y)
            lineTo(sendCenter.x - s * 0.85f, sendCenter.y - s * 0.18f)
            close()
        }
        canvas.drawPath(sendPath, sendIconPaint)
    }

    private fun drawHandlePill(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, r: Float) {
        val rf = RectF(left, top, left + w, top + h)
        canvas.drawRoundRect(rf, r, r, handleFillPaint)
        canvas.drawRoundRect(rf, r, r, handleStrokePaint)
    }

    private fun drawCornerHandle(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx, cy, r, handleFillPaint)
        canvas.drawCircle(cx, cy, r, handleStrokePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (mode != Mode.CAPTURE) return false

        val x = event.x
        val y = event.y
        val sendCenter = getSendCenter()
        val sendHitR = dp(32f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(x - sendCenter.x, y - sendCenter.y) <= sendHitR) {
                    sendPressed = true
                    activeHandle = DragHandle.NONE
                    invalidate()
                    return true
                }
                activeHandle = detectHandle(x, y)
                lastX = x
                lastY = y
                return activeHandle != DragHandle.NONE
            }

            MotionEvent.ACTION_MOVE -> {
                if (sendPressed) {
                    if (hypot(x - sendCenter.x, y - sendCenter.y) > sendHitR * 1.3f) {
                        sendPressed = false
                        invalidate()
                    }
                    return true
                }

                if (activeHandle == DragHandle.NONE) return false
                val dx = x - lastX
                val dy = y - lastY
                lastX = x
                lastY = y

                val minW = dp(96f)
                val minH = dp(72f)
                val pad = dp(8f)
                val maxW = width - pad
                val maxH = height - pad

                when (activeHandle) {
                    DragHandle.MOVE -> {
                        val w = captureRect.width()
                        val h = captureRect.height()
                        val newLeft = (captureRect.left + dx).coerceIn(pad, max(pad, maxW - w))
                        val newTop = (captureRect.top + dy).coerceIn(pad, max(pad, maxH - h))
                        captureRect.set(newLeft, newTop, newLeft + w, newTop + h)
                    }
                    DragHandle.N -> captureRect.top = (captureRect.top + dy).coerceIn(pad, captureRect.bottom - minH)
                    DragHandle.S -> captureRect.bottom = (captureRect.bottom + dy).coerceIn(captureRect.top + minH, maxH)
                    DragHandle.W -> captureRect.left = (captureRect.left + dx).coerceIn(pad, captureRect.right - minW)
                    DragHandle.E -> captureRect.right = (captureRect.right + dx).coerceIn(captureRect.left + minW, maxW)
                    DragHandle.NW -> {
                        captureRect.left = (captureRect.left + dx).coerceIn(pad, captureRect.right - minW)
                        captureRect.top = (captureRect.top + dy).coerceIn(pad, captureRect.bottom - minH)
                    }
                    DragHandle.NE -> {
                        captureRect.right = (captureRect.right + dx).coerceIn(captureRect.left + minW, maxW)
                        captureRect.top = (captureRect.top + dy).coerceIn(pad, captureRect.bottom - minH)
                    }
                    DragHandle.SW -> {
                        captureRect.left = (captureRect.left + dx).coerceIn(pad, captureRect.right - minW)
                        captureRect.bottom = (captureRect.bottom + dy).coerceIn(captureRect.top + minH, maxH)
                    }
                    DragHandle.NONE -> Unit
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (sendPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                    sendPressed = false
                    invalidate()
                    val loc = IntArray(2)
                    getLocationOnScreen(loc)
                    val screenRect = Rect(
                        (captureRect.left + loc[0]).toInt(),
                        (captureRect.top + loc[1]).toInt(),
                        (captureRect.right + loc[0]).toInt(),
                        (captureRect.bottom + loc[1]).toInt()
                    )
                    onSendClicked?.invoke(screenRect)
                    return true
                }
                sendPressed = false
                activeHandle = DragHandle.NONE
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun detectHandle(x: Float, y: Float): DragHandle {
        val cornerHit = dp(28f)
        val edgeHit = dp(24f)

        if (hypot(x - captureRect.left, y - captureRect.top) <= cornerHit) return DragHandle.NW
        if (hypot(x - captureRect.right, y - captureRect.top) <= cornerHit) return DragHandle.NE
        if (hypot(x - captureRect.left, y - captureRect.bottom) <= cornerHit) return DragHandle.SW

        if (y in (captureRect.top - edgeHit)..(captureRect.top + edgeHit) &&
            x in (captureRect.left - edgeHit)..(captureRect.right + edgeHit)
        ) return DragHandle.N

        if (y in (captureRect.bottom - edgeHit)..(captureRect.bottom + edgeHit) &&
            x in (captureRect.left - edgeHit)..(captureRect.right + edgeHit)
        ) return DragHandle.S

        if (x in (captureRect.left - edgeHit)..(captureRect.left + edgeHit) &&
            y in (captureRect.top - edgeHit)..(captureRect.bottom + edgeHit)
        ) return DragHandle.W

        if (x in (captureRect.right - edgeHit)..(captureRect.right + edgeHit) &&
            y in (captureRect.top - edgeHit)..(captureRect.bottom + edgeHit)
        ) return DragHandle.E

        if (captureRect.contains(x, y)) return DragHandle.MOVE
        return DragHandle.NONE
    }
}
