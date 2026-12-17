package app.conduit.android.launch

import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.conduit.android.data.tr
import app.conduit.android.data.trf
import app.conduit.android.ui.Footnote
import app.conduit.android.ui.theme.SettingsSegmentedBar
import app.conduit.android.ui.theme.SettingsToggleRow
import kotlin.math.roundToInt

private const val PREVIEW_COMPACT_HEIGHT_DP = 74
private const val PREVIEW_EXPANDED_HEIGHT_DP = 180

/**
 * The compact and expanded dock, drawn by the same [buildDockViews] the home screen uses. Only the
 * size is a stand-in for the launcher's, and sample agents show until some are chosen.
 */
@Composable
internal fun DockPreview(settings: WidgetSettings, dark: Boolean, entries: List<DockEntry>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val full = maxWidth
        val width = full.value.toInt()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (height in listOf(PREVIEW_COMPACT_HEIGHT_DP, PREVIEW_EXPANDED_HEIGHT_DP)) {
                val spec = DockSpec(settings, dark, width, height, entries)
                AndroidView(
                    factory = { FrameLayout(it) },
                    update = { frame ->
                        frame.removeAllViews()
                        frame.addView(buildDockViews(frame.context, spec).apply(frame.context, frame))
                    },
                    modifier = Modifier.width(full).height(height.dp).clearAndSetSemantics {},
                )
            }
            Footnote(tr("Preview uses the same drawing as your widget. Sample agents show until you choose some."))
        }
    }
}

@Composable
private fun <T> ChoiceChips(options: List<T>, selected: T, labelOf: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { option ->
                    FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(labelOf(option)) })
                }
            }
        }
    }
}

@Composable
private fun Caption(text: String) = Text(text, style = MaterialTheme.typography.labelLarge)

@Composable
internal fun DockAppearanceControls(
    style: WidgetStyle,
    onStyle: (WidgetStyle) -> Unit,
    appearance: WidgetAppearance,
    onAppearance: (WidgetAppearance) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Caption(tr("Theme"))
        ChoiceChips(WidgetTheme.entries, style.theme, { it.title }) { onStyle(style.withTheme(it)) }
        if (style.theme == WidgetTheme.MATERIAL_YOU) {
            SettingsSegmentedBar(WidgetAppearance.entries, appearance, { it.title }, onAppearance)
            Footnote(tr("Material You follows your wallpaper colors on Android 12 and later."))
        }
        Caption(tr("Layout"))
        SettingsSegmentedBar(DockLayoutStyle.entries, style.layout, { it.title }, { onStyle(style.copy(layout = it)) })
        Caption(tr("Accent color"))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            FilterChip(selected = style.accent == null, onClick = { onStyle(style.copy(accent = null)) }, label = { Text(tr("Theme default")) })
            WIDGET_ACCENTS.forEachIndexed { index, color ->
                val chosen = style.accent == color
                androidx.compose.foundation.layout.Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color(color))
                        .border(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                        .clickable(role = Role.RadioButton, onClickLabel = trf("Accent %s", (index + 1).toString())) {
                            onStyle(style.copy(accent = color))
                        },
                )
            }
        }
        Caption(trf("Background opacity %s", "${style.opacity}%"))
        Slider(value = style.opacity.toFloat(), onValueChange = { onStyle(style.copy(opacity = it.roundToInt())) }, valueRange = 0f..100f)
        Caption(tr("Avatar size"))
        SettingsSegmentedBar(AvatarSize.entries, style.avatarSize, { it.title }, { onStyle(style.copy(avatarSize = it)) })
        Caption(tr("Avatar shape"))
        SettingsSegmentedBar(AvatarShape.entries, style.shape, { it.title }, { onStyle(style.copy(shape = it)) })
        SettingsToggleRow(tr("Show header"), style.showHeader, { onStyle(style.copy(showHeader = it)) },
            subtitle = tr("The header and settings shortcut need a widget at least two rows tall."))
        SettingsToggleRow(tr("Show agent names"), style.showNames, { onStyle(style.copy(showNames = it)) })
        SettingsToggleRow(tr("Show decorative borders"), style.showBorders, { onStyle(style.copy(showBorders = it)) })
        TextButton(onClick = { onStyle(style.resetToThemeDefaults()) }) { Text(tr("Reset appearance to theme defaults")) }
    }
}
