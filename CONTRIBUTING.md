# Contributing to Argosy

Thanks for helping out. Pull requests are welcome, including ones written with AI. What matters is that
you've read the code yourself, you understand it, and you've tried it.

The rules for the code are in [AGENTS.md](AGENTS.md). They're the same for people and AI agents, so
point your agent at that file.

## What to work on

These are welcome any time:

- Bug fixes
- Emulators and save paths
- Translations

Please open an issue first for a new feature, a redesign or a refactor, and for anything listed under
"Who decides" in AGENTS.md. That way you don't spend a week on something that can't be merged.

## Keep it small

- One thing per pull request.
- Aim for under 500 changed lines.
- If it's going to be over 1,000, check with me before you start. Tests, translations and generated
  files don't count.

The build check stops anything over 1,000 lines unless I've added the `large-change` label. Bigger
changes do get in sometimes, but they take a lot longer to review.

## Emulators and save paths

You don't need to write Kotlin for these. They live in two files in `app/src/main/assets`:
`emulators.jsonc` and `save-rules.jsonc`. [docs/save-rules.md](docs/save-rules.md) and
[docs/custom-emulators.md](docs/custom-emulators.md) explain the format. Check your change with:

```
python3 scripts/check-save-rules.py
```

Tell us the emulator version, the package name, the game you tested and the full path of its save file.
The unit tests also compare these files with a recorded copy, so they'll fail until it's updated. If you
can't build the app, just say so and I'll update it.

## Building

Build with `./gradlew assembleDebug`. It installs as a separate app, `com.nendo.argosy.debug`, with its
own data. Never uninstall the official app to test your build, because that deletes your library,
settings and saved games. I make the release builds.

## Review it before opening the pull request

Every pull request goes through an automated review on your machine first, using
[takt](https://github.com/nrslib/takt).

1. Install it with `npm install -g takt` and log in to an agent CLI. It uses Codex by default, or
   Claude Code if you don't have Codex. Set `TAKT_PROVIDER` to use Cursor, Copilot or Kiro.
2. Write your description from the template into a file, and commit your work.
3. Run `scripts/review.sh --pr-body <file>`. Fix what it says is blocking, commit, and run it again.
4. Paste the summary it prints under Review summary, then open the pull request.

The check on the pull request only reads that summary. It fails if the result isn't APPROVE, or if
you've pushed commits since. If a finding is wrong, add `Takt-ack: <what you checked instead>` to the
last commit message. I read those.

## The description

Fill in the template. The parts I look at most:

- **Behavior changes.** Everything a player would notice, even in a refactor.
- **Testing evidence.** The device, the steps, and what you saw. Say what you couldn't test too.
- **Hot paths.** Any new network, database or file work when the app starts, a game launches, a frame
  is drawn or a sync runs.
- **AI assistance.** Whether you used AI and for how much of it. It helps me know where to look.

If the description is missing these, or the `rules` check fails, I may close the pull request. You're
welcome to reopen it once it's fixed.

Titles look like `sync: keep the newer save`, in lower case, with the area first. Pull requests are
squashed when they're merged.

## Common problems

Reviews refer to these by number.

- **AS-1 Comments that argue.** The reason for a change goes in the description, not in the code. Code
  has no `//` comments and no one-line block comments.
- **AS-2 Leftover agent notes.** No task numbers, plan names or tool output in code, comments or docs.
- **AS-3 Hidden behavior changes.** If it's called a refactor, nothing a player sees should change. If
  something does, list it.
- **AS-4 Hidden costs.** Say so when you add work to starting the app, launching a game, drawing a
  frame or syncing.
- **AS-5 Tests that prove nothing.** A test should fail if the feature breaks. Checking only that a mock
  was called doesn't do that.
- **AS-6 Answering only the last comment.** Go through everything that's still open before you push.
- **AS-7 Text in the code.** Everything a player reads is a string resource. Core ids, option values,
  paths, package names and emulator names aren't text, and stay exactly as they are.
- **AS-8 Text doing two jobs.** A label shown on screen is never also a stored value, a key or a path.
  The same English in two places still gets two keys.

The `rules-exempt` label skips the rules check. I add it, and only rarely.
