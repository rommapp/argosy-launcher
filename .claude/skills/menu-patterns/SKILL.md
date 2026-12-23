---
name: menu-patterns
description: Menu system patterns for building settings screens, modals, and preference items. Use BEFORE building any menu UI to ensure consistency with input handling, visibility, and footer hints.
---

# Menu System Patterns

Standardized patterns for constructing menus across the Argosy launcher, covering preference item types, input behavior, visibility/disabled handling, footer hints, modals, and section navigation.

> NOTE: the `ui-overhaul` skill is the design authority for rows and controls. Every row sits
> on one frame (`ArgosyRow` / `rowFrameModifier`, `ui/primitives/RowFrame.kt`). An enum is a
> sliding pill (`SegmentedControl`) when `enumForm` (`ui/primitives/EnumForm.kt`) says its
> options fit the width budget, and a value with a down chevron that opens `EnumPickerModal`
> when they do not. `SliderPreference` renders `StepperControl`, and the private
> `InputButton.hidePriority()` in `FooterHint.kt` implements the shed order. Non-negotiables:
> value rows use edit mode (DECIDED, owner, 2026-12-22: "if it works one way in the UI, it
> should work that way throughout the whole UI"): A on a slider, stepper, sliding pill, hue
> bar or switched slider enters edit mode, Left/Right change the value only inside it, and
> B, A, Up and Down leave it keeping the value (Up/Down also move focus). A on a list enum
> opens its list; A on a toggle flips it; A never changes a value by itself. Focus never
> moves an element (fill/ring/halo/gapped border only); inline affordances are always
> visible on every row; menu rows are 40dp (52 two-line).
>
> Edit mode is one shared mechanism, `ValueEditState` in `ui/primitives/ValueEdit.kt`. A
> host keeps one per screen and provides it as `LocalValueEdit`. The shared controls
> (`StepperControl`, `SegmentedControl`, `ArgosyTrackSlider`, `SwitchedTrackSlider`,
> `HueSliderPreference`, and the list forms of `EnumPreferenceRow`, `QuickSegmentedRow`,
> `QuickProfileRow`) claim the focused row through `ValueRowClaim`, so a host that renders
> them needs no per-row table. The host's input handler calls `confirm()` on A, `back()` on
> B, `leave()` on Up/Down and shoulders, and routes Left/Right by `horizontal()`: `Adjust`
> sends the press to the value, `Navigate` treats the row as one with no horizontal
> control, `Pass` keeps the host's own handling for a row that claimed nothing. A host
> whose rows are not shared controls passes the kind to `confirm(kind)` and
> `horizontal(kind)` itself (`InGameSettingsScreen`, the per-game settings modal, the
> games view settings panel). The row keeps its normal focus fill in edit mode; only the
> control changes.

---

## Menu Item Types

### 1. Toggle (SwitchPreference)
Boolean on/off states. V2 silhouette is BOXY (rounded-square track + narrow vertical knob),
not an M3 switch.

| Input | Behavior |
|-------|----------|
| A / Tap | Toggle state |
| LEFT / RIGHT | Nothing. The handler returns UNHANDLED so the press is free for navigation |

**Examples:** Haptic feedback, sync toggles, screen dimmer

---

### 2. Enum (CyclePreference, SegmentedPreference)
One setting, one of two forms, chosen by width (`enumForm`): an option costs its character
count plus 3 and never less than 7, and a pill's options total 40 or less in a wide host and
30 or less in a narrow one (the quick panel, 4:3).

| Form | Input | Behavior |
|------|-------|----------|
| Sliding pill | A, then LEFT / RIGHT; Tap segment | A enters edit mode; in it LEFT / RIGHT move the selection one option |
| List | A / Tap | OPEN the full option list as a modal; the list is its edit state |

The cycling form with a triangle on either side of the value is dropped. Do not build it.

**Shipped:** `CyclePreference` and `SegmentedPreference` (`ui/components/PreferenceItem.kt`)
both render through `enumForm`: `SegmentedControl` (`ui/primitives/Controls.kt`) for the pill,
`RowValue` with a down chevron plus `EnumPickerModal` (`ui/components/EnumPickerModal.kt`) for
the list. A `pickerRequestToken` bump opens the list from the gamepad; the pill ignores it.
A host also provides `LocalFocusedEnumPickerToken` (`ui/primitives/EnumForm.kt`) and bumps it
on every Confirm: Settings does it in `routeConfirm`, the quick panel in its controller's
`confirm`. The focused enum row in list form opens on that bump, so a `SegmentedPreference` or
`QuickSegmentedRow` needs no per-row key. `CyclePreference` takes no `onPrev` or `isCustom`,
and its `onClick` is only for a row with no `options`.

**Examples:** Theme mode, controller layout, border style

**Options are tokens, labels are resources.** A cycle's selection mechanism is
`options.indexOf(currentValue)`, and the value it writes back is an element of
`options`, so those entries are the persisted DataStore tokens and must stay byte-exact
literals. Only the rendered label becomes a `stringResource`. `LibretroSettingDef.Cycle`
models this directly: `options` (on-disk, upstream-exact) alongside a parallel `labels` list
of `@StringRes` ids, and `labelResFor(value)` maps a stored option to its label. Getting it backwards is silent - a miss coerces to index 0 rather
than throwing, so the user's setting resets to the first option with nothing logged.

---

### 3. Stepper (SliderPreference)
Discrete stepped values; V2 silhouette is `- value +`.

| Input | Behavior |
|-------|----------|
| A | Enter edit mode, or leave it while editing |
| LEFT / RIGHT (edit mode) | Adjust value, clamp at bounds with haptic feedback |
| LEFT / RIGHT (outside edit mode) | Same as on any row (Settings: Left to the rail) |
| B / UP / DOWN (edit mode) | Leave edit mode keeping the value; Up/Down also move focus |
| Tap - or + | Adjust value |

**Boundary Behavior:**
- Clamp at min/max, trigger `HapticPattern.BOUNDARY_HIT`

**Shipped:** `SliderPreference` (`ui/components/PreferenceItem.kt`) renders
`StepperControl` (`ui/primitives/Controls.kt`), which claims the row for edit mode and fills
its value with the accent while editing.

**Examples:** UI scale, blur amount, dim level

---

### 4. Track Slider (TrackSliderPreference)
Draggable slider track for continuous or fine-grained values.

| Input | Behavior |
|-------|----------|
| Drag | Adjust value continuously via touch |
| A | Enter edit mode, or leave it while editing |
| LEFT / RIGHT (edit mode) | Adjust by step amount, clamp at bounds with haptic |
| B / UP / DOWN (edit mode) | Leave edit mode keeping the value; Up/Down also move focus |
| Tap | No action (use drag) |

**Responsive Layout:**
- Wide displays (ULTRA_WIDE, WIDE): Slider track takes right 50% of row
- Square/Tall displays (STANDARD, TALL, ULTRA_TALL): Slider takes full width below title

```kotlin
val aspectRatioClass = LocalUiScale.current.aspectRatioClass
val isWideDisplay = aspectRatioClass == AspectRatioClass.ULTRA_WIDE ||
                    aspectRatioClass == AspectRatioClass.WIDE
```

**Examples:** LED brightness (a `Custom` row in `AmbientLedSection`) and the limits in
`PerformanceProfilesSection`. The quick settings panel has its own `QuickSliderRow`
(`ui/components/QuickSettingsRows.kt`), shared by every slider on that panel.

---

### 4b. Switched Slider (QuickSwitchedSliderRow)
An on/off setting that also has a level (haptics + strength, music on/off + volume). One row,
not a toggle row plus a slider row.

| Input | Behavior |
|-------|----------|
| A | Enter edit mode, turning the setting on first if it is off; leave it while editing |
| LEFT / RIGHT (edit mode) | Adjust the level. Left below the lowest level turns it off and keeps the level; Right while off turns it on. Boundary sound at the top |
| B / UP / DOWN (edit mode) | Leave edit mode keeping the value; Up/Down also move focus |
| Tap chip | Toggle on/off; sound and haptic fire on the press |
| Drag | Adjust the level while on |

The A, off-below-lowest and on-from-off rules are PROPOSED (2026-12-22); the accent hue is
bounded at 0 and 360 under them and no longer wraps.

- The leading icon is a square chip (`SwitchChip`, `ui/primitives/SwitchedSlider.kt`):
  accent-filled when on, neutral with the icon struck through when off.
- Turning off keeps the stored level; turning on restores it. Never write the level to 0 to
  mean "off".
- Motion: off collapses the fill and thumb toward the track centre, then dims the track to
  `switchedSlider.offTrackAlpha`; on runs the reverse with the thumb last. A change mid-run
  continues from the current point (`rememberSwitchedPhase`). Reduced motion is one step.
- Value text crossfades to "Off"; a faint outline of the level stays on the track.

---

### 4c. Segmented Control (SegmentedControl)
An enum of up to four options shown all at once (`ui/primitives/Controls.kt`). Five or more
options use `CyclePreference` instead.

| Input | Behavior |
|-------|----------|
| A | Enter edit mode, or leave it while editing |
| LEFT / RIGHT (edit mode) | Move the selection one segment and apply it; boundary sound at either end |
| B / UP / DOWN (edit mode) | Leave edit mode keeping the value; Up/Down also move focus |
| Tap segment | Select and apply |

Focus alone leaves the pill at rest. Edit mode turns the selected segment solid accent. No
edge or ring.

- Short enums sit inline on the label line (`segmentedInlineWidth`); longer labels put the
  control on line two at full width.
- Selected segment: `surfaceBase` fill + accent label at rest; solid accent + on-accent label
  while the row holds focus. The selection slides over `Motion.durationMicro` and crossfades
  under reduced motion.

---

### 5. Counter
Discrete integer ranges (subset of stepper behavior).

| Input | Behavior |
|-------|----------|
| A | Enter edit mode, or leave it while editing |
| LEFT / RIGHT (edit mode) | Increment/decrement by 1, clamp with `HapticPattern.BOUNDARY_HIT` |

**Examples:** Ratings (1-10), concurrent downloads, enum-as-counter

---

### 6. Action (ActionPreference)
Buttons that trigger operations.

| Input | Behavior |
|-------|----------|
| A / Tap | Execute action |
| LEFT / RIGHT | No action |

**Examples:** Clear cache, start migration, open downloads

---

### 7. Navigation (NavigationPreference)
Links to other screens or sections.

| Input | Behavior |
|-------|----------|
| A / Tap | Navigate to target |
| LEFT / RIGHT | No action |

**Examples:** Platform settings, emulator configuration

---

### 8. Info (InfoPreference)
Read-only display values.

| Input | Behavior |
|-------|----------|
| All inputs | No click/confirm handling |

`InfoPreference` takes `isFocused: Boolean` and renders a focused state. Focusability is
decided by the section's row list, not by the component. In a section list a
`SettingsItem.Display` takes no focus and a `SettingsRow.Custom` does. In sections that still
use a sealed item class, its `isFocusable` decides, and Info rows are commonly focusable - see
`SteamItem.GnStatus`, `InstallTriage` and `AccountInfo` in
`ui/screens/settings/sections/SteamSection.kt`.

**Examples:** Version number, stats, storage usage

---

### 9. Color Picker (ColorPickerPreference / HueSliderPreference)
Color selection.

| Input | Behavior |
|-------|----------|
| Tap | Open picker or select preset |
| A on a hue bar | Enter edit mode, or leave it while editing |
| LEFT / RIGHT (edit mode) | Adjust hue value |

**Examples:** Accent color, secondary color

---

### 10. Expandable (ExpandablePreference)
Collapsible groups with child items.

| Input | Behavior |
|-------|----------|
| A / Tap | Toggle expanded/collapsed |
| LEFT / RIGHT | No action (or navigate children if expanded) |

**Examples:** Platform settings groups

---

## Visibility & Disabled Handling

### Two-Layer System

**Layer 1: Item Visibility (`visibleWhen`)** - real example from
`ui/components/QuickSettingsModels.kt`:
```kotlin
data object FanSpeed : QuickSettingsItem(
    "fanSpeed", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.FAN,
    visibleWhen = { it.deviceSettingsSupported && it.fanMode == FanMode.CUSTOM },
    needsDeviceAccess = true
)
```

**Layer 2: Disabled Behavior (`DisabledBehavior`)**

| Behavior | Visible? | Focusable? | Use Case |
|----------|----------|------------|----------|
| `HIDDEN` | No | No | Default - item removed from list |
| `LOCKED` | Yes | No | Show greyed-out, can't interact |

### Index Management

```
visibleItems()     = items where visibleWhen(state) OR disabledBehavior == LOCKED
focusableItems()   = visibleItems filtered by isFocusable(item)

focusIndex         = position in focusableItems (gamepad navigation)
listIndex          = position in visibleItems (LazyColumn rendering)
```

**Conversion Functions:**
- `focusIndexOf(item, state)` - Item -> focus index
- `itemAtFocusIndex(index, state)` - Focus index -> Item
- `focusToListIndex(focusIndex, state)` - Focus index -> list index
- `maxFocusIndex(state)` - Maximum valid focus index

### Navigation Rules

When an item becomes hidden/disabled:
1. Focus index may become invalid
2. Clamp focus to `maxFocusIndex(state)` after state changes
3. If focused item becomes unfocusable, move to next focusable item

---

## Side Panel Sections (header with rule)

Side panels (the quick settings panel) use flat rows, never cards. Each section starts with
`PanelSectionHeader` (`ui/primitives/RuledSectionHeader.kt`): the section name in capitals,
`textDim`, `labelMedium` with `quickPanel.sectionLabelTrackingSp` tracking, followed by a
hairline rule that fills the row, with a `spacingMd` gap above. The save modal's section
header is the same `RuledSectionHeader` in its title form; reuse it, never copy it. The
string resource keeps normal case; capitals are applied at render.

Rows in a side panel are 40dp (52dp two-line) and take `FocusIndicators(fill, ring)` as a
rounded rect inset from the panel edges. Value text is `textDim` at rest and accent on focus.
Rows a missing permission blocks render dimmed (`quickPanel.disabledContentAlpha`) and are
left out of d-pad traversal; a notice row with an action button above them says why.

The quick panel draws in `Overlay` with `OverlayTier.Drawer`, which stays a drawer at every
width, and with `marksModalPresence = false`. Only LB and RB change pages from the gamepad
(DECIDED, owner, 2026-12-22); the page rail is touch and display only.

| Focus | Input | Behavior |
|-------|-------|----------|
| Value row | A | Enter edit mode, or leave it while editing |
| Value row, edit mode | LEFT / RIGHT | Adjust the control |
| Value row, edit mode | B / UP / DOWN | Leave edit mode keeping the value; Up/Down also move focus |
| Row outside edit mode | LEFT / RIGHT | Nothing; never leaves the rows |
| Any | LB / RB | Step pages, wrapping; leaves edit mode |
| Any | B / R3 | Close the panel (B first leaves edit mode) |

The controller holds the panel's `ValueEditState` (`QuickSettingsController.valueEdit`) and
`QuickSettingsPanel` provides it to the rows page. `QuickSettingsController.railFocused` and
`LocalQuickPanelRowsFocused` remain, but nothing on the gamepad path sets the rail focused.

## Construction Patterns

### Section List (build every new settings section this way)

A settings section is one `SettingsSectionList` (`ui/screens/settings/menu/`). Drawing, touch,
A, Left/Right, focus limits, section jumps and search all read that list, so a row is written
once:
```kotlin
internal val mySettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "general",
            titleRes = R.string.settings_my_section_general,
            items = listOf(
                SettingsRow.Toggle(
                    key = "myToggle",
                    labelRes = R.string.settings_my_toggle_title,
                    isOn = { it.display.myToggle },
                    change = { vm, on -> vm.displayDelegate.setMyToggle(vm.viewModelScope, on) }
                ),
                SettingsRow.Slider(
                    key = "myLevel",
                    labelRes = R.string.settings_my_level_title,
                    value = { it.display.myLevel },
                    range = 0..100,
                    stepSize = SettingsInputHandler.SLIDER_STEP,
                    change = { vm, delta -> vm.displayDelegate.adjustMyLevel(vm.viewModelScope, delta) },
                    suffix = "%",
                    visibleWhen = { it.display.myToggle }
                )
            )
        )
    )
)

@Composable
fun MySection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(mySettings, uiState, viewModel)
}
```

| Row type | Use for | A | LEFT / RIGHT |
|----------|---------|---|--------------|
| `Toggle` | On/off | Flips | Unhandled |
| `Choice` | A short fixed enum | Edit mode | Step, boundary sound at the ends |
| `ListChoice` | An enum with many, long or live options | Opens the list | Calls `step`, which owns wrapping |
| `Slider` | A stepped number | Edit mode | Moves by `stepSize` |
| `Hue` | A colour picked by hue | Edit mode | Moves the hue |
| `Link` | Opens a section or modal | Opens | Unhandled |
| `Action` | Runs something | Runs | Unhandled |
| `Custom` | A control none of the above draws | `onConfirm` | `onAdjust` |

`SettingsItem.Display` is for something drawn among the rows that takes no focus.

- `key` is unique in the section and doubles as the picker key. A group's heading and spacer
  take the group key plus `Header` or `Spacer`.
- Every lambda reads the `SettingsUiState` it is given. Live options (platforms, icon packs)
  come from there too, never from a value captured when the list was built.
- Call the owning delegate from the row. Do not add a one-line forward to `SettingsViewModel`.
- A group with a null `titleRes` draws no heading. With `spacedGroups`, a group below one that can
  empty out sets `spacerWhen`, so its spacer does not open the list.
- `wideRowGaps` is for a section whose rows surround a drawing (`ControlsGuideSection`).
- A row named after a controller button passes `glyphLabelRes`, so search lists the name the pad
  prints.
- `Action` without an `icon` draws none. `Link` always has one.
- `Toggle`, `Slider`, `Link` and `Action` take a `confirmResult` when A needs another sound.
- X and Y on a row are the `onContextMenu` and `onSecondaryAction` of a `Custom` row. Return null
  when the button does nothing in that state. The footer finds the row with `focusedRow(state)`.
- A row that search also lists is a named `val` declared above the section list, and the search
  registry refers to that `val`.

Wire the section in four places:
1. `SettingsInputHandler`: add it to a `SectionListInput` loop. `pastLastGroup` is what a group
   jump returns when there is no further group.
2. `SettingsConfirmRouter`: `SettingsSection.MINE -> mySettings.confirm(vm, state)` in
   `routeConfirm`, and `mySettings.layout.maxFocusIndex(state)` where the other sections give
   their focus limit.
3. `SettingsSearchRegistry`: add the list's rows.
4. `SettingsScreen`: draw the section composable.

Tests use `SectionListHarness` (`SectionListTestSupport.kt`, beside `SectionListInputTest`):
the rows on screen per state, then A and Left/Right for every focusable row in and out of edit
mode.

The next three patterns, `route*Confirm` functions and the per-section `*SectionInput` classes
serve sections not yet converted to a list. Follow them when changing such a section, never for
a new one.

### Sealed Class Item Hierarchy (sections not yet converted)
```kotlin
private sealed class SectionItem(
    val key: String,
    val visibleWhen: (SectionState) -> Boolean = { true }
) {
    data object Toggle1 : SectionItem("toggle1")
    data object Slider1 : SectionItem(
        key = "slider1",
        visibleWhen = { it.someCondition }
    )
    companion object {
        val ALL = listOf(Toggle1, Slider1, ...)
    }
}
```

### Layout Manager (sections not yet converted)
`SettingsSectionList` builds its own `SettingsLayout`. An unconverted section declares one:
```kotlin
private val sectionLayout = SettingsLayout<SectionItem, SectionState>(
    allItems = SectionItem.ALL,
    isFocusable = { it !is SectionItem.Header },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section }
)
```

### Render Shell
`SectionPaneLayout` (`ui/screens/settings/components/SectionPaneLayout.kt`) is the shell
settings sections render into. It owns `SectionFocusedScroll` and switches between a
split-pane layout (wide displays with 2+ named sections: nav rail on the left, content on
the right) and a plain sticky-header LazyColumn. `SettingsSectionPane` draws a section list
through it, so a new section never builds its own LazyColumn.

Touch mode: a touch-down anywhere in the section content (the box under the settings header,
`observeTouchDown` in `SettingsScreen`) calls `enterTouchMode` and sets
`SettingsUiState.isTouchMode`. Every gamepad input through `SettingsInputHandler`, Back
included, calls `exitTouchMode` first. While it holds, a focus change does not scroll the list
(`shouldFollowFocus` in `ui/components/SectionScroll.kt`; the first pass still places the
list). A tapped row takes focus through `touchFocusRow` -> `routeTouchFocus`, which applies
`SettingsUiState.touchFocused` (out-of-range indices keep the old focus) and resets row
sub-focus when the index changed; the list stays where the finger left it. The tap observer
(`settingsRowTap`, built on `observeTap`) does not consume, so the row's own controls still
receive the same tap. `SectionPaneLayout` wires both from `LocalSettingsTouchFocus`. A section
that keeps its own LazyColumn passes `LocalSettingsTouchFocus.current.isTouchMode` to its
scroll call and wraps focusable rows with `settingsRowItem`, `settingsRowItems` or
`SettingsRowTapArea` (`ui/screens/settings/components/SettingsTouchFocus.kt`), passing a
negative focus index for rows that take no focus. A touch control that is meant to scroll the
list, like the section rail, calls `onExitTouchMode` first.

Settings header: every section except `SHADER_STACK` and `FRAME_PICKER` renders
`SettingsHeader` above the content, with the section title and a back arrow
(`settings_shell_header_back_desc`). The arrow's `clickableNoFocus` calls
`SettingsInputHandler.onBack()`, the same path as the gamepad B press, so a tap pops the
settings back stack exactly as B does (modal first, then `navigateBack`, then leaving
settings). A screen-specific back action belongs in that path, never in a second tap handler on
the arrow.

### Focus Check Pattern (sections not yet converted)
```kotlin
fun isFocused(item: SectionItem): Boolean =
    uiState.focusedIndex == sectionLayout.focusIndexOf(item, state)
```

### Input Handler Pattern

`SettingsInputHandler.dispatch` runs every button in a fixed order: `ModalInputRouter.intercept`
first, then the rail, then the edit-mode gate (`valueEditGate`, reading
`SettingsViewModel.valueEdit`), then the section handler, then a per-button fallback when the
section returns UNHANDLED. The gate takes A on a value row (enter or leave edit mode), sends
LEFT/RIGHT to the section handler only in edit mode, sends them to rail movement outside it,
and ends edit mode on every other button. A section handler owns LEFT/RIGHT adjust and
section-specific buttons, and needs no edit-mode code of its own. It does not own A or Back:
- A falls through to `viewModel.handleConfirm()`, which is `routeConfirm` in
  `SettingsConfirmRouter`. For a section list that calls the focused row's own `confirm`. In an
  unconverted section, wire a confirmable row there, never in the section handler.
- Back never reaches a section handler. `SettingsInputHandler.onBack` asks
  `ModalInputRouter` and then calls `viewModel.navigateBack()` (see Settings Back Stack below).

A section list needs no handler of its own: `SectionListInput` sends LEFT/RIGHT to the focused
row and jumps between groups.

Section handler in an unconverted section, LEFT/RIGHT only (shape of `LightSectionsInput`):
```kotlin
override fun onLeft(): InputResult = handleLeftRight(-1)

override fun onRight(): InputResult = handleLeftRight(1)

private fun handleLeftRight(direction: Int): InputResult {
    val state = viewModel.uiState.value
    return when (sectionItemAtFocusIndex(state.focusedIndex, state)) {
        SectionItem.Slider1 -> {
            viewModel.adjustSlider1(direction * SettingsInputHandler.SLIDER_STEP)
            InputResult.HANDLED
        }
        SectionItem.Enum1 -> {
            viewModel.cycleEnum1(direction)
            InputResult.HANDLED
        }
        else -> InputResult.UNHANDLED
    }
}
```

Confirm, in `routeConfirm`:
```kotlin
SettingsSection.LIBRARY_VIEW -> librarySettings.confirm(vm, state)
SettingsSection.JELLYFIN -> routeJellyfinConfirm(vm, state)
```
The first is a section list, the second a section not yet converted.

---

## Footer Hints (V2: the control is the guide)

The inline affordance carries the interaction; the bar is not a crutch. It exists to surface
what is NOT obvious from the focused control.

### What earns a hint (V2)
- Screen-global verbs (filter, search, compose), shoulder paging (LB/RB), genuinely
  non-obvious bound buttons (X/Y, triggers).
- A / B / d-pad / Back are LOW priority: alone they never justify a bar. If they are the only
  candidates, show no bar (it collapses by sliding below the edge, never blanks).
- One app-root bottom bar (singleton). A modal draws the `footerHints` it is given inside its
  own panel through `HintCluster`, with A, B and d-pad hints left out.

### Space-Constrained Filtering (Auto-Hide Order, V2)
Shed the OBVIOUS guides first; never drop a non-obvious hint to keep an obvious one:
1. D-pad hints (first to hide)
2. A/B standard hints (then Start/Select, then bumpers/triggers)
3. Non-obvious hints (X/Y) - last to hide

**Shipped:** the private `InputButton.hidePriority()` in `FooterHint.kt` implements this order (X/Y=4, bumpers/triggers=3,
Start/Select=2, A/B=1, d-pad=0; higher survives longer).

### Hint Labels Are Resources, Never Button Letters

A hint's label is the action ("Select", "Back", "Filter"), and it resolves from a string
resource, never a literal. `FooterHintItem.action` and the `FooterBar` pairs take a `String`,
so resolve it with `stringResource` at the call site. The button is rendered as an `InputGlyph` from the hint's `InputButton`. Never write the
letter into the label text: A/B are user-swappable, so a baked-in letter describes the
wrong button the moment someone swaps them, and it hardcodes an English glyph into every
translation. Identical hint text on two screens gets two keys.

### Face Button Naming Convention

Use **intended button names** (A/B/X/Y), not positions:
- **A** = Primary action (confirm, select, toggle, activate, enter edit mode) - never changes a value by itself
- **B** = Back/cancel action
- **X** = Secondary action (edit, filter, preview), and Favorite on a game
- **Y** = Tertiary action (delete, clear)

The footer automatically shows the correct icon based on controller type and user swap preferences.

### Width-Based Filtering (filterHintsByWidth)
There is no per-aspect-ratio hint cap. `FooterBar` runs every hint list through
`filterHintsByWidth` (`ui/components/FooterHint.kt`), which is `private` to that file -
you cannot call it, you only get its behavior by rendering a footer bar:
- Estimates each hint's width (icon 22dp, 44dp for composite LB_RB/LT_RT, plus
  ~7dp per label character) against `screenWidthDp` minus padding.
- If everything fits, shows everything.
- Otherwise keeps hints in descending `hidePriority()` order until the width runs out.
- Floor of 2: never shows fewer than the two highest-priority hints, even if they
  overflow the estimate.

### Tappable Hints
All footer hints MUST support tap via `onHintClick` callback.

### Hint Display Order (in footer)
- Left side: D-pad, Bumpers (LB/RB)
- Right side: Shoulders (LT/RT), Start/Select, Face buttons

### Standard Hints by Item Type

| Item Type | Hints |
|-----------|-------|
| Toggle | A="Toggle", B="Back" |
| Enum (list) | A="Options" (opens picker), B="Back" |
| Sliding pill, Stepper, Track Slider, Counter | none: A enters edit mode, and Left/Right on a control that shows its own axis never get a hint (`ui-overhaul/input.md`, "What never gets a hint") |
| Action | A="Select", B="Back" |
| Navigation | A="Open", B="Back" |

A never changes a value by itself. "A=Cycle" is always wrong, and so is a DPAD_HORIZONTAL
"Adjust" hint on a value row, because Left/Right adjust only in edit mode.

### Section-Specific Hints
`SettingsFooter` in `ui/screens/settings/SettingsScreen.kt` resolves every label up front and
adds hints per section. List order does not decide what survives a narrow screen;
`hidePriority()` does.
```kotlin
val previewShapeHint = stringResource(R.string.settings_shell_footer_preview_shape)
val previewGameHint = stringResource(R.string.settings_shell_footer_preview_game)

val hints = buildList {
    if (uiState.currentSection == SettingsSection.BOX_ART) {
        add(InputButton.LB_RB to previewShapeHint)
        add(InputButton.LT_RT to previewGameHint)
    }
}
```

---

## Modal Patterns

### Modal Types

| Component | Purpose |
|-----------|---------|
| `Overlay` (`ui/primitives/Overlay.kt`) | The one overlay container. `OverlayTier.List` is a centred modal, `Rich` a drawer on the end edge (full screen when it wants more than 40 percent of the width), `Takeover` full screen. Marks modal presence, captures no input |
| `OverlayPanel` (same file) | The overlay surface alone (dark glass, container radius), for a card or a popup that animates itself |
| `OverlayBackdrop` (same file) | The dim and tap-outside layer alone, for a popup that animates itself |
| `Modal` (`ui/components/Modal.kt`) | The one modal chrome on `Overlay`: title, subtitle, content, action row, `footerHints`. `centered = true` centres the content and draws A and B hints as buttons |
| `ArgosyConfirmModalHost` (`ui/primitives/ConfirmModal.kt`) | Confirm modal host on `Modal`; pushes onto the modal input stack in the composition that opens it |

Every figure is in `components.overlay` in `tokens.json`. The panel is glass on every Material
setting: `color.domain.overlayPanel` at `panelFillAlpha` over the blurred backdrop. It falls back
to `panelUnblurredFillAlpha` where the device cannot blur or no backdrop is recorded, and paints
opaque when it opens over another modal. The dim (`dimAlpha`) is drawn beside the panel and not
under it. Row, focus, header and chrome fills still come from `Modifier.surfaceMaterial(role, shape)`
or `materialColor(role)`; never write `background(colorScheme.surface)` for a new surface.

### Current Input-Routing Infrastructure (settings)

- `ArgosyConfirmModalHost` is the standard way to show a confirm modal WITH input
  capture handled for you.
- `ModalInputRouter` (`ui/screens/settings/ModalInputRouter.kt`) routes gamepad input to
  whichever settings modal is open, before section handlers see it.
- `SettingsConfirmRouter` (`ui/screens/settings/SettingsConfirmRouter.kt`) routes
  `onConfirm` per section via file-level `routeConfirm(vm)`. A section list gets one line there.
  The per-section `route*Confirm` functions serve sections not yet converted -- trace them
  before wiring a new confirmable row in one.
- `SectionListInput` (`ui/screens/settings/sections/input/SectionListInput.kt`) is the handler
  for every section list.
- `SettingsGeneralRouter` (`ui/screens/settings/SettingsGeneralRouter.kt`) owns the section
  back stack (`routePushSection`, `routePopSection`, `routeStartAtSection`) and the LEFT/RIGHT
  adjust routes, including the `HapticPattern.BOUNDARY_HIT` fired when a value is already
  clamped.
- `LightSectionsInput` (`ui/screens/settings/sections/input/LightSectionsInput.kt`) is the
  shared handler `SettingsInputHandler` installs for every section in its `lightHandler`
  loop. It serves sections not yet converted; a new section goes in a `SectionListInput` loop.
- `Overlay` and `Modal` are visuals only; pair them with one of the capture mechanisms from the
  code-quality skill (modal input capture rules).

### Modal State Pattern
```kotlin
data class SectionState(
    val showMyModal: Boolean = false,
    val myModalFocusIndex: Int = 0,
    val myModalButtonIndex: Int = 0,
    val myModalInfo: ModalInfo? = null
)
```
`myModalButtonIndex` exists only for modals with a row of buttons.

### Modal Input Handling

Section handlers never check modal flags. A settings modal gets one `intercept*` function in
`ModalInputRouter`, called from `intercept` before any section handler sees the button:
```kotlin
private fun interceptMyModal(state: SettingsUiState, method: InputMethod): InputResult? {
    if (!state.mySection.showMyModal) return null
    return when (method) {
        InputMethod.UP -> { viewModel.moveMyModalFocus(-1); InputResult.HANDLED }
        InputMethod.DOWN -> { viewModel.moveMyModalFocus(1); InputResult.HANDLED }
        InputMethod.CONFIRM -> { viewModel.confirmMyModalSelection(); InputResult.HANDLED }
        InputMethod.BACK -> { viewModel.dismissMyModal(); InputResult.HANDLED }
        else -> InputResult.HANDLED
    }
}
```
- Return null when the modal is closed, so the next check runs.
- `else -> InputResult.HANDLED` swallows every other button, so nothing leaks to the section
  behind the modal.
- A modal that opens above another one wins. Either list its check first in `intercept`, or
  make the lower modal return null while the upper one is open (`interceptDriverPicker`
  yields to an active download this way).
- `intercept` returns null outright for the controller-order, input-mapping, hotkeys and
  grip-controller modals, which capture input themselves. See the code-quality skill's modal
  input capture rules before adding another self-capturing modal.

### Modal Focus Management
- Modal focus is independent from main menu focus
- Reset modal focus to 0 when opening, except a chooser with a current choice: it opens on that
  choice (`initialChoiceIndex` in `ui/components/ChooserCursor.kt`)
- Focus is the only fill. A current choice shows a trailing check and an accent label, never a
  fill; a current page or route in a navigation list shows an accent label and no stripe
  (`argosyFocusIndicators` draws nothing for an item that does not hold focus)
- Preserve main menu focus while modal is open
- Modal content must scroll when it can overflow. `Modal` caps its height at 85% of the
  screen and gives its content column `weight(1f, fill = false)`, so put a list in a
  `LazyColumn` with `Modifier.weight(1f, fill = false)` (see `GameNativeFoldersModal`). The
  title and inline footer hints then stay on screen while the list scrolls.

### Nested Modals
```kotlin
if (showOuterModal) {
    Modal(title = stringResource(R.string.my_outer_title), onDismiss = { dismissOuter() }) {
        OuterContent()
    }
}
if (showNestedModal) {
    Modal(title = stringResource(R.string.my_nested_title), onDismiss = { dismissNested() }) {
        NestedContent()
    }
}
```
The second `Modal` detects the one beneath it, paints opaque and uses the lighter dim.

### Modal Input Summary

| Input | Action |
|-------|--------|
| UP/DOWN | Navigate options |
| A/Tap | Confirm the selection, toggle, or open; on a value row, enter or leave edit mode |
| B/Back | Leave edit mode, otherwise dismiss modal |
| LEFT/RIGHT | Adjust a value row in edit mode, or move between buttons |

Edit mode holds inside settings modals and panels too (the per-game settings modal, the games
view settings panel). Modals whose whole purpose is one value, such as the rating picker or
the grip settings modal, keep Left/Right adjust without edit mode.

---

## Section Navigation (LB/RB)

In a section list each `SettingsGroup` is one section and `SectionListInput` does the jumps.
The next two blocks are for sections not yet converted.

### Section Definition
```kotlin
private sealed class SectionItem(
    val key: String,
    val section: String,
    val visibleWhen: (State) -> Boolean = { true }
) {
    data object Item1 : SectionItem("item1", "general")
    data object Item2 : SectionItem("item2", "advanced")
}
```

### Building Sections
```kotlin
private val layout = SettingsLayout<SectionItem, State>(
    allItems = SectionItem.ALL,
    isFocusable = { true },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section }
)

val sections: List<ListSection> = layout.buildSections(state)
```

### ListSection Structure
```kotlin
data class ListSection(
    val name: String? = null,
    val listStartIndex: Int,
    val listEndIndex: Int,
    val focusStartIndex: Int,
    val focusEndIndex: Int
)
```

`name` is populated by `SettingsLayout.buildSections` from `sectionTitle(sectionName)`; a null
name means the section renders no nav entry in the split-pane layout.

### Section Jump Implementation

The idiom is to hand the section list to the ViewModel and let it move focus. Do not
hand-roll the search. `onPrevSection` is LB and `onNextSection` is RB:
```kotlin
override fun onPrevSection(): InputResult {
    if (viewModel.jumpToPrevSection(mySections())) {
        return InputResult.HANDLED
    }
    return InputResult.UNHANDLED
}

override fun onNextSection(): InputResult {
    if (viewModel.jumpToNextSection(mySections())) {
        return InputResult.HANDLED
    }
    return InputResult.UNHANDLED
}
```

`SectionListInput` does this for every section list. `StorageSectionInput` in
`ui/screens/settings/sections/input/` does it for a section not yet converted.
`EmulatorsSectionInput` still hand-rolls the scan
because it builds its layout info from live platform state; it is the exception, not the
model to copy.

### Context-Specific Section Actions
LB/RB may be repurposed per screen:
```kotlin
override fun onNextSection(): InputResult {
    when (state.currentSection) {
        SettingsSection.BOX_ART -> {
            viewModel.cycleBoxArtShape(1)
            return InputResult.HANDLED
        }
        else -> return InputResult.UNHANDLED
    }
}
```

### Section Scroll
```kotlin
SectionFocusedScroll(
    listState = listState,
    focusedIndex = state.focusedIndex,
    focusToListIndex = { layout.focusToListIndex(it, state) },
    sections = layout.buildSections(state)
)
```

### Top-Level Rows (there is no LB/RB fallback)

LB/RB is per-section only. When a section handler's `onPrevSection`/`onNextSection` returns
UNHANDLED, `SettingsInputHandler` swallows it - its fallbacks return a bare
`InputResult.HANDLED` and nothing jumps. There is no `TOP_LEVEL_SECTIONS` constant; the
companion object holds only `SLIDER_STEP`, `FONT_SCALE_STEP` and `HUE_STEP`.

The top level is a list of rows, `MainSettingsItem.ALL` in
`ui/screens/settings/sections/MainSettingsSection.kt`, grouped under `Header` rows. Read the
grouping there; the list changes as connections and tools are added.

There is no `EMULATORS` section; emulator config lives under `PLATFORMS` (which binds to
`EmulatorsSectionInput`) and `BUILTIN_EMULATOR`.

### Settings Back Stack

Settings navigation is a stack. `SettingsUiState.backStack` is a `List<SettingsNavEntry>`,
oldest first. Each entry is a `section` plus the `focusedIndex` it was left on, and the list
excludes `currentSection`.

Entering a screen, all in `SettingsGeneralRouter`:
- `routePushSection(vm, section, entryFocus = 0)` pushes the section on screen with its
  focus, then opens `section` at `entryFocus`. Every route into a sub-screen goes through it.
- `routeNavigateToSection(vm, section)` is a push plus `routeApplySectionEntry`, the per-section
  load work (`vm.navigateToSection` calls it; `routeConfirm` uses it for the top-level rows).
- The `routeNavigateTo*` helpers wrap a push with their own load work.
- `routeStartAtSection(vm, section)` clears the stack for deep links that land mid-tree, so
  Back from there leaves settings.

LAW: a destination never declares its own parent. The parent is whatever was on screen at push
time.
- Why: a hardcoded parent is wrong the moment a second route into the screen exists.
- Boundary: a back target written into a section, a router branch, or `SettingsSection` itself
  is a violation.

Leaving a screen: `SettingsInputHandler.onBack` asks `ModalInputRouter`, then calls
`viewModel.navigateBack()`, which is `routeNavigateBack`. That dismisses the top overlay first
(`routeDismissTopOverlay`), otherwise calls `routePopSection`. The pop:
1. Runs `routeApplySectionExit` for the section being left (exit work runs on pops only).
2. Restores the parent's remembered `focusedIndex`.
3. Clamps focus to the parent's max focus index.
4. Returns false on an empty stack, and the caller leaves settings.

Parent focus is a position by default. When a parent list can reorder or lose rows while a
child is open, `routeReresolveParentFocus` re-resolves focus by identity instead
(`PLATFORM_DETAIL` back to `PLATFORMS`, `STORAGE_PLATFORM_GAMES` back to `STORAGE_GAMES`). A
new child of a parent like that adds a case there.

---

## Clickable Modifiers

**See `code-quality` skill for full details.**

All interactive elements MUST use `clickableNoFocus` from `ui/util/Modifiers.kt`:

```kotlin
import com.nendo.argosy.ui.util.clickableNoFocus

Modifier.clickableNoFocus { onItemClick() }
Modifier.clickableNoFocus(enabled = isEnabled) { onItemClick() }
Modifier.clickableNoFocus(onClick = { onItemClick() }, onLongClick = { onItemLongClick() })
Modifier.doubleTapNoFocus { onItemDoubleTap() }
```

**NEVER use plain `Modifier.clickable()` or `Modifier.combinedClickable()`** - both enable
Compose TV focus, which conflicts with our InputHandler-based focus system. Long press goes
through the `clickableNoFocus(onClick, onLongClick)` overload and double tap through
`doubleTapNoFocus`.

Touch alone is never enough. Every element with a `clickableNoFocus` also has a gamepad path
through its screen's InputHandler and a ViewModel-owned focus index. In a settings section list
the row supplies both; in a section not yet converted the A press is wired in
`SettingsConfirmRouter`.

---

## Files to Reference

| File | Purpose |
|------|---------|
| `ui/components/PreferenceItem.kt` | Preference components (Cycle/Slider/Switch/TrackSlider...) |
| `ui/components/ExpandablePreference.kt` | ExpandablePreference |
| `ui/components/EnumPickerModal.kt` | Full-list picker opened by CyclePreference on A |
| `ui/components/FooterHint.kt` | Footer hint system (InputButton, FooterBar, filterHintsByWidth) |
| `ui/components/Modal.kt` | Modal (the one modal chrome) |
| `ui/components/SectionScroll.kt` | FocusedScroll, SectionFocusedScroll |
| `ui/primitives/Controls.kt` | EnumValueControl, StepperControl (V2 inline affordances) |
| `ui/primitives/ConfirmModal.kt` | ArgosyConfirmModalHost |
| `ui/primitives/Overlay.kt` | Overlay, OverlayPanel, OverlayBackdrop (visuals only) |
| `ui/primitives/Focus.kt` | FocusIndicators presets, argosyFocusIndicators |
| `ui/screens/settings/menu/SettingsRows.kt` | Row types of a section list |
| `ui/screens/settings/menu/SettingsSectionList.kt` | SettingsGroup, SettingsSectionList |
| `ui/screens/settings/components/SettingsSectionPane.kt` | Draws a section list |
| `ui/screens/settings/sections/input/SectionListInput.kt` | LEFT/RIGHT and group jumps for a section list |
| `ui/screens/settings/sections/LibrarySection.kt` | Section list example with live options and a Custom row |
| `ui/screens/settings/menu/SettingsLayout.kt` | Layout manager |
| `ui/screens/settings/components/SectionPaneLayout.kt` | Section render shell (split-pane / sticky-header list) |
| `ui/screens/settings/SettingsInputHandler.kt` | Per-section handler map, dispatch, fallbacks |
| `ui/screens/settings/sections/input/LightSectionsInput.kt` | Shared handler for plain sections not yet converted |
| `ui/screens/settings/ModalInputRouter.kt` | Modal-first input routing |
| `ui/screens/settings/SettingsConfirmRouter.kt` | Per-section confirm routing |
| `ui/screens/settings/SettingsGeneralRouter.kt` | Section back stack, LEFT/RIGHT adjust, boundary haptics |
| `ui/screens/settings/SettingsModels.kt` | State data classes, SettingsSection enum |
| `ui/screens/settings/sections/*.kt` | Section examples |
| `ui/input/HapticFeedback.kt` | HapticPattern enum |
