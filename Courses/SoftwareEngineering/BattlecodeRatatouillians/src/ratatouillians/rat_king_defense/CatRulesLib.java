package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

import ratatouillians.RobotPlayer;
import ratatouillians.king.RatKing;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.SqueakLib;

/**
 * CatRulesLib (T9) - proper cat handling and unsafe mine blacklisting for the Rat King:
 *
 * <ul>
 *   <li>Detects both cat vision cones and the 2-3 tiles directly in front of a cat's 2x2 body
 *       (pounce/walk path) so the king never steps into them.
 *   <li>Remembers seen/squeaked cats for {@value #CAT_MEMORY_ROUNDS} rounds so the king does not
 *       walk straight back into a recently seen cat, and squeaks cat locations to baby rats.
 *   <li>Gates 10-cheese cat traps at bank &gt;= 150 normally, or down to &gt;= 30 when a cat is
 *       directly threatening the king.
 *   <li>Marks cat-camped mines unsafe for {@value #UNSAFE_MINE_ROUNDS} rounds and switches to
 *       another safe mine (or abandons even our only mine when rich or directly threatened).
 * </ul>
 */
public final class CatRulesLib {

    /** Rounds to remember a cat's last seen position ({@code RUN_CAT_ROUNDS = 15}). */
    public static final int CAT_MEMORY_ROUNDS = 15;

    /** Rounds to temporarily blacklist a cat-camped cheese mine ({@code RESET_UNSAFE_MINES = 75}). */
    public static final int UNSAFE_MINE_ROUNDS = 75;

    /** Squared distance from a mine within which a cat camps it (4 tiles -> 16). */
    public static final int MINE_CAT_CAMP_RADIUS_SQ = 16;

    /**
     * Squared king-to-mine distance where a direct cat attack means the approach itself is unsafe.
     * This catches narrow attack lanes even when the attacking cat is farther from the mine.
     */
    public static final int THREATENED_MINE_APPROACH_RADIUS_SQ = 25;

    /** Normal global cheese threshold for placing a 10-cheese cat trap. */
    public static final int CAT_TRAP_NORMAL_MIN_BANK = 150;

    /** Rare override bank threshold when a cat is directly threatening the king. */
    public static final int CAT_TRAP_EMERGENCY_MIN_BANK = 30;

    /** Bank threshold at which skipping even our only cat-camped mine is affordable. */
    public static final int UNSAFE_MINE_SKIP_MIN_BANK = 200;

    private static final int MAX_REMEMBERED_CATS = 4;
    private static final int[] remId = new int[MAX_REMEMBERED_CATS];
    private static final MapLocation[] remLoc = new MapLocation[MAX_REMEMBERED_CATS];
    private static final Direction[] remDir = new Direction[MAX_REMEMBERED_CATS];
    private static final int[] remRound = new int[MAX_REMEMBERED_CATS];
    private static int remCount = 0;

    private static final int MAX_UNSAFE_MINES = SharedArrayLib.MAX_MINES;
    private static final MapLocation[] unsafeMine = new MapLocation[MAX_UNSAFE_MINES];
    private static final int[] unsafeUntil = new int[MAX_UNSAFE_MINES];
    private static int unsafeCount = 0;

    private static int lastCatSqueakRound = -10;

    private CatRulesLib() {}

    /** Reset all remembered cats and unsafe mine timers (used between matches/unit tests). */
    public static void reset() {
        remCount = 0;
        unsafeCount = 0;
        lastCatSqueakRound = -10;
    }

    /** Number of currently remembered cats within {@value #CAT_MEMORY_ROUNDS} rounds. */
    public static int getRememberedCatCount() {
        return remCount;
    }

    /**
     * True if any tile of the king's 3x3 body centered at {@code kingCenter} overlaps the 2-3
     * tiles directly in front of {@code cat}'s 2x2 body (pounce/charge path).
     */
    public static boolean isInCatPouncePath(MapLocation kingCenter, RobotInfo cat) {
        if (kingCenter == null || cat == null || cat.getType() != UnitType.CAT) {
            return false;
        }
        Direction dir = cat.getDirection();
        if (dir == null || dir == Direction.CENTER) {
            return false;
        }
        MapLocation o = cat.getLocation();
        for (int k = 1; k <= 3; k++) {
            if (kingHitsCatTile(kingCenter, o.x + dir.dx * k, o.y + dir.dy * k)) {
                return true;
            }
        }
        return false;
    }

    private static boolean kingHitsCatTile(MapLocation kingCenter, int cx, int cy) {
        return kingCenter.x + 1 >= cx
                && kingCenter.x - 1 <= cx + 1
                && kingCenter.y + 1 >= cy
                && kingCenter.y - 1 <= cy + 1;
    }

    /**
     * True if {@code kingCenter} avoids both the vision cones and 3-tile forward pounce paths of
     * every cat in {@code catsAndRobots}.
     */
    public static boolean isTileSafeFromCats(MapLocation kingCenter, RobotInfo[] catsAndRobots) {
        if (kingCenter == null || catsAndRobots == null) {
            return true;
        }
        for (int i = 0; i < catsAndRobots.length; i++) {
            RobotInfo r = catsAndRobots[i];
            if (r == null || r.getType() != UnitType.CAT) {
                continue;
            }
            if (ThreatLib.isCatThreateningKing(kingCenter, r)
                    || isInCatPouncePath(kingCenter, r)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Updates the king's 15-round cat memory from directly sensed robots and any squeaked cat
     * alerts.
     */
    public static void updateKingCats(
            RobotController rc, RobotInfo[] visibleRobots, MapLocation[] squeakedCats) {
        if (rc == null) {
            return;
        }
        int round = rc.getRoundNum();
        ingestVisibleCats(visibleRobots, round);
        ingestSqueakedCats(squeakedCats, round);
        pruneExpiredCats(round);
    }

    private static void ingestVisibleCats(RobotInfo[] visibleRobots, int round) {
        if (visibleRobots == null) {
            return;
        }
        for (int i = 0; i < visibleRobots.length; i++) {
            RobotInfo r = visibleRobots[i];
            if (r != null && r.getType() == UnitType.CAT) {
                upsertCat(r.getID(), r.getLocation(), r.getDirection(), round);
            }
        }
    }

    private static void ingestSqueakedCats(MapLocation[] squeakedCats, int round) {
        if (squeakedCats == null) {
            return;
        }
        for (int i = 0; i < squeakedCats.length; i++) {
            MapLocation sLoc = squeakedCats[i];
            if (sLoc != null) {
                int syntheticId = -1000 - (sLoc.x * 64 + sLoc.y);
                upsertCat(syntheticId, sLoc, Direction.CENTER, round);
            }
        }
    }

    private static void pruneExpiredCats(int round) {
        int kept = 0;
        for (int i = 0; i < remCount; i++) {
            if (round - remRound[i] <= CAT_MEMORY_ROUNDS) {
                if (kept != i) {
                    remId[kept] = remId[i];
                    remLoc[kept] = remLoc[i];
                    remDir[kept] = remDir[i];
                    remRound[kept] = remRound[i];
                }
                kept++;
            }
        }
        remCount = kept;
    }

    private static void upsertCat(int id, MapLocation loc, Direction dir, int round) {
        int slot = -1;
        for (int i = 0; i < remCount; i++) {
            if (remId[i] == id) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            if (remCount < MAX_REMEMBERED_CATS) {
                slot = remCount++;
            } else {
                // Replace oldest entry
                slot = 0;
                for (int i = 1; i < remCount; i++) {
                    if (remRound[i] < remRound[slot]) {
                        slot = i;
                    }
                }
            }
        }
        remId[slot] = id;
        remLoc[slot] = loc;
        remDir[slot] = dir != null ? dir : Direction.CENTER;
        remRound[slot] = round;
    }

    /**
     * Merges remembered cats (not currently visible) into {@code visibleRobots} so T1 & T4 keep
     * steering clear of them for {@value #CAT_MEMORY_ROUNDS} rounds.
     */
    public static RobotInfo[] mergeRememberedCats(RobotInfo[] visibleRobots, int currentRound) {
        if (remCount == 0) {
            return visibleRobots;
        }
        int baseLen = visibleRobots != null ? visibleRobots.length : 0;
        RobotInfo[] extra = new RobotInfo[remCount];
        int extraCount = collectMissingRememberedCats(visibleRobots, baseLen, currentRound, extra);
        if (extraCount == 0) {
            return visibleRobots;
        }
        return concatRobots(visibleRobots, baseLen, extra, extraCount);
    }

    private static int collectMissingRememberedCats(
            RobotInfo[] visibleRobots, int baseLen, int currentRound, RobotInfo[] extra) {
        int extraCount = 0;
        for (int i = 0; i < remCount; i++) {
            if (currentRound - remRound[i] > CAT_MEMORY_ROUNDS) {
                continue;
            }
            if (!isCatVisible(visibleRobots, baseLen, remId[i], remLoc[i])) {
                extra[extraCount++] = rememberedCatInfo(i);
            }
        }
        return extraCount;
    }

    private static boolean isCatVisible(
            RobotInfo[] visibleRobots, int baseLen, int id, MapLocation loc) {
        for (int j = 0; j < baseLen; j++) {
            RobotInfo r = visibleRobots[j];
            if (r != null
                    && r.getType() == UnitType.CAT
                    && (r.getID() == id || r.getLocation().distanceSquaredTo(loc) <= 4)) {
                return true;
            }
        }
        return false;
    }

    private static RobotInfo rememberedCatInfo(int i) {
        return new RobotInfo(
                remId[i], Team.NEUTRAL, UnitType.CAT, 4000, remLoc[i], remDir[i], 0, 0, null);
    }

    private static RobotInfo[] concatRobots(
            RobotInfo[] base, int baseLen, RobotInfo[] extra, int extraCount) {
        RobotInfo[] merged = new RobotInfo[baseLen + extraCount];
        for (int i = 0; i < baseLen; i++) {
            merged[i] = base[i];
        }
        for (int i = 0; i < extraCount; i++) {
            merged[baseLen + i] = extra[i];
        }
        return merged;
    }

    /**
     * T9 cat-trap resource gate: normally requires bank &gt;= 150, with rare override down to
     * bank &gt;= 30 when a cat is directly threatening/chasing the king.
     */
    public static boolean canAffordCatTrap(
            RobotController rc, MapLocation kingLoc, RobotInfo cat) {
        if (rc == null || cat == null) {
            return false;
        }
        int cheese = rc.getGlobalCheese();
        if (cheese < RatKing.CAT_TRAP_COST) {
            return false;
        }
        if (cheese >= CAT_TRAP_NORMAL_MIN_BANK) {
            return true;
        }
        boolean directThreat =
                ThreatLib.isCatThreateningKing(kingLoc, cat)
                        || RobotPlayer.bodyDistSq(kingLoc, cat.getLocation()) <= MINE_CAT_CAMP_RADIUS_SQ;
        return directThreat && cheese >= CAT_TRAP_EMERGENCY_MIN_BANK;
    }

    /**
     * Squeaks the nearest visible cat's location (at most every 3 rounds) so nearby baby rats add
     * it to {@link CatAvoid}.
     */
    public static boolean squeakNearestCat(RobotController rc, RobotInfo[] nearbyRobots)
            throws GameActionException {
        if (rc == null || nearbyRobots == null) {
            return false;
        }
        int round = rc.getRoundNum();
        if (round - lastCatSqueakRound < 3) {
            return false;
        }
        RobotInfo nearestCat = findNearestVisibleCat(rc.getLocation(), nearbyRobots);
        if (nearestCat != null && SqueakLib.squeakCatLocation(rc, nearestCat.getLocation())) {
            lastCatSqueakRound = round;
            return true;
        }
        return false;
    }

    private static RobotInfo findNearestVisibleCat(MapLocation kingLoc, RobotInfo[] nearbyRobots) {
        RobotInfo nearestCat = null;
        int bestDistSq = Integer.MAX_VALUE;
        for (int i = 0; i < nearbyRobots.length; i++) {
            RobotInfo r = nearbyRobots[i];
            if (r == null || r.getType() != UnitType.CAT || r.getID() < 0) {
                continue;
            }
            int d2 = kingLoc.distanceSquaredTo(r.getLocation());
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                nearestCat = r;
            }
        }
        return nearestCat;
    }

    /** True if any cat's 2x2 body is within 4 tiles (distSq &lt;= 16) of {@code mine}. */
    public static boolean isMineCampedByCat(MapLocation mine, RobotInfo[] catsAndRobots) {
        if (mine == null || catsAndRobots == null) {
            return false;
        }
        for (int i = 0; i < catsAndRobots.length; i++) {
            RobotInfo r = catsAndRobots[i];
            if (r != null
                    && r.getType() == UnitType.CAT
                    && RobotPlayer.bodyDistSq(mine, r.getLocation()) <= MINE_CAT_CAMP_RADIUS_SQ) {
                return true;
            }
        }
        return false;
    }

    /** Marks {@code mine} unsafe for {@value #UNSAFE_MINE_ROUNDS} rounds. */
    public static void markMineUnsafe(MapLocation mine, int currentRound) {
        if (mine == null) {
            return;
        }
        int expiry = currentRound + UNSAFE_MINE_ROUNDS;
        for (int i = 0; i < unsafeCount; i++) {
            if (unsafeMine[i].equals(mine)) {
                unsafeUntil[i] = expiry;
                return;
            }
        }
        if (unsafeCount < MAX_UNSAFE_MINES) {
            unsafeMine[unsafeCount] = mine;
            unsafeUntil[unsafeCount] = expiry;
            unsafeCount++;
        } else {
            int oldest = 0;
            for (int i = 1; i < unsafeCount; i++) {
                if (unsafeUntil[i] < unsafeUntil[oldest]) {
                    oldest = i;
                }
            }
            unsafeMine[oldest] = mine;
            unsafeUntil[oldest] = expiry;
        }
    }

    /** True if {@code mine} is currently blacklisted as cat-camped on {@code currentRound}. */
    public static boolean isMineUnsafe(MapLocation mine, int currentRound) {
        if (mine == null) {
            return false;
        }
        for (int i = 0; i < unsafeCount; i++) {
            if (unsafeMine[i].equals(mine) && currentRound < unsafeUntil[i]) {
                return true;
            }
        }
        return false;
    }

    /**
     * True if the target mine is cat-camped and can safely be skipped, or if the king is close to
     * the mine and directly attacked on its approach. The approach rule prevents a cat farther down
     * a narrow lane from pinning the king just outside a mine.
     */
    public static boolean shouldAbandonMine(
            RobotController rc,
            MapLocation targetMine,
            RobotInfo[] catsAndRobots,
            int knownMineCount) {
        if (rc == null || targetMine == null) {
            return false;
        }
        MapLocation kingLoc = rc.getLocation();
        boolean threatenedOnApproach =
                kingLoc.distanceSquaredTo(targetMine) <= THREATENED_MINE_APPROACH_RADIUS_SQ
                        && hasDirectKingCatThreat(kingLoc, catsAndRobots);
        if (threatenedOnApproach) {
            return true;
        }
        return isMineCampedByCat(targetMine, catsAndRobots)
                && (knownMineCount >= 2 || rc.getGlobalCheese() >= UNSAFE_MINE_SKIP_MIN_BANK);
    }

    private static boolean hasDirectKingCatThreat(
            MapLocation kingLoc, RobotInfo[] catsAndRobots) {
        if (catsAndRobots == null) {
            return false;
        }
        for (int i = 0; i < catsAndRobots.length; i++) {
            RobotInfo r = catsAndRobots[i];
            if (r != null
                    && r.getType() == UnitType.CAT
                    && RobotPlayer.bodyDistSq(kingLoc, r.getLocation()) <= 25
                    && ThreatLib.isCatThreateningKing(kingLoc, r)) {
                return true;
            }
        }
        return false;
    }
}
