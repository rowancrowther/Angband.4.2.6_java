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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * An ordered collection of grid locations, collected so that a set of changes can be
 * applied to them afterwards (targeting uses it to gather candidate grids, and room lighting
 * to collect the grids of a room).
 * Java port of {@code struct point_set} and its utility functions in {@code z-type.h}
 * and {@code z-type.c}.
 * <p>
 * The C users are {@code target_get_monsters} in {@code target.c} (and the code in
 * {@code ui-target.c} that reads its result) and {@code light_room} in {@code cave-map.c}.
 * The room flood fill is the caller that depends on {@link #contains}: it checks each
 * neighbouring grid against the set so that no grid of the room is gathered twice.
 * <p>
 * Despite the name this is a bag, not a set: like the C original it admits duplicates,
 * and it keeps insertion order until {@link #sort} is called. Membership is by value,
 * through {@link Loc#equals}, as C's {@code loc_eq} does.
 * <p>
 * The C growth bookkeeping ({@code n}, {@code allocated}, {@code pts}, the
 * {@code initial_size} argument and {@code point_set_dispose}) has no Java equivalent:
 * {@link ArrayList} grows itself and the garbage collector frees it.
 * <p>
 * Class PointSet coded before 260930, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
public class PointSet {
    /**
     * Logger for this class. Its only use is to record the fatal message before {@link #get}
     * refuses an index outside the set.
     * <p>
     * Field logger coded on 261201, commented in full on 261201.
     */
    private static final Logger logger = LogManager.getLogger(PointSet.class);

    /**
     * The locations held in this set, in insertion order until {@link #sort} reorders them.
     * Replaces the C fields {@code pts}, {@code n} and {@code allocated}, which an
     * {@link ArrayList} tracks for itself.
     * <p>
     * Field points coded before 260930, commented in full on 261201.
     */
    private final ArrayList<Loc> points;

    /**
     * Creates an empty point set. Ports {@code point_set_new}; C's {@code initial_size}
     * parameter is dropped because the list resizes itself. The C callers pass 200
     * ({@code light_room} in {@code cave-map.c}) and {@code TS_INITIAL_SIZE}, 20
     * ({@code target_get_monsters} in {@code target.c}); neither figure has any effect on what the
     * set holds, only on when C would first reallocate.
     * <p>
     * Function PointSet coded before 260930, commented in full on 261201.
     */
    public PointSet() {
        points = new ArrayList<>();
    }

    /**
     * Appends a location to the set. Ports {@code add_to_point_set}. No duplicate check is
     * made, exactly as in C. {@link Loc} is immutable, so storing the reference is as safe
     * as C's copy of the {@code struct loc}.
     * <p>
     * C passes the grid by value, so it can never be absent; Java has no such guarantee and does
     * not add one. A {@code null} is stored like any other entry, after which
     * {@link #contains} reports {@code true} for {@code null} and {@link #get} hands it back.
     * No caller should pass one.
     * <p>
     * Function add coded before 260930, commented in full on 261201.
     *
     * @param location the location to add
     */
    public void add(Loc location) {
        points.add(location);
    }

    /**
     * Tests whether an equal location is already in the set. Ports {@code point_set_contains},
     * which scans the array in order and compares each entry with {@code loc_eq}; here the
     * comparison is {@link Loc#equals}. C returns {@code int} 1 or 0, Java a boolean. The scan is
     * linear, so a caller that tests every neighbour of every grid, as the {@code light_room}
     * flood fill does through {@code cave_room_aux}, pays for the whole set on each test, in C
     * and here alike.
     * <p>
     * Function contains coded before 260930, commented in full on 261201.
     *
     * @param location the location to look for
     * @return true if some stored location has the same x and y, false otherwise
     */
    public boolean contains(Loc location) {
        return points.contains(location);
    }

    /**
     * Gets the number of locations held, duplicates counted. Ports {@code point_set_size}, which
     * returns the field {@code n}; {@code light_room}, {@code cave_light} and
     * {@code cave_unlight} in {@code cave-map.c} read {@code ps->n} directly instead, and the
     * result is the same.
     * <p>
     * Function size coded before 260930, commented in full on 261201.
     *
     * @return the number of locations added so far
     */
    public int size() {
        return points.size();
    }

    /**
     * Gets the location at a position in the set, counting from 0 in the set's current order.
     * C has no function for this: its callers (among them {@code target_pick} in
     * {@code target.c} and {@code cave_light}, {@code cave_unlight} and {@code light_room} in
     * {@code cave-map.c}) read {@code ps->pts[i]} directly, with {@link #size} as the loop
     * bound. The bound has to be re-read on every pass, because
     * {@code light_room} appends to the set while it loops over it, so callers must not use a
     * for-each, which would throw {@link java.util.ConcurrentModificationException}.
     * <p>
     * C does not check the index. A read at or past {@code n} gets a slot nobody has written,
     * and a read outside the array is undefined behaviour. Java refuses every index outside
     * {@code 0} to {@code size() - 1}: it logs at {@code fatal} level and throws, so the fault
     * is visible (see {@code docs/C_Crashes_Java_Throws.md}). {@link ArrayList#get} would throw for the
     * same indexes; the explicit check is there to log and to name the index.
     * <p>
     * Function get coded on 261201, commented in full on 261201.
     *
     * @param index the position to read, from 0 up to {@code size() - 1}
     * @return the location stored at that position
     * @throws IndexOutOfBoundsException if {@code index} is negative or not less than
     *                                   {@link #size}
     */
    public Loc get(int index) {
        if (index < 0 || index >= points.size()) {
            String message = "Index out of bounds in PointSet.get(" + index + ")";
            logger.fatal(message);
            throw new IndexOutOfBoundsException(message);
        }
        return points.get(index);
    }

    /**
     * Reorders the set in place by a comparator. Ports the {@code sort(targets->pts, ...)} call
     * in {@code target_get_monsters} ({@code target.c}), where {@code sort} ({@code z-util.c})
     * wraps {@code qsort}. The comparator belongs to the caller: C's {@code cmp_distance} reads
     * the player's grid, which this class knows nothing about.
     * <p>
     * {@code cmp_distance} orders by <em>double</em> distance, {@code 2 * max(dx, dy) +
     * min(dx, dy)} on the absolute differences, and returns -1, 0 or 1. That is not
     * {@link Loc#distance}, which is {@code max + min / 2} with the halving truncated, so a
     * comparator built on {@link Loc#distance} ties grids that {@code cmp_distance} separates:
     * from (10, 10), the grids at (x 13, y 11) and (x 13, y 10) are 3 and 3 by
     * {@link Loc#distance} but 7 and 6 by {@code cmp_distance}.
     * <p>
     * {@code qsort} leaves the order of equal elements unspecified, whereas
     * {@link ArrayList#sort} is stable, so grids that compare equal keep the order they had
     * before the sort here. That is a harmless narrowing of what C promises.
     * <p>
     * Function sort coded on 261201, commented in full on 261201.
     *
     * @param order the comparator to order the locations by; it must not be null, because
     *              {@link Loc} has no natural order and a set of two or more would throw
     *              {@link ClassCastException}
     */
    public void sort(Comparator<Loc> order) {
        points.sort(order);
    }
}
