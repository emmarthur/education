package ratatouillians.pathfinding;

import battlecode.common.Direction;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

public final class Overlay {
    public static final int WINDOW_SIZE = 15;

    private Overlay() {
    }

    public static void clear(int[] masks) {
        for (int i = 0; i < masks.length; i++) {
            masks[i] = 0;
        }
    }

    public static void addWindowBit(int[] mask, int x, int y, int x0, int y0) {
        int lx = x - x0;
        int ly = y - y0;
        if (lx >= 0 && lx < WINDOW_SIZE && ly >= 0 && ly < WINDOW_SIZE) {
            mask[ly] |= 1 << lx;
        }
    }

    public static void build(
            RobotInfo[] robots, int x0, int y0,
            int[] unit, int[] dangerA, int[] dangerB) {
        clear(unit);
        clear(dangerA);
        clear(dangerB);
        if (robots == null) {
            return;
        }
        for (int i = 0; i < robots.length; i++) {
            RobotInfo robot = robots[i];
            if (robot == null) {
                continue;
            }
            int rx = robot.getLocation().x;
            int ry = robot.getLocation().y;
            addWindowBit(unit, rx, ry, x0, y0);

            if (robot.getType() == UnitType.CAT) {
                buildCat(robot, x0, y0, dangerA, dangerB);
            }
        }
    }

    private static void buildCat(
            RobotInfo cat, int x0, int y0, int[] dangerA, int[] dangerB) {
        int cx = cat.getLocation().x;
        int cy = cat.getLocation().y;

        for (int dy = 0; dy <= 1; dy++) {
            for (int dx = 0; dx <= 1; dx++) {
                addWindowBit(dangerA, cx + dx, cy + dy, x0, y0);
            }
        }

        Direction facing = cat.getDirection();
        int fx = facingDeltaX(facing);
        int fy = facingDeltaY(facing);
        paintCone(cx, cy, x0, y0, facing, fx, fy, dangerB);
        if (hasFacing(facing)) {
            addWindowBit(dangerA, cx + fx, cy + fy, x0, y0);
        }
    }

    private static int facingDeltaX(Direction facing) {
        return facing == null ? 0 : facing.dx;
    }

    private static int facingDeltaY(Direction facing) {
        return facing == null ? 0 : facing.dy;
    }

    private static boolean hasFacing(Direction facing) {
        return facing != null && facing != Direction.CENTER;
    }

    private static void paintCone(
            int cx, int cy, int x0, int y0, Direction facing, int fx, int fy, int[] dangerB) {
        for (int dy = -4; dy <= 4; dy++) {
            paintConeRow(cx, cy, x0, y0, facing, fx, fy, dy, dangerB);
        }
    }

    private static void paintConeRow(
            int cx, int cy, int x0, int y0, Direction facing,
            int fx, int fy, int dy, int[] dangerB) {
        for (int dx = -4; dx <= 4; dx++) {
            if (inCone(dx, dy, facing, fx, fy)) {
                addWindowBit(dangerB, cx + dx, cy + dy, x0, y0);
            }
        }
    }

    private static boolean inCone(int dx, int dy, Direction facing, int fx, int fy) {
        if (dx * dx + dy * dy > 13) {
            return false;
        }
        return facing == null || facing == Direction.CENTER || dx * fx + dy * fy >= 0;
    }
}
