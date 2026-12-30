package ratatouillians.agg_attack;

import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

import ratatouillians.rat_king_defense.KingDefenseLib;
import ratatouillians.team.BotLog;

/**
 * KingStand - what the rat king itself does to the enemy rats around it, on top of calling its
 * rats back (KingGuard) and buying defenders (ArmySpawn, KingSpawnLib).
 *
 *   Kill first. If the king can finish an enemy rat this turn, with a plain bite or with a few
 *   cheese behind it, that bite comes before the spawn: a dead attacker is worth more than a new
 *   defender, and the spawn is still there next turn.
 *
 *   Trap the approach. When the king's action is still free at the end of its turn (nothing to
 *   spawn, nobody in reach to bite), it traps the tile the nearest enemy rat is about to step on.
 *
 * Cheese: a boosted killing bite costs at most MAX_KILL_CHEESE and comes out of the defence
 * reserve (FightBudget.bankCoversDefence: the bank keeps UpkeepBudget.CREW_ROUNDS of food), since
 * it removes an attacker for less than a defender costs. A trap needs the bank to keep the
 * essential 500 rounds of food, like every other rat trap (FightTrap).
 */
public final class KingStand {

    private static final int BITE = GameConstants.RAT_BITE_DAMAGE;

    /** The most cheese the king puts behind a killing bite: +6 damage. */
    public static final int MAX_KILL_CHEESE = FightBite.cheeseForExtra(6);

    private KingStand() {
    }

    /**
     * Bites an enemy rat in reach if that bite kills it. Returns true if the king bit.
     *
     * @param nearby the robots the king senses
     */
    public static boolean killBite(RobotController rc, RobotInfo[] nearby)
            throws GameActionException {
        if (!rc.isActionReady()) {
            return false;
        }
        RobotInfo target = KingDefenseLib.selectBiteTarget(rc, nearby);
        if (target == null || target.getType() != UnitType.BABY_RAT) {
            return false;
        }
        MapLocation at = target.getLocation();
        int cheese = FightBite.cheeseForExtra(target.getHealth() - BITE);
        if (cheese == 0) {
            rc.attack(at);
        } else if (cheese <= MAX_KILL_CHEESE && FightBudget.bankCoversDefence(rc, cheese)
                && rc.canAttack(at, cheese)) {
            rc.attack(at, cheese);
            BotLog.spend(rc, "KING_KILL_BITE", cheese, at);
        } else {
            return false;
        }
        BotLog.log("KING_STAND_KILL round=" + rc.getRoundNum() + " target=" + at
                + " targetHp=" + target.getHealth() + " cheese=" + cheese);
        return true;
    }

    /**
     * Traps the tile in front of the nearest enemy rat that is not yet in biting reach.
     * Returns true if a trap was placed.
     */
    public static boolean trapApproach(RobotController rc, RobotInfo[] nearby)
            throws GameActionException {
        if (nearby == null || !rc.isActionReady()) {
            return false;
        }
        RobotInfo enemy = nearestEnemyRat(rc, nearby);
        if (enemy == null || !FightTrap.inFrontOf(rc, enemy)) {
            return false;
        }
        BotLog.log("KING_STAND_TRAP round=" + rc.getRoundNum() + " enemy=" + enemy.getLocation());
        return true;
    }

    private static RobotInfo nearestEnemyRat(RobotController rc, RobotInfo[] nearby) {
        Team enemyTeam = rc.getTeam().opponent();
        MapLocation king = rc.getLocation();
        RobotInfo best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int i = nearby.length; --i >= 0;) {
            RobotInfo r = nearby[i];
            if (r == null || r.getTeam() != enemyTeam || r.getType() != UnitType.BABY_RAT) {
                continue;
            }
            int dist = king.distanceSquaredTo(r.getLocation());
            if (dist < bestDist) {
                bestDist = dist;
                best = r;
            }
        }
        return best;
    }
}
