package ratatouillians.agg_attack;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.TrapType;

import ratatouillians.team.BotLog;

/**
 * FightTrap - rat traps laid in the path of an enemy rat that is about to arrive.
 *
 * A rat trap does 50 damage (half a baby rat) and stuns, but only if an enemy walks into it, so
 * the place for one is the tile between a rat and an enemy that is one step short of contact.
 *
 *   Baby rat: with its bite unused and the nearest enemy two tiles away, the rat traps the tile
 *   between them. A rat that carries the price of the trap itself also tries the tile on either
 *   side of that one.
 *   Rat king: the tile an approaching enemy rat is facing, or the one behind it.
 *
 * Cheese: a trap is only bought when the bank keeps the kings' essential food afterwards
 * (FightBudget.bankHasSpare: 500 rounds), also next to a king that is being attacked. A siege
 * can last hundreds of rounds with nobody collecting, and in the first smoke test the defenders'
 * traps alone took the bank down to a few cheese; a bite costs nothing, so below the floor the
 * rats bite instead. Each robot lays at most one trap every TRAP_INTERVAL rounds.
 */
public final class FightTrap {

    public static final int COST = TrapType.RAT_TRAP.buildCost;

    /** Rounds one robot waits between two traps. */
    public static final int TRAP_INTERVAL = 5;

    private static int lastTrapRound = -TRAP_INTERVAL;

    private FightTrap() {
    }

    public static void reset() {
        lastTrapRound = -TRAP_INTERVAL;
    }

    /** May this robot buy a rat trap now? */
    public static boolean mayBuy(RobotController rc) throws GameActionException {
        return rc.isActionReady() && rc.getRoundNum() - lastTrapRound >= TRAP_INTERVAL
                && FightBudget.bankHasSpare(rc, COST);
    }

    /**
     * Baby rat: traps the tile between this rat and an enemy two tiles away.
     * Returns true if a trap was placed.
     */
    public static boolean towardEnemy(RobotController rc, MapLocation enemy)
            throws GameActionException {
        if (enemy == null) {
            return false;
        }
        MapLocation me = rc.getLocation();
        int dist = me.distanceSquaredTo(enemy);
        if (dist <= FightTiles.NEXT_SQ || dist > FightTiles.CLOSE_SQ || !mayBuy(rc)) {
            return false;
        }
        Direction toward = me.directionTo(enemy);
        MapLocation between = me.add(toward);
        if (place(rc, between, "FIGHT_RAT_TRAP")) {
            return true;
        }
        if (rc.getRawCheese() < COST || alreadyTrapped(rc, between)) {
            return false;
        }
        return place(rc, me.add(toward.rotateLeft()), "FIGHT_RAT_TRAP")
                || place(rc, me.add(toward.rotateRight()), "FIGHT_RAT_TRAP");
    }

    /**
     * Rat king: traps the tile the enemy rat is about to step onto, or the one behind it.
     * Returns true if a trap was placed.
     */
    public static boolean inFrontOf(RobotController rc, RobotInfo enemy)
            throws GameActionException {
        if (enemy == null || !mayBuy(rc)) {
            return false;
        }
        Direction facing = enemy.getDirection();
        if (facing == Direction.CENTER) {
            return false;
        }
        MapLocation ahead = enemy.getLocation().add(facing);
        return place(rc, ahead, "KING_RAT_TRAP") || place(rc, ahead.add(facing), "KING_RAT_TRAP");
    }

    private static boolean alreadyTrapped(RobotController rc, MapLocation at)
            throws GameActionException {
        return rc.canSenseLocation(at) && rc.senseMapInfo(at).getTrap() == TrapType.RAT_TRAP;
    }

    private static boolean place(RobotController rc, MapLocation at, String kind)
            throws GameActionException {
        if (!rc.canPlaceRatTrap(at)) {
            return false;
        }
        rc.placeRatTrap(at);
        lastTrapRound = rc.getRoundNum();
        BotLog.spend(rc, kind, COST, at);
        return true;
    }
}
