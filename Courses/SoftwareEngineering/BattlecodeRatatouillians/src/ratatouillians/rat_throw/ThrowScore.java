package ratatouillians.rat_throw;

import battlecode.common.GameConstants;

/**
 * How good a throw is, from what the thrown rat would hit first. Pure math, no engine calls.
 *
 * Spec rules used (docs/specs.pdf, "Carrying and throwing"):
 *   - A thrown rat flies 2 tiles a turn for 4 turns (8 tiles).
 *   - Hitting a rat, king, wall or dirt deals 4 damage per tile still left to fly to BOTH the
 *     thrown rat and the thing hit; the thrown rat also takes 10 and is stunned.
 *   - Hitting a cat "feeds" it: the thrown rat dies and the cat sleeps 2 turns, but the cat takes
 *     NO damage. Feeding an enemy rat is a free kill; feeding an ally only pays off when the
 *     sleeping cat can be bitten or trapped (see FeedPolicy).
 *   - Landing on open ground only stuns the thrown rat.
 *
 * The score is damage to the enemy minus damage to us. Kings count double: losing every king is an
 * instant loss and enemy-king damage is part of the backstab score.
 */
public final class ThrowScore {

    public static final int NOTHING = 0;
    public static final int WALL = 1;
    public static final int ENEMY_RAT = 2;
    public static final int ENEMY_KING = 3;
    public static final int CAT = 4;
    public static final int ALLY = 5;

    /** Tiles a thrown rat flies before landing. */
    public static final int RANGE = GameConstants.THROW_DURATION * 2;

    /** Never throw: the line hits one of our own rats or our king. */
    public static final int FORBIDDEN = -1000;

    /** Value of killing a carried enemy by feeding it to a cat. */
    static final int FEED_ENEMY = 100;

    /** Value of putting a cat to sleep with one of our own rats when FeedPolicy allows it. */
    static final int FEED_ALLY = 60;

    /** An enemy thrown onto open ground lands stunned, far from the fight. */
    static final int ENEMY_LANDS = 5;

    private ThrowScore() {
    }

    /** Damage a collision deals when the first obstacle is 'step' tiles in front of the thrower. */
    public static int collisionDamage(int step) {
        int remaining = Math.max(0, RANGE + 1 - step);
        return GameConstants.THROW_DAMAGE_PER_TILE * remaining;
    }

    /**
     * Score of a throw whose first obstacle is 'kind' at 'step' (1 = the tile in front, which must
     * be empty to throw at all).
     */
    public static int score(int kind, int step, boolean carriedEnemy, boolean feedAllowed) {
        if (kind == ALLY) {
            return FORBIDDEN;
        }
        if (kind == CAT) {
            return feedScore(carriedEnemy, feedAllowed);
        }
        if (kind == NOTHING) {
            return carriedEnemy ? ENEMY_LANDS : -ENEMY_LANDS;
        }
        return hitScore(kind, collisionDamage(step), carriedEnemy);
    }

    private static int feedScore(boolean carriedEnemy, boolean feedAllowed) {
        if (carriedEnemy) {
            return FEED_ENEMY;
        }
        return feedAllowed ? FEED_ALLY : FORBIDDEN;
    }

    private static int hitScore(int kind, int damage, boolean carriedEnemy) {
        int thrownHarm = GameConstants.THROW_DAMAGE + damage;
        int value = carriedEnemy ? thrownHarm : -thrownHarm;
        if (kind == ENEMY_RAT) {
            value += damage;
        } else if (kind == ENEMY_KING) {
            value += 2 * damage;
        }
        return value;
    }
}
