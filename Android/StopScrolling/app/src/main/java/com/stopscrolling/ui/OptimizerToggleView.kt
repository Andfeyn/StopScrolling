package com.stopscrolling.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.stopscrolling.R

/**
 * Vertical FULL OPTIMIZER switch shown next to the main power button.
 *
 * It is deliberately a custom Canvas view, like the main button: no nested
 * views, no continuous animation, and a clear vertical track with a knob that
 * slides from OFF (bottom) to ON (top).
 */
class OptimizerToggleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val activeStart = ContextCompat.getColor(context, R.color.button_active_start)
    private val activeEnd = ContextCompat.getColor(context, R.color.button_active_end)
    private val inactiveStart = ContextCompat.getColor(context, R.color.button_inactive_start)
    private val inactiveEnd = ContextCompat.getColor(context, R.color.button_inactive_end)
    private val accent = ContextCompat.getColor(context, R.color.accent)
    private val textSecondary = ContextCompat.getColor(context, R.color.text_secondary)
    private val inactiveRing = ContextCompat.getColor(context, R.color.button_inactive_ring)
    private val inactiveKnob = ContextCompat.getColor(context, R.color.button_inactive_icon)
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val statePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var available = true

    var isActive: Boolean = false
        private set

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        updateContentDescription()
    }

    fun setActive(active: Boolean, animate: Boolean = true) {
        if (isActive == active && progress == if (active) 1f else 0f) {
            updateContentDescription()
            return
        }
        isActive = active
        updateContentDescription()
        val target = if (active) 1f else 0f
        animator?.cancel()
        if (!animate) {
            progress = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 360L
            interpolator = DecelerateInterpolator(1.7f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun setAvailable(available: Boolean) {
        if (this.available == available) return
        this.available = available
        alpha = if (available) 1f else 0.42f
        updateContentDescription()
    }

    private fun updateContentDescription() {
        contentDescription = context.getString(
            when {
                !available -> R.string.optimizer_description_unavailable
                isActive -> R.string.optimizer_description_on
                else -> R.string.optimizer_description_off
            },
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        if (width <= 0 || height <= 0) return

        val activeAmount = progress.coerceIn(0f, 1f)
        val startColor = ColorUtils.blendARGB(inactiveStart, activeStart, activeAmount)
        val endColor = ColorUtils.blendARGB(inactiveEnd, activeEnd, activeAmount)
        val labelColor = ColorUtils.blendARGB(textSecondary, accent, activeAmount)

        labelPaint.textSize = width * 0.115f
        labelPaint.color = labelColor
        val topBaseline = height * 0.10f + labelPaint.textSize
        canvas.drawText(context.getString(R.string.optimizer_label_full), cx, topBaseline, labelPaint)
        canvas.drawText(
            context.getString(R.string.optimizer_label_optimizer),
            cx,
            topBaseline + labelPaint.textSize * 1.25f,
            labelPaint,
        )

        val trackWidth = width * 0.46f
        val trackTop = height * 0.30f
        val trackBottom = height * 0.74f
        val trackRect = RectF(
            cx - trackWidth / 2f,
            trackTop,
            cx + trackWidth / 2f,
            trackBottom,
        )
        val trackRadius = trackWidth / 2f
        trackPaint.shader = LinearGradient(
            0f,
            trackTop,
            0f,
            trackBottom,
            startColor,
            endColor,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, trackPaint)

        ringPaint.color = ColorUtils.blendARGB(
            ColorUtils.setAlphaComponent(inactiveRing, 210),
            ColorUtils.setAlphaComponent(Color.WHITE, 120),
            activeAmount,
        )
        ringPaint.strokeWidth = width * 0.014f
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, ringPaint)

        val knobRadius = trackWidth * 0.37f
        val inset = trackWidth * 0.10f
        val knobTravel = trackBottom - trackTop - 2 * (knobRadius + inset)
        val knobY = trackTop + knobRadius + inset + (1f - progress) * knobTravel
        knobPaint.color = ColorUtils.blendARGB(inactiveKnob, Color.WHITE, activeAmount)
        canvas.drawCircle(cx, knobY, knobRadius, knobPaint)
        ringPaint.color = ColorUtils.setAlphaComponent(Color.BLACK, 28)
        ringPaint.strokeWidth = width * 0.008f
        canvas.drawCircle(cx, knobY, knobRadius, ringPaint)

        statePaint.textSize = width * 0.15f
        statePaint.color = ColorUtils.blendARGB(textSecondary, accent, activeAmount)
        canvas.drawText(
            context.getString(if (isActive) R.string.state_on_short else R.string.state_off_short),
            cx,
            height * 0.91f,
            statePaint,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN ->
                animate().scaleX(0.96f).scaleY(0.96f).setDuration(80L).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        return super.performClick()
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Switch"
        info.isCheckable = true
        info.isChecked = isActive
        info.isEnabled = true
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
