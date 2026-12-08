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

package uk.co.jackoftradesltd.middle.effect;

import java.util.Arrays;
import java.util.Locale;

/**
 * The sub-type of an {@code EARTHQUAKE} effect: whether the quake is centred on the caster or on a
 * target the player chooses. It is the payload that {@link EffectSubTypeWrapper} carries for the
 * {@link EffectSubTypeEnum#EST_EARTHQUAKE} kind.
 *
 * <p>C has no enum for this. {@code effect_subtype} in {@code effects.c} turns the name on an
 * {@code effect:EARTHQUAKE:...} line into the int 0 ({@code NONE}) or 1 ({@code TARGETED}), and
 * {@code effect_handler_EARTHQUAKE} in {@code effect-handler-attack.c} reads that int as
 * {@code targeted = context->subtype ? true : false}, asking for a target only when it is
 * non-zero. The constants are declared in that order, so the ordinal of each one is the int C
 * stores.
 *
 * <p>Class Earthquake coded before 261207, commented in full on 261207.
 *
 * @author Rowan Crowther
 */
public enum Earthquake {
    /**
     * The quake is centred on the caster, with no target asked for. C's sub-type 0, written
     * {@code NONE} in the data files.
     *
     * <p>Constant QUAKE_NONE coded before 261207, commented in full on 261207.
     */
    QUAKE_NONE,
    /**
     * The quake is centred on a target grid the player chooses, so the handler asks for an aim
     * direction first. C's sub-type 1, written {@code TARGETED} in the data files.
     *
     * <p>Constant QUAKE_TARGETED coded before 261207, commented in full on 261207.
     */
    QUAKE_TARGETED;

    /**
     * Find the constant for a sub-type name from an {@code effect:EARTHQUAKE:...} line, ignoring
     * case and accepting the {@code QUAKE_} prefix as optional: {@code TARGETED},
     * {@code targeted} and {@code QUAKE_TARGETED} all give {@link #QUAKE_TARGETED}, and
     * {@code NONE}, {@code none} and {@code QUAKE_NONE} all give {@link #QUAKE_NONE}.
     *
     * <p>This stands in for the {@code EF_EARTHQUAKE} case of {@code effect_subtype} in
     * {@code effects.c}, which compares with {@code streq} against the bare names only, so C finds
     * neither the lower-case spelling nor the prefixed one. The case folding and the prefix are
     * accepted deviations (261207), shared with the {@code lookup} methods of {@code TimedEffect},
     * {@code GlyphType}, {@code Stats}, {@code EffectBaseType} and {@code EffectEnum}; the other
     * enum lookups differ (some match case exactly, some take no prefix). Any other name, including
     * the empty string, gives {@code null}, where C gives -1. A {@code null} name gives
     * {@code null}, where C would crash; most of the other lookups do the same, but
     * {@code TValue.lookup} throws.
     *
     * <p>Function lookup coded before 261207, commented in full on 261207.
     *
     * @param value the sub-type name as written in the data file, or {@code null}
     * @return the matching constant, or {@code null} if the name is not one of the two
     */
    public static Earthquake lookup(String value) {
        if (value == null) return null;
        
        // Locale.ROOT is deliberate: under a Turkish default locale toUpperCase turns "i" into
        // "İ" (capital I with a dot), so any constant name containing an I would stop matching.
        // Neither current name has one, so this is a guard for later constants.
        String name = value.toUpperCase(Locale.ROOT).startsWith("QUAKE_") ? value.toUpperCase(Locale.ROOT) 
                                                                          : "QUAKE_" + value.toUpperCase(Locale.ROOT);
        
        return Arrays.stream(values()).filter(q -> name.equals(q.name())).findFirst().orElse(null);
    }
}
