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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link MonsterBaseReader}: file text -> {@code MonsterBaseLexer}/
 * {@code MonsterBaseGrammar} -> {@code MonsterBaseParseRecord} -> {@code MonsterBaseAssembler} ->
 * {@link MonsterBase}. Where {@code MonsterBaseGrammarTest} stops at the raw record, these pin the
 * assembler half - flag resolution, the {@code pain:} index being looked up in the loaded pain sets,
 * the glyph split, and the fatal errors C raises for each of them. The list comes back in C's chain
 * order, the reverse of file order.
 *
 * <p>The assembler resolves {@code pain:} via {@link MonsterRegistry#lookupMonsterPain}, which reads
 * the static {@code monsterPains} list normally populated during {@code GameConstants.init()}. That
 * full init is far too heavy for a unit test (and monster-base loading is not even wired into it
 * yet), so {@link #loadPainSets()} loads {@code pain.txt} directly through {@link PainReader} and
 * injects the result into the private static field by reflection, restoring it afterwards so no
 * global state leaks to other suites.
 *
 * <p>Test class MonsterBaseReaderTest coded before 261105, updated on 261105 for the removal of the
 * soft-error path, and on 261113 for the unordered directives (Stage 7a) and the blank-and-bar flag
 * separators (Stage 7d), and on 261211 for the missing-record-header pin and the removed-header
 * comments.
 *
 * @author Rowan Crowther
 */
class MonsterBaseReaderTest {

    private static final String REAL_FILE = "lib/gamedata/monster_base.txt";
    private static final String PAIN_FILE = "lib/gamedata/pain.txt";

    /**
     * The value {@code MonsterRegistry.monsterPains} held before this suite overwrote it.
     */
    private static Object savedMonsterPains;

    @TempDir
    Path tempDir;

    @BeforeAll
    static void loadPainSets() throws Exception {
        List<MonsterPain> pains = new PainReader().parseWithResults(PAIN_FILE).items();

        Field field = MonsterRegistry.class.getDeclaredField("monsterPains");
        field.setAccessible(true);
        savedMonsterPains = field.get(null);
        field.set(null, pains);
    }

    @AfterAll
    static void restorePainSets() throws Exception {
        Field field = MonsterRegistry.class.getDeclaredField("monsterPains");
        field.setAccessible(true);
        field.set(null, savedMonsterPains);
    }

    // ---- fixture helpers -------------------------------------------------


    private static String entry(String name, char glyph, int pain, String desc, String... flagLines) {
        StringBuilder sb = new StringBuilder("name:").append(name).append("\n")
                .append("glyph:").append(glyph).append("\n")
                .append("pain:").append(pain).append("\n");
        for (String f : flagLines) {
            sb.append("flags:").append(f).append("\n");
        }
        sb.append("desc:").append(desc).append("\n");
        return sb.toString();
    }

    private ParseResult<MonsterBase> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new MonsterBaseReader().parseWithResults(file.toString());
    }

    // ---- Happy path ------------------------------------------------------

    @Test
    void cleanLoadOfTheRealFileYieldsAll56Bases() throws IOException {
        ParseResult<MonsterBase> result = new MonsterBaseReader().parseWithResults(REAL_FILE);

        // Every one of the 56 bases resolves (all pain indices are 1..12), so the load is
        // completely error-free.
        assertEquals(56, result.items().size());
        // The list is in C's chain order, so the first record in the file is the last in the list.
        assertEquals("ancient dragon", result.items().get(55).getCodeName());
    }

    @Test
    void aWellFormedSyntheticRecordAssemblesWithNoErrors() throws IOException {
        ParseResult<MonsterBase> result =
                load("ok.txt", entry("orc", 'o', 3, "Orc", "ANIMAL | OPEN_DOOR"));

        assertEquals(1, result.items().size());
        assertEquals("orc", result.items().get(0).getCodeName());
    }

    // ---- Assembler fatal branches ----------------------------------------

    @Test
    void unknownRaceFlagIsAFatalLoadErrorAsInCsInvalidFlag() {
        // grab_flag fails, parse_mon_base_flags returns PARSE_ERROR_INVALID_FLAG and C's load stops.
        // The message names the bad flag, not the glyph, plus the record's line and the file.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("bad-flag.txt", entry("orc", 'o', 3, "Orc", "NOTAFLAG")));

        assertTrue(e.getMessage().contains("illegal monster race value: NOTAFLAG"), e::getMessage);
        assertTrue(e.getMessage().contains("starting at line: 1"), e::getMessage);
        assertTrue(e.getMessage().contains("bad-flag.txt"), e::getMessage);
    }

    @Test
    void theBadFlagInAListIsTheOneNamedEvenWhenGoodOnesComeFirst() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("bad-second.txt",
                        entry("orc", 'o', 3, "Orc", "ANIMAL | NOTAFLAG | EVIL")));

        assertTrue(e.getMessage().contains("illegal monster race value: NOTAFLAG"), e::getMessage);
    }

    /**
     * {@code NONE} is row 0 of {@code r_info_flags}, but {@code lookup_flag} in {@code datafile.c}
     * starts its search at {@code FLAG_START} (1), so it never reaches that row; {@code grab_flag}
     * returns {@code PARSE_ERROR_INVALID_FLAG} and C's load stops. Checked on 261218 by compiling
     * the real {@code lookup_flag} against {@code list-mon-race-flags.h}: {@code NONE} is refused,
     * {@code ANIMAL} is found.
     *
     * <p>Function theNoneFlagIsRefusedAsInC coded on 261218, commented in full on 261218 (renamed
     * and flipped from theNoneFlagIsAccepted, whose comment claimed C accepts it).
     */
    @Test
    void theNoneFlagIsRefusedAsInC() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("none-flag.txt", entry("orc", 'o', 3, "Orc", "NONE")));

        assertTrue(e.getMessage().contains("illegal monster race value: NONE"), e::getMessage);
    }

    /**
     * {@code flags:RF_ANIMAL} loads with {@code RF_ANIMAL} set, where C refuses it:
     * {@code r_info_flags} holds the bare names, so {@code lookup_flag} finds no {@code RF_ANIMAL}
     * row and {@code grab_flag} returns {@code PARSE_ERROR_INVALID_FLAG}. Accepted 261209: every
     * enum lookup takes the prefix as optional ({@code docs/Accepted_Deviations.md}). The lexer's
     * flag token takes only upper case, so only the prefix is pinned here. Until 261218
     * {@code MonsterBaseAssembler} built the name with {@code valueOf("RF_" + code)} and refused
     * the prefixed form, as C does.
     *
     * <p>Function anRfPrefixedFlagIsAcceptedHereWhereCRefusesIt coded on 261218, commented in full
     * on 261218.
     */
    @Test
    void anRfPrefixedFlagIsAcceptedHereWhereCRefusesIt() throws IOException {
        ParseResult<MonsterBase> result =
                load("rf-prefix.txt", entry("orc", 'o', 3, "Orc", "RF_ANIMAL | EVIL"));

        assertEquals(List.of("RF_ANIMAL", "RF_EVIL"), flagNamesOf(result.items().get(0)));
    }

    @Test
    void theMaxTerminatorIsNotAFlag() {
        // r_info_flags ends in NULL, not a "MAX" name, so grab_flag rejects it.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("max-flag.txt", entry("orc", 'o', 3, "Orc", "MAX")));

        assertTrue(e.getMessage().contains("illegal monster race value: MAX"), e::getMessage);
    }

    @Test
    void aLowerCaseFlagIsRejected() throws IOException {
        // lookup_flag compares names exactly, so "animal" is not ANIMAL. Whether the lexer or the
        // assembler refuses it, the load must stop.
        boolean rejected;
        try {
            load("lower-flag.txt", entry("orc", 'o', 3, "Orc", "animal"));
            rejected = false;
        } catch (DataFileParseException | ParseCancellationException e) {
            rejected = true;
        }
        assertTrue(rejected);
    }

    @Test
    void aBadFlagIsFatal() {
        // A bad flag throws DataFileParseException and ends the load.
        var record = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseParseRecord(
                "orc", "Orc", List.of("NOTAFLAG"), "o", "3", "Orc", 7);

        assertThrows(DataFileParseException.class,
                () -> new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseAssembler()
                        .assemble(List.of(record), "direct.txt"));
    }

    @Test
    void unknownPainIndexIsAFatalLoadError() {
        // Pain 99 is out of range, so lookupMonsterPain returns null. The assembler must throw, NOT
        // build a base with a null pain set.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("bad-pain.txt", entry("orc", 'o', 99, "Orc", "ANIMAL")));

        assertTrue(e.getMessage().contains("illegal pain value: 99"), e::getMessage);
    }

    @Test
    void overflowingPainIndexIsAFatalLoadErrorAsInC() {
        // C's strtoul gives a value far above z_info->mp_max (13), so parse_mon_base_pain returns
        // PARSE_ERROR_OUT_OF_BOUNDS. ParseUtils clamps the text to Integer.MAX_VALUE (the accepted
        // out-of-int-range deviation), which no loaded pain set carries, so the port refuses it too.
        String oversized = "name:orc\nglyph:o\npain:99999999999999999999\nflags:ANIMAL\ndesc:Orc\n";
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("overflow-pain.txt", oversized));

        assertTrue(e.getMessage().contains("illegal pain value: 99999999999999999999"), e::getMessage);
    }

    // ---- The reader against the upstream monster_base.txt ----------------

    /**
     * The pain set a base holds, read by reflection because {@code MonsterBase} has no accessor
     * for it yet.
     */
    private static int painIndexOf(MonsterBase base) throws Exception {
        Field field = MonsterBase.class.getDeclaredField("pain");
        field.setAccessible(true);
        MonsterPain pain = (MonsterPain) field.get(base);
        return pain == null ? -1 : pain.getPainIndex();
    }

    private static String descOf(MonsterBase base) throws Exception {
        Field field = MonsterBase.class.getDeclaredField("description");
        field.setAccessible(true);
        return (String) field.get(base);
    }

    /**
     * The in-game name a base holds, read by reflection because {@code MonsterBase} has no accessor
     * for it yet. It is the same text as the description, so a test that reads both is checking that
     * the two stay equal.
     *
     * <p>Function inGameNameOf coded on 261113, commented in full on 261113.
     */
    private static String inGameNameOf(MonsterBase base) throws Exception {
        Field field = MonsterBase.class.getDeclaredField("inGameName");
        field.setAccessible(true);
        return (String) field.get(base);
    }

    /**
     * The race flags a base holds, as sorted enum names, so a test can compare them without
     * depending on the order the flags were written in.
     *
     * <p>Function flagNamesOf coded on 261113, commented in full on 261113.
     */
    private static List<String> flagNamesOf(MonsterBase base) {
        return base.getFlags().toList().stream().map(Enum::name).sorted().toList();
    }

    @Test
    void theRealFileComesBackInCsReversedChainOrder() throws IOException {
        // C's parse_mon_base_name pushes each record on the head of rb_info, so C's chain starts
        // with Morgoth and ends with "ancient dragon". The expected names are the name: lines of
        // the data file, read from the bottom up.
        List<String> fileOrder = Files.readAllLines(Path.of(REAL_FILE)).stream()
                .filter(l -> l.startsWith("name:"))
                .map(l -> l.substring("name:".length()))
                .toList();

        List<String> actual = new MonsterBaseReader().parse(REAL_FILE).stream()
                .map(MonsterBase::getCodeName).toList();

        assertEquals(56, fileOrder.size());
        assertEquals(fileOrder.reversed(), actual);
        assertEquals("Morgoth", actual.get(0));
        assertEquals("ancient dragon", actual.get(55));
    }

    @Test
    void flagsLinesAccumulateIntoOneSetAsInCsParseMonBaseFlags() throws IOException {
        // "ancient dragon" in monster_base.txt has five flags: lines; parse_mon_base_flags ORs each
        // into rb->flags, so the base inherits all twelve codes.
        MonsterBase dragon = new MonsterBaseReader().parse(REAL_FILE).get(55);

        List<String> flags = dragon.getFlags().toList().stream().map(Enum::name).sorted().toList();
        assertEquals(List.of("RF_CLEAR_WEB", "RF_DRAGON", "RF_DROP_4", "RF_EVIL", "RF_FORCE_SLEEP",
                "RF_MOVE_BODY", "RF_NO_CONF", "RF_NO_HOLD", "RF_NO_SLEEP", "RF_POWERFUL", "RF_SMART",
                "RF_SPIRIT"), flags);
    }

    @Test
    void playerAndMorgothHaveNoFlagsLinesAndLoadWithAnEmptyFlagSet() throws IOException {
        // The only two templates in the file with no flags: line. C leaves rb->flags zeroed.
        List<MonsterBase> bases = new MonsterBaseReader().parse(REAL_FILE);

        // Chain order: Morgoth is first and player second.
        assertEquals("Morgoth", bases.get(0).getCodeName());
        assertEquals("player", bases.get(1).getCodeName());
        assertTrue(bases.get(0).getFlags().isEmpty());
        assertTrue(bases.get(1).getFlags().isEmpty());
    }

    @Test
    void firstAndLastPainSetsAreTheOnesTheFileNames() throws Exception {
        // "ancient dragon" has pain:1 and Morgoth has pain:12, the lowest and highest serials used.
        List<MonsterBase> bases = new MonsterBaseReader().parse(REAL_FILE);

        assertEquals(1, painIndexOf(bases.get(55)));
        assertEquals(12, painIndexOf(bases.get(0)));
    }

    @Test
    void repeatedDescLinesAreJoinedEndToEndLikeCsStringAppend() throws Exception {
        // parse_mon_base_desc does rb->text = string_append(rb->text, desc); string_append adds no
        // separator, so "ab" + "cd" is "abcd".
        String twoDescs = "name:orc\nglyph:o\npain:1\ndesc:ab\ndesc:cd\n";
        ParseResult<MonsterBase> result = load("two-desc.txt", twoDescs);

        assertEquals("abcd", descOf(result.items().get(0)));
    }

    @Test
    void aTemplateWithNoFlagsLinesLoadsWithAnEmptyFlagSet() throws IOException {
        String noFlags = "name:orc\nglyph:o\npain:1\ndesc:Orc\n";
        ParseResult<MonsterBase> result = load("no-flags.txt", noFlags);

        assertTrue(result.items().get(0).getFlags().isEmpty());
    }

    @Test
    void aBadRecordStopsTheWholeLoadAsInC() {
        // C stops at the first bad record and returns no table. The exception names the second
        // record's starting line: each entry here takes five lines, so the second starts on line 6.
        String body = entry("first", 'a', 1, "A", "ANIMAL")
                + entry("second", 'b', 1, "B", "NOTAFLAG")
                + entry("third", 'c', 1, "C", "EVIL");
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("skip.txt", body));

        assertTrue(e.getMessage().contains("starting at line: 6"), e::getMessage);
        assertTrue(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    @Test
    void duplicateNamesAreBothKeptWithTheLaterRecordFirstAsInCsChain() throws Exception {
        // C chains the second "orc" in front of the first, so lookup_monster_base("orc") answers the
        // LATER record. The list is [second, first], so a first-match search finds the later one.
        String body = entry("orc", 'o', 1, "First")
                + entry("orc", 'O', 2, "Second");
        ParseResult<MonsterBase> result = load("dup.txt", body);

        assertEquals(2, result.items().size());
        assertEquals("Second", descOf(result.items().get(0)));
        assertEquals("First", descOf(result.items().get(1)));
    }

    @Test
    void thePainSerialZeroIsFatalHereWhereCPointsAtTheBlankSlot() {
        // Accepted blank-slot deviation: pain_messages[0] is a blank record in C and parse_mon_base_pain
        // accepts 0 (0 < mp_max). The Java list holds only real records, and pain.txt has no serial 0.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("pain0.txt", entry("orc", 'o', 0, "Orc")));

        assertTrue(e.getMessage().contains("illegal pain value: 0"), e::getMessage);
    }

    @Test
    void aSupplementaryGlyphLeavesTheNarrowHalfAtNulWhileAnAsciiOneLeavesTheWideHalfAtZero()
            throws IOException {
        ParseResult<MonsterBase> result = load("both.txt", entry("narrow", 'n', 1, "N")
                        + "name:wide\nglyph:🐉\npain:1\ndesc:W\n");

        // Chain order: the wide record, second in the file, comes first.
        MonsterBase wide = result.items().get(0);
        MonsterBase narrow = result.items().get(1);
        assertEquals("wide", wide.getCodeName());
        assertEquals('\0', wide.getDefaultMonsterChar());
        assertEquals(0x1F409, wide.getWideMonsterChar());
        assertEquals('n', narrow.getDefaultMonsterChar());
        assertEquals(0, narrow.getWideMonsterChar());
    }

    @Test
    void aGlyphMessageNamesTheLineFileAndValue() {
        // Reached directly, as the grammar already refuses a two-character glyph.
        var record = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseParseRecord(
                "orc", "Orc", List.of(), "oo", "1", "Orc", 9);
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseAssembler()
                        .assemble(List.of(record), "direct.txt"));

        assertTrue(e.getMessage().contains("starting at line: 9"), e::getMessage);
        assertTrue(e.getMessage().contains("direct.txt"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal glyph value: oo"), e::getMessage);
    }

    /**
     * An empty in-game name or description is stored as {@code null}, the same as an absent one.
     * C's {@code desc} is a {@code str} field, which {@code parser_parse} refuses when empty
     * ({@code PARSE_ERROR_MISSING_FIELD}), so C's {@code text} is either NULL or holds text; the
     * grammar refuses a bare {@code desc:} too, so this branch is reached only with a record built
     * directly.
     *
     * <p>Function anEmptyDescIsStoredAsNullLikeAnAbsentOne coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void anEmptyDescIsStoredAsNullLikeAnAbsentOne() throws Exception {
        var record = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseParseRecord(
                "orc", "", List.of(), "", "", "", 4);
        List<MonsterBase> bases = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseAssembler()
                .assemble(List.of(record), "direct.txt");

        assertNull(inGameNameOf(bases.get(0)));
        assertNull(descOf(bases.get(0)));
    }

    @Test
    void aMissingFileThrows() {
        assertThrows(IOException.class,
                () -> new MonsterBaseReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    @Test
    void parseReturnsTheSameBasesAsParseWithResults() throws IOException {
        List<MonsterBase> viaParse = new MonsterBaseReader().parse(REAL_FILE);
        List<MonsterBase> viaResults = new MonsterBaseReader().parseWithResults(REAL_FILE).items();

        assertEquals(viaResults.stream().map(MonsterBase::getCodeName).toList(),
                viaParse.stream().map(MonsterBase::getCodeName).toList());
    }

    // ---- Places the grammar or assembler differs from C ------------------

    @Test
    void aGlyphOfTwoCharactersIsAHardErrorAsInCsFieldTooLong() throws IOException {
        // parser_parse for a "char" field refuses text after the first character unless it is the
        // field separator (PARSE_ERROR_FIELD_TOO_LONG). Both sides reject; C reports it as a
        // parser error, the grammar as a syntax error.
        String body = "name:orc\nglyph:oo\npain:1\ndesc:Orc\n";
        assertThrows(ParseCancellationException.class, () -> load("glyph2.txt", body));

    }

    /**
     * Each of {@code parse_mon_base_glyph}, {@code parse_mon_base_pain}, {@code parse_mon_base_flags}
     * and {@code parse_mon_base_desc} in {@code mon-init.c} returns
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER} when no {@code name:} line has opened a record yet,
     * and C's load stops. The grammar has no record to put the directive in, so each one is a syntax
     * error, thrown from {@code MonsterBaseReader.extract} before the assembler runs.
     *
     * <p>Function aDirectiveBeforeAnyNameIsAHardErrorAsInCsMissingRecordHeader coded on 261211,
     * commented in full on 261211.
     */
    @Test
    void aDirectiveBeforeAnyNameIsAHardErrorAsInCsMissingRecordHeader() {
        for (String directive : List.of("glyph:o", "pain:1", "flags:ANIMAL", "desc:Orc")) {
            String body = directive + "\nname:orc\nglyph:o\npain:1\ndesc:Orc\n";
            assertThrows(ParseCancellationException.class, () -> load("no-header.txt", body),
                    "C refuses " + directive + " before any name: but the port loaded it");
        }
    }

    /**
     * C declares {@code flags} as {@code ?str}, so {@code parse_mon_base_flags} returns
     * {@code PARSE_ERROR_NONE} for an empty value and the base keeps no flags. A lone blank after the
     * colon is a value, and {@code strtok(flags, " |")} splits it into no names, with the same result.
     *
     * <p>Function anEmptyFlagsValueLoadsWithNoFlagsAsInC coded on 261113, commented in full on
     * 261113 (renamed and flipped from anEmptyFlagsValueIsAHardErrorHereWhereCAcceptsIt on 261113).
     */
    @Test
    void anEmptyFlagsValueLoadsWithNoFlagsAsInC() throws IOException {
        for (String value : List.of("", " ")) {
            String body = "name:orc\nglyph:o\npain:1\nflags:" + value + "\ndesc:Orc\n";
            ParseResult<MonsterBase> result = load("empty-flags.txt", body);

            assertEquals(1, result.items().size(), "flags:[" + value + "]");
            assertTrue(result.items().get(0).getFlags().isEmpty(), "flags:[" + value + "]");
        }
    }

    /**
     * {@code parse_mon_base_flags} splits the value with {@code strtok(flags, " |")}, so the
     * delimiters are a blank or a bar and any run of them counts as one. A blank on its own, several
     * blanks, a bar with any number of blanks either side, and runs of bars all separate the same two
     * names, and a bar or blank after the last name adds nothing.
     *
     * <p>Function aFlagListSplitOnAnyRunOfBlanksAndBarsLoadsAsInC coded on 261113, commented in full
     * on 261113 (renamed and flipped from spaceSeparatedFlagsAreAHardErrorHereWhereCSplitsOnSpaceToo
     * on 261113).
     */
    @Test
    void aFlagListSplitOnAnyRunOfBlanksAndBarsLoadsAsInC() throws IOException {
        for (String separator : List.of(" ", "    ", "|", " | ", "||", " |  ", "  |  ", " | | ",
                "| |", " |  | ")) {
            String body = "name:orc\nglyph:o\npain:1\nflags:ANIMAL" + separator + "EVIL\ndesc:Orc\n";
            ParseResult<MonsterBase> result = load("separators.txt", body);

            assertEquals(List.of("RF_ANIMAL", "RF_EVIL"), flagNamesOf(result.items().get(0)),
                    "separator [" + separator + "]");
        }
        for (String tail : List.of("|", " |", " | ", " ")) {
            String body = "name:orc\nglyph:o\npain:1\nflags:ANIMAL" + tail + "\ndesc:Orc\n";
            ParseResult<MonsterBase> result = load("tails.txt", body);

            assertEquals(List.of("RF_ANIMAL"), flagNamesOf(result.items().get(0)),
                    "tail [" + tail + "]");
        }
    }

    /**
     * Each {@code parse_mon_base_*} handler needs only the record header, so C takes {@code pain:}
     * before {@code glyph:} and any other order.
     *
     * <p>Function directivesOutOfOrderLoadAsInC coded on 261113, commented in full on 261113
     * (renamed and flipped from directivesOutOfOrderAreAHardErrorHereWhereCTakesAnyOrder on 261113).
     */
    @Test
    void directivesOutOfOrderLoadAsInC() throws Exception {
        ParseResult<MonsterBase> result =
                load("order.txt", "name:orc\npain:1\nglyph:o\ndesc:Orc\n");

        MonsterBase base = result.items().get(0);
        assertEquals('o', base.getDefaultMonsterChar());
        assertEquals(1, painIndexOf(base));
        assertEquals("Orc", descOf(base));
    }

    /**
     * C's {@code mem_zalloc} leaves {@code d_char} at 0 when {@code glyph:} is absent, and the load
     * goes on. Both halves of the port's glyph stay at zero.
     *
     * <p>Function aTemplateWithNoGlyphLoadsWithGlyphZeroAsInC coded on 261113, commented in full on
     * 261113 (renamed and flipped from aTemplateWithNoGlyphIsAHardErrorHereWhereCLeavesTheGlyphZero
     * on 261113).
     */
    @Test
    void aTemplateWithNoGlyphLoadsWithGlyphZeroAsInC() throws IOException {
        ParseResult<MonsterBase> result = load("no-glyph.txt", "name:orc\npain:1\ndesc:Orc\n");

        MonsterBase base = result.items().get(0);
        assertEquals('\0', base.getDefaultMonsterChar());
        assertEquals(0, base.getWideMonsterChar());
    }

    /**
     * C requires no directive after {@code name:}: {@code parse_mon_base_desc} runs only when a
     * {@code desc:} line is present, so a base without one keeps the NULL {@code text} that
     * {@code mem_zalloc} gave it. The port holds {@code null} for the description and for the
     * in-game name, which C's one {@code text} member fills.
     *
     * <p>Function aTemplateWithNoDescLoadsWithANullDescriptionAsInC coded on 261113, commented in
     * full on 261113 (renamed and flipped from aTemplateMissingItsDescIsAHardError on 261113, then
     * from aTemplateWithNoDescLoadsWithAnEmptyDescriptionHereWhereCLeavesTheTextNull on 261113 once
     * the grammar and the assembler passed an absent desc through as null).
     */
    @Test
    void aTemplateWithNoDescLoadsWithANullDescriptionAsInC() throws Exception {
        ParseResult<MonsterBase> result =
                load("no-desc.txt", "name:orc\nglyph:o\npain:3\nflags:ANIMAL\n");

        assertEquals(1, result.items().size());
        assertNull(descOf(result.items().get(0)));
        assertNull(inGameNameOf(result.items().get(0)));
    }

    /**
     * C's {@code parse_mon_base_name} allocates a zeroed record and none of the other handlers is
     * required, so a base of a name alone is legal: no flags, glyph 0, no pain set and no text.
     *
     * <p>Function aNameOnlyRecordLoadsWithEveryOtherFieldAbsentAsInC coded on 261113, commented in
     * full on 261113, updated on 261113 once an absent desc became null.
     */
    @Test
    void aNameOnlyRecordLoadsWithEveryOtherFieldAbsentAsInC() throws Exception {
        ParseResult<MonsterBase> result = load("name-only.txt", "name:orc\n");

        assertEquals(1, result.items().size());
        MonsterBase base = result.items().get(0);
        assertEquals("orc", base.getCodeName());
        assertTrue(base.getFlags().isEmpty());
        assertEquals('\0', base.getDefaultMonsterChar());
        assertEquals(0, base.getWideMonsterChar());
        assertEquals(-1, painIndexOf(base), "no pain set");
        assertNull(descOf(base));
        assertNull(inGameNameOf(base));
    }

    /**
     * {@code parse_mon_base_pain} is the only handler that sets the record's pain set, so a base
     * with no {@code pain:} line keeps the NULL that {@code mem_zalloc} gave it. The port holds a
     * {@code null} pain set, and the rest of the record loads as written.
     *
     * <p>Function anAbsentPainLeavesThePainSetNullAsInC coded on 261113, commented in full on
     * 261113.
     */
    @Test
    void anAbsentPainLeavesThePainSetNullAsInC() throws Exception {
        ParseResult<MonsterBase> result =
                load("no-pain.txt", "name:orc\nglyph:o\nflags:ANIMAL\ndesc:Orc\n");

        MonsterBase base = result.items().get(0);
        assertEquals(-1, painIndexOf(base), "no pain set");
        assertEquals('o', base.getDefaultMonsterChar());
        assertEquals(List.of("RF_ANIMAL"), flagNamesOf(base));
        assertEquals("Orc", descOf(base));
    }

    /**
     * A file with no record at all loads in C and leaves {@code rb_info} empty: an empty file, or
     * one of comments and blank lines, gives no bases.
     *
     * <p>Function anEmptyOrCommentOnlyFileLoadsNoBasesAsInC coded on 261113, commented in full on
     * 261113.
     */
    @Test
    void anEmptyOrCommentOnlyFileLoadsNoBasesAsInC() throws IOException {
        for (String body : List.of("", "\n", "# nothing here\n", "# one\n\n# two\n")) {
            assertTrue(load("no-records.txt", body).items().isEmpty(), "file [" + body + "]");
        }
    }

    /**
     * {@code parse_mon_base_desc} appends each {@code desc:} line to the record's text with
     * {@code string_append}, whatever other directive sits between them, so a {@code desc:} split
     * by a {@code flags:} line still reads {@code abcd}. The {@code flags:} line is kept as well.
     *
     * <p>Function aDescSplitByAnotherDirectiveIsJoinedEndToEndAsInC coded on 261113, commented in
     * full on 261113.
     */
    @Test
    void aDescSplitByAnotherDirectiveIsJoinedEndToEndAsInC() throws Exception {
        ParseResult<MonsterBase> result = load("split-desc.txt",
                "name:orc\nglyph:o\npain:1\ndesc:ab\nflags:ANIMAL\ndesc:cd\n");

        MonsterBase base = result.items().get(0);
        assertEquals("abcd", descOf(base));
        assertEquals(List.of("RF_ANIMAL"), flagNamesOf(base));
    }

    /**
     * {@code parse_mon_base_glyph} and {@code parse_mon_base_pain} each overwrite the field they
     * set, so the last {@code glyph:} and the last {@code pain:} in a record win.
     *
     * <p>Function aRepeatedGlyphOrPainKeepsTheLastAsInC coded on 261113, commented in full on
     * 261113.
     */
    @Test
    void aRepeatedGlyphOrPainKeepsTheLastAsInC() throws Exception {
        ParseResult<MonsterBase> result = load("repeats.txt",
                "name:orc\nglyph:o\nglyph:p\npain:1\npain:2\ndesc:Orc\n");

        MonsterBase base = result.items().get(0);
        assertEquals('p', base.getDefaultMonsterChar());
        assertEquals(2, painIndexOf(base));
    }

    /**
     * {@code strtok(flags, " |")} skips delimiters at the start of the value as well as between
     * names, so C reads {@code flags: ANIMAL}, {@code flags:|ANIMAL} and {@code flags: | ANIMAL} as the
     * one flag. The {@code flags} rule takes a flag, or a run of delimiters with no flag, straight
     * after {@code flags:}, but not a delimiter followed by a flag, so each of these is a syntax
     * error. This is an accepted deviation, recorded in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Function aBlankOrBarBeforeTheFirstFlagIsAHardErrorHereWhereCSkipsIt coded on 261113,
     * commented in full on 261113, updated on 261113 once a list of delimiters alone was accepted.
     */
    @Test
    void aBlankOrBarBeforeTheFirstFlagIsAHardErrorHereWhereCSkipsIt() {
        for (String lead : List.of(" ", "  ", "|", "||", " | ", " | | ")) {
            String body = "name:orc\nglyph:o\npain:1\nflags:" + lead + "ANIMAL\ndesc:Orc\n";
            assertThrows(ParseCancellationException.class, () -> load("lead.txt", body),
                    "lead [" + lead + "]");
        }
    }

    /**
     * A value of nothing but bars and blanks splits into no names in C, as an empty value does, and
     * the base keeps no flags. The {@code flags} rule takes a run of delimiters with no flag, so each
     * of these loads with an empty flag set.
     *
     * <p>Function aFlagListOfOnlyBarsLoadsWithNoFlagsAsInC coded on 261113, commented in full on
     * 261113 (renamed and flipped from aFlagListOfOnlyBarsIsAHardErrorHereWhereCReadsNoFlags on
     * 261113).
     */
    @Test
    void aFlagListOfOnlyBarsLoadsWithNoFlagsAsInC() throws IOException {
        for (String value : List.of("|", "||", " |", "| ", " | ", " | |", "|  |", "  |  | ")) {
            String body = "name:orc\nglyph:o\npain:1\nflags:" + value + "\ndesc:Orc\n";
            ParseResult<MonsterBase> result = load("only-bars.txt", body);

            assertEquals(1, result.items().size(), "value [" + value + "]");
            assertTrue(result.items().get(0).getFlags().isEmpty(), "value [" + value + "]");
        }
    }

    /**
     * C reads a last line that has no newline after it: {@code file_getl} returns an unterminated
     * final line of at least one character, and {@code parse_file} hands it to {@code parser_parse}.
     * The flag list is closed by {@code FLAG_EOL} or by end of file, so a {@code flags:} line at the
     * very end of the file loads whatever its value, and a value of delimiters alone loads with no
     * flags.
     *
     * <p>Function aFlagsLineWithNoFinalNewlineLoadsAsInC coded on 261113, commented in full on
     * 261113 (renamed and flipped from aFlagsLineWithNoFinalNewlineIsAHardErrorHereWhereCReadsIt on
     * 261113).
     */
    @Test
    void aFlagsLineWithNoFinalNewlineLoadsAsInC() throws IOException {
        record Case(String last, List<String> flags) {}
        for (Case c : List.of(
                new Case("flags:ANIMAL", List.of("RF_ANIMAL")),
                new Case("flags:ANIMAL | EVIL", List.of("RF_ANIMAL", "RF_EVIL")),
                new Case("flags:ANIMAL EVIL", List.of("RF_ANIMAL", "RF_EVIL")),
                new Case("flags:ANIMAL ", List.of("RF_ANIMAL")),
                new Case("flags:ANIMAL | |", List.of("RF_ANIMAL")),
                new Case("flags:", List.of()),
                new Case("flags: ", List.of()),
                new Case("flags:|", List.of()),
                new Case("flags: | |", List.of()))) {
            String body = "name:orc\nglyph:o\npain:1\n" + c.last();
            ParseResult<MonsterBase> result = load("flags-eof.txt", body);

            assertEquals(1, result.items().size(), "last line [" + c.last() + "]");
            assertEquals(c.flags(), flagNamesOf(result.items().get(0)), "last line [" + c.last() + "]");
        }
    }

    /**
     * The other half of {@link #aFlagsLineWithNoFinalNewlineLoadsAsInC}: every other directive loads
     * as the last line with no newline, as in C. Before the flag list accepted end of file in place
     * of its newline token, it was the only one refused.
     *
     * <p>Function aLastLineOfAnyOtherDirectiveNeedsNoFinalNewlineAsInC coded on 261113, commented
     * in full on 261113, updated on 261113 once the flag list accepted end of file.
     */
    @Test
    void aLastLineOfAnyOtherDirectiveNeedsNoFinalNewlineAsInC() throws Exception {
        assertEquals(1, load("eof-name.txt", "name:orc").items().size());

        MonsterBase glyphLast = load("eof-glyph.txt", "name:orc\nglyph:o").items().get(0);
        assertEquals('o', glyphLast.getDefaultMonsterChar());

        MonsterBase painLast = load("eof-pain.txt", "name:orc\nglyph:o\npain:1").items().get(0);
        assertEquals(1, painIndexOf(painLast));

        MonsterBase descLast = load("eof-desc.txt", "name:orc\nglyph:o\npain:1\ndesc:Orc").items().get(0);
        assertEquals("Orc", descOf(descLast));
    }

    /**
     * C reads {@code pain:} with {@code strtoul(tok, &z, 0)}, base 0, so {@code 010} is octal 8 and picks
     * the set with serial 8, not the one with serial 10.
     *
     * <p>Function aLeadingZeroPainIsReadAsOctalAsInC coded on 261112, commented in full on 261112
     * (renamed and flipped from aLeadingZeroPainIsReadAsDecimalHereWhereCReadsOctal on 261112).
     */
    @Test
    void aLeadingZeroPainIsReadAsOctalAsInC() throws Exception {
        String body = entry("orc", 'o', 1, "Orc").replace("pain:1", "pain:010");
        ParseResult<MonsterBase> result = load("octal.txt", body);

        assertEquals(8, painIndexOf(result.items().get(0)));
    }

    /**
     * C refuses a {@code uint} token that starts with {@code -} as {@code PARSE_ERROR_NOT_NUMBER}. The
     * assembler refuses it first, by name, before any lookup of the set.
     *
     * <p>Function aNegativePainIsAFatalLoadErrorAsInC coded on 261112, commented in full on 261112
     * (renamed and flipped from aNegativePainIsAFatalLoadErrorHereWhereCRejectsItAsNotANumber on 261112).
     */
    @Test
    void aNegativePainIsAFatalLoadErrorAsInC() {
        String body = entry("orc", 'o', 1, "Orc").replace("pain:1", "pain:-1");
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("neg-pain.txt", body));

        assertTrue(e.getMessage().contains("illegal negative pain value: -1"), e::getMessage);
    }

    @Test
    void aPainSerialBeyondTheLoadedSetsIsAFatalLoadErrorAsInCsOutOfBounds() {
        // parse_mon_base_pain returns PARSE_ERROR_OUT_OF_BOUNDS when pain_idx >= z_info->mp_max.
        // pain.txt's highest serial is 12, so mp_max is 13 and 13 is the first rejected value.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("pain13.txt", entry("orc", 'o', 13, "Orc")));

        assertTrue(e.getMessage().contains("illegal pain value: 13"), e::getMessage);
    }

    @Test
    void theHighestPainSerialInPainTxtIsAccepted() throws Exception {
        ParseResult<MonsterBase> result =
                load("pain12.txt", entry("orc", 'o', 12, "Orc"));

        assertEquals(12, painIndexOf(result.items().get(0)));
    }

    @Test
    void aGlyphOutsideTheBasicMultilingualPlaneIsKeptWholeInTheWideHalf() throws IOException {
        // d_char is a wchar_t, which holds U+1F600, so C loads the record. A Java char does not hold
        // it, so the port keeps it in the wide half and leaves the narrow half at '\0'.
        String body = "name:orc\nglyph:😀\npain:1\ndesc:Orc\n";
        ParseResult<MonsterBase> result = load("astral.txt", body);

        assertEquals(1, result.items().size());
        MonsterBase base = result.items().get(0);
        assertTrue(base.isWideChar());
        assertEquals(0x1F600, base.getWideMonsterChar());
        assertEquals('\0', base.getDefaultMonsterChar());
    }

    @Test
    void anIndentedDirectiveLoadsAsInC() throws IOException {
        // parser_parse skips leading isspace before reading the directive, and so does the INDENT rule.
        ParseResult<MonsterBase> result = load("indent.txt", "name:orc\n  glyph:o\npain:1\ndesc:Orc\n");

        assertEquals('o', result.items().get(0).getDefaultMonsterChar());
    }

    /**
     * {@code parse_mon_base_flags} ORs each {@code flags:} line into the base's flag set, whatever
     * other directive sits between them, so three {@code flags:} lines split by {@code glyph:} and
     * {@code pain:} give one union of all four codes.
     *
     * <p>Function flagsLinesSplitByOtherDirectivesAccumulateAsInC coded on 261119, commented in
     * full on 261119.
     */
    @Test
    void flagsLinesSplitByOtherDirectivesAccumulateAsInC() throws Exception {
        ParseResult<MonsterBase> result = load("split-flags.txt",
                "name:orc\nflags:EVIL\nglyph:o\nflags:ANIMAL | UNDEAD\npain:2\nflags:SMART\ndesc:Orc\n");

        MonsterBase base = result.items().get(0);
        assertEquals(List.of("RF_ANIMAL", "RF_EVIL", "RF_SMART", "RF_UNDEAD"), flagNamesOf(base));
        assertEquals('o', base.getDefaultMonsterChar());
        assertEquals(2, painIndexOf(base));
        assertEquals("Orc", descOf(base));
    }

    /**
     * Three {@code desc:} lines, each separated from the next by a different directive, still join
     * end to end in file order, as {@code string_append} does. {@code aDescSplitByAnotherDirective
     * IsJoinedEndToEndAsInC} pins the two-line case; this one pins a run of three with two kinds of
     * directive between them.
     *
     * <p>Function aDescSplitThreeWaysByDifferentDirectivesIsJoinedInFileOrderAsInC coded on
     * 261119, commented in full on 261119.
     */
    @Test
    void aDescSplitThreeWaysByDifferentDirectivesIsJoinedInFileOrderAsInC() throws Exception {
        ParseResult<MonsterBase> result = load("three-desc.txt",
                "name:orc\ndesc:ab\nglyph:o\ndesc:cd\nflags:EVIL\ndesc:ef\npain:1\n");

        MonsterBase base = result.items().get(0);
        assertEquals("abcdef", descOf(base));
        assertEquals(List.of("RF_EVIL"), flagNamesOf(base));
        assertEquals('o', base.getDefaultMonsterChar());
        assertEquals(1, painIndexOf(base));
    }

    /**
     * The last {@code glyph:} and the last {@code pain:} win even when other directives sit between
     * the repeats; {@code aRepeatedGlyphOrPainKeepsTheLastAsInC} only pins repeats written side by
     * side.
     *
     * <p>Function aRepeatedGlyphOrPainSplitByOtherDirectivesKeepsTheLastAsInC coded on 261119,
     * commented in full on 261119.
     */
    @Test
    void aRepeatedGlyphOrPainSplitByOtherDirectivesKeepsTheLastAsInC() throws Exception {
        ParseResult<MonsterBase> result = load("split-repeats.txt",
                "name:orc\nglyph:o\npain:1\nglyph:p\ndesc:Orc\npain:2\nflags:EVIL\nglyph:q\n");

        MonsterBase base = result.items().get(0);
        assertEquals('q', base.getDefaultMonsterChar());
        assertEquals(2, painIndexOf(base));
        assertEquals("Orc", descOf(base));
        assertEquals(List.of("RF_EVIL"), flagNamesOf(base));
    }

    /**
     * Each record is read on its own: directives in a different order in each of two records, and
     * a record that leaves directives out, give each its own values with nothing carried over from
     * the record before. The list is in C's chain order, last record first.
     *
     * <p>Function everyRecordTakesItsDirectivesInItsOwnOrderAsInC coded on 261119, commented in
     * full on 261119.
     */
    @Test
    void everyRecordTakesItsDirectivesInItsOwnOrderAsInC() throws Exception {
        ParseResult<MonsterBase> result = load("two-orders.txt",
                "name:a\nglyph:a\npain:1\nflags:EVIL\ndesc:A\n"
                        + "name:b\ndesc:B\nflags:ANIMAL\nglyph:b\npain:2\n"
                        + "name:c\nglyph:c\n");

        List<MonsterBase> bases = result.items();
        assertEquals(List.of("c", "b", "a"),
                bases.stream().map(MonsterBase::getCodeName).toList());

        MonsterBase a = bases.get(2);
        assertEquals('a', a.getDefaultMonsterChar());
        assertEquals(1, painIndexOf(a));
        assertEquals("A", descOf(a));
        assertEquals(List.of("RF_EVIL"), flagNamesOf(a));

        MonsterBase b = bases.get(1);
        assertEquals('b', b.getDefaultMonsterChar());
        assertEquals(2, painIndexOf(b));
        assertEquals("B", descOf(b));
        assertEquals(List.of("RF_ANIMAL"), flagNamesOf(b));

        MonsterBase c = bases.get(0);
        assertEquals('c', c.getDefaultMonsterChar());
        assertTrue(c.getFlags().isEmpty());
        assertNull(descOf(c));
    }

    /**
     * {@code name}, {@code glyph}, {@code pain} and {@code desc} are all required fields in C
     * ({@code name str}, {@code glyph char}, {@code pain uint}, {@code desc str}; only {@code flags}
     * is {@code ?str}), so {@code parser_parse} finds no token for a directive with nothing after the
     * colon and returns {@code PARSE_ERROR_MISSING_FIELD}; the load stops. Only the bare form is
     * pinned: a lone blank after the colon is a value in C, and that direction is parked (see the
     * bare-vs-blank list line entry in {@code docs/Parked.md}).
     *
     * <p>Function aBareRequiredDirectiveIsAHardErrorAsInCsMissingField coded on 261211, commented in
     * full on 261211.
     */
    @Test
    void aBareRequiredDirectiveIsAHardErrorAsInCsMissingField() {
        for (String directive : List.of("name:", "glyph:", "pain:", "desc:")) {
            String body = "name:orc\nglyph:o\npain:1\ndesc:Orc\n"
                    .replace(directive.equals("name:") ? "name:orc" : directive.equals("glyph:") ? "glyph:o"
                            : directive.equals("pain:") ? "pain:1" : "desc:Orc", directive);
            assertThrows(RuntimeException.class, () -> load("bare.txt", body),
                    "C refuses a bare " + directive + " but the port loaded it");
        }
    }

    /**
     * A record with two bad fields is refused by both, but the message can name a different one.
     * C checks each directive as its line is read ({@code parse_mon_base_glyph},
     * {@code parse_mon_base_pain}, {@code parse_mon_base_flags} in {@code mon-init.c}), so a record
     * written {@code pain:99} then {@code flags:BOGUS} stops at the pain. {@code MonsterBaseAssembler}
     * works from a finished record and checks flags, then glyph, then pain, so it names the flag.
     * Built directly, as the grammar would pass the same values on. The load ends either way; only
     * the field named differs, so this pins the order and is not an error.
     *
     * <p>Function aRecordWithTwoBadFieldsNamesFlagThenGlyphThenPainHereWhereCNamesTheEarlierLine coded on
     * 261218, commented in full on 261218.
     */
    @Test
    void aRecordWithTwoBadFieldsNamesFlagThenGlyphThenPainHereWhereCNamesTheEarlierLine() {
        var assembler = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseAssembler();

        // Flag and pain both bad: C, reading pain:99 first, names the pain; Java names the flag.
        var flagAndPain = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseParseRecord(
                "orc", "Orc", List.of("BOGUS"), "o", "99", "Orc", 3);
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> assembler.assemble(List.of(flagAndPain), "two.txt"));
        assertTrue(e.getMessage().contains("illegal monster race value: BOGUS"), e::getMessage);

        // Glyph and pain both bad: Java names the glyph.
        var glyphAndPain = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseParseRecord(
                "orc", "Orc", List.of(), "oo", "99", "Orc", 3);
        e = assertThrows(DataFileParseException.class,
                () -> assembler.assemble(List.of(glyphAndPain), "two.txt"));
        assertTrue(e.getMessage().contains("illegal glyph value: oo"), e::getMessage);

        // Only the pain bad: the pain is named, and 13 is the first serial past the twelve sets
        // (C: mp_max is 13, so 13 >= mp_max is PARSE_ERROR_OUT_OF_BOUNDS).
        var painOnly = new uk.co.jackoftradesltd.backend.parser.monsterbase.MonsterBaseParseRecord(
                "orc", "Orc", List.of(), "o", "13", "Orc", 3);
        e = assertThrows(DataFileParseException.class,
                () -> assembler.assemble(List.of(painOnly), "two.txt"));
        assertTrue(e.getMessage().contains("illegal pain value: 13"), e::getMessage);
    }

    /**
     * A bad {@code pain:} line followed by a good one in the same record. C's
     * {@code parse_mon_base_pain} ({@code mon-init.c}) checks each line as it is read, so
     * {@code pain:99} (past {@code mp_max}) stops the load with {@code PARSE_ERROR_OUT_OF_BOUNDS}
     * and {@code pain:-1} stops it because {@code parser_parse} refuses a minus on a {@code uint},
     * whatever comes after. The {@code monsterBase} rule in {@code MonsterBaseGrammar.g4} keeps only
     * the last {@code pain:} value, so the record holds {@code "1"} and the base loads with pain set
     * 1. Parked with the directive-style rework in {@code docs/Parked.md}; this test flips to
     * expecting a throw when that lands. A glyph cannot be hidden this way, as the lexer refuses a
     * bad {@code glyph:} line before any record is built.
     *
     * <p>Function aBadPainHiddenByALaterGoodOneLoadsHereWhereCRefusesTheFirst coded on 261218,
     * commented in full on 261218.
     */
    @Test
    void aBadPainHiddenByALaterGoodOneLoadsHereWhereCRefusesTheFirst() throws Exception {
        for (String bad : List.of("99", "-1")) {
            ParseResult<MonsterBase> result = load("hidden-pain.txt",
                    "name:orc\nglyph:o\npain:" + bad + "\npain:1\ndesc:Orc\n");

            assertEquals(1, painIndexOf(result.items().get(0)), "after pain:" + bad);
        }
    }
}
