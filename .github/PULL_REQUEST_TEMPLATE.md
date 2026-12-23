## Summary
<sup>What this changes and why. No need to recap CI-verifiable facts (test counts, lint status, "build passes")... CI reports those itself.</sup>

## Behavior changes
<sup>List every user-visible behavior that differs after this PR. "None" is a claim reviewers will check. Refactors that change any observable behavior must say so here.</sup>

## Hot paths
<sup>Does this add I/O, network, DB access, or blocking work to a launch, frame, or sync path? Which, and why is that acceptable?</sup>

## Testing evidence
<sup>Hardware used, the flow you drove, and what you observed. Screenshots welcome where UI is involved.</sup>

## Emulator or save path
<sup>Only for a change to `emulators.jsonc` or `save-rules.jsonc`. Delete this section otherwise. Give the emulator version, the package name, the game you tested, and the full path of its save file on the device. Run `python3 scripts/check-save-rules.py` first. The format is in docs/save-rules.md.</sup>

## Review summary
<sup>Paste the summary from `scripts/review.sh --pr-body <this description>`. The Takt summary check fails without an APPROVE summary for the PR's head commit. See CONTRIBUTING.md (Review before opening a PR).</sup>

## AI assistance
<sup>What role did AI play, and to what extent? (e.g. "written primarily by Claude Code", "consulted for design, authored manually", "none")</sup>

## Checklist
<sup>Please check all that apply.</sup>

- [ ] I've tested the changes on real hardware
- [ ] I've added or updated unit tests covering the changes
- [ ] I've personally reviewed and understand the code being submitted
