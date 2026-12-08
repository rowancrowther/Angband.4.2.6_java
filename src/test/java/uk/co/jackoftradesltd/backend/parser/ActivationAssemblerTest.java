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
 *       fault reported is the first of {@code aim:}, {@code level:}, {@code power:};</li>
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
    void aRecordWithSeveralFaultsReportsAimThenLevelThenPower() {
        // Accepted deviation: C reports the fault nearest the top of the block; the assembler
        // checks aim:, then level:, then power:, whatever order the lines came in.
        assertTrue(stopMessage("abc", "high", "-3").contains("aim"));
        assertTrue(stopMessage("0", "high", "-3").contains("invalid level"));
        assertTrue(stopMessage("0", "5", "-3").contains("negative power"));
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
}
