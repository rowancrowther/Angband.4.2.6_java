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

package uk.co.jackoftradesltd.frontend.entries.enums;

import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;

/**
 * The built-in renderers used to draw UI status entries, one constant per row
 * of the C original's {@code list-ui-entry-renderers.h} table (compiled into
 * the {@code backends[]} array of {@code struct backend_info} in {@code
 * ui-entry-renderers.c}), plus a Java-only {@link #UI_ENTRY_RENDERER_NONE}
 * sentinel with no C row of its own. It stands in for the {@code NULL}
 * {@code backend} of a C {@code struct renderer_info} that has had no
 * {@code code:} line.
 *
 * <p>Each constant bundles a value {@link CombinerName combiner} with the
 * default colour string, label-colour string, symbol string, digit count and
 * sign mode for a renderer read from {@code ui_entry_renderer.txt}. In C,
 * {@code finish_parse_ui_entry_renderer} ({@code ui-entry-renderers.c}) uses
 * them for any field the file leaves unset, and pads a colour or symbol string
 * that is shorter than the default with the rest of the default
 * ({@code augment_colors}, {@code augment_symbols}).
 *
 * <p>The three strings are lookup tables, indexed by character position:
 * <ul>
 *   <li>the value colours hold two sets of equal length, one colour per state
 *       in each: the normal colours, then the alternates used for every other
 *       value drawn;</li>
 *   <li>the label colours hold one colour per state of the label, which has its
 *       own list of states;</li>
 *   <li>the symbols hold one symbol per value state in the compact and
 *       as-sign renderers. The two numeric renderers draw digits, so theirs
 *       hold only the unknown, not-present and zero symbols, then two that
 *       replace the digits of a positive or negative value too large to
 *       fit.</li>
 * </ul>
 * The states themselves are listed in the comments of
 * {@code ui_entry_renderer.txt}.
 *
 * <p>C's {@code backends[]} rows also carry the {@code renderer_##x} draw
 * function and the {@code valuewidth_##x} width function for each renderer;
 * those are not held here. The constant's name stands in for C's parallel
 * {@code backend_names[]} table, and its declaration order matches the C
 * row order. Every C row uses {@code NO_SIGN}, so every constant carries
 * {@link UIEntrySignEnum#UI_ENTRY_NO_SIGN}. The {@code combine:} directive is
 * not parsed, so {@link #getDefaultCombiner()} gives the combiner of every
 * renderer with a {@code code:}.
 *
 * <p>Class UIEntryRendererEnum coded before 260916, commented in full on 261230,
 * updated on 270102 for {@link #getDefaultCombiner()}.
 *
 * @author Rowan Crowther
 */
public enum UIEntryRendererEnum {
    /**
     * No built-in renderer: the code of a data-file renderer that has had no
     * {@code code:} line, where C leaves {@code backend} at {@code NULL}. It has
     * no C row, its tables are empty and none of its values are used as
     * defaults. {@code code:NONE} in the data file is refused.
     *
     * <p>Constant UI_ENTRY_RENDERER_NONE coded before 261230, commented in full on 261230.
     */
    UI_ENTRY_RENDERER_NONE(CombinerName.NONE, "", "", "", 0, UIEntrySignEnum.UI_ENTRY_NO_SIGN),
    /**
     * Draws each resistance as one symbol, with timed resistances as the
     * auxiliary values. There are 22 value states, so 22 symbols and 44 value
     * colours, and 13 label colours.
     *
     * <p>Constant UI_ENTRY_RENDERER_COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX coded before 261230,
     * commented in full on 261230.
     */
    UI_ENTRY_RENDERER_COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX(CombinerName.RESIST_0,
            "wwwwwwGGGrrGGGwGrGwwrwWWWWWWGGGrrGGGWGrGWWrW",
            "swBrgwBrwBwBr", "?..+-*!^.=.%%%~!=%~+=~", 0, UIEntrySignEnum.UI_ENTRY_NO_SIGN),
    /**
     * Draws each on/off flag as one symbol, with timed effects as the auxiliary
     * values. There are 5 value states (unknown, not present, off, on, timed
     * on), so 5 symbols and 10 value colours, and 4 label colours.
     *
     * <p>Constant UI_ENTRY_RENDERER_COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX coded before 261230,
     * commented in full on 261230.
     */
    UI_ENTRY_RENDERER_COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX(CombinerName.LOGICAL_OR, "wwwwGWWWWG", "swBw", "?..+!", 0, UIEntrySignEnum.UI_ENTRY_NO_SIGN),
    /**
     * Draws each flag as one symbol, where a flag may be off (zero), on
     * (positive) or cancel (negative), with timed effects as the auxiliary
     * values. There are 11 value states, so 11 symbols and 22 value colours, and
     * 7 label colours.
     *
     * <p>Constant UI_ENTRY_RENDERER_COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX coded before
     * 261230, commented in full on 261230.
     */
    UI_ENTRY_RENDERER_COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX(CombinerName.LOGICAL_OR_WITH_CANCEL, "wwwwwGwwGGwWWWWWGWWGGW", "swwwwBw", "?..+-!+-=.-", 0, UIEntrySignEnum.UI_ENTRY_NO_SIGN),
    /**
     * Draws each integer modifier as one symbol chosen by the signs of its
     * combined and auxiliary values, not as digits, with timed effects as the
     * auxiliary values. There are 11 value states, so 11 symbols and 22 value
     * colours, and 10 label colours.
     *
     * <p>Constant UI_ENTRY_RENDERER_NUMERIC_AS_SIGN_RENDERER_WITH_COMBINED_AUX coded before 261230,
     * commented in full on 261230.
     */
    UI_ENTRY_RENDERER_NUMERIC_AS_SIGN_RENDERER_WITH_COMBINED_AUX(CombinerName.ADD, "wwwGowGowGoWWWGoWGoWGo", "swwwBBBrrr", "?....+!+--=", 0, UIEntrySignEnum.UI_ENTRY_NO_SIGN),
    /**
     * Draws each value as a decimal integer, one digit wide by default, with
     * timed effects as the auxiliary values. There are 11 value states and so 22
     * value colours, and 10 label colours. The 7 symbols are unknown, not
     * present, three for zero (auxiliary value zero, positive, negative), then
     * the positive and negative overflow symbols.
     *
     * <p>Constant UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_COMBINED_AUX coded before 261230,
     * commented in full on 261230.
     */
    UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_COMBINED_AUX(CombinerName.ADD, "wwwboBbPrRowwwboBbPrRo", "swwwBBBrrr", "?0000+-", 1, UIEntrySignEnum.UI_ENTRY_NO_SIGN),
    /**
     * Draws each value as a decimal integer, one digit wide by default, with the
     * auxiliary values read as on/off flags, such as sustains. There are 8 value
     * states and so 16 value colours, and 7 label colours. The 6 symbols are
     * unknown, not present, two for zero (auxiliary flag off, on), then the
     * positive and negative overflow symbols.
     *
     * <p>Constant UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_BOOL_AUX coded before 261230,
     * commented in full on 261230.
     */
    UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_BOOL_AUX(CombinerName.ADD, "wdsgGgrRwdsgGgrR", "wwwwwww", "? .s*=", 1, UIEntrySignEnum.UI_ENTRY_NO_SIGN);

    /**
     * How multiple contributing values are merged before rendering.
     * Corresponds to C's {@code default_combiner_name} ({@code struct
     * backend_info}, {@code ui-entry-renderers.c}), resolved from its string
     * name to a {@link CombinerName} constant.
     *
     * <p>Field defaultCombiner coded before 260916, commented in full on 260916,
     * renamed from combiner on 261230.
     */
    private final CombinerName defaultCombiner;
    /**
     * Value colours, one colour code per character: a normal colour for each
     * state, then an alternate colour for each state in the same order.
     * Corresponds to C's {@code default_colors} ({@code struct backend_info},
     * {@code ui-entry-renderers.c}).
     *
     * <p>Field defaultColours coded before 260916, commented in full on 261230.
     */
    private final String defaultColours;
    /**
     * Per-state label colours, one colour code per character. Corresponds to
     * C's {@code default_labelcolors} ({@code struct backend_info}, {@code
     * ui-entry-renderers.c}).
     *
     * <p>A data-file string shorter than this one keeps what it gives and takes
     * the rest from here ({@code augment_colors}).
     *
     * <p>Field defaultLabelColours coded before 260916, commented in full on 261230.
     */
    private final String defaultLabelColours;
    /**
     * Display symbols, one symbol per character: one for each value state, except
     * in the two numeric renderers, whose layout is given on their constants.
     * Corresponds to C's {@code default_symbols} ({@code struct backend_info},
     * {@code ui-entry-renderers.c}).
     *
     * <p>Field defaultSymbols coded before 260916, commented in full on 261230.
     */
    private final String defaultSymbols;
    /**
     * Number of digits to use when rendering a numeric value. Corresponds to
     * C's {@code default_ndigit} ({@code struct backend_info}, {@code
     * ui-entry-renderers.c}).
     *
     * <p>{@code finish_parse_ui_entry_renderer} uses it only when the file gave
     * no {@code ndigit:} line. It is 1 for the two numeric renderers and 0 for
     * the others, which draw symbols.
     *
     * <p>Field defaultDigits coded before 260916, commented in full on 261230.
     */
    private final int defaultDigits;
    /**
     * The sign-display mode applied to this renderer's values. Corresponds
     * to C's {@code default_sign} ({@code struct backend_info}, {@code
     * ui-entry-renderers.c}).
     *
     * <p>Field defaultEntrySign coded before 260916, commented in full on 260916,
     * renamed from entry on 261230.
     */
    private final UIEntrySignEnum defaultEntrySign;

    /**
     * Build a renderer descriptor from its combiner, colour/symbol tables, digit
     * count and sign mode — the Java equivalent of one row's worth of fields
     * from C's {@code backends[]} table ({@code UI_ENTRY_RENDERER} macro
     * expansion over {@code list-ui-entry-renderers.h}, {@code
     * ui-entry-renderers.c}).
     *
     * <p>Function UIEntryRendererEnum coded before 260916, commented in full on 261230.
     *
     * @param defaultCombiner     value-combining strategy
     * @param defaultColours      value colour table, normal colours then alternates
     * @param defaultLabelColours per-state label colour table
     * @param defaultSymbols      symbol table
     * @param defaultDigits       digit count for numeric rendering
     * @param defaultEntrySign    sign-display mode
     */
    UIEntryRendererEnum(CombinerName defaultCombiner, String defaultColours, String defaultLabelColours, String defaultSymbols, int defaultDigits, UIEntrySignEnum defaultEntrySign) {
        this.defaultCombiner = defaultCombiner;
        this.defaultColours = defaultColours;
        this.defaultLabelColours = defaultLabelColours;
        this.defaultSymbols = defaultSymbols;
        this.defaultDigits = defaultDigits;
        this.defaultEntrySign = defaultEntrySign;
    }

    /**
     * Returns the default digit count used when rendering a numeric value.
     * Corresponds to C's {@code default_ndigit} ({@code struct
     * backend_info}, {@code ui-entry-renderers.c}).
     *
     * <p>C's {@code finish_parse_ui_entry_renderer} uses it when the file gave
     * no digit count. {@link #UI_ENTRY_RENDERER_NONE} returns 0, which is a
     * placeholder and not a default to apply.
     *
     * <p>Function getDefaultDigits coded before 260916, commented in full on 261230.
     *
     * @return the default number of digits for this UI Entry Renderer enum
     */
    @Contract(pure = true)
    @CheckReturnValue
    public int getDefaultDigits() {
        return defaultDigits;
    }

    /**
     * Returns the default sign-display mode applied by this renderer.
     * Corresponds to C's {@code default_sign} ({@code struct backend_info},
     * {@code ui-entry-renderers.c}), which C's {@code
     * finish_parse_ui_entry_renderer} uses in place of a sign still at
     * {@code UI_ENTRY_SIGN_DEFAULT}, the same pattern as the {@code ndigit}
     * default. Every C row, and so every constant, gives
     * {@link UIEntrySignEnum#UI_ENTRY_NO_SIGN}.
     *
     * <p>Function getDefaultEntrySign coded before 260916, commented in full on 261104,
     * renamed from getEntry on 261230.
     *
     * @return the default sign for this UI Entry Renderer enum
     */
    @Contract(pure = true)
    @CheckReturnValue
    public UIEntrySignEnum getDefaultEntrySign() {
        return defaultEntrySign;
    }

    /**
     * Returns the default value colour table, normal colours then alternates.
     * Corresponds to C's {@code default_colors} ({@code struct backend_info},
     * {@code ui-entry-renderers.c}).
     *
     * <p>Function getDefaultColours coded before 260916, commented in full on 261230.
     *
     * @return the default colours for UI Entry Renderers
     */
    @Contract(pure = true)
    @CheckReturnValue
    public String getDefaultColours() {
        return defaultColours;
    }

    /**
     * Returns the default per-state label colour table. Corresponds to C's
     * {@code default_labelcolors} ({@code struct backend_info}, {@code
     * ui-entry-renderers.c}).
     *
     * <p>C's {@code augment_colors} appends the tail of this table to a shorter
     * data-file string, and leaves a string at least as long unchanged.
     *
     * <p>Function getDefaultLabelColours coded before 260916, commented in full on 261230.
     *
     * @return the default label colours for UI Entry Renderers
     */
    @Contract(pure = true)
    @CheckReturnValue
    public String getDefaultLabelColours() {
        return defaultLabelColours;
    }

    /**
     * Returns the default display symbol table. Corresponds to C's
     * {@code default_symbols} ({@code struct backend_info}, {@code
     * ui-entry-renderers.c}).
     *
     * <p>Function getDefaultSymbols coded before 260916, commented in full on 261230.
     *
     * @return the default symbols for UI Entry Renderers
     */
    @Contract(pure = true)
    @CheckReturnValue
    public String getDefaultSymbols() {
        return defaultSymbols;
    }

    /**
     * Returns the default combiner, which merges a row's values into the one answer
     * that colours its label. Corresponds to C's {@code default_combiner_name}
     * ({@code struct backend_info}, {@code ui-entry-renderers.c}), which C's {@code
     * finish_parse_ui_entry_renderer} looks up for a renderer with no {@code
     * combine:} line. C's equipment comparison ({@code ui-equip-cmp.c}) also uses it,
     * to merge the player's values with those of the equipment.
     *
     * <p>This is not the combiner of a {@code ui_entry.txt} or {@code
     * ui_entry_base.txt} entry, which merges the values within one item or the
     * player.
     *
     * <p>{@link #UI_ENTRY_RENDERER_NONE} returns {@link CombinerName#NONE}, whose
     * {@link CombinerName#getCombiner()} is {@code null}. C does not draw a renderer
     * with no backend ({@code ui_entry_renderer_apply} returns at once), so a caller
     * should check for it before it combines.
     *
     * <p>Function getDefaultCombiner coded on 270102, commented in full on 270102.
     *
     * @return the default combiner for this UI Entry Renderer enum
     */
    @Contract(pure = true)
    @CheckReturnValue
    public CombinerName getDefaultCombiner() {
        return defaultCombiner;
    }
}