# Owed

Work the build has left behind on purpose, with the cycle that created it. Each line is
removed in the change that settles it. The build is not finished while this file has
entries.

## Seen on a device (Nova, 4:3, 2026-12-11)

Faults seen in screenshots of the built screens. Each is confirmed on the device, not
inferred.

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
  fallback and media detail, has no row left, and `setBackgroundBlur` has no caller.
- Enum, multi-select and direction pickers: title and padding come from the modal chrome.
- Filter drawer: Clear All is a row under the categories while any filter is on.

## From the shared components cycle

Actions that lost their only on-screen guide when the footer bar went. Each needs a
control on its screen, built when that screen is rebuilt.

- Custom Shaders: remove shader (X). Settings rows: reset (Y).
- Running apps: close (X), close all (Y).
- Doodle editor and Post editor: discard (B), post or done (Start).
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

- Three former triangle controls draw a stepper as a stopgap for an enum: the Choice
  card in `GridEditorChrome.kt`, the header in `QuickMenuLists.kt` and the platform row
  in `QuickMenuRandomContent.kt`.
- The Music screen's group-by control takes no gamepad focus, so its list form opens by
  touch only.
- `CyclePreference` callers that pass no options still cycle on a tap or Confirm: the
  speedrun panel width row (a number that wants a stepper), locked or single-choice core
  rows in Settings and the instant download threshold. In game, the Video tab's enum rows
  still cycle on a tap (`enablePicker = false` in `LibretroSettingsSection`).
- Quick panel: Right never reaches the rail from three rows whose controls wrap and have
  no last value. They are the accent hue slider, the music transport row and the music
  source buttons. Right on a music track row leaves the track list and does not go to
  the rail.
- Quick panel music tab: the Add Tracks row and its view (`screens-music.md`) are not
  built. The tab still shows the Playlists and Soundtracks buttons.

Buttons.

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
  near-opaque fill (`panelUnblurredFillAlpha`). Over another modal, and when the player
  picks the Solid material, it is opaque. Auto resolving to solid keeps the glass; that
  reading of "Solid wins" is PROPOSED. A `CanvasPopup` window (the enum, multi-select and
  direction pickers) samples its host's glass across windows; check it on a device.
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

Storage, not built.

- Music Storage. No view lists downloaded albums by source. The Music row still opens the
  Music settings. It needs a query for album sizes on the music library, which is a
  maintainer domain, and a new Settings section.
- The Steam & PC row's fact line does not name the store apps counted. The snapshot holds
  one total and no per-app figure.
- The Downloads screen has no header button that opens the download settings.
- Custom Shaders on Caches & System has no chevron. The custom shader manager's entry
  point from a Settings row was not found.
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
- Delete Records is a red header button with its glyph and a tap target. It acts on the
  focused game and takes no focus, so a remote has no path to it.
- The figure cards, the share bands, the mosaic and the list rows keep their Material
  type and fills (`ui/components/playtime/`, `PlayTimeCharts.kt`).
- The other screen shows nothing while the tab strip holds focus.
- The drill-down into one platform or one device is OPEN and not built.
- The X shortcut still refreshes from RomM and keeps its corner hint.

Monthly recap, not built.

- The card still draws on its own scrim and `OverlayPanel`, not on `Overlay`, so it takes
  no glass sample and no overlay dim.
- The "New" mark on a top game is still the share band's pill, not a state word.
- The most played game's cover and line are gone from the headline. The top three covers
  sit over the top games bar.
- Award lines (Mastered, Beaten) are still pills.
- The music block and the badge reveal row keep their Material type.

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
  `ui_monthly_recap_eyebrow`, `_hero_caption`, `_most_played`, the three `_stat_` labels
  and `ui_launch_recap_points`. The softcore tier label is read by `recapTierLabelRes` and
  no longer drawn.
- Tokens with no reader left: `playTimeChart.factsTrimRatio`, `playTimeChart.factsColumns`
  and `unlockRecap.calendarRingInsetDp`.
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
- Custom Shaders and the frame picker draw full screen with no rail and no title.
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

- In-game menu: rows carry no facts (slot, state count, achievement count), Reset and
  Quit do not sit apart under a rule, and the scrim does not lighten while a video
  setting holds focus. The two-column list is as shipped.
- In-game settings: Up from the first row goes to the tab strip, so Up no longer wraps to
  the last row. The Video tab's enum rows keep the value form with Left and Right.
- State manager: the action row is reached with Down from the last grid row, or Down in
  the carousel. The focused slot keeps its frame while the action row holds focus. Slot
  cards, the preview pane and the carousel keep their Material type and colours.
- Netplay prompts, the auto restore prompt and the disc menu now swallow a tap outside
  the panel. Before the port the tap fell through to the game.
- The speedrun panel's current split is marked by the accent label alone.
- Not ported, layout and look as shipped: the cheats screen and its dialogs apart from
  the version picker, the in-game netplay section, the achievements list, the documents
  reader, the quick load history strip, the status HUD, the RetroAchievements banner and
  the on-screen touch controls. The touch layout editor's four proposed fixes
  (`screens-standalone.md`) are not built.
- The frame picker and the shader chain keep their hint rows. Cheats reset (X) still has
  no control.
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

- No detail pane beside the list and no 4:3 detail modal. A conflict is still settled on
  its row with Keep Local, Keep Server and Skip. The toggle in a detail, the outcome on a
  short timeline and "Keep This Save" are not built.
- The access notice row takes no focus.
- The devices modal shows each device's last sync and save count. How far behind a
  device is has no data.
- Game rows still draw the shared `SaveStatusRow` and a last-write line. The one plain
  save state line ("Synced from Odin3, Nov 5") is not built.
- The verdict counts conflicts as "Conflicts: 2" to stay clear of plural forms.
- Unused in every locale after the rebuild: the `savesync_footer_` keys but `back`,
  `savesync_device_id_pill`, `savesync_device_client_versioned`, the three
  `savesync_device_server_` keys, `savesync_device_save_count_unit`,
  `savesync_other_devices_heading`, `savesync_other_device_meta` and the
  `savesync_force_check_title` and `_idle` keys.

Library sync (`ui/screens/syncmonitor/`).

- No detail pane, so no Enabled toggle and no covers arriving. A on a row still syncs it,
  or enables and syncs a disabled one, and the focused row carries that as its hint.
  Nothing on this screen disables a platform.
- The animated status icons are not built anywhere. Rows draw a still Material icon per
  state, and the syncing one turns.
- The hex wave does not draw behind a running sync.
- A row's "new" count is this run's added games, not "today". The updated and removed
  counts and the per-row downloaded and with-saves counts are no longer shown.
- Unused in every locale after the rebuild: `syncmonitor_row_summary`,
  `syncmonitor_row_excluded`, `syncmonitor_state_queued`, `syncmonitor_state_syncing`,
  the three `syncmonitor_badge_` keys and `syncmonitor_footer_sync_all`.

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
- The nineteen keys added for this cycle hold their English text in all eight locales.

## From the foundation cycle

- Hard-coded font sizes remain outside the in-game stack; `OnScreenControls.kt` sizes its
  button letters from the control's size.
- 18 text styles with no family stay on the system font, 11 of them text fields.
- 82 literal `RoundedCornerShape` radii, mostly Doodle and Social.
- About 230 hand-set text alphas.
- `DisplayBadgeOverlay` does not receive the root scale.
- Box Art effect thickness is in raw pixels and does not follow the scale.
- The "Accent gradient" glow mode draws one colour and is still offered in Settings.
- The physical minimum for touch targets is not built.
