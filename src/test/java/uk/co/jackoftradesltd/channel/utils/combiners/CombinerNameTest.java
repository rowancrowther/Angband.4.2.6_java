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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.utils.Combiner;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link CombinerName}, the port of the C original's name-indexed
 * {@code combiners[]} table ({@code ui-entry-combiner.c}) and the
 * {@code ui_entry_combiner_lookup}/{@code ui_entry_combiner_get_funcs} pair that
 * indexes it ({@code ui-entry-combiner.h}).
 *
 * <p>Two behaviours belong to this enum rather than to the individual
 * {@link Combiner} strategies (already covered by {@code CombinerTest}). One is the
 * lookup by name, which must accept the names in C's table and no others. The other
 * is the prototype-and-clone wiring: {@link CombinerName#init(int, int)} must resolve
 * each constant to the right strategy, hand back an independent instance rather
 * than a shared one, and refuse to do either for {@link CombinerName#NONE} - the
 * Java stand-in for a C {@code combiner_index} of zero, which the C original
 * never passes to a combining function at all ({@code ui-entry.c} has an
 * {@code assert(0)} for it). The expected seeded values below come
 * from the C {@code *_init}/{@code *_finish} pairs in {@code ui-entry-combiner.c}
 * ({@code simple_combine_init}, {@code logical_combine_init},
 * {@code logical_or_with_cancel_combine_init}/{@code _finish},
 * {@code resist_0_combine_init}/{@code _finish}), not from the Java
 * implementations.
 *
 * <p>Class CombinerNameTest coded before 261229, updated on 261229 for the name
 * lookups, the shared prototype and a stronger leak check, and moved from
 * {@code frontend.screen.enums} to the package of the enum it tests.
 *
 * @author Rowan Crowther
 */
class CombinerNameTest {

    /**
     * The names in C's {@code combiners[]} table ({@code ui-entry-combiner.c}), in its
     * order, copied from the C source.
     */
    private static final List<String> C_NAMES = List.of("ADD", "BITWISE_OR", "FIRST",
            "LARGEST", "LAST", "LOGICAL_OR", "LOGICAL_OR_WITH_CANCEL", "RESIST_0", "SMALLEST");

    /**
     * The constants are the data files' {@code combine:} names, so a renamed, missing or
     * extra one would change which files load.
     */
    @Test
    void theConstantsAreCsNamesInCsOrderAfterTheJavaOnlyNone() {
        List<String> names = Arrays.stream(CombinerName.values()).map(CombinerName::name).toList();

        assertEquals("NONE", names.getFirst());
        assertEquals(C_NAMES, names.subList(1, names.size()));
    }

    /**
     * C's {@code ui_entry_combiner_lookup} compares with {@code strcmp} and returns zero
     * for a name with no row.
     *
     * <p>Class Lookup coded on 261229, commented in full on 261229.
     */
    @Nested
    class Lookup {

        @Test
        void bothLookupsFindEveryNameInCsTable() {
            for (String name : C_NAMES) {
                assertEquals(name, CombinerName.lookupStrict(name).name());
                assertEquals(name, CombinerName.lookupStrictNoSentinel(name).name());
            }
        }

        /** Wrong case, a prefix of a real name, stray blanks, an unknown name and nothing. */
        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"add", "Add", "LOGICAL", "LOGICAL_OR_", " ADD", "ADD ", "BOGUS", ""})
        void neitherLookupFindsAnythingElse(String name) {
            assertNull(CombinerName.lookupStrict(name));
            assertNull(CombinerName.lookupStrictNoSentinel(name));
        }

        @Test
        void onlyTheNoSentinelLookupRefusesNoneAsCDoes() {
            // C's table has no NONE row, so its lookup returns zero for the name.
            assertSame(CombinerName.NONE, CombinerName.lookupStrict("NONE"));
            assertNull(CombinerName.lookupStrictNoSentinel("NONE"));
        }
    }

    @Nested
    class NoneHasNoPrototype {

        @Test
        void initThrowsRatherThanSilentlyFoldingNothing() {
            // Mirrors the C original's precondition: a combiner_index of zero is
            // never handed to a combining function (ui-entry.c asserts on
            // it). The port enforces the same "must not happen" contract with a
            // NullPointerException instead of an assert.
            assertThrows(NullPointerException.class, () -> CombinerName.NONE.init(0, 0));
        }

        @Test
        void getCombinerGivesNull() {
            // ui_entry_combiner_get_funcs returns nonzero for an index of zero and
            // hands back no functions.
            assertNull(CombinerName.NONE.getCombiner());
        }
    }

    /**
     * Each real constant resolves to the C table row of the same name and seeds
     * a fresh instance of the matching {@link Combiner} implementation with a
     * single ordinary (non-sentinel, non-negative) contribution.
     */
    @Nested
    class InitResolvesAndSeedsTheRightStrategy {

        @Test
        void add() {
            assertSeeds(CombinerName.ADD, AddCombiner.class, 5, 7, 5, 7);
        }

        @Test
        void bitwiseOr() {
            assertSeeds(CombinerName.BITWISE_OR, BitwiseOrCombiner.class, 5, 7, 5, 7);
        }

        @Test
        void first() {
            assertSeeds(CombinerName.FIRST, FirstCombiner.class, 5, 7, 5, 7);
        }

        @Test
        void largest() {
            assertSeeds(CombinerName.LARGEST, LargestCombiner.class, 5, 7, 5, 7);
        }

        @Test
        void last() {
            assertSeeds(CombinerName.LAST, LastCombiner.class, 5, 7, 5, 7);
        }

        @Test
        void smallest() {
            assertSeeds(CombinerName.SMALLEST, SmallestCombiner.class, 5, 7, 5, 7);
        }

        @Test
        void logicalOrNormalisesANonZeroFirstContributionToOne() {
            // logical_combine_init: accum = (v != 0), independently for the aux
            // channel - a positive value collapses to 1, not the value itself.
            assertSeeds(CombinerName.LOGICAL_OR, LogicalOrCombiner.class, 5, 7, 1, 1);
        }

        @Test
        void logicalOrWithCancelAlsoNormalisesAPositiveFirstContributionToOne() {
            assertSeeds(CombinerName.LOGICAL_OR_WITH_CANCEL,
                    LogicalOrWithCancelCombiner.class, 5, 7, 1, 1);
        }

        @Test
        void logicalOrWithCancelEncodesANegativeFirstContributionAsMinusOne() {
            // logical_or_with_cancel_combine_init/_finish: a negative v sets the
            // "negative seen" bit, which finish() maps straight to -1.
            assertSeeds(CombinerName.LOGICAL_OR_WITH_CANCEL,
                    LogicalOrWithCancelCombiner.class, -3, 0, -1, 0);
        }

        @Test
        void resist0PassesAPositiveFirstContributionThroughUnchanged() {
            // resist_0_combine_init/_finish: a v > 0 is recorded as the positive
            // accumulator with no negative to reconcile against, so finish()
            // leaves it exactly as init() set it.
            assertSeeds(CombinerName.RESIST_0, Resist0Combiner.class, 5, 7, 5, 7);
        }

        @Test
        void resist0EncodesANegativeFirstContributionAsMinusOne() {
            // A v < 0 with no offsetting positive resolves the same way plain
            // vulnerability does elsewhere in the family: -1.
            assertSeeds(CombinerName.RESIST_0, Resist0Combiner.class, -3, 0, -1, 0);
        }

        private void assertSeeds(CombinerName name, Class<? extends Combiner> expectedType,
                                 int v, int a, int expectedAccum, int expectedAccumAux) {
            Combiner combiner = name.init(v, a);

            assertInstanceOf(expectedType, combiner);
            var finished = combiner.finish();
            assertEquals(expectedAccum, finished.getAccum(), name + " accum");
            assertEquals(expectedAccumAux, finished.getAccumAux(), name + " accumAux");
        }
    }

    /**
     * C's table gives each name its own set of functions, so two contributions fold to the
     * figures that name's row produces. The expected values come from the {@code *_accum} and
     * {@code *_finish} functions in {@code ui-entry-combiner.c}.
     *
     * <p>Class EachNameFoldsAsItsCRowDoes coded on 261229, commented in full on 261229.
     */
    @Nested
    class EachNameFoldsAsItsCRowDoes {

        /** Contributions (5, 2) then (3, 6): the two channels are folded separately. */
        @ParameterizedTest
        @CsvSource({
                "ADD, 8, 8",
                "BITWISE_OR, 7, 6",
                "FIRST, 5, 2",
                "LARGEST, 5, 6",
                "LAST, 3, 6",
                "LOGICAL_OR, 1, 1",
                "LOGICAL_OR_WITH_CANCEL, 1, 1",
                "RESIST_0, 5, 6",
                "SMALLEST, 3, 2"})
        void twoPositiveContributions(CombinerName name, int accum, int accumAux) {
            assertFolds(name, 5, 2, 3, 6, accum, accumAux);
        }

        /**
         * Contributions of 2 then -1 on both channels, which separates the rows that agree on
         * positive values. {@code RESIST_0} reports a resistance below immunity met by a
         * vulnerability as {@code UI_ENTRY_RESIST0_RES_VUL}.
         */
        @ParameterizedTest
        @CsvSource({
                "ADD, 1",
                "BITWISE_OR, -1",
                "FIRST, 2",
                "LARGEST, 2",
                "LAST, -1",
                "LOGICAL_OR, 1",
                "LOGICAL_OR_WITH_CANCEL, -1",
                "RESIST_0, 2147483645",
                "SMALLEST, -1"})
        void aPositiveThenANegativeContribution(CombinerName name, int expected) {
            assertFolds(name, 2, 2, -1, -1, expected, expected);
        }

        private void assertFolds(CombinerName name, int v1, int a1, int v2, int a2,
                                 int accum, int accumAux) {
            Combiner combiner = name.init(v1, a1);
            combiner.accum(v2, a2);
            var finished = combiner.finish();

            assertEquals(accum, finished.getAccum(), name + " accum");
            assertEquals(accumAux, finished.getAccumAux(), name + " accumAux");
        }
    }

    @Nested
    class EachCallIsIndependent {

        @ParameterizedTest
        @EnumSource(value = CombinerName.class, names = "NONE", mode = EnumSource.Mode.EXCLUDE)
        void initHandsBackADistinctInstanceEveryTime(CombinerName name) {
            // The whole point of cloning the prototype: two UI entries bound to
            // the same combiner name must not share fold state.
            Combiner first = name.init(1, 1);
            Combiner second = name.init(1, 1);

            assertNotSame(first, second);
        }

        @ParameterizedTest
        @EnumSource(value = CombinerName.class, names = "NONE", mode = EnumSource.Mode.EXCLUDE)
        void startingASecondFoldDoesNotDisturbTheFirst(CombinerName name) {
            Combiner first = name.init(1, 1);
            Combiner second = name.init(0, 0);

            // A lone contribution of 1 finishes as 1 and a lone 0 as 0 in every C row,
            // so if the two shared state the first would read 0 here.
            assertChannels(1, first, name);
            assertChannels(0, second, name);
        }

        @ParameterizedTest
        @EnumSource(value = CombinerName.class, names = "NONE", mode = EnumSource.Mode.EXCLUDE)
        void theSharedPrototypeIsNeverTheOneFolded(CombinerName name) {
            Combiner prototype = name.getCombiner();
            Combiner fold = name.init(1, 1);

            assertSame(prototype, name.getCombiner(), "one prototype for every caller");
            assertNotSame(prototype, fold);
            assertSame(prototype.getClass(), fold.getClass());
        }

        private void assertChannels(int expected, Combiner combiner, CombinerName name) {
            var finished = combiner.finish();
            assertEquals(expected, finished.getAccum(), name + " accum");
            assertEquals(expected, finished.getAccumAux(), name + " accumAux");
        }
    }
}
