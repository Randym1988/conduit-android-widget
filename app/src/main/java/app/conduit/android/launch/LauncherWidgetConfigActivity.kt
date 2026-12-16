package app.conduit.android.launch

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.conduit.android.ConduitApp
import app.conduit.android.R
import app.conduit.android.data.tr
import app.conduit.android.data.trf
import app.conduit.android.ui.AppLanguageController
import app.conduit.android.ui.ConduitTheme
import app.conduit.android.ui.Footnote
import app.conduit.android.ui.theme.AppearanceSettings
import app.conduit.android.ui.theme.ConduitAccentButton
import app.conduit.android.ui.theme.ConduitColors
import app.conduit.android.ui.theme.ConduitSectionHeader
import app.conduit.android.ui.theme.ConduitSettingsCard
import app.conduit.android.ui.theme.SettingsSegmentedBar
import app.conduit.android.ui.theme.SettingsSubpageScaffold
import app.conduit.android.ui.theme.SettingsToggleRow

/**
 * Settings for one placed launcher widget, shown when it is added and, where
 * the launcher supports it, when it is reconfigured. The result stays
 * CANCELED until Save, so backing out removes a widget that was just added.
 */
open class LauncherWidgetConfigActivity : ComponentActivity() {
    protected open val dock = false
    private val provider get() = if (dock) AgentDockWidget::class.java else LauncherWidget::class.java
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageController.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, resultIntent(id))
        // The intent is untrusted: only a live widget of this provider may be configured.
        if (!WidgetSettingsStore.owns(this, id, provider)) {
            finish()
            return
        }
        val saved = WidgetSettingsStore.load(this, id)
        val state = if (dock) (application as? ConduitApp)?.agentDock else null
        val initial = if (dock) WidgetSettingsStore.loadDock(this, id).second else null
        setContent {
            ConduitTheme {
                var appearance by rememberSaveable { mutableStateOf(saved.appearance) }
                var showPrivate by rememberSaveable { mutableStateOf(saved.showPrivateContent) }
                val revision = state?.revision?.collectAsState()?.value
                val scope = androidx.compose.runtime.remember(revision) { state?.scope() }
                val bots = androidx.compose.runtime.remember(revision) { state?.bots() }
                var selected by rememberSaveable(scope) { mutableStateOf(ArrayList(
                    initial?.bots
                        ?.map { it.id }?.takeIf { initial.scope == scope }.orEmpty(),
                )) }
                SettingsSubpageScaffold(title = if (dock) tr("Agent Dock") else tr("Widget settings"), onBack = ::finish) {
                    if (dock) item(key = "agents") {
                        ConduitSectionHeader(title = tr("Bots"), horizontalPadding = 0.dp)
                        ConduitSettingsCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                if (bots.isNullOrEmpty()) Footnote(tr("Open Bots in Conduit to load your agents."))
                                for (name in selected.toList()) {
                                    val bot = bots?.firstOrNull { it.name == name }
                                    val label = bot?.displayLabel ?: tr("Unavailable agent")
                                    val index = selected.indexOf(name)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(label, Modifier.weight(1f))
                                        if (index > 0) TextButton(onClick = {
                                            selected = ArrayList(selected).apply { add(index - 1, removeAt(index)) }
                                        }) { Text(trf("Move %s up", label)) }
                                        TextButton(onClick = { selected = ArrayList(selected - name) }) { Text(tr("Remove")) }
                                    }
                                }
                                if (selected.size < DOCK_LIMIT) {
                                    bots.orEmpty().filter { it.name !in selected }.forEach { bot ->
                                        TextButton(onClick = { selected = ArrayList(selected + bot.name) }) {
                                            Text(trf("Add %s", bot.displayLabel))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "appearance") {
                        ConduitSectionHeader(title = tr("Appearance"), horizontalPadding = 0.dp)
                        ConduitSettingsCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (!dock) WidgetPreview(WidgetSettings(appearance, showPrivate))
                                SettingsSegmentedBar(
                                    options = WidgetAppearance.entries,
                                    selectedOption = appearance,
                                    labelOf = { it.title },
                                    onSelect = { appearance = it },
                                )
                                Footnote(tr("Follow app uses the theme chosen in Conduit’s Appearance settings."))
                            }
                        }
                    }
                    item(key = "privacy") {
                        ConduitSectionHeader(title = tr("Privacy"), horizontalPadding = 0.dp)
                        ConduitSettingsCard(modifier = Modifier.fillMaxWidth()) {
                            SettingsToggleRow(
                                title = tr("Show private content"),
                                subtitle = if (dock) tr("Show agent names and pictures when app lock is off.")
                                else tr("Off keeps this widget to generic actions. Widgets that show chat or agent details will follow this choice."),
                                checked = showPrivate,
                                onCheckedChange = { showPrivate = it },
                            )
                        }
                    }
                    item(key = "save") {
                        ConduitAccentButton(
                            label = tr("Save"),
                            onClick = {
                                val settings = WidgetSettings(appearance, showPrivate)
                                if (dock) {
                                    if (state?.scope() != scope) return@ConduitAccentButton
                                    val live = state?.bots().orEmpty()
                                    val previous = initial?.takeIf { it.scope == scope }?.bots.orEmpty()
                                    val picks = selected.mapNotNull { name ->
                                        previous.firstOrNull { it.id == name }
                                            ?: live.firstOrNull { it.name == name }?.let { DockBot(it.name, it.canonicalSessionId) }
                                    }
                                    if (picks.size != selected.size) return@ConduitAccentButton
                                    val selection = scope?.let { DockSelection(it, java.util.UUID.randomUUID().toString(), picks) }
                                    if (WidgetSettingsStore.saveDock(this@LauncherWidgetConfigActivity, id, settings, selection)) {
                                        AgentDockWidget.refresh(this@LauncherWidgetConfigActivity, id)
                                        finishSaved(id)
                                    }
                                } else save(id, settings)
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }

    internal fun save(id: Int, settings: WidgetSettings) {
        if (!WidgetSettingsStore.save(this, id, settings)) return
        LauncherWidget.refresh(this, id)
        finishSaved(id)
    }

    private fun finishSaved(id: Int) {
        setResult(RESULT_OK, resultIntent(id))
        finish()
    }

    private fun resultIntent(id: Int) = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
}

class AgentDockConfigActivity : LauncherWidgetConfigActivity() {
    override val dock = true
}

/** A small picture of the widget in the chosen colours; hidden from screen readers, which hear the choices. */
@Composable
private fun WidgetPreview(settings: WidgetSettings) {
    val dark = settings.isDark(AppearanceSettings.preference, androidx.compose.foundation.isSystemInDarkTheme())
    val surface = colorResource(if (dark) R.color.widget_surface_dark else R.color.widget_surface_light)
    val button = colorResource(if (dark) R.color.widget_button_dark else R.color.widget_button_light)
    val text = colorResource(if (dark) R.color.widget_text_dark else R.color.widget_text_light)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(surface)
            .padding(12.dp)
            .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AndroidView(
            factory = { context ->
                ImageView(context).apply {
                    setImageResource(R.mipmap.ic_launcher)
                    importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            },
            modifier = Modifier.size(36.dp),
        )
        for (label in listOf(tr("New Chat"), tr("Talk"))) {
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(button),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
