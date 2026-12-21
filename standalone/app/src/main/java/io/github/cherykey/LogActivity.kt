package io.github.cherykey

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** 独立连接日志页面，跟随系统深浅色，实时显示共享日志。 */
class LogActivity : Activity() {
    private lateinit var logView: TextView
    private lateinit var scrollView: ScrollView
    private val listener: () -> Unit = {
        runOnUiThread { renderLog() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        applySystemBars()
        KeyLog.addListener(listener)
        renderLog()
    }

    override fun onDestroy() {
        KeyLog.removeListener(listener)
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(KeyColors.bgTop(this@LogActivity), KeyColors.bgMid(this@LogActivity), KeyColors.bgBot(this@LogActivity))
            )
            setOnApplyWindowInsetsListener { v, insets ->
                val top: Int
                val bottom: Int
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    top = bars.top
                    bottom = bars.bottom
                } else {
                    @Suppress("DEPRECATION")
                    top = insets.systemWindowInsetTop
                    @Suppress("DEPRECATION")
                    bottom = insets.systemWindowInsetBottom
                }
                v.setPadding(dp(18), top + dp(8), dp(18), bottom + dp(18))
                insets
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = pillButton("返回", 13f, KeyColors.cardPanel(this), KeyColors.text(this), KeyColors.cardBorder(this), 36, 14).apply {
            setOnClickListener { finish() }
        }
        header.addView(back)
        header.addView(TextView(this).apply {
            text = "连接记录"
            textSize = 20f
            setTextColor(KeyColors.text(this@LogActivity))
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val clear = pillButton("清空", 13f, KeyColors.cardPanel(this), KeyColors.dangerText(this), KeyColors.cardBorder(this), 36, 14).apply {
            setOnClickListener { KeyLog.clear() }
        }
        header.addView(clear)
        root.addView(header)

        scrollView = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(KeyColors.logBg(this@LogActivity), 18, KeyColors.logBorder(this@LogActivity))
        }
        logView = TextView(this).apply {
            textSize = 11.5f
            setTextColor(KeyColors.text(this@LogActivity))
            setTypeface(Typeface.MONOSPACE)
            setLineSpacing(0f, 1.2f)
            setTextIsSelectable(true)
        }
        scrollView.addView(logView)
        root.addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(12)
        })

        return root
    }

    private fun renderLog() {
        val lines = KeyLog.snapshot()
        logView.text = if (lines.isEmpty()) "暂无连接记录" else lines.joinToString("\n")
        logView.setTextColor(if (lines.isEmpty()) KeyColors.muted(this) else KeyColors.text(this))
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun pillButton(
        label: String,
        sizeSp: Float,
        fill: Int,
        textColor: Int,
        stroke: Int,
        heightDp: Int,
        paddingH: Int
    ): TextView = TextView(this).apply {
        text = label
        textSize = sizeSp
        setTextColor(textColor)
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        background = rippleRounded(fill, heightDp / 2, stroke)
        setPadding(dp(paddingH), 0, dp(paddingH), 0)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(heightDp))
        isClickable = true
        isFocusable = true
    }

    private fun rounded(fill: Int, radiusDp: Int, stroke: Int, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            if (strokeDp > 0) setStroke(dp(strokeDp), stroke)
        }

    private fun rippleRounded(fill: Int, radiusDp: Int, stroke: Int, strokeDp: Int = 1): RippleDrawable {
        val content = rounded(fill, radiusDp, stroke, strokeDp)
        val mask = rounded(Color.WHITE, radiusDp, Color.TRANSPARENT, 0)
        return RippleDrawable(ColorStateList.valueOf(KeyColors.pressRipple(this)), content, mask)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun applySystemBars() {
        window.statusBarColor = KeyColors.bgTop(this)
        window.navigationBarColor = KeyColors.bgBot(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appearance = if (KeyColors.isDark(this)) 0 else
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(appearance, appearance)
        } else {
            @Suppress("DEPRECATION")
            val lightBars = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (KeyColors.isDark(this)) {
                window.decorView.systemUiVisibility and lightBars.inv()
            } else {
                window.decorView.systemUiVisibility or lightBars
            }
        }
    }
}
