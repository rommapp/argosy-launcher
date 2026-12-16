# Media screens

Covers the media library, the Shows library, the media detail page with its downloads,
and the video player.

## As shipped

- Carried, the shipped media screens (`ui/screens/media/`, `ui/screens/player/`): The
  library is a heading, a tab per server library and one grid of 2:3 posters in name
  order, with no sections, hero art, sort, filter or search. Continue Watching and Next
  Up exist only as rows on Home. The detail page has a blurred backdrop, a left rail
  (Play, Download, Favorite, Mark Watched, Options, then Seasons, Episodes, Cast, More
  Like This) and a content column with a poster, facts, overview, season tabs and episode
  rows. The player is its own activity with a scrubber that shows chapter ticks and
  thumbnails, and a row of icon buttons. The top face button plays or resumes in the
  library, toggles favourite or watched on the detail page and opens subtitles in the
  player. A on an episode plays with no resume prompt, while the library asks. A focused
  cast member does nothing on confirm.

## All media views

- DECIDED: Media uses Jellyfin's vertical posters wherever it can. Continue Watching and
  Next Up are the exception and show wide 16:9 images.
- DECIDED: On every media list or grid view confirm plays, the top face button opens
  Details and Select is Options. On a detail page the top face button is Favorite. The
  owner's words: "confirm should play, top
  should open 'details' on all views (or whatever the current mapping is for games)".
  Today the top button plays or resumes in the media library and confirm opens the detail
  page, which swaps.
- DECIDED: The media screens use one layout at every width and get no separate 4:3
  boards.

## Media library

- PROPOSED: The media library opens on an "Up Next" tab ahead of the server's libraries,
  with shelves for Continue Watching and Next Up as 16:9 cards with progress. A library
  tab is a grid of posters with the year under the title, a progress bar when started and
  a check when watched. On every tab the focused item's backdrop, title, facts and
  overview lead the page. Search is a header button.
- DECIDED: A library of shows is drawn as columns, like Home. Each show is a tall column
  of its poster. The focused column widens to show the latest episode to play, as a wide
  still. Up and Down scan through the episodes. The show's poster sits at the bottom left
  with its metadata. A button opens the full show details page.
- Rejected: stacking season posters in the focused column and flipping seasons with Up
  and Down.

## Media detail page

- PROPOSED: The media detail page uses the approved game details layout. The left rail is
  sections (Overview, Episodes, Cast, More Like This), not actions. The actions are one
  row under the title, each carrying its button mark. A show's row is Options, Favorite,
  and Play or Resume. A movie's row adds Download before Play, by the DECIDED rule below.
  Mark Watched, Refresh From Server and Go to Library move into Options. Status lines under
  the row give the episode to resume, the download state and the rating. The backdrop
  shows unblurred on the right. Today the rail stacks Play, Download, Favorite, Mark
  Watched and Options above the sections.
- DECIDED: The media detail page shows the poster. It sits beside the title, with the
  progress bar along its bottom edge.
- DECIDED: Download is a foreground action on a movie's detail page. A show offers
  download per season and per episode.
- Favorite is in the action row and on the top face button on every detail page. That
  rule is in `coverage.md`, and it sets a movie's action row at four buttons (Options,
  Favorite, Download and Play).

## Episodes and downloads

- DECIDED: Per-episode download is in the episode's Options menu. Confirm on the row
  plays the episode, and the top face button stays Favorite.
- DECIDED: Download Episode and Download Season are both in that Options menu. There is
  no Download Season button on the season tab row.
- Rejected: per-episode download on the top face button, or as a control on the row
  reached with Right.
- PROPOSED: The tab row shows how many of the season's episodes are held, as a status and
  not a control. Each episode row shows its state at the right edge as a status mark
  (downloaded, downloading with a percentage, or nothing). An episode's Options also
  holds Mark Watched, and the Remove forms once something is downloaded.

## Video player

- DECIDED: The video player is left as shipped, like the music player. Its two gaps are
  noted for later and not designed. It has no playback speed, and its icon buttons show
  their names only in a caption line.

## Open

- Wanted by the owner, not yet designed: when focus rests on a movie, the active row
  slides to the bottom, the rest of the interface fades out and the trailer plays, with
  the list still scrollable.
- Carried (grep of `app/src/main`): The media code reads no trailers from the server
  today. Games already play a clip or a YouTube trailer through
  `ui/components/GameVideoPlayer.kt`.
- To check: what trailer data Jellyfin offers, for the movie trailer idea above.
- OPEN: Focus indicators on Media. See the focus rule in `coverage.md`. No focus
  treatment drawn on the Media boards is a ruling.
