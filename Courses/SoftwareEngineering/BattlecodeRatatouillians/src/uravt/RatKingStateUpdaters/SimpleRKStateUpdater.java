package uravt.RatKingStateUpdaters;

import uravt.Behavior;
import uravt.StateUpdater;
import uravt.RatKingBehaviors.RKFlee;
import uravt.RatKingBehaviors.RKHeadquarter;

import static uravt.RatKing.nearestCat;
import static uravt.RatKing.nearestEnemy;
import static uravt.RatKing.inDistress;

public class SimpleRKStateUpdater implements StateUpdater {
    public static final int HQ_CHEESE_THRESHOLD = 1000;

    @Override
    public Behavior decideBehavior() {
        // if (rc.getGlobalCheese() > HQ_CHEESE_THRESHOLD) {
        //     return RKHeadquarter.getInstance();
        // }

        // return RKExplore.getInstance();
        if(inDistress) {
            return RKFlee.getInstance();
        }

        return RKHeadquarter.getInstance();
    }
}
