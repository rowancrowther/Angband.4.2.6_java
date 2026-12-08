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

package uk.co.jackoftradesltd.middle.effect;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests {@link Earthquake#lookup(String)} against the {@code EF_EARTHQUAKE} case of
 * {@code effect_subtype} in {@code effects.c}.
 *
 * <p>C compares the sub-type name with {@code streq} and gives 1 for {@code TARGETED}, 0 for
 * {@code NONE} and -1 for anything else; {@code effect_handler_EARTHQUAKE} in
 * {@code effect-handler-attack.c} then treats any non-zero value as targeted. Those two ints are
 * the expected ordinals here, restated by hand and checked against the C source when it is present,
 * so neither is taken from {@code Earthquake.java}.
 *
 * <p>The accepted deviations (case-insensitive match, optional {@code QUAKE_} prefix, a null name
 * giving null) are pinned as such, so a later change to any of them has to be deliberate. A
 * refused name gives {@code null} where C gives -1.
 *
 * <p>Class EarthquakeTest coded and commented in full on 261207.
 *
 * @author Rowan Crowther
 */
class EarthquakeTest {

    private static final Path C_SOURCE = Path.of("/home/rowan/Desktop/Angband-4.2.6/src/effects.c");

    @Test
    @DisplayName("the C source still maps TARGETED to 1 and NONE to 0")
    void cSourceStillGivesTheTwoValues() throws IOException {
        assumeTrue(Files.exists(C_SOURCE), "C source not present");
        String text = Files.readString(C_SOURCE);
        int start = text.indexOf("case EF_EARTHQUAKE:");
        int end = text.indexOf("case EF_GLYPH:", start);
        String block = text.substring(start, end);

        assertTrue(block.contains("streq(type, \"TARGETED\")"), block);
        assertTrue(block.matches("(?s).*TARGETED.*return 1;.*NONE.*return 0;.*"), block);
    }

    @Test
    @DisplayName("there are exactly two constants, in C's order, so the ordinal is C's int")
    void ordinalsAreCsInts() {
        assertEquals(2, Earthquake.values().length);
        assertEquals(0, Earthquake.QUAKE_NONE.ordinal());
        assertEquals(1, Earthquake.QUAKE_TARGETED.ordinal());
    }

    @Test
    @DisplayName("the two names C accepts find their constants")
    void theBareNamesFind() {
        assertSame(Earthquake.QUAKE_TARGETED, Earthquake.lookup("TARGETED"));
        assertSame(Earthquake.QUAKE_NONE, Earthquake.lookup("NONE"));
    }

    @Test
    @DisplayName("accepted 261207: lower and mixed case find, where C's streq refuses")
    void caseIsIgnored() {
        assertSame(Earthquake.QUAKE_TARGETED, Earthquake.lookup("targeted"));
        assertSame(Earthquake.QUAKE_TARGETED, Earthquake.lookup("tArGeTeD"));
        assertSame(Earthquake.QUAKE_NONE, Earthquake.lookup("none"));
        assertSame(Earthquake.QUAKE_NONE, Earthquake.lookup("None"));
    }

    @Test
    @DisplayName("accepted 261207: the QUAKE_ prefix is optional, where C refuses the prefixed form")
    void thePrefixIsOptional() {
        assertSame(Earthquake.QUAKE_TARGETED, Earthquake.lookup("QUAKE_TARGETED"));
        assertSame(Earthquake.QUAKE_NONE, Earthquake.lookup("QUAKE_NONE"));
        assertSame(Earthquake.QUAKE_TARGETED, Earthquake.lookup("quake_targeted"));
        assertSame(Earthquake.QUAKE_NONE, Earthquake.lookup("Quake_None"));
    }

    @Test
    @DisplayName("every constant is found by its own name")
    void everyConstantFindsItself() {
        for (Earthquake e : Earthquake.values()) {
            assertSame(e, Earthquake.lookup(e.name()));
        }
    }

    @Test
    @DisplayName("names C gives -1 for, and that are not the accepted spellings, are refused")
    void otherNamesGiveNull() {
        assertNull(Earthquake.lookup(""));
        assertNull(Earthquake.lookup("MAX"));
        assertNull(Earthquake.lookup("FIRE"));
        assertNull(Earthquake.lookup("TARGET"));
        assertNull(Earthquake.lookup("TARGETEDX"));
        assertNull(Earthquake.lookup("NONENONE"));
        assertNull(Earthquake.lookup("QUAKE_"));
        assertNull(Earthquake.lookup("QUAKE_MAX"));
        assertNull(Earthquake.lookup("QUAKE__NONE"));
        assertNull(Earthquake.lookup("QUAKE_QUAKE_NONE"));
    }

    @Test
    @DisplayName("blanks are not trimmed, as C's streq does not trim")
    void blanksAreNotTrimmed() {
        assertNull(Earthquake.lookup(" TARGETED"));
        assertNull(Earthquake.lookup("TARGETED "));
        assertNull(Earthquake.lookup("NONE\t"));
        assertNull(Earthquake.lookup(" "));
    }

    @Test
    @DisplayName("a numeric sub-type is not read as a number here (accepted 261025), so it is refused")
    void numbersAreNotRead() {
        assertNull(Earthquake.lookup("0"));
        assertNull(Earthquake.lookup("1"));
    }

    @Test
    @DisplayName("accepted: a null name gives null, where C would crash")
    void nullGivesNull() {
        assertNull(Earthquake.lookup(null));
    }

    @Test
    @DisplayName("the match does not depend on the default locale")
    void localeDoesNotMatter() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertSame(Earthquake.QUAKE_TARGETED, Earthquake.lookup("targeted"));
            assertSame(Earthquake.QUAKE_NONE, Earthquake.lookup("none"));
            assertSame(Earthquake.QUAKE_NONE, Earthquake.lookup("quake_none"));
        } finally {
            Locale.setDefault(saved);
        }
    }
}
