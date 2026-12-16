# Storage

Covers the Storage section of Settings: the overview, Games Storage, the platform games
screen, Caches & System, Steam & PC, Music Storage and the download settings. The rules
for danger colour, press or hold confirms and focus on information rows apply here and
are in content-general.md. Custom Shaders is in content-custom-shaders.md.

## Shipped screens and purpose

- Carried: Storage is a Settings section five screens deep
  (`settings/sections/Storage*.kt`). The overview has a meter per volume with a legend,
  category rows, file locations, download settings and danger rows. Games storage lists
  platforms with a bar each. Platform games lists each game with its files. Caches & System
  lists about fourteen clearable caches. Media and Steam & PC have their own drill-ins.
- Purpose (owner's statement): the platform games screen is a global way of seeing which
  games own which local files. Game details already offers a file list under Options that
  allows partial removal.
- PROPOSED: Storage is a storage screen, so the rule against file names and paths on a
  game screen (content-general.md) does not apply to it.

## What Argosy manages

- DECIDED (applies to every storage screen): Argosy manages only the files it owns, which
  are the ones registered in its database. The owner's words: "Anything related to other
  apps should be handled by those apps. It's only for managing what it knows about". A
  storage screen offers no delete for a file Argosy did not register.
- DECIDED: The Storage overview's job is the full picture of where the device's space
  went. The owner's words: "the overview is just to get a full storage allocation model".
  It reports everything, including what Argosy does not own (Steam & PC, Apps, Other apps
  & files). Reporting a size is not managing it.

## Overview

- DECIDED: The Storage overview's category rows take the fill on focus, not an outline.
  "Recompute" moves from a row in the list to a header button beside the total. Its
  screen title is title case. Its group headers follow the group header rule in section 6.
- PROPOSED: The Storage overview's danger rows (Reset Library, Hard Reset) each get a red
  icon beside the red title. The "DANGER ZONE" header follows the group header rule and
  loses the accent colour. The subtitles stay as shipped.
- Carried (captured on the Nova 2026-12-07): The Music row on Storage opens the Music
  settings section. The Steam & PC row opens the Steam sign-in screen. Neither shows what
  the size is made of.

## Download settings

- DECIDED: The download settings are reachable from both Storage and the Downloads screen.
- PROPOSED: They stay one section with one home in Storage. The Downloads screen gets a
  header button that opens that same section. No row is copied, so the two doors cannot
  disagree.

## Games Storage

- DECIDED: On Games Storage every platform row keeps its size bar, however small the
  platform. The owner's reason: "Many systems just have small game files".
- DECIDED: The platform bar is in equal steps that end at 100 MB, 1 GB, 10 GB and the
  largest platform. This replaces the shipped bar that measures each platform against the
  largest, where every small platform drew the same empty bar. The shipped bar is dropped
  and not to be built.
- DECIDED: A break point that no platform reaches is not offered. The last step always
  ends at the largest platform. A device that only holds small games stays "relative and
  focused", and a mixed library shows size "in relation to their generation", since each
  break point lines up with one or two console generations.
- PROPOSED: The track shows a tick at each break point in use, and one scale line under
  the list names them. Inside a step the fill grows with size. A platform that holds any
  files shows at least a short fill.
- PROPOSED: The sort control on Games Storage is a header button, "Sort" with the current
  order as its value. The footer keeps only the Sort hint.

## Platform games

- Carried: On the shipped platform games screen a game's files fall into parts, "Base",
  "Updates" and "DLC". Each part is a chip in its own colour. Left and Right pick a part,
  and delete removes the picked part. Deleting Base removes the whole game. The focused
  row expands to list every file with its full path, not grouped by part.
- DECIDED: The platform games screen is a left and right split. The left is the list of
  games, one row each with its total size. The right is the focused game's files, grouped
  into content groups. Selecting a game or pressing Right moves into the right side,
  where a content group can be deleted.
- DECIDED: On narrow or portrait devices the right side becomes a full-screen modal.
- DECIDED: Deletion is by content group or whole game. The owner's wording was "deleting
  content groups".
- DECIDED: The three group colours go. The shipped coloured chips are dropped and not to
  be built.
- DECIDED: Importance is carried by structure. Base is always first. Base has no trash
  button of its own, because deleting it removes the whole game
  (`StoragePlatformGamesSectionInput.kt:76`), so "Delete game" is its delete. Only Updates
  and DLC carry a trash button.
- PROPOSED: A list row carries no controls. Its fact line names the groups the game has
  ("Base · Updates · DLC"). The folder shows once at the top of the right side, and each
  file below is its name and size only. Each group header is a focus stop with a trash
  button, and "Delete game" sits at the foot. Sort is a header button.
- PROPOSED: The right side and the file list in game details are one component.

## Caches & System

- Carried (captured on the Nova 2026-12-07): 22 rows of four kinds share one card. Some
  delete on A and are named as nouns (Image Cache, Extracted ROMs). Some delete on A, are
  named as verbs and are red (Reset Save Cache, Clear State Cache). Some only report a
  size and take no focus (BIOS Files, Fonts, Database). The rest are settings (three
  toggles and a stepper).
- DECIDED: Caches & System is in three groups in this order. Settings first under
  "CACHING" (Cache Save States, Cache Screenshots, Cache 3D Box Art, Local Save Cache).
  Then the rows that can be cleared. Then the information rows that Argosy keeps. A
  setting never sits between rows that delete. No row moves to another screen.
- DECIDED: A row that deletes is marked by an icon and by colour together, never by one
  alone. The owner's words: "we need to use icons _along with the coloration_ for that".
- DECIDED: Clearing asks first. Every clear on this screen opens a warning prompt.
- DECIDED: A row is a danger row when clearing it removes the player's own content, which
  here is Save Cache and State Cache. Those have a red title and a red trash icon. Caches
  that re-download or rebuild are housekeeping. Their title and trash icon are in the
  text colour, and they still ask first.
- PROPOSED: Every row that can be cleared has a trash button on the right beside the size
  and is named as a noun ("Save Cache", not "Reset Save Cache"). A row without one cannot
  be cleared.
- PROPOSED: An information row is drawn as a row and takes the fill on focus. It shows its
  value on the right and no trash button. Where another screen manages the thing, the row
  has a chevron and A opens that screen (BIOS Files opens BIOS Files, Cores & System opens
  Built-in Emulator, Fonts opens Theme, Custom Shaders opens the custom shader manager).
  Where nothing manages it (Database), there is no chevron and A does nothing. The
  subtitle stays and says why the row cannot be cleared.
- Carried (`StorageCachesSection.kt:273`): Clearing the save cache is disabled while any
  save is waiting to upload. A "Pending uploads" row then appears at the top of the group
  and says "Sync now before clearing sync caches". The state and path cache rows carry the
  same waiting text.

## Steam & PC

- Carried (`data/storage/StorageAttributionRepository.kt:749`): The Steam & PC size is the
  storage Android reports for each PC store app (app plus data), summed. Without usage
  access it is a walk of each store app's data folder. Argosy holds no size per PC game.
- DECIDED: Steam & PC is a size report with no delete of any kind, since those files
  belong to the store apps.
- PROPOSED: Steam & PC on the Storage overview is an information row with a chevron. It
  opens the Steam & PC settings as it does today. Its fact line names the store apps
  counted ("GameNative · GameHub"). No per-game list is offered, because the sizes do not
  exist.

## Music Storage

- DECIDED: Music on the Storage overview opens a storage view of its own. The owner's
  words: "Music can show more details since we offer downloading soundtracks".
- Carried (owner, and `data/local/entity/MusicDownloadEntity.kt`): Downloaded music comes
  from two sources, RomM soundtracks and optional Navidrome tracks. Each downloaded track
  is stored with its source, album and size, so sizes per album and per source exist.
- DECIDED: Music Storage lists downloaded music only. Files the player added from the
  device are not shown there.
- DECIDED: Music Storage removes by album. Single tracks are removed elsewhere, not on
  this screen.
- PROPOSED: Music Storage is in the form of Games Storage. It has one group per source in
  use, headed "ROMM SOUNDTRACKS" and "NAVIDROME", each with its total. A group that holds
  nothing is not shown. Inside a group there is one row per album, with its art, track
  count and size, largest first, and a trash button. Downloaded music comes back from its
  server, so these are housekeeping rows and not danger rows, and removing one asks first.
  A header button opens the Music settings.

## Confirm prompts

- PROPOSED: The test for a hold is whether one action removes the player's content across
  many games at once. That covers Hard Reset, Reset Library and deleting a whole platform.
  Deleting one game, one content group, one album or a housekeeping cache is a press.
  Clearing the Save Cache or State Cache is also a press, because the shipped block means
  nothing unsynced can be cleared. Those two rows stay red. The prompt's confirm button
  shows the hold filling as it is held, and letting go early cancels.
- PROPOSED: The prompt names what is removed, its size, and whether it comes back
  ("Covers download again as you browse"). Focus starts on Cancel.
