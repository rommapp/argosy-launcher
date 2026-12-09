---
name: investigate
description: Turn a rough goal into a fully-scoped, edge-case-complete plan safe to hand off for execution. Use when the user says /investigate "<goal>" or wants to scope wide-spanning work before building. Interview-first; routes through Argosy's coupling map so no coupled location is silently missed.
---

# Investigate: Argosy overlay

Run `planning:investigate` (from the `rommapp-skills` marketplace) with the
inputs below. Its state machine, contact scoping, grill rules, readiness gate
and handoff brief hold as written. This file supplies Argosy's map, red zones
and authorities, and wins where the two disagree.

Invocation: `/investigate "<rough goal + context>"`

## Argosy's inputs

- **Coupling map:** `coupling-map.md`, next to this file. Per change axis, it
  lists the files that move in lockstep, the grill questions, the loose-end
  facts, the proof obligations and the routing flag. The scout reads it instead
  of re-crawling the codebase.
- **Structural index:** `AGENTS.md`. Consult it with the coupling map in the vet
  step, before any exploration.
- **Red zones:** social, netplay, music, and libretrodroid or other native code
  are maintainer domain. A hit stops the vet step and goes to the user before
  any work proceeds.
- **Source root for usages:** `rg -n "symbolName\(" app/src/main`.
- **Registry for rom files:** `PlatformDefinitions` is the authority for what a
  rom file can be. A "junk file" extension list built from judgement put `png`
  on a delete path, and a PICO-8 cart is a png.
- **Walkthrough-forced axes:** save sync and RomM. They need live-data proof
  that code-reading can't give, so they route to `/checkpoint-walkthrough`.

## Why the contact checks are mandatory here

Each of the four contact-scoping checks in `planning:investigate` is there
because skipping it shipped a real defect in Argosy:

1. **Widening a predicate:** a permission flag flipped for one caller's benefit
   also widened a delete across every platform and doubled what a
   distribute-all wrote, and only the delete got reported.
2. **Literals against the registry:** the `png` delete above.
3. **Reachability:** a screen reached only through first run doesn't exist for
   any install that already completed it, and no amount of polish on that
   screen changes it.
4. **A guard on one path:** restated from `AGENTS.md`, because it's the rule
   most often skipped under time pressure.

`find_usage` duplicates entries, counts the declaration repeatedly, and reports
inconsistent line numbers for the same symbol. Use it as a hint, confirm with
`rg`, and never quote its counts.

## Keep the map current

If a refactor moves a registry or adds an axis, update `coupling-map.md`, not
this file. `scripts/ci/smell-rules.json` and the `ui-ux-testing` and
`pre-release-validation` skills point into it too.
