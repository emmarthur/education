package ratatouillians.team;

import battlecode.common.*;

public class SharedArrayLib {

    // ---- Array indices ----
    public static final int STATE_INDEX = 0;
    public static final int KING_X_INDEX = 1;
    public static final int KING_Y_INDEX = 2;
    public static final int MINE_COUNT_INDEX = 3;
    public static final int MINES_START_INDEX = 4;

    public static final int ARRAY_SIZE = 64;
    public static final int MINE_STRIDE = 3; // x, y, lastVisited
    public static final int RESERVED_EXPLORER_SPAWN_COUNT_INDEX = ARRAY_SIZE - 2; // 62
    public static final int RESERVED_SPAWN_COUNT_INDEX = ARRAY_SIZE - 1; // 63

    // Formation request: [x+1 | state<<6], [y+1 | requestingSlot<<6], round/2+1
    public static final int SITE_BASE = ARRAY_SIZE - 5; // 59,60,61
    public static final int FORMATION_NONE = 0;
    public static final int FORMATION_REQUESTED = 1;
    public static final int FORMATION_IN_PROGRESS = 2;

    // King records, one per king slot: [heartbeat], [x+1 | claimedMine+1 << 6], [y+1 | ownerTag << 6]
    public static final int KING_SLOTS = 5;
    public static final int KING_STRIDE = 3;
    public static final int KING_BASE = SITE_BASE - KING_SLOTS * KING_STRIDE; // 44..58
    public static final int NO_SLOT = -1;

    public static final int HEARTBEAT_PERIOD = 1023;   // stamps are round % 1023
    public static final int HEARTBEAT_EMPTY = 1023;    // reserved: empty / dead
    public static final int SUSPECT_AGE = 3;           // age 3-5: prefer another king
    public static final int DEAD_AGE = 6;              // age 6+: presumed dead

    public static final int MAX_MINES =
            (KING_BASE - MINES_START_INDEX) / MINE_STRIDE; // 13

    public static final int NEVER_VISITED = -1;

    public static final int STATE_EXPLORE = 0;
    public static final int STATE_TRANSIT = 1;
    public static final int STATE_EXPLOIT = 2;

    private static final int MAX_VALUE = GameConstants.COMM_ARRAY_MAX_VALUE;

    // =====================================================================
    //  Strategy state
    // =====================================================================

    private static final int STATE_MASK = 3;
    private static final int FOCUS_NIBBLE = 15;
    private static final int FOCUS_ABSENT = 0;
    private static final int SPAWN_COUNT_MASK = 255;

    public static void writeState(RobotController rc, int state) throws GameActionException {
        if (rc == null || state < STATE_EXPLORE || state > STATE_EXPLOIT) {
            return;
        }
        int kept = rc.readSharedArray(STATE_INDEX) & ~STATE_MASK;
        rc.writeSharedArray(STATE_INDEX, kept | state);
    }

    public static int readState(RobotController rc) throws GameActionException {
        if (rc == null) {
            return STATE_EXPLORE;
        }
        return rc.readSharedArray(STATE_INDEX) & STATE_MASK;
    }

    public static void writeFocusTarget(RobotController rc, MapLocation king, MapLocation target)
            throws GameActionException {
        if (rc == null) {
            return;
        }
        int dxN = FOCUS_ABSENT;
        int dyN = FOCUS_ABSENT;
        if (king != null && target != null) {
            int dx = target.x - king.x;
            int dy = target.y - king.y;
            if (dx >= -6 && dx <= 7 && dy >= -6 && dy <= 7) {
                dxN = dx + 7;
                dyN = dy + 7;
            }
        }
        int cur = rc.readSharedArray(STATE_INDEX);
        int next = (cur & STATE_MASK) | (dxN << 2) | (dyN << 6);
        rc.writeSharedArray(STATE_INDEX, next);
    }

    public static MapLocation readFocusTarget(RobotController rc, MapLocation king)
            throws GameActionException {
        if (rc == null || king == null) {
            return null;
        }
        int raw = rc.readSharedArray(STATE_INDEX);
        int dxN = (raw >> 2) & FOCUS_NIBBLE;
        int dyN = (raw >> 6) & FOCUS_NIBBLE;
        if (dxN == FOCUS_ABSENT || dyN == FOCUS_ABSENT) {
            return null;
        }
        return new MapLocation(king.x + dxN - 7, king.y + dyN - 7);
    }

    // T6 alarm in-memory only (SITE_BASE uses indices 59-61).
    public static final int ALARM_KIND_HP_LOSS = 0;
    public static final int ALARM_KIND_CAT = 1;
    public static final int ALARM_KIND_THROW = 2;
    public static final int ALARM_KIND_SWARM = 3;
    @Deprecated
    public static final int KING_ALARM_INDEX = SITE_BASE + 2;

    public static final class KingAlarm {
        public final boolean on;
        public final int kind;
        public final int hp;
        public static final KingAlarm OFF = new KingAlarm(false, 0, 0);

        public KingAlarm(boolean on, int kind, int hp) {
            this.on = on;
            this.kind = kind;
            this.hp = hp;
        }
    }

    private static KingAlarm localAlarm = KingAlarm.OFF;
    private static final int ALARM_HP_STEP = 5;

    public static void writeKingAlarm(RobotController rc, boolean on, int kind, int hp) {
        if (rc == null) {
            return;
        }
        if (!on) {
            localAlarm = KingAlarm.OFF;
            return;
        }
        int kindBits = kind < 0 ? 0 : Math.min(3, kind);
        int hpUnits = hp <= 0 ? 0 : Math.min(127, hp / ALARM_HP_STEP);
        localAlarm = new KingAlarm(true, kindBits, hpUnits * ALARM_HP_STEP);
    }

    public static KingAlarm readKingAlarm(RobotController rc) {
        return rc == null ? KingAlarm.OFF : localAlarm;
    }

    public static void resetKingAlarm() {
        localAlarm = KingAlarm.OFF;
    }

    public static int readSpawnCount(RobotController rc) throws GameActionException {
        if (rc == null) {
            return 0;
        }
        return rc.readSharedArray(RESERVED_SPAWN_COUNT_INDEX) & SPAWN_COUNT_MASK;
    }

    public static int readExtraKings(RobotController rc) throws GameActionException {
        if (rc == null) {
            return 0;
        }
        return (rc.readSharedArray(RESERVED_SPAWN_COUNT_INDEX) >> 8) & 3;
    }

    public static void writeSpawnCount(RobotController rc, int count) throws GameActionException {
        if (rc == null) {
            return;
        }
        int extras = readExtraKings(rc);
        int low = count < 0 ? 0 : Math.min(SPAWN_COUNT_MASK, count);
        rc.writeSharedArray(RESERVED_SPAWN_COUNT_INDEX, low | (extras << 8));
    }

    public static void writeExtraKings(RobotController rc, int extras) throws GameActionException {
        if (rc == null) {
            return;
        }
        int low = readSpawnCount(rc);
        int e = extras < 0 ? 0 : Math.min(3, extras);
        rc.writeSharedArray(RESERVED_SPAWN_COUNT_INDEX, low | (e << 8));
    }

    // =====================================================================
    //  King location & count
    // =====================================================================

    public static void writeKingLocation(RobotController rc, int x, int y) throws GameActionException {
        if (x < 0 || x > MAX_VALUE || y < 0 || y > MAX_VALUE) {
            return;
        }
        rc.writeSharedArray(KING_X_INDEX, x);
        rc.writeSharedArray(KING_Y_INDEX, y);
    }

    public static void writeKingLocation(RobotController rc, MapLocation loc) throws GameActionException {
        writeKingLocation(rc, loc.x, loc.y);
    }

    public static MapLocation readKingLocation(RobotController rc) throws GameActionException {
        return new MapLocation(rc.readSharedArray(KING_X_INDEX), rc.readSharedArray(KING_Y_INDEX));
    }

    /** Number of kings that are not presumed dead (heartbeat age below DEAD_AGE). */
    public static int readKingCount(RobotController rc) throws GameActionException {
        if (rc == null) {
            return 0;
        }
        return liveKingCount(rc);
    }

    // =====================================================================
    //  Cheese mines
    // =====================================================================

    private static int mineBase(int i) {
        return MINES_START_INDEX + MINE_STRIDE * i;
    }

    public static int getMineCount(RobotController rc) throws GameActionException {
        return rc.readSharedArray(MINE_COUNT_INDEX);
    }

    public static MapLocation readMine(RobotController rc, int i) throws GameActionException {
        if (i < 0 || i >= getMineCount(rc)) {
            return null;
        }
        int base = mineBase(i);
        return new MapLocation(rc.readSharedArray(base), rc.readSharedArray(base + 1));
    }

    public static MapLocation[] readAllMines(RobotController rc) throws GameActionException {
        int count = getMineCount(rc);
        MapLocation[] mines = new MapLocation[count];
        for (int i = 0; i < count; i++) {
            int base = mineBase(i);
            mines[i] = new MapLocation(rc.readSharedArray(base), rc.readSharedArray(base + 1));
        }
        return mines;
    }

    public static int indexOfMine(RobotController rc, int x, int y) throws GameActionException {
        int count = getMineCount(rc);
        for (int i = 0; i < count; i++) {
            int base = mineBase(i);
            if (rc.readSharedArray(base) == x && rc.readSharedArray(base + 1) == y) {
                return i;
            }
        }
        return -1;
    }

    public static int indexOfMine(RobotController rc, MapLocation loc) throws GameActionException {
        return indexOfMine(rc, loc.x, loc.y);
    }

    public static boolean containsMine(RobotController rc, int x, int y) throws GameActionException {
        return indexOfMine(rc, x, y) != -1;
    }

    public static boolean containsMine(RobotController rc, MapLocation loc) throws GameActionException {
        return containsMine(rc, loc.x, loc.y);
    }

    public static boolean addMine(RobotController rc, int x, int y) throws GameActionException {
        if (x < 0 || x > MAX_VALUE || y < 0 || y > MAX_VALUE) {
            return false;
        }
        int count = getMineCount(rc);
        if (count >= MAX_MINES) {
            return false;
        }
        if (indexOfMine(rc, x, y) != -1) {
            return false;
        }
        int base = mineBase(count);
        rc.writeSharedArray(base, x);
        rc.writeSharedArray(base + 1, y);
        rc.writeSharedArray(base + 2, 0);
        rc.writeSharedArray(MINE_COUNT_INDEX, count + 1);
        return true;
    }

    public static boolean addMine(RobotController rc, MapLocation loc) throws GameActionException {
        return addMine(rc, loc.x, loc.y);
    }

    // =====================================================================
    //  Cheese mine visit tracking
    // =====================================================================

    public static int readLastVisited(RobotController rc, int i) throws GameActionException {
        if (i < 0 || i >= getMineCount(rc)) {
            return NEVER_VISITED;
        }
        int stored = rc.readSharedArray(mineBase(i) + 2);
        if (stored == 0) {
            return NEVER_VISITED;
        }
        return (stored - 1) * 2;
    }

    public static int readLastVisited(RobotController rc, MapLocation loc) throws GameActionException {
        return readLastVisited(rc, indexOfMine(rc, loc));
    }

    public static int roundsSinceVisited(RobotController rc, int i) throws GameActionException {
        int last = readLastVisited(rc, i);
        if (last == NEVER_VISITED) {
            return -1;
        }
        return rc.getRoundNum() - last;
    }

    public static boolean markVisited(RobotController rc, int i) throws GameActionException {
        if (i < 0 || i >= getMineCount(rc)) {
            return false;
        }
        rc.writeSharedArray(mineBase(i) + 2, rc.getRoundNum() / 2 + 1);
        return true;
    }

    public static boolean markVisited(RobotController rc, MapLocation loc) throws GameActionException {
        return markVisited(rc, indexOfMine(rc, loc));
    }

    public static int[] getStalestMine(RobotController rc) throws GameActionException {
        int count = getMineCount(rc);
        if (count == 0) {
            return null;
        }
        int stalest = 0;
        int minStored = rc.readSharedArray(mineBase(0) + 2);
        for (int i = 1; i < count && minStored > 0; i++) {
            int stored = rc.readSharedArray(mineBase(i) + 2);
            if (stored < minStored) {
                minStored = stored;
                stalest = i;
            }
        }
        int base = mineBase(stalest);
        return new int[] { stalest, rc.readSharedArray(base), rc.readSharedArray(base + 1) };
    }

    // =====================================================================
    //  Upgrade site (3x3 rat king merge area)
    // =====================================================================

    public static void writeUpgradeSite(RobotController rc, MapLocation s) throws GameActionException {
        writeUpgradeSite(rc, s, FORMATION_REQUESTED, 0);
    }

    public static void writeUpgradeSite(RobotController rc, MapLocation s, int state, int requesterSlot)
            throws GameActionException {
        if (s == null || s.x + 1 > 63 || s.y + 1 > 63) {
            return;
        }
        rc.writeSharedArray(SITE_BASE, (s.x + 1) | ((state & 15) << 6));
        rc.writeSharedArray(SITE_BASE + 1, (s.y + 1) | ((Math.max(requesterSlot, 0) & 7) << 6));
        rc.writeSharedArray(SITE_BASE + 2, Math.min(rc.getRoundNum() / 2 + 1, MAX_VALUE));
    }

    /** Published site, or null if none / older than maxAgeRounds. */
    public static MapLocation readUpgradeSite(RobotController rc, int maxAgeRounds) throws GameActionException {
        int x = rc.readSharedArray(SITE_BASE) & 63;
        if (x == 0) {
            return null;
        }
        int age = rc.getRoundNum() - (rc.readSharedArray(SITE_BASE + 2) - 1) * 2;
        if (age > maxAgeRounds) {
            return null;
        }
        return new MapLocation(x - 1, (rc.readSharedArray(SITE_BASE + 1) & 63) - 1);
    }

    public static int readFormationState(RobotController rc) throws GameActionException {
        return (rc.readSharedArray(SITE_BASE) >> 6) & 15;
    }

    /** Rounds since the site was published, or -1 if none. */
    public static int upgradeSiteAge(RobotController rc) throws GameActionException {
        if ((rc.readSharedArray(SITE_BASE) & 63) == 0) {
            return -1;
        }
        return rc.getRoundNum() - (rc.readSharedArray(SITE_BASE + 2) - 1) * 2;
    }

    public static void clearUpgradeSite(RobotController rc) throws GameActionException {
        rc.writeSharedArray(SITE_BASE, 0);
    }

    // =====================================================================
    //  King registry: heartbeats, slots, mine claims
    // =====================================================================

    private static int kingBase(int slot) {
        return KING_BASE + KING_STRIDE * slot;
    }

    /** Heartbeat age of a slot in rounds; Integer.MAX_VALUE if the slot is empty. */
    public static int slotAge(RobotController rc, int slot) throws GameActionException {
        if (rc == null || slot < 0 || slot >= KING_SLOTS) {
            return Integer.MAX_VALUE;
        }
        int b = kingBase(slot);
        if ((rc.readSharedArray(b + 1) & 63) == 0) {
            return Integer.MAX_VALUE;
        }
        int stamp = rc.readSharedArray(b);
        if (stamp >= HEARTBEAT_EMPTY) {
            return Integer.MAX_VALUE;
        }
        return (rc.getRoundNum() % HEARTBEAT_PERIOD - stamp + HEARTBEAT_PERIOD) % HEARTBEAT_PERIOD;
    }

    public static boolean isSlotLive(RobotController rc, int slot) throws GameActionException {
        return slotAge(rc, slot) < DEAD_AGE;
    }

    public static boolean isSlotSuspect(RobotController rc, int slot) throws GameActionException {
        int age = slotAge(rc, slot);
        return age >= SUSPECT_AGE && age < DEAD_AGE;
    }

    /** Write this round's heartbeat. Do it first in every king turn. */
    public static void writeHeartbeat(RobotController rc, int slot) throws GameActionException {
        if (rc == null || slot < 0 || slot >= KING_SLOTS) {
            return;
        }
        rc.writeSharedArray(kingBase(slot), rc.getRoundNum() % HEARTBEAT_PERIOD);
    }

    /** Rewrite position, claimed mine (index + 1, 0 = none) and owner tag. Call only when they change. */
    public static void writeKingRecord(RobotController rc, int slot, MapLocation loc, int claimedMine, int tag)
            throws GameActionException {
        if (rc == null || slot < 0 || slot >= KING_SLOTS || loc == null) {
            return;
        }
        int b = kingBase(slot);
        rc.writeSharedArray(b + 1, ((loc.x + 1) & 63) | ((claimedMine & 15) << 6));
        rc.writeSharedArray(b + 2, ((loc.y + 1) & 63) | ((tag & 15) << 6));
    }

    public static MapLocation readKingSlotLocation(RobotController rc, int slot) throws GameActionException {
        if (rc == null || slot < 0 || slot >= KING_SLOTS) {
            return null;
        }
        int b = kingBase(slot);
        int x = rc.readSharedArray(b + 1) & 63;
        int y = rc.readSharedArray(b + 2) & 63;
        if (x == 0 || y == 0) {
            return null;
        }
        return new MapLocation(x - 1, y - 1);
    }

    /** Claimed mine as index + 1 (0 = none). */
    public static int readKingClaim(RobotController rc, int slot) throws GameActionException {
        if (rc == null || slot < 0 || slot >= KING_SLOTS) {
            return 0;
        }
        return (rc.readSharedArray(kingBase(slot) + 1) >> 6) & 15;
    }

    public static int readKingTag(RobotController rc, int slot) throws GameActionException {
        if (rc == null || slot < 0 || slot >= KING_SLOTS) {
            return 0;
        }
        return (rc.readSharedArray(kingBase(slot) + 2) >> 6) & 15;
    }

    /** Claim the first empty or dead slot and write the full record. Returns NO_SLOT if all five are live. */
    public static int claimSlot(RobotController rc, MapLocation loc, int claimedMine, int tag)
            throws GameActionException {
        if (rc == null || loc == null) {
            return NO_SLOT;
        }
        for (int slot = 0; slot < KING_SLOTS; slot++) {
            if (slotAge(rc, slot) >= DEAD_AGE) {
                writeKingRecord(rc, slot, loc, claimedMine, tag);
                writeHeartbeat(rc, slot);
                return slot;
            }
        }
        return NO_SLOT;
    }

    /** Mark a dead slot empty (1023 stamp, no position) so its stamp cannot wrap around into "alive". */
    public static void tombstone(RobotController rc, int slot) throws GameActionException {
        if (rc == null || slot < 0 || slot >= KING_SLOTS) {
            return;
        }
        int b = kingBase(slot);
        rc.writeSharedArray(b, HEARTBEAT_EMPTY);
        rc.writeSharedArray(b + 1, 0);
    }

    /** Tombstone every slot that has a position but a heartbeat of DEAD_AGE or more. */
    public static void tombstoneDeadSlots(RobotController rc) throws GameActionException {
        if (rc == null) {
            return;
        }
        for (int slot = 0; slot < KING_SLOTS; slot++) {
            int b = kingBase(slot);
            if ((rc.readSharedArray(b + 1) & 63) != 0 && slotAge(rc, slot) >= DEAD_AGE) {
                tombstone(rc, slot);
            }
        }
    }

    public static int liveKingCount(RobotController rc) throws GameActionException {
        int n = 0;
        for (int slot = 0; slot < KING_SLOTS; slot++) {
            if (isSlotLive(rc, slot)) n++;
        }
        return n;
    }

    /** Lowest-numbered slot that is not presumed dead, or NO_SLOT. */
    public static int lowestLiveSlot(RobotController rc) throws GameActionException {
        for (int slot = 0; slot < KING_SLOTS; slot++) {
            if (isSlotLive(rc, slot)) return slot;
        }
        return NO_SLOT;
    }

    /** Positions of every king not presumed dead. */
    public static MapLocation[] liveKingLocations(RobotController rc) throws GameActionException {
        MapLocation[] temp = new MapLocation[KING_SLOTS];
        int n = 0;
        for (int slot = 0; slot < KING_SLOTS; slot++) {
            if (!isSlotLive(rc, slot)) continue;
            MapLocation l = readKingSlotLocation(rc, slot);
            if (l != null) temp[n++] = l;
        }
        MapLocation[] out = new MapLocation[n];
        System.arraycopy(temp, 0, out, 0, n);
        return out;
    }

    /**
     * The closest king that is not presumed dead. A suspect king (age 3-5) only counts if no
     * healthier king exists, so delivery switches to another king before a death is confirmed.
     */
    public static MapLocation nearestLiveKing(RobotController rc, MapLocation from) throws GameActionException {
        MapLocation best = null;
        long bestKey = Long.MAX_VALUE;
        for (int slot = 0; slot < KING_SLOTS; slot++) {
            int age = slotAge(rc, slot);
            if (age >= DEAD_AGE) continue;
            MapLocation l = readKingSlotLocation(rc, slot);
            if (l == null) continue;
            long key = from.distanceSquaredTo(l) + (age >= SUSPECT_AGE ? 1000000L : 0L);
            if (key < bestKey) {
                bestKey = key;
                best = l;
            }
        }
        return best;
    }

    /** True if a king that is not presumed dead (other than exceptSlot) claims mine number mineIndex. */
    public static boolean isMineClaimed(RobotController rc, int mineIndex, int exceptSlot)
            throws GameActionException {
        for (int slot = 0; slot < KING_SLOTS; slot++) {
            if (slot == exceptSlot || !isSlotLive(rc, slot)) continue;
            if (readKingClaim(rc, slot) == mineIndex + 1) {
                return true;
            }
        }
        return false;
    }

    /** Known mines that no live king has claimed. */
    public static MapLocation[] unclaimedMines(RobotController rc, int exceptSlot) throws GameActionException {
        int count = getMineCount(rc);
        MapLocation[] temp = new MapLocation[count];
        int n = 0;
        for (int i = 0; i < count; i++) {
            if (!isMineClaimed(rc, i, exceptSlot)) {
                temp[n++] = readMine(rc, i);
            }
        }
        MapLocation[] out = new MapLocation[n];
        System.arraycopy(temp, 0, out, 0, n);
        return out;
    }
}
