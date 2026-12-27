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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.backend.parser.blowmethod.BlowMethodAssembler;
import uk.co.jackoftradesltd.backend.parser.blowmethod.BlowMethodParseRecord;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.combat.BlowMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BlowMethodAssembler}.
 *
 * <p>These construct {@link BlowMethodParseRecord}s directly - no grammar, no reader - so values
 * the lexer would never produce (a {@code msg:} with a form feed, a digit from another script) can
 * still reach the assembler. End-to-end cases live in {@code BlowMethodReaderTest}.
 *
 * <p>The expected values are worked out from C, not from the Java:
 * <ul>
 *   <li>the four flags from {@code parse_meth_cut} and its siblings in {@code mon-init.c}, which
 *       read with {@code parser_getuint} ({@code strtoul} in base 0, refusing a leading
 *       {@code -}) and store {@code val ? true : false};</li>
 *   <li>{@code msg:} from {@code parse_meth_message_type} and {@code message_lookup_by_name} in
 *       {@code message.c}. Every row of {@link #msgValuesC} was checked against a small C program
 *       built from the real {@code list-message.h}, with {@code strtoul} and a case-blind compare
 *       standing in for {@code my_stricmp};</li>
 *   <li>a flag the record never named, which {@code mem_zalloc} leaves false (see
 *       {@code test_name0} in {@code src/tests/parse/blowm.c});</li>
 *   <li>the list order from {@code parse_meth_name} and {@code finish_parse_meth}: the last
 *       record in the file is {@code blow_methods[1]};</li>
 *   <li>the order of each record's {@code act:} lines, which {@code parse_meth_act_msg} pushes
 *       on the head, so the last line in the file is first;</li>
 *   <li>the stop-the-load policy: C's first parser error ends the whole file.</li>
 * </ul>
 *
 * <p>Class BlowMethodAssemblerTest coded on 261023, commented in full on 261107 (absent flags,
 * the out-of-range refusal and the {@code act:} reversal tested 261107; text after the number,
 * hexadecimal, signed and leading-space flags, the exact error wording and per-record act order
 * added 261214).
 *
 * @author Rowan Crowther
 */
class BlowMethodAssemblerTest {

    private static final String FILE = "blow_methods.txt";

    /**
     * Builds a parse record with the given flag and message text, and fixed act and desc.
     */
    private static BlowMethodParseRecord rec(String name, String cut, String stun, String miss,
                                             String phys, String msg, int line) {
        return new BlowMethodParseRecord(name, cut, stun, miss, phys, msg,
                List.of("first", "second"), "desc of " + name, line);
    }

    private static BlowMethod one(BlowMethodParseRecord record) {
        List<BlowMethod> methods = new BlowMethodAssembler().assemble(List.of(record), FILE);
        assertEquals(1, methods.size());
        return methods.getFirst();
    }

    private static BlowMethod withFlags(String cut, String stun, String miss, String phys) {
        return one(rec("POKE", cut, stun, miss, phys, "MON_HIT", 2));
    }

    private static BlowMethod withMsg(String msg) {
        return one(rec("POKE", "0", "0", "0", "0", msg, 2));
    }

    // ---- The four flags --------------------------------------------------

    @Test
    void eachFlagIsReadFromItsOwnField() {
        // TOUCH and ENGULF ship miss:1 phys:0, so a phys read from miss would show here.
        BlowMethod m = withFlags("1", "0", "1", "0");
        assertTrue(m.isCut());
        assertFalse(m.isStun());
        assertTrue(m.isMiss());
        assertFalse(m.isPhys());

        m = withFlags("0", "1", "0", "1");
        assertFalse(m.isCut());
        assertTrue(m.isStun());
        assertFalse(m.isMiss());
        assertTrue(m.isPhys());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2", "7", "01", "010", "2147483647"})
    void anyNonZeroFlagIsTrue(String value) {
        BlowMethod m = withFlags(value, value, value, value);
        assertTrue(m.isCut());
        assertTrue(m.isStun());
        assertTrue(m.isMiss());
        assertTrue(m.isPhys());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "00", "000", "08", "09"})
    void aFlagThatStrtoulReadsAsZeroIsFalse(String value) {
        // Base 0: a leading 0 is octal, and strtoul stops at 8 or 9, so "08" is 0.
        BlowMethod m = withFlags(value, value, value, value);
        assertFalse(m.isCut());
        assertFalse(m.isStun());
        assertFalse(m.isMiss());
        assertFalse(m.isPhys());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2147483648", "4294967295", "4294967296"})
    void aFlagOutsideTheIntRangeEndsTheLoadWhereCWraps(String value) {
        // Accepted deviation "out-of-int-range numbers are refused" (261027): C keeps the low
        // 32 bits, so 4294967296 is 0 (false) and 2147483648 and 4294967295 are non-zero (true)
        // there. Java refuses all three. Pinned so a change to the refusal is noticed.
        assertThrows(DataFileParseException.class, () -> withFlags(value, "0", "0", "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", value, "0", "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", "0", value, "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", "0", "0", value));
    }

    /**
     * Flag text and what C's {@code strtoul} base 0 makes of it, with {@code val ? true : false}.
     * {@code parser_parse} in {@code parser.c} cuts a {@code uint} token at the first {@code :} and
     * refuses it only for no digits at all or a first character of {@code -}, so text after the
     * digits is ignored.
     */
    static Stream<Arguments> flagTextC() {
        return Stream.of(
                Arguments.of("5xyz", true),   // reads 5, stops at x
                Arguments.of("1:x", true),    // reads 1; ":x" is a further field C does not register
                Arguments.of("0:5", false),   // reads 0
                Arguments.of("0x10", true),   // hexadecimal 16
                Arguments.of("0X1F", true),   // hexadecimal 31
                Arguments.of("0x0", false),
                Arguments.of("0x00", false),
                Arguments.of("0x", false),    // the 0 is the digit read; no hex digit follows
                Arguments.of("0xg", false),
                Arguments.of("0xyz", false),
                Arguments.of("0x1g", true),   // reads 0x1, stops at g
                Arguments.of("+1", true),
                Arguments.of("+0", false),
                Arguments.of(" 5", true),     // strtoul skips leading space
                Arguments.of(" -5", true),    // *tok is ' ', not '-', so no refusal; strtoul negates
                Arguments.of(" -0", false));  // ... and -0 is 0
    }

    @ParameterizedTest
    @MethodSource("flagTextC")
    void flagTextIsReadAsStrtoulBase0Reads(String value, boolean expected) {
        BlowMethod m = withFlags(value, value, value, value);
        assertEquals(expected, m.isCut(), value);
        assertEquals(expected, m.isStun(), value);
        assertEquals(expected, m.isMiss(), value);
        assertEquals(expected, m.isPhys(), value);
    }

    @Test
    void anAbsentFlagIsFalse() {
        // The grammar leaves a flag the record never named as null. C leaves it at the
        // mem_zalloc'd zero (src/tests/parse/blowm.c test_name0: a bare name: is all false).
        BlowMethod m = withFlags(null, null, null, null);
        assertFalse(m.isCut());
        assertFalse(m.isStun());
        assertFalse(m.isMiss());
        assertFalse(m.isPhys());
    }

    @Test
    void anEmptyFlagIsFalseLikeAnAbsentOne() {
        // The grammar cannot produce "", but a hand-built record can.
        BlowMethod m = withFlags("", "", "", "");
        assertFalse(m.isCut());
        assertFalse(m.isStun());
        assertFalse(m.isMiss());
        assertFalse(m.isPhys());
    }

    @Test
    void eachFlagIsGuardedByItsOwnField() {
        // A flag that is present must be read even when its neighbours are absent, and an
        // absent one must not be read because its neighbour is present.
        BlowMethod m = withFlags(null, "1", null, "1");
        assertFalse(m.isCut());
        assertTrue(m.isStun());
        assertFalse(m.isMiss());
        assertTrue(m.isPhys());

        m = withFlags("1", null, "1", null);
        assertTrue(m.isCut());
        assertFalse(m.isStun());
        assertTrue(m.isMiss());
        assertFalse(m.isPhys());
    }

    @Test
    void aBadFlagAmongAbsentOnesStillEndsTheLoad() {
        assertThrows(DataFileParseException.class, () -> withFlags(null, "-1", null, null));
        assertThrows(DataFileParseException.class, () -> withFlags(null, null, null, "-0"));
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "-", "+"})
    void flagTextThatIsPresentButHasNoDigitsEndsTheLoad(String value) {
        // Present text is never read as absent: strtoul reads no characters, so
        // PARSE_ERROR_NOT_NUMBER, and a leading '-' is refused outright.
        assertThrows(DataFileParseException.class, () -> withFlags(value, "0", "0", "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", value, "0", "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", "0", value, "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", "0", "0", value));
    }

    @Test
    void aBadFlagErrorNamesTheFieldTheFileTheLineAndTheValue() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> one(rec("POKE", "0", "-1", "0", "0", "MON_HIT", 42)));
        assertTrue(e.getMessage().contains("line: 42"), e::getMessage);
        assertTrue(e.getMessage().contains(FILE), e::getMessage);
        assertTrue(e.getMessage().contains("stun"), e::getMessage);
        assertTrue(e.getMessage().contains("-1"), e::getMessage);
    }

    @Test
    void theErrorTextIsTheHouseWording() {
        // "<Type> starting at line: N of file: F has <what>"; the flag and msg messages differ
        // only in the lead-in to the value.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> one(rec("POKE", "0", "-1", "0", "0", "MON_HIT", 42)));
        assertEquals("Blow Method starting at line: 42 of file: blow_methods.txt has "
                + "an invalid stun value: -1", e.getMessage());

        e = assertThrows(DataFileParseException.class,
                () -> one(rec("POKE", "0", "0", "0", "0", "BOGUS", 7)));
        assertEquals("Blow Method starting at line: 7 of file: blow_methods.txt has "
                + "an unrecognized MessageType: BOGUS", e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0", "-1"})
    void aNegativeFlagEndsTheLoadOnEveryField(String value) {
        // parser_getuint refuses any token that starts with '-', even "-0".
        assertThrows(DataFileParseException.class, () -> withFlags(value, "0", "0", "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", value, "0", "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", "0", value, "0"));
        assertThrows(DataFileParseException.class, () -> withFlags("0", "0", "0", value));
    }

    // ---- msg: ------------------------------------------------------------

    @Test
    void absentOrBareMsgIsGeneric() {
        // parser_hasval is false, so msgt keeps its zeroed MSG_GENERIC.
        assertEquals(MessageType.MSG_GENERIC, withMsg("").getMesgT());
        assertEquals(MessageType.MSG_GENERIC, withMsg(null).getMesgT());
    }

    /**
     * The C results of {@code message_lookup_by_name} for each text, as list-message.h names.
     */
    static Stream<Arguments> msgValuesC() {
        return Stream.of(
                Arguments.of("MON_HIT", MessageType.MSG_MON_HIT),
                Arguments.of("MAX", MessageType.MSG_MAX),
                Arguments.of("34", MessageType.MSG_MON_HIT),
                Arguments.of("0", MessageType.MSG_GENERIC),
                Arguments.of("3", MessageType.MSG_MISS),
                Arguments.of("003", MessageType.MSG_MISS),
                Arguments.of("152", MessageType.MSG_SCRAMBLE),
                Arguments.of("3 ", MessageType.MSG_MISS),
                Arguments.of("3\t", MessageType.MSG_MISS),
                Arguments.of(" 3", MessageType.MSG_MISS),
                Arguments.of("\t3", MessageType.MSG_MISS),
                Arguments.of("\u000b3", MessageType.MSG_MISS),
                Arguments.of("\f3", MessageType.MSG_MISS),
                Arguments.of(" \t3 \t", MessageType.MSG_MISS),
                Arguments.of("+3", MessageType.MSG_MISS),
                Arguments.of(" +3", MessageType.MSG_MISS),
                Arguments.of("+0", MessageType.MSG_GENERIC),
                Arguments.of("-0", MessageType.MSG_GENERIC));
    }

    @ParameterizedTest
    @MethodSource("msgValuesC")
    void msgResolvesAsMessageLookupByNameDoes(String msg, MessageType expected) {
        assertEquals(expected, withMsg(msg).getMesgT());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOGUS", "NONE", "none", " MON_HIT", "MON_HIT ", "\tMON_HIT",
            "153", "154", "99999999999", "-1", "-3",
            "3x", "3 4", "3\t4", "3\u000b", "3\f", "3+", "3 +",
            "+ 3", "- 0", "+\t3", "++3", "+-3", "+", "-", "   ", "٣"})
    void msgThatCRefusesEndsTheLoad(String msg) {
        // message_lookup_by_name returns -1, so parse_meth_message_type returns
        // PARSE_ERROR_INVALID_MESSAGE. NONE is Java-only and 153 is C's MSG_MAX.
        assertThrows(DataFileParseException.class, () -> withMsg(msg));
    }

    @ParameterizedTest
    @ValueSource(strings = {"mon_hit", "Mon_Hit", "max"})
    void aMsgNotInCapitalsIsRefusedHereWhereCAcceptsIt(String msg) {
        // message_lookup_by_name compares with my_stricmp, so C loads all three. Names are strict
        // here (docs/Accepted_Deviations.md, "Enum lookups").
        assertThrows(DataFileParseException.class, () -> withMsg(msg));
    }

    @Test
    void theMsgErrorNamesTheFileTheLineAndTheValue() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> one(rec("POKE", "0", "0", "0", "0", "BOGUS", 42)));
        assertTrue(e.getMessage().contains("line: 42"), e::getMessage);
        assertTrue(e.getMessage().contains(FILE), e::getMessage);
        assertTrue(e.getMessage().contains("BOGUS"), e::getMessage);
    }

    // ---- Order and pass-through ------------------------------------------

    @Test
    void recordsComeBackInReverseFileOrder() {
        List<BlowMethodParseRecord> records = List.of(
                rec("FIRST", "0", "0", "0", "0", "MON_HIT", 2),
                rec("SECOND", "0", "0", "0", "0", "MON_HIT", 10),
                rec("THIRD", "0", "0", "0", "0", "MON_HIT", 18));

        List<String> names = new BlowMethodAssembler().assemble(records, FILE)
                .stream().map(BlowMethod::getName).toList();

        assertEquals(List.of("THIRD", "SECOND", "FIRST"), names);
    }

    @Test
    void nameAndDescArePassedThrough() {
        BlowMethod m = withMsg("MON_HIT");
        assertEquals("POKE", m.getName());
        assertEquals("desc of POKE", m.getDesc());
    }

    @Test
    void actLinesAreReversedAsParseMethActMsgPushesThemOnTheHead() {
        // The record holds "first", "second" in file order. C's list is "second", "first".
        BlowMethod m = withMsg("MON_HIT");
        assertEquals(List.of("second", "first"), m.getBlowMessage());
    }

    @Test
    void threeActLinesComeBackLastFirst() {
        List<String> acts = new ArrayList<>(List.of("a", "b", "c"));
        BlowMethodParseRecord record = new BlowMethodParseRecord("POKE", "0", "0", "0", "0",
                "MON_HIT", acts, "poke", 2);

        BlowMethod m = new BlowMethodAssembler().assemble(List.of(record), FILE).getFirst();

        assertEquals(List.of("c", "b", "a"), m.getBlowMessage());
        assertEquals(List.of("a", "b", "c"), acts, "the record's own list is left alone");
    }

    @Test
    void noActLinesGiveAnEmptyList() {
        BlowMethodParseRecord record = new BlowMethodParseRecord("POKE", "0", "0", "0", "0",
                "MON_HIT", List.of(), "poke", 2);

        assertTrue(one(record).getBlowMessage().isEmpty());
    }

    @Test
    void aLoneActLineIsUnchanged() {
        BlowMethodParseRecord record = new BlowMethodParseRecord("POKE", "0", "0", "0", "0",
                "MON_HIT", List.of("only"), "poke", 2);

        assertEquals(List.of("only"), one(record).getBlowMessage());
    }

    @Test
    void eachRecordKeepsItsOwnReversedActListWhileTheRecordsAreReversedToo() {
        // Two separate reversals: parse_meth_name pushes the records, parse_meth_act_msg pushes
        // each record's act lines. Neither may leak into the other.
        BlowMethodParseRecord a = new BlowMethodParseRecord("A", "0", "0", "0", "0", "MON_HIT",
                List.of("a1", "a2"), "da", 2);
        BlowMethodParseRecord b = new BlowMethodParseRecord("B", "0", "0", "0", "0", "MON_HIT",
                List.of("b1", "b2", "b3"), "db", 10);

        List<BlowMethod> methods = new BlowMethodAssembler().assemble(List.of(a, b), FILE);

        assertEquals("B", methods.get(0).getName());
        assertEquals(List.of("b3", "b2", "b1"), methods.get(0).getBlowMessage());
        assertEquals("A", methods.get(1).getName());
        assertEquals(List.of("a2", "a1"), methods.get(1).getBlowMessage());
    }

    @Test
    void theFirstBadRecordInFileOrderIsTheOneReported() {
        List<BlowMethodParseRecord> records = List.of(
                rec("GOOD", "0", "0", "0", "0", "MON_HIT", 2),
                rec("BAD1", "0", "0", "0", "0", "BOGUS_ONE", 10),
                rec("BAD2", "0", "0", "0", "0", "BOGUS_TWO", 18));

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new BlowMethodAssembler().assemble(records, FILE));
        assertTrue(e.getMessage().contains("BOGUS_ONE"), e::getMessage);
    }

    @Test
    void withTwoBadValuesInOneRecordTheFixedCheckOrderPicksTheReportedOne() {
        // C would report whichever line comes first in the file; the assembler sees a finished
        // record, so it checks cut, stun, miss, phys, msg in that order. The load ends either way.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> one(rec("POKE", "x", "y", "0", "0", "MON_HIT", 2)));
        assertTrue(e.getMessage().contains("cut"), e::getMessage);

        e = assertThrows(DataFileParseException.class,
                () -> one(rec("POKE", "0", "y", "0", "z", "MON_HIT", 2)));
        assertTrue(e.getMessage().contains("stun"), e::getMessage);

        e = assertThrows(DataFileParseException.class,
                () -> one(rec("POKE", "0", "0", "0", "z", "BOGUS", 2)));
        assertTrue(e.getMessage().contains("phys"), e::getMessage);
    }

    @Test
    void aBadValueInALaterRecordEndsTheLoadAndReturnsNothing() {
        List<BlowMethodParseRecord> records = List.of(
                rec("GOOD", "1", "1", "1", "1", "MON_HIT", 2),
                rec("BAD", "-1", "0", "0", "0", "MON_HIT", 10));

        assertThrows(DataFileParseException.class,
                () -> new BlowMethodAssembler().assemble(records, FILE));
    }

    @Test
    void noRecordsGiveAnEmptyList() {
        assertTrue(new BlowMethodAssembler().assemble(List.of(), FILE).isEmpty());
    }
}
