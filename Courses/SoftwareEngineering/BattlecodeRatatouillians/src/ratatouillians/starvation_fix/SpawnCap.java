package ratatouillians.starvation_fix;

import battlecode.common.GameActionException;
import battlecode.common.RobotController;

import ratatouillians.agg_attack.ArmySpawn;
import ratatouillians.king.KingPolicy;
import ratatouillians.king.RatKing;

/**
 * SpawnCap - decides whether the rat king may spawn a baby rat, so the cheese the kings have to
 * eat is not turned into rats.
 *
 * Before these rules the king spawned every round until the bank was down to 400, which put about
 * 2,000 of the 2,500 starting cheese into 36-45 rats by round 50. Later it kept replacing dead rats
 * at 30-50 cheese each, more than a rat brought back. Each rat costs more than the last (10 cheese
 * more for every 4 alive), so the number alive decides both the price and which rule applies. The
 * number alive is read from the rat cost, which also means dead rats get replaced.
 *
 *   1. Cap: no spawn while MAX_LIVING_RATS baby rats are alive.
 *   2. The first 'freeSpawns' rats (explorers and fighters) are always spawned: they are what
 *      finds the mines.
 *   3. Every other rat has to fit the kings' food budget (UpkeepBudget), by how many are alive:
 *        - fewer than CREW (4): a 10-cheese replacement that only has to leave 100 rounds of food;
 *        - fewer than WORKERS (8): a worker, which has to leave 500 rounds of food;
 *        - WORKERS or more, up to the army size (agg_attack.ArmySpawn, 12 or 16): an army rat,
 *          which has to leave ArmySpawn.ARMY_FOOD_ROUNDS (750) rounds of food;
 *        - beyond the army: an extra rat, only out of cheese the kings will never need.
 *
 * Spawns made while the king is in danger (KingSpawnLib) must pass rule 3 as well, with one
 * exception: a king that has lost health and has enemy rats in sight (KingSpawnLib.siegeAllows)
 * may buy defenders down to a bank floor that falls with its health. Rule 1 still holds for it.
 */
public final class SpawnCap {

    private SpawnCap() {
    }

    /** No normal spawn while this many baby rats are alive. */
    public static final int MAX_LIVING_RATS = 20;

    /** The rats that collect and explore. More than this many are only bought out of surplus. */
    public static final int WORKERS = 8;

    /** With fewer living rats than this, a replacement is nearly always allowed. */
    public static final int CREW = 4;

    /** Values of the spawn decision, as printed in the king's status line. */
    public static final String ALLOWED = "none";
    public static final String HELD_BY_CAP = "cap";
    public static final String HELD_BY_UPKEEP = "upkeep";

    /** A rat costs this much or more once MAX_LIVING_RATS are alive. */
    public static final int CAP_COST = RatKing.calculateSpawnCost(MAX_LIVING_RATS);

    /** A rat costs less than this while fewer than WORKERS are alive. */
    static final int WORKER_COST = RatKing.calculateSpawnCost(WORKERS);

    /** A rat costs less than this while fewer than CREW are alive. */
    static final int CREW_COST = RatKing.calculateSpawnCost(CREW);

    private static String lastHold = ALLOWED;

    public static void reset() {
        lastHold = ALLOWED;
    }

    /** Why the last normal spawn was held back: ALLOWED, HELD_BY_CAP or HELD_BY_UPKEEP. */
    public static String lastHold() {
        return lastHold;
    }

    /**
     * Rule 3: does a rat at this price fit the kings' food budget? Also asked for danger spawns.
     */
    public static boolean withinBudget(RobotController rc, int cost) throws GameActionException {
        if (KingPolicy.openingSpawnAllows(rc, cost)) {
            return true;
        }
        if (cost < CREW_COST) {
            return UpkeepBudget.canSpendOnCrew(rc, cost);
        }
        if (cost < WORKER_COST) {
            return UpkeepBudget.canSpendOnEssentials(rc, cost);
        }
        // agg_attack: the rats that make the team an army, under a stricter food rule.
        return ArmySpawn.allows(rc, cost) || UpkeepBudget.canSpend(rc, cost);
    }

    /** The decision for one spawn: ALLOWED, or which rule holds it back. */
    static String holdReason(RobotController rc, int spawnedCount, int freeSpawns, int cost)
            throws GameActionException {
        if (cost >= CAP_COST) {
            return HELD_BY_CAP;
        }
        if (spawnedCount < freeSpawns || withinBudget(rc, cost)) {
            return ALLOWED;
        }
        return HELD_BY_UPKEEP;
    }

    /**
     * Should the king start a normal spawn? 'spawnedCount' is how many rats this king has spawned,
     * 'freeSpawns' how many of its first rats are always spawned, 'cost' the current rat cost.
     */
    public static boolean maySpawn(RobotController rc, int spawnedCount, int freeSpawns, int cost)
            throws GameActionException {
        lastHold = holdReason(rc, spawnedCount, freeSpawns, cost);
        return ALLOWED.equals(lastHold);
    }
}
