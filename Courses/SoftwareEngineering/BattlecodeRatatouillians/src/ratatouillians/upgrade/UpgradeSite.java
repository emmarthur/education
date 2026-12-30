package ratatouillians.upgrade;

import battlecode.common.*;

import ratatouillians.RobotPlayer;

/**
 * UpgradeSite - finds a place where baby rats can merge into a new rat king.
 */
public class UpgradeSite {

    public static final int SCAN_RADIUS = 5;
    public static final int CAT_CLEAR_SQ = 16;
    public static final int MAX_BLOCKED_RING = 8;
    public static final boolean ALLOW_MINE_TILES = false;
    public static final boolean ALLOW_TRAP_TILES = false;

    private static final int WINDOW = 2 * SCAN_RADIUS + 1;

    private static final int[][] RING = {
        {0, 1}, {1, 1}, {1, 0}, {1, -1}, {0, -1}, {-1, -1}, {-1, 0}, {-1, 1},
    };

    /** The 16 tiles two steps out from a center (the outer edge of its 5x5 square). */
    private static final int[] OUTER_DX = {-2, -1, 0, 1, 2, -2, 2, -2, 2, -2, 2, -2, -1, 0, 1, 2};
    private static final int[] OUTER_DY = {-2, -2, -2, -2, -2, -1, -1, 0, 0, 1, 1, 2, 2, 2, 2, 2};

    /**
     * findSite gives up (returns null) when fewer bytecodes than this are left, so the explorer that
     * runs it every few rounds never overflows. The caller retries on its next turn.
     */
    static final int SCAN_FLOOR = 3000;

    /** True if the last findSite call ran out of bytecodes before finishing. */
    public static boolean lastScanAborted = false;

    /** Test override for bytecodes left; negative means use the real clock. */
    public static int testBytecodesLeft = -1;

    public static MapLocation findSite(RobotController rc, MapInfo[] sensed, RobotInfo[] robots,
                                       MapLocation near) {
        lastScanAborted = false;
        if (sensed == null) {
            return null;
        }
        MapLocation me = rc.getLocation();
        if (near == null) {
            near = me;
        }
        int ox = me.x - SCAN_RADIUS;
        int oy = me.y - SCAN_RADIUS;

        boolean[] known = new boolean[WINDOW * WINDOW];
        boolean[] open = new boolean[WINDOW * WINDOW];
        fillGridFromSensed(sensed, ox, oy, known, open);
        int catCount = 0;
        MapLocation[] cats = new MapLocation[robots == null ? 0 : robots.length];
        markRobotsOnGrid(rc, robots, ox, oy, open, cats);
        for (MapLocation c : cats) {
            if (c != null) {
                catCount++;
            }
        }

        int w = rc.getMapWidth();
        int h = rc.getMapHeight();
        return bestCenterCandidate(near, known, open, cats, catCount, ox, oy, w, h);
    }

    /** One pass over the sensed tiles; traps then block the 3x3 around them. */
    private static void fillGridFromSensed(MapInfo[] sensed, int ox, int oy, boolean[] known, boolean[] open) {
        MapLocation[] traps = new MapLocation[sensed.length];
        int trapCount = 0;
        for (MapInfo t : sensed) {
            MapLocation loc = t == null ? null : t.getMapLocation();
            if (loc == null) continue;
            if (!ALLOW_TRAP_TILES && hasTrap(t)) {
                traps[trapCount++] = loc;
            }
            int i = windowIndex(loc.x - ox, loc.y - oy);
            if (i >= 0) {
                known[i] = true;
                open[i] = tileUsable(t);
            }
        }
        for (int i = 0; i < trapCount; i++) {
            MapLocation l = traps[i];
            block(open, ox, oy, l.x - 1, l.y - 1, l.x + 1, l.y + 1);
        }
    }

    /** Index of window cell (ix, iy), or -1 if it is outside the scan window. */
    private static int windowIndex(int ix, int iy) {
        if (ix < 0 || iy < 0 || ix >= WINDOW || iy >= WINDOW) {
            return -1;
        }
        return iy * WINDOW + ix;
    }

    private static void markRobotsOnGrid(RobotController rc, RobotInfo[] robots, int ox, int oy, boolean[] open,
            MapLocation[] cats) {
        int catCount = 0;
        if (robots != null) {
            for (RobotInfo r : robots) {
                if (r == null) continue;
                MapLocation at = r.getLocation();
                if (at == null) continue;
                if (r.getType() == UnitType.RAT_KING) {
                    block(open, ox, oy, at.x - 1, at.y - 1, at.x + 1, at.y + 1);
                } else if (r.getType() == UnitType.CAT) {
                    block(open, ox, oy, at.x, at.y, at.x + 1, at.y + 1);
                    cats[catCount++] = at;
                }
            }
        }
        if (rc.getType() == UnitType.RAT_KING) {
            MapLocation me = rc.getLocation();
            block(open, ox, oy, me.x - 1, me.y - 1, me.x + 1, me.y + 1);
        }
    }

    private static MapLocation bestCenterCandidate(MapLocation near, boolean[] known, boolean[] open,
            MapLocation[] cats, int catCount, int ox, int oy, int w, int h) {
        int bestX = -1;
        int bestCost = Integer.MAX_VALUE;
        int bestIy = -1;
        for (int iy = 1; iy < WINDOW - 1; iy++) {
            int cy = oy + iy;
            if (cy < 1 || cy > h - 2) {
                continue;
            }
            if (outOfBudget()) {
                lastScanAborted = true;
                return null;
            }
            for (int ix = 1; ix < WINDOW - 1; ix++) {
                int cost = centerCost(near, known, open, cats, catCount, ox + ix, cy, w, ix, iy, bestCost);
                if (cost >= 0) {
                    bestCost = cost;
                    bestX = ox + ix;
                    bestIy = cy;
                }
            }
        }
        return bestX < 0 ? null : new MapLocation(bestX, bestIy);
    }

    /**
     * Cost of a center (distance to 'near' x 20 + blocked outer tiles), or -1 if it is unusable or
     * cannot beat 'bestCost'. The distance test runs first because it is the cheapest: the outer
     * ring adds at most 16, so a center whose distance part alone is not better can be skipped.
     */
    private static int centerCost(MapLocation near, boolean[] known, boolean[] open, MapLocation[] cats,
            int catCount, int cx, int cy, int w, int ix, int iy, int bestCost) {
        if (cx < 1 || cx > w - 2) {
            return -1;
        }
        int dx = cx - near.x;
        int dy = cy - near.y;
        int distCost = (dx * dx + dy * dy) * 20;
        if (distCost >= bestCost || !squareOpen(open, ix, iy)) {
            return -1;
        }
        if (nearCat(new MapLocation(cx, cy), cats, catCount)) {
            return -1;
        }
        int ring = blockedRing(known, open, ix, iy);
        if (ring > MAX_BLOCKED_RING || distCost + ring >= bestCost) {
            return -1;
        }
        return distCost + ring;
    }

    private static boolean outOfBudget() {
        if (testBytecodesLeft >= 0) {
            return testBytecodesLeft < SCAN_FLOOR;
        }
        return RobotPlayer.trackBytecodes && Clock.getBytecodesLeft() < SCAN_FLOOR;
    }

    public static boolean isSiteValid(RobotController rc, MapLocation center, RobotInfo[] robots)
            throws GameActionException {
        return siteProblem(rc, center, robots) == null;
    }

    /** Null if the site is still usable, otherwise a short reason (used for logging). */
    public static String siteProblem(RobotController rc, MapLocation center, RobotInfo[] robots)
            throws GameActionException {
        String edge = edgeProblem(rc, center);
        if (edge != null) {
            return edge;
        }
        String tiles = innerTileProblem(rc, center);
        if (tiles != null) {
            return tiles;
        }
        String traps = nearbyTrapProblem(rc, center);
        if (traps != null) {
            return traps;
        }
        return robotConflictProblem(rc, center, robots);
    }

    private static String edgeProblem(RobotController rc, MapLocation center) {
        if (center == null) {
            return "no site";
        }
        if (center.x < 1 || center.y < 1
                || center.x > rc.getMapWidth() - 2 || center.y > rc.getMapHeight() - 2) {
            return "site too close to the map edge";
        }
        return null;
    }

    private static String innerTileProblem(RobotController rc, MapLocation center) throws GameActionException {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                MapLocation tile = center.translate(dx, dy);
                if (rc.canSenseLocation(tile) && !tileUsable(rc.senseMapInfo(tile))) {
                    return "a 3x3 tile is blocked (wall/dirt/mine/trap) at " + tile;
                }
            }
        }
        return null;
    }

    private static String nearbyTrapProblem(RobotController rc, MapLocation center) throws GameActionException {
        if (ALLOW_TRAP_TILES) {
            return null;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                MapLocation tile = center.translate(dx, dy);
                if (rc.onTheMap(tile) && rc.canSenseLocation(tile) && hasTrap(rc.senseMapInfo(tile))) {
                    return "a trap is next to the square at " + tile;
                }
            }
        }
        return null;
    }

    private static String robotConflictProblem(RobotController rc, MapLocation center, RobotInfo[] robots) {
        String self = selfKingConflict(rc, center);
        if (self != null) {
            return self;
        }
        return robotListConflict(center, robots);
    }

    private static String selfKingConflict(RobotController rc, MapLocation center) {
        if (rc.getType() == UnitType.RAT_KING && overlapsKing(center, rc.getLocation())) {
            return "overlaps this king";
        }
        return null;
    }

    private static String robotListConflict(MapLocation center, RobotInfo[] robots) {
        if (robots == null) {
            return null;
        }
        for (RobotInfo r : robots) {
            String problem = singleRobotConflict(center, r);
            if (problem != null) {
                return problem;
            }
        }
        return null;
    }

    private static String singleRobotConflict(MapLocation center, RobotInfo r) {
        if (r == null) {
            return null;
        }
        if (r.getType() == UnitType.RAT_KING && overlapsKing(center, r.getLocation())) {
            return "overlaps a king at " + r.getLocation();
        }
        if (r.getType() == UnitType.CAT && bodyDistSq(center, r.getLocation()) <= CAT_CLEAR_SQ) {
            return "a cat is within range at " + r.getLocation();
        }
        return null;
    }

    public static MapLocation[] squareTiles(MapLocation center) {
        MapLocation[] tiles = new MapLocation[9];
        tiles[0] = center;
        for (int i = 0; i < RING.length; i++) {
            tiles[i + 1] = center.translate(RING[i][0], RING[i][1]);
        }
        return tiles;
    }

    public static boolean overlapsKing(MapLocation center, MapLocation kingCenter) {
        return Math.abs(center.x - kingCenter.x) <= 2 && Math.abs(center.y - kingCenter.y) <= 2;
    }

    public static int bodyDistSq(MapLocation tile, MapLocation origin) {
        int dx = Math.max(0, Math.max(origin.x - tile.x, tile.x - (origin.x + 1)));
        int dy = Math.max(0, Math.max(origin.y - tile.y, tile.y - (origin.y + 1)));
        return dx * dx + dy * dy;
    }

    public static boolean hasTrap(MapInfo t) {
        try {
            TrapType trap = t.getTrap();
            return trap != null && trap != TrapType.NONE;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean tileUsable(MapInfo t) {
        if (t == null) {
            return false;
        }
        if (!t.isPassable()) {
            return false;
        }
        if (!ALLOW_MINE_TILES && t.hasCheeseMine()) {
            return false;
        }
        TrapType trap = null;
        try {
            trap = t.getTrap();
        } catch (Exception e) {
            // Safe fallback for test mocks returning null or throwing on unstubbed methods
        }
        return ALLOW_TRAP_TILES || trap == null || trap == TrapType.NONE;
    }

    private static void block(boolean[] open, int ox, int oy, int x0, int y0, int x1, int y1) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                int ix = x - ox;
                int iy = y - oy;
                if (ix >= 0 && iy >= 0 && ix < WINDOW && iy < WINDOW) {
                    open[iy * WINDOW + ix] = false;
                }
            }
        }
    }

    private static boolean squareOpen(boolean[] open, int ix, int iy) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (!open[(iy + dy) * WINDOW + ix + dx]) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Known-blocked tiles on the outer edge of the 5x5 square around (ix, iy). */
    private static int blockedRing(boolean[] known, boolean[] open, int ix, int iy) {
        int blocked = 0;
        for (int k = 0; k < OUTER_DX.length; k++) {
            int jx = ix + OUTER_DX[k];
            int jy = iy + OUTER_DY[k];
            if (jx < 0 || jy < 0 || jx >= WINDOW || jy >= WINDOW) {
                continue;
            }
            int i = jy * WINDOW + jx;
            if (known[i] && !open[i]) {
                blocked++;
            }
        }
        return blocked;
    }

    private static boolean nearCat(MapLocation center, MapLocation[] cats, int catCount) {
        for (int i = 0; i < catCount; i++) {
            if (bodyDistSq(center, cats[i]) <= CAT_CLEAR_SQ) {
                return true;
            }
        }
        return false;
    }
}