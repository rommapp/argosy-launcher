# Custom Emulator Definitions

Argosy loads user-defined emulator profiles from:

```
<external storage>/Argosy/emulators/*.json
<external storage>/Argosy/emulators/*.jsonc
```

A `.jsonc` file may hold `//` line comments, `/* */` block comments and trailing commas before
`}` or `]`, as VS Code's JSON with Comments does. Argosy reads `.json` files the same way.

Argosy reads the folder when it starts, when Settings opens, when **Settings > Platforms >
Custom Emulators > Reload** runs, and after the app picker writes a template. It needs the
**All files access** (Manage Storage) permission to read the folder; without it the folder
looks empty.

**Settings > Platforms > Custom Emulators** lists every file in the folder with its status:
the emulators it loaded, or each error with the file, the JSON field and the reason. An error
that names a platform also shows on that platform's **Storage & Sync** page.

The JSON Schema in [`custom-emulator.schema.json`](custom-emulator.schema.json) describes the
format. Point an editor at it to get completion and checks while writing a file:

```json
{
  "$schema": "https://raw.githubusercontent.com/rommapp/argosy-launcher/main/docs/custom-emulator.schema.json",
  "schemaVersion": "3.8.0",
  "id": "custom-wiiu-fractal"
}
```

Argosy ignores `$schema`. The in-app check is the authority; the schema cannot express every
rule below (built-in ids and packages change between releases).

## Schema Version

`schemaVersion` is either the integer `1`, the original format, or the Argosy release a file
needs, written as a version string such as `"3.8.0"` or `"3.8.0-beta.2"`. A file loads when its
release is no newer than the running app; a newer one gets an error naming the app's version.
A file the app picker writes carries the version of the app that wrote it. A file that uses a
field added after the original format should name the release that added it, so an older app
refuses the whole file instead of reading part of it.

## Creating a Template In-App

1. Open **Settings > Platforms > [Platform] > Emulator > Other app...**, or **Game Details >
   Emulator > Other app...** for one game.
2. Check **Save as a custom emulator** at the top of the app picker.
3. Select the installed emulator app.

Argosy writes `<id>.json` under `Argosy/emulators/`, selects the emulator, and shows a notice
with the relative file path. A template is written to a temporary file first and replaces the
target only once complete. User-picked **Save Path** and **State Path** overrides are stored in
Argosy's `emulator_save_config` table; paths in the JSON are fallback defaults.

## What a User File May Do

Files in shared storage can only **add** emulators. Argosy refuses, with an error per rule:

- An `id` that does not start with `custom-`, or that matches a built-in emulator id, a built-in
  save or state config key (for example `retroarch_psp`, `dolphin_wii`, `pokedaisy_3ds`), a Sigil
  layout key, any `<builtinId>_<platform>` shape, any `<familyBaseId>_` prefix, or an `adhoc_`
  prefix.
- A `packageName` a built-in emulator, built-in family or built-in save package prefix owns.
- A `packagePatterns` entry (or family pattern) without two fixed leading name parts (`*` and
  `org.*` are refused), or one that overlaps a built-in package, family pattern or save package
  prefix. Custom families and patterns are consulted after every built-in one.
- A save, state or BIOS path containing `..`, or outside `{extStorage}/...`, `{anyStorage}/...`
  or `/storage/...`. Inside `Android/data/` only the emulator's own folder is allowed (write it
  as `{package}`). Paths into `/data`, Argosy's own folders, or another app's data are refused.
- The `xbox_udata` save handler, which needs root and a built-in emulator.
- A save handler on a platform it does not serve (see the table below).
- A non-empty `preferredFor`, which only Argosy's own definitions may set.
- A template name that does not follow the `id` rules.
- The same `id` in two files: the first file in name order keeps it, the second gets an error
  naming both files.
- A file over 256 KiB, or a `schemaVersion` that is neither the integer `1` nor a release no
  newer than the running app.

## File Layout

- Individual files (one emulator per file) or bundle files (`{ "schemaVersion": "3.8.0", "emulators": [ ... ] }`, optional `families` and `templates`) are both supported.
- Files load in filename order. A bad file or entry is skipped; the others still load.
- A syntax error names the file, and the log names its `line:column`.

## Schema Fields

| Field | Required | Notes |
| --- | --- | --- |
| `schemaVersion` | Yes | The integer `1`, or a release version string (see **Schema Version**). |
| `id` | Yes | `^custom-[a-z0-9_-]+$`, at most 50 characters. |
| `displayName` | Yes | Label shown in emulator pickers (1-64 chars). |
| `platforms` | Yes | Non-empty array of canonical platform slugs (e.g. `["wiiu"]`, `["gc", "wii"]`). A singular `platform` string is accepted in place of the array. |
| `packageName` | Yes | Android `applicationId`, not owned by a built-in emulator. |
| `packagePatterns` | No | Wildcard patterns (e.g. `["org.fractal.emu.*"]`) matching forks/nightlies; two fixed leading name parts. |
| `drawsBothScreens` | No | Boolean for dual-screen emulators (default `false`). |
| `downloadUrl` | No | Optional URL shown in Downloadable when the APK is not installed. |
| `releaseSource` | No | Update check. `type` is `github` (`repo`), `gitea` (`baseUrl`, `repo`), `gitlab` (`baseUrl`, `projectPath`), or `release_feed` (`latestUrl`). |
| `launch` | No | `type` (`file_uri`, `custom` (default), `custom_scheme`, `retroarch`, `vita3k`, `peanuts`, `scummvm`), `action` (default `ACTION_VIEW`), `activity`, `uriType` (`file_provider` \| `document_uri` \| `file_path`), `mimeType`, `extraRomKey`, `extraRomAsString`, `launchMethod` (`intent` \| `shell`), `extras` (string/bool map). `custom_scheme` requires `scheme` and `authority`, and accepts `pathPrefix`. |
| `saves` | No | `handler`, optional `defaultRelativePath` / `defaultPaths` (supports `{extStorage}`, `{anyStorage}`, `{package}`), `extensions` (for `sram_file` and `n64_gamedata`), `savesBesideRom`, `sync`. |
| `platformSaves` | No | Optional map of `platformSlug -> saves` for multi-platform emulators. |
| `states` | No | Optional flat-directory save-state config: `handler` (`none`, `retroarch_state`, `drastic_dss`, `melonds_mln`, `pizzaboy_state`, `ppsspp_ppst`, `duckstation_sav`, `azahar_cst`, `custom`), plus `pattern` (`suffix_number` \| `name_and_slot` \| `serial_and_slot`), `extension`, `separator`, `autoSlotSuffix`, `maxSlots`, `sync`, optional `defaultRelativePath`/`defaultPaths` (same path rules as `saves`). The `custom` handler needs `pattern`, needs `separator` unless the pattern is `suffix_number`, and needs `extension` unless `sync` is `false`. |
| `bios` | No | Where the emulator reads BIOS files (see **BIOS**). |
| `preferredFor` | No | Argosy's own definitions only (see **Recommendation Order**). A user file may only leave it out or empty. |
| `match` | No | `{ "activity": "<fully qualified activity class>", "version": "<pattern>" }`, either or both. Claims the installed app for this definition only when its rules hold (see **Package Matching**). |
| `extends` | No | Bundle files only. The name of a template, or of another emulator in the same file, to lay this entry over (see **Templates** and **Forks**). |
| `templates` | No | Bundle files only, at the root. See **Templates**. |
| `families` | No | Bundle files only. Each entry needs `baseId` (same rules as `id`), `displayNamePrefix`, `packagePatterns`, and `platforms` (or `platform`). Optional: `drawsBothScreens`, `downloadUrl`, `launch`, `extends` (a template or an emulator, see **Families**). |

### `sync`

`saves`, each `platformSaves` entry and `states` take `sync`, a boolean that defaults to `true`.
With `sync` set to `false`, Argosy knows where the emulator keeps those files but never syncs
them.

### Templates

A template holds values shared by several builds when none of them is the original. When one
build is the original and the others fork it, have the forks extend that emulator instead (see
**Forks**).

A bundle file may hold a root `templates` object that maps a template name to a partial
emulator. A template name follows the same rules as an `id`, so in a user file it starts with
`custom-`. An emulator or family names one with `"extends": "<name>"`, and the entry is laid
over the template: nested objects merge key by key, while arrays and other values in the entry
replace the template's. A template cannot extend another template. When a template and an
emulator in the same file share a name, `extends` names the template. A file whose `templates`
is malformed, or an entry that extends a name the file does not define, gets an invalid template
error.

An emulator that takes `saves` and `platformSaves` from its template, declaring neither itself,
shares the template's save settings: every build extending the same template reads one save
config, named after the template. An emulator that declares either field keeps its own. A
family that extends a template with saves maps every package its `packagePatterns` match to
that template's save config.

```jsonc
{
  "schemaVersion": "3.8.0",
  "templates": {
    "custom-fractal": {
      "platforms": ["wiiu"],
      "launch": { "activity": "dev.dfd.fractal.emulation.EmulationActivity" },
      "saves": {
        "handler": "wiiu_mlc",
        "defaultPaths": ["{extStorage}/Android/data/{package}/files/mlc01/usr/save/00050000"]
      }
    }
  },
  "emulators": [
    { "id": "custom-fractal", "extends": "custom-fractal", "displayName": "Fractal", "packageName": "dev.dfd.fractal" },
    { "id": "custom-fractal-nightly", "extends": "custom-fractal", "displayName": "Fractal Nightly", "packageName": "dev.dfd.fractal.nightly" }
  ]
}
```

### Forks

`extends` may also name another emulator in the same bundle file. The fork takes only what
describes how its base runs: `platforms`, `launch`, `saves`, `platformSaves`, `states`, `bios`
and `drawsBothScreens`. Everything else, its identity, download link and recommendation
settings included, the fork declares itself or goes without. Nested objects merge key by key, so
a fork can override one key, such as `launch.launchMethod`, and keep the rest of its base's
`launch`. A key set to `null` removes what the fork would inherit for that key; the same holds
for an entry laid over a template.

A fork may extend another fork; the chain resolves to the emulator at its root. A fork that
declares neither `saves` nor `platformSaves` shares its base's save config, and with it the
base's save settings. A fork that declares either reads its own save folders. An `extends` that
names neither a template nor an emulator in the file, or a chain that leads back to an entry
already in it, fails that entry with an invalid template error.

Every build of one emulator keeps its save records under the root emulator and labels its saves
on the RomM server with the root's id, so a save written by one build is found by the others.
Fork only builds that write compatible saves.

```jsonc
{
  "schemaVersion": "3.8.0",
  "emulators": [
    {
      "id": "custom-fractal",
      "displayName": "Fractal",
      "platforms": ["wiiu"],
      "packageName": "dev.dfd.fractal",
      "launch": { "activity": "dev.dfd.fractal.emulation.EmulationActivity", "launchMethod": "shell" },
      "saves": {
        "handler": "wiiu_mlc",
        "defaultPaths": ["{extStorage}/Android/data/{package}/files/mlc01/usr/save/00050000"]
      }
    },
    {
      "id": "custom-fractal-handheld",
      "extends": "custom-fractal",
      "displayName": "Fractal (Handheld)",
      "packageName": "dev.dfd.fractal.handheld",
      "launch": { "launchMethod": "intent" }
    }
  ]
}
```

### Families

A family may extend an emulator as well as a template. Every package its `packagePatterns`
match then shares that emulator's save config. When the patterns of several families match one
package, the family whose matching pattern has the longest fixed part before the first `*` wins,
so a fork's own family claims its builds over the family of the emulator it forked from.

### Package Matching

Some forks ship under another app's package name, so several definitions can name the same
`packageName`. Give such a definition a `match` with one or both rules:

- `activity`: the fully qualified class name of an activity only that build declares.
- `version`: a regular expression the build's version name contains a match for, such as
  `"-vanilla$"`.

A definition with a `match` claims the installed app only when every rule it gives holds, and a
claiming definition wins over one without a `match`. When no definition for the package claims
the app and none lacks a `match`, the app falls to a family whose `packagePatterns` match it.
A `match` that is not an object or gives neither rule fails with the detail `match`; an
`activity` that is not a dotted class name with `match.activity`; a `version` that is not a valid
regular expression with `match.version`.

### BIOS

`bios` tells Argosy where the emulator reads BIOS files.

| Field | Required | Notes |
| --- | --- | --- |
| `defaultPaths` | Yes | Non-empty array of folders, with the same path tokens and, in user files, the same path rules as `saves`. |
| `platforms` | No | Non-empty array of the emulator's own `platforms` that the BIOS files serve. Defaults to all of them. |
| `fileNameOverrides` | No | Object mapping a BIOS file name to the name the emulator expects it under. |

A malformed `bios` gets an invalid BIOS error. A path outside the allowed roots gets the same
path error as a save path.

### Recommendation Order

For each platform, Argosy recommends emulators in this order: emulators whose `preferredFor`
names the platform, Argosy's built-in core where the platform has one, Argosy's own file-defined emulators in file order, then
the rest of Argosy's built-in list. `preferredFor` entries must be platforms the emulator
supports. A user file that sets a non-empty `preferredFor` gets an error.

### `saves.handler` Values

| Handler | Platforms |
| --- | --- |
| `none` | any |
| `sram_file` | `nes`, `snes`, `satellaview`, `n64`, `gb`, `gbc`, `vb`, `gba`, `pokemini`, `nds`, `dsi`, `sg1000`, `sms`, `genesis`, `32x`, `gg`, `lynx`, `tg16`, `supergrafx`, `ngp`, `ngpc`, `wonderswan`, `wsc` |
| `wiiu_mlc` | `wiiu` |
| `gc_gci` | `gc` |
| `wii_nand` | `wii` |
| `switch_yuzu`, `switch_ryujinx`, `switch_peanuts` | `switch`, `switch2` |
| `3ds_sdmc` | `3ds` |
| `ps2_memcard` | `ps2` |
| `psp_savedata` | `psp` |
| `ps3_savedata` | `ps3` |
| `vita_folder` | `vita` |
| `xbox360_content` | `xbox360` |
| `n64_gamedata` | `n64` |
| `dreamcast_vmu` | `dreamcast` |
| `xbox_udata`, `folder` | refused in user files |

## Built-in Definitions

For contributors. Some built-in emulators, Dolphin first, are defined in
[`app/src/main/assets/emulators.jsonc`](../app/src/main/assets/emulators.jsonc) rather than in
Kotlin. That file uses this same format, but it may use built-in ids, packages and patterns,
root-only handlers and any save path: none of the rules under **What a User File May Do** apply
to it. An entry there replaces the Kotlin entry with the same id (emulator, family by `baseId`,
save and state config, Sigil layout). User files treat every entry there as built-in.

Installed apps fetch this file from the `main` branch once a day. A copy that loads without an
error replaces the bundled one whole, so a change merged to `main` reaches released builds
without a release. A fetched copy whose `schemaVersion` names a release newer than the
installed app does not load, and the app keeps the copy it had. The copy bundled in the APK
always loads.

Any change that makes an older app read the file differently must set `schemaVersion` to the
release that ships the change: a new field, a new handler or a new meaning for an existing
value. Adding an emulator that uses only existing fields does not change `schemaVersion`.

Every emulator in the asset writes `"preferredFor": []`, or the platforms it should head, so
the recommendation order of each entry is visible in the file.

Group entries under a `// ---- Platform ----` comment per platform. `EmulatorRegistrySnapshotTest`
pins every registry answer the asset produces; a change to the asset re-records its golden file
with `ARGOSY_RECORD_GOLDEN=1`, and every changed line in that diff is reviewed.

## Examples

### Wii U (`wiiu_mlc`)

```json
{
  "$schema": "https://raw.githubusercontent.com/rommapp/argosy-launcher/main/docs/custom-emulator.schema.json",
  "schemaVersion": 1,
  "id": "custom-wiiu-fractal",
  "displayName": "Fractal",
  "platforms": ["wiiu"],
  "packageName": "dev.dfd.fractal",
  "packagePatterns": ["dev.dfd.fractal.*"],
  "launch": {
    "action": "android.intent.action.VIEW",
    "activity": "dev.dfd.fractal.emulation.EmulationActivity",
    "uriType": "file_provider"
  },
  "saves": {
    "handler": "wiiu_mlc",
    "defaultPaths": [
      "{extStorage}/Android/data/{package}/files/mlc01/usr/save/00050000",
      "{anyStorage}/Fractal/mlc01/usr/save/00050000"
    ]
  }
}
```

### 3DS Fork with Title-ID Save States (`azahar_cst`)

```json
{
  "schemaVersion": 1,
  "id": "custom-3ds-azahar-rf",
  "displayName": "Azahar RF",
  "platforms": ["3ds"],
  "packageName": "io.example.azahar.rf",
  "launch": {
    "action": "android.intent.action.MAIN",
    "activity": "org.citra.citra_emu.activities.EmulationActivity",
    "uriType": "file_path",
    "extraRomKey": "SelectedGame"
  },
  "saves": { "handler": "3ds_sdmc" },
  "states": { "handler": "azahar_cst" }
}
```
