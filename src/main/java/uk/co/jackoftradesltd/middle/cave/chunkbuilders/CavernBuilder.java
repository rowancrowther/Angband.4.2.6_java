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
 * Builds a cavern level — the port of C's {@code cavern_gen}.
 *
 * <p>An open, natural-looking level: the floor is eroded out of solid rock rather than laid out as
 * rooms and corridors, so there are no room boundaries to speak of.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class CavernBuilder coded before 270102.
 *
 * @author Rowan Crowther
 */
public class CavernBuilder implements CaveBuilder {
    /**
     * Build a cavern level, or report why this attempt failed.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. That reason is a placeholder, as C's
     * {@code cavern_gen} always says why it failed: {@link CaveGenerationResult#CAVERN_NOT_CREATED}
     * or {@link CaveGenerationResult#CANNOT_PLACE_PLAYER}.
     *
     * <p>Function build coded before 270102, updated on 270102 to return a result rather than
     * {@code null}.
     */
    @Override
    public BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return new BuilderType.CaveBuilderResult(null, CaveGenerationResult.NO_REASON_GIVEN);
    }
}
