package ratatouillians;

import battlecode.common.*;
import ratatouillians.dig_dirt.DigDirt;
import ratatouillians.rat_king_defense.*;

import java.util.Random;

import ratatouillians.agg_attack.KingStand;
import ratatouillians.baby_rat.BabyRat;
import ratatouillians.cats.CatFighter;
import ratatouillians.king.KingPolicy;
import ratatouillians.king.KingStatus;
import ratatouillians.king.RatKing;
import ratatouillians.king.KingMotionLib;
import ratatouillians.king.SecondaryKingMotionLib;
import ratatouillians.starvation_fix.SpawnCap;
import ratatouillians.starvation_fix.UpkeepBudget;
import ratatouillians.team.SharedArrayLib;
import ratatouillians.upgrade.BabyRatUpgrade;
import ratatouillians.team.SqueakLib;
import ratatouillians.team.BotLog;

/**
 * RobotPlayer - entry point for the ratatouillians team. Runs each robot's turn loop and
 * routes it by type. Baby rats are handed to BabyRat. The rat king spawns a baby rat on a
 * economy-gated schedule, listens for baby rats' cheese mine reports, publishes the strategy state
 * and its own position, patrols until a mine is reported, then walks there and roams nearby.
 */

public class RobotPlayer {

    // Switch: true = baby rats use the BabyRat class (sense, pick up, deliver cheese).
    //         false = baby rats use the original random movement (baseline for comparison).
    static final boolean USE_BABY_RAT_CLASS = true;

    // The king tries to spawn one baby rat every this many rounds.
    public static final int SPAWN_INTERVAL_ROUNDS = 1;

    // After the initial explorers, assign a scheduled spawn to exploration this often.
    public static final int EXPLORER_RESPAWN_INTERVAL_ROUNDS = 50;
    static final int MIN_CHEESE_TO_SPAWN = 200;

    // Switch: true = the rat king patrols between the map center and where it spawned.
    public static final boolean KING_MOVES = true;

    // The king counts as "arrived" when its center is within this squared distance of the target.
    public static final int ARRIVE_DIST_SQ = 8;

    // If the king has had to escape this many times on the way to a target, it gives up and turns around.
    public static final int GIVE_UP_ESCAPES = 3;

    // The king counts as "arrived" at a reported cheese mine within this squared distance of it.
    // (The king is 3x3, so it cannot always get its center right next to the mine.)
    public static final int CHEESE_ARRIVE_DIST_SQ = 8;

    // Once at the mine, the king wanders randomly within this radius of it.
    static final int ROAM_RADIUS = 3;

    // The king has reached its next roaming spot when its center is within this squared distance.
    public static final int ROAM_ARRIVE_DIST_SQ = 2;

    // While roaming, pick a new spot after this many failed escapes on the way to the current one.
    public static final int ROAM_GIVE_UP_ESCAPES = 2;

    // Cat Trap settings.
    // Use the same trap interval defined in RatKing.java.
    // Periodic Cat Trap placement is disabled. The king now reacts only to visible cats.
    static final int CAT_TRAP_INTERVAL_ROUNDS = RatKing.TRAP_INTERVAL;
    public static final int CAT_TRAP_MINE_RADIUS_SQ = 16;

    // false = once the king reaches the mine he stays there (and walks back if he ends up further
    // than the arrival distance) instead of wandering between random spots. Every step he takes
    // costs 40 cooldown, so fewer steps means a king that stays near the mine and is easier to defend.
    static final boolean KING_ROAMS = true;

    // Log a warning (every KING_FAR_LOG_PERIOD rounds) when the king is further than this squared
    // distance from the mine, so we can see what he was doing when he strayed.
    static final int KING_FAR_LOG_SQ = 25;
    static final int KING_FAR_LOG_PERIOD = 20;

    // Once the king has been at the mine, if he ever gets further than this squared distance from
    // it he walks straight back, whatever else is happening (roaming, cats, escapes). He keeps
    // returning until he is back within CHEESE_ARRIVE_DIST_SQ, so he does not hover at the edge.
    public static final int KING_RETURN_SQ = 25;
    public static boolean returningToMine = false;

    // Once at the mine, the king's random "I am stuck" escape walks may not leave this squared
    // distance from it (a king step costs 40 cooldown, so an escape that strays is slow to undo).
    public static final int KING_ESCAPE_LEASH_SQ = 16;

    // A cat within this squared distance of the king's center is a nearby cat: blocked steps no
    // longer count toward giving up on the mine (a cat in the way is not a reason to leave).
    static final int KING_CAT_ALERT_SQ = 36;

    // true once the king has reached its current mine.
    public static boolean arrivedAtMine = false;

    // The spot near the mine the king is currently walking to (null = pick a new one).
    public static MapLocation roamTarget = null;

    // The cheese mine location reported by a baby rat (null until one is heard).
    public static MapLocation cheeseTarget = null;

    // A reported target the king failed to reach; ignored if the same squeak is heard again.
    public static MapLocation abandonedTarget = null;

    // Where this king spawned (set on its first turn).
    public static MapLocation kingHome = null;

    // true = walking to the map center, false = walking back home.
    public static boolean headingToCenter = true;

    // Total baby rats this king has spawned so far (for the indicator string only).
    public static int spawnedCount = 0;

    public static boolean isSecondaryKing = false;
    public static boolean initializedKingRole = false;
    public static final int MIN_RATS_FOR_UPGRADE = 8;
    public static final int CORNER_LEAVE_DIST_SQ = 36;
    static final int ANCHOR_OFFSET = 2;
    public static final int SECONDARY_WORKER_CAP = 6;
    public static final int ANCHOR_RETRY_ROUNDS = 10;
    public static int mySlot = SharedArrayLib.NO_SLOT;
    public static int claimedMine = 0;
    static MapLocation lastRecordPos = null;
    static int lastRecordClaim = -1;
    static MapLocation claimTargetSeen = null;
    public static final int CORNER_PATIENCE = 60;
    public static boolean atCorner = false;
    public static int cornerBestDist = Integer.MAX_VALUE;
    public static int cornerNoProgress = 0;
    public static MapLocation cornerRoamTarget = null;

    // Last round an explorer was spawned; replacement explorers are scheduled from this round.
    public static int lastExplorerSpawnRound = -1;

    // Counts how many turns this robot has been alive.
    static int turnCount = 0;

    // Set true inside RobotPlayer.run() so unit tests never call Clock.getBytecodeNum().
    public static boolean trackBytecodes = false;

    // Random number generator.
    static final Random rng = new Random(6147);

    // All eight possible directions.
    public static final Direction[] directions = {
            Direction.NORTH,
            Direction.NORTHEAST,
            Direction.EAST,
            Direction.SOUTHEAST,
            Direction.SOUTH,
            Direction.SOUTHWEST,
            Direction.WEST,
            Direction.NORTHWEST,
    };

    /**
     * Main function called when a robot is created.
     */
    @SuppressWarnings("unused")
    public static void run(RobotController rc)
            throws GameActionException {
        BotLog.log("I'm alive");
        rc.setIndicatorString("Hello world!");
        RatKing ratKing = new RatKing(rc.getID());
        trackBytecodes = true;
        int peakBytecodes = 0;

        while (true) {
            turnCount++;
            int turnStartRound = rc.getRoundNum();
            try {
                runSingleTurn(rc, ratKing, peakBytecodes);
                peakBytecodes = updatePeakBytecodes(rc, turnStartRound, peakBytecodes);
            } catch (GameActionException e) {
                BotLog.log("GameActionException");
                e.printStackTrace();
            } catch (Exception e) {
                BotLog.log("Exception");
                e.printStackTrace();
            } finally {
                Clock.yield();
            }
        }
    }

    public static void runSingleTurn(RobotController rc, RatKing ratKing, int peakBytecodes)
            throws GameActionException {
                if (turnCount % 100 == 0) {
                    BotLog.log(
                    "Turn " + turnCount + ": I am a " + rc.getType() + " | peakBytecodes=" + peakBytecodes);
                }
                if (rc.getType() == UnitType.RAT_KING) {
                    runRatKing(rc, ratKing);
                } else if (USE_BABY_RAT_CLASS) {
                    BabyRat.run(rc);
                } else {
                    moveRandomly(rc);
        }
    }

    public static int updatePeakBytecodes(
            RobotController rc, int turnStartRound, int peakBytecodes) {
        int usedBytecodes = Clock.getBytecodeNum();
        int turnEndRound = rc.getRoundNum();
        if (turnEndRound != turnStartRound) {
            BotLog.log(
                    "Round " + turnEndRound
                            + " | BYTECODE OVERFLOW (" + rc.getType() + " #" + rc.getID()
                            + "): started r" + turnStartRound + " -> ended r" + turnEndRound
                            + " | turn=" + turnCount
                            + (rc.getType() == UnitType.BABY_RAT
                                    ? " | phase=" + BabyRat.bytecodePhase
                                            + " | navPhase=" + ratatouillians.pathfinding.Nav.bytecodePhase
                                    : ""));
        }
        if (usedBytecodes > peakBytecodes) {
            logPeakBytecodeMilestone(rc, turnEndRound, usedBytecodes);
            return usedBytecodes;
        }
        return peakBytecodes;
    }

    public static void logPeakBytecodeMilestone(
            RobotController rc, int turnEndRound, int usedBytecodes) {
        if (rc.getType() == UnitType.RAT_KING && usedBytecodes >= 8000) {
            BotLog.log(
                    "Round " + turnEndRound + " | King peak bytecodes: " + usedBytecodes + "/20000");
        } else if (rc.getType() == UnitType.BABY_RAT && usedBytecodes >= 14000) {
            BotLog.log(
                    "Round " + turnEndRound + " | BabyRat #" + rc.getID()
                            + " high bytecodes: " + usedBytecodes + "/17500");
        }
    }

    /**
     * RAT KING FUNCTION
     *
     * Attempts to spawn one Baby Rat every SPAWN_INTERVAL_ROUNDS rounds
     * (if the king can afford it and a spawn tile is free).
     *
     * Calls the spawning functionality in RatKing.java.
     */
    /**
     * RAT KING TURN LOOP (T1-T16 defense & survival coordinator; benchmarked in T10)
     *
     * <p>Executes T1+T9 threat/cat sensing, T15 sentry check, T3 urgent bite, T11 danger spawn,
     * T12 spawn dig, T5 throw-lane dirt shields & rat traps, T4 evasion + T12 escape dig,
     * T2 threat facing, T3 end-of-turn bite, and T16/T6/T14 shared-array comms.
     */
    public static void runRatKing(
            RobotController rc,
            RatKing ratKing
    ) throws GameActionException {
        initKingRoleAndHome(rc);
        relayUpgradeSiteReport(rc);

        int bc0 = currentBytecode();
        RobotInfo[] visibleNearby = rc.senseNearbyRobots();
        CatRulesLib.updateKingCats(rc, visibleNearby, SqueakLib.receiveCatLocations(rc));
        RobotInfo[] nearby = CatRulesLib.mergeRememberedCats(visibleNearby, rc.getRoundNum());
        ThreatLib.ThreatSummary threatSummary = ThreatLib.assessKingThreatSummary(rc, nearby);
        int bcT1 = currentBytecode();

        CatRulesLib.squeakNearestCat(rc, visibleNearby);
        boolean sentryWarning = SqueakLib.heardSentryWarning(rc);
        ingestMineReports(rc, rc.getRoundNum());
        abandonCampedMine(rc, nearby, rc.getRoundNum());
        updateKingIndicator(rc, threatSummary.level);
        ratKing.beginTurn();

        runKingActions(rc, ratKing, threatSummary, visibleNearby, nearby, bc0, bcT1);
        publishKingComms(rc, ratKing, threatSummary, nearby, sentryWarning);
        KingStatus.logIfDue(rc);
    }

    private static void initKingRoleAndHome(RobotController rc) throws GameActionException {
        if (!initializedKingRole) {
            initializedKingRole = true;
            isSecondaryKing = SharedArrayLib.liveKingCount(rc) >= 1;
            claimKingSlot(rc);
            if (isSecondaryKing) {
                SharedArrayLib.clearUpgradeSite(rc);
            }
        }
        keepHeartbeat(rc);
        initKingHome(rc);
        if (isSecondaryKing && claimedMine == 0 && kingHome != null
                && rc.getRoundNum() % ANCHOR_RETRY_ROUNDS == 0) {
            chooseMineAnchor(rc);
        }
    }

    private static boolean runKingActions(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] visibleNearby,
            RobotInfo[] nearby,
            int bc0,
            int bcT1) throws GameActionException {
        // agg_attack: a bite that kills an enemy rat comes before the spawn.
        boolean usedActionThisTurn = tryUrgentPreSpawnBite(rc, ratKing, nearby)
                || (threatSummary.level != ThreatLib.ThreatLevel.SAFE && KingStand.killBite(rc, nearby))
                || DigDirt.digOutOfPrison(rc, nearby);
        int spawnInterval = spawnIntervalRounds(rc);
        boolean scheduledSpawn = (rc.getRoundNum() - 1) % spawnInterval == 0;
        if (!usedActionThisTurn && !scheduledSpawn && trapSeenCat(rc, visibleNearby)) {
            usedActionThisTurn = true;
        }
        boolean dangerSpawn = threatSummary.level != ThreatLib.ThreatLevel.SAFE;
        boolean explorerSpawn = needsExplorerSpawn(rc);
        if (!usedActionThisTurn && rc.isActionReady() && scheduledSpawn) {
            usedActionThisTurn = tryScheduledKingSpawn(
                    rc, ratKing, threatSummary, nearby, dangerSpawn, explorerSpawn);
        }
        int bcPreT5 = currentBytecode();
        MapInfo[] threatMapInfos = senseThreatMapInfos(rc, threatSummary, usedActionThisTurn);
        if (KingTurnBudget.canHeavy()) {
            usedActionThisTurn = runDefensiveActions(
                    rc, ratKing, threatSummary, visibleNearby, nearby,
                    threatMapInfos, scheduledSpawn, explorerSpawn, usedActionThisTurn);
        }
        int bcPostT5 = currentBytecode();
        if (!KingTurnBudget.exhausted()) {
            usedActionThisTurn = runKingMovementAndCombat(
                    rc, ratKing, threatSummary, nearby, threatMapInfos, usedActionThisTurn);
        }
        logKingBytecodeBreakdown(bc0, bcT1, bcPreT5, bcPostT5, rc.getRoundNum(), nearby.length, threatMapInfos);
        return usedActionThisTurn;
    }

    public static int ownerTag(RobotController rc) {
        return rc.getID() % 16;
    }

    public static void claimKingSlot(RobotController rc) throws GameActionException {
        mySlot = SharedArrayLib.claimSlot(rc, rc.getLocation(), claimedMine, ownerTag(rc));
        lastRecordPos = rc.getLocation();
        lastRecordClaim = claimedMine;
    }

    public static void keepHeartbeat(RobotController rc) throws GameActionException {
        if (mySlot == SharedArrayLib.NO_SLOT
                || SharedArrayLib.readKingTag(rc, mySlot) != ownerTag(rc)
                || SharedArrayLib.readKingSlotLocation(rc, mySlot) == null) {
            claimKingSlot(rc);
        }
        if (mySlot != SharedArrayLib.NO_SLOT) {
            SharedArrayLib.writeHeartbeat(rc, mySlot);
        }
    }

    public static void publishKingRecord(RobotController rc) throws GameActionException {
        if (mySlot == SharedArrayLib.NO_SLOT) {
            return;
        }
        MapLocation here = rc.getLocation();
        if (!here.equals(lastRecordPos) || claimedMine != lastRecordClaim) {
            SharedArrayLib.writeKingRecord(rc, mySlot, here, claimedMine, ownerTag(rc));
            lastRecordPos = here;
            lastRecordClaim = claimedMine;
        }
    }

    public static void updatePrimaryClaim(RobotController rc) throws GameActionException {
        if (isSecondaryKing) {
            return;
        }
        boolean same = (cheeseTarget == null)
                ? claimTargetSeen == null
                : cheeseTarget.equals(claimTargetSeen);
        if (!same) {
            claimTargetSeen = cheeseTarget;
            claimedMine = cheeseTarget == null ? 0 : SharedArrayLib.indexOfMine(rc, cheeseTarget) + 1;
        }
    }

    private static void relayUpgradeSiteReport(RobotController rc) throws GameActionException {
        spawnedCount = Math.max(spawnedCount, rc.readSharedArray(RatKing.SHARED_SPAWN_COUNT));
        MapLocation siteReport = SqueakLib.receiveUpgradeSite(rc);
        if (siteReport != null
                && spawnedCount >= MIN_RATS_FOR_UPGRADE
                && KingPolicy.mayFormKing(rc)
                && SharedArrayLib.readUpgradeSite(rc, BabyRatUpgrade.SITE_TTL) == null) {
            SharedArrayLib.writeUpgradeSite(
                    rc, siteReport, SharedArrayLib.FORMATION_REQUESTED, mySlot);
        }
    }

    public static int workersNearby(RobotController rc) {
        int n = 0;
        for (RobotInfo r : rc.senseNearbyRobots()) {
            if (r.getTeam() == rc.getTeam() && r.getType() != UnitType.RAT_KING) {
                n++;
            }
        }
        return n;
    }

    private static int currentBytecode() {
        return trackBytecodes ? Clock.getBytecodeNum() : 0;
    }

    static int spawnIntervalRounds(RobotController rc) {
        return SPAWN_INTERVAL_ROUNDS;
    }

    private static void initKingHome(RobotController rc) throws GameActionException {
        if (kingHome == null) {
            kingHome = rc.getLocation();
            if (isSecondaryKing) {
                chooseMineAnchor(rc);
            }
        }
    }

    private static void ingestMineReports(RobotController rc, int roundNow)
            throws GameActionException {
        MapLocation nextTarget = null;
        for (MapLocation reported : SqueakLib.receiveAllLocations(rc)) {
            if (SharedArrayLib.addMine(rc, reported)) {
                BotLog.log("King logged cheese mine: " + reported
                        + " | known mines: " + SharedArrayLib.getMineCount(rc)
                        + " on round " + roundNow);
            }
            if (isCandidateTarget(rc, nextTarget, reported, roundNow)) {
                nextTarget = reported;
            }
        }
        if (!isSecondaryKing && cheeseTarget == null && nextTarget != null) {
            cheeseTarget = nextTarget;
            arrivedAtMine = false;
            roamTarget = null;
            BabyRat.Nav.reset();
            BotLog.log("King heading to a cheese mine: " + cheeseTarget + " on round " + roundNow);
        }
    }

    private static boolean isCandidateTarget(
            RobotController rc, MapLocation nextTarget, MapLocation reported, int roundNow) {
        return cheeseTarget == null
                && nextTarget == null
                && !reported.equals(abandonedTarget)
                && !CatRulesLib.isMineUnsafe(reported, roundNow)
                && MapTune.isSafeKingMine(
                        rc.getMapWidth(), rc.getMapHeight(), kingHome, reported);
    }

    /** T9: Blacklist a cat-camped mine for 75 rounds and rotate to the next safe logged mine. */
    private static void abandonCampedMine(
            RobotController rc, RobotInfo[] nearby, int roundNow) throws GameActionException {
        if (cheeseTarget == null || !CatRulesLib.shouldAbandonMine(
                rc, cheeseTarget, nearby, SharedArrayLib.getMineCount(rc))) {
            return;
        }
        MapLocation unsafe = cheeseTarget;
        CatRulesLib.markMineUnsafe(unsafe, roundNow);
        BotLog.log(
                "Round " + roundNow + " | King T9 marked mine " + unsafe
                        + " unsafe for " + CatRulesLib.UNSAFE_MINE_ROUNDS + " rounds");
        if (!switchToNextMine(rc)) {
            cheeseTarget = null;
            arrivedAtMine = false;
            returningToMine = false;
            roamTarget = null;
            if (MapTune.isLargeFastContactMap(rc.getMapWidth(), rc.getMapHeight())) {
                headingToCenter = false;
            }
            BabyRat.Nav.reset();
        }
    }

    private static void updateKingIndicator(RobotController rc, ThreatLib.ThreatLevel threat) {
        String navLabel = cheeseTarget != null
                ? (arrivedAtMine ? "roaming near mine " : "to mine ") + cheeseTarget
                : (headingToCenter ? "to center" : "to home");
        rc.setIndicatorString(
                navLabel
                        + " | total spawned: " + spawnedCount
                        + " | global cheese: " + rc.getGlobalCheese()
                        + " | next rat costs: " + rc.getCurrentRatCost()
                        + " | cat traps: " + rc.getNumberCatTraps()
                        + " | threat: " + threat);
    }

    /** T3: Bite before spawning when HP is critical or a carrier can be killed right away. */
    private static boolean tryUrgentPreSpawnBite(
            RobotController rc, RatKing ratKing, RobotInfo[] nearby) throws GameActionException {
        if (!rc.isActionReady()) {
            return false;
        }
        RobotInfo urgentTarget = KingDefenseLib.selectBiteTarget(rc, nearby);
        int globalCheese = rc.getGlobalCheese();
        if (!KingDefenseLib.shouldBiteBeforeSpawn(rc.getHealth(), urgentTarget, globalCheese)) {
            return false;
        }
        int lethalCheese = KingDefenseLib.lethalCheeseSpend(urgentTarget, globalCheese);
        return ratKing.tryBiteEnemy(rc, urgentTarget, lethalCheese);
    }

    private static boolean needsExplorerSpawn(RobotController rc) {
        return spawnedCount < BabyRat.NUM_EXPLORERS
                    || (lastExplorerSpawnRound >= 0
                && rc.getRoundNum() - lastExplorerSpawnRound >= EXPLORER_RESPAWN_INTERVAL_ROUNDS);
    }

    /** T11: Decide whether an off-schedule emergency spawn is needed to reinforce an outnumbered king. */
    public static boolean wantsEmergencySpawn(
            RobotController rc, ThreatLib.ThreatSummary threatSummary, RobotInfo[] nearby)
            throws GameActionException {
        if (threatSummary.level == ThreatLib.ThreatLevel.SAFE) {
            return false;
        }
        return KingSpawnLib.wantsOffSchedule(
                threatSummary,
                KingSpawnLib.countAllies(rc, nearby),
                KingSpawnLib.countEnemies(rc, nearby))
                && KingDefenseLib.selectBiteTarget(rc, nearby) == null;
    }

    private static boolean tryScheduledKingSpawn(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] nearby,
            boolean dangerSpawn,
            boolean explorerSpawn) throws GameActionException {
            int spawnCost = rc.getCurrentRatCost();
        boolean spawned = false;
        boolean attempted = false;
        if (dangerSpawn) {
            int result = KingSpawnLib.tryDangerSpawn(
                    rc, ratKing, threatSummary, nearby, cheeseTarget, false);
            spawned = result == KingSpawnLib.SPAWNED;
            attempted = result == KingSpawnLib.BLOCKED;
            recordDangerSpawnResult(rc, result, spawnCost);
        } else {
            boolean aboveLateReserve = SpawnCap.maySpawn(rc, spawnedCount,
                    BabyRat.NUM_EXPLORERS + CatFighter.NUM_FIGHTERS, spawnCost);
            if (aboveLateReserve && ratKing.canAffordAction(rc, spawnCost)
                    && (!isSecondaryKing || workersNearby(rc) < SECONDARY_WORKER_CAP)) {
                attempted = true;
                spawned = attemptNormalSpawn(rc, ratKing);
            }
        }
        return finalizeScheduledSpawn(rc, spawned, attempted, explorerSpawn);
    }

    /** T18: report why a SAFE scheduled spawn preserved the king's upkeep instead. */
    private static void logEconomySpawnHold(RobotController rc, int spawnCost) {
                    BotLog.log(
                "Round " + rc.getRoundNum()
                        + " | King T18 economy hold"
                        + " | bank=" + rc.getGlobalCheese()
                        + " | cost=" + spawnCost
                        + " | reserve=" + KingEconomyLib.SURVIVAL_RESERVE);
    }

    static void recordDangerSpawnResult(RobotController rc, int result, int spawnCost) {
        if (result == KingSpawnLib.SPAWNED) {
            KingDigLib.clearBlocked();
        } else if (result == KingSpawnLib.BLOCKED) {
            KingDigLib.noteBlocked();
        } else {
            logSpawnBlocked(rc, spawnCost, KingSpawnLib.BLOCK_MIN_BANK);
        }
    }

    private static boolean attemptNormalSpawn(RobotController rc, RatKing ratKing)
            throws GameActionException {
                boolean spawned = ratKing.spawnBabyRat(rc);
                if (spawned) {
            KingDigLib.clearBlocked();
            } else {
            KingDigLib.noteBlocked();
        }
        return spawned;
    }

    private static void logSpawnBlocked(RobotController rc, int spawnCost, int reserve) {
                BotLog.log(
                        "Round " + rc.getRoundNum()
                                + " | Spawn blocked"
                                + " | Cheese: " + rc.getGlobalCheese()
                                + " | Spawn cost: " + spawnCost
                        + " | Reserve: " + reserve);
    }

    private static boolean finalizeScheduledSpawn(
            RobotController rc, boolean spawned, boolean attempted, boolean explorerSpawn)
            throws GameActionException {
        if (spawned) {
            recordSpawn(rc, explorerSpawn);
            return true;
        }
        if (attempted) {
            BotLog.log("Rat King could not spawn on turn " + turnCount);
            SharedArrayLib.writeSpawnCount(rc, spawnedCount);
        }
        return false;
    }

    private static MapInfo[] senseThreatMapInfos(
            RobotController rc, ThreatLib.ThreatSummary threatSummary, boolean usedActionThisTurn)
            throws GameActionException {
        if (!KING_MOVES && usedActionThisTurn) {
            return null;
        }
        if (!KingTurnBudget.canHeavy()) {
            return null;
        }
        // Only dig helpers need map tiles. Full T4 scoring / T5 shield scans were removed ?
        // they regularly burned 10k?16k and overflowed the 20k RAT_KING budget.
        boolean needed = KingDigLib.readyToUnstick()
                || KingEvasionLib.isRetreatTrigger(threatSummary);
        return needed ? rc.senseNearbyMapInfos() : null;
    }

    /** T12 / T11: Spawn dig when stuck, or emergency danger spawn. Heavy T5 shield/trap/reserve-dirt scans removed (bytecode overflow). */
    public static boolean runDefensiveActions(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] visibleNearby,
            RobotInfo[] nearby,
            MapInfo[] threatMapInfos,
            boolean scheduledSpawn,
            boolean explorerSpawn,
            boolean usedActionThisTurn) throws GameActionException {
        if (usedActionThisTurn) {
            return true;
        }
        if (trySpawnDigIfStuck(rc, ratKing, nearby, threatMapInfos)) {
            return true;
        }
        return !scheduledSpawn
                && rc.isActionReady()
                && wantsEmergencySpawn(rc, threatSummary, nearby)
                && tryEmergencyKingSpawn(rc, ratKing, threatSummary, nearby, explorerSpawn);
    }

    private static boolean trySpawnDigIfStuck(
            RobotController rc, RatKing ratKing, RobotInfo[] nearby, MapInfo[] threatMapInfos)
            throws GameActionException {
        return rc.getRoundNum() >= 4
                && rc.isActionReady()
                && KingDigLib.readyToUnstick()
                && KingDigLib.trySpawnDig(rc, ratKing, nearby, threatMapInfos);
    }

    static boolean tryEmergencyKingSpawn(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] nearby,
            boolean explorerSpawn) throws GameActionException {
        int result = KingSpawnLib.tryDangerSpawn(
                rc, ratKing, threatSummary, nearby, cheeseTarget, true);
        if (result == KingSpawnLib.SPAWNED) {
            KingDigLib.clearBlocked();
            recordSpawn(rc, explorerSpawn);
            return true;
        }
        if (result == KingSpawnLib.BLOCKED) {
            KingDigLib.noteBlocked();
        }
        return false;
    }

    /** T4 + T12 + T2 + T3: Evade threats (digging out if boxed), move or stand ground, look at danger, and bite. */
    private static boolean runKingMovementAndCombat(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] nearby,
            MapInfo[] threatMapInfos,
            boolean usedActionThisTurn) throws GameActionException {
        boolean t4HoldingOrRetreated = false;
        if (KING_MOVES) {
            ResultT4 t4 = handleKingEvasion(
                    rc, ratKing, threatSummary, nearby, threatMapInfos, usedActionThisTurn);
            usedActionThisTurn = t4.usedAction;
            t4HoldingOrRetreated = t4.holdingOrRetreated;
            maybeMoveAfterEvasion(rc, ratKing, threatSummary, t4HoldingOrRetreated);
        }
        faceThreatIfBudgetAllows(rc, ratKing, threatSummary, nearby);
        if (!usedActionThisTurn && !KingDefenseLib.biteBestEnemy(rc, ratKing, nearby)
                && threatSummary.level != ThreatLib.ThreatLevel.SAFE && KingTurnBudget.canLight()) {
            // agg_attack: nobody in reach to bite, so trap the tile the nearest enemy rat will cross.
            KingStand.trapApproach(rc, nearby);
        }
        return usedActionThisTurn;
    }

    private static void maybeMoveAfterEvasion(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            boolean t4HoldingOrRetreated) throws GameActionException {
        if (t4HoldingOrRetreated || KingDefenseLib.shouldStandGround(threatSummary, arrivedAtMine)) {
            return;
        }
        if (isSecondaryKing) {
            moveSecondaryKingToSide(rc, ratKing);
        } else {
            moveKing(rc, ratKing);
        }
    }

    private static void faceThreatIfBudgetAllows(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] nearby) throws GameActionException {
        if (!KingTurnBudget.canLight()) {
            return;
        }
        MapLocation safeFacingTarget = cheeseTarget != null ? cheeseTarget : kingHome;
        KingDefenseLib.lookAtThreatOrMine(
                rc, ratKing, threatSummary.level, nearby, safeFacingTarget);
    }

    public static final class ResultT4 {
        public final boolean holdingOrRetreated;
        public final boolean usedAction;

        ResultT4(boolean holdingOrRetreated, boolean usedAction) {
            this.holdingOrRetreated = holdingOrRetreated;
            this.usedAction = usedAction;
        }
    }

    public static ResultT4 handleKingEvasion(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] nearby,
            MapInfo[] threatMapInfos,
            boolean usedActionThisTurn) throws GameActionException {
        boolean t4Active = KingEvasionLib.updateRetreatState(threatSummary);
        // Against enemy rats the king holds its tile (no flee step, no walk to the mine) and keeps
        // its action for a bite: stepping is what sets off the rat traps laid around it.
        if (KingEvasionLib.holdsAgainstRats(threatSummary)) {
            return new ResultT4(true, usedActionThisTurn);
        }
        if (!KingEvasionLib.isRetreatTrigger(threatSummary)) {
            return new ResultT4(isT4Holding(rc, t4Active), usedActionThisTurn);
        }
        if (KingTurnBudget.exhausted()) {
            return new ResultT4(true, usedActionThisTurn);
        }
        boolean stepped = KingEvasionLib.stepCheapFlee(rc, ratKing, nearby);
        boolean used = usedActionThisTurn
                || tryEscapeDigAfterFailedStep(
                        rc, ratKing, threatSummary, nearby, threatMapInfos, stepped, usedActionThisTurn);
        return new ResultT4(true, used);
    }

    private static boolean isT4Holding(RobotController rc, boolean t4Active) {
        return t4Active && (cheeseTarget == null
                || rc.getLocation().distanceSquaredTo(cheeseTarget) > CHEESE_ARRIVE_DIST_SQ);
    }

    static boolean tryEscapeDigAfterFailedStep(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] nearby,
            MapInfo[] threatMapInfos,
            boolean stepped,
            boolean usedActionThisTurn) throws GameActionException {
        if (stepped || usedActionThisTurn || !rc.isActionReady() || !KingTurnBudget.canHeavy()) {
            return false;
        }
        if (threatMapInfos == null) {
            return false;
        }
        return KingDigLib.tryEscapeDig(rc, ratKing, threatSummary, nearby, threatMapInfos, true);
    }

    private static void logKingBytecodeBreakdown(
            int bc0, int bcT1, int bcPreT5, int bcPostT5,
            int round, int nearbyLen, MapInfo[] threatMapInfos) {
        int bcEnd = currentBytecode();
        if (trackBytecodes && bcEnd >= 12000) {
            int mapLen = threatMapInfos != null ? threatMapInfos.length : 0;
            BotLog.log(
                    "Round " + round
                            + " | King BC breakdown: total=" + bcEnd
                            + " (T1=" + (bcT1 - bc0)
                            + ", preT5=" + (bcPreT5 - bcT1)
                            + ", T5=" + (bcPostT5 - bcPreT5)
                            + ", T4/tail=" + (bcEnd - bcPostT5)
                            + ", nearby=" + nearbyLen
                            + ", mapInfos=" + mapLen
                            + ")");
        }
    }

    /** T6 / T14 plus main multi-king registry comms (upgrade site uses shared slots 59–61). */
    static void publishKingComms(
            RobotController rc,
            RatKing ratKing,
            ThreatLib.ThreatSummary threatSummary,
            RobotInfo[] nearby,
            boolean sentryWarning) throws GameActionException {
        updatePrimaryClaim(rc);
        publishKingRecord(rc);
        if (mySlot != SharedArrayLib.NO_SLOT && SharedArrayLib.lowestLiveSlot(rc) == mySlot) {
            SharedArrayLib.writeKingLocation(rc, rc.getLocation());
            SharedArrayLib.tombstoneDeadSlots(rc);
        }
        KingAlarmLib.update(rc, threatSummary, sentryWarning);
        if (!isSecondaryKing) {
            int state = cheeseTarget == null
                    ? SharedArrayLib.STATE_EXPLORE
                    : (arrivedAtMine ? SharedArrayLib.STATE_EXPLOIT : SharedArrayLib.STATE_TRANSIT);
            SharedArrayLib.writeState(rc, state);
        }
        if (!KingTurnBudget.canLight()) {
            return;
        }
        // The published target is what calls the baby rats back (KingGuard), so one or two enemy
        // rats by the king publish it too, not only a full alarm.
        if (KingAlarmLib.isAlarmOn() || threatSummary.level != ThreatLib.ThreatLevel.SAFE) {
            FocusFireLib.publish(
                    rc, ratKing, rc.getLocation(), FocusFireLib.choose(rc, nearby));
        } else {
            SharedArrayLib.writeFocusTarget(rc, rc.getLocation(), null);
        }
    }

    private static void recordSpawn(RobotController rc, boolean explorerSpawn) throws GameActionException {
        spawnedCount++;
        if (explorerSpawn) {
            lastExplorerSpawnRound = rc.getRoundNum();
            rc.writeSharedArray(
                    RatKing.SHARED_EXPLORER_SPAWN_COUNT,
                    Math.min(spawnedCount, 1023));
        }
        rc.writeSharedArray(
                RatKing.SHARED_SPAWN_COUNT,
                Math.min(spawnedCount, GameConstants.COMM_ARRAY_MAX_VALUE));
    }

    /**
     * Places Cat Traps near the Rat King and cheese mine.
     *
     * Checks the cheese reserve and trap cooldown before attempting
     * placement. RatKing.java performs the final placement checks.
     *
     * Legacy periodic placement helper. No longer called by runRatKing().
     * Retained for compatibility with existing tests.
     */
    public static void placeCatTraps(
            RobotController rc,
            RatKing ratKing
    ) throws GameActionException {
        if (!hasVisibleCat(rc)
                || !ratKing.canPlaceTrapThisRound(rc.getRoundNum())
                || !ratKing.canAffordAction(rc, RatKing.CAT_TRAP_COST)) {
            return;
        }
        MapLocation kingLocation = rc.getLocation();
        if (cheeseTarget != null
                && kingLocation.distanceSquaredTo(cheeseTarget) <= CAT_TRAP_MINE_RADIUS_SQ
                && tryPlaceTrapRing(rc, ratKing, cheeseTarget, 1)) {
            return;
        }
        tryPlaceTrapRing(rc, ratKing, kingLocation, 2);
    }

    private static boolean hasVisibleCat(RobotController rc) {
        for (RobotInfo robot : rc.senseNearbyRobots()) {
            if (robot.getType() == UnitType.CAT) {
                return true;
            }
        }
        return false;
    }

    private static boolean tryPlaceTrapRing(
            RobotController rc, RatKing ratKing, MapLocation center, int stepCount)
            throws GameActionException {
        for (Direction dir : directions) {
            MapLocation trapLocation = stepCount == 2 ? center.add(dir).add(dir) : center.add(dir);
            if (rc.canPlaceCatTrap(trapLocation)) {
                ratKing.placeCatTrap(rc, trapLocation);
                return true;
            }
        }
        return false;
    }

    /** The king's current destination: the map center, or its spawn point. */
    public static MapLocation kingTarget(RobotController rc) {

        if (headingToCenter) {
            return new MapLocation(rc.getMapWidth() / 2, rc.getMapHeight() / 2);
        }

        return kingHome;
    }

    /** Switch between heading to the center and heading home. */
    public static void turnKingAround() {
        headingToCenter = !headingToCenter;
    }

    public static void chooseMineAnchor(RobotController rc) throws GameActionException {
        MapLocation here = rc.getLocation();
        MapLocation[] mines = SharedArrayLib.readAllMines(rc);
        int best = -1;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < mines.length; i++) {
            if (SharedArrayLib.isMineClaimed(rc, i, mySlot)) {
                continue;
            }
            int d = here.distanceSquaredTo(mines[i]);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        if (best < 0) {
            return;
        }
        claimedMine = best + 1;
        kingHome = anchorBeside(rc, mines[best], here);
        atCorner = false;
        cornerBestDist = Integer.MAX_VALUE;
        cornerNoProgress = 0;
        cornerRoamTarget = null;
        BabyRat.Nav.reset();
        BotLog.log("King " + rc.getID() + " claimed mine " + mines[best] + " anchor " + kingHome);
    }

    public static MapLocation anchorBeside(RobotController rc, MapLocation mine, MapLocation from) {
        int dx = Integer.signum(from.x - mine.x);
        int dy = Integer.signum(from.y - mine.y);
        if (dx == 0 && dy == 0) {
            dx = 1;
        }
        int x = Math.max(2, Math.min(rc.getMapWidth() - 3, mine.x + ANCHOR_OFFSET * dx));
        int y = Math.max(2, Math.min(rc.getMapHeight() - 3, mine.y + ANCHOR_OFFSET * dy));
        return new MapLocation(x, y);
    }

    public static void stepOrDig(RobotController rc, RatKing ratKing, MapLocation target)
            throws GameActionException {
        stepToward(rc, ratKing, target);
        if (rc.isMovementReady() && rc.isActionReady()) {
            digTowardTarget(rc, ratKing, target);
        }
    }

    static boolean digTowardTarget(RobotController rc, RatKing ratKing, MapLocation target)
            throws GameActionException {
        return KingMotionLib.digTowardTarget(rc, ratKing, target);
    }

    public static void moveSecondaryKingToSide(RobotController rc, RatKing ratKing)
            throws GameActionException {
        SecondaryKingMotionLib.run(rc, ratKing);
    }

    public static MapLocation pickRoamTargetAround(RobotController rc, MapLocation here, MapLocation center) {
        int maxX = rc.getMapWidth() - 2;
        int maxY = rc.getMapHeight() - 2;
        for (int tries = 0; tries < 12; tries++) {
            int dx = rng.nextInt(2 * ROAM_RADIUS + 1) - ROAM_RADIUS;
            int dy = rng.nextInt(2 * ROAM_RADIUS + 1) - ROAM_RADIUS;
            if (dx * dx + dy * dy > ROAM_RADIUS * ROAM_RADIUS) {
                continue;
            }
            MapLocation spot = center.translate(dx, dy);
            if (spot.x < 1 || spot.y < 1 || spot.x > maxX || spot.y > maxY) {
                continue;
            }
            if (here.distanceSquaredTo(spot) <= ROAM_ARRIVE_DIST_SQ) {
                continue;
            }
            return spot;
        }
        return center;
    }

    /**
     * One step for the king.
     *  - No mine reported: patrol between the map center and the spawn point.
     *  - Mine reported: walk to it, then rotate to the next logged mine on arrival.
     *  - With only one logged mine: roam randomly within ROAM_RADIUS of it.
     * All walking uses Nav, which goes around obstacles and escapes when stuck.
     */
    public static void moveKing(RobotController rc, RatKing ratKing)
            throws GameActionException {
        MapLocation here = rc.getLocation();
        boolean toMine = cheeseTarget != null;
        boolean catNear = catNearKing(rc);

        if (justArrivedAtMine(here, toMine)) {
            markArrivedAtMine(rc);
        }
        if (toMine && arrivedAtMine && handleRoamAtMine(rc, ratKing, here)) {
            return;
        }

        BabyRat.Nav.clearLeash();
        MapLocation target = toMine ? cheeseTarget : nextPatrolTarget(rc, here);
        if (target == null) {
            return;
        }
        stepToward(rc, ratKing, target);
        handleKingNavEscapes(toMine, catNear);
    }

    private static boolean justArrivedAtMine(MapLocation here, boolean toMine) {
        return toMine && !arrivedAtMine
                && here.distanceSquaredTo(cheeseTarget) <= CHEESE_ARRIVE_DIST_SQ;
    }

    private static void handleKingNavEscapes(boolean toMine, boolean catNear) {
        if (catNear && BabyRat.Nav.getEscapeCount() >= GIVE_UP_ESCAPES) {
            BabyRat.Nav.reset();
        }
        if (BabyRat.Nav.getEscapeCount() >= GIVE_UP_ESCAPES) {
            handleMoveStuck(toMine);
        }
    }

    private static void markArrivedAtMine(RobotController rc) throws GameActionException {
            arrivedAtMine = true;
            SharedArrayLib.markVisited(rc, cheeseTarget);
            roamTarget = null;
            BabyRat.Nav.reset();
            switchToNextMine(rc);
        }

    private static boolean handleRoamAtMine(
            RobotController rc, RatKing ratKing, MapLocation here) throws GameActionException {
            if (switchToNextMine(rc)) {
                BabyRat.Nav.clearLeash();
            return false;
        }
                BabyRat.Nav.setLeash(cheeseTarget, KING_ESCAPE_LEASH_SQ);
        if (returnToMineIfTooFar(rc, ratKing, here)) {
            return true;
        }
        roamAroundMine(rc, ratKing);
        return true;
    }

    private static boolean returnToMineIfTooFar(
            RobotController rc, RatKing ratKing, MapLocation here) throws GameActionException {
                int mineDist = here.distanceSquaredTo(cheeseTarget);
                if (mineDist > KING_RETURN_SQ && !returningToMine) {
                    returningToMine = true;
                    BotLog.log("King is too far from the mine (dist^2 " + mineDist
                            + ") on round " + rc.getRoundNum() + ", heading back");
                }
        if (!returningToMine) {
            return false;
        }
                    if (mineDist <= CHEESE_ARRIVE_DIST_SQ) {
                        SharedArrayLib.markVisited(rc, cheeseTarget);
                        returningToMine = false;
                        roamTarget = null;
                        BabyRat.Nav.reset();
            return false;
        }
                        roamTarget = null;
                        rc.setIndicatorString("king: too far, returning to mine (dist^2 " + mineDist + ")");
                        stepToward(rc, ratKing, cheeseTarget);
        return true;
    }

    private static MapLocation nextPatrolTarget(RobotController rc, MapLocation here) {
            MapLocation center = new MapLocation(rc.getMapWidth() / 2, rc.getMapHeight() / 2);
            if (kingHome.distanceSquaredTo(center) <= ARRIVE_DIST_SQ) {
            return null;
            }
        MapLocation target = kingTarget(rc);
            if (here.distanceSquaredTo(target) <= ARRIVE_DIST_SQ) {
                turnKingAround();
            return null;
        }
        return target;
    }

    private static void handleMoveStuck(boolean toMine) {
            if (toMine) {
                BotLog.log("King gave up on the mine at " + cheeseTarget);
                abandonedTarget = cheeseTarget;
                cheeseTarget = null;
                arrivedAtMine = false;
                roamTarget = null;
                BabyRat.Nav.reset();
            } else {
                turnKingAround();
            }
        }

    /** Return the next safe logged mine after the current one, wrapping around the shared-array list. */
    private static MapLocation nextLoggedMine(RobotController rc, MapLocation current)
            throws GameActionException {
        int count = SharedArrayLib.getMineCount(rc);
        if (count < 2) {
            return current;
        }

        int currentIndex = SharedArrayLib.indexOfMine(rc, current);
        if (currentIndex < 0) {
            return null;
        }
        int round = rc.getRoundNum();
        for (int step = 1; step < count; step++) {
            MapLocation cand = SharedArrayLib.readMine(rc, (currentIndex + step) % count);
            if (cand != null
                    && !CatRulesLib.isMineUnsafe(cand, round)
                    && MapTune.isSafeKingMine(
                            rc.getMapWidth(), rc.getMapHeight(), kingHome, cand)) {
                return cand;
            }
        }
        return current;
    }

    /** Start traveling to the next mine, if one is now available in the rotation. */
    public static boolean switchToNextMine(RobotController rc) throws GameActionException {
        MapLocation nextMine = nextLoggedMine(rc, cheeseTarget);
        if (nextMine == null || nextMine.equals(cheeseTarget)) {
            return false;
        }

        cheeseTarget = nextMine;
        arrivedAtMine = false;
        returningToMine = false;
        roamTarget = null;
        BabyRat.Nav.reset();
        BotLog.log("King reached a mine; now heading to " + cheeseTarget
                + " on round " + rc.getRoundNum());
        return true;
    }

    /** Squared distance from a tile to the nearest tile of a cat's 2x2 body (origin = bottom-left). */
    public static int bodyDistSq(MapLocation tile, MapLocation origin) {

        int dx = Math.max(0, Math.max(origin.x - tile.x, tile.x - (origin.x + 1)));
        int dy = Math.max(0, Math.max(origin.y - tile.y, tile.y - (origin.y + 1)));

        return dx * dx + dy * dy;
    }

    /**
     * If the king sees a cat, place a cat trap. This is the king's only reaction to cats: he does
     * not run, bite or change where he goes. Ignores the normal trap interval (a trap costs only
     * CAT_TRAP_COST) but not the kings' food: tryCatTrap only places a trap that leaves 500 rounds
     * of upkeep in the bank. The engine enforces the action cooldown and the cap on
     * active traps through canPlaceCatTrap. Tries tiles around the cat first, then tiles two
     * steps from the king toward the cat (for a cat too far away to trap directly).
     */
    public static boolean trapSeenCat(RobotController rc) throws GameActionException {
        if (rc.getGlobalCheese() < RatKing.CAT_TRAP_COST || !rc.isActionReady()) {
            return false;
        }
        return trapSeenCat(rc, rc.senseNearbyRobots());
        }

    public static boolean trapSeenCat(RobotController rc, RobotInfo[] robots) throws GameActionException {
        if (rc.getGlobalCheese() < RatKing.CAT_TRAP_COST || !rc.isActionReady() || robots == null) {
            return false;
        }
        MapLocation me = rc.getLocation();
        RobotInfo cat = nearestCatTo(me, robots);
        if (cat == null || !CatRulesLib.canAffordCatTrap(rc, me, cat)) {
            return false;
        }
        MapLocation o = cat.getLocation();
        return tryTrapTouchingCat(rc, o) || tryTrapBetweenKingAndCat(rc, me, o);
    }

    private static RobotInfo nearestCatTo(MapLocation me, RobotInfo[] robots) {
        RobotInfo cat = null;
        int catDist = Integer.MAX_VALUE;
        for (RobotInfo r : robots) {
            if (r.getType() != UnitType.CAT) {
                continue;
            }
            int d2 = bodyDistSq(me, r.getLocation());
            if (d2 < catDist) {
                catDist = d2;
                cat = r;
            }
        }
        return cat;
        }

    private static boolean tryTrapTouchingCat(RobotController rc, MapLocation o)
            throws GameActionException {
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                boolean insideCat = dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1;
                if (!insideCat && tryCatTrap(rc, o.translate(dx, dy))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean tryTrapBetweenKingAndCat(
            RobotController rc, MapLocation me, MapLocation o) throws GameActionException {
        Direction toCat = me.directionTo(o);
        Direction[] tries = { toCat, toCat.rotateLeft(), toCat.rotateRight() };
        for (Direction d : tries) {
            if (d != Direction.CENTER && tryCatTrap(rc, me.add(d).add(d))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Place a cat trap on the tile if the engine allows it and the trap still leaves the kings
     * their food (UpkeepBudget.canSpendOnEssentials). Returns true if one was placed.
     */
    public static boolean tryCatTrap(RobotController rc, MapLocation t) throws GameActionException {

        if (!rc.canPlaceCatTrap(t)
                || !UpkeepBudget.canSpendOnEssentials(rc, TrapType.CAT_TRAP.buildCost)) {
            return false;
        }

        rc.placeCatTrap(t);
        BotLog.spend(rc, "KING_CAT_TRAP", TrapType.CAT_TRAP.buildCost, t);

        BotLog.log("King placed a cat trap at " + t + " on round " + rc.getRoundNum()
                + " | cat traps: " + rc.getNumberCatTraps());

        return true;
    }

    /** True if a cat is within KING_CAT_ALERT_SQ of the king (the king sees all around it). */
    public static boolean catNearKing(RobotController rc) throws GameActionException {

        MapLocation me = rc.getLocation();

        for (RobotInfo r : rc.senseNearbyRobots()) {

            if (r.getType() == UnitType.CAT
                    && me.distanceSquaredTo(r.getLocation()) <= KING_CAT_ALERT_SQ) {
                return true;
            }
        }

        return false;
    }

    /** Wander between random spots within ROAM_RADIUS of the mine. */
    public static void roamAroundMine(RobotController rc, RatKing ratKing) throws GameActionException {

        MapLocation here = rc.getLocation();

        // Log what the king is doing whenever he is far from the mine.
        if (here.distanceSquaredTo(cheeseTarget) > KING_FAR_LOG_SQ
                && rc.getRoundNum() % KING_FAR_LOG_PERIOD == 0) {

            BotLog.log("KING FAR FROM MINE | round " + rc.getRoundNum()
                    + " | at " + here + " | mine " + cheeseTarget
                    + " | dist^2 " + here.distanceSquaredTo(cheeseTarget)
                    + " | roamTarget " + roamTarget
                    + " | escapes " + BabyRat.Nav.getEscapeCount()
                    + " | cat near " + catNearKing(rc)
                    + " | hp " + rc.getHealth());
        }

        // Not roaming: sit at the mine, and walk back to it if we are not there.
        if (!KING_ROAMS) {

            if (here.distanceSquaredTo(cheeseTarget) <= CHEESE_ARRIVE_DIST_SQ) {
                rc.setIndicatorString("king: holding at mine " + cheeseTarget);
                return;
            }

            roamTarget = cheeseTarget;

            rc.setIndicatorString("king: returning to mine " + cheeseTarget
                    + " (dist^2 " + here.distanceSquaredTo(cheeseTarget) + ")");

            stepToward(rc, ratKing, cheeseTarget);
            return;
        }

        // Need a new spot: none yet, reached the last one, or it keeps proving hard to reach.
        if (roamTarget == null
                || here.distanceSquaredTo(roamTarget) <= ROAM_ARRIVE_DIST_SQ
                || BabyRat.Nav.getEscapeCount() >= ROAM_GIVE_UP_ESCAPES) {

            roamTarget = pickRoamTarget(rc, here);
            BabyRat.Nav.reset();
        }

        rc.setIndicatorDot(roamTarget, 0, 200, 255);
        stepToward(rc, ratKing, roamTarget);
    }

    /** A random spot within ROAM_RADIUS of the mine (on the map, and not where we already are). */
    static MapLocation pickRoamTarget(RobotController rc, MapLocation here) {

        int maxX = rc.getMapWidth() - 2;    // keep the 3x3 body on the map
        int maxY = rc.getMapHeight() - 2;

        for (int tries = 0; tries < 12; tries++) {

            int dx = rng.nextInt(2 * ROAM_RADIUS + 1) - ROAM_RADIUS;
            int dy = rng.nextInt(2 * ROAM_RADIUS + 1) - ROAM_RADIUS;

            if (dx * dx + dy * dy > ROAM_RADIUS * ROAM_RADIUS) continue;

            MapLocation spot = cheeseTarget.translate(dx, dy);

            if (spot.x < 1 || spot.y < 1 || spot.x > maxX || spot.y > maxY) continue;

            if (here.distanceSquaredTo(spot) <= ROAM_ARRIVE_DIST_SQ) continue;   // would not move

            return spot;
        }

        return cheeseTarget;   // no luck: head back toward the mine itself
    }

    /** Turn to face the Nav-chosen step (non-facing moves are slower), then take it (avoiding T9 cat cones/pounce paths). */
    public static void stepToward(RobotController rc, RatKing ratKing, MapLocation target)
            throws GameActionException {
        if (cheeseTarget != null && DigDirt.digIfBlockedToward(rc, target) == DigDirt.WAITING) {
            return;
        }
        Direction d = BabyRat.Nav.nextStep(rc, target);
        if (d == null) {
            return;
        }
        d = avoidRememberedCats(rc, target, d);
        if (d == null) {
            return;
        }
            if (rc.getDirection() != d) {
                ratKing.turn(rc, d);
            }
            ratKing.move(rc, d);
        }

    public static Direction avoidRememberedCats(
            RobotController rc, MapLocation target, Direction d) {
        if (CatRulesLib.getRememberedCatCount() <= 0) {
            return d;
        }
        RobotInfo[] cats = CatRulesLib.mergeRememberedCats(null, rc.getRoundNum());
        MapLocation here = rc.getLocation();
        if (CatRulesLib.isTileSafeFromCats(here.add(d), cats)) {
            return d;
        }
        Direction safeAlt = null;
        int bestDist = Integer.MAX_VALUE;
        for (Direction alt : directions) {
            if (!rc.canMove(alt)) {
                continue;
            }
            MapLocation cand = here.add(alt);
            if (!CatRulesLib.isTileSafeFromCats(cand, cats)) {
                continue;
            }
            int dist = target != null ? cand.distanceSquaredTo(target) : 0;
            if (dist < bestDist) {
                bestDist = dist;
                safeAlt = alt;
            }
        }
        return safeAlt;
    }

    /**
     * ORIGINAL RANDOM MOVEMENT FUNCTION
     *
     * Baby Rats move forward when possible.
     * Otherwise, they attempt to turn randomly.
     */
    public static void moveRandomly(RobotController rc)
            throws GameActionException {

        // Try to move forward.
        if (rc.canMoveForward()) {

            BotLog.log(
                    "Turn " + turnCount +
                            ": Trying to move " + rc.getDirection()
            );

            rc.moveForward();

        } else {

            BotLog.log(
                    "Couldn't move forward on turn "
                            + turnCount
                            + " at location " + rc.getLocation()
                            + " facing " + rc.getDirection()
            );

            // Select a random direction.
            int randomDirection = rng.nextInt(8);

            Direction dir = directions[randomDirection];

            // Turn if allowed.
            if (rc.canTurn(dir)) {
                rc.turn(dir);
            }
        }
    }
}
