# Argosy architecture policy

Select for changes to ViewModels, delegates, repositories, use cases, models or Compose state.
Sources: `AGENTS.md`, `docs/rules/app-wide.md`. All rules are blocking.

## Layers

- Dependencies point inward: `ui/` -> `domain/` -> `data/`. A `ui/` type imported into `domain/` or
  `data/` is REJECT.
- A new `android.*` import in `domain/`, or any Compose import (`Color`, `ImageVector`, `Icons`) in
  `data/` or `domain/`, is REJECT.
- `ui/` reaches data through repositories. Any DAO in `ui/` (import, alias, wildcard, fully
  qualified constructor parameter, another ViewModel's DAO field) is REJECT. A new DAO method the UI
  needs is exposed through a repository.

## Compose stability

- `app/compose_stability_config.conf` declares `data.model.**`, `data.local.entity.**`,
  `domain.model.**`, the whole of `ui.**` and a few classes by name stable. A `var`, or a collection
  mutated in place, in a state or model class there is REJECT. New UI state goes under `ui/`.
- A composable reading a plain `var` of a ViewModel or delegate is REJECT.

## State updates

- `_uiState.value = _uiState.value.copy(...)` is REJECT; use `update { }`.
- Writing back a state snapshot taken before a suspend call is REJECT.

## Composition cost

- A `.map`, `.filter`, `.sortedBy`, `.groupBy` or similar transform in a composable body, outside
  `remember(keys)` or `derivedStateOf`, is REJECT.

## Recovery and guards

Source: `docs/rules/app-wide.md` (The player's data).

- Code that meets malformed, unexpected or mis-keyed user data repairs it, then ignores it, and
  discards only with a stated reason repair is impossible. A discard branch without that reason is
  REJECT. Data that identifies nothing may be refused.
- A new validation, gate or repair on one path to a mutation covers every other path to the same
  mutation (download and cache restore, upload and local cache). A guard on one path only is
  REJECT; name the uncovered path.
- Code that forms paths or keys from a value handles the value having no mapping as a reported
  outcome, not a silent drop.

## Storage

- A persisted SAF tree grant (`OpenDocumentTree` plus `takePersistableUriPermission` for storage
  access) is REJECT; storage goes through `FileAccessLayer`.
- Treating an unreadable file as absent is REJECT.

## Play sessions

- Coming back to Argosy ends another emulator's session after 5 seconds and syncs its save. A game
  behind another app is kept for 5 minutes. A change keeps both.

## Device access

Source: `docs/rules/devices.md`.

- A feature that needs root or Android/data access reads what Argosy already found (`RootShell`,
  `PrivilegedAccess`). Looking for `su` or a vendor service itself, or deciding from the brand or model,
  is REJECT.
- A permission prompt for something root can do, shown on a device with root, is REJECT.
- A feature that takes over part of the device checks `SecondaryHomeComponent.isDefaultHome` and undoes
  what it did when Argosy stops being the home app.
