# Argosy structure

Argosy is a controller-first Android game launcher (Kotlin, Jetpack Compose) for emulation
handhelds, dual-screen handhelds and Android TV, built around the RomM backend. TV has no touch.

## Authority

`AGENTS.md`, the pages under `docs/rules/`, `CONTRIBUTING.md`, `docs/save-id-to-path.md` and
`.claude/skills/ra-compliance/SKILL.md` are the project's law. Existing code is not: the tree carries
known violations, so a pattern found nearby is never evidence that a new instance is allowed.

## Layers

`ui/` -> `domain/` -> `data/`. Dependencies point inward only. `domain/` is Compose-free.

## Where things live

| Concern | Location |
|---------|----------|
| Emulators and their save paths | `app/src/main/assets/emulators.jsonc`, `app/src/main/assets/save-rules.jsonc` |
| Platform, emulator and core registries | `PlatformDefinitions`, `EmulatorRegistry`, `LibretroCoreRegistry`, plus `app/src/main/**/*Registry*.kt` |
| Which emulator runs a game | `EmulatorResolver.resolveEmulatorForGame`, used by launching and save sync |
| Save sync | `data/sync/`, `SyncCoordinator`, `SaveSyncOrchestrator`, `SaveSyncRepository` and services, platform handlers in `data/sync/platform/PlatformSaveHandlerRegistry.kt` |
| Save config lookup | `SavePathAuthority` (never `SavePathRegistry.getConfig` outside `savepath/`) |
| Input | `InputDispatcher`, per-screen `InputHandler`, `clickableNoFocus` in `ui/util/Modifiers.kt` |
| Button hints | `FooterHints` in `FooterHost.kt`, drawn in the corner capsules |
| Settings | area repository under `data/preferences/` -> `SettingsModels` -> `SettingsInitRouter` -> delegate -> row in a `SettingsSectionList` -> the code that acts on it |
| Tokens | `design-system-docs/tokens.json` -> `scripts/gen-tokens.mjs` -> `ui/theme/generated/*` |
| Dual screen | `DualScreenManager` StateFlows (single source of truth), `CompanionHost`, `PresentationSlot` |
| Database | `data/local/migrations/Migrations.kt`, `MigrationRegistry.ALL`, `ALauncherDatabase` version, `app/schemas/**` |
| File access | `FileAccessLayer` + Manage Storage; never a persisted SAF tree |
| Strings | `app/src/main/res/values/strings_<area>.xml`, keys `<area>_<component>_<role>` |

## Maintainer-locked paths

Changes here need prior maintainer discussion. They are reported, not rejected, because the
maintainer's own changes pass through the same review.

- `libretrodroid/**`
- Save sync, saves and states: `data/sync/**`, `data/repository/Save*`, `data/repository/State*`,
  `domain/usecase/save/**`, `domain/usecase/savechannel/**`, `domain/usecase/state/**`
- Achievements and hardcore: `data/repository/RetroAchievementsRepository.kt`, `libretro/LaunchMode.kt`
- Dual-screen roles and layouts: `DualScreenManager.kt`, `domain/model/ScreenLayout.kt`
- Social: `data/social/**`, `ui/screens/social/**`, `ui/components/friends/**`, `data/sync/SocialSync*`
- Netplay: `data/netplay/**`, `libretro/LibretroNetplayCoordinator.kt`
- Music and BGM: `data/music/**`, `domain/usecase/music/**`, `ui/screens/musicbrowser/**`, `ui/audio/**`
- Release and build identity: release notes, `proguard-rules.pro`, and in `app/build.gradle.kts` the
  `applicationId`, `applicationIdSuffix`, `signingConfigs`, `versionCode` and `versionName` lines

## Mechanical checks that already block

The CI `rules` job (`scripts/ci/smell-rules.json`) blocks the plain forms of: `//` comments and
one-line block comments, plain `clickable`, raw `.dp` in `ui/`, capitalised string literals in
named text arguments, Compose imports in `domain/`, DAO imports in `ui/`, save-channel primitives
outside their use cases, `SavePathRegistry` config lookups outside `savepath/`, system-bar calls
outside `ImmersiveMode.kt`, box-art glow outside `BoxArtFrame.kt`, default-locale number
formatting, `Color(0x...)` and `.sp` literals in UI code, `(index - 1) % size` wraps,
`.focusable(`, `x.value = x.value.copy(`, and in Kotlin under `app/src/main` the KDoc shape checks
and TODO/FIXME/STOPSHIP in block comments. The same job blocks files over 500 lines, functions over
7 arguments, classes with over 10 things injected (`scripts/ci/size_checks.py`) and pull requests over
1,000 lines (`scripts/ci/change_size.py`). Review the forms those checks cannot see; do not re-report
the plain forms.
