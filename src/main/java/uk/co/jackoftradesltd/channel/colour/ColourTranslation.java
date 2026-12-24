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

package uk.co.jackoftradesltd.channel.colour;

import org.jetbrains.annotations.Contract;

/**
 * The column of the colour translation table to read: the port of C's {@code ATTR_*} defines
 * ({@code z-color.h}). Translations support displays with a limited colour depth, and swap a
 * colour for an alternate, such as a lighter one under torchlight.
 *
 * <p>Each entry of C's {@code color_table} ({@code z-color.c}) holds one colour per constant
 * here, and {@code get_color()} in the same file does the lookup. Within {@code src/*.c} the
 * only caller of {@code get_color()} is the torch lighting in {@code ui-map.c}, which uses
 * {@link #ATTR_LIGHT} and {@link #ATTR_DARK}. C's {@code MAX_ATTR}, the number of columns,
 * has no constant here; it is {@code values().length}.
 *
 * <p>Class ColourTranslation coded before 261224, commented in full on 261224.
 */
public enum ColourTranslation {
    /**
     * Full colour: the colour is kept as it is. C's {@code get_color()} returns at once for this
     * translation, without reading the table.
     *
     * <p>Constant ATTR_FULL coded before 261224, commented in full on 261224.
     */
    ATTR_FULL (0),

    /**
     * Black and white: {@code color_table} sends Dark to Dark and every other listed colour to
     * White.
     *
     * <p>Constant ATTR_MONO coded before 261224, commented in full on 261224.
     */
    ATTR_MONO (1),

    /**
     * The 16 colours of standard VGA: the first 16 colours keep themselves, and each later listed
     * colour maps to one of those 16.
     *
     * <p>Constant ATTR_VGA coded before 261224, commented in full on 261224.
     */
    ATTR_VGA (2),

    /**
     * Colours to use if the character is "blind": every listed colour becomes black, a grey or
     * white.
     *
     * <p>Constant ATTR_BLIND coded before 261224, commented in full on 261224.
     */
    ATTR_BLIND (3),

    /**
     * The torchlit, generally lighter, variant of a colour. C's {@code grid_get_attr()}
     * ({@code ui-map.c}) applies this once to torch-affected terrain in a
     * {@code LIGHTING_TORCH} grid.
     *
     * <p>Constant ATTR_LIGHT coded before 261224, commented in full on 261224.
     */
    ATTR_LIGHT (4),

    /**
     * The darker variant of a colour, for terrain affected by torchlight. C's
     * {@code grid_get_attr()} ({@code ui-map.c}) applies this once to a {@code LIGHTING_LIT}
     * grid (permanently lit, but not in line of sight) and twice to a {@code LIGHTING_DARK} one.
     *
     * <p>Constant ATTR_DARK coded before 261224, commented in full on 261224.
     */
    ATTR_DARK (5),

    /**
     * Highlighting, for example of the text under the mouse.
     *
     * <p>Constant ATTR_HIGH coded before 261224, commented in full on 261224.
     */
    ATTR_HIGH (6),

    /**
     * Metallic colours, used in C's description to make metallic monsters shimmer.
     *
     * <p>Constant ATTR_METAL coded before 261224, commented in full on 261224.
     */
    ATTR_METAL (7),

    /**
     * A miscellaneous translation. C's comment on {@code ATTR_MISC} refers to
     * {@code misc_to_attr}, which appears nowhere in {@code src/*.c}.
     *
     * <p>Constant ATTR_MISC coded before 261224, commented in full on 261224.
     */
    ATTR_MISC (8);

    /**
     * The column of the translation table that this constant selects, equal to the value of the
     * matching C define.
     *
     * <p>Field value coded before 261224, commented in full on 261224.
     */
    private final int value;

    /**
     * Bind the constant to its column.
     *
     * <p>Constructor ColourTranslation coded before 261224, commented in full on 261224.
     *
     * @param value the translation-table column
     */
    @Contract(pure = true)
    ColourTranslation(int value) {
        this.value = value;
    }

    /**
     * The column this constant selects in the {@code ColourEnum} translation table.
     *
     * <p>Function getValue coded before 261224, commented in full on 261224.
     *
     * @return the translation-table column for this constant
     */
    @Contract(pure = true)
    public int getValue() {
        return value;
    }
}