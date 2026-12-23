# Save rules

[`app/src/main/assets/save-rules.jsonc`](../app/src/main/assets/save-rules.jsonc) says where each
built-in emulator keeps its saves and save states. Argosy reads it together with
[`emulators.jsonc`](../app/src/main/assets/emulators.jsonc), which says how to find and launch each
emulator. The two files share emulator ids.

An emulator you add on your own device keeps its save paths in its own file. See
[custom-emulators.md](custom-emulators.md).

## Changing a rule

1. Find the emulator's id in `emulators.jsonc`, then the entry with the same id in
   `save-rules.jsonc`. Add an entry if there is none.
2. Check the path on a real device. Save in the game, then look for the file that changed. A path
   from a wiki or from another launcher is not enough.
3. Run `python3 scripts/check-save-rules.py`. It needs only Python.
4. Open a pull request with the emulator version, the device, a game you tested and the full path of
   its save file. The pull request also needs the updated baseline file, see
   [Baseline files](#baseline-files). If you cannot run Gradle, say so and a maintainer records it.

Installed apps fetch this file from `main` once a day, so a merged change reaches players without an
app release.

## File layout

The file is JSON with comments and trailing commas. It has a `schemaVersion` and four sections.

### `emulators`

Save paths by emulator id.

| Field | What it holds |
| --- | --- |
| `saves` | The emulator's saves on every platform it supports. |
| `platformSaves` | Saves on one platform, by platform slug. They replace `saves` there. |
| `states` | The emulator's save states. |
| `platforms` | Only for an id that `emulators.jsonc` does not have. The platforms its `layout` applies to. |

`saves` and each entry of `platformSaves` take:

| Field | What it holds |
| --- | --- |
| `handler` | The kind of save. The table in [custom-emulators.md](custom-emulators.md) lists the platforms each one works on. `xbox_udata` and `folder` are only for this file. |
| `defaultPaths` | The folders to look in, in order. |
| `extensions` | The file extensions of a save, for `sram_file`, `n64_gamedata` and `folder`. |
| `savesBesideRom` | `true` when the save sits next to the game file. |
| `sync` | `false` when Argosy knows the path but must not sync it. |
| `requiresRoot` | `true` when only root can read the folder. |
| `sharedMemoryCard` | `true` when one file holds the saves of several games. |
| `layout` | The Sigil layout, when it is not the usual one for the `handler`. `none` turns Sigil off for this emulator. |
| `settingsKey` | The id a player's own save folder is stored under, when several platforms share it. |
| `coreSubpath` | RetroArch only. The folder a core adds inside its save folder. |

`states` takes `handler`, `defaultPaths`, `maxSlots` and `sync`. With the `custom` handler it also
takes `pattern`, `extension`, `separator` and `autoSlotSuffix`. They work as they do in
[custom-emulators.md](custom-emulators.md).

An emulator that has `extends` in `emulators.jsonc` takes the save rules of the emulator it extends.
It needs its own entry here only when its saves are somewhere else.

Paths use these tokens:

| Token | Meaning |
| --- | --- |
| `{extStorage}` | Internal shared storage |
| `{anyStorage}` | Internal shared storage and every SD card |
| `{package}` | The package name of the installed build |
| `{core}` | RetroArch only. The core's folder from `cores`. |

### `layouts`

Sigil layouts by name.

| Field | What it holds |
| --- | --- |
| `folders` | The folders the layout looks for inside a save root. Argosy never deletes them. |
| `packages` | The apps the folder names count for. Needed when a name is as common as `saves`. |
| `coreFolder` | The folder a libretro core adds inside its save folder. |

A layout must already exist in Sigil. Naming a new one here does not add it.

### `cores`

Libretro cores by core id. A core that needs none of these fields has no entry.

| Field | What it holds |
| --- | --- |
| `folder` | The core's save folder in RetroArch, which is its `corename`. The sources are in [save-id-to-path.md](save-id-to-path.md). |
| `layout` | The Sigil layout name, when it differs from the core id. |
| `sync` | `false` when nobody has verified where the core saves in RetroArch. |

### `platforms`

The cores Sigil has a layout for, by platform slug. `cores` apply in the built-in player and in
RetroArch. `builtinCores` apply only in the built-in player.

## `schemaVersion`

`schemaVersion` names the oldest Argosy release that can read the file. An older app refuses the file
and keeps the copy it has.

Raise it to the release that ships your change when you add a field, a handler or a new meaning for an
existing value. Leave it alone when you add or correct an entry with fields that already exist.

## Baseline files

`SaveRulesSnapshotTest` and `EmulatorRegistrySnapshotTest` compare every resolved path with two files
in `app/src/test/resources`. A change to a rule changes them. Record them again and read every changed
line:

```
ARGOSY_RECORD_GOLDEN=1 ./gradlew :app:testDebugUnitTest --tests '*SnapshotTest'
```

Only the emulator you changed should appear in the diff.
