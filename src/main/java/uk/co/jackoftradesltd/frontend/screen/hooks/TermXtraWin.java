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

package uk.co.jackoftradesltd.frontend.screen.hooks;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.frontend.screen.enums.TermXtraEventEnum;
import uk.co.jackoftradesltd.frontend.sounds.MessageBoxFlags;

import javax.sound.sampled.*;
import java.io.File;

/**
 * Windows-style implementation of the {@link TermEventHook} "extra event"
 * handler — the Java/Swing port of the C original's {@code Term_xtra_win}
 * ({@code [C] src/main-win.c}). It dispatches seven of the twelve
 * {@link TermXtraEventEnum} actions, as C does, and ignores the rest. The noise and
 * the delay are ported. Flushing and waiting for events are no-ops here because
 * Swing's event dispatch thread delivers events to their listeners. Clearing the
 * window and reacting to changed settings are stubs.
 *
 * <p>C sets {@code Term_xtra_win} as the extra hook of every Windows terminal, in
 * {@code term_data_link} ({@code [C] src/main-win.c});
 * {@link uk.co.jackoftradesltd.frontend.screen.TermData#termDataLink} does the same with an instance of
 * this class.
 *
 * <p>Class TermXtraWin coded before 260916, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermXtraWin implements TermEventHook {
    /**
     * Logger used to report sound/playback failures, most notably a missing or
     * unreadable file behind {@link #termXtraWinNoise(MessageBoxFlags)}.
     *
     * <p>Field logger coded before 260916, commented in full before 260916,
     * provenance stamp added on 260916.
     */
    private static Logger logger = LogManager.getLogger();

    /**
     * Carry out one extra action, the port of C's {@code Term_xtra_win}
     * ({@code [C] src/main-win.c}).
     *
     * <p>Only two actions use the value: {@link TermXtraEventEnum#TERM_XTRA_EVENT}, where non-zero
     * means wait for an event, and {@link TermXtraEventEnum#TERM_XTRA_DELAY}, where it is the pause in
     * milliseconds. {@link TermXtraEventEnum#TERM_XTRA_BORED} is handled as an event that is not waited
     * for, whatever value comes with it, and {@link TermXtraEventEnum#TERM_XTRA_NOISE} always plays
     * the asterisk sound.
     *
     * <p>{@link TermXtraEventEnum#TERM_XTRA_SHAPE}, {@link TermXtraEventEnum#TERM_XTRA_FROSH},
     * {@link TermXtraEventEnum#TERM_XTRA_FRESH}, {@link TermXtraEventEnum#TERM_XTRA_ALIVE} and
     * {@link TermXtraEventEnum#TERM_XTRA_LEVEL} do nothing. C returns 1 for them, to say that the
     * request was not handled; this hook returns nothing.
     *
     * <p>Function termXtra coded before 261231, commented in full on 261231.
     *
     * @param event the action requested
     * @param value a number whose meaning depends on the action
     */
    public void termXtra(@NotNull TermXtraEventEnum event, int value) {
        // No default on purpose: C's Term_xtra_win ignores SHAPE, FROSH, FRESH, ALIVE and LEVEL too. It
        // returns 1 for them, which no caller looks at.
        switch (event) {
            case TERM_XTRA_NOISE -> termXtraWinNoise(MessageBoxFlags.MB_ICONASTERISK);

            case TERM_XTRA_BORED -> termXtraWinEvent(0);

            case TERM_XTRA_EVENT -> termXtraWinEvent(value);

            case TERM_XTRA_FLUSH -> termXtraWinFlush();

            case TERM_XTRA_CLEAR -> termXtraWinClear();

            case TERM_XTRA_REACT -> termXtraWinReact();

            case TERM_XTRA_DELAY -> termXtraDelay(event, value);
        }
    }

    /**
     * Pause the current thread for the given number of milliseconds (a no-op for
     * non-positive delays). The work is done by {@link TermXtraWinDelay}, the port of C's
     * {@code Term_xtra_win_delay} ({@code [C] src/main-win.c}).
     *
     * <p>Function termXtraDelay coded before 261231, commented in full on 261231.
     *
     * @param event the action requested, passed on to {@link TermXtraWinDelay}, which ignores it
     * @param delay the delay in milliseconds
     */
    private void termXtraDelay(TermXtraEventEnum event, int delay) {
        TermXtraWinDelay xtraWinDelay = new TermXtraWinDelay();
        xtraWinDelay.termXtra(event, delay);
    }

    /**
     * React to a change in global settings. This is a stub and does nothing.
     *
     * <p>C's {@code Term_xtra_win_react} ({@code [C] src/main-win.c}) copies the game's colour table
     * into the Windows colours, takes up a change of graphics mode or tile size, and then resizes and
     * redraws every terminal whose size no longer matches its window's rows and columns.
     *
     * <p>Function termXtraWinReact coded before 261231, commented in full on 261231.
     */
    private void termXtraWinReact() {
        // Stub function
    }

    /**
     * Clear the current terminal's window. This is a stub and does nothing.
     *
     * <p>C's {@code Term_xtra_win_clear} ({@code [C] src/main-win.c}) fills the whole window with the
     * background colour. It clears the window of whichever terminal is current, which need not be the
     * main one.
     *
     * <p>Function termXtraWinClear coded before 261231, commented in full on 261231.
     */
    private void termXtraWinClear() {
        // STUB function
    }

    /**
     * Flush pending input events. C's {@code Term_xtra_win_flush} ({@code [C] src/main-win.c})
     * processes every waiting window message. A no-op under Swing, whose event dispatch thread
     * delivers events to their listeners; retained to satisfy the C event model.
     *
     * <p>Function termXtraWinFlush coded before 261231, commented in full on 261231.
     */
    private void termXtraWinFlush() {
        // Not needed as we are in Java and all events are handled by event handlers
    }

    /**
     * Process one windowing event, waiting for it if asked to. A no-op under Swing, whose event
     * dispatch thread delivers events to their listeners; retained to satisfy the C event model.
     *
     * <p>C's {@code Term_xtra_win_event} ({@code [C] src/main-win.c}) handles one window message. With
     * a non-zero value it waits until there is one, and calls {@code idle_update}
     * ({@code [C] src/ui-display.c}) about every 0.2 seconds meanwhile, to animate flickering monsters.
     * With 0 it returns at once if there is none.
     *
     * <p>Function termXtraWinEvent coded before 261231, commented in full on 261231.
     *
     * @param value non-zero to wait for an event in C; unused here
     */
    private void termXtraWinEvent(int value) {
        // Not needed for events, as Swing delivers them to their listeners. Two things C does here have no
        // counterpart yet: the wait itself, without which C's loop in Term_inkey would spin until a key
        // came, and the idle_update calls that animate monsters during the wait.
    }

    /**
     * Plays the sound bound to a {@link MessageBoxFlags} style — the boundary's
     * stand-in for the C original's {@code Term_xtra_win_noise}
     * ({@code [C] src/main-win.c}), which unconditionally calls
     * {@code MessageBeep(MB_ICONASTERISK)}. Opens {@link MessageBoxFlags#getFileName()}
     * as a {@link javax.sound.sampled.Clip} and starts it asynchronously, matching
     * {@code MessageBeep}'s fire-and-forget behaviour of returning immediately
     * without waiting for playback to finish. Failures (a missing or unreadable
     * file, no available audio line, …) are logged and swallowed so they never
     * interrupt gameplay, mirroring the C original's disregard for
     * {@code MessageBeep}'s own return value.
     *
     * <p>Function termXtraWinNoise coded on 260916, commented in full on 260916.
     *
     * @param flag the message-box style whose sound to play
     */
    private void termXtraWinNoise(MessageBoxFlags flag) {
        File file = flag.getFileName();
        try (AudioInputStream in = AudioSystem.getAudioInputStream(file)) {
            AudioFormat audioFormat = in.getFormat();
            DataLine.Info dataLineInfo = new DataLine.Info(Clip.class, audioFormat);
            Clip clip = (Clip) AudioSystem.getLine(dataLineInfo);

            clip.open(in);
            clip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP) {
                    clip.close();
                }
            });
            clip.start();
        } catch (Exception e) {
            logger.error("Error caught", e);
        }
    }
}