package ratatouillians.dig_dirt;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.BotLog;

/**
 * DigDirt - makes any rat (baby rat or rat king) dig dirt straight away in two situations.
 *
 * <ol>
 *   <li>{@link #digIfBlocked}: the rat wants to move in a direction and dirt is in the way. It digs
 *       that dirt so it can keep going instead of walking around it.</li>
 *   <li>{@link #digOutOfPrison}: the rat cannot move in any direction. It digs the dirt on the side
 *       with the fewest enemies, so the hole it opens leads away from them.</li>
 * </ol>
 *
 * <p>What one dig costs (engine rules): {@link GameConstants#DIG_DIRT_CHEESE_COST} cheese from the
 * team, and {@link GameConstants#DIG_COOLDOWN} action cooldown, so the rat cannot use another action
 * (dig, bite, pick up, spawn) for the next two rounds. The dug dirt is added to the team's stash.
 * Every dig prints one {@code DIG_DIRT} line with these numbers.
 *
 * <p>That cheese is the kings' food, so a rat that is only blocked (situation 1) pays for a dig
 * under the rules of {@link UpkeepBudget}: see {@link #canPayForBlockedDig}. A boxed-in rat
 * (situation 2) always digs, because a rat that cannot move is worth nothing.
 *
 * <p>The class only talks to the {@link RobotController}, so it works for a 1x1 baby rat and for the
 * 3x3 king: the "front tiles" of a direction are the tiles the body would newly cover after one
 * step (1 tile for a baby rat, 3 or 5 tiles for a king). All static fields are per-robot state,
 * because every robot runs its own copy of the code.
 */
public final class DigDirt {

    /** {@link #digIfBlocked} result: the rat can already move that way, nothing to dig. */
    public static final int CLEAR = 0;
    /** {@link #digIfBlocked} result: one dirt tile was dug this turn. */
    public static final int DUG = 1;
    /** {@link #digIfBlocked} result: dirt is in the way and will be dug as soon as the action cooldown ends. */
    public static final int WAITING = 2;
    /** {@link #digIfBlocked} result: the way is blocked, but not by dirt this rat can or should dig. */
    public static final int CANNOT_DIG = 3;

    /** Cheese one dig costs the team. */
    public static final int DIG_COST = GameConstants.DIG_DIRT_CHEESE_COST;
    /**
     * How many tiles one rat may dig before the kings' food for the whole match is in the bank.
     * Four digs cost 20 cheese, the price of a worker. A boxed-in rat ignores the limit.
     */
    public static final int DIG_ALLOWANCE = 4;
    /** Most rounds a rat stands still waiting for its action cooldown before it walks around instead. */
    public static final int MAX_WAIT_ROUNDS = 3;

    /** How many tiles past the first dirt tile {@link #tunnelDepth} looks. */
    static final int LOOKAHEAD = 3;
    /** {@link #tunnelDepth} result when a wall or the map edge is right behind the dirt. */
    static final int DEAD_END = 50;
    /** {@link #exitScore} result for a direction that digging cannot open. */
    static final int NO_EXIT = Integer.MAX_VALUE;

    /** {@link #exitScore} result for a side that is only blocked by baby rats standing there. */
    static final int JAMMED = -1;

    /** Tile kinds returned by {@link #tileKind} (JAM only by {@link #prisonKind}). */
    static final int SOLID = 0;
    static final int OPEN = 1;
    static final int DIRT = 2;
    static final int UNSEEN = 3;
    static final int JAM = 4;
    private static final int KINDS = 5;

    private static final Direction[] DIRS = {
            Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
    };

    /** The dirt tile this rat is waiting to dig, and for how many rounds it has waited. */
    private static MapLocation waitTile;
    private static int waitRounds;

    /** Where this rat is boxed in, and which directions it already found cannot be dug open there. */
    private static MapLocation prisonAt;
    private static int ruledOut;

    /** Running totals for this rat, printed with every dig. */
    private static int digs;
    private static int cheeseSpent;

    private DigDirt() {
    }

    /** Forget all per-robot state (used by tests). */
    public static void reset() {
        waitTile = null;
        waitRounds = 0;
        prisonAt = null;
        ruledOut = 0;
        digs = 0;
        cheeseSpent = 0;
    }

    /** How many dirt tiles this rat has dug so far. */
    public static int digCount() {
        return digs;
    }

    /** How much cheese this rat's digs have cost the team so far. */
    public static int cheeseSpent() {
        return cheeseSpent;
    }

    // ---------------------------------------------------------------------------------------
    // Situation 1: moving in a direction and blocked by dirt
    // ---------------------------------------------------------------------------------------

    /**
     * Call this with the direction the rat wants to move in. If dirt is what blocks that step, the
     * rat digs it now. A baby rat that cannot see the tile ahead turns to face it first.
     *
     * @return {@link #CLEAR}, {@link #DUG}, {@link #WAITING} or {@link #CANNOT_DIG}
     */
    public static int digIfBlocked(RobotController rc, Direction dir) throws GameActionException {
        if (dir == null || dir == Direction.CENTER || rc.canMove(dir)) {
            return CLEAR;
        }
        MapLocation[] front = frontTiles(rc.getLocation(), dir, bodyRadius(rc));
        faceIfUnseen(rc, dir, front);
        MapLocation dirt = blockingDirt(rc, front);
        if (dirt == null || !canPayForBlockedDig(rc)) {
            return CANNOT_DIG;
        }
        MapLocation tile = firstDiggable(rc, front);
        if (tile != null) {
            dig(rc, tile, dir, "BLOCKED");
            return DUG;
        }
        return waitOrGiveUp(rc, dir, dirt);
    }

    /**
     * May a rat that is merely blocked pay for this dig? Its first {@link #DIG_ALLOWANCE} digs only
     * have to leave the kings {@link UpkeepBudget#ESSENTIAL_ROUNDS} rounds of food; after that it
     * digs only out of cheese the kings will not need, and walks around the dirt otherwise.
     */
    static boolean canPayForBlockedDig(RobotController rc) throws GameActionException {
        return digs < DIG_ALLOWANCE
                ? UpkeepBudget.canSpendOnEssentials(rc, DIG_COST)
                : UpkeepBudget.canSpend(rc, DIG_COST);
    }

    /** Same as {@link #digIfBlocked}, for a rat that is walking toward a target tile. */
    public static int digIfBlockedToward(RobotController rc, MapLocation target) throws GameActionException {
        MapLocation here = rc.getLocation();
        if (here == null || target == null) {
            return CLEAR;
        }
        return digIfBlocked(rc, here.directionTo(target));
    }

    /** The first dirt tile in the way, or null when a wall or the map edge blocks this step anyway. */
    static MapLocation blockingDirt(RobotController rc, MapLocation[] front) throws GameActionException {
        MapLocation dirt = null;
        for (MapLocation tile : front) {
            int kind = tileKind(rc, tile);
            if (kind == SOLID) {
                return null;
            }
            if (kind == DIRT && dirt == null) {
                dirt = tile;
            }
        }
        return dirt;
    }

    /**
     * The dirt is there but cannot be dug this turn. Wait for the action cooldown (a few rounds at
     * most) when there is no way to slip past on either side; otherwise let the caller walk around.
     */
    private static int waitOrGiveUp(RobotController rc, Direction dir, MapLocation dirt) {
        if (!dirt.equals(waitTile)) {
            waitTile = dirt;
            waitRounds = 0;
        }
        boolean canSlipPast = rc.canMove(dir.rotateLeft()) || rc.canMove(dir.rotateRight());
        if (rc.isActionReady() || canSlipPast || waitRounds >= MAX_WAIT_ROUNDS) {
            return CANNOT_DIG;
        }
        waitRounds++;
        return WAITING;
    }

    // ---------------------------------------------------------------------------------------
    // Situation 2: boxed in on every side
    // ---------------------------------------------------------------------------------------

    /**
     * Call this once per turn. If the rat cannot move in any direction, it digs one dirt tile on the
     * side with the fewest enemy rats and cats. Between equally safe sides it prefers the one with
     * open ground behind the dirt, then the one with the least dirt left to dig. A baby rat only
     * sees in front of itself, so it may first turn to look at the side it picked.
     *
     * @param nearby the robots this rat can sense (may be null)
     * @return true if a dirt tile was dug this turn
     */
    public static boolean digOutOfPrison(RobotController rc, RobotInfo[] nearby) throws GameActionException {
        MapLocation here = rc.getLocation();
        if (here == null || !isBoxedIn(rc)) {
            prisonAt = null;
            return false;
        }
        if (!here.equals(prisonAt)) {
            prisonAt = here;
            ruledOut = 0;
        }
        int radius = bodyRadius(rc);
        int best = bestExit(rc, here, radius, hostileLocations(rc, nearby));
        if (best < 0) {
            return false;
        }
        MapLocation[] front = frontTiles(here, DIRS[best], radius);
        faceIfUnseen(rc, DIRS[best], front);
        MapLocation tile = firstDiggable(rc, front);
        if (tile == null) {
            return false;
        }
        dig(rc, tile, DIRS[best], "PRISON");
        return true;
    }

    /** True when the rat is able to move this turn but every one of the 8 steps is blocked. */
    public static boolean isBoxedIn(RobotController rc) {
        if (!rc.isMovementReady()) {
            return false;
        }
        for (Direction dir : DIRS) {
            if (rc.canMove(dir)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Index into DIRS of the best side to dig, or -1 when no side can be dug open. Also -1 when a
     * side is only blocked by baby rats: that is a crowd, not a dirt prison, and it clears itself.
     */
    private static int bestExit(RobotController rc, MapLocation here, int radius, MapLocation[] hostiles)
            throws GameActionException {
        int start = indexOf(rc.getDirection());
        int best = -1;
        int bestScore = NO_EXIT;
        for (int i = 0; i < DIRS.length; i++) {
            int index = (start + i) % DIRS.length;
            int score = exitScore(rc, here, index, radius, hostiles);
            if (score == JAMMED) {
                return -1;
            }
            if (score < bestScore) {
                bestScore = score;
                best = index;
            }
        }
        return best;
    }

    /**
     * Lower is better. Enemies on that side count most, then how deep the dirt is (a wall behind the
     * dirt is worst), then how many tiles still have to be dug. {@link #NO_EXIT} means digging
     * cannot open this side: it is a wall, the map edge, or it has no dirt at all.
     */
    static int exitScore(RobotController rc, MapLocation here, int index, int radius, MapLocation[] hostiles)
            throws GameActionException {
        if ((ruledOut & (1 << index)) != 0) {
            return NO_EXIT;
        }
        int[] seen = new int[KINDS];
        for (MapLocation tile : frontTiles(here, DIRS[index], radius)) {
            seen[prisonKind(rc, tile)]++;
        }
        int diggable = seen[DIRT] + seen[UNSEEN];
        if (seen[SOLID] > 0 || diggable + seen[JAM] == 0) {
            ruledOut |= 1 << index;
            return NO_EXIT;
        }
        if (diggable == 0) {
            return JAMMED;
        }
        return hostilesToward(here, DIRS[index], hostiles) * 1000
                + tunnelDepth(rc, here, DIRS[index], radius) * 10
                + seen[DIRT] + 2 * seen[UNSEEN];
    }

    /**
     * {@link #tileKind}, plus who stands on an open tile: a baby rat there is a traffic JAM that
     * clears by itself, while a king or a cat body is as good as a wall (SOLID).
     */
    static int prisonKind(RobotController rc, MapLocation tile) throws GameActionException {
        int kind = tileKind(rc, tile);
        if (kind != OPEN) {
            return kind;
        }
        RobotInfo robot = rc.senseRobotAtLocation(tile);
        if (robot == null) {
            return OPEN;
        }
        return robot.getType() == UnitType.BABY_RAT ? JAM : SOLID;
    }

    /**
     * How many more dirt tiles lie behind the first one in this direction (0 = open ground right
     * behind it). {@link #DEAD_END} when a wall or the map edge is behind the dirt.
     */
    static int tunnelDepth(RobotController rc, MapLocation here, Direction dir, int radius)
            throws GameActionException {
        MapLocation tile = here.translate(dir.dx * (radius + 1), dir.dy * (radius + 1));
        for (int depth = 0; depth < LOOKAHEAD; depth++) {
            tile = tile.add(dir);
            int kind = tileKind(rc, tile);
            if (kind == SOLID) {
                return DEAD_END;
            }
            if (kind != DIRT) {
                return depth;
            }
        }
        return LOOKAHEAD;
    }

    /** Locations of every sensed robot that is not on this rat's team (enemy rats, enemy kings, cats). */
    static MapLocation[] hostileLocations(RobotController rc, RobotInfo[] nearby) {
        if (nearby == null) {
            return new MapLocation[0];
        }
        Team mine = rc.getTeam();
        MapLocation[] buffer = new MapLocation[nearby.length];
        int count = 0;
        for (RobotInfo robot : nearby) {
            if (robot != null && robot.getTeam() != mine) {
                buffer[count++] = robot.getLocation();
            }
        }
        MapLocation[] out = new MapLocation[count];
        System.arraycopy(buffer, 0, out, 0, count);
        return out;
    }

    /** How many hostile robots are on the side of the rat that {@code dir} points to. */
    static int hostilesToward(MapLocation here, Direction dir, MapLocation[] hostiles) {
        int count = 0;
        for (MapLocation at : hostiles) {
            if ((at.x - here.x) * dir.dx + (at.y - here.y) * dir.dy > 0) {
                count++;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------------------------

    /** 0 for a 1x1 baby rat, 1 for the 3x3 king. */
    static int bodyRadius(RobotController rc) {
        UnitType type = rc.getType();
        return type == null ? 0 : (type.getSize() - 1) / 2;
    }

    /** The tiles a body of this radius would newly cover after one step in {@code dir}. */
    static MapLocation[] frontTiles(MapLocation center, Direction dir, int radius) {
        MapLocation next = center.add(dir);
        int side = 2 * radius + 1;
        MapLocation[] buffer = new MapLocation[side * side];
        int count = 0;
        for (int ox = -radius; ox <= radius; ox++) {
            for (int oy = -radius; oy <= radius; oy++) {
                MapLocation tile = next.translate(ox, oy);
                if (Math.max(Math.abs(tile.x - center.x), Math.abs(tile.y - center.y)) > radius) {
                    buffer[count++] = tile;
                }
            }
        }
        MapLocation[] out = new MapLocation[count];
        System.arraycopy(buffer, 0, out, 0, count);
        return out;
    }

    /** What the rat knows about a tile: SOLID (wall or off the map), DIRT, OPEN, or UNSEEN. */
    static int tileKind(RobotController rc, MapLocation tile) throws GameActionException {
        if (!rc.onTheMap(tile)) {
            return SOLID;
        }
        if (!rc.canSenseLocation(tile)) {
            return UNSEEN;
        }
        MapInfo info = rc.senseMapInfo(tile);
        if (info == null) {
            return UNSEEN;
        }
        if (info.isDirt()) {
            return DIRT;
        }
        return info.isWall() ? SOLID : OPEN;
    }

    /** A baby rat only sees in front of itself: turn toward a front tile it cannot see yet. */
    private static void faceIfUnseen(RobotController rc, Direction dir, MapLocation[] front)
            throws GameActionException {
        for (MapLocation tile : front) {
            if (rc.onTheMap(tile) && !rc.canSenseLocation(tile)) {
                if (rc.canTurn(dir)) {
                    rc.turn(dir);
                }
                return;
            }
        }
    }

    /** The first front tile the engine lets this rat dig right now, or null. */
    private static MapLocation firstDiggable(RobotController rc, MapLocation[] front) {
        for (MapLocation tile : front) {
            if (rc.canRemoveDirt(tile)) {
                return tile;
            }
        }
        return null;
    }

    private static int indexOf(Direction facing) {
        for (int i = 0; i < DIRS.length; i++) {
            if (DIRS[i] == facing) {
                return i;
            }
        }
        return 0;
    }

    /** Dig the tile and print what it cost: cheese, action cooldown, and this rat's running totals. */
    private static void dig(RobotController rc, MapLocation tile, Direction dir, String reason)
            throws GameActionException {
        int cheeseBefore = rc.getAllCheese();
        int cooldownBefore = rc.getActionCooldownTurns();
        rc.removeDirt(tile);
        int cost = cheeseBefore - rc.getAllCheese();
        BotLog.spend(rc, "DIG", cost, tile);
        digs++;
        cheeseSpent += cost;
        waitTile = null;
        waitRounds = 0;
        BotLog.log("DIG_DIRT round=" + rc.getRoundNum() + " rat=" + rc.getID()
                + " type=" + rc.getType() + " reason=" + reason + " at=" + rc.getLocation()
                + " dir=" + dir + " tile=" + tile
                + " cheeseCost=" + cost + " cheese=" + cheeseBefore + "->" + (cheeseBefore - cost)
                + " actionCooldown=" + cooldownBefore + "->" + rc.getActionCooldownTurns()
                + " dirtStash=" + rc.getDirt()
                + " ratDigs=" + digs + " ratCheeseSpent=" + cheeseSpent);
    }
}
