package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import ratatouillians.rat_king_defense.ThreatLib.ThreatLevel;
import ratatouillians.rat_king_defense.ThreatLib.ThreatSummary;

import ratatouillians.RobotPlayer;
import ratatouillians.king.RatKing;

/**
 * KingEvasionLib (T4) - scores all 8 move directions (and holding position) so the Rat King steps
 * out of straight/diagonal throw lanes, away from swarms and threatening cats, prefers wall/dirt
 * cover, avoids map corners/edges, and stays within ~5 tiles of its home cheese mine unless
 * HP < 200. Waits 15 consecutive SAFE rounds before walking back to the mine.
 *
 * <p>In matches only cats are fled from: against enemy rats the king holds its tile
 * ({@link #holdsAgainstRats}).
 *
 * <p>Bytecode-optimized: filters enemies/cats once, precomputes throw-line exposure across the
 * 5x5 neighborhood around {@code here} once per carrier (avoiding redundant 9x ray traces), and
 * uses pure integer (x, y) grid checks so {@code RAT_KING} stays well under its 20,000-bytecode
 * limit.
 */
public final class KingEvasionLib {

    /** Consecutive SAFE rounds required after retreating before walking back to the home mine. */
    public static final int SAFE_ROUNDS_TO_END_RETREAT = 15;

    /** ~5-tile mine leash squared distance (5^2 = 25). */
    public static final int MINE_LEASH_DIST_SQ = 25;

    /** Maximum thrown-rat reach in tiles (Chebyshev distance along straight/diagonal line). */
    public static final int THROW_LINE_MAX_DIST = 8;

    /** Bank threshold below which the ~5-tile mine leash is strictly enforced. */
    public static final int STRICT_LEASH_CHEESE_THRESHOLD = 400;

    /** King HP threshold below which the mine leash breaks so a dying king can flee freely. */
    public static final int EMERGENCY_LEASH_BREAK_HP = 200;

    private static final int GRID_RADIUS = 8;
    private static final int GRID_SIZE = GRID_RADIUS * 2 + 1;
    private static final int STAY_SAFETY_MARGIN = 40;

    private static boolean retreating = false;
    private static int consecutiveSafeRounds = 0;

    private KingEvasionLib() {}

    /** Reset tracked retreat cooldown state (used between matches/unit tests). */
    public static void reset() {
        retreating = false;
        consecutiveSafeRounds = 0;
    }

    /** Whether T4 retreat mode (or its 15-round safe settle cooldown) is currently active. */
    public static boolean isRetreating() {
        return retreating;
    }

    /** Number of consecutive SAFE rounds observed since the last retreat trigger. */
    public static int getConsecutiveSafeRounds() {
        return consecutiveSafeRounds;
    }

    /**
     * True when T1 reports a threat that requires T4 evasion: {@code THROW_DANGER},
     * {@code RAT_SWARM}, or {@code CAT_DANGER} (checked via unmasked flags).
     */
    public static boolean isRetreatTrigger(ThreatSummary summary) {
        return summary != null
                && (summary.hasThrowDanger || summary.hasSwarm || summary.hasCatDanger);
    }

    /**
     * True when the king should stand still and bite instead of stepping: an enemy rat is close,
     * or enemy rats are the only danger. A rat trap (50 damage and a stun) only goes off when the
     * king moves onto it, and the rats attacking a king lay them on the tiles around it, so a king
     * that steps away from rats loses far more health than one that stands. The king still walks
     * away from a cat, as long as no enemy rat is close enough to have trapped the way out.
     */
    public static boolean holdsAgainstRats(ThreatSummary summary) {
        if (summary == null) {
            return false;
        }
        if (summary.hasCloseRats) {
            return true;
        }
        return (summary.hasThrowDanger || summary.hasSwarm) && !summary.hasCatDanger;
    }

    /**
     * Updates retreat state for the current turn.
     *
     * @return {@code true} if T4 is actively retreating or still in the 15-round SAFE settle window
     *     (so normal {@code moveKing} should not walk back into danger yet).
     */
    public static boolean updateRetreatState(ThreatSummary summary) {
        if (isRetreatTrigger(summary)) {
            retreating = true;
            consecutiveSafeRounds = 0;
            return true;
        }
        if (!retreating) {
            return false;
        }
        if (summary != null && summary.level == ThreatLevel.SAFE) {
            consecutiveSafeRounds++;
            if (consecutiveSafeRounds >= SAFE_ROUNDS_TO_END_RETREAT) {
                retreating = false;
                consecutiveSafeRounds = 0;
                return false;
            }
            return true;
        }
        consecutiveSafeRounds = 0;
        return false;
    }

    private static boolean[] buildBlockedGrid(MapLocation origin, MapInfo[] mapInfos) {
        boolean[] blocked = new boolean[GRID_SIZE * GRID_SIZE];
        if (origin == null || mapInfos == null) {
            return blocked;
        }
        int ox = origin.x;
        int oy = origin.y;
        for (int i = 0; i < mapInfos.length; i++) {
            markBlockedTile(blocked, ox, oy, mapInfos[i]);
        }
        return blocked;
    }

    private static void markBlockedTile(boolean[] blocked, int ox, int oy, MapInfo info) {
        if (info == null || (!info.isWall() && !info.isDirt())) {
            return;
        }
        MapLocation loc = info.getMapLocation();
        int gx = loc.x - ox + GRID_RADIUS;
        int gy = loc.y - oy + GRID_RADIUS;
        if (gx >= 0 && gx < GRID_SIZE && gy >= 0 && gy < GRID_SIZE) {
            blocked[gy * GRID_SIZE + gx] = true;
        }
    }

    private static boolean isTileBlockedXY(
            int x, int y, boolean[] blockedGrid, int ox, int oy) {
        if (blockedGrid == null) {
            return false;
        }
        int gx = x - ox + GRID_RADIUS;
        int gy = y - oy + GRID_RADIUS;
        if (gx < 0 || gx >= GRID_SIZE || gy < 0 || gy >= GRID_SIZE) {
            return false;
        }
        return blockedGrid[gy * GRID_SIZE + gx];
    }

    private static int stepSign(int d) {
        return d == 0 ? 0 : (d > 0 ? 1 : -1);
    }

    private static boolean isRayBlockedXY(
            int x0, int y0, int x1, int y1, boolean[] blockedGrid, int ox, int oy) {
        int dx = x1 - x0;
        int dy = y1 - y0;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        int sx = stepSign(dx);
        int sy = stepSign(dy);
        int cx = x0;
        int cy = y0;
        for (int s = 1; s < steps; s++) {
            cx += sx;
            cy += sy;
            if (isTileBlockedXY(cx, cy, blockedGrid, ox, oy)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True if any tile of the king's 3x3 body centered at {@code kingCenter} sits on an unblocked
     * straight or diagonal line within {@value #THROW_LINE_MAX_DIST} tiles of {@code carrierLoc}.
     */
    public static boolean isOnThrowLine(
            MapLocation carrierLoc, MapLocation kingCenter, MapInfo[] mapInfos) {
        if (carrierLoc == null || kingCenter == null) {
            return false;
        }
        boolean[] blocked = buildBlockedGrid(kingCenter, mapInfos);
        return computeThrowExposurePenaltyXY(
                        carrierLoc.x,
                        carrierLoc.y,
                        kingCenter.x,
                        kingCenter.y,
                        blocked,
                        kingCenter.x,
                        kingCenter.y)
                > 0;
    }

    private static boolean outOfThrowBand(int dx, int dy, int margin) {
        int absDx = Math.abs(dx);
        int absDy = Math.abs(dy);
        if (Math.max(absDx, absDy) > THROW_LINE_MAX_DIST + margin) {
            return true;
        }
        int diag1 = Math.abs(dx - dy);
        int diag2 = Math.abs(dx + dy);
        return absDx > margin && absDy > margin && diag1 > 2 * margin && diag2 > 2 * margin;
    }

    private static boolean isOpenThrowRay(
            int cx, int cy, int tx, int ty, boolean[] blockedGrid, int ox, int oy) {
        int rdx = tx - cx;
        int rdy = ty - cy;
        if (rdx == 0 && rdy == 0) {
            return false;
        }
        int ardx = Math.abs(rdx);
        int ardy = Math.abs(rdy);
        if (rdx != 0 && rdy != 0 && ardx != ardy) {
            return false;
        }
        int dist = Math.max(ardx, ardy);
        return dist <= THROW_LINE_MAX_DIST && !isRayBlockedXY(cx, cy, tx, ty, blockedGrid, ox, oy);
    }

    private static int computeThrowExposurePenaltyXY(
            int cx,
            int cy,
            int kx,
            int ky,
            boolean[] blockedGrid,
            int ox,
            int oy) {
        int dx = kx - cx;
        int dy = ky - cy;
        if (outOfThrowBand(dx, dy, 1)) {
            return 0;
        }
        int exposedTiles = 0;
        for (int ix = -1; ix <= 1; ix++) {
            for (int iy = -1; iy <= 1; iy++) {
                if (isOpenThrowRay(cx, cy, kx + ix, ky + iy, blockedGrid, ox, oy)) {
                    exposedTiles++;
                }
            }
        }
        if (exposedTiles == 0) {
            return 0;
        }
        int absDx = Math.abs(dx);
        int absDy = Math.abs(dy);
        boolean centerOnAxis = absDx == 0 || absDy == 0 || absDx == absDy;
        return 700 + exposedTiles * 120 + (centerOnAxis ? 250 : 0);
    }

    /**
     * Precomputes a 25-bit mask over the 5x5 neighborhood [ox-2..ox+2, oy-2..oy+2] of tiles
     * exposed to an unblocked straight/diagonal throw from carrier (cx, cy).
     */
    private static int buildCarrierHitMask(
            int cx, int cy, int ox, int oy, boolean[] blockedGrid) {
        if (outOfThrowBand(ox - cx, oy - cy, 2)) {
            return 0;
        }
        int mask = 0;
        for (int ny = -2; ny <= 2; ny++) {
            int rowBase = (ny + 2) * 5;
            for (int nx = -2; nx <= 2; nx++) {
                if (isOpenThrowRay(cx, cy, ox + nx, oy + ny, blockedGrid, ox, oy)) {
                    mask |= (1 << (rowBase + nx + 2));
                }
            }
        }
        return mask;
    }

    private static int countMaskHits(int mask, int relX, int relY) {
        if (mask == 0) {
            return 0;
        }
        int hits = 0;
        int startX = relX + 1; // relX in {-1, 0, 1} -> center in 5x5 index {1, 2, 3}
        int startY = relY + 1;
        for (int iy = 0; iy < 3; iy++) {
            int row = (startY + iy) * 5 + startX;
            if ((mask & (1 << row)) != 0) hits++;
            if ((mask & (1 << (row + 1))) != 0) hits++;
            if ((mask & (1 << (row + 2))) != 0) hits++;
        }
        return hits;
    }

    /**
     * True if a wall or dirt tile sits along the direct line between {@code carrierLoc} and
     * {@code kingCenter}.
     */
    public static boolean hasCoverBetween(
            MapLocation carrierLoc, MapLocation kingCenter, MapInfo[] mapInfos) {
        if (carrierLoc == null || kingCenter == null || mapInfos == null) {
            return false;
        }
        boolean[] blocked = buildBlockedGrid(kingCenter, mapInfos);
        return hasCoverBetweenXY(
                carrierLoc.x,
                carrierLoc.y,
                kingCenter.x,
                kingCenter.y,
                blocked,
                kingCenter.x,
                kingCenter.y);
    }

    private static boolean hasCoverBetweenXY(
            int cx, int cy, int kx, int ky, boolean[] blockedGrid, int ox, int oy) {
        int dx = kx - cx;
        int dy = ky - cy;
        int adx = dx >= 0 ? dx : -dx;
        int ady = dy >= 0 ? dy : -dy;
        int steps = adx > ady ? adx : ady;
        if (steps <= 1) {
            return false;
        }
        int half = steps / 2;
        for (int s = 1; s < steps; s++) {
            int px = cx + (dx >= 0 ? (dx * s + half) / steps : (dx * s - half) / steps);
            int py = cy + (dy >= 0 ? (dy * s + half) / steps : (dy * s - half) / steps);
            if (isTileBlockedXY(px, py, blockedGrid, ox, oy)) {
                return true;
            }
        }
        return false;
    }

    private static int enemyBodyDistSqXY(int kx, int ky, int ex, int ey) {
        int dx = Math.abs(ex - kx) - 1;
        int dy = Math.abs(ey - ky) - 1;
        if (dx < 0) dx = 0;
        if (dy < 0) dy = 0;
        return dx * dx + dy * dy;
    }

    private static int catBodyDistSqXY(int kx, int ky, int catX, int catY) {
        int dx = Math.max(0, Math.max(catX - (kx + 1), (kx - 1) - (catX + 1)));
        int dy = Math.max(0, Math.max(catY - (ky + 1), (ky - 1) - (catY + 1)));
        return dx * dx + dy * dy;
    }

    private static int countOpenEscapeNeighborsXY(
            int kx, int ky, boolean[] blockedGrid, int ox, int oy, int mapWidth, int mapHeight) {
        int open = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if ((dx != 0 || dy != 0)
                        && isEscapeNeighborOpen(
                                kx + dx, ky + dy, blockedGrid, ox, oy, mapWidth, mapHeight)) {
                    open++;
                }
            }
        }
        return open;
    }

    private static boolean isEscapeNeighborOpen(
            int nx, int ny, boolean[] blockedGrid, int ox, int oy, int mapWidth, int mapHeight) {
        if (nx < 1 || nx > mapWidth - 2 || ny < 1 || ny > mapHeight - 2) {
            return false;
        }
        return !isTileBlockedXY(nx, ny, blockedGrid, ox, oy);
    }

    /**
     * Scores a candidate king center tile across all nearby enemies, carriers/throw lines,
     * dirt/wall cover, threatening cats, map corners, and the ~5-tile mine leash.
     */
    public static int scoreCandidatePosition(
            MapLocation cand,
            Team myTeam,
            RobotInfo[] nearbyRobots,
            MapInfo[] mapInfos,
            MapLocation homeMine,
            int kingHp,
            int globalCheese,
            int mapWidth,
            int mapHeight) {
        if (cand == null || myTeam == null) {
            return Integer.MIN_VALUE;
        }
        boolean[] blocked = buildBlockedGrid(cand, mapInfos);
        ThreatFilter f = ThreatFilter.from(myTeam, nearbyRobots, cand.x, cand.y, blocked);
        return scoreCandidateXY(
                cand.x,
                cand.y,
                f,
                blocked,
                cand.x,
                cand.y,
                homeMine,
                kingHp,
                globalCheese,
                mapWidth,
                mapHeight);
    }

    /** Pre-extracted enemy & cat coordinates + per-carrier 5x5 hit masks. */
    private static final class ThreatFilter {
        final int enemyCount;
        final int[] ex;
        final int[] ey;
        final boolean[] eCarrier;
        final int[] eHitMask;
        final int catCount;
        final RobotInfo[] cats;
        final int[] cx;
        final int[] cy;

        private ThreatFilter(
                int enemyCount,
                int[] ex,
                int[] ey,
                boolean[] eCarrier,
                int[] eHitMask,
                int catCount,
                RobotInfo[] cats,
                int[] cx,
                int[] cy) {
            this.enemyCount = enemyCount;
            this.ex = ex;
            this.ey = ey;
            this.eCarrier = eCarrier;
            this.eHitMask = eHitMask;
            this.catCount = catCount;
            this.cats = cats;
            this.cx = cx;
            this.cy = cy;
        }

        static ThreatFilter from(
                Team myTeam, RobotInfo[] nearby, int ox, int oy, boolean[] blockedGrid) {
            if (nearby == null || nearby.length == 0) {
                return new ThreatFilter(
                        0,
                        new int[0],
                        new int[0],
                        new boolean[0],
                        new int[0],
                        0,
                        new RobotInfo[0],
                        new int[0],
                        new int[0]);
            }
            int n = nearby.length;
            Team enemyTeam = myTeam.opponent();
            int[] ex = new int[n];
            int[] ey = new int[n];
            boolean[] eCarrier = new boolean[n];
            int[] eHitMask = new int[n];
            RobotInfo[] cats = new RobotInfo[n];
            int[] cx = new int[n];
            int[] cy = new int[n];
            int ec = 0;
            int cc = 0;

            for (int i = 0; i < n; i++) {
                RobotInfo r = nearby[i];
                if (r == null) {
                    continue;
                }
                if (r.getType() == UnitType.CAT) {
                    MapLocation loc = r.getLocation();
                    cats[cc] = r;
                    cx[cc] = loc.x;
                    cy[cc] = loc.y;
                    cc++;
                } else if (r.getTeam() == enemyTeam) {
                    MapLocation loc = r.getLocation();
                    ex[ec] = loc.x;
                    ey[ec] = loc.y;
                    boolean carrier = r.getCarryingRobot() != null;
                    eCarrier[ec] = carrier;
                    if (carrier) {
                        eHitMask[ec] = buildCarrierHitMask(loc.x, loc.y, ox, oy, blockedGrid);
                    }
                    ec++;
                }
            }
            return new ThreatFilter(ec, ex, ey, eCarrier, eHitMask, cc, cats, cx, cy);
        }
    }

    private static int scoreCandidateXY(
            int kx,
            int ky,
            ThreatFilter f,
            boolean[] blockedGrid,
            int ox,
            int oy,
            MapLocation homeMine,
            int kingHp,
            int globalCheese,
            int mapWidth,
            int mapHeight) {
        int score = scoreCatHazards(kx, ky, f)
                + scoreEnemyHazards(kx, ky, f, blockedGrid, ox, oy)
                + scoreEdgesAndExits(kx, ky, blockedGrid, ox, oy, mapWidth, mapHeight)
                + scoreMineLeash(
                        kx, ky, homeMine, f, blockedGrid, ox, oy, kingHp, globalCheese);
        return score;
    }

    private static int scoreCatHazards(int kx, int ky, ThreatFilter f) {
        int score = 0;
        for (int i = 0; i < f.catCount; i++) {
            int catD2 = catBodyDistSqXY(kx, ky, f.cx[i], f.cy[i]);
            score -= 900 / (catD2 + 1);
            score += Math.min(catD2, 36) * 5;
            if (catD2 <= 18) {
                score -= catConeAndPouncePenalty(kx, ky, f.cats[i]);
            }
        }
        return score;
    }

    private static int catConeAndPouncePenalty(int kx, int ky, RobotInfo cat) {
        MapLocation candLoc = new MapLocation(kx, ky);
        int pen = ThreatLib.isCatThreateningKing(candLoc, cat) ? 1200 : 0;
        return pen + (CatRulesLib.isInCatPouncePath(candLoc, cat) ? 1000 : 0);
    }

    private static int scoreEnemyHazards(
            int kx, int ky, ThreatFilter f, boolean[] blockedGrid, int ox, int oy) {
        int score = 0;
        int relX = kx - ox;
        int relY = ky - oy;
        for (int i = 0; i < f.enemyCount; i++) {
            int rx = f.ex[i];
            int ry = f.ey[i];
            int d2 = enemyBodyDistSqXY(kx, ky, rx, ry);
            score -= 600 / (d2 + 1);
            score += Math.min(d2, 36) * 4;
            if (f.eCarrier[i]) {
                score += scoreCarrierThrowRisk(kx, ky, rx, ry, d2, f.eHitMask[i], relX, relY, blockedGrid, ox, oy);
            }
        }
        return score;
    }

    private static int scoreCarrierThrowRisk(
            int kx,
            int ky,
            int rx,
            int ry,
            int d2,
            int hitMask,
            int relX,
            int relY,
            boolean[] blockedGrid,
            int ox,
            int oy) {
        int centerD2 = (kx - rx) * (kx - rx) + (ky - ry) * (ky - ry);
        if (centerD2 > ThreatLib.THROW_DANGER_DIST_SQ) {
            return 0;
        }
        int delta = -(400 / (d2 + 1));
        int exposed = countMaskHits(hitMask, relX, relY);
        if (exposed > 0) {
            int adx = Math.abs(kx - rx);
            int ady = Math.abs(ky - ry);
            boolean centerOnAxis = adx == 0 || ady == 0 || adx == ady;
            return delta - (700 + exposed * 120 + (centerOnAxis ? 250 : 0));
        }
        return delta + (hasCoverBetweenXY(rx, ry, kx, ky, blockedGrid, ox, oy) ? 250 : 0);
    }

    private static int scoreEdgesAndExits(
            int kx, int ky, boolean[] blockedGrid, int ox, int oy, int mapWidth, int mapHeight) {
        int score = 0;
        boolean nearXEdge = kx <= 2 || kx >= mapWidth - 3;
        boolean nearYEdge = ky <= 2 || ky >= mapHeight - 3;
        if (nearXEdge && nearYEdge) {
            score -= 300;
        } else if (nearXEdge || nearYEdge) {
            score -= 120;
        }
        if (kx <= 1 || kx >= mapWidth - 2) {
            score -= 120;
        }
        if (ky <= 1 || ky >= mapHeight - 2) {
            score -= 120;
        }
        return score + countOpenEscapeNeighborsXY(kx, ky, blockedGrid, ox, oy, mapWidth, mapHeight) * 25;
    }

    private static int scoreMineLeash(
            int kx,
            int ky,
            MapLocation homeMine,
            ThreatFilter f,
            boolean[] blockedGrid,
            int ox,
            int oy,
            int kingHp,
            int globalCheese) {
        if (homeMine == null) {
            return 0;
        }
        int mdx = kx - homeMine.x;
        int mdy = ky - homeMine.y;
        int mineD2 = mdx * mdx + mdy * mdy;
        if (mineD2 <= MINE_LEASH_DIST_SQ) {
            return 0;
        }
        int excess = mineD2 - MINE_LEASH_DIST_SQ;
        if (kingHp < EMERGENCY_LEASH_BREAK_HP
                || isMineCoveredByThreat(homeMine, f, blockedGrid, ox, oy)) {
            return -2 * excess;
        }
        if (globalCheese < STRICT_LEASH_CHEESE_THRESHOLD) {
            return -(1000 + 20 * excess);
        }
        return -(220 + 15 * excess);
    }

    /** True when a cat camps within 4 tiles of {@code mine} or a loaded carrier has a clear throw line to it. */
    private static boolean isMineCoveredByThreat(
            MapLocation mine, ThreatFilter f, boolean[] blockedGrid, int ox, int oy) {
        if (mine == null || f == null) {
            return false;
        }
        int mx = mine.x;
        int my = mine.y;
        for (int i = 0; i < f.catCount; i++) {
            if (catBodyDistSqXY(mx, my, f.cx[i], f.cy[i]) <= 16) {
                return true;
            }
        }
        for (int i = 0; i < f.enemyCount; i++) {
            if (f.eCarrier[i]
                    && computeThrowExposurePenaltyXY(
                                    f.ex[i], f.ey[i], mx, my, blockedGrid, ox, oy)
                            > 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Picks the best of the 8 move directions when {@code summary} triggers T4 retreat, or
     * {@code null} if all moves are blocked or staying put is clearly safer.
     */
    public static Direction pickRetreatDirection(
            RobotController rc,
            ThreatSummary summary,
            MapLocation homeMine,
            RobotInfo[] nearbyRobots,
            MapInfo[] mapInfos) {
        if (rc == null || !isRetreatTrigger(summary)) {
            return null;
        }
        MapLocation here = rc.getLocation();
        int hx = here.x;
        int hy = here.y;
        Team myTeam = rc.getTeam();
        int hp = rc.getHealth();
        int cheese = rc.getGlobalCheese();
        int width = rc.getMapWidth();
        int height = rc.getMapHeight();
        boolean[] blocked = buildBlockedGrid(here, mapInfos);
        ThreatFilter f = ThreatFilter.from(myTeam, nearbyRobots, hx, hy, blocked);

        int stayScore =
                scoreCandidateXY(
                        hx, hy, f, blocked, hx, hy, homeMine, hp, cheese, width, height);

        Direction bestDir = null;
        int bestScore = Integer.MIN_VALUE;

        for (Direction d : RobotPlayer.directions) {
            if (!KingTurnBudget.canFullRetreat()) {
                break;
            }
            if (!canStepRetreatDir(rc, hx, hy, width, height, d)) {
                continue;
            }
            int s = scoreCandidateXY(
                    hx + d.dx, hy + d.dy, f, blocked, hx, hy, homeMine, hp, cheese, width, height);
            if (s > bestScore) {
                bestScore = s;
                bestDir = d;
            }
        }

        if (bestDir == null || bestScore < stayScore - STAY_SAFETY_MARGIN) {
            return null;
        }
        return bestDir;
    }

    private static boolean canStepRetreatDir(
            RobotController rc, int hx, int hy, int width, int height, Direction d) {
        return rc.canMove(d) && insideKingBounds(hx + d.dx, hy + d.dy, width, height);
    }

    private static boolean insideKingBounds(int cx, int cy, int width, int height) {
        return cx >= 1 && cy >= 1 && cx <= width - 2 && cy <= height - 2;
    }

    /**
     * Executes one T4 evasion step if movement is ready.
     * Always uses {@link #stepCheapFlee} — the full throw-line scorer overflowed the RAT_KING
     * 20k bytecode budget in matches (often 10k–14k alone).
     */
    public static boolean stepRetreat(
            RobotController rc,
            RatKing ratKing,
            ThreatSummary summary,
            MapLocation homeMine,
            RobotInfo[] nearbyRobots,
            MapInfo[] mapInfos)
            throws GameActionException {
        return stepCheapFlee(rc, ratKing, nearbyRobots);
    }

    /**
     * Low-bytecode flee: step to maximize distance from the nearest enemy rat or cat.
     * Used when the full T4 scorer would risk a RAT_KING bytecode overflow.
     */
    public static boolean stepCheapFlee(
            RobotController rc, RatKing ratKing, RobotInfo[] nearbyRobots)
            throws GameActionException {
        if (rc == null || ratKing == null || !rc.isMovementReady() || KingTurnBudget.exhausted()) {
            return false;
        }
        MapLocation threat = nearestHostile(rc, nearbyRobots);
        if (threat == null) {
            return false;
        }
        Direction dir = pickAwayDir(rc, threat);
        if (dir == null) {
            return false;
        }
        ratKing.move(rc, dir);
        return true;
    }

    private static MapLocation nearestHostile(RobotController rc, RobotInfo[] nearby) {
        if (nearby == null) {
            return null;
        }
        MapLocation here = rc.getLocation();
        Team enemy = rc.getTeam().opponent();
        MapLocation best = null;
        int bestD2 = Integer.MAX_VALUE;
        for (int i = 0; i < nearby.length; i++) {
            RobotInfo r = nearby[i];
            if (r == null) {
                continue;
            }
            if (r.getType() != UnitType.CAT && r.getTeam() != enemy) {
                continue;
            }
            int d2 = here.distanceSquaredTo(r.getLocation());
            if (d2 < bestD2) {
                bestD2 = d2;
                best = r.getLocation();
            }
        }
        return best;
    }

    private static Direction pickAwayDir(RobotController rc, MapLocation threat) {
        MapLocation here = rc.getLocation();
        int width = rc.getMapWidth();
        int height = rc.getMapHeight();
        int hereD2 = here.distanceSquaredTo(threat);
        Direction best = null;
        int bestD2 = hereD2;
        for (Direction d : RobotPlayer.directions) {
            if (!canStepRetreatDir(rc, here.x, here.y, width, height, d)) {
                continue;
            }
            int d2 = here.add(d).distanceSquaredTo(threat);
            if (d2 > bestD2) {
                bestD2 = d2;
                best = d;
            }
        }
        return best;
    }
}
