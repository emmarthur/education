package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

import ratatouillians.king.RatKing;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.SqueakLib;
import ratatouillians.team.BotLog;

/**
 * FocusFireLib (T14) - picks the one enemy every defender should bite, and spends a little
 * cheese when that bite becomes a kill.
 *
 * <p>The target is published in the spare bits of the strategy word (index 0) and squeaked when
 * the king's squeak is free. A baby bite is {@value GameConstants#RAT_BITE_DAMAGE}; extra damage
 * of {@code e} costs {@code e*e} cheese. Defenders spend at most 16 (a +4 bite, so only 11-14 HP).
 * The rich gate is a bank above 500. A rat-carrier standing on the king may be finished at a bank
 * of 80.
 */
public final class FocusFireLib {

    public static final int MAX_FINISH_CHEESE = 16;
    public static final int RICH_BANK = 500;
    public static final int CARRIER_BANK = 80;
    public static final int BITE_DAMAGE = 10;

    private static MapLocation lastPublishedLoc = null;
    private static int lastLogRound = -10;

    private FocusFireLib() {}

    public static void reset() {
        lastPublishedLoc = null;
        lastLogRound = -10;
    }

    /** Carrier first, otherwise the lowest-HP enemy baby rat the king can see. */
    public static RobotInfo choose(RobotController rc, RobotInfo[] nearby) {
        if (rc == null || nearby == null) {
            return null;
        }
        RobotInfo best = null;
        int bestScore = Integer.MIN_VALUE;
        MapLocation king = rc.getLocation();
        for (int i = 0; i < nearby.length; i++) {
            RobotInfo r = nearby[i];
            if (r == null || r.getTeam() != rc.getTeam().opponent() || r.getType() != UnitType.BABY_RAT) {
                continue;
            }
            int score = 10000 - r.getHealth() * 10;
            if (r.getCarryingRobot() != null) {
                score += 50000;
            }
            score -= king.distanceSquaredTo(r.getLocation());
            if (score > bestScore) {
                bestScore = score;
                best = r;
            }
        }
        return best;
    }

    /**
     * Cheese to add to a bite that kills {@code hp} this turn, or 0 when a plain bite already
     * kills, the kill would cost more than {@value #MAX_FINISH_CHEESE}, or the bank is too low.
     * {@code carrierOnKing} allows the 80-cheese override.
     */
    public static int finishingCheese(int hp, int bank, boolean carrierOnKing) {
        int extra = hp - BITE_DAMAGE;
        if (extra <= 0) {
            return 0;
        }
        int cost = extra * extra;
        if (cost > MAX_FINISH_CHEESE) {
            return 0;
        }
        if (bank > RICH_BANK) {
            return cost;
        }
        if (carrierOnKing && bank >= CARRIER_BANK) {
            return cost;
        }
        return 0;
    }

    /** Publish {@code target} relative to the king, or clear it. */
    public static void publish(RobotController rc, MapLocation king, RobotInfo target)
            throws battlecode.common.GameActionException {
        publish(rc, null, king, target);
    }

    /** Publish {@code target} into shared array (and squeak its coordinates/HP if squeak is free). */
    public static void publish(RobotController rc, RatKing ratKing, MapLocation king, RobotInfo target)
            throws battlecode.common.GameActionException {
        MapLocation loc = target == null ? null : target.getLocation();
        SharedArrayLib.writeFocusTarget(rc, king, loc);
        if (loc != null) {
            int round = rc.getRoundNum();
            if (!loc.equals(lastPublishedLoc) || round - lastLogRound >= 10) {
                lastPublishedLoc = loc;
                lastLogRound = round;
                BotLog.log(
                        "Round " + round
                                + " | King T14 focus " + loc
                                + " hp=" + target.getHealth());
            }
            if (ratKing != null && ratKing.canSqueakThisTurn()
                    && SqueakLib.squeakFocusTarget(rc, loc, target.getHealth())) {
                ratKing.markSqueakedThisTurn();
            }
        } else {
            lastPublishedLoc = null;
        }
    }
}
