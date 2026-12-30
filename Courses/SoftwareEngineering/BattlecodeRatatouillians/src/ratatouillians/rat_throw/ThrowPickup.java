package ratatouillians.rat_throw;

import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

/**
 * Which adjacent rat to pick up as throwing ammo.
 *
 * Enemy rats: only when the game is NOT in cooperation. Ratnapping an enemy during cooperation
 * starts backstabbing, which changes the scoring for the rest of the match, so we never start it
 * from here. Once backstabbing has begun, enemy rats are free ammo (a carried rat cannot act).
 * The engine itself only allows the pickup if the enemy faces away or has less health.
 * Preference: an enemy that is carrying one of our rats (it drops ours), then the one closest to
 * our king.
 *
 * Our own rats: only when FeedPolicy says a cat is worth feeding. Pick the weakest rat that is not
 * holding cheese, so the sacrifice costs as little as possible.
 */
public final class ThrowPickup {

    /** Adjacent (distance squared) - the engine's carry range. */
    static final int ADJACENT_SQ = 2;

    /** Score bonus for an enemy that is carrying one of our rats. */
    static final int RESCUE_BONUS = 10000;

    private ThrowPickup() {
    }

    /** Picks a rat up if one is worth it. Returns true if a rat was picked up. */
    public static boolean tryPickup(RobotController rc, RobotInfo[] robots, MapLocation ownKing,
            boolean bankHealthy) throws GameActionException {
        MapLocation target = chooseEnemy(rc, robots, ownKing);
        if (target == null && rc.getRawCheese() == 0
                && FeedPolicy.allowed(robots, rc.getTeam(), ownKing, bankHealthy)) {
            target = chooseAlly(rc, robots);
        }
        if (target == null) {
            return false;
        }
        rc.carryRat(target);
        return true;
    }

    static MapLocation chooseEnemy(RobotController rc, RobotInfo[] robots, MapLocation ownKing) {
        if (rc.isCooperation()) {
            return null;
        }
        MapLocation me = rc.getLocation();
        MapLocation best = null;
        int bestValue = Integer.MIN_VALUE;
        for (RobotInfo r : robots) {
            if (!isAmmo(rc, r, me, false)) {
                continue;
            }
            int value = enemyValue(r, ownKing);
            if (value > bestValue) {
                bestValue = value;
                best = r.getLocation();
            }
        }
        return best;
    }

    static MapLocation chooseAlly(RobotController rc, RobotInfo[] robots) {
        MapLocation me = rc.getLocation();
        MapLocation best = null;
        int bestHealth = Integer.MAX_VALUE;
        for (RobotInfo r : robots) {
            if (isAmmo(rc, r, me, true) && r.getRawCheeseAmount() == 0 && r.getHealth() < bestHealth) {
                bestHealth = r.getHealth();
                best = r.getLocation();
            }
        }
        return best;
    }

    /** An adjacent baby rat of the wanted side, not carrying anyone, that the engine lets us carry. */
    private static boolean isAmmo(RobotController rc, RobotInfo r, MapLocation me, boolean ally) {
        if (r.getType() != UnitType.BABY_RAT || (r.getTeam() == rc.getTeam()) != ally) {
            return false;
        }
        if (ally && r.getCarryingRobot() != null) {
            return false;
        }
        return me.distanceSquaredTo(r.getLocation()) <= ADJACENT_SQ && rc.canCarryRat(r.getLocation());
    }

    static int enemyValue(RobotInfo r, MapLocation ownKing) {
        int value = r.getCarryingRobot() != null ? RESCUE_BONUS : 0;
        if (ownKing != null) {
            value -= r.getLocation().distanceSquaredTo(ownKing);
        }
        return value;
    }
}
