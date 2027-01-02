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

package uk.co.jackoftradesltd.frontend.ui.entryrenderer.assembler;

/**
 * Immutable carrier for one raw {@code name:} block of
 * {@code lib/gamedata/ui_entry_renderer.txt}, built by the {@code uiEntry} rule of
 * {@code UIEntryRendererGrammar.g4} and consumed by {@link UIEntryRendererAssembler}.
 *
 * <p>It is the boundary between the grammar and the assembler. Every component but
 * {@code lineNumber} is text as the file gives it: the grammar resolves no enum, checks
 * no range and fills in no default. {@link UIEntryRendererAssembler} does all of that, and
 * makes a {@link uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer} from each new
 * name. A repeated name gives a second record, which the assembler merges into the first.
 * Keeping the values as text lets the grammar stay ignorant of the domain.
 *
 * <p>An optional line that is missing is {@code ""}, never {@code null}. In a file that
 * parses cleanly {@code name} and {@code code} are always present. After a syntax error a
 * component can be {@code null}, but
 * {@link uk.co.jackoftradesltd.channel.parser.GrammarDriver} throws before such a record
 * reaches the assembler.
 *
 * <p>C has no such record. In {@code ui-entry-renderers.c} each directive has a
 * {@code parse_renderer_*} callback that checks its line and writes it straight into a
 * {@code struct renderer_info}. Here the whole block is gathered first and checked
 * afterwards. Three of C's directives, {@code combine:}, {@code units:} and
 * {@code combined-renderer:}, have no component here. Each component also holds one value only:
 * in C a directive written twice in a block is accepted and the later line wins, where rule
 * {@code uiEntry} takes each directive once at most and stops the load. Both are parked in
 * {@code docs/Parked.md}, with the fixed order of the lines, the required {@code code:}
 * and the single line number.
 *
 * <p>Record UIEntryRendererParseRecord coded before 270102, updated on 270102 when
 * {@code lineNumber} went from {@code String} to {@code int}, commented in full on 270102.
 *
 * @param lineNumber   the 1-based number of this block's {@code name:} line, used in error
 *                     messages. It is the only line number kept, so a fault in a later line
 *                     is reported against this one, where C names the line at fault
 * @param name         the {@code name:} value, by which a {@code renderer:} line in
 *                     {@code ui_entry.txt} or {@code ui_entry_base.txt} picks this renderer.
 *                     C: {@code parse_renderer_name}
 * @param code         the {@code code:} value, naming the backend that does the drawing: a
 *                     {@link uk.co.jackoftradesltd.frontend.entries.enums.UIEntryRendererEnum}
 *                     constant without its {@code UI_ENTRY_RENDERER_} prefix. The assembler
 *                     refuses {@code NONE}, which is not a backend in C. C:
 *                     {@code parse_renderer_code}
 * @param colours      the {@code colors:} value, one letter for each colour of the palette
 *                     used for the value, or {@code ""} if unset. Neither padded nor cut
 *                     here. C: {@code parse_renderer_colors}
 * @param labelColours the {@code labelcolors:} value, the same for the label, or {@code ""}
 *                     if unset. C: {@code parse_renderer_labelcolors}
 * @param symbols      the {@code symbols:} value, the palette of symbols for a backend that
 *                     draws values as symbols, or {@code ""} if unset. Neither padded nor cut
 *                     here. C: {@code parse_renderer_symbols}
 * @param nDigits      the {@code ndigit:} value, the number of digits to show for a numeric
 *                     value, or {@code ""} if unset. The assembler refuses anything below 1.
 *                     C: {@code parse_renderer_ndigit}
 * @param sign         the {@code sign:} value, which says when a sign is shown with a numeric
 *                     value: {@code NO_SIGN}, {@code ALWAYS_SIGN} or {@code NEGATIVE_SIGN}, or
 *                     {@code ""} if unset. The assembler refuses anything else. C:
 *                     {@code parse_renderer_sign}
 * @author Rowan Crowther
 */
public record UIEntryRendererParseRecord(int lineNumber, String name, String code,
                                         String colours, String labelColours, String symbols,
                                         String nDigits, String sign) {
}