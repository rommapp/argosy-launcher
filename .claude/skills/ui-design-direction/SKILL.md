---
name: ui-design-direction
description: Design-judgment layer for Argosy UI - aesthetic direction, typography, layout, and copy that is distinctive AND consistent, made WITHIN the locked token system and the launcher's handheld + 10-foot-TV, controller-first reality. Use BEFORE building a screen or component (new or redesign) to decide what good looks like. Argosy's overlay on design:design-direction.
---

# UI design direction: Argosy overlay

Apply `design:design-direction` (from the `rommapp-skills` marketplace). Its two
modes (REDESIGN by default, NEW with one signature move), design principles,
audit, plan, critique, build and verify loop, and copy rules hold as written.
Run `design:ui-smells` as part of the audit and the critique. This file supplies
Argosy's constraints and pipeline, and wins where they disagree.

The pipeline is: direction (this skill), then `design-tokens`, then Compose
under `code-quality` and `menu-patterns`, then `ui-ux-testing`.

## Argosy's constraints

1. **Palette and type come from `tokens.json`.** If the design needs a value
   that isn't a token, stop, add it to `tokens.json`, regenerate
   (`node scripts/gen-tokens.mjs`), then continue. Never patch a Composable with
   a hex value or a magic dp. See `design-tokens`.
2. **Handheld and 10-foot TV.** Every screen renders on both. Density,
   legibility, and hit and focus targets must hold at both distances.
3. **Focus first, not hover or click.** The focus state is the primary visual
   event, but it changes surface only: fill wash, halo, ring or gapped border
   (`FocusIndicators` in `ui/primitives/Focus.kt`, tier-aware springs via
   `Motion.tierFocusSpring`). Focus never moves or scales an element. The cover
   tile's lift on Home and Library is the single deliberate exception. See the
   States section of `design-handoff/CONTROL-FOUNDATIONS.md`. D-pad traversal
   order is a layout decision, and web hover micro-interactions don't exist
   here.
4. **Touch and gamepad on every control.** Use `clickableNoFocus` with an
   `InputHandler` and a ViewModel-owned focus index, never plain `clickable`.
5. **UI scale is real.** The whole canvas is scaled once at the root
   (`ProvideCanvasScale`), so a dp is a canvas unit. Never scale a value at
   the use site.

## Argosy's materials

- **Type:** the scale in `TypographyTokens`. Build hierarchy with its weights
  and size steps.
- **Motion:** prefer the existing `MotionTokens` springs and tweens over bespoke
  timings, and respect reduced motion.
- **Signature:** app-wide it's the focus glow and the box-art treatment. In
  REDESIGN, reinforce them rather than compete.
- **Copy:** every word ships as a string resource, never a raw literal in a
  Composable. See the User-Facing Text section of `code-quality`.

## Process in Argosy

- **Audit and verify** with `ui-ux-testing`: screenshot the target and its
  siblings, then the built result in focused, unfocused and empty states,
  driven by touch and gamepad, at handheld and TV scale.
- **Build** goes to Compose under `code-quality` and, for settings or modals,
  `menu-patterns`. `dual-screen` applies when the screen differs by display
  role.
