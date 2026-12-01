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

package uk.co.jackoftradesltd.middle.cave;

import uk.co.jackoftradesltd.middle.player.Player;

/**
 * Dungeon-level generation — the port of C's {@code generate.c}.
 *
 * <p>Prepares the level the player is about to enter, either by reloading the stored level for
 * that depth (when levels persist or an arena is in play, and one has been stored) or by building
 * a new one: picking a generation profile, laying out the cave and populating it. Once the port is
 * complete, the game loop will call in here whenever a new level is requested, and the game-entry
 * code will call in when no level exists yet. Static methods, matching C's globals-driven
 * generator.
 *
 * <p><b>Status:</b> a stub landed to unblock the game loop; the generator itself is a later, large
 * piece of work ({@code gen-cave.c} / {@code gen-room.c}).
 *
 * <p>Class Generate coded before 261127.
 *
 * @author Rowan Crowther
 */
public class Generate {
    /**
     * The player the level is being generated for, held while a generation pass runs.
     *
     * <p>Field player coded before 261127.
     */
    private static Player player;

    /**
     * Prepare and install the next dungeon level for the player, by generating or reloading it —
     * the port of C's {@code prepare_next_level}. Once the port is complete it will be called from
     * the game loop when {@code upkeep.generateLevel} is set, and from the game-entry code when no
     * level exists yet. It will first deal with the outgoing level: when levels persist
     * ({@code birth_levels_persist}, or an arena is in play) it stores that level and its known
     * copy, except for an arena; otherwise it saves the town if it is not already stored, then
     * does the artifact bookkeeping for every artifact lying on the old level, marking it as
     * created (and, for a known artifact or under {@code birth_lose_arts}, as lost to the
     * character's history), before freeing the known cave and clearing the old one. It will then
     * install the stored level for the new depth when levels persist and one has been stored, and
     * a freshly built one otherwise, and finally make the town known to the player.
     *
     * <p><b>Stub:</b> not yet implemented — records the player but builds no level yet.
     *
     * <p>Function prepareNextLevel coded before 261127.
     *
     * @param player the player the new level is being prepared for
     */
    public static void prepareNextLevel(Player player) {
        Generate.player = player;

        // Stub method TODO: implement
    }
}
