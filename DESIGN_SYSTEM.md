# Nova design system

Everything visual comes from `app/src/main/java/com/novavpn/app/ui/theme/` and `ui/Motion.kt`.
Screens never use raw colours, dp values, font sizes, radii or animation specs.

## Tokens

| Concern | Where | Rule |
|---|---|---|
| Colour | `Nova.*` (Theme.kt) | Light/dark/accent aware. Text on an accent fill is `Nova.OnLime`. Accent text on the page is `Nova.LimeInk`. |
| Type | `NovaType.*` (Type.kt) | Colour is passed at the call site, never baked into a style. `NovaType.Mono` is for log lines only. |
| Spacing | `NovaSpace.*`, `NovaLayout.*` (Dimens.kt) | 4dp grid. Screen edge = `NovaLayout.ScreenPadding`. |
| Sizes | `NovaSize.*`, `NovaIconSize.*`, `NovaStroke.*` | 48dp minimum touch target, 56dp row control, 72dp row. |
| Shape | `NovaShapes.*` (Shape.kt) | Concentric: inner radius = outer radius - gap. |
| Elevation | `NovaElevation.*` | Flat by default. Only floating things (menus, toasts, slide knob) cast a shadow. |
| Opacity | `NovaAlpha.*` | No inline alpha literals. |
| Motion | `Motion.*`, `stateSpec()`, `Press.*` | State change = `stateSpec()` (200ms). Enter decelerates, exit accelerates and is faster. |

## Components (ui/components)

- Page frame: `NovaScreen`, `NovaHeader`, `NovaPageHeader`, `NovaScreenTitle`, `NovaScrollColumn`
- Section titles: `SectionHeader` (list groups, with count), `SectionLabel` (small muted label above a group), `NovaNote` (explanatory text)
- Buttons: `NovaButton` (Primary / Secondary / Destructive), `NovaTextButton`, `NovaIconPill`, `NovaBackButton`
- Surfaces: `NovaCard`, `EmptyStateCard`, `SettingsGroup`, `Modifier.chipSurface(shape, selected, focused)`
- Inputs: `NovaTextField`, `NovaSearchField` (both show an accent outline while focused), `NovaChipRow`, `NovaCheckbox`, `NovaSwitch`, `SlideToggle`
- Overlays: `NovaDialog`, `NovaDropdownMenu` + `NovaMenu*`, `NovaToastHost`

## Interaction rules

- Every tappable element uses `Modifier.pressable(shape, Press.X)` as its first modifier.
  `Press.Small` back buttons, chips, dots - `Press.Pill` buttons and pills - `Press.Card` large rows - `Press.None` rows inside a shared card.
  Popup-menu rows are built from `NovaMenuRow` (`Press.Card`), never Material's `DropdownMenuItem`.
- Every selection that changes state calls `rememberTick()` (switches, chips, accent/theme pickers, region chips, app rows, choice menus).
- Copy: sentence case, active verbs, the same verb for the action and its confirmation ("Add server" -> "Server added").
