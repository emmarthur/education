# Main quality refactor (coverage & cyclomatic complexity)

## Goal

Keep main’s eco features (multi-king, `SPAWN_INTERVAL=1`, cheese/nearest-live-king delivery) while satisfying:

- JaCoCo **≥ 90%** instruction coverage (per class and bundle) and **≥ 90%** branch coverage (bundle)
- PMD cyclomatic complexity **&lt; 10** on production sources

## Approach

Large robot classes were split into focused helpers so each unit stays under the CC limit and can be tested in isolation:

| Area | Split into |
|------|------------|
| Baby rat turn | `BabyRat` + `BabyRatCollect`, `BabyRatExplore`, `BabyRatGeo`, `BabyRatHunter`, `BabyRatTraps`, `BabyRatUpgrade`, `BabyRatUpgradeFormation` |
| Rat king turn | `RobotPlayer` / `RatKing` + `RatKingTurn`, `KingMotionLib`, `SecondaryKingMotionLib`, `KingTrapPlacement` |
| Upgrade / policy | `UpgradeSite`, `KingPolicy` (existing) |

## Gates

- `build.gradle`: JaCoCo class instruction ≥ 0.90; bundle instruction + branch ≥ 0.90
- `config/pmd/cyclomatic.xml`: CC &lt; 10
- `.\gradlew.bat test jacocoTestCoverageVerification pmdMain`
- Optional summary: `.\quality-report.ps1`

## Verification (main)

After this refactor:

- Instruction coverage ≈ **97%**
- Branch coverage ≈ **90%**
- `pmdMain` **PASS**

## Notes

- Defense under `rat_king_defense/` stays on **sprint3_emman** only; it is not merged into main.
- Tests use `FakeRC` / `TestObjects` (no engine match required for unit coverage).
