# Practice bot: backends, hands and testing

The practice bot (`/practice`) is an NPC that fights its owner in a private arena. It has two
interchangeable bodies, a configurable hand/kit layout, and optional Citizens, LoginCore and
PacketEvents integrations.

## 1. Backend selection

`bot-defaults.bot-backend` in `practice/config.yml` (or `plugins/pvp-core/practice/config.yml`)
accepts `auto`, `citizens` or `mannequin`:

- `auto` picks Citizens when it is installed, enabled and the server is supported; otherwise Mannequin.
- Citizens is eligible only when the server is in Citizens' supported range (`26.3`..`26.4`) **and**
  in PvPCore's own supported range (`VersionSupport`: `1.21.11`..`26.4`). The intersection applies.
- Mannequin is the fallback on `1.21.11`, and whenever Citizens is absent or disabled.
- The decision is lazy: it runs on first use (not at startup), and is logged once with its reason.

## 2. Gate

The backend is chosen in three steps, so no Citizens class is touched before the decision:

1. `CitizensGate` - runtime presence/version check using only Bukkit plugin metadata (no Citizens types).
2. `BotBackendSelector` - pure decision (requested backend, server version, present, enabled).
3. `LazyBotBridge` - resolves the real bridge on first use and caches it.

Citizens classes load only in the CITIZENS branch. Missing or incompatible integrations fail closed:
they report as disabled and never behave as active.

## 3. Citizens + LoginCore + PacketEvents interplay

- LoginCore: `PracticeModule.markPracticeBot` writes the entity metadata
  `pvpcore_practice_bot`, which LoginCore's pre-auth restriction listener checks to exempt practice
  bots. Citizens recreates NPC entities (respawn, chunk load), so the metadata must exist on every
  recreated entity; the spawn/rebind paths re-apply it.
- PacketEvents: the Citizens NPC's own connection drops the vanilla hurt animation, so the plugin
  relays `WrapperPlayServerHurtAnimation` to the bot's owner. A blocked hit has zero final damage and
  is not flashed. Both integrations are optional and fail closed.

## 4. Test and capture procedure

Reference: `C:\Projects\GLOBAL_TEST_SERVER.md:101`.

1. Deploy to the local test server: from `C:\Tools\global-test-server-26.3`, run
   `.\TestServer.ps1 deploy pvp-core` (build, copy the shaded jar, full restart - never `plugman reload`).
2. Craftwire: `list_instances` then `server_info` for `global-test-server-26.3`
   (hub `http://127.0.0.1:7777`). Assert on the live server, not just the restart log.
3. Visual capture needs a hidden client - bots cannot take screenshots. Use
   `client_process start`, join as the capture identity `AgentView`
   (`9f405998-7c7d-33c3-9633-da8ed65bc604`), `record start`, hit the bot once, `record stop`.
   Read client state with `client_eval` (e.g. the bot entity's `hurtTime`).
4. Hurt-flash A/B: with the relay sink active vs `manager.setHurtFlashSink(null)`; an unblocked hit
   should show `hurtTime == 10` only with the relay, a blocked hit `0`.

## 5. Known limitations

- The hurt-animation relay yaw is visually inert for a remote bot; issue #175 stays open until the
  rendered flash is recorded.
- Spawn immunity is 20 ticks and cancels owner hits too, not only other players'.
- The Citizens regen pin holds food at 17 with saturation 0 on every tick: vanilla natural regen needs
  food >= 18, so it stays off and the plugin's 80-tick heal is the only regen source; 17 is above the
  food-0 starvation branch.
- The Citizens API is pinned to `citizensapi-2.0.45-20261209.024542-1` (a pinned SNAPSHOT build); the
  verified runtime plugin is Citizens `2.0.45-b4282`.
- One bot per player.
- Spear (charged weapon) verification is pending on 26.4; 26.3 has no `SPEAR` material.
- Pre-existing BetterModel/WorldGuard `NullPointerException` traces on eval-driven damage events are
  third-party and not fixed here; see `docs/reports/2026-12-15-citizens-practice-bot-smoke.md`.

## 6. Hand configuration summary

`bot-defaults.totem-hand`, `shield-hand` and `double-totem`:

- `auto` keeps the kit's hand; `mainhand`/`offhand` force that hand.
- The shield wins a contested hand (shield and totem requested in the same hand).
- `double-totem: true` (with auto totem) forces the shield hand off and equips totems in both hands.
- Hands only apply when the matching auto option is on (`auto-totem` for totems, `auto-shield` for the shield).
