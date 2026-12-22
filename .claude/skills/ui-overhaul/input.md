# Input

What each button, hold and input device does in the redesigned UI, how focus travels, and
where button hints may appear.

## Core controls

- DECIDED (owner, 2026-12-22): Value rows have an edit mode, the same on every screen. "If
  it works one way in the UI, it should work that way throughout the whole UI." "A to
  enter _edit mode_, B to exit edit mode. An enum that opens a modal uses the modal as the
  state manager."
  - A on a slider, stepper, sliding pill, hue bar or switched slider enters edit mode. In
    edit mode left and right change the value live.
  - B, A, up and down leave edit mode and keep the value. Up and down also move focus to
    the previous or next row in the same press, as they do outside edit mode.
  - Outside edit mode left and right on a value row do what they do on any other row.
  - A on a list enum opens its list, and the list is its edit state. A on a toggle flips
    it. Touch is unchanged.
  - A never changes a value by itself. Edit mode is how a value row is adjusted.
  - DECIDED (owner, 2026-12-22): no ring on an edited control ("I hate the UI ring"). A
    focused pill stays in its unfocused look ("leave the enum at the unhighlighted state
    until activated"), and A turns its selected segment full accent.
  - PROPOSED: The row in edit mode keeps its place, size and focus fill. Only its control
    takes the accent: a slider's thumb turns accent, and a per-game value row fills accent.
  - DECIDED (owner, 2026-12-22): a stepper at rest shows only its number. Edit mode makes
    the number bigger and adds the minus and plus signs beside it.
  - DECIDED (owner, 2026-12-22): the quick panel (the R3 menu) is the exception. Left and
    right adjust its focused value directly, A keeps its old toggles, and only L1/R1 change
    pages.
- Superseded (2026-12-22): "A enters, commits or toggles. It never adjusts." and "Left and
  right adjust sliders, steppers and enums." See `conflicts.md`.
- DECIDED: Left and right no longer set a toggle. A flips it. This also frees left and
  right on toggle rows for navigation.
- Carried: Shape encodes role. A rounded rectangle is a command and a pill is a value or
  state.
- Carried: A confirm dialog rests both actions at the same weight and opens on the safe
  one.
- DECIDED: Button hints are cardinal position glyphs until the player picks Letters or
  Shapes in Button Icons (see "How a hint is drawn").

## Centred focus

- Carried: The focused row stays centered and the list scrolls under it.
- DECIDED: Centred focus applies to "basically every list-like view". That covers grids,
  lists, section bodies and panel lists, not only settings rows. Near either end of a list
  the view stops at the end and focus moves off centre.
- DECIDED: The carousel's cover row is the one ruled exception, with focus locked left
  (`motion.md`).
- PROPOSED: The scrolling custom grid follows the same centred-focus rule.
- Rejected: scrolling only far enough to bring focus into view.

## Enums

- DECIDED: An enum takes one of two forms. A short set of options is a sliding pill. A
  longer list is chosen in a modal. The cycling form with triangles on either side of the
  value, which `CONTROL-FOUNDATIONS.md` defines, is not used. Do not build it.
- DECIDED (owner, 2026-12-22): On the sliding pill, A enters edit mode and left and right
  then move the pill (see "Core controls"). On the modal form, A opens the list, which is
  a List tier overlay (`containers-settings.md`).
- DECIDED: Width decides whether an enum is a sliding pill or a list, not the number of
  options. Ratios such as "16:9" are short, so five of them can fit where three long words
  cannot.
- DECIDED: An option costs its character count plus 3, in character widths, and never
  less than 7. A pill's options must total 40 or less in a wide host and 30 or less in a
  narrow host (the quick panel, 4:3). Above that the enum is a list.
  - The figures come from the segmented tokens (2 gap, 2 track padding, 56 minimum
    segment), about 8 units per character at Body size and an assumed 12 units of label
    padding. The budgets stand for pill widths of about 320 and 240 units.
  - PROPOSED: These numbers still need checking against the row layouts.
  - Examples from the source. "Grid / List" costs 14. Grid Density's "Large / Medium /
    Small", the same names and order in Settings and every games view panel, costs 25. The Home count "5 / 10 / 20 / 30 / 40" costs 35, a pill in Settings. Four filter
    names such as "Nearest / Bilinear / Sharp bilinear / CRT" cost 43, a list.
- DECIDED: One setting has one form everywhere. If it would be a list in any host it
  appears in, it is a list in all of them.
- DECIDED: The longest shipped translation decides, not English. The form is fixed when
  the setting is built.

## Add action in a pill group

- DECIDED: An add action that belongs with a set of values stays part of that pill group.
  It is the last item in the group and is marked as an action by a plus icon and a faint
  dotted outline. The save manager's "New" playthrough is the first case.
- DECIDED: Left and right reach it like any other item in the group. It takes the focus
  fill, and A runs the action. The selection never slides onto it.

## On-screen keyboard

- DECIDED: Argosy provides its own on-screen keyboard, which is controller friendly. It is
  kept when Argosy is the home app.
- PROPOSED: Because the keyboard is part of the app, it follows the root scale like
  everything else.

## D-pad traversal

- DECIDED: Traversal with the d-pad alone must always be possible. Every screen and every
  control on it can be reached with the d-pad.
- DECIDED: No action is reachable only through a face button, shoulder, trigger, Select or
  Start. A TV remote has a d-pad, OK and Back, and it must reach every action. A hint in
  the corner cluster is not a control. Any action hinted there also needs a focusable
  control, or a place in a menu that the d-pad can open.
- PROPOSED: Every shortcut button follows the same rule. LT and RT, Y, Select, L3 and R3
  each speed up something the d-pad and A can also reach, for example Select for the
  Options menu and a focusable status pill for the quick panel.

## Input devices

- DECIDED: The gamepad is the designed experience. Remote and touch are guaranteed a
  path, not an equal one.
- PROPOSED (reading of the rule above): A remote or touch path may be slow, and going
  through Options or Settings counts. Nothing is drawn on a screen only to serve remote or
  touch. Gamepad buttons may carry actions directly when the same action also sits in
  Options. One build serves all three inputs.
- PROPOSED: Hover is defined as its own state for pointer input, distinct from focus.

## Holds

- DECIDED: The hold differs by input. A long press on touch opens Options. Holding OK on
  a remote opens Options. Holding A on a gamepad runs the game's unchosen action, Play or
  Details, and Options stays on its own button.
  - The app tells a pad's A (`KEYCODE_BUTTON_A`) from a remote's OK
    (`KEYCODE_DPAD_CENTER`, Enter). `GamepadInputHandler.kt` folds them into one Confirm
    today.
- DECIDED: A hold is never the primary way to do anything. An item's main action is
  always a plain press. On a grid or list of items, the actions inside Options (Details,
  Favorite, Add to collection) count as reachable. Options opens with Select on a
  gamepad, and with the hold on a remote or on touch.
- PROPOSED: Nothing destructive sits on a gamepad hold.

## Section and tab strips

- DECIDED: LB and RB are shortcuts for sections. They are never the only way to reach a
  section.
- DECIDED: Section and tab strips are focusable. The d-pad moves into the strip from the
  content (Up into a strip above it, Left or Right into a rail beside it), moves along it,
  and returns to the content. This is the path LB and RB shortcut. A TV remote has no
  shoulder buttons, so the strip is the only path there.
  - Known gaps in the shipped app: the quick panel's page rail, the L3 menu's tabs and the
    Library platform switcher change only with the shoulder buttons.
- DECIDED: Jumping between categories and platforms uses the set switcher. LB and RB
  cycle to the neighbouring set, and focusing the switcher and pressing A opens the full
  list.

## Button map

- DECIDED: Shoulders and triggers are a uniform input language with no on-screen guidance
  anywhere. LB and RB step through the sections of the current screen. LT and RT jump
  within the current list. No keycap, paging mark or "Jump" hint is drawn for them on any
  strip, rail, switcher, jump list or corner cluster. Every section and jump list stays
  reachable with the d-pad.
- DECIDED: The top face button resets the focused setting to its default on every screen
  that has values to reset. Settings already ships this in twelve places
  (`SettingsScreen.kt:2154` onward). Cheats, the library filter and the in-game frame
  screen reset on the left face button today, which changes.
- DECIDED: Select opens the Options menu for the focused item. That menu is a list in a
  modal and shows every action for the item with its glyph.
- The top face button by screen, gathered from the rulings. On a screen of settings it
  resets the focused setting (DECIDED, above). On a detail page, for a game or for
  media, it is Favorite (DECIDED, `coverage.md`). On a media list or grid it opens
  Details (DECIDED, `screens-media.md`). On a game in a list or grid it follows the player's
  Game buttons table, Details by default (DECIDED, "Game buttons" below). On the Library's platform landing it lifts a
  platform to reorder.
- PROPOSED: A fixed button map. Y is the item's one quick action, where the list above
  gives it one. Select opens the options
  menu for the focused item and lists every action with its glyph. Start opens the
  top-level menu. LB/RB step through the groups of the current screen. LT/RT jump within
  the current list. L3 and R3 open the quick menu and the quick panel.

## Game buttons

The owner's aim: "let the user change the standard inputs for games. Many like 1-button
details access", "setting expectations global and allowing them to make it their own".
Walked through, settled and built on 2026-12-12.

- DECIDED: A player-set table replaces "Confirm on a Game". A, X and Y each have a press
  and a hold; Select has a press only. B is locked (press is Back, hold is the quick
  panel). Select hold is never bindable: it is the dual-screen swap, and Select is the
  modifier for the Select+L and Select+R hotkeys. The owner's words: "Other than these
  hotkeys, I'd vote against making it a hold-bind".
- DECIDED: X and Y defer to release only on a game view whose hold slot for that button
  is bound, so every other screen keeps X and Y on press.
- DECIDED: Collection detail and the category screen move the collection's own options
  (rename, pin, delete) to a labelled header button. A hold, Select and X there now act
  on the focused game, and those screens gain Play and the shared game Options menu.
- DECIDED: The actions are Play/Download, Details, Options, Favorite, Add to Collection
  and Nothing.
- DECIDED: Defaults. A: Play/Download, hold Details. X: Favorite. Y: Details. Select:
  Options. Every hold not named is Nothing. A saved "Confirm on a Game" of Details carries
  over once as A press Details, A hold Play/Download.
- DECIDED: Guards. A press is never Nothing. Options stays on at least one slot, checked
  against what each view resolves to. A tap does what A press does.
- DECIDED: The table is global and covers Home, Library, Collections, Search and the
  quick menu's game lists. Home, Library and Collections each have an override page whose
  slots start as "Same as everywhere". Library and Collections add Filter to their slot
  choices. Start is the nav drawer everywhere (owner: "Start is the nav drawer, everywhere
  (or it should be)"), so the filter does not move there. With Y on Details by default, the
  filter is the Filter row of the game Options menu (Library has it, collection detail and
  the category screen gain it) and the header filter chips; a view override can put it
  back on Y. The category browser's filter menu stops closing on Start. Every view with a
  panel adds View settings, which opens that view's panel.
- DECIDED: Settings > Navigation > Gamepad Buttons holds the global table only. One row per
  button showing press and hold, left/right picks which, A opens the action picker. Its name
  on screen says gamepad, never game (owner, 2026-12-13: "they are _gamepad_ controls").
- DECIDED: That picker offers every action, Filter and View Settings included (owner: "all
  the same options should be there"). On a screen without the action the button does nothing
  and shows no hint. A line under each names the screens that have it. A press cannot take
  either one globally, since Search and the quick menu have neither. The Collections shelves have
  no filter: a button set to Filter does nothing on a cover there and shows no hint, and the
  picker says Filter runs inside a collection.
- DECIDED: A view's overrides are edited from that view. The games view panel gets a
  Buttons row in the Library, in collection detail and the category screens, and on Home's
  Games layout (from Home Settings). The Collections shelves screen gets the same "View"
  header button, opening the panel with only the Buttons row; shelves and every
  collection share one set of overrides. On the custom grid a Buttons card sits at the
  All pages level of edit mode. Home has one set of overrides whichever layout is on.
  This builds the view-settings entry `owed.md` lists as missing on Collections.
- DECIDED: The focused game shows X press and Y press as hints (home 2), named by action.
  A, Select and holds get no hint. A slot set to Nothing shows nothing.
- DECIDED: A bare cover has no line to put hints on, so grids, the shelves, the custom grid,
  Columns and Carousel show them in the bottom right cluster while a game has focus.
- DECIDED: Hints in one corner share one pill, on every screen. No divider. The gap between
  two hints is wider than the gap between a glyph and its label.
- BUILT: A list row carries the two hints at the end of its last line. On a row too narrow for
  both, the hints replace the meta text while the row has focus. Corner hints clear while an
  overlay is open. On the custom grid a tile's own Y shortcut keeps Y. The quick menu's lists
  show none.
- DECIDED: On Settings > Gamepad Buttons the Press and Hold columns sit at the right and their
  text aligns left, so each column starts on one line down the page.
- DECIDED: Home Settings is in the game Options menu on Columns and Carousel too, holding the
  Buttons row alone. Per-view buttons are an optional convenience, so that one way in is enough.
- DECIDED (2026-12-13): Collections and categories have one layout and density of their own,
  apart from the Library's. Each reads as the Library's until the player changes it in a
  collection. This replaces the earlier ruling that they wrote the Library's settings.
- DECIDED: Refresh Data is in the game Options menu on the Collections shelves, a collection and
  a category. Search and the quick menu leave it out, since people go there to find and launch.
- DECIDED: The Collections game menu stays shorter than the Library's. It has no Delete Download,
  Uninstall or Hide (owner: "I dont think we need those all as options, especially the
  destructive ones").
- DECIDED (2026-12-13): Stream, Active Variant and Play on Screen are in every game Options menu
  where the game can use them: Home, the Library, Collections, Search and the quick menu. This
  replaces the part of the ruling above that kept the Library's other extra rows out.
- DECIDED: Add to Collection runs in Search, from a button and from the game Options menu, and
  opens the shared picker. The quick menu leaves it out, since the picker would open on top of a
  menu that already covers the game or screen.
- DECIDED: Game details and the companion screen are out of scope. Details has its own
  on-screen controls, and the companion takes no game presses.
- DECIDED: Game details has Favorite on X, as lists do by default, and New Game or Privacy on
  Y. Both are fixed and do nothing while a modal is open.
- Carried: `gamePressAction` in `ui/input/GamePress.kt:37` is the one resolver every game
  list calls. The table replaces its setting input.

## Quick Navigation mode

- HELD: Quick Navigation stays exactly as shipped. The uniform input language above
  describes the mode off. With it on, the shipped mapping below applies. Neither mode
  draws shoulder or trigger guides, so no screen layout depends on the choice.
- Rejected: cutting the mode, moving page switching to the triggers, and making the "on"
  mapping the only one.
- Carried (`LibraryViewModel.kt:2491-2531`): In the Library the right stick, up and down,
  jumps within the list in both modes. With Quick Navigation off, the bumpers switch
  platform and the triggers also jump within the list. With it on, the bumpers step pages
  and the triggers switch platform. The move of section stepping onto the triggers was
  deliberate. Music also jumps sections on the right stick, and game details scrolls its
  content with it.
- DECIDED: With Quick Navigation on, section jumps inside Settings use the triggers, the
  same as everywhere else in that mode.
- BUILT (2026-12-12): One swap in `SettingsInputHandler.dispatch`
  (`pageMethod`). On a top-level page the rail takes the pair the mode gives it (bumpers
  off, triggers on), and the other pair jumps groups within the page. On a deeper page,
  with Quick Navigation on, a trigger press reaches the page as a bumper press and a bumper
  press as a trigger press, so every page action stays reachable in both modes and no
  section handler changed. Box Art's preview game, the storage location filter and the
  platform detail's platform switch move to the bumpers in that mode, not the right stick.
  The overhaul's rail frame (a0693c48c) had dropped the old trigger handling, which is
  what testers reported as R2/L2 no longer jumping.
- Carried: Sub-sections use the bumpers for more than jumps. They also switch context,
  which means platform in Built-in controls and Core options, shape in Box Art, and the
  shader, network group, display, launch targets and emulator files switches. About ten
  footer hints name the bumpers (`SettingsScreen.kt:2125-2350`). In a sub-section the
  bumpers never leave Settings in either mode. Only the main list steps pages.
- DECIDED (2026-12-12): The rule for the mode is one swap. With Quick Navigation on, the
  triggers do in every Settings sub-section what the bumpers do with it off. The owner
  asked for the existing standard rather than a new mapping ("Rather than change it... we
  had a standard, no?").

## Hints: the three homes

The owner confirmed the hint spec as a block. Its rules are DECIDED unless one is marked
PROPOSED.

- DECIDED (direction): A user action that has a button mapping shows the mapping on the
  action.
- DECIDED: A hint tells the player which button does something. It has exactly three
  homes, tried in this order. A hint that fits none of them does not exist, and its action
  lives in the Options menu.
  1. On the control. An action that has a visible control carries its glyph on that
     control, inside a button or at the trailing edge of a menu row. No glyph flanks a
     strip.
  2. On the focused item. An action that applies to the focused item and has no control of
     its own appears on that item, and only while it has focus. At most two. They sit in
     one fixed place on the item, the trailing end of its last line.
  3. In the screen cluster. An action that belongs to the screen or container and to no
     item sits in one small cluster. At most three. The cluster belongs to the topmost
     container and sits in a bottom corner, on the side of the hand that presses the
     button. It is hidden when empty.
- PROPOSED (detail of home 1): The glyph shows only when that button does that action from
  the current screen. It follows the player's swap settings and controller layout. An
  action that carries its glyph on screen is dropped from the footer hints.
- DECIDED: An action is shown once on a screen. If it has a control anywhere visible,
  including the detail beside a list, it gets no hint and no second control elsewhere.
- DECIDED: Consequential actions are controls, not hints. Keeping one save over another,
  deleting, or anything that cannot be undone gets a labelled button with its glyph (home
  1). It is never implied by a hint beside a list.
- DECIDED: A page-level action is a button in the page header, at its trailing end,
  carrying its own glyph. "Sync everything" on library sync, the sync-all or rescan action
  on save sync, and "View" on the games view are the cases. This is the home for a
  screen-level action, ahead of the corner slot. The button is a focus stop, reached with
  Up from the content.

## Hints on the focused item (home 2)

- DECIDED: Home 2 applies only where the focused item's actions have no control on screen,
  which is the 4:3 layouts and other lists without a pane. Where a pane holds the buttons,
  the row shows no hints.
- DECIDED: A row reserves no space for hints at rest. When focused, the title gives up
  width to them, and it steps down a size or wraps before it is cut.

## Screen clusters (home 3)

- DECIDED: The global footer goes. Small corner clusters of hints replace it, for actions
  with nothing on screen to attach to. A cluster holds at most three hints and is hidden
  when empty. The shipped footer is dropped and not to be built.
- DECIDED: A hint in the footer space sits on the side of the hand that presses it. Face
  button hints go on the right. On a row that is its trailing end.
- DECIDED: The screen has two clusters, bottom left and bottom right, each hidden when
  empty. They replace a single bottom start cluster.
- PROPOSED: The right cluster holds face buttons and Start. The left cluster holds Select
  and any d-pad hint. Side follows the physical button, so with "Swap Start/Select" on, a
  hint moves with the button the player presses. Devices that put both Start and Select
  on one side are not handled. The convention is Select left, Start right.
- PROPOSED: The notice band also uses the bottom right, so a notice stacks above that
  cluster and never covers it.
- PROPOSED (owner leaning, still conflicted): A corner hint is a floating pill, not a
  footer bar and not bare text over a fade. A bar reserves space for a slot that is nearly
  always empty. A pill costs nothing when absent, reads over lists and over art with one
  treatment, and is already the shape of a touch target.
- PROPOSED: A screen that seems to need a footer wants three or more hints, and that means
  some of its actions should be controls on the screen.
- DECIDED: The fade at the bottom of a scrolling list stays. It marks the scroll edge and
  is not a backing for hints.
- The corner slot is empty on every screen drawn so far. It remains as a rule for a
  future screen-level action with no control.

## What never gets a hint

- DECIDED: A on the focused item's plain meaning (open, choose, toggle), B for back, and
  d-pad movement.
- DECIDED: Left and right on a control that shows its own axis, such as a sliding pill or
  a slider.
- DECIDED: Anything in a pane that follows focus. A pane explains and previews. It carries
  hints only for controls of its own, and only if focus can move into it.
- DECIDED: Options gets no hint. It has a standard on every screen, Select on a gamepad
  and the hold on a remote or on touch, so it is part of the input language like B for
  back.
- DECIDED: Details gets no hint either. A game's buttons mean the same everywhere. A runs
  Play or Details by the player's setting, holding A runs the other one, and Select opens
  Options. All three are input language. Details stays reachable by d-pad as the first
  entry in Options.
- DECIDED: Shoulders and triggers get no hint, keycap or glyph (see "Button map").

## How a hint is drawn

- DECIDED: Glyph, then a verb phrase of one or two words in title case, such as "Pin".
- DECIDED: Face buttons use the position glyph, four dots with one filled, by default. The
  d-pad uses a cross with the relevant arms filled. Shoulders and triggers get no glyph.
- DECIDED: The player can change the face button icons to the pad's letters or to the cross,
  circle, square and triangle. The choice is saved per controller beside Controller Layout.
  Letters follow that layout, never the swaps. The owner's words: "that's the point of the
  layout setting.. so we know what buttons are where. Swapping just moves the actions."
- DECIDED: Start and Select use the icons Android controllers print on those buttons.
  Start is three stacked lines. Select is two overlapping rectangles. They replace the
  worded keycap. The shipped app already draws Start this way (`ic_input_menu`) and draws
  Select as a two-item list (`ic_input_options`), which changes.
- DECIDED: Both icons follow "Swap Start/Select". When the swap is on, an action on the
  logical Select shows the icon of the button the player presses for it. The glyph layer
  already carries the swap (`LocalButtonGlyphs`, `ButtonGlyphs.kt`). Every hint site
  must read from it, and that needs checking on a device with the swap on.
- DECIDED: Text is the supporting level of the text ladder, at the same size as supporting
  text on that screen. It is never smaller than other text there.
- DECIDED: A hint shows only while its mapping is live, and it follows the player's swap
  settings.
- DECIDED: On a touch screen a hint is also a touch target for its action.

## The Controls page

- DECIDED (2026-12-12): Screens stay free of hints, and one Controls page teaches the buttons.
  It is in Settings beside Gamepad Buttons, in setup after the button check, and behind the
  Controls button on the last card of the input tour.
- DECIDED (2026-12-15): The 3.6 What's New is an input tour of an intro card and five cards
  (Face Buttons, Shoulders, Triggers, Quick Menu, Quick Panel), built from the approved draft
  (https://claude.ai/artifact/WWXJsy4mLCHUxm6TwzdAQF) with the app's controller art
  (`FullControllerDiagram`). The owner on the draft: "Muuuuch better". The Button Icons card is
  gone: its picker moved to Face Buttons and its footer to Quick Panel. Code: `ui/inputtour/`.
- DECIDED (2026-12-15): Who sees the tour. The owner: "Let's make this display for all users on
  first run of 3.6 or newer since it replaces a lot of functionality. It should NOT come before
  the setup wizard." Every player sees it once, upgraders and new installs alike, on the first
  Home after setup. Its own flag (`input_tour_seen`) records Done; a tour closed any other way
  shows again. It replaces a release's bullet popup, and never shows beside one.
- DECIDED (2026-12-15): An intro card comes before the five. The owner: "I think we need an
  introduction screen talking about what the modal will introduce". The eyebrow reads "New in
  3.6" on every install, because the cards cover the 3.6 control changes. Its footer is Next
  only.
- DECIDED (2026-12-15): The intro says the controls are unified, then gives the details. The
  owner: "tell them we've unified controls in 3.6 so each button follows a standardized action
  model across the app... then get into the details". Its title is "Unified Controls". The left
  column holds the eyebrow, the title and two paragraphs in body type at the card-label size:
  one action model, A selects and B goes back, the shoulders step through sections and the
  triggers jump through lists; then game buttons set once for everywhere or per Home, Library
  and Collections. With Quick Navigation on, the shoulders change page and the triggers step
  through sections, on its own string. A and B are glyphs inside the text, never letters. The
  right column is the whole pad with the face cluster, LB/RB, LT/RT, L3 and R3 lit, and no tags.
  A lit button, pressed or tapped, opens its card; A still runs Next and B stays. The old index
  of cards is gone.
- DECIDED (2026-12-15): No card crops the pad. Every card draws the whole pad sized to its
  column with the taught buttons lit; Shoulders, Triggers, Quick Menu and Quick Panel keep the
  50/50 split with the pad above the key labels.
- DECIDED (2026-12-15): The demos play on the player's own library, taken from Home when the
  tour opens: Home's row names and covers on the section strip, an alphabetical list of real
  titles with a letter rail built from them, real titles, covers and play time in the quick menu,
  and three real covers at 3:4 behind the quick panel. A thin library shows what exists and never
  draws an empty placeholder.
- DECIDED (2026-12-15): The intro has no page counter. The counter starts at Face Buttons and
  runs 1/5 to 5/5. PROPOSED: the page dots still include the intro, and its dot is read aloud by
  the intro's title.
- DECIDED (2026-12-15): Card copy is labels and facts. The owner: "we need to not use that
  stupid agentic manner of speaking in each frame." No card has a sentence under its title or a
  prompt line in its footer. Face Buttons shows the path Settings > Navigation > Gamepad Buttons,
  built from those three titles with " > "; the rest show nothing there.
- DECIDED (2026-12-15): Face Buttons stacks two pills on the left under the title: Button Icons
  (Positions, Letters, Shapes), which writes the per-controller setting, and a view pill
  (Everywhere, Home, Library, Collections). The view pill switches which game button table the
  callouts read, Everywhere being the global table, and writes nothing. Every callout sits on the
  right of the pad. Up and Down move between the icon pill, the view pill and the footer; Left
  and Right change the focused pill. Taught buttons still pulse.
- DECIDED (2026-12-15): Every input reference on a card is a glyph from the glyph layer, never a
  letter in text.
- DECIDED (2026-12-15): Shoulders and Triggers follow the player's Quick Navigation setting, as
  `movingJobs` in `ui/controls/ControlsGuide.kt` does. Off: LB Previous Section and RB Next
  Section over the section strip; LT Jump Back and RT Jump Ahead over the letter list. On: LB
  Previous Page and RB Next Page over the list, stepping a page of rows; LT Previous Section and
  RT Next Section over the strip, and a third row, the right stick, Jump Back / Jump Ahead. The
  faint "Quick Navigation on:" lines are gone.
- DECIDED (2026-12-15): Quick Menu teaches L3 Open, with a Select + LB line only while that combo
  is bound, then LB and RB Change Tab.
- DECIDED (2026-12-15): Quick Panel teaches two rows. R3 Open, then the Select + RB line while
  that combo is bound, then Hold B: the ways in inside Argosy. Then Hold, the system Back glyph,
  In Other Emulators. That glyph is Android's back arrow in a key outline (`SYSTEM_BACK`,
  `ic_input_system_back`), the system Back key and not the pad's B, and no swap moves it.
- DECIDED (2026-12-15): Under those rows Quick Panel has a real toggle row, Quick Panel in Other
  Emulators, showing the player's setting. A or a tap flips it. While it is on and Argosy's
  accessibility service is off, its second line is the same warning Settings shows, and A opens
  the accessibility system screen. Up and Down move between it and the footer.
- DECIDED (2026-12-15): The Quick Panel preview shows the panel's Haptics slider where Swap A/B
  was. Its footer is Back, Controls and Done.
- PROPOSED: B on the intro card does nothing; B on Face Buttons returns to the intro. Done is
  the only way out.
- PROPOSED: Card titles, and the Change Tab wording.
- DECIDED: It reads the player's own Gamepad Buttons, swaps, layout and Quick Navigation
  (`controllerGuide` in `ui/controls/ControlsGuide.kt`). A change to what a button does
  changes that function too. A button that does nothing is left out.
- DECIDED (2026-12-12): The page must not read as a wall of button descriptions. The owner's
  words on the first version, two lists of buttons with their jobs: "Lay them out better".
- PROPOSED: It lists jobs, not buttons. Each job appears once with every button that does it
  on the right, in three groups (Moving around, On a game, Menus) around a small controller
  drawing. The whole page fits on a 4:3 screen without scrolling.
- DECIDED: A TV with no gamepad connected lists the remote's keys instead.
- PROPOSED: The page has a Home, Library and Collections choice, because Gamepad Buttons can
  differ per screen. In setup it shows the shared buttons only.

## Press timing

- DECIDED (2026-12-12): Separate navigation taps count from 40 ms apart, and presses made during
  a slow frame still count. A held direction repeats no faster than every 140 ms, and action
  buttons keep 140 ms between presses. `PressSpacing` holds the rule.
- DECIDED (2026-12-13): Settings pauses input only when a sub-page opens or closes. Moving
  between sections never pauses it.

## Open

The source marks no entry in this topic OPEN. These points are unruled.

- Splitting gamepad-only builds from touch and TV builds. The owner raised it and did not
  rule. Until then one build serves all three inputs.
- Floating pill or footer for corner hints. The owner leans to the pill and doubts it,
  because some places that use hints may look more correct with a footer.
- Devices that put both Start and Select on one side have no hint-side rule.
