# Nova design system

One rule: **screens never invent values.** Every colour, size, corner, text style and animation comes from
`ui/theme/*`, `ui/Motion.kt` or a component in `ui/components/*`. `python3 tools/check_design_tokens.py`
(run in CI) fails the build if a screen bypasses them: raw colours, corners, text styles, dp values, alphas, durations, system toasts and click handling.

## Tokens

| Area | Where | Use |
|---|---|---|
| Colour | `theme/Theme.kt` → `Nova.*` | Background `Nova.Black`, text `Nova.White` (both flip in light theme), muted text `TextMuted`, surfaces `Card` / `CardRaised` / `Pill`, borders `CardBorder` / `PillBorder`, accent `Lime` (fills) and `LimeInk` (accent text/icons), content on accent `OnLime`, solid control in the text colour `Inverse` with content `OnInverse`, status `Red` / `Orange` / `Green` |
| Spacing | `theme/Dimens.kt` → `NovaSpace` (4dp grid), `NovaLayout` | Screen edge 16, card padding 20, block gap 12, section top 16, label inset 4 |
| Sizes | `NovaSize`, `NovaIconSize`, `NovaStroke`, `NovaMapSize`, `NovaMenu` | Control 48, row 72, row button 56, chip 40, icons 16 / 20 / 24, hairline 1, emphasis 2, progress bar 4 |
| Shape | `theme/Shape.kt` → `NovaShapes` | Card 28 · Pill 24 (rows, buttons, menus) · Control 16 · Thumb 12 · Check 8. Nested radius = outer radius − gap |
| Type | `theme/Type.kt` → `NovaType` (family from `theme/Fonts.kt`) | ScreenTitle 24 · Title 20 · Heading 18 · Button 16 · Body 15 · Caption 13 · Small 12 · Label 11. `Timer` and `Display` use tabular figures so live numbers never jitter |
| Elevation | `NovaElevation`, `NovaAlpha` | Flat by default. Only menus, the slide knob and the live speed bar float |
| Motion | `Motion.kt` | see below |

## Motion

- **Press:** `Modifier.pressable(shape, Press.Pill | Card | Small | None)`. Spring press-in plus ripple. Full-width rows use `Press.Card`, compact pills `Press.Pill`, small hit areas `Press.Small`.
- **State change** (selected, on/off, enabled): `stateSpec()`. 200 ms, standard easing, for every fill, outline, text colour, switch and checkbox.
- **Screens:** `panelTransition` (Settings from the left, Regions from the bottom), `sidePanelTransition` (Settings pages from the right), `screenTransition` (Home ⇄ Connected). Leaving is always faster than arriving.
- **In place:** `expandEnter()` / `collapseExit()`, `fadeTransition()`, `statusTransition()`, `searchTransition()`, `menuPageTransition()`.
- **Released drag:** `returnSpring()`.
- **Toast:** `toastEnter()` / `toastExit()`, shown by `NovaToastHost` (see Messages).
- **Haptics:** `rememberTick()` is the one light tick for choosing something (switch, chip, accent, appearance). Slide-to-confirm keeps its own stronger tap.
- **Focus:** a text field's outline fades to the accent while it is edited (red when in error), through `stateSpec()`.

## Components (use these, do not rebuild them)

| Need | Component |
|---|---|
| Screen frame, title row, scrolling body | `NovaScreen`, `NovaHeader` / `NovaPageHeader`, `NovaScrollColumn` |
| Buttons | `NovaButton` (Primary / Secondary / Destructive), `NovaTextButton`, `NovaIconPill`, `NovaRowButton`, `NovaBackButton` |
| Containers | `NovaCard`, `EmptyStateCard`, `SettingsGroup`, `chipSurface()` (every pill, chip and row surface) |
| Settings rows | `SettingsToggleRow`, `SettingsLinkRow`, `SettingsChoiceRow`, `SettingsInfoRow`, `NovaSwitch` |
| Selection | `NovaChipRow`, `NovaCheckbox`, `AccentPicker`, `AppearancePicker` |
| Input | `NovaTextField` (`shape = NovaShapes.Pill` when it sits beside or above pills and settings groups, default `Field` inside dialogs and forms), `NovaSearchField`, `NovaFieldLabel` |
| Headings | `SectionHeader` (lists of servers/apps), `SectionLabel` / `SettingsHeading` (groups of settings rows) |
| Messages | `NovaNote` (helper/error text), `NovaEmptyText`, `NovaInlineMessage` (animated error/warning), `NovaDialogText`, **toast:** `LocalNovaToaster.current.show("Link copied")` (never `android.widget.Toast`) |
| Overlays | `NovaDialog`, `NovaDropdownMenu` + `NovaMenuItem` / `NovaSubMenuItem` / `NovaMenuBack` / `NovaMenuLabel` / `NovaMenuDivider`, positions from `NovaMenu.Below / OverRow / AtPress` |

## Adding a screen

1. Wrap it in `NovaScreen`; start with `NovaHeader` or `NovaPageHeader`; put the body in `NovaScrollColumn` (or a `LazyColumn` with `NovaLayout` paddings).
2. Compose from the components above. If something is missing, add it to `ui/components`, not to the screen.
3. Run `python3 tools/check_design_tokens.py`.

## Intentional differences (not drift)

- Selected **server row** is a solid accent fill (it is the app's primary choice); selected chips and app rows use the accent wash.
- `SectionHeader` (white, 18sp) heads lists; `SectionLabel` (muted, 13sp) heads groups of settings rows.
- Home region chips are 48dp pills; form chips are 40dp rounded squares.
- Text fields: 16dp (`Field`) inside dialogs, 24dp (`Pill`) on pages, so a field next to the 48dp add pill or above a settings group shares its corner.
- Inline text links keep `Press.None` (ripple only) but still get a 48dp hit area.
- Orb colours, icon glyph geometry and world-map data are artwork and are exempt from the guard.
- The home screen widget cannot use Compose, so its corners come from `res/values/dimens.xml` (`nova_radius_card` = `NovaRadius.Card`, `nova_radius_control` = `NovaRadius.Control`) and its colours are the dark palette. Its spacing and text sizes are `nova_widget_*` in the same file. Change them together with `Shape.kt` / `Theme.kt` / `Type.kt`.

## Rules the guard cannot check

- Never draw `OnLime` on `Nova.White`: in the light theme that is black on near-black. A solid control in the text colour uses `Inverse` + `OnInverse`.
- One muted text colour (`TextMuted`). `IconMuted` is for icons and decorative glyphs only.
- A spacing token is not a size: a bar thickness is `NovaSize.*`, not `NovaSpace.*`.

## Fonts (temporary switcher)

Settings → App settings → **Font** changes the typeface of the whole app at run time, so candidates can be compared on the real screens. Every font file in `app/src/main/res/font` appears in the list by itself, named `<family>_<weight>` (`outfit_regular.ttf`, `outfit_bold.ttf`, or one `dm_sans_variable.ttf`). Lower-case letters, digits and `_` only. Bundled for testing: Outfit, Poppins, Montserrat, DM Sans, Inter, Instrument Sans, Work Sans, TeX Gyre Adventor (licences in `licenses/fonts`).

When one is chosen: keep only its files, make `NovaFont` in `Type.kt` return that family, and delete `Fonts.kt`, the Font row in `SettingsScreen.kt`, `res/raw/keep.xml` and the `R$font` rule in `proguard-rules.pro`. The home screen widget uses the system font (XML layouts cannot follow the picker).
