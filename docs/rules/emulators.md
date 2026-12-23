# Emulators, cores and platforms

## Names come from the source

1. Never guess a core id, option value, file extension, BIOS name, package or activity name. Get it
   from the core's own source, the RetroArch info files, the emulator's source or its APK, and say
   where in the pull request. If one turns out wrong, check the others of the same kind.
2. A core also has to exist for Android. Look for it in
   `https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/`. Some cores have an info file
   and no Android build.
3. Some names look wrong on purpose, because they match folders RetroArch already made on people's
   devices. Don't tidy them.

## Adding or changing an emulator

4. Emulators live in `app/src/main/assets/emulators.jsonc`, and where they keep saves is in
   `save-rules.jsonc`. Kotlin keeps only the built-in player and RetroArch. The formats are in
   [custom-emulators.md](../custom-emulators.md) and [save-rules.md](../save-rules.md).
5. Installed apps download both files from `main` every day, so merging a change ships it.
6. Run `python3 scripts/check-save-rules.py`. Then record both golden files again and read every changed
   line. If you can't build the app, leave that part to us and say so in the pull request.

   ```
   ARGOSY_RECORD_GOLDEN=1 ./gradlew :app:testDebugUnitTest --tests '*SnapshotTest'
   ```

7. Raise `schemaVersion` only when an older app would misread the file, and set it to the release the
   change ships in. Facts go in the files. Anything that needs steps stays in Kotlin or Sigil.
8. Forks and nightly builds join a family. Their id is `<baseId>_<package_with_underscores>`. Any
   other id loses its save paths.
9. A launch activity has no fallback, so a wrong one breaks every launch. If you can't check it, leave
   it out.
10. Players can add emulators with their own files, but only with ids that start with `custom-`, and
    ours always win. So adding an emulator can replace a file someone made for it. That's intended, but
    match the save layout their file would have used. If the format of those files changes, update
    `docs/custom-emulator.schema.json` too.

## Launching

11. `EmulatorResolver.resolveEmulatorForGame` is the only answer to "which emulator runs this game".
    Launching and save sync both use it. Never write a second version of that decision.
12. Coming back to Argosy ends another emulator's session after 5 seconds and syncs its save. A game
    behind another app is kept for 5 minutes. Never close an emulator to find out whether the player
    quit.
13. Reading another emulator's settings is fine. Changing them needs root, except for GPU drivers in
    Eden and Cemu. Stop the emulator first, and never do it while a game is running.
14. The BIOS check for the built-in player is `GameLauncher.biosGate`. Launching a game never creates
    BIOS folders.
15. Games that draw two screens, such as DS, 3DS and Wii U, always open on the device's default
    display, whatever the player set for screen roles. Anywhere else, the second picture has nowhere to
    go and the emulator can crash. A new emulator like this sets `drawsBothScreens` in
    `emulators.jsonc`.
16. Launching from Home or the Library starts playing right away. Only game details asks about a new
    game or hardcore. That difference is on purpose.

## Built-in cores

17. New built-in cores are marked unstable until they've been tested on real hardware.
18. Core options match the core exactly, and the description says what the option really does.
19. Argosy never hosts or bundles cores. They come from the buildbot or their author.
20. Test in-game features on a software-rendered core first.

## Platforms and files

21. A new platform touches several lists. Start from `PlatformDefinitions`, then go through every
    `*Registry*.kt` under `app/src/main` and check whether it needs an entry. Say in the pull request
    if it hasn't been tested on real hardware.
22. Support a file format all the way through, even if no emulator can launch it yet.
23. Arcade zips stay zipped. FBNeo and MAME are separate platforms.

## Achievements

The rules for RetroAchievements and hardcore are strict, and they're in
[the ra-compliance skill](../../.claude/skills/ra-compliance/SKILL.md). Never loosen them as part of
another change.

## Proof

- **Launching.** One built-in and one external game started on a device, and both sessions recorded.
  If saves moved, add the proof from [saves.md](saves.md).
- **A core.** Options compared with the source, a game started on a device, and a state saved and
  loaded.
- **Achievements.** The checklist in the ra-compliance skill, including that hardcore blocks states,
  cheats and rewind.
