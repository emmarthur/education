package ratatouillians.baby_rat;

import battlecode.common.Direction;
import battlecode.common.MapLocation;

/** Chebyshev distance and king keep-out checks for baby rats. */
public final class BabyRatGeo {

    public static final int KING_CLEAR_RING = 3;
    public static final int COLLECT_RADIUS_SQ = 64;
    public static final int AT_KING_DIST_SQ = 13;

    private BabyRatGeo() {
    }

    public static int kingDist(MapLocation a, MapLocation b) {
        return Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y));
    }

    public static boolean entersKingsWay(MapLocation here, Direction d, MapLocation king) {
        if (king == null) {
            return false;
        }
        int next = kingDist(here.add(d), king);
        return next <= KING_CLEAR_RING && next < kingDist(here, king);
    }

    public static boolean leavesLeash(MapLocation here, Direction d, MapLocation leash) {
        if (leash == null) {
            return false;
        }
        int next = here.add(d).distanceSquaredTo(leash);
        return next > COLLECT_RADIUS_SQ && next > here.distanceSquaredTo(leash);
    }
}