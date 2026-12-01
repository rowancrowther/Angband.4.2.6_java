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
import org.junit.jupiter.api.Test;

import java.util.Comparator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link PointSet}, the port of the C source's grid collection
 * ({@code struct point_set} in {@code z-type.c}).
 *
 * <p>Despite the name this is a bag rather than a set - it is backed by an
 * {@link java.util.ArrayList} and admits duplicates - so the tests pin that explicitly
 * rather than assuming set semantics from the type name. What it does provide is
 * <em>value</em> membership: {@link PointSet#contains} goes through {@link Loc#equals}, so a
 * grid put in as one instance is found again as an equal but distinct one. That is the
 * property callers actually depend on, since locations are freshly constructed on almost
 * every step of level generation.
 *
 * @author Rowan Crowther
 */
class PointSetTest {

    /**
     * The collection under test, empty at the start of every test.
     */
    private PointSet points;

    @BeforeEach
    void setUp() {
        points = new PointSet();
    }

    @Test
    void aFreshSetIsEmpty() {
        assertEquals(0, points.size());
        assertFalse(points.contains(Loc.row(1).col(1)));
    }

    @Test
    void anAddedGridIsFoundAgain() {
        points.add(Loc.row(3).col(5));

        assertTrue(points.contains(Loc.row(3).col(5)));
        assertEquals(1, points.size());
    }

    @Test
    void membershipIsByValueNotIdentity() {
        // The grid searched for is a different instance from the one stored - which is the
        // normal case, since level generation builds a fresh Loc at every step.
        points.add(Loc.row(3).col(5));

        assertTrue(points.contains(Loc.row(3).col(5)));
    }

    @Test
    void aGridThatWasNeverAddedIsNotFound() {
        points.add(Loc.row(3).col(5));

        assertFalse(points.contains(Loc.row(3).col(6)));
        assertFalse(points.contains(Loc.row(4).col(5)));
    }

    @Test
    void transposedCoordinatesAreADifferentGrid() {
        points.add(Loc.row(3).col(5));

        assertFalse(points.contains(Loc.row(5).col(3)));
    }

    @Test
    void severalGridsAreAllHeldAtOnce() {
        points.add(Loc.row(1).col(1));
        points.add(Loc.row(2).col(2));
        points.add(Loc.row(3).col(3));

        assertEquals(3, points.size());
        assertTrue(points.contains(Loc.row(1).col(1)));
        assertTrue(points.contains(Loc.row(2).col(2)));
        assertTrue(points.contains(Loc.row(3).col(3)));
    }

    @Test
    void addingTheSameGridTwiceStoresItTwice() {
        // A bag, not a set, despite the name - a caller counting members must dedupe first.
        points.add(Loc.row(3).col(5));
        points.add(Loc.row(3).col(5));

        assertEquals(2, points.size());
        assertTrue(points.contains(Loc.row(3).col(5)));
    }

    @Test
    void everyGridSurvivesPastCsGrowthPoints() {
        // C doubles its array whenever n reaches allocated; the sizes around common initial
        // sizes (1, 2, 4, 8, 16 ...) are where a hand-grown array would lose members.
        for (int i = 0; i < 100; i++) {
            points.add(Loc.row(i).col(i + 1));
            assertEquals(i + 1, points.size());
        }

        for (int i = 0; i < 100; i++) {
            assertTrue(points.contains(Loc.row(i).col(i + 1)));
        }
        assertFalse(points.contains(Loc.row(100).col(101)));
    }

    @Test
    void theOriginIsAnOrdinaryMember() {
        points.add(Loc.zero);

        assertTrue(points.contains(Loc.row(0).col(0)));
        assertEquals(1, points.size());
    }

    @Test
    void negativeCoordinatesAreHeldLikeAnyOther() {
        points.add(Loc.row(-2).col(-7));

        assertTrue(points.contains(Loc.row(-2).col(-7)));
        assertFalse(points.contains(Loc.row(2).col(7)));
    }

    // ---- get: the port of C's direct reads of ps->pts[i] ----

    @Test
    void getReturnsTheGridsInTheOrderTheyWereAdded() {
        points.add(Loc.row(4).col(1));
        points.add(Loc.row(2).col(8));
        points.add(Loc.row(7).col(3));

        assertEquals(Loc.row(4).col(1), points.get(0));
        assertEquals(Loc.row(2).col(8), points.get(1));
        assertEquals(Loc.row(7).col(3), points.get(2));
    }

    @Test
    void getReturnsEachCopyOfADuplicateAtItsOwnPosition() {
        points.add(Loc.row(3).col(5));
        points.add(Loc.row(1).col(1));
        points.add(Loc.row(3).col(5));

        assertEquals(Loc.row(3).col(5), points.get(0));
        assertEquals(Loc.row(1).col(1), points.get(1));
        assertEquals(Loc.row(3).col(5), points.get(2));
    }

    /**
     * C's {@code light_room} loops {@code for (i = 0; i < ps->n; i++)} and appends to the set
     * inside the loop, so the bound is re-read on every pass and the grids it adds are visited
     * too. Here each grid adds its right-hand neighbour until column 5, so one starting grid
     * grows into six.
     */
    @Test
    void anIndexedLoopVisitsGridsAddedWhileItRuns() {
        points.add(Loc.row(0).col(0));

        for (int i = 0; i < points.size(); i++) {
            Loc grid = points.get(i);
            if (grid.getX() < 5) {
                points.add(Loc.row(0).col(grid.getX() + 1));
            }
        }

        assertEquals(6, points.size());
        assertEquals(Loc.row(0).col(5), points.get(5));
    }

    @Test
    void theLastValidIndexIsNotAnError() {
        points.add(Loc.row(1).col(1));
        points.add(Loc.row(2).col(2));

        assertEquals(Loc.row(2).col(2), points.get(points.size() - 1));
    }

    /**
     * C's {@code ps->pts[i]} is unchecked: an index at or past {@code n} reads a slot nobody has
     * written, and one outside the array is undefined behaviour. Java refuses every index outside
     * {@code 0} to {@code size() - 1} with an {@link IndexOutOfBoundsException} that names it.
     * Covers the empty set, one below the range, the first past the end and one beyond that.
     */
    @Test
    void anIndexOutsideTheSetIsRefusedHereWhereCCrashes() {
        IndexOutOfBoundsException onEmpty = assertThrows(IndexOutOfBoundsException.class,
                () -> points.get(0));
        assertTrue(onEmpty.getMessage().contains("PointSet.get(0)"), onEmpty.getMessage());

        points.add(Loc.row(1).col(1));
        points.add(Loc.row(2).col(2));

        IndexOutOfBoundsException below = assertThrows(IndexOutOfBoundsException.class,
                () -> points.get(-1));
        assertTrue(below.getMessage().contains("PointSet.get(-1)"), below.getMessage());

        IndexOutOfBoundsException atSize = assertThrows(IndexOutOfBoundsException.class,
                () -> points.get(2));
        assertTrue(atSize.getMessage().contains("PointSet.get(2)"), atSize.getMessage());

        IndexOutOfBoundsException beyond = assertThrows(IndexOutOfBoundsException.class,
                () -> points.get(3));
        assertTrue(beyond.getMessage().contains("PointSet.get(3)"), beyond.getMessage());
    }

    // ---- sort: the port of C's sort(targets->pts, ...) in target_get_monsters ----

    /**
     * Orders by the approximate distance from the origin, standing in for C's
     * {@code cmp_distance}, which orders by distance from the player.
     */
    private static final Comparator<Loc> BY_DISTANCE_FROM_ORIGIN =
            Comparator.comparingInt(grid -> grid.distance(Loc.zero));

    @Test
    void sortReordersTheSetByTheComparator() {
        points.add(Loc.row(0).col(9));
        points.add(Loc.row(0).col(2));
        points.add(Loc.row(0).col(5));

        points.sort(BY_DISTANCE_FROM_ORIGIN);

        assertEquals(Loc.row(0).col(2), points.get(0));
        assertEquals(Loc.row(0).col(5), points.get(1));
        assertEquals(Loc.row(0).col(9), points.get(2));
    }

    @Test
    void sortKeepsEveryGridIncludingDuplicates() {
        points.add(Loc.row(0).col(9));
        points.add(Loc.row(0).col(2));
        points.add(Loc.row(0).col(9));

        points.sort(BY_DISTANCE_FROM_ORIGIN);

        assertEquals(3, points.size());
        assertEquals(Loc.row(0).col(2), points.get(0));
        assertEquals(Loc.row(0).col(9), points.get(1));
        assertEquals(Loc.row(0).col(9), points.get(2));
        assertTrue(points.contains(Loc.row(0).col(9)));
    }

    /**
     * Two grids at the same distance keep the order they had before the sort. C's {@code qsort}
     * leaves that order unspecified, so this pins Java's stable sort, not a C promise.
     */
    @Test
    void gridsThatCompareEqualKeepTheirPriorOrder() {
        points.add(Loc.row(0).col(3));
        points.add(Loc.row(3).col(0));
        points.add(Loc.row(0).col(1));

        points.sort(BY_DISTANCE_FROM_ORIGIN);

        assertEquals(Loc.row(0).col(1), points.get(0));
        assertEquals(Loc.row(0).col(3), points.get(1));
        assertEquals(Loc.row(3).col(0), points.get(2));
    }

    @Test
    void sortingAnEmptySetIsNotAnError() {
        points.sort(BY_DISTANCE_FROM_ORIGIN);

        assertEquals(0, points.size());
    }

    /**
     * A comparator written from C's {@code cmp_distance} ({@code target.c}) for a player at
     * x 10, y 10: the absolute differences {@code kx} and {@code ky} give a double distance of
     * {@code kx + kx + ky} when {@code kx > ky}, otherwise {@code ky + ky + kx}, and the result
     * is -1, 0 or 1.
     */
    private static final Comparator<Loc> CMP_DISTANCE_FROM_10_10 = (a, b) -> {
        int da = doubleDistanceFrom10x10(a);
        int db = doubleDistanceFrom10x10(b);
        return Integer.compare(da, db);
    };

    private static int doubleDistanceFrom10x10(Loc grid) {
        int kx = Math.abs(grid.getX() - 10);
        int ky = Math.abs(grid.getY() - 10);
        return kx > ky ? kx + kx + ky : ky + ky + kx;
    }

    /**
     * Expected values worked by hand from C's {@code cmp_distance}, player at x 10, y 10:
     * (x 13, y 11) has kx 3, ky 1 so 7; (x 13, y 10) has 3, 0 so 6; (x 10, y 14) has 0, 4 so 8;
     * (x 8, y 9) has 2, 1 so 5. The order is therefore 5, 6, 7, 8. {@link Loc#distance} would
     * give 3, 3, 4, 2 and leave the first two in insertion order, so this also pins that the
     * set applies whatever comparator it is handed.
     */
    @Test
    void sortByCsDoubleDistanceSeparatesGridsThatLocDistanceTies() {
        points.add(Loc.row(11).col(13));
        points.add(Loc.row(10).col(13));
        points.add(Loc.row(14).col(10));
        points.add(Loc.row(9).col(8));

        points.sort(CMP_DISTANCE_FROM_10_10);

        assertEquals(Loc.row(9).col(8), points.get(0));
        assertEquals(Loc.row(10).col(13), points.get(1));
        assertEquals(Loc.row(11).col(13), points.get(2));
        assertEquals(Loc.row(14).col(10), points.get(3));
    }

    @Test
    void sortingASingleGridIsNotAnError() {
        points.add(Loc.row(2).col(2));

        points.sort(BY_DISTANCE_FROM_ORIGIN);

        assertEquals(1, points.size());
        assertEquals(Loc.row(2).col(2), points.get(0));
    }

    /**
     * {@link Loc} has no natural order, so a null comparator makes {@link java.util.ArrayList}
     * fall back to one and fail as soon as two grids must be compared. With fewer than two
     * grids nothing is compared and nothing throws. C's {@code qsort} would crash calling a null
     * function pointer for any n of 2 or more.
     */
    @Test
    void aNullComparatorFailsOnlyWhenTwoGridsMustBeCompared() {
        points.sort(null);
        points.add(Loc.row(1).col(1));
        points.sort(null);

        points.add(Loc.row(2).col(2));
        assertThrows(ClassCastException.class, () -> points.sort(null));
    }
}
