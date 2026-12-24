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
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ElementEnum#lookup(String)} as the stand-in for {@code proj_name_to_idx()} in
 * {@code project.c}, which ignores case.
 *
 * <p>The expected values are worked out from the C, not from the Java. {@code proj_name_to_idx()}
 * walks {@code proj_name_list} and compares each entry with {@code my_stricmp}, so the case of the
 * name never matters. The list starts with the 25 names of {@code list-elements.h}, {@code ACID}
 * to {@code ARROW}, with no prefix, then the projections that are not elements, then a trailing
 * {@code "MAX"}; it has no {@code NONE}. Nothing is trimmed or partly matched.
 *
 * <p>The Java form searches the element constants only, supplies a missing {@code ELEM_} prefix, takes
 * that prefix in any case, and can return the placeholders {@code ELEM_NONE} and {@code ELEM_MAX},
 * which C's name list does not give as elements. The exact comparison C makes elsewhere is
 * {@link ElementEnum#lookupStrictNoSentinel}, covered in {@code ElementEnumLookupTest}.
 *
 * <p>Class ElementEnumLookupIgnoreCaseTest coded on 261117, commented in full on 261117, moved from
 * the two-argument {@code lookup} to the one-argument form on 261224.
 *
 * @author Rowan Crowther
 */
class ElementEnumLookupIgnoreCaseTest {

    /** The first letter in upper case and the rest in lower case: {@code "Holy_orb"}. */
    private static String capitalized(String name) {
        return name.substring(0, 1).toUpperCase() + name.substring(1).toLowerCase();
    }

    /**
     * Each of the 25 names of {@code list-elements.h} is found as written, in lower case, with the
     * first letter capitalized, and after the {@code ELEM_} prefix in lower case. {@code my_stricmp}
     * accepts every one of those spellings.
     *
     * <p>Method everyRealElementIsFoundWhateverTheCase coded on 261117.
     */
    @ParameterizedTest(name = "[{index}] {0} is found in any case")
    @CsvSource({
            "ACID", "ELEC", "FIRE", "COLD", "POIS", "LIGHT", "DARK", "SOUND", "SHARD", "NEXUS",
            "NETHER", "CHAOS", "DISEN", "WATER", "ICE", "GRAVITY", "INERTIA", "FORCE", "TIME",
            "PLASMA", "METEOR", "MISSILE", "MANA", "HOLY_ORB", "ARROW"
    })
    void everyRealElementIsFoundWhateverTheCase(String name) {
        ElementEnum expected = ElementEnum.valueOf("ELEM_" + name);

        assertSame(expected, ElementEnum.lookup(name), name);
        assertSame(expected, ElementEnum.lookup(name.toLowerCase()), name.toLowerCase());
        assertSame(expected, ElementEnum.lookup(capitalized(name)), capitalized(name));
        assertSame(expected, ElementEnum.lookup("ELEM_" + name), "ELEM_" + name);
        assertSame(expected, ElementEnum.lookup("ELEM_" + name.toLowerCase()),
                "ELEM_" + name.toLowerCase());
    }

    /**
     * The one name with an underscore of its own keeps it: the underscore is part of the name, so
     * dropping it or splitting the name finds nothing.
     *
     * <p>Method holyOrbKeepsItsOwnUnderscore coded on 261117.
     */
    @Test
    void holyOrbKeepsItsOwnUnderscore() {
        assertSame(ElementEnum.ELEM_HOLY_ORB, ElementEnum.lookup("holy_orb"));
        assertSame(ElementEnum.ELEM_HOLY_ORB, ElementEnum.lookup("Holy_Orb"));
        assertSame(ElementEnum.ELEM_HOLY_ORB, ElementEnum.lookup("hOLY_oRB"));
        assertNull(ElementEnum.lookup("holy orb"));
        assertNull(ElementEnum.lookup("holyorb"));
        assertNull(ElementEnum.lookup("holy"));
        assertNull(ElementEnum.lookup("orb"));
    }

    /**
     * The prefix is accepted in any case, because the whole name is upper-cased before the prefix is
     * looked for. C has no prefix at all, so it finds nothing for any of these: the accepted
     * widening of {@code ElementEnum.lookup}.
     *
     * <p>Method aPrefixInAnyCaseCountsAsAPrefix coded on 261117 as
     * {@code onlyAnUpperCasePrefixCountsAsAPrefix}, rewritten on 261224 for the one-argument form.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") gives {1}")
    @CsvSource({"ELEM_fire, ELEM_FIRE", "ELEM_Fire, ELEM_FIRE", "ELEM_holy_orb, ELEM_HOLY_ORB",
            "elem_fire, ELEM_FIRE", "Elem_Fire, ELEM_FIRE", "eLEM_fire, ELEM_FIRE", "ELEm_fire, ELEM_FIRE",
            "elem_acid, ELEM_ACID", "elem_holy_orb, ELEM_HOLY_ORB"})
    void aPrefixInAnyCaseCountsAsAPrefix(String name, ElementEnum expected) {
        assertSame(expected, ElementEnum.lookup(name));
    }

    /**
     * Only one prefix is taken off, and a prefix alone names nothing, whatever the case.
     *
     * <p>Method aDoubledOrBarePrefixFindsNothing coded on 261224, commented in full on 261224.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") finds nothing")
    @ValueSource(strings = {"elem_elem_fire", "Elem_ELEM_fire", "elem", "ELEM", "elem_"})
    void aDoubledOrBarePrefixFindsNothing(String name) {
        assertNull(ElementEnum.lookup(name));
    }

    /**
     * The Java-only placeholders are found whatever the case, with or without the prefix. C finds
     * nothing for {@code "NONE"} (its list has no such entry) and gives the {@code PROJ_MAX} index
     * for {@code "MAX"}, which is no element; this is an accepted divergence, and the
     * caller deals with the placeholder.
     *
     * <p>Method placeholdersAreFoundWhateverTheCase coded on 261117.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") gives {1}")
    @CsvSource({"none, ELEM_NONE", "None, ELEM_NONE", "NONE, ELEM_NONE", "ELEM_NONE, ELEM_NONE",
            "ELEM_none, ELEM_NONE", "max, ELEM_MAX", "Max, ELEM_MAX", "MAX, ELEM_MAX",
            "ELEM_MAX, ELEM_MAX", "ELEM_max, ELEM_MAX"})
    void placeholdersAreFoundWhateverTheCase(String name, ElementEnum expected) {
        assertSame(expected, ElementEnum.lookup(name));
    }

    /**
     * Ignoring case is the only thing relaxed: no trimming, suffixes or partial names, as with
     * {@code my_stricmp}, which compares every byte of both strings up to the end of each.
     *
     * <p>Method ignoringCaseDoesNotRelaxAnythingElse coded on 261117.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") finds nothing")
    @ValueSource(strings = {" fire", "fire ", " fire ", "\tfire", "fire\n", "fir", "firee", "fire_", "_fire",
            "fire|cold", "fire cold", "fire-cold", "light_", "ligh", "ELEM_", "ELEM_ELEM_FIRE",
            "ELEM_elem_fire", " ELEM_FIRE", "ELEM_FIRE ", "ELEM_FIR", "ELEM_FIREX", "ELEM__FIRE",
            "RES_FIRE", "IGNORE_FIRE"})
    void ignoringCaseDoesNotRelaxAnythingElse(String name) {
        assertNull(ElementEnum.lookup(name));
    }

    /**
     * Empty text is no element name, and a null name finds nothing without throwing.
     *
     * <p>Method emptyAndNullFindNothing coded on 261117.
     */
    @Test
    void emptyAndNullFindNothing() {
        assertNull(ElementEnum.lookup(""));
        assertNull(ElementEnum.lookup(null));
    }

    /**
     * {@code proj_name_to_idx()} finds a projection that is not an element too, after the last
     * element in {@code proj_name_list}. This search covers the elements only, so those names find
     * nothing here; {@code ProjectionEnum.lookup} is the search for them, and the blow effect
     * assembler uses both.
     *
     * <p>Method aProjectionThatIsNotAnElementFindsNothing coded on 261117.
     */
    @ParameterizedTest(name = "[{index}] lookup(\"{0}\") finds nothing")
    @ValueSource(strings = {"KILL_WALL", "kill_wall", "Kill_Wall", "LIGHT_WEAK", "light_weak", "MON_SLOW",
            "mon_slow", "PROJ_FIRE", "proj_fire", "ELEM_KILL_WALL"})
    void aProjectionThatIsNotAnElementFindsNothing(String name) {
        assertNull(ElementEnum.lookup(name));
    }

    /**
     * Cross-check against the C list: every constant, the two placeholders included, is found by
     * its own constant name, so 25 real elements and 2 placeholders in all.
     *
     * <p>Method everyConstantIsFoundByItsOwnName coded on 261117.
     */
    @Test
    void everyConstantIsFoundByItsOwnName() {
        int found = 0;
        for (ElementEnum e : ElementEnum.values()) {
            assertSame(e, ElementEnum.lookup(e.name()), e.name());
            assertSame(e, ElementEnum.lookup(e.name().toLowerCase()), e.name());
            found++;
        }
        assertEquals(27, found);
    }
}
