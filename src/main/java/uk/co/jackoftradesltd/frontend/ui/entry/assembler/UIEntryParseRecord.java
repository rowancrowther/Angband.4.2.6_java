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

package uk.co.jackoftradesltd.frontend.ui.entry.assembler;

import java.util.List;

/**
 * Shallowly immutable data-transfer object for a single {@code name:} block of
 * {@code lib/gamedata/ui_entry.txt}, produced by the {@code UIEntryGrammar}
 * parser and consumed by {@link UIEntryAssembler}.
 * <p>
 * Every field but {@code line} is a <em>raw</em> string (or list of strings)
 * holding the text as it was written: the grammar deliberately performs no enum
 * resolution and no registry look-ups, and an absent line is left empty rather
 * than given a value. All the domain interpretation - resolving the
 * renderer/combiner/flag/parameter names, defaulting the optional fields and
 * pulling in the template - is deferred to the assembler. Keeping the parse
 * output as a flat, dependency-free DTO is what lets the grammar be tested in
 * isolation from the game's globals.
 * <p>
 * Optional single-valued fields default to the empty string (never
 * {@code null}) when their directive line is absent; the three list-valued
 * fields default to an empty list. The lists are the grammar's own and are not
 * copied.
 * <p>
 * In a file that parses cleanly, {@code name} and {@code line} are always
 * populated. After a syntax error a field can be {@code null}: {@code name:FOO}
 * still makes a record, with no name. {@code GrammarDriver} throws before such a
 * record can reach the assembler.
 * <p>
 * The record does not keep the order its lines were written in, beyond the two
 * category lists. The grammar takes the lines in one fixed order, where C takes
 * them in any: parked, see {@code docs/Parked.md}.
 * <p>
 * C has no such record. Each directive registered in {@code ui-entry.c}, function
 * {@code init_parse_ui_entry()}, has a {@code parse_entry_*} handler that checks its
 * line and applies it to the {@code struct embryonic_ui_entry} in hand as soon as the
 * line is read. Here the whole block is gathered first and checked afterwards, which
 * shows in two places, both parked in {@code docs/Parked.md}: an earlier
 * {@code priority:} line is never checked, and an error names the {@code name:} line
 * rather than the line at fault.
 *
 * <p>Record UIEntryParseRecord coded before 270101, commented in full on 270101.
 *
 * @param name      the entry's symbolic name (e.g. {@code resist_ui_compact_0});
 *                  used to link the entry from {@code bindui} fields and
 *                  {@code template:} lines. A &lt;TAG&gt; written after the name
 *                  is kept as part of it (e.g.
 *                  {@code resist_ui_compact_0<ACID>}), because the assembler
 *                  finds the entry to edit by its whole name, as C does.
 * @param template  the name of the entry supplying default values for this
 *                  entry's unset fields: one from {@code ui_entry_base.txt}, or
 *                  one defined earlier in {@code ui_entry.txt}. {@code ""} if the
 *                  entry declares no {@code template:} line.
 * @param label     the label shown for the element, or {@code ""} if unset.
 * @param label5    a 5-character abbreviated-label override, or {@code ""} if
 *                  unset. Not cut here; the assembler cuts it to 5 characters.
 * @param label2    a 2-character abbreviated-label override, or {@code ""} if
 *                  unset. Not cut here; the assembler cuts it to 2 characters.
 * @param categoriesBeforePriority the category names from the grammar's first
 *                  {@code category:} slot, the one before {@code parameter:}/
 *                  {@code renderer:}/{@code combine:}/{@code priority:} - i.e.
 *                  categories written with no priority yet in force for this
 *                  record; empty when the record has none there.
 * @param parameter the text of the {@code parameter:} line, which makes this a
 *                  <em>generic</em> entry: {@code element} or {@code stat}, for
 *                  one entry per element or per stat. {@code ""} when there is no
 *                  such line. A {@code <TAG>} in the name is never put here, so a
 *                  <em>specialized</em> entry such as
 *                  {@code resist_ui_compact_0<ACID>} has {@code ""}.
 * @param renderer  the {@code ui_entry_renderer.txt} renderer name, or
 *                  {@code ""} if unset.
 * @param combine   the combiner name (e.g. {@code ADD}, {@code RESIST_0}) used
 *                  to fold values from multiple sources, or {@code ""} if unset.
 * @param priority  the raw priority text - {@code index}, {@code negative_index}
 *                  or a decimal integer - or {@code ""} if unset. Left
 *                  unvalidated here; the assembler decides its meaning. Of
 *                  several {@code priority:} lines in a row, only the last is
 *                  kept. In C the last one wins too, but
 *                  {@code parse_entry_priority()} checks every line, so
 *                  {@code priority:abc} then {@code priority:5} stops the load in
 *                  C and loads as 5 here.
 * @param categoriesAfterPriority the category names from the grammar's second
 *                  {@code category:} slot, the one after {@code parameter:}/
 *                  {@code renderer:}/{@code combine:}/{@code priority:}. A
 *                  category lands here if any of those lines came before it, so a
 *                  non-empty list does not mean the record has a
 *                  {@code priority:} line; empty when the record has none there.
 * @param flags     the entry-flag names from a {@code flags:} line, in order,
 *                  split on any run of spaces and {@code |}. The file writes them
 *                  without the {@code ENTRY_FLAG_} prefix. Empty when the entry
 *                  has no {@code flags:} line, or one that names no flag.
 * @param desc      the description text, concatenated from any repeated
 *                  {@code desc:} continuation lines, or {@code ""} if unset. C
 *                  reads the line and throws the text away.
 * @param line      the 1-based source line of the {@code name:} line that opened
 *                  this record, used to anchor assembler error messages. It is the
 *                  only line number kept, so a fault in any other line of the
 *                  record is reported against this one, where C names the line at
 *                  fault.
 * @author Rowan Crowther
 */
public record UIEntryParseRecord(String name, String template, String label, String label5, String label2,
                                 List<String> categoriesBeforePriority, String parameter, String renderer,
                                 String combine, String priority, List<String> categoriesAfterPriority,
                                 List<String> flags, String desc, int line) {
}
