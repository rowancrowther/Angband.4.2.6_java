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

package uk.co.jackoftradesltd.channel.parser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins {@link DataFileParseException}. C has no exception type: {@code run_parser()}
 * ({@code datafile.c}) reports bad data and quits, so what is pinned here is that the failure
 * is unchecked and keeps the thrower's description untouched.
 */
class DataFileParseExceptionTest {
    @Test
    void keepsTheMessageExactlyAndTakesNoCause() {
        String message = "Monster at line: 3 of file: monster.txt has an unknown base 'x'\n";
        DataFileParseException e = new DataFileParseException(message);

        assertEquals(message, e.getMessage());
        assertNull(e.getCause());
    }

    @Test
    void isUncheckedSoNoCallerHasToHandleIt() {
        assertInstanceOf(RuntimeException.class, new DataFileParseException("bad"));
    }
}
