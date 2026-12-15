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

package uk.co.jackoftradesltd.channel.enums;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ElementEnum#lookup(String)}, which stands in for the {@code streq} search of
 * {@code element_names} in {@code grab_element_flag} ({@code obj-init.c}).
 *
 * <p>The expected values are worked out from the C, not from the Java. {@code element_names} is the
 * 25 names of {@code list-elements.h}, in that order, from {@code ACID} to {@code ARROW}, with no
 * {@code NONE} and no {@code MAX}; the loop runs {@code i < ELEM_MAX} and compares with
 * {@code streq}, so in C a name matches only if every byte is identical. Nothing is trimmed or
 * partially matched, here or in C. The one difference in kind is case: since 2026-12-09 every enum
 * {@code lookup(String)} folds case (accepted deviation, {@code docs/Accepted_Deviations.md}), so the
 * Java search finds {@code "fire"} and {@code "ELEM_fire"} where C finds nothing.
 *
 * <p>The Java search matches the constant's whole name, {@code ELEM_} included, and puts the
 * prefix on a name that lacks it, so the bare C name and the whole constant name find the same
 * element. The Java-only placeholders {@code ELEM_NONE} and {@code ELEM_MAX} are an accepted
 * divergence: C finds nothing for {@code "NONE"} and {@code "MAX"}, lookup finds the
 * placeholder (with or without the prefix) and the caller refuses it.
 *
 * <p>Class ElementEnumLookupTest coded before 261105, commented in full on 261105 (moved from the
 * bare-name form to the whole-constant-name form on 261105).
 *
 * @author Rowan Crowther
 */
class ElementEnumLookupTest {

    /**
     * Constant name for each of the 25 names in {@code list-elements.h}, found by that same text.
     *
     * <p>Method everyRealElementIsFoundByItsConstantName coded before 261105, commented in full on
     * 261105.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") gives \"{0}\"")
    @CsvSource({
            "ELEM_ACID", "ELEM_ELEC", "ELEM_FIRE", "ELEM_COLD",
            "ELEM_POIS", "ELEM_LIGHT", "ELEM_DARK", "ELEM_SOUND",
            "ELEM_SHARD", "ELEM_NEXUS", "ELEM_NETHER", "ELEM_CHAOS",
            "ELEM_DISEN", "ELEM_WATER", "ELEM_ICE", "ELEM_GRAVITY",
            "ELEM_INERTIA", "ELEM_FORCE", "ELEM_TIME", "ELEM_PLASMA",
            "ELEM_METEOR", "ELEM_MISSILE", "ELEM_MANA",
            "ELEM_HOLY_ORB", "ELEM_ARROW"
    })
    void everyRealElementIsFoundByItsConstantName(String name) {
        assertSame(ElementEnum.valueOf(name), ElementEnum.lookup(name));
    }

    /**
     * The one name with an underscore of its own is found whole.
     *
     * <p>Method holyOrbKeepsItsOwnUnderscore coded before 261105, commented in full on 261105.
     */
    @Test
    void holyOrbKeepsItsOwnUnderscore() {
        assertSame(ElementEnum.ELEM_HOLY_ORB, ElementEnum.lookup("ELEM_HOLY_ORB"));
        assertNull(ElementEnum.lookup("ELEM_ORB"));
        assertNull(ElementEnum.lookup("ELEM_HOLY"));
    }

    /**
     * The accepted divergence: names C's list lacks resolve to the placeholders.
     *
     * <p>Method placeholdersAreFoundWhereCFindsNothing coded before 261105, commented in full on
     * 261105.
     */
    @Test
    void placeholdersAreFoundWhereCFindsNothing() {
        assertSame(ElementEnum.ELEM_NONE, ElementEnum.lookup("ELEM_NONE"));
        assertSame(ElementEnum.ELEM_MAX, ElementEnum.lookup("ELEM_MAX"));
    }

    /**
     * C's {@code streq} is case-sensitive, so every one of these finds nothing in C. Here the name is
     * upper-cased before the prefix test and the search, so each finds its constant, the prefix
     * included ({@code "elem_fire"} counts as prefixed). This is the accepted deviation of 2026-12-09
     * "Every enum's {@code lookup(String)} ignores case and takes the constant's prefix as optional"
     * in {@code docs/Accepted_Deviations.md}, the expected values being the constant each name
     * spells in any case.
     *
     * <p>Method caseIsFoldedBeforeTheSearch coded before 261105, commented in full on 261105,
     * rewritten from "case must match exactly" on 261215 once the lookup folded case.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") gives {1}")
    @CsvSource({"elem_fire, ELEM_FIRE", "Elem_Fire, ELEM_FIRE", "ELEM_fire, ELEM_FIRE",
            "ELEM_Fire, ELEM_FIRE", "ELEM_fIRE, ELEM_FIRE", "ELEM_acid, ELEM_ACID",
            "ELEM_holy_orb, ELEM_HOLY_ORB", "ELEM_Holy_Orb, ELEM_HOLY_ORB", "ELEM_none, ELEM_NONE",
            "ELEM_max, ELEM_MAX"})
    void caseIsFoldedBeforeTheSearch(String name, ElementEnum expected) {
        assertSame(expected, ElementEnum.lookup(name));
    }

    /**
     * A name without the prefix finds the element it would find with it, as C's bare name does,
     * and the placeholders likewise.
     *
     * <p>Method aNameWithoutThePrefixFindsTheSameConstant coded on 261114.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") gives {1}")
    @CsvSource({"ACID, ELEM_ACID", "FIRE, ELEM_FIRE", "HOLY_ORB, ELEM_HOLY_ORB", "ARROW, ELEM_ARROW",
            "NONE, ELEM_NONE", "MAX, ELEM_MAX"})
    void aNameWithoutThePrefixFindsTheSameConstant(String name, ElementEnum expected) {
        assertSame(expected, ElementEnum.lookup(name));
    }

    /**
     * The bare form is held to the same {@code streq} standard as the whole name, apart from case:
     * spacing and partial names all fail.
     *
     * <p>Method aBareNameIsStillMatchedExactly coded on 261115, rewritten on 261215 to drop the
     * wrong-case names, which the lookup now folds (see {@link #aBareNameFoldsCase}).
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") finds nothing")
    @ValueSource(strings = {" FIRE", "FIRE ", "\tFIRE",
            "FIR", "FIREX", "FIRE_", "_FIRE", "HOLY", "ORB", "HOLY ORB", "ACID|ELEC", "ACID ELEC",
            "ELEM", "elem_", "PROJ_FIRE", "RES_FIRE", "IGNORE_FIRE"})
    void aBareNameIsStillMatchedExactly(String name) {
        assertNull(ElementEnum.lookup(name));
    }

    /**
     * A bare name in lower or mixed case finds its constant, which C's {@code streq} would not.
     * The accepted deviation of 2026-12-09, as in {@link #caseIsFoldedBeforeTheSearch}.
     *
     * <p>Method aBareNameFoldsCase coded on 261215, commented in full on 261215.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") gives {1}")
    @CsvSource({"fire, ELEM_FIRE", "Fire, ELEM_FIRE", "fIRE, ELEM_FIRE", "holy_orb, ELEM_HOLY_ORB",
            "Holy_Orb, ELEM_HOLY_ORB", "none, ELEM_NONE", "max, ELEM_MAX"})
    void aBareNameFoldsCase(String name, ElementEnum expected) {
        assertSame(expected, ElementEnum.lookup(name));
    }

    /**
     * No trimming, suffixes or partial names: {@code streq} wants every byte. The bare C name is
     * not in this list, because the Java search supplies a missing {@code ELEM_} prefix.
     *
     * <p>Method anythingButTheWholeNameFindsNothing coded before 261105, commented in full on 261105.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") finds nothing")
    @ValueSource(strings = {" ELEM_FIRE", "ELEM_FIRE ", " ELEM_FIRE ",
            "\tELEM_FIRE", "ELEM_FIRE\n", "ELEM_FIR", "ELEM_FIREX", "ELEM_FIRE_", "ELEM__FIRE",
            "ELEM_ELEM_FIRE", "ELEM_", "ELEM", "PROJ_FIRE", "RES_FIRE", "ELEM_LIGHTS", "ELEM_LIGH",
            "ELEM_ACID|ELEM_ELEC", "ELEM_ACID ELEM_ELEC", "ELEM_HOLY_ORB ", "ELEM_HOLY ORB",
            "ELEM_HOLY-ORB"})
    void anythingButTheWholeNameFindsNothing(String name) {
        assertNull(ElementEnum.lookup(name));
    }

    /**
     * Empty text is no element name. A null name also finds nothing and does not throw.
     *
     * <p>Method emptyAndNullFindNothing coded before 261105, commented in full on 261105.
     */
    @ParameterizedTest(name = "[{index}] lookup({0}) finds nothing")
    @NullAndEmptySource
    void emptyAndNullFindNothing(String name) {
        assertNull(ElementEnum.lookup(name));
    }

    /**
     * Words that are valid in other lists the elements are locked to, with and without the prefix.
     *
     * <p>Method unrelatedWordsFindNothing coded before 261105, commented in full on 261105.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") finds nothing")
    @ValueSource(strings = {"DEFAULT", "IGNORE", "HATES", "BASE", "HIGH", "SPELL", "MIXED",
            "ELEM_DEFAULT", "ELEM_IGNORE", "ELEM_HATES", "ELEM_BASE", "ELEM_HIGH", "ELEM_SPELL",
            "ELEM_MIXED"})
    void unrelatedWordsFindNothing(String name) {
        assertNull(ElementEnum.lookup(name));
    }

    /**
     * Cross-check against the C list: every constant is found by its own name, 25 of them are real
     * elements, and the enum holds those 25 plus the two placeholders.
     *
     * <p>Method exactlyTwentyFiveRealNamesAreFoundAndEachRoundTrips coded before 261105, commented in
     * full on 261105.
     */
    @Test
    void exactlyTwentyFiveRealNamesAreFoundAndEachRoundTrips() {
        int found = 0;
        for (ElementEnum e : ElementEnum.values()) {
            assertSame(e, ElementEnum.lookup(e.name()));
            if (e != ElementEnum.ELEM_NONE && e != ElementEnum.ELEM_MAX) found++;
        }
        assertEquals(25, found);
        assertEquals(27, ElementEnum.values().length);
    }
}
