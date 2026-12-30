package ratatouillians.cheese;

import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.baby_rat.BabyRat;
import ratatouillians.baby_rat.BabyRatGeo;
import ratatouillians.team.DirtLib;
import ratatouillians.team.BotLog;

/** Cheese pickup, delivery, and collector mine assignment. */
public final class BabyRatCollect {

    private static final int GIVE_UP_ESCAPES = 3;
    private static final int IGNORE_CHEESE_ROUNDS = 100;

    private BabyRatCollect() {
    }

    public static int deliverCheeseIfPossible(RobotController rc) throws GameActionException {
        int carried = rc.getRawCheese();
        if (carried <= 0 || BabyRat.kingLoc == null || !rc.canTransferCheese(BabyRat.kingLoc, carried)) {
            return carried;
        }
        rc.transferCheese(BabyRat.kingLoc, carried);
        BotLog.log("CHEESE_DELIVERED team=" + rc.getTeam() + " round=" + rc.getRoundNum()
                + " rat=" + rc.getID() + " amount=" + carried);
        return 0;
    }

    public static MapLocation scanNearbyCheese(RobotController rc, MapInfo[] tiles, boolean assignedMine)
            throws GameActionException {
        MapLocation nearestCheese = null;
        int nearestDist = Integer.MAX_VALUE;
        for (MapInfo t : tiles) {
            if (t.getCheeseAmount() <= 0) {
                continue;
            }
            MapLocation loc = t.getMapLocation();
            if (!cheeseTileInRange(loc, assignedMine)) {
                continue;
            }
            if (rc.canPickUpCheese(loc)) {
                rc.pickUpCheese(loc);
                return null;
            }
            if (BabyRatExplore.isIgnoredCheese(loc, rc.getRoundNum())) {
                continue;
            }
            int dist = rc.getLocation().distanceSquaredTo(loc);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearestCheese = loc;
            }
        }
        return nearestCheese;
    }

    private static boolean cheeseTileInRange(MapLocation loc, boolean assignedMine) {
        if (assignedMine) {
            return BabyRatExplore.collectorMine == null || BabyRatExplore.isInCollectorSector(loc);
        }
        return BabyRat.kingLoc == null
                || loc.distanceSquaredTo(BabyRat.kingLoc) <= BabyRatGeo.COLLECT_RADIUS_SQ;
    }

    public static MapLocation pickMovementTarget(int carried, MapLocation nearestCheese) {
        if (carried > 0 && BabyRat.kingLoc != null
                && (carried >= BabyRat.DELIVER_THRESHOLD || nearestCheese == null)) {
            return BabyRat.kingLoc;
        }
        return nearestCheese;
    }

    public static MapLocation adjustForBlockedCheese(
            RobotController rc, MapInfo[] tiles, MapLocation nearestCheese, MapLocation target)
            throws GameActionException {
        if (target == null || target != nearestCheese || BabyRat.Nav.getEscapeCount() < GIVE_UP_ESCAPES) {
            return target;
        }
        if (DirtLib.tryDigToward(rc, nearestCheese, tiles)) {
            BabyRat.Nav.reset();
            return target;
        }
        BabyRatExplore.ignoreCheese(rc, nearestCheese);
        return null;
    }

    public static void executeMovement(RobotController rc, MapInfo[] tiles, boolean assignedMine,
            MapLocation nearestCheese, MapLocation target) throws GameActionException {
        if (target != null) {
            moveTowardTarget(rc, tiles, nearestCheese, target);
            return;
        }
        wanderOrCollect(rc, assignedMine);
    }

    private static void moveTowardTarget(
            RobotController rc, MapInfo[] tiles, MapLocation nearestCheese, MapLocation target)
            throws GameActionException {
        if (target == nearestCheese && BabyRat.Nav.getEscapeCount() > 0
                && DirtLib.tryDigToward(rc, nearestCheese, tiles)) {
            BabyRat.Nav.reset();
        } else {
            BabyRatExplore.moveToward(rc, target);
        }
    }

    private static void wanderOrCollect(RobotController rc, boolean assignedMine)
            throws GameActionException {
        MapLocation here = rc.getLocation();
        if (BabyRat.kingLoc != null && BabyRatGeo.kingDist(here, BabyRat.kingLoc) <= BabyRatGeo.KING_CLEAR_RING) {
            BabyRatExplore.stepAwayFromKing(rc);
        } else if (assignedMine) {
            BabyRatExplore.exploreCollectorSector(rc);
        } else if (BabyRat.kingLoc != null
                && here.distanceSquaredTo(BabyRat.kingLoc) > BabyRatGeo.COLLECT_RADIUS_SQ) {
            BabyRatExplore.moveToward(rc, BabyRat.kingLoc);
        } else {
            BabyRatExplore.explore(rc, BabyRat.kingLoc);
        }
    }

    public static void logStatus(RobotController rc, boolean fighterRole, int carried, int spawnIndex,
            MapLocation nearestCheese) {
        if (fighterRole || rc.getRoundNum() < 45 || rc.getRoundNum() % 5 != 0) {
            return;
        }
        int distanceToKing = BabyRat.kingLoc == null ? -1 : rc.getLocation().distanceSquaredTo(BabyRat.kingLoc);
        BotLog.log("COLLECTOR_STATUS round=" + rc.getRoundNum() + " rat=" + rc.getID()
                + " location=" + rc.getLocation() + " carried=" + carried + " kingDistSq=" + distanceToKing
                + " mine=" + BabyRatExplore.collectorMine + " nearestCheese=" + nearestCheese);
    }
}