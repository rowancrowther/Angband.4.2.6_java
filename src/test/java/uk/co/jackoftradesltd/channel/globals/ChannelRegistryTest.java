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

package uk.co.jackoftradesltd.channel.globals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pins the constants {@link ChannelRegistry} fixes for itself against C.
 *
 * <p>{@code GameWorldTest} checks all 200 entries of the energy table through {@code turnEnergy}, so
 * only the turning points are read directly here. {@code GameConstantsInitTablesTest} checks that
 * {@code GameConstants.init(Core)} hands over the level cap.
 *
 * <p>Class ChannelRegistryTest coded on 261224, commented in full on 261224.
 *
 * @author Rowan Crowther
 */
class ChannelRegistryTest {

    /**
     * C's {@code list-stats.h} lists five stats (STR, INT, WIS, DEX, CON) numbered from 0, and
     * {@code STAT_MAX} follows them in the enum in {@code player.h}, so it is 5.
     *
     * <p>Method statMaxIsFive coded on 261224, commented in full on 261224.
     */
    @Test
    @DisplayName("STAT_MAX is five, the length of C's stat list")
    void statMaxIsFive() {
        assertEquals(5, ChannelRegistry.STAT_MAX);
    }

    /**
     * Reads the ends of C's {@code extract_energy} ({@code game-world.c}) and the places where its
     * gain changes: the last speed gaining 1, the first gaining 2, the step up to normal speed and
     * ten points faster than normal.
     *
     * <p>Method extractEnergyAtTheTurningPoints coded on 261224, commented in full on 261224.
     */
    @Test
    @DisplayName("extractEnergy answers C's table at its ends and turning points")
    void extractEnergyAtTheTurningPoints() {
        assertEquals(1, ChannelRegistry.extractEnergy(0));
        assertEquals(1, ChannelRegistry.extractEnergy(69));
        assertEquals(2, ChannelRegistry.extractEnergy(70));
        assertEquals(9, ChannelRegistry.extractEnergy(109));
        assertEquals(10, ChannelRegistry.extractEnergy(110));
        assertEquals(20, ChannelRegistry.extractEnergy(120));
        assertEquals(49, ChannelRegistry.extractEnergy(199));
    }

    /**
     * C's table has 200 entries and no bounds check, so a speed of -1 or 200 reads outside it. The
     * port throws instead.
     *
     * <p>Method extractEnergyOutsideTheTableThrows coded on 261224, commented in full on 261224.
     */
    @Test
    @DisplayName("extractEnergy throws for a speed outside 0 to 199")
    void extractEnergyOutsideTheTableThrows() {
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> ChannelRegistry.extractEnergy(-1));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> ChannelRegistry.extractEnergy(200));
    }

    /**
     * The level cap is stored as given, C's {@code PY_MAX_LEVEL} of 50 included, with no clamping.
     * The earlier value is put back, because other tests share the static.
     *
     * <p>Method levelCapIsStoredAsGiven coded on 261224, commented in full on 261224.
     */
    @Test
    @DisplayName("setPYMaxLevel stores the value unchanged")
    void levelCapIsStoredAsGiven() {
        int saved = ChannelRegistry.getPYMaxLevel();
        try {
            ChannelRegistry.setPYMaxLevel(50);
            assertEquals(50, ChannelRegistry.getPYMaxLevel());
            ChannelRegistry.setPYMaxLevel(-1);
            assertEquals(-1, ChannelRegistry.getPYMaxLevel());
        } finally {
            ChannelRegistry.setPYMaxLevel(saved);
        }
    }
}
