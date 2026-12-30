package ratatouillians.cats;

import battlecode.common.*;
import ratatouillians.rat_king_defense.KingEconomyLib;
import ratatouillians.rat_king_defense.MapTune;

import ratatouillians.baby_rat.BabyRat;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.BotLog;

/**
 * CatFighter - the fighter role for baby rats. One or two rats approach a cat from behind or
 * the side (outside the cat's 180 degree vision cone), bite it, then retreat.
 *
 * BabyRat.run() hands a fighter's turn to run() here. If run() returns false (no cat worth
 * engaging, the bite is on cooldown, and so on) the rat just collects cheese like the others.
 *
 * Biting only ever targets a cat (BabyRat.attack checks the target's type), so a fighter can
 * never start a backstab by biting an enemy rat. Each robot runs its own copy of this code,
 * so the static fields below are per-robot state.
 */
public class CatFighter {

    // ---- Settings ----

    /** Master switch. false = fighters collect cheese like every other rat. */
    public static final boolean ENABLED = true;

    /** How many rats are fighters (the ones spawned right after the explorers). */
    public static final int NUM_FIGHTERS = 2;

    /** On large fast-contact maps, add two replacement fighters after each six spawns. */
    public static final int REINFORCEMENT_PERIOD = 6;
    /** On Rift maps, keep part of each reinforcement cohort collecting to fund king upkeep. */
    public static final int RIFT_FIGHTERS_PER_PERIOD = 3;

    /** Large-map siege cats justify a 225-cheese bite while the upkeep reserve remains. */
    public static final int SIEGE_CAT_BITE_CHEESE = 225;
    /** After Rift's kings form, convert surplus bank into the cat-damage score. */
    public static final int RIFT_CAT_BITE_CHEESE = 300;

    /** Only engage cats within this squared distance of the king, so fighters stay near home. */
    private static final int ENGAGE_RADIUS_SQ = 100;

    /** After a bite, back away from the cat for this many steps. */
    private static final int RETREAT_STEPS = 4;

    /** Below this health a fighter stops attacking and only keeps away from cats. */
    private static final int MIN_HEALTH = 40;

    /** A cat sees up to sqrt(17) in a 180 degree cone (from the spec). */
    private static final int CAT_VISION_RADIUS_SQ = 17;
    private static final int CAT_VISION_ANGLE = 180;

    /** Do not hang around closer than this (squared) to a cat: it pounces up to sqrt(13). */
    private static final int CAT_DANGER_RADIUS_SQ = 25;

    private static final Direction[] DIRECTIONS = {
        Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
        Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
    };

    // ---- Per-robot state ----
    private static final int APPROACH = 0;
    private static final int RETREAT = 1;

    private static int state = APPROACH;
    private static int retreatStepsLeft = 0;
    private static boolean retired = false;
    private static boolean announced = false;

    public static boolean isFighterSpawn(
            RobotController rc, int spawnIndex, int explorerCount) {
        int offset = spawnIndex - explorerCount - 1;
        if (offset < 0) {
            return false;
        }
        if (rc != null && MapTune.isRiftMap(rc.getMapWidth(), rc.getMapHeight())) {
            return offset % REINFORCEMENT_PERIOD < RIFT_FIGHTERS_PER_PERIOD;
        }
        if (rc != null
                && MapTune.isLargeFastContactMap(rc.getMapWidth(), rc.getMapHeight())) {
            return offset % REINFORCEMENT_PERIOD < NUM_FIGHTERS;
        }
        return offset < NUM_FIGHTERS;
    }

    /**
     * One turn of the fighter loop. Returns true if the fighter used this turn (moved, bit or
     * waited), false if the caller should carry on with its normal collector behavior.
     */
    public static boolean run(RobotController rc, MapLocation kingLoc) throws GameActionException {
        if (!ENABLED) {
            return false;
        }
        announceOnce(rc);
        RobotInfo cat = nearestCat(rc);
        if (handleRetired(rc, cat)) {
            return true;
        }
        if (retired) {
            return false;
        }
        if (handleRetreat(rc, cat)) {
            return true;
        }
        if (cat == null || isFarFromKing(rc, kingLoc, cat)) {
            return false;
        }
        if (!rc.isActionReady()) {
            return waitForBiteCooldown(rc, cat);
        }
        if (tryBiteCat(rc, cat)) {
            return true;
        }
        return approachCat(rc, cat);
    }

    private static void announceOnce(RobotController rc) {
        if (announced) {
            return;
        }
        announced = true;
        BotLog.log("Baby rat " + rc.getID() + " is a fighter");
    }

    private static boolean handleRetired(RobotController rc, RobotInfo cat) throws GameActionException {
        if (!retired && rc.getHealth() < MIN_HEALTH) {
            retired = true;
            BotLog.log("Fighter " + rc.getID() + " is too hurt and stops fighting");
        }
        if (!retired) {
            return false;
        }
        if (cat != null && inDanger(rc, cat)) {
            rc.setIndicatorString("fighter: hurt, keeping away");
            stepAway(rc, cat);
            return true;
        }
        return false;
    }

    private static boolean handleRetreat(RobotController rc, RobotInfo cat) throws GameActionException {
        if (state != RETREAT) {
            return false;
        }
        if (cat != null && retreatStepsLeft > 0) {
            retreatStepsLeft--;
            rc.setIndicatorString("fighter: retreating");
            stepAway(rc, cat);
            return true;
        }
        state = APPROACH;
        retreatStepsLeft = 0;
        return false;
    }

    private static boolean isFarFromKing(
            RobotController rc, MapLocation kingLoc, RobotInfo cat) {
        return !MapTune.isRiftMap(rc.getMapWidth(), rc.getMapHeight())
                && kingLoc != null
                && cat.getLocation().distanceSquaredTo(kingLoc) > ENGAGE_RADIUS_SQ;
    }

    private static boolean waitForBiteCooldown(RobotController rc, RobotInfo cat) throws GameActionException {
        if (rc.isActionReady()) {
            return false;
        }
        if (inDanger(rc, cat)) {
            rc.setIndicatorString("fighter: waiting for bite, keeping away");
            stepAway(rc, cat);
            return true;
        }
        return false;
    }

    private static boolean tryBiteCat(RobotController rc, RobotInfo cat) throws GameActionException {
        MapLocation biteTile = findBiteTile(rc, cat);
        if (biteTile == null || !biteCat(rc, biteTile)) {
            return false;
        }
        BotLog.log("Fighter " + rc.getID() + " bit a cat at " + biteTile
                + " on round " + rc.getRoundNum());
        rc.setIndicatorString("fighter: bit the cat, retreating");
        state = RETREAT;
        retreatStepsLeft = RETREAT_STEPS;
        return true;
    }

    private static boolean biteCat(RobotController rc, MapLocation biteTile)
            throws GameActionException {
        int cheese = siegeBiteCheese(rc);
        if (cheese > 0 && rc.canAttack(biteTile, cheese)) {
            rc.attack(biteTile, cheese);
            BotLog.spend(rc, "FIGHTER_CAT_BITE", cheese, biteTile);
            return true;
        }
        return BabyRat.attack(rc, biteTile);
    }

    private static int siegeBiteCheese(RobotController rc) throws GameActionException {
        boolean riftReady = MapTune.isRiftMap(rc.getMapWidth(), rc.getMapHeight())
                && SharedArrayLib.readExtraKings(rc) >= 2;
        if (!riftReady
                && !MapTune.isLargeFastContactMap(rc.getMapWidth(), rc.getMapHeight())) {
            return 0;
        }
        // Cheese for extra damage only comes out of what the kings will not need to eat.
        int spendable = Math.min(rc.getGlobalCheese() - KingEconomyLib.SURVIVAL_RESERVE,
                UpkeepBudget.spare(rc));
        int limit = riftReady ? RIFT_CAT_BITE_CHEESE : SIEGE_CAT_BITE_CHEESE;
        return Math.max(0, Math.min(limit, spendable));
    }

    private static boolean approachCat(RobotController rc, RobotInfo cat) throws GameActionException {
        MapLocation tile = findApproachTile(rc, cat);
        if (tile == null) {
            return false;
        }
        if (rc.getLocation().equals(tile)) {
            rc.setIndicatorString("fighter: in position behind the cat");
            return true;
        }
        rc.setIndicatorString("fighter: approaching cat via " + tile);
        stepToward(rc, tile);
        return true;
    }

    // ---------- Finding cats ----------

    /** The nearest cat this robot can sense, or null if none. */
    private static RobotInfo nearestCat(RobotController rc) {
        MapLocation me = rc.getLocation();
        RobotInfo best = null;
        int bestDist = Integer.MAX_VALUE;
        for (RobotInfo r : rc.senseNearbyRobots()) {
            if (r.getType() != UnitType.CAT) continue;
            int d = me.distanceSquaredTo(r.getLocation());
            if (d < bestDist) {
                bestDist = d;
                best = r;
            }
        }
        return best;
    }

    /** True if the cat's 180 degree vision cone covers this tile (so the cat could see a rat there). */
    private static boolean isSeenByCat(RobotInfo cat, MapLocation tile) {
        // useBottomLeft = true: a cat's location is the bottom-left tile of its 2x2 body.
        return cat.getLocation().isWithinDistanceSquared(
            tile, CAT_VISION_RADIUS_SQ, cat.getDirection(), CAT_VISION_ANGLE, true);
    }

    private static boolean inDanger(RobotController rc, RobotInfo cat) {
        return rc.getLocation().distanceSquaredTo(cat.getLocation()) <= CAT_DANGER_RADIUS_SQ;
    }

    // ---------- Biting ----------

    /** A tile of the cat that we can bite right now (next to us, a cat on it, cooldown ready), or null. */
    private static MapLocation findBiteTile(RobotController rc, RobotInfo cat) {
        MapLocation me = rc.getLocation();
        MapLocation origin = cat.getLocation();
        if (me.distanceSquaredTo(origin) > 18) {
            return null;   // nowhere near touching the cat
        }
        // The cat is 2x2 starting at origin; look one tile further each way to be safe.
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                MapLocation tile = origin.translate(dx, dy);
                if (me.distanceSquaredTo(tile) <= 2 && BabyRat.canAttack(rc, tile)) {
                    return tile;
                }
            }
        }
        return null;
    }

    // ---------- Approaching ----------

    /**
     * The best tile to attack from: it touches the cat (the 12 tiles around its 2x2 body), is not
     * inside the cat's vision cone (behind or beside it), looks open, and is the closest to us.
     * Null if there is no such tile.
     */
    private static MapLocation findApproachTile(RobotController rc, RobotInfo cat) throws GameActionException {
        MapLocation me = rc.getLocation();
        MapLocation origin = cat.getLocation();
        MapLocation best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                MapLocation t = origin.translate(dx, dy);
                if (!approachTileAllowed(rc, me, cat, dx, dy, t)) {
                    continue;
                }
                int d = me.distanceSquaredTo(t);
                if (d < bestDist) {
                    bestDist = d;
                    best = t;
                }
            }
        }
        return best;
    }

    private static boolean approachTileAllowed(
            RobotController rc, MapLocation me, RobotInfo cat, int dx, int dy, MapLocation t)
            throws GameActionException {
        if (dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1) {
            return false;
        }
        if (!rc.onTheMap(t) || isSeenByCat(cat, t)) {
            return false;
        }
        if (!rc.canSenseLocation(t)) {
            return true;
        }
        if (!rc.sensePassability(t)) {
            return false;
        }
        return t.equals(me) || !rc.canSenseRobotAtLocation(t);
    }

    // ---------- Moving ----------

    /** One step toward a tile, using the shared obstacle-aware navigation. */
    private static void stepToward(RobotController rc, MapLocation target) throws GameActionException {
        Direction d = ratatouillians.pathfinding.Nav.nextStepDirection(rc, target);
        if (d == null) {
            return;
        }
        if (rc.getDirection() != d && rc.canTurn(d)) {
            rc.turn(d);
        }
        if (rc.canMove(d)) {
            rc.move(d);
        }
    }

    /** One step away from the cat: the open direction that ends up furthest from it. */
    private static void stepAway(RobotController rc, RobotInfo cat) throws GameActionException {
        MapLocation me = rc.getLocation();
        MapLocation catLoc = cat.getLocation();
        Direction best = null;
        int bestDist = -1;
        for (Direction d : DIRECTIONS) {
            if (!rc.canMove(d)) continue;
            int dist = me.add(d).distanceSquaredTo(catLoc);
            if (dist > bestDist) {
                bestDist = dist;
                best = d;
            }
        }
        if (best == null) {
            return;   // boxed in
        }
        if (rc.getDirection() != best && rc.canTurn(best)) {
            rc.turn(best);
        }
        if (rc.canMove(best)) {
            rc.move(best);
        }
    }
}
