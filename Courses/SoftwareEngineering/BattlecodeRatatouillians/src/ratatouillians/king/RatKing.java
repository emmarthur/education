package ratatouillians.king;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.DirtLib;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.BotLog;

/**
 * RatKing - helper class for a rat king. Holds the king's spec constants and a model of its
 * cooldowns, and wraps king actions (move, turn, sense, shared array, squeak, spawn a baby
 * rat, and more) so RobotPlayer can call them. Each king robot has its own copy.
 */

public class RatKing {

    /** Engine type for this unit — use for stats instead of hard-coding the spec PDF. */
    public static final UnitType UNIT_TYPE = UnitType.RAT_KING;

    /**
     * Max HP when a king is formed from baby rats ({@link #clampUpgradedHealth}).
     * Not on {@link UnitType}; starting kings use {@link UnitType#RAT_KING#getHealth()}.
     */
    public static final int MAX_UPGRADED_HEALTH = 600;

    // Rat king stats from UnitType (always matches the live game).
    public static final int FOOTPRINT_SIZE = UNIT_TYPE.getSize();
    public static final int STARTING_HEALTH = UNIT_TYPE.getHealth();
    public static final int MOVEMENT_COOLDOWN_COST = UNIT_TYPE.getMovementCooldown();
    public static final int VISION_ARC_DEGREES = UNIT_TYPE.getVisionAngle();
    public static final int VISION_RANGE_SQUARED = UNIT_TYPE.getVisionRadiusSquared();
    public static final int BYTECODE_LIMIT_PER_TURN = UNIT_TYPE.getBytecodeLimit();

    // Global rules from GameConstants (shared by all unit types).
    public static final int TURNING_COOLDOWN_COST = GameConstants.TURNING_COOLDOWN;
    public static final int COOLDOWN_DECAY_PER_ROUND = GameConstants.COOLDOWNS_PER_TURN;
    public static final int ACTION_COOLDOWN_THRESHOLD = GameConstants.COOLDOWN_LIMIT;
    public static final int CHEESE_UPKEEP = GameConstants.RAT_KING_CHEESE_CONSUMPTION;
    public static final int STARVATION_DAMAGE = GameConstants.RAT_KING_HEALTH_LOSS;
    public static final int SQUEAK_RADIUS_SQUARED = GameConstants.SQUEAK_RADIUS_SQUARED;
    public static final int SQUEAK_LIFETIME = GameConstants.MESSAGE_ROUND_DURATION;
    public static final int BASE_SPAWN_COST = GameConstants.BUILD_ROBOT_BASE_COST;
    public static final int SPAWN_COST_INCREMENT = GameConstants.BUILD_ROBOT_COST_INCREASE;
    public static final int SPAWN_COST_GROUP_SIZE = GameConstants.NUM_ROBOTS_FOR_COST_INCREASE;
    public static final int SPAWN_ACTION_COOLDOWN = GameConstants.BUILD_ROBOT_COOLDOWN;
    public static final int MAX_KING_COUNT = GameConstants.MAX_NUMBER_OF_RAT_KINGS;
    public static final int STARTING_KING_COUNT = GameConstants.NUMBER_INITIAL_RAT_KINGS;

    // -------------------------------------------------------------------------
    // Cheese management settings
    // -------------------------------------------------------------------------

    /** Minimum global cheese that optional actions should leave available. */
    public static final int MIN_CHEESE_RESERVE = 50;

    /** Minimum number of rounds between successful trap placements by this king. */
    public static final int TRAP_INTERVAL = 20;

    /**
     * Cat-trap cost assumption. Verify against the installed Battlecode engine
     * before relying on this value for exact reserve protection.
     */
    public static final int CAT_TRAP_COST = 10;

    /**
     * Rat-trap cost from {@link TrapType#RAT_TRAP#buildCost} (20 cheese in Battlecode 2026).
     */
    public static final int RAT_TRAP_COST = battlecode.common.TrapType.RAT_TRAP.buildCost;

    // -------------------------------------------------------------------------
    // Per-king instance state (mirrors what we care about between turns in our bot)
    // -------------------------------------------------------------------------

    /** Current hit points (engine also tracks HP; keep in sync when you wire this up). */
    private int health = STARTING_HEALTH;

    /** Upper bound for {@link #setHealth(int)}. */
    private int maxHealth = MAX_UPGRADED_HEALTH;

    /** Our model of movement cooldown; compare to {@link #ACTION_COOLDOWN_THRESHOLD}. */
    private int movementCooldown;

    /** Our model of turning cooldown. */
    private int turningCooldown;

    /** Which way the king faces; affects spawn direction and some actions. */
    private Direction facing = Direction.NORTH;

    /** This robot's ID from the engine ({@link RobotController#getID()}). */
    private int robotId;

    /** Spec: at most one squeak per turn — we track that locally. */
    private boolean squeakedThisTurn;

    /** Round when this king last successfully placed a trap. */
    private int lastTrapRound = -TRAP_INTERVAL;

    /**
     * All eight possible spawning directions.
     * Used when the Rat King attempts to create a Baby Rat.
     */
    private static final Direction[] DIRECTIONS = {
            Direction.NORTH,
            Direction.NORTHEAST,
            Direction.EAST,
            Direction.SOUTHEAST,
            Direction.SOUTH,
            Direction.SOUTHWEST,
            Direction.WEST,
            Direction.NORTHWEST
    };

    /** Shared-array slot where the king publishes how many baby rats it has spawned (1 = first rat). */
    public static final int SHARED_SPAWN_COUNT = SharedArrayLib.RESERVED_SPAWN_COUNT_INDEX;

    /** Shared-array slot identifying the latest baby rat assigned to mine exploration. */
    public static final int SHARED_EXPLORER_SPAWN_COUNT =
            SharedArrayLib.RESERVED_EXPLORER_SPAWN_COUNT_INDEX;

    /** Default constructor; call {@link #beginTurn()} each turn if you use squeak tracking. */
    public RatKing() {
    }

    /**
     * @param robotId engine-assigned ID from {@link RobotController#getID()}
     */
    public RatKing(int robotId) {
        this.robotId = robotId;
    }

    // -------------------------------------------------------------------------
    // Getters / setters for attributes (for tests and debugging)
    // -------------------------------------------------------------------------

    public int getFootprintSize() {
        return FOOTPRINT_SIZE;
    }

    public int getHealth() {
        return health;
    }

    /** Clamps health to [0, {@link #getMaxHealth()}]. */
    public void setHealth(int health) {
        this.health = Math.min(Math.max(health, 0), maxHealth);
    }

    public int getMaxHealth() {
        return maxHealth;
    }

    public int getMovementCooldown() {
        return movementCooldown;
    }

    public void setMovementCooldown(int movementCooldown) {
        this.movementCooldown = movementCooldown;
    }

    public int getTurningCooldown() {
        return turningCooldown;
    }

    public void setTurningCooldown(int turningCooldown) {
        this.turningCooldown = turningCooldown;
    }

    public int getVisionArcDegrees() {
        return VISION_ARC_DEGREES;
    }

    /** Integer radius passed to {@code rc.senseNearby*()} (equals √{@link #VISION_RANGE_SQUARED}). */
    public int getVisionRange() {
        return (int) Math.sqrt(VISION_RANGE_SQUARED);
    }

    public Direction getFacing() {
        return facing;
    }

    public void setFacing(Direction facing) {
        this.facing = facing;
    }

    public int getRobotId() {
        return robotId;
    }

    public void setRobotId(int robotId) {
        this.robotId = robotId;
    }

    public int getBytecodeLimitPerTurn() {
        return BYTECODE_LIMIT_PER_TURN;
    }

    // -------------------------------------------------------------------------
    // Pure helpers (no RobotController — easy to unit test)
    // -------------------------------------------------------------------------

    /** Whether the king is allowed to move this turn given our cooldown counter. */
    public static boolean canMoveAfterCooldown(int movementCooldown) {
        return movementCooldown < ACTION_COOLDOWN_THRESHOLD;
    }

    /** Whether the king is allowed to turn this turn given our cooldown counter. */
    public static boolean canTurnAfterCooldown(int turningCooldown) {
        return turningCooldown < ACTION_COOLDOWN_THRESHOLD;
    }

    /** When baby rats merge into a new king, total HP cannot exceed {@link #MAX_UPGRADED_HEALTH}. */
    public static int clampUpgradedHealth(int summedHealth) {
        return Math.min(summedHealth, MAX_UPGRADED_HEALTH);
    }

    /** {@code true} if we have not squeaked yet this turn. */
    public boolean canSqueakThisTurn() {
        return !squeakedThisTurn;
    }

    /** Marks the once-per-turn squeak used when an external helper squeaks on our behalf. */
    public void markSqueakedThisTurn() {
        squeakedThisTurn = true;
    }

    /**
     * Checks whether an action can be paid for while preserving the
     * minimum global cheese reserve.
     */
    public boolean canAffordAction(RobotController rc, int actionCost) {

        if (actionCost < 0) {
            return false;
        }

        return rc.getGlobalCheese() >= actionCost + MIN_CHEESE_RESERVE;
    }

    /**
     * A rat trap earns no cheese, so on top of the minimum reserve it may only be paid for out of
     * cheese the kings will not need to eat before the match ends.
     */
    public boolean canAffordRatTrap(RobotController rc) throws GameActionException {
        return canAffordAction(rc, RAT_TRAP_COST) && UpkeepBudget.canSpend(rc, RAT_TRAP_COST);
    }

    /**
     * A cat trap is the king's defence against a cat it can see: on top of the minimum reserve it
     * must leave the kings UpkeepBudget.ESSENTIAL_ROUNDS of food.
     */
    public boolean canAffordCatTrap(RobotController rc) throws GameActionException {
        return canAffordAction(rc, CAT_TRAP_COST)
                && UpkeepBudget.canSpendOnEssentials(rc, CAT_TRAP_COST);
    }

    /**
     * Calculates the spawning cost using the number of living Baby Rats.
     *
     * The caller must provide the current living count, not the total
     * number of rats spawned since the match began.
     */
    public static int calculateSpawnCost(int livingBabyRats) {

        int count = Math.max(0, livingBabyRats);

        return BASE_SPAWN_COST
                + (count / SPAWN_COST_GROUP_SIZE) * SPAWN_COST_INCREMENT;
    }

    /** Checks whether the trap-placement interval has elapsed. */
    public boolean canPlaceTrapThisRound(int currentRound) {
        return currentRound - lastTrapRound >= TRAP_INTERVAL;
    }

    /** Call at the start of each turn to reset the once-per-turn squeak flag. */
    public void beginTurn() {

        squeakedThisTurn = false;

        // Mirror the engine: all cooldowns drop by 10 at the start of each round.
        movementCooldown = Math.max(0, movementCooldown - COOLDOWN_DECAY_PER_ROUND);
        turningCooldown = Math.max(0, turningCooldown - COOLDOWN_DECAY_PER_ROUND);
    }

    // -------------------------------------------------------------------------
    // Spec functions 1–5 (delegate to RobotController when in a real match)
    // -------------------------------------------------------------------------

    /**
     * Function 1: move the entire 3×3 body one tile.
     * Does nothing if cooldown is too high or {@code rc.canMove(direction)} is false.
     */
    public void move(RobotController rc, Direction direction) throws GameActionException {

        if (!canMoveAfterCooldown(movementCooldown)) {
            return;
        }

        if (rc.canMove(direction)) {
            rc.move(direction);
            movementCooldown += MOVEMENT_COOLDOWN_COST;
            facing = direction;
        }
    }

    /**
     * Function 2: change facing without moving.
     * Does nothing if turn cooldown is too high or {@code rc.canTurn(direction)} is false.
     */
    public void turn(RobotController rc, Direction direction) throws GameActionException {

        if (!canTurnAfterCooldown(turningCooldown)) {
            return;
        }

        if (rc.canTurn(direction)) {
            rc.turn(direction);
            turningCooldown += TURNING_COOLDOWN_COST;
            facing = direction;
        }
    }

    /**
     * Function 3 (robots): sense enemy and allied robots within {@link #getVisionRange()}.
     * 360° vision is handled by the engine for rat kings.
     */
    public RobotInfo[] senseNearbyRobots(RobotController rc) throws GameActionException {
        return rc.senseNearbyRobots(getVisionRange());
    }

    /**
     * Function 3 (map): sense walls, dirt, cheese, traps, etc. within vision range.
     */
    public MapInfo[] senseNearbyMapLocations(RobotController rc) throws GameActionException {
        return rc.senseNearbyMapInfos(getVisionRange());
    }

    /**
     * Function 4: read one slot of the team's shared array (64 integers, 0–1023).
     * Only rat kings may write; any rat may read.
     */
    public int readSharedArray(RobotController rc, int index) throws GameActionException {
        return rc.readSharedArray(index);
    }

    /**
     * Function 4: write one shared-array slot (rat kings only — engine enforces role).
     */
    public void writeSharedArray(RobotController rc, int index, int value) throws GameActionException {
        rc.writeSharedArray(index, value);
    }

    /**
     * Function 5: broadcast a squeak to nearby allies and cats.
     * At most once per turn; call {@link #beginTurn()} when a new turn starts.
     */
    public void squeak(RobotController rc, int messageContent) throws GameActionException {

        if (!canSqueakThisTurn()) {
            return;
        }

        rc.squeak(messageContent);
        squeakedThisTurn = true;
    }

    // -------------------------------------------------------------------------
    // Baby Rat spawning functionality
    // -------------------------------------------------------------------------

    /**
     * Function 6: spawn a Baby Rat.
     *
     * Attempts to spawn one Baby Rat per turn whenever spawning is permitted.
     * Checks all eight directions around the Rat King.
     * Spawns at the first valid location.
     *
     * @param rc the RobotController connected to the game engine
     * @return true if a Baby Rat was successfully spawned; false otherwise
     */
    public boolean spawnBabyRat(RobotController rc) throws GameActionException {

        /*
         * This overload preserves the original RobotPlayer interface.
         *
         * Without a verified living Baby Rat count, we cannot calculate
         * the exact dynamic spawning cost. We therefore use a conservative
         * minimum-cheese threshold and let canBuildRat() enforce the
         * engine's actual affordability rules.
         */
        if (!canAffordAction(rc, BASE_SPAWN_COST)) {
            return false;
        }

        return spawnBabyRatAtValidLocation(rc);
    }

    /**
     * Spawns a Baby Rat using the current living Baby Rat count.
     *
     * Use this overload when RobotPlayer can supply an accurate count.
     */
    public boolean spawnBabyRat(RobotController rc, int livingBabyRats)
            throws GameActionException {

        int spawnCost = calculateSpawnCost(livingBabyRats);

        if (!canAffordAction(rc, spawnCost)) {
            return false;
        }

        return spawnBabyRatAtValidLocation(rc);
    }

    /**
     * Finds a valid spawning location and attempts to build one Baby Rat.
     */
    private boolean spawnBabyRatAtValidLocation(RobotController rc)
            throws GameActionException {

        MapLocation kingLocation = rc.getLocation();

        // Try all eight spawning directions.
        for (Direction dir : DIRECTIONS) {

            // Check a location two tiles away.
            MapLocation spawnLocation =
                    kingLocation.add(dir).add(dir);

            // Check if spawning is allowed.
            if (rc.canBuildRat(spawnLocation)) {

                // Spawn a Baby Rat.
                int cost = rc.getCurrentRatCost();
                rc.buildRat(spawnLocation);
                BotLog.spend(rc, "SPAWN", cost, spawnLocation);

                BotLog.log(
                        "SUCCESS: Rat King spawned a Baby Rat at "
                                + spawnLocation
                                + " | Remaining cheese: "
                                + rc.getGlobalCheese()
                );

                // Only attempt one successful spawn per turn.
                return true;
            }
        }

        // No valid spawning location was found.
        return false;
    }

    /**
     * Spawns a Baby Rat at an explicit pre-selected safe tile (used by T5 to avoid spawning
     * directly into enemy arms).
     */
    public boolean spawnBabyRatAt(RobotController rc, MapLocation spawnLocation)
            throws GameActionException {
        if (rc == null || spawnLocation == null || !canAffordAction(rc, BASE_SPAWN_COST)) {
            return false;
        }
        if (rc.canBuildRat(spawnLocation)) {
            int cost = rc.getCurrentRatCost();
            rc.buildRat(spawnLocation);
            BotLog.spend(rc, "SPAWN", cost, spawnLocation);
            BotLog.log(
                    "SUCCESS: Rat King spawned a Baby Rat at "
                            + spawnLocation
                            + " | Remaining cheese: "
                            + rc.getGlobalCheese());
            return true;
        }
        return false;
    }

    /**
     * T11: build at {@code spawnLocation} without the peacetime cheese reserve. The caller
     * already applied the danger-spawn bank floor.
     */
    public boolean spawnBabyRatForced(RobotController rc, MapLocation spawnLocation)
            throws GameActionException {
        if (rc == null || spawnLocation == null || !rc.canBuildRat(spawnLocation)) {
            return false;
        }
        int cost = rc.getCurrentRatCost();
        rc.buildRat(spawnLocation);
        BotLog.spend(rc, "DANGER_SPAWN", cost, spawnLocation);
        BotLog.log(
                "SUCCESS: Rat King spawned a Baby Rat at "
                        + spawnLocation
                        + " | Remaining cheese: "
                        + rc.getGlobalCheese());
        return true;
    }

    /** T11: first buildable two-tile step, without the peacetime cheese reserve. */
    public boolean spawnBabyRatForced(RobotController rc) throws GameActionException {
        if (rc == null) {
            return false;
        }
        MapLocation kingLocation = rc.getLocation();
        for (Direction dir : DIRECTIONS) {
            MapLocation spawnLocation = kingLocation.add(dir).add(dir);
            if (spawnBabyRatForced(rc, spawnLocation)) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // Function 7: Pick up cheese
    // -------------------------------------------------------------------------

    /**
     * Pick up cheese from tiles occupied by the Rat King's 3×3 body.
     * Collected cheese is added directly to the team's global cheese storage.
     */
    public void pickUpCheese(RobotController rc) throws GameActionException {
        // TODO: Implement cheese collection.
    }

    // -------------------------------------------------------------------------
    // Function 8: Bite enemies
    // -------------------------------------------------------------------------

    /**
     * Bite an enemy robot within attack range.
     * Uses the same damage rules as Baby Rats.
     */
    public void biteEnemy(RobotController rc, MapLocation target)
            throws GameActionException {
        tryBiteEnemy(rc, target);
    }

    /**
     * Attempts to bite an enemy robot at {@code target}; returns true if an attack fired.
     */
    public boolean tryBiteEnemy(RobotController rc, MapLocation target)
            throws GameActionException {
        if (rc == null || target == null || !rc.isActionReady()) {
            return false;
        }
        if (rc.canAttack(target)) {
            rc.attack(target);
            BotLog.log(
                    "Round " + rc.getRoundNum()
                            + " | King bit enemy at " + target);
            return true;
        }
        return false;
    }

    /**
     * T3: Attempts to bite {@code target}, optionally spending {@code cheeseToSpend} for
     * {@code ceil(sqrt(cheeseToSpend))} bonus damage, and logs HP / cheese / lethal / carrier tags.
     */
    public boolean tryBiteEnemy(
            RobotController rc, RobotInfo target, int cheeseToSpend)
            throws GameActionException {
        if (rc == null || target == null || !rc.isActionReady()) {
            return false;
        }
        MapLocation loc = target.getLocation();
        // Cheese for extra damage only comes out of what the kings will not need to eat.
        int cheese = cheeseToSpend > 0 && UpkeepBudget.canSpend(rc, cheeseToSpend) ? cheeseToSpend : 0;
        if (!performBite(rc, loc, cheese)) {
            return false;
        }
        logBite(rc, target, loc, cheese);
        return true;
    }

    private boolean performBite(RobotController rc, MapLocation loc, int cheese)
            throws GameActionException {
        if (cheese > 0) {
            if (!rc.canAttack(loc, cheese)) {
                return false;
            }
            rc.attack(loc, cheese);
            BotLog.spend(rc, "KING_BITE", cheese, loc);
            return true;
        }
        if (!rc.canAttack(loc)) {
            return false;
        }
        rc.attack(loc);
        return true;
    }

    private void logBite(RobotController rc, RobotInfo target, MapLocation loc, int cheese) {
        int bonus = cheese > 0 ? (int) Math.ceil(Math.sqrt(cheese)) : 0;
        int damage = GameConstants.RAT_BITE_DAMAGE + bonus;
        String lethal = target.getHealth() <= damage ? " [LETHAL]" : "";
        String carrier = target.getCarryingRobot() != null ? " [CARRIER]" : "";
        BotLog.log(
                "Round " + rc.getRoundNum()
                        + " | King bit enemy at " + loc
                        + " | hp=" + target.getHealth()
                        + " | cheese=" + cheese
                        + lethal
                        + carrier);
    }

    // -------------------------------------------------------------------------
    // Function 9: Dig dirt
    // -------------------------------------------------------------------------

    /**
     * Dig dirt from an adjacent, visible tile.
     * The Rat King's larger body provides a wider interaction range.
     */
    public void digDirt(RobotController rc, MapLocation location)
            throws GameActionException {
        DirtLib.removeDirt(rc, location);
    }

    /** Whether the king can dig dirt at {@code location} (adjacent, visible; costs {@link GameConstants#DIG_DIRT_CHEESE_COST} cheese). */
    public boolean canRemoveDirt(RobotController rc, MapLocation location) {
        return DirtLib.canRemoveDirt(rc, location);
    }

    // -------------------------------------------------------------------------
    // Function 10: Place dirt
    // -------------------------------------------------------------------------

    /**
     * Place dirt on an adjacent, visible tile.
     * Uses the same costs and cooldowns as Baby Rats.
     */
    public void placeDirt(RobotController rc, MapLocation location)
            throws GameActionException {
        DirtLib.placeDirt(rc, location);
    }

    /** Whether the king can place dirt at {@code location} (adjacent, visible; no cheese cost). */
    public boolean canPlaceDirt(RobotController rc, MapLocation location) {
        return DirtLib.canPlaceDirt(rc, location);
    }

    // -------------------------------------------------------------------------
    // Function 11: Place rat traps
    // -------------------------------------------------------------------------

    /**
     * Place a rat trap at the specified location.
     * Uses the same placement rules as Baby Rats.
     */
    public void placeRatTrap(RobotController rc, MapLocation location)
            throws GameActionException {

        int currentRound = rc.getRoundNum();

        // Check whether the trap-placement cooldown has elapsed.
        if (!canPlaceTrapThisRound(currentRound)) {
            return;
        }

        // Check whether enough cheese will remain after placement.
        if (!canAffordRatTrap(rc)) {
            return;
        }

        // Check whether a Rat Trap can be placed.
        if (rc.canPlaceRatTrap(location)) {

            // Place the Rat Trap.
            rc.placeRatTrap(location);
            BotLog.spend(rc, "KING_RAT_TRAP", RAT_TRAP_COST, location);

            // Record the successful placement round.
            lastTrapRound = currentRound;

            BotLog.log(
                    "Rat Trap placed at " + location
                            + " | Remaining cheese: "
                            + rc.getGlobalCheese()
            );
        }
    }

    // -------------------------------------------------------------------------
    // Function 12: Place cat traps
    // -------------------------------------------------------------------------

    /**
     * Place a cat trap at the specified location.
     * Uses the same placement rules as Baby Rats.
     *
     * The Rat King only places Cat Traps when a cat is visible.
     * The previous periodic placement interval is not used.
     */
    public void placeCatTrap(RobotController rc, MapLocation location)
            throws GameActionException {

        int currentRound = rc.getRoundNum();

        // Enforce the interval between successful trap placements.
        if (!canPlaceTrapThisRound(currentRound)) {
            return;
        }

        // Detect nearby cats.
        boolean catDetected = false;
        RobotInfo[] nearbyRobots = rc.senseNearbyRobots();

        if (nearbyRobots != null) {
            for (RobotInfo robot : nearbyRobots) {
                if (robot != null && robot.getType() == UnitType.CAT) {
                    catDetected = true;
                    break;
                }
            }
        }

        // Only place Cat Traps when a cat is nearby.
        if (!catDetected) {
            return;
        }

        // Preserve the minimum cheese reserve and the kings' food.
        if (!canAffordCatTrap(rc)) {
            return;
        }

        // Verify that the engine permits placement.
        if (!rc.canPlaceCatTrap(location)) {
            return;
        }

        // Place the trap.
        rc.placeCatTrap(location);
        BotLog.spend(rc, "KING_CAT_TRAP", CAT_TRAP_COST, location);

        // Record the round only after successful placement.
        lastTrapRound = currentRound;

        BotLog.log(
                "Rat King placed Cat Trap at " + location
                        + " | Cat detected"
                        + " | Remaining cheese: "
                        + rc.getGlobalCheese()
        );
    }

    // -------------------------------------------------------------------------
    // Function 13: Remove allied traps
    // -------------------------------------------------------------------------

    /**
     * Remove an adjacent allied trap.
     * Only traps belonging to the Rat King's team can be removed.
     */
    public void removeAlliedTrap(RobotController rc, MapLocation location)
            throws GameActionException {
        // TODO: Implement allied trap removal.
    }
}