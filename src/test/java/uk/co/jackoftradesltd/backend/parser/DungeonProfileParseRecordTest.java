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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.dungeonprofile.DungeonProfileParseRecord;
import uk.co.jackoftradesltd.backend.parser.dungeonprofile.DungeonProfileParseRecord.Params;
import uk.co.jackoftradesltd.backend.parser.dungeonprofile.DungeonProfileParseRecord.Room;
import uk.co.jackoftradesltd.backend.parser.dungeonprofile.DungeonProfileParseRecord.Streamer;
import uk.co.jackoftradesltd.backend.parser.dungeonprofile.DungeonProfileParseRecord.Tunnel;
import uk.co.jackoftradesltd.backend.parser.grammars.dungeonprofile.DungeonProfileGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.dungeonprofile.DungeonProfileLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests of {@link DungeonProfileParseRecord} as {@code DungeonProfileGrammar} writes it: the raw
 * text of each directive, with no conversion, which is what the record promises and what
 * {@code DungeonProfileAssembler} relies on. The record has no logic, so every test runs a few
 * lines of {@code dungeon_profile.txt} through the lexer and grammar and reads the record back,
 * without the assembler. The assembler's reading of the same text is pinned in
 * {@code DungeonProfileReaderTest} and the per-directive assembler tests.
 *
 * <p>The expected values come from the handlers {@code parse_profile_name} through
 * {@code parse_profile_alloc} in {@code generate.c} and from {@code struct cave_profile},
 * {@code struct tunnel_profile}, {@code struct streamer_profile} and {@code struct room_profile}
 * in {@code generate.h}: every directive after {@code name:} may come in any order, a repeated
 * single-valued directive assigns over the earlier one, a directive never read leaves the
 * {@code mem_zalloc}'d zero (here {@code null}, so the assembler can tell absent from zero), and
 * a {@code room:} line is appended to the end of the profile's room list.
 *
 * <p>Class DungeonProfileParseRecordTest coded on 261216, commented in full on 261216.
 *
 * @author Rowan Crowther
 */
class DungeonProfileParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, as {@code DungeonProfileReader} does
     * but without the assembler, and returns the raw records in file order.
     *
     * <p>Function records coded on 261216, commented in full on 261216.
     *
     * @param text the lines of a {@code dungeon_profile.txt}
     * @return the parse records, in file order
     */
    private static List<DungeonProfileParseRecord> records(String text) {
        DungeonProfileLexer lexer = new DungeonProfileLexer(CharStreams.fromString(text));
        DungeonProfileGrammar parser = new DungeonProfileGrammar(new CommonTokenStream(lexer));
        return parser.file().profiles;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261216, commented in full on 261216.
     *
     * @param text the lines of one profile
     * @return the only record in the text
     */
    private static DungeonProfileParseRecord record(String text) {
        List<DungeonProfileParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component, in the order C's handlers read the fields:
     * {@code block, rooms, unusual, rarity} for {@code params:}; {@code rnd, chg, con, pen, jct}
     * for {@code tunnel:}; {@code den, rng, mag, mc, qua, qc} for {@code streamer:}; and
     * {@code name, rating, height, width, level, pit, rarity, cutoff} for {@code room:}. Every
     * number differs from its neighbours, so a swapped pair of components shows.
     *
     * <p>Function everyDirectiveLandsInItsOwnComponentInCOrder coded on 261216, commented in full
     * on 261216.
     */
    @Test
    @DisplayName("every directive lands in its own component, in C's field order")
    void everyDirectiveLandsInItsOwnComponentInCOrder() {
        DungeonProfileParseRecord r = record(
                "name:classic\nparams:11:50:200:2\ntunnel:10:30:15:25:50\n"
                        + "streamer:5:2:3:90:4:40\nmin-level:7\nalloc:90\n"
                        + "room:large room:1:11:33:3:0:2:15\n");

        assertEquals(new DungeonProfileParseRecord("classic",
                new Params("11", "50", "200", "2"),
                new Tunnel("10", "30", "15", "25", "50", 3),
                new Streamer("5", "2", "3", "90", "4", "40", 4),
                "90", "7",
                List.of(new Room("large room", "1", "11", "33", "3", "0", "2", "15", 7)),
                1), r);
    }

    /**
     * A profile with only {@code name:} is a whole record, as C's {@code parse_profile_name} makes
     * one: the optional lines were never read, so they are {@code null} (C's zeros, which the
     * assembler supplies), and the room list is empty, not {@code null}.
     *
     * <p>Function aNameOnlyProfileCarriesTheAbsentValues coded on 261216, commented in full on
     * 261216.
     */
    @Test
    @DisplayName("a bare name: gives null directives and an empty room list")
    void aNameOnlyProfileCarriesTheAbsentValues() {
        DungeonProfileParseRecord r = record("name:town\n");

        assertEquals("town", r.profileName());
        assertNull(r.params());
        assertNull(r.tunnel());
        assertNull(r.streamer());
        assertNull(r.alloc());
        assertNull(r.minLevel());
        assertEquals(List.of(), r.rooms());
    }

    /**
     * The profile's {@code lineNo} is the line {@code name:} is on, for each record, and not the
     * first line of the file or the line of a later directive. {@code tunnel:}, {@code streamer:}
     * and {@code room:} carry their own line.
     *
     * <p>Function lineNumbersAreWhereEachDirectiveIs coded on 261216, commented in full on 261216.
     */
    @Test
    @DisplayName("line numbers are the line of name: and of each directive")
    void lineNumbersAreWhereEachDirectiveIs() {
        List<DungeonProfileParseRecord> all = records(
                "# a comment\n\nname:one\nparams:1:0:200:0\ntunnel:1:2:3:4:5\n"
                        + "name:two\nstreamer:1:1:0:0:0:0\nroom:large room:0:1:1:1:0:0:1\n");

        assertEquals(List.of("one", "two"),
                all.stream().map(DungeonProfileParseRecord::profileName).toList());
        assertEquals(List.of(3, 6), all.stream().map(DungeonProfileParseRecord::lineNo).toList());
        assertEquals(5, all.get(0).tunnel().lineNo());
        assertEquals(7, all.get(1).streamer().lineNo());
        assertEquals(8, all.get(1).rooms().getFirst().lineNo());
    }

    /**
     * Once {@code name:} has opened the profile, C's handlers accept the other directives in any
     * order, because each only reads {@code parser_priv}. The record is the same whichever order
     * the lines come in.
     *
     * <p>Function directivesMayComeInAnyOrder coded on 261216, commented in full on 261216.
     */
    @Test
    @DisplayName("directives after name: may come in any order")
    void directivesMayComeInAnyOrder() {
        DungeonProfileParseRecord r = record(
                "name:cavern\nalloc:10\nroom:large room:0:1:1:1:0:0:1\nmin-level:15\n"
                        + "params:1:0:200:0\n");

        assertEquals("10", r.alloc());
        assertEquals("15", r.minLevel());
        assertEquals(new Params("1", "0", "200", "0"), r.params());
        assertEquals(1, r.rooms().size());
    }

    /**
     * Rooms are kept in file order. C's {@code parse_profile_room} walks to the end of the list
     * and appends, and the room-picking loops in {@code gen-cave.c} take the first room that
     * builds, so the order is part of the data.
     *
     * <p>Function roomsKeepFileOrder coded on 261216, commented in full on 261216.
     */
    @Test
    @DisplayName("rooms are kept in file order, even when other directives sit between them")
    void roomsKeepFileOrder() {
        DungeonProfileParseRecord r = record(
                "name:classic\nroom:monster pit:0:11:33:5:1:2:8\nalloc:90\n"
                        + "room:monster nest:0:11:33:5:1:2:16\n"
                        + "room:Lesser vault:0:22:33:20:0:2:55\n");

        assertEquals(List.of("monster pit", "monster nest", "Lesser vault"),
                r.rooms().stream().map(Room::roomName).toList());
        assertEquals(List.of("8", "16", "55"), r.rooms().stream().map(Room::cutoff).toList());
    }

    /**
     * A repeated single-valued directive keeps the last line, as C's handlers assign over the
     * earlier value: {@code params:}, {@code tunnel:}, {@code streamer:}, {@code alloc:} and
     * {@code min-level:}.
     *
     * <p>Function aRepeatedSingleValuedDirectiveKeepsTheLastLine coded on 261216, commented in full
     * on 261216.
     */
    @Test
    @DisplayName("a repeated params:, tunnel:, streamer:, alloc: or min-level: keeps the last line")
    void aRepeatedSingleValuedDirectiveKeepsTheLastLine() {
        DungeonProfileParseRecord r = record(
                "name:x\nparams:1:1:1:1\nparams:2:2:2:2\ntunnel:1:1:1:1:1\ntunnel:2:2:2:2:2\n"
                        + "streamer:1:1:1:1:1:1\nstreamer:2:2:2:2:2:2\nalloc:1\nalloc:2\n"
                        + "min-level:1\nmin-level:2\n");

        assertEquals(new Params("2", "2", "2", "2"), r.params());
        assertEquals("2", r.tunnel().randomChance());
        assertEquals(5, r.tunnel().lineNo());
        assertEquals("2", r.streamer().density());
        assertEquals(7, r.streamer().lineNo());
        assertEquals("2", r.alloc());
        assertEquals("2", r.minLevel());
    }

    /**
     * Number text is not converted or checked here: a negative {@code alloc:} (the town, labyrinth
     * and moria profiles use {@code -1}, which keeps them out of the random draw in C's
     * {@code choose_profile} but lets its hard-coded tests select them), a hex value and a {@code pit} that is neither 0 nor 1 all reach the assembler as written.
     * C narrows {@code pit} with {@code == 1}, so a {@code 2} is false there; the record leaves
     * that to the assembler.
     *
     * <p>Function numberTextIsNotInterpreted coded on 261216, commented in full on 261216.
     */
    @Test
    @DisplayName("number text keeps its sign, radix prefix and out-of-range pit for the assembler")
    void numberTextIsNotInterpreted() {
        DungeonProfileParseRecord r = record(
                "name:town\nalloc:-1\nmin-level:0x0F\nroom:large room:0:1:1:1:2:0:1\n");

        assertEquals("-1", r.alloc());
        assertEquals("0x0F", r.minLevel());
        assertEquals("2", r.rooms().getFirst().pit());
    }

    /**
     * A room name may hold blanks and is kept whole: C reads it with {@code parser_getsym}, which
     * ends at the colon, and the real file names rooms such as {@code Greater vault}. Rooms belong
     * to the profile they follow, so a second profile starts with an empty list.
     *
     * <p>Function roomsBelongToTheProfileTheyFollow coded on 261216, commented in full on 261216.
     */
    @Test
    @DisplayName("a room name keeps its blanks, and rooms belong to the profile above them")
    void roomsBelongToTheProfileTheyFollow() {
        List<DungeonProfileParseRecord> all = records(
                "name:classic\nroom:Greater vault:0:44:66:35:0:0:100\nname:moria\nalloc:10\n");

        assertEquals(2, all.size());
        assertEquals(List.of("Greater vault"),
                all.get(0).rooms().stream().map(Room::roomName).toList());
        assertEquals(List.of(), all.get(1).rooms());
    }
}
