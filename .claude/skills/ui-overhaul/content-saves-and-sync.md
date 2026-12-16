# Saves, save sync and library sync

Covers save pictures, the save history timeline, the overview of saves across all games
(today's Save Sync screen), save conflicts, the library sync screen and "Building your
Library".

## Save pictures

- Carried: a save shows its own screenshot, or its latest state's screenshot. The game's
  cover shows only when neither exists.
- DECIDED: Saves from external emulators get a real picture only with root. When the save
  spinner shows, Argosy asks the system for a snapshot of the emulator's own window
  (`SaveScreenshotCapture`). The owner, 2026-12-14: "take a root level screenshot of just
  the app that we are focused on for emulation ... Otherwise, don't provide a screenshot."
  Never the whole screen, and never the accessibility service.
- Note: today the Resume view's frames are temporary. Built-in games write one on pause
  (`LibretroActivity.persistPauseFrame`), external apps get one only with root
  (`TaskSnapshots.kt`), and both are kept per task in the cache and attached to no save.
  This change touches what a save push sends, so it is in the save-sync zone and needs live
  proof against the server.
- PROPOSED: Where a list of saves has no pictures at all, the cover is shown once for the
  list and is not repeated on every item.

## Save history

- DECIDED: Save history is a vertical timeline, newest first, in a drawer at 16:9 and a
  takeover at 4:3 (the canvas has both). It replaces the modal's horizontal strip and the
  full-screen dot timeline, which show the same history twice. Both shipped forms are
  dropped and not to be built.
- DECIDED: A save history marks where a save was forked, or was carried over from a
  different channel.
- DECIDED: The branch is noted to the right. A short line leaves or enters the save's node
  and ends in a pill naming the source or destination, such as "From Speedrun" or "To Hard
  mode".
- Rejected: a branch drawn to the left of the timeline.
- PROPOSED: The pill can be a focus stop that jumps to that playthrough.
- PROPOSED: In a newest-first list, a link to a destination sits above the save it leaves
  from, and a link from a source sits below the save it arrives at.
- PROPOSED: A save that was saved over inside the same playthrough stays on the main line
  as a dimmed row with a hollow node.

## Overview of saves across all games

- PROPOSED: The overview of saves across all games (today's Save Sync screen) opens with a
  one-line verdict, lists what needs the player first, and shows each game as one row. The
  devices are one group in the header. The focused game's detail sits in a pane beside the
  list at 16:9. At 4:3 it opens in a modal (section 10). The canvas has both sizes.
- DECIDED (owner on Nova and Odin 3, 2026-12-11: "it should be A", "for 16:9 devices, A
  should move focus to the pane", "drawer, dawg", "modals are for simple, small lists in
  most cases. more rich content goes in a drawer or full screen takeover"): A on a game row
  moves focus into its save detail, Up and Down step through the saves, and A there opens
  Game Details. At 16:9 the detail is the pane, and Left or B returns to the list. At 4:3
  it is an end-edge drawer, never a modal and never a full-screen takeover, and B closes it.
  The timeline segments connect from node to node through the focused highlight.
- DECIDED (owner on Nova, 2026-12-11: "It's supposed to focus on a single save channel and
  let them tab through them", "instead of 10 lines of "synced", we should use the icon"):
  the detail shows one playthrough's own save history, never every playthrough chained
  on one rail. Each save's sync state is its status icon at the row's end, not a word.
- DECIDED (owner on Nova, 2026-12-11: "you're using tabs instead of the enum which smartly
  changes to a modal select when it wont fit", "I'd prefer if either LB/RB changes it or
  does the expected quick nav when that is enabled"): the playthrough choice is the enum
  row, the first focus stop in the detail. Left and Right step it, and A opens the list
  when the names are too long for the pill. LB and RB step it too whenever Quick
  Navigation is off or cannot act, which includes the 4:3 drawer. Rejected: tabs.
- PROPOSED: Device ids, app and server versions, raw platform slugs and raw save names do
  not appear on that screen.
- PROPOSED: Many devices. A player may have six or more. A device group shows this device
  first, then the most recently active, then a count of the rest, for example "Odin3, this
  device • Thor, yesterday • 5 more". The group is one focus stop, and A opens the full
  list of devices as a modal, with each device's last sync and how far behind it is. The
  same overflow applies to the device tags on a save in the timeline.

## Save conflicts

- DECIDED: A choice is offered in one place only. For a save conflict, the row on the left
  names where the conflicting saves came from, and the toggle between them sits in the
  detail on the right, at its top, where the result is also illustrated.
- DECIDED: At 4:3 the choice is not made on the main UI. A on the conflict row opens a
  modal, since a conflict is a decision point (section 10), with the same content the pane
  shows on larger displays: the toggle, the outcome on a short timeline, and "Keep this
  save". A secondary action closes it without choosing, and B does the same. This is the
  detail-beside-a-list rule in section 10.
- Rejected: a 4:3 layout that puts the toggle in a bar along the bottom.
- DECIDED: At 16:9 the choice stays in the pane beside the list.
- PROPOSED: Focus moves from the row into the detail to make the choice. A on the row or
  Right enters it, left and right move the toggle, and the timeline below shows which save
  is kept and which becomes a backup. B returns to the list.
- PROPOSED: A conflict between two or three saves is settled with a sliding pill in the
  detail. With more, the choice is a modal list, as an enum is.

## Library sync screen

- DECIDED (owner, 2026-12-11: "Library _Sync_, no?"): the screen's title is "Library
  Sync". The boards' "Library" is not used; it is the Library screen's title.
- DECIDED (owner on Nova, 2026-12-11: "the modal is nice. this feels great"): below the
  pane width, Confirm or a tap on a platform row opens the platform's detail as a modal
  with Close and Sync Now. Confirm does not sync from the row there.

- PROPOSED: The library sync screen follows the same shape as the save overview. It opens
  with a verdict and one "Sync everything" button. Each platform is one row with its name
  and game count, and a row says more only when something changed. The per-row Sync button
  is removed. Syncing one platform is a hint on the focused row and a button in its
  detail. A platform's detail carries an "Enabled" toggle. Disabling skips the platform on
  sync and hides it from the library, and deletes nothing. Disabled platforms are a dimmed
  section at the foot. The canvas has it at rest and while running.
- DECIDED: While a sync runs, the verdict line names the platform in progress, a bar under
  the header carries overall progress, the active row carries its own, the base shows the
  hex wave, and the detail shows covers arriving.
- DECIDED: A platform's sync state is carried by the animated status icon of section 14,
  which was designed for exactly this. No new icon family is added. The table below stands
  until a device check says otherwise.

| State | When | Icon | Row says |
|---|---|---|---|
| At rest | no sync running | none | the game count, and "12 new today" when something changed |
| Waiting | queued in a running sync | the two dots, still | "Waiting" |
| Syncing | in progress | the arrows, turning | "1,300 of 3,033" and its own bar |
| Done | finished in this run | the circle closes and the check draws | the game count |
| Failed | this platform's sync failed | the circle closes and the exclamation mark draws, critical colour | the reason |
| Disabled | turned off by the player | none | the row at disabled strength, in its own section |

- PROPOSED: Failed is missing from the boards. A failed platform keeps its mark after the
  run ends, the verdict line counts it ("2 platforms failed"), and its detail offers
  "Sync now". "Sync everything" in the header retries all of them.
- PROPOSED: Disabled rows use the 40 percent disabled strength. The restyle left them at 70.

## Building your Library

- DECIDED: The full-screen "Building your Library" view is not redesigned. The overhaul
  leaves it as shipped.
- DECIDED: Both sync presentations stay. A sync started from the library sync screen shows
  the in-list running state above. The first sync and a manual sync started from the RomM
  settings show "Building your Library", as they do today.
