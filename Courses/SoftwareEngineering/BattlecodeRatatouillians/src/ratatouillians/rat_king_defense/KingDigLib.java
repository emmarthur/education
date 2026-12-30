package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import ratatouillians.rat_king_defense.ThreatLib.ThreatSummary;

import ratatouillians.king.RatKing;
import ratatouillians.team.BotLog;

/**
 * KingDigLib (T12) - digs one dirt tile when the king is boxed in during a retreat, or when a
 * spawn has been wanted for three rounds and the build ring is dirt.
 *
 * <p>The normal dig needs a bank of 150. The rare override digs at 15 cheese when the king has
 * no open move against a swarm or a cat, or when every spawn tile is dirt and no baby rat is
 * alive to collect. This is separate from the peaceful reserve dig in {@link KingShieldLib}.
 */
public final class KingDigLib {

    public static final int DIG_MIN_BANK = 150;
    public static final int OVERRIDE_MIN_BANK = 15;
    public static final int BLOCKED_SPAWN_ROUNDS = 3;

    private static int blockedStreak = 0;

    private static final Direction[] DIRS = {
            Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST
    };

    private KingDigLib() {}

    public static void reset() {
        blockedStreak = 0;
    }

    public static int blockedStreak() {
        return blockedStreak;
    }

    /** A danger spawn found cheese but no buildable tile. */
    public static void noteBlocked() {
        blockedStreak++;
    }

    public static void clearBlocked() {
        blockedStreak = 0;
    }

    public static boolean readyToUnstick() {
        return blockedStreak >= BLOCKED_SPAWN_ROUNDS;
    }

    /**
     * Dig the dirt tile in the build ring after {@value #BLOCKED_SPAWN_ROUNDS} blocked attempts.
     * Pass null map infos to sense them.
     */
    public static boolean trySpawnDig(
            RobotController rc, RatKing ratKing, RobotInfo[] nearby, MapInfo[] mapInfos)
            throws GameActionException {
        if (!canStartSpawnDig(rc, ratKing)) {
            return false;
        }
        MapInfo[] tiles = mapInfos != null ? mapInfos : rc.senseNearbyMapInfos();
        MapLocation dirt = closestSpawnDirt(rc, tiles);
        if (dirt == null || !ratKing.canRemoveDirt(rc, dirt)) {
            return false;
        }
        int bank = rc.getGlobalCheese();
        boolean override = KingSpawnLib.countAllies(rc, nearby) == 0 && bank >= OVERRIDE_MIN_BANK;
        if (bank < DIG_MIN_BANK && !override) {
            return false;
        }
        ratKing.digDirt(rc, dirt);
        blockedStreak = 0;
        BotLog.log(
                "Round " + rc.getRoundNum() + " | King T12 spawn dig at " + dirt + " | bank=" + bank);
        return true;
    }

    private static boolean canStartSpawnDig(RobotController rc, RatKing ratKing) {
        return rc != null && ratKing != null && readyToUnstick() && rc.isActionReady();
    }

    /**
     * During a retreat, dig one dirt tile when every step off the king is wall or dirt.
     */
    public static boolean tryEscapeDig(
            RobotController rc,
            RatKing ratKing,
            ThreatSummary summary,
            RobotInfo[] nearby,
            MapInfo[] mapInfos)
            throws GameActionException {
        return tryEscapeDig(rc, ratKing, summary, nearby, mapInfos, false);
    }

    /**
     * During a retreat, dig one dirt tile when every step off the king is wall or dirt, or
     * when {@code noSafeRetreat} is true because every safe retreat direction is blocked by dirt.
     */
    public static boolean tryEscapeDig(
            RobotController rc,
            RatKing ratKing,
            ThreatSummary summary,
            RobotInfo[] nearby,
            MapInfo[] mapInfos,
            boolean noSafeRetreat)
            throws GameActionException {
        if (!canStartEscapeDig(rc, ratKing, summary)) {
            return false;
        }
        MapInfo[] tiles = mapInfos != null ? mapInfos : rc.senseNearbyMapInfos();
        if (!noSafeRetreat && !boxedByDirt(rc, tiles)) {
            return false;
        }
        MapLocation dirt = bestEscapeDirt(rc, nearby, tiles);
        if (!canAffordAndDig(rc, ratKing, summary, dirt)) {
            return false;
        }
        ratKing.digDirt(rc, dirt);
        BotLog.log(
                "Round " + rc.getRoundNum()
                        + " | King T12 escape dig at " + dirt
                        + " | bank=" + rc.getGlobalCheese());
        return true;
    }

    private static boolean canStartEscapeDig(
            RobotController rc, RatKing ratKing, ThreatSummary summary) {
        return rc != null
                && ratKing != null
                && KingEvasionLib.isRetreatTrigger(summary)
                && rc.isActionReady();
    }

    private static boolean canAffordAndDig(
            RobotController rc, RatKing ratKing, ThreatSummary summary, MapLocation dirt) {
        if (dirt == null || !ratKing.canRemoveDirt(rc, dirt)) {
            return false;
        }
        int bank = rc.getGlobalCheese();
        boolean corner = (summary.hasSwarm || summary.hasCatDanger) && bank >= OVERRIDE_MIN_BANK;
        return bank >= DIG_MIN_BANK || corner;
    }

    /** Every one-tile step off the king is wall or dirt. An unseen step counts as open. */
    public static boolean boxedByDirt(RobotController rc, MapInfo[] mapInfos) {
        if (rc == null || mapInfos == null) {
            return false;
        }
        MapLocation king = rc.getLocation();
        for (int d = 0; d < DIRS.length; d++) {
            MapInfo info = findInfo(mapInfos, king.add(DIRS[d]));
            if (info == null || (!info.isWall() && !info.isDirt())) {
                return false;
            }
        }
        return true;
    }

    private static MapInfo findInfo(MapInfo[] mapInfos, MapLocation step) {
        for (int i = 0; i < mapInfos.length; i++) {
            if (mapInfos[i] != null && step.equals(mapInfos[i].getMapLocation())) {
                return mapInfos[i];
            }
        }
        return null;
    }

    /** Dirt on a two-tile spawn step (or adjacent inside build reach) that the king can dig. */
    public static MapLocation closestSpawnDirt(RobotController rc, MapInfo[] mapInfos) throws GameActionException {
        if (rc == null || mapInfos == null) {
            return null;
        }
        MapLocation king = rc.getLocation();
        MapLocation bestRing = null;
        int bestRingDist = Integer.MAX_VALUE;
        MapLocation bestAny = null;
        int bestAnyDist = Integer.MAX_VALUE;
        for (int i = 0; i < mapInfos.length; i++) {
            MapLocation loc = diggableBuildTile(rc, king, mapInfos[i]);
            if (loc == null) {
                continue;
            }
            int d2 = king.distanceSquaredTo(loc);
            if (isOnSpawnRing(king, loc) && d2 < bestRingDist) {
                bestRingDist = d2;
                bestRing = loc;
            }
            if (d2 < bestAnyDist) {
                bestAnyDist = d2;
                bestAny = loc;
            }
        }
        return bestRing != null ? bestRing : bestAny;
    }

    private static MapLocation diggableBuildTile(
            RobotController rc, MapLocation king, MapInfo info) throws GameActionException {
        if (info == null || !info.isDirt()) {
            return null;
        }
        MapLocation loc = info.getMapLocation();
        int d2 = king.distanceSquaredTo(loc);
        return d2 > 0 && d2 <= 8 && rc.canRemoveDirt(loc) ? loc : null;
    }

    private static boolean isOnSpawnRing(MapLocation king, MapLocation loc) {
        for (int d = 0; d < DIRS.length; d++) {
            if (king.add(DIRS[d]).add(DIRS[d]).equals(loc)) {
                return true;
            }
        }
        return false;
    }

    /** Dirt the king can dig, preferring the tile farthest from the nearest enemy. */
    public static MapLocation bestEscapeDirt(RobotController rc, RobotInfo[] nearby, MapInfo[] mapInfos)
            throws GameActionException {
        if (rc == null || mapInfos == null) {
            return null;
        }
        MapLocation king = rc.getLocation();
        MapLocation enemy = nearestEnemy(rc, nearby);
        MapLocation best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < mapInfos.length; i++) {
            MapLocation loc = diggableBuildTile(rc, king, mapInfos[i]);
            if (loc == null) {
                continue;
            }
            int score = enemy == null ? -king.distanceSquaredTo(loc) : loc.distanceSquaredTo(enemy);
            if (score > bestScore) {
                bestScore = score;
                best = loc;
            }
        }
        return best;
    }

    private static MapLocation nearestEnemy(RobotController rc, RobotInfo[] nearby) {
        if (nearby == null) {
            return null;
        }
        MapLocation king = rc.getLocation();
        MapLocation best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < nearby.length; i++) {
            RobotInfo r = nearby[i];
            if (r == null) {
                continue;
            }
            boolean enemyRat = r.getTeam() == rc.getTeam().opponent() && r.getType() == UnitType.BABY_RAT;
            if (!enemyRat && r.getType() != UnitType.CAT) {
                continue;
            }
            int d2 = king.distanceSquaredTo(r.getLocation());
            if (d2 < bestDist) {
                bestDist = d2;
                best = r.getLocation();
            }
        }
        return best;
    }
}
