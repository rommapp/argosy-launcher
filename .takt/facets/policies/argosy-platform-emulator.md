# Argosy platform and emulator policy

Select for changes to platform, emulator, core, BIOS or launch registries and resolvers.
Source: `docs/rules/emulators.md`. All rules are blocking.

## Upstream identifiers

- A new or changed core id, `.so` file name, option token, file extension or BIOS file name cites its
  upstream source (the libretro `.info` file, the core repository, docs.libretro.com, the emulator's
  source). An id that looks inferred from a sibling (x64 exists, so x128 is added) without a citation
  is REJECT.
- Upstream-exact maps stay exact. Renaming a value in `EmulatorRegistry.getRetroArchSaveDirName` to
  match a display name, or "completing" it with cores whose folder differs only by case, is REJECT.
- Core option manifests match buildbot tokens byte for byte.

## Registries move together

- A new or changed emulator is data in `emulators.jsonc`, with its saves in `save-rules.jsonc`. Both
  golden files are recorded again, and `scripts/check-save-rules.py` passes.
- A new platform or core moves its lockstep set: `PlatformDefinitions`, an emulator in
  `emulators.jsonc` or a `LibretroCoreRegistry` core that supports it, `save-rules.jsonc`,
  `BiosPathRegistry` with `GameLauncher.biosGate`, `PlatformSaveHandlerRegistry`,
  `M3uManager.SUPPORTED_PLATFORMS`, and slug aliases. The author also checks the state path, core
  option, core control, touch layout, shader, frame and platform weight registries. A missing entry
  is REJECT.
- A `LocalPlatformIds` constant has a `localPlatformIdMap` entry and a `PlatformDef`.
- New built-in cores ship flagged unstable.

## One resolver

- `EmulatorResolver.resolveEmulatorForGame` is the only answer to which emulator runs a game. A second
  order of precedence anywhere else is REJECT.
- Save paths use the family's base id (`resolveEmulatorId`), while the launcher starts the fork or
  nightly itself. Making the two the same is REJECT.
- A fork or nightly package joins its family's `packagePatterns` with an id starting
  `<baseId>_`, never a separate hand-written entry.
- An emulator's `activityClass` is load-bearing and has no launch fallback.

## Platform specifics

- Android, Steam and iOS are not emulated platforms, and the android platform keeps its apk and xapk
  extensions.
- Arcade romset zips are never extracted, and fbneo and mame stay split from arcade.
