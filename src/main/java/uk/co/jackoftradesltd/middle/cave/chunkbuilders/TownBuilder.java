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
 * Builds the town — the port of C's {@code town_gen}.
 *
 * <p>This is the physical layout only: who owns the stores and what they have in stock is settled
 * elsewhere. The requested minimum height and width are ignored, as the town is always the size that
 * {@code world:town-hgt} and {@code world:town-wid} in {@code constants.txt} give.
 *
 * <p><b>First visit.</b> C's {@code town_gen_layout} puts permanent wall round the edge and fills the
 * inside with granite. It runs streamers of lava through the granite, then opens a large, ragged area
 * of floor. The down staircase goes near the north wall, and a street runs south from it to cross an
 * east to west street. Each store is a block of permanent wall with a door in it, on a lot beside one
 * of the streets, and some of the lots left over get a ruin with rubble round it. If the staircase or
 * the stores do not fit, C starts the layout again from the granite.
 *
 * <p><b>Return visit.</b> If C's chunk list holds a level named "Town", {@code town_gen} copies that
 * instead and takes it off the list. {@code prepare_next_level} in {@code generate.c} puts it there
 * when the player leaves, keeping only the terrain and the grid flags. C quits the game if the saved
 * town is too big for the current town size. With the persistent levels option on,
 * {@code prepare_next_level} brings the saved town back itself and does not call {@code town_gen}.
 *
 * <p>Either way, the player starts on the down staircase. C then lights the town for day or night
 * and tries to place {@code mon-gen:town-day} or {@code mon-gen:town-night} sleeping residents, more
 * than three grids from the player.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class TownBuilder coded before 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class TownBuilder implements CaveBuilder {
    /**
     * Build the town.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. That reason is a placeholder: C's
     * {@code town_gen} never reports a failure, so the finished port always returns a level with
     * {@link CaveGenerationResult#SUCCESS}.
     *
     * <p>Function build coded before 270102, updated on 270102 to return a result rather than
     * {@code null}, commented in full on 270102.
     */
    @Override
    public BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return new BuilderType.CaveBuilderResult(null, CaveGenerationResult.NO_REASON_GIVEN);
    }
}
