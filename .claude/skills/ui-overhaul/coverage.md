# Coverage

Lists every screen or view the coverage section of the design contract names, with what
the review says about it, and holds the rules that concern the whole build. Section
numbers in these files refer to sections of the design contract.

## Rules for the whole build

- DECIDED: Focus indicators are left open on Resume, Apps, Search, Music, music stats,
  Media, the save timeline and QuayPass. They are settled later, as part of the real
  design work, with specs and samples. No focus treatment drawn on their boards is a
  ruling.
- Correction (no status in the source): A cover's focus frame and glow come from the
  player's Box Art settings (section 8) and stay. Section 5 bans the outline on rows, not
  on covers. Do not treat "focus on a cover is not a ring" as a fix.
- Correction (no status in the source): The Music, Media, Apps and Search boards show a
  focused cover as a grey pad behind the tile. That is a mock shorthand and not the rule.
  A focused cover takes the Box Art frame, glow and lift.
- DECIDED: The music player is not redesigned. Its parts are standard components and are
  drawn as shipped wherever they appear, which is the Now Playing screen, the player part
  of the R3 menu's music tab, and the Resume screen's player card. The wave progress
  indicator is one of those components and stays. A board that shows the player copies
  the shipped one and does not restyle it.
- DECIDED: A header button carries an icon with its label. This restates section 14 for
  header buttons. The Apps and Music header buttons follow it.
- DECIDED: An icon means one thing across the app. The gear is Settings and is not used
  for anything else. System Apps takes the Android icon.
- DECIDED: Favorite is universal. It is in the action row and on the top face button on
  every detail page, for games and media alike. So a movie's action row is Options,
  Favorite, Download and Play, four buttons, which is an exception to the three proposed
  in section 11.
- DECIDED: The light theme gets no mock. The build holds every surface to the colour and
  surface rules in sections 3 and 4, and light is judged on a device.

## Screens with rules

Screens reviewed with boards or decided rules. Where a file is named, the coverage
section's rules for that screen are in it.

- Home (Columns, carousel, custom grid, Games): has rules. Its dual-screen rules are in
  `dual-screen.md`. Pinned collections are a column or section on Home
  (`screens-standalone.md`).
- Library: has rules. Its dual-screen rule is in `dual-screen.md`.
- Collections and sets: has rules.
- Game details: has rules. Its 4:3 layout is closed and no longer unreviewed.
- Settings and the quick panel: has rules.
- The in-game menu: has rules.
- Save sync: has rules.
- Library sync: has rules.
- Downloads: has rules.
- In-game achievement notices: has rules.
- Storage settings: has rules.
- The playtime stats screen: has rules.
- The monthly recap: has rules. The recap design treats unlocks as its main content.
  PARKED by the owner: RetroAchievements unlocks can sync after the recap is built, so a
  recap can draw none. That is a data timing matter, not a design one.
- Social (Feed, the post page, Friends, Alerts, Profile, Create Post): has rules.
- The doodle editor: has rules.
- Custom Shaders: has rules.
- The music tab of the R3 menu and its Add Tracks view: has rules, `screens-music.md`.
- The Music screen and its search: has rules, `screens-music.md`.
- The soundtrack page and the artist page: has rules, `screens-music.md`.
- The composer scraper (a background service, not a screen): has rules,
  `screens-music-metadata.md`.
- Game search, the Search tab of the L3 menu: has rules, `screens-standalone.md`.
- QuayPass Check-In: has rules, `screens-standalone.md`.
- Resume, with the Resume overlay over a game: has rules, `screens-resume-apps.md`.
- Apps: has rules, `screens-resume-apps.md`.
- The media library and the Shows library: has rules, `screens-media.md`.
- The media detail page: has rules, `screens-media.md`.
- The showcase on the presentation screen: has rules, `dual-screen.md`.
- The in-game dashboard: has rules, `dual-screen.md`.
- The grid editor on two screens: has rules, `dual-screen.md`.

## Screens that stay as shipped

- The music player (Now Playing, the player part of the music tab, the Resume player
  card): stays as shipped, by the rule above.
- Building your Library: stays as shipped, not redesigned by decision.
- Music stats: stays as shipped, with three proposed fixes, `screens-music.md`.
- Streaming (a launch dialog and a controls card, no screen of its own): stays as
  shipped, with three proposed fixes, `screens-standalone.md`.
- Setup and first run: stays as shipped, `screens-standalone.md`.
- The touch layout editor: stays as shipped and touch-only, with four proposed fixes,
  `screens-standalone.md`.
- The video player: stays as shipped, `screens-media.md`.
- The pinnable navigation menu and app dock, a two-screen game's second screen, the
  Screen Layout map and the Presentation settings: stay as shipped, with their surfaces
  moved onto the section 3 rules, `dual-screen.md`.
- The cover collage and the purpose-built presentation views (Search, the quick menu,
  Play Time, Storage, saves, music, Now Playing, setup): listed as shipped in
  `dual-screen.md`, with no ruling of their own.

## Screens covered elsewhere or dropped

- Manage Pins: DROPPED as a screen, `screens-standalone.md`.
- The save timeline: covered by the saves drawer in section 12, `screens-standalone.md`.
- The social event detail: covered by the post page in the Social section.
- The Journal showcase layout: DROPPED, `dual-screen.md`.

## Not reviewed

- Modals, across screens: not reviewed.
- Settings one-offs: not reviewed.
- Phone layouts: nothing is designed for them specifically, by the section 2 ruling.
