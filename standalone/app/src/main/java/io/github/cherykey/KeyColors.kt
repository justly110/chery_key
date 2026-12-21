package io.github.cherykey

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/** 跟随系统深浅色的统一配色。 */
object KeyColors {
    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun c(context: Context, light: String, dark: String): Int =
        Color.parseColor(if (isDark(context)) dark else light)

    fun bgTop(context: Context) = c(context, "#E6EEFF", "#0E1117")
    fun bgMid(context: Context) = c(context, "#F0EAFF", "#131826")
    fun bgBot(context: Context) = c(context, "#F7F2FF", "#0E1117")
    fun card(context: Context) = c(context, "#CCFFFFFF", "#CC181D26")
    fun cardPanel(context: Context) = c(context, "#99FFFFFF", "#B3181D26")
    fun cardBorder(context: Context) = c(context, "#99FFFFFF", "#1EFFFFFF")
    fun panelBorder(context: Context) = c(context, "#B3FFFFFF", "#1EFFFFFF")
    fun text(context: Context) = c(context, "#1E2433", "#F5F7FA")
    fun muted(context: Context) = c(context, "#6B7385", "#94A3B8")
    fun accent(context: Context) = c(context, "#00A88F", "#2DD4BF")
    fun accentSoft(context: Context) = c(context, "#1A00A88F", "#1A2DD4BF")
    fun accentText(context: Context) = if (isDark(context)) Color.parseColor("#062A26") else Color.WHITE
    fun blue(context: Context) = c(context, "#3B82F6", "#60A5FA")
    fun blueSoft(context: Context) = c(context, "#1A3B82F6", "#1A60A5FA")
    fun purple(context: Context) = c(context, "#8B5CF6", "#A78BFA")
    fun purpleSoft(context: Context) = c(context, "#1A8B5CF6", "#1AA78BFA")
    fun green(context: Context) = c(context, "#10B981", "#34D399")
    fun greenSoft(context: Context) = c(context, "#1A10B981", "#1A34D399")
    fun amber(context: Context) = c(context, "#D97706", "#FBBF24")
    fun amberSoft(context: Context) = c(context, "#1AF59E0B", "#1AFBBF24")
    fun red(context: Context) = c(context, "#E5484D", "#F87171")
    fun redSoft(context: Context) = c(context, "#1AE5484D", "#1AF87171")
    fun grey(context: Context) = c(context, "#6B7280", "#94A3B8")
    fun greySoft(context: Context) = c(context, "#1A6B7280", "#1A94A3B8")
    fun warnBg(context: Context) = c(context, "#FFF4E5", "#3A2E1A")
    fun warnText(context: Context) = c(context, "#9A5B00", "#FBBF24")
    fun warnBorder(context: Context) = c(context, "#FFE0B2", "#66FBBF24")
    fun dangerBg(context: Context) = c(context, "#FFE8EA", "#3A1E22")
    fun dangerText(context: Context) = c(context, "#C0392B", "#FCA5A5")
    fun dangerBorder(context: Context) = c(context, "#FFD5D8", "#66F87171")
    fun pressRipple(context: Context) = c(context, "#1F1E2433", "#33FFFFFF")
    fun tileBg(context: Context) = c(context, "#E6FFFFFF", "#CC212835")
    fun tileBorder(context: Context) = c(context, "#CCFFFFFF", "#1EFFFFFF")
    fun logBg(context: Context) = c(context, "#66FFFFFF", "#80181D26")
    fun logBorder(context: Context) = c(context, "#66FFFFFF", "#1EFFFFFF")
    fun innerCircle(context: Context) = if (isDark(context)) Color.parseColor("#212835") else Color.WHITE
}
