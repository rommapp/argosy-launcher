# Settled conflicts

When the rules were sorted into files, some pairs disagreed, mostly an older line that a
later ruling had not cleaned up. Each was settled by taking the later ruling, and the
files now state one rule. This file records which way each went, so a wrong call can be
found and reversed. The owner has not reviewed these choices one by one.

If you find a new pair that disagrees, take the later ruling, fix the stale line, and
add a line here. Ask the owner only when neither line is later or the two were ruled in
the same breath.

## Input

- Hold A on a game runs the unchosen action on a gamepad. Options is Select on a
  gamepad, hold OK on a remote and a long press on touch. An earlier line the same day
  kept hold A for Options, before the hold was split by input.
- A hint cluster holds at most three hints. There are two clusters, bottom left and
  bottom right.
- The top face button's job is listed by screen in `input.md`. Details on Y is gone for
  games, in the L3 menu and in Collections too.
- The enum width rule is DECIDED. Its figures are PROPOSED until checked on a device.
- The 3.6 What's New reaches every player once, new installs included, after setup. The
  2026-12-12 line on the Controls page put a button in a popup for upgraders; the
  2026-12-15 ruling on the input tour is later, and the Controls button now sits on its last
  card.
- The input tour is an intro and five cards, Quick Panel last. The earlier 2026-12-15 line made
  it six cards with Button Icons last; the card-by-card walkthrough later that day removed
  Button Icons, moved its picker to Face Buttons and its footer to Quick Panel. The intro's
  title Controls, its place in the page count, the Button Icons subtitle and the faint Quick
  Navigation lines went with it.
- The intro is titled "Unified Controls" and carries two paragraphs and the lit pad. The earlier
  same-day lines titled it New Controls and gave it an index of the five cards; the later rework
  ruling replaced both, and the cropped pad views on the split cards went with it.
- Value rows have an edit mode (owner, 2026-12-22, `input.md`). A enters it on a slider,
  stepper, sliding pill, hue bar or switched slider; Left and Right change the value only
  inside it; B, A, Up and Down leave it. It replaces the Carried lines "A never adjusts"
  and "Left and right adjust sliders, steppers and enums", the PROPOSED pill line "left and
  right move the pill", "Left from a switch returns to the rail" (now any row outside edit
  mode), and the Settings Draft's direct Left/Right value input.
- Only L1 and R1 page the quick panel (owner, 2026-12-22). The two DECIDED lines that sent
  Right from the rows into the page rail (always from a row with no horizontal control, and
  from a control at its last value) are gone.

## Foundations

- The focus fill is the primary colour at low opacity, by the menu and button style
  settled on the 9th and 10th. The neutral fill ruled on the 7th is gone.
- Selected without focus takes no accent, by the later ruling in `motion.md`. The
  PROPOSED line in `foundations.md` that shows selection with the accent is older.
- Secondary text is 85 percent and Faint is 70, by the strengths table. The shipped 0.7
  and 0.8 tokens are replaced.

## Overlays

- A drawer takes up to 40 percent of the width. "35 to 40" is gone.
- The overlay dim is 0.5 with a slight blur. 0.55 is gone.
- The focused fill is about 24 percent inside a glass panel and about 34 percent on art.
  15 percent was the first drawn value.
- A modal panel has a hairline outline and a drop shadow, by the ruling of 2026-12-11 in
  `containers-settings.md`. The line it overrides was in code, not in a skill file: the
  `OverlayPanel` contract read "dark glass of [shape] with no outline".
- "Glass means transparency and blur together" in `motion.md` stands for the lowest
  overlay. An overlay stacked over another is opaque, which is PROPOSED in
  `containers-settings.md` and has not been ruled on against the glass line.

## Home

- A custom grid row is never taller than it is wide.
- Piles fan out on a wide row and are capped at about two covers wide. The owner
  accepted the drawn samples, so the fanned piles are DECIDED.
- The Games grid is the automatic grid, rebuilt on the games view. The file
  `HomeAutoGrid.kt` is retired and the layout stays. Its set is ordered by "Local and
  recent", not by rating.
- The carousel has no button row, so the line about its button labels is gone.

## Notices and downloads

- The band binds to the left or right edge. RetroAchievements notices sit at top centre
  and do not use the band.
- The taller download row and its strip are dropped for every input. Touch taps the
  buttons on the same row (PROPOSED).
- A stalled download's main button is "Pause" (PROPOSED). The source named none.

## Media, Social and Music

- A movie's action row is Options, Favorite, Download and Play. A show's row has three.
- On a media list the top face button opens Details. On a detail page it is Favorite.
- A doodle is cleared inside the doodle editor, not with X on Create Post.
- The Music header is reached with Up from the tab row.

## Left as written

- Cover focus. "Focus indicators are left open" on Music, Media, Apps and Search covers
  everything except a cover, which takes the Box Art frame, glow and lift.
- The 720-unit reference canvas is PROPOSED while the DECIDED radius and type scales are
  measured on it. Treat the canvas as settled unless a device check moves it.
- The custom grid's edit-mode layout is PROPOSED in its drawn details. Its direction was
  approved on 2026-12-02.
