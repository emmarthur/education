# Loss report: battlecats and team_2_ratbites

Source replays under `matches/` (evening of 2026-12-01). Full per-match dumps are the matching `*.txt` files in this folder.

We lost all five. Win type every time: **RATKING_DESTROYED**.

| Replay | Opponent | Map | Side | Rounds | Our new kings | Their new kings |
|--------|----------|-----|------|--------|---------------|-----------------|
| `battlecats-vs-ratatouillians-on-cheeseguardians.bc26` | battlecats | cheeseguardians | B | 1818 | 0 | 2 (r242, r252) |
| `battlecats-vs-ratatouillians-on-TheHeist.bc26` | battlecats | TheHeist | B | 1192 | 1 (r335) | 0 |
| `ratatouillians-vs-team_2_ratbites-on-cheeseguardians.bc26` | team_2_ratbites | cheeseguardians | A | 1035 | 1 (r309) | 0 |
| `ratatouillians-vs-team_2_ratbites-on-TheHeist.bc26` | team_2_ratbites | TheHeist | A | 932 | 1 (r208) | 0 |
| `ratatouillians-vs-team_2_ratbites-on-toomuchcheese.bc26` | team_2_ratbites | toomuchcheese | A | 1091 | 0 | 0 |

Opponent folder name for “rat bites” is **`team_2_ratbites`** (not present under `src/` on this machine).

---

## Shared failure modes

1. **Cheese economy.** We deliver far less cheese than the opponent on every map except TheHeist vs battlecats (almost even there). Fewer deliveries → fewer spawns → thinner army → bank dies.
2. **Starvation finish (3 of 5).** On TheHeist (both opponents) and cheeseguardians vs ratbites, the bank hits ~0 while we have **two** live kings. Both kings then lose ~10 HP per round in lockstep until they die. That is upkeep failure, not a lost fight at the king tile.
3. **Never three kings.** Opening policy targets three; these five games peak at **two** (or one). Formation works sometimes; the third never appears here.
4. **We almost never bite their king.** Only clear king-bite line in the dumps is battlecats dealing 60 bites to us on cheeseguardians. We scored 0 king bites in every dump except where combat was too sparse to record.

---

## Per match

### 1) battlecats @ cheeseguardians (r1818)

| | battlecats | us |
|--|------------|-----|
| Cheese to kings | 33,700 | 3,647 |
| Rats spawned | 288 | 64 |
| Cat damage | 12,530 | 630 |
| New kings | 2 | 0 |

**What went wrong:** Economy collapse. Opponents formed two kings by r252; we formed none. Our only king was worn down from ~r590 and finished by enemy rat bites (60 bites = full 600 HP). Survived a long time with one king, then lost a late push.

**What we did right:** No starvation (bank never empty). Rat-vs-rat bites almost even (450 vs 468) with far fewer rats. Used rat traps (16), dirt (17), throws (112).

### 2) battlecats @ TheHeist (r1192)

| | battlecats | us |
|--|------------|-----|
| Cheese to kings | 2,480 | 2,240 |
| Rats spawned | 27 | 22 |
| New kings | 0 | 1 (r335) |

**What went wrong:** After the second king, upkeep doubled. Bank fell from ~12k-scale readings mid-game to **~0 by r1120**. From r1120–1192 **both** of our kings dropped together (600 → 0 in ~70 rounds). Classic **two-king starvation**. Cheese was close; we still never threatened their king (still 600 HP at the end).

**What we did right:** Formed a second king at r335 — formation code fired. Digging (42 dirt). Held 15 rats at the end.

### 3) team_2_ratbites @ cheeseguardians (r1035)

| | us | ratbites |
|--|----|----------|
| Cheese to kings | 1,840 | 4,063 |
| Rats spawned | 24 | 55 |
| Cat traps | 0 | 24 |
| New kings | 1 (r309) | 0 |

**What went wrong:** They out-collected (~3× cheese pickups) and out-spawned us. After our second king, bank drained; from ~r960 both kings took lockstep damage and died at r1035 (**starvation**). Their king never left 600 HP. They placed many cat traps; we placed rat traps that did little.

**What we did right:** Second king at r309. Some digging and throws. Their king was never pressured enough to need a second king of their own.

### 4) team_2_ratbites @ TheHeist (r932)

| | us | ratbites |
|--|----|----------|
| Cheese to kings | 1,380 | 1,755 |
| Rats spawned | 22 | 32 |
| New kings | 1 (r208) | 0 |

**What went wrong:** Same story as TheHeist vs battlecats: second king at r208, then bank empties (~r860), both kings starve in sync by r932. Low combat overall (almost no rat/cat bites logged). Loss is economic / upkeep, not a lost skirmish.

**What we did right:** Earliest second-king formation in this set (r208).

### 5) team_2_ratbites @ toomuchcheese (r1091)

| | us | ratbites |
|--|----|----------|
| Cheese to kings | 2,488 | 9,594 |
| Rats spawned | 55 | 122 |
| Bites on enemy king | 0 | 13 |
| New kings | 0 | 0 |

**What went wrong:** Small map, they dominated mines (598 vs 73 pickups) and dirt (117 vs 18). Our king was damaged early (470 by r80) and sat at **10 HP from ~r960 to death** — combat pressure, not an empty bank (bank still had cheese). No second king formed. They bit our king; we never bit theirs.

**What we did right:** Heavier army than on the big maps (55 spawns). Cat bites (160) and rat traps (19). Bank never starved to zero.

---

## Why we spawned fewer rats

| Match | Them | Us |
|-------|------|----|
| battlecats @ cheeseguardians | 288 | 64 |
| battlecats @ TheHeist | 27 | 22 |
| ratbites @ cheeseguardians | 55 | 24 |
| ratbites @ TheHeist | 32 | 22 |
| ratbites @ toomuchcheese | 122 | 55 |

**This is from the starvation / spawn-budget fixes, not the bytecode fixes.**

### Starvation / SpawnCap (yes — this is what capped us)

`SpawnCap` + `UpkeepBudget` deliberately refuse most spawns unless the bank still holds king food after paying:

- after the free explorer/fighter spawns, every later rat must pass `withinBudget`
- workers need ~500 rounds of food left in the bank; army rats need ~750 (`ArmySpawn.ARMY_FOOD_ROUNDS`); extras need food for the whole match
- with one king that is already a large reserve; with two kings it doubles (`2 cheese × kings × rounds`)
- so when income is weak, the king prints `spawnHold=upkeep` and stops replacing rats

That is why we never approached their spawn totals on the cheese-heavy maps: we were **choosing not to buy rats** so the kings would not starve from our own spending. On the three games where we still starved after a second king, collection was simply too low for even that gate to save us.

### Bytecode fixes (no — not why spawn counts were low)

Bytecode work stops a rat/king from overflowing and skipping the rest of its turn (or dying by exception). In these five replays:

- peak baby-rat bytecode was about 16–17.5k and king about 11–17k — under the limit
- there is no sign that overflow deaths were what kept the army small

Bytecode fixes can make each living rat *more useful*; they do not set the spawn budget. Low spawn totals here track the upkeep hold, plus low cheese income (rats cost more as more are alive, and we were not delivering enough to open the budget).

### Short chain

weak collection → bank stays short of upkeep reserve → `SpawnCap` holds spawns → fewer rats → even weaker collection → (often) second king doubles upkeep → bank hits 0 → kings starve.

---

## Takeaways for the bot

- **Second king is a liability unless income scales.** Three of five losses are “form king #2 → bank dies → both kings starve.” Opening `OPENING_KINGS = 3` / 150-round food buffer is not enough if collectors do not keep the bank above `2 × liveKings` forever.
- **Formation sometimes works** (TheHeist twice, cheeseguardians vs ratbites once) but **third king never showed** in these five games.
- **Against battlecats on large cheese maps**, collectors/spawns are the gap (9× cheese on cheeseguardians).
- **Against team_2_ratbites**, same economy gap plus better trap/dirt use on their side; on toomuchcheese they also win the king fight.
- **Fewer spawns are a starvation-policy effect**, not a bytecode-fix side effect.

Raw analyzer output: same basename as each `.bc26`, with `.txt` extension, in this folder.
