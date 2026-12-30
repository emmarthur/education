package ratatouillians.upgrade;

import battlecode.common.*;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.cats.CatAvoid;
import ratatouillians.king.KingPolicy;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.SqueakLib;
import ratatouillians.team.BotLog;

/**
 * BabyRatUpgrade - 3x3 site search, squeak publish, and ring formation before a baby becomes rat king.
 */
public class BabyRatUpgrade {

    private static final int SITE_SCAN_INTERVAL = 4;
    /** A site's centre is at least 6 tiles from every king, so the two 3x3 bodies stay well apart. */
    private static final int MIN_KING_SEPARATION_SQ = 9;
    /** Rats look for a site only within 12 tiles of their king. */
    private static final int SITE_SEARCH_MAX_SQ = 36;
    static MapLocation upgradeSite = null;
    public static boolean isUpgradeCenterRat = false;
    private static int lastSiteScanRound = -SITE_SCAN_INTERVAL;
    /**
     * Rounds a published site stays open. Next to the king a ring fills within a few dozen
     * rounds or not at all, so a site that failed is dropped quickly and another one is tried.
     */
    public static final int SITE_TTL = 60;
    // Recruiting starts with a small call radius that grows slowly, and rats carrying any cheese
    // deliver it first. Every free rat in range answers: a king needs eight rats in one place,
    // and with a third of them opting out the ring never filled.
    private static final int RECRUIT_BASE_SQ = 64;
    private static final int RECRUIT_GROWTH_SQ = 4;
    private static final int RECRUIT_MAX_SQ = 400;
    static final int IGNORE_EVERY = 3;
    private static final int CENTER_BACKOFF = 100;
    private static final int CENTER_DIAG_PERIOD = 10;
    private static final int MAX_REPORT_TRIES = 10;
    private static int reportTries = 0;
    static int gatherStart = -1;
    static int ignoreSiteUntil = 0;

    static boolean siteWasPublished = false;
    public static int stagingStart = -1;
    private static int lastCenterDiag = -100;

    public static void resetUpgrade() {
        upgradeSite = null;
        isUpgradeCenterRat = false;
        reportTries = 0;
        gatherStart = -1;
        stagingStart = -1;
        siteWasPublished = false;
        ignoreSiteUntil = 0;
        lastSiteScanRound = -SITE_SCAN_INTERVAL;
        lastCenterDiag = -100;
        BabyRatUpgradeFormation.reset();
    }

    /** True while this rat is the centre rat of a formation or on its way to join one. */
    public static boolean inFormation() {
        return isUpgradeCenterRat || gatherStart >= 0;
    }

    /** Every way a rat can give up on an upgrade ends here, so the match log shows why. */
    static void logAbort(RobotController rc, String why) {
        BotLog.log("[upgrade] rat " + rc.getID() + " round " + rc.getRoundNum()
                + (isUpgradeCenterRat ? " (center)" : "") + " leaves site " + upgradeSite + ": " + why);
    }

    public static boolean run(RobotController rc, MapInfo[] tiles, RobotInfo[] robots,
                                          boolean fighterRole) throws GameActionException {
        if (RobotPlayer.trackBytecodes && Clock.getBytecodesLeft() < 14000) {
            BabyRat.bytecodePhase = "upgrade budget defer";
            return false;
        }
        BabyRat.bytecodePhase = "upgrade policy";
        if (!policyAllows(rc)) {
            return false;
        }
        BabyRat.bytecodePhase = "upgrade site lookup";
        MapLocation pub = SharedArrayLib.readUpgradeSite(rc, SITE_TTL);
        if (isUpgradeCenterRat && upgradeSite != null) {
            return runAsCenterRat(rc, robots, pub);
        }
        if (pub == null) {
            BabyRat.bytecodePhase = "upgrade site scan";
            return scanForNewSite(rc, tiles, robots);
        }
        BabyRat.bytecodePhase = "upgrade site join";
        return joinPublishedSite(rc, robots, pub, fighterRole);
    }

    private static boolean policyAllows(RobotController rc) throws GameActionException {
        boolean inFormation = isUpgradeCenterRat || gatherStart >= 0;
        boolean allowed = inFormation ? KingPolicy.mayContinueFormation(rc) : KingPolicy.mayFormKing(rc);
        if (allowed) {
            return true;
        }
            if (inFormation) {
                logAbort(rc, "not allowed any more (" + KingPolicy.whyNotAllowed(rc) + ")");
            }
            resetUpgrade();
            return false;
        }

    private static boolean runAsCenterRat(RobotController rc, RobotInfo[] robots, MapLocation pub)
            throws GameActionException {
        BabyRat.bytecodePhase = "upgrade center validation";
        if (pub != null && !pub.equals(upgradeSite)) {
            logAbort(rc, "another site was published: " + pub);
            resetUpgrade();
            return false;
        }
        if (!syncPublishedState(rc, pub)) {
            return false;
        }
        String abort = validateCenterSite(rc, robots);
        if (abort == null && CatAvoid.riskAt(upgradeSite) >= BabyRatUpgradeFormation.SITE_CAT_RISK) {
            abort = "a cat is near";
        }
        if (abort != null) {
            logAbort(rc, "site no longer valid: " + abort);
            ignoreSiteUntil = rc.getRoundNum() + CENTER_BACKOFF;
            resetUpgrade();
            return false;
        }
        rc.setIndicatorDot(upgradeSite, 0, 255, 100);
        BabyRat.bytecodePhase = "upgrade center movement";
        MapLocation me = rc.getLocation();
        if (!siteWasPublished) {
            return reportSiteToKing(rc, me);
        }
        if (!me.equals(upgradeSite)) {
            return walkToCenterOrGather(rc, robots, me);
        }
        return waitOnCenter(rc, robots);
    }

    private static boolean syncPublishedState(RobotController rc, MapLocation pub) {
            if (pub != null && !pub.equals(upgradeSite)) {
                logAbort(rc, "another site was published: " + pub);
                resetUpgrade();
                return false;
            }
            if (upgradeSite.equals(pub)) {
                siteWasPublished = true;
            return true;
        }
        if (!siteWasPublished && reportTries < MAX_REPORT_TRIES) {
            return true;
        }
                logAbort(rc, siteWasPublished ? "site expired before the ring filled"
                        : "king never published the site");
                ignoreSiteUntil = rc.getRoundNum() + CENTER_BACKOFF;
                resetUpgrade();
                return false;
            }

    private static String validateCenterSite(RobotController rc, RobotInfo[] robots) throws GameActionException {
        return UpgradeSite.siteProblem(rc, upgradeSite, robots);
    }

    private static boolean reportSiteToKing(RobotController rc, MapLocation me) throws GameActionException {
        if (BabyRat.kingLoc == null) {
                    return false;
                }
        if (me.distanceSquaredTo(BabyRat.kingLoc) <= BabyRat.AT_KING_DIST_SQ) {
                    rc.setIndicatorString("reporting upgrade site " + upgradeSite);
                    SqueakLib.squeakUpgradeSite(rc, upgradeSite);
                    reportTries++;
                } else {
                    rc.setIndicatorString("returning to king to report site");
            BabyRat.moveToward(rc, BabyRat.kingLoc);
                }
                return true;
            }

    private static boolean walkToCenterOrGather(RobotController rc, RobotInfo[] robots, MapLocation me)
            throws GameActionException {
                if (rc.canSenseLocation(upgradeSite) && rc.canSenseRobotAtLocation(upgradeSite)) {
            isUpgradeCenterRat = false;
                    gatherStart = rc.getRoundNum();
            return BabyRatUpgradeFormation.gatherAtRingTile(rc, upgradeSite, robots);
                }
                rc.setIndicatorString("moving to 3x3 upgrade center " + upgradeSite);
        BabyRat.moveToward(rc, upgradeSite);
                return true;
            }

    private static boolean waitOnCenter(RobotController rc, RobotInfo[] robots) throws GameActionException {
            rc.setIndicatorString("at 3x3 upgrade center, waiting for rats");
            SqueakLib.squeakUpgradeSite(rc, upgradeSite);
            if (rc.getRoundNum() - lastCenterDiag >= CENTER_DIAG_PERIOD) {
                lastCenterDiag = rc.getRoundNum();
            logCenterDiagnostics(rc, robots);
        }
        return true;
    }

    private static void logCenterDiagnostics(RobotController rc, RobotInfo[] robots) {
                int onRing = 0;
                for (MapLocation t : UpgradeSite.squareTiles(upgradeSite)) {
            if (t.equals(upgradeSite)) {
                continue;
            }
                    for (RobotInfo r : robots) {
                        if (r.getTeam() == rc.getTeam() && r.getType() != UnitType.RAT_KING
                                && r.getLocation().equals(t)) {
                            onRing++;
                            break;
                        }
                    }
                }
                BotLog.log("[upgrade] center " + upgradeSite + " round " + rc.getRoundNum()
                        + ": rats on ring=" + onRing + ", cheese=" + rc.getGlobalCheese()
                        + ", canBecomeRatKing=" + rc.canBecomeRatKing());
        }

    private static boolean scanForNewSite(RobotController rc, MapInfo[] tiles, RobotInfo[] robots)
            throws GameActionException {
            if (gatherStart >= 0) {
                logAbort(rc, "site expired before the ring filled");
            }
            upgradeSite = null;
            gatherStart = -1;
            stagingStart = -1;
        if (!maySearchForSite(rc) || rc.getRoundNum() < ignoreSiteUntil
                || rc.getRoundNum() - lastSiteScanRound < SITE_SCAN_INTERVAL) {
            return false;
        }
                lastSiteScanRound = rc.getRoundNum();
                MapLocation candidate = UpgradeSite.findSite(rc, tiles, robots, rc.getLocation());
        if (UpgradeSite.lastScanAborted) {
            lastSiteScanRound = rc.getRoundNum() - SITE_SCAN_INTERVAL;
            return false;
        }
        if (candidate == null || !siteAllowed(rc, candidate) || CatAvoid.riskAt(candidate) > 0) {
            return false;
        }
                    upgradeSite = candidate;
                    isUpgradeCenterRat = true;
                    reportTries = 0;
                    siteWasPublished = false;
                    BotLog.log("Explorer " + rc.getID() + " found 3x3 upgrade area at " + upgradeSite);
                    return true;
        }

    /**
     * A new king is formed on open ground a short walk from an existing king, by a rat that is
     * on its way out with nothing to deliver. Sites used to be picked by the explorers wherever
     * they happened to be, often behind dirt or walls: in the match logs the rats that were
     * called then walked around the site for the full 150 rounds without one reaching the ring,
     * and no king was ever formed. Next to the king the ground is known to be walkable (every
     * rat crosses it on each delivery) and seven rats are never far away.
     */
    static boolean maySearchForSite(RobotController rc) {
        if (BabyRat.kingLoc == null || rc.getRawCheese() > 0) {
            return false;
        }
        int d = rc.getLocation().distanceSquaredTo(BabyRat.kingLoc);
        return d <= SITE_SEARCH_MAX_SQ;
    }

    private static boolean joinPublishedSite(RobotController rc, RobotInfo[] robots, MapLocation pub,
            boolean fighterRole) throws GameActionException {
        BabyRat.bytecodePhase = "upgrade site joining";
        boolean joined = gatherStart >= 0;
        MapLocation me = rc.getLocation();
        if (!joined && (rc.getRoundNum() < ignoreSiteUntil
                || me.distanceSquaredTo(pub) > recruitRadiusSq(rc)
                || rc.getRawCheese() > 0)) {
            return false;
        }
        if (!joined) {
            gatherStart = rc.getRoundNum();
        }
        upgradeSite = pub;
        return BabyRatUpgradeFormation.gatherAtRingTile(rc, pub, robots);
    }

    /** True for the rats (every IGNORE_EVERY-th id) that never answer an upgrade call. */
    static boolean ignoresUpgrades(int robotId) {
        return Math.floorMod(robotId, IGNORE_EVERY) == 0;
    }

    private static int recruitRadiusSq(RobotController rc) throws GameActionException {
        int age = Math.max(0, SharedArrayLib.upgradeSiteAge(rc));
        return Math.min(RECRUIT_MAX_SQ, RECRUIT_BASE_SQ + RECRUIT_GROWTH_SQ * age);
    }

    public static MapLocation pickSiteNear(RobotController rc) throws GameActionException {
        MapLocation[] free = SharedArrayLib.unclaimedMines(rc, SharedArrayLib.NO_SLOT);
        if (free.length > 0 && BabyRat.kingLoc != null) {
            MapLocation best = free[0];
            for (MapLocation m : free) {
                if (m.distanceSquaredTo(BabyRat.kingLoc) < best.distanceSquaredTo(BabyRat.kingLoc)) {
                    best = m;
                }
            }
            return best;
        }
        return pickSidePreference(rc, BabyRat.kingLoc);
    }

    public static boolean siteAllowed(RobotController rc, MapLocation candidate) throws GameActionException {
        for (MapLocation k : SharedArrayLib.liveKingLocations(rc)) {
            if (candidate.distanceSquaredTo(k) < MIN_KING_SEPARATION_SQ) {
                return false;
            }
        }
        return true;
    }

    public static MapLocation pickSidePreference(RobotController rc, MapLocation existingKing) {
        int w = rc.getMapWidth();
        int h = rc.getMapHeight();
        if (existingKing == null) {
            return new MapLocation(4, h / 2);
        }
        int targetX = (existingKing.x < w / 2) ? w - 5 : 4;
        int targetY = (existingKing.y < h / 2) ? h - 5 : 4;
        return new MapLocation(targetX, targetY);
    }

    /**
     * Any rat of a formation that stands on the site's centre with the ring full becomes the
     * king. It used to be only the rat that found the site: when another rat ended up on the
     * centre tile, the full ring waited around it until the site expired.
     */
    public static boolean tryCrownAtCenter(RobotController rc) throws GameActionException {
        if (upgradeSite != null
                && rc.getLocation().equals(upgradeSite) && rc.canBecomeRatKing()) {
            BotLog.log("[upgrade] rat " + rc.getID() + " round " + rc.getRoundNum()
                    + " becomes a rat king at " + upgradeSite);
            rc.becomeRatKing();
            return true;
        }
        return false;
    }
}
