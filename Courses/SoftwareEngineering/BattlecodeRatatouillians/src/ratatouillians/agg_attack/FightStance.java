package ratatouillians.agg_attack;

/**
 * FightStance - how hard a rat presses a fight, decided from the forces it can count.
 *
 *   RETREAT  the rat is carrying a load of cheese worth saving, or the enemies outnumber the
 *            allies beside it by two or more: it backs off while still biting what it can reach.
 *   BOLD     the allies beside it outnumber the enemies by two or more, or our side has more than
 *            twice the enemies' health, or the only enemy is a rat king: it closes in.
 *   NEUTRAL  an even fight: it holds its range and takes the bites that are safe.
 *
 * A rat next to its own king while that king is under attack is always BOLD: there is nowhere
 * better to retreat to, and every enemy it ties up is one that is not biting the king.
 */
public final class FightStance {

    public static final int NEUTRAL = 0;
    public static final int BOLD = 1;
    public static final int RETREAT = 2;

    /** Carrying this much cheese, a rat saves the cheese rather than pressing a fight. */
    public static final int CHEESE_WORTH_SAVING = 40;

    /** Being this many rats down (or up) settles the stance. */
    public static final int NUMBERS_EDGE = 2;

    /** Our total health must be more than this many times the enemies' to press on health alone. */
    public static final int HEALTH_EDGE = 2;

    private FightStance() {
    }

    /**
     * @param alliesBeside our other baby rats in sight (not counting this rat)
     * @param enemies enemy rats and kings known
     * @param ourHealth this rat's health plus the health of the allies in sight
     * @param enemyHealth total health of the known enemies
     * @param rawCheese cheese this rat is carrying
     * @param loneEnemyKing true when the only enemy known is a rat king
     * @param defendingKing true when this rat is next to its own king and that king is under attack
     */
    public static int decide(int alliesBeside, int enemies, int ourHealth, int enemyHealth,
            int rawCheese, boolean loneEnemyKing, boolean defendingKing) {
        if (defendingKing) {
            return BOLD;
        }
        int edge = alliesBeside - enemies;
        if (rawCheese >= CHEESE_WORTH_SAVING || edge <= -NUMBERS_EDGE) {
            return RETREAT;
        }
        if (edge >= NUMBERS_EDGE || loneEnemyKing
                || (enemyHealth > 0 && ourHealth > HEALTH_EDGE * enemyHealth)) {
            return BOLD;
        }
        return NEUTRAL;
    }

    public static String name(int stance) {
        return stance == BOLD ? "bold" : stance == RETREAT ? "retreat" : "neutral";
    }
}
