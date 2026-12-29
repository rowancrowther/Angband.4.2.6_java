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

import java.util.stream.Stream;

/**
 * The name-indexed table of value-combining algorithms a UI entry can bind to, one
 * constant per way several contributing values (a resistance, a stat bonus, a
 * sustain flag, ...) fold down into the single figure actually displayed for it.
 * Mirrors the C original's alphabetically-sorted {@code combiners[]} table
 * ({@code ui-entry-combiner.c}) together with the two functions that index it,
 * {@code ui_entry_combiner_lookup(name)} and {@code ui_entry_combiner_get_funcs(ind)}
 * ({@code ui-entry-combiner.h}): each named constant here (other than {@link #NONE})
 * holds the {@link Combiner} prototype the C row's four function pointers become,
 * {@link #lookupStrictNoSentinel(String)} finds a constant by its C name, and
 * {@link #init(int, int)} is the Java equivalent of fetching a row's functions and
 * starting a fold on them.
 *
 * <p>{@link #NONE} is the Java counterpart of a C {@code combiner_index} of zero:
 * no name matched, or none has been bound. It is a state to refuse, not a way of
 * combining. In C, {@code hatch_embryo} ({@code ui-entry.c}) rejects a new entry
 * with no combiner, and the code that goes on to fetch a combiner's functions, in
 * {@code ui-entry.c}, {@code ui-entry-renderers.c} and {@code ui-equip-cmp.c},
 * asserts that there is one. The port carries the same precondition by leaving
 * {@link #NONE}'s prototype {@code null}, so calling {@link #init(int, int)} on it
 * fails fast with a {@code NullPointerException} rather than silently folding
 * nothing.
 *
 * <p>Class CombinerName coded before 260916, commented in full on 261229.
 *
 * @author Rowan Crowther
 */
public enum CombinerName {
    /**
     * No combining algorithm bound. Mirrors a C {@code combiner_index} of zero, which
     * C refuses in a new UI entry and never folds with. Carries no {@link Combiner}
     * prototype, so {@link #init(int, int)} must never be called on it. C's
     * {@code combiners[]} table has no row of this name, so a data file cannot ask for
     * it: see {@link #lookupStrictNoSentinel(String)}.
     *
     * <p>coded before 260916, commented in full on 260916, account of C corrected on
     * 261229.
     */
    NONE(null),
    /**
     * Sums the contributing values. The {@code "ADD"} row of C's {@code
     * combiners[]} table ({@code simple_combine_init}, {@code add_combine_accum},
     * {@code dummy_combine_finish}, {@code add_vec} - {@code ui-entry-combiner.c});
     * full semantics live on {@link AddCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    ADD(new AddCombiner()),
    /**
     * Bitwise-ORs the contributing values together. The {@code "BITWISE_OR"} row of
     * C's {@code combiners[]} table ({@code simple_combine_init}, {@code
     * bitwise_or_combine_accum}, {@code dummy_combine_finish}, {@code
     * bitwise_or_vec} - {@code ui-entry-combiner.c}); full semantics live on
     * {@link BitwiseOrCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    BITWISE_OR(new BitwiseOrCombiner()),
    /**
     * Takes the first contributing value and ignores the rest. The {@code "FIRST"}
     * row of C's {@code combiners[]} table ({@code simple_combine_init}, {@code
     * dummy_combine_accum}, {@code dummy_combine_finish}, {@code first_vec} -
     * {@code ui-entry-combiner.c}); full semantics live on {@link FirstCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    FIRST(new FirstCombiner()),
    /**
     * Takes the largest contributing value. The {@code "LARGEST"} row of C's
     * {@code combiners[]} table ({@code simple_combine_init}, {@code
     * largest_combine_accum}, {@code dummy_combine_finish}, {@code largest_vec} -
     * {@code ui-entry-combiner.c}); full semantics live on {@link LargestCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    LARGEST(new LargestCombiner()),
    /**
     * Takes the last contributing value seen. The {@code "LAST"} row of C's
     * {@code combiners[]} table ({@code simple_combine_init}, {@code
     * last_combine_accum}, {@code dummy_combine_finish}, {@code last_vec} -
     * {@code ui-entry-combiner.c}); full semantics live on {@link LastCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    LAST(new LastCombiner()),
    /**
     * Logical-ORs the contributing values (true if any contributor is true). The
     * {@code "LOGICAL_OR"} row of C's {@code combiners[]} table ({@code
     * logical_combine_init}, {@code logical_or_combine_accum}, {@code
     * dummy_combine_finish}, {@code logical_or_vec} - {@code ui-entry-combiner.c});
     * full semantics live on {@link LogicalOrCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    LOGICAL_OR(new LogicalOrCombiner()),
    /**
     * Logical-ORs the contributing values, except that any negative value overrides
     * every positive one: the result is {@code -1} if a negative was seen, otherwise
     * {@code 1} if a positive was, otherwise {@code 0}. So {@code +3} with {@code -2}
     * gives {@code -1}, not {@code 0}. The {@code "LOGICAL_OR_WITH_CANCEL"} row of C's
     * {@code combiners[]} table ({@code logical_or_with_cancel_combine_init}, {@code
     * logical_or_with_cancel_combine_accum}, {@code
     * logical_or_with_cancel_combine_finish}, {@code logical_or_with_cancel_vec} -
     * {@code ui-entry-combiner.c}); full semantics live on
     * {@link LogicalOrWithCancelCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916, account of cancelling
     * corrected on 261229.
     */
    LOGICAL_OR_WITH_CANCEL(new LogicalOrWithCancelCombiner()),
    /**
     * Combines elemental resistance values, treating a resistance-and-vulnerability
     * pair without an immunity ({@link Combiner#UI_ENTRY_RESIST0_RES_VUL}) as a
     * special case rather than an ordinary value. The {@code "RESIST_0"} row of
     * C's {@code combiners[]} table ({@code resist_0_combine_init}, {@code
     * resist_0_combine_accum}, {@code resist_0_combine_finish}, {@code
     * resist_0_vec} - {@code ui-entry-combiner.c}); full semantics live on
     * {@link Resist0Combiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    RESIST_0(new Resist0Combiner()),
    /**
     * Takes the smallest contributing value. The {@code "SMALLEST"} row of C's
     * {@code combiners[]} table ({@code simple_combine_init}, {@code
     * smallest_combine_accum}, {@code dummy_combine_finish}, {@code smallest_vec} -
     * {@code ui-entry-combiner.c}); full semantics live on {@link SmallestCombiner}.
     *
     * <p>coded before 260916, commented in full on 260916.
     */
    SMALLEST(new SmallestCombiner());

    /**
     * The prototype {@link Combiner} for this name, cloned by
     * {@link #init(int, int)} to start each independent fold. Corresponds to the
     * function-pointer bundle a row of C's {@code combiners[]} table carries
     * ({@code struct ui_entry_combiner_funcs}, {@code ui-entry-combiner.h});
     * {@code null} for {@link #NONE}, which has no row of its own.
     *
     * <p>Field combiner coded before 260916, commented in full on 260916, C file name
     * corrected on 261229.
     */
    private final Combiner combiner;

    /**
     * Associates this constant with its prototype combining algorithm.
     *
     * <p>Function CombinerName coded before 260916, commented in full on 260916.
     *
     * @param combiner the prototype {@link #init(int, int)} clones for each fold,
     *                 or {@code null} for {@link #NONE}
     */
    CombinerName(Combiner combiner) {
        this.combiner = combiner;
    }

    /**
     * Finds the combiner with a given name, compared exactly, as C's
     * {@code ui_entry_combiner_lookup} ({@code ui-entry-combiner.c}) compares it with
     * {@code strcmp}. {@code "ADD"} gives {@link #ADD}, while {@code "add"} gives
     * {@code null}.
     *
     * <p>It differs from a search of C's {@code combiners[]} table in one name:
     * {@code "NONE"} finds {@link #NONE}, which has no row there.
     * {@link #lookupStrictNoSentinel(String)} refuses that too, and is the one to use
     * on a name from a data file.
     *
     * <p>Function lookupStrict coded on 261229, commented in full on 261229.
     *
     * @param combine the combiner's name; may be {@code null}
     * @return the matching constant, or {@code null} for a name in the wrong case, an
     *         unknown name or {@code null}
     */
    public static CombinerName lookupStrict(String combine) {
        if (combine == null) return null;

        return Stream.of(values()).filter(c -> combine.equals(c.name())).findFirst().orElse(null);
    }

    /**
     * Finds the combiner a data file's {@code combine:} directive names, accepting
     * exactly the nine names in C's {@code combiners[]} table. The port of
     * {@code ui_entry_combiner_lookup} ({@code ui-entry-combiner.c}): it is
     * {@link #lookupStrict(String)} with {@link #NONE} answered as "not found". Where
     * this gives {@code null}, C's function returns zero, and {@code parse_entry_combine}
     * ({@code ui-entry.c}) then returns {@code PARSE_ERROR_INVALID_VALUE}, as
     * {@code parse_renderer_combine} ({@code ui-entry-renderers.c}) does for a renderer's
     * {@code combine:} line. C searches its table by halves, which works because the rows
     * are in alphabetical order; this searches the constants in turn, with the same
     * answer for every name.
     *
     * <p>Function lookupStrictNoSentinel coded on 261229, commented in full on 261229.
     *
     * @param combine the combiner's name; may be {@code null}
     * @return the matching constant, never {@link #NONE}, or {@code null} if C's table
     *         has no row of that name
     */
    public static CombinerName lookupStrictNoSentinel(String combine) {
        CombinerName result = lookupStrict(combine);

        if (result == NONE)
            return null;

        return result;
    }

    /**
     * Starts a fresh, independent streaming fold under this algorithm, seeded with
     * the first contributing value and auxiliary value. Clones {@link #combiner}
     * and calls {@link Combiner#init(int, int) init} on the clone, mirroring
     * {@code ui_entry_combiner_get_funcs(index, &funcs)} followed by {@code
     * funcs.init_func(v, a, &cst)} on a fresh caller-owned state struct in the C
     * original ({@code ui-entry.c}) - cloning the prototype is how the port gets
     * that same fresh, isolated state, since {@link Combiner} implementations
     * (unlike C's stateless functions) hold their fold state internally rather
     * than in a caller-supplied struct. C asserts, rather than carry on, if there are no
     * functions to fetch for the index; see {@link #NONE}.
     *
     * <p>Function init coded before 260916, commented in full on 261229.
     *
     * @param v the value channel of the first contribution
     * @param a the auxiliary channel of the first contribution
     * @return a fresh, independent combiner instance with the fold under way
     * @throws NullPointerException if this constant is {@link #NONE}, which has no
     *                              prototype to clone
     */
    public Combiner init(int v, int a) {
        Combiner result = this.combiner.clone();
        result.init(v, a);
        return result;
    }

    /**
     * Returns the prototype {@link Combiner} for this name, without cloning it. This is
     * the nearest port of {@code ui_entry_combiner_get_funcs}
     * ({@code ui-entry-combiner.c}), which copies out the row's functions and returns
     * nonzero for an index with no row; here {@link #NONE} gives {@code null}.
     *
     * <p>The prototype is shared by every caller, and a combiner holds its own fold
     * state, so a streaming fold must be run on a {@link Combiner#clone() clone} or
     * started with {@link #init(int, int)}. {@link Combiner#vec vec} leaves that state
     * alone.
     *
     * <p>Function getCombiner coded before 261229, commented in full on 261229.
     *
     * @return the shared prototype, or {@code null} for {@link #NONE}
     */
    public Combiner getCombiner() {
        return combiner;
    }
}
