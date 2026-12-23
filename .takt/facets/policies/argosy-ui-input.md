# Argosy UI and input policy

Select for changes to composables, screens, modals, input handlers or footer hints.
Source: `docs/rules/screens.md`. All rules are blocking.

## Input routing

- A new modal, dialog or overlay captures input through exactly one mechanism:
  `ModalInputEffect`/`pushModal` pushed on open, host guards in every navigation method returning
  `InputResult.HANDLED`, or a stored handler the host delegates to. Rendering `Modal` or
  `Overlay` alone captures nothing. Missing capture is REJECT.
- Handlers check modals first, deepest first, for every direction and Back.
- A stacked second modal is another `Modal`; `Overlay` detects the modal beneath it and paints
  opaque with the lighter dim.
- Opening a modal resets its focus to 0 (a picker may preselect the current value) and keeps the
  underlying list's focus.
- An `InputHandler` subscribes on `DisposableEffect`/resume and unsubscribes on dispose.
- Index wrap uses `.mod(size)`, never `%`.
- An intercept-tier handler declines (`UNHANDLED`) every button it does not own.
- A new Material3 `Switch`, `Checkbox`, `RadioButton` or `Slider` sets
  `Modifier.focusProperties { canFocus = false }`.

## Face buttons and adjustment

- A confirms and B goes back. On a game, X is favorite and Y is details unless the player changed them.
  Elsewhere X is the screen's main extra action and Y a second one.
- A value row uses edit mode through `ValueEditState` and `LocalValueEdit`: A starts editing, Left and
  Right change the value only then, and A, B, Up and Down stop editing. A flips a toggle and opens a
  list. A never changes a value by itself. The quick panel changes values directly, and so does a popup
  that only sets one value, such as the rating picker.
- A stepper, counter or track slider clamps at its bounds and fires `HapticPattern.BOUNDARY_HIT`;
  it does not wrap or silently ignore the press.

## Button hints

- Hints show only what is not obvious, such as X, Y, Select or a stick click. `isNeverHinted` drops
  shoulders and triggers always, and A, B and the d-pad unless the screen gives them another meaning.
  Drawing one of those another way is REJECT.
- Hints go through `FooterHints`, which draws them in the corner capsules, with `onHintClick` wired so
  they can be tapped. A new full-width footer bar is REJECT.
- A modal passes its hints to `Modal` as `footerHints`.

## Focus visuals and sound

- Focus never moves or scales an element. Use `FocusIndicators` (fill, halo, ring, gapped border). Only
  cover tiles lift.
- Sound feedback uses the `InputDispatcher` defaults or an explicit `InputResult` sound override;
  new input with no feedback is REJECT.

## Lists and states

- A scrolling collection of repeated items uses `LazyColumn`, `LazyRow` or `LazyVerticalGrid`,
  never `Column`/`Row` with `verticalScroll`.
- Every `items(`, `itemsIndexed(` and grid call passes a stable `key =`.
- Lists use center focus (`animateScrollToItemCentered`).
- Every new screen or async data view has empty, error and loading states.
- Every new tappable element, including app bar actions, is also reachable by d-pad.

## Lifecycle

- New UI state that must survive rotation or process death lives in the ViewModel or saved state,
  not `remember`.
- A long-running operation started from UI handles the app going to the background.
- A new feature defines its first-run state: no library, no server configured, no data.
