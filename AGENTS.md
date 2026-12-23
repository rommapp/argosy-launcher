# Working on Argosy

Argosy is a game launcher for emulation handhelds and Android TV, built around RomM. It's used with a
gamepad first. These rules are for anyone changing the code, by hand or with an AI agent. They always
apply. [CONTRIBUTING.md](CONTRIBUTING.md) covers pull requests.

Existing code breaks some of these rules. That's never a reason to break them again.

## Before writing code

1. Check whether the app already does it. If it fits, use it. If it nearly fits, pull out the shared
   part and use it in both places. If it only looks similar, write it separately and say why.
2. Don't keep adding options to shared code to make it fit every screen.
3. Keep the change to what was asked for. Leave unrelated cleanup for another pull request.

## Size

4. Keep files under 500 lines, not counting imports. Small pieces, like one row in a feed, stay under
   200 with imports. Home, Settings, save sync and the database migrations can go over if there's a good
   reason. Split a file when it does two jobs, never just to get under the limit.
5. A function takes 7 arguments at most, on every screen.
6. Group arguments when they're really one thing, and pass that object down as is. Don't make an
   object just to unpack it on the other side.
7. Keep values that change all the time, like playback position, out of big objects.
8. A class does one job. If it needs more than about 10 things injected, split it.
9. Files that are already too big can shrink, but they can't grow.

## Structure

10. Screens get their data through repositories, never straight from the database.
11. Files, network and database work never run on the main thread.
12. A database change needs a migration, and the migration has to be registered.
13. Before building anything that touches Android itself, decide what it needs: a standard device,
    access to Android/data or root, and whether Argosy has to be the home app.
14. Everything works by touch and by gamepad.
15. Code has no comments, including one-line `/** */`. A doc comment is only for a public declaration
    whose purpose isn't clear from its name, and it says what the thing is, not why. The reasons for a
    change go in the pull request. This covers every language in the repo. Translator notes, a script's
    usage text and notes in the two emulator files are fine.

## Checking the work

16. Say what was tested and what wasn't. Don't call something fixed until it's been shown to work.
    `assembleDebug` doesn't compile the tests, so run `:app:testDebugUnitTest` as well.
17. Before changing how something works, find everything that uses it. When you fix a bug, look for the
    same bug in other places, and add a test that fails without the fix.
18. If no rule covers it, copy how the closest existing code does it. If that doesn't settle it, ask.

## Who decides

The maintainer decides on these areas. Open an issue and agree on it before writing code:

- Save sync, save files and save states, beyond a small fix
- RetroAchievements and hardcore rules
- Social features, netplay and music
- `libretrodroid/`, the native player code
- How the two screens on a dual-screen device behave
- New features, redesigns and large refactors
- Releases, release builds, signing, `applicationId` and version numbers

Never wipe an app's data, delete anything on someone's RomM server, or remove the official app from a
device while testing.

## Read the page for what you're changing

| Changing | Read first |
|---|---|
| Any feature | [docs/rules/app-wide.md](docs/rules/app-wide.md) |
| Permissions, root, Android/data, home app features | [docs/rules/devices.md](docs/rules/devices.md) |
| Saves and save states | [docs/rules/saves.md](docs/rules/saves.md) |
| Emulators, cores, platforms, BIOS, launching | [docs/rules/emulators.md](docs/rules/emulators.md) |
| Screens, popups, input, text in the app | [docs/rules/screens.md](docs/rules/screens.md) |
| Settings and preferences | [docs/rules/settings.md](docs/rules/settings.md) |
| Achievements and hardcore | [ra-compliance](.claude/skills/ra-compliance/SKILL.md) |

## Where things are

Paths are under `app/src/main/kotlin/com/nendo/argosy/`.

| What | Where |
|---|---|
| Emulators and their save paths | `app/src/main/assets/emulators.jsonc` and `save-rules.jsonc` |
| Platforms | `data/platform/PlatformDefinitions.kt` |
| Built-in cores | `libretro/LibretroCoreRegistry.kt` |
| Which emulator runs a game | `data/emulator/EmulatorResolver.kt` |
| Launching | `data/emulator/GameLauncher.kt` |
| Save sync | `data/sync/`, `data/repository/SaveSyncRepository.kt` |
| Play sessions | `data/emulator/PlaySessionTracker.kt` |
| File access | `data/storage/FileAccessLayer.kt` |
| Root and Android/data access | `util/RootShell.kt`, `data/access/` |
| RomM | `data/remote/romm/` |
| Gamepad input | `ui/input/` |
| Shared controls | `ui/components/`, `ui/primitives/` |
| Colors and sizes | `design-system-docs/tokens.json` |
| Database changes | `data/local/migrations/` |
| Second screen | `DualScreenManager.kt`, `ui/dualscreen/` |

When searching, stay inside `app/src/main`. The rest of the folder has build output in it.
