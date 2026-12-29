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

package uk.co.jackoftradesltd.channel.utils;

/**
 * The running state of one {@link Combiner} fold, and the form in which its result is returned. A
 * combiner keeps one of these as its own state from {@code init} onwards, and {@code finish} and
 * {@code vec} each hand back a fresh one holding the combined value and auxiliary value.
 *
 * <p>This is the Java shape of the C original's {@code struct ui_entry_combiner_state}
 * ({@code ui-entry-combiner.h}), which holds a value channel and an auxiliary channel accumulator
 * ({@code accum}, {@code accum_aux}) plus a {@code void *work} scratch pointer. In C the caller owns
 * the struct and passes it to {@code init_func}, {@code accum_func} and {@code finish_func};
 * {@code vec_func} does not use it.
 *
 * <p>The C's {@code work} pointer is {@code mem_alloc}-ed to a two-{@code int} array by
 * {@code resist_0_combine_init} and freed by {@code resist_0_combine_finish} - it is the only row
 * that uses it, every other row's {@code init_func} sets it to {@code 0} and never touches it again
 * (see {@code ui-entry-combiner.c}: {@code simple_combine_init}, {@code logical_combine_init},
 * {@code logical_or_with_cancel_combine_init}). Rather than model a generic scratch pointer, the port
 * gives the two ints it ever holds named fields, {@link #negAccum} and {@link #negAccumAux}, so
 * there is nothing to allocate or free. {@code Resist0Combiner} is the only combiner that calculates
 * with them; in the others they stay at {@code 0}, and are only ever zeroed or copied.
 *
 * <p>Class UIEntryCombinerState coded on 260830, commented in full on 260915, summary and use of the
 * negative accumulators corrected on 261229.
 *
 * @author Rowan Crowther
 */
public class UIEntryCombinerState {
    /**
     * The value channel's most-negative accumulator, used only by the {@code RESIST_0} row to track
     * the deepest vulnerability seen while {@link #accum} tracks the strongest resistance. Mirrors
     * {@code work[0]} in the C's {@code resist_0_combine_*} functions; in every other row this stays
     * at its default of {@code 0}, and is only ever zeroed or copied.
     *
     * <p>Field negAccum coded before 261229, use by the other rows corrected on 261229.
     */
    private int negAccum;

    /**
     * The auxiliary channel's counterpart to {@link #negAccum}. Mirrors {@code work[1]} in the C's
     * {@code resist_0_combine_*} functions.
     *
     * <p>Field negAccumAux coded before 261229.
     */
    private int negAccumAux;

    /**
     * The value channel's running fold result. Mirrors the C's {@code accum} field, which
     * {@code finish_func} leaves holding the combined value.
     *
     * <p>Field accum coded before 261229.
     */
    private int accum;

    /**
     * The auxiliary channel's running fold result. Mirrors the C's {@code accum_aux} field, which
     * {@code finish_func} leaves holding the combined auxiliary value.
     *
     * <p>Field accumAux coded before 261229.
     */
    private int accumAux;

    /**
     * Creates a state with all four accumulators at {@code 0}. This matches the
     * <code>{ 0, 0, 0 }</code> that {@code compute_ui_entry_values_for_object} and
     * {@code compute_ui_entry_values_for_player} ({@code ui-entry.c}) start their struct with; other C
     * callers leave it unset until {@code init_func} fills it in.
     *
     * <p>Function UIEntryCombinerState() coded before 261229, commented in full on 261229.
     */
    public UIEntryCombinerState() {
        this.negAccum = 0;
        this.negAccumAux = 0;
        this.accum = 0;
        this.accumAux = 0;
    }

    /**
     * Returns the value channel's most-negative accumulator, the port's form of reading {@code work[0]}
     * in {@code resist_0_combine_accum} and {@code resist_0_combine_finish}
     * ({@code ui-entry-combiner.c}). A negative value that is not a sentinel means that a vulnerability
     * has been seen. A sentinel from {@link Combiner} means that no known value has been folded in.
     *
     * <p>Function getNegAccum coded on 260830, commented in full on 261229.
     *
     * @return the tracked most-negative value; only {@code Resist0Combiner} calculates with it
     */
    public int getNegAccum() {
        return negAccum;
    }

    /**
     * Sets the value channel's most-negative accumulator, the port's form of writing {@code work[0]} in
     * the C's {@code resist_0_combine_*} functions ({@code ui-entry-combiner.c}). The value is stored as
     * given: no range check and no handling of the sentinels, which is left to the combiner.
     *
     * <p>Function setNegAccum coded on 260830, commented in full on 261229.
     *
     * @param negAccum the new most-negative value
     */
    public void setNegAccum(int negAccum) {
        this.negAccum = negAccum;
    }

    /**
     * Returns the auxiliary channel's most-negative accumulator, the port's form of reading
     * {@code work[1]} in {@code resist_0_combine_accum} and {@code resist_0_combine_finish}
     * ({@code ui-entry-combiner.c}). It is read in the same way as {@link #getNegAccum()}.
     *
     * <p>Function getNegAccumAux coded on 260830, commented in full on 261229.
     *
     * @return the tracked most-negative auxiliary value; only {@code Resist0Combiner} calculates with it
     */
    public int getNegAccumAux() {
        return negAccumAux;
    }

    /**
     * Sets the auxiliary channel's most-negative accumulator, the port's form of writing {@code work[1]}
     * in the C's {@code resist_0_combine_*} functions ({@code ui-entry-combiner.c}). The value is stored
     * as given.
     *
     * <p>Function setNegAccumAux coded on 260830, commented in full on 261229.
     *
     * @param negAccumAux the new most-negative auxiliary value
     */
    public void setNegAccumAux(int negAccumAux) {
        this.negAccumAux = negAccumAux;
    }

    /**
     * Returns the value channel's accumulator, the C's {@code accum} field of
     * {@code struct ui_entry_combiner_state} ({@code ui-entry-combiner.h}). Part way through a fold this
     * is the running result, which for some combiners still needs {@code finish} applied to it.
     *
     * <p>Function getAccum coded on 260830, commented in full on 261229.
     *
     * @return the running or combined value, or a sentinel from {@link Combiner}
     */
    public int getAccum() {
        return accum;
    }

    /**
     * Sets the value channel's accumulator, the C's {@code accum} field. The value is stored as given,
     * sentinels included, as a plain assignment to the C field would be.
     *
     * <p>Function setAccum coded on 260830, commented in full on 261229.
     *
     * @param accum the new running or combined value
     */
    public void setAccum(int accum) {
        this.accum = accum;
    }

    /**
     * Returns the auxiliary channel's accumulator, the C's {@code accum_aux} field of
     * {@code struct ui_entry_combiner_state} ({@code ui-entry-combiner.h}). It is folded separately from
     * the value channel, from the auxiliary inputs alone.
     *
     * <p>Function getAccumAux coded on 260830, commented in full on 261229.
     *
     * @return the running or combined auxiliary value, or a sentinel from {@link Combiner}
     */
    public int getAccumAux() {
        return accumAux;
    }

    /**
     * Sets the auxiliary channel's accumulator, the C's {@code accum_aux} field. The value is stored as
     * given, sentinels included.
     *
     * <p>Function setAccumAux coded on 260830, commented in full on 261229.
     *
     * @param accumAux the new running or combined auxiliary value
     */
    public void setAccumAux(int accumAux) {
        this.accumAux = accumAux;
    }
}
