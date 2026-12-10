# Resume and Apps

Covers the Resume screen with its player card, and the Apps screen.

## Both screens

- DECIDED: Resume and Apps use one layout at every width and get no separate 4:3 boards.
  The card row and the icon grid show fewer items on a narrower screen.

## Resume

- Carried, the shipped Resume screen (`ui/screens/running/RunningAppsScreen.kt`, strings
  in `strings_running.xml`): It is already titled "Resume" in the drawer and the header,
  and it also opens as an overlay over a game. On a rooted device it is a row of 16:9
  snapshot cards at half the screen's width, with a caption under each (cover thumb,
  title, platform) and, for the focused one, "Saved" time and achievements. Off root it
  is a vertical list and lists built-in games only. The focused card is drawn with a halo
  and a 2dp ring (`:937`). The left face button closes the focused item, the top one
  closes all, and the triggers skip the music track. A game asks before closing and an
  app does not. Focus starts on the first card, in slot order, not on the game the player
  came from.
- DECIDED: On Resume, Close moves to the top face button as the item's quick action, and
  Close All moves into the Options menu (section 7). Focus starts on the game the player
  came from.
- DECIDED: Two Resume behaviours stay as shipped. Devices without root get a vertical
  list of built-in games only, and an Android app closes without asking while a game
  asks.

## Resume player card

- DECIDED: The Resume screen's player card stays as shipped. It is the richer player
  display on purpose, because it expands to show the playlist.
- Carried (`ui/components/resumeplayer/ResumePlayerCard.kt:58`, tokens `resumePlayer`):
  The card is up to 520 wide and 72 tall, with a square cover, "title - artist", a wave
  progress line, previous, play or pause, next, and a queue button that opens the
  running-order panel under it.

## Apps

- Carried, the shipped Apps screen (`ui/screens/apps/AppsScreen.kt`): A header ("Apps",
  "Hidden Apps" or "Reorder Apps") over one grid of 64dp icons with a label, three to
  seven columns by density and width, in the player's saved order. No sections, search or
  sort. The top face button starts reordering, the left one swaps to the hidden list, and
  Select or a held confirm opens Options (App Info, Open on screen, Add to Home, Pin to
  App Bar, Hide, Reorder Apps, Uninstall). Focus is a fill, but a lifted tile in reorder
  gets a 2dp border. An app carries its package, label, a system flag and whether it
  declares itself a game.
- DECIDED: Apps is one page with two groups, Games and Apps, and the groups replace the
  hidden list. Reordering an app across the line moves it between them. Games starts with
  the apps that declare themselves games, and the player decides from there. Hide, Show
  and the hidden list go. Do not build them.
- DECIDED: System apps stay out of the list by default.
- DECIDED: On Apps a "System Apps" button in the header lists the system apps and adds or
  removes one. Reorder is the other header button, as a page-level action (section 7).
  The top face button is the item's quick action, Add to Home. A lifted tile in reorder
  is shown without an outline.
- The header buttons carry icons, and System Apps takes the Android icon. Both rules are
  in `coverage.md`.

## Open

- OPEN: Whether the focus ring leaves the focused Resume card while the halo stays. The
  owner agreed to it once on a wrong reason, and the question is open again.
- OPEN: Focus indicators on Resume and Apps. See the focus rule in `coverage.md`. No
  focus treatment drawn on their boards is a ruling.
