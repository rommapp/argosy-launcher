# Owed

Work the build has left behind on purpose, with the cycle that created it. Each line is
removed in the change that settles it. The build is not finished while this file has
entries.

## From the shared components cycle

Actions that lost their only on-screen guide when the footer bar went. Each needs a
control on its screen, built when that screen is rebuilt.

- In-game state manager: save or save over (X), delete (Y).
- Downloads: remove or cancel (X), clear finished (Y), Start all (was RT).
- Settings, Storage platform games and Play Time games: delete (Y). Custom Shaders:
  remove shader (X). Settings rows: reset (Y).
- Save channel modal: Sync (was RB).
- Running apps: close (X), close all (Y).
- Doodle editor and Post editor: discard (B), post or done (Start).
- Cheats: reset (X).
- Review editor: delete (Y).
- Settings rows whose left and right hints carried other actions: Steam folders and
  scan, Accounts switch and remove, Storage category.
- Home empty state: the sync hint is an inline glyph and text. It becomes a button.

Touch.

- A tap on the B hint was the only touch way back on some screens, in-game settings
  included. Each screen needs a touch way back, checked on a device with no back key.

Rows and controls.

- Three former triangle controls draw a stepper as a stopgap for an enum: the Choice
  card in `GridEditorChrome.kt`, the header in `QuickMenuLists.kt` and the platform row
  in `QuickMenuRandomContent.kt`.
- The Music screen's group-by control takes no gamepad focus, so its list form opens by
  touch only.
- `CyclePreference` callers that pass no options still cycle on a tap or Confirm: the
  in-game core options, the gyro sensitivity and speedrun panel width rows (numbers that
  want a stepper), locked or single-choice core rows and the instant download threshold.
- Quick panel: Right never reaches the rail from three rows whose controls wrap and have
  no last value. They are the accent hue slider, the music transport row and the music
  source buttons. Right on a music track row leaves the track list and does not go to
  the rail.
- Quick panel music tab: the Add Tracks row and its view (`screens-music.md`) are not
  built. The tab still shows the Playlists and Soundtracks buttons.

Buttons.

- `StepButton` in `HomeColumnsStrip.kt` is the last private button not on
  `ActionButton`. It waits on the Home rebuild.
- Buttons moved onto `ActionButton` with no gamepad focus of their own, so they pass
  `focused = false`: the back buttons on CollectionDetail, VirtualBrowser,
  VirtualCategory, the music browser, the BGM playlist manager and Manage Pins, the
  search close on VirtualBrowser, the track preview on the music browser, the two
  remove buttons on the BGM playlist manager, the comment send on the feed event, the
  friend request buttons, the frame picker arrows and the touch editor toolbar.
- The confirm modal draws a close, a check and an arrow for every caller, and a centred
  `Modal` draws a check on its A hint and a close on its B hint. A caller whose action
  has its own icon passes `confirmIcon` or `neutralIcon`; most callers have not been
  checked against the icon table.
- Reset to default draws `SettingsBackupRestore` on buttons. The rows that reset
  (Theme fonts, the playlist order option) still draw `RestartAlt`, which means restart.
- The BGM playlist manager's Add row is a hand-built button.
- Select hints that say "Options" or "Quick menu" are still registered on Apps,
  CollectionDetail, VirtualCategory, Music, MusicStats and Social.

Overlays.

- `FullScreenPicker` draws its own scrim and panel. `DriverVersionPickerModal`,
  `PlatformFiltersModal`, `RegionPickerPopup`, `SyncFiltersModal` and the settings
  `VariantPickerModal` moved onto `Overlay` and keep their Material-era rows, titles and
  footer hints inside the glass panel.
- The in-game stack under `libretro/ui/` still uses raw Material `Surface`.
- Overlay glass is built and not checked on a device. `OverlayGlassHost` records the
  host's content (`ArgosyApp`, `PresentationSlotContent`), panels draw a blur of it
  (`panelBlurDp` 33, `panelSaturation` 1.2, fill 0.72), and the content takes the slight
  blur (`dimBlurDp` 2) while an overlay dims it. Every `Overlay` and `OverlayBackdrop`
  opened inside a host draws in the host's layer above the content. Check stacking,
  exit timing under `AnimatedVisibility`, and frame time on a low-end device.
- The glass sample is recorded again when a panel starts sampling and then at most
  `glassMaxBlurHz` times a second while one is open. A sample recorded once and left
  alone drew nothing under panels opened inside a screen. The chrome backdrops
  (`LocalFrostedBackdrop`) still record only when their source redraws.
- An overlay's dim and dim blur read the fade state inside the host's layer. Content
  passed into an overlay from a screen that sits in its own subcomposition (Home, under
  `BoxWithConstraints`) is not yet proven to update there: check that focus moves in
  Home's Options menu.
- Overlays that draw their own `Scrim` and panel (`SaveChannelModal`, `FilePickerModal`,
  `PermissionRequiredModal`, `SyncOverlay`, the Apps context menu and others) get no
  glass: their panels are opaque or near-opaque and the screen behind is dimmed, not
  blurred. Moving each onto `Overlay` gives it the glass.
- Fallbacks: below Android 12 and in an overlay window over a game the panel is the
  near-opaque fill (`panelUnblurredFillAlpha`). Over another modal, and when the player
  picks the Solid material, it is opaque. Auto resolving to solid keeps the glass; that
  reading of "Solid wins" is PROPOSED. A `CanvasPopup` window (the enum, multi-select and
  direction pickers) samples its host's glass across windows; check it on a device.
- A video drawn in a `SurfaceView` behind an overlay is missing from the glass sample.
- No overlay uses the Takeover tier yet.

Cleanup.

- String resources for removed hints are still in every locale. Only the three unused
  `ui_direction_ring_` keys are gone. About 750 keys named `footer` or `hint`, and the
  shoulder and trigger action keys, have not been checked for references.
- `code-quality`, `menu-patterns`, `design-tokens` and
  `design-handoff/CONTROL-FOUNDATIONS.md` still teach removed names.

## From the Settings frame cycle

The rail frame (`ui/screens/settings/frame/`) now hosts every section. What it left behind.

- Title case reached the section names, the rail groups and the screen titles only. The
  row titles, group headers and button labels in `strings_settings.xml` (about 2,400
  strings) are still sentence case.
- Box Art's square shape still uses the centre crop. The title-lettering crop needs a new
  analyzer mode (`containers-settings.md`, Cover crop), and how a title is found and what a
  cover with no title does are both unscoped.
- On a phone in portrait the rail is not a drawer. The screen shows the rail or the rows,
  whichever holds focus.
- Custom Shaders and the frame picker draw full screen with no rail and no title.
- Storage, Play Time, the Screen Layout map and Manage Cores take the whole width beside
  the rail. Their layouts are as shipped and were not fitted to the row column.
- The Network and Bluetooth rows keep their own focus state, so a row still draws as
  focused while the rail holds focus. The shoulders stay with that section's lists and do
  not step the rail from its rows.
- Left leaves a slider only when its handler answers the first value with the boundary
  sound. A handler that returns plain handled at the bound keeps focus on the row.
- The platform switcher beside the breadcrumb (Built-in A/V, Controls, Saves and Core
  Options) takes no gamepad focus. The shoulders and touch are its only paths.
- Group jumps on the shoulders are gone from top-level sections, where the shoulders step
  the rail. Sub-sections keep them, and `SectionPaneLayout` still takes an `onSectionTap`
  it never calls.
- The opening list's subtitles are no longer drawn. Their `settings_main_*_subtitle*` keys
  and the two update-badge plurals are unused in every locale.
- A Settings screen opened by a deep link below the top level shows the rail's last
  section as current.
- The view model's `cycle*` functions for the rows Confirm used to step (background blur,
  saturation and opacity, the five backdrop sliders, font scale, UI sound and music
  volume, vibration strength, dim level, surface tint, max downloads) have no caller left
  in the confirm router and were not checked for other callers.
- `menu-patterns` still teaches the split pane, the settings header and the opening list.

## From the Options menu cycle

One game Options menu (`ui/gameoptions/`) now serves Home, the Library, the L3 menu and
Game Details. What it left behind.

- Home Settings, the last Options row on Home, is not built. Nothing opens a layout's
  choices over the live screen yet. Edit Home sits in that place on the custom grid.
- The L3 menu's Options has no Add to Collection row. Its view model has no collection
  modal to open.
- The pickers Game Details opens from Options keep their shipped look.
- Row labels reuse the `library_quickmenu_`, `home_quick_actions_` and
  `gamedetail_more_options_` keys, which keeps their translations. The `home_quick_actions_`
  keys the menu no longer reads, `home_quick_actions_heading` and
  `library_quickmenu_title` are unused in every locale. The eight `game_options_` keys and
  the five labels moved to title case have no translations.
- `Move to Display` draws the monitor icon and the two screen-start rows draw the TV icon.
  Refresh Data and Resync Platform no longer share one icon. The set is still Google
  Material, not Material Design Icons.
- `ui/components/GameActionsMenu.kt` has no caller and is to be deleted.

## From the Game Details cycle

Game Details is the section rail with one section at full size
(`ui/screens/gamedetail/layout/`). What it left behind.

- RomM notes are not built. Nothing reads or writes `rom_notes`, so the Documents
  section has no Notes group, no New Note row and no note editor.
- Achievement rows show a comments mark with no count, and there is no share of players
  and no "Rarest unlocked" strip. `AchievementUi` carries none of the three.
- A secret achievement has no row form. No source marks one yet.
- The play block has no weekly bars. Game Details holds no per-week play history.
- The game's logo does not replace the text title.
- The cover is a flat image at the Control radius. It does not read the Box Art radius,
  and the shipped tilting box on the hero is gone from this screen.
- The back arrow at the top left is touch only. Back on a gamepad or remote is the
  Back button.
- The right stick scrolls Overview only. The other sections follow focus.
- The X shortcut still opens Start Options, or switches Visible to Friends when the game
  has no start options, and keeps its corner hint. Both actions are also Options rows.
- The screenshot viewer, the document reader, the review editor, the achievement
  comments pane, the loading skeleton and every picker opened from Options keep their
  shipped look. The comments pane still takes input as a modal while it is open.
- The save state line draws the shared `SaveStatusRow`, which is still on Material type.
- The showcase on the presentation screen is unchanged. On the control screen Overview
  drops the cover, title, facts, play block and last frame and keeps the name on one line.
- `ChoiceChip` is new in `ui/primitives/`. The Library filter and other pick-one chips
  have not been moved onto it.
- Unused in every locale after the rebuild: the `gamedetail_footer_` keys other than
  `new_game`, `play_syncing` and the four `shortcut_` keys, the `gamedetail_section_`
  headings, the `gamedetail_chip_` labels other than `main_story_label`,
  `rating_value` and `community_rating_value`, the `gamedetail_achievement_list_`
  heading, tier, subtitle and footer keys, `gamedetail_menu_details`,
  `gamedetail_menu_description`, `gamedetail_menu_close_game`,
  `gamedetail_menu_move_to_display`, the two `gamedetail_menu_privacy_` keys, the
  favorite and options description keys and the `gamedetail_action_buttons_` keys.
- The fifteen keys added for the rebuild were translated by the build agent and want a
  native check.
- These files are empty and are to be deleted: `GameDetailMenu.kt`,
  `GameDetailSections.kt`, `CollapsingHeader.kt`, `MetadataChips.kt`,
  `ReviewSummarySection.kt`, `DocumentsSection.kt`, `AchievementListOverlay.kt` and
  `ReviewListOverlay.kt` under `ui/screens/gamedetail/components/`, and the test
  `GameDetailMenuLayoutTest.kt`.
- `siblingGameIds`, `currentGameIndex` and the game navigation context are still loaded
  for the Prev and Next game step that the rail replaced.

## From the Library cycle

The games view (`ui/gamesview/`) now serves the Library, and its body serves the collection
and category screens. What it left behind.

Games view.

- Home's Games grid is not on it yet. The view has no horizontal scroll and no count
  choice, which only Home offers.
- The details pane has no weekly play bars. No per-week play data reaches the screen.
- The jump list shows only the groups that hold games, not every key of the sort.
- Pane and list marks (rating star, trophy, heart) take the secondary text colour. The
  drafts draw them gold and red.
- The pane title uses the Hero step with the 85 percent fallback. The draft's size sits
  between two steps of the scale.
- The shipped list row's friend avatars and completion bar are not on the new list row.
  Completion is in the pane.

Library.

- Density in Library Settings writes the grid density every grid in the app shares. The
  Library needs its own copy before Home's Games grid takes one.
- The Library no longer draws the compact list. The List Style row in Settings sets
  nothing there and goes when Settings is rebuilt.
- The landing cell draws a ring and a tint for focus, and the bundled platform icons are
  unchanged.
- `LetterJumpOverlay` is no longer drawn by the Library. Collection detail, the category
  screen and Music still draw it.
- The Library content is no longer blurred or dimmed behind the Add to Collection, disc,
  variant and memory card pickers beyond what each overlay draws itself.

Collections.

- The covers of the open shelf are not focus stops. A shelf carries cover paths with no
  game ids, so a cover has no game to act on.
- Long sections have no jump list.
- Collection detail and the category screen keep their shipped headers, hints and
  options modal. They draw the games view body with no details pane, their jump list
  takes touch only, and nothing there opens the view settings.
- The Collections screen lost pull to refresh. Refresh is the X hint.
- `VirtualBrowserScreen` is reached only when a restored category route rebuilds the
  back stack. Nothing on screen opens it.

Cleanup.

- Every key in `strings_gamesview.xml` holds its English text in all eight locales.
- `LibraryGameList.kt`, `components/LibraryGameGrid.kt`, `components/LibraryPlatformGrid.kt`
  and the test `LibrarySectionRailTest.kt` are empty and are to be deleted.
- Unused in every locale after the rebuild: the `library_header_` stepper and filter label
  keys, `library_landing_title`, `library_filter_title`, `library_filter_active_summary`,
  the `library_filter_hint_` keys but `reset`, the `library_footer_hint_` keys but
  `filter`, `library_empty_filtered_hint`, `collections_section_mine`,
  `collections_section_browse_by`, `collections_category_count`, the
  `collections_screen_hint_` keys but `refresh`, `refreshing`, `pin` and `unpin`, and the
  three `collections_browse_` labels once `VirtualBrowserScreen` goes.

## From the foundation cycle

- 25 hard-coded font sizes, 12 below the floor of 12: `SpeedrunPanel.kt`,
  `NetplayOverlays.kt`, `TouchLayoutEditor.kt` and others.
- 18 text styles with no family stay on the system font, 11 of them text fields.
- 82 literal `RoundedCornerShape` radii, mostly Doodle and Social.
- About 230 hand-set text alphas.
- `DisplayBadgeOverlay` does not receive the root scale.
- Box Art effect thickness is in raw pixels and does not follow the scale.
- Storage charts drew two segments in the two accents. They need distinct chart colours.
- The "Accent gradient" glow mode draws one colour and is still offered in Settings.
- The physical minimum for touch targets is not built.
