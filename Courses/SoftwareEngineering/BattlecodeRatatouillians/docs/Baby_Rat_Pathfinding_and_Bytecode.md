# Baby Rat Pathfinding, Traffic, and Bytecode Changes

This document records the baby-rat navigation and bytecode work implemented from
the pathfinding specification, the observed congestion behavior, and the later
bytecode-budget reports.

## Pathfinding architecture

The navigation implementation is in `src/ratatouillians/pathfinding/`:

- `Nav` is the entry point used by baby-rat movement callers. It selects goals,
  builds local masks, plans steps, and falls back when bytecode is scarce.
- `MapMemory` remembers walls and dirt in fixed-size row bitsets. It infers
  walls using the remaining 180-degree, horizontal-flip, and vertical-flip map
  symmetry hypotheses. Unknown tiles are treated as passable.
- `LocalBfs` performs bit-parallel, eight-direction flood fills in a 15-by-15
  window around the rat.
- `Overlay` adds sensed unit occupancy and cat danger to the planner's masks.
- `BugNav` supplies a bounded wall-following fallback when local planning cannot
  make progress.

Baby-rat travel, mine-return, collector, fighter, and hunter movement use the
navigation entry point where applicable. Existing target selection remains in
the callers; navigation receives a target rather than choosing one.

## Traffic handling and congestion escape

Units are treated as temporary obstacles. The planner first searches with
occupancy blocked, then retries while allowing paths through units. It tracks
repeated blockers, can temporarily mark a persistent blocking tile, uses robot
IDs to decide who yields, and extends its route lookahead for a yielding rat.
These rules also support retreat in narrow corridors.

The original policy could still leave a dense group stalled: traffic decisions
are local to each rat, there is no shared movement-intent reservation, and the
path-following fallback only considers a small set of goal-directed BFS layers.
In particular, the low-budget branch previously tried only the direct step.
When that step was occupied, a rat could repeatedly wait despite having an
open neighboring tile.

The congestion fallback now:

- Reuses the current turn's cached robot observations to build a small local
  occupancy mask; it does not perform additional sensing.
- Scores legal adjacent steps by goal progress, nearby crowd density, and a
  deterministic robot-ID/round tie-break.
- Permits a short retreat or sidestep when a route-directed yield has persisted
  and its normal lookahead found no move.
- Preserves priority yielding and gives the existing corridor policy time to
  resolve before invoking the longer egress fallback.

This remains decentralized, one-step coordination: it does not guarantee
collision-free future routes or coordinate movement beyond the sensed local
neighborhood.

## Bytecode safeguards and observation reuse

Baby-rat turns now reuse the robot and map arrays sensed by the turn
orchestrator. `Nav.cacheTurnObservations` supplies those arrays to `Nav.observe`,
avoiding duplicate sensing. The hunter also receives the already-sensed robot
array; a compatibility overload remains for callers that do not provide it.

Navigation uses conservative work thresholds: `BFS_MIN_LEFT` is 16,000 and
`BUG_MIN_LEFT` is 5,000. When the remaining budget is too low for the planner,
it takes a cheap direct step if possible; from 12,000 bytecodes remaining, the
additional crowd-aware neighbor scan is allowed. Below that crowd-scan reserve,
the fallback avoids the extra work.

Other optional baby-rat work is deferred when the tracked budget is low,
including mine exploration and upgrade logic. Movement callers reserve
bytecodes before turn/move actions. These checks are gated by
`RobotPlayer.trackBytecodes`, so normal unit tests do not invoke runtime clock
accounting.

`RobotPlayer` reports overflow phase labels for baby-rat turns, and `Nav`
records its current navigation phase. This made it possible to distinguish
overruns in sensing, role logic, mask construction, goal selection, and path
planning rather than treating every overflow as a pathfinding failure.

## Validation and remaining constraints

- The targeted `NavTrafficTest` suite passes, including occupied-shortest-path,
  corridor yielding, cached observations, and a wall-free dense-crowd egress
  scenario.
- The complete Gradle test suite passes after this update.
- The user confirmed that baby rats stopped exceeding their bytecode budget
  after the earlier budget safeguards.
- A local crowd can still be physically immobile if every adjacent tile is
  occupied or impassable. The planner cannot create space without a legal move.
- The original implementation specification remains at
  [`src/ratatouillians/Baby Rat Pathfinding Implementation Spec.md`](../src/ratatouillians/Baby%20Rat%20Pathfinding%20Implementation%20Spec.md).
