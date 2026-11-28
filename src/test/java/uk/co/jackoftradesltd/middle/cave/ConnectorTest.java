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

package uk.co.jackoftradesltd.middle.cave;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Connector}, the port of the C {@code struct connector} declared in
 * {@code src/cave.h}.
 *
 * <p>The class has no behaviour yet and its three fields are {@code private}, so these tests
 * read them by reflection and pin only what C guarantees: every C connector is made with
 * {@code mem_zalloc} (see {@code generate.c} and {@code load.c}), so a new one has grid
 * (0, 0), feature 0 and an empty info set. Reflection is used so that no {@code src/main}
 * accessor has to be added for the test's sake; when real accessors arrive these tests should
 * move to them.
 *
 * <p>Test class ConnectorTest coded on 261127, commented in full on 261127.
 *
 * @author Rowan Crowther
 */
class ConnectorTest {

    /**
     * Reads a private field of a connector.
     *
     * @param connector the connector to read
     * @param name      the declared field name
     * @return the field's current value
     */
    private static Object read(Connector connector, String name) {
        try {
            Field field = Connector.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(connector);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Connector has no readable field '" + name + "'", e);
        }
    }

    /**
     * C zero-fills a new connector, so the grid is (0, 0). The test checks x and y separately,
     * so a transposed pair of coordinates could not hide behind a whole-{@link Loc} comparison.
     */
    @Test
    void newConnectorGridIsZero() {
        Loc grid = (Loc) read(new Connector(), "grid");

        assertNotNull(grid);
        assertEquals(0, grid.getX());
        assertEquals(0, grid.getY());
        assertTrue(grid.isZero());
    }

    /**
     * C zero-fills a new connector, so the feature is 0.
     */
    @Test
    void newConnectorFeatureIsZero() {
        assertEquals(0, read(new Connector(), "feat"));
    }

    /**
     * C allocates a zeroed {@code SQUARE_SIZE} flag array for a new connector, so no square flag
     * is set.
     */
    @Test
    @SuppressWarnings("unchecked")
    void newConnectorInfoIsEmpty() {
        Flag<SquareEnum> info = (Flag<SquareEnum>) read(new Connector(), "info");

        assertNotNull(info);
        assertTrue(info.isEmpty());
    }

    /**
     * Each C connector has its own {@code info} array, so two connectors must not share one
     * {@link Flag} object. {@code Loc.zero} is shared on purpose, because a {@link Loc} is
     * immutable.
     */
    @Test
    void connectorsDoNotShareInfo() {
        Connector first = new Connector();
        Connector second = new Connector();

        assertNotSame(read(first, "info"), read(second, "info"));
        assertSame(read(first, "grid"), read(second, "grid"));
    }
}
