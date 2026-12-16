# Library, games view and collections

Covers the Library landing grid of platforms, the games view that shows the games of any
set (the whole library, a platform, a collection or a Home door), the filter drawer, the
Library's Options panel and the Collections screen. The buttons on a game are in
content-general.md.

## Shipped Library

- Carried (code read 2026-12-10, `ui/screens/library/`): the shipped Library opens on a
  landing grid of platforms ("All Games" first, then platforms, then media libraries
  while a media account is signed in), where Y lifts a platform to reorder it. The
  games view has a platform stepper in the header, a chip row of active filters, the
  focused title, section headers by sort, and the section rail on the right. X opens a
  filter modal with eight tabs (Sort, Search, Source, Platform, Genre, Region, Players,
  Series). Search is a tab there and matches titles only. Layout, list style, density
  and box art are set only in Settings. A opens Details, Y toggles Favorite, and
  Select or hold A opens a quick menu of up to fifteen rows. Tiles show a platform tab
  on All Platforms, a favorite heart, a downloaded check, download progress and the
  running line. There is no multi-select.

## Opening screen

- DECIDED (owner intent): Argosy can open to the Library instead of Home. The player
  chooses.

## Landing

- DECIDED: A landing cell shows a fan of the platform's covers, picked in the order Home
  uses. The owner's words: "it should prioritize the same way home sorts its list
  (installed+favorite, installed, favorite, popular)". That is `ownershipTier` in
  `data/model/SortOption.kt`, then rating within a tier. The top-ranked cover is at the
  front.
- DECIDED: The platform's icon sits to the left of its name. Each landing cell draws the
  app's bundled icon (`app/src/main/assets/platforms/`) beside the name. All Games and
  the media libraries take a plain glyph in the same place.
- PROPOSED: The platform's icon also sits beside the set name in the games view header.
- DEFERRED: the dark platform icons stay as they are. No backing and no redraw until it
  is judged on a device.

## Games view

- DECIDED: The games view keeps the alphanumeric jump list. It sits on the left of the
  content.
- DECIDED: The jump list shows no trigger guides. LT and RT still jump through it, with no
  keycaps on the list and no "Jump" hint in the corner cluster.
- DECIDED: Favorite leaves Y in the Library and collections and lives in the Options
  menu. Today A opens details there and Y is Favorite.
- PROPOSED: Left from the first column moves focus into the jump list, so the triggers
  are never the only way to use it.
- PROPOSED: The header's title is the set switcher. LB and RB cycle it, and A on it opens
  the full list. A mono line under it gives the count, the sort and any active filters.
- PROPOSED: A pane beside the games follows focus and shows what a cover cannot: size on
  the device, playtime, last played, save state and achievements. In list mode it also
  shows the cover. The pane is read-only and stays at 4:3 (section 8).
- PROPOSED: Letter headers sit in the content.
- Dropped by the Games grid (section 8) and input (section 7) rulings, not to be built:
  the "View" button on X, buttons in the pane, hiding the pane at 4:3, Details on Y, and
  the lift-and-dim focus. Focus on a cover is the Box Art frame.

## Library Draft

- PROPOSED (mock): the Library Draft, playable at
  https://claude.ai/artifact/4o3Fzbc4gmtvVutWXMWZDH. The landing keeps the platform
  grid, each cell showing a fan of that platform's covers with its name and count, and
  keeps Y to reorder. The games view is the Games grid's: set name in the header as
  the switcher on LB and RB, a count and sort line with filter chips, the jump list on
  the left grouped by sort, section headers in the content, and the read-only pane.
  Tiles keep the shipped marks. Filter is a glass panel on X listing the eight
  categories with their current values, applied live. Options is the same panel style
  with the quick menu's rows, the destructive rows set apart, then Filter and Library
  Settings.

## Filter

- DECIDED: Filter is a drawer at 16:9 and may cover the whole screen at 4:3. It is not a
  modal. The owner's words: "filters is a very complex menu, too much for a modal but I
  don't want it covering the whole screen. A drawer on 16:9 is preferred and a full cover
  on 4:3 is acceptable". The shipped filter modal with eight tabs is dropped and not to
  be built.
- DECIDED: The two-column filter drawer stands.
- PROPOSED: The drawer is the glass panel from the right, about half the screen wide, in
  two columns. The left lists the eight categories with their current values. The right
  shows the focused category's options at once, with no drilling in. Up and Down move in
  a column, Right or Confirm enters the options, Left or Back returns. Picks apply live,
  and the games stay visible on the left. The 4:3 full cover is not drawn.
- PROPOSED: Clear All is a row under the categories, set apart by a gap and drawn only
  while a filter is on. Down from the last category reaches it and Confirm or a tap
  clears every filter and the sort. No draft draws it.

## Options panel

- DECIDED: The jump list sits on the left, and the Library's Options panel as drawn in
  the draft stands. It holds the shipped quick menu's rows, the destructive rows set
  apart, then Filter and Library Settings. The shipped section rail on the right of the
  games view is dropped and not to be built.

## Collections

- DECIDED: Collections stay shelves, refined to the new language. Each set is a
  full-width run of its own covers. The focused shelf opens up with the focus fill, its
  name and facts on one line, and a row of covers at full size running off the trailing
  edge. The others close down to a short band of dimmed, cropped covers with the name and
  count over the leading end. The sample of content is the focus.
- DECIDED (2026-12-11), replaces "running off the trailing edge" above: the open shelf
  stops at the page margin like the closed ones, and its covers fade at that edge. The
  owner's words: "Home extends too far to the right". Closed and open shelves sit on the
  shared see-through card fill (`pageCardFill()`), as Library cards and Social's cards,
  selected tab and chosen filters do. The owner's words: "Library, Collections, and the
  Social feed should be using the same lighter grey and transparency".
- Rejected: a grid of set tiles. The owner called it too generic.
- PROPOSED: One screen holds four sections on a text strip, "Yours", "Genres", "Game
  modes" and "Series", each with its count. This replaces the "Browse by" rows and the
  separate browser screen behind them. Long sections get the jump list on the left.
- PROPOSED: "New collection" is the last row in "Yours", marked with a plus.
- PROPOSED: A on a shelf opens it in the games view. The covers in the open shelf are
  focus stops. Right moves along them, and each takes the standard game buttons in
  `content-general.md`.
- PROPOSED: An action row carries its verb as a small button at the trailing end, with any
  value before it. A navigation row ends in a right chevron, a modal enum in a down chevron.

## Games view at Large

- DECIDED (2026-12-12): In the List layout the row gives way in this order. The date
  column drops first. Then the preview pane hides, once the list is below its minimum
  width. The cover and percent stay, and the title keeps a minimum width and wraps to two
  lines before it truncates. Download progress and Running still show when the date
  column drops.
- DECIDED (2026-12-12): In the Grid layout, the focused game's title in the header drops
  when the screen title would get less than `topTitleHeaderMinWidthDp`. It never draws
  over the screen title.

## Open

- OPEN: several bundled platform icons are drawn in dark greys (PlayStation 2, Genesis)
  and nearly vanish on the dark page.
