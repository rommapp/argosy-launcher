---
name: design-tokens
description: Argosy design tokens system. Use BEFORE adding colors, dimensions, typography, motion specs, or component defaults to ensure they go in tokens.json (the single source of truth), not as hardcoded literals in Composables.
---

# Design Tokens

All visual constants live in `design-system-docs/tokens.json`. A Node generator (`scripts/gen-tokens.mjs`) emits six Kotlin files into `ui/theme/generated/` (`ColorTokens.kt`, `DimensionTokens.kt`, `TypographyTokens.kt`, `MotionTokens.kt`, `InputTokens.kt`, `ComponentDefaults.kt`) and one Compose-free file, `util/generated/MotionDurations.kt` (motion tween durations as `const val` milliseconds, for `data/` code that may not import `ui/`), from that single source. `Dimens` (`ui/theme/Dimensions.kt`) and `Theme.kt` consume the generated values and add derivations on top. `Color.kt` does NOT - it imports nothing from `generated/` and still declares 30+ raw `Color(0xFF...)` literals in `ALauncherColors`, several of which duplicate tokens (`StarGold` is `ColorTokens.Domain.ratingStar`). Treat `ALauncherColors` as legacy to migrate off, never as a place to add a color.

The system exists because we caught the same bug class repeatedly: a default in `UserPreferences` disagreeing with a default in `BoxArtStyleConfig` disagreeing with a `fromString` fallback. One source ends that class permanently.

---

## Hard rules

1. **Never add a `Color(0xFF...)` literal to a Composable.** If the color isn't already in `ColorTokens`, add it to `tokens.json` first, regenerate, then reference it.
2. **Never add a `*.dp` or `*.sp` magic number to a Composable** if it could fit an existing token slot. Check `DimensionTokens.Spacing` / `Radius` / `Border` / `Icon` / `Dot` / `Avatar` / `Layout` / `Elevation` first.
3. **Constants only in tokens.json.** If the value is computed from other tokens at runtime (HSV math, palette cascade, mode selection, the canvas scale), it stays hand-written in `Theme.kt` / `Dimens` / `CanvasScale.kt`. See "Constant vs derivation" below.
4. **Enum-typed component defaults reference enum members by name.** `components.boxArt.cornerRadius` is `"MEDIUM"`, not `8` - the dp value lives in `enums.BoxArtCornerRadius`.
5. **Never edit the files under `ui/theme/generated/` directly.** The next generator run erases your edit. Change `tokens.json`, regenerate.

---

## Files

| Path | Role |
|---|---|
| `design-system-docs/tokens.json` | Source of truth - edit this |
| `design-system-docs/tokens.schema.json` | JSON Schema for IDE autocomplete |
| `scripts/gen-tokens.mjs` | Generator - Node, zero deps |
| `app/src/main/kotlin/com/nendo/argosy/ui/theme/generated/*.kt` | Generated Kotlin (6 files) - never hand-edit |
| `app/src/main/kotlin/com/nendo/argosy/util/generated/MotionDurations.kt` | Generated Compose-free motion durations - never hand-edit |
| `app/src/main/kotlin/com/nendo/argosy/ui/theme/ArgosyTokens.kt` | `ArgosyThemeTokens` / `argosyThemeTokens` - the surface + text ramp every V2 primitive reads via `LocalArgosyTheme` |
| `scripts/ci/smell-rules.json` | `raw-dp-literal` - the enforced half of hard rule 2 |

The generator emits Kotlin only. `tokens.json` is the design source; no design tool holds a second copy of these values.

---

## Workflow: adding or changing a token

1. Edit `design-system-docs/tokens.json` in the right bucket
2. Run `node scripts/gen-tokens.mjs`
3. Diff the generated files; verify the change matches intent
4. Reference the new value from your consumer (Theme.kt, a Composable, Dimens, etc.)
5. Commit `tokens.json` AND the generated diffs together - they MUST stay in sync

ASPIRATIONAL, NOT BUILT: a CI job failing when `node scripts/gen-tokens.mjs && git diff --exit-code` is non-empty. `.github/workflows/build.yml` has build / test / rules / lint and nothing regenerates tokens. Keeping `tokens.json` and the generated Kotlin in sync is on the author.

What IS enforced is the `raw-dp-literal` rule in `scripts/ci/smell-rules.json`, run by the blocking `rules` job on pull requests. It flags any newly added `N.dp` literal under `app/src/main/**/ui/**/*.kt`; `0.dp` is excepted and `ui/theme/**` plus `Dimens*.kt` are excluded. The whole rules job is skipped when the PR carries the maintainer-applied `rules-exempt` label - that label is the escape hatch, not a rewrite of the rule.

---

## Buckets

### `color.scheme.{dark, light}`
Material 3 role tokens: `primary`, `secondary`, `surface`, `surfaceVariant`, `surfaceElevated`, `background`, `onSurface`, `outline`, `outlineVariant`. No `tertiary` - see "Tertiary color is intentionally absent" below. Always mode-paired. Consumed by `createDarkColorScheme` / `createLightColorScheme` in `Theme.kt`.

### `color.scheme.debugOverrides.{dark, light}`
Per-mode overrides that win in debug builds. Currently only `primary` (Orange in debug, the regular `scheme.dark.primary` in release).

### `color.semantic.{dark, light}`
Success / warning / info / progress. Mode-paired. Consumed by `SemanticColors` data class through `LocalLauncherTheme.semanticColors`.

### `color.domain`
Narrow-purpose colors where the hue carries meaning: `ratingStar`, `difficulty`, `trophyAmber`, `favoriteStar`, `socialBrand.accent`, `presence.{online, away, offline}`, `battery.low`, `code.background`, `achievementTier.{hardcore, softcore}`, and `completion.{playing, beaten, completed, retired, never}` (each with `{dark, light}`). A value may be a flat hex, a `{ color, alpha }` object, a `{ dark, light }` pair, or a nested group containing any of those.

### `color.accentPresets`
Array of unnamed `{ dark, light }` pairs for the accent-color picker. Empty by default; add entries to expand the preset list.

### `dimension.*`
- `spacing.{xs..xxl}` - `{ base, floor }` pairs; `Dimens` reads `base` and nothing reads `floor`
- `radius`, `border`, `icon`, `dot`, `avatar` - flat integer dp values
- `layout` - component dimensions (game card sizes, header/footer heights, modal widths, settings item min height)
- `elevation` - Material 3 elevation dp scale

Every dimension is a count of canvas units. `ProvideCanvasScale` (`ui/theme/CanvasScaleLocals.kt`) sets `LocalDensity` once at the root so one dp is one unit of the 720-unit-tall reference canvas, and `canvasPxPerUnit` (`ui/theme/CanvasScale.kt`) works out the pixels per unit from `components.canvas`. Never multiply a dimension by a scale at the use site. A `Popup` or `Dialog` opens its own window and resets the density, so use `CanvasPopup`, or wrap the content in `KeepCanvasScale`.

### `typography.*`
Two groups of entries in one flat map. The named styles are the seven-step type scale (`hero`, `screenTitle`, `sectionTitle`, `row`, `body`, `fact`, `caption`) plus `groupHeader`. The 15 Material 3 slots each carry a `step` naming the scale step they sit on, and the generator fails when a slot's `fontSize` or `lineHeight` differs from that step's.

Fields: `fontFamily` (`Sans` and `Mono` are the bundled faces in `ui/theme/ArgosyFonts.kt`), `fontSize` (sp, 12 or more), `lineHeight` (sp), `fontWeight` (400, 600 or 700), optional `letterSpacing` and `fontFeatureSettings`. The generator also fails on a size below 12 or a weight outside those three.

Rebuilt screens read the named styles through `LocalArgosyType` (`ui/theme/ArgosyType.kt`); older screens read `MaterialTheme.typography`. Both come from `argosyTypeSet`, which applies the player's custom fonts and font scales. A style taken straight from `TypographyTokens` skips both; the chrome text helpers (`chromeTextStyle`) use one only as the unscaled baseline to compare against.

### `motion.spring.*` / `motion.tween.*`
Springs are `{ dampingRatio, stiffness }`. Tweens are durations in milliseconds. Generator emits both raw constants and pre-built `AnimationSpec<*>` instances.

### `input.*`
`debounce.*` timings in ms; `scrollPaddingPercent` as a 0-1 float. Not strictly "design tokens" but live here because they're system-wide UI behavior constants.

### `enums.*`
Each enum entry: `{ type, values }`. Types:
- `marker` - values is `string[]` of member names (e.g. `BoxArtBorderStyle: ["SOLID", "GLASS", "GRADIENT"]`)
- `dp` / `px` - values is `{ MEMBER: integer }`
- `alpha` - values is `{ MEMBER: float 0-1 }`
- `aspectRatio` - values is `{ MEMBER: [num, denom] }`
- `alpha+shadow` - values is `{ MEMBER: { alpha, isShadow } }`

Enum member names MUST match the Kotlin enum entries they mirror - which live wherever the enum is declared, NOT all in one file (`GradientPreset` is in `data/cache/GradientModels.kt`, not `UserPreferencesRepository.kt`).

The generator does NOT check Kotlin. `renderValue` in `scripts/gen-tokens.mjs` only validates that a component default's string appears in the JSON-side `enums.*` member list. Nothing reads a `.kt` file, so a Kotlin rename that drifts from `tokens.json` generates cleanly and fails at compile time instead.

### `components.*`
Per-component default values. Component name → flat field map. Enum-typed fields contain a member name string; the generator looks the field up in `fieldEnumMap` inside the script and emits `EnumName.MEMBER`. Non-enum scalars are numbers, booleans, or strings.

---

## Constant vs derivation

A token is a **constant** - a value with no runtime dependencies. It goes in `tokens.json`.

A **derivation** is a runtime computation over tokens or state. It stays hand-written in `Theme.kt`. Examples:

| Looks like a knob | Actually a derivation |
|---|---|
| `MaterialTheme.colorScheme.primaryContainer` | `toContainerDark(primary)` - HSV math |
| `LauncherThemeConfig.focusGlowColor` | `palette.effectivePrimary.copy(alpha = 0.4f)` in `ProvideArgosyThemeLocals` |
| `ArgosyPalette.effectivePrimary` | `rawPrimary ?: if (isDarkTheme) defaultPrimary else defaultPrimaryDark` |
| `ArgosyPalette.effectiveSecondary` | `rawSecondary ?: effectivePrimary` (cascade) |
| `BoxArtStyleConfig.accentColor` | `palette.effectivePrimary` |
| `LocalDensity` under `ProvideArgosyThemeLocals` | `canvasPxPerUnit(window, ydpi, densityDpi, step)` |
| `BoxArtStyleConfig.glowAlpha` | `BoxArtGlowStrength.MEDIUM.alpha` (flattened enum) |

If a value is computed, do NOT tokenize the output - tokenize its inputs.

`focusGlowAlpha` is the cautionary case, not the exemplar. `ComponentDefaults.Launcher.focusGlowAlpha = 0.4f` exists in `tokens.json` and in the generated Kotlin and has ZERO consumers; `ProvideArgosyThemeLocals` hardcodes `0.4f` instead. A token nobody reads is a ghost that drifts silently - tokenizing an input only pays off if the derivation actually reads the token.

---

## Regenerator gotchas

- **Floats with whole-number values** (`1`, `0`) need an `f` suffix in Kotlin. The generator's `isFloatField` heuristic in `scripts/gen-tokens.mjs` catches field names containing `alpha` / `scale` / `saturation` / `ratio` / `percent`. If you add a new Float-typed field with a different name, extend that list or expect a Kotlin type mismatch.
- **Color alpha** is emitted as 8-digit `Color(0xAARRGGBB)` in Kotlin.
- **Empty arrays** (e.g. `accentPresets: []`) are valid and emit `listOf()` in Kotlin.
- **New enum?** Add it to both `enums.*` AND `fieldEnumMap` / `enumNameMap` in `scripts/gen-tokens.mjs`. The Kotlin import for the enum class also needs to land in the generator's import list inside `emitComponentDefaults`.

---

## Anti-patterns (still live in the tree, not yet remediated)

- A gold `Color(0xFFFFD700)` declared locally in a file → use `ColorTokens.Domain.ratingStar`. `ALauncherColors.StarGold` in `Color.kt` is the same value again.
- `Color(0xFF4CAF50)` for "synced" / "online" / "charging" → use `ColorTokens.Semantic.{Dark, Light}.success`, `ColorTokens.Domain.Presence.online` or `ColorTokens.Domain.Battery.charging` depending on intent.
- `Color(0xFF6366F1)` (Tailwind indigo-500) → use `ColorTokens.Domain.SocialBrand.accent`.
- `padding(15.dp)` when `spacingMd = 16` exists → use `Dimens.spacingMd`. `12.dp` recurs across the tree; if it keeps recurring, propose a new spacing step at 12 in `tokens.json`.
- Adding a knob to `BoxArtStyleConfig` without also adding it to `tokens.components.boxArt` → the data-class default and the JSON default WILL drift, and you have just recreated the bug class this system exists to prevent.
- Editing a file under `ui/theme/generated/` directly → next `node scripts/gen-tokens.mjs` erases the change.

---

## Tertiary color is intentionally absent

This section is about the user-selectable tertiary preference, not the Material scheme's `tertiary` role. `Theme.kt` fills the scheme's `tertiary` and `tertiaryContainer` from `secondary`, and that role is what `design-handoff/CONTROL-FOUNDATIONS.md` means by the scheme's primary/secondary/tertiary triad.

`tertiaryColor` is a stored, settable user preference (the `tertiaryColor` field on the aggregated `UserPreferences` in `UserPreferencesRepository.kt`). `HomeSyncDelegate` and `ThemeViewModel` pass it through, but nothing consumes it for rendering. It is intentionally NOT in tokens.json. If you find code trying to revive a user-selectable tertiary, that is a bug to remove, not a feature to wire up.
