package ratatouillians.king;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.SharedArrayLib;

/** Rat-king movement, roaming, and emergency cat traps. */
public final class KingMotionLib {

    private KingMotionLib() {
    }

    public static void moveKing(RobotController rc, RatKing ratKing) throws GameActionException {
        MapLocation here = rc.getLocation();
        boolean toMine = RobotPlayer.cheeseTarget != null;
        if (toMine && handleApproachToMine(rc, ratKing, here)) {
            return;
        }
        if (toMine && RobotPlayer.arrivedAtMine) {
            handleMiningRoaming(rc, ratKing, here);
            return;
        }
        moveWhenNoActiveMine(rc, ratKing, here, toMine);
    }

    private static boolean handleApproachToMine(
            RobotController rc, RatKing ratKing, MapLocation here) throws GameActionException {
        if (RobotPlayer.arrivedAtMine
                || here.distanceSquaredTo(RobotPlayer.cheeseTarget) > RobotPlayer.CHEESE_ARRIVE_DIST_SQ) {
            return false;
        }
        RobotPlayer.arrivedAtMine = true;
        SharedArrayLib.markVisited(rc, RobotPlayer.cheeseTarget);
        RobotPlayer.roamTarget = null;
        BabyRat.Nav.reset();
        return RobotPlayer.switchToNextMine(rc);
    }

    private static void handleMiningRoaming(RobotController rc, RatKing ratKing, MapLocation here)
            throws GameActionException {
        if (RobotPlayer.switchToNextMine(rc)) {
            BabyRat.Nav.clearLeash();
            return;
        }
        BabyRat.Nav.setLeash(RobotPlayer.cheeseTarget, RobotPlayer.KING_ESCAPE_LEASH_SQ);
        int mineDist = here.distanceSquaredTo(RobotPlayer.cheeseTarget);
        if (mineDist > RobotPlayer.KING_RETURN_SQ && !RobotPlayer.returningToMine) {
            RobotPlayer.returningToMine = true;
        }
        if (returnToMineIfNeeded(rc, ratKing, here, mineDist)) {
            return;
        }
        RobotPlayer.roamAroundMine(rc, ratKing);
    }

    private static boolean returnToMineIfNeeded(
            RobotController rc, RatKing ratKing, MapLocation here, int mineDist) throws GameActionException {
        if (!RobotPlayer.returningToMine) {
            return false;
        }
        if (mineDist <= RobotPlayer.CHEESE_ARRIVE_DIST_SQ) {
            SharedArrayLib.markVisited(rc, RobotPlayer.cheeseTarget);
            RobotPlayer.returningToMine = false;
            RobotPlayer.roamTarget = null;
            BabyRat.Nav.reset();
            return false;
        }
        RobotPlayer.roamTarget = null;
        rc.setIndicatorString("returning to mine " + RobotPlayer.cheeseTarget);
        RobotPlayer.stepToward(rc, ratKing, RobotPlayer.cheeseTarget);
        return true;
    }

    private static void moveWhenNoActiveMine(
            RobotController rc, RatKing ratKing, MapLocation here, boolean toMine) throws GameActionException {
        BabyRat.Nav.clearLeash();
        MapLocation target = chooseTravelTarget(rc, here, toMine);
        if (target == null) {
            return;
        }
        RobotPlayer.stepToward(rc, ratKing, target);
        boolean catNear = RobotPlayer.catNearKing(rc);
        if (catNear && BabyRat.Nav.getEscapeCount() >= RobotPlayer.GIVE_UP_ESCAPES) {
            BabyRat.Nav.reset();
        }
        if (BabyRat.Nav.getEscapeCount() < RobotPlayer.GIVE_UP_ESCAPES) {
            return;
        }
        if (toMine) {
            RobotPlayer.abandonedTarget = RobotPlayer.cheeseTarget;
            RobotPlayer.cheeseTarget = null;
            RobotPlayer.arrivedAtMine = false;
            RobotPlayer.roamTarget = null;
            BabyRat.Nav.reset();
        } else {
            RobotPlayer.turnKingAround();
        }
    }

    private static MapLocation chooseTravelTarget(RobotController rc, MapLocation here, boolean toMine) {
        if (toMine) {
            return RobotPlayer.cheeseTarget;
        }
        MapLocation center = new MapLocation(rc.getMapWidth() / 2, rc.getMapHeight() / 2);
        if (RobotPlayer.kingHome.distanceSquaredTo(center) <= RobotPlayer.ARRIVE_DIST_SQ) {
            return null;
        }
        MapLocation target = RobotPlayer.kingTarget(rc);
        if (here.distanceSquaredTo(target) <= RobotPlayer.ARRIVE_DIST_SQ) {
            RobotPlayer.turnKingAround();
            return null;
        }
        return target;
    }

    public static void trapSeenCat(RobotController rc) throws GameActionException {
        if (rc.getGlobalCheese() < RatKing.CAT_TRAP_COST || !rc.isActionReady()) {
            return;
        }
        RobotInfo cat = nearestCat(rc);
        if (cat == null) {
            return;
        }
        if (tryRingTraps(rc, cat.getLocation())) {
            return;
        }
        tryDirectionalTrap(rc, cat.getLocation());
    }

    private static RobotInfo nearestCat(RobotController rc) throws GameActionException {
        MapLocation me = rc.getLocation();
        RobotInfo cat = null;
        int catDist = Integer.MAX_VALUE;
        for (RobotInfo r : rc.senseNearbyRobots()) {
            if (r.getType() != UnitType.CAT) {
                continue;
            }
            int d2 = RobotPlayer.bodyDistSq(me, r.getLocation());
            if (d2 < catDist) {
                catDist = d2;
                cat = r;
            }
        }
        return cat;
    }

    private static boolean tryRingTraps(RobotController rc, MapLocation origin) throws GameActionException {
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                if (dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1) {
                    continue;
                }
                if (RobotPlayer.tryCatTrap(rc, origin.translate(dx, dy))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void tryDirectionalTrap(RobotController rc, MapLocation catOrigin) throws GameActionException {
        MapLocation me = rc.getLocation();
        Direction toCat = me.directionTo(catOrigin);
        for (Direction d : new Direction[] {toCat, toCat.rotateLeft(), toCat.rotateRight()}) {
            if (d != Direction.CENTER && RobotPlayer.tryCatTrap(rc, me.add(d).add(d))) {
                return;
            }
        }
    }

    public static boolean digTowardTarget(RobotController rc, RatKing ratKing, MapLocation target)
            throws GameActionException {
        // Digging a way to the target must leave the kings their food (500 rounds of upkeep).
        if (target == null
                || !UpkeepBudget.canSpendOnEssentials(rc, GameConstants.DIG_DIRT_CHEESE_COST)) {
            return false;
        }
        MapLocation here = rc.getLocation();
        Direction toward = here.directionTo(target);
        if (toward == Direction.CENTER) {
            return false;
        }
        MapLocation lead = here.translate(2 * toward.dx, 2 * toward.dy);
        MapLocation best = bestDirtToward(rc, ratKing, target, here, lead);
        if (best == null) {
            return false;
        }
        ratKing.digDirt(rc, best);
        return true;
    }

    private static MapLocation bestDirtToward(
            RobotController rc, RatKing ratKing, MapLocation target, MapLocation here, MapLocation lead)
            throws GameActionException {
        int hereDist = here.distanceSquaredTo(target);
        MapLocation best = null;
        int bestScore = Integer.MAX_VALUE;
        for (MapInfo info : rc.senseNearbyMapInfos()) {
            if (!info.isDirt()) {
                continue;
            }
            MapLocation loc = info.getMapLocation();
            if (loc.distanceSquaredTo(target) >= hereDist) {
                continue;
            }
            if (!ratKing.canRemoveDirt(rc, loc)) {
                continue;
            }
            int score = loc.distanceSquaredTo(lead);
            if (score < bestScore) {
                bestScore = score;
                best = loc;
            }
        }
        return best;
    }
}