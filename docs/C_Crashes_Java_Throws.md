# C crashes, Java throws

**Date:** 2026-11-26 (amended 2026-11-28: added the `Loc.rand` spread case; amended 2026-11-30: added the `projectionPath` off-level case; amended 2026-12-01: corrected the `Loc.rand` negative-spread description and its pin list; amended 2026-12-01: added the `PointSet.get` out-of-range index case; amended 2026-12-12: added the vault `rows:`/`columns:` before `type:` case, and split it from a `type:` that names no builder; amended 2026-12-15: added the `dice:` or `expr:` before the first `name:` in `chest_trap.txt` case; amended 2026-12-20: added the numeric `equip:` subtype that names no kind in `class.txt`; amended 2026-12-21: added the `name:MAX` and `fail:5:MAX` case in `player_timed.txt`; amended 2026-12-22: added the missing `spell-noun:` case in `realm.txt`; amended 2026-12-22: added the template with no `D:` line in `room_template.txt`; amended 2026-12-31: added the colour tag of 16 letters or more in `TextOut.textOutE`; amended 2027-01-02: added the `code:` that names no backend in `ui_entry_renderer.txt`)

**What this is:** a record of every case where the C source crashes, asserts or has undefined behaviour on an input, and Rowan was asked what Java should do and gave a ruling. Each case says what C does, what Java does, what the ruling was and when, and where the pin and the longer write-up live. It is not a general rule: Rowan has said that no sweeping statement can be made yet, so a case is only listed here once it has been put to them. Cases that were never put to them are listed separately at the end, so they are findable but not mistaken for rulings.

## Standing position

- On 2026-11-18, after the Quest `level:` before `name:` case, Rowan said: "Make the throw/crash an accepted deviation (in fact do it for all cases where C crashes - Java should throw)." That ruling was about data files, and `docs/Accepted_Deviations.md` records it under "Where C crashes, Java throws".
- On 2026-11-26, Rowan said: "In general all times C crashes java should probably fail gracefully. However I can't make it a sweeping statement at this point."
- The two do not contradict while "gracefully" means "with a clear error that names the cause". They would if it came to mean "return a safe value and carry on". That has not been decided, so each case below stands on its own ruling.
- Until a case has a ruling, a port check reports Java's behaviour on a C crash as a finding for Rowan to rule on, not as an accepted difference.

## Cases with a ruling

### A directive before the first `name:` in `quest.txt`

- **C:** `parse_quest_level`, `parse_quest_race` and `parse_quest_number` (`player-quest.c`) read the quest back with `parser_priv` and `assert(q)`. Nothing has replaced the null set by `init_parse_quest`, so the assert fails, or with asserts compiled out the write goes through a null pointer.
- **Java:** the load ends with a `ParseCancellationException` naming the line.
- **Ruling:** throw. Decided 2026-11-18.
- **Pin:** `aDirectiveBeforeTheFirstNameIsRefusedHereWhereCCrashes` in `QuestReaderTest`.
- **Write-up:** `docs/Accepted_Deviations.md`, section "Quest".

### A `resist:` before `effect-type:` in `blow_effects.txt`

- **C:** `parse_eff_resist` (`mon-init.c`) runs `streq` on `effect_type`, which is still the null left by `mem_zalloc`, so `strcmp` runs on a null pointer.
- **Java:** `BlowEffect2Assembler` throws a `DataFileParseException` quoting the `resist:` line and ends the load. It does not resolve the `resist:` after the whole record.
- **Ruling:** throw. Decided 2026-11-17, after a worked example (Type A, Resist 1, Type B, Resist 2, Resist 3) showed the two agree whenever C can load the file. Confirmed under the 2026-11-18 sweeping ruling.
- **Pin:** named in the "Blow effect" entry of `docs/Accepted_Deviations.md`.
- **Write-up:** `docs/Accepted_Deviations.md`, section "Blow effect".

### A directive before the first `name:` in `blow_effects.txt`

- **C:** the handlers assert, or for the three colour lines return `PARSE_ERROR_MISSING_RECORD_HEADER`.
- **Java:** refuses the load and names the line.
- **Ruling:** throw. Covered by the 2026-11-18 ruling above; it is listed in that ruling's "Cases so far".
- **Write-up:** the same "Blow effect" entry as the case above.

### A numeric `base-object:` sval that names no kind in `artifact.txt`

- **C:** `lookup_sval` returns the number and makes no kind, so `lookup_kind` finds nothing. `parse_artifact_weight`, `parse_artifact_cost` and `parse_artifact_graphics` then `assert(k)`. `parse_artifact_act` and `parse_artifact_time` read through the null pointer only when the tval is a light.
- **Java:** throws a `DataFileParseException` naming the directive and its value, for exactly those cases and only when the line is present. A bare numeric sval, and `act:` or `time:` on a tval that is not a light, load as in C.
- **Ruling:** throw. Accepted 2026-11-21 under the 2026-11-18 ruling.
- **Pin:** `aWeightCostOrGraphicsLineOnANumericSvalWithNoKindIsRefusedHereWhereCCrashes` and `anActOrTimeLineOnALightWithANumericSvalAndNoKindIsRefusedHereWhereCCrashes` in `ArtifactNumericSvalTest`.
- **Write-up:** `docs/Accepted_Deviations.md`, section "Artifact".

### A `rows:` or `columns:` before `type:` in `vault.txt`

- **C:** `parse_vault_rows` and `parse_vault_columns` (`generate.c`) run `streq(v->typ, room_builders[i].name)`. `v->typ` is the null left by `mem_zalloc` until a `type:` line sets it, so `strcmp` runs on a null pointer. A `type:` that names no room builder is a different case: it gets as far as `PARSE_ERROR_NO_ROOM_FOUND`, a clean refusal, and `VaultAssembler` refuses that too. A height or width above the builder's cap is `PARSE_ERROR_VAULT_TOO_BIG`.
- **Java:** `VaultAssembler.parseRows` and `parseColumns` throw a `DataFileParseException` naming the line and the value, and the load ends. A later `type:` does not rescue the record. The two states have their own messages, because `assemble` keeps the text of the latest `type:` beside the vault (C keeps it in `v->typ`), and the vault's own type is null in both:
  - no `type:` yet, the crash: "a row directive before a type directive" or "a column directive before a type directive";
  - a `type:` that matched no builder, `PARSE_ERROR_NO_ROOM_FOUND`: "an unknown room type directive".
  - The number is checked first, as in C, so a negative `rows:` or `columns:` is refused as negative whichever state the type is in.
- **Ruling:** throw. Not put to Rowan as a case of its own; it follows the 2026-11-18 ruling on data files, as the Artifact case above does. Recorded 2026-12-12 during the `VaultReader` onceover, for Rowan to confirm.
- **Reach:** none from shipped data, where every record gives `type:` before `rows:`. A hand-edited file only.
- **Pin:** `aTypeAfterRowsOrColumnsIsRefusedHereWhereCCrashes` in `VaultReaderTest`, with `rowsBeforeTheTypeEndTheLoad`, `columnsBeforeTheTypeEndTheLoad` and `aTypeNeverGivenIsRefusedHereWhereCCrashes` in `VaultAssemblerTest` for the hand-built records. The unknown-name case beside it is pinned by `anUnknownTypeIsReportedAtTheRowsOrColumnsLineAsUnknown` and `anUnknownTypeAfterAGoodOneEndsTheLoadAtRows`, and the number-first order by `aNegativeNumberIsRefusedBeforeTheTypeIsLookedAt`.
- **Write-up:** the class Javadoc and the `assemble`, `parseRows` and `parseColumns` Javadoc of `VaultAssembler.java`. There is no `docs/Accepted_Deviations.md` entry.

### A `dice:` or `expr:` before the first `name:` in `chest_trap.txt`

- **C:** `parse_chest_trap_dice` and `parse_chest_trap_expr` (`obj-chest.c`) read `t->effect` from `parser_priv` and only then test `if (!t)`. `init_parse_chest_trap` starts `parser_priv` at null and only `parse_chest_trap_name` replaces it, so with no `name:` yet the read goes through a null pointer: undefined behaviour, in practice a crash. The other seven directives (`code:`, `level:`, `effect:`, `destroy:`, `magic:`, `msg:`, `msg-death:`) test `t` first and answer `PARSE_ERROR_MISSING_RECORD_HEADER`, a clean refusal.
- **Java:** `ChestTrapGrammar.g4` lets only `name:` open a record, so a `dice:` or `expr:` ahead of the first `name:` is a syntax error, and `ChestTrapReader` throws a `ParseCancellationException` before the assembler runs. The exception message is a fixed pointer to the error log; the log names the line. The other seven directives are refused the same way, as in C. Comments and blank lines ahead of the first `name:` load in both.
- **Ruling:** throw. Put to Rowan on 2026-12-15 in the `/port ChestTrapParseRecord.java` report, and recorded here, with its pin, at their request. It follows the 2026-11-18 ruling on data files.
- **Reach:** none from shipped data, where the first line after the header comments is `name:locked`. A hand-edited file only.
- **Pin:** `aDiceOrExprBeforeTheFirstNameIsRefusedHereWhereCCrashes` in `ChestTrapReaderTest`, which tries each line first in the file and after a comment and a blank line. `aDirectiveBeforeAnyNameIsRefusedAsInC` pins the clean-refusal side and `commentsAndBlankLinesAreSkipped` the legal side.
- **Write-up:** `docs/Accepted_Deviations.md`, section "Chest trap", and the Javadoc of the pin.

### A zero denominator in `Rational`

- **C:** `my_rational_construct` (`z-util.c`) asserts on a zero denominator.
- **Java:** `Rational` throws `IllegalArgumentException`.
- **Ruling:** throw, as one part of a larger accepted entry. Accepted 2026-10-14, before the 2026-11-18 ruling, and the crash was not put to Rowan on its own.
- **Reach:** none from the game. C's callers work on dice, counts and turn figures.
- **Write-up:** `docs/Accepted_Deviations.md`, section "Rational".

### An unresolved `fallback:` in `summon.txt`

- **C:** `finish_parse_summon` and `summon_name_to_idx` (`mon-summon.c`). `summons` ends in a blank slot whose `name` is null, so a fallback name that matches nothing reaches `strcmp(name, NULL)`: undefined behaviour, in practice a crash.
- **Java:** `SummonAssembler` keeps the summon, leaves its fallback `null` and reports nothing.
- **Ruling:** do not throw. Rowan chose "Option 1 - complete the port" on 2026-11-07, after the old account ("C stores -1 silently") was shown to be wrong. This is the one case where Java does not throw, and it predates the 2026-11-18 ruling.
- **Open:** `docs/Accepted_Deviations.md` still says to decide whether this one should throw. It has not been decided.
- **Write-up:** `docs/Accepted_Deviations.md`, section "Summon", and `docs/Assembler_Issues.md`.

### A `Chunk` path that ends off the level, in `ChunkUtils.isProjectable`

- **C:** `projectable` (`project.c`) calls `square_ispassable` on the last grid of the traced path, and that function asserts the grid is in bounds. `project_path` saves a grid before it tests it, so on a level whose outermost ring is open ground the last grid is one past the edge and C halts.
- **Java:** `ChunkUtils.isProjectable` checks `Chunk.inBounds` on the last grid, logs at `fatal` level and throws `IllegalArgumentException` giving the row and column. A last grid on the edge ring is in bounds and is tested as usual.
- **Ruling:** throw with a clear message, not a silent `false`. Put to Rowan on 2026-11-26 and written into `ChunkUtils.java` by them. This is the first case that is a runtime path and not a data file, so the 2026-11-18 ruling did not cover it.
- **Reach:** none from `PROJECT_NONE` calls on a real level, where the outer ring is solid wall and ends the trace inside the level. `PROJECT_ROCK` skips that wall test, so with `PROJECT_THRU` (or an off-level `toGrid`) the trace can pass a solid edge and the throw fires. The only caller today, `Target.targetable`, passes `PROJECT_NONE`. Test fixtures with an open edge reach it freely.
- **Pin:** `offLevelLastGridThrowsIllegalArgumentHereWhereCCrashes` in `ChunkUtilsIsProjectableTest`, with `edgeRingLastGridIsNotAnError` for the in-bounds side.
- **Write-up:** the `isProjectable` Javadoc in `ChunkUtils.java`. There is no `docs/Accepted_Deviations.md` entry; Rowan asked for this document instead.

### A `PROJECT_STOP` path that walks off the level, in `ChunkUtils.projectionPath`

- **C:** `project_path` (`project.c`) saves each grid before it tests it. Under `PROJECT_STOP` it then reads `square(c, loc(x, y))->mon`, and `square()` (`cave-square.c`) asserts the grid is in bounds. Without `PROJECT_ROCK` the wall test ends the path first, because `square_isprojectable` answers false off the level, so the assert is reached only with `PROJECT_ROCK` and `PROJECT_STOP` together.
- **Java:** `ChunkUtils.projectionPath` looks the square up before the grid is saved and tests it for `null` only inside the `PROJECT_STOP` block, once in each of the vertical, horizontal and diagonal branches. A `null` square is logged at `fatal` level and throws `IndexOutOfBoundsException`, whose message names the branch and gives the grid's row and column. Every other path through the loop saves the off-level grid and stops as in C.
- **Ruling:** throw. Written into `ChunkUtils.java` by Rowan on 2026-11-30 and recorded here at their request. It follows the 2026-11-26 `isProjectable` ruling above, which is a runtime path too. The exception type differs: that case throws `IllegalArgumentException`, this one `IndexOutOfBoundsException`.
- **Reach:** none from the game. No Java caller passes `PROJECT_ROCK`; C's one caller that does, in `mon-move.c`, is not ported and does not pass `PROJECT_STOP`.
- **Pin:** `horizontalThrowsHereWhereCCrashes`, `verticalThrowsHereWhereCCrashes` and `diagonalThrowsHereWhereCCrashes` in `ChunkUtilsProjectionPathTest`, with `wallTestEndsPath` and `rockAlonePassesTheEdge` for the legal side.
- **Write-up:** the `projectionPath` Javadoc in `ChunkUtils.java`. There is no `docs/Accepted_Deviations.md` entry, as with the `isProjectable` case.

### A negative or oversized spread in `Loc.rand`

- **C:** `rand_loc` (`z-type.c`) hands each spread to the macro `rand_spread` (`z-rand.h`), which calls `randint0(1 + D + D)`, and that reaches `Rand_div` (`z-rand.c`). A negative spread from -1 down to `-0x78000000` makes the bound negative, and as a `uint32_t` it is huge, so `assert(m <= 0x10000000)` fails. The same assert fails for a spread of `0x08000000` or more. With asserts compiled out, the comment in `Rand_div` says division by zero results. A spread of `-0x78000001` or below, down to `Integer.MIN_VALUE`, is different: the `int` arithmetic in `1 + D + D` overflows, the bound wraps to `0x10000000` or less (1 for `Integer.MIN_VALUE`), the assert passes, and C returns a coordinate wrapped by signed overflow, which is undefined behaviour. That is not a crash, but it is not a usable answer either.
- **Java:** `Loc.rand` refuses every negative spread on either axis, `Integer.MIN_VALUE` included, before it draws anything, logs at `fatal` level and throws `IllegalArgumentException` giving both spreads. A spread whose bound is past `0x10000000` is refused by `RandomValueUtils.randDiv` with an `IllegalArgumentException`, whose message does not name the spread. A spread of 0 is not an error in either language: it gives the coordinate back and draws nothing.
- **Ruling:** throw. Put to Rowan on 2026-11-28 and recorded here at their request. This is the second case that is a runtime path and not a data file, so the 2026-11-18 ruling did not cover it.
- **Pin:** `aNegativeSpreadOnEitherAxisIsRefusedHereWhereCCrashes` for negative spreads where the assert fires, `aNegativeSpreadWhoseBoundWrapsBackIntoRangeIsStillRefusedHere` for the `-0x78000000` edge and `Integer.MIN_VALUE`, and `aSpreadWhoseBoundPassesTheGeneratorLimitIsRefusedHereWhereCCrashes` and `aSpreadWhoseBoundOverflowsIntIsRefusedHereWhereCCrashes` for the two ways a positive spread passes the limit, all in `LocTest`. `aRefusedSpreadConsumesNoDrawEvenWhenOnlyTheYSpreadIsBad` pins the ordering of the guard, `aZeroSpreadConsumesNothingFromTheRandomStream` and `theLargestSpreadTheGeneratorAcceptsStaysWithinItsRange` pin the legal side, and `anOversizedYSpreadIsRefusedOnlyAfterTheXDrawIsConsumed` pins the Java draw order, which C does not fix.
- **Write-up:** the `rand` Javadoc in `Loc.java`. There is no `docs/Accepted_Deviations.md` entry, as with the `ChunkUtils` case.

### An index outside the set in `PointSet.get`

- **C:** `struct point_set` has no read function. Callers such as `target_pick` (`target.c`) and `cave_light`, `cave_unlight` and `light_room` (`cave-map.c`) read `ps->pts[i]` directly, with `point_set_size` or `ps->n` as the loop bound. Nothing checks the index. A read at or past `n` gets a slot nobody has written, and a read below 0 or past the allocation is undefined behaviour, in practice a stray read or a crash. This is not an `assert`.
- **Java:** `PointSet.get` logs at `fatal` level and throws `IndexOutOfBoundsException` for any index below 0 or not less than `size()`. The message names the index. `ArrayList.get` would throw for the same indexes; the explicit check is there to log.
- **Ruling:** throw, with a visible message. Rowan wrote the check and the logging into `PointSet.java` on 2026-12-01 and asked for it to be recorded here. It follows the `Loc.rand`, `isProjectable` and `projectionPath` rulings above, which are runtime paths too.
- **Reach:** none from a correct caller. Every C loop bounds its index by the set's size, so the throw can only fire on a porting error.
- **Pin:** `anIndexOutsideTheSetIsRefusedHereWhereCCrashes` in `PointSetTest`, covering the empty set, -1, the size and one past it, with `theLastValidIndexIsNotAnError` and `anIndexedLoopVisitsGridsAddedWhileItRuns` for the legal side.
- **Write-up:** the `get` Javadoc in `PointSet.java`. There is no `docs/Accepted_Deviations.md` entry, as with the other runtime-path cases.

### A numeric `equip:` subtype that names no kind in `class.txt`

- **C:** `parse_class_equip` (`init.c`) takes the subtype from `lookup_sval` (`obj-util.c`), which returns a number without looking for a kind, so `equip:sword:99:1:1:none` loads. The failure comes at birth: `player_outfit` (`player-birth.c`) calls `lookup_kind`, which finds nothing, and then `assert(kind)`.
- **Java:** `ClassEquipAssembler.assemble` throws a `DataFileParseException` at load, naming the line, the file and the subtype text.
- **Ruling:** throw at load, not at birth. Decided 2026-12-20, on the onceover of `ClassEquipAssembler.java`.
- **Reach:** none in the shipped `class.txt`, which names every subtype.
- **Pin:** `aNumericSvalNamingNoKindIsRefusedHereWhereCCrashes` in `ClassEquipAssemblerTest`.
- **Write-up:** the class and `assemble` Javadoc in `ClassEquipAssembler.java`. There is no `docs/Accepted_Deviations.md` entry, as with the other runtime-path cases.

### A `name:MAX` or a `fail:5:MAX` in `player_timed.txt`

- **C:** both lines read `list_timed_effect_names` (`player-timed.c`), which ends in `"MAX"`, so `MAX` is accepted at parse time.
  - `parse_player_timed_name` sets `ps->t = &timed_effects[TMD_MAX]`, one element past the static array. Every later directive of that record writes through it, out of bounds, and the cleanup loop stops at `TMD_MAX`, so none of it is freed.
  - `parse_player_timed_fail` stores the index `TMD_MAX`. `player_inc_check` then runs `assert(f->idx >= 0 && f->idx < TMD_MAX)` when it reaches that entry, which aborts in an assert build. With asserts compiled out it reads `p->timed[TMD_MAX]`, one `int16_t` past an array allocated with exactly `TMD_MAX` entries. The other readers of the chain (`mon-spell.c`, `effects-info.c`) ignore the index.
- **Java:** `PlayerTimedAssembler.assemble` refuses `MAX` for both, through `TimedEffect.lookupNoSentinel`, with a `DataFileParseException` naming the line, the file and the value. `NONE` is refused too, which is not a deviation because C's list holds no `NONE`. `TimedEffect.lookup` still finds `MAX` for its other callers (the 2026-12-06 sentinel ruling), and C's own `timed_name_to_idx` refuses it, so the effect-name path in `effects.c` is a separate matter.
- **Ruling:** throw. Decided 2026-12-21, on the onceover of `PlayerTimedAssembler.java`.
- **Reach:** none in the shipped `player_timed.txt`. Hand-edited and modded files only.
- **Pin:** `aNameOfMaxIsRefusedHereWhereCCrashes` and `aFailFiveOfMaxIsRefusedHereWhereCCrashes` in `PlayerTimedAssemblerTest`.
- **Write-up:** the class and `assemble` Javadoc in `PlayerTimedAssembler.java`. There is no `docs/Accepted_Deviations.md` entry, as with the other runtime-path cases.

### A realm with no `spell-noun:` line in `realm.txt`

- **C:** `parse_realm_name` (`init.c`) zero-fills the realm, so with no `spell-noun:` line the noun stays `NULL` and the file loads. `calc_spells` (`player-calcs.c`) later runs `my_strcpy(buf, r->spell_noun, ...)` when the number of spells a character can learn changes to anything but zero, and `my_strcpy` (`z-util.c`) calls `strlen` on the `NULL`. Compiled and run on 2026-12-22, `my_strcpy` with a `NULL` source is a segmentation fault.
- **Java:** `RealmAssembler.assemble` throws a `DataFileParseException` that names the line of the realm's `name:` and the file, and says "has an empty spell noun value".
- **Ruling:** throw. Decided 2026-12-22, on the onceover of `RealmAssembler.java`. The check on a missing `book-noun:` was dropped the same day, because C never reads that text, and a missing `verb:` gets a default (`docs/Accepted_Deviations.md`, "Realm").
- **Reach:** none in the shipped `realm.txt`. Hand-edited and modded files only.
- **Pin:** `aRealmWithNoSpellNounIsRefusedHereWhereCCrashes` in `RealmReaderTest`.
- **Write-up:** the class Javadoc in `RealmAssembler.java`.

### A template with no `D:` line in `room_template.txt`

- **C:** `parse_room_name` (`generate.c`) zero-fills the template, so with no `D:` line `text` stays `NULL` and the file loads. When the room is built, the loop in `build_room_template` (`gen-room.c`) tests `dy < ymax && *t`, so it reads through the `NULL` if the stored row count is above 0. Read from the source, not run.
  - `rows:3`    C loads, then crashes building the room; Java refuses
  - `rows:0`, `rows:256` (stored as 0) or no `rows:` line    C loads and does not crash; Java refuses
- **Java:** `RoomProfileAssembler.assemble` throws a `DataFileParseException` that names the line of the record's `name:` and the file, and says "has no map 'D:' lines", whatever the row count.
- **Ruling:** throw, for every row count. Decided 2026-12-22, on the port check of `RoomProfileAssembler.java`: a record with no `D:` lines contains no information. The row count of 0 is an accepted deviation, because C does not crash there.
- **Reach:** none in the shipped `room_template.txt`. Hand-edited and modded files only.
- **Pin:** `noLayoutWithRowsIsRefusedHereWhereCCrashes` in `RoomProfileAssemblerTest` and `aRecordWithNoMapIsRefusedHereWhereCCrashes` in `RoomProfileReaderTest`.
- **Write-up:** the class Javadoc in `RoomProfileAssembler.java`, and `docs/Accepted_Deviations.md`, section "Room template", for the row count of 0.

### A colour tag of 16 letters or more, in `TextOut.textOutE`

- **C:** `text_out_e` (`z-textblock.c`) copies the tag into a `char tagbuffer[16]` after `assert(taglen < 16)`, so a longer tag ends the game. With asserts compiled out, the copy runs past the end of the buffer. Read from the source, not run.
  - `{abcdefghijklmnop}text{/}`    C stops, Java prints "text" in white
- **Java:** `TextOut.textOutE` has no limit on the length of a tag. A tag that names no colour is white.
- **Ruling:** do not throw; print in white. Decided 2026-12-31, on the onceover of `TextOut.java`: a wrong colour name should not stop the display.
- **Reach:** none in the shipped text. Hand-edited and modded files only.
- **Pin:** `aTagOfSixteenLettersIsWhiteHereWhereCCrashes` in `TextOutETest`.
- **Write-up:** `docs/Accepted_Deviations.md`, section "Coloured text".

### A `code:` that names no backend in `ui_entry_renderer.txt`

- **C:** `lookup_backend_by_name` (`ui-entry-renderers.c`) loops over every element of `backend_names`, and the last one is the `NULL` that ends the list. A name that matches none of the six backends therefore reaches `strcmp` with a `NULL`. Compiled and run on 2027-01-02, `NOTACODE` is a segmentation fault. The `return 0` after the loop, which `parse_renderer_code` turns into `PARSE_ERROR_INVALID_VALUE`, is never reached.
  - `code:NOTACODE`, `code:NONE`, or a real name in the wrong case    C crashes, Java refuses
- **Java:** `UIEntryRendererAssembler.assemble` throws a `DataFileParseException` that names the line of the record's `name:`, the file and the value.
- **Ruling:** throw. Decided 2027-01-02, on the onceover of `UIEntryRendererAssembler.java`.
- **Reach:** none in the shipped `ui_entry_renderer.txt`. Hand-edited and modded files only.
- **Pin:** `anUnknownCodeIsRefusedHereWhereCCrashes` in `UIEntryRendererAssemblerTest`.
- **Write-up:** the class Javadoc in `UIEntryRendererAssembler.java`.

## Cases where C does not crash in Java's terms yet

### Short pain entries in `monster_pain.txt`

- **C:** `get_message_text` reads a null slot when a pain entry has fewer than seven messages and a message is asked for. `parse_pain_message` itself only refuses an eighth line.
- **Java:** `PainAssembler` accepts the short entry and pads the list with `null`. Nothing in Java reads a pain message yet, so the crash has no counterpart.
- **Ruling:** copy C and accept the record. Rowan chose "Option A" on 2026-10-28.
- **Revisit:** when `get_message_text` is ported, a null slot will need a decision of its own.

## Not put to Rowan

### A `cycle-color:` before any `cycle:` in `visuals.txt`

- **C:** reads `cycles[0]`, which is null, so it crashes.
- **Java:** refuses the input as a syntax error (`ParseCancellationException`), because `VisualsGrammar.g4` only lets a `cycle-color:` follow a `cycle:` header. Re-checked 2026-12-12 during the `VisualsReader.java` port check.
- **Pin:** `VisualsReaderTest.aCycleColourBeforeAnyCycleIsAHardErrorHereWhereCCrashes`.
- **Status:** listed in the "Cases so far" of the 2026-11-18 ruling, but never put to Rowan as a case. It has a pin now but no ruling.
