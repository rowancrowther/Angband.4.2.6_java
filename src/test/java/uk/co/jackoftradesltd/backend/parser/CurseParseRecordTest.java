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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.curse.CurseParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.curse.CurseGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.curse.CurseLexer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of {@link CurseParseRecord} as {@code CurseGrammar} writes it: the raw text of each
 * directive, with no conversion, which is what the record promises and what {@code CurseAssembler}
 * relies on. The record has no logic, so every test runs a few lines of {@code curse.txt} through
 * the lexer and grammar and reads the record back, without the assembler. The assembler's reading
 * of the same text is pinned in {@code CurseAssemblerTest} and {@code CurseReaderTest}.
 *
 * <p>The expected values come from the {@code parse_curse_*} handlers in [C] {@code obj-init.c} and
 * from {@code struct curse} in {@code object.h}: {@code parse_curse_name} allocates a zeroed curse
 * and a zeroed object, so a directive that is never read leaves a zero or {@code NULL};
 * {@code parse_curse_weight}, {@code parse_curse_combat} and {@code parse_curse_time} assign over an
 * earlier line; {@code parse_curse_msg}, {@code parse_curse_desc} and {@code parse_curse_conflict}
 * append; the flag and value handlers add to what is already set; and
 * {@code parse_curse_effect_yx}, {@code parse_curse_dice} and {@code parse_curse_expr} return
 * {@code PARSE_ERROR_NONE} without doing anything when there is no effect (or, for {@code expr:}, no
 * dice) to amend. The record keeps the text of each line, where C converts it as it reads, so the
 * values here are the text and not the number.
 *
 * <p>Class CurseParseRecordTest coded on 261215, commented in full on 261215.
 *
 * @author Rowan Crowther
 */
class CurseParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, as {@code CurseReader} does but
     * without the assembler, and returns the parser so a test can read its syntax error count.
     *
     * <p>Function parser coded on 261215, commented in full on 261215.
     *
     * @param text the lines of a {@code curse.txt}
     * @return the grammar, not yet run
     */
    private static CurseGrammar parser(String text) {
        CurseLexer lexer = new CurseLexer(CharStreams.fromString(text));
        return new CurseGrammar(new CommonTokenStream(lexer));
    }

    /**
     * Runs the text through the lexer and grammar and returns the raw records in file order.
     *
     * <p>Function records coded on 261215, commented in full on 261215.
     *
     * @param text the lines of a {@code curse.txt}
     * @return the parse records, in file order
     */
    private static List<CurseParseRecord> records(String text) {
        return parser(text).file().records;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261215, commented in full on 261215.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static CurseParseRecord record(String text) {
        List<CurseParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component as the text written, with nothing converted: the
     * numbers are still digits with their sign, the flags are still names, and the {@code values:}
     * line is still label and number text.
     *
     * <p>Function everyDirectiveIsKeptAsRawText coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("every directive is kept as the text written, unconverted")
    void everyDirectiveIsKeptAsRawText() {
        CurseParseRecord r = record(
                "name:teleportation\ntype:helm\ntype:crown\nweight:-30\ncombat:-5:-6:20\n"
                        + "effect:TELEPORT\ndice:40\ntime:d100\nflags:AGGRAVATE | NO_TELEPORT\n"
                        + "values:STR[-5] | RES_FIRE[1]\nmsg:Space warps around you.\n"
                        + "desc:randomly makes you teleport\nconflict:anti-teleportation\n"
                        + "conflict-flags:NO_TELEPORT\n");

        assertEquals("teleportation", r.name());
        assertEquals(List.of("helm", "crown"), r.type());
        assertEquals("-30", r.weightAdjustment());
        assertEquals("-5", r.combatToH());
        assertEquals("-6", r.combatToD());
        assertEquals("20", r.combatToA());
        assertEquals(1, r.effects().size());
        assertEquals("TELEPORT", r.effects().getFirst().typeInit());
        assertEquals("40", r.effects().getFirst().diceString());
        assertEquals(List.of("AGGRAVATE", "NO_TELEPORT"), r.flags());
        assertEquals(Map.of("STR", "-5", "RES_FIRE", "1"), r.values());
        assertEquals("Space warps around you.", r.message());
        assertEquals(List.of("randomly makes you teleport"), r.desc());
        assertEquals(List.of("anti-teleportation"), r.conflict());
        assertEquals(List.of("NO_TELEPORT"), r.cFlag());
        assertEquals("d100", r.time());
        assertEquals(1, r.line());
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
        List<CurseParseRecord> all = records(
                "# a comment\n\nname:one\ntype:cloak\ndesc:a\nname:two\ntype:ring\n");

        assertEquals(List.of("one", "two"), all.stream().map(CurseParseRecord::name).toList());
        assertEquals(List.of(3, 6), all.stream().map(CurseParseRecord::line).toList());
    }

    /**
     * A bare {@code name:} is a whole record, as C's {@code parse_curse_name} makes one: the weight,
     * the combat adjustments and the time were never set, so they are the empty text that stands for
     * C's zero, the message is {@code null} as C's {@code effect_msg} is {@code NULL}, and every
     * list and the map are empty.
     *
     * <p>Function aNameOnlyRecordCarriesTheAbsentValues coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a bare name: gives empty text, a null message and empty lists")
    void aNameOnlyRecordCarriesTheAbsentValues() {
        CurseParseRecord r = record("name:plain\n");

        assertEquals("plain", r.name());
        assertEquals("", r.weightAdjustment());
        assertEquals("", r.combatToH());
        assertEquals("", r.combatToD());
        assertEquals("", r.combatToA());
        assertEquals("", r.time());
        assertNull(r.message());
        assertEquals(List.of(), r.type());
        assertEquals(List.of(), r.effects());
        assertEquals(List.of(), r.flags());
        assertEquals(Map.of(), r.values());
        assertEquals(List.of(), r.desc());
        assertEquals(List.of(), r.conflict());
        assertEquals(List.of(), r.cFlag());
    }

    /**
     * The three {@code combat:} fields are read in C's order, to-hit then to-damage then to-AC, and
     * land in the matching components. The three numbers differ so a swap shows, and the sign is
     * kept.
     *
     * <p>Function combatFieldsLandInCOrder coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("combat:1:-2:3 is to-hit, to-damage, to-AC, in that order")
    void combatFieldsLandInCOrder() {
        CurseParseRecord r = record("name:x\ncombat:1:-2:3\n");

        assertEquals("1", r.combatToH());
        assertEquals("-2", r.combatToD());
        assertEquals("3", r.combatToA());
    }

    /**
     * C's {@code parse_curse_weight}, {@code parse_curse_combat} and {@code parse_curse_time}
     * assign, so the last line wins, and each is independent of the others: a second {@code weight:}
     * leaves the combat adjustments alone.
     *
     * <p>Function aRepeatedWeightCombatOrTimeKeepsTheLastLine coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a repeated weight:, combat: or time: keeps the last line, as C assigns")
    void aRepeatedWeightCombatOrTimeKeepsTheLastLine() {
        CurseParseRecord r = record(
                "name:x\nweight:10\ncombat:1:2:3\ntime:d50\nweight:150\ncombat:7:8:9\ntime:1d500\n");

        assertEquals("150", r.weightAdjustment());
        assertEquals("7", r.combatToH());
        assertEquals("8", r.combatToD());
        assertEquals("9", r.combatToA());
        assertEquals("1d500", r.time());
    }

    /**
     * The record does not range-check the weight: C refuses an adjustment outside 16 bits at
     * parse time, but here the number is still text and the assembler refuses it, so the record
     * holds {@code 40000} and {@code -32769} as written.
     *
     * <p>Function aWeightOutsideSixteenBitsIsStillText coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a weight outside 16 bits is kept as written, for the assembler to refuse")
    void aWeightOutsideSixteenBitsIsStillText() {
        assertEquals("40000", record("name:x\nweight:40000\n").weightAdjustment());
        assertEquals("-32769", record("name:x\nweight:-32769\n").weightAdjustment());
    }

    /**
     * C's {@code parse_curse_msg} calls {@code string_append}, so two {@code msg:} lines become one
     * string with nothing between them, and the first line on its own is just that line.
     *
     * <p>Function repeatedMsgLinesAreAppendedWithNoSeparator coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("msg: lines are appended with no separator")
    void repeatedMsgLinesAreAppendedWithNoSeparator() {
        assertEquals("Your weapon turns on you!", record("name:x\nmsg:Your weapon turns on you!\n").message());
        assertEquals("ab cd", record("name:x\nmsg:ab \nmsg:cd\n").message());
        assertEquals("OneTwoThree", record("name:x\nmsg:One\nmsg:Two\nmsg:Three\n").message());
    }

    /**
     * {@code type:}, {@code flags:} and {@code conflict-flags:} add to what is already set, as C's
     * {@code poss[tval] = true} and its flag bits do, so every line counts, in file order, and a
     * {@code |} or a space between flags on one line splits them as C's {@code strtok} on
     * {@code " |"} does. A {@code type:} given twice is held twice here, where C holds it once.
     *
     * <p>Function typeFlagsAndConflictFlagsAccumulateAcrossLines coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("type:, flags: and conflict-flags: accumulate across lines, in order")
    void typeFlagsAndConflictFlagsAccumulateAcrossLines() {
        CurseParseRecord r = record(
                "name:x\ntype:ring\ntype:amulet\ntype:ring\nflags:AGGRAVATE | IMPAIR_HP\n"
                        + "flags:AFRAID\nconflict-flags:NO_TELEPORT\nconflict-flags:AFRAID | PROT_FEAR\n");

        assertEquals(List.of("ring", "amulet", "ring"), r.type());
        assertEquals(List.of("AGGRAVATE", "IMPAIR_HP", "AFRAID"), r.flags());
        assertEquals(List.of("NO_TELEPORT", "AFRAID", "PROT_FEAR"), r.cFlag());
    }

    /**
     * The {@code values:} line keeps each label and its number as text, a {@code RES_} key as
     * written, and lines add to each other. A label written twice keeps its last number, as C's
     * second write over the same modifier does, so {@code STR[-5]} then {@code STR[2]} is 2, and
     * the label stays where it first appeared.
     *
     * <p>Function valuesKeepLabelAndNumberAndTheLastLabelWins coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("values: keeps label and number text, and a repeated label keeps the last")
    void valuesKeepLabelAndNumberAndTheLastLabelWins() {
        CurseParseRecord r = record(
                "name:x\nvalues:STR[-5] | RES_FIRE[1]\nvalues:DEX[+3]\nvalues:STR[2]\n");

        assertEquals(List.of("STR", "RES_FIRE", "DEX"), new ArrayList<>(r.values().keySet()));
        assertEquals("2", r.values().get("STR"));
        assertEquals("1", r.values().get("RES_FIRE"));
        assertEquals("+3", r.values().get("DEX"));
    }

    /**
     * {@code desc:} and {@code conflict:} keep one entry per line, in file order. The record does
     * not join the descriptions (C's {@code string_append} does, and the assembler joins them), and
     * it does not split a {@code conflict:} name at a {@code |}: C stores {@code |text|} and so
     * would match two curses for {@code b|c}, an accepted deviation from 261215.
     *
     * <p>Function descAndConflictKeepOneEntryPerLine coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("desc: and conflict: keep one entry per line, a conflict name whole")
    void descAndConflictKeepOneEntryPerLine() {
        CurseParseRecord r = record(
                "name:x\ndesc:first part, \ndesc:second part\nconflict:chilled to the bone\n"
                        + "conflict:b|c\n");

        assertEquals(List.of("first part, ", "second part"), r.desc());
        assertEquals(List.of("chilled to the bone", "b|c"), r.conflict());
    }

    /**
     * Each {@code effect:} starts a new block, and the {@code effect-yx:} and {@code dice:} lines
     * after it amend that block and no other, as C's handlers walk to the last effect in the chain.
     * The first effect keeps its own coordinates and dice when a second one follows.
     *
     * <p>Function effectLinesAmendTheEffectBeforeThem coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("effect-yx: and dice: amend the effect before them, and only that one")
    void effectLinesAmendTheEffectBeforeThem() {
        CurseParseRecord r = record(
                "name:x\neffect:TIMED_INC:POISONED\neffect-yx:2:3\ndice:5\neffect:WAKE\ndice:10+d10\n");

        assertEquals(2, r.effects().size());
        EffectParseRecord first = r.effects().get(0);
        EffectParseRecord second = r.effects().get(1);
        assertEquals("TIMED_INC", first.typeInit());
        assertEquals("2", first.yVal());
        assertEquals("3", first.xVal());
        assertEquals("5", first.diceString());
        assertEquals("WAKE", second.typeInit());
        assertEquals("10+d10", second.diceString());
    }

    /**
     * {@code effect-yx:}, {@code dice:} and {@code expr:} with no effect before them are dropped
     * without an error, as C's {@code parse_curse_effect_yx}, {@code parse_curse_dice} and
     * {@code parse_curse_expr} each return {@code PARSE_ERROR_NONE} when the curse has no effect
     * ("assume that this is human and not parser error"). The record has no effects, and the parse
     * has no syntax error.
     *
     * <p>Function effectLinesBeforeAnyEffectAreDropped coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("effect-yx:, dice: and expr: before any effect: are dropped without error")
    void effectLinesBeforeAnyEffectAreDropped() {
        CurseGrammar parser = parser("name:x\neffect-yx:2:3\ndice:5\nexpr:B:PLAYER_LEVEL:+ 0\ndesc:y\n");
        List<CurseParseRecord> all = parser.file().records;

        assertEquals(0, parser.getNumberOfSyntaxErrors());
        assertEquals(1, all.size());
        assertEquals(List.of(), all.getFirst().effects());
        assertEquals(List.of("y"), all.getFirst().desc());
    }

    /**
     * An {@code expr:} binds only to an effect that has dice: C's {@code parse_curse_expr} returns
     * {@code PARSE_ERROR_NONE} and does nothing when {@code effect->dice == NULL}. With a
     * {@code dice:} line before it the letter, base and operations are kept as text; without one
     * they are not.
     *
     * <p>Function anExprNeedsDiceOnTheEffect coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("expr: is kept only when the last effect has dice")
    void anExprNeedsDiceOnTheEffect() {
        EffectParseRecord withDice = record(
                "name:x\neffect:DAMAGE\ndice:$B\nexpr:B:WEAPON_DAMAGE:+ 0\n").effects().getFirst();
        EffectParseRecord withoutDice = record(
                "name:x\neffect:DAMAGE\nexpr:B:WEAPON_DAMAGE:+ 0\n").effects().getFirst();

        assertEquals("$B", withDice.diceString());
        assertEquals("B", withDice.expressionChars());
        assertEquals("WEAPON_DAMAGE", withDice.expressionBases());
        assertEquals("+ 0", withDice.expressionOperations());
        assertEquals("", withoutDice.expressionChars());
        assertEquals("", withoutDice.expressionBases());
        assertEquals("", withoutDice.expressionOperations());
    }

    /**
     * {@code time:} belongs to the curse, as C's {@code parse_curse_time} writes
     * {@code curse->obj->time}, not to the effect before it: the record's {@code time} is the text
     * and the effect's dice is untouched, wherever the line sits in the record.
     *
     * <p>Function timeBelongsToTheRecordNotTheEffect coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("time: is the record's own, whatever effect comes before it")
    void timeBelongsToTheRecordNotTheEffect() {
        CurseParseRecord after = record("name:x\neffect:TELEPORT\ndice:40\ntime:d100\n");
        CurseParseRecord before = record("name:x\ntime:1d200\neffect:TELEPORT\ndice:40\n");

        assertEquals("d100", after.time());
        assertEquals("40", after.effects().getFirst().diceString());
        assertEquals("1d200", before.time());
        assertEquals("40", before.effects().getFirst().diceString());
    }

    /**
     * A second {@code name:} line starts a new record, as C's {@code parse_curse_name} allocates a
     * new zeroed curse: nothing from the first record carries into the second, and the directive
     * lines after it belong to the second.
     *
     * <p>Function aNewNameStartsAFreshRecord coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a second name: starts a fresh record that inherits nothing")
    void aNewNameStartsAFreshRecord() {
        List<CurseParseRecord> all = records(
                "name:one\ntype:ring\nweight:5\nmsg:hello\nflags:AFRAID\nvalues:STR[1]\n"
                        + "name:two\ndesc:later\n");

        assertEquals(2, all.size());
        assertEquals("one", all.get(0).name());
        assertEquals(List.of("ring"), all.get(0).type());
        assertEquals("5", all.get(0).weightAdjustment());
        assertEquals("hello", all.get(0).message());
        assertEquals(List.of(), all.get(0).desc());
        assertEquals("two", all.get(1).name());
        assertEquals(List.of(), all.get(1).type());
        assertEquals("", all.get(1).weightAdjustment());
        assertNull(all.get(1).message());
        assertEquals(List.of(), all.get(1).flags());
        assertEquals(Map.of(), all.get(1).values());
        assertEquals(List.of("later"), all.get(1).desc());
    }

    /**
     * Directives may come in any order after {@code name:}, each landing in its own component, as
     * C's handlers each act on the curse and not on what came before. (The effect lines are the
     * exception, as they act on the last effect; they are kept in order here.)
     *
     * <p>Function directiveOrderDoesNotMatter coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("directives in any order land in the same components")
    void directiveOrderDoesNotMatter() {
        CurseParseRecord r = record(
                "name:x\nconflict-flags:AFRAID\nmsg:boo\ntime:d10\nvalues:STR[1]\ndesc:d\n"
                        + "flags:AGGRAVATE\nconflict:y\neffect:WAKE\ncombat:1:2:3\nweight:4\ntype:ring\n");

        assertEquals("x", r.name());
        assertEquals(List.of("ring"), r.type());
        assertEquals("4", r.weightAdjustment());
        assertEquals("1", r.combatToH());
        assertEquals("2", r.combatToD());
        assertEquals("3", r.combatToA());
        assertEquals("WAKE", r.effects().getFirst().typeInit());
        assertEquals(List.of("AGGRAVATE"), r.flags());
        assertEquals(Map.of("STR", "1"), r.values());
        assertEquals("boo", r.message());
        assertEquals(List.of("d"), r.desc());
        assertEquals(List.of("y"), r.conflict());
        assertEquals(List.of("AFRAID"), r.cFlag());
        assertEquals("d10", r.time());
    }

    /**
     * A directive before the first {@code name:} never reaches a record: C returns
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER} from each handler when there is no current curse,
     * and the grammar reports a syntax error, which {@code CurseReader.extract} turns into a
     * thrown error before the assembler is reached.
     *
     * <p>Function aDirectiveBeforeAnyNameIsASyntaxError coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a directive before any name: is a syntax error")
    void aDirectiveBeforeAnyNameIsASyntaxError() {
        CurseGrammar parser = parser("type:cloak\nname:x\n");
        parser.file();

        assertTrue(parser.getNumberOfSyntaxErrors() > 0);
    }

    /**
     * An empty file is no records, as C accepts an empty {@code curse.txt}.
     *
     * <p>Function anEmptyFileIsNoRecords coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("an empty file gives no records")
    void anEmptyFileIsNoRecords() {
        assertEquals(0, records("").size());
    }
}
