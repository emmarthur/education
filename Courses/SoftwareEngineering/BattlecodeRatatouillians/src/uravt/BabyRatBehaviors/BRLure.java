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

import java.util.Random;

import uravt.SymmetryManager;
import uravt.Communication.Communicator;

public class BRLure implements Behavior {
    //Constants
    static final int RANDOM_LOC_TURN_RESET = 30;

    //Instance Variables (persist over state changes)
    MapLocation targetEnemyLoc;

    //Singleton Stuff
    private static BRLure instance;
    private BRLure() {}
    public static BRLure getInstance() {
        if(instance == null) {
            instance = new BRLure();
        }

        return instance;
    }

    @Override
    public void execute() throws GameActionException {
        return;
    }
}