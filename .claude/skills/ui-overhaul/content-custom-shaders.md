# Custom Shaders

Covers the custom shader manager: the chain of shaders as a tab row, the preview, the
values, the catalogue behind Add Shader, the Options menu on a tab and the 4:3 drawer.

## Shipped facts

- Carried (`libretro/shader/ShaderRegistry.kt:49`): The catalogue is 52 shaders in six
  categories (CRT, Handheld, Scaling, Scanlines, Sharpening, Anti-aliasing), plus the
  user's own files under Other. A shader carries no art. The chain is global or per
  platform, chosen before the screen opens. There is no per-game chain and no preset.

## Layout

- DECIDED: The custom shader manager is a full-screen view. The owner's words: "an
  extensive UI with a preview image. It needs full screen display".
- DECIDED: Custom Shaders keeps the shipped arrangement. The chain is a tab row across
  the whole top of the screen, one tab per shader, numbered, with "Add Shader" as the
  last tab. The preview sits under it on the left and the selected shader's values on the
  right.
- DECIDED: The chain stays visible while a shader's values are tuned. The owner's words:
  "still easy to reference at a glance while tweaking options".
- DECIDED: There is no button row in the values. The owner's words: "I still don't want
  to button row in the feature list".
- Rejected: the chain as a strip under the preview, the chain as a stack of cards on the
  right that the values replace, and slim reference lines above the values.

## Focus and movement

- DECIDED: The shader chain does not wrap. The owner's words: "this should be a no-wrap
  view", a "bounded tab-list". Focus stops at the first shader and at the Add Shader tab.
- DECIDED: The tabs and the values are two levels. While focus is on the tabs, the values
  are faded. The owner's words: "Maybe the option list fades 20% when the shader list is
  active?". The confirm button moves into the values and the back button moves out.
- DECIDED: Up and Down also cross between the tabs and the values, under the
  focusable-strip rule in section 7. Confirm and back are the quicker jumps. Back from
  any value returns to the tabs. Up does so only from the first value.
- DECIDED: Every action on this screen works with a d-pad, confirm and back alone. The
  owner's words: "We need to be able to move them around with TV remote".

## Adding, moving and removing

- DECIDED: Add Shader opens on the confirm button, like any other tab. The catalogue
  takes the values column, and the preview shows the focused catalogue shader on top of
  the chain. There is no modal.
- DECIDED: Move Left, Move Right and Remove are in the Options menu of the focused tab,
  opened with Select or by holding confirm, under the rule in section 7. Remove is red,
  icon and all. A move that cannot happen is dimmed.
- DECIDED: Remove acts on one press, with no confirmation. The owner's words: "remove in
  1 press".
- DECIDED: The triggers shift the selected shader left and right in the chain, as a
  shortcut for Move in the Options menu. This is an exception to the trigger rule in
  section 7, like the doodle editor's. No trigger guide is drawn.

## Resetting a value

- DECIDED: In Custom Shaders the top face button resets the focused value, under the
  reset rule in section 7. The confirm button no longer resets it, and there is no Reset
  to Defaults row.

## 4:3

- DECIDED: At 4:3 the values are a drawer over the right edge of the preview, and the
  preview takes the full height under the tabs. The owner's words: "I'd do the drawer, it
  matches our laws without totally blocking the view it applies to". Drawn at 340 of 960
  units, 35 percent, inside the 40 percent drawer share in section 10.
- Rejected at 4:3: values beside a smaller preview, and three values under the preview.
- DECIDED: The 4:3 drawer closes while focus is on the tabs. Confirm or Down opens it and
  back closes it. The fade rule applies at 16:9, where nothing covers the preview.
- DECIDED: The preview does not move or resize when the drawer opens. The owner's words:
  "we can leave the preview scaled to fit the whole time". It stays centred and fitted to
  the space under the tabs, and the open drawer covers about a third of it.
- DECIDED (owner on Nova, 2026-12-11: "it matches but I hate it because it fundamentally
  changes how drawers look in this case"): the 4:3 values and catalogue open in the
  standard end-edge drawer, full height with the inner-edge shadow, not a panel inset in
  the preview box. It does not dim, so the preview stays readable. Supersedes the inset
  panel drawn in `ShaderTabsNarrow`.

## Catalogue

- DECIDED (owner, 2026-12-11: "I wanted the shader list to have levels... so you'd pick a
  category, then a shader to apply"): the top level lists categories only. The built-in
  shaders are grouped under a Built-in header (CRT, Handheld, Scaling and the rest), then
  the library and the user sources. A opens a category, B returns to the categories.
- DECIDED (owner, 2026-12-11: "the shader list should support our hard-stop menu loop
  rules"): the catalogue and the values follow the menu wrap setting. Up from the first
  value still returns to the tab strip, and the tab strip still stops at its ends.

## Preview and failures

- DECIDED (owner, 2026-12-11: "show an infinite loader while the shader compiles. only if
  it fails should we show that no preview message... and it should probably state the
  shader had an error"): a spinner shows while a shader downloads or compiles, after a
  short delay so value tweaks do not flash it. A chain with nothing that compiles says so
  in the error colour. "No preview" means there is no frame to shade.
- DECIDED (owner, 2026-12-11: "if a specific shader fails, I don't want it to break the
  entire shader chain, just drop out"): a shader with a pass that does not compile drops
  out and the rest of the chain runs, in the game and in both previews.
- DECIDED (2026-12-14): the in-game preview feeds the chain the game's frame at its own
  resolution, so a shader that dims at high resolution looks the same in the preview as in
  the game. The Settings preview uses a stored picture and scales it to 224 lines.
- Owed: the dropped shader's tab is not marked, and the tab strip has no Options hint
  for Move and Remove.
