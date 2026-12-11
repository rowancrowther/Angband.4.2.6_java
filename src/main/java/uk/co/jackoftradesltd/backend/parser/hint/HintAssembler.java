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

package uk.co.jackoftradesltd.backend.parser.hint;

import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.middle.game.Hint;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link HintParseRecord}s from {@code hints.txt} into domain {@link Hint}s.
 *
 * <p>The simplest assembler in the suite: a hint needs no conversion or cross-reference resolution,
 * so this is a straight one-to-one copy of each record's text into a {@link Hint}. It has nothing to
 * check and never throws.
 *
 * <p>Class HintAssembler coded before 260915, updated on 261105 for the removal of the soft-error
 * path.
 *
 * @author Rowan Crowther
 */
public class HintAssembler implements Assembler<HintParseRecord, List<Hint>> {
    /**
     * Copy every parsed record straight into a {@link Hint}, keeping the order the records come
     * in. {@code HintGrammar} builds them in C's order, the reverse of the file's, so the hints
     * come out that way too.
     *
     * <p>Function assemble coded before 260915, commented in full on 260915, updated on 261211 for
     * C's reverse order.
     *
     * @param records the raw hint records, last line of the file first
     * @return the hints, one per record, in the same order as {@code records}
     */
    @Override
    public List<Hint> assemble(@NotNull List<HintParseRecord> records,
                                    String filename) {
        List<Hint> hints = new ArrayList<>();

        for (HintParseRecord record : records) {
            hints.add(new Hint(record.hint()));
        }

        return hints;
    }
}
