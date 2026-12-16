package app.conduit.android.launch

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import app.conduit.android.MainActivity
import app.conduit.android.R
import app.conduit.android.data.tr

/**
 * The home-screen launcher widget: open Conduit, start a new chat, or talk
 * (iOS ConduitWidgets `NativeLauncherWidget`, small/medium). Taps open
 * `conduit://widget/v1/...` links that [WidgetLaunchBus] hands to AppNav.
 *
 * Not ported (needs the widget snapshot the iOS app publishes for its
 * extension): the workspace/profile labels, the resume-last-chat title, the
 * "Chats" list in the large size, the Bots, Pulse and Usage widgets. The
 * Conduit-chan widget is not made: its art is the creator's.
 * Not compiled; see the PR.
 *
 * Responsive: one row tall (under [EXPANDED_MIN_HEIGHT_DP]) or an unknown
 * size draws the compact layout, anything taller the expanded one.
 */
class LauncherWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) manager.updateAppWidget(id, views(context, heightDp(manager, id)))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        manager.updateAppWidget(appWidgetId, views(context, newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)))
    }

    companion object {
        /** Smallest height at which the expanded layout fits; matches `minHeight` in the provider info. */
        const val EXPANDED_MIN_HEIGHT_DP = 110

        /** The layout for a widget [heightDp] tall; a missing or zero height is compact, which always fits. */
        fun layoutFor(heightDp: Int): Int =
            if (heightDp >= EXPANDED_MIN_HEIGHT_DP) R.layout.widget_launcher else R.layout.widget_launcher_compact

        private fun heightDp(manager: AppWidgetManager, id: Int): Int =
            manager.getAppWidgetOptions(id)?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0

        fun views(context: Context, heightDp: Int = 0): RemoteViews {
            val views = RemoteViews(context.packageName, layoutFor(heightDp))
            views.setContentDescription(R.id.widget_open, tr("Open Conduit"))
            if (heightDp >= EXPANDED_MIN_HEIGHT_DP) views.setTextViewText(R.id.widget_title, tr("Open Conduit"))
            views.setTextViewText(R.id.widget_new_chat, tr("New Chat"))
            views.setTextViewText(R.id.widget_talk, tr("Talk"))
            views.setOnClickPendingIntent(R.id.widget_open, tap(context, WidgetLaunchLink.OPEN, 1))
            views.setOnClickPendingIntent(R.id.widget_new_chat, tap(context, WidgetLaunchLink.NEW_CHAT, 2))
            views.setOnClickPendingIntent(R.id.widget_talk, tap(context, WidgetLaunchLink.TALK, 3))
            return views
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
            for (id in ids) manager.updateAppWidget(id, views(context, heightDp(manager, id)))
        }
    }
}
