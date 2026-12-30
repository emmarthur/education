package ratatouillians.enemy_king;

import battlecode.common.MapLocation;

/**
 * EnemyKingGuess - where the enemy king probably is, from the map's symmetry.
 *
 * Battlecode maps are symmetric, so the enemy king starts at the mirror image of ours. There are
 * three kinds of symmetry and we do not know which one this map has, so there are up to three
 * guesses: rotate half a turn, flip left-right, or flip top-bottom. Hunters visit them in turn.
 *
 * Pure logic (no RobotController).
 */
final class EnemyKingGuess {

    private EnemyKingGuess() {
    }

    /** Skip a guess this close (squared) to our own king: we would already see a king there. */
    static final int MIN_DISTANCE_FROM_OURS_SQ = 36;

    /**
     * The distinct mirror images of our king's position that are not on top of it, in this order:
     * half-turn rotation, left-right flip, top-bottom flip. Each is moved onto the map so a 3x3 king fits.
     */
    static MapLocation[] candidates(int mapWidth, int mapHeight, MapLocation ourKing) {
        MapLocation[] raw = {
            new MapLocation(mapWidth - 1 - ourKing.x, mapHeight - 1 - ourKing.y),
            new MapLocation(mapWidth - 1 - ourKing.x, ourKing.y),
            new MapLocation(ourKing.x, mapHeight - 1 - ourKing.y),
        };
        MapLocation[] kept = new MapLocation[raw.length];
        int n = 0;
        for (MapLocation r : raw) {
            MapLocation c = new MapLocation(
                    Math.max(1, Math.min(mapWidth - 2, r.x)),
                    Math.max(1, Math.min(mapHeight - 2, r.y)));
            if (c.distanceSquaredTo(ourKing) < MIN_DISTANCE_FROM_OURS_SQ) {
                continue;
            }
            boolean duplicate = false;
            for (int i = 0; i < n; i++) {
                if (kept[i].equals(c)) {
                    duplicate = true;
                }
            }
            if (!duplicate) {
                kept[n++] = c;
            }
        }
        MapLocation[] out = new MapLocation[n];
        System.arraycopy(kept, 0, out, 0, n);
        return out;
    }
}
