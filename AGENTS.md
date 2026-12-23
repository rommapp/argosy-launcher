# Argosy Agent Constitution

Argosy is a controller-first game launcher for emulation handhelds and Android
TV, built around the RomM backend. This file is the structural law of the
project for ANY coding agent; CONTRIBUTING.md covers contributor expectations.
Deep domain guidance lives in the skills named by the routing table at the end.
Laws here carry their justified exceptions: a rule, its exception, why the
exception is legitimate, and the boundary where it becomes a violation again.

## Architecture

- Layers: ui/ -> domain/ -> data/. Dependencies flow inward only.
  - domain/ is Compose-free (hard rule). Android-framework-free is
    aspirational with known debt (Intent in LaunchGameUseCase,
    Log in several use cases, and a whole media-codec pipeline in
    MeasureTrackLoudnessUseCase); grep `^import android\.` under domain/ for
    the current list. Existing debt is not a licence - do not add new
    framework imports.
  - ui/ reaches game/platform/collection data through repositories, never
    GameDao/PlatformDao/CollectionDao directly (aspirational with a known
    violator list in the code-quality skill; do not add new ones).
- Decomposition: ViewModels ~500 lines then extract delegates; repositories
  ~300 then extract services; routers split method routing (see
  MediaDetailViewModel + media/delegates/, SaveSyncRepository + services).
- Compose stability contract: app/compose_stability_config.conf declares
  data.model.**, data.local.entity.**, domain.model.** and the whole of ui.**
  stable, plus a few in-repo classes named one by one (AchievementUi,
  CompanionInGameState, and services passed into composables). A named class keeps
  only fixed public references, and scripts/ci/service_stability_checks.py fails a
  public var, mutable collection or snapshot state on one. Every
  data class in those packages is val-only; a var or an in-place-mutated
  collection silently skips recomposition, and scripts/ci/stability_checks.py
  fails the build on one under ui/. ViewModels, delegates and holders are not
  data classes and keep their vars, which reach composition only through
  StateFlow. A state class written outside the covered packages re-opens the
  StabilityInferencer recursion that makes compiles take hours, so put new UI
  state under ui/.
  Non-negotiable.
- Settings chain: DataStore key -> domain prefs repo -> UserPreferences
  aggregation -> SettingsModels state -> SettingsInitRouter hydrate -> owning
  delegate/router -> section row -> CONSUMPTION SITE. A section built as a
  SettingsSectionList declares its rows once, and drawing, touch, A, Left/Right
  and search all read them; new sections are built that way. In a section not
  yet converted, the gamepad A-press routes via SettingsConfirmRouter, not the
  section file. A setting with no consumption-site change is a ghost setting;
  trace the full chain.
- Label vs token: every user-facing string is a resource id; every stored,
  compared, routed or path-forming string is a literal token. One string must
  never be both, because renaming a label to read better then invalidates rows
  already written. Where they are identical today, introduce the token first
  and give the label its own key. Labels for data/ and domain/ types attach as
  extension properties in ui/common/ (see CompletionStatusUi.kt), so R never
  crosses inward. Carriers are @StringRes Int, never (Context) -> String: a
  lambda is not stability-safe under compose_stability_config.conf, and
  ViewModels outlive the activity recreation a locale change triggers. Never
  deduplicate identical English across usage sites - the seven
  LibretroCoreRegistry display names that are byte-identical to save-tree
  folder names are why. Upstream identifiers are never translated, and
  libretro/coreoptions/** stays English by decision, not by omission.
- DB: schema change = migration in data/local/migrations/Migrations.kt AND
  an append to MigrationRegistry.ALL (or it silently never runs) AND a
  version bump AND the exported schema JSON.
- Dual-screen: OSOT. DualScreenManager StateFlows are the single source of
  truth; CompanionHost is the push channel; activities are consumers. Never
  anchor shared state in an activity.
- Off-main-thread: file, network, DB, and blocking native calls run on
  Dispatchers.IO, never main (GLRetroView serialize/destroy latch-block the
  caller until the GL thread runs). A progress overlay over a blocked main
  thread is a bug, not a mitigation - a frozen spinner means main is blocked.
  Exception: LibretroActivity.onDestroy, and onPause when the activity is
  finishing, call destroyNative on main when the core is still alive. Android
  rebuilds a game screen by destroying the old activity and creating the new
  one on main, and the new one's LibretroDroid.create unloads whatever core is
  loaded; the old core has to be gone first, and only a blocking destroy
  orders the two. The screen is already off when this runs. Every serialize,
  unserialize and destroyNative call in LibretroActivity and CheatSessionManager
  goes through one core lock (CoreGate), so this destroy may wait on that lock
  for an in-flight save to finish. It also waits for every open CoreGate
  reservation, and the pause auto-save holds one until its state and save files
  are written, so a finishing pause blocks main on those disk writes. No other
  path makes main wait on the gate. Netplay
  is ended before every destroy; its per-frame calls run on the GL thread and
  never take the lock, which destroy holds while it waits on that thread. Any other blocking native
  call on main is still a violation.
  Exception: Application.onCreate reads and parses the trusted emulator definitions and save
  rules on main (CustomEmulatorRepository.publishTrustedAtStartup). Every registry read in every
  component assumes them, and Android creates no activity, service or receiver until onCreate
  returns, so this is the one point that orders the load before all readers. It reads only the
  two files of TrustedFile, each from the bundled asset or the downloaded copy in filesDir, and
  parses each once; the user's files on shared storage still load on IO through reload(). Adding
  any other read to that startup call is a violation.

## Feature completeness (what "done" means)

Every user-facing feature, no exceptions unless justified in review:
1. Dual-modality input: touch via clickableNoFocus AND gamepad via
   InputHandler with ViewModel-owned focus index. One modality = incomplete.
2. Dual-screen parity considered (built OR explicitly deferred with reason).
   Where a shared component already exists, parity means rendering it on the
   other surface. Hiding the entry point instead is a ghost setting, not a
   deferral; a capability flag is legitimate only when it names what the surface
   cannot host.
3. TV/AspectRatioClass behavior (TV has no touch): every action needs a
   controller mapping and/or a navigable menu path, never touch alone
   (e.g. favorites: gamepad button + game-details action + library menu).
4. Sound feedback wired (InputDispatcher defaults or explicit override).
5. Dimensions/colors from tokens (tokens.json -> generated), never literals.
6. Footer hints follow control-is-the-guide (non-obvious hints only).
7. Empty/error/loading states exist.
8. On-device verification for anything the completeness matrix touches.

## Fragile zones (elevated bar)

- Save sync (data/sync/, save repositories): incredibly complex; every door
  into it (pre-launch negotiation, session-end archiving, reconcile) requires
  live-data proof - GET /api/saves, negotiate no_op twice. Code-reading is
  never sufficient evidence of correctness here.
- Hardcore/RA compliance: strict by intent; the ra-compliance skill is the
  authority; do not loosen rules as a side effect of other work.
- Native red zone: libretrodroid/ (C++/JNI/GLRetroView/rcheevos bridge) is
  maintainer-locked; do not modify without maintainer discussion.
- Maintainer domains (not open without prior discussion): social, netplay,
  music/BGM. Releases are maintainer-only, and so are release builds, signing
  config, applicationId and the version fields.

## Handling user data that looks wrong

- Recovery before rejection. For a malformed archive, an unexpected layout, a
  stale or mis-keyed row: the order is repair, then ignore, then discard.
  Discarding needs a stated reason repair is impossible, not merely harder, and
  a choice between "accept it" and "throw it out" is not a complete set of
  options until you have established whether the data can be placed correctly
  from what is already known. The legitimate exception is data that identifies
  nothing - if it cannot be distinguished from another game's or another user's,
  refusing is correct. The boundary: "no mapping exists" is a finding, "I did
  not want to write the mapping" is not.
- A guard added to one path is unfinished. When adding a validation, a gate, or
  a repair, enumerate every other path reaching the same mutation and state
  which are covered and which are not. A check on the download path that the
  cache-restore path lacks is a half-built guard, and the uncovered path is
  where the damage lands.

## Upstream mandate

libretro / RetroArch / core / RetroAchievements identifiers and semantics
(core ids, option tokens, save formats, memory maps, hardcore rules) are
verified against upstream sources (libretro docs, core repos, RetroArch
source, vendored rcheevos) - NEVER inferred or analogized. Some in-repo maps
are deliberately upstream-exact (RetroArch core display names for on-disk
folder resolution); "tidying" them breaks resolution.

## Structural index (start here, don't crawl)

- Platform/emulator registries: Glob app/src/main/**/*Registry*.kt (14 today;
  the platform-support skill lists roles). Always scope to app/src/main - an
  unscoped glob picks up worktrees and build output. Core three:
  PlatformDefinitions, EmulatorRegistry, LibretroCoreRegistry - PlatformDefinitions
  does NOT match the glob, so finding 14 is not finding everything.
- Built-in emulator definitions live in app/src/main/assets/emulators.jsonc: identity,
  launch, matching and BIOS. Kotlin keeps only the defs of the built-in libretro host and
  RetroArch (retroarch, _64, _32). Where saves and states live is in
  app/src/main/assets/save-rules.jsonc, keyed by emulator id, with the Sigil layout
  folders, libretro core folders and per-platform core layouts; Kotlin keeps only the
  built-in host's own save folders. A fact goes in the file, a procedure stays in Kotlin
  or Sigil. Built-in emulators never carry `saves` or `states` inline; user files do.
  Installed apps fetch both assets from main daily, so merging one ships it. A change
  that makes an older app read an asset differently sets that file's schemaVersion to the
  release that ships the change; adding an entry with existing fields does not.
  EmulatorRegistrySnapshotTest and SaveRulesSnapshotTest pin every answer against
  app/src/test/resources/emulator-registry-golden.txt and save-rules-golden.txt; a change
  to either asset re-records both goldens (ARGOSY_RECORD_GOLDEN=1) and the diff is
  reviewed line by line. docs/custom-emulators.md has the user format and docs/save-rules.md
  the save rules format.
- One emulator resolver: EmulatorResolver.resolveEmulatorForGame. GameLauncher
  launches with its def and save sync reads its package; never add a second
  precedence chain beside it.
- Custom emulators: EmulatorRegistry, SavePathRegistry, StatePathRegistry and the
  Sigil layouts also read CustomEmulatorOverlays, built from the user's JSON files in
  Argosy/emulators/ (data/emulator/definitions/, docs/custom-emulators.md). That user tier
  can only add `custom-` emulators; UserTierRules refuses anything a built-in owns, and
  built-ins are always consulted first. Adding a built-in id, save key or package can
  therefore turn a user's working file into a "not needed" error, which is the intended
  hand-over (EmulatorDefinitionLoaderTest pins it). The custom-emulator schema in
  docs/custom-emulator.schema.json moves with the loader (CustomEmulatorSchemaTest).
- Sync engines: SyncCoordinator (negotiate/reconcile), SaveSyncOrchestrator
  (discovery/preamble), SaveSyncRepository facade + services.
- Save id -> on-disk path, per platform: docs/save-id-to-path.md. Read it
  before touching a save handler; the id-to-path rules are upstream-exact and
  a changed archive shape invalidates every save already on a server.
- Input: InputDispatcher + per-screen InputHandler; index wrap via .mod().
  No Compose focus for navigation or selection - focusable() appears nowhere
  except the root key sinks, one per rendered surface: ArgosyApp for the control
  surface, the presentation branch of ArgosyActivity and of
  SecondaryHomeActivity, and AppScreenActivity on the app-target display. Both
  activities render either ArgosyApp or
  PresentationSlotContent, so both need a sink on the presentation side. A
  surface rendered without one leaves its window with nothing focusable, and
  Android ANRs the activity with "does not have a focused window" the moment
  input is dispatched there. The legitimate exceptions are
  those sinks and FocusRequester for soft-keyboard text entry; either becomes a
  violation the
  moment focus decides what is selected rather than what is typed into.
- Tokens: design-system-docs/tokens.json -> scripts/gen-tokens.mjs ->
  ui/theme/generated/*.
- File access: FileAccessLayer + Manage Storage permission. A user-granted
  persisted SAF tree is deliberately never depended on (it assumes no Manage
  Storage and forecloses the permissive-device workaround); do not add one.
  DocumentsContract with manage=true IS used, as a FileAccessLayer fallback tier
  via ManagedStorageAccessor, because Android 11+ refuses direct File I/O to
  Android/data even with Manage Storage held. Unreadable is not absent.
- Session layer: PlaySessionTracker + GameSessionService (all emulators,
  persistent app layer).

## Routing (touching X -> read Y first)

- Any new feature request -> the investigate skill (scoped plan before code).
- Generic skills (planning:investigate, design:design-direction, design:ui-smells,
  review:security-audit, writing:plain-prose and the rest) come from the
  rommapp-skills marketplace (rommapp/agent-skills) that .claude/settings.json
  registers. Install once per checkout:
  `for p in review writing design planning; do claude plugin install "$p@rommapp-skills" --scope project; done`.
  The local investigate and ui-design-direction skills are Argosy's overlays on them.
- Coupled-change axes -> .claude/skills/investigate/coupling-map.md.
- Writing any code -> code-quality skill. Settings/modals -> menu-patterns.
- Dimensions/colors -> design-tokens. Dual-screen -> dual-screen skill.
- Controller and device icons (ic_pad_*) -> icon-design skill; the SVG sources are the truth.
- Any screen or component of the UI overhaul -> the ui-overhaul skill (the
  design contract; it wins over menu-patterns and ui-design-direction on a
  rebuilt screen).
- Any user-facing text -> the label-vs-token law above, CONTRIBUTING.md AS-7/AS-8.
- Platforms/emulators/cores -> platform-support. RA -> ra-compliance.
- Contributor expectations, smells, PR evidence -> CONTRIBUTING.md.
- Before opening a PR -> run `scripts/review.sh --pr-body <file>` and fix every
  blocking finding. `gh pr create` and the PR's Takt summary check refuse a
  head commit without an APPROVE summary. Never bypass the gate to get past a
  finding you have not fixed; a `Takt-ack:` trailer (plus `ARGOSY_SKIP_TAKT=1`
  for `gh pr create`) is for a reviewed false positive, and the trailer states
  what was checked.
