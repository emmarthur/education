package ratatouillians.starvation_fix;

import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.RobotController;

import ratatouillians.team.SharedArrayLib;

/**
 * UpkeepBudget - keeps the kings' food out of reach of everything else the team buys.
 *
 * Every king eats CHEESE_PER_KING cheese at the end of every round until LAST_ROUND, so at any
 * moment the team knows exactly how much cheese the kings still have to eat:
 *
 *     needed = CHEESE_PER_KING x living kings x rounds left
 *
 * The match starts with 2,500 cheese and one king needs 4,000 over 2,000 rounds, so the bank cannot
 * cover that at the start: the difference has to be collected. Until it is, cheese only goes into
 * the few things the team cannot do without. Each kind of spending must leave the kings a number
 * of rounds of food:
 *
 *   - canSpend: rat traps, the baby rats' cat traps, cheese bites, feeding a thrown rat, rats
 *     beyond the workers - anything that earns nothing. Must leave food for every round that is
 *     left. Once the bank is over 'needed' the surplus is free to spend, and no such purchase can
 *     make a king starve.
 *   - canSpendOnEssentials: the workers, the dirt dug to get somewhere, and the king's own trap
 *     against a cat it can see. Must leave ESSENTIAL_ROUNDS of food, so a team that earns nothing
 *     stops paying for these with 500 rounds still to live.
 *   - canSpendOnCrew: a replacement when fewer than four rats are alive. Must leave CREW_ROUNDS of
 *     food: a king with nobody collecting starves however much it has saved.
 *   - canAddKing: another king, counted with the food that king will eat as well.
 *
 * What this cannot do is make cheese: a team that collects less than its kings eat still runs out.
 * It only guarantees that our own purchases are never the reason.
 */
public final class UpkeepBudget {

    private UpkeepBudget() {
    }

    /** The kings eat at the end of every round up to and including this one. */
    public static final int LAST_ROUND = GameConstants.GAME_MAX_NUMBER_OF_ROUNDS;

    /** Cheese one king eats per round. */
    public static final int CHEESE_PER_KING = GameConstants.RAT_KING_CHEESE_CONSUMPTION;

    /** Workers, digging and the king's cat traps must leave this many rounds of food. */
    public static final int ESSENTIAL_ROUNDS = 500;

    /** Replacing the last few rats must leave this many rounds of food. */
    public static final int CREW_ROUNDS = 100;

    /** How many more times the kings eat, counting the round being played. */
    public static int roundsLeft(int round) {
        return Math.max(0, LAST_ROUND - round + 1);
    }

    /** Cheese that 'kings' kings eat in 'rounds' rounds. A team is never counted as having no king. */
    public static int foodFor(int kings, int rounds) {
        return CHEESE_PER_KING * Math.max(1, kings) * rounds;
    }

    /** Cheese the living kings still have to eat before the match ends. */
    public static int needed(RobotController rc) throws GameActionException {
        return foodFor(SharedArrayLib.liveKingCount(rc), roundsLeft(rc.getRoundNum()));
    }

    /** Cheese in the bank beyond what the kings still have to eat. Negative while the team is short. */
    public static int spare(RobotController rc) throws GameActionException {
        return rc.getGlobalCheese() - needed(rc);
    }

    /** May the team pay 'cost' for something that earns no cheese? Only out of the surplus. */
    public static boolean canSpend(RobotController rc, int cost) throws GameActionException {
        return leavesFood(rc, cost, LAST_ROUND);
    }

    /** May the team pay 'cost' for a worker, a dig, or the king's trap against a cat in sight? */
    public static boolean canSpendOnEssentials(RobotController rc, int cost)
            throws GameActionException {
        return leavesFood(rc, cost, ESSENTIAL_ROUNDS);
    }

    /** May the team pay 'cost' to replace one of its last few rats? */
    public static boolean canSpendOnCrew(RobotController rc, int cost) throws GameActionException {
        return leavesFood(rc, cost, CREW_ROUNDS);
    }

    /** May the team pay 'cost' for one more king, which then eats until the last round as well? */
    public static boolean canAddKing(RobotController rc, int cost) throws GameActionException {
        return canAddKingFor(rc, cost, LAST_ROUND);
    }

    /**
     * May the team pay 'cost' for one more king if every king, the new one included, must then
     * have 'rounds' rounds of food in the bank (or all the rounds that are left, if fewer)?
     */
    public static boolean canAddKingFor(RobotController rc, int cost, int rounds)
            throws GameActionException {
        int kings = Math.max(1, SharedArrayLib.liveKingCount(rc)) + 1;
        int fed = Math.min(rounds, roundsLeft(rc.getRoundNum()));
        return cost >= 0 && rc.getGlobalCheese() - cost >= foodFor(kings, fed);
    }

    /** True if paying 'cost' leaves food for 'rounds' rounds, or for all that are left if fewer. */
    private static boolean leavesFood(RobotController rc, int cost, int rounds)
            throws GameActionException {
        int fed = Math.min(rounds, roundsLeft(rc.getRoundNum()));
        return cost >= 0
                && rc.getGlobalCheese() - cost >= foodFor(SharedArrayLib.liveKingCount(rc), fed);
    }
}
