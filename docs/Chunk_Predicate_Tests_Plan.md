# Table-driven tests for the Chunk predicates

**Date:** 2026-11-26

**What this is:** A plan for pinning every boolean `Loc` predicate in `Chunk.java` with a table-driven test. It lists which predicates are in scope, the two shapes of table they need, the shared fixture, the order of work, and the one decision that is yours. It writes no code and ticks no boxes; `docs/ROADMAP.md` stays the only checklist.

## 1. Why this is needed

- A name search of `src/test` found 53 `Chunk` method names that no test mentions, all of them `private`.
- The ones that are tested are mostly reached through bigger paths, so a flipped `!`, `&&` or `>` in a predicate can go unnoticed.
- `squareIsSecretTrap` and `squareIsDisabledTrap` in `Chunk.java` were checked by reading this session, because no test could say whether they were right.

## 2. Scope: what gets a table

- **Pure delegations (28).** Each is `inBounds(grid) && getSquare(grid).someFlagReader()` and reads one flag. Examples: `squareIsMarked`, `squareIsVault`, `squareIsNoTeleport`, `squareIsWarded`, `squareIsFloor`, `squareIsPassable`, `squareAllowsLOS`, `squareIsFiery`.
- **Compound predicates (14).** These combine tests, so they need a real truth table:
  - `squareIsSecretTrap`, `squareIsDisabledTrap`, `squareIsDisarmableTrap`
  - `squareChangeable`, `squareDTrapEdge`, `squareIsEmpty`, `squareIsDiggable`, `squareIsWebbable`, `squareIsStrongWall`
  - `isKnownPassible`, `squareSuitsStairsWell`, `squareSuitsStairsOK`, `squareAllowsSummoning`
  - `squareTrapFlag`, which takes a `TrapEnum` as well as the grid.
- **Out of scope, already pinned:**
  - `squareIsGlow`, `squareIsTrap`, `squareIsPlayer` and `squareIsBelievedWall` in `ChunkSquareQueriesTest.java`.
  - `squareNumWallsAdjacent` and `squareNumWallsDiagonal` in `ChunkNumWallsTest.java`.
  - `squareIsFeel` in `ChunkSquareIsFeelTest.java`.
- **Not predicates:** `getSquare`, `squareFeature`, `squareLight`, `squareMonster`. They return values, not booleans, and belong to a separate pass.

## 3. The decision that is yours: reaching the private methods

- 53 of the targets are `private`, so a test cannot name them. The `ChunkSquareQueriesTest.java` class comment says as much.
- **Option A, reflection.** `ChunkNumWallsTest.java` already calls private `Chunk` methods through `getDeclaredMethod` and `setAccessible`. I would lift that into one shared helper in `src/test/java/uk/co/jackoftradesltd/testsupport/`. Nothing in `src/main` changes.
- **Option B, package-visible.** You change the methods from `private` to package-private, as `squareIsGlow` already is. Tests then call them directly and a rename shows up as a compile error.
- **Recommendation:** start on Option A so the tests exist now. Move to B later if you want the compiler to catch renames. The tests only change in the one helper.
- **Decided 2026-11-26: Option A.** The helper is `ChunkPrivateCalls.java` in `src/test/java/uk/co/jackoftradesltd/middle/cave/`, not in `testsupport`, because it is package-private and `Chunk` tests all live there.

- **Stub rule, also 2026-11-26.** Where the `Square` method a predicate reads is not written yet, or is a stub, its table is marked `@Disabled` with the reason, until the method is written. Batch 1 needed none; the `Square` methods behind the trap predicates are all written.

## 4. Shape 1: the delegation table

Every pure delegation gets the same four rows, so one parameterized test drives all of them:

```java
record PredicateCase(String method, Consumer<Square> arrange) { }

@ParameterizedTest(name = "{0}")
@MethodSource("delegations")
void followsItsFlag(PredicateCase c) { ... }
```

- **Row 1, nothing set:** the predicate answers `false` on `GRID`.
- **Row 2, flag set:** `arrange` switches the one flag on, and the predicate answers `true`.
- **Row 3, neighbour untouched:** `OTHER` still answers `false`, which catches a transposed index.
- **Row 4, off the level:** `OFF` answers `false`, where C would assert.
- `arrange` is filled in per predicate from the `Square` method that the predicate calls. That method says whether the flag is an info flag, set with `sqInfoOn(SquareEnum.…)`, or a terrain flag on the feature.
- The `GRID`, `OTHER`, `OFF` constants and the seeded terrain come from `ChunkSquareQueriesTest.java`, so the new class mirrors its setup.

## 5. Shape 2: the truth tables

Each compound predicate gets its own `@ParameterizedTest` with `@CsvSource` or `@MethodSource`, one row per combination.

- **`squareIsSecretTrap`.** Visible and player flags give four rows. Only visible `false` with player `true` answers `true`. The visible-and-player row separates the correct order from a swapped one.
- **`squareIsDisabledTrap`.**
  - Rows: visible with timeout 0, 1 and 5; not visible with timeout 5; two traps where only the second has a timeout; off the level.
  - Timeout 0 and 1 together pin the `> 0` direction against `>= 0` and `< 0`.
- **`squareIsDisarmableTrap`.** Rows: visible player trap, same trap disabled, visible non-player trap, not visible, off the level. The disabled row is the one that matters.
- **`squareTrapFlag`.** A grid with the marker but an empty list, and one with the flag on a second trap only.
- **`squareIsWebbable`.** Floor with no traps, floor with a trap, non-floor, off the level.
- **`squareChangeable`.** Plain floor, permanent, shop, stairs, floor holding an artifact, off the level.
- **`squareIsDiggable`.** Mineral, secret door, rubble, floor, off the level.
- **`squareIsStrongWall`.** Mineral, permanent, ordinary wall, floor, off the level.
- **`squareSuitsStairsWell`, `squareSuitsStairsOK`.**
  - Rows are the wall counts and vault/no-stairs flags in the two methods.
  - One boundary row each at the wall-count thresholds (3/4 and 2/4), because a `==` that became `>=` would pass the happy path.
- **`squareAllowsSummoning`.** Empty, empty but warded, empty but decoyed, not empty.
- **`squareDTrapEdge`.** DTrap grid with and without a non-DTrap neighbour in each of N, S, E and W.
- **`isKnownPassible`.** Unknown grid, known and passable, known and impassable. It reads the player's remembered cave, not the live one.
- **`squareIsEmpty`.** Row set from the `isEmpty` description on the `Square`.
- Each table's expected answers come from the C function in `cave-square.c` or `trap.c`, read that turn, not from the Java body.

## 6. Shared fixture

- **Chunk and registry setup.** Reuse the pattern in `ChunkSquareQueriesTest.java`: a 9 by 6 chunk (not square), seeded terrain features, and the registry restored afterwards.
- **Trap building.** `ChunkTrapPredicatesTest.java` has its own small `trapOf(timeout, flags)` that sets private `Trap` fields by reflection, the same trick as `SquareTrapAndDoorTest.java`. The two copies are not merged yet; merge them into one helper if a later batch needs traps too.
- **The reflection helper (Option A only):**

```java
static boolean call(Chunk chunk, String method, Loc grid) { ... }
```

- **Test class names.** `ChunkFlagPredicatesTest` for Shape 1 and `ChunkTrapPredicatesTest` for the three trap tables. The remaining compound tables go in `ChunkCompoundPredicatesTest`. Each follows the Javadoc and provenance-stamp house style.

## 7. Order of work

- **Batch 1, written 2026-11-26:** `squareIsPlayerTrap`, `squareIsVisibleTrap`, `squareIsSecretTrap`, `squareIsDisabledTrap`, `squareIsDisarmableTrap` and `squareTrapFlag`, in `ChunkTrapPredicatesTest.java` (73 cases, all passing). It settled the trap fixture.
- **Batch 2, written 2026-11-26:** the 28 single-flag predicates (16 info flags, 12 terrain flags), in `ChunkFlagPredicatesTest.java` (112 cases, all passing). Each gets four tests: nothing set, own flag only, every other flag but its own, and off the level.

- **Moved to Batch 3:** nine predicates turned out to read more than one flag, so they are not delegations: `squareIsOpen`, `squareIsWarded`, `squareIsDecoyed`, `squareIsWebbed`, `squareIsLockedDoor`, `squareIsUnlockedDoor`, `squareIsArrivable`, `squareCanPutItem` and `squareAllowsFeel`.
- **Batch 3, written 2026-11-26:** the 19 compound predicates (the nine moved from Batch 2 plus `squareChangeable`, `squareIsEmpty`, `squareIsDiggable`, `squareIsWebbable`, `squareIsStrongWall`, `squareAllowsSummoning`, `squareDTrapEdge`, `squareSuitsStairsWell`, `squareSuitsStairsOK`, `isKnownPassible`), in `ChunkCompoundPredicatesTest.java` (166 cases, all passing). Planned as:

- **Batch 3 plan:** the remaining compound predicates, the stairs and summoning pair last because they depend on `squareNumWalls*` and `squareIsEmpty`.
- After each batch, run the new class on its own and then the whole `cave` package. A seeded registry that leaks shows up only in a full run.

## 8. How to know the tables work

- A table that passes proves nothing until it has failed once.
- **Check:** after a batch passes, you flip one operator in a predicate in `Chunk.java` (a `!`, `&&` or `>`) and the matching table should go red on a named row. You then put it back.
- I can't do the flip, since it is a code change in `src/main`. The row name on the failure tells you whether the table is pinning the right thing.
- A name search is not a coverage figure. Once the batches are in, a coverage run gives the real line and branch numbers for `Chunk.java`.

## 9. Call to action

- Flip an operator in one of the Batch 1 predicates in `Chunk.java` and check `ChunkTrapPredicatesTest.java` goes red on a named row (section 8). Point one Batch 2 predicate at the wrong flag and check `ChunkFlagPredicatesTest.java` goes red on `everyOtherFlagAnswersFalse`.
- Then run the whole `cave` test package once, since the new classes seed and restore the trap registry.
