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
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.objects.Flavour;
import uk.co.jackoftradesltd.middle.objects.FlavourKind;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Turns the raw {@link FlavourKindParseRecord}s of {@code flavor.txt} into
 * {@link FlavourKind} domain objects. For each block it resolves the tval and
 * glyph, delegates the block's individual flavours to {@link FlavourAssembler},
 * and then — because only this level knows the tval — resolves each
 * {@code fixed:} flavour's sval symbol against the object-kind table (C's
 * {@code lookup_sval}).
 *
 * <p>Because the sval lookup needs the object-kind table populated, flavours must
 * be loaded after object kinds and their artifact-synthesized special kinds
 * (the {@code fixed:} svals point exclusively at those); {@code init()} orders
 * {@code loadFlavours()} after {@code loadArtifacts()} for exactly this reason.
 *
 * <p>The block-level work is C's {@code parse_flavor_kind} in {@code init.c}, and the sval
 * resolution is the {@code lookup_sval} call ({@code obj-util.c}) inside
 * {@code parse_flavor_flavor}. Its outcomes are:
 * <ul>
 *   <li>A tval that resolves to nothing, or to {@link TValue#TV_NONE}, ends the load with
 *       {@link DataFileParseException}, as C's {@code PARSE_ERROR_UNRECOGNISED_TVAL} does for
 *       {@code tval <= 0}.</li>
 *   <li>A glyph that is not exactly one code point ends the load too, as C's
 *       {@code PARSE_ERROR_FIELD_TOO_LONG} (or missing field) does. The code point is kept whole,
 *       as C keeps a {@code wchar_t}.</li>
 *   <li>An index or colour fault in a block's flavours ends the load from inside
 *       {@link FlavourAssembler}.</li>
 *   <li>A {@code fixed:} sval that names no kind is not an error: C's {@code lookup_sval} answers
 *       -1, which the {@code uint8_t sval} of {@code struct flavor} holds as 255, so the flavour is
 *       kept with 255. A literal number is stored as it stands, wrapped to eight bits, whether or
 *       not any kind carries it; see {@link #assemble(List, String)}.</li>
 * </ul>
 *
 * <p>Whether a symbol is a number is decided by {@link ParseUtils#isTextNumber(String)}, the same
 * test {@link ObjectRegistry}'s name lookup and {@code ArtifactAssembler} use, so every text C reads
 * as a number is a number here, a tail of spaces or tabs included ({@code "5 "} is 5). No deviation
 * from {@code lookup_sval} is left on this path that a data file can reach: text C answers -1 for
 * after reading digits ({@code 12abc}) is tried as a name here, and could match only a dummy kind
 * that {@code ArtifactAssembler} made for the same text (accepted, "Artifact" in
 * {@code docs/Accepted_Deviations.md}). All 8 {@code fixed:} lines in {@code flavor.txt}
 * name their kind in words.
 *
 * <p>Class FlavourKindAssembler coded before 260915, commented in full on 261025, updated on 261105
 * for the removal of the soft-error path and on 261217 to read an sval number with
 * {@code ParseUtils.isTextNumber}, re-commented in full on 261217.
 *
 * @author Rowan Crowther
 */
public class FlavourKindAssembler implements Assembler<FlavourKindParseRecord, List<FlavourKind>> {
    /**
     * The log the fatal tval and glyph messages are written to just before
     * {@link DataFileParseException} is thrown. Nothing else is logged here.
     *
     * <p>Field logger coded before 260915, commented in full on 261025.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles every kind block in the file, in file order. For each block it resolves the tval
     * with {@link TValue#fromName(String)} (which takes the display name {@code "ring"} or a
     * number, as C's {@code tval_find_idx} does, and also the constant's identifier written without
     * its {@code TV_} prefix, which is a port-side extra) and the glyph, hands the block's flavours to
     * {@link FlavourAssembler}, and then gives each {@code fixed:} flavour its sval now that the
     * tval is known. A random ({@code flavor:}) flavour is left at 0, C's {@code SV_UNKNOWN}.
     *
     * <p>The sval symbol of a {@code fixed:} flavour goes down one of two paths, following
     * {@code lookup_sval} in {@code obj-util.c}:
     * <ul>
     *   <li><b>Number.</b> If {@link ParseUtils#isTextNumber(String)} reads the symbol as a number,
     *       that number is the answer and no kind has to carry it. It follows C's rule: whitespace
     *       before the digits is skipped, one {@code +} is allowed, only spaces and tabs may follow
     *       the digits, and the value must be below {@code INT_MAX}. The figure is reduced modulo
     *       256, the {@code uint8_t} store. {@code +5} and {@code "5 "} are 5, {@code -0} is 0,
     *       {@code 300} is 44, {@code 256} is 0 and {@code 2147483646} is 254. The kind table is
     *       not consulted, as in C.</li>
     *   <li><b>Name.</b> Everything else goes to
     *       {@link ObjectRegistry#lookupObjectKind(TValue, String)}, which matches the kind's
     *       sval name without regard to case, within the block's own tval. A miss is 255. That
     *       takes in the text C answers -1 for without trying any name: a figure of
     *       {@code INT_MAX} or more, a minus on an ordinary figure other than 0 (which
     *       {@code strtoul} wraps past {@code INT_MAX}), and trailing text such as {@code 12abc}.
     *       None of it can match a real kind name, so the answer is 255 either way.</li>
     * </ul>
     *
     * <p>The flavours of a block come out newest-first inside its {@link FlavourKind}, as C's list
     * does; the blocks themselves stay in file order.
     *
     * <p>Where C differs, none of it reachable from {@code flavor.txt}. C's {@code parser_parse}
     * reads every field of a {@code kind:} line before {@code parse_flavor_kind} runs, so a line
     * with both a bad tval and a glyph of more than one character ({@code kind:bogus:xx}) fails in C
     * as {@code PARSE_ERROR_FIELD_TOO_LONG}; here the tval is checked first and the message names the
     * tval. Both end the load at the same line (accepted 261217, "Flavour" in
     * {@code docs/Accepted_Deviations.md}). Text after the glyph's colon is refused here and
     * ignored by C (accepted, "Flavour" in {@code docs/Accepted_Deviations.md}).
     *
     * <p>Because {@link ObjectRegistry} refuses a lookup while the kind table is empty, the object
     * kinds have to be loaded before a {@code fixed:} sval given as a name is resolved; that throws
     * {@link IllegalStateException}, where C's loop over an empty {@code k_info} would just
     * answer -1. A number never reaches the table, so it loads whether or not the kinds do.
     *
     * <p>Function assemble coded before 260915, updated on 261025 to follow {@code lookup_sval}
     * for literal numbers, commented in full on 261025, updated on 261217 to decide what is a
     * number with {@code ParseUtils.isTextNumber}, which removed the trailing-blank deviation, and
     * again on 261217 to stop looking a number up in the kind table; re-commented in full on 261217
     * to correct the tval forms {@code fromName} takes and to record the order of the tval and glyph
     * checks.
     *
     * @param records  the raw {@code kind:} blocks parsed from the file
     * @param filename the file being read, for the messages
     * @return the assembled flavour kinds
     * @throws DataFileParseException if a block's tval resolves to nothing or to {@code TV_NONE},
     *                                its glyph is not exactly one code point, or one of its
     *                                flavours has a bad index
     * @throws IllegalStateException  if the object kinds have not been loaded and a block has a
     *                                {@code fixed:} flavour whose sval is a name, not a number
     */
    @Override
    public List<FlavourKind> assemble(@NotNull List<FlavourKindParseRecord> records,
                                    String filename) {
        List<FlavourKind> flavourKinds = new ArrayList<>();

        for (FlavourKindParseRecord record : records) {
            int line = record.line();
            String tValString = record.tVal();
            // fromName takes the data-file name ("ring"), a number, or the constant's identifier
            // without its TV_ prefix (a port-side extra)
            TValue tVal = TValue.fromName(tValString);
            if (tVal == null || tVal == TValue.TV_NONE) {
                String msg = "Flavour Kind starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal TValue value: " + record.tVal();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            // C's char field: exactly one code point, kept whole as a wchar_t, and none or more
            // than one ends the load. Text after a colon on the kind: line reaches here as part
            // of the glyph and is refused, where C ignores it (accepted, "Flavour" in
            // docs/Accepted_Deviations.md).
            String glyph = record.glyph();
            IntStream glyphStream = glyph.codePoints();
            int [] glyphInts = glyphStream.toArray();
            if (glyphInts.length != 1) {
                String msg = "Flavour Kind starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal glyph value: " + record.glyph();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            
            List<Flavour> flavours = new FlavourAssembler().assemble(record.records(), filename);

            // Resolve the fixed: flavours' sval symbols now that the tval is known
            // (a random flavour keeps sVal 0 = SV_UNKNOWN). A symbol that names no
            // kind is not an error: the flavour is kept with 255, C's -1 in a uint8_t.
            for (Flavour flavour : flavours) {
                if (flavour.isFixed()) {
                    String svalString = flavour.getsValStr();
                    
                    int sValInt;
                    ObjectKind objectKind;
                    
                    sValInt = ParseUtils.isTextNumber(svalString);
                    
                    int finalSValue;
                    // -1 means C does not read the text as a number, so it is tried as a kind name
                    if (sValInt == -1) {
                        objectKind = ObjectRegistry.lookupObjectKind(tVal, svalString);
                        if (objectKind == null) {
                            finalSValue = 255;
                        } else {
                            finalSValue = objectKind.getsVal();
                            finalSValue = finalSValue % 256;
                        }
                    } else {
                        // wrap the integer modulo 256
                        finalSValue = sValInt % 256;
                    }
                    
                    flavour.setsVal(finalSValue);
                }
            }

            flavourKinds.add(new FlavourKind(tVal, glyphInts[0], flavours));
        }

        return flavourKinds;
    }
}
