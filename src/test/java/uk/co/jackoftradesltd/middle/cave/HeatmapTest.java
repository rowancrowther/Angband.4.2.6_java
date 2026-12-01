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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for {@link Heatmap}. The expected values for {@link Heatmap#zeroInterior()} come from the
 * first loop of C's {@code make_noise} ({@code game-world.c}), which sets {@code
 * grids[y][x] = 0} for {@code y} in {@code 1 .. height - 2} and {@code x} in {@code 1 .. width - 2}
 * and touches nothing else, and from {@code cave_new} ({@code cave.c}), which allocates the
 * {@code height} by {@code width} zero-filled block.
 *
 * <p>Test class HeatmapTest written on 261126.
 */
@DisplayName("Heatmap")
class HeatmapTest {

    /**
     * Builds a heatmap of the given size with every grid, border included, holding {@code value}.
     */
    private static Heatmap filled(int width, int height, int value) {
        Heatmap map = new Heatmap(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                map.setValue(y, x, value);
            }
        }
        return map;
    }

    /**
     * A new heatmap is all zeros, and the first index is the row: a width-7, height-4 map has
     * rows 0 to 3 and columns 0 to 6. A swapped constructor would throw on the far corner.
     */
    @Nested
    @DisplayName("construction")
    class Construction {

        @Test
        @DisplayName("starts at zero with rows indexed by height and columns by width")
        void startsAtZero() {
            Heatmap map = new Heatmap(7, 4);

            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 7; x++) {
                    assertEquals(0, map.getValue(y, x), "grid (" + y + "," + x + ")");
                }
            }
        }

        /**
         * C allocates {@code height} row pointers of {@code width} cells each ({@code cave_new}),
         * so a zero dimension is an empty block. Java gives the same: no grid exists, so any read
         * is out of range, and {@code zeroInterior} has nothing to do.
         */
        @Test
        @DisplayName("a zero dimension gives an empty map")
        void zeroDimension() {
            Heatmap noRows = new Heatmap(4, 0);
            Heatmap noColumns = new Heatmap(0, 4);

            noRows.zeroInterior();
            noColumns.zeroInterior();

            assertThrows(ArrayIndexOutOfBoundsException.class, () -> noRows.getValue(0, 0));
            assertThrows(ArrayIndexOutOfBoundsException.class, () -> noColumns.getValue(0, 0));
        }

        /**
         * A negative size is not a legal level size; Java refuses it where C's {@code mem_zalloc}
         * has no sensible answer.
         */
        @Test
        @DisplayName("a negative dimension is refused")
        void negativeDimension() {
            assertThrows(NegativeArraySizeException.class, () -> new Heatmap(-1, 3));
            assertThrows(NegativeArraySizeException.class, () -> new Heatmap(3, -1));
        }
    }

    /**
     * The accessors address {@code grids[y][x]}: row first, then column, whether given as two
     * ints or as a {@link Loc}. C reads and writes {@code grids[grid.y][grid.x]}.
     */
    @Nested
    @DisplayName("addressing")
    class Addressing {

        /**
         * Width 7, height 4. The far corner is row 3, column 6; a write there by {@link Loc} reads
         * back by ints, and no other grid changes. A swapped row and column would throw.
         */
        @Test
        @DisplayName("Loc and int forms share storage on a non-square map")
        void locAndIntFormsAgree() {
            Heatmap map = new Heatmap(7, 4);

            map.setValue(Loc.row(3).col(6), 12);

            assertEquals(12, map.getValue(3, 6));
            assertEquals(12, map.getValue(Loc.row(3).col(6)));
            assertEquals(0, map.getValue(3, 5), "left neighbour untouched");
            assertEquals(0, map.getValue(2, 6), "row above untouched");
        }

        /**
         * Row 4 does not exist in a height-4 map and column 7 does not exist in a width-7 map; C
         * would read past the array, Java throws. All four accessors are covered: both reads and
         * both writes, in their int and {@link Loc} forms.
         */
        @Test
        @DisplayName("one past either edge is out of range")
        void outOfRange() {
            Heatmap map = new Heatmap(7, 4);

            assertThrows(ArrayIndexOutOfBoundsException.class, () -> map.getValue(4, 0));
            assertThrows(ArrayIndexOutOfBoundsException.class, () -> map.getValue(0, 7));
            assertThrows(ArrayIndexOutOfBoundsException.class, () -> map.setValue(-1, 0, 1));
            assertThrows(ArrayIndexOutOfBoundsException.class,
                    () -> map.setValue(Loc.row(0).col(7), 1));
            assertThrows(ArrayIndexOutOfBoundsException.class,
                    () -> map.getValue(Loc.row(4).col(0)));
            assertThrows(ArrayIndexOutOfBoundsException.class,
                    () -> map.getValue(Loc.row(0).col(7)));
            assertThrows(ArrayIndexOutOfBoundsException.class,
                    () -> map.getValue(Loc.row(-1).col(0)));
        }
    }

    /**
     * A chunk owns two heatmaps, {@code noise} and {@code scent} ({@code cave_new}, {@code
     * cave.c}), each with its own {@code grids} allocation, so a write to one never shows in the
     * other. A later write to the same grid replaces the earlier value, as C's assignment does.
     *
     * <p>Test class Storage written on 261201.
     */
    @Nested
    @DisplayName("storage")
    class Storage {

        @Test
        @DisplayName("two heatmaps of the same size do not share cells")
        void separateInstancesAreIndependent() {
            Heatmap noise = new Heatmap(6, 4);
            Heatmap scent = new Heatmap(6, 4);

            noise.setValue(2, 3, 7);

            assertEquals(7, noise.getValue(2, 3));
            assertEquals(0, scent.getValue(2, 3), "scent map untouched");
        }

        @Test
        @DisplayName("a second write to a grid replaces the first")
        void secondWriteReplaces() {
            Heatmap map = new Heatmap(6, 4);

            map.setValue(1, 1, 5);
            map.setValue(Loc.row(1).col(1), 9);

            assertEquals(9, map.getValue(1, 1));
        }
    }

    /**
     * The accepted deviation on {@code Heatmap.grids}, recorded in {@code docs/Accepted_Deviations.md}
     * under "Heatmap". C's cells are {@code uint16_t}, so {@code update_scent} (game-world.c)
     * taking a scent grid from 65535 with {@code ++} leaves 0, and the {@code > 0} test then drops
     * the trail. Java's cells are {@code int}.
     *
     * <p>Test class Wrap written on 261128.
     */
    @Nested
    @DisplayName("sixteen-bit wrap")
    class Wrap {

        /**
         * One pin for the deviation. A grid holding 65535 and written back as one more reads
         * 65536 in Java, where C reads 0.
         */
        @Test
        @DisplayName("a value past sixteen bits is kept here, where C wraps to zero")
        void aValuePastSixteenBitsIsKeptHereWhereCWraps() {
            Heatmap map = new Heatmap(5, 5);
            map.setValue(2, 2, 65535);

            map.setValue(2, 2, map.getValue(2, 2) + 1);

            assertEquals(65536, map.getValue(2, 2), "C's uint16_t would hold 0");
        }
    }

    /**
     * {@code zeroInterior} clears rows {@code 1 .. height - 2} and columns {@code 1 .. width - 2},
     * both inclusive, and leaves the outer ring alone.
     */
    @Nested
    @DisplayName("zeroInterior")
    class ZeroInterior {

        /**
         * Width 7, height 4, all 9. C clears y in 1..2 and x in 1..5, so ten grids change and the
         * other eighteen keep 9. The map is not square so a width/height mix-up shows.
         */
        @Test
        @DisplayName("clears the interior and leaves every border grid alone")
        void clearsInteriorOnly() {
            Heatmap map = filled(7, 4, 9);

            map.zeroInterior();

            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 7; x++) {
                    boolean interior = y >= 1 && y <= 2 && x >= 1 && x <= 5;
                    assertEquals(interior ? 0 : 9, map.getValue(y, x),
                            "grid (" + y + "," + x + ")");
                }
            }
        }

        /**
         * C's loops test {@code y < height - 1} and {@code x < width - 1}, so the last interior row
         * is {@code height - 2} and the last interior column is {@code width - 2}; the border
         * rows and columns, 0 and {@code height - 1} or {@code width - 1}, are never reached.
         * Width 5, height 5: (3,3) is cleared, (4,4), (3,4) and (4,3) are not; (1,1) is cleared,
         * (0,1) and (1,0) are not.
         */
        @Test
        @DisplayName("the first and last interior grids are cleared, their border neighbours are not")
        void interiorBoundsAreExact() {
            Heatmap map = filled(5, 5, 4);

            map.zeroInterior();

            assertEquals(0, map.getValue(1, 1), "first interior grid");
            assertEquals(0, map.getValue(3, 3), "last interior grid");
            assertEquals(4, map.getValue(0, 1), "top border");
            assertEquals(4, map.getValue(1, 0), "left border");
            assertEquals(4, map.getValue(4, 3), "bottom border");
            assertEquals(4, map.getValue(3, 4), "right border");
        }

        /**
         * Width 3, height 3 has exactly one interior grid, (1,1). C's loops run once each.
         */
        @Test
        @DisplayName("a 3 by 3 map has a single interior grid")
        void smallestMapWithAnInterior() {
            Heatmap map = filled(3, 3, 6);

            map.zeroInterior();

            for (int y = 0; y < 3; y++) {
                for (int x = 0; x < 3; x++) {
                    assertEquals(y == 1 && x == 1 ? 0 : 6, map.getValue(y, x),
                            "grid (" + y + "," + x + ")");
                }
            }
        }

        /**
         * With height 2 or less, or width 2 or less, C's loop bounds are empty ({@code y < 1}
         * for height 2, {@code x < 1} for width 2), so nothing changes. A map thin in only one
         * direction has no interior either.
         */
        @Test
        @DisplayName("a map with no interior is left exactly as it was")
        void noInteriorMeansNoChange() {
            int[][] sizes = {{2, 2}, {1, 5}, {5, 1}, {2, 6}, {6, 2}};
            for (int[] size : sizes) {
                int width = size[0];
                int height = size[1];
                Heatmap map = filled(width, height, 3);

                map.zeroInterior();

                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        assertEquals(3, map.getValue(y, x),
                                width + "x" + height + " grid (" + y + "," + x + ")");
                    }
                }
            }
        }

        /**
         * A large noise value in the interior, as the flood leaves behind, is cleared too; the
         * clear is not limited to small values. C's {@code uint16_t} holds up to 65535.
         */
        @Test
        @DisplayName("clears large values, not just small ones")
        void clearsLargeValues() {
            Heatmap map = new Heatmap(5, 5);
            map.setValue(2, 2, 65535);

            map.zeroInterior();

            assertEquals(0, map.getValue(2, 2));
        }

        /**
         * The clear is in place: a write made afterwards, as the player's grid is in
         * {@code make_noise}, is kept, and the heatmap is the same object throughout so a held
         * reference sees the zeros. Addressing by {@link Loc} reads the same storage.
         */
        @Test
        @DisplayName("works in place, so later writes and Loc reads see the same storage")
        void inPlace() {
            Heatmap map = filled(5, 5, 8);

            map.zeroInterior();
            map.setValue(Loc.row(2).col(2), 0);
            map.setValue(Loc.row(2).col(3), 1);

            assertEquals(0, map.getValue(Loc.row(2).col(2)));
            assertEquals(1, map.getValue(2, 3), "Loc.row(2).col(3) is row 2, column 3");
            assertEquals(8, map.getValue(Loc.row(0).col(0)), "border still holds its value");
        }

        /**
         * Calling it twice is the same as once: the second pass finds nothing to change.
         */
        @Test
        @DisplayName("is idempotent")
        void idempotent() {
            Heatmap map = filled(6, 6, 5);

            map.zeroInterior();
            map.zeroInterior();

            assertEquals(0, map.getValue(3, 3));
            assertEquals(5, map.getValue(0, 3));
        }
    }
}
