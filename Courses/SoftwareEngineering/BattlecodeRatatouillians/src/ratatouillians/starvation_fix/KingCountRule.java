package ratatouillians.starvation_fix;

/**
 * KingCountRule - how many rat kings the known cheese mines can feed.
 *
 * A king eats 2 cheese a round and one mine gives about 1.6, so a mine does not even feed one king.
 * Before this rule the team always wanted a second king, and in the benchmark the bank ran out
 * after 5 of the 6 second kings that were formed. Now every king must have MINES_PER_KING known
 * mines behind it: a second king needs 4 known mines, a third needs 6, and so on.
 *
 * It also keeps the explorers looking for mines: they only search for a place to form a king once
 * this rule allows another king.
 *
 * Pure logic (no RobotController).
 */
public final class KingCountRule {

    private KingCountRule() {
    }

    /** Known mines needed for each king. */
    public static final int MINES_PER_KING = 2;

    /** The king the team starts with is always wanted. */
    public static final int MIN_KINGS = 1;

    /** How many kings the team should have with this many known mines. */
    public static int kingsFor(int knownMines) {
        return Math.max(MIN_KINGS, knownMines / MINES_PER_KING);
    }

    /** Known mines needed before the team may have this many kings. */
    public static int minesNeededFor(int kings) {
        return kings <= MIN_KINGS ? 0 : kings * MINES_PER_KING;
    }
}
