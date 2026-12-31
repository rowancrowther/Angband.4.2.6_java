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

package uk.co.jackoftradesltd.frontend.screen.enums;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link TermXtraEventEnum}, checked against the {@code TERM_XTRA_*} defines in
 * {@code [C] ui-term.h}.
 *
 * <p>Class TermXtraEventEnumTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
class TermXtraEventEnumTest {

    /**
     * The constants are the twelve actions C defines, in C's order, with none missing and none
     * extra. Several have no Java user yet, so the compiler would not notice one being removed.
     *
     * <p>Function theConstantsAreCsTwelveActions coded on 261231, commented in full on 261231.
     */
    @Test
    void theConstantsAreCsTwelveActions() {
        assertEquals(
                List.of("TERM_XTRA_EVENT", "TERM_XTRA_FLUSH", "TERM_XTRA_CLEAR", "TERM_XTRA_SHAPE",
                        "TERM_XTRA_FROSH", "TERM_XTRA_FRESH", "TERM_XTRA_NOISE", "TERM_XTRA_BORED",
                        "TERM_XTRA_REACT", "TERM_XTRA_ALIVE", "TERM_XTRA_LEVEL", "TERM_XTRA_DELAY"),
                Arrays.stream(TermXtraEventEnum.values()).map(Enum::name).toList());
    }
}
