# Citizens practice-bot smoke report (2026-12-15)

Worktree: `C:\Projects\.worktrees\pvp-core-citizens-bot` (branch `feat/citizens-practice-bot`)
Code under test: `2e20cee` (HEAD at run time); this report was committed afterwards as `08501a2`, which postdates the verification run
Server: `C:\Tools\global-test-server-26.3` (Leaf 26.3-39, Java 25, MC 26.3, offline)
Jars at run time: Citizens 2.0.45-b4282 (API pinned to `citizensapi-2.0.45-20261209.024542-1`; SHA-256 `DE04E9C1...3746C8` verified), LoginCore 1.0.0,
PacketEvents 2.14.0, BetterModel 3.8.0, WorldGuard 7.0.20, WorldEdit 7.4.6, Multiverse-Core 5.8.2,
battlegrounds-core, Craftwire 0.11.2, DeveloperMCP 2.0.0, MinecraftMcp 0.1.0, pvp-core (worktree shadowJar).
Pre-task8 snapshot: `baselines\pre-task8-20261215-092642` (not deleted).

The pvp-core jar was built from this worktree (`./gradlew shadowJar`) and copied to `plugins\pvp-core-1.0.0.jar`
(`TestServer.ps1 deploy pvp-core` builds from the main repo, which does not have this branch). The server
definitely ran the new code: the `bot backend Citizens (...)` log line exists only in this branch.

## Matrix

| # | Row | Result | Measured value | Method |
|---|---|---|---|---|
| 1 | Backend selection | **PASS** | log: `practice: bot backend Citizens (Citizens 2.0.45-SNAPSHOT (build 4282); Citizens is installed and supported)`; entity `net.citizensnpcs.nms.v26_3_R1.entity.EntityHumanNPC$PlayerNPC`, `isCraftPlayer=true`, NPC spawned, registry 1 | plugin-bot owner `OwnerT8` joined, registered, `/practice void`, GUI slot 11 summon; `server_eval` inspection |
| 2 | Identity: not in onlinePlayers / player list | **PASS** | `onlinePlayersContains=false`, player-list name absent (`onlineNames=[OwnerT8]`) | `server_eval` |
| 2b | Visibility: owner sees, second viewer does not, late joiner hidden | **PASS** | late-joining viewer `Viewer4`: `canSee=false`; owner `canSee=true` | `server_eval` after `bot_spawn` of a second viewer |
| 3a | Sword, no armor | **PASS** | 20 -> 12 = **8.0** | owner gameplay swing (`bot_action attack`), armor cleared, regear off |
| 3b | Full netherite | **PASS** | 20 -> 17.888 = **2.112** | same swing method |
| 3c | Netherite + Protection IV | **PASS** | 20 -> 19.23968 = **0.76032** (expected 0.7603) | same |
| 3d | Shield front, raised 8 ticks | **PASS** | **0** | use-item remaining set to 72000-8 in eval, swing via gameplay |
| 3e | Shield front, 2 ticks warmup | **PASS** | **8** (remaining 72000 at set; a block would need >=5 elapsed ticks) | same |
| 3f | Shield from behind | **NOT VERIFIABLE** | measured **0** (blocked); no-shield control from the same position = **8** | the bot calls `faceNearestThreat` every tick and always faces its owner, so a true "behind" hit cannot be produced with this bot; the 0 is the shield blocking, not a failed swing |
| 3g | Axe vs shield | **PARTIAL** | shield genuinely blocking: hit **blocked (0)**, `isShieldStunned=true`, `shieldDisabledUntilTick - now = 99` ticks; follow-up hit while stunned connected for **1.692** (bot kit armor present) | when the shield was only tracked (not actually using), an axe hit went through for 10 and still stunned |
| 3h | Totem offhand, lethal | **PARTIAL** | health 1 -> attack -> absorption **8**, health 1 (then regen 2); offhand still holds a totem (auto-totem refill), reserve count unchanged at read | `server_eval` + gameplay swing |
| 3i | Spear | **N/A** | no `SPEAR` material in 26.3 | per plan |
| 4 | LoginCore acceptance | **PASS** | with LoginCore: sword/no-armor = **8.0**; without LoginCore jar (restart): same conditions = **8.0** | jar removed/restored around restarts |
| 5 | Hurt flash | **PARTIAL** (packet-level evidence, visual unverified; issue #175 stays open) | unblocked hit: server `lastHurtFlashTick` advanced and hidden client's bot entity `hurtTime` became **10** right after the hit; fully blocked hit: `hurtTime` stayed **0**, no flash tick marked | hidden Craftwire client `T8Client` as owner; no video frames captured, so the rendered red flash is unverified |
| 6 | Cleanup / no playerdata | **PASS** | 5 spawn/despawn cycles: entity invalid after each remove, registry 1 -> 0 each time, tracked bots 0 at end, no `playerdata/*.dat`, `stats/*.json`, `advancements/*.json` for any NPC UUID | `server_eval` loop over the bridge |
| 7 | Cost sanity (8 NPCs) | **PASS** | `server_info` MSPT **0.54** (avg only recorded; no p95/max captured), TPS **20/20/20/20**; 20 s `profile`: busy 31 %, Citizens 19.1 % of samples, pvp-core 0.8 % (budget < 20 MSPT) | 8 PLAYER NPCs created via eval, then destroyed |
| 8 | Fallback without Citizens | **PASS** | log: `practice: bot backend Mannequin (Citizens is not installed)`; entity `CraftMannequin`, valid; took damage (weak swing 1.69); cleanup -> bots 0, sessions 0 | Citizens jar removed, restart, practice summon; Citizens restored afterwards |

## Deviations / notes

- Test server is Leaf **26.3-39** with 11 jars (plan text says 26.3-27 / 8-plugin stack): environment drift, not a code issue.
- Deploy adapted: jar built in the worktree and copied, since `TestServer.ps1 deploy pvp-core` builds the main repo.
- Shield-from-behind is untestable because the bot always faces its owner (`faceNearestThreat`). The expectation in the plan (8) could not be confirmed or refuted.
- Exact "axe -> next hit 8" and "totem consumed" values were obscured by the bot's own regear/auto-totem and by weak swings after teleports. The base unarmored value (8.0) is pinned by row 3a.
- Hurt flash was verified by client-side `hurtTime` (the state that renders the red flash), not by video frames. No `record` output was captured.
- Observed once: the very first Citizens NPC's entity was `DISCARDED` ~45 ticks after spawn while the NPC respawned a same-UUID entity, leaving `PracticeBot` holding a stale `LivingEntity` (fails closed; matches the deferred Task 4 review minor 3). Subsequent spawns stayed valid (463+ ticks) and 5-cycle cleanup was clean.
- Chunk tickets released: not directly measured (no ticket query used); entity/registry checks were clean.

## Residuals / limitations

- The AGENTS.md practice note is **not shipped**: `AGENTS.md` is gitignored repo-wide (`.gitignore:26`) and untracked, so the note exists only in the worktree copy (`AGENTS.md:42`) and could not be committed. The owner must decide where this note should live as a tracked doc.

## Exceptions captured (Task 9, not fixed)

Full stack traces were read from the server exception store (`exceptions {id}`); every Listener / method and exception message below is quoted verbatim from that store, with no paraphrase.

| Exception | Plugin | Listener / method | Trigger (from the stack) | Bot damage applied | pvp-core frame |
|---|---|---|---|---|---|
| `NullPointerException: getEntity(...) must not be null` | BetterModel 3.8.0 | `EntityManager$standardListener$1.damage(EntityManager.kt:148)` | `EntityDamageEvent` fired inside a Craftwire `server_eval` script (GraalJS frames present); Paper logs `Could not pass event EntityDamageEvent to BetterModel` | Unknown for the recorded instance; a fresh live sword hit applies damage (8.0) | **No** |
| `NullPointerException: Cannot invoke "org.bukkit.entity.Entity.getWorld()" because "entity" is null` | WorldGuard 7.0.20 | `RegionFlagsListener.onEntityDamage(RegionFlagsListener.java:119)` | same `EntityDamageEvent` from a Craftwire eval (GraalJS frames present) | Unknown for the recorded instance | **No** |
| `NullPointerException: Cannot invoke "org.bukkit.entity.Entity.getWorld()" because "defender" is null` | WorldGuard 7.0.20 | `WorldGuardEntityListener.onEntityDamage(WorldGuardEntityListener.java:389)` | same `EntityDamageEvent` from a Craftwire eval (GraalJS frames present) | Unknown for the recorded instance | **No** |
| `NullPointerException: location cannot be null` | Citizens 2.0.45-b4282 | `CitizensNPC.spawn(CitizensNPC.java:298)` via `NPCCommands.lambda$create$1` | Citizens `/npc create` command task (`Task #222 ... generated an exception`) | n/a (NPC creation, not damage) | **No** |

Reproduction attempt in this run (all on a live Citizens PLAYER practice bot, full stack available):
owner sword hit with weak swing (HP -1.856), full-strength swing (HP -8.0), `entity.damage(5.0)` and
`entity.damage(5.0, owner)` from `server_eval`, and damage on a stale removed NPC reference. **None of
them created a new instance** (each group's `count` stayed 1 and `lastSeen` unchanged), so these traces
come from an earlier eval-driven run and could not be reproduced in this configuration. They are
third-party issues in BetterModel/WorldGuard/Citizens and are **not fixed here**.

pvp-core listeners neither add nor remove these exceptions: the throwing listeners belong to BetterModel
and WorldGuard, not pvp-core; no pvp-core frame appears in any trace; and our own MONITOR damage handler
(`PracticeListener.onBotHurtFlash`, `PracticeListener.java:122`) wraps its body in
`catch (Throwable)` with a once-only warning (`PracticeListener.java:138-140`), so it cannot leak an
exception of its own.

## Final server state

Server running: Leaf 26.3-39, Citizens 2.0.45-b4282 **present**, LoginCore present, packetevents 2.14.0,
pvp-core (worktree build). No bots, clients or practice sessions left. Snapshot `pre-task8-20261215-092642`
kept; no snapshots deleted.
