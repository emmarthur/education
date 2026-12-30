package ratatouillians.rat_throw;

import battlecode.common.Clock;
import ratatouillians.RobotPlayer;

/**
 * Bytecode floors for the baby-rat throw step. A baby rat has 17,500 bytecodes a turn and BabyRat
 * already defers its role logic below 14,000, so throwing must stay well clear of the limit.
 */
public final class ThrowBudget {

    /** The full 8-direction ray scan (tiles + robots) needs about this many bytecodes. */
    public static final int SCAN = 5000;

    /** Picking a rat up only loops over the sensed robots once. */
    public static final int PICKUP = 2500;

    /** Test override: negative means use the real clock. */
    private static int testRemaining = -1;

    private ThrowBudget() {
    }

    /** Forces {@link #has(int)} to see 'remaining' bytecodes; pass a negative value to clear. */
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
}
