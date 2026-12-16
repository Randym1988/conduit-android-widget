package app.conduit.android.launch

import android.appwidget.AppWidgetManager
import android.content.Context
import app.conduit.android.data.tr
import app.conduit.android.ui.theme.ThemePreference
import org.json.JSONObject

/** How one widget is coloured: like the app's theme, or always light or dark. */
enum class WidgetAppearance(val key: String, private val titleEn: String) {
    FOLLOW_APP("follow", "Follow app"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    val title: String get() = tr(titleEn)

    companion object {
        fun fromKey(key: String?): WidgetAppearance = entries.firstOrNull { it.key == key } ?: FOLLOW_APP
    }
}

/**
 * The choices for one placed widget. Defaults are the safe ones: follow the
 * app, and no private content (reserved for widgets that show chat or agent
 * details; none do yet).
 */
data class WidgetSettings(
    val appearance: WidgetAppearance = WidgetAppearance.FOLLOW_APP,
    val showPrivateContent: Boolean = false,
) {
    /** Whether the widget draws dark, given the app's theme pick and whether the device is dark. */
    fun isDark(app: ThemePreference, systemDark: Boolean): Boolean = when (appearance) {
        WidgetAppearance.DARK -> true
        WidgetAppearance.LIGHT -> false
        WidgetAppearance.FOLLOW_APP -> when (app) {
            ThemePreference.DARK -> true
            ThemePreference.LIGHT -> false
            ThemePreference.SYSTEM -> systemDark
        }
    }
}

/**
 * Local, per-widget settings, one versioned JSON value per appWidgetId (ids
 * are unique across providers, so later widgets can share this). Holds no
 * account data. A missing, damaged or newer-version value reads as the
 * defaults; the invalid id never reads or writes.
 */
object WidgetSettingsStore {
    private const val PREFS_NAME = "conduit_widget_settings"
    private const val VERSION = 1

    fun load(context: Context, id: Int): WidgetSettings {
        val json = prefs(context).getString(key(id), null) ?: return WidgetSettings()
        return runCatching {
            val o = JSONObject(json)
            if (o.getInt("v") != VERSION) return WidgetSettings()
            WidgetSettings(
                appearance = WidgetAppearance.fromKey(o.optString("appearance")),
                showPrivateContent = o.optBoolean("private", false),
            )
        }.getOrDefault(WidgetSettings())
    }

    /** Saves synchronously, so the caller can redraw and return at once. False for an invalid id. */
    fun save(context: Context, id: Int, settings: WidgetSettings): Boolean {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return false
        val json = JSONObject()
            .put("v", VERSION)
            .put("appearance", settings.appearance.key)
            .put("private", settings.showPrivateContent)
        return prefs(context).edit().putString(key(id), json.toString()).commit()
    }

    fun delete(context: Context, id: Int) {
        prefs(context).edit().remove(key(id)).apply()
    }

    /** A launcher restore gave the widget [newId]: carry its settings over. */
    fun move(context: Context, oldId: Int, newId: Int) {
        val saved = prefs(context).getString(key(oldId), null) ?: return
        prefs(context).edit().remove(key(oldId)).putString(key(newId), saved).apply()
    }

    private fun key(id: Int) = "widget.$id"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
