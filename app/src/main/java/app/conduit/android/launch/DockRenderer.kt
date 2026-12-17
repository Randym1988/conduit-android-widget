package app.conduit.android.launch

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.RemoteViews
import app.conduit.android.R
import app.conduit.android.data.tr
import kotlin.math.roundToInt

/** One agent as drawn: a label, a monogram for when there is no picture, and what a tap opens. */
internal class DockEntry(val label: String, val monogram: String, val avatar: Bitmap?, val tap: PendingIntent?)

/** Everything the dock draws from. The home screen widget and the settings preview both build it. */
internal class DockSpec(
    val settings: WidgetSettings,
    val dark: Boolean,
    val widthDp: Int,
    val heightDp: Int,
    val entries: List<DockEntry>,
    val message: String? = null,
    val messageTap: PendingIntent? = null,
    val settingsTap: PendingIntent? = null,
)

private fun Int.withAlpha(alpha: Int) = (this and 0xFFFFFF) or (alpha.coerceIn(0, 255) shl 24)

private fun chamfer(r: RectF, cut: Float) = Path().apply {
    moveTo(r.left + cut, r.top)
    lineTo(r.right - cut, r.top)
    lineTo(r.right, r.top + cut)
    lineTo(r.right, r.bottom - cut)
    lineTo(r.right - cut, r.bottom)
    lineTo(r.left + cut, r.bottom)
    lineTo(r.left, r.bottom - cut)
    lineTo(r.left, r.top + cut)
    close()
}

private fun RectF.grown(by: Float) = RectF(this).apply { inset(-by, -by) }

/** Draws the dock's pieces in dp units, scaled to at most the screen density and a pixel cap. */
internal class DockPainter(private val style: WidgetStyle, private val colors: WidgetPalette, private val density: Float) {
    private val theme get() = style.theme
    private val accent get() = colors.accent
    private val list get() = style.layout == DockLayoutStyle.LIST

    private fun canvasFor(widthDp: Float, heightDp: Float, capPx: Int): Pair<Bitmap, Canvas> {
        val scale = minOf(density, capPx / maxOf(widthDp, heightDp))
        val bitmap = Bitmap.createBitmap((widthDp * scale).roundToInt().coerceAtLeast(1),
            (heightDp * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        return bitmap to Canvas(bitmap).apply { scale(scale, scale) }
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int, width: Float) = fill(color).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = when (theme) {
            WidgetTheme.JARVIS -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
            WidgetTheme.TERMINAL -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            WidgetTheme.AMOLED -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            WidgetTheme.MATERIAL_YOU -> Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        }
        if (theme == WidgetTheme.JARVIS) letterSpacing = 0.12f
    }

    private fun baseline(paint: Paint, centerY: Float) = centerY - (paint.ascent() + paint.descent()) / 2f

    fun background(widthDp: Int, heightDp: Int): Bitmap {
        val (bitmap, canvas) = canvasFor(widthDp.toFloat(), heightDp.toFloat(), 720)
        val w = widthDp.toFloat()
        val h = heightDp.toFloat()
        val bounds = RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f)
        val shape = when (theme) {
            WidgetTheme.TERMINAL -> chamfer(bounds, 12f)
            else -> Path().apply {
                val radius = when (theme) { WidgetTheme.JARVIS -> 12f; WidgetTheme.AMOLED -> 26f; else -> 28f }
                addRoundRect(bounds, radius, radius, Path.Direction.CW)
            }
        }
        canvas.drawPath(shape, fill(colors.background.withAlpha(style.opacity * 255 / 100)))
        canvas.save()
        canvas.clipPath(shape)
        when (theme) {
            WidgetTheme.JARVIS -> {
                val grid = fill(accent.withAlpha(14)).apply { strokeWidth = 1f }
                for (x in 20..w.toInt() step 20) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h, grid)
                for (y in 20..h.toInt() step 20) canvas.drawLine(0f, y.toFloat(), w, y.toFloat(), grid)
            }
            WidgetTheme.TERMINAL -> {
                val lines = fill(accent.withAlpha(16))
                var y = 1f
                while (y < h) {
                    canvas.drawRect(0f, y, w, y + 1f, lines)
                    y += 3f
                }
            }
            else -> Unit
        }
        canvas.restore()
        if (style.showBorders) when (theme) {
            WidgetTheme.JARVIS -> {
                canvas.drawPath(shape, stroke(accent.withAlpha(110), 1f))
                val bracket = stroke(accent, 2f).apply { strokeCap = Paint.Cap.SQUARE }
                val a = 5f
                val len = 16f
                for ((cx, dx) in listOf(a to 1f, w - a to -1f)) for ((cy, dy) in listOf(a to 1f, h - a to -1f)) {
                    canvas.drawPath(Path().apply {
                        moveTo(cx, cy + dy * len)
                        lineTo(cx, cy)
                        lineTo(cx + dx * len, cy)
                    }, bracket)
                }
            }
            WidgetTheme.TERMINAL -> {
                canvas.drawPath(shape, stroke(accent.withAlpha(235), 2f))
                canvas.drawPath(chamfer(RectF(bounds).apply { inset(5f, 5f) }, 8f), stroke(accent.withAlpha(110), 1f))
            }
            WidgetTheme.AMOLED -> canvas.drawPath(shape, stroke(0xFF2C2C2C.toInt(), 1f))
            WidgetTheme.MATERIAL_YOU -> canvas.drawPath(shape, stroke(colors.muted.withAlpha(70), 1f))
        }
        return bitmap
    }

    fun header(widthDp: Float): Bitmap {
        val h = DOCK_HEADER_DP.toFloat()
        val (bitmap, canvas) = canvasFor(widthDp, h, 720)
        val name = tr("Agent Dock")
        when (theme) {
            WidgetTheme.JARVIS -> {
                canvas.save()
                canvas.rotate(45f, 10f, h / 2)
                canvas.drawRect(7f, h / 2 - 3f, 13f, h / 2 + 3f, fill(accent))
                canvas.restore()
                val paint = text(12f, accent)
                canvas.drawText(name.uppercase(), 22f, baseline(paint, h / 2), paint)
            }
            WidgetTheme.TERMINAL -> {
                val paint = text(12f, accent)
                canvas.drawText("> " + name.uppercase().replace(' ', '_') + "_", 8f, baseline(paint, h / 2), paint)
            }
            WidgetTheme.AMOLED -> {
                val paint = text(14f, colors.text)
                canvas.drawText(name, 10f, baseline(paint, h / 2), paint)
            }
            WidgetTheme.MATERIAL_YOU -> {
                canvas.drawCircle(14f, h / 2, 4f, fill(accent))
                val paint = text(15f, colors.text, bold = true)
                canvas.drawText(name, 26f, baseline(paint, h / 2), paint)
            }
        }
        return bitmap
    }

    private fun ringSpace() = if (!style.showBorders) 0f else when (theme) {
        WidgetTheme.JARVIS -> 6f
        WidgetTheme.TERMINAL -> 4f
        else -> 3f
    }

    private fun portraitPath(r: RectF): Path = when {
        theme == WidgetTheme.TERMINAL -> chamfer(r, r.width() * (if (style.shape == AvatarShape.CIRCLE) 0.30f else 0.14f))
        style.shape == AvatarShape.CIRCLE -> Path().apply { addOval(r, Path.Direction.CW) }
        else -> Path().apply { addRoundRect(r, r.width() * 0.26f, r.width() * 0.26f, Path.Direction.CW) }
    }

    private fun avatar(canvas: Canvas, entry: DockEntry, cx: Float, cy: Float, size: Float) {
        val portrait = RectF(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2).apply {
            inset(ringSpace(), ringSpace())
        }
        val path = portraitPath(portrait)
        val picture = entry.avatar
        if (picture != null) {
            val side = minOf(picture.width, picture.height).toFloat()
            val fit = Matrix().apply {
                postTranslate(-(picture.width - side) / 2f, -(picture.height - side) / 2f)
                postScale(portrait.width() / side, portrait.height() / side)
                postTranslate(portrait.left, portrait.top)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(fit) }
                if (theme == WidgetTheme.TERMINAL) colorFilter = PHOSPHOR
            }
            canvas.drawPath(path, paint)
        } else {
            canvas.drawPath(path, fill(colors.surface))
            val paint = text(portrait.height() * 0.38f, accent, bold = true).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(entry.monogram, cx, baseline(paint, cy), paint)
        }
        if (theme == WidgetTheme.TERMINAL) {
            canvas.save()
            canvas.clipPath(path)
            val lines = fill(0x59000000)
            var y = portrait.top
            while (y < portrait.bottom) {
                canvas.drawRect(portrait.left, y, portrait.right, y + 1f, lines)
                y += 3f
            }
            canvas.restore()
        }
        if (!style.showBorders) return
        when (theme) {
            WidgetTheme.JARVIS -> {
                canvas.drawPath(portraitPath(portrait.grown(1.5f)), stroke(accent.withAlpha(45), 5f))
                canvas.drawPath(portraitPath(portrait.grown(1.5f)), stroke(accent, 2f))
                canvas.drawPath(portraitPath(portrait.grown(4.5f)),
                    stroke(accent.withAlpha(170), 1f).apply { pathEffect = DashPathEffect(floatArrayOf(14f, 5f), 0f) })
            }
            WidgetTheme.TERMINAL -> {
                canvas.drawPath(portraitPath(portrait.grown(1.5f)), stroke(accent, 1.5f))
                canvas.drawPath(portraitPath(portrait.grown(3.5f)), stroke(accent.withAlpha(120), 1f))
            }
            WidgetTheme.AMOLED -> canvas.drawPath(portraitPath(portrait.grown(1.5f)), stroke(0xFF3A3A3A.toInt(), 1f))
            WidgetTheme.MATERIAL_YOU -> canvas.drawPath(portraitPath(portrait.grown(1.5f)), stroke(accent, 2f))
        }
    }

    private fun caption(label: String) = when (theme) {
        WidgetTheme.JARVIS -> label.uppercase()
        WidgetTheme.TERMINAL -> if (list) "> " + label.uppercase() else "[" + label.uppercase() + "]"
        else -> label
    }

    fun tile(entry: DockEntry, metrics: DockMetrics): Bitmap {
        val w = metrics.cellWidth
        val h = metrics.cellHeight
        val d = metrics.avatar
        val (bitmap, canvas) = canvasFor(w, h, 360)
        val materialPad = 4f
        if (list) {
            val cy = h / 2
            val cx = 10f + d / 2
            if (theme == WidgetTheme.MATERIAL_YOU) {
                canvas.drawRoundRect(RectF(2f, cy - d / 2 - materialPad, w - 2f, cy + d / 2 + materialPad),
                    d / 2 + materialPad, d / 2 + materialPad, fill(colors.surface.withAlpha(150)))
            }
            avatar(canvas, entry, cx, cy, d)
            var right = w - 12f
            if (theme == WidgetTheme.TERMINAL) {
                val action = text(10f, colors.muted)
                val open = "[" + tr("OPEN") + "]"
                right -= action.measureText(open)
                canvas.drawText(open, right, baseline(action, cy), action)
                right -= 8f
            } else if (theme == WidgetTheme.JARVIS) {
                canvas.drawPath(Path().apply {
                    moveTo(w - 18f, cy - 5f)
                    lineTo(w - 12f, cy)
                    lineTo(w - 18f, cy + 5f)
                }, stroke(accent, 1.5f))
                right -= 14f
            }
            if (style.showNames) {
                val paint = text(14f, colors.text, bold = true)
                val x = cx + d / 2 + 12f
                val fitted = TextUtils.ellipsize(caption(entry.label), paint, (right - x).coerceAtLeast(0f), TextUtils.TruncateAt.END)
                canvas.drawText(fitted.toString(), x, baseline(paint, cy), paint)
            }
            return bitmap
        }
        val labelHeight = if (style.showNames) DOCK_LABEL_DP.toFloat() else 0f
        val top = (h - d - labelHeight) / 2f
        val cx = w / 2
        val paint = text(if (d >= 48f) 12f else 10.5f, colors.text, bold = true)
        val shown = if (style.showNames) TextUtils.ellipsize(caption(entry.label), paint, w - 6f, TextUtils.TruncateAt.END).toString() else ""
        if (theme == WidgetTheme.MATERIAL_YOU) {
            val half = maxOf(d, paint.measureText(shown) + 8f) / 2 + 8f
            canvas.drawRoundRect(RectF(maxOf(cx - half, 1f), maxOf(top - materialPad, 1f), minOf(cx + half, w - 1f),
                minOf(top + d + labelHeight + materialPad, h - 1f)), 22f, 22f, fill(colors.surface.withAlpha(150)))
        }
        avatar(canvas, entry, cx, top + d / 2, d)
        if (style.showNames) {
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(shown, cx, baseline(paint, top + d + labelHeight / 2 + 1f), paint)
        }
        return bitmap
    }

    private companion object {
        // A phosphor-green duotone for terminal portraits.
        val PHOSPHOR = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            0.06f, 0.118f, 0.022f, 0f, 0f,
            0.30f, 0.59f, 0.11f, 0f, 0f,
            0.075f, 0.1475f, 0.0275f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )))
    }
}

/** Builds the dock's RemoteViews. The home screen and the settings preview both use this, so they match. */
internal fun buildDockViews(context: Context, spec: DockSpec): RemoteViews {
    val style = spec.settings.style
    val colors = widgetPalette(style, materialPalette(context, spec.dark))
    val painter = DockPainter(style, colors, context.resources.displayMetrics.density)
    val widthDp = if (spec.widthDp > 0) spec.widthDp else 180
    val views = RemoteViews(context.packageName, R.layout.widget_agent_dock)
    views.setImageViewBitmap(R.id.dock_bg, painter.background(widthDp, if (spec.heightDp > 0) spec.heightDp else 84))
    views.removeAllViews(R.id.dock_rows)
    val header = dockHeaderVisible(style, spec.heightDp)
    views.setViewVisibility(R.id.dock_header, if (header) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.dock_divider, if (header && style.theme != WidgetTheme.MATERIAL_YOU) View.VISIBLE else View.GONE)
    if (header) {
        views.setImageViewBitmap(R.id.dock_title, painter.header(widthDp - 2f * DOCK_PAD_DP - DOCK_HEADER_DP))
        views.setInt(R.id.dock_settings, "setColorFilter", colors.accent)
        views.setInt(R.id.dock_divider, "setBackgroundColor", colors.accent and 0xFFFFFF or (0x5A shl 24))
        spec.settingsTap?.let { views.setOnClickPendingIntent(R.id.dock_settings, it) }
    }
    views.setTextColor(R.id.dock_message, colors.text)
    views.setViewVisibility(R.id.dock_message, if (spec.message != null) View.VISIBLE else View.GONE)
    if (spec.message != null) {
        views.setTextViewText(R.id.dock_message, spec.message)
        spec.messageTap?.let { views.setOnClickPendingIntent(R.id.dock_message, it) }
        return views
    }
    val metrics = dockMetrics(spec.widthDp, spec.heightDp, spec.entries.size, style)
    spec.entries.take(metrics.visible).chunked(metrics.columns).forEach { group ->
        val row = RemoteViews(context.packageName, R.layout.widget_agent_dock_row)
        group.forEach { entry ->
            val tile = RemoteViews(context.packageName, R.layout.widget_agent_dock_tile)
            tile.setImageViewBitmap(R.id.dock_tile, painter.tile(entry, metrics))
            tile.setContentDescription(R.id.dock_tile, entry.label)
            entry.tap?.let { tile.setOnClickPendingIntent(R.id.dock_tile, it) }
            row.addView(R.id.dock_row, tile)
        }
        // Keeps a short last row aligned to the grid columns.
        repeat(metrics.columns - group.size) { row.addView(R.id.dock_row, RemoteViews(context.packageName, R.layout.widget_agent_dock_tile)) }
        views.addView(R.id.dock_rows, row)
    }
    return views
}
