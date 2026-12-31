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
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.screen.hooks.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link Term}'s setters. C front ends assign these members of {@code struct term} directly
 * ({@code [C] src/ui-term.h}), so each setter stores exactly what it is given. {@link Term} has no
 * getters for most of them, so they are read by reflection.
 *
 * <p>Class TermSettersTest coded on 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermSettersTest {

    private Term term;

    private Object value(String name) throws Exception {
        Field field = Term.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(term);
    }

    @BeforeEach
    void buildATerm() {
        term = new Term();
        term.termInit(12, 7, 16, new Screen(new CellGrid(7, 12), new ArrayList<>()));
    }

    /**
     * Each flag can be switched on and off again.
     *
     * <p>Function theFlagSettersStoreWhatTheyAreGiven coded on 261231, commented in full on 261231.
     */
    @Test
    void theFlagSettersStoreWhatTheyAreGiven() throws Exception {
        for (boolean on : new boolean[]{true, false}) {
            term.setSoftCursor(on);
            term.setHigherPict(on);
            term.setComplexInput(on);

            assertEquals(on, value("softCursor"));
            assertEquals(on, value("higherPict"));
            assertEquals(on, value("complexInput"));
        }
    }

    /**
     * Each hook setter stores the object given in its own field.
     *
     * <p>Function theHookSettersStoreTheHookGiven coded on 261231, commented in full on 261231.
     */
    @Test
    void theHookSettersStoreTheHookGiven() throws Exception {
        TermEventHook xtra = new TermXtraWin();
        TermCursorHook curs = new TermCursorWin();
        TermCursorHook bigcurs = new TermCursorWin();
        TermPictHook pict = new TermPictWin();
        TermDoubleHeightHook dblh = new TermDoubleHeightWin();
        TermViewMapHook viewMap = new TermViewMapWin();

        term.setXtraHook(xtra);
        term.setCursHook(curs);
        term.setBigcursHook(bigcurs);
        term.setPictHook(pict);
        term.setDblhHook(dblh);
        term.setViewMapHook(viewMap);

        assertSame(xtra, value("xtraHook"));
        assertSame(curs, value("cursHook"));
        assertSame(bigcurs, value("bigcursHook"));
        assertSame(pict, value("pictHook"));
        assertSame(dblh, value("dblhHook"));
        assertSame(viewMap, value("viewMapHook"));

        term.setDblhHook(null);
        assertNull(value("dblhHook"));
    }

    /**
     * {@code data} is null after {@code term_init} and holds what the front end assigns afterwards.
     *
     * <p>Function theTermDataIsWhatWasSet coded on 261231, commented in full on 261231.
     */
    @Test
    void theTermDataIsWhatWasSet() {
        assertNull(term.getTermData());

        TermData data = new TermData();
        term.setData(data);

        assertSame(data, term.getTermData());
    }
}
