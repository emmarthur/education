package ratatouillians.rat_king_defense;

import battlecode.common.Clock;

/**
 * Hard bytecode floors for the Rat King turn. Every check uses {@link Clock#getBytecodesLeft()}
 * so defensive work aborts early enough that the instrumented turn never crosses 20,000.
 */
public final class KingTurnBudget {

    /** Abort map sensing / T5 / full T4 when fewer than this many bytecodes remain. */
    public static final int HEAVY_WORK = 4500;

    /** Prefer cheap flee over full retreat scoring below this remaining budget. */
    public static final int FULL_RETREAT = 5500;

    /** Skip facing / focus-fire / verbose logs below this remaining budget. */
    public static final int LIGHT_WORK = 2000;

    /** Absolute floor: never start another defensive subroutine below this. */
    public static final int HARD_FLOOR = 1200;

    /** Test override: negative means use {@link Clock#getBytecodesLeft()}. */
    static int testRemainingOverride = -1;

    private KingTurnBudget() {}

    /** Clears the unit-test remaining-bytecode override. */
    public static void clearTestOverride() {
        testRemainingOverride = -1;
    }

    /** Forces {@link #left()} for unit tests; pass a negative value to clear. */
    public static void setTestRemaining(int remaining) {
        testRemainingOverride = remaining;
    }

    /**
     * Bytecodes remaining this turn. Outside the Battlecode instrumenter {@link Clock} often
     * reports {@code 0}; treat that as ample budget so unit tests still exercise defense paths.
     */
    public static int left() {
        int remaining = testRemainingOverride >= 0 ? testRemainingOverride : Clock.getBytecodesLeft();
        return remaining <= 0 ? Integer.MAX_VALUE / 4 : remaining;
    }

    /** True when at least {@code minLeft} bytecodes remain. */
    public static boolean has(int minLeft) {
        return left() >= minLeft;
    }

    /** True when heavy sensing / shield / full evasion is still affordable. */
    public static boolean canHeavy() {
        return has(HEAVY_WORK);
    }

    /** True when full 8-direction T4 scoring is still affordable. */
    public static boolean canFullRetreat() {
        return has(FULL_RETREAT);
    }

    /** True when light end-of-turn work (face / focus) is still affordable. */
    public static boolean canLight() {
        return has(LIGHT_WORK);
    }

    /** True when the turn is near the hard floor and should stop defensive work. */
    public static boolean exhausted() {
        return !has(HARD_FLOOR);
    }
}
