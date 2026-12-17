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

import org.antlr.v4.runtime.*;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.egoitem.EgoItemParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.grammars.egoitems.EgoItemsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.egoitems.EgoItemsLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what {@link EgoItemParseRecord} holds when the generated {@code EgoItemsGrammar} builds
 * it, before {@code EgoItemAssembler} reads it. The record is a plain carrier, so the C reference
 * here is the {@code parse_ego_*} handlers in {@code obj-init.c}, which run once per line as the
 * line is read: each handler call becomes one {@link Directive}, in the same order, and
 * {@code parse_ego_name} starting a new {@code struct ego_item} becomes a new record. The field
 * layout of each line is the one {@code ego_item.txt} documents in its own header and
 * {@code init_parse_ego} registers (for example {@code alloc:<commonness>:<min> to <max>}).
 *
 * <p>The tests feed text straight to the lexer and grammar, with no reader and no assembler, so
 * what they see is exactly the raw text the lexer cut and the line each directive was written on.
 * They are the only tests that look at the record as a whole: {@code EgoItemReaderTest} reaches
 * it through the assembler, and {@code FullCurseDataParseRecordTest} reads only its {@code curse}
 * directives.
 *
 * <p>Class EgoItemParseRecordTest coded on 261217, commented in full on 261217.
 *
 * @author Rowan Crowther
 */
class EgoItemParseRecordTest {

    /**
     * Turns any lexer or parser complaint into an exception, so a test text the grammar cannot
     * take fails loudly instead of printing to the console and returning half a record.
     *
     * <p>Field THROWING coded on 261217, commented in full on 261217.
     */
    private static final BaseErrorListener THROWING = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new IllegalStateException("line " + line + ":" + charPositionInLine + " " + msg);
        }
    };

    /**
     * Runs {@code text} through {@code EgoItemsLexer} and {@code EgoItemsGrammar}'s {@code file}
     * rule and returns the records, in file order. A syntax error throws.
     *
     * <p>Function records coded on 261217, commented in full on 261217.
     *
     * @param text the contents of an {@code ego_item.txt}-style file
     * @return the parse records the grammar built
     */
    private static List<EgoItemParseRecord> records(String text) {
        EgoItemsLexer lexer = new EgoItemsLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        EgoItemsGrammar parser = new EgoItemsGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        return parser.file().items;
    }

    /**
     * The names of the directives of {@code record}, in order.
     *
     * <p>Function names coded on 261217, commented in full on 261217.
     *
     * @param record the record to read
     * @return the directive names, in the record's order
     */
    private static List<String> names(EgoItemParseRecord record) {
        return record.directives().stream().map(Directive::name).toList();
    }

    /**
     * Every handler C registers in {@code init_parse_ego} becomes a directive, in the order the
     * lines were written, with {@code name:} first. All seventeen directives of {@code ego_item.txt}
     * are written once here.
     *
     * <p>Function everyDirectiveIsKeptInFileOrder coded on 261217, commented in full on 261217.
     */
    @Test
    void everyDirectiveIsKeptInFileOrder() {
        String text = """
                name:of Test
                info:400:10
                alloc:40:10 to 100
                combat:d6:d6:d4
                min-combat:1:2:3
                type:sword
                item:light:Lantern
                flags:SEE_INVIS | BLESSED
                flags-off:TAKES_FUEL
                values:STEALTH[d2] | RES_LIGHT[1]
                min-values:STEALTH[0]
                act:FIREBRAND
                time:10+d10
                brand:ACID_3
                slay:EVIL_2
                curse:vulnerability:100
                desc:A test ego.
                """;

        List<EgoItemParseRecord> records = records(text);

        assertEquals(1, records.size());
        assertEquals(List.of("name", "info", "alloc", "combat", "min-combat", "type", "item",
                "flags", "flags-off", "values", "min-values", "act", "time", "brand", "slay",
                "curse", "desc"), names(records.getFirst()));
    }

    /**
     * Each directive's values stay as the raw text, one entry per field C reads from the line:
     * {@code info} is cost then rating, {@code alloc} is commonness, minimum depth and maximum
     * depth (the {@code " to "} is a separator, not a value), {@code combat} and
     * {@code min-combat} are three fields, {@code item} is tval then sval, and {@code curse} is
     * name then power. Nothing is converted: {@code 400} is the string "400".
     *
     * <p>Function valuesAreTheRawTextOfEachField coded on 261217, commented in full on 261217.
     */
    @Test
    void valuesAreTheRawTextOfEachField() {
        String text = """
                name:of Test
                info:400:10
                alloc:40:10 to 100
                combat:d6:-2+d4:1d3M4
                min-combat:1:-2:3
                type:sword
                item:light:Wooden Torch
                act:FIREBRAND
                time:10+d10
                brand:ACID_3
                slay:EVIL_2
                curse:vulnerability:100
                desc:A test ego.
                """;

        List<Directive> d = records(text).getFirst().directives();

        assertEquals(List.of("of Test"), d.get(0).values());
        assertEquals(List.of("400", "10"), d.get(1).values());
        assertEquals(List.of("40", "10", "100"), d.get(2).values());
        assertEquals(List.of("d6", "-2+d4", "1d3M4"), d.get(3).values());
        // C's min-combat fields are signed ints, so the minus sign stays in the text
        assertEquals(List.of("1", "-2", "3"), d.get(4).values());
        assertEquals(List.of("sword"), d.get(5).values());
        assertEquals(List.of("light", "Wooden Torch"), d.get(6).values());
        assertEquals(List.of("FIREBRAND"), d.get(7).values());
        assertEquals(List.of("10+d10"), d.get(8).values());
        assertEquals(List.of("ACID_3"), d.get(9).values());
        assertEquals(List.of("EVIL_2"), d.get(10).values());
        assertEquals(List.of("vulnerability", "100"), d.get(11).values());
        assertEquals(List.of("A test ego."), d.get(12).values());
    }

    /**
     * {@code flags:} and {@code flags-off:} give one value per flag, with the {@code |}
     * separators and the blanks around them dropped, as C's {@code parser_getstr} then
     * {@code strtok} on {@code " |"} cuts them.
     *
     * <p>Function flagsGiveOneValuePerFlag coded on 261217, commented in full on 261217.
     */
    @Test
    void flagsGiveOneValuePerFlag() {
        List<Directive> d = records("name:T\nflags:SEE_INVIS | BLESSED | PROT_FEAR\nflags-off:TAKES_FUEL\n")
                .getFirst().directives();

        assertEquals(List.of("SEE_INVIS", "BLESSED", "PROT_FEAR"), d.get(1).values());
        assertEquals(List.of("TAKES_FUEL"), d.get(2).values());
    }

    /**
     * {@code values:} and {@code min-values:} give the name then the bracket text for each pair,
     * flat and in order, so {@code STEALTH[d2] | RES_LIGHT[1]} is four values. The bracket text is
     * kept as written, sign and dice included, and an empty bracket is the empty string, which is
     * the figure C's {@code grab_int_value} reads as 0.
     *
     * <p>Function valuesAndMinValuesGiveNameAndBracketTextInPairs coded on 261217, commented in
     * full on 261217.
     */
    @Test
    void valuesAndMinValuesGiveNameAndBracketTextInPairs() {
        List<Directive> d = records("name:T\nvalues:STEALTH[d2] | RES_LIGHT[1] | LIGHT[-4] | WIS[]\n"
                + "min-values:STEALTH[0] | LIGHT[-4]\n").getFirst().directives();

        assertEquals(List.of("STEALTH", "d2", "RES_LIGHT", "1", "LIGHT", "-4", "WIS", ""),
                d.get(1).values());
        assertEquals(List.of("STEALTH", "0", "LIGHT", "-4"), d.get(2).values());
    }

    /**
     * {@code flags:} and {@code flags-off:} are optional-field directives in C ({@code ?str}), so a
     * bare line, or one with only separators, is a directive with no values. The record keeps the
     * directive, with an empty list.
     *
     * <p>Function aBareFlagsLineIsADirectiveWithNoValues coded on 261217, commented in full on 261217.
     */
    @Test
    void aBareFlagsLineIsADirectiveWithNoValues() {
        List<Directive> d = records("name:T\nflags:\nflags-off: | \n").getFirst().directives();

        assertEquals(List.of("name", "flags", "flags-off"),
                d.stream().map(Directive::name).toList());
        assertTrue(d.get(1).values().isEmpty());
        assertTrue(d.get(2).values().isEmpty());
    }

    /**
     * Each directive carries the 1-based line it was written on, which C holds as {@code p->lineno}
     * and the assembler quotes when it stops the load. Comment and blank lines count.
     *
     * <p>Function eachDirectiveCarriesItsOwnLineNumber coded on 261217, commented in full on 261217.
     */
    @Test
    void eachDirectiveCarriesItsOwnLineNumber() {
        String text = """
                # a comment

                name:T
                info:1:2

                # another
                alloc:1:2 to 3
                """;

        List<Directive> d = records(text).getFirst().directives();

        assertEquals(3, d.get(0).line());
        assertEquals(4, d.get(1).line());
        assertEquals(7, d.get(2).line());
    }

    /**
     * C runs a handler for every line, so a repeated {@code info:} is read twice (the later one
     * wins), and a repeated {@code slay:}, {@code item:} or {@code desc:} adds to what the earlier
     * one did. An earlier bad line would also have stopped the load before the later one was read.
     * The record therefore keeps every line, not only the last.
     *
     * <p>Function aRepeatedDirectiveIsKeptEveryTime coded on 261217, commented in full on 261217.
     */
    @Test
    void aRepeatedDirectiveIsKeptEveryTime() {
        List<Directive> d = records("name:T\ninfo:1:2\ninfo:3:4\nslay:EVIL_2\nslay:UNDEAD_3\n"
                + "item:light:Lantern\nitem:light:Wooden Torch\ndesc:one\ndesc:two\n")
                .getFirst().directives();

        assertEquals(List.of("name", "info", "info", "slay", "slay", "item", "item", "desc", "desc"),
                d.stream().map(Directive::name).toList());
        assertEquals(List.of("1", "2"), d.get(1).values());
        assertEquals(List.of("3", "4"), d.get(2).values());
        assertEquals(List.of("EVIL_2"), d.get(3).values());
        assertEquals(List.of("UNDEAD_3"), d.get(4).values());
        // desc: lines are joined by string_append in C, so both texts must reach the assembler
        assertEquals(List.of("one"), d.get(7).values());
        assertEquals(List.of("two"), d.get(8).values());
    }

    /**
     * The directives may come in any order after the name, and the record keeps the order
     * written, not a fixed info, alloc, combat order.
     *
     * <p>Function theOrderWrittenIsTheOrderKept coded on 261217, commented in full on 261217.
     */
    @Test
    void theOrderWrittenIsTheOrderKept() {
        EgoItemParseRecord record =
                records("name:T\ndesc:d\nslay:EVIL_2\ninfo:1:2\ntype:sword\nalloc:1:2 to 3\n").getFirst();

        assertEquals(List.of("name", "desc", "slay", "info", "type", "alloc"), names(record));
    }

    /**
     * A directive the file does not have is simply not in the list: an ego with only a
     * {@code name:} line is a record holding the name alone, as {@code parse_ego_name} builds a
     * complete record from the name by itself.
     *
     * <p>Function aRecordWithOnlyANameHoldsOnlyTheName coded on 261217, commented in full on 261217.
     */
    @Test
    void aRecordWithOnlyANameHoldsOnlyTheName() {
        assertEquals(List.of("name"), names(records("name:T\n").getFirst()));
    }

    /**
     * Every {@code name:} line starts a new record, as {@code parse_ego_name} allocates a new
     * {@code struct ego_item}. The records come in file order, and a directive belongs to the
     * nearest name above it. Two records may share a name, as the header of {@code ego_item.txt}
     * says several egos may share one textual name.
     *
     * <p>Function eachNameLineStartsANewRecord coded on 261217, commented in full on 261217.
     */
    @Test
    void eachNameLineStartsANewRecord() {
        List<EgoItemParseRecord> records =
                records("name:A\ninfo:1:2\nname:B\nslay:EVIL_2\nname:A\n");

        assertEquals(3, records.size());
        assertEquals(List.of("A"), records.get(0).directives().getFirst().values());
        assertEquals(List.of("name", "info"), names(records.get(0)));
        assertEquals(List.of("B"), records.get(1).directives().getFirst().values());
        assertEquals(List.of("name", "slay"), names(records.get(1)));
        assertEquals(List.of("A"), records.get(2).directives().getFirst().values());
        assertEquals(List.of("name"), names(records.get(2)));
    }

    /**
     * A file with no records gives no {@link EgoItemParseRecord}s at all, as C's
     * {@code finish_parse_ego} counts zero egos.
     *
     * <p>Function aFileWithNoRecordsGivesNoRecords coded on 261217, commented in full on 261217.
     */
    @Test
    void aFileWithNoRecordsGivesNoRecords() {
        assertTrue(records("# only a comment\n\n").isEmpty());
    }

    /**
     * A directive before any {@code name:} line is not a record at all: C's every
     * {@code parse_ego_*} handler but {@code parse_ego_name} returns
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER} then. The grammar refuses it, which is why a
     * record built by the grammar always has {@code name:} first.
     *
     * <p>Function aDirectiveBeforeAnyNameIsASyntaxError coded on 261217, commented in full on 261217.
     */
    @Test
    void aDirectiveBeforeAnyNameIsASyntaxError() {
        assertThrows(IllegalStateException.class, () -> records("info:1:2\nname:T\n"));
    }

    /**
     * The record is a plain carrier: it checks nothing, so a hand-built one may hold any list,
     * including none. {@code directives()} gives back the very list it was handed, and two
     * records over equal lists are equal.
     *
     * <p>Function aHandBuiltRecordHoldsWhatItIsGiven coded on 261217, commented in full on 261217.
     */
    @Test
    void aHandBuiltRecordHoldsWhatItIsGiven() {
        List<Directive> none = List.of();
        List<Directive> two = List.of(new Directive("info", List.of("1", "2"), 4),
                new Directive("name", List.of("T"), 5));

        assertSame(none, new EgoItemParseRecord(none).directives());
        assertSame(two, new EgoItemParseRecord(two).directives());
        assertEquals(new EgoItemParseRecord(two),
                new EgoItemParseRecord(List.of(new Directive("info", List.of("1", "2"), 4),
                        new Directive("name", List.of("T"), 5))));
    }
}
