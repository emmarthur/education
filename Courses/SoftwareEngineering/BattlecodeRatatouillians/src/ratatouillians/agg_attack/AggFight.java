package ratatouillians.agg_attack;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.baby_rat.BabyRat;
import ratatouillians.rat_king_defense.KingGuard;
import ratatouillians.team.BotLog;
import ratatouillians.team.SharedArrayLib;

/**
 * AggFight - every baby rat fights the enemy rats it meets, whatever its job is.
 *
 * Until now only the king hunters went looking for a fight and the other rats walked past enemy
 * rats (or were bitten from behind while collecting). Here any rat that knows of an enemy rat or
 * king (EnemyTracker) spends its turn on the fight:
 *
 *   1. bite the best enemy in reach (FightBite);
 *   2. step to the best of the nine tiles around it (FightTiles), pressing or backing off as the
 *      numbers say (FightStance);
 *   3. turn to face the enemy, so it stays in view and can be bitten next turn;
 *   4. bite again if the first bite was not possible and the step made one possible;
 *   5. otherwise trap the tile an approaching enemy has to cross (FightTrap).
 *
 * A rat within DEFEND_DIST_SQ of its own king while that king is calling for help (the focus
 * target in the shared array) is "defending": it is always bold, bites the king's target first
 * and goes for a tile it can bite from before a tile that is safe (FightTiles).
 *
 * The rat leaves the fight when: no enemy is known any more; it is boxed in by walls with no enemy
 * next to it; it has stood MAX_IDLE_TURNS turns without biting, being hurt or getting within two
 * tiles of an enemy (it then rests REST_ROUNDS before it may be drawn in again, so an enemy behind
 * a wall cannot hold our collectors in place); or there are not enough bytecodes left this turn.
 *
 * BabyRat calls EnemyTracker.update() before this, once a turn.
 */
public final class AggFight {

    /** A rat this close to its attacked king fights as a defender. */
    public static final int DEFEND_DIST_SQ = 36;

    /** An enemy within this distance is the one to face. */
    static final int FACE_NEAR_SQ = 4;

    /** Turns a rat may stand in a fight that is going nowhere. */
    static final int MAX_IDLE_TURNS = 6;

    /** Rounds the rat then stays out of fights it cannot reach. */
    static final int REST_ROUNDS = 8;

    private static final int LOG_PERIOD = 10;

    private static int idleTurns = 0;
    private static int restUntil = 0;
    private static int lastHealth = 0;
    private static int lastLogRound = -LOG_PERIOD;

    private AggFight() {
    }

    public static void reset() {
        idleTurns = 0;
        restUntil = 0;
        lastHealth = 0;
        lastLogRound = -LOG_PERIOD;
    }

    /**
     * Fights for one turn.
     *
     * @param tiles the map tiles sensed this turn (only read for our own traps; may be null)
     * @param kingLoc our nearest king, or null
     * @param leaveKingToHunters true for king hunters: an enemy king with no rats beside it is
     *        left to their own siege (trap ring first, then bites)
     * @return true when the rat spent its turn fighting, so the rest of its turn is skipped
     */
    public static boolean run(RobotController rc, MapInfo[] tiles, MapLocation kingLoc,
            boolean leaveKingToHunters) throws GameActionException {
        if (!mayFight(rc, leaveKingToHunters)) {
            return false;
        }
        MapLocation me = rc.getLocation();
        MapLocation focus = focusOfKing(rc, me, kingLoc);
        boolean defending = focus != null && me.distanceSquaredTo(kingLoc) <= DEFEND_DIST_SQ;
        if (!defending && sittingOut(rc, me)) {
            return false;
        }
        if (EnemyTracker.nearestSeen == null && !lookForRemembered(rc, me)) {
            return false;
        }

        int stance = stance(rc, defending);
        boolean bit = FightBite.bite(rc, focus, stance);
        if (EnemyTracker.hasEnemies()) {
            bit |= moveAndStrike(rc, tiles, focus, stance, defending);
        }
        noteProgress(rc, bit, defending);
        report(rc, stance, defending);
        return true;
    }

    /** Is there a fight for this rat, and can it take part this turn? */
    private static boolean mayFight(RobotController rc, boolean leaveKingToHunters) {
        if (!EnemyTracker.hasEnemies() || rc.isBeingCarried() || rc.isBeingThrown()) {
            idleTurns = 0;
            return false;
        }
        if (leaveKingToHunters && EnemyTracker.enemyRats == 0) {
            return false;
        }
        return FightBudget.has(FightBudget.LIGHT_FIGHT);
    }

    /** True while the rat is resting from a fight it could not reach, or is walled off from it. */
    private static boolean sittingOut(RobotController rc, MapLocation me) throws GameActionException {
        return rc.getRoundNum() < restUntil || boxedIn(rc, me);
    }

    /**
     * Steps 2-5 of the turn: step, face the enemy, bite if the step made a bite possible,
     * otherwise trap the approach. Returns true if the rat bit.
     */
    private static boolean moveAndStrike(RobotController rc, MapInfo[] tiles, MapLocation focus,
            int stance, boolean defending) throws GameActionException {
        step(rc, tiles, stance, defending);
        faceTheFight(rc);
        boolean bit = false;
        if (rc.isActionReady() && FightBudget.has(FightBudget.LIGHT_FIGHT)) {
            EnemyTracker.update(rc, rc.senseNearbyRobots());
            bit = FightBite.bite(rc, focus, stance);
        }
        if (rc.isActionReady() && EnemyTracker.hasEnemies()) {
            FightTrap.towardEnemy(rc, nearestTo(rc.getLocation()));
        }
        return bit;
    }

    private static int stance(RobotController rc, boolean defending) {
        int enemies = EnemyTracker.enemyRats + EnemyTracker.enemyKings;
        return FightStance.decide(
                EnemyTracker.allyRats,
                enemies,
                rc.getHealth() + EnemyTracker.allyHealth,
                EnemyTracker.enemyHealth,
                rc.getRawCheese(),
                EnemyTracker.enemyRats == 0 && EnemyTracker.enemyKings == 1,
                defending);
    }

    /** The enemy our king wants bitten, or null when the king is quiet or too far to matter. */
    private static MapLocation focusOfKing(RobotController rc, MapLocation me, MapLocation kingLoc)
            throws GameActionException {
        if (kingLoc == null || me.distanceSquaredTo(kingLoc) > KingGuard.RECALL_DIST_SQ) {
            return null;
        }
        return SharedArrayLib.readFocusTarget(rc, kingLoc);
    }

    /** Walls on all three tiles ahead and no enemy to bite: the enemy is on the other side. */
    private static boolean boxedIn(RobotController rc, MapLocation me) throws GameActionException {
        if (EnemyTracker.nearestEnemyDist(me) <= FightTiles.NEXT_SQ) {
            return false;
        }
        Direction facing = rc.getDirection();
        return isWall(rc, me.add(facing))
                && isWall(rc, me.add(facing.rotateLeft()))
                && isWall(rc, me.add(facing.rotateRight()));
    }

    private static boolean isWall(RobotController rc, MapLocation at) throws GameActionException {
        return rc.canSenseLocation(at) && rc.senseMapInfo(at).isWall();
    }

    /**
     * No enemy in view, only remembered ones: turn to where the nearest was and look again.
     * Returns false if nothing is there any more.
     */
    private static boolean lookForRemembered(RobotController rc, MapLocation me)
            throws GameActionException {
        MapLocation last = EnemyTracker.nearestKnown;
        Direction toward = last == null ? null : me.directionTo(last);
        if (toward == null || toward == Direction.CENTER || toward == rc.getDirection()
                || !rc.canTurn(toward)) {
            return true;
        }
        rc.turn(toward);
        EnemyTracker.update(rc, rc.senseNearbyRobots());
        return EnemyTracker.hasEnemies();
    }

    /** Moves to the best tile around the rat; a bold rat with no way forward uses pathfinding. */
    private static void step(RobotController rc, MapInfo[] tiles, int stance, boolean defending)
            throws GameActionException {
        if (!rc.isMovementReady() || !FightBudget.has(FightBudget.FULL_FIGHT)) {
            return;
        }
        int best = FightTiles.choose(rc, tiles, stance, defending);
        if (best == 0) {
            pressOn(rc, stance);
            return;
        }
        Direction dir = FightTiles.STEPS[best];
        if (!rc.canMove(dir)) {
            return;
        }
        turnIntoStep(rc, best, dir);
        rc.move(dir);
    }

    /** No tile around the rat is better than its own: a bold rat far from the enemy walks to it. */
    private static void pressOn(RobotController rc, int stance) throws GameActionException {
        if (stance == FightStance.BOLD
                && FightTiles.nearestEnemyDistAt(0) > FightTiles.CLOSE_SQ
                && EnemyTracker.nearestKnown != null) {
            BabyRat.moveToward(rc, EnemyTracker.nearestKnown);
        }
    }

    /**
     * A forward step is cheaper than a sideways one: turn into the step when that also keeps the
     * nearest enemy in front of us.
     */
    private static void turnIntoStep(RobotController rc, int best, Direction dir)
            throws GameActionException {
        MapLocation enemy = FightTiles.nearestEnemyAt(best);
        if (enemy != null && dir != rc.getDirection()
                && FightTiles.tileAt(best).directionTo(enemy) == dir && rc.canTurn(dir)) {
            rc.turn(dir);
        }
    }

    /** Faces an enemy that is on top of us, otherwise the middle of the enemies nearby. */
    private static void faceTheFight(RobotController rc) throws GameActionException {
        MapLocation me = rc.getLocation();
        MapLocation nearest = nearestTo(me);
        if (nearest == null) {
            return;
        }
        MapLocation look = me.distanceSquaredTo(nearest) <= FACE_NEAR_SQ
                ? nearest
                : EnemyTracker.centreOfEnemies(me, FightTiles.CLOSE_SQ);
        Direction toward = look == null ? null : me.directionTo(look);
        if (toward != null && toward != Direction.CENTER && toward != rc.getDirection()
                && rc.canTurn(toward)) {
            rc.turn(toward);
        }
    }

    private static MapLocation nearestTo(MapLocation from) {
        MapLocation best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int e = EnemyTracker.enemyCount; --e >= 0;) {
            int d = from.distanceSquaredTo(EnemyTracker.enemyLoc[e]);
            if (d < bestDist) {
                bestDist = d;
                best = EnemyTracker.enemyLoc[e];
            }
        }
        return best;
    }

    /** Counts the turns this fight has gone nowhere and rests the rat when there are too many. */
    private static void noteProgress(RobotController rc, boolean bit, boolean defending) {
        int health = rc.getHealth();
        boolean hurt = health < lastHealth;
        lastHealth = health;
        boolean inContact = EnemyTracker.nearestEnemyDist(rc.getLocation()) <= FightTiles.CLOSE_SQ;
        if (bit || hurt || inContact || defending) {
            idleTurns = 0;
            return;
        }
        if (++idleTurns >= MAX_IDLE_TURNS) {
            idleTurns = 0;
            restUntil = rc.getRoundNum() + REST_ROUNDS;
        }
    }

    private static void report(RobotController rc, int stance, boolean defending) {
        rc.setIndicatorString("fight: " + FightStance.name(stance) + (defending ? " (defending king)" : ""));
        int round = rc.getRoundNum();
        if (round - lastLogRound < LOG_PERIOD) {
            return;
        }
        lastLogRound = round;
        BotLog.log("AGG_FIGHT round=" + round + " rat=" + rc.getID() + " at=" + rc.getLocation()
                + " stance=" + FightStance.name(stance) + " allies=" + EnemyTracker.allyRats
                + " enemies=" + (EnemyTracker.enemyRats + EnemyTracker.enemyKings)
                + " defending=" + defending);
    }
}
