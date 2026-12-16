# Foundations

The rules for position, devices, surfaces, color, focus and selection, and type in the
redesigned Argosy UI.

Every rule starts with its status.

- DECIDED: the owner ruled on it.
- PROPOSED: drafted, not yet ruled on. Build to it, and expect it to change.
- Carried: a rule or a fact from the shipped app or the existing records that the
  redesign keeps.
- Unstatused: the source states it without a status.

## Position

- DECIDED: The current UI constraints are open to replacement. The overhaul favors one
  consistent design language, defined surfaces, and broad customization inside constraints.
- DECIDED: The overhaul has to fix seven things.
  1. The app reads as a stock Android app.
  2. The design language is disjointed and in places contradicts itself.
  3. Layouts fail to adapt between small and large screens.
  4. Modals, drawers and full-screen overlays do not adapt by device size.
  5. Backdrops compete with content. They should be subtle under rich content.
  6. Screens should be informative without being overloaded.
  7. Games with rich scraped metadata and games with almost none must both look right.
- DECIDED: Nothing in Argosy looks like Material Design or like an Android app. The
  owner's words: "Argosy has been a hodgepodge of UI tests and ideas with a lumpy coat of
  _google material design_ underneath it and I want that to die in a fire. Our UI needs to
  be modern and cool with a true _console_ feel to it. I want nothing of it to feel like
  Android except the random forced popups from the system UI."
- DECIDED: Argosy is a game-focused frontend, and its screens move away from flat lists
  wherever they can. The owner's words: "We are making a game focused frontend. I wanna
  get away from flat lists as much as we can". A screen about games or people gives the
  game's art room and varies its layout, in place of equal rows top to bottom.
- DECIDED: The flat-list rule generally stops at Settings, where rows of controls are the
  content.
- DECIDED: Argosy's edge shapes what the UI leads with.
  - It is the best save sync launcher available.
  - It integrates at system level, like a console or a PC gaming device.
  - It has social features, which also supply data such as what friends are playing.
- PROPOSED: The UI leads with live state. Save state, device state and friend presence are
  content, shown in plain words wherever a game appears. Mechanism (slots, channels, paths,
  raw slugs) sits one action deeper.
- DECIDED: Style is discussed as seven dials, each set on its own, and not as bundled
  looks. The method is to pick three adjectives and set each dial to serve them. The dials
  are listed here.
  - Shape (rounded, sharp, or angled).
  - Material (flat, solid cards, frosted glass, or physical texture).
  - Depth (flat planes, or stacked layers with art behind).
  - Light (gradients, vignettes, glows, bloom, rim light).
  - Ambience (grain, scanlines, particles, animated backgrounds).
  - Motion (snappy, springy, floaty, glitchy).
  - Type voice (geometric, condensed, mono, rounded, pixel).
- Carried: Three bundled directions were drawn on Home and game details (Cut, Glass, Deck;
  files `StyleCut*`, `StyleGlass*`, `StyleDeck*` in the canvas folder, not on the canvas).
  The owner's response: "deck might be closer to acceptable but in general I feel like we
  are missing my intention".

## Devices

- DECIDED: First-class targets are handhelds in landscape at 16:9 and 4:3, TV, and
  dual-screen devices. These get designed and mocked.
- DECIDED: Phones at 20:9 are supported, not first-class. They must work and stay legible
  in portrait and landscape. Nothing is designed for them specifically.
- PROPOSED: A layout rule that holds at 4:3 is assumed to hold on a phone in landscape.
  Portrait gets one sanity pass per screen.
- DECIDED: The UI is designed to a reference canvas and the whole canvas is scaled to the
  device, the way console UIs work. Every 16:9 handheld and a TV get the same composition.
  4:3 gets the same heights with less width.
- PROPOSED: The reference canvas is 720 units tall. The mocks are drawn at 1280 by 720.
- DECIDED: Scale is applied once, at the root of the UI, so every dimension and every text
  size follows it, including literals and library components. It is not applied token by
  token. The shipped per-token scaling is dropped and not to be built. It multiplies
  dimension tokens one at a time, so 632 literal `dp` values in `ui/` and every
  library-sized component ignore it. The verdict in `CONTROL-FOUNDATIONS.md` that there is
  no global scale multiplier and that the default 100 is final is dropped with it.
- DECIDED: The computed scale is the default, so a new install looks right without the
  player finding a slider. The setting becomes a few named steps around that default. The
  shipped default of 100 is wrong on every handheld (the owner's Odin3 runs at 60).
- DECIDED: The named steps are measured from the computed scale. Their values are in UI
  Scale below. Compact never goes below the floor, so on the smallest
  screens it does nothing.
- DECIDED: The scale has a physical floor. On a small screen it never drops below what
  keeps body text at a minimum physical size.
- DECIDED: The floor is about 1.2mm of font size for the smallest type step, Caption at 12
  units. A 6 inch 16:9 handheld gives 1.25mm, so the floor does not engage there. An RP
  Mini V2 gives 1.09mm, so the UI scales up about 10 percent and the layout has about 655
  units of height. Every screen must survive that. The 1.2mm figure is an estimate from the
  owner's Odin3 setting and is not yet checked on the smallest device.
- PROPOSED: Touch targets keep their own physical minimum, independent of how small a
  control is drawn.

## Surfaces

- DECIDED: Surface roles are named `base`, `raised`, `overlay` and `sunken`. These replace
  the Material names (`background`, `surface`, `surfaceVariant`, `surfaceElevated`), which
  are dropped and not to be built.
- DECIDED: The base is a subtle gradient. It is low contrast and is generally enough on its
  own.
- PROPOSED: The gradient takes its hue from the theme. Art screens skip it.
- DECIDED: The hex pattern is a faint background texture. It is not used everywhere.
- DECIDED: The animated hex wave means the app is busy with no known end. It is background
  texture and never carries progress. A progress bar and counts carry progress.
- PROPOSED: The hex wave replaces the stock spinner as the indeterminate loading state.
- PROPOSED: On game screens (Home, game, launch) the game's art is the body, dimmed under a
  fixed scrim so text contrast is guaranteed.
- PROPOSED: Raised surfaces (rows, cards) are opaque. Overlay surfaces (panels, menus,
  modals, the notice band) are opaque or heavily blurred, with a scrim behind anything that
  leaves content visible. Text from the screen behind never shows through.
- PROPOSED: Each effect has one job. Blur sits behind overlays. Pattern belongs to the
  base. Gradients are for the base and for art scrims.
- DECIDED: Four radius roles on the 720-unit canvas. Containers are rounder than what they
  hold. The roles in `CONTROL-FOUNDATIONS.md`, which gave panels a smaller radius (6dp)
  than the controls inside them (8dp), are dropped and not to be built.

| Role | Radius | For |
|---|---|---|
| Container | 12 | Panes, panels, drawers, modals, cards |
| Control | 10 | Rows, buttons, fields, the sliding pill's track |
| Small | 6 | Chips, badges, the hint glyph backing |
| Full | Half the height | Toggles, the pill's thumb, the notice band's rounded end |

- DECIDED: Nested corners are matched. When a rounded shape sits inside another, the inner
  corner radius is scaled to the outer one so the two curves begin and end together. In
  practice the inner radius is the outer radius minus the gap between the shapes.
- DECIDED: The nested rule overrides the table when shapes sit close. A row 4 units inside
  a 12 pane takes 8, not 10.
- PROPOSED: The nested rule applies when the gap is smaller than the outer radius. With a
  wider gap the inner shape takes its own role radius.
- PROPOSED: Where two shapes are meant to read as nested, the gap is at most about half the
  outer radius. A gap close to the radius leaves the inner corner nearly square, which
  reads as unmatched even though the curves share a center.
- DECIDED: The nested rule covers shapes that are inset, one inside another. Shapes that
  are stacked share one radius. The "spine" cover variant is the case. Without the full
  border the spine sits beside the cover, not inside it, so its corners match the cover's.
  That is not an exception to the rule.
- DECIDED: Covers keep the radius from the player's Box Art setting.

## Color

- DECIDED: One accent color. The secondary accent and its Settings row are removed. Do not
  build them.
- PROPOSED: Roles each have one meaning.
  - `accent`: the chosen value and the main action.
  - `focus`: the fill on whatever the cursor is on.
  - `status.good`, `status.warning`, `status.critical`, `status.info`: fixed across themes.
- Unstatused: Every color role needs a dark and a light value.
- DECIDED: The accent's lightness is biased 15 away from the theme. It starts at 65 percent
  on the dark theme and 35 percent on the light theme. A hue at 50 percent is not readable
  in both themes. Blue and purple vanish as text on dark, and yellow, green and cyan vanish
  on light.
- DECIDED: A contrast check then nudges the lightness until the accent passes 4.5 to 1 as
  text against both the row and the focus fill. `readableAccent` (`ui/theme/Color.kt`) does
  this today from a start of 50, with caps at 70 and 40, and custom accents are fixed at 70
  percent saturation and 50 lightness (`ui/theme/AccentHue.kt`).
- Rejected: setting every hue to one perceived brightness. It evens the set but turns red
  salmon and the rest pastel.
- DECIDED: Text on the accent is dark in the dark theme and white in the light theme.
- DECIDED: The focus fill is the primary colour at low opacity, about 24 percent on a
  panel or row and about 34 percent directly on art (`motion.md`, "Focus look for buttons
  and rows"). This is the later ruling. It replaces the earlier neutral fill, which was
  never tinted with the accent. The accent text on a focused row must still pass 4.5 to 1
  against the tinted fill.
- PROPOSED: Focus never takes its color from game art. Art color stays in the backdrop.

## Focus and selection

- Carried from `CONTROL-FOUNDATIONS.md`: Focus changes a control's surface and never its
  position or size. The cover tile's lift is the one exception.
- DECIDED: Focus on a row is a fill. No outline ring on rows.
- DECIDED: The scope of the ring rule, in the owner's words: "the ring rule was
  specifically for menu lists". It does not govern covers, cards or tiles.
- DECIDED: Focus on an accent-filled control is an accent border separated from the control
  by a gap, as the music player's transport buttons do today. The notice band's disc is
  built the same way.
- DECIDED: The gapped accent border also marks focus on the rectangular primary button, and
  on other accent-filled controls where it makes sense. It is not used on controls that sit
  inside a row, such as the enum and the toggle. The row's fill shows focus there.
- DECIDED: No accent stripe along one edge of a rounded box to mark the selected item. The
  `stripe` indicator that `CONTROL-FOUNDATIONS.md` assigns to nav rows is dropped and not
  to be built.
- PROPOSED: Selected (the current value or page) is shown with the accent on the label,
  icon or pill fill, and is visible at rest as well as under focus.

## Type

Faces.

- DECIDED: Two typefaces with fixed roles. Hanken Grotesk carries names, titles, labels and
  body. Victor Mono carries fact lines (platform, year, size, counts). Both are under the
  Open Font License. Earlier mocks use Manrope and IBM Plex Mono in spaced capitals. They
  predate this rule.
- Carried (`ui/theme/CustomFonts.kt`): Players can load their own display and body fonts,
  so these two faces are defaults.
- DECIDED: A player's chosen font replaces the fact lines too. There is no third slot, and
  Victor Mono is not kept fixed.
- PROPOSED: The body font is the one that replaces fact lines. The italic that marks a
  state on a fact line is then whatever the player's font provides, so a state must never
  rely on the italic alone. The words carry it.
- PROPOSED: Victor Mono's cursive italic is reserved for one job, a state on a fact line
  such as "Not installed". The sans italic is used only for rendered markdown.
- Carried: Italics are not an importance tool. They appear in three files, for rendered
  markdown and one settings section.
- DECIDED: Numbers inside a sans line ("31 of 52", "2 days ago") stay in the sans with
  tabular figures on. A line never changes face partway through.

Case.

- DECIDED: Fact lines are set in normal case with no added letter spacing. Section labels
  and platform names in running text are in the sans. Spaced mono capitals are dropped.
  They cost about 40 percent more width and read as machine-made.
- DECIDED: Labels are in title case. The owner's words: "I lean toward actual labels being
  Typed Like This (except things like, a, the, to, of, in....)". The earlier sentence-case
  rule for labels is dropped.
- PROPOSED: A label is the name of a thing or an action. Screen titles, group headers,
  setting names, button and menu labels, footer hints and tabs are labels and take title
  case ("Delete Game", "Largest First", "Caches & System"). Group headers are the exception
  below. Anything that states a fact or reads as a sentence stays in sentence case. That
  covers fact lines, state words ("Not installed"), descriptions, notice text and dialog
  questions.
- PROPOSED: Short words stay lower case inside a label. These are a, an, the, and, or, but,
  to, of, in, on, at, by, for and with. The first and last word are always capitalised.
- DECIDED: Group headers inside a screen are the one place capitals are used. They are set
  in the sans, small, in capitals with slight letter spacing, at secondary strength and
  without the accent colour. Capitals there mean "this is a header, not a row", which
  matters now that row labels are title case too. Screen titles are not group headers and
  stay in title case. Scripts without capitals, such as Japanese, rely on the size and
  strength alone.
- PROPOSED: Names that come from outside (game titles, achievement names, platform names,
  file names) are shown as the source gives them and are never recased.

Scale.

- DECIDED: The type scale has seven steps on the 720-unit canvas. Nothing is smaller than
  12. The mocks use 11 in places. Those move to 12.

| Step | Units | For |
|---|---|---|
| Hero | 40 | A game's name on its own page |
| Screen title | 26 | "Library", "Settings" |
| Section title | 22 | A section inside a screen |
| Row | 17 | Row labels, game names in lists |
| Body | 15 | Descriptions, pane values, buttons |
| Fact | 13 | Victor Mono fact lines, section labels |
| Caption | 12 | Series name, hints, faint text |

Game titles.

- DECIDED: A game title is split in two. The series name is smaller and sits on its own
  line above the entry title. The series is normal weight and the entry title takes the
  title weight (`GameTitle.kt`).
- PROPOSED: In a single-line row, where there is no room to stack, the two stay on one line
  and the split is by weight alone, as the shipped lists do.
- DECIDED: Font size is flexible within a reasonable range, so that a title or other key
  content stays on one line as much as possible.
- DECIDED: The floor is 85 percent. A title has two sizes, full and 85 percent, then wraps
  to a second line, and is never cut with an ellipsis.
- Carried: `GameTitle.kt` does this today with a single fallback step, to 85 percent of the
  title size.

Text importance.

- PROPOSED: Text has four levels, and each level is a fixed pairing. A screen picks a level
  and never sets alpha or weight by hand.

| Level | For | Strength | Weight |
|---|---|---|---|
| Primary | What the line is about: a game's own name, a row label, a value | Full | Bold in titles, semibold in rows |
| Supporting | Context for the primary: the series name, a subtitle, a description, a state fact | One step down | Normal |
| Fact | Metadata: platform, year, size, counts | One step down | Victor Mono, normal case, small |
| Faint | Technical detail, hints and disabled text | Two steps down | Normal, smallest size |

- PROPOSED: Each tool has one job.
  - Size marks structure: title, body, caption. A screen uses at most four sizes. Size
    never marks emphasis inside a line.
  - Weight marks importance inside a line or a pair. Bold is the part that matters and
    normal is its context. Three weights exist: normal, semibold and bold.
  - Strength (transparency) marks distance from the subject. Three strengths exist, and
    they are the text tokens `text.primary`, `text.secondary` and `text.faint`.
  - Capitals are not an importance tool. Case follows the label rule above (labels in title
    case, facts and sentences in sentence case). All capitals are used only for group
    headers and for abbreviations such as PS1 and GB.
  - Color is never an importance tool for plain text. The accent means chosen or main
    action, and status colors mean status.
- PROPOSED: One tool changes per step. A line does not get bigger, bolder and brighter at
  once.
- Carried: Technical detail, such as a title ID, is small, light and faint.
- Carried: Supporting text is the text color at reduced strength. The shipped tokens
  define 0.7 for secondary text and 0.8 for subtitles. The table below replaces those
  two values.
- DECIDED: Text strengths are the theme's one text color at reduced opacity, not separate
  greys. Opacity blends with whatever is behind it, where hand-tuned greys need a value per
  background and per theme. 70 percent is the floor. At 60 the light theme fails 4.5 to 1.
  Disabled is the only strength allowed to fail. The columns after Opacity give the
  contrast ratio of each strength.

| Strength | Opacity | Dark on row | Dark on focus | Light on row | Light on focus |
|---|---|---|---|---|---|
| Primary | 100% | 16.3 | 10.3 | 14.4 | 11.1 |
| Secondary | 85% | about 12 | about 8 | about 9.5 | about 7.8 |
| Faint | 70% | 8.4 | 6.0 | 5.8 | 5.1 |
| Disabled | 40% | fails | fails | fails | fails |

- Unstatused: These strengths replace the mocks' greys. The fact-line grey (#9AA1B0) fails
  on a focused row at 4.4 to 1, and the muted grey (#5B6272) fails everywhere at 3.0.
- Unstatused, the owner's caution: Reduced-opacity text reads harder when stacked on a
  translucent surface. Raised surfaces are opaque and overlays are opaque or blurred over a
  scrim (see Surfaces), so the case is text over art, which depends on the fixed scrim.
- PROPOSED: The three strengths are tokens, and no screen sets text alpha by hand.
- PROPOSED: Supporting and faint text must still pass contrast against its surface.
  Disabled text is the only exception.
- DECIDED (2026-12-12): Text set straight on cover art gets contrast from a scrim behind
  it, in its normal colours. A glow or outline around the glyphs and a box behind the text
  were both tried and rejected. The owner: "A glow outline, even at 100% opacity, just
  doesnt provide the visual clarify needed. A box is probably too much of a design break."

## UI Scale

- DECIDED (2026-12-12): Large is a canvas step of 1.4. Compact stays 0.9 and Default 1.0.
  Text-only scaling (Theme > Fonts) is not the answer, because fixed-width slots truncate
  the extra size.
- DECIDED (2026-12-12): A step above Large, after a Pocket DMG owner (3.92 inches, 1240 by
  1080) found the largest size too small. The owner: "We need slightly larger". PROPOSED: it is
  called Extra Large and is 1.6. The Pocket DMG then has about 470 by 409 units.
- DECIDED (2026-12-12): The owner asked that larger text not break the layout. At Large a
  layout gives way in a fixed order: it drops the least important line or column, then
  stacks, then wraps. A title wraps before it truncates and never truncates mid-line. A
  label truncates with an ellipsis, never mid-word and never hard-clipped. The order for
  each screen is in that screen's file.
- DECIDED (2026-12-12): The presentation screen follows UI Scale like the control screen.
  The showcase grows with the step instead of fitting to its frame.
- DECIDED (2026-12-12): The nav drawer's width is capped at a share of the screen
  (`navDrawer.maxWidthRatio`), so it stays a side drawer at Large.
- PROPOSED (2026-12-12): The nav drawer and the quick panel each have a minimum width
  (`navDrawer.minWidthDp`, `quickPanel.minWidthDp`) that wins over their share of the screen,
  so their labels fit on the smallest devices at Extra Large.

## Open

No entry in these sections has OPEN status. The source marks these points as unchecked.

- The 1.2mm scale floor is not yet checked on the smallest device.
- Neither typeface is checked on a device at real size.
- Japanese fallback beside the two faces is not checked. Victor Mono is not expected to
  carry Japanese glyphs. The system font covers it.
- The mocks so far are dark only, so the light value of each color role is not drawn.
