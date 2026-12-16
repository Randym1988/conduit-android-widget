package app.conduit.android.launch

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import app.conduit.android.ConduitApp
import app.conduit.android.MainActivity
import app.conduit.android.R
import app.conduit.android.data.tr
import app.conduit.android.data.trf
import app.conduit.android.proto.BotProfile
import app.conduit.android.proto.BotChatLookupRow
import app.conduit.android.ui.ChatStoredRoute
import app.conduit.android.ui.theme.AppearanceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.util.UUID

internal const val DOCK_LIMIT = 6

internal data class DockScope(val dashboard: String, val signIn: String, val profile: String)
internal data class DockBot(val id: String, val canonicalChat: String?)
internal data class DockSelection(val scope: DockScope, val token: String, val bots: List<DockBot>)
internal data class DockTap(val widget: Int, val token: String, val slot: Int) {
    fun uri(): Uri = Uri.Builder().scheme("conduit").authority("agent-dock")
        .appendPath(widget.toString()).appendPath(token).appendPath(slot.toString()).build()

    companion object {
        fun parse(uri: Uri): DockTap? {
            if (uri.scheme != "conduit" || uri.authority != "agent-dock" || uri.pathSegments.size != 3) return null
            val (widget, token, slot) = uri.pathSegments
            return DockTap(
                widget.toIntOrNull()?.takeIf { it > 0 } ?: return null,
                token.takeIf { it.length == 36 } ?: return null,
                slot.toIntOrNull()?.takeIf { it in 0 until DOCK_LIMIT } ?: return null,
            )
        }
    }
}

internal fun DockSelection.target(tap: DockTap, current: DockScope?): DockBot? =
    bots.getOrNull(tap.slot).takeIf { scope == current && token == tap.token }

internal fun DockBot.matches(bot: BotProfile): Boolean =
    bot.name == id && !bot.isHiddenByMeta &&
        bot.canonicalSessionId == canonicalChat

/**
 * A process-local projection of the roster and pictures already loaded by Conduit.
 * It is memory only and never authorization: taps revalidate against the server.
 */
internal class AgentDockState(private val app: ConduitApp) {
    private val prefs by lazy { app.getSharedPreferences("agent_dock_sign_in", Context.MODE_PRIVATE) }
    private val changes = MutableStateFlow(0)
    val revision: kotlinx.coroutines.flow.StateFlow<Int> = changes
    private var currentGeneration = -1L
    private var catalogScope: DockScope? = null
    private var catalog: List<BotProfile>? = null
    private val avatars = android.util.LruCache<String, Bitmap>(24)
    val taps = MutableStateFlow<DockTap?>(null)

    @Synchronized fun scope(): DockScope? {
        if (currentGeneration != app.connection.dockGeneration.get()) return null
        val credentials = app.connection.activeDockCredentials() ?: return null
        if (app.appLock.locked.value || app.appLock.needsUnlock(credentials)) return null
        val dashboard = app.dashboardRegistry.find(credentials.baseUrl)?.id ?: return null
        val signIn = prefs.getString("id", null) ?: return null
        return DockScope(dashboard, signIn, credentials.profile)
    }

    @Synchronized fun sessionChanged(reset: Boolean) {
        if (reset || !prefs.contains("id")) {
            prefs.edit().putString("id", UUID.randomUUID().toString()).commit()
        }
        currentGeneration = if (prefs.contains("id")) app.connection.dockGeneration.get() else -1L
        catalogScope = null
        catalog = null
        avatars.evictAll()
        changed()
    }

    @Synchronized fun roster(generation: Long, bots: List<BotProfile>?) {
        if (generation != currentGeneration || generation != app.connection.dockGeneration.get()) return
        // A failed or dropped request is not a revocation: keep the last roster. Only a
        // loaded roster, sign-out or account change updates or clears what the widget shows.
        if (bots == null) return
        val current = scope()
        val visible = bots.filterNot { it.isHiddenByMeta }.takeIf { current != null }
        if (current == catalogScope && visible == catalog) return
        if (current != catalogScope || visible == null) avatars.evictAll()
        val previous = catalog.orEmpty().associateBy { it.name }
        catalogScope = current
        catalog = visible
        val targets = visible.orEmpty().associateBy { it.name }
        avatars.snapshot().keys.forEach { name ->
            val target = targets[name]
            if (target?.hasAvatar != true || target.canonicalSessionId != previous[name]?.canonicalSessionId) {
                avatars.remove(name)
            }
        }
        changed()
    }

    @Synchronized fun avatar(generation: Long, name: String, bytes: ByteArray) {
        if (generation != currentGeneration) return
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, AgentDockWidget::class.java))
        if (ids.isEmpty()) return
        if (scope() == null || scope() != catalogScope || catalog?.any { it.name == name && it.hasAvatar } != true) return
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 128) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let {
            avatars.put(name, it)
            changed()
        }
    }

    @Synchronized fun bots(): List<BotProfile>? =
        catalog.takeIf { scope() != null && scope() == catalogScope }

    @Synchronized fun picture(bot: BotProfile): Bitmap? =
        avatars.get(bot.name).takeIf { bot.hasAvatar }

    fun connected() = app.connection.status.value.connected

    @Synchronized fun changed() {
        changes.value += 1
        AgentDockWidget.refreshAll(app)
    }
}

internal data class DockGrid(val columns: Int, val rows: Int, val large: Boolean)

private const val DOCK_HEADER_DP = 40
private const val DOCK_PADDING_DP = 8
private const val DOCK_MIN_TILE_DP = 56
private const val DOCK_LARGE_TILE_DP = 76

/** Sizes the tile grid from the widget's size in dp. Unknown sizes (0) read as one compact row. */
internal fun dockGrid(widthDp: Int, heightDp: Int, count: Int): DockGrid {
    val width = widthDp - DOCK_PADDING_DP
    val height = heightDp - DOCK_HEADER_DP - DOCK_PADDING_DP
    val columns = minOf((width / DOCK_MIN_TILE_DP).coerceIn(1, DOCK_LIMIT), count.coerceAtLeast(1))
    val rows = minOf((height / DOCK_MIN_TILE_DP).coerceIn(1, 2), (count + columns - 1) / columns)
    val tile = minOf(width / columns, height / rows)
    return DockGrid(columns, rows, tile >= DOCK_LARGE_TILE_DP)
}

class AgentDockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { onAppWidgetOptionsChanged(context, manager, it, manager.getAppWidgetOptions(it)) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        val state = (context.applicationContext as? ConduitApp)?.agentDock
        synchronized(state ?: this) {
            manager.updateAppWidget(id, render(context, id, options))
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetSettingsStore.delete(context, it, dock = true) }
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetSettingsStore.restore(context, oldIds, newIds, dock = true)
    }

    companion object {
        private fun render(context: Context, id: Int, options: Bundle): RemoteViews {
            val (settings, selection) = WidgetSettingsStore.loadDock(context, id)
            val state = (context.applicationContext as? ConduitApp)?.agentDock
            val dark = settings.isDark(AppearanceSettings.preference,
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
            val background = if (dark) R.drawable.widget_background else R.drawable.widget_background_light
            val card = if (dark) R.drawable.widget_button_background else R.drawable.widget_button_background_light
            val text = context.getColor(if (dark) R.color.widget_text_dark else R.color.widget_text_light)
            val views = RemoteViews(context.packageName, R.layout.widget_agent_dock)
            views.setInt(R.id.dock_root, "setBackgroundResource", background)
            views.setTextColor(R.id.dock_message, text)
            views.removeAllViews(R.id.dock_rows)
            views.setViewVisibility(R.id.dock_message, View.VISIBLE)
            views.setTextColor(R.id.dock_title, text)
            views.setInt(R.id.dock_settings, "setColorFilter", text)
            views.setOnClickPendingIntent(R.id.dock_settings, PendingIntent.getActivity(context, 0,
                setupIntent(context, id, AgentDockConfigActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val roster = state?.bots()
            val scoped = selection?.takeIf { it.scope == state?.scope() }
            val available = scoped?.bots?.mapIndexedNotNull { slot, target ->
                roster?.singleOrNull(target::matches)?.let { slot to it }
            }.orEmpty()
            if (available.isEmpty()) {
                val message = when {
                    selection == null || selection.bots.isEmpty() -> tr("Choose agents")
                    state?.scope() == null -> tr("Open Conduit to unlock or sign in")
                    scoped == null -> tr("Agent Dock unavailable for this account")
                    roster == null -> tr("Open Bots to load your agents")
                    state?.connected() != true -> tr("Disconnected")
                    else -> tr("Selected agents are unavailable")
                }
                views.setTextViewText(R.id.dock_message, message)
                val activity = if (selection == null || selection.bots.isEmpty()) AgentDockConfigActivity::class.java else MainActivity::class.java
                views.setOnClickPendingIntent(R.id.dock_message,
                    PendingIntent.getActivity(context, 0, setupIntent(context, id, activity), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                return views
            }
            views.setViewVisibility(R.id.dock_message, View.GONE)
            val shown = dockGrid(
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT), available.size)
            val showPrivate = settings.showPrivateContent
            val tileLayout = if (shown.large) R.layout.widget_agent_dock_tile else R.layout.widget_agent_dock_tile_compact
            available.take(shown.columns * shown.rows).chunked(shown.columns).forEach { group ->
                val row = RemoteViews(context.packageName, R.layout.widget_agent_dock_row)
                group.forEach { (slot, bot) ->
                    val tile = RemoteViews(context.packageName, tileLayout)
                    val label = if (showPrivate) bot.displayLabel else trf("Agent %s", (slot + 1).toString())
                    tile.setInt(R.id.dock_tile, "setBackgroundResource", card)
                    tile.setTextColor(R.id.dock_label, text)
                    tile.setTextViewText(R.id.dock_label, label)
                    tile.setContentDescription(R.id.dock_tile, label)
                    if (showPrivate) state?.picture(bot)?.let { tile.setImageViewBitmap(R.id.dock_avatar, it) }
                    tile.setOnClickPendingIntent(R.id.dock_tile, pending(context, DockTap(id, checkNotNull(scoped).token, slot)))
                    row.addView(R.id.dock_row, tile)
                }
                views.addView(R.id.dock_rows, row)
            }
            return views
        }

        private fun setupIntent(context: Context, id: Int, activity: Class<*>) = Intent(context, activity)
            .setData(Uri.Builder().scheme("conduit").authority("dock-setup").appendPath(id.toString()).build())
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)

        internal fun pending(context: Context, tap: DockTap): PendingIntent =
            PendingIntent.getActivity(context, 0, Intent(Intent.ACTION_VIEW, tap.uri(), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, AgentDockWidget::class.java))
            AgentDockWidget().onUpdate(context, manager, ids)
        }

        fun refresh(context: Context, id: Int) {
            val manager = AppWidgetManager.getInstance(context)
            AgentDockWidget().onUpdate(context, manager, intArrayOf(id))
        }
    }
}

/** Taps can revalidate against the server. Widget rendering and configuration only read local state. */
internal suspend fun resolveDockTap(
    app: ConduitApp,
    connection: app.conduit.android.ui.ConduitConnection,
    tap: DockTap,
): String? {
    val generation = app.connection.dockGeneration.get()
    fun target(): DockBot? {
        if (app.connection.dockGeneration.get() != generation ||
            !WidgetSettingsStore.owns(app, tap.widget, AgentDockWidget::class.java)) return null
        return WidgetSettingsStore.loadDock(app, tap.widget).second?.target(tap, app.agentDock.scope())
    }
    val selected = target() ?: return null
    kotlinx.coroutines.withTimeoutOrNull(12_000L) {
        app.connection.status.first { it.connected }
    } ?: return null
    if (target() != selected) return null
    return try {
        val bot = connection.botRoster()?.bots?.singleOrNull(selected::matches) ?: return null
        fun stillAuthorized() = target() == selected && app.agentDock.bots()?.any {
            selected.matches(it) && it.canonicalSessionId == bot.canonicalSessionId
        } == true
        if (!stillAuthorized()) return null
        val rows = connection.findBotChatSession(bot.name) ?: return null
        val id = dockChat(bot, rows) ?: return null
        ChatStoredRoute.build(id, bot.name).takeIf { stillAuthorized() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

internal fun dockChat(bot: BotProfile, rows: List<BotChatLookupRow>): String? {
    val canonical = bot.canonicalSessionId?.takeIf { it.isNotBlank() } ?: return null
    return rows.singleOrNull { row ->
        row.isCanonicalTitle() && (canonical == row.id || canonical == row.resolvedId)
    }?.resumeTargetId
}
