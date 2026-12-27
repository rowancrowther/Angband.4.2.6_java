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

package uk.co.jackoftradesltd.channel.messages.data;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Tests {@link PlayerCharSheetView} itself: the record carries the values {@code ui-player.c} reads
 * from {@code player} while drawing the character sheet, and does no arithmetic of its own. The
 * setters that rebuild it are covered by {@link PlayerEventStatusUpdateTest}.
 */
class PlayerCharSheetViewTest {

    private final int[] raceBonuses = {1, -2, -3, 2, 3};
    private final int[] classBonuses = {3, -3, -1, 1, 2};
    private final int[] equipBonuses = {0, 1, 0, -1, 4};
    private final int[] statTop = {18 + 100, 17, 16, 18 + 10, 15};
    private final int[] statUse = {18 + 50, 3, 9, 18, 12};
    private final long[] expToLevel = {10L, 25L, 45L, 5_000_000L};

    private PlayerCharSheetView view() {
        return new PlayerCharSheetView(12, true,
                raceBonuses, classBonuses, equipBonuses, statTop, statUse,
                101, 102, expToLevel, 103, 104, 105, 106,
                107, 108, 109, 110, 111, 112, 113, 114,
                115, 116, 117, 118, 119, 120, 121, 122,
                123, 124, 125, true);
    }

    @Test
    @DisplayName("each accessor returns the value given in its own position")
    void componentsAreNotCrossed() {
        PlayerCharSheetView view = view();

        assertEquals(12, view.bodyCount());
        assertEquals(true, view.playerIsPlaying());
        assertEquals(101, view.totalWeight());
        assertEquals(102, view.weightLimit());
        assertEquals(103, view.expFactor());
        assertEquals(104, view.height());
        assertEquals(105, view.weight());
        assertEquals(106, view.age());
        assertEquals(107, view.toA());
        assertEquals(108, view.meleeToD());
        assertEquals(109, view.meleeToH());
        assertEquals(110, view.rangedToD());
        assertEquals(111, view.rangedToH());
        assertEquals(112, view.meleeSkill());
        assertEquals(113, view.shootSkill());
        assertEquals(114, view.meleeDice());
        assertEquals(115, view.meleeSides());
        assertEquals(116, view.numBlows());
        assertEquals(117, view.numShots());
        assertEquals(118, view.saveSkill());
        assertEquals(119, view.stealthSkill());
        assertEquals(120, view.disarmPhysSkill());
        assertEquals(121, view.disarmMagicSkill());
        assertEquals(122, view.deviceSkill());
        assertEquals(123, view.searchSkill());
        assertEquals(124, view.infra());
        assertEquals(125, view.calcSpeed());
        assertEquals(true, view.optionEffectiveSpeed());
    }

    @Test
    @DisplayName("the six arrays are held as given, not copied")
    void arraysAreSharedWithTheCaller() {
        PlayerCharSheetView view = view();

        assertSame(raceBonuses, view.playerRaceStatBonuses());
        assertSame(classBonuses, view.playerClassStatBonuses());
        assertSame(equipBonuses, view.playerEquipStatBonuses());
        assertSame(statTop, view.playerStatTop());
        assertSame(statUse, view.playerStatUse());
        assertSame(expToLevel, view.expToLevel());
    }
}
