# Ratatouillians: solution overview

Battlecode 2026 bot, package `ratatouillians` (Java, engine 1.2.4). This document follows the architecture description outline in Sethi, *Software Engineering*, section 6.5: sections 1 to 3 are the system overview (introduction, context diagram, views), and sections 4 to 13 explain each part of the bot. The guide to the module view, with the class diagram and the element catalog, is [`CLASS_DIAGRAM.md`](CLASS_DIAGRAM.md).

## 1. Introduction

### Problem

A team starts with one rat king and 2,500 cheese. The king eats 2 cheese every round for up to 2,000 rounds and dies when the bank is empty, so a team that only spends loses by starvation. Around that sit three ways to lose or win earlier: enemy rats killing the king, cats killing the king, and our rats killing theirs. Our job is a bot that keeps its kings alive to the end while collecting cheese and fighting.

### Challenges

- **Starvation.** Every purchase (a rat, a trap, a boosted bite, a new king) spends cheese the kings need to eat later, and every extra king doubles or triples the upkeep.
- **Bytecode limit.** A robot that runs out of bytecodes loses the rest of its turn, so a slow step can leave a rat standing still next to an enemy.
- **No shared memory.** Each robot runs its own copy of the code. Robots only learn from each other through a 64-slot shared array, which only kings can write, and through short-range squeaks.
- **Limited vision.** A rat sees a 90-degree cone, so an enemy behind it is invisible.
- **Unknown maps.** Mines, walls and dirt differ per map. Maps are symmetric, but the bot has to guess which of three symmetries is used.
- **Two kinds of enemy.** Cats attack any rat and are not on either team; enemy rats and their king fight back and can pick up and throw our rats.

### Design rationale

The design has four fixed priorities, in this order:

1. **The king never starves because of our own spending.** Every purchase is checked against the food the kings still have to eat (section 6).
2. **No robot overruns its bytecode limit.** Expensive steps are skipped, not cut off half way (section 9).
3. **Rats reach cheese.** Pathfinding finds a route to a mine, and a rat that is blocked digs through the dirt in its way (section 13).
4. **Within those limits, fight:** defend our king, kill enemy rats, damage cats and the enemy king (section 7).

The code is a set of small static libraries rather than a class hierarchy, because static calls on preallocated arrays are the cheapest thing to run under the bytecode limit and small libraries can each be unit-tested on their own (section 4).

### What not to change

- **Every purchase goes through `UpkeepBudget`** (directly or through `SpawnCap`, `KingSpawnLib`, `FightBudget`). A new feature that spends cheese without asking it can starve the kings.
- **Per-turn lists stay capped and preallocated**, and heavy steps stay behind a bytecode check (`FightBudget`, `BabyRat.deferForBudget`, `KingTurnBudget`). Unbounded loops bring back the bytecode overruns of earlier sprints.
- **Only kings write the shared array**, and the slot layout in `SharedArrayLib` is shared by every robot. Moving a slot means changing every reader at the same time.
- **The baby rat's step order** (escape, crown, dodge, fight, guard, hunt, job) decides who acts first in a fight. Moving the job before the fight lets enemies bite our rats from behind.

## 2. Context diagram

![Context diagram](CONTEXT_DIAGRAM.png)

The dashed box is the boundary of our code. Each arrow is a flow of data or actions, labelled with what flows. The dashed arrow is a squeak, which only robots close by can hear. Source: [`CONTEXT_DIAGRAM.dot`](CONTEXT_DIAGRAM.dot).

- **Battlecode engine.** Calls `RobotPlayer.run` once per robot, gives each robot one turn per round with a bytecode limit, and is the only way to sense or act (`RobotController`: sense, move, bite, dig, spawn, place traps).
- **Shared array and squeaks.** The only channel between our robots. Kings write positions, heartbeats, the mine list, the formation site and the focus target; every rat reads them each turn. Baby rats squeak mines and cats to a nearby king.
- **Map.** Cheese mines to collect from, walls to path around, dirt to dig through or place.
- **Cats.** Neutral units that attack any rat. Our rats avoid, bite or trap them.
- **Enemy team.** Enemy rats and their king, which our rats fight, throw and hunt, and which our king bites and traps.

## 3. Views

| View | Shows | Where |
|---|---|---|
| Context view | The bot, the engine and everything it interacts with | Section 2 |
| Module view (class diagram) | `RobotPlayer`, `RatKing`, `BabyRat` and the library packages, with what calls what and an element catalog | [`CLASS_DIAGRAM.md`](CLASS_DIAGRAM.md) |
| Turn view | The order of steps in a king's turn and a baby rat's turn | Section 5 |

## 4. Structure

There is no inheritance. `RobotPlayer.run` is the entry point; it sends kings to `RobotPlayer.runRatKing` and baby rats to `BabyRat.run`. Everything else is a static library grouped into packages by job (`cheese`, `cats`, `upgrade`, `agg_attack`, `rat_king_defense`, `starvation_fix`, `pathfinding`, `team`, ...). Each robot runs its own copy of the code, so static fields are per-robot memory; robots share information only through the 64-slot shared array (`SharedArrayLib`) and squeaks (`SqueakLib`).

This layout was chosen for two reasons: static calls on preallocated arrays are the cheapest thing to run under the bytecode limit, and small single-purpose libraries can each be unit-tested against a fake `RobotController` (`test/ratatouillians/support/FakeRC`).

## 5. The two unit types

### Rat king (`RobotPlayer.runRatKing`)

Each turn the king:

1. senses, merges the cats it remembers or was told about, and rates the threat (`ThreatLib`);
2. bites first if the bite kills an enemy rat (`KingStand.killBite`), since a dead attacker is worth more than a new defender;
3. spawns a baby rat when the schedule, the rat cap and the cheese rules allow (`SpawnCap`, `ArmySpawn`, `KingSpawnLib`);
4. defends itself: dirt shields and rat traps in the lanes rats are thrown along (`KingShieldLib`), a cat trap against a cat in sight, digging out when walled in (`KingDigLib`);
5. moves: away from cats, towards its mine, and holds its ground against enemy rats so it can keep biting (`KingEvasionLib`, `KingMotionLib`);
6. bites the best enemy in reach (`KingDefenseLib`), or traps the tile the nearest enemy rat is about to step on (`KingStand.trapApproach`);
7. publishes its position, a heartbeat and, when attacked, a focus target that calls the baby rats back (`SharedArrayLib`).

### Baby rat (`BabyRat.run`)

A rat's job comes from its spawn number: the first 3 are mine explorers, the next 2 cat fighters, the next 8 enemy-king hunters, and the rest collectors. Whatever its job, every rat goes through the same steps each turn and stops at the first one that uses the turn:

1. dig itself out of a dirt prison; cat trap or dirt between itself and a nearby cat; throw or feed a carried rat; report mines;
2. crown itself if it is the centre of a finished king formation;
3. dodge a cat, unless that cat is on our king;
4. fight enemy rats and kings (`AggFight`);
5. go to a king that is calling for help and bite its attackers (`KingGuard`);
6. hunt a cat, or rescue the king from one (`CatHunt`);
7. its job: king formation, exploring, cat fighting, king hunting; and otherwise collect cheese and deliver it to the king (`BabyRatCollect`).

## 6. Cheese: the starvation rule

`UpkeepBudget` computes, at any moment, the cheese the living kings still have to eat: `2 x kings x rounds left`. Every purchase belongs to one of four classes, each of which must leave a number of rounds of food in the bank:

| Purchase | Must leave | Used for |
|---|---|---|
| `canSpend` | food for every round left | boosted bites, feeding thrown rats, the shield and enemy-king rat traps, a baby rat's cat trap |
| `canSpendOnEssentials` | 500 rounds | worker rats, digging, a rat trap in front of an approaching enemy, the king's cat trap |
| `canSpendOnCrew` | 100 rounds | replacing the last few rats, a killing bite by the king, a cat trap when rescuing the king |
| `canAddKing` | all rounds left for one more king as well | forming a new king |

A team that earns nothing therefore stops buying long before the bank is empty. The rule cannot make cheese; it guarantees that our own purchases are never the reason a king starves.

## 7. Fighting: the `agg_attack` package

Until this sprint only the eight king hunters looked for a fight; other rats walked past enemy rats or were bitten from behind. We studied how a stronger reference bot (`uravt`) behaves in matches and rebuilt that behaviour in our own structure, with our own cheese and bytecode rules around it. No code was copied.

**Enemy rats.** `EnemyTracker` keeps each rat's picture of the fight: the six nearest enemies and allies, with a three-round memory, because a rat only sees a 90-degree cone and an enemy it has just turned away from is still next to it. `FightStance` decides from the numbers whether to press (two more allies than enemies), back off (two fewer) or stay neutral. `FightTiles` then scores the rat's own tile and the eight around it: first by safety (the worst outcome is being picked up and thrown by a healthier enemy that is looking at the rat), then by reach (can it bite, kill or pick up from there). `FightBite` picks the target (the king's focus target, then a carrier, then the weakest) and decides how much cheese to put behind the bite: only where it changes who is healthier, or makes the bite a kill. `AggFight` runs these in order: bite, step, turn to keep the enemy in view, bite again if the step made it possible, otherwise trap the tile an approaching enemy must cross (`FightTrap`).

**Defending the king.** A king that is attacked publishes a focus target. Rats within recall range drop their job and come back (`KingGuard`). A rat already near the king fights differently: it is always bold, bites the king's target first, and takes a tile it can bite from before a tile that is safe, since every round an attacker is left alone costs the king 10 health. The king buys a defender straight away when its defenders do not outnumber the attackers by four (`ArmySpawn.distressAllows`), and the army is kept at 16 rats (12 in the opening of a small map) instead of 8 (`ArmySpawn.allows`), because numbers decide the stance.

**Cats.** Collectors still avoid cats (`CatAvoid`). The two fighter rats attack them from the start (`CatFighter`). Other rats hunt a cat hit-and-run when the bank already holds all the food the kings need (`CatHunt`): they stay out of the cat's sight and path, touch it only when the bite is ready, and lay a cat trap in front of it. A cat within six tiles of our king is charged by every rat near the king regardless of the bank, and a rat holding dirt drops it in the cat's way.

**Enemy king.** The hunters go to the enemy king's guessed position (`EnemyKingGuess`), bite it, and ring it with rat traps (`BabyRatKingTraps`, `KingTrapRing`).

## 8. More kings

A new king is formed by baby rats gathering on a 3x3 site (`BabyRatUpgrade`, `BabyRatUpgradeFormation`, `UpgradeSite`). `KingPolicy` decides when:

- **Kings two and three (the opening kings)** are always formed, from the starting cheese, as soon as the bank holds 150 rounds of food for every king including the new one. The sprint requires three kings alive at once, so these two do not wait for mines. While the third is still to be formed the kings keep the team at 16 rats (`KingPolicy.openingSpawnAllows`), because each formation uses up seven.
- **Kings four and five** need two known mines per king (`KingCountRule`) and a bank that holds the food for every king until the last round (`UpkeepBudget.canAddKing`), and must be started by round 1000.

The site is picked right next to an existing king, where the rats spawn and the ground is known to be open. Every baby rat answers the call, whatever its job, and walks past cats on the way. The cost of the opening kings is food: three kings eat 6 cheese a round, so the team has to collect more than before to avoid running out.

## 9. Bytecode safety

- Every per-turn list is capped and preallocated (`EnemyTracker`: six enemies, six allies; `FightTiles`: nine tiles), so the worst case is known.
- `FightBudget` gates each fighting step on the bytecodes left: full tile scoring needs 8,000, a bite and a turn 2,000, the cat tile scoring 3,000. With less, the step is skipped.
- A baby rat with fewer than 14,000 bytecodes left after fighting defers its job to the next turn (`BabyRat.deferForBudget`); the king uses `KingTurnBudget` the same way for its heavy defensive steps.
- Pathfinding is a bounded local search with a bug-navigation fallback (`pathfinding`).

## 10. Sprint requirements

| Requirement | Where it is met |
|---|---|
| Use both unit types | `RobotPlayer.runRatKing` (rat king), `BabyRat.run` (baby rat) |
| Rats collect and deliver cheese | `BabyRatCollect`, `BabyRatExplore` (mines), `MineSpotter` |
| Rats bite cats | `CatFighter`, `CatHunt`; the king through `KingDefenseLib` |
| Place rat traps | `FightTrap`, `KingShieldLib`, `KingStand`, `BabyRatKingTraps` |
| Place cat traps | `BabyRatTraps`, `CatHunt`, the king's own trap in `RobotPlayer` |
| Place dirt | `BabyRatTraps` (between rat and cat), `CatHunt` (rescue), `KingShieldLib` (shields), through `DirtLib` |
| Form new rat kings, three alive at once | `BabyRatUpgrade`, `BabyRatUpgradeFormation`, `KingPolicy`: two opening kings are always formed, see section 8 |
| More unit tests, line coverage above 70% | 1,150 tests; see section 11 |
| Class diagram and solution overview | `CLASS_DIAGRAM.md`, this document |

## 11. Quality gates

Both gates are part of the Gradle build and fail it when missed.

| Gate | Limit | Result |
|---|---|---|
| Unit tests (`gradlew test`) | all pass | 1,150 of 1,150 |
| Cyclomatic complexity (PMD, `gradlew pmdMain`) | every method below 10 | 0 violations |
| Instruction coverage (JaCoCo), whole bot | at least 90% | 97.7% |
| Branch coverage, whole bot | at least 90% | 91.2% |
| Instruction coverage, every class | at least 90% | all classes pass |
| Line coverage (sprint goal: above 70%) | | 96.8% |

Tests run against a fake `RobotController` (`FakeRC`, a dynamic proxy that returns scripted values and records calls), so each library is tested without the engine. The `agg_attack` tests are in `test/ratatouillians/agg_attack/`.

## 12. Known limits

- Three kings alive at once was recorded on `DefaultMedium` against `examplefuncsplayer` (new kings crowned in rounds 32 and 489). It still needs open ground next to a king and enough quiet rounds to gather seven rats twice; on `DefaultLarge` the match was won before a new king was formed.
- Three kings eat 6 cheese a round. The cheese rule still keeps our other purchases from starving them, but the opening kings are formed on 150 rounds of food, so a team that collects too little now runs out sooner than it did with one king.
- Against the strongest reference bot we tested (`finalsbot`) the bot still loses most maps; the fighting code narrows the gap but does not close it.

## 13. Other parts of the bot

Sections 6 to 8 describe the largest changes of this sprint. Pathfinding, dig-when-blocked and rat throwing were also added this sprint; the rest was built in earlier sprints and is still in use.

- **Finding cheese.** Three explorers search for mines. Every other rat except the king hunters also reports a mine it walks past (`MineSpotter`): it goes to the king and squeaks it, because only a king can write the shared mine list. Maps are symmetric, so an explorer also checks the spot where a known mine's mirror image should be (`MirrorMines`). Collectors are assigned a mine and deliver to the nearest king.
- **Finding the enemy king.** The enemy king starts at the mirror image of ours; the map has one of three symmetries, so the hunters visit up to three guesses in turn (`EnemyKingGuess`). While the bank is short of the kings' food the hunters collect instead (`CheeseGuard`).
- **Throwing rats** (`rat_throw`, this sprint). Once the teams are no longer cooperating, a rat picks up an adjacent enemy rat, which cannot act while carried, and throws it where it does the most damage (`ThrowScan`, `ThrowScore`). A rat may also throw one of our own rats into a cat, which stops the cat for two turns; this is only done when a cat is close to our king or enough of our rats are next to the cat to use those turns (`FeedPolicy`).
- **Digging** (`DigDirt`, this sprint). A rat digs dirt that is in its way, and a rat that cannot move digs out on the side with the fewest enemies.
- **Communication.** The shared array holds a record for each of up to five kings (position, heartbeat, claimed mine), the mine list, the published formation site, the king's alarm and focus target, and the spawn counters (`SharedArrayLib`). Squeaks carry mine reports, cat positions, formation sites and sentry warnings (`SqueakLib`).
- **Movement** (`pathfinding`, this sprint). A local breadth-first search with a bug-navigation fallback and a per-rat memory of the map.
