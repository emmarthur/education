package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.TrapType;
import battlecode.common.UnitType;
import ratatouillians.rat_king_defense.ThreatLib.ThreatSummary;

import ratatouillians.RobotPlayer;
import ratatouillians.king.RatKing;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.BotLog;

/**
 * KingShieldLib (T5) - throw-lane dirt shields, reactive rat traps, and safe spawn direction:
 *
 * <ul>
 *   <li>Under {@code THROW_DANGER}, places 1 dirt tile on an open throw line between a carrier
 *       and the king's 3x3 body (0 cheese, requires {@code rc.getDirt() >= 1}).
 *   <li>Under {@code THROW_DANGER} or {@code RAT_SWARM}, places a rat trap (20 cheese) between
 *       the king and nearby attackers when bank &gt;= 150 (or down to &gt;= 40 under rare
 *       last-stand emergency conditions).
 *   <li>When outnumbered, never spawns a baby rat straight into 2+ healthy enemy rats where it
 *       would immediately be grabbed and thrown at the king; picks the safest shielded side.
 * </ul>
 */
public final class KingShieldLib {

    /** Normal global cheese threshold required before spending 20 cheese on a rat trap. */
    public static final int RAT_TRAP_NORMAL_MIN_BANK = 150;

    /** Rare emergency cheese threshold when dirt==0, HP<200, 2+ close enemies, and 0 defenders. */
    public static final int RAT_TRAP_EMERGENCY_MIN_BANK = 40;

    /** King HP threshold for the rare last-stand rat trap override. */
    public static final int RAT_TRAP_EMERGENCY_HP = 200;

    /** Minimum rounds between T5 rat trap placements (avoids redundant trap spam). */
    public static final int RAT_TRAP_INTERVAL = 5;

    /** Squared distance from a candidate spawn tile within which healthy enemies can step+grab. */
    public static final int SPAWN_AMMO_DANGER_DIST_SQ = 8;

    /** Minimum global cheese required before digging 1 reserve dirt tile when SAFE. */
    public static final int RESERVE_DIRT_MIN_BANK = 250;

    /** Rounds before a scheduled spawn during which non-emergency rat traps protect spawn cheese. */
    public static final int UPCOMING_SPAWN_GUARD_ROUNDS = 2;

    /** Max distance squared from king center where the king can place dirt or traps. */
    private static final int KING_BUILD_RADIUS_SQ = GameConstants.RAT_KING_BUILD_DISTANCE_SQUARED;

    private static int lastRatTrapRound = -RAT_TRAP_INTERVAL;

    private KingShieldLib() {}

    /** Reset tracked rat-trap interval state (used between matches/unit tests). */
    public static void reset() {
        lastRatTrapRound = -RAT_TRAP_INTERVAL;
    }

    /** Round when T5 last placed a rat trap. */
    public static int getLastRatTrapRound() {
        return lastRatTrapRound;
    }

    /**
     * Finds the best dirt placement tile along an unblocked throw line from an enemy carrier
     * within 8 tiles of the king, or {@code null} if no unblocked throw line can be shielded.
     */
    private static final class ScoredTile {
        MapLocation tile;
        int score = Integer.MIN_VALUE;

        void consider(MapLocation cand, int candScore) {
            if (candScore > score) {
                score = candScore;
                tile = cand;
            }
        }
    }

    public static MapLocation selectThrowShieldTile(
            RobotController rc,
            ThreatSummary summary,
            RobotInfo[] nearbyRobots,
            MapInfo[] mapInfos) {
        if (!canSelectThrowShield(rc, summary, nearbyRobots) || !KingTurnBudget.canHeavy()) {
            return null;
        }
        MapLocation kingLoc = rc.getLocation();
        Team enemyTeam = rc.getTeam().opponent();
        ScoredTile best = new ScoredTile();
        for (RobotInfo r : nearbyRobots) {
            if (!KingTurnBudget.canHeavy()) {
                break;
            }
            if (!isShieldTargetCarrier(kingLoc, enemyTeam, r, mapInfos)) {
                continue;
            }
            MapLocation carrierLoc = r.getLocation();
            int carrierDistSq = kingLoc.distanceSquaredTo(carrierLoc);
            scanThrowRayShields(rc, kingLoc, carrierLoc, carrierDistSq, best);
            scanRingShields(rc, kingLoc, carrierLoc, carrierDistSq, best);
        }
        return best.tile;
    }

    private static boolean canSelectThrowShield(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearbyRobots) {
        return rc != null
                && summary != null
                && summary.hasThrowDanger
                && rc.getDirt() > 0
                && rc.isActionReady()
                && nearbyRobots != null;
    }

    private static boolean isShieldTargetCarrier(
            MapLocation kingLoc, Team enemyTeam, RobotInfo r, MapInfo[] mapInfos) {
        if (r == null || r.getTeam() != enemyTeam || r.getCarryingRobot() == null) {
            return false;
        }
        MapLocation carrierLoc = r.getLocation();
        return kingLoc.distanceSquaredTo(carrierLoc) <= ThreatLib.THROW_DANGER_DIST_SQ
                && KingEvasionLib.isOnThrowLine(carrierLoc, kingLoc, mapInfos);
    }

    private static void scanThrowRayShields(
            RobotController rc,
            MapLocation kingLoc,
            MapLocation carrierLoc,
            int carrierDistSq,
            ScoredTile best) {
        int dx = kingLoc.x - carrierLoc.x;
        int dy = kingLoc.y - carrierLoc.y;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        for (int s = 1; s < steps; s++) {
            MapLocation cand = new MapLocation(
                    carrierLoc.x + (dx * s) / steps,
                    carrierLoc.y + (dy * s) / steps);
            if (canShieldAt(rc, kingLoc, cand)) {
                best.consider(cand, (100 - carrierDistSq) + (steps - s) * 10);
            }
        }
    }

    private static void scanRingShields(
            RobotController rc,
            MapLocation kingLoc,
            MapLocation carrierLoc,
            int carrierDistSq,
            ScoredTile best) {
        for (Direction d : RobotPlayer.directions) {
            MapLocation cand = kingLoc.add(d).add(d);
            if (!canShieldAt(rc, kingLoc, cand)) {
                continue;
            }
            int dCarrier = cand.distanceSquaredTo(carrierLoc);
            if (dCarrier < carrierDistSq) {
                best.consider(cand, (60 - carrierDistSq) + (40 - dCarrier));
            }
        }
    }

    private static boolean canShieldAt(RobotController rc, MapLocation kingLoc, MapLocation cand) {
        return kingLoc.distanceSquaredTo(cand) <= KING_BUILD_RADIUS_SQ && rc.canPlaceDirt(cand);
    }

    /**
     * T5 Part 1: Places 1 dirt tile in an unblocked throw lane under {@code THROW_DANGER}. Costs 0
     * cheese and 1 team dirt.
     */
    public static boolean tryPlaceThrowShieldDirt(
            RobotController rc,
            RatKing ratKing,
            ThreatSummary summary,
            RobotInfo[] nearbyRobots,
            MapInfo[] mapInfos)
            throws GameActionException {
        if (rc == null || ratKing == null) {
            return false;
        }
        MapLocation tile = selectThrowShieldTile(rc, summary, nearbyRobots, mapInfos);
        if (tile == null) {
            return false;
        }
        ratKing.placeDirt(rc, tile);
        return true;
    }

    /**
     * Resource gate for T5 rat traps: normally requires bank &gt;= 150 (with 20-cheese trap cost),
     * or rare last-stand override down to bank &gt;= 40 when dirt==0, king HP &lt; 200, 2+ close
     * enemies, and 0 nearby allied defenders.
     */
    public static boolean canAffordRatTrap(
            int kingHp,
            int globalCheese,
            int dirt,
            ThreatSummary summary,
            int nearbyAllyCount) {
        if (globalCheese < TrapType.RAT_TRAP.buildCost) {
            return false;
        }
        if (globalCheese >= RAT_TRAP_NORMAL_MIN_BANK) {
            return true;
        }
        return dirt == 0
                && kingHp < RAT_TRAP_EMERGENCY_HP
                && summary != null
                && summary.nearEnemyRatCount >= 2
                && nearbyAllyCount == 0
                && globalCheese >= RAT_TRAP_EMERGENCY_MIN_BANK;
    }

    /**
     * Selects a tile within king build reach ({@code distSq <= 8}) for a rat trap between the king
     * and nearby attackers, or {@code null} if conditions/cooldown/resources are not met.
     */
    private static final class TrapScan {
        int nearbyAllies;
        RobotInfo closestAttacker;
        int closestDistSq = Integer.MAX_VALUE;
    }

    public static MapLocation selectRatTrapTile(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearbyRobots) {
        if (!canAttemptRatTrap(rc, summary, nearbyRobots)) {
            return null;
        }
        MapLocation kingLoc = rc.getLocation();
        TrapScan scan = scanTrapContext(kingLoc, rc.getTeam(), nearbyRobots);
        if (!trapResourceGateOk(rc, summary, scan)) {
            return null;
        }
        return bestRatTrapTile(rc, kingLoc, scan.closestAttacker.getLocation(), scan.closestDistSq);
    }

    private static boolean canAttemptRatTrap(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearbyRobots) {
        if (rc == null || summary == null || nearbyRobots == null) {
            return false;
        }
        if ((!summary.hasThrowDanger && !summary.hasSwarm) || !summary.hasCloseRats) {
            return false;
        }
        return rc.isActionReady()
                && rc.getRoundNum() - lastRatTrapRound >= RAT_TRAP_INTERVAL
                && rc.getNumberRatTraps() < TrapType.RAT_TRAP.maxCount;
    }

    private static TrapScan scanTrapContext(
            MapLocation kingLoc, Team myTeam, RobotInfo[] nearbyRobots) {
        Team enemyTeam = myTeam.opponent();
        TrapScan scan = new TrapScan();
        for (RobotInfo r : nearbyRobots) {
            if (r == null) {
                continue;
            }
            recordTrapNeighbor(kingLoc, myTeam, enemyTeam, r, scan);
        }
        return scan;
    }

    private static void recordTrapNeighbor(
            MapLocation kingLoc, Team myTeam, Team enemyTeam, RobotInfo r, TrapScan scan) {
        int d2 = kingLoc.distanceSquaredTo(r.getLocation());
        if (r.getTeam() == myTeam && r.getType() == UnitType.BABY_RAT && d2 <= 25) {
            scan.nearbyAllies++;
        } else if (r.getTeam() == enemyTeam
                && d2 <= ThreatLib.NEAR_RAT_DIST_SQ
                && d2 < scan.closestDistSq) {
            scan.closestDistSq = d2;
            scan.closestAttacker = r;
        }
    }

    private static boolean trapResourceGateOk(
            RobotController rc, ThreatSummary summary, TrapScan scan) {
        if (scan.closestAttacker == null
                || !canAffordRatTrap(
                        rc.getHealth(), rc.getGlobalCheese(), rc.getDirt(), summary, scan.nearbyAllies)) {
            return false;
        }
        boolean emergencyOverride =
                rc.getDirt() == 0
                        && rc.getHealth() < RAT_TRAP_EMERGENCY_HP
                        && summary.nearEnemyRatCount >= 2
                        && scan.nearbyAllies == 0;
        return emergencyOverride
                || !shouldHoldCheeseForUpcomingSpawn(
                        rc.getRoundNum(), rc.getCurrentRatCost(), rc.getGlobalCheese());
    }

    private static MapLocation bestRatTrapTile(
            RobotController rc, MapLocation kingLoc, MapLocation attackerLoc, int closestDistSq) {
        ScoredTile best = new ScoredTile();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                int d2King = dx * dx + dy * dy;
                if (d2King <= 2 || d2King > KING_BUILD_RADIUS_SQ) {
                    continue;
                }
                MapLocation cand = kingLoc.translate(dx, dy);
                if (rc.canPlaceRatTrap(cand)) {
                    int d2Attacker = cand.distanceSquaredTo(attackerLoc);
                    int score = -d2Attacker * 10 + (d2Attacker < closestDistSq ? 30 : 0);
                    best.consider(cand, score);
                }
            }
        }
        return best.tile;
    }

    /**
     * T5 Part 2: Places a rat trap between the king and close attackers.
     */
    public static boolean tryPlaceRatTrap(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearbyRobots)
            throws GameActionException {
        MapLocation tile = selectRatTrapTile(rc, summary, nearbyRobots);
        // A rat trap earns nothing: only out of cheese the kings will not need to eat.
        if (tile == null || !UpkeepBudget.canSpend(rc, TrapType.RAT_TRAP.buildCost)) {
            return false;
        }
        rc.placeRatTrap(tile);
        BotLog.spend(rc, "KING_RAT_TRAP", TrapType.RAT_TRAP.buildCost, tile);
        lastRatTrapRound = rc.getRoundNum();
        BotLog.log(
                "Round " + rc.getRoundNum()
                        + " | King T5 rat trap at " + tile
                        + " | cheese=" + rc.getGlobalCheese()
                        + " | traps=" + rc.getNumberRatTraps());
        return true;
    }

    /**
     * Combined T5 defensive action: under {@code THROW_DANGER} tries 0-cheese dirt shield first;
     * otherwise (or if no dirt/unblocked lane) tries a rat trap against nearby attackers.
     */
    public static boolean defendWithDirtOrRatTrap(
            RobotController rc,
            RatKing ratKing,
            ThreatSummary summary,
            RobotInfo[] nearbyRobots,
            MapInfo[] mapInfos)
            throws GameActionException {
        if (!KingTurnBudget.canHeavy()) {
            return false;
        }
        if (tryPlaceThrowShieldDirt(rc, ratKing, summary, nearbyRobots, mapInfos)) {
            return true;
        }
        return tryPlaceRatTrap(rc, summary, nearbyRobots);
    }

    /**
     * T5 Part 3: Picks the safest valid spawn location around the king. When outnumbered
     * ({@code hasSwarm || hasThrowDanger || nearEnemyRatCount >= 2}), refuses any tile within
     * {@value #SPAWN_AMMO_DANGER_DIST_SQ} squared distance of 2+ healthy enemy rats (so fresh
     * babies are not immediately grabbed and thrown into the king). Returns {@code null} if no
     * safe buildable spawn tile exists.
     */
    public static MapLocation selectSafeSpawnLocation(
            RobotController rc,
            RobotInfo[] nearbyRobots,
            ThreatSummary summary,
            MapLocation safeTarget) {
        if (rc == null) {
            return null;
        }
        MapLocation kingLoc = rc.getLocation();
        Team enemyTeam = rc.getTeam().opponent();
        boolean outnumbered = isOutnumbered(summary);
        ScoredTile best = new ScoredTile();
        for (Direction dir : RobotPlayer.directions) {
            MapLocation cand = kingLoc.add(dir).add(dir);
            if (!rc.canBuildRat(cand)) {
                continue;
            }
            int score = scoreSpawnCandidate(cand, enemyTeam, nearbyRobots, outnumbered, safeTarget);
            if (score != Integer.MIN_VALUE) {
                best.consider(cand, score);
            }
        }
        return best.tile;
    }

    private static boolean isOutnumbered(ThreatSummary summary) {
        return summary != null
                && (summary.hasSwarm || summary.hasThrowDanger || summary.nearEnemyRatCount >= 2);
    }

    private static int scoreSpawnCandidate(
            MapLocation cand,
            Team enemyTeam,
            RobotInfo[] nearbyRobots,
            boolean outnumbered,
            MapLocation safeTarget) {
        int healthyClose = 0;
        int minEnemyDistSq = 64;
        int sumEnemyDistSq = 0;
        if (nearbyRobots != null) {
            for (RobotInfo r : nearbyRobots) {
                if (r == null || r.getTeam() != enemyTeam) {
                    continue;
                }
                int d2 = cand.distanceSquaredTo(r.getLocation());
                minEnemyDistSq = Math.min(minEnemyDistSq, d2);
                sumEnemyDistSq += Math.min(d2, 36);
                healthyClose += isHealthyAmmoThreat(r, d2) ? 1 : 0;
            }
        }
        return finishSpawnScore(
                cand, minEnemyDistSq, sumEnemyDistSq, healthyClose, outnumbered, safeTarget);
    }

    private static int finishSpawnScore(
            MapLocation cand,
            int minEnemyDistSq,
            int sumEnemyDistSq,
            int healthyClose,
            boolean outnumbered,
            MapLocation safeTarget) {
        if (outnumbered && healthyClose >= 2) {
            return Integer.MIN_VALUE;
        }
        int score = minEnemyDistSq * 20 + sumEnemyDistSq - healthyClose * 150;
        return !outnumbered && safeTarget != null ? score - cand.distanceSquaredTo(safeTarget) : score;
    }

    private static boolean isHealthyAmmoThreat(RobotInfo r, int d2) {
        return d2 <= SPAWN_AMMO_DANGER_DIST_SQ && r.getHealth() > GameConstants.RAT_BITE_DAMAGE;
    }

    /**
     * T5 improvement: when a scheduled collector spawn is within {@value #UPCOMING_SPAWN_GUARD_ROUNDS}
     * rounds, hold off spending 20 cheese on a non-emergency rat trap unless bank covers spawn +
     * reserve + trap cost.
     */
    /** Cadence used by T5 trap cheese hold and reserve-dirt digging even when spawns run every round. */
    public static final int SPAWN_GUARD_INTERVAL_ROUNDS =
            Math.max(10, RobotPlayer.SPAWN_INTERVAL_ROUNDS);

    public static boolean shouldHoldCheeseForUpcomingSpawn(
            int round, int spawnCost, int globalCheese) {
        int mod = (round - 1) % SPAWN_GUARD_INTERVAL_ROUNDS;
        int roundsUntilSpawn = mod == 0 ? 0 : (SPAWN_GUARD_INTERVAL_ROUNDS - mod);
        if (roundsUntilSpawn > UPCOMING_SPAWN_GUARD_ROUNDS) {
            return false;
        }
        return globalCheese
                < spawnCost + RatKing.MIN_CHEESE_RESERVE + TrapType.RAT_TRAP.buildCost;
    }

    /**
     * T5 improvement: when SAFE with 0 dirt and healthy cheese bank, dig 1 nearby dirt tile
     * (5 cheese, +1 team dirt) on non-spawn rounds so T5 dirt throw shields are ready on open maps.
     */
    public static boolean tryDigReserveDirt(
            RobotController rc,
            RatKing ratKing,
            ThreatSummary summary,
            MapInfo[] mapInfos)
            throws GameActionException {
        // Spare dirt is a comfort, so the dig must leave the kings 500 rounds of food.
        if (!canDigReserveDirt(rc, ratKing, summary, mapInfos)
                || !UpkeepBudget.canSpendOnEssentials(rc, GameConstants.DIG_DIRT_CHEESE_COST)) {
            return false;
        }
        MapLocation best = closestReserveDirt(rc, ratKing, mapInfos);
        if (best == null) {
            return false;
        }
        ratKing.digDirt(rc, best);
        BotLog.log(
                "Round " + rc.getRoundNum()
                        + " | King T5 reserve dirt dug at " + best
                        + " | cheese=" + rc.getGlobalCheese());
        return true;
    }

    private static boolean canDigReserveDirt(
            RobotController rc, RatKing ratKing, ThreatSummary summary, MapInfo[] mapInfos) {
        if (rc == null || ratKing == null || summary == null || mapInfos == null) {
            return false;
        }
        return summary.level == ThreatLib.ThreatLevel.SAFE
                && rc.getDirt() <= 0
                && rc.isActionReady()
                && (rc.getRoundNum() - 1) % SPAWN_GUARD_INTERVAL_ROUNDS != 0
                && rc.getGlobalCheese() >= RESERVE_DIRT_MIN_BANK;
    }

    private static MapLocation closestReserveDirt(
            RobotController rc, RatKing ratKing, MapInfo[] mapInfos) {
        MapLocation kingLoc = rc.getLocation();
        MapLocation best = null;
        int bestDistSq = Integer.MAX_VALUE;
        for (int i = 0; i < mapInfos.length; i++) {
            MapInfo info = mapInfos[i];
            if (info == null || !info.isDirt()) {
                continue;
            }
            MapLocation loc = info.getMapLocation();
            int d2 = kingLoc.distanceSquaredTo(loc);
            if (d2 <= KING_BUILD_RADIUS_SQ && d2 < bestDistSq && ratKing.canRemoveDirt(rc, loc)) {
                bestDistSq = d2;
                best = loc;
            }
        }
        return best;
    }
}
