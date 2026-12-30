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

package uk.co.jackoftradesltd.frontend.entries.enums;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins {@link UIEntrySignEnum} to the sign enum in C's {@code ui-entry-renderers.c}.
 * Parsing of the {@code sign:} line is covered by the renderer reader and assembler
 * tests.
 */
class UIEntrySignEnumTest {

    @Test
    void constantsMatchTheCEnumInOrder() {
        assertEquals(List.of("UI_ENTRY_NO_SIGN", "UI_ENTRY_ALWAYS_SIGN",
                        "UI_ENTRY_NEGATIVE_SIGN", "UI_ENTRY_SIGN_DEFAULT"),
                Arrays.stream(UIEntrySignEnum.values()).map(Enum::name).toList());
    }
}
