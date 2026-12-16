# Structure

Covers the app's structure, the four Home layouts (Columns, the carousel, the Games grid
and the custom grid), the inputs they share, and the nav drawer.

Statuses: DECIDED means the owner ruled on it. PROPOSED is drafted and not ruled. OPEN is
a question with no answer. Carried restates a fact or rule from the shipped app or the
existing records that the redesign keeps. `SKILL.md` maps each "section N" to
its file.

## App structure

- DECIDED (direction): Home styles are open to rethinking. The app can be authoritative
  about what it offers while leaving players some control.
- DECIDED: Home is games-only, as it has always been. Its doors are sets of games, not
  pages. Music and Apps do not become doors unless a compelling redesign appears.
- PROPOSED: Home is a set of doors (sections). The picked thing grows into the next view.
  A door widens into its section, a tile grows into the game screen, and the game's art
  becomes the launch screen. B reverses each step.
- PROPOSED: Destinations sort into three kinds.
  - Content becomes doors: Library, Collections, Favorites, platforms. The proposal also
    listed Music and Apps, and the games-only ruling above withdraws those two.
  - State moves to the quick panel: Downloads, Library Sync, Save Sync. Per-game save
    state lives with the game.
  - Settings stays its own place.
- PROPOSED: Structure is fixed and content and dress are the player's. The fixed parts
  are the door model, the button map and where things live. The player's parts are which
  doors exist and their order, how doors are arranged (first-party variants), how an open
  section looks, and the theme.

## Home layouts

- Carried: Home has four layouts today, `HomeLayoutKind { CAROUSEL, AUTO_GRID,
  CUSTOM_GRID, COLUMNS }` (`domain/model/HomeLayout.kt:6`). The carousel came first, with
  minimal metadata. Its later heavy customisation left large empty areas and was never
  revisited.
- DECIDED: Home has four layouts: Columns, the carousel, Games and the custom grid,
  matching the shipped `HomeLayoutKind`. The carousel's design is in section 9 and the
  Home Draft.
- DECIDED: Columns stays the default Home. The owner calls it the most functional and
  console-like of the four layouts and wants it improved, not replaced.

## Rules for every Home layout

- DECIDED: Home's choices live in two places, the Settings screen and the Home Settings
  row in the Options menu. There is no View button on the Home grid. The owner's words:
  "the view button has no access other than touch. It belongs in settings and the options
  menu." A control that only touch can reach is not allowed, since a controller or remote
  has no way to it. Select, or a long press, opens Options on the focused game. Its last
  row, Home Settings, opens the layout's choices over the live screen. The Library's own
  "View" proposal in section 11 is a separate screen and this ruling does not touch it.
- DECIDED: A setting chooses what Confirm does on a game. The owner's words: "an option
  in the navigation/input settings so users can change A to either Play or open Details
  (enum toggle Play[default] / Details)". It lives with the navigation and input
  settings, has two values, and defaults to Play.
- DECIDED: The Confirm setting applies everywhere a game takes Confirm: the Games grid,
  the carousel's cover row, Columns and the Library.
- PROPOSED: "Play" means the game's primary action, so it reads Resume, Continue, Play or
  Download by the game's state.
- DECIDED: The hold on a game differs by input, as `input.md` rules. On a gamepad, holding
  A runs the unchosen action and Select opens Options. On a remote, holding OK opens
  Options. On touch, a long press opens Options.
- PROPOSED: Options lists Play and Details first. Opened from a game, the menu starts
  with focus on whichever of the two Confirm does not do. So a remote reaches the
  unchosen action with hold OK then OK, and touch with a long press then a tap.

## Rule for every screen

- DECIDED (applies to every screen): Any scrollable area fades out at each edge where a
  scroll is possible, horizontal and vertical. The owner's words: "Any scrollable area
  should have the faded edges where a scroll is possible". An edge fades only while there
  is more content past it. An edge with nothing past it stays sharp. The Games Grid Draft
  draws it for the grid in both directions and for the list, and the Home Draft draws it
  for the carousel's cover row. The drafts do not yet show it on the other drawn screens,
  such as the R3 panel, the drawer and the list modal.
- DECIDED (2026-12-11): Every page draws the theme backdrop behind it. The owner's words:
  "collections doesn't have the backdrop, same for social". The app draws it once behind
  the pages listed in `ui/navigation/SharedBackdrop.kt`. Home, Settings and the music
  screens draw their own, and Game Details shows the game's art. A new page joins that
  list unless it has a reason to paint its own.

## Columns

- DECIDED: In Columns, art follows its shape. An unfocused door is tall and narrow, so it
  shows its game's cover, which is portrait. When the door takes focus it widens and
  crossfades from the cover to the game's background art, which is landscape, and the
  band below draws the cover. Each picture shows where its shape fits, so no cropping
  tricks are needed.
- DECIDED: The band keeps the cover. It is where the focused game's cover lands.
- DECIDED (2026-12-14): The band's cover is larger (owner: "the cover art should be larger...
  we have room for it"). PROPOSED: it is 116 wide and grows down to the band's bottom edge,
  so its top stays clear of the column captions. The portrait layout keeps 82.
- PROPOSED: Columns refinements. A narrow door carries its name and one fact as a caption
  over the cover, and no game title text. The band carries the cover, the title, three
  plain fact lines and the weekly play chart. LB and RB step the doors, matching every
  other screen, where today the triggers do.
- Carried: Home already plays a preview clip on the focused game
  (`HomeVideoPreviewDelegate.kt`). In Columns the clip can expand to fill the screen.

- DECIDED (2026-12-12): The focused column's name and reason sit at the top left of the
  screen, in the header row the carousel's section list uses, not on the column's art.
  The name is large and the reason small and faded, the inverse of the title-series form.
  They keep the kicker colours (accent while focused) and sit on a soft corner scrim
  (`scrimLabel*` tokens). Every other column keeps its name and reason at its bottom. The
  owner: "only the current up there. The rest stay to the bottom of their columns."
- DECIDED (2026-12-12): The bottom captions stay above the info band. At Large they rise
  to clear it (`captionBandGapDp`).
- DECIDED (2026-12-12): The focused column fits its band into its real height. The play
  graph drops first, then the last-played line, before the title is squeezed. The title
  gets at most two lines.
- DECIDED (2026-12-12): On Columns and the carousel the status pill drops the track name,
  so the header row keeps its room. Elsewhere the track name drops only when the pill
  cannot fit its capped width.
- DECIDED (2026-12-13): Columns has a column of recommended games, as the other Home
  layouts have a recommended row (owner: "make sure columns has our recommended games
  section"). PROPOSED: it is named Picks, sits after Continue, and has its own show or hide
  row in the Columns settings.

The Confirm setting and the count control proposal (under Games grid) also apply to
Columns.

## Carousel

- Carried: Home Settings is the last Options row, set apart by a divider since it is
  about Home and not the focused game. On the carousel it opens the glass panel with the
  carousel's choices, which redraw Home as they change. The Home Draft offers one choice,
  Game info (Ratings, or Ratings and play). The same settings also sit in the Settings
  screen. The draft once offered a Button focus choice. It went when the carousel's
  button row was removed (section 9).

- DECIDED (2026-12-12): The section list ends where the status pill begins and keeps the
  current platform in view. The current platform takes the selected-tab fill with primary
  text, and its neighbours are secondary text.

The carousel's own design is in section 9. The edge fade and the Confirm setting above
apply to its cover row.

## Games grid

### The set and its settings

- DECIDED: "Games" is the automatic grid reworked onto the games view (the Library's
  screen), with its own predefined rules kept separate from the Library. Its switcher
  cycles the Home doors. It shows as a grid or a list, so there is no separate option to
  open Home to the Library. It opens on its saved rule and view every time and does not
  remember Library filters.
- DECIDED (owner leaning, "maybe keep"): The automatic grid stays, as the Games grid
  above. Its focused mode shows a limited set and puts installed games and favorites
  first, which the Library does not do. Its infinite mode shows everything. The set's
  order is Home's default sort, "Local and recent", ruled later in this file. The
  shipped pick by rating is replaced by it.
- Carried: the Library ranks nothing. It only lifts installed games and favorites into
  their own sections at the top.
- DECIDED: The focused rule's count is adjustable: 5, 10, 20, 30 or 40. The small counts
  are for players who want a minimal Home without choice paralysis.
- PROPOSED: The count and "everything" are one control, "5, 10, 20, 30, 40, All", in
  place of a separate focused or infinite switch. The count belongs to the door rule, so
  Columns uses it too.
- DECIDED: The Games grid keeps much of what players can set on the automatic grid today.
  The owner's words: "we wanna allow much of the current functionality we allow users to
  toggle, too... grid density, scroll direction, counts... etc". Scroll direction is not
  dropped. Shipped today (`AutoGridConfig`): the scroll axis (vertical or horizontal),
  the lane count (the density), show titles, and show all games (the focused set or
  everything).
- Note (no status in the source): the rework retires the file
  `ui/components/HomeAutoGrid.kt`, since the Games grid is built on the games view. The
  layout itself stays. Players on the old grid need their settings migrated and a release
  note.
- Carried: the Games Grid Draft, https://claude.ai/artifact/98misYbVCcv3K1Yz8PnN19
  (source `scratchpad/feel/argosy-grid-draft.html`), is the mock the owner asked for. It
  holds six choices: layout (grid or list), density (three steps), scroll (vertical or
  horizontal), how many games (5 to 40 or All), titles under covers, and the details pane
  (the 60/40 split). It uses the settled style: dimmed game art behind, the Box Art frame
  on the focused cover, the running line, the glass drawer, and the play transition into
  loading. The six choices open from Home Settings.
- DECIDED: Home's Games grid and the Library's games view share one view structure (sort,
  filters, grid or list, density) and keep separate settings. Home has its own defaults
  and is configured apart from the Library. The owner's words: "Maybe they want a list on
  home and the grid with details in library." The same panel opens in both places and
  each writes its own copy. Not designed: whether each copy is one answer for the place
  or one per set within it.
- DECIDED: Home's Games grid defaults to a grid with no details pane and larger covers
  than the Library's default. The exact cover size is for a device.
- DECIDED: Home's default sort is last played with the favourite and installed priority
  built in. The owner's words: "Last Played with the favorites and installed priority
  baked in as well. (Local and recent sort)". The priority is the one Home already uses
  and the Library's cover fan follows: installed and favourite, installed, favourite,
  then the rest, with last played ordering each tier.
- Carried: the nine shipped sort options (`data/model/SortOption.kt`) include Last Played
  but no sort with that priority.
- DECIDED: "Local and recent" is a named sort in the list, the tenth, on Home and in the
  Library.
- PROPOSED: The jump list groups for "Local and recent" are the four tiers, since every
  sort has groups.

### Details pane

- DECIDED: The details pane is the same in grid and list, with no cover in it. The list's
  own covers and rows are larger to carry the picture: list covers are 4.35 by 5.8 units
  in 7 unit rows.
- Carried: the list carries its own covers, so the pane has no need to supply the
  picture. The older proposal to show a cover in the list-mode pane came from a list
  that was titles only.
- DECIDED: The details pane carries no buttons in any view. Confirm acts on the focused
  game and the Options menu holds every other action, as in the Library. The pane is
  read-only everywhere.
- DECIDED: The Games grid concept stands, with this title rule. The owner's words: "I
  think we need the title in the metadata area to follow our title display rules but in
  the list not". The pane's title follows section 3 (`GameTitle.kt`): the series name on
  its own smaller line above the entry title, one line at full size where it fits, then
  at 85 percent, then two end-weighted lines. A list row shows the whole title on one
  line, unsplit.
- Carried: each list row has a second line (platform, year, genre) and shows last played
  or Running beside the rating. The pane's table of rows lists completion and
  achievements with a bar, then players, saves, states and developer. Time played and the
  play count are made up in the draft.
- Carried: the pane has a play block above the facts. Its heading is time played with the
  play count. Under that sit the 14 weekly bars from Columns and a last-played line. The
  bars are hidden when no play falls inside the 14 weeks. The whole block is absent for
  an unplayed game. Time played, plays and last played are not in the table of rows. The
  weekly values in the draft are made up.
- Carried: the owner on the list beside the pane: "It might be better to dedup the lead
  metadata in this case". In list layout the pane drops the platform, year and genre
  line and the row keeps it, where it helps scanning. The grid's pane keeps the line,
  since a cover does not say it. The rating and last played still appear in both. Which
  side drops the line is the drafter's reading, not a ruling.
- Carried: the owner: "I think this works better on 4:3 because it offers more space for
  the larger title text and metadata". The draft has a Screen switch that shows the grid,
  the list and the pane at 4:3 (960 by 720 units). The pane keeps its 40 percent share
  there.
- DECIDED: The details pane stays at 4:3. The section 11 proposal that "At 4:3 there is
  no pane" is replaced.

### Titles

- DECIDED: "Show titles" stays as a player choice, by this rule.
  - Pane open: the toggle puts a title under each cover, or none.
  - Pane closed: the focused game's title is always at the top of the screen, and the
    same toggle adds a title under each cover.
  - List layout: no title at the top and none under covers, and the settings do not offer
    the toggle there.
  - With the pane closed and titles on, the focused game's name shows twice. The owner:
    "repeat is fine or fade out below the cover is also good". The draft fades the title
    under the focused cover while the top title is showing.
  - A setting that does not apply to the current layout is left out of Home Settings, not
    shown greyed. In list layout that removes Density, Scroll and Titles under covers.
  - The draft centres the top title in the header with the platform, year and genre under
    it. That placement and second line are not ruled.

### Jump list

- DECIDED: Home's grid keeps the alphabetical jump list. The triggers jump a letter. Left
  from the first column moves focus onto the list (the section 11 proposal). Up and Down
  step through letters that have games. Right or Confirm returns to the games. The
  focused letter takes the tinted fill, and the grid's focus frame goes neutral while
  focus is on the list.
- DECIDED: The jump list shows on every set, grouped by the set's sort, the same way the
  Library groups. The owner's words: "We should have groupings for all sorts, so I'd keep
  them the same as the library". It is not limited to A to Z sets.
- Carried: the Library's groups per sort live in `data/model/SortOption.kt`. Title gives
  letters with "#" last. Rating gives 90+, 80+, 70+, 60+, 50+, <50, N/A. Last played
  gives Today, Week, Month, Year, Older, Never. Recently added gives Week, Month, Year,
  Older. Release year gives decades. Play count, play time, user rating and difficulty
  have their own tiers there. Home uses these labels unchanged.
- PROPOSED: A jump list with word labels takes a wider column than the letter list, and
  the grid's left edge moves right to make room. The Games Grid Draft draws it on
  Continue (last played) and Top Rated (rating).

## Custom grid

- DECIDED (2026-12-12): In edit mode the bottom card strip sits above the corner hints,
  and the grid preview shrinks to make room.
- DECIDED: The custom grid is the one place the app acts like an Android home app. The
  player arranges pages, free placement, folders, widgets, stickers and app icons by
  hand.
- PROPOSED: The custom grid is the second Home mode. It keeps the design language, the
  button map and the game transitions, and a door can be placed on it as a tile.
- DECIDED: The custom grid needs no separate 4:3 design. The owner's words: "no, 4:3
  should work the same".
- PROPOSED (mock): the Custom Grid Draft, a playable browsing view at
  https://claude.ai/artifact/M9kGrRD38HtjrYUxD7b2SR. It shows hand-arranged pages on an 8
  by 4 grid: picture tiles at one cell wide, facts beside the picture when wide,
  card-stack rows with a position count, a mosaic folder, app tiles, widgets, the Box Art
  frame as focus, and the backdrop following the focused game. It draws no buttons, like
  the other Home layouts. It does not draw 4:3.

### Tiles and shape

- DECIDED (shipped, kept): Custom grid tiles resize, and the shape decides the content.
  Making a game tile taller makes its picture bigger. Making it wider puts its metadata
  beside the picture.
- PROPOSED: That rule, "height adds picture, width adds information", extends to every
  subject. A collection or library link is a small stack at one cell and the carousel row
  when wide. A folder follows its own entry under Folders. A widget adds facts with width
  and a chart or list with height.
- PROPOSED: The facts beside a wide tile use the Home band's language (title, a short
  tag, up to three plain fact lines) in place of a table of label and value rows.
- Carried: the focus frame and glow on a grid tile take their style from the player's Box
  Art settings, so their colour is the player's choice and can be made static. The fault
  is elsewhere. Tile backgrounds are translucent, and the app draws the focus glow behind
  the tile, so it shows through as a coloured fill across the whole tile. On a full-width
  row that washes the row in colour.
- PROPOSED fix (owner's idea): cut the tile's own shape out of the glow, so the glow only
  shows outside the tile's edge. PROPOSED addition: a focused tile that has a panel also
  takes the standard focus fill, so its background reads the same as focus elsewhere.

### Rows (library links and collections)

- Carried: collection and library link rows are carousels. A activates the row and moves
  a focus inside it. B leaves.
- DECIDED (owner's original spec): The row is a stack of cards whose cards are covers.
  Covers already passed sit in a pile at the left. Covers still to come sit in a pile at
  the right. The one cover being looked at sits alone between them. No cover changes
  size, and little of each piled cover shows. Empty space on both sides of the middle
  cover is what marks it. The shipped row's fading, shrinking and see-through covers were
  added later and are not part of this spec.
- DECIDED: The covers in a library link or collection row fill the full height of the
  grid rows the tile is given. They are the same size as any other tile of that height,
  so a one-row tile shows one-row covers and a two-row tile shows two-row covers. Today
  they sit smaller inside the row. The slipped-out card stack effect stays.
- DECIDED: Moving from the grid into a row. The row takes focus as one tile. A goes
  inside, where Left and Right shift the list and A on the middle cover runs its main
  action. B steps back out and the list keeps its place. The row never captures Left and
  Right just because focus moved onto it.
- DECIDED, with a reservation: focus on the row and on its middle cover is shown by lift.
  The owner does not like size as a focus signal in general and accepts it here. Treat
  lift as limited to covers and cover stacks, and do not spread it to other controls.
- DECIDED: The full list behind a row must be quick to reach. It is never only at the far
  end of the list.
- DECIDED: Holding A on a row opens a short options menu on every device, "Open all N
  games" first and "Edit Home" last. Today holding A on a single-screen device goes
  straight to the editor, and only dual-screen devices get a menu, so on rows this adds
  one press to reach the editor.
- PROPOSED: Y on the focused row is the shortcut for the same "Open". The end-of-list
  card stays as well.
- PROPOSED: Up and Down leave the row while inside it, moving to the tile above or below.
- DECIDED: A pile has a maximum width, about two covers wide on a wide row, and shows
  only as many slivers as fit. The
  rest of a long list is in the pile but not drawn, the way a real stack of cards does
  not get wider as it gets deeper. A list of 5 and a list of 500 take the same space, so
  nothing needs to fade or shrink. A small count, such as "12 of 240", gives the
  position.
- DECIDED (accepted with the drawn samples, see the next rule): A row spends extra width
  two ways. The piles sit at the tile's two edges with
  the current cover centred. On a wide row the piles fan out, showing up to five covers
  each with more of every cover visible. The gaps beside the current cover carry text.
  The row's name, count and position sit on the left. The current game's title, platform,
  year and up to three facts sit on the right. This is the shape rule, "width adds
  information", applied to rows. The pile is capped at about two covers wide.
- DECIDED: Rows work at every size the Custom Grid Draft drew. The draft showed rows one cell tall at four, five and eight wide, two
  tall at three, five and eight wide, and three tall at eight wide. The owner's words:
  "Honestly, all the samples you set up look good". That acceptance covers the fanned
  piles and the text in the gaps. When the gaps are too thin for text, the row shows
  covers only.
- DECIDED: A row's smallest shape is a square. Its width in cells is never less than its
  height in cells. The owner's words: "if you wanna limit it to minimum square, that's a
  good call". The editor refuses a resize that would make a row taller than it is wide.
- DECIDED: When a pile is full, the sliver at its far edge fades and slides a little
  farther out as it leaves. It is at the edge of the player's attention, which stays on
  the middle cover, so the exit can be this quiet.
- PROPOSED: Piled covers are opaque. With covers filling the tile, the row needs no panel
  of its own behind them.

### Folders

- Carried (`domain/model/HomeTile.kt`, `ui/components/GridEditorModels.kt`): a folder is
  a container, not a carousel. A opens it as its own level. The player fills it by hand
  with any tiles, or a rule fills it, which makes it an auto-folder of games. Its editor
  cards are Cover (mosaic, picture or sticker), Outline, Show name, Backdrop for the
  opened view (none, blurred cover or picture), Accent (theme plus five colours) and
  Member size. Collections and library links have a separate Look card (cover or stack)
  and a default-or-custom cover.
- Rejected: a wide folder as a carousel row. A folder holds apps and other tiles as well
  as games, and it opens.
- PROPOSED: A folder under the shape rule. With a picture or sticker cover it is a
  picture tile, and both height and width give the art more room. With a mosaic cover,
  more room shows more members. When wide, and "Show name" is on, the name and count sit
  beside it.
- PROPOSED: An auto-folder and a library link are built on the same filters
  (`LibraryLinkFilters`) and differ only in how they show. One Look card could serve
  folders, collections and library links with four values: Mosaic, Picture, Sticker and
  Stack. Stack is the look A goes inside. The other three are looks A opens.
- PROPOSED (mock): in the Custom Grid Draft, A on a folder opens it as a glass panel of
  its members over the dimmed page, and B closes it.

### Widgets

- DECIDED: Social and Check-In are drawer destinations, and each can also sit on the
  custom grid as a widget. The owner's words: "Social could have a mini feed widget.
  Check-in as well."
- PROPOSED: The Friends widget lists the newest friend posts, one per cell of height.
  Each post is a card that stretches to share the tile's height, with the avatar, name,
  what happened, when, and the game's cover filling the card's left edge. A post is a
  card and not a list row. The Check-In widget shows today's count and tickets over the
  latest travelers, each as the cover of their last game with their avatar, name and
  relationship word. A on either opens its screen.
- DECIDED: The Friends widget is a live feed whose posts open. The owner's words: "I'd
  let it work like an active feed you can open posts from".
- PROPOSED: The Friends widget follows the row rule. It takes focus as one tile. A goes
  inside. Up and Down step between posts, with the tinted fill on the focused card. A
  opens that post's page and B steps back out. Left and Right leave the widget. Check-In
  stays one tile that opens its screen until ruled otherwise.
- DECIDED: The feed widget is treated like a card-stack row in every respect. The owner's
  words: "Thats what I meant, treat it like the card stack". The row rulings apply to it.
  It scrolls with focus held in place. Its last card opens the full Social screen. The
  full screen is also quick to reach without going to the end (the hold A options menu
  and Y, as for rows). It keeps its place when the player steps out. The draft shows the
  step-in and not the scrolling or the end card.

### Inputs and edit mode

- DECIDED: On the custom grid, Back first backs out of a control state if focus is in
  one, such as inside a row or folder. The next press opens the nav. It does not return
  to the first page or tile first. The layout is the player's, and the app does not
  assert a starting position on it.
- DECIDED: The custom grid keeps the same inputs as every other Home layout. A, hold A,
  touch long press and remote long Confirm do there what they do everywhere else. The
  owner's words: "I wanna keep A and holdA and long press and long confirm as we have
  them everywhere else". The shipped behaviour, where hold A on a game tile opens the
  editor, is dropped. Do not build it.
- DECIDED: Edit mode on the custom grid is entered from Edit Home in the Options menu.
  The drawer's Edit Home and Settings' Edit Home row are shipped and stay.
- PROPOSED (not answered): hold A on an empty slot also enters edit mode.
- PROPOSED (mock): the Custom Grid Draft draws edit mode from an earlier approved
  direction. The page shrinks to make room. A level pill sits at the top (Tile, Page,
  All pages). One strip of setting cards sits at the bottom. Empty slots are outlined. A
  lifts a tile and the d-pad moves it. Down past the last row reaches the cards and Up
  past the first reaches the pill. The draft's way into edit mode (H, Start, or a page
  button) is a placeholder. The entry ruling above replaces it.
- DEFERRED: a double-press Back shortcut into edit mode. The owner's words: "Double back
  is off the table for now". If it returns, the proposed guard is that both presses must
  land on the Home root with nothing to back out of, so backing out of a folder, a row or
  another screen cannot trip it.

## Nav drawer

- DECIDED: The nav drawer stays. It is how a player moves between pages in every Home
  layout, and the grid layouts depend on it.
- DECIDED: Back on Home has two jobs, in this order. First it returns focus to Recent,
  Home's starting position. Pressed again from there, it opens the nav drawer, and Back
  closes it. This is the d-pad path to the drawer, since a remote has no Start. The
  custom grid has its own Back rule, under Custom grid.
- PROPOSED: "Recent" means the first door on Columns and the saved rule's first game on
  Games.
- PROPOSED: The same holds on every device, so B at the root of Home toggles the drawer
  on a handheld too. Start stays the shortcut from anywhere.
- Rejected: Left at the leading edge opens the drawer.
- Carried: there are 13 top-level pages today (`ui/navigation/NavRing.kt:14`): Home,
  Social, QuayPass, Collections, Library, Media, Music, Downloads, Sync monitor, Save
  sync, Apps, Running and Settings.

Social and Check-In are drawer destinations (under Widgets). The drawer's Edit Home stays
(under Inputs and edit mode).

## Open

- OPEN: Whether the player's Box Art frame on a focused grid tile is exempt from the rule
  that focus is never an outline.
