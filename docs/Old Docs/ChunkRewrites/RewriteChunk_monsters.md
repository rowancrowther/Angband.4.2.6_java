# Rewrite plan: `Chunk.monsters` from `Monster[]` to a `MonsterRoster` (one `LinkedHashMap<Integer, Monster>`)

**Date:** 2026-11-26 (rewritten the same day to adopt decision B, ids never change, with a top-level helper class; rewritten again 2026-11-28 to hold both identity and order in one `LinkedHashMap`, replacing the `HashMap` plus order list)

**What this is:** A plan, not a change. It replaces the fixed-size `Monster[]` in `Chunk` with a new top-level class, `MonsterRoster`, that owns one `LinkedHashMap<Integer, Monster>`. The key is the monster's id (identity: it never changes) and the entry's position in the map's chain is its place in the processing order. The roster is the only way to add or delete a monster. The plan lists every place in `../../../src/main` and `../../../src/test` that depends on the array, the decisions already made and the ones still open, the target shape, and an order of work in which every stage ends with the suite green. Line numbers were read on 2026-11-26 and will drift as you edit; the file name is always given so you can search for the method instead.

## 1. What the array is doing for C today

- `Chunk.monsters` (`../../../src/main/java/uk/co/jackoftradesltd/middle/cave/Chunk.java`) is `Monster[GameConstants.getLevelMaxMonsters()]`, 1024 slots. Slot 0 is reserved and an empty slot is `null`.
- The slot number does two jobs at once. It is the monster's **identity**, copied into `Square.monsterIndex`, `Monster.monIndex`, `ItemObject.heldMIndex`, `ItemObject.mimickingMIndex`, `Target.targetMonsterIndex`, `Chunk.monCurrent` and (when ported) the pack lists in `MonsterGroup`. It is also the monster's **place in the processing order**, because C walks the slots in index order.
- Three things exist only because of the array, and each goes away:
  - `monMax`, the high-water mark, with `getMonMax()` and `caveMonsterMax()`.
  - Holes, and so the second half of `compactMonsters` (the excise loop) and the "too many holes" trigger in `GameWorld.processWorld`.
  - Having to move a monster to fill a hole, which is `monsterIndexMove`.
- After this change the id is only an identity. It is issued once and never changes, so nothing that stores an id ever needs repairing.

## 2. Decisions

### Made

- **A monster's id never changes (decision B).** Identity and order are separate things. This deletes `Chunk.monsterIndexMove` and every repair it makes (square occupant, `monIndex`, pack, held objects, mimicked object, target), `MonsterGroup.monsterGroupChangeIndex`'s role in re-indexing, and the accepted deviation about the kept target.
- **Order is the map's own insertion order (B3, decided 2026-11-28, replacing B2).** B2 kept a separate `List<Integer>` beside a `HashMap`. B3 uses one `LinkedHashMap`, which threads a chain of `before`/`after` links through its entries. The key is the id and the chain position is the order. There is no order number anywhere, so the id and the order cannot disagree, and the "two structures drift apart" risk and the `remove(int)` trap both disappear.
  - Ids are issued ascending and never reused, so appending at the end keeps the chain in ascending id order. The order only departs from id order after the swap effect.
  - The cost is that a swap of two monsters has to rebuild the chain (section 3). Moving one monster to the front does not, because `LinkedHashMap.putFirst` (Java 21, and this project is on 26) moves an existing entry.
- **One class owns it.** A new top-level class `MonsterRoster` in `../../../src/main/java/uk/co/jackoftradesltd/middle/cave` holds the map. Nothing else touches it. It is public, because tests and the future loader and `chunk_copy` are in other packages.
- **Ids are issued by the roster,** counting up from 1 and never reused. Index 0 is never issued, and negative values stay reserved for the player marker in `Square`.
- **The cap lives in the roster.** `add` refuses when the roster already holds `level-max:monsters` monsters, the Java stand-in for `mon_pop` returning 0.
  - C's cap is on slot numbers, so holes count against you. A live-count cap is more lenient. Record that in `../../Accepted_Deviations.md`.
- **`compactMonsters(int)` keeps only the cull half, and is renamed `cullMonsters(int numToCull)` (2026-11-28).** `cullMonsters(64)` still means "the level is nearly full, delete at least 64 monsters, sparing high-level and close ones first", which is a gameplay rule. The excise loop and `compactMonsters(0)` have nothing to do. The other C callers of `compact_monsters(cave, 0)` (`prepare_next_level` in `generate.c`, and `save.c`) only tidied holes, so they have nothing to port.
- **Loops that can delete iterate a snapshot.** The roster hands out an unmodifiable copy, so `deleteMonster` inside a loop is safe.

### Still open

- **The name** `MonsterRoster` is a placeholder. Change it freely, but rename the occurrences in this plan with it.
- ~~**Rename `compactMonsters`?** It now only culls. Renaming (for example `cullMonsters`) is clearer, and costs `GameWorld.processWorld` and the tests an edit. Your call.~~ Settled 2026-11-28: renamed `cullMonsters(int numToCull)`. No test called it, so only `GameWorld.processWorld` and Javadoc changed.
- **The swap effect.** C's effect in `effect-handler-attack.c` moves the targeted monster to slot 1. When it is ported, decide between swapping the positions of the targeted monster and the first one, and moving the targeted monster to the front. They differ only in where the previous first monster ends up (section 5). Under the `LinkedHashMap` the move-to-front is one `putFirst` call and the swap is a rebuild, so the cheaper one is also the simpler one.
- **Should `put` refuse an id lower than the last one in the chain?** `put` appends, so a loader or `chunk_copy` that puts ids out of ascending order gets a chain that is not in id order. Refusing would keep the "ascending until a swap" guarantee. Not refusing would let a loader restore a saved order. Decide when the loader is written.
- ~~**The `GridData.java` check** (section 4) can be stricter than C or dropped.~~ Settled 2026-11-28: drop it. See section 4 for why.

## 3. Target shape

```java
// MonsterRoster.java — new, top-level, public, in middle/cave
public final class MonsterRoster {
    private final LinkedHashMap<Integer, Monster> byId = new LinkedHashMap<>();  // key = id, chain position = processing order
    private final int capacity;                                                  // level-max:monsters
    private int nextId = 1;

    public MonsterRoster(int capacity)
    public int add(Monster m)                  // issues the id, sets m.monIndex, appends to the chain; returns 0 if full
    public boolean put(int id, Monster m)      // explicit id (tests, chunk_copy, load); appends; raises nextId, never lowers it; false if full, taken or id below 1
    public Monster remove(int id)              // the monster, or null if absent; the chain closes up
    public Monster get(int id)                 // null if absent, zero or negative; never changes the order
    public boolean contains(int id)
    public int size()
    public List<Monster> inOrder()             // unmodifiable snapshot, chain order
    public List<Monster> inReverseOrder()      // unmodifiable snapshot, the process_monsters direction
    public void moveToFront(int id)            // the swap effect, one reading; byId.putFirst(id, monster)
    public void swapPositions(int idA, int idB)// the swap effect, the other reading; rebuilds the chain; ids do not change
}
```

```java
// Chunk.java
private final MonsterRoster monsters;

public MonsterRoster getMonsterRoster()          // for tests and the loader
public List<Monster> getMonsters()               // = monsters.inOrder(), so callers' for-each loops compile unchanged
public Monster caveMonster(int index)            // = monsters.get(index)
public int monsterCount()                        // = monsters.size()
```

- **What the roster guards:** ids are issued once, and `put` and `add` never overwrite. Because identity and order live in the same entry, there is no second structure to keep in step.
- **How the swap rebuilds.** Copy `byId.entrySet()` into a local list, exchange the two entries in that list, call `byId.clear()`, then `put` each entry back in list order. The field stays `final` and every id keeps its monster. At most 1024 entries, on a rare effect, so the cost does not matter.
- **Order is a chain, not a number.** `LinkedHashMap` stores, in each entry, the key, the value, and `before`/`after` links to its neighbours. "Third in order" means two `after` hops from the head. `remove` relinks the neighbours, so the chain is never left with a gap.
- **Keep it a dumb container.** The roster does not know about squares, packs, held objects or the target. Those clean-ups stay in `Chunk.deleteMonsterIndex`, which ends with `monsters.remove(id)`. If the roster starts doing them it becomes a second `Chunk`.
- **`put` sets `monIndex`** on the monster it is given, as `add` does, so a monster's own index and its key cannot disagree. Tests that build a `Monster` with one index and `put` it under another will get the key.
- **`getMonsters()` keeps its name but changes its type** from `Monster[]` to `List<Monster>`. A for-each loop over either compiles, so the callers in section 4 need little or no change.

## 4. Every touch point in `../../../src/main`

### New file

- `../../../src/main/java/uk/co/jackoftradesltd/middle/cave/MonsterRoster.java`: the class above. Give it the house Javadoc on the class, every field and every method, and the provenance stamp. It has no C counterpart, so say in the class Javadoc which C things it replaces (`c->monsters`, `mon_max`, `mon_pop`, `cave_monster_max`, `monster_index_move`).

### `Chunk.java` (`../../../src/main/java/uk/co/jackoftradesltd/middle/cave/Chunk.java`)

- Field `monsters`: type change, and the constructor line `this.monsters = new Monster[...]` becomes `new MonsterRoster(GameConstants.getLevelMaxMonsters())`.
- Field `monMax`, its Javadoc, the constructor parameter `monMax`, and `getMonMax()`: remove.
- Field `monCnt` and its constructor parameter: remove while the constructor is open. It is already a dead copy of a constructor argument.
- `caveMonster(int)`: delegate to the roster. The `index >= monsters.length` branch goes, because the roster answers `null` for any absent id.
- `getMonsters()`: new return type and Javadoc. The current Javadoc says callers must skip `null` and bound loops by `getMonMax()`, and neither is true any more.
- `monsterCount()`: delegate to `size()`. The `Arrays` and `Objects` imports may become unused.
- `cullMonsters(int)` (was `compactMonsters`): the cull loop iterates `getMonsters()` (a snapshot) and the excise loop goes. Its "Outstanding" note about the stub stays true until `deleteMonsterIndex` is written.
- `caveMonsterMax()`: remove.
- `monsterIndexMove(int, int)`: **delete.** Nothing in `../../../src/main` calls it except the excise loop, which is being deleted.
- `deleteMonsterIndex(int)`: still a stub. When you write it, it ends in `monsters.remove(monsterIndex)`, with no slot wipe and no `monCnt--`.
- `calcLighting`'s monster scan (the `for (Monster mon : getMonsters())` loop): compiles unchanged. The `mon == null` check becomes dead and can go; the `getMonsterRace() == null` check can stay as a guard.
- `squareSetMon`: still used elsewhere? Check before removing it, because `monsterIndexMove` was a caller.
- Class Javadoc near the top mentions `deleteMonsterIndex` among the stubs, and needs a read for wording.

### Callers

- `../../../src/main/java/uk/co/jackoftradesltd/middle/game/GameWorld.java`
  - Three loops over `currentCave.getMonsters()` (the multi-hued shimmer, the NICE/MARK clear, and the SHOW clear) compile unchanged. None deletes, so the snapshot costs nothing. The `null` checks inside them can go.
  - `processWorld`: the first trigger, `compactMonsters(64)` (now `cullMonsters(64)`), is unchanged (`monsterCount() + 32 > cap`). The second, `monsterCount() + 32 < getMonMax()` with `compactMonsters(0)`, is deleted.
- `../../../src/main/java/uk/co/jackoftradesltd/middle/monsters/MonsterUtils.java`, `getCommandMonster`
  - Loops over `getMonsters()` and calls `monster.getMonsterRace()` with no null check, so with today's array it throws a `NullPointerException` on the first empty slot. The roster has no null entries, so this goes away as a side effect. Add a test that a level with no monsters returns `null` (it would throw today).
- `../../../src/main/java/uk/co/jackoftradesltd/middle/cave/GridData.java`
  - The check `monsterIndex >= cave.getMonMax()` is meant to stand in for C's assert in `map_info` (`cave-map.c`) that the grid's occupant index is below `mon_max`. It has no meaning without `monMax`. **Decided 2026-11-28: drop the check; do not replace it.**
  - Why it can't be replaced: in C, `m_idx` holds the square's occupant (or 0), and the hallucination branch sets it to 1 as a marker that `grid_data_as_text` (`ui-map.c`) reads as "show a random monster". In `GridData.java`, `monsterIndex` is never read from the square. Since 2026-11-28 `mapInfo` resets it to 0 at the start of every call, and its only other assignment is the hallucination `= 1`. The check is skipped while hallucinating, so it only ever sees 0, and with `monMax` at least 1 it can never fire. It guards nothing today, and a replacement would have nothing to guard either.
  - Worked example of why the first-draft replacement (`monsterIndex > 0 && !roster.contains(monsterIndex)`) was wrong. Before the reset went in, a hallucinating call set `monsterIndex` to 1, and the 1 survived into later calls. If monster 1 then died (ids are never reused, so `contains(1)` is false from then on) and the hallucination ended, the next `mapInfo` call threw. The reset removes that route, but the replacement would still be testing a marker, not an id.
  - Why nothing is lost: `GridData` holds the real occupant as `monster`, through `getMonster` → `caveMonster` → `roster.get`, which answers `null` for an absent id. An invalid occupant can't reach `GridData`, so the roster already gives what C's assert guards.
  - Deleting it also removes the only reason `mapInfo` throws a bare `Exception`. Its `@throws` Javadoc ("or a monster index exceeds the cave's maximum") goes with it.
  - Done outside this plan (onceover Finding 2, 2026-11-28): the reset of `monsterIndex` at the top of `mapInfo` is in, and `GridDataTest.markerReset` pins it. It is still an `int` where a boolean would say what it is. That is optional and unrelated to the roster.
- `../../../src/main/java/uk/co/jackoftradesltd/middle/game/gameengine/GameEngine.java`
  - The `new Chunk("Current Level", ...)` call passes `monMax` and `monCnt`. Edit when the constructor changes.

### Unchanged (they use an id but not the array)

- `Chunk.squareMonster` and `Chunk.getMonster(Loc)` (they go through `caveMonster`).
- `../../../src/main/java/uk/co/jackoftradesltd/middle/combat/Target.java` (`getTargetMonster`, `setTargetMonster`), and the target now never needs repairing.
- `../../../src/main/java/uk/co/jackoftradesltd/middle/player/PlayerTimed.java` (reads `getMonCurrent`, then `caveMonster`).
- `Square`, `Monster.monIndex`, `ItemObject.heldMIndex` and `mimickingMIndex`, `PlayerUpkeep.healthWho` (holds the object, not an index).
- `MonsterGroup.monsterGroupChangeIndex` is a stub. Under B nothing calls it for re-indexing, so it can be removed when you next work in `MonsterGroup.java`. Check that nothing else uses it first.

### Roster implementation cautions

- **Use the plain `new LinkedHashMap<>()` constructor, never the three-argument one with `accessOrder` true.** An access-ordered map moves an entry to the end every time `get` reads it, so every square lookup through `caveMonster` would silently reshuffle the processing order. A test that calls `get` and then checks the order is unchanged catches this.
- **`put` on an existing key does not move it.** In an insertion-ordered `LinkedHashMap`, re-putting a key keeps its place. `put` here refuses a taken id anyway, so it never happens by accident. `putFirst` is the call that moves an entry, and only `moveToFront` uses it.
- **`put` must advance `nextId`** past the id it was given, and refuse an id that is already present. Otherwise load or `chunk_copy` could later collide with an issued id.
- **Snapshots are copies.** `inOrder()` returns `List.copyOf(byId.values())`, which rejects `null` elements, and the roster never holds one. `inReverseOrder()` returns `List.copyOf(byId.sequencedValues().reversed())`. Do not hand out `byId.values()` itself or the reversed view: they are live, and a `remove` inside the caller's loop would throw `ConcurrentModificationException`.
- **Removal is O(1).** The hash finds the entry and the chain relinks around it.

## 5. Ported-later C that will shape this

Not part of the change, but the roster should leave room for them.

- **The swap effect** (`effect-handler-attack.c`). C swaps the targeted monster with slot 1, using three `monster_index_move` calls and `cave_monster_max` as a scratch slot. Under B nothing is relabeled: it becomes `swapPositions` or a move-to-front, with no scratch key. If slot 1 is a hole, C moves the targeted monster into it and leaves the rest alone, which is a move-to-front. If slot 1 is occupied, C swaps two monsters, which is `swapPositions`. The roster has no holes, so it cannot tell which case C would have been in, and the two differ in where the previous first monster ends up. Decide when the effect is ported. C then calls `target_set_monster` on the monster in slot 1, which is the same monster, so the target logic needs no id repair.
- **Chunk copy (`chunk_copy` in `gen-chunk.c`).** Merging a vault or room template into a level shifts the source's monster indices up by the destination's `mon_max - 1`. With the roster, each incoming monster is given a fresh id by `add`, and `chunk_copy` then updates what stores the old id (the squares, the packs, the held objects) once, at that point. It is the one place that still renumbers, because the source chunk's ids clash with the destination's.
- **Save and load (`save.c`, `load.c`).** C writes `mon_max`, then every slot, and refuses a file claiming more than the cap. The roster writes the live monsters with their ids, and loading uses `put`, which advances `nextId`. That is Chapter 8, so only note it.
- **Level-generation restart (`generate.c`).** The "too many monsters" check becomes `monsters.size() >= cap` (or `add` returning 0).
- **The monster list UI (`ui-mon-list.c`, `mon-list.c`).** C sizes a scratch array by `cave_monster_max`. With the roster you size it by `size()`.
- **`place_new_monster_one` and `mon_pop`.** When you port them, `mon_pop` is `roster.add`, and a `0` return is C's "no slot available".

## 6. Tests

### New

- `../../../src/test/java/uk/co/jackoftradesltd/middle/cave/MonsterRosterTest.java`, with no `Chunk` and no `Player`. Cases:
  - `add` issues 1, 2, 3 in order, sets each monster's `monIndex`, and appends to the chain.
  - Ids are never reused: add, remove, add again gives a new id, not the freed one.
  - `add` at the cap returns 0 and changes nothing.
  - `put` stores under the given id, sets `monIndex`, advances `nextId` past it, and refuses a taken id.
  - `remove` from the middle of a roster whose ids are 5, 9, 7 (put in that order) leaves 5 then 7 in the chain, and `get` finds both.
  - `remove` of an absent id returns `null` and changes nothing.
  - `get` answers `null` for 0, a negative id, and an id that was never issued.
  - **`get` does not reorder.** Call `get` on the first and last ids, then check `inOrder()` is unchanged (the access-order trap).
  - `inOrder()` is ascending after a run of `add`s, and `inReverseOrder()` is its mirror.
  - A snapshot is not affected by a later `remove`, and cannot be modified.
  - `moveToFront` puts that monster first, leaves the others in their old relative order, leaves every id and `get` result alone, and refuses an absent id.
  - `swapPositions` exchanges two positions, leaves every id and `get` result alone, and refuses an absent id.
  - `put` of ids out of ascending order appends in call order (pin whichever way the open question in section 2 is settled).

### Compile-time breaks (the compiler finds these)

- `level.getMonsters()[n] = mon` and reads of the same shape: 31 sites across seven files, becoming `getMonsterRoster().put(n, mon)` or `get(n)`.
  - `src/test/.../middle/combat/TargetTest.java`, `.../middle/cave/ChunkMemberAccessTest.java`, `.../middle/cave/ChunkSquareQueriesTest.java`, `.../middle/cave/ChunkMonsterIndexMoveTargetTest.java`, `.../middle/cave/ChunkCalcLightingTest.java`, `.../middle/game/GameWorldTest.java`, `.../middle/cave/ChunkGeometryTest.java`.
  - `TargetTest.java`, `GameWorldTest.java` and `PlayerIncCheckTest.java` are in other packages, which is why `getMonsterRoster()` and `put` are public.
- `getMonMax()` assertions: `ChunkGeometryTest.java`, `ChunkTrapsAndStubsTest.java` (several), `ChunkMemberAccessTest.java`, `ChunkMonsterIndexMoveTargetTest.java`. Delete or replace.
- The 56 `new Chunk(` calls in 39 test files, once the constructor loses `monMax` and `monCnt` (stage 4).

### Runtime breaks (the compiler does not find these)

- `src/test/.../middle/player/PlayerIncCheckTest.java` reaches the field by reflection: `((Monster[]) get(cave, "monsters"))[1] = mon;`. It compiles, then fails with a `ClassCastException`. Fix it by casting to `MonsterRoster` and calling `put`, or by calling `getMonsterRoster().put`.
- `ChunkGeometryTest.java` asserts `getMonsters().length` equals `GameConstants.getLevelMaxMonsters()`. That has no equivalent. Replace it with "a new chunk holds no monsters", and assert the capacity on the roster's own test.
- `ChunkMemberAccessTest.java` has a case that `caveMonster` answers `null` one past the end of the array, via `chunk.getMonsters().length`. Replace it with an absent-id case.
- `ChunkMemberAccessTest.java`'s `monsterCount` cases ("gaps between occupied slots are not counted", removing by setting a slot to `null`) are about holes. Rewrite them around `put` and `remove`.

### Tests that stop meaning anything

- `ChunkTrapsAndStubsTest.java`, nested class `Stubs`: three cases test `monsterIndexMove` directly (`indexMoveFromAnEmptySlotIsIgnored`, `indexMoveMovesAMonster`, `indexMoveOntoItselfIsIgnored`). Delete them with the function. Section 6 of the first draft of this plan missed them, so they are called out here and in section 10.
- `ChunkTrapsAndStubsTest.java`, nested class `Compaction`: every case is about the excise loop and the high-water mark. Delete the class. Add cull-loop cases once `deleteMonsterIndex` is real. With the stub, the cull loop is only testable as "terminates and counts".
- `ChunkMonsterIndexMoveTargetTest.java`: it tests `monsterIndexMove` and one `compactMonsters` case, and both are gone. Read it before you delete it, in case a case in it is worth moving to `MonsterRosterTest`.

### Tests to add elsewhere

- `getCommandMonster` on a level with no monsters returns `null` instead of throwing.
- A cull loop that deletes mid-iteration does not throw `ConcurrentModificationException` (it needs `deleteMonsterIndex` to be real to mean anything).

## 7. Documentation

- `../../Accepted_Deviations.md`:
  - Add: the live-count cap (C's cap counts holes).
  - Add: ids are never reused and never change, and order is held separately from identity (C's slot is both). Say that the swap effect has a defined behaviour that matches C except where noted in section 5.
  - Retire the `monsterIndexMove` "target kept" entry, since the function is gone.
- `../../ThingsNotToDrop_UPTO_20261016.md` lists two `monsterIndexMove` items (the `monsterGroupChangeIndex` stub and the empty Javadoc). Both vanish, so read them before you tick them.
- `../../Code_Inventory` is generated and will gain `MonsterRoster`. Regenerate it only when you ask, as usual.
- Javadoc: every block that names `getMonMax()`, `monMax`, "holes", "high-water" or "the array" in `Chunk.java`, `GridData.java` and `GameWorld.java` needs rewording. Search for `monMax`, `getMonMax`, `high-water`, `hole` and `monsterIndexMove`.
- Memory: the note `monster-index-move-target-kept-accepted` stops being true once `monsterIndexMove` is deleted. Update or delete it then.

## 8. Order of work

Each stage ends with the suite green.

1. **Write `MonsterRoster` and `MonsterRosterTest`.** Nothing else changes, because `Chunk` does not use it yet. This is the stage where the order is proved, including that `get` does not reorder.
2. **Flip the field.** Change `Chunk.monsters` to a `MonsterRoster`, make `getMonsters()` return `roster.inOrder()`, delegate `caveMonster` and `monsterCount`, and add `getMonsterRoster()`. Keep the constructor signature, and keep `monMax` as a dead parameter, so the 56 test constructors still compile. `monsterIndexMove` and `compactMonsters` still work for now if you point their array reads at the roster. Fix the 31 test sites and the reflective one. The `GameWorld.java` and `MonsterUtils.java` loops compile unchanged.
3. **Delete the old machinery.** Rewrite `compactMonsters` as the cull-only version, remove `caveMonsterMax`, `monsterIndexMove`, the `compactMonsters(0)` trigger in `GameWorld.processWorld`, the `Compaction` nested test class and `ChunkMonsterIndexMoveTargetTest.java`. Retire the deviation entry.
4. **Retire `monMax` and `monCnt`.** Change the constructor and fix the 56 test calls and the one in `GameEngine.java`. Delete the `GridData.java` check. Remove `getMonMax()`.
5. **Docs and deviations.** Section 7.
6. **Later, as each C function is ported:** `mon_pop` as `add`, the swap effect, `chunk_copy`, and load through `put`.

Stage 4 is the noisy one but the least risky, since the compiler lists every site. Stage 2 is the one that changes behaviour.

## 9. Risks

- **Iteration order** is the one thing that quietly changes gameplay. Pin it with the roster tests (stage 1) before you flip the field.
- **Mid-loop deletion** is handled by snapshots. A ported loop that must see a monster *added* during it will not, because a snapshot is taken first. Look again whenever a ported loop can summon.
- **`process_monsters` is a sweep, and stays one (decided 2026-11-28).** C walks the slots from `cave_monster_max - 1` down to 1, flags each monster that acts `MFLAG_HANDLED` so it acts once per sweep, and clears the flags with `reset_monsters`. A fast monster does not move in the order: it gains more energy per game turn, so it acts in more sweeps. The roster's chain order is only the visiting order, and processing never changes it. Two things to carry into the port of `process_monsters` (`mon-move.c`):
  - **A monster added mid-sweep is not visited, as in C.** `mon_pop` hands out `cave_monster_max` (the top slot) while there is room, and the sweep has already read its starting point and is moving downward. The one exception in C is a full level, where `mon_pop` recycles a hole that can lie below the sweep, so that monster can act in the same sweep. The roster has no holes and `add` refuses when full, so Java never takes that case. Record it in `../../Accepted_Deviations.md` with the live-count cap.
  - **A monster removed mid-sweep is still in the snapshot.** C skips the emptied slot with `if (!mon->race) continue;`. Before a snapshot entry acts, check `roster.contains(id)` (or that `get(id)` is not `null`), and skip it if it has gone.
- **The map must never be exposed.** `get` on a live access-ordered map reorders it, and a live `values()` view breaks under a `remove` mid-loop. Hand out snapshots only, and keep the field private.
- **The swap effect's two cases** collapse into one under B (section 5). Decide on purpose when you port it. Under the `LinkedHashMap` they are two methods, `moveToFront` and `swapPositions`, and only the swap rebuilds.
- **`put` is public.** That weakens encapsulation slightly. It has to be public for tests, `chunk_copy` and load, which are in other packages. Its Javadoc should say who it is for.
- **The live-count cap** is a deliberate difference from C. If you would rather keep a slot-style cap, comparing `nextId` with the cap would do it, but then a long level eventually refuses spawns that C would have allowed after a compaction. So don't.

## 10. Every function to delete or change

Compiled on 2026-11-26 by searching `../../../src/main` and `../../../src/test` for the array, `getMonMax`, `monMax`, `monCnt`, `caveMonsterMax`, `monsterIndexMove`, `squareSetMon`, `monsterGroupChangeIndex` and `new Chunk(`. The enclosing test-method names in the test lists came from a script that matches the nearest method declaration above each hit, so confirm each one when you open the file. Fields are included where a function's change depends on them.

### Main: new

- `MonsterRoster.java` (new): the constructor, `add`, `put`, `remove`, `get`, `contains`, `size`, `inOrder`, `inReverseOrder`, `moveToFront`, `swapPositions`.

### Main: deleted

- `Chunk.getMonMax()` in `../../../src/main/java/uk/co/jackoftradesltd/middle/cave/Chunk.java`.
- `Chunk.caveMonsterMax()` in `Chunk.java`.
- `Chunk.monsterIndexMove(int, int)` in `Chunk.java`.
- `Chunk.squareSetMon(Loc, int)` in `Chunk.java`. Its only caller is `monsterIndexMove`, so it goes with it. Re-check for new callers first.
- `MonsterGroup.monsterGroupChangeIndex(Chunk, int, int)` in `../../../src/main/java/uk/co/jackoftradesltd/middle/monsters/MonsterGroup.java`. Its only caller is `monsterIndexMove`. Re-check first.
- Fields in `Chunk.java`: `monMax` and `monCnt` (and their constructor parameters and assignments).

### Main: changed

- `Chunk` constructor in `Chunk.java`: drops the `monMax` and `monCnt` parameters; builds the `MonsterRoster` in place of `new Monster[...]`.
- Field `Chunk.monsters` in `Chunk.java`: type becomes `MonsterRoster`.
- `Chunk.caveMonster(int)` in `Chunk.java`: delegates to `monsters.get(index)`.
- `Chunk.getMonsters()` in `Chunk.java`: returns `List<Monster>` (`monsters.inOrder()`), new Javadoc.
- `Chunk.getMonsterRoster()` in `Chunk.java`: new accessor.
- `Chunk.monsterCount()` in `Chunk.java`: delegates to `monsters.size()`.
- `Chunk.compactMonsters(int)` in `Chunk.java`: cull loop over a snapshot; excise loop removed. Renamed `cullMonsters(int numToCull)` on 2026-11-28.
- `Chunk.calcLighting()` in `Chunk.java`: the loop compiles unchanged. The `mon == null` check can go.
- `Chunk.deleteMonsterIndex(int)` in `Chunk.java`: still a stub today. When written, it ends in `monsters.remove(monsterIndex)`.
- `GameWorld.processWorld()` in `../../../src/main/java/uk/co/jackoftradesltd/middle/game/GameWorld.java`: delete the `compactMonsters(0)` trigger that reads `getMonMax()`. The first trigger is unchanged.
- `GameWorld.processPlayerCleanup()` in `GameWorld.java`: three `getMonsters()` loops compile unchanged. The `null` checks inside can go.
- `MonsterUtils.getCommandMonster()` in `../../../src/main/java/uk/co/jackoftradesltd/middle/monsters/MonsterUtils.java`: compiles unchanged, and no longer throws on an empty slot.
- `GridData.mapInfo(Loc)` in `../../../src/main/java/uk/co/jackoftradesltd/middle/cave/GridData.java`: delete the `getMonMax()` check (section 4).
- `GameEngine.loadGameConstants()` in `../../../src/main/java/uk/co/jackoftradesltd/middle/game/gameengine/GameEngine.java`: the `new Chunk(...)` call loses two arguments.

### Main: Javadoc only

- `Chunk.java`: the class Javadoc (names `deleteMonsterIndex` among the stubs), and every block that names `getMonMax`, `monMax`, "holes", "high-water" or "the array".
- `GridData.java` and `GameWorld.java`: any block that does the same.

### Main: unchanged (read, do not edit)

- `Chunk.squareMonster`, `Chunk.getMonster(Loc)`, `Chunk.deleteMonster(Loc)`, `Chunk.getMonCurrent()`.
- `Target.getTargetMonster`, `Target.setTargetMonster`, `PlayerTimed` (reads `getMonCurrent` and `caveMonster`), `Square.setMon`, `Monster.setMonIndex`.

### Tests: new

- `../../../src/test/java/uk/co/jackoftradesltd/middle/cave/MonsterRosterTest.java`, with the cases in section 6.

### Tests: deleted

- `ChunkMonsterIndexMoveTargetTest.java`, the whole file: `movedTargetFollowsTheMonsterHereWhereCClearsIt`, `compactionKeepsTheTargetHereWhereCClearsIt`, `fixedTargetFollowsTheMonsterHereWhereCZeroesTheIndex`, `movingAnotherMonsterLeavesTheTarget`, `movingWithNoTargetSetsNone`, and its `place` helper. Read it first for anything worth moving to `MonsterRosterTest`.
- `ChunkTrapsAndStubsTest.java`, nested class `Stubs`: `indexMoveFromAnEmptySlotIsIgnored`, `indexMoveMovesAMonster`, `indexMoveOntoItselfIsIgnored`.
- `ChunkTrapsAndStubsTest.java`, nested class `Compaction`, the whole class: `anEmptySlotDropsTheMark`, `slotZeroIsNeverExcised`, `aLiveMonsterIsSkipped`. Replace later with cull-loop cases.

### Tests: changed

- `ChunkGeometryTest.monsterArraySized`: asserts `getMonMax()` and `getMonsters().length`. Rewrite as "a new chunk holds no monsters" (and rename).
- `ChunkMemberAccessTest`: `emptyChunk` (asserts `getMonMax()`), `occupiedSlotsCount`, `clearedSlotFalls` (both set slots by index and set one to `null`), `caveMonsterBoundaries` (uses `getMonsters().length` for "one past the end").
- `ChunkCalcLightingTest`: the helper that places a lit monster, which writes `getMonsters()[index]`.
- `ChunkSquareQueriesTest`: the two helpers `live` and `raceless`, which write `getMonsters()[1]`.
- `GameWorldTest`: the `monster` helper, which writes `getMonsters()[slot]`.
- `PlayerIncCheckTest.caveWithActor`: the reflective `(Monster[]) get(cave, "monsters")` cast. Fails at runtime, not at compile time.
- `TargetTest`: `ordinaryTarget`, `indexComesFromMonster`, `nullResets`, `fixedKeepsGrid`, `fixedNull`, `fixedStillRetargets`, `okayMonsterRefreshesGrid`, `okayMonsterNotVisible`, `okayMonsterNotProjectable`, `okayHallucinating`, `okayThroughTheSetter`. Each writes `level.getMonsters()[n]`.
- Every `new Chunk(` call: 56 calls in 39 files under `../../../src/test`, once the constructor drops two parameters.

### Not on this list, though a search hits them

- `GameConstantsReaderTest.everyLabelSetsItsOwnField` and `GameConstantsGrammarTest` match on the text `monsters` (the constants file label), and `HealthBarTest` matches `getMonMaxHealth`, which is a different method. None depends on the array.
