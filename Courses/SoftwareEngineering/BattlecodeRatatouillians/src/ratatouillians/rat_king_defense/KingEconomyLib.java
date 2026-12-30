package ratatouillians.rat_king_defense;

/**
 * KingEconomyLib (T18) - cheese reserve floors for king upkeep and defensive spending.
 *
 * <p>Peacetime spawn gating was removed for main eco integration; these constants remain
 * referenced by spawn, combat, and assault code that must not spend the survival cushion.
 */
public final class KingEconomyLib {

    /** Cheese protected from discretionary spending for king upkeep and defensive actions. */
    public static final int SURVIVAL_RESERVE = 800;

    /** Larger floor during a sustained siege, enough for roughly 800 rounds of king upkeep. */
    public static final int DANGER_SURVIVAL_RESERVE = 1600;

    private KingEconomyLib() {
    }
}