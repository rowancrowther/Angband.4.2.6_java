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

package uk.co.jackoftradesltd.frontend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.Channels;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.frontend.screen.Term;
import uk.co.jackoftradesltd.frontend.screen.TermData;
import uk.co.jackoftradesltd.frontend.screen.Window;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowEvent;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * {@code SwingUI} at its two ends: {@link SwingUI#init()} putting the window up, and
 * {@link SwingUI#closeDown()} taking it away.
 *
 * <p>{@link SwingUI#closeDown()} used to stop the game thread and call {@code System.exit}; it now
 * disposes windows and nothing else, and the two things it no longer does are as much the subject
 * here as the one it still does. The exit in particular is worth an assertion of a peculiar kind:
 * a {@code System.exit} anywhere on this path would take the test JVM with it, so these tests
 * completing at all is the evidence. Said plainly here because a passing test whose real assertion
 * is "the runner did not die" deserves to say so.
 *
 * <p>Building any {@code SwingUI} builds a {@code JFrame}, so everything here is skipped where
 * there is no display. The {@code closeDown} tests never show the window - {@code pack()} realizes
 * the frame, which is all {@code dispose()} needs to have something to undo. The {@code init} tests
 * do show it, for a moment, because showing it is part of what {@code init} does.
 *
 * <p>What happens to the messages afterwards is covered from the other side, in {@code UILoopTest},
 * and a failed {@code init} is covered in {@code MainTest}.
 *
 * <p>Class SwingUITest coded before 261230, comment updated on 261230 when {@code init} was covered.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class SwingUITest {

    /**
     * Builds a front end with its window realized, so there is something for a disposal to do.
     *
     * <p>Three {@code null}s are deliberate. Nothing on the shutdown path touches the channels -
     * {@code closeDown} disposes windows and sends nothing - so passing real ends would hide it if
     * that ever changed back, and would need a matching reader to keep the queues from filling.
     */
    private static SwingUI realizedFrontEnd() throws Exception {
        SwingUI swingUI = new SwingUI(null, null, null);

        SwingUtilities.invokeAndWait(() -> swingUI.getActiveWindow().pack());

        return swingUI;
    }

    @BeforeEach
    void requireADisplay() {
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: constructing SwingUI builds a JFrame");
    }

    /**
     * The window is disposed. This is the whole of what the method promises now, and the last step
     * of the shutdown handshake - by the time it runs, the core has already reported that it has
     * finished.
     */
    @Test
    void closeDownDisposesTheWindow() throws Exception {
        SwingUI swingUI = realizedFrontEnd();
        Window window = swingUI.getActiveWindow();

        assertTrue(window.isDisplayable(), "the fixture should start with a realized window");

        SwingUtilities.invokeAndWait(swingUI::closeDown);

        assertFalse(window.isDisplayable(), "closeDown must dispose the window");
    }

    /**
     * And the process survives it. With no {@code System.exit} on the path, disposing the last
     * window leaves the JVM to end on its own once no non-daemon thread remains - which is what
     * lets the core finish saving first.
     *
     * <p>The assertion is the line after the call being reached at all. There is no way to catch
     * an exit, so a regression here does not fail this test: it kills the test JVM, and the build
     * reports the whole worker as having disappeared. Odd-looking, but a genuine signal, and a
     * loud one.
     */
    @Test
    void closeDownDoesNotExitTheProcess() throws Exception {
        SwingUI swingUI = realizedFrontEnd();

        SwingUtilities.invokeAndWait(swingUI::closeDown);

        assertTrue(true, "reaching this line is the assertion: closeDown did not exit the JVM");
    }

    /**
     * Disposing twice is harmless. The handshake should deliver exactly one {@code STOPPED}, but a
     * shutdown path that only works once is a bad shutdown path - and this is cheap insurance
     * against the day something retries.
     */
    @Test
    void closeDownIsSafeToRepeat() throws Exception {
        SwingUI swingUI = realizedFrontEnd();
        Window window = swingUI.getActiveWindow();

        SwingUtilities.invokeAndWait(swingUI::closeDown);
        SwingUtilities.invokeAndWait(swingUI::closeDown);

        assertFalse(window.isDisplayable(), "the window should stay disposed");
    }

    /**
     * {@code init} shows a window holding an 80 by 24 grid, measured in cells of the chosen font,
     * and then tells the core it is up.
     *
     * <p>The size is checked on the grid's preferred size, which is what {@code pack()} works from,
     * because a window manager may give the window itself a different one.
     *
     * <p>Function initShowsTheGridAndSendsStart coded on 261230, commented in full on 261230.
     */
    @Test
    void initShowsTheGridAndSendsStart() throws Exception {
        Channels channels = Channels.create();
        SwingUI swingUI = new SwingUI(channels.uiChannel(), channels.edtChannel(), null);
        Window window = swingUI.getActiveWindow();

        try {
            SwingUtilities.invokeAndWait(swingUI::init);

            assertTrue(window.isVisible(), "init must show the window");
            assertEquals(new Dimension(80 * SwingUI.JPanelArea.charWidth, 24 * SwingUI.JPanelArea.charHeight),
                    window.getArea().getPreferredSize());
            assertEquals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.START),
                    channels.coreChannel().coreReceiver().receive());
        } finally {
            SwingUtilities.invokeAndWait(swingUI::closeDown);
        }
    }

    /**
     * Closing the window reports it on the UI thread's inbox and leaves the window up, so the core
     * has a chance to save first.
     *
     * <p>The event goes through the window rather than straight to the listener, so this also pins
     * that {@code init} attached the listener.
     *
     * <p>Function closingTheWindowOnlyReportsIt coded on 261230, commented in full on 261230.
     */
    @Test
    void closingTheWindowOnlyReportsIt() throws Exception {
        Channels channels = Channels.create();
        SwingUI swingUI = new SwingUI(channels.uiChannel(), channels.edtChannel(), null);
        Window window = swingUI.getActiveWindow();

        try {
            SwingUtilities.invokeAndWait(swingUI::init);

            SwingUtilities.invokeAndWait(() ->
                    window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING)));

            assertEquals(new UIMessage.WindowCloseRequested(),
                    channels.uiChannel().uiReceiver().receive());
            assertEquals(JFrame.DO_NOTHING_ON_CLOSE, window.getDefaultCloseOperation());
            assertTrue(window.isDisplayable(), "the window must stay until the core has stopped");
        } finally {
            SwingUtilities.invokeAndWait(swingUI::closeDown);
        }
    }

    /**
     * The main terminal, its grid and a new panel all have the same size, and the panel accepts the
     * grid's frame. {@code setChars} throws when the sizes differ.
     *
     * <p>Function theTermTheGridAndThePanelAreTheSameSize coded on 261230, commented in full on
     * 261230.
     */
    @Test
    void theTermTheGridAndThePanelAreTheSameSize() {
        TermData termData = new SwingUI(null, null, null).getActiveTermData();
        Term term = termData.getTerm();
        SwingUI.JPanelArea panel = new SwingUI.JPanelArea();

        assertEquals(term.getWid(), termData.getScreen().root().cols(), "grid width");
        assertEquals(term.getHgt(), termData.getScreen().root().rows(), "grid height");
        assertEquals(term.getWid(), panel.getDisplayWidth(), "panel width");
        assertEquals(term.getHgt(), panel.getDisplayHeight(), "panel height");

        assertDoesNotThrow(() -> panel.setChars(termData.getScreen().frame().grid().getCells()));
    }
}
