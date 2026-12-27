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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.Activation;
import uk.co.jackoftradesltd.middle.effect.Earthquake;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.effect.EffectSubTypeEnum;
import uk.co.jackoftradesltd.middle.effect.Expression;
import uk.co.jackoftradesltd.middle.enums.*;
import uk.co.jackoftradesltd.middle.monsters.enums.MonTimed;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reader/assembly tests for {@link ActivationReader} (grammar-suite reader-track R4).
 *
 * <p>The happy-path tests run against the real {@code lib/gamedata/activation.txt}; the
 * error-path tests write small malformed files to a temp directory. They exercise the two
 * outcomes of a load end to end:
 * <ul>
 *   <li>a clean file yields all items;</li>
 *   <li>a parse error (checkpoint 1) throws {@code ParseCancellationException}, and a data error
 *       (checkpoint 2) throws {@link DataFileParseException} naming the source line, so nothing
 *       loads.</li>
 * </ul>
 *
 * <p>{@link Activation} exposes only {@code getName()} and {@code getPower()}, so the other
 * fields ({@code aim}, {@code level}, {@code message}, {@code desc} and the effect list) are read by
 * reflection, as {@code ActivationIndexTest} reads {@code index}.
 *
 * <p>The second half pins the reader's own contract against {@code act_parser} in
 * {@code obj-init.c}. The totals and spot-checked records are worked out from the upstream
 * {@code activation.txt} (163 records, 57 of them aimed, level sum 5173, power sum 1758, 312 effects,
 * 48 messages, 116 records with a description); the list is in C's last-first order, which
 * {@code finish_parse_act} produces by filling {@code activations} from the head of a chain that
 * {@code parse_act_name} builds by prepending; the directives may come in any order and a repeated
 * {@code aim:}, {@code level:} or {@code power:} overwrites. The last group pins what the grammar and
 * assembler now do as C does ({@code msg:} and {@code desc:} appended, an absent one {@code null},
 * any non-zero {@code aim:} true, base 0 numbers). The differences that remain are accepted
 * deviations, recorded in {@code docs/Accepted_Deviations.md} and pinned once each in
 * {@code ActivationAssemblerTest}, not here.
 *
 * <p>Since 261022 a bad record stops the load: the tests that used to expect a soft error and a
 * short list now expect {@code DataFileParseException}, and the reading of {@code aim:},
 * {@code level:} and {@code power:} follows C's base 0 {@code strtol} (octal after a leading
 * {@code 0}, any non-zero {@code aim:} true, a {@code -} refused on {@code power:}). The clamp on a
 * number too big for an int and the sign read on {@code aim:} are accepted deviations from C, and
 * their one pin each is in {@code ActivationAssemblerTest}.
 *
 * <p>Class ActivationReaderTest coded before 261017, extended and commented in full on 261017,
 * updated on 261022 for the stop-the-load policy, on 261105 for the removal of the soft-error
 * path, and on 261205 for stale comments and the accepted-deviation pins that duplicated
 * {@code ActivationAssemblerTest}.
 *
 * @author Rowan Crowther
 */
class ActivationReaderTest {

    /**
     * The real shipped data file, relative to the Gradle working directory (project root).
     */
    private static final String REAL_FILE = "lib/gamedata/activation.txt";

    @TempDir
    Path tempDir;

    /**
     * Writes {@code content} to a file in the temp dir and returns its absolute path.
     */
    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    @Test
    void parseWithResultLoadsAllRecordsCleanly() throws IOException {
        ParseResult<Activation> result = new ActivationReader().parseWithResults(REAL_FILE);

        // A clean load: no exception was thrown, and the file has records.
        assertFalse(result.items().isEmpty());
        // C's activations[] runs in reverse file order, so the last record, DRAGON_POWER, is first
        assertEquals("DRAGON_POWER", result.items().get(0).getName());
    }

    @Test
    void parseShimReturnsTheItems() throws IOException {
        List<Activation> activations = new ActivationReader().parse(REAL_FILE);

        assertFalse(activations.isEmpty());
        // C's activations[] runs in reverse file order, so the last record, DRAGON_POWER, is first
        assertEquals("DRAGON_POWER", activations.get(0).getName());
    }

    @Test
    void unresolvableEffectStopsTheLoadAsInC() throws IOException {
        // NOTAREALEFFECT is not a known effect type. In C, parse_act_effect returns the error from
        // grab_effect_data (grab_name finds no such effect) and print_error quits. Effect2Assembler
        // throws the DataFileParseException itself, so nothing loads. The message names the line
        // of the effect: line, as C's parser reports the line it was reading: name is line 1,
        // aim 2, level 3, power 4, effect 5.
        String path = tempFile("bad-data.txt",
                "name:TEST_BAD\naim:0\nlevel:5\npower:1\neffect:NOTAREALEFFECT\ndesc:bad activation\n");

        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new ActivationReader().parseWithResults(path));

        assertTrue(thrown.getMessage().contains("invalid effect index value: NOTAREALEFFECT"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("line: 5"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("bad-data.txt"), thrown.getMessage());
    }

    @Test
    void aSyntaxErrorThrowsAndNothingLoads() throws IOException {
        // A record must begin with "name:"; this one starts with "power:" - a syntax error
        // (checkpoint 1), thrown from GrammarDriver.run before the assembler is reached.
        String path = tempFile("bad-syntax.txt", "power:5\n");

        assertThrows(ParseCancellationException.class, () -> new ActivationReader().parseWithResults(path));

    }

    // ---- fixture helpers -------------------------------------------------


    /**
     * A complete, valid single record named {@code T}, with {@code extra} appended after its lines.
     * The {@code CURE:POISONED} effect resolves without any registry being seeded.
     */
    private static String record(String extra) {
        return "name:T\naim:0\nlevel:1\npower:1\neffect:CURE:POISONED\n" + extra;
    }

    private ParseResult<Activation> load(String name, String content) throws IOException {
        return new ActivationReader().parseWithResults(tempFile(name, content));
    }

    /**
     * Loads {@code content} and returns its only activation, failing if the load throws or the
     * number of items is not 1.
     */
    private Activation loadOne(String content) throws IOException {
        ParseResult<Activation> result = load("one.txt", content);
        assertEquals(1, result.items().size());
        return result.items().get(0);
    }

    /**
     * Asserts the load failed closed: a hard error, so no items at all.
     */
    private void assertHardError(String content) throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("hard.txt", content));
    }

    private static Object field(Activation a, String name) throws Exception {
        Field f = Activation.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(a);
    }

    private static boolean aim(Activation a) throws Exception {
        return (boolean) field(a, "aim");
    }

    private static int level(Activation a) throws Exception {
        return (int) field(a, "level");
    }

    private static String message(Activation a) throws Exception {
        return (String) field(a, "message");
    }

    private static String desc(Activation a) throws Exception {
        return (String) field(a, "desc");
    }

    private static int effectCount(Activation a) throws Exception {
        return ((List<?>) field(a, "effects")).size();
    }

    /**
     * An effect's {@code y}, {@code x} and the base of its rolled dice, as {@code "y,x,base"}.
     * A plain {@code dice:} line such as {@code dice:20} is parsed to a {@code Random} at load
     * ({@code Effect2Assembler.parseDice}), so it shows here, where {@link EffectProbe#yxBase}
     * reads only the raw {@code diceString} kept for a {@code $} dice string. An effect with no
     * {@code dice:} line has a null {@code dice}, as C's {@code effect->dice} is NULL until a
     * {@code dice:} line sets it, so the base shows as {@code "null"}, which is not the same as
     * a {@code dice:0} line (base 0).
     */
    private static String yxDice(Object effect) {
        Effect e = (Effect) effect;
        return e.getY() + "," + e.getX() + "," + (e.getDice() == null ? "null" : e.getDice().getBase());
    }

    /**
     * The only effect of the only activation in {@code content}, which must have exactly one.
     */
    private Effect loadOneEffect(String content) throws Exception {
        Activation a = loadOne(content);
        assertEquals(1, effectCount(a));
        return (Effect) ((List<?>) field(a, "effects")).getFirst();
    }

    private static Activation named(List<Activation> all, String name) {
        return all.stream().filter(a -> a.getName().equals(name)).findFirst().orElseThrow();
    }

    /**
     * The {@code name:} values of {@link #REAL_FILE} in file order, read line by line with no
     * parser involved.
     */
    private static List<String> namesInTheFile() throws IOException {
        List<String> names = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(REAL_FILE))) {
            if (line.startsWith("name:")) {
                names.add(line.substring("name:".length()));
            }
        }
        return names;
    }

    // ---- The shipped file against the upstream file -----------------------

    @Test
    void theShippedFileLoadsEveryRecordInCsLastFirstOrder() throws IOException {
        List<Activation> items = new ActivationReader().parseWithResults(REAL_FILE).items();

        List<String> expected = namesInTheFile().reversed();
        assertEquals(163, expected.size());
        assertEquals(expected, items.stream().map(Activation::getName).toList());
        assertEquals("DRAGON_POWER", items.getFirst().getName());
        assertEquals("CURE_POISON", items.getLast().getName());
    }

    @Test
    void theShippedFileTotalsAgreeWithTheUpstreamFile() throws Exception {
        List<Activation> items = new ActivationReader().parseWithResults(REAL_FILE).items();

        int aimed = 0, levels = 0, powers = 0, effects = 0, messages = 0, descriptions = 0;
        for (Activation a : items) {
            if (aim(a)) aimed++;
            levels += level(a);
            powers += a.getPower();
            effects += effectCount(a);
            if (message(a) != null) messages++;
            if (desc(a) != null) descriptions++;
        }

        // Worked out from the upstream activation.txt: 57 aim:1, level and power sums, 312 effect:
        // lines, 48 msg: lines (one per record), 118 desc: lines on 116 records.
        assertEquals(57, aimed);
        assertEquals(5173, levels);
        assertEquals(1758, powers);
        assertEquals(312, effects);
        assertEquals(48, messages);
        assertEquals(116, descriptions);
    }

    @Test
    void spotCheckedRecordsAgreeWithTheUpstreamFile() throws Exception {
        List<Activation> items = new ActivationReader().parseWithResults(REAL_FILE).items();

        Activation curePoison = named(items, "CURE_POISON");
        assertFalse(aim(curePoison));
        assertEquals(5, level(curePoison));
        assertEquals(1, curePoison.getPower());
        assertEquals(1, effectCount(curePoison));
        assertEquals("neutralizes poison", desc(curePoison));
        assertNull(message(curePoison));

        Activation fireBolt = named(items, "FIRE_BOLT");
        assertTrue(aim(fireBolt));
        assertEquals(1, level(fireBolt));
        assertEquals(5, fireBolt.getPower());
        assertEquals(1, effectCount(fireBolt));
        assertEquals("Your {kind} {is} covered in fire...", message(fireBolt));
        assertNull(desc(fireBolt));

        Activation dragonPower = named(items, "DRAGON_POWER");
        assertTrue(aim(dragonPower));
        assertEquals(57, level(dragonPower));
        assertEquals(25, dragonPower.getPower());
        assertEquals(1, effectCount(dragonPower));

        // Two effect: lines, each followed by an effect-yx: line.
        Activation detectTreasure = named(items, "DETECT_TREASURE");
        assertEquals(2, effectCount(detectTreasure));
        assertEquals(5, level(detectTreasure));
        assertEquals(6, detectTreasure.getPower());
        assertEquals("detects gold and objects nearby", desc(detectTreasure));

        // dice: with an expr: line.
        Activation protEvil = named(items, "PROTEVIL");
        assertEquals(40, level(protEvil));
        assertEquals(1, effectCount(protEvil));
        assertEquals("The {kind} let{s} out a shrill wail...", message(protEvil));
    }

    @Test
    void parseGivesTheSameListAsParseWithResult() throws IOException {
        ActivationReader reader = new ActivationReader();

        List<String> viaParse = reader.parse(REAL_FILE).stream().map(Activation::getName).toList();
        List<String> viaResult = reader.parseWithResults(REAL_FILE).items().stream()
                .map(Activation::getName).toList();

        assertEquals(viaResult, viaParse);
    }

    @Test
    void aMissingFileIsAnIoExceptionWhereCQuits() {
        // run_parse_act calls parse_file_quit_not_found, which quits; here the caller gets an
        // IOException to decide that for itself.
        assertThrows(IOException.class,
                () -> new ActivationReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
        assertThrows(IOException.class,
                () -> new ActivationReader().parse(tempDir.resolve("absent.txt").toString()));
    }

    // ---- The reader's contract -------------------------------------------

    @Test
    void aRepeatedAimLevelOrPowerKeepsTheLastValue() throws Exception {
        // parse_act_aim, parse_act_level and parse_act_power each overwrite their field.
        Activation a = loadOne("name:T\naim:0\naim:1\nlevel:3\nlevel:9\npower:4\npower:7\n"
                + "effect:CURE:POISONED\n");

        assertTrue(aim(a));
        assertEquals(9, level(a));
        assertEquals(7, a.getPower());
    }

    @Test
    void aBadPowerLineStopsTheLoadEvenWhenAGoodRepeatFollowsIt() throws IOException {
        // C runs parse_act_power on every line it reads, and "power uint power" refuses the -3 on
        // line 2, so the load quits before the good power: on line 3 can overwrite it. A parse
        // record that kept only the last directive of each name would load this cleanly, which the
        // passing repeats above cannot tell apart. (A non-numeric aim: or level: is a syntax error
        // in the grammar, so power: is the directive whose bad value reaches the assembler.)
        String path = tempFile("repeat-power.txt", "name:T\npower:-3\npower:1\neffect:CURE:POISONED\n");

        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new ActivationReader().parseWithResults(path));

        assertTrue(thrown.getMessage().contains("negative power"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("line: 2"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("repeat-power.txt"), thrown.getMessage());
    }

    @Test
    void directivesMayComeInAnyOrderAfterTheName() throws Exception {
        // The handlers only need the record header, so desc: and msg: may precede the effect and
        // the numbers may come last.
        Activation a = loadOne("name:T\ndesc:d\neffect:CURE:POISONED\nmsg:m\npower:7\nlevel:3\naim:1\n");

        assertTrue(aim(a));
        assertEquals(3, level(a));
        assertEquals(7, a.getPower());
        assertEquals("m", message(a));
        assertEquals("d", desc(a));
        assertEquals(1, effectCount(a));
    }

    @Test
    void anAbsentAimLevelAndPowerAreFalseAndZero() throws Exception {
        // mem_zalloc leaves the three at false, 0, 0.
        Activation a = loadOne("name:T\neffect:CURE:POISONED\n");

        assertFalse(aim(a));
        assertEquals(0, level(a));
        assertEquals(0, a.getPower());
    }

    @Test
    void severalEffectsAreKept() throws Exception {
        Activation a = loadOne(record("effect:CURE:BLIND\neffect:CURE:CONFUSED\n"));

        assertEquals(3, effectCount(a));
    }

    @Test
    void twoRecordsSharingANameBothLoadWithTheLaterFirst() throws Exception {
        // C keeps both; findact walks activations[] from slot 1, which is the later record.
        ParseResult<Activation> result = load("dup.txt", "name:T\nlevel:1\neffect:CURE:POISONED\n\nname:T\nlevel:2\neffect:CURE:POISONED\n");

        assertEquals(2, result.items().size());
        assertEquals(2, level(result.items().get(0)));
        assertEquals(1, level(result.items().get(1)));
    }

    @Test
    void aColonInADescriptionOrMessageIsKept() throws Exception {
        // desc and msg are the last field of their line, so parser_parse hands over the whole rest.
        Activation a = loadOne(record("msg:a:b\ndesc:c:d\n"));

        assertEquals("a:b", message(a));
        assertEquals("c:d", desc(a));
    }

    @Test
    void aDescriptionKeepsItsLeadingSpace() throws Exception {
        // The shipped file continues a description with "desc: could go"; the space is data.
        Activation a = loadOne(record("desc: could go\n"));

        assertEquals(" could go", desc(a));
    }

    @Test
    void commentsAndBlankLinesAreIgnored() throws Exception {
        Activation a = loadOne("# a comment\n\nname:T\n# another\nlevel:4\n\neffect:CURE:POISONED\n");

        assertEquals(4, level(a));
    }

    @Test
    void anEmptyDescOrMsgIsAHardErrorAsInC() throws IOException {
        // strtok(sp, "") on an empty remainder gives NULL, so parser_parse returns
        // PARSE_ERROR_MISSING_FIELD for the str field.
        assertHardError(record("desc:\n"));
        assertHardError(record("msg:\n"));
    }

    @Test
    void aNumericDirectiveWithNoNumberIsAHardError() throws IOException {
        assertHardError("name:T\naim:\neffect:CURE:POISONED\n");
        assertHardError("name:T\nlevel:\neffect:CURE:POISONED\n");
        assertHardError("name:T\npower:\neffect:CURE:POISONED\n");
    }

    @Test
    void aDirectiveBeforeTheNameIsAHardError() throws IOException {
        // PARSE_ERROR_MISSING_RECORD_HEADER in C.
        assertHardError("aim:1\nname:T\neffect:CURE:POISONED\n");
        assertHardError("desc:d\nname:T\neffect:CURE:POISONED\n");
    }

    @Test
    void anUnreadableRecordAfterAGoodOneStillCostsTheWholeFile() throws IOException {
        // A syntax error anywhere is fatal for the file, where C would have loaded the records
        // before it and then quit.
        assertHardError(record("\nname:U\nlevel:x\neffect:CURE:POISONED\n"));
    }

    @Test
    void aBadRecordStopsTheLoadEvenWithAGoodOneAfterIt() throws IOException {
        // C quits on the first line that fails, so the second record is never read. The first
        // record's power is negative, which "power uint power" refuses. BAD's power: is line 2.
        String path = tempFile("partial.txt", "name:BAD\npower:-3\neffect:CURE:POISONED\n\nname:GOOD\nlevel:2\n"
                        + "effect:CURE:POISONED\n");

        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new ActivationReader().parseWithResults(path));

        assertTrue(thrown.getMessage().contains("negative power"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("line: 2"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("partial.txt"), thrown.getMessage());
    }

    // ---- Where the grammar and assembler once differed from C, now as in C -----

    @Test
    void aSecondDescLineIsAppendedToTheFirstAsCDoes() throws Exception {
        // parse_act_desc runs act->desc = string_append(act->desc, ...), so C gives "ab".
        Activation a = loadOne(record("desc:a\ndesc:b\n"));

        assertEquals("ab", desc(a));
    }

    @Test
    void theShippedTeleLongAndResistAllKeepBothDescLinesAsCDoes() throws Exception {
        List<Activation> items = new ActivationReader().parseWithResults(REAL_FILE).items();

        assertEquals("teleports you randomly about 60 per cent of the largest distance you could go",
                desc(named(items, "TELE_LONG")));
        assertEquals("grants temporary resistance to acid, electricity, fire, cold and poison for 1d20+20 turns",
                desc(named(items, "RESIST_ALL")));
    }

    @Test
    void aSecondMsgLineIsAppendedToTheFirstAsCDoes() throws Exception {
        // parse_act_msg runs act->message = string_append(act->message, ...), so C gives "ab".
        Activation a = loadOne(record("msg:a\nmsg:b\n"));

        assertEquals("ab", message(a));
    }

    @Test
    void aRecordWithOnlyANameLoadsAsInC() throws IOException {
        // parse_act_name builds a complete record on its own.
        assertEquals(1, load("name-only.txt", "name:T\n").items().size());
    }

    @Test
    void aFileWithNoRecordsLoadsNothingAsInC() throws IOException {
        // finish_parse_act copes with an empty chain: act_max becomes 1, only the blank slot.
        assertEquals(0, load("no-records.txt", "").items().size());
    }

    @Test
    void aNameOfLowerCaseLettersOrBlanksLoadsAsInC() throws IOException {
        // name is "str name" in C, so any text to the end of the line is the name.
        assertEquals("lower", loadOne("name:lower\neffect:CURE:POISONED\n").getName());
        assertEquals("TWO WORDS", loadOne("name:TWO WORDS\neffect:CURE:POISONED\n").getName());
    }

    @Test
    void aNameKeepsItsTrailingBlanksAsInC() throws IOException {
        // C keeps "T  " as the name, both blanks included.
        Activation a = loadOne("name:T  \neffect:CURE:POISONED\n");

        assertEquals("T  ", a.getName());
    }

    @Test
    void aNegativePowerStopsTheLoadAsInC() throws IOException {
        // "power uint power": parser_parse refuses a token starting with '-', even -0.
        for (String power : List.of("-3", "-0")) {
            String path = tempFile("negpower.txt", record("power:" + power + "\n"));

            DataFileParseException thrown = assertThrows(DataFileParseException.class,
                    () -> new ActivationReader().parseWithResults(path));

            assertTrue(thrown.getMessage().contains("negative power directive: " + power), thrown.getMessage());
        }
    }

    @Test
    void anyNonZeroAimIsTrueAsInC() throws Exception {
        // parse_act_aim: act->aim = val ? true : false.
        assertTrue(aim(loadOne(record("aim:2\n"))));
        assertTrue(aim(loadOne(record("aim:01\n"))));
        assertTrue(aim(loadOne(record("aim:1\n"))));
        assertFalse(aim(loadOne(record("aim:0\n"))));
        // strtoul base 0 reads "08" as octal 0 and stops at the 8.
        assertFalse(aim(loadOne(record("aim:08\n"))));
    }

    @Test
    void aLeadingZeroLevelIsReadAsOctalAsInC() throws Exception {
        // strtol(tok, &z, 0): 010 is 8 in C.
        assertEquals(8, level(loadOne(record("level:010\n"))));
        assertEquals(15, level(loadOne(record("level:017\n"))));
        // The read stops at the first 8 or 9, with no error.
        assertEquals(0, level(loadOne(record("level:08\n"))));
        assertEquals(1, level(loadOne(record("level:019\n"))));
        assertEquals(-8, level(loadOne(record("level:-010\n"))));
    }

    @Test
    void aHexLevelIsReadAsSixteenAsInC() throws Exception {
        // strtol(tok, &z, 0): 0x10 is 16, and a sign goes in front of the prefix. The lexer takes
        // the prefix since the effect block's number token was widened (261112).
        assertEquals(16, level(loadOne(record("level:0x10\n"))));
        assertEquals(31, level(loadOne(record("level:0X1f\n"))));
        assertEquals(-16, level(loadOne(record("level:-0x10\n"))));
        assertEquals(5, level(loadOne(record("level:+5\n"))));
        assertEquals(5, level(loadOne(record("level:5abc\n"))));
    }

    @Test
    void anAbsentMsgOrDescIsNullAsCHoldsNull() throws Exception {
        // cmd-obj.c tests !activation->message and obj-info.c tests activation->desc for NULL.
        Activation a = loadOne(record(""));

        assertNull(message(a));
        assertNull(desc(a));
    }

    @Test
    void anIndentedDirectiveLoadsAsInC() throws Exception {
        // parser_parse skips leading white space, and the shared INDENT rule in CommentsAndEol does too.
        assertEquals(4, level(loadOne("name:T\n  level:4\neffect:CURE:POISONED\n")));
    }

    @Test
    void aDiceLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        // parse_act_dice: "If there is no effect, assume that this is human and not parser error."
        Activation a = loadOne("name:T\ndice:20\neffect:CURE:POISONED\n");

        assertEquals(1, effectCount(a));
        assertEquals("0,0,null", yxDice(((List<?>) field(a, "effects")).getFirst()));
    }

    @Test
    void anEffectYxLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        // parse_act_effect_yx has the same no-effect guard as parse_act_dice.
        Activation a = loadOne("name:T\neffect-yx:22:40\neffect:CURE:POISONED\n");

        assertEquals(1, effectCount(a));
        assertEquals("0,0,null", yxDice(((List<?>) field(a, "effects")).getFirst()));
    }

    @Test
    void anExprLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        // parse_act_expr: "If there is no effect, assume that this is human and not parser error."
        Activation a = loadOne("name:T\nexpr:B:PLAYER_LEVEL:+ 0\neffect:CURE:POISONED\n");

        assertEquals(1, effectCount(a));
        assertEquals("0,0,null", yxDice(((List<?>) field(a, "effects")).getFirst()));
    }

    /**
     * C's {@code parse_act_dice} builds a fresh {@code dice_t} for every {@code dice:} line and, once
     * the string parses, frees the old one with {@code dice_free(effect->dice)}, which also frees
     * every expression bound to it. So a second complex dice leaves only the second string, and the
     * expression bound to the first is gone.
     *
     * <p>Function aSecondComplexDiceReplacesTheFirstAndItsExpressionsAsInC coded on 261208,
     * commented in full on 261208.
     */
    @Test
    void aSecondComplexDiceReplacesTheFirstAndItsExpressionsAsInC() throws Exception {
        Effect e = loadOneEffect("name:T\neffect:CURE:POISONED\ndice:$B+1\nexpr:B:PLAYER_LEVEL:+ 1\n"
                + "dice:$C+2\n");

        assertEquals("$C+2", e.getDiceString());
        assertEquals("0,0,0", yxDice(e));
        assertEquals(0, e.getExpression().size());
    }

    /**
     * An expression bound after the replacing dice belongs to the new dice alone: the earlier
     * expression is gone, the later one stays.
     *
     * <p>Function anExprAfterTheReplacingDiceBindsToTheNewDiceAsInC coded on 261208, commented in
     * full on 261208.
     */
    @Test
    void anExprAfterTheReplacingDiceBindsToTheNewDiceAsInC() throws Exception {
        Effect e = loadOneEffect("name:T\neffect:CURE:POISONED\ndice:$B+1\nexpr:B:PLAYER_LEVEL:+ 1\n"
                + "dice:$C+2\nexpr:C:SPELL_POWER:* 2\n");

        assertEquals("$C+2", e.getDiceString());
        assertEquals(1, e.getExpression().size());
        assertEquals(new Expression("C", EffectBaseType.lookup("SPELL_POWER"), "* 2"),
                e.getExpression().getFirst());
    }

    /**
     * A plain {@code dice:} after a complex one also replaces the whole {@code dice_t}: the complex
     * string and its expressions go, and the plain roll is the only dice the effect has.
     *
     * <p>Function aPlainDiceAfterAComplexOneReplacesItAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void aPlainDiceAfterAComplexOneReplacesItAsInC() throws Exception {
        Effect e = loadOneEffect("name:T\neffect:CURE:POISONED\ndice:$B+1\nexpr:B:PLAYER_LEVEL:+ 1\n"
                + "dice:2d6\n");

        assertNull(e.getDiceString());
        assertEquals(2, e.getDice().getDice());
        assertEquals(6, e.getDice().getSides());
        assertEquals(0, e.getExpression().size());
    }

    /**
     * A complex {@code dice:} after a plain one replaces the plain roll: C holds one {@code dice_t},
     * which cannot be both, so the plain 2d6 is gone and the zero roll stands in for the unrolled
     * complex string.
     *
     * <p>Function aComplexDiceAfterAPlainOneReplacesItAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void aComplexDiceAfterAPlainOneReplacesItAsInC() throws Exception {
        Effect e = loadOneEffect("name:T\neffect:CURE:POISONED\ndice:2d6\ndice:$B+1\n");

        assertEquals("$B+1", e.getDiceString());
        assertEquals("0,0,0", yxDice(e));
        assertEquals(0, e.getDice().getDice());
        assertEquals(0, e.getDice().getSides());
    }

    /**
     * A second plain {@code dice:} replaces the first, as in C.
     *
     * <p>Function aSecondPlainDiceReplacesTheFirstAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void aSecondPlainDiceReplacesTheFirstAsInC() throws Exception {
        Effect e = loadOneEffect("name:T\neffect:CURE:POISONED\ndice:2d6\ndice:3d4\n");

        assertNull(e.getDiceString());
        assertEquals(3, e.getDice().getDice());
        assertEquals(4, e.getDice().getSides());
    }

    /**
     * An {@code expr:} line on an effect with no {@code dice:} line is dropped: C's
     * {@code parse_act_expr} returns {@code PARSE_ERROR_NONE} when {@code effect->dice == NULL}. The
     * effect keeps a null {@code dice} and no string.
     *
     * <p>Function anExprBeforeAnyDiceOnTheEffectIsDroppedAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void anExprBeforeAnyDiceOnTheEffectIsDroppedAsInC() throws Exception {
        Effect e = loadOneEffect("name:T\neffect:CURE:POISONED\nexpr:B:PLAYER_LEVEL:+ 1\n");

        assertNull(e.getDice());
        assertNull(e.getDiceString());
        assertEquals(0, e.getExpression().size());
    }

    /**
     * An {@code expr:} line after a plain {@code dice:} is refused. C's {@code parse_act_expr} finds
     * a dice, so it calls {@code dice_bind_expression}, which finds no variable to bind to and
     * returns -1, giving {@code PARSE_ERROR_UNBOUND_EXPRESSION}. Java refuses it for the plain dice
     * alone, without checking that the letter appears in a complex string.
     *
     * <p>Function anExprAfterAPlainDiceIsARefusedLoadAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void anExprAfterAPlainDiceIsARefusedLoadAsInC() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("plain.txt", "name:T\neffect:CURE:POISONED\ndice:2d6\nexpr:B:PLAYER_LEVEL:+ 1\n"));

        assertTrue(thrown.getMessage().contains("a simple dice string before an expression"),
                thrown.getMessage());
    }

    /**
     * Two effects in one activation each keep their own dice: a second {@code dice:} line belongs to
     * the last effect, not the first.
     *
     * <p>Function aDiceLineBelongsToTheLastEffectAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void aDiceLineBelongsToTheLastEffectAsInC() throws Exception {
        Activation a = loadOne("name:T\neffect:CURE:POISONED\ndice:$B+1\nexpr:B:PLAYER_LEVEL:+ 1\n"
                + "effect:CURE:POISONED\ndice:2d6\n");
        List<?> effects = (List<?>) field(a, "effects");
        Effect first = (Effect) effects.get(0);
        Effect second = (Effect) effects.get(1);

        assertEquals("$B+1", first.getDiceString());
        assertEquals(1, first.getExpression().size());
        assertNull(second.getDiceString());
        assertEquals(2, second.getDice().getDice());
        assertEquals(0, second.getExpression().size());
    }

    @Test
    void aStrayEffectLineInARecordWithNoEffectLoadsAsInC() throws Exception {
        Activation a = loadOne("name:T\ndice:20\ndesc:hi\n");

        assertEquals(0, effectCount(a));
        assertEquals("hi", desc(a));
    }

    @Test
    void effectYxThenDiceOnTheSameEffectBothLoadAsInC() throws Exception {
        Activation a = loadOne("name:T\neffect:CURE:POISONED\neffect-yx:22:40\ndice:20\n");

        assertEquals(1, effectCount(a));
        assertEquals("22,40,20", yxDice(((List<?>) field(a, "effects")).getFirst()));
    }

    /**
     * C ({@code parse_act_dice}) frees the last effect's old dice and installs the new one, so a
     * second {@code dice:} on one effect replaces the first.
     *
     * <p>Function aSecondDiceLineOnOneEffectReplacesTheFirstAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void aSecondDiceLineOnOneEffectReplacesTheFirstAsInC() throws Exception {
        Activation a = loadOne("name:T\neffect:CURE:POISONED\ndice:20\ndice:30\n");

        assertEquals(1, effectCount(a));
        assertEquals("0,0,30", yxDice(((List<?>) field(a, "effects")).getFirst()));
    }

    @Test
    void diceThenEffectYxOnTheSameEffectBothLoadAsInC() throws Exception {
        Activation a = loadOne("name:T\neffect:CURE:POISONED\ndice:20\neffect-yx:22:40\n");

        assertEquals(1, effectCount(a));
        assertEquals("22,40,20", yxDice(((List<?>) field(a, "effects")).getFirst()));
    }

    /**
     * {@code act_parser} registers no {@code effect-msg}, so C gives
     * {@code PARSE_ERROR_UNDEFINED_DIRECTIVE}. The shared effect block no longer takes the line, so
     * the load stops here too.
     *
     * <p>Function anEffectMsgIsARefusedLineAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void anEffectMsgIsARefusedLineAsInC() {
        assertThrows(ParseCancellationException.class, () -> loadOne(record("effect-msg:hello\n")));
    }

    // ---- The grammar's capture of the effect-block directives ---------------

    /**
     * C registers {@code effect sym eff ?sym type ?int radius ?int other}, and
     * {@code grab_effect_data} stores the two numbers as the effect's radius and other parameter,
     * in that order. The grammar keeps all four parts of the line.
     *
     * <p>Function anEffectLineKeepsItsRadiusAndOtherNumbersInOrder coded on 261208, commented in full on 261208.
     */
    @Test
    void anEffectLineKeepsItsRadiusAndOtherNumbersInOrder() throws Exception {
        Effect both = (Effect) ((List<?>) field(
                loadOne("name:T\neffect:CURE:POISONED:3:7\n"), "effects")).getFirst();
        assertEquals(3, both.getRadius());
        assertEquals(7, both.getOtherParameter());

        // The other number is optional: with only a radius, the other parameter stays 0.
        Effect radiusOnly = (Effect) ((List<?>) field(
                loadOne("name:T\neffect:CURE:POISONED:3\n"), "effects")).getFirst();
        assertEquals(3, radiusOnly.getRadius());
        assertEquals(0, radiusOnly.getOtherParameter());
    }

    /**
     * {@code expr sym name sym base str expr}: the last field is a {@code str}, so
     * {@code parser_getstr} hands over the rest of the line, colon included. The grammar keeps
     * it whole. Whether C then accepts that operations string is the roll engine's check, which
     * is parked ("Load-time checks on {@code dice:} and {@code expr:} text" in
     * {@code docs/Parked.md}), so this pins only what the grammar captures.
     *
     * <p>Function anExprOperationsTextKeepsAColon coded on 261208, commented in full on 261208.
     */
    @Test
    void anExprOperationsTextKeepsAColon() throws Exception {
        Activation a = loadOne("name:T\neffect:CURE:POISONED\ndice:$B\nexpr:B:PLAYER_LEVEL:+ 1:2\n");

        Effect effect = (Effect) ((List<?>) field(a, "effects")).getFirst();
        assertEquals(1, effect.getExpression().size());
        assertEquals(new Expression("B", EffectBaseType.lookup("PLAYER_LEVEL"), "+ 1:2"),
                effect.getExpression().getFirst());
    }

    /**
     * {@code dice str dice} is a required {@code str}, and an empty remainder is {@code NULL} from
     * {@code strtok(sp, "")}, so {@code parser_parse} gives {@code PARSE_ERROR_MISSING_FIELD}, as
     * for an empty {@code desc:} or {@code msg:}.
     *
     * <p>Function anEmptyDiceIsAHardErrorAsInC coded on 261208, commented in full on 261208.
     */
    @Test
    void anEmptyDiceIsAHardErrorAsInC() throws IOException {
        assertHardError(record("dice:\n"));
    }

    /**
     * {@code effect-yx int y int x} needs both numbers, so {@code effect-yx:5} is
     * {@code PARSE_ERROR_MISSING_FIELD} for {@code x}, with or without an effect before it.
     *
     * <p>Function anEffectYxWithOneNumberIsAHardErrorAsInC coded on 261208, commented in full on 261208.
     */
    @Test
    void anEffectYxWithOneNumberIsAHardErrorAsInC() throws IOException {
        assertHardError(record("effect-yx:5\n"));
        assertHardError("name:T\neffect-yx:5\neffect:CURE:POISONED\n");
    }

    /**
     * {@code expr sym name sym base str expr} reads the name as any text up to the next colon, and
     * {@code parse_act_expr} returns {@code PARSE_ERROR_NONE} before it looks at the name when the
     * last effect has no dice. So {@code expr:1:...}, {@code expr:A_B:...} and {@code expr: A:...}
     * all load, with the line dropped; none is a syntax error.
     *
     * <p>Function anExprNameThatIsNotALetterOnAnEffectWithNoDiceIsDroppedAsInC coded on 261208,
     * commented in full on 261208.
     */
    @Test
    void anExprNameThatIsNotALetterOnAnEffectWithNoDiceIsDroppedAsInC() throws Exception {
        for (String name : new String[] {"1", "A_B", " A", "A1"}) {
            Activation a = loadOne("name:T\neffect:CURE:POISONED\nexpr:" + name + ":PLAYER_LEVEL:+ 0\n");

            Effect effect = (Effect) ((List<?>) field(a, "effects")).getFirst();
            assertEquals(1, effectCount(a), name);
            assertEquals(0, effect.getExpression().size(), name);
        }
    }

    /**
     * {@code dice_bind_expression} compares the names with {@code my_stricmp}, so {@code expr:b:...}
     * binds the {@code $B} of {@code dice:$B}.
     *
     * <p>Function anExprNameBindsWithoutRegardToCase coded on 261208, commented in full on 261208.
     */
    @Test
    void anExprNameBindsWithoutRegardToCase() throws Exception {
        Activation a = loadOne("name:T\neffect:CURE:POISONED\ndice:$B\nexpr:b:PLAYER_LEVEL:+ 1\n");

        Effect effect = (Effect) ((List<?>) field(a, "effects")).getFirst();
        assertEquals(1, effect.getExpression().size());
    }

    /**
     * Each of these leaves a required field of {@code expr sym name sym base str expr} empty.
     * {@code strtok} skips an empty token, so {@code expr::PLAYER_LEVEL:+ 0} and
     * {@code expr:B::+ 0} are short of their last field too: all six are
     * {@code PARSE_ERROR_MISSING_FIELD}.
     *
     * <p>Function anExprWithAMissingPartIsAHardErrorAsInC coded on 261208, commented in full on 261208.
     */
    @Test
    void anExprWithAMissingPartIsAHardErrorAsInC() throws IOException {
        for (String line : new String[] {"expr:B", "expr:B:", "expr:B:PLAYER_LEVEL", "expr:B:PLAYER_LEVEL:",
                "expr::PLAYER_LEVEL:+ 0", "expr:B::+ 0"}) {
            assertHardError("name:T\neffect:CURE:POISONED\ndice:$B\n" + line + "\n");
        }
    }

    /**
     * {@code parser_parse} ({@code parser.c}) cuts each {@code int}, {@code uint} and {@code sym}
     * field with {@code strtok(sp, ":")}, which skips empty tokens, so in C a doubled or leading
     * colon on {@code aim:}, {@code level:}, {@code power:}, {@code effect-yx:}, {@code expr:} or
     * an {@code effect:} line leaves the fields as if it were not there: {@code aim::1} is 1,
     * {@code effect-yx:1::2} is y 1 and x 2, {@code expr:B::PLAYER_LEVEL:+ 1} binds B to
     * {@code PLAYER_LEVEL}, and {@code effect:CURE:POISONED:} is {@code CURE:POISONED} with no
     * radius. Java needs a value after every colon, so each line is a syntax error. Parked
     * 2026-12-08 ("An empty part after a colon" in {@code docs/Parked.md}); no shipped line is
     * written that way. This is the one pin for the parked entry.
     *
     * <p>Function anEmptyPartAfterAColonIsRefusedHereWhereCSkipsIt coded on 261208, commented in
     * full on 261208.
     */
    @Test
    void anEmptyPartAfterAColonIsRefusedHereWhereCSkipsIt() throws IOException {
        for (String line : new String[] {"aim::1", "level::5", "power::5", "effect-yx:1::2",
                "effect:CURE:", "effect:CURE:POISONED:", "effect:CURE::POISONED",
                "expr:B::PLAYER_LEVEL:+ 1", "expr::B:PLAYER_LEVEL:+ 1"}) {
            assertHardError("name:T\neffect:CURE:POISONED\ndice:$B\n" + line + "\n");
        }
    }

    /**
     * {@code level:abc} has no digit, so C's {@code strtol} in base 0 converts nothing and
     * {@code parser_parse} gives {@code PARSE_ERROR_NOT_NUMBER}. The lexer takes {@code abc} as a
     * number token because {@code a} to {@code f} are hex digits, and the refusal comes when the
     * assembler reads it, so this is a {@code DataFileParseException}, not a syntax error.
     *
     * <p>Function aValueOfHexLettersWithNoDigitIsRefusedWhenReadAsInC coded on 261208, commented in
     * full on 261208.
     */
    @Test
    void aValueOfHexLettersWithNoDigitIsRefusedWhenReadAsInC() throws IOException {
        for (String line : new String[] {"level:abc", "power:ff", "aim:dead"}) {
            String path = tempFile("hexletters.txt", record(line + "\n"));

            assertThrows(DataFileParseException.class, () -> new ActivationReader().parseWithResults(path));
        }
    }

    /**
     * {@code effect sym eff} is cut at a colon only, so blanks stay in the name. {@code NO SUCH
     * EFFECT} reaches the assembler whole and is refused there as an unknown effect, where a lexer
     * that stopped at a blank would give a syntax error instead.
     *
     * <p>Function anEffectNameKeepsItsBlanksAsInC coded on 261208, commented in full on 261208.
     */
    @Test
    void anEffectNameKeepsItsBlanksAsInC() throws IOException {
        String path = tempFile("blankeffect.txt", "name:T\neffect:NO SUCH EFFECT\n");

        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new ActivationReader().parseWithResults(path));

        assertTrue(thrown.getMessage().contains("NO SUCH EFFECT"), thrown.getMessage());
    }

    /**
     * {@code grab_name} ({@code datafile.c}) compares the effect name with {@code streq} against a list
     * of bare upper-case names, so in C {@code effect:cure:POISONED} and {@code effect:EF_CURE:POISONED}
     * are both "Unknown effect" and the load quits. {@code EffectEnum.lookup} upper-cases the name and
     * adds {@code EF_} when it is missing, so Java loads both as {@code EF_CURE}. This is the one pin
     * for the accepted deviation "The effect name on an {@code effect:} line ignores case and takes the
     * {@code EF_} prefix as optional" in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Function anEffectNameIgnoresCaseAndTakesTheEfPrefixHereWhereCFindsOnlyTheExactName coded on
     * 261209, commented in full on 261209.
     */
    @Test
    void anEffectNameIgnoresCaseAndTakesTheEfPrefixHereWhereCFindsOnlyTheExactName() throws Exception {
        for (String name : new String[] {"cure", "EF_CURE"}) {
            Effect effect = loadOneEffect("name:T\neffect:" + name + ":POISONED\n");

            assertEquals(EffectEnum.EF_CURE, effect.getIndex(), name);
        }
    }

    // ---- The effect line's sub-type, radius and other parameter ---------------

    /**
     * The one effect of a record whose only line after {@code name:} is {@code effectLine}.
     */
    private Effect effectOf(String effectLine) throws Exception {
        return loadOneEffect("name:T\n" + effectLine + "\n");
    }

    /**
     * Asserts that {@code effectLine} stops the load with a {@link DataFileParseException} whose
     * message contains {@code fragment}.
     */
    private void assertRefused(String effectLine, String fragment) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("refused.txt", "name:T\n" + effectLine + "\n"), effectLine);

        assertTrue(thrown.getMessage().contains(fragment), effectLine + " -> " + thrown.getMessage());
    }

    /**
     * {@code effect_subtype} ({@code effects.c}) turns the second token into the effect's sub-type
     * by the kind of effect: a projection for {@code BOLT}, a timed effect for {@code CURE}, a
     * monster timed effect for {@code MON_TIMED_INC}, a stat for {@code GAIN_STAT}, the two
     * earthquake names, the two glyph names, the four enchant names, {@code AWAY} for
     * {@code TELEPORT}, {@code SELF} for {@code TELEPORT_TO}, and only {@code NONE} for an effect
     * that takes no sub-type. Each of these loads, and the payload is the constant the name stands
     * for.
     *
     * <p>Function aSubTypeNameResolvesToItsKindsConstantAsInC coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void aSubTypeNameResolvesToItsKindsConstantAsInC() throws Exception {
        assertEquals(TimedEffect.TMD_POISONED, effectOf("effect:CURE:POISONED").getValue().getTimedWrapper());
        assertEquals(ProjectionEnum.PROJ_FIRE, effectOf("effect:BOLT:FIRE").getValue().getProjectionWrapper());
        assertEquals(MonTimed.MON_TMD_SLEEP, effectOf("effect:MON_TIMED_INC:SLEEP").getValue().getMonTimedWrapper());
        assertEquals(Stats.STAT_INT, effectOf("effect:GAIN_STAT:INT").getValue().getStatsWrapper());
        assertEquals(Earthquake.QUAKE_TARGETED, effectOf("effect:EARTHQUAKE:TARGETED").getValue().getQuakeWrapper());
        assertEquals(Earthquake.QUAKE_NONE, effectOf("effect:EARTHQUAKE:NONE").getValue().getQuakeWrapper());
        assertEquals(GlyphType.GLYPH_WARDING, effectOf("effect:GLYPH:WARDING").getValue().getGlyphType());
        assertEquals(GlyphType.GLYPH_DECOY, effectOf("effect:GLYPH:DECOY").getValue().getGlyphType());
        assertTrue(effectOf("effect:TELEPORT:AWAY").getValue().getTeleportMonsterMayCast());
        assertTrue(effectOf("effect:TELEPORT_TO:SELF").getValue().getTeleportToMonsterMayCast());
        assertEquals(EffectSubTypeEnum.EST_NONE, effectOf("effect:DETECT_GOLD:NONE").getSubType());

        Flag<EffectEnchant> both = effectOf("effect:ENCHANT:TOBOTH").getValue().getEnchantWrapper();
        assertTrue(both.has(EffectEnchant.EE_TOHIT));
        assertTrue(both.has(EffectEnchant.EE_TODAM));
        assertFalse(both.has(EffectEnchant.EE_TOAC));
        assertTrue(effectOf("effect:ENCHANT:TOAC").getValue().getEnchantWrapper().has(EffectEnchant.EE_TOAC));
    }

    /**
     * Where {@code effect_subtype} cannot match the token it returns -1, and {@code grab_effect_data}
     * gives {@code PARSE_ERROR_INVALID_VALUE}, so the load stops. That covers a name no constant has
     * and a name that belongs to another kind of effect: {@code SELF} is not a {@code TELEPORT}
     * sub-type and {@code AWAY} is not a {@code TELEPORT_TO} one, and only {@code NONE} is accepted
     * by an effect with no sub-type of its own.
     *
     * <p>Function anUnknownSubTypeStopsTheLoadAsInC coded on 261209, commented in full on 261209.
     */
    @Test
    void anUnknownSubTypeStopsTheLoadAsInC() {
        assertRefused("effect:CURE:NOPE", "NOPE");
        assertRefused("effect:BOLT:NOPE", "NOPE");
        assertRefused("effect:MON_TIMED_INC:NOPE", "NOPE");
        assertRefused("effect:GAIN_STAT:NOPE", "NOPE");
        assertRefused("effect:NOURISH:NOPE", "NOPE");
        assertRefused("effect:GLYPH:NOPE", "NOPE");
        assertRefused("effect:ENCHANT:NOPE", "NOPE");
        assertRefused("effect:EARTHQUAKE:NOPE", "NOPE");
        assertRefused("effect:TELEPORT:SELF", "SELF");
        assertRefused("effect:TELEPORT_TO:AWAY", "AWAY");
        assertRefused("effect:DETECT_GOLD:NOPE", "NOPE");
    }

    /**
     * {@code effect_subtype} reads a numeric token with {@code strtol} before it tries any name, and
     * stores the number as the sub-type. For a nourish effect the four names {@code INC_BY},
     * {@code DEC_BY}, {@code SET_TO} and {@code INC_TO} are 0 to 3, and for a stat effect the order
     * of {@code list-stats.h} is {@code STR}, {@code INT}, {@code WIS}, {@code DEX}, {@code CON}. So
     * {@code effect:NOURISH:1} is {@code DEC_BY} and {@code effect:GAIN_STAT:1} is {@code INT}.
     * Enchant reads its number as bits: {@code 0x01} to-hit, {@code 0x02} to-damage, {@code 0x04}
     * armour, and any higher bit is ignored.
     *
     * <p>Function aNumericSubTypeIsReadAsCsIndexForNourishStatAndEnchant coded on 261209, commented
     * in full on 261209.
     */
    @Test
    void aNumericSubTypeIsReadAsCsIndexForNourishStatAndEnchant() throws Exception {
        EffectNourish[] nourish = {EffectNourish.EN_INC_BY, EffectNourish.EN_DEC_BY, EffectNourish.EN_SET_TO,
                EffectNourish.EN_INC_TO};
        String[] names = {"INC_BY", "DEC_BY", "SET_TO", "INC_TO"};
        for (int i = 0; i < 4; i++) {
            assertEquals(nourish[i], effectOf("effect:NOURISH:" + names[i]).getValue().getNourishWrapper(), names[i]);
            assertEquals(nourish[i], effectOf("effect:NOURISH:" + i).getValue().getNourishWrapper(), "" + i);
        }

        Stats[] stats = {Stats.STAT_STR, Stats.STAT_INT, Stats.STAT_WIS, Stats.STAT_DEX, Stats.STAT_CON};
        for (int i = 0; i < stats.length; i++) {
            assertEquals(stats[i], effectOf("effect:GAIN_STAT:" + i).getValue().getStatsWrapper(), "" + i);
        }

        Flag<EffectEnchant> five = effectOf("effect:ENCHANT:5").getValue().getEnchantWrapper();
        assertTrue(five.has(EffectEnchant.EE_TOHIT));
        assertFalse(five.has(EffectEnchant.EE_TODAM));
        assertTrue(five.has(EffectEnchant.EE_TOAC));
        Flag<EffectEnchant> eight = effectOf("effect:ENCHANT:8").getValue().getEnchantWrapper();
        assertFalse(eight.has(EffectEnchant.EE_TOHIT) || eight.has(EffectEnchant.EE_TODAM)
                || eight.has(EffectEnchant.EE_TOAC));
    }

    /**
     * In C a glyph effect's sub-type is {@code GLYPH_NONE} (0), {@code GLYPH_WARDING} (1) or
     * {@code GLYPH_DECOY} (2) ({@code trap.h}), and {@code effect_subtype} stores a number
     * unchanged, so {@code effect:GLYPH:0} is no glyph, {@code effect:GLYPH:1} is warding and
     * {@code effect:GLYPH:2} is the decoy. Java's {@link GlyphType} has the same three constants in
     * the same order, so the digit branch of {@code Effect2Assembler.buildNumericGlyphType} uses the
     * number as the enum's own index, with no allowance for a sentinel.
     *
     * <p>Function aGlyphIndexIsCsIndexNotTheJavaEnumsIndex coded on 261209, commented in full on 261209,
     * corrected on 261209 (the first version read 0 as warding and 1 as the decoy).
     */
    @Test
    void aGlyphIndexIsCsIndexNotTheJavaEnumsIndex() throws Exception {
        assertEquals(GlyphType.GLYPH_NONE, effectOf("effect:GLYPH:0").getValue().getGlyphType());
        assertEquals(GlyphType.GLYPH_WARDING, effectOf("effect:GLYPH:1").getValue().getGlyphType());
        assertEquals(GlyphType.GLYPH_DECOY, effectOf("effect:GLYPH:2").getValue().getGlyphType());
    }

    /**
     * Accepted deviation: C stores any number that fits an {@code int} as the sub-type, so
     * {@code effect:BOLT:5} is projection 5 and {@code effect:NOURISH:4} is a nourish mode past the
     * end. Java refuses a number for a kind it looks up by name (projection, timed effect, monster
     * timed effect, earthquake, summon, shape) and a number past the end of the nourish, stat and
     * glyph lists. This is the pin for the entry "A sub-type written as a number on an effect line
     * is refused, where C stores the number" in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Function aNumericSubTypeOnANamedKindOrPastTheEndIsRefusedHereWhereCStoresIt coded on 261209,
     * commented in full on 261209.
     */
    @Test
    void aNumericSubTypeOnANamedKindOrPastTheEndIsRefusedHereWhereCStoresIt() {
        assertRefused("effect:BOLT:5", "5");
        assertRefused("effect:CURE:5", "5");
        assertRefused("effect:MON_TIMED_INC:5", "5");
        assertRefused("effect:EARTHQUAKE:5", "5");
        assertRefused("effect:NOURISH:4", "4");
        assertRefused("effect:GAIN_STAT:6", "6");
    }

    /**
     * C stores any glyph number, so {@code effect:GLYPH:3} is a glyph past the end of
     * {@code GLYPH_DECOY} (2), which nothing in C can use. Java refuses a number past the end of its
     * glyph list (the accepted deviation for numeric sub-types), and the refusal must be a
     * {@link DataFileParseException} that names the line, as for every other bad sub-type, not an
     * array bounds failure. A negative number is refused by C and by Java, which reads it as a name.
     *
     * <p>Function aGlyphIndexPastTheEndIsRefusedWithADataFileError coded on 261209, commented in
     * full on 261209, corrected on 261209 (the first version refused 2, which is the decoy).
     */
    @Test
    void aGlyphIndexPastTheEndIsRefusedWithADataFileError() {
        assertRefused("effect:GLYPH:3", "3");
        assertRefused("effect:GLYPH:4", "4");
        assertRefused("effect:GLYPH:-1", "-1");
    }

    /**
     * {@code effect_subtype} ({@code effects.c}) reads a numeric sub-type with
     * {@code strtol(type, &pe, 10)}, base 10, so a leading zero is only a zero digit: {@code 012} is
     * twelve and {@code 09} is nine. This is not the base 0 that {@code parser_getint} uses for the
     * radius, where {@code 010} is eight.
     *
     * <p>Enchant reads the number as bits. 12 is {@code 0x0C}, so the only bit of the three that is
     * set is {@code ENCH_TOAC}; read as octal, {@code 012} would be ten, which is to-damage. 9 is
     * {@code 0x09}, so the only one set is {@code ENCH_TOHIT}; read as octal, {@code 09} would stop
     * at the 9 and give an empty set.
     *
     * <p>For nourish, stat and glyph, C stores 8 unchanged. That is past the end of each list, so
     * Java refuses it (the accepted deviation for numeric sub-types). Read as octal, {@code 08} was
     * 0 and gave {@code INC_BY}, {@code STR} or no glyph, so these lines loaded where they should be
     * refused.
     *
     * <p>Function aNumericSubTypeIsReadInBaseTenAsInC coded on 261218, commented in full on 261218.
     */
    @Test
    void aNumericSubTypeIsReadInBaseTenAsInC() throws Exception {
        Flag<EffectEnchant> twelve = effectOf("effect:ENCHANT:012").getValue().getEnchantWrapper();
        assertFalse(twelve.has(EffectEnchant.EE_TOHIT), "012 to-hit");
        assertFalse(twelve.has(EffectEnchant.EE_TODAM), "012 to-damage");
        assertTrue(twelve.has(EffectEnchant.EE_TOAC), "012 armour");

        Flag<EffectEnchant> nine = effectOf("effect:ENCHANT:09").getValue().getEnchantWrapper();
        assertTrue(nine.has(EffectEnchant.EE_TOHIT), "09 to-hit");
        assertFalse(nine.has(EffectEnchant.EE_TODAM), "09 to-damage");
        assertFalse(nine.has(EffectEnchant.EE_TOAC), "09 armour");

        assertRefused("effect:NOURISH:08", "08");
        assertRefused("effect:GAIN_STAT:08", "08");
        assertRefused("effect:GLYPH:08", "08");
    }

    /**
     * C stores a numeric enchant sub-type unchanged, and {@code effect_handler_ENCHANT}
     * ({@code effect-handler-general.c}) tests its bits one at a time: {@code ENCH_TOHIT}
     * ({@code 0x01}), {@code ENCH_TODAM} ({@code 0x02}) and {@code ENCH_TOAC} ({@code 0x04}), from
     * {@code effect-handler.h}. So each of the three flags is on exactly when its bit is set, and a
     * higher bit changes nothing. Walking 0 to 15 covers all eight combinations twice, once with
     * the {@code 0x08} bit clear and once with it set.
     *
     * <p>Function everyEnchantNumberFromZeroToFifteenSetsTheFlagsOfItsBitsAsInC coded on 261218,
     * commented in full on 261218.
     */
    @Test
    void everyEnchantNumberFromZeroToFifteenSetsTheFlagsOfItsBitsAsInC() throws Exception {
        for (int n = 0; n <= 15; n++) {
            Flag<EffectEnchant> flags = effectOf("effect:ENCHANT:" + n).getValue().getEnchantWrapper();

            assertEquals((n & 0x01) != 0, flags.has(EffectEnchant.EE_TOHIT), n + " to-hit");
            assertEquals((n & 0x02) != 0, flags.has(EffectEnchant.EE_TODAM), n + " to-damage");
            assertEquals((n & 0x04) != 0, flags.has(EffectEnchant.EE_TOAC), n + " armour");
        }
    }

    /**
     * Runs {@code body} with the monster pain, monster base, summon and player shape registries
     * seeded from the shipped files, and puts back whatever they held, so no global state leaks to
     * other suites. A summon or shape sub-type is looked up by name in its registry, so a test of
     * one needs them loaded.
     */
    private static void withSummonsAndShapes(Executable body) throws Throwable {
        String[] names = {"monsterPains", "monsterBases", "summons", "playerShapes"};
        Object[] saved = new Object[names.length];
        try {
            // Each file is read after the one before it is seeded: the monster bases look their
            // pain table up while they assemble.
            for (int i = 0; i < names.length; i++) {
                Object seed = switch (i) {
                    case 0 -> new PainReader().parse("lib/gamedata/pain.txt");
                    case 1 -> new MonsterBaseReader().parse("lib/gamedata/monster_base.txt");
                    case 2 -> new SummonReader().parse("lib/gamedata/summon.txt");
                    default -> new ShapeReader().parse("lib/gamedata/shape.txt");
                };
                Field f = RegistrySeeding.resolve(names[i]);
                f.setAccessible(true);
                saved[i] = f.get(null);
                f.set(null, seed);
            }
            body.execute();
        } finally {
            for (int i = 0; i < names.length; i++) {
                Field f = RegistrySeeding.resolve(names[i]);
                f.setAccessible(true);
                f.set(null, saved[i]);
            }
        }
    }

    /**
     * {@code effect_subtype} ({@code effects.c}) reads the second token with {@code strtol}
     * first, so in C {@code effect:SUMMON:1} is summon 1 and {@code effect:SHAPECHANGE:1} is shape
     * 1, and 0 loads too. A summon or shape is found only by name here, so a number finds nothing
     * and stops the load (the accepted deviation for numeric sub-types). The same lines with a
     * name, {@code KIN} and {@code fox}, load.
     *
     * <p>Function aNumericSubTypeOnASummonOrShapeIsRefusedHereWhereCStoresIt coded on 261209,
     * commented in full on 261209.
     */
    @Test
    void aNumericSubTypeOnASummonOrShapeIsRefusedHereWhereCStoresIt() throws Throwable {
        withSummonsAndShapes(() -> {
            assertNotNull(effectOf("effect:SUMMON:KIN").getValue());
            assertNotNull(effectOf("effect:SHAPECHANGE:fox").getValue());

            assertRefused("effect:SUMMON:0", "an invalid summon effect value: 0");
            assertRefused("effect:SUMMON:1", "an invalid summon effect value: 1");
            assertRefused("effect:SHAPECHANGE:0", "an unknown player shape violation: 0");
            assertRefused("effect:SHAPECHANGE:1", "an unknown player shape violation: 1");
        });
    }

    /**
     * C's stats are {@code STR} to {@code CON}, 0 to 4, and a stat effect with 5 has no stat. Java's
     * {@link Stats} holds {@code STAT_NONE} before {@code STR} and {@code STAT_MAX} after
     * {@code CON}, and the bound in {@code Effect2Assembler.buildStat} lets the index that lands on
     * {@code STAT_MAX} through, so {@code effect:GAIN_STAT:5} loads as the sentinel where the same
     * line with 6 is refused. Index 5 is past the end of the list as much as 6 is, and the accepted
     * deviation refuses both.
     *
     * <p>Function aStatIndexEqualToTheNumberOfStatsIsRefused coded on 261209, commented in full on
     * 261209. Red until the bound in {@code buildStat} leaves out {@code STAT_MAX}.
     */
    @Test
    void aStatIndexEqualToTheNumberOfStatsIsRefused() {
        assertRefused("effect:GAIN_STAT:5", "5");
    }

    /**
     * {@code grab_effect_data} reads the sub-type only when the token is there, so an effect line
     * with just a name leaves {@code effect->subtype} at 0. Java leaves the effect's payload
     * {@code null} and its sub-type kind {@code EST_NONE} for such a line (documented on
     * {@code Effect()}), where a line with a sub-type gets the effect's kind and a payload.
     *
     * <p>Function anEffectWithNoSubTypeHasNoPayload coded on 261209, commented in full on 261209.
     */
    @Test
    void anEffectWithNoSubTypeHasNoPayload() throws Exception {
        Effect bare = effectOf("effect:BOLT");

        assertEquals(EffectEnum.EF_BOLT, bare.getIndex());
        assertEquals(EffectSubTypeEnum.EST_NONE, bare.getSubType());
        assertNull(bare.getValue());
        assertEquals(EffectSubTypeEnum.EST_PROJ, effectOf("effect:BOLT:FIRE").getSubType());
    }

    /**
     * {@code radius} and {@code other} are {@code int} fields, so {@code parser_getint} gives
     * {@code PARSE_ERROR_NOT_NUMBER} for text that is not a number, and the load stops.
     *
     * <p>Function aRadiusOrOtherThatIsNotANumberStopsTheLoadAsInC coded on 261209, commented in full
     * on 261209.
     */
    @Test
    void aRadiusOrOtherThatIsNotANumberStopsTheLoadAsInC() {
        assertRefused("effect:CURE:POISONED:abc", "abc");
        assertRefused("effect:CURE:POISONED:3:abc", "abc");
    }

    /**
     * {@code parse_act_dice} calls {@code dice_parse_string}, and a string it cannot read is
     * {@code PARSE_ERROR_INVALID_DICE}, so the load stops. Java refuses a plain dice string that
     * {@code Random.parseStr} cannot read.
     *
     * <p>Function aDiceStringThatCannotBeReadStopsTheLoadAsInC coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void aDiceStringThatCannotBeReadStopsTheLoadAsInC() {
        assertRefused("effect:CURE:POISONED\ndice:garbage!", "garbage!");
    }

    /**
     * {@code effect_value_base_by_name} gives {@code NULL} for a base name it does not know, and
     * {@code parse_act_expr} stores that {@code NULL}, which {@code expression_evaluate} treats as a
     * base of zero. So {@code expr:B:XYZZY:+ 1} loads in C, and Java keeps the expression with
     * {@code EFB_NONE} as its base type (changed from {@code null} on 261209, so both assemblers
     * agree and no expression holds a {@code null} base).
     *
     * <p>Function anExprWithAnUnknownBaseIsKeptWithEfbNoneWhereCKeepsNull coded on 261209, commented in full
     * on 261209; expected base changed to {@code EFB_NONE} on 261209.
     */
    @Test
    void anExprWithAnUnknownBaseIsKeptWithEfbNoneWhereCKeepsNull() throws Exception {
        Effect e = effectOf("effect:CURE:POISONED\ndice:$B\nexpr:B:XYZZY:+ 1");

        assertEquals(1, e.getExpression().size());
        assertEquals(new Expression("B", EffectBaseType.EFB_NONE, "+ 1"), e.getExpression().getFirst());
    }

    /**
     * {@code name str name} and {@code effect sym eff} are required, and an empty remainder is
     * {@code NULL} from {@code strtok}, so {@code parser_parse} gives
     * {@code PARSE_ERROR_MISSING_FIELD}.
     *
     * <p>Function aBareNameOrEffectIsAHardErrorAsInC coded on 261208, commented in full on 261208.
     */
    @Test
    void aBareNameOrEffectIsAHardErrorAsInC() throws IOException {
        assertHardError("name:\neffect:CURE:POISONED\n");
        assertHardError("name:T\neffect:\n");
    }

    /**
     * A {@code name} line with no colon, or with nothing after the colon, has no value for
     * {@code name str name}. In C {@code parser_parse} finds the hook, then {@code strtok} gives
     * NULL for the missing {@code str} field and it returns {@code PARSE_ERROR_MISSING_FIELD}.
     * The end of the file and a following directive line make no difference: here the empty
     * {@code name:} is followed by {@code aim:1}, which must not be read as the name, and the
     * bare {@code name:} is the last thing in the file with no newline after it.
     *
     * <p>Function aNameWithNoValueIsAHardErrorWhereverItSitsAsInC coded on 261213, commented in full on 261213.
     */
    @Test
    void aNameWithNoValueIsAHardErrorWhereverItSitsAsInC() throws IOException {
        assertHardError("name\naim:1\n");
        assertHardError("name:\naim:1\n");
        assertHardError("name:");
        assertHardError("name:\n");
    }

    /**
     * C quits on the first line that fails, so an empty {@code name:} in a later record costs the
     * good records before it as well: nothing loads. The first record here is complete and valid.
     *
     * <p>Function anEmptyNameAfterAGoodRecordCostsTheWholeFile coded on 261213, commented in full on 261213.
     */
    @Test
    void anEmptyNameAfterAGoodRecordCostsTheWholeFile() throws IOException {
        assertHardError(record("\nname:\nlevel:2\n"));
    }

    /**
     * A line whose first word is not a directive of this file has no hook in C's
     * {@code findhook}, so {@code parser_parse} returns {@code PARSE_ERROR_UNDEFINED_DIRECTIVE}.
     * That holds whether the line comes before the first {@code name:} or after a good record,
     * and a file of nothing else is refused too.
     *
     * <p>Function anUnknownDirectiveLineIsAHardErrorAsInC coded on 261213, commented in full on 261213.
     */
    @Test
    void anUnknownDirectiveLineIsAHardErrorAsInC() throws IOException {
        assertHardError("zzz\nname:T\neffect:CURE:POISONED\n");
        assertHardError(record("zzz:1\n"));
        assertHardError("zzz\n");
    }

    /**
     * A last line with no newline ends the file in whichever mode the directive left the lexer in,
     * and C reads it as it reads any other line. Each of these loads one activation.
     *
     * <p>Function aLastLineWithNoNewlineLoadsInEveryModeAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void aLastLineWithNoNewlineLoadsInEveryModeAsInC() throws Exception {
        assertEquals("T", loadOne("name:T").getName());
        for (String last : new String[] {"effect:CURE", "effect:CURE:POISONED",
                "effect:CURE:POISONED:3", "effect:CURE:POISONED:3:7", "effect-yx:1:2", "dice:20",
                "desc:text", "msg:text", "level:5"}) {
            Activation a = loadOne("name:T\neffect:CURE:POISONED\n" + last);

            assertEquals("T", a.getName(), last);
        }
        Activation withExpr = loadOne("name:T\neffect:CURE:POISONED\ndice:$B\nexpr:B:PLAYER_LEVEL:+ 1");
        Effect effect = (Effect) ((List<?>) field(withExpr, "effects")).getFirst();
        assertEquals(1, effect.getExpression().size());
    }

    /**
     * {@code parser_parse} ({@code parser.c}) takes the text up to the first colon as the directive
     * and {@code findhook} matches it exactly, so a directive that {@code init_parse_act} did not
     * register gives {@code PARSE_ERROR_UNDEFINED_DIRECTIVE} and the load stops. That includes a
     * known name in the wrong case and a known name with no colon.
     *
     * <p>Function anUnknownDirectiveIsAHardErrorAsInC coded on 261208, commented in full on 261208.
     */
    @Test
    void anUnknownDirectiveIsAHardErrorAsInC() throws IOException {
        for (String line : new String[] {"bad:1", "AIM:1", "Name:X", "effect-msg:hello", "aim"}) {
            assertHardError(record(line + "\n"));
        }
    }

    /**
     * {@code strtol} and {@code strtoul} in base 0 read {@code 0x} with no digit after it as the
     * number 0 and stop at the {@code x}, so C loads {@code level:0x} as level 0, {@code power:0x}
     * as power 0 and {@code aim:0x} as false. The lexer takes {@code 0x} as a number token, so the
     * line is not a syntax error.
     *
     * <p>Function aBareHexPrefixIsReadAsZeroAsInC coded on 261208, commented in full on 261208.
     */
    @Test
    void aBareHexPrefixIsReadAsZeroAsInC() throws Exception {
        Activation a = loadOne("name:T\naim:0x\nlevel:0x\npower:0x\neffect:CURE:POISONED\n");

        assertFalse(aim(a));
        assertEquals(0, level(a));
        assertEquals(0, a.getPower());
    }

    /**
     * A value with no digit and no hex letter ({@code xyz}) is not a number to C's {@code strtol},
     * so {@code parser_parse} gives {@code PARSE_ERROR_NOT_NUMBER}. In Java the lexer cannot make a
     * number token of it, so the refusal is a syntax error, not the assembler's data error that
     * {@code level:abc} gets; both stop the load.
     *
     * <p>Function aValueThatIsNotANumberIsAHardErrorAsInC coded on 261208, commented in full on
     * 261208.
     */
    @Test
    void aValueThatIsNotANumberIsAHardErrorAsInC() throws IOException {
        for (String line : new String[] {"level:xyz", "power:-", "aim:g", "effect-yx:x:1",
                "effect:BALL:ACID:xyz"}) {
            assertHardError(record(line + "\n"));
        }
    }

    /**
     * {@code strtol} skips a leading blank, {@code strtok(sp, ":")} keeps a trailing one with the
     * token, and a field past the last one {@code init_parse_act} registers is ignored, so in C
     * {@code aim: 1} is 1, {@code aim:1:} is 1 and {@code effect-yx:1:2:3} is y 1 and x 2. Java
     * refuses all three: a blank before a number and a colon after one are lexer errors. Accepted
     * for every data file (see {@code Accepted_Deviations.md}); no shipped line is written that
     * way. This is the one pin of these shapes for the activation lexer.
     *
     * <p>Function aBlankBeforeOrColonAfterANumberIsRefusedHereWhereCReadsIt coded on 261208,
     * commented in full on 261208.
     */
    @Test
    void aBlankBeforeOrColonAfterANumberIsRefusedHereWhereCReadsIt() throws IOException {
        for (String line : new String[] {"aim: 1", "level: 5", "aim:1:", "effect-yx:1:2:3"}) {
            assertHardError(record(line + "\n"));
        }
    }
}
