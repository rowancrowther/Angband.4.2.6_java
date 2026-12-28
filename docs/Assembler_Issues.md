# Assembler issues

Differences between the Java assemblers and the C data-file handlers they replace, and gaps in their Javadoc. Found
during reader ports (`docs/ReaderPort.md`) and left for the separate assembler pass. All assembler paths are under
`src/main/java/uk/co/jackoftradesltd/backend/parser/`.

Last checked against the code on 2026-11-24. The file runs in four blocks: the open `ObjectProperty` and `Projection` entries,
the other open entries, the closed `ObjectProperty` and `Projection` entries, then every other closed entry in its original
order. The entries closed on 2026-11-24 were checked by reading the assembler or its Javadoc that day, and each says which.

# Open: `ObjectProperty` and `Projection`

## `objectproperty/ObjectPropertyAssembler.java`: the sentinel codes resolve, and a missing `code:` skips the record

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. Partly fixed 26-11-24: see the last bullet.

- `parse_object_property_code` in `obj-init.c` looks the code up with `code_index_in_array` in `datafile.c`, an exact match
  against `obj_mods` (the five stats and eleven modifiers, no `NONE` or `MAX`), `obj_flags` (which starts with `NONE` and
  has no maximum) or `element_names` (neither). Anything else is `PARSE_ERROR_INVALID_OBJ_PROP_CODE`.
- `ObjectPropertyAssembler.java:120`, `:124` and `:129` use `valueOf("OM_" + code)`, `valueOf("OF_" + code)` and
  `valueOf("ELEM_" + code)`, which also find `OM_NONE`, `OM_MAX`, `OF_MAX`, `ELEM_NONE` and `ELEM_MAX`. So `code:NONE` on a
  stat, modifier, resistance, vulnerability, immunity or ignore, and `code:MAX` on anything, load here and fail in C. Only
  `code:NONE` on a flag is valid in both.
- The other way round: a record with no `code:` line is valid in C, where `index` stays 0 (`STR` for a stat). Here the code
  is `""`, `valueOf("OM_")` throws, and the record is skipped with `"has an invalid code: "`, an empty code in the message.
- `ObjectPropertyReaderTest.sentinelCodesAreAcceptedHereWhereCRejectsAllButFlagNone` and
  `aRecordWithNoCodeIsSkippedHereWhereCHoldsIndexZero` pin both.
- None on the shipped data: all 79 records carry a real code.
- Checked 2026-11-24: `ObjectPropertyAssembler.java` has moved to `unused/`, and `ObjectProperty2Assembler.java` replaces it. The
  new one refuses `OM_NONE`, `OM_MAX`, `ELEM_NONE` and `ELEM_MAX` (`ObjectProperty2Assembler.java:648` and `:677`). What it does
  with `code:MAX` on a flag, and with a record that has no `code:` line, was not read. Open for those two.

## `objectproperty/ObjectPropertyAssembler.java` and `ObjectPropertyParseRecord.java`: Javadoc says the assembler looks `bindui:` up in the UI-entry registry, it does not

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. Not fixed. Checked 2026-11-24: both files have moved to `unused/`. `ObjectProperty2Assembler.java` has a paragraph on the UI
binding (`:91`); whether it still says the assembler looks `bindui:` up in the UI-entry registry was not read, and neither were
`ObjectDataLoader.loadObjectProperties` or `GameConstants.java`.

- `ObjectPropertyParseRecord.java` says the assembler turns the raw strings into the typed property, "looking the
  `bindui` target up in the UI-entry registry". `ObjectPropertyAssembler.java` has that call commented out
  (`// UIEntry uientry = UIRegistry.getUIEntry(uiEntryName);`) and stores the name in an `ObjectProperty.UIBinding`
  instead. `ObjectPropertyReaderTest`'s own class block already says so.
- `ObjectDataLoader.loadObjectProperties` still says it "must run after the UI entries, which the property assembler
  resolves `bindui` targets against", and `GameConstants.java` marks the call "Dependent on UIEntry". Neither is true while
  the lookup is commented out.
- C binds at parse time, using the `prop->index` the record has reached, so a `bindui:` written before `code:` binds index 0.
  The port stores the binding with the whole property, so the order of the two lines does not matter.
- Not a behaviour difference in the shipped file; recorded here because the fix is in the Javadoc.

## `projection/ProjectionAssembler.java`: a `numerator:`, `divisor:` or `damage-cap:` above 2147483647 drops the record

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. Not fixed. Checked 2026-11-24: the three numbers are still read through `ParseUtils.parseIntString` (`ProjectionAssembler.java:233`,
`:267`, `:283`), so the difference stands as the out-of-`int`-range refusal accepted 261027. `docs/Accepted_Deviations.md` has no
Projection entry of its own, and what `parseIntString` does on overflow was not read this date. Open until that entry is made.

- C reads these with `parser_getuint` and stores the result in an `int` field, so 2147483648 is kept (as a negative number) and
  nothing is refused above that.
- `ProjectionAssembler.java:147`, `:182` and `:201` use `Integer.parseInt`, so the value is an `"invalid ..."` error and the
  record is skipped. A skipped `type:element` record then fails the file ("Invalid number of elements").
- `ProjectionReaderTest.aNumeratorAboveIntMaxDropsTheRecordAndFailsTheFileWhereCReadsAnUnsignedInt` pins it for `numerator:`.
- None on the shipped data, where the largest figure is the 1600 damage cap.

# Open: everything else

## `slay/SlayAssembler.java`: no 254-slay limit

Found 2026-12-28 during the `/onceover` of the object readers. Not fixed: parked the same day, see `docs/Parked.md`.

- `finish_parse_slay` in `obj-init.c` counts the slays, stops at 254 and returns `PARSE_ERROR_TOO_MANY_ENTRIES` for a file
  with more, which ends the load.
- `SlayAssembler.java` has no limit, and `ObjectDataLoader.loadSlays` documents that it applies none, so files of 255 and
  300 slays both load in full (run through `SlayReader` on 2026-12-28).
- `SlayReaderTest.twoHundredFiftyFourSlaysLoadAsInC` pins the last count C takes, and the `@Disabled`
  `theTwoHundredFiftyFifthSlayStopsTheLoadAsInC` is to be enabled with the fix.
- None on the shipped data, which has 11. The same limit is in place in `BrandAssembler.java` and `CurseAssembler.java`.

## `itemobject/ItemObjectAssembler.java` and `ArtifactAssembler.java`: a tval with no `object_base.txt` record has a `null` base, C has a zeroed one

Found 2026-11-07 during `/port` of the open assemblers. Not fixed. Line numbers refreshed 2026-11-24.

- C: `kb_info` is zero-filled for every tval, so `type:` on a valid tval the file never declares still gives the kind `&kb_info[tval]`. Its `num_svals` counts up and the kind gets a real sval. An artifact's `base-object:` on that tval loads too.
- Java: `ObjectRegistry.getBaseFromTVal` answers `null`. `ItemObjectAssembler.java:195` then registers the kind as base-less (sval 0, no counter), and `ArtifactAssembler.java:440-446` refuses the record as an unknown object type.
- None on the shipped data, where `object_base.txt` declares every tval that `object.txt` and `artifact.txt` use.

# Closed: `ObjectProperty` and `Projection`

## `objectproperty/ObjectPropertyAssembler.java`: a `subtype:` on a record that is not a flag is refused, C stores it

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ObjectPropertyAssembler.java` has moved to `unused/`. Its replacement, `ObjectProperty2Assembler.java`, stores a `subtype:` on any kind of property (comment at `:517-521`). The bullets below describe the state before the fix.]

- `parse_object_property_subtype` in `obj-init.c` sets `prop->subtype` on whatever record is current. The data-file comment
  says only flags use it, but nothing checks.
- `ObjectPropertyAssembler.java:94` adds `"a subtype on a non flag type"` to the soft errors and skips the record, so
  `type:stat` with `subtype:sustain` loads in C and is lost here.
- `ObjectPropertyReaderTest.aSubtypeOnANonFlagIsASoftErrorHereWhereCAcceptsIt` pins it.
- None on the shipped data: all 38 subtypes are on flags.

## `objectproperty/ObjectPropertyAssembler.java`: `bindui:` aux is true for any text but exactly `0`, C tests the number

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ObjectPropertyAssembler.java` has moved to `unused/`. Its replacement, `ObjectProperty2Assembler.java`, reads the aux figure through `ParseUtils.isTrue` (Javadoc at `:930-936`). The bullets below describe the state before the fix.]

- `parse_object_property_bindui` in `obj-init.c` runs `bool isaux = (parser_getint(p, "aux") != 0)`. `strtol` reads `00`
  and `-0` as zero, so both are false.
- `ObjectPropertyAssembler.java:196`: `boolean isAux = !record.aux().equals("0")` compares the raw text, so both are true.
- `ObjectPropertyReaderTest.anAuxWrittenAsZeroOtherThanPlainZeroIsTrueHereWhereCReadsFalse` pins it.
- None on the shipped data, which has only `0` and `1`. Same family as the `ActivationAssembler.java` `aim:` entry above.

## `objectproperty/ObjectPropertyAssembler.java`: an unknown `type-mult:` tval keeps the record, every other bad field skips it

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: the `type-mult:` loop in `ObjectPropertyAssembler.java` throws `DataFileParseException` for a tval that resolves to nothing, so the load ends as C's `PARSE_ERROR_UNRECOGNISED_TVAL` does. `ObjectPropertyReaderTest.anUnknownTypeMultTvalEndsTheLoad` passes. The bullets below describe the state before the fix.]

- `parse_object_property_type_mult` returns `PARSE_ERROR_UNRECOGNISED_TVAL`, fatal in C. The assembler's usual rule for a bad
  field is `continue` out to the next record.
- `ObjectPropertyAssembler.java:175` and the `NumberFormatException` catch after it add the error and carry on with the next
  `type-mult:` line, because the `continue` is inside the loop over the record's lines. The record is kept without that line.
- `ObjectPropertyReaderTest.anUnknownTypeMultTvalIsASoftErrorThatKeepsTheRecord` pins it.
- Also in that method: the `default ->` branch of the `code:` switch (`ObjectPropertyAssembler.java:132`) can never run,
  because an unknown, `NONE` or `MAX` type has already skipped the record above it.

## `projection/ProjectionAssembler.java`: a line left out is `""`, C holds `NULL`

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: `ProjectionGrammar.g4` fills all 15 slots with `null`, and `ProjectionAssembler.java` tests the optional numeric fields and `msgt` with `!= null` (an absent `msgt` gives `MSG_GENERIC`), so a line left out holds `null` as in C. `ProjectionReaderTest`, `ProjectionAssemblerTest` and `ProjectionGrammarTest` pass with the flipped tests and the full suite is green. The bullets below describe the state before the fix; the pinning test is now `aLineLeftOutIsNullAsCHoldsNull`.]

- `parse_projection_code` zero-fills the record with `mem_zalloc`, so a projection with no `name:`, `player-desc:` or
  `lash-desc:` has `NULL` in that field (the shipped file has 25 `name:`, 27 `player-desc:` and 23 `lash-desc:` lines in 56 records).
- `ProjectionAssembler.java:139-143` copies `record.name()`, `playerDesc()` and `lashDesc()` as they come, and the grammar fills
  an absent directive with `""`. So `Projection.getName()` answers `""` where C has no name.
- `ProjectionReaderTest.aLineLeftOutIsAnEmptyStringWhereCHoldsNull` pins it.
- Same family as the `ActivationAssembler.java` entry above. Anything that tests for "no name" has to test for empty.

## `projection/ProjectionAssembler.java`: `msgt:NONE` is accepted, and a numeric `msgt:` is one constant late

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ProjectionAssembler.java:292` gives `MSG_GENERIC` for an absent `msgt:` and `:489` resolves any other through `MessageType.lookupByName`, so `NONE` is refused and a number counts from `GENERIC`. The bullets below describe the state before the fix.]

- `message_lookup_by_name` in `message.c` compares the text with the names built from `list-message.h` (`GENERIC` first, `MAX`
  last, no `NONE`), or takes a number below `MSG_MAX`, which is 153.
- `ProjectionAssembler.java:404` is `MessageType.valueOf("MSG_" + ...)`, so `msgt:NONE` gives `MSG_NONE`, an enum constant C
  does not have (an accepted divergence for the constant itself, but here it makes a line load that C rejects).
- `ProjectionAssembler.java:411` is `MessageType.values()[msgOrdinal]`, and `MSG_NONE` takes ordinal 0, so `msgt:0` is
  `MSG_NONE` (C: `GENERIC`), `msgt:1` is `MSG_GENERIC` (C: `BIRTH`), and 153, which C rejects, is `MSG_SCRAMBLE`. The upper bound
  at `:406` uses `MSG_MAX.ordinal()`, which is one higher than C's `MSG_MAX` for the same reason.
- A data file cannot reach the numeric path today (`ProjectionLexer.g4` only lexes upper-case names; see `grammar_issues.md`), so
  only the `NONE` case shows through the reader. `ProjectionReaderTest.msgtNoneIsAcceptedWhereCHasNoSuchName` and
  `ProjectionAssemblerTest.numericMsgtIsOneConstantLateAndOneNumberTooWideWhereCCountsFromGeneric` pin them.
- `ProjectionAssemblerTest.numericMsgtBoundsFollowMsgMax` already encodes the shifted bound as correct.
- Same family as the `BlowMethodAssembler.java` entry above.

## `projection/ProjectionAssembler.java` and `GrammarDriver.java`: a misplaced element gives no projections and no error, and the loader carries on

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-21: `ProjectionAssembler.java` throws `DataFileParseException` for an unknown, empty or misplaced code in the first 25 records, an empty code anywhere, and an element count other than 25. `GrammarDriver.java` catches only `IOException` and `ParseCancellationException`, so the exception leaves `ProjectionReader.parseWithResults` and `WorldDataLoader.loadProjections` with the position, the ordinal and the errors gathered so far in its message, and the registry is never touched. No other assembler throws `ParseCancellationException`; the only throw is `ParseErrors.throwIfAny`, which `GrammarDriver.java` catches and answers with the parser's messages. The bullets below describe the state before the fix; the pinning tests are now `ProjectionReaderTest.aSwappedElementBlockStopsTheLoadWithTheMismatchInTheMessage` and `ProjectionAssemblerTest.swappedElementsStopTheLoadAtTheFirstMismatch`.]

- `parse_projection_code` returns `PARSE_ERROR_ELEMENT_NAME_MISMATCH` when one of the first 25 codes is not the element at that
  position, and the parse quits.
- `ProjectionAssembler.java:137` throws a `ParseCancellationException` with the message. `channel/parser/GrammarDriver.java:141`
  catches it and returns `errorCatcher.getErrors()`, which holds only lexer and grammar errors, so the message goes to the log and
  never reaches the `ParseResult`. The assembler's Javadoc says the message "carries the errors gathered so far"; it does, to a
  catch block that discards it.
- `ErrorParsing.reportAndCheck` answers `true` when there are no errors, whatever the item count, so `WorldDataLoader.loadProjections`
  registers an empty projection list and start-up carries on, where C quits.
- `ProjectionReaderTest.aSwappedElementBlockGivesNoProjectionsAndNoErrorMessage` pins the empty, silent result.
- None on the shipped data, whose element block is in order. Any assembler that throws `ParseCancellationException` is open to
  the same thing.

## `projection/ProjectionAssembler.java`: an unknown `code:` after the 25 elements skips the record, C never reads it

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-21: `ProjectionAssembler.java` reads the code only for the first 25 records. From the 26th on, a code that resolves is kept, one that does not is stored as `PROJ_NONE` with no error (`resolveCode` takes an `insideCount` flag for this), and an empty code still stops the load, as C's `parser_parse` does for a `code:` with no value. The stored record's code is `PROJ_NONE` where C keeps no code at all. The bullets below describe the state before the fix; the pinning tests are now `ProjectionAssemblerTest.unknownCodeAfterTheElementBlockIsStoredAsProjNoneWithNoError` and `ProjectionReaderTest.unknownCodeAfterTheElementBlockIsStoredWithNoCodeAndNoError`.]

- `parse_projection_code` compares the code with `element_names[index]` only while `index < ELEM_MAX`. After that it stores
  nothing from the code, so any text loads and the projection is whatever the other directives say.
- `ProjectionAssembler.java:123-125` resolves every code through `ProjectionEnum` and skips a record whose code is unknown, with
  an error. The grammar also limits the code to an upper-case identifier.
- `ProjectionReaderTest.anUnknownCodeBeyondTheElementBlockSkipsTheRecordWhereCNeverReadsTheCode` pins it.
- None on the shipped data. The assembler's `resolveCode` Javadoc already says C does not look the code up.

# Closed: everything else

## `itemobject/ItemObjectAssembler.java`: an `alloc:` depth of 2147483647 or more loads, C refuses it

Found 2026-11-07 during `/port` of the open assemblers. [<span style="color:#006400">**CLOSED**</span> 26-12-18: `ItemObjectAssembler.java` refuses either range end at `Integer.MIN_VALUE` or `Integer.MAX_VALUE` after reading it in base 10, as `grab_int_range` does; checked by reading the assembler that day. The bullets below describe the state before the fix.]

- C: `parse_object_alloc` calls `grab_int_range` in `datafile.c`, which returns `PARSE_ERROR_INVALID_VALUE` for either end at or beyond `INT_MIN` or `INT_MAX`. `parse_object_alloc` turns that into `PARSE_ERROR_INVALID_ALLOCATION`. There is no 0 to 255 check for objects.
- Java: `ItemObjectAssembler.java:276-279` reads both ends with `ParseUtils.parseIntString` and never tests for the `Integer.MIN_VALUE`/`Integer.MAX_VALUE` mark that the clamp leaves, so `alloc:1:5 to 2147483647` loads. `EgoItemAssembler.java` and `ArtifactAssembler.java` are not affected, since their 0 to 255 check catches it.
- None on the shipped data.

## `itemobject/ItemObjectAssembler.java` and `egoitem/EgoItemAssembler.java`: a `values:` dice string of 40 characters or more is accepted, C refuses it

Found 2026-11-07 during `/port` of the open assemblers. [<span style="color:#006400">**CLOSED**</span> 26-12-18: the ego half was fixed 26-11-24; `ItemObjectAssembler.java` now refuses a modifier text of `GameConstants.MAX_DICE_STRING_LENGTH` (40) characters or more before `Random.parseStr`, and both assemblers share that constant. `ItemObjectReaderTest` pins 39 characters loading, 40 refused, and a 40-digit `RES_` figure loading. The bullets below describe the state before the fix.]

- C: `grab_rand_value` in `datafile.c` copies the text between the brackets into a 40-byte `dice_string`, and `find_value_arg` returns false when it does not fit, so the token is `PARSE_ERROR_INVALID_VALUE`.
- Java: `ItemObjectAssembler.java:388` passes the whole text to `Random.parseStr` with no length test. `EgoItemAssembler.java` had the same gap and now tests the length before parsing.
- None on the shipped data. Only a modded file with a padded dice string could show it.

## `blowmethod/BlowMethodAssembler.java`: `msg:` lookup is exact-case and name-only

Found 2026-10-17 during `/port backend/parser/BlowMethodReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `BlowMethodAssembler.java:220` resolves `msg:` with `MessageType.lookupByName`, the port of C's `message_lookup_by_name`. The bullets below describe the state before the fix.]

### What C does

- `parse_meth_message_type` in `mon-init.c` passes the `msg:` text to `message_lookup_by_name` in `message.c`.
- That function first reads the text with `strtoul`. If any digits were read, the text is taken as a message number and
  accepted when only spaces follow it and the number is below `MSG_MAX`.
- Otherwise it compares the text against every message name with `my_stricmp`, so the match ignores case.
- The names come from `list-message.h` with the `MSG_` prefix removed (`GENERIC`, `HIT`, `MON_HIT`), and there is no
  name `NONE`.
- No match gives `-1`, and `parse_meth_message_type` returns `PARSE_ERROR_INVALID_MESSAGE`.

### What Java does

- `BlowMethodAssembler.java:88` uses `MessageType.valueOf("MSG_" + record.msg())`, which is case-sensitive and has no
  numeric form.
- `msg:mon_hit` and `msg:12` therefore load in C and are a soft error here, and the record is skipped.
- `msg:NONE` resolves to `MSG_NONE`, an enum constant C does not have (an accepted divergence for the constant itself),
  so Java accepts a `msg:` line that C rejects.

### Impact

- None on the shipped data: every `msg:` in `blow_methods.txt` is an upper-case `MON_*` name.
- A modded file using lower case or a message number would load in C and lose records in Java.
- Any other assembler that resolves a message name the same way (monster spells use `message_lookup_by_name` too) has
  the same gap. Not yet searched for.

## `blowmethod/BlowMethodAssembler.java`: Javadoc does not mention the reversed list

Found 2026-10-17 during `/port backend/parser/BlowMethodReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the `assemble` block now says the list is in reverse file order and that `addFirst` reproduces C's chain (`BlowMethodAssembler.java:80-84`). The bullets below describe the state before the fix.]

- `BlowMethodAssembler.assemble` now builds the list with `addFirst`, so the result is in reverse file order, as C's
  `blow_methods` is after `finish_parse_meth`.
- Neither the class block nor the `assemble` block says so. The `@param records` line says "in file order" and the
  `@return` line says nothing about order, so a reader of the assembler alone would take the output to be in file order.
- `BlowMethodReader.java` records the reason in its class block; the assembler, which does the reversing, should say it
  too.

## `summon/SummonAssembler.java`: `uniques:` is true only for exactly `1`

Found 2026-10-17 during `/port backend/parser/SummonReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `SummonAssembler.java:192-203` reads each `uniques:` figure through `ParseUtils.isTrue`, so any non-zero figure is true; the class block records the rules. The bullets below describe the state before the fix.]

- `parse_summon_unique` in `mon-summon.c` reads an `int` and sets `unique_allowed` when it is non-zero. So `uniques:2`
  and `uniques:-1` are true in C.
- `SummonAssembler.java` runs `record.uniques().equals("1")`, so both are false in Java, and so is `uniques:01`, which
  C reads as 1.
- None on the shipped data, which uses `0` and `1` only. `SummonReaderTest.uniquesOtherThanOneIsFalseHereWhereCTreatsAnyNonZeroAsTrue`
  pins the Java result.
- Same family as the `BlowMethodLexer.g4` entry in `docs/grammar_issues.md` (`!text.equals("0")` there, the mirror
  image).

## `summon/SummonAssembler.java`: `msgt:` lookup is exact-case and name-only

Found 2026-10-17 during `/port backend/parser/SummonReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-05 for `SummonAssembler.java`: it now resolves `msgt:` with `MessageType.lookupByName` (`SummonAssembler.java:118`) and a `null` result throws a fatal `DataFileParseException`, as C's `PARSE_ERROR_INVALID_MESSAGE` ends the load. `lookupByName` is case-insensitive, accepts a message number below `MSG_MAX`, and refuses `NONE`. Still open in `SummonLexer.g4`, tracked in `docs/grammar_issues.md`. The bullets below describe the state before the fix.]

- `parse_summon_message_type` in `mon-summon.c` calls `message_lookup_by_name`, the same lookup as the blow-method
  `msg:` entry above: case-insensitive, with a numeric form, and no name `NONE`.
- `SummonAssembler.java` used `MessageType.valueOf("MSG_" + rawMsgt)`, which is exact-case and has no numeric form, and
  `msgt:NONE` resolved to `MSG_NONE`, which C rejects.
- The lexer rejects lower-case and numeric values before they reach the assembler (see `docs/grammar_issues.md`), so
  only `msgt:NONE` was reachable through the assembler. That lexer restriction is unchanged: `FLAG` in
  `imports/Flags.g4` still requires an upper-case first letter, so `lookupByName`'s case-blind and numeric paths cannot
  be reached from `summon.txt`.

## `summon/SummonAssembler.java`: an unresolved `fallback:` keeps the record, where C fails in `strcmp`

Found 2026-10-17 during `/port backend/parser/SummonReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-07: accepted deviation, entered in `docs/Accepted_Deviations.md` under "Summon". The 26-10-17 account below was wrong about C and has been corrected.]

- `finish_parse_summon` in `mon-summon.c` sets each summon's `fallback` to `summon_name_to_idx(fallback_name)`. That is
  -1 only for a summon with no `fallback:` line (NULL name, skipped by the `name &&` guard).
- For a name that matches nothing, the search runs into the blank last slot that `summon_max += 1` adds. Its `name` is
  NULL, so `streq` becomes `strcmp(name, NULL)`: undefined behaviour, in practice a crash. C is not silent here.
- `SummonAssembler.java` no longer reports anything (the soft-error path was removed 2026-11-04) and keeps the summon
  with a `null` fallback. The shipped file's two fallbacks both resolve. Pinned by
  `SummonReaderTest.anUnresolvedFallbackKeepsTheRecordWhereCFailsInStrcmp`.

## `summon/SummonAssembler.java`: `base:` order is file order, C's is reversed

Found 2026-10-17 during `/port backend/parser/SummonReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `SummonAssembler.java:215` puts each base at the head of the list with `addFirst`, as `parse_summon_base` does. The bullets below describe the state before the fix.]

- `parse_summon_base` pushes each base on the head of `s->bases`, so a summon with `base:zephyr hound` then
  `base:canine` holds canine first in C and zephyr hound first in Java.
- Not observable: `summon_specific_okay` only walks the list for membership, so the order never changes a result.
- Recorded so it is not rediscovered as a mismatch; `SummonReaderTest.realFileComesBackInFileOrderWithEveryFieldAsUpstream`
  pins the Java order.

## `pit/PitAssembler.java`: an unresolved `mon-ban:` name is an error here, silent in C

Found 2026-10-17 during `/port backend/parser/PitReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: the `mon-ban:` loop in `PitAssembler.java` adds whatever `MonsterRegistry.lookupMonsterRace` returns, `null` included, and reports nothing. `PitAssemblerTest.aMonBanNameThatMatchesNothingIsStoredAsNull` and `PitReaderTest.anUnresolvableMonBaseEndsTheLoadButAnUnresolvableMonBanLoadsAsNull` pass. The bullets below describe the state before the fix.]

- `parse_pit_mon_ban` in `mon-init.c` stores whatever `lookup_monster` returns and never checks it, so a name that
  matches nothing becomes a forbidden-monster entry with a `NULL` race. `mon_pit_hook` in `gen-room.c` compares
  `race == monster->race`, which is never true for `NULL`, so the entry does nothing.
- Java now: `PitAssembler.java` (the `mon-ban:` loop) stores the `null` race and the pit is kept. `lookup_monster`
  matches the exact name case-insensitively and then the first name containing the text, and
  `MonsterRegistry.lookupMonsterRace` does the same, so only a name found in no monster at all gives `null`.
- `mon-base:` is the other way round: `parse_pit_mon_base` returns `PARSE_ERROR_UNRECOGNISED_TVAL`, fatal in C, and
  `PitAssembler.java` throws `DataFileParseException` for it.
- None on the shipped data: the one `mon-ban:` resolves.

## `pit/PitAssembler.java`: the `room:` comment says the lexer constrains the digit, it does not

Found 2026-10-17 during `/port backend/parser/PitReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the comment at `PitAssembler.java:165-170` and the class block (`:77-82`) now say any number other than 1 to 3 becomes `PIT_TYPE_NONE`, that C keeps the number as written, and that this is not observable. Neither claims the lexer constrains the digit. The bullets below describe the state before the fix.]

- The comment at `PitAssembler.java:74` says an unrecognized digit falls to `PIT_TYPE_NONE` "since the digit is already
  constrained by the lexer". `PIT_INTEGER` takes any integer, so `room:4`, `room:-1` and `room:99999999999` get here and
  become `PIT_TYPE_NONE` without an error.
- C stores the number as written (`pit->room_type = parser_getuint(p, "type")`). Not observable: `set_pit_type` in
  `gen-room.c` is only ever called for type 1, type 2 or 0 (any). A room number other than 1 and 2 is skipped for the
  first two and eligible for the third, exactly as `PIT_TYPE_NONE` is.
- `PitReaderTest.anUnrecognisedRoomDigitFallsBackToNoneRatherThanErroring` pins the fall-through for `room:9`.

## `pit/PitAssembler.java`: bases, colours and forbidden monsters are in file order, C's are reversed

Found 2026-10-17 during `/port backend/parser/PitReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the class block (`PitAssembler.java:88`), the `assemble` block (`:141`) and the colour loop (`:308`) say each list is built with `addFirst`, as C's head-pushed chains are. Read as comments; the other two loops were not read. The bullets below describe the state before the fix.]

- `parse_pit_mon_base`, `parse_pit_color` and `parse_pit_mon_ban` each push on the head of their list, so a pit with
  `mon-base:orc` then `mon-base:troll` holds troll first in C and orc first in Java.
- Not observable: `mon_pit_hook` only walks each list for a match, so the order never changes a result.
- Recorded so it is not rediscovered as a mismatch; `PitReaderTest.listsInsideAProfileAreInFileOrderHereWhereCHoldsThemReversed`
  pins the Java order.

## `monsterspell/MonsterSpellAssembler.java`: an absent `hit:` drops the record, C leaves it at 0

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `MonsterSpellAssembler.java:162-170` starts `hit` at 0 and reads it only when the text is present, so an absent `hit:` is 0 as in C. The bullets below describe the state before the fix.]

- `parse_mon_spell_name` in `mon-init.c` allocates the spell with `mem_zalloc`, so a record with no `hit:` line has a
  `hit` of 0. In `mon-spell.c` a hit of 0 means the spell never hits.
- The grammar accepts a record with no `hit:` and hands the assembler an empty string. `MonsterSpellAssembler.java:98`
  runs `Integer.parseInt("")`, which throws, and the catch at line 99 adds a "malformed hit value" soft error and skips
  the record.
- `MonsterSpellReaderTest.anAbsentHitDropsTheRecordHereWhereCLeavesItZero` pins the Java result.
- None on the shipped data: all 91 records carry `hit:`. Compare `msgt:` in the same method, which treats an empty value
  as absent (`MonsterSpellAssembler.java:87`).

## `monsterspell/MonsterSpellLevelAssembler.java`: an unknown lore colour drops the level, C reads it as white

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-27: `MonsterSpellLevelAssembler.java` reads an unknown base, resist or immune colour as `COLOUR_WHITE`, as `color_text_to_attr` and `color_char_to_attr` do, and no longer adds a soft error or drops the level; a level with no colour directive holds `COLOUR_DARK`. `MonsterSpellLevelAssemblerTest` and `MonsterSpellReaderTest` pass and the full suite is green. The bullets below describe the state before the fix; the pinning tests are now `MonsterSpellReaderTest.anUnknownLoreColourReadsWhiteAsInC` and `MonsterSpellLevelAssemblerTest.aColourNothingMatchesReadsWhiteNotAFailure`.]

- `parse_mon_spell_lore_color` and its resist and immune twins in `mon-init.c` call `color_text_to_attr` for text longer
  than one character and `color_char_to_attr` for one character. Both fall back to `COLOUR_WHITE` when nothing matches
  (`z-color.c`), so `PARSE_ERROR_INVALID_COLOR` fires only for a one-character code whose byte is negative as a signed
  `char`, which `color_char_to_attr` hands straight back.
- `MonsterSpellLevelAssembler.java:79-103` calls `ColourEnum.fromCode`, which returns `null` for an unknown name or
  character. The assembler adds a soft error and runs `continue`, so that one level is left out of the list.
- The method's own Javadoc (`MonsterSpellLevelAssembler.java:49-52`) promises all-or-nothing, a `null` return if any
  block fails. Only the bad-power branch at line 74 does that; the three colour branches return a list with a level
  missing, and `MonsterSpellAssembler.java:111` only drops the spell on `null`. The spell loads with the error recorded.
- `MonsterSpellReaderTest.anUnknownLoreColourDropsTheLevelHereWhereCReadsWhite` pins the Java result.
- None on the shipped data: every colour resolves.

## `monsterspell/MonsterSpellAssembler.java`: `msgt:` lookup is exact-case and name-only

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `MonsterSpellAssembler.java:154` resolves `msgt:` with `MessageType.lookupByName`, and a `null` result is fatal. The bullets below describe the state before the fix.]

- `parse_mon_spell_message_type` in `mon-init.c` uses `message_lookup_by_name`, the lookup described in the
  `blowmethod/BlowMethodAssembler.java` entry above: case-insensitive, with a numeric form, and no name `NONE`. That
  entry's last bullet asked whether other assemblers had the gap; this is one.
- `MonsterSpellAssembler.java:89` uses `MessageType.valueOf("MSG_" + messageT)`. `msgt:teleport` and `msgt:6` load in C
  and are a soft error here, and the record is skipped. `msgt:NONE` resolves to `MSG_NONE`, which C rejects.
- Unlike the summon lexer, `MonsterSpellLexer.g4` takes any text after `msgt:`, so every one of these reaches the
  assembler.
- `MonsterSpellReaderTest.msgtIsExactCaseAndNameOnlyHereWhereCIsCaseBlindWithANumericForm` and
  `msgtNoneIsAcceptedHereWhereCHasNoSuchMessage` pin them.
- None on the shipped data: every `msgt:` is an upper-case name.

## `monsterspell/MonsterSpellLevelAssembler.java`: C always has a level 0, Java has none unless the text gives one

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-27: `MonsterSpellLevelAssembler.java` adds a blank level 0 (power 0, `null` text, every colour `COLOUR_DARK`) when a spell opens with a `power-cutoff:` or has no level text at all, and merges a power-less record into the level before it, as C's handlers do. A spell now always holds one more level than it has `power-cutoff:` lines. `MonsterSpellLevelAssemblerTest` and `MonsterSpellReaderTest` pass and the full suite is green. The bullets below describe the state before the fix; the pinning tests are now `MonsterSpellReaderTest.aRecordWithNoTextHasTheOneEmptyLevelAsInC` and `aLeadingPowerCutoffKeepsTheImplicitLevelZeroAsInC`. The `@param levels` wording "always at least one" in `MonsterSpellParseRecord.java` still describes the record's list, which can be empty.]

- `parse_mon_spell_name` allocates a level with power 0 for every spell, and `mon-spell.c` (`spell_message`,
  `do_mon_spell` and `mon_spell_lore_description`) walks from `spell->level` without a `NULL` check.
- Java builds a level only from a text block. A spell with effects but no `lore:` or `message-*:` line has an empty
  level list, and a spell that opens with `power-cutoff:20` has the one level at power 20 and none at 0, where C has
  both.
- `MonsterSpellParseRecord.java` says the `levels` list is "always at least one", which is wrong for the first case.
- `MonsterSpellReaderTest.aRecordWithNoTextHasNoLevelHereWhereCAlwaysHasOne` and
  `aLeadingPowerCutoffLeavesNoImplicitLevelZeroHereWhereCKeepsIt` pin them.
- None on the shipped data: every record has `lore:`, and none starts with `power-cutoff:`. The port of the code that
  walks the levels has to cope with a missing level 0, or the assembler has to add one.

## `monsterspell/MonsterSpellAssembler.java`: the list is in file order, C's chain is reversed

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `MonsterSpellAssembler.java:177` puts each spell at the head of `monsterSpellTypes` with `addFirst`, as C's chain is. The bullets below describe the state before the fix.]

- `parse_mon_spell_name` pushes each record on the head of the chain and `finish_parse_mon_spell` keeps it, so
  `monster_spells` starts with the last record in the file. `MonsterSpellAssembler.java:112` appends in file order.
- Only a spell named twice makes it matter: `monster_spell_by_index` in `mon-spell.c` returns the first match in the
  chain, which is the later record. `MonsterRegistry` has no lookup over the list yet; one written over the Java order
  must take the last match, or the assembler must put each spell at the front as `BlowMethodAssembler` does.
- `MonsterSpellReaderTest.duplicateSpellNamesAreBothKeptInFileOrder` pins the Java order.
- None on the shipped data: all 91 names are different.

## `monsterspell/` Javadoc cites a C line number

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. Not fixed.

- `MonsterSpellParseRecord.java:58` and `MonsterSpellLevelAssembler.java:34` cite `mon-init.c:596`. Both should name
  the function (`parse_mon_spell_name`) without a line number. [<span style="color:#006400">**CLOSED**</span> 26-10-27 for `MonsterSpellLevelAssembler.java`: the class Javadoc names `parse_mon_spell_name()` with no line number. `MonsterSpellParseRecord.java` also cites none: a search of `monsterspell/` for `mon-init.c:` and a digit found nothing on 26-11-24.]
- Not a behaviour difference; recorded here because the fix is in comments.

## `monsterbase/MonsterBaseAssembler.java`: the list is in file order, C's chain is reversed

Found 2026-10-17 during `/port backend/parser/MonsterBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `MonsterBaseAssembler.java:185` puts each base at the head of `results` with `addFirst`. Whether `MonsterRegistry.lookupMonsterBase` now agrees with the reversed list was not checked. The bullets below describe the state before the fix.]

- `parse_mon_base_name` pushes each record on the head of the chain (`rb->next = h`) and `finish_parse_mon_base` keeps it,
  so `rb_info` starts with the last record in the file (`Morgoth`). `MonsterBaseAssembler.java` appends to `results` in
  file order.
- Only a base named twice makes it matter: `lookup_monster_base` in `mon-util.c` returns the first match down the chain,
  which is the later record, and `MonsterRegistry.lookupMonsterBase` takes the first match in the list, which is the
  earlier. The assembler would have to put each base at the front, as `BlowMethodAssembler` does, or the lookup take
  the last match.
- `MonsterBaseReaderTest.duplicateNamesAreBothKeptInFileOrderWhereCHoldsThemReversed` pins the Java order.
- None on the shipped data: all 56 names are different.

## `monsterbase/MonsterBaseAssembler.java`: a glyph outside the Basic Multilingual Plane is rejected

Found 2026-10-17 during `/port backend/parser/MonsterBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `MonsterBaseAssembler.java` counts code points, not UTF-16 units, and keeps a glyph above U+FFFF whole in the wide `int` half with the narrow `char` half at `'\0'`; `MonsterBaseReaderTest.aGlyphOutsideTheBasicMultilingualPlaneIsKeptWholeInTheWideHalf` and `aSupplementaryGlyphLeavesTheNarrowHalfAtNulWhileAnAsciiOneLeavesTheWideHalfAtZero` pass.]

- What C does: `parse_mon_base_glyph` stores `parser_getchar` in `d_char`, a `wchar_t`, which holds any code point, so a
  glyph above U+FFFF loads.
- The assembler used to insist on `record.glyph().length() == 1` and store a `char`, so a code point above U+FFFF
  (two UTF-16 units) was a skipped record. It now accepts exactly one code point.

## `monster/MonsterAssembler.java`: `spell_power` is never defaulted to the level

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20]

- `parse_monster_depth` in `mon-init.c` sets `r->spell_power = r->level` ("Level is default spell power"), and
  `parse_monster_spell_power` overrides it only if a `spell-power:` line follows. A `spell-power:` line that comes before
  `depth:` is overwritten by the level.
- Was: `MonsterAssembler.java` started `spellPower` at 0 and set it only from `record.spellPower()`. A race with no
  `spell-power:` line kept 0, and a `spell-power:` line before `depth:` kept its value. 595 of the 624 shipped races
  differed from C: `grey mold` (depth 1) was 0 here and 1 in C.
- Now: the `depthLevel` alternative in `MonsterGrammar.g4` sets `spellPowerInit` to the depth as well, and a later
  `spellPower` alternative overrides it, so the order of the lines matters as it does in C. `MonsterRace.java` (field
  `spellPower`) says so.
- `race->spell_power` picks the lore description and the cast message for each spell, in `mon_spell_lore_description`
  and `spell_message` in `mon-spell.c`, and it is the value of the `SPELL_POWER` base in `effects.c`.
- `MonsterReaderTest.aMonsterWithNoSpellPowerLineGetsItsLevelAsSpellPower`,
  `theRealFilesRacesWithNoSpellPowerLineGetTheirLevelAsSpellPower`, `aSpellPowerLineAfterDepthOverridesTheLevel`,
  `aSpellPowerLineBeforeDepthIsOverwrittenByTheLevel` and `aSecondDepthLineResetsSpellPowerToTheNewLevel` pin it, and
  `everyRealRacesStatsAndEntryCountsMatchAnIndependentReadOfTheText` checks all 624 races.
- Still open, in the numbers entries: a negative `spell-power:` is accepted here where C's `uint` refuses it
  (`aNegativeSpellPowerIsAcceptedHereWhereCRejectsAUint`).

## `monster/MonsterAssembler.java`: no `plural:` line gives `""`, C leaves NULL

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: `MonsterGrammar.g4` starts `pluralInit` at `null`, and the assembler passes it through, so a race with no `plural:` line holds `null` as in C. `MonsterReaderTest` passes (87 tests) and the full suite is green. The bullets below describe the state before the fix; the pinning test is now `aMonsterWithNoPluralLineHasANullPluralAsCDoes`.]

- `parse_monster_plural` sets `r->plural` only for a non-empty value, so a race with no `plural:` line has NULL.
  `MonsterRace.java` (field `plural`, and the constructor's `@param plural`) says `null` is meaningful.
- The grammar's `monster` rule starts `pluralInit` at `""` and the assembler passes `record.plural()` straight through,
  so 528 of the 624 shipped races have `""`.
- Nothing in `src/main` reads `plural` yet, so nothing is affected today, but the first reader that tests for `null` will
  take every race as having a plural.
- `MonsterReaderTest.aMonsterWithNoPluralLineHasAnEmptyPluralHereWhereCHasNull` pins it.

## `monster/MonsterAssembler.java`: a race with no `color:` is skipped, C leaves `d_attr` at 0

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `MonsterAssembler.java:320-326` gives `COLOUR_DARK` when there is no `color:` line and `COLOUR_WHITE` for an unknown one. The bullets below describe the state before the fix.]

- `color` is optional in C. A race without one keeps the zeroed `d_attr`, which is `COLOUR_DARK`. A value that is not a
  colour is `PARSE_ERROR_INVALID_COLOR`.
- `MonsterAssembler.java` calls `ColourEnum.fromCode(record.colour())` on the empty default, gets `null`, and reports
  "unknown colour type" for a record that never gave a colour, then skips the record.
- `MonsterReaderTest.aMonsterWithNoColourLineIsSkippedHereWhereCLeavesTheAttrAtZero` pins it.
- None on the shipped data, where all 624 records have a `color:` line.

## `monster/MonsterAssembler.java`: the `drop:` min and max are not bounded, and a negative chance is kept

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `MonsterAssembler.java:410-441` throws for a leading minus on the chance, minimum or maximum, and for a minimum or maximum above 99. The bullets below describe the state before the fix.]

- `parse_monster_drop` and `parse_monster_drop_base` return `PARSE_ERROR_INVALID_ITEM_NUMBER` when `min` or `max` is
  above 99, and the chance is a `uint`, so a negative one is refused by `parser_parse`.
- `MonsterAssembler.java` parses all three with `Integer.parseInt` and stores them as they come, so `100:100:100` and a
  chance of `-5` are kept in the `MonsterDrop`.
- `MonsterReaderTest.aDropWithMinOrMaxAbove99IsAcceptedHereWhereCReportsAnInvalidItemNumber` and
  `MonsterReaderTest.aNegativeDropChanceIsAcceptedHereWhereCRejectsAUint` pin it. The second one starts in
  `MonsterLexer.g4`; see `docs/grammar_issues.md`.
- None on the shipped data, where no `min` or `max` is above 99 and no chance is negative.

## `monster/MonsterAssembler.java`: the lists are in file order, C's chains are reversed, and drops are grouped

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `MonsterGrammar.g4:305-336` builds the drop, friends, friends-base, mimic, shape and message lists with `addFirst`, and `drop:` and `drop-base:` share the one list (`dropsList`). The `assemble` block (`MonsterAssembler.java:125`) says the lists keep that order. The bullets below describe the state before the fix.]

- `parse_monster_drop`, `parse_monster_drop_base`, `parse_monster_friends`, `parse_monster_friends_base`,
  `parse_monster_mimic`, `parse_monster_shape` and `add_alternate_spell_message` each push the new entry on the head of
  the race's list, so the later line in the file comes first. Only the blows are appended to the end.
- `MonsterRace.java` records this for each list ("C's list runs in reverse") as a known difference. Two cases go beyond
  it. `drop:` and `drop-base:` share one chain in C, in reverse file order, where `MonsterAssembler.java` builds the
  `drop:` entries first and the `drop-base:` entries after, each in file order. And the order is observable: the monster
  drop code in `mon-make.c` walks the chain in order, `mon-lore.c` lists the drops from it, and the mimic and shape code
  walk theirs in order too, so which entry a random pick lands on depends on it.
- 34 of the shipped races have more than one `drop:` or `drop-base:` line, so those differ from C.
- `MonsterReaderTest.dropsAreInFileOrderHereWhereCsChainHoldsThemReversed`,
  `aDropFollowedByADropBaseKeepsThatOrderHereWhereCWalksTheDropBaseFirst` and
  `friendsAreInFileOrderHereWhereCsChainHoldsThemReversed` pin the Java order.

## `monster/MonsterAssembler.java`: a `friends-base:` chance above 100 is an error, C keeps it

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: the `friends-base:` loop in `MonsterAssembler.java` refuses only a leading minus and keeps any chance, as `friends:` does. `MonsterReaderTest.aFriendsBaseChanceAbove100IsKeptAsInC` passes. The bullets below describe the state before the fix.]

- `parse_monster_friends_base` stores `parser_getuint(chance)` with no upper bound, as `parse_monster_friends` does. The
  `friends:` loop in `MonsterAssembler.java` agrees (`MonsterReaderTest.aFriendChanceAboveOneHundredIsKeptAsWritten`),
  but the `friends-base:` loop rejects `chance > 100` with "friends base chance value out of bounds" and skips the record.
- `MonsterReaderTest.aFriendsBaseChanceAbove100IsASoftErrorHereWhereCKeepsIt` pins it.
- None on the shipped data, where the highest `friends-base:` chance is 100.

## `monster/MonsterAssembler.java`: the group role is matched ignoring case, C is case-sensitive

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: both loops in `MonsterAssembler.java` compare the role with `equals`, so `Servant` and `Bodyguard` end the load. `MonsterReaderTest.aFriendRoleInCapitalsIsRefusedAsInCsCaseSensitiveStreq` passes. The bullets below describe the state before the fix.]

- `parse_monster_friends` and `parse_monster_friends_base` compare the role with `streq(role_name, "servant")` and
  `streq(role_name, "bodyguard")`, so `Servant` is `PARSE_ERROR_INVALID_MONSTER_ROLE`.
- `MonsterAssembler.java` uses `equalsIgnoreCase` in both loops and accepts it.
- `MonsterReaderTest.aFriendRoleInCapitalsIsAcceptedHereWhereCComparesCaseSensitively` pins it.
- None on the shipped data, which writes the role in lower case.

## `monster/MonsterAssembler.java`: a die that overflows `int` escapes as `NumberFormatException`

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: `Random.g4` now gives a number above `INT_MAX` the same marker as a missing number, so `RandomReader.parse` and `Random.parseStr` return `null` for it. The three call sites in `MonsterAssembler.java` already turned a `null` into a soft error and skipped the record. The `friends:` and `friends-base:` loops had to stop dereferencing the `null` die, and the `friends-base:` loop now keeps a per-line `badDice` flag so one bad line does not hide the next. `MonsterReaderTest` passes. The bullets below describe the state before the fix; the pinning tests are now `aFriendCountThatOverflowsIntIsASoftErrorAsInC`, `aFriendBaseCountThatOverflowsIntIsASoftErrorAsInC`, `aBlowDamageThatOverflowsIntIsASoftErrorAsInC`, `everyBadFriendsBaseLineIsReportedNotJustTheFirst` and `aBadDieOnAFriendsBaseLineHidesThatLinesRoleErrorAsInC`.]

- C reports a `friends:`, `friends-base:` or `blow:` value that `parse_random` cannot read as a parser error.
- `MonsterAssembler.java` hands the dice to `Random.parseStr`, which throws `NumberFormatException` for
  `99999999999d2` and does not return `null`. Nothing in `MonsterAssembler.assemble` or `GrammarDriver.run` catches it, so
  `MonsterReader.parseWithResults` throws an unchecked exception and the whole load fails, instead of the record being
  skipped with a soft error. Overflow in the sides (`1d99999999999`) does the same.
- The fix could sit in `Random.java` (return `null`) or in the three call sites in `MonsterAssembler.java`.
- `MonsterReaderTest.aFriendCountThatOverflowsIntThrowsHereWhereCReportsAParserError` and
  `aBlowDamageThatOverflowsIntThrowsHereWhereCReportsAParserError` pinned it. The `friends-base:` call site is the same
  shape and had no test of its own.
- None on the shipped data.

## `monster/MonsterAssembler.java`: an unknown spell name in `message-vis:`, `message-invis:` or `message-miss:` is ignored

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20]

- The three handlers call `grab_name("monster spell", spell, r_info_spell_flags, ...)` and return
  `PARSE_ERROR_INVALID_SPELL_NAME` when the name is not a spell. A message is kept for a spell the race does not cast.
- Was: `MonsterAssembler.java` built `spellMessages` only from the names in `record.spells()`, so a message naming an
  unknown spell, or a spell the race does not list, was dropped with no error.
- Now: `spellMessages` is one `List<MonsterSpellText>` in reverse file order, as C's `r->spell_msgs` chain is. Each
  message name goes through `MonsterSpell.valueOf("RSF_" + name)`. An unknown name adds an "illegal spell message" error
  and skips the record, and a message for a spell the race does not cast is kept.
- `MonsterReaderTest.aMessageForAnUnknownSpellIsRejectedAsInC` and `aMessageForASpellTheMonsterDoesNotCastIsKeptAsInC`
  pin it, and `spellMessagesShareOneListInReverseFileOrderWithTheTypesInterleaved` pins the order.
- Still open, in `grammar_issues.md`: a message with no text, or with a colon, is a syntax error here.

## `monster/MonsterAssembler.java`: an unknown `color-cycle:` group is an error, C is silent

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: the `color-cycle:` block in `MonsterAssembler.java` leaves the cycler `null` and reports nothing for an unknown group or an unknown name in a known group. `MonsterReaderTest.anUnknownColourCycleGroupIsSilentAsInC` and `anUnknownColourCycleNameInAKnownGroupIsSilentAsInC` pass. The bullets below describe the state before the fix.]

- `visuals_cycler_set_cycle_for_race` in `ui-visuals.c` returns without a message when the cycle is not found, whether
  the group or the name is wrong, and `parse_monster_color_cycle` returns no error.
- Java now: `MonsterAssembler.java` keeps the race with a `null` cycler for both an unknown group and an unknown name,
  silently, as C does.
- None on the shipped data.

## `monster/MonsterAssembler.java`: C's directive-order effects are not reproduced

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08 as an accepted deviation: registered in `docs/Accepted_Deviations.md` ("A `flags-off:` or `glyph:` line before `base:` is not overridden by the base, where C overrides it", with the `flags:`/`flags-off:` order as its second part). `MonsterReaderTest.aFlagsOffLineBeforeBaseRemovesTheBaseFlagHereWhereCAddsItBack`, `aGlyphLineBeforeBaseKeepsItsGlyphHereWhereCOverwritesItWithTheBases` and `aFlagsOffLineBeforeAFlagsLineNamingTheSameFlagLeavesItOffHereWhereCLeavesItOn` pin it.]

- `parse_monster_base` copies the base's glyph into `d_char` and unions the base's flags when `base:` is read, so a
  `glyph:` or `flags-off:` line that comes before `base:` is overridden. `MonsterAssembler.java` seeds the flags from the
  base first and lets an explicit glyph win, so it keeps both. The `spell-power:` before `depth:` case is in its own entry
  above.
- `MonsterReaderTest.aFlagsOffLineBeforeBaseRemovesTheBaseFlagHereWhereCAddsItBack` and
  `aGlyphLineBeforeBaseKeepsItsGlyphHereWhereCOverwritesItWithTheBases` pin it.
- None on the shipped data, where `base:` comes before every `glyph:`, `flags:` and `flags-off:` line (it follows
  `name:`, or `plural:` when there is one). Java's reading is the one the file's author meant.

## `monster/MonsterAssembler.java`: a glyph outside the Basic Multilingual Plane is rejected

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `MonsterAssembler.java` keeps an explicit `glyph:` above U+FFFF whole in the wide half, and a monster with no `glyph:` line takes both halves of its base's glyph; `MonsterReaderTest.anExplicitGlyphOutsideTheBasicMultilingualPlaneIsKeptWhole` and `aMonsterWithoutAGlyphLineInheritsABaseGlyphOutsideTheBasicMultilingualPlane` pass.]

- What C does: `parse_monster_glyph` stores `parser_getchar` in `d_char`, a `wchar_t`, and `parse_monster_base` copies the
  base's `d_char` into the race, so a glyph above U+FFFF loads and is inherited.
- `MonsterAssembler.java` used to insist on `glyphStr.length() == 1` and store a `char`, so a code point above U+FFFF
  was "illegal glyph character" and skipped the record. It now accepts exactly one code point. Same fix as the
  `monsterbase/MonsterBaseAssembler.java` entry above.

## `slay/SlayAssembler.java`: a missing `multiplier:`, `o-multiplier:` or `power:` skips the record, C leaves it 0

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `SlayAssembler.assemble` turns empty text into 0 for the three numbers and into `null` for `name`, `melee-verb` and `range-verb`, as the zeroed C record leaves them. The pinning tests are now `SlayReaderTest.missingPowerLoadsAsZeroAsInC`, `missingMultiplierLoadsAsZeroAsInC` and `missingNameAndVerbsLoadAsNullAsInC`. The bullets below describe the state before the fix.]

- `parse_slay_multiplier`, `parse_slay_o_multiplier` and `parse_slay_power` in `obj-init.c` only run when the line is
  present, and the slay is allocated with `mem_zalloc`, so a record that leaves one out loads with 0 in that field.
- `SlayGrammar.g4` defaults every absent directive to `""`, and `SlayAssembler.java` calls `Integer.parseInt("")` on it.
  The `NumberFormatException` becomes the soft error "invalid integer format for power: " and the record is skipped.
- A missing `name:`, `melee-verb:` or `range-verb:` reaches the `Slay` as `""` where C holds `NULL`.
- `SlayReaderTest.missingPowerSkipsTheRecordHereWhereCLeavesItZero` and
  `missingMultiplierSkipsTheRecordHereWhereCLeavesItZero` pin it.
- None on the shipped data, where all eleven records carry all three numbers.

## `slay/SlayAssembler.java`: `race-flag:NONE` is accepted, C rejects it

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `SlayAssembler.assemble` refuses `RF_NONE` with a fatal `DataFileParseException`, as `lookup_flag` never matches index 0. The pinning tests are now `SlayAssemblerTest.raceFlagNoneIsRefusedAsLookupFlagSkipsIndexZero` and `SlayReaderTest.raceFlagNoneStopsTheLoadAsLookupFlagSkipsIndexZero`. The bullets below describe the state before the fix.]

- `parse_slay_race_flag` calls `lookup_flag`, which starts at `FLAG_START` (1), so the `NONE` entry at index 0 of
  `mon_race_flags` is never matched and the handler returns `PARSE_ERROR_INVALID_FLAG`. The comment in `slay.txt` also
  says the flag "has to be different than NONE".
- `SlayAssembler.java` uses `MonsterRaceFlag.valueOf("RF_" + rawRaceFlag)`, and `RF_NONE` is a constant, so the slay
  loads with `raceFlag == RF_NONE` and targets nothing.
- `SlayReaderTest.raceFlagNoneLoadsHereWhereCLookupFlagSkipsIt` pins it.
- None on the shipped data. Any other assembler that resolves a race flag the same way has the same gap. Not yet searched for.

## `slay/SlayAssembler.java`: a code the `Slay` constructor cannot split aborts the whole load

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-21: the `Slay` constructor in `Slay.java` no longer splits `code`. The `monsterType` and `monsterLevel` fields are gone, since only `equals` and `hashCode` read them and `code` already covers both, so the constructor stores its nine arguments and cannot throw. `SlayAssembler.java` needed no change. `BANE`, `EVIL`, `EVIL_X` and `NOSUCHFLAG_2` now load as records, as in C. `SlayTest` and `SlayReaderTest` pass and the full suite is green. The bullets below describe the state before the fix; the pinning tests are now `SlayTest.constructorStoresAnyCodeAsGivenAsInC` and `SlayReaderTest.codeThatIsNotAFlagUnderscoreNumberLoadsAsInC`.]

- C stores the `code:` text as given and never takes it apart.
- The `Slay` constructor splits `code` at the underscore and reads the front as an `RF_` flag and the back as the level.
  `SlayAssembler.java` calls it with no guard, so `code:BANE` (`ArrayIndexOutOfBoundsException`), `code:FOO_2`
  (`IllegalArgumentException`) and `code:EVIL_X` (`NumberFormatException`) escape as unchecked exceptions instead of a
  soft error that skips the record. The partial-results contract in the class block does not hold for them.
- `SlayReaderTest.codeWithNoUnderscoreEscapesAsAnExceptionNotASoftError` pins the first case.
- None on the shipped data, where all eleven codes are a flag, an underscore and a digit. A modded `slay.txt` with a
  differently shaped code would not load at all.

## `slay/SlayAssembler.java`: no range check on the three numbers

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `SlayAssembler.java:190-210` refuses a leading minus on `multiplier:`, `o-multiplier:` and `power:`. The bullets below describe the state before the fix.]

- `parser_getuint` refuses a negative value; `SlayAssembler.java` takes whatever `Integer.parseInt` returns, so a
  negative `multiplier:`, `o-multiplier:` or `power:` loads. The token-level cause is in `docs/grammar_issues.md`
  (`SlayLexer.g4` `INTEGER`); this is the assembler half, since the lexer comment promises the check lives here.
- `SlayReaderTest.negativeMultiplierLoadsHereWhereCParserGetUintRejectsIt` pins it.

## `brand/BrandAssembler.java`: `resist-flag:NONE` and `vuln-flag:NONE` are accepted, C rejects them

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `BrandAssembler.java:142-175` throws for `NONE` in both `resist-flag:` and `vuln-flag:`. The bullets below describe the state before the fix.]

- `parse_brand_resist_flag` and `parse_brand_vuln_flag` call `lookup_flag`, which starts at `FLAG_START` (1), so the
  `NONE` entry at index 0 of `mon_race_flags` is never matched and both return `PARSE_ERROR_INVALID_FLAG`.
- `BrandAssembler.java` uses `MonsterRaceFlag.valueOf("RF_" + ...)`, and `RF_NONE` is a constant, so the brand loads.
  `resist-flag:NONE` leaves the resist flag as `RF_NONE`, and `vuln-flag:NONE` is indistinguishable from leaving the line out.
- `BrandReaderTest.resistFlagNoneLoadsHereWhereCLookupFlagSkipsIt` and `vulnFlagNoneLoadsHereWhereCLookupFlagSkipsIt` pin it.
  `resistFlagMaxIsRejectedAsInC` pins that `MAX` is refused in both.
- None on the shipped data. Same gap as the `slay/SlayAssembler.java` entry above, and in any assembler that resolves a
  monster race flag the same way.

## `brand/BrandAssembler.java`: no 254-brand limit

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `BrandAssembler.java` adds a brand only while fewer than 254 are held and throws a `DataFileParseException` on the 255th record, as C's `finish_parse_brand` refuses it. `BrandReaderTest.exactlyTwoHundredFiftyFourBrandsLoadAsInC` and `theTwoHundredFiftyFifthBrandStopsTheLoadAsInC` pin it, and the `BrandReaderTest`, `BrandAssemblerTest`, `VisualsCycleAssemblerTest` and `VisualsReaderTest` suites passed this date. The bullets below describe the state before the fix.]

- `finish_parse_brand` stops counting at 254 and returns `PARSE_ERROR_TOO_MANY_ENTRIES`; only the first 254 records
  reach `brands[]`.
- `BrandAssembler.java` has no limit, and `ObjectDataLoader.loadBrands` documents that it applies none, so 255 brands
  load in full with no error.
- `BrandReaderTest.moreThanTwoHundredFiftyFourBrandsAllLoadHereWhereCFailsTheParse` pinned it; the test is replaced by the two above.
- None on the shipped data, which has ten. `ObjectDataLoader.loadSlays` documents the same unapplied limit for slays.

## `brand/BrandAssembler.java`: no range check on the three numbers

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `BrandAssembler.java:186-207` refuses a leading minus on all three numbers. The bullets below describe the state before the fix.]

- `parser_getuint` refuses a negative value; `BrandAssembler.java` takes whatever `Integer.parseInt` returns, so a
  negative `multiplier:`, `o-multiplier:` or `power:` loads. The token-level cause is in `docs/grammar_issues.md`
  (`BrandLexer.g4` `INTEGER`); this is the assembler half, since the lexer comment promises the check lives here.
- `BrandReaderTest.negativeMultiplierLoadsHereWhereCParserGetUintRejectsIt` pins it.

## `itemobject/ItemObjectAssembler.java`: dice a record leaves out are `null`, C holds a zero `struct random`

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: `ItemObjectAssembler.java` starts `attBase`, `attToh`, `attTod`, `acToa`, `charges`, `pileAmount`, `pVal` and `time` as `Random.Zero()`, so `dd` and `ds` read `attBase` without a guard; `ObjectKind.copy` and `Effect.copy` are null-safe for `charge`, `stackSize` and an effect's `dice`. `ItemObjectAssemblerObjectPrepTest` runs `objectPrep` and `copy` over all 375 shipped kinds, and the full suite is green. The bullets below describe the state before the fix; the pinning test is now `absentDiceAreAZeroRandomAsInC`.]

- C zeroes the record, so a kind with no `attack:`, `armor:`, `charges:`, `pile:` or `pval:` line holds a zero
  `struct random` for `to_h`, `to_d`, `to_a`, `charge`, `stack_size` and `pval`.
- `ItemObjectAssembler.java` starts `attToh` and `attTod` (from `:167`), `acToa` (`:195`), `charges` (`:236`),
  `pileAmount` (`:246`) and `pVal` (`:389`) as `null` and only fills them when the line is there. `time` alone is
  started as `Random.Zero()`. In the shipped file `getToH()` and `getToD()` are `null` for the 153 kinds with no
  `attack:` line, `getToA()` for the 153 with no `armor:` line, `getCharge()` for 321, the pile stack for 277 and
  `getPVal()` for 368.
- `ObjectUtils.objectPrep` calls `randCalc` on `getToH()`, `getToD()` and `getToA()` for every kind, and on `getPVal()`
  for a potion, food, flask or launcher. Run on the loaded `& Ration~ of Food` and the `Cure Light Wounds` potion it
  throws `NullPointerException` from `getPVal()`; `& Dagger~` is fine because it has both lines. `PlayerBirth.java`
  reaches `objectPrep` for the starting kit, and `ItemObject.hasStandardToH` dereferences `getToH()` too.
- `ItemObjectReaderTest.absentDiceAreNullHereWhereCHoldsAZeroRandom` pins the nulls, so it needs to change with any fix.
- The fix is to start each of the five as `Random.Zero()`, as `time` is.

## `itemobject/ItemObjectAssembler.java`: a record with no `type:` has a `null` tval and base, C has tval 0

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-21: `ItemObjectAssembler.java` gives a record with no `type:` `TV_NONE` and a `null` base, and `ObjectRegistry.addObjectKind` registers a base-less kind with sval 0 and moves no base's counter. `ItemObjectReaderTest.aRecordWithNoTypeHasTvNoneAndANullBaseAsInC` and `ObjectRegistryTest.aKindWithNoBaseRegistersWithSvalZeroAndTouchesNoCounter` pin it, and the full suite is green. Two base-less kinds share the (TV_NONE, 0) index slot, which C's scanning `lookup_kind` does not; `twoKindsWithNoBaseCollideInTheIndex` pins that as a known divergence. The bullets below describe the state before the fix; the reader test they name is now the one above.]

- C leaves `k->tval` at 0 (`TV_NONE`) and `k->base` at `NULL` when `parse_object_type` never runs, and
  `finish_parse_object` still indexes `kb_info[0]`.
- `ItemObjectAssembler.java:89-90` starts `base` and `tValue` as `null` and only sets them from a `type:` line, so the
  kind's `gettValue()` is `null` rather than `TV_NONE`.
- `ObjectRegistry.addObjectKind` reads `toAdd.getBase()` without a guard, so `ObjectDataLoader.loadItemObjects` would
  throw `NullPointerException` on such a kind instead of reporting it.
- `ItemObjectReaderTest.aRecordWithNoTypeHasANullTvalAndBaseWhereCHasTvalZero` pins the reader's half.
- None on the shipped data: every record, the four `type:none` sentinels included, has a `type:` line.

## `itemobject/ItemObjectAssembler.java`: `HATES_` flags are unknown, C sets `EL_INFO_HATES`

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ItemObjectAssembler.java:332` calls `ParseUtils.grabElementFlag`, and the class block (`:81-89`) records both prefixes. The bullets below describe the state before the fix.]

- `grab_element_flag` in `obj-init.c` accepts `IGNORE_<element>` and `HATES_<element>`, setting `EL_INFO_IGNORE` or
  `EL_INFO_HATES` on that element of the kind's `el_info`.
- `ItemObjectAssembler.java:284` checks `flag.startsWith("IGNORE_")` only, so `flags:HATES_FIRE` is an
  `unknown flag` soft error and the kind is dropped. `ElementInfoEnum` already has `EL_INFO_HATES`.
- `ItemObjectReaderTest.aHatesFlagIsAnUnknownFlagHereWhereCSetsTheHatesBit` pins it.
- None on the shipped data: `object.txt` has no `HATES_` token. The base kinds in `object_base.txt` do use them, and
  that file has its own parser.

## `objectbase/ObjectBaseAssembler.java`: an unknown colour is an error here, white in C

Found 2026-10-17 during `/port backend/parser/ObjectBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-28: `ObjectBaseAssembler.java` turns the `null` that `ColourEnum.fromCode` answers for an unknown name or character into `COLOUR_WHITE`, as `color_text_to_attr` and `color_char_to_attr` do, so the record loads with no error. `ObjectBaseAssemblerTest` and `ObjectBaseReaderTest` pass and the full suite is green; the pinning tests are now `ObjectBaseAssemblerTest.anUnknownColourIsWhiteAsInC` and `ObjectBaseReaderTest.anUnknownColourIsWhiteAsInC`. The bullets below describe the state before the fix.]

- `parse_object_base_graphics` in `obj-init.c` calls `color_text_to_attr` for a colour longer than one character and
  `color_char_to_attr` for one character. Both answer `COLOUR_WHITE` when nothing matches, with no error.
- `ObjectBaseAssembler.java:72` calls `ColourEnum.fromCode`, which answers `null` for an unknown name or character, and
  the next lines add an `invalid colour` soft error and skip the whole record.
- `ObjectBaseReaderTest.anUnknownColourSkipsTheRecordWhereCQuietlyUsesWhite` pins it.
- None on the shipped data: all thirteen colours used in `object_base.txt` resolve. Unlike the `ItemObject` entry in
  `docs/grammar_issues.md`, the text reaches the assembler here, because `graphics:` takes any text to the end of the
  line.

## `objectbase/ObjectBaseAssembler.java`: `IGNORE_` flags are unknown, C sets `EL_INFO_IGNORE`

Found 2026-10-17 during `/port backend/parser/ObjectBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-28: `ObjectBaseAssembler.java` reads `IGNORE_<element>` as well as `HATES_<element>`, with C's prefix rule, and sets only `EL_INFO_IGNORE` on that element. `ObjectBaseAssemblerTest` and `ObjectBaseReaderTest` pass and the full suite is green; the pinning tests are now `ObjectBaseAssemblerTest.anIgnoreFlagSetsOnlyTheIgnoreBit` and `ObjectBaseReaderTest.anIgnoreElementFlagSetsTheIgnoreBitAsInC`. The bullets below describe the state before the fix.]

- `grab_element_flag` in `obj-init.c` accepts `IGNORE_<element>` and `HATES_<element>`, setting `EL_INFO_IGNORE` or
  `EL_INFO_HATES` on that element of the base's `el_info`.
- `ObjectBaseAssembler.java:82` checks `flag.startsWith("HATES_")` only, so `flags:IGNORE_ACID` falls through to
  `ObjectKindFlag.valueOf("KF_IGNORE_ACID")`, fails, and the record is dropped with an `invalid non-HATES_ flag` error.
- `ObjectBaseReaderTest.anIgnoreElementFlagSkipsTheRecordWhereCAcceptsIt` pins it.
- None on the shipped data, which has only `HATES_*`. It is the mirror image of the `ItemObjectAssembler.java` entry
  above, which knows `IGNORE_` and not `HATES_`; the two assemblers could share one `grab_element_flag` equivalent.

## `objectbase/ObjectBaseAssembler.java` and `ObjectBaseGrammar.g4`: one missing default drops the record, C stores 0

Found 2026-10-17 during `/port backend/parser/ObjectBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-28: the assembler half is fixed: the grammar still hands over `""` for the default a file left out, and `ParseUtils.parseIntString` reads that as 0, so the record loads with a break chance or maximum stack of 0, as in C. A file with no `default:` line at all is still a grammar error; that is the `ObjectBaseGrammar.g4` entry in `docs/grammar_issues.md`. `ObjectBaseAssemblerTest` and `ObjectBaseReaderTest` pass and the full suite is green; the pinning tests are now `ObjectBaseAssemblerTest.anAbsentNumberIsZero` and `ObjectBaseReaderTest.aMissingDefaultStoresZeroAsInC`. The bullets below describe the state before the fix.]

- C's parser starts with zeroed defaults, so a file that sets only `default:break-chance:` gives a record that omits
  `max-stack:` a max stack of 0.
- `ObjectBaseGrammar.g4:162` starts both defaults as `""` and folds them in as they are, so the record carries `""`, and
  `ObjectBaseAssembler.java:114` fails `Integer.parseInt("")` with an `invalid max stack` soft error and skips the record.
  The same happens to `break:` when only `default:max-stack:` is given.
- `ObjectBaseReaderTest.aMissingDefaultSkipsTheRecordWhereCStoresZero` pins it.
- None on the shipped data, which sets both defaults.

## `objectbase/ObjectBaseAssembler.java`: the synthetic `TV_NONE` base is named "none", C's slot has no name

Found 2026-10-17 during `/port backend/parser/ObjectBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-28: the appended `TV_NONE` base has a `null` name, as C's zero-filled `kb_info[0]` does, so `ObjectRegistry.lookupObjectBase("none")` no longer finds it. A record with no plural part now also holds a `null` name. `ObjectBaseAssemblerTest` and `ObjectBaseReaderTest` pass and the full suite is green; the pinning tests are now `ObjectBaseAssemblerTest.theSentinelIsCsZeroedSlot` and `ObjectBaseReaderTest.syntheticNoneBaseIsAppendedToEveryLoad`. The bullets below describe the state before the fix.]

- `ObjectBaseAssembler.java:124` appends `new ObjectBase(TValue.TV_NONE, "none", ...)` to every load. C's `kb_info[0]`
  is zero-filled, so its `name` is `NULL`.
- `ObjectRegistry.lookupObjectBase("none")` therefore finds the sentinel, where C has no base called that. Nothing in
  `src/main` looks a base up by that name today.
- If a file declares `name:none:...` the list holds that record and the sentinel; `getBaseFromTVal(TV_NONE)` takes the
  declared one, as C's `kb_info[0]` would hold it.

## `curse/CurseAssembler.java`: a curse with no `msg:` line carries `""`, C leaves `effect_msg` NULL

Found 2026-10-17 during `/port backend/parser/CurseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: `CurseGrammar.g4` starts `msgInit` at `null`, and `CurseAssembler.java` passes it to `ItemObject.setEffectMessage` unchanged, so a curse with no `msg:` line holds `null` as in C. `CurseReaderTest` and `CurseAssemblerTest` pass and the full suite is green. The bullets below describe the state before the fix; the pinning test is now `absentMsgLeavesNullAsCDoes`.]

- `parse_curse_name` in `obj-init.c` zero-fills the curse's object, so `effect_msg` is `NULL` until a `msg:` line appends to it.
- `CurseGrammar.g4` starts `msgInit` at `""`, and `CurseAssembler.java:334` and `:361` pass it to
  `ItemObject.setEffectMessage` as it stands, so an absent line gives `""`. `setEffectMessage`'s Javadoc says `null`
  stands for "no message".
- `CurseReaderTest.absentMsgLeavesAnEmptyStringWhereCLeavesNull` pins it.
- None today: nothing reads the field back except `ItemObject.copy`. `do_curse_effect` in `obj-curse.c` tests the message
  with `if (curse->obj->effect_msg)` before printing, so when `ObjectUtils.doCurseEffect` is ported an empty string would pass
  that test and print a blank line for every curse that has an effect and no `msg:` (`poison`, `hallucination` and
  `stone` in the shipped data).

## `curse/CurseAssembler.java`: the 254-curse limit throws out of the reader and counts survivors, C counts records

Found 2026-10-17 during `/port backend/parser/CurseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-21: `CurseAssembler.java` counts every record before any other check and throws `IllegalArgumentException` on the 255th, with the count and line in the message. The throw is kept because C quits on this error, and the Tier 1 "Bad record" row in `Old Docs/Issue_Approach_Order.md` is decided as stop the load. `CurseAssemblerTest` has `skippedRecordsStillCountTowardsTheCapAsInC`, `CurseReaderTest` passes, and the full suite is green. The bullets below describe the state before the fix.]

- `finish_parse_curse` in `obj-init.c` counts every `name:` record and stops at 254 with `PARSE_ERROR_TOO_MANY_ENTRIES`.
- `CurseAssembler.java:370` compares `results.size()` with `MAX_CURSES` after the first pass, so a record skipped for a bad
  type or flag does not count. A file of 255 records with one bad one loads 254 curses and no limit error in Java, and
  fails in C.
- The check throws `IllegalArgumentException` rather than adding to `errors`. `GrammarDriver.run` catches only
  `IOException` and `ParseCancellationException`, so the exception escapes `CurseReader.parseWithResults`;
  `ObjectDataLoader.loadCurses` catches `Exception` and rethrows it as a `RuntimeException`, so a load is still fatal.
- `CurseReaderTest.aTwoHundredFiftyFifthCurseThrowsOutOfTheReaderRatherThanIntoTheResult` pins the throw and
  `twoHundredFiftyFourCursesLoadAndTheLimitIsTheLastOneC` the boundary. The assembler's class block already says the cap
  throws.
- None on the shipped data, which has 27 curses.

## `activation/ActivationAssembler.java`: `aim:` is true only for exactly `1`, C takes any non-zero number

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-22: `ActivationAssembler.java` reads `aim:` as C's `strtoul` with base 0 does and sets it true for any non-zero value, so `aim:2` and `aim:01` are true and `aim:08` (octal 0) is false. A leading `-` stops the load, as `uint` refuses it. `ActivationAssemblerTest.anyNonZeroAimIsTrueAsInC` and `ActivationReaderTest.anyNonZeroAimIsTrueAsInC` pin it, and the full suite is green. The bullets below describe the state before the fix.]

- `parse_act_aim` in `obj-init.c` reads `aim` as a `uint` and runs `act->aim = val ? true : false`, so `aim:2` and `aim:01`
  (read by `strtol` base 0 as 1) are both true.
- `ActivationAssembler.java:66`: `boolean aim = record.aim().equals("1")` compares the raw text, so both are false.
- `ActivationReaderTest.anAimOtherThanExactlyOneIsFalseHereWhereCReadsAnyNonZeroAsTrue` pins it.
- None on the shipped data, which has only `aim:0` (106 records) and `aim:1` (57).

## `activation/ActivationAssembler.java`: an absent `msg:` or `desc:` is an empty string, C holds `NULL`

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: `ActivationsGrammar.g4` starts `messageInit` and `descInit` at `null`, and `ActivationAssembler.java` passes them through, so an absent `msg:` or `desc:` holds `null` as in C. `ActivationReaderTest` (44 tests) and `ActivationAssemblerTest` pass and the full suite is green; the shipped-file totals now count `!= null` (48 records with a `msg:`, 116 with a `desc:`). The bullets below describe the state before the fix; the pinning test is now `anAbsentMsgOrDescIsNullAsCHoldsNull`.]

- `parse_act_msg` and `parse_act_desc` run `string_append` on a field that `mem_zalloc` left `NULL`, so a record with no
  such line keeps `NULL`. `cmd-obj.c` tests `!obj->activation->message` and returns, and `obj-info.c` tests
  `obj->activation->desc` before printing.
- `ActivationAssembler.java:92-93`: the grammar's `@init` leaves both at `""` and the assembler passes them straight to
  `new Activation(...)`, so an absent line is an empty string.
- Nothing reads either field today: `Activation` has no getter for `message` or `desc`. When the activation command and
  the object description are ported, an empty string would pass a `!= null` test and print a blank message or a blank
  description line.
- It touches most of the shipped data: 115 of 163 records have no `msg:` and 47 have no `desc:`.
- `ActivationReaderTest.anAbsentMsgOrDescIsAnEmptyStringHereWhereCHoldsNull` pins it.

## `activation/ActivationAssembler.java` and `ActivationParseRecord.java`: Javadoc names a C function that does not exist and misdescribes the others

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ActivationAssembler.java:36-38` names `parse_act_name`, `parse_act_aim`, `parse_act_level`, `parse_act_power` and `finish_parse_act`, and `ActivationParseRecord.java:35-37` says the handlers convert as they read and `finish_parse_act` only counts, copies and numbers. The bullets below describe the state before the fix.]

- `ActivationAssembler.java:31` calls the class the "Java port of `parse_activation_*` in `src/obj-init.c`". `obj-init.c` has
  no such functions; the handlers are `parse_act_*`.
- `ActivationParseRecord.java:34-35` says `parse_act_*` "only stashes strings on the `activation` struct" and a "later
  finalization pass" interprets them. `parse_act_aim`, `parse_act_level` and `parse_act_power` convert their values as they
  read them, and `finish_parse_act` only counts, copies and numbers the records.
- Not a behaviour difference; recorded here because the fix is in the Javadoc.

## `egoitem/EgoItemAssembler.java`: an unknown `act:` name skips the record, C keeps it with no activation

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `EgoItemAssembler.java:463-465` keeps the record with a `null` activation when `lookupActivation` finds nothing. The bullets below describe the state before the fix.]

- `parse_ego_act` in `obj-init.c` stores `findact(name)` and returns `PARSE_ERROR_NONE`. `findact` walks the activation chain
  and answers `NULL` when nothing matches, so the ego loads with no activation and no message.
- `EgoItemAssembler.java:390` looks the name up and, on `null`, adds `"has an unknown activation type"` and `continue`s past
  the whole record.
- `EgoItemReaderTest.unknownActivationIsReportedAndSkippedHereWhereCKeepsTheRecordWithNone` pins it.
- None on the shipped data: no ego has an `act:` line, and none has a `time:` line either.

## `egoitem/EgoItemAssembler.java`: `alloc:` figures are not checked against 0 to 255

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `EgoItemAssembler.java:379` and `:386` refuse a bound below 0 or above 255. The bullets below describe the state before the fix.]

- `parse_ego_alloc` returns `PARSE_ERROR_OUT_OF_BOUNDS` when either end of the range is above 255 or below 0. The commonness is not
  checked.
- `EgoItemAssembler.java:289` and `:299` parse the lower and upper bound with `Integer.parseInt` and keep any int, so
  `alloc:10:256 to 300` and `alloc:10:-1 to 5` load.
- `EgoItemReaderTest.allocFiguresOutsideZeroTo255AreAcceptedHereWhereCRejectsThem` pins it.
- None on the shipped data: the largest upper bound is 127. A depth above 255 would never be reached in play, so the harm is
  a bad data file loading quietly.

## `egoitem/EgoItemAssembler.java` and `EgoItemsGrammar.g4`: a later `curse:` line with no power erases the earlier one, C ignores it

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `EgoItemAssembler.java:359-372` applies each `curse:` line in turn and the class block (`:112-114`) says a power of 0 does nothing. The bullets below describe the state before the fix.]

- `parse_ego_curse` adds the curse "only if it has power", so `curse:vulnerability:10` then `curse:vulnerability:0` leaves
  power 10 in C. The zero line does nothing.
- `EgoItemsGrammar.g4:212` puts each line into a map by curse name, so the second line replaces the first, and
  `EgoItemAssembler.java:254` then drops the curse because the last power is not above 0.
- `EgoItemReaderTest.aLaterCurseLineWithNoPowerErasesTheEarlierOneHereWhereCKeepsIt` pins zero and negative.
- None on the shipped data, which has no `curse:` line at all.

## `egoitem/EgoItemAssembler.java`: `HATES_<element>` is an unknown flag, C accepts it

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the class block (`EgoItemAssembler.java:81-83`) records the `IGNORE`/`HATES` prefix rule, including the shortened `IGN_FIRE` and `H_FIRE` forms. The bullets below describe the state before the fix.]

- `grab_element_flag` in `obj-init.c` takes the text after the first underscore as an element name and sets
  `EL_INFO_IGNORE` for an `IGNORE` prefix and `EL_INFO_HATES` for a `HATES` prefix. The prefix test is
  `strncmp(flag_name, "IGNORE", under - flag_name)`, which also passes any shorter start of the word such as `IGN_FIRE`.
- `EgoItemAssembler.java:118` handles the `IGNORE_` prefix only. `HATES_FIRE` then fails both the `OF_` and `KF_` lookups and
  the record is skipped with `"has an unknown flag"`.
- `EgoItemReaderTest.aHatesFlagIsAnUnknownFlagHereWhereCAcceptsIt` pins it.
- None on the shipped data: no ego uses `HATES_`. `ElementInfoEnum.EL_INFO_HATES` exists, so only the assembler stands in the
  way.

## `egoitem/EgoItemAssembler.java`: the `NONE` and `MAX` names are accepted for elements and modifiers, C has neither

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `EgoItemAssembler.java:232`, `:277` and `:298` refuse `ELEM_NONE`, `ELEM_MAX`, `OM_NONE` and `OM_MAX`. The bullets below describe the state before the fix.]

- `element_names` and `obj_mods` in `obj-init.c` are the names from `list-elements.h`, `list-stats.h` and
  `list-object-modifiers.h` and nothing more. `grab_element_flag` loops to `ELEM_MAX` exclusive, and `grab_index_and_int` and
  `grab_rand_value` stop at the terminating `NULL`.
- `EgoItemAssembler.java:121`, `:166`, `:188` and `:204` use `valueOf` on `ElementEnum` and `ObjectModifier`, which do have
  `ELEM_NONE`, `ELEM_MAX`, `OM_NONE` and `OM_MAX`. So `IGNORE_NONE`, `IGNORE_MAX`, `RES_NONE`, `RES_MAX` and `values:NONE[1]`
  load here and are `PARSE_ERROR_INVALID_FLAG` or `PARSE_ERROR_INVALID_VALUE` in C.
- `EgoItemReaderTest.sentinelElementAndModifierNamesAreAcceptedHereWhereCRejectsThem` pins the five.
- None on the shipped data. Same family as the `ObjectPropertyAssembler.java` `code:` entry above.

## `egoitem/EgoItemAssembler.java`: eligible kinds run first to last, C builds the list last to first

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20]

- `parse_ego_type` and `parse_ego_item` push each kind on the head of `poss_items`. After `type:sword` and
  `item:light:Lantern` the list is Lantern, then the swords from the highest `kidx` down.
- `EgoItemAssembler.java:90` adds every `type:` line's kinds in `k_info` order, and `:318` adds every `item:` line's after
  them, whatever order the lines were written in.
- It matters to the readers of the list. `object_info_ego` in `obj-info.c` takes `poss_items->kidx`, the head, as the
  example item when it describes the ego, and the port's `possItems.get(0)` would be a different kind.
  The other users of the list that were read (`lookup_ego_item` in `obj-util.c` and the knowledge menu in `ui-knowledge.c`)
  only test membership or count.
- `EgoItemReaderTest.eligibleKindsRunFirstToLastHereWhereCRunsLastToFirst` pins the Java order.
- Differs on every ego with more than one eligible kind, which is 99 of the shipped 107.

## `egoitem/EgoItemAssembler.java`: omitted `combat:` and `time:` dice are `null`, C holds zero

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: `EgoItemAssembler.java` starts `toH`, `toD`, `toA` and `time` as `Random.Zero()`, and a present line is parsed over the top. `EgoItemReaderTest` has `omittedCombatAndTimeDiceAreAZeroRandomAsInC` and `realFileEgosHoldNoNullDiceAndAllCopy` (all 107 egos hold no null dice and copy), the upstream table now records `0+0d0M0` for `time` on all 107 rows, and the full suite is green. The bullets below describe the state before the fix; the pinning test is now `omittedCombatAndTimeDiceAreAZeroRandomAsInC`.]

- `parse_ego_name` zeroes the record, so an ego with no `combat:` line has three zero `struct random`s and no `time:` line a
  zero time. `ego_apply_magic` in `obj-make.c` rolls `randcalc(ego->to_h, ...)` for every ego without a test.
- `EgoItemAssembler.java:331` and the two after it, and `:397`, leave `toH`, `toD`, `toA` and `time` as `null`. The
  constructor Javadoc of `EgoItem` says so on purpose, so every caller that rolls them has to guard.
- `EgoItemReaderTest.omittedCombatAndTimeDiceAreNullHereWhereCHoldsZero` pins it.
- On the shipped data 71 of the 107 egos have no `combat:` line, so a port of `ego_apply_magic` meets the `null` straight
  away. Same family as the `ItemObjectAssembler.java` null dice entry above.

## `egoitem/EgoItemAssembler.java`: a skipped record takes no `egoIndex`

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `EgoItemAssembler.java:484` increments the index once per record, and a bad record throws, so no record is skipped and the numbers have no gap. The bullets below describe the state before the fix.]

- `finish_parse_ego` numbers every ego by its place in the file, and a parse error in C ends the whole load, so a gap never
  appears there.
- `EgoItemAssembler.java:414` increments `index` only for a record it keeps, so after a skipped record every later ego is one
  number lower than its place in the file. `egoIndex` still equals the position in the returned list.
- `EgoItemReaderTest.aSkippedRecordTakesNoEgoIndexHereWhereCNumbersByFilePosition` pins it.
- None on the shipped data, where no record is skipped. It would matter if anything saved or compared the index across a load
  that lost a record.

## `egoitem/EgoItemAssembler.java`: two error messages are misspelled

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: neither string is in `EgoItemAssembler.java` any more (no match for `an malformed` or for `line:" + line`). The bullets below describe the state before the fix.]

- `EgoItemAssembler.java:248` builds `"beginning at line:" + line` with no space after the colon, where every other message
  has one.
- `EgoItemAssembler.java:260` says `"an malformed curse power"`.
- Cosmetic. `EgoItemReaderTest` matches on `unknown curse` and the other stable parts, so it will not notice a fix.

## `artifact/ArtifactAssembler.java`: `IGNORE_` and `HATES_` flags are unknown, C sets element info

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-23: when `ObjectFlag.valueOf` fails, `ArtifactAssembler.java` splits the flag at its first `_` and sets `EL_INFO_IGNORE` or `EL_INFO_HATES` on the named element, testing the prefix as C's `strncmp` in `grab_element_flag` does. `ArtifactReaderTest` (53 tests) passes. The bullets below describe the state before the fix; the pinning test is now `ignoreAndHatesFlagsSetElementInfoAsInC`.]

- `parse_artifact_flags` tries `grab_flag` and then `grab_element_flag`, which turns `IGNORE_FIRE` and `HATES_FIRE` into
  `EL_INFO_IGNORE` and `EL_INFO_HATES` on `el_info`.
- `ArtifactAssembler.java:158` only tries `ObjectFlag.valueOf("OF_" + ...)`, so both are `"has an unknown flag"` and the record
  is skipped.
- `ArtifactReaderTest.ignoreAndHatesFlagsAreUnknownHereWhereCSetsElementInfo` pins both.
- None on the shipped data. Same family as the `EgoItemAssembler.java` `HATES_` entry above.

## `artifact/ArtifactAssembler.java`: `alloc:` figures are not checked against 0 to 255

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-23: `ArtifactAssembler.java` throws `DataFileParseException` for a minimum or maximum below 0 or above 255, so the load ends as C's `PARSE_ERROR_OUT_OF_BOUNDS` does. `ArtifactReaderTest` (53 tests) passes. The bullets below describe the state before the fix; the pinning test is now `allocFiguresAbove255OrBelowZeroStopTheLoadAsInC`.]

- `parse_artifact_alloc` returns `PARSE_ERROR_OUT_OF_BOUNDS` for a bound above 255 or below 0.
- `ArtifactAssembler.java:271` and `:281` keep any int, so `alloc:1:300 to 400` and `alloc:1:-5 to 10` load.
- `ArtifactReaderTest.allocFiguresAreNotCheckedAgainstZeroTo255HereWhereCRefusesThem` pins it.
- None on the shipped data (largest upper bound 127).

## `artifact/ArtifactAssembler.java`: an unknown `act:` name skips the record, C keeps it with no activation

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-23: `ArtifactAssembler.java` logs a warning for an unknown `act:` name and keeps the record with a `null` activation, as `parse_artifact_act` stores `findact`'s `NULL`. `ArtifactReaderTest` (53 tests) passes. The bullets below describe the state before the fix; the pinning test is now `anUnknownActNameLeavesTheRecordWithNoActivationAsInC`.]

- `findact` answers `NULL` when nothing matches and `parse_artifact_act` stores it without an error.
- `ArtifactAssembler.java:292` adds `"has an unknown activation"` and `continue`s past the record.
- `ArtifactReaderTest.anUnknownActNameSkipsTheRecordHereWhereCKeepsItWithNoActivation` pins it.
- None on the shipped data. Same family as the `EgoItemAssembler.java` entry above.

## `artifact/ArtifactAssembler.java`: `graphics:` on a kind that is not `INSTA_ART` is ignored, C refuses it

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-23: `ArtifactAssembler.java` throws `DataFileParseException` for a `graphics:` line on a kind without `KF_INSTA_ART`, so the load ends as C's `PARSE_ERROR_NOT_SPECIAL_ARTIFACT` does. `ArtifactReaderTest` (53 tests) passes. The bullets below describe the state before the fix; the pinning test is now `graphicsOnAnOrdinaryKindStopsTheLoadAsInC`.]

- `parse_artifact_graphics` returns `PARSE_ERROR_NOT_SPECIAL_ARTIFACT` unless the kind has `KF_INSTA_ART`.
- `ArtifactAssembler.java:363` skips the glyph silently when the flag is missing and keeps the record.
- `ArtifactReaderTest.graphicsOnAnOrdinaryKindIsIgnoredHereWhereCRefusesIt` pins it.
- None on the shipped data: every `graphics:` line is on a special kind.

## `artifact/ArtifactAssembler.java`: a record with no `base-object:` is rejected, C keeps it with tval 0

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: accepted deviation, entered in `docs/Accepted_Deviations.md` under "Artifact" ("A record with no `base-object:` line is refused, where C loads it as tval 0"). The check is at `ArtifactAssembler.java:410`. The bullets below describe the state before the fix.]

- `parse_artifact_name` zeroes the record. Only `weight:`, `cost:`, `graphics:`, `act:` and `time:` look the kind up, so a record
  with none of them loads in C.
- `ArtifactAssembler.java:318` reports `"unknown object type: null"` and skips it.
- `ArtifactReaderTest.aRecordWithNoBaseObjectIsRejectedHereWhereCKeepsItWithTvalZero` pins it.
- None on the shipped data: all 138 records have one.

## `artifact/ArtifactAssembler.java`: on a second parse a special light's activation and time go to the artifact, C keeps them on the kind

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-23: `ArtifactAssembler.java` treats a light as special when it mints the kind or finds one at or above the ordinary kind limit, as C tests `kidx >= z_info->ordinary_kind_max`. On the birth re-run the activation and time stay on the kind and the artifact keeps none. `ArtifactReaderTest` (53 tests) passes. The bullets below describe the state before the fix; the pinning test is now `aSecondParseKeepsTheSpecialLightsActivationAndTimeOnTheKindAsInC`.]

- `parse_artifact_act` and `parse_artifact_time` test `k->kidx >= z_info->ordinary_kind_max`, so the three special lights
  (Phial, Star, Arkenstone) give the kind its activation and time on every run.
- `ArtifactAssembler.java:325` tests `objectKind == null && tVal == TV_LIGHT`, true only when this record minted the kind. The
  birth re-run via `ObjectDataLoader.loadArtifacts` finds the kinds already there, so the artifact gets them itself.
- `ArtifactReaderTest.aSecondParseGivesTheSpecialLightsTheirActivationAndTimeHereWhereCKeepsThemOnTheKind` pins it.
- The kind table is unchanged by the second run (checked), so only the artifact objects differ.

## `realm/RealmAssembler.java`: `stat:` is matched with case, accepts `NONE`, and a realm with no `stat:` is dropped

Found 2026-10-18 during `/port backend/parser/RealmReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the class block (`RealmAssembler.java:36-64`) says `stat:` goes through `Stats.statNameToIdx`, which ignores case and refuses `NONE`, and that a realm with no `stat:` line reads as `STAT_STR`. The bullets below describe the state before the fix.]

### What C does

- `parse_realm_stat` in `init.c` calls `stat_name_to_idx` in `player.c`, which compares the text with `my_stricmp` against
  `stat_name_list`: `STR`, `INT`, `WIS`, `DEX`, `CON`, then `MAX`. There is no `NONE`.
- No match gives `-1`, and `parse_realm_stat` returns `PARSE_ERROR_INVALID_SPELL_STAT`.
- A realm with no `stat:` line never reaches that handler. `parse_realm_name` allocates it with `mem_zalloc`, so its stat is `0`,
  which is `STAT_STR`.

### What Java does

- `RealmAssembler.java:75` uses `Stats.valueOf("STAT_" + record.stat())`, which is case-sensitive. `stat:int` loads in C and is a
  soft error here, and the record is skipped.
- The same call accepts `NONE`, since `STAT_NONE` is a constant, so Java loads a realm that C rejects. `MAX` is accepted by both.
- The grammar hands over `""` for a missing `stat:`, which resolves to nothing, so the realm is skipped where C keeps it as
  Strength.
- `RealmReaderTest.aLowerCaseStatIsRejectedHereWhereCAcceptsItIgnoringCase`, `statNoneIsAcceptedHereWhereCRejectsIt` and
  `aRealmWithNoStatIsDroppedHereWhereCKeepsItAsStrength` pin the three.
- An unknown stat is a soft error that drops the record, where C raises a parse error and quits. The assembler's Javadoc records
  that policy as deliberate.
- None on the shipped data, whose stats are upper-case `INT` and `WIS`.

## `shape/ShapeAssembler.java`: the list and each shape's blows are in file order, C's chains are reversed

Found 2026-10-18 during `/port backend/parser/ShapeReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ShapeAssembler.java:241` and `:248` put each blow and each shape at the head of its list with `addFirst`. The bullets below describe the state before the fix.]

### What C does

- `parse_shape_name` in `init.c` pushes each new shape on the head of `shapes` and numbers it `sidx = z_info->shape_max++`, so
  the list runs in reverse file order while `sidx` runs in file order.
- `lookup_player_shape` in `player-util.c` returns the first match walking from the head, so of two shapes with one name it
  finds the one later in the file.
- `parse_shape_blow` pushes each blow on the head of `shape->blows`. `player-attack.c` picks `randint0(num_blows)` and walks that
  many steps from the head, so index 0 is the last `blow:` line in the file.

### What Java does

- `ShapeAssembler.java` appends in file order, for the shapes and for `blowList`. `PlayerRegistry` records the shape order as
  deliberate and looks up first-match, so the first of two same-named shapes is found.
- A roll of `n` picks the `n`th `blow:` line from the top where C picks the `n`th from the bottom. With a real generator the
  odds are the same; with a fixed seed or a test that fixes the roll, the verb differs.
- `ShapeReaderTest.shapesComeBackInFileOrderWhereCsListIsReversed`, `twoShapesWithOneNameBothLoadInFileOrder` and the blows column
  of `everyShippedShapeAgreesWithTheUpstreamFile` pin the order.
- None on the shipped data, whose nine shape names are unique.

## `shape/ShapeAssembler.java`: the `NONE` and `MAX` names are accepted for modifiers and elements, C has neither

Found 2026-10-18 during `/port backend/parser/ShapeReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ShapeAssembler.java:200-201` and `:219-220` refuse `ELEM_NONE`, `ELEM_MAX`, `OM_NONE` and `OM_MAX`. The bullets below describe the state before the fix.]

- `parse_shape_values` in `init.c` looks each token up with `grab_int_value`, against `obj_mods` (the stats, then
  `list-object-modifiers.h`), and with `grab_index_and_int` against `list_element_names`. Neither table has a `NONE` or `MAX`, so a
  token that matches neither stops the loop and the handler returns `PARSE_ERROR_INVALID_VALUE`.
- `ShapeAssembler.java` resolves `"OM_" + key` and `"ELEM_" + key` with `valueOf`, so `values:NONE[1]` and `values:MAX[2]` load
  as `OM_NONE` and `OM_MAX`, and `RES_NONE[1]` and `RES_MAX[2]` as `ELEM_NONE` and `ELEM_MAX`.
- `ShapeReaderTest.theNoneAndMaxNamesAreAcceptedForModifiersAndElementsWhereCHasNeither` pins it.
- The same gap is written up for `EgoItemAssembler.java`; every assembler that resolves these through the enums has it.
- None on the shipped data.

## `flavour/FlavourAssembler.java` and `flavour/FlavourKindAssembler.java`: an unknown colour name, a negative or hex index, a bad glyph, a bad tval and a bad `fixed:` sval differ from C

Found 2026-10-18 during `/port backend/parser/FlavourReader.java`. Not fixed. [<span style="color:#006400">**CLOSED**</span> 26-11-08: the colour fallback, index base and sign, glyph, tval and `fixed:` sval path of `FlavourAssembler.java` and `FlavourKindAssembler.java` match C, as read this date. `FlavourReaderTest` and `FlavourAssemblerTest` passed. The bullets below describe the state before the fix.]

### What C does

- `parse_flavor_flavor` in `init.c` reads a one-character `attr` with `color_char_to_attr`, which fails with
  `PARSE_ERROR_INVALID_COLOR`, and a longer one with `color_text_to_attr`, which falls back to `COLOUR_WHITE` for a name it does not
  know.
- `index` is a `uint`: `parser_parse` rejects a leading `-` and reads the digits with `strtoul` base 0, so `0x10` is 16.
- `lookup_sval` in `obj-util.c` reads a number or compares names with `my_stricmp`, and returns -1 for no match. The flavour is kept
  with that sval and no error is raised.
- An unrecognised tval is `PARSE_ERROR_UNRECOGNISED_TVAL`, and a glyph longer than one character is
  `PARSE_ERROR_FIELD_TOO_LONG`; both stop the load.

### What Java does

- `FlavourAssembler.java` uses `ColourEnum.fromCode`, which returns null for an unknown multi-character name, so the flavour is
  dropped with `unknown colour`, where C paints it white.
- It reads the index with `Integer.parseInt`, which takes `-5` and refuses `0x10`.
- `FlavourKindAssembler.java` drops a block with an unknown tval or a glyph that is not one character, and drops the whole block when
  one `fixed:` sval resolves to no kind. Each is a soft error, so the other blocks load. The class Javadoc records the block-dropping
  as deliberate.
- `FlavourReaderTest.anUnknownColourNameDropsTheFlavourHereWhereCPaintsItWhite`,
  `aNegativeIndexLoadsHereWhereCRejectsItAndAHexIndexFailsWhereCReadsIt`, `unknownTvalDropsTheKindBlock`,
  `multiCharacterGlyphDropsTheKindBlock` and `unresolvableFixedSvalDropsTheWholeBlock` pin them.
- None on the shipped data, whose colours are all names `ColourEnum` knows, whose indexes are plain decimals and whose eight
  `fixed:` svals all resolve.

## `names/NamesAssembler.java`: a negative or zero-padded section is read in decimal, C's `strtoul` base 0 differs

Found 2026-10-18 during `/port backend/parser/NamesReader.java`. Not fixed.

### What C does

- `parse_names_section` in `init.c` takes a `uint` read with `strtoul` base 0, so `010` is octal 8 and a leading `-` is a
  parse error. Anything at or above `RANDNAME_NUM_TYPES` (3) is `PARSE_ERROR_OUT_OF_BOUNDS`, which stops the load.

### What Java does

- `NamesAssembler.java` uses `Integer.parseInt`, so `010` is 10 and `-1` is accepted as -1. The range check is later, in
  `MiscRegistry.setNames`, and the Javadoc there and on `Name` records that section 0 is rejected where C accepts it.
- `NamesReaderTest.aZeroPaddedSectionIsReadInDecimal` and `aNegativeSectionLoadsHereWhereCRejectsIt` pin the two.
- None on the shipped data, whose sections are the plain `1` and `2`.
- [<span style="color:#006400">**CLOSED**</span> 26-10-27: `NamesAssembler.java` reads the section through `ParseUtils.parseIntString` (base 0, so `010` is 8), refuses a leading `-` with `ParseUtils.minusFound`, and refuses 0 and anything above 2 with a `DataFileParseException` naming the line. Section 0 refused is an accepted deviation. Both named tests were replaced: `NamesReaderTest.aZeroPaddedSectionIsReadInBaseZero` and `aNegativeSectionStopsTheLoadAsInC`, with the boundaries in `NamesAssemblerTest`.]

## `history/HistoryAssembler.java`: a dangling successor and a mixed successor are soft errors, and the numbers are read in decimal

Found 2026-10-18 during `/port backend/parser/HistoryReader.java`. Not fixed. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `HistoryAssembler.java` returns the charts newest first as C's list does, and the repeated chart with a different successor is an accepted deviation (`docs/Accepted_Deviations.md`, History). `HistoryReaderTest` passed. The bullets below describe the state before the fix.]

### What C does

- `finish_parse_history` runs `findchart` on every non-zero `isucc` and returns `-1` when it finds no chart, which stops the load.
  The successor is stored on each entry, so entries of one chart may name different successors. `chart` is a `uint` read with
  `strtoul` base 0 and `next` and `roll` are ints read with `strtol` base 0, so `010` is 8 and a negative chart is a parse error.

### What Java does

- `HistoryAssembler.java` records a soft error for an unknown successor and keeps the chart with no successor, so the other charts
  load. `PlayerDataLoader.loadPlayerHistories()` registers the result if any chart assembled.
- It keeps one successor per chart and rejects a later record that names a different one, dropping that record's phrase. The
  class Javadoc of `PlayerHistoryChart` records this as deliberate and the shipped file never varies.
- It reads all three numbers with `Integer.parseInt`, so `010` is 10 and a chart number of -1 is accepted. A value above
  `Integer.MAX_VALUE` is a soft `malformed ... integer` error where C narrows the `strtol` result to an `int`.
- `HistoryReaderTest.danglingSuccessorIsReportedButChartStillLoads`, `mismatchedSuccessorWithinChartIsReportedAndEntrySkipped`,
  `aZeroPaddedChartIsReadInDecimalWhereCReadsItInOctal`, `aNegativeChartNumberLoadsHereWhereCRejectsIt` and
  `integerOverflowInPercentIsReportedAndRecordSkipped` pin them.
- None on the shipped data, whose 44 charts all resolve, never vary a successor and use plain decimals.

## `body/BodyAssembler.java`: the slot types `NONE` and `MAX` load, and a bad slot type drops the body softly where C stops the load

Found 2026-10-18 during `/port backend/parser/BodyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the class block (`BodyAssembler.java:68-80`) says `NONE` and `MAX` are refused by name. Read as Javadoc and the `valueOf` call at `:116`; the refusal branch itself was not read. The bullets below describe the state before the fix.]

### What C does

- `parse_body_slot` in `init.c` calls `lookup_flag` over its `slots` table, built from `list-equip-slots.h`, and returns
  `PARSE_ERROR_INVALID_FLAG` when the result is 0.
- `NONE` is entry 0 of that table, so it is found at index 0 and rejected the same way as an unknown name. The table has
  no `MAX`, so that is rejected too.
- A parser error from a data file is fatal at start-up.

### What Java does

- `BodyAssembler.java` resolves the type with `EquipmentSlotsEnum.valueOf("EQUIP_" + slotType)`, and the enum has
  `EQUIP_NONE` and `EQUIP_MAX`, so `slot:NONE:x` and `slot:MAX:x` both load as ordinary slots.
- Any other unknown type is a soft error that drops the whole body and lets the other bodies load.
- `BodyReaderTest.slotTypeNoneLoadsHereWhereCRejectsIt` and `slotTypeMaxLoadsHereWhereCRejectsIt` pin the first; the
  existing `invalidSlotTypeRejectsTheWholeBody` and `oneBadBodyIsDroppedButOtherBodiesStillLoad` pin the second.
- None on the shipped data, whose twelve slot types are all real.

## `playerrace/PlayerRaceAssembler.java`: the race index is never numbered, a missing or unknown history drops the race, and the flag and resist names `NONE` and `MAX` load

Found 2026-10-18 during `/port backend/parser/PlayerRaceReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `PlayerRaceAssembler.java:172`, `:190` and `:224` refuse `OF_NONE`, `PF_NONE`, `ELEM_NONE` and `ELEM_MAX`; the index counts up from 0 (`:115`, `:245`); a history that names no chart gives a `null` history (`:204-211`). The bullets below describe the state before the fix.]

### What C does

- `finish_parse_p_race` in `init.c` walks the list and sets `ridx` to 0 for the first race in the file up to one less than the count
  for the last.
- `parse_p_race_history` stores whatever `findchart` returns, so a `history:` naming a chart that does not exist stores NULL without
  an error, and a race with no `history:` line keeps the NULL it was allocated with.
- `parse_p_race_obj_flags` and `parse_p_race_play_flags` call `grab_flag`, whose `lookup_flag` starts at `FLAG_START` (1). The
  object-flag table has `"NONE"` as entry 0 and the player-flag table's first entry is `NONE` too, so both are skipped and
  rejected as `PARSE_ERROR_INVALID_FLAG`. Neither table has `MAX`.
- `parse_p_race_values` looks the name up in `list_element_names`, built from `list-elements.h`, which has no `NONE` or `MAX`, so
  `RES_NONE` and `RES_MAX` are `PARSE_ERROR_INVALID_VALUE`.
- A parser error from a data file is fatal at start-up.

### What Java does

- `PlayerRaceAssembler.java` passes 0 as the second argument of `new PlayerRace(...)` for every race, so `rIndex` is 0 for all
  eleven. Nothing reads it except `PlayerRace.copy`, which carries it across; the race is found by its position in the list.
- It looks the history up with `PlayerRegistry.lookupPlayerHistoryChart` and records a soft error, dropping the race, when the
  result is null or the text is not a number. A race with no `history:` line has the empty string and is dropped as "invalid
  history chart integer format".
- It resolves flags with `ObjectFlag.valueOf("OF_" + name)` and `PlayerFlag.valueOf("PF_" + name)`, and the enums have `OF_NONE`,
  `OF_MAX` and `PF_NONE`, so `obj-flags:NONE`, `obj-flags:MAX` and `player-flags:NONE` load. `PF_MAX` is not in `PlayerFlag`,
  so that one is rejected as C does.
- It resolves resists with `ElementEnum.valueOf("ELEM_" + name)`, and the enum has `ELEM_NONE` and `ELEM_MAX`, so `RES_NONE[1]` and
  `RES_MAX[1]` load as ordinary resists.
- Any other unknown name is a soft error that drops the whole race and lets the other races load.
- `PlayerRaceReaderTest.everyRaceKeepsAnIndexOfZeroHereWhereCNumbersThemFromZero`,
  `aRaceWithNoHistoryLineIsDroppedHereWhereCLoadsItWithANullHistory`, `aHistoryChartNoneDefinesDropsTheRaceHereWhereCStoresNull`,
  `objectFlagNoneLoadsHereWhereCRejectsIt`, `objectFlagMaxLoadsHereWhereCRejectsIt`, `playerFlagNoneLoadsHereWhereCRejectsIt` and
  `resistNoneAndMaxLoadHereWhereCRejectsThem` pin them.

### Impact

- None on the shipped data: every race has a `history:` naming a real chart, and every flag and resist is a real one.
- A race that names a missing chart is dropped here where C loads it with a NULL history. Dropping it is arguably safer, but it
  is a difference, and it removes the race from the birth menu.

## `playerclass/ClassSpellBookAssembler.java` and `playerclass/ClassMagicAssembler.java`: a book keeps more spells than it declares, and a class whose books were all dropped loads as a non-caster

Found 2026-10-18 during `/port backend/parser/PlayerClassReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ClassSpellBookAssembler.java:228` throws when a book holds more spells than it declares, and `ClassMagicAssembler.java` throws for a book it cannot build instead of returning an empty list. The bullets below describe the state before the fix.]

### What C does

- `parse_class_book` in `init.c` allocates `spells` slots and remembers the count in `book_max_spells`; `parse_class_spell` returns
  `PARSE_ERROR_TOO_MANY_ENTRIES` for a `spell:` line once the book holds that many.
- A bad book (unknown tval, too many books, unknown realm) stops the load, so no class is ever left with fewer books than its file
  gives it.

### What Java does

- `ClassSpellBookAssembler.java` ignores the declared spell count: the code that read it is commented out, with a note that the
  count comes from the size of the spell list. A book declaring 1 spell and followed by 2 loads with 2.
- `ClassMagicAssembler.java` records a soft error and moves on when a book was dropped, which returns an empty list, so
  `PlayerClassAssembler.java` stores `ClassMagic.NONE`. The class loads as a non-caster alongside the error.
- `PlayerClassReaderTest.moreSpellsThanDeclaredLoadHereWhereCRejectsThem` and
  `aClassWhoseOnlyBookIsDroppedLoadsAsANonCasterAlongsideTheError` pin them.

### Impact

- None on the shipped data: every book's declared count matches its spells, and every book resolves.
- A miscounted book loads with all its spells here where C stops, which hides a typo in the count. A class that lost every book is
  in the registry as a non-caster; `PlayerDataLoader.loadPlayerClasses()` sees the error, but anything calling the reader directly
  gets the class.

## `trap/TrapAssembler.java`: a bad effect line keeps the trap with a `null` effect list, and an absent `graphics:` or `visibility:` line gives a `null` display character or power

Found 2026-10-18 during `/port backend/parser/TrapReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the class block (`TrapAssembler.java:67-101`) says an absent `visibility:` gives `Random.Zero()`, an unknown flag or save flag and a bad effect block throw, and `flags:MAX` and `save:MAX` follow C. Read as Javadoc and the fatal throws at `:151-244`. The bullets below describe the state before the fix.]

### What C does

- `parse_trap_effect` and `parse_trap_effect_xtra` in `init.c` return the error from `grab_effect_data` for an unknown effect, so the load
  stops.
- `mem_zalloc` leaves a record's `d_char`, `d_attr` and `power` at zero when `graphics:` or `visibility:` never ran, and
  `place_trap` in `trap.c` goes on to `randcalc(new_trap->kind->power, ...)`, which is 0 for a zero `random_value`.
- `parse_trap_flags` and `parse_trap_save_flags` look each name up with `lookup_flag`. `trap_flags` and `list_obj_flag_names` both start
  with `NONE`, and neither holds a `MAX`.
- `trap.c` tests `kind->msg`, `msg_good`, `msg_bad` and `msg_xtra` for `NULL` before printing them, and the four are `NULL` when the
  line is absent.

### What Java does

- `TrapAssembler.java` (`assemble`, the two `EffectAssembler.assemble` calls) keeps the result without a null check. The `EffectAssembler`
  Javadoc says it returns `null` when any effect failed and that every caller drops the whole record; this one does not, and it has
  already counted the record in `trapKindIndex`.
- So `effect:NOTANEFFECT` records a soft error and the kind loads with a `null` effect list. `TrapKind.getEffect()` and `getEffectXtra()`
  then throw `NullPointerException` from `Collections.unmodifiableList(null)`.
- With no `graphics:` line the display character is `null`, and with no `visibility:` line the power is `null`. Five shipped kinds
  have no `visibility:` line (`no trap`, `glyph of warding`, `decoy`, `door lock` and `web`), so their power is `null` where C's is a zero
  `random_value`.
- An absent `msg:`, `msg-good:`, `msg-bad:` or `msg-xtra:` line is the empty string, not `null`, and so is `desc:`.
- `TrapEnum.valueOf("TRF_" + flag)` and `ObjectFlag.valueOf("OF_" + flag)` accept the sentinels, so `flags:MAX` and `save:MAX` load. `NONE`
  is valid in both languages.
- `TrapReaderTest.aBadEffectKeepsTheTrapWithNullEffectsHereWhereCQuits`, `aBadExtraEffectKeepsTheTrapWithNullExtraEffectsHereWhereCQuits`,
  `aKindWithNoGraphicsLineHasNoDisplayCharacterHereWhereCHasZeroes`, `aKindWithNoVisibilityLineHasNullPowerHereWhereCHasAZeroRandom`,
  `fiveShippedKindsHaveNullPowerHereWhereCHasAZeroRandom`, `anAbsentMessageIsEmptyTextHereWhereCHasNull`, `flagMaxLoadsHereWhereCRejectsIt`
  and `saveMaxLoadsHereWhereCRejectsIt` pin them.

### Impact

- None on the shipped data: every effect resolves, and every record has `graphics:`.
- A bad effect line in a modded `trap.txt` loads a trap that crashes the first time its effects are read, and `TerrainDataLoader.loadTraps()`
  does not look at the kinds beyond the first.
- The five kinds with a `null` power are the glyph, decoy, door lock and web that `cave-square.c` looks up by name and hands to `place_trap`, so the
  trap-placing port will hit a `null` power unless the assembler or the caller supplies `Random.Zero()`. Code that prints a trap message will need to
  test for empty text where C tests for `NULL`.
- Javadoc: the "Error policy" paragraph of the `TrapAssembler` class block lists colour, flag, save flag and number failures but not
  effects, and names an unresolvable colour as a reachable case when the lexer already rejects it.

## `playerproperty/PlayerPropertyAssembler.java`: a `code:` on an element record loads, a `value:` on a player or object record is kept, an `aux` of `00` or `-0` is set, `code:MAX` loads for an object, and an unknown code drops the record

Found 2026-10-18 during `/port PlayerPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: the class block (`PlayerPropertyAssembler.java:41-100`) says a `code:` on an `element` record, a `value:` or aux that is not a number, and an unknown code each end the load, and that only an `element` record's `value:` is kept. The bullets below describe the state before the fix.]

### What C does

- `parse_player_prop_code` in `init.c` looks the code up with `code_index_in_array` only when the type is `player` (`player_info_flags`) or
  `object` (`list_obj_flag_names`). For any other type the index stays -1, so a `code:` on an `element` record is
  `PARSE_ERROR_INVALID_PLAY_PROP_CODE`, and so is a name that is not in the list. The load stops.
- `list_obj_flag_names` is `NONE` and the object flags, with no `MAX`.
- `finish_parse_player_prop` copies `type`, `index`, `desc` and `name` for a record that is not an `element`, and not `value`, which
  `mem_zalloc` leaves at 0. An `element` record's `value` is copied to each expansion.
- `aux` is an `int` that `parse_player_prop_bindui` tests with `parser_getint(p, "aux") != 0`, and `strtol` reads `00` and `-0` as 0.
- A `bindui:` value that is not `special` is read with `strtol`; a failure is `PARSE_ERROR_NOT_NUMBER` and INT_MIN or INT_MAX is
  `PARSE_ERROR_INVALID_VALUE`, both hard errors.
- `bind_player_ability_to_ui_entry_by_name` returns 1 when `ui_entry_search` finds no entry, and `finish_parse_player_prop` ignores the
  result, so the binding is lost without a message.

### What Java does

- `PlayerPropertyAssembler.java` (`assemble`): when `record.code()` is not empty it resolves it for an `element` record as well, with
  `ElementEnum.valueOf("ELEM_" + code)`, then overwrites the result with each element in the expansion. `code:ACID` on an element record
  loads 25 properties with no error, and `code:BOGUS` drops the record with a soft error.
- `assemble` passes `value` to the `PlayerProperty` for every type, so a `value:` on a `player` or `object` record is kept.
- `assemble` sets `aux` with `!b.get(2).equals("0")`, a string test, so `00` and `-0` are set.
- `ObjectFlag.valueOf("OF_" + record.code())` accepts the sentinel, so `code:MAX` on an `object` record loads with `OF_MAX`. `PlayerFlag` has
  no `PF_MAX`, so the same line on a `player` record is dropped with a soft error, as C rejects it.
- An unresolvable code, whatever the type, adds "Record starting at line: n has illegal code" and `continue`s, dropping the record where C
  stops the load.
- A `bindui:` value that is not a number, or is INT_MIN or INT_MAX, drops just that binding with a soft error; the record still loads. The
  limits themselves match C.
- The binding keeps the raw entry name, `name + tag`, and nothing looks it up, so an entry that does not exist is never noticed.
  The UI layer is meant to resolve them; the open item is in `docs/ThingsNotToDrop_UPTO_20261016.md`.
- `PlayerPropertyReaderTest.aCodeOnAnElementRecordIsAcceptedHereWhereCRejectsIt`, `aValueOnAPlayerRecordIsKeptHereWhereCDropsIt`,
  `aValueOnAnObjectRecordIsKeptHereWhereCDropsIt`, `anAuxOfDoubleZeroIsAuxHereWhereCReadsZero`,
  `anAuxOfMinusZeroIsAuxHereWhereCReadsZero`, `codeMaxLoadsForAnObjectRecordHereWhereCRejectsIt`,
  `aCodeInTheOtherFlagListIsDroppedHereWhereCQuits`, `aBadBindingValueDropsOnlyThatBindingHereWhereCQuits`,
  `aBindingToAnUnknownEntryIsKeptHereWhereCDropsTheBindingQuietly` and
  `bindingValuesAtTheEdgesOfIntAreRejectedExactlyAtTheLimits` pin them.

### Impact

- None on the shipped data: every code resolves, only the three `element` records carry a `value:`, no `aux` is written as `00` or `-0`,
  and no `element` record has a `code:`.
- A `value:` kept on a `player` or `object` property is read as an element strength by nothing today, but any code that tests
  `getValue()` without checking the type will see a number C would have zero.
- A bad code in a modded file loses one property in Java and the whole load in C, with a message in the error list that
  `PlayerDataLoader.loadPlayerProperties()` reports.
- The Javadoc of `assemble` lists "whole-record skip" for an unresolvable code but not that an `element` record's code is resolved and then
  discarded, and the class block still cites C line numbers for `finish_parse_player_prop` and `my_strcap`.

## `GameConstantsAssembler`: negative values and overflow differ from C

Found 2026-10-19 during `/port GameConstantsReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-24: all nine scalar handlers refuse a negative value (`GameConstantsAssembler.java:756-1218` and `:1291`), and the two critical-level handlers refuse a leading minus (`:228`, `:374`). A number outside `int` goes through `ParseUtils.parseIntString` (`:1323`); what that does above `INT_MAX` was not re-read on 26-11-24. The bullets below describe the state before the fix.]

### What C does

- The `parse_constants_*` handlers for `level-max`, `mon-gen`, `mon-play`, `dun-gen`, `world`, `carry-cap`, `store`, `obj-make` and
  `player` return `PARSE_ERROR_INVALID_VALUE` when `value < 0`. The `melee-critical`, `ranged-critical`, `o-melee-critical` and
  `o-ranged-critical` handlers have no such check, and `melee-critical:chance-offset:-60` relies on that.
- An `int` is read with `strtol`, so a value too big for an `int` is truncated without complaint.

### What Java does

- `GameConstantsAssembler.java`: the nine scalar handlers store whatever `coerceInt` returns, so `level-max:monsters:-1` and
  `world:max-depth:-1` load with no error.
- `coerceInt` is `Integer.parseInt`, so `world:max-depth:99999999999` is a soft error, "is not an integer", where C truncates it. The
  wording is also wrong for a number that merely does not fit.
- The `o-melee-critical-level` and `o-ranged-critical-level` rows do match C: a zero or negative `chance` and a negative `dice` are
  refused, by the builder.
- `GameConstantsReaderTest.aNegativeConstantLoadsHereWhereCRefusesIt` and `anOverflowingValueIsRefusedHereWhereCTruncatesIt` pin them.

### Impact

- None on the shipped data: every value in `constants.txt` outside the two critical handlers is zero or more.
- A negative constant in a modded file loads and flows into the game, where C refuses the file.

## `vault/VaultAssembler.java`: zero rows or columns, a case-insensitive `type:` and a row-count check differ from C, and a bad record is dropped instead of stopping the load

Found 2026-10-19 during `/port VaultReader.java`. Not fixed. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `VaultAssembler.java` loads zero rows and columns, wraps `rows:`, `columns:`, the depths and the rating to a byte, reads `type:` case-exactly, refuses the `NONE` room flag and stops the load on every fault. `VaultAssemblerTest` and `VaultReaderTest` passed. The bullets below describe the state before the fix.]

### What C does

- `parse_vault_rows` and `parse_vault_columns` in `generate.c` refuse only a value over the room builder's `max_height` or `max_width`
  (`PARSE_ERROR_VAULT_TOO_BIG`), so `rows:0` and `columns:0` are accepted.
- The `type:` string is matched against `room_builders[i].name` with `streq`, so `lesser vault` is `PARSE_ERROR_NO_ROOM_FOUND`.
- `parse_vault_d` refuses a `D:` line whose length is not `columns`, and nothing checks that there are `rows` of them.
- `parse_vault_flags` stops at the first name `grab_flag` rejects and returns `PARSE_ERROR_INVALID_FLAG`.
- Every `PARSE_ERROR_*` from a data file is fatal at start-up, through `quit("Cannot initialize vaults")`.

### What Java does

- `VaultAssembler.java`: `rows <= 0` and `columns <= 0` are refused as well as anything over the cap, so a zero-sized vault is dropped.
- `VaultAssembler.java`: the `type:` text goes through `toUpperCase()` before the `switch`, so `lesser vault` resolves to `LESSER_VAULT`.
- `VaultAssembler.java`: the number of `D:` lines must equal `rows`, and a mismatch in either direction drops the record with one "bad map"
  message.
- `VaultAssembler.java`: every bad flag in a record is reported, then the record is dropped.
- A dropped record is a soft error, so the other vaults load; `DungeonLoader.loadVaultTemplates` stops start-up only when the result has
  errors and no vaults.
- `VaultReaderTest.zeroRowsAreRefusedHereWhereCAcceptsThem`, `theVaultTypeNameIsMatchedCaseInsensitively`, `tooFewMapRowsDropsTheRecord` and
  `unknownFlagsDropTheRecordAndReportEveryBadFlag` pin them.

### Impact

- None on the shipped data: all 162 records have a positive size within their cap, a type spelt as C spells it, the right number of
  rows, and only `FEW_ENTRANCES`.
- A modded `vault.txt` with a zero-sized vault or a ragged layout loads without that vault in Java, where C refuses the file or, for a short
  row count, leaves the tail of `vault.text` unwritten.

## `roomprofile/RoomProfileAssembler.java`: zero rows or columns, a map-shape check C does not make, an unbounded `type:`, `rating:` and `doors:`, and a Javadoc that gets the order wrong

Found 2026-10-19 during `/port RoomProfileReader.java`. Not fixed. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `RoomProfileAssembler.java` wraps `type:`, `rating:`, `rows:`, `columns:` and `doors:` to a byte, leaves the layout unchecked, refuses the `NONE` flag and returns the templates in reverse file order. `RoomProfileAssemblerTest` and `RoomProfileReaderTest` passed. The bullets below describe the state before the fix.]

### What C does

- `parse_room_height` and `parse_room_width` in `generate.c` refuse only a value over the `room template` builder's `max_height` or
  `max_width` (`PARSE_ERROR_VAULT_TOO_BIG`), so `rows:0` and `columns:0` are accepted.
- `parse_room_d` appends each `D:` line to `t->text` with no length check, and nothing checks that there are `rows` of them.
- `typ`, `rat`, `hgt`, `wid`, `dor` and `tval` in `struct room_template` are `uint8_t`, so a value over 255 wraps (`type:257` is stored as 1)
  and a negative `rating:` wraps too (`-1` is 255).
- `parse_room_flags` stops at the first name `grab_flag` rejects and returns `PARSE_ERROR_INVALID_FLAG`.
- `parse_room_name` points each new record's `next` at the previous head, so `room_templates` runs from the last template in the file to the
  first.
- Every `PARSE_ERROR_*` from a data file is fatal at start-up, through `quit("Cannot initialize room templates")`.

### What Java does

- `RoomProfileAssembler.java`: `rows < 1` and `columns < 1` are refused as well as anything over the cap, so a zero-sized template is
  dropped.
- `RoomProfileAssembler.java`: every `D:` line must be exactly `columns` long and there must be exactly `rows` of them; each wrong-length
  line is reported, then the record is dropped, and a wrong count drops it with one "wrong number of rows" message.
- `RoomProfileAssembler.java`: `type`, `rating` and `doors` are stored as `int` with no range check, so `type:257` keeps 257, where the C
  field would hold 1. (A negative `type:` or `doors:` is the lexer's doing, see `docs/grammar_issues.md`.)
- `RoomProfileAssembler.java`: every bad flag in a record is reported, then the record is dropped.
- `RoomProfileAssembler.java`: `assemble` prepends each template with `addFirst`, which matches C's reverse order, but its Javadoc says the
  result is "in file order".
- `RoomProfileReaderTest.columnsOutsideTheTemplateBoundsAreRejectedAtBothEnds`, `aRaggedMapRowDropsTheRecordAndReportsEveryBadRow`,
  `tooFewMapRowsDropsTheRecord`, `anUnknownFlagDropsTheRecordAndReportsEveryBadFlag`, `aTypeThatDoesNotFitAByteIsKeptHereWhereCTruncatesIt`
  and `theResultRunsInReverseFileOrderAsInC` pin them.

### Impact

- None on the shipped data: all 500 records have a positive size within 11 by 33, rectangular maps with the right number of rows, a
  `type:` of 1, and only `FEW_ENTRANCES`.
- A modded `room_template.txt` with a zero-sized or ragged template loads without that template in Java, where C refuses the file for an oversized
  one and loads a ragged or zero-sized one. A `type:` over 255 is kept, so it never matches the builder's type 1 where C's wrapped value
  might.

## `dungeonprofile/DungeonProfileAssembler.java` and `RoomAssembler.java`: absent lines default to -1, and `pit:01` is not a pit

Found 2026-10-19 during `/port DungeonProfileReader.java`. Partly fixed 26-10-21: the unknown-name and bad-tunnel-or-streamer cases are closed. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `DungeonProfileAssembler.java:126-157` gives an absent `params:` or `alloc:` the 0 that `mem_zalloc` leaves, and `RoomAssembler.java:112-113` reads `pit` as a number and compares it with 1, so `pit:01` is a pit. The two bullets under "What Java does" that describe -1 defaults and `equals("1")` are out of date.]

### What C does

- `parse_profile_name` makes each record with `mem_zalloc`, so an absent `params:` or `alloc:` leaves `block_size`, `dun_rooms`, `dun_unusual`,
  `max_rarity` and `alloc` at 0. The weighted pick in `generate.c` skips any profile with `alloc <= 0`, and only `alloc == -1` makes the
  moria and labyrinth profiles reachable by the hard-coded tests.
- `parse_profile_room` stores `r->pit = (parser_getint(p, "pit") == 1)`, and `parser_getint` is `strtol` in base zero, so `pit:01` is 1.
- `parse_profile_name` returns `PARSE_ERROR_NO_BUILDER_FOUND` when the name is not in `cave_builders[]`, and `parse_profile_room` returns
  `PARSE_ERROR_NO_ROOM_FOUND` when the room name is not in `room_builders[]`. Both are fatal at start-up.
- A malformed number in any line is fatal for the whole file.

### What Java does

- `DungeonProfileAssembler.java`: `blockSize`, `rooms`, `unusual` and `rarity` start at -1 and keep it when there is no `params:` line, and
  `alloc` is -1 when there is no `alloc:` line. A modded `moria` or `labyrinth` with no `alloc:` is therefore selectable here and not in C.
- `RoomAssembler.java`: `pit` is `record.pit().equals("1")`, so `pit:01` is false.
- <span style="color:#006400">**CLOSED**</span> 26-10-21: `DungeonProfileAssembler.java` and `RoomAssembler.java` throw `DataFileParseException` for an unknown profile or room name,
  naming the name, the line and the file, as C quits on `PARSE_ERROR_NO_BUILDER_FOUND` and `PARSE_ERROR_NO_ROOM_FOUND`. `TunnelAssembler.java`
  and `StreamerAssembler.java` throw for any bad field and for a record count other than one, so a profile is never kept with a null `tun`
  or `str`. Before the fix an unknown name loaded with no error (a room kept a null `RoomType`) and a bad tunnel or streamer kept the profile.
- `DungeonProfileAssembler.java`: a `params:`, `min-level:` or `alloc:` value that will not convert is still a soft error that drops the
  profile, and a bad `room:` number still drops only that room. C quits on each. These are on the Stop-the-load list in
  `Old Docs/Issue_Approach_Order.md`, not closed here.
- `DungeonProfileAssembler.java`: the class Javadoc cites C line numbers (`generate.c:111-204`) and says a failed conversion costs "its own
  profile and no more", which is no longer true: an unknown name, or a bad tunnel or streamer field, stops the load. The `errors` and
  "fails closed" wording in `TunnelAssembler.java` and `StreamerAssembler.java` is stale for the same reason.
- `DungeonProfileReaderTest.anAbsentAllocIsMinusOneHereWhereCLeavesZero`, `absentDirectivesLeaveSentinelsRatherThanZeroes` and
  `aPitWrittenWithALeadingZeroIsNotAPitHereWhereCReadsOne` pin the open divergences. The closed ones are pinned as C does by
  `unknownRoomNameStopsTheLoadAsInC`, `aNearMissRoomNameStopsTheLoadAfterAGoodRoom` and `anUnknownProfileNameStopsTheLoadAsInC`, and
  `DungeonLoaderTest.unknownProfileNameStopsTheLoad`. An overflowing tunnel or streamer field no longer stops the load: it is clamped,
  under the accepted "integer too big for its C type" entry in `Accepted_Deviations.md`, and pinned by
  `DungeonProfileReaderTest.anOverflowingTunnelFieldIsClampedWhereCWraps` and `anOverflowingStreamerFieldIsClampedWhereCWraps`.

### Impact

- None on the shipped data: all 9 profiles give `params:` and `alloc:`, every name is a real builder, and the only pit is written `1`.
- A modded file that omits `alloc:` or `params:` or writes `pit:01` loads without complaint in Java and would build a level with the wrong
  weight or a missing pit flag, where C leaves the weight at 0 or reads the pit as 1. A misspelled profile or room name no longer reaches
  that stage: the load stops, as in C.

## `chesttrap/ChestTrapAssembler.java`: `destroy:` and `magic:` accept only `1`, and the file is rejected whole where C cannot reject it

Found 2026-10-19 during `/port ChestTrapReader.java`. Not fixed. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `destroy:` and `magic:` take any non-zero value, an absent `msg:` and `msg-death:` are `null`, and the whole-file rejection is an accepted deviation (`docs/Accepted_Deviations.md`, Chest trap). `ChestTrapAssemblerTest` and `ChestTrapReaderTest` passed. The bullets below describe the state before the fix.]

### What C does

- `parse_chest_trap_destroy` and `parse_chest_trap_magic` read an int and set the flag for any non-zero value.
- Nothing in `obj-chest.c` checks the order, the levels or the count of the records. The rules at the top of `chest_trap.txt` (first
  record is the no-trap, levels ascend, at most fourteen traps) are comments only, and the pval bit is just the doubling in
  `parse_chest_trap_name`.
- A level that will not convert is a fatal parse error for the whole file, as here.

### What Java does

- `ChestTrapAssembler.java`: `destroy` and `magic` are `"1".equals(...)`, so `destroy:2` or `magic:3` give false.
- `ChestTrapAssembler.java`: the records must match `ChestTrapCode.values()` position by position, levels must not descend, and any
  failure (or a short file) returns an empty list, so a modded file with a reordered, missing or extra trap loses every trap, where C
  loads whatever the file holds.
- `ChestTrapAssembler.java`: the `record.effect() == null` branch can never run, because the grammar's `@init` always supplies a list.
- `ChestTrapReaderTest.aNonZeroDestroyOtherThanOneIsFalseHereWhereCSetsIt`, `aNonZeroMagicOtherThanOneIsFalseHereWhereCSetsIt`,
  `codesOutOfEnumOrderAreRejected`, `levelsThatDescendAreRejected` and `aValidPrefixOfTheFileIsStillRejectedAsIncomplete` pin them.

### Impact

- None on the shipped data: `destroy:` and `magic:` appear only as `1`, and the seven records are in `ChestTrapCode` order with ascending
  levels.
- A modded file with `destroy:2` loses the destroy behaviour; one with an extra or reordered trap is refused whole.

## `playertimed/PlayerTimedAssembler.java`: a one-character down message is dropped, `lower-bound:` is unchecked, unknown `flags:` tokens are ignored, `fail:` lines run in file order, and `exact` is a string test

Found 2026-10-19 during `/port PlayerTimedReader.java`. Not fixed. [<span style="color:#006400">**CLOSED**</span> 26-11-08: `PlayerTimedAssembler.java` keeps a one-character down message, limits `lower-bound:` to 0 to 32767, accepts only `NONSTACKING` in `flags:`, runs `fail:` lines in C's order and reads `exact` through `ParseUtils.isTrue`. `PlayerTimedReaderTest` and the `playertimed` assembler tests passed. The bullets below describe the state before the fix.]

### What C does

- `parse_player_timed_grade` nulls the `name` and `up_msg` when they are one character long (a dummy such as `-`), and copies
  `down_msg` as it stands, whatever its length.
- `parse_player_timed_effect_lower_bound` refuses a bound below 0 or above 32767 (`PARSE_ERROR_INVALID_VALUE`), because the duration
  is stored as an `int16_t`.
- `parse_player_timed_effect_flags` accepts only `NONSTACKING` and refuses any other token (`PARSE_ERROR_INVALID_FLAG`).
- `parse_player_timed_fail` links each new condition in at the head of the list, so `player_inc_check` walks the `fail:` lines from the
  last to the first.
- `parse_player_timed_flag_synonym` reads `exact` as an int and tests `!= 0`.

### What Java does

- `PlayerTimedAssembler.java`: `msgDown` is `length() > 1 ? msgDown : null`, so a one-character down message such as `:X` becomes null.
- `PlayerTimedAssembler.java`: `lowerBound` is whatever `Integer.parseInt` returns, so `lower-bound:40000` and `lower-bound:-1` load.
- `PlayerTimedAssembler.java`: the `flags` loop looks for `NONSTACKING` and ignores every other token, so `flags:WIBBLE` loads clean.
- `PlayerTimedAssembler.java`: `fails` is appended to in file order, so the list runs first line to last. A live resist check calls
  `equip_learn_element` before it tests, so the order is observable (see the disabled
  `PlayerTimedReaderTest.failLinesAreWalkedInTheOrderCBuildsThem`).
- `PlayerTimedAssembler.java`: `exactlySyn` is `!record.flagSynonymValue().equals("0")`, so `flag-synonym:AFRAID:00` is exact where C
  reads 0.
- `PlayerTimedReaderTest.aOneCharacterDownMessageIsKeptByCAndDroppedHere`, `aLowerBoundAbove32767LoadsHereWhereCRefusesIt`,
  `aNegativeLowerBoundLoadsHereWhereCRefusesIt`, `anUnknownFlagsTokenIsIgnoredHereWhereCRefusesIt` and
  `aFlagSynonymExactWrittenAsDoubleZeroIsExactHereWhereCReadsZero` pin them.

### Impact

- None on the shipped data: no `grade:` gives a down message of exactly one character (six give one at all, five of several characters and one empty), `lower-bound:1` appears once,
  `flags:NONSTACKING` appears once, and `exact` is written `0` or `1`.
- A modded file with a one-character down message loses it, one with an out-of-range lower bound loads a value the `int16_t` duration
  cannot hold in C, and a misspelt flag goes unreported. The `fail:` order only matters to which item is learned first, and only
  for effects with more than one `fail:` line (`POISONED` is the one that does).

## `visuals/VisualsCycleAssembler.java` and `VisualsFlickerAssembler.java`: no caps on groups, cycles or steps, a file with no `cycle:` block loads empty, and flicker cycles keep every step listed

Found 2026-10-19 during `/port VisualsReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-08 for the caps and the empty-cycler check only: `VisualsCycleAssembler.java` stops the load on more than 512 `cycle:` lines, a 33rd colour and an empty cycler, and silently drops a ninth group and a 65th new name in a group, as C does (the 2026-10-19 answer below was "enforce as C does"). `VisualsCycleAssemblerTest`, `VisualsReaderTest` and the other suites named in the brand entry passed this date. The flicker three-step rule was closed the same date: `VisualsFlickerAssembler.java` stores exactly three steps per base colour (a fourth is dropped, a short block is padded with dark), and `FlickerTable.getAttr` answers dark for an absent base colour as C's zeroed row does. `FlickerTableTest` (10) and `VisualsReaderTest.FlickerAssemblerUnit` (23) pin it and passed this date. The bullets below describe the state before the fix.]

### What C does

- `visuals_parse_context_new` in `ui-visuals.c` sizes the parse context from three caps: `VISUALS_GROUPS_MAX` (8) group names,
  `VISUALS_CYCLES_MAX` (64) cycles per group, and `VISUALS_STEPS_MAX` (32) steps per cycle. The cycle list holds `8 * 64 + 1` entries
  and starts at 1.
- `visuals_parse_cycle_color` returns `PARSE_ERROR_TOO_MANY_ENTRIES` for a 33rd colour on one cycle, and `visuals_parse_cycle` does the
  same for a 513th `cycle:` line. Both are fatal.
- A ninth distinct group name finds no slot, and a 65th distinct cycle name in a group finds no free slot. Both are dropped without an
  error, so those cycles never reach `visuals_parse_context_convert`.
- A cycle with the same group and name as an earlier one replaces it.
- `visuals_file_parser_finish` returns `PARSE_ERROR_INTERNAL` when the cycler is NULL, and `visuals_cycler_new(0)` is NULL, so a file with
  no `cycle:` block fails the load and `ui_visuals_module_init` quits.
- `visuals_flicker_new(MAX_COLORS, 3)` gives every colour a cycle of exactly three steps. `visuals_flicker_set_color` ignores a step
  index of 3 or more, and a colour with fewer than three lines keeps colour 0 (dark) in the remaining steps.

### What Java does

- `VisualsCycleAssembler.java`: `byGroup.computeIfAbsent(group, ...).put(name, ...)` has no limit, so 9 groups, 65 cycles in a group,
  513 cycles and 33 steps all load. A repeated group and name replaces the earlier cycle, as C does.
- `VisualsCycleAssembler.java`: an empty record list returns a one-element list holding an empty `VisualsCycler` with no error, so a
  flicker-only file loads. `MonsterDataLoader.loadVisualTables` documents that C fails here, but nothing on the Java side can, because
  the cycler is never null.
- `VisualsFlickerAssembler.java`: `byAttr` holds one `ColourCycle` per `flicker:` block with every step listed, and only for the base
  colours the file names. A colour with five lines keeps five steps, one with one line keeps one, and an unlisted colour has no entry.
- `VisualsReaderTest.aThirtyThirdCycleColourLoadsHereWhereCRefusesTheFile`, `aNinthGroupIsKeptHereWhereCDropsItsCycles`,
  `aSixtyFifthCycleInAGroupIsKeptHereWhereCDropsIt`, `aFiveHundredAndThirteenthCycleBlockLoadsHereWhereCRefusesTheFile` and
  `flickerOnlyFileYieldsAnEmptyCyclerButNoErrors` pin the cycler side. The flicker side had no test then, because `FlickerTable` had no
  accessor (it has `getAttr` now), and `ColourCycle.colourCycle` returns `null` for an empty step list, which the assembler would store; the grammar keeps
  that from happening on a real file.

### Impact

- None on the shipped data: `visuals.txt` has 2 groups, 10 and 28 cycles, at most 16 steps per cycle and exactly 3 per flicker colour,
  all 28 flicker base colours, and both kinds of block.
- A modded file that goes past a cap loads in Java where C refuses it (a 33rd step, a 513th block) or silently drops the extra (a ninth
  group, a 65th cycle). A modded file with only `flicker:` blocks loads here and stops start-up in C.
- A flicker cycle with other than three steps will show a different number of frames than C once the runtime lookup exists, and an
  unlisted base colour will have no cycle where C's reads dark.

### Question for Rowan

- Should the caps be enforced, or is "no limit" the intended Java behaviour? Refusing a 33rd step and a file with no `cycle:` block
  would match C; the dropped ninth group and 65th cycle are quiet data loss in C that Java need not copy. Whichever is chosen, the
  flicker table will want a three-step rule when `FlickerTable` gets its read path.

## `artifact/ArtifactAssembler.java`: a special artifact's kind is built bare, C copies the base's flags, kind flags and element info into it

Found 2026-11-07 during `/port` of the open assemblers. [<span style="color:#006400">**CLOSED**</span> 26-11-24: `ArtifactAssembler.java:453-470` copies the base's element info, object flags and kind flags into the new kind, adds `KF_INSTA_ART` and sets `isSpecialArtifactKind` from the kind index. Whether the kind's dice fields are still `null` was not checked. The bullets below describe the state before the fix.]

- C: `write_dummy_object_record` in `obj-init.c` zeroes the new kind, then copies the tval's object flags (`of_copy`), kind flags (`kf_copy`) and `el_info` (`memcpy`) from `kb_info[tval]`, and adds `KF_INSTA_ART`. Weight, cost, activation and the dice stay zero.
- Java: `ArtifactAssembler.java:376-384` calls `new ObjectKind()`, then sets the base, tval, sval name, level, glyph and `KF_INSTA_ART`. The object flags stay empty and the kind flags hold `KF_INSTA_ART` alone.
- `kind.setElInfo(elInfo)` at `ArtifactAssembler.java:380` hands the kind the artifact's own element map by reference, so the kind carries the artifact's `RES_` levels and base-element ignore bits, and none of the base's hates flags.
- The `ObjectKind(Artifact, String, ObjectBase)` constructor in `ObjectKind.java` does what C does: it copies the three sets, takes `KF_INSTA_ART`, zeroes the dice and sets `isSpecialArtifactKind`. Nothing in `src/main` calls it.
- A kind built the current way has `isSpecialArtifactKind()` false, and `PlayerKnowledge.java`, `ObjectKnowledge.java` and `ObjectUtils.java` all read it. Its dice fields are `null`.
- Shipped data: 14 special kinds are made on the first load.
