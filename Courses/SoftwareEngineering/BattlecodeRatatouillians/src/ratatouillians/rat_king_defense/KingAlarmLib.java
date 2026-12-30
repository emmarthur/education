package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.GameActionException;
import battlecode.common.RobotController;
import ratatouillians.rat_king_defense.ThreatLib.ThreatLevel;
import ratatouillians.rat_king_defense.ThreatLib.ThreatSummary;

import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.BotLog;

/**
 * KingAlarmLib (T6) - raises a king-danger alarm in the shared array when the king is facing
 * a thrower, a swarm, or a cat, and clears it after 10 consecutive SAFE rounds.
 *
 * <p>Disabled for main-eco integration: index 61 holds upgrade-site data ({@link SharedArrayLib#SITE_BASE}).
 * Alarm state is kept in {@link KingAlarmLib} / {@link SharedArrayLib#readKingAlarm} memory only.
 */
public final class KingAlarmLib {

    /** Consecutive SAFE rounds required before the alarm turns off. */
    public static final int SAFE_CLEAR_ROUNDS = 10;

    private static boolean alarmOn = false;
    private static int safeStreak = 0;
    private static int lastKind = SharedArrayLib.ALARM_KIND_CAT;

    private KingAlarmLib() {}

    /** Reset hook for unit tests. */
    public static void reset() {
        alarmOn = false;
        safeStreak = 0;
        lastKind = SharedArrayLib.ALARM_KIND_CAT;
    }

    /** True after {@link #update} has raised the alarm and before the 10-SAFE clear. */
    public static boolean isAlarmOn() {
        return alarmOn;
    }

    /**
     * THROW_DANGER, RAT_SWARM (including an HP drop with enemies nearby), or CAT_DANGER.
     * ONE_OR_TWO_RATS does not raise the alarm.
     */
    public static boolean shouldRaise(ThreatSummary summary) {
        return summary != null
                && (summary.hasThrowDanger || summary.hasSwarm || summary.hasCatDanger);
    }

    /** Throw beats swarm beats cat, so a carrier is never hidden by a pack or a cat. */
    public static int alarmKind(ThreatSummary summary) {
        if (summary != null && summary.hasThrowDanger) {
            return SharedArrayLib.ALARM_KIND_THROW;
        }
        if (summary != null && summary.hasSwarm) {
            return SharedArrayLib.ALARM_KIND_SWARM;
        }
        if (summary != null && summary.hasCatDanger) {
            return SharedArrayLib.ALARM_KIND_CAT;
        }
        return SharedArrayLib.ALARM_KIND_HP_LOSS;
    }

    public static String kindName(int kind) {
        switch (kind) {
            case SharedArrayLib.ALARM_KIND_THROW:
                return "THROW";
            case SharedArrayLib.ALARM_KIND_SWARM:
                return "SWARM";
            case SharedArrayLib.ALARM_KIND_CAT:
                return "CAT";
            default:
                return "HP_LOSS";
        }
    }

    /**
     * Publish or clear the in-memory alarm for this king turn (no shared-array write).
     */
    public static void update(RobotController rc, ThreatSummary summary) throws GameActionException {
        update(rc, summary, false);
    }

    /**
     * Same as {@link #update(RobotController, ThreatSummary)}, but a sentry warning (T15) forces
     * a SWARM alarm even when this king cannot see the rats yet. A real throw, swarm, or cat
     * still wins over the warning.
     */
    public static void update(RobotController rc, ThreatSummary summary, boolean sentryWarning)
            throws GameActionException {
        if (rc == null) {
            return;
        }
        if (shouldRaise(summary) || sentryWarning) {
            raiseAlarm(rc, summary);
            return;
        }
        if (!alarmOn) {
            return;
        }
        if (clearIfSafe(rc, summary)) {
            return;
        }
        SharedArrayLib.writeKingAlarm(rc, true, lastKind, rc.getHealth()); // in-memory only
    }

    private static void raiseAlarm(RobotController rc, ThreatSummary summary)
            throws GameActionException {
        safeStreak = 0;
        int kind = shouldRaise(summary)
                ? alarmKind(summary)
                : SharedArrayLib.ALARM_KIND_SWARM;
        if (!alarmOn) {
            BotLog.log(
                    "Round " + rc.getRoundNum()
                            + " | King T6 alarm ON (" + kindName(kind) + ")"
                            + " hp=" + rc.getHealth()
                            + " at " + rc.getLocation());
        }
        alarmOn = true;
        lastKind = kind;
        SharedArrayLib.writeKingAlarm(rc, true, kind, rc.getHealth());
    }

    private static boolean clearIfSafe(RobotController rc, ThreatSummary summary)
            throws GameActionException {
        if (summary != null && summary.level == ThreatLevel.SAFE) {
            safeStreak++;
            if (safeStreak >= SAFE_CLEAR_ROUNDS) {
                alarmOn = false;
                safeStreak = 0;
                SharedArrayLib.writeKingAlarm(rc, false, 0, 0);
                BotLog.log("Round " + rc.getRoundNum() + " | King T6 alarm OFF");
                return true;
            }
        } else {
            // ONE_OR_TWO_RATS (or a missing summary) breaks the safe streak but keeps the alarm.
            safeStreak = 0;
        }
        return false;
    }
}
