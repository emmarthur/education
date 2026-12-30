package ratatouillians.starvation_fix;

import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.team.BotLog;
import ratatouillians.team.SharedArrayLib;

/**
 * MirrorMines - sends an explorer to look where the map's symmetry says another mine should be.
 *
 * The map is symmetric (half-turn rotation, left-right flip or top-bottom flip), and the mines
 * with it, so every known mine has a twin. We do not know which of the three symmetries the map
 * has, and only a king can write the mine list, so the twin is not written blindly: an explorer
 * with nothing to report walks to the spot and looks.
 *
 *   - A mine there is found and reported by the explorer's normal search.
 *   - No mine there proves the map does not have that symmetry, so it is never tried again.
 *
 * Only twins closer to our king than the mine they mirror are checked. Those are the twins on our
 * side of the map; the king walks to every mine it logs, so the far ones are left alone.
 *
 * All state is per robot.
 */
public final class MirrorMines {

    private MirrorMines() {
    }

    static final int ROTATE = 0;
    static final int FLIP_LEFT_RIGHT = 1;
    static final int FLIP_TOP_BOTTOM = 2;
    private static final String[] NAMES = {"rotate", "flip left-right", "flip top-bottom"};

    /** A spot not seen after this many rounds (walled off, say) is skipped. */
    static final int GIVE_UP_ROUNDS = 80;

    private static final int NEVER_SEARCHED = -1;
    private static final int MAX_SKIPPED = 4;

    private static final boolean[] ruledOut = new boolean[NAMES.length];
    private static final MapLocation[] skipped = new MapLocation[MAX_SKIPPED];
    private static int skippedCount;
    private static MapLocation spot;
    private static int spotSymmetry;
    private static int spotSince;
    /** Known mines at the last search. It is repeated when the list grows or the spot is settled. */
    private static int minesAtLastSearch = NEVER_SEARCHED;

    public static void reset() {
        for (int s = 0; s < ruledOut.length; s++) {
            ruledOut[s] = false;
        }
        for (int i = 0; i < skipped.length; i++) {
            skipped[i] = null;
        }
        skippedCount = 0;
        spot = null;
        spotSymmetry = ROTATE;
        spotSince = 0;
        minesAtLastSearch = NEVER_SEARCHED;
    }

    /** True once the explorer has seen that the map does not have this symmetry. */
    static boolean isRuledOut(int symmetry) {
        return ruledOut[symmetry];
    }

    /** The twin of 'loc' under one symmetry of a map this wide and high. */
    static MapLocation mirror(MapLocation loc, int symmetry, int width, int height) {
        int x = symmetry == FLIP_TOP_BOTTOM ? loc.x : width - 1 - loc.x;
        int y = symmetry == FLIP_LEFT_RIGHT ? loc.y : height - 1 - loc.y;
        return new MapLocation(x, y);
    }

    /** The spot this explorer should walk to and look at, or null when there is none. */
    public static MapLocation nextSpot(RobotController rc, MapLocation kingLoc)
            throws GameActionException {
        if (kingLoc == null) {
            return null;
        }
        settleSpot(rc);
        int mineCount = SharedArrayLib.getMineCount(rc);
        if (mineCount != minesAtLastSearch) {
            minesAtLastSearch = mineCount;
            spot = null;
            pickSpot(rc, kingLoc);
        }
        return spot;
    }

    /** Drop the current spot once it has been seen, or has taken too long to reach. */
    private static void settleSpot(RobotController rc) throws GameActionException {
        if (spot == null) {
            return;
        }
        if (rc.canSenseLocation(spot)) {
            if (!rc.senseMapInfo(spot).hasCheeseMine()) {
                ruledOut[spotSymmetry] = true;
                BotLog.log("MIRROR_EMPTY round=" + rc.getRoundNum() + " rat=" + rc.getID()
                        + " spot=" + spot + " (map is not '" + NAMES[spotSymmetry] + "')");
            }
        } else if (rc.getRoundNum() - spotSince > GIVE_UP_ROUNDS) {
            skipped[skippedCount++ % MAX_SKIPPED] = spot;
            BotLog.log("MIRROR_SKIPPED round=" + rc.getRoundNum() + " rat=" + rc.getID()
                    + " spot=" + spot + " (not reached in " + GIVE_UP_ROUNDS + " rounds)");
        } else {
            return;
        }
        spot = null;
        minesAtLastSearch = NEVER_SEARCHED;
    }

    /** Choose the closest twin worth checking; leaves 'spot' null when there is none. */
    private static void pickSpot(RobotController rc, MapLocation kingLoc) throws GameActionException {
        MapLocation[] mines = SharedArrayLib.readAllMines(rc);
        MapLocation here = rc.getLocation();
        int width = rc.getMapWidth();
        int height = rc.getMapHeight();
        int bestDist = Integer.MAX_VALUE;
        for (MapLocation mine : mines) {
            int mineDist = kingLoc.distanceSquaredTo(mine);
            for (int symmetry = 0; symmetry < NAMES.length; symmetry++) {
                MapLocation twin = mirror(mine, symmetry, width, height);
                if (!worthChecking(twin, symmetry, kingLoc, mineDist, mines)) {
                    continue;
                }
                int dist = here.distanceSquaredTo(twin);
                if (dist < bestDist) {
                    bestDist = dist;
                    spot = twin;
                    spotSymmetry = symmetry;
                }
            }
        }
        if (spot != null) {
            spotSince = rc.getRoundNum();
            BotLog.log("MIRROR_CHECK round=" + rc.getRoundNum() + " rat=" + rc.getID()
                    + " spot=" + spot + " symmetry=" + NAMES[spotSymmetry]);
        }
    }

    private static boolean worthChecking(
            MapLocation twin, int symmetry, MapLocation kingLoc, int mineDist, MapLocation[] mines) {
        return !ruledOut[symmetry]
                && kingLoc.distanceSquaredTo(twin) < mineDist
                && !contains(mines, mines.length, twin)
                && !contains(skipped, Math.min(skippedCount, MAX_SKIPPED), twin);
    }

    private static boolean contains(MapLocation[] list, int count, MapLocation loc) {
        for (int i = 0; i < count; i++) {
            if (list[i].equals(loc)) {
                return true;
            }
        }
        return false;
    }
}
