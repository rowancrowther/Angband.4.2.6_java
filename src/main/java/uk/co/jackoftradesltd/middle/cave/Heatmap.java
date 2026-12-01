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

/**
 * A grid of integer values over the whole level, read by monsters that track the player. In a
 * chunk's {@code noise} map each value is a distance from the player along terrain that carries
 * sound; in its {@code scent} map each value is the age of the player's trail. This is the Java
 * port of the C original's {@code heatmap} struct ({@code src/cave.h}); other code fills and reads
 * the values through {@link #getValue(int, int)} and {@link #setValue(int, int, int)} or their
 * {@link Loc} forms, since the array itself is private.
 *
 * <p>C's struct holds only a {@code uint16_t **grids} and relies on the owning {@code struct
 * chunk} for the dimensions; the Java class keeps {@link #width} and {@link #height} itself so
 * that {@link #zeroInterior()} can bound its loops. A chunk owns two of these, {@code noise}
 * (sound distances) and {@code scent} (trail age).
 *
 * <p>C's {@code struct monster} ({@code monster.h}) also declares a {@code heatmap} member, but
 * nothing in the game code allocates, reads, writes or frees it, so the Java {@code Monster} has
 * no counterpart and a chunk is the only owner of a {@code Heatmap}.
 *
 * <p>C allocates the two blocks in {@code cave_new()} and frees them row by row in {@code
 * cave_free()} ({@code cave.c}); Java has no free step, so the garbage collector reclaims a
 * heatmap with its chunk. The readers in C are {@code game-world.c} ({@code make_noise} and
 * {@code update_scent}), {@code mon-move.c} (monster hearing and smell), {@code ui-target.c}
 * (the debug grid read-out) and {@code cmd-wizard.c} (the wizard noise and scent finders).
 *
 * <p>Class Heatmap coded before 261126, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
public class Heatmap {
    /**
     * Per-grid scalar values, indexed {@code [y][x]}, so the first index is the row. Ports C's
     * {@code heatmap.grids} ({@code src/cave.h}), a {@code uint16_t **} allocated once per chunk
     * in {@code cave.c} and zero-filled; here it is an {@code int[height][width]}. The field is
     * final, so every reader sees the same array for the life of the heatmap.
     *
     * <p><b>Accepted deviation (261128):</b> C's cells are {@code uint16_t}, so a value past 65535
     * wraps to 0. This is reachable in C in {@code update_scent} ({@code game-world.c}), where an
     * aged scent grid at 65535 is incremented to 0 and the {@code > 0} test then drops the trail.
     * Java's cells are {@code int} and nothing narrows a stored value, so the same grid goes on to
     * 65536 and the trail survives. Nothing in play reaches it, since it takes a grid left
     * untouched for 65535 ticks. Recorded in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Field grids coded before 261126, commented in full on 261126, accepted deviation noted
     * on 261128.
     */
    private final int[][] grids;

    /**
     * The map width in grids, matching the level's width; {@code grids} has this many columns.
     * C keeps no copy of this in the struct and reads {@code cave->width} instead. Here it bounds
     * the column loop of {@link #zeroInterior()}.
     *
     * <p>Field width coded before 261126, commented in full on 261126.
     */
    private final int width;

    /**
     * The map height in grids, matching the level's height; {@code grids} has this many rows.
     * C keeps no copy of this in the struct and reads {@code cave->height} instead. Here it
     * bounds the row loop of {@link #zeroInterior()}.
     *
     * <p>Field height coded before 261126, commented in full on 261126.
     */
    private final int height;

    /**
     * Creates a heatmap of the given dimensions, with every grid initialized to {@code 0} (the
     * "no value" / silence baseline). The dimensions are passed in by the owning level, so a
     * heatmap always matches the chunk it belongs to. Ports the allocation of {@code noise.grids}
     * and {@code scent.grids} in C's chunk allocator ({@code cave.c}, function {@code
     * cave_new()}), which zero-fills a {@code height} by {@code width} block of {@code uint16_t}.
     * The dimensions are also stored, because {@link #zeroInterior()} needs them.
     *
     * <p>The parameters are in the opposite order to C's {@code cave_new(height, width)}: here
     * {@code width} comes first, as {@code Chunk} passes them. The first array index is still the
     * row, so the allocation is {@code [height][width]}, as in C. Nothing checks the arguments: a
     * negative dimension throws {@link NegativeArraySizeException}, and a zero dimension gives an
     * empty map.
     *
     * <p>Constructor Heatmap coded before 261126, commented in full on 261128.
     *
     * @param width  the map width in grids
     * @param height the map height in grids
     */
    public Heatmap(int width, int height) {
        grids = new int[height][width];
        this.height = height;
        this.width = width;
    }

    /**
     * Sets every interior grid to {@code 0}, in place. Ports the "set all the grids to silence"
     * loop that opens C's {@code make_noise} ({@code game-world.c}): {@code y} runs {@code 1 ..
     * height - 2} and {@code x} runs {@code 1 .. width - 2}, both inclusive. The outermost ring of
     * grids is left holding whatever it held, because the noise flood can write there when the
     * terrain allows flow, and a heatmap with fewer than three rows or columns has no interior,
     * so nothing changes. Replacing the array would give the same zeros but would also wipe the
     * border, which C does not.
     *
     * <p>Only this loop is ported here. Marking the player's grid and flooding outwards stay in
     * {@code GameWorld.makeNoise}.
     *
     * <p>Method zeroInterior coded on 261126, commented in full on 261126.
     */
    public void zeroInterior() {
        for (int row = 1; row <= height - 2; row++) {
            for (int col = 1; col <= width - 2; col++) {
                grids[row][col] = 0;
            }
        }
    }

    /**
     * Reads the value at a grid given loose coordinates, the Java form of C's
     * {@code cave->noise.grids[y][x]} and {@code cave->scent.grids[y][x]} reads in
     * {@code game-world.c}, {@code mon-move.c}, {@code ui-target.c} and {@code cmd-wizard.c}. The
     * row comes first, as in C. There is no bounds check: C indexes the raw array and callers
     * guard with {@code square_in_bounds}, and here an out-of-range coordinate throws
     * {@link ArrayIndexOutOfBoundsException}. A negative row or column throws too, where C reads
     * before the array.
     *
     * <p>Method getValue coded before 261128, commented in full on 261201.
     *
     * @param y the row (y-coordinate)
     * @param x the column (x-coordinate)
     * @return the scalar stored at that grid
     */
    public int getValue(int y, int x) {
        return grids[y][x];
    }

    /**
     * Writes the value at a grid given loose coordinates, the Java form of C's assignments to
     * {@code cave->noise.grids[y][x]} and {@code cave->scent.grids[y][x]}. The row comes first, as
     * in C. The value is stored as given, with no 16-bit wrap or narrowing, so a value past 65535
     * or a negative one is kept where C's {@code uint16_t} would wrap; see the accepted deviation
     * on {@link #grids}. An out-of-range coordinate throws
     * {@link ArrayIndexOutOfBoundsException}, where C writes past the array.
     *
     * <p>Method setValue coded before 261128, commented in full on 261128.
     *
     * @param y     the row (y-coordinate)
     * @param x     the column (x-coordinate)
     * @param value the scalar to store at that grid
     */
    public void setValue(int y, int x, int value) {
        grids[y][x] = value;
    }

    /**
     * Reads the value at a grid addressed by a {@link Loc}, the Java form of C's
     * {@code grids[grid.y][grid.x]} reads. It is the same storage as {@link #getValue(int, int)}:
     * {@code loc.getY()} is the row and {@code loc.getX()} the column. Bounds behave as in that
     * method.
     *
     * <p>Method getValue coded before 261128, commented in full on 261128.
     *
     * @param loc the grid to read
     * @return the scalar stored at that grid
     */
    public int getValue(Loc loc) {
        return grids[loc.getY()][loc.getX()];
    }

    /**
     * Writes the value at a grid addressed by a {@link Loc}, the Java form of C's
     * {@code grids[grid.y][grid.x] = value} assignments, such as the one that marks the player's
     * grid in {@code make_noise}. It is the same storage as {@link #setValue(int, int, int)}, and
     * the value is stored as given, with no 16-bit wrap; see the accepted deviation on
     * {@link #grids}. Bounds behave as in that method.
     *
     * <p>Method setValue coded before 261128, commented in full on 261128.
     *
     * @param loc   the grid to write
     * @param value the scalar to store at that grid
     */
    public void setValue(Loc loc, int value) {
        grids[loc.getY()][loc.getX()] = value;
    }
}
