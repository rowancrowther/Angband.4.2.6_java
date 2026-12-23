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
import uk.co.jackoftradesltd.backend.parser.world.WorldAssembler;
import uk.co.jackoftradesltd.backend.parser.world.WorldParseRecord;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.cave.World;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link WorldAssembler}, driven from hand-built {@link WorldParseRecord}s. The
 * expected values come from {@code parse_world_level} in {@code init.c} and the {@code int} branch of
 * {@code parser_parse} in {@code parser.c}. What a whole file loads as is covered through the reader by
 * {@link WorldReaderTest}.
 *
 * <p>Test class WorldAssemblerTest coded on 261223, commented in full on 261223, updated on 261223
 * for the parse record holding its line number as an {@code int}.
 *
 * @author Rowan Crowther
 */
class WorldAssemblerTest {

    /**
     * C refuses a depth with no digits with {@code PARSE_ERROR_NOT_NUMBER} ({@code parser_parse} in
     * {@code parser.c}), and {@code print_error} in {@code datafile.c} names the file and the line. The
     * bad record is the second of two and sits on line 7, so a line taken from the wrong record, or
     * counted from the list, would show. The wording is {@code ParseUtils.parseIntString}'s.
     *
     * <p>Function aDepthWithNoDigitsNamesTheLineOnItsOwnRecordAsInC coded on 261223, commented in full
     * on 261223.
     */
    @Test
    void aDepthWithNoDigitsNamesTheLineOnItsOwnRecordAsInC() {
        List<WorldParseRecord> records = List.of(
                new WorldParseRecord("0", "Town", "None", "Deep", 4),
                new WorldParseRecord("abc", "Deep", "Town", "None", 7));

        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> new WorldAssembler().assemble(records, "world.txt"));

        assertEquals("World beginning at line: 7 of file: world.txt has an invalid level number value: abc",
                thrown.getMessage());
    }

    /**
     * C appends each level to the end of the {@code world} list and copies the depth and the three names.
     * {@code "None"} is kept as text, the port's deliberate difference from C's {@code NULL}. The numbers
     * run downwards here so that a list sorted by level number would show.
     *
     * <p>Function levelsKeepFileOrderAndEveryField coded on 261223, commented in full on 261223.
     */
    @Test
    void levelsKeepFileOrderAndEveryField() {
        List<World> worlds = assemble(
                new WorldParseRecord("1", "Angband 1", "Town", "None", 4),
                new WorldParseRecord("0", "Town", "None", "Angband 1", 5));

        assertEquals(List.of(
                new World(1, "Angband 1", "Town", "None"),
                new World(0, "Town", "None", "Angband 1")), worlds);
    }

    /**
     * No {@code level:} line leaves C's {@code world} list {@code NULL}.
     *
     * <p>Function noRecordsGiveNoLevels coded on 261223, commented in full on 261223.
     */
    @Test
    void noRecordsGiveNoLevels() {
        assertTrue(assemble().isEmpty());
    }

    /**
     * {@code parse_world_level} has no duplicate test, so a repeated line gives two levels.
     *
     * <p>Function aRepeatedLevelIsKeptTwiceAsInC coded on 261223, commented in full on 261223.
     */
    @Test
    void aRepeatedLevelIsKeptTwiceAsInC() {
        WorldParseRecord town = new WorldParseRecord("0", "Town", "None", "None", 4);

        assertEquals(2, assemble(town, town).size());
    }

    /**
     * The depth is {@code strtol(tok, &z, 0)}: the base comes from the prefix, a sign is taken, and text
     * after the digits is ignored because C only tests that something was read.
     *
     * <p>Function theDepthIsReadAsStrtolReadsItInBaseZero coded on 261223, commented in full on 261223.
     */
    @Test
    void theDepthIsReadAsStrtolReadsItInBaseZero() {
        assertEquals(127, depthOf("127"));
        assertEquals(16, depthOf("0x10"));
        assertEquals(8, depthOf("010"));
        assertEquals(0, depthOf("08"));
        assertEquals(0, depthOf("0x"));
        assertEquals(5, depthOf("+5"));
        assertEquals(-1, depthOf("-1"));
        assertEquals(12, depthOf("12abc"));
    }

    /**
     * The ends of the {@code int} range load unchanged. One past either end is clamped, an accepted
     * deviation from C.
     *
     * <p>Function theDepthIsClampedToTheIntRange coded on 261223, commented in full on 261223.
     */
    @Test
    void theDepthIsClampedToTheIntRange() {
        assertEquals(Integer.MAX_VALUE, depthOf("2147483647"));
        assertEquals(Integer.MAX_VALUE, depthOf("2147483648"));
        assertEquals(Integer.MIN_VALUE, depthOf("-2147483648"));
        assertEquals(Integer.MIN_VALUE, depthOf("-2147483649"));
    }

    /**
     * A lone sign leaves {@code strtol} no digit, which is {@code PARSE_ERROR_NOT_NUMBER} in C.
     *
     * <p>Function aDepthOfALoneSignIsRefusedAsInC coded on 261223, commented in full on 261223.
     */
    @Test
    void aDepthOfALoneSignIsRefusedAsInC() {
        assertThrows(DataFileParseException.class, () -> depthOf("-"));
        assertThrows(DataFileParseException.class, () -> depthOf("+"));
    }

    private static List<World> assemble(WorldParseRecord... records) {
        return new WorldAssembler().assemble(List.of(records), "world.txt");
    }

    private static int depthOf(String text) {
        return assemble(new WorldParseRecord(text, "Town", "None", "None", 4)).get(0).levelNumber();
    }
}
