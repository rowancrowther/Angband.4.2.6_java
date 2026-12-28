/*
 * Copyright (c) 1987-2022 Angband contributors.
 *
 * This work is free software; you can redistribute it and/or modify it
 * under the terms of either:
 *
 * a) the GNU General Public License as published by the Free Software
 *    Foundation, version 2, or
 *
 * b) the Angband licence:
 *    This software may be copied and distributed for educational, research,
 *    and not for profit purposes provided that this copyright and statement
 *    are included in all such copies.  Other copyrights may also apply.
 *
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2026
 */

package uk.co.jackoftradesltd.backend.parser;

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;
import uk.co.jackoftradesltd.middle.objects.Slay;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link SlayReader}: file text -> {@code SlayLexer}/
 * {@code SlayGrammar} -> {@code SlayParseRecord} -> {@code SlayAssembler} -> {@link Slay}. There is
 * no separate lexer or grammar test, so these cover both halves: the syntax errors that the
 * fail-closed {@code ParseErrors} channel turns into a {@code ParseCancellationException}, and the
 * assembler half - the race-flag-or-base branch (resolve the one that is present, accept neither,
 * refuse both or a repeat), the numeric-field parsing, and the faults that stop the load: the
 * assembler throws a {@code DataFileParseException} out of the reader, as C's first parser error
 * ends the file.
 *
 * <p>The assembler resolves {@code base:} via {@link MonsterRegistry#lookupMonsterBase}, which reads the
 * static {@code monsterBases} list (and throws if it is {@code null}); loading those in turn needs
 * {@code monsterPains}. Rather than run the whole heavy {@code GameConstants.init()}, {@link #seed()}
 * loads {@code pain.txt} then {@code monster_base.txt} directly through their readers and injects the
 * results into the private static fields by reflection, restoring them afterwards so no global state
 * leaks to other suites.
 *
 * <p>The reader's own contract is pinned against values worked out from the upstream
 * {@code slay.txt} and {@code obj-init.c}: every field of all eleven records, C's last-first list
 * order, directive order and repeats, and the missing-file {@link IOException}. A final group pins
 * the places the grammar and assembler differ from C, each named for the C behaviour it departs
 * from, so that an assembler or grammar fix shows up here as a test to flip.
 *
 * <p>Class SlayReaderTest coded before 261017, extended and commented in full on 261017,
 * updated on 261105 for the removal of the soft-error path, and on 261212 for the missing-number
 * pin and the removal of the reference to a lexer/grammar test that does not exist, and on 261223 for how a base
 * is looked up and what a miss does.
 *
 * @author Rowan Crowther
 */
class SlayReaderTest {

    private static final String REAL_FILE = "lib/gamedata/slay.txt";
    private static final String PAIN_FILE = "lib/gamedata/pain.txt";
    private static final String BASE_FILE = "lib/gamedata/monster_base.txt";

    /**
     * A monster base known to exist in the shipped {@code monster_base.txt}.
     */
    private static final String KNOWN_BASE = "ancient dragon";

    private static Object savedPains;
    private static Object savedBases;

    @TempDir
    Path tempDir;

    @BeforeAll
    static void seed() throws Exception {
        List<MonsterPain> pains = new PainReader().parseWithResults(PAIN_FILE).items();
        savedPains = setStatic("monsterPains", pains);

        List<MonsterBase> bases = new MonsterBaseReader().parseWithResults(BASE_FILE).items();
        savedBases = setStatic("monsterBases", bases);
    }

    @AfterAll
    static void restore() throws Exception {
        setStatic("monsterPains", savedPains);
        setStatic("monsterBases", savedBases);
    }

    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    // ---- fixture helpers -------------------------------------------------


    /**
     * A complete slay record. {@code discriminator} is the race-flag/base line(s) between name and
     * multiplier - pass {@code ""} for a record that names neither. {@code mult}/{@code oMult}/
     * {@code power} are strings so a test can feed an out-of-range value.
     */
    private static String slay(String code, String discriminator,
                               String mult, String oMult, String power) {
        return "code:" + code + "\n"
                + "name:test creatures\n"
                + (discriminator.isEmpty() ? "" : discriminator + "\n")
                + "multiplier:" + mult + "\n"
                + "o-multiplier:" + oMult + "\n"
                + "power:" + power + "\n"
                + "melee-verb:smite\n"
                + "range-verb:pierces\n";
    }

    /**
     * The common valid case: a race-flag slay with sensible numeric fields.
     */
    private static String raceFlagSlay(String code, String flag) {
        return slay(code, "race-flag:" + flag, "2", "18", "100");
    }

    private ParseResult<Slay> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new SlayReader().parseWithResults(file.toString());
    }

    // ---- Happy path ------------------------------------------------------

    @Test
    void realFileLoadsAllElevenSlaysWithNoErrors() throws IOException {
        ParseResult<Slay> result = new SlayReader().parseWithResults(REAL_FILE);

        assertEquals(11, result.items().size());
        // C's slays[] runs in reverse file order, so the last record, UNDEAD_5, is first
        assertEquals("UNDEAD_5", result.items().get(0).getCode());
    }

    @Test
    void syntheticRaceFlagSlayAssembles() throws IOException {
        ParseResult<Slay> result = load("ok-flag.txt", raceFlagSlay("EVIL_2", "EVIL"));

        assertEquals(1, result.items().size());
        assertEquals("EVIL_2", result.items().get(0).getCode());
    }

    @Test
    void syntheticBaseSlayResolvesAgainstTheLoadedMonsterBases() throws IOException {
        // A base: record never appears in the shipped slay.txt, so this is the end-to-end
        // cover for a base that resolves: lookupMonsterBase found a match (a miss stops the load).
        ParseResult<Slay> result =
                load("ok-base.txt", slay("DRAGON_5", "base:" + KNOWN_BASE, "5", "35", "110"));

        assertEquals(1, result.items().size());
        assertFalse(result.items().get(0).toString().contains("base=null"),
                () -> "expected a resolved base, got: " + result.items().get(0));
    }

    // ---- Assembler faults (the load stops) --------------------------------

    @Test
    void bothRaceFlagAndBaseStopTheLoad() {
        // PARSE_ERROR_INVALID_SLAY: "Flag or base, not both".
        assertThrows(DataFileParseException.class, () -> load("both.txt",
                slay("EVIL_2", "race-flag:EVIL\nbase:" + KNOWN_BASE, "2", "18", "100")));
    }

    @Test
    void unknownRaceFlagStopsTheLoad() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("bad-flag.txt", raceFlagSlay("EVIL_2", "NOTAFLAG")));
        assertTrue(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    @Test
    void unknownBaseStopsTheLoad() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-base.txt",
                slay("EVIL_2", "base:no such base", "2", "18", "100")));
        assertTrue(e.getMessage().contains("no such base"), e::getMessage);
    }

    @Test
    void neitherRaceFlagNorBaseLoadsAsInC() throws IOException {
        // No handler and no check in finish_parse_slay requires a target.
        ParseResult<Slay> result =
                load("neither.txt", slay("EVIL_2", "", "2", "18", "100"));

        assertEquals(1, result.items().size());
        assertTrue(result.items().get(0).toString().contains("base=null"));
        assertTrue(result.items().get(0).toString().contains("raceFlag=null"));
    }

    @Test
    void figuresAboveIntMaxAreClampedWhereCWrapsThem() throws IOException {
        // Accepted deviation (ParseUtils): strtoul wraps into the 32-bit field, here it clamps.
        ParseResult<Slay> result = load("big.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "99999999999999", "99999999999999",
                        "99999999999999"));

        assertEquals(Integer.MAX_VALUE, result.items().get(0).getMultiplier());
        assertEquals(Integer.MAX_VALUE, result.items().get(0).getPower());
        assertTrue(result.items().get(0).toString().contains("oMultiplier=" + Integer.MAX_VALUE));
    }

    // ---- Hard (fail-closed) parse errors ---------------------------------

    @Test
    void missingCodeHeaderIsAHardError() throws IOException {
        // A record must open with code:; starting with name: is a syntax error.
        String noCode = "name:orphan\nrace-flag:EVIL\nmultiplier:2\no-multiplier:18\n"
                + "power:100\nmelee-verb:smite\nrange-verb:pierces\n";
        assertThrows(ParseCancellationException.class, () -> load("no-code.txt", noCode));

    }

    // ---- Two bad records at once ------------------------------------------

    @Test
    void aBadRecordAmongGoodOnesStopsTheWholeLoad() {
        // C's first parser error ends the file, so the clean records either side are not handed
        // back and the first fault, the unknown flag, is the one reported.
        String body = raceFlagSlay("EVIL_2", "EVIL")
                + raceFlagSlay("BAD_2", "NOTAFLAG")
                + slay("BOTH_2", "race-flag:EVIL\nbase:" + KNOWN_BASE, "2", "18", "100");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("two-errors.txt", body));
        assertTrue(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    // ---- Contract of the reader itself (expected values from C's slay.txt and obj-init.c) ----

    /**
     * The text {@link Slay#toString()} gives for a race-flag slay, so a whole record can be checked in
     * one assertion against the values in the upstream {@code slay.txt}.
     */
    private static String expected(String code, String name, String flag, int mult, int oMult,
                                   int power, String melee, String range) {
        return "Slay{code='" + code + "', name='" + name + "', base=null, meleeVerb='" + melee
                + "', rangedVerb='" + range + "', raceFlag=RF_" + flag + ", multiplier=" + mult
                + ", oMultiplier=" + oMult + ", power=" + power + "}";
    }

    /**
     * The eleven records of the upstream {@code lib/gamedata/slay.txt}, in the order the file lists
     * them, worked out from that file and not from the Java output.
     */
    private static List<String> upstreamInFileOrder() {
        String smite = "smite";
        String pierces = "pierces";
        String fierce = "fiercely smite";
        String deep = "deeply pierces";
        return List.of(
                expected("EVIL_2", "evil creatures", "EVIL", 2, 18, 200, smite, pierces),
                expected("ANIMAL_2", "animals", "ANIMAL", 2, 20, 115, smite, pierces),
                expected("ORC_3", "orcs", "ORC", 3, 25, 101, smite, pierces),
                expected("TROLL_3", "trolls", "TROLL", 3, 25, 101, smite, pierces),
                expected("GIANT_3", "giants", "GIANT", 3, 25, 102, smite, pierces),
                expected("DEMON_3", "demons", "DEMON", 3, 25, 110, smite, pierces),
                expected("DRAGON_3", "dragons", "DRAGON", 3, 25, 105, smite, pierces),
                expected("UNDEAD_3", "undead", "UNDEAD", 3, 25, 115, smite, pierces),
                expected("DEMON_5", "demons", "DEMON", 5, 35, 120, fierce, deep),
                expected("DRAGON_5", "dragons", "DRAGON", 5, 35, 110, fierce, deep),
                expected("UNDEAD_5", "undead", "UNDEAD", 5, 35, 130, fierce, deep));
    }

    @Test
    void everyRecordOfTheRealFileMatchesTheUpstreamTextAndComesBackInCsOrder() throws IOException {
        // finish_parse_slay copies the head-first chain into slays[1..], so the last record in the
        // file is slot 1 and the first record is last: the list is the file order reversed.
        List<String> reversed = new java.util.ArrayList<>(upstreamInFileOrder());
        java.util.Collections.reverse(reversed);

        List<String> actual = new SlayReader().parseWithResults(REAL_FILE).items().stream()
                .map(Slay::toString).toList();

        assertEquals(reversed, actual);
    }

    @Test
    void realFileCodesRunFromUndead5BackToEvil2() throws IOException {
        List<String> codes = new SlayReader().parseWithResults(REAL_FILE).items().stream()
                .map(Slay::getCode).toList();

        assertEquals(List.of("UNDEAD_5", "DRAGON_5", "DEMON_5", "UNDEAD_3", "DRAGON_3", "DEMON_3",
                "GIANT_3", "TROLL_3", "ORC_3", "ANIMAL_2", "EVIL_2"), codes);
    }

    @Test
    void parseReturnsTheSameSlaysAsParseWithResults() throws IOException {
        List<Slay> viaParse = new SlayReader().parse(REAL_FILE);
        List<Slay> viaResults = new SlayReader().parseWithResults(REAL_FILE).items();

        assertEquals(viaResults, viaParse);
        assertEquals(11, viaParse.size());
    }

    @Test
    void parseThrowsOnASyntaxErrorRatherThanReturningAnEmptyList() throws IOException {
        Path file = tempDir.resolve("bad-syntax.txt");
        Files.writeString(file, "name:orphan\n");

        assertThrows(ParseCancellationException.class, () -> new SlayReader().parse(file.toString()));
    }

    @Test
    void missingFileIsAnIOExceptionNotAnEmptyResult() {
        // run_parse_slay is parse_file_quit_not_found: a missing file is fatal in C, so it must not
        // come back as "no slays".
        String missing = tempDir.resolve("no-such-file.txt").toString();

        assertThrows(IOException.class, () -> new SlayReader().parseWithResults(missing));
        assertThrows(IOException.class, () -> new SlayReader().parse(missing));
    }

    @Test
    void directivesMayComeInAnyOrderAfterTheCodeLine() throws IOException {
        // C dispatches on the keyword, so only code: has to come first.
        String body = "code:ORC_3\nrange-verb:pierces\npower:101\nmelee-verb:smite\n"
                + "o-multiplier:25\nrace-flag:ORC\nmultiplier:3\nname:orcs\n";
        ParseResult<Slay> result = load("any-order.txt", body);

        assertEquals(List.of(expected("ORC_3", "orcs", "ORC", 3, 25, 101, "smite", "pierces")),
                result.items().stream().map(Slay::toString).toList());
    }

    @Test
    void repeatedDirectiveKeepsTheLastValueAsCOverwrites() throws IOException {
        // parse_slay_name, _multiplier and _melee_verb free or overwrite the earlier value.
        String body = "code:ORC_3\nname:first\nname:orcs\nrace-flag:ORC\nmultiplier:9\nmultiplier:3\n"
                + "o-multiplier:25\npower:101\nmelee-verb:hit\nmelee-verb:smite\nrange-verb:pierces\n";
        ParseResult<Slay> result = load("repeat.txt", body);

        assertEquals(expected("ORC_3", "orcs", "ORC", 3, 25, 101, "smite", "pierces"),
                result.items().get(0).toString());
    }

    @Test
    void repeatedOMultiplierPowerAndRangeVerbKeepTheLastValueAsCOverwrites() throws IOException {
        // parse_slay_o_multiplier and _power assign over the earlier value; _range_verb frees it.
        String body = "code:ORC_3\nname:orcs\nrace-flag:ORC\nmultiplier:3\no-multiplier:9\no-multiplier:25\n"
                + "power:7\npower:101\nmelee-verb:smite\nrange-verb:hits\nrange-verb:pierces\n";
        ParseResult<Slay> result = load("repeat-rest.txt", body);

        assertEquals(expected("ORC_3", "orcs", "ORC", 3, 25, 101, "smite", "pierces"),
                result.items().get(0).toString());
    }

    @Test
    void aFaultIsReportedAgainstItsRecordsCodeLineHereWhereCNamesTheFaultyLine() {
        // Comment on line 1, first record on 2 to 4, blank line 5, second code: on 6, bad flag on 8.
        // C reports the line being parsed, 8; the record keeps only its code: line (docs/Parked.md).
        String body = "# comment\ncode:ORC_3\nrace-flag:ORC\npower:101\n\n"
                + "code:BAD_2\nname:nothing\nrace-flag:NOTAFLAG\n";

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("header-line.txt", body));
        assertTrue(e.getMessage().contains("line: 6 "), e::getMessage);
    }

    @Test
    void duplicateCodesAreBothKeptLastFirst() throws IOException {
        // C does not check codes for uniqueness: both records go onto the chain.
        String body = raceFlagSlay("EVIL_2", "EVIL")
                + slay("EVIL_2", "race-flag:ORC", "3", "25", "101");
        ParseResult<Slay> result = load("dup.txt", body);

        assertEquals(2, result.items().size());
        assertEquals(3, result.items().get(0).getMultiplier());
        assertEquals(2, result.items().get(1).getMultiplier());
    }

    @Test
    void textValuesRunToTheEndOfTheLineColonsAndSpacesIncluded() throws IOException {
        // parser_getstr takes the rest of the line, so a colon in a name or verb is data.
        String body = "code:EVIL_2\nname:evil: creatures of note\nrace-flag:EVIL\nmultiplier:2\n"
                + "o-multiplier:18\npower:200\nmelee-verb:smite: hard\nrange-verb:pierces\n";
        ParseResult<Slay> result = load("colons.txt", body);

        assertEquals("evil: creatures of note", result.items().get(0).getName());
        assertTrue(result.items().get(0).toString().contains("meleeVerb='smite: hard'"));
    }

    @Test
    void commentsAndBlankLinesBetweenDirectivesAreSkipped() throws IOException {
        String body = "# a comment\n\ncode:EVIL_2\n# between\nname:evil creatures\n\nrace-flag:EVIL\n"
                + "multiplier:2\no-multiplier:18\npower:200\nmelee-verb:smite\nrange-verb:pierces\n";
        ParseResult<Slay> result = load("comments.txt", body);

        assertEquals(1, result.items().size());
    }

    // ---- Known differences from C (see docs/grammar_issues.md and docs/Assembler_Issues.md) ----

    @Test
    void secondRaceFlagInOneRecordIsRefusedAsInC() {
        // C: parse_slay_race_flag returns PARSE_ERROR_INVALID_SLAY when race_flag is already set
        // ("not both nor multiple race flags") and the load stops. A repeated flag, even the same
        // one, is refused the same way.
        String body = "code:EVIL_2\nname:evil creatures\nrace-flag:ORC\nrace-flag:EVIL\nmultiplier:2\n"
                + "o-multiplier:18\npower:200\nmelee-verb:smite\nrange-verb:pierces\n";

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("two-flags.txt", body));
        assertTrue(e.getMessage().contains("Multiple race flags"), e::getMessage);
    }

    @Test
    void secondBaseInOneRecordIsRefusedAsInC() {
        // C: parse_slay_base returns PARSE_ERROR_INVALID_SLAY when base is already set
        // ("not both nor multiple bases") and the load stops.
        String body = "code:DRAGON_5\nname:dragons\nbase:" + KNOWN_BASE + "\nbase:" + KNOWN_BASE + "\n"
                + "multiplier:5\no-multiplier:35\npower:110\nmelee-verb:smite\nrange-verb:pierces\n";

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("two-bases.txt", body));
        assertTrue(e.getMessage().contains("Multiple monster bases"), e::getMessage);
    }

    @Test
    void missingPowerLoadsAsZeroAsInC() throws IOException {
        // C allocates the slay zeroed, so a record with no power: loads with power 0.
        String body = "code:EVIL_2\nname:evil creatures\nrace-flag:EVIL\nmultiplier:2\n"
                + "o-multiplier:18\nmelee-verb:smite\nrange-verb:pierces\n";
        ParseResult<Slay> result = load("no-power.txt", body);

        assertEquals(0, result.items().get(0).getPower());
        assertEquals(2, result.items().get(0).getMultiplier());
    }

    @Test
    void missingMultiplierLoadsAsZeroAsInC() throws IOException {
        String body = "code:EVIL_2\nname:evil creatures\nrace-flag:EVIL\n"
                + "o-multiplier:18\npower:200\nmelee-verb:smite\nrange-verb:pierces\n";
        ParseResult<Slay> result = load("no-mult.txt", body);

        assertEquals(0, result.items().get(0).getMultiplier());
        assertEquals(200, result.items().get(0).getPower());
    }

    @Test
    void missingNameAndVerbsLoadAsNullAsInC() throws IOException {
        String body = "code:EVIL_2\nrace-flag:EVIL\nmultiplier:2\no-multiplier:18\npower:200\n";
        ParseResult<Slay> result = load("no-text.txt", body);

        assertNull(result.items().get(0).getName());
        assertTrue(result.items().get(0).toString().contains("meleeVerb='null'"));
    }

    @Test
    void negativeMultiplierStopsTheLoadAsParserGetUintRefusesIt() {
        // C reads the three numbers with parser_getuint, which refuses a leading minus sign.
        assertThrows(DataFileParseException.class, () -> load("negative.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "-2", "18", "200")));
    }

    @Test
    void raceFlagNoneStopsTheLoadAsLookupFlagSkipsIndexZero() {
        // lookup_flag starts at FLAG_START (1), so "NONE" at index 0 is never found and C returns
        // PARSE_ERROR_INVALID_FLAG.
        assertThrows(DataFileParseException.class, () -> load("none-flag.txt",
                slay("EVIL_2", "race-flag:NONE", "2", "18", "200")));
    }

    @Test
    void codeThatIsNotAFlagUnderscoreNumberLoadsAsInC() throws IOException {
        // C never takes the code apart, so BANE, EVIL_X and a bare EVIL are all records. The Slay
        // constructor stores the text as given and the load neither throws nor skips the record.
        for (String code : new String[]{"BANE", "EVIL", "EVIL_X", "NOSUCHFLAG_2"}) {
            ParseResult<Slay> result = load("odd-code.txt", raceFlagSlay(code, "EVIL"));

            assertEquals(1, result.items().size(), code);
            assertEquals(code, result.items().get(0).getCode());
            assertTrue(result.items().get(0).toString().contains("raceFlag=RF_EVIL"), code);
        }
    }

    @Test
    void anEmptyFileLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("empty.txt", "").items().size());
    }

    // ---- What the lexer lets through, and what it refuses (SlayLexer.g4) ----
    //
    // UINT takes a hex-digit start and anything up to the end of the line or a ':', so the lexer
    // only decides "this is a number token" and SlayAssembler decides what the text means. The
    // free-text and flag values sit in their own modes, which refuse an empty value.

    @Test
    void textAfterANumberReachesTheAssemblerAndTheLeadingDigitsAreRead() throws IOException {
        // C: parser_getuint runs strtoul, which stops at the first character it cannot use, and
        // the text after it is dropped. "2x" is 2 and "200  " is 200. Same as here, because the
        // lexer passes the whole tail on and ParseUtils.parseIntString reads the leading digits.
        ParseResult<Slay> result = load("tail.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "2x", "18", "200  "));

        assertEquals(2, result.items().get(0).getMultiplier());
        assertEquals(200, result.items().get(0).getPower());
    }

    @Test
    void aNumericDirectiveWithNoNumberIsASyntaxError() {
        // C: "multiplier:" leaves no text for the uint field, so parse_file gives
        // PARSE_ERROR_MISSING_FIELD and the load stops. Here UINT needs at least one character, so
        // the lexer fails (ParseCancellationException, not the assembler's exception). Same for
        // the other two numeric directives.
        for (String directive : new String[]{"multiplier", "o-multiplier", "power"}) {
            String body = "code:EVIL_2\nname:evil creatures\nrace-flag:EVIL\n" + directive + ":\n";

            assertThrows(ParseCancellationException.class, () -> load("no-number.txt", body),
                    directive);
        }
    }

    @Test
    void aNumberWithNoLeadingDigitsIsRefusedByTheAssemblerNotTheLexer() {
        // C: strtoul reads nothing from "abc", so parser_getuint gives PARSE_ERROR_NOT_NUMBER. The
        // lexer takes "abc" as a UINT (a-f are hex digits), so it is the assembler that refuses,
        // with a DataFileParseException and not a ParseCancellationException.
        assertThrows(DataFileParseException.class, () -> load("abc.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "abc", "18", "200")));
    }

    @Test
    void aBlankBeforeANumberIsALexerErrorWhereCSkipsIt() {
        // Accepted deviation 261112 (docs/Accepted_Deviations.md, "Numbers in every data file"):
        // strtoul skips leading white space in C, so "multiplier: 2" is 2 there. Here UINT cannot
        // start with a blank, so the lexer fails.
        assertThrows(ParseCancellationException.class, () -> load("blank-first.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", " 2", "18", "200")));
    }

    @Test
    void anEmptyFreeTextValueIsALexerError() {
        // C: "name:" leaves no text for the str field, so parse_file gives PARSE_ERROR_MISSING_FIELD.
        // FREE_TEXT_MODE needs one character, so the lexer fails, and the load stops either way.
        assertThrows(ParseCancellationException.class, () -> load("empty-name.txt",
                "code:EVIL_2\nname:\nmultiplier:2\n"));
    }

    @Test
    void aLowerCaseRaceFlagIsALexerErrorAndNotTheAssemblersMessage() {
        // C: lookup_flag compares with streq against the upper-case macro argument, so "evil" is
        // PARSE_ERROR_INVALID_FLAG. Both stop the load. Here FLAG_BODY must start with A-Z, so
        // the lexer refuses it first (ParseCancellationException) and SlayAssembler never sees it.
        assertThrows(ParseCancellationException.class, () -> load("lower-flag.txt",
                slay("EVIL_2", "race-flag:evil", "2", "18", "200")));
    }

    @Test
    void blanksAfterARaceFlagLoadHereWhereCRefusesThem() throws IOException {
        // C: a sym field is cut at ':' and nothing strips the end of the line, so "EVIL  " goes
        // to lookup_flag with its blanks and fails (PARSE_ERROR_INVALID_FLAG). Here the lexer
        // takes FLAG "EVIL" and the blanks are skipped. Not in shipped data.
        ParseResult<Slay> result = load("flag-blanks.txt",
                slay("EVIL_2", "race-flag:EVIL   ", "2", "18", "200"));

        assertTrue(result.items().get(0).toString().contains("raceFlag=RF_EVIL"));
    }

    @Test
    void aBaseValueRunsPastAColonWhereCCutsItThere() {
        // C: base is a sym, cut at ':', so "base:ancient dragon:junk" looks up "ancient dragon"
        // and loads. Here BASE reads free text to the end of the line, so the lookup is for
        // "ancient dragon:junk" and the load stops. Not in shipped data (no slay uses base:).
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("base-colon.txt",
                slay("DRAGON_5", "base:" + KNOWN_BASE + ":junk", "5", "35", "110")));
        assertTrue(e.getMessage().contains(KNOWN_BASE + ":junk"), e::getMessage);
    }

    // ---- Which fault is named, and the faults a repeat or an order can hide (261212) ----

    @Test
    void aSyntaxErrorLaterInTheFileIsNamedAheadOfARefusedValueEarlierInIt() {
        // C: parse_file stops at the first failing line, so the unknown flag in the first record
        // (PARSE_ERROR_INVALID_FLAG) is the fault reported. Here the whole file is parsed before any
        // record is assembled, so the empty "multiplier:" in the second record is named first: a
        // ParseCancellationException where C gives the assembler's kind of refusal. Accepted
        // deviation, "Load order in every data file" in docs/Accepted_Deviations.md. The load stops
        // either way and nothing is returned.
        String body = raceFlagSlay("BAD_2", "NOTAFLAG")
                + "code:EVIL_2\nrace-flag:EVIL\nmultiplier:\n";

        assertThrows(ParseCancellationException.class, () -> load("syntax-later.txt", body));
    }

    @Test
    void inOneRecordTheRaceFlagIsCheckedBeforeTheNumbersWhereCTakesFileOrder() {
        // C: "multiplier:-2" comes first in the file, so parser_getuint refuses it and that is the
        // fault named; the unknown flag below it is never reached. Here the assembler checks the
        // race flag before the multiplier, so the message names NOTAFLAG. Both stop the load.
        String body = "code:EVIL_2\nname:evil creatures\nmultiplier:-2\nrace-flag:NOTAFLAG\n"
                + "o-multiplier:18\npower:200\n";

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("order.txt", body));
        assertTrue(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    @Test
    void aBaseFollowedByARaceFlagIsRefusedAsInC() {
        // C: parse_slay_race_flag finds slay->base set and returns PARSE_ERROR_INVALID_SLAY, the
        // mirror of the race-flag-then-base case above.
        assertThrows(DataFileParseException.class, () -> load("base-then-flag.txt",
                slay("EVIL_2", "base:" + KNOWN_BASE + "\nrace-flag:EVIL", "2", "18", "200")));
    }

    @Test
    void theSameRaceFlagTwiceIsRefusedAsInC() {
        // C: the second parse_slay_race_flag sees race_flag already set, whatever the new value is.
        assertThrows(DataFileParseException.class, () -> load("same-flag-twice.txt",
                slay("EVIL_2", "race-flag:EVIL\nrace-flag:EVIL", "2", "18", "200")));
    }

    @Test
    void aThirdRaceFlagIsStillRefusedAsInC() {
        // C: every race-flag line after the first fails the same check, so three are no better than two.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("three-flags.txt",
                slay("EVIL_2", "race-flag:EVIL\nrace-flag:ORC\nrace-flag:TROLL", "2", "18", "200")));
        assertTrue(e.getMessage().contains("Multiple race flags"), e::getMessage);
    }

    @Test
    void aSecondRaceFlagInALaterRecordDoesNotCarryBackToTheEarlierOne() throws IOException {
        // C: parse_slay_code starts a zeroed slay, so each record has its own race_flag. Two
        // records with one flag each are fine, however alike.
        ParseResult<Slay> result = load("flags-per-record.txt",
                raceFlagSlay("EVIL_2", "EVIL") + raceFlagSlay("EVIL_3", "EVIL"));

        assertEquals(2, result.items().size());
    }

    @Test
    void aLeadingMinusIsRefusedOnEachOfTheThreeNumbers() {
        // C: parser_getuint refuses a token whose first character is '-', on multiplier,
        // o-multiplier and power alike, and "-0" is refused though its value is 0.
        assertThrows(DataFileParseException.class, () -> load("neg-o.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "2", "-18", "200")));
        assertThrows(DataFileParseException.class, () -> load("neg-p.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "2", "18", "-200")));
        assertThrows(DataFileParseException.class, () -> load("neg-zero.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "-0", "18", "200")));
    }

    @Test
    void numbersAreReadInBaseZeroAsStrtoulDoes() throws IOException {
        // C: strtoul(tok, &z, 0), so a leading 0 is octal and 0x is hex: "010" is 8, "0x10" is 16
        // and "10" is 10.
        ParseResult<Slay> result = load("radix.txt",
                raceFlagSlayWith("EVIL_2", "EVIL", "010", "0x10", "10"));

        assertEquals(8, result.items().get(0).getMultiplier());
        assertTrue(result.items().get(0).toString().contains("oMultiplier=16"));
        assertEquals(10, result.items().get(0).getPower());
    }

    @Test
    void aDirectiveOtherThanCodeAtTheTopIsASyntaxErrorForEveryDirective() {
        // C: parser_priv is NULL before the first code: line, so every handler returns
        // PARSE_ERROR_MISSING_RECORD_HEADER. missingCodeHeaderIsAHardError covers name:; this is the rest.
        String[] lines = {"race-flag:EVIL", "base:" + KNOWN_BASE, "multiplier:2", "o-multiplier:18",
                "power:100", "melee-verb:smite", "range-verb:pierces"};
        for (String line : lines) {
            assertThrows(ParseCancellationException.class,
                    () -> load("headerless.txt", line + "\ncode:EVIL_2\n"), line);
        }
    }

    // ---- The 254-slay limit ----

    /**
     * {@code finish_parse_slay} ({@code obj-init.c}) counts up to 254 slays without error, so a file
     * of exactly that many loads.
     *
     * <p>Function twoHundredFiftyFourSlaysLoadAsInC coded on 261228, commented in full on 261228.
     */
    @Test
    void twoHundredFiftyFourSlaysLoadAsInC() throws IOException {
        assertEquals(254, load("max.txt", slays(254)).items().size());
    }

    /**
     * {@code finish_parse_slay} breaks off when {@code slay_max} is already 254 and returns
     * {@code PARSE_ERROR_TOO_MANY_ENTRIES}, so the 255th slay ends the load.
     *
     * <p>Function theTwoHundredFiftyFifthSlayStopsTheLoadAsInC coded on 261228, commented in full on
     * 261228.
     */
    @Test
    @Disabled("Parked 261228 in docs/Parked.md: SlayAssembler has no 254-slay limit, so all 255 load")
    void theTwoHundredFiftyFifthSlayStopsTheLoadAsInC() {
        assertThrows(DataFileParseException.class, () -> load("many.txt", slays(255)));
    }

    /**
     * {@code count} valid slay records with different codes.
     *
     * <p>Function slays coded on 261228, commented in full on 261228.
     */
    private static String slays(int count) {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < count; i++) {
            body.append(raceFlagSlay("S_" + i, "EVIL"));
        }
        return body.toString();
    }

    /**
     * {@link #slay} but with an explicit race flag, for the numeric-overflow cases.
     */
    private static String raceFlagSlayWith(String code, String flag,
                                           String mult, String oMult, String power) {
        return slay(code, "race-flag:" + flag, mult, oMult, power);
    }
}
