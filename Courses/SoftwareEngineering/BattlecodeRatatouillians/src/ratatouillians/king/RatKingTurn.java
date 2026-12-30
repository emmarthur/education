package ratatouillians.king;

import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;

import ratatouillians.RobotPlayer;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.cats.CatFighter;
import ratatouillians.starvation_fix.SpawnCap;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.team.SqueakLib;
import ratatouillians.team.BotLog;

/** One rat-king turn: mines, upgrade relay, spawning, movement hooks. */
public final class RatKingTurn {

    private RatKingTurn() {
    }

    public static void run(RobotController rc, RatKing ratKing) throws GameActionException {
        initRoleOnce(rc);
        RobotPlayer.keepHeartbeat(rc);
        ensureKingHome(rc);
        MapLocation nextMine = ingestMineReports(rc);
        relayUpgradeSite(rc);
        maybeStartMineTransit(nextMine);
        setKingIndicator(rc);
        ratKing.beginTurn();
        trySpawnRats(rc, ratKing);
        RobotPlayer.trapSeenCat(rc);
        moveKingIfEnabled(rc, ratKing);
        RobotPlayer.updatePrimaryClaim(rc);
        RobotPlayer.publishKingRecord(rc);
        publishPrimaryKingState(rc);
    }

    private static void initRoleOnce(RobotController rc) throws GameActionException {
        if (RobotPlayer.initializedKingRole) {
            return;
        }
        RobotPlayer.initializedKingRole = true;
        RobotPlayer.isSecondaryKing = SharedArrayLib.liveKingCount(rc) >= 1;
        RobotPlayer.claimKingSlot(rc);
        if (RobotPlayer.isSecondaryKing) {
            SharedArrayLib.clearUpgradeSite(rc);
        }
    }

    private static void ensureKingHome(RobotController rc) throws GameActionException {
        if (RobotPlayer.kingHome == null) {
            RobotPlayer.kingHome = rc.getLocation();
            if (RobotPlayer.isSecondaryKing) {
                RobotPlayer.chooseMineAnchor(rc);
            }
            return;
        }
        if (RobotPlayer.isSecondaryKing && RobotPlayer.claimedMine == 0
                && rc.getRoundNum() % RobotPlayer.ANCHOR_RETRY_ROUNDS == 0) {
            RobotPlayer.chooseMineAnchor(rc);
        }
    }

    private static MapLocation ingestMineReports(RobotController rc) throws GameActionException {
        MapLocation nextTarget = null;
        for (MapLocation reported : SqueakLib.receiveAllLocations(rc)) {
            if (SharedArrayLib.addMine(rc, reported)) {
                BotLog.log("King logged cheese mine: " + reported
                        + " | known mines: " + SharedArrayLib.getMineCount(rc)
                        + " on round " + rc.getRoundNum());
            }
            if (RobotPlayer.cheeseTarget == null && nextTarget == null
                    && !reported.equals(RobotPlayer.abandonedTarget)) {
                nextTarget = reported;
            }
        }
        return nextTarget;
    }

    private static void relayUpgradeSite(RobotController rc) throws GameActionException {
        MapLocation siteReport = SqueakLib.receiveUpgradeSite(rc);
        RobotPlayer.spawnedCount = Math.max(
                RobotPlayer.spawnedCount, rc.readSharedArray(RatKing.SHARED_SPAWN_COUNT));
        if (siteReport == null
                || RobotPlayer.spawnedCount < RobotPlayer.MIN_RATS_FOR_UPGRADE
                || !KingPolicy.mayFormKing(rc)
                || SharedArrayLib.readUpgradeSite(rc, ratatouillians.upgrade.BabyRatUpgrade.SITE_TTL) != null) {
            return;
        }
        SharedArrayLib.writeUpgradeSite(
                rc, siteReport, SharedArrayLib.FORMATION_REQUESTED, RobotPlayer.mySlot);
    }

    private static void maybeStartMineTransit(MapLocation nextTarget) {
        if (RobotPlayer.isSecondaryKing || RobotPlayer.cheeseTarget != null || nextTarget == null) {
            return;
        }
        RobotPlayer.cheeseTarget = nextTarget;
        RobotPlayer.arrivedAtMine = false;
        RobotPlayer.roamTarget = null;
        BabyRat.Nav.reset();
        BotLog.log("King heading to a cheese mine: " + nextTarget);
    }

    private static void setKingIndicator(RobotController rc) throws GameActionException {
        String phase;
        if (RobotPlayer.isSecondaryKing) {
            phase = "2nd king anchor " + RobotPlayer.kingHome;
        } else if (RobotPlayer.cheeseTarget != null) {
            phase = (RobotPlayer.arrivedAtMine ? "roaming near mine " : "to mine ")
                    + RobotPlayer.cheeseTarget;
        } else {
            phase = RobotPlayer.headingToCenter ? "to center" : "to home";
        }
        rc.setIndicatorString(phase
                + " | total spawned: " + RobotPlayer.spawnedCount
                + " | global cheese: " + rc.getGlobalCheese()
                + " | next rat costs: " + rc.getCurrentRatCost()
                + " | cat traps: " + rc.getNumberCatTraps());
    }

    private static void trySpawnRats(RobotController rc, RatKing ratKing) throws GameActionException {
        if ((rc.getRoundNum() - 1) % RobotPlayer.SPAWN_INTERVAL_ROUNDS != 0) {
            return;
        }
        boolean explorerSpawn = RobotPlayer.spawnedCount < BabyRat.NUM_EXPLORERS
                || (RobotPlayer.lastExplorerSpawnRound >= 0
                && rc.getRoundNum() - RobotPlayer.lastExplorerSpawnRound
                >= RobotPlayer.EXPLORER_RESPAWN_INTERVAL_ROUNDS);
        int spawnCost = rc.getCurrentRatCost();
        boolean aboveLateReserve = SpawnCap.maySpawn(rc, RobotPlayer.spawnedCount,
                BabyRat.NUM_EXPLORERS + CatFighter.NUM_FIGHTERS, spawnCost);
        if (!aboveLateReserve || !ratKing.canAffordAction(rc, spawnCost)) {
            return;
        }
        if (RobotPlayer.isSecondaryKing
                && RobotPlayer.workersNearby(rc) >= RobotPlayer.SECONDARY_WORKER_CAP) {
            return;
        }
        if (!ratKing.spawnBabyRat(rc)) {
            return;
        }
        RobotPlayer.spawnedCount++;
        if (explorerSpawn) {
            RobotPlayer.lastExplorerSpawnRound = rc.getRoundNum();
            rc.writeSharedArray(
                    RatKing.SHARED_EXPLORER_SPAWN_COUNT,
                    Math.min(RobotPlayer.spawnedCount, 1023));
        }
        rc.writeSharedArray(RatKing.SHARED_SPAWN_COUNT,
                Math.min(RobotPlayer.spawnedCount, battlecode.common.GameConstants.COMM_ARRAY_MAX_VALUE));
    }

    private static void moveKingIfEnabled(RobotController rc, RatKing ratKing) throws GameActionException {
        if (!RobotPlayer.KING_MOVES) {
            return;
        }
        if (RobotPlayer.isSecondaryKing) {
            SecondaryKingMotionLib.run(rc, ratKing);
        } else {
            KingMotionLib.moveKing(rc, ratKing);
        }
    }

    private static void publishPrimaryKingState(RobotController rc) throws GameActionException {
        if (RobotPlayer.mySlot == SharedArrayLib.NO_SLOT
                || SharedArrayLib.lowestLiveSlot(rc) != RobotPlayer.mySlot) {
            return;
        }
        SharedArrayLib.writeKingLocation(rc, rc.getLocation());
        SharedArrayLib.tombstoneDeadSlots(rc);
        if (RobotPlayer.isSecondaryKing) {
            return;
        }
        int state = SharedArrayLib.STATE_EXPLORE;
        if (RobotPlayer.cheeseTarget != null) {
            state = RobotPlayer.arrivedAtMine
                    ? SharedArrayLib.STATE_EXPLOIT : SharedArrayLib.STATE_TRANSIT;
        }
        SharedArrayLib.writeState(rc, state);
    }
}