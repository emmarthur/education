package ratatouillians.agg_attack;

import battlecode.common.Direction;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

/**
 * EnemyTracker - one rat's picture of the fight around it, rebuilt once a turn from the robots
 * BabyRat already sensed.
 *
 * A baby rat only sees a 90 degree cone, so an enemy it has just turned away from disappears from
 * its senses while still standing next to it. Enemies are therefore remembered for MEMORY_ROUNDS
 * after they were last seen, unless the rat can see their tile and it is empty, or sees the same
 * robot somewhere else. A remembered enemy keeps the health and facing it had when last seen.
 *
 * The lists are capped (the MAX_ENEMIES and MAX_ALLIES nearest) so the tile scoring that reads
 * them has a known worst-case bytecode cost; the counts and health totals cover every robot seen.
 * Each robot runs its own copy of this code, so the static fields are per-robot state.
 */
public final class EnemyTracker {

    /** Enemies kept for tile scoring. */
    public static final int MAX_ENEMIES = 6;

    /** Allies kept for tile scoring. */
    public static final int MAX_ALLIES = 6;

    /** An enemy that has not been seen for this many rounds is forgotten. */
    public static final int MEMORY_ROUNDS = 3;

    // ---- Enemies known this turn: seen first, then remembered ----
    public static int enemyCount = 0;
    public static final MapLocation[] enemyLoc = new MapLocation[MAX_ENEMIES];
    public static final int[] enemyHp = new int[MAX_ENEMIES];
    public static final Direction[] enemyDir = new Direction[MAX_ENEMIES];
    public static final boolean[] enemyIsKing = new boolean[MAX_ENEMIES];
    /** The sensed robot, or null for an enemy that is only remembered. */
    public static final RobotInfo[] enemyInfo = new RobotInfo[MAX_ENEMIES];
    private static final int[] enemyId = new int[MAX_ENEMIES];
    private static final int[] enemyRound = new int[MAX_ENEMIES];
    private static final int[] enemyDist = new int[MAX_ENEMIES];

    /** Enemy baby rats known (seen or remembered). */
    public static int enemyRats = 0;
    /** Enemy rat kings known. */
    public static int enemyKings = 0;
    /** Total health of the known enemies. */
    public static int enemyHealth = 0;

    // ---- Our baby rats in sight (never this rat itself) ----
    public static int allyCount = 0;
    public static final MapLocation[] allyLoc = new MapLocation[MAX_ALLIES];
    private static final int[] allyDist = new int[MAX_ALLIES];
    public static int allyRats = 0;
    public static int allyHealth = 0;

    /** The nearest enemy this rat can see right now, or null. */
    public static RobotInfo nearestSeen = null;
    /** Where the nearest known enemy is (seen or remembered), or null. */
    public static MapLocation nearestKnown = null;
    /** The nearest cat in sight, or null. */
    public static RobotInfo nearestCat = null;
    /** Squared distances to nearestCat and nearestSeen while update() runs. */
    private static int catDist = Integer.MAX_VALUE;
    private static int seenDist = Integer.MAX_VALUE;

    // ---- What is carried over to the next turn ----
    private static int memCount = 0;
    private static final MapLocation[] memLoc = new MapLocation[MAX_ENEMIES];
    private static final int[] memHp = new int[MAX_ENEMIES];
    private static final Direction[] memDir = new Direction[MAX_ENEMIES];
    private static final boolean[] memIsKing = new boolean[MAX_ENEMIES];
    private static final int[] memId = new int[MAX_ENEMIES];
    private static final int[] memRound = new int[MAX_ENEMIES];

    private EnemyTracker() {
    }

    public static void reset() {
        enemyCount = 0;
        enemyRats = 0;
        enemyKings = 0;
        enemyHealth = 0;
        allyCount = 0;
        allyRats = 0;
        allyHealth = 0;
        nearestSeen = null;
        nearestKnown = null;
        nearestCat = null;
        memCount = 0;
    }

    /** Rebuilds the picture from the robots sensed this turn plus what is still remembered. */
    public static void update(RobotController rc, RobotInfo[] robots) {
        enemyCount = 0;
        enemyRats = 0;
        enemyKings = 0;
        enemyHealth = 0;
        allyCount = 0;
        allyRats = 0;
        allyHealth = 0;
        nearestSeen = null;
        nearestKnown = null;
        nearestCat = null;
        if (robots == null) {
            memCount = 0;
            return;
        }
        MapLocation me = rc.getLocation();
        Team us = rc.getTeam();
        int round = rc.getRoundNum();
        catDist = Integer.MAX_VALUE;
        seenDist = Integer.MAX_VALUE;
        for (int i = robots.length; --i >= 0;) {
            RobotInfo r = robots[i];
            if (r != null) {
                note(r, me, us, round);
            }
        }
        if (memCount > 0) {
            recall(rc, me, round);
        }
        remember();
        findNearestKnown();
    }

    /** Files one sensed robot as a cat, one of our baby rats, or an enemy rat or king. */
    private static void note(RobotInfo r, MapLocation me, Team us, int round) {
        UnitType type = r.getType();
        MapLocation loc = r.getLocation();
        int dist = me.distanceSquaredTo(loc);
        if (type == UnitType.CAT) {
            if (dist < catDist) {
                catDist = dist;
                nearestCat = r;
            }
            return;
        }
        if (r.getTeam() == us) {
            if (type == UnitType.BABY_RAT) {
                allyRats++;
                allyHealth += r.getHealth();
                keepAlly(loc, dist);
            }
            return;
        }
        boolean king = type == UnitType.RAT_KING;
        count(king, r.getHealth());
        if (dist < seenDist) {
            seenDist = dist;
            nearestSeen = r;
        }
        keepEnemy(r, loc, r.getHealth(), r.getDirection(), king, r.getID(), round, dist);
    }

    private static void count(boolean king, int health) {
        if (king) {
            enemyKings++;
        } else {
            enemyRats++;
        }
        enemyHealth += health;
    }

    /** Keeps the MAX_ENEMIES nearest enemies. Returns false if this one was not kept. */
    private static boolean keepEnemy(RobotInfo info, MapLocation loc, int hp, Direction dir,
            boolean king, int id, int round, int dist) {
        int slot = enemyCount;
        if (slot >= MAX_ENEMIES) {
            slot = farthest(enemyDist, MAX_ENEMIES);
            if (enemyDist[slot] <= dist) {
                return false;
            }
        } else {
            enemyCount++;
        }
        enemyInfo[slot] = info;
        enemyLoc[slot] = loc;
        enemyHp[slot] = hp;
        enemyDir[slot] = dir;
        enemyIsKing[slot] = king;
        enemyId[slot] = id;
        enemyRound[slot] = round;
        enemyDist[slot] = dist;
        return true;
    }

    private static void keepAlly(MapLocation loc, int dist) {
        int slot = allyCount;
        if (slot >= MAX_ALLIES) {
            slot = farthest(allyDist, MAX_ALLIES);
            if (allyDist[slot] <= dist) {
                return;
            }
        } else {
            allyCount++;
        }
        allyLoc[slot] = loc;
        allyDist[slot] = dist;
    }

    private static int farthest(int[] dist, int n) {
        int worst = 0;
        for (int i = 1; i < n; i++) {
            if (dist[i] > dist[worst]) {
                worst = i;
            }
        }
        return worst;
    }

    /** Adds the enemies seen on earlier turns that this rat has no reason to think have gone. */
    private static void recall(RobotController rc, MapLocation me, int round) {
        int seen = enemyCount;
        for (int m = 0; m < memCount; m++) {
            if (round - memRound[m] > MEMORY_ROUNDS) {
                continue;
            }
            if (seenAgain(memId[m], seen) || rc.canSenseLocation(memLoc[m])) {
                continue;
            }
            if (keepEnemy(null, memLoc[m], memHp[m], memDir[m], memIsKing[m], memId[m], memRound[m],
                    me.distanceSquaredTo(memLoc[m]))) {
                count(memIsKing[m], memHp[m]);
            }
        }
    }

    private static boolean seenAgain(int id, int seen) {
        for (int i = 0; i < seen; i++) {
            if (enemyId[i] == id) {
                return true;
            }
        }
        return false;
    }

    private static void remember() {
        memCount = enemyCount;
        for (int i = enemyCount; --i >= 0;) {
            memLoc[i] = enemyLoc[i];
            memHp[i] = enemyHp[i];
            memDir[i] = enemyDir[i];
            memIsKing[i] = enemyIsKing[i];
            memId[i] = enemyId[i];
            memRound[i] = enemyRound[i];
        }
    }

    private static void findNearestKnown() {
        int best = Integer.MAX_VALUE;
        nearestKnown = null;
        for (int i = enemyCount; --i >= 0;) {
            if (enemyDist[i] < best) {
                best = enemyDist[i];
                nearestKnown = enemyLoc[i];
            }
        }
    }

    /**
     * Records a bite this rat just landed on the enemy in 'slot', so the rest of its turn is
     * planned against the enemy's new health. An enemy the bite killed is dropped.
     */
    public static void hit(int slot, int damage) {
        int hp = enemyHp[slot] - damage;
        if (hp > 0) {
            enemyHp[slot] = hp;
            enemyHealth -= damage;
            remember();
            return;
        }
        enemyHealth -= enemyHp[slot];
        if (enemyIsKing[slot]) {
            enemyKings--;
        } else {
            enemyRats--;
        }
        RobotInfo dead = enemyInfo[slot];
        int last = --enemyCount;
        enemyInfo[slot] = enemyInfo[last];
        enemyLoc[slot] = enemyLoc[last];
        enemyHp[slot] = enemyHp[last];
        enemyDir[slot] = enemyDir[last];
        enemyIsKing[slot] = enemyIsKing[last];
        enemyId[slot] = enemyId[last];
        enemyRound[slot] = enemyRound[last];
        enemyDist[slot] = enemyDist[last];
        enemyInfo[last] = null;
        remember();
        findNearestKnown();
        if (nearestSeen == dead) {
            findNearestSeen();
        }
    }

    private static void findNearestSeen() {
        int best = Integer.MAX_VALUE;
        nearestSeen = null;
        for (int i = enemyCount; --i >= 0;) {
            if (enemyInfo[i] != null && enemyDist[i] < best) {
                best = enemyDist[i];
                nearestSeen = enemyInfo[i];
            }
        }
    }

    /** True when this rat knows of an enemy rat or king, seen or remembered. */
    public static boolean hasEnemies() {
        return enemyCount > 0;
    }

    /** Squared distance from 'from' to the nearest known enemy, or Integer.MAX_VALUE. */
    public static int nearestEnemyDist(MapLocation from) {
        int best = Integer.MAX_VALUE;
        for (int i = enemyCount; --i >= 0;) {
            int d = from.distanceSquaredTo(enemyLoc[i]);
            if (d < best) {
                best = d;
            }
        }
        return best;
    }

    /**
     * The middle of the enemies within 'radiusSq' of 'from', or the nearest known enemy when none
     * is that close. This is where a rat with nobody next to it should be looking.
     */
    public static MapLocation centreOfEnemies(MapLocation from, int radiusSq) {
        int x = 0;
        int y = 0;
        int n = 0;
        for (int i = enemyCount; --i >= 0;) {
            MapLocation loc = enemyLoc[i];
            if (from.distanceSquaredTo(loc) <= radiusSq) {
                x += loc.x;
                y += loc.y;
                n++;
            }
        }
        return n > 0 ? new MapLocation(x / n, y / n) : nearestKnown;
    }
}
