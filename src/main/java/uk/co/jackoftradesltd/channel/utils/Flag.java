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

import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Function;

/**
 * A type-safe wrapper around an {@link EnumSet} that emulates Angband's C
 * "flag set" bit-arrays (the {@code flag_*} and {@code flags_*} functions in
 * {@code src/z-bitflag.c}). The C game stores collections of boolean traits —
 * monster flags, object flags, etc. — as packed bit arrays and manipulates them
 * with set/clear/test/union/intersection operations; this class provides the
 * same operations over a Java enum so callers get the same semantics with
 * compile-time safety instead of raw bit indices.
 *
 * <p>The read-only half of the operations is declared on {@link FlagView}, which this class
 * implements; the mutating half lives here. Where C takes a {@code const bitflag *} a port
 * should take a {@link FlagView}.
 *
 * <p>Most of the places this class departs from {@code z-bitflag.c} share one cause: a C
 * bit array is whole bytes, so it carries padding bits above the last named flag, and an
 * {@link EnumSet} has none. {@link #isFull}, {@link #count}, {@link #isEmpty} and
 * {@link #isEqual} each say what that means for them. The other departures are the
 * {@code FLAG_END} sentinel, below, and the "did anything change" return of {@link #inter}.
 * {@link #iterator}, {@link #toList}, {@link #hasOtherThan}, {@link #equals(Object)} and
 * {@link #hashCode()} are Java-side additions with no function in {@code z-bitflag.c}.
 *
 * <p><b>The {@code NONE} constant.</b> C keeps flag 0 back as {@code FLAG_END}, so it is never a
 * flag in any set. Many of the enums used here have a {@code NONE} as their first constant, which
 * stands for that 0. {@link #setAll}, {@link #negate} and {@link #isFull} leave it out, as C does.
 * No other method treats it specially: {@link #on} will switch it on if asked, after which
 * {@link #has} finds it, and it does not end a varargs list early as {@code FLAG_END} does in C.
 *
 * <p>{@link #grab} and {@link #drop} are not from {@code z-bitflag.c} either: they port
 * {@code grab_flag} and {@code remove_flag} in {@code datafile.c}, which turn a flag name from a
 * data file into a {@code flag_on} or {@code flag_off} call. Both report success as
 * {@code true}, the reverse of the {@code errr} those C functions return.
 *
 * <p>Class Flag coded before 260815, commented in full on 261007, updated on 261127 to list
 * {@code equals} and {@code hashCode}, updated on 261215 to list {@code grab} and {@code drop},
 * updated on 261228 to describe {@code NONE},
 * commented in full on 261228.
 *
 * @param <E> the enum type whose constants are the individual flags
 * @author Rowan Crowther
 */
public class Flag<E extends Enum<E>> implements FlagView<E> {
    /**
     * The flags currently switched on. Backs every instance method on this class; there is
     * no separate size field because an {@link EnumSet} needs none — it is exactly the enum's
     * constants, so there is no C-style padding beyond the last named flag.
     *
     * <p>Field flagSet coded before 260815, commented in full on 260915.
     */
    private final EnumSet<E> flagSet;

    /**
     * Every flag that can be on: all the enum's constants except its {@code NONE}, if it has one
     * (see {@link #getNone}). Built once by each constructor and read by {@link #isFull},
     * {@link #setAll}, {@link #negate} and {@link #next}.
     *
     * <p>Field all coded before 260815, commented in full on 261228, updated on 261228 to leave
     * {@code NONE} out.
     */
    private final EnumSet<E> all;
    /**
     * The enum class, retained so new {@link EnumSet}s can be built generically
     * (e.g. in {@link #copyFrom} and {@link #mask}).
     *
     * <p>Field eClass coded before 260815, commented in full on 260915.
     */
    private final Class<E> eClass;

    /**
     * Constructor, as this is a generic class, the type of flag set we are using has to be passed in.
     * The set starts empty, equivalent to the C caller declaring a {@code bitflag} array and
     * {@code memset}-ing it to zero (what {@link #wipe} does explicitly) rather than to
     * {@code flag_setall}'s 255.
     *
     * <p>Function Flag(Class) coded before 260815, commented in full on 260915, updated on 261228
     * to leave {@code NONE} out of {@link #all}.
     *
     * @param eClass The class of the enum
     */
    @Contract(mutates = "this")
    public Flag(@NotNull Class<E> eClass) {
        this.eClass = eClass;
        flagSet = EnumSet.noneOf(this.eClass);
        all = EnumSet.allOf(this.eClass);

        E none = getNone();
        if (none != null) {
            all.remove(none);
        }
    }

    /**
     * Constructor that starts the set with a single flag already switched on, equivalent to
     * declaring a {@code bitflag} array and calling {@code flag_on} once. Has no single C
     * counterpart of its own — C has no combined declare-and-set call — but is offered here
     * alongside the empty and varargs constructors as a convenience for the common case of a
     * set that begins with exactly one flag.
     *
     * <p>Function Flag(Class, Enum) coded before 260815, commented in full on 260915, updated on 261228
     * to leave {@code NONE} out of {@link #all}.
     *
     * @param eClass The class of the enum
     * @param flag   The single flag the set should start with switched on
     */
    public Flag(@NotNull Class<E> eClass, @NotNull E flag) {
        this.eClass = eClass;
        flagSet = EnumSet.of(flag);
        all = EnumSet.allOf(this.eClass);

        E none = getNone();
        if (none != null)
            all.remove(none);
    }

    /**
     * Constructor that starts the set with a number of flags already switched on, equivalent to
     * {@code flags_init} ({@code z-bitflag.c}) called on a freshly declared, still-zeroed
     * {@code bitflag} array. Note that {@link EnumSet#copyOf(Collection)} throws
     * {@link IllegalArgumentException} if {@code flags} is empty, since it then has no element
     * to infer the enum type from; C has no equivalent failure mode, as a zero-length
     * {@code FLAG_END}-terminated varargs list to {@code flags_init} legally produces an
     * all-clear array. Use {@link #Flag(Class)} for an empty set instead.
     *
     * <p>It is {@code @SafeVarargs} because the {@code flags} array is only read: it is wrapped
     * and copied into a new {@link EnumSet}, and is never written to, stored or returned, so no
     * value of the wrong type can get into it (no heap pollution). The {@code @NotNull} before
     * {@code E...} marks each element, as well as the array, as not-null, which matters because
     * {@link EnumSet#copyOf(Collection)} throws on a {@code null} element.
     *
     * <p>Function Flag(Class, Enum...) coded before 260815, updated on 261127 with
     * {@code @SafeVarargs}, commented in full on 261127, updated on 261228 to leave {@code NONE}
     * out of {@link #all}.
     *
     * @param eClass The class of the enum
     * @param flags  The flags the set should start with switched on; must not be empty
     */
    @SafeVarargs
    public Flag(@NotNull Class<E> eClass, @NotNull E... flags) {
        this.eClass = eClass;
        flagSet = EnumSet.copyOf(Arrays.asList(flags));
        all = EnumSet.allOf(this.eClass);

        E none = getNone();
        if (none != null)
            all.remove(none);
    }

    /**
     * Returns true if the incoming parameter is part of the flag set, and false otherwise.
     * Ports {@code flag_has} ({@code z-bitflag.c}). C also special-cases {@code flag == FLAG_END},
     * which is flag 0, returning false without touching the array. The nearest thing here is an
     * enum's {@code NONE} constant, which gets no special case: this answers true for it if it has
     * been switched on by name. {@link #setAll} and {@link #negate} never switch it on.
     *
     * <p>C also has {@code flag_has_dbg}, the form the {@code _has} wrapper macros expand to in a
     * debug build; it adds only a {@code quit_fmt} bounds check on the flag's byte offset, which
     * an enum-typed argument cannot violate, so it has no separate Java method and this one
     * stands for both.
     *
     * <p>Function has coded before 260815, commented in full on 261007, updated on 261228 to correct
     * the note on {@code FLAG_END}.
     *
     * @param flag The flag we are testing
     * @return true if flag is in set, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public boolean has(@NotNull E flag) {
        return flagSet.contains(flag);
    }

    /**
     * Gets the next flag which is set in this bitfield, strictly after {@code currentFlag}, in
     * enum declaration order. A deprecated, approximate port of {@code flag_next}
     * ({@code z-bitflag.c}); see the {@code @deprecated} note for how it differs and what to use
     * instead.
     *
     * <p>Walk-through: with {A, C, D} on, {@code next(A)} is C and {@code next(C)} is D. When
     * {@code currentFlag} is the last flag on, or is not on at all, the loop never reaches a
     * flag to return and the answer is the last constant of the enum, whether or not that
     * constant is on.
     *
     * <p>Function next coded before 260815, commented in full on 261007.
     *
     * @param currentFlag The current flag we are counting from
     * @return The next set flag, or the last flag in the enum if currentFlag isn't set, or there are no more set flags
     * after currentFlag
     * @deprecated Use the enhanced-for loop given by {@link #iterator()} instead. This method
     * cannot faithfully reproduce {@code flag_next} ({@code z-bitflag.c}) and should not be
     * relied on. C's version starts <em>at</em> the given flag rather than after it, and
     * signals exhaustion by returning the {@code FLAG_END} sentinel — a value that is not a
     * real flag. Not every enum here has a constant for that, so this returns the last declared
     * constant instead, which is a perfectly ordinary flag and so cannot be told apart from a genuine
     * hit. The C idiom this existed to support, {@code for (f = flag_next(fs, sz, FLAG_START);
     * f != FLAG_END; f = flag_next(fs, sz, f + 1))} ({@code datafile.c}), is expressed in this
     * port by iterating the set directly.
     */
    @Contract(pure = true)
    @CheckReturnValue
    @Deprecated
    public E next(@NotNull E currentFlag) {
        boolean found = false;

        for (E flag : flagSet) {
            if (found) return flag;
            if (flag.equals(currentFlag)) found = true;
        }

        return Collections.max(all);
    }

    /**
     * Returns an iterator over only the flags currently switched on, in enum
     * declaration order. This is what makes a {@code Flag} usable in an
     * enhanced-for loop (e.g. {@code for (E flag : someFlag)}), letting callers
     * visit the set flags directly instead of probing every enum constant with
     * {@link #has(Enum)}. The backing set is wrapped read-only, so the returned
     * iterator cannot mutate this {@code Flag} (its {@code remove()} throws).
     *
     * <p>Has no C counterpart — C's bit arrays are not iterable and every {@code flag_*} scan is
     * hand-written per call site (as {@link #next} once had to emulate). This is a Java-side
     * convenience that makes the enhanced-for loop possible.
     *
     * <p>Function iterator coded before 260815, commented in full on 260915.
     *
     * @return a read-only iterator over the flags that are on
     */
    @Override
    @CheckReturnValue
    @Contract(pure = true)
    @NotNull
    public Iterator<E> iterator() {
        return Collections.unmodifiableSet(flagSet).iterator();
    }

    /**
     * Counts the number of flags which are set in this flag set. Ports {@code flag_count}
     * ({@code z-bitflag.c}), which loops every byte and every bit within it, tallying set bits
     * one at a time; {@link EnumSet#size()} answers the same question in constant time because
     * an {@link EnumSet} only ever holds the flags that are actually on.
     *
     * <p>Padding divergence: C tallies every bit of every byte, so after {@code flag_setall} or
     * {@code flag_negate} has set the padding bits above the last named flag, {@code flag_count}
     * counts those too and can exceed the number of named flags. This port has no padding and
     * counts named flags only; see {@link #isFull} for the same divergence in full.
     *
     * <p>Function count coded before 260815, commented in full on 261007.
     *
     * @return The size of the set of flags which are on
     */
    @CheckReturnValue
    @Contract(pure = true)
    public int count() {
        return flagSet.size();
    }

    /**
     * Returns true if the set is empty, i.e. no flags are set to on, and false if one or more flags are set to be on.
     * Ports {@code flag_is_empty} ({@code z-bitflag.c}), which checks every byte of the array for a nonzero value;
     * {@link EnumSet#isEmpty()} answers the same question directly.
     *
     * <p>Padding divergence: C's byte test can read "not empty" while every named flag is off, if
     * {@code flag_negate} or {@code flag_setall} has left padding bits set above the last named
     * flag. This port has no padding bits, so it answers on the named flags alone; see
     * {@link #isFull}.
     *
     * <p>Function isEmpty coded before 260815, commented in full on 261007.
     *
     * @return True if there are no flags set on, false otherwise
     */
    @Contract(pure = true)
    @CheckReturnValue
    public boolean isEmpty() {
        return flagSet.isEmpty();
    }

    /**
     * Returns true if all flags in this set are set to on, in other words, set is the set of all flags
     *
     * <p><b>Deliberate divergence from the C original.</b> {@code flag_is_full}
     * ({@code z-bitflag.c}) compares each byte of the bit array against {@code -1}, so it
     * also requires the <em>padding</em> bits above the last named flag to be set. When the
     * number of flags is not a multiple of eight, C therefore answers false for a set whose
     * named flags were switched on one at a time, and true only once the padding is on too, as
     * after {@code flag_setall}, or {@code flag_negate} on an empty set. This port has no padding,
     * so it answers on the named flags alone, which is what a caller would actually mean.
     * {@code NONE} is not one of them: it need not be on, and having it on does not make up for a
     * flag that is off.
     *
     * <p>Nothing rests on the choice: {@code flag_is_full} is dead code in the C original.
     * It is called neither directly nor through any of the nine per-subsystem macros that
     * wrap it ({@code of_is_full}, {@code pf_is_full}, {@code rf_is_full}, ...), which are
     * themselves never invoked. It is carried here only so that the family is complete, and
     * so that a future caller has the sane semantics rather than the byte-padding one.
     *
     * <p>Function isFull coded before 260815, commented in full on 261228, updated on 261228 to
     * leave {@code NONE} out.
     *
     * @return true if all the flags in set are on, false otherwise
     */
    @Contract(pure = true)
    @CheckReturnValue
    public boolean isFull() {
        return flagSet.containsAll(all);
    }

    /**
     * Returns true if there is at least one element that exists in both this and other, and false otherwise.
     * Ports {@code flag_is_inter} ({@code z-bitflag.c}), which ANDs each byte of the two arrays
     * together and answers true on the first nonzero result; walking {@code other}'s set flags
     * and testing membership in this set is the same check expressed over an {@link EnumSet}.
     *
     * <p>Function isInter coded before 260815, commented in full on 260915.
     *
     * @param other the set we are comparing against
     * @return true if at least one flag is set in both this.set and other.set
     */
    @Contract(pure = true)
    @CheckReturnValue
    public boolean isInter(@NotNull FlagView<E> other) {
        for (E flag : other) {
            if (flagSet.contains(flag))
                return true;
        }

        return false;
    }

    /**
     * Compares two sets and returns true if the other is a subset of this. Ports
     * {@code flag_is_subset(flags1, flags2, size)} ({@code z-bitflag.c}) with this set standing
     * in for {@code flags1} and {@code other} for {@code flags2}: C answers false as soon as a
     * bit of {@code flags2} is set where the corresponding bit of {@code flags1} is clear
     * ({@code ~flags1[i] & flags2[i]}), which is exactly "some flag of other is missing from
     * this".
     *
     * <p>Function isSubset coded before 260815, commented in full on 260915.
     *
     * @param other the other set to compare
     * @return False if there exists one flag set in other which is not set in this, true otherwise
     */
    @Contract(pure = true)
    @CheckReturnValue
    public boolean isSubset(@NotNull FlagView<E> other) {
        for (E flag : other)
            if (!flagSet.contains(flag))
                return false;

        return true;
    }

    /**
     * Returns true if this and other have exactly the same flags set: every flag on in one is on in the other, and
     * every flag off in one is off in the other.
     *
     * <p>Ports {@code flag_is_equal} ({@code z-bitflag.c}), which is a raw {@code memcmp} of the
     * two backing byte arrays, so it also compares any padding bits above the last named flag.
     * As with {@link #isFull}, this port has no padding to compare, so mutual {@link #isSubset}
     * is exactly the same check restricted to the named flags — the two agree on every state
     * this port can actually represent.
     *
     * <p>Function isEqual coded before 260815, commented in full on 260915, updated on 261228 to
     * correct the first sentence.
     *
     * @param other the set we are comparing
     * @return True if both this and other have exactly the same pattern of flags set.
     */
    @Contract(pure = true)
    @CheckReturnValue
    public boolean isEqual(@NotNull FlagView<E> other) {
        return other.isSubset(this) && isSubset(other);
    }

    /**
     * Sets the flag in this flag set. Ports {@code flag_on} ({@code z-bitflag.c}), the release-build
     * path that every {@code _on} wrapper macro takes once {@code NDEBUG} is defined; see
     * {@link #onDbg} for the debug-build path, {@code flag_on_dbg}, that those macros normally
     * expand to.
     *
     * <p>Function on coded before 260815, commented in full on 260915.
     *
     * @param flag the flag to set
     * @return false if the flag was already set, true otherwise
     */
    @Contract(mutates = "this")
    public boolean on(@NotNull E flag) {
        if (flagSet.contains(flag))
            return false;

        flagSet.add(flag);
        return true;
    }

    /**
     * Removes a flag (switches it off) from this set. Ports {@code flag_off}
     * ({@code z-bitflag.c}), which clears the flag's bit and answers whether it was set.
     *
     * <p>Function off coded on 260830, commented in full on 261228.
     *
     * @param flag the flag to remove
     * @return true if the flag was there before the remove, false otherwise
     */
    @Contract(mutates = "this")
    public boolean off(@NotNull E flag) {
        if (flagSet.contains(flag)) {
            flagSet.remove(flag);
            return true;
        }
        return false;
    }

    /**
     * Sets all the flags in this set to off. Ports {@code flag_wipe} ({@code z-bitflag.c}), a
     * {@code memset(flags, 0, ...)} over the whole array; {@link EnumSet#clear()} does the same
     * with no padding to zero.
     *
     * <p>Function wipe coded before 260815, commented in full on 260915.
     */
    @Contract(mutates = "this")
    public void wipe() {
        flagSet.clear();
    }

    /**
     * Finds the enum's {@code NONE} constant, the one that stands for C's flag 0
     * ({@code FLAG_END}, {@code z-bitflag.h}), which is never a flag in a set. Has no C
     * counterpart, since C's flags simply start at {@code FLAG_START}, which is 1.
     *
     * <p>Only the first constant is looked at, and it counts if its name is {@code NONE} or ends in
     * {@code _NONE}, in any case. Both halves are needed: some enums have a real flag first, such
     * as {@code PR_MISC} in {@code PlayerRedraw}, and a later constant that happened to end in
     * {@code _NONE} would be a real flag. The enum must have at least one constant.
     *
     * <p>Worked examples: {@code ObjectFlag} gives {@code OF_NONE}, {@code RoomFlags} gives
     * {@code NONE}, {@code PlayerOptionEnum} gives {@code OP_none}, and {@code PlayerRedraw} gives
     * {@code null}.
     *
     * <p>Function getNone coded on 261228, commented in full on 261228.
     *
     * @return the {@code NONE} constant, or {@code null} if the enum's first constant is a real flag
     */
    private E getNone() {
        E first = eClass.getEnumConstants()[0];
        if (first.name().equalsIgnoreCase("NONE") ||
            first.name().toUpperCase(Locale.ROOT).endsWith("_NONE"))
            return first;

        return null;
    }

    /**
     * Set all the flags in this set to on. Ports {@code flag_setall} ({@code z-bitflag.c}), a
     * {@code memset(flags, 255, ...)} that also sets any padding bits above the last named
     * flag. This port has no padding, so adding every member of {@link #all} switches on exactly
     * the named flags that C's fill does.
     *
     * <p>{@code NONE} is always off afterwards, even if it was on before the call: C's fill has no
     * bit for flag 0, and {@code flag_has} answers false for it.
     *
     * <p>Function setAll coded before 260815, commented in full on 261228, updated on 261228 to
     * leave {@code NONE} off.
     */
    @Contract(mutates = "this")
    public void setAll() {
        flagSet.addAll(all);

        E first = getNone();
        if (first != null)
            flagSet.remove(first);
    }

    /**
     * Toggle the state of all the flags in the set. Ports {@code flag_negate}
     * ({@code z-bitflag.c}), which complements every byte of the array ({@code flags[i] = ~flags[i]});
     * this walks {@link #all} instead of a byte array, flipping membership flag by flag, which
     * reaches the same named flags without any padding bits to complement.
     *
     * <p>As with {@link #setAll}, {@code NONE} is always off afterwards.
     *
     * <p>Function negate coded before 260815, commented in full on 260915, updated on 261228 to
     * leave {@code NONE} off.
     */
    @Contract(mutates = "this")
    public void negate() {
        for (E flag : all) {
            if (flagSet.contains(flag))
                flagSet.remove(flag);
            else
                flagSet.add(flag);
        }

        E none = getNone();
        if (none != null)
            flagSet.remove(none);
    }

    /**
     * Overwrites this flag set with the contents of another, so that afterwards this set has
     * exactly the flags that {@code flag} has. This is the port of {@code flag_copy}
     * ({@code z-bitflag.c}), which is a {@code memcpy} over the destination array — and it
     * is the direction of that copy which decides the shape of this method. C writes into
     * its first argument, which through the wrapper macros ({@code rsf_copy}, {@code of_copy},
     * ...) is sometimes a local array and sometimes a flag set inside a longer-lived struct.
     * Where the port holds the second kind in a {@code final} field, a method returning a new
     * object would give the caller nothing it could assign. Hence the copy happens in place.
     *
     * <p>Note that this <em>replaces</em> rather than merges: any flag set here but not in
     * {@code flag} is switched off, which is what distinguishes this from {@link #union}.
     * That is the easy mistake to make when reading a C {@code *_copy} call, because the
     * name suggests only addition.
     *
     * <p>Only the flags are taken from {@code flag}; the two sets share no state afterwards, so
     * later changes to either are invisible to the other. That guarantee is what the defensive-copy
     * accessors rely on — {@code TrapKind.getFlags}, {@code ElementInfo.copy},
     * {@code PlayerUpkeep.getRedrawFlags} — each of which allocates a fresh set and copies into it.
     *
     * <p>Returns {@code void}, like C's {@code flag_copy}. It briefly returned {@code this} to allow
     * chaining, which forced every call site into a {@code x = x.copyFrom(y)} self-assignment to
     * satisfy {@code @CheckReturnValue}; nothing needed the value, and the idiom actively misled —
     * {@link #inter} once read {@code Flag<E> copy = copyFrom(other)}, where the returned "copy" was
     * the receiver itself, silently wiping the set being intersected.
     *
     * <p>The source is a {@link FlagView}, so the {@code @param} promise that it is left unmodified
     * is enforced by the type rather than merely promised. That is the nearest this port gets to
     * C's {@code const bitflag *flags2}, which is how {@code flag_copy} says the same thing.
     *
     * <p><b>Self-copy.</b> {@code flags.copyFrom(flags)} leaves the set as it was, as the C
     * {@code memcpy} of an array onto itself does. The body therefore takes a snapshot of the
     * source into a scratch {@link Flag} <em>before</em> wiping this set; wiping first would
     * empty the source too when the two are the same object, leaving nothing to copy back.
     * The snapshot is harmless when the source is a different set, which is the only case
     * C's callers actually produce.
     *
     * <p>Function copyFrom coded on or before 260816, commented in full on 260816, parameter
     * widened to {@link FlagView} on 260818, snapshot-before-wipe self-copy documented on 261007,
     * updated on 261228 to correct the note on C's call sites.
     *
     * @param flag the flag set to copy from, left unmodified
     */
    public void copyFrom(FlagView<E> flag) {
        // Snapshot before wiping: when flag is this same set, wiping first would empty the source too.
        Flag<E> flagCopy = new Flag<>(eClass);
        flagCopy.union(flag);
        wipe();
        union(flagCopy);
    }

    /**
     * Make this set the union of this set and the other set. Ports {@code flag_union}
     * ({@code z-bitflag.c}), whose {@code delta} is raised when {@code flags2} has a bit that
     * {@code flags1} lacks ({@code ~flags1[i] & flags2[i]}); testing each of {@code other}'s
     * flags for membership before adding it reports exactly that.
     *
     * <p>Only this set is written to; {@code other} is read, which is why it is typed as a
     * {@link FlagView}. Iterating the view rather than reaching into its backing set is what
     * makes that possible, and is the same approach {@link #isSubset} takes. Passing this set as
     * its own argument adds nothing and answers {@code false}.
     *
     * <p>Function union coded on or before 260818, commented in full on 261007, parameter widened
     * to {@link FlagView} on 260818.
     *
     * @param other the set to make this set the union of, left unmodified
     * @return true if any changes were made, false otherwise
     */
    @Contract(mutates = "this")
    public boolean union(@NotNull FlagView<E> other) {
        boolean changesMade = false;

        for (E flag : other) {
            if (!flagSet.contains(flag)) {
                flagSet.add(flag);
                changesMade = true;
            }
        }

        return changesMade;
    }

    /**
     * Modify this to be an intersection of this and other
     *
     * <p><b>Deliberate divergence from the C original.</b> The return value here is a true
     * "were changes made" answer: it is only set when a flag was actually cleared from this
     * set. {@code flag_inter} ({@code z-bitflag.c}) is looser than its own documentation —
     * it raises its {@code delta} whenever the two arrays merely <em>differ</em>
     * ({@code if (!(flags1[i] == flags2[i])) delta = true;}), so it reports true for cases
     * where the intersection changes nothing at all: intersecting {@code 0b01} with
     * {@code 0b11} leaves {@code 0b01} untouched yet still answers true. This port follows
     * what the C comment promises rather than what the C code does. Nothing depends on the
     * difference — every call site of {@code flag_inter} and of its wrapper macros
     * ({@code rf_inter}, {@code rsf_inter}, {@code of_inter}, ...) discards the result, and
     * the only other consumer is {@code flags_mask}, ported as {@link #mask}, which nothing in the
     * C source calls.
     *
     * <p>The {@link FlagView} parameter is why the body is a {@code removeIf} rather than the
     * {@code retainAll} it once was: a view is an {@link Iterable}, not a {@link java.util.Collection},
     * so there is nothing to hand to {@code retainAll}. The predicate form happens to state the
     * narrow contract above directly — it reports whether an element was actually removed, which
     * is the question this method answers and the one {@code retainAll} answered by luck.
     *
     * <p>Passing this set as its own argument is safe and is a no-op: every flag present satisfies
     * {@code other.has}, so nothing is removed and the answer is {@code false}. Worth stating
     * because it is the one call where the set being read and the set being written are the same
     * object.
     *
     * <p>Function inter coded on or before 260815, commented on 260815, parameter
     * widened to {@link FlagView} and the body moved from {@code retainAll} to {@code removeIf} on
     * 260818, updated on 261228 to correct the note on {@code flags_mask}.
     *
     * @param other the set to make this an intersection of, left unmodified
     * @return true if any changes were made, false otherwise
     */
    @Contract(mutates = "this")
    public boolean inter(@NotNull FlagView<E> other) {
        return this.flagSet.removeIf(f -> !other.has(f));
    }

    /**
     * Compute the difference of two flag sets and store it in this. So for all set flags in other, clear them in this.
     * Ports {@code flag_diff} ({@code z-bitflag.c}), which raises its {@code delta} when the two
     * arrays intersect ({@code flags1[i] & flags2[i]}) and then clears {@code flags2}'s bits from
     * {@code flags1}. A flag of {@code other} that is on here is exactly such an intersecting
     * bit, so counting the flags actually switched off reports the same answer.
     *
     * <p>As with {@link #union}, the result lands in this set and {@code other} is only read,
     * hence the {@link FlagView} parameter. Passing this set as its own argument empties it and
     * answers true if it was not already empty, as in C; iterating an {@link EnumSet} while
     * removing from it does not throw.
     *
     * <p>Function diff coded on or before 260818, commented in full on 261007, parameter widened
     * to {@link FlagView} on 260818.
     *
     * @param other the other flag set to compare to this, left unmodified
     * @return true if any changes were made, false otherwise
     */
    @Contract(mutates = "this")
    public boolean diff(@NotNull FlagView<E> other) {
        boolean changesMade = false;

        for (E flag : other) {
            if (flagSet.contains(flag)) {
                if (this.off(flag)) changesMade = true;
            }
        }

        return changesMade;
    }

    /**
     * Tests to see if any of the flags in a variable number of flags is set. Ports
     * {@code flags_test} ({@code z-bitflag.c}), whose {@code ...} argument list is
     * {@code FLAG_END}-terminated in C; the Java varargs array carries its own length, so no
     * sentinel is needed here. Hands the array to {@link #test(List)}, which does the work.
     *
     * <p>Function test(Enum...) coded before 260815, commented in full on 260915, updated on
     * 261228 to call the {@link List} form.
     *
     * @param flags the list of flags to test this against
     * @return true if any one of the flags in the list is set in this, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    @SafeVarargs
    public final boolean test(@NotNull E... flags) {
        return test(Arrays.asList(flags));
    }

    /**
     * Tests to see if any of the flags in a list of flags is set. Ports {@code flags_test}
     * ({@code z-bitflag.c}) for callers that already hold their flags in a {@link List} rather
     * than as individual arguments; see {@link #test(Enum[])} for the varargs form.
     *
     * <p>Function test(List) coded before 260815, commented in full on 260915.
     *
     * @param flags the list of flags to test this against
     * @return true if any one of the flags in the list is set in this, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public final boolean test(@NotNull List<E> flags) {
        for (E flag : flags) {
            if (flagSet.contains(flag))
                return true;
        }

        return false;
    }

    /**
     * Test all the flags in a given variable argument list to see if they are set. Ports
     * {@code flags_test_all} ({@code z-bitflag.c}); an empty {@code flags} array short-circuits
     * to true here exactly as C's loop does when its {@code FLAG_END}-terminated {@code ...}
     * list is empty, since {@code delta} starts true and nothing runs to falsify it. Hands the
     * array to {@link #testAll(List)}, which does the work.
     *
     * <p>Function testAll(Enum...) coded before 260815, commented in full on 260915, updated on
     * 261228 to call the {@link List} form.
     *
     * @param flags The flags to test the value of
     * @return true if ALL the flags are set, false otherwise
     */
    @CheckReturnValue
    @SafeVarargs
    @Contract(pure = true)
    public final boolean testAll(@NotNull E... flags) {
        return testAll(Arrays.asList(flags));
    }

    /**
     * Test all the flags in a given list to see if they are set. Ports {@code flags_test_all}
     * ({@code z-bitflag.c}) for callers already holding a {@link List}; see
     * {@link #testAll(Enum[])} for the varargs form.
     *
     * <p>Function testAll(List) coded before 260815, commented in full on 260915.
     *
     * @param flags The flags to test the value of
     * @return true if ALL the flags are set, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public final boolean testAll(@NotNull List<E> flags) {
        for (E flag : flags) {
            if (!flagSet.contains(flag))
                return false;
        }

        return true;
    }

    /**
     * Clears a number of flags from the set, and returns true if any changes were made. Ports
     * {@code flags_clear} ({@code z-bitflag.c}), which unconditionally clears each flag in its
     * {@code ...} list and separately tracks whether it was set beforehand; this hands
     * the varargs array to {@link #clear(List)}, which does the same.
     *
     * <p>Function clear(Enum...) coded before 260815, commented in full on 260915, updated on
     * 261228 to call the {@link List} form.
     *
     * @param flags the flags to clear from the set
     * @return true if any of the flags were set before this was called, false otherwise
     */
    @Contract(mutates = "this")
    @SafeVarargs
    public final boolean clear(@NotNull E... flags) {
        return clear(Arrays.asList(flags));
    }

    /**
     * Clears a number of flags from the set, and returns true if any changes were made. Ports
     * {@code flags_clear} ({@code z-bitflag.c}) for callers already holding a {@link List}; see
     * {@link #clear(Enum[])} for the varargs form.
     *
     * <p>Function clear(List) coded before 260815, commented in full on 260915.
     *
     * @param flags the flags to clear from the set
     * @return true if any of the flags were set before this was called, false otherwise
     */
    @Contract(mutates = "this")
    public final boolean clear(@NotNull List<E> flags) {
        boolean changesMade = false;

        for (E flag : flags) {
            if (flagSet.contains(flag))
                changesMade = true;

            flagSet.remove(flag);
        }

        return changesMade;
    }

    /**
     * Sets a number of different flags from a variable argument list. Ports {@code flags_set}
     * ({@code z-bitflag.c}), which unconditionally sets each flag in its {@code ...} list and
     * separately tracks whether it was already set; this hands the varargs array to
     * {@link #set(List)}, which does the same.
     *
     * <p>Function set(Enum...) coded before 260815, commented in full on 261228, updated on
     * 261228 to call the {@link List} form.
     *
     * @param flags the flags to add
     * @return true if at least one of the flags was off before the call, false otherwise
     */
    @Contract(mutates = "this")
    @SafeVarargs
    public final boolean set(@NotNull E... flags) {
        return set(Arrays.asList(flags));
    }

    /**
     * Sets a number of different flags from a list. Ports {@code flags_set}
     * ({@code z-bitflag.c}) for callers already holding a {@link List}; see
     * {@link #set(Enum[])} for the varargs form.
     *
     * <p>Function set(List) coded before 260815, commented in full on 261228, made
     * {@code final} on 261228.
     *
     * @param flags the flags to add
     * @return true if at least one of the flags was off before the call, false otherwise
     */
    @Contract(mutates = "this")
    public final boolean set(@NotNull List<E> flags) {
        boolean changesMade = false;

        for (E flag : flags) {
            if (!flagSet.contains(flag))
                changesMade = true;

            flagSet.add(flag);
        }

        return changesMade;
    }

    /**
     * Clear this set and then set a number of flags in a variable argument list to be on. Ports
     * {@code flags_init} ({@code z-bitflag.c}), which calls {@code flag_wipe} and then
     * {@code flag_on} for each flag in its {@code ...} list; this hands the varargs
     * array to {@link #init(List)}, which clears {@link #flagSet} and adds the flags in one call.
     *
     * <p>Function init(Enum...) coded before 260815, commented in full on 260915, updated on
     * 261228 to call the {@link List} form.
     *
     * @param flags The set of flags to initialize the cleared Flag to
     */
    @SafeVarargs
    @Contract(mutates = "this")
    public final void init(@NotNull E... flags) {
        init(Arrays.asList(flags));
    }

    /**
     * Clear this set and then set a number of flags in a list to be on. Ports
     * {@code flags_init} ({@code z-bitflag.c}) for callers already holding a {@link List}; see
     * {@link #init(Enum[])} for the varargs form.
     *
     * <p>Function init(List) coded before 260815, commented in full on 260915, made
     * {@code final} on 261228.
     *
     * @param flags The set of flags to initialize the cleared Flag to
     */
    @Contract(mutates = "this")
    public final void init(@NotNull List<E> flags) {
        flagSet.clear();

        flagSet.addAll(flags);
    }

    /**
     * Computes the intersection of a set and multiple flags. The flags NOT specified are cleared in this, and true is
     * returned if any changes were made, false otherwise.
     *
     * <p>Ports {@code flags_mask} ({@code z-bitflag.c}), which builds a zeroed scratch array,
     * sets each of its {@code ...} flags on in it, then calls {@code flag_inter} between the
     * scratch array and {@code flags}. This hands the varargs array to {@link #mask(List)},
     * which builds the scratch set with {@link #init(List)} and then calls {@link #inter} — which already documents that it
     * reports the tight "did this actually change" delta rather than {@code flag_inter}'s
     * looser "did the two arrays differ" one, so that same divergence applies here too.
     *
     * <p>Function mask(Enum...) coded before 260815, commented in full on 260915, updated on
     * 261228 to call the {@link List} form.
     *
     * @param flags the flags to keep; any other flag that is on is switched off
     * @return true if any changes were made, false otherwise.
     */
    @Contract(mutates = "this")
    @SafeVarargs
    public final boolean mask(@NotNull E... flags) {
        return mask(Arrays.asList(flags));
    }

    /**
     * Computes the intersection of a set and multiple flags. The flags NOT specified are cleared in this, and true is
     * returned if any changes were made, false otherwise.
     *
     * <p>Ports {@code flags_mask} ({@code z-bitflag.c}) for callers already holding a
     * {@link List}; see {@link #mask(Enum[])} for the varargs form and its notes on the
     * {@link #inter} delta divergence this inherits.
     *
     * <p>Function mask(List) coded before 260815, commented in full on 260915, made
     * {@code final} on 261228.
     *
     * @param flags the flags to keep; any other flag that is on is switched off
     * @return true if any changes were made, false otherwise.
     */
    @Contract(mutates = "this")
    public final boolean mask(@NotNull List<E> flags) {
        Flag<E> mask = new Flag<>(eClass);
        mask.init(flags);

        return inter(mask);
    }

    /**
     * Sets the flag in this flag set. Debug counterpart to {@link #on}.
     *
     * <p>Ports {@code flag_on_dbg} ({@code z-bitflag.c}). In a debug build it repeats
     * {@code flag_on}'s set logic but first asserts the flag's byte offset falls within the
     * bitfield's size, calling {@code quit_fmt} with the offending file/line pair if it doesn't;
     * in a release build ({@code NDEBUG} defined) {@code flag_on_dbg} is a macro that expands to
     * {@code flag_on} outright ({@code z-bitflag.h}). Every {@code _on} wrapper macro in the C
     * game ({@code of_on}, {@code rf_on}, {@code mflag_on}, {@code sqinfo_on}, ...) calls
     * {@code flag_on_dbg}, not {@code flag_on} directly, so this is the path most C flag-setting
     * actually takes, not the debug-only sideline the name suggests.
     *
     * <p>The bounds check has nothing to check here: {@code flag} is typed {@code E}, so an
     * out-of-range flag id cannot be constructed, and this method therefore just
     * calls {@link #on}. That is a deliberate simplification, not a gap.
     *
     * <p>Function onDbg coded on 260904, commented in full on 261228, updated on 261228 to call
     * {@link #on}.
     *
     * @param flag the flag to set
     * @return false if the flag was already set, true otherwise
     */
    public boolean onDbg(E flag) {
        return on(flag);
    }

    /**
     * Returns the flags currently switched on as a new list, in enum declaration order (the
     * order {@link EnumSet} iterates in).
     *
     * <p>Has no single C counterpart — C has no call that hands back the set flags as a list.
     * This is a Java-side convenience alongside {@link #iterator()}, which visits the same
     * flags in the same order; use whichever shape the caller needs. The returned list is a
     * fresh copy, so mutating it has no effect on this set.
     *
     * <p>Function toList coded on 260904, commented in full on 260904, shortened on 261228.
     *
     * @return a new list of the flags that are on, in enum declaration order
     */
    public List<E> toList() {
        return new ArrayList<>(flagSet);
    }

    /**
     * Reports whether this set has any flag on other than the one given — whether the set is
     * non-empty once {@code flag} is taken away. Works on a scratch copy, so this set is not
     * changed.
     *
     * <p>Has no function of its own in {@code z-bitflag.c}. It exists for the C test
     * {@code mode2 & ~OSTACK_QUIVER} in {@code obj-gear.c}, function {@code inven_can_stack_partial()},
     * where the flag set is a plain integer mask; this is the same question asked of a
     * {@link Flag}. Walk-through: {QUIVER} gives false, {QUIVER, PACK} gives true, {PACK} gives
     * true, the empty set gives false. A flag that is not on makes the call a plain
     * {@link #isEmpty} negation.
     *
     * <p>C's {@code OSTACK_NONE} is the number 0, so it adds nothing to a mask. Here it is a
     * constant like any other, and a set holding it would give true. No caller switches it on.
     *
     * <p>Function hasOtherThan coded on 261007, commented in full on 261228, renamed from
     * {@code andNot} on 261228.
     *
     * @param flag the flag to ignore
     * @return true if at least one flag other than {@code flag} is on
     */
    public boolean hasOtherThan(E flag) {
        Flag<E> that = new Flag<>(eClass);
        that.copyFrom(this);
        that.off(flag);
        return !that.isEmpty();
    }

    /**
     * Switches on the flag a data file names, as {@code grab_flag} in {@code datafile.c} does for
     * the {@code flags:} lines of the monster, trap, terrain, class and similar files. C looks the
     * name up in a table of flag names with {@code lookup_flag}, returns
     * {@code PARSE_ERROR_INVALID_FLAG} if there is no such row, and otherwise calls {@code flag_on}.
     * Here the table is replaced by the {@code lookup} function, which should be a
     * lookup on the enum that refuses {@code NONE}, such as {@code lookupNoSentinel}.
     *
     * <p>The return value has the opposite sense to C's. C returns {@code errr}, where 0 is
     * success and non-zero is the refusal, so a C caller writes {@code if (grab_flag(...))} to
     * catch an error. This returns {@code true} for success, so the port of that test is
     * {@code if (!flags.grab(...))}.
     *
     * <p>Worked examples, with {@code lookup} being {@code MonsterRaceFlag::lookupNoSentinel}:
     * <ul>
     *   <li>{@code "UNIQUE"}: switches on {@code RF_UNIQUE} and returns {@code true}.</li>
     *   <li>{@code "UNIQUE"} again, when it is already on: nothing changes and it still returns
     *       {@code true}, as C's 0 does.</li>
     *   <li>{@code "NONE"} or {@code "BOGUS"}: {@code lookup} finds no row, so the set is not
     *       touched and it returns {@code false}, where C returns
     *       {@code PARSE_ERROR_INVALID_FLAG}. The caller decides what to throw.</li>
     * </ul>
     *
     * <p>Which names are refused is decided entirely by {@code lookup}, not here: the case,
     * prefix and {@code NONE} behaviour of the enum's lookup is what {@code grab} inherits.
     * C's {@code lookup_flag} starts its search at {@code FLAG_START}, which is 1, so a table's
     * row 0 (the {@code NONE} row of the monster flags) is never found; a {@code lookup} that
     * ports that search is what keeps {@code "NONE"} refused here.
     * A {@code null} {@code flagName} goes straight to {@code lookup}; a {@code null}
     * {@code lookup} throws {@link NullPointerException}.
     *
     * <p>Function grab coded before 261215, commented in full on 261215, updated on 261228 to correct
     * the note on {@code lookup}.
     *
     * @param flagName the flag name as written in the data file
     * @param lookup   maps a name to its flag, or to {@code null} if no row has that name
     * @return true if the name was found and its flag is now on (whether or not it was before);
     *         false if {@code lookup} found no flag, in which case the set is unchanged
     */
    @Contract(mutates = "this")
    public boolean grab(String flagName, @NotNull Function<String, E> lookup) {
        E flag = lookup.apply(flagName);

        // lookup.apply found no row for flagName (C: lookup_flag returned FLAG_END); not the name or the set that is null.
        if (flag == null)
            return false;

        on(flag);
        return true;
    }

    /**
     * Switches off the flag a data file names, as {@code remove_flag} in {@code datafile.c} does
     * for the {@code flags-off:} lines of {@code monster.txt}. It is {@link #grab} with
     * {@code flag_off} in place of {@code flag_on}: C looks the name up with {@code lookup_flag},
     * returns {@code PARSE_ERROR_INVALID_FLAG} if there is no such row, and otherwise clears the
     * flag.
     *
     * <p>The return value has the opposite sense to C's, as for {@link #grab}: {@code true} is
     * success, where C's {@code errr} is 0.
     *
     * <p>Worked examples, with {@code lookup} being {@code MonsterRaceFlag::lookupNoSentinel}:
     * <ul>
     *   <li>{@code "UNIQUE"}, when it is on: switches it off and returns {@code true}.</li>
     *   <li>{@code "UNIQUE"}, when it is already off: nothing changes and it still returns
     *       {@code true}, as C's 0 does. Use {@link #off} if the caller needs to know whether
     *       the flag was set.</li>
     *   <li>{@code "NONE"} or {@code "BOGUS"}: {@code lookup} finds no row, so the set is not
     *       touched and it returns {@code false}, where C returns
     *       {@code PARSE_ERROR_INVALID_FLAG}.</li>
     * </ul>
     *
     * <p>As for {@link #grab}, which names are refused is decided by {@code lookup}, including
     * the refusal of row 0 ({@code NONE}) that C's {@code FLAG_START} search gives. C has only
     * one caller of {@code remove_flag}, {@code parse_monster_flags_off} in {@code mon-init.c},
     * which splits the line on spaces and {@code |} and treats a refusal as a bad monster race flag.
     *
     * <p>Function drop coded before 261215, commented in full on 261215.
     *
     * @param flagName the flag name as written in the data file
     * @param lookup   maps a name to its flag, or to {@code null} if no row has that name
     * @return true if the name was found and its flag is now off (whether or not it was before);
     *         false if {@code lookup} found no flag, in which case the set is unchanged
     */
    @Contract(mutates = "this")
    public boolean drop(String flagName, @NotNull Function<String, E> lookup) {
        E flag = lookup.apply(flagName);

        // lookup.apply found no row for flagName (C: lookup_flag returned FLAG_END); not the name or the set that is null.
        if (flag == null)
            return false;

        off(flag);
        return true;
    }

    /**
     * Value equality: true when {@code otherFlags} is a {@code Flag} over the same enum class
     * with exactly the same flags switched on. Java-only; C compares two {@code bitflag} arrays
     * only through {@code flag_is_equal} ({@code z-bitflag.c}), which {@link #isEqual} ports.
     * This compares the two backing {@link EnumSet}s instead, which asks the same question
     * ("same members?"), so the two always agree.
     *
     * <p>The pattern {@code instanceof Flag<?> other} binds the other set without a cast, so
     * there is no unchecked warning; {@link #isEqual} cannot be called on a {@code Flag<?>},
     * which is why the backing sets are compared directly. The enum class is checked before
     * the sets, so sets over different enums are never equal, even when both are empty or
     * their constants share names. {@code null}, a plain {@link EnumSet} and any other type
     * give false.
     *
     * <p>A {@code Flag} is mutable, so a set that is switched on or off after being added to a
     * hash collection can no longer be found there.
     *
     * <p>Function equals coded on 261127, updated on 261127 to a pattern match with no
     * unchecked cast, commented in full on 261127.
     *
     * @param otherFlags the object to compare against
     * @return true if {@code otherFlags} is a {@code Flag} of the same enum with the same flags on
     */
    @Override
    public boolean equals(Object otherFlags) {
        return otherFlags instanceof Flag<?> other && other.eClass.equals(eClass) && flagSet.equals(other.flagSet);
    }

    /**
     * Hash code built from the flags switched on, so it agrees with {@link #equals(Object)}:
     * equal sets always hash alike. The flags are folded in {@link EnumSet} iteration order,
     * which is declaration order, so the order in which they were switched on makes no
     * difference. The empty set hashes to 0. The enum class is not part of the hash, so two
     * empty sets over different enums collide, which is allowed. Java-only; C has no
     * counterpart.
     *
     * <p>Each term is the enum constant's own {@code hashCode}, an identity hash, so the value
     * is stable within a run but not from one run to the next; nothing should store it.
     *
     * <p>Function hashCode coded on 261127, commented in full on 261127.
     *
     * @return this set's hash code
     */
    @Override
    public int hashCode() {
        int result = 0;
        for (E flag : flagSet) {
            result = result * 31 + flag.hashCode();
        }
        
        return result;
    }
}