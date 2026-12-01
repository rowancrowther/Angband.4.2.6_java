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
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.DirectionEnum;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests {@code Chunk.squareNumWallsAdjacent} and {@code Chunk.squareNumWallsDiagonal}, the ports of
 * C's {@code square_num_walls_adjacent} and {@code square_num_walls_diagonal}
 * ({@code cave-square.c}).
 *
 * <p>C counts a wall in each of four fixed directions: south, north, east and west for the
 * orthogonal count, and south-east, north-west, north-east and south-west for the diagonal one. Each
 * direction is tested on its own below, with one wall placed on an otherwise open grid, because a
 * direction list with a repeat and a gap still counts four walls when all four are present and so
 * passes an all-walls test. Only a single wall in each direction in turn shows it.
 *
 * <p>Both methods are private, so they are called reflectively.
 *
 * <p>Test class ChunkNumWallsTest coded on 261126.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkNumWallsTest {

    /**
     * The grid whose neighbours are counted: inside the level with a full ring around it.
     */
    private static final Loc CENTRE = Loc.row(3).col(4);

    /**
     * A wall feature: only the {@code TF_WALL} flag is set.
     */
    private static Feature wall;

    /**
     * An open feature: no flags.
     */
    private static Feature open;

    /**
     * The chunk under test, laid with open terrain.
     */
    private Chunk level;

    /**
     * Builds a level of open terrain and the two features.
     */
    @BeforeEach
    void newLevel() {
        Flag<TerrainFeatureFlags> wallFlags = new Flag<>(TerrainFeatureFlags.class);
        wallFlags.on(TerrainFeatureFlags.TF_WALL);
        wall = new Feature(TerrainFlags.FEAT_GRANITE, "granite wall", "", null, 0, 0, wallFlags, null,
                null, null, null, null, null, null, null, null);
        open = new Feature(TerrainFlags.FEAT_FLOOR, "open floor", "", null, 0, 0,
                new Flag<>(TerrainFeatureFlags.class), null,
                null, null, null, null, null, null, null, null);

        level = new Chunk("level", 0, 0, 0, 0, 0, false, 7, 9, 0, 4, 0, 0, new Player());
        for (int y = 0; y < 7; y++)
            for (int x = 0; x < 9; x++)
                level.getSquare(Loc.row(y).col(x)).setFeature(open);
    }

    /**
     * Calls one of the private counters.
     *
     * @param name the method name
     * @param grid the grid to count around
     * @return the count
     */
    private int count(String name, Loc grid) {
        try {
            Method method = Chunk.class.getDeclaredMethod(name, Loc.class);
            method.setAccessible(true);
            return (int) method.invoke(level, grid);
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * Each of the four orthogonal directions, walled alone, counts exactly one.
     */
    @Test
    @DisplayName("squareNumWallsAdjacent counts a single wall in each of S, N, E and W")
    void adjacentOneDirectionAtATime() {
        for (DirectionEnum direction : new DirectionEnum[]{
                DirectionEnum.DIR_S, DirectionEnum.DIR_N, DirectionEnum.DIR_E, DirectionEnum.DIR_W}) {
            level.getSquare(CENTRE.nextGrid(direction)).setFeature(wall);

            assertEquals(1, count("squareNumWallsAdjacent", CENTRE), "a wall to the " + direction);

            level.getSquare(CENTRE.nextGrid(direction)).setFeature(open);
        }
    }

    /**
     * Each of the four diagonal directions, walled alone, counts exactly one.
     */
    @Test
    @DisplayName("squareNumWallsDiagonal counts a single wall in each of SE, NW, NE and SW")
    void diagonalOneDirectionAtATime() {
        for (DirectionEnum direction : new DirectionEnum[]{
                DirectionEnum.DIR_SE, DirectionEnum.DIR_NW, DirectionEnum.DIR_NE, DirectionEnum.DIR_SW}) {
            level.getSquare(CENTRE.nextGrid(direction)).setFeature(wall);

            assertEquals(1, count("squareNumWallsDiagonal", CENTRE), "a wall to the " + direction);

            level.getSquare(CENTRE.nextGrid(direction)).setFeature(open);
        }
    }

    /**
     * Walls on the wrong kind of neighbour are not counted by either method.
     */
    @Test
    @DisplayName("orthogonal walls are not diagonal ones, and the reverse")
    void kindsAreNotMixed() {
        for (DirectionEnum direction : new DirectionEnum[]{
                DirectionEnum.DIR_S, DirectionEnum.DIR_N, DirectionEnum.DIR_E, DirectionEnum.DIR_W})
            level.getSquare(CENTRE.nextGrid(direction)).setFeature(wall);

        assertEquals(4, count("squareNumWallsAdjacent", CENTRE));
        assertEquals(0, count("squareNumWallsDiagonal", CENTRE));
    }

    /**
     * A grid off the level counts nothing.
     */
    @Test
    @DisplayName("an out-of-bounds grid counts zero")
    void outOfBounds() {
        assertEquals(0, count("squareNumWallsAdjacent", Loc.row(20).col(20)));
        assertEquals(0, count("squareNumWallsDiagonal", Loc.row(20).col(20)));
    }

    /**
     * Neighbours that fall off the level are not walls, so a corner grid counts only what is on it.
     */
    @Test
    @DisplayName("neighbours off the level count as not walls")
    void offLevelNeighbours() {
        Loc corner = Loc.row(0).col(0);
        level.getSquare(Loc.row(1).col(0)).setFeature(wall);
        level.getSquare(Loc.row(1).col(1)).setFeature(wall);

        assertEquals(1, count("squareNumWallsAdjacent", corner));
        assertEquals(1, count("squareNumWallsDiagonal", corner));
    }
}
