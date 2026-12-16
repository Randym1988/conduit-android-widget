package app.conduit.android.launch

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import app.conduit.android.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], application = Application::class)
class LauncherWidgetTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun layoutFollowsHeightAndDefaultsToCompact() {
        assertEquals(R.layout.widget_launcher_compact, LauncherWidget.layoutFor(0))
        assertEquals(R.layout.widget_launcher_compact, LauncherWidget.layoutFor(-1))
        assertEquals(R.layout.widget_launcher_compact, LauncherWidget.layoutFor(109))
        assertEquals(R.layout.widget_launcher, LauncherWidget.layoutFor(110))
        assertEquals(R.layout.widget_launcher, LauncherWidget.layoutFor(300))
    }

    @Test fun viewsUseTheLayoutForTheSize() {
        assertEquals(R.layout.widget_launcher_compact, LauncherWidget.views(app).layoutId)
        assertEquals(R.layout.widget_launcher, LauncherWidget.views(app, 120).layoutId)
    }

    @Test fun updateWithoutSizeOptionsDoesNotThrow() {
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, LauncherWidget::class.java))
        LauncherWidget().onUpdate(app, manager, ids)
        LauncherWidget.refreshAll(app)
    }
}
