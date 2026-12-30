package uravt.BabyRatBehaviors;

import uravt.Behavior;
import uravt.Communication.RatKingInfo;
import uravt.Pathfinding.Pathfinding;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.*;

import static uravt.BabyRat.currentLocation;
import static uravt.BabyRat.enemyRatKingSeenLoc;
import static uravt.BabyRat.nearbyCats;
import static uravt.BabyRat.seeEnemyRatKing;
import static uravt.RobotPlayer.*;
import static uravt.BabyRat.*;

import java.util.Random;

import uravt.Utilities;
import uravt.SymmetryManager;
import uravt.Communication.Communicator;

public class BRHunt implements Behavior {
    
    //Instance Variables (persist over state changes)
    MapLocation targetEnemyLoc;

    //Singleton Stuff
    private static BRHunt instance;
    private BRHunt() {}
    public static BRHunt getInstance() {
        if(instance == null) {
            instance = new BRHunt();
        }

        return instance;
    }

    @Override
    public void execute() throws GameActionException {
        targetEnemyLoc = SymmetryManager.getTarget();
        Pathfinding.attemptMove(targetEnemyLoc, true);
        if (rc.isActionReady()) Utilities.attemptRatnap();
        if (rc.isActionReady()) Utilities.attemptThrow(turnsCarrying, health);
        if (rc.isActionReady()) Utilities.attemptAttack();
    }
}