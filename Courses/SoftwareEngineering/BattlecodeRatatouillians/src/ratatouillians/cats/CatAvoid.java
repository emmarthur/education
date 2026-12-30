package ratatouillians.cats;

import battlecode.common.*;

import ratatouillians.team.SqueakLib;

/**
 * CatAvoid - keeps baby rats out of a cat's way while they still head for their destination.
 * Fighters are excluded (see CatFighter); everyone else uses this.
 *
 * Each turn BabyRat.run() calls update() with the robots it already sensed. Cats are remembered
 * for a few rounds, because a rat's 90 degree vision cone loses sight of a cat as soon as it
 * walks past. When a cat is in the way, adjust() commits to a detour: it picks a waypoint well
 * to one side of the cat and walks there before continuing to the real destination (re-deciding
 * every step would make the rat dither in front of the cat). Every step is also scored by how
 * dangerous its tile is. If a cat is right on top of the rat, evade() sidesteps immediately.
 *
 * Danger comes from the spec: a cat sees up to sqrt(17) in a 180 degree cone and can target
 * rats there, it pounces up to sqrt(13), it scratches adjacent rats, and it kills any rat it
 * walks onto, so the tiles in front of it are risky too. Each robot runs its own copy of this
 * code, so the static fields below are per-robot state.
 */
public class CatAvoid {

    // ---- Settings ----

    /** Master switch. false = rats ignore cats. */
    public static final boolean ENABLED = true;

    /** Only cats within this squared distance of the rat are noticed. */
    private static final int AWARE_RADIUS_SQ = 36;

    /** A cat that has not been seen for this many rounds is forgotten (matches T9's 15 rounds). */
    private static final int MEMORY_ROUNDS = 15;

    /** Tiles within this squared distance of a cat's body carry risk. */
    private static final int DANGER_SQ = 17;

    /** A cat sees up to sqrt(17) in a 180 degree cone (from the spec). */
    private static final int CAT_VISION_RADIUS_SQ = 17;
    private static final int CAT_VISION_ANGLE = 180;

    /** Extra risk for tiles just in front of a cat (it walks forward onto rats). */
    private static final int FRONT_RISK = 40;

    /** If the rat's own tile has at least this much risk, it sidesteps right away. */
    private static final int EMERGENCY_RISK = 60;

    /** If a tile this risky lies on the straight way to the target, take a detour. */
    private static final int BLOCK_RISK = 30;

    /** How many tiles ahead to look for a blocking cat. */
    private static final int LOOK_AHEAD = 4;

    /** The detour waypoint is this many tiles to the side of the cat. */
    private static final int DETOUR_OFFSET = 6;

    /** A detour is dropped after this many rounds, or when we are this close (squared) to its waypoint. */
    private static final int DETOUR_ROUNDS = 25;
    private static final int DETOUR_ARRIVE_SQ = 5;

    /** What one point of risk is worth in distance units (10 units = one tile of progress). */
    private static final int DANGER_WEIGHT = 4;

    /** Small bonus for the direction the rat already wanted, so it does not swerve for nothing. */
    private static final int PREFER_BONUS = 3;

    /** Added to the cost of standing still, so a rat only waits when every step is clearly worse. */
    private static final int STAY_PENALTY = 5;

    private static final Direction[] DIRS = {
        Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
        Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST,
    };

    // ---- Remembered cats (parallel arrays) ----
    private static final int MAX_CATS = 4;
    private static final int[] catId = new int[MAX_CATS];
    private static final MapLocation[] catLoc = new MapLocation[MAX_CATS];
    private static final Direction[] catDir = new Direction[MAX_CATS];
    private static final int[] catSeen = new int[MAX_CATS];
    private static int catCount = 0;

    // ---- Current detour ----
    private static MapLocation detour = null;
    private static int detourUntil = 0;

    /**
     * Update the remembered cats from what this rat sensed this turn. Pass applies = false for
     * robots that should not avoid cats (fighters); then nothing is remembered and isActive()
     * stays false.
     */
    public static void update(RobotController rc, RobotInfo[] robots, boolean applies) {
        if (!ENABLED || !applies) {
            catCount = 0;
            detour = null;
            return;
        }
        int round = rc.getRoundNum();
        MapLocation me = rc.getLocation();
        recordVisibleCats(me, robots, round);
        recordSqueakedCats(rc, me, round);
        pruneOldCats(round);
    }

    private static void recordVisibleCats(MapLocation me, RobotInfo[] robots, int round) {
        for (RobotInfo r : robots) {
            if (r.getType() == UnitType.CAT
                    && me.distanceSquaredTo(r.getLocation()) <= AWARE_RADIUS_SQ) {
                upsertCat(r.getID(), r.getLocation(), r.getDirection(), round);
            }
        }
    }

    private static void recordSqueakedCats(RobotController rc, MapLocation me, int round) {
        try {
            MapLocation[] squeakedCats = SqueakLib.receiveCatLocations(rc);
            for (MapLocation sLoc : squeakedCats) {
                if (sLoc != null && me.distanceSquaredTo(sLoc) <= AWARE_RADIUS_SQ) {
                    int synId = -1000 - (sLoc.x * 64 + sLoc.y);
                    upsertCat(synId, sLoc, Direction.CENTER, round);
                }
            }
        } catch (GameActionException ignored) {
            // No squeaks available
        }
    }

    private static void upsertCat(int id, MapLocation loc, Direction dir, int round) {
        int slot = findSlot(id);
        if (slot < 0) {
            if (catCount >= MAX_CATS) {
                return;
            }
            slot = catCount++;
        }
        catId[slot] = id;
        catLoc[slot] = loc;
        catDir[slot] = dir;
        catSeen[slot] = round;
    }

    private static int findSlot(int id) {
        for (int i = 0; i < catCount; i++) {
            if (catId[i] == id) {
                return i;
            }
        }
        return -1;
    }

    private static void pruneOldCats(int round) {
        int kept = 0;
        for (int i = 0; i < catCount; i++) {
            if (round - catSeen[i] <= MEMORY_ROUNDS) {
                if (kept != i) {
                    catId[kept] = catId[i];
                    catLoc[kept] = catLoc[i];
                    catDir[kept] = catDir[i];
                    catSeen[kept] = catSeen[i];
                }
                kept++;
            }
        }
        catCount = kept;
    }

    /** True if a cat is remembered (or a detour is under way), so movement should account for it. */
    public static boolean isActive() {
        return catCount > 0 || detour != null;
    }

    /** How dangerous it is to stand on this tile, from every remembered cat (0 = safe). */
    public static int riskAt(MapLocation tile) {
        int risk = 0;
        for (int i = 0; i < catCount; i++) {
            MapLocation o = catLoc[i];   // bottom-left tile of the cat's 2x2 body
            Direction f = catDir[i];

            // Squared distance from the tile to the nearest tile of the cat's body.
            int ddx = Math.max(0, Math.max(o.x - tile.x, tile.x - (o.x + 1)));
            int ddy = Math.max(0, Math.max(o.y - tile.y, tile.y - (o.y + 1)));
            int d2 = ddx * ddx + ddy * ddy;

            if (d2 <= DANGER_SQ) {
                boolean seen = o.isWithinDistanceSquared(
                    tile, CAT_VISION_RADIUS_SQ, f, CAT_VISION_ANGLE, true);
                risk += (DANGER_SQ + 1 - d2) * (seen ? 6 : 3);
            }

            // The cat walks forward and kills any rat it steps onto.
            if (f != Direction.CENTER) {
                for (int k = 1; k <= 3; k++) {
                    int fx = o.x + f.dx * k;
                    int fy = o.y + f.dy * k;
                    if (Math.abs(tile.x - fx) <= 1 && Math.abs(tile.y - fy) <= 1) {
                        risk += FRONT_RISK;
                        break;
                    }
                }
            }
        }
        return risk;
    }

    /** True when the rat is in enough danger that evade() would attempt an emergency sidestep. */
    public static boolean isInImmediateDanger(MapLocation tile) {
        return riskAt(tile) >= EMERGENCY_RISK;
    }

    /** Rough walking distance between two tiles, in tenths of a tile. */
    private static int distCost(MapLocation a, MapLocation b) {
        int dx = Math.abs(a.x - b.x);
        int dy = Math.abs(a.y - b.y);
        return 10 * Math.max(dx, dy) + 4 * Math.min(dx, dy);
    }

    /**
     * The best step to take given the cats nearby. If a cat is in the way, the rat first commits
     * to a detour waypoint beside it; then every open direction is scored as (distance left to
     * the goal) + (risk of the tile it lands on) and the cheapest wins. 'preferred' is the
     * direction the rat was going to take anyway (may be null).
     *
     * Returns 'preferred' unchanged if no cat is remembered and no detour is under way, and null
     * if standing still beats every step (wait for the cat to pass).
     */
    public static Direction adjust(RobotController rc, Direction preferred, MapLocation target) {
        return adjust(rc, preferred, target, true);
    }

    private static Direction adjust(RobotController rc, Direction preferred, MapLocation target,
                                    boolean allowDetour) {
        if (catCount == 0 && detour == null) {
            return preferred;
        }
        MapLocation here = rc.getLocation();
        if (target == null) {
            target = here;
        }
        MapLocation goal = allowDetour ? chooseGoal(rc, here, target) : target;

        Direction best = null;
        int bestCost = distCost(here, goal) + DANGER_WEIGHT * riskAt(here) + STAY_PENALTY;
        for (Direction d : DIRS) {
            if (!rc.canMove(d)) continue;
            MapLocation n = here.add(d);
            int cost = distCost(n, goal) + DANGER_WEIGHT * riskAt(n);
            if (d == preferred) {
                cost -= PREFER_BONUS;
            }
            if (cost < bestCost) {
                bestCost = cost;
                best = d;
            }
        }
        return best;
    }

    /** The real target, or the detour waypoint if a cat is in the way. */
    private static MapLocation chooseGoal(RobotController rc, MapLocation here, MapLocation target) {
        int round = rc.getRoundNum();

        // Drop a detour that is finished or too old.
        if (detour != null
                && (here.distanceSquaredTo(detour) <= DETOUR_ARRIVE_SQ || round > detourUntil)) {
            detour = null;
        }
        if (detour == null && catCount > 0 && isBlocked(here, target)) {
            detour = chooseDetour(rc, here, target);
            detourUntil = round + DETOUR_ROUNDS;
        }
        return detour != null ? detour : target;
    }

    /** True if a risky tile lies on the straight way from here to the target. */
    private static boolean isBlocked(MapLocation here, MapLocation target) {
        Direction p = here.directionTo(target);
        if (p == null || p == Direction.CENTER) {
            return false;
        }
        for (int k = 1; k <= LOOK_AHEAD; k++) {
            if (riskAt(here.translate(p.dx * k, p.dy * k)) >= BLOCK_RISK) {
                return true;
            }
        }
        return false;
    }

    /** A waypoint DETOUR_OFFSET tiles to the left or right of the nearest cat, whichever is better. */
    private static MapLocation chooseDetour(RobotController rc, MapLocation here, MapLocation target) {
        Direction p = here.directionTo(target);

        // The cat closest to us is the one in the way.
        int nearest = 0;
        int nearestDist = Integer.MAX_VALUE;
        for (int i = 0; i < catCount; i++) {
            int d = here.distanceSquaredTo(catLoc[i]);
            if (d < nearestDist) {
                nearestDist = d;
                nearest = i;
            }
        }
        MapLocation c = catLoc[nearest];

        // Perpendicular to our direction of travel: left = (-dy, dx), right = (dy, -dx).
        MapLocation left = clampToMap(rc, c.translate(-p.dy * DETOUR_OFFSET, p.dx * DETOUR_OFFSET));
        MapLocation right = clampToMap(rc, c.translate(p.dy * DETOUR_OFFSET, -p.dx * DETOUR_OFFSET));

        int leftCost = distCost(here, left) + distCost(left, target) + DANGER_WEIGHT * riskAt(left);
        int rightCost = distCost(here, right) + distCost(right, target) + DANGER_WEIGHT * riskAt(right);
        return leftCost <= rightCost ? left : right;
    }

    /** Keep a waypoint on the map (one tile in from the edge). */
    private static MapLocation clampToMap(RobotController rc, MapLocation loc) {
        int x = Math.max(1, Math.min(rc.getMapWidth() - 2, loc.x));
        int y = Math.max(1, Math.min(rc.getMapHeight() - 2, loc.y));
        return new MapLocation(x, y);
    }

    /**
     * Emergency sidestep: if the rat's own tile is very risky, take the safest step right now
     * (staying loosely near 'home', usually the king). Returns true if the rat moved.
     */
    public static boolean evade(RobotController rc, MapLocation home) throws GameActionException {
        if (catCount == 0 || !rc.isMovementReady()) {
            return false;
        }
        if (!isInImmediateDanger(rc.getLocation())) {
            return false;
        }
        Direction d = adjust(rc, null, home, false);
        if (d == null) {
            return false;
        }
        if (rc.getDirection() != d && rc.canTurn(d)) {
            rc.turn(d);
        }
        if (!rc.canMove(d)) {
            return false;
        }
        rc.move(d);
        rc.setIndicatorString("avoiding a cat");
        return true;
    }
}
