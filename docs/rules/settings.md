# Settings and preferences

## Settings pages

1. A settings page is one `SettingsSectionList`, drawn by `SettingsSectionPane`. Drawing, touch,
   gamepad and search all read that list, so each row is written once.
2. The row types are in `ui/screens/settings/menu/SettingsRows.kt`: Toggle, Choice, ListChoice,
   CheckList, Slider, Hue, Link, Action, StatusAction and Custom. Use Custom only when none of the
   others fits. A run of on/off switches about one thing is a single CheckList. An action that can be
   turned off, busy or dangerous is a StatusAction.
3. Rows read the state they're given and call the delegate that owns the setting. Don't add functions
   to `SettingsViewModel` that only pass a call along.
4. A new page is a `SettingsSection` entry, connected in `SettingsSectionContent`,
   `SettingsSectionTitles`, `SettingsInputHandler`, `SettingsConfirmRouter` and
   `SettingsSearchRegistry`.
5. Open a page with `routePushSection`. A page never names the page it came from.
6. Some older pages don't use a list yet. Follow their pattern for a small fix, and never copy it for a
   new page.
7. A subtitle says something the label and value don't. Otherwise leave it out.
8. Don't hide a setting on one kind of screen because it's missing there. Add it there, or say in the
   pull request what that screen can't do.

`LibrarySection.kt` is a good example to follow.

## Storing a preference

9. A preference belongs to the repository for its area under `data/preferences/`, never
   `UserPreferencesRepository`. Group related fields into one class.
10. Store an enum by its name and read it back with a default. Never store or compare the text shown on
    screen.
11. Every new key is listed in `SettingsBackupKeys`, or a test fails. A key that belongs to an account
    also goes in `AccountScopedPreferenceKeys`. A password, token or key the player signs in with also
    goes in `SecretPreferencesStore.KEYS`, which encrypts it. In a database column, use `StoredSecret`.
12. The more specific setting wins: game, then platform, then the general one. Use the lookup that
    already exists for that setting.

## Adding a setting

Go through all of these. A setting that nothing reads isn't finished.

1. The key, default and setter in the area's repository
2. The backup entry
3. The field in the settings state, loaded in `SettingsInitRouter`
4. The delegate function
5. The row and its text
6. The place in the app that uses it

## Proof

The setting changes what it's meant to change, it's still set after a restart, and it works by gamepad
and touch.
