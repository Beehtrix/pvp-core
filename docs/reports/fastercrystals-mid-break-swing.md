# FasterCrystals: mid-break swing guard is inconsistent

**Component:** `org.pvpcore.mechanic.fastercrystals.CrystalAttackListener`
**Location:** `handleSwingUnsafe`, `src/main/java/org/pvpcore/mechanic/fastercrystals/CrystalAttackListener.java:180-208`
**Severity:** Medium (wrong hit/no-hit decisions, both directions)
**Status:** Open - documented only; no fix attempted because the intended behaviour is ambiguous.

## Summary

The "mid-break swing" guard does not do what its comment says:

```java
// Mid-break swings should not attack; only the start of a click may.
if (previous != AnimPacket.START_DIGGING && previous != AnimPacket.ATTACK) { ... return; }
```

This check is nested inside `if (blockHit != null && blockHit.getHitBlock() != null)`,
so it only runs when a block is hit by the eye raytrace **in front of** the crystal.

## Expected vs actual

| Situation | Expected (per comment) | Actual |
|---|---|---|
| Mining a block, no block between eye and crystal | Swing must not attack | **Attacks** (guard never runs) |
| Normal attack swing, `previous == MISC`, block behind crystal | Attack allowed | **Skipped** |
| Normal attack swing, `previous == ATTACK`, block behind crystal | Allowed | Allowed |

## Reproduction

1. Enable `fastercrystals` and stand next to a crystal.
2. Hold left-click mining on a block that is *not* between your eyes and the crystal (e.g. mine a floor block while looking at the crystal). The swing packet still attacks the crystal.
3. Conversely, click a crystal through a wall-adjacent setup where the raytrace finds the block behind it, with `previous == MISC`. The legitimate hit is skipped.

## Root cause

The guard infers "is the player mining" from the previous animation packet, but the
`previous` value also encodes ordinary attack clicks, and the guard is scoped to the
block-hit branch. There is no explicit digging state.

## Suggested fix

Track digging state explicitly from the packet stream (`START_DIGGING` /
`STOP_DIGGING` actions, or `BlockBreakEvent`/`PlayerAnimationEvent` state) and apply
the guard before the block raytrace branch, independent of whether a block was hit.
Keep the existing "crystal spawned this tick" guard.

## Reference

Upstream `mcpvp-club/FasterCrystals` (GPL-3.0), `AnimationListener`:
https://github.com/mcpvp-club/FasterCrystals
