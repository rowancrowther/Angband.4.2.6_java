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

import java.util.List;

/**
 * The read-only half of a flag set — the questions {@code z-bitflag.c} asks of a {@link Flag},
 * with no way to change it.
 *
 * <p>There is no counterpart to this in the C original, and that is the point. The functions in
 * {@code z-bitflag.c} take an array they only read as {@code const bitflag *}, so the compiler
 * stops them writing to it; a Java method handed a {@link Flag} can set and clear it whatever its
 * author meant to allow. This interface restores the distinction: a parameter or return type
 * declared as a {@code FlagView} says the flags are to be read, and nothing about the type lets
 * the holder do otherwise. C is not strict about it everywhere: {@code test_spells}
 * ({@code mon-spell.c}) only reads its flags but takes a plain {@code bitflag *}.
 *
 * <p>The methods here port the functions of {@code z-bitflag.c} that write to no array:
 * {@code flag_has}, {@code flag_count}, {@code flag_is_empty}, {@code flag_is_full},
 * {@code flag_is_inter}, {@code flag_is_subset}, {@code flag_is_equal}, {@code flags_test} and
 * {@code flags_test_all}. The one left out is {@code flag_next}: a loop over the view does its
 * job, and its approximate port, {@link Flag#next}, is deprecated.
 *
 * <p>{@link Flag} also has some read-only methods of its own that are not offered here:
 * {@link Flag#toList}, {@link Flag#hasOtherThan} and the varargs forms of {@code test} and
 * {@code testAll}.
 *
 * <p>Extending {@link Iterable} is what makes an enhanced-for loop over a view possible. The
 * comparison methods below take a {@code FlagView} rather than a {@code Flag} because reading the
 * other set is all they need to do.
 *
 * <p><b>The line is drawn at the argument, not at the method.</b> {@link Flag#union},
 * {@link Flag#inter}, {@link Flag#diff} and {@link Flag#copyFrom} all mutate — but each mutates
 * its <em>receiver</em> and only reads its argument, so each takes a {@code FlagView} too. The
 * other mutators take no flag set as an argument: {@code on}, {@code onDbg}, {@code off},
 * {@code wipe}, {@code setAll}, {@code negate}, {@code set}, {@code clear}, {@code init},
 * {@code mask}, {@code grab} and {@code drop}. Every mutator is on {@link Flag} only.
 *
 * <p>A view is not an immutable value. It withholds mutation from whoever holds the view; it says
 * nothing about whoever holds the underlying {@link Flag}, who can still change it underneath.
 * A caller that needs a value nobody else can change needs a copy, as
 * {@link uk.co.jackoftradesltd.middle.player.PlayerUpkeep#getRedrawFlags} gives.
 *
 * <p>Interface FlagView coded on 260818, commented in full on 261228, the argument/receiver note
 * added on 260818 once the four mutators took views, {@code next} removed on 261228.
 *
 * @param <E> the enum type whose constants are the individual flags
 * @author Rowan Crowther
 */
public interface FlagView<E extends Enum<E>> extends Iterable<E> {
    /**
     * Reports whether a single flag is switched on — the port of C's {@code flag_has}.
     *
     * <p>C answers false for flag 0, {@code FLAG_END}, without looking at the array. An enum's
     * {@code NONE} constant stands for that 0 but gets no special case: it is off unless someone
     * has switched it on by name, and {@link Flag#setAll} and {@link Flag#negate} never do.
     * C's debug form, {@code flag_has_dbg}, adds only a bounds check that an enum-typed argument
     * cannot fail, so this method stands for both.
     *
     * <p>Function has coded before 261228, commented in full on 261228.
     *
     * @param flag the flag to test
     * @return {@code true} if the flag is on
     */
    boolean has(E flag);

    /**
     * Counts the flags currently switched on — the port of C's {@code flag_count}.
     *
     * <p>C counts every bit of every byte, so after {@code flag_setall} or {@code flag_negate} it
     * also counts the padding bits above the last named flag. There is no padding here, so only
     * named flags are counted.
     *
     * <p>Function count coded before 261228, commented in full on 261228.
     *
     * @return the number of flags that are on
     */
    int count();

    /**
     * Reports whether no flag at all is switched on — the port of C's {@code flag_is_empty}.
     *
     * <p>C looks for any non-zero byte, so a padding bit left above the last named flag makes a
     * set "not empty". There is no padding here, so the answer rests on the named flags alone.
     *
     * <p>Function isEmpty coded before 261228, commented in full on 261228.
     *
     * @return {@code true} if every flag is off
     */
    boolean isEmpty();

    /**
     * Reports whether every flag is switched on — the port of C's {@code flag_is_full}.
     *
     * <p>See {@link Flag#isFull} for the deliberate divergence here: C also requires the
     * padding bits above the last named flag to be set, which this port has no equivalent of.
     * An enum's {@code NONE} constant, which stands for C's flag 0, is not counted as a flag: it
     * need not be on, and having it on does not make up for a flag that is off.
     *
     * <p>Method isFull coded on 260818, commented in full on 261228.
     *
     * @return {@code true} if every flag except {@code NONE} is on
     */
    boolean isFull();

    /**
     * Reports whether this set and another share at least one flag — the port of C's
     * {@code flag_is_inter}. Tests for an intersection; it does not form one.
     *
     * <p>C ANDs the two arrays byte by byte and stops at the first non-zero result. If either set
     * is empty the answer is false.
     *
     * <p>Function isInter coded before 261228, commented in full on 261228.
     *
     * @param other the set to compare against
     * @return {@code true} if some flag is on in both sets
     */
    boolean isInter(FlagView<E> other);

    /**
     * Reports whether {@code other} is a subset of this set — the port of C's
     * {@code flag_is_subset}. Note the direction: it is the argument that must be contained,
     * which is the same way round as the C function's two array parameters.
     *
     * <p>C answers false on the first byte where {@code ~flags1[i] & flags2[i]} is non-zero,
     * with this set as {@code flags1}. An empty {@code other} is therefore a subset of every set,
     * including an empty one.
     *
     * <p>Function isSubset coded before 261228, commented in full on 261228.
     *
     * @param other the set that must be contained in this one
     * @return {@code true} if every flag on in {@code other} is also on here
     */
    boolean isSubset(FlagView<E> other);

    /**
     * Reports whether two sets have exactly the same flags on — the port of C's
     * {@code flag_is_equal}.
     *
     * <p>C is a {@code memcmp} of the two whole arrays, padding bits included. Here only the
     * named flags (and a {@code NONE} switched on by name) can differ.
     *
     * <p>Function isEqual coded before 261228, commented in full on 261228.
     *
     * @param other the set to compare against
     * @return {@code true} if the two sets match flag for flag
     */
    boolean isEqual(FlagView<E> other);

    /**
     * Reports whether <em>any</em> of the given flags is switched on — the port of C's
     * {@code flags_test}.
     *
     * <p>C takes a variable argument list ended by {@code FLAG_END}; the list's own length does
     * that job here, so a {@code NONE} in the middle of it does not cut it short. An empty list
     * gives {@code false}.
     *
     * <p>Function test coded before 261228, commented in full on 261228.
     *
     * @param flags the flags to look for
     * @return {@code true} if at least one of them is on
     */
    boolean test(List<E> flags);

    /**
     * Reports whether <em>all</em> of the given flags are switched on — the port of C's
     * {@code flags_test_all}. The all-or-nothing counterpart to {@link #test}.
     *
     * <p>As with {@link #test}, the list's length replaces C's closing {@code FLAG_END}. An empty
     * list gives {@code true}, whatever the set holds, because no flag in it is missing.
     *
     * <p>Function testAll coded before 261228, commented in full on 261228.
     *
     * @param flags the flags that must all be on
     * @return {@code true} if every one of them is on
     */
    boolean testAll(List<E> flags);
}
