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
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.middle.cave.enums.DirectionEnum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/**
 * Tests {@link ClockwiseDirectionLoop} against C's {@code clockwise_grid[]} and
 * {@code clockwise_ddd[]} ({@code cave.c}), as used by {@code effect_handler_SWEEP()} and
 * {@code effect_handler_MOVE_ATTACK()} ({@code effect-handler-attack.c}).
 *
 * <p>The expected values are the literals in the C arrays, written out here as {x, y} pairs and
 * keypad numbers for positions 0 to 7: {@code {0,-1} {1,-1} {1,0} {1,1} {0,1} {-1,1} {-1,0} {-1,-1}}
 * and {@code 8, 9, 6, 3, 2, 1, 4, 7}. The ninth C entry (the centre) is not held by the Java class
 * because neither caller reads it: {@code SWEEP} loops {@code i < 8} and {@code MOVE_ATTACK} takes
 * every index modulo 8. The heading one step either way is {@code (d + 1) % 8} and
 * {@code (d + 7) % 8}, which is C's {@code (d + choice + 8) % 8} for {@code choice} of 1 and -1.
 * C indexes the arrays with a caller-owned {@code d}, so each {@code new ClockwiseDirectionLoop()}
 * must own its own position, start at north, and be unaffected by any other loop.
 */
class ClockwiseDirectionLoopTest {
    /**
     * C's {@code clockwise_grid[]} positions 0 to 7 as {x, y}.
     */
    private static final int[][] CLOCKWISE_GRID = {
            {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};

    /**
     * C's {@code clockwise_ddd[]} positions 0 to 7: the keypad number of each heading.
     */
    private static final int[] CLOCKWISE_DDD = {8, 9, 6, 3, 2, 1, 4, 7};

    private ClockwiseDirectionLoop loop;

    @BeforeEach
    void newLoop() {
        loop = new ClockwiseDirectionLoop();
    }

    @Test
    @DisplayName("two loops advance independently")
    void loopsAreIndependent() {
        ClockwiseDirectionLoop other = new ClockwiseDirectionLoop();
        loop.moveNext();
        loop.moveNext();
        // loop is at E {1,0}; other has not moved and is still at N {0,-1}
        assertEquals(1, loop.getXOffset());
        assertEquals(0, loop.getYOffset());
        assertEquals(0, other.getXOffset());
        assertEquals(-1, other.getYOffset());
    }

    @Test
    @DisplayName("constructing a new loop does not reset an existing one")
    void newLoopDoesNotResetOthers() {
        loop.moveNext();
        new ClockwiseDirectionLoop();
        // still NE {1,-1}
        assertEquals(1, loop.getXOffset());
        assertEquals(-1, loop.getYOffset());
    }

    @Test
    @DisplayName("north is the first direction, as clockwise_grid[0] and clockwise_ddd[0]")
    void startsAtNorth() {
        assertEquals(0, loop.getXOffset());
        assertEquals(-1, loop.getYOffset());
        assertEquals(8, loop.getDirection().getKey());
    }

    @Test
    @DisplayName("SWEEP: eight moveNext calls visit clockwise_grid[0..7] in order")
    void sweepVisitsEightInOrder() {
        for (int[] expected : CLOCKWISE_GRID) {
            assertEquals(expected[0], loop.getXOffset());
            assertEquals(expected[1], loop.getYOffset());
            loop.moveNext();
        }
    }

    @Test
    @DisplayName("the eighth moveNext from north returns to north, with no centre entry between")
    void lapReturnsToNorth() {
        for (int i = 0; i < 8; i++) {
            loop.moveNext();
        }
        assertEquals(0, loop.getXOffset());
        assertEquals(-1, loop.getYOffset());
        assertEquals(DirectionEnum.DIR_N, loop.getDirection());
    }

    @Test
    @DisplayName("moveNext from north-west (7) wraps to north: (7 + 1) % 8 = 0")
    void moveNextWrapsFromNorthWest() {
        loop.setIndex(7);
        loop.moveNext();
        assertEquals(DirectionEnum.DIR_N, loop.getDirection());
    }

    @Test
    @DisplayName("movePrev from north (0) wraps to north-west: (0 - 1 + 8) % 8 = 7")
    void movePrevWrapsFromNorth() {
        loop.movePrev();
        assertEquals(DirectionEnum.DIR_NW, loop.getDirection());
        assertEquals(-1, loop.getXOffset());
        assertEquals(-1, loop.getYOffset());
    }

    @Test
    @DisplayName("every start heading d gives C's step and keypad number")
    void everyStartMatchesC() {
        for (int d = 0; d < 8; d++) {
            loop.setIndex(d);
            assertEquals(CLOCKWISE_GRID[d][0], loop.getXOffset(), "x at d=" + d);
            assertEquals(CLOCKWISE_GRID[d][1], loop.getYOffset(), "y at d=" + d);
            assertEquals(CLOCKWISE_DDD[d], loop.getDirection().getKey(), "key at d=" + d);
        }
    }

    @Test
    @DisplayName("MOVE_ATTACK: the d + 1 and d - 1 headings for every d, without moving")
    void neighbouringHeadingsMatchC() {
        for (int d = 0; d < 8; d++) {
            loop.setIndex(d);
            int clockwise = (d + 1 + 8) % 8;
            int anticlockwise = (d - 1 + 8) % 8;
            assertEquals(CLOCKWISE_DDD[clockwise], loop.getClockwiseDirection().getKey(), "d + 1 at d=" + d);
            assertEquals(CLOCKWISE_DDD[anticlockwise], loop.getAnticlockwiseDirection().getKey(), "d - 1 at d=" + d);
            assertEquals(CLOCKWISE_DDD[d], loop.getDirection().getKey(), "unmoved at d=" + d);
        }
    }

    @Test
    @DisplayName("moveNext and movePrev land on the d + 1 and d - 1 headings for every d")
    void movesLandOnNeighbours() {
        for (int d = 0; d < 8; d++) {
            loop.setIndex(d);
            loop.moveNext();
            assertEquals(CLOCKWISE_DDD[(d + 1) % 8], loop.getDirection().getKey(), "next from d=" + d);
            loop.setIndex(d);
            loop.movePrev();
            assertEquals(CLOCKWISE_DDD[(d + 7) % 8], loop.getDirection().getKey(), "prev from d=" + d);
        }
    }

    @Test
    @DisplayName("getGrid follows the heading that was set, not north")
    void getGridFollowsIndex() {
        for (int d = 0; d < 8; d++) {
            loop.setIndex(d);
            Loc grid = loop.getGrid();
            assertEquals(CLOCKWISE_GRID[d][0], grid.getX(), "x at d=" + d);
            assertEquals(CLOCKWISE_GRID[d][1], grid.getY(), "y at d=" + d);
        }
    }

    @Test
    @DisplayName("getGrid gives a Loc with x and y in the right places")
    void getGridPlacesXAndY() {
        // clockwise_grid[1] = {1, -1}: NE is +x, -y; a swapped x/y would give (-1, 1)
        loop.moveNext();
        Loc grid = loop.getGrid();
        assertEquals(1, grid.getX());
        assertEquals(-1, grid.getY());
    }

    @Test
    @DisplayName("getGrid returns a new Loc each call")
    void getGridReturnsFreshLoc() {
        assertNotSame(loop.getGrid(), loop.getGrid());
    }

    @Test
    @DisplayName("every held entry is one step from the origin, so headings are adjacent grids")
    void everyCompassEntryIsAdjacent() {
        for (int i = 0; i < 8; i++) {
            int x = loop.getXOffset();
            int y = loop.getYOffset();
            assertEquals(1, Math.max(Math.abs(x), Math.abs(y)));
            loop.moveNext();
        }
    }

    @Test
    @DisplayName("setIndex outside 0..7 wraps modulo 8 (Java-only: C callers never pass one)")
    void setIndexWraps() {
        loop.setIndex(8);
        assertEquals(DirectionEnum.DIR_N, loop.getDirection());
        loop.setIndex(-1);
        assertEquals(DirectionEnum.DIR_NW, loop.getDirection());
        loop.setIndex(9);
        assertEquals(DirectionEnum.DIR_NE, loop.getDirection());
    }
}
