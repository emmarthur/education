package ratatouillians.cats;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.TrapType;
import battlecode.common.UnitType;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.baby_rat.BabyRatGeo;
import ratatouillians.king.RatKing;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.DirtLib;
import ratatouillians.team.BotLog;

/** Emergency dirt and cat traps when a baby rat is near a cat. */
public final class BabyRatTraps {

    private static final int CAT_TRAP_INTERVAL = 10;
    private static final int CAT_DIRT_INTERVAL = 10;
    private static int lastCatTrapRound = -CAT_TRAP_INTERVAL;
    private static int lastCatDirtRound = -CAT_DIRT_INTERVAL;

    private BabyRatTraps() {
    }

    public static void reset() {
        lastCatTrapRound = -CAT_TRAP_INTERVAL;
        lastCatDirtRound = -CAT_DIRT_INTERVAL;
    }

    public static boolean placeDirtBetweenRatAndCat(RobotController rc, RobotInfo[] robots)
            throws GameActionException {
        int round = rc.getRoundNum();
        if (round - lastCatDirtRound < CAT_DIRT_INTERVAL || !rc.isActionReady()
                || !CatAvoid.isInImmediateDanger(rc.getLocation())) {
            return false;
        }
        RobotInfo cat = nearestCat(rc, robots);
        if (cat == null) {
            return false;
        }
        MapLocation best = bestDirtTile(rc, cat.getLocation());
        if (best == null || !DirtLib.placeDirt(rc, best)) {
            return false;
        }
        lastCatDirtRound = round;
        BotLog.log("Baby Rat " + rc.getID() + " placed dirt at " + best
                + " to delay a cat on round " + round);
        return true;
    }

    public static boolean placeCatTrapNearCat(RobotController rc, RobotInfo[] robots) throws GameActionException {
        // A baby rat's cat trap is paid for only out of cheese the kings will not need to eat.
        if (rc.getRoundNum() - lastCatTrapRound < CAT_TRAP_INTERVAL || !rc.isActionReady()
                || !UpkeepBudget.canSpend(rc, RatKing.CAT_TRAP_COST)) {
            return false;
        }
        RobotInfo cat = nearestCat(rc, robots);
        if (cat == null) {
            return false;
        }
        if (tryTrapsTowardKing(rc, cat.getLocation())) {
            return true;
        }
        return tryTrapsAroundCat(rc, cat.getLocation());
    }

    private static RobotInfo nearestCat(RobotController rc, RobotInfo[] robots) {
        MapLocation me = rc.getLocation();
        RobotInfo nearest = null;
        int nearestDistance = Integer.MAX_VALUE;
        for (RobotInfo robot : robots) {
            if (robot.getType() != UnitType.CAT) {
                continue;
            }
            int distance = RobotPlayer.bodyDistSq(me, robot.getLocation());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = robot;
            }
        }
        return nearest;
    }

    private static MapLocation bestDirtTile(RobotController rc, MapLocation catLocation) {
        MapLocation ratLocation = rc.getLocation();
        MapLocation bestLocation = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                MapLocation candidate = catLocation.translate(dx, dy);
                int distance = dirtCandidateDistance(rc, ratLocation, dx, dy, candidate);
                if (distance < 0) {
                    continue;
                }
                if (distance < bestDistance) {
                    bestDistance = distance;
                    bestLocation = candidate;
                }
            }
        }
        return bestLocation;
    }

    private static int dirtCandidateDistance(
            RobotController rc, MapLocation ratLocation, int dx, int dy, MapLocation candidate) {
        if (!validDirtCandidate(rc, ratLocation, dx, dy, candidate)) {
            return -1;
        }
        return candidate.distanceSquaredTo(ratLocation);
    }

    private static boolean validDirtCandidate(
            RobotController rc, MapLocation ratLocation, int dx, int dy, MapLocation candidate) {
        if (dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1) {
            return false;
        }
        if (!rc.onTheMap(candidate) || candidate.equals(ratLocation)) {
            return false;
        }
        if (BabyRat.kingLoc != null
                && BabyRatGeo.kingDist(candidate, BabyRat.kingLoc) <= BabyRatGeo.KING_CLEAR_RING) {
            return false;
        }
        return DirtLib.canPlaceDirt(rc, candidate);
    }

    private static boolean tryTrapsTowardKing(RobotController rc, MapLocation catLocation)
            throws GameActionException {
        if (BabyRat.kingLoc == null) {
            return false;
        }
        int nearestX = Math.max(catLocation.x, Math.min(BabyRat.kingLoc.x, catLocation.x + 1));
        int nearestY = Math.max(catLocation.y, Math.min(BabyRat.kingLoc.y, catLocation.y + 1));
        MapLocation closestBodyTile = new MapLocation(nearestX, nearestY);
        Direction towardKing = closestBodyTile.directionTo(BabyRat.kingLoc);
        if (towardKing == Direction.CENTER) {
            return false;
        }
        if (tryPlaceCatTrap(rc, closestBodyTile.add(towardKing))) {
            return true;
        }
        if (tryPlaceCatTrap(rc, closestBodyTile.add(towardKing.rotateLeft()))) {
            return true;
        }
        return tryPlaceCatTrap(rc, closestBodyTile.add(towardKing.rotateRight()));
    }

    private static boolean tryTrapsAroundCat(RobotController rc, MapLocation catLocation)
            throws GameActionException {
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                if (dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1) {
                    continue;
                }
                if (tryPlaceCatTrap(rc, catLocation.translate(dx, dy))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean tryPlaceCatTrap(RobotController rc, MapLocation location)
            throws GameActionException {
        if (!rc.canPlaceCatTrap(location)) {
            return false;
        }
        rc.placeCatTrap(location);
        BotLog.spend(rc, "RAT_CAT_TRAP", TrapType.CAT_TRAP.buildCost, location);
        lastCatTrapRound = rc.getRoundNum();
        return true;
    }
}