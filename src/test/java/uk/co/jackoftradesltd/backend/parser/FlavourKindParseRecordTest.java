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

package uk.co.jackoftradesltd.backend.parser;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourKindParseRecord;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourParseRecord;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/**
 * Pins {@link FlavourKindParseRecord#appendFlavours(List)}: it returns a new record and leaves the
 * one it was called on alone. These are record-contract pins, not C-derived ones: the record has
 * no C counterpart (C's {@code parse_flavor_flavor} in {@code init.c} pushes each flavour onto the
 * front of one linked list, changed in place).
 *
 * <p>Class FlavourKindParseRecordTest coded on 261218.
 */
class FlavourKindParseRecordTest {

    private static final FlavourParseRecord FIRST = new FlavourParseRecord("1", null, "d", "Plain", 2);
    private static final FlavourParseRecord SECOND = new FlavourParseRecord("2", "Escaping", "r", "Ruby", 3);
    private static final FlavourParseRecord THIRD = new FlavourParseRecord("3", null, "g", "Jade", 4);

    @Test
    void appendLeavesTheOriginalRecordUntouched() {
        FlavourKindParseRecord original = new FlavourKindParseRecord("ring", "=", List.of(FIRST), 1);

        FlavourKindParseRecord appended = original.appendFlavours(List.of(SECOND));

        assertEquals(List.of(FIRST), original.records());
        assertNotSame(original.records(), appended.records());
    }

    @Test
    void appendWorksOnUnmodifiableLists() {
        FlavourKindParseRecord original = new FlavourKindParseRecord("ring", "=", List.of(), 1);

        FlavourKindParseRecord appended = original.appendFlavours(List.of(FIRST));

        assertEquals(List.of(FIRST), appended.records());
    }

    @Test
    void appendKeepsFileOrderExistingLinesFirst() {
        FlavourKindParseRecord original = new FlavourKindParseRecord("ring", "=", List.of(FIRST), 1);

        FlavourKindParseRecord appended = original.appendFlavours(List.of(SECOND, THIRD));

        assertEquals(List.of(FIRST, SECOND, THIRD), appended.records());
    }

    @Test
    void appendCarriesTvalGlyphAndLineOver() {
        FlavourKindParseRecord original = new FlavourKindParseRecord("amulet", "\"", List.of(), 7);

        FlavourKindParseRecord appended = original.appendFlavours(List.of(FIRST));

        assertEquals("amulet", appended.tVal());
        assertEquals("\"", appended.glyph());
        assertEquals(7, appended.line());
    }

    @Test
    void appendingNothingGivesAnEqualCopy() {
        FlavourKindParseRecord original = new FlavourKindParseRecord("ring", "=", List.of(FIRST), 1);

        FlavourKindParseRecord appended = original.appendFlavours(List.of());

        assertEquals(original, appended);
        assertNotSame(original.records(), appended.records());
    }

    @Test
    void appendOfNothingGivesAnEqualCopy() {
        FlavourKindParseRecord original = new FlavourKindParseRecord("ring", "=", List.of(FIRST), 1);

        FlavourKindParseRecord appended = original.appendFlavours(List.of());

        assertEquals(original, appended);
        assertNotSame(original.records(), appended.records());
    }
}
