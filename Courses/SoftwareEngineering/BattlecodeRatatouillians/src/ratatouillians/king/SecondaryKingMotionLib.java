package ratatouillians.king;

import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;

/** Secondary rat-king anchor approach and local roam. */
public final class SecondaryKingMotionLib {

    private SecondaryKingMotionLib() {
    }

    public static void run(RobotController rc, RatKing ratKing) throws GameActionException {
        MapLocation here = rc.getLocation();
        BabyRat.Nav.clearLeash();
        updateCornerState(rc, here);
        if (!RobotPlayer.atCorner) {
            approachAnchor(rc, ratKing, here);
            return;
        }
        roamNearAnchor(rc, ratKing, here);
    }

    private static void updateCornerState(RobotController rc, MapLocation here) {
        int dist = here.distanceSquaredTo(RobotPlayer.kingHome);
        if (!RobotPlayer.atCorner && dist <= RobotPlayer.ARRIVE_DIST_SQ) {
            RobotPlayer.atCorner = true;
            RobotPlayer.cornerRoamTarget = null;
            BabyRat.Nav.reset();
            return;
        }
        if (RobotPlayer.atCorner && dist > RobotPlayer.CORNER_LEAVE_DIST_SQ) {
            RobotPlayer.atCorner = false;
            RobotPlayer.cornerBestDist = Integer.MAX_VALUE;
            RobotPlayer.cornerNoProgress = 0;
            BabyRat.Nav.reset();
        }
    }

    private static void approachAnchor(RobotController rc, RatKing ratKing, MapLocation here)
            throws GameActionException {
        int dist = here.distanceSquaredTo(RobotPlayer.kingHome);
        if (dist < RobotPlayer.cornerBestDist) {
            RobotPlayer.cornerBestDist = dist;
            RobotPlayer.cornerNoProgress = 0;
        } else if (++RobotPlayer.cornerNoProgress >= RobotPlayer.CORNER_PATIENCE) {
            RobotPlayer.kingHome = here;
            RobotPlayer.atCorner = true;
            RobotPlayer.cornerRoamTarget = null;
            BabyRat.Nav.reset();
            return;
        }
        rc.setIndicatorString("2nd king heading to anchor " + RobotPlayer.kingHome);
        RobotPlayer.stepOrDig(rc, ratKing, RobotPlayer.kingHome);
    }

    private static void roamNearAnchor(RobotController rc, RatKing ratKing, MapLocation here)
            throws GameActionException {
        if (RobotPlayer.cornerRoamTarget == null
                || here.distanceSquaredTo(RobotPlayer.cornerRoamTarget) <= RobotPlayer.ROAM_ARRIVE_DIST_SQ
                || BabyRat.Nav.getEscapeCount() >= RobotPlayer.ROAM_GIVE_UP_ESCAPES) {
            RobotPlayer.cornerRoamTarget = RobotPlayer.pickRoamTargetAround(rc, here, RobotPlayer.kingHome);
            BabyRat.Nav.reset();
        }
        rc.setIndicatorDot(RobotPlayer.cornerRoamTarget, 0, 200, 255);
        RobotPlayer.stepOrDig(rc, ratKing, RobotPlayer.cornerRoamTarget);
    }
}