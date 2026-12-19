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

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.objectbase.ObjectBaseGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.objectbase.ObjectBaseLexer;
import uk.co.jackoftradesltd.backend.parser.objectbase.ObjectBaseParseRecord;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for what {@link ObjectBaseParseRecord} holds when {@code ObjectBaseGrammar} has built it:
 * the raw, unresolved text of each {@code object_base.txt} entry, before
 * {@code ObjectBaseAssembler} turns it into an {@code ObjectBase}.
 *
 * <p>The expected values come from the {@code parse_object_base_*} handlers in {@code obj-init.c},
 * which write {@code struct object_base} one line at a time: {@code parse_object_base_name} copies
 * the running defaults into a new record and sets the tval and the optional name,
 * {@code parse_object_base_graphics}, {@code parse_object_base_break} and
 * {@code parse_object_base_max_stack} overwrite their slot, and {@code parse_object_base_flags}
 * adds bits. Each test builds the record from a short fixture and asserts the text the record
 * must carry for the assembler to reproduce C's struct. Nothing here resolves a value, so a bad
 * tval, colour or flag is still just text at this level.
 *
 * <p>Class ObjectBaseParseRecordTest coded and commented in full on 261219.
 *
 * @author Rowan Crowther
 */
class ObjectBaseParseRecordTest {

    /** The two file-wide defaults most fixtures open with, as in the shipped file. */
    private static final String DEFAULTS = "default:break-chance:10\ndefault:max-stack:40\n";

    private static List<ObjectBaseParseRecord> records(String src) {
        ObjectBaseLexer lexer = new ObjectBaseLexer(CharStreams.fromString(src));
        ObjectBaseGrammar parser = new ObjectBaseGrammar(new CommonTokenStream(lexer));
        return parser.file().objectBaseList;
    }

    private static ObjectBaseParseRecord only(String src) {
        List<ObjectBaseParseRecord> list = records(src);
        assertEquals(1, list.size(), "fixture should hold exactly one record");
        return list.get(0);
    }

    // ---- name: line -------------------------------------------------------------------------

    /** {@code name:tval:plural} fills both the tval and the name, kept as written. */
    @Test
    void aNameLineWithAPluralPartHoldsTheTvalAndTheName() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:sword:Bladed weapon~\n");

        assertEquals("sword", r.tVal());
        assertEquals("Bladed weapon~", r.name());
        assertEquals(3, r.line());
    }

    /**
     * C's name argument is optional ({@code ?str name}) and {@code kb->name} stays NULL without
     * it. The record marks the absence with an empty name; the assembler maps it to null.
     */
    @Test
    void aNameLineWithNoPluralPartHoldsAnEmptyName() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:gold\n");

        assertEquals("gold", r.tVal());
        assertEquals("", r.name());
    }

    /** A two-word tval keeps its space: C hands the whole word to {@code tval_find_idx}. */
    @Test
    void aTwoWordTvalIsKeptWhole() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:dragon armor:Dragon Armour~\n");

        assertEquals("dragon armor", r.tVal());
    }

    /** The grammar does not resolve the tval: C's -1 for an unknown name is the assembler's to meet. */
    @Test
    void anUnknownTvalIsStillPlainTextInTheRecord() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:notatval:Nothing~\n");

        assertEquals("notatval", r.tVal());
    }

    // ---- graphics: line ---------------------------------------------------------------------

    /**
     * With no {@code graphics:} line C never runs its colour handler, so {@code attr} keeps the
     * zero copied from the defaults. The record says so with an empty colour.
     */
    @Test
    void aRecordWithNoGraphicsLineHoldsAnEmptyColour() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:sword:Bladed weapon~\n");

        assertEquals("", r.colour());
    }

    /** The colour is kept as written, a name of two words included, for the assembler to look up. */
    @Test
    void aGraphicsLineHoldsTheColourText() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:arrow:Arrow~\ngraphics:light umber\n");

        assertEquals("light umber", r.colour());
    }

    /** C overwrites {@code kb->attr} on every {@code graphics:} line, so the last one wins. */
    @Test
    void theLastOfSeveralGraphicsLinesWins() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:arrow:Arrow~\ngraphics:red\ngraphics:slate\n");

        assertEquals("slate", r.colour());
    }

    /** A colour is a property of its own record: {@code name:} copies the defaults, not the last record. */
    @Test
    void aColourDoesNotCarryOverToTheNextRecord() {
        List<ObjectBaseParseRecord> list = records(
                DEFAULTS + "name:sword:Bladed weapon~\ngraphics:red\nname:shot:Shot~\n");

        assertEquals(2, list.size());
        assertEquals("red", list.get(0).colour());
        assertEquals("", list.get(1).colour());
    }

    // ---- flags: lines -----------------------------------------------------------------------

    /** A record with no {@code flags:} line has an empty list, not a missing one. */
    @Test
    void aRecordWithNoFlagsLineHoldsAnEmptyList() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:sword:Bladed weapon~\n");

        assertTrue(r.flags().isEmpty());
    }

    /**
     * {@code parse_object_base_flags} only ever turns bits on, so several lines accumulate. The
     * names stay in file order and unresolved: an object flag, an element flag and a kind flag
     * all arrive as plain tokens.
     */
    @Test
    void flagsAccumulateAcrossLinesInFileOrderUnresolved() {
        ObjectBaseParseRecord r = only(DEFAULTS
                + "name:arrow:Arrow~\nflags:HATES_ACID | HATES_FIRE\nbreak:35\nflags:SHOW_DICE\n");

        assertEquals(List.of("HATES_ACID", "HATES_FIRE", "SHOW_DICE"), r.flags());
    }

    /** C splits on blanks and bars alike, with or without spaces around the bar. */
    @Test
    void barsAndBlanksBothSeparateFlagNames() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:arrow:Arrow~\nflags:HATES_ACID|HATES_FIRE SHOW_DICE\n");

        assertEquals(List.of("HATES_ACID", "HATES_FIRE", "SHOW_DICE"), r.flags());
    }

    /** A name no table owns is still just text here: C refuses it in the handler, the assembler here. */
    @Test
    void anUnknownFlagIsStillPlainTextInTheRecord() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:arrow:Arrow~\nflags:NOT_A_FLAG\n");

        assertEquals(List.of("NOT_A_FLAG"), r.flags());
    }

    /** Each record owns its list: flags of one record never turn up in the next. */
    @Test
    void eachRecordHasItsOwnFlagList() {
        List<ObjectBaseParseRecord> list = records(
                DEFAULTS + "name:arrow:Arrow~\nflags:SHOW_DICE\nname:shot:Shot~\nflags:HATES_ACID\n");

        assertEquals(2, list.size());
        assertNotSame(list.get(0).flags(), list.get(1).flags());
        assertEquals(List.of("SHOW_DICE"), list.get(0).flags());
        assertEquals(List.of("HATES_ACID"), list.get(1).flags());
    }

    // ---- break: and max-stack: against the file-wide defaults -------------------------------

    /** A record with neither line takes both defaults, as C copies them at {@code name:}. */
    @Test
    void aRecordWithNeitherLineTakesBothDefaults() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:sword:Bladed weapon~\n");

        assertEquals("10", r.breakChance());
        assertEquals("40", r.maxStack());
    }

    /** Its own {@code break:} replaces the default and leaves the max-stack default alone. */
    @Test
    void anOwnBreakLineWinsAndTheMaxStackDefaultStays() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:shot:Shot~\nbreak:2\n");

        assertEquals("2", r.breakChance());
        assertEquals("40", r.maxStack());
    }

    /** Its own {@code max-stack:} replaces the default and leaves the break default alone. */
    @Test
    void anOwnMaxStackLineWinsAndTheBreakDefaultStays() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:shot:Shot~\nmax-stack:5\n");

        assertEquals("10", r.breakChance());
        assertEquals("5", r.maxStack());
    }

    /** An own value of 0 is a value: it must not be mistaken for "absent" and refilled. */
    @Test
    void anOwnBreakOfZeroIsNotReplacedByTheDefault() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:shot:Shot~\nbreak:0\n");

        assertEquals("0", r.breakChance());
    }

    /** The last {@code break:} or {@code max-stack:} line wins, as each handler overwrites its slot. */
    @Test
    void theLastOfSeveralBreakAndMaxStackLinesWins() {
        ObjectBaseParseRecord r = only(DEFAULTS
                + "name:shot:Shot~\nbreak:2\nmax-stack:5\nbreak:3\nmax-stack:6\n");

        assertEquals("3", r.breakChance());
        assertEquals("6", r.maxStack());
    }

    /** A later {@code default:} line for the same label overwrites the earlier one, as in C. */
    @Test
    void aLaterDefaultOverwritesAnEarlierOne() {
        ObjectBaseParseRecord r = only("default:break-chance:10\ndefault:break-chance:20\n"
                + "default:max-stack:40\nname:sword:Bladed weapon~\n");

        assertEquals("20", r.breakChance());
    }

    /**
     * With no {@code default:} line C's defaults are zeroed. The record holds {@code ""} for
     * each number, which {@code ParseUtils.parseIntString} reads as 0.
     */
    @Test
    void withNoDefaultsAndNoOwnLinesBothNumbersAreEmpty() {
        ObjectBaseParseRecord r = only("name:sword:Bladed weapon~\n");

        assertEquals("", r.breakChance());
        assertEquals("", r.maxStack());
    }

    /** One default line fills only its own field; the other stays empty, zero in C. */
    @Test
    void aSingleDefaultFillsOnlyItsOwnField() {
        ObjectBaseParseRecord r = only("default:max-stack:40\nname:sword:Bladed weapon~\n");

        assertEquals("", r.breakChance());
        assertEquals("40", r.maxStack());
    }

    /** Numbers stay as written text: a negative break chance is stored as given, in C and here. */
    @Test
    void aNegativeOwnBreakIsKeptAsText() {
        ObjectBaseParseRecord r = only(DEFAULTS + "name:shot:Shot~\nbreak:-5\n");

        assertEquals("-5", r.breakChance());
    }

    // ---- several records --------------------------------------------------------------------

    /** Records come out in file order, each with the line of its own {@code name:}. */
    @Test
    void recordsKeepFileOrderAndTheirOwnLines() {
        List<ObjectBaseParseRecord> list = records(DEFAULTS
                + "name:sword:Bladed weapon~\nname:shot:Shot~\nbreak:2\nname:arrow:Arrow~\n");

        assertEquals(List.of("sword", "shot", "arrow"), list.stream().map(ObjectBaseParseRecord::tVal).toList());
        assertEquals(List.of(3, 4, 6), list.stream().map(ObjectBaseParseRecord::line).toList());
        assertEquals(List.of("10", "2", "10"), list.stream().map(ObjectBaseParseRecord::breakChance).toList());
    }

    /** A file with no record is legal in C and gives an empty list. */
    @Test
    void aFileWithOnlyDefaultsHoldsNoRecords() {
        assertTrue(records(DEFAULTS).isEmpty());
    }
}
