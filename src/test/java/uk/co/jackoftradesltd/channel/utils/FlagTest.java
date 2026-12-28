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


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Flag}, the port of the C source's flag-array machinery
 * ({@code src/z-bitflag.c}) onto an {@link java.util.EnumSet}.
 *
 * <p>The C original stores flags as a packed array of bytes and exposes a family of
 * operations - {@code flag_on}, {@code flag_union}, {@code flag_inter}, {@code flag_diff}
 * and so on - most of which return a boolean saying whether the call actually changed
 * anything. That return value is not decoration: ported call sites use it to decide whether
 * to recompute derived state or redraw, so a method that performed the right mutation but
 * reported the wrong "changed" answer would be a live bug that a set-contents-only
 * assertion would miss entirely. Every mutator here is therefore checked twice - once for
 * the resulting set, once for what it claimed.
 *
 * <p>Two names read backwards from their behaviour and are pinned deliberately:
 * {@link Flag#isSubset} asks whether the <em>argument</em> is contained in the receiver,
 * and {@link Flag#test} is an any-of test while {@link Flag#testAll} is the all-of one.
 *
 * <p>The tests use a local enum as the flag domain; nothing depends on its meaning, only on
 * its having a stable set of constants, which a game enum under active porting would not.
 *
 * @author Rowan Crowther
 */
class FlagTest {

    /**
     * The flag set under test, empty at the start of every test.
     */
    private Flag<TestFlag> flags;

    /**
     * Builds a populated flag set in one expression.
     *
     * @param members the flags to switch on
     * @return a new flag set holding exactly those flags
     */
    private static Flag<TestFlag> flagsOf(TestFlag... members) {
        Flag<TestFlag> result = new Flag<>(TestFlag.class);
        result.set(members);
        return result;
    }

    /**
     * Collects a flag set's contents in iteration order.
     *
     * @param flag the set to drain
     * @return its members, in the order the iterator yields them
     */
    private static List<TestFlag> contentsOf(Flag<TestFlag> flag) {
        List<TestFlag> result = new ArrayList<>();
        for (TestFlag member : flag) {
            result.add(member);
        }
        return result;
    }

    @BeforeEach
    void setUp() {
        flags = new Flag<>(TestFlag.class);
    }

    /**
     * A small stand-in enum for a flag domain, kept local so the tests do not break when a
     * game enum gains or loses constants.
     */
    private enum TestFlag {
        /**
         * First test constant.
         */
        ALPHA,
        /**
         * Second test constant.
         */
        BETA,
        /**
         * Third test constant.
         */
        GAMMA,
        /**
         * Fourth and (by natural ordering) last test constant.
         */
        DELTA
    }

    /**
     * The empty/full/count predicates.
     */
    @Nested
    class Population {

        @Test
        void aFreshFlagSetIsEmpty() {
            assertTrue(flags.isEmpty());
            assertFalse(flags.isFull());
            assertEquals(0, flags.count());
        }

        @Test
        void countTracksTheNumberOfFlagsSwitchedOn() {
            flags.on(TestFlag.ALPHA);
            assertEquals(1, flags.count());

            flags.on(TestFlag.BETA);
            assertEquals(2, flags.count());

            flags.off(TestFlag.ALPHA);
            assertEquals(1, flags.count());
        }

        @Test
        void aPartiallyPopulatedSetIsNeitherEmptyNorFull() {
            flags.on(TestFlag.ALPHA);

            assertFalse(flags.isEmpty());
            assertFalse(flags.isFull());
        }

        @Test
        void setAllFillsTheSetAndWipeEmptiesIt() {
            flags.setAll();

            assertTrue(flags.isFull());
            assertEquals(TestFlag.values().length, flags.count());

            flags.wipe();

            assertTrue(flags.isEmpty());
            assertEquals(0, flags.count());
        }

        /**
         * C's {@code flag_setall} also sets the four padding bits of the byte, and they stay on when
         * the four flags are switched off, so {@code flag_is_empty} answers false.
         */
        @Test
        void aFilledSetWithEveryFlagSwitchedOffIsEmptyWhereCKeepsThePadding() {
            flags.setAll();

            flags.clear(TestFlag.values());

            assertTrue(flags.isEmpty());
        }

        /**
         * C's {@code flag_is_equal} compares whole bytes, so the padding bits that
         * {@code flag_setall} sets make the two sets differ.
         */
        @Test
        void aFilledSetEqualsOneSwitchedOnFlagByFlagWhereCComparesThePadding() {
            flags.setAll();

            assertTrue(flags.isEqual(flagsOf(TestFlag.values())));
        }
    }

    /**
     * Switching individual flags on and off, and the "did this change anything" contract.
     */
    @Nested
    class SingleFlagMutation {

        @Test
        void switchingAFlagOnReportsTheChangeOnlyTheFirstTime() {
            assertTrue(flags.on(TestFlag.ALPHA));
            assertTrue(flags.has(TestFlag.ALPHA));

            assertFalse(flags.on(TestFlag.ALPHA));
            assertEquals(1, flags.count());
        }

        @Test
        void switchingAFlagOffReportsTheChangeOnlyWhenItWasSet() {
            flags.on(TestFlag.ALPHA);

            assertTrue(flags.off(TestFlag.ALPHA));
            assertFalse(flags.has(TestFlag.ALPHA));

            assertFalse(flags.off(TestFlag.ALPHA));
        }

        @Test
        void hasIsFalseForFlagsThatWereNeverSet() {
            flags.on(TestFlag.ALPHA);

            assertFalse(flags.has(TestFlag.BETA));
        }

        @Test
        void negateSwapsEveryFlagForItsOpposite() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            flags.negate();

            assertFalse(flags.has(TestFlag.ALPHA));
            assertTrue(flags.has(TestFlag.BETA));
            assertFalse(flags.has(TestFlag.GAMMA));
            assertTrue(flags.has(TestFlag.DELTA));
        }

        @Test
        void negatingTwiceRestoresTheOriginal() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            flags.negate();
            flags.negate();

            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.GAMMA)));
        }

        @Test
        void negatingAnEmptySetFillsIt() {
            flags.negate();

            assertTrue(flags.isFull());
        }
    }

    /**
     * Bulk mutation from varargs and from lists - both overloads of each method exist and
     * both are used by ported code, so both are exercised.
     */
    @Nested
    class BulkMutation {

        @Test
        void setSwitchesSeveralFlagsOnAndReportsWhetherAnythingChanged() {
            assertTrue(flags.set(TestFlag.ALPHA, TestFlag.BETA));
            assertEquals(2, flags.count());

            assertFalse(flags.set(TestFlag.ALPHA, TestFlag.BETA));
        }

        /**
         * C's {@code flags_set} raises {@code delta} only for a flag that was off.
         */
        @Test
        void theListOverloadOfSetReportsNoChangeWhenEveryFlagIsAlreadyOn() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertFalse(flags.set(List.of(TestFlag.ALPHA, TestFlag.BETA)));
            assertEquals(List.of(TestFlag.ALPHA, TestFlag.BETA), contentsOf(flags));
        }

        /**
         * C's {@code flags_clear} raises {@code delta} only for a flag that was on.
         */
        @Test
        void theListOverloadOfClearReportsNoChangeWhenEveryFlagIsAlreadyOff() {
            flags.set(TestFlag.GAMMA);

            assertFalse(flags.clear(List.of(TestFlag.ALPHA, TestFlag.BETA)));
            assertEquals(List.of(TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void setReportsAChangeWhenEvenOneFlagIsNew() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.set(TestFlag.ALPHA, TestFlag.BETA));
        }

        @Test
        void theListOverloadOfSetBehavesLikeTheVarargsOne() {
            assertTrue(flags.set(List.of(TestFlag.ALPHA, TestFlag.BETA)));

            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.BETA)));
        }

        @Test
        void clearSwitchesSeveralFlagsOffAndReportsWhetherAnythingChanged() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA, TestFlag.GAMMA);

            assertTrue(flags.clear(TestFlag.ALPHA, TestFlag.BETA));
            assertTrue(flags.isEqual(flagsOf(TestFlag.GAMMA)));

            assertFalse(flags.clear(TestFlag.ALPHA, TestFlag.BETA));
        }

        @Test
        void theListOverloadOfClearBehavesLikeTheVarargsOne() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.clear(List.of(TestFlag.ALPHA)));
            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void initReplacesTheContentsRatherThanAddingToThem() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            flags.init(TestFlag.GAMMA);

            assertTrue(flags.isEqual(flagsOf(TestFlag.GAMMA)));
        }

        @Test
        void theListOverloadOfInitAlsoReplaces() {
            flags.set(TestFlag.ALPHA);

            flags.init(List.of(TestFlag.BETA, TestFlag.DELTA));

            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA, TestFlag.DELTA)));
        }

        @Test
        void initWithNothingEmptiesTheSet() {
            flags.setAll();

            flags.init(List.of());

            assertTrue(flags.isEmpty());
        }
    }

    /**
     * Set algebra between two flag sets.
     */
    @Nested
    class SetOperations {

        @Test
        void unionAddsTheOtherSetsFlagsAndReportsWhetherAnythingChanged() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.union(flagsOf(TestFlag.BETA)));
            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.BETA)));

            assertFalse(flags.union(flagsOf(TestFlag.ALPHA)));
        }

        @Test
        void unionLeavesTheOtherSetAlone() {
            Flag<TestFlag> other = flagsOf(TestFlag.BETA);
            flags.set(TestFlag.ALPHA);

            flags.union(other);

            assertTrue(other.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void interKeepsOnlyTheFlagsPresentInBoth() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.inter(flagsOf(TestFlag.BETA, TestFlag.GAMMA)));
            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void interWithASupersetChangesNothing() {
            flags.set(TestFlag.ALPHA);

            assertFalse(flags.inter(flagsOf(TestFlag.ALPHA, TestFlag.BETA)));
            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA)));
        }

        @Test
        void interWithADisjointSetEmptiesTheReceiver() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.inter(flagsOf(TestFlag.BETA)));
            assertTrue(flags.isEmpty());
        }

        @Test
        void diffRemovesTheOtherSetsFlagsAndReportsWhetherAnythingChanged() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.diff(flagsOf(TestFlag.BETA, TestFlag.GAMMA)));
            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA)));

            assertFalse(flags.diff(flagsOf(TestFlag.GAMMA)));
        }

        @Test
        void maskKeepsOnlyTheListedFlags() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA, TestFlag.GAMMA);

            assertTrue(flags.mask(TestFlag.BETA, TestFlag.DELTA));
            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void theListOverloadOfMaskBehavesLikeTheVarargsOne() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.mask(List.of(TestFlag.ALPHA)));
            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA)));
        }

        /**
         * {@code flags_mask} hands back the answer of {@code flag_inter}, so {@link Flag#mask}
         * inherits the narrow answer of {@link Flag#inter}: false when no flag was cleared.
         */
        @Test
        void maskThatClearsNothingReportsNoChangeInBothForms() {
            flags.set(TestFlag.ALPHA);

            assertFalse(flags.mask(TestFlag.ALPHA, TestFlag.BETA));
            assertFalse(flags.mask(List.of(TestFlag.ALPHA, TestFlag.BETA)));
            assertEquals(List.of(TestFlag.ALPHA), contentsOf(flags));
        }

        @Test
        void copyFromReplacesTheContentsWithTheOtherSets() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            flags.copyFrom(flagsOf(TestFlag.BETA));

            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void copyFromProducesAnIndependentCopy() {
            Flag<TestFlag> source = flagsOf(TestFlag.BETA);

            flags.copyFrom(source);
            flags.on(TestFlag.DELTA);

            assertFalse(source.has(TestFlag.DELTA));
        }
    }

    /**
     * The four mutators whose argument was widened from {@link Flag} to {@link FlagView} on
     * 260818, exercised through a {@code FlagView}-typed reference.
     *
     * <p>{@link SetOperations} already covers what these methods do; this covers what they will
     * now <em>accept</em>. The distinction matters because every test above passes a {@link Flag},
     * and a {@code Flag} satisfies both signatures — so those tests would pass whether or not the
     * widening had happened. Only a reference declared as the interface pins it.
     *
     * <p>{@link Flag#inter} additionally gets its own rewrite covered here: it was the one method
     * that could not simply be re-typed, because its {@code retainAll} needed a
     * {@link java.util.Collection} and a view is only an {@link Iterable}. Its replacement must
     * still answer the narrow "was a flag actually cleared" question that its Javadoc promises and
     * that C's {@code flag_inter} does not; {@code interWithASupersetChangesNothing} in
     * {@link SetOperations} is the pin for that difference.
     *
     * <p>Class ReadOnlyArguments coded on 260818, commented in full on 260818, updated on 261228 to
     * drop a second copy of that pin.
     */
    @Nested
    class ReadOnlyArguments {

        @Test
        void unionAcceptsAViewTypedArgument() {
            FlagView<TestFlag> source = flagsOf(TestFlag.BETA);
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.union(source));
            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.BETA)));
        }

        @Test
        void interAcceptsAViewTypedArgument() {
            FlagView<TestFlag> source = flagsOf(TestFlag.BETA, TestFlag.GAMMA);
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.inter(source));
            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void diffAcceptsAViewTypedArgument() {
            FlagView<TestFlag> source = flagsOf(TestFlag.BETA);
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.diff(source));
            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA)));
        }

        @Test
        void copyFromAcceptsAViewTypedArgument() {
            FlagView<TestFlag> source = flagsOf(TestFlag.BETA);
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            flags.copyFrom(source);

            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void noneOfThemWritesToTheArgument() {
            Flag<TestFlag> source = flagsOf(TestFlag.BETA);
            FlagView<TestFlag> view = source;

            flags.set(TestFlag.ALPHA, TestFlag.BETA);
            flags.union(view);
            flags.inter(view);
            flags.diff(view);
            flags.copyFrom(view);

            assertTrue(source.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void interWithItselfIsASafeNoOp() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            assertFalse(flags.inter(flags));
            assertTrue(flags.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.GAMMA)));
        }

        @Test
        void interWithAnEmptyViewEmptiesTheReceiverAndSaysSo() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.inter(new Flag<>(TestFlag.class)));
            assertTrue(flags.isEmpty());
        }

        @Test
        void copyFromReplacesRatherThanMerging() {
            FlagView<TestFlag> source = flagsOf(TestFlag.BETA);
            flags.set(TestFlag.ALPHA);

            flags.copyFrom(source);

            assertFalse(flags.has(TestFlag.ALPHA));
            assertTrue(flags.has(TestFlag.BETA));
        }

        @Test
        void copyFromItselfLeavesTheSetUnchanged() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            flags.copyFrom(flags);

            assertEquals(List.of(TestFlag.ALPHA, TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void copyFromAnEmptySetEmptiesTheReceiver() {
            flags.set(TestFlag.ALPHA, TestFlag.DELTA);

            flags.copyFrom(new Flag<>(TestFlag.class));

            assertTrue(flags.isEmpty());
        }

        @Test
        void copyFromAFullSetFillsTheReceiver() {
            Flag<TestFlag> source = new Flag<>(TestFlag.class);
            source.setAll();
            flags.set(TestFlag.BETA);

            flags.copyFrom(source);

            assertTrue(flags.isFull());
        }

        @Test
        void unionWithItselfChangesNothingAndSaysSo() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            assertFalse(flags.union(flags));
            assertEquals(List.of(TestFlag.ALPHA, TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void diffWithItselfEmptiesTheReceiverAndSaysSo() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            assertTrue(flags.diff(flags));
            assertTrue(flags.isEmpty());
        }

        @Test
        void diffOfAnEmptySetWithItselfReportsNoChange() {
            assertFalse(flags.diff(flags));
            assertTrue(flags.isEmpty());
        }
    }

    /**
     * {@link Flag#hasOtherThan}, the Java-side stand-in for the C test {@code mode2 & ~OSTACK_QUIVER}
     * in {@code obj-gear.c}: true when any flag other than the named one is on.
     *
     * <p>Class AndNot coded on 261007, commented in full on 261007.
     */
    @Nested
    class AndNot {

        @Test
        void aSetHoldingOnlyTheNamedFlagGivesFalse() {
            flags.set(TestFlag.BETA);

            assertFalse(flags.hasOtherThan(TestFlag.BETA));
        }

        @Test
        void aSetHoldingTheNamedFlagAndAnotherGivesTrue() {
            flags.set(TestFlag.BETA, TestFlag.DELTA);

            assertTrue(flags.hasOtherThan(TestFlag.BETA));
        }

        @Test
        void aSetHoldingOnlyOtherFlagsGivesTrue() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.hasOtherThan(TestFlag.BETA));
        }

        @Test
        void anEmptySetGivesFalse() {
            assertFalse(flags.hasOtherThan(TestFlag.BETA));
        }

        @Test
        void theReceiverIsLeftUnchanged() {
            flags.set(TestFlag.BETA, TestFlag.DELTA);

            assertTrue(flags.hasOtherThan(TestFlag.BETA));

            assertEquals(List.of(TestFlag.BETA, TestFlag.DELTA), contentsOf(flags));
        }
    }

    /**
     * {@link Flag#grab} and {@link Flag#drop}, the ports of {@code grab_flag} and
     * {@code remove_flag} in {@code datafile.c}. C looks the name up, returns
     * {@code PARSE_ERROR_INVALID_FLAG} if no row has it, and otherwise calls {@code flag_on} or
     * {@code flag_off} and returns 0. These return {@code true} where C returns 0, and
     * {@code false} where C refuses.
     *
     * <p>The lookup here is a local stub over {@link TestFlag}, so these pins stand apart from any
     * game enum's lookup; {@code MonsterRaceFlagTest} pins {@code grab} through
     * {@code MonsterRaceFlag::lookupNoSentinel}.
     *
     * <p>Class GrabAndDrop coded on 261215, commented in full on 261215.
     */
    @Nested
    class GrabAndDrop {

        /**
         * Finds {@code ALPHA} to {@code DELTA} by their exact names and nothing else, as a C name
         * table searched with {@code streq} would.
         */
        private TestFlag lookup(String name) {
            for (TestFlag candidate : TestFlag.values()) {
                if (candidate.name().equals(name)) {
                    return candidate;
                }
            }
            return null;
        }

        @Test
        void grabSwitchesOnTheNamedFlagAndReportsSuccess() {
            assertTrue(flags.grab("BETA", this::lookup));

            assertEquals(List.of(TestFlag.BETA), contentsOf(flags));
        }

        @Test
        void grabLeavesOtherFlagsAlone() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.grab("DELTA", this::lookup));

            assertEquals(List.of(TestFlag.ALPHA, TestFlag.DELTA), contentsOf(flags));
        }

        @Test
        void grabOfAFlagAlreadyOnStillReportsSuccess() {
            flags.set(TestFlag.BETA);

            assertTrue(flags.grab("BETA", this::lookup));

            assertEquals(List.of(TestFlag.BETA), contentsOf(flags));
        }

        @Test
        void grabOfAnUnknownNameReportsFailureAndLeavesTheSetAlone() {
            flags.set(TestFlag.GAMMA);

            assertFalse(flags.grab("BOGUS", this::lookup));

            assertEquals(List.of(TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void grabOfANullNameIsHandedToTheLookup() {
            flags.set(TestFlag.GAMMA);

            assertFalse(flags.grab(null, this::lookup));

            assertEquals(List.of(TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void grabAsksTheLookupForTheNameItWasGiven() {
            List<String> asked = new ArrayList<>();

            flags.grab("ALPHA", name -> {
                asked.add(name);
                return TestFlag.ALPHA;
            });

            assertEquals(List.of("ALPHA"), asked);
        }

        @Test
        void dropSwitchesOffTheNamedFlagAndReportsSuccess() {
            flags.set(TestFlag.BETA);

            assertTrue(flags.drop("BETA", this::lookup));

            assertTrue(flags.isEmpty());
        }

        @Test
        void dropLeavesOtherFlagsAlone() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA, TestFlag.DELTA);

            assertTrue(flags.drop("BETA", this::lookup));

            assertEquals(List.of(TestFlag.ALPHA, TestFlag.DELTA), contentsOf(flags));
        }

        @Test
        void dropOfAFlagAlreadyOffStillReportsSuccess() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.drop("BETA", this::lookup));

            assertEquals(List.of(TestFlag.ALPHA), contentsOf(flags));
        }

        @Test
        void dropOfAnUnknownNameReportsFailureAndLeavesTheSetAlone() {
            flags.set(TestFlag.GAMMA);

            assertFalse(flags.drop("BOGUS", this::lookup));

            assertEquals(List.of(TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void dropOfANullNameIsHandedToTheLookup() {
            flags.set(TestFlag.GAMMA);

            assertFalse(flags.drop(null, this::lookup));

            assertEquals(List.of(TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void grabAndDropWithoutALookupThrowAndLeaveTheSetAlone() {
            flags.set(TestFlag.GAMMA);

            assertThrows(NullPointerException.class, () -> flags.grab("ALPHA", null));
            assertThrows(NullPointerException.class, () -> flags.drop("GAMMA", null));
            assertEquals(List.of(TestFlag.GAMMA), contentsOf(flags));
        }

        @Test
        void grabThenDropOfTheSameNameLeavesTheSetEmpty() {
            assertTrue(flags.grab("GAMMA", this::lookup));
            assertTrue(flags.drop("GAMMA", this::lookup));

            assertTrue(flags.isEmpty());
        }
    }

    /**
     * The comparison predicates.
     */
    @Nested
    class Predicates {

        @Test
        void isInterIsTrueWhenTheSetsShareAtLeastOneFlag() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.isInter(flagsOf(TestFlag.BETA, TestFlag.GAMMA)));
            assertFalse(flags.isInter(flagsOf(TestFlag.GAMMA, TestFlag.DELTA)));
        }

        @Test
        void isInterIsFalseAgainstAnEmptySet() {
            flags.setAll();

            assertFalse(flags.isInter(new Flag<>(TestFlag.class)));
        }

        @Test
        void isSubsetAsksWhetherTheArgumentIsContainedInTheReceiver() {
            // Note the direction: this reads as "other is a subset of me", not the other
            // way round, which is the opposite of what the method name suggests.
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.isSubset(flagsOf(TestFlag.ALPHA)));
            assertFalse(flagsOf(TestFlag.ALPHA).isSubset(flags));
        }

        @Test
        void everySetContainsTheEmptySet() {
            assertTrue(flags.isSubset(new Flag<>(TestFlag.class)));
        }

        @Test
        void isEqualIsContainmentInBothDirections() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.isEqual(flagsOf(TestFlag.BETA, TestFlag.ALPHA)));
            assertFalse(flags.isEqual(flagsOf(TestFlag.ALPHA)));
            assertFalse(flags.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.BETA, TestFlag.GAMMA)));
        }

        @Test
        void twoEmptySetsAreEqual() {
            assertTrue(flags.isEqual(new Flag<>(TestFlag.class)));
        }

        @Test
        void testIsAnAnyOfCheck() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.test(TestFlag.ALPHA, TestFlag.BETA));
            assertFalse(flags.test(TestFlag.BETA, TestFlag.GAMMA));
        }

        @Test
        void testOfNothingIsFalse() {
            flags.setAll();

            assertFalse(flags.test(List.of()));
        }

        @Test
        void testAllIsAnAllOfCheck() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.testAll(List.of(TestFlag.ALPHA, TestFlag.BETA)));
            assertFalse(flags.testAll(List.of(TestFlag.ALPHA, TestFlag.GAMMA)));
        }

        @Test
        void theVarargsOverloadOfTestAllBehavesLikeTheListOne() {
            flags.set(TestFlag.ALPHA, TestFlag.BETA);

            assertTrue(flags.testAll(TestFlag.ALPHA, TestFlag.BETA));
            assertFalse(flags.testAll(TestFlag.ALPHA, TestFlag.GAMMA));
        }

        @Test
        void testAllOfNothingIsVacuouslyTrue() {
            assertTrue(flags.testAll(List.of()));
            assertTrue(flags.testAll());
        }

        @Test
        void theListOverloadOfTestBehavesLikeTheVarargsOne() {
            flags.set(TestFlag.ALPHA);

            assertTrue(flags.test(List.of(TestFlag.ALPHA, TestFlag.BETA)));
            assertFalse(flags.test(List.of(TestFlag.BETA)));
        }
    }

    /**
     * {@link Flag#onDbg} and {@link Flag#toList}.
     *
     * <p>{@code onDbg} ports {@code flag_on_dbg} ({@code z-bitflag.c}), which in a release
     * build ({@code NDEBUG} defined) is a macro that expands straight to {@code flag_on}
     * ({@code z-bitflag.h}) - the two are therefore required to behave identically here, not
     * merely similarly. {@code toList} has no C original; it is checked against the same
     * enum-declaration-order contract {@link Iteration} already pins for {@link
     * Flag#iterator()}, since both walk the same backing set.
     *
     * <p>Class DebugSetterAndListView coded on 260904, commented in full on 260904.
     */
    @Nested
    class DebugSetterAndListView {

        @Test
        void onDbgSetsAFlagAndReportsTheChangeOnlyTheFirstTime() {
            assertTrue(flags.onDbg(TestFlag.ALPHA));
            assertTrue(flags.has(TestFlag.ALPHA));

            assertFalse(flags.onDbg(TestFlag.ALPHA));
            assertEquals(1, flags.count());
        }

        @Test
        void onDbgAndOnLeaveTheSetInTheSameState() {
            flags.onDbg(TestFlag.ALPHA);
            Flag<TestFlag> viaOn = new Flag<>(TestFlag.class);
            viaOn.on(TestFlag.ALPHA);

            assertTrue(flags.isEqual(viaOn));
        }

        @Test
        void toListReturnsTheSetFlagsInEnumDeclarationOrder() {
            flags.set(TestFlag.DELTA, TestFlag.ALPHA);

            assertEquals(List.of(TestFlag.ALPHA, TestFlag.DELTA), flags.toList());
        }

        @Test
        void toListOnAnEmptySetReturnsAnEmptyList() {
            assertEquals(List.of(), flags.toList());
        }

        @Test
        void toListIsAnIndependentCopy() {
            flags.set(TestFlag.ALPHA);

            List<TestFlag> list = flags.toList();
            list.add(TestFlag.BETA);

            assertFalse(flags.has(TestFlag.BETA));
        }
    }

    /**
     * The constructors, including the divergence between the varargs form and an empty
     * argument list - {@code flags_init} ({@code z-bitflag.c}) accepts a zero-length
     * {@code FLAG_END}-terminated list and produces an all-clear array, while
     * {@link EnumSet#copyOf} has no element to infer the enum type from and throws instead.
     *
     * <p>Class Constructors coded on 260915, commented in full on 260915.
     */
    @Nested
    class Constructors {

        @Test
        void theSingleFlagConstructorStartsWithExactlyThatFlagSet() {
            Flag<TestFlag> single = new Flag<>(TestFlag.class, TestFlag.BETA);

            assertTrue(single.isEqual(flagsOf(TestFlag.BETA)));
        }

        @Test
        void theVarargsConstructorStartsWithExactlyTheGivenFlags() {
            Flag<TestFlag> several = new Flag<>(TestFlag.class, TestFlag.ALPHA, TestFlag.GAMMA);

            assertTrue(several.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.GAMMA)));
        }

        @Test
        void theVarargsConstructorRejectsAnEmptyArgumentList() {
            assertThrows(IllegalArgumentException.class,
                    () -> new Flag<>(TestFlag.class, new TestFlag[0]));
        }
    }

    /**
     * {@link Flag#next}, deprecated because it cannot faithfully reproduce {@code flag_next}
     * ({@code z-bitflag.c}): C starts scanning <em>at</em> the given flag and signals
     * exhaustion with the {@code FLAG_END} sentinel, while this starts just after it and,
     * having no sentinel of its own, signals exhaustion by returning the last declared enum
     * constant - a value indistinguishable from a genuine hit. These tests pin the documented
     * Java-side behaviour, not C's, since the two are known not to match.
     *
     * <p>Class DeprecatedNext coded on 260915, commented in full on 260915.
     */
    @Nested
    class DeprecatedNext {

        @Test
        void nextReturnsTheFollowingSetFlag() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            assertEquals(TestFlag.GAMMA, flags.next(TestFlag.ALPHA));
        }

        @Test
        void nextReturnsTheLastEnumConstantWhenThereIsNoFlagAfterCurrent() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            assertEquals(TestFlag.DELTA, flags.next(TestFlag.GAMMA));
        }

        @Test
        void nextReturnsTheLastEnumConstantWhenCurrentFlagIsNotSet() {
            flags.set(TestFlag.ALPHA, TestFlag.GAMMA);

            assertEquals(TestFlag.DELTA, flags.next(TestFlag.BETA));
        }
    }

    /**
     * Iteration, which is how ported code walks a flag set.
     */
    @Nested
    class Iteration {

        @Test
        void iterationYieldsTheSetFlagsInEnumDeclarationOrder() {
            flags.set(TestFlag.DELTA, TestFlag.ALPHA);

            assertEquals(List.of(TestFlag.ALPHA, TestFlag.DELTA), contentsOf(flags));
        }

        @Test
        void anEmptySetYieldsNothing() {
            assertEquals(List.of(), contentsOf(flags));
        }

        @Test
        void theIteratorDoesNotExposeTheUnderlyingSetForModification() {
            flags.set(TestFlag.ALPHA);
            Iterator<TestFlag> iterator = flags.iterator();
            iterator.next();

            assertThrows(UnsupportedOperationException.class, iterator::remove);
            assertTrue(flags.has(TestFlag.ALPHA));
        }
    }

    /**
     * Every start set against every argument set over the four flags, with the expected answer and
     * resulting set worked out by the bit arithmetic of {@code z-bitflag.c} on an {@code int}:
     * bit n of the number is the n'th flag. {@code flag_inter}'s answer is left out, as
     * {@link Flag#inter} differs from it on purpose; only the set it leaves is checked.
     *
     * <p>Class AgainstCBitArithmetic coded on 261228, commented in full on 261228.
     */
    @Nested
    class AgainstCBitArithmetic {

        private List<TestFlag> listOf(int mask) {
            List<TestFlag> result = new ArrayList<>();
            for (TestFlag flag : TestFlag.values()) {
                if ((mask & (1 << flag.ordinal())) != 0) {
                    result.add(flag);
                }
            }
            return result;
        }

        private Flag<TestFlag> setFrom(int mask) {
            Flag<TestFlag> result = new Flag<>(TestFlag.class);
            listOf(mask).forEach(result::on);
            return result;
        }

        private int maskOf(Flag<TestFlag> set) {
            int mask = 0;
            for (TestFlag flag : set) {
                mask |= 1 << flag.ordinal();
            }
            return mask;
        }

        @Test
        void theTwoSetQuestionsAnswerAsCDoes() {
            for (int a = 0; a < 16; a++) {
                for (int b = 0; b < 16; b++) {
                    String at = a + " " + b;
                    assertEquals((a & b) != 0, setFrom(a).isInter(setFrom(b)), at);
                    assertEquals((~a & b) == 0, setFrom(a).isSubset(setFrom(b)), at);
                    assertEquals(a == b, setFrom(a).isEqual(setFrom(b)), at);
                }
            }
        }

        @Test
        void theTwoSetOperationsLeaveWhatCLeaves() {
            for (int a = 0; a < 16; a++) {
                for (int b = 0; b < 16; b++) {
                    String at = a + " " + b;
                    Flag<TestFlag> set = setFrom(a);
                    assertEquals((~a & b) != 0, set.union(setFrom(b)), at);
                    assertEquals(a | b, maskOf(set), at);

                    set = setFrom(a);
                    assertEquals((a & b) != 0, set.diff(setFrom(b)), at);
                    assertEquals(a & ~b, maskOf(set), at);

                    set = setFrom(a);
                    set.inter(setFrom(b));
                    assertEquals(a & b, maskOf(set), at);

                    set = setFrom(a);
                    set.copyFrom(setFrom(b));
                    assertEquals(b, maskOf(set), at);
                }
            }
        }

        @Test
        void theListedFlagOperationsAnswerAsCDoes() {
            for (int a = 0; a < 16; a++) {
                for (int b = 0; b < 16; b++) {
                    String at = a + " " + b;
                    assertEquals((a & b) != 0, setFrom(a).test(listOf(b)), at);
                    assertEquals((~a & b) == 0, setFrom(a).testAll(listOf(b)), at);

                    Flag<TestFlag> set = setFrom(a);
                    assertEquals((~a & b) != 0, set.set(listOf(b)), at);
                    assertEquals(a | b, maskOf(set), at);

                    set = setFrom(a);
                    assertEquals((a & b) != 0, set.clear(listOf(b)), at);
                    assertEquals(a & ~b, maskOf(set), at);

                    set = setFrom(a);
                    set.init(listOf(b));
                    assertEquals(b, maskOf(set), at);

                    set = setFrom(a);
                    set.mask(listOf(b));
                    assertEquals(a & b, maskOf(set), at);
                }
            }
        }

        /**
         * The C test is {@code mode2 & ~OSTACK_QUIVER} in {@code obj-gear.c}.
         */
        @Test
        void hasOtherThanAnswersAsTheCMaskTestDoes() {
            for (int a = 0; a < 16; a++) {
                for (TestFlag flag : TestFlag.values()) {
                    assertEquals((a & ~(1 << flag.ordinal())) != 0, setFrom(a).hasOtherThan(flag), a + " " + flag);
                }
            }
        }
    }

    /**
     * A flag domain whose first constant stands for C's flag 0, as in most of the game's enums.
     * The last constant ends in {@code _NONE} too, but is a real flag because it is not first.
     */
    private enum PrefixedNone {
        PN_NONE, PN_ONE, PN_TWO, PN_OTHER_NONE
    }

    /**
     * A flag domain with a bare {@code NONE}, as in {@code RoomFlags}.
     */
    private enum BareNone {
        NONE, ONE, TWO
    }

    /**
     * A flag domain with a lower-case {@code NONE}, as in {@code PlayerOptionEnum}.
     */
    private enum LowerCaseNone {
        LC_none, LC_one, LC_two
    }

    /**
     * The enum's {@code NONE} constant, which stands for C's flag 0 ({@code FLAG_END},
     * {@code z-bitflag.h}). In C, after {@code flag_setall} or a {@code flag_negate} of an empty set,
     * {@code flag_has} still answers false for flag 0, {@code flag_next} never returns it, and
     * {@code flag_is_full} is true. The expected values here were checked against the compiled
     * {@code z-bitflag.c}.
     *
     * <p>Each check runs on a set from each of the three constructors, because each constructor
     * works out for itself which flags there are.
     *
     * <p>Class NoneConstant coded on 261228, commented in full on 261228.
     */
    @Nested
    class NoneConstant {

        /**
         * One empty set from each constructor. The two that start with a flag on are wiped.
         */
        private <E extends Enum<E>> List<Flag<E>> emptySets(Class<E> type, E first, E second) {
            List<Flag<E>> sets = List.of(new Flag<>(type), new Flag<>(type, first), new Flag<>(type, first, second));
            sets.forEach(Flag::wipe);
            return sets;
        }

        private List<Flag<PrefixedNone>> emptySets() {
            return emptySets(PrefixedNone.class, PrefixedNone.PN_ONE, PrefixedNone.PN_TWO);
        }

        @Test
        void setAllSwitchesOnEveryFlagButNone() {
            for (Flag<PrefixedNone> set : emptySets()) {
                set.setAll();

                assertEquals(List.of(PrefixedNone.PN_ONE, PrefixedNone.PN_TWO, PrefixedNone.PN_OTHER_NONE), set.toList());
                assertTrue(set.isFull());
            }
        }

        @Test
        void negateOfAnEmptySetSwitchesOnEveryFlagButNone() {
            for (Flag<PrefixedNone> set : emptySets()) {
                set.negate();

                assertEquals(List.of(PrefixedNone.PN_ONE, PrefixedNone.PN_TWO, PrefixedNone.PN_OTHER_NONE), set.toList());
                assertTrue(set.isFull());
            }
        }

        @Test
        void negateOfAFullSetEmptiesIt() {
            for (Flag<PrefixedNone> set : emptySets()) {
                set.setAll();

                set.negate();

                assertTrue(set.isEmpty());
            }
        }

        /**
         * Java-only: C has no bit for flag 0, so its set can never start out holding it.
         */
        @Test
        void setAllAndNegateSwitchNoneOffIfItWasOn() {
            for (Flag<PrefixedNone> set : emptySets()) {
                set.on(PrefixedNone.PN_NONE);
                set.setAll();
                assertFalse(set.has(PrefixedNone.PN_NONE));

                set.on(PrefixedNone.PN_NONE);
                set.negate();
                assertTrue(set.isEmpty());
            }
        }

        @Test
        void noneDoesNotMakeUpForAFlagThatIsOff() {
            for (Flag<PrefixedNone> set : emptySets()) {
                set.setAll();
                set.off(PrefixedNone.PN_ONE);
                assertFalse(set.isFull());

                set.on(PrefixedNone.PN_NONE);

                assertFalse(set.isFull());
            }
        }

        @Test
        void aBareNoneIsLeftOut() {
            for (Flag<BareNone> set : emptySets(BareNone.class, BareNone.ONE, BareNone.TWO)) {
                set.setAll();

                assertEquals(List.of(BareNone.ONE, BareNone.TWO), set.toList());
            }
        }

        @Test
        void aLowerCaseNoneIsLeftOut() {
            for (Flag<LowerCaseNone> set : emptySets(LowerCaseNone.class, LowerCaseNone.LC_one, LowerCaseNone.LC_two)) {
                set.setAll();

                assertEquals(List.of(LowerCaseNone.LC_one, LowerCaseNone.LC_two), set.toList());
            }
        }
    }

    /**
     * A second flag domain, used only to check that sets over different enums never compare
     * equal.
     */
    private enum OtherFlag {
        /**
         * The only constant; its name matches one in {@link TestFlag} on purpose.
         */
        ALPHA
    }

    /**
     * {@code equals(Object)} and {@code hashCode()}: Java-only, with no C counterpart. C compares
     * two {@code bitflag} arrays only through {@code flag_is_equal} ({@code z-bitflag.c}), which
     * {@code isEqual} ports; {@code equals} gives the same answer, and {@code hashCode} must
     * agree with it so a set works as a hash key.
     */
    @Nested
    class ObjectEquality {

        @Test
        void separateSetsWithTheSameFlagsAreEqualAndHashAlike() {
            Flag<TestFlag> a = flagsOf(TestFlag.ALPHA, TestFlag.GAMMA);
            Flag<TestFlag> b = flagsOf(TestFlag.GAMMA, TestFlag.ALPHA);

            assertEquals(a, b);
            assertEquals(b, a);
            assertEquals(a.hashCode(), b.hashCode());
        }

        @Test
        void equalsAgreesWithIsEqual() {
            Flag<TestFlag> a = flagsOf(TestFlag.ALPHA, TestFlag.GAMMA);
            Flag<TestFlag> subset = flagsOf(TestFlag.ALPHA);

            assertEquals(a.isEqual(subset), a.equals(subset));
            assertEquals(subset.isEqual(a), subset.equals(a));
            assertEquals(a.isEqual(flagsOf(TestFlag.GAMMA, TestFlag.ALPHA)),
                    a.equals(flagsOf(TestFlag.GAMMA, TestFlag.ALPHA)));
        }

        @Test
        void aSubsetOrSupersetIsNotEqual() {
            Flag<TestFlag> a = flagsOf(TestFlag.ALPHA, TestFlag.GAMMA);

            assertNotEquals(a, flagsOf(TestFlag.ALPHA));
            assertNotEquals(flagsOf(TestFlag.ALPHA), a);
            assertNotEquals(a, flagsOf(TestFlag.ALPHA, TestFlag.GAMMA, TestFlag.DELTA));
        }

        @Test
        void twoEmptySetsAreEqualAndHashAlike() {
            Flag<TestFlag> other = new Flag<>(TestFlag.class);

            assertEquals(flags, other);
            assertEquals(flags.hashCode(), other.hashCode());
        }

        @Test
        void aSetEqualsItself() {
            flags.set(TestFlag.BETA);

            assertEquals(flags, flags);
        }

        @Test
        void nullAndOtherTypesAreNotEqual() {
            assertFalse(flags.equals(null));
            assertFalse(flags.equals("ALPHA"));
            assertFalse(flags.equals(EnumSet.noneOf(TestFlag.class)),
                    "an EnumSet with the same contents is not a Flag");
        }

        @Test
        void setsOverDifferentEnumsAreNeverEqualEvenWhenBothAreEmpty() {
            Flag<OtherFlag> other = new Flag<>(OtherFlag.class);

            assertNotEquals(flags, other);
            assertNotEquals(other, flags);
        }

        @Test
        void setsOverDifferentEnumsWithSameNamedFlagsAreNotEqual() {
            flags.set(TestFlag.ALPHA);
            Flag<OtherFlag> other = new Flag<>(OtherFlag.class);
            other.on(OtherFlag.ALPHA);

            assertNotEquals(flags, other);
        }

        @Test
        void aHashSetFindsAnEqualButSeparateSet() {
            Set<Flag<TestFlag>> set = new HashSet<>();
            set.add(flagsOf(TestFlag.BETA, TestFlag.DELTA));

            assertTrue(set.contains(flagsOf(TestFlag.DELTA, TestFlag.BETA)));
            assertFalse(set.contains(flagsOf(TestFlag.BETA)));
        }

        @Test
        void equalityFollowsMutation() {
            Flag<TestFlag> a = flagsOf(TestFlag.ALPHA);
            Flag<TestFlag> b = flagsOf(TestFlag.ALPHA);
            a.on(TestFlag.BETA);

            assertNotEquals(a, b);
            b.on(TestFlag.BETA);
            assertEquals(a, b);
            assertEquals(a.hashCode(), b.hashCode());
        }
    }
}
