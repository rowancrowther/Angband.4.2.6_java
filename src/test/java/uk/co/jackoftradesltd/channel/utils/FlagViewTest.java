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

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link FlagView}, the read-only face of a flag set, added on 260818.
 *
 * <p>The interface exists to restore something C has and Java does not. The functions in
 * {@code z-bitflag.c} take an array they only read as {@code const bitflag *}, so the compiler
 * stops them writing to it. A Java method handed a {@link Flag} can do as it likes
 * whatever the author intended; declaring the parameter as a {@code FlagView} is what puts the
 * guarantee back.
 *
 * <p><b>The guarantee is only as good as the interface's method list, so that list is what is
 * tested here.</b> Adding a single mutator to {@code FlagView} would silently void every
 * read-only promise in the port — the callers would still compile, the types would still read as
 * before, and nothing else in the suite would notice. {@link #theInterfaceExposesNoMutators}
 * therefore lists the nine methods the interface is allowed to have, by full signature, and the one
 * interface it may extend. It fails on anything else, whether added, removed or overloaded.
 *
 * <p>The behavioural tests are deliberately thin: {@link Flag} is the only implementation and
 * {@link FlagTest} covers what these methods do. What is checked here is that they are all
 * reachable through the interface, which is the part a test written against {@code Flag} cannot
 * show.
 *
 * <p>Class FlagViewTest coded on 260818, commented in full on 261228, updated on 261228 to compare
 * full signatures and to follow the removal of {@code next}.
 *
 * @author Rowan Crowther
 */
class FlagViewTest {

    /**
     * Every method {@link FlagView} is allowed to declare, as {@link #signatureOf} writes it. The
     * flag type {@code E} shows as {@code Enum}, which is what it compiles to.
     *
     * <p>Read-only, every one. A method on the interface that is not in this list, even an overload
     * of one that is, is the failure this list exists to cause.
     *
     * <p>Field PERMITTED coded on 260818, commented in full on 261228, updated on 261228 from names
     * to full signatures.
     */
    private static final Set<String> PERMITTED = Set.of(
            "boolean has(Enum)",
            "int count()",
            "boolean isEmpty()",
            "boolean isFull()",
            "boolean isInter(FlagView)",
            "boolean isSubset(FlagView)",
            "boolean isEqual(FlagView)",
            "boolean test(List)",
            "boolean testAll(List)");

    /**
     * Writes a method as its return type, name and parameter types, such as
     * {@code boolean has(Enum)}.
     *
     * <p>Function signatureOf coded on 261228, commented in full on 261228.
     *
     * @param method the method to describe
     * @return the signature, with short type names
     */
    private static String signatureOf(Method method) {
        String parameters = Arrays.stream(method.getParameterTypes())
                .map(Class::getSimpleName)
                .collect(Collectors.joining(", "));
        return method.getReturnType().getSimpleName() + " " + method.getName() + "(" + parameters + ")";
    }

    /**
     * Builds a populated flag set.
     *
     * @param members the flags to switch on
     * @return a new set holding exactly those flags
     */
    private static Flag<TestFlag> flagsOf(TestFlag... members) {
        Flag<TestFlag> result = new Flag<>(TestFlag.class);
        result.set(members);
        return result;
    }

    /**
     * The interface must not grow a way to change the set, either by declaring a method or by
     * inheriting one from a wider parent such as {@code Collection}.
     *
     * <p>Function theInterfaceExposesNoMutators coded on 260818, commented in full on 261228,
     * updated on 261228 to compare full signatures and the parent interface.
     */
    @Test
    void theInterfaceExposesNoMutators() {
        Set<String> declared = Arrays.stream(FlagView.class.getDeclaredMethods())
                .map(FlagViewTest::signatureOf)
                .collect(Collectors.toCollection(TreeSet::new));

        assertEquals(new TreeSet<>(PERMITTED), declared,
                "FlagView's method list has changed; a mutator here would void the read-only "
                        + "guarantee every FlagView-typed parameter in the port relies on");
        assertEquals(List.of(Iterable.class), List.of(FlagView.class.getInterfaces()),
                "FlagView's parent has changed; a wider one could bring in inherited mutators");
    }

    @Test
    void aViewIsIterableSoAnEnhancedForLoopWorks() {
        FlagView<TestFlag> view = flagsOf(TestFlag.ALPHA, TestFlag.GAMMA);

        List<TestFlag> seen = new java.util.ArrayList<>();
        for (TestFlag flag : view) {
            seen.add(flag);
        }

        assertEquals(List.of(TestFlag.ALPHA, TestFlag.GAMMA), seen);
    }

    @Test
    void theQueriesAreAllReachableThroughTheInterface() {
        FlagView<TestFlag> view = flagsOf(TestFlag.ALPHA, TestFlag.BETA);

        assertTrue(view.has(TestFlag.ALPHA));
        assertFalse(view.has(TestFlag.GAMMA));
        assertEquals(2, view.count());
        assertFalse(view.isEmpty());
        assertFalse(view.isFull());
        assertTrue(view.test(List.of(TestFlag.GAMMA, TestFlag.ALPHA)));
        assertFalse(view.testAll(List.of(TestFlag.GAMMA, TestFlag.ALPHA)));
        assertTrue(view.testAll(List.of(TestFlag.ALPHA, TestFlag.BETA)));
    }

    @Test
    void theComparisonsTakeAndAcceptAnotherView() {
        FlagView<TestFlag> view = flagsOf(TestFlag.ALPHA, TestFlag.BETA);
        FlagView<TestFlag> smaller = flagsOf(TestFlag.ALPHA);

        assertTrue(view.isInter(smaller));
        assertTrue(view.isSubset(smaller));
        assertFalse(smaller.isSubset(view));
        assertTrue(view.isEqual(flagsOf(TestFlag.ALPHA, TestFlag.BETA)));
    }

    @Test
    void anEmptyViewReportsItself() {
        FlagView<TestFlag> view = new Flag<>(TestFlag.class);

        assertTrue(view.isEmpty());
        assertEquals(0, view.count());
    }

    @Test
    void aFullViewReportsItself() {
        FlagView<TestFlag> view = flagsOf(TestFlag.values());

        assertTrue(view.isFull());
    }

    /**
     * A view reflects later changes to the set behind it, and is not a frozen value.
     *
     * <p>Worth pinning because the two are easy to conflate. A {@code FlagView} withholds mutation
     * from whoever holds the view; it says nothing about whoever holds the underlying
     * {@link Flag}. Callers that need a value which cannot change need a copy, which is why
     * {@link uk.co.jackoftradesltd.middle.player.PlayerUpkeep#getRedrawFlags} still takes one.
     */
    @Test
    void aViewTracksTheSetBehindItRatherThanFreezingIt() {
        Flag<TestFlag> backing = flagsOf(TestFlag.ALPHA);
        FlagView<TestFlag> view = backing;

        backing.on(TestFlag.BETA);

        assertTrue(view.has(TestFlag.BETA));
        assertEquals(2, view.count());
    }

    /**
     * Every pairing of three flags through the interface, with the expected answers worked out by
     * the bit arithmetic of {@code z-bitflag.c}: {@code a} stands for {@code flags1} and {@code b}
     * for {@code flags2}. The pairings take in the empty set on either side and the empty list.
     *
     * <p>{@code isFull} is left out, since C's answer depends on padding bits this port does not
     * have.
     *
     * <p>Function theQueriesAgreeWithTheBitArithmeticOfC coded on 261228, commented in full on
     * 261228.
     */
    @Test
    void theQueriesAgreeWithTheBitArithmeticOfC() {
        TestFlag[] all = TestFlag.values();
        for (int a = 0; a < 1 << all.length; a++) {
            FlagView<TestFlag> view = flagsOfMask(a);

            for (TestFlag flag : all) {
                assertEquals((a & 1 << flag.ordinal()) != 0, view.has(flag), a + " has " + flag);
            }
            assertEquals(Integer.bitCount(a), view.count(), "count of " + a);
            assertEquals(a == 0, view.isEmpty(), "isEmpty of " + a);

            for (int b = 0; b < 1 << all.length; b++) {
                Flag<TestFlag> other = flagsOfMask(b);
                List<TestFlag> list = other.toList();
                String pair = a + " against " + b;

                assertEquals((a & b) != 0, view.isInter(other), "isInter " + pair);
                assertEquals((~a & b) == 0, view.isSubset(other), "isSubset " + pair);
                assertEquals(a == b, view.isEqual(other), "isEqual " + pair);
                assertEquals((a & b) != 0, view.test(list), "test " + pair);
                assertEquals((a & b) == b, view.testAll(list), "testAll " + pair);
            }
        }
    }

    /**
     * Builds a flag set from a bit mask, bit 0 being the first constant.
     *
     * <p>Function flagsOfMask coded on 261228, commented in full on 261228.
     *
     * @param mask the bits to switch on
     * @return a new set holding the flags whose bits are set
     */
    private static Flag<TestFlag> flagsOfMask(int mask) {
        Flag<TestFlag> result = new Flag<>(TestFlag.class);
        for (TestFlag flag : TestFlag.values()) {
            if ((mask & 1 << flag.ordinal()) != 0) {
                result.on(flag);
            }
        }
        return result;
    }

    /**
     * A flag domain for the tests; nothing depends on the names, only on there being several.
     */
    private enum TestFlag {
        ALPHA, BETA, GAMMA
    }
}
