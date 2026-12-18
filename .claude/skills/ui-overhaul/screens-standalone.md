# Standalone screens

Covers game search in the L3 menu, Manage Pins, setup, QuayPass Check-In, the touch
layout editor, streaming, the save timeline and the social event detail.

## Game search

- Carried: Search (`ui/screens/search/SearchScreen.kt`) opens only from the quick menu.
  It searches games and media, live from two characters, with the controller keyboard.
  Games are cover tiles and media are full-width rows. The landing shows recent searches
  and recently played. Music, collections, apps and settings are not searched. The media
  row and the field draw focus as a border, and a shoulder hint is drawn.
- DECIDED: The Search screen reached from the L3 menu is game search. Media and Music
  each have their own search on their own screen. Today that screen also returns media,
  which leaves it.
- DECIDED: Game search is a grid of covers with the focused game's data beside it. It is
  the Search tab of the L3 menu, under that menu's tab row. The grid is on the left, five
  covers across, with the title and platform under each and the field and count above.
  The focused game's pane is on the right, as on the Most played tab.
- PROPOSED: The pane holds the facts, title, cover, state lines, description, and Details
  and the main action. Search stays live as the player types. Focus is a fill on the tile
  and on the field, with no border.
- PROPOSED (built, not ruled on): The landing, which no board draws, is the recent
  searches as one row of chips under the field and a grid of games under a group header.
  The Search tab's field opens the Search screen, where the keyboard is; both draw the
  one view (`ui/screens/search/GameSearchView.kt`). On the tab a focused recent search
  shows its results as covers. The pane is read-only, so it draws no buttons, and a
  cover's focus is the Box Art frame.
- Rejected: a Search board with Games, Media and Music groups, a standalone grid of
  covers, and rows beside the pane. Search is a tab of the L3 menu.

## Manage Pins

- DECIDED: There is no Manage Pins screen. Pinned collections are a column or section on
  Home. The `manage_pins` route has no caller and is dead code to remove when building.
  Reordering and unpinning belong to Home's own editing, reached from a column's Options.
- Carried: Manage Pins (`ui/screens/settings/ManagePinsScreen.kt`) has a route and no
  caller in `app/src/main`, so it looks unreachable. It is a flat text list.

## Setup

- Carried, the shipped setup flow (`ui/screens/setup/`, route `first_run`): One full
  screen that pages through up to eighteen steps, chosen by what the device and the
  library source need. Welcome, library choice, RomM sign-in (address, device approval
  with a QR code, or a pairing code), permissions, button shortcuts, game folder, save
  sync, metadata providers, platforms, home app and screens on dual-screen devices,
  controller, button check, theme, Home layout, library look, and a summary. The header
  has a segmented progress rail and "Step N of M". The layout already branches by aspect
  ratio and for TV. Focus is held by the view model, text entry uses the controller
  keyboard, and sizes come from tokens. Setup resumes at the first missing item and can
  be run again from Settings. Its copy addresses the player in the second person
  throughout ("Let's set up your games, saves and controls", "You're set").
- DECIDED: Setup is not redesigned, and it may address the player in the second person,
  as an exception to the copy rule in section 11. Explaining is the flow's job, and a
  permission step has to say why the access is needed.
- PROPOSED: Lines in setup that read as chatter are still trimmed ("Let's set up").
- Owed: a device check that focus is a fill on every setup row.
- DECIDED (2026-12-12): Setup offers the button icon style and the backdrop. The owner's
  words: "upgrade the first run wizard for a few of these things, like the new glyph options
  and the orbs backdrop". The controller page has Button icons (Position, Letters, Shapes)
  under the two layouts, and the theme page has Backdrop.
- PROPOSED: The setup backdrop choices are Cover glow, Dots, Hex and Off. Settings keeps
  the full list. Platforms stamps the consoles in the library, and a new player has none
  yet, so it would draw nothing here. The controller diagrams print letters or shapes to match the layout
  and icon style, and swaps never move what is printed.
- DECIDED (2026-12-18): Every setup page shows a text size control at the bottom left: LT,
  an "Aa" mark, the four sizes as sm, md, lg and xl with the current one lit, and RT. LT
  steps smaller and RT larger, stopping at either end; tapping a size picks it. It writes
  the Interface section's UI scale, so the choice stays when setup ends. The owner's words:
  "the Aa icon with the 3 sizes in an enum ((sm) md lg xl) on the bottom left for every
  screen and it sticks when ending setup", with sm meaning Compact.
- DECIDED (2026-12-12): The Controls page follows the button check. It needs a connected
  gamepad, except on a TV, where it lists the remote's keys (`input.md`, The Controls page).

## QuayPass Check-In

- Carried: QuayPass is a background Bluetooth exchange with nearby players. Its screen is
  "Check-In", a list of traveler cards with ring focus. The top face button edits the
  greeting.
- DECIDED: QuayPass Check-In is a grid of traveler cards with the game cover on each.
- PROPOSED: Travelers are a grid of cards, three across, where today they are one list. A
  card has the avatar, the name, the relationship as a state word, the greeting, the
  cover of the game they last played with its title, and how often and when they were
  met. Tickets earned on arrival show on the card. The header has the status as plain
  text, the ticket count, and a Greeting button with an icon as the page-level action,
  where today the greeting is only a footer hint on the top face button. Confirm keeps
  its meaning (Accept or Add Friend). The status lines that address the player are
  rewritten as states.

## Touch layout editor

- Carried: The touch layout editor is two editors (a Settings modal and an in-game
  overlay). It has no focus and no controller path beyond Back. Move, resize, disable,
  Save and Reset are touch-only. "Rotate" is dead code.
- DECIDED: The touch layout editor is touch-only, as an exception to the rule that every
  action works with a d-pad (section 7).
- PROPOSED: It edits touch controls, so it is only useful on a device with a touch
  screen, and its entry is hidden where there is none. Four faults to fix without a
  redesign:
  - Cancel and Close drop unsaved changes with no prompt.
  - Save closes the in-game editor and leaves the Settings one open.
  - A Rotate button exists in code and is never shown.
  - The two editors draw the same layout at different sizes, because only the in-game one
    applies the size setting.

## Streaming

- Carried: Streaming has no screen of its own. It is a launch modal
  (`StreamLaunchHost.kt`) and a controls card over the stream
  (`StreamPlayerOverlay.kt`). "Save and exit" has no confirmation, and "Start fresh"
  erases a memory card without a danger colour.
- DECIDED: Streaming is not redesigned, and takes the three fixes in the next rule.
- PROPOSED: Three fixes. "Start fresh", which erases the memory card on the server, is
  drawn as a danger button with red text and a red icon (section 11). "Save and exit"
  loses its destructive tint, since it saves before leaving. The dialog copy loses its
  second person and "Try again" sentences where a status will do.

## Save timeline

- Carried: The save timeline (`save_timeline/{gameId}`) is a graph of channels and dots
  with a floating card on the focused node. Nodes use a ring for focus, a shoulder hint
  is drawn, the shoulders jump five nodes and the top face button exits.
- The save timeline has no rules of its own here. Section 12 covers it. That section
  proposes save history as a vertical timeline in a drawer at 16:9 and a takeover at 4:3,
  replacing both the modal's horizontal strip and the full-screen dot timeline, with the
  branch pills decided.
- Rejected: keeping the full-screen save timeline and changing four of its inputs.
- PROPOSED, carried into the saves drawer from the shipped timeline's faults: a channel's
  Delete row has a red icon with its red text, and the delete confirmation has a Cancel
  button that holds focus beside the hold-to-delete button (section 11).

## Social event detail

- Carried: The social event detail (`ui/screens/social/FeedEventDetailScreen.kt`) is the
  shipped form of the post page already redesigned in the Social section. It has no rules
  of its own here.

## Check-In at Large

- DECIDED (2026-12-12): The friend card's met-count line spans the card's full width,
  below the avatar row.

## File browser

- DECIDED (2026-12-12): The player chooses between Argosy's browser and the Android system
  picker in two places. The owner's words: "I'd rather let them choose in both spots... so
  a button below the storage device list would be enough here but also a setting in our
  app settings to default to that picker (built-in as the default for TV devices)".
  Settings > Interface > File picker sets the default. Unset, it resolves to Argosy on TV
  and System everywhere else. In Argosy's browser a System picker row sits under the
  storage volumes.
- DECIDED: Cancelling the system picker returns to whatever opened the browser. A modal
  that opened it stays open, and Argosy's browser stays open when its row launched the
  picker.

## Lock screen

Argosy draws the live wallpaper. Android draws the clock, date, notifications and unlock
prompt on top.

- DECIDED (2026-12-14): There are two states. "We need to have like a universal state and
  then an in-game state". Universal shows when no game is running.
- DECIDED (2026-12-14): Universal offers "the cheap still mosaic, medium animated mosaic, and
  the hallwayd version as expensive". Settings > Interface > Lock Screen Style chooses, below
  Lock Screen Art, and its subtitle states the battery use of the chosen style. The still
  mosaic replaces Open Middle, which is DROPPED. The moving styles draw 30 frames a second.
- DECIDED (2026-12-14): The style list shows each option's cost "colorized as meter icons in
  front". PROPOSED: the meter is three bolts, green for one, orange for two, red for three.
- PROPOSED: Moving Mosaic is the default.
- DECIDED (2026-12-14): The style is "not available to everyone. It requires home and there's a
  permission for it". Its row shows only while Argosy is the home app and the live wallpaper
  permission is granted. The Permissions page is where it is granted.
- DECIDED (2026-12-14): The hall's covers "should go to the top and bottom instead of just 2
  rows". The walls fill the full height at every depth.
- PROPOSED: The hall drifts toward the viewer, one cover every 14 seconds, the mosaic's pace.
  On screens narrower than 16:10 it is darker behind the one-line clock.
- DECIDED: In-game shows the game's last picture on the left, its art on the right and a
  slanted line between, with the logo bottom left and the session time bottom right. Apps
  other than the built-in games need root for the picture. Without one, the art fills the
  screen.
- DECIDED: "Let's make the line slide across the screen quickly to reveal the active game
  screenshot and also put a scrim from the corner to help readability of the logo when
  contrast is bad for the screenshot".
- DECIDED: Achievements earned this session show as badges. Steam achievements are to join
  the same row, so the row takes `EarnedTrophy`, which names no source.
- PROPOSED: One fact under the session time, the first that is true: a trophy when no
  badges show, the place in the game, first time playing, back after two weeks or more, an
  hour mark passed, the longest session, days in a row.
- PROPOSED: The line takes the strongest colour of the art and rests at 67% of the width.
  It waits 250 ms after the wake and crosses in 450 ms. A picture that arrives more than a
  second after the wake is left out until the next one. Reduced Motion shows the finished
  picture.
- DECIDED (2026-12-14, "Why not on the nova?"): Badges show at every screen shape.
  PROPOSED: below 16:10 they replace the fact, which keeps them clear of a notification.
- DECIDED (2026-12-14): "just always show the total". The row is "A over B": a cup and the
  count ("11/89") over a bar of the share earned. Up to three badges earned this session take
  the cup's place. Older badges and locked badges never show.
- PROPOSED: The bar marks this session's share in the line's colour. The cup fills with that
  colour when everything is earned. New achievements with no stored badge show as "+3" beside
  the cup. The row is 64 units high, 56 below 16:10.
- A fact from the build: the wallpaper's main colour must stay constant. A changed colour
  makes Android rebuild the running game's activity after sleep.

## Open

- OPEN: Focus indicators on Search, the save timeline and QuayPass. See the focus rule in
  `coverage.md`. No focus treatment drawn on their boards is a ruling.
