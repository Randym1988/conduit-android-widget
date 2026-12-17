package app.conduit.android.launch

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import app.conduit.android.proto.BotProfile
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], application = Application::class)
class WidgetStyleTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val selection = DockSelection(DockScope("d", "s", "p"), UUID.randomUUID().toString(), listOf(DockBot("alpha", null)))

    private fun bind(id: Int) {
        shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(id, AppWidgetProviderInfo().apply {
            provider = ComponentName(app, AgentDockWidget::class.java)
        })
    }

    private fun prefs() = app.getSharedPreferences("conduit_widget_settings", Context.MODE_PRIVATE)

    @Test fun styleIsStoredPerWidgetAndKeepsEveryChoice() {
        bind(1)
        bind(2)
        val custom = WidgetStyle(WidgetTheme.TERMINAL, DockLayoutStyle.GRID, accent = 0xFFFFB000.toInt(), opacity = 40,
            avatarSize = AvatarSize.LARGE, shape = AvatarShape.CIRCLE, showHeader = false, showNames = false, showBorders = false)
        assertTrue(WidgetSettingsStore.saveDock(app, 1, WidgetSettings(WidgetAppearance.LIGHT, true, custom), selection))
        assertTrue(WidgetSettingsStore.saveDock(app, 2, WidgetSettings(style = WidgetStyle(WidgetTheme.JARVIS, DockLayoutStyle.LIST)), selection))
        assertEquals(custom, WidgetSettingsStore.loadDock(app, 1).first.style)
        assertEquals(WidgetTheme.JARVIS, WidgetSettingsStore.loadDock(app, 2).first.style.theme)
        assertEquals(DockLayoutStyle.LIST, WidgetSettingsStore.loadDock(app, 2).first.style.layout)
    }

    @Test fun widgetsSavedBeforeStylesExistedStillLoad() {
        prefs().edit().putString("dock.1", """{"v":1,"appearance":"dark","private":false,
            "dock":{"dashboard":"d","signIn":"s","profile":"p","token":"${selection.token}","bots":[{"id":"alpha"}]}}""").commit()
        val (settings, saved) = WidgetSettingsStore.loadDock(app, 1)
        assertEquals(WidgetAppearance.DARK, settings.appearance)
        assertEquals(WidgetStyle(), settings.style)
        assertFalse(settings.showPrivateContent)
        assertEquals(listOf(DockBot("alpha", null)), saved?.bots)
    }

    @Test fun damagedStyleValuesFallBackToDefaults() {
        prefs().edit().putString("dock.1", """{"v":1,"appearance":"dark","style":{"theme":"neon","layout":"x","opacity":900,"shape":"?","size":"huge"}}""").commit()
        val style = WidgetSettingsStore.loadDock(app, 1).first.style
        assertEquals(WidgetTheme.MATERIAL_YOU, style.theme)
        assertEquals(DockLayoutStyle.DOCK, style.layout)
        assertEquals(100, style.opacity)
        assertEquals(AvatarSize.MEDIUM, style.avatarSize)
        assertEquals(WidgetTheme.MATERIAL_YOU.defaultShape, style.shape)
        prefs().edit().putString("dock.2", """{"v":1,"style":"nope"}""").commit()
        assertEquals(WidgetStyle(), WidgetSettingsStore.loadDock(app, 2).first.style)
    }

    @Test fun restoreKeepsStyleButDropsPrivateContent() {
        bind(1)
        val style = WidgetStyle(WidgetTheme.AMOLED, DockLayoutStyle.LIST, opacity = 80)
        assertTrue(WidgetSettingsStore.saveDock(app, 1, WidgetSettings(WidgetAppearance.DARK, true, style), selection))
        AgentDockWidget().onRestored(app, intArrayOf(1), intArrayOf(5))
        assertEquals(WidgetSettings(WidgetAppearance.DARK, false, style), WidgetSettingsStore.loadDock(app, 5).first)
    }

    @Test fun themesHaveTheirOwnDefaultsAndResetKeepsThemeAndLayout() {
        val jarvis = WidgetStyle().copy(layout = DockLayoutStyle.GRID).withTheme(WidgetTheme.JARVIS)
        assertEquals(DockLayoutStyle.GRID, jarvis.layout)
        assertEquals(AvatarShape.CIRCLE, jarvis.shape)
        assertEquals(WidgetTheme.JARVIS.defaultOpacity, jarvis.opacity)
        val changed = jarvis.copy(accent = 0xFFFFB000.toInt(), opacity = 10, showNames = false, shape = AvatarShape.ROUNDED)
        assertEquals(jarvis, changed.resetToThemeDefaults())
        assertNull(changed.withTheme(WidgetTheme.TERMINAL).accent)
        assertEquals(setOf(AvatarShape.CIRCLE, AvatarShape.ROUNDED), WidgetTheme.entries.map { it.defaultShape }.toSet())
    }

    @Test fun palettesMatchTheThemeSpecificationAndHonourAccent() {
        val material = materialPalette(app, dark = true)
        fun palette(theme: WidgetTheme) = widgetPalette(WidgetStyle(theme), material)
        assertEquals(0xFF07121C.toInt(), palette(WidgetTheme.JARVIS).background)
        assertEquals(0xFF47DFFF.toInt(), palette(WidgetTheme.JARVIS).accent)
        assertEquals(0xFF081208.toInt(), palette(WidgetTheme.TERMINAL).background)
        assertEquals(0xFF9BF66A.toInt(), palette(WidgetTheme.TERMINAL).accent)
        assertEquals(0xFF000000.toInt(), palette(WidgetTheme.AMOLED).background)
        assertEquals(material, palette(WidgetTheme.MATERIAL_YOU))
        assertEquals(0xFFFFB000.toInt(), widgetPalette(WidgetStyle(WidgetTheme.JARVIS, accent = 0xFFFFB000.toInt()), material).accent)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            assertEquals(0xFF1C1B1F.toInt(), material.background)
            assertEquals(0xFF6750A4.toInt(), materialPalette(app, dark = false).accent)
        }
        assertNotEquals(materialPalette(app, true).background, materialPalette(app, false).background)
    }

    @Test fun portraitsStayLargeButCappedAcrossSizes() {
        val compact = dockMetrics(250, 74, 3, WidgetStyle())
        assertFalse(compact.header)
        assertTrue(compact.avatar in 30f..72f)
        val grid = dockMetrics(250, 180, 6, WidgetStyle(layout = DockLayoutStyle.GRID))
        assertEquals(3, grid.columns)
        assertEquals(2, grid.rows)
        assertEquals(6, grid.visible)
        assertTrue(grid.header)
        assertTrue(grid.avatar in 30f..72f)
        // A roomy widget gets spacing, not stretched portraits.
        val roomy = dockMetrics(700, 400, 2, WidgetStyle())
        assertEquals(72f, roomy.avatar, 0f)
        assertTrue(roomy.cellWidth > 3 * roomy.avatar)
        val list = dockMetrics(250, 180, 6, WidgetStyle(layout = DockLayoutStyle.LIST))
        assertEquals(1, list.columns)
        assertTrue(list.visible < 6 && list.avatar <= 56f)
    }

    @Test fun avatarSizeSettingScalesPortraits() {
        fun avatar(size: AvatarSize) = dockMetrics(250, 180, 6, WidgetStyle(layout = DockLayoutStyle.GRID, avatarSize = size)).avatar
        assertTrue(avatar(AvatarSize.SMALL) < avatar(AvatarSize.MEDIUM))
        assertTrue(avatar(AvatarSize.MEDIUM) < avatar(AvatarSize.LARGE))
        assertFalse(dockMetrics(250, 180, 3, WidgetStyle(showHeader = false)).header)
    }

    @Test fun privateNamesAndPicturesAppearOnlyWhenAllowed() {
        val bot = BotProfile("alpha", hasAvatar = true)
        val picture = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val hidden = dockEntry(false, bot, 1, picture, null)
        assertEquals("Agent 2", hidden.label)
        assertEquals("2", hidden.monogram)
        assertNull(hidden.avatar)
        val shown = dockEntry(true, bot, 1, picture, null)
        assertEquals(bot.displayLabel, shown.label)
        assertSame(picture, shown.avatar)
        assertFalse(WidgetSettings().showPrivateContent)
    }
}
