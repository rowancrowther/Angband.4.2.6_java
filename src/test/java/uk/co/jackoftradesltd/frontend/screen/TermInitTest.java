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

package uk.co.jackoftradesltd.frontend.screen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.frontend.screen.enums.Sidebar;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.screen.hooks.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link Term#termInit}, checked against C's {@code term_init} ({@code [C] src/ui-term.c}): it wipes
 * the whole struct with {@code memset}, then sets the size, the key queue, the change bounds,
 * {@code total_erase} and {@code sidebar_mode}. {@link Term} has no getters for these fields, so they
 * are read by reflection.
 *
 * <p>Class TermInitTest coded on 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermInitTest {

    private static final int WIDTH = 12;
    private static final int HEIGHT = 7;

    /**
     * The flags that C's {@code memset} leaves false.
     *
     * <p>Field FALSE_FLAGS coded on 261230, commented in full on 261230.
     */
    private static final List<String> FALSE_FLAGS = List.of("userFlag", "dataFlag", "activeFlag",
            "mappedFlag", "fixedShape", "ickyCorner", "softCursor", "alwaysPict", "higherPict",
            "alwaysText", "neverBored", "neverFrosh", "complexInput");

    /**
     * The pointers that C's {@code memset} leaves null. C's {@code wipe_hook} and {@code text_hook}
     * are not here: {@link Term} has no fields for them, because its {@code outputHook} does both
     * jobs and {@link Term#termInit} always installs one.
     *
     * <p>Field NULL_FIELDS coded on 261230, commented in full on 261230, updated on 261231 when
     * {@link Term} lost its wipe and text hooks.
     */
    private static final List<String> NULL_FIELDS = List.of("user", "data", "tmp", "mem", "initHook",
            "nukeHook", "xtraHook", "cursHook", "bigcursHook", "pictHook", "viewMapHook", "dblhHook");

    /**
     * The numbers that C's {@code memset} leaves 0 and nothing afterwards changes.
     *
     * <p>Field ZERO_FIELDS coded on 261230, commented in full on 261230.
     */
    private static final List<String> ZERO_FIELDS = List.of("offsetX", "offsetY", "saved", "keyXtra");

    private Term term;

    private static Field field(String name) throws Exception {
        Field field = Term.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private Object value(String name) throws Exception {
        return field(name).get(term);
    }

    @BeforeEach
    void buildATwelveBySevenTerm() {
        term = new Term();
        init();
    }

    private void init() {
        term.termInit(WIDTH, HEIGHT, 16, new Screen(new CellGrid(HEIGHT, WIDTH), new ArrayList<>()));
    }

    /**
     * Checks every field that C's {@code memset} clears and nothing afterwards sets.
     *
     * <p>Function assertCleared coded on 261230, commented in full on 261230.
     */
    private void assertCleared() throws Exception {
        for (String name : FALSE_FLAGS) assertFalse((Boolean) value(name), name);
        for (String name : NULL_FIELDS) assertNull(value(name), name);
        for (String name : ZERO_FIELDS) assertEquals(0, value(name), name);
        assertTrue(((Collection<?>) value("keyQueue")).isEmpty(), "keyQueue");
    }

    /**
     * A new terminal has everything the {@code memset} clears.
     *
     * <p>Function aNewTermIsCleared coded on 261230, commented in full on 261230.
     */
    @Test
    void aNewTermIsCleared() throws Exception {
        assertCleared();
    }

    /**
     * The values {@code term_init} sets after the {@code memset}: the size, {@code total_erase} and
     * the sidebar on the left.
     *
     * <p>Function theSizeTotalEraseAndSidebarAreSet coded on 261230, commented in full on 261230.
     */
    @Test
    void theSizeTotalEraseAndSidebarAreSet() throws Exception {
        assertEquals(WIDTH, value("wid"));
        assertEquals(HEIGHT, value("hgt"));
        assertTrue((Boolean) value("totalErase"));
        assertEquals(Sidebar.SIDEBAR_LEFT, value("sidebarMode"));
    }

    /**
     * C's "assume change": every row is marked as changed from column 0 to the last column.
     *
     * <p>Function everyCellStartsMarkedAsChanged coded on 261230, commented in full on 261230.
     */
    @Test
    void everyCellStartsMarkedAsChanged() throws Exception {
        assertEquals(0, value("y1"));
        assertEquals(HEIGHT - 1, value("y2"));
        assertEquals(Collections.nCopies(HEIGHT, 0), value("x1"));
        assertEquals(Collections.nCopies(HEIGHT, WIDTH - 1), value("x2"));
    }

    /**
     * The cursor starts at column 0 of row 0, and is usable.
     *
     * <p>Function theCursorStartsUsableInTheTopLeftCorner coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void theCursorStartsUsableInTheTopLeftCorner() throws Exception {
        TermWin scr = (TermWin) value("scr");

        assertEquals(0, scr.getCx());
        assertEquals(0, scr.getCy());
        assertFalse(scr.getCu());
    }

    /**
     * A second call clears what was set after the first, because the {@code memset} runs every time.
     *
     * <p>Function aSecondCallClearsWhatWasSetSinceTheFirst coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void aSecondCallClearsWhatWasSetSinceTheFirst() throws Exception {
        for (String name : FALSE_FLAGS) field(name).setBoolean(term, true);
        for (String name : ZERO_FIELDS) field(name).setInt(term, 9);
        for (String name : NULL_FIELDS) field(name).set(term, somethingFor(field(name).getType()));

        init();

        assertCleared();
    }

    /**
     * Any non-null value that a field of the given type can hold.
     *
     * <p>Function somethingFor coded on 261230, commented in full on 261230, updated on 261231 to
     * give each hook type its own value.
     *
     * @param type the field's type
     * @return a value to put in the field
     */
    private static Object somethingFor(Class<?> type) {
        if (type == Object.class) return new Object();
        if (type == TermWin.class) return new TermWin();
        if (type == TermData.class) return new TermData();
        if (type == TermInitHook.class) return (TermInitHook) t -> { };
        if (type == TermNukeHook.class) return (TermNukeHook) t -> { };
        if (type == TermEventHook.class) return new TermXtraWin();
        if (type == TermCursorHook.class) return new TermCursorWin();
        if (type == TermPictHook.class) return new TermPictWin();
        if (type == TermViewMapHook.class) return new TermViewMapWin();
        if (type == TermDoubleHeightHook.class) return new TermDoubleHeightWin();
        throw new IllegalArgumentException("no value for a field of type " + type);
    }
}
