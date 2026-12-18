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

package uk.co.jackoftradesltd.middle.game;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.hint.HintAssembler;
import uk.co.jackoftradesltd.backend.parser.hint.HintParseRecord;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link Hint}, the port of C {@code struct hint} ({@code hint.h}): one line of text, with
 * the C {@code next} pointer replaced by list membership.
 *
 * <p>Test class written on 261001.
 *
 * @author Rowan Crowther
 */
class HintTest {

    /**
     * C {@code parse_hint} stores the {@code H:} text unchanged ({@code string_make}); the getter
     * must hand back exactly what the constructor was given.
     *
     * <p>Test written on 261001.
     */
    @Test
    void getHintReturnsConstructorTextVerbatim() {
        String text = "Staves can be used even when confused and blinded.";

        assertEquals(text, new Hint(text).getHint());
    }

    /**
     * {@code string_make} copies without trimming, and a real line in {@code hints.txt} ends in a
     * trailing space ("...from being scared. "); whitespace must survive.
     *
     * <p>Test written on 261001.
     */
    @Test
    void trailingWhitespaceIsPreserved() {
        assertEquals("scared. ", new Hint("scared. ").getHint());
    }

    /**
     * An empty string is a legal text for a {@code string_make} copy; no null or default substitution.
     *
     * <p>Test written on 261001.
     */
    @Test
    void emptyTextIsKept() {
        assertEquals("", new Hint("").getHint());
    }

    /**
     * C's {@code parse_hint} ({@code init.c}) builds its list by prepending, so it holds the hints
     * in reverse file order. In the port that reversal is done by {@code HintGrammar}, and
     * {@code HintReader} hands the records over last line first. The assembler's contract is
     * therefore to keep whatever order it is given: one hint per record, in record order, with no
     * merging of duplicates.
     *
     * <p>Test written on 261001, renamed and reworded on 261218 for C's reverse order (it was
     * assemblerKeepsFileOrderAndDuplicates).
     */
    @Test
    void assemblerKeepsRecordOrderAndDuplicates() {
        List<HintParseRecord> records = new ArrayList<>();
        records.add(new HintParseRecord("one", 1));
        records.add(new HintParseRecord("two", 1));
        records.add(new HintParseRecord("one", 1));

        List<Hint> hints = new HintAssembler().assemble(records, "test.txt");

        assertEquals(3, hints.size());
        assertEquals("one", hints.get(0).getHint());
        assertEquals("two", hints.get(1).getHint());
        assertEquals("one", hints.get(2).getHint());
    }

    /**
     * With no {@code H:} lines C's {@code parse_hint} never runs, so {@code finish_parse_hints}
     * publishes a {@code NULL} list. The port's equivalent is an empty list, not null.
     *
     * <p>Test written on 261218.
     */
    @Test
    void emptyRecordListGivesEmptyList() {
        List<Hint> hints = new HintAssembler().assemble(new ArrayList<>(), "test.txt");

        assertNotNull(hints);
        assertTrue(hints.isEmpty());
    }

    /**
     * C's {@code parse_hint} copies each text with {@code string_make} - no trim, no default for an
     * empty string. Run through the assembler, a trailing space, a leading space and an empty text
     * must each come out unchanged.
     *
     * <p>Test written on 261218.
     */
    @Test
    void assemblerCopiesTextVerbatimIncludingWhitespaceAndEmpty() {
        List<HintParseRecord> records = new ArrayList<>();
        records.add(new HintParseRecord("scared. ", 3));
        records.add(new HintParseRecord(" indented", 2));
        records.add(new HintParseRecord("", 1));

        List<Hint> hints = new HintAssembler().assemble(records, "test.txt");

        assertEquals(3, hints.size());
        assertEquals("scared. ", hints.get(0).getHint());
        assertEquals(" indented", hints.get(1).getHint());
        assertEquals("", hints.get(2).getHint());
    }

    /**
     * A hint cannot fail assembly, so the file name is only a parameter of the shared
     * {@code Assembler} contract: a null name must not throw, and the input list must be left
     * alone (the assembler neither reverses nor consumes it).
     *
     * <p>Test written on 261218.
     */
    @Test
    void nullFilenameIsAcceptedAndRecordsAreLeftUntouched() {
        List<HintParseRecord> records = new ArrayList<>();
        records.add(new HintParseRecord("b", 2));
        records.add(new HintParseRecord("a", 1));

        List<Hint> hints = new HintAssembler().assemble(records, null);

        assertEquals(2, records.size());
        assertEquals("b", records.get(0).hint());
        assertEquals("b", hints.get(0).getHint());
        assertEquals("a", hints.get(1).getHint());
    }
}
