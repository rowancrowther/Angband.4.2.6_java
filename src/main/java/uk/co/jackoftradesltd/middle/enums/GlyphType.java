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

package uk.co.jackoftradesltd.middle.enums;

import java.util.Arrays;
import java.util.Locale;

/**
 * The kinds of glyph the {@code GLYPH} effect can inscribe: none, a warding glyph and a decoy. A data
 * file writes the kind as the sub-type of the effect, {@code effect:GLYPH:WARDING} or
 * {@code effect:GLYPH:DECOY}.
 *
 * <p>In C these are an anonymous {@code enum} in {@code trap.h}: {@code GLYPH_NONE} is 0,
 * {@code GLYPH_WARDING} 1 and {@code GLYPH_DECOY} 2. {@code effect_subtype} in {@code effects.c}
 * turns the names {@code WARDING} and {@code DECOY} into those numbers, and
 * {@code effect_handler_GLYPH} in {@code effect-handler-general.c} hands the number to
 * {@code square_add_glyph} in {@code cave-square.c}, which lays the {@code glyph of warding} trap or
 * the {@code decoy} trap. Any other number, {@code GLYPH_NONE} included, lays nothing and prints a
 * bug message. This enum holds only the kind; none of that handling is part of it.
 *
 * <p>The constants run in C's order with nothing in front of {@link #GLYPH_NONE}, so a constant's
 * {@code ordinal()} is C's number. {@code Effect2Assembler.buildNumericGlyphType} and
 * {@code EffectAssembler.buildGlyph} depend on that: they read the number in {@code effect:GLYPH:1}
 * as an index into {@code values()}. Reordering the constants, or putting a sentinel in front, would
 * change what a number means with no compile error.
 *
 * <p>Class GlyphType coded before 261209, commented in full on 261209.
 */
public enum GlyphType {
    // Keep this order, with nothing in front of GLYPH_NONE: ordinal() is C's glyph number (trap.h), and
    // Effect2Assembler.buildNumericGlyphType and EffectAssembler.buildGlyph read the n in effect:GLYPH:n
    // as an index into values(). See the class Javadoc.

    /**
     * No glyph
     *
     * <p>Constant GLYPH_NONE coded before 261209.
     */
    GLYPH_NONE,

    /**
     * A warding glyph
     *
     * <p>Constant GLYPH_WARDING coded before 261209.
     */
    GLYPH_WARDING,

    /**
     * A decoy glyph
     *
     * <p>Constant GLYPH_DECOY coded before 261209.
     */
    GLYPH_DECOY;

    /**
     * Finds a glyph type by name. The {@code EF_GLYPH} case of {@code effect_subtype}
     * ({@code effects.c}) compares the token with {@code streq} against the bare, upper-case names
     * {@code WARDING} and {@code DECOY}, and gives -1 for any other spelling, which
     * {@code grab_effect_data} ({@code init.c}) turns into a data file error.
     *
     * <p>This method is more lenient. It upper-cases the name, adds {@code GLYPH_} when it is missing,
     * and then looks for the constant, so {@code warding}, {@code Warding} and {@code GLYPH_WARDING}
     * all find {@link #GLYPH_WARDING} (accepted deviation, "Enum lookups" in
     * {@code docs/Accepted_Deviations.md}). {@code NONE} and {@code GLYPH_NONE} find
     * {@link #GLYPH_NONE}, which C has no name for (accepted sentinel decision, 261206). There is no
     * {@code GLYPH_MAX} constant, so {@code MAX}, the empty string and any unknown name give
     * {@code null}. A {@code null} name gives {@code null}, where C's {@code effect_subtype} would
     * crash on it.
     *
     * <p>The only caller, {@code Effect2Assembler.buildGlyphType}, reads a token of digits itself as
     * C's number, so it never passes one here, and turns a {@code null} result into a data file
     * error.
     *
     * <p>Function lookup coded before 261209, commented in full on 261209.
     *
     * @param value the name as written, with or without the {@code GLYPH_} prefix; may be {@code null}
     * @return the matching constant, or {@code null} if none matches
     */
    public static GlyphType lookup(String value) {
        if (value == null) return null;
        
        // Locale.ROOT, not the default locale: under a Turkish locale the i in "warding" upper-cases to a
        // dotted capital I (U+0130) instead of I, and the lookup would find nothing.
        value = value.toUpperCase(Locale.ROOT);
        if (!value.startsWith("GLYPH_"))
            value = "GLYPH_" + value;
        
        String search = value;
        
        return Arrays.stream(values()).filter(g -> search.equals(g.name())).findFirst().orElse(null);
    }
}
