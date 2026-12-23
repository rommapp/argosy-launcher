# Things every feature has to handle

Start with the core rules in [AGENTS.md](../../AGENTS.md). This page covers what comes up in almost
every feature.

## Layers and state

1. `ui/` uses `domain/`, and `domain/` uses `data/`. Never the other way around. `domain/` has no
   Compose in it, and shouldn't gain any more Android imports.
2. Screens reach data through repositories. No DAOs in `ui/`, including a DAO borrowed from another
   view model.
3. UI state lives in read-only data classes under `ui/`: `val` only, no mutable collections. The same
   goes for `data/model/`, `data/local/entity/` and `domain/model/`. The build tells Compose these
   classes never change, so a `var` in one leaves the screen showing old information without an error.
   A screen reads a view model only through its flows.
4. Change state with `_uiState.update { it.copy(...) }`. Reading `.value` and writing it back loses
   changes made in between.
5. Sort, filter and map lists in the view model, or inside `remember`. Don't do it in the body of a
   composable.

## Threads

6. Files, network, database and blocking native calls run on `Dispatchers.IO`. A spinner over a
   frozen screen is still a bug.
7. Two cases may block the main thread, and nothing else may join them:
   - `LibretroActivity` destroys the core on main when its screen closes, because Android builds
     the next game screen on main and the old core has to be gone first. Saving, loading and
     destroying a core all go through `CoreGate`, one at a time.
   - `Application.onCreate` loads the two built-in emulator files, because everything that starts
     after it reads them.
8. If a change adds network, database or blocking work to app start, game launch, session end, sync
   or drawing a frame, say so in the pull request, with what it costs.

## Database

9. A schema change needs four things: the migration in `Migrations.kt`, its entry in
   `MigrationRegistry.ALL`, a new database version and the exported schema file. Without the
   registry entry, the migration never runs.
10. Check every table that points at the one you're changing, and test with a library that already has
    games in it, not only a fresh install.

## Text

11. Everything the player reads is a string resource, named `<area>_<component>_<role>`, in the
    strings file for that area. New text goes into every language in the same change.
12. Text on screen and values the app stores or compares are always separate. Renaming a label must
    never break saved data. Labels for `data/` and `domain/` types are `@StringRes Int` extension
    properties in `ui/common/`, never a function that takes a `Context`.
13. The same English in two places gets two keys. Some core names on screen are the same as
    save folder names, and sharing a key between them could break saves.
14. Core ids, option values, folder names, package names and emulator names are never translated.
    Neither is anything in `libretro/coreoptions/`.

## The player's data

15. If data looks wrong, try to repair it. If that isn't possible, ignore it. Throw it away only
    with a reason it can't be repaired. Refusing it is fine when there's no way to tell whose it is or
    which game it belongs to.
16. A check added to one path has to cover every other path that makes the same change.
17. A file that can't be read isn't a missing file.
18. Anything that belongs to a RomM user is stored for that user. Switching accounts never shows or
    uploads someone else's data.
19. Logs, crash reports and exported diagnostics never include account names, tokens or server
    addresses.
20. File access goes through `FileAccessLayer`. Don't add a folder permission the player has to
    grant and Argosy has to remember.

## RomM and going offline

21. Ask `RomMCapabilities` what the server can do, and hide what it's too old for. Work it out from what
    RomM already reports. Don't ask RomM to add a flag just for Argosy.
22. The library and installed games work without a connection. "Couldn't reach the server" never
    means something was deleted. When a game really is gone from RomM, Argosy keeps it only if its ROM
    is still on the device, and removing it from the library never deletes files.

## While a game is running

23. Heavy background work stops or slows down. Image caching stops (`ImageCacheManager.holdForPlay`)
    and library sync slows down (`LibrarySyncPace`). Save sync carries on as normal.
24. Don't redraw screens nobody can see, and never move, change or close anything the game is using.

## The device

25. If the app changes a system setting for a while, save the old value first and put it back, even
    after a crash. `BackgroundGames.withTransitionsOff` is the example to follow.
26. The only Android notifications are the quiet ones it requires while a background service runs.
    Everything else is shown inside Argosy.
27. Escape a closing brace in a Kotlin `Regex` (`\\}`). Android crashes on a bare one, and the unit
    tests don't notice.

## A feature is finished when

- It works by touch and by gamepad, and every action can be reached with a TV remote.
- It works on a second screen, or the pull request says why it can't.
- Empty, loading and error states exist, and so does the very first run, with no library or server.
- It looks right for a game with no achievements, play time or description.
- It survives turning the device, going to another app and coming back.
- Presses make a sound, either the normal one or one chosen for that action.
- The pull request says what was tested, on which device, and what wasn't.
