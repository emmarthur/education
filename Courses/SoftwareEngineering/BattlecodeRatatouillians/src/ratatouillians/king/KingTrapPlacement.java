package ratatouillians.king;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

import ratatouillians.RobotPlayer;

/** Periodic cat traps around the primary king (mine ring or body ring). */
public final class KingTrapPlacement {

    private KingTrapPlacement() {
    }

    public static void placeCatTraps(RobotController rc, RatKing ratKing) throws GameActionException {
        if (!catVisible(rc) || !ratKing.canPlaceTrapThisRound(rc.getRoundNum())
                || !ratKing.canAffordAction(rc, RatKing.CAT_TRAP_COST)) {
            return;
        }
        if (tryMineRingTrap(rc, ratKing)) {
            return;
        }
        tryBodyRingTrap(rc, ratKing);
    }

    private static boolean catVisible(RobotController rc) throws GameActionException {
        for (RobotInfo robot : rc.senseNearbyRobots()) {
            if (robot.getType() == UnitType.CAT) {
                return true;
            }
        }
        return false;
    }

    private static boolean tryMineRingTrap(RobotController rc, RatKing ratKing)
            throws GameActionException {
        if (RobotPlayer.cheeseTarget == null) {
            return false;
        }
        MapLocation kingLocation = rc.getLocation();
        if (kingLocation.distanceSquaredTo(RobotPlayer.cheeseTarget) > RobotPlayer.CAT_TRAP_MINE_RADIUS_SQ) {
            return false;
        }
        for (Direction dir : RobotPlayer.directions) {
            MapLocation trapLocation = RobotPlayer.cheeseTarget.add(dir);
            if (rc.canPlaceCatTrap(trapLocation)) {
                ratKing.placeCatTrap(rc, trapLocation);
                return true;
            }
        }
        return false;
    }

    private static void tryBodyRingTrap(RobotController rc, RatKing ratKing) throws GameActionException {
        MapLocation kingLocation = rc.getLocation();
        for (Direction dir : RobotPlayer.directions) {
            MapLocation trapLocation = kingLocation.add(dir).add(dir);
            if (rc.canPlaceCatTrap(trapLocation)) {
                ratKing.placeCatTrap(rc, trapLocation);
                return;
            }
        }
    }
}