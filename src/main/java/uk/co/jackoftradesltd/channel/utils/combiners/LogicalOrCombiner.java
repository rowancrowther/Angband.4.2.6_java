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

package uk.co.jackoftradesltd.channel.utils.combiners;

import uk.co.jackoftradesltd.channel.utils.Combiner;
import uk.co.jackoftradesltd.channel.utils.UIEntryCombinerState;

import java.util.List;

/**
 * The LOGICAL_OR combiner: reduces several contributions to a single boolean -
 * true if any contributor is true. This is the {@code "LOGICAL_OR"} row of the C
 * original's UI-entry combiner table ({@code ui-entry-combiner.c}:
 * {@code logical_combine_init}, {@code logical_or_combine_accum},
 * {@code dummy_combine_finish}, {@code logical_or_vec}). It suits properties that
 * are present-or-absent rather than quantities.
 *
 * <p>Every contribution is a pair - a "value" and an "auxiliary" value - and the
 * two channels ({@link UIEntryCombinerState#getAccum() accum} and
 * {@link UIEntryCombinerState#getAccumAux() accumAux}) are OR-ed independently but
 * in lock-step.
 *
 * <p>Every real contribution is flattened to {@code 0} or {@code 1} on the way in,
 * so the accumulator only ever holds those two values or a sentinel. C's integer
 * {@code ||} becomes a comparison-plus-ternary here - Java's {@code ||} takes and
 * returns {@code boolean}, whereas C's takes any nonzero {@code int} as true and
 * yields {@code int} 1 or 0.
 *
 * <p>Two {@code int} values are reserved sentinels rather than real values, and are
 * handled specially rather than being flattened:
 * {@link Combiner#UI_ENTRY_VALUE_NOT_PRESENT} (no contribution - skipped) and
 * {@link Combiner#UI_ENTRY_UNKNOWN_VALUE} (unknown to the player). UNKNOWN is
 * {@link Integer#MAX_VALUE}, so letting it reach the flattening step would read as
 * true and claim a property the player has not learned. The third sentinel,
 * {@link Combiner#UI_ENTRY_RESIST0_RES_VUL}, is meaningful only to the resistance
 * combiner: here, as in C, it is a nonzero value like any other, and counts as true.
 *
 * <p>Class LogicalOrCombiner coded on 260902, commented in full on 260916, account of the
 * accumulator and the third sentinel corrected on 261229.
 *
 * @author Rowan Crowther
 */
public class LogicalOrCombiner implements Cloneable, Combiner {
    /**
     * The fold currently in progress: seeded by {@link #init(int, int) init} and read or
     * mutated by {@link #accum(int, int) accum}, {@link #finish() finish}, and {@link #clone()
     * clone}. {@code null} until the first call to {@code init}. Holds all four channels of
     * {@link UIEntryCombinerState} - {@link UIEntryCombinerState#getAccum() accum} and
     * {@link UIEntryCombinerState#getAccumAux() accumAux} carry the OR-ed result, while
     * {@link UIEntryCombinerState#getNegAccum() negAccum} and
     * {@link UIEntryCombinerState#getNegAccumAux() negAccumAux} are explicitly zeroed by
     * {@link #init(int, int) init}, and after that only copied, by {@link #finish() finish} and
     * {@link #clone() clone}. They stand for C's {@code work} scratch, which LOGICAL_OR never
     * allocates. This field replaces the C original's caller-owned
     * {@code struct ui_entry_combiner_state}, which the init, accum and finish functions in
     * {@code ui-entry-combiner.c} take as an explicit argument instead of holding internally.
     *
     * <p>Field state coded on 260902, commented in full on 260916, account of C and of the
     * negative accumulators corrected on 261229.
     */
    private UIEntryCombinerState state;

    /**
     * Begins a fresh streaming fold, seeding both channels with the first
     * contribution flattened to {@code 0} or {@code 1}. A sentinel seed is stored
     * as-is rather than flattened, so an absent or unknown first contribution stays
     * distinguishable from a false one.
     *
     * <p>The negative-accumulator fields are explicitly zeroed, mirroring the C's
     * {@code st->work = 0} in {@code logical_combine_init}. In the C, {@code work}
     * is a {@code void *} scratch pointer that only {@code RESIST_0} allocates (as
     * a two-{@code int} array of most-negative accumulators, which is what
     * {@code negAccum}/{@code negAccumAux} model here); LOGICAL_OR merely nulls it.
     *
     * <p>Function init coded on 260902, commented in full on 260916.
     *
     * @param v the value channel of the first contribution
     * @param a the auxiliary channel of the first contribution
     */
    @Override
    public void init(int v, int a) {
        state = new UIEntryCombinerState();

        state.setNegAccum(0);
        state.setNegAccumAux(0);

        if (v == UI_ENTRY_UNKNOWN_VALUE || v == UI_ENTRY_VALUE_NOT_PRESENT)
            state.setAccum(v);
        else {
            int seed = (v != 0) ? 1 : 0;
            state.setAccum(seed);
        }

        if (a == UI_ENTRY_UNKNOWN_VALUE || a == UI_ENTRY_VALUE_NOT_PRESENT)
            state.setAccumAux(a);
        else {
            int seed = (a != 0) ? 1 : 0;
            state.setAccumAux(seed);
        }
    }

    /**
     * Folds one further contribution into the running state, OR-ing both channels
     * via {@link #logicalOrCombineAccumHelp}. The port of
     * {@code logical_or_combine_accum} ({@code ui-entry-combiner.c}). NOT_PRESENT and
     * UNKNOWN inputs are handled by that helper rather than being flattened.
     *
     * <p>Each channel is folded from its own input into its own running total, so a
     * sentinel on one has no effect on the other. As in C, the negative accumulators
     * are not touched. {@link #init(int, int) init} must have been called first.
     *
     * <p>Function accum coded on 260902, commented in full on 261229, C function named on
     * 261229.
     *
     * @param v the value channel of this contribution
     * @param a the auxiliary channel of this contribution
     */
    @Override
    public void accum(int v, int a) {
        int newAccum = logicalOrCombineAccumHelp(v, state.getAccum());
        int newAccumAux = logicalOrCombineAccumHelp(a, state.getAccumAux());
        state.setAccum(newAccum);
        state.setAccumAux(newAccumAux);
    }

    /**
     * Completes the streaming fold. LOGICAL_OR needs no finishing step (the C
     * original uses {@code dummy_combine_finish}), so the accumulated channels are
     * already the answer and nothing is computed here - unlike
     * {@link LogicalOrWithCancelCombiner}, whose accumulator is an intermediate
     * encoding that {@code finish} has to collapse.
     *
     * <p>The result is a fresh {@link UIEntryCombinerState} rather than this
     * combiner's own, so a caller cannot reach through the returned object and
     * disturb a fold that may still be running. Repeated calls are therefore
     * independent snapshots, and writing to one is invisible to both the combiner
     * and any other snapshot.
     *
     * <p>Function finish coded on 260902, commented in full on 260916.
     *
     * @return a snapshot of the OR-ed value and auxiliary channels
     */
    @Override
    public UIEntryCombinerState finish() {
        UIEntryCombinerState newState = new UIEntryCombinerState();
        newState.setNegAccum(state.getNegAccum());
        newState.setNegAccumAux(state.getNegAccumAux());
        newState.setAccum(state.getAccum());
        newState.setAccumAux(state.getAccumAux());
        return newState;
    }

    /**
     * One-shot array form of the fold, the counterpart to C's
     * {@code logical_or_vec}: OR-s whole arrays of values and auxiliaries in a
     * single call instead of streaming them through {@code init}/{@code accum}.
     *
     * <p>As in C, this does not seed from element 0. Both channels start at
     * {@link Combiner#UI_ENTRY_VALUE_NOT_PRESENT} and every element - including the
     * first - is folded in through the same helper, which is why the loops run from
     * {@code 0} rather than {@code 1}. The helper replaces a NOT_PRESENT accumulator
     * with the truth value of the first real contribution. Storing element 0 as given,
     * as {@link AddCombiner#vec} does, would skip that flattening: a lone 7 would come
     * back as 7 rather than 1. When {@code n} is 0 or less nothing is folded, so both
     * channels stay NOT_PRESENT with no special case.
     *
     * <p>Note that {@code n}, not the list size, bounds the fold - matching the C's
     * {@code for (i = 0; i < n; ++i)} over a bare {@code const int *} - so any tail
     * beyond {@code n} is ignored rather than OR-ed in. The under-length guard has
     * no counterpart in the C, whose pointers carry no length to check; it is a
     * port-level defence, and returns {@code null} to stay consistent with the rest
     * of the combiner family.
     *
     * <p>Unlike the streaming path this does not touch or depend on the instance
     * {@code state}; it returns a fresh result.
     *
     * <p>Function vec coded on 260902, commented in full on 260916, account of the seeding
     * corrected and negative count added on 261229.
     *
     * @param n      the number of contributions to combine
     * @param values the value channel of each contribution (at least {@code n} long)
     * @param auxs   the auxiliary channel of each contribution (at least {@code n} long)
     * @return a state holding the OR-ed value and auxiliary channels, or
     * {@code null} if either input list is shorter than {@code n}
     */
    @Override
    public UIEntryCombinerState vec(int n, List<Integer> values, List<Integer> auxs) {
        if (n > values.size() || n > auxs.size())
            return null;

        // Start at NOT_PRESENT, not element 0, so that the helper flattens the first element too.
        int accumTotal = UI_ENTRY_VALUE_NOT_PRESENT;
        for (int index = 0; index < n; index++) {
            int result = logicalOrCombineAccumHelp(values.get(index), accumTotal);
            accumTotal = result;
        }

        int accumAuxTotal = UI_ENTRY_VALUE_NOT_PRESENT;
        for (int index = 0; index < n; index++) {
            int result = logicalOrCombineAccumHelp(auxs.get(index), accumAuxTotal);
            accumAuxTotal = result;
        }

        UIEntryCombinerState newState = new UIEntryCombinerState();
        newState.setAccum(accumTotal);
        newState.setAccumAux(accumAuxTotal);

        return newState;
    }

    /**
     * OR-s a single contribution {@code x} onto a running accumulator, honouring
     * the NOT_PRESENT and UNKNOWN sentinels. The port of
     * {@code logical_or_combine_accum_help} ({@code ui-entry-combiner.c}); the C
     * original mutates {@code *accum} in place, whereas this returns the new
     * accumulator (Java has no pointer-to-int).
     *
     * <p>The rules, in order: a NOT_PRESENT contribution changes nothing; an
     * UNKNOWN contribution promotes an absent accumulator to UNKNOWN but otherwise
     * leaves it alone, and in either case stops there; a real contribution onto an
     * absent-or-unknown accumulator replaces it with its own truth value; otherwise
     * the two truth values are OR-ed.
     *
     * <p>The early return on UNKNOWN is load-bearing rather than an optimization.
     * {@link Combiner#UI_ENTRY_UNKNOWN_VALUE} is {@link Integer#MAX_VALUE}, so if
     * the sentinel reached the final OR it would test as nonzero and turn a known-
     * false accumulator true - reporting a property the player has never learned.
     *
     * <p>Function logicalOrCombineAccumHelp coded on 260902, commented in full on 260916, C
     * function named on 261229.
     *
     * @param x     the incoming contribution (possibly a sentinel)
     * @param accum the current accumulator (possibly a sentinel)
     * @return the updated accumulator: {@code 0}, {@code 1}, or a sentinel
     */
    private int logicalOrCombineAccumHelp(int x, int accum) {
        int output = accum;

        if (x == UI_ENTRY_VALUE_NOT_PRESENT)
            return output;

        if (x == UI_ENTRY_UNKNOWN_VALUE) {
            if (accum == UI_ENTRY_VALUE_NOT_PRESENT) {
                output = UI_ENTRY_UNKNOWN_VALUE;
            }
            // Must stop here: UNKNOWN is a nonzero int, so the OR below would count it as true.
            return output;
        }

        if (accum == UI_ENTRY_UNKNOWN_VALUE || accum == UI_ENTRY_VALUE_NOT_PRESENT)
            output = (x != 0) ? 1 : 0;
        else
            output = (output != 0 || x != 0) ? 1 : 0;

        return output;
    }


    /**
     * Returns an independent copy of this combiner, as declared by
     * {@link Combiner}. The copy gets its own {@link UIEntryCombinerState} holding
     * the same four channels, so folding through one combiner cannot disturb the
     * other; a shallow field copy would share the one state object and defeat the
     * point of cloning at all.
     *
     * <p>Cloning exists only because the port keeps the fold state inside the
     * combiner. The C original passes a caller-owned
     * {@code struct ui_entry_combiner_state} into the init, accum and finish
     * functions, and {@code vec_func} works on plain arrays, leaving the
     * combiners themselves stateless and freely shareable, so it needs no
     * equivalent.
     *
     * <p>A combiner that has not been {@link #init(int, int) init}-ed yet has no
     * state to copy, so the clone is a fresh instance - which is the case
     * {@code CombinerName} actually exercises, since it clones an un-initialized
     * prototype per fold.
     *
     * <p>Function clone coded on 260902, commented in full on 260916, account of C corrected on
     * 261229.
     *
     * @return an independent copy of this combiner
     */
    @Override
    public final Combiner clone() {
        if (state == null)
            return new LogicalOrCombiner();

        UIEntryCombinerState thisState = state;
        UIEntryCombinerState newState = new UIEntryCombinerState();
        newState.setAccum(thisState.getAccum());
        newState.setAccumAux(thisState.getAccumAux());
        newState.setNegAccum(thisState.getNegAccum());
        newState.setNegAccumAux(thisState.getNegAccumAux());

        LogicalOrCombiner result = new LogicalOrCombiner();
        result.state = newState;

        return result;
    }
}
