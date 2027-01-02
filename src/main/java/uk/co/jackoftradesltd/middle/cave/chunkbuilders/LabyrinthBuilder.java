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
 * Builds a labyrinth level — the port of C's {@code labyrinth_gen}.
 *
 * <p>A maze of corridors one grid wide, rather than rooms joined by tunnels, inside a border of
 * permanent rock. Whether a labyrinth is offered at all depends on depth and chance, decided by
 * {@code labyrinth_check} in {@code generate.c} before the builder runs.
 *
 * <p>The maze is at least 15 grids high and 51 wide, not counting the border, and can be larger from
 * level 20 down. C makes it in {@code labyrinth_chunk}, which {@code gauntlet_gen} also uses: it cuts
 * out a lattice of single-grid cells, then goes through the walls between them in random order and
 * removes each one that separates two cells not yet connected (Kruskal's algorithm). That leaves
 * every cell reachable, with exactly one route between any two. Some corridor grids then become
 * closed doors, one for every 100 grids of maze.
 *
 * <p>Three things vary, and the kinder choice is certain on shallower levels. The maze is lit or
 * unlit (always lit down to level 25). A lit maze may be shown to the player on arrival (always down
 * to level 25). The walls are granite or permanent rock (always granite down to level 35). Every
 * labyrinth level gets one or two good items; an unlit maze usually gets some more, and a permanent
 * one some great items.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class LabyrinthBuilder coded before 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class LabyrinthBuilder implements CaveBuilder {
    /**
     * Build a labyrinth level, or report why this attempt failed.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. That reason is a placeholder, as C's
     * {@code labyrinth_gen} always says why it failed:
     * {@link CaveGenerationResult#NO_PERSISTENT_LABYRINTH},
     * {@link CaveGenerationResult#LABYRINTH_NOT_CREATED} or
     * {@link CaveGenerationResult#CANNOT_PLACE_PLAYER}.
     *
     * <p>C has a check for the second of those but can never reach it, as {@code labyrinth_chunk}
     * always returns a chunk. The persistent-level check comes before the maze is made, so only a
     * failure to place the player has anything to undo: the artifacts go back to being not created.
     * No monsters have been placed by then.
     *
     * <p>C raises the height and width to the requested minimums, but these never take effect: only
     * persistent levels ask for more than 15 by 51, and those are refused. The maze needs an odd
     * height and width, which C's own sizes always are and a requested minimum need not be.
     *
     * <p>Function build coded before 270102, updated on 270102 to return a result rather than
     * {@code null}, commented in full on 270102.
     */
    @Override
    public BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return new BuilderType.CaveBuilderResult(null, CaveGenerationResult.NO_REASON_GIVEN);
    }
}
