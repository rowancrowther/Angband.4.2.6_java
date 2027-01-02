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
 * Builds a gauntlet level — the port of C's {@code gauntlet_gen}.
 *
 * <p>Two separate caverns with an unmappable labyrinth between them. Up staircases are placed in
 * the left cavern and down staircases in the right (on the deepest level of all, C makes those go
 * up too). The left cavern and the labyrinth are marked as no-teleport squares; the right cavern is
 * not.
 *
 * <p>The player normally starts in the left cavern, and has to cross the labyrinth to reach the
 * down staircases. A player who arrived by an up staircase starts in the right cavern instead, and
 * has to cross the labyrinth to reach the up staircases.
 *
 * <p>Ignores the requested minimum height and width.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class GauntletBuilder coded before 270102.
 *
 * @author Rowan Crowther
 */
public class GauntletBuilder implements CaveBuilder {
    /**
     * Build a gauntlet level, or report why this attempt failed.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. That reason is a placeholder, as C's
     * {@code gauntlet_gen} always says why it failed:
     * {@link CaveGenerationResult#NO_PERSISTENT_GAUNTLET},
     * {@link CaveGenerationResult#GAUNTLET_LABYRINTH_NOT_GENERATED},
     * {@link CaveGenerationResult#LEFT_CAVERN_NOT_GENERATED},
     * {@link CaveGenerationResult#RIGHT_CAVERN_NOT_GENERATED},
     * {@link CaveGenerationResult#CANNOT_OPEN_LABYRINTH_ENTRANCE} or
     * {@link CaveGenerationResult#CANNOT_PLACE_PLAYER}.
     *
     * <p>Function build coded before 270102, updated on 270102 to return a result rather than
     * {@code null}.
     */
    @Override
    public BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return new BuilderType.CaveBuilderResult(null, CaveGenerationResult.NO_REASON_GIVEN);
    }
}
