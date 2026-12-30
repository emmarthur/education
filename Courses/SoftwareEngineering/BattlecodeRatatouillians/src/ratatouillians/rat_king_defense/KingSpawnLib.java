package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import ratatouillians.rat_king_defense.ThreatLib.ThreatLevel;
import ratatouillians.rat_king_defense.ThreatLib.ThreatSummary;

import ratatouillians.agg_attack.ArmySpawn;
import ratatouillians.king.RatKing;
import ratatouillians.starvation_fix.SpawnCap;
import ratatouillians.team.BotLog;
import ratatouillians.team.SharedArrayLib;

/**
 * KingSpawnLib (T11) - points a new baby rat at the cat or the lone enemy, and spawns off the
 * normal schedule when the king is outnumbered and the bank can pay for it.
 *
 * <p>Peaceful scheduled spawns use T18's economy gate. These rules apply only while the king is
 * not SAFE. A normal danger spawn preserves T18's survival reserve and refuses a rat that
 * costs more than 50. A last-stand override may spend to 200 when a cat is exposed, the wounded
 * king has no defenders and rats cost 10, or the match is late.
 *
 * <p>Before any of that, a danger spawn must fit the kings' food budget
 * ({@code starvation_fix.SpawnCap.withinBudget}): defending a king that has not been hurt never
 * spends the cheese it has to eat.
 *
 * <p>A king that sees enemy rats and has too few defenders buys one even before it is hurt, as
 * long as the bank keeps the essential food ({@code agg_attack.ArmySpawn.distressAllows}).
 *
 * <p>The one exception to the food budget is the siege rule ({@link #siegeAllows}). Once the king has lost health
 * and still has enemy rats in sight, it may spend down to a floor that falls with its health
 * ({@link #siegeFloor}): 1,600 cheese at full health, 200 at {@value #LAST_STAND_HP} HP and below.
 * Saved food is worth nothing to a king that is killed.
 */
public final class KingSpawnLib {

    public static final int BLOCK_MIN_BANK = KingEconomyLib.DANGER_SURVIVAL_RESERVE;
    public static final int OVERRIDE_MIN_BANK = 200;
    public static final int MAX_NORMAL_COST = 50;
    /** Rift's late bank supports replacements beyond the ordinary siege price cap. */
    public static final int MAX_RIFT_DANGER_COST = 100;
    public static final int LAST_STAND_HP = 300;
    /** A king below this has been hurt. */
    public static final int FULL_HP = UnitType.RAT_KING.getHealth();
    /** Off-schedule boost stops once allies outnumber enemies by this many. */
    public static final int EMERGENCY_GAP = 4;
    public static final int LATE_ROUND = 1900;

    /** Spawned. */
    public static final int SPAWNED = 1;
    /** Wanted a rat and could pay, but every build tile was blocked. */
    public static final int BLOCKED = 2;
    /** Danger spawn refused because the bank would drop too far. */
    public static final int TOO_POOR = 3;

    private static final Direction[] DIRS = {
            Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST
    };

    /** True when the last danger spawn was only affordable under the siege rule. */
    private static boolean paidBySiege = false;

    private KingSpawnLib() {}

    public static void reset() {
        paidBySiege = false;
    }

    public static int countAllies(RobotController rc, RobotInfo[] nearby) {
        return countTeam(rc, nearby, true);
    }

    public static int countEnemies(RobotController rc, RobotInfo[] nearby) {
        return countTeam(rc, nearby, false);
    }

    /** True when a danger turn should spawn even though it is not a scheduled spawn round. */
    public static boolean wantsOffSchedule(ThreatSummary summary, int allies, int enemies) {
        if (summary == null || summary.level == ThreatLevel.SAFE) {
            return false;
        }
        return allies - enemies < EMERGENCY_GAP;
    }

    /**
     * Spend {@code cost} only when the bank stays at {@value #BLOCK_MIN_BANK}, or at
     * {@value #OVERRIDE_MIN_BANK} for a rare override.
     */
    public static boolean canSpend(int bank, int cost, boolean rareOverride) {
        if (cost < 0) {
            return false;
        }
        int remaining = bank - cost;
        if (remaining < 0) {
            return false;
        }
        if (cost <= MAX_NORMAL_COST && remaining >= BLOCK_MIN_BANK) {
            return true;
        }
        return rareOverride && remaining >= OVERRIDE_MIN_BANK;
    }

    /**
     * Cat with nobody standing in front of it, a 10-cheese rat while already under attack,
     * or round {@value #LATE_ROUND} and later.
     */
    public static boolean rareOverride(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearby, int cost) {
        if (rc == null) {
            return false;
        }
        if (rc.getRoundNum() >= LATE_ROUND) {
            return true;
        }
        if (summary == null || summary.level == ThreatLevel.SAFE) {
            return false;
        }
        if (cost == 10 && rc.getHealth() < LAST_STAND_HP && countAllies(rc, nearby) <= 1) {
            return true;
        }
        return summary.hasCatDanger && hasExposedCat(rc, summary, nearby);
    }

    private static boolean hasExposedCat(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearby) {
        MapLocation cat = threatLocation(rc, summary, nearby);
        return cat != null
                && rc.getLocation().distanceSquaredTo(cat) <= 25
                && blockersToward(rc, nearby, cat) == 0;
    }

    /**
     * One danger spawn. {@code emergency} is true when this turn is off the normal schedule.
     * Returns {@link #SPAWNED}, {@link #BLOCKED}, or {@link #TOO_POOR}.
     */
    public static int tryDangerSpawn(
            RobotController rc,
            RatKing ratKing,
            ThreatSummary summary,
            RobotInfo[] nearby,
            MapLocation cheeseTarget,
            boolean emergency)
            throws GameActionException {
        if (rc == null || ratKing == null || summary == null) {
            return TOO_POOR;
        }
        int cost = rc.getCurrentRatCost();
        int bank = rc.getGlobalCheese();
        if (!canPayForDangerSpawn(rc, summary, nearby, cost, bank)) {
            return TOO_POOR;
        }
        boolean facing = summary.hasCatDanger || summary.level == ThreatLevel.ONE_OR_TWO_RATS;
        MapLocation tile = pickDangerSpawnTile(rc, summary, nearby, cheeseTarget, facing);
        // A pack with no shielded tile must not fall back onto a tile in the enemies' arms.
        if (tile == null || !ratKing.spawnBabyRatForced(rc, tile)) {
            return BLOCKED;
        }
        logDangerSpawn(rc, tile, facing, emergency, bank, cost);
        return SPAWNED;
    }

    /**
     * A danger spawn has to fit the kings' food budget like any other rat (SpawnCap rule 3), and
     * then pass the danger rules: the usual bank floor, a rare override, or a Rift replacement.
     * A spawn those rules refuse is still made when the king is under siege ({@link #siegeAllows}).
     */
    private static boolean canPayForDangerSpawn(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearby, int cost, int bank)
            throws GameActionException {
        paidBySiege = false;
        if (SpawnCap.withinBudget(rc, cost) && passesDangerRules(rc, summary, nearby, cost, bank)) {
            return true;
        }
        // agg_attack: enemy rats in sight and too few defenders buys one before the king is hurt.
        if (ArmySpawn.distressAllows(rc, nearby, cost)) {
            return true;
        }
        paidBySiege = siegeAllows(rc, nearby, cost, bank);
        return paidBySiege;
    }

    private static boolean passesDangerRules(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearby, int cost, int bank) {
        if (canSpend(bank, cost, rareOverride(rc, summary, nearby, cost))) {
            return true;
        }
        return MapTune.isRiftMap(rc.getMapWidth(), rc.getMapHeight())
                && cost <= MAX_RIFT_DANGER_COST
                && bank - cost >= BLOCK_MIN_BANK;
    }

    /**
     * The bank a siege spawn must leave behind, by the king's health: {@value #BLOCK_MIN_BANK} for
     * a king at full health, falling in a straight line to {@value #OVERRIDE_MIN_BANK} at
     * {@value #LAST_STAND_HP} HP and below. One king eats 2 cheese a round, so that is 800 rounds
     * of food down to 100.
     */
    public static int siegeFloor(int hp) {
        if (hp >= FULL_HP) {
            return BLOCK_MIN_BANK;
        }
        if (hp <= LAST_STAND_HP) {
            return OVERRIDE_MIN_BANK;
        }
        return OVERRIDE_MIN_BANK
                + (BLOCK_MIN_BANK - OVERRIDE_MIN_BANK) * (hp - LAST_STAND_HP) / (FULL_HP - LAST_STAND_HP);
    }

    /**
     * Siege rule: a king that has lost health and has enemy rats in sight may buy defenders out
     * of the food it was saving, because a dead king eats nothing. The spawn must
     *
     * <ul>
     *   <li>stay under the living-rat cap ({@code SpawnCap.CAP_COST}),
     *   <li>be needed: allies near the king outnumber the enemies by less than
     *       {@value #EMERGENCY_GAP},
     *   <li>leave {@link #siegeFloor} cheese for every living king.
     * </ul>
     */
    public static boolean siegeAllows(RobotController rc, RobotInfo[] nearby, int cost, int bank)
            throws GameActionException {
        if (rc == null || cost < 0 || cost >= SpawnCap.CAP_COST) {
            return false;
        }
        int hp = rc.getHealth();
        if (hp >= FULL_HP) {
            return false;
        }
        int enemies = countEnemies(rc, nearby);
        if (enemies == 0 || countAllies(rc, nearby) - enemies >= EMERGENCY_GAP) {
            return false;
        }
        int kings = Math.max(1, SharedArrayLib.liveKingCount(rc));
        return bank - cost >= siegeFloor(hp) * kings;
    }

    private static MapLocation pickDangerSpawnTile(
            RobotController rc,
            ThreatSummary summary,
            RobotInfo[] nearby,
            MapLocation cheeseTarget,
            boolean facing)
            throws GameActionException {
        if (facing) {
            return selectBlockTile(rc, summary, nearby);
        }
        MapLocation shielded = KingShieldLib.selectSafeSpawnLocation(rc, nearby, summary, cheeseTarget);
        // agg_attack: with no shielded tile the defender goes on the side the enemy is coming
        // from. It fights the moment it appears (AggFight), so it is better there than not at all.
        return shielded != null ? shielded : selectBlockTile(rc, summary, nearby);
    }

    private static void logDangerSpawn(
            RobotController rc,
            MapLocation tile,
            boolean facing,
            boolean emergency,
            int bank,
            int cost) {
        if (facing) {
            BotLog.log("Round " + rc.getRoundNum() + " | King T11 block spawn at " + tile);
        }
        if (emergency) {
            BotLog.log(
                    "Round " + rc.getRoundNum()
                            + " | King T11 emergency spawn"
                            + " | bank=" + bank
                            + " | cost=" + cost);
        }
        if (paidBySiege) {
            BotLog.log(
                    "Round " + rc.getRoundNum()
                            + " | King T11 siege spawn"
                            + " | hp=" + rc.getHealth()
                            + " | bank=" + bank
                            + " | cost=" + cost
                            + " | floor=" + siegeFloor(rc.getHealth()));
        }
    }

    /** Two tiles toward the cat or the nearest enemy, or the buildable tile closest to that threat. */
    public static MapLocation selectBlockTile(
            RobotController rc, ThreatSummary summary, RobotInfo[] nearby) throws GameActionException {
        if (rc == null) {
            return null;
        }
        MapLocation threat = threatLocation(rc, summary, nearby);
        if (threat == null) {
            return null;
        }
        MapLocation king = rc.getLocation();
        Direction face = king.directionTo(threat);
        if (face != Direction.CENTER) {
            MapLocation straight = king.add(face).add(face);
            if (rc.canBuildRat(straight)) {
                return straight;
            }
        }
        MapLocation best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < DIRS.length; i++) {
            MapLocation tile = king.add(DIRS[i]).add(DIRS[i]);
            if (!rc.canBuildRat(tile)) {
                continue;
            }
            int d2 = tile.distanceSquaredTo(threat);
            if (d2 < bestDist) {
                bestDist = d2;
                best = tile;
            }
        }
        return best;
    }

    public static MapLocation threatLocation(RobotController rc, ThreatSummary summary, RobotInfo[] nearby) {
        if (rc == null || nearby == null) {
            return null;
        }
        MapLocation king = rc.getLocation();
        MapLocation best = null;
        int bestDist = Integer.MAX_VALUE;
        boolean wantCat = summary != null && summary.hasCatDanger;
        for (int i = 0; i < nearby.length; i++) {
            RobotInfo r = nearby[i];
            if (r == null) {
                continue;
            }
            boolean match = wantCat
                    ? r.getType() == UnitType.CAT
                    : r.getTeam() == rc.getTeam().opponent() && r.getType() == UnitType.BABY_RAT;
            if (!match) {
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

    /** Ally baby rats standing on the two tiles between the king and {@code threat}. */
    public static int blockersToward(RobotController rc, RobotInfo[] nearby, MapLocation threat) {
        if (rc == null || nearby == null || threat == null) {
            return 0;
        }
        MapLocation king = rc.getLocation();
        Direction face = king.directionTo(threat);
        if (face == Direction.CENTER) {
            return 0;
        }
        MapLocation one = king.add(face);
        MapLocation two = one.add(face);
        int n = 0;
        Team us = rc.getTeam();
        for (int i = 0; i < nearby.length; i++) {
            if (isAllyBabyOnLine(nearby[i], us, one, two)) {
                n++;
            }
        }
        return n;
    }

    private static boolean isAllyBabyOnLine(
            RobotInfo r, Team us, MapLocation one, MapLocation two) {
        if (r == null || r.getTeam() != us || r.getType() != UnitType.BABY_RAT) {
            return false;
        }
        MapLocation loc = r.getLocation();
        return loc.equals(one) || loc.equals(two);
    }

    private static int countTeam(RobotController rc, RobotInfo[] nearby, boolean allies) {
        if (rc == null || nearby == null) {
            return 0;
        }
        Team us = rc.getTeam();
        int n = 0;
        for (int i = 0; i < nearby.length; i++) {
            RobotInfo r = nearby[i];
            if (r == null || r.getType() != UnitType.BABY_RAT) {
                continue;
            }
            boolean ours = r.getTeam() == us;
            if (ours == allies) {
                n++;
            }
        }
        return n;
    }
}
