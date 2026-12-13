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
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.activation.ActivationParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.activations.ActivationsLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what {@link ActivationParseRecord} holds when the generated {@code ActivationsGrammar}
 * builds it, before {@code ActivationAssembler} reads it. The record is a plain carrier, so the
 * C reference here is the {@code parse_act_*} handlers in {@code obj-init.c}, which run once per
 * line as the line is read: each handler call becomes one {@link Directive}, in the same order,
 * and {@code parse_act_name} starting a new {@code struct activation} becomes a new record.
 *
 * <p>The tests feed text straight to the lexer and grammar, with no reader and no assembler, so
 * what they see is exactly the raw text the lexer cut and the line each directive was written on.
 *
 * <p>Class ActivationParseRecordTest coded on 261213, commented in full on 261213.
 *
 * @author Rowan Crowther
 */
class ActivationParseRecordTest {

    /**
     * Runs {@code text} through {@code ActivationsLexer} and {@code ActivationsGrammar}'s
     * {@code file} rule and returns the records, in file order.
     *
     * <p>Function records coded on 261213, commented in full on 261213.
     *
     * @param text the contents of an {@code activation.txt}-style file
     * @return the parse records the grammar built
     */
    private static List<ActivationParseRecord> records(String text) {
        ActivationsLexer lexer = new ActivationsLexer(CharStreams.fromString(text));
        ActivationsGrammar parser = new ActivationsGrammar(new CommonTokenStream(lexer));
        return parser.file().records;
    }

    /**
     * The names of {@code directives}, in order.
     *
     * <p>Function names coded on 261213, commented in full on 261213.
     */
    private static List<String> names(ActivationParseRecord record) {
        return record.directives().stream().map(Directive::name).toList();
    }

    /**
     * Every handler C registers in {@code init_parse_act} becomes a directive, in the order the
     * lines were written, with the name first. The values are the text of the line's fields, not
     * converted: {@code aim:1} is the string "1", as C's {@code uint} field is read only later.
     *
     * <p>Function everyDirectiveIsKeptInFileOrder coded on 261213, commented in full on 261213.
     */
    @Test
    void everyDirectiveIsKeptInFileOrder() {
        String text = """
                name:T
                aim:1
                level:5
                power:7
                msg:Hello
                effect:TIMED_INC:PROTEVIL
                effect-yx:2:3
                dice:$B+1d25
                expr:B:PLAYER_LEVEL:* 3
                desc:grants protection
                """;

        List<ActivationParseRecord> records = records(text);

        assertEquals(1, records.size());
        assertEquals(List.of("name", "aim", "level", "power", "msg", "effect", "effect-yx", "dice",
                "expr", "desc"), names(records.get(0)));
    }

    /**
     * Each directive's values stay as the raw text: one value for the single-field lines, and the
     * sub-type, radius and other number of {@code effect:} (C's {@code ?sym type ?int radius
     * ?int other}) and the three fields of {@code expr:} in the order C reads them.
     *
     * <p>Function valuesAreTheRawTextOfEachField coded on 261213, commented in full on 261213.
     */
    @Test
    void valuesAreTheRawTextOfEachField() {
        String text = """
                name:T
                aim:1
                level:-5
                effect:BALL:ACID:2:9
                effect-yx:-1:4
                dice:$B+1d25
                expr:B:PLAYER_LEVEL:* 3 : 2
                msg:Your {kind} glows
                """;

        List<Directive> d = records(text).get(0).directives();

        assertEquals(List.of("T"), d.get(0).values());
        assertEquals(List.of("1"), d.get(1).values());
        // C's level field is a signed int; the minus sign stays in the text
        assertEquals(List.of("-5"), d.get(2).values());
        assertEquals(List.of("BALL", "ACID", "2", "9"), d.get(3).values());
        assertEquals(List.of("-1", "4"), d.get(4).values());
        assertEquals(List.of("$B+1d25"), d.get(5).values());
        // expr's last field is a str, so it keeps the rest of the line, colon and all
        assertEquals(List.of("B", "PLAYER_LEVEL", "* 3 : 2"), d.get(6).values());
        assertEquals(List.of("Your {kind} glows"), d.get(7).values());
    }

    /**
     * An {@code effect:} line may have the name alone, as C's sub-type, radius and other number
     * are all optional; the values list then holds just the name.
     *
     * <p>Function anEffectWithOnlyANameHasOneValue coded on 261213, commented in full on 261213.
     */
    @Test
    void anEffectWithOnlyANameHasOneValue() {
        List<Directive> d = records("name:T\neffect:WAKE\n").get(0).directives();

        assertEquals(List.of("WAKE"), d.get(1).values());
    }

    /**
     * Each directive carries the 1-based line it was written on, which C holds as {@code p->lineno}
     * and the assembler quotes when it stops the load. Comment and blank lines count.
     *
     * <p>Function eachDirectiveCarriesItsOwnLineNumber coded on 261213, commented in full on 261213.
     */
    @Test
    void eachDirectiveCarriesItsOwnLineNumber() {
        String text = """
                # a comment

                name:T
                aim:0

                # another
                level:3
                """;

        List<Directive> d = records(text).get(0).directives();

        assertEquals(3, d.get(0).line());
        assertEquals(4, d.get(1).line());
        assertEquals(7, d.get(2).line());
    }

    /**
     * C runs a handler for every line, so a repeated {@code aim:} is read twice and an earlier bad
     * one would already have stopped the load. The record therefore keeps both, not just the last.
     *
     * <p>Function aRepeatedDirectiveIsKeptEveryTime coded on 261213, commented in full on 261213.
     */
    @Test
    void aRepeatedDirectiveIsKeptEveryTime() {
        List<Directive> d = records("name:T\naim:0\naim:1\nmsg:one\nmsg:two\nlevel:3\nlevel:9\n")
                .get(0).directives();

        assertEquals(List.of("name", "aim", "aim", "msg", "msg", "level", "level"),
                d.stream().map(Directive::name).toList());
        assertEquals(List.of("0"), d.get(1).values());
        assertEquals(List.of("1"), d.get(2).values());
        // msg and desc are appended by string_append in C, so both texts must reach the assembler
        assertEquals(List.of("one"), d.get(3).values());
        assertEquals(List.of("two"), d.get(4).values());
    }

    /**
     * The directives may come in any order after the name, and the record keeps the order written,
     * not a fixed aim, level, power order.
     *
     * <p>Function theOrderWrittenIsTheOrderKept coded on 261213, commented in full on 261213.
     */
    @Test
    void theOrderWrittenIsTheOrderKept() {
        ActivationParseRecord record =
                records("name:T\ndesc:d\npower:1\nmsg:m\nlevel:2\naim:0\n").get(0);

        assertEquals(List.of("name", "desc", "power", "msg", "level", "aim"), names(record));
    }

    /**
     * A directive the file does not have is simply not in the list: an absent {@code aim:},
     * {@code level:}, {@code power:}, {@code msg:} or {@code desc:} leaves C's zeroed default for
     * the assembler, so the record holds the name alone.
     *
     * <p>Function aRecordWithOnlyANameHoldsOnlyTheName coded on 261213, commented in full on 261213.
     */
    @Test
    void aRecordWithOnlyANameHoldsOnlyTheName() {
        ActivationParseRecord record = records("name:T\n").get(0);

        assertEquals(List.of("name"), names(record));
    }

    /**
     * Every {@code name:} line starts a new record, as {@code parse_act_name} allocates a new
     * {@code struct activation}. The records come in file order (the assembler reverses them), and
     * a directive belongs to the nearest name above it. Two records may share a name.
     *
     * <p>Function eachNameLineStartsANewRecord coded on 261213, commented in full on 261213.
     */
    @Test
    void eachNameLineStartsANewRecord() {
        List<ActivationParseRecord> records = records("name:A\naim:1\nname:B\nlevel:2\nname:A\n");

        assertEquals(3, records.size());
        assertEquals(List.of("A"), records.get(0).directives().get(0).values());
        assertEquals(List.of("name", "aim"), names(records.get(0)));
        assertEquals(List.of("B"), records.get(1).directives().get(0).values());
        assertEquals(List.of("name", "level"), names(records.get(1)));
        assertEquals(List.of("A"), records.get(2).directives().get(0).values());
        assertEquals(List.of("name"), names(records.get(2)));
    }

    /**
     * The grammar does not tie {@code effect-yx:}, {@code dice:} or {@code expr:} to an
     * {@code effect:} line before them. C quietly drops such a line, and the record keeps it so the
     * drop is the assembler's decision (it would otherwise lose the line number).
     *
     * <p>Function aDiceLineWithNoEffectBeforeItIsStillKept coded on 261213, commented in full on 261213.
     */
    @Test
    void aDiceLineWithNoEffectBeforeItIsStillKept() {
        ActivationParseRecord record = records("name:T\ndice:5\neffect-yx:1:2\n").get(0);

        assertEquals(List.of("name", "dice", "effect-yx"), names(record));
    }

    /**
     * A file with no records gives no {@link ActivationParseRecord}s at all, as C's
     * {@code finish_parse_act} counts zero activations.
     *
     * <p>Function aFileWithNoRecordsGivesNoRecords coded on 261213, commented in full on 261213.
     */
    @Test
    void aFileWithNoRecordsGivesNoRecords() {
        assertTrue(records("# only a comment\n\n").isEmpty());
    }

    /**
     * The record is a plain carrier: it checks nothing, so a hand-built one may hold any list,
     * including none. {@code directives()} gives back the very list it was handed.
     *
     * <p>Function aHandBuiltRecordHoldsWhatItIsGiven coded on 261213, commented in full on 261213.
     */
    @Test
    void aHandBuiltRecordHoldsWhatItIsGiven() {
        List<Directive> none = List.of();
        List<Directive> two = List.of(new Directive("aim", List.of("1"), 4),
                new Directive("name", List.of("T"), 5));

        assertSame(none, new ActivationParseRecord(none).directives());
        assertSame(two, new ActivationParseRecord(two).directives());
        // a record is a value: equal lists make equal records
        assertEquals(new ActivationParseRecord(two),
                new ActivationParseRecord(List.of(new Directive("aim", List.of("1"), 4),
                        new Directive("name", List.of("T"), 5))));
    }
}
