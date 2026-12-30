package uravt.BabyRatBehaviors;

import java.util.*;

import uravt.Behavior;
import uravt.Communication.FormRatKingSqueakInfo;
import uravt.Communication.Squeak;
import uravt.RatKing;
import uravt.RobotPlayer;
import uravt.Utilities;
import uravt.Communication.Communicator;
import uravt.Pathfinding.Pathfinding;
import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;

import static uravt.BabyRat.*;
import static uravt.RobotPlayer.rc;
import static uravt.Pathfinding.Pathfinding.passable;
public class BRFormRatKing implements Behavior {

    private static BRFormRatKing instance;
    private BRFormRatKing() {}
    public static BRFormRatKing getInstance() {
        if(instance == null) {
            instance = new BRFormRatKing();
        }

        return instance;
    }


    @Override
    public void execute() throws GameActionException {
        if (rc.canBecomeRatKing() && currentLocation.distanceSquaredTo(closestAllyRatKing.loc()) > 25) {
            rc.becomeRatKing();
            RatKing.initializeRatKing();
            rc.writeSharedArray(20, 0);
            rc.writeSharedArray(21, 0);
        }
        else if (rc.getLocation().distanceSquaredTo(targetMineForFormation) > 2){
            Pathfinding.attemptMove(targetMineForFormation, true);
        }
        else if (rc.getLocation().distanceSquaredTo(targetMineForFormation) <= 2 && rc.canSenseLocation(targetMineForFormation) && rc.senseRobotAtLocation(targetMineForFormation) == null) {
            if (rc.canTurn()) rc.turn(rc.getLocation().directionTo(targetMineForFormation));
            if (rc.canMove(rc.getLocation().directionTo(targetMineForFormation))) rc.move(rc.getLocation().directionTo(targetMineForFormation));
        }
        currentLocation = rc.getLocation();
        if (rc.canBecomeRatKing() && currentLocation.distanceSquaredTo(closestAllyRatKing.loc()) > 25) {
            rc.becomeRatKing();
            RatKing.initializeRatKing();
            rc.writeSharedArray(20, 0);
            rc.writeSharedArray(21, 0);
        }
        else if (currentLocation.distanceSquaredTo(targetMineForFormation) <= 8) {
            if (rc.canTurn()) rc.turn(rc.getDirection().rotateLeft());
            Utilities.attemptDig();
        }
    }

}
