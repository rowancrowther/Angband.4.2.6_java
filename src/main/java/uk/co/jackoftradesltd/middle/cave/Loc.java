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
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.middle.cave.enums.DirectionEnum;
import uk.co.jackoftradesltd.middle.numerics.RandomValueUtils;

/**
 * An immutable grid coordinate (column {@code x}, row {@code y}) in the
 * dungeon. This is the Java port of the C original's {@code struct loc}
 * ({@code src/z-type.h}); the helper methods ({@link #sum}, {@link #diff},
 * {@link #nextGrid}, {@link #rand}, {@link #offset}) reproduce the
 * {@code loc_*} coordinate arithmetic used throughout level generation and
 * movement.
 * <p>
 * Both coordinates are final and every operation returns a new instance rather than
 * mutating in place, so a {@code Loc} is safe to use as a key in a hashed collection:
 * it cannot change identity after being stored.
 * <p>
 * The C {@code loc(x, y)} constructor function has no public counterpart: build one with
 * {@code Loc.row(y).col(x)}, or derive it from an existing location. The methods here come
 * from three C files: {@code z-type.c} ({@code loc_eq}, {@code loc_is_zero},
 * {@code loc_sum}, {@code loc_diff}, {@code loc_offset}, {@code rand_loc}),
 * {@code cave.c} ({@code next_grid}, {@code motion_dir}) and {@code cave-view.c}
 * ({@code distance}). {@link #copy()}, {@link #hashCode()} and the {@link RowBuilder}
 * idiom are Java-side additions with no C counterpart.
 * <p>
 * Class Loc coded on 260830, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
public class Loc {
    /**
     * Logger for this class. Its only use is to record the fatal message before {@link #rand}
     * refuses a negative spread.
     * <p>
     * Field logger coded before 261128, commented in full on 261128.
     */
    private static final Logger logger = LogManager.getLogger(Loc.class);

    /**
     * The origin (0, 0), shared rather than reallocated at each use. Safe to share
     * because {@link Loc} is immutable.
     * <p>
     * Note that much of the C original overloads (0, 0) to mean "no location" as well as
     * the literal top-left grid — see {@link #isZero()} and the {@code loc_is_zero} checks
     * it ports. Treat a bare {@code zero} as a sentinel with care.
     * <p>
     * Field zero coded on 260830, commented in full on 260930.
     */
    public static final Loc zero = new Loc(0, 0);
    /**
     * Column (horizontal) coordinate, the C {@code struct loc} field {@code x}.
     * <p>
     * Field x coded on 260830, commented in full on 260930.
     */
    private final int x;
    /**
     * Row (vertical) coordinate, the C {@code struct loc} field {@code y}.
     * <p>
     * Field y coded on 260830, commented in full on 260930.
     */
    private final int y;

    /**
     * Stores the column and row of a new location, and does nothing else. It is private because
     * instances are obtained through the fluent {@link #row(int)} idiom or derived from an
     * existing location, which keeps the (x, y) argument order from being transposed at the call
     * site — a standing hazard in the C original, where {@code loc(x, y)} takes column first but
     * the grids it indexes are row-major.
     * <p>
     * Ports {@code loc} ({@code src/z-type.c}), which simply fills in a {@code struct loc}.
     * <p>
     * Constructor coded on 260830, commented in full on 261201.
     *
     * @param x the x coordinate (column) of this location
     * @param y the y coordinate (row) of this location
     */
    private Loc(int x, int y) {
        this.x = x;
        this.y = y;
    }

    /**
     * Entry point for the fluent {@code Loc.row(y).col(x)} construction idiom, fixing the row
     * (y-coordinate) first and returning a builder that then takes the column. This is the
     * only public way to build a {@link Loc} from scratch, standing in for the C
     * {@code loc(x, y)}, and naming the axes at the call site keeps the arguments from being
     * transposed.
     * <p>
     * Function row coded on 260830, commented in full on 260930.
     *
     * @param y the row (y-coordinate)
     * @return a {@link RowBuilder} awaiting the column to complete the {@link Loc}
     */
    public static RowBuilder row(int y) {
        RowBuilder rowHolder = new RowBuilder();
        rowHolder.y = y;
        return rowHolder;
    }

    /**
     * Returns the row (vertical) coordinate of this location, the C {@code grid.y}. Rows are
     * numbered from the top of the dungeon downwards, so a larger {@code y} is further south.
     * <p>
     * Function getY coded on 260830, commented in full on 260930.
     *
     * @return the row coordinate
     */
    public int getY() {
        return y;
    }

    /**
     * Returns the column (horizontal) coordinate of this location, the C {@code grid.x}.
     * Columns are numbered from the left of the dungeon, so a larger {@code x} is further east.
     * <p>
     * Function getX coded on 260830, commented in full on 260930.
     *
     * @return the column coordinate
     */
    public int getX() {
        return x;
    }

    /**
     * Returns a grid which is the result of moving one grid in the given direction.
     * Ports {@code next_grid} ({@code src/cave.c}), with the C {@code int dir} replaced by
     * {@link DirectionEnum} so an out-of-range direction cannot be passed. The C adds the
     * {@code ddgrid[dir]} entry; here {@link DirectionEnum#ddx()} and {@link DirectionEnum#ddy()}
     * supply the same deltas, and the non-moving directions ({@code DIR_NONE},
     * {@code DIR_TARGET}, {@code DIR_UNKNOWN}) return an equal grid, as {@code ddgrid[0]} and
     * {@code ddgrid[5]} do.
     * <p>
     * Performs no bounds checking — the result may lie outside the dungeon, so callers
     * stepping towards an edge must test it before indexing a grid array.
     * <p>
     * Function nextGrid coded on 260830, commented in full on 260930.
     *
     * @param direction The direction enum of the direction to move in
     * @return a new grid one step away from this grid in the given direction
     */
    @CheckReturnValue
    @Contract(pure = true)
    public Loc nextGrid(DirectionEnum direction) {
        return new Loc(this.x + direction.ddx(), this.y + direction.ddy());
    }

    /**
     * Value equality: two locations are equal exactly when both coordinates match.
     * <p>
     * This is the port of {@code loc_eq} ({@code src/z-type.c}). Overriding it — rather
     * than merely overloading {@code equals(Loc)} — is what makes {@code Loc} usable in
     * collections at all, because {@code List.contains}, {@code HashSet} and
     * {@code HashMap} all dispatch through {@code equals(Object)}. An overload is
     * invisible to them, and they would silently fall back to reference identity.
     * <p>
     * Function equals coded on 260830, commented in full on 260930.
     *
     * @param obj the object to compare against this location; may be null
     * @return true if {@code obj} is a {@link Loc} with the same {@code x} and {@code y};
     * false otherwise, including when {@code obj} is null or of an unrelated type
     * @see #hashCode()
     */
    @Override
    public boolean equals(Object obj) {
        if (obj instanceof Loc other) {
            return this.x == other.x && this.y == other.y;
        }
        return false;
    }

    /**
     * Determines if this location is the origin location (0, 0). Ports
     * {@code loc_is_zero} ({@code src/z-type.c}), which likewise defers to an equality
     * check against the origin rather than testing the fields directly.
     * <p>
     * Function isZero coded on 260830, commented in full on 260930.
     *
     * @return true if this is equivalent to the origin location, false otherwise
     */
    public boolean isZero() {
        return equals(zero);
    }

    /**
     * Adds two locations together and returns the result. Ports {@code loc_sum}
     * ({@code src/z-type.c}).
     * <p>
     * The second operand is usually an offset rather than a position — this is how the C
     * applies the {@code ddgrid} direction deltas when walking a grid's eight neighbours.
     * <p>
     * Function sum coded on 260830, commented in full on 260930.
     *
     * @param other The location to sum with this one
     * @return A location which consists of (x1 + x2, y1 + y2)
     */
    public Loc sum(@NotNull Loc other) {
        return new Loc(x + other.x, y + other.y);
    }

    /**
     * Create a location which is the difference between the two points this (x1, y1) and other (x2, y2).
     * Ports {@code loc_diff} ({@code src/z-type.c}).
     * <p>
     * The result is a displacement, not a position, and its coordinates are routinely
     * negative — one of the few ways a {@link Loc} legitimately leaves the dungeon bounds.
     * <p>
     * Function diff coded on 260830, commented in full on 260930.
     *
     * @param other the other point to work out the difference from this point
     * @return A new location (x1 - x2, y1 - y2).
     */
    public Loc diff(@NotNull Loc other) {
        return new Loc(this.x - other.x, this.y - other.y);
    }

    /**
     * Create a random location with the given spread variables on x and y. Ports
     * {@code rand_loc} ({@code src/z-type.c}).
     * <p>
     * Draws each axis independently, so the result is uniform over the enclosing
     * rectangle, not over a circle around this point. Each axis is
     * {@code RandomValueUtils.randSpread}, the port of the C macro {@code rand_spread} in
     * {@code z-rand.h}, drawn x first and then y. C does not fix that order: its {@code rand_loc}
     * passes both draws as arguments to {@code loc()}, and the order in which C evaluates
     * arguments is unspecified, so no draw order here can be said to match it. A spread of 0 returns the coordinate
     * unchanged and consumes nothing from the random stream: C's {@code Rand_div} returns 0 for a
     * bound of 1 or less before it touches the generator, and {@code RandomValueUtils.randDiv}
     * does the same.
     * <p>
     * A negative spread is refused before either axis is drawn. C does not check it, and what it
     * does depends on the size of the spread. For a spread from -1 down to {@code -0x78000000},
     * the bound {@code 1 + 2 * spread} is negative, and as an unsigned value it is huge, so it
     * trips the {@code assert(m <= 0x10000000)} in {@code Rand_div}. For a spread of
     * {@code -0x78000001} or below, down to {@code Integer.MIN_VALUE}, the {@code int} arithmetic
     * in C overflows, the bound wraps to {@code 0x10000000} or less (1 for
     * {@code Integer.MIN_VALUE}), the assert passes, and C returns a coordinate wrapped by signed
     * overflow, which is undefined behaviour. Java refuses every negative spread alike.
     * <p>
     * A spread so large that the bound passes {@code 0x10000000} (or overflows {@code int} and
     * goes negative) trips the same assert in C, and is refused by
     * {@code RandomValueUtils.randDiv}, but only when its axis is drawn, so an oversized
     * {@code ySpread} is refused after the x draw has already been consumed.
     * <p>
     * Function rand coded on 260830, commented in full on 261201.
     *
     * @param xSpread The x spread value - new value should be between this.x - xSpread and this.x + xSpread
     * @param ySpread The y spread value - new value should be between this.y - ySpread and this.y + ySpread
     * @return A random location where new.x is between this.x - xSpread and this.x + xSpread
     * and new.y is between this.y - ySpread and this.y + ySpread
     * @throws IllegalArgumentException if either spread is negative, or large enough that
     *                                  {@code 1 + 2 * spread} is outside what the generator accepts
     */
    public Loc rand(int xSpread, int ySpread) {
        // Refuse before either draw, so a bad ySpread cannot consume an x draw first.
        if (xSpread < 0 || ySpread < 0) {
            String msg = "Illegal negative value used as part of Loc.rand call. " +
                    "xSpread: " + xSpread + ", ySpread: " + ySpread;
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }
        
        return new Loc(RandomValueUtils.randSpread(x, xSpread), RandomValueUtils.randSpread(y, ySpread));
    }

    /**
     * Returns a new location offset from this location by dx and dy. Ports
     * {@code loc_offset} ({@code src/z-type.c}); equivalent to {@link #sum} with the
     * offset supplied as loose coordinates rather than as a {@link Loc}.
     * <p>
     * Function offset coded on 260830, commented in full on 260930.
     *
     * @param dx The amount that the x coordinate is offset
     * @param dy The amount that the y coordinate is offset
     * @return A new location of the form (x + dx, y + dy)
     */
    public Loc offset(int dx, int dy) {
        return new Loc(x + dx, y + dy);
    }

    /**
     * Returns an independent copy of this location.
     *
     * <p>{@link Loc} is immutable in practice - nothing mutates its coordinates - so a copy is
     * rarely needed. It exists for the callers that copy a whole object graph and want no shared
     * references anywhere in it, rather than because sharing one would be unsafe.
     *
     * <p>C has no counterpart: {@code struct loc} is passed and assigned by value there, so every
     * assignment is already a copy. The result is {@link #equals(Object) equal} to this location
     * but is never the same instance, including when this is the shared {@link #zero}.
     *
     * <p>Function copy coded before 260827, commented in full on 261201.
     *
     * @return a new location with the same coordinates
     */
    public Loc copy() {
        return new Loc(x, y);
    }

    /**
     * Returns the direction of a single step from this location towards {@code finish}. Ports
     * {@code motion_dir} ({@code src/cave.c}).
     *
     * <p>Only the sign of each coordinate difference matters, never its size, so the result is a
     * bearing rather than a route: a caller that wants to travel the whole way re-asks from each
     * new grid. Diagonals are preferred wherever both axes differ, which is what makes the
     * repeated single steps trace the C original's path rather than an L-shaped one.
     *
     * <p>Rows are numbered from the top downwards, as in C, so a {@code finish} with the larger
     * y is to the <em>south</em>.
     *
     * <p>Two locations that are equal yield {@link DirectionEnum#DIR_NONE}, meaning no motion is
     * needed. Note that C gives {@code DIR_NONE} and {@code DIR_TARGET} the same value 5 and so
     * cannot tell them apart; the enum here keeps them as distinct constants, and this method
     * returns only {@code DIR_NONE}.
     *
     * <p>Function motionDir coded before 260828, commented in full on 260828.
     *
     * @param finish the location being moved towards
     * @return the direction of the first step towards {@code finish}, or
     * {@link DirectionEnum#DIR_NONE} if this location is already {@code finish}
     */
    public DirectionEnum motionDir(Loc finish) {
        if (this.equals(finish)) return DirectionEnum.DIR_NONE;

        if (this.getX() == finish.getX()) return this.getY() < finish.getY() ? DirectionEnum.DIR_S
                : DirectionEnum.DIR_N;

        if (this.getY() == finish.getY()) return this.getX() < finish.getX() ? DirectionEnum.DIR_E
                : DirectionEnum.DIR_W;

        if (this.getY() < finish.getY()) return this.getX() < finish.getX() ? DirectionEnum.DIR_SE
                : DirectionEnum.DIR_SW;

        if (this.getY() > finish.getY()) return this.getX() < finish.getX() ? DirectionEnum.DIR_NE
                : DirectionEnum.DIR_NW;

        // C's motion_dir ends with this clause:
        //     /* Paranoia */
        //     return (DIR_NONE);
        // It cannot be reached: once the grids are known to differ in both x and y, one of the
        // two y tests above must hold. It is kept so the method compiles and matches C.
        return DirectionEnum.DIR_NONE;
    }

    /**
     * Returns the approximate distance between this location and {@code grid}. Ports
     * {@code distance} ({@code src/cave-view.c}).
     *
     * <p>The result is a cheap integer approximation to the true Euclidean distance, computed as
     * {@code max(dy, dx) + min(dy, dx) / 2} on the absolute coordinate differences. It is exact
     * along an axis and elsewhere can land on either side of the true figure, because the halving
     * truncates: (6, 8) gives 11 against a true 10, but (3, 3) gives 4 against 4.24 and (5, 5)
     * gives 7 against 7.07. The C original uses it everywhere a distance is compared against a radius
     * or a range, so reproducing the approximation — rather than improving on it with a real
     * hypotenuse — is what keeps the ported ranges matching the game.
     *
     * <p>Halving is done with an arithmetic right shift, exactly as in C. Both operands are
     * absolute values and so never negative, which is what makes the shift and integer division
     * agree; a signed right shift rounds towards negative infinity, not towards zero.
     *
     * <p>The relation is symmetric: {@code a.distance(b)} equals {@code b.distance(a)}, because
     * only the magnitudes of the differences are used. A location's distance from itself is zero.
     *
     * <p>Function distance coded on 260828, commented in full on 261128.
     *
     * @param grid the other location to measure to
     * @return the approximate number of grids between the two locations, never negative
     */
    public int distance(Loc grid) {
        int ay = Math.abs(this.y - grid.y);
        int ax = Math.abs(this.x - grid.x);

        return ay > ax ? ay + (ax >> 1) : ax + (ay >> 1);
    }

    /**
     * Hashes the coordinate pair by multiplying {@code x} by the 32-bit golden-ratio
     * constant (Knuth's multiplicative hashing constant) and adding {@code y}.
     * <p>
     * The constant is odd, so multiplying by it is a bijection modulo 2<sup>32</sup> and
     * no information about {@code x} is lost; its evenly spread bits scatter adjacent
     * columns far apart. That matters because the natural key set here is a dense
     * rectangular block of small coordinates, which is the worst case for the
     * conventional {@code 31 * x + y}: that formula gives {@code (1, 0)} and
     * {@code (0, 31)} the same hash, and dungeon rows run well past 31.
     * <p>
     * Deliberately avoids {@code Objects.hash(x, y)}, which allocates a varargs array and
     * boxes both coordinates on every call. This method allocates nothing, which matters
     * in the level-generation and pathfinding loops that hash grids heavily.
     * <p>
     * Note that {@code 0x9E3779B1} is a negative {@code int} — hex literals may set the
     * sign bit, unlike decimal ones. That is harmless here: the arithmetic wraps modulo
     * 2<sup>32</sup> regardless of sign.
     * <p>
     * C has no equivalent, since {@code struct loc} is never hashed there; this exists only
     * because Java collections need it to agree with {@link #equals(Object)}.
     * <p>
     * Function hashCode coded on 260830, commented in full on 260930.
     *
     * @return a hash code consistent with {@link #equals(Object)}
     * @see #equals(Object)
     */
    @Override
    public int hashCode() {
        return x * 0x9E3779B1 + y;
    }

    /**
     * Intermediate builder for the fluent {@code Loc.row(y).col(x)} idiom, holding the row until the
     * column is supplied. It has no C counterpart; it exists only so the two coordinates are
     * named when a {@link Loc} is built.
     * <p>
     * Class RowBuilder coded on 260830, commented in full on 260930.
     *
     * @author Rowan Crowther
     */
    public static class RowBuilder {
        /**
         * The row (y-coordinate) fixed by {@link Loc#row(int)}, held until {@link #col(int)}
         * completes the location.
         * <p>
         * Field y coded on 260830, commented in full on 260930.
         */
        private int y;

        /**
         * Completes the location by supplying the column, pairing it with the row fixed earlier
         * by {@link Loc#row(int)}. The builder is not consumed, so it may be completed more
         * than once.
         * <p>
         * Function col coded on 260830, commented in full on 260930.
         *
         * @param x the column (x-coordinate)
         * @return the {@link Loc} at the previously-fixed row and this column
         */
        public Loc col(int x) {
            return new Loc(x, y);
        }
    }
}