# Citizens practice-bot follow-up smoke report (2026-12-15, Task 14 run 2026-12-16)

Worktree: `C:\Projects\.worktrees\pvp-core-citizens-followup` (branch `fix/citizens-practice-followup`)
Code under test: `306fe0f` (HEAD at run time)
Server: `C:\Tools\global-test-server-26.3` (Leaf **26.3-39**, Java 25, MC 26.3, offline; differs from the 26.3-27 / 8-jar text in GLOBAL_TEST_SERVER.md — environment drift)
Jars at run time: Citizens 2.0.45-b4282 (API pinned to `citizensapi-2.0.45-20261209.024542-1`), LoginCore 1.0.0,
PacketEvents 2.14.0, BetterModel 3.8.0, WorldGuard 7.0.20, WorldEdit 7.4.6, Multiverse-Core 5.8.2,
battlegrounds-core, Craftwire 0.11.2, DeveloperMCP 2.0.0, MinecraftMcp 0.1.0, pvp-core (worktree shadowJar, SHA-256 `EEDC1D52...BAEEA5`).
Pre-task14 snapshot: `baselines\pre-task14-20261216-20261216-040921` (kept).

The pvp-core jar was built in the worktree (`./gradlew shadowJar`) and copied to `plugins\pvp-core-1.0.0.jar`
(`TestServer.ps1 deploy pvp-core` builds from the main repo, which does not have this branch). The server
ran the new code: the `practice: bot backend Citizens (...)` / `... Mannequin (Citizens is not installed)` log
lines exist only in this branch. The Craftwire hub (7777) was down at start and was restarted
(`npx -y craftwire@0.11.2 serve`); the server plugin reconnected as `server-1`/`server-2`/`server-3` across restarts.

No production code was changed in this task. One live failure was found (row 3) and is recorded, not fixed.

## Matrix

| # | Row | Result | Measured value | Method |
|---|---|---|---|---|
| 1 | Backend auto=Citizens, owner-only visibility incl. late joiner | **PASS** | log `practice: bot backend Citizens (Citizens 2.0.45-SNAPSHOT (build 4282); Citizens is installed and supported)`; entity `EntityHumanNPC$PlayerNPC`, id 226; owner `canSee=true`, late-joining viewer `ViewerT14` `canSee=false`; `onlinePlayers` contained only the owner | plugin-bot owner `OwnerT14` (LoginCore `/register`+`/login`), `/practice void`, GUI slot 11 summon; `server_eval` |
| 2 | Recreation repro: Citizens despawn/respawn, rebind on new entity | **PASS** | old id **226** → new id **422**; `pvpcore_practice_bot` metadata present on the new entity; equipment restored visible (`NETHERITE_SWORD`/`SHIELD`); `manager.botByEntityUuid(newUuid)` found the bot; owner `canSee=true`, viewer `canSee=false`; shield re-raised (`blocking=true`, remaining 71938); owner sword hit on the recreated entity **20 → 12 = 8.0** with LoginCore present | `npc.despawn()` then `spawn(loc, SpawnReason.RESPAWN, …)` via reflection in `server_eval` (Citizens classloader); gameplay `bot_action attack` by owner UUID |
| 3 | Spawn immunity boundary + respawn breaker | **FAIL** (immunity PASS, breaker/respawn FAIL) | immunity: `+5 hp 20→20`, **`+19 hp 20→20`**, **`+20 hp 20→12` (8.0)** — exact boundary, tick-scheduled. Breaker: lethal hits (eval 200-damage and a real gameplay sword kill 5→0) despawned the NPC (`entity=null`, `isSpawned=false`) but `RespawnBreaker.deaths` stayed **0**, no respawn within 350+ ticks; Craftwire events show 2× `PlayerDeathEvent` (“PracticeBot was slain by OwnerT14”) and **0× `EntityDeathEvent`**. So `PracticeListener.onBotEntityDeath(EntityDeathEvent)` never fires for the Citizens PLAYER NPC and `respawnBot`/breaker backoff never engages. The bot also fell into the void once (knockback) with the same no-respawn outcome. | `BukkitRunnable` tasks scheduled at `spawnedAtTick+5/+19/+20` calling `entity.damage(8, owner)` (unarmored, shield off); breaker probe timer; gameplay kill via `bot_action attack`; breaker state read by reflection |
| 4 | Closed-loop shield + elapsed≥5 production math | **PASS** | elapsed set to 8 (remaining 71992): sword blocked **0** (20→20). Elapsed 0 (remaining 72000, read back 71998 two ticks later): full **8.0** (20→12). External `clearActiveItem()` at elapsed 100: bot re-raised on its own (`blocking=true` again) and the next sword hit was blocked **0** | `startUsingItem(OFF_HAND)` + `setActiveItemRemainingTime(72000−elapsed)` in eval, gameplay `bot_action attack`; interrupt via external `clearActiveItem()`, wait, re-probe |
| 5 | Hand matrix | **PASS** | starter defaults: main `NETHERITE_SWORD`, off `SHIELD` raised (`blocking=true`), reserve totems **2**. Explicit mainhand totem: main `TOTEM_OF_UNDYING` proactively equipped from reserve (reserve 2→**1**, sword displaced into reserve), off `SHIELD`. Double-totem on (auto-shield on): both hands totem, after ticks `blocking=false`, active item `AIR` (shield never raised; one stale `blocking=true` read at the equip instant cleared next ticks). Double-totem off + AUTO + reapply: shield back offhand and re-raised (`blocking=true`) | `BotSettings` setters + `bot.applyKit(kitContents)` in eval, equipment/reserve readback, waits between toggles |
| 6 | Stun outcome | **PASS** | blocking axe hit: **0 damage**, `isShieldStunned=true`, `shieldDisabledUntilTick − now = 99` (gameplay swing) / **100** (eval-damage repeat); sword follow-up while stunned **20 → 12 = 8.0**. Not-blocking axe hit (clean window): **20 → 10** landed, `isShieldStunned=false`, `disabledUntil` unchanged (0); after re-enabling auto-shield and re-raising, sword hit blocked **0** | gameplay axe swing; follow-up value via same-tick eval `entity.damage` (method noted: full 8.0 not obtainable by gameplay swing due to plugin-bot attack-cooldown weak swings, cf. 1.692 observed once) |
| 7 | Immovable / Mannequin fallback (Citizens jar removed, restart) | **PASS** | log `practice: bot backend Mannequin (Citizens is not installed)`; entity `CraftMannequin`, `isImmovable=false`. KB off: teleported +6y (106) → fell to platform y=100 `onGround=true`; `KNOCKBACK_RESISTANCE` base **1.0**; sword hit displacement **0.0**. KB toggled on live: attribute **0.0**; sword hit displacement **1.99** blocks (−x, away from owner) | Citizens jar moved aside, `TestServer.ps1 restart`, owner summon; drop test by teleport, displacement measured from location readback after gameplay hits |
| 8 | Hurt flash visual (#175) + spear | **PARTIAL** | relay on, unblocked: hp 20→12, `lastHurtFlashTick` advanced to the damage tick, hidden-client bot entity (id 965) `hurtTime=10`. Blocked control: hp unchanged, flash tick unchanged, `hurtTime=0`. Relay off (`setHurtFlashSink(null)`): flash tick correctly suppressed, **but client `hurtTime` was still 10** on both eval-driven and real client gameplay-swing hits — the plan pin expected 0, so in this stack the vanilla hurt packet evidently also reaches the client and relay on/off cannot be distinguished by `hurtTime` alone. Recordings captured (`.superpowers/sdd/task14-hurt-unblocked.mp4` ~108 ms, `task14-hurt-blocked.mp4`) are too short to confirm the rendered red flash by eye; `hurtTime=10` is the state that renders it. **#175 stays open.** Spear: **N/A** — no `SPEAR` material on 26.3; 26.4 not run (brief does not require `runServer264`). Capture identity deviation: `AgentView` is a premium-owned name (join rejected), so the hidden client joined as `T14Client` and owned the session | hidden Craftwire client (`client_process start`), `record start/stop`, `server_eval` damage + sink toggle, `client_eval` `hurtTime` readback, client `gameMode.attack` gameplay swing |
| 9 | Regen pin | **PASS** | natural-regen off: damaged Citizens bot hp **10 stayed 10** over 339 ticks, `food=17`, `saturation=0` throughout. Regen on: hp **10 → 15** over 377 ticks (plugin +1/80t heal), food/sat still 17/0 | settings toggle in eval, `setHealth(10)`, timed waits, readback |
| 10 | Cleanup cycles ×3 + reload with live bot | **PASS** | 3 summon/despawn cycles: `mgr.bots()` 1→0 each time, session bot null, distinct NPC UUIDs per cycle, **no playerdata/stats/advancements files for any of the 11 NPC UUIDs** seen this run (`world\players\…` included). `/pvpcore reload` with a live bot (owner op’d via eval): reload message “Configuration successfully reloaded”, the practice reload itself ended the session (“Practice session ended”), `mgr.bots()=0`, no entities left at the arena, exceptions total **0** before and after. Citizens restart log after restore: `Loaded 0 NPCs` | eval summon/despawn loop; reload via gameplay command; filesystem scan by UUID; Craftwire `exceptions`/`world_query` |

## Failure detail (row 3, not fixed)

Repro: summon a Citizens practice bot, strip armor, land a lethal hit (sword swing or
`entity.damage(200, owner)` after spawn immunity). The NPC dies (`PlayerDeathEvent` fires,
Citizens despawns it), but the bot is never respawned: `PracticeSession.bot()` keeps the stale
`PracticeBot` whose body resolves to a null entity, `mgr.bots()` still contains it, and the
`RespawnBreaker` death count stays 0 — so the 5-deaths/100-ticks backoff can never engage live.
Recovery in this run was manual (`manager.despawn` + `summon`). The same applies to void falls.
Mannequin death was not tested this run (row 7 tested it alive only).

## Exceptions captured

Craftwire `exceptions` total was **0** at every checkpoint this run (start, after Citizens-off
restart, after restore). The pre-existing BetterModel/WorldGuard eval-damage traces from the
2026-12-15 smoke report did **not** reproduce despite extensive eval- and gameplay-driven damage.

## Final server state

Server running: Leaf 26.3-39, Citizens 2.0.45-b4282 **present**, LoginCore present, all 12 jars
enabled (instance `server-3`), TPS ~20, MSPT 0.74 at final read. No plugin bots, no hidden
client, no practice sessions, no practice bots (`bot_list` count 0, `mgr.bots()=0`,
`sessions=0`, 0 players online). `TestServer.ps1 verify` fails on pre-existing drift unrelated
to this run (58 rotated logs; legacy player files from earlier tasks in `world\players\`) —
NPC files are absent for every UUID used here. Snapshot `pre-task14-20261216-20261216-040921`
kept; no snapshots deleted. Evidence clips: `.superpowers/sdd/task14-hurt-unblocked.mp4`,
`.superpowers/sdd/task14-hurt-blocked.mp4` (gitignored `.superpowers/` tree, local only).

## Addendum (post-Task-14 fix): Citizens bot death respawn

Fixed after Row 3: `fix(practice): respawn Citizens bots on player death` (`3d16a90`). Root cause
correction: `PlayerDeathEvent` does not declare its own `getHandlers`, so it inherits
`EntityDeathEvent`'s HandlerList and the MONITOR handler did receive it; the miss was the bot
lookup, because `CitizensBotBody.entityUuid()` returns null once Citizens despawned the NPC.
Fix: resolve at LOWEST while the dying entity exists, and remember the last live entity UUID on
the bot as a fallback; drops/exp clearing and the respawn CAS are shared by both death handlers.

Live re-verify (Leaf 26.3-39, Citizens 2.0.45-b4282, worktree jar SHA-256 `38A2CE39...503D0`;
snapshot `pre-task15-fix-20261216-043808`):

- Citizens bot: lethal hit -> PlayerDeathEvent -> respawned entity 245 -> **249**, breaker
  `deaths=1`, session still owns the bot, new entity valid.
- Lethal hit while a totem was in hand: totem saved it (health restored, no death, breaker
  unchanged) - vanilla behavior unaffected.
- Second death after the 100-tick breaker window: window reset then `deaths=1`, respawned entity
  **253**, session alive (the breaker counts inside a window, not lifetime deaths).
- Mannequin fallback (`bot-backend: mannequin` + `/pvpcore reload`): MANNEQUIN 557 -> lethal ->
  respawn **558**, `deaths=1`, session alive.
- Not feasible this run: 5 deaths inside 100 ticks to observe the backoff delay (tool latency and
  auto-totem refills between kills); the increment path itself is verified above.
- Cleanup: config restored to `auto` + reload, `bots=0 sessions=0`, Citizens NPC registry 0, no
  players online, Citizens still present.

