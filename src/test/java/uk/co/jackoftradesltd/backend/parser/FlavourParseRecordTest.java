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
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourKindParseRecord;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.flavour.FlavourGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.flavour.FlavourLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pins what {@link FlavourParseRecord} holds when the generated {@code FlavourGrammar} builds it,
 * before {@code FlavourAssembler} reads it. The record is a plain carrier, so the C reference is
 * {@code parse_flavor_flavor()} in {@code init.c}, which handles both
 * {@code "flavor uint index sym attr ?str desc"} and
 * {@code "fixed uint index sym sval sym attr ?str desc"}: {@code parser_hasval(p, "sval")} tells a
 * fixed line from a plain one, and {@code parser_hasval(p, "desc")} decides whether the text is
 * stored or left {@code NULL}.
 *
 * <p>The tests feed text straight to the lexer and grammar, with no reader and no assembler, so
 * what they see is exactly the raw text the lexer cut and the line each flavour was written on.
 * Nothing is converted here: C's {@code parser_getuint()} on the index, the colour lookup and the
 * {@code lookup_sval()} on the symbol all run later, in the assemblers.
 *
 * <p>Test class FlavourParseRecordTest coded on 261218, commented in full on 261218.
 *
 * @author Rowan Crowther
 */
class FlavourParseRecordTest {

    /**
     * Runs {@code text} through {@code FlavourLexer} and {@code FlavourGrammar}'s {@code file}
     * rule and returns the flavour records of the first {@code kind:} block.
     *
     * <p>Function records coded on 261218, commented in full on 261218.
     *
     * @param text the contents of a {@code flavor.txt}-style file, beginning with a {@code kind:}
     *             line
     * @return the first block's flavour records, in file order
     */
    private static List<FlavourParseRecord> records(String text) {
        FlavourLexer lexer = new FlavourLexer(CharStreams.fromString(text));
        FlavourGrammar parser = new FlavourGrammar(new CommonTokenStream(lexer));
        List<FlavourKindParseRecord> sections = parser.file().sections;
        return sections.get(0).records();
    }

    /**
     * A {@code flavor:} line gives a null sval, and the index, colour and description are the
     * text of the line's fields. {@code flavor:1:d:Plain} in C leaves {@code f->sval} at
     * {@code SV_UNKNOWN} (no {@code sval} field) and stores {@code "Plain"} (a {@code desc}
     * field).
     *
     * <p>Function aPlainFlavourLineHasNoSval coded on 261218, commented in full on 261218.
     */
    @Test
    void aPlainFlavourLineHasNoSval() {
        List<FlavourParseRecord> list = records("kind:ring:=\nflavor:1:d:Plain\n");

        assertEquals(List.of(new FlavourParseRecord("1", null, "d", "Plain", 2)), list);
    }

    /**
     * A {@code fixed:} line carries its sval symbol as written, spaces and capitals included, and
     * the colour is the second symbol. C's {@code "fixed uint index sym sval sym attr ?str desc"}
     * reads them in that order.
     *
     * <p>Function aFixedLineKeepsItsSvalSymbol coded on 261218, commented in full on 261218.
     */
    @Test
    void aFixedLineKeepsItsSvalSymbol() {
        List<FlavourParseRecord> list = records("kind:ring:=\nfixed:2:Ring of Power:r:Ruby\n");

        assertEquals(List.of(new FlavourParseRecord("2", "Ring of Power", "r", "Ruby", 2)), list);
    }

    /**
     * A scroll flavour, {@code flavor:5:w} with nothing after the colour, has a null text. C's
     * optional {@code ?str desc} is then absent and {@code f->text} stays at the {@code NULL}
     * that {@code mem_zalloc()} gave it.
     *
     * <p>Function aFlavourWithNoDescriptionHasNullText coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void aFlavourWithNoDescriptionHasNullText() {
        List<FlavourParseRecord> list = records("kind:scroll:?\nflavor:5:w\n");

        assertEquals(1, list.size());
        assertEquals("w", list.get(0).attr());
        assertNull(list.get(0).text());
    }

    /**
     * A {@code fixed:} line with no description is legal, as C's {@code ?str desc} allows, whether
     * the line stops at the colour or has a colon after it with nothing following. Both leave the
     * text null and the sval set.
     *
     * <p>Function aFixedLineWithNoDescriptionHasNullText coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void aFixedLineWithNoDescriptionHasNullText() {
        List<FlavourParseRecord> list = records(
                "kind:ring:=\nfixed:1:Ring of Power:r\nfixed:2:Ring of Power:r:\n");

        assertEquals(2, list.size());
        assertEquals("Ring of Power", list.get(0).sVal());
        assertNull(list.get(0).text());
        assertEquals("Ring of Power", list.get(1).sVal());
        assertNull(list.get(1).text());
    }

    /**
     * The index and colour are kept as written: a negative or zero-padded index and a colour
     * name of more than one character come through as text. C refuses a negative index in
     * {@code parser_getuint()} and a bad colour in {@code color_text_to_attr()}, but both happen
     * in the assemblers, not in this record.
     *
     * <p>Function indexAndColourAreKeptAsText coded on 261218, commented in full on 261218.
     */
    @Test
    void indexAndColourAreKeptAsText() {
        List<FlavourParseRecord> list = records("kind:ring:=\nflavor:-1:Light Green:Jade\nflavor:007:W:Pearl\n");

        assertEquals(List.of(
                new FlavourParseRecord("-1", null, "Light Green", "Jade", 2),
                new FlavourParseRecord("007", null, "W", "Pearl", 3)), list);
    }

    /**
     * Each record's line is the line its own {@code flavor:} or {@code fixed:} directive was
     * written on, counted from 1 across the whole file, and the records stay in file order with
     * plain and fixed lines mixed. C would prepend each to its list, so its list is the reverse;
     * the assembler decides that order, not the record.
     *
     * <p>Function linesAreTheDirectivesOwnLineInFileOrder coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void linesAreTheDirectivesOwnLineInFileOrder() {
        List<FlavourParseRecord> list = records(
                "# a comment\nkind:ring:=\nflavor:1:d:A\nfixed:2:Ring of Power:r:B\nflavor:3:g:C\n");

        assertEquals(List.of(3, 4, 5), list.stream().map(FlavourParseRecord::line).toList());
        assertEquals(List.of("1", "2", "3"), list.stream().map(FlavourParseRecord::index).toList());
        assertNull(list.get(0).sVal());
        assertEquals("Ring of Power", list.get(1).sVal());
        assertNull(list.get(2).sVal());
    }
}
