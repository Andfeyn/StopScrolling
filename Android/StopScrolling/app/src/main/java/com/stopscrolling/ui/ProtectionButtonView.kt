package com.stopscrolling.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import com.stopscrolling.R

/**
 * The one large control in the app. Drawn rather than assembled from a
 * MaterialButton so the ring, glow and state transition can be a single cheap
 * Canvas pass with no nested views or continuous animation.
 */
class ProtectionButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val activeStart = ContextCompat.getColor(context, R.color.button_active_start)
    private val activeEnd = ContextCompat.getColor(context, R.color.button_active_end)
    private val inactiveStart = ContextCompat.getColor(context, R.color.button_inactive_start)
    private val inactiveEnd = ContextCompat.getColor(context, R.color.button_inactive_end)
    private val activeIcon = ContextCompat.getColor(context, R.color.button_active_icon)
    private val inactiveIcon = ContextCompat.getColor(context, R.color.button_inactive_icon)
    private val activeGlow = ContextCompat.getColor(context, R.color.button_active_glow)
    private val inactiveRing = ContextCompat.getColor(context, R.color.button_inactive_ring)
    private val labelColor = ContextCompat.getColor(context, R.color.text_secondary)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val icon: Drawable = ContextCompat.getDrawable(context, R.drawable.ic_power)!!

    private var progress = 0f
    private var animator: ValueAnimator? = null

    var isActive: Boolean = false
        private set

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        setLayerType(LAYER_TYPE_HARDWARE, null)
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
            duration = 420L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun updateContentDescription() {
        contentDescription = context.getString(
            if (isActive) R.string.button_on_description else R.string.button_off_description,
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val radius = minOf(w, h) / 2f
        glowPaint.shader = RadialGradient(
            w / 2f,
            h / 2f,
            radius * 0.99f,
            intArrayOf(
                ColorUtils.setAlphaComponent(activeGlow, 0),
                ColorUtils.setAlphaComponent(activeGlow, 0),
                ColorUtils.setAlphaComponent(activeGlow, 0),
            ),
            floatArrayOf(0f, 0.8f, 1f),
            Shader.TileMode.CLAMP,
        )
        labelPaint.textSize = radius * 0.115f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) / 2f
        if (radius <= 0f) return

        val activeAmount = progress.coerceIn(0f, 1f)
        val startColor = ColorUtils.blendARGB(inactiveStart, activeStart, activeAmount)
        val endColor = ColorUtils.blendARGB(inactiveEnd, activeEnd, activeAmount)
        val iconColor = ColorUtils.blendARGB(inactiveIcon, activeIcon, activeAmount)
        val ringColor = ColorUtils.blendARGB(inactiveRing, activeGlow, activeAmount)
        val ringAlpha = (70 + 100 * activeAmount).toInt()

        // Soft halo, visible mostly in the active state.
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            radius * 0.99f,
            intArrayOf(
                ColorUtils.setAlphaComponent(activeGlow, (34 * activeAmount).toInt()),
                ColorUtils.setAlphaComponent(activeGlow, 0),
            ),
            floatArrayOf(0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius * 0.99f, glowPaint)

        ringPaint.color = ColorUtils.setAlphaComponent(ringColor, ringAlpha)
        ringPaint.strokeWidth = radius * 0.012f
        canvas.drawCircle(cx, cy, radius * 0.915f, ringPaint)

        val innerRadius = radius * 0.78f
        fillPaint.shader = LinearGradient(
            cx - innerRadius,
            cy - innerRadius,
            cx + innerRadius,
            cy + innerRadius,
            startColor,
            endColor,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, innerRadius, fillPaint)

        // A very subtle inner highlight gives the circle depth without a shadow.
        ringPaint.color = ColorUtils.setAlphaComponent(Color.WHITE, (28 * activeAmount).toInt())
        ringPaint.strokeWidth = radius * 0.008f
        canvas.drawCircle(cx, cy, innerRadius - radius * 0.012f, ringPaint)

        val iconSize = (radius * 0.42f).toInt()
        val iconLeft = (cx - iconSize / 2f).toInt()
        val iconTop = (cy - iconSize / 2f - radius * 0.10f).toInt()
        icon.setBounds(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)
        DrawableCompat.setTint(icon, iconColor)
        icon.draw(canvas)

        labelPaint.color = ColorUtils.setAlphaComponent(iconColor, 225)
        val label = if (isActive) {
            context.getString(R.string.state_on_short)
        } else {
            context.getString(R.string.state_off_short)
        }
        canvas.drawText(label, cx, cy + radius * 0.46f, labelPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> animate().scaleX(0.965f).scaleY(0.965f).setDuration(90L).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        return super.performClick()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
