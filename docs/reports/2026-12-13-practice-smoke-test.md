# Practice system smoke test - 2026-12-13

Environment: global test server (`C:\Tools\global-test-server-26.3`, Leaf 26.3-27, Java 25),
pvp-core 1.0.0 built from `master` (e5f3513), PacketEvents 2.14.0, LoginCore 1.0.0 (ENFORCE),
BetterModel 3.8.0. Real client via Craftwire (`SmokeTester`), pvp-core practice module enabled,
NMS bridge resolved on 26.3.

## Passed

- `/practice` opens the practice GUI and enters the void arena (pocket dimension world
  `pvpcore_practice`, platform built, player teleported to platform center).
- Summon bot: fake `ServerPlayer` spawns through `BotNmsBridge` (`PracticeBot[local] logged in
  with entity id ...`).
- Load kit via GUI: public kit (Netherite OP) applied to the bot - netherite armor in all four
  armor slots, sword/bow/potions/totems/shield in inventory, totem in offhand.
- Reset arena: "Arena reset." message, no error.
- Leave: player teleported back to the overworld, session and bot registry emptied, bot removed
  from online players.

## Failed / confirmed bugs

1. **Bot is a real player to every plugin.** While summoned,
   `Bukkit.getOnlinePlayers()` contains `PracticeBot`. BetterModel logged
   `Unable to load PracticeBot's data` the moment it joined. Auth/chat plugins see it exactly
   like a real player - this is the compatibility problem reported by the owner.
2. **Bot takes no damage.** `bot.damage(5)` leaves health at 20; repeated player sword hits
   (crosshair confirmed on the bot via `player_state.target` and `rayTraceEntities`) leave
   health at 20 and velocity `0,0,0`, `noDamageTicks` 0. `isInvulnerable()` stays `true` even
   though the NMS handle reports `false` and `abilities.invulnerable` is `false`;
   `PracticeBot.tick()`'s `setInvulnerable(false)` does not clear it, and `setGameMode` does not
   either. Consequence: no knockback, no totem pops, no shield-stun drills - the combat half of
   the practice system is untestable and inert.
3. **Shield never blocks.** With auto-shield on and a shield in the bot's offhand,
   `isBlocking()` stays `false`; active item remaining time sits at 72000 and the merged
   "nudge use-item remaining time" fix only subtracts 5 from 72000, which never reaches the
   block delay.
4. **Summoned bot has an empty inventory** (no armor, no shield, no totem) unless a kit is
   loaded manually through the GUI - there is no starter kit fallback.
5. **Auto-shield is inert with the shipped Netherite kit**: the kit puts the shield in hotbar
   slot 11 and the totem in the offhand, and `hasShield()` only checks main hand / offhand.

## Notes

- Test player suffocated once when teleported to the platform at y=100; not investigated
  further (likely a block at that spot). Death ends the practice session and removes the bot,
  which is expected behavior.
- Java bots from the Craftwire bot runner fail on 26.3
  (`NoSuchMethodError: ClientboundUpdateTagsPacket.getTags()`); the hidden client was used
  instead.

## Suggested next step

Decide the bot entity architecture before fixing 2-5: the invulnerability and the
"looks like a real player" problem both come from the fake `ServerPlayer` approach.
