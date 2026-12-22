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

import java.util.List;

/**
 * One raw room record straight out of {@link uk.co.jackoftradesltd.backend.parser.grammars.roomprofiler.RoomProfileGrammar}
 * — everything the grammar could pull out of a {@code room_template.txt} entry, still in its
 * as-written text form. Numeric fields ({@code type}, {@code rating}, {@code rows}, {@code columns},
 * {@code doors}) are kept as {@link String} rather than parsed here, because parsing and validating
 * them is {@link RoomProfileAssembler}'s job, not the grammar's; this record is the boundary between
 * "the file parsed" and "the file makes sense".
 *
 * <p>C has no such stage. Each {@code parse_room_*} handler in {@code generate.c} converts its line
 * and writes straight into a {@code struct room_template} ({@code generate.h}). The Java counterpart
 * of that struct is {@link uk.co.jackoftradesltd.middle.cave.profiles.room.RoomTemplate}, which the
 * assembler builds from this record. The line numbers have no field in the struct.
 *
 * <p>{@code tval} is likewise left as text: the data uses both numeric ({@code "0"}) and word
 * ({@code "rod"}, {@code "wand"}, ...) forms, and resolving either to a {@code TValue} is also the
 * assembler's job.
 *
 * <p>Every directive after {@code name:} is optional in the grammar. An absent {@code type},
 * {@code rating}, {@code rows}, {@code columns}, {@code doors} or {@code tval} is {@code null}, and
 * the assembler reads that as C's zero. A repeated one holds its last text only, so an earlier
 * value is never checked, where C checks each line as it is read (parked in
 * {@code docs/Parked.md}).
 *
 * <p>{@code flags} and {@code roomMap} are never {@code null}: an absent {@code flags:} or
 * {@code D:} directive leaves an empty list, and repeated lines add to the list in file order.
 *
 * <p>Record RoomProfileParseRecord coded before 261222, commented in full on 261222.
 *
 * @param profileName  the room's name, from {@code name:}
 * @param type          the room's type, as written after {@code type:}; {@code null} if absent
 * @param rating        the room's rating, as written after {@code rating:}; {@code null} if absent
 * @param rows          the row count, as written after {@code rows:}; {@code null} if absent
 * @param columns       the column count, as written after {@code columns:}; {@code null} if absent
 * @param doors         the door count, as written after {@code doors:}; {@code null} if absent
 * @param tval          the tval text from {@code tval:}, numeric or a name, with leading colons
 *                      skipped and the text cut at the next colon, so {@code tval:rod:junk} gives
 *                      {@code rod}; {@code null} if absent
 * @param flags         the flag names from {@code flags:}, in file order; empty if the directive
 *                      was absent
 * @param roomMap       the room layout, one string per {@code D:} line, in file order
 * @param profileLineNo the source line of this record's {@code name:} directive
 * @param roomMapLineNo the source line of this record's first {@code D:} line; {@code -1} if the
 *                      record has no {@code D:} line
 * @author Rowan Crowther
 */
public record RoomProfileParseRecord(String profileName,
                                     String type,
                                     String rating,
                                     String rows,
                                     String columns,
                                     String doors,
                                     String tval,
                                     List<String> flags,
                                     List<String> roomMap,
                                     int profileLineNo,
                                     int roomMapLineNo) {
}
