package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator

@SuppressLint("ViewConstructor")
class FloatingJarvisView(context: Context) : View(context) {

    private val cyanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        style = Paint.Style.STROKE
    }

    private val darkCyanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#006064")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3300E5FF")
        style = Paint.Style.FILL
    }

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0F7FA")
        style = Paint.Style.FILL
    }

    private var rotationAngle = 0f
    private var breathScale = 1.0f

    init {
        // Rotating mechanical engine loop
        ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 12000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                rotationAngle = animator.animatedValue as Float
                postInvalidateOnAnimation()
            }
            start()
        }

        // Breathing biometric sequence loop
        ValueAnimator.ofFloat(0.92f, 1.08f).apply {
            duration = 2400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { animator ->
                breathScale = animator.animatedValue as Float
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (65 * resources.displayMetrics.density).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val maxRadius = (width.coerceAtMost(height) / 2f) - 6f

        // 1. Core radial glowing shield
        glowPaint.shader = RadialGradient(
            cx, cy, maxRadius * breathScale,
            Color.parseColor("#4400E5FF"), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maxRadius * breathScale, glowPaint)

        // 2. Outer boundary neon path
        cyanPaint.strokeWidth = 2.5f * resources.displayMetrics.density
        canvas.drawCircle(cx, cy, maxRadius * 0.9f, cyanPaint)

        // 3. Middle guideline
        canvas.drawCircle(cx, cy, maxRadius * 0.82f, darkCyanPaint)

        // 4. Segmented Arc Reacting Coils
        canvas.save()
        canvas.rotate(rotationAngle, cx, cy)
        cyanPaint.strokeWidth = 4.5f * resources.displayMetrics.density
        val rectF = android.graphics.RectF(
            cx - maxRadius * 0.65f, cy - maxRadius * 0.65f,
            cx + maxRadius * 0.65f, cy + maxRadius * 0.65f
        )
        for (i in 0 until 8) {
            canvas.drawArc(rectF, (i * 45f) + 5f, 35f, false, cyanPaint)
        }
        canvas.restore()

        // 5. Secondary Inner Dotted Ring
        canvas.save()
        canvas.rotate(-rotationAngle * 1.5f, cx, cy)
        cyanPaint.strokeWidth = 1.5f * resources.displayMetrics.density
        val rectInnerF = android.graphics.RectF(
            cx - maxRadius * 0.45f, cy - maxRadius * 0.45f,
            cx + maxRadius * 0.45f, cy + maxRadius * 0.45f
        )
        for (i in 0 until 12) {
            canvas.drawArc(rectInnerF, (i * 30f) + 5f, 15f, false, cyanPaint)
        }
        canvas.restore()

        // 6. Central high-intensity ignition point
        val coreRadius = maxRadius * 0.28f * breathScale
        canvas.drawCircle(cx, cy, coreRadius, corePaint)
        
        cyanPaint.strokeWidth = 1.5f * resources.displayMetrics.density
        canvas.drawCircle(cx, cy, coreRadius, cyanPaint)
    }
}
