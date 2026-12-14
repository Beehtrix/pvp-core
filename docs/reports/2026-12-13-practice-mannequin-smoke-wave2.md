# Practice mannequin smoke — wave 2 live verification

## Environment

- Code: master `cd873fa` (Merge PR #165, feat/practice-audit-wave2), worktree
  `C:\Projects\.worktrees\practice-smoke2`, branch `feat/practice-smoke-wave2`.
- Build: `.\gradlew.bat check` PASS (compile + unit tests, mostly FROM-CACHE);
  `.\gradlew.bat clean shadowJar` PASS. Jar `pvp-core-1.0.0.jar`, 5,962,289 bytes,
  built 2026-12-14 20:32:56 local, copied to the test server `plugins\`.
- Server: Leaf 26.3-27 (API 26.3.build.27-alpha), port 25566, PacketEvents 2.14.0 enabled.
  Restarts via `TestServer.ps1 restart` at 20:33 and 20:36.
- Craftwire hub was down; started hidden (`npx craftwire@0.11.2 serve`), `list_instances`
  → `server_info` confirmed instance `global-test-server-26.3`.
- Players online at start: **0** (no one else on the server).
- Real hidden client `SmokeTester` (client-2), logged in with `/login`.
- Log shows `[pvp-core] practice: enabled.` and **no BotNmsBridge resolution** lines.
  Craftwire `exceptions` at end: total 0. No PacketEvents handler exceptions in `logs/latest.log`.

## Results

### T1 Marker lifecycle — PASS

- Before first restart: `pvpcore_practice\.pvpcore-practice` did **not** exist (folder absent).
- After step-2 restart: marker present (0 bytes), no adoption/marker warnings in log.
- Sentinel test: wrote empty `.pvpcore-practice` + `SENTINEL_T1.txt` into the folder, restarted.
  Log: `practice: deleting ephemeral practice world folder ...\pvpcore_practice`.
  After restart: sentinel gone, marker present again, `practice: enabled.` in log.
  Sentinel approach removed cleanly (plugin deleted the whole folder).

### T2 Container/platform restore — PASS (with note)

- Planted CHEST at (0,99,0) in `pvpcore_practice` with 3 diamonds
  (eval inventory `st.update` dropped the items; used `item replace block ... container.0 with diamond 3`).
- Started practice (GUI summon, platform built: center became STONE, chest snapshot taken),
  summoned bot (mannequin).
- Journal sub-check: stone placed via `server_eval setType` at (2,100,0) was **not** journaled
  (still STONE after GUI reset) — expected: journal records player block events only.
  Stone placed by the real client at (0,100,0) (inventory 5→4) **was** restored to AIR by GUI reset (slot 47).
- Leave via GUI slot 51: block (0,99,0) is CHEST again with `ItemStack{DIAMOND x 3}`,
  platform blocks around are AIR, entities in practice world: none, player back in overworld.
- Note: building the platform over the chest drops its contents as items the player picked up
  (advancement "Diamonds!"; player inventory gained 3 diamonds) while the snapshot still
  restores chest+contents on teardown — i.e. contents can duplicate. Flagged, not a restore failure.

### T3 Ping delivery end-to-end — PASS

- Summoned bot (netherite sword + shield), cycled GUI slot 28 to **100 ms** (lore confirmed).
- Real client attack (sword in hand, facing bot 2 blocks east):
  - Bot HP 20 → 18.888 right after hit (damage 1.112).
  - Server velocity immediately after: `(0.24, 0.2008, 0)` — nonzero, eastward/upward.
  - Server position ~1 s later: x 2.0 → 2.371, y 100 → 100.319 (displaced).
  - Client-side entity tracking (`client_eval` mannequin position): x 2.0 shortly after hit →
    x 3.029 on re-sample (velocity packets arrived at the client despite the 100 ms delay).
- No PacketEvents/handler exceptions in log. Ping set back to **0 ms** afterwards (lore confirmed).
- Caveat: the first client sample still showed x=2.0 (sampled <100 ms after the hit, before the
  delayed packet landed); the later sample shows the movement arrived.

### T4 LOCAL crystal — PASS

- Clean run: LOCAL session, bot at (0,111→109.4 falling,0), HP 20; crystal summoned 5 blocks east at (5,112,0).
  Detonated with vanilla `/damage @e[type=end_crystal] 1` (client attack attempts missed —
  bot movement kept crossing the ray, and Bukkit `EnderCrystal` has no `damage()`/`getHealth()` in eval).
- After detonation: crystal gone, **bot HP 20 → 18.707**, player HP 20 → 17.124.
  Explosion damage is **not** cancelled in LOCAL (the pre-#160 behavior is fixed).
- An earlier close-range attempt (crystal 2 blocks away) killed both player and bot
  (`SmokeTester blew up`, session ended, bot removed) — also consistent with damage applying.
- Anomaly: before the first attempt the bot's HP was already 6/20 with the crystal intact and
  no detonation issued; cause not isolated (bot had fallen/moved at spawn). The controlled
  re-run (healed to 20, fixed positions) is the recorded evidence above.

### T5 switchToVoid — PASS

- From LOCAL session at overworld (0,111,0) (session start), GUI slot 47 "Enter void arena"
  (found via `gui_read` in LOCAL mode).
- After click: dimension `minecraft:pvpcore_practice` at platform (0,100,0.5), GUI shows bot
  options (11 Summon bot, 13 Edit inventory, 15 Load kit, 28 Ping, 47 Reset arena, 51 Leave).
- Leave (slot 51): player back in overworld at (0,108,0) — 3 blocks below the recorded LOCAL
  start (0,111,0), within tolerance.

### T6 Quick regression spot-checks — PARTIAL (shield FAIL)

- Sword hit damage + knockback: PASS (see T3; HP 20→18.888, velocity nonzero, displaced). ✔
- Shield block: **FAIL**. Bot frontal, auto-shield ON (GUI slot 30), bot yaw facing player:
  client hits damaged the bot (20→18.888, then 20→17.888 on re-test) and the bot never entered a
  blocking state (`isHandRaised=false`, active item AIR) before or after the engaging hit.
  Subsequent hits in one sequence dealt no damage, but that coincided with reach/aim loss
  (bot knocked to x≈3.27), not a confirmed block. HP did not stay 20 as expected.
- Totem pop + refill: PASS (method caveat: lethal damage applied via `server_eval damage(25, player)`
  rather than client sword hits). Bot with "Netherite OP" kit (offhand totem x1, HP 20) took lethal
  damage → HP 16.4 (popped, effects applied) and offhand refilled to `TOTEM_OF_UNDYING x 1` (reserve -1).
- Arena reset button: PASS (T2 journal restore via GUI slot 47). ✔
- Leave cleanup: PASS (bot entity gone after leave; online players list never shows the mannequin). ✔
- Despawn: PASS (LOCAL bot: mannequins 1 → 0 via GUI "Despawn bot"; `server_info` online = [SmokeTester]). ✔

## Anomalies / notes

1. **Shield spot-check FAIL** (above): auto-shield bot did not raise its shield in frontal client-sword
   tests; `raised=false` throughout. Needs investigation — may be a trigger-condition issue rather
   than a broken mechanic, but the expected "HP stays 20" outcome was not observed.
2. **Container overwrite duplicates contents** (T2 note): platform build drops chest contents as items;
   snapshot restore recreates them. Player can end up with both.
3. **Tester-caused deaths, not plugin defects**: the client's saved location was inside the practice
   void (y≈-199, falling) from a prior session; first join hit the LoginCore timeout and disconnected
   (recovered by client respawn to overworld). Two later suffocation deaths came from console `tp`
   being interpreted in the overworld dimension into terrain. All recovered via client respawn.
4. Eval `setType` block edits are not journaled (journal = player events) — recorded so the
   T2 journal evidence rests on the real client placement.
5. Bot HP 20→6 pre-crystal anomaly (T4) not isolated; controlled re-run passed.

## Cleanup

- Practice session left; client stopped; **server left RUNNING** with the cd873fa jar and
  PacketEvents 2.14.0 enabled, 0 players online, TPS ~20. No code changes made in this task.
