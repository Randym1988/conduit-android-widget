package app.conduit.android.launch

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the real RemoteViews the widget builds, with Robolectric's native graphics, and saves PNGs to
 * build/dock-previews. These are not launcher screenshots: no launcher or device is involved, and the
 * portraits are generated gradients, not agent pictures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "xxhdpi")
class DockRenderTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val density get() = app.resources.displayMetrics.density
    private val names = listOf("Atlas", "Nova", "Orion", "Vega", "Lyra", "Sol")

    private fun portrait(seed: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
        val hue = seed * 55f
        Canvas(bitmap).drawRect(0f, 0f, 160f, 120f, Paint().apply {
            shader = LinearGradient(0f, 0f, 160f, 120f, Color.HSVToColor(floatArrayOf(hue % 360, 0.55f, 0.95f)),
                Color.HSVToColor(floatArrayOf((hue + 70) % 360, 0.7f, 0.35f)), Shader.TileMode.CLAMP)
        })
        return bitmap
    }

    private fun render(style: WidgetStyle, widthDp: Int, heightDp: Int, count: Int): Bitmap {
        val entries = names.take(count).mapIndexed { i, name -> DockEntry(name, name.take(1), portrait(i), null) }
        val spec = DockSpec(WidgetSettings(WidgetAppearance.DARK, true, style), true, widthDp, heightDp, entries)
        val frame = FrameLayout(app)
        frame.addView(buildDockViews(app, spec).apply(app, frame))
        val w = (widthDp * density).toInt()
        val h = (heightDp * density).toInt()
        frame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        frame.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF5B6275.toInt()) // a stand-in wallpaper, so background opacity is visible
        frame.draw(canvas)
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val dir = File(System.getProperty("user.dir"), "build/dock-previews").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun close(a: Int, b: Int, tolerance: Int = 24) =
        Math.abs(Color.red(a) - Color.red(b)) <= tolerance && Math.abs(Color.green(a) - Color.green(b)) <= tolerance &&
            Math.abs(Color.blue(a) - Color.blue(b)) <= tolerance

    private fun share(bitmap: Bitmap, color: Int): Float {
        var hits = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) if (close(bitmap.getPixel(x, y), color)) hits++
        return hits / (bitmap.width * bitmap.height).toFloat()
    }

    @Test fun everyThemeRendersADistinctWidgetAtCompactAndExpandedSizes() {
        val sizes = listOf(
            Triple("compact", WidgetStyle(), 250 to 74),
            Triple("expanded-grid", WidgetStyle(layout = DockLayoutStyle.GRID), 250 to 180),
            Triple("expanded-list", WidgetStyle(layout = DockLayoutStyle.LIST), 250 to 180),
        )
        val compact = mutableListOf<Bitmap>()
        for (theme in WidgetTheme.entries) for ((label, base, size) in sizes) {
            val count = if (label == "expanded-grid") 6 else if (label == "compact") 4 else 3
            val bitmap = render(base.withTheme(theme).copy(layout = base.layout), size.first, size.second, count)
            save(bitmap, "${theme.key}-$label")
            assertEquals((size.first * density).toInt(), bitmap.width)
            if (label == "compact") compact += bitmap
        }
        // The widget fills with its theme colour, and each theme looks different at a glance.
        assertTrue(share(render(WidgetStyle(WidgetTheme.JARVIS), 250, 180, 3), 0xFF07121C.toInt()) > 0.3f)
        assertTrue(share(render(WidgetStyle(WidgetTheme.TERMINAL), 250, 180, 3), 0xFF081208.toInt()) > 0.3f)
        assertTrue(share(render(WidgetStyle(WidgetTheme.AMOLED), 250, 180, 3), 0xFF000000.toInt()) > 0.3f)
        assertTrue(share(render(WidgetStyle(WidgetTheme.JARVIS), 250, 180, 3), 0xFF47DFFF.toInt()) > 0.002f)
        assertTrue(share(render(WidgetStyle(WidgetTheme.TERMINAL), 250, 180, 3), 0xFF9BF66A.toInt()) > 0.002f)
        for (i in compact.indices) for (j in i + 1 until compact.size) assertFalse(compact[i].sameAs(compact[j]))
    }

    @Test fun backgroundOpacityShowsTheWallpaperThrough() {
        val solid = render(WidgetStyle(WidgetTheme.AMOLED, opacity = 100), 250, 74, 3)
        val clear = render(WidgetStyle(WidgetTheme.AMOLED, opacity = 0, showBorders = false), 250, 74, 3)
        assertTrue(share(solid, 0xFF000000.toInt()) > 0.5f)
        assertTrue(share(clear, 0xFF5B6275.toInt()) > 0.5f)
    }
}
