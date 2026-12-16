# Content rules for every screen

Covers the content rules that apply on any screen: what a game view shows, grouped facts,
game buttons, button rows, copy, danger colour, destructive confirms and focus on
information rows.

Every rule starts with its status. DECIDED means the owner ruled on it. PROPOSED means it
was drafted and not yet ruled on. OPEN is a question with no answer yet. Carried restates
a rule or a fact from the shipped app that the redesign keeps. "Section N" points at that
section of the design contract.

## What a game view shows

- PROPOSED: A game view shows the title, one piece of art and up to three state facts.
  Everything else waits for a deliberate action.
- PROPOSED: Layouts are built on the data Argosy owns: playtime, save state, last device,
  date added, friends. Scraped art and text are added when they exist, so a game with
  nothing scraped still fills its layout.
- PROPOSED: Save state gets one treatment everywhere a game appears, in plain words, for
  example "Synced from Odin3, Nov 5".
- PROPOSED: Any image can be cropped to its subject, using the Columns centering logic, so
  a container never has to match the art's ratio. Missing art has one designed look.
- PROPOSED: No file-system detail on a game screen. No filenames, hashes, paths or raw
  platform slugs.

## Achievements from more than one source

- DECIDED (owner intent): Steam achievements are tracked and shown the way
  RetroAchievements are. Any achievements count, block or list is designed for more than
  one source. The feature itself is not scoped or built.

## Groups of supplemental information

- DECIDED (direction): A set of supplemental information, such as a game's tags, is shown
  as one unified group with separators between the items, for example
  `( action • adventure • shooter )`. It is not shown as separate items, one pill each.
- PROPOSED: The group is one object with one surface. It reads as a single statement about
  the game and takes at most one focus stop.
- PROPOSED: Separate pills are kept for values the player picks one at a time, such as
  filter choices. That keeps the shape rule: a pill of its own is a value you can pick.
- PROPOSED: A group that would not fit on one line shows what fits and a count of the
  rest. It does not wrap to a second line.

## Game buttons

- DECIDED: A game is the same object everywhere, so its buttons mean the same everywhere.
  That holds on Home, in a door, in the Library and in a collection. A does Play or
  Details by the player's setting (section 7). Holding A runs the other one, and Select
  is Options. The pane
  beside a games grid is read-only and stays at 4:3, and focus on a cover is the Box Art
  frame (section 8). The earlier mapping that fixed Details on Y is dropped.

## Actions in a detail

- DECIDED: Buttons are not stacked. The owner rejected a detail pane with full-width
  buttons one above the other.
- DECIDED: A button row is right-aligned with a positive bias. The rightmost button is
  the positive action, is mapped to confirm, and holds focus by default. Game details is
  the one ruled exception (see content-game-details.md).
- DECIDED: A destructive choice keeps the destructive button rightmost, but focus starts
  on the safe button, so confirm on arrival does nothing destructive.
- PROPOSED: A detail's actions sit in one row, three at most. A state that flips is a
  toggle row, not a button. Anything past three goes in the Options menu on Select.

## Copy

- DECIDED: UI text must not read as if an assistant wrote it. The owner called the mock
  copy "agentic", for lines such as "1 game needs you. 5 are synced." and "You can leave
  this screen. Syncing carries on and a notice tells you when it is done."
- PROPOSED: UI text is labels and facts. It does not narrate.
  - A status is one to three words: "Up to date", "Syncing", "1 conflict".
  - A fact is a value with its label or unit: "230 games", "Last sync, Today 9:35 AM".
  - A button is a verb and at most an object: "Sync now", "Stop", "Keep this save".
  - No second person. The screen does not address the player or describe what they can do.
  - No sentence that explains what the app is doing or did. The state is shown as a status
    and facts.
  - A full sentence is allowed in three places only: the question in a decision point, an
    empty state, and an error. One sentence each.
- PROPOSED: New copy goes through the copy-editor agent before the owner sees it.

## Danger colour

- DECIDED (applies to every screen): A danger row or button has its text and its icon in
  the danger colour, both together. The owner's words: "Usually, danger rows/buttons are
  red text and icons". A red icon beside plain text is not used.
- DECIDED (applies to every screen): Red marks what is valuable, meaning data the player
  cannot get back if sync failed. The owner's words: "we are using red specifically for
  things we deem valuable (non-recoverable if sync failed)". Anything a server or a
  rebuild can restore is not red.
- DECIDED: "Delete Game" and the Updates and DLC trash buttons in per-game storage are red
  for a second reason, time loss. The owner's words: "those are more about time loss,
  since large games files take a while to dl". Red therefore has two grounds, data that
  cannot come back and game files that take a long download to restore.
- DECIDED: Time loss applies to game files only (base, updates, DLC). Caches and albums
  stay housekeeping, since they are small or refill without the player asking.

## Confirming a destructive action

- DECIDED (applies to every screen): Confirming a destructive action is a press in most
  cases and a hold for the largely destructive ones. The owner's words: "in same cases, I
  don't expect a hold... but largely destructive tasks require it (like resetting or
  deleting entire platforms)". The proposed test for a hold is in content-storage.md.

## Information rows

- DECIDED (applies to every screen): An information row is a focus stop. The owner's
  words: "they are information lines which are important and have to be indexed to not
  get skipped when navigating". Focus never jumps over a row the player can see.

## Reaching settings and destinations

- DECIDED: A setting may be reached from more than one place. The owner's words: "it
  makes sense to expose it in multiple places. We already do that for several other
  settings".
- DECIDED: The app-wide shoulder switcher and its floating pill go away on every screen.
  The drawer is the way between destinations. The shipped app steps Home, Library,
  Collections, Social, Music, Downloads and Settings on LB and RB. That is dropped and
  not to be built.
