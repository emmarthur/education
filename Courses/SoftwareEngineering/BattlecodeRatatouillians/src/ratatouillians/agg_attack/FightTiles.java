package ratatouillians.agg_attack;

import battlecode.common.Direction;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.TrapType;
import battlecode.common.UnitType;

import ratatouillians.cats.CatAvoid;

/**
 * FightTiles - where a rat should stand in a fight: its own tile or one of the eight around it.
 *
 * Every tile the rat can stand on is described by what the enemies and allies EnemyTracker knows
 * would mean for a rat standing there, and the tiles are then ranked by these rules, in order:
 *
 *   1. Safety (0 worst .. 6 best). The worst thing that can happen to a rat is being picked up
 *      and thrown, which an enemy can do when it is next to the rat, looking at it and healthier.
 *        0  an enemy next to the tile can pick the rat up now
 *        1  a cat is about to walk over the tile
 *        2  an enemy two tiles away could step in and pick the rat up
 *        3  two or more enemies next to the tile and at most one ally beside it
 *        4  a cat is close
 *        5  two or more enemies within two tiles and no ally within two tiles
 *        6  none of these
 *      A lone enemy the rat could pick up or kill first does not count against the tile.
 *   2. Reach (only when the rat's bite is ready): 4 an enemy can be picked up, or an enemy king
 *      bitten; 3 exactly one enemy to bite, or a kill; 2 several enemies to bite; 1 an enemy
 *      within two tiles; 0 nothing.
 *   3. A tile holding one of our own rat traps.
 *   4. BOLD against a single enemy with the bite not ready: step out of an enemy king's reach.
 *   5. With the bite ready, diagonal contact with the nearest enemy rather than straight-on.
 *   6. BOLD: closer to the nearest enemy. RETREAT: further from it.
 *   7. Fewer enemies within two tiles, then closer to the nearest enemy, then the tile straight
 *      ahead (no turn needed). On a tie the rat stays where it is.
 *
 * A rat defending its attacked king swaps rules 1 and 2: reach comes first, whether or not its
 * bite is ready this turn, and safety only decides between tiles of equal reach. Every round the
 * attackers are left alone costs the king 10 health each, and in the first smoke test defenders
 * that ranked safety first stood two tiles off a swarm and never bit it. The one exception is a
 * tile a cat is about to walk over, which stays worse than any other.
 *
 * Bytecodes: at most 9 tiles x (MAX_ENEMIES + MAX_ALLIES) updates, all on preallocated arrays.
 * AggFight only calls choose() with FightBudget.FULL_FIGHT bytecodes left.
 */
public final class FightTiles {

    /** Index 0 is "stay"; 1-8 are the steps. */
    public static final Direction[] STEPS = {
        Direction.CENTER,
        Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
        Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
    };

    private static final int TILES = STEPS.length;

    /** Next to a tile (the bite and pick-up range). */
    static final int NEXT_SQ = GameConstants.ATTACK_DISTANCE_SQUARED;

    /** Within two tiles: one step away from contact. */
    static final int CLOSE_SQ = 8;

    /** A rat king bites, and is bitten, out to this distance from its centre. */
    static final int KING_REACH_SQ = GameConstants.RAT_KING_ATTACK_DISTANCE_SQUARED;

    private static final int RAT_SIGHT_SQ = UnitType.BABY_RAT.getVisionRadiusSquared();
    private static final int RAT_SIGHT_ANGLE = UnitType.BABY_RAT.getVisionAngle();
    private static final int BITE = GameConstants.RAT_BITE_DAMAGE;

    /** CatAvoid risk at which a cat is about to be on the tile (its emergency level). */
    static final int CAT_DEADLY = 60;

    /** CatAvoid risk of a tile close to a cat. */
    static final int CAT_NEAR = 30;

    static final int SAFE = 6;

    private static final boolean[] open = new boolean[TILES];
    private static final MapLocation[] tile = new MapLocation[TILES];
    private static final int[] nearDist = new int[TILES];
    private static final MapLocation[] nearEnemy = new MapLocation[TILES];
    private static final int[] safety = new int[TILES];
    private static final int[] reach = new int[TILES];
    private static final int[] enemiesClose = new int[TILES];
    private static final boolean[] kingReach = new boolean[TILES];
    private static final boolean[] onTrap = new boolean[TILES];
    private static final boolean[] ahead = new boolean[TILES];

    /** Our rat traps on the 3x3 around the rat, indexed (dx + 1) * 3 + (dy + 1). */
    private static final boolean[] trapAround = new boolean[TILES];

    // ---- Running totals for the tile describe() is working on ----
    /** Enemy rats next to the tile, and enemies within two tiles of it. */
    private static int next;
    private static int close;
    /** An enemy next to the tile that this rat could pick up, or kill with one bite. */
    private static boolean canTake;
    private static boolean kill;
    /** An enemy that can pick this rat up there now, or after one step. */
    private static boolean takenNow;
    private static boolean takenSoon;
    private static boolean touchesKing;
    private static int alliesNext;
    private static int alliesClose;

    private FightTiles() {
    }

    /**
     * Scores the nine tiles and returns the index into STEPS of the best one (0 = stay).
     *
     * @param tiles the map tiles the rat sensed this turn (may be null); only read for our traps
     * @param stance a FightStance value
     * @param defending true for a rat next to its own king while that king is under attack
     */
    public static int choose(RobotController rc, MapInfo[] tiles, int stance, boolean defending) {
        MapLocation me = rc.getLocation();
        Direction facing = rc.getDirection();
        int myHp = rc.getHealth();
        boolean ready = rc.isActionReady();
        findOurTraps(rc, me, tiles);
        for (int k = 0; k < TILES; k++) {
            Direction step = STEPS[k];
            boolean canStand = k == 0 || rc.canMove(step);
            open[k] = canStand;
            if (canStand) {
                describe(k, k == 0 ? me : me.add(step), step, facing, myHp);
            }
        }
        boolean kiteKing = stance == FightStance.BOLD && !ready
                && EnemyTracker.enemyRats + EnemyTracker.enemyKings == 1;
        int best = 0;
        for (int k = 1; k < TILES; k++) {
            if (open[k] && better(k, best, ready, stance, kiteKing, defending)) {
                best = k;
            }
        }
        return best;
    }

    /** True when a cat is about to be on tile k (and no enemy rat can pick the rat up there). */
    private static boolean catDeadly(int k) {
        return safety[k] == 1;
    }

    /** Fills in everything known about standing on tile k. */
    private static void describe(int k, MapLocation at, Direction step, Direction facing, int myHp) {
        tile[k] = at;
        ahead[k] = k == 0 || step == facing;
        onTrap[k] = trapAround[(step.dx + 1) * 3 + step.dy + 1];

        int near = Integer.MAX_VALUE;
        MapLocation nearLoc = null;
        next = 0;
        close = 0;
        canTake = false;
        takenNow = false;
        takenSoon = false;
        touchesKing = false;
        kill = false;
        for (int e = EnemyTracker.enemyCount; --e >= 0;) {
            MapLocation eLoc = EnemyTracker.enemyLoc[e];
            int d = at.distanceSquaredTo(eLoc);
            if (d < near) {
                near = d;
                nearLoc = eLoc;
            }
            if (d <= CLOSE_SQ) {
                weighEnemy(e, eLoc, d, at, myHp);
            }
        }
        countAllies(at);

        nearDist[k] = near;
        nearEnemy[k] = nearLoc;
        enemiesClose[k] = close;
        kingReach[k] = touchesKing;
        boolean strikeFirst = canTake || kill;
        safety[k] = safetyOf(takenNow, takenSoon, strikeFirst, next, close, alliesNext, alliesClose,
                CatAvoid.riskAt(at));
        reach[k] = reachOf(canTake || touchesKing, kill, next, close);
    }

    /** Adds what enemy e, d away and within two tiles of 'at', means for a rat standing there. */
    private static void weighEnemy(int e, MapLocation eLoc, int d, MapLocation at, int myHp) {
        close++;
        if (EnemyTracker.enemyIsKing[e]) {
            touchesKing = true;
            return;
        }
        int eHp = EnemyTracker.enemyHp[e];
        boolean watching = watches(eLoc, EnemyTracker.enemyDir[e], at);
        boolean stronger = eHp > myHp;
        if (d > NEXT_SQ) {
            takenSoon |= watching && stronger;
            return;
        }
        next++;
        kill |= eHp <= BITE;
        canTake |= eHp < myHp || !watching;
        if (watching) {
            takenNow |= stronger;
            takenSoon |= stronger || d == 1;
        }
    }

    /** Counts our rats next to 'at' and within two tiles of it. */
    private static void countAllies(MapLocation at) {
        alliesNext = 0;
        alliesClose = 0;
        for (int a = EnemyTracker.allyCount; --a >= 0;) {
            int d = at.distanceSquaredTo(EnemyTracker.allyLoc[a]);
            if (d <= CLOSE_SQ) {
                alliesClose++;
                if (d <= NEXT_SQ) {
                    alliesNext++;
                }
            }
        }
    }

    /** True if an enemy rat at 'from' facing 'dir' has 'at' inside its vision cone. */
    private static boolean watches(MapLocation from, Direction dir, MapLocation at) {
        if (dir == Direction.CENTER) {
            return true;
        }
        return from.isWithinDistanceSquared(at, RAT_SIGHT_SQ, dir, RAT_SIGHT_ANGLE);
    }

    static int safetyOf(boolean takenNow, boolean takenSoon, boolean strikeFirst, int next,
            int close, int alliesNext, int alliesClose, int catRisk) {
        if (takenNow && !(strikeFirst && next == 1)) {
            return 0;
        }
        if (catRisk >= CAT_DEADLY) {
            return 1;
        }
        if (takenSoon && !(strikeFirst && close == 1)) {
            return 2;
        }
        return crowdSafety(next, close, alliesNext, alliesClose, catRisk);
    }

    /** Safety 3-6: nobody can pick the rat up there, so what counts is being outnumbered or a cat. */
    private static int crowdSafety(int next, int close, int alliesNext, int alliesClose,
            int catRisk) {
        if (next > 1 && alliesNext <= 1) {
            return 3;
        }
        if (catRisk >= CAT_NEAR) {
            return 4;
        }
        if (close > 1 && alliesClose == 0) {
            return 5;
        }
        return SAFE;
    }

    static int reachOf(boolean prize, boolean kill, int next, int close) {
        if (prize) {
            return 4;
        }
        if (next == 1 || kill) {
            return 3;
        }
        if (next > 0) {
            return 2;
        }
        return close > 0 ? 1 : 0;
    }

    /** True if tile a is a better place to stand than tile b. */
    private static boolean better(int a, int b, boolean ready, int stance, boolean kiteKing,
            boolean defending) {
        if (defending && reach[a] != reach[b] && !catDeadly(a) && !catDeadly(b)) {
            return reach[a] > reach[b];
        }
        if (safety[a] != safety[b]) {
            return safety[a] > safety[b];
        }
        if (ready && reach[a] != reach[b]) {
            return reach[a] > reach[b];
        }
        if (onTrap[a] != onTrap[b]) {
            return onTrap[a];
        }
        return betterRange(a, b, ready, stance, kiteKing);
    }

    /** Rules 4-7: two tiles that are equally safe and reach as much, compared by their range. */
    private static boolean betterRange(int a, int b, boolean ready, int stance, boolean kiteKing) {
        if (kiteKing && kingReach[a] != kingReach[b]) {
            return !kingReach[a];
        }
        int da = nearDist[a];
        int db = nearDist[b];
        if (da == db) {
            return enemiesClose[a] != enemiesClose[b]
                    ? enemiesClose[a] < enemiesClose[b]
                    : ahead[a] && !ahead[b];
        }
        if (ready && !onTrap[a] && da + db == 3) {
            return da == 2;
        }
        return betterForStance(a, b, stance, da, db);
    }

    /** Rules 6-7: closer when bold, further when retreating, otherwise fewer enemies then closer. */
    private static boolean betterForStance(int a, int b, int stance, int da, int db) {
        if (stance == FightStance.BOLD) {
            return da < db;
        }
        if (stance == FightStance.RETREAT) {
            return da > db;
        }
        if (enemiesClose[a] != enemiesClose[b]) {
            return enemiesClose[a] < enemiesClose[b];
        }
        return da < db;
    }

    /** Marks which of the 3x3 tiles around the rat hold one of our rat traps. */
    private static void findOurTraps(RobotController rc, MapLocation me, MapInfo[] tiles) {
        java.util.Arrays.fill(trapAround, false);
        if (tiles == null || rc.getNumberRatTraps() == 0) {
            return;
        }
        for (int i = tiles.length; --i >= 0;) {
            MapInfo info = tiles[i];
            if (info.getTrap() != TrapType.RAT_TRAP) {
                continue;
            }
            // Within the 3x3 around the rat: at most one tile away on both axes (squared distance 2).
            MapLocation loc = info.getMapLocation();
            if (me.distanceSquaredTo(loc) <= 2) {
                trapAround[(loc.x - me.x + 1) * 3 + loc.y - me.y + 1] = true;
            }
        }
    }

    // ---- What choose() found, for the caller and for tests ----

    public static MapLocation tileAt(int k) {
        return tile[k];
    }

    public static boolean isOpen(int k) {
        return open[k];
    }

    public static int safetyAt(int k) {
        return safety[k];
    }

    public static int reachAt(int k) {
        return reach[k];
    }

    /** Squared distance from tile k to the nearest known enemy. */
    public static int nearestEnemyDistAt(int k) {
        return nearDist[k];
    }

    /** The known enemy nearest to tile k, or null. */
    public static MapLocation nearestEnemyAt(int k) {
        return nearEnemy[k];
    }
}
