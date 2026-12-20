# Game details

Covers the Game details screen: the section rail, the cover, Overview and its button row,
the Options panel, the sections, achievements, and Documents with RomM notes.

## Shipped screen

- Carried (code read 2026-12-10): `buildMoreOptions` in `GameDetailModels.kt` builds at
  most 21 Options rows, plus four in Ratings and Status. The shipped screen is one
  scrolling page with a left list that mixes actions (Play, Stream, Move to Display,
  Saves, Favorite, Privacy, Per-Game Settings, Options, Close game) with section jumps.
  It also has a running-game panel with the last frame, ten download states on the main
  button, a Start Game modal on Y (Continue or New Game, Casual or Hardcore, Play
  without syncing), a friends pill, a gameplay video among the screenshots, a "Not on
  RomM" label, Prev and Next game on LB and RB, and ten Per-Game Settings rows.

## Layout and movement

- DECIDED: A section rail on the left and one section at full size on the right. Moving
  along the rail swaps the right side to that section. It does not scroll one long page.
  The left bar shows focus without large background changes or rings.
- Rejected: a row of cards along the bottom, and a top tab strip.
- DECIDED: Rail rows keep their icons. The rail lists only sections, each shown only when
  the game has it: Overview, Screenshots, Achievements, Documents, Reviews, Related.
- DECIDED: Movement follows the media page's seasons and episodes
  (`ui/screens/media/MediaModels.kt:22`). Up and down move along the rail. Right enters
  the section. Left at the section's leading edge returns to the rail. LB and RB step the
  rail as a shortcut.
- DECIDED: LB and RB step the rail, and moving focus left returns to it. The shipped Prev
  and Next game on LB and RB is dropped from this screen and not to be built.
- DECIDED: Game Details is closed for the design review. The pickers behind the Options
  rows follow the settled overlay menu style and are not drawn. 4:3 is the same layout,
  narrower, as ruled for the custom grid.

## Cover

- DECIDED (applies to every detail page): The cover is a staple element. Game details
  shows the game's cover beside the title on Overview, and a small cover by the title on
  every other section. A game with no art shows a plain cover tile carrying its title.
  The cartridge picture that stood in for missing art on that page is removed.
- DECIDED (2026-12-12): Game details draws its cover as a 3D box or in the art's own
  proportions, never cropped to the Box Art shape. The owner's words: "Covers on that screen
  should either be native or 3D".
- BUILT: The 3D box shows whenever the game has one, whatever Home and the Library draw.
  On Overview a box built from scans turns, as on the showcase. The cover keeps one fixed
  space for every game, so nothing beside or below it moves.

## Overview

- DECIDED (2026-12-11, on the built screen): The play block shows all three times to beat
  when the game has them: Main Story, Main + Extras and Completionist. The first build
  kept only the main time, and the owner said "You can add the times back, they are
  useful". Each is a row with the player's own time set against it. A game with none of
  them shows none.

- DECIDED: Overview holds the title, one row of three buttons under it, the state facts
  as plain lines with an icon each, the description and one line of metadata. "Favorite"
  and "Options" are focusable buttons so a remote reaches them.
- DECIDED: The button row reads Play, Favorite, Options, with the main action first and
  focus starting on it. The owner's words: "why is play the _last_ option? play, fav,
  options". The row is left-aligned under the state lines. The general rule that a button
  row is right-aligned with the positive action rightmost is unchanged for other details
  and for modals. Whether it should follow is not ruled.
- DECIDED (owner on Nova, 2026-12-11: "maybe we need to stack Play/Download over the other
  2 buttons", "doesn't have to fill the WHOLE row, but at least be a matched width", "we
  need up/down to be smart with the flexible layout"): when the three buttons do not fit
  one row, Play stacks over Favorite and Options. The two lines share one width, the
  wider of Play or the pair, and the pair splits it evenly. Up and Down move between the
  lines, and Left and Right stay within a line. Rejected: truncating a label ("Op...").
- DECIDED: The owner accepted the rest of the Game Details proposal. That covers the
  draft as drawn in version 3 and these proposed entries: the state lines on Overview,
  the play block and the running game's last frame at the right, the grouped Options
  panel (Play, Saves, This Game, Game Data, Remove), full sections with a small cover and
  title, and the note handling.
- PROPOSED (mock): the Game Details Draft, playable at
  https://claude.ai/artifact/Bz7EKb2i4FmwtBQFcf79zY. The rail lists sections only.
  Overview has the cover beside the title, the facts, state lines with an icon each, and
  one row of Play, Favorite and Options with focus on Play. The Columns play block and,
  for a running game, its last frame sit at the right. Achievements, Documents, Reviews,
  Screenshots and Related are full sections with a small cover and title at the top.
  Scrolling lists fade at their edges. It shows three games, a rich running one, a
  typical one not downloaded, and a bare one with no metadata.
- PROPOSED placements for shipped features the entries above do not place: the running
  state, the save status, friends and "not downloaded" are state lines on Overview.
  Sync saves, Manage saves, Visible to friends, Per-game settings, Start options,
  Launch on display and the rest go in Options, grouped as Play, Saves, This Game, Game
  Data and Remove, with the destructive rows last.
- PROPOSED: A game with nothing scraped has one rail row, Overview, filled from owned
  data. "Metadata: No match" with a "Match" button sits in its rows.
- PROPOSED: The game's logo replaces the text title where logo art exists.

## Options panel

- DECIDED: Close game and Move to Display live in the Options panel, in a Running group
  at the top, shown only while the game runs. The group's rows and order are the owner's:
  "Resume, move to display, close". Resume leads, so Options opens focused on a safe row
  and Close game sits two rows down. Close game is destructive and drawn in red. The
  button row stays Play, Favorite, Options. With this group the Options groups run
  Running, Play, Saves, This Game, Game Data, Remove.

## Sections

- DECIDED: A section is the whole feature, not a summary. The achievements list, reviews
  and documents live in their sections and no longer open as overlays.

## Overview at Large

- DECIDED (2026-12-12): When the header runs out of width, the cover shrinks first (to
  `coverMinWidthDp`) so the info column keeps `infoMinWidthDp`. Next, Favorite and Options
  go icon-only, and only when the labelled buttons fit neither in a row nor stacked. The
  title wraps to three lines and never truncates mid-line. The platform line drops genre,
  then year, before it truncates the platform name.
- PROPOSED (2026-12-12): Under 640 units of screen width (`gameDetail.railLabelMinWidthDp`) the
  section rail shows its icons without labels. The title uses `screenTitle` instead of `hero`
  when the info column is still under `infoMinWidthDp`. The media detail page shares the rail.
- DECIDED (2026-12-12): With the hero on the other screen, the overview title wraps to two
  lines instead of truncating on one.

## Achievements

- DECIDED (2026-12-12): When a row is narrow, the unlock date moves under the description
  so the title keeps the width (`achievementDateInlineMinWidthDp`).

- DECIDED: Achievements keep their comments, as a read feature. A row shows its comment
  count and opens the comments. There is no writing.
- DECIDED: An achievement has three tiers, carried from
  `ui/components/AchievementBadge.kt:35`. Hardcore is the badge in full colour with a gold
  frame and glow. Softcore is full colour with a thin bronze frame. Locked is a greyscale
  badge with no frame. A row's title is the text colour on every tier. The points under the
  badge take the tier colour. Locked text sits at the 70 percent floor, not the shipped 50.
  The type (missable, progression, win condition) is an icon, not a coloured word pill.
- PROPOSED: Every section but Overview darkens the backdrop scrim's right end from 50 to 85
  percent (`scrimEndAlphaDense`), so locked rows stay readable over bright art. Overview
  keeps the lighter scrim.
- Carried: RetroAchievements has no secret flag on an achievement. Vendored rcheevos
  v12.2.1 defines four types (standard, missable, progression, win) and the only "Hidden"
  field it reads belongs to leaderboards (`rc_api_runtime.h:99`). Checked in the vendored
  source only, not against the live server.
- DECIDED: An achievement is shown as secret only where its source data marks it so.
  Where there is no indicator, a secret achievement is shown like any other locked one,
  and that is accepted. RetroAchievements has no indicator, so its rows are never hidden.
  Argosy does not guess.
- PROPOSED: Where a source does mark an achievement secret, the locked row swaps the
  greyscale badge for a lock icon, the title reads "Hidden achievement" and the description
  is left out until it is earned. Steam is the expected case. Its hidden flag is not
  verified against the Steam Web API, and the Steam data path is not scoped.
- PROPOSED: The achievements section shows the count, bar and points, a "Rarest unlocked"
  strip, a filter for all, unlocked and locked with counts, and rows with the badge, name,
  how to earn it, points, share of players and unlock date.

## Documents and RomM notes

- DECIDED: The Documents section also lists the game's RomM notes. They are a Notes group
  above Manuals and Guides.
- DECIDED: Notes can be written and edited in Argosy. The Notes group has a "New note"
  row.
- Carried (read from `../romm/backend/models/rom.py` at 11d04bfa5): a RomM note is a row
  in `rom_notes` with a title (up to 400 characters), one text body, a public flag and
  timestamps. A player can keep several per game, unique by title. Migration
  `0017_rom_notes` had a single text field per game and `0057_multi_notes` replaced it,
  so an older server has one untitled note. Argosy does not read notes today.
- Carried (`../romm/backend/endpoints/roms/notes.py`): reading notes needs the
  `roms.read` scope, and creating, updating or deleting one needs `roms.user.write`.
  Argosy already requests both (`data/remote/romm/RomMConnectionManager.kt:74`), so no
  new permission is needed.
- PROPOSED: opening a note shows its text in the section. Editing uses Argosy's
  controller keyboard on one text body, with the title and the private or shared
  switch as rows above it. Deleting a note is destructive and takes a confirm.
