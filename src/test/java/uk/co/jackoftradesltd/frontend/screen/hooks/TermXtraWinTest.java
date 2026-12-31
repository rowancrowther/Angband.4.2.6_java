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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.frontend.screen.enums.TermXtraEventEnum;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TermXtraWin}, reached through {@link TermXtraWin#termXtra}: the noise, the delay and the
 * actions that C's {@code Term_xtra_win} ({@code [C] src/main-win.c}) ignores, and the event and
 * flush actions that must return at once.
 *
 * <p>For the noise, C's {@code Term_xtra_win_noise}
 * ({@code [C] src/main-win.c}) calls {@code MessageBeep(MB_ICONASTERISK)} and always
 * returns {@code 0} without inspecting {@code MessageBeep}'s result, so a beep failure
 * (missing sound device, unreadable file, …) must never be visible to the caller - the
 * port's equivalent is that {@code TERM_XTRA_NOISE} must never throw, regardless of
 * whether the host actually has a usable audio line.
 *
 * <p>Class TermXtraWinTest coded before 261231, updated on 261231 with the delay and the ignored
 * actions.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TermXtraWinTest {

    private TermXtraWin hook;

    @BeforeEach
    void buildAHook() {
        hook = new TermXtraWin();
    }

    /**
     * Dispatching {@code TERM_XTRA_NOISE} must complete without throwing, matching C
     * discarding whatever {@code MessageBeep} returns.
     */
    @Test
    void noiseEventNeverThrowsRegardlessOfAudioAvailability() {
        assertDoesNotThrow(() -> hook.termXtra(TermXtraEventEnum.TERM_XTRA_NOISE, 0));
    }

    /**
     * The {@code value} parameter carries no meaning for {@code TERM_XTRA_NOISE} in either
     * the C original or the port - it is unused here, so different values must not change
     * the no-throw outcome.
     */
    @Test
    void noiseEventIgnoresItsValueParameter() {
        assertDoesNotThrow(() -> hook.termXtra(TermXtraEventEnum.TERM_XTRA_NOISE, -1));
        assertDoesNotThrow(() -> hook.termXtra(TermXtraEventEnum.TERM_XTRA_NOISE, 42));
    }

    /**
     * C's {@code Term_xtra_win} hands {@code TERM_XTRA_DELAY} and its value to
     * {@code Term_xtra_win_delay}, which sleeps for that many milliseconds. The upper bound catches a
     * delay that ignores the value it is given.
     *
     * <p>Function delayEventSleepsForItsValue coded on 261231, commented in full on 261231.
     */
    @Test
    void delayEventSleepsForItsValue() {
        long elapsed = millisTakenBy(TermXtraEventEnum.TERM_XTRA_DELAY, 100);

        assertTrue(elapsed >= 100, "expected at least a 100ms pause, took " + elapsed + "ms");
        assertTrue(elapsed < 400, "expected a pause of about 100ms, took " + elapsed + "ms");
    }

    /**
     * C sleeps only {@code if (v > 0)}, so a delay of zero or less must return at once and must not
     * throw, as {@link Thread#sleep(long)} would for a negative number.
     *
     * <p>Function delayEventOfZeroOrLessDoesNotSleep coded on 261231, commented in full on 261231.
     *
     * @param value the delay asked for
     */
    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void delayEventOfZeroOrLessDoesNotSleep(int value) {
        long elapsed = millisTakenBy(TermXtraEventEnum.TERM_XTRA_DELAY, value);

        assertTrue(elapsed < 100, "expected no meaningful pause, took " + elapsed + "ms");
    }

    /**
     * An interrupt that arrives during the delay must still be visible to the caller afterwards. C has
     * no counterpart, because its {@code Sleep} cannot be interrupted this way.
     *
     * <p>Function interruptedDelayLeavesTheInterruptStatusSet coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void interruptedDelayLeavesTheInterruptStatusSet() {
        Thread.currentThread().interrupt();

        long elapsed = millisTakenBy(TermXtraEventEnum.TERM_XTRA_DELAY, 5_000);

        // interrupted() also clears the status, so that it cannot leak into the next test.
        assertTrue(Thread.interrupted(), "the interrupt status should have been restored");
        assertTrue(elapsed < 2_000, "the interrupt should have ended the delay, took " + elapsed + "ms");
    }

    /**
     * C's {@code Term_xtra_win} has no case for these five actions and returns 1 without doing
     * anything. The value of 1000 would show up as a pause if one of them reached the delay.
     *
     * <p>Function actionsWithNoCaseInCAreIgnored coded on 261231, commented in full on 261231.
     *
     * @param event an action that C's switch leaves out
     */
    @ParameterizedTest
    @EnumSource(value = TermXtraEventEnum.class, names = {"TERM_XTRA_SHAPE", "TERM_XTRA_FROSH",
            "TERM_XTRA_FRESH", "TERM_XTRA_ALIVE", "TERM_XTRA_LEVEL"})
    void actionsWithNoCaseInCAreIgnored(TermXtraEventEnum event) {
        long elapsed = millisTakenBy(event, 1_000);

        assertTrue(elapsed < 500, event + " should do nothing, took " + elapsed + "ms");
    }

    /**
     * C's {@code TERM_XTRA_BORED} calls {@code Term_xtra_win_event(0)}, whatever value was sent, and
     * that returns at once if no message is waiting.
     *
     * <p>Function boredEventNeverWaitsWhateverItsValue coded on 261231, commented in full on 261231.
     *
     * @param value the value sent with the action, which C does not pass on
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 1_000})
    void boredEventNeverWaitsWhateverItsValue(int value) {
        long elapsed = millisTakenBy(TermXtraEventEnum.TERM_XTRA_BORED, value);

        assertTrue(elapsed < 500, "expected no wait, took " + elapsed + "ms");
    }

    /**
     * With a value of 0, C's {@code Term_xtra_win_event} only looks for a waiting message and returns
     * at once if there is none.
     *
     * <p>Function eventWithoutWaitReturnsAtOnce coded on 261231, commented in full on 261231.
     */
    @Test
    void eventWithoutWaitReturnsAtOnce() {
        long elapsed = millisTakenBy(TermXtraEventEnum.TERM_XTRA_EVENT, 0);

        assertTrue(elapsed < 500, "expected no wait, took " + elapsed + "ms");
    }

    /**
     * C's {@code Term_xtra_win_flush} returns as soon as no message is waiting and never looks at the
     * value, so the value must not turn into a pause.
     *
     * <p>Function flushEventReturnsAtOnce coded on 261231, commented in full on 261231.
     */
    @Test
    void flushEventReturnsAtOnce() {
        long elapsed = millisTakenBy(TermXtraEventEnum.TERM_XTRA_FLUSH, 1_000);

        assertTrue(elapsed < 500, "expected no wait, took " + elapsed + "ms");
    }

    /**
     * Send one action to the hook and time it.
     *
     * <p>Function millisTakenBy coded on 261231, commented in full on 261231.
     *
     * @param event the action to send
     * @param value the value to send with it
     * @return how long the hook took, in whole milliseconds
     */
    private long millisTakenBy(TermXtraEventEnum event, int value) {
        long start = System.nanoTime();
        hook.termXtra(event, value);
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
