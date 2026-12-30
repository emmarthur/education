package ratatouillians.agg_attack;

import battlecode.common.Clock;
import battlecode.common.GameActionException;
import battlecode.common.RobotController;

import ratatouillians.RobotPlayer;
import ratatouillians.starvation_fix.UpkeepBudget;

/**
 * FightBudget - the two limits every piece of agg_attack has to respect.
 *
 * Bytecodes: a baby rat has 17,500 a turn. Scoring the nine tiles around the rat against every
 * enemy is the expensive part of a fight, so it only runs with FULL_FIGHT bytecodes left; with
 * less the rat just bites and faces its enemy (LIGHT_FIGHT), and with less than that the fight
 * step is skipped for the turn.
 *
 * Cheese: nothing in a fight may eat into the kings' food. Every purchase made here goes through
 * starvation_fix.UpkeepBudget:
 *   - bankHasSpare: the bank keeps UpkeepBudget.ESSENTIAL_ROUNDS of food after paying. This is the
 *     floor for cheese-boosted bites and rat traps.
 *   - bankIsRich: the bank holds everything the kings will eat for the rest of the match.
 *   - bankCoversDefence: the bank keeps UpkeepBudget.CREW_ROUNDS of food. Only used next to a
 *     king that is being attacked, where a dead king would not eat the cheese anyway.
 * Cheese a rat is carrying is not in the bank yet, so spending it cannot starve a king.
 */
public final class FightBudget {

    /** Bytecodes the nine-tile scoring needs with the capped enemy and ally lists. */
    public static final int FULL_FIGHT = 8000;

    /** Bytecodes for a bite and a turn with no tile scoring. */
    public static final int LIGHT_FIGHT = 2000;

    /** Bytecodes the cat-fight tile scoring needs (one cat, nine tiles). */
    public static final int CAT_FIGHT = 3000;

    /** Test override: negative means use the real clock. */
    private static int testRemaining = -1;

    private FightBudget() {
    }

    /** Forces has() to see 'remaining' bytecodes; pass a negative value to clear. */
    public static void setTestRemaining(int remaining) {
        testRemaining = remaining;
    }

    /** True when at least 'needed' bytecodes are left (always true when bytecodes are not tracked). */
    public static boolean has(int needed) {
        if (testRemaining >= 0) {
            return testRemaining >= needed;
        }
        return !RobotPlayer.trackBytecodes || Clock.getBytecodesLeft() >= needed;
    }

    /** May the bank pay 'cost' for a fight purchase and still hold the kings' essential food? */
    public static boolean bankHasSpare(RobotController rc, int cost) throws GameActionException {
        return UpkeepBudget.canSpendOnEssentials(rc, cost);
    }

    /** Does the bank hold all the food the kings still need, with 'cost' to spare? */
    public static boolean bankIsRich(RobotController rc, int cost) throws GameActionException {
        return UpkeepBudget.canSpend(rc, cost);
    }

    /** May the bank pay 'cost' to defend a king that is under attack right now? */
    public static boolean bankCoversDefence(RobotController rc, int cost) throws GameActionException {
        return UpkeepBudget.canSpendOnCrew(rc, cost);
    }
}
