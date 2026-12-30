package ratatouillians.rat_king_defense;

import ratatouillians.*;
import ratatouillians.team.BotLog;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

/**
 * ThreatLib (T1) - spots and classifies danger around the Rat King at the start of every turn.
 *
 * <p>Exposes both a headline {@link ThreatLevel} and an unmasked {@link ThreatSummary} so
 * downstream survival behaviors can see overlapping cat, thrower, and rat-swarm threats
 * simultaneously instead of having lower-priority threats hidden.
 */
public final class ThreatLib {

    /** Squared distance for ~4 tiles around the king's center (4^2 = 16). */
    public static final int NEAR_RAT_DIST_SQ = 16;

    /** Squared distance for 8-tile max throw reach around the king's center (8^2 = 64). */
    public static final int THROW_DANGER_DIST_SQ = 64;

    /** Rounds between reminder logs while an unchanged threat persists at constant HP. */
    public static final int LOG_REMINDER_INTERVAL = 10;

    private static final int CAT_VISION_RADIUS_SQ = UnitType.CAT.getVisionRadiusSquared();
    private static final int CAT_VISION_ANGLE = UnitType.CAT.getVisionAngle();

    /** Headline danger classifications around the Rat King. */
    public enum ThreatLevel {
        SAFE,
        ONE_OR_TWO_RATS,
        THROW_DANGER,
        RAT_SWARM,
        CAT_DANGER
    }

    /** Full unmasked threat snapshot around the Rat King for a single turn. */
    public static final class ThreatSummary {
        public static final ThreatSummary NONE =
                new ThreatSummary(
                        ThreatLevel.SAFE,
                        false,
                        false,
                        false,
                        false,
                        0,
                        0,
                        0,
                        null,
                        null,
                        null);

        public final ThreatLevel level;
        public final boolean hasThrowDanger;
        public final boolean hasCatDanger;
        public final boolean hasSwarm;
        public final boolean hasCloseRats;
        public final int nearEnemyRatCount;
        public final int carrierCount;
        public final int threateningCatCount;
        public final RobotInfo nearestCarrier;
        public final RobotInfo nearestThreateningCat;
        public final RobotInfo nearestEnemy;

        private ThreatSummary(
                ThreatLevel level,
                boolean hasThrowDanger,
                boolean hasCatDanger,
                boolean hasSwarm,
                boolean hasCloseRats,
                int nearEnemyRatCount,
                int carrierCount,
                int threateningCatCount,
                RobotInfo nearestCarrier,
                RobotInfo nearestThreateningCat,
                RobotInfo nearestEnemy) {
            this.level = level;
            this.hasThrowDanger = hasThrowDanger;
            this.hasCatDanger = hasCatDanger;
            this.hasSwarm = hasSwarm;
            this.hasCloseRats = hasCloseRats;
            this.nearEnemyRatCount = nearEnemyRatCount;
            this.carrierCount = carrierCount;
            this.threateningCatCount = threateningCatCount;
            this.nearestCarrier = nearestCarrier;
            this.nearestThreateningCat = nearestThreateningCat;
            this.nearestEnemy = nearestEnemy;
        }
    }

    private static int lastKingHp = -1;
    private static ThreatLevel currentThreat = ThreatLevel.SAFE;
    private static ThreatSummary currentSummary = ThreatSummary.NONE;

    private ThreatLib() {}

    /** Reset tracked per-king threat state (used by unit tests). */
    public static void reset() {
        lastKingHp = -1;
        currentThreat = ThreatLevel.SAFE;
        currentSummary = ThreatSummary.NONE;
    }

    /** Most recent threat classification recorded by {@link #assessKingThreat(RobotController)}. */
    public static ThreatLevel getCurrentThreat() {
        return currentThreat;
    }

    /** Most recent unmasked threat summary recorded by {@link #assessKingThreatSummary}. */
    public static ThreatSummary getCurrentSummary() {
        return currentSummary;
    }

    /** King HP observed on the previous assessed turn, or -1 before the first turn. */
    public static int getLastKingHp() {
        return lastKingHp;
    }

    /**
     * True if {@code robot} is an enemy within 8 tiles currently holding a rat
     * ({@code getCarryingRobot() != null}).
     */
    public static boolean isThrowCarrierInRange(
            MapLocation kingLoc, Team enemyTeam, RobotInfo robot) {
        if (kingLoc == null || enemyTeam == null || robot == null) {
            return false;
        }
        return robot.getTeam() == enemyTeam
                && robot.getCarryingRobot() != null
                && kingLoc.distanceSquaredTo(robot.getLocation()) <= THROW_DANGER_DIST_SQ;
    }

    /**
     * True if {@code cat} is a cat whose vision cone covers any tile of the king's 3x3 body
     * or that is facing toward the king (within 45 degrees of the direction to the king).
     */
    public static boolean isCatThreateningKing(MapLocation kingLoc, RobotInfo cat) {
        if (kingLoc == null || cat == null || cat.getType() != UnitType.CAT) {
            return false;
        }
        MapLocation catLoc = cat.getLocation();
        Direction catDir = cat.getDirection();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                MapLocation kingTile = kingLoc.translate(dx, dy);
                if (catLoc.isWithinDistanceSquared(
                        kingTile, CAT_VISION_RADIUS_SQ, catDir, CAT_VISION_ANGLE, true)) {
                    return true;
                }
            }
        }

        if (catDir == null || catDir == Direction.CENTER) {
            return false;
        }
        Direction toKing = catLoc.directionTo(kingLoc);
        return catDir == toKing
                || catDir == toKing.rotateLeft()
                || catDir == toKing.rotateRight();
    }

    private static final class ScanAccum {
        boolean anyEnemyNear;
        int nearEnemyBabyRats;
        int carrierCount;
        int threateningCatCount;
        RobotInfo nearestCarrier;
        int nearestCarrierDistSq = Integer.MAX_VALUE;
        RobotInfo nearestCat;
        int nearestCatDistSq = Integer.MAX_VALUE;
        RobotInfo nearestEnemy;
        int nearestEnemyDistSq = Integer.MAX_VALUE;
    }

    /**
     * Builds a complete unmasked {@link ThreatSummary} for the threats around {@code kingLoc}.
     */
    public static ThreatSummary summarize(
            MapLocation kingLoc,
            Team myTeam,
            RobotInfo[] nearbyRobots,
            int currentHp,
            int lastHp) {
        if (kingLoc == null || myTeam == null || nearbyRobots == null) {
            return ThreatSummary.NONE;
        }

        Team enemyTeam = myTeam.opponent();
        ScanAccum acc = new ScanAccum();
        for (RobotInfo r : nearbyRobots) {
            if (r != null) {
                scanRobot(kingLoc, enemyTeam, r, acc);
            }
        }

        boolean hasThrowDanger = acc.carrierCount > 0;
        boolean hasCatDanger = acc.threateningCatCount > 0;
        boolean kingLostHp = lastHp >= 0 && currentHp < lastHp;
        boolean hasSwarm = acc.nearEnemyBabyRats >= 3 || (kingLostHp && acc.anyEnemyNear);
        boolean hasCloseRats = acc.nearEnemyBabyRats >= 1;
        ThreatLevel level = headlineLevel(hasThrowDanger, hasCatDanger, hasSwarm, hasCloseRats);

        return new ThreatSummary(
                level,
                hasThrowDanger,
                hasCatDanger,
                hasSwarm,
                hasCloseRats,
                acc.nearEnemyBabyRats,
                acc.carrierCount,
                acc.threateningCatCount,
                acc.nearestCarrier,
                acc.nearestCat,
                acc.nearestEnemy);
    }

    private static void scanRobot(
            MapLocation kingLoc, Team enemyTeam, RobotInfo r, ScanAccum acc) {
        int distSq = kingLoc.distanceSquaredTo(r.getLocation());
        if (r.getType() == UnitType.CAT) {
            recordCat(kingLoc, r, distSq, acc);
            return;
        }
        if (r.getTeam() != enemyTeam) {
            return;
        }
        recordEnemy(r, distSq, acc);
    }

    private static void recordCat(
            MapLocation kingLoc, RobotInfo cat, int distSq, ScanAccum acc) {
        if (!isCatThreateningKing(kingLoc, cat)) {
            return;
        }
        acc.threateningCatCount++;
        if (distSq < acc.nearestCatDistSq) {
            acc.nearestCatDistSq = distSq;
            acc.nearestCat = cat;
        }
    }

    private static void recordEnemy(RobotInfo r, int distSq, ScanAccum acc) {
        if (distSq < acc.nearestEnemyDistSq) {
            acc.nearestEnemyDistSq = distSq;
            acc.nearestEnemy = r;
        }
        if (distSq <= THROW_DANGER_DIST_SQ) {
            acc.anyEnemyNear = true;
            recordCarrier(r, distSq, acc);
        }
        if (r.getType() == UnitType.BABY_RAT && distSq <= NEAR_RAT_DIST_SQ) {
            acc.nearEnemyBabyRats++;
        }
    }

    private static void recordCarrier(RobotInfo r, int distSq, ScanAccum acc) {
        if (r.getCarryingRobot() == null) {
            return;
        }
        acc.carrierCount++;
        if (distSq < acc.nearestCarrierDistSq) {
            acc.nearestCarrierDistSq = distSq;
            acc.nearestCarrier = r;
        }
    }

    private static ThreatLevel headlineLevel(
            boolean hasThrowDanger, boolean hasCatDanger, boolean hasSwarm, boolean hasCloseRats) {
        if (hasThrowDanger) {
            return ThreatLevel.THROW_DANGER;
        }
        if (hasCatDanger) {
            return ThreatLevel.CAT_DANGER;
        }
        if (hasSwarm) {
            return ThreatLevel.RAT_SWARM;
        }
        return hasCloseRats ? ThreatLevel.ONE_OR_TWO_RATS : ThreatLevel.SAFE;
    }

    /**
     * Pure classifier for T1 headline threat labels around {@code kingLoc}.
     */
    public static ThreatLevel classify(
            MapLocation kingLoc,
            Team myTeam,
            RobotInfo[] nearbyRobots,
            int currentHp,
            int lastHp) {
        return summarize(kingLoc, myTeam, nearbyRobots, currentHp, lastHp).level;
    }

    /**
     * Runs at the start of every king turn (regardless of cheese or dirt), updates HP-loss
     * tracking, and returns the headline {@link ThreatLevel}.
     */
    public static ThreatLevel assessKingThreat(RobotController rc) throws GameActionException {
        return assessKingThreat(rc, rc.senseNearbyRobots());
    }

    /**
     * Same as {@link #assessKingThreat(RobotController)} using an already-sensed robot list.
     */
    public static ThreatLevel assessKingThreat(RobotController rc, RobotInfo[] nearby) {
        return assessKingThreatSummary(rc, nearby).level;
    }

    /**
     * Assesses danger around the king, updates tracked state, and logs transitions, HP drops,
     * and periodic reminders (including overlapping threat flags) whenever non-SAFE.
     */
    public static ThreatSummary assessKingThreatSummary(
            RobotController rc, RobotInfo[] nearby) {
        MapLocation kingLoc = rc.getLocation();
        int hp = rc.getHealth();
        int prevHp = lastKingHp;
        ThreatLevel prevLevel = currentThreat;

        ThreatSummary summary = summarize(kingLoc, rc.getTeam(), nearby, hp, prevHp);
        lastKingHp = hp;
        currentThreat = summary.level;
        currentSummary = summary;

        if (summary.level != ThreatLevel.SAFE) {
            boolean transition = summary.level != prevLevel;
            boolean hpDropped = prevHp >= 0 && hp < prevHp;
            int round = rc.getRoundNum();
            if (transition || hpDropped || round % LOG_REMINDER_INTERVAL == 0) {
                BotLog.log(
                        "Round " + round
                                + " | King threat: " + summary.level
                                + formatOverlapTags(summary)
                                + " | at " + kingLoc
                                + " | hp: " + hp);
            }
        }

        return summary;
    }

    private static String formatOverlapTags(ThreatSummary s) {
        StringBuilder sb = new StringBuilder();
        if (s.hasCatDanger && s.level != ThreatLevel.CAT_DANGER) {
            sb.append(" +CAT");
        }
        if (s.hasSwarm && s.level != ThreatLevel.RAT_SWARM) {
            sb.append(" +SWARM");
        } else if (s.hasCloseRats && s.level != ThreatLevel.ONE_OR_TWO_RATS && !s.hasSwarm) {
            sb.append(" +RATS(").append(s.nearEnemyRatCount).append(')');
        }
        return sb.toString();
    }
}
