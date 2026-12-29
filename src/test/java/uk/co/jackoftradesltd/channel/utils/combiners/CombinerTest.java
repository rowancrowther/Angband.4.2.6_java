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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import uk.co.jackoftradesltd.channel.utils.Combiner;
import uk.co.jackoftradesltd.channel.utils.UIEntryCombinerState;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the {@link Combiner} family, the port of the C source's character-sheet
 * value combiners ({@code src/ui-entry-combiner.c}).
 *
 * <p>A combiner folds the several contributions to one character-sheet line - one per
 * equipped item, say - into the single number the player sees. Each strategy answers a
 * different question ("what is the total?", "what is the best?", "does anything grant
 * this?"), and each is reachable through two code paths that should agree: an incremental
 * {@code init}/{@code accum}/{@code finish} sequence, and a one-shot {@code vec} over a
 * whole list. Both are exercised here, because seeding and finishing are written separately
 * for each, so a fix applied to one can silently miss the other. The step that folds in one
 * further value is a helper that both paths call, in C as here, except in FIRST and LAST,
 * which have no such helper.
 *
 * <p>What makes these worth testing beyond their arithmetic is the sentinel protocol. Three
 * values at the top of the {@code int} range are not values at all:
 * {@code UI_ENTRY_VALUE_NOT_PRESENT} means "this source has nothing to say", so it must be
 * skipped without disturbing the accumulator; {@code UI_ENTRY_UNKNOWN_VALUE} means "there
 * is something here but the player has not learned it", so it may occupy an empty
 * accumulator but must never displace a real value; and {@code UI_ENTRY_RESIST0_RES_VUL}
 * marks the specific case of resistance and vulnerability to the same element. Ordinary
 * arithmetic on those numbers would produce garbage, so every strategy filters them first -
 * and the ordering of those guards is the whole substance of the port.
 *
 * <p>Class CombinerTest coded before 261229, account of the two code paths corrected on 261229,
 * LAST sentinel and detached-result tests and the shared {@code vec} test added on 261229, LAST
 * replacement and count tests added on 261229, LOGICAL_OR sentinel tests and the shared
 * detached-result test added on 261229, LOGICAL_OR_WITH_CANCEL sentinel and auxiliary tests added on
 * 261229, LOGICAL_OR_WITH_CANCEL absent-after-value test added on 261229, RESIST_0 sentinel, order,
 * auxiliary and repeated-finish tests added on 261229, RESIST_0 clone and level-boundary tests added
 * on 261229, SMALLEST sentinel tests added on 261229.
 *
 * @author Rowan Crowther
 */
class CombinerTest {

    /**
     * "This source contributes nothing" - must leave an accumulator untouched.
     */
    private static final int NOT_PRESENT = Combiner.UI_ENTRY_VALUE_NOT_PRESENT;
    /**
     * "Something is here but the player has not learned what" - may fill an empty
     * accumulator, never displaces a real value.
     */
    private static final int UNKNOWN = Combiner.UI_ENTRY_UNKNOWN_VALUE;
    /**
     * "Both resistant and vulnerable to this element" - only meaningful to
     * {@link Resist0Combiner}.
     */
    private static final int RES_VUL = Combiner.UI_ENTRY_RESIST0_RES_VUL;

    /**
     * Runs the incremental path: {@code init} with the first pair, {@code accum} for each
     * subsequent pair, then {@code finish}.
     *
     * @param combiner the strategy under test
     * @param values   the primary values, at least one
     * @param auxs     the auxiliary values, the same length as {@code values}
     * @return the finished state
     */
    private static UIEntryCombinerState fold(Combiner combiner, List<Integer> values,
                                             List<Integer> auxs) {
        combiner.init(values.get(0), auxs.get(0));
        for (int index = 1; index < values.size(); index++) {
            combiner.accum(values.get(index), auxs.get(index));
        }
        return combiner.finish();
    }

    /**
     * Asserts that both the incremental and the one-shot path reduce the same input to the
     * same primary and auxiliary result.
     *
     * @param combiner    a fresh strategy instance
     * @param values      the primary values
     * @param auxs        the auxiliary values
     * @param expected    the primary result both paths must produce
     * @param expectedAux the auxiliary result both paths must produce
     */
    private static void assertBothPathsGive(Combiner combiner, List<Integer> values,
                                            List<Integer> auxs, int expected, int expectedAux) {
        UIEntryCombinerState incremental = fold(combiner.clone(), values, auxs);
        assertEquals(expected, incremental.getAccum(), "incremental accum");
        assertEquals(expectedAux, incremental.getAccumAux(), "incremental accumAux");

        UIEntryCombinerState oneShot = combiner.clone().vec(values.size(), values, auxs);
        assertEquals(expected, oneShot.getAccum(), "vec accum");
        assertEquals(expectedAux, oneShot.getAccumAux(), "vec accumAux");
    }

    /**
     * Every strategy, for the contract tests that apply to all of them.
     *
     * @return one fresh instance of each combiner
     */
    private static Stream<Combiner> allCombiners() {
        return Stream.of(new AddCombiner(), new BitwiseOrCombiner(), new FirstCombiner(),
                new LargestCombiner(), new LastCombiner(), new LogicalOrCombiner(),
                new LogicalOrWithCancelCombiner(), new Resist0Combiner(),
                new SmallestCombiner());
    }

    @Test
    void theSharedContractCoversEveryStrategyInThePackage() {
        // The contract tests are only as good as allCombiners(). If a tenth strategy is
        // added and not listed there it would silently escape all of them, so the count is
        // pinned here where the failure names the reason.
        assertEquals(9, allCombiners().count());
    }

    /**
     * Behaviour every strategy shares, regardless of how it folds values.
     */
    @Nested
    class SharedContract {

        @Test
        void theThreeSentinelsAreDistinctAndSitAtTheTopOfTheRange() {
            // They are the three largest ints, well above any level the game deals in. ADD
            // stops at MAX - 2, which keeps a total off the top two but not off RES_VUL.
            assertEquals(Integer.MAX_VALUE, UNKNOWN);
            assertEquals(Integer.MAX_VALUE - 1, NOT_PRESENT);
            assertEquals(Integer.MAX_VALUE - 2, RES_VUL);
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void vecRejectsAListShorterThanTheRequestedCount(Combiner combiner) {
            // Guarding rather than throwing: the C original indexes raw arrays here, so a
            // short list is a caller bug that must be caught before it reads off the end.
            assertNull(combiner.vec(5, List.of(1, 2), List.of(1, 2)));
            assertNull(combiner.vec(3, List.of(1, 2, 3), List.of(1)));
            assertNull(combiner.vec(3, List.of(1), List.of(1, 2, 3)));
            assertNull(combiner.vec(1, List.of(), List.of()));
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void vecOfNothingIsNotPresent(Combiner combiner) {
            UIEntryCombinerState result = combiner.vec(0, List.of(), List.of());

            assertEquals(NOT_PRESENT, result.getAccum());
            assertEquals(NOT_PRESENT, result.getAccumAux());
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void vecOfASingleValueIsThatValue(Combiner combiner) {
            // Whatever the strategy, folding one contribution cannot change it - except for
            // the two that normalize ("is it non-zero?"), so a plain 1 is used here.
            UIEntryCombinerState result = combiner.vec(1, List.of(1), List.of(1));

            assertEquals(1, result.getAccum(), combiner.getClass().getSimpleName());
            assertEquals(1, result.getAccumAux(), combiner.getClass().getSimpleName());
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void cloningAnUninitializedCombinerGivesAFreshOneOfTheSameKind(Combiner combiner) {
            Combiner copy = combiner.clone();

            assertNotSame(combiner, copy);
            assertEquals(combiner.getClass(), copy.getClass());
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void aCloneCarriesTheStateButAccumulatesIndependently(Combiner combiner) {
            String name = combiner.getClass().getSimpleName();

            // The copy starts from where the original had got to.
            combiner.init(1, 1);
            UIEntryCombinerState carried = combiner.clone().finish();
            assertEquals(1, carried.getAccum(), name);
            assertEquals(1, carried.getAccumAux(), name);

            // Folding 5 and then -2 onto 0 moves every strategy except FIRST, whose accum does
            // nothing in C either. Without that movement the check on the original would pass
            // even if the two shared one state.
            combiner.init(0, 0);
            Combiner copy = combiner.clone();
            copy.accum(5, 5);
            copy.accum(-2, -2);
            if (!(combiner instanceof FirstCombiner)) {
                assertNotEquals(0, copy.finish().getAccum(), name);
                assertNotEquals(0, copy.finish().getAccumAux(), name);
            }
            assertEquals(0, combiner.finish().getAccum(), name);
            assertEquals(0, combiner.finish().getAccumAux(), name);

            // Starting a new fold on the copy must not restart the original. This is the only
            // way to disturb a FIRST fold, so it is the check that covers it.
            copy.init(7, 7);
            assertEquals(0, combiner.finish().getAccum(), name);
            assertEquals(0, combiner.finish().getAccumAux(), name);
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void finishReturnsADetachedStateRatherThanTheLiveOne(Combiner combiner) {
            combiner.init(1, 1);

            UIEntryCombinerState first = combiner.finish();
            UIEntryCombinerState second = combiner.finish();

            assertNotSame(first, second);
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void writingToAResultDoesNotReachTheFold(Combiner combiner) {
            // A lone 1 finishes as 1 in every C row, whatever was done to an earlier snapshot.
            String name = combiner.getClass().getSimpleName();
            combiner.init(1, 1);

            UIEntryCombinerState result = combiner.finish();
            result.setAccum(0);
            result.setAccumAux(0);

            assertEquals(1, combiner.finish().getAccum(), name);
            assertEquals(1, combiner.finish().getAccumAux(), name);
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void anAbsentContributionIsSkippedEntirely(Combiner combiner) {
            // NOT_PRESENT is the "no opinion" sentinel: between two real values, folding it in
            // must give the same answer as leaving it out. In C that is 1 + 1 for ADD, and 1 for
            // every other row. The gap has to be in the middle, because FIRST and LAST take
            // whatever sits at their own end, sentinel or not.
            List<Integer> run = List.of(1, NOT_PRESENT, 1);
            int expected = combiner instanceof AddCombiner ? 2 : 1;

            assertBothPathsGive(combiner, run, run, expected, expected);
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void vecReadsOnlyTheFirstNContributions(Combiner combiner) {
            // Every vec_func in ui-entry-combiner.c stops at n. The trailing 8 and -5 would move
            // every strategy except FIRST if they were read.
            List<Integer> run = List.of(1, 1, 8, -5);
            int expected = combiner instanceof AddCombiner ? 2 : 1;

            UIEntryCombinerState result = combiner.vec(2, run, run);

            assertEquals(expected, result.getAccum(), combiner.getClass().getSimpleName());
            assertEquals(expected, result.getAccumAux(), combiner.getClass().getSimpleName());
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void vecOfANegativeCountIsNotPresent(Combiner combiner) {
            // The C tests n > 0, or loops while i < n, so a negative count reads nothing.
            UIEntryCombinerState result = combiner.vec(-1, List.of(1), List.of(1));

            assertEquals(NOT_PRESENT, result.getAccum(), combiner.getClass().getSimpleName());
            assertEquals(NOT_PRESENT, result.getAccumAux(), combiner.getClass().getSimpleName());
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void vecLeavesARunningFoldAlone(Combiner combiner) {
            // C's vec_func is not given the state struct, so it cannot touch a fold. A lone 0
            // finishes as 0 in every row, and 8 then -5 combine to something else in every row.
            String name = combiner.getClass().getSimpleName();
            List<Integer> run = List.of(8, -5);
            combiner.init(0, 0);

            UIEntryCombinerState oneShot = combiner.vec(2, run, run);

            assertNotEquals(0, oneShot.getAccum(), name);
            assertNotEquals(0, oneShot.getAccumAux(), name);
            assertEquals(0, combiner.finish().getAccum(), name);
            assertEquals(0, combiner.finish().getAccumAux(), name);
        }

        @ParameterizedTest
        @MethodSource("uk.co.jackoftradesltd.channel.utils.combiners.CombinerTest#allCombiners")
        void initDiscardsTheEarlierFold(Combiner combiner) {
            // Every init_func overwrites both channels, and RESIST_0's zeroes its scratch ints, so
            // nothing from the first fold - the vulnerability included - reaches the second.
            combiner.init(-5, -5);
            combiner.init(1, 1);

            UIEntryCombinerState result = combiner.finish();

            assertEquals(1, result.getAccum(), combiner.getClass().getSimpleName());
            assertEquals(1, result.getAccumAux(), combiner.getClass().getSimpleName());
        }
    }

    /**
     * {@link AddCombiner} - totals, as used for numeric bonuses that stack.
     */
    @Nested
    class Adding {

        @Test
        void valuesAndAuxiliariesAreSummedSeparately() {
            assertBothPathsGive(new AddCombiner(), List.of(1, 2, 3), List.of(10, 20, 30),
                    6, 60);
        }

        @Test
        void negativeContributionsSubtract() {
            assertBothPathsGive(new AddCombiner(), List.of(5, -3), List.of(0, 0), 2, 0);
        }

        @Test
        void anUnknownContributionOccupiesAnEmptyAccumulatorButNotAFullOne() {
            assertBothPathsGive(new AddCombiner(), List.of(NOT_PRESENT, UNKNOWN),
                    List.of(NOT_PRESENT, UNKNOWN), UNKNOWN, UNKNOWN);
            assertBothPathsGive(new AddCombiner(), List.of(5, UNKNOWN), List.of(0, 0), 5, 0);
        }

        @Test
        void aRealValueDisplacesAnUnknownAccumulator() {
            assertBothPathsGive(new AddCombiner(), List.of(UNKNOWN, 5), List.of(0, 0), 5, 0);
        }

        @Test
        void aRealValueDisplacesAnAbsentAccumulator() {
            // add_combine_accum_help replaces an absent total outright. Added to it instead, 5
            // would hit the cap and -7 would come out as MAX - 8.
            assertBothPathsGive(new AddCombiner(), List.of(NOT_PRESENT, 5),
                    List.of(NOT_PRESENT, -7), 5, -7);
        }

        @Test
        void aSumThatWouldLandOnASentinelIsCappedBelowIt() {
            // Neither sum overflows an int, so only the "- 2" in the guard stops them: 2 more
            // than MAX - 3 is NOT_PRESENT, and 3 more is UNKNOWN.
            assertBothPathsGive(new AddCombiner(), List.of(2, Integer.MAX_VALUE - 3),
                    List.of(3, Integer.MAX_VALUE - 3),
                    Integer.MAX_VALUE - 2, Integer.MAX_VALUE - 2);
        }

        @Test
        void additionSaturatesJustBelowUnknownAndNotPresent() {
            // The cap is MAX - 2 rather than MAX so a saturated total can never be mistaken
            // for UNKNOWN or NOT_PRESENT. It is the same number as RES_VUL, in C as here.
            AddCombiner combiner = new AddCombiner();
            combiner.init(10, 0);
            combiner.accum(Integer.MAX_VALUE - 3, 0);

            assertEquals(Integer.MAX_VALUE - 2, combiner.finish().getAccum());
        }

        @Test
        void additionSaturatesAtTheBottomOfTheRangeToo() {
            AddCombiner combiner = new AddCombiner();
            combiner.init(-10, 0);
            combiner.accum(Integer.MIN_VALUE + 5, 0);

            assertEquals(Integer.MIN_VALUE, combiner.finish().getAccum());
        }

        @Test
        void sumsLandingExactlyOnEitherLimitAreKept() {
            assertBothPathsGive(new AddCombiner(), List.of(Integer.MAX_VALUE - 3, 1),
                    List.of(Integer.MIN_VALUE + 1, -1),
                    Integer.MAX_VALUE - 2, Integer.MIN_VALUE);
        }

        @Test
        void aCappedTotalForgetsTheExcess() {
            // The cap is applied at each step, so a later contribution moves the total from
            // the limit and not from the sum the inputs would have reached.
            assertBothPathsGive(new AddCombiner(), List.of(Integer.MAX_VALUE - 2, 5, -1),
                    List.of(Integer.MIN_VALUE, -5, 1),
                    Integer.MAX_VALUE - 3, Integer.MIN_VALUE + 1);
        }

        @Test
        void anUnknownTotalStaysUnknownUntilARealValueArrives() {
            // Zero is a real value: it replaces UNKNOWN rather than being skipped.
            assertBothPathsGive(new AddCombiner(), List.of(UNKNOWN, UNKNOWN, NOT_PRESENT),
                    List.of(UNKNOWN, NOT_PRESENT, 0), UNKNOWN, 0);
        }
    }

    /**
     * {@link BitwiseOrCombiner} - accumulating a set of bits.
     */
    @Nested
    class BitwiseOr {

        @Test
        void bitsFromEveryContributionAreUnioned() {
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(0b0101, 0b0011),
                    List.of(0b1000, 0b0001), 0b0111, 0b1001);
        }

        @Test
        void orIsIdempotent() {
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(0b0110, 0b0110),
                    List.of(0, 0), 0b0110, 0);
        }

        @Test
        void aRealValueDisplacesAnUnknownAccumulatorRatherThanBeingOredIntoIt() {
            // UNKNOWN has every bit set except the sign bit, so OR-ing into it would swallow
            // any positive value entirely. The sentinel has to be replaced outright.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(UNKNOWN, 0b0100),
                    List.of(0, 0), 0b0100, 0);
        }

        @Test
        void anUnknownContributionOccupiesAnEmptyAccumulatorButNotAFullOne() {
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(NOT_PRESENT, UNKNOWN),
                    List.of(5, UNKNOWN), UNKNOWN, 5);
        }

        @Test
        void aRealValueDisplacesAnAbsentAccumulator() {
            // bitwise_or_combine_accum_help replaces an absent total outright. OR-ed into it
            // instead, 4 would come out as NOT_PRESENT and -8 as -2.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(NOT_PRESENT, 4),
                    List.of(NOT_PRESENT, -8), 4, -8);
        }

        @Test
        void anUnknownTotalStaysUnknownUntilARealValueArrives() {
            // Zero is a real value: it replaces UNKNOWN rather than being skipped.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(UNKNOWN, NOT_PRESENT),
                    List.of(UNKNOWN, 0), UNKNOWN, 0);
        }

        @Test
        void theSignBitIsUnionedLikeAnyOther() {
            // -8 is ...11000 and 5 is ...00101, so the union is ...11101, which is -3.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(-8, 5), List.of(5, -8),
                    -3, -3);
        }

        @Test
        void bitsThatUnionIntoASentinelAreNotClamped() {
            // Unlike ADD, bitwise_or_combine_accum_help has no guard here: 0x7FFFFFF0 with 0xF
            // is UNKNOWN, and with 0xE is NOT_PRESENT.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(0x7FFFFFF0, 0xF),
                    List.of(0x7FFFFFF0, 0xE), UNKNOWN, NOT_PRESENT);

            // The total is then treated as a sentinel, so the next real value replaces it.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(0x7FFFFFF0, 0xF, 1),
                    List.of(0x7FFFFFF0, 0xE, 1), 1, 1);
        }

        @Test
        void theResistanceSentinelIsJustBits() {
            // bitwise_or_combine_accum_help tests only for the other two. RES_VUL is
            // 0x7FFFFFFD, so OR-ing in 1 changes nothing and OR-ing in 2 makes UNKNOWN.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(RES_VUL, 1),
                    List.of(RES_VUL, 2), RES_VUL, UNKNOWN);

            // It fills an absent total, and UNKNOWN does not displace it.
            assertBothPathsGive(new BitwiseOrCombiner(), List.of(NOT_PRESENT, RES_VUL),
                    List.of(RES_VUL, UNKNOWN), RES_VUL, RES_VUL);
        }
    }

    /**
     * {@link FirstCombiner} and {@link LastCombiner} - positional picks.
     */
    @Nested
    class Positional {

        @Test
        void firstKeepsTheOpeningContributionAndIgnoresTheRest() {
            assertBothPathsGive(new FirstCombiner(), List.of(7, 8, 9), List.of(70, 80, 90),
                    7, 70);
        }

        @Test
        void firstKeepsAnOpeningSentinelOnEitherChannel() {
            // simple_combine_init and first_vec store both channels as given, and
            // dummy_combine_accum does nothing, so no later real value displaces a sentinel.
            assertBothPathsGive(new FirstCombiner(), List.of(UNKNOWN, 3), List.of(NOT_PRESENT, 4),
                    UNKNOWN, NOT_PRESENT);
            assertBothPathsGive(new FirstCombiner(), List.of(NOT_PRESENT, 3), List.of(RES_VUL, 4),
                    NOT_PRESENT, RES_VUL);
            assertBothPathsGive(new FirstCombiner(), List.of(RES_VUL, 3), List.of(UNKNOWN, 4),
                    RES_VUL, UNKNOWN);
        }

        @Test
        void firstIsNotDisplacedByAnyLaterContribution() {
            // dummy_combine_accum does nothing, so neither a sentinel nor a larger, smaller or
            // negative figure changes what simple_combine_init stored, zero included.
            assertBothPathsGive(new FirstCombiner(), List.of(0, UNKNOWN, NOT_PRESENT, RES_VUL, 9),
                    List.of(-4, RES_VUL, UNKNOWN, NOT_PRESENT, -9), 0, -4);
        }

        @Test
        void writingToAFirstResultDoesNotReachTheFold() {
            FirstCombiner combiner = new FirstCombiner();
            combiner.init(7, 70);

            UIEntryCombinerState result = combiner.finish();
            result.setAccum(1);
            result.setAccumAux(2);

            assertEquals(7, combiner.finish().getAccum());
            assertEquals(70, combiner.finish().getAccumAux());
        }

        @Test
        void lastKeepsTheClosingContribution() {
            assertBothPathsGive(new LastCombiner(), List.of(7, 8, 9), List.of(70, 80, 90),
                    9, 90);
        }

        @Test
        void lastKeepsAClosingSentinelOnEitherChannel() {
            // last_combine_accum and last_vec store both channels as given, so a closing sentinel
            // displaces the real value before it.
            assertBothPathsGive(new LastCombiner(), List.of(3, UNKNOWN), List.of(4, NOT_PRESENT),
                    UNKNOWN, NOT_PRESENT);
            assertBothPathsGive(new LastCombiner(), List.of(3, NOT_PRESENT), List.of(4, RES_VUL),
                    NOT_PRESENT, RES_VUL);
            assertBothPathsGive(new LastCombiner(), List.of(3, RES_VUL), List.of(4, UNKNOWN),
                    RES_VUL, UNKNOWN);
        }

        @Test
        void lastLetsZeroAndNegativesReplaceWhatWasHeld() {
            // last_combine_accum assigns unconditionally: a zero or a smaller figure wins.
            assertBothPathsGive(new LastCombiner(), List.of(5, 0), List.of(6, -3), 0, -3);
            assertBothPathsGive(new LastCombiner(), List.of(0, -4), List.of(-3, 0), -4, 0);
        }

        @Test
        void lastVecTakesElementNMinusOneRatherThanTheEndOfTheList() {
            // last_vec reads vals[n - 1], whatever lies beyond it.
            UIEntryCombinerState result =
                    new LastCombiner().vec(2, List.of(3, 4, 5), List.of(30, 40, 50));

            assertEquals(4, result.getAccum());
            assertEquals(40, result.getAccumAux());
        }

        @Test
        void writingToALastResultDoesNotReachTheFold() {
            LastCombiner combiner = new LastCombiner();
            combiner.init(7, 70);
            combiner.accum(8, 80);

            UIEntryCombinerState result = combiner.finish();
            result.setAccum(1);
            result.setAccumAux(2);

            assertEquals(8, combiner.finish().getAccum());
            assertEquals(80, combiner.finish().getAccumAux());
        }

        @Test
        void positionalPicksDoNotFilterSentinels() {
            // Unlike every other strategy these take the value at a position verbatim, so a
            // sentinel in that slot survives to the caller.
            UIEntryCombinerState first =
                    new FirstCombiner().vec(2, List.of(UNKNOWN, 3), List.of(0, 0));
            assertEquals(UNKNOWN, first.getAccum());

            UIEntryCombinerState last =
                    new LastCombiner().vec(2, List.of(3, UNKNOWN), List.of(0, 0));
            assertEquals(UNKNOWN, last.getAccum());
        }
    }

    /**
     * {@link LargestCombiner} and {@link SmallestCombiner} - extremes.
     */
    @Nested
    class Extremes {

        @Test
        void largestPicksTheMaximumOfEachChannel() {
            assertBothPathsGive(new LargestCombiner(), List.of(1, 9, 5), List.of(30, 10, 20),
                    9, 30);
        }

        @Test
        void smallestPicksTheMinimumOfEachChannel() {
            assertBothPathsGive(new SmallestCombiner(), List.of(9, 1, 5), List.of(30, 10, 20),
                    1, 10);
        }

        @Test
        void extremesHandleNegativesByValueNotMagnitude() {
            assertBothPathsGive(new LargestCombiner(), List.of(-5, -1), List.of(0, 0), -1, 0);
            assertBothPathsGive(new SmallestCombiner(), List.of(-5, -1), List.of(0, 0), -5, 0);
        }

        @Test
        void theUnknownSentinelIsNotTreatedAsAHugeNumber() {
            // UNKNOWN is Integer.MAX_VALUE; a naive max() would return it and report the
            // player's best resistance as an unlearned rune.
            assertBothPathsGive(new LargestCombiner(), List.of(5, UNKNOWN), List.of(0, 0),
                    5, 0);
        }

        @Test
        void theNotPresentSentinelIsNotTreatedAsAHugeNumberEither() {
            assertBothPathsGive(new LargestCombiner(), List.of(5, NOT_PRESENT), List.of(0, 0),
                    5, 0);
            assertBothPathsGive(new SmallestCombiner(), List.of(5, NOT_PRESENT), List.of(0, 0),
                    5, 0);
        }

        @Test
        void anUnknownContributionFillsAnAbsentAccumulator() {
            // Order matters: NOT_PRESENT first leaves the accumulator absent, so the
            // following UNKNOWN can occupy it - the mirror image of an absent contribution
            // being skipped.
            assertBothPathsGive(new LargestCombiner(), List.of(NOT_PRESENT, UNKNOWN),
                    List.of(0, 0), UNKNOWN, 0);
            assertBothPathsGive(new SmallestCombiner(), List.of(NOT_PRESENT, UNKNOWN),
                    List.of(0, 0), UNKNOWN, 0);
        }

        @Test
        void aRealValueReplacesAnUnknownAccumulator() {
            assertBothPathsGive(new LargestCombiner(), List.of(UNKNOWN, 5), List.of(0, 0),
                    5, 0);
            assertBothPathsGive(new SmallestCombiner(), List.of(UNKNOWN, 5), List.of(0, 0),
                    5, 0);
        }

        @Test
        void aRealValueReplacesAnAbsentAccumulator() {
            assertBothPathsGive(new LargestCombiner(), List.of(NOT_PRESENT, 5), List.of(0, 0),
                    5, 0);
            assertBothPathsGive(new SmallestCombiner(), List.of(NOT_PRESENT, 5), List.of(0, 0),
                    5, 0);
        }

        @Test
        void largestTreatsTheResistanceAndVulnerabilitySentinelAsAnOrdinaryNumber() {
            // largest_combine_accum_help tests only for the other two sentinels, so RES_VUL is
            // compared as MAX - 2 and beats 5, whether it comes first or second.
            assertBothPathsGive(new LargestCombiner(), List.of(RES_VUL, 5), List.of(5, RES_VUL),
                    RES_VUL, RES_VUL);
        }

        @Test
        void largestResolvesTheSentinelsOnEachChannelSeparately() {
            // largest_combine_accum calls the helper once per channel, so what one channel
            // holds has no say in the other.
            assertBothPathsGive(new LargestCombiner(), List.of(NOT_PRESENT, 4, 2),
                    List.of(7, UNKNOWN, NOT_PRESENT), 4, 7);
            assertBothPathsGive(new LargestCombiner(), List.of(3, NOT_PRESENT),
                    List.of(NOT_PRESENT, UNKNOWN), 3, UNKNOWN);
        }

        @Test
        void anUnknownLargestLastsOnlyUntilARealValueArrives() {
            assertBothPathsGive(new LargestCombiner(), List.of(UNKNOWN, NOT_PRESENT, UNKNOWN),
                    List.of(NOT_PRESENT, NOT_PRESENT, NOT_PRESENT), UNKNOWN, NOT_PRESENT);
            // INT_MIN is smaller than any sentinel, so only the explicit tests let it in.
            assertBothPathsGive(new LargestCombiner(), List.of(UNKNOWN, Integer.MIN_VALUE),
                    List.of(NOT_PRESENT, Integer.MIN_VALUE),
                    Integer.MIN_VALUE, Integer.MIN_VALUE);
        }

        @Test
        void anAbsentContributionDoesNotDisplaceAnUnknownSmallest() {
            // NOT_PRESENT is one less than UNKNOWN, so without the early return in
            // smallest_combine_accum_help it would win the comparison.
            assertBothPathsGive(new SmallestCombiner(), List.of(UNKNOWN, NOT_PRESENT),
                    List.of(UNKNOWN, NOT_PRESENT), UNKNOWN, UNKNOWN);
        }

        @Test
        void smallestTreatsTheResistanceAndVulnerabilitySentinelAsAnOrdinaryNumber() {
            // smallest_combine_accum_help tests only for the other two sentinels, so RES_VUL
            // displaces them and is not displaced by them, but loses to 5 in either order.
            assertBothPathsGive(new SmallestCombiner(), List.of(UNKNOWN, RES_VUL),
                    List.of(NOT_PRESENT, RES_VUL), RES_VUL, RES_VUL);
            assertBothPathsGive(new SmallestCombiner(), List.of(RES_VUL, UNKNOWN),
                    List.of(RES_VUL, NOT_PRESENT), RES_VUL, RES_VUL);
            assertBothPathsGive(new SmallestCombiner(), List.of(RES_VUL, 5), List.of(5, RES_VUL),
                    5, 5);
        }

        @Test
        void smallestResolvesTheSentinelsOnEachChannelSeparately() {
            // smallest_combine_accum calls the helper once per channel, so what one channel
            // holds has no say in the other.
            assertBothPathsGive(new SmallestCombiner(), List.of(NOT_PRESENT, 2, 4),
                    List.of(7, UNKNOWN, NOT_PRESENT), 2, 7);
            assertBothPathsGive(new SmallestCombiner(), List.of(3, UNKNOWN),
                    List.of(NOT_PRESENT, UNKNOWN), 3, UNKNOWN);
        }
    }

    /**
     * {@link LogicalOrCombiner} - "does anything grant this at all?".
     */
    @Nested
    class LogicalOr {

        @Test
        void anyNonZeroContributionNormalizesTheResultToOne() {
            assertBothPathsGive(new LogicalOrCombiner(), List.of(0, 7), List.of(0, 0), 1, 0);
            assertBothPathsGive(new LogicalOrCombiner(), List.of(5, 5), List.of(0, 0), 1, 0);
        }

        @Test
        void allZeroContributionsStayZero() {
            assertBothPathsGive(new LogicalOrCombiner(), List.of(0, 0), List.of(0, 0), 0, 0);
        }

        @Test
        void aNegativeContributionCountsAsPresent() {
            // Plain logical-or has no notion of cancelling; -1 is simply non-zero.
            assertBothPathsGive(new LogicalOrCombiner(), List.of(0, -1), List.of(0, 0), 1, 0);
        }

        @Test
        void theValueAndAuxiliaryChannelsAreIndependent() {
            assertBothPathsGive(new LogicalOrCombiner(), List.of(0, 0), List.of(0, 3), 0, 1);
        }

        @Test
        void anUnknownContributionAloneStaysUnknownRatherThanBeingTreatedAsTrue() {
            // UNKNOWN is Integer.MAX_VALUE; letting it reach the final OR would read as
            // non-zero and falsely report the property as true.
            assertBothPathsGive(new LogicalOrCombiner(), List.of(UNKNOWN), List.of(0),
                    UNKNOWN, 0);
        }

        @Test
        void anUnknownContributionFillsAnAbsentAccumulator() {
            assertBothPathsGive(new LogicalOrCombiner(), List.of(NOT_PRESENT, UNKNOWN),
                    List.of(0, 0), UNKNOWN, 0);
        }

        @Test
        void aRealValueReplacesAnUnknownAccumulator() {
            assertBothPathsGive(new LogicalOrCombiner(), List.of(UNKNOWN, 5), List.of(0, 0),
                    1, 0);
        }

        @Test
        void anUnknownContributionDoesNotDisturbAnAlreadySetAccumulator() {
            // Once the accumulator holds a real 0/1, a later UNKNOWN must leave it alone -
            // the sentinel only gets to fill an accumulator that is still absent.
            assertBothPathsGive(new LogicalOrCombiner(), List.of(5, UNKNOWN), List.of(0, 0),
                    1, 0);
        }

        @Test
        void unknownAndZeroGiveZeroInEitherOrder() {
            // logical_or_combine_accum_help returns before the OR when x is UNKNOWN, and replaces
            // an UNKNOWN total with (x != 0). UNKNOWN is a nonzero int, so either slip gives 1.
            assertBothPathsGive(new LogicalOrCombiner(), List.of(0, UNKNOWN), List.of(UNKNOWN, 0),
                    0, 0);
        }

        @Test
        void aRealValueReplacesAnAbsentAccumulator() {
            // NOT_PRESENT is a nonzero int, so OR-ing into it rather than replacing it would
            // turn the 0 into 1.
            assertBothPathsGive(new LogicalOrCombiner(), List.of(NOT_PRESENT, 0),
                    List.of(NOT_PRESENT, 7), 0, 1);
        }

        @Test
        void anOpeningSentinelIsKeptOnEitherChannel() {
            // logical_combine_init stores UNKNOWN and NOT_PRESENT as given on both channels, and
            // logical_or_combine_accum_help skips a NOT_PRESENT that follows.
            assertBothPathsGive(new LogicalOrCombiner(), List.of(UNKNOWN, NOT_PRESENT),
                    List.of(NOT_PRESENT, NOT_PRESENT), UNKNOWN, NOT_PRESENT);
            assertBothPathsGive(new LogicalOrCombiner(), List.of(NOT_PRESENT, NOT_PRESENT),
                    List.of(UNKNOWN, NOT_PRESENT), NOT_PRESENT, UNKNOWN);
        }

        @Test
        void theResistanceSentinelCountsAsTrue() {
            // C tests only for the other two sentinels, so RES_VUL is just a nonzero value,
            // whether it opens the fold or arrives later.
            assertBothPathsGive(new LogicalOrCombiner(), List.of(RES_VUL, 0), List.of(0, RES_VUL),
                    1, 1);
        }
    }

    /**
     * {@link LogicalOrWithCancelCombiner} - as above, but any negative contribution overrides
     * every positive one, giving -1. C's {@code ui_entry.txt} describes the row in those terms;
     * no entry in the shipped file uses it.
     *
     * <p>Class LogicalOrWithCancel coded before 261229, account of the row corrected on 261229.
     */
    @Nested
    class LogicalOrWithCancel {

        @Test
        void positiveContributionsAloneGiveOne() {
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(0, 5),
                    List.of(0, 0), 1, 0);
        }

        @Test
        void aNegativeContributionCancelsAPositiveOne() {
            // Both bits end up set; finish() collapses that to -1, the "cancelled" answer.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(3, -2),
                    List.of(0, 0), -1, 0);
        }

        @Test
        void orderOfContributionsDoesNotMatter() {
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(-2, 3),
                    List.of(0, 0), -1, 0);
        }

        @Test
        void negativeContributionsAloneAlsoGiveMinusOne() {
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(-1, -4),
                    List.of(0, 0), -1, 0);
        }

        @Test
        void allZeroContributionsStayZero() {
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(0, 0),
                    List.of(0, 0), 0, 0);
        }

        @Test
        void theIntermediateBitPairNeverEscapesThroughFinish() {
            // The accumulator holds 1 for "some positive", 2 for "some negative" and 3 for
            // both; only finish() maps that back to the -1/0/1 the UI understands, so a
            // bare 2 or 3 reaching a caller would be a leak of the internal encoding.
            LogicalOrWithCancelCombiner combiner = new LogicalOrWithCancelCombiner();
            combiner.init(-5, 0);

            assertEquals(-1, combiner.finish().getAccum());
        }

        @Test
        void theAuxiliaryChannelIsCollapsedOnItsOwn() {
            // C collapses accum and accum_aux separately, in the finish function and again in
            // logical_or_with_cancel_vec, so a negative on one channel has no say in the other.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(0, 5),
                    List.of(3, -2), 1, -1);
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(-4, 0),
                    List.of(0, 6), -1, 1);
        }

        @Test
        void aTotalThatIsStillASentinelIsNotCollapsed() {
            // UNKNOWN and NOT_PRESENT both have bit 1 set, so without C's guard on the collapse
            // each would be reported as -1.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(UNKNOWN),
                    List.of(NOT_PRESENT), UNKNOWN, NOT_PRESENT);
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(NOT_PRESENT, NOT_PRESENT),
                    List.of(UNKNOWN, NOT_PRESENT), NOT_PRESENT, UNKNOWN);
        }

        @Test
        void anUnknownContributionFillsAnAbsentAccumulator() {
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(NOT_PRESENT, UNKNOWN),
                    List.of(NOT_PRESENT, UNKNOWN), UNKNOWN, UNKNOWN);
        }

        @Test
        void anAbsentContributionDoesNotDisturbARealTotal() {
            // NOT_PRESENT is a positive int too: a missed early return would turn the 0 into 1.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(0, NOT_PRESENT),
                    List.of(-2, NOT_PRESENT), 0, -1);
        }

        @Test
        void anUnknownContributionDoesNotDisturbARealTotal() {
            // UNKNOWN is a positive int, so a missed early return would turn the 0 into 1.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(0, UNKNOWN),
                    List.of(-2, UNKNOWN), 0, -1);
        }

        @Test
        void aRealValueReplacesAnUnknownAccumulator() {
            // OR-ed into UNKNOWN instead, 5 would leave the total UNKNOWN and so would 0.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(UNKNOWN, 5),
                    List.of(UNKNOWN, 0), 1, 0);
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(UNKNOWN, -5),
                    List.of(0, 0), -1, 0);
        }

        @Test
        void aRealValueReplacesAnAbsentAccumulator() {
            // OR-ed into NOT_PRESENT instead, 5 would give UNKNOWN and -5 would be lost.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(NOT_PRESENT, 5),
                    List.of(NOT_PRESENT, -5), 1, -1);
        }

        @Test
        void theResistanceSentinelCountsAsPositive() {
            // C tests only for the other two sentinels, so RES_VUL is just a positive value,
            // whether it opens the fold or arrives later, and a negative overrides it.
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(RES_VUL, 0),
                    List.of(0, RES_VUL), 1, 1);
            assertBothPathsGive(new LogicalOrWithCancelCombiner(), List.of(RES_VUL, -1),
                    List.of(-1, RES_VUL), -1, -1);
        }
    }

    /**
     * {@link Resist0Combiner} - element resistance, which tracks resistance and
     * vulnerability separately before collapsing them.
     *
     * <p>Class Resist0 coded before 261229, sentinel, order, auxiliary and repeated-finish tests added
     * on 261229, clone and level-boundary tests added on 261229.
     */
    @Nested
    class Resist0 {

        @Test
        void resistanceAloneIsReportedAsItsLevel() {
            assertBothPathsGive(new Resist0Combiner(), List.of(2), List.of(0), 2, 0);
        }

        @Test
        void theStrongestResistanceWins() {
            assertBothPathsGive(new Resist0Combiner(), List.of(1, 2), List.of(0, 0), 2, 0);
        }

        @Test
        void vulnerabilityAloneIsReportedAsMinusOne() {
            assertBothPathsGive(new Resist0Combiner(), List.of(-1), List.of(0), -1, 0);
        }

        @Test
        void resistanceAndVulnerabilityTogetherCollapseToTheResVulSentinel() {
            // The player is both resistant and vulnerable; neither number alone would be
            // honest, so the UI is handed the sentinel that says exactly that.
            assertBothPathsGive(new Resist0Combiner(), List.of(2, -1), List.of(0, 0),
                    RES_VUL, 0);
        }

        @Test
        void theResVulSentinelSurvivesBeingFedBackIn() {
            assertBothPathsGive(new Resist0Combiner(), List.of(RES_VUL), List.of(0),
                    RES_VUL, 0);
        }

        @Test
        void immunityOutranksVulnerabilityInsteadOfCollapsing() {
            // Level 3 is immunity: it is not merely the strongest resistance, it is past the
            // threshold where a vulnerability can still qualify the answer.
            assertBothPathsGive(new Resist0Combiner(), List.of(3, -1), List.of(0, 0), 3, 0);
        }

        @Test
        void orderOfContributionsDoesNotMatter() {
            // The most positive and the most negative are kept apart until the end, so a
            // vulnerability that comes first still meets the resistance or immunity after it.
            assertBothPathsGive(new Resist0Combiner(), List.of(-1, 2), List.of(-1, 3), RES_VUL, 3);
        }

        @Test
        void theAuxiliaryChannelIsResolvedOnItsOwn() {
            // C resolves accum and accum_aux separately, in the finish function and again in
            // resist_0_vec, so what one channel holds has no say in the other.
            assertBothPathsGive(new Resist0Combiner(), List.of(3, -1), List.of(2, -1), 3, RES_VUL);
            assertBothPathsGive(new Resist0Combiner(), List.of(2, 0), List.of(0, -2), 2, -1);
            assertBothPathsGive(new Resist0Combiner(), List.of(-2, 0), List.of(0, 2), -1, 2);
        }

        @Test
        void anOpeningSentinelIsKeptOnEitherChannel() {
            // resist_0_combine_init stores UNKNOWN and NOT_PRESENT as given in both halves of a
            // channel, and resist_0_combine_accum_help skips a NOT_PRESENT that follows.
            assertBothPathsGive(new Resist0Combiner(), List.of(UNKNOWN, NOT_PRESENT),
                    List.of(NOT_PRESENT, NOT_PRESENT), UNKNOWN, NOT_PRESENT);
            assertBothPathsGive(new Resist0Combiner(), List.of(NOT_PRESENT, NOT_PRESENT),
                    List.of(UNKNOWN, NOT_PRESENT), NOT_PRESENT, UNKNOWN);
        }

        @Test
        void anUnknownContributionFillsAnAbsentAccumulator() {
            assertBothPathsGive(new Resist0Combiner(), List.of(NOT_PRESENT, UNKNOWN),
                    List.of(NOT_PRESENT, UNKNOWN), UNKNOWN, UNKNOWN);
        }

        @Test
        void anUnknownContributionDoesNotDisturbARealTotal() {
            // UNKNOWN is a positive int, so a missed early return would make it the strongest
            // resistance, and an immunity at that.
            assertBothPathsGive(new Resist0Combiner(), List.of(2, UNKNOWN), List.of(-1, UNKNOWN),
                    2, -1);
            assertBothPathsGive(new Resist0Combiner(), List.of(0, UNKNOWN), List.of(0, UNKNOWN),
                    0, 0);
        }

        @Test
        void aRealValueReplacesAnUnknownPair() {
            // Zero is a real value too: C sends it down the same branch as a negative.
            assertBothPathsGive(new Resist0Combiner(), List.of(UNKNOWN, 2), List.of(UNKNOWN, -1),
                    2, -1);
            assertBothPathsGive(new Resist0Combiner(), List.of(UNKNOWN, 0), List.of(NOT_PRESENT, 0),
                    0, 0);
        }

        @Test
        void replacingASentinelClearsBothHalves() {
            // C resets the half the new value does not touch. Left as a sentinel there, the third
            // contribution would replace the pair again and the second would be lost.
            assertBothPathsGive(new Resist0Combiner(), List.of(UNKNOWN, 2, -1),
                    List.of(UNKNOWN, -1, 2), RES_VUL, RES_VUL);
            assertBothPathsGive(new Resist0Combiner(), List.of(NOT_PRESENT, 2, -1),
                    List.of(NOT_PRESENT, -1, 2), RES_VUL, RES_VUL);
        }

        @Test
        void aResVulContributionSuppliesWhicheverHalfIsMissing() {
            // It means a resistance and a vulnerability together, so it adds the half that a lone
            // resistance, a lone vulnerability or a zero is without, and both to a sentinel.
            assertBothPathsGive(new Resist0Combiner(), List.of(2, RES_VUL), List.of(-1, RES_VUL),
                    RES_VUL, RES_VUL);
            assertBothPathsGive(new Resist0Combiner(), List.of(0, RES_VUL), List.of(RES_VUL, 0),
                    RES_VUL, RES_VUL);
            assertBothPathsGive(new Resist0Combiner(), List.of(UNKNOWN, RES_VUL),
                    List.of(NOT_PRESENT, RES_VUL), RES_VUL, RES_VUL);
        }

        @Test
        void immunityOutranksTheResVulSentinelInEitherOrder() {
            // The sentinel is a larger int than any level, but C takes it as 1 and -1, so an
            // immunity stands against it.
            assertBothPathsGive(new Resist0Combiner(), List.of(RES_VUL, 3), List.of(3, RES_VUL),
                    3, 3);
        }

        @Test
        void everyLevelBelowThreeCollapsesAndEveryLevelAboveItStands() {
            // C tests accum < 3: 1 is the weakest resistance it cancels, and nothing from 3 up is.
            assertBothPathsGive(new Resist0Combiner(), List.of(1, -1), List.of(4, -1), RES_VUL, 4);
        }

        @Test
        void aCloneCarriesTheVulnerabilitySeenSoFar() {
            // The vulnerability is held outside accum, so a copy of accum alone would report the
            // later resistance as if nothing opposed it.
            Resist0Combiner combiner = new Resist0Combiner();
            combiner.init(-1, -1);
            Combiner copy = combiner.clone();
            copy.accum(2, 2);

            assertEquals(RES_VUL, copy.finish().getAccum());
            assertEquals(RES_VUL, copy.finish().getAccumAux());
            assertEquals(-1, combiner.finish().getAccum());
            assertEquals(-1, combiner.finish().getAccumAux());
        }

        @Test
        void finishingALoneVulnerabilityTwiceGivesTheSameAnswer() {
            // Resolved in place, as C does it, the reported -1 would be taken for a resistance on
            // the second call and come back as RES_VUL.
            Resist0Combiner combiner = new Resist0Combiner();
            combiner.init(-1, -1);
            combiner.finish();

            UIEntryCombinerState second = combiner.finish();

            assertEquals(-1, second.getAccum());
            assertEquals(-1, second.getAccumAux());
        }

        @Test
        void finishClearsTheNegativeAccumulatorItUsedAsScratchSpace() {
            Resist0Combiner combiner = new Resist0Combiner();
            combiner.init(-1, -1);

            UIEntryCombinerState finished = combiner.finish();

            assertEquals(0, finished.getNegAccum());
            assertEquals(0, finished.getNegAccumAux());
        }
    }
}
