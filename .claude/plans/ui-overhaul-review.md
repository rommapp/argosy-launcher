# UI overhaul: device review checklist

Written 2026-12-11 at commit `2aab7ef04` on branch `ui-overhaul` (unpushed, cut from
main at 8fcb03459). Tick an item only after seeing it on a device. Record every owner
ruling in the skill with the owner's words and the date.

## Read first

- `.claude/skills/ui-overhaul/SKILL.md`, in full. It indexes the rule files, the drafts
  and the 100 boards, and holds the rule "A screen is done when it matches its drawing".
- `.claude/skills/ui-overhaul/owed.md`: what every cycle left behind, the faults seen on
  devices, and the "Phase 2, held by the owner" section.
- `.claude/skills/ui-overhaul/ledger.md`: all 286 views with a State column. A blank
  State means no one has confirmed the view. Fill it in as items here are ticked.
- `AGENTS.md` and `.claude/CLAUDE.md` for the project laws.

## How the review runs

- The owner holds the device and says what is wrong. Bring a screen up, take a
  screenshot, say what is off against the rules or the board in a few lines, then stop
  and let the owner react. One piece at a time.
- A boarded screen is compared with its board: render the board, put the device
  screenshot beside it, list the differences. Send both images to the owner.
- Small fixes are made on the spot, built, installed on the device in hand, and
  committed on `ui-overhaul` with a one-line message. Larger ones go to an `implementer`
  agent that edits only; the orchestrator alone runs Gradle and git.
- Do not push, open a PR or touch `main`.
- Drive only the device the owner names, and only the `.debug` package. Take a
  screenshot before every Confirm press. Installing kills a running game on that device,
  so say so first.
- Never clear app data. Save sync, hardcore and netplay behaviour are not to change;
  this review is presentation only. A save-zone behaviour change needs the owner's
  go-ahead and live proof.

## Tools

- Devices: Odin 3 `d8b534ea` (16:9), Retroid Pocket Nova `51177912` (4:3), AYN Thor
  `61e3e753` (dual-screen). On Odin 3 and Nova, Select (109) opens the drawer and Start
  (108) opens Options. A 96, B 97, up 19, down 20, left 21, right 22, LB 102, RB 103,
  L3 106 (quick menu), R3 107 (quick panel).
- Screenshot: `.claude/skills/ui-overhaul/tools/shot.sh <nova|odin|thor|thorb> <name>
  [keycodes]` writes `/tmp/argosy-shots/<name>-s.png`. `thor` is the top screen, `thorb`
  the bottom.
- Board render: `python3 .claude/skills/ui-overhaul/tools/render_board.py <BoardName>`
  writes `/tmp/argosy-shots/board-<BoardName>-s.png`.
- Install and launch: `ARGOSY_DEVICE=<serial> scripts/argosy-dev.sh install`, then
  `launch`. Crash log: `adb -s <serial> logcat -d -b crash`.
- Gate before a commit that changes code: `node scripts/gen-tokens.mjs`;
  `./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain -q` with output
  to a file under /tmp; `python3 scripts/ci/stability_checks.py`;
  `python3 scripts/ci/service_stability_checks.py`;
  `python3 scripts/ci/check-translations.py` (check its exit code, not a grep);
  `git add -A -N .; git diff | python3 scripts/ci/agentic-smells.py --diff-file /dev/stdin`.
- If `transformDebugUnitTestClassesWithAsm` fails to delete a directory, remove
  `app/build/intermediates/classes/debugUnitTest/transformDebugUnitTestClassesWithAsm`
  and any `.DS_Store` under `app/build`, then rerun.
- Skill files are under a gitignored folder: `git add -f .claude/skills`.

## Settled today, do not reopen

- Framed glass (hairline frame, drop shadow) is the base panel for every modal and
  drawer, stacked or alone. A takeover has neither.
- Library Sync keeps that title. At 4:3, Confirm on a platform row opens the detail modal.
- The quick panel's Fan row is a pill.
- Showcase facts are the 22 step on a wide presentation screen.
- The in-game menu panel looks right to the owner.
- Dual-screen Home polish is phase 2, held by the owner. Do not build it.

## 1. Check the fixes from today that no one has seen

- [x] Modal over Home shows the frame and shadow (Options on a game, Nova and Odin 3).
      Owner 2026-12-11: "they both look great".
- [x] Nav drawer and quick panel each show the frame, alone and one over the other.
      They replace each other on Home; the stacked case is a modal over either.
      Owner 2026-12-11 on Nova: "looks good".
- [x] An enum list opened in Settings dims to every screen edge, no lighter strips.
      Language picker on Nova, corners checked at full resolution 2026-12-11.
- [ ] A tap on a modal's buttons works in the app (Close and the primary button).
      Close checked 2026-12-11 on Nova (friend code modal over the quick panel). Primary
      not yet: the friend code modal's primary regenerates the code.
- [x] Add to Collection (Options on a game) draws the old modal: capitals title, outline
      focus instead of fill, no Close button. Rebuilt on the centred modal with menu rows,
      title case and a Close button; seen on Nova 2026-12-11, Close answers a tap.
- [x] Delete Download in a game's Options deletes on one press with no confirmation, on
      Home (`HomeGameOptions.kt:135`) and in the Library (`LibraryViewModel.kt:1559`).
      Red is the only warning. Owner 2026-12-11: it warns with a prompt, which is fine.
- [ ] A tap on a modal's buttons inside a game. `LibretroActivity` now provides
      `LocalHintTapDispatch` through `gamepadInputBridge` (9efbc8c68). Checked on Nova:
      "Return to Argosy?" Return tap, Cheats Version tap. Not yet seen: the state
      manager's load and delete confirms (the test game had no states).
- [ ] Modal tap audit (static, 2026-12-11) fixed in 9efbc8c68: Hotkeys X and Y, input
      mapping X and Y, Cheats X/Y hints that named the wrong button. Device check owed
      for Hotkeys and input mapping. All other modals read as wired.
- [x] Every built-in game still launches (the crash of 2026-12-11 hit all of them).
      2026-12-11 on Nova: NES (SMB3, slot 1) and SNES (Super Mario World, slot 2) launched
      side by side, no crash log. The in-game "Return to Argosy?" modal answers a tap on
      Return in both.
- [x] Quick panel header: the title fits; signal bars and clock are dropped to make
      room. Owner 2026-12-11: fine without a clock, the panel is temporary.
- [x] Play Time calendar: shading by time played is back, held between 40 and 70
      percent (owner 2026-12-11). Seen on Nova.
- [x] Settings opened from the drawer reopens the last section (Paired Accounts, reached
      from the drawer's Account row) while the rail marks Theme as current. Accounts now
      opens under RomM: the rail marks RomM and Back returns to it (Nova 2026-12-11).
      Back lands on RomM's first row, not on Accounts.
- [x] L3 Most Played: row time equals the pane's Total; weekly bars at board height.
      Seen on Nova 2026-12-11. Fixed then: empty weeks draw a stub, the busiest-week line
      reads "Busiest week · Nov 7 · 52m". No pane buttons (owner ruling).
- [x] L3 lists: rows take the resting fill (seen on Nova 2026-12-11); no status pill on
      the tab row, by ruling
- [x] Collections: a focused cover in an open shelf shows the Box Art frame. Seen on Nova
      2026-12-11; the lift and glow were clipped and now are not (1bbae9fcd).
- [x] Saves: "Waiting to Upload" is an invented group name; owner to confirm or rename.
      Owner 2026-12-11: "waiting to upload doesn't even make sense"; now "Not Uploaded".
- [x] Library platform grid centres the focused row (d06ec3e9f, seen on Nova 2026-12-11).
- [ ] Centred focus moved onto the shared helpers in the file browser (both panes), the
      folder overlay grid and the Home app bar's display picker. Not seen on a device.
      Still scroll-into-view, horizontal: floating nav bar, Home app bar row, the full-screen
      picker's tab strip, the recap reveal row. The centring helpers measure height only.
- [ ] Drawer opened within about seven seconds of a cold launch draws but takes no
      input (seen on Odin 3 and Nova). Cause not found. Also seen reversed on Odin 3
      2026-12-11: right after a relaunch the drawer took Select and ten Downs without
      drawing, and a later Select opened Settings.

## 2. Built this cycle, never seen on a device

Compare each with its boards at 16:9 (Odin 3) and 4:3 (Nova).

- [ ] Custom Shaders: `ShaderTabsWide`, `ShaderTabsNarrow`, `ShaderTabsAddWide`,
      `ShaderTabsAddNarrow`, `ShaderTabsEmptyWide`, `ShaderTabsOptionsWide`. Settings,
      Built-in Emulator. Check tab overflow, the catalogue, GitHub source add and
      remove, file import, the 4:3 drawer over the preview.
- [ ] Custom Shaders in a running game: `ShaderTabsInNarrow`, `ShaderChainInTopWide`.
      Every button reaches the editor; Back closes level by level; the chain applies live.
- [ ] Monthly recap: `RecapSplitBWide`, `RecapSplitBNarrow`. The badge reveal row sits
      under the Unlocks header; Left and Right move it.
- [ ] Play Time tabs: `PlayTimeCalendar*`, `PlayTimeHours*`, `PlayTimePlatforms*`,
      `PlayTimeDevices*`, `PlayTimeGames*`. The figure card fills the height.
- [ ] Play by Game: `PlayByGameWide`. Right reaches Delete Records; a tap on a focused
      row no longer opens the delete prompt.
- [ ] Storage: `StorageOverview*`, `StorageGames*`, `StoragePlatform*`,
      `StoragePlatformNarrowModal`, `StorageCaches*` (two columns at 16:9)
- [ ] Check-In: `CheckInWide`. Needs a device with QuayPass data.
- [ ] Game search results grid: `L3SearchWide`, on the Search screen and the L3 tab.
      Keyboard hand-off, Options over the open keyboard.
- [ ] Library Sync while a sync runs: `LibrarySyncRunning`
- [ ] A game's saves at 4:3: `SavesTakeoverNarrow`; saves drawer at 16:9: `SavesDrawerWide`
- [ ] Save conflict prompts (presentation only; the Overwrite button stays red)
- [ ] In-game menu and settings at 16:9: `InGameMenuWide`, `InGameSettingsWide`
- [ ] Setup and first run: fill focus on every row. Needs a device that can be reset,
      which the owner must approve.
- [ ] Collection detail and virtual category headers; the download-all modal
- [ ] Downloads rows, Social, Music, media screens, Resume, Apps: built in earlier
      cycles and listed under "Seen on a device" and "Built without their boards" in
      `owed.md`. Social, Music and media need a device with accounts and Jellyfin.
- [ ] Light theme on every screen above
- [ ] A hardcore session: nothing blocked became reachable, Cheats row stays hidden

## 3. Quick panel pages (no boards except Music)

Friends was looked at on Nova. Known issues, not fixed:

- [ ] "Appear online" and "Accent color" are sentence case; labels are title case
- [ ] My Friend Code and Add Friend are bare text, not the raised button form
- [ ] The friend code modal has a Regenerate Code row and a Regenerate button doing
      the same job; proposal is to keep the button only
- [ ] Activity page
- [ ] Performance page
- [ ] Connections page, Wi-Fi join modal
- [ ] Music page: `QuickPanelMusicWide`, `QuickPanelMusicNarrow`,
      `QuickPanelMusicBrowseWide`, `QuickPanelMusicBrowseNarrow`
- [ ] Power page. Sleep, Restart and Power Off act on the device: screenshot only,
      the owner presses.

## 4. In-game leftovers

- [ ] Documents reader (manual and guide)
- [ ] Cheats layout (ported to shared type, layout as shipped)
- [ ] Frame picker: Download, Adjust and Reset have no on-screen control
- [ ] Game arrival
- [ ] RetroAchievements connection status
- [ ] Save written indicator
- [ ] State manager cards, netplay section, achievements header, status HUD
- [ ] Menu row facts the board shows and the build lacks (slot, state count,
      achievements earned, walkthrough pages); they need data from the game activity
- [ ] On-screen touch controls and the launch cover over an external emulator: kept as
      shipped; confirm nothing regressed

## 5. Game Details extras

- [ ] Review editor
- [ ] Document reader
- [ ] Screenshot viewer and the state screenshot viewer

## 6. One-offs never rebuilt

- [ ] Now Playing screen and its modal
- [ ] Resume player card
- [ ] Launch overlay
- [ ] Media tile setup
- [ ] Building your Library
- [ ] File browser
- [ ] Controller keyboard (does not take part in overlay stacking)
- [ ] App launch menu
- [ ] QuayPass arrival notification
- [ ] Floating nav bar, screen dimmer, status bar items
- [ ] Touch layout editor (kept as shipped; port only)
- [ ] Update prompt, permission needs sheet (draw their own panels, no frame or shadow)

## 7. Dual-screen on Thor

- [ ] Library cover wall slot
- [ ] Quick menu (L3) slot and the dual-screen panel as a takeover
- [ ] Now Playing stage and music showcase
- [ ] Home layout preview slot, grid editor chrome
- [ ] In-game dashboard and a two-screen game's second screen
- [ ] Display badge overlay
- [ ] Second-screen volume write
- [ ] Pickers on the presentation and companion screens still open in a popup window,
      so their dim stops short of the screen edges
- [ ] Dock menu on both screens without Hide

## 8. Modal audit

Each modal sits on the shared modal and changed with it. Open each, check type, colours,
buttons with icons, fill focus, title case, tap on every button, and that nothing draws
its own panel. Mark its row in `ledger.md`.

Shared and system
- [ ] Confirm modal, hold-to-confirm, enum picker, direction ring, text entry, quick
      options list, multi-select
- [ ] Update prompt, changelog on Home, release changelog, licenses, about tools, root script
- [ ] Core crash, disc picker, memory card picker, sibling choice, client certificate password

Games and collections
- [ ] Add to collection, collection options, name entry, create, edit, delete, remove game
- [ ] Artwork picker, core picker, emulator picker, variant picker, file picker
      (draws its own panel), metadata match
- [ ] Play options, per-game settings, rating picker, ratings and status, status picker
- [ ] Extraction failed, missing disc, permission required (draws its own panel)
- [ ] Rename save channel, speedrun splits, Steam backups, Steam launcher picker and link

Social, music, netplay
- [ ] Add friend, friend code, friend options, quick panel friends modals
- [ ] QuayPass greeting edit
- [ ] Music Options, filter and playlist dialogs, playlist modals, playlist picker,
      music stats
- [ ] Netplay invite, netplay join

Quick panel
- [ ] Power modals, tuning modals, Wi-Fi join

Settings
- [ ] App picker, client certificate, controller order, driver version picker (GPU
      prompt draws its own panel), emulator picker, GameNative folders
- [ ] Grip controller, grip settings, hard reset, hotkeys, input mapping, launch
      arguments, nav ring
- [ ] Platform filters, platform settings, region picker, save path, shortcut capture,
      sound picker, sync filters, system combo capture, variant picker
- [ ] IGDB credentials, RA web API key, scan for games, BIOS modals

## 9. Built short of the board

- [ ] Custom grid: part rebuilt; the editor and the tile menu are restyles
- [ ] L3 Search tab takes no live query; results under a focused recent search take a
      tap but no d-pad focus
- [ ] 4:3 saves panel has one Save Actions button, not the board's separate actions
      (moving them is save-zone behaviour)
- [ ] Add to Collection is missing from the L3 Options menu (needs collection calls in
      `QuickMenuViewModel`)
- [ ] Collections: Pin and Refresh have no d-pad path; a cover's Options is the short set
- [ ] Library Sync: no Stop, no per-platform Last Sync, no Enabled toggle in the pane
- [ ] Storage: Artwork Cache drawn as clearable on the board, no clear exists
- [ ] Music Storage (`StorageMusicWide`, `StorageMusicNarrow`): not built; needs a
      per-album size query in the music library, a maintainer domain

## 10. Open calls for the owner

- [ ] Notice band title in capitals against capitals-only-for-group-headers
- [ ] Custom grid backdrop and media detail blur: a Settings row back or not
- [ ] The 4 percent scale on the current cover in a custom grid row
- [ ] Friends feed and Check-In tiles on Home need Social and QuayPass data exposed
- [ ] Cheats row in hardcore: hidden today, the board shows "Off in hardcore"
- [ ] Add Tracks needs a true append in the audio engine
- [ ] The Keep toggle conflict flow: a save-zone behaviour change needing live proof
- [ ] 293 older dead string keys: delete or leave
- [ ] Ruled group labels in the quick panel and Settings (decided for the Options menu)
- [ ] Shader reorder saves on each move with no cancel
- [ ] The virtual browser screen has no way in; remove it or not
- [ ] In-game enum values are accent-coloured at rest; Settings shows them plain

## 11. After the review

- [ ] Settings row labels to title case, about 2,400 strings
- [ ] Delete the old foundation so a missed screen fails to compile
- [ ] Rewrite `menu-patterns`, `ui-design-direction`, `design-tokens`, `code-quality`
      and `CONTROL-FOUNDATIONS.md` from the skill
- [ ] Move the custom grid into one package
- [ ] Live save-sync proof (GET /api/saves, negotiate no_op twice)
- [ ] Every row of `ledger.md` has a final state
