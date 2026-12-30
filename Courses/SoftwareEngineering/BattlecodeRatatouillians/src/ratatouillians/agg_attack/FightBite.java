package ratatouillians.agg_attack;

import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;

import ratatouillians.team.BotLog;

/**
 * FightBite - which enemy a baby rat bites and how much cheese it puts behind the bite.
 *
 * Target, among the enemies the rat can bite right now: the one its king asked for (the focus
 * target), then an enemy carrying a rat, then the weakest enemy rat. An enemy king is bitten
 * when no rat is in reach, or first when the bite could finish it.
 *
 * Cheese: a bite does 10 damage, and X cheese adds ceil(sqrt(X)). Health decides who can pick up
 * whom, so cheese is spent where it changes that:
 *   - to make the bite a kill, out of the cheese the rat carries (or, for a cheap kill, the bank);
 *   - when the enemy is 10-15 health ahead, to pull ahead of it or at least level;
 *   - when the two are about level, a small boost to get in front;
 *   - nothing when a plain bite already puts the rat ahead, when it is far ahead, or when it is
 *     too far behind to catch up.
 * Carried cheese is used first. The bank is only touched when it can spare the cheese without
 * cutting into the kings' food (FightBudget); otherwise the amount is cut down to what the rat
 * carries, and no bite ever costs more than MAX_KILL_BOOST.
 */
public final class FightBite {

    private static final int BITE = GameConstants.RAT_BITE_DAMAGE;

    /** The most cheese a bite gets when it is not a kill: +5 damage. */
    public static final int MAX_BOOST = 17;

    /** The most cheese a killing bite gets: +8 damage. */
    public static final int MAX_KILL_BOOST = 50;

    /** A kill this cheap may be paid for by the bank. */
    static final int CHEAP_KILL = 10;

    /** Enemy health leads of this size are worth closing with cheese. */
    static final int CATCH_UP_MIN = 10;
    static final int CATCH_UP_MAX = 15;

    /** A rat this far ahead in health does not need a boost. */
    static final int COMFORTABLE_LEAD = 10;

    /** Carried cheese above this is spent freely on a level fight. */
    static final int SPARE_CARRIED = 50;

    /** An enemy king this weak is bitten before anything else. */
    static final int KING_FINISH_HP = BITE + 5;

    private static final int FOCUS_SCORE = 4000;
    private static final int CARRIER_SCORE = 2000;
    private static final int KILL_SCORE = 1000;
    private static final int KING_FINISH_SCORE = 9000;
    private static final int KING_SCORE = -1000;

    private static int chosenSlot = -1;
    private static MapLocation chosenTile = null;

    private FightBite() {
    }

    /** The least cheese that adds 'extra' damage to a bite. */
    public static int cheeseForExtra(int extra) {
        return extra <= 0 ? 0 : (extra - 1) * (extra - 1) + 1;
    }

    /** Damage of a bite backed by 'cheese'. */
    public static int damage(int cheese) {
        return BITE + (cheese <= 0 ? 0 : (int) Math.ceil(Math.sqrt(cheese)));
    }

    /**
     * Cheese to put behind a bite on an enemy baby rat.
     *
     * @param carried cheese this rat is carrying
     * @param spare true when the bank can pay a boost and keep the kings' essential food
     * @param rich true when the bank already holds all the food the kings still need
     */
    public static int cheeseFor(int myHp, int enemyHp, int carried, boolean spare, boolean rich) {
        int cheese = wanted(myHp, enemyHp, carried, spare, rich);
        return spare ? cheese : Math.min(cheese, carried);
    }

    private static int wanted(int myHp, int enemyHp, int carried, boolean spare, boolean rich) {
        int kill = cheeseForExtra(enemyHp - BITE);
        if (kill == 0) {
            return 0;
        }
        if (killIsAffordable(kill, carried, spare)) {
            return kill;
        }
        int behind = enemyHp - myHp;
        if (behind > CATCH_UP_MAX || behind < -COMFORTABLE_LEAD) {
            return 0;
        }
        if (behind >= CATCH_UP_MIN) {
            return catchUp(behind, carried, spare, rich);
        }
        if (behind > 0) {
            return 0;
        }
        return levelBoost(carried, spare, rich);
    }

    /** A kill is paid from what the rat carries (up to MAX_KILL_BOOST), or by the bank if cheap. */
    private static boolean killIsAffordable(int kill, int carried, boolean spare) {
        return (kill <= carried && kill <= MAX_KILL_BOOST) || (kill <= CHEAP_KILL && spare);
    }

    /** The enemy is 10-15 health ahead: cheese to pull ahead of it, or at least level. */
    private static int catchUp(int behind, int carried, boolean spare, boolean rich) {
        int lead = cheeseForExtra(behind + 1 - BITE);
        if (lead <= carried || rich) {
            return lead;
        }
        int level = cheeseForExtra(behind - BITE);
        return level <= carried || spare ? level : 0;
    }

    /** The two are about level: a small boost to get in front. */
    private static int levelBoost(int carried, boolean spare, boolean rich) {
        if (carried > SPARE_CARRIED) {
            return Math.min(carried - SPARE_CARRIED, MAX_BOOST);
        }
        if (carried > 0 || rich) {
            return 2;
        }
        return spare ? 1 : 0;
    }

    /** Cheese to put behind a bite on an enemy king: what the rat carries, in small helpings. */
    public static int cheeseForKing(int carried, boolean spare) {
        return Math.max(Math.min(carried, MAX_BOOST), spare ? 2 : 0);
    }

    /**
     * Bites the best enemy in reach. Returns true if the rat bit.
     *
     * @param focus the enemy our king asked to have bitten, or null
     */
    public static boolean bite(RobotController rc, MapLocation focus, int stance)
            throws GameActionException {
        if (!rc.isActionReady() || !choose(rc, focus)) {
            return false;
        }
        int slot = chosenSlot;
        MapLocation at = chosenTile;
        int hp = EnemyTracker.enemyHp[slot];
        boolean king = EnemyTracker.enemyIsKing[slot];
        int carried = rc.getRawCheese();
        boolean spare = FightBudget.bankHasSpare(rc, MAX_BOOST);
        int cheese = king
                ? cheeseForKing(carried, spare)
                : cheeseFor(rc.getHealth(), hp, carried, spare, spare && FightBudget.bankIsRich(rc, MAX_BOOST));
        if (cheese > 0 && rc.canAttack(at, cheese)) {
            rc.attack(at, cheese);
            BotLog.spend(rc, "FIGHT_BITE", Math.max(0, cheese - carried), at);
        } else {
            cheese = 0;
            rc.attack(at);
        }
        BotLog.log("AGG_BITE round=" + rc.getRoundNum() + " rat=" + rc.getID() + " target=" + at
                + " targetHp=" + hp + " king=" + king + " cheese=" + cheese
                + " stance=" + FightStance.name(stance));
        EnemyTracker.hit(slot, damage(cheese));
        return true;
    }

    /** Picks the enemy to bite; leaves it in chosenSlot / chosenTile. */
    private static boolean choose(RobotController rc, MapLocation focus) {
        chosenSlot = -1;
        chosenTile = null;
        MapLocation me = rc.getLocation();
        int bestScore = Integer.MIN_VALUE;
        for (int e = EnemyTracker.enemyCount; --e >= 0;) {
            RobotInfo info = EnemyTracker.enemyInfo[e];
            MapLocation at = info == null ? null : biteTile(rc, me, e);
            if (at == null) {
                continue;
            }
            int score = EnemyTracker.enemyIsKing[e]
                    ? kingScore(e)
                    : ratScore(info, EnemyTracker.enemyLoc[e], focus);
            if (score > bestScore) {
                bestScore = score;
                chosenSlot = e;
                chosenTile = at;
            }
        }
        return chosenSlot >= 0;
    }

    /** The tile to bite enemy e on, or null if this rat cannot bite it from where it stands. */
    private static MapLocation biteTile(RobotController rc, MapLocation me, int e) {
        MapLocation loc = EnemyTracker.enemyLoc[e];
        int dist = me.distanceSquaredTo(loc);
        if (EnemyTracker.enemyIsKing[e]) {
            return dist > FightTiles.KING_REACH_SQ ? null : kingTile(rc, me, loc);
        }
        return dist <= FightTiles.NEXT_SQ && rc.canAttack(loc) ? loc : null;
    }

    private static int kingScore(int e) {
        return EnemyTracker.enemyHp[e] <= KING_FINISH_HP ? KING_FINISH_SCORE : KING_SCORE;
    }

    private static int ratScore(RobotInfo info, MapLocation loc, MapLocation focus) {
        int hp = info.getHealth();
        int score = -hp;
        if (focus != null && focus.equals(loc)) {
            score += FOCUS_SCORE;
        }
        if (info.getCarryingRobot() != null) {
            score += CARRIER_SCORE;
        }
        if (hp <= BITE) {
            score += KILL_SCORE;
        }
        return score;
    }

    /** A tile of the enemy king's 3x3 body this rat can bite: the one facing it first. */
    private static MapLocation kingTile(RobotController rc, MapLocation me, MapLocation centre) {
        MapLocation facing = centre.add(centre.directionTo(me));
        if (rc.canAttack(facing)) {
            return facing;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                MapLocation part = centre.translate(dx, dy);
                if (me.distanceSquaredTo(part) <= FightTiles.NEXT_SQ && rc.canAttack(part)) {
                    return part;
                }
            }
        }
        return null;
    }
}
