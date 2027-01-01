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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.ui.entrybase.assembler;

import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.frontend.ui.entrybase.antlr4.uientrybase.UIEntryBaseGrammar;

import java.util.List;

/**
 * Shallowly immutable carrier for one raw {@code ui_entry_base.txt} template
 * record, as produced by {@link UIEntryBaseGrammar}'s {@code entryBase} rule. The
 * names and the description are still text from the data file: no enum
 * resolution or renderer look-up has happened yet. That second stage is
 * {@link UIEntryBaseAssembler}'s job, which makes a {@code TEMPLATE_ONLY}
 * {@link uk.co.jackoftradesltd.frontend.entries.UIEntry} from each new name. A
 * record whose name has come up before edits the earlier entry instead, as in C.
 * Keeping the names as plain strings lets the grammar stay ignorant of the domain.
 * <p>
 * C has no such record. Each directive has a {@code parse_entry_*} handler in
 * {@code ui-entry.c} that checks its line and applies it to the
 * {@code struct embryonic_ui_entry} in hand as soon as the line is read. Here the
 * whole block is gathered first and checked afterwards, and only one line number is
 * kept, so an error names the record's {@code name:} line where C names the line at
 * fault. That is parked, in {@code docs/Parked.md}, with the narrower shape of record
 * the grammar takes.
 *
 * <p>Record UIEntryBaseParseRecord coded before 270101, commented in full on 270101.
 *
 * @param name       the {@code name:} value; the symbolic key by which a
 *                   {@code template:} line in {@code ui_entry.txt} pulls this
 *                   template in. C: {@code parse_entry_name}
 * @param renderer   the {@code renderer:} value; must name a renderer defined
 *                   in {@code ui_entry_renderer.txt}. C:
 *                   {@code parse_entry_renderer}
 * @param combine    the {@code combine:} value; the raw name of a
 *                   {@link CombinerName}
 *                   describing how values from multiple sources are merged. C:
 *                   {@code parse_entry_combine}
 * @param flags      the {@code flags:} value: exactly one flag name, as written in
 *                   the file, without the {@code ENTRY_FLAG_} prefix. C's
 *                   {@code parse_entry_flags} takes any number of names, or none
 * @param desc       the text of every {@code desc:} line for this record, joined
 *                   by the grammar with nothing between them. C's
 *                   {@code parse_entry_desc} reads the line and throws the text
 *                   away
 * @param categories the {@code category:} values in file order (at least one);
 *                   the UI categories this template belongs to. A name written
 *                   twice appears twice here, where C's
 *                   {@code parse_entry_category} adds it once;
 *                   {@link UIEntryBaseAssembler} drops the repeat. The list is the
 *                   grammar's own and is not copied
 * @param lineNumber the 1-based number of this record's {@code name:} line in
 *                   {@code ui_entry_base.txt}, used for error messages
 * @author Rowan Crowther
 */
public record UIEntryBaseParseRecord(
        String name, String renderer, String combine,
        String flags, String desc, List<String> categories,
        int lineNumber) {
}
