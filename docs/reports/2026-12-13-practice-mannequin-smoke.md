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

## Rerun (2026-12-14) � ABORTED mid-run

Aborted on controller instruction: another session took over the live test
server. The earlier results above are preserved unchanged; this section
records only what the rerun established before the abort. **Not a PASS.**

- Build/deploy done by this rerun: `.\gradlew.bat check` PASS and
  `.\gradlew.bat clean shadowJar` PASS at commit `39a2ddc`; jar copied
  (absolute path, 5,104,542 bytes) to `plugins\pvp-core-1.0.0.jar`;
  `TestServer.ps1 restart` run once by this rerun (~00:38, log showed
  `practice: enabled.`, Craftwire `server-4`).
- Real client `SmokeTester` started and logged in (LoginCore); `/practice`
  opened the Practice GUI; **Summon bot (slot 11) now works** � mannequin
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
