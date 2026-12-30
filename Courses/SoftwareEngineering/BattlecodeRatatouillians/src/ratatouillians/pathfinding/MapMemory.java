package ratatouillians.pathfinding;

import battlecode.common.MapInfo;
import battlecode.common.RobotController;

public final class MapMemory {
    public static final int SIZE = 60;

    public static final int SYM_ROT180 = 1;
    public static final int SYM_FLIP_X = 2;
    public static final int SYM_FLIP_Y = 4;

    public static long[] wall = new long[SIZE];
    public static long[] dirt = new long[SIZE];
    public static long[] known = new long[SIZE];
    public static long[] inferred = new long[SIZE];

    public static int width;
    public static int height;
    public static int alive = SYM_ROT180 | SYM_FLIP_X | SYM_FLIP_Y;
    private static boolean initialized;

    private MapMemory() {
    }

    public static void init(RobotController rc) {
        if (!initialized) {
            wall = new long[SIZE];
            dirt = new long[SIZE];
            known = new long[SIZE];
            inferred = new long[SIZE];
            width = rc.getMapWidth();
            height = rc.getMapHeight();
            alive = SYM_ROT180 | SYM_FLIP_X | SYM_FLIP_Y;
            initialized = true;
        }
    }

    public static void reset() {
        for (int y = 0; y < SIZE; y++) {
            wall[y] = 0;
            dirt[y] = 0;
            known[y] = 0;
            inferred[y] = 0;
        }
        width = 0;
        height = 0;
        alive = SYM_ROT180 | SYM_FLIP_X | SYM_FLIP_Y;
        initialized = false;
    }

    public static void observe(RobotController rc) {
        observe(rc, rc.senseNearbyMapInfos());
    }

    public static void observe(RobotController rc, MapInfo[] tiles) {
        if (!initialized) {
            init(rc);
        }
        if (tiles == null) {
            return;
        }
        for (int i = 0; i < tiles.length; i++) {
            recordTile(tiles[i]);
        }
    }

    private static void recordTile(MapInfo tile) {
        int x = tile.getMapLocation().x;
        int y = tile.getMapLocation().y;
        if (offMap(x, y)) {
            return;
        }
        boolean wallState = tile.isWall();
        boolean dirtState = tile.isDirt();
        boolean newlyKnown = (known[y] & (1L << x)) == 0;
        if (newlyKnown) {
            eliminateBeforeInference(x, y, wallState);
        }
        writeObserved(x, y, wallState, dirtState);
        if (newlyKnown && alive != 0) {
            inferMirrors(x, y, wallState);
        }
    }

    private static boolean offMap(int x, int y) {
        return x < 0 || y < 0 || x >= width || y >= height;
    }

    private static void writeObserved(int x, int y, boolean wallState, boolean dirtState) {
        long bit = 1L << x;
        wall[y] &= ~bit;
        dirt[y] &= ~bit;
        inferred[y] &= ~bit;
        known[y] |= bit;
        if (wallState) {
            wall[y] |= bit;
        }
        if (dirtState) {
            dirt[y] |= bit;
        }
    }

    private static void eliminateBeforeInference(int x, int y, boolean wallState) {
        if (alive == 0) {
            return;
        }
        if ((alive & SYM_ROT180) != 0
                && conflicts(width - 1 - x, height - 1 - y, wallState)) {
            alive &= ~SYM_ROT180;
        }
        if ((alive & SYM_FLIP_X) != 0
                && conflicts(width - 1 - x, y, wallState)) {
            alive &= ~SYM_FLIP_X;
        }
        if ((alive & SYM_FLIP_Y) != 0
                && conflicts(x, height - 1 - y, wallState)) {
            alive &= ~SYM_FLIP_Y;
        }
    }

    private static boolean conflicts(int mx, int my, boolean wallState) {
        if (mx < 0 || my < 0 || mx >= width || my >= height) {
            return true;
        }
        if ((known[my] & (1L << mx)) == 0) {
            return false;
        }
        boolean mirroredWall = (wall[my] & (1L << mx)) != 0;
        return mirroredWall != wallState;
    }

    private static void inferMirrors(int x, int y, boolean wallState) {
        int mx = -1;
        int my = -1;
        boolean unanimous = true;

        int[] mirror = new int[] { mx, my, unanimous ? 1 : 0 };
        considerRot(x, y, mirror);
        considerFlipX(x, y, mirror);
        considerFlipY(x, y, mirror);
        mx = mirror[0];
        my = mirror[1];
        unanimous = mirror[2] == 1;
        if (!unanimous || offMap(mx, my)) {
            return;
        }
        if ((known[my] & (1L << mx)) == 0) {
            known[my] |= 1L << mx;
            inferred[my] |= 1L << mx;
            wall[my] &= ~(1L << mx);
            if (wallState) {
                wall[my] |= 1L << mx;
            }
        }
    }

    public static int openNeighbors(int x, int y) {
        int count = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (isOpenNeighbor(x, y, dx, dy)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean isOpenNeighbor(int x, int y, int dx, int dy) {
        if (dx == 0 && dy == 0) {
            return false;
        }
        int tx = x + dx;
        int ty = y + dy;
        if (offMap(tx, ty)) {
            return false;
        }
        long bit = 1L << tx;
        return (wall[ty] & bit) == 0 && (dirt[ty] & bit) == 0;
    }

    private static void considerRot(int x, int y, int[] mirror) {
        if ((alive & SYM_ROT180) == 0) {
            return;
        }
        mirror[0] = width - 1 - x;
        mirror[1] = height - 1 - y;
    }

    private static void considerFlipX(int x, int y, int[] mirror) {
        if ((alive & SYM_FLIP_X) == 0) {
            return;
        }
        acceptMirror(width - 1 - x, y, mirror);
    }

    private static void considerFlipY(int x, int y, int[] mirror) {
        if ((alive & SYM_FLIP_Y) == 0) {
            return;
        }
        acceptMirror(x, height - 1 - y, mirror);
    }

    private static void acceptMirror(int tx, int ty, int[] mirror) {
        if (mirror[0] == -1) {
            mirror[0] = tx;
            mirror[1] = ty;
        } else if (mirror[0] != tx || mirror[1] != ty) {
            mirror[2] = 0;
        }
    }

    public static boolean isBlocked(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return true;
        }
        long bit = 1L << x;
        return (wall[y] & bit) != 0 || (dirt[y] & bit) != 0;
    }

    public static int getAliveHypotheses() {
        return alive;
    }
}
