package ratatouillians.pathfinding;

import battlecode.common.MapLocation;

public final class LocalBfs {
    public static final int WINDOW_RADIUS = 7;
    public static final int WINDOW_SIZE = 15;
    public static final int MAX_D = 16;
    public static final int NO_PATH = -1;

    public static int[][] layer = new int[MAX_D + 1][WINDOW_SIZE];
    public static int[] vis = new int[WINDOW_SIZE];
    public static int[] h = new int[WINDOW_SIZE];

    private LocalBfs() {
    }

    public static void init() {
        layer = new int[MAX_D + 1][WINDOW_SIZE];
        vis = new int[WINDOW_SIZE];
        h = new int[WINDOW_SIZE];
    }

    public static int floodFill(
            int hereX, int hereY, int x0, int y0,
            int[] goalMask, int[] blocked) {
        int localX = hereX - x0;
        int localY = hereY - y0;
        if (!insideWindow(localX, localY)) {
            return NO_PATH;
        }

        seedLayers(goalMask, blocked);
        if (onGoal(goalMask, localX, localY)) {
            return 0;
        }

        for (int d = 1; d <= MAX_D; d++) {
            if (!expandLayer(d, blocked)) {
                return NO_PATH;
            }
            if (neighborInLayer(localX, localY, d)) {
                return d;
            }
        }
        return NO_PATH;
    }

    private static boolean insideWindow(int localX, int localY) {
        return localX >= 0 && localX < WINDOW_SIZE && localY >= 0 && localY < WINDOW_SIZE;
    }

    private static void seedLayers(int[] goalMask, int[] blocked) {
        for (int r = 0; r < WINDOW_SIZE; r++) {
            vis[r] = goalMask[r] & ~blocked[r] & 0x7FFF;
            layer[0][r] = vis[r];
            clearLaterLayers(r);
        }
    }

    private static void clearLaterLayers(int row) {
        for (int d = 1; d <= MAX_D; d++) {
            layer[d][row] = 0;
        }
    }

    private static boolean onGoal(int[] goalMask, int localX, int localY) {
        return (goalMask[localY] & (1 << localX)) != 0;
    }

    private static boolean expandLayer(int distance, int[] blocked) {
        spreadHorizontal(distance - 1);
        boolean empty = true;
        for (int r = 0; r < WINDOW_SIZE; r++) {
            int next = nextRowBits(r, blocked);
            layer[distance][r] = next;
            vis[r] |= next;
            if (next != 0) {
                empty = false;
            }
        }
        return !empty;
    }

    private static void spreadHorizontal(int previous) {
        for (int r = 0; r < WINDOW_SIZE; r++) {
            h[r] = horizontal(layer[previous][r]);
        }
    }

    private static int horizontal(int bits) {
        return (bits | (bits << 1) | (bits >>> 1)) & 0x7FFF;
    }

    private static int nextRowBits(int row, int[] blocked) {
        int above = row == 0 ? 0 : h[row - 1];
        int below = row == WINDOW_SIZE - 1 ? 0 : h[row + 1];
        return (h[row] | above | below) & ~blocked[row] & ~vis[row] & 0x7FFF;
    }

    public static void extendOneLayer(int distance, int[] blocked) {
        if (distance < 1 || distance > MAX_D) {
            return;
        }
        spreadHorizontal(distance - 1);
        for (int r = 0; r < WINDOW_SIZE; r++) {
            int next = nextRowBits(r, blocked);
            layer[distance][r] = next;
            vis[r] |= next;
        }
    }

    private static boolean neighborInLayer(int x, int y, int d) {
        int left = x == 0 ? 0 : 1 << (x - 1);
        int center = 1 << x;
        int right = x == WINDOW_SIZE - 1 ? 0 : 1 << (x + 1);
        int diagonalAndVertical = left | center | right;
        return (y > 0 && (layer[d][y - 1] & diagonalAndVertical) != 0)
                || ((layer[d][y] & (left | right)) != 0)
                || (y < WINDOW_SIZE - 1 && (layer[d][y + 1] & diagonalAndVertical) != 0);
    }

    public static boolean isCandidate(int x, int y, int distance, int x0, int y0) {
        int lx = x - x0;
        int ly = y - y0;
        return lx >= 0 && lx < WINDOW_SIZE && ly >= 0 && ly < WINDOW_SIZE
                && distance >= 1 && distance <= MAX_D
                && (layer[distance][ly] & (1 << lx)) != 0;
    }

    public static boolean candidateInAnyFurtherLayer(
            int x, int y, int distance, int x0, int y0) {
        int lx = x - x0;
        int ly = y - y0;
        if (lx < 0 || lx >= WINDOW_SIZE || ly < 0 || ly >= WINDOW_SIZE) {
            return false;
        }
        for (int d = distance; d <= MAX_D; d++) {
            if ((layer[d][ly] & (1 << lx)) != 0) {
                return true;
            }
        }
        return false;
    }

    public static boolean isCandidateWithinNextLayer(
            int x, int y, int distance, int x0, int y0) {
        return isCandidateWithinLayers(x, y, distance, distance + 1, x0, y0);
    }

    public static boolean isCandidateWithinLayers(
            int x, int y, int firstLayer, int lastLayer, int x0, int y0) {
        int lx = x - x0;
        int ly = y - y0;
        if (lx < 0 || lx >= WINDOW_SIZE || ly < 0 || ly >= WINDOW_SIZE) {
            return false;
        }
        int last = Math.min(MAX_D, lastLayer);
        for (int d = firstLayer; d <= last; d++) {
            if ((layer[d][ly] & (1 << lx)) != 0) {
                return true;
            }
        }
        return false;
    }

    public static MapLocation[] candidateLocations(
            int hereX, int hereY, int distance, int x0, int y0) {
        MapLocation[] out = new MapLocation[8];
        int n = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int x = hereX + dx;
                int y = hereY + dy;
                if (isCandidate(x, y, distance, x0, y0)) {
                    out[n++] = new MapLocation(x, y);
                }
            }
        }
        MapLocation[] trimmed = new MapLocation[n];
        for (int i = 0; i < n; i++) {
            trimmed[i] = out[i];
        }
        return trimmed;
    }
}
