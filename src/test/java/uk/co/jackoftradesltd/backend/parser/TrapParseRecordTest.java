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
import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.trap.TrapGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.trap.TrapLexer;
import uk.co.jackoftradesltd.backend.parser.trap.TrapParseRecord;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of {@link TrapParseRecord} as {@code TrapGrammar} writes it, without the assembler: the text
 * of each directive with no conversion. The record has no logic, so every test runs a few lines of
 * {@code trap.txt} through the lexer and grammar and reads the record back.
 *
 * <p>The expected values come from the {@code parse_trap_*} handlers in [C] {@code init.c}: a
 * directive that is never read leaves the zeroed member (empty here), text lines append, flags add
 * up, and the {@code graphics:}, {@code appear:} and {@code visibility:} values are assigned, so the
 * last line wins.
 *
 * <p>Class TrapParseRecordTest coded on 261223, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
class TrapParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, without the assembler. A lexer or
     * grammar error fails the test.
     *
     * <p>Function records coded on 261223, commented in full on 261223.
     *
     * @param text the lines of a {@code trap.txt}
     * @return the parse records, in file order
     */
    private static List<TrapParseRecord> records(String text) {
        TrapLexer lexer = new TrapLexer(CharStreams.fromString(text));
        TrapGrammar parser = new TrapGrammar(new CommonTokenStream(lexer));
        ParseErrors errors = ParseErrors.install(lexer, parser, "trap.txt");
        List<TrapParseRecord> records = parser.file().traps;
        errors.throwIfAny();
        return records;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261223, commented in full on 261223.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static TrapParseRecord record(String text) {
        List<TrapParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component. Each text is different, so a swap of any two shows,
     * the {@code name:}/{@code desc:} crossover included.
     *
     * <p>Function everyDirectiveLandsInItsOwnComponent coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("every directive lands in its own component as written")
    void everyDirectiveLandsInItsOwnComponent() {
        TrapParseRecord r = record("""
                name:pit:spiked pit
                graphics:^:Slate
                appear:1:2:3
                visibility:2d10M50
                flags:TRAP | FLOOR
                desc:flavour
                msg:hit
                save:FEATHER | FREE_ACT
                msg-good:good
                msg-bad:bad
                msg-xtra:extra
                effect:DAMAGE
                dice:2d6
                effect-xtra:TIMED_INC:CUT
                dice-xtra:4d7
                """);

        assertEquals(new TrapParseRecord("pit", "flavour", "spiked pit", "hit", "good", "bad", "extra",
                        "^", "Slate", "1", "2", "3", "2d10M50", List.of("TRAP", "FLOOR"),
                        List.of("FEATHER", "FREE_ACT"), r.effects(), r.xtraEffects(), 1),
                r);
        assertEquals(1, r.effects().size());
        assertEquals("DAMAGE", r.effects().getFirst().typeInit());
        assertEquals("2d6", r.effects().getFirst().diceString());
        assertEquals(12, r.effects().getFirst().line());
        assertEquals(1, r.xtraEffects().size());
        assertEquals("TIMED_INC", r.xtraEffects().getFirst().typeInit());
        assertEquals("CUT", r.xtraEffects().getFirst().subTypeWrapper());
        assertEquals("4d7", r.xtraEffects().getFirst().diceString());
        assertEquals(14, r.xtraEffects().getFirst().line());
    }

    /**
     * A {@code name:} line is a whole record, as C leaves the rest of the struct zeroed.
     *
     * <p>Function aNameOnlyRecordIsAllEmpty coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a name: line alone gives empty text and empty lists, never null")
    void aNameOnlyRecordIsAllEmpty() {
        assertEquals(new TrapParseRecord("a", "", "b", "", "", "", "", "", "", "", "", "", "",
                        List.of(), List.of(), List.of(), List.of(), 1),
                record("name:a:b\n"));
    }

    /**
     * C refuses a {@code name:} line with nothing after its second colon as a missing field. The
     * grammar lets it through as {@code null}, which the assembler refuses; one blank is text in both.
     *
     * <p>Function onlyAMissingDescriptionIsNull coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a description is null when nothing follows the colon, and text otherwise")
    void onlyAMissingDescriptionIsNull() {
        assertNull(record("name:a:\n").description());
        assertEquals(" ", record("name:a: \n").description());
        assertEquals("b: c", record("name:a:b: c\n").description());
    }

    /**
     * C reads the numbers in base 0 and refuses a minus. Both are the assembler's business, so the
     * text keeps the leading zero and the sign.
     *
     * <p>Function numbersKeepTheirTextUnread coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("appear: and visibility: keep their text, leading zero and minus included")
    void numbersKeepTheirTextUnread() {
        TrapParseRecord r = record("name:a:b\nappear:010:-2:0\nvisibility:010\n");

        assertEquals("010", r.rarity());
        assertEquals("-2", r.minDepth());
        assertEquals("0", r.maxNum());
        assertEquals("010", r.power());
    }

    /**
     * The grammar strips no enum prefix. C holds the same text and refuses it at the lookup.
     *
     * <p>Function anEnumPrefixIsKept coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a TRF_ or OF_ prefix in the file is kept")
    void anEnumPrefixIsKept() {
        TrapParseRecord r = record("name:a:b\nflags:TRF_TRAP\nsave:OF_FEATHER\n");

        assertEquals(List.of("TRF_TRAP"), r.flags());
        assertEquals(List.of("OF_FEATHER"), r.saveFlags());
    }

    /**
     * Repeats fold as the handlers fold them: append, add, or assign. The lines are split by others so
     * that the joining is not only of neighbours.
     *
     * <p>Function repeatedLinesFoldAsInC coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("text joins, flags add up and single values keep the last line")
    void repeatedLinesFoldAsInC() {
        assertEquals(new TrapParseRecord("a", "d1d2", "b", "m1m2", "g1g2", "b1b2", "x1x2", "%", "r",
                        "4", "5", "6", "20", List.of("TRAP", "FLOOR"), List.of("FEATHER", "FREE_ACT"),
                        List.of(), List.of(), 1),
                record("""
                        name:a:b
                        graphics:^:w
                        appear:1:2:3
                        visibility:10
                        flags:TRAP
                        save:FEATHER
                        desc:d1
                        msg:m1
                        msg-good:g1
                        msg-bad:b1
                        msg-xtra:x1
                        graphics:%:r
                        appear:4:5:6
                        visibility:20
                        flags:FLOOR
                        save:FREE_ACT
                        desc:d2
                        msg:m2
                        msg-good:g2
                        msg-bad:b2
                        msg-xtra:x2
                        """));
    }

    /**
     * C's {@code parse_trap_dice()} and {@code parse_trap_dice_xtra()} each walk to the end of their
     * own list, and do nothing when it is empty.
     *
     * <p>Function diceFillInTheLastEntryOfTheirOwnList coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("dice go to the last entry of their own list, and are dropped with no entry")
    void diceFillInTheLastEntryOfTheirOwnList() {
        TrapParseRecord r = record("""
                name:a:b
                dice:9
                dice-xtra:9
                effect:DAMAGE
                effect:WAKE
                effect-xtra:DAMAGE
                dice:1d4
                dice-xtra:2d6
                """);

        assertEquals(List.of("", "1d4"), r.effects().stream().map(EffectParseRecord::diceString).toList());
        assertEquals(List.of("2d6"), r.xtraEffects().stream().map(EffectParseRecord::diceString).toList());
    }

    /**
     * Each {@code name:} starts a fresh record, as {@code parse_trap_name()} allocates a new struct
     * every time. Comments and blank lines count towards {@code line}.
     *
     * <p>Function eachNameStartsAFreshRecordWithItsOwnLine coded on 261223, commented in full on
     * 261223.
     */
    @Test
    @DisplayName("each name: starts a fresh record with its own line number")
    void eachNameStartsAFreshRecordWithItsOwnLine() {
        List<TrapParseRecord> all = records(
                "# comment\n\nname:pit:pit\nflags:TRAP\neffect:DAMAGE\n\nname:pit:pit\n");

        assertEquals(2, all.size());
        assertEquals(3, all.getFirst().line());
        assertEquals(new TrapParseRecord("pit", "", "pit", "", "", "", "", "", "", "", "", "", "",
                        List.of(), List.of(), List.of(), List.of(), 7),
                all.get(1));
    }

    /**
     * C reads a colour as a {@code sym}, cut at the next colon; the record holds the whole rest of the
     * line. Parked in {@code docs/Parked.md}.
     *
     * <p>Function aColourKeepsItsColonTailHereWhereCCutsIt coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a colour keeps the text after a colon, where C cuts it")
    void aColourKeepsItsColonTailHereWhereCCutsIt() {
        assertEquals("r:junk", record("name:a:b\ngraphics:^:r:junk\n").colour());
    }

    /**
     * C's {@code save:} is a required {@code str}, so a bare one is {@code PARSE_ERROR_MISSING_FIELD}.
     * The grammar leaves the flag optional and the record's list stays empty. Parked in
     * {@code docs/Parked.md} and {@code docs/grammar_issues.md}.
     *
     * <p>Function aBareSaveLineGivesAnEmptyListHereWhereCRefusesIt coded on 261223, commented in full
     * on 261223.
     */
    @Test
    @DisplayName("a bare save: gives an empty list, where C refuses the line")
    void aBareSaveLineGivesAnEmptyListHereWhereCRefusesIt() {
        assertEquals(List.of(), record("name:a:b\nsave:\n").saveFlags());
    }

    /**
     * C's {@code parse_trap_expr()} and {@code parse_trap_expr_xtra()} bind to the dice of the last
     * entry of their own list, and do nothing when it has none.
     *
     * <p>Function exprsAddToTheDiceOfTheirOwnList coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("expr lines add to their own list's dice, and are dropped with no dice")
    void exprsAddToTheDiceOfTheirOwnList() {
        TrapParseRecord r = record("""
                name:a:b
                effect:DAMAGE
                expr:B:DUNGEON_LEVEL:+ 1
                dice:$B+$Sd4
                expr:B:DUNGEON_LEVEL:+ 1
                expr:S:DUNGEON_LEVEL:/ 2
                effect-xtra:DAMAGE
                expr-xtra:B:DUNGEON_LEVEL:+ 3
                dice-xtra:$Bd$S
                expr-xtra:B:DUNGEON_LEVEL:+ 3
                expr-xtra:S:DUNGEON_LEVEL:/ 4
                """);

        EffectParseRecord effect = r.effects().getFirst();
        assertEquals("B^S", effect.expressionChars());
        assertEquals("DUNGEON_LEVEL^DUNGEON_LEVEL", effect.expressionBases());
        assertEquals("+ 1^/ 2", effect.expressionOperations());
        EffectParseRecord xtra = r.xtraEffects().getFirst();
        assertEquals("B^S", xtra.expressionChars());
        assertEquals("DUNGEON_LEVEL^DUNGEON_LEVEL", xtra.expressionBases());
        assertEquals("+ 3^/ 4", xtra.expressionOperations());
    }

    /**
     * C's {@code parse_trap_dice()} builds a new dice object and frees the old one, and the bound
     * expressions go with it.
     *
     * <p>Function aSecondDiceLineDropsTheBoundExpressions coded on 261223, commented in full on
     * 261223.
     */
    @Test
    @DisplayName("a second dice line replaces the first and drops its expressions")
    void aSecondDiceLineDropsTheBoundExpressions() {
        TrapParseRecord r = record("""
                name:a:b
                effect:DAMAGE
                dice:$B
                expr:B:DUNGEON_LEVEL:+ 1
                dice:2d6
                effect-xtra:DAMAGE
                dice-xtra:$B
                expr-xtra:B:DUNGEON_LEVEL:+ 1
                dice-xtra:4d7
                """);

        for (EffectParseRecord effect : List.of(r.effects().getFirst(), r.xtraEffects().getFirst())) {
            assertEquals("", effect.expressionChars());
            assertEquals("", effect.expressionBases());
            assertEquals("", effect.expressionOperations());
        }
        assertEquals("2d6", r.effects().getFirst().diceString());
        assertEquals("4d7", r.xtraEffects().getFirst().diceString());
    }

    /**
     * C's primary handlers walk {@code t->effect}, so a line after an {@code effect-xtra:} still
     * reaches the primary effect, and the {@code -xtra} forms walk {@code t->effect_xtra}.
     *
     * <p>Function positionsGoToTheLastEntryOfTheirOwnList coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("effect-yx and effect-yx-xtra reach their own list, whatever came between")
    void positionsGoToTheLastEntryOfTheirOwnList() {
        TrapParseRecord r = record("""
                name:a:b
                effect:DAMAGE
                effect-xtra:DAMAGE
                effect-yx:1:2
                effect-yx-xtra:3:4
                """);

        assertEquals("1", r.effects().getFirst().yVal());
        assertEquals("2", r.effects().getFirst().xVal());
        assertEquals("3", r.xtraEffects().getFirst().yVal());
        assertEquals("4", r.xtraEffects().getFirst().xVal());
    }

    /**
     * C reads each {@code appear:} number with {@code strtoul} in base 0, which takes a sign or a
     * {@code 0x} and stops at a trailing blank. {@code TrapLexer}'s {@code DELIMITED_STRING} is the
     * longer match for all three, so no record is made.
     *
     * <p>Function appearFormsCReadsAreHardErrorsHereWhereCLoadsThem coded on 261223, commented in full
     * on 261223.
     */
    @Test
    @DisplayName("appear: with a trailing blank, a + or a 0x is refused, where C loads it")
    void appearFormsCReadsAreHardErrorsHereWhereCLoadsThem() {
        for (String value : List.of("1:2:3 ", "1:2:3\t", "+1:2:3", "0x1:2:3")) {
            assertThrows(RuntimeException.class, () -> records("name:a:b\nappear:" + value + "\n"), value);
        }
    }
}
