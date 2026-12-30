package ratatouillians.team;

import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.starvation_fix.UpkeepBudget;

/**
 * DirtLib — dig and place dirt on adjacent, visible tiles (engine enforces reach and vision).
 * Digging costs {@link GameConstants#DIG_DIRT_CHEESE_COST} global cheese;
 * placing costs {@link GameConstants#PLACE_DIRT_CHEESE_COST} (zero in the current spec).
 */
public class DirtLib {

    public static boolean canRemoveDirt(RobotController rc, MapLocation location) {
        return rc.canRemoveDirt(location);
    }

    public static boolean removeDirt(RobotController rc, MapLocation location) throws GameActionException {
        if (!canRemoveDirt(rc, location)) {
            return false;
        }
        rc.removeDirt(location);
        BotLog.spend(rc, "DIG", GameConstants.DIG_DIRT_CHEESE_COST, location);
        return true;
    }

    public static boolean canPlaceDirt(RobotController rc, MapLocation location) {
        return rc.canPlaceDirt(location);
    }

    public static boolean placeDirt(RobotController rc, MapLocation location) throws GameActionException {
        if (!canPlaceDirt(rc, location)) {
            return false;
        }
        rc.placeDirt(location);
        return true;
    }

    /**
     * When a collector cannot reach cheese (often dirt boxing it in), try to dig one helpful tile.
     * Prefers dirt adjacent to the cheese, then dirt closer to the goal along the approach.
     * The dig must leave the kings their food (UpkeepBudget.canSpendOnEssentials).
     *
     * @return true if dirt was removed this turn
     */
    public static boolean tryDigToward(RobotController rc, MapLocation goal, MapInfo[] sensed)
            throws GameActionException {
        if (!rc.isActionReady() || goal == null || sensed == null
                || !UpkeepBudget.canSpendOnEssentials(rc, GameConstants.DIG_DIRT_CHEESE_COST)) {
            return false;
        }
        MapLocation here = rc.getLocation();
        MapLocation best = null;
        int bestScore = Integer.MIN_VALUE;
        for (MapInfo info : sensed) {
            if (!info.isDirt()) {
                continue;
            }
            MapLocation loc = info.getMapLocation();
            int score = scoreDigCandidate(rc, here, goal, loc);
            if (score > bestScore) {
                bestScore = score;
                best = loc;
            }
        }
        if (best == null) {
            return false;
        }
        return removeDirt(rc, best);
    }

    private static int scoreDigCandidate(
            RobotController rc, MapLocation here, MapLocation goal, MapLocation loc) {
        if (!canRemoveDirt(rc, loc)) {
            return Integer.MIN_VALUE;
        }
        int score = 0;
        if (loc.isAdjacentTo(goal)) {
            score += 100;
        }
        if (here.isAdjacentTo(loc)) {
            score += 30;
        }
        return score - here.distanceSquaredTo(loc) - loc.distanceSquaredTo(goal);
    }
}
