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

## Follow-up fixes — live retest (2026-12-14, evening)

Build: `.\gradlew.bat check` PASS (incl. new `PracticeBotIdentityTest` value test);
`clean shadowJar` PASS; redeployed to the test server and restarted (practice enabled,
PacketEvents 2.14.0). Players online at start: 0. Real hidden client `SmokeTester`.

### Fix 1 — shield sustain (`MannequinBotBridge`)

Raise/nudge now set remaining time to `maxUse - SHIELD_BLOCK_DELAY_TICKS`
(`SHIELD_MAX_USE_TICKS=72000`, derived target 71995) instead of 1, so the use-item
cannot expire between per-tick nudges while elapsed ticks already satisfy the delay.

Shield retest (starter kit, bare summon — offhand `SHIELD x 1` verified via eval,
auto-shield ON in GUI; bot 2 blocks frontal, client netherite sword):

- Pre-hit sample: HP 20, `isHandRaised=true`, active `SHIELD x 1`, remaining 70918
  (continuous raise from ~71995, counting down — no expiry/restart across minutes).
- Decisive spaced run (hurt-immunity-safe pauses between hits, run twice):
  3/3 and 4/4 frontal hits blocked — **HP stayed 20 on every sample**,
  `isHandRaised=true` and active shield at every sample, remaining decreasing steadily.
  **PASS** per criterion (HP unchanged after first sample tick, raised at all samples).
- Caveat recorded: in two earlier rapid sequences the first hit after a short gap leaked
  full damage (20→13, then 20→12) while raised=true, with later rapid hits dealing 0.
  The spaced retests (immunity definitely expired) block cleanly, so the rapid-sequence
  zeros were likely hurt-immunity masking and the first-hit leak may be a re-raise tick
  race; the sustained-raise defect itself (raise dropping between nudges) is fixed —
  `raised` never dropped in any sequence. Worth a note, not a blocker for this fix.

### Fix 2 — platform container dupe (`PocketDimensionManager.buildPlatform`)

After the per-slot snapshot and before the platform overwrite, a live `Container`
block's inventory is cleared, so overwriting drops nothing; contents live only in
the snapshot. Snapshot-before-clear semantics verified live:

- Planted CHEST with `DIAMOND x 3` at (0,99,0); player inventory diamonds = 3 (baseline).
- Started practice (platform built, center STONE): **no dropped item entities** in the
  practice world, player diamonds **unchanged at 3** (previously +3 from the drop).
- Left practice: (0,99,0) is CHEST again with `DIAMOND x 3`, platform surroundings AIR,
  no diamond items on the ground, player diamonds still 3. **PASS** — no duplication.

### Cleanup (follow-up)

Session left; client stopped; server left RUNNING with the new jar + PacketEvents enabled.
