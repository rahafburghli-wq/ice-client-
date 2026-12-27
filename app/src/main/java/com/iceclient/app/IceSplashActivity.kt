package com.iceclient.app

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import java.util.Random

/**
 * Ice's animated landscape startup screen.
 * Drawn directly on Canvas so the first frame is immediate and lightweight.
 */
class IceSplashActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var openedMain = false
    private var splashView: IceSplashView? = null
    private var progressAnimator: ValueAnimator? = null
    private var statusIndex = 0

    private val statusUpdates = listOf(
        "Preparing your launcher",
        "Warming up Ice Client",
        "Almost ready"
    )

    private val advanceStatus = object : Runnable {
        override fun run() {
            if (openedMain || isFinishing) return
            statusIndex = (statusIndex + 1).coerceAtMost(statusUpdates.lastIndex)
            splashView?.status = statusUpdates[statusIndex]
            splashView?.invalidate()
            if (statusIndex < statusUpdates.lastIndex) {
                handler.postDelayed(this, 440L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 13, 24)
        window.navigationBarColor = Color.rgb(4, 9, 18)
        window.setBackgroundDrawableResource(R.drawable.ice_splash_background)
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )

        splashView = IceSplashView().also {
            it.status = statusUpdates.first()
            setContentView(it)
        }

        progressAnimator = ValueAnimator.ofFloat(0.04f, 0.94f).apply {
            duration = 1540L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { animator ->
                splashView?.progress = animator.animatedValue as Float
            }
            start()
        }

        handler.postDelayed(advanceStatus, 430L)
        handler.postDelayed({ openMain() }, 1650L)
        splashView?.setOnClickListener { openMain() }
    }

    private fun openMain() {
        if (openedMain || isFinishing) return
        openedMain = true
        handler.removeCallbacksAndMessages(null)
        progressAnimator?.cancel()
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        openedMain = true
        handler.removeCallbacksAndMessages(null)
        progressAnimator?.cancel()
        progressAnimator = null
        splashView = null
        super.onDestroy()
    }

    private inner class IceSplashView : View(this@IceSplashActivity) {
        var progress: Float = 0.04f
            set(value) {
                field = value.coerceIn(0f, 1f)
                invalidate()
            }

        var status: String = "Preparing your launcher"

        private var density = resources.displayMetrics.density
        private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val secondGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xD9091A2B.toInt()
        }
        private val panelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x4666C8EB
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF2FAFF.toInt()
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        private val secondaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF9DB8CF.toInt()
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6F8DA8.toInt()
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1A3045.toInt()
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x302E9CCB
        }
        private val shardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1A83DFFF
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val panel = RectF()
        private val logoTile = RectF()
        private val progressTrack = RectF()
        private val progressFill = RectF()
        private var starX = FloatArray(30)
        private var starY = FloatArray(30)
        private var starAlpha = IntArray(30)
        private var panelRadius = dp(24f)

        init {
            isClickable = true
            isFocusable = true
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            val random = Random(27L)
            for (i in starX.indices) {
                starX[i] = random.nextFloat()
                starY[i] = random.nextFloat()
                starAlpha[i] = 16 + random.nextInt(48)
            }
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            backgroundPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF102B43.toInt(), 0xFF08192B.toInt(), 0xFF040A14.toInt()),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
            glowPaint.shader = RadialGradient(
                w * 0.19f, h * 0.48f, w * 0.43f,
                intArrayOf(0x5060D8FF, 0x1454BDEB, 0x0007192B),
                null, Shader.TileMode.CLAMP
            )
            secondGlowPaint.shader = RadialGradient(
                w * 0.86f, h * 0.18f, w * 0.32f,
                intArrayOf(0x263E8DFF, 0x0C3E8DFF, 0x0007192B),
                null, Shader.TileMode.CLAMP
            )
            progressPaint.shader = LinearGradient(
                0f, 0f, w * 0.34f, 0f,
                intArrayOf(0xFF52C9F4.toInt(), 0xFF9BF4FF.toInt(), 0xFF6D9DFF.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            canvas.drawRect(0f, 0f, w, h, backgroundPaint)
            canvas.drawRect(0f, 0f, w, h, glowPaint)
            canvas.drawRect(0f, 0f, w, h, secondGlowPaint)
            drawBackdrop(canvas, w, h)
            drawMainPanel(canvas, w, h)
            drawBrandContent(canvas)
            drawFooter(canvas)

            if (isAttachedToWindow && !openedMain) {
                postInvalidateOnAnimation()
            }
        }

        private fun drawBackdrop(canvas: Canvas, w: Float, h: Float) {
            val time = (SystemClock.uptimeMillis() % 5200L).toFloat() / 5200f
            for (i in starX.indices) {
                val twinkle = 0.55f + 0.45f * sin((time * 2f + starX[i]) * (PI * 2).toFloat())
                starPaint.color = Color.argb((starAlpha[i] * twinkle).toInt(), 166, 226, 249)
                val radius = if (i % 5 == 0) dp(1.6f) else dp(0.8f)
                canvas.drawCircle(starX[i] * w, starY[i] * h, radius, starPaint)
            }

            val drift = sin(time * (PI * 2).toFloat()) * dp(9f)
            canvas.save()
            canvas.translate(drift, 0f)
            path.reset()
            path.moveTo(0f, h * 0.78f)
            path.lineTo(w * 0.16f, h * 0.52f)
            path.lineTo(w * 0.25f, h * 0.76f)
            path.lineTo(w * 0.12f, h)
            path.close()
            canvas.drawPath(path, shardPaint)

            path.reset()
            path.moveTo(w, h * 0.12f)
            path.lineTo(w * 0.84f, 0f)
            path.lineTo(w * 0.73f, h * 0.18f)
            path.lineTo(w * 0.9f, h * 0.34f)
            canvas.drawPath(path, shardPaint)
            canvas.restore()
        }

        private fun drawMainPanel(canvas: Canvas, w: Float, h: Float) {
            val panelWidth = min(w * 0.87f, dp(920f))
            val panelHeight = min(h * 0.78f, dp(440f))
            val left = (w - panelWidth) * 0.5f
            val top = (h - panelHeight) * 0.5f
            panel.set(left, top, left + panelWidth, top + panelHeight)
            canvas.drawRoundRect(panel, panelRadius, panelRadius, panelPaint)
            canvas.drawRoundRect(panel, panelRadius, panelRadius, panelStrokePaint)

            val innerGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x0E77D8F4
            }
            canvas.drawRoundRect(
                panel.left + dp(1f), panel.top + dp(1f),
                panel.right - dp(1f), panel.top + dp(78f),
                panelRadius, panelRadius, innerGlow
            )
        }

        private fun drawBrandContent(canvas: Canvas) {
            val cardWidth = panel.width()
            val cardHeight = panel.height()
            val centerY = panel.centerY() - dp(3f)
            val logoCenterX = panel.left + cardWidth * 0.205f
            val logoSize = min(dp(88f), cardHeight * 0.61f)
            logoTile.set(
                logoCenterX - logoSize * 0.5f,
                centerY - logoSize * 0.5f,
                logoCenterX + logoSize * 0.5f,
                centerY + logoSize * 0.5f
            )

            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    logoTile.left, logoTile.top, logoTile.right, logoTile.bottom,
                    intArrayOf(0xFF1D4664.toInt(), 0xFF0D243B.toInt()),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(logoTile, dp(22f), dp(22f), tilePaint)
            canvas.drawRoundRect(logoTile, dp(22f), dp(22f), panelStrokePaint)
            drawSnowflake(canvas, logoCenterX, centerY, logoSize * 0.31f)

            val textX = panel.left + cardWidth * 0.37f
            val titleBaseline = centerY - dp(19f)
            textPaint.textSize = dp(34f)
            textPaint.letterSpacing = 0.08f
            textPaint.setShadowLayer(dp(16f), 0f, 0f, 0x9075DFFF.toInt())
            canvas.drawText("ICE CLIENT", textX, titleBaseline, textPaint)
            textPaint.clearShadowLayer()

            secondaryPaint.textSize = dp(11.5f)
            secondaryPaint.letterSpacing = 0.12f
            canvas.drawText("PLAY. OPTIMIZE. ENJOY.", textX + dp(2f), centerY + dp(9f), secondaryPaint)

            mutedPaint.textSize = dp(8.5f)
            mutedPaint.letterSpacing = 0.15f
            canvas.drawText("YOUR BEDROCK EXPERIENCE, REFINED.", textX + dp(2f), centerY + dp(34f), mutedPaint)

            val barTop = centerY + dp(67f)
            val barWidth = min(panel.right - textX - dp(44f), dp(330f))
            progressTrack.set(textX + dp(2f), barTop, textX + dp(2f) + barWidth, barTop + dp(5f))
            canvas.drawRoundRect(progressTrack, dp(4f), dp(4f), trackPaint)

            val fillWidth = (progressTrack.width() * progress).coerceAtLeast(dp(3f))
            progressFill.set(
                progressTrack.left,
                progressTrack.top,
                progressTrack.left + fillWidth,
                progressTrack.bottom
            )
            canvas.drawRoundRect(progressFill, dp(4f), dp(4f), progressPaint)

            val highlightX = progressTrack.left + (progressTrack.width() * ((progress + 0.13f) % 1f))
            val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xBFFFFFFF.toInt()
            }
            canvas.drawCircle(highlightX, progressTrack.centerY(), dp(2.1f), highlight)

            secondaryPaint.textSize = dp(9f)
            secondaryPaint.letterSpacing = 0.01f
            canvas.drawText(status, textX + dp(2f), barTop + dp(25f), secondaryPaint)

            val chipRight = panel.right - dp(25f)
            val chipWidth = dp(123f)
            val chipHeight = dp(26f)
            val chip = RectF(chipRight - chipWidth, panel.top + dp(23f), chipRight, panel.top + dp(23f) + chipHeight)
            canvas.drawRoundRect(chip, dp(13f), dp(13f), chipPaint)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF78E8FF.toInt() }
            canvas.drawCircle(chip.left + dp(13f), chip.centerY(), dp(3f), dotPaint)
            mutedPaint.textSize = dp(7f)
            mutedPaint.letterSpacing = 0.09f
            canvas.drawText("ANDROID  •  BEDROCK", chip.left + dp(23f), chip.centerY() + dp(2.5f), mutedPaint)
        }

        private fun drawSnowflake(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x267BEAFF
                style = Paint.Style.STROKE
                strokeWidth = dp(7f)
                strokeCap = Paint.Cap.ROUND
            }
            val snow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE3FAFF.toInt()
                style = Paint.Style.STROKE
                strokeWidth = dp(2.7f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (arm in 0 until 6) {
                val angle = (arm * 60f - 90f) * (PI / 180.0).toFloat()
                val endX = cx + cos(angle) * radius
                val endY = cy + sin(angle) * radius
                canvas.drawLine(cx, cy, endX, endY, glow)
                canvas.drawLine(cx, cy, endX, endY, snow)

                val branchX = cx + cos(angle) * radius * 0.61f
                val branchY = cy + sin(angle) * radius * 0.61f
                val branchLength = radius * 0.27f
                for (side in listOf(-1f, 1f)) {
                    val branchAngle = angle + side * (PI / 3.4).toFloat()
                    val forkX = branchX + cos(branchAngle) * branchLength
                    val forkY = branchY + sin(branchAngle) * branchLength
                    canvas.drawLine(branchX, branchY, forkX, forkY, glow)
                    canvas.drawLine(branchX, branchY, forkX, forkY, snow)
                }
            }
            canvas.drawCircle(cx, cy, dp(3.4f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
            })
        }

        private fun drawFooter(canvas: Canvas) {
            mutedPaint.textSize = dp(7f)
            mutedPaint.letterSpacing = 0.17f
            canvas.drawText("ICE CLIENT", panel.left + dp(25f), panel.bottom - dp(18f), mutedPaint)
            val rightText = "INITIALIZING  •  ${appVersionLabel()}"
            val textWidth = mutedPaint.measureText(rightText)
            canvas.drawText(rightText, panel.right - dp(25f) - textWidth, panel.bottom - dp(18f), mutedPaint)
        }

        private fun dp(value: Float): Float = value * density
    }

    private fun appVersionLabel(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "ANDROID"
        } catch (_: Exception) {
            "ANDROID"
        }
    }
}
