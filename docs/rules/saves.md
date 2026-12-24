# Saves

Losing someone's save is the worst thing this app can do. The maintainer decides on changes to save
code, so talk first if it's more than a small fix.

## Proof

Reading the code never proves a save change. Proof is all three of these:

- `GET /api/saves` from the server, before and after
- Negotiate answering `no_op` twice in a row
- The save sitting at the path Argosy recorded for it (`localSavePath`)

New contributors include this in the pull request. For a small, simple change the maintainer may
accept it and check it before the release.

## Never lose a save

1. Sync never deletes anything on the device. Before writing over a save that isn't cached yet, cache
   it with `SaveCacheManager.protectBeforeOverwrite`. If that fails, don't write.
2. If the save folder can't be read, don't write to it. Unreadable isn't the same as empty.
3. Never delete a save from the server.
4. Deleting a game keeps every cached save the server doesn't have.
5. Before calling a save fix done, list every path that writes a save and say which are covered:
   before launch, session end, recovery after a crash, background scan, a restore the player picked,
   account switch, a new download, the upload queue and switching emulators.

## What's in sync

6. RomM's negotiate decides what's in sync. Argosy sends the real hash, slot, emulator and file name,
   and hashes decide, not dates.
7. A failed request means "don't know". It never means "no saves".
8. `"autosave"` is the only name for the latest slot. `"argosy-latest"` and null are old names for it.
9. Hardcore is a flag on the save, never a slot name. Keep the flag and the marker inside the file all
   the way through.
10. A query on a table with `ownerUserId` always takes the owner as an argument.

## Files and folders

11. A save that is one file uploads as that file, never as a zip of one.
12. Don't change what goes into an uploaded save, or which layouts a restore accepts, unless every
    save already on a server still works. A fix applies to new uploads. Never change, move or upload
    again what's already on a server. Read [save-id-to-path.md](../save-id-to-path.md) first.
13. Save paths are data in `save-rules.jsonc`. They come from the emulator's source code or a real
    device, never a wiki. [save-rules.md](../save-rules.md) has the format. Run
    `python3 scripts/check-save-rules.py`, then record both golden files again and read every
    changed line.
14. A folder the player picked in Argosy comes first. After that, the save folder in the emulator's own
    settings, if they can be read, and then our default. If the player's folder and the emulator's
    settings disagree, ask before syncing.
15. Look up save settings through `SavePathAuthority`, and change save slots only through
    `domain/usecase/savechannel`. The build checks both.
16. Sigil finds and places saves. Changes to it go in its own repo first.

## Save states

17. States don't depend on saves. A failed save never stops state sync, and states never go through
    the save code. One link is on purpose: when a game resumes by itself, a state that doesn't match the save on the
    device is skipped, and the game starts from the save.
18. Find a state's core with `CoreVersionExtractor.getCoreIdForEmulator`. With no core, don't write.
    Every launch clears the game's states and puts in the ones its channel or snapshot holds for that
    core. Never compare core versions. Clear only files `LiveStateOwners` says are this game's, and
    keep a copy of each one first.
19. Only the built-in player's state sync is officially supported. There's code for other emulators, but
    it hasn't been fully tested, so don't promise it to players yet.

## What the player sees

20. Save sync stays out of the way. Ask only when two saves really differ, or when the player has to
    do something themselves.

[save-sync-flow.md](../save-sync-flow.md) explains how sync works. Use its Model and target sections.
The section on the current state is from October 2026 and parts of it are out of date.
