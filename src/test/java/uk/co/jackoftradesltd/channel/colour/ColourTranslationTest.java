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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins {@link ColourTranslation} to the {@code ATTR_*} defines of C's {@code z-color.h}.
 * The value of each constant is pinned in {@link ColourEnumTest}; these cover the set as a whole.
 */
class ColourTranslationTest {

    @Test
    @DisplayName("the constants are C's ATTR_* defines, in order, with nothing added")
    void constantsMatchTheCDefines() {
        List<String> names = Arrays.stream(ColourTranslation.values()).map(Enum::name).toList();

        assertEquals(List.of("ATTR_FULL", "ATTR_MONO", "ATTR_VGA", "ATTR_BLIND", "ATTR_LIGHT",
                "ATTR_DARK", "ATTR_HIGH", "ATTR_METAL", "ATTR_MISC"), names);
    }

    @Test
    @DisplayName("there are MAX_ATTR (9) translations")
    void countIsMaxAttr() {
        assertEquals(9, ColourTranslation.values().length);
    }

    @Test
    @DisplayName("each value is its own column, running 0 to 8 without a gap")
    void valuesRunWithoutGaps() {
        for (ColourTranslation translation : ColourTranslation.values()) {
            assertEquals(translation.ordinal(), translation.getValue(), translation.name());
        }
    }
}
