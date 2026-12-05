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

package uk.co.jackoftradesltd.backend.io.savefiles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Unit tests for {@link SavefileDetails}, the port of C's {@code struct
 * savefile_details} ({@code src/ui-game.h}).
 * <p>
 * Expected values are derived from the C original: {@code got_savefile()} in
 * {@code src/ui-game.c} zero-allocates the enclosing {@code
 * savefile_getter_impl} with {@code mem_zalloc} before populating it, so
 * {@code fnam} and {@code desc} start as {@code NULL} and {@code foff} starts
 * as {@code 0}; the Java port uses empty strings in place of {@code NULL}. The
 * struct itself has no behaviour beyond holding whatever {@code fnam}, {@code
 * desc}, and {@code foff} are set to, so these tests cover the default state,
 * a plain round trip through each setter/getter pair, and the one case where
 * the Java value differs from the default: a {@code null} description, which
 * is C's {@code NULL} {@code desc} for a file that could not be opened.
 * <p>
 * Class SavefileDetailsTest coded on 260915, commented in full on 260915.
 *
 * @author Rowan Crowther
 */
class SavefileDetailsTest {

    @Test
    void defaultConstructorMatchesTheZeroAllocatedCStruct() {
        SavefileDetails details = new SavefileDetails();

        assertEquals("", details.getFileName(), "fnam starts NULL in C; empty string here");
        assertEquals("", details.getDescription(), "desc starts NULL in C; empty string here");
        assertEquals(0, details.getOffset(), "foff starts 0 via mem_zalloc");
    }

    @Test
    void fileNameRoundTripsThroughSetterAndGetter() {
        SavefileDetails details = new SavefileDetails();

        details.setFileName("1.PlayerOne");

        assertEquals("1.PlayerOne", details.getFileName());
    }

    @Test
    void descriptionRoundTripsThroughSetterAndGetter() {
        SavefileDetails details = new SavefileDetails();

        details.setDescription("PlayerOne, the Longbeard Dwarf Warrior");

        assertEquals("PlayerOne, the Longbeard Dwarf Warrior", details.getDescription());
    }

    @Test
    void descriptionAcceptsNullAsCsNullDesc() {
        SavefileDetails details = new SavefileDetails();

        // C: string_make(NULL) returns NULL, so desc is NULL when savefile_get_description() could not open the
        // file, and the picker in ui-game.c then shows "Use %s" with no description. SavefileGetterImpl.gotSavefile
        // passes that null straight to setDescription.
        details.setDescription(null);

        assertNull(details.getDescription(), "desc is NULL in C when the file could not be opened");
    }

    @Test
    void emptyDescriptionIsKeptDistinctFromNull() {
        SavefileDetails details = new SavefileDetails();

        // C: savefile_get_description() returns the (possibly empty) static savefile_desc buffer when the file
        // opened, and string_make("") returns a non-NULL empty string, so the picker prints "Use %s: %s" with an
        // empty description. Only a NULL desc takes the "Use %s" branch.
        details.setDescription("");

        assertEquals("", details.getDescription());
    }

    @Test
    void nullDescriptionCanBeReplacedByALaterEntry() {
        SavefileDetails details = new SavefileDetails();

        // C: got_savefile() frees and re-makes desc on every refill, so a NULL desc from one file does not stick.
        details.setDescription(null);
        details.setDescription("Invalid savefile");

        assertEquals("Invalid savefile", details.getDescription());
    }

    @Test
    void settersTouchOnlyTheirOwnField() {
        SavefileDetails details = new SavefileDetails();

        details.setFileName("2.Bob");
        details.setOffset(2);

        assertEquals("2.Bob", details.getFileName());
        assertEquals(2, details.getOffset());
        assertEquals("", details.getDescription(), "desc untouched by the other two setters");
    }

    @Test
    void offsetSkipsThePlayerPrefixOfTheFileName() {
        SavefileDetails details = new SavefileDetails();

        // C: the picker and list_saves() print fnam + foff, the name past the "<uid>." prefix.
        details.setFileName("1000.Bob");
        details.setOffset(5);

        assertEquals("Bob", details.getFileName().substring(details.getOffset()));
    }

    @Test
    void zeroOffsetShowsTheWholeFileName() {
        SavefileDetails details = new SavefileDetails();

        // C: without SETGID foff is 0, so fnam + foff is the whole name.
        details.setFileName("Bob");

        assertEquals("Bob", details.getFileName().substring(details.getOffset()));
    }

    @Test
    void offsetRoundTripsThroughSetterAndGetter() {
        SavefileDetails details = new SavefileDetails();

        // 2 is what C sets foff to under SETGID for a uid of one digit: strlen("1.") in got_savefile().
        details.setOffset(2);

        assertEquals(2, details.getOffset());
    }
}
