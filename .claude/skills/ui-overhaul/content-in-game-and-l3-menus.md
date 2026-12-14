# In-game menu and L3 menu

Covers the in-game menu over a paused game, which is the third host for the standard
settings rows, and the L3 menu with its tabs, Random and list panes.

## In-game menu

- DECIDED: The in-game menu is an exception to the drawer share rule in section 10, like
  the quick panel. It stays a panel over the paused game at any width. With a section
  open it takes 65 percent of a wide screen and 85 percent of a narrow one
  (`inGameMenuBroadWidthPctWide`, `inGameMenuBroadWidthPct` in tokens.json).
- DECIDED: "Quick load" keeps its history button, at the trailing end of the row. It is an
  icon button with no label, as it is today.
- DECIDED: The stacked, centred buttons become standard rows, each showing its kind. An
  action row acts. A row that opens a section ends in a right chevron. A flipping state is
  a toggle. Rows carry a fact where one exists, such as the slot, the state count or the
  achievement count. "Reset" and "Quit" sit apart under a rule.
- DECIDED: With a section open, the list narrows to a rail and keeps its labels. Today it
  collapses to a 72dp strip. The rail lists "Resume" and the sections. One-shot actions
  return when the section closes.
- DECIDED: Settings inside the menu uses the standard rows unchanged, under a text strip
  for Video, Controls and Core options. The scrim over the visible game lightens while a
  video setting is in focus, so the change shows live.

## L3 menu

The L3 menu is kept. The PROPOSED entries here are a conformity pass over it.

- DECIDED (2026-12-11): The focused game's pane draws no Details or Download buttons,
  though `L3MostPlayedWide` shows them. The owner's words: "We have press A and Hold A as
  globals for play and details".
- DECIDED (2026-12-11): L3 game rows take the soft resting fill, as the board draws. The
  tab row has no status pill; the L3 menu is temporary, as the quick panel is (owner
  agreed to both).

- DECIDED: The L3 menu is a full-screen takeover. It covers about 82 percent of the
  screen today, which is past the drawer share in section 10.
- DECIDED: With no content behind it to tap, touch closes the menu with Android back or a
  swipe down. A controller closes it with B. It gets no close button. On phones it still
  opens with a double tap.
- DECIDED: The list tabs keep their 16:9 detail pane with play data: total time, sessions,
  last played and the weekly chart. The pane is read-only, and a game in the list takes the
  standard game buttons in `content-general.md`.
- PROPOSED: Conformity changes. The tab strip loses its LB/RB keycaps, marks the selected
  tab with a fill, not an underline, and takes d-pad focus from the content below. Covers
  lift on focus with no glow. The search field and buttons use fills, not outlines.
  Triangle enums become a sliding pill or a value with a down chevron. A grid tab shows
  the focused game's name and a mono fact line under the strip.
- PROPOSED: Game buttons follow the uniform language. "Remove" on Favorites and
  "Favorite" on Random move to Options. Random's row is "Roll again", then the main
  action, right-aligned. Details is reached as on any game.
- DECIDED (2026-12-14): Random's buttons show their hotkeys. The owner's words: "random
  screen needs visible hotkeys (roll again should be easily accessible)".
- PROPOSED: "Roll again" is X, as `L3RandomWide` draws, and works from every stop on the
  page without moving the cursor off it. The main action is Start. X there takes the place
  of the player's X game button, so Favorite is an Options row. On the small layout, where
  the main action has no button, its Start hint stays in the corner.
- PROPOSED: Random shows screenshots only when the game has them. Its pool filters are
  standard rows under a mono header that gives the pool size and roll count.
- Note (shipped bug): Search rows clip their second line.
- DECIDED (2026-12-12): When the six tab labels do not fit the strip, the tabs go
  icon-only and the selected tab keeps its label. The tabs then take their natural widths
  and spread across the row.
