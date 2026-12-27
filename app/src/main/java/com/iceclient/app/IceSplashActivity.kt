package com.iceclient.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** Branded first frame shown while Ice creates its main launcher screen. */
class IceSplashActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var openedMain = false

    private val updateStatus = Runnable {
        if (!isFinishing) statusLabel?.text = "Loading your launcher workspace…"
    }

    private var statusLabel: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(6, 17, 30)
        window.navigationBarColor = Color.rgb(5, 11, 21)
        window.setBackgroundDrawableResource(R.drawable.ice_splash_background)

        val root = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.ice_splash_background)
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(30), dp(22), dp(30), dp(22))
        }

        val markFrame = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(20, 48, 73), Color.rgb(13, 31, 52))
            ).also {
                it.cornerRadius = dp(28).toFloat()
                it.setStroke(dp(1), Color.rgb(55, 103, 135))
            }
        }
        val mark = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Ice Client snowflake logo"
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        markFrame.addView(mark, FrameLayout.LayoutParams(dp(104), dp(104), Gravity.CENTER))
        column.addView(markFrame, LinearLayout.LayoutParams(dp(124), dp(124)).apply {
            bottomMargin = dp(20)
        })

        val title = TextView(this).apply {
            text = "ICE CLIENT"
            textSize = 27f
            setTextColor(Color.rgb(241, 249, 255))
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
        }
        column.addView(title, LinearLayout.LayoutParams(-2, -2))

        val subtitle = TextView(this).apply {
            text = "PLAY. OPTIMIZE. ENJOY."
            textSize = 11f
            setTextColor(Color.rgb(155, 190, 214))
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
        }
        column.addView(subtitle, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(7)
        })

        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.rgb(101, 218, 246))
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(35, 61, 82))
        }
        column.addView(progress, LinearLayout.LayoutParams(dp(208), dp(5)).apply {
            topMargin = dp(28)
        })

        statusLabel = TextView(this).apply {
            text = "Preparing Ice Client…"
            textSize = 10f
            setTextColor(Color.rgb(137, 171, 196))
            gravity = Gravity.CENTER
        }
        column.addView(statusLabel, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(11)
        })

        val footer = TextView(this).apply {
            text = "ANDROID BEDROCK CLIENT"
            textSize = 8f
            letterSpacing = 0.16f
            setTextColor(Color.rgb(91, 126, 153))
            gravity = Gravity.CENTER
        }
        column.addView(footer, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(30)
        })

        root.addView(column, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        setContentView(root)

        handler.postDelayed(updateStatus, 350L)
        handler.postDelayed({ openMain() }, 1050L)
        root.setOnClickListener { openMain() }
    }

    private fun openMain() {
        if (openedMain || isFinishing) return
        openedMain = true
        handler.removeCallbacks(updateStatus)
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
