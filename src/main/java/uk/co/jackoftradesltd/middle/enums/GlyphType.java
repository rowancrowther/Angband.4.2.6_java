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
 * The possible types of Glyph in the game
 */
public enum GlyphType {
    /**
     * No glyph
     */
    GLYPH_NONE,

    /**
     * A warding glyph
     */
    GLYPH_WARDING,

    /**
     * A decoy glyph
     */
    GLYPH_DECOY;

    public static GlyphType lookup(String value) {
        if (value == null) return null;
        
        value = value.toUpperCase(Locale.ROOT);
        if (!value.startsWith("GLYPH_"))
            value = "GLYPH_" + value;
        
        String search = value;
        
        return Arrays.stream(values()).filter(g -> search.equals(g.name())).findFirst().orElse(null);
    }
}
