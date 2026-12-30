package ratatouillians.cheese;

import battlecode.common.Clock;
import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import ratatouillians.dig_dirt.DigDirt;

import java.util.Random;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.baby_rat.BabyRatGeo;
import ratatouillians.baby_rat.BabyRatStatus;
import ratatouillians.cats.CatAvoid;
import ratatouillians.cats.CatFighter;
import ratatouillians.starvation_fix.MirrorMines;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.SqueakLib;
import ratatouillians.team.BotLog;

/** Exploration, mine reporting, and movement toward targets. */
public final class BabyRatExplore {

    private static final int EXPLORE_TURN_PERIOD = 40;
    private static final int SQUEAK_ROUNDS = 3;
    private static final int IGNORE_CHEESE_ROUNDS = 100;

    private static final Direction[] DIRECTIONS = {
            Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
    };

    private static final Random rng = new Random(6147);

    public static MapLocation knownMine;
    public static int exploreSteps;
    public static Direction exploreDir;
    public static int squeaksSent;
    public static MapLocation collectorMine;
    public static MapLocation collectorSectorCenter;
    public static int collectorSector = -1;
    private static MapLocation ignoredCheese;
    private static int ignoredUntilRound;

    private BabyRatExplore() {
    }

    public static void reset() {
        knownMine = null;
        exploreSteps = 0;
        exploreDir = null;
        squeaksSent = 0;
        collectorMine = null;
        collectorSectorCenter = null;
        collectorSector = -1;
        ignoredCheese = null;
        ignoredUntilRound = 0;
        MirrorMines.reset();
    }

    public static MapLocation getKnownMine() {
        return knownMine;
    }

    public static boolean isIgnoredCheese(MapLocation loc, int round) {
        return ignoredCheese != null && loc.equals(ignoredCheese) && round < ignoredUntilRound;
    }

    public static void ignoreCheese(RobotController rc, MapLocation cheese) {
        ignoredCheese = cheese;
        ignoredUntilRound = rc.getRoundNum() + IGNORE_CHEESE_ROUNDS;
    }

    public static void runMineSearch(RobotController rc, MapInfo[] tiles) throws GameActionException {
        if (RobotPlayer.trackBytecodes && Clock.getBytecodesLeft() < 9000) {
            BabyRat.bytecodePhase = "mine budget defer";
            BabyRatStatus.mineSearchSkips++;
            return;
        }
        discoverMineInView(rc, tiles);
        if (knownMine == null) {
            exploreOrCheckMirror(rc);
            return;
        }
        if (SharedArrayLib.containsMine(rc, knownMine)) {
            knownMine = null;
            squeaksSent = 0;
            BabyRat.Nav.reset();
            explore(rc, null);
            return;
        }
        rc.setIndicatorDot(knownMine, 255, 200, 0);
        reportMineToKing(rc);
    }

    /** With no mine to report: look where symmetry says a mine should be, otherwise wander. */
    private static void exploreOrCheckMirror(RobotController rc) throws GameActionException {
        MapLocation mirrorSpot = MirrorMines.nextSpot(rc, BabyRat.kingLoc);
        if (mirrorSpot == null) {
            rc.setIndicatorString("exploring for a cheese mine");
            explore(rc, null);
            return;
        }
        rc.setIndicatorString("checking for a mirror mine at " + mirrorSpot);
        moveToward(rc, mirrorSpot);
    }

    private static void discoverMineInView(RobotController rc, MapInfo[] tiles) {
        if (knownMine != null) {
            return;
        }
        for (MapInfo t : tiles) {
            try {
                if (isNewMine(rc, t)) {
                    knownMine = t.getMapLocation();
                    BotLog.log("Baby rat " + rc.getID() + " found a cheese mine at " + knownMine
                            + " on round " + rc.getRoundNum());
                    return;
                }
            } catch (GameActionException e) {
                // ignore bad shared-array state in tests
            }
        }
    }

    private static boolean isNewMine(RobotController rc, MapInfo t) throws GameActionException {
        if (!t.hasCheeseMine()) {
            return false;
        }
        return !SharedArrayLib.containsMine(rc, t.getMapLocation());
    }

    private static void reportMineToKing(RobotController rc) throws GameActionException {
        if (BabyRat.kingLoc == null) {
            return;
        }
        if (rc.getLocation().distanceSquaredTo(BabyRat.kingLoc) <= BabyRatGeo.AT_KING_DIST_SQ) {
            rc.setIndicatorString("at king, squeaking mine " + knownMine);
            if (SqueakLib.squeakLocation(rc, knownMine)) {
                squeaksSent++;
                BotLog.log("MINE_REPORTED round=" + rc.getRoundNum() + " rat=" + rc.getID()
                        + " mine=" + knownMine + " squeak=" + squeaksSent + "/" + SQUEAK_ROUNDS);
            }
            if (squeaksSent >= SQUEAK_ROUNDS) {
                knownMine = null;
                squeaksSent = 0;
                BabyRat.Nav.reset();
                explore(rc, null);
            }
        } else {
            rc.setIndicatorString("found mine " + knownMine + ", returning to king");
            moveToward(rc, BabyRat.kingLoc);
        }
    }

    /**
     * Dig dirt that blocks the straight step toward the target (not while dodging a cat).
     *
     * @return true when the rat should stand still this turn and dig as soon as its action is ready
     */
    public static boolean digOrWait(RobotController rc, MapLocation target) throws GameActionException {
        return !CatAvoid.isActive() && afterDig(DigDirt.digIfBlockedToward(rc, target));
    }

    private static boolean afterDig(int digResult) {
        if (digResult == DigDirt.DUG) {
            BabyRat.Nav.forgive();
        }
        return digResult == DigDirt.WAITING;
    }

    public static boolean moveToward(RobotController rc, MapLocation target) throws GameActionException {
        if (digOrWait(rc, target)) {
            return false;
        }
        Direction d = deliveryStep(rc, target);
        if (d == null) {
            d = ratatouillians.pathfinding.Nav.nextStepDirection(rc, target);
        }
        if (d == null) {
            return false;
        }
        Direction adjusted = CatAvoid.adjust(rc, d, target);
        if (adjusted != d) {
            BabyRat.Nav.forgive();
        }
        return commitMove(rc, adjusted);
    }

    private static boolean commitMove(RobotController rc, Direction d) throws GameActionException {
        if (d == null || lowMoveBudget()) {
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

    private static boolean lowMoveBudget() {
        return RobotPlayer.trackBytecodes && Clock.getBytecodesLeft() < 5000;
    }

    private static Direction deliveryStep(RobotController rc, MapLocation target) throws GameActionException {
        if (BabyRat.kingLoc == null || !target.equals(BabyRat.kingLoc)
                || rc.getRawCheese() < BabyRat.DELIVER_THRESHOLD) {
            return null;
        }
        MapLocation here = rc.getLocation();
        MapLocation edge = deliveryEdge(here, BabyRat.kingLoc);
        if (here.equals(edge)) {
            return null;
        }
        return ratatouillians.pathfinding.Nav.nextStepDirection(rc, edge);
    }

    private static MapLocation deliveryEdge(MapLocation here, MapLocation kingLoc) {
        int dx = here.x - kingLoc.x;
        int dy = here.y - kingLoc.y;
        int edgeX = kingLoc.x + Math.max(-2, Math.min(2, dx));
        int edgeY = kingLoc.y + Math.max(-2, Math.min(2, dy));
        if (Math.abs(edgeX - kingLoc.x) <= 1 && Math.abs(edgeY - kingLoc.y) <= 1) {
            if (Math.abs(dx) >= Math.abs(dy)) {
                edgeX = kingLoc.x + (dx >= 0 ? 2 : -2);
            } else {
                edgeY = kingLoc.y + (dy >= 0 ? 2 : -2);
            }
        }
        return new MapLocation(edgeX, edgeY);
    }

    public static void explore(RobotController rc, MapLocation leash) throws GameActionException {
        if (exploreDir == null) {
            exploreDir = DIRECTIONS[rc.getID() % DIRECTIONS.length];
        }
        exploreSteps++;
        if (exploreSteps % EXPLORE_TURN_PERIOD == 0) {
            exploreDir = DIRECTIONS[rng.nextInt(DIRECTIONS.length)];
        }
        MapLocation here = rc.getLocation();
        refreshExploreHeading(here, leash);
        if (exploreWithCatAvoid(rc)) {
            return;
        }
        exploreStraight(rc, leash);
    }

    private static void refreshExploreHeading(MapLocation here, MapLocation leash) {
        if (BabyRatGeo.leavesLeash(here, exploreDir, leash)) {
            exploreDir = pickAwayFromLeash(here, leash);
        }
        if (BabyRatGeo.entersKingsWay(here, exploreDir, leash)) {
            exploreDir = pickAwayFromKingPath(here, leash);
        }
    }

    private static Direction pickAwayFromLeash(MapLocation here, MapLocation leash) {
        Direction back = here.directionTo(leash);
        if (back == Direction.CENTER) {
            return exploreDir;
        }
        int r = rng.nextInt(3);
        return r == 0 ? back : (r == 1 ? back.rotateLeft() : back.rotateRight());
    }

    private static Direction pickAwayFromKingPath(MapLocation here, MapLocation leash) {
        Direction away = leash.directionTo(here);
        if (away == Direction.CENTER) {
            away = exploreDir.opposite();
        }
        int r = rng.nextInt(3);
        return r == 0 ? away : (r == 1 ? away.rotateLeft() : away.rotateRight());
    }

    private static boolean exploreWithCatAvoid(RobotController rc) throws GameActionException {
        if (!CatAvoid.isActive()) {
            return false;
        }
        MapLocation here = rc.getLocation();
        MapLocation ahead = here.translate(exploreDir.dx * 8, exploreDir.dy * 8);
        Direction safe = CatAvoid.adjust(rc, exploreDir, ahead);
        if (safe == null) {
            return true;
        }
        exploreDir = safe;
        turnAndMove(rc, safe);
        return true;
    }

    private static void exploreStraight(RobotController rc, MapLocation leash) throws GameActionException {
        if (rc.getDirection() != exploreDir && rc.canTurn(exploreDir)) {
            rc.turn(exploreDir);
        }
        if (rc.canMoveForward()) {
            rc.moveForward();
            return;
        }
        int digResult = DigDirt.digIfBlocked(rc, exploreDir);
        if (digResult == DigDirt.DUG) {
            turnAndMove(rc, exploreDir);
            return;
        }
        if (afterDig(digResult) || !rc.isMovementReady()) {
            return;
        }
        Direction pick = pickOpenHeading(rc, exploreDir, leash);
        if (pick == null) {
            return;
        }
        exploreDir = pick;
        turnAndMove(rc, exploreDir);
    }

    public static void turnAndMove(RobotController rc, Direction d) throws GameActionException {
        if (rc.getDirection() != d && rc.canTurn(d)) {
            rc.turn(d);
        }
        if (rc.canMove(d)) {
            rc.move(d);
        }
    }

    private static Direction pickOpenHeading(RobotController rc, Direction heading, MapLocation leash) {
        MapLocation here = rc.getLocation();
        for (int pass = 0; pass < 3; pass++) {
            Direction[] open = collectOpenDirections(rc, here, heading, leash, pass);
            if (open.length > 0) {
                return open[rng.nextInt(open.length)];
            }
        }
        return null;
    }

    private static Direction[] collectOpenDirections(
            RobotController rc, MapLocation here, Direction heading, MapLocation leash, int pass) {
        Direction[] buf = new Direction[DIRECTIONS.length];
        int n = 0;
        for (Direction d : DIRECTIONS) {
            if (!rc.canMove(d)) {
                continue;
            }
            if (pass < 2 && BabyRatGeo.leavesLeash(here, d, leash)) {
                continue;
            }
            if (pass < 2 && BabyRatGeo.entersKingsWay(here, d, leash)) {
                continue;
            }
            if (pass == 0 && d == heading.opposite()) {
                continue;
            }
            buf[n++] = d;
        }
        Direction[] out = new Direction[n];
        System.arraycopy(buf, 0, out, 0, n);
        return out;
    }

    public static void exploreCollectorSector(RobotController rc) throws GameActionException {
        MapLocation here = rc.getLocation();
        if (collectorSectorCenter == null || !isInCollectorSector(here)) {
            if (collectorSectorCenter != null) {
                moveToward(rc, collectorSectorCenter);
            }
            return;
        }
        bumpCollectorHeading();
        Direction selected = pickSectorDirection(rc, here);
        if (selected != null) {
            takeSafeSectorStep(rc, here, selected);
        }
    }

    private static void bumpCollectorHeading() {
        exploreSteps++;
        if (exploreSteps % EXPLORE_TURN_PERIOD == 0) {
            exploreDir = DIRECTIONS[rng.nextInt(DIRECTIONS.length)];
        }
        if (exploreDir == null) {
            exploreDir = DIRECTIONS[collectorSector];
        }
    }

    private static boolean takeSafeSectorStep(RobotController rc, MapLocation here, Direction selected)
            throws GameActionException {
        MapLocation ahead = here.translate(selected.dx * 4, selected.dy * 4);
        Direction safe = CatAvoid.adjust(rc, selected, ahead);
        if (safe == null || !isInCollectorSector(here.add(safe)) || !rc.canMove(safe)) {
            return false;
        }
        exploreDir = safe;
        turnAndMove(rc, safe);
        return true;
    }

    private static Direction pickSectorDirection(RobotController rc, MapLocation here) {
        Direction[] candidates = new Direction[DIRECTIONS.length];
        int count = 0;
        for (Direction direction : DIRECTIONS) {
            if (!rc.canMove(direction) || !isInCollectorSector(here.add(direction))
                    || BabyRatGeo.entersKingsWay(here, direction, BabyRat.kingLoc)) {
                continue;
            }
            candidates[count++] = direction;
        }
        if (count == 0) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            if (candidates[i] == exploreDir) {
                return exploreDir;
            }
        }
        return candidates[rng.nextInt(count)];
    }

    public static void assignCollectorMine(RobotController rc, int spawnIndex) throws GameActionException {
        MapLocation[] mines = SharedArrayLib.readAllMines(rc);
        if (mines.length == 0) {
            return;
        }
        int firstCollectorSpawn = BabyRat.NUM_EXPLORERS + CatFighter.NUM_FIGHTERS + 1;
        int collectorOrdinal = Math.max(0, spawnIndex - firstCollectorSpawn);
        int mineIndex = collectorOrdinal % mines.length;
        collectorSector = (collectorOrdinal / mines.length) % DIRECTIONS.length;
        collectorMine = mines[mineIndex];
        Direction sectorDirection = DIRECTIONS[collectorSector];
        MapLocation fallbackCenter = null;
        for (int distance = 8; distance >= 0; distance--) {
            MapLocation center = collectorMine.translate(
                    sectorDirection.dx * distance, sectorDirection.dy * distance);
            if (!rc.onTheMap(center)) {
                continue;
            }
            if (fallbackCenter == null) {
                fallbackCenter = center;
            }
            if (BabyRat.kingLoc == null
                    || BabyRatGeo.kingDist(center, BabyRat.kingLoc) > BabyRatGeo.KING_CLEAR_RING) {
                collectorSectorCenter = center;
                return;
            }
        }
        collectorSectorCenter = fallbackCenter;
    }

    public static boolean isInCollectorSector(MapLocation loc) {
        if (collectorMine == null || collectorMine.distanceSquaredTo(loc) > 144) {
            return false;
        }
        Direction direction = collectorMine.directionTo(loc);
        return direction == Direction.CENTER || direction == DIRECTIONS[collectorSector];
    }

    public static void stepAwayFromKing(RobotController rc) throws GameActionException {
        MapLocation here = rc.getLocation();
        Direction best = null;
        int bestDist = -1;
        for (Direction d : DIRECTIONS) {
            if (!rc.canMove(d)) {
                continue;
            }
            int dist = here.add(d).distanceSquaredTo(BabyRat.kingLoc);
            if (dist > bestDist) {
                bestDist = dist;
                best = d;
            }
        }
        if (best != null) {
            turnAndMove(rc, best);
        }
    }
}