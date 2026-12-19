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

package uk.co.jackoftradesltd.middle.objects.enums;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins {@link ObjectFlagID} against {@code enum object_flag_id} in {@code obj-properties.h}
 * and the {@code streq} chain in {@code parse_object_property_id_type} ({@code obj-init.c}).
 *
 * <p>Expected ordinals count down the C enum (OFID_NONE = 0, OFID_NORMAL, OFID_TIMED,
 * OFID_WIELD = 3); the C enum has no OFID_MAX. Expected tokens are the three strings the C
 * chain compares against ({@code "on effect"}, {@code "timed"}, {@code "on wield"}).
 */
class ObjectFlagIDTest {

    @Test
    void ordinalsMatchCDeclarationOrder() {
        assertEquals(0, ObjectFlagID.OFID_NONE.ordinal());
        assertEquals(1, ObjectFlagID.OFID_NORMAL.ordinal());
        assertEquals(2, ObjectFlagID.OFID_TIMED.ordinal());
        assertEquals(3, ObjectFlagID.OFID_WIELD.ordinal());
        assertEquals(4, ObjectFlagID.values().length);
    }

    @Test
    void everyCToken_resolvesToItsConstant() {
        assertSame(ObjectFlagID.OFID_NORMAL, ObjectFlagID.lookupMethod("on effect"));
        assertSame(ObjectFlagID.OFID_TIMED, ObjectFlagID.lookupMethod("timed"));
        assertSame(ObjectFlagID.OFID_WIELD, ObjectFlagID.lookupMethod("on wield"));
    }

    @Test
    void getIdMethod_returnsTheCToken() {
        assertEquals("", ObjectFlagID.OFID_NONE.getIdMethod());
        assertEquals("on effect", ObjectFlagID.OFID_NORMAL.getIdMethod());
        assertEquals("timed", ObjectFlagID.OFID_TIMED.getIdMethod());
        assertEquals("on wield", ObjectFlagID.OFID_WIELD.getIdMethod());
    }

    @Test
    void getIdMethod_roundTripsEveryConstant() {
        for (ObjectFlagID id : ObjectFlagID.values()) {
            assertSame(id, ObjectFlagID.lookupMethod(id.getIdMethod()));
        }
    }

    /** A property with no {@code id-type:} line keeps C's zero default, OFID_NONE. */
    @Test
    void emptyToken_resolvesToNone() {
        assertSame(ObjectFlagID.OFID_NONE, ObjectFlagID.lookupMethod(""));
    }

    /** C's chain is {@code streq}: exact, case-sensitive, no trimming. These all hit the error branch. */
    @Test
    void unrecognizedTokens_returnNull() {
        assertNull(ObjectFlagID.lookupMethod("On effect"));
        assertNull(ObjectFlagID.lookupMethod("ON EFFECT"));
        assertNull(ObjectFlagID.lookupMethod("on  effect"));
        assertNull(ObjectFlagID.lookupMethod(" timed"));
        assertNull(ObjectFlagID.lookupMethod("timed "));
        assertNull(ObjectFlagID.lookupMethod("wield"));
        assertNull(ObjectFlagID.lookupMethod("on_wield"));
        assertNull(ObjectFlagID.lookupMethod("normal"));
        assertNull(ObjectFlagID.lookupMethod("OFID_WIELD"));
        assertNull(ObjectFlagID.lookupMethod("none"));
    }

    @Test
    void nullToken_returnsNullWithoutThrowing() {
        assertNull(ObjectFlagID.lookupMethod(null));
    }

    /**
     * Every distinct {@code id-type:} value in the real data file is one the C chain accepts, and
     * each of the three C tokens is used (the file has 15 on effect, 6 timed, 17 on wield).
     */
    @Test
    void everyIdTypeInObjectPropertyTxt_resolves() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("lib", "gamedata", "object_property.txt"));
        Set<String> tokens = new TreeSet<>();
        for (String line : lines) {
            if (line.startsWith("id-type:")) {
                String token = line.substring("id-type:".length());
                assertNotNull(ObjectFlagID.lookupMethod(token), "unresolved id-type: " + token);
                tokens.add(token);
            }
        }
        assertEquals(Set.of("on effect", "timed", "on wield"), tokens);
    }

    /**
     * {@code lookupMethod} is the port of C's chain, so it finds the placeholder by its empty text;
     * {@code lookupMethodNoSentinel} is the form C's handler needs, where {@code ""} is refused.
     *
     * <p>Function lookupMethodNoSentinelRefusesTheEmptyToken coded on 261219.
     */
    @Test
    void lookupMethodNoSentinelRefusesTheEmptyToken() {
        assertNull(ObjectFlagID.lookupMethodNoSentinel(""));
        assertNull(ObjectFlagID.lookupMethodNoSentinel(null));
        assertNull(ObjectFlagID.lookupMethodNoSentinel("none"));
        assertNull(ObjectFlagID.lookupMethodNoSentinel("timed "));
        assertSame(ObjectFlagID.OFID_NORMAL, ObjectFlagID.lookupMethodNoSentinel("on effect"));
        assertSame(ObjectFlagID.OFID_TIMED, ObjectFlagID.lookupMethodNoSentinel("timed"));
        assertSame(ObjectFlagID.OFID_WIELD, ObjectFlagID.lookupMethodNoSentinel("on wield"));
    }

    /**
     * {@code lookup} finds a constant by its Java name, with or without the {@code OFID_} prefix and
     * in any case. C has no counterpart, so this pins the port's own behaviour.
     *
     * <p>Function lookupFindsAConstantByName coded on 261219.
     */
    @Test
    void lookupFindsAConstantByName() {
        assertSame(ObjectFlagID.OFID_NONE, ObjectFlagID.lookup("NONE"));
        assertSame(ObjectFlagID.OFID_NORMAL, ObjectFlagID.lookup("NORMAL"));
        assertSame(ObjectFlagID.OFID_TIMED, ObjectFlagID.lookup("timed"));
        assertSame(ObjectFlagID.OFID_WIELD, ObjectFlagID.lookup("OFID_WIELD"));
        assertSame(ObjectFlagID.OFID_WIELD, ObjectFlagID.lookup("ofid_wield"));
    }

    /**
     * Function lookupAnUnknownNameGivesNull coded on 261219.
     */
    @Test
    void lookupAnUnknownNameGivesNull() {
        assertNull(ObjectFlagID.lookup(""));
        assertNull(ObjectFlagID.lookup("on effect"));
        assertNull(ObjectFlagID.lookup("MAX"));
        assertNull(ObjectFlagID.lookup("OFID_"));
        assertNull(ObjectFlagID.lookup(" timed"));
    }

    /**
     * Function lookupNoSentinelRefusesOnlyTheNonePlaceholder coded on 261219.
     */
    @Test
    void lookupNoSentinelRefusesOnlyTheNonePlaceholder() {
        assertNull(ObjectFlagID.lookupNoSentinel("NONE"));
        assertNull(ObjectFlagID.lookupNoSentinel("OFID_NONE"));
        assertNull(ObjectFlagID.lookupNoSentinel("bogus"));
        assertSame(ObjectFlagID.OFID_TIMED, ObjectFlagID.lookupNoSentinel("timed"));
    }
}
