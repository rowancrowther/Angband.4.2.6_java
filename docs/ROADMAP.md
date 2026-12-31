# Port roadmap

A port of Angband 4.2.6 (C) to Java, as a learning exercise. Chapters are playable milestones — each one ends with
something you can *see working*. Boxes inside are C subsystems (`src/*.c`), ticked as their functions are ported and
tested. Fine detail only exists for the chapter in progress; each new chapter gets its detail when its **map** is
written, not before.

**The method** (full version in Claude's memory, `working-method.md`):

1. **Map first** — before a new subsystem, Rowan writes a half-page map of the C (files, globals, call flow); Claude
   reviews it. No porting until the map survives review.
2. **Port loop** — function at a time. Rowan writes, Claude verifies against the C and the data files, tests are
   Claude's half, box gets ticked.
3. **One design set piece per subsystem** (at most) — a written proposal for a deliberate deviation from C, challenged
   before it's built, verdict recorded after.
4. **Primers on demand** — one-screen concept notes tied to the code at hand.

---

## Chapter 0 — The big map  *DONE*

The whole-game view everything else hangs off. How does C Angband actually run? *DONE*

- [x] **The big map**: Rowan writes it — init chain (`main` → `init_angband` → the parsers), the main loop
  (`play_game` / `run_game_loop` in `game-world.c`), the event system (`game-event.c`), how UI and core talk
  (`cmd-core.c`, `game-input.c`), where the port's registries sit relative to C's globals. Claude reviews against the C.
- [x] Revise the map after review; commit it as `docs/big-map.md`
- [x] Java-side counterpart: one page on how *this* port boots (`Angband.java`, loaders, registries) and where it
  diverges

## Chapter 0.5 — the architecture is amended  *DONE*

The whole architecture is re-written as per Architecture.md & Architecture_migration.md. (DONE)

## Chapter 1 — The game loads its data *DONE*

Every data file in `../lib/gamedata` parses into a registry. C: `parser.c`, `init.c`, `datafile.c`,
`*-init.c`.

- [x] Parser infrastructure (ANTLR grammars + readers + assemblers, 46 readers)
- [x] Object data: object_property, object_base, object, ego_item, artifact, curse, brand, slay, activation
- [x] Monster data: monster_base, monster, pain, summon, blow effects
- [x] Player data: race, class, history, shapes, timed effects, properties
- [x] World data: world, projection, quest, terrain, trap, dungeon_profile, room_template, vault
- [x] UI data: ui_entry, ui_entry_base, ui_entry_renderer
- [x] Loaders wired into one boot sequence (`GameConstants.init()` + `GameEngine.loadGameConstants()`,
  dependency-ordered, INITSTATUS events; 33 of the 37 parsers in C's `pl[]` table, `init.c:4349`)
- [x] Misc data not listed above: constants, flavor, hints, names — all wired
- [x] `chest_trap.txt` — the one real hole: no grammar, no reader, no loader; `ChestTrap.java` is a field-only skeleton
  (C: `chest_trap_parser`)
- [x] `lore.txt` — built but not wired: `LoreReader` + grammar exist, load call commented out in
  `GameConstants`. Lives in the *user* dir and C tolerates its absence — candidate to defer to Chapter 8 with save/load;
  decide and record **260813: Defer to chapter 8**
- [x] Tests for `DungeonProfileReader`, `RoomProfileReader`, `LoreReader` (Claude's half — every other reader has a
  suite)
- [x] Prune this list against reality — audited against the C `pl[]` table 2026-08-13; out of Chapter-1 scope:
  `store.txt` (Ch 8), `ui_knowledge.txt` (UI-side in C), `old_class.txt` (unparsed even by C)

## Chapter 2 — Object knowledge (the rune system) *DONE*

C: `obj-knowledge.c`. Finished 260817. Fine detail and the 2026-08-13 audit live in
`docs/Chapter_2_Roadmap.md`.

- [x] `init_rune` → `Rune.initRunes()` — verified against C; 99 runes, all counts match
- [x] `struct rune` redesign (`RuneVariety` sealed interface) — the design set piece for this subsystem, verdict: paid
  off, killed the off-by-one class entirely
- [x] `rune_note` / `rune_set_note` / `rune_variety` (as instance accessors; list-indexed entry points wait on a
  `getRunes`)
- [x] `c_rune[]`, `rune_group_text[]`, `enum rune_variety` (tables → `CombatRunes`, `RuneGroup`)
- [x] `cleanup_rune` — N/A, garbage collected
- [x] **Fix `lookupObjectProperty` stat/mod bug** — done via the *minimal* fix (the wrapper's equals no longer compares
  the tag, so `lookupObjectProperty` compares it exactly once, as C does); the sealed `ObjectPropertySubject` this
  bullet used to describe was superseded the same day (deferred, not rejected). The 20 red tests pass; full suite green
  2026-08-13. Rationale is in the comment at `ObjectPropertyTypeWrapper.equals`
- [x] `ObjectRegistry.getRunes()` + `max_runes`
- [x] `rune_index` → map-based lookup by `RuneVariety`
- [x] `rune_name` / `rune_desc` → `displayName()` / `description()` on `RuneVariety`
- [X] Canonical-representative lookup (`player_learn_brand`/`_slay`'s scan)
- [x] `player_knows_rune` and the knowledge-application half (needs player object — may defer to Chapter 5)

## Chapter 3 — A character exists *(In progress)*

Roll a character; see their stats. C: `player-birth.c`, `player-calcs.c`, `player.c`,
`player-util.c`, `player-history.c`. *(Map before detail — a pre-map inventory of the existing
`middle/player` scaffold is in `docs/Chapter_3_Roadmap.md`.)*

- [X] Map: the player subsystem
- [X] Character creation (birth)
- [X] Derived stats (`player-calcs` — the big one)
- [X] Player state & timed effects (`player-timed`)

## Chapter 4 — A level exists

Generate a dungeon level and print it. C: `generate.c`, `gen-cave.c`, `gen-room.c`,
`gen-chunk.c`, `gen-util.c`, `gen-monster.c`, `cave.c`, `cave-*.c`. *(Map before detail — the parsing half is already
done in Chapter 1.)*

- [ ] Map: level generation
- [ ] Cave/square data structures
- [ ] Room + cave generation
- [ ] Feature placement, monster/object seeding

## Chapter 5 — You can walk around

The game loop runs; a `@` moves; you can see. C: `game-world.c`, `cmd-core.c`, `cmd-cave.c`,
`game-input.c`, `cave-view.c` (FOV), `player-path.c`, `target.c`.

- [ ] Map: the command/event loop (builds on the big map)
- [ ] Game loop + turn structure
- [ ] Movement commands
- [ ] Window close while a menu is open: C's `WM_CLOSE` case (`main-win.c`) refuses the close when a generated character
  is in a game in progress and `inkey_flag` is unset (the game is not waiting for a command), and tells the player to
  exit any open menus first. `UILoop.java` turns every `WindowCloseRequested` into `SAVE_AND_STOP`. Decided 2026-12-25:
  Chapter 5, because it needs the port's equivalent of `inkey_flag`.
- [ ] Full level map: port `do_cmd_view_map` (`ui-map.c`), and the half of `TermViewMapWin.viewMap` that shows the
  ordinary map when graphics are off (`term_view_map_hook`, `main-win.c`)
- [ ] Clear a terminal's window: `TermXtraWin.termXtraWinClear` is a stub (`Term_xtra_win_clear`, `main-win.c`). C clears
  the window of the current terminal, not always the main one
- [ ] React to changed settings: `TermXtraWin.termXtraWinReact` is a stub. This is the half that applies the colour table
  and resizes the terminals (`Term_xtra_win_react`, `main-win.c`)
- [ ] Wait for an event: `TermXtraWin.termXtraWinEvent` does nothing. With a non-zero value, C waits until an event comes
  and calls `idle_update` (`ui-display.c`) about every 0.2 seconds meanwhile, to animate monsters
  (`Term_xtra_win_event`, `main-win.c`). Needed before C's `Term_inkey` loop (`ui-term.c`) is ported, or it will spin
- [ ] Field of view / light

## Chapter 6 — Monsters live and combat works

Monsters spawn, move, attack; you attack back. C: `mon-make.c`, `mon-move.c`, `mon-attack.c`,
`mon-blows.c`, `mon-timed.c`, `player-attack.c`, `project*.c`, `effects.c`.

- [ ] Map: the monster + combat subsystems
- [ ] Monster creation & AI
- [ ] Melee both directions
- [ ] Projections & effects (the `projection.txt` data finally fires)

## Chapter 7 — Objects in hand

Pick up, wield, use; runes get *learned*. C: `obj-make.c`, `obj-pile.c`, `obj-gear.c`,
`obj-desc.c`, `obj-power.c`, `obj-util.c`, `obj-ignore.c`; the rest of `obj-knowledge.c`.

- [ ] Map: object lifecycle
- [ ] Object generation & piles
    - [ ] Decide `ItemObject.activation`'s shape before porting the `obj-make.c` activation copies and adding its
      setter:
      `ItemObject.activation` is a `List<Activation>` (`ItemObject.java`), `ObjectKind.activations` is a list, but
      `EgoItem.activation` and `Artifact.activation` are single `Activation`s, and C holds one pointer in all four. The
      setter's parameter type depends on the answer. Nothing assigns the field today, so `effectsPower` prices every
      generated item at the kind's power. Source: `docs/ItemObject_round2/summary.md`, out-of-scope point 8 (recorded
        261007)
- [ ] Port `object_to_hit`, `object_to_dam` and `object_to_ac` (`obj-util.c`) as `objectToHit`, `objectToDam` and
  `objectToAc` on `ItemObject`, before porting `object_desc`, and route `object_desc` and the attack code through them.
  Each adds the curse bonuses (`curses[i].obj->to_h`, `->to_d`, `->to_a`, curse indices from 1, non-zero power only) to
  the bare field. They are also called on the known half in `obj-info.c`, `ui-player.c` and `cmd-wizard.c`, so each must
  read `known.curses` when handed a known half. `getToHit`, `getToDam` and `getToAC` stay as they are, since every
  current caller ports a C site that reads the field directly. Source: `docs/ItemObject_round2/summary.md`, out-of-scope
  point 9 (recorded 261007)
- [ ] Port `object_effect` (`obj-util.c`) as `objectEffect` once the activation shape above is settled. It answers
  `obj->activation->effect` when there is an activation and `obj->effect` otherwise, so it cannot be written until
  `activation` has its setter. Callers: `use_aux`, `obj_needs_aim` and the `obj-info.c` effect description. Same source
  (recorded 261007)
- [ ] Inventory/equipment
- [ ] Rune learning end-to-end (closes Chapter 2's deferred half)
- [ ] Call `MagicBook.setSVal()` where the spellbook kinds are registered — C does the lookup and the synthesis together
  in `write_book_kind` (`init.c:208`); until then every book's sval reads 0 (deferred here 260827)
- [ ] Flavour assignment — the port of `flavor_init` (`obj-util.c:154`), deferred here 260827. `flavor.txt` is parsed
  into `MiscRegistry` and each `fixed:` flavour's sval is already resolved by `FlavourKindAssembler`, but nothing ever
  writes `ObjectKind.flavour`, so `getFlavour()` answers null for every kind and every potion is nameless.
  `GameEngineBootstrapTest.flavoursLoadedButNotAttached` asserts the current behaviour and fails the day this lands.
  Four separable pieces, in the order C runs them:
  - [ ] `flavor_assign_fixed` (`obj-util.c:58`) — point each kind at the flavour matching its `(tval, sval)`
  - [ ] `flavor_assign_random` (`obj-util.c:76`) — per tval, draw `randint0(count)` and walk the *remaining* flavours to
    that choice, decrementing the count. Selection without replacement; matching C's colours means matching this loop,
    not merely shuffling the list. Covers ring, amulet, staff, wand, rod, mushroom, potion
  - [ ] Scroll titles — the one piece with a missing dependency: `randname_make` is not ported, though `names.txt` is
    loaded and sits in `MiscRegistry.getNames()`. Then `flavor_assign_random(TV_SCROLL)`
  - [ ] The awareness tail — a kind with no flavour that is not a special artifact starts aware. The port already has
    the right test: `!kind.isSpecialArtifactKind()` is the recorded form of C's `kidx < ordinary_kind_max`
- [ ] Reach the flavour seed — `GameState.seedFlavour` is declared (`GameState.java:61`) with no getter and no setter,
  and `RandomValueUtils` has no counterpart to C's `Rand_quick`, the second RNG `flavor_init` switches to and back out
  of. Both are needed before a savefile can see the same colours twice. Blocks the item above (recorded 260827)
- [ ] `ObjectKind.copy()` dereferences the flavour unguarded (`ObjectKind.java:982`), where a flavour is optional by
  design — C's `memcpy` copies a null pointer happily. Wrong today for every kind, and wrong for the unflavoured ones
  once flavours are attached; the existing copy test passes only because it sets a flavour first (recorded 260827)

## Chapter 8 — The town and persistence

Stores, save, load, die, score. C: `store.c`, `save.c`, `load.c`, `savefile.c`, `score.c`.

- [ ] Map: persistence (a design set piece candidate — the savefile format is a real decision:
  C-compatible or own format?)
- [ ] Stores
- [ ] Save/load
- [ ] Death & scores

## Not being ported

- `main-*.c` front ends, `z-*.c` utilities (Java stdlib covers them), `snd-sdl.c`, wizard/spoiler/stats
  tooling (`wiz-*.c`, `*-spoil.c`, `main-stats.c`) — revisit wizards later if wanted for debugging.

---

*Look-back log — one line per finished stretch, newest first:*

- 2026-08-14: `p->obj_k` split off as `KnownObject` (twelve fields, not a whole `struct object`);
  `player_learn_rune` ported as a record-pattern switch over the sealed `RuneVariety`; brand/slay equivalence-class
  fan-out found missing and fixed; Javadoc over `ElementInfo`, `ItemObject`,
  `KnownObject`, `Player`; 112 tests written (suite 1808, green). Precis: `docs/precis/260814.md`.
- 2026-08-08: `init_rune` ported and verified (99 runes, every count matches C); rune types designed (sealed
  `RuneVariety`); 66 tests written; found real bug in
  `lookupObjectProperty` (stat/mod); comment pass over 14 files.
- 2026-08-07 and earlier: data parsing layer — 49 readers, 61 test suites, registries, loaders (see git log).

---

## Addendum: Things to deal with once main game is working

**Tiles** *(added 2026-12-31)*. The game is played in text characters until then. C: `grafmode.c`, and the tile drawing
in `main-win.c`.

- [ ] Map: tile graphics
- [ ] Graphics modes: read `lib/tiles/list.txt` and keep track of the mode in use (`grafmode.c`)
- [ ] Draw the tiles: `TermPictWin.drawTiles` is a stub
- [ ] React to a changed graphics mode or tile size: the graphics half of `TermXtraWin.termXtraWinReact`, which is a stub
  (`Term_xtra_win_react`, `main-win.c`)
- [ ] Full level map in tiles: the graphics half of `TermViewMapWin.viewMap`, which is a stub (`windows_map`, `main-win.c`)
- [ ] Double-height tiles: `TermDoubleHeightWin.isDoubleHeight` is a stub for `is_dh_tile` (`grafmode.c`), and nothing
  installs it as a hook yet
- [ ] Equipment row in the sidebar: C's `prt_equippy` (`ui-display.c`) draws blanks when a tile is wider or taller than one
  character cell. `PlayerCalcs.redrawStuff` and `HandlersHolder.prtEquippy` leave that check out
