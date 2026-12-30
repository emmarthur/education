package ratatouillians.team;

import battlecode.common.*;

public class SqueakLib {

    private static final int BITS = 6;
    private static final int MASK = (1 << BITS) - 1; // 63

    // 2-bit message type sits above the 12 location bits (bits 12-13).
    private static final int TYPE_SHIFT = 12;
    private static final int TYPE_MASK = 3 << TYPE_SHIFT;
    public static final int TYPE_MINE = 0;
    public static final int TYPE_UPGRADE_SITE = 1 << TYPE_SHIFT;
    // 2 << TYPE_SHIFT and 3 << TYPE_SHIFT are free for future types.

    public static int encode(int x, int y) {
        return ((x & MASK) << BITS) | (y & MASK);
    }

    public static int decodeX(int packed) {
        return (packed >> BITS) & MASK;
    }

    public static int decodeY(int packed) {
        return packed & MASK;
    }

    // ---------- Squeaking ----------

    public static boolean squeakLocation(RobotController rc, int x, int y) {
        if (x < 0 || x > MASK || y < 0 || y > MASK) {
            return false;
        }
        return rc.squeak(TYPE_MINE | encode(x, y));
    }

    public static boolean squeakLocation(RobotController rc, MapLocation loc) {
        return squeakLocation(rc, loc.x, loc.y);
    }

    public static boolean squeakUpgradeSite(RobotController rc, MapLocation loc) {
        if (loc == null || loc.x < 0 || loc.x > MASK || loc.y < 0 || loc.y > MASK) {
            return false;
        }
        return rc.squeak(TYPE_UPGRADE_SITE | encode(loc.x, loc.y));
    }

    // ---------- Receiving ----------

    /** Newest squeak of the given type (TYPE_MINE / TYPE_UPGRADE_SITE), or null. */
    public static MapLocation receiveNewest(RobotController rc, int type) throws GameActionException {
        Message[] squeaks = rc.readSqueaks(-1);
        if (squeaks == null || squeaks.length == 0) {
            return null;
        }
        Message latest = null;
        for (Message m : squeaks) {
            if ((m.getBytes() & TYPE_MASK) != type) continue;
            if (latest == null || m.getRound() > latest.getRound()) {
                latest = m;
            }
        }
        if (latest == null) {
            return null;
        }
        int packed = latest.getBytes();
        return new MapLocation(decodeX(packed), decodeY(packed));
    }

    public static MapLocation receiveLocation(RobotController rc) throws GameActionException {
        return receiveNewest(rc, TYPE_MINE);
    }

    public static MapLocation receiveUpgradeSite(RobotController rc) throws GameActionException {
        return receiveNewest(rc, TYPE_UPGRADE_SITE);
    }

    public static MapLocation[] receiveAllLocations(RobotController rc) throws GameActionException {
        return receiveAllOfType(rc, TYPE_MINE);
    }

    public static MapLocation[] receiveUpgradeSites(RobotController rc) throws GameActionException {
        return receiveAllOfType(rc, TYPE_UPGRADE_SITE);
    }

    private static MapLocation[] receiveAllOfType(RobotController rc, int type) throws GameActionException {
        Message[] squeaks = rc.readSqueaks(-1);
        if (squeaks == null || squeaks.length == 0) {
            return new MapLocation[0];
        }
        MapLocation[] temp = new MapLocation[squeaks.length];
        int count = 0;
        for (Message m : squeaks) {
            int raw = m.getBytes();
            if ((raw & TYPE_MASK) == type) {
                temp[count++] = new MapLocation(decodeX(raw), decodeY(raw));
            }
        }
        MapLocation[] locs = new MapLocation[count];
        System.arraycopy(temp, 0, locs, 0, count);
        return locs;
    }

    // --- Sprint 3 defense squeaks (orthogonal to TYPE_MINE / TYPE_UPGRADE_SITE) ---
    public static final int CAT_SQUEAK_FLAG = 1 << 12;
    public static final int SENTRY_SQUEAK_FLAG = 1 << 13;
    public static final int FOCUS_SQUEAK_FLAG = 1 << 14;

    public static int encodeCat(int x, int y) {
        return CAT_SQUEAK_FLAG | encode(x, y);
    }

    public static boolean isMineSqueak(int packed) {
        return (packed & (CAT_SQUEAK_FLAG | SENTRY_SQUEAK_FLAG | FOCUS_SQUEAK_FLAG)) == 0
                && (packed & TYPE_MASK) == TYPE_MINE;
    }

    public static boolean isCatSqueak(int packed) {
        return (packed & CAT_SQUEAK_FLAG) != 0;
    }

    public static boolean isSentrySqueak(int packed) {
        return (packed & SENTRY_SQUEAK_FLAG) != 0;
    }

    public static boolean squeakCatLocation(RobotController rc, MapLocation loc) {
        if (rc == null || loc == null || loc.x < 0 || loc.x > MASK || loc.y < 0 || loc.y > MASK) {
            return false;
        }
        return rc.squeak(encodeCat(loc.x, loc.y));
    }

    public static MapLocation[] receiveCatLocations(RobotController rc) throws GameActionException {
        Message[] squeaks = rc.readSqueaks(-1);
        if (squeaks == null || squeaks.length == 0) {
            return new MapLocation[0];
        }
        MapLocation[] temp = new MapLocation[squeaks.length];
        int count = 0;
        for (Message m : squeaks) {
            if (isCatSqueak(m.getBytes())) {
                int packed = m.getBytes();
                temp[count++] = new MapLocation(decodeX(packed), decodeY(packed));
            }
        }
        MapLocation[] locs = new MapLocation[count];
        System.arraycopy(temp, 0, locs, 0, count);
        return locs;
    }

    public static boolean squeakSentryWarning(RobotController rc, MapLocation loc) {
        if (rc == null || loc == null || loc.x < 0 || loc.x > MASK || loc.y < 0 || loc.y > MASK) {
            return false;
        }
        return rc.squeak(SENTRY_SQUEAK_FLAG | encode(loc.x, loc.y));
    }

    public static boolean heardSentryWarning(RobotController rc) throws GameActionException {
        if (rc == null) {
            return false;
        }
        Message[] squeaks = rc.readSqueaks(-1);
        if (squeaks == null) {
            return false;
        }
        for (Message m : squeaks) {
            if (isSentrySqueak(m.getBytes())) {
                return true;
            }
        }
        return false;
    }

    public static boolean squeakFocusTarget(RobotController rc, MapLocation loc, int hp) {
        if (rc == null || loc == null || loc.x < 0 || loc.x > MASK || loc.y < 0 || loc.y > MASK) {
            return false;
        }
        int hpBand = Math.max(0, Math.min(15, hp / 10));
        return rc.squeak(FOCUS_SQUEAK_FLAG | (hpBand << 15) | encode(loc.x, loc.y));
    }
}
