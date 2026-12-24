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
 * Unit tests for {@link ElementEnum}'s name lookups: {@link ElementEnum#lookup(String)}, which
 * ignores case and takes the {@code ELEM_} prefix as optional, the {@code NoSentinel} and
 * {@code isFlag} forms built on it, and the two strict forms, which compare as the {@code streq}
 * search of {@code element_names} in {@code grab_element_flag} ({@code obj-init.c}) does.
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
 * bare-name form to the whole-constant-name form on 261105); {@code lookupNoSentinel},
 * {@code isFlagNoSentinel}, {@code isFlag} and the two strict lookups added on 261224.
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

    /**
     * {@link ElementEnum#lookupNoSentinel} finds each of the 25 names in {@code list-elements.h}, and
     * {@link ElementEnum#isFlagNoSentinel} and {@link ElementEnum#isFlag} both say so.
     *
     * <p>Method everyRealElementIsFoundWithTheSentinelsRefused coded on 261224, commented in full on
     * 261224.
     */
    @ParameterizedTest(name = "[{index}] \"{0}\" is a real element")
    @ValueSource(strings = {"ACID", "ELEC", "FIRE", "COLD", "POIS", "LIGHT", "DARK", "SOUND", "SHARD",
            "NEXUS", "NETHER", "CHAOS", "DISEN", "WATER", "ICE", "GRAVITY", "INERTIA", "FORCE", "TIME",
            "PLASMA", "METEOR", "MISSILE", "MANA", "HOLY_ORB", "ARROW"})
    void everyRealElementIsFoundWithTheSentinelsRefused(String name) {
        assertSame(ElementEnum.valueOf("ELEM_" + name), ElementEnum.lookupNoSentinel(name));
        assertTrue(ElementEnum.isFlagNoSentinel(name));
        assertTrue(ElementEnum.isFlag(name));
    }

    /**
     * C's {@code element_names} has neither {@code NONE} nor {@code MAX}, so the {@code NoSentinel}
     * forms refuse both, however they are spelled. {@link ElementEnum#isFlag} counts them, which is
     * the difference between the two {@code isFlag} forms.
     *
     * <p>Method theSentinelsAreRefusedOnlyByTheNoSentinelForms coded on 261224, commented in full on
     * 261224.
     */
    @ParameterizedTest(name = "[{index}] \"{0}\" is a sentinel")
    @ValueSource(strings = {"NONE", "MAX", "ELEM_NONE", "ELEM_MAX", "none", "max", "elem_none", "elem_max"})
    void theSentinelsAreRefusedOnlyByTheNoSentinelForms(String name) {
        assertNull(ElementEnum.lookupNoSentinel(name));
        assertFalse(ElementEnum.isFlagNoSentinel(name));
        assertTrue(ElementEnum.isFlag(name));
    }

    /**
     * The {@code NoSentinel} forms take a prefixed or wrong-case name, as
     * {@link ElementEnum#lookup(String)} does. C's {@code streq} refuses each of these; it is the same
     * accepted deviation as in {@link #caseIsFoldedBeforeTheSearch}.
     *
     * <p>Method theNoSentinelFormsShareTheLenientSearch coded on 261224, commented in full on 261224.
     */
    @ParameterizedTest(name = "[{index}] \"{0}\" gives {1}")
    @CsvSource({"ELEM_FIRE, ELEM_FIRE", "fire, ELEM_FIRE", "elem_fire, ELEM_FIRE", "Holy_Orb, ELEM_HOLY_ORB"})
    void theNoSentinelFormsShareTheLenientSearch(String name, ElementEnum expected) {
        assertSame(expected, ElementEnum.lookupNoSentinel(name));
        assertTrue(ElementEnum.isFlagNoSentinel(name));
    }

    /**
     * A name that is not an element, empty text and {@code null} are refused by all three methods,
     * and none of them throws.
     *
     * <p>Method anythingElseIsNoElementInAnyForm coded on 261224, commented in full on 261224.
     */
    @ParameterizedTest(name = "[{index}] {0} is no element")
    @NullAndEmptySource
    @ValueSource(strings = {" FIRE", "FIRE ", "FIR", "ELEM_", "ELEM_ELEM_FIRE", "PROJ_FIRE", "RES_FIRE", "KILL_WALL"})
    void anythingElseIsNoElementInAnyForm(String name) {
        assertNull(ElementEnum.lookupNoSentinel(name));
        assertFalse(ElementEnum.isFlagNoSentinel(name));
        assertFalse(ElementEnum.isFlag(name));
    }

    /**
     * The strict forms find each of the 25 names in {@code list-elements.h}, spelled as C spells it.
     *
     * <p>Method theStrictFormsFindEveryNameInCsList coded on 261224, commented in full on 261224.
     */
    @ParameterizedTest(name = "[{index}] \"{0}\" is found exactly")
    @ValueSource(strings = {"ACID", "ELEC", "FIRE", "COLD", "POIS", "LIGHT", "DARK", "SOUND", "SHARD",
            "NEXUS", "NETHER", "CHAOS", "DISEN", "WATER", "ICE", "GRAVITY", "INERTIA", "FORCE", "TIME",
            "PLASMA", "METEOR", "MISSILE", "MANA", "HOLY_ORB", "ARROW"})
    void theStrictFormsFindEveryNameInCsList(String name) {
        ElementEnum expected = ElementEnum.valueOf("ELEM_" + name);
        assertSame(expected, ElementEnum.lookupStrict(name));
        assertSame(expected, ElementEnum.lookupStrictNoSentinel(name));
    }

    /**
     * C's {@code streq} wants every byte the same and its names carry no prefix, so a name in the
     * wrong case, a prefixed one, a padded or partial one, empty text and {@code null} all find
     * nothing.
     *
     * <p>Method theStrictFormsRefuseWhatStreqRefuses coded on 261224, commented in full on 261224.
     */
    @ParameterizedTest(name = "[{index}] {0} is refused")
    @NullAndEmptySource
    @ValueSource(strings = {"fire", "Fire", "ELEM_FIRE", "elem_fire", "ELEM_ELEM_FIRE", "ELEM_", " FIRE",
            "FIRE ", "FIR", "FIREX", "HOLY", "holy_orb", "PROJ_FIRE", "KILL_WALL", "ELEM_NONE", "ELEM_MAX",
            "none", "max"})
    void theStrictFormsRefuseWhatStreqRefuses(String name) {
        assertNull(ElementEnum.lookupStrict(name));
        assertNull(ElementEnum.lookupStrictNoSentinel(name));
    }

    /**
     * {@code element_names} has neither {@code NONE} nor {@code MAX}. {@code lookupStrict} still finds
     * the Java-only placeholders by those names; {@code lookupStrictNoSentinel} refuses them, as C does.
     *
     * <p>Method onlyTheStrictNoSentinelFormRefusesTheSentinels coded on 261224, commented in full on
     * 261224.
     */
    @Test
    void onlyTheStrictNoSentinelFormRefusesTheSentinels() {
        assertSame(ElementEnum.ELEM_NONE, ElementEnum.lookupStrict("NONE"));
        assertSame(ElementEnum.ELEM_MAX, ElementEnum.lookupStrict("MAX"));
        assertNull(ElementEnum.lookupStrictNoSentinel("NONE"));
        assertNull(ElementEnum.lookupStrictNoSentinel("MAX"));
    }
}
