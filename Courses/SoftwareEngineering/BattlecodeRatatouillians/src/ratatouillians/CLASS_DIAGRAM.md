# Ratatouillians class diagram: module view guide

This is the guide to the module view of the bot, laid out the way Sethi, *Software Engineering*, section 6.5 describes a view guide: a primary diagram with a legend, an element catalog, and notes. The system overview (problem, context diagram, list of views) is in [`Solution_Overview.md`](Solution_Overview.md).

## 1. Primary diagram

There is no class inheritance in `ratatouillians`. `RobotPlayer` is the engine entry point, `RatKing` is the only helper that gets constructed (one per robot), and everything else is a static library. The libraries are grouped by job; each group below is one or more packages, and the classes inside it are listed in the box. `RatKingTurn` and `KingTrapPlacement` exist in the `king` package but are not on the live turn path.

```mermaid
classDiagram
    direction TB

    class RobotPlayer {
      +run(rc)
      +runRatKing(rc, ratKing)
    }
    class RatKing {
      +beginTurn()
      +spawnBabyRat(rc)
      +tryBiteEnemy(rc, target)
      +placeRatTrap(rc, loc)
      +placeCatTrap(rc, loc)
    }
    class BabyRat {
      +run(rc)
      +moveToward(rc, target)
    }

    class agg_attack {
      <<package>>
      EnemyTracker
      AggFight
      FightTiles
      FightStance
      FightBite
      FightTrap
      FightBudget
      CatHunt
      KingStand
      ArmySpawn
    }
    class KingDefence {
      <<packages>>
      ThreatLib
      KingDefenseLib
      KingGuard
      KingSpawnLib
      KingShieldLib
      KingEvasionLib
      KingMotionLib
      KingPolicy
    }
    class BabyJobs {
      <<packages>>
      BabyRatCollect
      BabyRatExplore
      CatAvoid
      CatFighter
      BabyRatTraps
      BabyRatUpgrade
      BabyRatHunter
      RatThrow
      DigDirt
    }
    class starvation_fix {
      <<package>>
      UpkeepBudget
      SpawnCap
      KingCountRule
      MineSpotter
    }
    class pathfinding {
      <<package>>
      Nav
      BugNav
      LocalBfs
      MapMemory
    }
    class team {
      <<package>>
      SharedArrayLib
      SqueakLib
      DirtLib
      BotLog
    }

    RobotPlayer --> RatKing : creates
    RobotPlayer --> BabyRat : baby rat turns
    RobotPlayer ..> KingDefence : king turn
    RobotPlayer ..> agg_attack : king bite and trap

    BabyRat ..> agg_attack : fights first
    BabyRat ..> KingDefence : then guards the king
    BabyRat ..> BabyJobs : then does its job

    agg_attack ..> starvation_fix : may cheese be spent
    KingDefence ..> starvation_fix : may a rat or king be added
    BabyJobs ..> starvation_fix
    BabyJobs ..> pathfinding : movement
    agg_attack ..> team
    KingDefence ..> team
    BabyJobs ..> team
```

A landscape picture of the same diagram, used on the slides, is [`CLASS_DIAGRAM.png`](CLASS_DIAGRAM.png) (source [`CLASS_DIAGRAM.dot`](CLASS_DIAGRAM.dot)).

### Legend

- **Box with methods** (`RobotPlayer`, `RatKing`, `BabyRat`): a class, with its public methods.
- **Box marked `<<package>>` or `<<packages>>`**: a group of static library classes; the names inside are the main classes of the group.
- **Arrow**: the class or group at the tail calls into, or depends on, the one at the head. The label says what for.
- **Solid arrow** (`creates`, `baby rat turns`): a direct call to a class. **Dotted arrow**: calls into a package of static libraries. In the PNG every arrow is drawn solid and means the same thing.
- No arrow means inheritance; the bot has none.

### In plain words

The engine starts every robot in `RobotPlayer`. A king runs its turn in `RobotPlayer.runRatKing`, using the king defence libraries and the king's own bite and trap from `agg_attack`. A baby rat runs `BabyRat.run`: it fights first, then guards the king if called, then does its job. Every group that spends cheese asks `starvation_fix` first, every group that moves a baby rat uses `pathfinding`, and every group shares information through `team`.

## 2. Element catalog

| Element | Purpose and services | Relationships | Key decisions (what not to change) |
|---|---|---|---|
| `RobotPlayer` | Engine entry point. Builds one `RatKing` helper, loops forever, sends kings to `runRatKing` and baby rats to `BabyRat.run`. Runs the king's turn. | Calls `RatKing`, `BabyRat`, KingDefence, `agg_attack`. | The king's step order: rate threat, kill-bite, spawn, defend, move, bite, publish. A kill-bite comes before spawning. |
| `RatKing` (`king`) | The king's actions: start of turn, spawn a baby rat, bite, place rat and cat traps. | Created by `RobotPlayer`; spends through `starvation_fix`. | The only object that is constructed; everything else stays static to save bytecodes. |
| `BabyRat` (`baby_rat`) | A baby rat's turn. Picks the job from the spawn number and runs the steps in a fixed order, stopping at the first one that uses the turn. | Calls `agg_attack`, KingDefence (`KingGuard`), BabyJobs. | Step order: escape, crown, dodge, fight, guard, hunt cats, job. Defers the job when fewer than 14,000 bytecodes are left. |
| `agg_attack` | Fighting enemy rats and kings: enemy memory, press or back-off stance, tile scoring, bite target and cheese, traps on the approach, cat hunting, the king's own bite and trap, army size. | Used by `BabyRat` and `RobotPlayer`; asks `starvation_fix` before boosting a bite; reads the focus target from `team`. | Lists capped at six enemies and six allies, nine tiles; each step gated on bytecodes left by `FightBudget`. |
| KingDefence (`rat_king_defense`, `king`) | Keeping the king alive: threat rating, bites, spawning, dirt shields, digging out, evasion, movement, recalling rats (`KingGuard`), deciding when a new king may form (`KingPolicy`). | Used by `RobotPlayer` and `BabyRat`; asks `starvation_fix`; writes positions and focus target through `team`. | The king flees from cats only; against enemy rats it holds and bites. Spawning always goes through `KingSpawnLib` and `SpawnCap`. |
| BabyJobs: cheese (`cheese`) | Exploring for mines and collecting and delivering cheese to the nearest king. | Called by `BabyRat`; moves with `pathfinding`; reports mines through `team`. | Collectors are assigned a mine and deliver to the nearest king. |
| BabyJobs: cats (`cats`) | Avoiding cats, the two cat fighters, cat traps and dirt between a rat and a cat. | Called by `BabyRat`; spends through `starvation_fix`; places dirt through `team` (`DirtLib`). | Collectors avoid cats; only fighters and hunters attack them. |
| BabyJobs: new kings (`upgrade`) | Forming a new king from seven rats on a 3x3 site next to an existing king. | Called by `BabyRat`; `KingPolicy` decides when; site published through `team`. | Every rat answers a formation call; a new king needs `UpkeepBudget.canAddKing`. |
| BabyJobs: enemy king (`enemy_king`) | Guessing where the enemy king is, hunting it, ringing it with rat traps. | Called by `BabyRat`; moves with `pathfinding`; `CheeseGuard` sends hunters to collect when the bank is short. | Visits the three symmetry guesses in turn. |
| BabyJobs: rat throwing (`rat_throw`) | Picking up an adjacent enemy rat and throwing it, or throwing our own rat into a cat. | Called by `BabyRat`; spends through `starvation_fix` when feeding a thrown rat. | Only once the teams are no longer cooperating; feeding a cat only near our king or with enough rats around it. |
| BabyJobs: digging (`dig_dirt`) | Digging dirt that blocks a rat's path, or digging out of a dirt prison. | Called by `BabyRat`, `BabyRatExplore` and `RobotPlayer`; spends through `starvation_fix`. | Dig as soon as a rat is blocked, on the side with the fewest enemies. |
| `starvation_fix` | The cheese rules: how much food the kings still need, the four spending classes, the rat cap, how many kings the mines support, mine reports. | Asked by every group that spends cheese. | Every purchase must go through `UpkeepBudget`; this is what keeps our own spending from starving the kings. |
| `pathfinding` | Movement for baby rats: local breadth-first search, bug-navigation fallback, per-rat map memory. | Used by BabyJobs and `BabyRat.moveToward`. | The search is bounded so it fits in the bytecode limit. |
| `team` | Information shared between robots: the shared array layout, squeaks, dirt helpers, cheese guard, logging. | Used by every group. | Only kings write the shared array; the slot layout is read by every robot, so moving a slot means changing every reader. |

## 3. Notes: how a turn runs

- The engine calls `RobotPlayer.run`, which builds one `RatKing` helper and loops.
- **Kings** go to `RobotPlayer.runRatKing` (not `RatKingTurn`): rate the threat, bite to kill (`KingStand`), spawn (`SpawnCap`, `ArmySpawn`, `KingSpawnLib`), shield and trap (`KingShieldLib`), move (`KingEvasionLib`, `KingMotionLib`), bite or trap the approach, publish position and focus target (`SharedArrayLib`).
- **Baby rats** go to `BabyRat.run`. Every rat, whatever its job, stops at the first step that uses its turn:
  1. fight enemy rats and kings (`EnemyTracker`, then `AggFight`);
  2. go back to a king that is calling for help (`KingGuard`), or attack a cat (`CatHunt`, `CatFighter`);
  3. its job: form a king (`BabyRatUpgrade`), explore for mines (`BabyRatExplore`), hunt the enemy king (`BabyRatHunter`), and otherwise collect and deliver cheese (`BabyRatCollect`).

The full step lists for both unit types are in section 5 of [`Solution_Overview.md`](Solution_Overview.md).
