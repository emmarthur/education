package ratatouillians.baby_rat;

import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.cheese.BabyRatExplore;
import ratatouillians.starvation_fix.MineSpotter;
import ratatouillians.team.BotLog;
import ratatouillians.team.CheeseGuard;

/**
 * BabyRatStatus - one status line per baby rat every BotLog.STATUS_PERIOD rounds, for every role,
 * plus counters for turns that were cut short to save bytecodes.
 */
public final class BabyRatStatus {

    /** Turns this rat ended early because few bytecodes were left. */
    public static int budgetDefers = 0;

    /** Turns this explorer skipped its mine search because few bytecodes were left. */
    public static int mineSearchSkips = 0;

    private BabyRatStatus() {
    }

    public static void reset() {
        budgetDefers = 0;
        mineSearchSkips = 0;
    }

    /** 'lastPhase' is where the previous turn ended (BabyRat.bytecodePhase before this turn). */
    public static void logIfDue(RobotController rc, String role, int spawnIndex, String lastPhase) {
        if (!BotLog.statusDue(rc.getRoundNum(), rc.getID())) {
            return;
        }
        MapLocation here = rc.getLocation();
        MapLocation king = BabyRat.kingLoc;
        BotLog.log("BABY_STATUS round=" + rc.getRoundNum() + " rat=" + rc.getID()
                + " role=" + role + " spawn=" + spawnIndex
                + " at=" + here + " hp=" + rc.getHealth()
                + " raw=" + rc.getRawCheese() + " bank=" + rc.getGlobalCheese()
                + " kingDistSq=" + (king == null ? -1 : here.distanceSquaredTo(king))
                + " lastPhase=" + lastPhase
                + " knownMine=" + BabyRatExplore.getKnownMine()
                + " collectorMine=" + BabyRatExplore.collectorMine
                + " lowCheese=" + CheeseGuard.inLowMode()
                + " budgetDefers=" + budgetDefers + " mineSearchSkips=" + mineSearchSkips
                + " spottedMine=" + MineSpotter.spotted());
    }
}
