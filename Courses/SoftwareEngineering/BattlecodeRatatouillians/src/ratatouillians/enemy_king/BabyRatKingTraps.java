package ratatouillians.enemy_king;

import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.TrapType;

import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.BotLog;

/**
 * BabyRatKingTraps - king hunters attack the enemy rat king with rat traps (see KingTrapRing).
 *
 * A trap only fires when the king MOVES next to it, and one step can fire up to 11 traps of a full
 * ring (50 damage each against the king's 600 health). So the plan is to surround the enemy king's
 * body with traps and let its own movement do the damage. Each turn a hunter that can see the enemy
 * king either places a trap on a ring tile it is standing next to (a baby rat can only place on an
 * adjacent tile), or walks toward the best ring tile that still needs one.
 *
 * Triggering a rat trap starts a backstab (the engine treats the trap's owner as the backstabber),
 * and the rules then stop us placing cat traps. Set ENABLED = false to leave the hunters biting
 * exactly as before. Each robot runs its own copy of this code.
 */
public final class BabyRatKingTraps {

    private BabyRatKingTraps() {
    }

    // ---- Settings ----

    /** Master switch. false = hunters behave exactly as before (they never place rat traps). */
    static final boolean ENABLED = true;

    /** Do not lay traps before this round. */
    static final int START_ROUND = 0;

    /** What a hunter did this turn, and what it should do next. */
    static final class Step {
        /** A trap was placed: the turn is used up. */
        final boolean placed;
        /** Where to walk next to place a trap, or null (nothing to walk to). */
        final MapLocation walkTo;
        /** True if biting the king is fine now: traps are off, finished, or cannot be afforded. */
        final boolean bitesAllowed;

        Step(boolean placed, MapLocation walkTo, boolean bitesAllowed) {
            this.placed = placed;
            this.walkTo = walkTo;
            this.bitesAllowed = bitesAllowed;
        }
    }

    /** No trap work to do: carry on as a plain hunter. */
    static final Step NONE = new Step(false, null, true);

    /** True if a trap can be paid for out of cheese our kings will not need to eat (UpkeepBudget). */
    public static boolean affordable(RobotController rc) throws GameActionException {
        return UpkeepBudget.canSpend(rc, TrapType.RAT_TRAP.buildCost);
    }

    /**
     * One turn of trap work for a hunter. 'enemyKing' is the center of an enemy king this rat can
     * see right now, or null.
     */
    static Step run(RobotController rc, MapLocation enemyKing) throws GameActionException {
        if (!ENABLED || enemyKing == null || rc.getRoundNum() < START_ROUND) {
            return NONE;
        }
        if (!affordable(rc)) {
            return NONE;   // no cheese for traps: biting is allowed instead
        }
        MapLocation[] ring = KingTrapRing.ordered(enemyKing, rc.getLocation());

        // 1) Place a trap on the best ring tile we can reach from here.
        if (rc.isActionReady() && placeOnRing(rc, ring, enemyKing)) {
            return new Step(true, null, false);
        }

        // 2) Otherwise walk toward the best ring tile that still needs a trap.
        for (MapLocation tile : ring) {
            if (needsTrap(rc, tile)) {
                return new Step(false, tile, false);
            }
        }
        // Every ring tile is trapped or blocked: the ring is finished, so biting is fine.
        return NONE;
    }

    private static boolean placeOnRing(RobotController rc, MapLocation[] ring, MapLocation enemyKing)
            throws GameActionException {
        for (MapLocation tile : ring) {
            if (rc.canPlaceRatTrap(tile)) {
                rc.placeRatTrap(tile);
                BotLog.spend(rc, "HUNTER_RAT_TRAP", TrapType.RAT_TRAP.buildCost, tile);
                BotLog.log("Hunter " + rc.getID() + " placed a rat trap at " + tile
                        + " around the enemy king at " + enemyKing + " on round " + rc.getRoundNum()
                        + " | our rat traps: " + rc.getNumberRatTraps());
                return true;
            }
        }
        return false;
    }

    /** True if a trap could still go on this tile: on the map, open, no trap yet, nobody standing on it. */
    static boolean needsTrap(RobotController rc, MapLocation tile) throws GameActionException {
        if (!rc.onTheMap(tile)) {
            return false;
        }
        if (!rc.canSenseLocation(tile)) {
            return true;   // not visible yet: assume it is open
        }
        MapInfo info = rc.senseMapInfo(tile);
        if (!info.isPassable()) {
            return false;
        }
        TrapType trap = info.getTrap();
        if (trap != null && trap != TrapType.NONE) {
            return false;
        }
        return !rc.canSenseRobotAtLocation(tile);
    }
}
