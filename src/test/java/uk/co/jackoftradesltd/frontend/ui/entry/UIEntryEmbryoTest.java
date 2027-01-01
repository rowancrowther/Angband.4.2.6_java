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

package uk.co.jackoftradesltd.frontend.ui.entry;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Unit tests for {@link UIEntryEmbryo}, the Java form of the {@code entry} and {@code categories}
 * fields of C's {@code struct embryonic_ui_entry} ({@code ui-entry.c}).
 *
 * <p>Class UIEntryEmbryoTest coded before 270101, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
class UIEntryEmbryoTest {

    /**
     * C's embryo points at the entry and the category array, and later lines of the record change
     * both through it. The embryo must therefore hand back the same objects it was given, not copies.
     *
     * <p>Function constructorKeepsTheEntryAndCategoryListItIsGiven coded on 270101, commented in full
     * on 270101.
     */
    @Test
    void constructorKeepsTheEntryAndCategoryListItIsGiven() {
        UIEntry entry = new UIEntry("t", null, ElementEnum.ELEM_NONE, StatElemType.NONE, null,
                CombinerName.NONE, new ArrayList<>(), 0, null, new Flag<>(ChannelEntryFlag.class),
                "desc", "", "", "");
        List<EmbryonicCategoryReference> categories = new ArrayList<>();

        UIEntryEmbryo embryo = new UIEntryEmbryo(entry, categories);

        assertSame(entry, embryo.getUiEntry());
        assertSame(categories, embryo.getCategories());
    }
}
