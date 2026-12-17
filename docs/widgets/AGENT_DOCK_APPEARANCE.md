# Agent Dock appearance

The dock keeps its `RemoteViews` architecture and API 26 support. Portraits, the
background and the header are drawn with `Canvas` into bitmaps that are bounded
(background and header at most 720 px on the long side, each tile at most 360 px),
then placed in `ImageView`s. It adds no polling, services, requests or
dependencies, and shows no agent status or telemetry.

## Reusable model

| Piece | Where | Role |
| --- | --- | --- |
| `WidgetStyle`, `WidgetTheme`, `DockLayoutStyle`, `AvatarShape`, `AvatarSize` | `launch/WidgetStyle.kt` | Per-widget choices, stored as a `style` object inside the existing versioned settings JSON. Missing or damaged values read as defaults, so earlier widgets keep working. |
| `widgetPalette`, `materialPalette` | `launch/WidgetStyle.kt` | Theme colours. Material You uses Android 12+ dynamic colours and a baseline palette before that. |
| `dockMetrics` | `launch/WidgetStyle.kt` | Columns, rows, cell and portrait sizes from the widget size in dp. |
| `DockPainter`, `buildDockViews` | `launch/DockRenderer.kt` | Draws and assembles the `RemoteViews`. Future Agent Overview, Pulse and Command Center widgets can reuse the style, palette and painter. |

The settings preview applies the same `RemoteViews` that `buildDockViews` makes for the
home screen, so both follow the same rules. Only the widget size is a stand-in for the
launcher's, and sample agents show until agents are chosen.

## Themes

| Theme | Look |
| --- | --- |
| JARVIS HUD | `#07121C` navy, `#47DFFF` cyan. Double-ring illuminated avatars (glow, solid inner ring, dashed outer ring), corner brackets, faint grid, condensed uppercase type, thin cyan divider. |
| Terminal | `#081208` near-black, `#9BF66A` phosphor green. Monospace type, chamfered portrait frames with green duotone and scanlines, double chamfered border, `[BRACKETED]` labels and `[OPEN]` actions. Original shapes only. |
| AMOLED | Pure black, large avatars, thin gray hairlines, light weight type, no cards. |
| Material You | Dynamic colours, rounded containers sized to their content, medium weight type, light or dark. |

## Settings

Theme, layout (Dock row, Grid, List), accent colour, background opacity, avatar
size, circular or rounded-square avatars (Terminal draws both as angular frames), header,
agent names, decorative borders, the existing privacy choice, agent selection and order,
and reset to theme defaults. The header hides when the widget is under 100 dp tall.
Names are drawn into bitmaps, so they do not follow system font scaling; each tile has a content description.

## Privacy

Unchanged: without **Show private content**, tiles show "Agent N" and numbers, never names or pictures.
Restore clears that choice and the agents but keeps the style.

## Renders

CI uploads `agent-dock-renders` (Robolectric native graphics; generated gradient portraits, not
agent pictures, and **not launcher screenshots**). Copies are in [previews/](previews/).

### Gallery (Robolectric renders, not launcher screenshots)

| Theme | Compact dock (250×74 dp) | Expanded grid (250×180 dp) | Expanded list (250×180 dp) |
| --- | --- | --- | --- |
| JARVIS HUD | ![](previews/jarvis-compact.png) | ![](previews/jarvis-expanded-grid.png) | ![](previews/jarvis-expanded-list.png) |
| Terminal | ![](previews/terminal-compact.png) | ![](previews/terminal-expanded-grid.png) | ![](previews/terminal-expanded-list.png) |
| AMOLED | ![](previews/amoled-compact.png) | ![](previews/amoled-expanded-grid.png) | ![](previews/amoled-expanded-list.png) |
| Material You | ![](previews/material-compact.png) | ![](previews/material-expanded-grid.png) | ![](previews/material-expanded-list.png) |
