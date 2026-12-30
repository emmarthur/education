package ratatouillians.team;

import battlecode.common.GameActionException;
import battlecode.common.RobotController;

import ratatouillians.starvation_fix.UpkeepBudget;

/**
 * CheeseGuard - sends the king hunters back to collecting while the kings' food is not secured.
 *
 * Each king eats 2 cheese a round and loses 10 health for every round it cannot eat. While the
 * bank holds less than the kings still have to eat before the match ends (UpkeepBudget.spare is
 * negative) the team is in "low cheese" mode: king hunters collect cheese instead of hunting. The
 * mode only ends once the bank is RECOVERED_SPARE over that amount (the gap stops the hunters
 * flipping back and forth every round).
 *
 * What the team may buy is decided by starvation_fix.UpkeepBudget and starvation_fix.SpawnCap.
 * Every robot calls this on its own, so the low-cheese flag is kept per robot.
 */
public final class CheeseGuard {

    private CheeseGuard() {
    }

    /** Low-cheese mode ends once the bank is this much over what the kings still have to eat. */
    static final int RECOVERED_SPARE = 100;

    private static boolean lowMode = false;

    public static void reset() {
        lowMode = false;
    }

    /** Low-cheese mode, with hysteresis. */
    public static boolean isLow(RobotController rc) throws GameActionException {
        return update(UpkeepBudget.spare(rc));
    }

    /** Low-cheese mode as of the last isLow check, without reading the bank again. */
    public static boolean inLowMode() {
        return lowMode;
    }

    /**
     * The state machine behind isLow, separate from the engine so it can be tested. 'spare' is the
     * bank minus the cheese the kings still have to eat.
     */
    static boolean update(int spare) {
        if (lowMode) {
            if (spare >= RECOVERED_SPARE) {
                lowMode = false;
                BotLog.log("LOW_CHEESE off spare=" + spare);
            }
        } else if (spare < 0) {
            lowMode = true;
            BotLog.log("LOW_CHEESE on spare=" + spare + " (king hunters go back to collecting)");
        }
        return lowMode;
    }
}
