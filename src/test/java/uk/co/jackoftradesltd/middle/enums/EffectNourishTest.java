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

package uk.co.jackoftradesltd.middle.enums;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.grammars.Effect2Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link EffectNourish}: its order, which carries C's index, and {@link EffectNourish#lookup},
 * on its own and as {@code Effect2Assembler.buildNourish} uses it.
 *
 * <p>The expected figures come from {@code effect_subtype} in {@code effects.c}, which for
 * {@code EF_NOURISH} compares the token with {@code streq} against the bare names {@code INC_BY},
 * {@code DEC_BY}, {@code SET_TO} and {@code INC_TO} and returns 0, 1, 2 and 3. C has no name for
 * {@link EffectNourish#EN_NONE}, no {@code MAX}, and no prefix, and matches case exactly.
 * {@code lookup} is deliberately more lenient than that: it ignores case, takes {@code EN_} as
 * optional (the accepted deviation "Enum lookups" in {@code docs/Accepted_Deviations.md}) and finds
 * {@code NONE} (the sentinel decision of 261206). Each lenient case below says so, so that a test
 * going red there is a prompt to revisit that entry, and the lenient cases are pinned once, here.
 *
 * <p>Class EffectNourishTest coded on 261209, commented in full on 261209.
 *
 * @author Rowan Crowther
 */
class EffectNourishTest {
    private static final String FILE = "activation.txt";

    private static Directive d(String name, int line, String... values) {
        return new Directive(name, List.of(values), line);
    }

    private static EffectNourish assembled(String token) throws Exception {
        return new Effect2Assembler().assemble(List.of(d("effect", 1, "NOURISH", token)), FILE)
                .getFirst().getValue().getNourishWrapper();
    }

    /**
     * C's indices are {@code INC_BY} 0 to {@code INC_TO} 3, and the {@code EN_NONE} sentinel in front
     * shifts each constant's ordinal up by one. The assemblers rely on that shift when they read a
     * number as C's index, so it is pinned as literal numbers.
     *
     * <p>Function theOrdinalIsCsIndexPlusOneBecauseOfTheNoneSentinel coded on 261209, commented in
     * full on 261209.
     */
    @Test
    void theOrdinalIsCsIndexPlusOneBecauseOfTheNoneSentinel() {
        assertEquals(0, EffectNourish.EN_NONE.ordinal());
        assertEquals(0 + 1, EffectNourish.EN_INC_BY.ordinal());
        assertEquals(1 + 1, EffectNourish.EN_DEC_BY.ordinal());
        assertEquals(2 + 1, EffectNourish.EN_SET_TO.ordinal());
        assertEquals(3 + 1, EffectNourish.EN_INC_TO.ordinal());
        assertEquals(5, EffectNourish.values().length);
    }

    /**
     * The four bare names {@code effect_subtype} knows each find their constant. This is the part
     * of {@code lookup} that agrees with C.
     *
     * <p>Function theFourBareNamesFindTheirConstants coded on 261209, commented in full on 261209.
     */
    @Test
    void theFourBareNamesFindTheirConstants() {
        assertEquals(EffectNourish.EN_INC_BY, EffectNourish.lookup("INC_BY"));
        assertEquals(EffectNourish.EN_DEC_BY, EffectNourish.lookup("DEC_BY"));
        assertEquals(EffectNourish.EN_SET_TO, EffectNourish.lookup("SET_TO"));
        assertEquals(EffectNourish.EN_INC_TO, EffectNourish.lookup("INC_TO"));
    }

    /**
     * Accepted deviation, "Enum lookups": C matches case exactly and has no prefix, so
     * {@code inc_by}, {@code Inc_By} and {@code EN_INC_BY} are all refused by C, and all find
     * {@code EN_INC_BY} here. The folding is pinned to {@link Locale#ROOT}: under the Turkish locale
     * the default folding would turn {@code i} into a dotted capital and lose {@code inc_by}.
     *
     * <p>Function caseIsIgnoredAndThePrefixIsOptionalHereWhereCIsExact coded on 261209, commented in
     * full on 261209.
     */
    @Test
    void caseIsIgnoredAndThePrefixIsOptionalHereWhereCIsExact() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(EffectNourish.EN_INC_BY, EffectNourish.lookup("inc_by"));
            assertEquals(EffectNourish.EN_INC_BY, EffectNourish.lookup("Inc_By"));
            assertEquals(EffectNourish.EN_INC_BY, EffectNourish.lookup("EN_INC_BY"));
            assertEquals(EffectNourish.EN_INC_BY, EffectNourish.lookup("en_inc_by"));
            assertEquals(EffectNourish.EN_INC_TO, EffectNourish.lookup("inc_to"));
            assertEquals(EffectNourish.EN_DEC_BY, EffectNourish.lookup("EN_DEC_BY"));
            assertEquals(EffectNourish.EN_SET_TO, EffectNourish.lookup("set_to"));
        } finally {
            Locale.setDefault(saved);
        }
    }

    /**
     * Sentinel decision 261206: {@code NONE} finds {@code EN_NONE}, where C finds nothing and
     * returns -1. There is no {@code EN_MAX} constant, so {@code MAX} finds nothing, as in C.
     *
     * <p>Function noneFindsTheSentinelAndMaxFindsNothing coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void noneFindsTheSentinelAndMaxFindsNothing() {
        assertEquals(EffectNourish.EN_NONE, EffectNourish.lookup("NONE"));
        assertEquals(EffectNourish.EN_NONE, EffectNourish.lookup("EN_NONE"));
        assertNull(EffectNourish.lookup("MAX"));
        assertNull(EffectNourish.lookup("EN_MAX"));
    }

    /**
     * A name no constant has finds nothing, as in C, where {@code effect_subtype} returns -1. The
     * empty string and a bare prefix are such names. A {@code null} name gives {@code null}, where C
     * would crash in {@code streq}.
     *
     * <p>Function anUnknownEmptyOrNullNameFindsNothing coded on 261209, commented in full on 261209.
     */
    @Test
    void anUnknownEmptyOrNullNameFindsNothing() {
        assertNull(EffectNourish.lookup("NOPE"));
        assertNull(EffectNourish.lookup("INC"));
        assertNull(EffectNourish.lookup("INC_BY "));
        assertNull(EffectNourish.lookup(""));
        assertNull(EffectNourish.lookup("EN_"));
        assertNull(EffectNourish.lookup(null));
    }

    /**
     * Through {@code Effect2Assembler.buildNourish}, the four bare names load as C loads them, and a
     * name no constant has stops the load, as C's -1 does.
     *
     * <p>Function theAssemblerLoadsTheFourNamesAndRefusesAnUnknownOne coded on 261209, commented in
     * full on 261209.
     */
    @Test
    void theAssemblerLoadsTheFourNamesAndRefusesAnUnknownOne() throws Exception {
        assertEquals(EffectNourish.EN_INC_BY, assembled("INC_BY"));
        assertEquals(EffectNourish.EN_DEC_BY, assembled("DEC_BY"));
        assertEquals(EffectNourish.EN_SET_TO, assembled("SET_TO"));
        assertEquals(EffectNourish.EN_INC_TO, assembled("INC_TO"));
        assertThrows(DataFileParseException.class, () -> assembled("NOPE"));
    }

    /**
     * Accepted deviations, through {@code Effect2Assembler.buildNourish}: {@code effect:NOURISH:inc_by}
     * and {@code effect:NOURISH:EN_INC_BY} load here and C refuses both, and
     * {@code effect:NOURISH:NONE} loads as {@code EN_NONE} here where C refuses it. The assembler
     * does not filter the sentinel, which is the "Enum lookups returns sentinels" decision of 261206.
     *
     * <p>Function theAssemblerAcceptsLowerCasePrefixAndNoneHereWhereCRefusesThem coded on 261209,
     * commented in full on 261209.
     */
    @Test
    void theAssemblerAcceptsLowerCasePrefixAndNoneHereWhereCRefusesThem() throws Exception {
        assertEquals(EffectNourish.EN_INC_BY, assembled("inc_by"));
        assertEquals(EffectNourish.EN_INC_BY, assembled("EN_INC_BY"));
        assertEquals(EffectNourish.EN_NONE, assembled("NONE"));
    }
}
