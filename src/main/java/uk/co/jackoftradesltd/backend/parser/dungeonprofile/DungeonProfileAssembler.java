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

package uk.co.jackoftradesltd.backend.parser.dungeonprofile;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.cave.chunkbuilders.BuilderType;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.CaveProfile;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.RoomProfile;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.StreamerProfile;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.TunnelProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns parsed {@code dungeon_profile.txt} records into the {@link CaveProfile}s the level
 * generator selects between.
 *
 * <p>This is where the file stops being text: the profile name is resolved to a
 * {@link BuilderType}, every number is narrowed from {@code String} to {@code int}, and the
 * three sub-records are handed to {@link TunnelAssembler}, {@link StreamerAssembler} and
 * {@link RoomAssembler}. C does the same work inside the seven {@code parse_profile_*} callbacks
 * in {@code generate.c}, registered by {@code init_parse_profile}: {@code parse_profile_name}
 * looks the name up in {@code cave_builders[]}, and the others read each field with
 * {@code parser_getint}, which is {@code strtol} in base 0.
 *
 * <p><strong>Failure stops the load, as in C.</strong> An unknown profile name
 * ({@code PARSE_ERROR_NO_BUILDER_FOUND} in C), a room name that matches no room builder
 * ({@code PARSE_ERROR_NO_ROOM_FOUND}, found in {@link RoomAssembler}) or a number with no leading
 * digits ({@code PARSE_ERROR_NOT_NUMBER}) throws a {@link DataFileParseException}, where C's
 * {@code print_error} quits; nothing is skipped and no partial list is returned. The one
 * difference is which message comes first when a profile has more than one fault: C stops at the
 * first bad line in file order, and this stops at the first bad field in the order
 * {@code assemble} checks them (name, {@code params:}, {@code tunnel:}, {@code streamer:},
 * {@code room:}, {@code min-level:}, {@code alloc:}). The load fails either way.
 *
 * <p>{@code finish_parse_profile}'s list-building is here too: C prepends each record and then
 * fills {@code cave_profiles} from the far end, so the array is in file order, which is the order
 * of the returned list.
 *
 * <p>A directive repeated inside one profile never reaches this class twice: the grammar keeps the
 * last {@code params:}, {@code tunnel:}, {@code streamer:}, {@code min-level:} or {@code alloc:}
 * line, as C's callbacks overwrite the field each time they run. Only {@code room:} lines
 * accumulate, as C appends them to the tail of the profile's room list.
 *
 * <p>Accepted deviation, from {@link ParseUtils}: a figure too big for an {@code int} is clamped
 * where C keeps the low 32 bits, so {@code alloc:99999999999} is 2147483647 here and 1215752191
 * in C. No shipped figure is near the limit.
 *
 * <p>Class DungeonProfileAssembler coded before 260915, commented in full on 261216.
 *
 * @author Rowan Crowther
 */
public class DungeonProfileAssembler implements Assembler<DungeonProfileParseRecord, List<CaveProfile>> {
    /**
     * Receives the fatal message for an unknown profile name before the
     * {@link DataFileParseException} is thrown. The number errors are logged by
     * {@link ParseUtils} under its own name. C has no counterpart: it reports through
     * {@code print_error} in {@code datafile.c} and quits.
     *
     * <p>Field logger coded before 260915, commented in full on 261023.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assemble every parsed profile record in file order, as C's {@code parse_profile_*}
     * callbacks and {@code finish_parse_profile} in {@code generate.c} build
     * {@code cave_profiles}.
     *
     * <p>The name must match a {@link BuilderType} exactly, case and spaces included
     * ({@code "hard centre"}), as C's {@code streq} against {@code cave_builders[]} does. The
     * {@code params:}, {@code min-level:} and {@code alloc:} numbers are read by
     * {@link ParseUtils#parseIntString(String, String, int, String, String, int)} in base 0, as
     * {@code parser_getint} reads them, so {@code 010} is 8 and {@code 08} is 0.
     *
     * <p>A line the file leaves out reads as 0, which is what C's {@code mem_zalloc} in
     * {@code parse_profile_name} leaves in the field: no {@code params:} line gives a block size,
     * room count, unusualness and rarity of 0, and no {@code min-level:} or {@code alloc:} line
     * gives 0 (and with {@code alloc} 0 the profile is never picked). {@code tunnel:} and
     * {@code streamer:} are the same: C embeds those as structs, which {@code mem_zalloc} leaves
     * zeroed, so a profile with no such line gets a {@link TunnelProfile} or {@link StreamerProfile}
     * with every field 0. A profile built here never carries a {@code null} for either.
     *
     * <p>A {@code tunnel:} or {@code streamer:} line that is there is wrapped in a one-element list
     * because the shared {@link Assembler} interface takes a list; {@link TunnelAssembler} and
     * {@link StreamerAssembler} reject any other size. The rooms go to {@link RoomAssembler} as
     * they are, in file order, and a profile with none gets an empty list where C has
     * {@code n_room_profiles} 0 and a {@code NULL} array.
     *
     * <p>A profile's {@code name} is not stored: {@link CaveProfile#getName()} answers from the
     * {@link BuilderType}, whose name is the exact text matched here, so C's {@code c->name} and the
     * builder cannot disagree. A fault in the name, {@code params:}, {@code min-level:} or
     * {@code alloc:} is reported at the line the profile's {@code name:} line is on; a fault in a
     * {@code tunnel:}, {@code streamer:} or {@code room:} line is reported at that line, because
     * the sub-assemblers use the line each record carries.
     *
     * <p>Function assemble coded before 260915, commented in full on 261216.
     *
     * @param records  the parsed profile records, in file order
     * @param filename the file being read, for the error messages
     * @return the assembled profiles, in file order, one for each record
     * @throws DataFileParseException if a profile name matches no builder, or a number, here or in
     *                                a sub-record, has no leading digits
     */
    @Override
    public List<CaveProfile> assemble(@NotNull List<DungeonProfileParseRecord> records,
                                      String filename) {
        List<CaveProfile> caveProfiles = new ArrayList<>();

        for (DungeonProfileParseRecord record : records) {
            int line = record.lineNo();
            // Exact match, as streq is in C: "Town" and "classic " find no builder and stop the load.
            BuilderType builderType = BuilderType.fromName(record.profileName());
            if (builderType == null) {
                throw createError("an invalid builder type value: ", line, filename, record.profileName());
            }
            int blockSize;
            int rooms;
            int unusual;
            int rarity;
            // No params: line leaves the four numbers at the 0 that mem_zalloc gives C's record.
            if (record.params() == null) {
                blockSize = 0;
                rooms = 0;
                unusual = 0;
                rarity = 0;
            } else {
                // The trailing 0 is the value for empty text, not a radix: text that is there is read
                // in base 0 (strtol), so 010 is 8, and text with no leading digits stops the load.
                blockSize = ParseUtils.parseIntString("Dungeon profile", record.params().blockSize(), line, filename, "block size", 0);
                rooms = ParseUtils.parseIntString("Dungeon profile", record.params().rooms(), line, filename, "rooms", 0);
                unusual = ParseUtils.parseIntString("Dungeon profile", record.params().unusual(), line, filename, "unusual", 0);
                rarity = ParseUtils.parseIntString("Dungeon profile", record.params().rarity(), line, filename, "rarity", 0);
            }
            // C embeds tun and str in the profile by value, so a missing tunnel: or streamer: line
            // leaves them zeroed rather than absent. Both therefore get an all-zero profile, never null.
            TunnelProfile tunnelProfile;
            if (record.tunnel() != null) {
                List<DungeonProfileParseRecord.Tunnel> tunnelProfiles = new ArrayList<>();
                tunnelProfiles.add(record.tunnel());
                tunnelProfile = new TunnelAssembler().assemble(tunnelProfiles, filename);
            } else {
                tunnelProfile = new TunnelProfile(0, 0, 0, 0, 0);
            }
            StreamerProfile streamerProfile;
            if (record.streamer() != null) {
                List<DungeonProfileParseRecord.Streamer> streamers = new ArrayList<>();
                streamers.add(record.streamer());
                streamerProfile = new StreamerAssembler().assemble(streamers, filename);
            } else {
                streamerProfile = new StreamerProfile(0, 0, 0, 0, 0, 0);
            }
            List<RoomProfile> roomProfiles = new RoomAssembler().assemble(record.rooms(), filename);
            int minLevel = record.minLevel() == null ? 0 : ParseUtils.parseIntString("Dungeon profile", record.minLevel(), line, filename, "min level", 0);
            int alloc = record.alloc() == null ? 0 : ParseUtils.parseIntString("Dungeon profile", record.alloc(), line, filename, "allocation", 0);
            
            caveProfiles.add(new CaveProfile(builderType, blockSize, rooms, unusual,
                    rarity, tunnelProfile, streamerProfile, roomProfiles, minLevel,
                    alloc));
        }

        return caveProfiles;
    }

    /**
     * Log a fatal message for a profile record and build the exception that stops the load.
     *
     * <p>The message reads {@code Dungeon profile starting at line: N of file: F has <errorType><value>}.
     * The line is the line the record starts on, which is its {@code name:} line, not the line of
     * the offending field. The caller throws the result, so the stack trace points at the check that
     * failed. C has no counterpart: it reports the failure through {@code print_error} in
     * {@code datafile.c} and quits, and the only failure reported here is a profile name that
     * matches no builder ({@code PARSE_ERROR_NO_BUILDER_FOUND}).
     *
     * <p>Function createError coded before 261216, commented in full on 261216.
     *
     * @param errorType the fault, ending where the offending text begins ({@code "an invalid builder
     *                  type value: "})
     * @param line      the line the profile record starts on
     * @param filename  the file being read
     * @param value     the offending text, quoted back to the reader
     * @return the exception to throw, already logged
     */
    private static DataFileParseException createError(String errorType, int line, String filename, String value) {
        String msg = "Dungeon profile starting at line: "  + line + " of file: " + filename +
                " has " + errorType + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}
