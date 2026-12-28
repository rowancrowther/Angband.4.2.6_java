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

package uk.co.jackoftradesltd.channel.uichannel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.utils.Combiner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Tests for {@link UIEntryValue}, the pair C returns through the {@code val} and {@code auxval}
 * out-parameters of {@code ui-entry.c}. Sentinel values are those of C's
 * {@code ui-entry-combiner.h}.
 */
class UIEntryValueTest {

    private static final int C_UNKNOWN = Integer.MAX_VALUE;
    private static final int C_NOT_PRESENT = Integer.MAX_VALUE - 1;
    private static final int C_RES_VUL = Integer.MAX_VALUE - 2;

    @Test
    @DisplayName("val and auxVal are held separately, in C's parameter order")
    void holdsBothHalvesInOrder() {
        UIEntryValue value = new UIEntryValue(3, -1);

        assertEquals(3, value.val());
        assertEquals(-1, value.auxVal());
        assertNotEquals(new UIEntryValue(-1, 3), value);
    }

    @Test
    @DisplayName("each sentinel matches ui-entry-combiner.h and is carried unchanged in either half")
    void carriesSentinelsUnchanged() {
        assertEquals(C_UNKNOWN, new UIEntryValue(Combiner.UI_ENTRY_UNKNOWN_VALUE, 0).val());
        assertEquals(C_NOT_PRESENT, new UIEntryValue(0, Combiner.UI_ENTRY_VALUE_NOT_PRESENT).auxVal());
        assertEquals(C_RES_VUL, new UIEntryValue(Combiner.UI_ENTRY_RESIST0_RES_VUL, 0).val());
    }

    @Test
    @DisplayName("a zero pair differs from a not-present pair")
    void zeroIsNotNotPresent() {
        assertNotEquals(new UIEntryValue(C_NOT_PRESENT, C_NOT_PRESENT), new UIEntryValue(0, 0));
    }
}
