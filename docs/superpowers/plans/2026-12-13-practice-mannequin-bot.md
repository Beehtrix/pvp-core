# Practice Bot on Mannequin Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the fake NMS `ServerPlayer` practice bot with a native Paper `Mannequin` so the bot fights through the vanilla damage/knockback/shield/totem pipeline without ever appearing as a `Player`.

**Architecture:** `MannequinBotBridge` owns spawn/remove/visibility/shield-use/head-rotation for a real `Mannequin`; `PracticeBot` holds the mannequin plus a disjoint reserve inventory and tracked shield/regen/totem state; `PracticeListener` authorizes damage by pragmatic attribution and handles resurrect/death/interaction. `PracticeManager`/`PracticeSession`/`PvPCoreModule` lifecycle seams and the `BotSettings` config surface are unchanged.

**Tech Stack:** Java 21 bytecode on JDK 25, Paper API 1.21.11 floor (1.21.11–26.4), JUnit 5 + MockBukkit, optional PacketEvents (ping delay only).

**Spec:** docs/superpowers/specs/2026-12-13-practice-mannequin-bot-design.md

## Global Constraints

- Compile against paper-api **1.21.11** floor; `options.release = 21` (Java 21 bytecode); runs 1.21.11–26.4. API version in plugin.yml stays `1.21.11`.
- PacketEvents is optional: practice must work fully without it (ping becomes reaction-only latency via `BotReactionScheduler`).
- `KitManager` remains the sole public kits seam; bot reserve is fed from kit template contents only, never kits internals.
- Server thread only for all bot state (spawn, tick, shield, regen, totem refill, respawn).
- UTF-8 source rule: edit/write tools only for `.java`/`.yml` under `src/`; never shell-write source.
- `SHIELD_BLOCK_DELAY_TICKS = 5`; spike-verified fact: `setActiveItemRemainingTime(1)` after `startUsingItem(OFF_HAND)` engages blocking immediately (0 damage taken).
- Starter kit is hardcoded in code (not config): netherite armor set, netherite sword main hand, shield offhand, 2 totems in reserve, bow + 16 arrows, 4 splash potions, 8 golden apples, 4 ender pearls.
- Natural regen: 1 HP per 4 s (80 ticks) up to max health while `naturalRegen` enabled; none while disabled. Config key name unchanged.
- Spec arithmetic correction (pinned here): 6 equipment slots + 36 reserve slots = 42 ≠ 41-slot template. Disjointness wins: reserve is **35** slots = template slots 1–35; equipment main hand is template slot 0. Template reconstruction is therefore exact and double-count-free.

## Review Focus

1. Sustained shield blocking over multiple ticks after the nudge — the use-item may expire; re-nudge `setActiveItemRemainingTime(1)` per tick while raised, never re-call `startUsingItem` (restarts block-delay timer). Pinned in Task 2 + smoke in Task 6.
2. Respawn-anchor/explosion event shape (`EntityDamageByEntityEvent` vs plain `EntityDamageEvent`) silently cancelling anchor damage — listener must handle both. Pinned in Task 4 + smoke in Task 6.
3. Reserve/equipment double-counting or editor-GUI item duplication (shift-click, number-key, collect-to-cursor moving template items). Pinned in Tasks 1/5 + smoke in Task 6.
4. Bot death/respawn leaving stale entity-UUID mappings — listeners resolve by mannequin entity UUID, ping listener keys by wrapper `entityId()`; old mappings must be dropped on remove/respawn. Pinned in Task 3 + smoke in Task 6.
5. Practice working with PacketEvents absent — spawn/damage/shield/totem must not touch PacketEvents; bridge availability depends only on config. Pinned in Task 3 + smoke in Task 6.

## File Structure

Create:
- `src/main/java/org/pvpcore/features/practice/bot/MannequinBotBridge.java` — spawn/remove/visibility/shield nudge/head rotation for a real `Mannequin` (replaces `BotNmsBridge` role).
- `src/main/java/org/pvpcore/features/practice/bot/PracticeDamageAuth.java` — pure damage-attribution predicate (owner / explosive-in-bounds / block-explosion-in-bounds).
- `src/test/java/org/pvpcore/features/practice/bot/PracticeDamageAuthTest.java` — predicate unit tests.
- `src/test/java/org/pvpcore/features/practice/PracticeManagerBotMappingTest.java` — entity-UUID mapping register/unregister tests.
- `docs/reports/2026-12-13-practice-mannequin-smoke.md` — Task 6 smoke results.

Modify:
- `src/main/java/org/pvpcore/features/practice/gui/BotInventoryMapping.java` — template[41] ↔ equipment + reserve[35]; `starterKit()` factory; `isEmpty` helper. Legacy `applyKit(PlayerInventory, ItemStack[])` deleted after callers migrate.
- `src/main/java/org/pvpcore/features/practice/bot/PracticeBot.java` — holds `Mannequin` (was `Player` + NMS handle), reserve array, tracked blocking + `shieldDisabledUntilTick`, 80-tick regen, same-hand totem refill, `applyKit(ItemStack[])`.
- `src/main/java/org/pvpcore/features/practice/bot/BotDecisions.java` — reserve totem search, shield-stun/no-refresh and regen pure decisions; `foodLevel`/`totemSourceSlot(PlayerInventory)`/`totemGoesToOffhand` deleted.
- `src/main/java/org/pvpcore/features/practice/PracticeManager.java` — `MannequinBotBridge` type, `botByEntityUuid`/`isBotEntity`, summon seeds starter kit, respawn via new bridge.
- `src/main/java/org/pvpcore/features/practice/PracticeModule.java` — construct bridge without NMS resolver or `resolve()`; drop `BOT_METADATA`; `available()` depends only on config.
- `src/main/java/org/pvpcore/features/practice/PracticeListener.java` — damage auth (both damage event types, projectile unwrap), axe stun via tracked blocking, `EntityResurrectEvent` refill, `EntityDeathEvent` respawn, interact cancels; dead fake-player join/quit branches removed.
- `src/main/java/org/pvpcore/features/practice/gui/BotInventoryEditorGui.java` — save writes back via `bot.applyKit(template)`; `isForbiddenTemplateAction` guard incl. `HOTBAR_MOVE_AND_READD`/`COLLECT_TO_CURSOR`.
- `src/main/java/org/pvpcore/features/practice/gui/BotKitSelectorGui.java` — kit apply via `bot.applyKit(contents)` (line 118 caller).
- Tests: `BotInventoryMappingTest.java`, `BotDecisionsTest.java` (extend/replace), `PracticeBotIdentityTest.java` (constructor signature).

Delete:
- `src/main/java/org/pvpcore/features/practice/bot/BotNmsBridge.java` (621 lines; public surface replaced by `MannequinBotBridge`) and `src/main/java/org/pvpcore/features/practice/bot/NmsClassResolver.java`.
- `src/test/java/org/pvpcore/features/practice/bot/BotNmsBridgeSmokeTest.java`.

Verify no-change:
- `src/main/java/org/pvpcore/features/practice/bot/BotPingPacketListener.java` — keyed by `session.bot().entityId()`/`botId` int only (lines 75, 131–132), never by wrapper UUID; respawn changes `entityId()` and stale packets are dropped by the deliver guard. No edit unless Task 6 smoke shows otherwise.
- `BotFacing`, `BotReactionScheduler`, `PracticeSession`, `PocketDimensionManager.isWithinArenaBounds(PracticeSession, Location)` (line 173) — unchanged, consumed as-is.

---

### Task 1: Inventory mapping + starter kit (pure logic)

**Files:**
- Modify: `src/main/java/org/pvpcore/features/practice/gui/BotInventoryMapping.java` (whole file, 50 lines)
- Test: `src/test/java/org/pvpcore/features/practice/gui/BotInventoryMappingTest.java` (existing MockBukkit style)

**Interfaces:**
- Consumes: `BotSettings.MAIN_SLOTS=36`, `ARMOR_OFFSET=36`, `OFFHAND_SLOT=40`, `KIT_SLOTS=41` (template slots 0–35 main, 36 boots, 37 legs, 38 chest, 39 helmet, 40 offhand); `org.bukkit.inventory.EntityEquipment`.
- Produces:
  - `public static final int RESERVE_SLOTS = 35;` (template slots 1–35; slot 0 is equipment main hand)
  - `public static ItemStack[] reserveOf(ItemStack[] template41)` — clones of template[1..35] at reserve[0..34]; null/short template → all-null array.
  - `public static void applyToEquipment(EntityEquipment equipment, ItemStack[] template41)` — sets boots=36, leggings=37, chestplate=38, helmet=39, main hand=0, offhand=40 (clones; null-safe).
  - `public static ItemStack[] templateOf(ItemStack[] reserve35, EntityEquipment equipment)` — inverse of the above: slot 0 = equipment main hand, 1–35 = reserve, 36–39 = armor, 40 = offhand (clones).
  - `public static boolean isEmpty(ItemStack[] template41)` — true when every slot null/air.
  - `public static ItemStack[] starterKit()` — exact pinned contents: `[0]=NETHERITE_SWORD`, `[1]=BOW`, `[2]=ARROW×16`, `[3]=SPLASH_POTION×4`, `[4]=GOLDEN_APPLE×8`, `[5]=ENDER_PEARL×4`, `[9]=TOTEM_OF_UNDYING×2`, `[36]=NETHERITE_BOOTS`, `[37]=NETHERITE_LEGGINGS`, `[38]=NETHERITE_CHESTPLATE`, `[39]=NETHERITE_HELMET`, `[40]=SHIELD`, rest null.
  - `cloneOrNull(ItemStack)` retained. `applyKit(PlayerInventory,…)`/`fromPlayerInventory(PlayerInventory)` retained *in this task only* (callers migrate in Tasks 3/5; deleted in Task 3).

- [ ] **Step 1: Failing test** — add to `BotInventoryMappingTest` (MockBukkit player not needed for reserve/equipment paths that take `EntityEquipment`; use the mock player's equipment):
```java
@Test void starterKitHasExactPinnedContents() {
    ItemStack[] kit = BotInventoryMapping.starterKit();
    assertEquals(41, kit.length);
    assertEquals(Material.NETHERITE_SWORD, kit[0].getType());
    assertEquals(Material.SHIELD, kit[40].getType());
    assertEquals(Material.NETHERITE_HELMET, kit[39].getType());
    assertEquals(Material.NETHERITE_BOOTS, kit[36].getType());
    assertEquals(16, kit[2].getAmount());
    assertEquals(2, kit[9].getAmount());
    assertEquals(Material.TOTEM_OF_UNDYING, kit[9].getType());
    assertEquals(Material.SPLASH_POTION, kit[3].getType());
    assertNull(kit[6]);
}
@Test void reserveAndEquipmentAreDisjointAndRoundTrip() {
    Player p = server.addPlayer();
    ItemStack[] kit = BotInventoryMapping.starterKit();
    ItemStack[] reserve = BotInventoryMapping.reserveOf(kit);
    assertEquals(35, reserve.length);
    assertEquals(Material.BOW, reserve[0].getType()); // template slot 1
    BotInventoryMapping.applyToEquipment(p.getInventory(), kit);
    ItemStack[] back = BotInventoryMapping.templateOf(reserve, p.getInventory());
    assertEquals(Material.NETHERITE_SWORD, back[0].getType());
    assertEquals(Material.TOTEM_OF_UNDYING, back[9].getType());
    assertEquals(2, back[9].getAmount());
    assertEquals(Material.SHIELD, back[40].getType());
    // mutating reserve must not leak into the template copy
    reserve[0] = new ItemStack(Material.STONE);
    assertEquals(Material.BOW, back[1].getType());
}
@Test void emptyTemplateDetected() {
    assertTrue(BotInventoryMapping.isEmpty(new ItemStack[41]));
    assertFalse(BotInventoryMapping.isEmpty(BotInventoryMapping.starterKit()));
}
```
- [ ] **Step 2: Run, expect FAIL** — `.\gradlew.bat test --tests "org.pvpcore.features.practice.gui.BotInventoryMappingTest"` → compile errors (`reserveOf`/`starterKit`/`isEmpty` missing).
- [ ] **Step 3: Implement** `BotInventoryMapping` methods above only; keep legacy `applyKit(PlayerInventory,…)`/`fromPlayerInventory` bodies untouched this task.
- [ ] **Step 4: Run green** — same command → PASS (all tests in class incl. existing `mapsThe41SlotsToPlayerInventory`).
- [ ] **Step 5: Commit** — `git add src/main/java/org/pvpcore/features/practice/gui/BotInventoryMapping.java src/test/java/org/pvpcore/features/practice/gui/BotInventoryMappingTest.java; git commit -m "feat(practice): split bot kit template into equipment and reserve"`

### Task 2: PracticeBot mannequin state machine + BotDecisions

**Files:**
- Modify: `src/main/java/org/pvpcore/features/practice/bot/PracticeBot.java` (271 lines), `src/main/java/org/pvpcore/features/practice/bot/BotDecisions.java` (61 lines)
- Test: `src/test/java/org/pvpcore/features/practice/bot/BotDecisionsTest.java`, `PracticeBotIdentityTest.java`

**Interfaces:**
- Consumes: Task 1 `BotInventoryMapping.reserveOf/applyToEquipment`, `BotSettings` accessors, `BotFacing.nearestThreat`, `BotReactionScheduler.delayTicks`, `RegearMode`.
- Produces (`BotDecisions`, all static pure):
  - `public static final long REGEN_PERIOD_TICKS = 80;`
  - `public static int totemSourceInReserve(ItemStack[] reserve35)` — first `TOTEM_OF_UNDYING` index, else `NO_TOTEM` (-1).
  - `public static long shieldDisabledUntilTick(long nowTick, double cooldownSeconds)` — `nowTick + Math.round(cooldownSeconds * 20)`.
  - `public static boolean shieldStunApplies(boolean trackedBlocking, long nowTick, long shieldDisabledUntilTick)` — true iff tracked blocking and `nowTick >= shieldDisabledUntilTick` (no refresh while stunned).
  - `public static boolean regenDue(boolean naturalRegen, double health, double maxHealth, long nowTick, long nextRegenTick)` — true iff enabled, `health < maxHealth`, `nowTick >= nextRegenTick`.
  - `shouldRegear(...)` retained unchanged. Deleted: `totemSourceSlot(PlayerInventory)`, `totemGoesToOffhand(boolean)`, `foodLevel(boolean)`.
- Produces (`PracticeBot`):
  - `public static final int SHIELD_BLOCK_DELAY_TICKS = 5;`
  - Constructor: `public PracticeBot(UUID uuid, int entityId, UUID entityUuid, Mannequin bukkit, Location spawnAnchor)` — `entityUuid` is the mannequin's own UUID (random per spawn), captured so managers/listeners never touch a dead entity. `handle`/`setHandle` deleted.
  - `public Mannequin bukkit()` → renamed `public Mannequin mannequin()` (callers fixed in Tasks 3–5; this task keeps compilation by updating internal + `PracticeBotIdentityTest` only — see Dependency note in Step 3).
  - `public UUID entityUuid()`, `entityId()`/`uuid()`/`spawnAnchor()` retained; `setBridge(MannequinBotBridge)`, `setSettings/setOwnerId/setPlugin` retained.
  - `public ItemStack[] reserve()` — defensive clone copy of the 35-slot reserve.
  - `public void applyKit(ItemStack[] template41)` — `reserve = BotInventoryMapping.reserveOf(template41)` + `applyToEquipment(mannequin.getEquipment(), template41)`.
  - `public void tick()` — facing unchanged; shield: `desired = autoShield && hasShield() && !isShieldStunned()`; on raise-transition only call `bridge.setUsingShield(this, true)`; **while raised, every tick call `bridge.nudgeActiveItem(this)`** (re-nudge `setActiveItemRemainingTime(1)`; do NOT re-call `startUsingItem`). Regen: field `nextRegenTick` (init 0); if `BotDecisions.regenDue(...)` then `mannequin.setHealth(min(max, health+1))` and `nextRegenTick = now + REGEN_PERIOD_TICKS`. Knockback attribute logic retained. `maybeRegear` now calls `applyKit(settings.kitContents())`. Fake-player invulnerability clearing and subtract-5 nudge block (lines 94–114) deleted.
  - `public boolean isBlockingTracked()` — tracked raise state (never an API `isBlocking()` call; absent at 1.21.11 floor).
  - `public void onShieldStunned()` — if already stunned (`now < shieldDisabledUntilTick`) return without extending; else `setShieldRaised(false)` + `shieldDisabledUntilTick = BotDecisions.shieldDisabledUntilTick(now, settings==null?0:cooldown)`. Renames field `stunnedUntilTick`→`shieldDisabledUntilTick`; `isShieldStunned()` retained; adds `public long shieldDisabledUntilTick()` accessor (Task 4 consumes it).
  - `public void onTotemPop(EquipmentSlot hand)` — replaces no-arg version; delay = `BotReactionScheduler.delayTicks(settings.getPingMs())`, scheduled via plugin scheduler as today, then `refillTotem(hand)`.
  - `private boolean refillTotem(EquipmentSlot hand)` — `int src = BotDecisions.totemSourceInReserve(reserve)`; if none return false; decrement `reserve[src]` stack by exactly 1 (null it at 0); `mannequin.getEquipment().setItem(hand, new ItemStack(Material.TOTEM_OF_UNDYING, 1))`. Vanilla already consumed the popped totem from equipment, so this is the single decrement. Public wrapper logic stays in `onTotemPop`.
  - `public void refreshEquipment()` retained as documented no-op (vanilla syncs a real mannequin).
  - `destroy()` delegates to `bridge.remove(this)`; `beginRespawn()/finishRespawn()` retained unchanged.

- [ ] **Step 1: Failing test** — replace shield/totem tests in `BotDecisionsTest` (MockBukkit `setUp` retained) and extend `PracticeBotIdentityTest`:
```java
@Test void totemSourceSearchesReserveOnly() {
    ItemStack[] reserve = new ItemStack[35];
    reserve[8] = new ItemStack(Material.TOTEM_OF_UNDYING, 2);
    assertEquals(8, BotDecisions.totemSourceInReserve(reserve));
    assertEquals(BotDecisions.NO_TOTEM, BotDecisions.totemSourceInReserve(new ItemStack[35]));
    assertEquals(BotDecisions.NO_TOTEM, BotDecisions.totemSourceInReserve(null));
}
@Test void shieldStunNeverRefreshesWhileStunned() {
    long until = BotDecisions.shieldDisabledUntilTick(100, 5.0);
    assertEquals(200, until);
    assertTrue(BotDecisions.shieldStunApplies(true, 100, 100));   // first stun lands
    assertFalse(BotDecisions.shieldStunApplies(true, 150, until)); // already stunned/fixed expiry guard
    assertFalse(BotDecisions.shieldStunApplies(false, 300, until)); // not blocking -> no stun
    assertTrue(BotDecisions.shieldStunApplies(true, 300, until));   // recovered
}
@Test void regenDueOnlyWhenEnabledHurtAndPeriodElapsed() {
    assertTrue(BotDecisions.regenDue(true, 19, 20, 80, 80));
    assertFalse(BotDecisions.regenDue(true, 19, 20, 79, 80));
    assertFalse(BotDecisions.regenDue(false, 19, 20, 80, 80));
    assertFalse(BotDecisions.regenDue(true, 20, 20, 80, 80));
    assertEquals(80, BotDecisions.REGEN_PERIOD_TICKS);
}
```
(`PracticeBotIdentityTest`: update nothing structural — `uuidFor` unchanged; add `assertEquals(5, PracticeBot.SHIELD_BLOCK_DELAY_TICKS)` in a new test `shieldBlockDelayConstantIsFiveTicks`.)
- [ ] **Step 2: Run, expect FAIL** — `.\gradlew.bat test --tests "org.pvpcore.features.practice.bot.BotDecisionsTest" --tests "org.pvpcore.features.practice.bot.PracticeBotIdentityTest"` → compile errors (new statics/constant missing; deleted methods still referenced by old tests must be removed in Step 3).
- [ ] **Step 3: Implement** `BotDecisions` statics + deletions, and `PracticeBot` per Interfaces. Dependency note (self-review fix): Gradle compiles all of `src/main` before any test, so the `mannequin()` rename must not leave broken callers — in this same task, mechanically update every `bukkit()`/`Player`-typed caller (`PracticeListener`, `BotInventoryEditorGui`, `BotKitSelectorGui`; grep `\.bukkit()` to find them all) to the new signatures so `compileJava` passes. Behavior migration of those callers completes in Tasks 3–5; Task 2 only makes them compile against the new types. (`BotNmsBridge` still references `PracticeBot` — it compiles against the new constructor/accessors unchanged until Task 3 deletes it.)
- [ ] **Step 4: Run green** — `.\gradlew.bat compileJava` → PASS, then same test command → PASS. (MockBukkit cannot be assumed to spawn `Mannequin`; live-spawn shield/regen behavior is deferred to Task 6 smoke — unit tests pin the pure decisions only.)
- [ ] **Step 5: Commit** — `git add src/main/java/org/pvpcore/features/practice/bot/PracticeBot.java src/main/java/org/pvpcore/features/practice/bot/BotDecisions.java src/main/java/org/pvpcore/features/practice/PracticeListener.java src/main/java/org/pvpcore/features/practice/gui/BotInventoryEditorGui.java src/main/java/org/pvpcore/features/practice/gui/BotKitSelectorGui.java src/test/java/org/pvpcore/features/practice/bot/BotDecisionsTest.java src/test/java/org/pvpcore/features/practice/bot/PracticeBotIdentityTest.java; git commit -m "feat(practice): mannequin shield, regen and totem state in PracticeBot"`

### Task 3: MannequinBotBridge + module/manager rewiring; delete NMS bridge

**Files:**
- Create: `src/main/java/org/pvpcore/features/practice/bot/MannequinBotBridge.java`
- Modify: `PracticeManager.java` (bridge type lines 36/53–59, summon 280–294, respawn 233–263), `PracticeModule.java` (lines 8–10, 26, 34, 75–78, 144–146), `BotInventoryMapping.java` (delete legacy `PlayerInventory` methods), all `bukkit()` callers found by grep
- Delete: `bot/BotNmsBridge.java`, `bot/NmsClassResolver.java`, `src/test/.../bot/BotNmsBridgeSmokeTest.java`
- Test: new `src/test/java/org/pvpcore/features/practice/PracticeManagerBotMappingTest.java`

**Interfaces:**
- Consumes: Task 2 `PracticeBot(UUID,int,UUID,Mannequin,Location)`/`applyKit`/`mannequin()`, Task 1 `starterKit()`/`isEmpty`, `PracticeConfig.botName()`, `PracticeSession` (`ownerId/gridSlot/arenaCenter/settings/bot`).
- Produces (`MannequinBotBridge`, mirrors the used subset of `BotNmsBridge` public API):
  - `public MannequinBotBridge(PracticeManager manager)`
  - `public boolean isAvailable()` — always `true` (Mannequin API verified present at 1.21.11 floor; no PacketEvents/NMS requirement — Review Focus 5).
  - `public PracticeBot spawn(PracticeSession session)` — null-safe/fail-closed (null session, null world, or existing `session.bot()` returns it). Anchor = `arenaCenter()` else `returnLocation()`. Spawns via `world.spawn(anchor, Mannequin.class, m -> {...})` configuring: `setPersistent(false)`, `setVisibleByDefault(false)`, `setDescription(null)`, `setProfile(Bukkit.createPlayerProfile(uuidFor(owner,slot), truncate(config.botName(),16)))` (fixed default profile, no skin fetch), `setImmovable(!session.settings().isKnockbackEnabled())`, all six equipment drop chances `0f` via `getEquipment().setDropChance(slot, 0f)`. Then constructs `PracticeBot`, `setBridge/setSettings/setOwnerId/setPlugin`, `manager.registerBot(bot)` **before** `session.setBot(bot)`, `owner.showEntity(plugin, mannequin)` if owner online, `bot.applyKit(session.settings().kitContents())`.
  - `public void remove(PracticeBot bot)` — `mannequin.remove()` (guard null/invalid) + `manager.unregisterBot(bot)` in finally; no playerdata deletion, no packets.
  - `public void setUsingShield(PracticeBot bot, boolean using)` — raise: hand = offhand if shield there else main hand; `mannequin.startUsingItem(hand)` then `mannequin.setActiveItemRemainingTime(1)` (spike-verified). Lower: `mannequin.clearActiveItem()`.
  - `public void nudgeActiveItem(PracticeBot bot)` — if raised/active item is a shield: `mannequin.setActiveItemRemainingTime(1)`. Called per tick by `PracticeBot.tick` while raised; never re-calls `startUsingItem`.
  - `public void setHeadRotation(PracticeBot bot, float yaw)` — `mannequin.setRotation(yaw, mannequin.getLocation().getPitch())`.
  - `public void hideBotFrom(PracticeBot bot, Player viewer)` — `viewer.hideEntity(manager.plugin(), mannequin)` (no-op for nulls/owner).
  - Deleted vs old bridge: `resolve()`, `unavailableReason()`, `broadcastEquipment`, `sendPacket`, `FakeChannel`, all reflection.
- Produces (`PracticeManager`):
  - `public MannequinBotBridge bridge()` / `public void setBridge(MannequinBotBridge bridge)` (type swap only).
  - `public PracticeBot botByEntityUuid(UUID entityUuid)` — returns bot whose `bot.entityUuid()` equals arg (scan `bots.values()`; null-safe). `public boolean isBotEntity(UUID entityUuid)` = `botByEntityUuid != null`. `isBot(UUID)`/`sessionOfBot(UUID wrapperUuid)` retained unchanged.
  - `registerBot/unregisterBot` unchanged signatures (keyed by wrapper `bot.uuid()`; entity mapping derives from `bot.entityUuid()` at lookup time, so respawn can never leave a stale entry — old bot object is unregistered by `bridge.remove` before the fresh spawn registers).
  - `summon(Player)` — bridge gate becomes `bridge == null` only; before spawn: `if (BotInventoryMapping.isEmpty(session.settings().kitContents())) session.settings().setKitContents(BotInventoryMapping.starterKit(), "starter");`
  - `respawnBot(UUID wrapperUuid)` logic retained (atomic `beginRespawn`, remove, next-tick spawn iff same session object).
- Produces (`PracticeModule`): `bridge = new MannequinBotBridge(manager); manager.setBridge(bridge);` (no resolver, no `resolve()` call); `BOT_METADATA` constant deleted; `available()` = `config != null && config.enabled()`. Combat tag veto line 86 retained.

- [ ] **Step 1: Failing test** — create `PracticeManagerBotMappingTest` (plain JUnit, mirrors `PracticeBotIdentityTest` style; `PracticeBot` constructed with `null` mannequin is safe — mapping uses stored `entityUuid` only):
```java
@Test void entityUuidMappingFollowsRegisterAndUnregister() {
    PracticeManager manager = new PracticeManager(null, null, null);
    UUID owner = UUID.randomUUID();
    UUID e1 = UUID.randomUUID(), e2 = UUID.randomUUID();
    PracticeBot a = new PracticeBot(PracticeBot.uuidFor(owner, 0), 1, e1, null, null);
    PracticeBot b = new PracticeBot(PracticeBot.uuidFor(owner, 0), 2, e2, null, null);
    manager.registerBot(a);
    assertSame(a, manager.botByEntityUuid(e1));
    assertTrue(manager.isBotEntity(e1));
    manager.unregisterBot(a);
    assertNull(manager.botByEntityUuid(e1)); // no stale mapping after death/respawn removal
    manager.registerBot(b);
    assertNull(manager.botByEntityUuid(e1));
    assertSame(b, manager.botByEntityUuid(e2));
}
@Test void bridgeAvailableWithoutPacketEventsOrNms() {
    assertTrue(new MannequinBotBridge(null).isAvailable());
}
```
- [ ] **Step 2: Run, expect FAIL** — `.\gradlew.bat test --tests "org.pvpcore.features.practice.PracticeManagerBotMappingTest"` → compile errors (bridge class/constructor/`entityUuid` param missing).
- [ ] **Step 3: Implement** bridge + manager/module rewiring + deletions per Interfaces. Grep-driven caller sweep (all must compile): `grep "BotNmsBridge|NmsClassResolver|BOT_METADATA|\.bukkit\(\)" src/main/java src/test/java` → fix `PracticeListener` (nearLocalBot `bukkit()`→`mannequin()`, `bridge().hideBotFrom` retained), `BotInventoryEditorGui`/`BotKitSelectorGui` apply sites deferred to Task 5 signatures — in this task change them minimally to `session.bot().applyKit(templateOrContents)` so the tree compiles (Task 5 then adds guards). Delete legacy `BotInventoryMapping.applyKit/fromPlayerInventory(PlayerInventory)` and confirm no hits remain.
- [ ] **Step 4: Run green** — `.\gradlew.bat test --tests "org.pvpcore.features.practice.PracticeManagerBotMappingTest" --tests "org.pvpcore.features.practice.gui.BotInventoryMappingTest" --tests "org.pvpcore.features.practice.bot.BotDecisionsTest"` → PASS, then `.\gradlew.bat check` → PASS (first full-green gate; MockBukkit GUI/packet behavior still needs Task 6 live smoke).
- [ ] **Step 5: Commit** — `git add src/main/java/org/pvpcore/features/practice src/test/java/org/pvpcore/features/practice; git commit -m "feat(practice): replace NMS fake player with MannequinBotBridge"`

### Task 4: PracticeListener damage auth, stun, resurrect, death, interaction

**Files:**
- Create: `src/main/java/org/pvpcore/features/practice/bot/PracticeDamageAuth.java`, `src/test/java/org/pvpcore/features/practice/bot/PracticeDamageAuthTest.java`
- Modify: `src/main/java/org/pvpcore/features/practice/PracticeListener.java` (`onBotDeath` 90–100, `onBotDamage` 102–135, `onBotResurrect` 137–145, join/quit 49–88)

**Interfaces:**
- Consumes: `PracticeManager.botByEntityUuid/isBotEntity/sessionOfBot/respawnBot`, `PracticeBot.isBlockingTracked/onShieldStunned/onTotemPop(EquipmentSlot)/onDamaged`, `PocketDimensionManager.isWithinArenaBounds(PracticeSession, Location)`, Task 2 `BotDecisions.shieldStunApplies`.
- Produces:
  - `public static boolean PracticeDamageAuth.isDamageAllowed(UUID ownerId, UUID attributedPlayerId, boolean explosiveInBounds, boolean blockExplosionInBounds)` — `ownerId.equals(attributedPlayerId) || explosiveInBounds || blockExplosionInBounds` (null-safe false). `attributedPlayerId` = direct damager if `Player`, else projectile shooter if `Player`, else null (computed in listener, not in the predicate).
  - `PracticeListener.onBotDamageByEntity(EntityDamageByEntityEvent)` (`ignoreCancelled=true`) and `PracticeListener.onBotDamage(EntityDamageEvent)` — the second handler must skip events that are `instanceof EntityDamageByEntityEvent` to avoid double-processing. Both delegate to `private void handleBotDamage(LivingEntity victim, Entity damager, DamageCause cause)`:
    1. `bot = manager.botByEntityUuid(victim.getUniqueId())`; null → return.
    2. `session = manager.sessionOfBot(bot.uuid())`; null or `cause == VOID` → return (existing void rule retained).
    3. `attributedPlayerId`: damager `Player` → its UUID; damager `Projectile` with `getShooter() instanceof Player` → shooter UUID; else null.
    4. `explosiveInBounds`: damager `instanceof EnderCrystal || TNTPrimed` && `dimension.isWithinArenaBounds(session, damager.getLocation())`.
    5. `blockExplosionInBounds`: `cause == BLOCK_EXPLOSION` && `dimension.isWithinArenaBounds(session, victim.getLocation())`. (Never a blanket cause-only allow.)
    6. Not `PracticeDamageAuth.isDamageAllowed(...)` → `event.setCancelled(true)` (applies to the actual event object — handler receives it or a cancellable reference; implement `handleBotDamage` returning boolean allowed and cancel in each handler).
    7. Allowed → `bot.onDamaged()`; axe stun: attributed damager is `Player` && `Tag.ITEMS_AXES.isTagged(player.getInventory().getItemInMainHand().getType())` && `BotDecisions.shieldStunApplies(bot.isBlockingTracked(), Bukkit.getCurrentTick(), bot.shieldDisabledUntilTick())` → `bot.onShieldStunned()`. The old scheduled `setCooldown(SHIELD,…)` block is deleted (mannequin has no `HumanEntity` cooldown).
  - `onBotResurrect(EntityResurrectEvent)` — victim resolved via `botByEntityUuid(entity.getUniqueId())` (now a `LivingEntity`, not `Player` check); call `bot.onTotemPop(event.getHand())`.
  - `onBotEntityDeath(EntityDeathEvent)` — bot resolved by entity UUID → `event.getDrops().clear()`, `event.setDroppedExp(0)`, `manager.respawnBot(bot.uuid())`. Existing `onBotDeath(PlayerDeathEvent)` keeps only the owner-player branch (`endSession(DEATH)`); bot branch deleted.
  - `onBotInteractEntity(PlayerInteractEntityEvent)` + `onBotInteractAtEntity(PlayerInteractAtEntityEvent)` — cancel when `manager.isBotEntity(event.getRightClicked().getUniqueId())`.
  - `onQuit/onJoin/onRecipeDiscover/onAdvancement` fake-player `isBot(playerUuid)` branches deleted (bot is never a `Player`); `onJoin` keeps hiding existing bots from non-owner joiners via `bridge.hideBotFrom`.
  - `PracticeBot.shieldDisabledUntilTick()` accessor is produced by Task 2 (consumed in step 7 above).

- [ ] **Step 1: Failing test** — create `PracticeDamageAuthTest` (pure JUnit 5, no MockBukkit needed):
```java
@Test void ownerAttributedDamageAllowed() {
    UUID owner = UUID.randomUUID();
    assertTrue(PracticeDamageAuth.isDamageAllowed(owner, owner, false, false));
    assertFalse(PracticeDamageAuth.isDamageAllowed(owner, UUID.randomUUID(), false, false));
    assertFalse(PracticeDamageAuth.isDamageAllowed(owner, null, false, false));
}
@Test void explosiveAndBlockExplosionNeedBoundsNotJustCause() {
    UUID owner = UUID.randomUUID();
    assertTrue(PracticeDamageAuth.isDamageAllowed(owner, null, true, false));   // crystal/TNT primed in bounds
    assertTrue(PracticeDamageAuth.isDamageAllowed(owner, null, false, true));   // anchor BLOCK_EXPLOSION in bounds
    assertFalse(PracticeDamageAuth.isDamageAllowed(null, null, false, false));
}
```
- [ ] **Step 2: Run, expect FAIL** — `.\gradlew.bat test --tests "org.pvpcore.features.practice.bot.PracticeDamageAuthTest"` → compile error (class missing).
- [ ] **Step 3: Implement** `PracticeDamageAuth` + listener changes per Interfaces.
- [ ] **Step 4: Run green** — same command → PASS; then `.\gradlew.bat check` → PASS.
- [ ] **Step 5: Commit** — `git add src/main/java/org/pvpcore/features/practice/PracticeListener.java src/main/java/org/pvpcore/features/practice/bot/PracticeDamageAuth.java src/main/java/org/pvpcore/features/practice/bot/PracticeBot.java src/test/java/org/pvpcore/features/practice/bot/PracticeDamageAuthTest.java; git commit -m "feat(practice): mannequin damage authorisation, stun, resurrect and death handling"`

### Task 5: Editor GUI equipment/reserve write-back + click guards; starter-kit seeding check

**Files:**
- Modify: `src/main/java/org/pvpcore/features/practice/gui/BotInventoryEditorGui.java` (protect 112–138, onTopClick 140–162, save 72–85), `src/main/java/org/pvpcore/gui/base/GuiGuard.java` (read-only reference: `editable` lines 185–232 already cancels `COLLECT_TO_CURSOR` + player-side `MOVE_TO_OTHER_INVENTORY`)
- Test: `src/test/java/org/pvpcore/features/practice/gui/BotInventoryEditorGuiGuardTest.java` (new)

**Interfaces:**
- Consumes: Task 1 `templateOf/reserveOf`, Task 3 `PracticeBot.applyKit(ItemStack[])`, `GuiGuard.editable(chest, perm, null, slotPredicate, topSize, extraTop, extraGlobal)` (existing call at editor line 114).
- Produces:
  - `static boolean BotInventoryEditorGui.isForbiddenTemplateAction(InventoryAction action, ClickType click)` (package-private) — true for `MOVE_TO_OTHER_INVENTORY`, `HOTBAR_SWAP`, `HOTBAR_MOVE_AND_READD`, `COLLECT_TO_CURSOR`, or `click == SWAP_OFFHAND`. Used by `onTopClick` (replacing the inline 3-condition check at lines 145–150); cancels and returns before any template mutation.
  - Save handler: `settings.setKitContents(template, "custom")` retained, then `session.bot().applyKit(template)` (replaces `BotInventoryMapping.applyKit(bot.bukkit().getInventory(), template)` + `refreshEquipment()`); editor template stays the 41-slot view (slots 0–40) over equipment+reserve, write-back split happens inside `applyKit`.
  - Copy-my-inventory button: pinned — restore `public static ItemStack[] templateFromPlayerInventory(PlayerInventory)` in `BotInventoryMapping` (clone `PlayerInventory` slots 0–35 + armor + offhand into `template[41]`; `fromPlayerInventory` was deleted in Task 3) and use it in the GUI.

- [ ] **Step 1: Failing test** — create `BotInventoryEditorGuiGuardTest`:
```java
@Test void templateActionsThatCouldDuplicateItemsAreForbidden() {
    assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
            InventoryAction.HOTBAR_MOVE_AND_READD, ClickType.LEFT));
    assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
            InventoryAction.COLLECT_TO_CURSOR, ClickType.LEFT));
    assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
            InventoryAction.MOVE_TO_OTHER_INVENTORY, ClickType.SHIFT_LEFT));
    assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
            InventoryAction.HOTBAR_SWAP, ClickType.NUMBER_KEY));
    assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
            InventoryAction.SWAP_WITH_CURSOR, ClickType.SWAP_OFFHAND));
    assertFalse(BotInventoryEditorGui.isForbiddenTemplateAction(
            InventoryAction.PLACE_ALL, ClickType.LEFT));
    assertFalse(BotInventoryEditorGui.isForbiddenTemplateAction(
            InventoryAction.PICKUP_ALL, ClickType.LEFT));
}
```
- [ ] **Step 2: Run, expect FAIL** — `.\gradlew.bat test --tests "org.pvpcore.features.practice.gui.BotInventoryEditorGuiGuardTest"` → compile error (method missing).
- [ ] **Step 3: Implement** guard predicate + `onTopClick` use + save write-back + `templateFromPlayerInventory` per Interfaces.
- [ ] **Step 4: Run green** — same command → PASS; `.\gradlew.bat check` → PASS.
- [ ] **Step 5: Commit** — `git add src/main/java/org/pvpcore/features/practice/gui/BotInventoryEditorGui.java src/main/java/org/pvpcore/features/practice/gui/BotInventoryMapping.java src/test/java/org/pvpcore/features/practice/gui/BotInventoryEditorGuiGuardTest.java; git commit -m "feat(practice): editor GUI equipment/reserve write-back and click guards"`

### Task 6: Verification — check, deploy, live smoke

**Files:**
- Create: `docs/reports/2026-12-13-practice-mannequin-smoke.md`

**Interfaces:** Consumes Tasks 1–5 on `master` (`docs/superpowers/` is gitignored — plan/spec commits need `git add -f` and are out of scope here). Produces the smoke report; no code changes (any failure found routes back to its owning task above).

- [ ] **Step 1: Full check** — `.\gradlew.bat check` → PASS (encoding + compile + all unit tests). `./gradlew.bat clean shadowJar` builds the shaded jar.
- [ ] **Step 2: Deploy** — from `C:\Tools\global-test-server-26.3`: `.\TestServer.ps1 deploy pvp-core` (builds, copies jar, full restart — never plugman reload). Then Craftwire `list_instances` → `server_info`, and drive assertions with a real hidden client (bots cannot screenshot; see `docs/agents/craftwire-client-capture.md` pointer in AGENTS.md). `restart` alone is not a pass.
- [ ] **Step 3: Smoke checklist** (each item maps to a Review Focus line or spec spike item; record PASS/FAIL + evidence per item in the report):
  - Bot absent from `Bukkit.getOnlinePlayers()` / tab list while summoned; no join/quit events; BetterModel/LoginCore log nothing about the bot. *(Spec goal; RF5-adjacent)*
  - Sword hit damages bot (health drops), knockback velocity nonzero. *(Spike re-verification)*
  - Shield: auto-shield raises, hits deal 0 while blocking **sustained over ≥5 simulated seconds / multiple ticks** (RF1 — if blocking drops after ~1 tick, use-item expired: owning fix is Task 2/3 `nudgeActiveItem` cadence, do not re-nudge via `startUsingItem`).
  - Axe hit on blocking bot: shield lowers, `shieldDisabledUntilTick` fixed (second axe hit while stunned does not extend; recording hit timestamps proves no-refresh), recovery after configured cooldown. *(RF1)*
  - Totem pop: lethal hit with totem in hand leaves 1 HP, totem consumed once, refill replaces same hand from reserve with reserve stack decremented exactly once (check reserve count before/after). *(RF3)*
  - Crystal (`EnderCrystal` in bounds), primed TNT in bounds, respawn anchor explosion, and owner-fired projectile all damage the bot; record the actual event class/damager shape for the anchor case (RF2 — `EntityDamageByEntityEvent` vs `EntityDamageEvent`); non-owner player damage and out-of-bounds explosion damage are cancelled.
  - Kit load via GUI + editor save: equipment shows on mannequin, editor template round-trips, shift-click/number-key/double-click in editor do not duplicate or consume the real test items. *(RF3)*
  - Starter kit: summon with no kit picked → netherite armor/sword/shield/2 totems/bow+16 arrows/4 splash/8 apples/4 pearls present.
  - Natural regen: damaged bot heals 1 HP per 4 s with `natural-regen: true`, no passive heal with false.
  - Bot death: session continues, fresh mannequin respawns next tick with gear that did not scatter (drop chances 0), no stale behavior from the old entity (hits/ping packets target the new entity). *(RF4)*
  - Right-click/interact on bot: no vanilla interaction/leak to other players (`PlayerInteractEntityEvent`/`AtEntity` cancelled).
  - Leave/reset/despawn: bot removed, session cleaned, arena reset message works.
  - PacketEvents absent: move the PacketEvents jar out of `plugins\` (to a sibling backup name), `.\TestServer.ps1 restart`, summon + fight + totem refill still work (reaction-only ping); afterwards restore the jar and restart again. *(RF5)*
- [ ] **Step 4: Write report** — `docs/reports/2026-12-13-practice-mannequin-smoke.md`: environment line (server, jar build, PE present/absent runs), per-checklist PASS/FAIL with the evidence used, anchor event-shape finding, and any routed-back fixes. No "all good" without the RF1 sustained-blocking and RF2 event-shape evidence recorded.
- [ ] **Step 5: Commit** — `git add docs/reports/2026-12-13-practice-mannequin-smoke.md; git commit -m "docs(practice): mannequin bot smoke test results"`

---

## Spec coverage map

| Spec section | Task(s) |
| --- | --- |
| Intent/why, goals (not a player, vanilla pipeline, PE optional, 1.21.11 floor) | 3, 6 |
| Verified spike facts (damage, knockback, shield `setActiveItemRemainingTime(1)`, totem) | 2, 3, 6 |
| Entity layer (bridge replacement, spawn config, drop chances, stable identity) | 3 |
| Inventory model (equipment + disjoint reserve, totem refill same-hand once, editor guards, starter kit) | 1, 2, 5 |
| Shield and stun (tracked blocking, no-refresh, ping scope, nudge exactness) | 2, 4, 6 |
| Combat/session: damage authorization (projectile unwrap, pragmatic attribution, both event types) | 4, 6 |
| Interaction cancels; bot death/`EntityDeathEvent` respawn; natural regen 1 HP/4 s; ping listener unchanged | 4, 2, 3(verify), 6 |
| Cleanup (delete `BotNmsBridge`/`NmsClassResolver`, fake-player workarounds, module availability) | 3 |
| Decisions 1–7 (death, auth, shield/totem/interaction, skin, starter kit, regen, API floor) | 3, 4, 2, 1, 6 |
| Starter-code disposition (no parallel controller; `PracticeDamageAuth` helper only) | 4 |
| Left to builder (reserve representation, GUI write-back, unit tests, live smoke incl. interaction) | 1–6 |
