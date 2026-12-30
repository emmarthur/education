package ratatouillians.baby_rat;

import battlecode.common.*;
import ratatouillians.dig_dirt.DigDirt;
import ratatouillians.rat_throw.RatThrow;

import java.util.Random;

import ratatouillians.RobotPlayer;
import ratatouillians.agg_attack.AggFight;
import ratatouillians.agg_attack.CatHunt;
import ratatouillians.agg_attack.EnemyTracker;
import ratatouillians.cats.BabyRatTraps;
import ratatouillians.cats.CatAvoid;
import ratatouillians.cats.CatFighter;
import ratatouillians.cheese.BabyRatCollect;
import ratatouillians.cheese.BabyRatExplore;
import ratatouillians.enemy_king.BabyRatHunter;
import ratatouillians.upgrade.BabyRatUpgrade;
import ratatouillians.king.RatKing;
import ratatouillians.rat_king_defense.KingGuard;
import ratatouillians.starvation_fix.MineSpotter;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.CheeseGuard;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.BotLog;

/**
 * BabyRat - orchestrates baby-rat turns; heavy logic lives in split helper classes.
 */
public class BabyRat {

    public static final int DELIVER_THRESHOLD = 15;
    public static final int NUM_EXPLORERS = 3;
    public static final int AT_KING_DIST_SQ = BabyRatGeo.AT_KING_DIST_SQ;

    private static final boolean MINE_STRATEGY = true;
    private static final int NUM_KING_HUNTERS = 8;

    private static int spawnIndex = -1;
    public static boolean mineExplorer = false;
    public static MapLocation kingLoc = null;
    public static String bytecodePhase = "idle";

    public static void run(RobotController rc) throws GameActionException {
        String lastPhase = bytecodePhase;
        bytecodePhase = "sensing";
        ratatouillians.pathfinding.Nav.bytecodePhase = "not called";
        RobotInfo[] robots = rc.senseNearbyRobots();
        MapInfo[] tiles = rc.senseNearbyMapInfos();
        ratatouillians.pathfinding.Nav.cacheTurnObservations(rc, robots, tiles);
        bytecodePhase = "king lookup";
        resolveKingLocation(rc, robots);
        ensureSpawnIndexLogged(rc);
        BabyRatStatus.logIfDue(rc, spawnRoleLabel(), spawnIndex, lastPhase);
        bytecodePhase = "prison escape";
        DigDirt.digOutOfPrison(rc, robots);
        boolean fighterRole = isFighterRole();
        boolean kingHunterRole = isKingHunterRole();
        bytecodePhase = "cat defenses";
        runCatDefenses(rc, robots, fighterRole);
        bytecodePhase = "rat throw";
        RatThrow.run(rc, robots, tiles, kingLoc,
                UpkeepBudget.canSpend(rc, RatThrow.FEED_CHEESE_COST));
        // Explorers report mines in their own search; hunters are away at the enemy king.
        if (!mineExplorer && !kingHunterRole) {
            bytecodePhase = "mine spotting";
            MineSpotter.run(rc, tiles, kingLoc);
        }
        if (endTurnEarly(rc, tiles, robots, fighterRole, kingHunterRole)) {
            return;
        }
        bytecodePhase = "collector";
        runCollectorPhase(rc, tiles, fighterRole);
        bytecodePhase = "complete";
    }

    private static void resolveKingLocation(RobotController rc, RobotInfo[] robots) throws GameActionException {
        MapLocation sensedKing = null;
        int sensedDist = Integer.MAX_VALUE;
        MapLocation myLoc = rc.getLocation();
        for (RobotInfo r : robots) {
            if (r.getTeam() == rc.getTeam() && r.getType() == UnitType.RAT_KING) {
                int d = myLoc.distanceSquaredTo(r.getLocation());
                if (d < sensedDist) {
                    sensedDist = d;
                    sensedKing = r.getLocation();
                }
            }
        }
        if (sensedKing != null) {
            kingLoc = sensedKing;
            return;
        }
        MapLocation registered = SharedArrayLib.nearestLiveKing(rc, myLoc);
        kingLoc = registered != null ? registered : SharedArrayLib.readKingLocation(rc);
    }

    private static void ensureSpawnIndexLogged(RobotController rc) throws GameActionException {
        if (spawnIndex >= 0) {
            return;
        }
        spawnIndex = rc.readSharedArray(RatKing.SHARED_SPAWN_COUNT);
        mineExplorer = MINE_STRATEGY && (spawnIndex <= NUM_EXPLORERS
                || spawnIndex == rc.readSharedArray(RatKing.SHARED_EXPLORER_SPAWN_COUNT));
        BotLog.log("Baby rat " + rc.getID() + " is spawn #" + spawnIndex + " -> " + spawnRoleLabel());
    }

    private static String spawnRoleLabel() {
        if (mineExplorer) {
            return "explorer";
        }
        if (spawnIndex <= NUM_EXPLORERS + CatFighter.NUM_FIGHTERS) {
            return "fighter (collects when no cat)";
        }
        if (spawnIndex <= NUM_EXPLORERS + CatFighter.NUM_FIGHTERS + NUM_KING_HUNTERS) {
            return "king hunter";
        }
        return "collector";
    }

    private static boolean isFighterRole() {
        return CatFighter.ENABLED
                && spawnIndex > NUM_EXPLORERS
                && spawnIndex <= NUM_EXPLORERS + CatFighter.NUM_FIGHTERS;
    }

    private static boolean isKingHunterRole() {
        return spawnIndex > NUM_EXPLORERS + CatFighter.NUM_FIGHTERS
                && spawnIndex <= NUM_EXPLORERS + CatFighter.NUM_FIGHTERS + NUM_KING_HUNTERS;
    }

    private static void runCatDefenses(RobotController rc, RobotInfo[] robots, boolean fighterRole)
            throws GameActionException {
        CatAvoid.update(rc, robots, !fighterRole);
        BabyRatTraps.placeCatTrapNearCat(rc, robots);
        if (!fighterRole) {
            BabyRatTraps.placeDirtBetweenRatAndCat(rc, robots);
        }
    }

    private static boolean endTurnEarly(RobotController rc, MapInfo[] tiles, RobotInfo[] robots,
            boolean fighterRole, boolean kingHunterRole) throws GameActionException {
        bytecodePhase = "crown check";
        if (BabyRatUpgrade.tryCrownAtCenter(rc)) {
            return true;
        }
        // agg_attack: every rat fights what it meets, whatever its job is.
        bytecodePhase = "enemy scan";
        EnemyTracker.update(rc, robots);
        // A cat on top of our king is charged, not dodged.
        boolean catRescue = CatHunt.kingNeedsRescue(rc, kingLoc);
        bytecodePhase = "cat evasion";
        if (dodgesCat(rc, catRescue)) {
            return true;
        }
        bytecodePhase = "rat fight";
        if (AggFight.run(rc, tiles, kingLoc, kingHunterRole)) {
            return true;
        }
        // A king under attack outranks every job: bite the enemy rats on it or go back to it.
        bytecodePhase = "king guard";
        if (KingGuard.run(rc, robots, kingLoc)) {
            return true;
        }
        // The two fighters have their own cat routine (CatFighter); everyone else uses CatHunt.
        bytecodePhase = "cat hunt";
        if (!fighterRole && CatHunt.run(rc, kingLoc, catRescue, mineExplorer)) {
            return true;
        }
        if (deferForBudget()) {
            return true;
        }
        return stopForRole(rc, tiles, robots, fighterRole, kingHunterRole);
    }

    /** A rat on its way to a king formation walks past cats; so does one whose king a cat is on. */
    private static boolean dodgesCat(RobotController rc, boolean catRescue) throws GameActionException {
        return !catRescue && !BabyRatUpgrade.inFormation() && CatAvoid.evade(rc, kingLoc);
    }

    private static boolean deferForBudget() {
        if (RobotPlayer.trackBytecodes && Clock.getBytecodesLeft() < 14000) {
            bytecodePhase = "budget defer";
            BabyRatStatus.budgetDefers++;
            return true;
        }
        return false;
    }

    private static boolean stopForRole(
            RobotController rc, MapInfo[] tiles, RobotInfo[] robots,
            boolean fighterRole, boolean kingHunterRole) throws GameActionException {
        bytecodePhase = "upgrade logic";
        if (runUpgradeUnlessHunter(rc, tiles, robots, fighterRole, kingHunterRole)) {
            return true;
        }
        if (mineExplorer) {
            bytecodePhase = "mine exploration";
            BabyRatExplore.runMineSearch(rc, tiles);
            return true;
        }
        return runFighterOrHunter(rc, robots, fighterRole, kingHunterRole);
    }

    private static boolean runUpgradeUnlessHunter(
            RobotController rc, MapInfo[] tiles, RobotInfo[] robots,
            boolean fighterRole, boolean kingHunterRole) throws GameActionException {
        if (!BabyRatUpgrade.run(rc, tiles, robots, fighterRole)) {
            return false;
        }
        logUpgradeWithCheese(rc);
        return true;
    }

    private static boolean runFighterOrHunter(
            RobotController rc, RobotInfo[] robots, boolean fighterRole, boolean kingHunterRole)
            throws GameActionException {
        if (fighterRole) {
            bytecodePhase = "fighter logic";
            if (CatFighter.run(rc, kingLoc)) {
                return true;
            }
        }
        // Until the bank holds the kings' food for the rest of the match, hunters collect instead.
        if (kingHunterRole && !CheeseGuard.isLow(rc)) {
            bytecodePhase = "hunter logic";
            BabyRatHunter.runKingHunter(rc, spawnIndex, robots);
            return true;
        }
        return false;
    }

    private static void logUpgradeWithCheese(RobotController rc) {
        if (rc.getRawCheese() <= 0) {
            return;
        }
        BotLog.log("CAT_EVADE_WITH_CHEESE round=" + rc.getRoundNum() + " rat=" + rc.getID()
                + " location=" + rc.getLocation() + " carried=" + rc.getRawCheese());
    }

    private static void runCollectorPhase(RobotController rc, MapInfo[] tiles, boolean fighterRole)
            throws GameActionException {
        int carried = BabyRatCollect.deliverCheeseIfPossible(rc);
        if (!fighterRole && BabyRatExplore.collectorMine == null) {
            BabyRatExplore.assignCollectorMine(rc, spawnIndex);
        }
        boolean assignedMine = !fighterRole && BabyRatExplore.collectorMine != null;
        MapLocation nearestCheese = BabyRatCollect.scanNearbyCheese(rc, tiles, assignedMine);
        carried = rc.getRawCheese();
        BabyRatCollect.logStatus(rc, fighterRole, carried, spawnIndex, nearestCheese);
        MapLocation target = BabyRatCollect.pickMovementTarget(carried, nearestCheese);
        target = MineSpotter.steer(target, kingLoc);
        target = BabyRatCollect.adjustForBlockedCheese(rc, tiles, nearestCheese, target);
        BabyRatCollect.executeMovement(rc, tiles, assignedMine, nearestCheese, target);
        rc.setIndicatorString("collector #" + spawnIndex + " | raw cheese: " + rc.getRawCheese()
                + (target != null ? " -> " + target : " exploring"));
    }

    public static MapLocation getKnownMine() {
        return BabyRatExplore.getKnownMine();
    }

    public static boolean moveToward(RobotController rc, MapLocation target) throws GameActionException {
        return BabyRatExplore.moveToward(rc, target);
    }

    public static final int BITE_DAMAGE = 10;

    public static boolean canAttack(RobotController rc, MapLocation target) {
        if (target == null) {
            return false;
        }
        try {
            if (!rc.canSenseLocation(target)) {
                return false;
            }
            RobotInfo r = rc.senseRobotAtLocation(target);
            if (r == null || r.getType() != UnitType.CAT) {
                return false;
            }
            return rc.canAttack(target);
        } catch (GameActionException e) {
            return false;
        }
    }

    public static boolean attack(RobotController rc, MapLocation target) throws GameActionException {
        if (!canAttack(rc, target)) {
            return false;
        }
        rc.attack(target);
        return true;
    }

    public static class Nav {

        private static final int STUCK_CALLS = 3;
        private static final int NO_PROGRESS_LIMIT = 12;
        private static final int ESCAPE_STEPS = 6;
        private static final int NEW_TARGET_DIST_SQ = 8;

        private static final Direction[] DIRS = {
                Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
                Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
        };

        private static Random rng = null;
        private static MapLocation lastLoc = null;
        private static MapLocation prevLoc = null;
        private static MapLocation lastTarget = null;
        private static int stuckCalls = 0;
        private static int noProgress = 0;
        private static int bestDist = Integer.MAX_VALUE;
        private static int escapeSteps = 0;
        private static int escapeCount = 0;
        private static Direction escapeDir = null;
        private static MapLocation leashCenter = null;
        private static int leashRadiusSq = 0;

        public static void reset() {
            lastTarget = null;
            escapeSteps = 0;
            escapeCount = 0;
            ratatouillians.pathfinding.Nav.reset();
        }

        public static void setLeash(MapLocation center, int radiusSq) {
            leashCenter = center;
            leashRadiusSq = radiusSq;
        }

        public static void clearLeash() {
            leashCenter = null;
        }

        private static boolean leavesLeash(MapLocation here, Direction d) {
            if (leashCenter == null) {
                return false;
            }
            int next = here.add(d).distanceSquaredTo(leashCenter);
            return next > leashRadiusSq && next > here.distanceSquaredTo(leashCenter);
        }

        public static void forgive() {
            stuckCalls = 0;
            noProgress = 0;
            escapeSteps = 0;
        }

        public static int getEscapeCount() {
            return escapeCount;
        }

        public static Direction nextStep(RobotController rc, MapLocation target) throws GameActionException {
            if (!rc.isMovementReady()) {
                return null;
            }
            if (rng == null) {
                rng = new Random(rc.getID());
            }
            MapLocation here = rc.getLocation();
            maybeResetTarget(target);
            updateStuckState(here);
            updateProgress(here, target);
            maybeStartEscape(rc);
            Direction escaping = tryEscapeStep(rc, here);
            if (escaping != null) {
                return escaping;
            }
            return pickDirection(rc, here, target);
        }

        private static void maybeResetTarget(MapLocation target) {
            if (lastTarget != null && lastTarget.distanceSquaredTo(target) <= NEW_TARGET_DIST_SQ) {
                return;
            }
                lastTarget = target;
                bestDist = Integer.MAX_VALUE;
                noProgress = 0;
                stuckCalls = 0;
                escapeCount = 0;
                escapeSteps = 0;
            }

        private static void updateStuckState(MapLocation here) {
            if (lastLoc != null && here.equals(lastLoc)) {
                stuckCalls++;
            } else {
                stuckCalls = 0;
                prevLoc = lastLoc;
            }
            lastLoc = here;
        }

        private static void updateProgress(MapLocation here, MapLocation target) {
            int dist = here.distanceSquaredTo(target);
            if (dist < bestDist) {
                bestDist = dist;
                noProgress = 0;
            } else {
                noProgress++;
            }
        }

        private static void maybeStartEscape(RobotController rc) {
            if (escapeSteps != 0) {
                return;
            }
            if (stuckCalls >= STUCK_CALLS || noProgress >= NO_PROGRESS_LIMIT) {
                startEscape(rc);
            }
        }

        private static Direction tryEscapeStep(RobotController rc, MapLocation here) {
            if (escapeSteps <= 0) {
                return null;
            }
                escapeSteps--;
                if (escapeDir != null && rc.canMove(escapeDir) && !leavesLeash(here, escapeDir)) {
                    return escapeDir;
                }
                escapeSteps = 0;
            return null;
            }

        private static Direction pickDirection(RobotController rc, MapLocation here, MapLocation target) {
            Direction d = here.directionTo(target);
            if (d == null || d == Direction.CENTER) {
                return null;
            }
            Direction[] order = directionOrder(d);
            for (Direction o : order) {
                if (rc.canMove(o) && !isBackstep(here, o)) {
                    return o;
                }
            }
            for (Direction o : order) {
                if (rc.canMove(o)) {
                    return o;
                }
            }
            return null;
        }

        private static Direction[] directionOrder(Direction d) {
            Direction l1 = d.rotateLeft();
            Direction r1 = d.rotateRight();
            Direction l2 = l1.rotateLeft();
            Direction r2 = r1.rotateRight();
            return new Direction[] {d, l1, r1, l2, r2, l2.rotateLeft(), r2.rotateRight(), d.opposite()};
        }

        private static void startEscape(RobotController rc) {
            escapeCount++;
            stuckCalls = 0;
            noProgress = 0;
            bestDist = Integer.MAX_VALUE;
            Direction[] open = new Direction[DIRS.length];
            int n = 0;
            MapLocation at = rc.getLocation();
            for (Direction d : DIRS) {
                if (rc.canMove(d) && !leavesLeash(at, d)) {
                    open[n++] = d;
                }
            }
            if (n == 0) {
                for (Direction d : DIRS) {
                    if (rc.canMove(d)) {
                        open[n++] = d;
                    }
                }
            }
            if (n == 0) {
                escapeDir = null;
                escapeSteps = 0;
                return;
            }
            escapeDir = open[rng.nextInt(n)];
            escapeSteps = ESCAPE_STEPS;
        }

        private static boolean isBackstep(MapLocation here, Direction o) {
            return prevLoc != null && here.add(o).equals(prevLoc);
        }
    }
}