package ratatouillians.king;

import battlecode.common.GameActionException;
import battlecode.common.RobotController;

import ratatouillians.RobotPlayer;
import ratatouillians.starvation_fix.SpawnCap;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.BotLog;
import ratatouillians.team.SharedArrayLib;

/**
 * KingStatus - one status line per rat king every BotLog.STATUS_PERIOD rounds: the cheese bank and
 * how it changed since the last line, how much of the bank the kings will not need to eat
 * (upkeepSpare, negative while the team is short), spawns, what held the last normal spawn back
 * (spawnHold: none, cap or upkeep), known mines, and what the king is doing.
 *
 * 'bankChange' is the net of everything: deliveries in, minus upkeep and every robot's spending.
 * The SPEND and CHEESE_DELIVERED lines in the same log break it down.
 */
public final class KingStatus {

    private static int lastBank = -1;
    private static int lastSpawned = 0;

    private KingStatus() {
    }

    public static void reset() {
        lastBank = -1;
        lastSpawned = 0;
    }

    public static void logIfDue(RobotController rc) throws GameActionException {
        if (!BotLog.statusDue(rc.getRoundNum(), rc.getID())) {
            return;
        }
        int bank = rc.getGlobalCheese();
        int change = lastBank < 0 ? 0 : bank - lastBank;
        int newSpawns = RobotPlayer.spawnedCount - lastSpawned;
        lastBank = bank;
        lastSpawned = RobotPlayer.spawnedCount;
        BotLog.log("KING_STATUS round=" + rc.getRoundNum() + " king=" + rc.getID()
                + " role=" + (RobotPlayer.isSecondaryKing ? "secondary" : "primary")
                + " at=" + rc.getLocation() + " hp=" + rc.getHealth()
                + " bank=" + bank + " bankChange=" + change
                + " upkeepSpare=" + UpkeepBudget.spare(rc)
                + " spawned=" + RobotPlayer.spawnedCount + " newSpawns=" + newSpawns
                + " nextRatCost=" + rc.getCurrentRatCost()
                + " spawnHold=" + SpawnCap.lastHold()
                + " knownMines=" + SharedArrayLib.getMineCount(rc)
                + " liveKings=" + SharedArrayLib.liveKingCount(rc)
                + " doing=" + activity());
    }

    static String activity() {
        if (RobotPlayer.isSecondaryKing) {
            return "anchor " + RobotPlayer.kingHome;
        }
        if (RobotPlayer.cheeseTarget == null) {
            return RobotPlayer.headingToCenter ? "patrol to center" : "patrol to home";
        }
        return (RobotPlayer.arrivedAtMine ? "at mine " : "to mine ") + RobotPlayer.cheeseTarget;
    }
}
