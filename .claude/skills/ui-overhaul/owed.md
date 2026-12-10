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
- The grid editor's picker on the presentation screen is the first Takeover tier overlay.
  It is not checked on a device.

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
