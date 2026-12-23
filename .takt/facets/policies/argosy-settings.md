# Argosy settings policy

Select for changes to preferences, DataStore keys, settings sections or settings routers.
Source: `docs/rules/settings.md`. All rules are blocking.

## A setting works end to end

- A new or changed setting has its key, default and setter in the area repository under
  `data/preferences/`, its state field, its load in `SettingsInitRouter`, its delegate function, its
  row, and the code that acts on it. Trace the value to the code that reads it. A setting nothing
  reads is REJECT.
- A new key goes in the area repository, never `UserPreferencesRepository`, and is listed in
  `SettingsBackupKeys` or an exclusion in `SettingsBackupKeysTest`. A key tied to an account is also in
  `AccountScopedPreferenceKeys`.
- Enums are stored by name and read back with a default. Display names never live in `data/`.
- Hiding a setting on one kind of screen is REJECT, unless the PR names what that screen cannot do. A
  setting the device can never give permission for is hidden, as `docs/rules/devices.md` says.

## Sections and navigation

- A new section is a `SettingsSection` entry whose rows are one `SettingsSectionList`, drawn by
  `SettingsSectionPane`. It is connected in `SettingsSectionContent`, `SettingsSectionTitles`,
  `SettingsInputHandler`, `SettingsConfirmRouter` and `SettingsSearchRegistry`. A new section built from `SectionPaneLayout`,
  `LightSectionsInput` or its own `*SectionInput` file is REJECT. Those serve older sections.
- Rows read the `SettingsUiState` they are given and call the owning delegate. A new
  `SettingsViewModel` function that only forwards a call is REJECT.
- Navigation pushes and pops through `routePushSection`/`routePopSection`. A destination never
  declares its own parent.

## Rows

- A opens a list, flips a toggle, or starts editing a slider, stepper, pill or hue. Left and Right
  change a value only while it is being edited. A never changes a value by itself.
- Options and `indexOf` entries are stored literal tokens; only the label comes from a resource. A
  translated string inside `options` is REJECT.
