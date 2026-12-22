---
name: icon-design
description: Draw or change Argosy's controller and device icons (ic_pad_*) with a render-and-compare loop. Load BEFORE adding a controller kind, editing a pad silhouette, or showing a controller as disconnected.
---

# Icon design

Agents draw icons blind unless they look at the result. Every change in this skill goes
through the preview sheet: draw, render, read the PNG, fix, render again. An icon nobody
looked at on the sheet is not done.

## The kit

- Sources: `design-system-docs/icons/pads/<name>.svg`. These are the truth.
- Drawables: `app/src/main/res/drawable/ic_pad_<name>.xml`, generated. Never edit them by hand.
- Tool: `node scripts/icons/pad-icons.mjs`
  - `build [name...]` writes the drawables from the sources.
  - `check` fails when a drawable differs from its source or has none. Run it before committing.
  - `render [--ref name=photo.jpg] [--out sheet.png] [name...]` draws the preview sheet. Each row
    is one icon at 104, 48 and 24 dp on the dark surface, 104 and 24 on the light surface, then
    the disconnected slash on both. `--ref` puts a reference photo at the end of that row.
  - `import <drawable.xml...>` turns an existing drawable into a source, once.
  - `render --src <dir>` previews drafts from a working folder instead of the committed sources.
- Composer: `node scripts/icons/compose.mjs <spec.mjs> --out <dir>` turns a spec into a source
  SVG. A spec default-exports `{ name, body, holes, blend? }` built from
  `scripts/icons/pad-shapes.mjs`:
  - `shape.*` (circle, ellipse, rrect, capsule, poly, path) are body parts in canvas units. They
    are filled, merged and blended at one shared radius (`blend`). A traced outline goes in as
    one `shape.path`, and the blend smooths it.
  - `hole.*` (circle, cross, pill, octagon, hook) are exact cut-outs. A hole inside a hole is a
    filled island, which is how a stick nub sits in its octagon gate.
  - `parts.*` are the shared sizes (d-pad, face cluster, stick, small button). Use them unless a
    signature layout overrides them.
  - Needs ImageMagick and potrace (`brew install imagemagick potrace`).
- Keep specs and drafts in the session scratchpad; copy a finished SVG into the sources with the
  file-edit tool, then `build`.
- Write sheets to the session scratchpad with `--out`, then Read the PNG.
- The slash is never drawn into an icon. `PadArt` (`ui/common/PadArt.kt`) draws it in code over
  any icon, and the sheet draws the same geometry from `components.padIcon` in `tokens.json`.
  Change the look of the slash there, never per icon.

## The source format

The tool refuses anything else.

- `viewBox="0 0 120 80"` for a controller. The drawable is half that in dp (60 by 40).
- `<path>` elements only: no circle, rect, line, transform, stroke or group. Write circles as two
  arcs (`M cx-r,cy a r,r 0 1,0 2r,0 a r,r 0 1,0 -2r,0 Z`).
- One silhouette path with `fill-rule="evenodd"`. Buttons, sticks, screens and gaps are holes cut
  out of it, so the icon reads on any surface in a single tint.
- Every point stays inside the viewBox. Art past the edge is clipped in the app.
- Fill colour is ignored; the app tints the icon.

## The design rule (owner, 2026-12-22)

The icons resemble each controller closely enough to recognise it, while keeping the look of the
rest of the set. They are not one-to-one traces. The owner's bounds on both sides: shapes must
not be generic blobs that all look alike, and must not be "dumbed down" until "it looks like some
child put it together".

- Finish. Outlines are smooth, with no hard seams or steps; grips and prongs taper; nothing ends
  in a blunt blob unless the real controller does.
- Shared parts. One d-pad, one face-button size, one stick size and one small-button size for
  every icon, and every body fills about the same area of the canvas whatever the real
  controller's size.
- Signature overrides. Where a controller is recognised by an odd layout, its layout wins over
  the shared sizes. The GameCube keeps a fat A, a small B, X and Y as hooks curving round A, and
  a C-stick drawn as an octagon outline with a small nub in its centre. The N64 stick sits in an
  octagon gate too.
- Small system buttons (+, -, Home, PS, Start, the Xbox guide) are plain small circles; their
  place is their identity. The NES and SNES select/start pills stay pills.
- The outline is traced from a straight-on reference, then cleaned up. Bodies built from
  circles and bars came out as generic blobs and were rejected; traced outlines were accepted.
  The method that produced the accepted set:
  1. Find a clean straight-on reference: a flat drawing on white is best (VerzatileDev's CC0
     packs on itch.io cover PlayStation, Xbox, NES, SNES, N64 and Joy-Con), otherwise a
     top-down photo of an all-black pad on a plain light background. Angled or multicoloured
     photos and busy backgrounds do not mask cleanly.
  2. Mask it with ImageMagick: flood-fill the background from a corner (white drawings), or
     threshold by brightness (dark pads), then fill the interior. Watch for shadows joining
     the mask; mask the bottom at a lower threshold if they do.
  3. Trace the mask with potrace, scale it into the 96 by 64 box centred on the canvas so the
     set keeps one visual weight, and blur and re-threshold at the blend radius to smooth it.
  4. Cut the shared button holes at the positions the reference puts them, read off the
     reference laid on the 120 by 80 grid.

### What each outline must read as

Check a traced outline against these; they name what makes each one recognisable.

- PlayStation: two circles (d-pad side and button side), a bar joining them across the top, and
  two wings hanging down from below the circles.
- Xbox: one continuous curvy body with short grips flowing out of it, no separate parts.
- Switch Pro: the Xbox swoosh, wider and flatter.
- GameCube: two bulbs, the button side larger, pinched together in the middle, with handles
  hanging down.
- N64: a wide rounded bar on top with three prongs hanging from it.
- SNES: two circles joined by a narrower bar.
- NES: a rectangle with small corner radii.
- Joy-Con: two tall rounded rectangles side by side with a gap.

## Drawing rules

- Silhouette first. Fill a solid outline, render it at 24 dp, and ask whether it already reads as
  that controller. If the outline alone does not say "GameCube" or "N64", no amount of buttons
  will. Fix the outline before cutting any holes.
- Proportions come from the reference photo, not memory. Put the photo beside the icon with
  `--ref` and compare width to height, grip angle and length, and where the sticks and d-pad sit.
- Cut only the features that tell this controller apart. Leave out logos, screws, small labels
  and anything under about 3 units wide; at 24 dp they turn to noise.
- Hide the triggers, keep the shoulders (owner, 2026-12-22). Shoulder buttons that are part of
  the outline stay. Triggers that stick up like ears are cut off with one flat horizontal cut
  just above the shoulder buttons, then the new corners are rounded with a blend of about 2.5
  units, never left as a hard step. The same flat-cut-and-round fix applies to any top
  protrusion, such as the SNES shoulder nubs.
- Holes at least 3 units across, and bridges between holes at least 2.5 units, so nothing closes
  up at 24 dp. Check the 24 dp column for every change.
- Fill the canvas the way the other icons do: the art spans most of the width and sits centred.
  Compare against the existing rows on the same sheet.
- No brand logos, wordmarks or PlayStation shape symbols. The outline and the layout of sticks
  and buttons identify the controller; a logo is a trademark and is unreadable at 24 dp anyway.

## What tells the controllers apart

Confirm each against a photo before drawing.

- PlayStation: one icon for the whole family, PS1 DualShock through PS5 (owner, 2026-12-22:
  "maybe even PSn as a family can use 1"). Draw what they share: both sticks low and side by
  side between the d-pad and the face buttons, and long grips that angle down. Leave out the
  PS4/PS5 touchpad so the icon fits the PS1 to PS3 pads too. Always cut the PS button as a
  small plain circle centred between the sticks (owner, 2026-12-22); a circle, never the PS
  logo.
- Xbox One / Series: the left stick sits high where the d-pad would be, and the d-pad sits low
  and inside. Rounded body, shorter grips.
- Switch Pro: Xbox-style stick layout on a wider, flatter body with chunky grips.
- Joy-Con pair: two separate tall rounded halves with a gap between them.
- NES: a flat rectangle with square corners, a d-pad, two round buttons and two small pills.
- SNES: the dog-bone, two round ends joined by a narrower middle, a d-pad and a diamond of four.
- N64: three prongs, left, centre and right, with the stick on the centre prong.
- GameCube: an asymmetric body with a big A button, a kidney-shaped B, X and Y curving round A,
  and the C-stick low on the right.
- Built-in controls get generic art, not one icon per device (owner, 2026-12-22). Every
  single-screen handheld (the RP series, the Odin series, Pocket Fit and the rest) shares the
  one `handheld` design. Portrait handhelds (Pocket Classic, Pocket DMG, RG Rotate, TrimUI
  Brick) share `handheld_portrait`. The screen cannot tell them apart, so `DeviceKind.classify`
  picks it from the device's manufacturer and model name.
- Dual-screen handhelds share one `dual_screen` design, drawn after the AYN Thor: its sticks
  sit above the d-pad and face buttons. The Retroid Pocket Duo has them below, and it uses the
  same Thor-style icon anyway. Today's `dual_screen` art is stick-bottom and needs redrawing.

## Reference photos

Keep reference photos in `design-system-docs/icons/references/`, which git ignores. They are
other people's photos and never get committed. A plain product photo taken straight on, from the
front or top, works best.

## Wiring a new controller kind

1. Draw `<name>.svg`, iterate on the sheet, then `build` and `check`.
2. Add the kind to `ControllerKind` in `ui/common/ControllerArt.kt`.
3. Make detection pick it. Check `kindBySdlType` first; the bundled SDL table
   (`assets/controllers/sdl_controller_list.h`) already tells apart `PS3Controller`,
   `PS4Controller`, `PS5Controller`, `XBox360Controller`, `XBoxOneController`,
   `SwitchProController` and the Joy-Con types, so a new kind there is one map entry. Then
   `nintendoProducts` for Nintendo product ids, then `kindByName` for name patterns.
   `ControllerArtTest` covers the matching rules.
4. Show controller art through `PadArt`, so the disconnected state stays available everywhere.

## Done means

- `check` passes and the drawables were written by `build`.
- The sheet was read with the reference photo beside the icon, and each row reads as its
  controller at 24 dp on both surfaces and with the slash.
- A device screenshot of a screen that shows the icon (the seat screen is the quickest).
