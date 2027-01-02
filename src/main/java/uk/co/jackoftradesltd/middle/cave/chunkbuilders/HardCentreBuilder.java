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
 * Builds a hard centre level — the port of C's {@code hard_centre_gen}.
 *
 * <p>A greater vault in the middle of the level, with four caverns filling the space around it. The
 * left and right caverns run the full height of the level; the upper and lower ones fill the gaps
 * above and below the vault. C then joins the caverns to each other and to the vault's entrances.
 *
 * <p>The vault is a "Greater vault" or a "Greater vault (new)" from {@code vault.txt}, on an even
 * chance, and has to allow the player's depth. One that is higher than it is wide is turned on its
 * side. A vault with marked entrances has two to four of them opened, or fewer if C runs out of
 * usable ones; any other vault has one opened in its outer wall.
 *
 * <p>Ignores the requested minimum height and width: the level is always the full dungeon size,
 * {@code dungeon-hgt} by {@code dungeon-wid} in {@code constants.txt}.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class HardCentreBuilder coded before 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class HardCentreBuilder implements CaveBuilder {
    /**
     * Build a hard centre level, or report why this attempt failed.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. That reason is a placeholder, as C's
     * {@code hard_centre_gen} always says why it failed:
     * {@link CaveGenerationResult#NO_PERSISTENT_HARD_CENTRE},
     * {@link CaveGenerationResult#NO_VAULT_ENTRANCE},
     * {@link CaveGenerationResult#VAULT_ENTRANCE_SELECTION_FAILED},
     * {@link CaveGenerationResult#SURROUNDING_CAVERNS_NOT_CREATED} or
     * {@link CaveGenerationResult#CANNOT_PLACE_PLAYER}.
     *
     * <p>C builds the vault before it checks for persistent levels, so all five failures, that one
     * included, have a vault to undo: its artifacts go back to being not created and its monsters
     * are removed.
     *
     * <p>Function build coded before 270102, updated on 270102 to return a result rather than
     * {@code null}, commented in full on 270102.
     */
    @Override
    public BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return new BuilderType.CaveBuilderResult(null, CaveGenerationResult.NO_REASON_GIVEN);
    }
}
