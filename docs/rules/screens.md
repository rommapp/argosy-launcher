# Screens

Argosy is used on small handhelds, two-screen handhelds and TVs. Most people use a gamepad, and a TV
has no touch at all.

## Input

1. Everything works by touch and by gamepad. Touch uses `clickableNoFocus`. Gamepad uses an
   `InputHandler` that moves a focus index the view model owns. A window that reads gamepad events
   itself passes each one through `PadInput.translate` first.
2. Compose focus never decides what's selected. `FocusRequester` is only for typing text.
   `focusable()` belongs only at the root of each display, and every display needs one, or Android
   reports the app as not responding.
3. Design for the gamepad first. Everything can also be reached by touch, and with the d-pad, OK and
   Back of a TV remote, even if that takes a few more steps. Shoulder buttons, triggers, Select and
   holds are shortcuts.
4. Wrap an index with `.mod(size)`, not `%`.
5. A popup has to take input itself, with `ModalInputEffect`, `pushModal` or
   `ArgosyConfirmModalHost`. `Modal` and `Overlay` only draw. Without this, the gamepad moves the
   screen behind the popup. If the screen handles the popup's input itself, it returns
   `InputResult.HANDLED` for every button, or a press can open the menu on top of it.
6. A flips a switch, opens a list, or starts editing a slider, stepper or pill. Left and Right change
   the value only while editing. A, B, Up and Down stop editing and keep the value. Values change
   directly only in the quick panel, and in a popup that sets just one value.
7. Players can swap buttons, so never write a button letter in text. Draw `InputGlyph`. Say "gamepad",
   not "game buttons".

## Background

The backdrop the player picked in Theme is the default background of every screen. A screen covers it only
when it has something of its own that has to be there, such as a game's art on game details. Don't paint a
plain color over it.

The Cover Glow backdrop takes its colors from the selected game's cover. A screen where a game can be
selected reports it with `ReportCoverGlowFocus`, or the glow keeps the wrong colors.

## Popups

What's inside a popup decides which kind it is. Set the `OverlayTier`, and `Overlay` picks the container.

| Kind | Use it for | Examples | Tier |
|---|---|---|---|
| Modal | A list of choices or actions, or a yes or no question | Game options, a sort list, a list with check marks | `List` |
| Drawer | Mixed controls or several parts, up to 40% of the screen width | Save management, choosing artwork | `Rich` |
| Takeover | Anything that needs more room than that, and typing with the on-screen keyboard | Editing text | `Takeover` |

A `Rich` popup becomes a takeover by itself when it doesn't fit, so don't write a separate version for
small screens. The navigation menu and the quick panel stay drawers at any size, with the `Drawer` tier.

## Look

8. Reuse the shared pieces: `Modal` and `Overlay` for popups, `FocusIndicators` for focus,
   `SettingsSectionList` for settings, `Scrim` for dimming, `longPressGesture` for holds,
   `GradientColorExtractor` for colors from art, and the label files in `ui/common/`.
9. Colors, sizes, text styles and motion come from tokens. Edit `design-system-docs/tokens.json` and
   run `node scripts/gen-tokens.mjs`. Never edit the files under `ui/theme/generated/`.
10. A focused row or button gets a fill, never an outline or a stripe down one side. A button that's
    already filled with the accent color gets a border with a gap instead. Only covers lift, and
    nothing else moves or grows.
11. Button hints sit in the corner capsules, through `FooterHints`, never in a bar across the screen.
    They show only what isn't obvious, so not A, B, the d-pad, shoulders or triggers, and three at
    most on each side. The Resume screen also lists the open games in that row.
12. Animations respect reduced motion, through the helpers in `Motion.kt`.
13. Lists that scroll are lazy lists with a stable `key`, and the focused item stays centered with
    `animateScrollToItemCentered`. An edge fades only when there's more past it.
14. Match the screens around it. Argosy should feel like a console, not an Android app, so don't add
    stock Material switches, sliders, dialogs, snackbars or ripples. A redesign needs the maintainer's
    okay first.

## Words

15. Write it the way you'd say it out loud. Say what happened, then what to do about it if there's
    something to do.
16. Prefer labels and facts: "Up to date", "230 games", "Sync now". Use a full sentence for a
    question, an error or an empty screen.
17. Avoid "you" unless leaving it out sounds strange, as in "This will sign you out of Jellyfin on this
    device".
18. Use plurals resources for counts. Add a translator note to words with two meanings, such as Save,
    State, Play and Core.

## Second screen

Each screen has a role, and the roles have standard names. Use these everywhere, in the app and in docs:

- **Control screen:** the one with the menus, driven by the gamepad (`ScreenRole.PRIMARY`)
- **Presentation screen:** the one that shows the selected game (`ScreenRole.PRESENTATION`)
- **App screen:** where games and apps open (`ScreenRole.APP_TARGET`)

When it's about the actual screen and not its role, use its number: Screen 1, Screen 2. Don't say main,
companion, primary or second screen in anything the player reads.

19. `DualScreenManager` holds the shared state, and no activity keeps its own copy. Reach it through
    `DualScreenManagerHolder`, never by casting to an activity.
20. Lists and buttons go on the control screen. The other screen is for looking at: art, titles and
    details, with nothing to select. It always shows something useful, such as the selected game or a
    wall of covers. Publish it as a `PresentationSlot`.
21. Use the same components on both screens. Never make a second-screen copy. If something is missing on
    the other screen, draw it there too, and don't hide the button or setting that leads to it.
22. How the two screens behave is the maintainer's decision. Ask before changing it.

## Proof

Screenshots from a real device, with the same steps done by gamepad and by touch. For a second screen,
test with the roles both ways round.
