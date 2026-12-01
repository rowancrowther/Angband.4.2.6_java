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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the five {@link Chunk} readers that hand back one thing from a grid's {@link Square}:
 * {@code squareObject}, {@code squareTrap}, {@code squareHoldsObject}, {@code squareFeature} and
 * {@code squareLight}. They are ports of C's {@code square_object}, {@code square_trap},
 * {@code square_holds_object}, {@code square_feat} and {@code square_light} ({@code cave-square.c}).
 *
 * <p>Each is {@code private}, so they are called by reflection. C asserts the grid is in bounds for
 * {@code square_holds_object}, {@code square_feat} and {@code square_light}, and answers
 * {@code NULL} for {@code square_object} and {@code square_trap}; the port answers
 * {@code false}, {@code null} and {@code 0} instead of halting, and each nested class pins that
 * along with the in-bounds answer. The off-level grids sit one step outside each edge, so a test
 * that swapped {@code x} and {@code y} in the bounds check would show.
 *
 * <p>Test class ChunkSquareReadersTest written on 261128.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkSquareReadersTest {

    /**
     * The chunk's width, in grids. Different from {@link #HEIGHT}, so a transposed index fails.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 5;

    /**
     * A grid on the level, off the diagonal.
     */
    private static final Loc GRID = Loc.row(2).col(6);

    /**
     * A different grid on the level.
     */
    private static final Loc OTHER = Loc.row(3).col(1);

    /**
     * The chunk under test.
     */
    private Chunk chunk;

    /**
     * Builds a blank chunk.
     */
    @BeforeEach
    void newChunk() {
        chunk = new Chunk("test level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, -1, 0, new Player());
    }

    /**
     * One grid beyond each edge of the level, and one beyond a corner.
     *
     * @return the off-level grids
     */
    static Stream<Loc> offLevelGrids() {
        return Stream.of(
                Loc.row(-1).col(0),
                Loc.row(0).col(-1),
                Loc.row(HEIGHT).col(0),
                Loc.row(0).col(WIDTH),
                Loc.row(HEIGHT).col(WIDTH));
    }

    /**
     * Calls a {@code private} method of {@link Chunk} by name.
     *
     * @param name  the method's name
     * @param types the parameter types
     * @param args  the arguments
     * @return what it returned
     */
    private Object call(String name, Class<?>[] types, Object... args) {
        try {
            Method method = Chunk.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(chunk, args);
        } catch (InvocationTargetException e) {
            throw new AssertionError(name + " threw", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("no private " + name + " on Chunk with those parameters", e);
        }
    }

    /**
     * Calls a {@code private} method of {@link Chunk} that takes just a grid.
     *
     * @param name the method's name
     * @param grid the grid
     * @return what it returned
     */
    private Object atGrid(String name, Loc grid) {
        return call(name, new Class<?>[]{Loc.class}, grid);
    }

    /**
     * {@code square_object}, the top of the pile on a grid.
     */
    @Nested
    @DisplayName("squareObject")
    class SquareObject {

        /**
         * A grid with nothing on it has no top object.
         */
        @Test
        @DisplayName("an empty grid answers null")
        void emptyGrid() {
            assertNull(atGrid("squareObject", GRID));
        }

        /**
         * A lone object is the top of its grid's pile, and not of another grid's.
         */
        @Test
        @DisplayName("a lone object is the top of its own grid's pile only")
        void loneObject() {
            ItemObject item = new ItemObject();
            chunk.getSquare(GRID).getObjectPile().insert(item);

            assertSame(item, atGrid("squareObject", GRID));
            assertNull(atGrid("squareObject", OTHER));
        }

        /**
         * C answers {@code NULL} off the level, and so does the port.
         *
         * @param grid a grid off the level
         */
        @ParameterizedTest(name = "off the level at {0}")
        @MethodSource("uk.co.jackoftradesltd.middle.cave.ChunkSquareReadersTest#offLevelGrids")
        @DisplayName("a grid off the level answers null")
        void offLevel(Loc grid) {
            assertNull(atGrid("squareObject", grid));
        }
    }

    /**
     * {@code square_trap}, the first trap on a grid.
     */
    @Nested
    @DisplayName("squareTrap")
    class SquareTrap {

        /**
         * A grid with no trap has no first trap.
         */
        @Test
        @DisplayName("a grid with no trap answers null")
        void noTrap() {
            assertNull(atGrid("squareTrap", GRID));
        }

        /**
         * A lone trap is the first trap of its own grid and of no other.
         */
        @Test
        @DisplayName("a lone trap is the first trap of its own grid only")
        void loneTrap() {
            Trap trap = new Trap();
            chunk.getSquare(GRID).getTraps().add(trap);

            assertSame(trap, atGrid("squareTrap", GRID));
            assertNull(atGrid("squareTrap", OTHER));
        }

        /**
         * With two traps on a grid the answer is the one that was there first.
         */
        @Test
        @DisplayName("with two traps the first one added is answered")
        void firstOfTwo() {
            Trap first = new Trap();
            Trap second = new Trap();
            chunk.getSquare(GRID).getTraps().add(first);
            chunk.getSquare(GRID).getTraps().add(second);

            assertSame(first, atGrid("squareTrap", GRID));
        }

        /**
         * C answers {@code NULL} off the level, and so does the port.
         *
         * @param grid a grid off the level
         */
        @ParameterizedTest(name = "off the level at {0}")
        @MethodSource("uk.co.jackoftradesltd.middle.cave.ChunkSquareReadersTest#offLevelGrids")
        @DisplayName("a grid off the level answers null")
        void offLevel(Loc grid) {
            assertNull(atGrid("squareTrap", grid));
        }
    }

    /**
     * {@code square_holds_object}, whether an object is in a grid's pile.
     */
    @Nested
    @DisplayName("squareHoldsObject")
    class SquareHoldsObject {

        /**
         * Calls {@code squareHoldsObject}.
         *
         * @param grid the grid
         * @param item the object
         * @return the answer
         */
        private boolean holds(Loc grid, ItemObject item) {
            return (boolean) call("squareHoldsObject", new Class<?>[]{Loc.class, ItemObject.class},
                    grid, item);
        }

        /**
         * An object in the pile on a grid is held there, and only there.
         */
        @Test
        @DisplayName("an object is held by the grid whose pile it is in, and no other")
        void heldOnlyWhereItLies() {
            ItemObject item = new ItemObject();
            chunk.getSquare(GRID).getObjectPile().insert(item);

            assertTrue(holds(GRID, item));
            assertFalse(holds(OTHER, item));
        }

        /**
         * An object that is in no pile is held by no grid.
         */
        @Test
        @DisplayName("an object in no pile is held nowhere")
        void heldNowhere() {
            assertFalse(holds(GRID, new ItemObject()));
        }

        /**
         * Another object in the pile does not make the asked-for one held.
         */
        @Test
        @DisplayName("a different object in the pile does not count")
        void differentObjectInPile() {
            chunk.getSquare(GRID).getObjectPile().insert(new ItemObject());

            assertFalse(holds(GRID, new ItemObject()));
        }

        /**
         * C asserts the grid is in bounds; the port answers {@code false}, even for an object that
         * lies on the level.
         *
         * @param grid a grid off the level
         */
        @ParameterizedTest(name = "off the level at {0}")
        @MethodSource("uk.co.jackoftradesltd.middle.cave.ChunkSquareReadersTest#offLevelGrids")
        @DisplayName("a grid off the level answers false")
        void offLevel(Loc grid) {
            ItemObject item = new ItemObject();
            chunk.getSquare(GRID).getObjectPile().insert(item);

            assertFalse(holds(grid, item));
        }
    }

    /**
     * {@code square_feat}, the terrain feature of a grid.
     */
    @Nested
    @DisplayName("squareFeature")
    class SquareFeature {

        /**
         * The feature answered is the grid's own. Two new grids share the registry's
         * {@code FEAT_NONE} feature, as C's zeroed squares share {@code f_info[0]}, so the
         * "not another's" half needs the other grid given a different feature first.
         */
        @Test
        @DisplayName("a grid on the level answers its own feature")
        void ownFeature() {
            chunk.getSquare(OTHER).setFeature(SeededTerrainRegistry.unknownGrid());
            Feature answered = (Feature) atGrid("squareFeature", GRID);

            assertNotNull(answered);
            assertSame(chunk.getSquare(GRID).getFeature(), answered);
            assertNotSame(chunk.getSquare(OTHER).getFeature(), answered);
        }

        /**
         * C asserts the grid is in bounds; the port answers {@code null}.
         *
         * @param grid a grid off the level
         */
        @ParameterizedTest(name = "off the level at {0}")
        @MethodSource("uk.co.jackoftradesltd.middle.cave.ChunkSquareReadersTest#offLevelGrids")
        @DisplayName("a grid off the level answers null")
        void offLevel(Loc grid) {
            assertNull(atGrid("squareFeature", grid));
        }
    }

    /**
     * {@code square_light}, the accumulated light level of a grid.
     */
    @Nested
    @DisplayName("squareLight")
    class SquareLight {

        /**
         * A new grid is dark, as C's zeroed squares are.
         */
        @Test
        @DisplayName("a new grid has no light")
        void newGridIsDark() {
            assertEquals(0, atGrid("squareLight", GRID));
        }

        /**
         * The level is read from the grid asked about, and may be negative where an unlight source
         * has darkened it.
         */
        @Test
        @DisplayName("the light level is the grid's own, and may be negative")
        void ownLevel() {
            chunk.getSquare(GRID).setLight(3);
            chunk.getSquare(OTHER).setLight(-2);

            assertEquals(3, atGrid("squareLight", GRID));
            assertEquals(-2, atGrid("squareLight", OTHER));
        }

        /**
         * C asserts the grid is in bounds; the port answers {@code 0}, even when the level is lit
         * everywhere inside.
         *
         * @param grid a grid off the level
         */
        @ParameterizedTest(name = "off the level at {0}")
        @MethodSource("uk.co.jackoftradesltd.middle.cave.ChunkSquareReadersTest#offLevelGrids")
        @DisplayName("a grid off the level answers 0")
        void offLevel(Loc grid) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    chunk.getSquare(Loc.row(y).col(x)).setLight(4);
                }
            }

            assertEquals(0, atGrid("squareLight", grid));
        }
    }
}
