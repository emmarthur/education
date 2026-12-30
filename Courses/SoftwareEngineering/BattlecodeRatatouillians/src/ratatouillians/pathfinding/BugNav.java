package ratatouillians.pathfinding;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.RobotController;
import battlecode.common.MapLocation;

public final class BugNav {
    public static final int BUG_MAX_STEPS = 40;

    private static boolean active;
    private static int hand;
    private static int bestDist;
    private static int steps;
    private static int cooldown;
    private static Direction lastDir;
    private static MapLocation startTile;
    private static Direction startDir;

    private BugNav() {
    }

    public static void reset() {
        active = false;
        hand = 0;
        bestDist = Integer.MAX_VALUE;
        steps = 0;
        cooldown = 0;
        lastDir = null;
        startTile = null;
        startDir = null;
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isCooldown() {
        return cooldown > 0;
    }

    public static void tickRound() {
        if (cooldown > 0) {
            cooldown--;
        }
    }

    public static void enter(RobotController rc, MapLocation goal) {
        active = true;
        hand = rc.getID() & 1;
        bestDist = rc.getLocation().distanceSquaredTo(goal);
        lastDir = rc.getLocation().directionTo(goal);
        startTile = rc.getLocation();
        startDir = lastDir;
        steps = 0;
    }

    public static Nav.Result step(RobotController rc, MapLocation goal) throws GameActionException {
        if (!active) {
            return Nav.Result.WAITED;
        }
        MapLocation here = rc.getLocation();
        Nav.Result direct = tryDirectStep(rc, here, goal);
        if (direct != null) {
            return direct;
        }
        return followWall(rc, here, goal);
    }

    private static Nav.Result tryDirectStep(RobotController rc, MapLocation here, MapLocation goal)
            throws GameActionException {
        Direction direct = here.directionTo(goal);
        if (!canTakeDirect(rc, here, goal, direct)) {
            return null;
        }
        turnToward(rc, direct);
        if (!rc.canMove(direct)) {
            return null;
        }
        rc.move(direct);
        active = false;
        return Nav.Result.MOVED;
    }

    private static boolean canTakeDirect(
            RobotController rc, MapLocation here, MapLocation goal, Direction direct)
            throws GameActionException {
        return direct != Direction.CENTER
                && here.distanceSquaredTo(goal) < bestDist
                && rc.canMove(direct);
    }

    private static void turnToward(RobotController rc, Direction direction) throws GameActionException {
        if (rc.getDirection() != direction && rc.canTurn(direction)) {
            rc.turn(direction);
        }
    }

    private static Nav.Result followWall(RobotController rc, MapLocation here, MapLocation goal)
            throws GameActionException {
        Direction chosen = scanOpenDirection(rc, here.directionTo(goal));
        if (chosen == null) {
            return Nav.Result.BLOCKED;
        }
        if (isOccupiedStep(rc, here, chosen)) {
            return Nav.Result.WAITED;
        }
        turnToward(rc, chosen);
        if (!rc.canMove(chosen)) {
            return Nav.Result.BLOCKED;
        }
        rc.move(chosen);
        recordWallStep(here, chosen, goal);
        return Nav.Result.MOVED;
    }

    private static Direction scanOpenDirection(RobotController rc, Direction direct)
            throws GameActionException {
        Direction scan = lastDir == null ? direct : lastDir;
        if (scan == null || scan == Direction.CENTER) {
            scan = Direction.NORTH;
        }
        scan = hand == 1 ? scan.rotateRight() : scan.rotateLeft();
        return firstMovable(rc, scan);
    }

    private static Direction firstMovable(RobotController rc, Direction scan)
            throws GameActionException {
        for (int i = 0; i < 8; i++) {
            if (rc.canMove(scan)) {
                return scan;
            }
            scan = hand == 1 ? scan.rotateLeft() : scan.rotateRight();
        }
        return null;
    }

    private static boolean isOccupiedStep(RobotController rc, MapLocation here, Direction chosen)
            throws GameActionException {
        MapLocation next = here.add(chosen);
        return rc.canSenseLocation(next) && rc.senseRobotAtLocation(next) != null;
    }

    private static void recordWallStep(MapLocation here, Direction chosen, MapLocation goal) {
        lastDir = chosen;
        steps++;
        int dist = here.add(chosen).distanceSquaredTo(goal);
        if (dist < bestDist) {
            bestDist = dist;
        }
        if (steps >= BUG_MAX_STEPS) {
            active = false;
            cooldown = 10;
        } else if (loopsToStart(here, chosen)) {
            hand ^= 1;
            active = false;
        }
    }

    private static boolean loopsToStart(MapLocation here, Direction chosen) {
        return here.add(chosen).equals(startTile) && chosen == startDir;
    }

    public static int getSteps() {
        return steps;
    }
}
