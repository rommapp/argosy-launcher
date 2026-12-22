# Settings and the standard rows

Covers the Settings frame (rail, row column, context pane), the standard row set shared
by Settings, the in-game menu and the quick panel, and the quick panel's row rules. The
Storage section has its own file, content-storage.md.

## Scope

- DECIDED: This draft defines the standard settings layout and row set only. One-off
  layouts and modal-private rows are designed during the full build.
- DECIDED: The Settings screens are not redrawn one by one in the design review, and the
  build must still carry every shipped function. The owner's words: "I want to make sure
  whatever agent builds it covers the functionality thoroughly, for example storage". The
  draft defines the frame and the row set. What each section must contain comes from the
  shipped code.
- Carried (code read 2026-12-10, `ui/screens/settings/`): the shipped top level is one
  list of 25 navigation rows under five group headers (Launcher, Gameplay, Library,
  Connections, System) with a Search row above it, and opening one replaces the screen.
  The rail exists only inside a section, only on wide screens, and only when the
  section has two or more named groups (`SectionPaneLayout.kt`). The section enum has
  62 values. Row types in code go past the six proposed below: a segmented row used
  heavily for short choices, a stepper slider, a draggable track slider, a hue bar, a
  row with two inline buttons, a multi-select row and an expandable group. The
  secondary accent row still ships (`ThemeSection.kt`), against the section 4 ruling.

## Frame

- DECIDED: The rail is the top level of Settings and is always present. It lists every
  top-level section under the five group headers, and the focused section's rows show
  beside it. A navigation row opens its sub-screen in the row column under a breadcrumb,
  and the rail stays. The shipped opening list, where each section replaces the screen,
  is dropped and not to be built.
- DECIDED: The section rail is text only at every size. It never collapses to icons. At
  4:3 it stays and narrows. On phones it is a drawer.
- DECIDED (2026-12-22, RG Rotate): A square screen uses the phone rule, the rail or the rows,
  never both. Below `settingsFrame.twoPaneMinAspect` (1.2, between 1:1 and 5:4) the frame is
  one pane.
- DECIDED (2026-12-13): A press on the rail opens its section at once. During a held direction or
  presses closer than `settingsFrame.railSettleMs`, skeleton rows stand in and the section opens
  when the cursor rests or the player enters it. The old section's rows never stay up.
- DECIDED (2026-12-13): Rows that wait for data show `SettingsRowsSkeleton`, not a spinner or a
  loading line. The rest of the page shows straight away.
- DECIDED: The section rail shows no LB/RB guide. See the shoulder and trigger rule in
  section 7. The earlier plan to put the quick panel's paging mark (`PagingHint`,
  `QuickSettingsPanel.kt:271`) across from the rail's title is dropped.
- PROPOSED: Standard layout is the section rail on the left and one column of rows filling
  the width to its right (`containers-settings.md`, Rows), label left and value right. Group headers are sans labels in capitals with
  a rule (section 6).

## Row set

- PROPOSED: Six row types: toggle, enum, slider, navigation, action, info. Enum is a
  sliding pill, or a value with a down chevron that opens a modal. The same rows serve the
  Settings screen, the in-game menu and the quick panel.
- DECIDED: Settings uses the look of the shipped controls, drawn from
  `ui/primitives/Controls.kt` and `ui/components/PreferenceItem.kt`. Rows are filled at
  rest. The shipped subtitles sit under the labels. The switch is boxy with a narrow knob.
  The stepper is the plain "- value +". The segmented pill's selected segment is dark at
  rest and solid accent while its row has focus. Input follows section 7, not the shipped
  behaviour. Confirm flips a switch. Left from any row outside edit mode, a switch or a
  value row alike, returns to the rail; Confirm on a value row enters edit mode, in which
  Left and Right change the value (DECIDED, owner, 2026-12-22, `input.md`). An enum
  is a sliding pill when its options fit the 40-character budget and a value with a down
  chevron that opens a list when they do not. The shipped triangle form of the cycling
  enum is dropped and not to be built, and Left and Right do not set a switch. This
  follows the section 11 ruling that the control language is preserved and refined.
- DECIDED (2026-12-12): "not everything needs a description line". A row gets one only when it
  says something the title and value do not. State, limits, consequences and the reason a row
  is locked still earn one.
- PROPOSED (2026-12-12): Settings shows its section list or its rows, one at a time, on a screen
  under 560 units wide (`settingsFrame.twoPaneMinWidthDp`), the same as it does in portrait.
- Rejected: bare rows with no resting fill, subtitles moved into the context pane, a round
  switch, a light selected segment, thin chevrons for the cycle arrows, and action rows
  without their trailing label.
- DECIDED: A row's resting fill is very soft, about 2 percent white, where a row is only
  just distinct from the page. The owner's words: "you can make the at-rest fill MUCH
  softer... like 5% even". A fill of 5.5 percent white was judged too strong. The exact
  value is to be judged on a device.
- DECIDED: In any host, a pill wider than half the row drops under its label and spans
  the row. Every other row keeps its shape.
- DECIDED (2026-12-12): A pill's segments are equal while every label fits an equal
  share. When one would clip, each segment takes its label's width plus an equal share
  of the spare room (`segmentWidthsFor` in `Controls.kt`). Translucent in the Material
  pill at Large on Thor was the case that clipped.
- DECIDED (2026-12-12): An enum whose options are names the player types (performance
  profiles) is always the value-and-chevron form. Its labels have no length bound, so no
  segment sizing keeps a long name whole (`formOverride` on `CyclePreference`).
- DECIDED: The slider with its own on/off keeps today's behaviour
  (`QuickSwitchedSliderRow`). A leading chip is the switch, tinted while on. The value
  reads "Off" while off, and the track shortens and dims.
- DECIDED: Rows keep their leading contextual icons in every host. The settings boards
  leave them out and the quick panel board shows grey placeholders because the drafts
  cover layout, not content. The icons themselves wait on the icon set.

## Quick panel

- PROPOSED: In the quick panel a slider follows the wide-pill rule. Its track drops under
  the label and spans the row, and the value stays on the label line.
- DECIDED: The quick panel's page rail shows no LB/RB guide.
- DECIDED (owner, 2026-12-22): Only L1 and R1 move between the quick panel's pages. Right
  from the rows no longer moves focus into the rail, from any row. Value rows use the
  edit mode in `input.md`: A enters it, Left and Right then change the value, and B, A,
  Up and Down leave it. Superseded: "Right from the rows moves focus into the rail" and
  "Right moves to the rail only when the control is already at its last value"
  (`conflicts.md`).

- DECIDED (2026-12-15): The quick panel's overlay readouts are a chip grid (option 1 of
  https://claude.ai/artifact/FQr549xHEnVxjBRDZT3Th7), not a list of switches. Each chip shows
  its readout's icon and live value, and Confirm lights or dims it. The owner's addition: each
  group caption carries a label on its right that names the focused chip, "like that, where
  battery % changes based on what the cursor is highlighting".
- DECIDED (2026-12-15): The quick panel shows no picture or map of the screen. The owner's
  words: "in the quick menu, we'd be better off just showing a dummy screen or something, but
  even then, it feels heavy." A screen map is acceptable on the Settings screens.
- DECIDED (2026-12-15): Settings > Interface and Settings > Built-in Emulator edit the overlay
  on a screen map with a preview pane (concept B of
  https://claude.ai/artifact/WbJvvbnmGR19GY4SNynHbs). The quick panel keeps the chip grid.
- PROPOSED (2026-12-15): The built-in emulator's in-game settings screen follows the quick
  panel, not Settings, because it is drawn over the running game like the quick panel.
- DECIDED (2026-12-15): While the group being placed sits on the sheet's side of the screen,
  the quick panel moves to the opposite edge so the live overlay stays visible. The page rail
  flips with it to the outer screen edge: "the menu pages should flip sides when we move the
  overlay menu".
- DECIDED (2026-12-15): The live overlay never draws over a menu: "either the menu moves out
  of the way or the overlay tucks behind". In the in-game settings screen the menu moves to
  the far edge while the focused group, or every shown group when focus is on another row,
  stands on the menu's side. A group the menu cannot avoid draws beneath the menu panel and is
  clipped to the area outside it.
- DECIDED (2026-12-15): An "Applies to: All games / This game" switch at the top of the
  overlay page replaces the Make per-game layout row. In This game the first change makes the
  copy. Save changes and Clear per-game layout show only in This game, and Clear asks to
  confirm.
- DECIDED (2026-12-15): Applies to, Detail and Style use the standard enum pill, and Drag to
  move the standard switch. The owner's words: "I appreciate leaning into our standard
  enum/switch components." New overlay controls reuse the standard rows before drawing a new
  control.
- PROPOSED (2026-12-15): The Performance group defaults to top right so the two groups do not
  stack in one corner on a fresh install.

## Settings Draft

- PROPOSED (mock): the Settings Draft, playable at
  https://claude.ai/artifact/7mJD9CKRmhXmwv2Lih8zVC. The rail lists the 25 top-level
  sections under their five group headers, text only, with Search at its head and the
  shipped count badges. The column shows the focused section's rows under ruled group
  headers. A context pane on the right names the focused row and explains it, and
  previews a visual setting. A navigation row opens its sub-screen in the same column
  under a breadcrumb, and the rail stays. Nine row types are drawn: switch, segmented
  choice, value that opens a list, stepper, hue bar, navigation, action, info and a row
  with two buttons. In the draft Left and Right change a row's value, except on a switch,
  which Confirm flips, and Left from a row with nothing to change, or Back, returns to the
  rail. The 2026-12-22 edit-mode ruling in `input.md` supersedes the draft's value input.
  The shoulders step the rail. The accent hue recolours the whole draft live. Seven
  sections carry their shipped rows (Theme with its Backdrop sub-screen, Interface,
  Navigation, Displays, Saves, Storage, About). The Navigation section includes the new
  "Confirm on a game" choice from section 7.
