package ratatouillians.enemy_king;

import battlecode.common.Direction;
import battlecode.common.MapLocation;

/**
 * KingTrapRing - where to put rat traps around an enemy rat king so that its next step hurts.
 *
 * Engine facts this relies on (checked in the engine source):
 *   - a trap covers the 3x3 area around it (trigger radius squared 2);
 *   - a trap only fires when an enemy robot MOVES: after the move the engine checks every one of
 *     the robot's tiles, and a king has nine, so a trap fires when the king's NEW center is within
 *     2 tiles of the trap in both x and y (Chebyshev distance <= 2);
 *   - every trap in range fires during the same step, each dealing 50 damage, and is then removed;
 *   - nothing happens while the king stands still, and a baby rat can only place a trap on a tile
 *     next to it.
 *
 * The best places are the 16 tiles that touch the king's 3x3 body (Chebyshev distance 2 from its
 * center). With all 16 in place, a step in almost any direction fires 11 of them. Tiles along a side
 * fire on 5 of the king's 8 possible steps and corner tiles on only 3, so side tiles come first.
 *
 * Pure geometry (no RobotController), so it is cheap and easy to test.
 */
final class KingTrapRing {

    private KingTrapRing() {
    }

    /** Ring tiles are this far (Chebyshev) from the king's center: they touch its 3x3 body. */
    static final int RING_DISTANCE = 2;

    /** A trap fires when a robot's new center is within this Chebyshev distance of it (king body + trap area). */
    static final int TRIGGER_REACH = 2;

    private static final Direction[] MOVES = {
        Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
        Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
    };

    /** The 16 ring offsets from the king's center, and how many king steps fire a trap on each. */
    private static final int[][] OFFSETS = new int[16][2];
    private static final int[] FIRE_COUNT = new int[16];

    static {
        int n = 0;
        for (int dx = -RING_DISTANCE; dx <= RING_DISTANCE; dx++) {
            for (int dy = -RING_DISTANCE; dy <= RING_DISTANCE; dy++) {
                if (Math.max(Math.abs(dx), Math.abs(dy)) != RING_DISTANCE) {
                    continue;
                }
                OFFSETS[n][0] = dx;
                OFFSETS[n][1] = dy;
                int fires = 0;
                for (Direction move : MOVES) {
                    if (Math.max(Math.abs(dx - move.dx), Math.abs(dy - move.dy)) <= TRIGGER_REACH) {
                        fires++;
                    }
                }
                FIRE_COUNT[n] = fires;
                n++;
            }
        }
    }

    /** True if a trap at 'trap' goes off when a king centered at 'center' takes one step in direction 'move'. */
    static boolean firesOnMove(MapLocation center, Direction move, MapLocation trap) {
        MapLocation moved = center.add(move);
        return Math.max(Math.abs(moved.x - trap.x), Math.abs(moved.y - trap.y)) <= TRIGGER_REACH;
    }

    /** How many of a king's 8 possible one-tile steps would set off a trap on this tile. */
    static int stepsThatFire(MapLocation center, MapLocation trap) {
        int fires = 0;
        for (Direction move : MOVES) {
            if (firesOnMove(center, move, trap)) {
                fires++;
            }
        }
        return fires;
    }

    /**
     * The 16 tiles touching the king's body, best first: tiles that fire on more king steps come
     * first, and among equals the one closest to 'from' (the rat that will place the trap).
     */
    static MapLocation[] ordered(MapLocation kingCenter, MapLocation from) {
        MapLocation[] tiles = new MapLocation[16];
        int[] keys = new int[16];
        for (int i = 0; i < 16; i++) {
            MapLocation t = kingCenter.translate(OFFSETS[i][0], OFFSETS[i][1]);
            int key = FIRE_COUNT[i] * 10000 - t.distanceSquaredTo(from);
            // insertion sort, highest key first (keeps the bytecode cost low)
            int j = i;
            while (j > 0 && keys[j - 1] < key) {
                tiles[j] = tiles[j - 1];
                keys[j] = keys[j - 1];
                j--;
            }
            tiles[j] = t;
            keys[j] = key;
        }
        return tiles;
    }
}
