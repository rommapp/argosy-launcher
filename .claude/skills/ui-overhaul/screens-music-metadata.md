# Music metadata

Covers the soundtrack scraper that builds the composer table, and the facts about
Navidrome, OpenSubsonic, MusicBrainz, ListenBrainz, Deezer and Wikimedia that it rests on.
The pages that show this data are in `screens-music.md`.

## Composer scraper

- DECIDED: A soundtrack scraper builds a composer table slowly, as a background service,
  with 1.5 seconds between the end of one call and the start of the next. Mixed photo
  quality is accepted as long as coverage is good. The route is the probed one.
  MusicBrainz gives the match and the id, Wikidata the name and description, Wikimedia
  Commons the photo, and Wikipedia the short biography.
- DECIDED: The scraper backs off when a call is refused. The standard gap is 1.5 seconds,
  and each refusal doubles the current gap, for a few steps. The owner's words: "1.5s
  standard. double the current step at each step for a few backoffs".
- PROPOSED, a reading of "a few": three doublings, so 3, 6 and 12 seconds. After a
  refusal at 12 seconds the composer is left for the next pass. A call that succeeds
  returns the gap to 1.5 seconds.
- PROPOSED, from the probe: 1.5 seconds was not tested, and about one second was refused
  four times in twelve. A row keeps the MusicBrainz id, the Wikidata id, the photo's
  size, its licence and its credit, because every photo requires attribution. A match
  below a score floor is not stored. A composer is looked up once and not polled for
  changes, as MusicBrainz asks.
- DECIDED: The scraper lives in Argosy for now. RomM gets a table for it later, using the
  same logic.
- Carried: With the scraper in Argosy, each device scans for itself, so the calls to
  MusicBrainz multiply by the number of devices until RomM holds the table.
- DECIDED: A search that finds nothing is stored and marked missing, so that composer
  does not queue again.
- PROPOSED: Where Navidrome already holds the composer, its photo and biography are used
  and nothing is scraped for that composer.

## What Navidrome serves

- Carried, from Navidrome's docs (navidrome.org, Subsonic API, External Services and
  Artwork pages): Navidrome serves artist and album information to clients through
  `getArtistInfo2` and `getAlbumInfo2`, top songs through `getTopSongs`, similar songs
  through `getSimilarSongs2`, and lyrics through `getLyricsBySongId` (from file tags and
  `.lrc` files). The artist data comes from services the server calls. Deezer (artist
  images, biographies, similar artists, top songs) and ListenBrainz (artist links,
  similar artists, top songs, similar songs) are on by default and need no key. Last.fm
  needs the server admin's key and, from 2026-12-01, a Pro account. An artist image is
  resolved from an `artist.*` file first and an external service second. Not verified:
  the exact response field names, which are in the OpenSubsonic docs.
- Carried, from the OpenSubsonic docs (`getArtistInfo2`, `search3`): `getArtistInfo2`
  requires an `id`, described as "The artist, album or song ID", so it needs something
  the server already has. Its example response has a biography, a MusicBrainz id and
  three image URLs. Neither page describes a lookup by name or by MusicBrainz id for an
  artist the server does not hold. So Navidrome can supply a soundtrack composer's photo
  only when that composer is also in the Navidrome library. Whether a server accepts an
  id it does not hold was not tested.

## What the outside services allow

- Carried, from each service's own pages: MusicBrainz needs no key, requires a
  descriptive User-Agent, allows one call a second, and asks clients to spread calls out
  and not poll for changes. It returns ids and links (Wikidata, homepage), not photos or
  biographies. ListenBrainz allows one call a second, and its artist endpoint returns
  links and tags, not photos or biographies. Its lookup endpoints need a user token.
  Deezer has the photos and biographies, but its terms (updated 2026-10-27) grant access
  selectively, limit use to non-commercial, and forbid local copies and building a
  database of its content. Its API reference sits behind a login and was not read. Not
  checked: the MusicBrainz data licence, and Wikidata or Wikimedia Commons as an image
  source.
- Carried, a probe run with the User-Agent `Argosy/3.4.0` and no key, on thirteen game
  composers (one famous, twelve lesser-known or indie): all thirteen matched on
  MusicBrainz at score 100 and all had a Wikidata link and an English Wikipedia article.
  Ten had a photo on Wikimedia Commons and three had none. Two of the ten were about 160
  pixels wide. Most are convention or event snapshots, one is a press portrait, and one
  shows the composer hiding behind a prop. Every photo's licence requires attribution (CC
  BY or CC BY-SA). Japanese composers' main names are stored in Japanese, so a strict
  name-field search for the Latin spelling finds nothing while a plain search works.
  MusicBrainz returned 503 on four searches at about one call a second and accepted them
  with gaps of four seconds. Wikimedia's API terms and limits were not read.
