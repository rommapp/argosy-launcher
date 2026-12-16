# Music screens

Covers the music tab of the R3 menu with its Add Tracks view, the Music screen and its
search, the soundtrack and artist pages, and music stats. The composer scraper and the
facts about the music servers are in `screens-music-metadata.md`. The music player is not
redesigned, by a rule in `coverage.md`.

## Music tab of the R3 menu

- DECIDED: The player part of the R3 menu's music tab does not change. That is the disc,
  the title, artist and source lines, the progress bar and the six transport buttons, in
  the shipped order (`ui/components/musicplayer/QuickSettingsMusicPage.kt:441`).
- DECIDED: The music tab browses the whole library, not only playlists and game
  soundtracks. A player with Navidrome has songs that soundtracks do not cover. The tab
  and the Music screen read one library.
- Carried (`ui/components/musicplayer/MusicPlayerViewModel.kt`, `ui/screens/music/`):
  Today the tab reads playlists and soundtracks through the launcher music engine, and
  the Music screen reads Navidrome and RomM albums through a separate library.
- DECIDED: The tab has one "Add Tracks" row, with the browsing behind it. The owner's
  words: "add a generic 'add tracks' button with a list view behind it".
- Rejected: four browse tiles on the tab. The Add Tracks row replaces them.
- PROPOSED: An Up Next row shows the track's cover, its game or artist, and its length.

## Add Tracks view

- DECIDED: The panel does not list the library. There are too many results and two API
  sources. Add Tracks opens on Recent, taken from play history on the device. Search
  reaches everything else and asks both sources at once. Each result shows its source.
  Full browsing is the Music screen's job, reached from an "Open Music" button in the
  view's header.
- PROPOSED: Recent and search results are covers in a grid, three across, with the source
  named on the cover. Confirm adds the item's tracks to Up Next and returns to the tab.
  A row of kinds (Playlists, Albums, Artists) appears only with a search and narrows its
  results.
- DECIDED: Search in the panel uses Argosy's controller keyboard, and the panel stays
  open while it is up. The owner's words: "We use our keyboard and make sure the panel
  doesnt close for it". This is an exception to the keyboard takeover rule in section 10,
  in line with the quick panel's own exception there.
- Carried (`ui/components/keyboard/ControllerKeyboardSheet.kt:79`, `tokens.json`
  `controllerKeyboard`): The keyboard is a sheet along the bottom of the screen at 45
  percent of its height, 50 at most. The panel's music fields are not yet wired to it.
- DECIDED: The search runs on submit, and the keyboard closes on submit. Results show in
  the full panel once the keyboard is gone. Nothing updates while typing, so each search
  is one request to each source.

## Music screen

- DECIDED: The Music screen keeps its columns. Its header holds two buttons, Search and
  Your Listening, reached with Up from the tab row. Group By left the header when the
  groupings became the tab row in the next rule. Group By and Your Listening are
  touch-only today (`ui/screens/music/MusicScreen.kt:325`).
- DECIDED: The groupings are a tab row under the header (From Your Games, Playlists,
  Artists, Albums, Years, Genres). The shoulders step through it, and it is a focus row
  that the d-pad can enter. Focus starts on the columns, not on the row.
- PROPOSED: The triggers take the letter and decade jump on the columns.
- DECIDED: Game soundtracks are mixed in with albums everywhere, with no separate
  Soundtracks grouping. A soundtrack reads as an album whose second line is its platform.
  This also removes Soundtracks from the kinds in the quick panel's Add Tracks view.
- Carried (`data/music/library/MusicSourceRegistry.kt`,
  `data/music/romm/RommMusicSource.kt`, commit 9283ebdaf): The Music screen already reads
  RomM soundtracks beside Navidrome. The quick panel's Soundtracks come from a separate
  path (`SearchSoundtrackGamesUseCase`).

## Recommendations from game history

- DECIDED: The Music screen recommends music from the player's game history. The owner's
  words: "if a user plays a game a lot, we can rec soundtracks OR EVEN generate custom
  _track playlists tuned to their game history_ for music related to those games", and
  "It could also just be a category... like 'monthly listens by your gaming style'".
- PROPOSED: It is a grouping named "From Your Games", first in the row and the one the
  screen opens on. Its columns are a mix generated each month from the games played that
  month, the soundtracks of the most played games with their hours, composers of those
  games, a mix by game genre, and earlier months' mixes.
- Carried: A RomM soundtrack is keyed to its game (`romId` on the track and album,
  `data/music/romm/RommMusicSource.kt:107`), and play time per game is recorded. So
  "soundtracks of the games you play most" needs no matching. Reaching Navidrome music
  from a game needs a match on the composer, which is not verified.

## Search on the Music screen

- DECIDED: The Music screen gets search.
- DECIDED: Search results on the Music screen are a list or grid with groupings, not the
  columns. The owner's words: "for search, we go with a traditional list or grid as well.
  We could offer groupings too".
- PROPOSED: Results are grouped by kind under headings with counts (Albums, Artists,
  Playlists, Tracks). Kinds with art are cover tiles. Tracks are rows with a small cover.
  A row of chips in the header narrows to one kind.
- DECIDED: On the search results the shoulders step through the chips (All, Albums,
  Tracks and so on), under the section rule in section 7.

## Soundtrack and artist pages

- DECIDED: Music pages use the art that belongs to their subject. A soundtrack shows its
  game's background art. An artist shows the artist's own art. The other kind is the
  alternate, so a soundtrack's composer shows their photo and an artist's game work shows
  game covers.
- DECIDED: The soundtrack page leads with the game's background art behind the title. It
  has the platform, year, track count and length, Play and Shuffle, and the track list.
  At the bottom left are the game's cover, a Composer row with the composer's photo that
  opens the artist page, and the player's own play time with View Game.
- PROPOSED: The artist page leads with the artist's photo behind the name. It has the
  biography, Play and Shuffle, Top Songs, the artist's albums as covers, and "In Your
  Library" for similar artists the player owns. The columns stay for browsing. The owner
  allows dropping the columns if another layout suits the page better.
- DECIDED: The artist page is not redrawn for the scraped photos. The photo sits in the
  left part of the page under the scrim as drawn.
- PROPOSED: A photo too small for that space goes in the round chip, and the game's art
  takes the backdrop.
- DECIDED: A scraped photo's credit is the last entry in the Options menu of the artist,
  labelled "Media Credit". It shows the maker, the licence and the source. No credit line
  is drawn on the page.

## Music stats

- DECIDED: Music stats is not redesigned.
- PROPOSED: Three fixes bring it to the rules. The shoulders switch the tabs and the
  triggers do not (section 7). The trigger hint goes. The empty states lose their
  narrating sentences (section 11).
- Carried: Music stats (`ui/screens/musicstats/`) is shelves of covers under three tabs.
  Its cover tiles use a ring for focus, and the triggers switch tabs.
- Correction (no status in the source): Music stats covers should take the Box Art frame
  like every other cover, in place of the generic ring they draw today
  (`MusicStatsShelfViews.kt:240`). The cover focus rule is in `coverage.md`.

## Shelf at Large

- DECIDED (2026-12-12): The side cards beside the centre record show their name on one
  line with an ellipsis, never broken mid-word.

## Open

- OPEN: Focus indicators on Music and music stats. See the focus rule in `coverage.md`.
  No focus treatment drawn on their boards is a ruling.
