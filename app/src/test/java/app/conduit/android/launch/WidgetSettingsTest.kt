package app.conduit.android.launch

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import app.conduit.android.R
import app.conduit.android.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], application = Application::class)
class WidgetSettingsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val dark = WidgetSettings(WidgetAppearance.DARK, showPrivateContent = true)
    private val light = WidgetSettings(WidgetAppearance.LIGHT)

    @Test fun defaultsAreSafe() {
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 7))
        assertEquals(WidgetAppearance.FOLLOW_APP, WidgetSettings().appearance)
        assertFalse(WidgetSettings().showPrivateContent)
    }

    @Test fun instancesAreIndependentAndPersist() {
        assertTrue(WidgetSettingsStore.save(app, 1, dark))
        assertTrue(WidgetSettingsStore.save(app, 2, light))
        assertEquals(dark, WidgetSettingsStore.load(app, 1))
        assertEquals(light, WidgetSettingsStore.load(app, 2))
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 3))
    }

    @Test fun invalidIdNeverSaves() {
        assertFalse(WidgetSettingsStore.save(app, AppWidgetManager.INVALID_APPWIDGET_ID, dark))
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, AppWidgetManager.INVALID_APPWIDGET_ID))
    }

    @Test fun damagedOrNewerValuesReadAsDefaults() {
        val prefs = app.getSharedPreferences("conduit_widget_settings", 0)
        prefs.edit().putString("widget.1", "not json").putString("widget.2", """{"v":99,"appearance":"dark"}""").commit()
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 1))
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 2))
    }

    @Test fun unknownAppearanceFallsBackToFollowApp() {
        val prefs = app.getSharedPreferences("conduit_widget_settings", 0)
        prefs.edit().putString("widget.1", """{"v":1,"appearance":"neon","private":true}""").commit()
        assertEquals(WidgetSettings(WidgetAppearance.FOLLOW_APP, true), WidgetSettingsStore.load(app, 1))
    }

    @Test fun deleteAndRestoreMoveOnlyThatWidget() {
        WidgetSettingsStore.save(app, 1, dark)
        WidgetSettingsStore.save(app, 2, light)
        WidgetSettingsStore.move(app, 1, 10)
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 1))
        assertEquals(dark, WidgetSettingsStore.load(app, 10))
        WidgetSettingsStore.delete(app, 2)
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 2))
        assertEquals(dark, WidgetSettingsStore.load(app, 10))
        WidgetSettingsStore.move(app, 5, 6) // nothing saved: no change
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 6))
    }

    @Test fun providerCleansUpOnDeleteAndRestore() {
        WidgetSettingsStore.save(app, 1, dark)
        WidgetSettingsStore.save(app, 2, light)
        val provider = LauncherWidget()
        provider.onRestored(app, intArrayOf(1), intArrayOf(11))
        assertEquals(dark, WidgetSettingsStore.load(app, 11))
        provider.onDeleted(app, intArrayOf(2, 11))
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 2))
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, 11))
    }

    @Test fun followAppUsesTheAppThemeThenTheDevice() {
        val follow = WidgetSettings()
        assertTrue(follow.isDark(ThemePreference.DARK, systemDark = false))
        assertFalse(follow.isDark(ThemePreference.LIGHT, systemDark = true))
        assertTrue(follow.isDark(ThemePreference.SYSTEM, systemDark = true))
        assertFalse(follow.isDark(ThemePreference.SYSTEM, systemDark = false))
        assertTrue(dark.isDark(ThemePreference.LIGHT, systemDark = false))
        assertFalse(light.isDark(ThemePreference.DARK, systemDark = true))
    }

    private fun configIntent(id: Int) = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)

    @Test fun configActivityRejectsInvalidAndForeignIds() {
        for (id in listOf(AppWidgetManager.INVALID_APPWIDGET_ID, 4242)) {
            val activity = Robolectric.buildActivity(LauncherWidgetConfigActivity::class.java, configIntent(id)).create().get()
            assertTrue(activity.isFinishing)
            assertEquals(android.app.Activity.RESULT_CANCELED, shadowOf(activity).resultCode)
        }
    }

    @Test fun configActivityIsCanceledUntilSaved() {
        val id = shadowOf(AppWidgetManager.getInstance(app)).createWidget(LauncherWidget::class.java, R.layout.widget_launcher)
        val activity = Robolectric.buildActivity(LauncherWidgetConfigActivity::class.java, configIntent(id)).create().get()
        assertFalse(activity.isFinishing)
        assertEquals(android.app.Activity.RESULT_CANCELED, shadowOf(activity).resultCode)
        assertEquals(id, shadowOf(activity).resultIntent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
        assertEquals(WidgetSettings(), WidgetSettingsStore.load(app, id))
    }

    @Test fun manifestDeclaresConfigurationActivity() {
        val info = app.packageManager.getActivityInfo(
            ComponentName(app, LauncherWidgetConfigActivity::class.java), 0,
        )
        assertTrue(info.exported)
        assertNull(info.permission)
    }
}
