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

import java.util.List;

/**
 * One profile record as it comes off the parser, before any of it means anything.
 *
 * <p>This is the DTO stage of the {@code dungeon_profile.txt} pipeline: the grammar fills it,
 * {@link DungeonProfileAssembler} drains it. Every name and number read from the file is a
 * {@code String}, because the grammar deliberately does no conversion — a number that will not
 * parse, or a room name no builder answers to, should be reported as a data error naming its line,
 * not thrown as a parse error that abandons the file. The only {@code int} is {@code lineNo}, which
 * the grammar takes from the token. A {@code params:}, {@code tunnel:}, {@code streamer:},
 * {@code alloc:} or {@code min-level:} line the file leaves out is carried as {@code null}.
 *
 * <p>It corresponds to C's {@code struct cave_profile} ({@code generate.h}) at its half-built
 * stage, mid-parse, before {@code finish_parse_profile} ({@code generate.c}) flattens the linked
 * lists into arrays. Three of C's fields have no counterpart here: {@code next}, which the
 * {@link List} replaces; {@code builder}, the function pointer C resolves during the parse and the
 * assembler resolves afterwards; and {@code n_room_profiles}, which {@code finish_parse_profile}
 * counts from the room list and which is the size of {@link #rooms()} here. C's
 * {@code tunnel_profile} and {@code streamer_profile} each also carry a {@code name} that the
 * parser never sets, so {@link Tunnel} and {@link Streamer} leave it out.
 *
 * <p>Class DungeonProfileParseRecord coded before 261216, commented in full on 261216.
 *
 * @param profileName the profile's name, which must match a level builder
 * @param params      the layout parameters, or {@code null} if the file gave none
 * @param tunnel      the corridor chances, or {@code null} if the file gave none
 * @param streamer    the mineral-vein settings, or {@code null} if the file gave none
 * @param alloc       the selection weight, or {@code null} if the file gave none; the random
 *                    pick in {@code choose_profile} ({@code generate.c}) skips any weight of zero
 *                    or less, so only a positive weight puts the profile in the draw. The one
 *                    other meaningful value is {@code -1}, which keeps the profile out of the
 *                    random draw but lets the hard-coded tests in {@code choose_profile} select it
 *                    (the town, labyrinth and moria profiles); for any other profile {@code -1}
 *                    behaves as {@code 0}
 * @param minLevel    the shallowest usable depth, or {@code null} if the file gave none; at a
 *                    shallower depth the random pick skips the profile, but the hard-coded
 *                    labyrinth and moria tests apply their own depth rules and never read it
 * @param rooms       the rooms this profile may contain, in file order; never {@code null},
 *                    but empty for the profiles that build no rooms
 * @param lineNo      the source line the record starts on, for error messages
 * @author Rowan Crowther
 */
public record DungeonProfileParseRecord(String profileName,
                                        Params params,
                                        Tunnel tunnel,
                                        Streamer streamer,
                                        String alloc,
                                        String minLevel,
                                        List<Room> rooms,
                                        int lineNo) {

    /**
     * The {@code params:} line — how the level is laid out.
     *
     * <p>Maps to the {@code block_size}, {@code dun_rooms}, {@code dun_unusual} and
     * {@code max_rarity} fields of C's {@code struct cave_profile}.
     *
     * <p>Class Params coded before 261216, commented in full on 261216.
     *
     * @param blockSize the edge of the square block rooms are allocated in (C sets both the block
     *                  height and the block width to it), which sets how densely rooms can pack
     *                  and how many will fit
     * @param rooms     how many rooms to attempt, before the builder scales it to the level size
     * @param unusual   how strongly high-rarity rooms are penalized: each rarity step is won when
     *                  a roll from 0 up to (but not including) this value comes in below
     *                  {@code 50 + depth / 2}, so a higher value makes unusual rooms rarer
     * @param rarity    the highest room rarity this profile allows, which caps the rarity roll
     * @author Rowan Crowther
     */
    public record Params(String blockSize,
                         String rooms,
                         String unusual,
                         String rarity) {
    }
    
    /**
     * The {@code tunnel:} line — five percentage chances steering how corridors are dug.
     *
     * <p>Maps to C's {@code struct tunnel_profile}, whose fields are {@code rnd}, {@code chg},
     * {@code con}, {@code pen} and {@code jct}, in this order.
     *
     * <p>Class Tunnel coded before 261216, commented in full on 261216.
     *
     * @param randomChance             C's {@code rnd}: chance of digging in a random direction
     *                                 instead of towards the target
     * @param directionChangeChance    C's {@code chg}: chance of changing direction at a tunnel
     *                                 grid
     * @param continueChance           C's {@code con}, "chance of extra tunneling": the tunnel
     *                                 digger rolls 0-99 at each step, and a roll at or above this
     *                                 value lets it stop early once it is more than ten grids
     *                                 from its start, so a higher value means longer tunnels,
     *                                 not shorter ones
     * @param doorAtRoomEntranceChance C's {@code pen}: chance of a door where the tunnel pierces
     *                                 a room wall, given the wall allows one
     * @param junctionChance           C's {@code jct}: chance of a door at a tunnel junction; a
     *                                 failed roll then has a fifth of that chance of a trap
     *                                 instead
     * @param lineNo                   the source line, for error messages
     * @author Rowan Crowther
     */
    public record Tunnel(String randomChance,
                         String directionChangeChance,
                         String continueChance,
                         String doorAtRoomEntranceChance,
                         String junctionChance,
                         int lineNo) {
    }
    
    /**
     * The {@code streamer:} line — the magma and quartz veins running through the rock.
     *
     * <p>A streamer is drawn as a random walk that stops at the level edge; the first two fields
     * describe how wide a band of rock that walk turns to vein. Maps to C's
     * {@code struct streamer_profile}, whose fields are {@code den}, {@code rng}, {@code mag},
     * {@code mc}, {@code qua} and {@code qc}, in this order.
     *
     * <p>Class Streamer coded before 261216, commented in full on 261216.
     *
     * @param density                 C's {@code den}: how many nearby grids the walk tries to
     *                                turn to vein at each step; only grids that are still rock
     *                                change
     * @param range                   C's {@code rng}: how far from the walk those grids may lie
     * @param magmaStreamersPerLevel  how many magma streamers the level gets
     * @param magmaTreasureChance     reciprocal chance of treasure in magma: a grid holds treasure
     *                                with probability 1/this, so a larger number means rarer
     * @param quartzStreamersPerLevel how many quartz streamers the level gets
     * @param quartzTreasureChance    reciprocal chance of treasure in quartz, as above
     * @param lineNo                  the source line, for error messages
     * @author Rowan Crowther
     */
    public record Streamer(String density,
                           String range,
                           String magmaStreamersPerLevel,
                           String magmaTreasureChance,
                           String quartzStreamersPerLevel,
                           String quartzTreasureChance,
                           int lineNo) {
    }
    
    /**
     * One {@code room:} line — a room the enclosing profile may contain.
     *
     * <p>Order matters: the rooms are held in file order because each room-picking loop in
     * {@code gen-cave.c} walks them in that order, skips a room whose rarity is above the rarity
     * rolled or whose cutoff is at or below the roll, and keeps the first remaining room that
     * builds. A later room is therefore tried when an earlier one was skipped or failed to place,
     * whatever their cutoffs.
     *
     * <p>Maps to C's {@code struct room_profile}.
     *
     * <p>Class Room coded before 261216, commented in full on 261216.
     *
     * @param roomName the room's name, which must match a room builder
     * @param rating   selects between variants; used only by template rooms
     * @param height   the rows to reserve for the room, rounded up to whole blocks when the
     *                 builder claims block space
     * @param width    the columns to reserve for the room, rounded up the same way
     * @param level    the shallowest depth this room may appear at; at a shallower depth C
     *                 refuses to build it
     * @param pit      {@code "1"} if the room is a pit or nest — an int in the file, a bool in C
     *                 where only the value 1 gives true and any other number gives false, narrowed
     *                 by the assembler; a built pit counts against the level's pit limit
     * @param rarity   how unusual the room is, normally 0, 1 or 2
     * @param cutoff   the room is eligible if a 0-99 roll comes in under this
     * @param lineNo   the source line, for error messages
     * @author Rowan Crowther
     */
    public record Room(String roomName,
                       String rating,
                       String height,
                       String width,
                       String level,
                       String pit,
                       String rarity,
                       String cutoff, int lineNo) {
    }
}
