# Containers, options and settings

Which container an overlay uses at each screen size, and how settings rows and the Box Art
screen are built.

Section numbers below are mapped to files in `SKILL.md`.

## Containers

### Tiers and the threshold

- DECIDED: Moving between modals, drawers and full-screen overlays by screen size is part
  of the design.
- DECIDED: Overlay content has tiers based on its content, and the tier sets the container.
  A list goes in a modal. Rich content goes in a drawer. A drawer that would need more than
  40 percent of the screen's width is a takeover screen instead.

| Tier | Content | Container | Examples |
|---|---|---|---|
| List | A list of choices or actions | Modal | A game's options menu, an enum's full list, a sort picker |
| Rich | Mixed controls, media or several parts | Drawer, up to 40 percent of the width | Save management, the artwork picker |
| Takeover | Rich content that needs more than that share | Full screen | Anything with the keyboard open |

- DECIDED: The threshold is 40 percent of the width. An overlay that needs that share or
  less is a drawer, and one that needs more is a takeover. 40 percent of the canvas is 512
  units, which leaves about 480 for a row with a 240 unit pill and its label. 35 percent
  leaves about 416, which does not fit that row.
- PROPOSED: The share rule is what adapts overlays by device. The same content is a drawer
  on a wide screen and a takeover on 4:3 or a phone, with no per-device case.
- PROPOSED: A confirm is a modal. Text entry with the on-screen keyboard is a takeover.

### System overlays

- DECIDED: The quick panel is an exception to the takeover rule. It is not isolated to the
  Argosy UI. It opens over games and other apps, and it must not fully replace the app it
  covers. It stays a drawer at every screen size, whatever share it needs.
- DECIDED: The Resume view is the one system overlay that may take the whole screen. It
  shows the actual current app behind it.

### Detail beside a list

- DECIDED: On larger displays the focused row's detail sits in a pane to the right of the
  list. On smaller displays there is no pane. Pressing A on the row opens the same content
  the pane shows, with a secondary action that closes it. B closes it too.
- DECIDED: On a phone that content opens full screen, not as a modal.
- DECIDED: At 4:3 the content decides. A decision point, one question with a short answer,
  is a modal. Detail the player browses or scrolls is full screen. That follows the tier
  rule above, where rich content that needs more than 40 percent of the width is a
  takeover.
- PROPOSED: The pane and the modal are one component drawn in two containers, so their
  content cannot drift apart. On a larger display, A on the row moves focus into the pane.
  A means "go to this row's detail" at every size.
- PROPOSED: The pane is a layout region, not an overlay. The modal is an overlay and takes
  the overlay surface and a scrim.

### A modal against its dim

- DECIDED (2026-12-11, from a modal on a device): Every modal panel reads as lifted off
  the dim, at any depth. The owner's words: "the modal still doesn't stand out enough from
  this darkened back drop, so we'll need a drop shadow or _something_ to make it stand out
  over the background since you aren't adding a slightly darker overlay as the backing to
  the modal". Built as a soft drop shadow under the panel (`shadowBlurDp` 36,
  `shadowOffsetYDp` 12, black at `shadowDarkAlpha` 0.6 or `shadowLightAlpha` 0.2) and a
  hairline outline in the theme's high hairline role. The figures are first values and
  want a device.
- DECIDED (owner on Nova, 2026-12-11, of the glass panel with its hairline frame on a
  drawer and a modal: "I like it though... the frame is good", "why can't we just have
  this as the base", "it overlays well"): the framed glass panel is the base look of every
  modal and drawer, alone or stacked. A drawer takes the shadow on its inner edge. A
  takeover takes neither frame nor shadow.
- PROPOSED: A panel that is not an overlay's container (a recap card, the in-game
  frame chips) takes neither.
- PROPOSED: The shadow is drawn outside the panel's clip and above the recorded screen,
  so it is never part of a glass sample.

### Stacked overlays

- PROPOSED (2026-12-11, from the Fan picker opened over the quick panel at 4:3): An
  overlay that opens over another overlay is set apart from it. The owner's words:
  "there's no way to separate the modal from the drawer when they layer like this. We need
  some separation when stacking overlays like this". The rule below is a reading of that
  sentence and is not ruled on.
- PROPOSED: Every overlay has a depth among the overlays shown in its window, 1 for the
  lowest, kept from the moment it opens. Drawers and takeovers count. Depth is separate
  from modal presence, which only gates the app-wide shortcuts.
- DECIDED (owner on Nova, 2026-12-11: the opaque stacked panel was "a little _too_
  solid" and, at 84 percent, "still very strong"): a stacked modal is the same framed
  glass as any other. Its sample is the screen without the overlay under it, so the lower
  panel does not show through. It is set apart by its frame, shadow and dim. The opaque
  raised surface is only the fallback where the device cannot blur or the player chose
  the solid material.
- PROPOSED: Its dim (`dimStackedAlpha` 0.35) covers the whole window, the overlay
  beneath included, edge to edge, so the lower panel drops back. Its shadow is the
  stronger step (`shadowDarkStackedAlpha` 0.75, `shadowLightStackedAlpha` 0.3).
- PROPOSED: The lower overlay keeps its glass and its depth while the upper one opens
  and closes. The upper one takes no glass sample.
- PROPOSED: An overlay opened from inside a list row (the enum, multi-select and
  direction pickers) draws in the window's own full-window layer, not in a Popup window.
  A Popup is sized to the screen less the system bar areas even while the bars are
  hidden, which left its dim short of the top and bottom edges.

### Shared behaviour

- PROPOSED: Behavior, material and motion are identical in every container. B closes it,
  focus is the same fill, and it enters from the edge it is attached to.
- PROPOSED: On dual-screen devices a drawer or takeover can go to the second screen.

## Options and settings

### Group labels in a menu

- DECIDED (2026-12-11, from the built Options menu on a device): A group label in the
  Options menu is set apart from the rows under it, so it cannot be read as a smaller
  option. The owner's words: "The options menu section needs better separation from the
  section labels, like an indent our an hr after the label so users can see it's not just
  a smaller option". Built as a hairline running from the label to the trailing edge
  (`GroupHeader` with `ruled = true`).
- PROPOSED: Every menu or panel that draws group labels over focusable rows uses the ruled
  form, the quick panel and the Settings columns included.

### Rows

- DECIDED (owner on Nova, 2026-12-11: "steam seems to mix dark and light backings", "go
  ahead, sweep settings and lets unify it"): every card and row on a settings page takes the
  one settings backing, `rowRestFill()`, the same soft fill the rows rest on. Group headers
  are `GroupHeader`, never accent text. Modals opened from settings use the centred `Modal`
  with menu rows and a title-case title. No page draws solid Material surface cards. The
  darker `pageCardFill()` belongs to the library, collections and social pages, not settings.
- DECIDED: The menu and control language is preserved and refined, not replaced.
- DECIDED: A row keeps the label on the left and the setting on the right. Enumerated
  options may spread across the row.
- DECIDED (2026-12-11, on Odin 3): The row column fills the width beside the rail on every
  settings screen. The owner's words: "16:9 doesn't have the settings cover the full width.
  the agent just left that orphaned space empty ... we either need to center the 2 columns
  or spread the right column". Spreading was chosen so the rail stays under the title at
  the left edge. Rejected: the 550 cap that kept label and value close, which left a third
  of a 16:9 screen empty once the context pane was dropped.
- DROPPED: The context pane beside the settings rows, which would have explained the
  focused setting and previewed visual ones. Box Art is the one exception.
- PROPOSED: The quick panel is the specimen for the control set. Its known disagreements
  are that the segmented picker's selected option is dark at rest, some icon chips are
  filled with no stated meaning, and three buttons read as outlined.

### Box Art

- Carried (`sections/BoxArtSection.kt`): Box Art is the one settings screen with a
  right-hand pane. Rows take 60 percent and a live sample cover takes 40. It has about 28
  rows in five groups (Styling, Gradient Colors, System Icon, Outer Effect, Inner Effect),
  many shown only when a parent choice calls for them. The bumpers switch the shape and the
  triggers switch the preview game.
- DECIDED: Box Art keeps its sample cover and is drawn in the Settings Draft, version 5.
  At 16:9 it is three columns, the rail, the rows and the sample. At 4:3 the rail gives way
  while inside Box Art, leaving the breadcrumb, the rows and the sample, and Back restores
  it. The sample is the focused cover alone, as shipped. Rows follow the section 7 control
  rules (pills, or a list when the options run past the character budget).
- Rejected: a resting cover drawn beside the focused one in the sample.

### Cover crop

- DECIDED: When the shape is square and a cover is not close to square ("square-ish" in
  the owner's words), the crop is placed on the cover's subject, using the logic built for
  the Columns art. This applies the PROPOSED "any image can be cropped to its subject"
  entry in section 12 to covers.
- Carried: That logic is `data/cache/HeroFocusAnalyzer.kt`, which ranks detail by saliency,
  edges, skin and eyes and shifts wide art sideways to fit a column. Covers are tall, so
  the square crop needs the shift on the vertical axis, which the analyzer does not do
  today.
- DECIDED: The cover crop favours the title lettering, not the character. The owner's
  words are "For covers, we want a title text focus mode". The analyzer favours faces
  today, so this is a new mode for it. Two things are not designed and are for the build
  to scope. The first is how the title is found, since lettering detection is not in the
  analyzer. The second is what the crop does when a cover has no title on it.

## Open

- No OPEN entry remains in these two sections.
