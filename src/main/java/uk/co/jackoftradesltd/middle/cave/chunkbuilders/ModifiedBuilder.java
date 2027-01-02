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
 * Builds a standard dungeon level — the port of C's {@code modified_gen}.
 *
 * <p>The newer of the two general-purpose level builders. {@link LairBuilder} makes its ordinary
 * half the same way, as C's {@code lair_gen} calls the same {@code modified_chunk};
 * {@link MoriaBuilder} is similar, but C gives it a {@code moria_chunk} of its own.
 *
 * <p>What it changes relative to {@link ClassicBuilder}: levels vary in size; the block size can be
 * anything from 1, which is what {@code dungeon_profile.txt} uses, to about 15, beyond which C
 * struggles to make enough floor; rooms find their own space rather than being handed it; and it
 * adds the huge, chambers and interesting room types along with many new vaults, which between them
 * can place named monsters and objects and restrict monsters across an area.
 *
 * <p>C keeps a running count of each terrain, and stops adding rooms once a seventh of the level's
 * area is floor and there are at least two rooms. If about 500 tries at adding a room do not get
 * that far, the attempt fails. Tunnels come after that, and join the rooms up.
 *
 * <p>The level tends to be larger at greater depth. The height and width then each vary a little at
 * random, and neither goes over the full dungeon size, {@code dungeon-hgt} by {@code dungeon-wid} in
 * {@code constants.txt}. With the shipped values, that gives levels 46 to 66 grids high and 138 to
 * 198 wide near the surface, and close to full size from level 120 down. C does not scale a quest
 * level down, but {@code choose_profile} in {@code generate.c} picks classic for those, so this
 * builder normally never sees one.
 *
 * <p>Once the rooms are joined, C adds the mineral streamers, then the stairs, rubble and traps, and
 * then places the player. Monsters come after the player, on top of any that the rooms brought with
 * them: {@code mon-gen:level-min} in {@code constants.txt} plus 3 to 18 more, with the top of that
 * range needing level 30 or deeper. Objects and gold are placed last.
 *
 * <p><b>Stub:</b> not yet implemented; {@link #build} reports every attempt as failed.
 *
 * <p>Class ModifiedBuilder coded before 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class ModifiedBuilder implements CaveBuilder {
    /**
     * Build a modified level, or report why this attempt failed.
     *
     * <p>{@inheritDoc}
     *
     * <p><b>Stub:</b> not yet implemented; always returns a {@code null} chunk with
     * {@link CaveGenerationResult#NO_REASON_GIVEN}. That reason is a placeholder, as C's
     * {@code modified_gen} always says why it failed:
     * {@link CaveGenerationResult#MODIFIED_NOT_CREATED} or
     * {@link CaveGenerationResult#CANNOT_PLACE_PLAYER}.
     *
     * <p>Both failures have rooms to undo: their artifacts go back to being not created and their
     * monsters are removed. In C, {@code modified_chunk} does that for the first and
     * {@code modified_gen} for the second.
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
