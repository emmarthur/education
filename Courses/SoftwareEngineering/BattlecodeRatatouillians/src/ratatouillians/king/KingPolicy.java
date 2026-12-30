package ratatouillians.king;

import battlecode.common.*;

import ratatouillians.starvation_fix.KingCountRule;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.SharedArrayLib;

/**
 * KingPolicy - how many kings the team wants and whether another one may be formed right now.
 * Shared by the kings (which publish formation requests) and the baby rats (which carry them out)
 * so both sides always agree.
 *
 * Every king after the first follows the number of known mines (KingCountRule: a king costs 2
 * cheese per round and a mine yields roughly 1.6, so each king needs two known mines). Kings 3-5
 * must also be finished before LATE_EXPANSION_DEADLINE. On top of that a new king is only started
 * when the bank already holds the food for every king, the new one included, until the last round
 * (UpkeepBudget.canAddKing).
 */
public class KingPolicy {

    public static final int UPGRADE_COST = 50;
    public static final int MIN_TARGET_KINGS = KingCountRule.MIN_KINGS;
    public static final int MAX_TARGET_KINGS = 5;

    /** Kings the team always forms, whatever mines it knows (sprint requirement: three alive). */
    public static final int OPENING_KINGS = 3;
    /** Rounds of food every king must have in the bank before one of the opening kings is formed. */
    public static final int OPENING_FOOD_ROUNDS = 150;
    /** Rats the king keeps alive while the opening kings are being formed (two formations' worth). */
    public static final int OPENING_RATS = 16;

    /** After this round no new kings are allowed while the team has 2+ living kings (spec). */
    public static final int FORMATION_CUTOFF_ROUND = 1200;
    /** Kings 3-5 should be done by here, leaving margin before the cutoff. */
    public static final int LATE_EXPANSION_DEADLINE = 1000;

    /** Extra cheese to keep in hand per living king before adding another one (kings 3-5 only). */
    public static final int RESERVE_PER_LIVE_KING = 100;

    /**
     * Extra cheese needed to start a formation, on top of what continuing one needs, so a small
     * dip in the bank does not stop a formation that has just begun.
     */
    public static final int START_MARGIN = 100;

    public static int targetKingCount(RobotController rc) throws GameActionException {
        int byMines = Math.min(MAX_TARGET_KINGS, KingCountRule.kingsFor(SharedArrayLib.getMineCount(rc)));
        return Math.max(OPENING_KINGS, byMines);
    }

    public static int cheeseNeeded(int liveKings) {
        return liveKings <= 1 ? UPGRADE_COST : UPGRADE_COST + RESERVE_PER_LIVE_KING * liveKings;
    }

    /** True if the team should be forming another king right now. */
    public static boolean mayFormKing(RobotController rc) throws GameActionException {
        int live = SharedArrayLib.liveKingCount(rc);
        if (live < 1 || live >= RatKing.MAX_KING_COUNT) {
            return false;
        }
        int round = rc.getRoundNum();
        if (live >= 2 && (round > FORMATION_CUTOFF_ROUND || round > LATE_EXPANSION_DEADLINE)) {
            return false;
        }
        // A new king eats until the last round too: the bank must hold that food before it is formed.
        return live < targetKingCount(rc)
                && foodAllows(rc, live, cheeseNeeded(live) + START_MARGIN);
    }

    /**
     * Once a formation is under way, keep going as long as the hard rules allow it. Starting needs
     * a cheese cushion and a king-count target; continuing must not flip-flop with every spawn
     * that dips the cheese, or the rats abandon the site again and again. It still needs the food
     * for the new king, but without the START_MARGIN that starting asks for.
     */
    public static boolean mayContinueFormation(RobotController rc) throws GameActionException {
        int live = SharedArrayLib.liveKingCount(rc);
        if (live < 1 || live >= RatKing.MAX_KING_COUNT) {
            return false;
        }
        if (live >= 2 && rc.getRoundNum() > FORMATION_CUTOFF_ROUND) {
            return false;
        }
        return foodAllows(rc, live, UPGRADE_COST);
    }

    /**
     * The food a new king needs in the bank. The sprint requires three kings alive at once, so the
     * first OPENING_KINGS kings are formed from the starting cheese and only need
     * OPENING_FOOD_ROUNDS of food for every king; kings beyond that need the food for every king
     * until the last round.
     */
    /**
     * While the last opening king is still to be formed the kings keep the team at OPENING_RATS rats,
     * as long as the bank still covers the next king afterwards: a king takes seven rats, and the
     * normal spawn rules stop buying rats as soon as a second king is eating.
     */
    public static boolean openingSpawnAllows(RobotController rc, int cost) throws GameActionException {
        return SharedArrayLib.liveKingCount(rc) == OPENING_KINGS - 1
                && cost < RatKing.calculateSpawnCost(OPENING_RATS)
                && UpkeepBudget.canAddKingFor(rc, cost + UPGRADE_COST, OPENING_FOOD_ROUNDS);
    }

    static boolean foodAllows(RobotController rc, int live, int cost) throws GameActionException {
        return live < OPENING_KINGS
                ? UpkeepBudget.canAddKingFor(rc, cost, OPENING_FOOD_ROUNDS)
                : UpkeepBudget.canAddKing(rc, cost);
    }

    public static String whyNotAllowed(RobotController rc) throws GameActionException {
        int live = SharedArrayLib.liveKingCount(rc);
        return "live kings=" + live + ", target=" + targetKingCount(rc)
                + ", known mines=" + SharedArrayLib.getMineCount(rc)
                + " of " + KingCountRule.minesNeededFor(live + 1) + " needed"
                + ", cheese=" + rc.getGlobalCheese()
                + ", cheese the kings still eat=" + UpkeepBudget.needed(rc)
                + ", round=" + rc.getRoundNum();
    }
}
