# Config refactor plan

State of the managed-config migration. Update this file when a batch lands or an item
is resolved, so chat-only commitments do not get lost.

## Completed batches

| Batch | Scope | Commit |
|---|---|---|
| 1 | Safe writers (`SafeYaml`, `YamlTransaction`), profile transaction | `a8b4c78` |
| 2 | Static kit state removed (`KitSlots`, `ItemFilter.whitelist`) | `902c3fd` |
| 3a | `combat/config.yml` on the managed layer, comment-preserving writer | `8d01bc3` |
| 3b | `teleport/config.yml` | `ab21494` |
| 3c | `worldgen/config.yml`, migration 1->2, B16 legacy desert fallback removed | `dc6150d`, `bd390f0`, `5adccbb` |
| 3d | Root `config.yml`, `RootConfig`, `CoreConfig` delegate, B20 | `885a82b` |

3a and 3b live checks on the global test server passed 10/10 (2026-12-14).

## Step 4 (remaining files)

- `rtp.yml`: move off the Bukkit path in `RtpModule` and in the profile's
  random-teleport step onto the managed layer.
- `kits/config.yml`: split into 3e-1 (schema and migrations) and 3e-2 (switch readers,
  delete `KitsConfigLoader`, `ConfigMigrator`, `ConfigSchema`). 3e-2 moved rekit
  resolution to typed `KitsSettings.RekitMappings` and removed `RekitKitResolver`.
- Delete `ConfigUpdater` and `CoreConfigLoader` once their callers are gone.
- Versioned migrations and `.bak` pruning for every managed file.
- `kits/config.yml` publickits decision (3e-1): the managed path keeps the template merge, so
  bundled public kit definitions are re-added on upgrade. The old upgrade replaced the whole
  section with the user's copy and silently dropped them. Cost: a kit deleted on purpose comes
  back after an upgrade. 3e-2's loader (which sees the before/after trees) should log each
  re-added id at info level; a migration cannot, since steps are version-pinned and never read
  the live template.

## Step 5

Transactional reload: build the full config set before swapping any of it in, so a
failed load never leaves a half-applied configuration.

## Step 6

Defaults in one source, validation tests, build guard. Items:

- B13.
- B20 follow-up.
- B21: `Lang` returns the key verbatim when a message is missing.
- Worldgen: clamp-versus-default-on-range inconsistency between keys.
- Mechanic settings still read through `getConfig()` directly: clumps,
  custompearlvelocity, legacyprojectiles, nospread.
- Regear and kit-room config fallbacks.
- `LegacyKitsImport` still reads raw YAML (pre-merge install path); migrate or retire
  once no pre-merge installs remain.
- Route migration diagnostics through the codec warning channel (one logging path).

## Deferred

- B12 (toggle-surface unification) as its own batch.

## 3e-1 Gate 0 findings (open, before the 3e-1 spec)

- Managed `kits/config.yml` starts at version 3 (template and `ConfigMigrator.CURRENT_VERSION` agree).
- The v1-only move of messages to `messages.yml` cannot be a `ConfigMigration.Step` (a step only sees the kits node). It must stay a separate pre-step if it is kept.
- `legacyStorageType` is version-dependent (`postgres` maps to `sqlite` for v1 but `postgresql` for v2+), so the 1->2 / 2->3 split needs an explicit design; the old upgrade is one version-agnostic function.
- Validators: `ItemFilterRules`, `LocationRules` and `RekitKitResolver` throw; `CustomizeRules` only warns. Today `KitsConfigLoader` catches everything and makes kits unavailable, which the managed path must preserve.
- `CommentPreservingWriter` accepts the real kits template (no-op and one-key edits), including `{}` maps and dynamic keys; inline `{}` parents are expanded to block form on first add.

## Gate 5 queue

Run in one server session when the server is free:

- 3c: legacy worldgen file migrates on start; corrupt `enabled` on start and on reload;
  profile keeps comments in `worldgen/config.yml`.
- 3d: root file upgrade; corrupt toggle on start and on reload; `/pvp-core toggle`
  persists through the atomic write; profile mechanics block keeps comments.
- `kits/config.yml` comment-line count before and after a profile apply (byte-level
  evidence; the earlier "comments kept" claim is unconfirmed).
- Kits template bump on a real v1 file.
- `messages.yml` move live (the v1-only messages move, kept as a pre-step).
- Publickit re-add log line on a real upgrade.
- Drop-on-logout penalty behaviour with a logged-in player (LoginCore enforce mode).
