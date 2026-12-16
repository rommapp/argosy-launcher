# Dual-screen

Covers dual-screen devices: the control and presentation screens while browsing, the
showcase, the in-game dashboard, the two-screen grid editor, per-screen brightness and
volume, the AYN device findings, and the dual-screen-only views that stay as shipped.

## Approach

- DECIDED: Dual-screen mostly translates the single-screen design. The owner's words: "In
  most cases, it doesn't require any major redesigns". The work starts from an inventory
  of what ships on the second display.
- The Dual Screen Draft, https://claude.ai/artifact/6Lq9qdCHDsv2UocyAzJ7Xi, draws
  browsing (the showcase beside the carousel and the Games grid), the in-game dashboard
  with its Device section, and the grid editor. No dual-screen mock is owed.

## What ships today

- Carried (`ui/dualscreen/`, `hardware/DualScreenManager.kt`,
  `domain/model/ScreenLayout.kt`): Each screen has a role, Primary (menus and the pad),
  Presentation ("Shows what you are looking at, with no controls"), App Screen or Off. By
  default the smallest built-in panel is Primary, so on a clamshell the small lower panel
  controls and the large upper one presents. Only Primary and Presentation swap. The
  presentation screen restates the control screen's focus through one slot model: a game
  showcase (layouts Cinematic, Journal, Logo Only, with shade, blur, cover art and eleven
  stat switches under Settings, Interface, Presentation), a cover collage for a platform,
  collection or settings section, and purpose-built views for Search, the quick menu,
  Play Time, Storage, saves, music, Now Playing and setup. While it is up, the control
  screen gives up its footer hints (they move to the presentation screen's bottom edge),
  the carousel's title block, Home's status pill, Home's video preview, and the Game
  Details hero and running panel.
- Carried, the six views with no single-screen equivalent:
  - The in-game dashboard. It is a rail of Session, States, Trophies, Manual and Guide,
    with Cheats, Disc, Settings and Quit. It is touch only, since the pad stays with the
    game.
  - The grid editor's controls moved to the other screen.
  - The navigation menu and the app dock, each pinnable to either screen. The dock is
    touch only on the presentation screen.
  - A two-screen game's second screen drawn by the emulator, with Match Game Screen Sizes
    on the Thor.
  - The Screen Layout map that gives each screen a role.
  - The Presentation settings.
- Carried, faults found by the code read: `.claude/skills/dual-screen/SKILL.md` lists
  slots that no longer exist and omits seven that do. `ui/dualscreen/README.md` describes
  packages that are gone. Social publishes nothing to the presentation screen. Notices
  show on the presentation screen only when the default display hosts it.

## Control screen while browsing

- DECIDED: On dual-screen, while the presentation screen shows the focused game, the
  carousel's right-hand data column and the grid's details pane leave the control screen,
  and the freed space goes to the game list. The control screen is often too small for
  both jobs, and players who swap the roles want more room for the list. This matches the
  shipped carousel, which already gives up its title block.
- DECIDED: On dual-screen the carousel's control screen keeps the focused game's name as
  a single line, and nothing else of the game's data. It is drawn under the cover row
  beside the position count.
- DECIDED: The same rule covers the Library on dual-screen. Its read-only pane leaves the
  control screen. The drafts do not draw it.
- DECIDED (2026-12-13, "let's make the info more visible for DS mode"): Columns keeps its
  info band on the control screen. The Info Band setting alone decides it, on one screen or
  two. Switched off, the focused game's name stays as one line.

## Showcase

- DECIDED (owner on Thor, 2026-12-11: "The facts are just small is my complaint for the
  larger screen", then of the result "it's fine at this size"): on a wide presentation
  screen the showcase's fact rows use the 22 step with the medium icon, and the platform
  line the 17 step. On a narrow one they stay at 17 and 15.

- DECIDED: The showcase drops the Journal layout and keeps the Cinematic one (cover
  beside the title and stat rows). Logo Only stays. The Layout row under Settings,
  Interface, Presentation keeps two choices, Cinematic and Logo Only. Shipped also offers
  Journal there. It is dropped and not to be built.
- The Dual Screen Draft draws the showcase beside the carousel and the Games grid with
  the game data removed, in the three shipped showcase layouts and with the roles
  swapped.
- PROPOSED: The showcase keeps its shipped structure and takes the settled type, title
  rules and glass.
- PROPOSED: On the small screen the Cinematic layout sets a small cover beside the title
  with the stat rows under both, where shipped stacks a half-width cover over scrolling
  text.
- PROPOSED: Hints on the presentation edge are Favorite, Options and LB/RB only.

## In-game dashboard

- DECIDED: The in-game dashboard keeps its shipped structure and gains device controls.
  They are a Device rail section with one card per screen, each holding a brightness
  slider and a volume slider. The two screens have independent volume, and the system
  volume control does not expose the second one. Performance and LEDs were proposed for
  the section and not picked up, so they stay out.
- The Dual Screen Draft's "In game" view draws the dashboard beside the game. It keeps
  the shipped structure read from `ui/dualscreen/dashboard/`:
  - A rail of Session, States, Trophies, Manual, Guide, Cheats, Next Disc and Settings,
    with Quit in red at the foot. It is a wide rail with a cover header and trailing
    values on the large screen, and icon over label on the small one.
  - The Session page, with save status, total and session play, Save State and
    Screenshot, three recent states with tap twice to load, Manual and Guide cards, and
    the latest achievement.
  - The States grid.
  - The Trophies list.
  - The app dock along the bottom.
- PROPOSED: The rail is the settled dark glass with a tinted fill on the selected
  section. Cards are glass. Save State and Screenshot carry icons.
- The draft does not draw the Manual and Guide readers, the Quit choice or achievement
  comments.

## Per-screen brightness and volume on AYN devices

- Carried (AYN's `com.odin.dualscreen.assistant`, decompiled from the Thor): The primary
  screen's volume is the system music stream. The second screen's volume is the
  `Settings.System` key `secondary_screen_volume_level`, 0 to 15, with a sibling
  `secondary_screen_volume_level_for_headphones`. The second screen's brightness is
  `dual_screen_brightness_level`. Argosy's quick panel drives the second screen's
  brightness through the display service over the root route
  (`BrightnessController.setSecondaryBrightness`), not through that key. Argosy writes
  the volume key over the same root route (`VolumeController.setSecondaryVolume`) and
  draws the slider only where the key reads back a level. Not checked: what applies the
  key in the firmware, and whether other dual-screen devices have one. The volume slider
  for the second screen needs a device proof before it ships.

## Grid editor on two screens

- Carried (`ui/dualscreen/GridEditorChrome.kt` and `GridEditorPresentation.kt`): On
  dual-screen the edited screen shows only the live grid. The other screen draws the
  level pill at the top, a preview of the focused tile at the Tile level, the page
  thumbnails at All pages, and the card strip at the bottom. A picker opens there full
  screen. The pad stays with the grid, and touches on the drawn controls are sent back to
  the editing Home.
- The Dual Screen Draft's "Editing Home" view draws that arrangement unchanged in the
  settled style, with the roles either way round. It does not draw the pickers or a held
  tile.

## Views that stay as shipped

- DECIDED: The remaining dual-screen-only views (the pinnable navigation menu and app
  dock, a two-screen game's second screen, the Screen Layout map, the Presentation
  settings) stay as shipped and are not redrawn. The owner's words: "just gotta make sure
  the surfaces follow our new surface rules for glass effect". The build's job on them is
  to move their surfaces onto the rules in section 3. The Presentation settings lose the
  Journal layout choice.
