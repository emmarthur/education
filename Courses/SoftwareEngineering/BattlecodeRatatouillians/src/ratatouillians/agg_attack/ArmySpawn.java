package ratatouillians.agg_attack;

import battlecode.common.GameActionException;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;

import ratatouillians.king.RatKing;
import ratatouillians.rat_king_defense.KingSpawnLib;
import ratatouillians.starvation_fix.SpawnCap;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.SharedArrayLib;

/**
 * ArmySpawn - how many rats the king keeps alive, and when it buys one because it is in trouble.
 *
 * A fight is decided by numbers: a rat with two more allies beside it than there are enemies
 * presses, one that is two short backs off (FightStance). The starvation fix held the team at
 * eight rats, which is always the smaller side. Rats are cheap while few are alive (10 cheese more
 * for every 4), so the whole second half of a 16-rat army costs 280 cheese once.
 *
 * Army rule (peace). The king keeps spawning until armySize() rats are alive: SMALL_MAP_ARMY in
 * the opening of a small map, where there is no room for more, and ARMY otherwise. Rats beyond
 * SpawnCap.WORKERS are fighters first, so they are held to a stricter food rule than the
 * workers: after paying for one the bank must still hold ARMY_FOOD_ROUNDS of food for every king
 * (the workers need UpkeepBudget.ESSENTIAL_ROUNDS). A team that is running short therefore stops
 * replacing its army 250 rounds of food before it stops replacing its workers.
 *
 * Distress rule. A king that can see enemy rats while its defenders do not outnumber them by
 * KingSpawnLib.EMERGENCY_GAP buys a defender straight away, even if it has not been hurt yet,
 * as long as the bank keeps the essential food. (A king that has been hurt may go lower: see
 * KingSpawnLib.siegeAllows.) The living-rat cap still applies.
 *
 * Neither rule can starve a king: both leave at least UpkeepBudget.ESSENTIAL_ROUNDS of food.
 */
public final class ArmySpawn {

    /** Rats kept alive once the opening is over, or on any map that is not small. */
    public static final int ARMY = 16;

    /** Rats kept alive during the opening of a small map. */
    public static final int SMALL_MAP_ARMY = 12;

    /** A map of at most this many tiles is small. */
    public static final int SMALL_MAP_AREA = 400;

    /** The opening: the smaller army applies up to this round. */
    public static final int OPENING_ROUNDS = 100;

    /** An army rat must leave this many rounds of food for every king. */
    public static final int ARMY_FOOD_ROUNDS = 750;

    private ArmySpawn() {
    }

    /** How many rats the king wants alive right now. */
    public static int armySize(RobotController rc) {
        boolean small = rc.getMapWidth() * rc.getMapHeight() <= SMALL_MAP_AREA;
        return small && rc.getRoundNum() <= OPENING_ROUNDS ? SMALL_MAP_ARMY : ARMY;
    }

    /** True while fewer than armySize() rats are alive, read from the price of the next rat. */
    public static boolean wantsRat(RobotController rc, int cost) {
        return cost >= 0 && cost < RatKing.calculateSpawnCost(armySize(rc));
    }

    /** Army rule: may the king buy a rat at this price in peace? */
    public static boolean allows(RobotController rc, int cost) throws GameActionException {
        return wantsRat(rc, cost) && leavesArmyFood(rc, cost);
    }

    /** True if paying 'cost' leaves every king ARMY_FOOD_ROUNDS of food (or all that is left). */
    static boolean leavesArmyFood(RobotController rc, int cost) throws GameActionException {
        int rounds = Math.min(ARMY_FOOD_ROUNDS, UpkeepBudget.roundsLeft(rc.getRoundNum()));
        return rc.getGlobalCheese() - cost
                >= UpkeepBudget.foodFor(SharedArrayLib.liveKingCount(rc), rounds);
    }

    /**
     * Distress rule: may the king buy a defender now?
     *
     * @param nearby the robots the king senses
     */
    public static boolean distressAllows(RobotController rc, RobotInfo[] nearby, int cost)
            throws GameActionException {
        if (cost < 0 || cost >= SpawnCap.CAP_COST) {
            return false;
        }
        int enemies = KingSpawnLib.countEnemies(rc, nearby);
        if (enemies == 0 || KingSpawnLib.countAllies(rc, nearby) - enemies >= KingSpawnLib.EMERGENCY_GAP) {
            return false;
        }
        return UpkeepBudget.canSpendOnEssentials(rc, cost);
    }
}
