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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.objects.Flavour;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link FlavourParseRecord}s of one {@code kind:} block into
 * {@link Flavour} domain objects. It handles the per-line leg only — parsing the
 * index and resolving the colour — and dispatches on whether the record is a
 * {@code fixed:} line (non-null sval) or a plain {@code flavor:} line.
 *
 * <p>It deliberately does <em>not</em> resolve a fixed record's sval symbol: that
 * needs the block's tval, which lives on the enclosing {@link FlavourKindParseRecord},
 * so it is done one level up in {@link FlavourKindAssembler}.
 *
 * <p>The per-record work is C's {@code parse_flavor_flavor} in {@code init.c}, which both the
 * {@code flavor:} and the {@code fixed:} directive register, together with the
 * {@code parser_parse()} reading of its {@code uint index} in {@code parser.c}. Its outcomes are:
 * <ul>
 *   <li>An index that is not a number, or that starts with {@code -}, ends the load with
 *       {@link DataFileParseException}, as C's {@code PARSE_ERROR_NOT_NUMBER} does.</li>
 *   <li>A one-character colour that matches nothing is not an error: C's
 *       {@code color_char_to_attr()} answers white, so the flavour is kept and painted white.
 *       {@code PARSE_ERROR_INVALID_COLOR} in C is reachable only for a negative {@code char},
 *       which the data files do not contain.</li>
 *   <li>A colour name longer than one character that matches nothing is not an error either:
 *       {@code color_text_to_attr()} in {@code z-color.c} compares the name with all 32 rows of
 *       {@code color_table[]}, whose {@code name} is a {@code char[32]}, empty in the unfilled
 *       rows 28 to 31 so that it never matches, and then answers white ({@code "Default to
 *       white"}). The flavour is kept and painted white. The name {@code Shade} is one such name:
 *       the C table has no row of that name, and {@link ColourEnum#COLOUR_SHADE} has an empty name,
 *       as its row does in C.</li>
 * </ul>
 *
 * <p>Class FlavourAssembler coded before 260915, commented in full on 261217, updated on 261105 for
 * the removal of the soft-error path, on 261120 for the removal of {@code COLOUR_SHADE}, on
 * 261217 to remove the throw on an unmatched colour name, which C does not make, and on 261231 for
 * the return of {@code COLOUR_SHADE}.
 *
 * @author Rowan Crowther
 */
public class FlavourAssembler implements Assembler<FlavourParseRecord, List<Flavour>> {
    /**
     * The log the fatal index message is written to just before
     * {@link DataFileParseException} is thrown, from {@link #createError}. Nothing else is logged
     * here.
     *
     * <p>Field logger coded before 260915, commented in full on 261217.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles the flavours of one kind block, one {@link Flavour} per record and in the order
     * the records arrive. Each record goes to {@link #storeFlavour}, which reads its index and
     * resolves its colour; whether {@link FlavourParseRecord#sVal()} is {@code null} then decides
     * the constructor: a {@code null} sval is a plain {@code flavor:} line and a non-null one a
     * {@code fixed:} line, which keeps the symbol text for {@link FlavourKindAssembler} to resolve.
     *
     * <p>No record is skipped: a bad index throws, and a colour that matches nothing, whether one
     * character or a longer name, becomes white, so a list that is returned has as many flavours as
     * there are records.
     *
     * <p>The list is in file order. C's {@code parse_flavor_flavor} puts each new {@code struct flavor}
     * at the head of {@code flavors}, so C's list runs newest-first; that order is restored by the
     * {@link uk.co.jackoftradesltd.middle.objects.FlavourKind} constructor, which copies the list in
     * reverse, so nothing is reversed here.
     *
     * <p>Function assemble coded before 260915, commented in full on 261217, updated on 261105 for
     * the removal of the soft-error path, on 261217 to remove the throw on an unmatched colour
     * name, which C does not make, and on 261217 to record where C's newest-first order is restored.
     *
     * @param records  the raw flavour/fixed records of a single {@code kind:} block
     * @param filename the file being read, for the messages
     * @return the assembled flavours (fixed ones still awaiting sval resolution)
     * @throws DataFileParseException if a record's index starts with {@code -} or has no leading
     *                                digits
     */
    @Override
    public List<Flavour> assemble(@NotNull List<FlavourParseRecord> records,
                                    String filename) {
        List<Flavour> flavours = new ArrayList<>();

        for (FlavourParseRecord record : records) {
            storeFlavour(flavours, filename, record);
        }

        return flavours;
    }
    
    /**
     * Builds the one {@link Flavour} for a record and appends it to {@code flavours}: C's
     * {@code parse_flavor_flavor} in {@code init.c}, less the sval lookup and the tval and glyph,
     * which come from the enclosing {@code kind:} block.
     *
     * <p>The index is a {@code uint} in C, which {@code parser_parse()} in {@code parser.c} reads
     * with {@code strtoul} in base 0 after refusing a first character of {@code -}. The refusal is
     * made here on the raw text with {@link ParseUtils#minusFound(String)}, so {@code -0} is
     * refused although its value is 0. The reading is left to the five-argument
     * {@link ParseUtils#parseIntString(String, String, int, String, String)}, which skips leading
     * whitespace, takes one optional {@code +}, and then chooses the base from the digits that
     * follow: {@code 0x} or {@code 0X} is hexadecimal, a leading {@code 0} is octal and anything
     * else is decimal. So {@code +0x10} is 16, {@code +010} is 8, {@code +08} is 0 (the {@code 8}
     * is not an octal digit, so the {@code 0} is all {@code strtoul} reads), and {@code 12abc} is
     * 12. A value above the range of an {@code int} is clamped, the deviation recorded in the
     * {@link ParseUtils} class block, where C would wrap to 32 bits.
     *
     * <p>The colour goes through {@link ColourEnum#lookup(String)}, which sends a one-character
     * {@code attr} to C's {@code color_char_to_attr()} and a longer one to
     * {@code color_text_to_attr()} (case-insensitive on the name). {@code lookup} answers
     * {@code null} for a miss, and what that means depends on the length of {@code attr}:
     * <ul>
     *   <li>One character: {@code color_char_to_attr()} answers white for a miss, so the
     *       {@code null} becomes {@link ColourEnum#COLOUR_WHITE}. {@code attr} {@code x} is white.
     *       A blank {@code attr} is {@link ColourEnum#COLOUR_DARK}, as in C.</li>
     *   <li>Longer: {@code color_text_to_attr()} compares the name with all 32 rows of
     *       {@code color_table[]}, whose {@code name} is a {@code char[32]}, empty in the unfilled
     *       rows 28 to 31 so that it never matches, and then answers white ({@code "Default to
     *       white"}), so the {@code null} becomes {@link ColourEnum#COLOUR_WHITE} here too.
     *       {@code Mauve}, {@code Shade} and a near miss such as {@code Gre} are all white. A name
     *       that does match, such as {@code Green} or {@code light BLUE}, is found.</li>
     * </ul>
     *
     * <p>{@code text} may be {@code null}: C only appends {@code desc} when it is present, which
     * is how scroll flavours come through, and the {@link Flavour} gets the {@code null}.
     *
     * <p>Function storeFlavour coded before 260915, commented in full on 261217, updated on 261120
     * for the removal of {@code COLOUR_SHADE}, and on 261217 to remove the throw on an unmatched
     * colour name, which C does not make, and for taking the {@code record} whole.
     *
     * @param flavours the list being built, appended to
     * @param filename the file being read, for the messages
     * @param record   the raw record: its index text, its colour (a one-character code or a name),
     *                 its {@code text}, which is {@code null} when the line has none, and its
     *                 sval symbol, which is {@code null} for {@code flavor:} and set for
     *                 {@code fixed:}
     * @throws DataFileParseException if the record's index starts with {@code -} or has no leading
     *                                digits
     */
    private void storeFlavour(List<Flavour> flavours, String filename, FlavourParseRecord record) {
        String text = record.text();
        String sVal = record.sVal();
        String attr = record.attr();
        String indexStr = record.index();
        int line = record.line();
        if (ParseUtils.minusFound(indexStr)) {
            throw createError("an illegal negative index value: ", line, filename, indexStr);
        }
        int index = ParseUtils.parseIntString("Flavour", indexStr, line, filename, "index");
        
        ColourEnum colour = ColourEnum.lookup(attr);
        // C answers white for a miss on both paths: color_char_to_attr() for a one-character attr and
        // color_text_to_attr() ("Default to white") for a longer name. lookup returns null for
        // either, so the fall-back to white is made here.
        if (colour == null) {
            colour = ColourEnum.COLOUR_WHITE;
        }
        
        if (sVal == null) {
            flavours.add(new Flavour(text, colour, index));
        } else {
            flavours.add(new Flavour(text, sVal, colour, index));
        }
    }

    /**
     * Builds the exception for a refused record, after logging the message as fatal. The message
     * reads "Flavour starting at line: N of file: F has " then {@code prefix} then {@code value},
     * so {@code prefix} carries its own trailing {@code ": "}. The caller throws the result.
     *
     * <p>Function createError coded on 261217, commented in full on 261217.
     *
     * @param prefix   the reason, ending in {@code ": "}, for example {@code "an illegal negative
     *                 index value: "}
     * @param line     the line the record starts on
     * @param filename the file being read
     * @param value    the offending text, quoted at the end of the message
     * @return the exception to throw
     */
    private static DataFileParseException createError(String prefix, int line, String filename, String value) {
        String msg = "Flavour starting at line: "  + line + " of file: " + filename + " has " +
                prefix + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}
