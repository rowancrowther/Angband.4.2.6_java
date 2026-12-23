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

package uk.co.jackoftradesltd.backend.parser.world;

import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.cave.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link WorldParseRecord}s from {@code world.txt} into {@link World} level
 * objects — Java port of {@code parse_world_level} in {@code src/init.c}. It does no interpretation
 * of the {@code up} and {@code down} fields: C's {@code streq(up, "None") ? NULL : ...} (and the
 * equivalent for {@code down}) is deliberately <em>not</em> mirrored, so the literal string
 * {@code "None"} passes through unchanged and a level with no level above or below it carries
 * {@code "None"} in {@link World#prevLevel()} or {@link World#nextLevel()}, never {@code null}.
 * {@code WorldDataLoader} is where the sentinel is tested, when it checks that every named neighbour
 * exists.
 *
 * <p>C links each {@code struct level} onto the end of the global {@code world} list as its line is
 * parsed, so the list is in file order. The list returned here is in the same order. Neither side
 * refuses a repeated level number or name at this stage, and neither checks the neighbour names here:
 * C does that afterwards in {@code finish_parse_world}.
 *
 * <p>The level number is the one value parsed as an integer, and the one value that can be refused
 * here. It is read in base 0 by {@code ParseUtils.parseIntString} as C's {@code strtol} reads it
 * ({@code 0x10} is 16, {@code 010} is 8). A figure outside the {@code int} range differs from C, which
 * keeps the low 32 bits ({@code 3000000000} becomes -1294967296): here it is clamped to the range
 * (2147483647), an accepted deviation. One with no digits ({@code abc}, which the lexer lets through as
 * a run of hex letters) makes that method throw a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} naming the line and the file,
 * where C stops with {@code PARSE_ERROR_NOT_NUMBER}. The three names are taken as they are.
 *
 * <p>Class WorldAssembler coded before 260915, commented in full on 261014, updated on 261105 for the
 * removal of the soft-error path, on 261124 for the base 0 level number, and on 261223 for the level
 * number being refused here and no longer in {@code WorldReader}, and for the clamp being marked as a
 * deviation from C. Checked against {@code parse_world_level} and the list order noted on 261223.
 *
 * @author Rowan Crowther
 */
public class WorldAssembler
        implements Assembler<WorldParseRecord, List<World>> {
    /**
     * Builds one {@link World} from each {@link WorldParseRecord}, in file order. The {@code up} and
     * {@code down} text, including {@code "None"}, is copied into the {@link World} as it was read. The
     * level number is read in base 0 and, as with {@code strtol}, anything after its leading digits is
     * ignored ({@code 12abc} is 12, {@code 08} is 0). The first level number with no digits ends the
     * load, and no list is returned.
     *
     * <p>Function assemble coded before 260915, commented in full on 261014, updated on 261223 for the
     * record's line number reaching the message of a refused level number.
     *
     * @param records  the parse records, one per {@code level:} line, in file order
     * @param filename the file being read, for the message of a level number with no digits
     * @return the levels, one per record, in the same order; empty if there are no records
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if a level number has no
     *                                                                     digits
     */
    @Override
    public List<World> assemble(@NotNull List<WorldParseRecord> records,
                                    String filename) {
        List<World> results = new ArrayList<>();
        for (WorldParseRecord record : records) {
            int line = Integer.parseInt(record.getLineNumber());
            int levelNumber = ParseUtils.parseIntString("World", record.getLevelNumber(), line, filename, "level number");
            String levelName = record.getLevelName();
            // C stores NULL for "None" here. The text is kept on purpose: WorldDataLoader.loadWorld
            // compares with "None" when it checks that each neighbour exists.
            String up = record.getUp();
            String down = record.getDown();

            results.add(new World(levelNumber, levelName, up, down));
        }

        return results;
    }
}