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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.RoomFlags;
import uk.co.jackoftradesltd.middle.cave.profiles.room.RoomTemplate;
import uk.co.jackoftradesltd.middle.cave.roombuilders.RoomType;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw, text-typed {@link RoomProfileParseRecord}s from {@code room_template.txt} into
 * typed {@link RoomTemplate}s — the port of the validation C spreads across
 * {@code parse_room_type}/{@code parse_room_rating}/{@code parse_room_height}/
 * {@code parse_room_width}/{@code parse_room_doors}/{@code parse_room_tval}/{@code parse_room_flags}/
 * {@code parse_room_d} in {@code generate.c}.
 *
 * <p>Every fault ends the load. C turns any {@code PARSE_ERROR_*} from this file into a start-up
 * failure ({@code quit("Cannot initialize room templates")}), and this class does the same by
 * logging the problem and throwing {@link DataFileParseException}. No record is ever skipped.
 *
 * <p>The number fields follow C's types. {@code type:}, {@code rows:}, {@code columns:} and
 * {@code doors:} are read as unsigned ({@code parser_getuint}), so a leading minus sign, including
 * {@code -0}, is refused. {@code rating:} is read as signed ({@code parser_getint}). All five are
 * then stored in a {@code uint8_t} in {@code struct room_template}, so each is reduced modulo 256:
 * {@code type:257} is stored as 1 and {@code rating:-1} as 255. For {@code rows:} and
 * {@code columns:} the wrap comes first and the size cap is tested on the wrapped value, as in
 * C, so {@code columns:289} is stored as 33 and passes.
 *
 * <p>The shape of the layout is not checked. C's {@code parse_room_d} appends every {@code D:} line
 * to one buffer with no test against {@code rows:} or {@code columns:}, so a ragged layout, or a
 * number of lines that differs from {@code rows:}, loads here too.
 *
 * <p>A template with no {@code D:} line at all is refused, which C does not do. C loads it with a
 * null {@code text}, and {@code build_room_template} in {@code gen-room.c} reads through that null
 * when it builds the room, if the stored row count is above 0. With a row count of 0 C does not
 * read it and does not crash. The refusal here covers both, because a template with no layout
 * describes no room (accepted deviation, 2026-12-22).
 *
 * <p>Class RoomProfileAssembler coded before 260915, commented in full on 261222, updated on 261105
 * for the removal of the soft-error path and on 261222 for the missing layout.
 *
 * @author Rowan Crowther
 */
public class RoomProfileAssembler implements Assembler<RoomProfileParseRecord, List<RoomTemplate>> {
    /**
     * Logs each fault at {@code fatal} level just before the {@link DataFileParseException} that
     * ends the load is thrown.
     *
     * <p>Field logger coded before 260915, commented in full on 261029.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Validates and converts every record, checking the directives of each in a fixed order:
     * {@code type:}, {@code rating:}, {@code rows:}, {@code columns:}, {@code doors:}, {@code tval:},
     * {@code flags:}, then the presence of a {@code D:} line. The first fault in that order throws
     * {@link DataFileParseException}, naming the record's {@code name:} line and the file.
     *
     * <p>C runs one handler per line in file order, so it names the first bad line in the file, by
     * that line's own number. With {@code tval:bogus} above {@code rows:99}, C stops at the
     * {@code tval:} line and this method reports the row count. The load stops either way. The
     * difference is parked in {@code docs/Parked.md}, with the move to one {@code Directive} per line.
     *
     * <p>The faults are:
     * <ul>
     *     <li>a leading minus sign on {@code type:}, {@code rows:}, {@code columns:} or
     *     {@code doors:};</li>
     *     <li>a wrapped {@code rows:} above 11 or a wrapped {@code columns:} above 33, the caps of
     *     the {@code "room template"} builder ({@link RoomType#TEMPLATE}); zero is allowed;</li>
     *     <li>a {@code tval:} that resolves to no tval. The numbers 0 to 35 and the name
     *     {@code none} are all valid, and 0 and {@code none} give {@link TValue#TV_NONE}. A
     *     constant's identifier such as {@code drag_armor} resolves here and not in C, the accepted
     *     deviation of {@link TValue#fromName(String)};</li>
     *     <li>a {@code flags:} name that is not {@code FEW_ENTRANCES} or {@code MAX}. {@code NONE}
     *     is refused too: it is the sentinel at index 0 of C's {@code room_flags[]} table, and
     *     {@code lookup_flag} starts its search past it. The match is case-sensitive, and the
     *     first bad name is the fault, as C stops at the first name {@code grab_flag} rejects;</li>
     *     <li>no {@code D:} line in the record, whatever {@code rows:} says. C loads this one; see
     *     the class comment.</li>
     * </ul>
     *
     * <p>Any other directive left out of a record takes C's zeroed value: 0 for {@code type:},
     * {@code rating:}, {@code rows:}, {@code columns:} and {@code doors:}, {@code TV_NONE} for
     * {@code tval:}, and no flags. A repeated directive reaches this method as its last
     * text only, so an earlier value that C would have refused is not seen; that is parked in
     * {@code docs/Parked.md}.
     *
     * <p>The result is in reverse file order. C's {@code parse_room_name} points each new template
     * at the previous head, so {@code room_templates} runs from the last template in the file to
     * the first, and {@code addFirst} gives the same order here.
     *
     * <p>Function assemble coded before 260915, updated on 261029 for the fatal contract and the
     * {@code uint8_t} wrap and on 261222 for the missing layout, commented in full on 261222.
     *
     * @param records  the raw parse records to assemble, in file order
     * @param filename the file the records came from, named in each failure message
     * @return the templates, in reverse file order
     * @throws DataFileParseException if any record has a fault listed above, or a number that
     *                                {@link ParseUtils#parseIntString} cannot read
     */
    @Override
    public List<RoomTemplate> assemble(@NotNull List<RoomProfileParseRecord> records,
                                    String filename) {
        List<RoomTemplate> profiles = new ArrayList<>();

        for (RoomProfileParseRecord record : records) {
            int line = record.profileLineNo();
            String name = record.profileName();
            // Every directive after name: is optional in the grammar, so each null guard below is
            // reachable, and the default it leaves is C's zeroed template (parse_room_name uses
            // mem_zalloc): 0 for every number, rating included, and TV_NONE for the tval.
            int type = 0;
            if (record.type() != null) {
                if (ParseUtils.minusFound(record.type())) {
                    throw createError(line, filename, "an illegal negative type value: ", record.type());
                }
                type = ParseUtils.parseIntString("Room profile", record.type(), line, filename, "type");
            }
            type = Math.floorMod(type, 256);
            int rating = 0;
            if (record.rating() != null) {
                rating = ParseUtils.parseIntString("Room profile", record.rating(), line, filename, "rating");
            }
            rating = Math.floorMod(rating, 256);
            int rows = 0;
            if (record.rows() != null) {
                if (ParseUtils.minusFound(record.rows())) {
                    throw createError(line, filename, "an illegal negative row value: ", record.rows());
                }
                rows = ParseUtils.parseIntString("Room profile", record.rows(), line, filename, "rows");
                // C stores the value in a uint8_t before it tests it, so the wrap comes first.
                rows = Math.floorMod(rows, 256);
                // Mirrors C's parse_room_height, which rejects a template taller than
                // room_builders["room template"].max_height (PARSE_ERROR_VAULT_TOO_BIG).
                // RoomType.TEMPLATE carries that same bound (11), read from list-rooms.h.
                if (rows > RoomType.TEMPLATE.getMaxHeight()) {
                    throw createError(line, filename, "an illegal row count value (outside room template size) ", record.rows());
                }
            }
            int columns = 0;
            if (record.columns() != null) {
                if (ParseUtils.minusFound(record.columns())) {
                    throw createError(line, filename, "an illegal negative column value: ", record.columns());
                }
                columns = ParseUtils.parseIntString("Room profile", record.columns(), line, filename, "columns");
                columns = Math.floorMod(columns, 256);
                // Mirrors C's parse_room_width against the same room_builders entry (max_width 33).
                if (columns > RoomType.TEMPLATE.getMaxWidth()) {
                    throw createError(line, filename, "an illegal column count value (outside room template size) ", record.columns());
                }
            }
            int doors = 0;
            if (record.doors() != null) {
                if (ParseUtils.minusFound(record.doors())) {
                    throw createError(line, filename, "an illegal negative doors value: ", record.doors());
                }
                doors = ParseUtils.parseIntString("Room profile", record.doors(), line, filename, "doors");
            }
            doors = Math.floorMod(doors, 256);
            // tval: is text in the data — numeric ("0") or a name ("rod", "wand", ...).
            // TValue.fromName tries a number first and then a name, as C's tval_find_idx does, and
            // its null is C's -1: the text resolves to no tval. "0" and "none" are TV_NONE, not null.
            TValue tValue = TValue.TV_NONE;
            String tValStr = record.tval();
            if (tValStr != null) {
                tValue = TValue.fromName(tValStr);
                if (tValue == null) {
                    throw createError(line, filename, "an illegal tValue value: ", record.tval());
                }
            }
            // flags: is optional (many records have none) and repeatable, so record.flags() is
            // empty rather than null when there's nothing to set, and holds every flags: line's
            // names in file order when there are several. The first bad flag
            // name ends the load, as in C, where parse_room_flags stops at the first name
            // grab_flag rejects. The match is case-sensitive, as C's streq is.
            Flag<RoomFlags> roomFlags = new Flag<>(RoomFlags.class);
            for (String flag : record.flags()) {
                if (!roomFlags.grab(flag, RoomFlags::lookupNoSentinel)) {
                    throw createError(line, filename, "an illegal room flag value: ", flag);
                }
            }
            if (record.roomMap().isEmpty()) {
                throw createError(line, filename, "no map 'D:' lines", "");
            }
            // Straight concatenation with no separator, matching C's parse_room_d, which
            // string_appends each D: line onto the same buffer with nothing between them; row
            // boundaries are re-derived from rows/columns rather than stored in the text itself.
            StringBuilder sb = new StringBuilder();
            for (String mapLine : record.roomMap()) {
                sb.append(mapLine);
            }
            List<String> map = new ArrayList<>(record.roomMap());
            String mapText = sb.toString();

            profiles.addFirst(new RoomTemplate(name, mapText, map, roomFlags, type, rating, rows,
                    columns, doors, tValue));
        }

        return profiles;
    }
    
    /**
     * Builds the exception for one fault and logs its message at {@code fatal} level. It does not
     * throw: the caller does, so the compiler sees that the branch ends there.
     *
     * <p>The message reads {@code Room profile starting at line: <line> of file: <filename> has
     * <prefix><suffix>}, with nothing added between the last two, so a {@code prefix} followed by text
     * carries its own trailing space.
     *
     * <p>Function createError coded before 261222, commented in full on 261222.
     *
     * @param line     the line of the record's {@code name:} directive
     * @param filename the file the record came from
     * @param prefix   what is wrong, ending in a space if {@code suffix} has text
     * @param suffix   the offending text, as written in the file, or empty if the fault is something
     *                 missing
     * @return the exception for the caller to throw
     */
    private DataFileParseException createError(int line, String filename, String prefix, String suffix) {
        String message = "Room profile starting at line: " + line + " of file: " + filename + " has " +
                prefix + suffix;
        logger.fatal(message);
        return new DataFileParseException(message);
    }
}
