package ratatouillians.rat_throw;

import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import ratatouillians.RobotPlayer;

/**
 * When is it worth throwing one of OUR rats into a cat? Feeding kills the thrown rat and does no
 * damage to the cat; what it buys is 2 turns where the cat cannot move or act. That is worth a rat
 * only when those 2 turns are used:
 *
 *   1. King emergency: the cat is close to our king. Losing every king is an instant loss, and the
 *      match logs show kings dying to cats, so 2 turns for the king to walk away is always worth it.
 *   2. Bite window: at least MIN_BITERS of our rats are next to the cat and the bank can afford to
 *      replace the fed rat and pay for cat traps (cat damage is 50% of the cooperation score, and
 *      only bites and cat traps count). BabyRatTraps places the traps on its own next turn.
 *   3. Finisher: the rats next to the cat can kill it during the 2 sleeping turns, no bank needed.
 */
public final class FeedPolicy {

    /** Cat body within this distance squared of our king's center counts as a king emergency. */
    static final int KING_THREAT_SQ = 16;

    /** Our rats this close to the cat body (distance squared) can bite it. */
    static final int BITE_RANGE_SQ = 2;

    /** Fewest biters for the bite window. */
    static final int MIN_BITERS = 2;

    /** Bite damage estimate per biter per turn (10 + a little cheese bonus). */
    static final int BITE_ESTIMATE = 12;

    private FeedPolicy() {
    }

    /** True if any visible cat is worth feeding one of our rats to. */
    public static boolean allowed(RobotInfo[] robots, Team mine, MapLocation ownKing, boolean bankHealthy) {
        for (RobotInfo r : robots) {
            if (r.getType() == UnitType.CAT
                    && worthFeeding(r, ownKing, bitersNear(robots, mine, r.getLocation()), bankHealthy)) {
                return true;
            }
        }
        return false;
    }

    /** The decision for one cat, separate from sensing so it can be tested directly. */
    public static boolean worthFeeding(RobotInfo cat, MapLocation ownKing, int biters, boolean bankHealthy) {
        if (ownKing != null && RobotPlayer.bodyDistSq(ownKing, cat.getLocation()) <= KING_THREAT_SQ) {
            return true;
        }
        if (biters >= MIN_BITERS && bankHealthy) {
            return true;
        }
        return biters > 0 && cat.getHealth() <= biters * 2 * BITE_ESTIMATE;
    }

    /** Our baby rats close enough to bite the cat whose bottom-left tile is 'cat'. */
    static int bitersNear(RobotInfo[] robots, Team mine, MapLocation cat) {
        int n = 0;
        for (RobotInfo r : robots) {
            if (r.getTeam() == mine && r.getType() == UnitType.BABY_RAT
                    && RobotPlayer.bodyDistSq(r.getLocation(), cat) <= BITE_RANGE_SQ) {
                n++;
            }
        }
        return n;
    }
}
