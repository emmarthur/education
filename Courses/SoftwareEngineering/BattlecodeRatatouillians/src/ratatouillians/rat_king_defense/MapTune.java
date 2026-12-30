package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

/**
 * Per-map timing and bank gates taken from the step-4 v2 42-map logs
 * (remaining cheese on each spawn, king HP on each threat line, death round).
 *
 * <p>T11, T12, T13, and T14 bank floors stay at the card values. Every map's median
 * sampled bank was at least 570, and every map reached 1400, so 150 / 20 / 15 / 40 / 500 / 80
 * were already below the cheese those tasks see. What the logs falsified is T16's round-150
 * start (12 maps are already over) and the lifeboat pair (bank 350, HP 120): when HP finally
 * falls under 120 the bank is often 50-140. T15 starts earlier only on maps whose first
 * threat is at round 30 or sooner and whose area is at most 1600.
 *
 * <p>Maps that share a width and height share one row, using the earliest start and the
 * lowest lifeboat bank in that size. The engine does not expose the map name, and two
 * 20x20 starts collide, so size is the key a robot can actually read.
 */
public final class MapTune {

    /** Card defaults, also used for tests and any size that is not in the table. */
    public static final Gates DEFAULT = new Gates(0, 0, 150, 350, 120, 0);

    /** width, height, T16 start, lifeboat bank, lifeboat HP, T15 start (0 = card default). */
    public static final Gates[] BY_SIZE = {
            new Gates(20, 20, 30, 140, 220, 6),   // averyfineline, canyoudig, evileye, tiny, whereisthecheese
            new Gates(35, 25, 30, 350, 220, 10),  // starvation
            new Gates(30, 30, 8, 100, 220, 10),   // DefaultSmall, arrows, cheesefarm, closeup, dirtfulcat, toomuchcheese
            new Gates(59, 20, 70, 70, 120, 0),    // cheesebottles
            new Gates(20, 60, 150, 350, 220, 0),  // corridorofdoomanddespair
            new Gates(30, 40, 30, 350, 120, 10),  // popthecork
            new Gates(50, 25, 70, 60, 120, 0),    // sittingducks
            new Gates(40, 34, 70, 70, 120, 0),    // ZeroDay
            new Gates(41, 35, 70, 80, 120, 0),    // mercifullattice
            new Gates(50, 30, 30, 350, 220, 0),   // Meow
            new Gates(34, 46, 70, 50, 120, 0),    // minimaze
            new Gates(45, 35, 30, 350, 220, 6),   // thunderdome
            new Gates(40, 40, 8, 110, 220, 6),    // knifefight, whatsthecatdoin
            new Gates(50, 34, 70, 350, 120, 0),   // pipes
            new Gates(35, 50, 70, 90, 120, 0),    // peaceinourtime
            new Gates(60, 30, 150, 350, 120, 0),  // rift
            new Gates(45, 45, 30, 350, 220, 0),   // DefaultMedium
            new Gates(50, 41, 70, 350, 120, 0),   // hatefullattice
            new Gates(45, 50, 70, 350, 120, 0),   // EscapeTheNight
            new Gates(60, 40, 70, 70, 220, 0),    // TheHeist, jail
            new Gates(50, 50, 70, 100, 220, 0),   // dirtpassageway, keepout, trapped
            new Gates(60, 60, 30, 50, 220, 0),    // DefaultLarge, Nofreecheese, averystrangespace, cheeseguardians,
                                                  // safelycontained, streetsofnewyork, uneruesansfin, wallsofparadis
    };

    private MapTune() {}

    public static final class Gates {
        public final int width;
        public final int height;
        public final int t16Start;
        public final int lifeboatBank;
        public final int lifeboatHp;
        /** 0 means default area-based T15 start (12 / 15 on tiny maps). */
        public final int t15Start;

        public Gates(int width, int height, int t16Start, int lifeboatBank, int lifeboatHp, int t15Start) {
            this.width = width;
            this.height = height;
            this.t16Start = t16Start;
            this.lifeboatBank = lifeboatBank;
            this.lifeboatHp = lifeboatHp;
            this.t15Start = t15Start;
        }
    }

    public static Gates forController(RobotController rc) throws GameActionException {
        if (rc == null) {
            return DEFAULT;
        }
        int w = rc.getMapWidth();
        int h = rc.getMapHeight();
        if (w <= 0 || h <= 0) {
            return DEFAULT;
        }
        return forSize(w, h);
    }

    public static Gates forSize(int w, int h) {
        for (int i = 0; i < BY_SIZE.length; i++) {
            Gates row = BY_SIZE[i];
            if (row.width == w && row.height == h) {
                return row;
            }
        }
        return DEFAULT;
    }

    /**
     * On large square fast-contact maps, keeps the king within its home-side radius instead of
     * rotating through a mine beyond the center and meeting the enemy rush head-on.
     */
    public static boolean isSafeKingMine(
            int width, int height, MapLocation home, MapLocation mine) {
        if (home == null || mine == null) {
            return false;
        }
        if (!isLargeFastContactMap(width, height)) {
            return true;
        }
        MapLocation center = new MapLocation(width / 2, height / 2);
        return home.distanceSquaredTo(mine) <= home.distanceSquaredTo(center);
    }

    /** Large square maps have enough open distance for both kings' routes to collide near center. */
    public static boolean isLargeFastContactMap(int width, int height) {
        return width == height && (long) width * height >= 3000;
    }

    /** Rift is the 60x30 long-lane map where a rich king needs late T11 replacements. */
    public static boolean isRiftMap(int width, int height) {
        return width == 60 && height == 30;
    }
}
