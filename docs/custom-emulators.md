# Custom Emulator Definitions

Argosy loads user-defined emulator profiles from:

```
<external storage>/Argosy/emulators/*.json
```

Profiles reload automatically when opening Platform Settings, Game Detail, or when resolving an uncached emulator.

## Creating a Template In-App

1. Open **Settings > Platforms > [Platform] > Emulator > Other app...**
2. Check **Save as custom emulator profile** at the top of the app picker.
3. Select the installed emulator app.

Argosy writes `<id>.json` under `Argosy/emulators/`, selects the emulator for the platform, and shows a confirmation notice with the file path. User-picked **Save Path** and **State Path** overrides are stored in Argosy's existing `emulator_save_config` table; paths in the JSON are optional fallback defaults.

## Precedence & File Layout

- Individual files (one emulator per file) or bundle files (`{ "schemaVersion": 1, "emulators": [ ... ] }`, optional `families`) are both supported.
- Bundle files load first (in filename order), followed by standalone files (in filename order), so an individual file always overrides a bundle entry with the same `id`.
- A user profile matching a built-in emulator's `id` overrides that built-in definition; delete the file to revert.
- A profile with a different `id` targeting a built-in emulator's `packageName` is rejected with a warning in **Storage & Sync**.

## Schema Fields (`schemaVersion: 1`)

| Field | Required | Notes |
| --- | --- | --- |
| `schemaVersion` | Yes | Must be `1`. |
| `id` | Yes | `^[a-z0-9][a-z0-9_-]{1,49}$`, must not start with `adhoc_`. |
| `displayName` | Yes | Label shown in emulator pickers (1-64 chars). |
| `platforms` | Yes | Non-empty array of canonical platform slugs (e.g. `["wiiu"]`, `["gc", "wii"]`). A singular `platform` string is accepted in place of the array. |
| `packageName` | Yes | Android `applicationId`. |
| `packagePatterns` | No | Wildcard patterns (e.g. `["org.fractal.emu.*"]`) matching forks/nightlies. |
| `drawsBothScreens` | No | Boolean for dual-screen emulators (default `false`). |
| `downloadUrl` | No | Optional URL shown in Downloadable when the APK is not installed. |
| `releaseSource` | No | Update check. `type` is `github` (`repo`), `gitea` (`baseUrl`, `repo`), `gitlab` (`baseUrl`, `projectPath`), or `release_feed` (`latestUrl`). |
| `launch` | No | `type` (`file_uri`, `custom` (default), `custom_scheme`, `retroarch`, `vita3k`, `peanuts`, `scummvm`), `action` (default `ACTION_VIEW`), `activity`, `uriType` (`file_provider` \| `document_uri` \| `file_path`), `mimeType`, `extraRomKey`, `extraRomAsString`, `launchMethod` (`intent` \| `shell`), `extras` (string/bool map). `custom_scheme` requires `scheme` and `authority`, and accepts `pathPrefix`. |
| `saves` | No | `handler`, optional `defaultRelativePath` / `defaultPaths` (supports `{extStorage}`, `{anyStorage}`, `{package}`), `extensions` (for `sram_file` and `n64_gamedata`), `savesBesideRom`. |
| `platformSaves` | No | Optional map of `platformSlug -> saves` for multi-platform emulators. |
| `states` | No | Optional flat-directory save-state config: `handler` (`none`, `retroarch_state`, `drastic_dss`, `melonds_mln`, `pizzaboy_state`, `ppsspp_ppst`, `duckstation_sav`, `azahar_cst`, `custom`), plus `pattern` (`suffix_number` \| `name_and_slot` \| `serial_and_slot`), `extension`, `separator`, `autoSlotSuffix`, `maxSlots`, optional `defaultRelativePath`/`defaultPaths` (supports `{extStorage}`, `{package}`). |
| `families` | No | Bundle files only. Each entry needs `baseId`, `displayNamePrefix`, `packagePatterns`, and `platforms` (or `platform`). Optional: `drawsBothScreens`, `downloadUrl`, `launch`. |

### `saves.handler` Values

`none`, `sram_file`, `wiiu_mlc`, `gc_gci`, `wii_nand`, `switch_yuzu`, `switch_ryujinx`, `switch_peanuts`, `3ds_sdmc`, `ps2_memcard`, `psp_savedata`, `ps3_savedata`, `vita_folder`, `xbox360_content`, `xbox_udata`, `n64_gamedata`, `dreamcast_vmu`.

## Examples

### Wii U (`wiiu_mlc`)

```json
{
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
