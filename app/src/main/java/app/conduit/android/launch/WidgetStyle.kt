package app.conduit.android.launch

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import app.conduit.android.R
import app.conduit.android.data.tr
import app.conduit.android.ui.theme.AppearanceSettings
import androidx.compose.ui.graphics.toArgb

/*
 * The shared widget appearance system (docs/widgets/DESIGN.md). Everything here
 * is pure choice and arithmetic: the widgets, the bitmaps in WidgetArt and the
 * configuration preview all read the same plans, so what the preview shows is
 * what the home screen draws. Future widgets reuse it by calling [widgetPalette]
 * and a plan function.
 */

enum class WidgetTheme(val key: String, val defaultOpacity: Int, val defaultShape: AvatarShape) {
    JARVIS("jarvis", 92, AvatarShape.CIRCLE),
    TERMINAL("terminal", 94, AvatarShape.ROUNDED),
    AMOLED("amoled", 100, AvatarShape.CIRCLE),
    MATERIAL_YOU("material", 100, AvatarShape.CIRCLE);

    val title: String get() = when (this) {
        JARVIS -> tr("JARVIS HUD")
        TERMINAL -> tr("Retro terminal")
        AMOLED -> tr("AMOLED")
        MATERIAL_YOU -> tr("Material You")
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: MATERIAL_YOU
    }
}

enum class WidgetLayout(val key: String) {
    AUTO("auto"), HORIZONTAL("horizontal"), GRID("grid"), LIST("list");

    val title: String get() = when (this) {
        AUTO -> tr("Automatic")
        HORIZONTAL -> tr("Horizontal")
        GRID -> tr("Grid")
        LIST -> tr("List")
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class AvatarSize(val key: String) {
    AUTO("auto"), SMALL("small"), MEDIUM("medium"), LARGE("large");

    val title: String get() = when (this) {
        AUTO -> tr("Automatic")
        SMALL -> tr("Small")
        MEDIUM -> tr("Medium")
        LARGE -> tr("Large")
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class AvatarShape(val key: String) {
    CIRCLE("circle"), ROUNDED("rounded");

    val title: String get() = if (this == CIRCLE) tr("Circle") else tr("Rounded square")

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: CIRCLE
    }
}

/** Dimensions the preview can show; the contract's compact, standard and expanded targets. */
enum class PreviewSize(val widthDp: Int, val heightDp: Int) {
    COMPACT(240, 110), STANDARD(340, 180), EXPANDED(340, 300);

    val title: String get() = when (this) {
        COMPACT -> tr("Compact")
        STANDARD -> tr("Standard")
        EXPANDED -> tr("Expanded")
    }
}

internal const val MIN_OPACITY = 30
internal const val WIDGET_PADDING_DP = 10
internal const val DOCK_HEADER_DP = 48
private const val MIN_TILE_DP = 56
private const val LABEL_DP = 18
private const val MIN_TEXT_CONTRAST = 4.5
private const val MIN_ACCENT_CONTRAST = 3.0
private const val UNKNOWN_WIDTH_DP = 180
private const val UNKNOWN_HEIGHT_DP = 110

/** Colours of one theme, all opaque. The panel's opacity is applied when it is drawn. */
internal data class WidgetPalette(
    val background: Int,
    val surface: Int,
    val accent: Int,
    val text: Int,
    val secondary: Int,
    val border: Int,
) {
    /** A soft fill in the accent, for tonal buttons. */
    val accentContainer: Int get() = ColorUtils.blendARGB(surface, accent, 0.28f)
}

private fun systemDark(context: Context) =
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** Moves [color] toward white or black until it reads at [ratio]:1 on [background]. */
internal fun ensureContrast(color: Int, background: Int, ratio: Double): Int {
    val target = if (ColorUtils.calculateLuminance(background) < 0.5) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    var fixed = color or 0xFF000000.toInt()
    var step = 0
    while (ColorUtils.calculateContrast(fixed, background) < ratio && step++ < 10) {
        fixed = ColorUtils.blendARGB(fixed, target, 0.15f)
    }
    return fixed
}

/**
 * The palette a widget draws with. JARVIS, terminal and AMOLED are fixed.
 * Material You uses the system's dynamic colours on Android 12 and later, and
 * Conduit's own light and dark palettes before that. A custom accent is nudged
 * until it has 3:1 contrast on the background.
 */
internal fun widgetPalette(context: Context, settings: WidgetSettings): WidgetPalette {
    val base = when (settings.theme) {
        WidgetTheme.JARVIS -> WidgetPalette(0xFF07121C.toInt(), 0xFF102838.toInt(), 0xFF47DFFF.toInt(), 0xFFE0F7FF.toInt(), 0xFF7496A9.toInt(), 0xFF28576C.toInt())
        WidgetTheme.TERMINAL -> WidgetPalette(0xFF081208.toInt(), 0xFF142713.toInt(), 0xFF9BF66A.toInt(), 0xFFB8F59B.toInt(), 0xFF7CB65B.toInt(), 0xFF456B32.toInt())
        WidgetTheme.AMOLED -> WidgetPalette(0xFF000000.toInt(), 0xFF101010.toInt(), 0xFFFFFFFF.toInt(), 0xFFF5F5F5.toInt(), 0xFF929292.toInt(), 0xFF292929.toInt())
        WidgetTheme.MATERIAL_YOU -> materialPalette(context, settings.isDark(AppearanceSettings.preference, systemDark(context)))
    }
    val accent = settings.accent?.let { ensureContrast(it, base.background, MIN_ACCENT_CONTRAST) } ?: base.accent
    return base.copy(accent = accent)
}

private fun materialPalette(context: Context, dark: Boolean): WidgetPalette {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        fun c(id: Int) = context.getColor(id)
        return if (dark) WidgetPalette(
            c(android.R.color.system_neutral1_900), c(android.R.color.system_neutral2_800), c(android.R.color.system_accent1_200),
            c(android.R.color.system_neutral1_50), c(android.R.color.system_neutral2_300), c(android.R.color.system_neutral2_700),
        ) else WidgetPalette(
            c(android.R.color.system_neutral1_10), c(android.R.color.system_neutral2_100), c(android.R.color.system_accent1_600),
            c(android.R.color.system_neutral1_900), c(android.R.color.system_neutral2_700), c(android.R.color.system_neutral2_300),
        )
    }
    val background = context.getColor(if (dark) R.color.widget_surface_dark else R.color.widget_surface_light)
    val text = context.getColor(if (dark) R.color.widget_text_dark else R.color.widget_text_light)
    val accent = ensureContrast(AppearanceSettings.accent.color(dark).toArgb(), background, MIN_ACCENT_CONTRAST)
    return WidgetPalette(background, ColorUtils.blendARGB(background, text, 0.12f), accent, text,
        ColorUtils.blendARGB(text, background, 0.35f), ColorUtils.blendARGB(background, text, 0.25f))
}

internal enum class SizeClass(val maxAvatarDp: Int) { COMPACT(56), STANDARD(88), EXPANDED(120) }

internal fun sizeClass(heightDp: Int) = when {
    heightDp < 140 -> SizeClass.COMPACT
    heightDp < 220 -> SizeClass.STANDARD
    else -> SizeClass.EXPANDED
}

/** What the dock draws at a given size: layout, grid, header and picture size. All in dp. */
internal data class DockPlan(
    val layout: WidgetLayout,
    val columns: Int,
    val rows: Int,
    val shown: Int,
    val header: Boolean,
    val names: Boolean,
    val avatarDp: Int,
    val widthDp: Int,
    val heightDp: Int,
) {
    val areaTop get() = WIDGET_PADDING_DP + if (header) DOCK_HEADER_DP else 0
    val cellW get() = (widthDp - 2 * WIDGET_PADDING_DP) / columns.toFloat()
    val cellH get() = (heightDp - areaTop - WIDGET_PADDING_DP) / rows.toFloat()
}

/**
 * Plans the dock from its real size in dp, never from launcher cells. Unknown
 * sizes (0) read as a compact widget. [forceHeader] keeps the settings shortcut
 * reachable when there is nothing else to show.
 */
internal fun planDock(settings: WidgetSettings, widthDp: Int, heightDp: Int, count: Int, forceHeader: Boolean = false): DockPlan {
    val w = widthDp.takeIf { it > 0 } ?: UNKNOWN_WIDTH_DP
    val h = heightDp.takeIf { it > 0 } ?: UNKNOWN_HEIGHT_DP
    val agents = count.coerceIn(1, DOCK_LIMIT)
    val header = forceHeader || (settings.showHeader && h >= 150)
    val areaW = w - 2 * WIDGET_PADDING_DP
    val areaH = h - 2 * WIDGET_PADDING_DP - if (header) DOCK_HEADER_DP else 0
    val layout = when {
        settings.layout != WidgetLayout.AUTO -> settings.layout
        h < 150 -> WidgetLayout.HORIZONTAL
        w < 220 || h > w * 1.15 -> WidgetLayout.LIST
        else -> WidgetLayout.GRID
    }
    val fitColumns = (areaW / MIN_TILE_DP).coerceAtLeast(1)
    val (columns, rows) = when (layout) {
        WidgetLayout.LIST -> 1 to minOf(agents, (areaH / MIN_TILE_DP).coerceAtLeast(1))
        WidgetLayout.GRID -> {
            val rows = if (agents <= 3 || areaH < 2 * MIN_TILE_DP) 1 else 2
            minOf((agents + rows - 1) / rows, fitColumns) to rows
        }
        else -> minOf(agents, fitColumns) to 1
    }
    val cellW = areaW / columns.toFloat()
    val cellH = areaH / rows.toFloat()
    val label = if (settings.showNames && layout != WidgetLayout.LIST) LABEL_DP else 0
    val fit = if (layout == WidgetLayout.LIST) minOf(cellH - 8, cellW * 0.4f) else minOf(cellW - 8, cellH - label - 6)
    val capped = fit.coerceIn(28f, 120f)
    val avatar = when (settings.avatarSize) {
        AvatarSize.SMALL -> capped * 0.6f
        AvatarSize.MEDIUM -> capped * 0.8f
        AvatarSize.LARGE -> capped
        AvatarSize.AUTO -> minOf(capped, sizeClass(h).maxAvatarDp.toFloat())
    }
    return DockPlan(layout, columns, rows, minOf(agents, columns * rows), header, settings.showNames,
        avatar.toInt().coerceAtLeast(24), w, h)
}

/** The launcher widget at a given size: expanded adds a title row above the buttons. */
internal data class LauncherPlan(val expanded: Boolean, val markDp: Int, val padX: Int, val padY: Int, val widthDp: Int, val heightDp: Int) {
    /** The tap targets the panel draws button shapes behind, in dp. */
    fun buttons(): List<RectF> {
        val inner = widthDp - 2f * padX
        return if (expanded) {
            val top = heightDp - padY - ACTION_DP
            val each = (inner - ACTION_GAP_DP) / 2
            listOf(RectF(padX.toFloat(), top, padX + each, top + ACTION_DP), RectF(padX + each + ACTION_GAP_DP, top, padX + inner, top + ACTION_DP))
        } else {
            val each = (inner - markDp - 2 * COMPACT_GAP_DP) / 2
            val top = (heightDp - ACTION_DP) / 2f
            val first = padX + markDp + COMPACT_GAP_DP
            listOf(RectF(first, top, first + each, top + ACTION_DP), RectF(first + each + COMPACT_GAP_DP, top, first + 2 * each + COMPACT_GAP_DP, top + ACTION_DP))
        }
    }
}

private const val ACTION_DP = 48f
private const val ACTION_GAP_DP = 8f
private const val COMPACT_GAP_DP = 6f

internal fun planLauncher(widthDp: Int, heightDp: Int): LauncherPlan {
    val w = widthDp.takeIf { it > 0 } ?: UNKNOWN_WIDTH_DP
    return if (heightDp >= 110) LauncherPlan(true, (heightDp - 12 - 48 - 4).coerceIn(32, 64), WIDGET_PADDING_DP, 6, w, heightDp)
    else LauncherPlan(false, 48, 4, 4, w, heightDp.coerceAtLeast(56))
}

/** The title and action text in a theme's voice: capitals for JARVIS, a prompt and brackets for the terminal. */
internal fun WidgetTheme.heading(text: String) = when (this) {
    WidgetTheme.JARVIS -> text.uppercase()
    WidgetTheme.TERMINAL -> "> ${text.uppercase()}_"
    else -> text
}

internal fun WidgetTheme.action(text: String) = when (this) {
    WidgetTheme.JARVIS -> text.uppercase()
    WidgetTheme.TERMINAL -> "[ ${text.uppercase()} ]"
    else -> text
}

/** Sets [text] on whichever of a sans and monospace twin the theme uses, and hides the other. */
internal fun RemoteViews.setThemedText(sans: Int, mono: Int, useMono: Boolean, text: CharSequence, color: Int, sizeSp: Float, visibility: Int = View.VISIBLE) {
    setViewVisibility(sans, if (useMono) View.GONE else visibility)
    setViewVisibility(mono, if (useMono) visibility else View.GONE)
    val id = if (useMono) mono else sans
    setTextViewText(id, text)
    setTextColor(id, color)
    setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sizeSp)
}

/**
 * A widget's size in dp from its host options: the portrait width and
 * height range, or the landscape one, whichever is current. Missing values
 * fall back to the other bound, and 0 stays "unknown".
 */
internal fun widgetSizeDp(context: Context, options: Bundle): Pair<Int, Int> {
    val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return if (landscape) (maxW.takeIf { it > 0 } ?: minW) to minH else minW to (maxH.takeIf { it > 0 } ?: minH)
}
