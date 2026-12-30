# Units — Baby Rat & Rat King

Reference: [Battlecode 2026 specs v1.2.6](https://releases.battlecode.org/specs/battlecode26/1.2.6/specs.pdf) (Uneasy Alliances).

**Attributes** = what the unit *is* (size, limits, numbers). **Functions** = what it can *do* in the game.

---

## Baby Rat

### Attributes

1. **Footprint (1 tile):** The baby rat occupies exactly **one grid square** on the map. That square is blocked to other robots (except when ratnapping puts two rats on the same tile).

2. **Spawn source (rat king):** Baby rats enter the game only when a **rat king spawns** them on a tile next to the king—not as a separate unit type at map setup (your team starts with a king, not a pile of babies).

3. **Health (100 HP):** Starting hit points. At **0 HP** the robot is removed from the game.

4. **Forward movement cooldown (10):** After moving **one step in the direction the rat is facing**, this cooldown increases by 10. You can move again only when movement cooldown is **&lt; 10** (after the per-round decay below).

5. **Strafe movement cooldown (18):** Same idea as forward movement, but for stepping to any of the **seven directions that are not forward** (sideways/backward relative to facing). Strafing is **slower** than moving forward.

6. **Turning cooldown (10):** After changing facing to one of the eight compass directions, this cooldown increases by 10. You can turn again when turning cooldown is **&lt; 10**.

7. **Vision arc (90°):** The rat only sees in a **quarter-circle wedge in front** of it, centered on its facing direction. It cannot see behind itself or outside that wedge.

8. **Vision range (√20):** Within that wedge, the rat can sense tiles and robots only out to **Euclidean distance √20** from its location (walls, dirt, cheese, trap centers, cheese-mine centers, other robots, etc.).

9. **Facing (8 directions):** N, NE, E, SE, S, SW, W, NW. Facing sets the center of the vision wedge. **At game start**, every unit on the map faces **toward the map center**.

10. **Robot ID (≥ 10,000):** Each robot gets a **unique random ID** used by the engine (e.g. in squeak messages). IDs are not shared between robots.

11. **Bytecode limit (17,500 / turn):** Cap on computation per turn. If your code uses more, the turn **pauses** and continues on the next turn (use `Clock.yield()` to end cleanly).

12. **Cooldown decay (10 per round):** At the **start of each round**, movement, turning, and **action** cooldowns all decrease by **10**.

13. **Action threshold (&lt; 10):** Movement, turning, and **actions** (bite, spawn, traps, dirt, ratnap, etc.—**not** sensing or squeaking) are only allowed when that category’s cooldown is **strictly less than 10**.

14. **Cheese storage (raw / local):** Cheese picked up by a baby rat is **raw cheese** on that rat until delivered to a king. When the rat spends cheese, **raw is spent first**, then the team’s **global** pool.

15. **Raw-cheese slowdown (multiplier 0.01 × carried):** More raw cheese on the rat **multiplies** movement and action cooldown costs by `0.01 × (amount carried)`—heavier loads mean longer waits between moves/actions.

16. **Death drop:** If the baby rat dies, any **raw cheese** it was carrying is **dropped on its tile** (not automatically added to global cheese).

17. **Ratnap capacity (1):** A baby rat may have **at most one** other baby rat carried at a time.

18. **Ratnap range (&lt; 2):** A valid ratnap target must be **adjacent**, **visible**, and within ratnap distance **&lt; 2** (see spec diagram). The target must also meet one of: facing away from you, lower HP, or on your team.

19. **Dirt interaction reach (0.5 + √2 from center):** Dirt dig/place only works on **adjacent** tiles the rat can **see**; for a one-tile rat this works out to tiles within **0.5 + √2** of its center (spec’s effective reach).

20. **Shared array access (read only):** Team has **64** shared integers (each **0–1023**). Baby rats may **read** any slot; **only rat kings** may write.

21. **Squeak hear radius (√16):** A squeak is received by **allied rats and cats** within **√16** distance of the squeaker. The squeaker **does not** receive its own squeak.

22. **Squeak rate (1 / turn) and lifetime (5 rounds):** At most **one squeak per turn**; each squeak stays readable for **5 rounds** (message includes content, sender ID, location, round).

23. **Rat-king formation stats (center baby rat):** To become a new king: **7+** allied baby rats in a **3×3** around the center rat, valid terrain (no impassable tiles, no overlap with existing kings/cats), **50 cheese** cost, resulting king HP = **sum of rats in the formation (max 600)**, team **≤ 5** kings total, and after **round 1200** no new kings if the team already has **≥ 2** living kings.

### Functions

1. Move (8 neighboring tiles, when movement cooldown allows).
2. Turn facing direction (when turning cooldown allows).
3. Sense map features and robots within the vision cone.
4. Read the shared array.
5. Squeak (message content + sender ID + location + round).
6. Pick up adjacent cheese (stored as raw cheese).
7. Transfer raw cheese to a rat king (adds to global cheese pool).
8. Bite enemies — base 10 damage; optional cheese spend for +ceil(√X) damage.
9. Ratnap, drop, and throw other baby rats (ratnap/drop action cooldown +20 each; throw +20; throw flight 2 tiles/turn for 4 turns).
10. Place rat traps (20 cheese, 15 action cooldown; team max 25 active).
11. Place cat traps (10 cheese, 10 action cooldown; team max 10; cooperation / backstab window rules).
12. Remove adjacent allied traps (no extra cooldown).
13. Dig dirt (5 cheese, 25 action cooldown) and place dirt (25 action cooldown, no cheese).
14. Form a rat king from a valid 3×3 cluster (center rat).

---

## Rat King

### Attributes

1. **Footprint (3×3 tiles):** The rat king is one robot that **covers nine squares** in a solid 3-wide × 3-tall block. The whole block moves and turns together. **Cats cannot move onto** king tiles; cats can still **scratch** a king. Other robots cannot occupy those tiles unless ratnapping rules apply (kings do not ratnap).

   ```
   [K][K][K]
   [K][C][K]   C = center (used for distances like vision and dirt reach)
   [K][K][K]
   ```

2. **Health (500 HP start; up to 600 when upgraded):** The **starting king** has 500 HP. A king **formed from baby rats** gets HP equal to the **sum of those rats’ HP**, **capped at 600**.

3. **Movement cooldown (40):** Moving the entire 3×3 body **one step** (any of the 8 directions) adds **40** to movement cooldown. Again, movement is allowed only when movement cooldown **&lt; 10** after decay.

4. **Turning cooldown (10):** Same rule as baby rats: change facing when turning cooldown **&lt; 10**.

5. **Vision arc (360°):** The king sees **all directions** around it—not a forward-only wedge.

6. **Vision range (√25 from center):** From the **center** of the 3×3, the king can sense out to distance **√25**. You can detect a large enemy by sensing **any** tile that robot occupies.

7. **Facing (8 directions):** Same eight directions as other robots. Vision is omnidirectional, but facing still matters for mechanics like bite direction and spawned babies copying the king’s facing.

8. **Robot ID (≥ 10,000):** Same as all robots—unique random ID per instance.

9. **Bytecode limit (20,000 / turn):** Higher computation cap per turn than baby rats (17,500).

10. **Cooldown decay (10 / round) and action threshold (&lt; 10):** Same global cooldown rules as other robots.

11. **Cheese upkeep (2 global cheese / king / round):** At **end of each round**, each king tries to eat **2** cheese from the **global** pool. Kings consume in **order they were created**.

12. **Cheese starvation (10 HP / round):** If the team cannot pay a king’s upkeep, that king **loses 10 HP** and **eats no cheese** that round.

13. **Cheese storage (global only):** Kings do **not** carry raw cheese. Cheese on tiles under the king goes **straight into global cheese** when collected.

14. **Cheese collection range (occupied tiles only):** Unlike baby rats (adjacent pickup), a king only collects cheese on squares **its 3×3 body is standing on**.

15. **Dirt interaction reach (3/2 + √2 from center):** Dig/place dirt on **adjacent, visible** tiles; because the body is large, effective reach from center is **3/2 + √2** (farther than a baby rat’s 0.5 + √2).

16. **Team king count (1 start, max 5):** Each team begins with **one** rat king and may have at most **five** living kings at once.

17. **Shared array access (read + write):** Only rat kings can **write** the 64 team slots; they can also read them.

18. **Squeak hear radius (√16), rate (1/turn), lifetime (5 rounds):** Same squeak properties as baby rats.

19. **Loss condition:** If **every** rat king on a team dies, that team **loses immediately** (even if baby rats remain).

### Functions

1. Move the 3×3 body (when movement cooldown allows).
2. Turn facing direction (when turning cooldown allows).
3. Sense in all directions within vision range (any tile of a multi-tile robot counts).
4. Read and write the shared array.
5. Squeak.
6. Pick up cheese on occupied tiles (goes to global cheese).
7. Bite enemies — same damage rules as baby rats.
8. Dig dirt and place dirt (same costs/cooldowns as baby rats; wider reach than baby rats).
9. Place rat traps and cat traps; remove adjacent allied traps (same rules as baby rats).
10. Spawn baby rats on adjacent empty tiles (base 10 cheese + 10 per 4 baby rats alive; 10 action cooldown; child inherits king’s facing).

### Baby-rat-only (not rat king)

1. Ratnap, carry, drop, or throw other baby rats.
2. Hold raw cheese or raw-cheese slowdown.
3. Initiate rat-king formation (done by a baby rat at the center of the 3×3 cluster).
