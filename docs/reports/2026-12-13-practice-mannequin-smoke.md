# Practice Mannequin Bot — Live Smoke Report (2026-12-13/14)

**Result: FAIL (blocked at summon).** The bot cannot be summoned at all on the
live 26.3 server: `MannequinBotBridge.spawn` throws
`IllegalArgumentException: Cannot set drop chance for non-Mob entity` before
the mannequin is registered. Every downstream checklist item that needs a live
bot is therefore not testable in this run. No production code was changed in
this task (per brief Step 3/4 routing); the fix routes back to **Task 3**.

## Environment

- Server: Leaf 26.3-27-ver/26.3@06c9c91 on `C:\Tools\global-test-server-26.3`, port 25566.
- Jar: built in this worktree (`C:\Projects\.worktrees\practice-mannequin`)
  from commit **f08d29f** (`feat(practice): editor GUI equipment/reserve
  write-back and click guards`); `.\gradlew.bat check` PASS and
  `.\gradlew.bat clean shadowJar` PASS; `build\libs\pvp-core-1.0.0.jar`
  (5,104,788 bytes) copied to `plugins\pvp-core-1.0.0.jar`, then
  `.\TestServer.ps1 restart` (log-ready; startup shows `practice: enabled.`
  with no `BotNmsBridge resolved` line, confirming the new jar).
  - Note: the first restart attempt used a stale jar because the copy source
    path was resolved against the server dir; the copy was redone with an
    absolute worktree path and the server restarted again before any testing.
- PacketEvents: **present** run only (2.14.0, enabled). The PacketEvents-absent
  run was not performed — it is moot while summon itself fails with PE present.
- Client: real hidden Craftwire client `SmokeTester` (26.3, mcVersion 26.3),
  logged in via LoginCore ENFORCE (`login SmokePass123` dispatched as-player;
  client-originated chat commands were intermittently swallowed by the
  client's chat-visibility state — "Chat disabled in client options" — so
  `/practice` was dispatched with `server_command asPlayer`, which is the same
  server-side command path; all GUI rendering/clicking was done by the real
  client). The player died once in the LoginCore limbo (health 0, death
  screen) before login completed and was respawned at spawn (20 HP) — unrelated
  to pvp-core practice code.

## Blocking failure (evidence)

Clicking **Summon bot** (Practice GUI slot 11) in the real client throws, at
`logs\latest.log:13` (server `C:\Tools\global-test-server-26.3`):

```
[00:19:38] [Server thread/ERROR]: [pvp-core] Exception while handling click event in inventory 'Practice', slot=11, item=ARMOR_STAND
java.lang.IllegalArgumentException: Cannot set drop chance for non-Mob entity
	at org.bukkit.craftbukkit.inventory.CraftEntityEquipment.setDropChance(CraftEntityEquipment.java:260) ~[leaf-26.3.jar:26.3-27-06c9c91]
	at pvp-core-1.0.0.jar//org.pvpcore.features.practice.bot.MannequinBotBridge.lambda$spawn$0(MannequinBotBridge.java:62)
	at org.bukkit.craftbukkit.CraftWorld.spawn(CraftWorld.java:975)
	at pvp-core-1.0.0.jar//org.pvpcore.features.practice.bot.MannequinBotBridge.spawn(MannequinBotBridge.java:50)
	at pvp-core-1.0.0.jar//org.pvpcore.features.practice.PracticeManager.summon(PracticeManager.java:309)
	at pvp-core-1.0.0.jar//org.pvpcore.features.practice.gui.PracticeMainGui.lambda$renderContent$0(PracticeMainGui.java:59)
```

Root cause: `MannequinBotBridge.java:62` calls
`equipment.setDropChance(slot, 0f)` for every equipment slot on the spawned
`Mannequin`. On Paper/Leaf 26.3 a `Mannequin` is not a `Mob`, and
`CraftEntityEquipment.setDropChance` rejects non-`Mob` entities with
`IllegalArgumentException`. The exception escapes the spawn consumer, so the
entity is never added/registered (`session.setBot` and `registerBot` at
lines 73–74 never run).

Observed state after the click (server_eval):
- `Bukkit.getOnlinePlayers()` = `[SmokeTester]` only (no bot player — expected,
  but vacuous since no bot exists).
- `pvpcore_practice` world entity count = 1 (the owner `PLAYER` at 0,100,1).
  No `MANNEQUIN` entity exists.
- The owner was teleported into `pvpcore_practice` (session start worked);
  the Practice GUI remained open with slot 11 empty (item picked up by the
  click, GUI handler threw before refresh).

**Routed fix (Task 3, entity layer):** guard the drop-chance calls — e.g. only
call `setDropChance` when the entity is a `Mob`, or drop the calls for
Mannequin entirely and clear drops via the death-event path the spec already
requires (drop chances 0 behaviour must be re-verified live after the fix,
including "gear did not scatter" on bot death). Do not swallow the exception
silently without verifying gear does not drop on death.

## Checklist (per brief Step 3)

| # | Item | Result | Evidence |
|---|------|--------|----------|
| 1 | Bot absent from `getOnlinePlayers()`/tab, no join/quit, no BetterModel/LoginCore bot logs | **FAIL (vacuous)** | No bot could be summoned (see above); `online=SmokeTester`, practice world entities = owner only. Absence is due to the spawn crash, not correct behaviour. |
| 2 | Sword hit damages bot, knockback nonzero | **NOT TESTABLE — blocked by summon FAIL** | No mannequin entity existed to hit (`count=1 PLAYER@0,100,1`). |
| 3 | Shield sustained blocking ≥5 s / multiple ticks (RF1) | **NOT TESTABLE — blocked by summon FAIL** | No bot; RF1 sustained-blocking evidence cannot be produced until Task 3 fix. |
| 4 | Axe disables shield, no-refresh stun, recovery (RF1) | **NOT TESTABLE — blocked by summon FAIL** | No bot, no hit timestamps obtainable. |
| 5 | Totem pop + same-hand refill from reserve, reserve −1 exactly (RF3) | **NOT TESTABLE — blocked by summon FAIL** | No bot, no reserve to inspect. |
| 6 | Crystal/TNT/anchor/projectile damage; anchor event shape (RF2); non-owner + out-of-bounds cancelled | **NOT TESTABLE — blocked by summon FAIL** | No bot. **RF2 anchor event-shape finding: none — not observed.** Must be recorded in the re-run after the Task 3 fix. |
| 7 | Kit load via GUI + editor save round-trip; editor shift-click/number/double-click no dupe/consume (RF3) | **NOT TESTABLE — blocked by summon FAIL** | Editor requires a session bot flow that starts from summon; not exercised. |
| 8 | Starter kit contents on summon with no kit picked | **FAIL** | Summon (the trigger for starter-kit application at `PracticeManager.java:306-307`) crashes in `bridge.spawn` before `applyKit`; no equipment exists to verify. |
| 9 | Natural regen 1 HP/4 s with `natural-regen: true`, none with false | **NOT TESTABLE — blocked by summon FAIL** | No bot to damage/heal. (GUI toggle itself rendered: slot 34 "Natural regen ● On".) |
| 10 | Bot death: session continues, fresh mannequin next tick, gear not scattered, no stale mappings (RF4) | **NOT TESTABLE — blocked by summon FAIL** | Bot never lived, so death/respawn path unreachable. |
| 11 | Right-click/interact on bot cancelled, no leak | **NOT TESTABLE — blocked by summon FAIL** | No bot entity to interact with. |
| 12 | Leave/reset/despawn cleanup, arena reset message | **NOT TESTABLE — blocked by summon FAIL** | Despawn requires a bot; leave/reset not exercised because the run was stopped at the summon failure per brief Step 3/4 routing. Session was left active in `pvpcore_practice` on the test server. |
| 13 | PacketEvents absent: summon + fight + totem refill (RF5) | **NOT RUN — blocked by summon FAIL** | PE-present summon already fails; PE jar was left in place (no move/restart cycle performed), so no PE-absent evidence exists. |

## Anchor event-shape finding (RF2)

None. The respawn-anchor case was never reached because no bot could be
summoned. This must be captured in the re-run after the Task 3 fix
(`EntityDamageByEntityEvent` vs `EntityDamageEvent`, damager shape).

## Routed-back fixes

1. **Task 3 (blocking):** `MannequinBotBridge.spawn` — `setDropChance` on a
   non-`Mob` Mannequin throws (evidence above). Guard by `instanceof Mob` or
   remove for Mannequin and rely on death-drop clearing; then re-verify live
   that bot gear does not scatter on death (checklist item 10) and that the
   starter kit is equipped (item 8).
2. **Re-run required:** RF1 sustained blocking (item 3/4), RF2 anchor event
   shape (item 6), RF3 reserve/editor (items 5/7), RF4 respawn mappings
   (item 10), RF5 PacketEvents-absent (item 13) all remain unverified until
   the fix lands and this smoke is re-run.

## What did pass (setup only)

- `.\gradlew.bat check` (encoding + compile + unit tests): PASS.
- Deploy + restart with the worktree jar: PASS (`practice: enabled.`, no
  `BotNmsBridge resolved` line, Craftwire `server_info` healthy, TPS ~20).
- `/practice` opens the Practice GUI in the real client and teleports the
  owner into `pvpcore_practice` (session start works).

---

## Rerun (2026-12-14) — ABORTED mid-run

Aborted on controller instruction: another session took over the live test
server. The earlier results above are preserved unchanged; this section
records only what the rerun established before the abort. **Not a PASS.**

- Build/deploy done by this rerun: `.\gradlew.bat check` PASS and
  `.\gradlew.bat clean shadowJar` PASS at commit `39a2ddc`; jar copied
  (absolute path, 5,104,542 bytes) to `plugins\pvp-core-1.0.0.jar`;
  `TestServer.ps1 restart` run once by this rerun (~00:38, log showed
  `practice: enabled.`, Craftwire `server-4`).
- Real client `SmokeTester` started and logged in (LoginCore); `/practice`
  opened the Practice GUI; **Summon bot (slot 11) now works** — mannequin
  spawned at 0,100,0.5 in `pvpcore_practice`, hp 20, correct starter-kit
  equipment (netherite sword main hand, shield offhand, full netherite
  armor) and reserve (bow, 16 arrows, 4 splash potions, 8 golden apples,
  4 ender pearls, 2 totems), session label `starter`.
- Item #1 partially verified before abort: `getOnlinePlayers()` =
  `[SmokeTester]` only, client tab list = SmokeTester only, server log shows
  no bot join/`PracticeBot` lines (only `SmokeTester joined the game`).
- Everything from item #2 onward (sword/knockback, RF1 shield/axe, RF3
  totem/editor, RF2 explosions/projectile, regen, RF4 death/respawn,
  interact, leave/reset, RF5 PacketEvents-absent) was **NOT RUN** in this
  rerun due to the abort.
- PacketEvents jar was **not** moved by this rerun.
- After this rerun's restart, the server was restarted again by the other
  session (Craftwire `server-5`, then `server-6` ~00:50, log `Done`). Per
  instruction the server was left RUNNING exactly as found; the SmokeTester
  client started by this rerun was stopped cleanly (`stopped:true`).

---

## Rerun complete (2026-12-14, commit 7955248)

Build: ``.\gradlew.bat clean check shadowJar`` PASS at `7955248`; jar deployed by absolute path + `TestServer.ps1 restart` (never `deploy`). Real Craftwire clients SmokeTester (+ SmokeTester2 for non-owner test), server Leaf 26.3-27 @25566. Final state: PE jar restored, server left RUNNING with this jar.

| # | Item | Result | Evidence |
|---|------|--------|----------|
| 1 | Not a player | PASS | `getOnlinePlayers()=[SmokeTester]` only; client tab list = SmokeTester only; no bot join lines in server log (only owner joins). (Limitation: BetterModel/LoginCore log-grep quotes not captured in this run; online-players/tab/join-line checks recorded.) |
| 2 | Sword damage + knockback | PASS | Unblocked charged sword hit: HP 20->17.888; bot displaced -4.115->-5.144 (knockback); rapid axe samples showed per-tick X velocity -0.24/-0.13. |
| 3 | RF1 sustained shield | PASS | Regen off, 4 full-charge sword hits at ticks 37075/37108/37141/37174 and again 41477->41611 (134 ticks = 6.7 s): HP stayed exactly 20.0, `isBlockingTracked=true` throughout. Blocking survives well past 1 tick with the value-1 nudge. (Note: `getActiveItem()`/`getActiveItemRemainingTime()` sample as AIR/0 on the mannequin between ticks despite damage being fully blocked.) One early hit during shield (re)raise after the void-death/re-show anomaly leaked 1.11 dmg — block-delay window, not sustained-blocking failure. |
| 4 | RF1 axe stun | PASS | Axe hit while blocking: HP 20->17.2, tracked=false, stunned=true, `stunUntil=53502` (tick 53403+99). Rapid stunned hits: stunUntil fixed at 55527 across 3 samples (no refresh). After expiry (tick 55798 > 55527): tracked blocking true again (recovery). (Limitation: stun samples recorded without per-hit timestamps; 53502->55527 transition not broken out hit-by-hit in this run.) |
| 5 | RF3 totem refill | **FAIL** | Pop itself works (3 live pops): HP->1, hand totem consumed, `EntityResurrectEvent` fired (HAND, cancelled=false). But same-hand refill NEVER runs live: main hand stays AIR and reserve totem count never decrements (stayed 2, then 1, across pops; sample after 2.5 s delay identical). Direct `bot.onTotemPop(HAND)` and synthetic `callEvent(EntityResurrectEvent)` DO refill correctly (reserve 2->1, hand=totem) — so refill logic is fine; live event-driven invocation/timing is broken. Routes to Task 4 (PracticeListener.onBotResurrect) / Task 2 (onTotemPop wiring). |
| 6 | RF2 explosions/projectile/auth | **FAIL (anchor only)** | Crystal in bounds: PASS — `EntityDamageByEntityEvent` cause ENTITY_EXPLOSION damager=end_crystal finalDamage=59.7 cancelled=false (lethal -> death/respawn, session continued). Primed TNT in bounds: PASS — cause BLOCK_EXPLOSION damager=tnt finalDamage=18.27, HP 20->2.73. Owner projectile: PASS — cause PROJECTILE damager=arrow (shooter=owner unwrapped) finalDamage=0.928 HP 20->19.072. Non-owner cancellation tested via that player's launched arrow (shooter=SmokeTester2), not direct melee (the bot is invisible to non-owners): HP unchanged 19.072 (cancelled). Out-of-bounds TNT (bot teleported to x=30, bounds radius 24): HP unchanged 20 (cancelled). **Anchor: FAIL.** Client interact on respawn anchor never explodes it in the practice world OR the main world on this Leaf build (PlayerInteractEvent RIGHT_CLICK_BLOCK uncancelled, block intact); in the practice dimension the anchor even CHARGES with glowstone (charges=1), i.e. dimension type treats anchors as working. `createExplosion` at the anchor block produced **EntityDamageEvent, cause=CUSTOM, damager=null, cancelled=true** (bot HP unchanged 20) — the listener only allows BLOCK_EXPLOSION-in-bounds, so CUSTOM-shape explosions are cancelled. Authentic anchor-explosion shape (expected EntityDamageEvent/BLOCK_EXPLOSION/null damager in an overworld-type dimension) could not be produced in-dimension to verify the allow path. **Ruled accepted limitation:** respawn anchors only charge in the practice dimension type (verified live), so no authentic anchor explosion occurs in-session; synthetic createExplosion arrives as EntityDamageEvent cause CUSTOM with null damager and stays cancelled under the no-blanket-allow attribution rule. Crystal/TNT/projectile paths PASS. Authentic anchor drills would need a dimension-type change (separate follow-up). |
| 7 | RF3 kit GUI + editor | PASS | Kit GUI: personal->public switch (slot53), Netherite OP (slot2) applied: label starter->Netherite OP, offhand shield->totem, reserve changed (16 gapples/pearls, xp bottles...). Editor: clearing template slot0 + Save persisted (reopen: slot0 empty, bot main=AIR, label=custom); restoring sword via clone + Save -> bot main=sword. Dupe guards with 7 real gold ingots: shift-click template (cursor kept 7), number-key swap over template (blocked, hotbar unchanged), double-click player stack (collected 7, total real still 7) and double-click template with gold cursor (template clone by design, real total still 7, inv count verified 7 after Save). Save button (StaticPane) worked alongside GuiGuard. |
| 8 | Starter kit | PASS | Bare summon: netherite sword main, shield offhand, full netherite armor; reserve bow/16 arrows/4 splash/8 apples/4 pearls/2 totems; label=starter. |
| 9 | Natural regen | PASS | GUI toggle on: HP 15->16 (immediate) ->17 at +91t ->18 at +182t. Measured samples imply ~91 ticks/HP including tool-call sampling lag; the nominal regen period in code is 80 ticks (1 HP/4 s), and the ~11-tick excess here is sampling latency, not the heal period itself. GUI toggle off: HP flat 15.0 over 182 ticks. |
| 10 | RF4 death/respawn | PASS | Lethal sword hit (no totem in hand): entity e11aa14f->b76bce21 (new), HP 20 at anchor (0,100,0.5), full gear re-equipped, dropped items near death spot = 0 (gear not scattered), stable bot UUID 3e1081c2 unchanged, session continued. Post-respawn hit damaged the NEW entity (target uuid=b76bce21, HP 20->19.24) — no stale mapping. (Crystal-lethal earlier also showed an intermediate extra respawn entity churn before settling stable.) (Limitation: respawn-next-tick timing not tick-stamped in this run; fresh entity + HP20 at anchor recorded.) |
| 11 | Interact cancelled | PASS | `PlayerInteractAtEntityEvent` on mannequin cancelled=true (both hands), rightClicked=mannequin. |
| 12 | Leave/reset/despawn | PASS | Client-placed stone restored to AIR by Reset (slot47) + "Arena reset." chat (setType-placed diamond block persisted — journaling only records player block changes, by design). Despawn (slot11): session bot=null, mannequins in world=0, registry=0. Leave (slot51): session ended, player back in overworld, bots=0. |
| 13 | RF5 PacketEvents absent | **FAIL (refill sub-item only)** | PE jar moved to server-root `.bak`, server restarted: `practice: enabled.`, Shield Sync Bukkit-ping fallback active, antitotemghost/fastercrystals/shieldfixes correctly off. Summon works (starter), sword damage works (20->18.888). Totem pop occurs but refill STILL does not run (reserve stays 2, hand AIR) — identical to PE-present run, so PE/antitotemghost is not the cause of the #5 failure. PE jar then restored and server restarted; final state: PE present, this jar deployed, server RUNNING. |

**Anchor event-shape finding (RF2):** observed shapes — crystal/TNT: `EntityDamageByEntityEvent` (damager=explosive entity); anchor via API explosion: `EntityDamageEvent` cause **CUSTOM**, damager=null, **cancelled** by PracticeListener auth. No authentic anchor explosion could be produced in the practice dimension (anchors charge there instead of exploding).

**Routed-back fixes:** #5/#13-refill -> Task 4/2 (live resurrect->refill wiring; manual/synthetic invocation works, live event path does not) — **since fixed and re-verified in the targeted rerun below (9523e28).** #6-anchor: **ruled accepted limitation** — respawn anchors only charge in the practice dimension type (verified live), so no authentic anchor explosion occurs in-session; synthetic createExplosion arrives as EntityDamageEvent cause CUSTOM with null damager and stays cancelled under the no-blanket-allow attribution rule. Crystal/TNT/projectile paths PASS. Authentic anchor drills would need a dimension-type change (separate follow-up).

Counts: 10 PASS / 3 FAIL (#5, #6-anchor, #13-refill-subitem) / 0 NOT RUN.

---

## Targeted rerun (refill fix, HEAD 9523e28)

`.\gradlew.bat clean check shadowJar` PASS at `9523e28`; deployed by absolute path + restart. Real client SmokeTester, lethal damage by charged netherite-sword hits (bot HP pre-set to 0.5 via server_eval, natural regen off for measurement; vanilla totem Regen II then heals HP 1->~3 between hit and sample in all pops).

- **#5 totem refill (PE present): PASS.** Kit loaded via GUI (public Netherite OP: totem in offhand, reserve totems=2, ping=0). Pop 1 (offhand): HP 0.5 -> pop -> 1 (sampled 3 after regen effect), offhand refilled `TOTEM_OF_UNDYINGx1`, reserve 2->1 (exactly one). Pop 2 (offhand, after repositioning; first attempt missed from knockback range): resurrect events recorded (2x OFF_HAND), offhand refilled again, reserve 1->0. Repeatable.
- **Ping 100 ms pop: PASS.** Ping raised 0->25->50->70->100 ms via GUI slot 28, OP kit reloaded (reserve back to 2). Pop: offhand refilled, reserve 2->1.
- **#13 refill sub-item (PE absent): PASS.** PE jar moved aside (.bak at server root), restart: log `practice: enabled.`, antitotemghost off (not installed). Starter summon; totem placed in main hand via server_eval (recorded method; reserve totems=2). Lethal hit: HP->1 (sampled 3), main hand refilled `TOTEM_OF_UNDYINGx1`, reserve 2->1 exactly. PE jar restored + restart; final state: server RUNNING with PE present and the 9523e28 jar.

Earlier full-run results stand except #5 and #13-refill, which now PASS. #6-anchor remains FAIL as recorded above (not in targeted scope; ruled accepted limitation — see #6 row).
End state after the PE-absent test: session/bot end state not recorded in targeted rerun (server was restarted with PE restored and left running; client stopped cleanly).

**Final: 12 PASS / 1 FAIL (#6-anchor, ruled accepted limitation)**
