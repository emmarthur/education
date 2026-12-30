package ratatouillians.agg_attack;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.TrapType;
import battlecode.common.UnitType;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.baby_rat.BabyRatGeo;
import ratatouillians.team.BotLog;

/**
 * CatHunt - baby rats that are not the two CatFighter rats also attack cats, in two situations.
 *
 * Hunt (hit and run). Damage to the cat is worth points, most of all while the two teams are
 * still cooperating, and late in the match there is little else left to do with a rat. A rat
 * hunts a cat it can see when
 *   - the game is still in cooperation, or it is after round LATE_ROUND, and
 *   - the bank already holds all the food the kings still need (FightBudget.bankIsRich), so no
 *     rat is taken off collecting while the kings could still starve, and
 *   - the rat is healthy, is not an explorer and is not carrying cheese it should deliver.
 * It walks to within reach of the cat, then picks its tile each turn: out of the cat's sight
 * first, out of the cat's path, touching the cat when its bite is ready (off the cat when it is
 * not), within trap range, and otherwise as far from the cat as it can get. It bites whenever it
 * touches the cat and lays a cat trap in front of it when the rules still allow one.
 *
 * Rescue. A cat within RESCUE_CAT_SQ of our king is a threat to the king, and every rat within
 * RESCUE_RAT_SQ of the king goes for it whatever the phase or the bank: touching the cat comes
 * before staying out of its sight, the rat closes in instead of keeping away, and a rat holding
 * dirt drops it in the cat's way.
 *
 * Cat traps are bought only when the bank keeps the kings' essential food (the defence reserve
 * in a rescue), and at most one every TRAP_INTERVAL rounds per rat.
 */
public final class CatHunt {

    /** After this round rats hunt cats even though the teams are fighting. */
    public static final int LATE_ROUND = 1700;

    /** A cat this close to our king has to be driven off. */
    public static final int RESCUE_CAT_SQ = 36;

    /** Rats this close to the king join the rescue. */
    public static final int RESCUE_RAT_SQ = 36;

    /** Below this health a rat does not hunt. */
    static final int MIN_HEALTH = 30;

    /** Further than this from the cat the rat walks to it; closer, it picks tiles. */
    static final int APPROACH_SQ = 16;

    /** A cat trap is worth laying this close to the cat. */
    static final int TRAP_REACH_SQ = 8;

    static final int TRAP_INTERVAL = 5;

    private static final int CAT_SIGHT_SQ = UnitType.CAT.getVisionRadiusSquared();
    private static final int CAT_SIGHT_ANGLE = UnitType.CAT.getVisionAngle();
    private static final int CAT_TRAP_COST = TrapType.CAT_TRAP.buildCost;
    private static final int FAR = 40;
    private static final int LOG_PERIOD = 10;

    private static int lastTrapRound = -TRAP_INTERVAL;
    private static int lastLogRound = -LOG_PERIOD;

    private CatHunt() {
    }

    public static void reset() {
        lastTrapRound = -TRAP_INTERVAL;
        lastLogRound = -LOG_PERIOD;
    }

    /** True when a cat in sight is close to our king and this rat is close enough to help. */
    public static boolean kingNeedsRescue(RobotController rc, MapLocation kingLoc) {
        RobotInfo cat = EnemyTracker.nearestCat;
        return cat != null && kingLoc != null
                && RobotPlayer.bodyDistSq(kingLoc, cat.getLocation()) <= RESCUE_CAT_SQ
                && rc.getLocation().distanceSquaredTo(kingLoc) <= RESCUE_RAT_SQ;
    }

    /** May this rat go after a cat that is not threatening the king? */
    static boolean mayHunt(RobotController rc, boolean explorer) throws GameActionException {
        if (explorer || rc.getHealth() < MIN_HEALTH || rc.getRawCheese() >= BabyRat.DELIVER_THRESHOLD) {
            return false;
        }
        if (!rc.isCooperation() && rc.getRoundNum() <= LATE_ROUND) {
            return false;
        }
        return FightBudget.bankIsRich(rc, 0);
    }

    /**
     * Fights the nearest cat in sight for one turn.
     *
     * @param rescue the result of kingNeedsRescue() for this turn
     * @param explorer true for the mine explorers, which only ever join a rescue
     * @return true when the rat spent its turn on the cat
     */
    public static boolean run(RobotController rc, MapLocation kingLoc, boolean rescue,
            boolean explorer) throws GameActionException {
        RobotInfo cat = EnemyTracker.nearestCat;
        if (cat == null || rc.isBeingCarried() || rc.isBeingThrown()) {
            return false;
        }
        if (!rescue && !mayHunt(rc, explorer)) {
            return false;
        }
        if (!FightBudget.has(FightBudget.CAT_FIGHT)) {
            return false;
        }
        MapLocation origin = cat.getLocation();
        if (RobotPlayer.bodyDistSq(rc.getLocation(), origin) > APPROACH_SQ) {
            BabyRat.moveToward(rc, origin);
            report(rc, rescue, "approach");
            return true;
        }
        boolean acted = act(rc, cat, kingLoc, rescue);
        step(rc, cat, rescue);
        face(rc, origin);
        if (!acted) {
            act(rc, cat, kingLoc, rescue);
        }
        report(rc, rescue, "fight");
        return true;
    }

    /** One action on the cat: a bite, else a trap in front of it, else (rescue) dirt in its way. */
    private static boolean act(RobotController rc, RobotInfo cat, MapLocation kingLoc, boolean rescue)
            throws GameActionException {
        if (!rc.isActionReady()) {
            return false;
        }
        return bite(rc, cat.getLocation()) || trap(rc, cat, rescue)
                || (rescue && block(rc, cat, kingLoc));
    }

    private static boolean bite(RobotController rc, MapLocation origin) throws GameActionException {
        for (int dx = 0; dx <= 1; dx++) {
            for (int dy = 0; dy <= 1; dy++) {
                MapLocation part = origin.translate(dx, dy);
                if (rc.canAttack(part)) {
                    rc.attack(part);
                    BotLog.log("CAT_HUNT_BITE round=" + rc.getRoundNum() + " rat=" + rc.getID()
                            + " at=" + part);
                    return true;
                }
            }
        }
        return false;
    }

    /** A cat trap on the tile next to us that is in front of the cat and nearest to it. */
    private static boolean trap(RobotController rc, RobotInfo cat, boolean rescue)
            throws GameActionException {
        int round = rc.getRoundNum();
        if (round - lastTrapRound < TRAP_INTERVAL) {
            return false;
        }
        // Cat traps are only legal in cooperation, or for a short while for the team that was
        // backstabbed; the engine has the final say through canPlaceCatTrap.
        if (!rc.isCooperation() && rc.getBackstabbingTeam() == rc.getTeam()) {
            return false;
        }
        boolean funded = rescue
                ? FightBudget.bankCoversDefence(rc, CAT_TRAP_COST)
                : FightBudget.bankHasSpare(rc, CAT_TRAP_COST);
        if (!funded) {
            return false;
        }
        MapLocation at = tileInFrontOfCat(rc, cat, TRAP_REACH_SQ, true, null);
        if (at == null) {
            return false;
        }
        rc.placeCatTrap(at);
        lastTrapRound = round;
        BotLog.spend(rc, "HUNT_CAT_TRAP", CAT_TRAP_COST, at);
        return true;
    }

    /** Dirt on the tile next to us that is in the cat's way, if this rat holds any. */
    private static boolean block(RobotController rc, RobotInfo cat, MapLocation kingLoc)
            throws GameActionException {
        if (rc.getDirt() <= 0) {
            return false;
        }
        MapLocation at = tileInFrontOfCat(rc, cat, FightTiles.CLOSE_SQ, false, kingLoc);
        if (at == null) {
            return false;
        }
        rc.placeDirt(at);
        BotLog.log("CAT_HUNT_BLOCK round=" + rc.getRoundNum() + " rat=" + rc.getID() + " at=" + at);
        return true;
    }

    /**
     * The tile next to this rat, inside the cat's field of view and within 'reachSq' of its body,
     * that is nearest the cat and can take a cat trap ('forTrap') or dirt. Dirt is never put in
     * the ring our own king needs clear.
     */
    private static MapLocation tileInFrontOfCat(RobotController rc, RobotInfo cat, int reachSq,
            boolean forTrap, MapLocation kingLoc) {
        MapLocation me = rc.getLocation();
        MapLocation origin = cat.getLocation();
        Direction catFacing = cat.getDirection();
        MapLocation best = null;
        int bestDist = reachSq + 1;
        for (int k = 1; k < FightTiles.STEPS.length; k++) {
            MapLocation at = me.add(FightTiles.STEPS[k]);
            int dist = RobotPlayer.bodyDistSq(at, origin);
            if (dist == 0 || dist >= bestDist || !catSees(origin, catFacing, at)) {
                continue;
            }
            boolean usable = forTrap
                    ? rc.canPlaceCatTrap(at)
                    : rc.canPlaceDirt(at) && (kingLoc == null
                            || BabyRatGeo.kingDist(at, kingLoc) > BabyRatGeo.KING_CLEAR_RING);
            if (usable) {
                bestDist = dist;
                best = at;
            }
        }
        return best;
    }

    private static boolean catSees(MapLocation origin, Direction catFacing, MapLocation at) {
        if (catFacing == null || catFacing == Direction.CENTER) {
            return true;
        }
        return origin.isWithinDistanceSquared(at, CAT_SIGHT_SQ, catFacing, CAT_SIGHT_ANGLE, true);
    }

    /** True if the cat's body covers 'at' after one or two steps straight ahead. */
    private static boolean inCatsPath(MapLocation origin, Direction catFacing, MapLocation at) {
        if (catFacing == null || catFacing == Direction.CENTER) {
            return false;
        }
        for (int steps = 1; steps <= 2; steps++) {
            int x = at.x - origin.x - catFacing.dx * steps;
            int y = at.y - origin.y - catFacing.dy * steps;
            if (x >= 0 && x <= 1 && y >= 0 && y <= 1) {
                return true;
            }
        }
        return false;
    }

    /** Moves to the best-scoring tile around the rat (see the class comment for the order). */
    private static void step(RobotController rc, RobotInfo cat, boolean rescue)
            throws GameActionException {
        if (!rc.isMovementReady()) {
            return;
        }
        MapLocation me = rc.getLocation();
        MapLocation origin = cat.getLocation();
        Direction catFacing = cat.getDirection();
        boolean ready = rc.isActionReady();
        Direction best = Direction.CENTER;
        int bestScore = tileScore(me, origin, catFacing, ready, rescue);
        for (int k = 1; k < FightTiles.STEPS.length; k++) {
            Direction dir = FightTiles.STEPS[k];
            if (!rc.canMove(dir)) {
                continue;
            }
            int score = tileScore(me.add(dir), origin, catFacing, ready, rescue);
            if (score > bestScore) {
                bestScore = score;
                best = dir;
            }
        }
        if (best != Direction.CENTER) {
            rc.move(best);
        }
    }

    static int tileScore(MapLocation at, MapLocation origin, Direction catFacing, boolean ready,
            boolean rescue) {
        int dist = Math.min(RobotPlayer.bodyDistSq(at, origin), FAR);
        boolean touching = dist <= FightTiles.NEXT_SQ;
        int hidden = catSees(origin, catFacing, at) ? 0 : 2;
        int clear = inCatsPath(origin, catFacing, at) ? 0 : 1;
        int strike;
        if (ready) {
            strike = touching ? 2 : dist <= TRAP_REACH_SQ ? 1 : 0;
        } else {
            strike = touching ? 0 : 2;
        }
        if (rescue) {
            return (ready ? strike * 4000 : 0) + hidden * 400 + clear * 200 + (FAR - dist);
        }
        return hidden * 4000 + clear * 2000 + strike * 400 + dist;
    }

    private static void face(RobotController rc, MapLocation origin) throws GameActionException {
        Direction toward = rc.getLocation().directionTo(origin);
        if (toward != null && toward != Direction.CENTER && toward != rc.getDirection()
                && rc.canTurn(toward)) {
            rc.turn(toward);
        }
    }

    private static void report(RobotController rc, boolean rescue, String what) {
        rc.setIndicatorString(rescue ? "cat rescue: " + what : "cat hunt: " + what);
        int round = rc.getRoundNum();
        if (round - lastLogRound < LOG_PERIOD) {
            return;
        }
        lastLogRound = round;
        BotLog.log("CAT_HUNT round=" + round + " rat=" + rc.getID() + " at=" + rc.getLocation()
                + " rescue=" + rescue + " mode=" + what);
    }
}
