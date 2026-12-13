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
import uk.co.jackoftradesltd.backend.parser.activation.ActivationAssembler;
import uk.co.jackoftradesltd.backend.parser.activation.ActivationParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.Activation;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ActivationAssembler}.
 *
 * <p>These construct {@link ActivationParseRecord}s directly - no grammar, no reader - to
 * exercise the assembler in isolation. The grammar hands the assembler raw strings
 * ({@code level}, {@code power}, {@code aim}) and leaves every numeric conversion and default to
 * this stage. The lexer's {@code INTEGER} token guarantees an optional {@code -} and a run of ASCII
 * digits, so text such as {@code high}, {@code 12abc} or a digit from another script never survives
 * lexing and has to be injected by hand to reach the conversion's edge cases.
 *
 * <p>The expected values are worked out from C, not from the Java: {@code parse_act_aim},
 * {@code parse_act_level} and {@code parse_act_power} in {@code obj-init.c}, and the {@code int}
 * and {@code uint} parsing in {@code parser.c}, which reads the number with {@code strtol} or
 * {@code strtoul} and base 0 and refuses a token only if it holds no digits (or, for a
 * {@code uint}, starts with {@code -}). The groups are:
 * <ul>
 *   <li>the empty-string guards - an absent directive arrives as {@code ""} and gives false or 0;</li>
 *   <li>base 0 reading - a leading {@code 0} is octal, reading stops at the first character that
 *       is not a digit of the base;</li>
 *   <li>the refusals - no digits, or a {@code -} on {@code aim:} or {@code power:}, stop the load;</li>
 *   <li>the stop-the-load policy - the first bad record in file order throws
 *       {@link DataFileParseException} naming the file and the line, and within a record the
 *       fault reported is the one on the first line written, as C's line-by-line parser reports
 *       it; a repeated line is checked as well as read. The one exception is an effect, which is
 *       assembled after the other directives (an accepted deviation);</li>
 *   <li>the guards the grammar's output never reaches - an unknown directive, a directive ahead of
 *       the name and a directive with other than one value. They are Java-only checks, standing in
 *       for C's {@code PARSE_ERROR_MISSING_RECORD_HEADER} and the field count of {@code parser_reg};</li>
 *   <li>the accepted deviation from C's wrap to 32 bits - an out of range number clamps (see
 *       {@code docs/Accepted_Deviations.md}).</li>
 * </ul>
 *
 * <p>Every record here carries an <em>empty</em> effect list, so the tests stay independent of
 * {@code EffectAssembler} and the game-data registries it consults; effect failures are covered
 * through the reader in {@code ActivationReaderTest}.
 *
 * <p>Class ActivationAssemblerTest coded before 261017, rewritten and commented in full on 261022
 * for the stop-the-load policy and C's base 0 reading.
 *
 * @author Rowan Crowther
 */
class ActivationAssemblerTest {

    /**
     * Builds a parse record from the given raw directive strings, mirroring what the grammar hands
     * the assembler: one {@link Directive} per line, in file order. The {@code name:} directive is on
     * {@code line}, and {@code aim:}, {@code level:} and {@code power:} follow on the next three
     * lines. A value of {@code ""} stands for an absent directive and no {@link Directive} is made
     * for it.
     *
     * @param name  the activation code name
     * @param aim   the raw {@code aim:} value (may be "" for absent)
     * @param level the raw {@code level:} value (may be "" for absent)
     * @param power the raw {@code power:} value (may be "" for absent)
     * @param line  the source line of the {@code name:} directive
     * @return a {@link ActivationParseRecord} with no effect directives
     */
    private static ActivationParseRecord rec(String name, String aim, String level,
                                             String power, int line) {
        List<Directive> directives = new ArrayList<>();
        directives.add(new Directive("name", List.of(name), line));
        if (!aim.isEmpty()) directives.add(new Directive("aim", List.of(aim), line + 1));
        if (!level.isEmpty()) directives.add(new Directive("level", List.of(level), line + 2));
        if (!power.isEmpty()) directives.add(new Directive("power", List.of(power), line + 3));
        return new ActivationParseRecord(directives);
    }

    /**
     * Builds a parse record holding only a {@code name:} directive and, when not null, a
     * {@code msg:} and a {@code desc:} directive on the lines after it.
     */
    private static ActivationParseRecord recText(String name, String message, String desc, int line) {
        List<Directive> directives = new ArrayList<>();
        directives.add(new Directive("name", List.of(name), line));
        if (message != null) directives.add(new Directive("msg", List.of(message), line + 1));
        if (desc != null) directives.add(new Directive("desc", List.of(desc), line + 2));
        return new ActivationParseRecord(directives);
    }

    /**
     * Builds a parse record from directives written out in full, for the tests that need an order,
     * a line number, a repeat or a value count that {@link #rec} cannot give.
     */
    private static ActivationParseRecord record(Directive... directives) {
        return new ActivationParseRecord(new ArrayList<>(List.of(directives)));
    }

    /**
     * Assembles one hand-built record that must stop the load, and returns the exception's message.
     */
    private static String stopMessage(ActivationParseRecord record) {
        return assertThrows(DataFileParseException.class,
                () -> new ActivationAssembler().assemble(List.of(record), "test.txt")).getMessage();
    }

    /**
     * Assembles one record and returns its activation.
     */
    private static Activation one(String aim, String level, String power) {
        List<Activation> out = new ActivationAssembler()
                .assemble(List.of(rec("T", aim, level, power, 3)), "test.txt");
        assertEquals(1, out.size());
        return out.get(0);
    }

    /**
     * Assembles one record that must stop the load, and returns the exception's message.
     */
    private static String stopMessage(String aim, String level, String power) {
        return assertThrows(DataFileParseException.class, () -> one(aim, level, power)).getMessage();
    }

    private static Object field(Activation a, String name) throws Exception {
        Field f = Activation.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(a);
    }

    private static int level(Activation a) throws Exception {
        return (int) field(a, "level");
    }

    private static boolean aim(Activation a) throws Exception {
        return (boolean) field(a, "aim");
    }

    @Test
    void cleanRecordAssemblesToOneActivation() {
        List<Activation> out = new ActivationAssembler()
                .assemble(List.of(rec("CURE_LIGHT", "0", "5", "10", 3)), "test.txt");

        assertEquals(1, out.size());
        assertEquals("CURE_LIGHT", out.get(0).getName());
        assertEquals(10, out.get(0).getPower());
    }

    @Test
    void absentAimLevelAndPowerAreFalseAndZeroWithoutError() throws Exception {
        // parse_act_name zero-fills the record, so a directive that never appears leaves false, 0, 0.
        Activation a = one("", "", "");

        assertFalse(aim(a));
        assertEquals(0, level(a));
        assertEquals(0, a.getPower());
    }

    @Test
    void anyNonZeroAimIsTrueAsInC() throws Exception {
        // parse_act_aim: act->aim = val ? true : false
        assertTrue(aim(one("1", "", "")));
        assertTrue(aim(one("2", "", "")));
        assertTrue(aim(one("01", "", "")));
        assertTrue(aim(one("010", "", "")));
        assertTrue(aim(one("07", "", "")));
        assertFalse(aim(one("0", "", "")));
        assertFalse(aim(one("00", "", "")));
    }

    @Test
    void anAimWhoseOctalDigitsAreAllZeroIsFalseAsInC() throws Exception {
        // strtoul base 0 reads "08" as the octal 0 and stops at the 8 without an error.
        assertFalse(aim(one("08", "", "")));
        assertFalse(aim(one("09", "", "")));
        assertFalse(aim(one("0008", "", "")));
        // "0018" is octal 01, then stops at the 8.
        assertTrue(aim(one("0018", "", "")));
    }

    @Test
    void aLeadingZeroIsOctalAsInC() throws Exception {
        // strtol(tok, &z, 0): a leading 0 selects base 8.
        assertEquals(8, level(one("", "010", "")));
        assertEquals(7, level(one("", "07", "")));
        assertEquals(15, level(one("", "017", "")));
        assertEquals(0, level(one("", "0", "")));
        assertEquals(8, one("", "", "010").getPower());
        assertEquals(15, one("", "", "017").getPower());
    }

    @Test
    void anOctalReadStopsAtTheFirstEightOrNineAsInC() throws Exception {
        // "08" is 0 and "019" is 1: the read stops at the first character that is not 0-7,
        // and C accepts the token because some digits were read.
        assertEquals(0, level(one("", "08", "")));
        assertEquals(1, level(one("", "019", "")));
        assertEquals(0, one("", "", "09").getPower());
        assertEquals(10, level(one("", "0128", "")));
    }

    @Test
    void aDecimalReadStopsAtTheFirstNonDigitAsInC() throws Exception {
        // strtol reads the leading digits and ignores the rest; only "no digits at all" is refused.
        assertEquals(12, level(one("", "12abc", "")));
        assertEquals(12, one("", "", "12abc").getPower());
        assertEquals(12, level(one("", "12-3", "")));
    }

    @Test
    void anOctalReadStopsAtAnyNonDigitAsInC() throws Exception {
        // (C would read "0x7" as hex 7, but the lexer's INTEGER token never lets a 0x through:
        // see ActivationReaderTest.aHexLevelIsAHardErrorHereWhereCReadsItAsSixteen.)
        assertEquals(0, level(one("", "0z", "")));
        assertEquals(7, level(one("", "07z", "")));
        assertEquals(7, level(one("", "07-3", "")));
    }

    @Test
    void aHexPrefixSelectsBaseSixteenAsInC() throws Exception {
        // strtol/strtoul base 0: "0x" or "0X" selects base 16. The lexer never lets one through,
        // so these reach the assembler only when the records are built by hand.
        assertEquals(16, level(one("", "0x10", "")));
        assertEquals(31, level(one("", "0X1F", "")));
        assertEquals(255, level(one("", "0xff", "")));
        assertEquals(-5, level(one("", "-0x5", "")));
        assertEquals(16, one("", "", "0x10").getPower());
        assertEquals(16, one("", "", "+0x10").getPower());
        assertEquals(1, level(one("", "0x1g", "")));
        assertEquals(Integer.MAX_VALUE, level(one("", "0x7fffffff", "")));
        assertTrue(aim(one("0x1", "", "")));
        assertTrue(aim(one("0x10", "", "")));
        assertTrue(aim(one("-0x1", "", "")));
        assertFalse(aim(one("0x0", "", "")));
    }

    @Test
    void aHexPrefixWithNoDigitsReadsTheLeadingZeroAsInC() throws Exception {
        // glibc strtol("0x", &z, 0) reads the 0 and leaves z at the x, so z != tok and the value
        // is 0; "0xg" is the same. Neither is a refusal.
        assertEquals(0, level(one("", "0x", "")));
        assertEquals(0, level(one("", "0xg", "")));
        assertEquals(0, level(one("", "-0x", "")));
        assertEquals(0, one("", "", "0x").getPower());
        assertEquals(0, one("", "", "0xg").getPower());
        assertFalse(aim(one("0x", "", "")));
        assertFalse(aim(one("0xg", "", "")));
        assertFalse(aim(one("0X", "", "")));
        // "00x5": the second 0 is an octal digit and the x stops the read, so the value is 0.
        assertEquals(0, level(one("", "00x5", "")));
        assertFalse(aim(one("00x5", "", "")));
    }

    @Test
    void aNegativeHexPowerStopsTheLoadAsInC() {
        // parser.c refuses a uint token that starts with '-' before the base is looked at.
        assertTrue(stopMessage("", "", "-0x1").contains("negative power"));
        assertTrue(stopMessage("", "", "-0x").contains("negative power"));
    }

    @Test
    void aDigitFromAnotherScriptIsNotADigitAsInC() throws Exception {
        // Arabic-Indic digits: Character.isDigit is true for them, but strtol stops at the first byte.
        assertEquals(1, level(one("", "1٢", "")));
        assertEquals(0, level(one("", "0٣", "")));
        assertTrue(stopMessage("", "١٢", "").contains("invalid level"));
    }

    @Test
    void aNegativeLevelIsAcceptedAsInC() throws Exception {
        // "level int level": an int, so a leading '-' is fine.
        assertEquals(-5, level(one("", "-5", "")));
        assertEquals(-8, level(one("", "-010", "")));
        assertEquals(-7, level(one("", "-07", "")));
        assertEquals(0, level(one("", "-0", "")));
        assertEquals(0, level(one("", "-08", "")));
    }

    @Test
    void aNegativePowerStopsTheLoadAsInC() {
        // "power uint power": parser.c refuses a uint token that starts with '-', even -0.
        assertTrue(stopMessage("", "", "-3").contains("negative power"));
        assertTrue(stopMessage("", "", "-0").contains("negative power"));
        assertTrue(stopMessage("", "", "-010").contains("negative power"));
    }

    @Test
    void aLeadingMinusOnAimIsReadAsASignHereWhereCStopsTheLoad() throws Exception {
        // Accepted deviation 261107. C: "aim uint aim", and parser.c refuses a uint token that starts
        // with '-', even -0. Here the sign is read, so a non-zero number is true and zero is false.
        assertTrue(aim(one("-1", "", "")));
        assertTrue(aim(one("-010", "", "")));
        assertFalse(aim(one("-0", "", "")));
        assertFalse(aim(one("-08", "", "")));
    }

    @Test
    void aMinusOnAimWithNoNumberStillStopsTheLoad() {
        // No digit for strtoul to read, so C's z == tok test refuses these too.
        assertTrue(stopMessage("-", "", "").contains("aim"));
        assertTrue(stopMessage("-abc", "", "").contains("aim"));
        assertTrue(stopMessage("abc", "", "").contains("aim"));
    }

    @Test
    void aLeadingPlusIsReadAsInC() throws Exception {
        // strtol and strtoul both take one optional '+'; the '-' test in parser.c does not mind it.
        assertEquals(5, level(one("", "+5", "")));
        assertEquals(8, level(one("", "+010", "")));
        assertEquals(7, one("", "", "+7").getPower());
        assertTrue(aim(one("+1", "", "")));
        assertFalse(aim(one("+0", "", "")));
    }

    @Test
    void whiteSpaceBeforeAMinusIsReadAsInC() throws Exception {
        // parser.c tests *tok == '-' on the raw token, so " -1" is not refused as a uint, and
        // strtol/strtoul skip the white space and read the sign. The lexer never produces such
        // text, so it is injected by hand.
        assertEquals(-5, level(one("", " -5", "")));
        assertEquals(-5, level(one("", "\t-5", "")));
        assertTrue(aim(one(" -1", "", ""))); // strtoul wraps -1 to a non-zero unsigned number
        assertFalse(aim(one(" -0", "", "")));
        assertEquals(0, one("", "", " -0").getPower());
    }

    @Test
    void aNegativePowerBehindWhiteSpaceLoadsAsInC() {
        // Not reachable from a data file. C: the '-' test in parser.c looks at the first byte, which
        // is a blank, so strtoul(" -5") wraps to 4294967291 and the int power field keeps -5, and the
        // record loads. The assembler's first-character '-' test misses the blank too, so it loads here.
        assertEquals(-5, one("", "", " -5").getPower());
    }

    @Test
    void whiteSpaceAloneStopsTheLoadAsInC() {
        // strtol and strtoul read no digits from "  ", so z == tok in parser.c.
        assertTrue(stopMessage("", "  ", "").contains("invalid level"));
        assertTrue(stopMessage("", "", "\t").contains("invalid power"));
        assertTrue(stopMessage(" ", "", "").contains("invalid aim"));
    }

    @Test
    void textWithNoDigitsStopsTheLoadAsInC() {
        // z == tok in parser.c: nothing was read.
        String level = stopMessage("", "high", "");
        assertTrue(level.contains("invalid level"), level);
        String power = stopMessage("", "", "lots");
        assertTrue(power.contains("invalid power"), power);
        String aim = stopMessage("yes", "", "");
        assertTrue(aim.contains("invalid aim"), aim);
    }

    @Test
    void theStopMessageNamesTheFileAndTheLineOfTheDirectiveThatFailed() {
        String message = assertThrows(DataFileParseException.class, () -> new ActivationAssembler()
                .assemble(List.of(rec("BAD_LEVEL", "0", "high", "1", 7)), "activation.txt"))
                .getMessage();

        // the record starts at line 7, so its level: directive is on line 9
        assertTrue(message.contains("line: 9 of file: activation.txt"), message);
        assertTrue(message.contains("invalid level"), message);
        assertTrue(message.contains("high"), message);
    }

    @Test
    void theFirstBadRecordStopsTheLoadAndNothingAfterItIsRead() {
        // C quits on the first line that fails; the good record after it is never reached.
        String message = assertThrows(DataFileParseException.class, () -> new ActivationAssembler().assemble(
                List.of(rec("FINE", "0", "5", "1", 2),
                        rec("BROKEN", "0", "nope", "1", 4),
                        rec("WORSE", "0", "alsonot", "1", 8)),
                "test.txt")).getMessage();

        // BROKEN starts at line 4, so its level: directive is on line 6; WORSE's would be line 10
        assertTrue(message.contains("line: 6 of"), message);
        assertFalse(message.contains("line: 10"), message);
    }

    @Test
    void aRecordWithSeveralFaultsReportsTheFirstLineWrittenAsInC() {
        // rec() writes aim:, level:, power: in that order, so the first fault in the block is the
        // first of them that is bad. C stops at the first line that fails.
        assertTrue(stopMessage("abc", "high", "-3").contains("aim"));
        assertTrue(stopMessage("0", "high", "-3").contains("invalid level"));
        assertTrue(stopMessage("0", "5", "-3").contains("negative power"));
    }

    @Test
    void aFaultIsReportedInTheOrderTheLinesAreWrittenNotInAimLevelPowerOrderAsInC() {
        // power: on line 2 and aim: on line 3 are both bad. C quits at the power: line.
        String power = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("power", List.of("-3"), 2),
                new Directive("aim", List.of("abc"), 3)));
        assertTrue(power.contains("line: 2 of file: test.txt"), power);
        assertTrue(power.contains("negative power"), power);

        // level: on line 2 and aim: on line 3: C quits at the level: line.
        String level = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("level", List.of("high"), 2),
                new Directive("aim", List.of("abc"), 3)));
        assertTrue(level.contains("line: 2 of file: test.txt"), level);
        assertTrue(level.contains("invalid level"), level);
    }

    @Test
    void aRepeatedLineIsCheckedAsWellAsReadAsInC() throws Exception {
        // Each handler runs for every line, so the earlier of two power: lines is refused even
        // though the later one would have overwritten it.
        String first = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("power", List.of("-3"), 2),
                new Directive("power", List.of("5"), 3)));
        assertTrue(first.contains("line: 2 of file: test.txt"), first);
        assertTrue(first.contains("negative power"), first);

        // And the later of two is refused when the earlier was fine.
        String second = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("power", List.of("5"), 2),
                new Directive("power", List.of("-3"), 3)));
        assertTrue(second.contains("line: 3 of file: test.txt"), second);

        String level = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("level", List.of("high"), 2),
                new Directive("level", List.of("5"), 3)));
        assertTrue(level.contains("line: 2 of file: test.txt"), level);
        assertTrue(level.contains("invalid level"), level);

        // Two good lines: the last one wins.
        List<Activation> out = new ActivationAssembler().assemble(List.of(record(
                new Directive("name", List.of("T"), 1),
                new Directive("power", List.of("4"), 2),
                new Directive("power", List.of("7"), 3))), "test.txt");
        assertEquals(7, out.get(0).getPower());
    }

    @Test
    void aBadEffectAndABadNumberReportTheNumberHereWhereCReportsTheEffectNearestTheTop() {
        // Accepted deviation (Accepted_Deviations.md, Activation): the effect directives are
        // assembled after the numbers, so the level: on line 3 is reported. C quits on the
        // effect: on line 2. Effect2Assembler is never reached, so no effect registry is needed.
        String message = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("effect", List.of("NOTAREALEFFECT"), 2),
                new Directive("level", List.of("high"), 3)));
        assertTrue(message.contains("line: 3 of file: test.txt"), message);
        assertTrue(message.contains("invalid level"), message);
    }

    @Test
    void anUnknownDirectiveStopsTheLoadAndNamesItsLine() {
        // The grammar only builds the ten directives C registers; this is a hand-built record.
        String message = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("bogus", List.of("x"), 7)));
        assertEquals("Activation at line: 7 of file: test.txt has an unknown directive: bogus", message);

        // The unknown name is refused whether or not a name: came first.
        assertEquals("Activation at line: 4 of file: test.txt has an unknown directive: bogus",
                stopMessage(record(new Directive("bogus", List.of(), 4))));
    }

    @Test
    void aDirectiveAheadOfTheNameStopsTheLoadAsInC() {
        // C: parser_priv is NULL until a name: line makes the record, so every other handler
        // returns PARSE_ERROR_MISSING_RECORD_HEADER.
        for (String name : List.of("aim", "level", "power", "effect", "effect-yx", "dice", "expr", "msg", "desc")) {
            String message = stopMessage(record(new Directive(name, List.of("1"), 5)));
            assertEquals("Activation at line: 5 of file: test.txt has a directive: " + name
                    + " before the name directive has been found", message);
        }
    }

    /**
     * C makes a {@code struct activation} only in {@code parse_act_name}, so a record with no
     * directives at all cannot exist there. The grammar cannot build one either (its
     * {@code activation} rule starts with {@code name}), so only a hand-built record reaches this,
     * and it stops the load. There is no directive to take a line from, so the message names the
     * file and nothing else is pinned about its wording. A good record before it does not save the
     * load, as C stops on the first failure.
     *
     * <p>Function aRecordWithNoDirectivesStopsTheLoad coded on 261213, commented in full on 261213.
     */
    @Test
    void aRecordWithNoDirectivesStopsTheLoad() {
        String message = stopMessage(record());
        assertTrue(message.contains("test.txt"), message);

        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new ActivationAssembler().assemble(
                        List.of(record(new Directive("name", List.of("T"), 1)), record()), "test.txt"));
        assertTrue(thrown.getMessage().contains("test.txt"), thrown.getMessage());
    }

    /**
     * A {@code name:} whose value is the empty string would give an activation with a blank name,
     * which C cannot make from a line that has a name field at all (an empty field is
     * {@code PARSE_ERROR_MISSING_FIELD}). The grammar always gives {@code NAME_STRING} at least
     * one character, so only a hand-built record reaches this. When the empty name is the whole
     * record the load stops at the line of the record's first directive; when another directive
     * follows it, that directive is refused as coming before the name, at its own line, as C
     * refuses a handler that has no record header.
     *
     * <p>Function aNameWithAnEmptyValueStopsTheLoad coded on 261213, commented in full on 261213.
     */
    @Test
    void aNameWithAnEmptyValueStopsTheLoad() {
        String alone = stopMessage(record(new Directive("name", List.of(""), 5)));
        assertTrue(alone.contains("test.txt"), alone);
        assertTrue(alone.contains("line: 5"), alone);

        String followed = stopMessage(record(new Directive("name", List.of(""), 5),
                new Directive("aim", List.of("1"), 6)));
        assertEquals("Activation at line: 6 of file: test.txt has a directive: aim"
                + " before the name directive has been found", followed);
    }

    @Test
    void aDirectiveWithOtherThanOneValueStopsTheLoadAndListsTheValues() {
        // Each of these is registered in C with a single field ("name str name", "aim uint aim", ...).
        for (String name : List.of("name", "aim", "level", "power", "msg", "desc")) {
            String two = stopMessage(record(new Directive("name", List.of("T"), 1),
                    new Directive(name, List.of("1", "2"), 6)));
            assertEquals("Activation at line: 6 of file: test.txt has an incorrect number of " + name
                    + " values (should be 1): 1, 2", two);

            String none = stopMessage(record(new Directive("name", List.of("T"), 1),
                    new Directive(name, List.of(), 6)));
            assertEquals("Activation at line: 6 of file: test.txt has an incorrect number of " + name
                    + " values (should be 1): ", none);
        }
    }

    @Test
    void aSecondMsgOrDescLineIsAppendedToTheFirstAsCDoes() {
        // string_append: no separator between the lines.
        List<Activation> out = new ActivationAssembler().assemble(List.of(record(
                new Directive("name", List.of("T"), 1),
                new Directive("msg", List.of("You fire"), 2),
                new Directive("desc", List.of("fires"), 3),
                new Directive("msg", List.of(" a bolt."), 4),
                new Directive("desc", List.of(" a bolt"), 5))), "test.txt");

        assertEquals("You fire a bolt.", out.get(0).getMessage());
        assertEquals("fires a bolt", out.get(0).getDesc());
    }

    @Test
    void aNumberTooBigForAnIntIsClampedHereWhereCWraps() throws Exception {
        // Accepted deviation. C: strtol saturates at 64 bits and the int keeps the low 32, so
        // 99999999999999 becomes 276447231 and 3000000000 becomes -1294967296. Java clamps.
        assertEquals(Integer.MAX_VALUE, level(one("", "99999999999999", "")));
        assertEquals(Integer.MAX_VALUE, level(one("", "3000000000", "")));
        assertEquals(Integer.MAX_VALUE, level(one("", "2147483648", "")));
        assertEquals(Integer.MAX_VALUE, one("", "", "99999999999").getPower());
        assertEquals(Integer.MAX_VALUE, one("", "", "3000000000").getPower());
        // 2^64 + 5 must clamp, not wrap to 5 on the way: the clamp is applied to the whole number.
        assertEquals(Integer.MAX_VALUE, level(one("", "18446744073709551621", "")));
    }

    @Test
    void aNegativeNumberTooBigForAnIntClampsToIntMinHereWhereCWraps() throws Exception {
        assertEquals(Integer.MIN_VALUE, level(one("", "-99999999999999", "")));
        assertEquals(Integer.MIN_VALUE, level(one("", "-3000000000", "")));
        assertEquals(Integer.MIN_VALUE, level(one("", "-2147483648", "")));
        assertEquals(-2147483647, level(one("", "-2147483647", "")));
        assertEquals(Integer.MIN_VALUE, level(one("", "-18446744073709551621", "")));
    }

    @Test
    void anAimOutsideTheIntRangeClampsToTrueHereWhereCWrapsAMultipleOfTwoToTheThirtyTwoToFalse() throws Exception {
        // Accepted deviation 2026-12-07 (the global clamp entry in Accepted_Deviations.md, which also
        // names aim:4294967296). C: strtoul saturates at 64 bits and the int keeps the low 32, so
        // 4294967296 and 8589934592 are 0, so false, and 2147483648 stays non-zero, so true.
        // Java clamps to Integer.MAX_VALUE, so every one of them is true.
        assertTrue(aim(one("2147483648", "", "")));      // C: true as well
        assertTrue(aim(one("0777777777777", "", "")));   // C: low 32 bits all ones, true as well
        assertTrue(aim(one("4294967296", "", "")));      // C: false
        assertTrue(aim(one("8589934592", "", "")));      // C: false
        assertTrue(aim(one("-4294967296", "", "")));     // C refuses a leading '-' on a uint
    }

    @Test
    void anAimAtTheTopOfTheIntRangeIsTrue() throws Exception {
        assertTrue(aim(one("2147483647", "", "")));
    }

    @Test
    void anAimAtTheTopOfTheUnsignedRangeIsTrueAsInC() throws Exception {
        // parse_act_aim: "int val = parser_getuint(p, "aim")" then "val ? true : false".
        // 4294967295 (UINT_MAX) is -1 once it is in the int, so non-zero, so true. 4294967297 is
        // 2^32 + 1, whose low 32 bits are 1, so true as well. Java clamps to Integer.MAX_VALUE: true.
        assertTrue(aim(one("4294967295", "", "")));
        assertTrue(aim(one("4294967297", "", "")));
        assertTrue(aim(one("0xFFFFFFFF", "", "")));
    }

    @Test
    void aRepeatedAimOrLevelLineIsCheckedAndTheLastGoodOneWinsAsInC() throws Exception {
        // parse_act_aim and parse_act_level each overwrite their field on every line they run for.
        List<Activation> out = new ActivationAssembler().assemble(List.of(record(
                new Directive("name", List.of("T"), 1),
                new Directive("aim", List.of("1"), 2),
                new Directive("aim", List.of("0"), 3),
                new Directive("level", List.of("9"), 4),
                new Directive("level", List.of("-2"), 5))), "test.txt");
        assertFalse(out.get(0).isAim());
        assertEquals(-2, out.get(0).getLevel());

        // A bad earlier line stops the load even though a good later one would have replaced it.
        String message = stopMessage(record(new Directive("name", List.of("T"), 1),
                new Directive("aim", List.of("abc"), 2),
                new Directive("aim", List.of("1"), 3)));
        assertTrue(message.contains("line: 2 of file: test.txt"), message);
        assertTrue(message.contains("invalid aim"), message);
    }

    @Test
    void anOctalNumberTooBigForAnIntIsClampedToo() throws Exception {
        // 0777777777777 is 8^12 - 1, far past an int.
        assertEquals(Integer.MAX_VALUE, level(one("", "0777777777777", "")));
        assertEquals(Integer.MIN_VALUE, level(one("", "-0777777777777", "")));
    }

    @Test
    void theResultIsInReverseFileOrderAndNumberedFromZero() {
        List<Activation> out = new ActivationAssembler().assemble(
                List.of(rec("FIRST", "0", "5", "1", 2), rec("SECOND", "1", "6", "2", 6), rec("THIRD", "0", "7", "3", 10)),
                "test.txt");

        assertEquals(List.of("THIRD", "SECOND", "FIRST"), out.stream().map(Activation::getName).toList());
    }

    @Test
    void eachActivationIsNumberedByItsPlaceInTheReversedListFromZero() throws Exception {
        // finish_parse_act numbers the prepended list from its head, so the last record is first.
        // C counts from 1; the accepted base-0 deviation makes the Java index one lower.
        List<Activation> out = new ActivationAssembler().assemble(
                List.of(rec("FIRST", "0", "5", "1", 2), rec("SECOND", "1", "6", "2", 6), rec("THIRD", "0", "7", "3", 10)),
                "test.txt");

        assertEquals(0, field(out.get(0), "index"));
        assertEquals(1, field(out.get(1), "index"));
        assertEquals(2, field(out.get(2), "index"));
    }

    @Test
    void messageAndDescPassThroughUnchangedAndNullStaysNull() throws Exception {
        // parse_act_msg and parse_act_desc string_append onto a zero-filled record: absent is NULL.
        List<Activation> out = new ActivationAssembler().assemble(
                List.of(recText("BOTH", "You fire.", "fires a bolt", 2),
                        recText("NEITHER", null, null, 6)),
                "test.txt");

        assertEquals(null, field(out.get(0), "message"));
        assertEquals(null, field(out.get(0), "desc"));
        assertEquals("You fire.", field(out.get(1), "message"));
        assertEquals("fires a bolt", field(out.get(1), "desc"));
    }

    @Test
    void aRecordWithNoEffectsGivesAnEmptyEffectListWhereCHoldsNull() throws Exception {
        // C's act->effect stays NULL; the Java list is empty, never null, so copy() can walk it.
        List<?> effects = (List<?>) field(one("", "", ""), "effects");

        assertTrue(effects.isEmpty());
    }

    @Test
    void anEmptyRecordListAssemblesToAnEmptyList() {
        assertTrue(new ActivationAssembler().assemble(List.of(), "test.txt").isEmpty());
    }

    @Test
    void theNameIsKeptWholeWithItsCaseAndBlanksAsCReadsAStr() {
        // parse_act_name: string_make(parser_getstr(p, "name")) - the str is not trimmed or folded.
        List<Activation> out = new ActivationAssembler().assemble(
                List.of(rec("Cure Light  Wounds ", "", "", "", 2)), "test.txt");

        assertEquals("Cure Light  Wounds ", out.get(0).getName());
    }

    @Test
    void aDiceExprOrEffectYxLineWithNoEffectBeforeItIsDroppedAsInC() {
        // parse_act_dice, parse_act_expr and parse_act_effect_yx all return PARSE_ERROR_NONE when
        // act->effect is NULL. The record loads and holds no effects, so no effect registry is
        // reached and nothing is thrown, even for a dice string C would have refused.
        List<Activation> out = new ActivationAssembler().assemble(List.of(record(
                new Directive("name", List.of("T"), 1),
                new Directive("dice", List.of("not dice"), 2),
                new Directive("expr", List.of("B", "PLAYER_LEVEL", "* 2"), 3),
                new Directive("effect-yx", List.of("2", "3"), 4),
                new Directive("level", List.of("5"), 5))), "test.txt");

        assertEquals(1, out.size());
        assertTrue(out.get(0).getEffects().isEmpty());
        assertEquals(5, out.get(0).getLevel());
    }

    @Test
    void twoRecordsWithTheSameNameAreBothKeptAsInC() {
        // parse_act_name allocates a new activation for every name: line and never looks for a
        // duplicate, so the file's two records both reach activations[].
        List<Activation> out = new ActivationAssembler().assemble(
                List.of(rec("SAME", "0", "1", "1", 2), rec("SAME", "1", "9", "9", 6)), "test.txt");

        assertEquals(2, out.size());
        assertEquals(9, out.get(0).getPower());
        assertEquals(1, out.get(1).getPower());
    }

    @Test
    void msgAndDescDoNotCarryFromOneRecordIntoTheNext() {
        // Each name: line zero-fills a new record, so the second record's msg: and desc: start
        // from NULL and do not append to the first's.
        List<Activation> out = new ActivationAssembler().assemble(
                List.of(recText("FIRST", "One.", "first", 2), recText("SECOND", "Two.", "second", 6)),
                "test.txt");

        assertEquals("Two.", out.get(0).getMessage());
        assertEquals("second", out.get(0).getDesc());
        assertEquals("One.", out.get(1).getMessage());
        assertEquals("first", out.get(1).getDesc());
    }
}
