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

package uk.co.jackoftradesltd.middle.effect;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.middle.enums.EffectBaseType;

import java.util.Arrays;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link Expression#copy()}, {@link Expression#equals(Object)} and {@link Expression#hashCode()}
 * on the shapes C's unit test {@code tests/z-expression/expression.c} exercises.
 *
 * <p>C's {@code test_alloc} copies an expression with {@code expression_copy} and passes it to
 * {@code expression_test_copy}, which wants the copy equal in value and a different object. The
 * operation strings below are the ones its {@code test_parse_success} feeds
 * {@code expression_add_operations_string}: a single operator and operand, negation alone and
 * repeated, several operands, the empty identity string, negative operands, and a chain with a
 * trailing blank. The Java class stores each as text, so what is checked is that the text survives a
 * copy untouched. {@code EffectAccessorsTest} and {@code EffectValueEqualityTest} already cover the
 * basic copy, null fields and field-by-field equality; this class does not repeat them.
 *
 * <p>Class ExpressionTest coded on 261209, commented in full on 261209.
 *
 * @author Rowan Crowther
 */
class ExpressionTest {

    /**
     * Operation strings taken from {@code test_parse_success} in {@code tests/z-expression/expression.c}.
     * The empty string is C's identity expression; {@code "* 4 / 3 "} carries a trailing blank.
     */
    private static final String[] C_TEST_CHAINS = {
            "+ 1", "- 1", "* 1", "/ 1", "n", "n n", "n + 1", "+ 1 n", "+ 1 2 3", "",
            "+ -1", "- -1", "+ 1 -1", "+ -1 1", "* 4 / 3 ", "- 1 / 5 + 3"
    };

    /**
     * The chains above as a stream of arguments, for the parameterized tests.
     */
    static Stream<String> cTestChains() {
        return Arrays.stream(C_TEST_CHAINS);
    }

    @Nested
    @DisplayName("copy")
    class Copy {

        /**
         * C's {@code test_alloc}: the copy equals its source and is a different object. Run for every
         * operation string the C test parses, since each gives a different operations array in C.
         */
        @ParameterizedTest(name = "chain \"{0}\"")
        @MethodSource("uk.co.jackoftradesltd.middle.effect.ExpressionTest#cTestChains")
        @DisplayName("a copy of each C test chain is a different object equal to its source")
        void copyOfEachChain(String chain) {
            Expression original = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, chain);

            Expression duplicate = original.copy();

            assertAll(
                    () -> assertNotSame(original, duplicate),
                    () -> assertEquals(original, duplicate),
                    () -> assertEquals(new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, chain), duplicate));
        }

        /**
         * C's copy shares the {@code base_value} pointer, so whichever of the seven base functions (or
         * {@code NULL}) the source held, the copy holds the same. Here that is every constant, the two
         * sentinels included: {@code EFB_NONE} stands for the {@code NULL} pointer.
         */
        @ParameterizedTest(name = "base {0}")
        @EnumSource(EffectBaseType.class)
        @DisplayName("a copy keeps every base constant")
        void copyKeepsEveryBase(EffectBaseType base) {
            Expression original = new Expression("S", base, "+ 1");

            Expression duplicate = original.copy();

            assertAll(
                    () -> assertEquals(original, duplicate),
                    () -> assertEquals(original.hashCode(), duplicate.hashCode()),
                    () -> assertNotEquals(new Expression("S", otherThan(base), "+ 1"), duplicate));
        }

        /**
         * The letter is part of what a copy keeps: C holds the name beside the expression in the dice
         * slot, and the copy must stay bound to the same variable.
         */
        @ParameterizedTest(name = "letter {0}")
        @ValueSource(strings = {"B", "D", "M", "S"})
        @DisplayName("a copy keeps each letter the shipped data binds")
        void copyKeepsLetter(String letter) {
            Expression original = new Expression(letter, EffectBaseType.EFB_SPELL_POWER, "* 2");

            assertEquals(new Expression(letter, EffectBaseType.EFB_SPELL_POWER, "* 2"), original.copy());
        }

        /**
         * A copy of a copy is equal to the first source and to the first copy, and each is a separate
         * object, as a chain of {@code expression_copy} calls would give in C.
         */
        @Test
        @DisplayName("a copy of a copy is still equal and still a separate object")
        void copyOfCopy() {
            Expression original = new Expression("D", EffectBaseType.EFB_DUNGEON_LEVEL, "+ 1 2 3");

            Expression first = original.copy();
            Expression second = first.copy();

            assertAll(
                    () -> assertNotSame(first, second),
                    () -> assertNotSame(original, second),
                    () -> assertEquals(original, second),
                    () -> assertEquals(first, second));
        }

        /**
         * C's identity string {@code ""} adds no operations and succeeds (it returns 0), while a
         * {@code NULL} string is refused. The two are different states, and a copy must not turn one
         * into the other.
         */
        @Test
        @DisplayName("a copy keeps an empty chain empty, not null")
        void copyKeepsEmptyChainDistinctFromNull() {
            Expression empty = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "");
            Expression none = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, null);

            assertAll(
                    () -> assertEquals(empty, empty.copy()),
                    () -> assertEquals(none, none.copy()),
                    () -> assertNotEquals(empty.copy(), none.copy()));
        }
    }

    @Nested
    @DisplayName("equals and hashCode")
    class EqualsAndHashCode {

        /**
         * An empty chain is C's identity expression, {@code expression_add_operations_string(e, "")}
         * returning 0; a null chain is C's {@code EXPRESSION_ERR_GENERIC}. They are not the same value.
         */
        @Test
        @DisplayName("an empty chain is not equal to a missing chain, in either direction")
        void emptyIsNotNull() {
            Expression empty = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "");
            Expression none = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, null);

            assertAll(
                    () -> assertNotEquals(empty, none),
                    () -> assertNotEquals(none, empty));
        }

        /**
         * Accepted deviation, pinned: C's {@code strtok} on a single blank skips runs of blanks and
         * ignores a trailing one, so {@code "+ 1"}, {@code "+  1"} and {@code "+ 1 "} parse to one
         * operation each and {@code expression_test_copy} would call their parsed forms equal. Java
         * keeps the text and compares it exactly, so they differ here until the operations are parsed.
         * {@code "* 4 / 3 "} is C's own test string with a trailing blank.
         */
        @Test
        @DisplayName("operation chains are compared as text: extra or trailing blanks make them differ")
        void chainsComparedAsText() {
            assertAll(
                    () -> assertNotEquals(
                            new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "+ 1"),
                            new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "+  1")),
                    () -> assertNotEquals(
                            new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "+ 1"),
                            new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "+ 1 ")),
                    () -> assertNotEquals(
                            new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 4 / 3 "),
                            new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 4 / 3")));
        }

        /**
         * Chains that differ in operator or operand are different expressions, as C's operations
         * array would differ: {@code "+ 1"} and {@code "- 1"} (operator), {@code "+ 1"} and
         * {@code "+ 2"} (operand), {@code "+ 1 2"} and {@code "+ 1"} (count), and {@code "n"} and
         * {@code "n n"} (repeated negation).
         */
        @Test
        @DisplayName("chains that differ in operator, operand or count are not equal")
        void differentChainsAreNotEqual() {
            assertAll(
                    () -> assertNotEquals(chain("+ 1"), chain("- 1")),
                    () -> assertNotEquals(chain("+ 1"), chain("+ 2")),
                    () -> assertNotEquals(chain("+ 1 2"), chain("+ 1")),
                    () -> assertNotEquals(chain("n"), chain("n n")));
        }

        /**
         * C's name match in {@code dice_bind_expression} ignores case ({@code my_stricmp}), but an
         * {@code Expression} only holds the letter and compares it exactly, so {@code "b"} and
         * {@code "B"} are two values here. The case folding belongs to the binding, not to this class.
         */
        @Test
        @DisplayName("the letter is compared exactly: lower case is not upper case")
        void letterIsCaseSensitive() {
            assertNotEquals(
                    new Expression("b", EffectBaseType.EFB_PLAYER_LEVEL, "+ 1"),
                    new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "+ 1"));
        }

        /**
         * {@code expression_test_copy} returns false for a {@code NULL} pointer, and {@code equals}
         * gives false for null, so an expression is equal to neither null nor a different type.
         */
        @Test
        @DisplayName("an expression is not equal to null or to its own operation text")
        void notEqualToNullOrString() {
            Expression e = chain("+ 1");

            assertAll(
                    () -> assertFalse(e.equals(null)),
                    () -> assertFalse(e.equals("+ 1")));
        }

        /**
         * Equal expressions must hash alike, across every operation string the C test uses.
         */
        @Test
        @DisplayName("equal expressions hash alike for every C test chain")
        void equalExpressionsHashAlike() {
            for (String c : C_TEST_CHAINS) {
                assertEquals(chain(c).hashCode(), chain(c).hashCode(), "chain \"" + c + "\"");
            }
        }

        /**
         * Symmetry and transitivity over a source, its copy and its copy's copy.
         */
        @Test
        @DisplayName("equality is symmetric and transitive across copies")
        void symmetricAndTransitive() {
            Expression a = chain("- 1 / 5 + 3");
            Expression b = a.copy();
            Expression c = b.copy();

            assertAll(
                    () -> assertEquals(a, b),
                    () -> assertEquals(b, a),
                    () -> assertEquals(b, c),
                    () -> assertEquals(a, c));
        }
    }

    /**
     * An expression on the player-level base with the given operation text, so a test names only what varies.
     */
    private static Expression chain(String operations) {
        return new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, operations);
    }

    /**
     * A constant that is not {@code base}, for the check that a copy did not drift to another base.
     */
    private static EffectBaseType otherThan(EffectBaseType base) {
        return base == EffectBaseType.EFB_NONE ? EffectBaseType.EFB_MAX : EffectBaseType.EFB_NONE;
    }
}
