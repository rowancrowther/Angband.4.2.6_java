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
 * Tests {@link GlyphType}: its order, which carries C's number, and {@link GlyphType#lookup}, on its
 * own and as {@code Effect2Assembler.buildGlyphType} uses it.
 *
 * <p>The expected figures come from {@code trap.h}, where the glyph kinds are {@code GLYPH_NONE} 0,
 * {@code GLYPH_WARDING} 1 and {@code GLYPH_DECOY} 2, and from {@code effect_subtype} in
 * {@code effects.c}, which for {@code EF_GLYPH} compares the token with {@code streq} against the
 * bare names {@code WARDING} and {@code DECOY} and gives -1 for anything else. C has no name for
 * {@link GlyphType#GLYPH_NONE}, no {@code MAX}, and no prefix, and matches case exactly.
 * {@code lookup} is deliberately more lenient than that: it ignores case, takes {@code GLYPH_} as
 * optional (the accepted deviation "Enum lookups" in {@code docs/Accepted_Deviations.md}) and finds
 * {@code NONE} (the sentinel decision of 261206). Each lenient case below says so, so that a test
 * going red there is a prompt to revisit that entry, and the lenient cases are pinned once, here.
 *
 * <p>Class GlyphTypeTest coded on 261209, commented in full on 261209.
 */
class GlyphTypeTest {
    private static final String FILE = "activation.txt";

    private static Directive d(String name, int line, String... values) {
        return new Directive(name, List.of(values), line);
    }

    private static GlyphType assembled(String token) throws Exception {
        return new Effect2Assembler().assemble(List.of(d("effect", 1, "GLYPH", token)), FILE)
                .getFirst().getValue().getGlyphType();
    }

    /**
     * C's numbers are {@code GLYPH_NONE} 0, {@code GLYPH_WARDING} 1 and {@code GLYPH_DECOY} 2, and
     * Java has no sentinel in front, so each constant's ordinal is C's number. The assemblers read
     * {@code effect:GLYPH:1} as an index into {@code values()}, so the order is pinned as literal
     * numbers, here and not only through the assembler.
     *
     * <p>Function theOrdinalIsCsNumberBecauseNothingSitsInFrontOfNone coded on 261209, commented in
     * full on 261209.
     */
    @Test
    void theOrdinalIsCsNumberBecauseNothingSitsInFrontOfNone() {
        assertEquals(0, GlyphType.GLYPH_NONE.ordinal());
        assertEquals(1, GlyphType.GLYPH_WARDING.ordinal());
        assertEquals(2, GlyphType.GLYPH_DECOY.ordinal());
        assertEquals(3, GlyphType.values().length);
    }

    /**
     * The two bare names {@code effect_subtype} knows each find their constant. This is the part of
     * {@code lookup} that agrees with C.
     *
     * <p>Function theTwoBareNamesFindTheirConstants coded on 261209, commented in full on 261209.
     */
    @Test
    void theTwoBareNamesFindTheirConstants() {
        assertEquals(GlyphType.GLYPH_WARDING, GlyphType.lookup("WARDING"));
        assertEquals(GlyphType.GLYPH_DECOY, GlyphType.lookup("DECOY"));
    }

    /**
     * Accepted deviation, "Enum lookups": C matches case exactly and has no prefix, so
     * {@code warding}, {@code Warding} and {@code GLYPH_WARDING} are all refused by C, and all find
     * {@code GLYPH_WARDING} here. The folding is pinned to {@link Locale#ROOT}: under the Turkish
     * locale the default folding would turn the {@code i} of {@code warding} into a dotted capital
     * and lose it.
     *
     * <p>Function caseIsIgnoredAndThePrefixIsOptionalHereWhereCIsExact coded on 261209, commented in
     * full on 261209.
     */
    @Test
    void caseIsIgnoredAndThePrefixIsOptionalHereWhereCIsExact() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(GlyphType.GLYPH_WARDING, GlyphType.lookup("warding"));
            assertEquals(GlyphType.GLYPH_WARDING, GlyphType.lookup("Warding"));
            assertEquals(GlyphType.GLYPH_WARDING, GlyphType.lookup("GLYPH_WARDING"));
            assertEquals(GlyphType.GLYPH_WARDING, GlyphType.lookup("glyph_warding"));
            assertEquals(GlyphType.GLYPH_DECOY, GlyphType.lookup("decoy"));
            assertEquals(GlyphType.GLYPH_DECOY, GlyphType.lookup("GLYPH_DECOY"));
        } finally {
            Locale.setDefault(saved);
        }
    }

    /**
     * Sentinel decision 261206: {@code NONE} finds {@code GLYPH_NONE}, where C finds nothing and
     * returns -1. There is no {@code GLYPH_MAX} constant, so {@code MAX} finds nothing, as in C.
     *
     * <p>Function noneFindsTheSentinelAndMaxFindsNothing coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void noneFindsTheSentinelAndMaxFindsNothing() {
        assertEquals(GlyphType.GLYPH_NONE, GlyphType.lookup("NONE"));
        assertEquals(GlyphType.GLYPH_NONE, GlyphType.lookup("GLYPH_NONE"));
        assertNull(GlyphType.lookup("MAX"));
        assertNull(GlyphType.lookup("GLYPH_MAX"));
    }

    /**
     * A name no constant has finds nothing, as in C, where {@code effect_subtype} returns -1. A
     * prefix written twice, a bare {@code GLYPH}, a name with a trailing blank, the empty string and
     * a bare prefix are such names. A {@code null} name gives {@code null}, where C would crash in
     * {@code strtol}.
     *
     * <p>Function anUnknownEmptyOrNullNameFindsNothing coded on 261209, commented in full on 261209.
     */
    @Test
    void anUnknownEmptyOrNullNameFindsNothing() {
        assertNull(GlyphType.lookup("NOPE"));
        assertNull(GlyphType.lookup("WARD"));
        assertNull(GlyphType.lookup("WARDING "));
        assertNull(GlyphType.lookup("GLYPH_GLYPH_WARDING"));
        assertNull(GlyphType.lookup("GLYPH"));
        assertNull(GlyphType.lookup(""));
        assertNull(GlyphType.lookup("GLYPH_"));
        assertNull(GlyphType.lookup(null));
    }

    /**
     * Through {@code Effect2Assembler.buildGlyphType}, the two bare names load as C loads them, and a
     * name no constant has stops the load, as C's -1 does.
     *
     * <p>Function theAssemblerLoadsTheTwoNamesAndRefusesAnUnknownOne coded on 261209, commented in
     * full on 261209.
     */
    @Test
    void theAssemblerLoadsTheTwoNamesAndRefusesAnUnknownOne() throws Exception {
        assertEquals(GlyphType.GLYPH_WARDING, assembled("WARDING"));
        assertEquals(GlyphType.GLYPH_DECOY, assembled("DECOY"));
        assertThrows(DataFileParseException.class, () -> assembled("NOPE"));
    }

    /**
     * Accepted deviations, through {@code Effect2Assembler.buildGlyphType}:
     * {@code effect:GLYPH:warding} and {@code effect:GLYPH:GLYPH_WARDING} load here and C refuses
     * both, and {@code effect:GLYPH:NONE} loads as {@code GLYPH_NONE} here where C refuses it. The
     * assembler does not filter the sentinel, which is the "Enum lookups returns sentinels" decision
     * of 261206.
     *
     * <p>Function theAssemblerAcceptsLowerCasePrefixAndNoneHereWhereCRefusesThem coded on 261209,
     * commented in full on 261209.
     */
    @Test
    void theAssemblerAcceptsLowerCasePrefixAndNoneHereWhereCRefusesThem() throws Exception {
        assertEquals(GlyphType.GLYPH_WARDING, assembled("warding"));
        assertEquals(GlyphType.GLYPH_WARDING, assembled("GLYPH_WARDING"));
        assertEquals(GlyphType.GLYPH_NONE, assembled("NONE"));
    }
}
