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

- `toggleLeftRight` in `ui/screens/settings/sections/input/ToggleInput.kt` is an empty
  stub with 62 callers. Remove the calls and the file.
- Toggles still flip on Left and Right in `HomeLayoutSettingRows.kt`,
  `PresentationSection.kt`, `EmulatorOptionsDelegate.kt` and `InGameSettingsScreen.kt`.
- Seven former triangle controls draw a stepper as a stopgap: `GridEditorChrome.kt`,
  `QuickMenuLists.kt`, `QuickMenuRandomContent.kt`, `MusicScreen.kt`,
  `MusicStatsShelfViews.kt`, `StreamLaunchHost.kt`, `TouchLayoutEditorModal.kt`.
- Two menu-row copies remain: `MediaMenuRow` and `LaunchArgsOptionRow`.
- `OptionItem` lives under `ui/screens/gamedetail/components/` and is imported from
  shared components. Move it to `ui/primitives/`.
- A list-form enum reached through a segmented row opens its list by touch only.
- `CyclePreference` keeps unread `onPrev` and `isCustom` parameters, and callers that
  pass no options still cycle on Confirm.
- The quick panel's Right-to-rail rule is not built. The panel has no rail focus state.

Buttons.

- `ModalActionButton` is a wrapper with 31 callers in 9 files. Move them to
  `ActionButton` and delete it.
- About 17 single-purpose private buttons and 22 raw Material button call sites are
  not on `ActionButton` yet.
- No button passes an icon yet. Every drawn button carries an icon with its label.
- Select hints that say "Options" or "Quick menu" are still registered on Apps,
  CollectionDetail, VirtualCategory, Library, Music, MusicStats and Social.

Overlays.

- Nine overlays draw their own scrim and panel: `DriverVersionPickerModal`,
  `PlatformFiltersModal`, `RegionPickerPopup`, `SyncFiltersModal`, the settings
  `VariantPickerModal`, `FullScreenPicker`, `QuickSettingsPanel`, `MainDrawer`,
  `GameSelectOverlay`.
- The in-game stack under `libretro/ui/` still uses raw Material `Surface`.
- The glass panel samples the backdrop layer, not the screen content, and the dim's
  slight blur and the glass saturation are not built.
- No overlay uses the Rich or Takeover tier yet.

Cleanup.

- String resources for removed hints are still in every locale.
- `code-quality`, `menu-patterns`, `design-tokens` and
  `design-handoff/CONTROL-FOUNDATIONS.md` still teach removed names.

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
