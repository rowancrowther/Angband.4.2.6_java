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

package uk.co.jackoftradesltd.middle.numerics;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link Random#equals(Object)} and {@link Random#hashCode()}.
 *
 * <p>C has no function that compares two {@code random_value} structs, so there is no C result to copy. The
 * expectations come from the Javadoc contract: two values are equal when the resolved base, dice and sides, the
 * level bonus, both negation flags and the unresolved base and sides text all match, and equal values hash alike.
 *
 * <p>Class RandomEqualityTest coded on 261203, commented in full on 261203.
 *
 * @author Rowan Crowther
 */
class RandomEqualityTest {

    @Test
    @DisplayName("two values parsed from the same text are equal and hash alike")
    void sameTextIsEqual() {
        assertAll(
                () -> assertEquals(Random.parseStr("2d6M3"), Random.parseStr("2d6M3")),
                () -> assertEquals(Random.parseStr("2d6M3").hashCode(), Random.parseStr("2d6M3").hashCode()));
    }

    @Test
    @DisplayName("a value equals itself, never null and never another type")
    void identityNullAndType() {
        Random r = Random.parseStr("1d4");

        assertAll(
                () -> assertEquals(r, r),
                () -> assertNotEquals(null, r),
                () -> assertNotEquals("1d4", r));
    }

    @Test
    @DisplayName("the dice, the sides, the flat base and the level bonus each matter")
    void everyTermMatters() {
        Random r = Random.parseStr("5+2d6M3");

        assertAll(
                () -> assertNotEquals(r, Random.parseStr("5+3d6M3")),
                () -> assertNotEquals(r, Random.parseStr("5+2d8M3")),
                () -> assertNotEquals(r, Random.parseStr("6+2d6M3")),
                () -> assertNotEquals(r, Random.parseStr("5+2d6M4")));
    }

    @Test
    @DisplayName("the constructor and the parser agree for the same terms")
    void constructorMatchesParser() {
        assertEquals(new Random(0, 0, 1, 4, false), Random.parseStr("1d4"));
    }

    @Test
    @DisplayName("the negation flag matters")
    void negationMatters() {
        Random plain = Random.parseStr("1d4");
        Random flagged = Random.parseStr("1d4");
        flagged.setToNegate(true);

        assertNotEquals(plain, flagged);
    }

    @Test
    @DisplayName("a copy equals the value it was made from")
    void copyIsEqual() {
        Random r = Random.parseStr("5+2d6M3");

        assertAll(
                () -> assertEquals(r, r.copy()),
                () -> assertEquals(r.hashCode(), r.copy().hashCode()));
    }
}
