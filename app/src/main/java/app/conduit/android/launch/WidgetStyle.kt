package app.conduit.android.launch

import android.content.Context
import android.os.Build
import app.conduit.android.data.tr
import org.json.JSONObject

/**
 * The shared appearance model for Conduit home screen widgets. The Agent Dock reads it today;
 * Agent Overview, Pulse and Command Center can draw from the same theme, palette and sizing rules.
 */
enum class WidgetTheme(
    val key: String,
    val defaultOpacity: Int,
    val defaultShape: AvatarShape,
    val defaultAccent: Int?,
) {
    JARVIS("jarvis", 94, AvatarShape.CIRCLE, 0xFF47DFFF.toInt()),
    TERMINAL("terminal", 95, AvatarShape.ROUNDED, 0xFF9BF66A.toInt()),
    AMOLED("amoled", 100, AvatarShape.CIRCLE, 0xFFFFFFFF.toInt()),
    MATERIAL_YOU("material", 96, AvatarShape.ROUNDED, null);

    val title: String get() = when (this) {
        JARVIS -> tr("JARVIS HUD")
        TERMINAL -> tr("Terminal")
        AMOLED -> tr("AMOLED")
        MATERIAL_YOU -> tr("Material You")
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: MATERIAL_YOU
    }
}

enum class DockLayoutStyle(val key: String) {
    DOCK("dock"), GRID("grid"), LIST("list");

    val title: String get() = when (this) {
        DOCK -> tr("Dock")
        GRID -> tr("Grid")
        LIST -> tr("List")
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: DOCK
    }
}

enum class AvatarShape(val key: String) {
    CIRCLE("circle"), ROUNDED("rounded");

    val title: String get() = if (this == CIRCLE) tr("Circle") else tr("Rounded square")

    companion object {
        fun fromKey(key: String?, fallback: AvatarShape) = entries.firstOrNull { it.key == key } ?: fallback
    }
}

enum class AvatarSize(val key: String, val fraction: Float) {
    SMALL("small", 0.65f), MEDIUM("medium", 0.85f), LARGE("large", 1f);

    val title: String get() = when (this) {
        SMALL -> tr("Small")
        MEDIUM -> tr("Medium")
        LARGE -> tr("Large")
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

/** Accent choices offered in settings; null in [WidgetStyle.accent] means the theme's own accent. */
val WIDGET_ACCENTS: List<Int> = listOf(0xFF47DFFF, 0xFF9BF66A, 0xFFFFB000, 0xFFFF5FA2, 0xFFB69CFF, 0xFFFFFFFF)
    .map { it.toInt() }

data class WidgetStyle(
    val theme: WidgetTheme = WidgetTheme.MATERIAL_YOU,
    val layout: DockLayoutStyle = DockLayoutStyle.DOCK,
    val accent: Int? = null,
    val opacity: Int = theme.defaultOpacity,
    val avatarSize: AvatarSize = AvatarSize.MEDIUM,
    val shape: AvatarShape = theme.defaultShape,
    val showHeader: Boolean = true,
    val showNames: Boolean = true,
    val showBorders: Boolean = true,
) {
    /** Picking a theme also picks that theme's own defaults; the layout is kept. */
    fun withTheme(next: WidgetTheme) = WidgetStyle(next, layout)

    fun resetToThemeDefaults() = WidgetStyle(theme, layout)

    internal fun toJson(): JSONObject = JSONObject()
        .put("theme", theme.key).put("layout", layout.key)
        .put("opacity", opacity).put("size", avatarSize.key).put("shape", shape.key)
        .put("header", showHeader).put("names", showNames).put("borders", showBorders)
        .apply { accent?.let { put("accent", it) } }

    companion object {
        /** Missing or damaged values read as theme defaults, so widgets saved before styles existed still draw. */
        internal fun fromJson(json: JSONObject?): WidgetStyle {
            if (json == null) return WidgetStyle()
            val theme = WidgetTheme.fromKey(json.optString("theme"))
            return WidgetStyle(
                theme = theme,
                layout = DockLayoutStyle.fromKey(json.optString("layout")),
                accent = if (json.has("accent")) json.optInt("accent") else null,
                opacity = json.optInt("opacity", theme.defaultOpacity).coerceIn(0, 100),
                avatarSize = AvatarSize.fromKey(json.optString("size")),
                shape = AvatarShape.fromKey(json.optString("shape"), theme.defaultShape),
                showHeader = json.optBoolean("header", true),
                showNames = json.optBoolean("names", true),
                showBorders = json.optBoolean("borders", true),
            )
        }
    }
}

data class WidgetPalette(val background: Int, val surface: Int, val accent: Int, val text: Int, val muted: Int)

/** Colours for a style. Only Material You reads [material]; the other themes are fixed and dark. */
fun widgetPalette(style: WidgetStyle, material: WidgetPalette): WidgetPalette {
    val base = when (style.theme) {
        WidgetTheme.JARVIS -> WidgetPalette(0xFF07121C.toInt(), 0xFF0C2233.toInt(), 0xFF47DFFF.toInt(), 0xFFD6F6FF.toInt(), 0xFF6FA9BB.toInt())
        WidgetTheme.TERMINAL -> WidgetPalette(0xFF081208.toInt(), 0xFF0E200E.toInt(), 0xFF9BF66A.toInt(), 0xFF9BF66A.toInt(), 0xFF4E8A38.toInt())
        WidgetTheme.AMOLED -> WidgetPalette(0xFF000000.toInt(), 0xFF121212.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF8A8A8A.toInt())
        WidgetTheme.MATERIAL_YOU -> material
    }
    return style.accent?.let { base.copy(accent = it) } ?: base
}

/** Android 12+ dynamic colours, with a baseline Material palette on older versions. */
fun materialPalette(context: Context, dark: Boolean): WidgetPalette =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        fun c(id: Int) = context.getColor(id)
        if (dark) WidgetPalette(c(android.R.color.system_neutral1_900), c(android.R.color.system_neutral2_800),
            c(android.R.color.system_accent1_200), c(android.R.color.system_neutral1_50), c(android.R.color.system_neutral2_300))
        else WidgetPalette(c(android.R.color.system_neutral1_10), c(android.R.color.system_accent2_100),
            c(android.R.color.system_accent1_600), c(android.R.color.system_neutral1_900), c(android.R.color.system_neutral2_600))
    } else if (dark) {
        WidgetPalette(0xFF1C1B1F.toInt(), 0xFF332D41.toInt(), 0xFFD0BCFF.toInt(), 0xFFE6E1E5.toInt(), 0xFFCAC4D0.toInt())
    } else {
        WidgetPalette(0xFFFEF7FF.toInt(), 0xFFEADDFF.toInt(), 0xFF6750A4.toInt(), 0xFF1D1B20.toInt(), 0xFF49454F.toInt())
    }

/** Whether the themed header row is drawn: it needs a widget at least this tall. */
internal const val DOCK_HEADER_MIN_HEIGHT_DP = 96
internal const val DOCK_PAD_DP = 6
internal const val DOCK_HEADER_DP = 36
internal const val DOCK_LABEL_DP = 16
private const val DOCK_UNKNOWN_WIDTH_DP = 180
private const val DOCK_UNKNOWN_HEIGHT_DP = 72
private const val GRID_MIN_CELL_DP = 68
private const val GRID_MIN_ROW_DP = 56
private const val LIST_MIN_ROW_DP = 44

internal data class DockMetrics(
    val columns: Int,
    val rows: Int,
    val visible: Int,
    val cellWidth: Float,
    val cellHeight: Float,
    val avatar: Float,
    val header: Boolean,
)

internal fun dockHeaderVisible(style: WidgetStyle, heightDp: Int) =
    style.showHeader && heightDp >= DOCK_HEADER_MIN_HEIGHT_DP

/**
 * Sizes cells and portraits from the widget size in dp. Portraits are capped, so a roomy widget
 * gets more breathing space rather than stretched tiles. Unknown sizes (0) read as one compact row.
 */
internal fun dockMetrics(widthDp: Int, heightDp: Int, count: Int, style: WidgetStyle): DockMetrics {
    val agents = count.coerceIn(1, DOCK_LIMIT)
    val header = dockHeaderVisible(style, heightDp)
    val width = (if (widthDp > 0) widthDp else DOCK_UNKNOWN_WIDTH_DP) - 2f * DOCK_PAD_DP
    val height = if (heightDp > 0) heightDp - 2f * DOCK_PAD_DP - (if (header) DOCK_HEADER_DP + 1 else 0)
    else DOCK_UNKNOWN_HEIGHT_DP.toFloat()
    val list = style.layout == DockLayoutStyle.LIST
    val (columns, rows) = when (style.layout) {
        DockLayoutStyle.DOCK -> agents to 1
        DockLayoutStyle.LIST -> 1 to minOf(agents, (height / LIST_MIN_ROW_DP).toInt().coerceAtLeast(1))
        DockLayoutStyle.GRID -> {
            var columns = minOf(agents, (width / GRID_MIN_CELL_DP).toInt().coerceAtLeast(1))
            while (columns < agents && (agents + columns - 1) / columns * GRID_MIN_ROW_DP > height) columns++
            columns to (agents + columns - 1) / columns
        }
    }
    val cellWidth = width / columns
    val cellHeight = height / rows
    val label = if (style.showNames && !list) DOCK_LABEL_DP else 0
    val room = minOf(if (list) cellWidth / 3 else cellWidth - 8, cellHeight - label - 4)
    val cap = if (list) 56f else 72f
    return DockMetrics(columns, rows, minOf(agents, columns * rows), cellWidth, cellHeight,
        (room * style.avatarSize.fraction).coerceIn(20f, cap), header)
}
