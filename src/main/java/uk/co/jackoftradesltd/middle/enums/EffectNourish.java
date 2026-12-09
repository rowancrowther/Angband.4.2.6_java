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
 * How a "nourish" (food) effect changes the player's food level: increase by, decrease by, set to,
 * or increase up to a value. It is the sub-type of the {@code NOURISH} effect, which a data file
 * writes as {@code effect:NOURISH:INC_BY} and the like.
 *
 * <p>In C the mode is a plain int. {@code effect_subtype} in {@code effects.c} turns the name into
 * 0 ({@code INC_BY}), 1 ({@code DEC_BY}), 2 ({@code SET_TO}) or 3 ({@code INC_TO}), and
 * {@code effect_handler_NOURISH} in {@code effect-handler-general.c} acts on that number, scaling
 * the amount by {@code z_info->food_value}. This enum holds only the mode; the handler is not part
 * of it. The constants run in C's order behind a leading {@link #EN_NONE} sentinel, so a constant's
 * {@code ordinal()} is C's number plus one.
 *
 * <p>Class EffectNourish coded before 261209, commented in full on 261209.
 *
 * @author Rowan Crowther
 */
public enum EffectNourish {
    /**
     * Java sentinel meaning "no nourish mode"; the C original has no such mode. C's modes are
     * {@code INC_BY} 0, {@code DEC_BY} 1, {@code SET_TO} 2 and {@code INC_TO} 3 ({@code effect_subtype}
     * in {@code effects.c}), and the {@code NOURISH} handler in {@code effect-handler-general.c} does
     * nothing and returns false for any other value. Because this constant comes first, a constant's
     * {@code ordinal()} is C's index plus one, so code that needs C's number must subtract one.
     *
     * <p>Constant EN_NONE coded before 261209, commented in full on 261209.
     *
     * @author Rowan Crowther
     */
    EN_NONE,
    /**
     * Increase food by a given amount. C's {@code INC_BY}, subtype 0: the handler calls
     * {@code player_inc_timed} on {@code TMD_FOOD} with the amount, clamped to at least zero.
     *
     * <p>Constant EN_INC_BY coded before 261209, commented in full on 261209.
     *
     * @author Rowan Crowther
     */
    EN_INC_BY,
    /**
     * Decrease food by a given amount. C's {@code DEC_BY}, subtype 1: the handler calls
     * {@code player_dec_timed} on {@code TMD_FOOD} with the amount, clamped to at least zero.
     *
     * <p>Constant EN_DEC_BY coded before 261209, commented in full on 261209.
     *
     * @author Rowan Crowther
     */
    EN_DEC_BY,
    /**
     * Set food to a given value. C's {@code SET_TO}, subtype 2: the handler sets {@code TMD_FOOD}
     * to the amount (at least zero), and first prints "You vomit!" if the player's food was already
     * above it.
     *
     * <p>Constant EN_SET_TO coded before 261209, commented in full on 261209.
     *
     * @author Rowan Crowther
     */
    EN_SET_TO,
    /**
     * Increase food up to a given value, and only if the player's food is below it. C's
     * {@code INC_TO}, subtype 3: the handler sets {@code TMD_FOOD} to the amount plus one, so the
     * result is one past the value named, and does nothing when the player's food is already at or
     * above the amount.
     *
     * <p>Constant EN_INC_TO coded before 261209, commented in full on 261209.
     *
     * @author Rowan Crowther
     */
    EN_INC_TO;

    /**
     * Finds a nourish mode by name. The {@code EF_NOURISH} case of {@code effect_subtype}
     * ({@code effects.c}) compares the token with {@code streq} against the bare, upper-case names
     * {@code INC_BY}, {@code DEC_BY}, {@code SET_TO} and {@code INC_TO}, and finds nothing for any
     * other spelling.
     *
     * <p>This method is more lenient. It upper-cases the name, adds {@code EN_} when it is missing,
     * and then looks for the constant, so {@code inc_by}, {@code Inc_By} and {@code EN_INC_BY} all
     * find {@link #EN_INC_BY} (accepted deviation, "Enum lookups" in {@code docs/Accepted_Deviations.md}).
     * {@code NONE} finds {@link #EN_NONE}, which C has no name for (accepted sentinel decision, 261206).
     * There is no {@code EN_MAX} constant, so {@code MAX}, the empty string and any unknown name give
     * {@code null}. A {@code null} name gives {@code null}, where C would crash. The only caller,
     * {@code Effect2Assembler.buildNourish}, turns a {@code null} result into a data file error.
     *
     * <p>Function lookup coded before 261209, commented in full on 261209.
     *
     * @param value the name as written, with or without the {@code EN_} prefix; may be {@code null}
     * @return the matching constant, or {@code null} if none matches
     */
    public static EffectNourish lookup(String value) {
        if (value == null) return null;
        
        value = value.toUpperCase(Locale.ROOT);
        if (!value.startsWith("EN_")) {
            value = "EN_" + value;
        }
        
        String search = value;
        
        return Arrays.stream(EffectNourish.values()).filter(e -> search.equals(e.name()))
                .findFirst().orElse(null);
    }
}
