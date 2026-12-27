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

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.backend.parser.summon.SummonAssembler;
import uk.co.jackoftradesltd.backend.parser.summon.SummonParseRecord;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.Summon;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link SummonAssembler}.
 *
 * <p>These construct {@link SummonParseRecord}s directly - no grammar, no reader - so values the
 * lexer would never produce (a lower-case flag, a hexadecimal number or one with a leading
 * {@code +}) can still reach the assembler. An {@code RF_} prefix, a leading {@code -} and a leading
 * {@code 0} do lex, so those reach it from a file too. End-to-end cases live in
 * {@code SummonReaderTest}.
 *
 * <p>The expected values are worked out from {@code mon-summon.c}, not from the Java:
 * <ul>
 *   <li>{@code parse_summon_message_type} calls {@code message_lookup_by_name}, which matches the
 *       C names case-insensitively, accepts a message number, has no name {@code NONE} (its list
 *       starts at {@code GENERIC}), and gives -1, a parser error, for anything else;</li>
 *   <li>{@code parse_summon_unique} reads an {@code int} with {@code parser_getint}
 *       ({@code strtol}, base 0) and sets {@code unique_allowed} when it is non-zero, so
 *       {@code 2}, {@code -1} and the octal {@code 010} are true and {@code 0}, {@code 00} and
 *       {@code -0} are false. A figure too big for 32 bits is wrapped in C and refused here, the
 *       accepted deviation of 261027 recorded in {@code docs/Accepted_Deviations.md};</li>
 *   <li>{@code parse_summon_base} uses {@code lookup_monster_base}, which compares with
 *       {@code streq} (exact case), and returns {@code PARSE_ERROR_INVALID_MONSTER_BASE} for a
 *       miss. Each base is pushed on the head of a list, so C holds them in reverse, and the
 *       Java list is built with {@code addFirst} to hold them the same way (Stage 4 of
 *       {@code docs/Issue_Approach_Order.md}). {@code summon_specific_okay} only tests membership,
 *       so play never sees the order;</li>
 *   <li>{@code parse_summon_race_flag} uses {@code lookup_flag} on the names without their
 *       {@code RF_} prefix, compared with {@code streq} from {@code FLAG_START} (1), so
 *       {@code NONE} at index 0 is never matched and there is no {@code MAX} row. The Java lookup
 *       also ignores case and takes the {@code RF_} prefix as optional, the accepted deviation of
 *       261209;</li>
 *   <li>{@code finish_parse_summon} gives each summon the index {@code summon_name_to_idx} finds for
 *       its fallback name: exact match, the first summon of that name wins, and -1 for none at all
 *       (a NULL {@code fallback_name} is skipped by the {@code name &&} guard). A name that is
 *       present but matches nothing is not -1 in C: the search reaches the blank last slot that
 *       {@code summon_max += 1} adds, whose name is NULL, and fails in {@code strcmp}. Java keeps the
 *       record with a null fallback; the accepted deviation of 261107;</li>
 *   <li>the stop-the-load policy: C's first parser error ends the whole file.</li>
 * </ul>
 *
 * <p>Class SummonAssemblerTest coded on 261029, commented in full on 261029 (unresolved-fallback
 * account corrected and two fallback cases added on 261107; updated on 261223 for the lenient race
 * flag lookup and the account of what the lexer produces, and for the repeated lines, the colons and
 * the lowest {@code int}).
 *
 * @author Rowan Crowther
 */
class SummonAssemblerTest {

    private static final String FILE = "summon.txt";

    /** A base name the seeded monster bases hold. */
    private static final String BASE = "ancient dragon";
    private static final String OTHER_BASE = "zephyr hound";
    /** A third seeded base, so an order test has more than one pair to swap. */
    private static final String THIRD_BASE = "wraith";

    private static Object savedBases;

    @BeforeAll
    static void seed() throws Exception {
        var field = RegistrySeeding.resolve("monsterBases");
        field.setAccessible(true);
        savedBases = field.get(null);
        MonsterRegistry.setMonsterBases(List.of(new MonsterBase(BASE), new MonsterBase(OTHER_BASE),
                new MonsterBase(THIRD_BASE)));
    }

    @AfterAll
    static void restore() throws Exception {
        var field = RegistrySeeding.resolve("monsterBases");
        field.setAccessible(true);
        field.set(null, savedBases);
    }

    private static SummonParseRecord record(String name, String msgt, String uniques,
                                            List<String> bases, String raceFlag, String fallback) {
        // "" means no uniques: line at all, as the grammar now hands over an empty list.
        List<String> uniquesLines = uniques.isEmpty() ? List.of() : List.of(uniques);
        // Likewise "" means no msgt: or race-flag: line at all.
        List<String> msgtLines = msgt.isEmpty() ? List.of() : List.of(msgt);
        List<String> raceFlagLines = raceFlag.isEmpty() ? List.of() : List.of(raceFlag);
        return new SummonParseRecord(name, msgtLines, uniquesLines, bases, raceFlagLines, fallback, "a monster", 7);
    }

    /** A record with no base, race flag or fallback. */
    private static SummonParseRecord plain(String name) {
        return record(name, "SUM_MONSTER", "0", List.of(), "", "");
    }

    private static List<Summon> assemble(List<SummonParseRecord> records) {
        return new SummonAssembler().assemble(records, FILE);
    }

    private static Summon one(SummonParseRecord record) {
        List<Summon> summons = assemble(List.of(record));
        assertEquals(1, summons.size());
        return summons.getFirst();
    }

    private static DataFileParseException refused(SummonParseRecord... records) {
        DataFileParseException e =
                assertThrows(DataFileParseException.class, () -> assemble(List.of(records)));
        return e;
    }

    // ---- Ordinary path -----------------------------------------------------

    @Test
    void theUpstreamWraithRecordAssemblesFieldForField() {
        // lib/gamedata/summon.txt: WRAITH is SUM_WRAITH, uniques 1, base wraith, race-flag UNIQUE,
        // fallback HI_UNDEAD. Here the base is one the seeded registry holds.
        List<Summon> summons = assemble(List.of(
                plain("HI_UNDEAD"),
                record("WRAITH", "SUM_WRAITH", "1", List.of(BASE), "UNIQUE", "HI_UNDEAD")));

        Summon wraith = summons.get(1);
        assertEquals("WRAITH", wraith.getName());
        assertEquals(MessageType.MSG_SUM_WRAITH, wraith.getMessageType());
        assertTrue(wraith.isUniquesAllowed());
        assertEquals(List.of(MonsterRegistry.lookupMonsterBase(BASE)), wraith.getBases());
        assertEquals(MonsterRaceFlag.RF_UNIQUE, wraith.getRaceFlag());
        assertSame(summons.get(0), wraith.getFallback());
        assertEquals("HI_UNDEAD", wraith.getFallbackName());
        assertEquals("a monster", wraith.getDescription());
    }

    @Test
    void theRecordsComeBackInFileOrder() {
        // finish_parse_summon fills summons[] from the highest index down while walking the head-first
        // chain, so the array is in file order.
        List<Summon> summons = assemble(List.of(plain("ANY"), plain("KIN"), plain("MONSTER")));

        assertEquals(List.of("ANY", "KIN", "MONSTER"), summons.stream().map(Summon::getName).toList());
    }

    @Test
    void noRecordsGiveNoSummons() {
        assertTrue(assemble(List.of()).isEmpty());
    }

    // ---- msgt: -------------------------------------------------------------

    @Test
    void aMessageTypeNameIsFoundInCapitals() {
        assertEquals(MessageType.MSG_SUM_MONSTER,
                one(record("A", "SUM_MONSTER", "0", List.of(), "", "")).getMessageType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"sum_monster", "Sum_Monster"})
    void aMessageTypeNotInCapitalsStopsTheLoadHereWhereCAcceptsIt(String msgt) {
        // message_lookup_by_name uses my_stricmp, so C loads both. Names are strict here
        // (docs/Accepted_Deviations.md, "Enum lookups").
        String text = refused(record("A", msgt, "0", List.of(), "", "")).getMessage();
        assertTrue(text.contains("message type value: " + msgt), text);
    }

    @Test
    void aMessageNumberIsAcceptedAsInC() {
        // strtoul of the whole token, and 0 is MSG_GENERIC.
        assertEquals(MessageType.MSG_GENERIC, one(record("A", "0", "0", List.of(), "", "")).getMessageType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"NOTREAL", "NONE", "MSG_SUM_MONSTER", "-1", "153", "SUM_MONSTER x"})
    void anUnresolvedMessageTypeStopsTheLoad(String msgt) {
        DataFileParseException e = refused(record("A", msgt, "0", List.of(), "", ""));
        String text = e.getMessage();
        assertTrue(text.contains("Summon starting at line: 7 of file: " + FILE), text);
        assertTrue(text.contains("message type value: " + msgt), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {":SUM_UNDEAD", "::SUM_UNDEAD", "SUM_UNDEAD:", "SUM_UNDEAD:x", ":SUM_UNDEAD:SUM_DEMON"})
    void aMessageTypeIsCutAtItsColonsAsInC(String msgt) {
        // "msgt sym type": strtok(..., ":") skips leading colons and stops at the next one.
        assertEquals(MessageType.MSG_SUM_UNDEAD,
                one(record("A", msgt, "0", List.of(), "", "")).getMessageType());
    }

    @Test
    void noMessageTypeIsGeneric() {
        // The record is zeroed and message 0 is GENERIC.
        assertEquals(MessageType.MSG_GENERIC, one(record("A", "", "0", List.of(), "", "")).getMessageType());
    }

    @Test
    void theLastMessageTypeAndRaceFlagAreKept() {
        // Both handlers overwrite their field.
        SummonParseRecord twice = new SummonParseRecord("A", List.of("SUM_DEMON", "SUM_UNDEAD"), List.of(),
                List.of(), List.of("DEMON", "UNDEAD"), "", "d", 7);

        Summon summon = one(twice);
        assertEquals(MessageType.MSG_SUM_UNDEAD, summon.getMessageType());
        assertEquals(MonsterRaceFlag.RF_UNDEAD, summon.getRaceFlag());
    }

    @Test
    void aBadLineIsRefusedEvenWhenALaterOneWouldReplaceIt() {
        // C returns the parser error as it reads the bad line, before it sees the good one.
        refused(new SummonParseRecord("A", List.of("NOTREAL", "SUM_UNDEAD"), List.of(),
                List.of(), List.of(), "", "d", 7));
        refused(new SummonParseRecord("A", List.of(), List.of(),
                List.of(), List.of("NOTAFLAG", "UNDEAD"), "", "d", 7));
    }

    // ---- uniques: ----------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "0, false",
            "00, false",
            "-0, false",
            "1, true",
            "2, true",
            "-1, true",
            "010, true",
            "99, true",
            "2147483647, true"})
    void uniquesIsTrueForAnyNonZeroNumberAsInC(String text, boolean expected) {
        assertEquals(expected, one(record("A", "SUM_MONSTER", text, List.of(), "", "")).isUniquesAllowed());
    }

    @Test
    void aFigureOutsideTheIntRangeStopsTheLoadWhereCWrapsIt() {
        // strtol gives 4294967296 and the int field keeps the low 32 bits, 0, so C reads false.
        // ACCEPTED DEVIATION (decided 261027): a number outside the int range is refused here.
        // 2147483648 is the first figure over INT_MAX; C would read it as INT_MIN, non-zero.
        for (String text : List.of("4294967296", "2147483648")) {
            DataFileParseException e = refused(record("A", "SUM_MONSTER", text, List.of(), "", ""));
            assertTrue(e.getMessage().contains("unique value: " + text), e.getMessage());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"-2147483648", "-0x80000000", "-020000000000"})
    void theLowestIntIsRefusedHereWhereCReadsItAsTrue(String text) {
        // PARKED, not accepted (docs/Parked.md): strtol gives INT_MIN, which fits an int and is non-zero,
        // so C sets unique_allowed. ParseUtils.isTrue drops the sign and then 2147483648 does not fit.
        DataFileParseException e = refused(record("A", "SUM_MONSTER", text, List.of(), "", ""));
        assertTrue(e.getMessage().contains("unique value: " + text), e.getMessage());
    }

    @Test
    void theFigureAboveTheLowestIntIsTrueAsInC() {
        assertTrue(one(record("A", "SUM_MONSTER", "-2147483647", List.of(), "", "")).isUniquesAllowed());
    }

    @ParameterizedTest
    @CsvSource({"1, 0, true", "0, 1, true", "0, 0, false", "2, -1, true"})
    void anyNonZeroUniquesLineMakesTheSummonTrue(String first, String second, boolean expected) {
        // parse_summon_unique only ever sets the flag; a later zero does not clear it.
        SummonParseRecord twice = new SummonParseRecord("A", List.of("SUM_MONSTER"), List.of(first, second),
                List.of(), List.of(), "", "d", 7);

        assertEquals(expected, one(twice).isUniquesAllowed());
    }

    @Test
    void uniquesWithNoDigitsStopsTheLoad() {
        refused(record("A", "SUM_MONSTER", "abc", List.of(), "", ""));
    }

    // ---- base: -------------------------------------------------------------

    @Test
    void noBaseGivesAnEmptyList() {
        assertTrue(one(plain("A")).getBases().isEmpty());
    }

    @Test
    void severalBasesAreKeptInTheReverseOfFileOrderAsInC() {
        Summon summon = one(record("A", "SUM_MONSTER", "0", List.of(BASE, OTHER_BASE), "", ""));

        // parse_summon_base pushes each base on the head of the list, so the last base written is
        // the first held.
        assertEquals(List.of(MonsterRegistry.lookupMonsterBase(OTHER_BASE),
                MonsterRegistry.lookupMonsterBase(BASE)), summon.getBases());
    }

    @Test
    void threeBasesReverseWholeNotJustTheFirstPair() {
        Summon summon = one(record("A", "SUM_MONSTER", "0", List.of(BASE, OTHER_BASE, THIRD_BASE), "", ""));

        assertEquals(List.of(THIRD_BASE, OTHER_BASE, BASE),
                summon.getBases().stream().map(MonsterBase::getCodeName).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"no such base", "Ancient Dragon", "ancient", "ancient dragon "})
    void anUnknownBaseStopsTheLoad(String base) {
        // lookup_monster_base is streq: exact case, no prefix match, no trimming.
        DataFileParseException e = refused(record("A", "SUM_MONSTER", "0", List.of(base), "", ""));
        String text = e.getMessage();
        assertTrue(text.contains("Summon starting at line: 7 of file: " + FILE), text);
        assertTrue(text.contains("monster base value: " + base), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {BASE + ":x", BASE + ":", ":" + BASE})
    void aBaseIsNotCutAtItsColonsHereWhereCCutsIt(String base) {
        // PARKED, not accepted (docs/Parked.md): "base sym base" is read with strtok(..., ":"), so C
        // loads all three as the plain base. This pin changes when the base: value is cut as msgt: is.
        DataFileParseException e = refused(record("A", "SUM_MONSTER", "0", List.of(base), "", ""));
        assertTrue(e.getMessage().endsWith("monster base value: " + base), e.getMessage());
    }

    @Test
    void aBadBaseAfterAGoodOneStopsTheLoad() {
        refused(record("A", "SUM_MONSTER", "0", List.of(BASE, "no such base"), "", ""));
    }

    // ---- race-flag: --------------------------------------------------------

    @Test
    void anAbsentRaceFlagIsRfNone() {
        // The summon is allocated zeroed, so race_flag stays 0.
        assertEquals(MonsterRaceFlag.RF_NONE, one(plain("A")).getRaceFlag());
    }

    @ParameterizedTest
    @CsvSource({"UNDEAD, RF_UNDEAD", "DEMON, RF_DEMON", "ANIMAL, RF_ANIMAL", "UNIQUE, RF_UNIQUE"})
    void aRaceFlagNameResolvesWithoutItsPrefix(String name, MonsterRaceFlag expected) {
        assertEquals(expected, one(record("A", "SUM_MONSTER", "0", List.of(), name, "")).getRaceFlag());
    }

    @ParameterizedTest
    @ValueSource(strings = {"NOTAFLAG", "NONE", "RF_NONE", "MAX", " UNDEAD"})
    void anUnresolvedRaceFlagStopsTheLoad(String flag) {
        // lookup_flag is streq from FLAG_START (1): NONE (index 0) is never matched, there is no MAX
        // row, and nothing trims a blank.
        DataFileParseException e = refused(record("A", "SUM_MONSTER", "0", List.of(), flag, ""));
        String text = e.getMessage();
        assertTrue(text.contains("Summon starting at line: 7 of file: " + FILE), text);
        assertTrue(text.contains("race flag value: " + flag), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"undead", "Undead", "RF_UNDEAD", "rf_undead"})
    void aRaceFlagIsCaseAndPrefixLenientHereWhereCRefusesIt(String flag) {
        // ACCEPTED DEVIATION (261209, every enum lookup): lookup_flag is streq over the bare names, so
        // C refuses all four with PARSE_ERROR_INVALID_FLAG.
        assertEquals(MonsterRaceFlag.RF_UNDEAD,
                one(record("A", "SUM_MONSTER", "0", List.of(), flag, "")).getRaceFlag());
    }

    // ---- fallback: ---------------------------------------------------------

    @Test
    void anAbsentFallbackIsNullWithAnEmptyName() {
        Summon summon = one(plain("A"));

        assertNull(summon.getFallback());
        assertEquals("", summon.getFallbackName());
    }

    @Test
    void aFallbackNamingAnEarlierSummonResolves() {
        List<Summon> summons = assemble(List.of(
                plain("HI_UNDEAD"),
                record("WRAITH", "SUM_MONSTER", "0", List.of(), "", "HI_UNDEAD")));

        assertSame(summons.get(0), summons.get(1).getFallback());
    }

    @Test
    void aFallbackNamingALaterSummonResolves() {
        // finish_parse_summon links after every summon exists, so a forward reference works.
        List<Summon> summons = assemble(List.of(
                record("WRAITH", "SUM_MONSTER", "0", List.of(), "", "HI_UNDEAD"),
                plain("HI_UNDEAD")));

        assertSame(summons.get(1), summons.get(0).getFallback());
    }

    @Test
    void aSummonMayFallBackOnItself() {
        Summon summon = one(record("LOOP", "SUM_MONSTER", "0", List.of(), "", "LOOP"));

        assertSame(summon, summon.getFallback());
    }

    @Test
    void duplicateNamesAreBothKeptAndAFallbackFindsTheFirst() {
        // summon_name_to_idx returns the first match in the array.
        List<Summon> summons = assemble(List.of(
                plain("TWIN"),
                plain("TWIN"),
                record("A", "SUM_MONSTER", "0", List.of(), "", "TWIN")));

        assertEquals(3, summons.size());
        assertSame(summons.get(0), summons.get(2).getFallback());
    }

    @ParameterizedTest
    @ValueSource(strings = {"NOSUCH", "hi_undead", "HI_UNDEAD ", "HI"})
    void anUnresolvedFallbackIsSilentAndTheRecordIsKept(String fallback) {
        // ACCEPTED DEVIATION (261107): summon_name_to_idx is streq over summons[0..summon_max), and
        // summon_max includes the blank last slot (name NULL), so C fails in strcmp(name, NULL)
        // for a miss. Java keeps the record with a null fallback and reports nothing.
        List<Summon> summons = assemble(List.of(
                plain("HI_UNDEAD"),
                record("A", "SUM_MONSTER", "0", List.of(), "", fallback)));

        assertEquals(2, summons.size());
        assertNull(summons.get(1).getFallback());
        assertEquals(fallback, summons.get(1).getFallbackName());
    }

    @Test
    void anUnresolvedFallbackDoesNotStopLaterFallbacksLinking() {
        // Each summon is linked on its own; one miss leaves the others untouched.
        List<Summon> summons = assemble(List.of(
                plain("HI_UNDEAD"),
                record("A", "SUM_MONSTER", "0", List.of(), "", "NOSUCH"),
                record("B", "SUM_MONSTER", "0", List.of(), "", "HI_UNDEAD")));

        assertNull(summons.get(1).getFallback());
        assertSame(summons.get(0), summons.get(2).getFallback());
    }

    @Test
    void aFallbackChainLinksOneStepAtATime() {
        // C stores one index per summon and never follows the chain at load time.
        List<Summon> summons = assemble(List.of(
                record("A", "SUM_MONSTER", "0", List.of(), "", "B"),
                record("B", "SUM_MONSTER", "0", List.of(), "", "C"),
                plain("C")));

        assertSame(summons.get(1), summons.get(0).getFallback());
        assertSame(summons.get(2), summons.get(1).getFallback());
        assertNull(summons.get(2).getFallback());
    }

    // ---- Stopping the load -------------------------------------------------

    @Test
    void theFirstFaultInARecordIsTheOneReported() {
        // C handles the lines in file order: msgt, uniques, base, race-flag.
        DataFileParseException msgtFirst = refused(
                record("A", "NOTREAL", "0", List.of("no such base"), "NOTAFLAG", ""));
        assertTrue(msgtFirst.getMessage().contains("message type"), msgtFirst.getMessage());

        DataFileParseException baseFirst = refused(
                record("A", "SUM_MONSTER", "0", List.of("no such base"), "NOTAFLAG", ""));
        assertTrue(baseFirst.getMessage().contains("monster base"), baseFirst.getMessage());
    }

    @Test
    void aUniquesFaultIsReportedBeforeABadBaseOrRaceFlag() {
        // parse_summon_unique runs before parse_summon_base and parse_summon_race_flag.
        DataFileParseException e = refused(
                record("A", "SUM_MONSTER", "abc", List.of("no such base"), "NOTAFLAG", ""));
        assertTrue(e.getMessage().contains("unique value: abc"), e.getMessage());
    }

    @Test
    void aRaceFlagFaultComesAfterTheBasesResolve() {
        // parse_summon_race_flag is the last line handled, so with good bases it is the fault reported.
        DataFileParseException e = refused(
                record("A", "SUM_MONSTER", "0", List.of(BASE), "NOTAFLAG", ""));
        assertTrue(e.getMessage().contains("race flag value: NOTAFLAG"), e.getMessage());
    }

    @ParameterizedTest
    @CsvSource({
            "0x10, true",
            "0X10, true",
            "0x0, false",
            "+5, true",
            "+0, false",
            "-010, true"})
    void uniquesFollowsStrtolBaseZeroForHexAndSignedForms(String text, boolean expected) {
        // parser_getint is strtol with base 0: 0x prefix is hex, a leading sign is allowed, and the
        // result is non-zero exactly when unique_allowed is set.
        assertEquals(expected, one(record("A", "SUM_MONSTER", text, List.of(), "", "")).isUniquesAllowed());
    }

    @Test
    void theDescriptionIsCarriedThroughUnchanged() {
        // parse_summon_desc copies the text with string_make.
        SummonParseRecord withDesc = new SummonParseRecord("A", List.of("SUM_MONSTER"), List.of("0"), List.of(), List.of(), "",
                "an undead  thing, or two", 7);

        assertEquals("an undead  thing, or two", one(withDesc).getDescription());
    }

    @Test
    void aFaultInALaterRecordStopsTheWholeLoad() {
        // The clean record before it is not handed back: C's first parser error ends the file.
        refused(plain("GOOD"), record("BAD", "NOTREAL", "0", List.of(), "", ""));
    }

    @Test
    void theLineInTheMessageIsTheRecordsOwn() {
        SummonParseRecord bad = new SummonParseRecord("A", List.of("NOTREAL"), List.of("0"), List.of(), List.of(), "", "d", 42);

        DataFileParseException e = refused(bad);
        assertTrue(e.getMessage().contains("Summon starting at line: 42 of file: " + FILE), e.getMessage());
    }
}
