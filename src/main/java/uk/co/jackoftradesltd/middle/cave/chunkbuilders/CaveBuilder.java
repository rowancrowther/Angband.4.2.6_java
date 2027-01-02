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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.middle.cave.chunkbuilders;

import uk.co.jackoftradesltd.middle.cave.Chunk;
import uk.co.jackoftradesltd.middle.player.Player;

/**
 * A level builder — the port of C's {@code cave_builder} function pointer.
 *
 * <p>Each implementation lays out one whole dungeon level in its own style (town, cavern,
 * labyrinth, and so on) and hands back the finished {@link Chunk}. {@link BuilderType} pairs each
 * one with the name {@code dungeon_profile.txt} refers to it by, so the data file picks the
 * algorithm.
 *
 * <p>C passes a fourth argument, {@code const char **p_error}, which a failing builder normally
 * points at a constant string explaining why it gave up. Java has no out-parameters, so
 * {@link #build} returns the level and the reason together, as a
 * {@link BuilderType.CaveBuilderResult}.
 *
 * <p>Every C builder also reads the global {@code dun}, a {@code struct dun_data} that
 * {@code cave_generate} in {@code generate.c} sets up afresh for each attempt. It holds the chosen
 * profile, the quest and persistent-level flags, the stairs to join up with on neighbouring levels,
 * and the working lists of rooms, doors and tunnels. {@code town_gen} needs the least of it: only the
 * {@code den} and {@code rng} values of the profile's {@code streamer:} line, which
 * {@code build_streamer} in {@code gen-cave.c} reads to draw the lava. {@code dun} has no Java
 * counterpart yet, and {@link #build} has no parameter for it.
 *
 * <p>Interface CaveBuilder coded before 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public interface CaveBuilder {
    /**
     * Build a complete dungeon level for the player.
     *
     * <p>The minimum sizes are a request, not a guarantee: several C builders
     * ({@code town_gen}, {@code classic_gen}, {@code hard_centre_gen}, {@code gauntlet_gen})
     * document that they ignore them outright and produce a level of their own preferred size.
     *
     * <p>A successful build also places the player on the new level. In C, {@code town_gen} does
     * this with {@code player_place} and the other builders with {@code new_player_spot}; if that
     * finds no spot, the attempt fails.
     *
     * <p>A result whose chunk is {@code null} means the attempt failed and the caller should try
     * again; the result itself is never {@code null}. C's {@code cave_generate} makes at most 100
     * attempts in all, then quits the game.
     *
     * <p>The caller never sees a failed level, so the builder must undo its side effects before
     * reporting a failure: any artifact generated on the level goes back to being not created
     * (C's {@code uncreate_artifacts}), and any monster placed on it is removed, which also takes it
     * off its race's count (C's {@code wipe_mon_list}).
     *
     * <p>A failure also says why, as C does through {@code p_error}. {@code lair_gen} has one exit
     * that sets no reason, which is
     * {@link uk.co.jackoftradesltd.middle.cave.enums.CaveGenerationResult#NO_REASON_GIVEN} here.
     *
     * <p>Function build coded before 270102, commented in full on 270102.
     *
     * @param player    the player the level is being built for, and who is placed on it
     * @param minHeight the smallest acceptable level height, in grids
     * @param minWidth  the smallest acceptable level width, in grids
     * @return the newly built level, or a {@code null} chunk and the reason if this attempt failed
     */
    BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth);
}
