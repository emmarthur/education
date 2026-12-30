package ratatouillians.starvation_fix;

import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.baby_rat.BabyRatGeo;
import ratatouillians.rat_throw.ThrowBudget;
import ratatouillians.team.BotLog;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.SqueakLib;

/**
 * MineSpotter - lets fighters and collectors report cheese mines, not only the three explorers.
 *
 * In the benchmark the king knew no mine at the end of 11 of 42 matches and only one on 20 more,
 * and one mine does not feed a king. Every rat walks past tiles the explorers never see, so any
 * rat that sees a mine the king has not logged remembers it, walks to the king and squeaks it,
 * exactly as an explorer does. Only a king can write the shared list, so the squeak is the report.
 *
 * King hunters do not use this: they work around the enemy king, and the king walks to every
 * mine it logs, so a mine reported from there would pull our king toward the enemy.
 */
public final class MineSpotter {

    private MineSpotter() {
    }

    /** The mine is squeaked this many times, as the explorers do, in case the king misses one. */
    static final int SQUEAKS_PER_MINE = 3;

    /** Skip the scan when the turn has fewer bytecodes left than this. */
    static final int MIN_BYTECODES = 6000;

    /** A rat that cannot reach the king in this many rounds drops the report and goes back to work. */
    static final int GIVE_UP_ROUNDS = 60;

    private static MapLocation spotted;
    private static int spottedRound;
    private static int squeaksSent;
    /** The last mine tile seen that needs no report, so it is not looked up again every turn. */
    private static MapLocation settled;

    public static void reset() {
        spotted = null;
        spottedRound = 0;
        squeaksSent = 0;
        settled = null;
    }

    /** The mine this rat has seen and not finished reporting, or null. */
    public static MapLocation spotted() {
        return spotted;
    }

    /** One turn: notice a new mine among the sensed tiles, and squeak it once the king is in range. */
    public static void run(RobotController rc, MapInfo[] tiles, MapLocation kingLoc)
            throws GameActionException {
        if (!ThrowBudget.has(MIN_BYTECODES)) {
            return;
        }
        if (spotted == null) {
            look(rc, tiles);
        }
        if (spotted != null) {
            report(rc, kingLoc);
        }
    }

    /** Where to walk: the king while there is a mine to report, otherwise the rat's own target. */
    public static MapLocation steer(MapLocation ownTarget, MapLocation kingLoc) {
        return spotted != null && kingLoc != null ? kingLoc : ownTarget;
    }

    private static void look(RobotController rc, MapInfo[] tiles) throws GameActionException {
        for (MapInfo tile : tiles) {
            if (!tile.hasCheeseMine()) {
                continue;
            }
            MapLocation mine = tile.getMapLocation();
            if (mine.equals(settled)) {
                continue;
            }
            if (SharedArrayLib.containsMine(rc, mine)) {
                settled = mine;
                continue;
            }
            spotted = mine;
            spottedRound = rc.getRoundNum();
            squeaksSent = 0;
            BotLog.log("MINE_SPOTTED round=" + rc.getRoundNum() + " rat=" + rc.getID()
                    + " mine=" + mine);
            return;
        }
    }

    private static void report(RobotController rc, MapLocation kingLoc) throws GameActionException {
        if (SharedArrayLib.containsMine(rc, spotted)
                || rc.getRoundNum() - spottedRound > GIVE_UP_ROUNDS) {
            done();
            return;
        }
        if (kingLoc == null
                || rc.getLocation().distanceSquaredTo(kingLoc) > BabyRatGeo.AT_KING_DIST_SQ) {
            return;
        }
        if (SqueakLib.squeakLocation(rc, spotted)) {
            squeaksSent++;
            BotLog.log("MINE_REPORTED round=" + rc.getRoundNum() + " rat=" + rc.getID()
                    + " mine=" + spotted + " squeak=" + squeaksSent + "/" + SQUEAKS_PER_MINE);
        }
        if (squeaksSent >= SQUEAKS_PER_MINE) {
            done();
        }
    }

    private static void done() {
        settled = spotted;
        spotted = null;
        squeaksSent = 0;
    }
}
