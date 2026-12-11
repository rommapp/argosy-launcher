# Owed

Work the build has left behind on purpose, with the cycle that created it. Each line is
removed in the change that settles it. The build is not finished while this file has
entries.

## Built without their boards

The canvas boards reached the skill's `boards/` folder only on 2026-12-11, after these
screens were built from rule text alone. The owner rejected the Save Sync overview built
that way. Each screen below must be compared against its boards and corrected.

- Storage: `StorageMusic*` (the view is not built). The overview, Games Storage, platform
  games and Caches & System were compared and corrected.
- In-game menu and settings: `InGameMenuWide`, `InGameSettingsWide`.

## Phase 2, held by the owner

Owner on Thor, 2026-12-11, of the dual-screen Home (showcase and grid): "I still just
feel like this screen lock polish", then "We'll keep it for now and consider a phase 2
next week." Not to be built until the owner opens phase 2. What was seen:

- Showcase: title and facts sit on the raw backdrop with no fade behind them; the text
  block floats mid-screen; the backdrop is at full brightness. Proposed and not ruled:
  Carousel Home's treatment (bottom fade, cover bottom-left, text beside it).
- Showcase on the narrow screen: facts sit under the cover, apart from the title.
- Grid screen: covers cut hard at top and bottom with no edge fade; platform tabs are
  large accent blocks; the dock has no frame.
- "Hold to Swap Screens" names no button.

## Seen on a device (Nova, 4:3, 2026-12-11)

Faults seen in screenshots of the built screens. Each is confirmed on the device, not
inferred.

- Nova, 2026-12-11, save zone, not changed: Save Sync listed Tony Hawk's Pro Skater 2 as
  not uploaded. Its save_sync rows are the rom-named channel (SYNCED) and a literal
  "autosave" channel created 2026-12-07 at PENDING_UPLOAD, never synced, no error, with
  pending_sync_queue empty. A new local channel row starts at PENDING_UPLOAD
  (SaveCacheManager.kt:1599, SaveSyncEntityManager.kt:142) and nothing queued this one. For
  a built-in core the "autosave" coordinate and the rom-named channel may be the same
  RomM channel, which would make the row a stale duplicate. Needs the owner's go-ahead and
  live proof (GET /api/saves) before any change. The screen's wording now says "Not
  uploaded yet" instead of promising an upload.
- Friends peek Now card: the cover comes from the friend's presence cover_thumb and is
  often missing (Pokémon UNITE, Vampire Survivors). A fallback to the viewer's library
  cover by IGDB id is not built.

- Odin 3, 2026-12-11: the drawer opened with Select about seven seconds after a cold
  launch draws but does not take input. Down and Back drive Home behind it; Select
  closes it. Opened again once the app has settled, it takes input. Cause not found.

- Save Sync overview: save channel names draw in orange while the app's accent on the
  device is teal. Find which colour they read and whether it is a rule or a stray token.
- Downloads was only seen empty. No row, state or button on it has been seen on a device.
- Storage, Play Time, the recap, the saves drawer, the conflict prompts and the ported
  in-game views were built and tested by unit test only. None has been opened on a device.
- Settings: row labels are sentence case ("Reduced motion", "Screen orientation").
- Nothing has been checked on Thor's two screens beyond launch, at 16:9 single-screen,
  on TV, or in the light theme.

Fixed in code and not yet seen on the device again.

- Home Games layout: the header and the top title stop short of the status pill's
  measured width. The title is centred in what is left, not on the screen.
- Jump list: a word column is as wide as its widest label, up to
  `jumpListWordMaxWidthDp` (96).
- Custom grid rows: a gap narrower than its count or position line shows covers only.
- Carousel: the cover floor rises above an auto-hiding nav bar by `coverNavBarClearDp`
  (8). It rises the first time the bar is measured and stays there.
- Carousel and Games art: drawn at their own blur, `home_art_blur`, default 0. The Blur
  row in Home settings writes it. `background_blur` still feeds the custom grid page
  fallback, has no row left, and `setBackgroundBlur` has no caller. Media detail no
  longer reads it: its backdrop is unblurred.
- Enum, multi-select and direction pickers: title and padding come from the modal chrome.
- Filter drawer: Clear All is a row under the categories while any filter is on.

## From the shared components cycle

Actions that lost their only on-screen guide when the footer bar went. Each needs a
control on its screen, built when that screen is rebuilt.

- Settings rows: reset (Y).
- Cheats: reset (X).
- Review editor: delete (Y).
- Settings rows whose left and right hints carried other actions: Steam folders and
  scan, Accounts switch and remove.
- Home empty state: the sync hint is an inline glyph and text. It becomes a button.

Touch.

- A tap on the B hint was the only touch way back on some screens. Each screen needs a
  touch way back, checked on a device with no back key. In-game settings now has a back
  arrow on its tab strip, not yet checked on a device.

Rows and controls.

- One former triangle control draws a stepper as a stopgap for an enum: the Choice card
  in `GridEditorChrome.kt`.
- `CyclePreference` callers that pass no options still cycle on a tap or Confirm: the
  speedrun panel width row (a number that wants a stepper), locked or single-choice core
  rows in Settings and the instant download threshold. In game, the Video tab's enum rows
  still cycle on a tap (`enablePicker = false` in `LibretroSettingsSection`).
- Quick panel: Right never reaches the rail from two rows whose controls wrap and have
  no last value. They are the accent hue slider and the music transport row, which is
  part of the player and stays as shipped.
- Quick panel Add Tracks: Confirm appends only to a queue the view itself started. The
  first add over a queue started elsewhere replaces it, because `AmbientAudioManager`
  has no call that appends to the active queue without the token `playTracks` returned.
- Quick panel Add Tracks: search matches album, artist and playlist titles in the merged
  library. Tracks are not searched; `MusicLibrary` has no track or server-side search.
- Quick panel Add Tracks: the panel header still reads Music; the board puts Add Tracks
  and Open Music in it. The view draws its own header row under the shell's.
- Music screen: From Your Games is not built. It needs monthly mixes, most-played
  soundtracks with hours, composer and genre mixes, none of which the library serves.
- Music screen search: no Tracks group, for the same missing query.
- Soundtrack and artist pages: the game's background art, the Composer row, play time
  with View Game, the biography, Top Songs, the album grid and In Your Library are not
  built. Each needs data the music library does not serve (the composer table, a game
  lookup from an album, `getArtistInfo2`, `getTopSongs`).
- Music stats: the tab strip takes no d-pad focus. The shoulders and touch reach it.
- Music strings no longer read: the quick panel's playlist and soundtrack browse keys
  (`ui_quick_settings_music_playlists`, `_soundtracks`, `_button_*`, `_search_playlists`,
  `_search_soundtracks`, `_empty_*`, `_notice_*` except `_notice_no_tracks`,
  `_hint_sign_in`, `_playlist_owner`, `_track_count`, `_up_next`), and on the Music
  screen `music_library_group_by_label`, `_footer_flip`, `_footer_jump`,
  `_footer_options`, `_footer_play_all`, `_footer_track_options`, `_footer_play_column`,
  `_contents_play_all`, `_no_columns_message`, and in stats `music_stats_footer_options`,
  `_empty_message`, `_flashback_empty_message`, `_games_empty_message`.

Buttons.

- Buttons moved onto `ActionButton` with no gamepad focus of their own, so they pass
  `focused = false`: the back buttons on CollectionDetail, VirtualBrowser,
  VirtualCategory, the music browser and the BGM playlist manager, the
  search close on VirtualBrowser, the track preview on the music browser, the two
  remove buttons on the BGM playlist manager, the frame picker arrows and the touch
  editor toolbar.
- The confirm modal draws a close, a check and an arrow for every caller, and a centred
  `Modal` draws a check on its A hint and a close on its B hint. A caller whose action
  has its own icon passes `confirmIcon` or `neutralIcon`; most callers have not been
  checked against the icon table.
- Reset to default draws `SettingsBackupRestore` on buttons. The rows that reset
  (Theme fonts, the playlist order option) still draw `RestartAlt`, which means restart.
- The BGM playlist manager's Add button, the Music browser's filter chips and the album
  step arrows and back arrows on the Music contents and search views take no gamepad
  focus. Each has a button path (Select, the left shoulder, Left and Right, Back).
- Select hints that say "Options" or "Quick menu" are still registered on
  CollectionDetail and VirtualCategory.

Overlays.

- `DriverVersionPickerModal`, `PlatformFiltersModal`, `RegionPickerPopup`,
  `SyncFiltersModal` and the settings `VariantPickerModal` moved onto `Overlay` and keep
  their Material-era rows, titles and footer hints inside the glass panel.
- `EnumPickerModal` reads `LocalInputDispatcher`, which `LibretroActivity` does not
  provide, so it cannot open over a game. In-game settings draws its own list on `Modal`
  for the rows it owns (core options, controller type, Select as Back, HUD corner).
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
- Overlays that draw their own `Scrim` and panel (`FilePickerModal`,
  `PermissionRequiredModal`, the Apps context menu and others) get no
  glass: their panels are opaque or near-opaque and the screen behind is dimmed, not
  blurred. Moving each onto `Overlay` gives it the glass.
- Fallbacks: below Android 12 and in an overlay window over a game the panel is the
  near-opaque fill (`panelUnblurredFillAlpha`). Over another overlay, and when the player
  picks the Solid material, it is opaque. Auto resolving to solid keeps the glass; that
  reading of "Solid wins" is PROPOSED. The enum, multi-select and direction pickers draw
  in the window's full-window layer where the root provides one (`ArgosyApp`, the quick
  panel window) and fall back to a `CanvasPopup` window elsewhere, where they sample the
  host's glass across windows; check that fallback on a device.
- Stacked overlays and the modal shadow (2026-12-11) are built and not compiled or run.
  Check on a device, dark and light: the Fan picker over the quick panel at 4:3 (opaque
  raised panel, hairline, shadow, the drawer dimmed to every edge, the drawer's glass
  steady while the picker opens and closes); a confirm over a modal; the Options menu
  over the L3 menu; a modal over the main drawer; the shadow under a plain modal over
  Home and on a drawer's inner edge; the shadow through an overlay's fade and slide.
- Why the drawer showed through the picker's panel in the 4:3 screenshot is not settled
  from code. The panel painted as lowest-depth glass over a sample that has no drawer in
  it; whether the sample failed to draw in the Popup window was not seen on a device.
- The picker's dim still stops short of the edges wherever no full-window layer is
  provided, since it falls back to a Popup: the presentation and companion surfaces, the
  Resume overlay window and the in-game activity. Give each root a `FullWindowLayer`.
- Every overlay in `ArgosyApp` draws inside the root box's `launcherContent` insets and
  grip reserve, so with the system bars shown, or beside a display cutout, every dim is
  inset by them. Hidden bars report zero. Moving the dims outside that padding is not done.
- A panel at depth 3 has the fill of the one at depth 2. Only its outline, shadow and
  dim set it apart.
- Overlays that draw their own `Scrim` join the overlay stack, and their panels take the
  stacked paint, only when the panel is an `OverlayPanel` or `Modifier.overlayPanel`.
  `PermissionRequiredModal`, the GPU driver prompt and `FilePickerModal` draw panels of
  their own and are unchanged. Of the scrim-drawn overlays only `SyncOverlay` and the
  in-game shader chain take the modal shadow and outline. The in-game menu's panel takes
  neither.
- The controller keyboard is a docked sheet with its own surface. It does not join the
  overlay stack and nothing changed for it over a modal.
- The quick panel header picks the widest status cluster that fits beside the title,
  dropping the network icon, then the battery percentage, then the battery, and draws no
  cluster when the clock alone does not fit. Seen on Nova and Odin 3 2026-12-11 with no
  clock. DECIDED: no clock is owed in the quick panel header. The owner's words: "I think
  it's fine without since the quick menu is intended to be temporary".
- A video drawn in a `SurfaceView` behind an overlay is missing from the glass sample.
- The grid editor's picker on the presentation screen is the first Takeover tier overlay.
  It is not checked on a device.

Cleanup.

- String resources for removed hints are still in every locale. Only the three unused
  `ui_direction_ring_` keys are gone. About 750 keys named `footer` or `hint`, and the
  shoulder and trigger action keys, have not been checked for references.
- `code-quality`, `menu-patterns`, `design-tokens` and
  `design-handoff/CONTROL-FOUNDATIONS.md` still teach removed names.

## From the Storage and stats cycle

Storage (`ui/screens/settings/sections/Storage*.kt`), Play Time (`PlayTime*.kt`) and the
monthly recap (`ui/components/recap/`) were rebuilt in place. What it left behind.

Not checked on a device.

- Nothing here has run. Check the platform games split and its takeover modal at 4:3, the
  stepped bar's ticks against the scale line under the list, the hold on Reset Library
  and platform purge, the Play Time tab strip, and the recap's two lists side by side.
- The chart colours on the storage bars are the eight `color.domain.chart` slots. They
  are not checked in the light theme.
- Play Time, the recap and Caches & System were rebuilt from their boards on 2026-12-11
  and no screen has been put beside its board. Check, at 16:9 and 4:3: the figure card
  reaching the foot under the tabs with the Last Month row showing below it; the
  calendar's square cells and the wave rows at the height the card leaves them; the card
  fill against the Settings base (`RowFrame.restFillAlpha`, chosen without a device) and
  the empty calendar cell on it (`surfaceRaised`, chosen after the 16:9 comparison and not
  seen since); the cover tiles' captions over bright art;
  Right from a game row reaching Delete Records and A opening its prompt; the recap card
  at its board size, the reveal starting when The Full Month scrolls into view, Left and
  Right moving it; and Left and Right crossing the two Caches & System columns with each
  column scrolling to its focused row.

Storage, not built.

- Music Storage. No view lists downloaded albums by source. The Music row still opens the
  Music settings. It needs a query for album sizes on the music library, which is a
  maintainer domain, and a new Settings section.
- The Steam & PC row's fact line does not name the store apps counted. The snapshot holds
  one total and no per-app figure.
- The Downloads screen has no header button that opens the download settings.
- Custom Shaders on Caches & System has no chevron. The custom shader manager's entry
  point from a Settings row was not found.
- Caches & System at 16:9 follows `StorageCachesWide`: Caching and Kept by Argosy in the
  first column, Can Be Cleared in the second. Artwork Cache stays a Kept row with no trash,
  since nothing clears it today; the board draws it as a clear. Local Save Cache keeps Left
  and Right for its value, so Right crosses to the second column from every other row of
  the first. The column headers do not pin while a column scrolls.
- The platform games right side and the file list in Game Details are still two
  components.
- Confirm prompts keep their shipped copy. They do not name the size removed or say
  whether it comes back.
- A list row on platform games shows no mark while focus sits in its file groups.

Play Time, not built.

- At the rail root the shoulders step the Settings rail, so LB and RB do not change the
  tab. The strip is the only path. The section handler steps tabs when a shoulder press
  reaches it.
- The one-minute floor is applied in the screen to the session count and the typical and
  longest session. The hour waves and the totals per day still come from the repository
  without it (`PlayStatsRepository`).
- Delete Records is a red button under the Play by Game list, at the trailing end where
  the board draws its hint. Right from a game row moves focus to it and A opens the
  prompt. PROPOSED, not ruled: the rule text asks for a footer hint and there is no footer
  bar. Tapping a focused game row no longer opens the prompt; the button does.
- Play by Game rows say "Platform, last played 2d ago" with a comma. The board joins the
  two with a middle dot. The string is translated in eight locales and was left.
- The Platforms and Devices lists have no board. They take the Play by Game row.
- A figure card is one focus stop. The rows inside the Platforms and Devices cards take no
  focus of their own, as the boards draw them; the full list behind A holds every row.
- The Platforms and Devices cards carry their count in the title and no other number, as
  drawn. The PROPOSED "most played device" number is the first row of the Devices card.
- The Calendar card shows Busiest Day and Longest Streak, as drawn. Per Day Played is gone.
- A played day draws its game's colour at full strength, as the board does. The four-step
  ramp by time played is gone from `PlayCalendar`, so a short day and a long day look the
  same; the selected day's time is in the card's header. `ui/dualscreen/SaveGameSlot.kt`
  draws the same component and changed with it. The recap's month grid keeps its ramp.
- The cover tiles keep their own time-proportional layout, so the tile sizes follow the
  player's data and not the board's sample.
- The Scrub and Refresh hints the boards draw under the card stay in the footer host.
- The day breakdown that opens beside the calendar while it is scrubbed has no board. At
  4:3 it takes width from the grid, which then shows the most recent weeks.
- The other screen shows nothing while the tab strip holds focus.
- The drill-down into one platform or one device is OPEN and not built.
- The X shortcut still refreshes from RomM and keeps its corner hint.

Monthly recap, not built.

- The card still draws on its own scrim and `OverlayPanel`, not on `Overlay`, so it takes
  no glass sample and no overlay dim.
- The badge reveal row and its detail panel are back. They sit in The Full Month, under
  the Unlocks header and above the two-column list of every unlock, as `MonthlyRecapWide`
  draws them under its Achievements header. The reveal starts when that part scrolls into
  view. Left and Right move it. PROPOSED placement, not ruled.
- The headline numbers are set at the Hero step, 40 units. The boards draw 56, which the
  seven-step type scale does not hold.
- A top game row has no platform line. `DigestGame` carries no platform.
- The top games share bar is gone with the board's rows.
- `MonthlyRecapWide` also draws the most played game's cover and a Longest Session number
  in the headline. Split B does not, and Longest Session stays a fact beside The Full Month.
- The music block keeps its Material type. So do the launch recap's title, meta line and
  presence block.

Cleanup.

- Every key in `strings_storage_stats.xml` holds its English text in all eight locales.
  The three cache row titles and the five sort labels changed in English only.
- Unused in every locale after the rebuild: `settings_caches_section_sync`, `_media`,
  `_system` and `_steam`, `settings_shell_modal_reset_library_confirm`,
  `settings_shell_modal_purge_platform_confirm`, `settings_shell_footer_refresh`,
  `_sort`, `_category`, `_delete`, `_play_time_sort` and `_play_time_delete` (not checked
  for other readers), `settings_storage_games_sort_toggle_description`,
  `settings_play_time_games_sort_toggle_description`, the `settings_play_time_facts_`
  labels but `days_played_value` and `none`, the `settings_play_time_summary_` keys but
  `peak_value`, `settings_play_time_streak_current` and `_longest`,
  `ui_monthly_recap_hero_caption`, `_most_played`, the three `_stat_` labels
  and `ui_launch_recap_points`. The softcore tier label is read by `recapTierLabelRes` and
  no longer drawn.
- Unused after the boards pass, for removal from every locale: `settings_storage_total_used`,
  `settings_storage_sort_button`, `settings_play_time_list_sort_button`,
  `settings_caches_section_clearable`, `settings_play_time_number_total`,
  `settings_play_time_fact_platforms`, `_fact_most_played_on` and `_fact_per_day_played`,
  `settings_play_time_platform_band_title` and `_device_band_title`,
  `settings_play_time_platforms_tile_title`, `_devices_tile_title` and `_games_tile_title`,
  `settings_play_time_list_totals_played`, `settings_play_time_list_this_device`,
  `settings_play_time_platforms_list_header`, `_devices_list_header` and
  `_games_list_header`, and `settings_play_time_wave_peak`.
- The six keys added in the boards pass hold their English text in all eight locales:
  `settings_play_time_platforms_card_title`, `_devices_card_title`, `_share_last_played`,
  `_share_detail_both`, `_list_detail_this_device` and `_list_head_fact`.
- Tokens with no reader left: `playTimeChart.factsTrimRatio`, `playTimeChart.factsColumns`,
  `playTimeChart.mosaicHeight`, `playTimeChart.calendarEmptyAlpha`,
  `playTimeChart.legendRowsPerColumn` and `unlockRecap.calendarRingInsetDp`.
- `PlayTimeSummaryUi` still carries the top platform and top device names, which no screen
  reads since the Platforms and Devices tabs lost their extra number.
- The storage group headers are still stored in capitals in `strings_settings.xml`.
- `PlayStreakCalculator.trimmedMean` has no caller left in the UI.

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
- The frame picker draws full screen with no rail and no title.
- The Screen Layout map and Manage Cores take the whole width beside the rail. Their
  layouts are as shipped and were not fitted to the row column.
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
- The view model's `cycle*` functions for the rows Confirm used to step (background
  saturation and opacity, the five backdrop sliders, font scale, UI sound and music
  volume, vibration strength, dim level, surface tint, max downloads) have no caller left
  in the confirm router and were not checked for other callers.
- `menu-patterns` still teaches the split pane, the settings header and the opening list.

## From the Options menu cycle

One game Options menu (`ui/gameoptions/`) now serves Home, the Library, the L3 menu and
Game Details. What it left behind.

- Home Settings, the last Options row on Home, is built for the Games layout only, where
  it opens the games view panel over the live screen. Edit Home sits in that place on the
  custom grid.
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
- On the control screen Overview drops the cover, title, facts, play block and last frame
  and keeps the name on one line.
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

- Rebuilt from `SetsCollectionsWide` and `SetsGenresWide`, not compiled and not yet on a
  device. No 4:3 board exists; 4:3 is the same layout with less width.
- A cover in the open shelf is the shared `GameCard`, so its focus is the Box Art frame the
  games view covers take. It draws no platform badge and no download or favorite marks: a
  shelf carries a game id and a cover path and nothing else about the game. The frame's
  glow is cut at the shelf's own edge, 8 units out from the cover.
- The Options menu of a shelf cover is the short set (Play or Download, Details,
  Favorite). Add to Collection, Hide, Delete and the rest of the Library's rows need the
  Library's menu host, which this view model does not have.
- Play from a cover goes through Game Details, as the L3 menu's Play does.
- Pin (Y) and Refresh (X) are corner hints with no d-pad path. Pin is not in the
  collection's Options menu.
- A category shelf's facts are the game count, and play time while open.
- An open and a closed collection shelf build their fact line from one function. Play
  time and the achievement count are left out when the collection's total is zero, so a
  shelf of unplayed games with no achievements reads "10 games" open or closed.
- The jump list is drawn for a section of twenty shelves or more
  (`collectionShelf.jumpListMinShelves`). The threshold is not a ruling.
- An open shelf lists up to 32 covers, the number the overview query returns.
- The open shelf and the current tab take a neutral fill while focus sits elsewhere. The
  board's 14 unit shelf corner is the 12 unit container radius.
- `CollectionsViewModel.kt` is about 690 lines. Its shelf-cover game menu wants a delegate.
- Collection detail and the category screen keep their shipped hints and options modal.
  They draw the games view body with no details pane, their jump list takes touch only,
  and nothing there opens the view settings. Their headers are listed under the smaller
  screens cycle.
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

## From the Custom Shaders cycle

The custom shader manager (`ui/screens/settings/sections/ShaderStackSection.kt`) was
rebuilt from the `ShaderTabs*` boards and serves Settings and the in-game chain editor.
Not compiled and not yet on a device.

- The header carries a back arrow the boards do not draw. Touch had no other way back.
- The tab row scrolls once a tab would be narrower than `shaderChain.tabMinWidthDp` (150).
  The boards draw four tabs and no overflow.
- Value rows use the shared stepper, not the board's bare chevrons. A row inside the
  values pane takes a 4 unit corner under the nested radius rule; the boards draw 10.
- At 4:3 the values drawer is the overlay glass panel, not the board's flat fill.
- With the Add Shader tab focused and the catalogue not entered, the values column shows
  the catalogue faded. No board draws that state.
- The catalogue keeps rows no board draws: the libretro library categories, user sources,
  Add from GitHub, Import File, and their status lines.
- Removing a user source is X or a held confirm on its row, with a corner hint. It has no
  row in a menu.
- The preview adds the focused catalogue shader only when that shader is installed. A
  shader that still needs its download shows the chain alone.
- With Quick Navigation on, the triggers still shift the selected shader and the bumpers
  still step the tabs. The mode's swap is not applied here.
- The in-game editor has no scope label beside its title.
- LB and RB step the tabs and stop at either end. The shipped tab row wrapped.
- Unused in every locale after the rebuild: `settings_shell_shaderstack_tab_label`, the
  `settings_shell_footer_` keys `navigate_vertical`, `reorder`, `adjust_shaderstack`,
  `reset_shaderstack`, `remove_shaderstack`, `add_shaderstack`, `shaderstack_move` and
  `shaderstack_cancel`, `settings_shader_picker_title`, `settings_shader_picker_hint_add`
  and `_hint_cancel`, and every `ingame_shader_footer_` key. Not checked for other
  readers.
- The eight new `settings_shell_shaderstack_` keys and the five `collections_shelf_` keys
  hold their English text in all eight locales.
- `ShaderPickerModal.kt` and `sections/input/ShaderStackSectionInput.kt` are empty and
  are to be deleted.

## From the custom grid cycle

The custom grid's rows, inputs, tile menu, folder panel and pickers were rebuilt in place.
The layout's files stay where they were: views in `ui/components/`, state and logic in
`ui/home/grid/`. What it left behind.

Not built.

- The Friends feed and Check-In widgets. No tile kind exists for either, and Home holds
  no feed posts and no traveler data: `SocialRepository.feedEvents` reaches only the
  Social screen, the quick panel's friends page carries presence and no posts, and the
  Check-In daily counts reach only its own screen. Each needs a tile kind, a picker entry,
  its data on `HomeUiState` and a route from Home to its screen.
- Tiles other than rows keep their shipped drawing: picture tiles, the wide tile's panel,
  app tiles, the mosaic folder tile, media tiles, the RetroAchievements tile, stickers
  and pictures. The shape rule for folders and widgets (`structure.md`, Tiles and shape)
  is not applied to them.
- The focus glow still shows through a translucent tile. Cutting the tile's shape out of
  the glow is not built.
- The scrolling grid does not centre focus. Page dots, the add-page stub, the hidden
  tiles marker and the empty slot keep their shipped look, ring focus included.
- No This Week or Now Playing widget, which only the draft draws.
- Home Settings is still not built, so Edit Home stays the last Options row here.
- The package move. Nineteen view files under `ui/components/` belong with
  `ui/home/grid/`.

Rows.

- A piled cover has no drop shadow, and its dimming is a black wash where the draft
  lowers brightness.
- Row facts draw their marks in the secondary text colour. The draft draws them gold.
- The trailing All Games card keeps its ring focus and Material icon.
- A row's cover size follows the Box Art aspect. With Native Aspect on, it follows the
  current cover and changes as the row steps.
- The folder accent reaches a member's focus frame only when Box Art's border style is
  Gradient or Glass. On Solid the frame takes the Box Art accent.

Pickers and menus.

- The picker drawer leaves the grid undimmed, so a backdrop or look being chosen shows
  at full strength. The glass rule dims the rest of the screen; this exception is
  PROPOSED.
- Picker rows, tabs, headings and the search field keep their Material type and the
  filled current tab.
- The tile menu's rows are text only. They carry no icons and are not on `OptionItem`.
- The media tile setup, the add prompt, the folder name dialog and the file browser keep
  their shipped look.

Editor.

- The arrangement is as shipped: level pill, scaled grid, page thumbs, card strip. Card
  values keep their Material type and the stopgap stepper. Page thumbs keep the ring.
- Changing a tile's Look to Stack does not reshape a tile that is taller than wide. Such
  a row can only be resized toward a square.

Strings.

- The six keys added for rows and the row menu (`home_footer_grid_stack_open_all`,
  `home_grid_stack_count`, `home_grid_stack_position`, `home_grid_stack_tag`,
  `home_grid_stack_rating`, `home_tile_menu_open_all`) hold their English text in all
  eight locales.
- Unused in every locale: `home_footer_grid_stack_play`,
  `home_footer_grid_stack_view_all` and `home_footer_grid_stack_leave`. The
  `ui_custom_grid_confirm_` labels are read only by tests, through
  `CustomGridState.confirmLabelRes`.
- The tile menu header `ui_custom_tile_menu_header` is still "TILE" in capitals.

## From the Games layout cycle

Home's Games layout (`ui/screens/home/games/`) now draws the shared games view. What it left
behind.

- Nothing here has run on a device. Cover sizes, the horizontal grid, the art scrim and the
  4:3 and dual-screen arrangements are from the draft's numbers only.
- Media doors (Continue Watching, Next Up, the media libraries) and favorite titles are not
  offered on the Games layout, and the View All tile is gone from it. The games view draws
  games only. Whether media returns to this layout is not ruled.
- Every door is ordered Local and Recent, with ties left in the order the door gave them
  where the sort's title tie-break would apply. A platform door set to All loads in title
  order and is re-ordered on arrival.
- The jump list is the four Local and Recent tiers on every door. The draft's per-door
  groups (last played on Continue, rating on Top Rated) are not built.
- A platform door cut to a count shows that count with no total, since only the counted
  games are loaded.
- The switcher steps to the next door on Confirm or a tap, and Left and Right step either
  way while it holds focus. It opens no list of doors, and the last door does not wrap.
- While the presentation screen carries the hints, or with quick navigation on, the
  triggers move doors and no button jumps a group.
- A horizontal grid ignores the Box Art native aspect ratio and draws every cover at the
  Box Art ratio. It draws no group headers.
- The pane on Home shows no completion and no file size. Home's game model carries neither.
- Home Settings opens the Games layout's panel only. The carousel, Columns and the custom
  grid do not offer the row.
- The grid no longer grows its covers into place when a door opens on every game.
- Every key in `strings_home_games.xml` holds its English text in all eight locales.
- Unused in every locale after the rebuild: `ui_home_layout_kind_auto_grid`,
  `ui_home_layout_lanes_columns`, `ui_home_layout_lanes_rows`, `ui_home_layout_show_titles`,
  `ui_home_layout_show_all_games` and `ui_home_layout_show_all_games_subtitle`.
- `ui/components/HomeAutoGrid.kt` is empty and is to be deleted. `CarouselItem.kt` keeps
  only `CarouselTapMode`.
- `SectionBreadcrumb` lost its last Home caller with the header's section pill.

## From the Columns cycle

Columns Home (`ui/screens/home/columns/`) is the full-height strip of windows over the
two-layer orbs, with the band on the low-left vignette. What it left behind.

Not checked on a device.

- Nothing in the rebuild has run. Check the 250 ms move at the panel's native frame rate,
  the launch widening into the loading picture, and the 4:3 and portrait bands.
- Frame time on a low-end device. The strip is one offscreen layer with the fade mask,
  every resting column draws through its own alpha layer, and the orbs draw 33 radial
  gradients a frame (3 near screen size, 30 small and additive).
- Each column decodes its art up to 720 pixels tall (`heroRequestMaxPx`). On a 1080p
  panel the focused picture is upscaled, as the carousel's backdrop is.
- The orb numbers are the Feel Lab's and untested: radii, alphas, loop periods, the kick
  on input and its decay.
- The art alignment reads animated state inside Coil's draw. Check that a column's art
  slides to its subject while the window grows, and does not jump at the end.

Rulings it could not settle.

- `structure.md` (Columns) says an unfocused door shows the game's cover and crossfades
  to the background art on focus. `motion.md` (Columns Home) says every column is a
  window onto its own full-screen-size art. Neither is dated. The build follows
  `motion.md` and the Feel Lab. The owner has not confirmed which is later.
- The orbs draw unless the player has switched a patterned backdrop on. A player who
  left the backdrop off now gets the orbs on Columns. PROPOSED, not ruled.
- A focused art picture moves toward its subject only as far as it still covers the
  screen, so that opening the window on play moves nothing. A side column centres its
  subject fully. PROPOSED reading of "the image stays centered within the column and
  screen-centered when focused" together with the kept art centring.

Not built.

- The count control "5, 10, 20, 30, 40, All" (`structure.md`, Games grid). Columns
  still holds 10 games a column, or all of them with Show Every Game on.
- Home Settings in the Options menu. Columns' choices are in the Settings screen only.
- LT and RT still jump runs, as LB and RB now do. "Jump within the current list" has no
  meaning ruled for a column of games.
- A column past 10 games draws no row marks and no position count.
- The band's stacked form for a portrait phone is laid out, not designed.
- Media columns show the poster or backdrop through the window and a title in the band.
  Nothing else about a show or film is drawn.
- The preview schematic in Settings draws the columns under its header bar, not behind
  it.

Cleanup.

- `HomeColumnsGeometry.kt` stays in `ui/screens/home/` for the Music screen, which still
  draws the framed strip. The tokens it and `MusicColumnsStrip.kt` read stay under
  `components.homeColumns` beside the new ones.
- These files are empty and are to be deleted: `HomeColumnsSurface.kt`,
  `HomeColumnsStrip.kt`, `HomeColumnsLaunchHero.kt`, `HomeColumnsTakeover.kt`,
  `HomeColumnHeroFocus.kt`, `HomeColumnsFit.kt`, `HomeColumnsText.kt` and
  `HomeColumnsProgressPanel.kt` under `ui/screens/home/`, and the tests
  `ColumnsTakeoverMoveTest.kt`, `ColumnsTakeoverGeometryTest.kt` and
  `HomeColumnsFitTest.kt` under `ui/screens/home/`.
- Unused in every locale after the rebuild: `ui_home_layout_columns_count`,
  `ui_home_layout_columns_count_auto`, `ui_home_layout_columns_info_band_subtitle`,
  `home_columns_previous_game` and `home_columns_next_game`.
- Stored Home settings may still carry `columnCount`. It is read past and dropped on the
  next write.

## From the in-game cycle

The in-game stack under `libretro/ui/` is off raw Material `Surface` and on the shared
overlay, modal, rows and type steps. Nothing here has run on a device. What it left behind.

- In-game menu against `boards/InGameMenuWide.dc.html`: the panel is 372 wide and the
  rail 196, Reset and Quit sit under a rule, Speedrun Timer is a toggle, the header is the
  title over a fact line, and the scrim lightens on the Video tab. Missing, because the
  menu is not passed the data: the platform in the fact line, and the facts on Quick
  Save (slot), States (count), Achievements (earned of total), Walkthrough (pages) and
  Quit (sync on exit). Quick Load shows the age of the newest quick save. Departures: the
  panel takes the Container radius 12, not the board's 18; rows have no resting fill
  (DECIDED, `motion.md`); Cheats stays hidden in hardcore where the board draws it with
  "Off in hardcore"; the rule is not drawn in the two-column list.
  `ingame_menu_stop_speedrun_timer` is unused in every locale.
- In-game settings against `boards/InGameSettingsWide.dc.html`: tabs hug their labels and
  the selected one is filled. Departures: the strip keeps a back arrow the board does not
  draw (touch way back); HUD Corner is a list, since its four labels pass the pill budget
  (DECIDED, `input.md`); a pill sits inline or under its label as the shared row decides,
  where the board always stacks it; row height and list padding are the shared rows'.
  Up from the first row goes to the tab strip, so Up no longer wraps to the last row.
- State manager: the action row is reached with Down from the last grid row, or Down in
  the carousel. The focused slot keeps its frame while the action row holds focus. The
  preview and carousel keep white text over their black picture backing.
- Netplay prompts, the auto restore prompt and the disc menu now swallow a tap outside
  the panel. Before the port the tap fell through to the game.
- The speedrun panel's current split is marked by the accent label alone.
- Cheats, the netplay section, the achievements header, the quick load strip and the
  status HUD are on the type steps and colour roles with their layouts kept. The cheats
  tab header, rows and dialogs were not read line by line; only their Material type and
  colours were swapped. Cheats Reset is a header button on the Discover tab with its X
  glyph; it takes touch and the shortcut and is not a d-pad focus stop.
- Not ported: the documents reader (its composable is outside `libretro/ui/` and was not
  traced), the RetroAchievements banner and the on-screen touch controls. The touch
  layout editor's four proposed fixes (`screens-standalone.md`) are not built.
- The frame picker keeps its hint row; Download, Adjust and Reset there have no control.
- `ingame_settings_back_description` was translated by the build agent and wants a
  native check. The state manager's `ingame_states_footer_` keys now label buttons.
- The netplay HUD keeps hand-set white text alphas over its fixed dark backing.

## From the Downloads and notices cycle

Downloads (`ui/screens/downloads/`) is on the shared row frame with a trash button beside
every row, and the notices are on the type steps and colour roles. What it left behind.

Not checked on a device.

- Nothing here has run. Check the row at 4:3 and at the scale floor, the trash button's
  resting strength, focus moving Right to the trash button and Up or Down off it, the
  centred scroll with the header buttons as stops, and the cancel confirmation.
- The RetroAchievements pill is 320 units wide (`components.raNotice.widthDp`). The
  shipped banner wrapped its text and had no fixed width, so the figure is a guess.
- A transfer waiting for its first byte is Stalled, so a download may flash the warning
  colour as it starts. Check whether that reads as a fault.
- The band's two text lines moved to 12 units (the subtitle was 11) and the text block
  grew from 26 to 32 units. Check the band's height against the image stack.

Downloads.

- A row's main action is drawn as an icon and a label at the end of its title line, not
  as a button. Confirm or a tap on the row runs it. PROPOSED, not ruled.
- Stalled's main action is Pause, as the table proposes. Y and RT no longer do anything
  on this screen, as proposed.
- A download with no space opens Storage at the games list on Confirm. Its shipped
  Resume is gone from the row; the queue retries by itself when space frees.
- Confirm on a failed row retries at once. The Retry or Clear dialog is gone, since the
  trash button clears.
- The trash button on a finished game with several files removes every file's entry in
  one press.
- The trash button carries no X glyph. `IconActionButton` has no glyph slot.
- The screen has no title and no touch way back other than the drawer.
- Icons are still Google Material. The row end keeps the shipped icon per queue state.
- The platform line shows the platform's short name, and the raw slug in capitals for a
  slug with no definition ("MEDIA").
- Unused in every locale: the `downloads_hint_` keys, the `downloads_failed_dialog_`
  keys, `downloads_action_toggle`, `downloads_action_options`, `downloads_action_cancel`
  and `downloads_action_remove`.
- The seven `downloads_` keys, the four `ui_download_mark_` keys and the three
  `ingame_ra_unlock_` keys added here were translated by the build agent and want a
  native check.

Download state elsewhere.

- Tiles, the Columns strip, list rows and the quick menu row draw one mark
  (`ui/components/DownloadStateMark.kt`). Still drawing their own: the two Game Details
  buttons, the Home footer and primary action, the games view pane's "Downloading" line,
  the quick panel and the system notification.
- A failed download marks its game's cover and row with the alert until its entry is
  cleared from Downloads or the download is retried.
- The installed check on a row still shows in a view filtered to games on this device.
- An Android game that is downloaded and not installed keeps its own install mark, which
  is not one of the eight states.
- The ring shows its percent only from 28 units up, so a list row's ring has no number.
- `ui_download_badge_paused` and `ui_download_cover_paused` are unused in every locale.

Notices.

- The band's title is still drawn in capitals, on the group header type step. The type
  rules keep capitals for group headers and the band rule keeps the band's design. Which
  wins is not ruled.
- A notice with no image, avatar or platform icon draws the glyph of its severity where
  the Argosy mark was. A progress notice with no platform icon draws the sync glyph.
- The animated status icons (two dots, arrows, the drawn check) are not built.
- An achievement unlock no longer waits behind other in-game notices and is not held
  back while a panel is open, since it left the band's queue.
- The connection banner keeps "Casual Mode" and "11/89 earned". The proposed "Casual" and
  "11 of 89 earned" wording is not built. Its bottom edge is a fixed line; only the
  unlock's edge counts down.
- The unlock shows no description. `AchievementUnlock.description` is unread.
- The two `ingame_achievement_notice_` plurals are unused in every locale.
- The screen set prompt moved onto the type steps, the overlay colour and the Container
  radius, and draws a monitor icon in place of the Argosy mark. Its layout is as shipped.
- The QuayPass arrival card and `SyncOverlay` are as shipped, Material type included.
- Whether the band clears the right hint cluster was not checked. The band sits above
  whatever its host reserves in `ChromeReserve.bottomDp`, and this cycle did not read or
  change what each host passes there.

## From the saves and sync cycle

The save overview, the library sync screen, the saves view and the conflict prompts were
rebuilt in place, presentation only. Nothing here has run on a device or against a server.
What it left behind.

Save overview (`ui/screens/savesync/`).

- The pane beside the list (wide screens only) is read-only: the platform's name over the
  title, then one entry per playthrough, or a conflict's two sides. An entry is the save's
  time over a fact line of device, playthrough name and state. A conflict is still settled
  on its row with Keep Local, Keep Server and Skip. The side the highlighted button keeps
  reads "kept" and takes the accent node. The other side does not read "backup": nothing
  on the screen says what a resolve does with the save it replaces. The board's Keep
  toggle, "Keep This Save" and "Decide Later", and the 4:3 decision modal, are not built.
- A synced game last saved on another device trails with "This device has it" while every
  playthrough has a local copy with a known time. A game with several playthroughs shows
  their count there, as before.
- No play time on a save ("0h 42m in"). The pane shows the cover nowhere and no save
  picture. None of these is in the screen's state.
- A conflict's server side reads "Server": the conflict row carries no device name.
- A playthrough whose channel was named after a save file still shows that name.
- The access notice row takes no focus.
- The devices modal shows each device's last sync and save count. How far behind a
  device is has no data.
- Games with a save waiting to upload are their own group, "Waiting to Upload", above the
  last one. The name is PROPOSED: no board draws that group. The split and the focus order
  are worked out in `SaveSyncUiState` from the view model's one list of games, and the
  view model hands `resolveFocusKey` the same order, so focus opens on the top row.
- The last group reads "Synced" only while every game in it is synced, and "Games"
  otherwise, which a game with a newer save on the server makes it.
- Counts use a "1" string and a "many" string each, to stay clear of plural forms.
- After the pass that rebuilt the overview and the saves drawer to their boards
  (`SaveSyncWide`, `SaveSyncNarrow`, `SavesDrawerWide`), still missing: the drawer's
  status sentence with its device count ("Synced and up to date on 3 devices"), the
  playthrough pills, play time on a save, branch pills that name the other channel, and a
  device name on the conflict row's other side, which still reads "Server". The header
  action keeps the top face button's glyph, since the screen's handler maps the action
  there. The lines above this one predate that pass and were not rechecked against it.
- Unused in every locale after the rebuild: the three `savesync_section_` keys, the
  `savesync_game_` keys, `savesync_conflict_side_local`, `savesync_conflict_side_summary`,
  `savesync_conflict_device_this`, `savesync_conflict_device_other`,
  `savesync_conflict_newer_badge`, the `savesync_footer_` keys but `back`,
  `savesync_device_id_pill`, `savesync_device_client_versioned`, the three
  `savesync_device_server_` keys, `savesync_device_save_count_unit`,
  `savesync_other_devices_heading`, `savesync_other_device_meta` and the
  `savesync_force_check_title` and `_idle` keys.

Library sync (`ui/screens/syncmonitor/`).

Built from `LibrarySyncWide`, `LibrarySyncRunning`, `LibrarySyncNarrow` and
`LibrarySyncNarrowDetail`. Not compiled, not run.

- No Enabled toggle in the detail, and no Disabled word on a disabled row, which keeps its
  game count. Nothing on this screen disables a platform. A disabled row's action is
  Enable & Sync.
- The detail has no Last Sync line and no covers arriving. The screen holds one last-sync
  time for the whole library and no cover paths.
- The header button never turns into Stop. The view model has no call that stops a sync.
- The bar under the header is the syncing platform's own progress, not the pass's. The
  "3 of 25 platforms" count shows only during a library pass (`countsPlatforms`), since a
  single platform's sync leaves rows finished by earlier runs in the list.
- Sync Everything and the pane's Sync Now take the raised fill (`ActionButton` with
  `raised`), as Scan RomM does on the save overview.
- At wide widths the pane's Sync Now button carries the Confirm glyph and takes touch.
  Focus stays on the row, and Confirm on the row runs it. The proposed move of focus into
  the pane is not built.
- The modal's title is the platform's name with no icon. The pane draws the icon.
- The header keeps its back arrow, which the boards do not draw. It is the touch way back.
- A finished row draws its check and the word Done while the sync runs. The state table
  gives the icon and the board gives the word.
- The animated status icons are not built anywhere. Rows and the header draw a still
  Material icon per state, and the syncing one turns.
- The hex wave does not draw behind a running sync.
- A row's "new" count is this run's added games, not "today". The updated and removed
  counts are not shown.
- "Continues in the background" is a sentence about what the app does, which the copy
  rule (PROPOSED) keeps off a screen. The board draws it, so it is built.
- Unused in every locale after the rebuild: `syncmonitor_row_summary`,
  `syncmonitor_row_excluded`, `syncmonitor_state_queued`, `syncmonitor_state_syncing`,
  the three `syncmonitor_badge_` keys, `syncmonitor_footer_sync_all`,
  `syncmonitor_library_summary`, `syncmonitor_last_synced`, `syncmonitor_verdict_syncing`
  and `syncmonitor_action_sync`.
- The twelve `syncmonitor_` keys added in this pass hold their English text in all eight
  locales. `syncmonitor_row_games_new` changed its order in English only.

Saves view (`ui/common/savechannel/`).

- The drawer's action row (Activate, Rename, Delete, Restore and the rest) and its Sync
  button carry their glyphs and take touch. They take no gamepad focus: the face buttons
  and the shoulder are still their only gamepad path, so a TV remote cannot reach them.
- The Saves and States tabs take no gamepad focus. The shoulders switch them.
- Every confirm in the saves view still commits on Confirm and cancels on Back with no
  focus of its own, so focus cannot open on Cancel. The delete confirms draw the red
  button with its glyph.
- The channel delete confirm keeps hold-to-delete as the only focus. Its Cancel button
  takes touch and Back.
- The branch pill names no source or destination. A save carries a branch flag and no
  channel name, so the row shows the Branch chip and a hollow node.
- At 4:3 the takeover draws a panel beside the list (`SnapshotFocusPanel.kt`, from
  `SavesTakeoverNarrow`): the picture, time and facts of the focused save, channel or
  backup. A save's panel has one button, Save Actions, which opens the save's detail
  sheet as Confirm on its row does. The sheet's actions are not buttons on the panel: the
  list is worked out when the sheet opens (`SnapshotViewDelegate.openDetail`) and each
  action runs from the open sheet's state. The button takes no gamepad focus of its own.
- Not built from the saves boards, each for want of data or an existing function: the
  game's name over the title (only the cover path reaches the view), the status sentence
  with its device count, the playthrough pills with New, play time on a save, Play From
  Here, Pin as a button on the panel or a hint on the row, and Add to a Playthrough on a
  backup row, which reads Copy To.
- The panel's picture is 4:3, as every save picture is. The board draws it wider.
- The legacy saves view (servers without snapshots) and the States tab draw no panel.
- `save_channels_panel_action_open` holds its English text in all eight locales.
- The full-screen save timeline (`ui/screens/savetimeline/`, route `save_timeline`) is
  still reached from the Timeline row and the top face button of the saves view. It goes
  when the drawer's timeline carries the lanes and forks it draws.
- The New playthrough row is a list row with a plus, not the last item of a pill group.
- Save pictures for external emulators are not captured.
- Whether a channel's saves arrive newest first is not checked.
- `SaveRowFocus.kt` is empty and is to be deleted. `Dimens.saveChannelModalWidth`,
  `saveChannelTileWidth`, `saveChannelCardWidth` and `saveChannelRowHeight` and their
  tokens have no reader left.

Conflict prompts and the sync overlay.

- Both conflict prompts keep their shipped choices in a centred modal. The row that names
  the sources with the toggle in a detail is not built.
- The launch questions in `SyncOverlay.kt` (hardcore, local modified, snapshot conflict,
  no emulator user, restore failed) draw `LaunchQuestionCard`, which was not touched.
- `SyncOverlay` draws its content on `OverlayPanel` over the shared dim through `Scrim`.
  It is not on `Overlay`, which would mark modal presence and change stacking at launch.
- The 45 keys added for this cycle hold their English text in all eight locales. So do the
  seven added for the 16:9 board comparison: `savesync_group_waiting`,
  `savesync_row_this_device_has_it` and the five `savesync_pane_fact_` keys.
- `savesync_slot_conflict` is unused in every locale since the pane's entries changed.

## From the dual-screen cycle

The showcase lost Journal, the in-game dashboard gained its Device section, and the
dual-screen views moved onto the named type steps and the glass fill. Nothing here has run
on a device. What it left behind.

Not checked on a device.

- The second-screen volume slider. It reads and writes `secondary_screen_volume_level`
  through the root route (`settings get` and `settings put system`), and draws only where
  that read returns a level from 0 to 15. Whether the firmware applies a level written
  this way, and whether the headphones key needs writing too, is unproven. Without a root
  route the slider does not draw: an app cannot write a `Settings.System` key the platform
  does not define, with or without `WRITE_SETTINGS`.
- The Device section's first card is the default display and its second is the other
  built-in panel. Brightness and volume of the first are the system brightness and the
  music stream. Check on the Thor that each card moves the screen it names, in both role
  arrangements.
- The Cinematic showcase on a narrow screen: a cover up to
  `gameShowcase.compactCoverHeightDp` (230) beside the title, stat rows under both.
- The dashboard rail and cards draw the overlay panel colour at the glass fill over the
  game's blurred art. They do not sample the overlay glass, which is null inside the
  recorded content.

Showcase.

- The title is the Hero step with the 85 percent fallback. The draft draws it larger than
  any step of the scale.
- The hints on the presentation edge are whatever the control screen publishes. The
  proposed cut to Favorite, Options and LB/RB is not built, and it disagrees with the
  later rule that Options and the shoulders get no hint.
- The platform line lost its pill with the Journal layout and draws at supporting
  strength.

In-game dashboard.

- Device levels are read when the section opens. A change made with the hardware keys
  while it is open does not move the slider.
- `VolumeController.getVolume().secondary` and `BrightnessController.getBrightness().secondary`
  are always null. The second-screen levels come from `secondaryVolume()` and
  `secondaryBrightness()`.
- The art scrim is a black wash from a local constant, not `Scrim`.
- Manual and Guide readers, the achievement list and comments pane, and the Quit prompt
  are the shared components as their own cycles left them.

Views that stay as shipped.

- The app dock keeps the frosted bar (`frostedSurface`) and ring focus on app icons.
- The Screen Layout map's role picker is a `Modal` with rows on the focus fill. Its cards
  keep the list-row focus indicator.
- `HomeLayoutPreview` and the library cover wall were not touched.
- The cover collage, Play Time, Storage, saves, setup and media playback views changed
  type and fills only. Their layouts are as shipped.
- Social still publishes nothing to the presentation screen, and notices still show there
  only when the default display hosts it.

Strings.

- The five `dual_dashboard_rail_device` and `dual_dashboard_device_` keys hold their
  English text in all eight locales.

## From the smaller screens cycle

Resume, Apps and part of the L3 menu were rebuilt in place, Manage Pins was removed and
streaming took two of its three fixes. Nothing here has run on a device or through a
build. What it left behind.

Resume (`ui/screens/running/`, built from `boards/ResumeWide.dc.html`).

- Close is the top face button with its hint in the right corner, as the board draws it.
  Its d-pad path is the Options menu (Select, a held Confirm or a long press), which
  lists Switch To, Move to Display, Close and Close All. No button on the card closes it.
- Focus opens on the game in front only where a play session is still live, which is
  the overlay over a game. Opened inside Argosy with no live session it opens on the
  first card. `RunningApp` carries no "last in front" mark.
- The focus ring on the focused card is kept. The question is OPEN in
  `screens-resume-apps.md`.
- The Options menu's Close rows are red for an app as well as a game, as the shipped menu
  drew them.
- The player card and its panel are untouched.

Apps (`ui/screens/apps/`, built from `boards/AppsWide.dc.html`).

- An app the player hid before this cycle shows again on the Apps page and in the dock
  drawer. Hide is gone from the Home dock menu, the presentation dock menu and
  `AppShortcutActions`. The `hidden_apps` key is still declared and backed up, and nothing
  reads or writes it.
- Group membership is stored as exceptions to what an app declares: `game_apps` and
  `non_game_apps`, both in the settings backup.
- The header buttons are reached with Up from the top row and land on Reorder. Reorder
  lifts the app the grid last focused.
- A lifted tile draws the same fill as a focused one.
- The System Apps list is a modal of rows with a check. A system app added there joins
  the group it declares.
- Unused in every locale after the rebuild: `library_apps_title_hidden`,
  `library_apps_hint_open`, `library_apps_hint_back`, `library_apps_hint_swap_screens`,
  `library_apps_hint_open_hold_options`, `library_apps_hint_options`,
  `library_apps_hint_options_hold_swap_screens`, `library_apps_hint_show_apps` and
  `library_apps_hint_show_hidden`, `library_apps_menu_show` and `library_apps_menu_hide`.
- The seven `library_apps_` keys added here hold their English text in all eight locales.
- The icon and tile sizes are `components.appsGrid` in `tokens.json`.

L3 menu (`ui/quickmenu/`, built from `boards/L3MostPlayedWide.dc.html`,
`L3RandomWide.dc.html` and `L3FavoritesWide.dc.html`).

- Built: every form (landscape, the dual-screen panel, the phone sheet) is a takeover on
  the shared `Overlay`, and the private blur left `ArgosyApp.kt`. The top tab strip fills
  the selected tab, takes focus with Up from a section and changes section on Left and
  Right. The Ranked By, Sort and Platform enums are a pill or a value with a down chevron
  through `enumForm`. Random's row is Roll Again then the main action, right-aligned,
  and focus opens on the main action.
- A game takes the standard buttons: Confirm follows the player's setting through
  `gamePressAction`, a gamepad hold runs the other one, and Select, a remote hold or a
  long press open Options. On Random the main action is its own button and a gamepad
  hold opens Details. X and Y do nothing; Favorite, Details and Not Interested are
  Options rows.
- The list pane has no art behind it, no chips and no buttons: a fact line, the title,
  the cover, the three numbers with rules between them, the weekly bars and the busiest
  week. It is read-only. The presentation screen's large form keeps its art and its tap.
- The board draws a Details and a main action button in the pane. They are not built:
  the pane is read-only by ruling.
- The Most Played pane's Total is the focused row's own figure for the selected range. The
  sessions, last played, weekly bars and busiest week still come from the sessions this
  device recorded, so they can add up to less than an All Time total that RomM supplied.
  Under Last 30 Days the label still reads Total.
- The weekly bars are 110 units tall, the board's figure (`quickMenu.playStripHeightDp`).
- List rows carry the rank, cover, name, bar and time on the type steps. Covers take
  the shared lift.
- The phone sheet's bottom tab strip takes no d-pad focus.
- Options has no Add to Collection row. The quick menu's view model and
  `GameActionsDelegate` hold no collection calls, so hosting the modal needs new ones.
- The Recent hero card on the phone sheet and the Top New tile captions keep their
  Material type.
- The takeover does not mark modal presence, so R3 still swaps it for the quick panel. A
  picker or the Options menu opened over it therefore samples the screen behind the menu
  for its glass. Check it on a device.
- The Favorites and Top New line under the strip shows the name, platform and year. The
  board's "not downloaded" and size are not drawn; the quick menu's game model has no
  size.
- The Sort enum keeps its four shipped options, where the board draws three, so it is a
  list by the width rule. Ranked By is a pill in English at the wide budget; the board
  draws it as a list. The longest translation was not measured.
- `quickMenu.sheetHeightRatio` and `quickMenu.sheetScrimAlpha` have no reader left.
  `ui_quick_menu_hint_favorite`, `_hint_unfavorite`, `_top_new_hint_not_interested`,
  `_top_new_hint_restore`, `_favorites_hint_remove`, `_favorites_hint_restore`,
  `_recent_hint_details`, `_random_hint_details`, the `_random_action_details`,
  `_random_action_favorite` and `_random_action_favorited` labels and the pane's eyebrow
  keys are unused in every locale.

Game search (`ui/screens/search/GameSearchView.kt`, built from
`boards/L3SearchWide.dc.html`, hosted by the Search screen and the L3 menu's Search tab).
Not compiled and not yet on a device.

- One view on the shared games view: the field with the count, the recent searches as one
  row of chips, covers five across with the title and platform under each, and the
  read-only pane with the cover. The Search screen types into it; the Search tab's field
  still opens the Search screen, where the keyboard is.
- The board draws no landing. Built: the recent searches as a row of chips under the
  field, and the recently played (Search screen) or recently added (Search tab) games as
  the grid under a group header.
- On the Search tab a focused recent search shows its query in the field, its count and
  its results as covers. Those covers take a tap and no focus; Confirm on the chip opens
  the Search screen with the query, where they do.
- A game takes the standard buttons on both hosts. On the Search screen Play goes through
  Game Details, as the L3 menu's Play does, and Options is the short set (Play or
  Download, Details, Favorite).
- The pane draws no Details or main action button: it is read-only by ruling. It has no
  panel fill and takes the games view's width, where the board draws a filled 488 pane.
- A cover's focus is the Box Art frame, where the board draws a fill behind the tile.
- The count reads "N results" on the Search screen and "N games" on the Search tab, each
  from its own shipped key. The board reads "N games".
- Without the pane (a phone in portrait, the dual-screen panel, the narrow L3 menu) the
  grid takes as many covers as fit.
- The control screen of a dual-screen Search keeps its shipped field and history list.
- `SearchViewModel` no longer holds the media half it stopped using. Unused in every
  locale: `library_search_placeholder_games_and_media`, `library_search_heading_games`,
  `library_search_heading_media`, `library_search_result_kind_series`,
  `library_search_result_kind_movie` and the plural `ui_quick_menu_search_results_heading`.
- Sizes are `components.gameSearch` and three keys added to `components.gamesView` in
  `tokens.json`.

Setup and first run (`ui/screens/setup/`), ported as far as the shared components need.

- Type is on the `LocalArgosyType` steps. The 13-unit sans lines sit on Caption at 12,
  since the Fact step is mono; row titles and field values keep their size on a weight
  copy of Body and Row (`SetupType.kt`).
- `SetupChoiceRow` and `SetupStepCard` draw through `rowFrameModifier`, so their padding
  and disabled strength are the row frame's.
- Focus is a fill on every setup row by code reading. The device check is still owed.

Collection detail and the category screen.

- Their headers are `GameSetHeader`: the back button, the name on the screen-title step,
  the game count as a fact line and Search as an icon button. Neither button takes
  gamepad focus; B and the filter button reach the same things.
- The download-all progress is a `Modal`. It lost its download icon.
- Their corner hints, their options modal and their touch-only jump list are as shipped.
- `VirtualBrowserScreen` and its view model were left alone: `Screen.VirtualBrowser` has
  no caller, and `RouteRestore.kt` alone puts the route on a back stack.

QuayPass Check-In (`ui/screens/quaypass/`, built from `boards/CheckInWide.dc.html`).

- Three cards across with fill focus, the last game's cover on each, the relationship
  as a state word, and a Greeting header button reached with Up from the top row.
  Nothing it sends changed.
- A traveler with no relationship shows the username line, or nothing, where the board
  draws "Traveler". No such string exists.
- The header status lines keep their shipped wording. The rewrite as states is not done.
- The meet line shows the shipped full date and time, where the board draws a relative
  one.
- `quaypass_checkin_card_last_played`, `quaypass_checkin_footer_back` and
  `quaypass_checkin_footer_scroll` are no longer read by the screen and were not checked
  for other readers.
- Sizes are `components.checkIn` in `tokens.json`.

Streaming.

- All three fixes are in, and the five reworded strings match in all eight locales. The
  translations were written without a native review.

Removed.

- Manage Pins. `ManagePinsScreen.kt` and `ManagePinsViewModel.kt` under
  `ui/screens/settings/` are empty and are to be deleted. Nothing navigated to the route.
  The strings under the `ManagePinsScreen` heading in `strings_settings_shell.xml` were
  not removed and not checked for other readers.

## From the media cycle

Built from `screens-media.md` and the six media boards. Nothing here has been compiled,
run or seen on a device, and nothing was checked against a Jellyfin server.

Departures from a board.

- Shows: the focused window's top text is the show's name and season count from the
  shared Columns strip, where the board draws "Continue". The band's fact line has no
  episode count, since only the open season's episodes are stored.
- Shows: columns are the full-height Home columns with faded ends, where the board draws
  framed doors 356 units tall.
- Library tabs are as wide as their labels in a scrolling strip, where the board splits
  620 units equally.
- Media detail: the title is the Hero step (40), where the board draws 60. A film's
  download line has no file size.
- The series name over the library lead and the watched check keep to the colour rules:
  the name is secondary text, where the board draws it in the accent.
- Refresh has no header button. It is the last row of Options in the library.

Choices made where the skill is PROPOSED or silent.

- More Like This: Confirm opens the title, as Related does on Game Details. The media
  rule "Confirm plays on every grid" was not applied inside a detail page.
- LB and RB step the detail rail. Walking to the previous and next title of the library
  is gone, by the Game Details ruling.
- Start Over is a row in a title's Options. Long-press on Play no longer raises the
  resume prompt.
- Removing a media download is not drawn as danger, by the rule that time loss covers
  game files only.
- A show column is labelled with `HomeColumnLabel.Platform` carrying the show's title.
  The label type has no case for a show.

Not built.

- The Up Next shelves read what Home's sync stored. The library makes no Continue
  Watching or Next Up request of its own.
- Search opens the app's search screen. It is not scoped to media.
- The download prompt, the episode chooser and the resume prompt took the type steps
  only. They are not on the `Modal` chrome.
- The video player took the type steps only. Its transport bar, scrim and layout are as
  shipped.
- The dual-screen media panel (`ui/dualscreen/media/`) draws the rebuilt episode row and
  season tabs and was not otherwise touched.
- Unused after the rebuild and not removed: the strings `media_library_heading`,
  `media_library_footer_*`, `media_detail_footer_options`, `_episode_watched`,
  `_episode_unwatched`, `_back`, `media_detail_confirm_*`, `media_detail_rail_heading_*`,
  `media_rail_play_resume`, `media_rail_download_progress`, `_with_note`,
  `media_rail_watched`, `_mark_watched`, `_seasons`; the tokens `mediaMenuWidthPct`,
  `mediaSimilarTile*`, `mediaEpisodeRowHeight`, `mediaSeasonTabHeight` and the
  `mediaBackdrop` scrim, surface and request values; and `MediaSiblingsDelegate`, which
  is still constructed.
- Files emptied to their package line, to delete: `MediaDetailMenu.kt`,
  `MediaDetailHeader.kt`, `MediaSimilarRail.kt` and `MediaLibraryTabs.kt` under
  `ui/screens/media/components/`.
- `GameDetailLayout.kt` keeps its section `when` at the old indent after the frame moved
  to `ui/detail/`.

## From the Social cycle

Social's four tabs, the user profile, the post page, Create Post and the doodle editor were
rebuilt in place from the boards (`boards/Social*.dc.html`, `boards/DoodleEditor*.dc.html`).
Presentation and input only: nothing sent to the social server changed. Nothing here has
run on a device or against a signed-in account. What it left behind.

Not built.

- Friends peek, This Week. A friend carries no one-week play window, so the peek stops at
  the active game. The fact line under the name (hours, games, friends) is also absent: a
  friend row carries no profile totals.
- Friends list, last-online time. An offline row says Offline.
- Profile posts come from the feed already loaded, filtered by the person. A post the feed
  has not paged in is missing. A per-person feed request would replace the shared feed
  list, so none is sent. PROPOSED, not ruled.
- Post page: the reviewer's play time, and a review post kind. The feed has only the rated
  post.
- Create Post: the tagged game's colour on the art side, and Last Played and the platform
  on the game tile. Create Post holds a cover path and a title for the game, no colours.
- Doodle editor: the selected colour's name under the grid. Sixteen names in nine locales
  were not written. Zoom stays on R3 with a fact line for the level; where it lives is OPEN.
- The review editor (`ui/screens/gamedetail/components/ReviewEditorContent.kt`) was not
  touched. Its body is still off the shared text field and delete (Y) still has no control.
- The quick panel's friends page and its modals other than Add Friend.

Rulings it could not settle.

- A chosen rail item, tool or tab takes a neutral dot or fill, and the dot turns accent only
  under focus. The boards draw the dot and the unread badge in the accent at rest; the
  accent-belongs-to-focus ruling (`motion.md`) is later. PROPOSED reading.
- Profile's Edit Avatar and Settings sit side by side. The board stacks them; stacked
  buttons were rejected (`content-general.md`).
- Like is a corner hint on the Feed, as the board draws, and a focusable control with its
  glyph on the post page, since the d-pad must reach it somewhere.
- Request rows carry Accept and Decline on the row, as the board draws. Confirm or Right
  on the row moves focus onto them.
- Mark All Read is a header button on X, where the board draws a corner hint on the left
  face button. The shipped button was Y.
- With a doodle on Create Post, Confirm opens the editor on that doodle. Clear Canvas then
  Done removes it from the post.
- On the canvas, Left at the first column and Right at the last leave for the side panels
  while no stroke is open, so the d-pad alone reaches every control.

Cleanup.

- Every key in `strings_social_screens.xml` holds its English text in all eight locales.
- Unused in every locale after the rebuild, not checked for other readers: the
  `social_eventdetail_desc_` keys and plurals, the `social_eventdetail_hint_` keys but
  `back`, the two `social_eventdetail_comments_header_` keys, `_no_comments_portrait` and
  `_likes_desc`, the `social_feed_hint_` keys but `like` and `unlike`,
  `social_feed_community_badge`, `social_feedcontent_header_title` and its event count
  plural, `social_feed_desc_discussion_truncated`, the `social_friends_hint_`,
  `social_friends_header_`, `social_friendcard_`, `social_netplaybadge_` and
  `social_presence_` keys, the `social_notifications_hint_` keys, the
  `social_profile_hint_` and `social_userprofile_hint_` keys but `back`,
  `social_userprofile_most_played_header`, `social_profiletab_most_played_header`, the
  `social_accountcard_member_since_` and friend count keys, the `social_relationship_`
  keys, `social_playtimechart_header` and `_peak`, the `social_playhours_` keys, the
  `social_startedplayingfooter_`, `social_feedeventcardfooter_` and `social_doodlecard_`
  keys, the `social_communitysearch_hint_` and `social_postgamepicker_hint_` keys,
  `social_posteditor_footer_` keys but `post`, `discard` and `back`, the
  `social_posteditor_doodle_remove_` keys, `social_posteditor_game_link_placeholder`, the
  `doodle_footer_` keys, the `doodle_game_picker_footer_` keys and the three
  `doodle_tool_selector_` descriptions.
- `PairingCodeInput` is a thin wrapper over `CodeEntryField` (`ui/primitives/`). Its two
  callers can call the primitive directly.
- `SocialViewModel.legacyLaunchNetplayJoin` is still unused and still in the file.

## From the 16:9 board comparison (2026-12-11)

Six differences between the built screens and their boards were corrected in code. Not
compiled, not run, and no screen has been put beside its board again.

- Counts group their thousands through `ui/common/GroupedCounts.kt`, which adds the
  grouping flag to a string's integer placeholders when it is formatted. It is called on
  the library sync rows and detail, the Collections tabs, shelves and the two set
  headers, every plural under `sections/Storage*.kt`, and the save count in the devices
  list. The resources still say `%d`. Writing `%,d` into the keys themselves, in all nine
  files each, would let the helper go; five `syncmonitor_` keys already do.
- Not grouped: the counted group headers on library sync and the save overview, the
  save overview's waiting, synced, conflict and playthrough counts, and "N more" devices.
  None is expected to reach a thousand.
- `tokens.json` changed (`quickMenu.playStripHeightDp`, 44 to 110) and the generated
  Kotlin was not regenerated in the same change. Run `node scripts/gen-tokens.mjs`.
- `playTimeChart.calendarLevels` was not checked for a reader left after `PlayCalendar`
  stopped reading it. `calendarRampFloor` is still read by the recap's month grid.

## From the foundation cycle

- Hard-coded font sizes remain outside the in-game stack; `OnScreenControls.kt` sizes its
  button letters from the control's size.
- 18 text styles with no family stay on the system font, 11 of them text fields.
- Literal `RoundedCornerShape` radii and hand-set text alphas. The Social cycle removed
  them from the files it rebuilt under `ui/screens/social/` and `ui/screens/doodle/`.
  `FriendCodeModal.kt` and `DoodleCanvas.kt` keep theirs, and the rest of the app has not
  been recounted since the 82 radii and about 230 alphas of the first count.
- `DisplayBadgeOverlay` does not receive the root scale.
- Box Art effect thickness is in raw pixels and does not follow the scale.
- The "Accent gradient" glow mode draws one colour and is still offered in Settings.
- The physical minimum for touch targets is not built.
