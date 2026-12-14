# Motion

Rules for motion in the redesigned UI, plus the rules filed beside them in the contract:
Columns and carousel Home, the launch, the backdrop, focus looks, overlay glass, menus,
the drawer, modals and danger actions.

Statuses: DECIDED is an owner ruling. PROPOSED is drafted and not ruled on. OPEN is an
unanswered question. Carried restates a fact or rule from the shipped app or the existing
records. Measured is a reading from a device capture. Numbers taken from a draft want
checking on a device.

## What motion is for

- DECIDED: The Columns motion is a strength to keep. Moving between sections, the offer
  of video, and opening a game are the most console-like part of the app.
- DECIDED: Motion is what sells the feel of the interface, and the Columns animations are
  its anchor. Everything else in the style is dressing. Dressing is felt out on moving
  dummy screens and is not judged from still boards.
- Carried: Still boards cannot show motion. The three still style boards missed the
  owner's intention for that reason.
- DECIDED: The moves that sell the feel are three. Sideways, the wide slot glides between
  sections. Up and down, the cover slides in on the vertical axis. And the launch. The
  owner said "the launch animations are important to get right".
- DECIDED: Every Home layout needs polish, Columns included. Columns' motion is the
  anchor, not a finished thing to copy as it stands. The owner's list of what feels
  unfinished is "maybe the background texture needs work, the orbs are way too strong,
  other backdrop effects just feel amateur, and lack visual separation".
- DECIDED: The overhaul gets a beta run when it is built. Rulings like the dropped button
  row can be revisited on what the beta shows.

## Measured motion in the shipped app

- Measured on the Odin3, 2026-12-06, from 20 fps sheets. Column moves settle in about
  250 ms at 120 fps. The focused column drops to black for a frame or two. Old and new
  titles overlap for about 100 ms. The stats arrive about 400 ms late. After the launch
  screen fades, one frame of Android chrome shows and the emulator's boot log is visible
  for about 22 seconds.
- Measured again at 120 fps, 2026-12-10. This reading corrects the first where they
  differ, because the 20 fps sheets missed the cover slide. On a Down move inside a
  column, the small cover in the info band slides vertically. The new cover enters about
  70 px above its place (at 1080p) and eases down in about 170 ms while the old one
  fades. The title and stats crossfade over about 100 ms. The column's art goes blank for
  about 4 frames, then fades in over more than 400 ms.
- Measured: Read motion from the capture at its native frame rate, never from a thinned
  sheet.
- Measured at 60 fps on the Odin3, the launch. The focused column's window widens from
  its own slot to fill the screen in about 250 ms. The neighbouring columns are pushed
  off both sides and the info band drops off the bottom, all done by about 280 ms. A
  status pill ("Checking saves") sits bottom left from the first frame. About 400 ms
  after the art fills the screen it dims, and the game's logo, title and Cancel fade in
  at the centre over about 200 ms. The pill changes to "Starting", then the screen fades
  to black over about 500 ms.

## Columns Home

- DECIDED: Columns go full height with faded ends.
- Carried: The owner's idea for the full-height columns was "restricting the text content
  inside to their current positions; having the top and bottom fade out instead of this
  hard cut they have". The Feel Lab (version 4) builds it as the Columns dial, "Full
  height, faded" beside "Framed". The art runs the whole height of the screen and fades
  to nothing over the top 18 percent and from 70 percent down. The section label, the
  caption and the row marks stay where they sit in the framed layout. The info band
  still covers the lower fade in that build.
- Carried: The focus column is screen-centre. The owner said "the focus column is
  supposed to be screen-center". The shipped Columns centres it.
- DECIDED: The Columns info band has no buttons and keeps the shipped play data. The
  owner said "drop the buttons. we don't have a way to navigate to them anyway". The
  shipped set is cover, title, platform line, rating and status on the left. On the
  right it is a Story bar with hours played of the estimate, a Trophies bar with the
  count, 14 weekly activity bars, and the last-played line. A game with no achievements
  or no play shows fewer rows.
- DECIDED: Columns take the Home Draft's vignette, biased low and left, so the info text
  stands out. It is the Feel Lab's Light option "Vignette, low and left", laid over the
  columns and under the info text. Its left side is lighter than the Home Draft's so it
  does not bury the columns. That lighter left side is the draft's choice, not ruled.
- Carried: The bottom gradient keeps its top reach, 38 percent of the height, and its
  dark part sits low. The owner said "it can extend to where it is at the topmost point,
  but the solid black stays solid too far up", so it ends in a long soft tail.
- DECIDED (2026-12-14): That gradient is 60 percent dark at the bottom edge and about 39
  percent at 11 percent up, so more of the art shows. The column art keeps its own fade at
  the bottom (owner: "Keep the column gradient"). This replaces the Feel Lab version 7
  values, which were solid at the edge.
- PROPOSED: Where a dock or bar lifts the info band, the bottom gradient lifts by the same
  amount. A soft dark spot sits behind the play data, so it reads over white art.
- DECIDED: Columns keeps its text low and left, though the carousel and the Games grid
  put game data on the right.
- DECIDED: The Columns play animation. The art is laid out at full-screen size and never
  scales or moves. Each column is a window onto its own art. Play widens the focused
  window to the whole screen while the other columns and the info leave. The result is
  already the loading screen's picture, so there is no cut between the two.
- DECIDED: The full-screen-size art is centred in its own column and travels with it. The
  owner said "the image stays centered within the column and screen-centered when
  focused". The focused column sits at screen centre, so its art is already where the
  loading screen's picture is. Widening the window from the centre on play moves nothing.
  Rejected: pinning every column's art to the screen.
- DECIDED: This is how Columns works. It covers the full-height columns with faded ends,
  text at its framed positions, the focused column at screen centre, full-screen-size art
  centred in each column, the low-and-left vignette, the info band with play data and no
  buttons, and the play animation that widens the window into the loading screen.
- DECIDED: The Columns style is this set of Feel Lab settings, on version 10. "Columns:
  Full height, faded · Shape: Tight · Material: Flat · Depth: Layered · Light: Vignette,
  low and left · Ambience: Orbs, two layers · Motion: Weighted · Type voice: Geometric".
  Flat material means the info band has no plate of its own and its text sits on the
  vignette. The two-layer orbs with the dust-and-pixies small layer are accepted with it.
  These are the Feel Lab's defaults.

## Launch

- DECIDED: At launch, the game's art stays up as a cover until the game is ready, so the
  player does not watch an emulator boot. If the emulator needs input, such as controller
  assignment, the cover gets out of the way.
- DECIDED (2026-12-13): A launch from any screen fills the screen with the game's art, not
  only a launch from Columns. The owner's report was "Game details, collections, and
  library show black behind the cover art". The art is the game's background, or its cover
  when it has no background. It stays through the hand-off to the game.
- PROPOSED: Signals for the cover leaving, cheapest first, are any button press, a new
  window appearing, a change in the picture, and a cap learned from past launches of that
  game. When in doubt the cover leaves. It shrinks into the notice band, which shows the
  cover art and "Starting" with the game's name.
- DECIDED: The carousel's play. The backdrop is already the loading picture, so the
  transition only hides the metadata and the game row. On play the title and stats
  leave, the cover row drops, the top row lifts and the vignette fades. Then the loading
  text arrives as on Columns. The status pill arrives at once, and the dim, title and
  Cancel about 400 ms after.

## Backdrop and orbs

- Carried (`HomeBackgroundMode`, `BackdropPreset`): The Home backdrop today is either
  game art or a pattern. The patterns are Dots, Scanlines, Hex, Icon Grid, Platforms and
  Cover Glow, with edge styles, vertex icons and Drift or Sway motion. In the Odin3
  capture the colour glow fills the whole screen at full saturation. The columns, the
  info band and the footer all sit directly on it with no plate or band between them.
- DECIDED: The orbs exist to give the screen life. The owner said "The orbs are supposed
  to give is some feeling of life, like the wave backdrop of the PSP home screen". They
  stay as a living backdrop. The work is on their strength, not on removing them.
- Carried (`ui/components/CoverGlowBackdrop.kt`): The orbs are soft circles in colours
  taken from the cover. Each drifts on its own closed loop over an opaque base, with a
  debounced crossfade when the palette changes.
- PROPOSED: At today's strength the orbs overlap into one even wash, so their drift is
  hard to see and the life they are for is lost.
- Carried: The orbs come in two layers. The owner said "the larger orbs would be a softer
  tone while smaller, slightly more active orbs could be the brighter colors. Maybe they
  are more active as the user touches controls or something". The Feel Lab builds it as
  the Ambience option "Orbs, two layers", beside "Orbs today". It has three large orbs in
  a muted tone on slow loops and small bright orbs on faster loops. Each input speeds the
  small ones up for about a second before they settle. The numbers are the draft's and
  untested on a device.
- Carried: The small orbs use a peaked gradient. The owner said "Think about a very sharp
  bell curve with a wide low tail, bright in the center and fading quickly with a longer
  soft area". The Feel Lab (version 3) draws full brightness at the centre, under half by
  9 percent of the radius, a fifth by 16 percent, then a faint tail out to the edge, on a
  radius 2.6 times the old one.
- Carried: The small orbs are small and varied. The owner said "I would prefer the small
  orbs be smaller with variation in transparency and size... think dust and pixies". The
  Feel Lab (version 10) draws 30 of them with the same peaked gradient. Most are faint
  specks, and one in five is a larger, brighter one. Sizes, strengths, colours and loop
  speeds all vary. This replaces the seven small orbs of version 2.
- Carried: A vignette is built from eased ramps, never two-stop ones. Straight ramps that
  stop dead outline a rectangle of clear art, which the owner called "a clear box
  gradient". The Home Draft (version 30) eases every ramp out over five to seven steps so
  none has a visible end.
- Carried: The dust effect in menus was too faint to see and is parked.
- DECIDED (2026-12-11): The two-layer orbs with dust and pixies are the Cover Glow backdrop
  everywhere it draws, not only on Columns. The owner's words: "the orbs background is
  supposed to have those little pixie orbs floating around but they only put them on the
  columns home screen instead of applying to the backdrop surface everywhere". The owner
  chose the Feel Lab soft layer (three muted large orbs) as the base under the pixies,
  over the five-orb Cover Glow layer. One implementation draws it
  (`ui/components/CoverGlowBackdrop.kt`). The backdrop Strength setting scales the soft
  layer only; the dust keeps its own alpha. Off Columns nothing kicks the orbs on input.
- DECIDED (2026-12-12): Off a game screen the orbs take the theme colour. The owner's words:
  "I'd like the orbs to follow your primary theme color when not on a game screen (like in
  the settings)". A screen that focuses games reports its focus with `ReportCoverGlowFocus`
  and lets go when it leaves (`ui/common/CoverGlowSource.kt`). A game with no cover also
  gets the theme colour.
- DECIDED (2026-12-12): Cover Glow is the default backdrop. The owner's words: "the orbs
  backdrop (I'd like it as the default as well)". PROPOSED reading: it also reaches an
  existing player who never touched the backdrop settings. A player who switched the
  backdrop on or off, or picked a pattern, keeps that choice.

## Carousel Home layout

- Carried: The owner asked for a pass on the carousel (the Home Draft) to "Make sure we
  are satisfied with the layout and motion". Version 27 is that pass.
- DECIDED: The Home Draft screen replaces or restyles the carousel Home. The shoulders
  jump platforms. Up and Down move between the rows, Left and Right move within one. Its
  two active rows are now the section list and the covers. The button row of the first
  ruling is dropped.
- DECIDED: The carousel Home has no button row. Under the gamepad-first rule (section 6)
  Confirm on a cover plays it, hold A on a pad opens Details, and Options holds the rest.
  No Home layout draws buttons. The Home Draft (version 44) has two focus rows, the
  section list and the covers, and Up or Down moves between them.
- DECIDED: Select or a held confirm opens the Options menu on this screen too, as on
  every other screen.
- DECIDED: The focused cover is much larger and aligned to the floor. In the Home Draft
  the selected cover is 15 by 20 units against 9.3 by 12.4 for the rest. All covers share
  one bottom edge, and the neighbours slide aside as it grows.
- PROPOSED: The focused cover grows slightly. Scale as focus is for covers and stacks
  only, by an earlier ruling.
- DECIDED: The carousel's focused game is locked to the left slot and the row scrolls
  under it, as the shipped carousel default does. Games before the focused one fade out
  as they pass the left edge, so no sliver shows in the margin. The fade is the draft's
  choice, not ruled.
- DECIDED: The carousel puts all game data on the right. The title, ratings, play block
  and summary sit in the right 40 percent, starting at the top, in the column the Games
  grid's pane uses. The scrim's dark side is the right. The cover row is unchanged, with
  the focused cover locked left and Right for next. Rejected: a left-hand title block
  with a low-and-left scrim, a flipped row with the focus locked right, a right-hand play
  block beside a left-hand title, and scrim or glass backings behind the play block.
- DECIDED: The carousel's title and metadata stay at the top. Do not anchor them to the
  cover row.
- DECIDED: The carousel's title follows the title display rules
  (`ui/components/GameTitle.kt`), as the grid pane's does. The Home Draft (version 47)
  draws the series on its own line above the entry, the 85 percent step, then two
  end-weighted lines.
- PROPOSED: Changing game slides the art and text in from the side pressed. Changing
  section slides the cover row and text vertically.
- PROPOSED: The art behind the carousel and the Games layout is drawn sharp under the
  scrim, as the Home Draft draws it and as "Blur sits behind overlays" (section 2) reads.
  The player can still add blur. It starts at none and is stored apart from the blur
  other screens read.
- PROPOSED: The covers rest above an auto-hiding nav bar when it would reach them.

## Carousel Home section list and focus

- DECIDED: On the carousel the section list is reachable with Up. The owner said "for
  TVs, we need to be able to move UP to the platform list". A remote has no shoulders, so
  the list is a focus row. Up lands on the current section, which takes the default focus
  fill. Left and Right change section there. Down or Confirm returns to the covers. The
  shoulders still jump sections from anywhere.
- DECIDED: The carousel's rows loop vertically when looping is enabled, as menus do. Down
  from the covers lands on the section list, and nothing is skipped.
- DECIDED: The section list is centre-focused. The current section sits at the middle of
  the list with its neighbours visible on both sides, and both ends of the list fade.
- DECIDED: The section list loops. In the app the last section sits to the left of the
  first, so the centred item always has neighbours on both sides. The draft wraps on
  input but does not draw the looped labels, so its first and last sections show an empty
  side.
- DECIDED (2026-12-12): The current section in the Home section list takes the
  selected-tab fill with primary text (`structure.md`, Carousel). A button row that has
  lost focus shows its last button in white text with no fill.
- PROPOSED: The focused section label on the carousel takes the tinted fill with blur,
  the same as any focused control on art.
- DECIDED: The focused cover shows a focus indicator when the cover row is the active
  row. It is the Box Art frame and glow (section 8) in the primary colour, on the cover
  row only while it is active. The frame's look comes from the player's Box Art settings
  in the app. The draft shows one default.
- DECIDED: A running game is marked by the standard running line, a green line inside its
  cover. Shipped (`ui/components/RunningLine.kt`), it is a thin line inside the cover's
  frame along one edge, inset from the corners, with a glow that breathes, and the
  primary action reads Resume (`HomeGamePrimaryAction`). The carousel uses the same mark
  and adds nothing of its own.

## Carousel Home data

- Carried: The shipped carousel shows the rating facts when a game has them and no play
  facts. Play data on Home is wanted by some players, not all. The owner said "not all of
  it is necessary, but some users would like to see it".
- Carried: Game Details shows nine facts in three rows (year, players, genre; community
  rating, own rating, difficulty; time played, achievements, completion). Its pinned
  header shows five in two right-aligned rows (the three ratings; time played and the
  play count).
- DECIDED: Play data on the carousel is a player's choice with two named levels, not a
  switch per fact, and the play row sits directly under the ratings row. The carousel
  layout rule sets where that block sits on the screen. "Ratings" shows one row (community rating, own rating, achievements). "Ratings
  and play" adds a second row under it (time played, play count, last played,
  completion), shown only for games that have been played.
- PROPOSED: On "Ratings and play" the right column carries the full Columns play block
  (Story, Trophies, weekly bars, last played and plays) and a two-line summary. On
  "Ratings" it carries the ratings and the summary. The title is about three quarters of
  its old size to fit the column.

## Designing for uneven data

- DECIDED (applies to every screen): A design is judged on the data games really have,
  which is uneven. A layout is built from what every game has, and optional data appears
  without leaving a hole when it is missing. No stat gets a fixed slot. A draft is shown
  with a bare game, a typical one and a rich one.
- DECIDED: Art is not part of that unevenness. Every game is assumed to have a cover, a
  background and a title image, and the title image falls back to the title as text. So
  a bare game still has its cover, background, title and platform. What varies is play
  time, achievements, saves, friends and the length of the description.

## Focus look for buttons and rows

- DECIDED: Buttons and menu rows share one look everywhere. Unfocused, an icon and a
  label with no fill. Focused, a low-opacity fill in the primary colour with the icon in
  the primary colour. There is no line, no glow and no neutral line for a current item.
- DECIDED: The default button look is the filled rounded button of version 22 of the
  Home Draft, with its low-opacity primary fill on focus. A filled rounded button will
  always read a little like Material, and the owner accepted that. Other looks are
  offered through customization.
- Carried: The focused button is "fine over the art, but not when the options menu is
  open, it does get lost". Version 22 raises the focused fill on glass panels from about
  15% to about 24%. The owner also wants other button looks offered as part of
  customization.
- DECIDED: The focused row's leading icon takes the primary colour too.
- DECIDED: The accent colour belongs to the active focus only. Anything that is selected
  or current without holding focus takes no accent and no glow. The owner said "If it's
  not the active focus but still _a_ focus, drop the primary accent color". This covers
  the current section label, the button a row will return to while focus is elsewhere,
  and a focused button behind an open menu.
- DECIDED: Menus, panels, the drawer and modals keep the tinted fill and never take the
  line and glow. The owner said "Menus, on the other hand, do NOT look good with this
  style of button".
- DECIDED: No dark base behind a focused button on art. A focus fill is the primary tint
  only, never tint over black.
- Carried: The low-opacity primary fill alone washes out on a bright picture. The owner
  said of a focused button over bright art, "continue is focused and hard to see".
- PROPOSED: Where a focused button or section label sits directly on game art, the
  primary tint is stronger (about 34 percent) and the art behind it is blurred, with
  nothing dark added. Inside a glass panel the tint stays at the panel value, about 24
  percent.
- DECIDED: Game Details keeps its button row. Its buttons take the tinted fill.
- PROPOSED (to be settled in section 15): The button and row look is a role a
  configuration can set, chosen among a small number of first-party looks. The
  line-and-glow look returns as one of them. No free-form shapes, in line with "no layout
  engine".

## Catalogued styles, not in use

The owner dropped these with the Home button row and kept them "in case we change our
minds". Do not build them. All were drawn in Home Draft versions 36 to 43.

- Catalogued: Button row placement. Right-aligned, low in the gradient, above the cover
  row (`right: 3.1cqw; top: 34cqw` on the 16:9 stage). Buttons were Play or Continue or
  Resume, Details, Favorite, Options, each with an icon.
- Catalogued: Line and glow focus. A primary-colour line along the button's bottom edge
  with a glow rising behind the label (gradient from 46 percent to 0 over the button
  height), flat bottom corners. Ruled for cinematic Home pages only, never menus.
- DECIDED: Between focus states only the line and the glow animate. The corner shape
  does not change, or the fading line wraps a rounded box for a moment. This rule belongs
  to the line and glow look.
- Catalogued: Fill focus on art. Primary tint at about 34 percent with the art blurred
  behind it, no dark base.
- Catalogued: Resting mark. The last-focused button keeps full-strength text while
  another row has focus.
- Catalogued: Button focus as a player setting (Line and glow, or Fill) in Home Settings.

## Overlay glass

- Carried (code read, not run): Overlay backgrounds in the shipped app. Panel fill alpha
  is 1.0 on Solid, 0.45 to 0.92 on Translucent (about 0.66 at the default strength 50)
  and that times 0.65 on Glass (about 0.43). Only Glass blurs behind the panel, 24dp on a
  sample downscaled by 4, Android 12 and up. The dim is black 0.7, times 0.7 on a
  non-solid material (0.49). Content behind a modal blurs 8dp, behind the drawer 24dp.
  Three dims are literals outside the tokens: `ModalScaffold` 0.55, the drawer 0.5,
  `GameSelectOverlay` 0.7 (which also skips the material dim). RomM uses panel
  rgba(16,12,28,0.97) with a 28px blur, dim black 0.55 on dialogs, and a 4px blur on the
  drawer's dim (`frontend/src/styles/tokens.css`, `lib/overlays/RDialog`, `RDrawer`).
- DECIDED: The menu style stays the one already begun with the notification overlays and
  the menu revisions. The one change wanted is the overlay background. It is more opaque,
  blurs more behind it, or both, on the R3 panel, modals and the navigation drawer, in
  line with RomM.
- DECIDED: The strong blur is behind the panel. The rest of the screen is dimmed and may
  carry a slight blur, never a heavy one. The owner said "it shouldn't blur THE WHOLE
  SCREEN in this case, just the content behind the drawer is the intent", then "A slight
  blur is fine."
- DECIDED: Glass means transparency and blur together. The owner said "It needs
  transparency and blur to be glass, full stop". The panel stays clearly see-through,
  which rules out RomM's 97% fill.
- DECIDED: The glass base colour is dark. At a grey base the panel "feels like light
  mode". Version 18 of the Home Draft uses near-black (6,7,10) at about 0.72 over the
  same blur.
- DECIDED: A row in an overlay panel has no fill of its own. Only the focused row gets
  one, and it is a low-opacity fill. The owner said "They dont really need their own
  background unless the highlight focuses them, and even then it should have a low
  opacity".
- DECIDED: The focused row's fill carries a slight tint of the primary colour, and with
  that the menu style is settled. The settled overlay menu, as drawn in version 19 of the
  Home Draft, is the approved board's structure and controls; a dark glass panel
  (near-black at about 0.72 over a heavy blur); the dim beside the panel, not under it,
  with a slight blur; rows with no fill; the focused row filled with the primary colour
  at low opacity (about 15% as drawn then, about 24% since version 22 of the draft,
  which is the current value). The exact numbers are the draft's and want checking on a
  device.
- PROPOSED: On every non-solid material the blur behind the panel is about 28dp, and
  the three literal dims move onto one token. The next rule sets the dim.
- PROPOSED (version 16 of the Home Draft): The panel sits over a heavy blur with a little
  added saturation, and the dim is 0.5 with a slight blur. The dim does not run under the
  panel, so the glass samples the undimmed screen. The Home Draft's quick panel shows it
  with a switch between Proposed and the shipped Glass, Translucent and Solid. The panel
  and row fill figures of this proposal are replaced by the rulings above.

## Menus

- DECIDED: Menu rows keep their approved structure and lose their Material look. The
  owner said "I like our structure for menu items. I don't care for them looking somewhat
  google". Rejected: giving each control its own focus shape.
- DECIDED: In menus, switches stay switches, never words. Row focus is a row fill, never
  the glow. The tighter corners, soft gradient fills, grain and dust tried alongside this
  ruling are dropped in favour of the settled overlay menu.
- Rejected: the version 11 quick panel shapes. Those are a choice drawn as a row of words
  with a solid light block on the chosen one, a switch drawn as Off and On words, a
  slider with a square tick and no round thumb, bare leading icons, and a glow fill as
  row focus.

## Navigation drawer

- Carried: The modal and the navigation drawer take the settled style. The owner said
  "Do the modal and drawer since they have similar reqs to the R3 menu and options menu
  we just did". Version 23 of the Home Draft draws both.
- PROPOSED: The navigation drawer is the same glass panel on the left edge, about 24
  percent of the width, with the dim beside it. It lists the 13 pages as bare rows of
  icon and label. The current page is bold and white, the others are dimmer, and only the
  focused row takes the tinted fill and the primary icon. Focus opens on the current
  page.
- DECIDED: The drawer keeps everything the shipped drawer carries. That is the account
  row at the top (avatar, RomM username, caption, focusable, opens Accounts), the count
  badges on rows, the device strip at the bottom (RomM connection, now playing, clock,
  battery), and the divider that sets Settings apart.
- DECIDED: The drawer's count badge is a neutral pill, not the primary fill it has in the
  shipped app, so the accent stays with active focus.
- DECIDED: The drawer limits scrolling. In version 24 of the Home Draft the 13 rows are
  3 units tall on a 100 unit wide screen so the whole drawer fits at 16:9.
- Carried: The drawer holds up at 4:3, and the owner agreed. The Home Draft (version 26)
  has a Screen switch between 16:9 and 4:3. At 4:3 the screen is 960 by 720 units, the
  same height as 16:9, so the drawer keeps its size and fits without scrolling. It takes
  32 percent of the width (307 of 960 units), inside the 40 percent drawer share in
  section 10. Home behind it at 4:3 is the 16:9 layout cropped, not a designed 4:3 Home.

## Modals

- PROPOSED: A centred modal is the same glass in a box with the Container radius. The dim
  and the slight blur are drawn around the box and never under it. A list modal uses the
  bare panel rows, with a white tick for a row's state. A confirm modal puts its buttons
  at the bottom right in the default button look, and focus opens on Cancel.
- DECIDED: The list modal stands as drawn, with the white tick marking a row's state. The
  confirm modal was reviewed in the Hide rulings and drew no objection to its layout.

## Danger actions

- DECIDED: Hide is a destructive action. The owner said "Hide is considered destructive
  simply because it is much harder to find after". This widens the danger test in section
  11 beyond removing the player's own content, to an action whose result is hard to find
  again. Hide follows the existing danger rules. Those are red text and red icon together
  on its Options row and its confirm button, the destructive button rightmost, focus
  starting on Cancel, and a press to confirm, not a hold.
- DECIDED: A focused danger row or button takes a low-opacity red fill in place of the
  primary tint, and its icon stays red. The red in the draft is a stand-in, not a token.
- DECIDED: The hard-to-find extension of the danger test is expected to apply to Hide
  alone. Do not mark other actions danger on that ground without asking.

## Drafts

- Carried: The Home Draft, https://claude.ai/artifact/Cn1FH9U4NvzgK1DeciN2Fi (source
  `scratchpad/feel/argosy-home-draft.html`). It is a playable sketch, not a ruling, and
  it departs from the decided Columns layout on purpose. Its brief was "a tactile UI with
  nice use of gradients or vignette". Its opening motifs were a solid bar of light under
  the focused tab, key or cover, covers standing on a ledge, keys as raised plates that
  press, and values in inset wells. The game's art fills the screen under a vignette and
  drifts slowly. The rulings in this file override the draft's opening motifs.
- Carried: The Feel Lab, https://claude.ai/artifact/NnVW5SSigbvXEW1yGze4o7 (source
  `scratchpad/feel/argosy-feel-lab.html`). It is a moving dummy Columns screen with the
  seven style dials as switches. It is not part of the app and settles nothing by itself.
  Its motion is an approximation built from the measured 250 ms settle and 100 ms text
  overlap, not a copy of the shipped animation.

## Open

- OPEN: Whether the drawer still fits without scrolling on a phone, where the rows need
  to be larger for touch.
