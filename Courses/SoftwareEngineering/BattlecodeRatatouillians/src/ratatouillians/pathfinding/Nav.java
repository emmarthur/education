package ratatouillians.pathfinding;

import battlecode.common.Clock;
import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;

public final class Nav {
    public enum Mode { TRAVEL, EXPLORE, FLEE }
    public enum Result { MOVED, TURNED, WAITED, BLOCKED, ARRIVED }

    public static final int WINDOW_R = 7;
    public static final int MAX_D = 16;
    public static final int STUCK_N = 6;
    public static final int BFS_MIN_LEFT = 16000;
    public static final int BUG_MIN_LEFT = 5000;
    public static final int STATIONARY_THRESHOLD = 2;
    public static final int STATIONARY_ROUNDS = 10;
    private static final int PRIORITY_YIELD_AFTER_ROUNDS = 6;
    private static final int CROWD_FALLBACK_MIN_LEFT = 12000;
    private static final int CROWD_ESCAPE_AFTER_ROUNDS = 3;

    public static final boolean DEBUG = false;
    public static String bytecodePhase = "idle";

    /** Test override for remaining bytecodes; negative means use {@link Clock}. */
    static int testRemainingOverride = -1;

    private static boolean initialized;
    private static int heading;
    private static int mapWidth;
    private static int mapHeight;
    private static MapLocation[] ring = new MapLocation[8];
    private static int ringIndex;
    private static int ringCount;
    private static int stuckCount;
    private static int blockerId = -1;
    private static int blockerRounds;
    private static int blockerX = -1;
    private static int blockerY = -1;
    private static int lastBlockerRound = -1;
    private static int lastContentionRound = -1;
    private static int contentionWaits;
    private static boolean lastPlanBlockedByUnit;
    private static int lastObservedRound = -1;
    private static int robotId;
    private static int pendingObservationRound = -1;
    private static RobotInfo[] pendingRobots;
    private static MapInfo[] pendingTiles;
    private static RobotInfo preferredBlocker;
    private static MapLocation preferredBlockerTile;
    private static int stationaryX = -1;
    private static int stationaryY = -1;
    private static int stationaryUntil;
    private static int backoffRounds;
    private static MapLocation[] sensedCats = new MapLocation[20];
    private static int sensedCatCount;
    private static RobotInfo[] lastRobots = new RobotInfo[100];

    private static final Direction[] DIRS = {
            Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST
    };
    private static final int[] wallDirt = new int[15];
    private static final int[] unit = new int[15];
    private static final int[] dangerA = new int[15];
    private static final int[] dangerB = new int[15];
    private static final int[] pass1 = new int[15];
    private static final int[] pass2 = new int[15];
    private static final int[] goalMask = new int[15];
    private static final int[] stationaryMask = new int[15];
    private static final int[] crowdRows = new int[5];
    private static final int[] xs = new int[3];
    private static final int[] ys = new int[3];
    private static final Direction[] candidateOrder = new Direction[8];
    private static final boolean[] candidateAdded = new boolean[8];
    private static int candidateCount;

    private Nav() {
    }

    public static void init(RobotController rc) {
        if (!initialized) {
            MapMemory.init(rc);
            LocalBfs.init();
            mapWidth = rc.getMapWidth();
            mapHeight = rc.getMapHeight();
            heading = rc.getID() & 7;
            initialized = true;
        }
    }

    public static void reset() {
        initialized = false;
        heading = 0;
        ringIndex = 0;
        ringCount = 0;
        stuckCount = 0;
        blockerId = -1;
        blockerRounds = 0;
        blockerX = -1;
        blockerY = -1;
        lastBlockerRound = -1;
        lastContentionRound = -1;
        contentionWaits = 0;
        lastPlanBlockedByUnit = false;
        lastObservedRound = -1;
        robotId = 0;
        pendingObservationRound = -1;
        pendingRobots = null;
        pendingTiles = null;
        preferredBlocker = null;
        preferredBlockerTile = null;
        stationaryX = -1;
        stationaryY = -1;
        stationaryUntil = 0;
        backoffRounds = 0;
        sensedCatCount = 0;
        BugNav.reset();
        clearStaticArrays();
    }

    private static void clearStaticArrays() {
        for (int i = 0; i < ring.length; i++) {
            ring[i] = null;
        }
        for (int i = 0; i < sensedCats.length; i++) {
            sensedCats[i] = null;
        }
        for (int i = 0; i < lastRobots.length; i++) {
            lastRobots[i] = null;
        }
    }

    public static void observe(RobotController rc) throws GameActionException {
        int round = rc.getRoundNum();
        if (lastObservedRound == round) {
            return;
        }
        if (pendingObservationRound == round) {
            observe(rc, pendingRobots, pendingTiles);
            pendingObservationRound = -1;
            pendingRobots = null;
            pendingTiles = null;
            return;
        }
        observe(rc, rc.senseNearbyRobots(), rc.senseNearbyMapInfos());
    }

    public static void cacheTurnObservations(
            RobotController rc, RobotInfo[] robots, MapInfo[] tiles) {
        pendingObservationRound = rc.getRoundNum();
        robotId = rc.getID();
        pendingRobots = robots;
        pendingTiles = tiles;
    }

    public static void observe(RobotController rc, RobotInfo[] robots, MapInfo[] tiles)
            throws GameActionException {
        init(rc);
        int round = rc.getRoundNum();
        robotId = rc.getID();
        if (lastObservedRound == round) {
            return;
        }
        MapMemory.observe(rc, tiles);
        sensedCatCount = 0;
        for (int i = 0; i < lastRobots.length; i++) {
            lastRobots[i] = null;
        }
        int robotCount = robots == null ? 0 : Math.min(robots.length, lastRobots.length);
        for (int i = 0; i < robotCount; i++) {
            lastRobots[i] = robots[i];
            if (robots[i].getType() == UnitType.CAT && sensedCatCount < sensedCats.length) {
                sensedCats[sensedCatCount++] = robots[i].getLocation();
            }
        }
        BugNav.tickRound();
        lastObservedRound = round;
    }

    public static Result step(RobotController rc, int goalX, int goalY, Mode mode)
            throws GameActionException {
        MapLocation here = rc.getLocation();
        MapLocation goal = new MapLocation(goalX, goalY);
        Result early = earlyStepResult(rc, here, goal, mode);
        if (early != null) {
            return early;
        }
        return plannedStep(rc, here, goal, mode);
    }

    private static Result earlyStepResult(
            RobotController rc, MapLocation here, MapLocation goal, Mode mode)
            throws GameActionException {
        if (!rc.isMovementReady()) {
            return Result.WAITED;
        }
        if (belowPlannerBudget(rc)) {
            return greedyMove(rc, goal);
        }
        init(rc);
        if (isBudgetLow(BFS_MIN_LEFT)) {
            return greedyMove(rc, goal);
        }
        observe(rc);
        if (isBudgetLow(BFS_MIN_LEFT)) {
            return greedyMove(rc, goal);
        }
        if (arrivedAtGoal(here, goal, mode)) {
            return Result.ARRIVED;
        }
        return null;
    }

    private static boolean belowPlannerBudget(RobotController rc) {
        return (BUG_MIN_LEFT > 0 && isBudgetLow(BUG_MIN_LEFT)) || isBudgetLow(BFS_MIN_LEFT);
    }

    private static boolean arrivedAtGoal(MapLocation here, MapLocation goal, Mode mode) {
        return here.x == goal.x && here.y == goal.y && mode == Mode.TRAVEL;
    }

    private static Result plannedStep(
            RobotController rc, MapLocation here, MapLocation goal, Mode mode)
            throws GameActionException {
        buildMasks(rc, here);
        Result blocked = blockedBeforePlan(rc, here, goal);
        if (blocked != null) {
            return blocked;
        }
        selectGoals(rc, here, goal, mode);
        if (isBudgetLow(BFS_MIN_LEFT)) {
            return greedyMove(rc, goal);
        }
        return applyPlan(rc, here, goal);
    }

    private static Result blockedBeforePlan(RobotController rc, MapLocation here, MapLocation goal)
            throws GameActionException {
        if (isBudgetLow(BFS_MIN_LEFT)) {
            return greedyMove(rc, goal);
        }
        if (BugNav.isActive()) {
            return BugNav.step(rc, goal);
        }
        if (backoffRounds > 0) {
            backoffRounds--;
            updateStuckAfterResult(rc, false);
            return Result.WAITED;
        }
        return null;
    }

    private static Result applyPlan(RobotController rc, MapLocation here, MapLocation goal)
            throws GameActionException {
        Direction direction = planDirection(rc, here, goal);
        if (direction == null && lastPlanBlockedByUnit) {
            return Result.WAITED;
        }
        if (direction == null) {
            return enterBug(rc, goal);
        }
        return turnAndMove(rc, direction);
    }

    private static Result enterBug(RobotController rc, MapLocation goal) throws GameActionException {
        BugNav.enter(rc, goal);
        Result bug = BugNav.step(rc, goal);
        updateStuckAfterResult(rc, bug == Result.MOVED);
        return bug;
    }

    public static Result stepToAny(RobotController rc, int[] gx, int[] gy, int n, Mode mode)
            throws GameActionException {
        MapLocation here = rc.getLocation();
        if (n <= 0) {
            return step(rc, here.x, here.y, mode);
        }
        int nearest = 0;
        int nearestDist = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            int dist = here.distanceSquaredTo(new MapLocation(gx[i], gy[i]));
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = i;
            }
        }
        return step(rc, gx[nearest], gy[nearest], mode);
    }

    public static int openNeighbors(int x, int y) {
        return MapMemory.openNeighbors(x, y);
    }

    public static Direction nextStepDirection(RobotController rc, MapLocation goal)
            throws GameActionException {
        bytecodePhase = "entry";
        if (!rc.isMovementReady()) {
            return null;
        }
        if (isBudgetLow(BUG_MIN_LEFT)) {
            bytecodePhase = "no-budget fallback";
            return null;
        }
        if (isBudgetLow(BFS_MIN_LEFT)) {
            bytecodePhase = "crowd fallback";
            return safeGreedyDirection(rc, goal);
        }
        bytecodePhase = "initialization";
        init(rc);
        if (isBudgetLow(BFS_MIN_LEFT)) {
            bytecodePhase = "post-init fallback";
            return safeGreedyDirection(rc, goal);
        }
        bytecodePhase = "observation";
        observe(rc);
        if (isBudgetLow(BFS_MIN_LEFT)) {
            bytecodePhase = "post-observation fallback";
            return safeGreedyDirection(rc, goal);
        }
        MapLocation here = rc.getLocation();
        bytecodePhase = "mask build";
        buildMasks(rc, here);
        if (isBudgetLow(BFS_MIN_LEFT)) {
            bytecodePhase = "post-mask fallback";
            return safeGreedyDirection(rc, goal);
        }
        bytecodePhase = "goal selection";
        selectGoals(rc, here, goal, Mode.TRAVEL);
        if (isBudgetLow(BFS_MIN_LEFT)) {
            bytecodePhase = "post-goal fallback";
            return safeGreedyDirection(rc, goal);
        }
        bytecodePhase = "path planning";
        Direction direction = planDirection(rc, here, goal);
        bytecodePhase = "plan complete";
        return direction;
    }

    static void buildMasks(RobotController rc, MapLocation here) {
        for (int i = 0; i < 15; i++) {
            wallDirt[i] = 0;
            unit[i] = 0;
            dangerA[i] = 0;
            dangerB[i] = 0;
            pass1[i] = 0;
            pass2[i] = 0;
            goalMask[i] = 0;
            stationaryMask[i] = 0;
        }

        int x0 = here.x - WINDOW_R;
        int y0 = here.y - WINDOW_R;
        paintWalls(x0, y0);
        Overlay.build(lastRobots, x0, y0, unit, dangerA, dangerB);
        mergePasses();
        if (rc.getRoundNum() >= stationaryUntil) {
            stationaryX = -1;
            stationaryY = -1;
        }
        applyStationary(x0, y0);
        clearSelf(here, x0, y0);
    }

    private static void paintWalls(int x0, int y0) {
        for (int ly = 0; ly < 15; ly++) {
            paintWallRow(ly, x0, y0 + ly);
        }
    }

    private static void paintWallRow(int ly, int x0, int y) {
        for (int lx = 0; lx < 15; lx++) {
            if (tileBlocked(x0 + lx, y)) {
                wallDirt[ly] |= 1 << lx;
            }
        }
    }

    private static boolean tileBlocked(int x, int y) {
        return x < 0 || y < 0 || x >= mapWidth || y >= mapHeight || MapMemory.isBlocked(x, y);
    }

    private static void mergePasses() {
        for (int i = 0; i < 15; i++) {
            pass1[i] = wallDirt[i] | unit[i] | dangerA[i] | dangerB[i];
            pass2[i] = wallDirt[i] | dangerA[i] | stationaryMask[i];
        }
    }

    private static void applyStationary(int x0, int y0) {
        if (stationaryX < 0) {
            return;
        }
        Overlay.addWindowBit(stationaryMask, stationaryX, stationaryY, x0, y0);
        for (int i = 0; i < 15; i++) {
            pass1[i] |= stationaryMask[i];
            pass2[i] |= stationaryMask[i];
        }
    }

    private static void clearSelf(MapLocation here, int x0, int y0) {
        int bit = ~(1 << (here.x - x0));
        pass1[here.y - y0] &= bit;
        pass2[here.y - y0] &= bit;
    }

    static void selectGoals(RobotController rc, MapLocation here, MapLocation goal, Mode mode) {
        xs[0] = ys[0] = xs[1] = ys[1] = xs[2] = ys[2] = -100;
        int x0 = here.x - WINDOW_R;
        int y0 = here.y - WINDOW_R;
        if (mode == Mode.EXPLORE) {
            goal = virtualExploreGoal(rc);
        } else if (mode == Mode.FLEE) {
            chooseFleeSubgoals(here, x0, y0);
            return;
        }

        if (goal.x >= x0 && goal.x < x0 + 15
                && goal.y >= y0 && goal.y < y0 + 15) {
            if (!MapMemory.isBlocked(goal.x, goal.y)) {
                goalMask[goal.y - y0] |= 1 << (goal.x - x0);
            }
            return;
        }
        chooseTravelSubgoals(here, goal, x0, y0);
    }

    private static MapLocation virtualExploreGoal(RobotController rc) {
        int dx = DIRS[heading].dx;
        int dy = DIRS[heading].dy;
        int x = rc.getLocation().x + dx * 30;
        int y = rc.getLocation().y + dy * 30;
        x = Math.max(0, Math.min(mapWidth - 1, x));
        y = Math.max(0, Math.min(mapHeight - 1, y));
        if (x == rc.getLocation().x && y == rc.getLocation().y) {
            heading = (heading + 3 + hash(rc.getID(), rc.getRoundNum()) % 3) & 7;
        }
        if (x == 0 || y == 0 || x == mapWidth - 1 || y == mapHeight - 1) {
            heading = (heading + 3 + hash(rc.getID(), rc.getRoundNum()) % 3) & 7;
        }
        return new MapLocation(x, y);
    }

    private static void chooseTravelSubgoals(MapLocation here, MapLocation goal, int x0, int y0) {
        int count = 0;
        int[] edgeDist = new int[3];
        int[] edgeX = new int[3];
        int[] edgeY = new int[3];
        for (int i = 0; i < 3; i++) {
            edgeDist[i] = Integer.MAX_VALUE;
            edgeX[i] = -1;
            edgeY[i] = -1;
        }
        for (int ly = 0; ly < 15; ly++) {
            considerTravelRow(ly, y0, x0, goal, edgeDist, edgeX, edgeY);
        }
        for (int i = 0; i < 3; i++) {
            if (edgeX[i] >= 0) {
                goalMask[edgeY[i] - y0] |= 1 << (edgeX[i] - x0);
                xs[count] = edgeX[i];
                ys[count] = edgeY[i];
                count++;
            }
        }
    }

    private static void considerTravelRow(
            int ly, int y0, int x0, MapLocation goal, int[] edgeDist, int[] edgeX, int[] edgeY) {
        int y = y0 + ly;
        for (int lx = 0; lx < 15; lx++) {
            considerTravelCell(lx, ly, x0 + lx, y, goal, edgeDist, edgeX, edgeY);
        }
    }

    private static void considerTravelCell(
            int lx, int ly, int x, int y, MapLocation goal,
            int[] edgeDist, int[] edgeX, int[] edgeY) {
        if (!isWindowEdge(lx, ly) || tileBlocked(x, y)) {
            return;
        }
        insertEdge(new MapLocation(x, y).distanceSquaredTo(goal), x, y, edgeDist, edgeX, edgeY);
    }

    private static boolean isWindowEdge(int lx, int ly) {
        return lx == 0 || lx == 14 || ly == 0 || ly == 14;
    }

    private static void insertEdge(int dist, int x, int y,
            int[] edgeDist, int[] edgeX, int[] edgeY) {
        for (int i = 0; i < 3; i++) {
            if (dist < edgeDist[i]) {
                for (int j = 2; j > i; j--) {
                    edgeDist[j] = edgeDist[j - 1];
                    edgeX[j] = edgeX[j - 1];
                    edgeY[j] = edgeY[j - 1];
                }
                edgeDist[i] = dist;
                edgeX[i] = x;
                edgeY[i] = y;
                return;
            }
        }
    }

    private static void chooseFleeSubgoals(MapLocation here, int x0, int y0) {
        int[] edgeDist = new int[3];
        int[] edgeX = new int[3];
        int[] edgeY = new int[3];
        for (int i = 0; i < 3; i++) {
            edgeDist[i] = -1;
            edgeX[i] = -1;
            edgeY[i] = -1;
        }
        for (int ly = 0; ly < 15; ly++) {
            considerFleeRow(ly, y0, x0, edgeDist, edgeX, edgeY);
        }
        for (int i = 0; i < 3; i++) {
            if (edgeX[i] >= 0) {
                goalMask[edgeY[i] - y0] |= 1 << (edgeX[i] - x0);
            }
        }
    }

    private static void considerFleeRow(
            int ly, int y0, int x0, int[] edgeDist, int[] edgeX, int[] edgeY) {
        int y = y0 + ly;
        for (int lx = 0; lx < 15; lx++) {
            considerFleeCell(lx, ly, x0 + lx, y, edgeDist, edgeX, edgeY);
        }
    }

    private static void considerFleeCell(
            int lx, int ly, int x, int y, int[] edgeDist, int[] edgeX, int[] edgeY) {
        if (!isWindowEdge(lx, ly) || MapMemory.isBlocked(x, y)) {
            return;
        }
        int nearest = nearestCatDistance(x, y);
        if (nearest > edgeDist[0]) {
            insertDescending(nearest, x, y, edgeDist, edgeX, edgeY);
        }
    }

    private static void insertDescending(int dist, int x, int y,
            int[] edgeDist, int[] edgeX, int[] edgeY) {
        for (int i = 0; i < 3; i++) {
            if (dist > edgeDist[i]) {
                for (int j = 2; j > i; j--) {
                    edgeDist[j] = edgeDist[j - 1];
                    edgeX[j] = edgeX[j - 1];
                    edgeY[j] = edgeY[j - 1];
                }
                edgeDist[i] = dist;
                edgeX[i] = x;
                edgeY[i] = y;
                return;
            }
        }
    }

    private static int nearestCatDistance(int x, int y) {
        int nearest = Integer.MAX_VALUE;
        for (int i = 0; i < sensedCatCount; i++) {
            int dist = sensedCats[i].distanceSquaredTo(new MapLocation(x, y));
            if (dist < nearest) {
                nearest = dist;
            }
        }
        return nearest == Integer.MAX_VALUE ? 0 : nearest;
    }

    static Direction planDirection(RobotController rc, MapLocation here, MapLocation goal)
            throws GameActionException {
        lastPlanBlockedByUnit = false;
        preferredBlocker = null;
        preferredBlockerTile = null;
        int x0 = here.x - WINDOW_R;
        int y0 = here.y - WINDOW_R;

        Direction direction = planWithMask(rc, here, goal, pass1, x0, y0);
        if (direction != null) {
            return direction;
        }
        return planWithTrafficFallback(rc, here, goal, x0, y0);
    }

    private static Direction planWithMask(
            RobotController rc, MapLocation here, MapLocation goal, int[] blocked, int x0, int y0)
            throws GameActionException {
        int distance = LocalBfs.floodFill(here.x, here.y, x0, y0, goalMask, blocked);
        if (distance == LocalBfs.NO_PATH) {
            return null;
        }
        Direction direction = findAvailableCandidate(rc, here, goal, distance, distance);
        if (direction != null) {
            clearContention();
        }
        return direction;
    }

    private static Direction planWithTrafficFallback(
            RobotController rc, MapLocation here, MapLocation goal, int x0, int y0)
            throws GameActionException {
        int distance = LocalBfs.floodFill(here.x, here.y, x0, y0, goalMask, pass2);
        if (distance == LocalBfs.NO_PATH || distance == 0) {
            if (preferredBlocker != null) {
                noteContention(rc, preferredBlocker, preferredBlockerTile);
                lastPlanBlockedByUnit = true;
                if (mayYieldToBlocker(rc) && contentionWaits >= CROWD_ESCAPE_AFTER_ROUNDS) {
                    Direction escape = findCrowdEscapeDirection(
                            rc, here, goal, preferredBlockerTile);
                    if (escape != null) {
                        clearContention();
                        return escape;
                    }
                }
                return null;
            }
            return greedyDirection(rc, goal);
        }

        Direction direction = findAvailableCandidate(rc, here, goal, distance, distance);
        if (direction != null) {
            clearContention();
            return direction;
        }
        return yieldForBlocker(rc, here, goal, distance);
    }

    private static Direction yieldForBlocker(
            RobotController rc, MapLocation here, MapLocation goal, int distance)
            throws GameActionException {
        if (preferredBlocker == null) {
            return null;
        }
        noteContention(rc, preferredBlocker, preferredBlockerTile);
        lastPlanBlockedByUnit = true;
        if (preferredBlocker.getType() != UnitType.BABY_RAT) {
            return null;
        }
        if (!mayYieldToBlocker(rc)) {
            return null;
        }

        int lookahead = contentionWaits >= 3 ? 2 : 1;
        for (int layer = distance + 1; layer <= Math.min(LocalBfs.MAX_D, distance + lookahead); layer++) {
            LocalBfs.extendOneLayer(layer, pass2);
        }
        Direction direction = findAvailableCandidate(
                rc, here, goal, distance, Math.min(LocalBfs.MAX_D, distance + lookahead));
        if (direction != null) {
            return direction;
        }
        if (contentionWaits < CROWD_ESCAPE_AFTER_ROUNDS) {
            return null;
        }
        direction = findCrowdEscapeDirection(rc, here, goal, preferredBlockerTile);
        if (direction != null) {
            clearContention();
        }
        return direction;
    }

    private static boolean mayYieldToBlocker(RobotController rc) {
        return preferredBlocker != null
                && preferredBlocker.getType() == UnitType.BABY_RAT
                && (rc.getID() > preferredBlocker.getID()
                        || contentionWaits >= PRIORITY_YIELD_AFTER_ROUNDS);
    }

    private static Direction findCrowdEscapeDirection(
            RobotController rc, MapLocation here, MapLocation goal, MapLocation blockerTile) {
        if (isBudgetLow(CROWD_FALLBACK_MIN_LEFT)) {
            return null;
        }
        buildCrowdMask(rc, here);
        int bestScore = Integer.MAX_VALUE;
        Direction best = null;
        int tieStart = hash(rc.getID(), rc.getRoundNum()) & 7;
        for (int i = 0; i < DIRS.length; i++) {
            Direction direction = DIRS[i];
            MapLocation next = here.add(direction);
            if (crowdTileOccupied(direction.dx, direction.dy) || !rc.canMove(direction)) {
                continue;
            }
            int crowd = adjacentCrowd(direction.dx, direction.dy);
            int score = next.distanceSquaredTo(goal) * 4 + crowd * 24
                    + ((i - tieStart) & 7);
            if (blockerTile != null) {
                score += Math.max(0, 3 - next.distanceSquaredTo(blockerTile)) * 8;
            }
            if (score < bestScore) {
                bestScore = score;
                best = direction;
            }
        }
        return best;
    }

    private static void buildCrowdMask(RobotController rc, MapLocation here) {
        for (int y = 0; y < crowdRows.length; y++) {
            crowdRows[y] = 0;
        }
        RobotInfo[] robots = currentRobots(rc);
        int count = currentRobotCount(rc, robots);
        for (int i = 0; i < count; i++) {
            RobotInfo robot = robots[i];
            if (robot == null || robot.getID() == rc.getID()) {
                continue;
            }
            MapLocation loc = robot.getLocation();
            int dx = loc.x - here.x;
            int dy = loc.y - here.y;
            if (dx >= -2 && dx <= 2 && dy >= -2 && dy <= 2) {
                crowdRows[dy + 2] |= 1 << (dx + 2);
            }
        }
    }

    private static int adjacentCrowd(int dx, int dy) {
        int centerX = dx + 2;
        int centerY = dy + 2;
        int count = 0;
        for (int y = centerY - 1; y <= centerY + 1; y++) {
            for (int x = centerX - 1; x <= centerX + 1; x++) {
                if ((x != centerX || y != centerY)
                        && (crowdRows[y] & (1 << x)) != 0) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean crowdTileOccupied(int dx, int dy) {
        return (crowdRows[dy + 2] & (1 << (dx + 2))) != 0;
    }

    private static RobotInfo[] currentRobots(RobotController rc) {
        if (pendingObservationRound == rc.getRoundNum() && pendingRobots != null) {
            return pendingRobots;
        }
        return lastRobots;
    }

    private static int currentRobotCount(RobotController rc, RobotInfo[] robots) {
        if (robots == null) {
            return 0;
        }
        if (pendingObservationRound == rc.getRoundNum() && robots == pendingRobots) {
            return Math.min(robots.length, lastRobots.length);
        }
        int count = 0;
        while (count < robots.length && count < lastRobots.length && robots[count] != null) {
            count++;
        }
        return count;
    }

    private static Direction findAvailableCandidate(
            RobotController rc, MapLocation here, MapLocation goal, int minLayer, int maxLayer)
            throws GameActionException {
        buildCandidateOrder(rc, here, goal, minLayer, maxLayer);
        for (int i = 0; i < candidateCount; i++) {
            Direction direction = candidateOrder[i];
            MapLocation next = here.add(direction);
            if (rc.canMove(direction) && !isOccupied(next)) {
                return direction;
            }
            RobotInfo blocker = robotAt(next);
            if (blocker != null && preferredBlocker == null) {
                preferredBlocker = blocker;
                preferredBlockerTile = next;
            }
        }
        return null;
    }

    private static void buildCandidateOrder(
            RobotController rc, MapLocation here, MapLocation goal, int minLayer, int maxLayer) {
        for (int i = 0; i < candidateAdded.length; i++) {
            candidateAdded[i] = false;
        }
        candidateCount = 0;

        Direction facing = rc.getDirection();
        if (facing != Direction.CENTER) {
            addCandidate(here, facing, minLayer, maxLayer);
        }
        Direction clockwise = here.directionTo(goal);
        if (clockwise != Direction.CENTER) {
            for (int i = 0; i < 8; i++) {
                addCandidate(here, clockwise, minLayer, maxLayer);
                clockwise = clockwise.rotateRight();
            }
        }
        for (int i = 0; i < DIRS.length; i++) {
            addCandidate(here, DIRS[i], minLayer, maxLayer);
        }
    }

    private static void addCandidate(MapLocation here, Direction direction, int minLayer, int maxLayer) {
        int index = directionIndex(direction);
        if (index < 0 || candidateAdded[index]) {
            return;
        }
        MapLocation next = here.add(direction);
        int x0 = here.x - WINDOW_R;
        int y0 = here.y - WINDOW_R;
        boolean candidate = LocalBfs.isCandidateWithinLayers(
                next.x, next.y, minLayer, maxLayer, x0, y0);
        if (candidate) {
            candidateAdded[index] = true;
            candidateOrder[candidateCount++] = direction;
        }
    }

    private static int directionIndex(Direction direction) {
        for (int i = 0; i < DIRS.length; i++) {
            if (DIRS[i] == direction) {
                return i;
            }
        }
        return -1;
    }

    private static RobotInfo robotAt(MapLocation loc) {
        for (int i = 0; i < lastRobots.length && lastRobots[i] != null; i++) {
            RobotInfo robot = lastRobots[i];
            if (robot.getID() != robotId && robot.getLocation().equals(loc)) {
                return robot;
            }
        }
        return null;
    }

    private static RobotInfo currentRobotAt(RobotController rc, MapLocation loc) {
        RobotInfo[] robots = currentRobots(rc);
        int count = currentRobotCount(rc, robots);
        for (int i = 0; i < count; i++) {
            RobotInfo robot = robots[i];
            if (robot != null && robot.getID() != rc.getID()
                    && robot.getLocation().equals(loc)) {
                return robot;
            }
        }
        return null;
    }

    private static boolean isOccupied(MapLocation loc) {
        return robotAt(loc) != null;
    }

    private static void noteContention(RobotController rc, RobotInfo blocker, MapLocation tile) {
        int round = rc.getRoundNum();
        if (blocker.getID() == blockerId && tile.x == blockerX && tile.y == blockerY
                && lastBlockerRound == round - 1) {
            blockerRounds++;
        } else {
            blockerRounds = 1;
            blockerId = blocker.getID();
            blockerX = tile.x;
            blockerY = tile.y;
        }
        lastBlockerRound = round;
        if (lastContentionRound != round) {
            contentionWaits++;
            lastContentionRound = round;
        }
        if (blockerRounds >= STATIONARY_THRESHOLD) {
            stationaryX = tile.x;
            stationaryY = tile.y;
            stationaryUntil = round + STATIONARY_ROUNDS;
        }
    }

    private static void clearContention() {
        blockerId = -1;
        blockerRounds = 0;
        blockerX = -1;
        blockerY = -1;
        lastBlockerRound = -1;
        contentionWaits = 0;
        preferredBlocker = null;
        preferredBlockerTile = null;
    }

    private static Result turnAndMove(RobotController rc, Direction direction)
            throws GameActionException {
        if (direction == null || direction == Direction.CENTER) {
            return Result.BLOCKED;
        }
        if (rc.getDirection() != direction && rc.canTurn(direction)) {
            rc.turn(direction);
            if (rc.canMove(direction)) {
                rc.move(direction);
                updateStuckAfterResult(rc, true);
                return Result.MOVED;
            }
            updateStuckAfterResult(rc, false);
            return Result.TURNED;
        }
        if (rc.canMove(direction)) {
            rc.move(direction);
            updateStuckAfterResult(rc, true);
            return Result.MOVED;
        }
        updateStuckAfterResult(rc, false);
        return Result.BLOCKED;
    }

    private static void updateStuckAfterResult(RobotController rc, boolean moved) {
        if (!moved) {
            return;
        }
        MapLocation here = rc.getLocation();
        boolean repeated = false;
        for (int i = 0; i < ringCount; i++) {
            if (ring[i].equals(here)) {
                repeated = true;
                break;
            }
        }
        if (repeated) {
            stuckCount++;
        } else {
            stuckCount = 0;
        }
        if (ringCount < ring.length) {
            ring[ringCount++] = here;
        } else {
            ring[ringIndex] = here;
            ringIndex = (ringIndex + 1) & 7;
        }
    }

    private static Result greedyMove(RobotController rc, MapLocation goal)
            throws GameActionException {
        Direction d = rc.getLocation().directionTo(goal);
        if (d != Direction.CENTER && rc.canMove(d)) {
            if (rc.getDirection() != d && rc.canTurn(d)) {
                rc.turn(d);
            }
            if (rc.canMove(d)) {
                rc.move(d);
                updateStuckAfterResult(rc, true);
                return Result.MOVED;
            }
        }
        return Result.BLOCKED;
    }

    private static Direction greedyDirection(RobotController rc, MapLocation goal) {
        Direction d = rc.getLocation().directionTo(goal);
        if (d != Direction.CENTER && rc.canMove(d) && !isOccupied(rc.getLocation().add(d))) {
            return d;
        }
        for (int i = 0; i < DIRS.length; i++) {
            if (rc.canMove(DIRS[i]) && !isOccupied(rc.getLocation().add(DIRS[i]))) {
                return DIRS[i];
            }
        }
        return null;
    }

    static Direction safeGreedyDirection(RobotController rc, MapLocation goal) {
        if (isBudgetLow(BUG_MIN_LEFT)) {
            return null;
        }
        MapLocation here = rc.getLocation();
        Direction direct = here.directionTo(goal);
        if (direct == Direction.CENTER) {
            return null;
        }
        if (isBudgetLow(CROWD_FALLBACK_MIN_LEFT)) {
            return rc.canMove(direct) ? direct : null;
        }
        if (currentRobotAt(rc, here.add(direct)) == null && rc.canMove(direct)) {
            return direct;
        }
        return findCrowdEscapeDirection(rc, here, goal, here.add(direct));
    }

    /** Forces remaining-bytecode checks in unit tests; pass a negative value to clear. */
    public static void setTestRemaining(int remaining) {
        testRemainingOverride = remaining;
    }

    /** Clears the unit-test remaining-bytecode override. */
    public static void clearTestRemaining() {
        testRemainingOverride = -1;
    }

    private static boolean isBudgetLow(int threshold) {
        if (testRemainingOverride >= 0) {
            return testRemainingOverride < threshold;
        }
        return ratatouillians.RobotPlayer.trackBytecodes && Clock.getBytecodesLeft() < threshold;
    }

    private static int hash(int id, int round) {
        return (id * 1103515245 + round * 12345) >>> 16;
    }

    public static boolean isBugActive() {
        return BugNav.isActive();
    }

    public static int getStuckCount() {
        return stuckCount;
    }
}
