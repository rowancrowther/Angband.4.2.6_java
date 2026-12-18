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

package uk.co.jackoftradesltd.backend.parser.flavour;

import java.util.ArrayList;
import java.util.List;

/**
 * The raw form of one {@code kind:} block from {@code flavor.txt}: an object type,
 * the glyph its flavours draw with, and the run of {@code flavor:}/{@code fixed:}
 * lines that follow it. Produced by {@code FlavourGrammar}; the tval and glyph are
 * left as source strings for {@link FlavourKindAssembler} to resolve.
 *
 * <p>In {@code init.c} there is no such object. The {@code kind:} handler,
 * {@code parse_flavor_kind()}, stores the tval and glyph in two file-scope statics
 * ({@code flavor_tval}, {@code flavor_glyph}), and every later {@code flavor:} or
 * {@code fixed:} line, handled by {@code parse_flavor_flavor()}, copies whatever those
 * statics hold at that moment. This record makes that carry explicit: a block owns its
 * tval and glyph, and each of its lines inherits them. C also prepends each new flavour
 * to a singly linked list, so its list is in reverse file order; this record keeps file
 * order and leaves any ordering decision to the assembler.
 *
 * <p>The record holds no validation. A bad tval or glyph is refused by
 * {@link FlavourKindAssembler}, not here, and an empty {@code records} list is legal
 * (a {@code kind:} line with no lines under it).
 *
 * <p>Class FlavourKindParseRecord coded on 261218, commented in full on 261218.
 *
 * @param tVal    the object type name from the {@code kind:} line (e.g. "ring"), still as text
 * @param glyph   the display glyph for this block's flavours, still as text
 * @param records the block's flavour/fixed lines, in file order
 * @param line    the source line number of the {@code kind:} line, for errors
 * @author Rowan Crowther
 */
public record FlavourKindParseRecord(String tVal,
                                     String glyph,
                                     List<FlavourParseRecord> records,
                                     int line) {

    /**
     * Returns a copy of this block with the given flavour/fixed lines added after the ones it
     * already holds.
     *
     * <p>The copy gets its own new list, so this record and its list are left untouched, and
     * either list may be unmodifiable (a {@code List.of}). The tval, glyph and {@code kind:} line
     * number carry over unchanged. The {@code section} rule of {@code FlavourGrammar} is the only
     * caller, and it adds each block's lines to an empty starting record.
     *
     * <p>C has no counterpart: {@code parse_flavor_flavor()} prepends one flavour at a time to
     * the list held in the parser's private data. Here the lines of a block arrive together
     * and are appended, so file order is kept. An empty {@code newRecords} gives a copy
     * equal to this record.
     *
     * <p>Function appendFlavours coded on 261218, commented in full on 261218.
     *
     * @param newRecords the lines to add, in file order
     * @return a new record holding this block's lines followed by {@code newRecords}
     */
    public FlavourKindParseRecord appendFlavours(List<FlavourParseRecord> newRecords) {
        List<FlavourParseRecord> newList = new ArrayList<>();
        newList.addAll(records());
        newList.addAll(newRecords);
        return new FlavourKindParseRecord(this.tVal(), this.glyph(), newList, this.line());
    }
}
