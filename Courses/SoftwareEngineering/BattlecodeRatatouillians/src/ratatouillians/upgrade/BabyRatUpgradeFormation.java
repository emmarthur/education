package ratatouillians.upgrade;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

import ratatouillians.baby_rat.BabyRat;
import ratatouillians.cats.CatAvoid;
import ratatouillians.team.SqueakLib;
import ratatouillians.team.BotLog;

/** Ring staging / orbit / center takeover for king upgrade formation. */
public final class BabyRatUpgradeFormation {

    private static final int GATHER_SLOTS = 7;
    private static final int CENTER_TAKEOVER_ROUNDS = 5;
    private static final int IGNORE_SITE_ROUNDS = BabyRatUpgrade.SITE_TTL;
    private static final int FORMATION_MEMORY = 4;
    private static final int CENTER_MEMORY = 10;

    private static final int[][] OUTER = {
            {-2, -2}, {-1, -2}, {0, -2}, {1, -2}, {2, -2}, {2, -1}, {2, 0}, {2, 1},
            {2, 2}, {1, 2}, {0, 2}, {-1, 2}, {-2, 2}, {-2, 1}, {-2, 0}, {-2, -1},
    };

    private static MapLocation formationSite = null;
    private static final int[] ringLastTaken = new int[9];
    private static final boolean[] ringBlocked = new boolean[9];
    private static int centerLastSeen = -100;
    private static int orbitDir = 1;
    private static final int JOIN_DIAG_PERIOD = 10;
    private static int lastJoinDiag = -JOIN_DIAG_PERIOD;
    /** Turns in a row a joining rat lets a cat keep it from the site before it gives up. */
    private static final int CAT_PATIENCE = 60;
    private static int catTurns = 0;
    /** A site whose centre carries at least this much cat risk cannot be filled. */
    static final int SITE_CAT_RISK = 30;
    /** Within this many tiles of its ring tile a rat walks straight in, past the cat detours. */
    private static final int DIRECT_RANGE = 4;
    /** ... unless the next tile is this dangerous. */
    private static final int DIRECT_MAX_RISK = 60;

    /**
     * Walks to a tile of the formation. Far away the normal pathfinding is used; for the last
     * few tiles the rat steps straight at it, because the cat detours of the normal movement
     * kept joiners circling three to six tiles out until the site expired.
     */
    private static void closeIn(RobotController rc, MapLocation me, MapLocation target)
            throws GameActionException {
        Direction d = me.directionTo(target);
        if (cheb(me, target) <= DIRECT_RANGE && rc.isMovementReady() && d != Direction.CENTER
                && CatAvoid.riskAt(me.add(d)) < DIRECT_MAX_RISK && stepInDirection(rc, d)) {
            return;
        }
        BabyRat.moveToward(rc, target);
    }

    private BabyRatUpgradeFormation() {
    }

    public static void reset() {
        lastJoinDiag = -JOIN_DIAG_PERIOD;
        catTurns = 0;
        formationSite = null;
        java.util.Arrays.fill(ringLastTaken, -100);
        java.util.Arrays.fill(ringBlocked, false);
        centerLastSeen = -100;
        orbitDir = 1;
    }

    public static boolean gatherAtRingTile(RobotController rc, MapLocation center, RobotInfo[] robots)
            throws GameActionException {
        MapLocation me = rc.getLocation();
        MapLocation[] square = UpgradeSite.squareTiles(center);
        int round = rc.getRoundNum();
        refreshFormation(rc, center, square);
        if (holdingRingTile(rc, me, square)) {
            return true;
        }
        int myCheb = cheb(me, center);
        // A cat at the site turns every rat away a few tiles out (CatAvoid), so the ring can
        // never fill there: give up on this site instead of circling it until it expires.
        if (CatAvoid.riskAt(center) < SITE_CAT_RISK) {
            catTurns = 0;
        } else if (++catTurns >= CAT_PATIENCE) {
            catTurns = 0;
            standDown(rc, "a cat is in the way");
            return false;
        }
        int committed = countCommittedAllies(rc, robots, center);
        if (myCheb > 2 && committed >= GATHER_SLOTS) {
            standDown(rc, "enough rats are already at the site (" + committed + ")");
            return false;
        }
        boolean centerTaken = round - centerLastSeen <= CENTER_MEMORY;
        logJoiner(rc, center, me, myCheb, committed, centerTaken, round);
        if (!centerTaken) {
            return stageUntilCenter(rc, robots, center, me, myCheb, round);
        }
        BabyRatUpgrade.stagingStart = -1;
        if (myCheb > 2) {
            return approachOpenRingTile(rc, me, square, round);
        }
        return enterOrOrbitRing(rc, center, me, square, round);
    }

    /** Every JOIN_DIAG_PERIOD rounds, where a rat on its way to a formation is and what it knows. */
    private static void logJoiner(RobotController rc, MapLocation center, MapLocation me, int myCheb,
            int committed, boolean centerTaken, int round) {
        if (round - lastJoinDiag < JOIN_DIAG_PERIOD) {
            return;
        }
        lastJoinDiag = round;
        BotLog.log("[upgrade] joiner " + rc.getID() + " round " + round + " at " + me + " site "
                + center + " cheb=" + myCheb + " committed=" + committed + " centerTaken="
                + centerTaken + " moveReady=" + rc.isMovementReady() + " facing=" + rc.getDirection());
    }

    static void standDown(RobotController rc, String why) {
        BabyRatUpgrade.logAbort(rc, why);
        BabyRatUpgrade.ignoreSiteUntil = rc.getRoundNum() + IGNORE_SITE_ROUNDS;
        BabyRatUpgrade.gatherStart = -1;
        BabyRatUpgrade.stagingStart = -1;
        BabyRatUpgrade.upgradeSite = null;
        BabyRat.Nav.reset();
    }

    private static void refreshFormation(RobotController rc, MapLocation center, MapLocation[] square)
            throws GameActionException {
        int round = rc.getRoundNum();
        resetFormationMemoryIfNeeded(center);
        updateRingTiles(rc, square, round);
        updateCenterPresence(rc, center, round);
    }

    private static void resetFormationMemoryIfNeeded(MapLocation center) {
        if (center.equals(formationSite)) {
            return;
        }
        formationSite = center;
        java.util.Arrays.fill(ringLastTaken, -100);
        java.util.Arrays.fill(ringBlocked, false);
        centerLastSeen = -100;
        orbitDir = 1;
    }

    private static void updateRingTiles(RobotController rc, MapLocation[] square, int round)
            throws GameActionException {
        for (int i = 1; i < 9; i++) {
            MapLocation t = square[i];
            if (!rc.onTheMap(t)) {
                ringBlocked[i] = true;
                continue;
            }
            if (!rc.canSenseLocation(t)) {
                continue;
            }
            ringBlocked[i] = !rc.sensePassability(t);
            ringLastTaken[i] = rc.canSenseRobotAtLocation(t) ? round : -100;
        }
    }

    private static void updateCenterPresence(RobotController rc, MapLocation center, int round)
            throws GameActionException {
        if (rc.canSenseLocation(center) && rc.canSenseRobotAtLocation(center)) {
            centerLastSeen = round;
            return;
        }
        MapLocation heard = SqueakLib.receiveUpgradeSite(rc);
        if (heard != null && heard.equals(center)) {
            centerLastSeen = round;
        }
    }

    private static boolean ringTileFree(int i, int round) {
        return !ringBlocked[i] && round - ringLastTaken[i] > FORMATION_MEMORY;
    }

    static int cheb(MapLocation a, MapLocation b) {
        return Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y));
    }

    private static boolean stepInDirection(RobotController rc, Direction d) throws GameActionException {
        if (d == null || d == Direction.CENTER) {
            return false;
        }
        if (rc.getDirection() != d && rc.canTurn(d)) {
            rc.turn(d);
        }
        if (rc.canMove(d)) {
            rc.move(d);
            return true;
        }
        return false;
    }

    private static boolean outerHasFreeRingTile(MapLocation outer, MapLocation[] square, int round) {
        for (int i = 1; i < 9; i++) {
            if (ringTileFree(i, round) && cheb(outer, square[i]) <= 1) {
                return true;
            }
        }
        return false;
    }

    private static boolean holdingRingTile(RobotController rc, MapLocation me, MapLocation[] square) {
        for (int i = 1; i < 9; i++) {
            if (me.equals(square[i])) {
                rc.setIndicatorString("holding 3x3 ring tile for king upgrade");
                return true;
            }
        }
        return false;
    }

    private static int countCommittedAllies(RobotController rc, RobotInfo[] robots, MapLocation center) {
        int committed = 0;
        for (RobotInfo r : robots) {
            if (r.getTeam() != rc.getTeam() || r.getType() == UnitType.RAT_KING
                    || r.getID() == rc.getID() || r.getLocation().equals(center)) {
                continue;
            }
            if (cheb(r.getLocation(), center) <= 2) {
                committed++;
            }
        }
        return committed;
    }

    private static boolean stageUntilCenter(RobotController rc, RobotInfo[] robots, MapLocation center,
            MapLocation me, int myCheb, int round) throws GameActionException {
        if (myCheb <= 2) {
            if (BabyRatUpgrade.stagingStart < 0) {
                BabyRatUpgrade.stagingStart = round;
            }
            // The rat that found the site often never makes it back (a cat, a fight, a delivery),
            // so the first joiner to see the centre empty takes it; the lowest id goes at once
            // and anyone else after a short wait, so the ring is not left waiting.
            boolean myTurn = lowestIdNearby(rc, robots, center)
                    || round - BabyRatUpgrade.stagingStart > CENTER_TAKEOVER_ROUNDS;
            if (myTurn
                    && rc.canSenseLocation(center) && rc.sensePassability(center)
                    && !rc.canSenseRobotAtLocation(center)) {
                BabyRatUpgrade.isUpgradeCenterRat = true;
                BabyRatUpgrade.siteWasPublished = true;
                BabyRatUpgrade.upgradeSite = center;
                BotLog.log("[upgrade] rat " + rc.getID() + " round " + round
                        + " takes over the center " + center + " (no center rat arrived)");
                closeIn(rc, me, center);
                return true;
            }
            rc.setIndicatorString("staging near upgrade site");
            return true;
        }
        closeIn(rc, me, center);
        return true;
    }

    private static boolean approachOpenRingTile(RobotController rc, MapLocation me, MapLocation[] square, int round)
            throws GameActionException {
        MapLocation target = nearestFreeRing(me, square, round);
        if (target == null) {
            standDown(rc, "every ring tile is taken or blocked");
            return false;
        }
        rc.setIndicatorString("gathering at 3x3 upgrade tile " + target);
        closeIn(rc, me, target);
        return true;
    }

    private static MapLocation nearestFreeRing(MapLocation me, MapLocation[] square, int round) {
        MapLocation target = null;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 1; i < 9; i++) {
            if (!ringTileFree(i, round)) {
                continue;
            }
            int d = me.distanceSquaredTo(square[i]);
            if (d < bestDist) {
                bestDist = d;
                target = square[i];
            }
        }
        return target;
    }

    private static boolean enterOrOrbitRing(RobotController rc, MapLocation center, MapLocation me,
            MapLocation[] square, int round) throws GameActionException {
        MapLocation entry = adjacentFreeRing(me, square, round);
        if (entry != null && stepInDirection(rc, me.directionTo(entry))) {
            rc.setIndicatorString("entering ring tile " + entry);
            return true;
        }
        int idx = outerRingIndex(me, center);
        if (idx < 0) {
            BabyRat.moveToward(rc, center);
            return true;
        }
        return orbitToOpenRing(rc, center, me, square, round, idx);
    }

    private static MapLocation adjacentFreeRing(MapLocation me, MapLocation[] square, int round) {
        MapLocation entry = null;
        int entryDist = Integer.MAX_VALUE;
        for (int i = 1; i < 9; i++) {
            if (!ringTileFree(i, round) || cheb(me, square[i]) > 1) {
                continue;
            }
            int d = me.distanceSquaredTo(square[i]);
            if (d < entryDist) {
                entryDist = d;
                entry = square[i];
            }
        }
        return entry;
    }

    private static int outerRingIndex(MapLocation me, MapLocation center) {
        for (int k = 0; k < OUTER.length; k++) {
            if (me.x == center.x + OUTER[k][0] && me.y == center.y + OUTER[k][1]) {
                return k;
            }
        }
        return -1;
    }

    private static boolean orbitToOpenRing(RobotController rc, MapLocation center, MapLocation me,
            MapLocation[] square, int round, int idx) throws GameActionException {
        int dir = pickOrbitDirection(idx, center, square, round);
        if (dir == 0) {
            standDown(rc, "no open ring tile anywhere on the ring");
            return false;
        }
        for (int sign : new int[] {dir, -dir}) {
            int j = Math.floorMod(idx + sign, OUTER.length);
            MapLocation next = center.translate(OUTER[j][0], OUTER[j][1]);
            if (stepInDirection(rc, me.directionTo(next))) {
                orbitDir = sign;
                rc.setIndicatorString("circling the ring to find an open spot");
                return true;
            }
        }
        rc.setIndicatorString("waiting for the ring to clear");
        return true;
    }

    private static int pickOrbitDirection(int idx, MapLocation center, MapLocation[] square, int round) {
        for (int steps = 1; steps <= OUTER.length / 2; steps++) {
            for (int sign : new int[] {orbitDir, -orbitDir}) {
                int j = Math.floorMod(idx + sign * steps, OUTER.length);
                MapLocation o = center.translate(OUTER[j][0], OUTER[j][1]);
                if (outerHasFreeRingTile(o, square, round)) {
                    return sign;
                }
            }
        }
        return 0;
    }

    private static boolean lowestIdNearby(RobotController rc, RobotInfo[] robots, MapLocation center) {
        for (RobotInfo r : robots) {
            if (r.getTeam() != rc.getTeam() || r.getType() == UnitType.RAT_KING) {
                continue;
            }
            if (cheb(r.getLocation(), center) <= 2 && r.getID() < rc.getID()) {
                return false;
            }
        }
        return true;
    }
}
