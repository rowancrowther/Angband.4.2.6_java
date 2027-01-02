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
 * Builds an Oangband-style moria level — the port of C's {@code moria_gen}.
 *
 * <p>Most rooms here are large, ragged-edged and roughly oval, and the monsters are mostly "Moria
 * dwellers": orcs, ogres, trolls and giants. Otherwise C goes through the same steps as for
 * {@link ModifiedBuilder}. The shipped {@code dungeon_profile.txt} also makes doors and traps rarer
 * where tunnels meet: the junction chance on moria's {@code tunnel:} line is 30, and on modified's
 * it is 50.
 *
 * <p>The monster theme covers only the last batch, placed after the player:
 * {@code mon-gen:level-min} in {@code constants.txt} plus 3 to 18 more. Before placing them, C's
 * {@code moria_gen} calls {@code mon_restrict} with the "Moria dwellers" profile from
 * {@code pit.txt}, and lifts the restriction straight afterwards. Monsters that came with the rooms
 * are already there by then, and can be of any kind. C passes {@code true} to say that unique
 * monsters are allowed, but it has no effect: {@code mon_pit_hook} in {@code gen-room.c}, which does
 * the filtering for a {@code pit.txt} profile, always refuses them.
 *
 * <p>{@code choose_profile} in {@code generate.c} tries for a moria level only at levels 10 to 39,
 * with a 1 in 40 chance, and not on a quest level or where it has already picked a labyrinth. The
 * shipped profile's {@code alloc:-1} keeps moria out of the ordinary random draw. At those depths,
 * with the shipped constants, levels are 46 to 66 grids high and 138 to 198 wide.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class MoriaBuilder coded before 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class MoriaBuilder implements CaveBuilder {
    /**
     * Build a moria level, or report why this attempt failed.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. That reason is a placeholder, as C's
     * {@code moria_gen} always says why it failed:
     * {@link CaveGenerationResult#MORIA_NOT_CREATED} or
     * {@link CaveGenerationResult#CANNOT_PLACE_PLAYER}.
     *
     * <p>The first means that about 500 tries at adding a room did not give two rooms and a seventh
     * of the level's area as floor. Both failures have rooms to undo: their artifacts go back to
     * being not created and their monsters are removed. In C, {@code moria_chunk} does that for the
     * first and {@code moria_gen} for the second.
     *
     * <p>C raises the height and width to the requested minimums, up to the full dungeon size.
     *
     * <p>Function build coded before 270102, commented in full on 270102.
     */
    @Override
    public BuilderType.CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return new BuilderType.CaveBuilderResult(null, CaveGenerationResult.NO_REASON_GIVEN);
    }
}
