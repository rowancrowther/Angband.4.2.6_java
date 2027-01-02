# Accepted deviations from C

One register of every place the Java port knowingly behaves differently from Angband 4.2.6, and you have decided to
leave it. Add an entry when you accept a divergence; do not add findings you have not decided on.

Each entry gives the Java symbol, the C counterpart, what differs, why it cannot bite today, and when to revisit. No
line numbers (C or Java), as the house rule says; the Javadoc on the symbol carries the detail.

Seeded 2026-10-07 from `docs/ItemObject_round2/summary.md` (the "What was accepted as a divergence" list). The older
batch lists in `docs/ItemObject_port_batches.md` are not in the repo, so entries that only the summary names are
recorded here as the summary states them; fill in the detail when you next touch the symbol.

## Enum lookups

### Every enum's `lookup(String)` ignores case and takes the constant's prefix as optional, where C compares exactly

- **Java:** the `lookup` methods that turn a name into an enum constant, and their variants (`lookupByName`,
  `lookup`). Found on 2026-12-09: `Earthquake`, `TimedEffect`, `MonTimed`, `EffectNourish`, `GlyphType`,
  `Stats`, `EffectBaseType`, `EffectEnum`, `ProjectionEnum`, `ElementEnum`, `ObjectModifier`, `ObjectFlag`,
  `ObjectKindFlag`, `ObjPropertyType`, `RoomFlags`, `MessageType` (`lookup` and `lookupNoSentinel` only, since
  2026-12-27; `lookupByName` is strict, see the next entry), `ObjectFlagType` and, added 2026-12-14, `EquipmentSlotsEnum` and `MonsterRaceFlag`, and, added 2026-12-21, `PlayerFlag` (`PlayerFlag.lookup` ignores case and takes `PF_` as optional; `ObjectFlag.lookup`, already listed, takes `OF_` as optional but is exact on case), and, added 2026-12-23, `TerrainFlags`, `TerrainFeatureFlags` and `TrapEnum`. The rule covers any enum
  `lookup` added later, whether or not it is on this list. **C:** the matching `*_name_to_idx`, `lookup_*` and
  `grab_name` functions, which compare the whole name with `streq` (exact) in some places and `my_stricmp` (case
  ignored) in others, and never with a prefix.
- **Differs:** C finds a name only as the table spells it, bare. Java upper-cases the name and adds the constant's
  prefix (`EF_`, `QUAKE_`, `EN_`, `MON_TMD_`, `GLYPH_`, `STAT_`, `TMD_` and so on) when it is missing, so a lower-case,
  mixed-case or prefixed spelling finds the constant too. Where C is itself case-blind (`my_stricmp`: projections,
  stats, timed effects) only the prefix differs. A `null` name gives `null`, where C would crash.
  - `effect:NOURISH:inc_by`    C refuses, Java accepts
  - `effect:MON_TIMED_INC:slow`    C refuses, Java accepts
  - `effect:EARTHQUAKE:targeted:4`    C refuses, Java accepts
  - `effect:CURE:poisoned`    C accepts, Java accepts (`timed_name_to_idx` uses `my_stricmp`)
  - `effect:CURE:TMD_POISONED`    C refuses, Java accepts
- **Not every lookup is lenient today.** Some methods already match case exactly or take no prefix, and a method
  that is stricter than this entry is not a defect: the decision is that leniency is allowed everywhere, not that
  every method must be lenient. The sentinel finds (`X_NONE`, `X_MAX`) are a separate decision, 2026-12-06, and the
  per-enum entries below and elsewhere (`Earthquake.lookup`, the effect name, `ObjectModifier.lookup`,
  `ObjectFlag.lookup`, `ElementEnum.lookup`, the `PROJ_` prefix) stay as the worked examples. `MessageType.lookupByName`
  is strict, and has the next entry to itself.
- **Why:** the lookups serve port-side callers that hold a constant's name as well as the data-file parsers, and one
  rule is easier to hold than seventeen. The data files write the bare upper-case name everywhere.
- **Reach:** none from shipped data (checked for the effect names, 2026-12-09: none has a lower-case letter in the
  name or starts with the prefix). Hand-edited and modded files only.
- **Revisit:** "for the time being". Rowan is not yet sure it will stay: if the data-file parsers are meant to be as
  strict as C about names, the lookups the parsers call split into a strict one for data files and a lenient one for
  port-side callers, and this entry is taken out.
- **Accepted:** 2026-12-09, from the `/port Effect2Assembler.java` report (the `EffectNourish.lookup` and
  `MonTimed.lookup` observations), widened to every enum lookup at Rowan's direction. The list above was found by
  searching `src/main` for `lookup` methods taking a `String`; no method was audited individually for this entry.
- **Pinned by:** for `EffectNourish`, `caseIsIgnoredAndThePrefixIsOptionalHereWhereCIsExact` and
  `theAssemblerAcceptsLowerCasePrefixAndNoneHereWhereCRefusesThem` in `EffectNourishTest` (added 2026-12-09); for
  `GlyphType`, the same two names in `GlyphTypeTest` (added 2026-12-09); for `MonTimed`,
  `lookupIgnoresCaseAndTakesThePrefixAsOptional` (case and prefix) and `lookupFindsTheSentinelsAndRefusesTheRest`
  (`NONE`, `MAX` and `null`) in `MonTimedTest` (added 2026-12-09); for `EquipmentSlotsEnum`,
  `aLowerCaseOrPrefixedSlotTypeResolvesHereWhereCRefusesIt` (case and prefix, through the assembler:
  `weapon`, `Weapon`, `EQUIP_WEAPON` and `equip_weapon` all find `EQUIP_WEAPON`) in `BodyAssemblerTest` and
  `lookupFindsTheSentinels` (`NONE` and `MAX`) in `EquipmentSlotsEnumTest` (both added 2026-12-14); for
  `MonsterRaceFlag`, `thePrefixIsOptional` and `caseIsIgnored` (all 85 names of `list-mon-race-flags.h`, bare,
  prefixed and lower case) and `noneIsFound` (`NONE` finds `RF_NONE`; the header has no `MAX` row, so `MAX` finds
  nothing, pinned by `aNameWithNoRowFindsNothing`) in `MonsterRaceFlagTest` (added 2026-12-14), through the Monster
  assembler, `anRfPrefixedFlagIsAcceptedHereWhereCRefusesIt` in `MonsterReaderTest` (`flags:RF_MALE` and
  `flags-off:RF_SPIRIT`; prefix only, as the lexer takes no lower case; added 2026-12-18), through the Monster
  base assembler, `anRfPrefixedFlagIsAcceptedHereWhereCRefusesIt` in `MonsterBaseReaderTest` (`flags:RF_ANIMAL`;
  prefix only, for the same reason; `NONE` is refused there as in C, through `lookupNoSentinel`; added 2026-12-18),
  and, through the Brand assembler, `aResistFlagIsCaseAndPrefixLenient` and `aVulnFlagIsCaseAndPrefixLenient` in
  `BrandAssemblerTest` (`im_fire`, `RF_IM_FIRE`, `Im_Fire` and `rf_im_fire` for the resist flag and the matching four
  for the vuln flag, all found where C refuses them; recorded 2026-12-15), and, through the Slay assembler,
  `aRaceFlagIsCaseAndPrefixLenientHereWhereCRefusesIt` in `SlayAssemblerTest` (`evil`, `Evil`, `RF_EVIL` and
  `rf_evil`; only the prefix is reachable from a file, as the lexer takes no lower case; `NONE` is refused as in C,
  through `lookupNoSentinel`; added 2026-12-23), and, through the Summon assembler,
  `aRaceFlagIsCaseAndPrefixLenientHereWhereCRefusesIt` in `SummonAssemblerTest` (`undead`, `Undead`, `RF_UNDEAD` and
  `rf_undead`; only the prefix is reachable from a file, and `NONE` is refused as in C, for the same reasons; added
  2026-12-23), and, through the Terrain feature assembler, `everyLookupIsCaseAndPrefixLenientHereWhereCRefusesIt` in
  `TerrainFeatureAssemblerTest` (`TerrainFlags` for the code and the mimic, `TerrainFeatureFlags` for the flags and
  `MonsterRaceFlag` for the resist flag, each lower case, mixed case and prefixed; only the prefix is reachable from a
  file, as the lexer takes no lower case; added 2026-12-23), and, for `TrapEnum`, through the Trap assembler,
  `aTrapFlagIsCaseAndPrefixLenientHereWhereCRefusesIt` in `TrapAssemblerTest` (`trap`, `Trap`, `TRF_TRAP` and
  `trf_trap`; only the prefix is reachable from a file, and `NONE` and `MAX` are refused as in C, through
  `lookupNoSentinel`; added 2026-12-23), and, for `PlayerFlag`, through the class
  assembler, `aPrefixedFlagNameLoadsHereWhereCRefusesIt` (`PF_ZERO_FAIL`, and `OF_SUST_STR` for `ObjectFlag`) and
  `aLowerCasePlayerFlagLoadsHereWhereCRefusesIt` (`zero_fail` and `Zero_Fail`) in `PlayerClassAssemblerTest` (the
  tests predate this record; recorded 2026-12-21). `aCodeIsFoundOnlyInTheListForItsType` in
  `PlayerPropertyAssemblerTest` shows what the `code:` of a player property lets through (`rock` and `PF_ROCK`
  load) but is not the pin. The other lookups on the list above have no pin recorded here yet.

### `MessageType.lookupByName` takes a message name in capitals only, where C ignores case

- **Java:** `MessageType.lookupByName`, through `lookupStrictNoSentinel`. **C:** `message_lookup_by_name`
  (`message.c`), which compares each name with `my_stricmp`.
- **Differs:** C finds a message name in any case. Java finds it only as `list-message.h` spells it, in capitals. Both
  refuse the `MSG_` prefix and `NONE`, both find `MAX`, and both read a message number the same way.
  - `msgt:SUM_MONSTER`    C accepts, Java accepts
  - `msgt:sum_monster`    C accepts, Java refuses
  - `msgt:Sum_Monster`    C accepts, Java refuses
  - `msgt:MSG_SUM_MONSTER`    C refuses, Java refuses
  - `msgt:20`    C accepts, Java accepts
- **Why:** a message name in a data file is held to the strict form: no prefix, correct capitals.
- **Reach:** none from shipped data. No message name in the shipped files has a lower-case letter. Hand-edited and
  modded files only: a lower-case name ends the load with an error that names the line. It applies wherever a file names
  a message: `msgt:` in `summon.txt`, `projection.txt`, `monster_spell.txt` and `player_timed.txt`, `msg:` in
  `blow_methods.txt`, and the critical-level lines of `constants.txt`.
- **Revisit:** if a modded file that loads in C has to load here unchanged.
- **Accepted:** 2026-12-27. It replaces the note that `MessageType` folded some non-ASCII letters (`hıt`), which
  `lookupByName` no longer does.
- **Pinned by:** `lookupNameNotInCapitalsIsRefusedHereWhereCAcceptsIt` in `MessageTypeTest`, for every name, and through
  each reader or assembler by the tests whose names end in `HereWhereCAcceptsIt` or `WhereCIgnoresCase` in
  `GameConstantsReaderTest`, `BlowMethodAssemblerTest`, `BlowMethodReaderTest`, `SummonAssemblerTest`,
  `SummonReaderTest`, `MonsterSpellAssemblerTest`, `MonsterSpellReaderTest`, `PlayerTimedAssemblerTest`,
  `ProjectionAssemblerTest` and `ProjectionReaderTest`.

## ItemObject

### `copyCurses` with a non-null all-power-0 source

- **Java:** `ObjectUtils.copyCurses`. **C:** `copy_curses` and `curses_are_equal` (`obj-curse.c`).
- **Differs:** C allocates a zeroed `obj->curses` before skipping power-0 entries, and `curses_are_equal` treats that
  array as different from `NULL`. Java leaves an empty map, which `cursesAreEqual` reads as `NULL`, so it says equal.
- **Reach:** none from shipped data (no power-0 `curse:` line in `object.txt`, `ego_item.txt` or `artifact.txt`).
  Hand-built sources only.
- **Revisit:** if a fixture or generator ever builds a power-0 curse entry.
- **Accepted:** 2026-10-07. Marked in the `copyCurses` Javadoc.

### `addCurse` and `removeCurse` are simplifications

- **Java:** `ItemObject.addCurse`, `removeCurse`. **C:** `append_object_curse`, `remove_object_curse`.
- **Differs:** deliberate simplifications, not ports (Part A).
- **Revisit:** when curse application (`apply_curse`) is ported.

### `copy(false)` leaves `known` null

- **Java:** `ItemObject.copy`. **Source:** batch 2 list, as the summary records it.

### `flavourIsAware` on a kindless item

- **Java:** `flavourIsAware` against C's `object_flavor_is_aware`.
- **Differs:** only the null-kind answer differs (Part F). Batch list, as the summary records it.

### `hasFlag` ignores curse flags

- **Java:** `ItemObject.hasFlag`. **C:** `obj_has_flag`.
- **Differs:** no curse check.
- **Reach:** C's only caller is `obj_can_takeoff`, which is not ported.
- **Revisit:** when `obj_can_takeoff` is ported.

## Message

### The message log always exists, so C's `if (!messages) return;` has no counterpart

- **Java:** `Message.message`, `Message.messageType`. **C:** `msg`, `msgt` (`message.c`).
- **Differs:** C's `messages` pointer starts `NULL`, is allocated by `messages_init` and freed by `messages_free`, and
  `msg` and `msgt` return silently while it is `NULL`. Java's `messageLog` is a `static` field initialised at
  declaration and never reassigned, so there is no "store not loaded" state, and neither `message` nor `messageType`
  guards on it. There is no port of `messages_init` or `messages_free`.
- **Reach:** none in play. Messages load at startup, before any item can be learned, so `modMessage` and every other
  caller run with the log present in both languages.
- **Revisit:** if `messages_init` and `messages_free` are ported with the init modules. Then `messageLog` starts `null`
  and both `message` and `messageType` guard on it.
- **Accepted:** 2026-10-08. From `docs/ItemObject_round2/summary.md` item 12 (Part G). Marked in the `message` and
  `messageType` Javadoc.
- **Pinned by:** nothing. Java has no init or free function, so there is no "not loaded" state for a test to set up.
  Add the pin if `messages_init` and `messages_free` are ported.

### `messageAdd` has no 16-bit wrap guard on the repeat count

- **Java:** `Message.messageAdd`, `Message.MessageT.incrementCount`. **C:** `message_add` (`message.c`).
- **Differs:** C bumps the head's count only while `count != (uint16_t)-1`, so the 65536th identical message in a row
  starts a second entry. Java's count is an `int` with no guard, so the run stays one entry with count 65536.
- **Reach:** none in play. A run of 65536 identical messages is not reachable in a session.
- **Revisit:** if a front-end that walks the log needs C's entry boundaries.
- **Accepted:** 2026-11-25. From the `Message.java` onceover. Pinned by
  `MessageAddTest.aRunPastSixteenBitsStaysOneEntryHereWhereCStartsASecond`; marked in the `messageAdd` Javadoc.

### `sound` treats a null player or a player with no option set as "sound off"

- **Java:** `Message.sound`. **C:** `sound` (`message.c`).
- **Differs:** C reads `OPT(player, use_sound)` without checking that `player` exists. Java returns quietly for a
  null player and for a player whose option set is null.
- **Reach:** a message raised before a character exists (`msgt` takes the player from `GameState.getPlayer()`) is
  still delivered rather than crashing.
- **Revisit:** when the player is guaranteed to exist for every caller.
- **Accepted:** 2026-11-25. From the `Message.java` onceover. Pinned by `MessageTest.soundWithNoPlayerIsSilent` and
  `MessageTest.soundWithAPlayerWhoHasNoOptionSetIsSilent`; marked in the `sound` Javadoc.

### A bad directive after a full buffer empties the message

- **Java:** `Message.formatMessage`. **C:** `vstrnfmt` (`z-form.c`), called by `msg` and `msgt` (`message.c`).
- **Differs:** C stops reading the pattern when an ordinary character or a `%%` meets a full 1024-byte buffer, so it
  never sees anything later. `String.format` reads the whole pattern first.
  - `1024 × "a", then "%q"`    C gives 1023 × `a`, Java gives an empty message
- **Reach:** none known. It needs a pattern over 1023 characters with a programming error at the end.
- **Revisit:** if a pattern is ever built from data long enough to fill the buffer.
- **Accepted:** 2027-01-02. From the `/port Message.java` pass. Pinned by
  `MessageTest.aBadDirectiveAfterAFullBufferIsAnEmptyMessageHereWhereCKeepsTheText`; marked in the class Javadoc.

### `%f` and `%e` spell infinity, not-a-number and very large or very precise values differently

- **Java:** `Message.formatMessage`. **C:** `vstrnfmt` (`z-form.c`), which passes `%f` and `%e` to `snprintf`.
- **Differs:**
  - `"%f" of 1.0/0.0`    C gives `inf`, Java gives `Infinity`
  - `"%f" of NaN`    C gives `nan`, Java gives `NaN`
  - `"%.0f" of 1e23`    C gives `99999999999999991611392`, Java gives `100000000000000000000000`
  - `"%.20f" of 0.1`    C gives `0.10000000000000000555`, Java gives `0.10000000000000000000`
- **Reach:** none known. No `%f` or `%e` was found in C's `msg` or `msgt` calls.
- **Revisit:** if a message ever formats a floating-point number that can be infinite or needs more than 17
  significant digits.
- **Accepted:** 2027-01-02. From the `/port Message.java` pass. Pinned by
  `MessageTest.infinityAndNotANumberAreSpelledOutHereWhereCAbbreviates` and
  `MessageTest.digitsPastSeventeenAreZerosHereWhereCPrintsTheBinaryValue`; marked in the class Javadoc.

### A left-justified `%c` of `\0` keeps its padding

- **Java:** `Message.formatMessage`. **C:** `vstrnfmt` (`z-form.c`).
- **Differs:** C copies each formatted piece only up to its first `\0`, so the padding written after the zero is lost.
  Java formats the whole text and then removes the `\0`.
  - `"[%-5c]" with \0`    C gives `[]`, Java gives `[    ]`
  - `"[%5c]" with \0`    both give `[    ]`
- **Reach:** none known. No width on `%c` was found in C's `msg` or `msgt` calls.
- **Revisit:** if a message ever puts a left-justified width on a `%c`.
- **Accepted:** 2027-01-02. From the `/port Message.java` pass. Pinned by
  `MessageTest.aLeftJustifiedZeroCharacterKeepsItsPaddingHereWhereCDropsIt`; marked in the class Javadoc.

## Monster base

### `MonsterBase` holds C's one `text` member twice

- **Java:** `MonsterBase.inGameName` and `MonsterBase.description`; `MonsterBaseParseRecord.inGameName` and
  `description`; the `monsterBase` rule in `MonsterBaseGrammar.g4`. **C:** `monster_base->text` (`monster.h`), filled
  by `parse_mon_base_desc` (`mon-init.c`).
- **Differs:** C has one `text` member, which the C comment calls the in-game name and the data file calls the
  description. Java stores the same `desc:` text in two fields, and the grammar passes it for both.
- **Reach:** none. Both fields are always equal for a base read from `monster_base.txt`. Neither has an accessor yet.
- **Revisit:** when the first accessor is added, or when the record is next reworked. Then drop one component from the
  record, the grammar, the assembler and the `MonsterBase` constructor.
- **Pinned by:** `inGameNameCurrentlyMirrorsTheDescription` in `MonsterBaseGrammarTest` (named here 2026-12-18).
- **Accepted:** 2026-10-10. Marked in the `MonsterBase` and `MonsterBaseParseRecord` Javadoc.

### A blank or bar before the first flag on a `flags:` line

- **Java:** the `flags` rule in `MonsterBaseGrammar.g4`, with `FLAG_OR` in `MonsterBaseLexer.g4`. **C:**
  `parse_mon_base_flags` (`mon-init.c`), which splits the value with `strtok(flags, " |")`.
- **Differs:** `strtok` skips delimiters at the start of the value as well as between names, so C reads `flags: ANIMAL`,
  `flags:| ANIMAL` and `flags: | ANIMAL` as the one flag. The Java rule takes a flag or the end of the line straight
  after `flags:`, and the lexer makes the leading blank or bar a `FLAG_OR`, so each of these is a syntax error and the
  load stops.
- **Reach:** none from shipped data, where every `flags:` value starts with its first name. A hand-edited file with a
  blank after the colon. A blank or bar elsewhere in the list, and after the last name, loads as in C.
- **Revisit:** if the `flags` rule is ever changed to take a `FLAG_OR` straight after `FLAGS`. Then the pin below goes
  red, which is the prompt to take this entry out. The same decision applies to the other flag lists when they are
  brought to the same shape (Stage 7d of `Old Docs/Issue_Approach_Order.md`).
- **Pinned by:** `aBlankOrBarBeforeTheFirstFlagIsAHardErrorHereWhereCSkipsIt` in `MonsterBaseReaderTest`.
- **Accepted:** 2026-11-13, decided with you. A list of bars and blanks with no name (`flags:|`) is not part of this
  deviation: the rule takes it as no flags, as C does, and `aFlagListOfOnlyBarsLoadsWithNoFlagsAsInC` pins that. A
  `flags:` line with no final newline is not part of it either: the rule ends in `(FLAG_EOL | EOF)`, and
  `aFlagsLineWithNoFinalNewlineLoadsAsInC` pins it (Stage 7d of `Old Docs/Issue_Approach_Order.md`).

## Terrain

### An unknown terrain colour is rejected, where C reads it as white [<span style="color:#006400">**CLOSED**</span> 26-12-12]

- **Closed:** the difference is gone, so this is no longer a deviation. `COLOUR_VALUES` in
  `AngbandDisplayCharacter.g4` takes the rest of the line, and `TerrainFeatureAssembler.assemble` makes a
  `ColourEnum.fromCode` miss `COLOUR_WHITE`, as `color_text_to_attr` and `color_char_to_attr` (`z-color.c`) answer white
  for a colour they do not know. Pinned by `anUnknownColourNameDrawsWhiteAsInC` in `TerrainReaderTest` and by the
  `ColourCheck` tests in `TerrainDataLoaderFeaturesTest`. The closing is written up in `grammar_issues.md` (26-11-20).
  One difference is parked, not accepted: C cuts a `sym` at the next `:`, so `graphics:^:r:junk` is red in C and white
  in Java (`Parked.md`).
- **Originally accepted:** 2026-10-13, when the lexer had tokens only for the colours in C's table. Kept as a record of
  the change; delete it whenever you tidy this file.

### A terrain list with no `FEAT_NONE` is refused, where C loads it with a zeroed slot 0

- **Java:** `TerrainRegistry.setFeatures`, reached from `TerrainDataLoader.loadTerrainFeatures`. **C:**
  `init_parse_feat` and `finish_parse_feat` (`init.c`), with `cave_new` (`cave.c`).
- **Differs:** C allocates `f_info` as `FEAT_MAX` zeroed slots and never checks that every `FEAT_` code appeared, so a
  `terrain.txt` with no `code:NONE` loads and leaves slot 0 with a null name, glyph 0 and priority 0. `cave_new` then
  zero-fills each square, so its `feat` is index 0 and the load goes on. Java finds a feature by code, not by index, so
  the same file would make `TerrainRegistry.lookupFeature(FEAT_NONE)` return `null`, and the `Chunk` constructor would
  hand that `null` to every square. `setFeatures` instead throws `IllegalStateException` for a non-null list with no
  `FEAT_NONE` feature. The check runs before the assignment, so a refused list is not installed and the registry keeps
  the list it had; `TerrainDataLoader` installs the list before it numbers the shops, so a refused file leaves
  `store_max` alone too. A `null` list is not checked, because it is how the registry is unloaded. The position of
  `FEAT_NONE` in the list does not matter. Every other missing code still loads and gives `null` from the lookup, as
  the `TerrainDataLoader` Javadoc says.
- **Reach:** none from shipped data, whose `terrain.txt` has `code:NONE` first. A hand-edited or truncated file only.
- **Revisit:** if a file with no `code:NONE` is ever meant to load, in which case the registry would need a built-in
  blank feature to give the squares, or if the other `FEAT_NONE` lookups (`GridData`, `Square`, `Chunk.squareForget`)
  are changed to guard against `null` themselves.
- **Accepted:** 2026-12-01. Pinned by `setFeaturesRefusesAListWithNoFeatNone`, `aRefusedListIsNotInstalled`,
  `aRefusedListIsNotInstalledOverNothing` and `setFeaturesAcceptsFeatNoneAnywhereAndNull` in `TerrainRegistryTest`, and
  by `noFeatNoneIsRefused` and `onlyFeatNoneLoads` in `TerrainDataLoaderFeaturesTest`; marked in the `TerrainRegistry`
  and `TerrainDataLoader` Javadoc. Not a "C crashes, Java throws" case: C does not crash at the point of loading.

### A terrain `priority:` above 255 is kept whole, where C keeps its low 8 bits

- **Java:** `TerrainFeatureAssembler.assemble`, which hands the value to `Feature.priority`, an `int`. **C:**
  `parse_feat_priority` (`init.c`), which stores it in the `uint8_t priority` of `struct feature` (`cave.h`).
- **Differs:** C reads the number as an `unsigned int` and the store keeps only the low 8 bits. Java keeps the number.
  - `priority:255`    C stores 255, Java stores 255
  - `priority:256`    C stores 0, Java stores 256
  - `priority:300`    C stores 44, Java stores 300

  A number above the `int` range is clamped first, which is the ParseUtils entry "An integer too big for its C type is
  clamped, where C wraps it".
- **Why:** a large number is meant as a high priority, and the wrap comes from the size of C's field, not from a rule.
- **Reach:** none from shipped data, whose highest `priority:` is 25. Hand-edited and modded files only. The one C
  reader is `display_map` (`ui-map.c`), which draws the highest priority among the squares sharing a map cell; nothing
  in the port reads the value for drawing yet (checked 2026-12-23).
- **Revisit:** when `display_map` is ported. Its per-cell "best so far" must be an `int` too, not a byte.
- **Accepted:** 2026-12-23, from the `/onceover TerrainFeatureAssembler.java` report (finding 1). Pinned by
  `aPriorityAbove255IsKeptWholeHereWhereCKeepsTheLowEightBits` in `TerrainFeatureAssemblerTest`; marked in the
  `TerrainFeatureAssembler.assemble` Javadoc.

## Rational

### `Rational` holds signed 63-bit values, where C's `my_rational` holds unsigned 32-bit ones

- **Java:** `Rational` (`multi`, `add`, `toUint`, and the constructors). **C:** `struct my_rational`,
  `my_rational_construct`, `my_rational_product`, `my_rational_sum` and `my_rational_to_uint` (`z-util.c`, `z-util.h`).
- **Differs:** C stores two `unsigned int` and, when an exact result will not fit, approximates and saturates at
  `UINT_MAX`. Java stores two `long`, runs the same approximation algorithm at `Long.MAX_VALUE`, and saturates at
  `Long.MAX_VALUE`. Results agree exactly while every numerator and denominator stays below 2^32; above that Java is
  exact where C has approximated (`4294967295 + 1` is `4294967296/1` in Java and `4294967295/1` in C). `toUint` does not
  saturate at `UINT_MAX` either. Java also takes negative values and a negative denominator, and throws
  `IllegalArgumentException` on a zero denominator where C asserts.
- **Reach:** none from the game. C's callers (`obj-info.c`, `player-path.c`, `obj-randart.c`, `wiz-stats.c`, and `mean`
  and `variance` in `z-util.c`) work on dice, counts and turn figures far below 2^32.
- **Revisit:** if a port ever needs C's exact `UINT_MAX` saturation, for example to reproduce a displayed figure.
- **Accepted:** 2026-10-14. Marked in the `Rational` Javadoc.

## NumberUtils

### `variance` saturates at `INT_MAX` for a value between `INT_MAX` and `INT_MAX + 1`

- **Java:** `NumberUtils.variance`. **C:** `variance` (`z-util.c`).
- **Differs:** C returns `INT_MAX` with a zero fraction only when the whole part of the variance is above `INT_MAX`,
  that is when the value is at least `INT_MAX + 1`. A value such as `INT_MAX + 1/2` comes back as `INT_MAX` with the
  fraction kept. Java returns one `Rational` and tests whether the value is above `Integer.MAX_VALUE`, so that
  `INT_MAX + 1/2` becomes `INT_MAX` exactly and the fraction is lost. Values up to `INT_MAX` and values from
  `INT_MAX + 1` upward agree.
- **Reach:** none shown. A differential run of 80,000 random cases against the compiled C found no difference, and a
  search for a small integer input inside the range found none (n = 2 cannot produce one).
- **Revisit:** if a displayed or compared variance ever needs the fraction of a value just above `INT_MAX`.
- **Accepted:** 2026-10-14. To be marked in the `variance` Javadoc by the stage 2 pass.

## ParseUtils

### An integer too big for its C type is clamped, where C wraps it

- **Java:** `ParseUtils.parseIntString` and `ParseUtils.parseString`, and every assembler that reads an integer
  through them. **C:** the `int` and `uint` parsing in `parser.c`, read into each `parse_*` handler's field.
- **Scope:** every integer field in every data file, unless a field is listed under **Excluded** below. A field is
  covered without being named here; only an exclusion needs an entry.
- **Excluded:** the flag figures read through `ParseUtils.isTrue`. Java refuses those outside the `int` range
  instead of clamping them; see the next entry.
- **Differs:** C reads the number with `strtol` (or `strtoul` for a `uint` field), which saturates at 64 bits, and
  stores it in a 32-bit field with no range check, so the low 32 bits are kept: `level:3000000000` becomes
  -1294967296 with no error, and `aim:4294967296` becomes 0, so false. Java clamps to
  `Integer.MIN_VALUE` and `Integer.MAX_VALUE`, so the first becomes 2147483647 and the second is true. A wrapped
  C value can be negative or tiny, and nothing downstream checks it. Examples from the activation fields:
  `get_use_device_chance` (`obj-util.c`) overflows its own arithmetic on a large `level`, `effects_power`
  (`obj-power.c`) adds a wrapped negative `power` to the item's power rating, and the random-artifact picker
  (`obj-randart.c`) lets a wrapped negative `power` past its `INHIBIT_POWER` filter.
- **Reach:** none from shipped data, where no integer comes near 32 bits. Hand-edited files only.
- **Revisit:** if a modded file ever needs C's exact wrapped value for a field, which is unlikely, since the wrapped
  value is the less useful one. Add that field under **Excluded** and handle it in its assembler.
- **Accepted:** 2026-10-22 for `activation.txt` (`aim:`, `level:`, `power:`), extended that day to every integer the
  activation assembler reads. Extended 2026-10-23 to every data file, by exclusion rather than inclusion, after the
  `ChestTrapAssembler` port pass found the same clamping on `level:`, `destroy:` and `magic:`. Marked in the
  `ParseUtils` class Javadoc. Corrected 2026-12-11: `destroy:` and `magic:` are read through `ParseUtils.isTrue`,
  which refuses rather than clamps, so they belong to the exclusion above and not to this entry. Pinned by
  `aValueTooBigForAnIntClampsWhereCWraps` in `ParseUtilsTest` (`channel/parser/`) for the base 0 reading; the other
  forms carry their own clamp rows (`theFixedBaseFormClampsAValueTooBigForAnInt` and
  `theDefaultFormClampsWhereCWraps` in `ParseUtilsTest`, `decimalClampsWhereCWraps` in `ParseUtilsRadixTest`), and
  `clampsWhereCWrapsToThirtyTwoBits` in `ParseUtilsStrtolTest` checks the reading in bases 0 and 10.

### A flag figure outside the `int` range is refused, where C wraps it

- **Java:** `ParseUtils.isTrue`, and the assemblers that read a flag figure through it: `SummonAssembler`
  (`uniques:`), `BlowMethodAssembler` (`cut:`, `stun:`, `miss:`, `phys:`), `ChestTrapAssembler` (`destroy:`,
  `magic:`), `ObjectProperty2Assembler` and `PlayerPropertyAssembler` (the `bindui` aux figure) and
  `PlayerTimedAssembler` (the `flag-synonym:` exactness). **C:** the `PARSE_T_UINT` branch of `parser_parse()` in
  `parser.c`, which keeps the result of `strtoul` in an `unsigned int`, and the handler that tests it for non-zero.
- **Differs:** C reads the token with `strtoul`, which saturates at 64 bits, and stores it in the 32-bit `uval`, so only
  the low 32 bits count: `destroy:4294967296` reads as 0, so false, and `destroy:2147483648` reads as non-zero, so
  true, with no error either time. `isTrue` reads the digits with `Integer.parseInt`, which throws for anything outside
  the `int` range, and answers empty, which the assembler turns into a thrown `DataFileParseException`. So both of
  those loads end in Java.
- **`ChestTrapAssembler` reads a different C branch (corrected 2026-12-15):** C registers `destroy int val` and
  `magic int val` (`init_parse_chest_trap` in `obj-chest.c`), so the `PARSE_T_INT` branch of `parser_parse()` applies:
  `strtol` in base 0 into an `int`, which keeps the low 32 bits of a `long`, not `strtoul`. It agrees with the figures
  above (`4294967296` is 0, `2147483648` is non-zero). It differs for `destroy:9223372036854775808`, where `strtol`
  saturates at `LONG_MAX`, the cast gives -1 and the flag is true, and for `destroy:-4294967296`, which reads as 0
  (false) and is not refused as a negative. Java refuses all of these, so its behaviour is unchanged. Apart
  from `SummonAssembler`, below, the other assemblers listed under **Java** were not re-checked for which branch their
  handler uses.
- **`SummonAssembler` reads the signed branch too (corrected 2026-12-23):** C registers `uniques int allowed`
  (`init_parse_summon` in `mon-summon.c`), so `uniques:` goes through the `PARSE_T_INT` branch and `strtol`, as the chest
  trap figures do, and the same figures differ. `uniques:-2147483648` is not part of this entry: it is inside the `int`
  range, C reads it as true, and Java's refusal of it is parked in `Parked.md`.
- **Reach:** hand-edited files only. In the shipped `blow_methods.txt`, `chest_trap.txt` and `summon.txt` every one of
  these figures is 0 or 1 (checked 2026-12-11); the `bindui` aux figure and the `flag-synonym:` exactness were not
  checked.
- **Why:** the refusal was accepted on 2026-10-27, after the clamp entry above had been extended to every data file
  (2026-10-23), and the `isTrue` Javadoc and `ParseUtilsIsTrueTest` record it. Why these fields were not clamped like
  the rest is not written down. `aim:` was moved out of this entry in 2026-12 (see "An `aim:` outside the `int` range
  is clamped").
- **Revisit:** if a modded file ever needs `isTrue` to accept a figure between `INT_MAX` and `UINT_MAX`, or a multiple
  of 2^32 to read false.
- **Accepted:** 2026-10-27. Pinned by `aFigureOutsideTheIntRangeIsRefusedWhereCWraps` in `ParseUtilsIsTrueTest`
  (`channel/parser/`). The assembler end of it for `BlowMethodAssembler` (the four flags, each refusing the
  three figures `2147483648`, `4294967295` and `4294967296`) is pinned by
  `aFlagOutsideTheIntRangeEndsTheLoadWhereCWraps` in `BlowMethodAssemblerTest` (`backend/parser/`), listed
  2026-12-14. The `ChestTrapAssembler` end (`destroy:` and `magic:`, each refusing `4294967296`, `2147483648` and
  `99999999999999999999`) is pinned by `aDestroyOrMagicTooBigForAnIntEndsTheLoadWhereCWraps` in
  `ChestTrapAssemblerTest` (`backend/parser/`), listed 2026-12-15.

## Flag

### `isFull` looks at the named flags only, where C also needs the padding bits on

- **Java:** `Flag.isFull`. **C:** `flag_is_full` (`z-bitflag.c`).
- **Differs:** C stores flags in whole bytes and answers true only when every byte is `0xFF`, which includes the spare
  bits above the last flag. With three flags in one byte, switching all three on one at a time leaves five bits off, so
  C answers false; it answers true only once `flag_setall` or `flag_negate` has filled the byte. Java has no spare
  bits, so it answers true as soon as every flag is on. The enum's `NONE` constant, C's flag 0, does not count in
  either.
- **Reach:** none. Nothing in C calls `flag_is_full` or the nine macros that wrap it, and nothing in `src/main` calls
  `isFull`.
- **Revisit:** if a port ever needs to tell a set filled flag by flag from one filled by `flag_setall`.
- **Accepted:** 2026-12-28, found during the `Flag.java` onceover. Marked in the `isFull` Javadoc. Pinned by
  `FlagViewTest.aFullViewReportsItself`.

### `count`, `isEmpty` and `isEqual` look at the named flags only, where C also reads the padding bits

- **Java:** `Flag.count`, `Flag.isEmpty` and `Flag.isEqual`. **C:** `flag_count`, `flag_is_empty` and `flag_is_equal`
  (`z-bitflag.c`).
- **Differs:** `flag_setall` and `flag_negate` also change the spare bits above the last flag, and these three functions
  read whole bytes. Java has no spare bits. With four flags in one byte, after `flag_setall`:
  - the count    C gives 8, Java gives 4
  - switch all four flags off, then ask if it is empty    C answers false, Java answers true
  - compare with a set that had the four switched on one at a time    C answers not equal, Java answers equal
- **Reach:** none. C fills or negates a set in three places: `rf_setall` on a monster lore's flags (`mon-lore.c` and
  `mon-init.c`) and `of_negate` in `equip_learn_after_time` (`obj-knowledge.c`). None of those sets is counted, compared
  or tested for emptiness before an intersection with a set that has no spare bits on.
- **Revisit:** if a port ever counts, compares or tests a set straight after `setAll` or `negate`.
- **Accepted:** 2026-12-28, found during the `Flag.java` port check. Marked in the Javadoc of all three. Pinned in
  `FlagTest.Population`: `count` by `setAllFillsTheSetAndWipeEmptiesIt`, `isEmpty` by
  `aFilledSetWithEveryFlagSwitchedOffIsEmptyWhereCKeepsThePadding` and `isEqual` by
  `aFilledSetEqualsOneSwitchedOnFlagByFlagWhereCComparesThePadding`.

### `inter` answers true only when a flag was switched off, where C answers true whenever the two sets differ

- **Java:** `Flag.inter`, and `Flag.mask`, which returns its answer. **C:** `flag_inter` and `flags_mask`
  (`z-bitflag.c`).
- **Differs:** C's comment promises "true is returned when changes were made", but the code raises the answer whenever
  the two arrays are not equal. Intersecting {A} with {A, B} leaves {A} as it was: C answers true, Java answers false.
  The set left behind is the same in both.
- **Reach:** none. Every C call of `flag_inter`, direct or through a macro, throws the answer away, and nothing calls
  `flags_mask`.
- **Revisit:** if a ported caller ever reads the answer.
- **Accepted:** 2026-12-28, found during the `Flag.java` onceover. Marked in the `inter` Javadoc. Pinned by
  `FlagTest.SetOperations.interWithASupersetChangesNothing`; `maskThatClearsNothingReportsNoChangeInBothForms` in the
  same class pins it for `mask`.

## FileHandler

### `getLine` does not cut a line inside a multi-byte UTF-8 character

- **Java:** `FileHandler.getLine`. **C:** `file_getl` (`z-file.c`).
- **Differs:** C fills a byte buffer and stops at `len - 1` bytes (or at the tab `break`), whatever the bytes are, so a
  multi-byte character can be cut in half and its first bytes returned as stray bytes. Java collects the same bytes,
  but when the line stopped because the buffer was full and the last bytes are an incomplete UTF-8 sequence, it drops
  them from the line and pushes them back onto the stream, so the next call starts on a whole character. The line can
  come back up to 3 bytes shorter than `len - 1`. The test is made on the bytes (lead byte against bytes present), never
  by looking for `�`, and never at a newline or end of file. Everything else (the byte counting, the tab stops, the
  `\r` rules) follows C.
- **Differs, second part:** `getLine` also refuses a `len` below 5 by throwing `IllegalArgumentException`, checked before
  anything else, so it does not depend on whether the handler is open. A buffer of `len - 1` bytes under 4 cannot hold
  the longest UTF-8 character, and the pushback above would then hand back an empty line without consuming a byte, so a
  caller looping on `getLine` would never finish. C accepts any `len`; `getLine(1)` to `getLine(4)` work there. The
  refusal throws rather than returning `null`, because `null` already means end of file.
- **Reach:** none from shipped data. Only a line whose `len - 1` cut-off falls inside a multi-byte character can show
  the pushback, and nothing passes a `len` under 5. The one caller, `AngFile.getLine`, passes 1024, and the longest line
  in any `.txt` or `.prf` file under `lib/` is 194 bytes (checked 2026-10-16). Hand-edited files only.
- **Revisit:** if a caller ever needs the line split at exactly `len - 1` bytes, as C does, or needs a `len` under 5.
- **Accepted:** 2026-10-16. Decided in 2026-10-16. The `len < 5` refusal was added the same day (option D of five
  considered). In `FileHandlerGetLineTest` the cut is pinned by `twoByteCharacterCutByTheLimitIsPushedBack` and the
  refusal by `lenBelowFiveThrows`; the tests beside each cover the edges (other character lengths, a whole character
  at the limit, a handler that is not open). Marked in the `getLine` Javadoc and at the pushback in its body
  (2026-12-04).

### `getLine` keeps a NUL byte and the rest of the line after it

- **Java:** `FileHandler.getLine`. **C:** `file_getl` (`z-file.c`).
- **Differs:** C copies every byte up to the newline into `buf`, a NUL included, and consumes the whole line. But `buf`
  is a C string, so every caller reads the line as ending at the NUL, and the bytes after it are lost. Java keeps the
  NUL and everything after it in the returned `String`. The bytes `a`, NUL, `b`, newline are `"a"` to C's caller and
  `"a\0b"` in Java. The next line starts in the same place in both.
- **Reach:** none from shipped data; no `.txt` or `.prf` file under `lib/` has a NUL in it. Hand-edited or damaged
  files only.
- **Revisit:** if a caller ever relies on a line ending at a NUL. The route is to cut the returned line at the first
  NUL, and flip the pin below.
- **Accepted:** 2026-12-04, finding 4 of the `FileHandler.java` onceover (`Old Docs/FileHandler_open_findings_261204.md`).
  Pinned by `getLineKeepsAnEmbeddedNul` in `FileHandlerPathAndModeTest`; marked in the `getLine` Javadoc.

### `skipBytes` refuses a negative count

- **Java:** `FileHandler.skipBytes`, reached through `AngFile.fileSkip`. **C:** `file_skip` (`z-file.c`), which is
  `fseek(f->fh, bytes, SEEK_CUR)`.
- **Differs:** `fseek` seeks backwards for a negative offset. Backward skips are not allowed in the port, so a negative
  count returns `false` and leaves the position where it was. This is the only deviation. Every forward case follows C:
  a zero count returns `true` and does not move, a skip of exactly the remaining bytes returns `true` and leaves the
  stream at end of file, and a skip past the end of the file also returns `true`, as `fseek` does on a regular file,
  with the next read reporting end of file.
- **Reach:** none on a sound savefile. The only C caller is `skip_block` in `savefile.c`, called from
  `savefile_get_description` to step over every block but `description`, and it passes the block's size, a `uint32_t`
  read from the header, to `file_skip`'s `int`. A sound size is never negative. A damaged size of `0x80000000` or more
  wraps negative: a size field of `E4 FF FF FF` becomes -28, the length of the block header, so C seeks back to the
  header it has just read and loops for ever. Java refuses the skip and reads on from the position the header left.
- **Revisit:** not planned; backward skips were ruled out on 2026-12-04. When `skip_block` is ported, hold `b->size`
  so that a damaged size is refused or caught rather than turned into a huge forward skip.
- **Accepted:** 2026-10-16, restated on 2026-12-04 as a rule (no backward skips) rather than a limit of the stream.
  The refusal is pinned once, by `negativeSkipIsFalseAndDoesNotMove` in `FileHandlerPathAndModeTest`; the second pin
  in `AngFileTest` was removed on 2026-12-04. The forward cases that agree with C are pinned by
  `fileSkipOfZeroSucceedsAndDoesNotMove` in `AngFileTest` and by
  `fileSkipOfExactlyTheRemainingBytesSucceedsAndLeavesEndOfFile` and
  `fileSkipPastTheEndReturnsTrueOnceTheStreamHasBeenRead` in `AngFileOpenReadTest`. Marked in the `skipBytes` Javadoc.

### `fileNewer` compares modified times at full precision, where C compares whole seconds

- **Java:** `FileHandler.fileNewer`. **C:** `file_newer` (`z-file.c`), which compares `st_mtime`.
- **Differs:** C's `st_mtime` is whole seconds, so two files modified within the same second are never newer than
  each other. Java compares the two `FileTime` values at the finest precision the file system reports, so two files
  modified 0.3s apart in the same second give true where C gives false. The existence rules (a missing first file is
  false, a missing second file is true) are the same, and so is the strict "later than" test.
- **Reach:** only a pair of files whose modified times fall in the same second. C's callers are the panic-save check in
  `ui-game.c`, which asks whether the panic file is newer than the savefile, and the tile-set check in `main-win.c`.
  Where the two were written in one second, C deletes the panic save as out of date and Java offers it. Hand-timed
  files only, and the offer is the safer way round.
- **Revisit:** if a caller ever needs C's whole-second answer, for example to reproduce a C save-and-panic ordering
  exactly. The route is to truncate both times to seconds (`FileTime.to(TimeUnit.SECONDS)`) before the comparison.
- **Accepted:** 2026-10-16. Already stated in the `fileNewer` Javadoc ("at the full precision the file system reports,
  with no rounding to whole seconds"). Open issue 11 in `Old Docs/FileHandler_open_issues.md` is ticked on this basis.
  Pinned by `fileNewerSeesAGapInsideOneSecondUnlikeC` in `FileHandlerPathAndModeTest`.

### `fileGetSavefile` names the file by UUID, with no retry cap, and does not cut a long name

- **Java:** `FileHandler.fileGetSavefile(base, ext, userName)`. **C:** `file_get_savefile` (`z-file.c`), which draws from
  `Rand_simple` (`z-rand.c`).
- **C does:** joins `base`, a number below 1000000, `.` and `ext` by concatenation, then, while that name exists, up to
  100 times, joins `base`, a fresh number, the retry count and `ext`. After the 100th retry it returns the last name
  even if it exists.
- **Java differs:** the name is `<directory of base><userName>-<UUID>.<ext>`, for example `/save/Rowan-3f2b8c1e-....old`
  for a `base` of `/save/Rowan`. A `base` ending in a separator is a directory and used whole (C's concatenation puts
  the name in that directory too); any other `base` loses its last component; a `base` with no parent, or a null or
  empty one, uses the working directory. The name does not start with `base`, so the savefile and its `.old` and
  `.new` names no longer share text. The existence loop has no cap: a UUID has 122 random bits, so a taken name is
  very unlikely and the loop almost always stops after its first draw.
- **Differs, second part:** C takes a `max` (the size of the caller's buffer) and `strnfmt` cuts the name to
  `max - 1` characters. Java has no `max` and returns the full-length name as a `String`.
- **Reach:** none yet; no caller in `src/main`. C's one caller, `savefile.c`, asks for two names back to back with the
  extensions `old` and `new`. The caller must pass a safe name, since `userName` is used as given.
- **Revisit:** if the savefile, its `.old` and its `.new` ever need to be found from one another by name. If a name ever
  has to fit a fixed length, add a `max` and cut as `strnfmt` does.
- **Accepted:** 2026-12-05. Marked in the `fileGetSavefile` Javadoc. Pinned by `FileHandlerSavefileNameTest`.

### `open` for read refuses a directory

- **Java:** `FileHandler.open` with `MODE_READ`, through `openInputStream`. **C:** `file_open` (`z-file.c`), which is
  `fopen(path, "rb")` for read.
- **Differs:** on Linux `fopen` of a directory succeeds, and only the first read fails, so `file_open` hands back a
  handle and `file_getl` then returns false at once. Java's `FileInputStream` refuses a directory at the open, so `open`
  returns false and no handle exists.
- **Reach:** only a data, prefs or config path that names a directory by mistake. C callers (`datafile.c`, `option.c`,
  `ui-prefs.c`, `savefile.c` and the rest) then see an empty file where Java callers see a missing one, and both take
  their "nothing to read" branch.
- **Revisit:** if a caller ever has to tell a directory from a missing file by whether the open succeeded.
- **Accepted:** 2026-10-16. Pinned by `openReadOnADirectoryFails` in `FileHandlerPathAndModeTest`, and marked in the
  `open` and `openInputStream` Javadoc.

### A handler opened for append is write-only

- **Java:** `FileHandler.open` with `MODE_APPEND`. **C:** `file_open` (`z-file.c`), which is `fopen(path, "a+")` for
  append.
- **Differs:** `"a+"` opens the file for reading as well as appending, so C could read from an append handle. Java opens
  the write side only; `readCharacter` returns -1, `getLine` and `read` return `null`, and `skipBytes` returns false.
- **Reach:** none. Every C caller that opens for append (`ui-prefs.c`, `borg/borg-log.c` and the pricing log in
  `obj-power.c`) only writes.
- **Revisit:** if a caller ever reads back from a handle it opened for append.
- **Accepted:** 2026-10-16. Pinned by `appendHandlerCannotRead` in `FileHandlerPathAndModeTest`, and marked in the
  `open` Javadoc.

### `read` returns `null` on a negative size

- **Java:** `FileHandler.read`, reached through `AngFile.read`. **C:** `file_read` (`z-file.c`), whose size is a
  `size_t`.
- **Differs:** a `size_t` cannot be negative, so C has no such call. A negative Java `size` returns `null`, the value
  that stands for C's -1, and reads nothing, so the position does not move. The caller cannot tell it from a handler
  with no read side, which also gives `null`.
- **Reach:** none. The C callers (`savefile.c`, `score.c`, `main-spoil.c`) pass `sizeof` values and block sizes.
- **Revisit:** if a size is ever computed in Java and could go below zero, in which case the caller should check it.
- **Accepted:** 2026-10-16 as a throw of `IllegalArgumentException`; changed on 2026-12-05 to a `null` return, when
  `read` was rewritten to return the bytes read before a failure (as C's `fread` count does). Pinned by
  `readOfANegativeSizeReturnsNull` in `FileHandlerPathAndModeTest`, and marked in the `read` Javadoc.

### `read` returns an empty array, not -1, when the read fails before any byte arrives

- **Java:** `FileHandler.read`, reached through `AngFile.read`. **C:** `file_read` (`z-file.c`), which is `fread` and
  then `if (read == 0 && ferror(f->fh)) return -1; else return read;`.
- **Differs:** when the stream fails after some bytes, both return the count read so far. When it fails before the
  first byte, C returns -1, and Java logs the `IOException` and returns an empty array, which is also what it returns
  at the end of the file. The caller cannot tell an I/O failure on the first byte from an empty remainder.
- **Reach:** a device or disk error on the first byte of a read, never an ordinary file. C callers (`savefile.c`,
  `score.c`, `main-spoil.c`) pass block sizes, and the error is only logged here either way.
- **Revisit:** if a caller ever has to tell a failed read from the end of the file. The route is to remember in the
  `catch` that the failure came first, and return `null` when no byte was read.
- **Accepted:** 2026-12-05. Pinned by `failureBeforeAnyByteReturnsAnEmptyArrayWhereCReturnsMinusOne` in
  `FileHandlerReadBytesTest`, and marked in the `read` Javadoc.

### `delete`, `fileMove` and `open` do not cut a path to 1023 bytes

- **Java:** `FileHandler.delete`, `FileHandler.fileMove` and `FileHandler.open`, which use the path the constructor
  stored. **C:** `file_delete`, `file_move` and `file_open` (`z-file.c`), which each pass the name through the static
  `path_parse`. `path_parse` is `my_strcpy(buf, file, max)` with no `#ifdef`, into a `char buf[1024]`.
- **Differs:** C keeps the first 1023 bytes of the name and works on that. A path of 1024 bytes or more therefore names
  a different file in C: a read open fails, a write open makes a file with the shortened name, and `remove` and `rename`
  act on the shortened name. Java uses the whole path. A path of 1023 bytes or fewer behaves the same. `file_exists`,
  `file_newer` and `file_get_savefile` do not call `path_parse` in C, so `fileExists()`, `fileNewer()` and
  `fileGetSavefile()` already match. C's `path_parse` does no `~` expansion (that is `path_process`, on the
  `path_build` side), so there is no operating-system difference here: the limit is the size of C's buffer, on every
  platform.
- **Reach:** none. Every path the game builds is a few directory names and a file name, far under 1024 bytes.
- **Revisit:** if a caller ever passes a path of 1024 bytes or more and needs the same file C would have found. The
  route is to cut the path to 1023 bytes where the handler stores it, and then `fileExists()` and `fileNewer()` would
  have to keep the full path.
- **Accepted:** 2026-12-05, at the `FileHandler.java` port pass. Pinned by `pathOver1023BytesIsUsedWholeUnlikeC` in
  `FileHandlerPathAndModeTest`, and marked in the `FileHandler` class Javadoc and the constructor Javadoc.

## AngFile

### `dirCreate` returns true for a fresh path given with a trailing slash

- **Java:** `AngFile.dirCreate`. **C:** `dir_create` (`z-file.c`).
- **Differs:** for a path that does not exist yet and ends in `/` (say `x/y/`), C's loop creates `x/y` at the trailing
  separator, and the final `mkdir("x/y/")` then fails with `EEXIST`, so C returns false although every directory now
  exists. Java returns true, because the directories were created. A path that already exists returns true in both
  (C's first line is `dir_exists`), and a fresh path with no trailing slash returns true in both.
- **Reach:** `create_needed_dirs` in `init.c` calls `dir_create` through `path_build(..., "")`, which hands back the
  base unchanged, so the result depends on whether the `ANGBAND_DIR_*` strings end in a separator (not checked). Where
  they do, a first run in C would stop with `Cannot create` even though the directory was made; Java carries on.
- **Revisit:** if a caller ever needs C's false, for example to detect a path it had to create.
- **Accepted:** 2026-10-16. Marked in the `dirCreate` Javadoc.

### `dirCreate` creates directories with the platform's default permissions, not `0755`

- **Java:** `AngFile.dirCreate`. **C:** `dir_create` (`z-file.c`), which calls `my_mkdir(path, 0755)` for every
  directory it makes.
- **Differs:** C asks for mode `0755`, which the process umask then trims. Java calls `Files.createDirectories` with no
  attributes, so on a POSIX system each directory gets `0777` minus the umask. The two agree under the common umask of
  `022` (both give `755`). Under `002` Java makes `775` (group-writable), and under `077` both end up no more open than
  `700`. Passing an explicit permission attribute would reproduce C, but it works only on POSIX file systems and throws
  on Windows, which would break the port's OS neutrality.
- **Reach:** only a game directory created on a POSIX system with a umask looser than `022`. It affects who else can
  write to the user, save, panic, scores and archive directories, not whether the game runs.
- **Revisit:** if the game is ever run as a shared or setuid install, where those directories must not be
  group-writable. The route is to apply the permissions only when the file system supports POSIX attributes.
- **Accepted:** 2026-10-16. Marked in the `dirCreate` Javadoc.

### `putFormattedLine` does not cut a line inside a multi-byte UTF-8 character

- **Java:** `AngFile.putFormattedLine`. **C:** `file_vputf` (`z-file.c`), which formats into a 1024-byte buffer.
- **Differs:** C keeps the first 1023 bytes of the formatted text whatever they are, so a multi-byte character that
  straddles the cut-off is written as stray leading bytes. Java encodes the text as UTF-8 first, then cuts at 1023 bytes,
  and if the first dropped byte is a continuation byte (`(b & 0xC0) == 0x80`) it steps the cut back to the lead byte so
  the whole character is dropped. The line can come back up to 3 bytes shorter than C's. A line of 1023 bytes or fewer
  is written whole, and a long line with no multi-byte character at the cut-off is cut at exactly 1023 bytes, as in C.
- **Reach:** only a formatted line over 1023 bytes whose cut-off falls inside a multi-byte character. Not checked
  against the `file_putf` callers.
- **Revisit:** if a caller ever needs the line cut at exactly 1023 bytes, as C does.
- **Accepted:** 2026-10-16. Marked in the `putFormattedLine` Javadoc. Same shape as the `FileHandler.getLine`
  deviation above.

### `putFormattedLine` reads Java format strings, not the game's own `strnfmt` syntax

- **Java:** `AngFile.putFormattedLine`. **C:** `file_putf` and `file_vputf` (`z-file.c`), which format with `vstrnfmt`
  (`z-form.c`), the game's own replacement for `vsnprintf`.
- **Differs:** the format string is read by `String.format`, not by `vstrnfmt`. The two syntaxes overlap for `%s`, `%d`,
  `%c` and `%%`, but `vstrnfmt` also accepts the `l` modifier (`%ld`, `%lu`, `%lx`, `%lX`, `%lo`), the `*` width taken
  from an argument (`%*s`, `%*c`), and the game's `%v` callback. `String.format` has none of these and throws
  `UnknownFormatConversionException` for `%ld` and `%lu`. `putFormattedLine` catches every exception and returns `false`,
  so a C-style format string writes nothing and gives the caller no reason. The Java side has its own forms the C one
  lacks (`%n$` argument indexes, `%b`, `%,d`), and `%n` means a line separator rather than "save the length".
- **Reach:** none yet; no Java code outside `AngFile` calls `putFormattedLine`. In the C source, `file_putf` call sites use
  `%lu`, `%ld`, `%08lx`, `%*s` or `%*c` (`borg/borg-log.c`, `obj-randart.c`, `ui-player.c`, `ui-prefs.c`,
  `wiz-spoil.c`, `wiz-stats.c`, `z-textblock.c`), so each such site needs its format string rewritten as it is ported.
- **Revisit:** if a port wants to keep C's format strings unchanged, route `putFormattedLine` through a port of
  `vstrnfmt` instead of `String.format`.
- **Accepted:** 2026-10-16. Marked in the `putFormattedLine` Javadoc, alongside the UTF-8 cut deviation above.

## Activation

### A block with a bad effect and a bad number reports the number first, not the fault nearest the top of the block

- **Java:** `ActivationAssembler.assemble` (`backend/parser/activation/`), which hands the `effect:`, `effect-yx:`,
  `dice:` and `expr:` directives to `Effect2Assembler.assemble` once the rest of the block is done. **C:**
  `parse_act_*` in `obj-init.c`, with `print_error` in `datafile.c`.
- **Differs:** C parses `activation.txt` one line at a time and quits on the first line that fails, so within a record
  the fault reported is the one nearest the top of the block. Java reads the name, `aim:`, `level:`, `power:`, `msg:`
  and `desc:` directives in the order they were written, so those agree with C, but the effect directives are
  assembled after all of them. A block with a bad `effect:` on line 2 and a bad `level:` on line 3 reports the
  `level:`; C reports the `effect:`. A bad `level:` on line 2 and a bad `effect:` on line 3 is reported as C reports
  it, the `level:`. Across records the two agree: the first bad record in the file stops the load.
- **Reach:** only a record with two or more faults, one of them in an effect directive. The load stops at the same
  record either way, and only the fault named in the message can differ. None on shipped data.
- **Revisit:** if a message from such a block is ever judged misleading, assemble each effect directive as it arrives.
- **Accepted:** 2026-10-22, when the order was `aim:`, `level:`, `power:`, then the effects. Reworded 2026-12-08: the
  parse record now carries every directive in file order and the assembler reads them in that order, so only the
  effects are out of line. Probed 2026-12-08 with the three blocks above.

### A fault is reported against the line the record starts on, not the line of the bad directive [<span style="color:#006400">**CLOSED**</span> 26-12-08]

- **Closed:** the difference is gone, so this is no longer a deviation. `ActivationParseRecord` now holds a `Directive`
  for each line of the block, and each carries the line it was written on (`ActivationsGrammar.g4` takes it from the
  directive's first token). `ActivationAssembler` and `Effect2Assembler` name that line, as C's `print_error` does.
  Probed 2026-12-08: a bad `level:` on line 3 is reported at line 3, a negative `power:` on line 2 at line 2, and an
  effect fault names the effect's own line. The text of a number fault still opens "Activation beginning at line",
  which is wording from `ParseUtils.parseIntString` and not a different line.
- **Originally accepted:** 2026-10-22, when the parse record kept one line per record, the line of its `name:`. Kept
  as a record of the change; delete it whenever you tidy this file.

### A leading `-` on `aim:` is read as a sign, not refused as C refuses it

- **Java:** `ActivationAssembler.parseAim` (`backend/parser/activation/`), through `ParseUtils.parseIntString`. **C:**
  `parse_act_aim` (`obj-init.c`), registered as `aim uint aim`, with the `PARSE_T_UINT` branch of `parser_parse()` in
  `parser.c`.
- **Differs:** C refuses any `uint` token whose first character is `-` (`*tok == '-'`) as `PARSE_ERROR_NOT_NUMBER`, even
  `-0`, so `aim:-1` stops the load. Java has no such test for `aim:` (`parsePower` has one, through
  `ParseUtils.minusFound`), and `parseIntString` reads the sign and then the digits: `aim:-1` loads as aim true and
  `aim:-0` loads as aim false. `aim:-` with no digit is a syntax error in the grammar, and `aim:-abc` is refused by
  `parseIntString` as an invalid aim value, so both still stop the load.
- **Reach:** hand-edited files only. No shipped record has a `-` on `aim:`, and a negative aim has no meaning.
- **Revisit:** if a modded file ever needs the load to stop on a negative `aim:`, add the same first-character test
  that `power:` has.
- **Accepted:** 2026-11-07. Decided to leave it. Reworded 2026-12-08 for the read through `parseIntString` (it was
  `ParseUtils.isTrue`); the four readings above were probed that day.

### An `aim:` outside the `int` range is clamped, where C wraps it and a multiple of 2^32 reads false

- **Java:** `ActivationAssembler.parseAim` (`backend/parser/activation/`), through `ParseUtils.parseIntString`. **C:**
  `parse_act_aim` (`obj-init.c`), registered as `aim uint aim`, with the `PARSE_T_UINT` branch of `parser_parse()` in
  `parser.c`.
- **Differs:** C reads the token with `strtoul`, which saturates at 64 bits, narrows it to the `int val` and tests
  `val ? true : false`, so only the low 32 bits count: `aim:4294967296` and `aim:8589934592` read as 0, so false, and
  `aim:2147483648` and `aim:0777777777777` read as non-zero, so true. Java clamps to `Integer.MAX_VALUE`, so every
  number past the `int` range is true. Only a multiple of 2^32 differs in outcome.
- **Reach:** hand-edited files only. No shipped record has an `aim:` other than 0 or 1.
- **Why:** this is the global clamp entry ("An integer too big for its C type is clamped, where C wraps it", above)
  applied to `aim:`, which that entry already names. It replaces the narrower refusal of 2026-10-27, when `aim:` was
  read through `ParseUtils.isTrue` and refused outside the `int` range; `parseAim` now reads it through
  `parseIntString` like `level:` and `power:`.
- **Revisit:** if a modded file ever needs a multiple of 2^32 to read false.
- **Accepted:** 2026-12-07. Pinned by `anAimOutsideTheIntRangeClampsToTrueHereWhereCWrapsAMultipleOfTwoToTheThirtyTwoToFalse`
  in `ActivationAssemblerTest`.

## Artifact

### A special artifact's kind takes the artifact's finished level, where C's is 0 [<span style="color:#006400">**CLOSED**</span> 26-10-23]

- **Closed:** the difference is gone, so this is no longer a deviation. `ArtifactGrammar.g4` now gives each
  `base-object:` line an `ArtifactBaseObjectParseRecord` holding the `level:` text in force at that line, and
  `ArtifactAssembler.assemble` gives a new special kind that level through `ObjectKind.setLevel`, as C's
  `write_dummy_object_record` copies `art->level` when `parse_artifact_base_object` runs. Shipped `artifact.txt` puts
  `level:` after `base-object:`, so all 14 special kinds are level 0 in both, the Phial's included. A file that puts
  `level:` first gives the kind that level, in both. The `ObjectKind(Artifact, String, ObjectBase)` constructor this entry
  named no longer exists.
- **Pinned by:** `ArtifactKindLevelOrderTest` (nine tests across the line orders, octal and negative levels, an
  ordinary kind and a second run) and the Phial assertion in `ArtifactReaderTest`.
- **Originally accepted:** 2026-10-22, when the parse record could not see line order. Kept as a record of the change;
  delete it whenever you tidy this file.

### A record with no `base-object:` line is refused, where C loads it as tval 0

- **Java:** `ArtifactAssembler.assemble`, which throws "has no assigned bases" when the record has no
  `base-object:` line. **C:** `parse_artifact_name` and `parse_artifact_base_object` (`obj-init.c`).
- **Differs:** C zero-fills the new artifact in `parse_artifact_name`, so `tval` and `sval` start at 0.
  `parse_artifact_base_object` is the only handler that sets them, and nothing at the end of a record checks that it
  ran, so an artifact with no `base-object:` line loads with tval 0. Java ends the load with a clear error instead.
- **Also read:** `lookup_kind` (`obj-util.c`) prints "No object: 0:0" and returns `NULL` when no kind has that tval and
  sval. What the later handlers (weight, cost, graphics, `act:`, `time:`) do with that `NULL` was not traced.
- **Reach:** none from shipped data. `artifact.txt` has 138 `name:` lines and 138 `base-object:` lines, so every
  record has one (checked 2026-11-05). A hand-edited or modded file only, and there the throw names the artifact.
- **Revisit:** if a modded `artifact.txt` is expected to omit `base-object:`. Loading it as tval 0 needs a null-safe
  path through the kind lookup, the special-kind test and the glyph handling that follow it in `assemble`.
- **Accepted:** 2026-11-06. Marked in the `assemble` Javadoc.
- **Pinned by:** `aRecordWithNoBaseObjectStopsTheLoadHereWhereCKeepsItWithTvalZero` in `ArtifactReaderTest`, which
  checks the "no assigned bases" message. The `name:X` assertion in
  `aFileOfNoRecordsLoadsNothingAndANameWithNoBaseObjectIsRefusedByTheAssembler` also throws here, but it is the grammar
  pin: it checks only that the exception is a `DataFileParseException` and not a syntax error.

### A numeric `base-object:` sval that names no kind would fail on a `NullPointerException`, but the grammar never passes one [<span style="color:#006400">**CLOSED**</span> 26-11-21]

- **Closed:** the difference is gone, so this is no longer a deviation. The grammar now passes a numeric sval, and
  `ArtifactAssembler.assemble` reads it as C's `lookup_sval` does: an sval that is a whole number below `INT_MAX` is the
  sval itself, and when no kind has it no kind is made, as C's `write_dummy_object_record` does not run. Anything else
  is a name, and a name that matches no kind gets a dummy kind (`-1`, `2147483647`, `12abc` and `0x10` each make one).
  `ObjectRegistry.lookupObjectKind(TValue, String)` applies the same test, so the kind made is the kind found afterwards.
  The `NullPointerException` cannot happen: a null kind is now either skipped or refused by name, see "A numeric
  `base-object:` sval that names no kind refuses a `weight:`, `cost:` or `graphics:` line" below.
- **Pinned by:** `ArtifactNumericSvalTest` (twelve tests across the numbers C reads as svals, the ones it reads as names,
  the dummy kind's directives, both tvals and a second parse) and `aNumericTvalOrSvalInBaseObjectLoadsAsInC` in
  `ArtifactReaderTest`.
- **Originally accepted:** 2026-11-07, when the lexer refused a number between the colons. Kept as a record of the change;
  delete it whenever you tidy this file.

### A numeric `base-object:` sval that names no kind refuses a `weight:`, `cost:` or `graphics:` line, where C crashes

- **Java:** `ArtifactAssembler.assemble` (the weight, cost, activation, time and glyph blocks after the base-object
  loop). **C:** `parse_artifact_weight`, `parse_artifact_cost`, `parse_artifact_graphics`, `parse_artifact_act` and
  `parse_artifact_time` (`obj-init.c`), and `lookup_kind` (`obj-util.c`).
- **Differs:** for `base-object:light:99`, `lookup_sval` returns 99 without needing a kind, so C stores `a->sval = 99`
  and makes no dummy kind. `lookup_kind` then finds nothing, prints "No object" and returns `NULL`.
  `parse_artifact_weight`, `parse_artifact_cost` and `parse_artifact_graphics` `assert(k)` and stop.
  `parse_artifact_act` and `parse_artifact_time` read `k->kidx` only when the tval is a light, because the `&&` ahead of
  it stops for any other tval, so on a light they read through the null pointer and on any other tval the record loads.
  Java throws a `DataFileParseException` that names the directive and its value for exactly the cases where C crashes,
  and only when the record has that line.
- **Agrees:** a bare numeric sval loads in both, with no kind made. `act:` or `time:` on a tval that is not a light loads
  in both. A numeric sval that names a kind, or a name that gets a dummy kind, takes all five directives in both.
- **Why:** this is the standing rule for every place C crashes (see "Where C crashes, Java throws" below).
- **Reach:** none from shipped data, which loads in C. `artifact.txt` has one numeric `base-object:` line,
  `#base-object:amulet:55`, and it is commented out (checked 2026-11-07). A hand-edited file only.
- **Revisit:** never expected. C cannot load such a file either.
- **Pinned by:** `aWeightCostOrGraphicsLineOnANumericSvalWithNoKindIsRefusedHereWhereCCrashes` and
  `anActOrTimeLineOnALightWithANumericSvalAndNoKindIsRefusedHereWhereCCrashes` in `ArtifactNumericSvalTest`, with
  `anActOrTimeLineOnANonLightWithANumericSvalAndNoKindLoadsAsInC` for the agreeing case.
- **Accepted:** 2026-11-21, found while closing Stage 7h for `base-object:`.

### A record with two `base-object:` lines sends every later kind write to the last kind, where C sends each to the kind current at its line

- **Java:** `ArtifactAssembler.assemble`: the loop over the record's `base-object:` lines, and the weight, cost,
  activation, time and glyph blocks after it. **C:** `parse_artifact_base_object`, `write_dummy_object_record`,
  `parse_artifact_weight`, `parse_artifact_cost`, `parse_artifact_graphics`, `parse_artifact_act` and
  `parse_artifact_time` (`obj-init.c`).
- **Differs:** in C each `base-object:` line sets `a->tval` and `a->sval`, and finds or makes a kind, and each later
  `weight:`, `cost:`, `graphics:`, `act:` or `time:` line calls `lookup_kind(a->tval, a->sval)` as it is read, so it
  writes to the kind of the last `base-object:` line before it. `ArtifactParseRecord` keeps one text field per
  directive, so line order is gone by the time `assemble` runs, and Java makes or finds a kind for every
  `base-object:` line but sends every kind write to the last one.
  - `base-object:light:A`, `weight:77`, `base-object:light:B`    C gives kind A the weight 77, Java gives kind B
  - The artifact's own tval and sval are the last line's in both, so they agree.
- **Also differs, by reading:** C asserts on a missing kind at the line that needs one. A `weight:` between
  `base-object:light:99` (a numeric sval that names no kind) and a later `base-object:light:Phial` stops C, and loads
  here, because only the last kind is looked at. Not run.
- **Why:** it follows from the one-text-field-per-directive record. It goes when the grammar keeps one `Directive` per
  line and the assembler walks them in file order, which is parked in `docs/Parked.md` ("A directive-style
  `ArtifactGrammar.g4` and `ArtifactAssembler`").
- **Reach:** none from shipped data. `artifact.txt` has 138 `name:` lines and 138 `base-object:` lines, and no record
  has other than one (checked 2026-12-13). A hand-edited or modded file only.
- **Revisit:** with the directive-per-line change. It also closes the line-order difference in which bad field is named.
- **Accepted:** 2026-12-13. Marked in the `assemble` Javadoc.
- **Pinned by:** `aWeightBetweenTwoBaseObjectLinesGoesToTheLastKindHereWhereCSendsItToTheFirst` in
  `ArtifactReaderTest`. The which-field-is-named difference is pinned by
  `aBadCostAfterABadFlagsLineNamesTheCostHereWhereCNamesTheFlags`.

### A second parse finds the dummy kind that `-1` or `12abc` made, where C makes another each time

- **Java:** `ObjectRegistry.lookupObjectKind(TValue, String)`, called by `ArtifactAssembler.assemble` for each
  `base-object:` line. **C:** `lookup_sval` (`obj-util.c`) and `write_dummy_object_record` (`obj-init.c`).
- **Differs:** for an sval that `strtoul` reads digits from but that is not a whole number below `INT_MAX` (`-1`,
  `2147483647`, `12abc`, `0x10`), `lookup_sval` answers -1 at once and never tries the kind names. So
  `parse_artifact_base_object` calls `write_dummy_object_record`, which adds a new dummy kind every time the line is
  parsed, and birth parses `artifact.txt` a second time to restore the standard artifacts (the second parse
  `aSecondParseKeepsTheSpecialLightsActivationAndTimeOnTheKindAsInC` in `ArtifactReaderTest` models), so each such
  line adds one more kind per new character. Java matches the text against the kind names, finds the dummy the first
  parse made, and adds none.
- **Agrees:** a name that starts with a letter, such as `Phial`, is matched by name in C too, so the second parse finds
  the dummy and makes none. A number below `INT_MAX` makes no kind in either, on every parse.
- **Why:** copying it would mean two changes, a lookup that skips the names for such text and an `Artifact` that keeps
  the dummy's allocated sval as C's `art->sval` does, to reproduce a kind that is made again and never used again.
  Java's one kind is the better behaviour.
- **Reach:** none from shipped data, whose `base-object:` svals are all names that start with a letter (`Phial`,
  `Star`, `Arkenstone` and the others) or kinds that exist. A hand-edited file only.
- **Revisit:** if `Artifact` is changed to hold the sval number C holds, or if `makeFakeArtifact` and the birth
  re-parse are ported and a test shows the kind count depending on it.
- **Pinned by:** `aSecondParseOfADigitLedNonNumberFindsItsDummyKindHereWhereCMakesAnother` in
  `ArtifactNumericSvalTest`, with `aSecondParseOfANameFindsItsDummyKindAsInC` for the agreeing case.
- **Accepted:** 2026-11-21, raised while checking whether Java ever uses the dummy kind it makes.

## Brand

### A blank after a `resist-flag:` or `vuln-flag:` name is dropped, where C keeps it and refuses the line

- **Java:** `BrandLexer.g4`, where `FLAG` leaves `FLAG_MODE` after one flag name and the default-mode `EOL` rule from
  `CommentsAndEol.g4` skips the blanks before the line end. **C:** `parse_brand_resist_flag` and
  `parse_brand_vuln_flag` (`obj-init.c`), through `parser_parse` (`parser.c`) and `lookup_flag` (`datafile.c`).
- **Differs:** C reads the flag as a `sym`, which `parser_parse` splits on `:` only, so a trailing blank stays in the
  name, and `file_getl` (`z-file.c`) has already turned a tab into spaces. `lookup_flag` compares the whole name with
  `streq`, finds no match, and the handler returns `PARSE_ERROR_INVALID_FLAG`, which ends the load. Java drops the
  blank, so the flag resolves and the record loads.
  - `resist-flag:IM_FIRE ` (trailing space)    C refuses, Java accepts
  - `vuln-flag:HURT_FIRE` then a tab    C refuses, Java accepts
- **Why:** the Stage 6 decision of 2026-11-09, item 6 ("Trailing blanks are invisible") in
  `docs/Old Docs/Issue_Approach_Order.md`: a trailing blank is invisible wherever a flag, symbol or number ends a line.
  Free text keeps its trailing blank, as in C.
- **Reach:** none from shipped data. `brand.txt` has no line ending in a blank or a tab (checked 2026-12-11).
- **Revisit:** if C's refusal is wanted. `FLAG_MODE` in `BrandLexer.g4` would then have to keep a trailing blank in the
  token so that `BrandAssembler` meets it and refuses the name.
- **Accepted:** 2026-11-09, recorded here 2026-12-11, when the open entry in `docs/grammar_issues.md` was closed. Not
  yet listed among the differences from C in the `BrandReader` class Javadoc.
- **Pinned by:** `aBlankOrTabAfterABrandFlagIsInvisibleHereWhereCKeepsItInTheName` in `BrandReaderTest`, which tries a
  space, a tab and a mixed run after both flags. The second pin, `spaceAfterAFlagIsIgnoredHereWhereCLooksUpTheTextWithTheSpace`,
  was removed on 2026-12-11.

## Chest trap

### `chest_trap.txt` must match `ChestTrapCode` record for record, with levels that never descend

- **Java:** `ChestTrapAssembler.assemble`. **C:** the `parse_chest_trap_*` handlers in `obj-chest.c`.
- **Differs:** C stores the `code:` string and never reads it again, gives each trap its pval bit from its position in
  the file (the doubling in `parse_chest_trap_name`), and checks neither order, count nor level, so it loads any
  number of traps in any order. Java takes the pval bit from `ChestTrapCode.ordinal()`, so it ends the load on a record
  with no `code:` line, a code that is not a `ChestTrapCode` constant, a code out of declaration order, more or fewer records than there are
  constants, or a level lower than the record before it (equal levels pass, and the first record's level is checked
  against 0, so a negative one is refused).
- **Why:** the rules at the top of `chest_trap.txt` (the first entry is the no-trap, levels ascend, at most 14 traps)
  are ones C relies on without checking: `pick_one_chest_trap` always skips the first record, picks by position among
  the traps it counted by level, so a descending level lets a too-deep trap be picked, and a 15th trap's bit is the
  sign bit of the `int16_t` pval.
- **Reach:** none from shipped data, whose seven records are in `ChestTrapCode` order with levels 1, 1, 2, 3, 15, 19,
  25. A modded file that adds, removes or reorders a trap is refused whole, so a new trap needs a new `ChestTrapCode`
  constant and a rebuild.
- **Revisit:** if chest traps are to be moddable from data alone. Then `ChestTrap` stores its pval from its position,
  as C's struct does, and `code` becomes a label.
- **Accepted:** 2026-10-23, during the `ChestTrapAssembler` port pass. All in `ChestTrapAssemblerTest`
  (`backend/parser/`), listed 2026-12-15, one pin per rule: a code that is not a constant is pinned by
  `anUnknownCodeEndsTheLoadWhereCStoresItAsAString`, an empty code by `anEmptyCodeEndsTheLoadAsItMatchesNoPosition`,
  a code out of order by `aCodeOutOfDeclarationOrderEndsTheLoad`, a first record that is not `NO_TRAP` by
  `aFirstRecordThatIsNotNoTrapEndsTheLoad`, more records than constants by `moreRecordsThanThereAreCodesEndsTheLoad`,
  fewer by `aValidPrefixOfTheFileEndsTheLoadAsIncomplete` and `anEmptyRecordListEndsTheLoadWhereCLoadsNoTraps`, a
  descending level by `aDescendingLevelEndsTheLoadWhereCLoadsIt`, and a negative first level by
  `aFirstLevelOfZeroPassesButANegativeOneEndsTheLoad`.

### A chest trap effect takes `effect-yx:`, where C has no such directive for chest traps

- **Java:** `ChestTrapGrammar.g4`, through the shared `effectBlock` rule in `imports/EffectBlock.g4` and the record's
  own `effectYX` alternative. **C:** `init_parse_chest_trap` in `obj-chest.c`.
- **Differs:** C registers `effect`, `dice` and `expr` for a chest trap's effects, but not `effect-yx`, so an
  `effect-yx:` line is `PARSE_ERROR_UNDEFINED_DIRECTIVE` and the load stops. Java loads it and sets the last effect's
  y and x.
- **Why:** an effect can have a radius with a y/x centre, and the effect block is shared by every grammar that loads
  effects. Removing `effect-yx:` for this one grammar is not worth the cost.
- **Reach:** none from shipped data, since `chest_trap.txt` has no `effect-yx:` line. Pinned by
  `ChestTrapReaderTest.anEffectYxLineLoadsHereWhereCRefusesIt`.
- **Revisit:** if the effect block is ever split per grammar.
- **Accepted:** 2026-12-11, during the `ChestTrapReader` onceover.

### A `dice:` or `expr:` line before the file's first `name:` is refused, where C crashes

- **Java:** `ChestTrapGrammar.g4` (the `chestTrap` rule starts with `name`) and `ChestTrapReader`, which throw a
  `ParseCancellationException` for a syntax error. **C:** `parse_chest_trap_dice` and `parse_chest_trap_expr`
  (`obj-chest.c`).
- **Differs:** `init_parse_chest_trap` starts with `parser_setpriv(p, NULL)`, and only `parse_chest_trap_name` replaces
  it with a new trap. These two handlers read `t->effect` from `parser_priv(p)` and only then test `if (!t)`, so a
  `dice:` or `expr:` line ahead of the first `name:` reads through a null pointer: undefined behaviour, in practice a
  crash. Java ends the load; the error log names the offending line.
- **Agrees:** the other seven directives (`code:`, `level:`, `effect:`, `destroy:`, `magic:`, `msg:`, `msg-death:`)
  test `t` first and answer `PARSE_ERROR_MISSING_RECORD_HEADER`, and Java refuses them too. Comments and blank lines
  ahead of the first `name:` load in both. A `dice:` or `expr:` after a `name:` but with no effect block (or, for
  `expr:`, no dice) to bind to is ignored in both.
- **Why:** this is the standing rule for every place C crashes (see "Where C crashes, Java throws" below).
- **Reach:** none from shipped data. `chest_trap.txt` opens with `name:locked`. A hand-edited file only.
- **Revisit:** never expected. C cannot load such a file either.
- **Pinned by:** `aDiceOrExprBeforeTheFirstNameIsRefusedHereWhereCCrashes` in `ChestTrapReaderTest`.
- **Accepted:** 2026-12-15, during the `ChestTrapParseRecord` port check. Also listed in `docs/C_Crashes_Java_Throws.md`.

## Class spell

### A negative level, mana, fail or exp on a `spell:` line is refused, where C stores it

- **Java:** `ClassSpellAssembler.assemble`, which calls `ParseUtils.minusFound` on each of the four figures and throws a
  `DataFileParseException` naming the line and file. **C:** `parse_class_spell` in `init.c`, which registers
  `spell sym name int level int mana int fail int exp` and reads each figure with `strtol` in base 0 through
  `parser_getint`.
- **Differs:** C has no sign check on an `int` field, so `spell:Magic Missile:-1:1:22:4` loads with a level of -1, and
  `-0` loads as 0. Java refuses any leading `-` on all four, `-0` included. For a negative level C goes on without
  complaint: every level test in `player-calcs.c` and `player-spell.c` compares it with the player's level, so the
  spell can be studied and remembered from level 1 and is browsable; `calc_spells` skips a spell of level 0 when it
  counts the spells left to learn but counts a negative one; `spell_chance` takes `3 * (player->lev - spell->slevel)`
  off the failure rate, so a level 1 caster gets 18 points off a level -5 spell; and the first successful cast calls
  `player_exp_gain` with `sexp * slevel`, which is negative, so it costs experience down to the floor of 0 that
  `adjust_level` in `player.c` applies, where a normal spell gives some. The uses of a negative mana, fail or exp were
  not traced.
- **Why:** a negative figure is a typo or a bad mod, not something the game means, and a load failure naming the line
  is kinder than a spell that quietly costs experience.
- **Reach:** none from shipped data. No `spell:` line in `class.txt` has a negative figure. A hand-edited or modded file
  only.
- **Revisit:** if modded class files ever need a negative figure, drop the four `minusFound` guards in `assemble`.
- **Pinned by:** `negativeLevel`, `negativeMana`, `negativeFail` and `negativeExp` in `ClassSpellAssemblerTest`, one per
  figure.
- **Accepted:** 2026-10-28, during the `ClassSpellAssembler` port pass. Recorded in the class Javadoc.

### The four figures of a `spell:` line are checked level, fail, mana, exp, where C reads level, mana, fail, exp

- **Java:** `ClassSpellAssembler.assemble`. **C:** `parse_class_spell` in `init.c`.
- **Differs:** C reads the figures in the order level, mana, fail, exp. Java checks level, fail, mana, exp, which is the
  order of the `MagicSpell` constructor's arguments. A line with two bad figures can therefore name a different one.
  `spell:Magic Missile:1:-1:-1:4` is reported against fail in Java, where C reads mana first. Both versions end the
  load, and the grammar hands the figures over already separated, so nothing else depends on the order.
- **Reach:** none from shipped data. Only a line with two or more bad figures shows it.
- **Revisit:** if the order of the messages ever matters, put the mana block before the fail block in `assemble`.
- **Pinned by:** `failIsCheckedBeforeMana` in `ClassSpellAssemblerTest`.
- **Accepted:** 2026-10-28, during the `ClassSpellAssembler` port pass. Recorded in the class Javadoc.

## Curse

### A `conflict:` name that matches no curse ends the load, where C loads it and never matches it

- **Java:** `CurseAssembler.assemble` (the second pass). **C:** `parse_curse_conflict` (`obj-init.c`) and
  `curses_conflict` (`obj-curse.c`).
- **Differs:** C appends each `conflict:` name to the curse's `conflict` string as `|name|` and never checks it at load.
  `curses_conflict` later looks for `|name|` in that string with `strstr`, so an unknown name loads cleanly and simply
  never matches. Java links each name to a `Curse` instance after every curse is built, and ends the load with a
  `DataFileParseException` naming the curse and the unknown name when none matches.
- **Why:** the port stores conflicts as resolved `Curse` references rather than a name string, so an unknown name has
  nothing to resolve to, and a typo in a modded file is caught at load instead of silently disabling the conflict.
- **Reach:** none from shipped data. The four `conflict:` lines in `curse.txt` name `anti-teleportation`,
  `teleportation`, `chilled to the bone` and `burning up`, and all four are curses in the file.
- **Revisit:** if curses are to load modded files that name curses from elsewhere, or if conflicts go back to being
  matched by name.
- **Pinned by:** `aConflictNameNoCurseHasEndsTheLoadHereWhereCNeverChecksIt` in `CurseReaderTest`. `CurseAssemblerTest`
  has a second pin, `unknownConflictNameStopsHereWhereCNeverChecksIt`, left for the `CurseAssembler` pass.
- **Accepted:** 2026-10-23, during the `CurseAssembler` port pass. Marked in the `CurseAssembler` and `CurseReader`
  class Javadoc.

### A `conflict:` name is one whole name, and the last curse of a repeated name is the one linked, where C splits at `|` and conflicts with every curse of that name

- **Java:** `CurseAssembler.assemble` (the second pass) and the `conflict` rule of `CurseGrammar.g4`. **C:**
  `parse_curse_conflict` (`obj-init.c`) and `curses_conflict` (`obj-curse.c`).
- **Differs:** C does not split the text of a `conflict:` line. It appends `|` + text + `|` to one string, and
  `curses_conflict` asks `strstr` whether `|othername|` is in it, once per curse. Two inputs follow from that and load
  in C:
  - `conflict:teleportation|anti-teleportation`: C stores `|teleportation|anti-teleportation|` and conflicts with both
    curses. Java reads one name, `teleportation|anti-teleportation`, finds no curse of that name and ends the load.
  - two curses both named `dup`, and a third with `conflict:dup`: C conflicts with both. Java links one `Curse` per
    name, the first in the reversed list, which is the last of the two in the file.
- **Why:** `curse.txt` documents `conflict:` as one curse name per line (`# conflict: curse_name`), and says to use
  several `conflict:` lines for several curses. A `|` inside a name is a typo, and a repeated curse name is not a case
  the file allows for; ending the load on the first is stricter than C and catches the typo.
- **Reach:** none from shipped data. All four `conflict:` lines in `curse.txt` hold one name, and no two curses share a
  name.
- **Revisit:** if conflicts go back to being matched by name, or if a repeated curse name is ever to be refused at
  load.
- **Pinned by:** `aPipeInAConflictNameEndsTheLoadHereWhereCSplitsIt` and
  `aRepeatedCurseNameLinksOnlyTheLastInTheFileHereWhereCLinksBoth` in `CurseAssemblerTest`.
- **Accepted:** 2026-12-15, during the `CurseAssembler` port pass. Marked in the `CurseAssembler` class Javadoc.

### An empty `values:` bracket, such as `STR[]`, is a lexer error, where C reads it as 0

- **Java:** the `VALUE_INT` rule in `CurseLexer.g4`, which wants at least one digit between `[` and `]`. **C:**
  `find_value_arg` (`datafile.c`), called by `grab_index_and_int` for `parse_curse_values` (`obj-init.c`).
- **Differs:** C calls `strtol` in base 10 and only tests that the character it stopped on is `]`. With no digits
  `strtol` stops at once on the `]`, so `STR[]` is `STR` with 0. Java has no token for an empty bracket, so the file
  loads as nothing.
- **Why:** an empty bracket is a typing slip in a hand-edited file, and reading it as 0 would hide a value the author
  forgot to write.
- **Reach:** none from shipped data. Every `values:` entry in `curse.txt` has a number.
- **Revisit:** if a modded file is ever expected to leave a value out. Then `VALUE_INT` becomes optional and the
  assembler reads an absent value as 0.
- **Pinned by:** `anEmptyValueBracketIsAHardErrorHereWhereCReadsZero` in `CurseReaderTest`.
- **Accepted:** 2026-11-12, raised while checking the `UINT`/`INTEGER` rules of `CurseLexer.g4`.

### A blank between `[` and the number in a `values:` entry is a lexer error, where C skips it

- **Java:** the `VALUE_INT` rule in `CurseLexer.g4`, which has no rule for a leading blank. **C:** `find_value_arg`
  (`datafile.c`), which calls `strtol`, and `strtol` skips leading white space.
- **Differs:** `STR[ 5]` is `STR` with 5 in C. In Java the blank has no rule and the file loads as nothing. This is the
  "A blank between a directive's colon and its number" entry under "Numbers in every data file", seen from the
  bracket instead of the colon.
- **Why:** the same reason as that entry: a typing slip in a hand-edited file, not something the shipped file writes.
- **Reach:** none from shipped data. No `values:` entry in `curse.txt` has a blank after `[`.
- **Revisit:** with the general leading-blank entry. If a numeric rule is ever given a leading-blank allowance, add
  this one with it.
- **Pinned by:** `aBlankBeforeAValueIsAHardErrorHereWhereCSkipsIt` in `CurseReaderTest`.
- **Accepted:** 2026-11-12, raised while checking the `UINT`/`INTEGER` rules of `CurseLexer.g4`.

### Text after the closing `]` of a `values:` entry is a lexer error, where C ignores it

- **Java:** the `R_BRACKET` and `SWITCH_VALUE` rules in `CurseLexer.g4`, which expect a `|` or the end of the line
  after `]`. **C:** `find_value_arg` (`datafile.c`) and `grab_index_and_int`.
- **Differs:** C reads the number up to the first `]`, cuts the name at the `[`, and never looks past the `]`. So
  `STR[5]x` and `STR[5]]` are `STR` with 5. In Java the extra text has no rule and the file loads as nothing. A second
  `values:` entry after a `|` is a separate case and loads in both.
- **Why:** text after a `]` is a typing slip in a hand-edited file, and a lexer that swallowed it would hide a
  mistyped `|` between two entries.
- **Reach:** none from shipped data. Every `values:` entry in `curse.txt` ends in `]` or is followed by a `|`.
- **Revisit:** if a modded file is ever expected to carry stray text after a bracket.
- **Pinned by:** `textAfterTheClosingBracketIsAHardErrorHereWhereCIgnoresIt` in `CurseReaderTest`.
- **Accepted:** 2026-11-12, raised while checking the `UINT`/`INTEGER` rules of `CurseLexer.g4`.

### A `values:` number at or beyond the `int` range is clamped or kept, where C refuses it

- **Java:** `CurseAssembler.assemble` (the `values` loop), reading the text through `ParseUtils.parseIntString`.
  **C:** `find_value_arg` (`datafile.c`).
- **Differs:** C refuses a value with `lv <= INT_MIN` or `lv >= INT_MAX`, so the load stops on `STR[2147483648]`,
  `STR[2147483647]` and `STR[-2147483648]`. Java clamps `2147483648` to 2147483647 and keeps `-2147483648`, and loads
  both. This is a narrow case of the general rule that numbers outside the `int` range are handled by
  `parseIntString` and not by C's wrapping.
- **Why:** no modifier or resistance level comes near these values, and shipped data cannot reach them.
- **Reach:** none from shipped data. The largest magnitude in `curse.txt` is 10.
- **Revisit:** if a range check is ever added to `parseIntString`. Then these two pins flip.
- **Pinned by:** `aValueOutsideTheIntRangeIsClampedHereWhereCRefusesIt` in `CurseReaderTest`.
- **Accepted:** 2026-11-12, raised while checking the `UINT`/`INTEGER` rules of `CurseLexer.g4`.

## Effect block

### Text that is not a dice string, on a `dice:` line before the first `effect:`, ends the load, where C drops it unread

- **Java:** `DICE_STRING_MODE` in `imports/EffectBlockLexer.g4` (its dice shapes come from `imports/DiceStrings.g4`).
  **C:** `parse_trap_dice` (`init.c`), `parse_mon_spell_dice` (`mon-init.c`) and `parse_curse_dice` (`obj-init.c`).
- **Differs:** each C parser returns `PARSE_ERROR_NONE` before it reads the string when the record has no effect yet
  ("assume that this is human and not parser error"), so `dice:garbage` ahead of the first `effect:` is ignored. After
  the first effect `dice_parse_string` fails and the load stops with `PARSE_ERROR_INVALID_DICE`. The Java lexer refuses
  any `dice:` text that is not a valid dice string (`token recognition error`) in every position, before a parser rule
  can decide to drop the line, so the early case stops the load too. After the first effect Java and C agree.
- **Why:** the fix is to let the lexer take any text on a `dice:` line and check the string in a parser action, and
  only when an effect exists. That reaches every importer of the shared block, moves the validation `DiceStrings.g4`
  does in the grammar into code, and changes the error message and its position. It costs more than the case is worth.
- **Reach:** none from shipped data. It takes a mistyped dice string placed before any `effect:` in a hand-edited file.
  A valid dice string in that place is dropped and loads, as in C.
- **Revisit:** if the lexer is ever changed to take any text on a `dice:` line. Then the pin below goes red, which is
  the prompt to take this entry out.
- **Pinned by:** `aDiceLineOfGarbageBeforeAnyEffectIsAHardErrorHereWhereCIgnoresIt` in `TrapReaderTest`, with the
  control `aValidDiceLineBeforeAnyEffectIsDroppedAsInC`.
- **Accepted:** 2026-11-11, Stage 6 item 2.vi of `Old Docs/Issue_Approach_Order.md`.

### A sub-type written as a number on an effect line is refused, where C stores the number

- **Java:** two paths. `Effect2Assembler.getWrapper` and its per-kind helpers (`buildProjection`, `buildTimedEffect`,
  `buildNourish`, `buildMonTimedEffect`, `buildPlayerShape`, `buildSummon`, `buildStat`, `buildEnchant`,
  `buildEarthquake` and `buildGlyphType`), which `ActivationAssembler` calls for `activation.txt`, fed by the
  `SUBTYPE` token of `ActivationsLexer.g4`. And `EffectAssembler.getWrapperSubType`, which the other effect-reading
  assemblers still use, fed by the `SUBTYPE` token of `imports/EffectBlockLexer.g4` and the `EFFECT_XTRA_SUBTYPE`
  token of `TrapLexer.g4`. The player-timed grammar reads its effect sub-type as `DELIM_BETWEEN_COLONS`.
  **C:** `effect_subtype` (`effects.c`), called from `grab_effect_data` (`init.c`).
- **Differs:** `effect_subtype` reads the second token with `strtol` before it tries any name, and a number that fits
  an `int` (and is not `INT_MIN` or `INT_MAX`) is stored as the effect's sub-type unchanged. `grab_effect_data` then
  refuses a negative result, so in C every number from 0 up loads and a negative one does not. The number means
  whatever the effect's kind makes of it: the index of a projection, timed effect, summon or shape; a nourish mode
  (0 to 3, `INC_BY` first); a stat (0 to 4, `STR` first); a glyph (0 `GLYPH_NONE`, 1 `WARDING`, 2 `DECOY`, from `trap.h`); or, for enchant, bits
  (`0x01` to-hit, `0x02` to-damage, `0x04` armour, so `5` is to-hit and armour together, and `0` and `8` load and
  enchant nothing). A number past the end of a kind's list loads too, and nothing can use it. Java differs by path.
  - Activation path. `SUBTYPE` in `ActivationsLexer.g4` takes any text up to a colon, so a number reaches the
    assembler. The nourish, stat, glyph and enchant kinds read it as C does, and the rest look the text up as a name
    and find nothing:
    - `effect:NOURISH:1`, `effect:GAIN_STAT:1`, `effect:GLYPH:1`, `effect:GLYPH:2` and `effect:ENCHANT:5`    C accepts,
      Java accepts, same result (`DEC_BY`, `INT`, warding, the decoy, to-hit and armour)
    - `effect:GLYPH:0`    C accepts, Java accepts, `GLYPH_NONE` in both
    - `effect:ENCHANT:8`    C accepts, Java accepts, nothing enchanted in both
    - `effect:BOLT:5`, `effect:CURE:5`, `effect:MON_TIMED_INC:5` and `effect:EARTHQUAKE:5`    C accepts, Java refuses
    - `effect:NOURISH:4`, `effect:GAIN_STAT:5`, `effect:GAIN_STAT:6` and `effect:GLYPH:3`    C accepts, Java refuses
      (past the end)
    - `effect:BOLT:-1`    C refuses, Java refuses
    - `effect:SUMMON:0`, `effect:SUMMON:1`, `effect:SHAPECHANGE:0` and `effect:SHAPECHANGE:1`    C accepts, Java refuses.
      The two kinds look the text up as a name in their registry, so a number finds nothing. Run on 2026-12-09 with
      `summon.txt` and `shape.txt` loaded: each throws a `DataFileParseException`, while `effect:SUMMON:KIN` and
      `effect:SHAPECHANGE:fox` load.
  - Old path. The lexer tokens hold no digits (`SUBTYPE` takes letters, `_` and `-`; `EFFECT_XTRA_SUBTYPE` takes
    capitals and `_`), and the player-timed lexer sends an all-digit field to its integer token, which its parser
    refuses, so each of these lines stops the load at the parser, whatever the kind. Run on 2026-12-09 for the
    player-timed grammar: `on-end-effect:TIMED_INC_NO_RES:5` in a copy of `player_timed.txt` throws a
    `ParseCancellationException` from the parser, where the same file with `SLOW` gets past the parser. The
    `EffectBlockLexer` and trap paths are read from the lexer rules, not run.
- **Left in place:** the `onlyDigits` branches of the helpers above, and of `EffectAssembler.getWrapperSubType`'s
  helpers on the old path. Through `activation.txt` they can be reached (the 2026-11-25 text of this entry said none
  could, which was true of the lexers then). They read a number as C's index into the kind's list, and refuse an index
  past the end where C stores any `int`. The enchant branch reads the number as bits, as C's handler does: the bottom
  three bits give to-hit, to-damage and armour, so `0`, `8` and `16` give an empty set.
- **Why:** no shipped file writes a sub-type as a number, and every sub-type has a name. The kinds that look a name up
  in a Java enum or a registry have no index to read a number as, and accepting a number there means settling what one
  past the end of a list should do.
- **Reach:** none from shipped data. A search of `lib/gamedata` on 2026-12-09, for an `effect:`, `effect-xtra:`,
  `on-begin-effect:` or `on-end-effect:` line whose second field starts with a digit or a sign, found none (the
  2026-11-25 search of the first three found none either). Hand-edited and modded files only.
- **Revisit:** if a modded file is ever expected to write a sub-type as a number. Then the named kinds change and the
  lexers for the old path widen, and the pins below go red, which is the prompt to take this entry out.
- **Pinned by:** for the activation path, `aNumericSubTypeOnANamedKindOrPastTheEndIsRefusedHereWhereCStoresIt` in
  `ActivationReaderTest` (the refusals), with `aGlyphIndexPastTheEndIsRefusedWithADataFileError` in the same file for
  `GLYPH:3` and above, and `aNumericSubTypeIsReadAsCsIndexForNourishStatAndEnchant` and
  `aGlyphIndexIsCsIndexNotTheJavaEnumsIndex` for the reads that agree with C, and
  `aNumericSubTypeOnASummonOrShapeIsRefusedHereWhereCStoresIt` for the summon and shape refusals. The player-timed
  parser's refusal is pinned by `aNumericEffectSubTypeStopsTheParserHereWhereCStoresIt` in `PlayerTimedReaderTest`. For the old path, `numericSubTypeIsRefusedFromADataFile` in
  `EffectAssemblerSubTypeTest`; the enchant branch's C behaviour, which that pin does not reach, is covered by
  `enchantDigitsAreBitFlagsAsInC` in the same file.
- **Accepted:** 2026-10-25, "for the time being". Written up here 2026-11-25. Expanded 2026-12-09, from the
  `/onceover Effect2Assembler.java` report, to cover the activation path, where the digits now reach the assembler.

### An expression name on an effect line is one letter, where C takes any name that the dice string binds

- **Java:** `EffectAssembler.assembleOne`, which refuses an `expr:` name that is not exactly one character. **C:**
  `parse_curse_expr` and its siblings (`obj-init.c`, `init.c`, `mon-init.c`), which read the name with `parser_getsym`
  and pass it to `dice_bind_expression` (`z-dice.c`).
- **Differs:** the dice parser takes a `$` variable of up to 16 upper-case letters and `dice_bind_expression` matches
  the `expr:` name to it with `my_stricmp`, so `dice:$BB` with `expr:BB:PLAYER_HP:* 4` binds in C. Java throws "an
  expression character not equal to 1 character: BB". The letter set is B, D, M and S, as the shipped data uses it;
  `assembleOne` checks the length only, so another single letter is not refused.
  - `dice:$B+1d8`, `expr:B:PLAYER_HP:* 4`    C accepts, Java accepts
  - `dice:$BB`, `expr:BB:PLAYER_HP:* 4`    C accepts, Java refuses
  - `dice:$B`, `expr:BB:PLAYER_HP:* 4`    C refuses (unbound), Java refuses (wrong reason and time)
- **Why:** the shipped data only ever binds B, D, M and S, one letter each, so a longer name has no user. The check
  that each name is bound by a `$` in the dice string waits for the roll engine (accepted 2026-10-25).
- **Reach:** none from shipped data. A hand-edited or modded file only.
- **Revisit:** if a modded file is ever expected to bind a multi-letter variable, or when the roll engine is written
  and called from the assembler.
- **Pinned by:** `anExpressionCodeOfMoreThanOneCharacterStopsTheLoad` in `EffectAssemblerFieldsTest`.
- **Accepted:** 2026-12-09, from the `/port EffectAssembler.java` report.

### `Earthquake.lookup` ignores case and takes the `QUAKE_` prefix as optional, where C finds only the bare name

- **Java:** `Earthquake.lookup(String)`, called from `Effect2Assembler.getWrapper` for the `EST_EARTHQUAKE` kind.
  **C:** the `EF_EARTHQUAKE` case of `effect_subtype` (`effects.c`), which compares with `streq` and gives 1 for
  `TARGETED`, 0 for `NONE` and -1 otherwise.
- **Differs:** C finds `TARGETED` and `NONE` and nothing else. Java upper-cases the name and adds `QUAKE_` when it is
  missing, so a lower-case or prefixed spelling finds the constant too. A null name gives `null` in Java, where C
  would crash on it.
  - `effect:EARTHQUAKE:targeted:4`    C refuses, Java accepts
  - `effect:EARTHQUAKE:QUAKE_NONE:10`    C refuses, Java accepts
  - `effect:EARTHQUAKE:TARGETED:4` and `effect:EARTHQUAKE:NONE:10`    C accepts, Java accepts
  - `effect:EARTHQUAKE:QUAKE_QUAKE_NONE:10`, `effect:EARTHQUAKE:MAX:10` and `effect:EARTHQUAKE:NONE :10`    C refuses, Java refuses
- **Why:** the same convenience `TimedEffect`, `GlyphType`, `Stats`, `EffectBaseType` and `EffectEnum` have, for
  port-side callers that hold a constant's name. Since 2026-12-09 this is the rule for every enum lookup, for the time
  being (see "Every enum's `lookup(String)` ignores case ..." under "Enum lookups"); some methods are still stricter.
- **Reach:** none from shipped data. Every `effect:EARTHQUAKE:` line in `lib/gamedata` writes the bare upper-case
  `NONE` or `TARGETED` (checked 2026-12-08). Hand-edited files only.
- **Revisit:** if the data-file parsers are meant to be as strict as C about sub-type names.
- **Accepted:** 2026-12-07, during the `Earthquake` port pass; written up here 2026-12-08. Pinned by `caseIsIgnored`,
  `thePrefixIsOptional` and `nullGivesNull` in `EarthquakeTest`.

### The effect name on an `effect:` line ignores case and takes the `EF_` prefix as optional, where C finds only the exact name

- **Java:** `EffectEnum.lookup(String)` (`middle/enums/`), called from `Effect2Assembler.parseName`, which
  `ActivationAssembler` uses for `activation.txt`. **C:** `grab_name` (`datafile.c`), called from `grab_effect_data`
  (`init.c`), which compares the name against its effect list with `streq`.
- **Differs:** C finds a name only when every letter matches in case and no prefix is written, so a lower-case or
  `EF_` spelling is "Unknown effect" and the load quits. Java upper-cases the name and adds `EF_` when it is missing,
  so both spellings find the constant. A null name gives `null` in Java, where C would crash on it.
  - `effect:cure:POISONED`    C refuses, Java accepts
  - `effect:EF_CURE:POISONED`    C refuses, Java accepts
  - `effect:CURE:POISONED`    C accepts, Java accepts
  - `effect:EF_EF_CURE:POISONED` and `effect:CUR:POISONED`    C refuses, Java refuses
- **Why:** the same convenience `TimedEffect`, `GlyphType`, `Stats`, `EffectBaseType` and `Earthquake` have (see the
  entry above), for port-side callers that hold a constant's name. The readers still on `EffectAssembler` (the curse,
  shape, trap, chest trap, class spell, monster spell, player timed and item object assemblers) match the name with
  `EffectEnum.valueOf("EF_" + name)` and stay case-exact, so this applies to `activation.txt` only until they move
  over.
- **Reach:** none from shipped data. All 1,569 `effect:`, `effect-xtra:`, `on-begin-effect:` and `on-end-effect:` lines
  in `lib/gamedata` write the bare upper-case name (checked 2026-12-09: none has a lower-case letter in the name, none
  starts `EF_`). Hand-edited files only.
- **Revisit:** if the data-file parsers are meant to be as strict as C about effect names, or when the other readers
  move to `Effect2Assembler`, so that they take on the same leniency.
- **Accepted:** 2026-12-09, from the `/onceover Effect2Assembler.java` report (finding 2). Pinned by
  `anEffectNameIgnoresCaseAndTakesTheEfPrefixHereWhereCFindsOnlyTheExactName` in `ActivationReaderTest`, which loads
  `effect:cure:POISONED` and `effect:EF_CURE:POISONED`.

## Flavour

### Text after the glyph's colon on a `kind:` line is refused by the assembler, where C ignores it

- **Java:** `FlavourKindAssembler` (the glyph check), fed by the `GLYPH` token in `FlavourLexer.g4`. **C:**
  `parse_flavor_kind` in `init.c`, with `parser_parse` in `parser.c` reading the `char` field.
- **Differs:** C takes one character, skips a colon after it and ignores the rest of the line, so `kind:ring:=:extra` has
  the glyph `=`. Java reads the whole rest of the line as the glyph, so the assembler sees `=:extra` and throws "illegal
  glyph value". A second character that is not a colon is refused by both.
- **Reach:** none from shipped data. All 8 `kind:` lines in `flavor.txt` end at the glyph.
- **Revisit:** if a modded `flavor.txt` ever puts a note after the glyph.
- **Accepted:** 2026-11-22, closing the Flavour bullet of Stage 7i of `Old Docs/Issue_Approach_Order.md`; the exception comes
  from the assembler, not the parser. Pinned by `textAfterTheGlyphIsRefusedByTheAssemblerHereWhereCIgnoresIt` in
  `FlavourReaderTest`.

### A `kind:` line with a bad tval and a bad glyph names the tval, where C names the glyph

- **Java:** `FlavourKindAssembler.assemble`, which checks the tval and then the glyph. **C:** `parser_parse` in
  `parser.c` and `parse_flavor_kind` in `init.c`.
- **Differs:** C reads every field of the line before the handler runs, so a glyph of more than one character stops the
  line with `PARSE_ERROR_FIELD_TOO_LONG` (and a missing glyph with `PARSE_ERROR_MISSING_FIELD`) before `parse_flavor_kind`
  checks the tval. `kind:bogus:xx` therefore fails in C on the glyph. Java checks the tval first, so the same line throws
  "illegal TValue value: bogus". A line with only one fault is refused by both with that fault's message, and both end
  the load at the same line.
- **Reach:** none from shipped data. No `kind:` line in `flavor.txt` has either fault. Only a line with both faults shows
  it.
- **Revisit:** if the order of the messages ever matters, put the glyph block before the tval block in `assemble`.
- **Accepted:** 2026-12-17, during the `FlavourKindAssembler` port pass. Pinned by
  `aBadTvalWithABadGlyphNamesTheTvalHereWhereCNamesTheGlyph` in `FlavourKindAssemblerBlockTest`.

## History

### A chart repeated with a different successor stops the load, where C accepts it

- **Java:** `HistoryAssembler.assemble`, with `PlayerHistoryChart.successorNumber` and `successor`. **C:**
  `parse_history_chart` and `finish_parse_history` (`init.c`), `get_history` (`player-birth.c`).
- **Differs:** C stores the successor (`isucc`, then `succ`) on every entry, `parse_history_chart` never compares it,
  and `get_history` follows the rolled entry's own `succ`, so one chart can lead to different charts. Java holds one
  successor per chart, set by the first line that names the chart, and throws on a later line that names a different
  one.
- **Reach:** none from shipped data. All 44 charts in `history.txt` (165 lines) give the same successor on every line.
  A modded `history.txt` that varies the successor within a chart only.
- **Revisit:** potential future work. If modded history files are ever supported, move `successorNumber` and
  `successor` from `PlayerHistoryChart` to `PlayerHistoryEntry`, read the successor off the chosen entry in
  `PlayerBirth.getHistory`, and drop the disagree-check in `HistoryAssembler`.
- **Pinned by:** `aChartRepeatedWithADifferentSuccessorStopsTheLoadHereWhereCAcceptsIt` in `HistoryReaderTest`.
- **Accepted:** 2026-11-08. Marked in the `HistoryAssembler` and `PlayerHistoryChart` Javadoc.

## Monster

### A `friends:` name of `same` is resolved by name, so it finds the first race of that name, where C points at the race itself

- **Java:** `MonsterAssembler.assemble` (the `friends:` loop), with `MonsterRace.resolveFriends` and
  `MonsterFriends.setRace` doing the second pass. **C:** `finish_parse_monster` (`mon-init.c`).
- **Differs:** C tests each friend name with `my_stricmp(f->name, "same")` and, on a match, sets `f->race` to the race
  being converted. Any other name goes through `lookup_monster`. Java swaps `same` (any case) for the owning race's name
  in the assembler, and the second pass then looks that name up like any other, which returns the first race whose name
  matches. Where two races share a name, the later one's `same` friend resolves to the earlier race.
- **Why:** `MonsterFriends` carries only a name until every race exists, so a self-reference has nothing else to hold,
  and substituting the name keeps the second pass a single lookup.
- **Reach:** none from shipped data. `monster.txt` has no two races with the same name; `giant white ant` and
  `old forest tree` are the only races with a `same` friend, and each is the only race of its name.
- **Revisit:** if a modded `monster.txt` ever repeats a race name, or the friend is made to keep a reference to its
  owner.
- **Accepted:** 2026-10-26, during the `MonsterAssembler` port pass. Marked in the `MonsterAssembler` comment at the
  `same` substitution (added 2026-12-18). Pinned by
  `MonsterReaderTest.aSameFriendOfARepeatedNameResolvesToTheFirstRaceHereWhereCPointsAtItself` (added 2026-12-18).

### A `flags-off:` or `glyph:` line before `base:` is not overridden by the base, where C overrides it

- **Java:** `MonsterAssembler.assemble` (the flag seeding and the glyph choice). **C:** `parse_monster_base`,
  `parse_monster_glyph` and `parse_monster_flags_off` (`mon-init.c`).
- **Differs:** C reads the file a line at a time. `parse_monster_base` copies the base's glyph into `d_char` and unions
  the base's flags into the race when it reads `base:`, so a `glyph:` line before `base:` is overwritten by the base's
  glyph, and a `flags-off:` line before `base:` removes nothing and has the base add the flag back. (A `flags:` line
  before `base:` ends the same either way, because both only add.) Java assembles from the finished record, which keeps
  no line order, so the base is applied first: an explicit `glyph:` always wins, and `flags-off:` always removes.
- **Differs, second part:** the same lost order shows between `flags:` and `flags-off:` lines. `parse_monster_flags`
  and `parse_monster_flags_off` act on the race one line at a time, so `flags-off:X` followed later by `flags:X` leaves X
  on, and `flags:X` followed by `flags-off:X` leaves it off. The grammar collects the two directives into two lists, and
  `MonsterAssembler.assemble` applies every `flags:` entry and then every `flags-off:` entry, so X always ends off.
- **Why:** the parse record holds each directive once, in no order. Java's reading is the one the file's author meant,
  and keeping line order would mean carrying every directive's position through the grammar for no gain on real data.
- **Reach:** none from shipped data. `base:` follows `name:` (or `plural:`) in all 624 records, ahead of every `glyph:`,
  `flags:` and `flags-off:` line. Only 9 records have a `flags-off:` line, none has more than one, none has one before a
  `flags:` line, and none names a flag in both (checked 2026-10-26). Modded files only.
- **Revisit:** if a modded `monster.txt` ever puts `base:` after a `glyph:` or `flags-off:` line, writes `flags-off:`
  before a `flags:` line that names the same flag, or the record is made to keep line order (one ordered list of flag
  actions in `MonsterParseRecord` and `MonsterGrammar.g4`). The `spell-power:` before `depth:` case is not part of this:
  `MonsterGrammar.g4` reproduces C's order for it.
- **Accepted:** 2026-10-26, during the `MonsterAssembler` port pass; the `flags:`/`flags-off:` order part folded in the
  same day. Marked in the `MonsterAssembler` comments at the flag seeding and the glyph choice. Pinned by
  `MonsterReaderTest.aFlagsOffLineBeforeBaseRemovesTheBaseFlagHereWhereCAddsItBack` and
  `MonsterReaderTest.aGlyphLineBeforeBaseKeepsItsGlyphHereWhereCOverwritesItWithTheBases`. The second part is pinned by
  `MonsterReaderTest.aFlagsOffLineBeforeAFlagsLineNamingTheSameFlagLeavesItOffHereWhereCLeavesItOn` (added 2026-11-08).

### A second `base:` line replaces the first, where C keeps the flags of both

- **Java:** `MonsterAssembler.assemble` (the flag seeding) and the `monster` rule in `MonsterGrammar.g4`, which keeps one
  `base:` string per record. **C:** `parse_monster_base` (`mon-init.c`).
- **Differs:** C runs `parse_monster_base` for every `base:` line, so a record with two of them unions both bases' flags
  into the race and takes the glyph of the last one. Java keeps only the last `base:` string, so only that base's flags
  and glyph are applied and the first base's flags are lost.
- **Why:** the parse record holds each directive once. A race with two bases is not something the data format means.
- **Reach:** none from shipped data. All 624 records in `monster.txt` have at most one `base:` line (checked 2026-10-26).
- **Revisit:** if a modded `monster.txt` ever gives one race two `base:` lines, or the record is made to keep line order.
- **Accepted:** 2026-10-26, during the `MonsterAssembler` port pass. Marked in the `MonsterAssembler` comment above the
  base lookup (added 2026-12-18). Pinned by
  `MonsterReaderTest.aSecondBaseLineReplacesTheFirstHereWhereCKeepsTheFlagsOfBoth` (added 2026-12-18).

### A `color-cycle:` line gives its race the cycle, where C stores every cycle in slot 0

- **Java:** `MonsterAssembler.assemble` (the `color-cycle:` block), passing the cycle to the `MonsterRace` constructor.
  **C:** `parse_monster_color_cycle` (`mon-init.c`) and `visuals_cycler_set_cycle_for_race` (`ui-visuals.c`).
- **Differs:** C calls `visuals_cycler_set_cycle_for_race` while the race is still being parsed, and that function stores
  the cycle at `race->ridx`. `ridx` is 0 for every race until `finish_parse_monster` sets it, so all nine `color-cycle:`
  lines in `monster.txt` write slot 0 and the last one wins. `visuals_cycler_get_attr_for_race` (called from
  `ui-display.c`) then finds nothing for any real race, so no monster flickers through its cycle. Java gives each race
  the cycle its own line names.
- **Why:** the cycle table is keyed by race index, which does not exist at assembly time, and C's result is a bug in the
  lookup order, not a behaviour the data means. Each race carrying its own cycle is what the data files intend.
- **Reach:** the nine races in `monster.txt` with a `color-cycle:` line (`fancy:crystal`, `storm`, `ice`, `swamp`,
  `hell`, `bile`, `thunder`, `law`, `balance`) cycle colours in Java and stay fixed in C.
- **Revisit:** if upstream fixes the ordering, or the visuals port is made to key cycles by race index as C does.
- **Accepted:** 2026-10-26, during the `MonsterAssembler` port pass. Marked in the `MonsterAssembler` comment above the
  cycle lookup. Pinned by `MonsterReaderTest` (the `fancy:crystal` case, which expects a non-null cycler).

### A `spell-power:` line with a minus is accepted when a later `depth:` line overwrites it, where C refuses it

- **Java:** `MonsterAssembler.assemble` (the spell power block) and the `monster` rule in `MonsterGrammar.g4`, which keeps
  the text of the last `depth:` or `spell-power:` line in `spellPower` and sets
  `spellPowerFromSpellLine` when it was `spell-power:` (a string tag, `spellPowerOrDepth`, until 2026-12-18). **C:** `parse_monster_depth` and `parse_monster_spell_power` (`mon-init.c`), and the `uint` branch
  of `parser_parse` (`parser.c`).
- **Differs:** C refuses a `uint` token that starts with `-` (`-0` included) as the line is read, whatever follows, so
  `spell-power:-1` ends the load even if a `depth:` line comes later. Java tests the sign only on the winning line, so
  `spell-power:-1` then `depth:20` loads with spell power 20. A negative `depth:` on its own loads in both (C stores the
  signed level and copies it to `spell_power`), and a negative winning `spell-power:` is refused in both.
- **Why:** the parse record holds one spell-power text per race, so a line that was overwritten is gone before the
  assembler runs. Refusing it would mean the grammar tracking every `spell-power:` line.
- **Reach:** none from shipped data, which has no negative `depth:` and no negative `spell-power:`. Modded files only.
- **Revisit:** if a modded `monster.txt` ever writes a negative `spell-power:` before a `depth:` line, or the record is
  made to keep line order.
- **Accepted:** 2026-10-26, during the `MonsterAssembler` port pass. Marked in the `MonsterAssembler` comment above the
  spell power block. Not pinned by a test yet.

## Object base

### A `default:` line after the first `name:` ends the load, where C applies it to the records that follow

- **Java:** the `file` rule in `ObjectBaseGrammar.g4`, which takes its `default:` lines first and the records after
  them, and the `object_base` rule, whose directive loop has no `default:` alternative. **C:**
  `parse_object_base_defaults` and `parse_object_base_name` (`obj-init.c`).
- **Differs:** C's `default:` handler writes one field of the parser's running defaults and needs no record to exist,
  and `parse_object_base_name` copies those defaults into each record as it starts it. So a `default:` line anywhere
  changes only the records whose `name:` comes after it. Two shapes follow from that, both legal in C and both a
  syntax error at the `default:` token in Java, which stops the load:
  - **Between records.** `default:break-chance:99` after the `sword` record and before the `shot` record leaves `sword`
    on the earlier defaults and gives `shot` a break chance of 99.
  - **Inside a record.** `default:break-chance:99` between `name:sword` and its `graphics:` line changes nothing for
    `sword`, whose defaults were copied at `name:`. The `graphics:` line still belongs to `sword`, because C's current
    record has not changed.
- **Why:** the running defaults in the `file` rule are already folded into each record in file order, so the
  between-records shape is only a change to the loop shape. The inside shape is harder: the fold would have to read the
  defaults as they stood at the `name:`, where it reads them now when the record ends. Neither was judged worth doing
  now.
- **Reach:** none from shipped data. `object_base.txt` has both of its `default:` lines (`break-chance` and
  `max-stack`) before the first `name:`. It takes a hand-edited file that moves one.
- **Revisit:** planned for a later version. The between-records shape first, as one loop of `default_value` and
  `object_base` alternatives in the `file` rule with the fold unchanged, then the inside shape. When either lands its
  pin goes red, which is the prompt to take that half of this entry out.
- **Pinned by:** `aDefaultLineAfterARecordIsAHardErrorHereWhereCAcceptsIt` (between records) and
  `aDefaultLineInsideARecordIsAHardErrorHereWhereCAcceptsIt` (inside a record), both in `ObjectBaseReaderTest`. The
  `default:` lines before the first record load as in C and are pinned by
  `aFileWithNoDefaultLineLoadsWithZeroDefaultsAsInC` and `aFileWithOnlyOneDefaultLineLeavesTheOtherAtZeroAsInC`.
- **Accepted:** 2026-11-13, decided with you, to be worked on in a later version. Listed in `docs/Parked.md`.

## Object property

### A `type-mult:` tval written twice under two spellings can keep the earlier line, where C keeps the later one [<span style="color:#006400">**CLOSED**</span> 26-12-19]

- **Closed:** the difference is gone, so this is no longer a deviation. `ObjectProperty2Assembler.parseTypeMult` applies
  each line in file order and writes that tval's slot at once, through `TValue.fromName`, as
  `parse_object_property_type_mult` (`obj-init.c`) writes `type_mult[tval]`. So `soft armor:2`, `soft armour:3`,
  `soft armor:4` ends at 4 in Java as in C. `ObjectPropertyAssembler`, which merged by spelling, has moved to `unused/`.
  Pinned by `aTvalWrittenTwiceUnderTwoSpellingsKeepsTheLaterFigure` in `ObjectProperty2AssemblerTest`.
- **Originally accepted:** 2026-10-28, for `ObjectPropertyAssembler`. Kept as a record of the change; delete it whenever
  you tidy this file.
- **Java:** `ObjectPropertyAssembler.assemble` (the `type-mult:` loop) and the `objectProperty` rule in
  `ObjectPropertyGrammar.g4`, which keeps the lines in a `LinkedHashMap` keyed by the raw tval text. **C:**
  `parse_object_property_type_mult` (`obj-init.c`).
- **Differs:** C resolves each line to a tval with `tval_find_idx` as it reads it and writes `type_mult[tval]` at once,
  so the last line for a tval wins whatever its spelling. Java merges repeats by spelling first and resolves to a tval
  afterwards, in the order each spelling first appeared. `soft armor:2`, then `soft armour:3`, then `soft armor:4`
  ends at 4 in C and at 3 in Java, because the repeated `soft armor` keeps its first slot and `soft armour` is
  resolved after it. The same spelling repeated with no alias between them is last-wins in both, and so are two
  spellings each written once.
- **Why:** the parse record holds one multiplier per spelling, so the file order across spellings is gone before the
  assembler runs. Keeping it would mean the grammar resolving tvals, or the record carrying the lines as a list.
- **Reach:** none from shipped data, where no record names a tval twice. Modded files only.
- **Revisit:** if a modded `object_property.txt` ever repeats a tval under two spellings, or the record is made to keep
  line order.
- **Accepted:** 2026-10-28, during the `ObjectPropertyAssembler` port pass. Marked in the `ObjectPropertyAssembler`
  comment above the `type-mult:` loop. Pinned by
  `ObjectPropertyAssemblerTest.aRepeatedSpellingAfterAnAliasKeepsTheAliasHereWhereCKeepsTheLastLine`.

### A `type:` line that follows a `code:` line is refused when the carried index is past the new type's table, where C loads it

- **Java:** `ObjectProperty2Assembler.parseType` and `parsePrevCode`. **C:** `parse_object_property_type` and
  `parse_object_property_code` (`obj-init.c`).
- **Differs:** C's `type:` handler writes only `prop->type`. It never looks at `prop->index`, so a `code:` line followed
  by a `type:` line in a different table leaves the same integer index and reads it through the new table. A `code:` is
  resolved only at its own line, against the type current then, and a bare `type:` line with no `code:` leaves the zeroed
  index. Java holds the enum constant rather than an integer, so on every `type:` line it rebuilds the payload from the
  carried C index (`prevCode`) in the new type's table. `prevCode` is the C index, not the Java ordinal: for
  `ObjectModifier` and `ElementEnum` it is the ordinal minus 1, because those enums carry an `OM_NONE`/`ELEM_NONE`
  placeholder at ordinal 0 that C's tables do not have, and for `ObjectFlag` it is the ordinal, because `OF_NONE` lines
  up with C's leading `"NONE"`. That agrees with C whenever the index fits: stat and mod share `obj_mods`, the four
  element types share `element_names`, a mod or element index fits in the larger flag table, and retyping away and back
  restores the original code. It differs when the index is past the new table. A flag index of 17 or more retyped to
  `stat`/`mod`, a flag index of 26 or more retyped to an element type, and an element index of 17 or more retyped to
  `stat`/`mod`, are refused with a `DataFileParseException` that names the line and says the value is out of range.
  C stores the index and the record loads.
- **Also accepted:** the last slot is the one C's table ends on, not the last real entry. `obj_mods` has 16 entries
  (index 0 to 15) and `element_names` has 25 (0 to 24), but the Java enums close with `OM_MAX` and `ELEM_MAX`, so index
  16 retyped to `stat`/`mod` (from a flag or an element) loads with `OM_MAX` as its modifier, and flag index 25 retyped
  to an element type loads with `ELEM_MAX`. C's tables have no entry there, so C stores an index that points at the NULL
  terminator.
- **Why:** the payload is a typed enum, and there is no constant to hold an index that names nothing in its table.
  Throwing at the `type:` line is the nearest Java can get to C storing a number that only means something later.
- **Reach:** none from shipped data. `object_property.txt` puts `type:` before `code:` in all 79 records (checked
  when `ObjectProperty2Grammar.g4` was written), and none of them retypes after a code. It takes a hand-edited file.
- **Revisit:** if a modded `object_property.txt` ever retypes after a `code:`, or the payload is made to carry a bare
  index.
- **Pinned by:** `retypeWithAnIndexPastTheNewTableIsRefused` and `elementRetypedToModPastTheTableIsRefused`, in
  `ObjectProperty2AssemblerTest`. The in-range half is pinned as C does it by `typeOnlyRecordHoldsIndexZeroUnderItsType`,
  `statRetypedToModKeepsTheModifier`, `elementRetypedToAnotherElementTypeKeepsTheElement`,
  `crossTableRetypeKeepsTheIndexWhenItFits`, `retypingAwayAndBackKeepsTheOriginalCode`,
  `aCodeAfterARetypeResolvesInTheNewTable` and `theCarriedCodeDoesNotLeakIntoTheNextRecord`. The `OM_MAX` landing is
  pinned by `aRetypeLandingOnOmMaxLoads`, and the edge of each target table (loads at the last slot, refused one past)
  by `theEdgeOfEachRetypeTargetTable`.
- **Corrected:** 2026-11-14, after the `prevCode` index/ordinal fix. The cutoffs above were 18, 27 and 18, and the
  landing index 17, when `prevCode` held the Java ordinal.
- **Accepted:** 2026-11-14, found while checking which of `code:` and `type:` may come first in
  `ObjectProperty2Assembler`.

### A `bindui:` entry name with a stray `<` or `>`, or with an empty tag, is refused or renamed, where C takes the whole name

- **Java:** `BINDUI_STRING`, `BINDUI_LTHAN`, `BINDUI_TAG` and `BINDUI_GTHAN` in `ObjectProperty2Lexer.g4`, the `bindui`
  rule of `ObjectProperty2Grammar.g4`, and `ObjectProperty2Assembler.parseBindui`. **C:** `parse_object_property_bindui`
  (`obj-init.c`) and `parser_parse` (`parser.c`).
- **Differs:** C registers `bindui` as `sym ui`, `int aux`, `?int uival`. A `sym` is cut with `strtok(sp, ":")`, so the
  entry name is any text up to the next `:`, and `<` and `>` are ordinary characters in it. The name goes to
  `ui_entry_search`, and a name that matches no entry is dropped without an error. Java reads the name up to a `<`, then
  a tag up to a `>`, then expects the aux figure, and `parseBindui` joins the pieces back as `name<TAG>`. It agrees with
  C on a plain name and on one tag, whatever the case of the tag. It differs in these shapes:
  - `bindui:resist<FIRE:0`    C loads, Java refuses (a tag with no `>` meets the `:`, which the tag mode has no rule for)
  - `bindui:resist<FIRE>x:0`    C loads, Java refuses (text after the `>` meets a mode that expects the aux figure)
  - `bindui:a<B>c<D>:0`    C loads, Java refuses (a second `<` meets the same missing rule)
  - `bindui:<:0`    C loads, Java refuses (a `<` with no tag after it)
  - `bindui::x:0`    C loads as `x` (`strtok` skips the leading `:`), Java refuses (the first `:` ends the name, and `x` is not
    an aux figure)
  - `bindui:x<>:0`    C loads the name `x<>`, Java loads the name `x` (an empty tag gives no tag token, so no `<>` is put back)
- **Same in both:** `bindui:Resist-UI:0`, `bindui:resist<fire>:0`, `bindui:resist_ui_compact_0<FIRE>:0` and `:1:5`, and
  `bindui:resist ui:0` load. `bindui:x`, `bindui:x:` and `bindui::0` are refused. `bindui:x::0` and `bindui:x:0::5`
  load. The shipped file (79 records, 66 `bindui` lines) parses with no errors.
- **Why:** making every shape load means taking the whole name to the colon and dropping the tag rules, which the
  shipped file does not need. The refused shapes are typing slips in a hand-edited file.
- **Reach:** none from shipped data. Every shipped `bindui:` line is a plain lower-case name or one `<UPPER>` tag. The
  `x<>` rename binds a different entry only if a modded `ui_entry.txt` has an entry named `x`.
- **Revisit:** if a modded file is ever expected to carry a `<` or `>` in an entry name. Then `BINDUI_STRING` takes
  everything up to the colon, and the tag rules in the lexer and grammar go.
- **Pinned by:** `Old Docs/ObjectProperty2BinduiGrammarCheck.java`, which runs 19 lines through the regenerated lexer
  and parser (lexer errors count as refusals) and parses the shipped file. Gradle does not compile `src/main/gen`, so
  the suite cannot see this half, and `ObjectProperty2AssemblerTest` covers only the assembler.
- **Accepted:** 2026-11-14, decided with you, while checking item 8 of `Old Docs/IssuesWithObjectProperty2.md`.
- **Also accepted for `player_property.txt`, 2026-12-28**, from the `/onceover` of the player readers (finding 19).
  - **Java:** `FIRST_STRING`, `TAG_START`, `BINDUI_TAG` and `TAG_END` in `PlayerPropertyLexer.g4`, and the
    `binduiEntry` rule of `PlayerPropertyGrammar.g4`. **C:** `parse_player_prop_bindui` (`init.c`) and `parser_parse`
    (`parser.c`).
  - C registers `bindui` as `sym ui`, `int aux`, `sym uival`, so the name is again any text up to the next `:`. The name
    goes to `bind_player_ability_to_ui_entry_by_name`, and a name that matches no entry is dropped without an error.
    Java refuses each of these as a syntax error:
    - `bindui:foo<X>y:0:3`    C loads, Java refuses
    - `bindui:<X>foo:0:3`    C loads, Java refuses
    - `bindui:foo<X:0:3`    C loads, Java refuses
    - `bindui:foo<A><B>:0:3`    C loads, Java refuses
    - `bindui:foo<>:0:3`    C loads, Java refuses (here the empty tag is refused, not dropped as in `object_property.txt`)
  - **Reach:** none from shipped data; the shipped `player_property.txt` loads with no errors.
  - **Pinned by:** `aBindingNameWithAStrayBracketOrAnEmptyTagIsAHardErrorHereWhereCTakesTheWholeName` in
    `PlayerPropertyReaderTest`.

## Projection

### A plain-integer `denominator:` above `INT_MAX` is clamped, where C refuses it

- **Java:** `ProjectionAssembler.assemble` (the `denominator:` block, all-digit branch), through `ParseUtils.parseIntString`
  with `Radix.DECIMAL`. **C:** `parse_projection_denominator` (`obj-init.c`) and `parse_random` (`parser.c`).
- **Differs:** `denominator:` is a `rand` field, not a `uint`. `parse_random` reads each number with `strtoul` in base 10
  and returns false when the result is above `INT_MAX`, so `parser_parse` returns `PARSE_ERROR_NOT_RANDOM` and the load
  quits. C does not wrap here. Java sends a denominator that is only digits (after an optional sign) straight to
  `parseIntString`, which clamps to the `int` range, so `2147483648` and `99999999999` load as `2147483647`, and
  `-2147483648` loads as `Integer.MIN_VALUE` where C refuses all three. In-range values agree: `2147483647` and
  `-2147483647` load in both, and `010` is 10 in both. A denominator in dice form goes to `Random.parseStr`, `RandomReader`
  and `Random.g4`, read on 2026-12-21: they refuse a leading `+`, a base straight into `M`, a figure above `INT_MAX` in any
  slot and any `$` variable, as `parse_random` does, and read a second `-` only as a signed zero. Their differences from
  `parse_random` are recorded under "Random". The all-digit branch also refuses a leading `+`, as C does.
- **Why:** this is the `ParseUtils` clamp applied to a field where C refuses rather than wraps. The result is a clamped
  value for a file C would reject; the file is already malformed, and no shipped value comes near 32 bits.
- **Reach:** none from shipped data, where every `denominator:` in `projection.txt` is a small number or a short dice
  string. The lexer accepts a digit string of any length (`DICE_INTEGER` in `DiceStrings.g4`), so a hand-edited file
  reaches it.
- **Revisit:** if a modded `projection.txt` ever needs C's refusal, or if the `ParseUtils` clamp is itself replaced by a
  refusal. Then the all-digit branch checks the value against `Integer.MAX_VALUE` before it is stored.
- **Pinned by:** `aDigitOnlyDenominatorAboveIntMaxIsClampedWhereCRefusesIt` in `ProjectionAssemblerTest`. The agreeing
  in-range forms are pinned by `aPlainDenominatorIsReadInBaseTenAndMayBeNegative` in the same class.
- **Accepted:** 2026-10-29, during the `ProjectionAssembler` port pass. Choice made over refusing the value, as C does.

### A `denominator:` with a lower-case `m` loads, and one with a leading blank is a lexer error, where C does the opposite

- **Java:** `DICE_M` in `imports/DiceStrings.g4`, and `DICE_MODE` in `ProjectionLexer.g4`, which has no rule for a blank.
  **C:** `parse_random` (`parser.c`), called by `parser_parse` for a `rand` field.
- **Differs:** two opposite directions.
  - **Lower-case `m`: Java is more lenient.** `parse_random` treats only an upper-case `M` as the bonus marker. A
    lower-case `m` reaches `strtoul`, converts nothing, fails the trailing-text test and gives `PARSE_ERROR_NOT_RANDOM`.
    `DICE_M` is `'M' | 'm'`, so `denominator:5+1d4m2` lexes, and it loads with the values 5, 1, 4 and 2. `DiceStrings.g4` is shared, so every lexer that imports it takes a lower-case `m` too.
  - **Leading blank: Java is stricter.** `parse_random` reads the number with `strtoul`, which skips leading blanks, so
    `denominator: 3` is 3. `DICE_MODE` has no rule for a blank, so the same line is a hard error and the file loads as
    nothing.
- **Why:** the lower-case `m` is also correct for `dice:` and `time:` lines, which `z-dice.c` reads with `m` as a
  second marker (it carries a note that `m` ought to be the only one). `DiceStrings.g4` serves both C parsers, so
  narrowing `DICE_M` would break the second to tidy the first. A leading blank needs a hand-edited file.
- **Reach:** none from shipped data, whose denominators are `3` and `8+1d4`. It takes a modded file that writes `m` or a
  blank after the colon.
- **Revisit:** if `DICE_M` is ever split into an upper-case-only form for the `rand` fields, or `DICE_MODE` is given a
  leading-blank rule. Then the pin below goes red, which is the prompt to take this entry out.
- **Pinned by:** `aLeadingBlankInADenominatorIsAHardErrorAndALowerCaseMIsAcceptedWhereCTakesTheOpposite` in
  `ProjectionReaderTest`. The agreeing forms are pinned by `denominatorFormsGiveTheValuesOfCsParseRandom`.
- **Accepted:** 2026-11-12, Stage 6 item 3 of `Old Docs/Issue_Approach_Order.md`.

### A lower-case or `PROJ_`-prefixed `code:` in the first 25 records loads, where C refuses it

- **Java:** `ProjectionAssembler.resolveCode`, through `ProjectionEnum.lookup`. **C:** `parse_projection_code`
  (`obj-init.c`), which compares the code with `streq` against `element_names[index]` while `index < ELEM_MAX`.
- **Differs:** `streq` is exact, so `acid`, `Acid` and `PROJ_ACID` in position 1 are `PARSE_ERROR_ELEMENT_NAME_MISMATCH`
  and the load quits. `ProjectionEnum.lookup` puts `PROJ_` on a name that lacks it, takes one that has it, and matches
  ignoring case, so all three find `PROJ_ACID`, the ordinal check passes, and the record loads. The same lookup is
  recorded for the blow-effect callers under "Blow effect".
- **Agrees:** the prefix test is case-sensitive, so `proj_acid` finds nothing and stops the load in both. A bare
  upper-case name in the right position loads in both; a name in the wrong position stops the load in both, by the
  ordinal check. From the 26th record on C never reads the code, so there is nothing to compare.
- **Why:** the lookup was written to take either spelling, as `ElementEnum.lookup`, `ObjectFlag.lookup` and
  `ObjectModifier.lookup` do, and `ProjectionAssembler` uses it for the position check in place of a string compare.
- **Reach:** none from shipped data. All 56 `code:` lines of `projection.txt` are bare upper-case names (checked
  2026-12-21). It takes a hand-edited file.
- **Revisit:** if the element block is ever made as strict as C, for instance by comparing the tag with the constant's
  bare name before the lookup. Then the pin below goes red, which is the prompt to take this entry out.
- **Pinned by:** `aLowerCaseOrPrefixedCodeInTheElementBlockLoadsWhereCRefusesIt` in `ProjectionAssemblerTest`.
- **Accepted:** 2026-12-21, decided with you, during the `/onceover ProjectionAssembler.java` pass (Finding 1).

## Shape

The three entries below are the `shape.txt` `values:` bracket cases that still differ from C; the Curse section
records the same cases, and the empty bracket as well, for `curse.txt`. Both files are read in C by `find_value_arg`
(`datafile.c`), through `grab_int_value` and `grab_index_and_int`. A hex or letter-only figure is not here because
Java now agrees with C: `VALUE_INT` in `ShapeLexer.g4` takes decimal digits only, as `strtol` in base 10 does. An empty
bracket, `STR[]`, is not here either: it loads as 0 as in C since 2026-11-20, pinned by
`ShapeReaderTest.anEmptyValuesBracketLoadsAsZeroAsInC`.

### A blank between `[` and the number in a `values:` entry is a lexer error, where C skips it

- **Java:** the `VALUE_INT` rule in `ShapeLexer.g4`, which has no rule for a leading blank. **C:** `find_value_arg`
  (`datafile.c`), which calls `strtol`, and `strtol` skips leading white space.
- **Differs:** `STR[ 3]` is `STR` with 3 in C. In Java the blank has no rule and the file loads as nothing. This is the
  "A blank between a directive's colon and its number" entry under "Numbers in every data file", seen from the
  bracket instead of the colon.
- **Why:** the same reason as that entry: a typing slip in a hand-edited file, not something the shipped file writes.
- **Reach:** none from shipped data. No `values:` entry in `shape.txt` has a blank after `[`.
- **Revisit:** with the general leading-blank entry. If a numeric rule is ever given a leading-blank allowance, add
  this one with it.
- **Pinned by:** `aBlankBeforeAValuesFigureIsAHardErrorHereWhereCSkipsIt` in `ShapeReaderTest`.
- **Accepted:** 2026-11-12, raised while checking the `values:` modes of `ShapeLexer.g4`.

### Text after the closing `]` of a `values:` entry is a lexer error, where C ignores it

- **Java:** the `VALUE_R_BRACKET` and `VALUE_BREAK` rules in `ShapeLexer.g4`, which expect a `|` or the end of the line
  after `]`. **C:** `find_value_arg` (`datafile.c`) and `grab_index_and_int`.
- **Differs:** C reads the number up to the first `]`, cuts the name at the `[`, and never looks past the `]`. So
  `STR[3]x` and `STR[3]]` are `STR` with 3. In Java the extra text has no rule and the file loads as nothing. A second
  `values:` entry after a `|` is a separate case and loads in both.
- **Why:** text after a `]` is a typing slip in a hand-edited file, and a lexer that swallowed it would hide a
  mistyped `|` between two entries.
- **Reach:** none from shipped data. Every `values:` entry in `shape.txt` ends in `]` or is followed by a `|`.
- **Revisit:** if a modded file is ever expected to carry stray text after a bracket.
- **Pinned by:** `textAfterTheClosingBracketIsAHardErrorHereWhereCIgnoresIt` in `ShapeReaderTest`.
- **Accepted:** 2026-11-12, raised while checking the `values:` modes of `ShapeLexer.g4`.

### A `values:` number at or beyond the `int` range is clamped or kept, where C refuses it

- **Java:** `ShapeAssembler.assemble` (the `values` loop), reading the text through `ParseUtils.parseIntString`.
  **C:** `find_value_arg` (`datafile.c`).
- **Differs:** C refuses a value with `lv <= INT_MIN` or `lv >= INT_MAX`, so the load stops on `STR[99999999999]`,
  `STR[2147483647]` and `STR[-2147483648]`. Java clamps `99999999999` to 2147483647 and keeps `2147483647` and
  `-2147483648`, and loads all three. This is a narrow case of the general rule that numbers outside the `int` range are
  handled by `parseIntString` and not by C's wrapping.
- **Why:** no modifier or resistance level comes near these values, and shipped data cannot reach them.
- **Reach:** none from shipped data. The largest magnitude in `shape.txt` is 10.
- **Revisit:** if a range check is ever added to `parseIntString`. Then the pin below flips.
- **Pinned by:** `aValuesFigureAtOrBeyondTheIntRangeIsKeptOrClampedWhereCRefusesIt` in `ShapeReaderTest`.
- **Accepted:** 2026-11-12, raised while checking the `values:` modes of `ShapeLexer.g4`.

## Slay

### A `base:` line in `slay.txt` is resolved, where C refuses every one

- **Java:** `SlayAssembler.assemble` (the `base:` branch), through `MonsterRegistry.lookupMonsterBase`. **C:**
  `parse_slay_base` (`obj-init.c`) and `lookup_monster_base` (`mon-util.c`).
- **Differs:** `parse_slay_base` refuses a base that `lookup_monster_base` cannot find. In `init.c` the parser table runs
  `slays` before `monster bases`, and `rb_info` is only filled by `finish_parse_mon_base` (`mon-init.c`), so at the time
  `slay.txt` is read every lookup returns `NULL` and every `base:` line ends the load with
  `PARSE_ERROR_INVALID_MONSTER_BASE`. Java loads the monster bases first (`GameConstants`, "Dependent on MonsterBases"),
  so a name that matches a base resolves and the slay loads with that base. An unknown name is refused in both.
- **Why:** the Java load order is deliberate, and a slay that targets a base is what the data format describes. Copying
  C's accident would make the `base:` directive unusable.
- **Reach:** none from shipped data, where no slay in `slay.txt` uses `base:`. A modded `slay.txt` that does would load
  in Java and stop C.
- **Revisit:** if the monster bases are ever loaded after the slays, or if a modded file needs C's refusal. Then the
  branch refuses every name.
- **Accepted:** 2026-10-29, during the `SlayAssembler` port pass. Marked in the `SlayAssembler` Javadoc. Pinned by
  `SlayAssemblerTest.aBaseThatMatchesALoadedMonsterBaseResolvesHereWhereCRefusesEveryBase`.

### Blanks after a `race-flag:` value are skipped, where C refuses the flag

- **Java:** `SlayLexer.g4` (`FLAG_MODE`, `FLAG`) and `SlayAssembler.assemble`. **C:** `parser_parse` (`parser.c`),
  `parse_slay_race_flag` (`obj-init.c`) and `lookup_flag` (`datafile.c`).
- **Differs:** C cuts a `sym` field at `:` with `strtok` and nothing strips the end of the line, so
  `race-flag:EVIL` followed by blanks passes `"EVIL  "` to `lookup_flag`, which compares with `streq` and returns
  `FLAG_END`. The handler returns `PARSE_ERROR_INVALID_FLAG` and the load stops. Java lexes `EVIL` as the `FLAG` and the
  default mode skips the blanks, so the slay loads with `RF_EVIL`.
- **Why:** a trailing blank is invisible in an editor, and the shipped files do carry them on other directives. Refusing
  the flag for text nobody can see helps no one.
- **Reach:** none from shipped data, where no `race-flag:` line has trailing blanks. A hand-edited `slay.txt` only.
- **Revisit:** if a modded file needs C's refusal. `FLAG_MODE` would then have to take the blanks into the token.
- **Accepted:** 2026-11-12, during the `SlayLexer` / `SlayGrammar` review. Pinned by
  `SlayReaderTest.blanksAfterARaceFlagLoadHereWhereCRefusesThem`.

### A `base:` value runs to the end of the line, where C cuts it at the first colon

- **Java:** `SlayLexer.g4` (`BASE`, `FREE_TEXT_MODE`, `STRING`) and `SlayAssembler.assemble`. **C:**
  `parser_parse` (`parser.c`) and `parse_slay_base` (`obj-init.c`), registered as `base sym base`.
- **Differs:** the C field is a `sym`, tokenized on `:`, and text after the last registered field is dropped without
  error. `base:ancient dragon:junk` looks up `ancient dragon` and loads. Java reads the whole line as one `STRING`, so the
  lookup is for `ancient dragon:junk`, which matches no base, and the load stops.
- **Why:** `BASE` shares `FREE_TEXT_MODE` with the real `str` directives (`name:`, `melee-verb:`), which do take the
  colon. Giving a base a mode of its own for a case no file contains is not worth a second mode.
- **Reach:** none from shipped data, where no slay uses `base:` at all. Also needs a modded file with a stray colon.
- **Revisit:** if `base:` is ever used in shipped data, or a modded file with a trailing `:field` needs to load.
- **Accepted:** 2026-11-12, during the `SlayLexer` / `SlayGrammar` review. Pinned by
  `SlayReaderTest.aBaseValueRunsPastAColonWhereCCutsItThere`.

## Tval

### `TValue.changeArmour` rewrites the first `armour` in any case, where C rewrites the first lowercase one

- **Java:** `TValue.changeArmour`, reached from `TValue.fromName(String)` and so from `findIndex`, `tValSValCount` and
  `tvalSvalList`. **C:** `de_armour` (`obj-tval.c`), as called from `tval_find_idx`.
- **Differs:** C finds the first lowercase `armour` with `strstr`, rewrites it to `armor` and drops the rest of the
  text. Java finds the first `armour` in any case (`toUpperCase().indexOf("ARMOUR")`) after a guard that only tests for
  a lowercase one, so when a capitalised `Armour` comes before a lowercase `armour` it rewrites the wrong one.
  `"soft Armour armour"` is `"soft Armour armor"` in C, which matches no tval (-1), and `"soft Armor"` in Java, which
  matches `TV_SOFT_ARMOR`. A name containing a character whose upper-case form is longer (`"ß armour"`) shifts the index
  and throws `StringIndexOutOfBoundsException`, where C returns -1. Text with no lowercase `armour`, and text with only
  lowercase ones, behave as in C.
- **Reach:** none from shipped data. Every tval field that uses the British spelling writes it in lowercase
  (`soft armour`, `hard armour`, checked 2026-11-07 in `lib/gamedata`); the capitalised `Armour` there sits in object
  names, which never reach `lookupStrict`.
- **Revisit:** if a modded file writes a tval with a capital and then a second `armour` after it, or non-ASCII text can
  reach `lookupStrict`.
- **Accepted:** 2026-11-07, during the `TValue` port pass.

### `TValue.fromName` also accepts a constant's identifier, where C accepts only a number or a display name

- **Java:** `TValue.fromName(String)` (the last step, after the display-name loop). **C:** `tval_find_idx`
  (`obj-tval.c`).
- **Differs:** C accepts a number or a case-insensitive match on the `string_name` column of `list-tvals.h`, and
  returns -1 for anything else. Java adds a third form: the constant's name without `TV_`, in any case, with spaces
  read as underscores. `"digging"`, `"drag_armor"`, `"SOFT_ARMOR"` and `"soft_armor"` are -1 in C and a tval in Java,
  so a typo like that loads where C ends the load. `"TV_SWORD"` still resolves to nothing in both.
- **Why:** a convenience for port-side callers that hold a constant's name. It is marked in the `lookupStrict` Javadoc.
- **Reach:** none from shipped data. No tval field in `lib/gamedata` uses an underscore, `digging` or `drag armor`
  (checked 2026-11-07). Hand-edited files only.
- **Revisit:** if the data-file parsers are meant to be as strict as C about tval text, or if no port-side caller turns
  out to need the identifier form.
- **Accepted:** 2026-11-07, during the `TValue` port pass.

## Object modifiers

### `ObjectModifier.lookup` can return the `OM_NONE` and `OM_MAX` sentinels, where C's table has no such names

- **Java:** `ObjectModifier.lookup(String)`, called from `ObjectProperty2Assembler` for `stat` and `mod` properties.
  **C:** `code_index_in_array(obj_mods, code)` (`datafile.c`), as called from `parse_object_property_code`
  (`obj-init.c`).
- **Differs:** C's `obj_mods` table holds only the sixteen real names, `STR` to `MOVES`, so `NONE` and `MAX` find
  nothing and the load fails with an unknown code. Java returns `OM_NONE` for `NONE` and `OM_NONE`, and `OM_MAX` for
  `MAX` and `OM_MAX`, and leaves the caller to refuse them. `ObjectProperty2Assembler` does, but words the refusal as an
  illegal sentinel rather than an unknown name.
- **Why:** the sentinels are real constants of the enum, and a lookup that finds by name finds them too.
- **Reach:** none from shipped data. No `code:` line in `lib/gamedata/object_property.txt` names a sentinel (checked
  2026-11-15). Hand-edited files only, and the load still fails, with a different message.
- **Revisit:** if the message wording needs to match C, or a second caller of `lookup` forgets to refuse the sentinels.
- **Accepted:** 2026-11-15, during the `ObjectModifier` port pass. Pinned by `lookupFindsTheSentinels` in
  `ObjectModifierTest`.

### `ObjectModifier.lookup` takes the `OM_` prefix as optional, where C finds only the bare name

- **Java:** `ObjectModifier.lookup(String)`. **C:** `code_index_in_array(obj_mods, code)` (`datafile.c`).
- **Differs:** C finds `STR` and refuses `OM_STR`. Java adds `OM_` when it is missing, so `STR` and `OM_STR` both return
  `OM_STR`, and a data file that writes `code:OM_STR` loads where C ends the load. `OM_` on its own, `OM_OM_STR` and any
  wrong-case form find nothing in both.
- **Why:** the same convenience `ElementEnum.lookup` has, for port-side callers that hold a constant's name.
- **Reach:** none from shipped data. All sixteen `stat` and `mod` codes in `lib/gamedata/object_property.txt` are bare
  names (checked 2026-11-15). Hand-edited files only.
- **Revisit:** if the data-file parsers are meant to be as strict as C about code names.
- **Accepted:** 2026-11-15, during the `ObjectModifier` port pass. Pinned by `lookupAcceptsTheOptionalPrefix` in
  `ObjectModifierTest`.

## Object flags

### `ObjectFlag.lookup` takes the `OF_` prefix as optional, where C finds only the bare name

- **Java:** `ObjectFlag.lookup(String)`, called from `ObjectProperty2Assembler` for `flag` properties. **C:**
  `code_index_in_array(obj_flags, code)` (`datafile.c`), as called from `parse_object_property_code` (`obj-init.c`).
  C's `obj_flags` holds `NONE`, the real flag names and `MAX`, all bare.
- **Differs:** C finds `FREE_ACT` and refuses `OF_FREE_ACT`. Java adds `OF_` when it is missing, so both return
  `OF_FREE_ACT`. `OF_OF_FREE_ACT`, wrong-case and partial names find nothing in both.
  - `type:flag code:OF_FREE_ACT`    C refuses, Java accepts
  - `type:flag code:OF_NONE` and `code:OF_MAX`    C refuses, Java accepts
  - `type:flag code:NONE` and `code:MAX`    C accepts, Java accepts
  - `type:flag code:FREE_ACT`    C accepts, Java accepts
- **Why:** the port's constants carry the prefix, and one lookup serves callers that hold the constant's name as well as
  callers that read a data file.
- **Reach:** none from shipped data. None of the 79 `code:` lines in `lib/gamedata/object_property.txt` has a prefix
  (checked 2026-11-16). Hand-edited files only. No C code looks these names up after loading: the only name-to-index
  searches of `obj_flags` are parser handlers (checked 2026-11-16).
- **Revisit:** if the data-file parsers are meant to be as strict as C about code names.
- **Accepted:** 2026-11-15, during the `ObjectFlag` port pass; written up here 2026-11-16. Pinned by
  `lookupAcceptsTheNameWithOrWithoutThePrefix` in `ObjectFlagTest`, and by `flagNoneLoadsAsIndexZero` and
  `flagMaxLoadsAsTheLastIndex` in `ObjectProperty2AssemblerTest`.

## Elements

### `ElementEnum.lookup` takes the `ELEM_` prefix as optional, where C finds only the bare name

- **Java:** `ElementEnum.lookup(String)`, called from `BlowEffect2Assembler.parseResist` for a blow effect's `resist:`
  line, and `ElementEnum.lookupNoSentinel`, called from `PlayerTimedAssembler` for a timed effect's `resist:` line.
  **C:** `proj_name_to_idx` (`project.c`), as called from `parse_eff_resist` (`mon-init.c`) and
  `parse_player_timed_resist` (`player-timed.c`).
- **Differs:** C ignores case and has no prefix, so it finds `FIRE` and `fire` and not `ELEM_FIRE`. Java adds `ELEM_`
  when it is missing, so all three find `ELEM_FIRE`. On a timed effect:
  - `resist:FIRE` and `resist:fire`    C accepts, Java accepts
  - `resist:ELEM_FIRE` and `resist:elem_fire`    C refuses, Java accepts
  - `resist:ELEM_ELEM_FIRE`    C refuses, Java refuses

  A blow effect's `resist:` line is never refused for its name in either (see the "Blow effect" section): with
  `resist:ELEM_FIRE` C stores -1 and Java stores fire.
- **Not affected:** every element name C compares exactly, with `streq`. Since 2026-12-24 these go through
  `ElementEnum.lookupStrictNoSentinel`, which finds only C's own 25 names, so `RES_fire`, `IGNORE_ELEM_FIRE`,
  `code:fire`, `code:ELEM_FIRE` and `RES_MAX` are refused in both. They are the `RES_`, `IGNORE_` and `HATES_` names of
  the object, ego, curse, object base, race and shape files, the `code:` of an element property, and the `fail:` line of
  a timed effect. This entry covered most of them until then.
- **Why:** one rule for every enum's `lookup(String)`: see the entry at the top of this file.
- **Reach:** none from shipped data, whose names have no prefix. Hand-edited files only.
- **Revisit:** if the data-file parsers are meant to be as strict as C about the two `resist:` lines too.
- **Accepted:** 2026-11-15, during the `ElementEnum` port pass; written up here 2026-11-16; narrowed 2026-12-24. Pinned by
  `aNameWithoutThePrefixFindsTheSameConstant` in `ElementEnumLookupTest` and `aPrefixInAnyCaseCountsAsAPrefix` in
  `ElementEnumLookupIgnoreCaseTest`.

## Blow effect

### Five directives carry a different name in the parse record from the keyword in the data file

- **Java:** `BlowEffect2Grammar.g4`, which names each `Directive` it builds, and `BlowEffect2Assembler`, which switches
  on that name. **C:** `init_parse_eff` (`mon-init.c`), which registers the keywords the data file uses.
- **Differs:** five of the ten directive names are not C's keywords. The other five (`name`, `power`, `eval`, `desc`,
  `resist`) are the same.
  - `lore-color-base:`    C keyword `lore-color-base`, Java directive name `base-colour`
  - `lore-color-resist:`    C keyword `lore-color-resist`, Java directive name `resist-colour`
  - `lore-color-immune:`    C keyword `lore-color-immune`, Java directive name `immune-colour`
  - `effect-type:`    C keyword `effect-type`, Java directive name `effect`
  - `lash-type:`    C keyword `lash-type`, Java directive name `lash`
- **Why:** the name is an internal label between the grammar and the assembler. The data file's own text is still the
  only thing the lexer accepts, so `lore-color-base:` loads and `base-colour:` is refused. The `colour` spelling follows
  the house Oxford spelling, and `effect` and `lash` are the shorter rule names.
- **Reach:** none from a data file; nobody outside the parser reads the name. It only shows in an
  `unknown directive` message from the assembler's `default` branch, and that branch cannot fire for a name the grammar
  built.
- **Revisit:** if a second reader of `BlowEffect2ParseRecord` is written that expects C's names, or if the
  `BlowEffect2ParseRecord` Javadoc is reworded to promise them (it currently says that five of the ten differ, and
  names which).
- **Pinned by:** `everyDirectiveKeywordGivesItsParseRecordName`, `directivesKeepFileOrderNotCanonicalOrder` and
  `realFilePoisonRecordKeepsEveryDirectiveInFileOrder` in `BlowEffect2GrammarTest`.
- **Accepted:** 2026-11-16, found when the first `BlowEffect2GrammarTest` asserted C's names.

### A `resist:` line before the record's `effect-type:` line is refused, where C crashes

- **Java:** `BlowEffect2Assembler.assemble` and `parseResist`, which handle a record's directives in file order and
  throw a `DataFileParseException` when a `resist:` line finds no effect type yet. **C:** `parse_eff_name` and
  `parse_eff_resist` (`mon-init.c`).
- **Differs:** `parse_eff_name` creates each record with `mem_zalloc`, so `effect_type` is a null pointer until an
  `effect-type:` line is read. `parse_eff_resist` compares it with `streq` at once, and `streq` is `!strcmp` (`z-util.h`),
  so a `resist:` line ahead of `effect-type:` calls `strcmp` on null and crashes. Java quotes the `resist:` line in its
  message and ends the load.
- **Agrees:** both resolve a `resist:` against the type read last before it, and each `resist:` replaces the one
  before. Type A, Resist 1, Type B, Resist 2, Resist 3 ends as type B with Resist 3 resolved under B. A `resist:` on any
  type other than `element` or `flag` is refused in both (`PARSE_ERROR_MISSING_BLOW_EFF_TYPE` in C). A directive ahead
  of the first `name:` is refused in Java, and in C it asserts, or for the three colour lines returns
  `PARSE_ERROR_MISSING_RECORD_HEADER`.
- **Why:** C cannot handle the input at all, so refusing it with a line number is the useful behaviour. Resolving
  `resist:` after the whole record instead would differ from C whenever the type changes after the last `resist:`.
- **Reach:** none from shipped data. All 16 `resist:` lines in `blow_effects.txt` follow an `effect-type:` in their own
  record (checked 2026-11-17). Hand-edited files only.
- **Revisit:** if a data file is ever shipped with `resist:` ahead of `effect-type:`, which C could not load either.
- **Pinned by:** `resistBeforeEffectTypeInTheSameRecordEndsTheLoad`,
  `aResistWithNoEffectTypeInTheMiddleRecordEndsTheWholeLoad` and `resistWithNoEffectTypeEndsTheLoad` in
  `BlowEffectReaderTest`, and `aResistNeedsAnEffectTypeAboveItInTheRecord` in `BlowEffect2AssemblerTest`, which
  pins the same refusal and its message from a hand-built record.
- **Accepted:** 2026-11-17. Marked in the `BlowEffect2Grammar.g4` header comment.

### An unknown `effect-type:` value is refused, where C stores the string

- **Java:** `BlowEffect2Assembler.parseEffect`, which resolves the value with `BlowEffectType.getFromString` and throws a
  `DataFileParseException` when nothing matches. **C:** `parse_eff_effect_type` (`mon-init.c`) and `blow_color`
  (`mon-lore.c`).
- **Differs:** `parse_eff_effect_type` stores whatever string follows `effect-type:` with no check. `blow_color` is the
  only reader, and it compares the string against `theft`, `drain`, `eat-food`, `eat-light`, `element`, `flag` and
  `all_sustains`. A string that matches none falls out of the chain and returns the base colour, so `effect-type:BOGUS`
  loads and recall shows the base colour. Java refuses it at the line, quoting the line number. The match is exact and
  case-sensitive in both, so `Element`, `FLAG` and `BET_FLAG` are unknown to each.
- **Agrees:** all seven spellings the shipped file uses resolve, and a `resist:` on a type other than `element` or
  `flag` is refused in both (`PARSE_ERROR_MISSING_BLOW_EFF_TYPE` in C).
- **Why:** `BlowEffectType` is a closed enum, so it cannot hold an arbitrary string. Refusing at load names the bad line,
  where C's only trace is a base colour in recall.
- **Reach:** none from shipped data. The 24 records of `blow_effects.txt` that have an `effect-type:` line use
  `element` (3), `flag` (13), `theft` (2), `drain`, `eat-food`, `eat-light` and `all_sustains` (checked 2026-11-17).
  Hand-edited files only.
- **Revisit:** if a modded `blow_effects.txt` ever needs an effect type C does not read, which would also need
  `blow_color` to change.
- **Pinned by:** `anUnknownEffectTypeEndsTheLoadWhereCStoresTheString` and
  `everySpellingTheRealFileUsesIsAKnownEffectType` in `BlowEffectReaderTest`.
- **Accepted:** 2026-11-17.

### An unknown `resist:` name is stored as "no resist", where C stores -1

- **Java:** `BlowEffect2Assembler.parseResist`, which stores `ObjectFlag.OF_NONE`, or `ElementEnum.ELEM_NONE` and
  `ProjectionEnum.PROJ_NONE`, when the name is not found. **C:** `parse_eff_resist` and `flag_index_by_name`
  (`mon-init.c`), and `proj_name_to_idx` (`project.c`).
- **Differs:** both C lookups return -1 for a name they do not know, and `parse_eff_resist` stores it unchecked in the
  effect's one `resist` int. So `effect-type:element` with `resist:BOGUS`, or with `resist:NONE` (the projection name
  list has no `NONE` entry), loads in C with -1 stored. So does `effect-type:flag` with `resist:BOGUS`, or with
  `resist:free_act`, since the flag match is exact. Java stores the `NONE` constants, which are the typed form of
  "nothing resists this".
- **Agrees:** `resist:NONE` under `effect-type:flag` finds index 0 in C (`obj_flags[0]` is `"NONE"`) and `OF_NONE` in
  Java. Element names match ignoring case in both, and flag names match exactly in both.
- **Why:** -1 is not a valid index into either list, and `blow_color` (`mon-lore.c`), the only reader, would use it as
  an array index or a flag number. No real data file could rely on it, so the `NONE` constants lose nothing.
- **Reach:** none from shipped data. All 13 distinct `resist:` values in `blow_effects.txt` resolve (checked
  2026-11-17). Hand-edited files only.
- **Revisit:** if a lookup that tells "no match" apart from `NONE` is ever needed.
- **Pinned by:** `anUnknownElementResistIsElemNone`, `anUnknownOrNoneElementNameStoresNoProjection`,
  `anElementResistNamedNoneStoresNoResistWhereCStoresMinusOne`, `aFlagResistMatchesExactly` and
  `anUnknownFlagAfterAnElementResistLeavesNoElementResistBehind` in `BlowEffectReaderTest`. The reach is pinned by
  `everyElementAndFlagResistInTheRealFileResolves`.
- **Accepted:** 2026-11-17.

### A `MAX` name finds C's trailing name-list entry, where the port finds no record

- **Java:** `BlowEffect2Assembler.parseLash` and `parseResist`, with `WorldRegistry.lookupProjectionByLash`. **C:**
  `parse_eff_lash_type` and `parse_eff_resist` (`mon-init.c`), and `proj_name_to_idx` with `proj_name_list`
  (`project.c`).
- **Differs:** `proj_name_list` ends with `"MAX"` ahead of its `NULL`, so `proj_name_to_idx("MAX")` returns the
  `PROJ_MAX` index, not -1. `lash-type:MAX` therefore stores `PROJ_MAX` as the lash type in C, and the missile fallback
  does not fire. `effect-type:element` with `resist:MAX` stores the `PROJ_MAX` index. Java resolves `MAX` to
  `ProjectionEnum.PROJ_MAX` too, but `projection.txt` has no `code:MAX` record, so `lookupProjectionByLash` returns null
  and the effect's lash type is null. For the resist, the projection field holds `PROJ_MAX` and the element field is
  `ELEM_NONE`, since there is no element called `MAX`.
- **Agrees:** every other name C does not know falls back to `PROJ_MISSILE` for a lash in both, `lash-type:NONE`
  included. The one exception is a `PROJ_`-prefixed name, which Java finds; see the `PROJ_` prefix entry below.
- **Why:** `MAX` is a count marker, not a projection. The index C stores is the number of projections, so it names none
  of them.
- **Reach:** none from shipped data. `blow_effects.txt` has no `lash-type:MAX` or `resist:MAX` line (checked
  2026-11-17). Hand-edited files only.
- **Revisit:** if a data file ever names `MAX`, or if a projection record for `PROJ_MAX` is ever added.
- **Pinned by:** `lashTypeMaxFindsNoProjectionRecordSoTheLashIsNull`, `lashTypeNoneIsMissileLikeAnyOtherNameCDoesNotKnow`
  and `resistMaxStoresTheProjectionMaxIndex` in `BlowEffectReaderTest`.
- **Accepted:** 2026-11-17.

### Changing `effect-type:` clears the resist the new type does not use, where C keeps the number

- **Java:** `BlowEffect2Assembler.parseEffect`, which clears the resist fields the new type does not use. **C:**
  `parse_eff_effect_type` and `parse_eff_resist` (`mon-init.c`), and `blow_color` (`mon-lore.c`).
- **Differs:** C keeps one int per effect for the resist, and `parse_eff_effect_type` only replaces the type string. An
  `effect-type:` line after a `resist:` therefore leaves the number in place, and the new type reads it in its own list.
  `effect-type:element`, `resist:FIRE`, `effect-type:flag` leaves 2, which is FIRE's place in the projection name list
  and, as an object flag, `SUST_INT`. Going from `flag` to `element` reads the flag index as a projection index. Java
  keeps a typed field per list, and the new type's field starts at `NONE`, so both swaps end with no resist. Changing
  to `drain`, `theft`, `eat-food`, `eat-light` or `all_sustains` leaves the number in C and clears it in Java, which
  shows no difference, because `blow_color` reads the number only for `element` and `flag`.
- **Agrees:** repeating the same type keeps the resist in both: `element`, `resist:FIRE`, `element` ends with FIRE, and
  likewise for `flag`. A `resist:` after the new type replaces whatever was there in both.
- **Why:** after a swap the number C ends with names an unrelated entry in the other list, so there is nothing worth
  reproducing. Leaving the old typed field in place would give a `flag` effect an element resist.
- **Reach:** none from shipped data. None of the 30 records in `blow_effects.txt` has two `effect-type:` lines, so no
  type ever follows a resist (checked 2026-11-17). Hand-edited files only.
- **Revisit:** if a data file ever changes the type partway through a record.
- **Pinned by:** `aRepeatedElementTypeKeepsTheElementResist`, `aRepeatedFlagTypeKeepsTheFlagResist`,
  `anElementToFlagSwapClearsTheElementResistWhereCReadsItsNumberAsAFlag`,
  `aFlagToElementSwapClearsTheFlagResistWhereCReadsItsNumberAsAProjection` and
  `aTypeThatTakesNoResistClearsEveryResist` in `BlowEffectReaderTest`.
- **Accepted:** 2026-11-17.

### A `PROJ_`-prefixed projection name is found, where C finds only the bare name

- **Java:** `ProjectionEnum.lookup`, which `BlowEffect2Assembler.parseLash` and `parseResist` call. **C:**
  `proj_name_to_idx` with `proj_name_list` (`project.c`), which `parse_eff_lash_type` and `parse_eff_resist`
  (`mon-init.c`) call.
- **Differs:** C's name list holds bare names (`"FIRE"`), so `proj_name_to_idx("PROJ_FIRE")` is -1. `lash-type:PROJ_FIRE`
  therefore stores `PROJ_MISSILE`, and `effect-type:element` with `resist:PROJ_FIRE` stores -1. Java puts `PROJ_` on a
  name that lacks it and takes one that already has it, so the lash is FIRE. The resist fills the projection field with
  `PROJ_FIRE` and leaves the element field at `ELEM_NONE`, because the element lookup then searches for `ELEM_PROJ_FIRE`,
  which no element has.
- **Agrees:** the match ignores case in both, and the prefix test is case-sensitive, so `proj_fire` is an unknown name
  and a lash of `PROJ_MISSILE` in both. `NONE` and `MAX` are covered by their own entries.
- **Why:** the port's constants carry the prefix, and `ProjectionEnum.lookup` was written to take either spelling, as
  `ElementEnum.lookup`, `ObjectFlag.lookup` and `ObjectModifier.lookup` do. `ProjectionEnumLookupTest` checks all 56 C
  names bare and prefixed.
- **Reach:** none from shipped data. `blow_effects.txt` has no `PROJ_` text at all (checked 2026-11-17, and identical to
  the upstream 4.2.6 file). Hand-edited files only.
- **Revisit:** if the data-file parsers are meant to be as strict as C about code names.
- **Pinned by:** `aPrefixedLashNameFindsItsProjectionWhereCFallsBackToMissile` and
  `aPrefixedElementResistFillsOnlyTheProjectionField` in `BlowEffectReaderTest`. The lookup itself is pinned in
  `ProjectionEnumLookupTest`.
- **Accepted:** 2026-11-17, during the `BlowEffect2Assembler` port pass.

### A colour followed by a colon and more text is an unknown colour, where C drops the text

- **Java:** `BlowEffect2Lexer.g4`, where `lore-color-base:`, `lore-color-resist:` and `lore-color-immune:` push into the
  free-text mode and `STRING` takes the rest of the line, read by `BlowEffect2Assembler.parseColour`. **C:**
  `parse_eff_lore_color`, `parse_eff_lore_color_resist` and `parse_eff_lore_color_immune` (`mon-init.c`), registered by
  `init_parse_eff` as `sym color`, and `parser_parse` (`parser.c`).
- **Differs:** `parser_parse` cuts a `sym` field with `strtok(sp, ":")`, and text after the last registered field is
  dropped without an error. `lore-color-base:Light Green:x` reads `Light Green` and `lore-color-base:G:x` reads `G`, so
  both are Light Green in C. Java's value is the whole rest of the line, `Light Green:x` or `G:x`, which names no colour
  and is white.
- **Agrees:** a colour with no colon is the same in both. `effect-type:`, `resist:` and `lash-type:` are `str` fields in
  C, which take the rest of the line whole, so a colon in those agrees.
- **Why:** the colour directives share the lexer's free-text rule with the `str` directives, and a colon in a colour is
  not something the data file has.
- **Reach:** none from shipped data. No `lore-color-*` line in `blow_effects.txt` has a second colon (checked
  2026-11-17). Hand-edited files only.
- **Revisit:** if a data file ever carries text after a colour.
- **Pinned by:** `aColourFollowedByAColonAndTextIsWhiteWhereCDropsTheText` in `BlowEffectReaderTest`.
- **Accepted:** 2026-11-17, during the `BlowEffect2Assembler` port pass.

### A single high-bit colour character is white, where C refuses it on a signed-`char` platform

- **Java:** `BlowEffect2Assembler.parseColour`, `MonsterSpellLevelAssembler.assemble` (extended 2026-12-19),
  and `VisualsCycleAssembler.assemble` and `VisualsFlickerAssembler.assemble` (`cycle-color:`, `flicker-color:`
  and the base colour of `flicker:` in `visuals.txt`, all extended 2026-12-23; the entry sits under Blow effect because
  that is where it was first accepted). **C:** `parse_eff_lore_color`,
  `parse_eff_lore_color_resist` and `parse_eff_lore_color_immune`, and for monster spells `parse_mon_spell_lore_color`,
  `parse_mon_spell_lore_color_resist` and `parse_mon_spell_lore_color_immune` (all `mon-init.c`),
  for visuals `visuals_parse_cycle_color`, `visuals_parse_flicker_color` and `visuals_parse_flicker` (`ui-visuals.c`),
  and `color_char_to_attr` (`z-color.c`).
- **Differs:** a colour of one character goes to `color_char_to_attr`, which hands a negative `char` straight back, and
  the handler then returns `PARSE_ERROR_INVALID_COLOR` for any negative result. A lone byte with the high bit set is
  therefore a refusal where `char` is signed, and white where it is unsigned. Java works on decoded characters, so it has
  no negative character: the single character a decoder gives for such a byte (`U+00E9` from Latin-1, `U+FFFD` from
  UTF-8) matches no colour and is white. The three visuals handlers pass on the first byte whatever the length, so they
  refuse a UTF-8 `é` (two bytes) as well. On a `flicker:` header the white is a table key, so `flicker:é:name` replaces
  the steps of white's own block if that came earlier in the file, or is replaced by it if that comes later.
- **Agrees:** an unknown ASCII character or name is white in both, and C never refuses a name, because
  `color_text_to_attr` cannot return a negative number.
- **Why:** the files that hold these colours are ASCII, and C's own answer depends on the platform, so there is no single behaviour to
  copy.
- **Reach:** none from shipped data. `blow_effects.txt` has no non-ASCII character (checked 2026-11-17), nor has
  `monster_spell.txt` (checked 2026-12-19) or `visuals.txt` (checked 2026-12-23). Hand-edited files only.
- **Revisit:** if a data file ever carries non-ASCII colour text.
- **Pinned by:** `aHighBitCharacterIsWhiteWhereCRefusesOnASignedCharPlatform` in `BlowEffect2AssemblerTest`, and
  `aHighBitColourCharacterIsWhiteWhereCRefusesOnASignedCharPlatform` in both `MonsterSpellLevelAssemblerTest` and
  `VisualsCycleAssemblerTest`, and `aHighBitStepCodeIsWhiteWhereCRefusesOnASignedCharPlatform` and
  `aHighBitBaseCodeOverwritesWhiteWhereCRefusesOnASignedCharPlatform` in `VisualsReaderTest.FlickerAssemblerUnit`.
- **Accepted:** 2026-11-17, during the `BlowEffect2Assembler` port pass. Extended to `MonsterSpellLevelAssembler` on
  2026-12-19, from the `/onceover MonsterSpellLevelAssembler.java` pass (finding 1), and to `VisualsCycleAssembler`
  and the `flicker:` and `flicker-color:` lines of `VisualsFlickerAssembler` on 2026-12-23, from the
  `/onceover VisualsCycleAssembler.java` pass (finding 2 and its follow-up).

### Building a `BlowEffect` needs the projections loaded, where C's zeroed struct needs nothing

- **Java:** the no-argument `BlowEffect` constructor, which `BlowEffect2Assembler.assemble` calls for every record, and
  `WorldRegistry.lookupProjectionByCode`. **C:** `parse_eff_name` (`mon-init.c`), which creates the record with
  `mem_zalloc`, and `struct blow_effect` (`mon-blows.h`).
- **Differs:** a record with no `lash-type:` line keeps `lash_type` 0 in C, which is the `ACID` entry of `proj_name_list`
  (`project.c`) and the first record of `projection.txt`. Java stores a `Projection` object rather than an index, so the
  constructor looks up the ACID record to hold the same default. If the projections are not loaded,
  `lookupProjectionByCode` throws an `IllegalStateException`, and that surfaces before the assembler has read a single
  directive. C stores only the index, so it has no such dependency.
- **Agrees:** a record with no `lash-type:` ends with the ACID lash in both, which is what `effect-handler-attack.c` and
  `mon-spell.c` read through `blow[0].effect`. A `lash-type:` line replaces the default in both.
- **Why:** the default has to be the ACID projection to match C, and the projections are Java objects held by
  `WorldRegistry`, so the lookup is the only way to build one. The projections load ahead of the blow effects in
  `GameConstants`, so the load order holds.
- **Reach:** none from the game's own load order. Only a test, or a caller, that builds blow effects with the projection
  table empty reaches it.
- **Revisit:** if blow effects are ever loaded before projections, or built where `WorldRegistry` is not set up.
- **Pinned by:** `aRecordBeforeTheProjectionsAreLoadedIsAnIllegalState` in `BlowEffect2AssemblerTest`, and
  `recordWithNoEffectTypeKeepsNullTypeAndEmptyResists` and `everyLashTypeInTheRealFileResolvesToAProjection` in
  `BlowEffectReaderTest`.
- **Accepted:** 2026-11-18, during the `BlowEffect` port pass.

## UI entry

### A record that repeats the previous record's name is not merged into it, where C carries on editing the same embryo

- **Java:** `UIEntryAssembler.assemble` and `parseEachEntry`, which build one entry per record. **C:**
  `parse_entry_name` and `parse_entry_parameter` (`ui-entry.c`).
- **Differs:** when a `name:` line equals the name of the embryo still open, `parse_entry_name` returns at once. It does
  not hatch the embryo or reset `param_index`, `psource_index` or `last_category_index`, so the second record's lines
  keep editing the first. If that embryo is new, a `parameter:` line is still allowed, and a second `parameter:` line
  simply overwrites the first. Java resolves each record on its own. If the first record had no parameter, its entry is
  already in the list, so a `parameter:` line on the second record ends the load as a pre-existing name, and any other
  line goes down the override path. If the first record had a parameter, only the `name<X>` entries exist, so the second
  record creates a separate entry under the bare name; a second `parameter:` line ends the load in the override path as a
  duplicate of a parameterized entry.
- **Agrees:** when the first embryo was an existing entry (`exists` is true), C refuses a `parameter:` line on the second
  record, and so does Java. A repeated name that is not adjacent is an ordinary override in both.
- **Why:** merging needs both records before the first is hatched, which does not fit the one-record-at-a-time loop. The
  parse record also loses where each `priority:` line sat among the categories, which the merge would need.
  The `#` header of `ui_entry.txt` says nothing about a repeated name; C's handling is described only by a comment in
  `parse_entry_name`.
- **Reach:** none from shipped data. Neither `ui_entry.txt` nor `ui_entry_base.txt` has two adjacent `name:` lines with
  the same name (checked 2026-11-01). Hand-edited files only.
- **Revisit:** if a modded `ui_entry.txt` ever repeats an adjacent name, or once the parse record keeps the `priority:`
  lines in order with their categories, which makes the merge cheap.
- **Accepted:** 2026-11-02. Marked in the `assemble` Javadoc.
  Pinned in `UIEntryAssemblerTest` by
  `aParameterLineOnARepeatedNameEndsTheLoadHereWhereCAcceptsItOnANewEmbryo`,
  `aRepeatedNameAfterAParameterisedRecordMakesASeparateBareEntryHereWhereCEditsTheSameEmbryo` and
  `aSecondParameterLineOnARepeatedNameEndsTheLoadHereWhereCOverwritesTheFirst`; the case where Java agrees with C is
  pinned by `aParameterLineOnARepeatedNameOfAnEntryFromAnEarlierFileIsFatalAsInC`.

### A new record with no combiner fails the load at once, where C fails it when the record is hatched

- **Java:** `UIEntryAssembler.assemble` and `parseEachEntry`, which throw a `DataFileParseException` for the record as
  soon as the create path reports no combiner. **C:** `hatch_embryo`, `parse_entry_name` and `hatch_last_embryo`
  (`ui-entry.c`).
- **Differs:** C checks `combiner_index == 0` first thing in `hatch_embryo`, before any fan-out value is made, but
  `hatch_embryo` only runs once the whole record has been read. That is when the next `name:` line arrives
  (`parse_entry_name` returns `PARSE_ERROR_INVALID_VALUE`, so the error is reported against the next record's line) or
  at end of file (`hatch_last_embryo` returns 1, with no line at all). Java throws while handling the record itself and
  quotes that record's own line. For a `parameter:` record Java fails on the first fan-out value, where C fails the
  record once.
- **Agrees:** both refuse the record, and the load ends. A record that edits an existing entry needs no combiner in
  either.
- **Why:** Java resolves each record on its own, so there is no later point at which to run the check. The Java message
  names the offending record, which C's does not.
- **Reach:** none from shipped data. Every new record in `ui_entry.txt` and `ui_entry_base.txt` has a `combine:` line or
  a `template:` line, and C's `parse_entry_template` copies the template's combiner (checked 2026-11-02). Hand-edited
  files only, and then only the line number in the message differs.
- **Revisit:** if the load is ever made to continue past a bad record, since the reported line and the number of
  messages would then matter.
- **Accepted:** 2026-11-02. Marked in the `assemble` Javadoc. Pinned in `UIEntryAssemblerTest` by
  `aRecordWithNoCombinerIsReportedOnItsOwnLineHereWhereCReportsTheNextName`.

### A category added to an existing entry gets a different interim priority, which the finishing pass overwrites

- **Java:** `UIEntryAssembler.parseEachEntry`, override path, where a record adds a category the existing entry doesn't
  have. **C:** `parse_entry_category` and `finish_parse_ui_entry` (`ui-entry.c`).
- **Differs:** C gives the new category the entry's `default_priority` as it stands when that `category:` line is read,
  with `priority_set = false`, so the value depends on whether a `priority:` line came before it. Java gives it
  `existing.getDefaultPriority()` when the record has no priority text and `0` otherwise, with `prioritySet=false`. The
  two values can differ.
- **Agrees:** the final value. Both leave the category unset, and `finish_parse_ui_entry` in C and `finalPass` in
  `UIDataLoader` then replace it with the entry's final default priority. Nothing reads the interim value in between,
  including a later template copy, which carries `prioritySet=false` too.
- **Why:** the interim value has no effect on the loaded data, and matching it needs the parse record to keep each
  `priority:` line in order with its categories.
- **Reach:** none, from shipped or hand-edited data. The difference is never visible after the load.
- **Revisit:** if anything ever reads a category's priority before the finishing pass, or when the parse record
  is changed to keep its directives in order.
- **Accepted:** 2026-11-02.

### The order of `template:`, `renderer:`, `combine:`, `flags:` and `priority:` lines in a record is not kept, where C applies them in file order

- **Java:** `UIEntryAssembler.parseEachEntry`, both paths, which apply the template first and the record's own values
  after it. **C:** `parse_entry_template`, `parse_entry_renderer`, `parse_entry_combine`, `parse_entry_flags` and
  `parse_entry_priority` (`ui-entry.c`).
- **Differs:** `parse_entry_template` overwrites `renderer_index`, `combiner_index`, `default_priority` and `flags` at
  the moment the `template:` line is read, so a `renderer:`, `combine:` or numeric `priority:` line written before it is
  lost, and a `flags:` line written before it is replaced. The assembler receives the record with the order gone, so
  it always applies the template first and the record's own renderer, combiner, priority and flags win or add to it.
- **In a real file:** the assembler never sees such a record. `UIEntryGrammar.g4` wants `template:` before the other
  lines, so one written after them is a syntax error that ends the load. That is parked, not accepted: see the
  `UIEntryGrammar.g4` line in `docs/Parked.md`. This entry covers the assembler alone, and applies once the grammar
  takes the lines in any order.
- **Agrees:** when `template:` is the first of those lines, which is the only order shipped data uses. The result is
  then the same in both.
- **Why:** the parse record holds each directive as one field, not as a list in file order. Keeping the order means
  reshaping the record.
- **Reach:** none from shipped data. All 32 records in `ui_entry.txt` that have a `template:` line write it first
  (checked 2026-11-02). Hand-edited files only.
- **Revisit:** when the parse record is changed to keep its directives in order.
- **Accepted:** 2026-11-02. Pinned in `UIEntryAssemblerTest` by
  `aRecordsOwnRendererBeatsItsTemplateWhateverTheLineOrderHereWhereCTakesTheLastLine`.
- **Corrected:** 2027-01-01, for the syntax error; the entry had read as if Java loads the record.

### Only `label`, `label2` and `label5` are read, where C accepts `label1` to `label10`

- **Java:** `UIEntryGrammar.g4` (the `label`, `label5` and `label2` rules), `UIEntryParseRecord` (three separate label
  fields) and `UIEntryAssembler.assemble` and `registerLabel`. **C:** `init_parse_ui_entry` and
  `parse_entry_shortened_label` (`ui-entry.c`).
- **Differs:** C registers a `label<N>` line for every N from 1 to `MAX_SHORTENED` (10), in any order, and cuts each to
  N characters. Java's grammar takes `label`, `label5` and `label2` once each, in that fixed order, so the parse
  record has no place for `label1`, `label3`, `label4` or `label6` to `label10`. The entry itself holds ten slots.
- **Agrees:** `label`, `label2` and `label5` in that order, which is every shortened label shipped data uses. The
  finishing pass (`UIDataLoader.fillOutShortened`) fills the other slots from the nearest longer set slot or the full
  label, as `fill_out_shortened` does.
- **Why:** widening it means ten grammar rules, a parse record that holds a list or map of labels, and a change to the
  `UIEntry` constructor, for no loaded record. The parse record is due a reshape for the line order anyway,
  so one change can cover both. The grammar header already notes the gap (no `label3`).
- **Reach:** none from shipped data. `ui_entry.txt` uses only `label`, `label2` and `label5` (checked 2026-11-02).
  Hand-edited files only.
- **Revisit:** if a modded `ui_entry.txt` uses `label1` or `label3` to `label10`, or when the parse record is reshaped
  for the line-order issues.
- **Accepted:** 2026-11-02. Pinned in `UIEntryGrammarTest` by
  `aLabelNumberOtherThanTwoOrFiveIsASyntaxErrorHereWhereCReadsOneToTen`.

### A `priority:` of `-2147483648` or below loads as `-2147483647`, where C clamps it to `INT_MIN`

- **Java:** `UIEntryAssembler.assemble`, which strips the sign, reads the digits with `ParseUtils.parseIntString` and
  then multiplies by the sign. **C:** `parse_entry_priority` (`ui-entry.c`).
- **Differs:** C reads the whole text with `strtol` in base 10 and clamps the signed result, so `-2147483648` and
  anything below it give `INT_MIN`. Java clamps the unsigned digits to `INT_MAX` first and negates after, so the same
  text gives `-INT_MAX`, one above `INT_MIN`.
- **Agrees:** every value from `-2147483647` to `INT_MAX`, the clamp of anything above `INT_MAX`, and the refusal of
  text that is not a sign and digits (`5x`, `0x10`, `+-5`, `-`).
- **Why:** the digits are read by the shared `ParseUtils.parseIntString`, which clamps before any sign is applied. It
  is the same shape as the `bindui` limit in `PlayerPropertyAssembler`.
- **Reach:** none from shipped data. The lowest priority in `ui_entry.txt` is `-12` (checked 2026-11-02). Hand-edited
  files only, and a priority that low has no visible effect beyond ordering.
- **Revisit:** if `ParseUtils` is changed to clamp after the sign, since the assembler then needs no workaround.
- **Accepted:** 2026-11-02.

## Summon

### An unresolved `fallback:` keeps the record with a `null` fallback, where C fails in `strcmp`

- **Java:** `SummonAssembler.assemble`, second pass. **C:** `finish_parse_summon` and `summon_name_to_idx`
  (`mon-summon.c`).
- **Differs:** `finish_parse_summon` adds 1 to `summon_max` before it links the fallbacks, so `summons` ends in a blank
  slot whose `name` is NULL. `summon_name_to_idx` guards its argument (`name &&`) but not that field, so a non-NULL
  fallback name that matches no real summon reaches `strcmp(name, NULL)`: undefined behaviour, in practice a crash.
  Java keeps the summon, leaves its fallback `null` and reports nothing.
- **Agrees:** a fallback that names a summon (earlier, later, itself, or the first of two with the same name), exact
  and case-sensitive, and a summon with no `fallback:` line, which C passes as NULL and so reads as -1.
- **Why:** a defined result is better than C's undefined one, and an earlier note that C stores -1 silently was wrong.
- **Reach:** none from shipped data. Both `fallback:` lines in `summon.txt` name `HI_UNDEAD`.
- **Revisit:** if a modded `summon.txt` names a fallback that does not exist and a load error is wanted instead.
- **Accepted:** 2026-11-07. Marked in the `SummonAssembler` Javadoc.

## Brands and slays merge

### An exact multiplier tie keeps the item's own brand or slay, where C keeps the higher table index

- **Java:** `ObjectUtils.copyBrands` and `ObjectUtils.copySlays`. **C:** `copy_brands` and `copy_slays`
  (`obj-slays.c`).
- **Differs:** C ORs the source's flag array into the destination's, then compares every pair of set indices with
  `j < i` that share a name (brands) or kill the same monsters (slays). It clears `i` when `i` has the lower multiplier
  and otherwise clears `j`, so on an exact tie the higher index survives. Java scans the item's brands or slays for a
  match to each source entry and replaces the item's only when the source's multiplier is strictly higher, so on a tie
  the item's own survives. Java never reads a registry index here, and compares each source entry only against the
  item's, not every pair in the merged set.
- **Agrees:** every case where the two multipliers differ, which is every pair in `brand.txt` and `slay.txt`.
- **Why:** a tie needs two entries with the same name (or monsters) and the same multiplier, and the shipped data has
  none. `BrandSlayNoTieDataTest` fails if one is added.
- **Reach:** none from shipped data. A modded `brand.txt` or `slay.txt` with such a pair only.
- **Revisit:** if `BrandSlayNoTieDataTest` ever fails. The fix is a comparison of positions in
  `ObjectRegistry.getBrands()` or `getSlays()` inside the two methods, not an order on the sets.
- **Pinned by:** `tieKeepsDestsBrandHereWhereCKeepsTheHigherIndex` in `ObjectUtilsCopyBrandsTest` and
  `tieKeepsDestsSlayHereWhereCKeepsTheHigherIndex` in `ObjectUtilsCopySlaysTest`.
- **Accepted:** 2026-11-08. Marked in the `copyBrands` and `copySlays` Javadoc.

## Game constants

### A blank before a minus on an O-combat chance or dice wraps by `INT_MAX`, where C wraps to unsigned

- **Java:** `GameConstantsAssembler.oMeleeCriticalLevel` and `oRangedCriticalLevel`, through `wrapUint`, with
  `ParseUtils.minusFound` on the raw field. **C:** `parse_constants_o_melee_critical_level` and
  `parse_constants_o_ranged_critical_level` (`init.c`), reading `uint chance uint dice` through the `PARSE_T_UINT`
  branch of `parser_parse` (`parser.c`) into the `unsigned int` fields of `struct o_critical_level` (`init.h`).
- **Differs:** C refuses a `uint` field only when its first character is `-`. A blank or tab in front of the minus gets
  past that test, and `strtoul` skips the blank and wraps the negative to an unsigned value. Java has no unsigned
  `int`, so it reads the signed value and, if it is negative, adds `Integer.MAX_VALUE`. The C values were checked by
  compiling C's `uint` read on 2026-12-18.
  - `o-melee-critical-level: -5:1:HIT_GOOD`    C loads chance 4294967291, Java loads 2147483642
  - `o-ranged-critical-level:1: -5:HIT_GOOD`    C loads dice 4294967291, Java loads 2147483642
  - `o-melee-critical-level:\t-5:1:HIT_GOOD` (a tab)    C loads chance 4294967291, Java loads 2147483642
  - `o-melee-critical-level: -1:1:HIT_GOOD`    C loads chance 4294967295, Java loads 2147483646
  - `o-melee-critical-level: -2147483647:1:HIT_GOOD`    C loads chance 2147483649, Java refuses (wraps to 0)
  - `o-melee-critical-level: -99999999999:1:HIT_GOOD`    C loads chance 3079215105, Java refuses (clamps to
    `Integer.MIN_VALUE`, wraps to -1)
- **Agrees:** a leading minus with no blank is refused by both, `-0` included (`-5:1`, `1:-0`), and the Java message
  names the line. ` -0` reads as 0 in both: a chance of 0 is refused, a dice of 0 loads.
- **Why:** ruled by Rowan on 2026-12-18. The wrapped value only has to be large. A chance is "one in chance", so 1 in
  2147483642 and 1 in 4294967291 both mean never in play, and storing C's exact value would mean widening the two
  record types to `long`. The two refused edges are the price of wrapping by `INT_MAX` rather than by 2^32, and were
  accepted with it. The two refusals come from the builder (`addOMeleeCriticalLevelData`, `addORangedCriticalLevel`),
  so their message names neither the line nor the file.
- **Related:** a number above the `int` range with no minus is clamped, not wrapped (`4294967291` loads as
  2147483647). That is the ParseUtils entry "An integer too big for its C type is clamped, where C wraps it", which
  covers this field already, and is pinned there.
- **Reach:** none from shipped data. Every O-combat chance and dice in `lib/gamedata/constants.txt` is a small
  positive number with no blank in front. It takes a hand-edited file.
- **Revisit:** if the O-combat records are ever widened to `long`, or if the builder's checks move into the assembler
  so that the two edge refusals can name the line. The pin then goes red, which is the prompt to update this entry.
- **Pinned by:** `aBlankBeforeAMinusOnAnOCombatFieldAddsIntMaxHereWhereCWrapsToUnsigned` in
  `GameConstantsReaderTest`, for both directives.
- **Accepted:** 2026-12-18, during the `GameConstantsAssembler.java` onceover (Finding 1).

## Numbers in every data file

These four entries cover every game data file and its lexer, not one (the fourth is one file's case of the third's shape). They are about the text of a number field, which
C reads with `strtol` or `strtoul` and the lexers read with a token rule, and about the `:` that separates fields.

### A blank between a directive's colon and its number is a lexer error, where C skips it

- **Java:** every numeric token rule in the lexers under `parser/grammars` (the `INTEGER`, `INT` and `UINT` families,
  and `PIT_INTEGER`). None has a rule for a leading blank. **C:** `parser_parse` (`parser.c`), which cuts an `int` or
  `uint` field at the next `:` with `strtok` and then calls `strtol` or `strtoul` in base 0. Both skip leading white
  space.
- **Differs:** `room: 3`, `hit: 50`, `power-cutoff: 10` and the like are 3, 50 and 10 in C. In Java the blank has no
  rule, so the lexer reports a token recognition error and the file loads as nothing.
- **Why:** the lexers are deliberately strict about what may follow a keyword's colon, and a blank there is a typing
  slip in a hand-edited file, not something the shipped files do.
- **Reach:** none from shipped data. A search of `lib/gamedata` on 2026-11-12 found no numeric directive with a blank
  after its colon (text keys such as `desc:` and `name:` excluded, as is the unused `old_class.txt`). It takes a modded
  file. The `Projection` entry for `denominator:` is this deviation seen from one file.
- **Checked:** the rule bodies of the `INTEGER`, `INT` and `UINT` families listed by name. The numeric tokens defined
  through a fragment (`INT_FRAGMENT`, `INTEGER_FRAGMENT`, `SIMPLE_DICE_STRING`) were not read one by one.
- **Revisit:** if a numeric rule is ever given a leading-blank allowance. Then add one for every lexer, not one file.
- **Pinned by:** `aBlankBeforeANumberIsAHardErrorWhereCSkipsIt` in `PitReaderTest`, for the four `UINT`-family rules
  and `PIT_INTEGER`; and `aLeadingBlankOrAnExtraColonFieldInAnIntegerIsAHardErrorWhereCAcceptsIt` in
  `ProjectionReaderTest`, for `ProjectionLexer.g4`'s `INTEGER` (its `" 1"` case). The `Projection` pin named in that
  entry covers `denominator:`.
- **Accepted:** 2026-11-12, raised while checking the `UINT` and `PIT_INTEGER` rules of `PitLexer.g4`.

### Text after a number, or an extra `:` field, is an error, where C ignores it

- **Java:** the numeric token rules, and in the three lexers whose number has a `UINT` tail (`PitLexer.g4`,
  `PainLexer.g4`, `MonsterSpellLexer.g4`) the `:` that ends that tail. `BlowMethodLexer.g4` is no longer one of them:
  since 2026-12-11 its flag value (`BOOL_INT`, in the `BOOL` mode) takes the rest of the line, `:` included, and agrees
  with C on both shapes below. **C:** `parser_parse`
  (`parser.c`). It cuts each `int` or `uint` field at a `:`, `strtol` and `strtoul` stop at the first character they
  cannot use, and once the last registered field is read, anything left on the line is dropped without an error.
- **Differs:** two shapes.
  - **Text on the number itself:** `5xyz` is 5 in C. The three `UINT` rules take the whole field up to a `:` or the end
    of the line, and `BlowMethodLexer.g4`'s `BOOL_INT` the whole line, so they agree, as does `ProjectionLexer.g4`'s `INTEGER` (2026-11-12). A rule with no tail (`PIT_INTEGER`, and any `'-'? ('0'..'9')+` rule that remains) leaves the
    `xyz` to the next rule, which has none for it, and the load stops.
  - **A `:` after the last field:** `room:3:x`, `obj-rarity:5:x` and `alloc:1:2:3` read as 3, 5 and 1 and 2 in C. In
    Java the tail stops at the `:`, which has no rule in that mode (or, after `alloc:`, is read as one more field), so
    the load stops.
- **Why:** shipped files never write either, and a lexer that swallowed the rest of the line would hide a typo in a
  field that a modder meant to be read.
- **Reach:** none from shipped data. `pit.txt`'s 115 numeric lines are plain digits, and no numeric directive in
  `lib/gamedata` has letters after its number. A trailing blank or tab after a number, which shipped files do have
  (`numerator:1  ` in `projection.txt`, `armor:0:0 ` in `artifact.txt`), is not part of this entry: C reads
  it, and a Java reader that refused it would fail on shipped data, which is a bug, not a deviation.
- **Revisit:** if a modded file is ever expected to carry stray text after a number. Then the tail rule and the `:`
  handling change together, in every lexer that has one.
- **Pinned by:** `aTailOnAUintLoadsAsCDoesButOneOnInnateFreqIsAHardError` and `anExtraColonFieldIsAHardErrorWhereCIgnoresIt`
  in `PitReaderTest`, and the `"1:2"` case of `aLeadingBlankOrAnExtraColonFieldInAnIntegerIsAHardErrorWhereCAcceptsIt`
  in `ProjectionReaderTest`. `ProjectionLexer.g4`'s `INTEGER` now takes a tail, so it agrees with C on text within a
  field (`1abc` is 1), pinned by `aPlusSignHexPrefixOrTrailingTextOnAUintLoadsAsCDoes`; only the `:` is left of it here.
  `aTrailingBlankAfterANumberLoadsAsInC` in `PitReaderTest` pins the boundary: a trailing
  blank is not part of the deviation. MonsterSpell is pinned (2026-11-12) by `aBlankBeforeAHitOrAColonFieldAfterItIsRefusedWhereCAcceptsIt`,
  `aPowerCutoffWithNoDigitIsRefusedAsInC`, `anEffectYxWithABadOrMissingFieldIsRefusedAsInC` and
  `anEffectRadiusWithNoDigitOrAnExtraFieldIsRefused` in `MonsterSpellReaderTest`, with
  `aTrailingBlankAfterAHitLoadsAsInC` as its boundary. `PainLexer.g4`'s `UINT` is not pinned. BlowMethod
  agrees with C on both shapes (`5xyz` is 5, `1:x` is 1, `0:5` is 0), pinned by
  `textOrAnExtraColonFieldAfterAFlagIsIgnoredAsInC` in `BlowMethodReaderTest` (2026-12-11). Added 2026-11-24, for the same two shapes in other files: `aFieldAfterTheValueIsRefusedHereWhereCIgnoresIt`
  (`level:99:7`) in `QuestReaderTest`, and `textAfterThePriorityNumberIsAHardErrorHereWhereCIgnoresIt` (`priority:3x`) and
  `aSecondFieldAfterTheDiggingNumberIsAHardErrorHereWhereCIgnoresIt` (`digging:2:junk`) in `TerrainReaderTest`. The same
  `:` after a last field that is a `sym`, not a number (`resist-flag:RAND_50:x` in `terrain.txt`, the down name of a
  `level:` line in `world.txt`), is not part of this entry: both are fixed to read as C reads them.
- **Accepted:** 2026-11-12, raised while checking the `UINT` and `PIT_INTEGER` rules of `PitLexer.g4`.

### An empty `:` field on an effect line, before the sub-type, is an error, where C skips it

- **Java:** the `effect` rule of `EffectBlock.g4`, which takes the effect's name and then an optional `SUBTYPE`, radius
  and other number. **C:** `parser_parse` (`parser.c`). It cuts each `sym`, `int` and `uint` field with
  `strtok(sp, ":")`, and `strtok` skips empty tokens, so two `:` in a row produce no field between them.
- **Differs:** in C `effect:BOLT::ARROW:5` is sub-type ARROW and radius 5. In Java it is a syntax error and the load
  stops. A field that is not optional is refused by both (`effect-yx:1:` is a missing field in C).
- **Not part of this entry since 2026-11-19:** the other five empty fields this entry used to list now load with C's
  values: `effect:BOLT:ARROW:5:` (radius 5), `effect:BOLT:ARROW:` and `effect:BOLT:` (nothing after the colon),
  `effect:BOLT:ARROW:5::3` (radius 5, other 3) and `effect:BOLT:ARROW::3` (radius 3). Pinned by
  `anEmptyColonFieldOnAnEffectLineLoadsAsInC` in `MonsterSpellReaderTest`. Entry corrected 2026-12-28.
- **Why:** an empty field is a typing slip in a hand-edited file.
- **Reach:** none from shipped data. A search of `lib/gamedata` on 2026-11-12 found no `effect:` line with a trailing or
  doubled `:`. Checked through the monster spell reader only; the other files that use `EffectBlock.g4` share the rule
  but were not run.
- **Revisit:** if a modded file is ever expected to carry an empty field. Then the `effect` rule changes once, for
  every file that imports `EffectBlock.g4`.
- **Pinned by:** `anEmptyColonFieldOnAnEffectLineIsRefusedWhereCSkipsIt` in `MonsterSpellReaderTest`.
- **Accepted:** 2026-11-12, raised while checking `EFFECT_INTEGER` and `HIT_UINT` in `MonsterSpellLexer.g4`.

### An empty `:` field before a blow-method flag's number is an error, where C skips it

- **Java:** the `BOOL` mode of `BlowMethodLexer.g4`, entered after `cut:`, `stun:`, `miss:` and `phys:`. Its value
  rule, `BOOL_INT`, must start with a sign, a `0x` or a digit, and nothing in the mode matches a `:` there. **C:**
  `parser_parse` (`parser.c`), which reads a `uint` field with `strtok(sp, ":")`. `strtok` skips a run of delimiters,
  so a doubled `:` before the number produces no empty field.
- **Differs:**
  - `cut::5`    C loads it as true, Java refuses (token recognition error, the file loads as nothing)
  - `stun::0`    C loads it as false, Java refuses
  - `cut:5`    C loads it as true, Java loads it as true
- **Why:** an empty field is a typing slip in a hand-edited file. It is the same shape as the effect-line entry above,
  decided the same way.
- **Reach:** none from shipped data. Every flag line in `blow_methods.txt` is a single digit straight after the colon.
- **Revisit:** if the effect-line entry above is ever reversed. The two should change together.
- **Pinned by:** `anEmptyColonFieldBeforeAFlagValueIsRefusedHereWhereCSkipsIt` in `BlowMethodReaderTest`, for all four
  flags.
- **Accepted:** 2026-12-11, raised as Finding 9 of the `/onceover BlowMethodReader.java` report, after the flag
  values moved into the `BOOL` mode.

## Load order in every data file

This entry covers every data file reader, not one: it is about when the syntax check runs relative to the value checks.

### A syntax error later in a file is reported ahead of a refused value earlier in it, where C reports the earlier line

- **Java:** `GrammarDriver.run` (`channel/parser/`), and so every reader that calls it, plus `GameConstantsReader`,
  which runs the same two steps itself. The grammar reads the whole file first, and then
  `ParseErrors.throwIfAny()` throws on any syntax or lexer error; only a clean file reaches the assembler, which then
  checks the values. **C:** `parse_file` (`datafile.c`), which reads one line, hands it to `parser_parse` and the
  directive's handler, and stops at the first line that fails, whether the fault is in the line's shape or its value.
- **Differs:** with two faults in a file, a refused value above a syntax error, C names the value's line and Java names
  the syntax error's line. Worked example, from `blow_effects.txt`:
  - `name:A` / `effect-type:theft` / `resist:POIS` / blank / `bogus:1`    C reports line 3 (`resist:` on a type that
    is neither `element` nor `flag`), Java reports line 5 (`bogus:` is no directive)
  - The same file with `bogus:1` removed    C reports line 3, Java reports line 3
  - The same file with `bogus:1` moved above `name:A`    C reports line 1, Java reports line 1
- **Same either way:** the load stops, and nothing from the file is kept. Only the line named in the message differs.
- **Not this entry:** the order of faults inside one `activation.txt` record, where the effect directives are assembled
  after the rest ("A block with a bad effect and a bad number reports the number first", under "Activation"). That one
  is about the assembler's own order; this one is about the grammar running before any assembler.
- **Why:** parsing the whole file before assembling is what lets one `GrammarDriver` serve every list-shaped reader, and
  changing it would mean assembling inside the grammar's actions for every file. The difference is only in which of two
  faults a modder is told about first; fixing the first and reloading shows the second.
- **Reach:** none from shipped data, which loads cleanly. It takes a hand-edited file with at least two faults, a value
  fault above a syntax fault.
- **Revisit:** if the error messages are ever expected to match C's line for line, for example in a modding guide.
- **Pinned by:** `aSyntaxErrorBeyondARefusedRecordIsTheOneReported` in `BlowEffectReaderBoundaryTest`, for one reader;
  the driver is shared, so the other readers are not pinned one by one. `GameConstantsReader` runs the two steps
  itself, not through the driver, so it has its own pin: `aGrammarErrorStopsTheLoadBeforeTheAssemblerRuns` in
  `GameConstantsReaderTest` (`nonsense:foo:1` then `LEVEL-MAX:monsters:1`: C reports line 1, Java reports line 2).
- **Accepted:** 2026-12-11, raised as Finding 1 of the `/onceover BlowEffectReader.java` report.

## Line length in every data file

This entry covers every data file reader, not one: it is about how the file is read, before any grammar rule applies.

### A line over 1023 bytes is read whole, where C cuts it and reads the rest as a new line

- **Java:** `GrammarDriver.run` (`channel/parser/`), and so every reader that calls it, plus `GameConstantsReader`,
  which opens the file the same way. `CharStreams.fromFileName` reads the whole file, with no limit on a line.
  **C:** `parse_file` (`datafile.c`), whose `buf` is 1024 bytes, and `file_getl` (`z-file.c`), which returns after 1023
  bytes and leaves the rest of the line for the next call.
- **Differs:** C hands the tail to `parser_parse` as a line of its own. It is normally no directive, so the load stops
  with `PARSE_ERROR_UNDEFINED_DIRECTIVE`; Java loads the line. Worked example, from `hints.txt`:
  - `H:` and 1020 letters (1022 bytes)    C accepts, Java accepts
  - `H:` and 1021 letters (1023 bytes)    C accepts, Java accepts, but C reads an empty line after it, so every later
    line number in the file is one higher in C
  - `H:` and 1022 letters (1024 bytes)    C refuses, Java accepts
- **Also differs:** a tail that is blank or starts with `#` is skipped by `parser_parse`, so C loads the line cut to
  1023 bytes and Java loads all of it.
- **Reach:** none from shipped data, whose longest line is 145 bytes (`activation.txt`, checked 2026-12-27).
  Hand-edited files only.
- **Why:** the limit is the size of C's buffer, not a rule of the file format.
- **Revisit:** if a data file ever has to be refused by Java wherever C refuses it, for example to check a mod against
  the original game.
- **Pinned by:** `aLineOver1023BytesIsReadWholeHereWhereCSplitsIt` in `GrammarDriverTest`; the driver is shared, so the
  readers are not pinned one by one.
- **Accepted:** 2026-12-27, raised as Finding 1 of the `/onceover GrammarDriver.java` report.

## Encoding of every data file

This entry covers every data file reader, not one: it is about how the file is read, before any grammar rule applies.

### A byte that is not valid UTF-8 is read as `U+FFFD`, where C keeps the byte

- **Java:** `GrammarDriver.run` (`channel/parser/`), and so every reader that calls it, plus `GameConstantsReader`,
  which opens the file the same way. `CharStreams.fromFileName` decodes the file as UTF-8 and puts `U+FFFD` in place of
  anything that does not decode. **C:** `parse_file` (`datafile.c`) and `file_getl` (`z-file.c`), which copy each byte
  into the line unchanged.
- **Differs:** only for a file that is not saved as UTF-8. Worked example, from `hints.txt`:
  - `H:café` saved as UTF-8    C keeps `café`, Java keeps `café`
  - `H:café` saved as Latin-1    C keeps the byte `E9` after `caf`, Java keeps `caf` and `U+FFFD`
- **Reach:** none from shipped data, which is all valid UTF-8 (checked 2026-12-28). Hand-edited files only.
- **Why:** data files are read as UTF-8. A Java `String` cannot carry a byte of unknown encoding, and reading every file
  as Latin-1 to keep it would garble the UTF-8 files.
- **Revisit:** if mods saved in another encoding ever have to load.
- **Pinned by:** `aByteThatIsNotUtf8BecomesTheReplacementCharacterHereWhereCKeepsIt` and
  `aUtf8FileKeepsItsAccentedLetters` in `GrammarDriverTest`; the driver is shared, so the readers are not pinned one by
  one, and `GameConstantsReader`, which does not use the driver, is not pinned.
- **Accepted:** 2026-12-28, raised by the `/port GrammarDriver.java` report.

## Body

### A colon in a slot name is kept with the text after it, where C cuts the name at the colon

- **Java:** `BodyLexer.g4` (`COLON` switches to `FREE_TEXT_MODE`, whose `STRING` takes the rest of the line), read
  through `BodyReader`. **C:** `parse_body_slot` (`init.c`), registered as `slot sym slot sym name`, and `parser_parse`
  (`parser.c`).
- **Differs:** C cuts a `sym` field at the next `:` with `strtok` and ignores text after the last field. Java keeps the
  whole rest of the line as the slot name.
  - `slot:RING:on the left: hand`    C names it `on the left`, Java names it `on the left: hand`
- The body name is a `str` in C (`body str name`), which takes the rest of the line, so C and Java agree on a colon
  there.
- **Why:** a slot name is display text, and shipped `body.txt` has no colon in one.
- **Reach:** none from shipped data. A modded `body.txt` only, and the result is a longer label, not a lost slot.
- **Revisit:** if a modded file is found that relies on the cut.
- **Accepted:** 2026-12-11, from the `/onceover BodyReader.java` report (Finding 3). Marked in the `BodyReader` class
  Javadoc. Pinned by `BodyReaderTest.aColonInASlotNameIsKeptHereWhereCCutsTheNameThere`.

## Names

### A section written twice gives two records from the reader, where C keeps one list

- **Java:** `NamesReader` (through `NamesGrammar.g4` and `NamesAssembler.assemble`), read back through
  `MiscRegistry.getNames`. **C:** `parse_names_section`, `parse_names_word` and `finish_parse_names` (`init.c`).
- **Differs:** C keeps one word list per section number, so a second `section:1` adds its words to the first. Java makes
  one `Name` per `section:` line, so `section:1`, `section:2`, `section:1` is three records. `MiscRegistry.setNames`
  appends the words of every record into one list per `RandnameType`, so `getNameSection` gives the joined list, as C does.
  `setNames` also stores the records as it received them, so `getByGroupThenNameKeySet` shows the split.
- **Why:** the joined list is where the words are used. `getByGroupThenNameKeySet` is documented as the unprocessed form and has no C
  counterpart. Its only callers are two tests, `MiscDataLoaderNamesTest` and `MiscRegistryNameSectionsTest`, and nothing
  in `src/main` calls it. Joining in the reader or the registry would change the records those tests read and the
  line number each record carries, for no gain in play.
- **Reach:** none from shipped data, which has `section:1` then `section:2`, each once. A modded `names.txt` only, and
  even then the words land in the right list.
- **Revisit:** if game code ever calls `MiscRegistry.getNames`, or a count of records is read as a count of sections.
  The place to join would be `NamesAssembler.assemble`, not `setNames`, which is a port of `finish_parse_names`.
- **Accepted:** 2026-11-23, while closing the `NamesGrammar.g4` entry in Stage 8. Pinned by
  `NamesReaderTest.aRepeatedSectionGivesTwoRecordsWhereCJoinsThemIntoOneList`.

### `section:0` is refused, where C loads it into a slot nothing reads

- **Java:** `NamesAssembler.assemble`, through `NamesReader`. **C:** `parse_names_section` and `parse_names_word`
  (`init.c`), and `randname_make` (`randname.c`).
- **Differs:** C refuses a section only at or above `RANDNAME_NUM_TYPES` (3), so 0 passes and `parse_names_word` files
  its words in `name_sections[0]`. `randname_make` asserts a type above 0, so nothing ever reads that slot. Java has no
  `RandnameType` constant for 0, so there is nowhere to put the words, and the assembler stops the load with a
  `DataFileParseException` naming the line. The same goes for every spelling of 0 under base 0.
  - `section:0`    C loads it, Java refuses
  - `section:08`    C reads the `0` and loads it, Java refuses
- **Why:** the words would have nowhere to go, and refusing at the assembler gives the fault a line number, where
  leaving it to `MiscRegistry.setNames` would not.
- **Reach:** none from shipped data, which has `section:1` and `section:2` only (checked 2026-12-19). A modded
  `names.txt` only, and the words would never have been read.
- **Revisit:** if a `RandnameType` constant for 0 is ever added.
- **Accepted:** 2026-10-27, while porting `NamesAssembler.java`; entered here 2026-12-19 from the
  `/onceover NamesAssembler.java` report (Finding 4). Marked in the `NamesAssembler` class Javadoc. Pinned by
  `NamesReaderTest.aSectionOfZeroIsRefusedWhereCLoadsIt`. `NamesAssemblerTest.sectionZeroIsRefused` covers the
  spellings and is a boundary test, not a second pin.

### A section outside the `int` range is refused, where C wraps it to 32 bits

- **Java:** `NamesAssembler.assemble`, reading the number through `ParseUtils.parseIntString`, which clamps to
  `Integer.MAX_VALUE`. **C:** the `uint` branch of `parser_parse` (`parser.c`), which stores `strtoul`'s result in a
  32-bit `unsigned int`, and `parse_names_section` (`init.c`).
- **Differs:** C keeps the low 32 bits, so a figure of 2^32 or more wraps and may land on a valid section. Java clamps
  it to `Integer.MAX_VALUE`, which the upper bound then refuses.
  - `section:4294967296`    C wraps to 0 and loads it, Java refuses
  - `section:4294967297`    C wraps to 1 and loads it as `RANDNAME_TOLKIEN`, Java refuses
- **Why:** a wrapped value is never what a data-file author meant. Numbers outside the `int` range are refused across
  the port, a rule decided 2026-10-27 on this very field.
- **Reach:** none from shipped data. A hand-edited `names.txt` only.
- **Revisit:** if the parsers are meant to wrap as C does.
- **Accepted:** 2026-10-27, while porting `NamesAssembler.java`; entered here 2026-12-19 from the
  `/onceover NamesAssembler.java` report (Finding 4). Marked in the `NamesAssembler` class Javadoc. Pinned by
  `NamesReaderTest.aSectionPastTheIntRangeIsRefusedWhereCWrapsIt`. `NamesAssemblerTest.aNumberOutsideTheIntRangeIsRefused`
  covers more figures and is a boundary test, not a second pin.

## Quest

### A `level:`, `race:` or `number:` line before the file's first `name:` is refused, where C crashes

- **Java:** `QuestGrammar.g4` (the `quest` rule starts with `name`) and `QuestReader`, which throw a
  `ParseCancellationException` for a syntax error. **C:** `parse_quest_level`, `parse_quest_race` and
  `parse_quest_number` (`player-quest.c`).
- **Differs:** `init_parse_quest` starts with `parser_setpriv(p, NULL)`, and only `parse_quest_name` replaces it with a
  new quest. The other three handlers read the quest back with `parser_priv(p)` and then `assert(q)`. So a
  `level:` line ahead of the first `name:` fails the assert, and in a build with asserts compiled out it writes through
  a null pointer. Java ends the load and names the offending line.
- **Agrees:** a `level:`, `race:` or `number:` after a `name:` belongs to the record that `name:` opened, in any order and
  any number of times, and the last of each kind wins. Comments and blank lines ahead of the first `name:` load in both.
- **Why:** this is the standing rule for every place C crashes (see "Where C crashes, Java throws" below).
- **Reach:** none from shipped data. `quest.txt` opens with `name:Sauron`. A hand-edited file only.
- **Revisit:** never expected. C cannot load such a file either.
- **Pinned by:** `aDirectiveBeforeTheFirstNameIsRefusedHereWhereCCrashes` in `QuestReaderTest`.
- **Accepted:** 2026-11-18, found while checking `QuestGrammar.g4` against Stage 7a.

## Random

### A lower-case `m` is the bonus marker in a dice string, as `M` is, where `parse_random` refuses it

- **Java:** the `M` token in `Random.g4` (`'M' | 'm'`), read through `RandomReader` and `Random.parseStr`. **C:**
  `dice_parse_string` and `dice_input_for_char` (`z-dice.c`) against `parse_random` (`parser.c`).
- **Differs:** `dice_parse_string` takes `m` as a bonus marker equal to `M`; its comment says `m` ought to be the only
  one. `parse_random` treats only an upper-case `M` as the marker, so `2d6m3` is `PARSE_ERROR_NOT_RANDOM` there. Java
  has one grammar for both readers and takes `m` in all of them, so `2d6m3` loads as 2d6 with bonus 3, the same as
  `2d6M3`.
- **Agrees:** an upper-case `M` everywhere, and a lower-case `m` on the `dice:` and `time:` lines that `z-dice.c`
  reads.
- **Why:** narrowing `M` to upper case would break the `dice_parse_string` readers to tidy the `parse_random` ones. The
  same choice is already recorded for `denominator:` under "Projection", which reaches `DICE_M` in `DiceStrings.g4`.
- **Reach:** none from shipped data. It takes a modded file that writes `m` in a field C reads with `parse_random`.
- **Revisit:** if `M` is ever split into an upper-case-only form for the `parse_random` fields. The pin then goes red,
  which is the prompt to take this entry out.
- **Pinned by:** `aLowerCaseMIsAcceptedHereWhereParseRandomRefusesIt` in `RandomReaderTest`.
- **Accepted:** 2026-11-24, from the Stage 8 `Random.g4` entry of `Old Docs/Issue_Approach_Order.md`. Only the lower-case
  `m` is accepted here. `--1` was fixed, not accepted: `Random.parseStr` now refuses it. A base straight into `M`
  (`5M3`) and a `$` variable were accepted the same day and retired the same day: the rewritten `dice` rule has no
  alternative for either, so both are refused as `parse_random` refuses them, and their entries are gone from this
  register.

### An oversized bonus that a later bonus overwrites loads, where C refuses it

- **Java:** the `bonus` rule in `Random.g4`, and alternatives 4 and 7 of the `dice` rule, which keep the last bonus
  number in the same way, read through `RandomReader` and `Random.parseStr`. **C:** `parse_random` (`parser.c`).
- **Differs:** `parse_random` refuses a number above `INT_MAX` as soon as it reads it, so `2d6M3000000000M1`,
  `M3000000000M1` and `1+M3000000000M1` are `PARSE_ERROR_NOT_RANDOM` there. In Java each bonus number overwrites the one
  before, and an oversized number is stored as the unusable mark, -1. A later `M1` replaces the mark, so the three
  strings load with a bonus of 1.
- **Agrees:** an oversized number in any other slot, and an oversized bonus that is the last number:
  `2d6M1M3000000000` and `2d6M3000000000` are refused by both. A repeated bonus within range, where the last one wins in
  both: `1+2d3M4M5` is a bonus of 5.
- **Why:** accepted by Rowan on 2026-11-24, with no behavioural reason beyond keeping the rule as it is.
- **Reach:** none from shipped data. No `rand` field in `lib/gamedata` holds a number above `INT_MAX`, and the bonus
  repeat needs two bonus numbers in one string. It takes a modded file that writes both.
- **Revisit:** if the bonus rule is ever changed to keep an unusable mark once it has been set. The pin then goes red,
  which is the prompt to take this entry out.
- **Pinned by:** `anOversizedBonusThatALaterBonusOverwritesIsLoadedHereWhereCRefusesIt` in `RandomReaderTest`.
- **Accepted:** 2026-11-24, from the Stage 8 `Random.g4` entry of `Old Docs/Issue_Approach_Order.md`.

## Realm

### A realm with no `verb:` line casts with the verb "execute", where C holds `NULL`

- **Java:** `RealmAssembler.assemble`. **C:** `parse_realm_name` and `parse_realm_verb` (`init.c`), and the message in
  `cmd-obj.c` that reads the verb.
- **Differs:** C zero-fills each new realm, so with no `verb:` line the verb stays `NULL`. It does not crash: the
  formatter in `z-form.c` prints a `NULL` string as nothing, so the player reads "You do not have enough mana to  this
  spell." Java stores "execute", so the same message will read "to execute this spell". Both load the realm.
  - `verb:` with nothing after it    C refuses, Java refuses
- **Reach:** none from shipped data; all four realms in `realm.txt` have a `verb:` line. Nothing in the port reads the
  verb yet.
- **Revisit:** when the casting command is ported and the message is written.
- **Pinned by:** `RealmReaderTest.aMissingVerbReadsAsExecuteHereWhereCHoldsNull`.
- **Accepted:** 2026-12-22.

## World

### A bare `\r` followed by an indented `level:` line or comment is refused, where C loads both lines

- **Java:** the `LEVEL` rule in `WorldLexer.g4` (`INDENT? 'level:'`) and the `INDENT` rule in
  `imports/CommentsAndEol.g4`. **C:** `file_getl` (`z-file.c`) and `parser_parse` (`parser.c`).
- **Differs:** `file_getl` ends a line at a bare `\r`, and `parser_parse` then drops the blanks in front of the next
  directive, so `level:0:Town:None:A` and `  level:1:A:Town:None` written with only a `\r` between them are two
  records in C. `INDENT` is guarded by `getCharPositionInLine() == 0`, and ANTLR does not reset the column on `\r`, so
  after the `\r` the lexer is not at column 0, the blanks are not an indent, and the line is a syntax error. The same
  goes for an indented comment: `level:0:Town:None:A`, a bare `\r`, then `  # note` and a second record is a syntax
  error in Java, where C skips the comment.
- **Agrees:** a bare `\r` before an unindented `level:` or comment (as in C), `\n` and `\r\n` line ends with or
  without an indent, and an indented line or comment as the first or only line.
- **Why:** only a classic Mac OS file (version 9 or earlier) or a tool that still writes them ends lines with a bare
  `\r`. A bare `\r` that is followed by blanks is rarer still.
- **Reach:** none from shipped data. `world.txt` ends its lines with `\n`. The same limit applies to every lexer that
  imports `INDENT`; this is the entry for World only.
- **Revisit:** if `INDENT` is ever changed to test for a preceding `\r` as well as column 0. The pin then goes red,
  which is the prompt to take this entry out.
- **Pinned by:** `aBareCarriageReturnBeforeAnIndentedLineIsRefusedHereWhereCLoadsIt` in `WorldReaderTest`, for both
  the indented `level:` line and the indented comment.
- **Accepted:** 2026-11-24, decided with you.

### A bare `\r` does not add to the line number, where C counts it as a line end

- **Java:** `WorldParseRecord.lineNumber`, taken from the ANTLR token line in the `line` rule of `WorldGrammar.g4`.
  **C:** `file_getl` (`z-file.c`) and `parser_parse` (`parser.c`).
- **Differs:** `file_getl` ends a line at a bare `\r`, and `parser_parse` adds one to its line number for each line it is
  given, so in `level:0:Town:None:A`, a bare `\r`, then `level:1:A:Town:None`, C has the second record on line 2. ANTLR
  adds to its line number only at `\n`, so Java has it on line 1.
- **Agrees:** the records themselves, and the line numbers of a file with `\n` or `\r\n` line ends.
- **Why:** only a classic Mac OS file (version 9 or earlier) or a tool that still writes them ends lines with a bare
  `\r`, and the number is used only in the message for a refused level number.
- **Reach:** none from shipped data. `world.txt` ends its lines with `\n`. ANTLR counts lines the same way for every
  grammar, so the other data files share the limit.
- **Revisit:** if line ends are ever normalized before the lexer reads the file. The pin then goes red, which is the
  prompt to take this entry out.
- **Pinned by:** `aBareCarriageReturnDoesNotAddToTheLineNumberHereWhereCCountsIt` in `WorldParseRecordTest`.
- **Accepted:** 2026-12-23, decided with you.

### A name or up field of exactly `level` is refused, where C loads it as a name

- **Java:** the `LEVEL` rule in `WorldLexer.g4` (`INDENT? 'level:'`), read by the `levelName` and `upAndDown` rules in
  `WorldGrammar.g4`. **C:** `parse_world_level` (`init.c`), with `parser_parse` (`parser.c`) cutting each `sym` at the
  next `:`.
- **Differs:** `level:0:level:None:None` is a level called `level` in C, and `level:0:Town:level:None` has an up name of
  `level`. In Java the text `level:` is a `LEVEL` token wherever it stands on the line, and it is longer than a `NAME`
  over `level`, so the lexer starts a new record in the middle of the line and the parser refuses it. A name such as
  ` level` (a blank first) or `levels` loads, because `LEVEL` is not a longer match there.
- **Agrees:** `level` as the down name (`level:0:Town:None:level`) loads, because no colon follows it.
- **Why:** the keyword and the name are the same text, so a lexer with no line-start test cannot tell them apart.
  Accepted by Rowan on 2026-11-24, with no behavioural reason beyond the rarity of the name.
- **Reach:** none from shipped data, where every name is `Town` or `Angband` and a number. It takes a modded file that
  calls a level, or the level above it, `level`. The refusal was already there before the indent change.
- **Revisit:** if `LEVEL` is ever given a column-0 test of its own. The pin then goes red, which is the prompt to take
  this entry out.
- **Pinned by:** `aNameOrUpOfLevelIsRefusedHereWhereCLoadsIt` in `WorldReaderTest`.
- **Accepted:** 2026-11-24, decided with you.

## Room template

### A template with no `D:` line and no rows is refused, where C loads it

- **Java:** `RoomProfileAssembler.assemble`. **C:** `parse_room_name` and `parse_room_d` (`generate.c`), and
  `build_room_template` (`gen-room.c`), which reads the layout.
- **Differs:** C never checks that a template has a layout. With a stored row count of 0 its builder does not read the
  null text, so nothing crashes. Java refuses every template with no `D:` line.
  - `rows:0`, no `D:`    C accepts, Java refuses
  - `rows:256` (stored as 0), no `D:`    C accepts, Java refuses
  - no `rows:`, no `D:`    C accepts, Java refuses
  - `rows:0` with a `D:` line    C accepts, Java accepts
- **Why:** a record with no `D:` lines contains no information. With rows above 0 C crashes, which is the case in
  `docs/C_Crashes_Java_Throws.md`.
- **Reach:** none from shipped data; no template in `room_template.txt` that has rows lacks a `D:` line, and all 500 load.
- **Revisit:** when `build_room_template` is ported.
- **Pinned by:** `noLayoutWithNoRowsIsRefusedHereWhereCLoadsIt` in `RoomProfileAssemblerTest` and
  `aRecordWithNoMapAndNoRowsIsRefusedHereWhereCLoadsIt` in `RoomProfileReaderTest`.
- **Accepted:** 2026-12-22.

## Vault

### Two directives carry a different name in the parse record from the keyword in the data file

- **Java:** `VaultGrammar.g4`, which names each `Directive` it builds (the `flag` and `d` rules), and `VaultAssembler`,
  which switches on that name. **C:** `init_parse_vault` (`generate.c`), which registers the keywords the data file
  uses.
- **Differs:** two of the nine directive names are not C's keywords. The other seven (`name`, `type`, `rating`, `rows`,
  `columns`, `min-depth`, `max-depth`) are the same.
  - `flags:`    C keyword `flags`, Java directive name `flag`
  - `D:`    C keyword `D`, Java directive name `map`
- **Why:** the name is an internal label between the grammar and the assembler. The data file's own text is still the
  only thing the lexer accepts, so `flags:` and `D:` load and `flag:` is refused. `map` says what a `D:` line is (one row
  of the layout); `flag` is the singular for one flag per value.
- **Reach:** none from a data file; nobody outside the parser reads the name. It shows in two `VaultAssembler`
  messages (`unknown directive` and `a ... directive before a name directive`), and neither can fire for a record
  the grammar built, because the grammar opens every record with `name:`. A hand-built record is the only way to see
  one.
- **Revisit:** if a second reader of `VaultParseRecord` is written that expects C's names, or if the `Directive`
  Javadoc is read as a promise of them (it now says which names differ).
- **Pinned by:** `aVaultFlagsLineAndDLineAreNamedFlagAndMapNotFlagsAndD` and `theLabelFlagIsNotAKeywordInAVaultFile` in
  `DirectiveFromGrammarsTest`; `readsTheFlagsLines` and `interleavedMapLinesStayOneLayoutInOrder` in `VaultReaderTest`
  for the file text that loads.
- **Accepted:** 2026-11-25, found during the `Directive.java` onceover. The blow effect equivalent is under "Blow
  effect" above.

## Chunk

### Moving the targeted monster to a new slot keeps the target, where C clears it [<span style="color:#006400">**CLOSED**</span> 26-11-28]

- **Closed:** the difference is gone, so this is no longer a deviation. `Chunk.monsterIndexMove` was deleted when `Chunk.monsters` became a `MonsterRoster`. A monster's id never changes now (decision B in `Old Docs/ChunkRewrites/RewriteChunk_monsters.md`), so nothing is moved to a new index and the target is never repaired or cleared. The pins `ChunkMonsterIndexMoveTargetTest` and the `monsterIndexMove` cases in `ChunkTrapsAndStubsTest` were deleted with it.
- **Originally accepted:** 2026-11-26. Kept as a record of the change; delete it whenever you tidy this file. The old text follows.

- **Java:** `Chunk.monsterIndexMove`, which calls `Target.setTargetMonster` on the moved monster. **C:**
  `monster_index_move` (`mon-make.c`) and `target_set_monster` (`target.c`).
- **Differs:** C passes `target_set_monster` the destination slot before the `memcpy`, when that slot is still a wiped
  hole with no race, so `target_able` is false. With `target_fixed` false, C resets the target (`target_set` false,
  index 0, grid `(0,0)`); with `target_fixed` true it sets the index to 0 and leaves `target_set` on. Either way the
  moved monster stops being the target. Java hands over the moved monster, which is targetable, so the target follows it
  to the new index. A target on any other monster, or none, behaves the same in both.
- **Reach:** `compactMonsters` (now `cullMonsters`) only for now, when a targeted monster is the last in the list and a dead slot lower down
  is filled. C's other caller, the swap-with-first effect in `effect-handler-attack.c`, re-targets slot 1 by hand
  afterwards, so the two agree there once that effect is ported.
- **Revisit:** if a test or a player-visible rule ever depends on the target surviving, or not, a level compaction.
- **Accepted:** 2026-11-26, found during the `Chunk.java` port pass. Marked in the `monsterIndexMove` Javadoc.

### The monster cap counts live monsters, where C's counts slot numbers

- **Java:** `MonsterRoster.add`, `MonsterRoster.put` and `Chunk.monsterCount`. **C:** `mon_pop` (`mon-make.c`),
  `cave_monster_max` (`cave.c`) and `compact_monsters` (`mon-make.c`).
- **Differs:** C's cap is on slot numbers. `mon_pop` hands out the next slot (`cave_monster_max`) while that is below
  `level_monster_max`; once it is not, it recycles the first dead slot below the high-water mark; if there is none it
  prints "Too many monsters!" and returns 0. Dead slots below the mark therefore count against the cap until
  `compact_monsters(c, 0)` tidies them. Slot 0 is never handed out (`cave_new` in `cave.c` starts `mon_max` at 1), so
  C holds at most `level_monster_max - 1` monsters: 1023 with `level-max:monsters:1024`. Java refuses when the number
  of live monsters reaches `level-max:monsters` minus one (`add` returns 0), the same count, so a removed monster frees
  its place at once and there is no tidying to do.
- **Also gone with it:** `compact_monsters(c, 0)` and its three callers (`process_world` in `game-world.c`, `prepare_next_level`
  in `generate.c`, and `save.c`) only closed holes, so none is ported. `cullMonsters(64)` (renamed from `compactMonsters` on 2026-11-28) keeps only the
  cull, and `Chunk.getMonMax` has no meaning left.
- **Reach:** a sweep that adds a monster. C's `process_monsters` (`mon-move.c`) walks slots from `cave_monster_max - 1`
  down to 1. A monster added in the normal way takes the top slot, above the sweep, so it is not visited until the next
  sweep; Java also visits only the snapshot it took. The one case where C differs is a full level, where `mon_pop`
  recycles a dead slot that can lie below the sweep, so that monster can act in the same sweep. Java never recycles, so
  it never does. A level that is full by live count is refused by both.
- **Pinned by:** `capCountsLiveMonsters` in `MonsterRosterTest`.
- **Revisit:** if a level is ever seen to refuse a spawn that C would have allowed, or the reverse. Keeping a
  slot-style cap would mean comparing the next id with the cap, which refuses spawns C allows after a compaction, so it
  is not planned.
- **Accepted:** 2026-11-28, found while planning the `MonsterRoster` rewrite. Marked in the `MonsterRoster` class
  Javadoc.

### A monster's id never changes and is never reused, where C's slot number is renumbered and recycled

- **Java:** `MonsterRoster` (the id is the map key and the order is the position in the chain). **C:** `struct chunk`
  `monsters` (`cave.h`), `monster_index_move` (`mon-make.c`), `mon_pop` (`mon-make.c`) and the swap effect in
  `effect-handler-attack.c`.
- **Differs:** in C the slot number is both the monster's identity and its place in the processing order. Compaction
  moves the last monster down into a hole and renumbers it, the swap effect renumbers two monsters, and `mon_pop`
  reuses a dead monster's slot on a full level. Every stored index (the square's occupant, `midx`, the pack, each held
  object's `held_m_idx`, the mimicked object, the target) is repaired by hand at each move. In Java the id is issued once
  by the roster, counting up from 1, and never changes or returns, so nothing that stores an id is ever repaired. The
  order is kept separately, and only `moveToFront` and `swapPositions` change it, apart from `put`, which appends in call
  order and so leaves the order out of id order if its ids are not ascending. `put` can also restore a freed id, so an
  id is never reused by `add`, but a caller of `put` must not restore one that is still stored somewhere. Ascending id
  order holds until one of these runs.
- **Swap effect (not ported yet):** C swaps the targeted monster with slot 1. If slot 1 holds a monster it exchanges the
  two, using the top slot as a scratch; if slot 1 is a hole it moves the targeted monster there and leaves the rest
  alone. The roster has no holes, so it cannot tell which case C would be in. `swapPositions` matches the first case
  and `moveToFront` the second; they differ only in where the previous first monster ends up (in the targeted monster's
  old place, or second). Whichever is chosen, the targeted monster lands first in the order, which C's descending sweep
  visits last, but it keeps its own id where C makes it 1. C then calls `target_set_monster` on slot 1, which is the same
  monster, so the target needs no repair.
- **Reach:** player-visible only through order. After a cull, C's moved monster takes its new slot's place in the sweep;
  Java's keeps its old place. A saved file, once loading is ported, will carry the roster's ids and not C's compacted
  slots.
- **Pinned by:** `idsNeverReused` and `highestIdNeverReused` in `MonsterRosterTest`.
- **Revisit:** when the swap effect is ported (to pick `swapPositions` or `moveToFront` on purpose), when `chunk_copy`
  is ported (the one place that still renumbers, because a template's ids clash with the level's), and when load and
  save are ported.
- **Accepted:** 2026-11-28, decision B in `Old Docs/ChunkRewrites/RewriteChunk_monsters.md`. Marked in the
  `MonsterRoster` class Javadoc.

### The player standing outside the level counts as being in the dark, where C asserts

- **Java:** `Chunk.noLight`, through `Chunk.squareIsSeen`, which answers `false` for a grid that fails `inBounds`.
  **C:** `no_light` (`cave-view.c`), through `square_isseen` (`cave-square.c`), which asserts `square_in_bounds`.
- **Differs:** C aborts on a player whose grid is outside the level. Java answers `noLight() == true`, so an
  out-of-bounds player is in the dark and nothing stops the game. A grid inside the level behaves the same in both.
- **Reach:** only a player whose grid lies outside the level, which a correct placement never produces.
- **Pinned by:** `outOfBoundsGridIsDark` in `ChunkNoLightTest`.
- **Revisit:** if the guard in `squareIsSeen` ever becomes an exception, change the pin with it.
- **Accepted:** 2026-11-30, found during the `Chunk.noLight` onceover. Marked in the `noLight` and `squareIsSeen`
  Javadoc.

### A chunk method that changes the level, handed a grid outside it, logs a warning and returns, where C asserts

- **Java:** `Chunk.becomeViewable`, `Chunk.squareExciseObject`, `Chunk.deleteMonster`, `Chunk.squareMemorize`,
  `Chunk.squareSetKnownFeat` and `Chunk.squareLightSpot`; `Chunk.squareForget` reaches `squareSetKnownFeat`. **C:**
  `become_viewable` (`cave-view.c`), through `square_isview` (`cave-square.c`), `square_excise_object`
  (`cave-square.c`) and `delete_monster` (`mon-make.c`) assert `square_in_bounds`. `square_memorize`, `square_forget`
  and the static `square_set_known_feat` (`cave-square.c`), and `square_light_spot` (`cave-map.c`), do not check the
  grid at all, so an off-level grid there is an out-of-range array access.
- **Differs:** C aborts on the asserts and reads or writes out of range on the others. Java logs a warning that names
  the method and returns without setting a flag, touching a pile or a monster, writing the player's memory, raising a
  redraw or sending an event. For `squareForget` the warning names `squareSetKnownFeat`. Nothing is thrown, so a caller
  with a bad grid carries on. A grid inside the level behaves the same in both. This is the rule for any out-of-bounds
  grid handed to a `Chunk` method that changes the chunk: log and return, never throw. It is not the rule for data
  files, where a C crash becomes a Java throw (see the last section). In `squareMemorize`, `squareSetKnownFeat` and
  `squareLightSpot` the bounds test runs before the live-level test, so a chunk that is not the live level also logs for
  a bad grid, where C returns silently.
- **Reach:** only a caller that builds a grid outside the level. `updateView` sweeps only grids inside it, and
  `squareExciseObject` has no caller in `src/main` yet, so its reach is the tests until the object-deletion ports
  arrive.
- **Pinned by:** `outOfBoundsIsIgnored` in `ChunkBecomeViewableTest`, `offLevelGridIsIgnored` in
  `ChunkObjectDisposalTest`, `ChunkSquareForgetTest` and `ChunkCullMonstersTest`, `memorizeOffLevel` and
  `setKnownFeatOffLevel` in `ChunkSquareQueriesTest`, and `gridOffLevelIsIgnored` in `ChunkTrapsAndStubsTest`. None of
  them checks the log text, only that nothing is thrown or changed.
- **Revisit:** if a bad grid ever turns up in play, so the warning is read, or if you decide that a mutator should
  throw. Change all the pins together. The six warnings share one wording, `Out of bounds grid parameter at
  Chunk.<method>`, which a future change should keep.
- **Accepted:** 2026-11-30, decided during the `Chunk.becomeViewable` port and extended the same day. Marked in the
  `becomeViewable`, `squareExciseObject`, `deleteMonster`, `squareMemorize`, `squareSetKnownFeat`, `squareLightSpot` and
  `squareForget` Javadoc.

## Heatmap

### Grid values have no 16-bit wrap

- **Java:** `Heatmap.grids`, `Heatmap.setValue` (both overloads), and the scent increment in `Chunk.updateScent`.
  **C:** `struct heatmap` (`cave.h`) and `update_scent` (`game-world.c`).
- **Differs:** C stores each grid as a `uint16_t`, so an aged scent grid at 65535 is incremented to 0, and the `> 0`
  test in `update_scent` then stops ageing it and the trail is gone. Java stores an `int` and nothing narrows it, so the
  same grid goes on to 65536 and keeps its trail. The noise map is not affected in practice, as its values are
  distances from the player.
- **Reach:** none in play. It takes a scent grid left untouched for 65535 ticks.
- **Revisit:** if a test or a front-end ever depends on very old scent dropping out, or if the grids are narrowed to
  `short` for memory.
- **Accepted:** 2026-11-28, found during the `Heatmap.java` onceover. Marked in the `Heatmap.grids` Javadoc. Pinned
  by `HeatmapTest.Wrap.aValuePastSixteenBitsIsKeptHereWhereCWraps`.

## GenChunk

### The chunk-list count has no 16-bit wrap

- **Java:** `GenChunk.chunkListMax` and `GenChunk.setChunkListMax`. **C:** `chunk_list_max` (`gen-chunk.c`, declared in
  `cave.h`).
- **Differs:** C declares the count as a `uint16_t`, so a value of 65536 would wrap to 0. Java stores an `int` and
  nothing narrows it, so `setChunkListMax` keeps 65536 as given.
- **Reach:** none. C raises the count by one per saved level (`chunk_list_add`), and a game would need 65536 saved
  chunks first. The only Java caller, `PlayerBirth`, sets it to 0.
- **Revisit:** when the chunk list itself is ported. The count should then follow the list's size, and this entry can
  go.
- **Accepted:** 2026-12-01, found during the `GenChunk.java` onceover. Marked in the `GenChunk.chunkListMax` and
  `GenChunk.setChunkListMax` Javadoc. Pinned by `GenChunkTest.oneAboveCsUint16RangeIsKeptRatherThanWrapped`.

## Main

### A `-d` path keeps everything after the first `=`, where C stops at the next `=`

- **Java:** `Main.checkDirectoryOption` and `Main.main`, both splitting with `split("=", 2)`. **C:** `change_path`
  (`main.c`), which splits with `strtok(info_copy, "=")` and then `strtok(NULL, "=")`.
- **Differs:** C's path ends at the next `=` and skips any run of `=` before it. `-dsave=/tmp/a=b` gives C `/tmp/a`
  and Java `/tmp/a=b`; `-dsave==/tmp` gives C `/tmp` and Java `=/tmp`.
- **Reach:** only a hand-typed `-d` whose path contains `=`. Such a path is legal on every file system the game runs
  on, and Java's reading is the one that keeps it whole.
- **Accepted:** 2026-12-03. Pinned by `MainTest.aPathContainingAnEqualsSignIsAccepted`.

## Startup progress notes

### The notes shown while the game loads are worded differently, and there is one more for the UI entries

- **Java:** the "Initializing ..." notes in `GameConstants.init` and `UILoop.doEnterInitEvent`. **C:** `init_arrays`
  and the `pl[]` table of names (`init.c`), and the notes signalled by hand, such as "Initializing constants" (`init.c`).
- **Differs:** the text in brackets under the title screen. C builds each note from the name in `pl[]`; Java spells
  each one out, often more fully.
  - `terrain.txt`    C "Initializing features...", Java "Initializing terrain features..."
  - `slay.txt`    C "Initializing slays...", Java "Initializing object slays..."
  - `ui_entry_renderer.txt`    C "Initializing ui renderers...", Java "Initializing UI Entry Renderers..."
  - `ui_entry_base.txt` and `ui_entry.txt`    C one note, "Initializing ui entries...", Java two, "Initializing UI
    Entry Bases..." and "Initializing UI Entries...", because it loads them in two steps
- **Covers:** the wording and the number of the notes, in every file that sends one. It does not cover a note that names
  the wrong file, or one that is never shown.
- **Why:** the Java wording is clearer, and nothing reads the notes except the player.
- **Reach:** every start of the game. Each note is on the screen only until the next one replaces it.
- **Revisit:** no need, unless something starts to act on the text of a note.
- **Accepted:** 2026-12-30, from the `/onceover UILoop.java` pass (finding 4).
- **Pinned by:** nothing. The wording is free to change, so a test would only get in the way.

### A note too wide for its row is drawn as far as it fits, where C draws nothing

- **Java:** `Screen.splashScreenNote`, which writes through `GridRegion.put`. **C:** the ordinary branch of
  `splashscreen_note` (`ui-display.c`), which writes through `Term_putstr` (`ui-term.c`).
- **Differs:** both erase the row first, and both work out the starting column from the note's length with its brackets.
  Past 80 characters that column goes negative. C's `Term_gotoxy` refuses it, so `Term_putstr` writes nothing and the
  row stays blank. Java drops what falls off either end and draws the rest.
  - 78 characters, 80 with brackets    C draws it whole, Java draws it whole
  - 79 characters, 81 with brackets    C draws nothing, Java draws all but the closing bracket
  - 100 characters, 102 with brackets    C draws nothing, Java fills the row, with both ends cut off
- **Why:** part of a note tells the player more than a blank row does.
- **Reach:** none today. The longest note the port sends is "Initializing arrays... (dungeon profiles)", 41 characters.
  The next note erases the row in both, so the difference lasts only while the long note is showing.
- **Revisit:** if a note is ever built from text of no fixed length, such as a file name.
- **Accepted:** 2026-12-30, after the `UILoop.java` port pass.
- **Pinned by:** `ScreenTest.splashScreenNoteClipsAnOverwideMessage`. The erase that follows is pinned by
  `aNoteErasesOneTooLongForTheRow` in `UILoopTest`.

## Title screen

### A tab in `news.txt` takes one cell, where C turns it into spaces

- **Java:** `SplashScreen.readAndParse`, which reads the file with a `Scanner`. **C:** `show_splashscreen`
  (`ui-display.c`), which reads it with `file_getl` (`z-file.c`).
- **Differs:** `file_getl` replaces a tab with spaces, up to the next multiple of 4 characters. Java keeps the tab
  character and stores it in one cell.
  - `a<tab>b`    C draws `a`, three spaces and `b`, Java draws `a`, the tab and `b` in three cells
- **Why:** the file is a picture laid out with spaces, and a tab has no place in it.
- **Reach:** none from the shipped file, which has no tabs.
- **Revisit:** if `news.txt` is ever edited with tabs in it.
- **Accepted:** 2027-01-01, from the `/onceover SplashScreen.java` pass (finding 8). Pinned by
  `SplashScreenTest.aTabTakesOneCellHereWhereCExpandsIt`.

### Several carriage returns in a row, or a Unicode line separator, start extra lines in `news.txt`, where C does not count them

- **Java:** `SplashScreen.readAndParse`, which reads the file with `Scanner.nextLine`. **C:** `show_splashscreen`
  (`ui-display.c`), which reads it with `file_getl` (`z-file.c`).
- **Differs:** `file_getl` ends a line at `\n` or at a run of `\r`, and takes the whole run, with a `\n` straight after
  it, as one line end. `Scanner` counts each `\r` separately, apart from the pair `\r\n`, and also ends a line at U+0085,
  U+2028 and U+2029.
  - `a\r\nb` or `a\rb`    C draws 2 rows, Java draws 2 rows
  - `a\r\r\nb`    C draws `a` and `b`, Java draws `a`, a blank row and `b`
  - `a\r\rb`    C draws `a` and `b`, Java draws `a`, a blank row and `b`
  - `a`, U+2028, `b`    C keeps one row, Java makes two
- **Checked:** by compiling the real `file_getl` and running it and `Scanner` on the same files, 2027-01-01.
- **Why:** `FileHandler.getLine`, the port of `file_getl`, is in `backend.io`, which the front end may not name. Moving
  it, or writing its rules out a second time, is too much for one 22-line file.
- **Reach:** none from the shipped file, which has no carriage returns and is plain ASCII. A file whose line ends were
  converted twice (`\r\r\n`) would get a blank row after every line.
- **Revisit:** if a second front-end screen needs to read a text file, and the line reader moves to `channel`.
- **Accepted:** 2027-01-01, from the `/port SplashScreen.java` pass (finding 1). Pinned by
  `SplashScreenTest.extraLineEndsMakeExtraRowsHereWhereCTakesThemAsOne`.

### A line of `news.txt` over 1023 bytes loses its end, where C draws the rest as the next line

- **Java:** `SplashScreen.readAndParse`, which reads the whole line with a `Scanner`, and `TextOut.textOutE`, which cuts
  it to 1023 bytes. **C:** `show_splashscreen` (`ui-display.c`), which reads with `file_getl` (`z-file.c`) into a
  1024-byte buffer.
- **Differs:** `file_getl` stops when the buffer is full and hands the rest back on the next call, so C draws it from the
  start of the next row. Java drops it. The bytes counted include the colour tags.
  - 1023 `x`    C draws them all, Java draws them all
  - 1023 `x`, then 77 `y`    C draws the `y`s on a row of their own, Java never draws them
- **Not the same as** "Line length in every data file": there Java keeps the whole line, and here it loses the end.
- **Why:** as for the line ends above.
- **Reach:** none from the shipped file. Its longest line is 121 bytes, tags included.
- **Revisit:** with the line ends above.
- **Accepted:** 2027-01-01, from the `/port SplashScreen.java` pass (finding 2). Pinned by
  `SplashScreenTest.theEndOfALineOver1023BytesIsDroppedHereWhereCDrawsIt`.

## Terminal

### The key queue grows when it is full, where C forgets every waiting event

- **Java:** `Term.keyQueue`, an `ArrayDeque<Event>` that `Term.termInit` creates with room for `keys` events. **C:**
  `key_queue` in `struct term` (`ui-term.h`), a fixed ring of `key_size` slots with `key_head` and `key_tail` as its
  indexes, used by `Term_keypress`, `Term_mousepress`, `Term_event_push`, `Term_inkey` and `Term_flush` (`ui-term.c`).
- **Differs:** in C, `key_head == key_tail` means the queue is empty, and a ring with every slot filled looks the same.
  The event that fills the last slot makes `Term_keypress` return 1, and every waiting event is forgotten. In Java the
  `keys` figure is only the starting size: the `ArrayDeque` makes more room and keeps every event.
  - 1023 events waiting, then one more    C forgets all 1024, Java keeps all 1024
- **Why:** the `ArrayDeque` covers what C does with the ring (add at the back, push at the front, take or look at the
  oldest, empty it) without any index arithmetic, and losing the player's keys is a side effect of the ring, not
  something the game relies on.
- **Reach:** none today, because the functions that add and take events are not ported. After that, only 1024 events
  waiting unread in the main window would show it.
- **Revisit:** when the key functions are ported. C's return of 1 for a full queue has no counterpart: `Term` does not
  keep the `keys` figure after `termInit`, so there is no limit to compare the queue's size with.
- **Accepted:** 2026-12-30, from the onceover of `Term.java`.
- **Pinned by:** nothing yet. There is no method to test until the key functions are ported; add the pin with them.

## Visuals

### Text after a colour value on a `cycle-color:` or `flicker-color:` line is refused, where C ignores it

- **Java:** `VisualsLexer.g4` and `VisualsGrammar.g4` (the `cycleColour` and `flickerColour` rules), read through
  `VisualsReader`. **C:** `visuals_parse_cycle_color` and `visuals_parse_flicker_color` in `ui-visuals.c`, registered as
  `cycle-color sym color` and `flicker-color sym color`, and `parser_parse` in `parser.c`.
- **Differs:** C cuts a `sym` at the next `:` with `strtok` and, having read the one field the directive declares,
  never looks at the rest of the line. Java's colour mode ends `COLOUR_LINE` at the colon and turns the colon into a
  `SWAP_COLON` token, which neither rule accepts, so the load stops with a syntax error.
  - `cycle-color:r:junk`    C reads red, Java refuses
  - `cycle-color:r:`    C reads red, Java refuses
  - `cycle-color:r:g`    C reads red and drops the `g`, Java refuses
  - `flicker-color:r:junk`    C reads red, Java refuses
- **Reach:** none from shipped data: `lib/gamedata/visuals.txt` has no such line. A modded file would have to be
  written that way, most likely as a typo such as `cycle-color:r:g`, which Java reports and C swallows.
- **Not covered:** a colon in front of the colour (`cycle-color::r`), which is parked in `docs/Parked.md` with the other
  colour-colon items. The `flicker:` header is unaffected: its colon is the separator before the name.
- **Accepted:** 2026-12-12, found during the `VisualsReader.java` port check. Pinned by
  `VisualsReaderTest.aColonAfterACycleColourIsRefusedHereWhereCIgnoresIt` and
  `VisualsReaderTest.aColonAfterAFlickerColourIsRefusedHereWhereCIgnoresIt`.

### A group with all 64 cycle names in use holds only its own cycles, where C adds the next group's

- **Java:** `VisualsCycleAssembler.assemble`. **C:** `visuals_parse_context_convert` in `ui-visuals.c`.
- **Differs:** C keeps every group's cycles in one array, 64 slots to a group, and counts a group's cycles up to the
  first empty slot. A full group has no empty slot, so the count runs on into the next group's slots and copies those
  cycles as well. Java keeps a separate map for each group, so a full group stops at 64.
  - `fancy` with 64 names, then `flicker` with `x` and `y`    C gives `fancy` 66 cycles, Java 64
  - a lookup of `fancy`, `x` in that file    C finds the `flicker` cycle, Java finds nothing
  - eight groups of 64    C gives 512, 448, 384 and so on down to 64, Java 64 each
- **Checked:** by compiling and running the real `ui-visuals.c` on 2026-12-23. The same function reads one slot past the
  end of its group-name array when all eight groups are in use. That is undefined behaviour in C, but the plain build
  loaded the file normally.
- **Why:** it is a missing bound in C, not a rule of the data file, so there is nothing worth copying.
- **Reach:** none from shipped data: `visuals.txt` has 2 groups, of 10 and 28 cycles.
- **Revisit:** if upstream changes how the groups are counted.
- **Accepted:** 2026-12-23, from the `/onceover VisualsCycleAssembler.java` pass (finding 1). Pinned by
  `VisualsCycleAssemblerTest.aFullGroupHoldsOnlyItsOwnNamesHereWhereCAddsTheNextGroupsCycles`.

## Coloured text

### An empty colour tag prints in white, where C uses Shade

- **Java:** `TextOut.textOutE`. **C:** `text_out_e` (`z-textblock.c`), which looks the tag up with `color_text_to_attr`
  (`z-color.c`).
- **Differs:** C compares the empty tag with every name in `color_table`. Rows 28 to 31 have an empty name, so it matches
  row 28, `COLOUR_SHADE`, a very dark grey. Java uses an empty tag to mean "no tag", which is white. `ColourEnum` has
  had a Shade constant since 2026-12-31, but `ColourEnum.lookup("")` still answers `null` and never finds it.
  - `{}text{/}`    C prints in Shade, Java prints in white
  - `{r}text{/}`    C prints in white, Java prints in white
- **Why:** the match is an accident of the unfilled rows, not a colour anyone asked for, and Shade is almost unreadable
  on black.
- **Reach:** none from shipped text. No tag in `lib/screens` or in the C source's own text is empty.
- **Revisited:** 2026-12-31, when `ColourEnum` gained `COLOUR_SHADE` for shaded backgrounds. The deviation stands.
- **Accepted:** 2026-12-31, from the `/onceover TextOut.java` pass (finding 2). Pinned by
  `TextOutETest.anEmptyTagIsWhiteHereWhereCUsesShade`.

### A colour tag of 16 letters or more prints in white, where C stops the game

- **Java:** `TextOut.textOutE`. **C:** `text_out_e` (`z-textblock.c`).
- **Differs:** C copies the tag into a `char tagbuffer[16]`, after `assert(taglen < 16)`, so a longer tag ends the game.
  With asserts compiled out, the copy runs past the end of the buffer. Java has no limit, and a tag that names no colour
  is white.
  - `{abcdefghijklmno}text{/}`, 15 letters    C prints in white, Java prints in white
  - `{abcdefghijklmnop}text{/}`, 16 letters    C stops, Java prints in white
- **Why:** a wrong colour name should not stop the display, and white is what every other unknown name gets. This is an
  exception to "Where C crashes, Java throws" below.
- **Reach:** none from shipped text. The longest colour name, "Deep Light Blue", has 15 letters and spaces.
- **Revisit:** no need, unless a longer colour name is added.
- **Accepted:** 2026-12-31, from the `/onceover TextOut.java` pass (finding 3). Pinned by
  `TextOutETest.aTagOfSixteenLettersIsWhiteHereWhereCCrashes`. Also in `docs/C_Crashes_Java_Throws.md`.

### A word at the edge of the screen is split, where C moves it to the next row

- **Java:** `ScreenTextOutHook.output`. **C:** `text_out_to_screen` (`ui-output.c`).
- **Differs:** when a visible character would land in the last column, C looks back along the row for a space and moves
  everything after it to the next row. Java starts the next row with that one character. A run with no space in it is
  split at the same place in both.
  - `word` 15 times, then `longword`    C gives 15 words and then `longword`, Java gives 15 words and `long`, then `word`
- **Why:** the title screen is the only thing that uses the hook so far, and no line of it reaches the edge.
- **Reach:** none from the shipped `news.txt`. Its widest line is 72 characters.
- **Revisit:** before any other screen prints through this hook. Birth, the store and the options all print sentences,
  which need the word wrapping.
- **Accepted:** 2027-01-01, from the `/onceover SplashScreen.java` pass (finding 4). Pinned by
  `ScreenTextOutHookTest.aWordAtTheEdgeIsSplitHereWhereCMovesIt`.

### Rows past the bottom of the screen are dropped, where C runs them together along the last row

- **Java:** `ScreenTextOutHook.output`, which draws through `GridRegion.put`. **C:** `text_out_to_screen`
  (`ui-output.c`), which moves the cursor with `Term_gotoxy` (`ui-term.c`).
- **Differs:** `Term_gotoxy` refuses a row below the terminal and leaves the cursor at the end of the last row, so each
  further line carries on from there. Java counts the row on past the bottom, and `GridRegion.put` draws nothing there.
  - 30 lines, `row0` to `row29`    C ends with `row23row24row25row26row27row28row29`, Java ends with `row23`
- **Why:** lines run together on one row are harder to read than a clean last row.
- **Reach:** none from the shipped `news.txt`, which has 22 lines.
- **Revisit:** if a screen with more text than fits prints through this hook.
- **Accepted:** 2027-01-01, from the `/onceover SplashScreen.java` pass (finding 5). Pinned by
  `SplashScreenTest.rowsPastTheBottomAreDroppedHereWhereCRunsThemTogether`.

## String formatting

### A formatted value over 1023 characters is kept whole, where C cuts it to 1023 bytes

- **Java:** `StringUtils.format`, `vstrnfmt`, `strnfmt` and `strnfcat`. **C:** `vstrnfmt` (`z-form.c`), which `format`,
  `strnfmt` and `strnfcat` all go through.
- **Differs:** C formats each value into `char tmp[1024]` before it copies it to the result, and first copies a `%s`
  argument into `char arg2[1024]`. So one value loses everything past 1023 bytes, however big the caller's buffer is.
  Java has no limit on one value. The text of the format string itself is not cut in either. `max` still cuts the whole
  result to `max - 1` in both.
  - `format("%s", <2000 characters>)`    C gives 1023, Java gives 2000
  - `format("ab%scd", <2000 characters>)`    C gives 1027, Java gives 2004
  - `format("%s%s", <700>, <700>)`    C gives 1400, Java gives 1400
- **Why accepted:** the cut comes from a fixed C buffer and is not a game rule. Copying it would only lose text.
- **Reach:** none today. There are three callers: the two `vstrnfmt` calls in `TextOut.java`, with a `max` of 1024, and
  the `strnfmt` call in `UIPlayer.Panel.panelLine`, with a `max` of 20 (added 2027-01-01). Each stops the whole result
  at 1023 or less. C prints descriptions as a single `%s` (`race->text` in `mon-lore.c`,
  `obj->artifact->text` in `obj-info.c`), but the longest in the shipped data is 733 bytes, in `monster.txt`.
- **Revisit:** if a data file or a caller ever has a single value over 1023 characters and its text must match C's.
- **Pinned by:** `StringUtilsTest.aValueOver1023CharactersIsKeptWholeHereWhereCCutsIt`, and
  `aBoundOf1024GivesCsLengthForALongValue` for the case that agrees.
- **Accepted:** 2026-12-29.

### A character that does not fit in the buffer is dropped, where C keeps half of it

- **Java:** `StringUtils.vstrnfmt`, `strnfmt`, `strCpy` and `strCat`, which all cut with the private `cutToBuffer`.
  **C:** `vstrnfmt` and `strnfmt` (`z-form.c`), `my_strcpy` and `my_strcat` (`z-util.c`).
- **Differs:** both keep at most one byte less than the size of the buffer, counted in UTF-8. When that cut falls inside
  a character of two bytes or more, C leaves the character's first bytes at the end of the text. Java drops the whole
  character, so its text can be up to 3 bytes shorter than C's.
  - `strCpy("éa", 4)`    C `éa`, Java `éa`
  - `strCpy("éa", 3)`    C `é`, Java `é`
  - `strCpy("éa", 2)`    C the first byte of `é`, Java an empty string
- **Checked:** on 2026-12-29, by running seven strings through the compiled C and the Java at a range of sizes. 210 of
  251 results were the same, and the other 41 were all this case.
- **Why accepted:** half a character is not valid text, and a Java `String` cannot hold it. `FileHandler.getLine` and
  `AngFile.putFormattedLine` already do the same.
- **Reach:** none on screen yet, but it will be reached once the character sheet is drawn. Since 2027-01-01
  `UIPlayer.Panel.panelLine` formats every value on the sheet with a size of 20, and one of them is the player's name. A
  name of 18 plain letters and then `é` is 20 bytes, so C keeps half of the `é` and Java drops it. C also builds object
  names in buffers as small as 80 bytes, and names such as `'Andúril'` have accents, but no Java code does that yet.
  `TextOut.java` calls `vstrnfmt` twice, with a size of 1024, and `HandlersHolder.fmtTitle` calls `strCpy` on the
  class title and the shape name, with a size of 32. The longest of those in the shipped data is 12 letters.
- **Revisit:** if a caller ever needs exactly the bytes C keeps.
- **Pinned by:** `StringUtilsTest.aCharacterThatDoesNotFitIsDroppedHereWhereCKeepsHalf`, and
  `theBoundsCountBytesNotCharacters` for the cases that agree.
- **Accepted:** 2026-12-29, from the `/port StringUtils.java` pass.

## String comparison and characters

### `strICmp` and `strNICmp` sort accented letters after ASCII, where C sorts them before

- **Java:** `StringUtils.strICmp` and `StringUtils.strNICmp`. **C:** `my_stricmp` and `my_strnicmp` (`z-util.c`).
- **Differs:** C stores each upper-cased byte in a `char`, which is signed on the usual builds, so every byte of an
  accented letter is negative and sorts before all of ASCII. Java compares characters, so an accented letter sorts
  after all of ASCII. Whether two ASCII strings match, and their order, is the same in both.
  - `strICmp("é", "a")`    C is negative, Java is positive
  - `strNICmp("é", "a", 1)`    C gives -1, Java is positive
- **Checked:** the C results by compiling and running the real functions on 2026-12-29.
- **Why accepted:** the order comes from the sign of a C `char`, which differs between machines, and is not a game rule.
- **Reach:** none from shipped data. The data files do hold accented names, in `artifact.txt` and `monster.txt` among
  others, but the only place C sorts with either function is `compare_shape_names` (`ui-knowledge.c`), and `shape.txt`
  is all ASCII. The other name sorts in `ui-knowledge.c` use `strcmp`, which this entry does not cover.
- **Revisit:** if a shape is ever given an accented name, or something new is sorted with these methods.
- **Pinned by:** `StringUtilsTest.anAccentedLetterSortsAfterAsciiHereWhereCSortsItBefore`.
- **Accepted:** 2026-12-29, from the `/port StringUtils.java` pass.

### `strCap` capitalizes an accented first letter, where C leaves it alone

- **Java:** `StringUtils.strCap`. **C:** `my_strcap` (`z-util.c`).
- **Differs:** C passes the first byte to `toupper`. In UTF-8 an accented letter is two bytes or more, and `toupper`
  changes none of them, so the letter stays as it is. Java looks at the whole character and capitalizes it. ASCII
  letters come out the same in both.
  - `strCap("éa")`    C `éa`, Java `Éa`
  - `strCap("ea")`    C `Ea`, Java `Ea`
- **Checked:** the C results by compiling and running the real function in a UTF-8 locale on 2026-12-29.
- **Why accepted:** a capital is what the method is for. C misses it only because it works a byte at a time.
- **Reach:** none today. There are two callers. `NameCreator.playerRandomName` makes its names of `a` to `z`, and
  `HandlersHolder.fmtTitle` capitalizes the shape name, which is ASCII for every shape in `shape.txt`. C also capitalizes the login name, in `main.c`,
  which could start with one.
- **Revisit:** when the default player name is ported, as it is also used for the savefile name.
- **Pinned by:** `StringUtilsTest.strCapCapitalizesAnAccentedLetterHereWhereCLeavesIt`.
- **Accepted:** 2026-12-29, from the `/port StringUtils.java` pass.

### `isPrint` refuses every number above Unicode, where C accepts some

- **Java:** `StringUtils.isPrint`. **C:** `utf32_isprint` (`z-util.c`).
- **Differs:** C picks the plane with `(v & 0xff0000) >> 16`, which ignores the top byte of the number. So a number from
  0x1000000 up is judged by its lower three bytes, and can pass as printable. Java refuses everything above 0x10FFFF.
  - `isPrint(0x1000041)`    C true, Java false
  - `isPrint(0x110000)`    C false, Java false
- **Checked:** the C results by compiling and running the real function on 2026-12-29.
- **Why accepted:** these numbers are not Unicode code points. C's own comment on its `default` case says such a value
  is not valid, so the ones it lets through are an oversight.
- **Reach:** none. No character has a number that large.
- **Revisit:** if a key code is ever given a flag in its top byte and then passed to `isPrint`.
- **Pinned by:** `StringUtilsTest.isPrintRefusesANumberAboveUnicodeHereWhereCIgnoresItsTopByte`.
- **Accepted:** 2026-12-29, from the `/port StringUtils.java` pass.

## Where C crashes, Java throws

### Every input that crashes C is refused in Java with a message that names the line

- **Java:** the assembler or grammar for the file in question throws a `DataFileParseException` or, for a syntax error,
  a `ParseCancellationException`. **C:** an `assert`, a `strcmp` on a null pointer or a write through one.
- **Differs:** C has no defined behaviour for these inputs: the game aborts, or the process faults, usually with no
  message that points at the data file. Java ends the load with an error that quotes the line and the file.
- **Rule:** decided 2026-11-18. Wherever C crashes on a data file, Java throws. Do not try to copy the crash, and do not
  load the record in some invented way. Each case still gets its own entry, so the list of them is findable, and its own
  `...HereWhereCCrashes` pin.
- **Cases so far:** a directive ahead of the first `name:` in `quest.txt` (above); a `resist:` ahead of `effect-type:` in
  `blow_effects.txt` and a directive ahead of the first `name:` there (see "Blow effect"); a `cycle-color:` ahead of any
  `cycle:` in `visuals.txt`, which `docs/grammar_issues.md` says dereferences a null `cycles[0]` (Java refuses it,
  re-checked 2026-12-12 and pinned by `VisualsReaderTest.aCycleColourBeforeAnyCycleIsAHardErrorHereWhereCCrashes`); a `weight:`, `cost:`, `graphics:` (and, on a light, `act:` or `time:`) line on a numeric `base-object:`
  sval that names no kind in `artifact.txt` (see "Artifact"); a `dice:` or `expr:` ahead of the first `name:` in
  `chest_trap.txt` (see "Chest trap").
- **Not covered:** an unresolved `fallback:` in `summon.txt`, which is "Summon" above. C's `strcmp(name, NULL)` is
  undefined behaviour and Java keeps the record instead of throwing. That entry predates this rule; decide whether to
  make it throw. Also a colour tag of 16 letters or more, which is "Coloured text" above: Java prints it in white, by a
  ruling of 2026-12-31.
- **Reach:** none from shipped data, by definition: the shipped files load in C.
- **Accepted:** 2026-11-18.

## Put off until later, accepted for now

Deviations you have accepted for the time being, with the fix agreed in principle and deferred. Each one is a real gap
to close, not a permanent choice, so it is worth a line in `docs/ROADMAP.md` too. The entries use the same fields as
above, and **Later** says what the fix is. When one is fixed, delete the entry and its pinning test's `WhereC` name.
Move an entry up into its own section instead if you decide to keep the deviation for good.

No entries at present. The World entry (a level, up or down name made only of digits) was closed on 2026-11-22 and
taken out; see `Old Docs/Issue_Approach_Order.md`, 7i.

## Pending your decision

- The five `objDescNameFormat` divergences (Part G; `docs/ItemObject_round2/part_G.md`). All unreachable from shipped
  data; four are already in the Javadoc and the fifth (a `~` inside a kept `|x|y|` alternative) is new. Not accepted
  until you say so.

## Call to action

- Say which of the pending `objDescNameFormat` cases to accept, and I will move them into the ItemObject section.
- Check `docs/ItemObject_round2/summary.md` item 4: it now carries both `ACCEPTED` and `FIXED` as its **Result**, and
  they cannot both be true.
