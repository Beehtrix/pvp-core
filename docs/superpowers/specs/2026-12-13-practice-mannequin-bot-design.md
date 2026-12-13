# Practice bot on native Mannequin - design

Date: 2026-12-13
Status: draft for owner approval
Related: `docs/reports/2026-12-13-practice-smoke-test.md`

## Intent and why

The practice bot is currently a fake NMS `ServerPlayer` (`BotNmsBridge`). Two problems:

1. **It masquerades as a real player.** It is added to the `PlayerList`, appears in
   `Bukkit.getOnlinePlayers()`, and every player-oriented plugin treats it as one. On the test
   server this was directly observed: BetterModel tried to load `PracticeBot`'s data, and
   LoginCore saw it as a player. Auth and chat plugins react the same way in production.
2. **Its combat pipeline is broken.** The smoke test showed the bot cannot be damaged at all
   (`damage(5)` is a no-op, sword hits do nothing, velocity stays zero), never blocks with a
   shield, and starts with an empty inventory. Knockback, totem pops and shield-stun drills are
   therefore impossible.

The owner wants a bot that is a real fightable opponent without being a player. Paper's native
`Mannequin` entity fits: it is a `LivingEntity` (an Avatar), not a `Player`, so it never joins
the player list or fires join/quit events, while it keeps the vanilla damage, armor, shield,
knockback and totem pipeline.

## Verified facts (spike on the global test server, 26.3)

Spawned `org.bukkit.entity.Mannequin` in a ticking chunk:

- `w.spawn(loc, Mannequin.class)` works; it is a `LivingEntity`, not a `Player`, and is absent
  from `Bukkit.getOnlinePlayers()`.
- It takes damage: health 20 -> 15 after `damage(5)`.
- It takes knockback: `damage(5, player)` produced velocity `(0.35, 0, 0.2)`, length 0.4.
- It ticks natively: falls under gravity when the chunk is active; `setImmovable(false)` and
  `setGravity(false)` behave as expected.
- Shield blocking works: `startUsingItem(OFF_HAND)` + `setActiveItemRemainingTime(1)` makes the
  NMS handle report blocking, and a subsequent `damage(5, player)` dealt **0** damage.
- Totem resurrection works: lethal damage with a totem in the offhand left health at 1 and
  consumed the totem.
- Caveat: `LivingEntity#isBlocking` does not exist on the Bukkit `Mannequin` interface (nor in
  paper-api 1.21.11); the spike read the block state from the NMS handle. The design instead has
  the bot track its own blocking state from its raise/lower transitions (see Decisions). The
  use-item remaining time starts at 72000 and must be nudged so used-ticks >= block delay
  (`SHIELD_BLOCK_DELAY_TICKS = 5`; see Shield and stun) for blocking to engage.

## Goals

- The bot is not a `Player`: absent from the player list, no join/quit events, no playerdata,
  no interaction with auth/chat plugins.
- The bot takes melee/explosion damage with vanilla armor math, gets knockback, blocks with a
  shield, pops totems, regears and regens.
- Existing practice features keep working: sessions, void arena, GUI (main / kit / inventory
  editor), ping simulation (when PacketEvents is present), reset arena, leave.
- PacketEvents stays an optional integration; practice works without it.
- Compiles against the 1.21.11 API floor and runs on 1.21.11-26.4.
- `BotSettings` and `RegearMode` config surface is unchanged by this design; regear/regen
  behavior is ported as-is (sole exception: the regen mechanism change in Decisions 6, which
  keeps the same `naturalRegen` key/behaviour), and drill presets/telemetry remain separate work.

## Non-goals

- Offensive bot AI.
- The drill presets / telemetry / expanded config from the architecture review (separate work;
  this design only keeps the config surface compatible).
- Changes to pocket-dimension generation.
- A configurable skin option (deferred follow-up; see Decisions) and a configurable starter kit
  (deferred; the starter kit is hardcoded in this change).

## Anti-goals

- A bot that is invisible to the combat pipeline (a pure packet entity) - it would technically
  satisfy "not a player" but could not be fought.
- Making PacketEvents mandatory to summon a bot.

## Constraints

- `PvPCoreModule` lifecycle and `PracticeManager` session/bot registry stay the seams.
- `KitManager` remains the only public kits seam; the bot's reserve inventory must be fed from
  kit contents without exposing kits internals.
- The arena journal, owner authorization in `PracticeListener`, and per-owner visibility must
  keep working.
- Server thread only for bot state, as today.

## Approaches considered

| Approach | Verdict |
| --- | --- |
| **A. Keep the NMS fake `ServerPlayer`, fix invulnerability/shield/kits, add bot metadata** | Least churn, but the bot stays a player to every plugin that doesn't check metadata (auth, chat). Does not solve the owner's main complaint. |
| **B. Paper-native `Mannequin` entity** | Chosen. Not a player, native combat pipeline, verified in the spike. Trade-offs: only 6 equipment slots (no 41-slot inventory), no `HumanEntity` cooldown API. |
| **C. Pure PacketEvents virtual player** | Rejected: no server entity means no native damage, armor, knockback or explosion pipeline; would require reimplementing vanilla combat and would make PacketEvents mandatory. |

The owner picked **B**.

## Design

### Entity layer

- Replace `BotNmsBridge` + `NmsClassResolver` with a `MannequinBotBridge` (same role: spawn,
  remove, equipment sync, shield use, head rotation) that owns a real `Mannequin` instead of an
  NMS handle.
- Spawn in the session's arena: `world.spawn(location, Mannequin.class, ...)` with
  `setPersistent(false)`, `setVisibleByDefault(false)` plus per-owner visibility
  (`Player#showEntity`), `setDescription(null)`, a fixed default profile (see Decisions - no skin
  config, no async profile fetching), and `setImmovable(!settings.isKnockbackEnabled())`.
- Set equipment drop chances to 0 on spawn, so a dying bot's gear does not scatter.
- `PracticeBot` holds the `Mannequin` (no `Player`). Identity stays `uuidFor(owner, slot)`-style
  so GUIs and session bookkeeping keep one stable id.

### Inventory model

- `EntityEquipment` (head, chest, legs, feet, main hand, off hand) holds the visible loadout.
- The reserve holds the other 36 slots; equipment + reserve together present the 41-slot
  template in the editor GUI. Equipment slots are never also stored in the reserve (no
  double-counting): the 6 equipment slots and the 36 reserve slots are disjoint.
- `BotInventoryMapping` maps a kit's 41-slot template onto equipment + reserve.
- **Totem refill & sync.** `EntityResurrectEvent#getHand()` gives the slot that popped
  (`HAND` or `OFF_HAND`); refill that same hand from the reserve. The consumed totem is
  already removed from equipment by vanilla, so the reserve decrements exactly once per
  refill pull - the popped slot is filled from the reserve, never decremented twice.
- **Editor GUI click guards.** Carry over the existing `BotInventoryEditorGui` +
  `GuiGuard.editable` guards and ensure these are cancelled so template edits cannot
  duplicate/consume real items: `MOVE_TO_OTHER_INVENTORY` (shift-click into the screen,
  and the editor's own `MOVE_TO_OTHER_INVENTORY`/`HOTBAR_SWAP`/`SWAP_OFFHAND` cancels on
  template slots), `NUMBER_KEY`/`HOTBAR_SWAP` hotbar swap, `HOTBAR_MOVE_AND_READD`, and
  `COLLECT_TO_CURSOR` (double-click collect-to-cursor, already cancelled by
  `GuiGuard.editable`). All template-slot clicks are cancelled and only clone into the
  template, as today; nothing ever moves between template and real inventory.
- Summon seeds a hardcoded starter kit (in code, not config) when the player has not picked a
  kit: full netherite armor, netherite sword in main hand, shield in offhand, 2 totems in reserve,
  bow + 16 arrows, 4 splash potions, 8 golden apples, 4 ender pearls. Making it configurable is
  deferred.

### Shield and stun

Trigger/timing, matching current `PracticeListener.onBotDamage` detection (verified):
damager is a `Player` whose main-hand item is tagged `Tag.ITEMS_AXES`, and the victim
today is checked via `victim.isBlocking()`.

- **Stun trigger.** Damager is a `Player` whose main-hand item is in `Tag.ITEMS_AXES`
  **and** the bot's tracked blocking state is true at event time -> stun: lower the
  shield (`clearActiveItem()`) and set
  `shieldDisabledUntilTick = now + shieldCooldownSeconds * 20`.
- **While stunned.** Hits landing while `tick < shieldDisabledUntilTick`: tracked
  blocking state is false, so vanilla damage applies normally. Further axe hits while
  already stunned do **not** extend/refresh the cooldown (fixed from the first stun);
  the raise is simply suppressed until `shieldDisabledUntilTick`.
- **Ping scope.** Ping-ms does not gate shield raise/lower/stun recovery server-side;
  it only affects `BotPingPacketListener` packet delay and the totem-refill delay (as
  today, via `BotReactionScheduler.delayTicks(pingMs)` in `onTotemPop`). Shield
  raise/lower, stun set and recovery are server-tick logic on the server thread only.
- The bot raises the shield with `startUsingItem(OFF_HAND)` and lowers it with
  `clearActiveItem()`. Because there is no `HumanEntity#setCooldown` on a mannequin,
  the bot tracks `shieldDisabledUntilTick` itself (today's fake-player code also calls
  `Player#setCooldown(SHIELD, ticks)`; that does not apply to a mannequin).
- `LivingEntity.isBlocking()` is absent at the 1.21.11 floor, so the bot tracks its own
  blocking state from its raise/lower transitions and uses that (not an API call) for
  axe-stun checks.
- **Nudge exactness.** The spike verified `setActiveItemRemainingTime(1)` engages
  blocking immediately (`handle.isBlocking()` true, 0 damage taken), while current
  fake-player code subtracts 5 from 72000 (`Math.max(0, remaining - 5)` in
  `PracticeBot.tick`, once per raise, 5 ticks in) which never reaches the block delay.
  Spec: on raise, nudge remaining time so used-ticks >= block delay (5), using a named
  constant `SHIELD_BLOCK_DELAY_TICKS = 5`. Remaining-time semantics: the use-item
  remaining time counts down from its total; lowering it to
  `total - SHIELD_BLOCK_DELAY_TICKS` (or below) makes elapsed use >= block delay so
  blocking engages. The live smoke test must confirm blocking sustains over multiple
  ticks with the chosen value; if the use-item expires, re-nudge per tick while raised
  (do not re-call `startUsingItem` per tick - that restarts the block-delay timer).

### Combat and session behavior

- **Damage authorization (the rule).** Damage events now target a `LivingEntity`.
  `PracticeListener` unwraps projectile shooters (a `Projectile` damager resolves to its
  shooter), then allows the damage only under the pragmatic attribution rule below.
  (Today `onBotDamage` - default priority, `ignoreCancelled = true` - requires the
  damager to be the owner `Player` directly: no projectile unwrapping, crystals/TNT/
  anchors currently cancelled; `onBotDeath` is likewise default priority. So the
  projectile/explosion handling is new behavior to implement, not keep.)
  - **Pragmatic attribution rule.** The pocket arena is a per-owner slot (2048 grid
    spacing by default, `void-world.grid-spacing`; owner teleported in alone), so
    attribution = damager/shooter is the session owner, **OR** the explosive entity
    (`EnderCrystal`/`TNTPrimed`) is inside the owner's arena bounds
    (`PocketDimensionManager.isWithinArenaBounds(PracticeSession, Location)` - verified
    exact name/signature), **OR** cause is `BLOCK_EXPLOSION` with the damage location
    inside the owner's arena bounds. Damage from any other player or unattributed
    source outside these conditions is cancelled. No new crystal-placement/ownership
    tracking system in this change: none exists per-session in practice today
    (`fastercrystals.CrystalTracker` tracks live crystal entity ids for placement
    packets, not practice-session ownership; `PracticeBot` only spots nearby
    crystals/TNT for facing).
  - **Flaw avoided.** A blanket `BLOCK_EXPLOSION` allow (cause alone, no owning-session/
    bounds attribution) is not the rule; the session+bounds conditions above are required.
  - **Smoke-test verification of event shapes (required).** Verify the actual
    event/damager shapes before claiming coverage: crystal damage
    (`EntityDamageByEntityEvent`, damager = `EnderCrystal`), primed TNT (damager =
    `TNTPrimed`, source via `getSource()`), respawn-anchor explosion (cause
    `BLOCK_EXPLOSION`; confirm whether an `EntityDamageByEntityEvent` with a player
    damager exists or only `EntityDamageEvent`). The listener must handle **both**
    `EntityDamageByEntityEvent` and plain `EntityDamageEvent` so anchor/crystal PvP
    is not cancelled.
- **Interaction handling.** `PracticeListener` cancels `PlayerInteractEntityEvent` and
  `PlayerInteractAtEntityEvent` targeting the bot's mannequin (no vanilla interaction
  is needed; the owner interacts via GUI), preventing armor-stand-style
  manipulation/leaks. Neither event is handled anywhere in practice today (verified:
  no matches in the practice feature). No special handling is needed for third-party
  stat/combat plugins: the victim is not a `Player`, so player-scoped events simply
  do not fire - that isolation is the point.
- **Bot death.** `PlayerDeathEvent` no longer applies to a mannequin; `EntityDeathEvent` is the
  hook. On death the session continues: respawn a fresh `Mannequin` with the same stable
  identity (`uuidFor(owner, slot)`) via a scheduled task, mirroring today's
  `PracticeManager.respawnBot` (atomic `beginRespawn` guard collapsing a burst of lethal events
  into one respawn, remove old bot, respawn next tick only if the session is still the same).
  Equipment drop chances are 0 (see Entity layer), so gear does not scatter. Regear-mode
  `ON_DEATH` re-applies the kit on respawn (today `BotDecisions.shouldRegear` returns false for
  `ON_DEATH` in tick because "the death path owns it" - that stays the split).
- **Natural regen.** A mannequin has no food level, so food pinning (`BotDecisions.foodLevel`:
  20 vs 17, applied per-tick today) is replaced by periodic healing in the tick controller:
  while `naturalRegen` is enabled, heal 1 HP every 4 seconds up to max health; while disabled,
  no passive healing. The `BotSettings.naturalRegen` config key keeps its name but changes
  mechanism.
- Regear (other modes), facing and the existing per-tick controller stay in `PracticeBot.tick()`.
- Ping simulation (`BotPingPacketListener`) stays as is: it delays entity packets to the owner
  and degrades to reaction-only latency without PacketEvents.

### Cleanup

- Remove `BotNmsBridge`, `NmsClassResolver`, and the fake-player workarounds
  (`setInvulnerable` clearing, use-item nudging for fake players, metadata intended for other
  plugins).
- `PracticeModule` no longer resolves an NMS bridge; availability depends only on config.

## Decisions from builder check

1. **Bot death** - respawn as a fresh mannequin with the same stable identity via a scheduled
   task, session continues (mirrors current `respawnBot`); equipment drop chances 0; regear-mode
   `ON_DEATH` re-applies the kit on respawn; `EntityDeathEvent` is the hook, not
   `PlayerDeathEvent`. See Combat and session behavior.
2. **Damage authorization** - projectile shooter unwrapping; pragmatic attribution (owner
   as damager/shooter, OR explosive entity inside the owner's arena bounds, OR
   `BLOCK_EXPLOSION` with damage location inside the owner's arena bounds) is allowed; all
   other players/sources cancelled; both `EntityDamageByEntityEvent` and
   `EntityDamageEvent` handled. No per-session crystal/TNT ownership tracking. See Combat
   and session behavior.
3. **Shield/stun, totem refill, interaction** - axe (`Tag.ITEMS_AXES`, main hand) + tracked
   blocking -> `clearActiveItem()` + fixed `shieldDisabledUntilTick` (no refresh while
   stunned, ping does not gate it); refill the `EntityResurrectEvent#getHand()` slot from
   the disjoint 36-slot reserve; cancel `PlayerInteractEntityEvent`/
   `PlayerInteractAtEntityEvent` on the mannequin. See Shield and stun, Inventory model,
   and Combat and session behavior.
4. **Skin (builder call, owner may veto)** - no new config key in this change, no async profile
   fetching. Verified current behavior: `BotNmsBridge.spawn` builds the `GameProfile` as
   `new GameProfile(uuidFor(owner, slot), truncate(config.botName(), 16))` - a fixed uuid/name
   profile with **no** texture/skin properties and no owner-skin derivation. So the mannequin
   keeps a fixed default profile (same uuid + configured `bot-defaults.name`, default
   `PracticeBot`, no skin textures). A configurable skin option is a deferred follow-up
   (Non-goals).
5. **Starter kit (builder call)** - hardcoded minimal loadout in code (not config) when no kit
   has been picked: full netherite armor, netherite sword in main hand, shield in offhand,
   2 totems in reserve, bow + 16 arrows, 4 splash potions, 8 golden apples, 4 ender pearls.
   Making it configurable is deferred.
6. **Natural regen (builder call)** - mannequins have no food level, so replace food pinning
   with periodic healing in the tick controller (1 HP every 4 seconds up to max health while
   enabled, none while disabled). The config key keeps its name but changes mechanism.
7. **API floor (verified)** - `Mannequin`, `setProfile`, `setDescription`, `setImmovable`,
   `getEquipment`, `startUsingItem`, `clearActiveItem` and active-item access are present in
   paper-api 1.21.11 (javap) - no `VersionSupport` guard needed for these. `LivingEntity.isBlocking()`
   is absent at the floor, so the bot tracks its own blocking state from its raise/lower
   transitions.

## Starter-code disposition

The `MannequinBotController`/`PracticeDamageAuth` starter snippets were reviewed as
reference only: implementation stays inside existing `PracticeBot` + bridge +
`PracticeListener` (no new parallel controller class), with the two corrections above -
shield nudge exactness (use `SHIELD_BLOCK_DELAY_TICKS = 5` semantics, not subtract-5-from-
72000) and explosion attribution bounds/session conditions (not a blanket
`BLOCK_EXPLOSION` allow). Snippets are not reproduced in this doc.

## Left to the builder

- Decide the reserve-array representation and the equipment-sync cadence.
- Decide how the GUI's inventory editor edits the reserve array + equipment.
- Unit tests: kit mapping (armor order, offhand), shield raise/lower state machine, regear
  thresholds - MockBukkit where possible.
- Live smoke test: blocking sustained over multiple ticks with the chosen
  `SHIELD_BLOCK_DELAY_TICKS` nudge (re-nudge per tick if the use-item expires),
  totem/knockback, the crystal/TNT/respawn-anchor event shapes in Combat and session
  behavior, plus verify right-click/interaction behaviour of the mannequin (use-item
  engagement, `PlayerInteractEntityEvent`/`PlayerInteractAtEntityEvent` cancellation, and
  that owner interactions do not leak to other players).
