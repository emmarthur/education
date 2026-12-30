package ratatouillians.rat_king_defense;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

import ratatouillians.baby_rat.BabyRat;
import ratatouillians.cheese.BabyRatCollect;
import ratatouillians.team.BotLog;
import ratatouillians.team.SharedArrayLib;

/**
 * KingGuard - the baby-rat half of the king's defense.
 *
 * <p>A king that sees enemy rats publishes the one it wants bitten (the focus target, see
 * {@link FocusFireLib}) in the shared array. That published target is the "king under attack"
 * signal: every baby rat reads it each turn, and a rat within {@link #RECALL_DIST_SQ} of the king
 * drops its own job (collecting, exploring, joining an upgrade site, hunting) to fight.
 *
 * <ul>
 *   <li>Bite: an enemy baby rat next to this rat is bitten when the king is under attack, or when
 *       that enemy stands within {@link #GUARD_DIST_SQ} of the king. The focus target is bitten
 *       first, then a rat-carrier, then the weakest.
 *   <li>Recall: with nothing to bite, the rat hands over any cheese it can and walks to the
 *       nearest enemy it sees near the king, or to the focus target.
 * </ul>
 *
 * Bites here cost no cheese, so this never touches the kings' food.
 */
public final class KingGuard {

    /** Enemy rats this close to the king are bitten even when no focus target is published. */
    public static final int GUARD_DIST_SQ = 25;

    /** Rats within this distance of an attacked king come back to defend it (14 tiles). */
    public static final int RECALL_DIST_SQ = 196;

    private static final int LOG_PERIOD = 10;
    private static final int FOCUS_SCORE = 100000;
    private static final int CARRIER_SCORE = 50000;

    private static int lastLogRound = -LOG_PERIOD;
    private static RobotInfo biteTarget = null;
    private static MapLocation nearestEnemy = null;

    private KingGuard() {}

    public static void reset() {
        lastLogRound = -LOG_PERIOD;
        biteTarget = null;
        nearestEnemy = null;
    }

    /**
     * Defends the king for this turn.
     *
     * @return true when the rat fought or moved to the fight, so the rest of its turn is skipped
     */
    public static boolean run(RobotController rc, RobotInfo[] robots, MapLocation kingLoc)
            throws GameActionException {
        if (rc == null || robots == null || kingLoc == null) {
            return false;
        }
        MapLocation focus = focusFor(rc, kingLoc);
        scan(rc, robots, kingLoc, focus);
        if (biteTarget != null) {
            bite(rc, biteTarget, focus != null);
            return true;
        }
        if (focus == null) {
            return false;
        }
        BabyRatCollect.deliverCheeseIfPossible(rc);
        MapLocation target = nearestEnemy != null ? nearestEnemy : focus;
        approach(rc, target);
        logRecall(rc, target);
        return true;
    }

    /** The focus target, or null when none is published or this rat is too far away to help. */
    private static MapLocation focusFor(RobotController rc, MapLocation kingLoc) throws GameActionException {
        if (rc.getLocation().distanceSquaredTo(kingLoc) > RECALL_DIST_SQ) {
            return null;
        }
        return SharedArrayLib.readFocusTarget(rc, kingLoc);
    }

    /** Finds the best enemy rat to bite now and the nearest one to walk to. */
    private static void scan(RobotController rc, RobotInfo[] robots, MapLocation kingLoc, MapLocation focus) {
        biteTarget = null;
        nearestEnemy = null;
        Team enemy = rc.getTeam().opponent();
        MapLocation me = rc.getLocation();
        int bestScore = Integer.MIN_VALUE;
        int nearestDist = Integer.MAX_VALUE;
        for (int i = 0; i < robots.length; i++) {
            RobotInfo r = robots[i];
            if (!isGuardTarget(r, enemy, kingLoc, focus)) {
                continue;
            }
            MapLocation loc = r.getLocation();
            int dist = me.distanceSquaredTo(loc);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearestEnemy = loc;
            }
            if (!rc.canAttack(loc)) {
                continue;
            }
            int score = biteScore(r, focus);
            if (score > bestScore) {
                bestScore = score;
                biteTarget = r;
            }
        }
    }

    /**
     * An enemy baby rat this rat should deal with: any of them while the king is calling for
     * help, otherwise only one that is standing close to the king.
     */
    private static boolean isGuardTarget(RobotInfo r, Team enemy, MapLocation kingLoc,
            MapLocation focus) {
        if (r == null || r.getTeam() != enemy || r.getType() != UnitType.BABY_RAT) {
            return false;
        }
        return focus != null || r.getLocation().distanceSquaredTo(kingLoc) <= GUARD_DIST_SQ;
    }

    private static int biteScore(RobotInfo r, MapLocation focus) {
        int score = -r.getHealth();
        if (focus != null && focus.equals(r.getLocation())) {
            score += FOCUS_SCORE;
        }
        if (r.getCarryingRobot() != null) {
            score += CARRIER_SCORE;
        }
        return score;
    }

    private static void bite(RobotController rc, RobotInfo target, boolean kingUnderAttack)
            throws GameActionException {
        MapLocation loc = target.getLocation();
        rc.attack(loc);
        face(rc, loc);
        rc.setIndicatorString("king guard: bit " + loc);
        BotLog.log("KING_GUARD_BITE round=" + rc.getRoundNum() + " rat=" + rc.getID()
                + " target=" + loc + " targetHp=" + target.getHealth()
                + " alarm=" + kingUnderAttack);
    }

    /** Walks to the fight; a rat already next to the enemy stays and turns to face it. */
    private static void approach(RobotController rc, MapLocation target) throws GameActionException {
        MapLocation me = rc.getLocation();
        if (me.equals(target)) {
            return;
        }
        if (me.isAdjacentTo(target)) {
            face(rc, target);
            return;
        }
        BabyRat.moveToward(rc, target);
    }

    private static void face(RobotController rc, MapLocation target) throws GameActionException {
        Direction d = rc.getLocation().directionTo(target);
        if (d != null && d != Direction.CENTER && rc.getDirection() != d && rc.canTurn(d)) {
            rc.turn(d);
        }
    }

    private static void logRecall(RobotController rc, MapLocation target) {
        rc.setIndicatorString("king guard: recalled -> " + target);
        int round = rc.getRoundNum();
        if (round - lastLogRound < LOG_PERIOD) {
            return;
        }
        lastLogRound = round;
        BotLog.log("KING_GUARD_RECALL round=" + round + " rat=" + rc.getID()
                + " at=" + rc.getLocation() + " target=" + target);
    }
}
