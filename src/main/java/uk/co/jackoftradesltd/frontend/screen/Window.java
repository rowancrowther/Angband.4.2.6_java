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

import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.screen.grid.Frame;

import javax.swing.*;
import java.awt.*;

/**
 * One game window: a frame wrapped around a single character grid. This is the Java counterpart of
 * the native window handle a C front end's {@code term_data} holds beside its {@code term}:
 * {@code HWND w} for Windows ({@code [C] src/win/win-term.h}), or {@code WINDOW *win} for curses
 * ({@code [C] src/main-gcu.c}). {@link TermData} is where a {@code Window} and a {@link Term} meet,
 * each in its own field; this class is not a stand-in for {@link Term} and holds no reference back
 * to one.
 *
 * <p>The frame holds one {@code JPanelArea}, captured by {@link #add(Component)} as it goes in, so
 * the front end can reach the grid without walking the component tree.
 *
 * <p>A C front end keeps its {@code term_data} in a fixed array of {@code MAX_TERM_DATA}, a main
 * window plus subwindows. The size is the front end's own: eight for Windows and X11, six for
 * curses. So more of these are expected, and nothing here assumes it is the only one.
 *
 * <p>This is a Swing component, so its methods belong on the event dispatch thread (EDT).
 * {@link #show} is the exception: it is called from the UI thread and hops to the EDT itself.
 *
 * <p>Class Window coded before 261231, comment updated on 261231.
 *
 * @author Rowan Crowther
 */
public class Window extends JFrame {
    /**
     * The character grid this window displays, captured by {@link #add}. Null until a
     * {@code JPanelArea} has been added, which {@code SwingUI.init} does during start-up.
     *
     * <p>{@link #show}, {@link #getCharacterWidth()} and {@link #getCharacterHeight()} all read it
     * without a null check, so each depends on that addition having happened.
     *
     * <p>Field area coded before 261231, commented in full on 261231.
     */
    private SwingUI.JPanelArea area;

    /**
     * Build an empty window with a placeholder title. Nothing is sized, laid out or shown here -
     * {@code SwingUI.init} does all of that once it has measured the font, and replaces the title
     * with the game's build identifier. The new window has no character grid.
     *
     * <p>Constructor Window coded before 261231, commented in full on 261231.
     */
    public Window() {
        super("Welcome");
    }

    /**
     * Add a component, and remember it if it is the character grid.
     *
     * <p>Overridden purely to capture the grid on its way in, so {@link #getArea()} has something
     * to hand back without searching the component tree. Everything else is left to
     * {@link java.awt.Container#add(Component)}, including the layout invalidation it performs.
     *
     * <p>Only the last grid added is kept: a second one silently replaces the reference, though the
     * component itself is still added. That is fine while a window holds exactly one grid, which is
     * the arrangement {@code SwingUI.init} builds.
     *
     * <p>Only this one-argument form captures the grid. A grid added through another overload, such
     * as {@code add(grid, BorderLayout.CENTER)}, goes into the window but leaves {@link #getArea()}
     * unchanged, so a first grid added that way leaves it {@code null} and {@link #show} fails.
     *
     * <p>Function add coded before 261231, comment updated on 261231.
     *
     * @param comp the component to add; kept as this window's grid if it is a {@code JPanelArea}
     * @return the component argument, as {@code Container.add} contracts
     * @throws NullPointerException if {@code comp} is {@code null}
     */
    @Override
    public Component add(Component comp) {
        if (comp instanceof SwingUI.JPanelArea jPanel) {
            area = jPanel;
        }
        return super.add(comp);
    }

    /**
     * The character grid this window displays, for a caller that writes into it directly rather
     * than handing over a whole {@link Frame} - {@code SplashScreen.splashScreenBirthNote} does.
     * This is the live panel, not a copy. It has no C function behind it: a C front end reads the
     * window handle out of its {@code term_data} directly.
     *
     * <p>Function getArea coded before 261231, commented in full on 261231.
     *
     * @return the grid last added through {@link #add(Component)}, or {@code null} if there has
     *         been none
     */
    public SwingUI.JPanelArea getArea() {
        return area;
    }

    /**
     * Push a frame onto this window's grid and repaint it. {@link Frame} is new architecture with
     * no C original ({@code Frame.java}); this method plays the role C's {@code Term_fresh()}
     * flush plays at the end of {@code splashscreen_note()} ({@code [C] src/ui-display.c}) -
     * painting onto a {@code Screen}'s grid is invisible until the active window is told to show
     * it again, which is what this does.
     *
     * <p>{@code frame.grid().getCells()} hands back rows shared with the {@code CellGrid} the
     * frame was built from, not copies of them - safe only because a {@link Frame}'s grid is never
     * written to again once published ({@code CellGrid.getCells()}'s own Javadoc names this method
     * as the one caller that discipline covers). Deferred onto the event dispatch thread with
     * {@link SwingUtilities#invokeLater}, since every caller today runs on a channel-processing
     * thread, not the EDT. The call therefore returns before anything is painted.
     *
     * <p>The whole grid is replaced and repainted on every call. C's {@code Term_fresh()}
     * ({@code [C] src/ui-term.c}) instead returns early when nothing has changed and otherwise
     * redraws only what has; none of that is carried over. Calls made from one thread are applied
     * in the order they were made, so the last frame shown is the one left on screen.
     *
     * <p>A failure happens later, on the event dispatch thread, and never reaches the caller: a
     * {@link NullPointerException} if no grid has been added, or the
     * {@link IllegalStateException} that {@code setChars} throws for a grid of the wrong size.
     *
     * <p>Function show coded before 260916, commented in full on 261231.
     *
     * @param frame the screen snapshot to paint; its grid replaces the window's current one
     */
    public void show(Frame frame) {
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                area.setChars(frame.grid().getCells());
                area.repaint();
            }
        });
    }

    /**
     * This window's character grid width, in columns - a pass-through to
     * {@link SwingUI.JPanelArea#getDisplayWidth()}, which is itself the port of half of
     * {@code Term_get_size} ({@code [C] src/ui-term.c}).
     *
     * <p>Not the same source as a terminal's own {@link Term#gotoXY} bounds check, which
     * reads the {@link Term} fields set by {@link Term#termInit} rather than asking the
     * window. Currently has no caller of its own.
     *
     * <p>C answers {@code 80} when its global {@code Term} pointer is unset. There is no such
     * fallback here: a window with no grid added has nothing to ask, and the call throws.
     *
     * <p>Function getCharacterWidth coded on 260909, commented in full on 261231.
     *
     * @return the number of character columns in this window's grid
     * @throws NullPointerException if no grid has been added
     */
    public int getCharacterWidth() {
        return area.getDisplayWidth();
    }

    /**
     * This window's character grid height, in rows - the counterpart
     * {@link #getCharacterWidth()} describes, delegating to
     * {@link SwingUI.JPanelArea#getDisplayHeight()}. It is the other half of
     * {@code Term_get_size} ({@code [C] src/ui-term.c}), whose fallback of {@code 24} for an unset
     * {@code Term} has no counterpart here either. Currently has no caller of its own.
     *
     * <p>Function getCharacterHeight coded on 260909, commented in full on 261231.
     *
     * @return the number of character rows in this window's grid
     * @throws NullPointerException if no grid has been added
     */
    public int getCharacterHeight() {
        return area.getDisplayHeight();
    }


}
