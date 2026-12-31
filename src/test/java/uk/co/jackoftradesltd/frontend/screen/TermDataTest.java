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

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.screen.hooks.*;

import javax.swing.*;
import java.awt.*;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * {@link TermData#getTerm}, {@link TermData#setWindow}, {@link TermData#getWindow} and
 * {@link TermData#dispose} - all straight field access in C ({@code td->t}, {@code td->w},
 * {@code [C] src/win/win-term.h}) except {@link TermData#dispose}, which has no C counterpart
 * of its own: it extracts the one per-window step - {@code DestroyWindow(data[i].w)} - from
 * the shutdown loop in C's {@code hook_quit} ({@code [C] src/main-win.c}).
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermDataTest {

    /**
     * Skips the calling test on a machine with no display. Only the tests that build a
     * {@link Window} call it, so the rest run anywhere.
     *
     * <p>Function requireADisplay coded before 261230, updated and commented in full on 261230.
     */
    private static void requireADisplay() {
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: Window is a JFrame");
    }

    /**
     * {@link TermData#getTerm} returns exactly the {@link Term} it was linked to, the same
     * identity C keeps by embedding {@code term t;} in {@code term_data} rather than pointing
     * to a copy.
     */
    @Test
    void getTermReturnsTheLinkedTerm() {
        Term term = new Term();
        TermData termData = new TermData();

        termData.termDataLink(term);

        assertSame(term, termData.getTerm());
    }

    /**
     * {@code termDataLink(null)} builds its own {@link Term} - {@link TermData#getTerm} must
     * hand back that same instance, not {@code null}.
     */
    @Test
    void getTermReturnsTheSelfBuiltTermWhenLinkedWithNull() {
        TermData termData = new TermData();

        termData.termDataLink(null);

        assertNotNull(termData.getTerm());
    }

    /**
     * Reads one of {@link Term}'s private fields, the way {@code term_data_link}
     * ({@code [C] src/main-win.c}) leaves them - {@code soft_cursor}, {@code complex_input}
     * and {@code higher_pict} have no public getters, so this is the only way to check what
     * {@link TermData#termDataLink} wrote without adding test-only API to {@link Term} itself.
     *
     * @param term the term to read
     * @param name the field's name
     * @return the field's value
     * @throws Exception if the field cannot be reached
     */
    private static Object termField(Term term, String name) throws Exception {
        Field field = Term.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(term);
    }

    /**
     * {@link TermData#termDataLink} enables soft-cursor, complex-input and higher-pict on the
     * linked {@link Term}, the port of {@code t->soft_cursor}, {@code t->complex_input} and
     * {@code t->higher_pict} all being set {@code true} in {@code term_data_link}
     * ({@code [C] src/main-win.c}).
     */
    @Test
    void termDataLinkEnablesSoftCursorComplexInputAndHigherPict() throws Exception {
        Term term = new Term();
        TermData termData = new TermData();

        termData.termDataLink(term);

        assertTrue((Boolean) termField(term, "softCursor"), "soft_cursor");
        assertTrue((Boolean) termField(term, "complexInput"), "complex_input");
        assertTrue((Boolean) termField(term, "higherPict"), "higher_pict");
    }

    /**
     * {@link TermData#termDataLink} leaves the double-height hook {@code null} - the port of
     * {@code t->dblh_hook = NULL;} in {@code term_data_link} ({@code [C] src/main-win.c}). The
     * Windows front end never installs one at link time; C only wires one up later, elsewhere
     * in that file, conditionally on the "overdraw" graphics setting. This is the boundary a
     * prior version of the port got wrong by wiring the shared hook in here instead.
     */
    @Test
    void termDataLinkLeavesTheDoubleHeightHookNull() throws Exception {
        Term term = new Term();
        TermData termData = new TermData();

        termData.termDataLink(term);

        assertNull(termField(term, "dblhHook"), "dblh_hook");
    }

    /**
     * The linked terminal is 80 columns by 24 rows, the size {@code init_windows}
     * ({@code [C] src/main-win.c}) gives the main window before {@code term_data_link} passes it to
     * {@code term_init}. The last cell takes the cursor and the cells past it are refused.
     *
     * <p>Function termDataLinkGivesTheTermEightyColumnsByTwentyFourRows coded on 261230, commented in
     * full on 261230.
     */
    @Test
    void termDataLinkGivesTheTermEightyColumnsByTwentyFourRows() {
        TermData termData = new TermData();

        termData.termDataLink(null);
        Term term = termData.getTerm();

        assertEquals(0, term.gotoXY(79, 23));
        assertEquals(-1, term.gotoXY(80, 23));
        assertEquals(-1, term.gotoXY(79, 24));
    }

    /**
     * The cursor, big-cursor and picture hooks are installed, as C's {@code term_data_link}
     * ({@code [C] src/main-win.c}) sets {@code curs_hook}, {@code bigcurs_hook} and
     * {@code pict_hook}. The two cursor hooks are separate objects, because C gives them separate
     * functions, {@code Term_curs_win} and {@code Term_bigcurs_win}.
     *
     * <p>Function termDataLinkInstallsTheCursorAndPictureHooks coded on 261231, commented in full on
     * 261231. It replaces a test that expected one shared {@link TermXtraWin}.
     */
    @Test
    void termDataLinkInstallsTheCursorAndPictureHooks() throws Exception {
        Term term = new Term();
        TermData termData = new TermData();

        termData.termDataLink(term);

        assertInstanceOf(TermCursorWin.class, termField(term, "cursHook"), "curs_hook");
        assertInstanceOf(TermCursorWin.class, termField(term, "bigcursHook"), "bigcurs_hook");
        assertNotSame(termField(term, "cursHook"), termField(term, "bigcursHook"),
                "curs_hook and bigcurs_hook are separate objects");
        assertInstanceOf(TermPictWin.class, termField(term, "pictHook"), "pict_hook");
    }

    /**
     * The map-view hook is installed, as {@code term_data_link} ({@code [C] src/main-win.c}) sets
     * {@code view_map_hook} to {@code term_view_map_hook}.
     *
     * <p>Function termDataLinkInstallsTheViewMapHook coded on 261231, commented in full on 261231.
     */
    @Test
    @Disabled("TermViewMapWin.viewMap is a stub, so TermData.termDataLink does not install it yet")
    void termDataLinkInstallsTheViewMapHook() throws Exception {
        Term term = new Term();
        TermData termData = new TermData();

        termData.termDataLink(term);

        assertInstanceOf(TermViewMapWin.class, termField(term, "viewMapHook"), "view_map_hook");
    }

    /**
     * The "extra" hook is a {@link TermXtraWin}, the port of C's {@code Term_xtra_win}, which
     * {@code term_data_link} ({@code [C] src/main-win.c}) sets as {@code xtra_hook}.
     *
     * <p>Function termDataLinkInstallsTheExtraHook coded before 261231, renamed and commented in full
     * on 261231, when the drawing hooks stopped being {@link TermXtraWin} objects.
     */
    @Test
    void termDataLinkInstallsTheExtraHook() throws Exception {
        Term term = new Term();
        TermData termData = new TermData();

        termData.termDataLink(term);

        assertInstanceOf(TermXtraWin.class, termField(term, "xtraHook"), "xtra_hook");
    }

    /**
     * {@link TermData#termDataLink} attaches this {@link TermData} to the {@link Term} it links,
     * the port of {@code t->data = td;} in {@code term_data_link} ({@code [C] src/main-win.c}).
     */
    @Test
    void termDataLinkAttachesThisTermDataToTheTerm() {
        Term term = new Term();
        TermData termData = new TermData();

        termData.termDataLink(term);

        assertSame(termData, term.getTermData());
    }

    /**
     * The self-built {@link Term} from {@code termDataLink(null)} gets exactly the same wiring
     * as one that was passed in - {@code term_data_link} ({@code [C] src/main-win.c}) always
     * links the {@code term} embedded in its own {@code term_data}, so C has no equivalent of a
     * "freshly built" branch to diverge from the given-a-term one.
     */
    @Test
    void termDataLinkWiresTheSelfBuiltTermTheSameWay() throws Exception {
        TermData termData = new TermData();

        termData.termDataLink(null);
        Term term = termData.getTerm();

        assertTrue((Boolean) termField(term, "softCursor"), "soft_cursor");
        assertNull(termField(term, "dblhHook"), "dblh_hook");
        assertSame(termData, term.getTermData());
    }

    /**
     * {@link TermData#setWindow}/{@link TermData#getWindow} round-trip exactly the window
     * given - the port of writing then reading C's {@code td->w}.
     */
    @Test
    void getWindowReturnsWhatWasSet() {
        requireADisplay();

        TermData termData = new TermData();
        Window window = new Window() {
        };

        termData.setWindow(window);

        assertSame(window, termData.getWindow());
    }

    /**
     * {@link TermData#dispose} reaches the attached window's real {@code dispose()} - the
     * window stops being displayable, the same assertion {@code SwingUITest} makes for
     * {@link SwingUI#closeDown()}, the method {@link TermData#dispose} exists for.
     */
    @Test
    void disposeDisposesTheAttachedWindow() throws Exception {
        requireADisplay();

        SwingUI swingUi = new SwingUI(null, null, null);
        Window window = swingUi.getActiveWindow();
        SwingUtilities.invokeAndWait(window::pack);

        TermData termData = new TermData();
        termData.setWindow(window);

        assertTrue(window.isDisplayable(), "the fixture should start with a realised window");

        SwingUtilities.invokeAndWait(termData::dispose);

        assertFalse(window.isDisplayable(), "dispose must dispose the window");
    }

    /**
     * With no window attached, {@link TermData#dispose} does nothing. C's {@code hook_quit}
     * ({@code [C] src/main-win.c}) calls {@code DestroyWindow} only for an entry whose {@code w} is
     * set.
     *
     * <p>Function disposeWithNoWindowDoesNothing coded on 261230, commented in full on 261230.
     */
    @Test
    void disposeWithNoWindowDoesNothing() {
        TermData termData = new TermData();

        assertDoesNotThrow(termData::dispose);
        assertNull(termData.getWindow());
    }

    /**
     * Checks that the {@link Term} and the grid behind it have the given size, and that a letter
     * written in the last cell reaches the grid. C's {@code term_init} ({@code [C] src/ui-term.c})
     * sizes its text buffers from the same width and height it stores, so there the two always agree.
     *
     * <p>Function assertTermAndGridAre coded on 261230, commented in full on 261230.
     *
     * @param termData the descriptor to check, not yet linked
     * @param cols     the expected width
     * @param rows     the expected height
     */
    private static void assertTermAndGridAre(TermData termData, int cols, int rows) {
        termData.termDataLink(null);
        Term term = termData.getTerm();

        assertEquals(cols, term.getWid(), "Term width");
        assertEquals(rows, term.getHgt(), "Term height");
        assertEquals(cols, termData.getScreen().root().cols(), "grid width");
        assertEquals(rows, termData.getScreen().root().rows(), "grid height");

        assertEquals(0, term.putStr("Z", rows - 1, cols - 1));
        assertEquals(new AngbandDisplayCharacter('Z', ColourEnum.COLOUR_WHITE),
                termData.getScreen().frame().grid().get(rows - 1, cols - 1));
    }

    /**
     * With no size given, the terminal and its grid are both the 80 by 24 that {@code init_windows}
     * ({@code [C] src/main-win.c}) gives every window.
     *
     * <p>Function theDefaultSizeGoesToTheTermAndTheGrid coded on 261230, commented in full on 261230.
     */
    @Test
    void theDefaultSizeGoesToTheTermAndTheGrid() {
        assertTermAndGridAre(new TermData(), 80, 24);
    }

    /**
     * A size given to the constructor goes to the terminal and its grid the same way round. Most of
     * the sizes are not square, because a square hides columns and rows being swapped.
     *
     * <p>Function aGivenSizeGoesToTheTermAndTheGrid coded on 261230, commented in full on 261230.
     */
    @ParameterizedTest
    @CsvSource({"80, 24", "60, 20", "24, 80", "1, 1"})
    void aGivenSizeGoesToTheTermAndTheGrid(int cols, int rows) {
        assertTermAndGridAre(new TermData(cols, rows), cols, rows);
    }

    /**
     * Linking a {@link Term} that has been used before leaves nothing behind. C's {@code term_init}
     * ({@code [C] src/ui-term.c}) wipes the whole {@code term}, and {@code term_data_link}
     * ({@code [C] src/main-win.c}) then switches on only {@code soft_cursor},
     * {@code complex_input} and {@code higher_pict}, and sets {@code dblh_hook} to {@code NULL}.
     *
     * <p>Function termDataLinkClearsWhatTheTermHeldBefore coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void termDataLinkClearsWhatTheTermHeldBefore() throws Exception {
        Term term = new Term();
        TermData first = new TermData();
        first.termDataLink(term);

        String[] otherFlags = {"alwaysPict", "alwaysText", "neverBored", "neverFrosh"};
        for (String name : otherFlags) {
            Field field = Term.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(term, true);
        }
        term.setDblhHook(new TermDoubleHeightWin());

        TermData second = new TermData(60, 20);
        second.termDataLink(term);

        for (String name : otherFlags) {
            assertFalse((Boolean) termField(term, name), name);
        }
        assertNull(termField(term, "dblhHook"), "dblh_hook");
        assertSame(second, term.getTermData(), "data");
        assertEquals(60, term.getWid(), "Term width");
        assertEquals(20, term.getHgt(), "Term height");
    }

    /**
     * Each descriptor draws on its own screen, as each C {@code term_data} embeds its own
     * {@code term} with its own buffers ({@code [C] src/win/win-term.h}).
     *
     * <p>Function eachDescriptorDrawsOnItsOwnScreen coded on 261230, commented in full on 261230.
     */
    @Test
    void eachDescriptorDrawsOnItsOwnScreen() {
        TermData first = new TermData();
        TermData second = new TermData();
        first.termDataLink(null);
        second.termDataLink(null);

        first.getTerm().putStr("Z", 0, 0);

        assertNotSame(first.getScreen(), second.getScreen());
        assertNotEquals(first.getScreen().frame().grid().get(0, 0),
                second.getScreen().frame().grid().get(0, 0));
    }

    /**
     * A second {@link TermData#dispose} is harmless. C's {@code hook_quit} ({@code [C]
     * src/main-win.c}) zeroes {@code w} after destroying it, so it cannot destroy a window twice.
     *
     * <p>Function disposingTwiceIsHarmless coded on 261230, commented in full on 261230.
     */
    @Test
    void disposingTwiceIsHarmless() throws Exception {
        requireADisplay();

        TermData termData = new TermData();
        Window window = new Window();
        SwingUtilities.invokeAndWait(window::pack);
        termData.setWindow(window);

        SwingUtilities.invokeAndWait(termData::dispose);

        assertDoesNotThrow(() -> SwingUtilities.invokeAndWait(termData::dispose));
        assertFalse(window.isDisplayable());
    }
}
