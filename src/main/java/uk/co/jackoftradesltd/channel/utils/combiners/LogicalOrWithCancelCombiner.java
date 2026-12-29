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
 * The LOGICAL_OR_WITH_CANCEL combiner: a logical OR in which any negative
 * contribution overrides every positive one. This is the
 * {@code "LOGICAL_OR_WITH_CANCEL"} row of the C original's UI-entry combiner
 * table ({@code ui-entry-combiner.c}:
 * {@code logical_or_with_cancel_combine_init},
 * {@code logical_or_with_cancel_combine_accum},
 * {@code logical_or_with_cancel_combine_finish},
 * {@code logical_or_with_cancel_vec}). It suits flags with three states - off, on,
 * or cancelled - where one source can cancel what another grants. It is the default
 * combiner of the C's {@code COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX}
 * renderer ({@code list-ui-entry-renderers.h}), though no entry in the shipped
 * {@code ui_entry.txt} uses either. Elemental resistances have a row of their own,
 * {@link Resist0Combiner}.
 *
 * <p>Every contribution is a pair - a "value" and an "auxiliary" value - and the
 * two channels ({@link UIEntryCombinerState#getAccum() accum} and
 * {@link UIEntryCombinerState#getAccumAux() accumAux}) are combined independently
 * but in lock-step.
 *
 * <h2>The accumulator is a bit-set, not a number</h2>
 *
 * <p>The accumulator is not the value this combiner will eventually report. During
 * the fold each channel holds a two-bit set: bit 0 ({@link #POSITIVE_SEEN}) records
 * "at least one positive contribution was seen", bit 1 ({@link #NEGATIVE_SEEN})
 * records "at least one negative contribution was seen". A zero
 * contribution sets neither and so changes nothing. The accumulator is therefore
 * one of {@code 0}, {@code 1}, {@code 2} or {@code 3} - or a reserved sentinel -
 * right up until {@link #finish()}.
 *
 * <p>Keeping the two sightings separate is what makes cancellation expressible:
 * the combiner cannot know whether a positive is going to be cancelled until every
 * contribution has been seen, so it records both facts and decides at the end.
 * {@link #finish()} collapses the bit-set to the reported value - {@code -1} if any
 * negative was seen, otherwise the {@code 0} or {@code 1} already held.
 *
 * <p>Two {@code int} values are reserved sentinels rather than real values, and are
 * handled specially rather than being encoded:
 * {@link Combiner#UI_ENTRY_VALUE_NOT_PRESENT} (no contribution - skipped) and
 * {@link Combiner#UI_ENTRY_UNKNOWN_VALUE} (unknown to the player). Both pass
 * through the collapse untouched, which matters because both have bit 1 set:
 * bit-testing them would silently report an absent or unlearned property as
 * cancelled. The third sentinel, {@link Combiner#UI_ENTRY_RESIST0_RES_VUL}, is
 * meaningful only to the resistance combiner: here, as in C, it is a positive value
 * like any other.
 *
 * <p>Class LogicalOrWithCancelCombiner coded before 261229, commented in full on 261229.
 *
 * @author Rowan Crowther
 */
public class LogicalOrWithCancelCombiner implements Combiner, Cloneable {
    /**
     * The fold currently in progress: created by {@link #init(int, int) init}, updated by
     * {@link #accum(int, int) accum}, and read by {@link #finish() finish} and {@link #clone()
     * clone}. {@code null} until the first call to {@code init}. Its
     * {@link UIEntryCombinerState#getAccum() accum} and
     * {@link UIEntryCombinerState#getAccumAux() accumAux} hold the bit-sets, not the figures
     * reported. Its negative accumulators stand for C's {@code work} scratch, which this row
     * never allocates, so they stay at {@code 0}. This field replaces the C original's
     * caller-owned {@code struct ui_entry_combiner_state}, which the init, accum and finish
     * functions in {@code ui-entry-combiner.c} take as an argument.
     *
     * <p>Field state coded before 261229, commented in full on 261229.
     */
    private UIEntryCombinerState state;

    /**
     * Bit 0 of a channel's bit-set: at least one positive contribution has been seen. C writes it as
     * a bare {@code 1} and explains it in the comment above
     * {@code logical_or_with_cancel_combine_init} ({@code ui-entry-combiner.c}). With no negative
     * seen, it is also the figure reported.
     *
     * <p>Field POSITIVE_SEEN coded on 261229, commented in full on 261229.
     */
    private static final int POSITIVE_SEEN = 1;

    /**
     * Bit 1 of a channel's bit-set: at least one negative contribution has been seen. C writes it as
     * a bare {@code 2} and explains it in the comment above
     * {@code logical_or_with_cancel_combine_init} ({@code ui-entry-combiner.c}). It is never
     * reported as it stands: {@link #collapse(int) collapse} turns any total holding it into
     * {@code -1}.
     *
     * <p>Field NEGATIVE_SEEN coded on 261229, commented in full on 261229.
     */
    private static final int NEGATIVE_SEEN = 2;

    /**
     * Begins a fresh streaming fold, seeding both channels with the first
     * contribution encoded as a bit-set: {@code 1} for a positive value, {@code 2}
     * for a negative one, {@code 0} for zero. The port of
     * {@code logical_or_with_cancel_combine_init} ({@code ui-entry-combiner.c}). A
     * NOT_PRESENT or UNKNOWN seed is stored as-is rather than encoded, so an absent
     * or unknown first contribution stays distinguishable from a genuine zero.
     *
     * <p>The negative-accumulator fields are explicitly zeroed, mirroring the C's
     * {@code st->work = 0}. In the C, {@code work} is a {@code void *} scratch
     * pointer that only {@code RESIST_0} allocates (as a two-{@code int} array of
     * most-negative accumulators, which is what {@code negAccum}/{@code negAccumAux}
     * model here); this row merely nulls it. Note that despite the name, this
     * combiner's own "negative" bookkeeping lives in bit 1 of {@code accum}, not in
     * those fields.
     *
     * <p>Function init coded before 261229, changed to call {@link #encode(int) encode}
     * on 261229, commented in full on 261229.
     *
     * @param v the value channel of the first contribution
     * @param a the auxiliary channel of the first contribution
     */
    @Override
    public void init(int v, int a) {
        state = new UIEntryCombinerState();

        state.setNegAccum(0);
        state.setNegAccumAux(0);

        if (v == UI_ENTRY_UNKNOWN_VALUE || v == UI_ENTRY_VALUE_NOT_PRESENT) {
            state.setAccum(v);
        } else {
            int seed = encode(v);
            state.setAccum(seed);
        }

        if (a == UI_ENTRY_UNKNOWN_VALUE || a == UI_ENTRY_VALUE_NOT_PRESENT) {
            state.setAccumAux(a);
        } else {
            int seed = encode(a);
            state.setAccumAux(seed);
        }
    }

    /**
     * Folds a single contribution {@code x} into a running bit-set accumulator,
     * honouring the NOT_PRESENT and UNKNOWN sentinels. The port of
     * {@code logical_or_with_cancel_combine_accum_help} ({@code ui-entry-combiner.c});
     * the C original mutates {@code *accum} in place, whereas this returns the new
     * accumulator (Java has no pointer-to-int).
     *
     * <p>The rules, in order: a NOT_PRESENT contribution changes nothing; an
     * UNKNOWN contribution promotes an absent accumulator to UNKNOWN but otherwise
     * leaves it alone, and in either case stops there; a real contribution onto an
     * absent-or-unknown accumulator replaces it with its own encoding; otherwise
     * the corresponding bit is OR-ed in.
     *
     * <p>A zero contribution deliberately falls off the end of that chain and
     * changes nothing - it is neither a positive nor a negative sighting. The C
     * expresses this as an {@code if}/{@code else if} with no trailing
     * {@code else}, and the distinction matters: treating zero as negative would
     * set bit 1 and cancel the whole entry to {@code -1} at
     * {@link #finish()}.
     *
     * <p>Function logicalOrWithCancelCombineAccumHelp coded before 261229, changed to call
     * {@link #encode(int) encode} on 261229, commented in full on 261229.
     *
     * @param x    the incoming contribution (possibly a sentinel)
     * @param accum the current bit-set accumulator (possibly a sentinel)
     * @return the updated accumulator: {@code 0}, {@code 1}, {@code 2}, {@code 3},
     * or a sentinel
     */
    private int logicalOrWithCancelCombineAccumHelp(int x, int accum) {
        int result = accum;

        if (x == UI_ENTRY_VALUE_NOT_PRESENT)
            return result;

        if (x == UI_ENTRY_UNKNOWN_VALUE) {
            if (accum == UI_ENTRY_VALUE_NOT_PRESENT) {
                result = UI_ENTRY_UNKNOWN_VALUE;
            }
            return result;
        }

        if (accum == UI_ENTRY_UNKNOWN_VALUE || accum == UI_ENTRY_VALUE_NOT_PRESENT) {
            result = encode(x);
        } else if (x > 0)
            result = accum | POSITIVE_SEEN;
        else if (x < 0)
            result = accum | NEGATIVE_SEEN;
        // No else, as in C: zero is neither a positive nor a negative, so it sets no bit.

        return result;
    }

    /**
     * Folds one further contribution into the running state, updating the bit-set
     * on both channels via {@link #logicalOrWithCancelCombineAccumHelp}. The port of
     * {@code logical_or_with_cancel_combine_accum} ({@code ui-entry-combiner.c}).
     * NOT_PRESENT and UNKNOWN inputs are handled by that helper rather than being
     * encoded. {@link #init(int, int) init} must have been called first.
     *
     * <p>Function accum coded before 261229, commented in full on 261229.
     *
     * @param v the value channel of this contribution
     * @param a the auxiliary channel of this contribution
     */
    @Override
    public void accum(int v, int a) {
        int newAccum = logicalOrWithCancelCombineAccumHelp(v, state.getAccum());
        int newAccumAux = logicalOrWithCancelCombineAccumHelp(a, state.getAccumAux());
        state.setAccum(newAccum);
        state.setAccumAux(newAccumAux);
    }

    /**
     * Completes the streaming fold by collapsing each channel's bit-set into the
     * value actually reported. This is real work rather than a formality: the C
     * original gives this row its own {@code logical_or_with_cancel_combine_finish}
     * ({@code ui-entry-combiner.c}). Only {@code RESIST_0} also has a finishing
     * function of its own; the other seven rows use {@code dummy_combine_finish}.
     *
     * <p>The rule is that any negative cancels everything: if bit 1 is set the
     * channel becomes {@code -1}, whatever else was seen. Otherwise the
     * accumulator is already {@code 0} or {@code 1} and is reported unchanged. The
     * C asserts that invariant in the {@code else} branch; the assertion compiles
     * away under {@code NDEBUG} and carries no behaviour, so it has no counterpart
     * here.
     *
     * <p>A channel holding NOT_PRESENT or UNKNOWN is reported as it stands; see
     * {@link #collapse(int) collapse}, which does the work for each channel.
     *
     * <p>The C collapses in place, in the caller's struct. Here the result is a fresh
     * {@link UIEntryCombinerState} and the accumulator keeps its bit-set form, so a
     * caller cannot reach through the returned object and disturb a fold that may
     * still be running. Calling this twice gives the same answer both times.
     *
     * <p>Function finish coded before 261229, changed to call {@link #collapse(int) collapse}
     * on 261229, commented in full on 261229.
     *
     * @return a snapshot of the collapsed value and auxiliary channels, each
     * {@code -1}, {@code 0}, {@code 1}, or a sentinel
     */
    @Override
    public UIEntryCombinerState finish() {
        UIEntryCombinerState result = new UIEntryCombinerState();

        int newAccum = collapse(state.getAccum());
        int newAccumAux = collapse(state.getAccumAux());

        result.setAccum(newAccum);
        result.setAccumAux(newAccumAux);

        return result;
    }

    /**
     * One-shot array form of the fold, the counterpart to C's
     * {@code logical_or_with_cancel_vec}: folds whole arrays of values and
     * auxiliaries in a single call instead of streaming them through
     * {@code init}/{@code accum}.
     *
     * <p>Because this row has a real finishing step, {@code vec} has to do both
     * halves of the job: fold every element into the bit-set, then collapse it. The C
     * writes that collapse out again rather than calling its finish function, which is
     * why the same bit-test appears four times over in the original; here all four are
     * calls to {@link #collapse(int) collapse}.
     *
     * <p>Like {@link LogicalOrCombiner} and unlike the arithmetic rows, this does
     * not seed from element 0: both channels start at
     * {@link Combiner#UI_ENTRY_VALUE_NOT_PRESENT} and every element - including the
     * first - is folded in through the same helper, which is why the loops run from
     * {@code 0} rather than {@code 1}. When {@code n} is 0 or less nothing is folded,
     * so both channels stay NOT_PRESENT without needing a special case.
     *
     * <p>Note that {@code n}, not the list size, bounds the fold - matching the C's
     * {@code for (i = 0; i < n; ++i)} over a bare {@code const int *} - so any tail
     * beyond {@code n} is ignored. The under-length guard has no counterpart in the
     * C, whose pointers carry no length to check; it is a port-level defence, and
     * returns {@code null} to stay consistent with the rest of the combiner family.
     *
     * <p>Unlike the streaming path this does not touch or depend on the instance
     * {@code state}; it returns a fresh result.
     *
     * <p>Function vec coded before 261229, changed to call {@link #collapse(int) collapse}
     * on 261229, commented in full on 261229.
     *
     * @param n      the number of contributions to combine
     * @param values the value channel of each contribution (at least {@code n} long)
     * @param auxs   the auxiliary channel of each contribution (at least {@code n} long)
     * @return a state holding the collapsed value and auxiliary channels, or
     * {@code null} if either input list is shorter than {@code n}
     */
    @Override
    public UIEntryCombinerState vec(int n, List<Integer> values, List<Integer> auxs) {
        if (n > values.size() || n > auxs.size())
            return null;

        // Start at NOT_PRESENT, not element 0, so that the helper encodes the first element too.
        int accumTotal = UI_ENTRY_VALUE_NOT_PRESENT;
        for (int index = 0; index < n; index++) {
            accumTotal = logicalOrWithCancelCombineAccumHelp(values.get(index), accumTotal);
        }
        accumTotal = collapse(accumTotal);

        int accumAuxTotal = UI_ENTRY_VALUE_NOT_PRESENT;
        for (int index = 0; index < n; index++) {
            accumAuxTotal = logicalOrWithCancelCombineAccumHelp(auxs.get(index), accumAuxTotal);
        }
        accumAuxTotal = collapse(accumAuxTotal);

        UIEntryCombinerState result = new UIEntryCombinerState();
        result.setAccum(accumTotal);
        result.setAccumAux(accumAuxTotal);

        return result;
    }

    /**
     * Reduces one channel's bit-set to the figure reported: {@code -1} if any negative
     * contribution was seen, otherwise the {@code 0} or {@code 1} already held. A
     * NOT_PRESENT or UNKNOWN total is returned as it stands. The C has no function of
     * its own for this, and writes it out for each channel in
     * {@code logical_or_with_cancel_combine_finish} and
     * {@code logical_or_with_cancel_vec} ({@code ui-entry-combiner.c}).
     *
     * <p>Function collapse coded on 261229, commented in full on 261229.
     *
     * @param current a channel's total once every contribution has been folded in
     * @return {@code -1}, {@code 0}, {@code 1}, or the sentinel passed in
     */
    private int collapse(int current) {
        // Both sentinels have bit 1 set, so without this guard they would be reported as -1.
        if (current != UI_ENTRY_UNKNOWN_VALUE && current != UI_ENTRY_VALUE_NOT_PRESENT) {
            if ((current & NEGATIVE_SEEN) != 0)
                return -1;
        }

        return current;
    }

    /**
     * Turns one real contribution into its bit: {@link #POSITIVE_SEEN} for a positive
     * value, {@link #NEGATIVE_SEEN} for a negative one, and {@code 0}, neither bit, for
     * zero. The C has no function of its own for this, and writes it out in
     * {@code logical_or_with_cancel_combine_init} and
     * {@code logical_or_with_cancel_combine_accum_help} ({@code ui-entry-combiner.c}).
     *
     * <p>Callers must deal with NOT_PRESENT and UNKNOWN first. Both are large positive
     * numbers, and there is no check for them here, so either would come back as
     * {@link #POSITIVE_SEEN}.
     *
     * <p>Function encode coded on 261229, commented in full on 261229.
     *
     * @param seed the contribution to encode, never NOT_PRESENT or UNKNOWN
     * @return {@link #POSITIVE_SEEN}, {@link #NEGATIVE_SEEN}, or {@code 0} for neither
     */
    private int encode(int seed) {
        return (seed > 0) ? POSITIVE_SEEN : ((seed < 0) ? NEGATIVE_SEEN : 0);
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
     * <p>Function clone coded before 261229, commented in full on 261229.
     *
     * @return an independent copy of this combiner
     */
    @Override
    public final Combiner clone() {
        if (state == null)
            return new LogicalOrWithCancelCombiner();

        UIEntryCombinerState thisState = state;
        UIEntryCombinerState newState = new UIEntryCombinerState();
        newState.setAccum(thisState.getAccum());
        newState.setAccumAux(thisState.getAccumAux());
        newState.setNegAccum(thisState.getNegAccum());
        newState.setNegAccumAux(thisState.getNegAccumAux());

        LogicalOrWithCancelCombiner result = new LogicalOrWithCancelCombiner();
        result.state = newState;

        return result;
    }
}
