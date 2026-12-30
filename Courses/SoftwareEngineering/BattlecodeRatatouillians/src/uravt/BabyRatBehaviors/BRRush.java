package uravt.BabyRatBehaviors;
import uravt.Communication.Communicator;
import uravt.Behavior;
import uravt.Pathfinding.Pathfinding;
import uravt.SymmetryManager;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;

import static uravt.RobotPlayer.rc;

public class BRRush implements Behavior {

    //Singleton Stuff
    private static BRRush instance;
    private BRRush() {}
    public static BRRush getInstance() {
        if(instance == null) {
            instance = new BRRush();
        }

        return instance;
    }

    MapLocation enemyRatKingGuess = null;

    @Override
    public void execute() throws GameActionException {
        if(enemyRatKingGuess == null) {
            //System.out.println(SymmetryManager.getSymmetric(Communicator.getRatKings().get(0).loc()));
           // enemyRatKingGuess = SymmetryManager.getSymmetric(Communicator.getRatKings().get(0).loc());
        }
       // Pathfinding.attemptMove(enemyRatKingGuess, true);
    }
}
