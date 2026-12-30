package ratatouillians.team;

import battlecode.common.MapLocation;
import battlecode.common.RobotController;

/**
 * BotLog - every line our bot prints goes through here.
 *
 * Each line starts with TAG, so our lines can be picked out of a match log whichever side (A or B)
 * we play: search for "RAT|". The engine already adds the team, robot ID and round in front.
 * Building a line costs bytecodes, so turn 'enabled' off for a quiet, slightly cheaper bot.
 */
public final class BotLog {

    public static final String TAG = "RAT| ";

    /** Rounds between two status lines of the same robot. */
    public static final int STATUS_PERIOD = 25;

    public static boolean enabled = true;

    private BotLog() {
    }

    public static void log(String line) {
        if (enabled) {
            System.out.println(TAG + line);
        }
    }

    /**
     * True on the rounds a robot should print its status line. Robots are spread over the period
     * by ID so they do not all print (and pay for it) on the same round.
     */
    public static boolean statusDue(int round, int robotId) {
        return enabled && Math.floorMod(round + robotId, STATUS_PERIOD) == 0;
    }

    /** One line per cheese spend, so a match's spending can be added up by kind from the log. */
    public static void spend(RobotController rc, String kind, int cost, MapLocation at) {
        if (!enabled || cost <= 0) {
            return;
        }
        log("SPEND round=" + rc.getRoundNum() + " robot=" + rc.getID() + " type=" + rc.getType()
                + " kind=" + kind + " cost=" + cost + " bank=" + rc.getGlobalCheese() + " at=" + at);
    }
}
