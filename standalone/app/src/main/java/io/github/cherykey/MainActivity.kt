package io.github.cherykey

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import cn.wfsever.chery.blekey.CheryBleKeyClient
import cn.wfsever.chery.blekey.provisioning.AuthorizationGate
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.Executors

/**
 * 离线蓝牙钥匙：只读取本地 chery_key.json，不登录、不联网。
 * 复用 chery-app 的 BLE SDK 完成扫描、配对、认证与控车。
 */
class MainActivity : Activity() {
    private companion object {
        const val FILE_NAME = "chery_key.json"
        const val MAX_KEY_FILE_BYTES = 65_536
        const val REQ_IMPORT = 1001
        const val REQ_PERMISSIONS = 1002
        const val REQ_ENABLE_BT = 1003
    }

    private val isDark: Boolean
        get() = KeyColors.isDark(this)
    private val BG_TOP get() = KeyColors.bgTop(this)
    private val BG_MID get() = KeyColors.bgMid(this)
    private val BG_BOT get() = KeyColors.bgBot(this)
    private val CARD get() = KeyColors.card(this)
    private val CARD_PANEL get() = KeyColors.cardPanel(this)
    private val CARD_BORDER get() = KeyColors.cardBorder(this)
    private val PANEL_BORDER get() = KeyColors.panelBorder(this)
    private val TEXT get() = KeyColors.text(this)
    private val MUTED get() = KeyColors.muted(this)
    private val ACCENT get() = KeyColors.accent(this)
    private val ACCENT_SOFT get() = KeyColors.accentSoft(this)
    private val ACCENT_TEXT get() = KeyColors.accentText(this)
    private val BLUE get() = KeyColors.blue(this)
    private val BLUE_SOFT get() = KeyColors.blueSoft(this)
    private val PURPLE get() = KeyColors.purple(this)
    private val PURPLE_SOFT get() = KeyColors.purpleSoft(this)
    private val GREEN get() = KeyColors.green(this)
    private val GREEN_SOFT get() = KeyColors.greenSoft(this)
    private val AMBER get() = KeyColors.amber(this)
    private val AMBER_SOFT get() = KeyColors.amberSoft(this)
    private val RED get() = KeyColors.red(this)
    private val RED_SOFT get() = KeyColors.redSoft(this)
    private val GREY get() = KeyColors.grey(this)
    private val GREY_SOFT get() = KeyColors.greySoft(this)
    private val WARN_BG get() = KeyColors.warnBg(this)
    private val WARN_TEXT get() = KeyColors.warnText(this)
    private val WARN_BORDER get() = KeyColors.warnBorder(this)
    private val DANGER_BG get() = KeyColors.dangerBg(this)
    private val DANGER_TEXT get() = KeyColors.dangerText(this)
    private val DANGER_BORDER get() = KeyColors.dangerBorder(this)
    private val PRESS_RIPPLE get() = KeyColors.pressRipple(this)
    private val TILE_BG get() = KeyColors.tileBg(this)
    private val TILE_BORDER get() = KeyColors.tileBorder(this)
    private val INNER_CIRCLE get() = KeyColors.innerCircle(this)

    private val ioExecutor = Executors.newSingleThreadExecutor()

    private var client: CheryBleKeyClient? = null
    private var state = CheryBleKeyClient.State.IDLE
    private var lastMessage = "导入 chery_key.json 后点击「连接」"
    private var pairingCode: String? = null
    private var lastRssi: Int? = null
    private var hasKeyFile = false
    private var importedSummary = "尚未导入 chery_key.json"

    private var summaryView: TextView? = null
    private var clearButton: TextView? = null
    private var statusTitleView: TextView? = null
    private var statusDetailView: TextView? = null
    private var rssiView: TextView? = null
    private var statusIconBg: View? = null
    private var statusIcon: ImageView? = null
    private var pairingBanner: LinearLayout? = null
    private var pairingCodeView: TextView? = null
    private var connectButton: TextView? = null
    private var controlHintView: TextView? = null
    private var logButton: TextView? = null
    private val controlButtons = mutableListOf<View>()
    private val controlLabels = mutableListOf<TextView>()

    private val sessionReady: Boolean
        get() = state == CheryBleKeyClient.State.SESSION_ESTABLISHED ||
            state == CheryBleKeyClient.State.IDENTITY_PENDING ||
            state == CheryBleKeyClient.State.IDENTITY_CONFIRMED ||
            state == CheryBleKeyClient.State.AUTHENTICATED_STATUS

    private val connectionActive: Boolean
        get() = state == CheryBleKeyClient.State.SCANNING ||
            state == CheryBleKeyClient.State.CONNECTING ||
            state == CheryBleKeyClient.State.DISCOVERING ||
            state == CheryBleKeyClient.State.SUBSCRIBING ||
            state == CheryBleKeyClient.State.AUTHENTICATING ||
            state == CheryBleKeyClient.State.PAIRING_REQUIRED ||
            sessionReady

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        applySystemBars()
        loadSavedSummary()
        val gate = AuthorizationGate { _, _ -> }
        client = CheryBleKeyClient(applicationContext, gate, object : CheryBleKeyClient.Listener {
            override fun onState(state: CheryBleKeyClient.State, message: String) {
                this@MainActivity.state = state
                lastMessage = message
                if (state == CheryBleKeyClient.State.FAILED ||
                    state == CheryBleKeyClient.State.STOPPED ||
                    state == CheryBleKeyClient.State.IDLE
                ) {
                    pairingCode = null
                    lastRssi = null
                }
                appendLog("${stateLabel(state)}：$message")
                updateUi()
            }

            override fun onPairingCode(code: String?) {
                pairingCode = code
                if (code != null) appendLog("收到系统蓝牙配对码，请在系统弹窗中输入")
                updateUi()
            }

            override fun onIdentityResult(confirmed: Boolean, result: Int, reason: Int) {
                appendLog(if (confirmed) "车辆已确认本机身份" else "车辆未确认本机身份（result=$result, reason=$reason）")
            }

            override fun onAuthenticatedStatus(plaintext: ByteArray) {
                appendLog("已收到车辆加密状态（${plaintext.size} 字节）")
            }

            override fun onRssiUpdated(rssi: Int) {
                lastRssi = rssi
                updateRssi()
            }
        })
        updateUi()
    }

    override fun onDestroy() {
        client?.close()
        client = null
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(28))
            setBackgroundColor(Color.TRANSPARENT)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(BG_TOP, BG_MID, BG_BOT)
            )
            addView(root)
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
                v.setPadding(0, top, 0, bottom)
                insets
            }
        }

        root.addView(TextView(this).apply {
            text = "蓝牙钥匙"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(TEXT)
            setPadding(dp(2), dp(4), 0, dp(10))
        })

        // 紧凑钥匙文件区
        val importCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(8), dp(8))
            background = rounded(CARD, 20, CARD_BORDER)
            elevation = dp(1).toFloat()
        }
        importCard.addView(iconCircle(R.drawable.ic_action_key, 36, 18, ACCENT_SOFT, ACCENT))
        summaryView = TextView(this).apply {
            textSize = 13f
            setTextColor(TEXT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10), 0, dp(8), 0)
        }
        importCard.addView(summaryView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val importButton = pillButton("导入", 12f, ACCENT, ACCENT_TEXT, ACCENT, 32, 12)
        importButton.setOnClickListener { pickKeyFile() }
        importCard.addView(importButton)
        clearButton = TextView(this).apply {
            text = "清除"
            textSize = 12f
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32))
            isClickable = true
            isFocusable = true
            setOnClickListener { confirmClearKey() }
        }
        importCard.addView(clearButton)
        root.addView(importCard, matchWrap(top = dp(10)))

        // 紧凑连接状态区
        val connectionCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(CARD, 22, CARD_BORDER)
            elevation = dp(1).toFloat()
        }
        val statusBox = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            background = oval(GREY_SOFT)
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_action_bluetooth)
                setColorFilter(GREY)
                layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            })
        }
        statusIconBg = statusBox
        statusIcon = statusBox.getChildAt(0) as ImageView
        connectionCard.addView(statusBox)
        val statusColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
        }
        statusTitleView = TextView(this).apply {
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(TEXT)
        }
        statusColumn.addView(statusTitleView)
        statusDetailView = TextView(this).apply {
            textSize = 12f
            setTextColor(MUTED)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        }
        statusColumn.addView(statusDetailView)
        rssiView = TextView(this).apply {
            textSize = 11f
            setTextColor(ACCENT)
            setPadding(0, dp(2), 0, 0)
        }
        statusColumn.addView(rssiView)
        connectionCard.addView(statusColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        connectButton = pillButton("连接", 13f, ACCENT, ACCENT_TEXT, ACCENT, 38, 16)
        connectButton!!.setOnClickListener { onConnectClicked() }
        connectionCard.addView(connectButton)
        root.addView(connectionCard, matchWrap(top = dp(10)))

        pairingBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(WARN_BG, 18, WARN_BORDER)
            visibility = View.GONE
        }
        pairingBanner!!.addView(TextView(this).apply {
            text = "蓝牙系统配对码"
            textSize = 12f
            setTextColor(WARN_TEXT)
            setTypeface(typeface, Typeface.BOLD)
        })
        pairingCodeView = TextView(this).apply {
            textSize = 30f
            setTextColor(WARN_TEXT)
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.12f
            setPadding(0, dp(2), 0, dp(2))
        }
        pairingBanner!!.addView(pairingCodeView)
        pairingBanner!!.addView(TextView(this).apply {
            text = "请在系统蓝牙配对弹窗中输入此六位码"
            textSize = 12f
            setTextColor(WARN_TEXT)
        })
        root.addView(pairingBanner, matchWrap(top = dp(10)))

        // 车辆控制
        val controlHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), 0)
        }
        controlHeader.addView(TextView(this).apply {
            text = "车辆控制"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(TEXT)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        controlHintView = TextView(this).apply {
            textSize = 12f
            setTextColor(MUTED)
            gravity = Gravity.END
        }
        controlHeader.addView(controlHintView)
        root.addView(controlHeader, matchWrap(top = dp(18)))

        val controlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(16), dp(12), dp(14))
            background = rounded(CARD_PANEL, 30, PANEL_BORDER)
            elevation = dp(1).toFloat()
        }
        val primaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        primaryRow.addView(
            primaryAction(R.drawable.ic_action_lock, "上锁", CheryBleKeyClient.ControlCommand.LOCK, false, BLUE),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        primaryRow.addView(
            primaryAction(R.drawable.ic_action_power, "启动车辆", CheryBleKeyClient.ControlCommand.ENGINE_START, true, TEXT),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        primaryRow.addView(
            primaryAction(R.drawable.ic_action_unlock, "解锁", CheryBleKeyClient.ControlCommand.UNLOCK, false, BLUE),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        controlCard.addView(primaryRow)

        val ventTile = tileAction(R.drawable.ic_action_vent, "车窗通风", CheryBleKeyClient.ControlCommand.WINDOW_VENT, ACCENT, ACCENT_SOFT)
        val closeTile = tileAction(R.drawable.ic_action_window_close, "关车窗", CheryBleKeyClient.ControlCommand.WINDOW_CLOSE, BLUE, BLUE_SOFT)
        controlCard.addView(twoColumnRow(ventTile, closeTile, top = dp(12)))
        val trunkTile = tileAction(R.drawable.ic_action_trunk, "开尾门", CheryBleKeyClient.ControlCommand.TRUNK_OPEN, PURPLE, PURPLE_SOFT)
        val trunkCloseTile = tileAction(R.drawable.ic_action_trunk, "关尾门", CheryBleKeyClient.ControlCommand.TRUNK_CLOSE, PURPLE, PURPLE_SOFT)
        controlCard.addView(twoColumnRow(trunkTile, trunkCloseTile, top = dp(10)))
        val findTile = tileAction(R.drawable.ic_action_horn, "寻车", CheryBleKeyClient.ControlCommand.FIND_CAR, BLUE, BLUE_SOFT)
        val stopTile = tileAction(R.drawable.ic_action_power, "熄火", CheryBleKeyClient.ControlCommand.ENGINE_STOP, RED, RED_SOFT)
        controlCard.addView(twoColumnRow(findTile, stopTile, top = dp(10)))
        root.addView(controlCard, matchWrap(top = dp(8)))

        logButton = pillButton("连接记录", 12f, CARD_PANEL, MUTED, CARD_BORDER, 32, 14).apply {
            setOnClickListener { startActivity(Intent(this@MainActivity, LogActivity::class.java)) }
        }
        root.addView(logButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)).apply {
            topMargin = dp(12)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        return scroll
    }

    private fun primaryAction(
        iconRes: Int,
        label: String,
        command: CheryBleKeyClient.ControlCommand,
        large: Boolean,
        iconTint: Int
    ): LinearLayout {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val holder = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(96))
        }
        val clickable: View
        if (large) {
            val ring = FrameLayout(this).apply {
                background = rippleOval(BLUE_SOFT)
                isClickable = true
                isFocusable = true
            }
            val inner = FrameLayout(this).apply {
                background = oval(INNER_CIRCLE)
                elevation = dp(4).toFloat()
                ovalOutline(this)
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(iconRes)
                    setColorFilter(iconTint)
                    layoutParams = FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER)
                })
            }
            ring.addView(inner, FrameLayout.LayoutParams(dp(78), dp(78), Gravity.CENTER))
            holder.addView(ring, FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER))
            clickable = ring
        } else {
            val circle = FrameLayout(this).apply {
                background = rippleOval(INNER_CIRCLE, CARD_BORDER, 1)
                elevation = dp(3).toFloat()
                ovalOutline(this)
                isClickable = true
                isFocusable = true
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(iconRes)
                    setColorFilter(iconTint)
                    layoutParams = FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER)
                })
            }
            holder.addView(circle, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))
            clickable = circle
        }
        column.addView(holder)
        val labelView = TextView(this).apply {
            text = label
            textSize = if (large) 15f else 14f
            setTextColor(TEXT)
            gravity = Gravity.CENTER
            setTypeface(typeface, if (large) Typeface.BOLD else Typeface.NORMAL)
            setPadding(0, dp(6), 0, 0)
        }
        column.addView(labelView)
        clickable.setOnClickListener { triggerControl(command) }
        controlButtons.add(clickable)
        controlLabels.add(labelView)
        return column
    }

    private fun tileAction(
        iconRes: Int,
        label: String,
        command: CheryBleKeyClient.ControlCommand,
        tint: Int,
        bg: Int
    ): LinearLayout {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(12))
            background = rippleRounded(TILE_BG, 22, TILE_BORDER)
            elevation = dp(1).toFloat()
            roundOutline(this, 22)
            isClickable = true
            isFocusable = true
            setOnClickListener { triggerControl(command) }
        }
        tile.addView(iconCircle(iconRes, 42, 22, bg, tint))
        val labelView = TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(TEXT)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        tile.addView(labelView)
        controlButtons.add(tile)
        return tile
    }

    private fun wideTileAction(
        iconRes: Int,
        label: String,
        command: CheryBleKeyClient.ControlCommand,
        tint: Int,
        bg: Int
    ): LinearLayout {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rippleRounded(TILE_BG, 20, TILE_BORDER)
            elevation = dp(1).toFloat()
            roundOutline(this, 20)
            isClickable = true
            isFocusable = true
            setOnClickListener { triggerControl(command) }
        }
        tile.addView(iconCircle(iconRes, 36, 20, bg, tint))
        val labelView = TextView(this).apply {
            text = label
            textSize = 15f
            setTextColor(TEXT)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), 0, 0, 0)
        }
        tile.addView(labelView)
        controlButtons.add(tile)
        return tile
    }

    private fun twoColumnRow(left: View, right: View, top: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = matchWrap(top = top)
        }
        row.addView(left, LinearLayout.LayoutParams(0, dp(92), 1f))
        row.addView(right, LinearLayout.LayoutParams(0, dp(92), 1f).apply { leftMargin = dp(10) })
        return row
    }

    private fun iconCircle(resId: Int, circleDp: Int, iconDp: Int, bg: Int, tint: Int): FrameLayout =
        FrameLayout(this).apply {
            background = oval(bg)
            layoutParams = LinearLayout.LayoutParams(dp(circleDp), dp(circleDp))
            addView(ImageView(this@MainActivity).apply {
                setImageResource(resId)
                setColorFilter(tint)
                layoutParams = FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER)
            })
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

    private fun matchWrap(top: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = top
        }

    private fun oval(fill: Int, stroke: Int = Color.TRANSPARENT, strokeDp: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            if (strokeDp > 0) setStroke(dp(strokeDp), stroke)
        }

    private fun rounded(fill: Int, radiusDp: Int, stroke: Int, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            if (strokeDp > 0) setStroke(dp(strokeDp), stroke)
        }

    private fun rippleOval(fill: Int, stroke: Int = Color.TRANSPARENT, strokeDp: Int = 0): RippleDrawable {
        val content = oval(fill, stroke, strokeDp)
        val mask = oval(Color.WHITE)
        return RippleDrawable(ColorStateList.valueOf(PRESS_RIPPLE), content, mask)
    }

    private fun rippleRounded(fill: Int, radiusDp: Int, stroke: Int, strokeDp: Int = 1): RippleDrawable {
        val content = rounded(fill, radiusDp, stroke, strokeDp)
        val mask = rounded(Color.WHITE, radiusDp, Color.TRANSPARENT, 0)
        return RippleDrawable(ColorStateList.valueOf(PRESS_RIPPLE), content, mask)
    }

    private fun ovalOutline(view: View) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setOval(0, 0, v.width, v.height)
            }
        }
    }

    private fun roundOutline(view: View, radiusDp: Int) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, dp(radiusDp).toFloat())
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun applySystemBars() {
        window.statusBarColor = BG_TOP
        window.navigationBarColor = BG_BOT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appearance = if (isDark) 0 else
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(appearance, appearance)
        } else {
            @Suppress("DEPRECATION")
            val lightBars = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (isDark) {
                window.decorView.systemUiVisibility and lightBars.inv()
            } else {
                window.decorView.systemUiVisibility or lightBars
            }
        }
    }

    private fun stateLabel(state: CheryBleKeyClient.State): String = when (state) {
        CheryBleKeyClient.State.IDLE -> "未连接"
        CheryBleKeyClient.State.SCANNING -> "正在扫描车辆"
        CheryBleKeyClient.State.CONNECTING -> "正在连接车辆"
        CheryBleKeyClient.State.DISCOVERING -> "正在发现服务"
        CheryBleKeyClient.State.SUBSCRIBING -> "正在订阅通知"
        CheryBleKeyClient.State.AUTHENTICATING -> "正在认证钥匙"
        CheryBleKeyClient.State.SESSION_ESTABLISHED -> "加密会话已建立"
        CheryBleKeyClient.State.IDENTITY_PENDING -> "正在等待车辆确认身份"
        CheryBleKeyClient.State.IDENTITY_CONFIRMED -> "车辆已确认身份"
        CheryBleKeyClient.State.AUTHENTICATED_STATUS -> "已连接车辆"
        CheryBleKeyClient.State.PAIRING_REQUIRED -> "等待系统蓝牙配对"
        CheryBleKeyClient.State.FAILED -> "连接失败"
        CheryBleKeyClient.State.STOPPED -> "已断开"
    }

    private fun statusTone(state: CheryBleKeyClient.State): Pair<Int, Int> = when (state) {
        CheryBleKeyClient.State.IDLE,
        CheryBleKeyClient.State.STOPPED -> GREY_SOFT to GREY
        CheryBleKeyClient.State.SCANNING,
        CheryBleKeyClient.State.CONNECTING,
        CheryBleKeyClient.State.DISCOVERING,
        CheryBleKeyClient.State.SUBSCRIBING,
        CheryBleKeyClient.State.AUTHENTICATING,
        CheryBleKeyClient.State.IDENTITY_PENDING -> BLUE_SOFT to BLUE
        CheryBleKeyClient.State.SESSION_ESTABLISHED,
        CheryBleKeyClient.State.IDENTITY_CONFIRMED,
        CheryBleKeyClient.State.AUTHENTICATED_STATUS -> GREEN_SOFT to GREEN
        CheryBleKeyClient.State.PAIRING_REQUIRED -> AMBER_SOFT to AMBER
        CheryBleKeyClient.State.FAILED -> RED_SOFT to RED
    }

    private fun updateUi() {
        summaryView?.text = importedSummary
        clearButton?.apply {
            isEnabled = hasKeyFile
            alpha = if (hasKeyFile) 1f else 0.4f
        }
        statusTitleView?.text = stateLabel(state)
        statusDetailView?.text = lastMessage
        updateRssi()
        val (toneBg, toneFg) = statusTone(state)
        statusIconBg?.background = oval(toneBg)
        statusIcon?.setColorFilter(toneFg)

        pairingBanner?.visibility = if (pairingCode.isNullOrEmpty()) View.GONE else View.VISIBLE
        pairingCodeView?.text = pairingCode.orEmpty()

        connectButton?.apply {
            val active = connectionActive
            text = if (active) "断开" else "连接"
            isEnabled = active || hasKeyFile
            alpha = if (isEnabled) 1f else 0.45f
            setTextColor(if (active) DANGER_TEXT else ACCENT_TEXT)
            background = if (active) {
                rippleRounded(DANGER_BG, 19, DANGER_BORDER)
            } else {
                rippleRounded(ACCENT, 19, ACCENT, 0)
            }
        }

        controlHintView?.text = if (sessionReady) "已连接，可发送指令" else "连接后可用"
        controlButtons.forEach { button ->
            button.isEnabled = sessionReady
            button.alpha = if (sessionReady) 1f else 0.68f
        }
        controlLabels.forEach { label ->
            label.alpha = if (sessionReady) 1f else 0.8f
        }

        logButton?.text = if (KeyLog.count() > 0) "连接记录 · ${KeyLog.count()}" else "连接记录"

        if (connectionActive || pairingCode != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun updateRssi() {
        rssiView?.text = lastRssi?.let { "信号 $it dBm" }.orEmpty()
    }

    private fun appendLog(message: String) {
        KeyLog.append(message)
    }

    private fun loadSavedSummary() {
        val file = File(filesDir, FILE_NAME)
        if (!file.isFile) {
            hasKeyFile = false
            importedSummary = "尚未导入 chery_key.json"
            return
        }
        try {
            val data = KeyData.parse(file.readText(Charsets.UTF_8))
            importedSummary = data.summary()
            data.destroy()
            hasKeyFile = true
        } catch (e: Exception) {
            hasKeyFile = false
            importedSummary = "钥匙文件无法解析，请重新导入"
        }
    }

    private fun pickKeyFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
        try {
            startActivityForResult(intent, REQ_IMPORT)
        } catch (e: Exception) {
            showError("无法打开文件选择器：${e.message ?: "未知错误"}")
        }
    }

    private fun handleImport(uri: Uri) {
        ioExecutor.execute {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_KEY_FILE_BYTES) }
                    ?: throw KeyJsonException("无法读取所选文件")
                val text = String(bytes, Charsets.UTF_8)
                val data = KeyData.parse(text)
                val summary = data.summary()
                data.destroy()
                val target = File(filesDir, FILE_NAME)
                val temp = File(filesDir, "$FILE_NAME.tmp")
                try {
                    FileOutputStream(temp).use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    if (!temp.renameTo(target)) {
                        target.delete()
                        if (!temp.renameTo(target)) throw KeyJsonException("保存钥匙文件失败")
                    }
                } catch (e: Exception) {
                    temp.delete()
                    throw e
                }
                runOnUiThread {
                    hasKeyFile = true
                    importedSummary = summary
                    appendLog("已导入 chery_key.json")
                    updateUi()
                }
            } catch (e: Exception) {
                runOnUiThread { showError("导入失败：${e.message ?: "未知错误"}") }
            }
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw KeyJsonException("文件超过 ${maxBytes / 1024} KB 限制")
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private fun confirmClearKey() {
        if (!hasKeyFile) {
            toast("尚未导入钥匙")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("清除本机钥匙？")
            .setMessage("将停止当前连接并删除本机保存的 chery_key.json。")
            .setNegativeButton("取消", null)
            .setPositiveButton("清除") { _, _ -> clearKey() }
            .show()
    }

    private fun clearKey() {
        client?.stop()
        state = CheryBleKeyClient.State.IDLE
        lastMessage = "已清除本机钥匙"
        pairingCode = null
        lastRssi = null
        File(filesDir, FILE_NAME).delete()
        File(filesDir, "$FILE_NAME.tmp").delete()
        hasKeyFile = false
        importedSummary = "尚未导入 chery_key.json"
        appendLog("已清除本机钥匙")
        updateUi()
    }

    private fun onConnectClicked() {
        if (connectionActive) {
            client?.stop()
            lastMessage = "正在断开连接…"
            updateUi()
            return
        }
        if (!hasKeyFile) {
            toast("请先导入 chery_key.json")
            return
        }
        requestPermissionsThenConnect()
    }

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun requestPermissionsThenConnect() {
        val missing = requiredPermissions().filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), REQ_PERMISSIONS)
            return
        }
        ensureBluetoothThenConnect()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_PERMISSIONS) return
        if (requiredPermissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            ensureBluetoothThenConnect()
        } else {
            showError("需要蓝牙权限才能扫描并连接车辆。")
        }
    }

    private fun ensureBluetoothThenConnect() {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            showError("此设备不支持蓝牙。")
            return
        }
        if (!adapter.isEnabled) {
            try {
                startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_ENABLE_BT)
            } catch (e: Exception) {
                showError("无法请求打开蓝牙：${e.message ?: "未知错误"}")
            }
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val location = getSystemService(LocationManager::class.java)
            val enabled = location?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
                location?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
            if (!enabled) {
                AlertDialog.Builder(this)
                    .setTitle("需要开启系统定位")
                    .setMessage("Android 11 及以下扫描低功耗蓝牙需要打开系统定位开关。")
                    .setNegativeButton("仍然尝试") { _, _ -> startConnection() }
                    .setPositiveButton("打开定位设置") { _, _ ->
                        runCatching { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    }
                    .show()
                return
            }
        }
        startConnection()
    }

    private fun startConnection() {
        val file = File(filesDir, FILE_NAME)
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            showError("读取钥匙文件失败，请重新导入。")
            return
        }
        val data = try {
            KeyData.parse(text)
        } catch (e: Exception) {
            showError("钥匙文件无效：${e.message ?: "未知错误"}")
            return
        }
        val material = data.newMaterial()
        val currentClient = client
        if (currentClient == null) {
            material.destroy()
            data.destroy()
            showError("蓝牙客户端不可用，请重新打开应用。")
            return
        }
        pairingCode = null
        lastRssi = null
        lastMessage = "正在启动连接…"
        appendLog("开始连接 ${data.advertisedName}")
        try {
            currentClient.connect(data.target, material, data.identity, monitorMillis = 0L)
        } catch (e: Exception) {
            showError("无法开始连接：${e.message ?: "参数无效"}")
        } finally {
            material.destroy()
            data.destroy()
        }
        updateUi()
    }

    private fun triggerControl(command: CheryBleKeyClient.ControlCommand) {
        val currentClient = client
        if (currentClient == null || !sessionReady) {
            toast("请先连接车辆并建立加密会话")
            return
        }
        val execute: () -> Unit = {
            currentClient.sendControl(command) { ok, message ->
                toast(message)
                appendLog(if (ok) message else "发送失败：$message")
            }
        }
        if (command == CheryBleKeyClient.ControlCommand.ENGINE_START ||
            command == CheryBleKeyClient.ControlCommand.ENGINE_STOP ||
            command == CheryBleKeyClient.ControlCommand.TRUNK_OPEN ||
            command == CheryBleKeyClient.ControlCommand.TRUNK_CLOSE
        ) {
            AlertDialog.Builder(this)
                .setTitle("确认${command.title}？")
                .setMessage("将通过近场蓝牙直接向车辆发送「${command.title}」指令，请确保车辆周围安全。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确认执行") { _, _ -> execute() }
                .show()
        } else {
            execute()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_IMPORT -> if (resultCode == RESULT_OK) data?.data?.let { handleImport(it) }
            REQ_ENABLE_BT -> if (resultCode == RESULT_OK) ensureBluetoothThenConnect()
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun showError(message: String) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle("提示")
            .setMessage(message)
            .setPositiveButton("确定", null)
            .show()
    }
}
