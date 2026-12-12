# Monthly recap and Play Time

Covers the monthly recap card and the Play Time screen, including Play by Game and its
Delete Records action.

## Monthly recap

- Carried: The card runs playtime headline with calendar, top games, music, then
  achievements. Achievement badges reveal one at a time when the card is left alone, each
  with its game, name, description, points and tier. The owner on the reveal: "looks
  nice".
- DECIDED: The recap is brought into line with the settled rules, as are the storage
  views.
- DECIDED: The recap has two parts. The first screen holds the headline, the top three
  games and the top three unlocks. The Full Month below holds every unlock and music.
- DECIDED: The headline is the month name, three numbers (Time Played, Sessions, Days
  Played) and the play calendar beside them. The calendar is not repeated in The Full
  Month. The owner on the chosen board: "As presented is mostly good. Minor nitpicks may
  be needed when we build it".
- DECIDED: Calendar cells are squares. They do not stretch to fill the column.
- DECIDED: Top unlocks are the three with the most points. When a tie would overfill the
  three slots, the pick favours unlocks from different games. The owner's words: "top 3
  with bias for diversity of game on ties that would overload the 3 slots".
- PROPOSED: A tie that game diversity does not settle goes to the most recent unlock.
- PROPOSED: With RetroAchievements off, top unlocks and the unlock list are not drawn and
  nothing stands in for them.
- PROPOSED: Done sits at the top right of the card, level with the month name. An unlock
  row's fact ("10 pts · Nov 3") sits at the right end of the row, where a game row shows
  its time played. At 4:3 the two lists stay side by side in narrower columns.
- PROPOSED alignment, each from a rule already in the design contract:
  - Section headers ("Top games", "Achievements", "Music") become group headers in
    capitals at secondary strength with their rule. The count on the right is a fact line.
  - Stat labels are labels and take title case ("Days Played", "Longest Session"). Their
    values are facts in the mono face.
  - The "Softcore" and "5 points" pills go. The badge frame carries the tier, and one fact
    line under the description reads "Unlocked · 5 pts · Nov 14" or "Hardcore · 25 pts ·
    Nov 14", first word in the tier colour, as on the in-game unlock notice.
  - The "New" pill becomes a state word on the fact line, in the mono italic.
  - The top games bar and its dots drop their own blue, orange and green. Rank is shown
    by the accent in falling strength, with "Other Games" in the neutral track colour.
  - The calendar drops its own blue for the accent in three strengths. The busiest day is
    the full-strength cell and has no outline.
  - The most played game's name sits on one baseline and is not split over two sizes.
  - The card dims the screen behind it fully. Home's footer hints do not show through.

## Play Time layout

- Carried: The shipped Play Time screen is one scrolling page of six blocks in this
  order: a six-month calendar with summary numbers, When You Play, Platforms, Devices,
  What You Play, Quick Facts. Platforms, Devices and What You Play each end in a row that
  opens a full list.
- DECIDED: The figures share one area and a tab row switches between them. The page stops
  being a long scroll. The owner's words: "Could probably collapse many of the data vis
  bits into an enum tab instead of making the page a mile long".
- DECIDED: Every figure keeps its shipped form: the calendar tinted by top platform, the
  weekly hour waves, the platform and device bars, and the cover tiles sized by time with
  the mosaic of covers in Others. The tabs change where the figures sit, not what they
  draw.
- DECIDED (2026-12-11): A played calendar day is shaded by its time against the busiest
  day, blended from the empty cell toward its platform colour between 40 and 70 percent
  (`calendarShadeLow`, `calendarShadeHigh`). The owner's words: "I liked the shading...
  solid colors feels too intense... if you are concerned about them turning invisible,
  just limit the range from 40%-70% or something". Rejected: every played day at full
  colour.
- PROPOSED: Five tabs in this order: Calendar, Hours, Platforms, Devices, Games. LB and RB
  change the tab. The summary numbers sit above the tabs and stay put, and Quick Facts
  folds into them. A on a tab's figure opens that tab's full list where one exists.
- PROPOSED: In the cover tiles, a cover crops to fill its tile so no empty bands show, and
  a game whose tile would be too narrow to read joins Others.

## Play Time tab row

- DECIDED: The tab row is a section strip, the form the L3 menu uses, with a fill on the
  selected tab. It is not the enum's sliding pill. The pill is a setting's value and a
  strip changes what the screen shows. The owner's words: "enum tabs are mainly for
  settings groups rather than raw navigation/screens".
- DECIDED: The tab row is a focus stop. Up from the figure lands on the current tab and
  Down returns to the figure.
- DECIDED: Left and Right on the tab row change the tab at once, with no A press. Left
  and Right inside a figure keep scrubbing it. The owner's words: "switch on move".

## Play Time numbers

- DECIDED: Four numbers stay above the tabs: total time, days played ("123 of 182"),
  sessions and current streak.
- DECIDED: Each of the four numbers takes a quarter of the row. The label sits at the
  left of its quarter and the number is centred in the quarter under it. The owner's
  words: "labels on left, numbers centered".
- PROPOSED: Every other number moves to the tab it describes. Busiest hour sits with
  Hours, busiest day and longest streak with Calendar, most played device with Devices,
  platform count with Platforms, typical and longest session with Games.
- DECIDED: The session-length figure is labelled "Typical Session". It is a median, and
  the shipped label "Average session" does not match a sum the player can do from total
  time and session count.
- DECIDED: A session under one minute is a false start and counts toward no Play Time
  figure. The owner's words: "It was supposed to ignore any session below 1 minute as a
  false start".
- Carried, a fault to fix at build time: the one-minute floor (`MIN_DISPLAY_MS`,
  `PlayStatsRepository.kt:25`) is applied to totals per day, platform, device and game,
  not to each session. The session count (`getSessionShape`) and the session list behind
  the typical session, the hour waves and the total (`getSessionsForOwnerSince`) take no
  floor, so false starts are counted there.

- DECIDED (2026-12-12): The four numbers sit in one row while the widest value fits a
  quarter of it, and in a 2×2 grid otherwise. The tab chips share the row equally while
  their labels fit, and otherwise take natural widths in a row that scrolls to keep the
  current tab in view.

## Play Time devices

- DECIDED: Devices get one row per device id. Rows with the same name are not merged.
- DECIDED: A device id never reaches the screen. A device with no manufacturer or model
  reads "Unknown Device" and keeps its row.
- PROPOSED: Rows that share a name carry a last-played date so the player can tell them
  apart.

## Play by Game

- Carried: Play by Game can delete one game's play records from this device, after a
  prompt. The owner on why it exists: "an asked feature for players with play sessions
  that were corrupted or undesired (like a private game or a child playing on their
  account)". It is a cleanup tool the player reaches for on purpose.
- DECIDED: Game rows in Play by Game stay normal rows and Delete Records is marked red,
  since the records cannot come back.
- PROPOSED: Delete Records stays a footer action on a bound button, drawn as a red hint
  with the trash icon. The prompt opens with focus on Cancel.

## Open

- OPEN (owner intent): A player can drill down into one platform or one device and see
  its own play data. No layout is specified. The owner's words: "It would be nice to
  drill down into each platform and device. no need for a spec, just note the intent".
