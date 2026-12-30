package ratatouillians.rat_throw;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import ratatouillians.team.BotLog;

/**
 * Baby-rat throwing: pick up ammo, then throw it where it does the most good, once per action.
 *
 * Not carrying: ThrowPickup grabs an adjacent enemy (backstab state only) or, when FeedPolicy
 * allows, one of our own rats to feed to a cat.
 * Carrying: ThrowScan finds what each direction would hit and ThrowScore rates it. We throw when
 * the best line is worth MIN_THROW_SCORE; otherwise an enemy is held (it cannot act while carried)
 * and an ally that no longer has a cat to feed is put down. Before the engine's 10-round auto-drop,
 * or when we are about to die, any non-negative throw is taken, and failing that the rat is dropped
 * on the side away from our king.
 *
 * Bytecodes: one engine call when idle and not action-ready; the ray scan only runs while carrying
 * with the action ready and at least ThrowBudget.SCAN bytecodes left.
 */
public final class RatThrow {

    /** Cheese the bank must spare to feed an ally: its replacement plus cat traps by the cat. */
    public static final int FEED_CHEESE_COST = 50;

    /** A throw must be at least this good unless we are forced to let go. */
    static final int MIN_THROW_SCORE = 20;

    /** Let go before the engine auto-drops the rat in front of us after MAX_CARRY_DURATION rounds. */
    static final int FORCE_THROW_TURNS = GameConstants.MAX_CARRY_DURATION - 3;

    /** Let go when we are this weak; a carried rat would drop wherever we die. */
    static final int LOW_HEALTH = 20;

    private static int carryTurns = 0;

    private RatThrow() {
    }

    public static void reset() {
        carryTurns = 0;
    }

    static int carryTurns() {
        return carryTurns;
    }

    /** Runs the throw step for this turn. Returns true if it used the action (carry, throw or drop). */
    public static boolean run(RobotController rc, RobotInfo[] robots, MapInfo[] tiles,
            MapLocation ownKing, boolean bankHealthy) throws GameActionException {
        if (rc.isBeingCarried() || rc.isBeingThrown()) {
            return false;
        }
        RobotInfo carried = rc.getCarrying();
        carryTurns = carried == null ? 0 : carryTurns + 1;
        if (!rc.isActionReady()) {
            return false;
        }
        if (carried == null) {
            return ThrowBudget.has(ThrowBudget.PICKUP)
                    && ThrowPickup.tryPickup(rc, robots, ownKing, bankHealthy);
        }
        return ThrowBudget.has(ThrowBudget.SCAN) && release(rc, robots, tiles, ownKing, carried, bankHealthy);
    }

    private static boolean release(RobotController rc, RobotInfo[] robots, MapInfo[] tiles,
            MapLocation ownKing, RobotInfo carried, boolean bankHealthy) throws GameActionException {
        boolean enemy = carried.getTeam() != rc.getTeam();
        if (!enemy && !FeedPolicy.allowed(robots, rc.getTeam(), ownKing, bankHealthy)) {
            return drop(rc, ownKing);
        }
        ThrowScan.scan(rc.getLocation(), rc.getTeam(), robots, tiles, ownKing,
                rc.getMapWidth(), rc.getMapHeight());
        int index = ThrowScan.best(enemy, !enemy);
        boolean letGo = mustLetGo(rc);
        if (wantsThrow(index, ThrowScan.bestScore(), letGo)) {
            return throwToward(rc, ThrowScan.direction(index));
        }
        return letGo && drop(rc, ownKing);
    }

    static boolean mustLetGo(RobotController rc) {
        return carryTurns >= FORCE_THROW_TURNS || rc.getHealth() <= LOW_HEALTH;
    }

    static boolean wantsThrow(int index, int score, boolean letGo) {
        if (index < 0) {
            return false;
        }
        return score >= MIN_THROW_SCORE || (letGo && score >= 0);
    }

    static boolean throwToward(RobotController rc, Direction dir) throws GameActionException {
        if (rc.getDirection() != dir) {
            if (!rc.canTurn(dir)) {
                return false;
            }
            rc.turn(dir);
        }
        if (!rc.canThrowRat()) {
            return false;
        }
        rc.throwRat();
        carryTurns = 0;
        BotLog.log("RAT_THROW round=" + rc.getRoundNum() + " rat=" + rc.getID() + " dir=" + dir);
        return true;
    }

    /** Puts the carried rat down, trying the side away from our king first. */
    static boolean drop(RobotController rc, MapLocation ownKing) throws GameActionException {
        Direction d = awayFromKing(rc.getLocation(), ownKing);
        for (int i = 0; i < 8; i++) {
            if (rc.canDropRat(d)) {
                rc.dropRat(d);
                carryTurns = 0;
                return true;
            }
            d = d.rotateRight();
        }
        return false;
    }

    static Direction awayFromKing(MapLocation me, MapLocation ownKing) {
        if (ownKing == null) {
            return Direction.NORTH;
        }
        Direction d = ownKing.directionTo(me);
        return d == Direction.CENTER ? Direction.NORTH : d;
    }
}
