package uravt.BabyRatBehaviors;

import uravt.Behavior;
import uravt.Pathfinding.Pathfinding;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.*;
import uravt.Communication.RatKingInfo;
import static uravt.BabyRat.*;
import uravt.Communication.SymmetrySqueakInfo;

import static uravt.BabyRat.currentLocation;
import static uravt.BabyRat.nearbyCats;
import static uravt.RobotPlayer.*;
import uravt.SymmetryManager;

import uravt.Communication.Communicator;

public class BRReportSymmetry implements Behavior {
    //Singleton Stuff
    private static BRReportSymmetry instance;
    private BRReportSymmetry() {}
    public static BRReportSymmetry getInstance() {
        if(instance == null) {
            instance = new BRReportSymmetry();
        }

        return instance;
    }

    @Override
    public void execute() throws GameActionException {
        if (currentLocation.distanceSquaredTo(closestAllyRatKing.loc()) <= GameConstants.SQUEAK_RADIUS_SQUARED) {
            SymmetrySqueakInfo squeak = new SymmetrySqueakInfo(SymmetryManager.getSym());
            Communicator.sendSqueak(squeak);
        }
        else {
            Pathfinding.attemptMove(closestAllyRatKing.loc(), true);
        }
    }
}