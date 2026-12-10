# Notices, icons and packs

The notice band and RetroAchievements notices, the icon set and status icons, save and
download state, the Downloads screen, and exportable UI configurations.

## Notices

### The band

- DECIDED: The notice band keeps its current design.
- DECIDED: The band's corner is the player's setting, so they can move it to a top corner
  or to the left side. Every notice follows it except RetroAchievements notices, which
  sit at top centre in the connection banner's form.
- DECIDED: A notice in the band is always bound to the left or right edge of the screen. It is flat
  against that edge and fully rounded on the opposite end, with no straight edge there.
- DECIDED: Graphic content in a notice is never against the wall, meaning the flat end at
  the screen edge. It sits at the rounded end, in one of two modes. In icon mode it fits
  inside the rounded end. In cover mode it expands out past the band.
- DECIDED: The band never shows the Argosy mark. Its art is contextual, meaning a user
  avatar, game art, or an icon for the action, as the battery notices already do.
- PROPOSED: Remove the `Mark` case from `NoticeBandArt` so each call site picks. Four sites
  fall back to it today. They are `NotificationHost.kt` (two), `OverAppNoticeWindow.kt` and
  `InGameNoticeHost.kt`.

### RetroAchievements notices

- DECIDED: RetroAchievements notices in a game, the connection notice and an achievement
  unlock, sit at top centre in the connection banner's form. They do not use the notice
  band and do not follow its corner setting. Shipped code breaks this. Since commit
  `8172c5bbc` an unlock draws in the band (`libretro/ui/InGameRaNotices.kt:23`), and only
  the connection banner is pinned top centre (`LibretroActivity.kt:2104`).
- DECIDED: A notice surface is tinted with its own status colour and follows the theme. It
  is the theme's overlay colour at 92 percent opacity with 15 percent of the notice colour
  laid over it. Carried from the shipped banner (`RAConnectionStatus.kt:144`,
  `tokens.json:1256`). The colours are success green for a casual connection, bronze for a
  softcore unlock and gold for hardcore.
- DECIDED: The pill keeps one fixed width, the shipped banner's, for the connection notice
  and for an unlock. A long achievement name truncates with an ellipsis.
- DECIDED: The first word of the fact line ("Casual", "Unlocked", "Hardcore") is in the
  notice colour on all three. The rest of the line is the text colour. This is a status
  word, so it does not break the one-text-colour rule in the Type section of
  `foundations.md`.
- PROPOSED: The unlock uses the banner's form. The badge takes the check icon's place and
  keeps its tier frame. The title is the achievement name as the source gives it. The fact
  line reads "Unlocked · 10 pts" or "Hardcore · 25 pts". The connection fact line reads
  "Casual · 11 of 89 earned". The bottom edge is the countdown bar in the notice colour.

## Icons

### Icon set

- DECIDED: The icon set is Material Design Icons, the community set that RomM's web UI
  uses (`@mdi/font` 7.4.47, Apache 2.0). It replaces Google's Material icons. It has
  heavier strokes, is filled by default with an outline twin for most icons, has the widest
  gaming coverage (controllers, platforms, media, saves), and gives the same icon for the
  same thing in Argosy and RomM.
- Rejected: Phosphor (too thin, weak for a gaming frontend). Lucide has no filled set, and
  filled is critical.
- DECIDED: Outline at rest, filled when selected. Where an icon has no outline twin
  (books, search, sync, play among them), colour alone carries the selected state.
- PROPOSED: Pin the version and ship only the icons used, as vectors in the app. The
  project is believed to be slowing down and to plan dropping brand logos. Nobody has
  checked that.
- Carried: Today the code uses 253 distinct Google Material icons across 232 files, about
  1,090 call sites, in a mix of filled and outlined, plus 46 drawables. The move is
  mechanical but large.

### Animated status icons

- DECIDED: Notices and status use proper icons with light animation, for example a sync
  icon while a save syncs.
- DECIDED: A result icon animates in two beats. Two dots spin quickly around the circle and
  grow into the wrapping circle, a nearly solid line. The check or the exclamation mark
  then draws in.
- DECIDED: The working state starts as the two dots, which transition into the arrows. It
  stays as arrows until the work completes.
- PROPOSED: The arrows turn slowly while they hold. On completion the arrowheads retract
  and the arcs close into the wrapping circle before the mark draws.
- PROPOSED: Only the animated status icons and the controller glyphs are drawn by hand.
  Each status icon has working, done and failed states. Motion loops only while work is in
  flight, the resolve plays once, and reduced motion shows the end state. One icon per
  meaning, used everywhere that meaning appears.

### Icon use and kinds

- DECIDED: Lean on icons where they can carry the meaning. A state that already has a
  standard icon shows the icon, not a word in a fact line.
- DECIDED: Two kinds of icon, told apart by construction. An action icon has its arrow or
  mark built into the shape (cloud upload, cloud download, sync) and goes on buttons. A
  status icon is a base shape with a smaller mark at the bottom right (cloud with check,
  cloud with clock) and reports a state. A status is never shown with an action icon, and a
  button never carries a status icon.
- DECIDED: The icon stands alone where brevity matters. In a dot-separated fact line a
  save's status is its icon alone, in its status colour, at the end of the line. Where
  there is a row for it, in a pane or on game details, the icon leads and the word follows.
- PROPOSED: Fact rows in a pane or band lead with an icon (clock for play time, trophy for
  achievements, the save status icon), as the Columns band and game details already do.
- PROPOSED: 18 units is the smallest a status icon is drawn. At fact-line size, about 18
  units, the corner mark is very small and colour does much of the work. The owner judged
  it legible.

### Save status

- Carried, the shipped standard for save status
  (`ui/screens/gamedetail/components/SaveStatusRow.kt:41` and `:141`): eight states, each
  with one icon and a colour. Synced is a check, local newer is cloud upload, server newer
  is cloud download, local only is a save disk, pending upload is sync, needs resolution
  is an exclamation mark, no save is cloud off, not configured is an error mark.
- Carried, a fork: the quick menu has its own shorter list, `SaveSyncState { SYNCED,
  PENDING, LOCAL_ONLY }` (`ui/quickmenu/QuickMenuModels.kt:474`).
- DECIDED: One save status vocabulary serves every screen. The quick menu's three states
  fold into the eight.
- DECIDED: The mapping for the eight save states, all status icons from Material Design
  Icons. A cloud base means the server is part of the state. A disk base means this device
  only. The owner also accepted the corner mark's legibility in a fact line as rendered.

| State | Icon | Colour |
|---|---|---|
| Synced | `cloud-check` | good |
| Local newer | `cloud-arrow-up` | warning |
| Server newer | `cloud-arrow-down` | warning |
| Local only | `content-save` | text |
| Pending upload | `cloud-clock` | info |
| Needs resolution | `content-save-alert` | critical |
| No save | `content-save-off` | faint |
| Not configured | `cloud-cancel` | faint |

### Downloads screen

- Carried, Downloads as shipped (a survey, not re-verified line by line;
  `ui/screens/downloads/DownloadsScreen.kt`, `DownloadsViewModel.kt`,
  `data/download/DownloadManager.kt:113`). Consider it before proposing any change.
  - Eleven queue states: queued, waiting for storage, downloading, retrying, waiting for
    network, extracting, moving, paused, completed, failed, cancelled.
  - Three sections in fixed order: Active, Queued, Finished. The Active header renames
    itself to "Downloading", "Extracting" or "Moving to ROM Storage" and shows the summed
    speed. Failed rows sit under Finished.
  - One row per game, with a game's files and discs grouped under it.
  - A row shows cover, title, platform, a state icon at the end, and a body that changes
    by state: a bar with bytes done of total and speed while downloading, a striped
    working bar while extracting or moving, a muted bar when paused, "Need X, Available
    Y" in the critical colour when storage is short, and the failure reason when failed.
    No percent and no time left on the row.
  - Buttons: A pauses or resumes, opens a finished game, or opens Retry and Clear for a
    failed one. X cancels or removes. Y clears finished. RT starts all paused.
  - Rules in code only, no doc: one shared slot budget for games and media, a storage
    gate with fixed reserves, retry with backoff, about twenty named failure reasons.
  - Download state is drawn differently in at least six other places: cover tiles (ring
    with percent), library rows, two game details buttons, the Home footer, the quick
    panel and the notification. Queued alone has two icons, clock and hourglass. Waiting
    for storage and failed show nothing on tiles or library rows.
  - Three status vocabularies exist: the queue's eleven states, game details' ten, and a
    four-flag indicator for tiles.
- DECIDED: Downloads gets a conformity pass, not a redesign. Kept as shipped: how the
  progress bar behaves in each state, the state icons' meanings, and how information such
  as download speed is communicated.
- PROPOSED conformity changes: focus is the neutral fill, not a border and wash. Section
  headers are plain sans labels, not accent-coloured. The platform line is a fact line in
  normal case. Icons are redrawn from Material Design Icons with the same meanings.
- DECIDED: "Clear all" is a button in the Finished section's header.
- DECIDED: Every row has the cancel button in a fixed column so nothing shifts. On a
  finished row the button removes the entry. "Start all" is a button in the Active
  section's header.
- PROPOSED: Y and RT stop being shortcuts on this screen. This entry also proposes "Start
  all" as a button in the Active section's header, which the rule above already decides.
- DECIDED: Cancel is not tucked into a menu. It stays a visible control on the row.
- DECIDED: Cancel is a separate trash icon button to the right of the row, outside it,
  mapped to X. A on the row pauses or resumes. Right moves to the trash button, where A
  cancels. X cancels from the row in one press. Nothing changes height, and the bar and
  state icon stay together.
- DECIDED: The progress bar and the state icon stay together on the row and are never
  split by actions.
- Rejected: icon buttons between the bar and the state icon.
- PROPOSED: Touch uses the same row and taps its buttons. One build serves all three
  inputs, and nothing is drawn only for touch (`input.md`).
- Dropped, not to be built: the focused row growing taller
  with a labelled button strip below its content (shipped touch layout,
  `DownloadControlStrip`, `DownloadsScreen.kt:419`). The trash button replaces it "for
  controller and remote input".
- DECIDED: Cancel asks for confirmation only if progress was made. A queued download with
  nothing fetched cancels at once.
- DECIDED: The button is softly coloured at rest and takes its full colour only when
  active. The source's own reading, which the owner has not ruled on, is that the colour
  is the critical status colour and "active" means the row has focus.
- DECIDED: With the cancel button focused, Up and Down still work. They return focus to
  the main row above or below. Focus never travels up and down the cancel column.
- DECIDED, as a general rule: a secondary control beside a row is a side step. Left
  returns to its row. Up and Down leave it for the next row's main item. Focus never
  travels along a column of secondary controls.

### Download state outside the Downloads screen

- DECIDED: Download state outside the Downloads screen uses one short vocabulary of eight
  shown states. Each state is drawn the same way on every tile, row and button. The
  Downloads screen keeps the full eleven and its detail.

| Shown as | Covers these queue states | Mark on a tile or row | Main button |
|---|---|---|---|
| Not downloaded | no file on device | none | "Download" |
| Queued | queued | clock | "Queued" |
| Downloading | downloading | ring with percent | filling bar with percent, pauses on A |
| Stalled | retrying, waiting for network or server | see the Stalled rule below | "Pause", as Downloading (PROPOSED) |
| Extracting | extracting, moving | zip folder | "Extracting" |
| Paused | paused | pause, ring stilled and muted | "Resume" |
| Needs attention | waiting for storage, failed | alert in the critical colour | "Retry" when failed, "Free up space" when out of space |
| Installed | completed, on disk | check | "Play" |

- DECIDED: Waiting for network is a stalled download, its own shown state, not plain
  downloading. Stalled also covers retrying and waiting for the server. The waterline
  holds and the wave goes flat, the percent turns the warning colour, and the fact line
  gives the reason. It is not the critical colour, because it recovers without the player.
- DECIDED: "Needs attention" keeps one alert mark on tiles and rows, and its main button
  splits by cause. Failed shows "Retry", which queues the download again. No space shows
  "Free up space", which opens storage settings at the games list. The fact line keeps the
  numbers, "Need 2.8 GB, available 1.1 GB".
- DECIDED: The liquid fill on a downloading cover stays (`DownloadWaterFill`,
  `ui/components/DownloadProgressCover.kt:155`). The cover is greyscale above a rising,
  waving waterline and full colour below it. When paused the wave goes flat, since motion
  means progress. The ring badge is for artwork the fill cannot be drawn over.
- DECIDED: The installed check stays, because in a RomM library installed is the uncommon
  case. It is dropped in a view already filtered to games on this device, where every
  cover would carry it. Games that are not installed are never greyed out, since greyscale
  means "downloading, above the waterline".
- PROPOSED: The reason behind a collapsed state goes in the fact line of the pane or band,
  for example "Need 2.8 GB, available 1.1 GB", in the Downloads screen's own words.
- PROPOSED: Waiting for storage and failed show the alert mark on tiles and rows. Today
  they show nothing there, so a stuck download is invisible outside two screens.
- PROPOSED: Queued uses the clock everywhere. The hourglass on library rows goes.

## Customization and packs

- DECIDED: UI configurations are exportable and shareable, separate from the rest of the
  app's settings.
- DECIDED: No one else's theming spec is followed verbatim. Tokens and terminology are
  normalized.
- Carried from `THEMING.md`: no layout engine. Layout is chosen among first-party variants.
- PROPOSED: A configuration is one complete assignment of values to the fixed roles in the
  design contract. The shipped default is one such configuration.
- PROPOSED: Controls in Settings offer named, designed steps. Pack files may carry raw
  values, validated on import against contrast floors and size limits.
- PROPOSED: Packs carry values and assets only, never code. Assets map to named slots, such
  as a missing-cover image, a font and a focus sound.
- PROPOSED: A pack is a partial file. Anything it leaves out falls back to the default. The
  player's own choices apply on top of the pack and are not part of it.
- PROPOSED: Templating is the default configuration exported as a starter file with every
  role listed.
- Note: IceBreaker, a community desktop port of Argosy, reads `tokens.json`. Its maintainer
  adapts to what changes here. The port's migration cost is not a design constraint.

## Open

- OPEN: Whether the token source and pack files use the DTCG file shape.
