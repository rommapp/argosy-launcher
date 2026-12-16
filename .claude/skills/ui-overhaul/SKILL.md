---
name: ui-overhaul
description: The design contract for Argosy's UI overhaul - the console-feel redesign that replaces the Material-era UI. Load BEFORE building, changing or reviewing any screen, component, token, motion or input behaviour that belongs to the redesign, and before answering what the redesign says about a screen. Holds every owner ruling, grouped by topic and by screen.
---

# UI overhaul

The rules for the redesigned Argosy UI. The owner's ask, which every rule here serves:
"Argosy has been a hodgepodge of UI tests and ideas with a lumpy coat of _google material
design_ underneath it and I want that to die in a fire. Our UI needs to be modern and
cool with a true _console_ feel to it. I want nothing of it to feel like Android except
the random forced popups from the system UI."

This file is the index. The rules are in the files beside it. Read the files for the
screen you are building before the first edit. Do not build from memory of them.

## What a status means

Every rule starts with its status.

- DECIDED: the owner ruled on it. Build exactly that. Changing it needs a new ruling.
- Carried: a rule or a fact from the shipped app that the redesign keeps. File and line
  references were correct in December 2026. Check them before relying on one.
- PROPOSED: drafted during the design review and never ruled on. Build to it, and say so
  when you report the work, so the owner can rule on the built thing.
- OPEN: a question with no answer. Do not pick one. Ask.
- DEFERRED, DROPPED, HELD, PARKED: not built now. DROPPED and "Rejected" lines name
  things that exist in the shipped app, a draft or a board and must not be rebuilt.
- A line with no status, or marked as a note, correction or measurement, is a fact from
  the review. It is not a ruling.

Where two rules disagree, the later ruling wins. Fix the stale line in the same change
and note it in `conflicts.md`, which records the pairs already settled that way. Ask the
owner only when neither rule is later.

## What to read

Always, for any redesign work:

- `foundations.md`: position, devices and scale, surfaces and radius, colour, focus and
  selection, type.
- `input.md`: buttons, holds, hints, enums, centred focus, gamepad against remote and
  touch.
- `content-general.md`: what any game view shows, game buttons, copy, danger actions,
  confirms.
- `motion.md`, the sections "Focus look for buttons and rows", "Overlay glass", "Menus",
  "Navigation drawer", "Modals" and "Danger actions". The file is named for motion and
  also holds the settled look of every overlay.
- `containers-settings.md`: the overlay tiers (drawer, panel, modal, takeover) by screen
  size, the Options menu, the Settings rules and Box Art.

Then by what you are building:

| Building | Read |
|---|---|
| Any Home layout, the nav drawer, app structure | `structure.md` |
| Columns or carousel Home | `structure.md`, then `motion.md` (Columns Home, Launch, Backdrop and orbs, the three Carousel sections, Designing for uneven data) |
| Games grid Home, custom grid Home, its editor, folders, widgets | `structure.md` |
| Library, the games view, filter, Collections | `content-library-and-collections.md` |
| Game Details | `content-game-details.md` |
| Settings, the standard rows, the quick panel | `content-settings.md`, `containers-settings.md` |
| Saves, save history, conflicts, library sync | `content-saves-and-sync.md` |
| In-game menu, L3 menu, game search | `content-in-game-and-l3-menus.md`, `screens-standalone.md` |
| Storage and its sub-screens | `content-storage.md` |
| Custom Shaders | `content-custom-shaders.md` |
| Monthly recap, Play Time | `content-recap-and-play-time.md` |
| Social, the post page, the doodle editor | `content-social.md` |
| Music tab, Music screen, music stats | `screens-music.md`, `screens-music-metadata.md` |
| Media library, Shows, media detail, video player | `screens-media.md` |
| Resume, Apps | `screens-resume-apps.md` |
| Check-In, setup, streaming, touch layout editor, pins, the lock screen | `screens-standalone.md` |
| Notices, the notice band, achievement notices | `notices-icons-packs.md` |
| Icons, Downloads rows and states | `notices-icons-packs.md` |
| Theme packs and customization | `notices-icons-packs.md` |
| Anything on a dual-screen device | `dual-screen.md`, with the `dual-screen` skill for the mechanics |
| Whether a screen was reviewed at all | `coverage.md` |
| What the build has done to each view | `ledger.md` |
| What earlier cycles left for your screen | `owed.md` |

The files cite each other by section number, from the document they were written out
of. The numbers map like this:

| Section | File |
|---|---|
| 1 to 6 | `foundations.md` |
| 7 | `input.md` |
| 8 | `structure.md` |
| 9 | `motion.md` |
| 10, 11 | `containers-settings.md` |
| 12 | the `content-*.md` files |
| 13, 14, 15 | `notices-icons-packs.md` |
| 17 | `coverage.md`, `dual-screen.md`, the `screens-*.md` files |

## The drawn references

The rules win over every drawing. Where a draft and a rule disagree, the draft is wrong.

The playable drafts are in the settled style and show look and layout. They are private
artifacts on the owner's claude.ai account, read by URL with the Artifact tool, which
returns the full source.

- Home, carousel, and the overlays (drawer, Options, quick panel, modals):
  https://claude.ai/artifact/Cn1FH9U4NvzgK1DeciN2Fi
- Home, Columns: https://claude.ai/artifact/NnVW5SSigbvXEW1yGze4o7
- Home, Games grid: https://claude.ai/artifact/98misYbVCcv3K1Yz8PnN19
- Home, custom grid, its editor, folder and widgets:
  https://claude.ai/artifact/M9kGrRD38HtjrYUxD7b2SR
- Game Details: https://claude.ai/artifact/Bz7EKb2i4FmwtBQFcf79zY
- Library: https://claude.ai/artifact/4o3Fzbc4gmtvVutWXMWZDH
- Settings and Box Art: https://claude.ai/artifact/7mJD9CKRmhXmwv2Lih8zVC
- Dual-screen (browsing, the in-game dashboard, editing Home):
  https://claude.ai/artifact/6Lq9qdCHDsv2UocyAzJ7Xi

The source of each draft is also in `drafts/` beside this file (`home.html`,
`columns-feel-lab.html`, `grid.html`, `custom.html`, `details.html`, `library.html`,
`settings.html`, `ds.html`), as plain HTML, CSS and script with sizes in canvas units.
Read the CSS there for exact values. The game data file they load is not included.

The canvas boards are in `boards/` beside this file, one HTML file per board, drawn at
1280 by 720 or 960 by 720 with inline styles, so their pixel values are canvas units.
A screen with no playable draft is built FROM ITS BOARDS. Read every board for your
screen before the first edit. Building a boarded screen from the rule text alone produced
a Save Sync screen the owner rejected. The file names say what each is: `SaveSync*`,
`Saves*`, `LibrarySync*`, `Storage*`, `PlayTime*`, `PlayByGame*`, `MonthlyRecap*` and
`RecapSplit*`, `Social*`, `DoodleEditor*`, `Music*`, `QuickPanelMusic*`, `Media*`,
`ResumeWide`, `AppsWide`, `CheckInWide`, `L3*`, `InGame*`, `Shader*`, `Sets*`. `Wide` is
16:9 and `Narrow` is 4:3.

The canvas, https://claude.ai/artifact/BPsuR7tiuLoZPLVsAgPfbF, covers the screens with
no draft: saves, save sync, library sync, Storage, Play Time, the monthly recap, Social,
the doodle editor, Custom Shaders, Music, media, Resume, Apps, the L3 menu and Check-In.
Its boards predate the settled style. Take layout and content from a board and the look
from the drafts.

What a draft does not prove. Its data values are placeholders. Its motion and input were
checked from still screenshots. Effects such as the Box Art glow are browser
approximations. A device decides those, through `ui-ux-testing` and `debug-device`.

## A screen is done when it matches its drawing

The drafts and boards are why the design review happened. Three checks, none optional:

1. Before building, name the draft or board files for the screen. If you are briefing
   an agent, the brief lists them by file name as the thing to build from.
2. While building, each departure from the drawing is a decision. Make it only for a
   DECIDED rule or because the app lacks the data or would have to change behaviour, and
   write it down.
3. Before calling the screen done, put a device screenshot beside the drawing and list
   what differs. A screen nobody compared with its drawing is not done, whatever the
   tests say.

## How this sits with the other skills

- The redesign replaces parts of `design-handoff/CONTROL-FOUNDATIONS.md`, namely the
  `stripe` and `ring` focus indicators, the toggle's left and right behaviour, the
  enum's triangle cycle form, the secondary and tertiary accent colours, focus tint from
  game art, "Home and Game Detail are locked anchors" and the footer section. It
  replaces in `design-handoff/THEMING.md` the backdrop engine's free values (density,
  scatter, jitter, drift angle and speed) and the surface tint slider.
- DECIDED: "the build laws we are crafting will replace/update the skill". The
  `menu-patterns`, `ui-design-direction` and `design-tokens` skills teach the shipped
  patterns. On a screen the redesign has rebuilt, this skill wins where they disagree,
  and the part of those skills it replaces is rewritten in the same change. On a screen
  not yet rebuilt, they still describe what ships, and a bug fix there follows them.
- Unchanged by the redesign and still binding: `AGENTS.md`, `code-quality`, the input
  stack (`InputHandler`, `clickableNoFocus`, no Compose focus for selection), the
  label-against-token law, the Compose stability contract, and tokens as the only source
  of dimensions and colours. New values go into `tokens.json` first.

## Recording a new ruling

When the owner rules on something during the build, write it into the file for its
screen in the same change that builds it, as a DECIDED line, with the owner's words
quoted where they set the rule's wording or scope. Replace the PROPOSED or OPEN line it
settles. A reading of
the owner's words that the owner has not confirmed is PROPOSED.
