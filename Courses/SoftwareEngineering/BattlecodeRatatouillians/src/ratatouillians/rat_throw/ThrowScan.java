package ratatouillians.rat_throw;

import battlecode.common.Direction;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

/**
 * Finds the first thing a thrown rat would hit in each of the 8 directions.
 *
 * Instead of walking 8 rays tile by tile (64 engine sense calls), every sensed tile and robot is
 * visited once and dropped onto the ray it lies on, if any. That costs one pass over data BabyRat
 * already sensed this turn and no extra engine calls, so it stays inside ThrowBudget.SCAN.
 * Directions outside the vision cone only know about the map edge and our own king.
 */
public final class ThrowScan {

    static final Direction[] DIRS = {
            Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
    };

    /** DIRS index for a unit step (sx, sy), looked up at (sx + 1) * 3 + (sy + 1). */
    private static final int[] DIR_INDEX = {5, 6, 7, 4, -1, 0, 3, 2, 1};

    /** First obstacle kind (ThrowScore constants) and its distance in tiles, per DIRS index. */
    static final int[] kinds = new int[8];
    static final int[] steps = new int[8];

    private static int bestScore = ThrowScore.FORBIDDEN;

    private ThrowScan() {
    }

    /** Fills kinds/steps for a rat standing at 'me'. 'ownKing' may be null. */
    public static void scan(MapLocation me, Team mine, RobotInfo[] robots, MapInfo[] tiles,
            MapLocation ownKing, int width, int height) {
        for (int i = 0; i < 8; i++) {
            int edge = edgeStep(me, DIRS[i], width, height);
            steps[i] = Math.min(edge, ThrowScore.RANGE + 1);
            kinds[i] = edge <= ThrowScore.RANGE ? ThrowScore.WALL : ThrowScore.NOTHING;
        }
        for (MapInfo t : tiles) {
            if (!t.isPassable()) {
                MapLocation l = t.getMapLocation();
                mark(l.x - me.x, l.y - me.y, ThrowScore.WALL);
            }
        }
        for (RobotInfo r : robots) {
            markRobot(me, r, mine);
        }
        if (ownKing != null) {
            markBody(me, ownKing.x - 1, ownKing.y - 1, 3, ThrowScore.ALLY);
        }
    }

    /** Best DIRS index to throw in, or -1 if no throw is possible; its score is in bestScore(). */
    public static int best(boolean carriedEnemy, boolean feedAllowed) {
        int bestIndex = -1;
        bestScore = ThrowScore.FORBIDDEN;
        for (int i = 0; i < 8; i++) {
            if (steps[i] <= 1) {
                continue;
            }
            int s = ThrowScore.score(kinds[i], steps[i], carriedEnemy, feedAllowed);
            if (s > bestScore) {
                bestScore = s;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    public static int bestScore() {
        return bestScore;
    }

    public static Direction direction(int index) {
        return DIRS[index];
    }

    /** Steps from 'me' in direction d until the next tile is off the map. */
    static int edgeStep(MapLocation me, Direction d, int width, int height) {
        return Math.min(axisStep(me.x, d.dx, width), axisStep(me.y, d.dy, height));
    }

    private static int axisStep(int pos, int delta, int size) {
        if (delta > 0) {
            return size - pos;
        }
        if (delta < 0) {
            return pos + 1;
        }
        return Integer.MAX_VALUE;
    }

    static int kindOf(RobotInfo r, Team mine) {
        if (r.getType() == UnitType.CAT) {
            return ThrowScore.CAT;
        }
        if (r.getTeam() == mine) {
            return ThrowScore.ALLY;
        }
        return r.getType() == UnitType.RAT_KING ? ThrowScore.ENEMY_KING : ThrowScore.ENEMY_RAT;
    }

    private static void markRobot(MapLocation me, RobotInfo r, Team mine) {
        MapLocation l = r.getLocation();
        int kind = kindOf(r, mine);
        if (r.getType() == UnitType.CAT) {
            markBody(me, l.x, l.y, 2, kind);
        } else if (r.getType() == UnitType.RAT_KING) {
            markBody(me, l.x - 1, l.y - 1, 3, kind);
        } else {
            mark(l.x - me.x, l.y - me.y, kind);
        }
    }

    /** Marks a size x size body whose bottom-left tile is (x0, y0). */
    private static void markBody(MapLocation me, int x0, int y0, int size, int kind) {
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                mark(x0 + i - me.x, y0 + j - me.y, kind);
            }
        }
    }

    /** Records 'kind' on the ray through offset (rx, ry) if it is the closest obstacle there. */
    static void mark(int rx, int ry, int kind) {
        int ax = Math.abs(rx);
        int ay = Math.abs(ry);
        if (ax != 0 && ay != 0 && ax != ay) {
            return;
        }
        int k = Math.max(ax, ay);
        if (k == 0 || k > ThrowScore.RANGE) {
            return;
        }
        int index = DIR_INDEX[(Integer.signum(rx) + 1) * 3 + Integer.signum(ry) + 1];
        if (k < steps[index]) {
            steps[index] = k;
            kinds[index] = kind;
        }
    }
}
