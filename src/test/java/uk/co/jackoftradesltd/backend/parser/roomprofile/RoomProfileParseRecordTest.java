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

package uk.co.jackoftradesltd.backend.parser.roomprofile;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.roomprofiler.RoomProfileGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.roomprofiler.RoomProfileLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins what the grammar puts in each component of a {@link RoomProfileParseRecord}. Expected values
 * follow the {@code parse_room_*} handlers in C's {@code generate.c}; a {@code null} component
 * stands for the zero that {@code parse_room_name}'s {@code mem_zalloc} leaves.
 *
 * <p>Class RoomProfileParseRecordTest coded on 261222, commented in full on 261222.
 *
 * @author Rowan Crowther
 */
class RoomProfileParseRecordTest {

    private static List<RoomProfileParseRecord> parse(String text) {
        RoomProfileGrammar parser = new RoomProfileGrammar(
                new CommonTokenStream(new RoomProfileLexer(CharStreams.fromString(text))));
        List<RoomProfileParseRecord> records = parser.file().records;
        assertEquals(0, parser.getNumberOfSyntaxErrors());
        return records;
    }

    /** Every value differs, so two components passed in the wrong order show up. */
    @Test
    void eachDirectiveReachesItsOwnComponent() {
        RoomProfileParseRecord record = parse("""
                # comment
                name:Room: the first
                type:2
                rating:-3
                rows:4
                columns:5
                doors:6
                tval:rod
                flags:FEW_ENTRANCES
                D:%%%%%
                D:%...%
                """).getFirst();

        assertEquals(new RoomProfileParseRecord("Room: the first", "2", "-3", "4", "5", "6", "rod",
                List.of("FEW_ENTRANCES"), List.of("%%%%%", "%...%"), 2, 10), record);
    }

    @Test
    void aRecordWithOnlyANameHasNullsEmptyListsAndNoMapLine() {
        assertEquals(new RoomProfileParseRecord("Bare", null, null, null, null, null, null,
                List.of(), List.of(), 1, -1), parse("name:Bare\n").getFirst());
    }

    /** C starts a fresh zeroed template at each {@code name:}, so nothing carries over. */
    @Test
    void aSecondRecordTakesNothingFromTheFirst() {
        List<RoomProfileParseRecord> records = parse(
                "name:One\ntype:1\nrows:1\ntval:rod\nflags:FEW_ENTRANCES\nD:%\nname:Two\n");

        assertEquals(new RoomProfileParseRecord("Two", null, null, null, null, null, null,
                List.of(), List.of(), 7, -1), records.get(1));
    }

    /** {@code parse_room_flags} ORs and {@code parse_room_d} appends, even across other lines. */
    @Test
    void splitFlagAndMapLinesAccumulateAndTheFirstMapLineNumberStays() {
        RoomProfileParseRecord record = parse(
                "name:Split\nD:a\nflags:ONE\ntype:1\nD:b\nflags:TWO\ntype:7\n").getFirst();

        assertEquals(List.of("ONE", "TWO"), record.flags());
        assertEquals(List.of("a", "b"), record.roomMap());
        assertEquals(2, record.roomMapLineNo());
        assertEquals("7", record.type());
    }
}
