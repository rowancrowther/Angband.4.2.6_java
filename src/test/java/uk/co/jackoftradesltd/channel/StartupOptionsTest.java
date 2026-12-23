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

package uk.co.jackoftradesltd.channel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What {@link StartupOptions} holds, and the list copy it makes as it is built. C has no such
 * record, only the separate variables its {@code main()} fills, so these pin the contract the
 * record's Javadoc states: each setting kept apart, in one immutable value both threads can hold.
 *
 * <p>Class StartupOptionsTest coded on 261223, commented in full on 261223.
 */
class StartupOptionsTest {

    /**
     * Builds a record around the given module list, with every other component at a fixed value.
     *
     * <p>Function withModules coded on 261223, commented in full on 261223.
     *
     * @param modules the list to hand to the constructor
     * @return the record built from it
     */
    private static StartupOptions withModules(List<String> modules) {
        return new StartupOptions(false, false, false, false, "", "", modules);
    }

    /**
     * The other six components are kept as given, each under its own name. Both {@code -c} and
     * {@code -n} can be set at once, as C keeps {@code select_game} and {@code new_game} apart and
     * only chooses between them when it calls {@code play_game()}; the name is not capitalised,
     * shortened or sanitised.
     *
     * <p>Function theOtherComponentsAreKeptAsGiven coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("the other components are kept as given")
    void theOtherComponentsAreKeptAsGiven() {
        String name = "../a name longer than PLAYER_NAME_LEN allows";
        StartupOptions options =
                new StartupOptions(true, true, false, true, name, "sdl", List.of());

        assertTrue(options.selectSavefile());
        assertTrue(options.startNewCharacter());
        assertFalse(options.resurrectDeadCharacter());
        assertTrue(options.requestGraphicsMode());
        assertEquals(name, options.useSpecificCharacter());
        assertEquals("sdl", options.useSoundModule());
    }

    /**
     * The record keeps what it was given at construction, not a view of the caller's list.
     *
     * <p>Function aLaterChangeToTheCallersListDoesNotReachTheRecord coded on 261223, commented in
     * full on 261223.
     */
    @Test
    @DisplayName("a later change to the caller's list does not reach the record")
    void aLaterChangeToTheCallersListDoesNotReachTheRecord() {
        List<String> modules = new ArrayList<>(List.of("gcu"));
        StartupOptions options = withModules(modules);

        modules.add("x11");

        assertEquals(List.of("gcu"), options.useModuleSystem());
    }

    /**
     * Whoever holds the record cannot change it through the accessor.
     *
     * <p>Function theListCannotBeChangedThroughTheAccessor coded on 261223, commented in full on
     * 261223.
     */
    @Test
    @DisplayName("the list cannot be changed through the accessor")
    void theListCannotBeChangedThroughTheAccessor() {
        List<String> held = withModules(new ArrayList<>(List.of("gcu"))).useModuleSystem();

        assertThrows(UnsupportedOperationException.class, () -> held.add("x11"));
    }

    /**
     * An empty list, which is what {@code Main.main} passes, is accepted and stays empty.
     *
     * <p>Function anEmptyListIsAccepted coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("an empty list is accepted")
    void anEmptyListIsAccepted() {
        assertEquals(List.of(), withModules(new ArrayList<>()).useModuleSystem());
    }

    /**
     * A {@code null} list, and a list holding a {@code null} element, are both refused.
     *
     * <p>Function aNullListOrElementIsRefused coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a null list or a null element is refused")
    void aNullListOrElementIsRefused() {
        List<String> nullElement = Arrays.asList("gcu", null);

        assertThrows(NullPointerException.class, () -> withModules(null));
        assertThrows(NullPointerException.class, () -> withModules(nullElement));
    }
}
