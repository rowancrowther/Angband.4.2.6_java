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

package uk.co.jackoftradesltd.middle.cave.enums;

/**
 * How one attempt at building a level ended: {@link #SUCCESS}, or the reason the builder gave up.
 *
 * <p>C has no such list. A level builder in {@code gen-cave.c} that fails points its
 * {@code p_error} argument at a constant string, and there is one constant here for each different
 * string. Where two builders use the same string, they share the constant. {@code town_gen} never
 * fails, so it has no string. {@link #NO_REASON_GIVEN} and {@link #SUCCESS} stand for the two cases
 * where C leaves {@code p_error} unset.
 *
 * <p>In C the reason changes nothing about generation: {@code cave_generate} in {@code generate.c}
 * tries again whatever it says, up to 100 attempts in all, and then quits the game. The reason is
 * only shown, as "Generation restarted: ...", and only when the {@code cheat_room} option is on. The
 * constants do not hold C's text; each one's Javadoc quotes it.
 *
 * <p>{@code cave_generate} has one more reason of its own, "too many monsters", which it sets after
 * a builder has succeeded. That is not a builder's result, so it is not listed here.
 *
 * <p>Enum CaveGenerationResult coded on 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public enum CaveGenerationResult {
    /**
     * "no labyrinth levels in persistent dungeons", from {@code labyrinth_gen}.
     *
     * <p>Constant NO_PERSISTENT_LABYRINTH coded on 270102, commented in full on 270102.
     */
    NO_PERSISTENT_LABYRINTH,
    /**
     * "no hard centre levels in persistent dungeons", from {@code hard_centre_gen}.
     *
     * <p>Constant NO_PERSISTENT_HARD_CENTRE coded on 270102, commented in full on 270102.
     */
    NO_PERSISTENT_HARD_CENTRE,
    /**
     * "no gauntlet levels in persistent dungeons", from {@code gauntlet_gen}.
     *
     * <p>Constant NO_PERSISTENT_GAUNTLET coded on 270102, commented in full on 270102.
     */
    NO_PERSISTENT_GAUNTLET,
    /**
     * "labyrinth chunk could not be created", from {@code labyrinth_gen}. The labyrinth inside a
     * gauntlet level has its own reason, {@link #GAUNTLET_LABYRINTH_NOT_GENERATED}.
     *
     * <p>Constant LABYRINTH_NOT_CREATED coded on 270102, commented in full on 270102.
     */
    LABYRINTH_NOT_CREATED,
    /**
     * "cavern chunk could not be created", from {@code cavern_gen}, and from {@code lair_gen} for
     * its cavern half.
     *
     * <p>Constant CAVERN_NOT_CREATED coded on 270102, commented in full on 270102.
     */
    CAVERN_NOT_CREATED,
    /**
     * "modified chunk could not be created", from {@code modified_gen}, and from {@code lair_gen}
     * for its ordinary half.
     *
     * <p>Constant MODIFIED_NOT_CREATED coded on 270102, commented in full on 270102.
     */
    MODIFIED_NOT_CREATED,
    /**
     * "moria chunk could not be created", from {@code moria_gen}.
     *
     * <p>Constant MORIA_NOT_CREATED coded on 270102, commented in full on 270102.
     */
    MORIA_NOT_CREATED,
    /**
     * "could not create one or more of the surrounding caverns", from {@code hard_centre_gen}. C
     * tries to build all four before it checks them, and does not say which one failed.
     *
     * <p>Constant SURROUNDING_CAVERNS_NOT_CREATED coded on 270102, commented in full on 270102.
     */
    SURROUNDING_CAVERNS_NOT_CREATED,
    /**
     * "labyrinth chunk could not be generated", from {@code gauntlet_gen}, for the labyrinth between
     * its two caverns.
     *
     * <p>Constant GAUNTLET_LABYRINTH_NOT_GENERATED coded on 270102, commented in full on 270102.
     */
    GAUNTLET_LABYRINTH_NOT_GENERATED,
    /**
     * "left cavern chunk could not be generated", from {@code gauntlet_gen}.
     *
     * <p>Constant LEFT_CAVERN_NOT_GENERATED coded on 270102, commented in full on 270102.
     */
    LEFT_CAVERN_NOT_GENERATED,
    /**
     * "right cavern chunk could not be generated", from {@code gauntlet_gen}.
     *
     * <p>Constant RIGHT_CAVERN_NOT_GENERATED coded on 270102, commented in full on 270102.
     */
    RIGHT_CAVERN_NOT_GENERATED,
    /**
     * "no SQUARE_WALL_OUTER grid for an entrance to the centre vault", from
     * {@code hard_centre_gen}. Only the first entrance can fail the level this way: if a later one
     * finds no grid, C stops adding entrances and carries on. This is the search used for a vault
     * that marks no entrances of its own.
     *
     * <p>Constant NO_VAULT_ENTRANCE coded on 270102, commented in full on 270102.
     */
    NO_VAULT_ENTRANCE,
    /**
     * "random selection of entrance to the centre vault failed", from {@code hard_centre_gen}, for a
     * vault that marks its own entrances. As with {@link #NO_VAULT_ENTRANCE}, only the first entrance
     * can fail the level.
     *
     * <p>Constant VAULT_ENTRANCE_SELECTION_FAILED coded on 270102, commented in full on 270102.
     */
    VAULT_ENTRANCE_SELECTION_FAILED,
    /**
     * "could not open entrance to the labyrinth", from {@code gauntlet_gen}. C uses the same string
     * for the left and the right side, and gives up on a side after 20 random rows that all have
     * permanent rock beside them.
     *
     * <p>Constant CANNOT_OPEN_LABYRINTH_ENTRANCE coded on 270102, commented in full on 270102.
     */
    CANNOT_OPEN_LABYRINTH_ENTRANCE,
    /**
     * "could not place player", from every builder except {@code town_gen}, when
     * {@code new_player_spot} finds nowhere for the player to start.
     *
     * <p>Constant CANNOT_PLACE_PLAYER coded on 270102, commented in full on 270102.
     */
    CANNOT_PLACE_PLAYER,
    /**
     * The attempt failed and the builder did not say why. Only {@code lair_gen} does this, on a
     * persistent level, when no two neighbouring columns near the middle are free of stairs to join
     * up with, so there is nowhere to divide the level. C leaves the reason unset and
     * {@code cave_generate} fills in "unspecified level builder failure".
     *
     * <p>Constant NO_REASON_GIVEN coded on 270102, commented in full on 270102.
     */
    NO_REASON_GIVEN,
    /**
     * The level was built. C shows this by returning a chunk and leaving the reason unset.
     *
     * <p>Constant SUCCESS coded on 270102, commented in full on 270102.
     */
    SUCCESS
}
