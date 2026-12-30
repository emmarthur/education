package ratatouillians.rat_king_defense;

import ratatouillians.*;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import ratatouillians.rat_king_defense.ThreatLib.ThreatLevel;
import ratatouillians.rat_king_defense.ThreatLib.ThreatSummary;

import ratatouillians.RobotPlayer;
import ratatouillians.king.RatKing;
import ratatouillians.team.BotLog;

/**
 * KingDefenseLib (T2 & T3) - active Rat King facing and counter-biting behaviors:
 *
 * <ul>
 *   <li>T2: Turn the king toward the highest-priority visible threat (carrier first, then closest
 *       enemy, then threatening cat) and log the turn; during SAFE spawn turns, align facing
 *       toward the home cheese mine instead of spinning blindly (kings already see 360 degrees).
 *   <li>T3: Bite enemy rats within king attack range (distance squared 8) whenever the king's
 *       action is free after spawning, prioritizing enemy rats carrying our allies, then any
 *       carrier, then the lowest-HP enemy rat. Only stand ground after reaching the home mine,
 *       spend small cheese boosts to guarantee lethal finishes (11-20 HP) when reserves allow,
 *       and bite before spawning when king HP &lt; 180 or a carrier can be killed immediately.
 * </ul>
 */
public final class KingDefenseLib {

    /** King HP threshold below which biting takes priority over spawning a collector. */
    public static final int EMERGENCY_BITE_HP_THRESHOLD = 180;

    /** Max extra damage from cheese on a lethal finish (10^2 = 100 cheese -> 20 total damage). */
    public static final int MAX_LETHAL_EXTRA_DAMAGE = 10;

    /** Cheese buffer above {@link RatKing#MIN_CHEESE_RESERVE} required for normal lethal finishes. */
    public static final int NORMAL_LETHAL_CHEESE_BUFFER = 350;

    /** Lower cheese buffer above reserve when finishing an active enemy rat-carrier. */
    public static final int CARRIER_LETHAL_CHEESE_BUFFER = 100;

    private KingDefenseLib() {}

    /** Reset tracked state (kept for test symmetry). */
    public static void reset() {}

    /**
     * Picks the direction the king should turn to face nearby danger:
     *
     * <ol>
     *   <li>Enemy carrying our ally (closest on ties).
     *   <li>Any enemy carrying a rat (closest on ties).
     *   <li>Closest enemy robot.
     *   <li>Closest threatening cat (if no enemy robot is visible).
     * </ol>
     */
    public static Direction selectThreatLookDirection(
            MapLocation kingLoc, Team myTeam, RobotInfo[] nearbyRobots) {
        if (kingLoc == null || myTeam == null || nearbyRobots == null) {
            return null;
        }
        Team enemyTeam = myTeam.opponent();
        RobotInfo bestTarget = null;
        int bestTier = -1; // 3 = ally carrier, 2 = other carrier, 1 = enemy, 0 = threatening cat
        int bestDistSq = Integer.MAX_VALUE;

        for (RobotInfo r : nearbyRobots) {
            int tier = lookTier(kingLoc, myTeam, enemyTeam, r);
            if (tier < 0) {
                continue;
            }
            int distSq = kingLoc.distanceSquaredTo(r.getLocation());
            if (isBetterLook(tier, distSq, bestTier, bestDistSq)) {
                bestTier = tier;
                bestDistSq = distSq;
                bestTarget = r;
            }
        }
        return directionToTarget(kingLoc, bestTarget);
    }

    private static boolean isBetterLook(int tier, int distSq, int bestTier, int bestDistSq) {
        return tier > bestTier || (tier == bestTier && distSq < bestDistSq);
    }

    private static Direction directionToTarget(MapLocation kingLoc, RobotInfo bestTarget) {
        if (bestTarget == null) {
            return null;
        }
        Direction dir = kingLoc.directionTo(bestTarget.getLocation());
        return dir == Direction.CENTER ? null : dir;
    }

    private static int lookTier(
            MapLocation kingLoc, Team myTeam, Team enemyTeam, RobotInfo r) {
        if (r == null) {
            return -1;
        }
        if (r.getTeam() == enemyTeam) {
            RobotInfo carried = r.getCarryingRobot();
            if (carried == null) {
                return 1;
            }
            return carried.getTeam() == myTeam ? 3 : 2;
        }
        if (r.getType() == UnitType.CAT && ThreatLib.isCatThreateningKing(kingLoc, r)) {
            return 0;
        }
        return -1;
    }

    /**
     * T2: Turns the king toward an active threat (and logs it) when non-SAFE. During SAFE turns,
     * avoids wasting cooldown spinning backward (kings already have 360-degree vision) and only
     * aligns facing toward {@code safeTarget} on spawn turns.
     */
    /** Cadence for peacetime facing alignment toward the home mine (keeps non-align turns open for glances). */
    public static final int SAFE_ALIGN_INTERVAL_ROUNDS =
            Math.max(10, RobotPlayer.SPAWN_INTERVAL_ROUNDS);

    public static boolean lookAtThreatOrMine(
            RobotController rc,
            RatKing ratKing,
            ThreatLevel threat,
            RobotInfo[] nearbyRobots,
            MapLocation safeTarget)
            throws GameActionException {
        if (!RatKing.canTurnAfterCooldown(ratKing.getTurningCooldown())) {
            return false;
        }
        if (threat != ThreatLevel.SAFE) {
            return turnTowardThreat(rc, ratKing, threat, nearbyRobots);
        }
        if (safeTarget == null || (rc.getRoundNum() - 1) % SAFE_ALIGN_INTERVAL_ROUNDS != 0) {
            return glanceSafe(rc, ratKing);
        }
        return turnTowardTarget(rc, ratKing, safeTarget);
    }

    private static boolean turnTowardThreat(
            RobotController rc, RatKing ratKing, ThreatLevel threat, RobotInfo[] nearbyRobots)
            throws GameActionException {
        Direction targetDir =
                selectThreatLookDirection(rc.getLocation(), rc.getTeam(), nearbyRobots);
        if (targetDir == null || rc.getDirection() == targetDir || !rc.canTurn(targetDir)) {
            return false;
        }
        ratKing.turn(rc, targetDir);
        BotLog.log(
                "Round " + rc.getRoundNum()
                        + " | King turned toward threat: " + targetDir
                        + " (" + threat + ")");
        return true;
    }

    private static boolean glanceSafe(RobotController rc, RatKing ratKing)
            throws GameActionException {
        if (rc.getRoundNum() < 30 || rc.getRoundNum() % 10 != 0) {
            return false;
        }
        Direction cur = rc.getDirection();
        if (cur == null || cur == Direction.CENTER) {
            return false;
        }
        Direction glance = cur.rotateRight().rotateRight();
        if (!rc.canTurn(glance)) {
            return false;
        }
        ratKing.turn(rc, glance);
        return true;
    }

    private static boolean turnTowardTarget(
            RobotController rc, RatKing ratKing, MapLocation target)
            throws GameActionException {
        Direction toSafe = rc.getLocation().directionTo(target);
        if (toSafe == null || toSafe == Direction.CENTER || rc.getDirection() == toSafe) {
            return false;
        }
        if (!rc.canTurn(toSafe)) {
            return false;
        }
        ratKing.turn(rc, toSafe);
        return true;
    }

    /**
     * T3: Stand ground and trade bites only when the king is already stationed at its home mine
     * against 1-2 non-carrying rats with no threatening cat or thrower nearby. Never freeze
     * mid-transit before reaching the mine.
     */
    public static boolean shouldStandGround(ThreatSummary summary, boolean arrivedAtMine) {
        return summary != null
                && arrivedAtMine
                && summary.level == ThreatLevel.ONE_OR_TWO_RATS
                && !summary.hasCatDanger
                && !summary.hasThrowDanger;
    }

    /**
     * T3: Computes the exact cheese spend ({@code extra^2}) needed to kill a 11-16 HP target in
     * one bite ({@code 10 + ceil(sqrt(c)) >= hp}), or 0 for a free 10-HP bite. Protects the team
     * cheese reserve, using a tighter threshold when finishing an enemy rat-carrier.
     */
    public static int lethalCheeseSpend(RobotInfo target, int globalCheese) {
        if (target == null) {
            return 0;
        }
        int hp = target.getHealth();
        int extraNeeded = hp - GameConstants.RAT_BITE_DAMAGE;
        if (extraNeeded <= 0 || extraNeeded > MAX_LETHAL_EXTRA_DAMAGE) {
            return 0;
        }

        int cost = extraNeeded * extraNeeded;
        int buffer =
                target.getCarryingRobot() != null
                        ? CARRIER_LETHAL_CHEESE_BUFFER
                        : NORMAL_LETHAL_CHEESE_BUFFER;
        int minRequired = RatKing.MIN_CHEESE_RESERVE + buffer + cost;
        return globalCheese >= minRequired ? cost : 0;
    }

    /**
     * T3: Selects the highest-priority enemy within king bite range ({@code distSq <= 8}) that
     * {@code rc.canAttack} permits:
     *
     * <ol>
     *   <li>Enemy carrying an allied rat (lowest HP, then closest).
     *   <li>Enemy carrying any rat (lowest HP, then closest).
     *   <li>Lowest-HP enemy rat (closest on HP ties).
     * </ol>
     */
    public static RobotInfo selectBiteTarget(RobotController rc, RobotInfo[] nearbyRobots) {
        if (rc == null || nearbyRobots == null) {
            return null;
        }
        MapLocation kingLoc = rc.getLocation();
        Team myTeam = rc.getTeam();
        Team enemyTeam = myTeam.opponent();

        RobotInfo best = null;
        int bestTier = -1; // 3 = carrying ally, 2 = carrying any, 1 = non-carrying enemy
        int bestHp = Integer.MAX_VALUE;
        int bestDistSq = Integer.MAX_VALUE;

        for (RobotInfo r : nearbyRobots) {
            if (!isAttackableEnemy(rc, kingLoc, enemyTeam, r)) {
                continue;
            }
            int tier = biteTier(myTeam, r);
            int hp = r.getHealth();
            int distSq = kingLoc.distanceSquaredTo(r.getLocation());
            if (isBetterBite(tier, hp, distSq, bestTier, bestHp, bestDistSq)) {
                bestTier = tier;
                bestHp = hp;
                bestDistSq = distSq;
                best = r;
            }
        }
        return best;
    }

    private static boolean isAttackableEnemy(
            RobotController rc, MapLocation kingLoc, Team enemyTeam, RobotInfo r) {
        if (r == null || r.getTeam() != enemyTeam) {
            return false;
        }
        MapLocation loc = r.getLocation();
        return kingLoc.distanceSquaredTo(loc) <= GameConstants.RAT_KING_ATTACK_DISTANCE_SQUARED
                && rc.canAttack(loc);
    }

    private static int biteTier(Team myTeam, RobotInfo r) {
        RobotInfo carried = r.getCarryingRobot();
        if (carried == null) {
            return 1;
        }
        return carried.getTeam() == myTeam ? 3 : 2;
    }

    private static boolean isBetterBite(
            int tier, int hp, int distSq, int bestTier, int bestHp, int bestDistSq) {
        if (tier != bestTier) {
            return tier > bestTier;
        }
        return hp < bestHp || (hp == bestHp && distSq < bestDistSq);
    }

    /**
     * T3 rare override: bite BEFORE spawning (delaying 1 collector spawn) if king HP is below
     * {@value #EMERGENCY_BITE_HP_THRESHOLD} or an enemy rat-carrier in range can be killed
     * immediately (with a free 10-HP bite or an affordable cheese-boosted finish).
     */
    public static boolean shouldBiteBeforeSpawn(
            int kingHp, RobotInfo target, int globalCheese) {
        if (target == null) {
            return false;
        }
        if (kingHp < EMERGENCY_BITE_HP_THRESHOLD) {
            return true;
        }
        if (target.getCarryingRobot() == null) {
            return false;
        }
        return target.getHealth() <= GameConstants.RAT_BITE_DAMAGE
                || lethalCheeseSpend(target, globalCheese) > 0;
    }

    /**
     * T3 end-of-turn bite: bites the best enemy in range if the king's action is still ready,
     * spending a small cheese boost when needed and affordable for a guaranteed lethal finish.
     */
    public static boolean biteBestEnemy(
            RobotController rc, RatKing ratKing, RobotInfo[] nearbyRobots)
            throws GameActionException {
        if (rc == null || ratKing == null || !rc.isActionReady()) {
            return false;
        }
        RobotInfo target = selectBiteTarget(rc, nearbyRobots);
        if (target == null) {
            return false;
        }
        int cheese = lethalCheeseSpend(target, rc.getGlobalCheese());
        return ratKing.tryBiteEnemy(rc, target, cheese);
    }
}
