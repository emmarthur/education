package ratatouillians.enemy_king;

import battlecode.common.Clock;
import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.cats.CatFighter;
import ratatouillians.cheese.BabyRatExplore;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.BotLog;

/** Scouts, surrounds, traps, and bites enemy rat kings. */
public final class BabyRatHunter {

    private static MapLocation lastEnemyKing;
    private static int lastEnemyKingRound = -1;
    private static MapLocation hunterScoutTarget;
    private static int hunterScoutPhase;

    // Different hunters prefer different positions around the enemy King.
    private static final Direction[] SURROUND_DIRECTIONS = {
            Direction.NORTH,
            Direction.NORTHEAST,
            Direction.EAST,
            Direction.SOUTHEAST,
            Direction.SOUTH,
            Direction.SOUTHWEST,
            Direction.WEST,
            Direction.NORTHWEST
    };

    private BabyRatHunter() {
    }

    public static void reset() {
        lastEnemyKing = null;
        lastEnemyKingRound = -1;
        hunterScoutTarget = null;
        hunterScoutPhase = 0;
    }

    public static void runKingHunter(RobotController rc, int spawnIndex)
            throws GameActionException {
        runKingHunter(rc, spawnIndex, rc.senseNearbyRobots());
    }

    public static void runKingHunter(
            RobotController rc, int spawnIndex, RobotInfo[] robots)
            throws GameActionException {

        BabyRat.bytecodePhase = "hunter target scan";

        MapLocation visibleKing =
                findEnemyKing(robots, rc.getTeam().opponent());

        if (visibleKing != null) {
            lastEnemyKing = visibleKing;
            lastEnemyKingRound = rc.getRoundNum();
        }

        // Rat traps go around the enemy king first; biting waits until the ring is finished
        // (or traps are unaffordable). See BabyRatKingTraps / KingTrapRing.
        BabyRat.bytecodePhase = "hunter trap placement";

        BabyRatKingTraps.Step traps = BabyRatKingTraps.run(rc, visibleKing);

        if (traps.placed) {
            return;
        }

        if (traps.bitesAllowed) {
            BabyRat.bytecodePhase = "hunter attack";

            if (attackAndLog(rc, visibleKing)) {
                return;
            }
        }

        // Target selection: walk to the next ring tile that needs a trap, else pursue / scout.
        BabyRat.bytecodePhase = "hunter target selection";

        MapLocation target = traps.walkTo != null
                ? traps.walkTo
                : pursuitOrScoutTarget(rc, visibleKing, spawnIndex, robots);

        BabyRat.bytecodePhase = "hunter status log";

        logStatus(rc, visibleKing, target);

        BabyRat.Nav.clearLeash();

        stepTowardTarget(rc, target);

        trapOrBiteAfterMove(rc, visibleKing);
    }

    /** After moving, a trap or bite on the visible king may now be in reach. */
    private static void trapOrBiteAfterMove(RobotController rc, MapLocation visibleKing)
            throws GameActionException {
        if (visibleKing == null || !rc.isActionReady()) {
            return;
        }
        BabyRatKingTraps.Step after = BabyRatKingTraps.run(rc, visibleKing);
        if (!after.placed && after.bitesAllowed) {
            attackAndLog(rc, visibleKing);
        }
    }

    private static boolean attackAndLog(RobotController rc, MapLocation visibleKing)
            throws GameActionException {
        if (!tryAttackVisibleKing(rc, visibleKing)) {
            return false;
        }
        BotLog.log(
                "KING_HUNTER_ATTACK round=" + rc.getRoundNum()
                        + " rat=" + rc.getID()
                        + " enemyKing=" + visibleKing);
        return true;
    }

    private static boolean tryAttackVisibleKing(
            RobotController rc, MapLocation visibleKing)
            throws GameActionException {

        if (visibleKing == null || !rc.isActionReady()) {
            return false;
        }

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {

                MapLocation tile = visibleKing.translate(dx, dy);

                if (rc.canAttack(tile)) {
                    rc.attack(tile);
                    return true;
                }
            }
        }

        return false;
    }

    private static MapLocation pursuitOrScoutTarget(
            RobotController rc,
            MapLocation visibleKing,
            int spawnIndex,
            RobotInfo[] robots) throws GameActionException {

        if (visibleKing != null) {
            return closestEnemyKingTile(rc, visibleKing);
        }

        if (lastEnemyKing != null) {

            int age = rc.getRoundNum() - lastEnemyKingRound;

            if (age <= 25) {

                if (rc.canSenseLocation(lastEnemyKing)
                        && findEnemyKing(
                        robots, rc.getTeam().opponent()) == null) {

                    lastEnemyKing = null;

                } else {
                    return lastEnemyKing;
                }

            } else {
                lastEnemyKing = null;
            }
        }

        return nextScoutWaypoint(rc, spawnIndex);
    }

    private static MapLocation nextScoutWaypoint(
            RobotController rc, int spawnIndex) throws GameActionException {

        if (hunterScoutTarget == null
                || rc.getLocation().distanceSquaredTo(
                hunterScoutTarget) <= 9) {

            int width = rc.getMapWidth();
            int height = rc.getMapHeight();

            int hunterNumber =
                    spawnIndex
                            - BabyRat.NUM_EXPLORERS
                            - CatFighter.NUM_FIGHTERS;

            // Check where the map's symmetry says the enemy king is first.
            MapLocation[] guesses = EnemyKingGuess.candidates(
                    width, height, SharedArrayLib.readKingLocation(rc));

            int[][] waypoints = new int[guesses.length + 4][];
            for (int g = 0; g < guesses.length; g++) {
                waypoints[g] = new int[] {guesses[g].x, guesses[g].y};
            }
            int[][] corners = {
                    {width - 3, 2},
                    {width - 3, height - 3},
                    {2, height - 3},
                    {2, 2}
            };
            System.arraycopy(corners, 0, waypoints, guesses.length, 4);

            int index =
                    (hunterScoutPhase + hunterNumber - 1)
                            % waypoints.length;

            hunterScoutTarget =
                    new MapLocation(
                            waypoints[index][0],
                            waypoints[index][1]);

            hunterScoutPhase++;
        }

        return hunterScoutTarget;
    }

    private static void logStatus(
            RobotController rc,
            MapLocation visibleKing,
            MapLocation target) {

        if (rc.getRoundNum() % 5 != 0) {
            return;
        }

        BotLog.log(
                "KING_HUNTER_STATUS round=" + rc.getRoundNum()
                        + " rat=" + rc.getID()
                        + " location=" + rc.getLocation()
                        + " health=" + rc.getHealth()
                        + " target=" + target
                        + " enemyKing=" + visibleKing);
    }

    private static void stepTowardTarget(
            RobotController rc, MapLocation target)
            throws GameActionException {

        BabyRat.bytecodePhase = "hunter digging";

        if (BabyRatExplore.digOrWait(rc, target)) {
            return;
        }

        BabyRat.bytecodePhase = "hunter navigation";

        Direction direction =
                ratatouillians.pathfinding.Nav.nextStepDirection(
                        rc, target);

        if (direction == null
                || (RobotPlayer.trackBytecodes
                && Clock.getBytecodesLeft() < 5000)) {
            return;
        }

        BabyRat.bytecodePhase = "hunter move";

        if (rc.getDirection() != direction
                && rc.canTurn(direction)) {
            rc.turn(direction);
        }

        if (rc.canMove(direction)) {
            rc.move(direction);
        }
    }

    private static MapLocation findEnemyKing(
            RobotInfo[] robots, Team enemyTeam) {

        if (robots != null) {

            for (RobotInfo robot : robots) {

                if (robot.getTeam() == enemyTeam
                        && robot.getType() == UnitType.RAT_KING) {

                    return robot.getLocation();
                }
            }
        }

        return null;
    }

    /**
     * UPDATED: Distributes hunters around the enemy King
     * instead of always selecting the nearest tile.
     */
    private static MapLocation closestEnemyKingTile(
            RobotController rc, MapLocation center) throws GameActionException {

        MapLocation here = rc.getLocation();

        MapLocation free = freeSurroundTile(rc, center, here);
        if (free != null) {
            return free;
        }

        // Fallback to the original closest-tile behavior.
        MapLocation best = null;
        int bestDistance = Integer.MAX_VALUE;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {

                MapLocation tile = center.translate(dx, dy);

                if (!rc.onTheMap(tile)) {
                    continue;
                }

                int distance = here.distanceSquaredTo(tile);

                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = tile;
                }
            }
        }

        return best;
    }

    /** First on-map tile around the king (rotated by rat ID) that no other robot stands on. */
    private static MapLocation freeSurroundTile(
            RobotController rc, MapLocation center, MapLocation here) throws GameActionException {
        int start = Math.floorMod(
                rc.getID(), SURROUND_DIRECTIONS.length);

        for (int i = 0; i < SURROUND_DIRECTIONS.length; i++) {

            Direction direction =
                    SURROUND_DIRECTIONS[
                            (start + i) % SURROUND_DIRECTIONS.length];

            MapLocation tile = center.add(direction);

            if (!rc.onTheMap(tile)) {
                continue;
            }

            // Avoid positions already occupied by other robots.
            if (rc.canSenseLocation(tile)
                    && rc.senseRobotAtLocation(tile) != null
                    && !tile.equals(here)) {
                continue;
            }

            return tile;
        }
        return null;
    }
}