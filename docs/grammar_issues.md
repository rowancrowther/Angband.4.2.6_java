# Grammar issues

*Reorganised 2026-11-25: every entry that is closed, accepted or parked now carries a CLOSED stamp and sits under "Closed entries" at the foot of the file. The entries under "Open entries" each have a Status paragraph that says which of their differences are still live and which test pins them. Cross-references that say "above" or "below" were written before the move and may now point the other way.*

Differences between the ANTLR grammars and the C data-file parsers they replace. All grammar paths are under
`src/main/java/uk/co/jackoftradesltd/backend/parser/grammars/`.

# Open entries

Each entry below has at least one difference between the grammar and the C parser that is still live. The Status paragraph under its heading is the state of 2026-11-25; the sections after it are the state when the entry was found.

## `SummonLexer.g4`: `msgt:` and `race-flag:` values must be upper-case identifiers, `uniques:` is decimal-only

Found 2026-10-17 during `/port backend/parser/SummonReader.java`. Partly fixed.

**Status 2026-11-25.** The `msgt:` half is closed (stamp below). One difference is open: `INTEGER` in `SummonLexer.g4` is decimal digits with an optional minus, so `uniques:0x1` is a lexer error where C reads base 0. Pinned since 2026-12-12 by `aHexUniquesNumberIsRefusedHereWhereCReadsBaseZero` in `SummonReaderTest`. The upper-case-only `race-flag:` name is not a difference, because C compares it with `streq`. **Corrected 2026-12-23:** colons around it are. C reads the value with `strtok(sp, ":")`, so `race-flag:UNDEAD:x`, `race-flag:UNDEAD:` and `race-flag::UNDEAD` all load as `UNDEAD`, and `uniques::1` reads as 1; Java gives a syntax error for all four. Pinned by `aColonAroundARaceFlagIsRefusedHereWhereCSkipsOrCutsAtIt` and `aLeadingColonBeforeAUniquesNumberIsRefusedHereWhereCSkipsIt` in `SummonReaderTest`, and parked with the `strtok` helper in `Parked.md`. A field after the `uniques:` number is the accepted "Numbers in every data file" deviation.

- C reads `msgt:` and `race-flag:` as `sym`, which `parser_parse` tokenizes on `:` and nothing else. The lexer's
  `FLAG` token is `('A'..'Z') ('A'..'Z' | '_' | '0'..'9')*`, so `msgt:sum_monster` and `msgt:12` are lexer errors and
  the whole file loads as nothing. C accepts both through `message_lookup_by_name` (case-insensitive, and a number
  below `MSG_MAX`). `SummonReaderTest.lowerCaseMessageTypeIsAHardErrorHereWhereCMatchesCaseInsensitively` and
  `numericMessageTypeIsAHardErrorHereWhereCAcceptsAMessageNumber` pin this.
  [<span style="color:#006400">**CLOSED**</span> 26-11-20: the `msgt:` half only. `msgt:` now pushes `MSGT_FREE_TEXT` in `SummonLexer.g4` and reads one `STRING_NO_COLON` (renamed `MSGT_STRING` the same day)
  (the rest of the line), and `SummonAssembler.assemble` drops leading colons and cuts the value at the next colon before
  `MessageType.lookupByName`, as `strtok(cline, ":")` does for a `sym`. Checked on 38 values in three layouts (mid-record, last
  line with and without a final newline): `sum_monster`, `20`, `+20`, `-0`, `152`, `MAX`, `SUM_MONSTER:x`, `::SUM_MONSTER` and
  `20:x` load; `153`, `-1`, `20x`, `0x14`, `NONE`, `SUM_MONSTER ` (blank kept), `:` and `:x` are refused. The two old pins were
  rewritten as `lowerCaseOrNumericMessageTypesLoadAsInC` and `aMessageTypeAsTheLastLineWithNoFinalNewlineLoadsAsInC`, with
  `aNumberOutsideTheMessageRangeOrWithTrailingTextIsRefusedAsInC`, `aBlankInsideAMessageTypeNameIsKeptAndRefusedAsInC`,
  `aColonEndsTheMessageTypeAndTheRestOfTheLineIsIgnoredAsInC`, `leadingColonsBeforeAMessageTypeAreSkippedAsInC` and
  `aMessageTypeWithNoTokenBetweenItsColonsIsRefusedAsInC` in `SummonReaderTest`. The `race-flag:` and `uniques:` bullets below
  are unchanged and still open. The bullet above describes the state before the fix.]
  **Update 26-12-27:** `MessageType.lookupByName` now takes a name in capitals only, by choice, so `sum_monster` is refused again where C
  accepts it ("Enum lookups" in `docs/Accepted_Deviations.md`). Numbers load as before.
  `lowerCaseOrNumericMessageTypesLoadAsInC` is split into `aMessageTypeNotInCapitalsIsRefusedHereWhereCAcceptsIt` and
  `numericMessageTypesLoadAsInC`.
- C reads `uniques:` as `int`, with `strtol` in base 0. `SummonLexer.g4:89-90` `INTEGER` is `'-'? ('0'..'9')+`, so
  `uniques:0x1` is a lexer error, and a trailing field (`uniques:1:x`, which C ignores) is too. The meaning of the
  values the lexer does accept is in `docs/Assembler_Issues.md`.
- `race-flag:` names are compared with `streq` in C (`lookup_flag`), so the upper-case-only token costs nothing there.
  The colons are a difference; see the correction in the status line above.
- None on the shipped data, which uses upper-case names and `0`/`1` only.

## `MonsterLexer.g4`: `plural:`, `flags:` and `flags-off:` cannot be empty, and flag and spell lists must be `CODE | CODE`

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. Partly fixed.

**Status 2026-11-25.** `flags:`, `flags-off:` and `spells:` closed with Stage 7d: any run of blanks and bars separates codes, and a bare `flags:` or `flags-off:` loads with no flags (`anyRunOfBlanksAndBarsSeparatesFlagsAsInC`, `anyRunOfBlanksAndBarsSeparatesFlagsOffAsInC`, `anyRunOfBlanksAndBarsSeparatesSpellsAsInC`, `aBareFlagsOrFlagsOffLineLoadsWithNoFlagsAsInC` in `MonsterReaderTest`). A bare `spells:` that loads empty where C refuses it is parked (`aBareSpellsLineLoadsWithNoSpellsHereWhereCRefusesIt`, `Parked.md`). One difference is open: an empty `plural:` is a hard error where C takes it as no plural, pinned by `anEmptyPluralIsAHardErrorHereWhereCTakesItAsNoPlural`.

- `init_parse_monster` registers `plural`, `flags` and `flags-off` as `?str`. `parse_monster_plural` leaves
  `race->plural` NULL for an empty value, and `parse_monster_flags` and `parse_monster_flags_off` return without error
  when there is no value. Lists are split with `strtok(flags, " |")`, so a space separates codes as well as a bar. This
  holds for `spells:` too, which is `str` (the value is required) but split the same way.
- `MonsterLexer.g4`: `STRING` needs at least one character, `FLAG` is one code and `FLAG_OR` is a bar with an optional
  space either side. `MonsterGrammar.g4`, rules `flags`, `flagsOff` and `spells`, need a `FLAG` straight after the colon.
- So `plural:`, `flags:` and `flags-off:` with nothing after them, and `flags:MALE FEMALE`, are syntax errors here and
  load in C. `MonsterReaderTest.anEmptyPluralIsAHardErrorHereWhereCTakesItAsNoPlural`,
  `anEmptyFlagsValueIsAHardErrorHereWhereCAcceptsIt` and
  `spaceSeparatedFlagsAreAHardErrorHereWhereCSplitsOnSpaceToo` pin this.
- None on the shipped data, which writes every list as `CODE | CODE` and never leaves a value empty. Same shape as the
  `MonsterBaseLexer.g4` and `PitLexer.g4` flag-list entries above, whose fix sections apply here too.

## `ProjectionLexer.g4`: a blank after the `code:` or `msgt:` value is dropped, C keeps it and rejects the line

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. Not fixed for `code:`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: the `msgt:` half only. `msgt:BR_ACID `, ` BR_ACID`, `BR_ACID :x` and `: BR_ACID` are now refused as C refuses them, because `MSGT_FREE_TEXT` keeps the blank in the value; see `aBlankInsideAMsgtNameIsKeptAndRefusedAsInC`. `code:ACID ` still loads, because `code:` still reads through `FLAG_MODE`, and is pinned by `aBlankAfterTheCodeValueIsDroppedWhereCKeepsItAndRejectsTheLine` (the old `aBlankAfterCodeOrMsgtIsDroppedWhereCKeepsItAndRejectsTheLine` is split into the two). The bullets below describe both halves as they stood before the fix.]

- C keeps a trailing blank in a `str` or `sym`. `code:ACID ` is not `element_names[0]` (`PARSE_ERROR_ELEMENT_NAME_MISMATCH`), and
  `msgt:BR_ACID ` matches no name (`PARSE_ERROR_INVALID_MESSAGE`).
- After a `FLAG` the `EOL` rule from `imports/CommentsAndEol.g4` takes the blanks before the newline, so both lines load
  cleanly in Java. Java accepts what C rejects.
- `type:` and `color:` keep the blank in Java as C does (`element ` is no longer an element; `Slate ` is White), so the two
  directives that read through `FLAG_MODE` are the only ones that differ.
- `ProjectionReaderTest.aBlankAfterCodeOrMsgtIsDroppedWhereCKeepsItAndRejectsTheLine` and `aBlankAfterATypeOrColourIsKeptAsCKeepsIt`
  pin the two sides.
- None on the shipped data.

## `FlavourGrammar.g4` and `FlavourLexer.g4`: a bare `kind:`, a leading flavour, a colon in a description, a trailing colon, an indented line and text after the glyph differ from C

Found 2026-10-18 during `/port backend/parser/FlavourReader.java`. Partly fixed.

**Status 2026-11-25.** A bare `kind:`, an indented line, an empty file, a colon in the description and a trailing colon after the colour all load as in C (stamp below, `aKindWithNoFlavoursLoadsAsInC`, `anIndentedLineLoadsAsInC`, `anEmptyFileLoadsNothingAsInC`, `aTrailingColonAfterTheColourLoadsWithNoTextAsInC` in `FlavourReaderTest`), and the header no longer cites a C line number. Text after the glyph is the accepted deviation (`textAfterTheGlyphIsRefusedByTheAssemblerHereWhereCIgnoresIt`). One difference is open: a `flavor:` before any `kind:` is a hard error where C accepts it, pinned by `aFlavourBeforeAnyKindIsAHardErrorHereWhereCAcceptsIt`. **Update 2026-12-18:** a `fixed:` line with no description, found that day, now loads as in C (stamp below), pinned by `aFixedLineWithNoDescriptionHasNullTextAsInC`.

### What C does

- `parse_flavor_kind` in `init.c` only sets the static `flavor_tval` and `flavor_glyph`, so a `kind:` line with no `flavor:` or
  `fixed:` under it is accepted. A `flavor:` line before any `kind:` is accepted too, with both statics still zero.
- `desc` is a `str`, and `parser_parse` in `parser.c` does not tokenize a `str`, so `flavor:2:Green:A: B` has the description
  `A: B`. With nothing after the last colon, as in `flavor:2:Green:`, there is no token for the optional `desc`, so the line is a
  flavour with no description.
- `fixed:` is registered as `fixed uint index sym sval sym attr ?str desc`, so its description is optional too. In
  `parse_flavor_flavor` in `init.c`, `f` comes from `mem_zalloc` and `f->text` is set only `if (parser_hasval(p, "desc"))`, so
  both `fixed:1:Plain Gold:Yellow` and `fixed:1:Plain Gold:Yellow:` give a fixed flavour with `NULL` text. For the second,
  `strtok(sp, "")` in `parser_parse` returns `NULL` on the empty rest of the line.
- `glyph` is a `char`: `parser_parse` takes one character, skips a colon after it, and ignores the rest of the line, so
  `kind:ring:=:extra` has the glyph `=`. A second character that is not a colon is `PARSE_ERROR_FIELD_TOO_LONG`.
- `parser_parse` skips leading whitespace, so an indented directive is read.
- An empty file ends with an empty `flavors` list.

### What Java does

- The `section` rule in `FlavourGrammar.g4` is `kind` then `fixedOrFlavourBlock`, which is one or more flavours, and the `file`
  rule is one or more sections after the header. A bare `kind:`, a leading `flavor:` and `record-count:0` with no sections are
  hard errors, and so the whole file gives no items.
- [<span style="color:#006400">**CLOSED**</span> 26-11-22] The colon in a description and the trailing colon: `FlavourLexer.g4` now has a mode per field, so the description is read from the last colon to the end of the line and the `flavour` rule takes it as optional. Text after the glyph's colon is no longer a syntax error either: the glyph is read to the end of the line and `FlavourKindAssembler` refuses `=:extra`, which is accepted (`Accepted_Deviations.md`, "Flavour").
- [<span style="color:#006400">**CLOSED**</span> 26-12-18] A `fixed:` line with no description: found 2026-12-18 during the `FlavourParseRecord.java` onceover. The `fixed` rule in `FlavourGrammar.g4` required `FT_COLON FL_STRING` and `FIXED_THIRD` in `FlavourLexer.g4` had no end-of-line rule, so `fixed:1:Plain Gold:Yellow` was a syntax error. `FIXED_THIRD` now has `FT_EOL`, and the `fixed` rule takes `(FT_COLON (FL_STRING)?)?` with `text` starting at `null`, as the `flavour` rule does. Run through the regenerated parser on 2026-12-18: with no colon, with a trailing colon, and at end of file without a newline, the text is `null`; `A: B` is kept whole. Pinned by `aFixedLineWithNoDescriptionHasNullTextAsInC` in `FlavourReaderTest`, over both the no-colon and the trailing-colon form.
- `CommentsAndEol.g4` is shared, and does not skip indentation. The gap is written up under `RealmGrammar.g4` and `RealmLexer.g4`.
- Both `.g4` headers cite `src/init.c:4242-4249` for the directive table; `init_parse_flavor` has moved since, and no line number
  should be recorded.
- `FlavourReaderTest.aFlavourBeforeAnyKindIsAHardErrorHereWhereCAcceptsIt` pins the one that is still open. The bare-`kind:`, indented-line and empty-file pins are now `aKindWithNoFlavoursLoadsAsInC`, `anIndentedLineLoadsAsInC` and `anEmptyFileLoadsNothingAsInC`. `aColonInTheDescriptionIsKeptInTheTextAsInC`, `aTrailingColonAfterTheColourLoadsWithNoTextAsInC` and `textAfterTheGlyphIsRefusedByTheAssemblerHereWhereCIgnoresIt` pin the colon and glyph cases.
- None on the shipped data: eight blocks, each with flavours, no colon in any description, no indentation. A description with a
  colon is the one most likely to be written by hand.

## `HistoryGrammar.g4` and `HistoryLexer.g4`: a chart with no phrase, a second phrase, a negative chart, text after the roll and indentation differ from C

Found 2026-10-18 during `/port backend/parser/HistoryReader.java`. Partly fixed.

**Status 2026-11-25.** Closed: a chart with no phrase, a second `phrase:` line, a negative chart, an indented line and a file with no records (`aChartWithNoPhraseBetweenTwoRecordsLoadsAsInC`, `aSecondPhraseLineIsJoinedAsInC`, `aNegativeChartNumberStopsTheLoadAsInC`, `anIndentedLineLoadsAsInC`, `aFileWithNoRecordsLoadsNothingAsInC` in `HistoryReaderTest`). A chart repeated with a different successor is accepted (`Accepted_Deviations.md`, "History"). Two differences are open: text after the roll (`textAfterTheRollIsAHardErrorHereWhereCIgnoresIt`) and a hexadecimal roll (`aHexRollIsAHardErrorHereWhereCReadsItInBaseSixteen`).

### What C does

- `init_parse_history` registers `chart uint chart int next int roll` and `phrase str text`. `parse_history_chart` makes a new
  entry for every `chart:` line, and `parse_history_phrase` does `string_append` onto the newest entry, so a chart line with no
  phrase gives an entry with NULL text and a second `phrase:` line is joined onto the first.
- `parser_parse` in `parser.c` tokenizes the int fields on `:` and reads each with `strtol`/`strtoul` base 0 without checking where
  it stopped, so the text after the last field is dropped (`chart:1:0:10:extra` and `chart:1:0:10abc` both read roll 10), `0x10` is
  16 and `010` is 8. A `uint` with a leading `-` is `PARSE_ERROR_NOT_NUMBER`. Leading whitespace on a line is skipped. An empty
  `phrase:` is `PARSE_ERROR_MISSING_FIELD`. A file with no charts is accepted.

### What Java does

- The `record` rule in `HistoryGrammar.g4` is exactly one `chart` then one `phrase`, and `file` is one or more records after the
  header. A chart line with no phrase, a second `phrase:` line and a header with no records are hard errors, so the whole file
  gives no items.
- `INTEGER` in `HistoryLexer.g4` is an optional `-` and decimal digits, so `chart:-1:0:100` reaches the assembler as chart -1 where
  C rejects it, and anything after the roll (`:extra`, `abc`) or a hex roll is a hard error where C reads it.
- `CommentsAndEol.g4` is shared, and does not skip indentation. The gap is written up under `RealmGrammar.g4` and `RealmLexer.g4`.
- An empty `phrase:` is a hard error here as in C, and a phrase keeps its colons, leading spaces and trailing spaces, as C's `str`
  field does.
- `HistoryReaderTest.aChartWithNoPhraseBetweenTwoRecordsIsAHardErrorHereWhereCAcceptsIt`,
  `aSecondPhraseLineIsAHardErrorHereWhereCAppendsItToTheEntry`, `aNegativeChartNumberLoadsHereWhereCRejectsIt`,
  `textAfterTheRollIsAHardErrorHereWhereCIgnoresIt`, `aHexRollIsAHardErrorHereWhereCReadsItInBaseSixteen`,
  `anIndentedLineIsAHardErrorHereWhereCSkipsLeadingWhitespace` and
  `aHeaderWithNoRecordsIsAHardErrorHereWhereCAcceptsAnEmptyFile` pin them.
- None on the shipped data: 165 unindented chart/phrase pairs, each chart line ending at the roll. A phrase split over two
  `phrase:` lines is the one most likely to be written by hand.

## `PlayerRaceGrammar.g4` and `PlayerRaceLexer.g4`: a race with only a name, a file with no races, space-separated flags and values, and text after a number differ from C

Found 2026-10-18 during `/port backend/parser/PlayerRaceReader.java`. Partly fixed.

**Status 2026-11-25.** Closed: a race with only a name, a file with no races, space-separated flags and values, empty flag lines and indented lines (`aNameOnlyRaceLoadsAsInC`, `aFileWithNoRacesLoadsNothingAsInC`, `aLeadingOrTrailingDelimiterOnEveryRaceListLoadsAsInC`, `anEmptyFlagLineLoadsTheRaceWithNoFlagsAsCDoes`, `anIndentedLineLoadsAsInC` in `PlayerRaceReaderTest`). A bare `values:` that loads empty where C refuses it is parked (`aBareValuesLineLoadsWithNoValuesHereWhereCRefusesIt`, `Parked.md`). Two differences are open: text after a number (`textAfterANumberIsAHardErrorHereWhereCIgnoresIt`) and a hexadecimal number (`aHexNumberIsAHardErrorHereWhereCReadsItInBaseSixteen`).

**Update 2026-12-21.** A leading plus sign on a number, found during `/port backend/parser/playerrace/PlayerRaceParseRecord.java`, is [<span style="color:#006400">**CLOSED**</span> 26-12-21: `parser_parse` reads an `int` with `strtol(tok, &z, 0)` and a `uint` with `strtoul`, refusing only a leading `-`, so `exp:+5`, `history:+1` and `values:RES_FIRE[+1]` all read as 5, 1 and 1. `PlayerRaceLexer.g4` now has one `fragment INT` (`('-' | '+')? ('0'..'9')+`) that both `INTEGER` and `VALUE_INT` use, and the lexer was regenerated from it. Pinned by `aLeadingPlusOnAnyNumberLoadsAsInC` (every numeric field) and `aLeadingPlusInAResistFigureLoadsAsInC` in `PlayerRaceReaderTest`, and the full suite ran green (17,254 tests, 0 failures).] The text-after-a-number and hexadecimal differences stay open.

### What C does

- `parse_p_race_name` in `init.c` allocates a zeroed race, and none of the other handlers is required, so a `name:` line alone is a
  race with every field 0, no flags and a NULL history. A file with no `name:` line leaves `races` empty and loads without error.
- `parse_p_race_obj_flags`, `parse_p_race_play_flags` and `parse_p_race_values` split their text with `strtok(s, " |")`, so
  `obj-flags:SUST_STR REGEN` and `values:RES_ACID[1] RES_FIRE[1]` read both entries. An empty `obj-flags:` or `player-flags:` is
  accepted as no flags; an empty `values:` is `PARSE_ERROR_MISSING_FIELD`.
- `parser_parse` in `parser.c` reads each int with `strtol` base 0 and does not check where it stopped, so `hitdie:10abc` reads 10
  and `0x10` is 16. A `history:` is a `uint`, and a leading `-` is `PARSE_ERROR_NOT_NUMBER`. Leading whitespace on a line is skipped.

### What Java does

- `PlayerRaceGrammar.g4`: the `playerRace` rule is a `name` then one or more of the other lines, so `name:Empty` on its own is a
  syntax error, and the `file` rule is one or more races, so a header with no races is a syntax error too.
- `PlayerRaceLexer.g4`: `FLAG_OR` and `VALUE_OR` are an optional space, a `|`, and an optional space, so a space on its own between
  two flags or two values is a lexer error. An empty `values:` is a syntax error, as in C.
- `INTEGER` is an optional `-` or `+` and decimal digits (the `+` since 2026-12-21), so text after a number and a hex number are hard errors. `history:-1` is lexed
  and then dropped by the assembler as an unknown chart, which also rejects it.
- `CommentsAndEol.g4` is shared, and does not skip indentation. The gap is written up under `RealmGrammar.g4` and `RealmLexer.g4`.
- All of these are hard errors: nothing loads and the messages come back.
- `PlayerRaceReaderTest.aNameOnlyRaceIsAHardErrorHereWhereCAcceptsIt`, `aHeaderWithNoRacesIsAHardErrorHereWhereCAcceptsAnEmptyFile`,
  `objectFlagsSeparatedByASpaceAreAHardErrorHereWhereCSplitsOnSpaceToo`,
  `playerFlagsSeparatedByASpaceAreAHardErrorHereWhereCSplitsOnSpaceToo`,
  `valuesSeparatedByASpaceAreAHardErrorHereWhereCSplitsOnSpaceToo`, `textAfterANumberIsAHardErrorHereWhereCIgnoresIt`,
  `aHexNumberIsAHardErrorHereWhereCReadsItInBaseSixteen` and `anIndentedLineIsAHardErrorHereWhereCSkipsLeadingWhitespace` pin them.

### Impact

- None on the shipped data: all eleven races have a full set of lines, use `|` between flags and values, and have no text after a
  number. A flag list written with spaces alone is the one most likely to be written by hand.

## `PlayerClassGrammar.g4` and `PlayerClassLexer.g4`: a class with only a name, a file with no classes, a `magic:` with no book, a book with no spell, space-separated flags, an empty flag list and a repeated `magic:` differ from C

Found 2026-10-18 during `/port backend/parser/PlayerClassReader.java`. Partly fixed.

**Status 2026-11-25.** Closed: a class with only a name, a file with no classes, a `magic:` with no book, a book with no spell, an empty flag list, space-separated flags, a `dice:` with no effect and a repeated `magic:` (`aNameOnlyClassLoadsAsInC`, `aFileWithNoClassesLoadsNothingAsInC`, `aMagicLineWithNoBookLoadsAsInC`, `aBookWithNoSpellLineLoadsAsInC`, `aBareOrDelimiterOnlyClassFlagsLineLoadsEmptyAsInC`, `aDiceLineWithNoEffectIsDroppedAsInC`, `aRepeatedMagicLineIsRefusedAsInC` in `PlayerClassReaderTest`). A `magic:` after a zero-book `magic:` is parked (`aMagicLineAfterAZeroBookOneIsRefusedHereWhereCLoadsIt`, `Parked.md`). One difference is open: a line between `magic:` and its first `book:` is a hard error where C accepts it, pinned by `aTitleBetweenMagicAndItsFirstBookIsAHardErrorHereWhereCAcceptsIt`.

**Update 2026-12-12.** The order inside a book is closed: `bookBlock` now takes `book-graphics:`, `book-properties:`, `equip:` and the spell lines in any order and any number, as C does (`bookPropertiesAheadOfBookGraphicsLoadsAsInC`, `bookGraphicsAfterASpellLoadsAsInC`, `aRepeatedBookGraphicsLineTakesTheLastAsInC` in `PlayerClassReaderTest`). What stays open is a class directive between two books, or between two lines of one book, which is a hard error where C loads it (`aTitleBetweenTwoBooksIsAHardErrorHereWhereCAcceptsIt`).

### What C does

- `parse_class_name` in `init.c` allocates a zeroed class, and none of the other handlers is required, so a `name:` line alone is a
  class with every field 0. A file with no `name:` line leaves `classes` empty and loads without error.
- `parse_class_obj_flags` and `parse_class_play_flags` split their text with `strtok(s, " |")`, so `player-flags:NO_MANA SHIELD_BASH`
  reads both flags, and the argument is `?str`, so an empty `obj-flags:` or `player-flags:` is accepted as no flags.
- `parse_class_magic` accepts a `magic:` line followed by no `book:` line, and `parse_class_book` accepts `spells` 0 with no
  `spell:` line after it. Every directive other than `book:`, `book-graphics:`, `book-properties:`, `spell:` and the effect lines may
  fall anywhere in the class, including between `magic:` and its first `book:`.
- `parse_class_book_graphics`, `parse_class_book_properties` and `parse_class_spell` act on the latest book (`c->magic.books[c->magic.num_books - 1]`), so after a
  `book:` line they may come in any order and any number of times, and a second `book-graphics:` overwrites the first.
- A second `magic:` in the same class is `PARSE_ERROR_REPEATED_DIRECTIVE`.
- `parse_class_dice`, `parse_class_expr`, `parse_class_effect_yx` and `parse_class_effect_msg` return no error when the spell has no
  effect yet ("assume that this is human and not parser error").

### What Java does

- `PlayerClassGrammar.g4`: the `playerClass` rule is a `name` then one or more of the other lines, so `name:Empty` on its own is a
  syntax error, and the `file` rule is one or more classes, so a header with no classes is a syntax error too.
- `PlayerClassLexer.g4`: `FLAG_OR` is an optional space, a `|`, and an optional space, so a space on its own between two flags is a
  lexer error, and `FLAG_MODE` needs a `FLAG`, so an empty `obj-flags:` or `player-flags:` is a syntax error.
- `PlayerClassGrammar.g4`: `magicBlock` is `magic (bookBlock)*` and `bookBlock` is a `book:` line followed by any run of
  `bookGraphics`, `bookProperties`, `equip` and `spellBlock` in any order, so a `magic:` with no book, a book with no spell, and
  graphics, properties, `equip:` and spells in any order or repeated all load, with the last `book-graphics:` or `book-properties:` winning. A line of
  any other directive ends the block, so one between `magic:` and its first `book:`, or between two of a book's lines, is a syntax
  error once a `book:` or a book line follows it.
- `PlayerClassGrammar.g4`: each `magicBlock` in a class overwrites `magicInit`, so a second `magic:` with its own books replaces the
  first without an error.
- `PlayerClassGrammar.g4`: `spellBlock` takes `dice:` and its siblings only through the imported `effectBlock` rule, so one with no
  `effect:` before it is a syntax error.
- The name-only, flag, repeated `magic:` and `dice:` bullets above describe the grammar and lexer as they stood before the fixes of
  2026-11; the `magicBlock` bullet is current. Only the three differences below are live, and each refuses the file: nothing loads
  and the message comes back.
- Live, pinned in `PlayerClassReaderTest`: `aTitleBetweenMagicAndItsFirstBookIsAHardErrorHereWhereCAcceptsIt`,
  `aTitleBetweenTwoBooksIsAHardErrorHereWhereCAcceptsIt` and `aMagicLineAfterAZeroBookOneIsRefusedHereWhereCLoadsIt`.
- Closed, pinned as C behaviour: `aNameOnlyClassLoadsAsInC`, `aFileWithNoClassesLoadsNothingAsInC`,
  `anyRunOfBlanksAndBarsSeparatesClassFlagsAsInC`, `aBareOrDelimiterOnlyClassFlagsLineLoadsEmptyAsInC`,
  `aMagicLineWithNoBookLoadsAsInC`, `aBookWithNoSpellLineLoadsAsInC`, `aDiceLineWithNoEffectIsDroppedAsInC` and
  `aRepeatedMagicLineIsRefusedAsInC`.

### Impact

- None on the shipped data: all nine classes have a full set of lines, use `|` between flags, put `book:` straight after `magic:`
  and give every book at least one spell. A flag list written with spaces alone, and a `magic:` repeated by a copy and paste, are
  the two most likely to be written by hand; the second is the only one that is silently accepted.

## `TrapGrammar.g4`, `TrapLexer.g4` and `EffectBlock.g4`: a bare `name:`, a colon in the description, space-only and empty flags, the extra-effect lines, spaces in the dice and an unknown colour name differ from C

Found 2026-10-18 during `/port backend/parser/TrapReader.java`. Partly fixed.

**Status 2026-11-25.** Closed: a bare `name:`, a colon in the description, space-only and empty flags, `effect-yx-xtra:`, a `dice:`, `dice-xtra:` or `expr:` with no effect, both `effect-yx:` and `dice:` on one effect, `effect-msg:`, a negative `appear:` and an unknown colour name (`aNameWithNoDescriptionIsRefusedAsInC`, `aFileWithNoRecordsLoadsNothingAsInC`, `aBareOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC`, `aDiceLineInATrapWithNoEffectAtAllIsDroppedAsInC`, `anExprLineWithNoDiceBeforeItIsIgnoredAsInC`, `effectYxThenDiceOnTheSameEffectBothLoadAsInC`, `aNegativeAppearValueStopsTheLoadAsInC`, `anUnknownColourNameDrawsWhiteAsInC` in `TrapReaderTest`). A bare `save:` is parked (`aBareSaveLineLoadsWithNoSaveFlagsHereWhereCRefusesIt`) and a `dice:` of garbage before any effect is accepted (`aDiceLineOfGarbageBeforeAnyEffectIsAHardErrorHereWhereCIgnoresIt`). One difference is open: a space inside the visibility dice is a hard error where C skips it, pinned by `aSpaceInsideTheVisibilityDiceIsAHardErrorHereWhereCSkipsIt`.

### What C does

- `init_parse_trap` in `init.c` registers every line as its own handler. After `name:` they come in any order, and a record needs
  nothing but its `name:` line.
- `name` is `sym name str desc`, and a `str` takes the rest of the line, so `name:a:b: c` has the description `b: c`.
- `flags` is `?str flags` and `parse_trap_flags` runs `strtok(flags, " |")`, so the value may be missing, and a space alone
  separates two flags as well as `|`. `parse_trap_save_flags` splits `save` the same way.
- `parse_trap_effect_yx_xtra` sets the position of the last extra effect, and `parse_trap_dice`, `parse_trap_dice_xtra`,
  `parse_trap_expr` and `parse_trap_expr_xtra` return `PARSE_ERROR_NONE` without doing anything when there is no effect (or, for the
  two `expr` ones, no dice) to act on. `parse_trap_dice` and `parse_trap_expr` walk `t->effect`, so they reach the primary list even
  after an `effect-xtra:`.
- `effect-yx` and `dice` both act on the last effect, in either order.
- `init_parse_trap` registers no `effect-msg`, so C gives `PARSE_ERROR_UNDEFINED_DIRECTIVE`.
- `appear` is three `uint`s, and `parser_parse` rejects a leading minus.
- `visibility` is a `str` that `dice_parse_string` reads, and that function skips whitespace, so `2d10 M50` is `2d10M50`.
- `parse_trap_graphics` sends a colour longer than one character to `color_text_to_attr` in `z-color.c`, which compares with
  `my_stricmp` and answers white for a name it does not know.

### What Java does

- `TrapGrammar.g4`: `trapRecord` is a `name` then one or more of the other lines, so `name:a:b` on its own is a syntax error, and
  `file` is one or more records, so a header with no records is one too.
- `TrapLexer.g4`: in `DELIMITED_MODE`, `DELIMITED_STRING` stops at a colon, and `name` needs `DELIMITED_STRING DELIMITER_COLON
  DELIMITED_STRING`, so a colon in the description is a syntax error.
- `TrapLexer.g4`: `FLAG_OR` is an optional space, a `|` and an optional space, so a space on its own between two flags is a lexer
  error, and `FLAGS_MODE` needs a `FLAG`, so an empty `flags:` is a syntax error. `save:` takes the same path.
- `TrapGrammar.g4`: `effectXtraBlock` has no `effect-yx-xtra:`, and there is no token for it, so it is a syntax error. Every other
  line of the group reaches the grammar only through `effectBlock` (`EffectBlock.g4`) or `effectXtraBlock`, which open with
  `effect:` or `effect-xtra:`. A `dice:`, `dice-xtra:` or `expr:` with no effect of its own kind before it is a syntax error, and so
  is a `dice:` after an `effect-xtra:`. The `effectBlock` rule takes `effect-yx:` or `dice:` but not both, so both on one effect is
  a syntax error.
- `EffectBlock.g4`: `effectBlock` ends in an optional `effect-msg:`, so a trap accepts a directive C does not have.
- `TrapLexer.g4`: `DELIMITED_INTEGER` is `'-'? ('0'..'9')+`, so `appear:-1:-2:-3` loads as -1, -2 and -3.
- `EffectBlockLexer.g4`: `DICE_STRING_MODE` has no rule for whitespace inside the value, so `visibility:2d10 M50` is a lexer error.
- `AngbandDisplayCharacter.g4`: `COLOUR_VALUES` is built from C's colour characters and names, so `graphics:^:nonsense` is a lexer
  error. C loads it and draws white.
- All of these are hard errors except the negative `appear:` and `effect-msg:`: nothing loads and the messages come back.
- `TrapReaderTest.aNameOnlyRecordIsAHardErrorHereWhereCAcceptsIt`, `aHeaderWithNoRecordsIsAHardErrorHereWhereCAcceptsAnEmptyFile`,
  `aColonInTheNameDescriptionIsAHardErrorHereWhereCTakesTheRestOfTheLine`,
  `flagsSeparatedByASpaceAloneAreAHardErrorHereWhereCSplitsOnSpaceToo`,
  `saveFlagsSeparatedByASpaceAloneAreAHardErrorHereWhereCSplitsOnSpaceToo`, `anEmptyFlagsLineIsAHardErrorHereWhereCAcceptsIt`,
  `effectYxXtraIsAHardErrorHereWhereCAcceptsIt`, `aDiceLineBeforeAnyEffectIsAHardErrorHereWhereCIgnoresIt`,
  `aDiceXtraLineBeforeAnyExtraEffectIsAHardErrorHereWhereCIgnoresIt`, `anExprLineWithNoDiceBeforeItIsAHardErrorHereWhereCIgnoresIt`,
  `aDiceLineAfterAnExtraEffectIsAHardErrorHereWhereCReachesThePrimaryEffect`,
  `effectYxAndDiceOnTheSameEffectAreAHardErrorHereWhereCTakesBoth`, `effectMsgIsAcceptedHereWhereCHasNoSuchDirective`,
  `aNegativeAppearValueLoadsHereWhereCRejectsIt`, `aSpaceInsideTheVisibilityDiceIsAHardErrorHereWhereCSkipsIt` and
  `anUnknownColourNameIsAHardErrorHereWhereCDrawsItWhite` pin them.
- [<span style="color:#006400">**CLOSED**</span> 26-11-09] The `effect-yx` and `dice` on one effect pin: `effectYxAndDiceOnTheSameEffectAreAHardErrorHereWhereCTakesBoth` is now
  `TrapReaderTest.effectYxThenDiceOnTheSameEffectBothLoadAsInC`, with `diceThenEffectYxOnTheSameEffectBothLoadAsInC`
  for the other order. The other pins in the list stay open.

### Impact

- None on the shipped data: all forty records have a full set of lines, a colon-free description, `|` between flags, every
  `dice:` straight after its `effect:`, and a colour from C's table.
- A flag list written with spaces alone and a description with a colon are the two most likely to be written by hand, and both
  lose the whole file.
- A modded file with `effect-msg:` or a negative `appear:` loads in Java and is rejected by C.
- Indentation is the shared `CommentsAndEol.g4` gap under "Leading whitespace on a line" above;
  `TrapReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent` pins it for `TrapLexer`.
- `EffectBlock.g4` is shared; the `MonsterSpellGrammar.g4`, `ActivationsGrammar.g4` and `ShapeGrammar.g4` entries above describe the
  same block.

## `PlayerPropertyGrammar.g4` and `PlayerPropertyLexer.g4`: a fixed line order, a required `name:`, repeated and split lines, an unknown `type:`, narrow `bindui:` symbols and base-10 numbers differ from C

Found 2026-10-18 during `/port PlayerPropertyReader.java`. Updated 2026-11-19: the fixed line order, the required `name:`, the
repeated `code:`, `name:` and `value:`, the split `desc:`, the empty file and indentation are <span style="color:#006400">**CLOSED**</span>
(Stage 7a of `Old Docs/Issue_Approach_Order.md`): `property` in `PlayerPropertyGrammar.g4` is now `type (code | bindUI | name | desc | value)*`
and `file` is `property* EOF`. Pinned by `aBindingAfterTheNameLoadsAsInC`, `aDescBeforeTheNameLoadsAsInC`,
`aValueBeforeTheDescLoadsAsInC`, `aRecordWithNoNameLoadsWithAnEmptyNameHereWhereCHasNull`, `aRepeatedNameKeepsTheLastAsInC`,
`aRepeatedValueKeepsTheLastAsInC`, `aRepeatedCodeKeepsTheLastAsInC`, `aDescSplitByAnotherLineIsAppendedAsInC`,
`backToBackDescLinesAreAppendedAsInC`, `bindingsSplitByAnotherLineAreBothKeptInFileOrder`, `aFileWithNoRecordsLoadsNothingAsInC` and
`anIndentedDirectiveLoadsAsInC` in `PlayerPropertyReaderTest`. The unknown `type:`, the narrow `bindui:` symbols and tags, and the
base-10 numbers are not fixed. The stale header note is also fixed. The "What Java does" bullets below that describe the old order,
the required `name:`, the repeats, the split `desc:`, the record count and the header note are the state of 2026-10-18.

**Status 2026-11-25.** Beyond the 2026-11-19 update below, the narrow `bindui:` symbols and tags are closed: an upper-case name, a hyphen, an underscore in a tag and a lower-case tag all load (`anUpperCaseBindingNameLoadsAsInC`, `aBindingNameWithAHyphenLoadsAsInC`, `aBindingTagWithAnUnderscoreLoadsAsInC`, `aLowerCaseBindingTagLoadsAsInC` in `PlayerPropertyReaderTest`). Three differences are open: an unknown `type:` (`anUnknownTypeIsAHardErrorHereWhereCTakesAnyText`), a hexadecimal `value:` (`aHexadecimalValueIsAHardErrorHereWhereCReadsBaseZero`) and text after the `value:` number (`textAfterTheValueNumberIsAHardErrorHereWhereCIgnoresIt`). The "(note 1)" that the header comment of `PlayerPropertyGrammar.g4` cited, which matched no numbered note in `PlayerPropertyAssembler.java`, was removed on 26-11-25, so "The stale header note is also fixed" below is now true.

### What C does

- `init_parse_player_prop` in `init.c` registers `type`, `code`, `desc`, `name`, `value` and `bindui` as six handlers. After a `type:` they
  come in any order, any number of times, and a record needs nothing but its `type:` line.
- `parse_player_prop_code`, `parse_player_prop_name` and `parse_player_prop_value` overwrite their field, so a repeat keeps the last.
  `parse_player_prop_desc` calls `string_append`, so `desc:` lines add on to each other wherever they sit in the record.
- `type` is `str`, so `parse_player_prop_type` stores any text. `finish_parse_player_prop` treats everything but `element` as one property.
- `bindui` is `sym ui int aux sym uival`, and `parser_parse` in `parser.c` splits a `sym` or `int` on `:` and takes it whole, so `ui` can
  be any text without a colon, `<HOLY_ORB>` or lower case included.
- An `int` is read with `strtol(tok, &z, 0)` and only `z == tok` is an error. `0x3` is 3, `010` is 8 and `1x` is 1.
- Leading whitespace on a line is skipped.
- An empty `name:` or `desc:` has no field for `strtok`, so it is `PARSE_ERROR_MISSING_FIELD`, a hard error.

### What Java does

- `PlayerPropertyGrammar.g4`: `property` is `type`, an optional `code`, `bindUI`, `name`, an optional `desc` and an optional `value`, in that
  order. A `bindui:` after the `name:`, a `desc:` before it and a `value:` before the `desc:` are syntax errors.
- A record with no `name:` is a syntax error, and so is a second `code:`, `name:` or `value:`. The `desc` rule is a run of `DESC STRING`, so
  a `desc:` that has another line between it and the last is a syntax error where C appends it.
- `file` is `recordCount` and one or more `property`, so `record-count:0` with no records is a syntax error where C loads an empty file.
- `PlayerPropertyLexer.g4`: `TYPE_VALUE` is `player`, `object` or `element`, so any other `type:` is a syntax error.
- `LCASE` is `[a-z0-9_]+` and `TAG` is `<` and upper-case letters only, so `bindui:A_B`, `bindui:a-b`, `bindui:a_b<dark>` and
  `bindui:a_b<HOLY_ORB>` are lexer errors. The last matters for a modded file: `HOLY_ORB` is a real element.
- `INTEGER` is `'-'? [0-9]+`, so `value:0x3` and `value:1x` are syntax errors.
- Indentation is the shared `CommentsAndEol.g4` gap under "Leading whitespace on a line" above.
- All of these are hard errors: nothing loads and the messages come back. An empty `name:` or `desc:` and a `value:` or `aux` that is not a
  number are hard errors in both.
- The comment at the top of both `.g4` files is stale: its note 1 says `property` matches `bindui` with `?`, but the rule is `bindUI`, which
  is `binduiEntry*`, so several `bindui:` lines in a row load. It also cites C line numbers.
- `PlayerPropertyReaderTest.aBindingAfterTheNameIsAHardErrorHereWhereCAcceptsAnyOrder`,
  `aDescBeforeTheNameIsAHardErrorHereWhereCAcceptsAnyOrder`, `aValueBeforeTheDescIsAHardErrorHereWhereCAcceptsAnyOrder`,
  `aRecordWithNoNameIsAHardErrorHereWhereCAcceptsIt`, `aRepeatedNameIsAHardErrorHereWhereCKeepsTheLast`,
  `aRepeatedValueIsAHardErrorHereWhereCKeepsTheLast`, `aRepeatedCodeIsAHardErrorHereWhereCKeepsTheLast`,
  `aDescSplitByAnotherLineIsAHardErrorHereWhereCAppendsIt`, `aHeaderWithNoRecordsIsAHardErrorHereWhereCAcceptsAnEmptyFile`,
  `anUnknownTypeIsAHardErrorHereWhereCTakesAnyText`, `anUpperCaseBindingNameIsAHardErrorHereWhereCTakesAnySymbol`,
  `aBindingNameWithAHyphenIsAHardErrorHereWhereCTakesAnySymbol`, `aBindingTagWithAnUnderscoreIsAHardErrorHereWhereCTakesAnySymbol`,
  `aLowerCaseBindingTagIsAHardErrorHereWhereCTakesAnySymbol`, `anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent`,
  `aHexadecimalValueIsAHardErrorHereWhereCReadsBaseZero` and `textAfterTheValueNumberIsAHardErrorHereWhereCIgnoresIt` pin them.

### Impact

- None on the shipped data: all 44 records have a `name:`, put their lines in the grammar's order, repeat nothing, and use lower-case
  symbols, upper-case tags and plain decimal numbers.
- The order and the missing `name:` are the likeliest to bite a hand-edited file, and each loses the whole file.
- A tag with an underscore only matters if a `bindui:` is written with an explicit `<HOLY_ORB>`; the shipped file leaves the tag to the
  expansion, which builds it from the element code in the assembler.
- Indentation is the shared `CommentsAndEol.g4` gap;
  `PlayerPropertyReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent` pins it for `PlayerPropertyLexer`.

## `PlayerTimedGrammar.g4` and `PlayerTimedLexer.g4`: an effect radius or `other`, a grade colour written as a word and a hexadecimal lower bound are refused, and an earlier line of a repeated single-value directive is never checked

Found 2026-10-19 during `/port PlayerTimedReader.java`. Mostly fixed. Rewritten 2026-12-21, from the `/onceover PlayerTimedParseRecord.java` pass: the earlier text described the grammar as it stood in November, and most of it has since been fixed.

**Status 2026-12-21.** Closed: the `record-count:` header (the grammar's `file` rule is now `(playerTimed)* EOF`, so an empty file loads an empty list), repeated `desc:`, `on-end:`, `on-increase:` and `on-decrease:` lines (joined), a repeated `name:` (the assembler continues the first effect), repeated `on-begin-effect:` and `on-end-effect:` lines (all kept, in file order), an `effect-dice:` with a dice string or after an `on-begin-effect:`, `effect-yx:`, `effect-expr:` and `effect-msg:`, a bare `flags:`, and an indented directive. They are pinned by `anEmptyFileLoadsAnEmptyListAsInC`, `aRepeatedDescLineIsJoinedAsInC`, `aRepeatedEndIncreaseOrDecreaseLineIsJoinedAsInC`, `aRepeatedNameLineContinuesTheFirstEffectAsInC`, `everyEffectLineOfARecordIsKeptInFileOrderAsInC`, `aDiceStringInEffectDiceLoadsAsInC`, `anEffectDiceAfterAnOnBeginEffectLoadsAsInC`, `effectYxFillsTheOpenEffectAsInC`, `effectMsgFillsTheOpenEffectAndRepeatedLinesJoinAsInC`, `effectExprBindsToTheDiceOfTheOpenEffectAsInC`, `aBareOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC` and `anIndentedDirectiveLoadsAsInC` in `PlayerTimedReaderTest`. Open: an `on-begin-effect:` or `on-end-effect:` with a radius or `other` value, a grade colour written as a word, a hexadecimal lower bound, and an earlier line of a repeated single-value directive. Accepted 2026-10-25: a numeric effect sub-type (`Accepted_Deviations.md`, "Effect block", "A sub-type written as a number on an effect line is refused, where C stores the number"; pinned by `aNumericEffectSubTypeStopsTheParserHereWhereCStoresIt`). Parked: errors found in a fixed order (`Parked.md`).

**Added 2026-12-21, from the `/onceover PlayerTimedParseRecord.java` pass: an earlier line of a repeated single-value directive is never checked.** C's handlers for `msgt:`, `resist:`, `brand:`, `slay:`, `flag-synonym:` and `lower-bound:` (`player-timed.c`) each look their value up as the line is read and overwrite one field, so `msgt:BOGUS` then `msgt:HIT` stops the load at the `msgt:BOGUS` line (`PARSE_ERROR_INVALID_MESSAGE`). `PlayerTimedGrammar.g4`, rule `playerTimed`, assigns each of these to one local, so the last line wins and the earlier one never reaches `PlayerTimedAssembler`; the file loads with `HIT`. `resist:BOGUS` then `resist:FIRE`, `brand:BOGUS` then `brand:FIRE_3` and `lower-bound:-1` then `lower-bound:3` load the same way (probed 2026-12-21); `slay:` and `flag-synonym:` have the same shape and were not probed. When every line is good, the last one wins in both, as C overwrites. Impact: none on the shipped file, which repeats none of these; a modded file with a bad earlier line loads in Java where C refuses it. Parked with the directive-style conversion in `Parked.md`. Pinned, `@Disabled` until then, by `aBadEarlierMsgtLineIsRefusedHereWhereJavaKeepsTheLastLine`, `aBadEarlierResistLineIsRefusedHereWhereJavaKeepsTheLastLine`, `aBadEarlierBrandLineIsRefusedHereWhereJavaKeepsTheLastLine` and `aBadEarlierLowerBoundLineIsRefusedHereWhereJavaKeepsTheLastLine` in `PlayerTimedReaderTest`.

### What C does

- `init_parse_player_timed` in `player-timed.c` registers twenty independent directives and no `record-count:`. Only `name:` picks a
  record (`parse_player_timed_name` points at `timed_effects[index]`); the rest fill it in, in any order, and can be left out. A
  directive before any `name:` is `PARSE_ERROR_MISSING_RECORD_HEADER`.
- `desc:`, `on-end:`, `on-increase:`, `on-decrease:` and `effect-msg:` use `string_append`, so a repeated line is joined onto the text
  already held. A second `name:` for the same effect carries on with the same record, and `on-begin-effect:` and `on-end-effect:`
  chain a new effect on the end of the list.
- `on-begin-effect:` and `on-end-effect:` take `eff ?type ?radius ?other` through `grab_effect_data`, and the four `effect-*`
  directives (`effect-yx`, `effect-dice`, `effect-expr`, `effect-msg`) fill the effect just opened, whichever of the two it was.
  `effect-dice` takes a dice string such as `1d4`.
- `flags` is `?str flags`, so a bare `flags:` is legal and does nothing. A `grade:` colour of more than one character is a colour
  name, read by `color_text_to_attr`.
- `parser_parse` in `parser.c` reads an `int` with `strtol` in base zero (so `0x10` is 16), skips leading whitespace, and ignores
  anything after the value up to the next `:`.
- `run_parse_player_timed` accepts a file with no records.
- `grab_name` compares with `streq`, so a lower-case `name:fast` is refused in C as well.

### What Java does

- `PlayerTimedGrammar.g4`: `onBeginEffect` and `onEndEffect` take a type and an optional sub-type and nothing more, so a radius or `other` value
  is a syntax error (`on-begin-effect:SCRAMBLE_STATS:STR:3`). `effect-dice:`, `effect-yx:`, `effect-expr:` and `effect-msg:` are tokens now and
  fill the effect opened last, whichever chain it is on, so they are not a difference any more.
- `PlayerTimedLexer.g4`: the `grade:` colour must be a single colour code (`DELIM_COLOUR_CODE`), so `grade:Yellow:...` is a syntax error.
- `PlayerTimedLexer.g4`: `INTEGER` takes no hex or octal, so `lower-bound:0x10` is a syntax error.
- `PlayerTimedLexer.g4`, `PlayerTimedGrammar.g4`, rule `grade`: a status, up-message or down-message that is one colour-code letter (`dwsorgbuDWPyRGBUpvtmYiTVIMzZ`) or one digit is a syntax error, because the lexer reads it as `DELIM_COLOUR_CODE` or `DELIM_INTEGER` and the rule takes `DELIM_BETWEEN_COLONS` there. C reads all three fields as `sym` text, nulls a one-character status or up-message and keeps a one-character down-message, so `grade:G:100:y:Up`, `grade:G:100:Test:5` and `grade:G:100:Test:Up:y` load in C. Found 2026-12-21, from the `/port PlayerTimedParseRecord.java` pass; all six positions probed the same day and refused, while `Q` and a space load. Parked (`Parked.md`).
- `PlayerTimedGrammar.g4`, rule `playerTimed`: each of `msgt:`, `resist:`, `brand:`, `slay:`, `flag-synonym:` and `lower-bound:` assigns to one local, so
  the last line wins and an earlier one is never checked (the paragraph "Added 2026-12-21" above).
- The numeric effect sub-type (`on-end-effect:TIMED_INC_NO_RES:5`) is a syntax error, where C stores it. Accepted; the entry is in `Accepted_Deviations.md` (see the Status paragraph above).
- `PlayerTimedReaderTest.anOnBeginEffectWithARadiusIsRefusedHereWhereCReadsIt`, `aGradeColourWrittenAsAWordIsRefusedHereWhereCReadsIt` and
  `aHexadecimalLowerBoundIsRefusedHereWhereCReadsBaseZero` pin the first three. The four `aBadEarlier...LineIsRefusedHereWhereJavaKeepsTheLastLine` tests
  are `@Disabled` until the directive-style conversion.
  `aLoneColourLetterInAGradeTextFieldIsRefusedHereWhereCReadsIt` and `aLoneDigitInAGradeTextFieldIsRefusedHereWhereCReadsIt` are `@Disabled` and state what C does, for
  the lone-letter and lone-digit bullet above.

### Impact

- None on the shipped data: `lib/gamedata/player_timed.txt` has the same non-comment lines as the upstream file (compared 2026-12-21), 53 records,
  no repeated text or single-value directive, three effect lines in two records (`on-end-effect:TIMED_INC_NO_RES:SLOW` with `effect-dice:100`, and
  an `on-begin-effect:` and an `on-end-effect:` with no radius), grade colours of one character, one `lower-bound:1`, no indented lines and no hex.
- A modded file that gives an effect a radius or `other` value, writes a grade colour by name, or writes a lower bound in hex fails to load in
  Java where C loads it. A modded file with a bad earlier line in a repeated `msgt:`, `resist:`, `brand:`, `slay:`, `flag-synonym:` or `lower-bound:`
  loads in Java where C refuses it.
- Copying the upstream `player_timed.txt` over this one loads, as the two are the same apart from comments.

### Question for Rowan

- Answered 2026-12-21: `effect-yx`, `effect-expr` and `effect-msg` are supported, as they arrive through the `List<EffectParseRecord>` of each chain.
  Nothing further is open here.

## `VisualsGrammar.g4` and `VisualsLexer.g4`: a colour is one listed letter, `flicker-color:` and `cycle-color:` must follow their header at once, the name takes the rest of the line, and indented lines are refused

Found 2026-10-19 during `/port VisualsReader.java`. Partly fixed. [The colour part is <span style="color:#006400">**CLOSED**</span> 26-11-20: `COLOUR_LINE` in `VisualsLexer.g4` takes any run up to a colon or the end of the line, and the flicker and cycle assemblers read only its first character, white for a miss and dark for a blank, as C does. So `cycle-color:q` is white, `cycle-color:red` is `r`, and `flicker:dd:name` keys on `d`. Pinned by `anUnlistedColourLetterOnACycleColourReadsAsWhiteAsInC`, `aColourWrittenAsAWordIsItsFirstLetterAsInC`, `aMultiLetterBaseColourOnAFlickerHeaderIsItsFirstLetterAsInC` and `aBlankAfterAColourLetterIsHarmlessAsInC` in `VisualsReaderTest`. Indented lines load as in C too (`anIndentedDirectiveLoadsAsInC`). Left over: `cycle-color::r`, which C reads as `r` (leading colons skipped) and Java refuses for want of a colour token, parked 2026-11-20 for a later release (`Parked.md`); text after a colour value (`cycle-color:r:junk`, `flicker-color:r:junk`), which C ignores and Java refuses, accepted 2026-12-12 (`Accepted_Deviations.md`, "Visuals"; pinned by `aColonAfterACycleColourIsRefusedHereWhereCIgnoresIt` and `aColonAfterAFlickerColourIsRefusedHereWhereCIgnoresIt`); and the three pins still named `...HereWhereC...` in `VisualsReaderTest` (the field after a cycle name, parked 2026-12-23 in `Parked.md`, a `flicker-color:` after an intervening `cycle:` block, and a colour line before any header). The bullets below describe the state before the fix.]

### What C does

- `visuals_parse_flicker`, `visuals_parse_flicker_color` and `visuals_parse_cycle_color` in `ui-visuals.c` read the colour as a `sym`
  and pass only its first character to `color_char_to_attr` in `z-color.c`. An ASCII character it does not
  know is `COLOUR_WHITE`, and a space is `COLOUR_DARK`. It hands a negative `char` straight back, so where `char` is signed a
  non-ASCII colour such as `cycle-color:é` does trip the `attr < 0` test and is refused with `PARSE_ERROR_INVALID_COLOR`
  (corrected 2026-12-23 by running the real C; this bullet used to say the test cannot fire).
- So `cycle-color:q`, `cycle-color:red`, `flicker:dd:name` and `flicker-color:d` followed by a blank all load.
- `cycle sym group sym name` is tokenized on `:`, so a field after the name is dropped: `cycle:fancy:rainbow:junk` is the cycle
  `rainbow`. `strtok` also skips an empty field, so `cycle:fancy::rainbow` is the cycle `rainbow` too (added 2026-12-23).
  `flicker sym color str name` takes the rest of the line as the name.
- The parse context remembers the last `flicker:` header (`flicker_cycle_index`, `flicker_color_index`). A `flicker-color:` line
  extends it however many `cycle:` lines came between, a leading `flicker-color:` writes to cycle 0 (dark), and a `flicker:` with no
  colour lines is legal, its three steps staying at colour 0.
- A `cycle-color:` before any `cycle:` dereferences `cycles[0]`, which is NULL, so C crashes. A `cycle:` with no `cycle-color:`
  parses, then fails in `visuals_file_parser_finish` (`visuals_color_cycle_new` refuses zero steps), and so does an empty file (no
  groups). Java refuses all three too, so those do not differ.
- `parser_parse` in `parser.c` skips leading whitespace before it looks at the line.

### What Java does (state of 2026-11-25)

- `VisualsLexer.g4`: `COLOUR_LINE` takes any run up to a colon or the end of the line, and the assemblers read its first character, so an unlisted letter, a colour word and a blank after the letter load as C reads them (closed 26-11-20, pinned by `anUnlistedColourLetterOnACycleColourReadsAsWhiteAsInC`, `aColourWrittenAsAWordIsItsFirstLetterAsInC`, `aMultiLetterBaseColourOnAFlickerHeaderIsItsFirstLetterAsInC` and `aBlankAfterAColourLetterIsHarmlessAsInC` in `VisualsReaderTest`).
- `imports/CommentsAndEol.g4` skips the indent, so an indented directive loads (`anIndentedDirectiveLoadsAsInC`).
- `VisualsGrammar.g4`: `flickerBlock` is `flicker (flickerColour)+` and `cycleBlock` is `cycle (cycleColour)+`, so a colour line must follow its own header at once, a header with no colour line is a syntax error (`cycleBlockWithNoColourLinesIsAHardError`) and a leading colour line is a syntax error. C also refuses a `cycle:` with no colour line, and crashes on a leading `cycle-color:`. It loads the other three: a `flicker:` with no colour line (parked 2026-12-28, `Parked.md`; `aFlickerHeaderWithNoColourLinesLoadsAsInC` is disabled until then), a `flicker-color:` after an intervening `cycle:` block and a leading `flicker-color:` (both open, below). Corrected 2026-12-28: this bullet used to say C refuses every header with no colour line.
- After `cycle:` the group is `STRING_BETWEEN_COLON`, then `DELIM_COLON`, then `STRING`, which is the rest of the line, so `cycle:fancy:rainbow:junk` is the cycle `rainbow:junk`.
  For the same reason `cycle:fancy::rainbow` is the cycle `:rainbow` (added 2026-12-23, from `/port VisualsCycleParseRecord.java`; pinned by
  `VisualsCycleParseRecordTest.anExtraColonBeforeTheNameStaysInTheNameHereWhereCSkipsIt`).
- Open, pinned by the three `...HereWhereC...` tests in `VisualsReaderTest`: `aFieldAfterTheCycleNameBecomesPartOfTheNameHereWhereCIgnoresIt` (the cycle name, parked 2026-12-23, `Parked.md`), `aFlickerColourAfterAnInterveningCycleBlockIsAHardErrorHereWhereCAttachesIt` and `aColourLineBeforeAnyHeaderIsAHardErrorHereWhereCWritesToCycleZero`. `aLeadingColonOnACycleColourIsRefusedHereWhereCSkipsIt` is the parked colon item, with `aLeadingColonOnAFlickerColourIsRefusedHereWhereCSkipsIt` and `aLeadingColonOnAFlickerHeaderIsRefusedHereWhereCSkipsIt` for `flicker-color::r` and `flicker::d:name` (added 2026-12-23).
- `fileWithNoBlocksIsAHardError` pins the empty file, which C refuses too (see "What C does").

### Impact

- None on the shipped data: `lib/gamedata/visuals.txt` is identical to the upstream file, every colour is one listed letter with
  nothing after it, no name carries a second `:`, each colour line follows its header, and nothing is indented.
- A modded file with a colour word, a mistyped colour letter, a trailing blank after a colour, an indented line, or a `flicker-color:`
  separated from its header loses the whole file in Java and the loader then stops start-up, where C loads it (a mistyped letter as a
  white step). A stray `:` field after a cycle name loads in both but under a different name.
- The cycler lookup is by name, so a cycle named `rainbow:junk` is simply never found by `color-cycle:fancy:rainbow` in `monster.txt`.

### Question for Rowan

- [<span style="color:#006400">**CLOSED**</span> 26-11-20: answered by Stage 7f, which follows C: an unlisted letter is white and a blank is dark.]

## `LoreGrammar.g4` and `LoreLexer.g4`: the cast counts are dropped, `base:` and `drop-base:` never match, and `blow:`, `flags:` and `friends:` are narrower than C

Found 2026-10-19 during `/port backend/parser/LoreReader.java`. Not fixed, and parked with the lore reader (line references re-checked 2026-11-25 and still hold): nothing calls it, and no
parser is generated from this grammar today.

### What C does

- `parse_lore_counts` in `mon-init.c` stores all seven counts, including `cast_innate` and `cast_spell`.
- `parse_lore_base` sets `all_known` and every race flag, and refuses an unknown base name.
- `parse_lore_blow` takes `blow:method` with the effect, damage, seen count and index all optional, and records a blow only when the
  seen count is not zero, at the slot the index names.
- `parse_lore_flags` splits on any run of spaces and `|`, and a bare `flags:` is accepted.
- `parse_lore_drop_base` is registered, and `parse_lore_drop`, `parse_lore_drop_base`, `parse_lore_friends`,
  `parse_lore_friends_base` and `parse_lore_mimic` prepend to their lists, so the lists end up in reverse file order.
- `parse_lore_friends` and `parse_lore_friends_base` default the role to `MON_GROUP_MEMBER` and accept only `servant` and `bodyguard`.
- `parse_lore_drop` refuses a `min` or `max` above 99.
- `init_parse_lore` also registers the monster.txt directives (`plural`, `glyph`, `color`, `speed`, `desc`, `shape` and the rest) and
  ignores them.
- An unknown `name:` leaves the private pointer `NULL`, so every following directive of that record is skipped.

### What Java does

- `LoreGrammar.g4:291-299` reads `$counts.innate` and `$counts.spell` into locals called `innate` and `spell`, but the `@after` block at
  `LoreGrammar.g4:277-289` passes `castInnate` and `castSpell`, which stay 0. The two counts are lost.
- `LoreGrammar.g4:129-135` matches `BASE MONSTER_NAME`, but `LoreLexer.g4` only produces `MONSTER_NAME` in the mode that `name:` pushes
  and `BASE` pushes no mode, so by reading the lexer the rule can never match. If it did, it would store the base and neither set
  `all_known` nor the flags, and an unknown name gives `null` with no error.
- `LoreGrammar.g4:163-179` builds `dropBase` with no `@after` block, so `$monsterDropBase` is never set, and `monsterLore` at
  `LoreGrammar.g4:291-324` has no alternative for it. A `drop-base:` line is a syntax error.
- `LoreLexer.g4` has one token for the whole `blow:` value (`BLOW_MODE_VALUES`), with all five fields, upper-case names and a dice
  string in the `0+1d10M0` form. `blow:HIT` and `blow:HIT:HURT` are refused, a seen count of 0 is recorded, and the index is read and
  thrown away.
- `LoreLexer.g4` takes `flags:` and `spells:` as names joined by exactly ` | `, with at least one name, so a bare `flags:` or a
  separator without spaces is refused. An unknown name throws from `valueOf` (the parked soft-error gap).
- `LoreGrammar.g4:187` defaults a `friends:` role to `MON_GROUP_NONE`, and `LoreGrammar.g4:206` and `LoreGrammar.g4:232` accept any
  `MonsterGroupRole` name, so `leader` and `summon` load where C refuses them.
- `LoreLexer.g4` takes the `friends:` and `friends-base:` number only as `DICE_STRING`, the `0+2d3M0` form, but `lore_save` in
  `mon-lore.c` writes it as `2d3`, so a `friends:` or `friends-base:` line from the game is refused.
- The grammar appends to the drop, friends, friends-base and mimic lists, so they come out in file order, and it has no 99 limit.
- The lexer has no tokens for the monster.txt directives C ignores, so a file containing one is a syntax error.
- An unknown `name:` still builds a `MonsterLore` and adds it to `loreEntries`; only the `race.setLore` call is skipped.
- Found 2026-11-24, in a survey of every lexer for an indented comment: `LoreLexer.g4` mishandles a line indented with spaces. `STRING` takes letters and the space, so at column 0 the blanks are a `STRING` token the same length as `INDENT`, and the importing grammar's rule wins the tie. `  name:Foo` lexes as `STRING COLON STRING` and `  # c` as a lone `STRING`, where C skips the indent. A tab indent is fine, since `STRING` has no tab. The fix is to give `INDENT` priority at line start, as `LEVEL` and `COMMENT` have it in `WorldLexer.g4`; it waits with the rest of the lore work (`Parked.md`).
- The `@after` block of `monsterLore` calls a 19-argument `MonsterLore` constructor with a `Map<MonsterBlow, Integer>`, and
  `MonsterLore.java` has only the no-argument and the 25-argument `List<MonsterBlow>` constructors, so the grammar would not compile as
  it stands (`MonsterLore.java` already says so).

### Impact

- None on the game today: the reader is a stub and `lib/user/lore.txt` only holds `name:`, `counts:`, `blow:` and `flags:` lines.
- Once the parser is picked up, the cast counts would read back as 0, and a file written by `lore_save` with `base:`, `drop-base:` or
  a `friends:` line would be refused whole. Lists that C reads in reverse order would come back in file order.

### Question for Rowan

- When the lore parser is picked up, should the grammar follow C's optional `blow:` fields and ignored monster.txt directives, or stay
  with the shapes `lore_save` writes? Either way the cast counts, `base:`, `drop-base:` and the `friends:` dice want fixing.

# Closed entries

Every entry below is closed, accepted or parked, with the pins and the reasoning kept. Entries are in the order they had in the file before the move.

## `desc:` appends in C, overwrites in `BlowEffectGrammar.g4`

Found 2026-10-17 during `/port backend/parser/BlowEffectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-19: the live grammar is now `BlowEffect2Grammar.g4`, which keeps every directive as a `Directive` in file order, and `BlowEffect2Assembler.parseDesc` appends each `desc:` to the text already held, as `string_append` does. The same pass made the record unordered and its directives repeatable (Stage 7a). Pinned by `repeatedDescLinesAreJoined` in `BlowEffectReaderTest` and `repeatedDescLinesJoinEvenWhenAnotherDirectiveSitsBetweenThem` in `BlowEffect2AssemblerTest`; the order and repeat cases are in `BlowEffect2GrammarTest` (`directivesKeepFileOrderNotCanonicalOrder`, `repeatedDirectiveIsKeptWholeNotCollapsed`) and `BlowEffect2AssemblerTest` (`repeatedSingleValueDirectivesKeepTheLastValue`, `directivesThatDoNotDependOnEachOtherLoadInAnyOrder`, `aResistNeedsAnEffectTypeAboveItInTheRecord`, `aRepeatedResistKeepsTheLastAndATypeChangeFollowsFileOrder`). The text below is the state of 2026-10-17 and describes the old `BlowEffectGrammar.g4`, now under `unused/`.]

### What C does

- `parse_eff_desc` in `mon-init.c` runs `eff->desc = string_append(eff->desc, parser_getstr(p, "desc"))`.
- `string_append` in `z-virt.c` reallocates the first string and copies the second onto its end.
- When `eff->desc` is still `NULL` (the first `desc:` line of a record), it just makes a copy.
- There is no separator, so `desc:attack` then `desc: and more` gives `attack and more`. Any space has to be written
  into the data file.
- This is how C lets a long description run over several `desc:` lines.
- Every other `parse_eff_*` handler (`power`, `eval`, the three lore colours, `effect-type`, `resist`, `lash-type`)
  overwrites its field. `desc` is the only one that appends.

### What Java does

- `BlowEffectGrammar.g4:91-93`: the `desc` rule returns `$STRING.getText()` for a single `desc:` line.
- `BlowEffectGrammar.g4:194`: the `blowEffect` rule does `descInit = $desc.descStr`, so a second `desc:` line
  replaces the first.
- `BlowEffectAssembler.java:102` takes `record.desc()` as it finds it, so nothing downstream restores the lost text.
- `BlowEffectGrammar.g4:167-168` says a repeated directive keeps the last value "which is what the C original does
  too - its parse handlers simply overwrite the field". That is true for eight of the nine directives and wrong for
  `desc`.

### Impact

- None on the shipped data. `lib/gamedata/blow_effects.txt` has one `desc:` line per record, so every description
  loads whole.
- A modded or user-edited `blow_effects.txt` that splits a description over two lines would lose all but the last
  line in Java and show the joined text in C.
- No test covers a repeated `desc:`. `BlowEffectReaderTest.repeatedDirectiveKeepsTheLastValue` pins the overwrite for
  `power:` only.

### Where a fix would touch

- `BlowEffectGrammar.g4:194`: the `desc` alternative would concatenate onto `descInit` instead of assigning.
- `BlowEffectGrammar.g4:167-168`: the comment would name `desc:` as the exception.
- `BlowEffectParseRecord.java` and `BlowEffectAssembler.java` would need no change, since the record already carries
  one string.
- The grammar has to be regenerated afterwards (see the ANTLR generation note in the memory index).

### Other grammars to check

- Any other grammar whose rule for a free-text directive assigns where its C handler calls `string_append` has the
  same fault. [<span style="color:#006400">**CLOSED**</span> 26-11-19: searched. Every `string_append` handler in the C parsers was matched to its grammar, and the faults found are all closed in Stage 7c of `Old Docs/Issue_Approach_Order.md`. The `D:` map rows in `VaultGrammar.g4` were not checked.]

## `PainLexer.g4`: a negative `type:` serial is accepted, C rejects it

Found 2026-10-17 during `/port backend/parser/PainReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `PainLexer.g4` now has `UINT` in place of `INTEGER`: an optional sign, an optional `0x` prefix, digits, and a tail up to the colon or the end of the line. `PainAssembler` refuses a leading `-` (`-0` too) and reads the serial in base 0 through `ParseUtils.parseIntString`. Pinned by `negativeTypeSerialStopsTheLoad`, `aSerialIsReadAsStrtoulReadsIt`, `aSerialStrtoulRefusesEndsTheLoad` and `aDoubleSignedSerialIsRefusedByTheLexer` in `PainReaderTest`. The bullets below describe the state before the fix.]

### What C does

- `init_parse_pain` in `mon-init.c` registers the directive as `type uint index`.
- `parser_parse` in `parser.c` reads a `uint` with `strtoul`, then fails with `PARSE_ERROR_NOT_NUMBER` when no digits
  were read or when the token starts with `-`.
- A parser error from a data file is fatal at start-up, so `type:-1` stops the game loading.

### What Java does

- `PainLexer.g4:51-54`: `INTEGER` is `'-'? ('0'..'9')+`, so `-1` lexes as one token. Its comment calls it "a bare
  non-negative integer", which the rule does not match.
- `PainGrammar.g4:47-53`: the `type` rule takes any `INTEGER`.
- `PainAssembler.java:62` parses it with `Integer.parseInt`, which accepts the minus sign, so the record loads with a
  negative `pain_idx`.
- `PainReaderTest.negativeTypeSerialIsAcceptedWithoutValidation` pins that behaviour, so it would need to change with
  any fix.

### Impact

- None on the shipped data: `pain.txt` has `type:1` to `type:12`.
- A negative serial can never be matched by a `pain:` line, because `MonsterRegistry.lookupMonsterPain` returns `null`
  for an index below 0, so such a record is dead weight rather than a crash.
- `INTEGER` is probably shared in shape by other lexers that read C `uint` fields; each would have the same gap.
  Not yet searched for.

## Leading whitespace on a line: C skips it, the shared lexer rules do not

Found 2026-10-17 during `/port backend/parser/PainReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `imports/CommentsAndEol.g4` now has an `INDENT` rule that skips blanks and tabs at column 0, and `COMMENT` ends at a newline or at the end of the file, so an indented directive, an indented comment and a comment on the last line with no newline load as in C in every lexer that imports it. Pinned by `anIndentedDirectiveLoadsAsInC` or `anIndentedLineLoadsAsInC` in 21 reader test classes (for example `MonsterReaderTest`, `ActivationReaderTest`, `ProjectionReaderTest` and `TrapReaderTest`), by `anIndentedCommentIsSkippedAsInC` in `WorldReaderTest` and by `aLastLineCommentWithNoNewlineLoadsAsInC` in `BrandReaderTest`. `PainReaderTest` pins it with `indentedDirectiveLineLoadsAsInC` and `indentedCommentLineLoadsAsInC`, and `HintReaderTest` with `leadingWhitespaceBeforeADirectiveLoadsAsInC` (an indented `H:`, an indented comment, a tab-only line and a last-line comment with no newline; corrected 26-12-11). Left over: `LoreLexer.g4` still mishandles an indent, parked with the lore reader (see the Lore entry and `Parked.md`). The bullets below describe the state before the fix.]

### What C does

- `parser_parse` in `parser.c` skips every leading `isspace` character before it looks at the line.
- A line that is empty after that, or that then starts with `#`, is ignored.
- So `  type:1`, `<tab>type:1` and `  # note` are all accepted.

### What Java does

- `imports/CommentsAndEol.g4`: `COMMENT` must begin with `#` in column 0, and `EOL` is only spaces followed by a
  newline.
- A line that starts with a space or tab and carries a directive or a comment has no lexer rule, so it is a hard
  error and the whole file loads as nothing.
- `PainReaderTest.indentedDirectiveLineIsAHardErrorHereWhereCSkipsTheIndent` and
  `indentedCommentLineIsAHardErrorHereWhereCSkipsIt` pin this for `PainLexer`.
  `MonsterReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent` pins it for `MonsterLexer`.
  `ActivationReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent` pins it for `ActivationsLexer`,
  `ObjectPropertyReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent` pins it for `ObjectPropertyLexer`, and
  `ProjectionReaderTest.anIndentedDirectiveIsAHardErrorWhereCSkipsTheIndent` pins it for `ProjectionLexer`, and
  `HintReaderTest.leadingWhitespaceBeforeADirectiveIsAHardErrorWhereCSkipsIt` pins it for `HintLexer`, and
  `TrapReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent` pins it for `TrapLexer`.

### Impact

- None on the shipped data, which has no indented lines.
- Every grammar that imports `CommentsAndEol` has the same behaviour, so a hand-edited or modded data file with
  indentation loads in C and fails in Java.
- Tabs also fail in `EOL`, which only allows spaces before the newline.
- `COMMENT` also ends in a required `\n`, so a comment on the last line of a file with no newline after it is a hard error
  where C accepts it. `HintReaderTest` pins this too; a data line on the last line without a newline is fine.

### Where a fix would touch

- `imports/CommentsAndEol.g4` is the one place: the `COMMENT` rule would allow leading whitespace and a rule would skip
  leading whitespace in default mode. All importing lexers would need regenerating.

## `PainLexer.g4` and `PainGrammar.g4` cite C line numbers

Found 2026-10-17 during `/port backend/parser/PainReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: neither `PainLexer.g4` nor `PainGrammar.g4` cites a C line number any more; a search of every grammar for `<file>.c:<digits>` on 26-11-25 found none in the Pain files. The bullets below describe the state before the fix.]

- `PainLexer.g4:21` cites `src/mon-init.c:516` and `src/mon-init.c:569`, and `PainGrammar.g4:22` cites
  `src/mon-init.c:516`. Both should name the function (`init_parse_pain`, `pain_parser`) without a line number.
- Not a behaviour difference; recorded here because the fix is in the grammar comments.

## `BlowMethodGrammar.g4`: a record is a fixed sequence with one `desc:`, C takes any directives in any order

Found 2026-10-17 during `/port backend/parser/BlowMethodReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-19: the `blow` rule in `BlowMethodGrammar.g4` is now `name (cut | stun | miss | phys | msg | act | desc)*`. Directives after `name:` come in any order and any may be missing. A repeated `cut:`, `stun:`, `miss:`, `phys:` or `msg:` overwrites, and `act:` and `desc:` accumulate (`desc:` joined end to end). The parse record carries `null` for an absent flag and the assembler reads it as false. Pinned by `directivesAfterNameLoadInAnyOrderAsCReadsThem`, `missingDescLoadsAsCAcceptsIt`, `nameOnlyRecordLoadsWithEveryFlagFalseAsInC`, `aFlagLineLeftOutDoesNotDisturbTheOthers`, `aLaterLineOfTheSameFlagWinsAsInC` and `repeatedDescLinesAreJoinedAsCStringAppendDoes` in `BlowMethodReaderTest`. The sections below describe the state before the fix.]

### What C does

- `init_parse_meth` in `mon-init.c` registers eight independent directives (`name`, `cut`, `stun`, `miss`, `phys`,
  `msg`, `act`, `desc`). `parser_parse` in `parser.c` dispatches each line on its own, with no ordering between them.
- Only `name:` has to come first, and only because the other handlers need the record `name:` creates
  (`parse_meth_act_msg` returns `PARSE_ERROR_MISSING_RECORD_HEADER`; the rest `assert`).
- `cut:`, `stun:`, `miss:`, `phys:` and `desc:` may be left out: `mem_zalloc` leaves the booleans false and `desc`
  `NULL`. `src/tests/parse/blowm.c` (`test_name0`) checks that a name-only record is accepted.
- `parse_meth_desc` calls `string_append`, so repeated `desc:` lines join, as for `parse_eff_desc`.

### What Java does

- `BlowMethodGrammar.g4:122-129`: the `blow` rule is `name cut stun miss phys (msg)? (act)* desc`, in that order.
- `cut:`, `stun:`, `miss:`, `phys:` and `desc:` are mandatory, so leaving one out is a syntax error and the whole
  file loads as nothing. `BlowMethodReaderTest.missingDescIsAHardError` and `outOfOrderDirectivesAreAHardError` pin
  that.
- A second `desc:` is also a syntax error, not an overwrite: `desc` closes the rule, so the next token must be
  `name:` or the end of the file. This is stricter than the `BlowEffectGrammar.g4` case above, which silently keeps the
  last line.
- `BlowMethodGrammar.g4:13-15` justifies the sequence by the shipped data, which is true of the shipped file only.

### Impact

- None on the shipped data: all 19 records carry every directive in this order, with one `desc:`.
- A modded `blow_methods.txt` that reorders directives, drops `phys:` or splits a description loads in C and loads as
  nothing in Java (fatal at start-up through `MonsterDataLoader.loadBlowMethods`).
- Same family as the `BlowEffectGrammar.g4` name-only-record difference in `docs/precis/261017.md`.

### Where a fix would touch

- `BlowMethodGrammar.g4`: `blow` would take its directives as an unordered, repeatable set, each with the C default
  when absent, and `desc` would concatenate.
- `BlowMethodParseRecord.java` and `BlowMethodAssembler.java` would need `cut`, `stun`, `miss`, `phys` and `desc` to
  be absent-capable, since the assembler calls `record.cut().equals("0")` on a value that is `""` today.

## `BlowMethodLexer.g4`: `INTEGER` is decimal-only and a leading zero reads as true

Found 2026-10-17 during `/port backend/parser/BlowMethodReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `BlowMethodLexer.g4` now has the same `UINT` token as `PainLexer.g4`. The assembler refuses a leading `-` and decides truth through `ParseUtils.isTrue`, so `cut:00` is false and `cut:-0` ends the load. Pinned by `leadingZeroFlagReadsFalseAsInC`, `negativeFlagEndsTheLoadAsParserGetuintRefusesIt` and `aDoubleSignedFlagIsRefusedByTheLexer` in `BlowMethodReaderTest`. The bullets below describe the state before the fix.]

### What C does

- `parse_meth_cut` and its siblings read a `uint`. `parser_parse` in `parser.c` uses `strtoul(tok, &z, 0)`, base 0,
  so `0x1`, octal `010` and `+1` are numbers, trailing text after the digits is ignored, and a leading `-` is
  rejected.
- The handler then stores `val ? true : false`.

### What Java does

- `BlowMethodLexer.g4:60`: `INTEGER` is `'-'? ('0'..'9')+`. `0x1` and `+1` are lexer errors, and `-1` is accepted
  (the lexer comment above the rule already says so).
- `BlowMethodAssembler.java:81-84` decides truth with `!text.equals("0")`. So `cut:00` and `cut:-0` are **true** in
  Java, where C reads `00` as zero (false) and rejects `-0`. `cut:010` is true in both, by luck of the test.

### Impact

- None on the shipped data, which uses `0` and `1` only.
- The `00` case is the only one that changes a loaded value rather than failing a load. `BlowMethodReaderTest.anyNonZeroValueMakesABooleanDirectiveTrue`
  pins `2` and `7`, not the leading-zero case.
- Same family as the `PainLexer.g4` negative-serial entry above; any lexer that tests the token text for `"0"`
  has the same hole.

## `BlowMethodGrammar.g4`: `name:` is trimmed, C keeps trailing blanks

Found 2026-10-17 during `/port backend/parser/BlowMethodReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: the grammar no longer trims the name, so `name:HIT ` is a method called `HIT ` as in C. Pinned by `aTrailingBlankInTheNameIsKeptAsInC`, `aLeadingBlankInTheNameIsKeptAsInC` and `aNameWithNoBlanksIsUnchangedByKeepingBlanksAsInC` in `BlowMethodReaderTest`. The bullets below describe the state before the fix.]

- `BlowMethodGrammar.g4:122` runs `$name.nameStr.trim()`. C's `parse_meth_name` stores the rest of the line as
  `parser_getstr` returns it, so `name:HIT ` is a method called `"HIT "` that `findmeth("HIT")` never matches.
- Java would match it. Harmless in practice (it forgives a typo C would punish), and no other field in this grammar is
  trimmed, so it is a lone inconsistency rather than a bug.

## `SummonGrammar.g4`: a record is a fixed sequence, C takes any directives in any order

Found 2026-10-17 during `/port backend/parser/SummonReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: the `summon` rule in `SummonGrammar.g4` is `name` followed by any mix of the other directives, in any order and any number of times, and `file` takes `*`. `base:` lines accumulate wherever they sit, and a repeated `race-flag:`, `fallback:`, `desc:` or `msgt:` keeps the last. Pinned by `anyDirectiveMayFollowTheNameInAnyOrder`, `raceFlagBeforeBaseIsReadAsCDoesSinceEveryLineIsDispatchedOnItsOwn`, `baseLinesSplitByAnotherDirectiveAccumulateAsInC`, `repeatedRaceFlagKeepsTheLastAsInC`, `repeatedDescKeepsTheLastAsInC`, `missingMsgtGivesTheGenericMessageAsInC`, `aRecordWithOnlyANameLoadsAsInC` and `aFileWithNoRecordsLoadsNothingAsInC` in `SummonReaderTest`. Left over: a record with no `desc:` holds empty text where C holds NULL, pinned by `missingDescGivesEmptyTextHereWhereCLeavesItNull`. The bullets below describe the state before the fix.]

### What C does

- `init_parse_summon` in `mon-summon.c` registers seven independent directives (`name`, `msgt`, `uniques`, `base`,
  `race-flag`, `fallback`, `desc`). `parser_parse` in `parser.c` dispatches each line on its own, with no ordering
  between them.
- Only `name:` has to come first, and only because the other handlers need the record `name:` creates (each of them
  `assert`s `s`).
- `msgt:`, `uniques:`, `race-flag:`, `fallback:` and `desc:` may be left out: `mem_zalloc` leaves the message type at 0,
  `unique_allowed` false, the race flag at 0 and the strings `NULL`.
- `base:` lines accumulate wherever they appear, since `parse_summon_base` pushes onto `s->bases` each time it runs.
- `race-flag:`, `fallback:` and `desc:` each overwrite their field (`parse_summon_desc` is a plain `string_make`, so
  unlike `parse_eff_desc` it does not append). A second one is accepted and the last wins.
- A file with no records at all is accepted: `finish_parse_summon` gives `summon_max` 1 and one blank slot.

### What Java does

- `SummonGrammar.g4:103-128`: the `summon` rule is `name msgt uniques (base)? (raceFlag)? (fallback)? desc`, in that
  order, and `file` is `recordCount (summon)+ EOF`.
- `msgt:`, `uniques:` and `desc:` are mandatory. A `race-flag:` before a `base:`, `base:` lines split by another
  directive, a second `race-flag:`, `fallback:` or `desc:`, and a file with no records are all syntax errors, so the
  whole file loads as nothing.
- `SummonReaderTest` pins each of these (`raceFlagBeforeBaseIsAHardErrorHereWhereCTakesAnyOrder`,
  `baseLinesSplitByAnotherDirectiveAreAHardErrorHereWhereCAccumulatesThem`,
  `repeatedRaceFlagIsAHardErrorHereWhereCKeepsTheLast`, `repeatedDescIsAHardErrorHereWhereCKeepsTheLast`,
  `missingMsgtIsAHardErrorHereWhereCLeavesTheGenericMessage`, `missingDescIsAHardErrorHereWhereCLeavesItNull`,
  `aFileWithNoRecordsIsAHardErrorHereWhereCLoadsNothing`), so each would change with a fix.
- `SummonGrammar.g4:99-102` justifies the order by the shipped data (WRAITH is the only record with both `base:` and
  `race-flag:`), which is true of the shipped file only.

### Impact

- None on the shipped data: all 17 records carry `name`, `msgt`, `uniques`, `desc` in that order, with the optional
  ones in the grammar's order.
- A modded `summon.txt` that reorders directives, drops `desc:` or splits its `base:` lines loads in C and loads as
  nothing in Java (fatal at start-up through `MonsterDataLoader.loadSummons`).
- Same family as the `BlowMethodGrammar.g4` entry above.

### Where a fix would touch

- `SummonGrammar.g4`: `summon` would take its directives as an unordered, repeatable set, each with the C default when
  absent, and `file` would allow zero records.
- `SummonParseRecord.java` and `SummonAssembler.java` would need `msgType`, `uniques` and `desc` to be absent-capable;
  the assembler calls `MessageType.valueOf("MSG_" + rawMsgt)` on a value that is `""` today.

## `SummonGrammar.g4` and `SummonLexer.g4` cite a C line number

Found 2026-10-17 during `/port backend/parser/SummonReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: neither `SummonGrammar.g4` nor `SummonLexer.g4` cites a C line number any more (checked by search on 26-11-25). The bullets below describe the state before the fix.]

- `SummonGrammar.g4:22` and `SummonLexer.g4:21` cite `src/mon-summon.c:146`. Both should name the function
  (`init_parse_summon`) without a line number.
- Not a behaviour difference; recorded here because the fix is in the grammar comments.

## `PitGrammar.g4`: a record needs a directive after `name:` and the file needs a record, C accepts neither rule

Found 2026-10-17 during `/port backend/parser/PitReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: rule `pitRecord` in `PitGrammar.g4` is `name` then `(...)*`, and `file` takes `*`, so a name-only record and a file with no records load as in C. Pinned by `aRecordWithNoDirectivesLoadsAsInC` and `aFileWithNoRecordsLoadsNothingAsInC` in `PitReaderTest`. The bullets below describe the state before the fix.]

### What C does

- `init_parse_pit` in `mon-init.c` registers twelve independent directives. Only `name:` has to come first, and only
  because the other handlers need the record `name:` creates (each returns `PARSE_ERROR_MISSING_RECORD_HEADER`).
- `parse_pit_name` builds a complete record from the name alone, so a name-only pit is accepted and keeps zero for
  every number, empty flag sets and empty lists.
- `finish_parse_pit` copes with a chain of no records: `pit_max` becomes 1 and `pit_info` holds only the blank slot.
- Repeated `room:`, `alloc:`, `obj-rarity:` and `innate-freq:` lines overwrite, and repeated `flags-*`, `spell-*`,
  `mon-base:`, `mon-ban:` and `color:` lines add. The grammar does the same for all of them.

### What Java does

- `PitGrammar.g4:161`: the `)+` closing the directive alternatives in `pitRecord` needs at least one directive after
  `name:`, so a name-only record is a syntax error and the whole file loads as nothing.
- `PitGrammar.g4:170`: `file` is `recordCount (pitRecord ...)+ EOF`, so a file with the header and no records is a syntax
  error too.
- `PitReaderTest.aRecordWithNoDirectivesFailsClosed` and `aFileWithNoRecordsIsAHardErrorHereWhereCLoadsNothing` pin both.

### Impact

- None on the shipped data: all 40 records carry directives.
- A modded `pit.txt` with a name-only pit, or an emptied one, loads in C and loads as nothing in Java (fatal at
  start-up through `MonsterDataLoader.loadPitProfiles`).
- Same family as the `BlowEffectGrammar.g4` name-only-record difference in `docs/precis/261017.md`.

### Where a fix would touch

- `PitGrammar.g4`: `(...)+` at line 161 would become `(...)*`, and `(pitRecord ...)+` at line 170 would become `*`.
  The grammar has to be regenerated afterwards.

## `PitLexer.g4`: flag and spell lists must be `CODE | CODE`, C splits on spaces and bars and skips padding

Found 2026-10-17 during `/port backend/parser/PitReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: `FLAG_OR` in `PitLexer.g4` is now a run of blanks and bars, `' '+ '|'* ' '*` or `' '* '|'+ ' '*`, and the four list rules in `PitGrammar.g4` take an empty list, a delimiter-only run, or a first code, with `(FLAG_OR FLAG?)*` after it. `flags-req:`, `flags-ban:`, `spell-req:` and `spell-ban:` now load every shape C's `strtok(s, " |")` does: blanks or bars between codes in any run, leading and trailing delimiters, a bare or delimiter-only value, and a last line with no final newline. Pinned by `anyRunOfBlanksAndBarsSeparatesEveryPitListAsInC`, `aLeadingOrTrailingDelimiterOnEveryPitListLoadsAsInC`, `aBareOrDelimiterOnlyPitListLoadsEmptyAsInC` and `aPitListLineWithNoFinalNewlineLoadsAsInC` in `PitReaderTest`; the two pins named below were removed. The 7d entry in `Old Docs/Issue_Approach_Order.md` has the detail. The bullets below describe the state before the fix.]

### What C does

- `flags-req`, `flags-ban`, `spell-req` and `spell-ban` are registered as `?str`, so the value is optional.
  `parse_pit_flags_req` and its three siblings return without error when `parser_hasval` is false.
- Otherwise they split the value with `strtok(flags, " |")`. A space separates codes as well as a bar, and leading,
  trailing and doubled separators are skipped.
- So `flags-req:`, `flags-req: ANIMAL`, `flags-req:ANIMAL EVIL`, `flags-req:ANIMAL ` and `flags-req:ANIMAL |` are all
  accepted.

### What Java does

- `PitLexer.g4:102-109`: `FLAG` is one code and `FLAG_OR` is a bar with an optional space either side. A space on its
  own is not a token.
- `PitGrammar.g4:73-74` (and the three rules below it) need a `FLAG` straight after the colon, then `(FLAG_OR FLAG)*`.
- Probed 2026-10-17: the empty value is `missing FLAG`; a space after the colon, a space between codes and a trailing
  space are token recognition errors; a trailing bar is `missing FLAG`. Each loads nothing.
- `PitReaderTest.anEmptyFlagListIsAHardErrorHereWhereCAcceptsIt` and
  `spaceSeparatedOrPaddedFlagListsAreAHardErrorHereWhereCSplitsOnSpaceToo` pin this.

### Impact

- None on the shipped data, which writes every list as `CODE | CODE` with no padding.
- A hand-edited `pit.txt` with a space-separated list or a stray trailing space loads in C and fails in Java.
- The four directives are the same shape, so each has the gap.

### Where a fix would touch

- `PitLexer.g4`: `FLAG_OR` would become a run of spaces and bars, and `FLAG_EOL` would have to tolerate a trailing
  separator.
- `PitGrammar.g4`: the four list rules would allow an empty list.
- Lower-case codes are rejected in both (`grab_flag` uses `streq`), so that is not part of the gap.

## `PitLexer.g4`: `color:` takes one letter, C also takes a name and never rejects a colour

Found 2026-10-17 during `/port backend/parser/PitReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: `COLOUR_LINE` in `PitLexer.g4` takes the whole value, and `PitAssembler` sends it through `ColourEnum.fromCode(String)` and makes a miss white, so `color:q`, `color:Mauve` and `color:Shade` load as white and a blank as dark, as in C. `Shade` is white because `COLOUR_SHADE` was removed from `ColourEnum` on 26-11-20: C's `color_table` has no row of that name. Pinned by `anUnknownColourCodeOrNameLoadsAsWhite`, `aColourNameIsMatchedCaseInsensitivelyAndACodeCaseSensitively` and `aColourOfOnlyABlankIsDarkAsInC` in `PitReaderTest`. Left over, parked 2026-11-20 for a later release (`Parked.md`): C cuts a `sym` at the next `:` and skips leading colons, but this lexer takes the rest of the line, so `color:r:junk` is red in C and white in Java. None of the shipped data is written that way. The bullets below describe the state before the fix.]

### What C does

- `parse_pit_color` sends a value longer than one character to `color_text_to_attr` and a single character to
  `color_char_to_attr`, both in `z-color.c`.
- `color_text_to_attr` matches `color_table` names with `my_stricmp`, so `Red`, `red` and `RED` are all red.
- Both functions answer `COLOUR_WHITE` for something they cannot match, and `color_char_to_attr` answers
  `COLOUR_DARK` for a space. So `color:q` and `color:Nonsense` load as white.
- The `attr < 0` test that returns `PARSE_ERROR_INVALID_COLOR` cannot fire for a name. It can for a single byte with the high
  bit set (a Latin-1 `é`, say), because `color_char_to_attr` hands a negative `char` straight back where `char` is signed. A
  UTF-8 `é` is two bytes, so it is looked up as a name and is white (corrected 2026-12-23).

### What Java does

- `PitLexer.g4:49-51`: `color:` pushes `COLOUR_MODE`, whose only token is `COLOUR_CHAR` (`PitLexer.g4:149-151`), the
  shared 28-letter alphabet. A name or an unlisted letter is a lexer error and the file loads as nothing.
- `PitReaderTest.aColourNameIsAHardErrorHereWhereCAcceptsIt` and `anUnknownColourCodeIsALexerErrorNotASoftOne` pin this.
- `PitAssembler.java` has an unknown-colour arm that no file can reach.

### Impact

- None on the shipped data: all ten `color:` lines are a listed letter.
- A modded file with a colour name loads in C and loads as nothing in Java; one with a mistyped letter loads in C as
  white and loads as nothing in Java.

## `PitLexer.g4`: a leading minus is accepted on `room:`, `alloc:` and `obj-rarity:`, C rejects it

Found 2026-10-17 during `/port backend/parser/PitReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `PitLexer.g4` now has `UINT` (`room:`), `ALLOC_UINT` and `OBJ_RARITY_UINT`, each with sign, `0x` prefix and tail. `innate-freq:` is an `int` in C, so `PIT_INTEGER` keeps its minus sign and has no tail. The assembler refuses a leading `-` on the unsigned three. Pinned by `roomIsReadAsStrtoulReadsIt`, `theNumbersAreReadAsStrtoulReadsThem`, `aNumberStrtoulRefusesEndsTheLoad`, `aNegativeUnsignedValueStopsTheLoad` and `aDoubleSignedNumberIsRefusedByTheLexer` in `PitReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_pit` registers those three as `uint`, and `parser_parse` in `parser.c` refuses a `uint` token that starts
  with `-` (`PARSE_ERROR_NOT_NUMBER`). It also reads with `strtoul` in base 0, so `0x1` and octal are numbers.
- `PitLexer.g4:88-90` (`PIT_INTEGER`) and `PitLexer.g4:137-139` (`ALLOC_INTEGER`) are `'-'? ('0'..'9')+`, so `room:-1`,
  `alloc:-2:-3` and `obj-rarity:-4` load: the assembler stores the numbers, and a negative room becomes
  `PIT_TYPE_NONE`. Hex and octal forms are lexer errors.
- `PitReaderTest.aNegativeUnsignedValueIsAcceptedHereWhereCRejectsIt` pins the Java result.
- `innate-freq:` is an `int` in C, so its minus sign is legal there; the assembler's 1 to 100 check rejects it as C's
  `parse_pit_innate_freq` does.
- None on the shipped data. Same family as the `PainLexer.g4` negative-serial entry above.

## `MonsterSpellGrammar.g4`: a record needs a directive after `name:` and the file needs a record, C accepts neither rule

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `monsterSpell` in `MonsterSpellGrammar.g4` takes its directives after `name:` as a `*` loop and `file` takes `*`. Pinned by `aRecordWithOnlyANameLoadsAsInC` in `MonsterSpellReaderTest`; no test pins the file with no spells. The bullets below describe the state before the fix.]

- `parse_mon_spell_name` in `mon-init.c` builds a complete record from the name alone, and every other handler only
  needs that record to exist. A name-only spell is accepted; a file with no spells loads nothing.
- `MonsterSpellGrammar.g4:133`: the `)+` closing the alternatives in `monsterSpell` needs a directive after `name:`, so
  a name-only record is a syntax error and the whole file loads as nothing.
- `MonsterSpellGrammar.g4:140`: `file` is `recordCount (monsterSpell ...)+ EOF`, so a header with no records is a syntax
  error too.
- `MonsterSpellReaderTest.aRecordWithOnlyANameIsASyntaxErrorHereWhereCAcceptsIt` pins the first.
- None on the shipped data: all 91 records carry directives. Same family as the `PitGrammar.g4` entry above.

## `MonsterSpellGrammar.g4`: lore and message lines are split into separate levels when another directive interrupts them

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: a text directive after `hit:`, `msgt:` or `effect:` now reaches the last level, and two `power-cutoff:` lines in a row give an empty level, as in C. Pinned by `loreAfterAnEffectIsAppendedToTheFirstLevelAsInC`, `aHitOrMsgtLineBetweenTwoLoreLinesAlsoLeavesOneLevelAsInC`, `loreAfterAnEffectInsideAPowerCutoffLevelJoinsThatLevelAsInC` and `twoPowerCutoffsInARowGiveAnEmptyLevelAsInC` in `MonsterSpellReaderTest`. The bullets below describe the state before the fix.]

### What C does

- `parse_mon_spell_name` makes one level (power 0) per spell, and `parse_mon_spell_power_cutoff` appends another.
- `lore:`, `lore-color-*`, `message-vis:`, `message-invis:`, `message-miss:` and `message-save:` all act on the last
  level in the chain, whatever directive came between them. So `lore:one`, `hit:100`, `lore: two` is one level with the
  lore `one two`.
- Two `power-cutoff:` lines in a row are fine: the first level is simply empty.

### What Java does

- `MonsterSpellGrammar.g4:81-103`: `powerCutoffBlock` is an optional `power-cutoff:` and then one or more text
  directives. `msgt:`, `hit:` and `effect:` are separate alternatives of `monsterSpell` at line 133, so any of them ends
  the block.
- A text directive after one of those starts a new block with no `power-cutoff:`, and the level assembler gives it power
  0. The spell ends up with two levels where C has one.
- `power-cutoff:` followed at once by `power-cutoff:` is a syntax error, because the block needs at least one text
  directive (`MonsterSpellGrammar.g4:102`).
- `MonsterSpellReaderTest.loreAfterAnEffectOpensASecondLevelHereWhereCAppendsToTheFirst`,
  `aHitOrMsgtLineBetweenTwoLoreLinesAlsoSplitsTheLevel` and `twoPowerCutoffsInARowAreASyntaxErrorHereWhereCAcceptsAnEmptyLevel`
  pin these.

### Impact

- None on the shipped data: every record keeps its text lines together, after its effects. The reader test checks
  all 91 records' level powers against the upstream file.
- A modded file that puts a `hit:` or `effect:` between two lore lines gets two levels in Java, so the later lines only
  apply from a different power than the author meant.

### Where a fix would touch

- `MonsterSpellGrammar.g4`: the text directives would need to be alternatives of `monsterSpell` itself, with
  `power-cutoff:` as its own alternative that starts a level, and the level list built in the actions. The grammar has
  to be regenerated afterwards.

## `MonsterSpellGrammar.g4` and `EffectBlock.g4`: an effect takes `effect-yx:` or `dice:` but not both, and its lines cannot come first

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: every case in this entry loads as in C. The shared block takes `effect-yx:` and `dice:` on one effect in either order, and a `dice:`, `effect-yx:` or `expr:` before the first `effect:` is dropped. `effect-msg:` is refused as C refuses it. Pinned by `effectYxThenDiceOnTheSameEffectBothLoadAsInC`, `diceThenEffectYxOnTheSameEffectBothLoadAsInC`, `aDiceLineBeforeAnyEffectIsDroppedAsInC`, `strayEffectLinesAheadOfTheFirstEffectAreDroppedAsInC` and `anEffectMsgIsARefusedLineAsInC` in `MonsterSpellReaderTest`. The bullets below describe the state before the fix.]

- `parse_mon_spell_effect_yx`, `parse_mon_spell_dice` and `parse_mon_spell_expr` in `mon-init.c` each act on the last
  effect, in any order, and return `PARSE_ERROR_NONE` without doing anything when there is no effect yet ("assume that
  this is human and not parser error"). `expr:` is likewise ignored when the effect has no dice.
- `imports/EffectBlock.g4:228-237`: `effectBlock` is `effect`, then `effectYX` or an optional `dice`, then an optional
  `effectMsg`. So `effect-yx:` and `dice:` on the same effect, in either order, are a syntax error, and a `dice:` or
  `effect-yx:` before the first `effect:` of a record is one too.
- `effect-msg:` is the other way round: `mon_spell_parser` registers no such directive, so C gives
  `PARSE_ERROR_UNDEFINED_DIRECTIVE`, and Java accepts it because the shared block does.
- `MonsterSpellReaderTest.effectYxAndDiceOnTheSameEffectAreASyntaxErrorHereWhereCTakesBoth`,
  `aDiceLineBeforeAnyEffectIsASyntaxErrorHereWhereCIgnoresIt` and `effectMsgIsAcceptedHereWhereCHasNoSuchDirective` pin
  the three.
- None on the shipped data: no spell uses `effect-yx:` or `effect-msg:`, and every `dice:` follows its `effect:`.
- [<span style="color:#006400">**CLOSED**</span> 26-11-09] The `effect-yx:` and `dice:` on one effect half: `effectBlock` now takes either, both in
  either order, or neither, and `MonsterSpellReaderTest.effectYxThenDiceOnTheSameEffectBothLoadAsInC` and
  `diceThenEffectYxOnTheSameEffectBothLoadAsInC` pin it. The before-first-`effect:` and `effect-msg:` halves closed later (see the stamp under the heading).
- The block is shared by every grammar that takes effects, so those grammars have the same shape; the C parsers differ
  from one another in which of the lines they register.

## `MonsterSpellGrammar.g4`: a negative `hit:` is accepted, C rejects it

Found 2026-10-17 during `/port backend/parser/MonsterSpellReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `MonsterSpellLexer.g4` has its own `HIT_UINT` (sign, `0x` prefix, tail), and the assembler refuses a leading `-` and reads base 0. Pinned by `aNegativeHitStopsTheLoadAsCDoes`, `aHitReadsAsStrtoulDoes` and `aHitWithNoDigitIsRefusedAsInC` in `MonsterSpellReaderTest`. The bullets below describe the state before the fix.]

- `hit` is a `uint` in `init_parse_mon_spell`, and `parser.c` rejects a `uint` token that starts with `-` with
  `PARSE_ERROR_NOT_NUMBER`.
- `imports/EffectBlockLexer.g4:137-138`: `INTEGER` is `'-'? ('0'..'9')+`, `MonsterSpellGrammar.g4:33` takes it for
  `hit:`, and `MonsterSpellAssembler.java:98` parses it with `Integer.parseInt`, so `hit:-5` loads with a hit of -5.
- `MonsterSpellReaderTest.aNegativeHitIsAcceptedHereWhereCRejectsIt` pins that.
- `strtoul` in C is called with base 0, so `hit:0x10` and `hit:010` are 16 and 8 there. `INTEGER` is decimal only: `010`
  reads as 10 and `0x10` is a lexer error. Same family as the `BlowMethodLexer.g4` `INTEGER` entry above.
- None on the shipped data, where every `hit:` is a plain number from 0 to 100.

## `MonsterBaseGrammar.g4`: a record is a fixed sequence, C takes any directives in any order

Found 2026-10-17 during `/port backend/parser/MonsterBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `monsterBase` in `MonsterBaseGrammar.g4` is `name` then `(glyph | pain | flags | desc)*`. Pinned by `directivesOutOfOrderLoadAsInC`, `aTemplateWithNoGlyphLoadsWithGlyphZeroAsInC`, `aTemplateWithNoDescLoadsWithANullDescriptionAsInC`, `aNameOnlyRecordLoadsWithEveryOtherFieldAbsentAsInC` and `everyRecordTakesItsDirectivesInItsOwnOrderAsInC` in `MonsterBaseReaderTest`. The bullets below describe the state before the fix.]

### What C does

- `init_parse_mon_base` registers `glyph`, `pain`, `flags` and `desc` as separate directives. Each handler only needs the
  record header that `parse_mon_base_name` made, so they can come in any order and any of them can be left out.
- A missing `glyph:` leaves `d_char` at 0, a missing `pain:` leaves `pain` NULL, and a missing `desc:` leaves `text`
  NULL.

### What Java does

- `MonsterBaseGrammar.g4`, rule `monsterBase`: `name`, `glyph`, `pain`, then `flags` any number of times, then `desc`
  (itself one or more `desc:` lines), in that order.
- A record with the directives in another order, or without `glyph:`, `pain:` or `desc:`, is a syntax error, and the
  whole file loads as nothing.
- `MonsterBaseReaderTest.directivesOutOfOrderAreAHardErrorHereWhereCTakesAnyOrder` and
  `aTemplateWithNoGlyphIsAHardErrorHereWhereCLeavesTheGlyphZero` pin it; `MonsterBaseReaderTest.aTemplateMissingItsDescIsAHardError`
  pins the `desc:` case.

### Impact

- None on the shipped data, where every one of the 56 records has `name:`, `glyph:`, `pain:`, optional `flags:` lines
  and `desc:` in that order.
- A hand-edited `monster_base.txt` that reorders lines loads in C and fails in Java.

### Where a fix would touch

- `MonsterBaseGrammar.g4`: `monsterBase` would become a loop over alternatives, as the other fixed-sequence entries
  above describe for `BlowMethodGrammar.g4` and `SummonGrammar.g4`.

## `MonsterBaseLexer.g4`: `flags:` cannot be empty, and the list must be `CODE | CODE`

Found 2026-10-17 during `/port backend/parser/MonsterBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: an empty `flags:` and a list split on any run of blanks and bars load as in C (Stage 7d). Pinned by `anEmptyFlagsValueLoadsWithNoFlagsAsInC` and `aFlagListSplitOnAnyRunOfBlanksAndBarsLoadsAsInC` in `MonsterBaseReaderTest`. Left over, an accepted deviation (`Accepted_Deviations.md`, "Monster base"): a blank or bar before the first flag, pinned by `aBlankOrBarBeforeTheFirstFlagIsAHardErrorHereWhereCSkipsIt`. The bullets below describe the state before the fix.]

- `init_parse_mon_base` registers `flags` as `?str`, so the value is optional, and `parse_mon_base_flags` returns
  without error when `parser_hasval` is false. Otherwise it splits with `strtok(flags, " |")`, so a space separates
  codes as well as a bar and padding is skipped.
- `MonsterBaseLexer.g4`, modes `FLAG_MODE`: `FLAG` is one code and `FLAG_OR` is a bar with an optional space either
  side. `MonsterBaseGrammar.g4`, rule `flags`, needs a `FLAG` straight after the colon.
- So `flags:` with nothing after it and `flags:ANIMAL EVIL` are both syntax errors here and both load in C.
  `MonsterBaseReaderTest.anEmptyFlagsValueIsAHardErrorHereWhereCAcceptsIt` and
  `spaceSeparatedFlagsAreAHardErrorHereWhereCSplitsOnSpaceToo` pin this.
- None on the shipped data, which writes every list as `CODE | CODE`. Same shape as the `PitLexer.g4` flag-list entry
  above, whose fix section applies here too.

## `MonsterBaseLexer.g4`: `pain:` is decimal-only, and a leading minus is accepted

Found 2026-10-17 during `/port backend/parser/MonsterBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `MonsterBaseLexer.g4` now has `UINT`, and the assembler refuses a leading `-` and reads base 0, so `pain:010` is 8 and `pain:-1` ends the load. Pinned by `aLeadingZeroPainIsReadAsOctalAsInC` and `aNegativePainIsAFatalLoadErrorAsInC` in `MonsterBaseReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_mon_base` registers `pain` as `uint`, which `parser_parse` in `parser.c` reads with `strtoul(tok, &z, 0)`
  (base 0, so `0x1` and octal `010` are numbers) and refuses when the token starts with `-`.
- `MonsterBaseLexer.g4`, rule `INTEGER`, is `'-'? ('0'..'9')+`, and the comment above it says "non-negative", which
  the rule is not. `pain:010` is 10 here and 8 in C; `pain:-1` loads as far as the assembler, which skips the record as
  an unknown pain set, where C reports a parser error. `0x1` is a lexer error.
- `MonsterBaseReaderTest.aLeadingZeroPainIsReadAsDecimalHereWhereCReadsOctal` and
  `aNegativePainIsASoftErrorHereWhereCRejectsItAsNotANumber` pin the Java result.
- None on the shipped data, which writes `1` to `12` with no leading zero. Same family as the `PainLexer.g4`
  negative-serial entry above.

## `MonsterBaseGrammar.g4` and `MonsterBaseLexer.g4` cite C line numbers

Found 2026-10-17 during `/port backend/parser/MonsterBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: neither `MonsterBaseGrammar.g4` nor `MonsterBaseLexer.g4` cites a C line number any more (checked by search on 26-11-25). The bullets below describe the state before the fix.]

- `MonsterBaseGrammar.g4` (the header comment) cites `src/mon-init.c:1069`, and `MonsterBaseLexer.g4` (header comment)
  cites `src/mon-init.c:1069` and `src/mon-init.c:1105`. They should name `init_parse_mon_base()` and
  `mon_base_parser` without a line number.
- Not a behaviour difference; recorded here because the fix is in comments.

## `MonsterGrammar.g4`: a record needs a directive after `name:` and the file needs a record, C accepts neither rule

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `monster` in `MonsterGrammar.g4` is `name` then `(...)*` and `file` takes `*`. Pinned by `aRecordWithOnlyANameLoadsAsInC` and `anEmptyFileLoadsNothingAsInC` in `MonsterReaderTest`. The bullets below describe the state before the fix.]

- `parse_monster_name` in `mon-init.c` only makes the record header, and the other 32 handlers are all optional, so
  `name:Bare` on its own is a monster in C. An empty file is accepted too.
- `MonsterGrammar.g4`, rule `monster`, is `name ( ... )+`, so a name with nothing after it is a syntax error, and rule
  `file` is `recordCount (monster)+ EOF`, so a file with the header and no record is one too. The whole file loads as
  nothing.
- `MonsterReaderTest.aRecordWithOnlyANameIsAHardErrorHereWhereCAcceptsIt` and
  `aFileOfOnlyTheHeaderIsAHardErrorHereWhereCAcceptsAnEmptyFile` pin it.
- None on the shipped data, where all 624 records carry directives. Same shape as the `PitGrammar.g4` entry above.

## `MonsterLexer.g4`: `color:` takes one letter, C also takes a name

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: `COLOUR_LINE` in `MonsterLexer.g4` takes the whole value, and `MonsterAssembler` sends it through `ColourEnum.fromCode(String)` and makes a miss white, so `color:white` is white, and `color:q`, `color:nonsense` and `color:Shade` are white as in C. `Shade` is white because `COLOUR_SHADE` was removed from `ColourEnum` on 26-11-20. Pinned by `aColourNameIsAcceptedAsInC` in `MonsterReaderTest` and the `color:q` and `color:nonsense` cases in `MonsterAssemblerColourTest`. Left over, parked 2026-11-20 for a later release (`Parked.md`): C cuts a `sym` at the next `:` and skips leading colons, but this lexer takes the rest of the line, so `color:r:junk` is red in C and white in Java. None of the shipped data is written that way. The bullets below describe the state before the fix.]

- `parse_monster_color` reads `color` as a `sym` and, when it is longer than one character, passes it to
  `color_text_to_attr`, so `color:white` is accepted. A one-character value goes through `color_char_to_attr`.
- `MonsterLexer.g4`, mode `COLOUR_MODE`, has `COLOUR_CHAR : COLOUR_CODE`, the 28 one-letter codes only. The `Colours`
  import already defines `COLOUR_NAME`, but this lexer does not use it. `color:white` is a lexer error and the file
  loads as nothing.
- `MonsterReaderTest.aColourNameIsAHardErrorHereWhereCAcceptsOne` pins it.
- None on the shipped data, where every `color:` is one letter. Same family as the `PitLexer.g4` `color:` entry above.

## `MonsterGrammar.g4`: `message-vis:`, `message-invis:` and `message-miss:` need a message with no colon in it

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `message-vis:`, `message-invis:` and `message-miss:` take the rest of the line, colons included, and a message with no text loads as empty. Pinned by `aMessageContainingAColonKeepsTheRestOfTheLineAsInC` and `aMessageWithNoTextLoadsAsEmptyAsInC` in `MonsterReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_monster` registers these as `sym spell ?str message`. The message is optional, a missing or blank one is
  stored as `""`, and as the last field it takes the rest of the line, colons included.
- `MonsterLexer.g4`, mode `DELIMITED`: `DELIMITED_STRING` stops at a colon, and the rules `messageVis`, `messageInvis`
  and `messageMiss` need `DELIMITED_STRING COLON DELIMITED_STRING`. `message-vis:SHRIEK` is a syntax error, and so is
  `message-vis:SHRIEK:It says: hello`, where the second colon starts a stray token.
- `MonsterReaderTest.aMessageWithNoTextIsAHardErrorHereWhereCTakesItAsEmpty` and
  `aMessageContainingAColonIsAHardErrorHereWhereCKeepsTheRestOfTheLine` pin this.
- None on the shipped data, where every message has text and none contains a colon.

## `MonsterLexer.g4`: a bare number as the `friends:` or `friends-base:` count is a syntax error

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-23: `FRIEND_INTEGER` no longer exists. `FRIEND_CHANCE` mode reads the chance as `FRIEND_UINT`, then `FRIENDS_MODE` reads the count as `FRIEND_DICE`, which is `SIMPLE_DICE_STRING_BODY` and so takes a bare number as its base-only alternative. `friends:100:5:Somebody` loads with 0 dice and 0 sides, as C does. Pinned by `aBareNumberFriendCountLoadsAsInCWhereParseRandomAcceptsIt` in `MonsterReaderTest`, which replaces `aBareNumberFriendCountIsAHardErrorHereWhereCReadsItAsARandomValue` and passed on 26-11-23. The bullets below describe the state before the fix.]

- Both directives are `uint chance rand number sym name ?sym role`. `parse_random` in `parser.c` accepts `5` (a base
  and no dice), and the handler keeps only `number.dice` and `number.sides`.
- `MonsterLexer.g4`, mode `FRIENDS_MODE`: `FRIEND_INTEGER` is declared before `FRIEND_DICE`, so `5` lexes as
  `FRIEND_INTEGER` and rules `friends` and `friendsBase` expect `FRIEND_DICE`. `friends:100:5:Somebody` is a syntax
  error. `M4` is accepted, as `FRIEND_DICE` is the only rule that matches it.
- `MonsterReaderTest.aBareNumberFriendCountIsAHardErrorHereWhereCReadsItAsARandomValue` pins it.
- None on the shipped data, where every count has a `d`.

## `MonsterLexer.g4`: integers are decimal-only, and a leading minus is accepted on unsigned fields

Found 2026-10-17 during `/port backend/parser/MonsterReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `MonsterLexer.g4` now reads the `int` fields through `INTEGER` (sign, `0x` prefix) and the `uint` fields through `MON_UINT`, `FRIEND_UINT` and `DROP_UINT` (sign, `0x` prefix, tail). The assembler refuses a leading `-` on the unsigned ones and reads base 0. Pinned by `aLeadingZeroSpeedIsReadAsOctalAsInC`, `aHexSpeedIsReadAsSixteenAsInC`, `aNegativeSpellPowerIsRefusedAsInCsUint`, `aNegativeDropChanceIsRefusedAsInCsUint`, `aDropWithANegativeMinOrMaxIsRefusedAsInCsUint` and `aNegativeFriendChanceIsRefusedAsInCsUint` in `MonsterReaderTest`. One case stays an accepted deviation: a negative `spell-power:` overwritten by a later `depth:` (`Accepted_Deviations.md`, "Monster"). The bullets below describe the state before the fix.]

- `int` fields (`speed`, `hit-points`, `light`, `hearing`, `smell`, `armor-class`, `sleepiness`, `depth`, `rarity`,
  `experience`, `innate-freq`, `spell-freq`) are read by `parser_parse` with `strtol(tok, &z, 0)`, base 0, so `010` is 8
  and `0x10` is 16. `uint` fields (`spell-power`, and the `chance`, `min` and `max` of `drop:` and `drop-base:`, and the
  chance of `friends:` and `friends-base:`) use `strtoul` and refuse a token that starts with `-`.
- `MonsterLexer.g4`: `MON_INTEGER`, `DROP_INTEGER` and `FRIEND_INTEGER` are all `'-'? ('0'..'9')+`. `speed:010` is 10
  here and 8 in C, `speed:0x10` is a lexer error, and `spell-power:-1` and a `drop:` chance of `-5` get as far as the
  assembler, which keeps both.
- `MonsterReaderTest.aLeadingZeroSpeedIsReadAsDecimalHereWhereCReadsOctal`, `aHexSpeedIsAHardErrorHereWhereCReadsItAsSixteen`,
  `aNegativeSpellPowerIsAcceptedHereWhereCRejectsAUint` and `aNegativeDropChanceIsAcceptedHereWhereCRejectsAUint` pin
  the Java result.
- None on the shipped data, which writes plain decimal numbers with no sign on an unsigned field. Same family as the
  `MonsterBaseLexer.g4` `pain:` entry above.

## `SlayGrammar.g4`: a second `race-flag:` or `base:` in one record overwrites, C rejects it

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-19: `SlayGrammar.g4` marks a second `race-flag:` or `base:` `"ERROR"` and `SlayAssembler.java` throws, so the load stops as in C. `SlayReaderTest.secondRaceFlagInOneRecordIsRefusedAsInC` and `secondBaseInOneRecordIsRefusedAsInC` pin it. The bullets below describe the state before the fix.]

- `parse_slay_race_flag` and `parse_slay_base` in `obj-init.c` both return `PARSE_ERROR_INVALID_SLAY` when the slay
  already has a race flag or a base ("Flag or base, not both nor multiple race flags"), and the load stops.
- `SlayGrammar.g4`, rule `slay`: `raceFlag { raceFlagInit = ... }` and `base { baseInit = ... }` simply overwrite, so the
  last of two `race-flag:` lines wins. `SlayAssembler.java` only rejects the case where both strings are non-empty, so
  two `race-flag:` lines, or two `base:` lines, load as one slay with no error.
- The grammar comment says a repeated directive keeps the last value "as in C". That holds for `name:`, the three
  numbers and both verbs, and not for these two.
- `SlayReaderTest.secondRaceFlagInOneRecordKeepsTheLastHereWhereCRejects` and
  `secondBaseInOneRecordKeepsTheLastHereWhereCRejects` pinned the Java result; they are now the two
  `...IsRefusedAsInC` tests named above.
- None on the shipped data, where every record has exactly one `race-flag:` and no `base:`.

## `SlayLexer.g4`: `INTEGER` accepts a leading minus and decimal only, and the comment says the assembler checks the range

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: the token is now `UINT`, which takes an optional sign, an optional `0x` prefix and a tail, so `multiplier:0x10` lexes. `SlayAssembler.assemble` refuses a leading `-` first and then reads the text in base 0 through `ParseUtils.parseIntString`, so `010` is 8, as in C, and the comment above `UINT` is true. The pinning tests are now `SlayReaderTest.negativeMultiplierStopsTheLoadAsParserGetUintRefusesIt` and `SlayAssemblerTest.aLeadingZeroIsOctalAsStrtoulBaseZeroReadsIt`. The bullets below describe the state before the fix.]

- `multiplier`, `o-multiplier` and `power` are registered as `uint`. `parser_parse` in `parser.c` reads a `uint` with
  `strtoul(tok, &z, 0)` and returns `PARSE_ERROR_NOT_NUMBER` when the token starts with `-`, and base 0 means `010` is 8
  and `0x10` is 16.
- `SlayLexer.g4`: `INTEGER : '-'? ('0'..'9')+`. `multiplier:-2` lexes, `SlayAssembler.java` keeps it, and the slay loads
  with a multiplier of -2. `multiplier:010` is 10 here and 8 in C, and `multiplier:0x10` is a lexer error.
- The comment above `INTEGER` says "range is validated in the assembler". `SlayAssembler.java` only calls
  `Integer.parseInt`, so nothing checks the sign.
- `SlayReaderTest.negativeMultiplierLoadsHereWhereCParserGetUintRejectsIt` pins the Java result.
- None on the shipped data, which writes plain unsigned decimals. Same family as the `MonsterLexer.g4` integers entry
  above.

## `SlayGrammar.g4`: a file with no slay records is a syntax error

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `file` in `SlayGrammar.g4` takes `*`. Pinned by `anEmptyFileLoadsNothingAsInC` in `SlayReaderTest`. The bullets below describe the state before the fix.]

- `run_parse_slay` and `finish_parse_slay` accept a `slay.txt` with no records: the chain is empty and `slay_max` ends
  at 1.
- `SlayGrammar.g4`, rule `file`: `(slay { ... })+` needs at least one, so a header-only file is a hard error with no
  items.
- `SlayReaderTest.headerOnlyFileIsAHardErrorHereWhereCAcceptsAnEmptyFile` pins it.
- None in practice, since the game always ships a populated `slay.txt`.

## `SlayGrammar.g4` and `SlayLexer.g4`: comments cite C line numbers

Found 2026-10-17 during `/port backend/parser/SlayReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: both headers now name `init_parse_slay()` and `slay_parser` in `obj-init.c` with no line numbers. The bullets below describe the state before the fix.]

- `SlayGrammar.g4` cites `init_parse_slay() (src/obj-init.c:786)`, and `SlayLexer.g4` cites `init_parse_slay()
  (src/obj-init.c:786-798)` and `slay_parser (src/obj-init.c:851)`.
- The line numbers drift whenever a function in `obj-init.c` is stamped as ported. Name the file and function only.

## `BrandGrammar.g4`: directives must come in one fixed order, and a missing or repeated one is a syntax error that costs the whole file

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `brand` in `BrandGrammar.g4` is `code` then any mix of the other directives, and a left-out one is zero as in C. Pinned by `directivesInAnyOrderLoadAsInC`, `aLeftOutPowerIsZeroAsInC`, `aLeftOutResistFlagIsRfNoneAsInC`, `oneRecordMissingADirectiveDoesNotCostTheFile`, `aRepeatedDirectiveKeepsTheLastValueAsCOverwrites` and `aCodeAloneLoadsWithEveryOtherFieldZeroedAsInC` in `BrandReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_brand` in `obj-init.c` registers each directive on its own, so `parser_parse` runs them in whatever order
  the file gives, a left-out directive leaves the zero-filled field (`power` 0, `resist_flag` 0, `name` and `verb`
  `NULL`), and a repeated one overwrites (`parse_brand_name` frees the old string first).
- `BrandGrammar.g4`, rule `brand`: `code name verb multiplier o-multiplier power resist-flag (vuln-flag)?` in exactly
  that order. `verb:` before `name:`, a missing `power:` or `resist-flag:`, a second `name:` and a `vuln-flag:` ahead of
  `resist-flag:` are all syntax errors.
- A syntax error is a hard error, so one malformed record empties the whole file, where C stops at the line that failed.
- `BrandReaderTest.directivesOutOfOrderAreAHardErrorHereWhereCTakesAnyOrder`, `missingPowerIsAHardErrorHereWhereCLeavesItZero`,
  `missingResistFlagIsAHardErrorHereWhereCLeavesFlagZero`, `oneBadRecordSyntaxCostsTheWholeFileHereWhereCStopsAtThatRecord`
  and `repeatedNameIsAHardErrorHereWhereCOverwrites` pin the Java result.
- None on the shipped data, where every record has the same eight directives in this order (`vuln-flag:` only on four).
  Same family as the `SlayGrammar.g4` entry above.

## `BrandGrammar.g4`: a file with no brand records is a syntax error

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `file` in `BrandGrammar.g4` takes `*`. Pinned by `aFileWithNoRecordsLoadsNoBrandsAsInC` in `BrandReaderTest`. The bullets below describe the state before the fix.]

- `run_parse_brand` and `finish_parse_brand` accept a `brand.txt` with no records: the chain is empty and `brand_max`
  ends at 1.
- `BrandGrammar.g4`, rule `file`: `(brand { ... })+` needs at least one, so a header-only file is a hard error with no
  items.
- `BrandReaderTest.headerOnlyFileIsAHardErrorHereWhereCAcceptsAnEmptyFile` pins it.
- None in practice, since the game always ships a populated `brand.txt`.

## `BrandLexer.g4`: `INTEGER` accepts a leading minus and decimal only, and the comment says the assembler checks the range

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: the token is now `UINT`, which takes an optional sign, an optional `0x` or `0X` prefix, hex digits and a tail, so `multiplier:0x10` lexes and loads as 16, and `010` is 8. `BrandAssembler.assemble` already read the text through `ParseUtils.parseIntString` and refused a leading `-` through `ParseUtils.minusFound` (the `Integer.parseInt` claim below was out of date before this fix), and the comment above `UINT` in `BrandLexer.g4` now says what the rule takes. The pinning tests are now `BrandReaderTest.negativeMultiplierEndsTheLoadAsCParserGetUintDoes`, `minusZeroEndsTheLoadAsInC`, `leadingZeroNumberIsOctalAsInC`, `hexNumberIsSixteenAsStrtoulBaseZeroReadsIt`, `anUpperCasePrefixAndUpperCaseDigitsAreHexToo`, `aPlusSignBeforeAHexNumberIsAccepted` and `aMinusSignBeforeAHexNumberEndsTheLoad`. The bullets below describe the state before the fix.]

- `multiplier`, `o-multiplier` and `power` are registered as `uint`, so `parser_parse` in `parser.c` reads them with
  `strtoul(tok, &z, 0)`, refuses a token that starts with `-`, and reads `010` as 8 and `0x10` as 16.
- `BrandLexer.g4`: `INTEGER : '-'? ('0'..'9')+`. `multiplier:-2` lexes and loads as -2, `multiplier:010` is 10, and
  `multiplier:0x10` is a lexer error. The comment above `INTEGER` says "range is validated in the assembler", and
  `BrandAssembler.java` only calls `Integer.parseInt`.
- `BrandReaderTest.negativeMultiplierLoadsHereWhereCParserGetUintRejectsIt`, `leadingZeroNumberIsDecimalHereWhereCReadsOctal`
  and `hexNumberIsAHardErrorHereWhereCReadsItAsSixteen` pin the Java result.
- None on the shipped data, which writes plain unsigned decimals. Same family as the `SlayLexer.g4` entry above.

## `BrandGrammar.g4` and `BrandLexer.g4`: comments cite a C line number, already stale

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: neither `BrandGrammar.g4` nor `BrandLexer.g4` cites a C line number any more (checked by search on 26-11-25). The bullets below describe the state before the fix.]

- `BrandGrammar.g4` cites `init_parse_brand() (src/obj-init.c:959)` and `BrandLexer.g4` cites the same line for the
  directive table. `init_parse_brand` is no longer at 959, and the number moves again whenever a function in
  `obj-init.c` is stamped as ported. Name the file and function only.

## `BrandGrammar.g4`: the comment on rule `brand` says six of ten brands carry a `vuln-flag:`, it is four

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: the comment on rule `brand` in `BrandGrammar.g4` no longer says six of ten (a search for the phrase on 26-11-25 finds nothing). The bullets below describe the state before the fix.]

- The comment above rule `brand` reads "only six of ten shipped brands carry a vuln-flag". `brand.txt` has four
  `vuln-flag:` lines (FIRE_3, COLD_3, FIRE_2, COLD_2), in the shipped copy and in the upstream file.
- `BrandReaderTest.realFileHoldsEveryFieldOfEveryRecordInCsLastFirstOrder` pins which four.

## `ItemObjectGrammar.g4`: a record with only a `name:` line is a syntax error, C accepts it

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `itemObject` in `ItemObjectGrammar.g4` is `name` then `(...)*`. Pinned by `aRecordWithOnlyANameLoadsAsInC` in `ItemObjectReaderTest`. The bullets below describe the state before the fix.]

- `parse_object_name` in `obj-init.c` starts the record and nothing else is required, so a `name:` line on its own is
  a kind with every field 0.
- `ItemObjectGrammar.g4:249`: the directives after `name:` are a `( ... )+` loop, so at least one must follow.
- `ItemObjectReaderTest.aRecordWithOnlyANameLineIsASyntaxErrorHereWhereCAcceptsIt` pins it.
- None on the shipped data, where every record has a `type:` at least. A modded `object.txt` with a bare name loads in
  C and loads as nothing in Java.
- Same family as the `BlowEffectGrammar.g4` name-only-record difference in `docs/precis/261017.md`.

## `ItemObjectGrammar.g4`: a later `curse:` for the same name replaces an earlier one, C only ever raises it

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: a later `curse:` with no power leaves an earlier one alone, as C does. Pinned by `aLaterZeroPowerCurseLeavesAnEarlierOneAsInC` and `aZeroPowerCurseBeforeANonZeroOneLeavesTheNonZeroOne` in `ItemObjectReaderTest`. The bullets below describe the state before the fix.]

- `parse_object_curse` in `obj-init.c` writes `k->curses[i] = power` only when `power > 0`, and nothing clears a slot.
  So `curse:teleportation:50` then `curse:teleportation:0` leaves 50, and `0` then `50` leaves 50.
- `ItemObjectGrammar.g4:245`: `curseInit.put(name, power)` keeps the last line per name, so the `0` replaces the `50`, and
  `ItemObjectAssembler.java` then drops it as a zero-power curse. The reverse order does keep the 50, as C does.
- Two lines for the same curse with different non-zero powers give the last in both, so only a trailing zero differs.
- `ItemObjectReaderTest.aLaterZeroPowerCurseDropsAnEarlierOneHereWhereCKeepsIt` and
  `aZeroPowerCurseBeforeANonZeroOneLeavesTheNonZeroOne` pin the two orders.
- None on the shipped data: the only `curse:` lines are the two `curse:teleportation:100`.

## `ItemObjectLexer.g4`: the spaces around `to` in `alloc:` are optional, C requires them

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: in `ItemObjectLexer.g4`, `ALLOC_TO` is now `(' ' | '\t')+ 'to' (' ' | '\t')+` and `ALLOC_COLON` is `':' (' ' | '\t')*`. So `1to100`, `1 to100` and `1to 100` are refused as in C, and two spaces, tabs, or a blank or tab before the first figure all load as in C. That second half was a strict-side difference this entry never listed. A blank or tab after the last figure already loaded through the `NL` fragment in `imports/CommentsAndEol.g4`. The committed lexer was regenerated. Pinned by `allocWithNoBlankEitherSideOfToIsAHardErrorAsInC` (flipped from `allocWithNoSpacesAroundToIsAcceptedHereWhereCRejectsIt`) and `allocWithAnyRunOfBlanksOrTabsRoundTheFiguresLoadsAsInC` in `ItemObjectReaderTest`, which passes (113). The bullets below describe the state before the fix.]

- `parse_object_alloc` hands the range text to `grab_int_range` with the separator `to`. That function requires white
  space after the first number and after the separator, so `alloc:5:1to100` and `alloc:5:1 to100` are
  `PARSE_ERROR_INVALID_ALLOCATION`.
- `ItemObjectLexer.g4:133-135`: `ALLOC_TO` is `' '? 'to' ' '?`, so both load.
- `ItemObjectReaderTest.allocWithNoSpacesAroundToIsAcceptedHereWhereCRejectsIt` pins it. `allocWithoutToIsAHardError`
  pins that a missing `to` is refused in both.
- Lenient rather than harmful; none on the shipped data, which always writes `N to M`.

## `imports/AngbandDisplayCharacter.g4`: an unknown `graphics:` colour is a lexer error, C falls back to white

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: `COLOUR_VALUES` in `imports/AngbandDisplayCharacter.g4` takes the rest of the line, and the `ItemObject`, `Trap`, `TerrainFeature`, `Artifact` and `ClassSpellBook` assemblers each make a `ColourEnum.fromCode(String)` miss white, so `graphics:|:q`, `graphics:^:nonsense` and `graphics:^:Shade` give white as in C. `Shade` is white because `COLOUR_SHADE` was removed from `ColourEnum` on 26-11-20. Pinned by `anUnknownColourFallsBackToWhiteAsInC` in `ItemObjectReaderTest`, `anUnknownColourNameDrawsWhiteAsInC` in `TrapReaderTest` and `TerrainReaderTest`, and `theGraphicsColourIsMatchedAsCMatchesItAndAnUnknownOneIsWhite` in `ArtifactReaderTest`. Left over, parked 2026-11-20 for a later release (`Parked.md`): C cuts a `sym` at the next `:` and skips leading colons, but this lexer takes the rest of the line, so `graphics:^:r:junk` is red in C and white in Java. None of the shipped data is written that way. The bullets below describe the state before the fix.]

- `parse_object_graphics` in `obj-init.c` calls `color_text_to_attr` for a colour longer than one character and
  `color_char_to_attr` for one character. Both answer white when nothing matches, so `graphics:|:q` is a white `|`.
- `imports/AngbandDisplayCharacter.g4:103`: `COLOUR_VALUES` is a fixed set of colour codes and names. `q` and `9` match
  nothing, so the lexer reports `token recognition error` and the whole file loads as nothing, not just the record.
  `ItemObjectAssembler.java` has an "invalid colour" soft error, which can now only fire for a code the lexer accepts
  and `ColourEnum.fromCode` does not.
- `ItemObjectReaderTest.anUnknownColourIsAHardErrorHereWhereCFallsBackToWhite` pins it for `9` and `q`.
- None on the shipped data. The import is shared, so every grammar with a `graphics:` line has the same behaviour; the
  C handlers differ from one another in how they treat an unknown colour.

## `ItemObjectGrammar.g4` and `EffectBlock.g4`: `effect-msg:` is accepted on an object, C has no such directive

Found 2026-10-17 during `/port backend/parser/ItemObjectReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `effect-msg:` is refused on an object, as C refuses it. Pinned by `anEffectMsgIsARefusedLineAsInC` in `ItemObjectReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_object` in `obj-init.c` registers `effect`, `effect-yx`, `dice` and `expr` but no `effect-msg`, so C
  gives `PARSE_ERROR_UNDEFINED_DIRECTIVE`. The object-level texts are `msg:` and `vis-msg:`.
- `ItemObjectGrammar.g4:235` takes the shared `effectBlock`, which accepts `effect-msg:`.
- `ItemObjectReaderTest.effectMsgIsAcceptedHereWhereCHasNoSuchDirective` pins it. Same shared-block cause as the
  `MonsterSpellGrammar.g4` entry above, which also covers the `effect-yx:` / `dice:` shape.
- None on the shipped data.

## `ObjectBaseGrammar.g4`: a fixed shape of directives, C takes any order and any omission

Found 2026-10-17 during `/port backend/parser/ObjectBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: every departure in this entry is closed or recorded. A file with no `default:` line, a file with no record, a record with no `graphics:` and a repeated `break:`, `graphics:` or `max-stack:` load as in C, and `flags:` splits on any run of blanks and bars. Pinned by `aFileWithNoDefaultLineLoadsWithZeroDefaultsAsInC`, `aFileWithNoRecordLoadsOnlyTheSyntheticNoneBaseAsInC`, `aRecordWithNoGraphicsLineLoadsWithDarkAsInC`, `aRepeatedBreakLineOverwritesAsInC` and `aRepeatedMaxStackLineOverwritesAsInC` in `ObjectBaseReaderTest`. The `default:` line after the first `name:` is the accepted deviation described below. The bullets below describe the state before the fix.]

**Status 2026-11-13.** The `default:` line placed after the first `name:` is [<span style="color:#006400">**CLOSED**</span> 26-11-13: accepted deviation, parked for a later version, recorded in `docs/Accepted_Deviations.md` under "Object base". Pinned by `aDefaultLineAfterARecordIsAHardErrorHereWhereCAcceptsIt` and `aDefaultLineInsideARecordIsAHardErrorHereWhereCAcceptsIt` in `ObjectBaseReaderTest`; the first is the renamed pin listed below.] The other departures were re-checked on 2026-11-25 and are closed (see the stamp under the heading); the rest of the text below is the state of 2026-10-17.

### What C does

- `init_parse_object_base` in `obj-init.c` registers `default`, `name`, `graphics`, `break`, `max-stack` and `flags` as
  independent handlers.
- `parse_object_base_defaults` can run any number of times, anywhere, including never. Each call overwrites one field
  of the parser's defaults, and `parse_object_base_name` copies those defaults into the record it starts, so a
  `default:` line only affects the records after it.
- The four record handlers only need a record to exist (`PARSE_ERROR_MISSING_RECORD_HEADER` otherwise). They can come
  in any order, any can be left out, and a repeated `graphics:`, `break:` or `max-stack:` overwrites. A record with
  no `graphics:` keeps colour 0.
- `finish_parse_object_base` accepts a file with no record at all.

### What Java does

- `ObjectBaseGrammar.g4:162`: the `file` rule is `recordCount (default_value)+ (object_base)+ EOF`, so the file needs at
  least one `default:` line, all of them before the first `name:`, and at least one record.
- `ObjectBaseGrammar.g4:125`: the `object_base` rule is `name graphics (break_chance)? (max_stack)? (flags)*`, so
  `graphics:` is compulsory, `break:` must precede `max-stack:`, `flags:` must come last, and `break:` or `max-stack:`
  may appear once.
- Each departure is a syntax error, and a syntax error returns no items, so one misplaced line costs the whole file.
- `ObjectBaseReaderTest` pins seven of them: `aFileWithNoDefaultLineIsAHardErrorWhereCAcceptsIt`,
  `aDefaultLineAfterARecordIsAHardErrorWhereCAcceptsIt`, `aFileWithNoRecordIsAHardErrorWhereCAcceptsIt`,
  `aRecordWithNoGraphicsLineIsAHardErrorWhereCAcceptsIt`, `maxStackBeforeBreakIsAHardErrorWhereCAcceptsAnyOrder`,
  `aRepeatedBreakLineIsAHardErrorWhereCLetsItOverwrite` and `flagsSeparatedBySpacesAloneAreAHardErrorWhereCAcceptsThem`.

### Impact

- None on the shipped data, which has the one shape the grammar wants.
- A modded `object_base.txt` that reorders directives, drops `graphics:` or sets the defaults part-way down loads in C
  and fails in Java.
- The same comparison applies to every grammar that wrote a fixed record shape; `BrandGrammar.g4` is the same family.

## `ObjectBaseLexer.g4`: `flags:` needs a pipe between names, C splits on spaces as well

Found 2026-10-17 during `/port backend/parser/ObjectBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `flags:` splits on any run of blanks and bars (Stage 7d). Pinned by `aDelimiterOrBlankOnlyFlagsLineLoadsWithNoFlagsAsInC`, `aLeadingOrTrailingDelimiterOnFlagsLoadsAsInC` and `aFlagsLineWithNoFinalNewlineLoadsAsInC` in `ObjectBaseReaderTest`. A bare `flags:` that loads empty where C refuses it is parked (`Parked.md`). The bullets below describe the state before the fix.]

- `parse_object_base_flags` in `obj-init.c` runs `strtok(s, " |")`, so `flags:HATES_ACID HATES_FIRE` is two flags in C.
- `ObjectBaseLexer.g4:124`: `FLAG_OR` is `' '? '|' ' '?`, so a bare space is not a separator; the second name is a
  token recognition error and the whole file loads as nothing.
- `ObjectBaseReaderTest.flagsSeparatedBySpacesAloneAreAHardErrorWhereCAcceptsThem` pins it.
- None on the shipped data, which always writes ` | `. `A|B` with no spaces works in both.

## `ObjectBaseLexer.g4`: the header comment names handlers C does not have

Found 2026-10-17 during `/port backend/parser/ObjectBaseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: the header of `ObjectBaseLexer.g4` now names `parse_object_base_defaults` and the other five handlers `obj-init.c` has, which a search of `obj-init.c` on 26-11-25 confirms. The bullets below describe the state before the fix.]

- `ObjectBaseLexer.g4:23` refers to `parse_object_base_default_*`, which suggests one handler per default. C has a single
  `parse_object_base_defaults` that tests the label (`break-chance` or `max-stack`) and returns
  `PARSE_ERROR_UNDEFINED_DIRECTIVE` for any other.
- A comment fix only; no behaviour difference.

## `CurseGrammar.g4`: a second `msg:` replaces the first, C appends it

Found 2026-10-17 during `/port backend/parser/CurseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: in `CurseGrammar.g4` the `msg` alternative starts from `msgInit = null` and appends a repeat with no separator, as `string_append` does. `CurseReaderTest` passes. The bullets below describe the state before the fix; the pinning test is now `aSecondMsgLineIsAppendedToTheFirstAsCDoes`.]

- `parse_curse_msg` in `obj-init.c` runs `curse->obj->effect_msg = string_append(curse->obj->effect_msg, parser_getstr(p, "text"))`,
  so two `msg:` lines in one record run together with no separator, as `desc:` does.
- `CurseGrammar.g4:135`: `msg { msgInit = $msg.msgStr; }` assigns, so the second line replaces the first.
- `CurseReaderTest.aSecondMsgLineReplacesTheFirstHereWhereCAppendsIt` pins it (`msg:A` then `msg:B` gives `B`, C gives `AB`).
- None on the shipped data: no curse has two `msg:` lines.
- Same family as the `BlowEffectGrammar.g4` `desc:` entry at the top of this file. `desc:` is fine here: `CurseGrammar.g4`
  collects every line and `CurseAssembler` joins them with no separator, as C does.

## `CurseGrammar.g4`: a record needs a directive after `name:` and the file needs a record, C accepts neither rule

Found 2026-10-17 during `/port backend/parser/CurseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `curseRecord` in `CurseGrammar.g4` is `name` then `(...)*` and `file` takes `*`. Pinned by `aRecordWithOnlyANameLoadsAsInC` and `aFileWithNoRecordsLoadsNothingAsInC` in `CurseReaderTest`. The bullets below describe the state before the fix.]

- `parse_curse_name` in `obj-init.c` builds a complete record from the name alone, and `finish_parse_curse` copes with an
  empty chain (`curse_max` becomes 1, only the blank slot).
- `CurseGrammar.g4:139`: the `)+` closing the directive alternatives in `curseRecord` needs at least one directive after
  `name:`, so a name-only record is a syntax error and the whole file loads as nothing.
- `CurseGrammar.g4:146`: `file` is `recordCount (curseRecord ...)+ EOF`, so a file with the header and no records is a
  syntax error too.
- `CurseReaderTest.aRecordWithOnlyANameIsAHardErrorHereWhereCAcceptsIt` and
  `aFileWithNoRecordsIsAHardErrorHereWhereCLoadsNothing` pin both.
- None on the shipped data: all 27 records carry directives. Same family as the `PitGrammar.g4` entry above.

## `CurseGrammar.g4` and `EffectBlock.g4`: the effect lines are a fixed block, and a second `dice:` is a syntax error

Found 2026-10-17 during `/port backend/parser/CurseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: every case in this entry loads as in C: `effect-yx:` and `dice:` in either order, a second `dice:` replacing the first, a `dice:` before the first `effect:` dropped, and `effect-msg:` refused. Pinned by `effectYxThenDiceOnTheSameEffectBothLoadAsInC`, `diceThenEffectYxOnTheSameEffectBothLoadAsInC`, `aDiceLineBeforeAnyEffectIsDroppedAsInC`, `aSecondDiceLineOnOneEffectReplacesTheFirstAsInC` and `anEffectMsgIsARefusedLineAsInC` in `CurseReaderTest`. The bullets below describe the state before the fix.]

- `parse_curse_effect_yx`, `parse_curse_dice` and `parse_curse_expr` in `obj-init.c` act on the curse's last effect, in any
  order, and return `PARSE_ERROR_NONE` without doing anything when there is no effect yet. `parse_curse_dice` frees the
  effect's old dice and installs the new ones, so a second `dice:` line replaces the first.
- `CurseGrammar.g4:127`: the `effectBlock` alternative is the shared block, which is `effect:`, then `effect-yx:` or one
  optional `dice:`, then an optional `effect-msg:`. So these are all syntax errors in Java and fine in C:
  a `dice:` before the first `effect:`, `effect-yx:` and `dice:` on the same effect, and two `dice:` lines on one effect.
- `effect-msg:` is the other way round: `init_parse_curse` registers no such directive, so C gives
  `PARSE_ERROR_UNDEFINED_DIRECTIVE`, and Java accepts it because the shared block does.
- `CurseReaderTest.aDiceLineBeforeAnyEffectIsAHardErrorHereWhereCIgnoresIt`,
  `effectYxAndDiceOnTheSameEffectAreAHardErrorHereWhereCTakesBoth`,
  `aSecondDiceLineOnOneEffectIsAHardErrorHereWhereCReplacesTheFirst` and
  `effectMsgIsAcceptedHereWhereCHasNoSuchDirective` pin the four. Several `effect:` lines on one curse work in both
  (`severalEffectsOnOneCurseAllLoadInOrder`).
- [<span style="color:#006400">**CLOSED**</span> 26-11-09] The `effect-yx:` and `dice:` on one effect case: the pin is now
  `CurseReaderTest.effectYxThenDiceOnTheSameEffectBothLoadAsInC`, with `diceThenEffectYxOnTheSameEffectBothLoadAsInC` for the
  other order. The `dice:` before the first `effect:`, the second `dice:` and `effect-msg:` cases closed later (see the stamp under the heading).
- None on the shipped data: no curse uses `effect-yx:` or `effect-msg:`, and every `dice:` follows its `effect:`.
- Same shared-block cause as the `MonsterSpellGrammar.g4` and `ItemObjectGrammar.g4` entries above; the second-`dice:`
  case is new to this one.

## `CurseLexer.g4`: `flags:`, `values:` and `conflict-flags:` need a pipe between names, C splits on spaces as well

Found 2026-10-17 during `/port backend/parser/CurseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `flags:`, `values:` and `conflict-flags:` split on any run of blanks and bars (Stage 7d). Pinned by `anyRunOfBlanksAndBarsSeparatesFlagsAsInC`, `anyRunOfBlanksAndBarsSeparatesValuesAsInC` and `anyRunOfBlanksAndBarsSeparatesConflictFlagsAsInC` in `CurseReaderTest`. A bare line that loads empty where C refuses it is parked (`Parked.md`). The bullets below describe the state before the fix.]

- `parse_curse_flags`, `parse_curse_values` and `parse_curse_conflict_flags` in `obj-init.c` each run `strtok(s, " |")`, so
  `flags:AGGRAVATE AFRAID` is two flags in C and `values:STR[-1] INT[-1]` is two values.
- `CurseLexer.g4:81` (`FLAG_OR`) and `CurseLexer.g4:63` (`VALUE_OR`) are `' '? '|' ' '?`, so a bare space is not a
  separator; the second name is a token recognition error and the whole file loads as nothing.
- `CurseReaderTest.flagsSeparatedBySpacesAloneAreAHardErrorHereWhereCAcceptsThem`,
  `valuesSeparatedBySpacesAloneAreAHardErrorHereWhereCAcceptsThem` and
  `conflictFlagsSeparatedBySpacesAloneAreAHardErrorHereWhereCAcceptsThem` pin it.
- None on the shipped data, which always writes ` | `. Same family as the `ObjectBaseLexer.g4` entry above.

## `CurseLexer.g4`: integers are decimal-only with no plus sign, C reads them with `strtol` base 0

Found 2026-10-17 during `/port backend/parser/CurseReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `weight:` and the three `combat:` numbers now lex as `EFFECT_INTEGER` from `imports/EffectBlockLexer.g4` (sign, `0x` prefix, tail), read in base 0. The `values:` figures stay decimal, as `find_value_arg` reads them in base 10. Pinned by `aLeadingZeroWeightIsOctalAsInC`, `aHexWeightIsReadAsSixteenAsInC`, `aPlusSignOnACombatNumberIsReadAsInC`, `aLeadingZeroValueIsDecimalAsInC` and `aHexPrefixOnAValueIsAHardErrorAsInC` in `CurseReaderTest`. The bullets below describe the state before the fix.]

- `parser_parse` in `parser.c` reads an `int` field (`weight:` and the three `combat:` numbers) with `strtol(tok, &z, 0)`.
  Base 0 means `010` is 8, `0x10` is 16 and `+1` is 1.
- `imports/EffectBlockLexer.g4:137`: `INTEGER` is `'-'? ('0'..'9')+`. So `weight:010` loads as 10, `weight:0x10` is a syntax error
  and `combat:+1:0:0` is a syntax error.
- `CurseReaderTest.aLeadingZeroWeightIsDecimalHereWhereCReadsOctal`, `aHexWeightIsAHardErrorHereWhereCReadsItAsSixteen`
  and `aPlusSignOnACombatNumberIsAHardErrorHereWhereCAcceptsIt` pin the three.
- None on the shipped data, which writes plain decimal numbers. Same family as the `BrandLexer.g4` and `SlayLexer.g4`
  entries above.

## `ActivationsGrammar.g4`: a second `desc:` or `msg:` replaces the first, C appends it

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: in `ActivationsGrammar.g4` `msg` and `desc` are plain alternatives of the `activation` rule's outer `(...)+` (a `*` inside it made ANTLR reject the rule), and each action starts from `null` and appends a repeat with no separator, as `string_append` does. `ActivationReaderTest` passes (44 tests): `TELE_LONG` and `RESIST_ALL` now load the full C strings. The bullets below describe the state before the fix; the pinning tests are now `aSecondDescLineIsAppendedToTheFirstAsCDoes`, `theShippedTeleLongAndResistAllKeepBothDescLinesAsCDoes` and `aSecondMsgLineIsAppendedToTheFirstAsCDoes`.]

- `parse_act_desc` and `parse_act_msg` in `obj-init.c` run `act->desc = string_append(act->desc, ...)` and
  `act->message = string_append(act->message, ...)`, so two lines in one record run together with no separator. A space
  has to be written into the data file, which is why the shipped continuation line is `desc: could go`.
- `ActivationsGrammar.g4:181` and `:188`: `msg { messageInit = $msg.message; }` and `desc { descInit = $desc.descStr; }`
  assign, so the second line replaces the first. `ActivationAssembler.java:92-93` takes both as they come.
- Unlike the `BlowEffectGrammar.g4` and `CurseGrammar.g4` entries above, this one **does** hit the shipped data. `TELE_LONG`
  and `RESIST_ALL` each split their description over two `desc:` lines, so Java loads `" could go"` for the first (C gives
  `"teleports you randomly about 60 per cent of the largest distance you could go"`) and `" for 1d20+20 turns"` for the
  second (C gives `"grants temporary resistance to acid, electricity, fire, cold and poison for 1d20+20 turns"`).
- No Java code reads `Activation.desc` yet, so nothing shows it today. `obj-info.c` prints it in the item description, so
  it will once that is ported.
- `ActivationReaderTest.aSecondDescLineReplacesTheFirstHereWhereCAppendsIt`,
  `theShippedTeleLongAndResistAllLoseTheirFirstDescLine` and `aSecondMsgLineReplacesTheFirstHereWhereCAppendsIt` pin the
  Java result.
- This is the first grammar found where the fault reaches the shipped data. It answers the open question at the end of the
  `BlowEffectGrammar.g4` entry (other grammars with the same fault); a search of the rest is still needed.

## `ActivationsGrammar.g4`: a record needs a directive after `name:` and the file needs a record, C accepts neither rule

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `activation` in `ActivationsGrammar.g4` is `name` then `(...)*` and `file` takes `*`. Pinned by `aRecordWithOnlyANameLoadsAsInC` and `aFileWithNoRecordsLoadsNothingAsInC` in `ActivationReaderTest`. The bullets below describe the state before the fix.]

- `parse_act_name` in `obj-init.c` builds a complete record from the name alone, and `finish_parse_act` copes with an
  empty chain (`act_max` becomes 1, only the blank slot).
- `ActivationsGrammar.g4:188`: the `)+` closing the directive alternatives in `activation` needs at least one directive
  after `name:`, so a name-only record is a syntax error and the whole file loads as nothing.
- `ActivationsGrammar.g4:205`: `file` is `recordCount (activation ...)+ EOF`, so a file with the header and no records is
  a syntax error too.
- `ActivationReaderTest.aRecordWithOnlyANameIsAHardErrorHereWhereCAcceptsIt` and
  `aFileWithNoRecordsIsAHardErrorHereWhereCLoadsNothing` pin both.
- None on the shipped data: all 163 records carry directives. Same family as the `CurseGrammar.g4` and `PitGrammar.g4`
  entries above.

## `ActivationsLexer.g4`: `name:` takes only upper case, digits and underscore, and trailing blanks are dropped

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-22: `NAME_STRING` takes `~('\r' | '\n')+`, so lower case, inner blanks and trailing blanks all load as in C; the bullets below describe the old behaviour.]

- `init_parse_act` registers `name str name`, and a `str` field takes the whole rest of the line, so `name:lower`,
  `name:TWO WORDS` and `name:T  ` are accepted and the last keeps its trailing blanks.
- `ActivationsLexer.g4:121-122`: `NAME_STRING` is `('A'..'Z' | '0'..'9' | '_')+`. A lower-case letter or an inner space has
  no lexer rule, so it is a hard error and the file loads as nothing. Trailing blanks are swallowed by the `EOL` rule, so
  `T  ` loads as `T`.
- `ActivationReaderTest.aNameOfLowerCaseLettersOrBlanksLoadsAsInC` and
  `aNameKeepsItsTrailingBlanksAsInC` now pin the C behaviour.
- None on the shipped data: all 163 names are upper case with underscores and digits. A modded name written in lower case
  would fail the whole file here. Same family as the `BlowMethodGrammar.g4` `name:` entry above.

## `EffectBlockLexer.g4`: `aim:`, `level:` and `power:` are decimal-only, and a leading minus is accepted on the unsigned two

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `imports/EffectBlockLexer.g4` now has `EFFECT_INTEGER` (sign, `0x` prefix, tail), and `ActivationAssembler` refuses a leading `-` on `power:` and reads base 0. Pinned by `aNegativePowerStopsTheLoadAsInC`, `aLeadingZeroLevelIsReadAsOctalAsInC` and `aHexLevelIsReadAsSixteenAsInC` in `ActivationReaderTest`. A minus on `aim:` stays an accepted deviation (`Accepted_Deviations.md`, "Activation"), pinned by `aLeadingMinusOnAimIsReadAsASignHereWhereCStopsTheLoad`. The bullets below describe the state before the fix.]

- `init_parse_act` registers `aim uint`, `level int` and `power uint`. `parser_parse` reads an `int` with
  `strtol(tok, &z, 0)`, base 0, so `010` is 8 and `0x10` is 16, and refuses a `uint` token that starts with `-` as
  `PARSE_ERROR_NOT_NUMBER`.
- `imports/EffectBlockLexer.g4:137-139`: `INTEGER` is `'-'? ('0'..'9')+`, and `ActivationsGrammar.g4` uses it for all three.
  So `level:010` is 10 here and 8 in C, `level:0x10` is a lexer error, and `power:-3` and `aim:-1` get as far as the
  assembler, which keeps the first as -3 and reads the second as false.
- `ActivationReaderTest.aLeadingZeroLevelIsReadAsDecimalHereWhereCReadsOctal`,
  `aHexLevelIsAHardErrorHereWhereCReadsItAsSixteen`, `aNegativePowerIsAcceptedHereWhereCRejectsAUint` and
  `aNegativeAimIsAcceptedAndReadAsFalseHereWhereCRejectsAUint` pin the Java result.
- None on the shipped data, which writes plain unsigned decimals. Same family as the `MonsterLexer.g4` integers entry above.

## `ActivationsGrammar.g4` and `EffectBlock.g4`: an effect takes `effect-yx:` or `dice:` but not both, its lines cannot come first, and `effect-msg:` is accepted

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: every case in this entry loads as in C: `effect-yx:` and `dice:` in either order, a `dice:`, `effect-yx:` or `expr:` before the first `effect:` dropped, and `effect-msg:` refused. Pinned by `effectYxThenDiceOnTheSameEffectBothLoadAsInC`, `diceThenEffectYxOnTheSameEffectBothLoadAsInC`, `aDiceLineBeforeAnyEffectIsDroppedAsInC`, `anEffectYxLineBeforeAnyEffectIsDroppedAsInC`, `anExprLineBeforeAnyEffectIsDroppedAsInC` and `anEffectMsgIsARefusedLineAsInC` in `ActivationReaderTest`. The bullets below describe the state before the fix.]

- This is the shape described in the `MonsterSpellGrammar.g4` and `EffectBlock.g4` entry above, and it applies to
  `activation.txt` unchanged: `parse_act_effect_yx`, `parse_act_dice` and `parse_act_expr` act on the last effect in any
  order and ignore a line that arrives before any effect.
- Java makes `effect-yx:` and `dice:` on one effect a syntax error in either order, and a `dice:` or `effect-yx:` before
  the first `effect:` one too. `act_parser` registers no `effect-msg:`, so C gives `PARSE_ERROR_UNDEFINED_DIRECTIVE`, and
  Java accepts it.
- `ActivationReaderTest.aDiceLineBeforeAnyEffectIsAHardErrorHereWhereCIgnoresIt`,
  `anEffectYxLineBeforeAnyEffectIsAHardErrorHereWhereCIgnoresIt`,
  `effectYxAndDiceOnTheSameEffectAreAHardErrorHereWhereCTakesBoth` and
  `effectMsgIsAcceptedHereWhereCHasNoSuchDirective` pin the four.
- [<span style="color:#006400">**CLOSED**</span> 26-11-09] The `effect-yx:` and `dice:` on one effect case: the pins are now
  `ActivationReaderTest.effectYxThenDiceOnTheSameEffectBothLoadAsInC` and `diceThenEffectYxOnTheSameEffectBothLoadAsInC`. The two before-first-`effect:` pins and `effect-msg:` closed later (see the stamp under the heading).
- None on the shipped data: 11 `effect-yx:` lines and 157 `dice:` lines, every one after its `effect:`, and never both on
  one effect.

## `ActivationsGrammar.g4` and `ActivationsLexer.g4`: the header comments cite C line numbers, and say the index is removed

Found 2026-10-17 during `/port backend/parser/ActivationReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: neither `ActivationsGrammar.g4` nor `ActivationsLexer.g4` cites a C line number any more, and neither says the index is removed (searches on 26-11-25 find neither). The bullets below describe the state before the fix.]

- Both files open with the same block, `ActivationsGrammar.g4:26-28` and `ActivationsLexer.g4:26-28`, citing
  `obj-init.c:1678`, `obj-init.c:1600-1630` and `obj-init.c:1635`. They should name `act_parser`, `init_parse_act` and
  `finish_parse_act` without a line number.
- The same block says the sequential index "is removed, as in Java we are using the object itself from a fixed List". It
  is not: `ActivationAssembler` numbers every activation through `Activation.setIndex` (from 0, where C counts from 1),
  because the savefile will need the slot.
- Not a behaviour difference; recorded here because the fix is in the grammar comments.

## `ObjectPropertyGrammar.g4`: a second `msg:` or `desc:` appends, C replaces it

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: the grammar is now `ObjectProperty2Grammar.g4`, and a second `msg:` or `desc:` replaces the first as in C. Pinned by `aSecondMsgOrDescLineReplacesTheFirstAsInC` in `ObjectPropertyReaderTest`. The text below names the retired `ObjectPropertyGrammar.g4`, now under `unused/`. The bullets below describe the state before the fix.]

- `parse_object_property_msg` and `parse_object_property_desc` in `obj-init.c` run `string_free` on the old string and
  `string_make` on the new one, so a second line replaces the first. This is the reverse of the `desc:` entries above,
  where C appends and Java replaces.
- `ObjectPropertyGrammar.g4:166` and `:171`: `msgSB.append($msg.msgLine)` and `descSB.append($desc.line)` append to a
  `StringBuilder`, so `msg:A` then `msg:B` gives `AB` in Java and `B` in C. The file comment at `ObjectPropertyGrammar.g4:18-20`
  knows this and calls it harmless.
- `ObjectPropertyReaderTest.aSecondMsgOrDescLineIsAppendedHereWhereCReplacesIt` pins the Java result.
- None on the shipped data: no record has two `msg:` or two `desc:` lines (21 carry one `msg:`, 22 one `desc:`).

## `ObjectPropertyGrammar.g4`: a second `bindui:` replaces the first, C binds every line

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: the grammar is now `ObjectProperty2Grammar.g4`, and every `bindui:` line binds. Pinned by `aSecondBinduiLineBindsAsWellAsInC` in `ObjectPropertyReaderTest`. The text below names the retired `ObjectPropertyGrammar.g4`. The bullets below describe the state before the fix.]

- The header of `object_property.txt` says `bindui` "can appear multiple times to bind a property to more than one user
  interface element". `parse_object_property_bindui` in `obj-init.c` calls `bind_object_property_to_ui_entry_by_name` for
  each line as it reads it.
- `ObjectPropertyGrammar.g4:167-170`: the `bindui` alternative assigns `binduiInit`, `tagInit`, `valueInit` and `auxInit`,
  which are single locals, so the last line wins and the earlier ones are gone before `ObjectPropertyAssembler` runs.
  `ObjectPropertyParseRecord` holds one binding, and the assembler's comment saying the list shape "allows more than one
  bind" is true only of the list.
- `ObjectPropertyReaderTest.aSecondBinduiLineReplacesTheFirstHereWhereCBindsBoth` pins the Java result.
- None on the shipped data: all 66 `bindui:` lines are in different records, so no record has two.
- It will matter for a modded file, and for the day a second UI entry is bound to a stat.

## `ObjectPropertyGrammar.g4`: a record is `name:` then `type:` then at least one directive, and the file needs a record

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: in `ObjectProperty2Grammar.g4` the directives after `name:` come in any order, `type:` may be left out or late, a second `type:` overwrites, and a file with no records loads. Pinned by `directivesAfterTypeMayComeInAnyOrder`, `aMissingOrLateTypeLoadsAsInC`, `aSecondTypeLineOverwritesTheFirstAsInC` and `anEmptyFileLoadsNothingAsInC` in `ObjectPropertyReaderTest`. A `code:` or `bindui:` before `type:` ends the load, as it does in C (`aCodeBeforeTheTypeEndsTheLoadAsInC`). The bullets below describe the state before the fix.]

- C accepts the directives of a record in any order. Only `code:` and `bindui:` need `type:` to have come first, and
  `type:` itself can be left out (the record stays `OBJ_PROPERTY_NONE`) or come after `power:` or `mult:`. A second `type:`
  overwrites the first. `parse_object_property_name` builds a complete record from the name alone, and
  `finish_parse_object_property` copes with an empty chain (`property_max` becomes 1).
- `ObjectPropertyGrammar.g4:156-157` makes `name` then `type` the fixed start of `objectProperty`, and the `)+` at `:171`
  needs one more directive. `type` is not among the repeatable alternatives. `ObjectPropertyGrammar.g4:182` is
  `(objectProperty ...)+ EOF`, so a file with the header and no records is a syntax error as well.
- So a record with no `type:`, a `type:` after another directive, a second `type:`, a record that is only a name and a
  file with no records are all syntax errors, and the whole file loads as nothing.
- `ObjectPropertyReaderTest.aMissingOrLateTypeIsAHardErrorHereWhereCAcceptsIt`,
  `aSecondTypeLineIsAHardErrorHereWhereCOverwrites`, `codeBeforeTypeIsAHardError` and
  `aFileWithNoRecordsIsAHardErrorHereWhereCLoadsNothing` pin them. `codeBeforeTypeIsAHardError` is a fault in C too.
- None on the shipped data: all 79 records open with `name:` then `type:`. Same family as the `CurseGrammar.g4` and
  `PitGrammar.g4` entries above.

## `ObjectPropertyLexer.g4`: `adjective:` and `neg-adjective:` take one lower-case word, C takes any string

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `adjective:` and `neg-adjective:` take any string. Pinned by `anAdjectiveWithASpaceOrACapitalLoadsAsInC` in `ObjectPropertyReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_object_property` registers `adjective str adj` and `neg-adjective str neg_adj`, and a `str` field takes the
  whole rest of the line, so `adjective:very strong` and `adjective:Strong` are accepted.
- `ObjectPropertyGrammar.g4:85` and `:90` take an `LCASE` token, and `ObjectPropertyLexer.g4:92` makes that
  `('a'..'z' | '0'..'9' | '_')+`. A space or a capital has no lexer rule, so it is a hard error and the file loads as
  nothing.
- `ObjectPropertyReaderTest.anAdjectiveWithASpaceOrACapitalIsAHardErrorHereWhereCTakesAnyString` pins it.
- None on the shipped data: the five adjectives and five negative adjectives are single lower-case words (`strong`,
  `weak`, `smart`, `stupid`, ...). Same family as the `ActivationsLexer.g4` `name:` entry above.

## `ObjectPropertyGrammar.g4` and `ObjectPropertyLexer.g4`: a numeric tval in `type-mult:` is a syntax error, C accepts it

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-15: the `ObjectProperty2` rewrite reads the tval of `type-mult:` as one `DELIM_STRING` token, which takes a bare number as text, and `ObjectProperty2Assembler` resolves it through `TValue.fromName`. `type-mult:3:2` names tval 3. Pinned by `aNumericTvalInTypeMultLoadsAsInC` in `ObjectPropertyReaderTest`, which replaced `aNumericTvalInTypeMultIsAHardErrorHereWhereCAcceptsIt`. The bullets below describe the state before the fix.]

- `parse_object_property_type_mult` in `obj-init.c` calls `tval_find_idx` in `obj-tval.c`. That function first reads the
  name with `strtoul`, and if digits were read it returns the number when only spaces follow and it is below `TV_MAX`. So
  `type-mult:3:2` names tval 3.
- `ObjectPropertyGrammar.g4:78` wants `STRING_BETWEEN_COLONS` for the tval. In `DELIMITER` mode a bare number matches
  `DELIM_INTEGER` first (`ObjectPropertyLexer.g4:118`), so `3` is the wrong token and the line is a syntax error.
- `ObjectPropertyReaderTest.aNumericTvalInTypeMultIsAHardErrorHereWhereCAcceptsIt` pins it.
- None on the shipped data, which names every tval in words (275 lines). `TValue.fromName(int)` already has the numeric
  lookup, so only the lexer stands in the way.

## `ObjectPropertyLexer.g4`: integers are decimal-only with no plus sign, C reads them with `strtol` base 0

Found 2026-10-17 during `/port backend/parser/ObjectPropertyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `INTEGER`, `BINDUI_INTEGER` and `DELIM_INTEGER` in `ObjectPropertyLexer.g4` now take a sign and a `0x` prefix and the assembler reads base 0. They have no tail, which is an accepted difference ("Numbers in every data file" in `Accepted_Deviations.md`). Pinned by `anyIntFieldIsReadInBaseZeroAsInC` and `auxInBaseZeroIsTrueExactlyWhenTheNumberIsNotZero` in `ObjectPropertyReaderTest`. The bullets below describe the state before the fix.]

- `parser_parse` in `parser.c` reads an `int` field (`power:`, `mult:`, the `type-mult:` figure and both `bindui:` figures)
  with `strtol(tok, &z, 0)`. Base 0 means `010` is 8, `0x10` is 16 and `+1` is 1.
- `ObjectPropertyLexer.g4:79` and `:118`: `INTEGER` and `DELIM_INTEGER` are `'-'? ('0'..'9')+`. So `power:010` loads as 10,
  and `power:0x10` and `power:+5` are lexer errors.
- `ObjectPropertyReaderTest.integersAreDecimalOnlyHereWhereCReadsBaseZero` pins the three.
- None on the shipped data, which writes plain decimal numbers. Same family as the `CurseLexer.g4` entry above.

## `EgoItemsGrammar.g4`: a record is `name:` then at least one directive, and the file needs a record

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `egoItem` in `EgoItemsGrammar.g4` is `name` then `(...)*` and `file` takes `*`. Pinned by `aRecordOfOnlyANameLoadsAsInC` and `aFileWithNoRecordsLoadsNothingAsInC` in `EgoItemReaderTest`. The bullets below describe the state before the fix.]

- `parse_ego_name` in `obj-init.c` builds a complete record from the name alone, and `finish_parse_ego` copes with an empty
  chain (`e_max` ends up as 1 with a blank `e_info[0]`).
- `EgoItemsGrammar.g4:149` starts `egoItem` with `name` and the `)+` at `:213` needs one more directive. `:216-220` is
  `( egoItem ... )+ EOF`, so a file with the header and no records is a syntax error as well.
- So a record that is only a name and a file with no records are both syntax errors, and the whole file loads as nothing.
- `EgoItemReaderTest.aRecordOfOnlyANameIsASyntaxErrorHereWhereCAcceptsIt` and
  `aFileWithNoRecordsIsASyntaxErrorHereWhereCLoadsNothing` pin them.
- None on the shipped data: all 107 records carry directives. Same family as the `CurseGrammar.g4`, `PitGrammar.g4` and
  `ObjectPropertyGrammar.g4` entries above.

## `EgoItemsGrammar.g4`: `flags:` and `flags-off:` need a flag, C takes an empty list

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `flags:` and `flags-off:` with nothing after the colon load with no flags, as in C. Pinned by `aBareOrDelimiterOnlyFlagsAndFlagsOffLoadWithNoFlagsAsInC` in `EgoItemReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_ego` registers `flags ?str flags` and `flags-off ?str flags`. The `?` makes the field optional, and
  `parse_ego_flags` and `parse_ego_flags_off` return no error when `parser_hasval` is false. So `flags:` with nothing after
  the colon loads in C and sets nothing.
- `EgoItemsGrammar.g4:77` (`FLAGS f1=FLAG`) and `:87` (`FLAGS_OFF f1=FLAG`) need at least one `FLAG` token, so an empty line
  is a syntax error and the file loads as nothing.
- `EgoItemReaderTest.emptyFlagsAndFlagsOffLinesAreSyntaxErrorsHereWhereCAcceptsThem` pins both.
- None on the shipped data: every `flags:` and `flags-off:` line names at least one flag.

## `EgoItemsGrammar.g4` and `EgoItemsLexer.g4`: C splits flags and values on any run of spaces and bars, the grammar wants one bar between two

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `flags:`, `flags-off:`, `values:` and `min-values:` split on any run of blanks and bars (Stage 7d). Pinned by `aLeadingOrTrailingDelimiterOnFlagsAndFlagsOffLoadsAsInC` and `aLeadingOrTrailingDelimiterOnValuesAndMinValuesLoadsAsInC` in `EgoItemReaderTest`. A bare `values:` that loads empty where C refuses it is parked (`Parked.md`). The bullets below describe the state before the fix.]

- `parse_ego_flags`, `parse_ego_flags_off`, `parse_ego_values` and `parse_ego_min_val` walk the text with
  `strtok(text, " |")`. Any run of spaces and bars is one separator, so `SEE_INVIS FREE_ACT`, `SEE_INVIS || FREE_ACT`, a
  leading `|` and a trailing `|` all load in C. A tab is not a separator, so it ends up inside a token and fails there too.
- `EgoItemsLexer.g4:149-150` and `:163-164` make `VALUE_OR` and `FLAG_OR` a single `|` with at most one space either side.
  `EgoItemsGrammar.g4:77-81` and `:84-91` allow one trailing `FLAG_OR?` after the last flag, and `:94-115` allow none after
  the last value.
- So flags separated by a space alone, a doubled or leading bar, and values separated by a space alone, doubled or trailed by
  a bar, are syntax errors. The whole file loads as nothing.
- `EgoItemReaderTest.flagsSeparatedBySpaceAloneOrByOddBarsAreSyntaxErrorsHereWhereCAcceptsThem` and
  `valuesSeparatedBySpaceAloneOrEndingInABarAreSyntaxErrorsHereWhereCAcceptsThem` pin them.
- On the shipped data only the trailing bar on the `flags:FREE_ACT |` line shows, and that one the grammar accepts.

## `EgoItemsLexer.g4`: `alloc:` wants exactly `N to N`, C accepts any spacing round the figures

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: in `EgoItemsLexer.g4`, `ALLOC_TO` is now `(' ' | '\t')+ 'to' (' ' | '\t')+` and `ALLOC_COLON` is `':' (' ' | '\t')*`. So two spaces, tabs, and a blank or tab after the colon all load as in C. A blank at the end of the line already loaded through the `NL` fragment in `imports/CommentsAndEol.g4`. The heading overstates C: `grab_int_range` needs at least one white-space character straight after the first figure and straight after `to`, so `5to20`, `5 to20` and `5to 20` are refused in C, and are refused here too. The committed lexer and parser were regenerated. The parser's only change was dropping the stale `' to '` literal name. Pinned by `allocWithAnyRunOfBlanksOrTabsRoundTheFiguresLoadsAsInC` (flipped from `allocSpacingOtherThanOneSpaceEitherSideOfToIsASyntaxErrorHereWhereCAcceptsIt`) and `allocWithNoBlankEitherSideOfToIsAHardErrorAsInC` in `EgoItemReaderTest`, which passes (120). The bullets below describe the state before the fix.]

- `parse_ego_alloc` hands the `minmax` text to `grab_int_range` in `datafile.c` with the separator `"to"`. That reads
  `<int><whitespace>to<whitespace><int>` with `strtol`, which skips leading whitespace, and accepts trailing spaces.
- `EgoItemsLexer.g4:123-124` makes `ALLOC_TO` the literal `' to '` and gives the figures no whitespace of their own. So two
  spaces, a tab, a space after the colon and a space at the end of the line are all lexer errors, and the file loads as
  nothing.
- `EgoItemReaderTest.allocSpacingOtherThanOneSpaceEitherSideOfToIsASyntaxErrorHereWhereCAcceptsIt` pins the four.
- None on the shipped data: all 107 `alloc:` lines are `N:N to N`.

## `EgoItemsLexer.g4`: integers are decimal-only with no plus sign or leading space, C reads them with `strtol` base 0

Found 2026-10-17 during `/port backend/parser/EgoItemReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `INTEGER` in `EgoItemsLexer.g4` takes a sign, a `0x` prefix and a tail. `ALLOC_UINT` stays decimal with a sign, as `grab_int_range` reads base 10. A new `VALUE_INTEGER` carries a signed bracketed figure, and `values` and `minValues` in `EgoItemsGrammar.g4` both accept it, so `RES_FIRE[+1]` and `min-values:STEALTH[+2]` load. A `values:` modifier with a leading `+` is still refused, as C's `dice_parse_string` refuses it. Pinned by `integersWithAPlusSignOrAHexOrOctalPrefixLoadAsInC`, `aPlusSignInsideBracketsLoadsAsInC` and `aPlusSignOnAModifierValueIsRefusedAsInCsDiceParser` in `EgoItemReaderTest`. A blank before a number stays an accepted deviation (`aBlankBeforeANumberIsAHardErrorWhereCSkipsIt`). The bullets below describe the state before the fix.]

- `parser_parse` in `parser.c` reads an `int` field (`info:`, `alloc:`'s commonness, `min-combat:`) with `strtol(tok, &z, 0)`,
  so leading whitespace is skipped, `+5` is 5 and `0x10` is 16. The bracketed figure of a `RES_` value and of `min-values:`
  is read by `find_value_arg` in `datafile.c` with `strtol` base 10, which also accepts `+1`.
- `EgoItemsLexer.g4:77` and `:115`: `INTEGER` and `ALLOC_INT` are `'-'? ('0'..'9')+`, and the bracketed figure is a
  `VALUE_DICE` (`:141`), which has no plus sign either. So `info: 5: 6`, `info:+5:6`, `info:0x10:6`, `RES_FIRE[+1]` and
  `min-values:STEALTH[+2]` are lexer errors and the file loads as nothing.
- `EgoItemReaderTest.integersWithLeadingSpaceAPlusSignOrAHexPrefixAreErrorsHereWhereCAcceptsThem` pins the five.
- None on the shipped data, which writes plain decimal numbers. Same family as the `ObjectPropertyLexer.g4` and
  `CurseLexer.g4` entries above.

## `ArtifactGrammar.g4`: a record is `name:` then at least one directive, and the file needs a record

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `artifact` in `ArtifactGrammar.g4` is `name` then `(...)*` and `file` takes `*`. Pinned by `aFileOfNoRecordsLoadsNothingAndANameWithNoBaseObjectIsRefusedByTheAssembler` in `ArtifactReaderTest`. A name-only record is still refused, by the assembler, for want of a `base-object:`, which is an accepted deviation (`Accepted_Deviations.md`, "Artifact"). The bullets below describe the state before the fix.]

- `parse_artifact_name` in `obj-init.c` builds a complete record from the name alone, and `finish_parse_artifact` copes with an
  empty chain (`a_max` ends up as 1).
- `ArtifactGrammar.g4:181` starts `artifact` with `name` and the `)+` at `:204` needs one more directive; `file` is
  `recordCount (artifact)+ EOF`. So a name-only record and a header with no records are both syntax errors and the file loads as
  nothing.
- `ArtifactReaderTest.aRecordOfOnlyANameOrAFileOfNoRecordsIsASyntaxErrorHereWhereCAcceptsThem` pins both.
- None on the shipped data. Same family as the `EgoItemsGrammar.g4` entry above.

## `ArtifactGrammar.g4`: `flags:` needs a flag, C takes an empty list

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `flags:` with nothing after the colon loads with no flags. Pinned by `anEmptyOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC` in `ArtifactReaderTest`. The bullets below describe the state before the fix.]

- `init_parse_artifact` registers `flags ?str flags` and `parse_artifact_flags` returns no error when `parser_hasval` is false.
- `ArtifactGrammar.g4:80` (`FLAGS f1=FLAG`) needs one `FLAG` token, so `flags:` alone is a syntax error.
- `ArtifactReaderTest.anEmptyFlagsLineIsASyntaxErrorHereWhereCAcceptsIt` pins it.
- None on the shipped data: all 118 `flags:` lines name a flag.

## `ArtifactLexer.g4` and `ArtifactGrammar.g4`: C splits flags and values on any run of spaces and bars, the lexer wants one bar between two

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `flags:` and `values:` split on any run of blanks and bars (Stage 7d). Pinned by `aLeadingDelimiterOnFlagsAndADelimiterOnlyValuesLineLoadAsInC` in `ArtifactReaderTest`. The leading delimiter on `values:` and a blanks-only `values:` are parked (`Parked.md`). The bullets below describe the state before the fix.]

- `parse_artifact_flags` and `parse_artifact_values` use `strtok(s, " |")`, so a space alone, a doubled or a leading bar all
  separate names in C.
- `ArtifactLexer.g4:145` and `:171` make `FLAG_OR` and `VALUES_OR` one `|` with at most one space either side, and the grammar
  (`:80-84`, `:110-113`) allows one trailing bar. A space-only list, `||` or a leading bar is a syntax error.
- `ArtifactReaderTest.flagsOrValuesSeparatedBySpaceAloneOrByOddBarsAreSyntaxErrorsHereWhereCAcceptsThem` pins four.
- None on the shipped data.

## `ArtifactLexer.g4`: a blank after the last flag, value or alloc figure is a lexer error, C accepts it

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-10-20: the `EOL_POP_MODE` fragment in `ArtifactLexer.g4` is now `' '* '\r'* '\n'`, so `FLAG_EOL`, `VALUES_EOL` and `ALLOC_EOL` take spaces before the newline. The upstream `artifact.txt` (with `record-count:138` put back) loads 138 records with no errors, and `ArtifactReaderTest` passes (49 tests). The bullets below describe the state before the fix; the pinning test is now `aBlankAfterTheLastFlagValueOrAllocFigureLoadsAsInC`. A tab before the newline is still a lexer error and belongs to the `CommentsAndEol.g4` entry.]

- C's `strtok` and `strtol` ignore trailing blanks. The upstream `artifact.txt` has such a line: the `flags:` line of
  "'Bladeturner'" ends `PROT_CONF ` with a space.
- `FLAG_EOL`, `VALUES_EOL` and `ALLOC_EOL` need the newline straight after the last token, so the untouched upstream file
  fails with `token recognition error at: ' \n'` and then loses the next line as well. A trailing blank after a bar, or after an
  integer or dice string, is fine.
- This repository's `lib/gamedata/artifact.txt` has had its trailing blanks trimmed, which is why the shipped file loads.
- `ArtifactReaderTest.aBlankAfterTheLastFlagValueOrAllocFigureLoadsAsInC` now pins the three (it was `...IsALexerErrorHereWhereCAcceptsIt`).

## `ArtifactLexer.g4`: `alloc:` wants exactly `N to N`, C accepts any spacing round the figures

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: in `ArtifactLexer.g4`, `ALLOC_TO` is now `(' ' | '\t')+ 'to' (' ' | '\t')+` and `ALLOC_COLON` is `':' (' ' | '\t')*`. So two spaces, tabs, and a blank or tab after the colon all load as in C. The entry was wrong about "none": `grab_int_range` needs at least one white-space character straight after the first figure and straight after `to`, so C refuses `2to3`, `2 to3` and `2to 3`, and so does the lexer. The committed lexer and parser were regenerated. The parser's only change was dropping the stale `' to '` literal name. Pinned by `allocWithAnyRunOfBlanksOrTabsRoundTheFiguresLoadsAsInC` (flipped from `allocSpacingOtherThanOneSpaceEitherSideOfToIsASyntaxErrorHereWhereCAcceptsIt`) and `allocWithNoBlankEitherSideOfToIsAHardErrorAsInC` (which took over that pin's `2to3` case) in `ArtifactReaderTest`, which passes (70). The bullets below describe the state before the fix.]

- `parse_artifact_alloc` hands the text to `grab_int_range` with separator `"to"`, which uses `strtol` and skips blanks.
- `ArtifactLexer.g4:103` makes `ALLOC_TO` the literal `' to '`, so two spaces or none are lexer errors.
- `ArtifactReaderTest.allocSpacingOtherThanOneSpaceEitherSideOfToIsASyntaxErrorHereWhereCAcceptsIt` pins two.
- None on the shipped data.

## `ArtifactLexer.g4`: integers are decimal-only with no plus sign or leading space, C reads them with `strtol` base 0

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `ArtifactLexer.g4` now builds `ARTIFACT_INTEGER` and `DELIM_INTEGER` from `INT_FRAGMENT` (sign, `0x` prefix), with a tail on the default-mode figures, and the assembler reads base 0. Pinned by `aPlusSignOrAHexPrefixLoadsAsInC`, `aLeadingZeroIsOctalAsInC` and `attackBonusesTakeASignHexAndOctalAsInC` in `ArtifactReaderTest`. A blank before a number stays an accepted deviation (`aBlankBeforeAnIntegerIsALexerErrorHereWhereCAcceptsIt`). The bullets below describe the state before the fix.]

- `parser_parse` reads an `int` with `strtol(tok, &z, 0)`: leading blanks skipped, `+5` is 5, `0x10` is 16, `010` is 8.
- `ArtifactLexer.g4:85` `INT_FRAGMENT` is `'-'? ('0'..'9')+`, so the first three are lexer errors and `010` reads as 10. The
  bracketed figure of `values:` has no plus sign either.
- `ArtifactReaderTest.integersWithLeadingSpaceAPlusSignOrAHexPrefixAreErrorsAndALeadingZeroIsDecimalHereWhereCDiffers` pins them.
- None on the shipped data. Same family as the `EgoItemsLexer.g4` entry above.

## `ArtifactLexer.g4` and `ArtifactGrammar.g4`: a number in `base-object:` is a syntax error, C accepts it

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-21: `DELIM_INTEGER` is out of the `DELIMITED_STRINGS` mode in `ArtifactLexer.g4`, so the tval and the sval of `base-object:` are both `STRING_BETWEEN_COLONS` whatever they hold, and `ArtifactGrammar.g4` takes a number as text. `curse:` takes its power as text the same way, so ` 30`, `30x`, `0x1e`, `+5` and `010` load as `strtol` reads them. `ArtifactAssembler.assemble` reads the sval as `lookup_sval` does and makes no kind for a number below `INT_MAX`; `ObjectRegistry.lookupObjectKind(TValue, String)` applies the same test. Both parsers were regenerated from their `.g4` and the full suite ran green (15,053 tests, 0 failures). Pinned by `aNumericTvalOrSvalInBaseObjectLoadsAsInC` in `ArtifactReaderTest` and by `ArtifactNumericSvalTest`. Left over, an accepted deviation: where C crashes on a numeric sval that names no kind, Java throws (`Accepted_Deviations.md`, "Artifact"). The bullets below describe the state before the fix.]

- `tval_find_idx` returns a number as the tval, and `lookup_sval` returns a number as the sval.
- `ArtifactGrammar.g4:26` takes `STRING_BETWEEN_COLONS` twice, but the lexer's `DELIM_INTEGER` wins for digits, so
  `base-object:23:Dagger` and `base-object:sword:1` fail.
- `ArtifactReaderTest.aNumericTvalOrSvalInBaseObjectIsASyntaxErrorHereWhereCAcceptsIt` pins both.
- None on the shipped data.

## `ArtifactGrammar.g4`: a later `curse:` for the same name replaces an earlier one, C only ever raises it

Found 2026-10-17 during `/port backend/parser/ArtifactReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: a later `curse:` with no power leaves an earlier one alone. Pinned by `aLaterCurseWithNoPowerLeavesAnEarlierOneAsInC` and `aCurseWithNoPowerIsNotAddedAndALaterPowerReplacesAnEarlierOne` in `ArtifactReaderTest`. The bullets below describe the state before the fix.]

- `parse_artifact_curse` stores a power only above zero, so `curse:air swing:30` then `curse:air swing:0` leaves 30.
- `ArtifactGrammar.g4:202` does `curseInit.putAll`, keyed by name, so the 0 replaces the 30 and the assembler then drops it.
- `ArtifactReaderTest.aLaterCurseWithNoPowerErasesAnEarlierOneHereWhereCKeepsIt` pins it.
- None on the shipped data, which has one `curse:` line.

## `ProjectionGrammar.g4`: a record is a fixed sequence with five mandatory directives, C takes any directives in any order

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-13: rule `projection` in `ProjectionGrammar.g4` is now `code` followed by the other fourteen directives, in any order and any number of times, and only `code:` is required. A repeated directive replaces the earlier one (the last wins) and a left-out one is `null`, as C's zero-filled record holds. `ProjectionAssembler.assemble` reads a `null` `type` as `PT_NONE`, which counts as no element, and numbers every record whether it has a `type:` or not, so a file with a record missing its `type:` stops on the element count as C does. A directive ahead of `code:` is still a syntax error, as C's `PARSE_ERROR_MISSING_RECORD_HEADER`. The pinning tests are `ProjectionReaderTest.aRepeatedDirectiveReplacesTheEarlierOneAsInC`, `theDirectivesOfARecordLoadInAnyOrderAsInC`, `aDirectiveAheadOfCodeIsAHardErrorAsInC`, `aLeftOutDescBlindDescObviousOrColourLoadsAsZeroAsInC`, `aLeftOutTypeStopsTheLoadOnTheElementCountAsInC`, `anUntypedRecordAfterTheElementBlockLoadsAsInC` and `anUntypedElementRecordKeepsItsPositionAndLeavesTheElementCountOneShort`, with `ProjectionGrammarTest.aRecordOfOnlyCodeAndTypeParsesAndTheRestStayNull`, `directivesComeInAnyOrderAndTheLastRepeatWins` and `aDirectiveAheadOfCodeIsAParseError`. The bullets below describe the state before the fix.]

- `init_parse_projection` in `obj-init.c` registers each of the fifteen directives on its own, so `parser_parse` runs them in
  whatever order the file gives. A left-out directive leaves the zero-filled field (`NULL` strings, 0 numbers, message 0,
  colour 0), and a repeated string replaces the first (each handler frees the old one).
- `ProjectionGrammar.g4:229-255`, rule `projection`: `code name? type desc player-desc? blind-desc lash-desc? numerator?
  denominator? divisor? damage-cap? msgt? obvious wake? color`. `type:`, `desc:`, `blind-desc:`, `obvious:` and `color:` are
  required.
- A repeated `desc:`, a `name:` after `type:`, a directive ahead of `code:` and a missing required one are all syntax errors.
  A syntax error is a hard error, so one bad record empties the whole file, where C stops at the line that failed.
- `ProjectionReaderTest.aRepeatedOrMisplacedDirectiveIsAHardErrorWhereCTakesAnyOrder` and
  `aLeftOutTypeDescBlindDescObviousOrColourIsAHardErrorWhereCLeavesItZero` pin the Java result.
- None on the shipped data, where all 56 records follow this order. Same family as the `BrandGrammar.g4` entry above.

## `ProjectionGrammar.g4`: the file needs a `record-count:` header and a record, and the upstream file has no header

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `file` in `ProjectionGrammar.g4` takes `*` and there is no `record-count:` header. Pinned by `anEmptyFileStopsTheLoadOnTheElementCountAsInC` in `ProjectionReaderTest`, which shows an empty file failing where C fails it, on the element count. The bullets below describe the state before the fix.]

- The `record-count:` header is a Java addition. The upstream `projection.txt` starts its records with `code:ACID` and has no
  header; `lib/gamedata/projection.txt` here has `record-count:56` added at line 17.
- `ProjectionGrammar.g4:262-271`, rule `file`, is `recordCount (projection)+ EOF`. The unchanged upstream file fails with
  `mismatched input 'code:' expecting 'record-count:'` and loads as nothing. A header with no records, and an empty file, are
  syntax errors too.
- C has no header to miss. For an empty file `finish_parse_projection` quits on "Too few elements", so no records fails there
  as well; only the missing header is new.
- `ProjectionReaderTest.theUpstreamFileWithNoRecordCountHeaderIsAHardError` and
  `aHeaderWithNoRecordsAndAnEmptyFileAreHardErrors` pin it.
- A non-numeric header (`record-count:abc`) is a hard error; a header that is a number but wrong is a soft error, and the
  records load.

## `ProjectionLexer.g4`: `msgt:` values must be upper-case identifiers, and one bad value costs the rest of the file

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: `msgt:` now pushes `MSGT_FREE_TEXT`, whose one token `STRING_TO_COLON` (renamed `MSGT_STRING` the same day) takes the rest of the line and pops, so a bad value no longer leaves the lexer in a mode that never pops (the 34 and 29 errors below are gone). `ProjectionAssembler.resolveMsgt` drops leading colons and cuts the value at the next colon before `MessageType.lookupByName`, as `strtok(cline, ":")` does for a `sym`, so the number and any-case handling is reachable from a data file. Checked on 38 values in the first and the last record: `br_acid`, `20`, `+20`, `-0`, `152`, `MAX`, `BR_ACID:x`, `::BR_ACID` and `20:x` load; `153`, `-1`, `20x`, `0x14`, `NONE`, `BR_ACID ` (blank kept), `:` and `:x` are refused. `aLowerCaseOrNumericMsgtIsAHardErrorWhereCAcceptsBoth` is rewritten as `aLowerCaseOrNumericMsgtLoadsAsInC`, with `aNumberOutsideTheMessageRangeOrWithTrailingTextIsRefusedAsInC`, `aColonEndsTheMsgtValueAndTheRestOfTheLineIsIgnoredAsInC`, `leadingColonsBeforeAMsgtValueAreSkippedAsInC` and `aMsgtWithNoTokenBetweenItsColonsIsRefusedAsInC` in `ProjectionReaderTest`. The bullets below describe the state before the fix.]

**Update 26-12-27:** `MessageType.lookupByName` now takes a name in capitals only, by choice, so `br_acid` is refused again where C accepts
it ("Enum lookups" in `docs/Accepted_Deviations.md`). Numbers load as before. `aLowerCaseOrNumericMsgtLoadsAsInC` is split
into `aMsgtNotInCapitalsIsRefusedHereWhereCAcceptsIt` and `aNumericMsgtLoadsAsInC`.

- C reads `msgt:` as a `sym` and `message_lookup_by_name` in `message.c` matches it case-insensitively against the names in
  `list-message.h`, or takes a number below `MSG_MAX`.
- `msgt:` pushes `FLAG_MODE`, whose only token is `FLAG`, `('A'..'Z') ('A'..'Z' | '_' | '0'..'9')*` from `imports/Flags.g4`. So
  `msgt:br_acid` and `msgt:20` are lexer errors.
- The mode is only popped by a `FLAG`, so the lexer stays in `FLAG_MODE` and every later line errors as well: 34 errors for one
  lower-case `msgt:` in the shipped file, 29 for `msgt:20`.
- The number and any-case handling in `ProjectionAssembler.java`'s `resolveMsgt` cannot be reached from a data file.
- `ProjectionReaderTest.aLowerCaseOrNumericMsgtIsAHardErrorWhereCAcceptsBoth` pins both.
- None on the shipped data, which uses upper-case names. Same family as the `SummonLexer.g4` entry above.

## `ProjectionLexer.g4`: integers are decimal-only with a leading minus, C reads them with `strtoul` base 0

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `INTEGER` now takes an optional `-` or `+`, an optional `0x` prefix, hex digits and a tail up to a `:` or the end of the line. `ProjectionAssembler.assemble` refuses a leading `-` first and reads the rest in base 0 through `ParseUtils.parseIntString`, so `+1`, `0x10`, `010` and `1abc` give 1, 16, 8 and 1, as in C. What is left is a leading blank and a `:` field after the number, both accepted deviations under "Numbers in every data file" in `docs/Accepted_Deviations.md`. The pinning tests are now `ProjectionReaderTest.aPlusSignHexPrefixOrTrailingTextOnAUintLoadsAsCDoes`, `aUintWithNoDigitOrWithAMinusSignIsRefusedAsInC`, `aLeadingBlankOrAnExtraColonFieldInAnIntegerIsAHardErrorWhereCAcceptsIt` and `aLeadingZeroUintReadsAsOctalAsCDoes`. The bullets below describe the state before the fix.]

- `numerator:`, `divisor:`, `damage-cap:`, `obvious:` and `wake:` are `uint` in C. `parser_parse` calls `strtoul(tok, &z, 0)` and
  refuses a value only when no digit was read or the first character is `-`. So ` 1`, `+1`, `0x10` (16), `010` (8) and `1abc`
  (1) are all accepted.
- `ProjectionLexer.g4:462`, `INTEGER` is `'-'? ('0'..'9')+`. `+1`, `0x1`, `1abc` and ` 1` are lexer errors, and `010` reads as 10.
  `-1` lexes, and the assembler then drops the record (`Assembler_Issues.md` has the values it keeps).
- `ProjectionReaderTest.aPlusSignHexPrefixTrailingTextOrLeadingBlankInAnIntegerIsAHardErrorWhereCAcceptsIt` and
  `aLeadingZeroIntegerReadsAsDecimalWhereCReadsOctal` pin them.
- None on the shipped data, which writes plain decimal numbers. Same family as the `ArtifactLexer.g4` entry above.

## `ProjectionLexer.g4` and `DiceStrings.g4`: `denominator:` accepts a lower-case `m` and rejects a leading blank

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: accepted deviation, recorded in `docs/Accepted_Deviations.md` under "Projection".]

- `parse_random` in `parser.c` reads the value with `strtoul`, which skips leading blanks, and treats only an upper-case `M` as
  the modifier. `5+1d4m2` falls to the trailing-text test and is refused.
- `imports/DiceStrings.g4` makes `DICE_M` `'M' | 'm'`, so `denominator:5+1d4m2` lexes, and the assembler loads it as `5+1d4M2`.
  `DICE_MODE` has no rule for a blank, so `denominator: 3` is a lexer error.
- The other seventeen forms checked agree with `parse_random`, including the negated ones: `3`, `0`, `08`, `-3`, `5 `, `d4`,
  `1d4`, `5+1d4`, `5+d4`, `2d6M3`, `5+d4M2`, `M2`, `5+M2`, `-5+1d4`, `-d4`, `-2d6M3` and `-M2`.
- `ProjectionReaderTest.aLeadingBlankInADenominatorIsAHardErrorAndALowerCaseMIsAcceptedWhereCTakesTheOpposite` pins the two, and
  `denominatorFormsGiveTheValuesOfCsParseRandom` pins the agreeing forms.
- `DiceStrings.g4` is shared, so every lexer that imports it accepts a lower-case `m` too.
- None on the shipped data, whose denominators are `3` and `8+1d4`.

## `ProjectionGrammar.g4` and `ProjectionLexer.g4` cite C line numbers, and one comment points at a note that is not there

Found 2026-10-18 during `/port backend/parser/ProjectionReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: neither `ProjectionGrammar.g4` nor `ProjectionLexer.g4` cites a C line number, and neither points at a top-of-file note (searches on 26-11-25 find neither). The bullets below describe the state before the fix.]

- `ProjectionGrammar.g4:23-24` and `ProjectionLexer.g4:25-26` cite `obj-init.c:470` and `obj-init.c:400-414`. Both should name
  `projection_parser` and `init_parse_projection` without a line number.
- `ProjectionGrammar.g4:227`, the comment on rule `projection`, says the shape was "confirmed to match every record in
  projection.txt (see top-of-file note)". The comment at the top of the file (`:18-27`) has no such note.
- Not a behaviour difference; recorded here because the fix is in the grammar comments.

## `RealmGrammar.g4` and `RealmLexer.g4`: an empty file, indented lines, a second colon and absent directives differ from C

Found 2026-10-18 during `/port backend/parser/RealmReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `file` in `RealmGrammar.g4` takes `*`, an indented line loads, text after a second colon on `stat:` is dropped, and a record with only a name loads. Pinned by `aFileWithNoRealmsLoadsNothingAsInC`, `anIndentedDirectiveLoadsAsInC`, `textAfterASecondColonOnTheStatLineIsDroppedAsInC`, `aRecordWithOnlyANameAndASpellNounLoadsAsInC` and `aRealmWithNoStatIsKeptAsStrengthAsCDoes` in `RealmReaderTest`. Left over, an assembler matter (`Assembler_Issues.md`): an absent text is empty in Java where C holds NULL, pinned by `anEmptyBookNounIsPassedThroughAsEmptyWhereCHoldsNull` in `RealmAssemblerTest`. The bullets below describe the state before the fix.]

- **Empty file.** The `file` rule in `RealmGrammar.g4` needs one or more `realm` records, so `record-count:0` with no
  realms is a hard error. C reads an empty `realm.txt` and ends with an empty `realms` list.
- **Indented lines.** `parser_parse` in `parser.c` skips leading whitespace, and treats a line whose first non-blank
  character is `#` as a comment. `CommentsAndEol.g4` only skips `#` at column 0 and `EOL` only consumes spaces before a
  newline, so an indented `  stat:INT` is a hard error here. `RealmReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsLeadingWhitespace`
  pins it. `CommentsAndEol.g4` is shared, so every lexer that imports it has the same gap.
- **Second colon on a `sym` line.** `stat` is a `sym` in `init_parse_realm`, so `parser_parse` tokenizes it on `:` and drops
  anything after a second colon. `RealmLexer.g4` captures the whole rest of the line, so `stat:INT:extra` gives the stat
  `INT:extra`. `RealmReaderTest.textAfterASecondColonOnTheStatLineIsPartOfTheStatHereWhereCIgnoresIt` pins it.
- **Absent directives.** The `realm` rule in `RealmGrammar.g4` seeds every field with `""`. C zero-fills the realm, so an absent
  `verb:`, `spell-noun:` or `book-noun:` is `NULL` there, and an absent `stat:` is `0`. The `stat` consequence is in
  `docs/Assembler_Issues.md`.
- None on the shipped data, whose four realms are complete and unindented.

**Added 2026-12-22, from the `/onceover RealmAssembler.java` pass: an earlier `stat:` line of a realm is never checked.** C's `parse_realm_stat` (`init.c`) looks the stat up as each line is read, so `stat:ZZZ` then `stat:INT` stops the load at the first line (`PARSE_ERROR_INVALID_SPELL_STAT`), and `stat:` then `stat:INT` stops it with `PARSE_ERROR_MISSING_FIELD` from `parser_parse`. The `realm` rule in `RealmGrammar.g4` assigns each `stat:` to one local, so the last line wins and the earlier one never reaches `RealmAssembler`; both load as `INT` (probed 2026-12-22). With the bad line last, both refuse, and when every line is good the last one wins in both. Impact: none on the shipped file, which gives each realm one `stat:` line; a modded file with a bad earlier line loads in Java where C refuses it. [<span style="color:#006400">**CLOSED**</span> 26-12-22: parked in `Parked.md` with the directive-style conversion.] Pinned, `@Disabled` until then, by `aBadEarlierStatLineIsRefusedHereWhereJavaKeepsTheLastLine` and `anEmptyEarlierStatLineIsRefusedHereWhereJavaKeepsTheLastLine` in `RealmReaderTest`.

## `ShapeGrammar.g4`: the file needs a shape, and `obj-flags:` and `player-flags:` need a flag

Found 2026-10-18 during `/port backend/parser/ShapeReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: both halves load as in C. The empty file closed in Stage 7b on 26-11-19: the `file` rule in `ShapeGrammar.g4` takes `*` on its record loop, pinned by `ShapeReaderTest.anEmptyFileLoadsNothingAsInC`. The empty flag lines closed in Stage 7d on 26-11-20: the `objFlags` and `playerFlags` rules take a bare line, a delimiter-only run or a first flag after the directive, so `obj-flags:` and `player-flags:` alone load with no flags, as C's `?str` does. Pinned by `ShapeReaderTest.aBareFlagLineLoadsWithNoFlagsAsInC`; the two pins named below were removed. The 7b and 7d entries in `Old Docs/Issue_Approach_Order.md` have the detail. The bullets below describe the state before the fix.]

- **Empty file.** The `file` rule in `ShapeGrammar.g4` is `recordCount (shape)+ EOF`, so `record-count:0` with no shapes is a
  hard error. C reads an empty `shape.txt` and ends with an empty `shapes` list.
  `ShapeReaderTest.anEmptyFileIsAHardErrorWhereCAcceptsOne` pins it.
- **Empty flag lines.** `init_parse_shape` registers `obj-flags ?str flags` and `player-flags ?str flags`, and both handlers
  return `PARSE_ERROR_NONE` when `parser_hasval` finds no text. The `objFlags` and `playerFlags` rules want a `FLAG` after
  the directive, so `obj-flags:` alone is a hard error.
  `ShapeReaderTest.anEmptyFlagLineIsAHardErrorWhereCTakesAnOptionalString` pins it.
- A record with only a `name:` line is accepted, as in C; the shipped `normal` shape is one.
- None on the shipped data. `PlayerDataLoader.loadPlayerShapes` stops the load on an empty result anyway, and the game needs
  `normal`.

## `ShapeLexer.g4`: flag and value lists need a bar between names, and a blank after `values:` is a lexer error

Found 2026-10-18 during `/port backend/parser/ShapeReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-20: `FLAG_OR`, `VALUE_INTRO_OR` and `VALUE_OR` in `ShapeLexer.g4` are now runs of blanks and bars, `' '+ '|'* ' '*` or `' '* '|'+ ' '*`, and `VALUE_INTRO` has its own end-of-line rule. The `objFlags`, `playerFlags` and `values` rules in `ShapeGrammar.g4` take a delimiter-only run, a leading run with a first item after it, or a first item alone, with the separator loop after it. `obj-flags:`, `player-flags:` and `values:` now load every shape C's `strtok(s, " |")` does: blanks or bars between names in any run, leading and trailing delimiters (`values: STR[3]`, the upstream bear line, included), a delimiter-only value, and a last line with no final newline. `values:` also reads C's brackets: an empty bracket stores 0 and a missing or doubled bracket is refused. Pinned by `anyRunOfBlanksAndBarsSeparatesShapeFlagsAsInC`, `anyRunOfBlanksAndBarsSeparatesShapeValuesAsInC`, `aLeadingOrTrailingDelimiterOnEveryShapeListLoadsAsInC`, `aDelimiterOnlyShapeListLoadsEmptyAsInC`, `aShapeListLineWithNoFinalNewlineLoadsAsInC`, `aValueWithAMissingOrDoubledBracketIsRefusedAsInC` and `anEmptyValuesBracketLoadsAsZeroAsInC` in `ShapeReaderTest`; the two separator pins named below were removed. A bare `values:` loads empty where C refuses it, which is the bare-against-blank item in `docs/Parked.md`, pinned by `aBareValuesLineLoadsWithNoValuesHereWhereCRefusesIt`. The 7d entry in `Old Docs/Issue_Approach_Order.md` has the detail. The bullets below describe the state before the fix.]

### What C does

- `parse_shape_obj_flags`, `parse_shape_play_flags` and `parse_shape_values` in `init.c` split the text with
  `strtok(s, " |")`, so any run of spaces and bars separates two names. `REGEN FREE_ACT` and `STR[1] INT[2]` both load.
- The text is read as a `str`, so a blank straight after `values:` is skipped by the same `strtok`.
- Names are matched with `streq`, so a lower-case name is refused in C too.

### What Java does

- `FLAG_MODE` and `VALUE_MODE` in `ShapeLexer.g4` take `' '? '|' ' '?` as the only separator, so `obj-flags:REGEN FREE_ACT`
  and `values:STR[1] INT[2]` are hard errors that cost the whole file.
- Neither mode has a rule for a leading blank, so `values: STR[3]` is a hard error. The upstream `shape.txt` writes the `bear`
  record that way; the shipped `lib/gamedata/shape.txt` has the blank removed.
- `ShapeReaderTest.namesSeparatedBySpacesAreAHardErrorWhereCSplitsOnSpaceAndBar` and
  `aBlankAfterValuesColonIsAHardErrorWhereCSkipsIt` pin them; `aBarWithNoBlanksAroundItIsAccepted` pins the form that works.
- `CommentsAndEol.g4` and the indented-line gap are written up under "Leading whitespace on a line"; `ShapeReaderTest.anIndentedDirectiveIsAHardErrorHereWhereCSkipsLeadingWhitespace` pins it for shapes.
- None on the shipped data once the `values:` blank is removed, which is a data edit rather than a fix.

## `ShapeLexer.g4`: integers are decimal-only with no plus sign or leading blank, C reads them with `strtol` base 0

Found 2026-10-18 during `/port backend/parser/ShapeReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-12: `combat:` and the eight `skill-*:` lines now lex as `EFFECT_INTEGER` (sign, `0x` prefix, tail), read in base 0. The bracketed `values:` figure stays a signed decimal, as `find_value_arg` reads it in base 10. Pinned by `aPlusSignInAFigureIsReadAsStrtolReadsIt`, `aValuesFigureIsReadInBaseTenWithOrWithoutASign` and `aHexValuesFigureIsAHardErrorAsInC` in `ShapeReaderTest`. A blank before a figure stays an accepted deviation (`aBlankBeforeAValuesFigureIsAHardErrorHereWhereCSkipsIt`). The bullets below describe the state before the fix.]

- `parser_getint` in `parser.c` reads with `strtol(..., 0)`, which takes a plus sign, leading blanks, and octal and hex.
  `combat:+5:0:0`, `skill-dig:+5`, `skill-dig: 5` and `combat: 1 : 2 : 3` all load in C.
- The `INTEGER` rule that `ShapeGrammar.g4` uses for `combat:` and the eight `skill-*:` lines does not match `+` or a blank, so
  each is a lexer error. A leading minus is accepted, as C does for these signed fields.
- `ShapeReaderTest.aPlusSignOrBlankInAFigureIsAHardErrorWhereStrtolTakesThem` pins the four.
- `INTEGER` comes from the `EffectBlockLexer.g4` import that `ShapeLexer.g4` shares with the other effect-bearing lexers, so
  they have the same gap; see the `CurseLexer.g4` entry.
- None on the shipped data.

## `ShapeGrammar.g4` and `EffectBlock.g4`: `effect-msg:`, `dice:` and `expr:` before the first effect are syntax errors, and a second `effect-msg:` is too

Found 2026-10-18 during `/port backend/parser/ShapeReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: an `effect-msg:`, `dice:`, `effect-yx:` or `expr:` before the first effect is dropped, and two `effect-msg:` lines on one effect are joined, as in C. Pinned by `anEffectMessageBeforeTheFirstEffectIsDroppedAsInC`, `diceBeforeTheFirstEffectIsDroppedAsInC`, `effectYxAndExprBeforeTheFirstEffectAreDroppedAsInC` and `twoEffectMessagesOnOneEffectAreAppendedAsInC` in `ShapeReaderTest`. The bullets below describe the state before the fix.]

### What C does

- `parse_shape_effect_msg`, `parse_shape_dice` and `parse_shape_expr` return `PARSE_ERROR_NONE` without doing anything when the
  shape has no effect yet ("assume that this is human and not parser error").
- `parse_shape_effect_msg` uses `string_append`, so two `effect-msg:` lines join into one message.

### What Java does

- The `shape` rule in `ShapeGrammar.g4` only takes those lines as part of an `effectBlock`, which opens with `effect:`. A
  line of the three kinds before the first `effect:` is a hard error, and so is a second `effect-msg:` in one block.
- The upstream `werewolf` record opens its effects with `effect-msg:taking werewolf form`, so the file does not load as shipped.
  `lib/gamedata/shape.txt` moves the line below `effect:PROJECT_LOS:TURN_ALL` and says so in a comment.
- The moved line changes the data: C drops the message, because there is no effect yet when it is read, while the shipped copy
  attaches it to the `PROJECT_LOS` effect.
- `ShapeReaderTest.anEffectMessageBeforeTheFirstEffectIsAHardErrorWhereCDropsItSilently`,
  `diceBeforeTheFirstEffectIsAHardErrorWhereCIgnoresIt` and `aSecondEffectMessageIsAHardErrorWhereCAppendsIt` pin them, and
  `theShippedFileDiffersFromUpstreamInThreeLinesThatTheseTestsDependOn` pins the three data edits.
- `EffectBlock.g4` is shared; the `MonsterSpellGrammar.g4` and `ActivationsGrammar.g4` entries above describe the same block.

## `NamesGrammar.g4` and `NamesLexer.g4`: a `word:` before the first `section:`, a negative section and indented lines differ from C

Found 2026-10-18 during `/port backend/parser/NamesReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: every difference in this entry is closed or accepted: the `word:` before a `section:` (below), the negative section (below), indented lines (`leadingWhitespaceBeforeADirectiveLoadsAsInC` in `NamesReaderTest`, now that `NamesLexer.g4` takes the indent from `CommentsAndEol.g4`) and the repeated section (an accepted deviation). The bullets below describe the state before the fix.]

- **A `word:` before any `section:`.** `init_parse_names` gives `names_parse` a running `section` that starts at 0, so
  `parse_names_word` in `init.c` files such a word under section 0. The `record` rule in `NamesGrammar.g4` starts with
  `section`, so the same file was a hard error here and loaded as nothing.
  [<span style="color:#006400">**CLOSED**</span> 26-11-23: `file` in `NamesGrammar.g4` takes `word*` before the first record and discards it. C's
  section 0 is a slot nothing reads, so the outcome matches. Pinned by `NamesReaderTest.aWordBeforeAnySectionIsDroppedAsInC`
  and `aFileOfOnlyLeadingWordsLoadsEmptyAsInC`, which replace the old hard-error pin.]
- **A negative section.** `section` is a `uint` in `init_parse_names`, and `parser_parse` in `parser.c` rejects a leading
  `-`. `INTEGER` in `NamesLexer.g4` takes an optional `-`, so `section:-1` reaches the assembler as `-1`.
  `NamesReaderTest.aNegativeSectionLoadsHereWhereCRejectsIt` pins it; the consequence is in `docs/Assembler_Issues.md`.
  [<span style="color:#006400">**CLOSED**</span> 26-10-27: the lexer still takes the `-`, but `NamesAssembler.java` now refuses it and stops the load, as C does. `NamesReaderTest.aNegativeSectionStopsTheLoadAsInC` pins it.]
- **Indented lines and a last-line comment.** The same gap as the shared `CommentsAndEol.g4` entry above: an indented
  `word:` or `#` line is a hard error, and so is a comment on the last line with no newline.
  `NamesReaderTest.leadingWhitespaceBeforeADirectiveIsAHardErrorWhereCSkipsIt` pins it for `NamesLexer`.
- **Repeated sections.** C keeps one word list per section, so a second `section:1` adds to the first. The `file` rule
  makes one record per `section:` line, so the reader returns two records with section 1 and `MiscRegistry.setNames` joins
  them. Not a loss of data.
  [<span style="color:#006400">**CLOSED**</span> 26-11-23: accepted, see `Accepted_Deviations.md`, "Names". The `record-count:` header no longer exists.]
  `NamesReaderTest.aRepeatedSectionGivesTwoRecordsWhereCJoinsThemIntoOneList` pins it.
- None on the shipped data, which has two unindented sections in order and no word before the first.

## `BodyGrammar.g4`: a body with no `slot:` line, and a file with no bodies, are hard errors, C accepts both

Found 2026-10-18 during `/port backend/parser/BodyReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `bodyType` in `BodyGrammar.g4` is `body (slot)*` and `file` takes `*`. Pinned by `aBodyWithNoSlotsLoadsWithACountOfZeroAsInC` and `aFileWithNoBodiesLoadsNothingAsInC` in `BodyReaderTest`. The bullets below describe the state before the fix.]

### What C does

- `parse_body_body` in `init.c` allocates a body with `count` 0 and no slots, and nothing later requires a `slot:` line.
- `finish_parse_body` gives every body, including one with no slots, an array of `equip_slots_max` zeroed slots.
- A file with no `body:` line at all leaves `bodies` empty and loads without error.

### What Java does

- `BodyGrammar.g4`: the `bodyType` rule is `body (slot ...)+`, so a `body:` line with nothing after it is a syntax error.
- `BodyGrammar.g4`: the `file` rule is `recordCount (bodyType ...)+ EOF`, so a header with no bodies is a syntax error too.
- Both are hard errors: nothing loads and the messages come back.
- `BodyReaderTest.bodyWithNoSlotsIsAHardError` and `aHeaderWithNoBodiesIsAHardErrorHereWhereCAcceptsAnEmptyFile` pin them.

### Impact

- None on the shipped data: `body.txt` has one body of twelve slots.
- The comment in `body.txt` says each body "must take the form of" a name line followed by slot lines, so a slotless body is
  probably a mistake in a hand-edited file, and failing it is arguably safer than C. It is still a difference.

## `TerrainFeatureGrammar.g4` and `TerrainFeatureLexer.g4`: space-only and empty flags, base-10 numbers with nothing after them, a second field after `resist-flag:` and an unknown colour name differ from C

Found 2026-10-19 during `/port TerrainReader.java`. Updated 2026-11-18: the record order, the absent `name:` and `graphics:`, the repeated
`graphics:`, the empty file and the repeated `name:` are closed (Stage 7a of `Old Docs/Issue_Approach_Order.md`); the rest closed by 2026-11-25 (see the stamp below).

[<span style="color:#006400">**CLOSED**</span> 26-11-25: every difference in this entry is closed, accepted or parked. The record order, absent `name:` and `graphics:`, repeated lines, empty file and repeated `name:` closed on 26-11-18 and 26-11-19 (stamps below). Empty and space-separated `flags:` closed with Stage 7d (`aBareOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC`), a hexadecimal or octal `priority:` and `digging:` load (`aHexadecimalOrOctalPriorityLoadsAsInC`, `aHexadecimalOrOctalDiggingLoadsAsInC`), a field after `resist-flag:` is ignored (`aSecondFieldAfterTheResistFlagIsIgnoredAsInC`), an unknown colour name is white (`anUnknownColourNameDrawsWhiteAsInC`) and an indented directive loads (`anIndentedDirectiveLoadsAsInC`), all in `TerrainReaderTest`. Text after the `priority:` number and a second field after the `digging:` number are the accepted "Numbers in every data file" deviation, pinned by `textAfterThePriorityNumberIsAHardErrorHereWhereCIgnoresIt` and `aSecondFieldAfterTheDiggingNumberIsAHardErrorHereWhereCIgnoresIt`. The bullets below describe the state before the fix.]

### What C does

- `init_parse_feat` in `init.c` registers sixteen handlers. A record starts at `code:`, which picks the `f_info` slot, and every other
  line needs only a slot to act on, so `code:FLOOR` on its own is a record and the lines after it come in any order.
- `parse_feat_graphics` is the only writer of the slot's `d_char` and `d_attr`, which `mem_zalloc` leaves at NUL and `COLOUR_DARK`. It
  assigns, so a second `graphics:` replaces the first, and a record with no `graphics:` line leaves the slot as it was, whatever the code or
  the name. For a repeated code the later line wins, otherwise the earlier value stays.
- `parse_feat_desc`, `parse_feat_walk_msg`, `parse_feat_run_msg`, `parse_feat_hurt_msg`, `parse_feat_die_msg`,
  `parse_feat_confused_msg`, `parse_feat_look_prefix` and `parse_feat_look_in_preposition` all call `string_append`, so repeated lines join
  with nothing between them. `parse_feat_name` is the one that refuses a repeat, with `PARSE_ERROR_REPEATED_DIRECTIVE`.
- `flags` is `?str flags` and `parse_feat_flags` runs `strtok(flags, " |")`, so the value may be missing, and a space alone separates two
  flags as well as `|`.
- `priority` is a `uint` and `digging` an `int`, both read with `strtoul` or `strtol` in base 0 and checked only for `z == tok`, so `0x3`
  is 3, `3x` is 3, and nothing looks at what follows the last field on the line. `resist-flag` is a `sym`, tokenised on a colon, so
  `RAND_50:x` is `RAND_50`.
- `parse_feat_graphics` sends a colour longer than one character to `color_text_to_attr` in `z-color.c`, which answers white for a name it
  does not know.
- Leading whitespace on a line is skipped, as under "Leading whitespace on a line" above.
- A file with only a header runs `finish_parse_feat` over the zeroed `f_info` table and loads.

### What Java does

- `TerrainFeatureGrammar.g4`: `terrain` is `code` followed by any mix of the other directives in any order and number, and `file` is
  zero or more `terrain`. [<span style="color:#006400">**CLOSED**</span> 26-11-18: a record with only a code, one with no `name:` or `graphics:`, `graphics:` before `name:`, a repeated
  `graphics:` (the last wins) and an empty file all load as in C. A record with no `graphics:` leaves glyph and colour empty and
  `TerrainFeatureAssembler` builds NUL in `COLOUR_DARK`; for a repeated code the later line wins, otherwise the earlier display character
  is kept. A second `name:` in one record is counted in `nameCount` and refused, as `parse_feat_name` refuses it; the cross-record check
  for a repeated code was already there. Pinned by `TerrainReaderTest.aRecordWithOnlyACodeLoadsAsInC`,
  `aRecordWithNoGraphicsLoadsAsNulAndDarkForAnyCodeAndName`, `aGraphicsLineIsUsedForAnyCodeAndKeepsADarkColour`,
  `aRecordWithNoNameLoadsWithAnEmptyName`, `graphicsBeforeTheNameLoadsAsInC`, `aRepeatedGraphicsLineKeepsTheLastAsInC`,
  `aRepeatedCodeTakesTheLaterGraphicsOtherwiseKeepsTheEarlier`, `anEmptyFileLoadsWithNoRecords`,
  `aSecondNameLineInOneRecordIsRefusedAsInC` and `aNameOnARepeatedCodeFollowsTheSlotAsInC`, and in `TerrainFeatureAssemblerTest` by
  `anAbsentGraphicsLineIsNulAndDark`, `anAbsentGraphicsLineOnARepeatedCodeKeepsTheEarlierOne`,
  `anAbsentGraphicsLineOnTheFirstRecordIsReplacedByALaterOne` and `aRecordWithMoreThanOneNameLineIsFatal`.]
- `TerrainFeatureGrammar.g4`: `priority`, `digging`, `mimic` and `resist_flag` assign, as C does. [<span style="color:#006400">**CLOSED**</span> 26-11-19: `walk_message`, `run_message`,
  `hurt_message`, `die_message`, `confused_message`, `look_prefix` and `look_in_preposition` now add to the record (`walkInit + ...`), as `desc`
  already did and as C's `string_append` does, so repeated lines join with nothing between them and the look strings then get their one
  trailing space. Pinned by `TerrainReaderTest.repeatedMessageLinesAreJoinedAsInC` and `repeatedLookLinesAreJoinedAsInC`.]
- `TerrainFeatureLexer.g4`: `FLAG_OR` is an optional space, a `|` and an optional space, so two flags with only a space between them are a
  lexer error, and `FLAG_MODE` needs a `FLAG`, so an empty `flags:` is a syntax error.
- `TerrainFeatureLexer.g4`: `INTEGER` is `'-'? ('0'..'9')+`, so `priority:0x3` and `priority:3x` are lexer errors. `digging:2:junk` and
  `resist-flag:RAND_50:x` are lexer errors too, because the default mode has no rule for a colon there and `FLAG_EOL` wants a newline.
- `AngbandDisplayCharacter.g4`: `COLOUR_VALUES` is built from C's colour characters and names, so `graphics:.:nonsense` is a lexer error.
  C loads it and draws white.
- Indentation is the shared `CommentsAndEol.g4` gap under "Leading whitespace on a line" above.
- The ones listed as open on 2026-11-18 have since closed or been accepted (see the stamp below); the pins named next are the old ones.
- `TerrainReaderTest.flagsSeparatedByASpaceAloneAreAHardErrorHereWhereCSplitsOnSpaceToo`,
  `anEmptyFlagsLineIsAHardErrorHereWhereCAcceptsIt`, `aHexadecimalPriorityIsAHardErrorHereWhereCReadsBaseZero`, `textAfterThePriorityNumberIsAHardErrorHereWhereCIgnoresIt`,
  `aSecondFieldAfterTheDiggingNumberIsAHardErrorHereWhereCIgnoresIt`, `aSecondFieldAfterTheResistFlagIsAHardErrorHereWhereCIgnoresIt`,
  `anUnknownColourNameIsAHardErrorHereWhereCDrawsItWhite` and `anIndentedDirectiveIsAHardErrorHereWhereCSkipsTheIndent` pin them.

### Impact

- None on the shipped data: all 25 records have `code:`, `name:` and `graphics:` in that order, repeat no message line, put `|` between
  flags, and use plain decimal numbers and a colour from C's table.
- The line order and a missing `name:` or `graphics:` were the likeliest to bite a hand-edited file; [<span style="color:#006400">**CLOSED**</span> 26-11-18 for both.]
- A repeated message line in a modded file keeps only the last line in Java, and C would have joined them; the look strings then get their
  one trailing space from `TerrainFeatureAssembler` either way.
- `lib/gamedata/terrain.txt`: it differs from the upstream file in the `record-count:25` header with the blank line after it, one trailing
  space on a comment, and the trailing space on the lava `walk-msg:` and `run-msg:` lines. C keeps the trailing space as part of the message.
  `TerrainReaderTest.theShippedFileDiffersFromUpstreamInTheHeaderAndThreeTrailingSpaces` pins the header and the two lava lines.
- `.idea/misc.xml`: the `TerrainFeatureLexer.g4` and `TerrainFeatureGrammar.g4` entries have an empty `outputDir` and `pkg`, though the
  generated parser sits in `grammars/terrainfeature`. The committed parser has the same ATN as a fresh generation.

## `WorldGrammar.g4` and `WorldLexer.g4`: fields after `down`, base-0 depths and indented lines

Found 2026-10-19 during `/port WorldReader.java`; updated 2026-11-09 after the `record-count:` header and the name restriction were removed. The digit-only name was closed on 2026-11-22. Rewritten 2026-11-24: the base-0 depth, the field after `down`, the indented line and the indented comment are [<span style="color:#006400">**CLOSED**</span> 26-11-24]. Two differences are accepted (see the end of "What Java does"). Nothing is open.

[<span style="color:#006400">**CLOSED**</span> 26-11-25: nothing in this entry is open. The depth, the field after `down`, the digit-only name and indented lines are closed (stamps below), and the two remaining differences are accepted (`Accepted_Deviations.md`, "World"). The bullets below describe the state before the fix.]

### What C does

- `init_parse_world` in `init.c` registers one directive, `level int depth sym name sym up sym down`, handled by `parse_world_level`.
  There is no header, so an empty `world.txt` loads an empty world.
- Each field is cut at `:` by `strtok`. A `sym` is any text without a colon, and nothing after the last field is looked at.
- An `int` is read by `strtol(tok, &z, 0)`: base zero, so `0x10` is 16 and `010` is 8, with leading space skipped and trailing text ignored.
  Only a field with no digits at all is `PARSE_ERROR_NOT_NUMBER`.
- `parser_parse` in `parser.c` drops every leading blank of a line, then ignores the line if it is empty or starts with `#`, and
  `file_getl` in `z-file.c` has already turned a tab into spaces and ended the line at a bare `\r`. So `  level:0:Town:None:None` and
  `  # note` are read as if unindented.

### What Java does

- [<span style="color:#006400">**CLOSED**</span> 26-11-24] `WorldGrammar.g4`: `line` ended at `upAndDown`, so `level:0:Town:None:Angband 1:extra` was a syntax error where C ignores `extra`.
  `WorldLexer.g4` counts the plain colons of a `level:` line in a `@members` field, and `COLON_TO_END` takes the fourth colon and the rest of its line
  as one token, which `upAndDown` ends with as an optional part. A tail after the down name is dropped and the next line is still read.
  Pinned by `aFieldAfterTheDownNameIsIgnoredAsInC`, `aFieldAfterTheDownNameEndsAtTheLineAsInC`, `aLineAfterATailIsNeverSwallowed` and
  `aMissingDownNameIsStillRefusedAsInC` in `WorldReaderTest`.
- `WorldLexer.g4`: `NAME` is `~('\r' | '\n' | ':')+`, so a hyphen or apostrophe in a name loads, as in C.
- [<span style="color:#006400">**CLOSED**</span> 26-11-22] A name, up or down made only of digits. `INTEGER` is listed before `NAME` and wins a tie on length, so `level:5:7:None:None`
  lexes the `7` as `INTEGER`. `levelName` and `upAndDown` in `WorldGrammar.g4` now take `NAME | INTEGER` and read `getText()`, so `7`, `-5` and `007` load
  as written, as C's `sym` does. `WorldLexer.g4` is unchanged. Pinned by `aNameOfOnlyDigitsLoadsAsInC`, `aSignedOrZeroPaddedNameLoadsAsWrittenAsInC`,
  `anUpOrDownNameOfOnlyDigitsLoadsAsInC` and `aDigitOnlyNameBeyondIntRangeLoadsAsInC` in `WorldReaderTest`.
- [<span style="color:#006400">**CLOSED**</span> 26-11-24] `INTEGER` was `'-'? ('0'..'9')+`, so `level:0x10:...` was a syntax error and `010` was 10, not 8. `INTEGER` now takes the `0x` and `0X` forms,
  and `WorldReader.extract` and `WorldAssembler.assemble` read the depth with `ParseUtils.parseIntString`, so `0x10` is 16, `010` is 8, `-010` is -8 and `12ab` is 12,
  as in C. Pinned by `aHexadecimalDepthLoadsAsInC`, `aLeadingZeroDepthIsReadAsOctalAsInC` and `aSignedHexadecimalDepthLoadsAsInC` in `WorldReaderTest`.
  Corrected 26-12-23: only `WorldAssembler.assemble` reads the depth now. The duplicate read in `WorldReader.extract` is gone, and the assembler's message names the line.
  Pinned by `aDepthWithNoDigitsNamesTheLineOnItsOwnRecordAsInC` in `WorldAssemblerTest`.
- A depth outside `int` is clamped to the `int` range, where C stores a `strtol` result in an `int`. Accepted 26-11-24 under "An integer too big for its C type is clamped,
  where C wraps it" in `Accepted_Deviations.md`. `0x` and `0x1G` are refused where C reads 0 and 1: the accepted text-after-a-number shape, pinned by
  `aBarePrefixOrBadHexDigitIsRefusedHereWhereCIgnoresIt`.
- [<span style="color:#006400">**CLOSED**</span> 26-11-24] An indented line was refused, because `NAME` took the blanks in front of `level:`. `LEVEL` is now `INDENT? 'level:'`, a longer match than `NAME`, and
  `INDENT` is the column-0 rule imported from `CommentsAndEol.g4`, so a blank in front of `level:` inside a name or up field stays part of that field.
  Pinned by `anIndentedLineLoadsAsInC` and `aBlankBeforeLevelInsideAFieldIsPartOfTheFieldAsInC`; `aLineAfterATailIsNeverSwallowed` expects an indented record after a tail to load.
- [<span style="color:#006400">**CLOSED**</span> 26-11-24] An indented comment (`  # note`) was refused, because at column 0 `NAME` matched the whole line and was longer than `INDENT`. `WorldLexer.g4` has its own
  `COMMENT : INDENT? '#' ... -> skip`, which overrides the imported one. Pinned by `anIndentedCommentIsSkippedAsInC`. Of the 40 lexers, only this one and `LoreLexer` mishandled it; Lore is parked.
- Accepted 26-11-24, under "World" in `Accepted_Deviations.md`: a name or up of exactly `level` is refused where C loads it (`aNameOrUpOfLevelIsRefusedHereWhereCLoadsIt`), and a bare `\r` followed by
  an indented `level:` line or comment is refused where C loads it (`aBareCarriageReturnBeforeAnIndentedLineIsRefusedHereWhereCLoadsIt`).
- `aHyphenInANameIsKeptAsInC` pins a case that matches C.

### Impact

- None on the shipped data: all 128 levels have plain decimal depths, names of letters, digits and spaces, and four fields, and `world.txt` loads.
- The two accepted differences need a modded file that calls a level `level`, or one with classic Mac OS line ends.

## `GameConstantsGrammar.g4` and `GameConstantsLexer.g4`: an indented line is refused where C skips the indent

Found 2026-10-19 during `/port GameConstantsReader.java`; rewritten 2026-11-22 after `GC_MSG` took any text up to a colon and `INTEGER` was removed. Closed on 2026-11-25 (see the stamp below).

[<span style="color:#006400">**CLOSED**</span> 26-11-25: both regressions named below are fixed and the indent loads. `anIndentedLineLoadsAsInC` in `GameConstantsReaderTest` and `anIndentBeforeTheCategoryIsSkipped` in `GameConstantsLexerTest` pass, `level-max:monsters:1024` loads (the shipped `constants.txt` loads in `GameConstantsReaderTest`), and neither `GameConstantsGrammar.g4` nor `GameConstantsLexer.g4` cites a C line number or describes an `INTEGER` token that is gone (a search on 26-11-25 finds neither). The bullets below describe the state before the fix.]

### What C does

- `init_parse_constants` in `init.c` registers one shape per category, `<category> sym label int value`, and four critical-level
  shapes ending in `str msg`. `parse_line` in `parser.c` reads only the fields a directive registers, so anything after the value is
  ignored.
- `parse_line` skips leading whitespace, and a line whose first non-blank character is `#` is a comment, with or without a newline.
- An `int` is read by `strtol(tok, &z, 0)`: base zero, so `0x10` is 16 and `010` is 8, and only a field with no digits is
  `PARSE_ERROR_NOT_NUMBER`.
- `msg` is a `str`, the rest of the line, and `message_lookup_by_name` compares with `my_stricmp`, so `hit_good` resolves. It also
  accepts a number below `MSG_MAX`.

### What Java does

- [<span style="color:#006400">**CLOSED**</span> 26-11-22] A field after the value is ignored, as in C (`aFieldAfterTheValueIsIgnored`).
- [<span style="color:#006400">**CLOSED**</span> 26-11-22] A comment on the last line with no newline loads (`aFinalCommentWithoutANewlineLoadsAsInC`).
- [<span style="color:#006400">**CLOSED**</span> 26-11-22] Values. `GC_MSG` is `~('\r' | '\n' | ':')+` and there is no `INTEGER` token, so every value is text up to the colon and
  `GameConstantsAssembler` reads it as C's `strtol(tok, &z, 0)` does: `0x10` is 16, `010` is 8, `1.5` is 1, `7x` is 7, and an empty value
  is refused. A run of digits too long for an `int` clamps (`anOverflowingValueIsClampedWhereCTruncatesIt`). Pinned by
  `aHexadecimalValueLoadsAsInC`, `aLeadingZeroValueIsReadAsOctalAsInC` and `aValueWithTrailingTextLoadsTheLeadingNumberAsInC`.
- [<span style="color:#006400">**CLOSED**</span> 26-11-22] Message names. `hit_good`, `HIT_good`, `STORE3` and the number `12` load as `message_lookup_by_name` reads them, and `153`, `-1`, `12x`
  and a name with a trailing blank are refused. Pinned by `aMessageNameOfAnyCaseLoadsAsInC`, `aMessageNameWithADigitLoadsAsInC` and
  `aNumericMessageLoadsBelowMsgMaxAsInC`.
  **Update 26-12-27:** `MessageType.lookupByName` now takes a name in capitals only, by choice, so `hit_good` and `HIT_good` are refused
  where C accepts them ("Enum lookups" in `docs/Accepted_Deviations.md`). `aMessageNameOfAnyCaseLoadsAsInC` is replaced by
  `aMessageNameNotInCapitalsIsRefusedHereWhereCAcceptsIt`.
- `GC_NAME` is lower-case letters and hyphens only, so an upper-case category is a syntax error where C reports an undefined directive;
  both refuse the file.
- [<span style="color:#006400">**CLOSED**</span> 26-11-25] Was open, a regression from the `GC_MSG` change. An indented line is a syntax error. The imported `INDENT` rule skips blanks at column 0, but
  `GC_MSG` takes blanks too, so `  world` is the longer match and the token is `GC_MSG=  world`, where `line` wants a `GC_NAME`. The assembler
  trims the category, but the parser refuses the line first. Red: `anIndentedLineLoadsAsInC` in `GameConstantsReaderTest` and
  `anIndentBeforeTheCategoryIsSkipped` in `GameConstantsLexerTest`.
- [<span style="color:#006400">**CLOSED**</span> 26-11-25] Was open, a second regression (21:35 edit on 2026-11-22). `field` takes only `GC_MSG`, but `GC_NAME` is listed first and wins the tie for a field of
  only lower-case letters and hyphens, so `level-max:monsters:1024` fails with "missing GC_MSG at 'monsters'". The shipped file is refused.

### Impact

- The shipped data: `lib/gamedata/constants.txt` has no indented lines. The second regression refused every line of it while the grammar stood as edited at 21:35; it loads now.
- A hand-edited or modded file that indents a line loaded as nothing while the regression stood; it loads now.
- The comment leftovers (the lexer header describing `INTEGER`, and C line numbers in both headers) are gone as of 2026-11-25.

## `QuestGrammar.g4` and `QuestLexer.g4`: the grammar fixes the directive order and count, and the lexer shares the comment, indent and number differences

Found 2026-10-19 during `/port QuestReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `quest` in `QuestGrammar.g4` is `name` then `(level | race | number)*` and `file` takes `*`. A hexadecimal or leading-zero level reads in base 0, an indented line loads and a repeated directive keeps the last. Pinned by `aRepeatedDirectiveTakesTheLastOneAsInC`, `aHexadecimalLevelOrNumberLoadsAsInC`, `aLeadingZeroLevelIsReadAsOctalAsInC`, `aFileWithNoQuestsLoadsAnEmptyListAsInC` and `anIndentedLineLoadsAsInC` in `QuestReaderTest`. Two differences are accepted or parked: a field after a value (`aFieldAfterTheValueIsRefusedHereWhereCIgnoresIt`, "Numbers in every data file") and a directive before the first `name:` (`aDirectiveBeforeTheFirstNameIsRefusedHereWhereCCrashes`, "Quest"). The bullets below describe the state before the fix.]

### What C does

- `init_parse_quest` in `player-quest.c` registers four independent one-line shapes: `name str`, `level uint`, `race str` and `number uint`.
  `parse_quest_name` allocates a new quest and makes it current; the other three fill in the current quest, so they can come in any order
  after a `name:`, can repeat (the last wins), and can be left out (the field stays zero, and a missing `race:` leaves a null race).
  A `level:`, `race:` or `number:` before any `name:` trips an `assert`.
- `finish_parse_quest` accepts any number of quests, including none, and sets `z_info->quest_max` to the count.
- `parser_parse` in `parser.c` skips leading whitespace and a `#` comment with or without a final newline, tokenizes an `uint` on `:` so
  anything after the value is ignored, and reads an `uint` with `strtoul` in base zero, so `0x10` is 16 and `010` is 8. A `str` is the rest
  of the line, and an empty one is `PARSE_ERROR_MISSING_FIELD`.

### What Java does

- `QuestGrammar.g4`: `file` is `recordCount (quest)+ EOF` and `quest` is `name level race number` in that order. Out of order, a missing
  or repeated directive, or a header with no quest after it is a syntax error, and `GrammarDriver.run` returns no quests at all.
- `QuestLexer.g4` and `CommentsAndEol.g4`: an indented line and a last-line comment with no newline are lexer errors, a field after the value
  is a syntax error, `0x10` is a syntax error and `010` is read as 10 (the assembler documents the decimal-only choice).
- The shared `NAME` and `RACE` modes take the rest of the line after `name:` and `race:` with colons kept, as C does, and an empty value is
  refused by both.
- `QuestReaderTest.directivesInAnotherOrderAreRefusedHereWhereCAcceptsThem`, `aMissingDirectiveIsRefusedHereWhereCLeavesTheFieldZero`,
  `aRepeatedDirectiveIsRefusedHereWhereCTakesTheLastOne`, `aFileWithNoQuestsIsRefusedHereWhereCLoadsAnEmptyList`,
  `aFieldAfterTheValueIsRefusedHereWhereCIgnoresIt`, `anIndentedLineIsRefusedHereWhereCSkipsTheIndent`,
  `aFinalCommentWithoutANewlineIsRefusedHereWhereCSkipsIt`, `aHexadecimalLevelIsRefusedHereWhereCReadsBaseZero` and
  `aLeadingZeroLevelIsReadAsDecimalWhereCReadsItAsOctal` pin them.

### Impact

- None on the shipped data: `lib/gamedata/quest.txt` has the header and two records in the grammar's order, with no indents and a newline
  after every line.
- A hand-edited or modded `quest.txt` that reorders, omits or repeats a line, or empties the list, loses the whole file in Java, and
  `WorldDataLoader.loadQuests` then stops start-up. C loads such a file, with zero fields where lines are missing.

## `VaultGrammar.g4` and `VaultLexer.g4`: the grammar fixes the directive order and count, `min-depth:` and `max-depth:` take a minus sign, and the lexer shares the comment, indent and number differences

Found 2026-10-19 during `/port VaultReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `profileRecord` in `VaultGrammar.g4` is `name` then any mix of the other directives, and `file` takes `*`. A negative depth ends the load, a hexadecimal or octal count loads and an indented line loads. Pinned by `aFileWithNoVaultsLoadsAnEmptyList`, `negativeDepthsEndTheLoadAsInC`, `aHexadecimalOrOctalRowOrColumnCountLoadsAsInC`, `aHexadecimalOrOctalDepthLoadsAsInC` and `anIndentedDirectiveLoadsAsInC` in `VaultReaderTest`. A field after the figure is the accepted "Numbers in every data file" deviation (`aBarePrefixOrTextAfterTheFigureIsRefusedHereWhereCIgnoresIt`). The bullets below describe the state before the fix.]

### What C does

- `init_parse_vault` in `generate.c` registers nine independent one-line shapes: `name str`, `type str`, `rating int`, `rows uint`,
  `columns uint`, `min-depth uint`, `max-depth uint`, `flags str` and `D str`. `parse_vault_name` allocates a new vault and makes it
  current; the other eight fill in the current vault, so they can come in any order after a `name:`, can repeat, and can be left out.
  A directive before any `name:` is `PARSE_ERROR_MISSING_RECORD_HEADER`.
- `parse_vault_rows` and `parse_vault_columns` look the vault's `type` up in `room_builders`, so they do need `type:` first, but nothing
  else is order-dependent except the `D:` length check, which needs `columns:`.
- `run_parse_vault` accepts a file with no vaults and leaves `vaults` null.
- `parser_parse` in `parser.c` skips leading whitespace and a `#` comment with or without a final newline, tokenizes an `uint` on `:` so
  anything after the value is ignored, and reads an `uint` with `strtoul` in base zero, so `0x10` is 16. It fails with
  `PARSE_ERROR_NOT_NUMBER` when no digits were read or when the token starts with `-`.

### What Java does

- `VaultGrammar.g4`: `file` is `recordCount (profileRecord)+ EOF` and `profileRecord` is `name type rating rows columns minDepth maxDepth`,
  any number of `flag`, then one or more `d`, in that order. Out of order, a missing directive, or a header with no record after it is a
  syntax error, and `GrammarDriver.run` returns no vaults at all. The `record-count:` header is a Java-only addition that the upstream
  `vault.txt` does not carry.
- `VaultLexer.g4`: `INTEGER` is `'-'? ('0'..'9')+` for every numeric directive, so `min-depth:-5` and `max-depth:-5` lex and the
  assembler loads them as negative depths, where C refuses the file. `rating:` is the one `int` and rightly takes a minus sign. A maximum
  of `-5` is not rewritten, since only a declared 0 becomes the world maximum.
- `VaultLexer.g4` and `CommentsAndEol.g4`: an indented directive is a lexer error, `rows:0x3` is a syntax error, and a field after a
  value is a syntax error.
- `VaultReaderTest.negativeDepthsLoadHereWhereCRefusesThem`, `typeAfterRowsIsRefusedHereWhereCTakesItInAnyOrder`,
  `aFileWithNoVaultsIsRefusedHereWhereCLoadsAnEmptyList`, `anIndentedDirectiveIsRefusedHereWhereCSkipsTheIndent` and
  `aHexadecimalRowCountIsRefusedHereWhereCReadsBaseZero` pin them.

### Impact

- None on the shipped data: `lib/gamedata/vault.txt` has 162 records in the grammar's order, every depth zero or more, no indents and no
  hex values.
- A hand-edited or modded `vault.txt` that reorders, omits or indents a directive, or empties the list, loses the whole file in Java, and
  `DungeonLoader.loadVaultTemplates` then stops start-up. A negative depth loads where C would refuse it.

## `RoomProfileGrammar.g4` and `RoomProfileLexer.g4`: the grammar fixes the directive order and count, `flags:` takes one `|`-separated line, `type:` and `doors:` take a minus sign, and the lexer shares the comment, indent and number differences

Found 2026-10-19 during `/port RoomProfileReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `roomProfile` in `RoomProfileGrammar.g4` is `name` then any mix of the other directives, `file` takes `*`, `flags:` accumulates and splits on any run of blanks and bars, and an indented line loads. Pinned by `aRepeatedFlagsLineAccumulatesAsInC`, `aFileWithNoTemplatesLoadsAnEmptyListAsInC`, `anyRunOfBlanksAndBarsSeparatesFlagsAsInC`, `aNegativeTypeOrDoorCountStopsTheLoadAsInC` and `anIndentedDirectiveLoadsAsInC` in `RoomProfileReaderTest`. Three differences are parked (`Parked.md`): a bad first value of a repeated directive (`aBadFirstValueOfARepeatedDirectiveIsLostHereWhereCRefusesIt`), a hexadecimal row count (`aHexadecimalRowCountIsRefusedHereWhereCReadsBaseZero`) and a field after a value (`aFieldAfterTheValueIsRefusedHereWhereCIgnoresIt`). The question under "Question for Rowan" is moot: `flags:` takes any run of separators now. The bullets below describe the state before the fix.]

### What C does

- `init_parse_room` in `generate.c` registers nine independent one-line shapes: `name str`, `type uint`, `rating int`, `rows uint`,
  `columns uint`, `doors uint`, `tval sym`, `flags str` and `D str`. `parse_room_name` allocates a new template and makes it current; the
  other eight fill in the current template, so they can come in any order after a `name:`, can repeat, and can be left out. A directive
  before any `name:` is `PARSE_ERROR_MISSING_RECORD_HEADER`.
- `parse_room_flags` ORs into `t->flags`, so a second `flags:` line adds to the first, and it splits the text with `strtok(s, " |")`, so a
  space on its own separates two flags.
- `tval` is a `sym`, tokenized on `:`, so `tval:rod:junk` reads `rod`.
- `run_parse_room` accepts a file with no templates and leaves `room_templates` null.
- `parser_parse` in `parser.c` skips leading whitespace and a `#` comment with or without a final newline, tokenizes an `int` or `uint` on
  `:` so anything after the value is ignored, and reads a `uint` with `strtoul` in base zero, so `0x3` is 3. It fails with
  `PARSE_ERROR_NOT_NUMBER` when no digits were read or, for a `uint`, when the token starts with `-`. A `str` field that is empty is
  `PARSE_ERROR_MISSING_FIELD`, which the Java grammar also refuses.

### What Java does

- `RoomProfileGrammar.g4`: `file` is `recordCount (roomProfile)+ EOF` and `roomProfile` is `name type rating rows columns doors tval`, at most
  one `flags`, then one or more `D` lines, in that order. Out of order, a missing directive, a repeated `flags:` or a header with no record
  after it is a syntax error, and `GrammarDriver.run` returns no templates at all. The `record-count:` header is a Java-only addition that the
  upstream `room_template.txt` does not carry.
- `RoomProfileLexer.g4`: in flag mode `FLAG_OR` is `' '? '|' ' '?`, so `flags:FEW_ENTRANCES FEW_ENTRANCES` is a lexer error. `TVAL`
  hands the whole rest of the line to `REST_OF_LINE`, so `rod:junk` reaches the assembler as the name and the record is dropped.
- `RoomProfileLexer.g4`: `INTEGER` is `'-'? ('0'..'9')+` for every numeric directive, so `type:-1` and `doors:-1` lex and load as -1, where C
  refuses the file. `rows:-1` and `columns:-1` are caught by the assembler's size check.
- `RoomProfileLexer.g4` and `CommentsAndEol.g4`: an indented directive is a lexer error, `rows:0x3` is a syntax error, a field after a
  value (`type:1:7`) is a syntax error, and a `#` comment on the last line with no newline is a lexer error.
- `RoomProfileReaderTest.directivesInAnotherOrderAreRefusedHereWhereCAcceptsThem`, `aRepeatedFlagsLineIsRefusedHereWhereCAccumulatesIt`,
  `flagsSeparatedByASpaceAloneAreRefusedHereWhereCSplitsOnIt`, `aFileWithNoTemplatesIsRefusedHereWhereCLoadsAnEmptyList`,
  `anIndentedDirectiveIsRefusedHereWhereCSkipsTheIndent`, `aHexadecimalRowCountIsRefusedHereWhereCReadsBaseZero`,
  `aFieldAfterTheValueIsRefusedHereWhereCIgnoresIt`, `aFinalCommentWithoutANewlineIsRefusedHereWhereCSkipsIt`,
  `textAfterATvalNameIsTreatedAsPartOfTheNameHereWhereCDropsIt` and `aNegativeTypeAndDoorCountLoadHereWhereCRefusesThem` pin them.

### Impact

- None on the shipped data: `lib/gamedata/room_template.txt` has 500 records in the grammar's order, `flags:` only as a single
  `FEW_ENTRANCES`, no indents, no hex values, no negative numbers and a newline after every line.
- A hand-edited or modded `room_template.txt` that reorders, omits or indents a directive, repeats or space-separates `flags:`, or empties
  the list, loses the whole file in Java, and the loader then stops start-up. A negative `type:` or `doors:` loads where C refuses the file.

### Question for Rowan

- `flags:` is the one directive with a free-form value in this file, and C lets a modder write several lines or use spaces. Is the single
  `|`-separated line a deliberate choice for this file (only `FEW_ENTRANCES` exists), as the same lexer shape is for `vault.txt`?

## `ChestTrapGrammar.g4` and `ChestTrapLexer.g4`: the file needs a `record-count:` header and a record, `code:` must follow `name:`, and a repeated `msg:` overwrites where C appends

Found 2026-10-19 during `/port ChestTrapReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: every difference in this entry is closed or recorded. `file` takes `*` and there is no `record-count:` header, a repeated `msg:` or `msg-death:` is joined, a `dice:` or `expr:` before any effect is dropped and a hexadecimal level loads (`aRepeatedMsgLineIsJoinedAsInC`, `aRepeatedMsgDeathLineIsJoinedAsInC`, `anExprLineOnAnEffectWithNoDiceIsDroppedAsInC` and `aHexadecimalLevelIsReadAsInC` in `ChestTrapReaderTest`). A record needs its `code:` and the file must match `ChestTrapCode`, which is an accepted deviation (`Accepted_Deviations.md`, "Chest trap"; `aMissingCodeLineIsAHardParseErrorAndRejectsTheFile` and `aFileWithNoTrapsIsRefusedByTheAssemblerHereWhereCLoadsAnEmptyList`). The bullets below describe the state before the fix.]

### What C does

- `init_parse_chest_trap` in `obj-chest.c` registers ten independent directives and no `record-count:`. Only `name:` creates a record
  (`parse_chest_trap_name`); the rest fill in the current one in any order, can repeat, and can be left out. A directive before any
  `name:` is `PARSE_ERROR_MISSING_RECORD_HEADER`.
- `parse_chest_trap_msg` and `parse_chest_trap_msg_death` use `string_append`, so a repeated `msg:` or `msg-death:` line is joined
  onto the text already held, with no separator.
- `parse_chest_trap_dice` and `parse_chest_trap_expr` return `PARSE_ERROR_NONE` when the trap has no effect yet (and, for `expr:`, no
  dice yet), "assuming that this is human and not parser error". The line is dropped and the file still loads.
- `run_parse_chest_trap` accepts a file with no records and leaves `chest_traps` NULL.
- `parser_parse` in `parser.c` reads an `int` with `strtol` in base zero (so `0x19` is 25), skips leading whitespace, and ignores
  anything after the value up to the next `:`.

### What Java does

- `ChestTrapGrammar.g4`: `file` is `recordCount (chestTrap)+ EOF`. The upstream `chest_trap.txt` has no header, so it is a syntax
  error here as it stands; `lib/gamedata/chest_trap.txt` has `record-count:7` added. A header with no trap is also a syntax error.
- `ChestTrapGrammar.g4`: `chestTrap` is `name code (...)*`, so a `name:` not followed at once by `code:` is a syntax error and the
  whole file is lost. C would keep a record with a NULL code.
- `ChestTrapGrammar.g4`: `msg` and `msgDeath` assign to a single local, so the last line wins. A modded record with two `msg:` lines
  reads the second only; C reads both joined.
- `ChestTrapGrammar.g4`: `dice:` and `expr:` belong to the `effectBlock` rule, so one before any `effect:` line is a syntax error
  rather than a dropped line.
- `ChestTrapLexer.g4`: `INTEGER` takes no hex or octal, so `level:0x19` is an error, and an indented directive or a field after the
  value is an error too.
- `ChestTrapReaderTest.theUpstreamFileWithNoHeaderIsRefusedHereWhereCLoadsIt`,
  `aFileWithAHeaderAndNoTrapsIsRefusedHereWhereCLoadsAnEmptyList`, `aMissingCodeLineIsAHardParseErrorAndRejectsTheFile`,
  `aRepeatedMsgLineKeepsTheLastHereWhereCConcatenatesThem`, `aRepeatedMsgDeathLineKeepsTheLastHereWhereCConcatenatesThem`,
  `aDiceLineBeforeAnyEffectIsRefusedHereWhereCIgnoresIt` and `aHexadecimalLevelIsRefusedHereWhereCReadsBaseZero` pin them.

### Impact

- None on the shipped data: `lib/gamedata/chest_trap.txt` has the header, seven records each with `name:` then `code:`, no repeated
  `msg:`, no stray `dice:`, decimal levels and no indents.
- A modded file that drops the header, leaves `code:` out, splits a message over two lines, or has a stray `dice:` loses the whole file
  in Java, and the loader then stops start-up, where C would load it (with the second message line appended).
- Copying the upstream `chest_trap.txt` over this one fails until `record-count:7` is added.

### Question for Rowan

- Requiring `code:` is deliberate (the lexer comment says the code is load-bearing here), but should a repeated `msg:` be joined as in
  C, or refused as an error, instead of silently dropping the first line?

## `Random.g4`: a lower-case `m`, a base straight into `M` and `$` variables are accepted, and blanks and a repeated `d` or `M` are refused

Found 2026-10-19 during `/port RandomReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-11-25: the differences in this entry are closed or accepted: see the stamps below and `Accepted_Deviations.md`, "Random". The bullets below describe the state before the fix.]

[<span style="color:#006400">**CLOSED**</span> 26-11-24: blanks, a repeated `d` or `M`, a signed zero and a leading `-` before a zero now read as C reads them, and `5M3` and `$` variables are refused as C refuses them; only the lower-case `m` is still accepted, recorded in `Accepted_Deviations.md`, "Random". Two differences are open, listed in `Old Docs/Issue_Approach_Order.md` Stage 8: an oversized bonus that a later bonus overwrites, and `--0` through `Random.parseStr`. The "What Java does" bullets below describe the state before the fix, and the test names in the last bullet are the old ones: `RandomReaderTest` now pins the same strings with `blanksAtEitherEndAndBeforeANumberAreReadAsCReadsThem`, `aRepeatedDOrMIsReadAsCsLoopReadsIt`, `aSignedZeroInsideTheStringIsReadAsStrtoulReadsIt`, `aBaseStraightIntoMIsRefusedAsBothCReadersRefuseIt` and `dollarVariablesAreRefusedAsParseRandomRefusesThem`.]

### What C does

- C has two parsers for this notation. `parse_random` in `parser.c` reads every `rand` field of the data files and has no `$` variables. `dice_parse_string` in `z-dice.c` reads the `dice:` and `time:` lines of an effect and does.
- `parse_random` takes an optional leading `-` for the whole value (the base is then shifted by the bonus and the dice so the range flips sign), then `strtoul` for each number. It refuses a number above `INT_MAX` and a number that starts with `+`.
- Only an upper-case `M` marks the bonus. A plain number followed by anything but `d`, `+` or the end is refused, so `5M3` is refused and `5+M3` is not.
- The loop lets a second `d` or `M` through: `dd1` is 1d1, `MM1` is a bonus of 1, and in `M1M2` the last bonus wins. `strtoul` reads a signed zero, so `2d-0` is 2d0.
- Leading whitespace is skipped by `strtoul` and trailing blanks or tabs are allowed, so ` 2d6` and `2d6 ` both load.

### What Java does

- `Random.g4`: the lexer's `M` is `'M' | 'm'`, so `2d6m3` loads. There is an alternative for a base straight into `M`, so `5M3` loads as base 5, bonus 3. `$` variables are accepted in the base and sides slots (`$S`, `4d$S`).
- `Random.g4`: there is no rule for a blank, a repeated `d` or `M`, or a signed number after the first character, so `dd1`, `MM1`, `M1M2` and `2d-0` are syntax errors, and so is any blank. A `$` dice count (`$Dd5`, `$B+d$S`) is also a syntax error; the file header already lists these two as known gaps.
- `Random.g4`: a number above `INT_MAX` reaches `Integer.parseInt` in `numberOrMissing` and throws `NumberFormatException`. `RandomReader.parse` logs it and rethrows it unchecked, by design.
- `Random.g4` now applies a leading `-` itself, with the same shift as C, and `Random.parseStr` strips the `-` first. It refuses a second sign straight after the first (`--1`, `-+1`, `+-1`, `++1`) as C does; this was closed on 26-11-24, and before then `--1` loaded as -1.
- A number missing after `M` or `d` (`5M`, `-1d`, `$S+dM`) used to throw `NumberFormatException` from the action; `numberOrMissing` now turns ANTLR's placeholder token into a marker, the collected error ends the parse and the reader returns `null`, as C refuses it.
- `RandomReaderTest` pins each of these: `aLowerCaseMIsAcceptedHereWhereParseRandomRefusesIt`, `aBaseStraightIntoMIsAcceptedHereWhereParseRandomRefusesIt`, `dollarVariablesAreAcceptedHereWhereParseRandomHasNone`, `aSecondSignAfterTheFirstIsRefusedByBothParsers`, `blanksAreRefusedHereWhereCAllowsThemAtTheEnds`, `aRepeatedDOrMIsRefusedHereWhereCsLoopLetsItThrough`, `aSignedZeroInsideTheStringIsRefusedHereWhereStrtoulReadsIt`, `aVariableDiceCountIsRefusedHereWhereZDiceReadsIt` and `aNumberAboveIntMaxIsRefusedInEverySlotAsCRefusesIt` (named `aNumberAboveIntMaxThrowsHereWhereCRejectsIt` before the fix). Two sweeps over every string of up to five characters from `0 1 2 d M + -` (19,607 strings) check that nothing else differs from a transliteration of `parse_random`.

### Impact

- None seen on the shipped data: the reader tests that load the real files still pass with the new parser, and nothing in them hit a refused dice string. I did not diff every dice string in `lib/gamedata` against C by hand.
- A modded file that writes a lower-case `m`, a base straight into `M`, or a `$` variable in a `rand` field loads here and is refused by C; one that puts a blank around a dice string, repeats a `d` or an `M`, or uses a `$` dice count loses the value in Java where C loads it.
- A modded file with a number above `INT_MAX` in a dice string throws out of the assembler instead of recording a line-numbered error, so it stops start-up where C would report a bad value.

### Question for Rowan

- Should a number above `INT_MAX` return `null` like every other malformed string, so the assemblers record a line-numbered error as C does? [<span style="color:#006400">**CLOSED**</span> 26-10-20: yes. `RandomReader.parse` and `Random.parseStr` return `null`. The dead `catch (NumberFormatException)` and rethrow in `Random.parseStr` has been removed.]

## `BlowMethodGrammar.g4`: a file with no blow methods is a syntax error

Found 2026-11-25 during the check of this file, not listed before. [<span style="color:#006400">**CLOSED**</span> 26-11-25: `file` in `BlowMethodGrammar.g4` is now `(blow)*` where it was `(blow)+`, so a file with no records, or only comments, loads nothing as in C. The committed `BlowMethodGrammar.java` was older than the grammar edit and was regenerated on 26-11-25 (the `while (_la==NAME)` loop replaces the `do ... while`). Probed through `BlowMethodReader` on 26-11-25: an empty file and a comment-only file load 0 methods, a name-only record loads 1, and a `cut:` before any `name:` is still refused. Pinned by `aFileWithNoRecordsLoadsNothingAsInC` in `BlowMethodReaderTest`, added 26-11-25. The bullets below describe the state before the fix.]

- `finish_parse_meth` in `mon-init.c` counts the chain, so an empty chain gives `blow_methods_max` 0 and loads without error.
- Before the edit `file` needed at least one `blow`, so an empty `blow_methods.txt` was a syntax error.
- None on the shipped data, which has 19 methods.

## `BlowMethodLexer.g4`: a flag line with no value takes its number from the next line

Found 2026-12-11 during `/onceover BlowMethodReader.java` (its Finding 1), not listed before. [<span style="color:#006400">**CLOSED**</span> 26-12-11: `cut:`, `stun:`, `miss:` and `phys:` now push a `BOOL` mode in `BlowMethodLexer.g4`. Its value rule, `BOOL_INT`, has the `UINT` shape with a tail to the end of the line, and `BOOL_EOL` (`NL -> skip, popMode`) ends the mode at the newline, trailing blanks included. The four flag rules in `BlowMethodGrammar.g4` read `BOOL_INT`, and the default-mode `UINT` rule, which nothing used any more, was removed. A flag line with no value now meets the newline where the number should be, and the load ends as in C. Regenerated and probed through `BlowMethodReader` on 26-12-11: the shipped file loads all 19 methods, and `0x10`, `5abc`, `5xyz`, `0x`, `1:x`, a trailing blank or tab, CRLF line ends and no final newline all load as in C. Pinned by `aFlagLineWithNoValueIsRefusedAsInC` in `BlowMethodReaderTest` (next line a directive, a bare number, or the end of the file, for all four flags), added 26-12-11. The change also made BlowMethod agree with C on an extra `:` field (`textOrAnExtraColonFieldAfterAFlagIsIgnoredAsInC`). An empty field, `cut::5`, is refused where C reads 5, and that is accepted ("An empty `:` field before a blow-method flag's number", `Accepted_Deviations.md`). The bullets below describe the state before the fix.]

- C registers each flag as `uint`, which is not optional. `parser_parse` (`parser.c`) reads one line at a time, so for `cut:` alone it finds no token after the colon and returns `PARSE_ERROR_MISSING_FIELD`, and the load ends.
- Before the fix, `CUT`, `STUN`, `MISS` and `PHYS` stayed in the default mode, where `EOL` from `CommentsAndEol.g4` is skipped. A following line that started with a number lexed as the flag's `UINT`, so `name:POKE` / `cut:` / `5` loaded one method with cut true.
- A directive or the end of the file after the empty flag line was already refused, because the parser met that instead of a `UINT`.
- None on the shipped data, where every flag line carries its digit.

## `BrandLexer.g4`: spaces after a flag are swallowed, C keeps them and fails the lookup

Found 2026-10-17 during `/port backend/parser/BrandReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-12-11: accepted, not fixed. The Stage 6 decision of 2026-11-09 made a trailing blank invisible wherever a flag ends a line, and the entry is now recorded under "Brand" in `Accepted_Deviations.md`. The two pins were one too many: `spaceAfterAFlagIsIgnoredHereWhereCLooksUpTheTextWithTheSpace` was removed, and `aBlankOrTabAfterABrandFlagIsInvisibleHereWhereCKeepsItInTheName` in `BrandReaderTest` is the one pin. The Status paragraph and bullets below describe the state before it was accepted.]

**Status 2026-11-25.** Unchanged and live. `spaceAfterAFlagIsIgnoredHereWhereCLooksUpTheTextWithTheSpace` and `aBlankOrTabAfterABrandFlagIsInvisibleHereWhereCKeepsItInTheName` in `BrandReaderTest` both pass, so a blank after `resist-flag:` or `vuln-flag:` is still dropped where C keeps it and refuses the lookup. No entry in `Accepted_Deviations.md` or `Parked.md` records it.

- `parse_brand_resist_flag` and `parse_brand_vuln_flag` take a `sym`, which `parser_parse` splits on `:` only, so
  `resist-flag:IM_FIRE ` reaches `lookup_flag` as `"IM_FIRE "`, which matches nothing, and the load stops with
  `PARSE_ERROR_INVALID_FLAG`.
- `BrandLexer.g4`: `FLAG` pops its mode, and the default-mode `EOL` rule (`' '* '\r'? '\n'`) then eats the trailing
  spaces, so the same line loads.
- `BrandReaderTest.spaceAfterAFlagIsIgnoredHereWhereCLooksUpTheTextWithTheSpace` pins it. Lenient rather than harmful.
- None on the shipped data.

## `BrandLexer.g4`: a number directive with no value takes its number from the next line

Found 2026-12-11 during `/onceover BrandReader.java`, by a probe run after its Finding 3, not listed before. [<span style="color:#006400">**CLOSED**</span> 26-12-11: `multiplier:`, `o-multiplier:` and `power:` now push a `NUMBER` mode in `BrandLexer.g4`. Its value rule, `NUM`, has the `UINT` shape with a tail to the end of the line, and `NUM_EOL` (`NL -> skip, popMode`) ends the mode at the line end, trailing blanks included. The three number rules in `BrandGrammar.g4` read `NUM`. The default-mode `UINT` rule stays, though no grammar rule names it: it makes a stray line that starts with a number, or a mistyped keyword such as `extra`, one token that the grammar refuses, as C refuses both with `PARSE_ERROR_UNDEFINED_DIRECTIVE`. A number directive with no value now meets its own line end where the number should be, and the load ends as in C. Regenerated and probed through `BrandReader` on 26-12-11 with 19 cases, each as C gives it. Refused: `multiplier:` then `3`, `power:` then `113`, `o-multiplier:` then `-2`, `multiplier:` then `abc` or `name:fire`, `multiplier:` as the last line with no newline, `multiplier:` with only a tab or a blank after the colon, an empty `multiplier:` after a good one, a line of only `3`, and the CRLF form of the first case. Loaded: `multiplier:3` with no final newline, CRLF and bare-`\r` line ends, a trailing blank or tab, a blank line and a comment straight after the number, `3 # x` as 3, `0x10` as 16, and a full record. The shipped file loads all ten brands. Pinned by `aNumberDirectiveWithNothingAfterTheColonDoesNotTakeTheNextLineAsInC` in `BrandReaderTest` (six cases, all three directives, a hex and a signed next line, and a blank-only value), which fails on all six cases against the old generated lexer, and by `aNumberDirectiveWithNothingAfterTheColonIsAHardErrorAsInC` for the next-line-a-directive and end-of-file cases, which were refused before too. The bullets below describe the state before the fix.]

- C registers `multiplier`, `o-multiplier` and `power` as `uint` in `init_parse_brand` (`obj-init.c`), which is not optional. `parser_parse` (`parser.c`) reads one line at a time, so for `multiplier:` alone `strtok` finds no token after the colon and it returns `PARSE_ERROR_MISSING_FIELD`, and the load ends. With only blanks after the colon the token is the blanks, `strtoul` reads no digit, and it returns `PARSE_ERROR_NOT_NUMBER`. A line of only `3` names no directive, so it would be `PARSE_ERROR_UNDEFINED_DIRECTIVE` in any case.
- Before the fix, `MULTIPLIER`, `O_MULTIPLIER` and `POWER` stayed in the default mode, where `EOL` from `CommentsAndEol.g4` is skipped. A following line that started with a sign, a digit or a hex letter lexed as the directive's `UINT`, so `code:A` / `multiplier:` / `3` loaded one brand with multiplier 3, and `power:` / `113` gave power 113.
- A directive or the end of the file after the empty line was already refused, because the parser met that instead of a `UINT`.
- Same shape as the `BlowMethodLexer.g4` entry above, fixed the same day in the same way.
- None on the shipped data, where every number line carries its value.

## `DungeonProfileGrammar.g4`: no empty list, a bare `name:` is refused, and the shared indent, base-zero and trailing-field cases

Found 2026-10-19 during `/port DungeonProfileReader.java`. [<span style="color:#006400">**CLOSED**</span> 26-12-11: a file with no profiles and a bare `name:` load (`aFileWithNoProfilesLoadsAnEmptyListAsInC`, `aProfileWithNoDirectivesLoadsAsInC` in `DungeonProfileReaderTest`), and an indented directive loads (`anIndentedAllocLineLoadsAsInC`), all fixed 26-11-25. On 26-12-11 `INTEGER` in `DungeonProfileLexer.g4` became an optional sign, an optional `0x`, a hexadecimal digit and any text up to the next `:`, and `ParseUtils` reads it as `strtol` in base 0, so `alloc:+5`, `alloc:0x10` and `alloc:5junk` load as 5, 16 and 5 (`aLeadingPlusSignLoadsAsInC`, `hexOctalAndTrailingTextLoadAsInC`, `hexAndTrailingTextReachEveryNumericField`); `alloc:abc` ends the load from `ParseUtils` (`aValueWithNoDigitEndsTheLoadAsInC`). A further `:` field after a value (`alloc:5:junk`, `aFurtherFieldAfterTheValueIsRefusedHereWhereCIgnoresIt`) and a blank before one (`aBlankBeforeAValueIsRefusedHereWhereCSkipsIt`) stay refused, the accepted "Numbers in every data file" deviation. The question under "Question for Rowan" is moot: a bare `name:` loads. The bullets below describe the state before the fixes.]

### What C does

- `init_parse_profile` in `generate.c` registers seven independent directives. Only `name:` creates a record
  (`parse_profile_name`); the other six fill in the current one, so they can come in any order after a `name:`, can repeat (the last
  wins), and can be left out. A directive before any `name:` is `PARSE_ERROR_MISSING_RECORD_HEADER`.
- A `name:` with nothing after it is a valid record, zeroed apart from its name.
- `run_parse_profile` accepts a file with no records, and `finish_parse_profile` then sets `z_info->profile_max` to 0.
- `parser_parse` in `parser.c` skips leading whitespace, reads an `int` with `strtol` in base zero (so `0x10` is 16 and `010` is 8),
  and ignores anything after the value up to the next `:`. A missing field is `PARSE_ERROR_MISSING_FIELD`.

### What Java does

- `DungeonProfileGrammar.g4`: `file` is `recordCount (profile)+ EOF`, so a file with the header and no profile is a syntax error and
  `GrammarDriver.run` returns no profiles at all. The `record-count:` header is a Java-only addition that the upstream
  `dungeon_profile.txt` does not carry.
- `DungeonProfileGrammar.g4`: `profile` is a `name` followed by `( ... )+`, so a `name:` with no directive after it is a syntax error
  and the whole file is lost.
- `DungeonProfileLexer.g4`: `INTEGER` is `'-'? ('0'..'9')+`, so `alloc:0x10` and a field after the value (`alloc:5:junk`) are errors, and an
  indented directive (`  alloc:5`) is a lexer error.
- A directive before any `name:` and a `params:` line with a field missing are refused, as in C.
- `DungeonProfileReaderTest.aFileWithNoProfilesIsRefusedHereWhereCLoadsAnEmptyList`, `aProfileWithNoDirectivesFailsClosed`,
  `hexIndentedAndTrailingFieldValuesAreRefusedHereWhereCAcceptsThem`, `aDirectiveBeforeAnyNameFailsClosedAsInC` and
  `aParamsLineWithAFieldMissingFailsClosedAsInC` pin them.

### Impact

- None on the shipped data: `lib/gamedata/dungeon_profile.txt` has 9 profiles, each with `params:` and `alloc:`, no indents, no hex values and
  nothing after a value.
- A modded file that empties the list, leaves a `name:` bare, indents a line or writes a value in hex loses the whole file in Java, and the
  loader then stops start-up, where C would load it.

### Question for Rowan

- Is requiring at least one directive after each `name:` deliberate? C allows it, but a profile with no `params:` has a block size of 0 and
  no use, so it may be worth refusing on purpose; if so the grammar comment should say so.

## `PlayerClassLexer.g4` and `PlayerClassGrammar.g4`: an `equip:` line with a numeric tval or sval, or a `min` or `max` written with `+`, `0x` or trailing text, is refused where C loads it

Found 2026-12-20 during the onceover of `ClassEquipParseRecord.java`. [<span style="color:#006400">**CLOSED**</span> 26-12-20: the `equip:` line now has a lexer mode for each field (`EQUIP_TVALUE_MODE`, `EQUIP_SVALUE_MODE`, `EQUIP_MIN_MODE`, `EQUIP_MAX_MODE`, `EQUIP_EOPTS_MODE`), so a number in the tval or the sval is text and no longer taken as `DELIM_INTEGER`. `min` and `max` are read through `INT_FULL`, which takes a sign, a `0x` prefix, a leading zero and trailing text up to the next colon, and needs a decimal digit or `0x` to start, so `abc` and a lone `+` are still syntax errors, as `PARSE_ERROR_NOT_NUMBER` is in C. `DELIM_INTEGER` keeps the digits-only `INT`, so book and spell fields such as the realms `arcane` and `divine` are unaffected. `EQ_EOPTS_STRINGS` stops at a colon, and `EQ_EOPTS_JUNK_THEN_EOL` skips what follows it to the end of the line, as C ignores text after the last field. Pinned from a real file by `aNumericTvalAndSvalLoadAsInC`, `aPlusHexOrOctalMinAndMaxAreReadInBaseZeroAsInC`, `aMinOrMaxWithTrailingTextLoadsTheNumberAsInC`, `aMinOrMaxWithNoDigitsIsRefusedAsInC`, `aNegativeMinOrMaxStopsTheLoadAsInC` and `anEoptsTokenEndsAtTheNextColonAsInC` in `PlayerClassReaderTest`, which also loads the real `class.txt` with its 52 `equip:` lines. The parser was regenerated from both `.g4` files and `PlayerClassReaderTest` (78 tests) and `ClassEquipAssemblerTest` (55 tests) ran green. The bullets below describe the state before the fix.]

### What C does

- `init.c` registers `equip sym tval sym sval uint min uint max sym eopts`. `parser_parse` in `parser.c` tokenizes `sym` and `uint` fields on `:` alone, so a `sym` takes any text up to the next colon.
- A `uint` is read with `strtoul` in base 0 and refused with `PARSE_ERROR_NOT_NUMBER` only when nothing was read or the first character is `-`. So `min` of `7`, `+7`, `0x07`, `007` and `7x` all load as 7, and `abc`, `+` and `-1` are refused.
- `parse_class_equip` hands the tval text to `tval_find_idx` and the sval text to `lookup_sval`. Both read a leading number with `strtoul` base 10 and take it as the index when only spaces follow, so `equip:9:1:1:1:none` is a sword with sval 1 and `equip:food:5:1:1:none` is sval 5.

### What Java does

- `DELIM_INTEGER` in `PlayerClassLexer.g4` was `'-'? ('0'..'9')+` and came before `STRING_BETWEEN_COLONS`, so it won for digit-only text. A numeric tval or sval, and a `min` or `max` of `0x07`, `+7`, `7x` or `abc`, were syntax errors that lost the whole file. `-1` reached `ClassEquipAssembler`, which refuses it as C does.
- `ClassEquipAssemblerTest` already read all of these forms the way C does, through records built by hand, so the assembler was not the problem: `numericTval`, `numericSvalNamingAKindIsKept`, `numericSvalToleratesSignAndSpace`, `minMaxReadAsStrtoulBaseZero`, `hexFigureBoundary` and `figureWithNoDigitsRefused`.
- `EQ_EOPTS_STRINGS`, in the first attempt at the fix, took the rest of the line including colons, where C ends the `eopts` token at the next colon. The old `STRING_BETWEEN_COLONS` did stop at a colon, but the text after it was a syntax error, so neither matched C.

### Impact

- None on the shipped data: `lib/gamedata/class.txt` has 52 `equip:` lines, each with a name for the tval and the sval, a plain decimal `min` and `max`, and six colon-separated fields.
- A modded file that wrote a tval or sval as a number, or a quantity in hex, lost the whole file in Java where C loads it.

## `RealmLexer.g4`: a text value that is one colon or only blanks is refused, C reads it as text

Found 2026-12-22 during `/port RealmParseRecord.java`. [<span style="color:#006400">**CLOSED**</span> 26-12-22: `COLON` was taken out of `RealmLexer.g4`, so a lone colon is a `STRING`, and `RealmAssembler` passes the four texts on uncut. Pinned by `aLoneColonValueIsTextAsInC` in `RealmParseRecordTest` and `theFourTextValuesKeepTheirColonsAsCsStrFieldsDo` in `RealmAssemblerTest`. The blanks-only half is parked in `Parked.md` with the bare `X:` and blank-only `X: ` item, and pinned, `@Disabled` until then, by `aBlankValueIsTextAsInC` in `RealmParseRecordTest`. The bullets below describe the state before the fix.]

- C registers `name`, `verb`, `spell-noun` and `book-noun` as `str` in `init_parse_realm` (`init.c`). `parser_parse` (`parser.c`)
  cuts the directive name off at the first colon and takes the whole rest of the line with `strtok(sp, "")`, so any text at all
  is a value. Only a line with nothing after its colon is `PARSE_ERROR_MISSING_FIELD`.
- **One colon.** `verb::` loads in C with the verb `:`. In the `FREE_TEXT` mode of `RealmLexer.g4`, `COLON` and `STRING` both match
  the lone `:`, and `COLON` is listed first, so the `verb` rule finds no `STRING` and the load stops. `verb::x` loads as `:x` in both.
- **Only blanks.** `verb: ` loads in C with the verb as the blanks. In Java `FREE_TEXT_EOL` matches the blanks and the newline
  together, which is longer than `STRING`, so the value is lost and the load stops. `verb: cast` keeps its blank in both.
- The same two inputs are refused on `name:`, `spell-noun:` and `book-noun:`. On `stat:` they are refused in C as well, so there is
  no difference there.
- None on the shipped data, where every value is a word or two.

## `TerrainFeatureLexer.g4`: a second colon before a `priority:`, `digging:` or `resist-flag:` value is refused, C skips it

Found 2026-12-23 during `/port TerrainFeatureParseRecord.java`. [<span style="color:#006400">**CLOSED**</span> 26-12-23: parked, not fixed, with the `strtok` helper in `Parked.md`. All three lines are still refused, pinned by `aLeadingColonIsRefusedHereWhereCSkipsIt` in `TerrainFeatureParseRecordTest`.]

### What C does

- `init_parse_feat` in `init.c` registers `priority uint priority`, `digging int dig` and `resist-flag sym flag`. `parser_parse` in
  `parser.c` reads all three types with `strtok(sp, ":")`, which skips any colons in front of the value.
- So `priority::2` is priority 2, `digging::2` is digging 2 and `resist-flag::IM_FIRE` is `IM_FIRE`.

### What Java does

- `priority::2` and `digging::2`: the default mode of `TerrainFeatureLexer.g4` has no rule for a colon on its own, so the second colon is
  a lexer error and the load stops.
- `resist-flag::IM_FIRE`: `R_FLAG_COLON` is there to drop a field after the flag. It matches the second colon and the rest of the line, so
  the flag is dropped too, the `resist_flag` rule finds no `R_FLAG`, and the load stops.
- `code::FLOOR` and `mimic::FLOOR` are not differences: both are `str` in C, which keeps the colon, so the lookup fails there too.

### Impact

- None on the shipped data: no line in `terrain.txt` has a second colon there. Only a hand-edited file reaches it.
- `race-flag:` and `uniques:` in `SummonLexer.g4` have the same difference, parked with the `strtok` helper in `Parked.md`.

## `UIEntryRendererGrammar.g4`, `UIEntryBaseGrammar.g4` and `UIEntryGrammar.g4`: a file with no records is a syntax error

Found 2026-12-27 during the `/onceover` of the `frontend/ui/` readers. [<span style="color:#006400">**CLOSED**</span> 26-12-27: rule `file` in all three grammars takes `*`, and the parsers are regenerated. Pinned by `anEmptyFileLoadsNothingAsInC` in `UIEntryRendererReaderTest`, `UIEntryBaseReaderTest` and `UIEntryReaderTest`. The bullets below describe the state before the fix.] The three grammars are under
`src/main/java/uk/co/jackoftradesltd/frontend/ui/`, in `entryrenderer/`, `entrybase/` and `entry/`.

- C accepts a file that is empty or holds only comments. `parse_file` (`datafile.c`) returns 0, `hatch_last_embryo` (`ui-entry.c`) has
  no embryo to hatch and returns 0, and `finish_parse_ui_entry_renderer` (`ui-entry-renderers.c`) loops over no renderers.
- Rule `file` in each grammar was `( ... )+ EOF`, so it needed at least one record. An empty file threw a `ParseCancellationException`
  and stopped the load.
- The `backend` grammars had the same difference and were changed to `*` (see the `SlayGrammar.g4` entry above, for example).
- None on the shipped data, where all three files have records.

## `UIEntryRendererGrammar.g4`: three directives are missing, the order is fixed and `code:` is required

Found 2026-09-29 and recorded in `docs/precis/260929.md`; moved here 2026-12-27. [<span style="color:#006400">**CLOSED**</span> 26-12-27: parked, in `Parked.md`. The bullets below are the detail, and the difference is still live.]

- C's `init_parse_ui_entry_renderer` (`ui-entry-renderers.c`) registers `combine`, `units` and `combined-renderer` as well as the seven
  directives the grammar has. It takes them in any order, and `finish_parse_ui_entry_renderer` skips a renderer whose `code:` was never
  given.
- `parse_renderer_name` reopens an existing renderer when a name is repeated, so the second block needs only the lines it changes.
- Rule `uiEntry` has no alternative for the three directives, wants `name`, `code`, `colors`, `labelcolors`, `symbols`, `ndigit` and
  `sign` in that order, and needs `code`. `UIEntryRendererParseRecord` has no fields for the three.
- `UIEntryRendererAssembler` does merge a repeated name, so only the grammar stands in the way of a second block with no `code:`.
- C's behaviour is pinned by `directivesAfterNameMayComeInAnyOrder`, `combineUnitsAndCombinedRendererDirectivesAreAccepted` and
  `aRepeatedNameMergesIntoOneRendererFieldByField`, all `@Disabled`; the Java refusal by
  `aRecordWithNoCodeIsRefusedHereWhereCLoadsIt`. All four are in `UIEntryRendererReaderTest`.
- None on the shipped data, which uses none of the three directives and writes the rest in this order.

## `UIEntryRendererLexer.g4`: palettes take only colour letters, and `ndigit:` only decimal digits

Found 2027-01-02 during `/port UIEntryRendererAssembler.java`. [<span style="color:#006400">**CLOSED**</span> 27-01-02: parked, in `Parked.md`, as "probably keep these, but need to confirm". The bullets below are the detail, and the difference is still live.]

- C's `parse_renderer_colors` and `parse_renderer_labelcolors` (`ui-entry-renderers.c`) read the palette as `str`, so any text loads.
  `color_char_to_attr` (`z-color.c`) makes a space dark and an unknown letter white. C's `ndigit:` is an `int`, which `parser_parse`
  (`parser.c`) reads with `strtol` in base 0, ignoring text after the number.
- `COLOURCHARS` is one or more of the 28 letters of `COLOUR_CODE` (`Colours.g4`), so `colors:wwxw`, `colors:ww w` and `colors: ww` are
  syntax errors that stop the load. `labelcolors:` is the same.
- A blank at the end of a palette is dropped with the line end, and the load goes on. With `colors:rr ` C's third colour is dark, and
  here it is the backend's default.
- `INTEGER` is decimal digits with an optional minus, so `ndigit:0x2`, `ndigit:+3` and `ndigit:3x` are syntax errors, where C reads 2,
  3 and 3. `UIEntryRendererAssembler` would read `0x2` as 2, so only the lexer stands in the way.
- Pinned by `aPaletteWithANonColourCharacterIsRefusedHereWhereCLoadsIt`, `aBlankAfterAPaletteIsDroppedHereWhereCReadsItAsDark` and
  `aHexSignedOrTrailedNdigitIsRefusedHereWhereCReadsIt` in `UIEntryRendererReaderTest`.
- None on the shipped data, where every palette is colour letters and the one `ndigit:` is 1.
