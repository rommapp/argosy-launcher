# Social

Covers Social's four tabs (Feed, Friends, Alerts, Profile), the post page, Create Post
and the doodle editor.

## Tabs and header

- Carried: The shipped screen has four tabs, Feed, Friends, Alerts and Profile. LT and RT
  change the tab. LB and RB step the whole app (Home, Library, Collections, Social, Music,
  Downloads, Settings) and a floating pill of icons at the bottom shows the position.
- DECIDED: LB and RB change Social's tabs, as the shoulder rule in section 4 says. The
  tab strip is a section strip and takes d-pad focus. The shipped LT and RT tab change
  and the app-wide shoulder switcher are dropped (content-general.md).
- DECIDED: Social has no screen title on its four tabs. The tab strip is the top row. The
  post screen and Create Post have no tabs and keep their titles.

## Feed

- Carried, the purpose of the Feed: a social media feed for games. Posts are doodles,
  unlocks, first plays, other in-Argosy achievements, text posts and game reviews. The
  owner's words: "It's supposed to feel like a bit of a social media feed but for games".
  A post is a card, not a list row.
- DECIDED: The Feed opens on friends. Community is a second tier the player steps into,
  not an equal half. The owner's words: "Friends are always first, community is a
  secondary interest tier".
- DECIDED (direction only): the Feed is one column of posts with a rail beside it for
  filters and actions (board set D). The owner's words: "single column feed with filters
  and stuff on the right or left".
- Rejected: a plain card column, Spotlight, Two columns and Filmstrip.
- PROPOSED: The rail is on the left and holds Create Post, Show (Friends, Community),
  Posts (All Posts, Doodles, Reviews, Unlocks, Text Posts) and Playing Now. A chosen item
  takes a fill and an accent dot. Community leaves the footer hints.
- PROPOSED: A post card is horizontal. The game's art and gradient colours are at the
  left and the post is at the right: poster line, type label, main line, body, reactions.
- DECIDED: An unlock post shows the game's cover with the achievement badge on the
  cover's corner. The badge alone on the game's colours does not show the game.
- PROPOSED: The batch post ("25 Unlocked") uses the same cover with three badges fanned
  along its lower edge.
- Carried: The feed has a "rated" post with a star rating and no review post type.
  Reviews hold a Recommended or Not Recommended verdict and optional text, and do not
  reach the feed yet.

## Alerts

- PROPOSED (accepted for now): Alerts is one row per alert with an unread dot, and the
  unread count sits on the tab. The owner's words: "Alerts are generally simple, probably
  fine as is".

## Friends

- DECIDED: A friend row shows no device name. It shows the game the friend is in and the
  state they are in it. The owner's words: "Drop device names", and the row should show
  "the active games and related states".
- DECIDED: Friends is a list on the left and a peek of the focused friend on the right.
  The owner's words: "Left is the list, solid and good. Right is a quick profile peek
  with current game if playing and a brief of recent (1w) game activity. Pushing A or
  right moves into the profile area".
- DECIDED: Inside the peek, focus runs top to bottom. The account actions sit with the
  friend's name. Down from them reaches the active game.
- PROPOSED: A list row is the avatar, the name and a short state word at the right:
  Playing, Hosting, Playing online, Watching, Online, Away, or the last-online time. The
  list groups as Requests, In a Game, Online, Offline. The game's title and cover appear
  in the peek, not in the row.
- PROPOSED: The peek's stops are the person (View Profile, Add to Favorites), the active
  game (A joins a hosting friend, the row carries Join), then this week's games as
  covers with time played. B or Left returns to the list, and the friend's row keeps a
  dimmer fill while focus is in the peek.
- Carried: Netplay is two-player, so a hosting row shows no player count. The app has
  no Remove Friend action and no one-week play window for a friend today.
- DECIDED (2026-12-11): The peek reads the friend's profile (fetched into its own cache,
  never the Profile tab's slot): play time, games and friends as stat blocks, top genre,
  top platform and favourite decade, raised View Profile and Favorite buttons, the 30-day
  play graph at a small height, and Most Played covers with hours. The owner's words: "fix
  the whole friend profile preview section", "corvo has a full-ass list of stats we should
  see", "I'd hope to see the play data in a smaller graph here too". The weekly active
  games reply is not used; it came back empty or stale.
- DECIDED (2026-12-11): The own profile's actions are Edit Avatar, My Friend Code (the
  QR modal) and Settings, stacked full width; Up and Down move between them. The owner's
  words: "add a button for viewing my QR friend code and stack them since the buttons are
  getting clipped text".

## Post page

- DECIDED: A post opens as a page of its own, not as a panel over the Feed. The owner's
  words: "Posts as standalone pages is ideal".
- DECIDED: A post about a game shows the viewer's own play time in that game when they
  have history on it.
- DECIDED: A doodle is the main content of any post that has one. The owner's words:
  "Doodle is priority. It is the main content of any post when it exists". In Create
  Post, in the Feed card and on the post page, the doodle takes the largest space and the
  tagged game sits beside it as the smaller part.
- PROPOSED: The post page puts the post on the left and its comments on the right, with
  Add Comment as the last row. The game's cover is large, with the platform and, on a
  review, the reviewer's play time. Your Play Time sits at the foot of the post beside
  View Game. With no history, View Game stays alone.

- DECIDED (2026-12-12): A feed card shows no fact line that repeats its kicker. First
  Play, Completed, Mastered, Added and Favorite cards have none.

## Create Post

- DECIDED: The Create Post layout in the next entry is approved. The owner's words: "So
  the user hits left to highlight the doodle, okay. Layout approved". The art side stays
  when the post has no doodle and becomes one "Add Doodle" target, and the game tile
  becomes "Link a Game".
- PROPOSED: Create Post is one large card shaped like the Feed card. The art side holds
  the doodle when there is one, and the tagged game's cover when there is not. The body
  holds the author, the text, then the game as a tile. Visibility, Discard and Post close
  the screen in one row. The owner asked for "some focus on a tagged game", so the game's
  colour tints the art side and its tile shows the viewer's play time.
- PROPOSED: With the doodle focused, A opens the doodle editor. Clearing the doodle
  happens there, by the next rule.
- PROPOSED: Each part of Create Post is one focus stop: text, doodle, game, then the
  bottom row. A on a part opens its picker or editor. Removing a game is the first choice
  in the game picker, and clearing a doodle lives in the doodle editor.

## Doodle editor

- DECIDED: The doodle editor keeps its shipped feature set. Only its layout and button
  map change.
- DECIDED: In the doodle editor the left face button cycles the tool, the top face button
  cycles the colour, and the triggers are edit history. The owner's words: "X for tool
  cycling, Y for color cycling" and "L2/R2 are edit history". The triggers are an
  exception to the uniform input language in section 7, where they jump within a list.
- DECIDED: The doodle editor's binds sit beside its section labels, drawn as button icons
  in the player's chosen style and never typed as text. The owner's words: "we need the
  keybinds next to the section labels".
- DECIDED: Tool and colour cycling loop, and the sections stay reachable for picking with
  a cursor. LB and RB step through the editor's sections as section 7 says and as the
  shipped editor does. The canvas is where focus rests, and the face buttons are
  shortcuts over it.
- PROPOSED: The editor puts the canvas in the centre at full height, tools and canvas size
  on the left, and the 16 colours as a 4 by 4 grid on the right. The cursor stays on the
  canvas. TOOL and COLOR each carry their face-button glyph beside the label. Done carries
  the Start icon.
- PROPOSED: Undo and Redo carry no trigger mark, following section 7. The owner has not
  ruled on a mark for the editor.

## Profile

- DECIDED: Profile is two columns. The left holds the avatar and basic info. The right
  holds the history.
- DECIDED: The 30-day graph stays and sits between Most Played and the posts, at a size
  that reads (about 130px tall).
- PROPOSED: The left column is avatar, name, handle, member date, the six numbers, then
  Edit Avatar and Settings as buttons. The right column is Most Played as a shelf of
  covers, the 30-day graph, then the person's own posts with no poster line.

## Open

- OPEN: Tweaks to the Friends peek the owner has not listed yet.
- OPEN (later phase): How drawing with the pen feels. The owner's words: "I'd also wanna
  improve UX like how we draw with the pen since it feels clunky, but thats a different
  phase".
- OPEN: Where zoom lives in the doodle editor, since nothing pans a zoomed canvas today.
  The editor's own game picker goes away if Create Post owns the game.
