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

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.backend.parser.chesttrap.ChestTrapParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.chesttrap.ChestTrapGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.chesttrap.ChestTrapLexer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of {@link ChestTrapParseRecord} as {@code ChestTrapGrammar} writes it: the raw text of each
 * directive, with no conversion, which is what the record promises and what
 * {@code ChestTrapAssembler} relies on. Most tests run a few lines of {@code chest_trap.txt}
 * through the lexer and grammar and read the record back, without the assembler. The assembler's
 * reading of the same text is pinned in {@code ChestTrapAssemblerTest} and
 * {@code ChestTrapReaderTest}.
 *
 * <p>The expected values come from the {@code parse_chest_trap_*} handlers in {@code obj-chest.c}
 * and from {@code parser_parse} in {@code parser.c}: a directive that is never read leaves the
 * {@code mem_zalloc}'d zero or {@code NULL}, {@code code:} and {@code level:} assign over the
 * earlier line, {@code msg:} and {@code msg-death:} are joined by {@code string_append}, effects
 * are appended at the tail of the list, and a new {@code name:} starts a fresh, zeroed trap. A
 * directive with no value is {@code PARSE_ERROR_MISSING_FIELD} and an {@code int} with no number
 * to read is {@code PARSE_ERROR_NOT_NUMBER}; both end the load, so the refusal tests go through
 * {@link ChestTrapReader}, which is where the grammar's syntax errors become a throw.
 *
 * <p>What the grammar puts in a component for a directive with no value, ANTLR's
 * {@code "<missing EFFECT_INTEGER>"} or {@code null}, is not pinned: it comes from ANTLR's error
 * recovery, not from C, and never leaves the reader. The repeated {@code destroy:} and
 * {@code magic:} deviation has its one pin in {@code ChestTrapReaderTest}.
 *
 * <p>Class ChestTrapParseRecordTest coded on 261215, commented in full on 261215.
 *
 * @author Rowan Crowther
 */
class ChestTrapParseRecordTest {

    @TempDir
    Path tempDir;

    /**
     * Runs the text through the generated lexer and grammar, as {@code ChestTrapReader} does but
     * without the assembler or the error catcher, and returns the raw records in file order.
     *
     * <p>Function records coded on 261215, commented in full on 261215.
     *
     * @param text the lines of a {@code chest_trap.txt}
     * @return the parse records, in file order
     */
    private static List<ChestTrapParseRecord> records(String text) {
        ChestTrapLexer lexer = new ChestTrapLexer(CharStreams.fromString(text));
        ChestTrapGrammar parser = new ChestTrapGrammar(new CommonTokenStream(lexer));
        return parser.file().chestTraps;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261215, commented in full on 261215.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static ChestTrapParseRecord record(String text) {
        List<ChestTrapParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Writes the text to a file and asserts that {@link ChestTrapReader} throws a syntax error for
     * it, before any record reaches the assembler.
     *
     * <p>Function assertRefused coded on 261215, commented in full on 261215.
     *
     * @param text the lines of a {@code chest_trap.txt}
     * @throws IOException if the temporary file cannot be written
     */
    private void assertRefused(String text) throws IOException {
        Path file = tempDir.resolve("refused.txt");
        Files.writeString(file, text);

        assertThrows(ParseCancellationException.class,
                () -> new ChestTrapReader().parseWithResults(file.toString()), text);
    }

    /**
     * Every directive lands in its own component as the text written, with nothing converted: the
     * level and the flags are still digits, and the effect is still a block of text.
     *
     * <p>Function everyDirectiveIsKeptAsRawText coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("every directive is kept as the text written, unconverted")
    void everyDirectiveIsKeptAsRawText() {
        ChestTrapParseRecord r = record("name:gas trap\ncode:POISON\nlevel:1\n"
                + "effect:TIMED_INC:POISONED\ndice:10+d20\ndestroy:1\nmagic:1\n"
                + "msg:A puff of green gas surrounds you!\nmsg-death:a gas trap\n");

        assertEquals("gas trap", r.name());
        assertEquals("POISON", r.code());
        assertEquals("1", r.level());
        assertEquals("1", r.destroy());
        assertEquals("1", r.magic());
        assertEquals("A puff of green gas surrounds you!", r.msg());
        assertEquals("a gas trap", r.msgDeath());
        assertEquals(1, r.line());
        assertEquals(1, r.effect().size());
        assertEquals("TIMED_INC", r.effect().getFirst().typeInit());
        assertEquals("10+d20", r.effect().getFirst().diceString());
    }

    /**
     * A bare {@code name:} is a whole record, as C's {@code parse_chest_trap_name} makes one: the
     * level and flags were never read, so they are {@code ""}, which the assembler reads as the
     * {@code mem_zalloc}'d zero and false, and there is no effect. {@code msg} and {@code msgDeath}
     * are {@code null}, as C leaves {@code NULL}.
     *
     * <p>Function aNameOnlyRecordCarriesTheAbsentValues coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("a bare name: gives \"\" for code, level and flags, null messages, no effects")
    void aNameOnlyRecordCarriesTheAbsentValues() {
        ChestTrapParseRecord r = record("name:locked\n");

        assertEquals("locked", r.name());
        assertEquals("", r.code());
        assertEquals("", r.level());
        assertEquals("", r.destroy());
        assertEquals("", r.magic());
        assertNull(r.msg());
        assertNull(r.msgDeath());
        assertEquals(List.of(), r.effect());
    }

    /**
     * {@code line} is the line {@code name:} is on, for each record, and not the first line of the
     * file or the line of a later directive.
     *
     * <p>Function lineIsWhereNameIs coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("line is the line of name:, record by record")
    void lineIsWhereNameIs() {
        List<ChestTrapParseRecord> all = records(
                "# a comment\n\nname:ONE\nlevel:1\ncode:A\nname:TWO\ncode:B\n");

        assertEquals(List.of("ONE", "TWO"), all.stream().map(ChestTrapParseRecord::name).toList());
        assertEquals(List.of(3, 6), all.stream().map(ChestTrapParseRecord::line).toList());
    }

    /**
     * The number text is carried as written, so {@code 0x19} is not turned into 25, {@code 010}
     * into 8 or {@code 1 yes} into 1; that reading is the assembler's, by {@code strtol}'s base 0
     * rules.
     *
     * <p>Function numberTextIsNotNormalized coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("number text is carried as written: 0x19, 010 and \"1 yes\" stay as they are")
    void numberTextIsNotNormalized() {
        ChestTrapParseRecord r = record("name:a\nlevel:0x19\ndestroy:010\nmagic:1 yes\n");

        assertEquals("0x19", r.level());
        assertEquals("010", r.destroy());
        assertEquals("1 yes", r.magic());
    }

    /**
     * Text that starts like a number reaches the record even when it is not one: {@code abc} is
     * three hex digits to the lexer. C refuses it, {@code strtol} reading no digit
     * ({@code PARSE_ERROR_NOT_NUMBER}), and so does Java, but later: the assembler ends the load,
     * as {@code ChestTrapReaderTest} pins.
     *
     * <p>Function aLevelThatStartsLikeANumberReachesTheRecord coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("level:abc reaches the record as \"abc\"")
    void aLevelThatStartsLikeANumberReachesTheRecord() {
        assertEquals("abc", record("name:a\nlevel:abc\n").level());
    }

    /**
     * A number directive whose text does not start like a number never reaches a record: the
     * lexer refuses the first character, so {@link ChestTrapReader} throws a syntax error. C
     * refuses all three too, with {@code PARSE_ERROR_NOT_NUMBER}.
     *
     * <p>Function aNumberDirectiveWithNoNumberToReadIsRefusedByTheReader coded on 261215,
     * commented in full on 261215.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    @DisplayName("level:yes, destroy:yes and magic:yes are refused by the reader")
    void aNumberDirectiveWithNoNumberToReadIsRefusedByTheReader() throws IOException {
        for (String directive : new String[]{"level:yes", "destroy:yes", "magic:yes"}) {
            assertRefused("name:a\n" + directive + "\n");
        }
    }

    /**
     * A directive with nothing after the colon is refused, as C's {@code parser_parse} refuses it
     * with {@code PARSE_ERROR_MISSING_FIELD} for every field these directives require.
     *
     * <p>Function aDirectiveWithNoValueIsRefusedByTheReader coded on 261215, commented in full on
     * 261215.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    @DisplayName("a bare name:, code:, level:, destroy:, magic:, msg: or msg-death: is refused")
    void aDirectiveWithNoValueIsRefusedByTheReader() throws IOException {
        for (String directive : new String[]{"name:", "code:", "level:", "destroy:", "magic:",
                "msg:", "msg-death:"}) {
            assertRefused("name:a\n" + directive + "\n");
        }
    }

    /**
     * A repeated {@code code:} or {@code level:} line assigns over the earlier one, as
     * {@code parse_chest_trap_code} and {@code parse_chest_trap_level} do, so the record holds the
     * last text.
     *
     * <p>Function aRepeatedCodeOrLevelKeepsTheLastText coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("a repeated code: or level: keeps the last text")
    void aRepeatedCodeOrLevelKeepsTheLastText() {
        ChestTrapParseRecord r = record("name:a\ncode:X\ncode:Y\nlevel:1\nlevel:2\n");

        assertEquals("Y", r.code());
        assertEquals("2", r.level());
    }

    /**
     * Repeated {@code msg:} lines, and repeated {@code msg-death:} lines, are joined end to end
     * with nothing between them, as {@code string_append} does in {@code parse_chest_trap_msg} and
     * {@code parse_chest_trap_msg_death}.
     *
     * <p>Function repeatedMessageLinesAreJoinedEndToEnd coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("msg:a then msg:b is \"ab\", and likewise for msg-death:")
    void repeatedMessageLinesAreJoinedEndToEnd() {
        ChestTrapParseRecord r = record("name:a\nmsg:a\nmsg:b\nmsg-death:c\nmsg-death:d\n");

        assertEquals("ab", r.msg());
        assertEquals("cd", r.msgDeath());
    }

    /**
     * Effect blocks are kept in file order, each as its own entry, as {@code parse_chest_trap_effect}
     * appends each new effect at the tail of the list. A {@code dice:} line belongs to the block
     * above it.
     *
     * <p>Function effectBlocksAreKeptInFileOrder coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("effect blocks are kept in file order, with each dice: on its own block")
    void effectBlocksAreKeptInFileOrder() {
        ChestTrapParseRecord r = record(
                "name:a\neffect:DAMAGE\ndice:1d4\neffect:DRAIN_STAT:STR\n");

        assertEquals(List.of("DAMAGE", "DRAIN_STAT"),
                r.effect().stream().map(e -> e.typeInit()).toList());
        assertEquals(List.of("1d4", ""), r.effect().stream().map(e -> e.diceString()).toList());
    }

    /**
     * The directives may come in any order after {@code name:}, as C registers each on its own,
     * and the record is the same whichever order they were written in.
     *
     * <p>Function directiveOrderDoesNotChangeTheRecord coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("the directives after name: give the same record in any order")
    void directiveOrderDoesNotChangeTheRecord() {
        ChestTrapParseRecord inOrder = record(
                "name:a\ncode:X\nlevel:3\ndestroy:1\nmagic:0\nmsg:m\nmsg-death:d\n");
        ChestTrapParseRecord shuffled = record(
                "name:a\nmsg-death:d\nmsg:m\nmagic:0\ndestroy:1\nlevel:3\ncode:X\n");

        assertEquals(inOrder, shuffled);
    }

    /**
     * A second {@code name:} starts a fresh record, as {@code parse_chest_trap_name} allocates a
     * zeroed one: nothing the first record said carries over.
     *
     * <p>Function aNewNameStartsAFreshRecord coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a second name: starts a fresh record that inherits nothing")
    void aNewNameStartsAFreshRecord() {
        List<ChestTrapParseRecord> all = records("name:a\ncode:X\nlevel:3\ndestroy:1\nmagic:1\n"
                + "effect:DAMAGE\nmsg:m\nmsg-death:d\nname:b\n");

        assertEquals(2, all.size());
        assertEquals(new ChestTrapParseRecord("b", "", "", List.of(), "", "", null, null, 9),
                all.get(1));
    }

    /**
     * A file with no records gives an empty list, as {@code run_parse_chest_trap} on a file with no
     * {@code name:} line leaves {@code chest_traps} {@code NULL}.
     *
     * <p>Function anEmptyFileGivesNoRecords coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("an empty file gives no records")
    void anEmptyFileGivesNoRecords() {
        assertTrue(records("").isEmpty());
    }

    /**
     * A sign, or an upper-case {@code 0X} prefix, is part of the number text and reaches the record
     * as written: the lexer's number token takes both as {@code strtol} in base 0 does, and the
     * assembler, not the record, reads the value.
     *
     * <p>Function aSignOrHexPrefixStaysInTheNumberText coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("a sign or a 0X prefix stays in the number text: -1, +1 and 0X1F")
    void aSignOrHexPrefixStaysInTheNumberText() {
        ChestTrapParseRecord r = record("name:a\nlevel:-1\ndestroy:+1\nmagic:0X1F\n");

        assertEquals("-1", r.level());
        assertEquals("+1", r.destroy());
        assertEquals("0X1F", r.magic());
    }

    /**
     * A {@code dice:} or {@code expr:} line with no effect block above it is ignored, as
     * {@code parse_chest_trap_dice} and {@code parse_chest_trap_expr} return
     * {@code PARSE_ERROR_NONE} when the trap has no effect yet ("assume that this is human and not
     * parser error"). The record gets no block from them.
     *
     * <p>Function aDiceOrExprWithNoBlockAboveIsIgnored coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("a dice: or expr: with no effect block above it is ignored, as in C")
    void aDiceOrExprWithNoBlockAboveIsIgnored() {
        ChestTrapParseRecord r = record("name:a\ndice:1d4\nexpr:S:DUNGEON_LEVEL:/ 2\n");

        assertEquals(List.of(), r.effect());
    }

    /**
     * An {@code expr:} line on a block that has no dice yet is dropped, as
     * {@code parse_chest_trap_expr} returns {@code PARSE_ERROR_NONE} when {@code effect->dice} is
     * {@code NULL}, and the {@code dice:} that follows is kept with no binding from the dropped line.
     *
     * <p>Function anExprOnABlockWithNoDiceIsDropped coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("an expr: on a block with no dice yet is dropped, and the dice: after it is kept bare")
    void anExprOnABlockWithNoDiceIsDropped() {
        var effect = record("name:a\neffect:DAMAGE\nexpr:S:DUNGEON_LEVEL:/ 2\ndice:1d4\n")
                .effect().getFirst();

        assertEquals("1d4", effect.diceString());
        assertEquals("", effect.expressionChars());
        assertEquals("", effect.expressionBases());
        assertEquals("", effect.expressionOperations());
    }

    /**
     * Every {@code expr:} line binds to the dice of the last block, in file order, whether it
     * follows the {@code dice:} line directly or comes after another directive: C's
     * {@code parse_chest_trap_expr} walks to the tail of the effect list wherever the line falls.
     * The bindings are carried joined by {@code ^}, one entry each for the letter, the base and the
     * operation, here {@code S} then {@code B}.
     *
     * <p>Function everyExprBindsToTheLastBlocksDiceInFileOrder coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("every expr: binds to the last block's dice in file order, even after another directive")
    void everyExprBindsToTheLastBlocksDiceInFileOrder() {
        var effect = record("name:a\neffect:DAMAGE\ndice:$Bd$S\nexpr:S:DUNGEON_LEVEL:/ 2\n"
                + "msg:m\nexpr:B:PLAYER_HP:* 2\n").effect().getFirst();

        assertEquals("$Bd$S", effect.diceString());
        assertEquals("S^B", effect.expressionChars());
        assertEquals("DUNGEON_LEVEL^PLAYER_HP", effect.expressionBases());
        assertEquals("/ 2^* 2", effect.expressionOperations());
    }

    /**
     * A second {@code dice:} line on the same block replaces the first, as
     * {@code parse_chest_trap_dice} assigns {@code effect->dice} a new dice object, and the new dice
     * carries none of the bindings the first had.
     *
     * <p>Function aSecondDiceReplacesTheFirstAndItsBindings coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("a second dice: on a block replaces the first dice and its expr: bindings")
    void aSecondDiceReplacesTheFirstAndItsBindings() {
        var effect = record("name:a\neffect:DAMAGE\ndice:$Bd$S\nexpr:S:DUNGEON_LEVEL:/ 2\n"
                + "dice:2d6\n").effect().getFirst();

        assertEquals("2d6", effect.diceString());
        assertEquals("", effect.expressionChars());
        assertEquals("", effect.expressionBases());
        assertEquals("", effect.expressionOperations());
    }

    /**
     * An {@code effect-yx:} line is folded into the last block only, leaving the blocks before it
     * alone. C registers no such directive for chest traps, so this is the accepted deviation
     * pinned at the assembled level in {@code ChestTrapReaderTest}; here it is the raw text.
     *
     * <p>Function anEffectYxLandsOnTheLastBlockOnly coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("an effect-yx: is folded into the last block only (accepted deviation, C has none)")
    void anEffectYxLandsOnTheLastBlockOnly() {
        var effects = record("name:a\neffect:DAMAGE\neffect:DRAIN_STAT:STR\neffect-yx:1:2\n").effect();

        assertEquals(2, effects.size());
        assertEquals("", effects.get(0).yVal());
        assertEquals("", effects.get(0).xVal());
        assertEquals("1", effects.get(1).yVal());
        assertEquals("2", effects.get(1).xVal());
    }

    /**
     * The shipped {@code chest_trap.txt}, record by record, as the grammar reads it: seven traps
     * in file order, the two repeated names ("gas trap", "poison needle") kept apart by their codes,
     * the effect blocks as the file lists them, {@code destroy:} only on the explosion device,
     * {@code magic:} only on the summoning runes, and a {@code null} message wherever the file has no
     * {@code msg:} or {@code msg-death:}. The text is the data lines of
     * {@code lib/gamedata/chest_trap.txt} in the C tree, from the first {@code name:} on, so each
     * {@code line} is the file's own line less 29.
     *
     * <p>Function theShippedFileGivesSevenRecordsInFileOrder coded on 261215, commented in full on
     * 261215.
     */
    @Test
    @DisplayName("the shipped chest_trap.txt gives seven records in file order")
    void theShippedFileGivesSevenRecordsInFileOrder() {
        List<ChestTrapParseRecord> all = records("""
                name:locked
                code:NO_TRAP
                level:1

                name:gas trap
                code:POISON
                level:1
                effect:TIMED_INC:POISONED
                dice:10+d20
                msg:A puff of green gas surrounds you!

                name:poison needle
                code:LOSE_STR
                level:2
                effect:DAMAGE
                dice:1d4
                effect:DRAIN_STAT:STR
                msg:A small needle has pricked you!
                msg-death:a poison needle

                name:poison needle
                code:LOSE_CON
                level:3
                effect:DAMAGE
                dice:1d4
                effect:DRAIN_STAT:CON
                msg:A small needle has pricked you!
                msg-death:a poison needle

                name:summoning runes
                code:SUMMON
                level:15
                effect:SUMMON:ANY
                dice:2+1d3
                magic:1
                msg:You are enveloped in a cloud of smoke!

                name:gas trap
                code:PARALYZE
                level:19
                effect:TIMED_INC:PARALYZED
                dice:10+d20
                msg:A puff of yellow gas surrounds you!

                name:explosion device
                code:EXPLODE
                level:25
                effect:DAMAGE
                dice:5d8
                destroy:1
                msg:There is a sudden explosion! Everything inside the chest is destroyed!
                msg-death:an exploding chest
                """);

        assertEquals(List.of("locked", "gas trap", "poison needle", "poison needle",
                        "summoning runes", "gas trap", "explosion device"),
                all.stream().map(ChestTrapParseRecord::name).toList());
        assertEquals(List.of("NO_TRAP", "POISON", "LOSE_STR", "LOSE_CON", "SUMMON", "PARALYZE",
                        "EXPLODE"),
                all.stream().map(ChestTrapParseRecord::code).toList());
        assertEquals(List.of("1", "1", "2", "3", "15", "19", "25"),
                all.stream().map(ChestTrapParseRecord::level).toList());
        assertEquals(List.of(1, 5, 12, 21, 30, 38, 45),
                all.stream().map(ChestTrapParseRecord::line).toList());
        assertEquals(List.of(List.of(), List.of("TIMED_INC"), List.of("DAMAGE", "DRAIN_STAT"),
                        List.of("DAMAGE", "DRAIN_STAT"), List.of("SUMMON"), List.of("TIMED_INC"),
                        List.of("DAMAGE")),
                all.stream().map(r -> r.effect().stream().map(e -> e.typeInit()).toList()).toList());
        assertEquals(List.of("", "", "", "", "", "", "1"),
                all.stream().map(ChestTrapParseRecord::destroy).toList());
        assertEquals(List.of("", "", "", "", "1", "", ""),
                all.stream().map(ChestTrapParseRecord::magic).toList());
        assertNull(all.get(0).msg());
        assertEquals("A puff of green gas surrounds you!", all.get(1).msg());
        assertEquals("A puff of yellow gas surrounds you!", all.get(5).msg());
        assertEquals("There is a sudden explosion! Everything inside the chest is destroyed!",
                all.get(6).msg());
        assertEquals(Arrays.asList(null, null, "a poison needle", "a poison needle",
                        null, null, "an exploding chest"),
                all.stream().map(ChestTrapParseRecord::msgDeath).toList());
    }
}
