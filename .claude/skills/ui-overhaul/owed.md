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
  friend request buttons, the primary, favorite and more buttons of the game details
  action row, the frame picker arrows and the touch editor toolbar.
- The confirm modal draws a close, a check and an arrow for every caller, and a centred
  `Modal` draws a check on its A hint and a close on its B hint. A caller whose action
  has its own icon passes `confirmIcon` or `neutralIcon`; most callers have not been
  checked against the icon table.
- Reset to default draws `SettingsBackupRestore` on buttons. The rows that reset
  (Theme fonts, the playlist order option) still draw `RestartAlt`, which means restart.
- The BGM playlist manager's Add row is a hand-built button.
- Select hints that say "Options" or "Quick menu" are still registered on Apps,
  CollectionDetail, VirtualCategory, Library, Music, MusicStats and Social.

Overlays.

- Six overlays draw their own scrim and panel: `DriverVersionPickerModal`,
  `PlatformFiltersModal`, `RegionPickerPopup`, `SyncFiltersModal`, the settings
  `VariantPickerModal`, `FullScreenPicker`.
- The in-game stack under `libretro/ui/` still uses raw Material `Surface`.
- The glass panel samples the backdrop layer, not the screen content, and the dim's
  slight blur and the glass saturation are not built.
- No overlay uses the Takeover tier yet.

Cleanup.

- String resources for removed hints are still in every locale. Only the three unused
  `ui_direction_ring_` keys are gone. About 750 keys named `footer` or `hint`, and the
  shoulder and trigger action keys, have not been checked for references.
- `code-quality`, `menu-patterns`, `design-tokens` and
  `design-handoff/CONTROL-FOUNDATIONS.md` still teach removed names.

## From the Options menu cycle

One game Options menu (`ui/gameoptions/`) now serves Home, the Library, the L3 menu and
Game Details. What it left behind.

- Home Settings, the last Options row on Home, is not built. Nothing opens a layout's
  choices over the live screen yet. Edit Home sits in that place on the custom grid.
- The Library's Options menu has no Filter and no Library Settings row.
- The Library does not read the Confirm setting. Confirm opens Details there, so its
  Options menu always opens on the play row.
- The L3 menu's Options has no Add to Collection row. Its view model has no collection
  modal to open.
- Game Details still draws Move to Display and Close Game in its left list as well as in
  Options, and its Options has no Sync Saves, Visible to Friends, Per-Game Settings or
  Start Options row. They move when Game Details is rebuilt.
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

## From the foundation cycle

- 25 hard-coded font sizes, 12 below the floor of 12: `SpeedrunPanel.kt`,
  `NetplayOverlays.kt`, `TouchLayoutEditor.kt` and others.
- 18 text styles with no family stay on the system font, 11 of them text fields.
- 82 literal `RoundedCornerShape` radii, mostly Doodle and Social.
- About 230 hand-set text alphas.
- `DisplayBadgeOverlay` and one Material `DropdownMenu` do not receive the root scale.
- Box Art effect thickness is in raw pixels and does not follow the scale.
- Storage charts drew two segments in the two accents. They need distinct chart colours.
- The "Accent gradient" glow mode draws one colour and is still offered in Settings.
- The physical minimum for touch targets is not built.
