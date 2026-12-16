package app.conduit.android.launch

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.res.Configuration
import android.widget.RemoteViews
import app.conduit.android.MainActivity
import app.conduit.android.R
import app.conduit.android.data.tr
import app.conduit.android.ui.theme.AppearanceSettings

/**
 * The home-screen launcher widget: open Conduit, start a new chat, or talk
 * (iOS ConduitWidgets `NativeLauncherWidget`, small/medium). Taps open
 * `conduit://widget/v1/...` links that [WidgetLaunchBus] hands to AppNav.
 */
class LauncherWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            onAppWidgetOptionsChanged(context, manager, id, manager.getAppWidgetOptions(id))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val height = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        manager.updateAppWidget(appWidgetId, views(context, height, WidgetSettingsStore.load(context, appWidgetId)))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (id in appWidgetIds) WidgetSettingsStore.delete(context, id)
    }

    /** The launcher restored widgets under new ids (after a backup or a launcher change). */
    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        oldWidgetIds.zip(newWidgetIds).forEach { (old, new) -> WidgetSettingsStore.move(context, old, new) }
    }

    companion object {
        private const val EXPANDED_MIN_HEIGHT_DP = 110

        private fun views(context: Context, heightDp: Int, settings: WidgetSettings): RemoteViews {
            val expanded = heightDp >= EXPANDED_MIN_HEIGHT_DP
            val layout = if (expanded) R.layout.widget_launcher else R.layout.widget_launcher_compact
            val views = RemoteViews(context.packageName, layout)
            val dark = settings.isDark(AppearanceSettings.preference, systemDark(context))
            views.setInt(R.id.widget_root, "setBackgroundResource", if (dark) R.drawable.widget_background else R.drawable.widget_background_light)
            val buttonBackground = if (dark) R.drawable.widget_button_background else R.drawable.widget_button_background_light
            val textColor = context.getColor(if (dark) R.color.widget_text_dark else R.color.widget_text_light)
            for (id in intArrayOf(R.id.widget_new_chat, R.id.widget_talk)) {
                views.setInt(id, "setBackgroundResource", buttonBackground)
                views.setTextColor(id, textColor)
            }
            if (expanded) views.setTextColor(R.id.widget_title, textColor)
            val openLabel = tr("Open Conduit")
            views.setContentDescription(R.id.widget_open, openLabel)
            if (expanded) views.setTextViewText(R.id.widget_title, openLabel)
            views.setTextViewText(R.id.widget_new_chat, tr("New Chat"))
            views.setTextViewText(R.id.widget_talk, tr("Talk"))
            views.setOnClickPendingIntent(R.id.widget_open, tap(context, WidgetLaunchLink.OPEN, 1))
            views.setOnClickPendingIntent(R.id.widget_new_chat, tap(context, WidgetLaunchLink.NEW_CHAT, 2))
            views.setOnClickPendingIntent(R.id.widget_talk, tap(context, WidgetLaunchLink.TALK, 3))
            return views
        }

        private fun systemDark(context: Context) =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        /** Redraws one widget, e.g. after its settings were saved. */
        fun refresh(context: Context, id: Int) {
            val manager = AppWidgetManager.getInstance(context)
            LauncherWidget().onAppWidgetOptionsChanged(context, manager, id, manager.getAppWidgetOptions(id))
        }

        /** An intent that opens the app on [link]; also what the shortcuts use. */
        fun launchIntent(context: Context, link: WidgetLaunchLink): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse(link.url), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        private fun tap(context: Context, link: WidgetLaunchLink, code: Int): PendingIntent =
            PendingIntent.getActivity(
                context,
                code,
                launchIntent(context, link),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        /** Redraws every placed widget, e.g. after the app language changes. */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LauncherWidget::class.java))
            LauncherWidget().onUpdate(context, manager, ids)
        }
    }
}
