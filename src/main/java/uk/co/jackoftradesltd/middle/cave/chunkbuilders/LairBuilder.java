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

import uk.co.jackoftradesltd.middle.cave.enums.CaveGenerationResult;
import uk.co.jackoftradesltd.middle.player.Player;

/**
 * Builds a lair level — the port of C's {@code lair_gen}.
 *
 * <p>Half an ordinary level and half a monster den, side by side: rooms and tunnels generated the
 * {@link ModifiedBuilder} way, connected to a cavern stocked with monsters of a single theme. Which
 * half goes on the left is an even chance. C makes the two in {@code modified_chunk} and
 * {@code cavern_chunk}, copies both into one level, and then joins them up.
 *
 * <p>The player always starts in the ordinary half, which gets only a few monsters beyond those its
 * rooms bring with them, and all the mineral streamers. The lair gets many more. Their theme is a
 * profile from {@code pit.txt}, the same ones monster pits and nests use, drawn to suit the depth.
 * Stairs, rubble, traps, objects and gold are placed last, over the whole level.
 *
 * <p>In C a lair can, rarely, have no theme. Its {@code pit_info} ends in a blank slot, which
 * {@code set_pit_type} in {@code gen-room.c} skips for pits and nests but not for lairs. If that slot
 * is drawn, the lair is stocked with any monsters that suit the depth. With the shipped
 * {@code pit.txt} this is about 1 lair in 230 on level 20, and next to none from level 40 down.
 *
 * <p>The level tends to be larger at greater depth, and a quest level is not scaled down at all.
 * The height and width then each vary a little at random, and neither goes over the full dungeon
 * size, {@code dungeon-hgt} by {@code dungeon-wid} in {@code constants.txt}.
 * {@code choose_profile} in {@code generate.c} picks classic for quest levels, so this builder
 * normally never sees one.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class LairBuilder coded before 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class LairBuilder implements CaveBuilder {
    /**
     * Build a lair level, or report why this attempt failed.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. C's {@code lair_gen} does fail without a
     * reason, but only on a persistent level. The dividing line has to fall between two neighbouring
     * columns with no stairs to join up with, and within a few columns of the middle; if there is no
     * such pair, the attempt fails. C's test is that either half would be less than 4 grids wide,
     * which at the shipped dungeon size happens only then. Its other failures each say why:
     * {@link CaveGenerationResult#MODIFIED_NOT_CREATED},
     * {@link CaveGenerationResult#CAVERN_NOT_CREATED} or
     * {@link CaveGenerationResult#CANNOT_PLACE_PLAYER}.
     *
     * <p>The ordinary half is made first, so only the last two have anything to undo: its artifacts
     * go back to being not created and its monsters are removed. The cavern has no monsters or
     * objects by then.
     *
     * <p>C raises the height and width to the requested minimums, up to the full dungeon size.
     *
     * <p>Function build coded before 270102, updated on 270102 to return a result rather than
     * {@code null}, commented in full on 270102.
     */
    @Override
    public BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return new BuilderType.CaveBuilderResult(null, CaveGenerationResult.NO_REASON_GIVEN);
    }
}
