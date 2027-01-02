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
import uk.co.jackoftradesltd.middle.cave.enums.CaveGenerationResult;
import uk.co.jackoftradesltd.middle.player.Player;

import java.util.stream.Stream;

/**
 * The level builders the generator can choose between — the port of C's {@code cave_builders[]}
 * table in {@code generate.c}, which is itself built from {@code list-dun-profiles.h}.
 *
 * <p>Every constant ties a name to the algorithm that lays out that style of level. The name is
 * the one {@code dungeon_profile.txt} uses. The profile also supplies a minimum level and an
 * allocation weight, which C's {@code choose_profile} in {@code generate.c} uses to draw a profile
 * at random. Some levels skip that draw and pick their profile by name: the town, quest levels
 * (which use classic), and the labyrinth and moria levels, which have their own depth and
 * chance checks. Classic is also the fallback when the draw chooses nothing.
 *
 * <p>Where C keeps the name and the function pointer side by side in a static array, and copies
 * the pointer into the profile, the enum holds both on the constant and the profile holds the
 * constant. The by-name search C writes out as a loop in {@code parse_profile_name} is
 * {@link #lookupStrict(String)}.
 *
 * <p>Constants are declared in {@code list-dun-profiles.h} order, matching the C table entry for
 * entry. The order carries no behaviour: C only searches the table by name, in
 * {@code parse_profile_name} in {@code generate.c}, when reading a profile record, and an unknown
 * name is a parse error ({@code PARSE_ERROR_NO_BUILDER_FOUND}). The order profiles are tried in at
 * generation time comes from {@code dungeon_profile.txt}, not from here.
 *
 * <p>The C builders take a trailing {@code const char **p_error} out-parameter to report why they
 * gave up. Here the reason comes back with the level, in a {@link CaveBuilderResult}.
 *
 * <p>Class BuilderType coded on 260930, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public enum BuilderType {
    /**
     * The town, C's {@code town_gen} in {@code gen-cave.c}: shops along two crossing streets,
     * among ruins and lava. It is chosen by name at depth 0, and C ignores the requested minimum
     * size for it.
     *
     * <p>Constant TOWN coded before 270102, commented in full on 270102.
     */
    TOWN("town", new TownBuilder()),
    /**
     * The modified dungeon level, C's {@code modified_gen} in {@code gen-cave.c}: rooms find their
     * own space, and the block size and level size can vary. {@link #LAIR} builds its ordinary
     * half the same way, and {@link #MORIA} is similar but has its own rooms and monsters.
     *
     * <p>Constant MODIFIED coded before 270102, commented in full on 270102.
     */
    MODIFIED("modified", new ModifiedBuilder()),
    /**
     * An Oangband-style level, C's {@code moria_gen} in {@code gen-cave.c}: mostly large, ragged,
     * roughly oval rooms, populated by Moria dwellers (orcs, ogres, trolls and giants). It is
     * chosen by name, through its own depth and chance check in {@code choose_profile}.
     *
     * <p>Constant MORIA coded before 270102, commented in full on 270102.
     */
    MORIA("moria", new MoriaBuilder()),
    /**
     * A lair level, C's {@code lair_gen} in {@code gen-cave.c}: a modified level joined to a
     * cavern full of themed monsters.
     *
     * <p>Constant LAIR coded before 270102, commented in full on 270102.
     */
    LAIR("lair", new LairBuilder()),
    /**
     * A gauntlet level, C's {@code gauntlet_gen} in {@code gen-cave.c}: two separate caverns with
     * an unmappable labyrinth between them. Teleporting is restricted in the left cavern and the
     * labyrinth, but not in the right cavern. The player starts on the left, where the staircases
     * go up, or on the right if they arrived by an up staircase. C ignores the requested minimum
     * size for it.
     *
     * <p>Constant GAUNTLET coded before 270102, commented in full on 270102.
     */
    GAUNTLET("gauntlet", new GauntletBuilder()),
    /**
     * A hard centre level, C's {@code hard_centre_gen} in {@code gen-cave.c}: a greater vault
     * surrounded by caverns. C ignores the requested minimum size for it.
     *
     * <p>Constant HARD_CENTRE coded before 270102, commented in full on 270102.
     */
    HARD_CENTRE("hard centre", new HardCentreBuilder()),
    /**
     * A labyrinth, C's {@code labyrinth_gen} in {@code gen-cave.c}: a maze of corridors rather
     * than rooms. It is chosen by name, through {@code labyrinth_check} in {@code generate.c}.
     *
     * <p>Constant LABYRINTH coded before 270102, commented in full on 270102.
     */
    LABYRINTH("labyrinth", new LabyrinthBuilder()),
    /**
     * A cavern level, C's {@code cavern_gen} in {@code gen-cave.c}: open, cave-like space carved
     * out rather than laid out as rooms.
     *
     * <p>Constant CAVERN coded before 270102, commented in full on 270102.
     */
    CAVERN("cavern", new CavernBuilder()),
    /**
     * The original Angband level layout, C's {@code classic_gen} in {@code gen-cave.c}: rooms on a
     * block grid, joined by tunnels. Quest levels use it, as does a level whose random draw
     * chooses nothing. C ignores the requested minimum size for it.
     *
     * <p>Constant CLASSIC coded before 270102, commented in full on 270102.
     */
    CLASSIC("classic", new ClassicBuilder());

    /**
     * The name this builder is known by in {@code dungeon_profile.txt} — the {@code name} member
     * of a {@code cave_builders[]} entry in {@code generate.c}.
     *
     * <p>Field name coded before 270102, commented in full on 270102.
     */
    private final String name;

    /**
     * The algorithm that lays out a level of this style — the {@code builder} member of a
     * {@code cave_builders[]} entry in {@code generate.c}. One instance per constant, shared by
     * every call to {@link #build}.
     *
     * <p>Field caveBuilder coded before 270102, commented in full on 270102.
     */
    private final CaveBuilder caveBuilder;

    /**
     * Pair a profile name with its builder — the Java form of one {@code DUN(a, b)} row of
     * {@code list-dun-profiles.h}, which C expands to {@code { a, b##_gen }}.
     *
     * <p>Constructor BuilderType coded on 260930, commented in full on 270102.
     *
     * @param name        the name {@code dungeon_profile.txt} refers to this builder by
     * @param caveBuilder the algorithm that lays out a level of this style
     */
    BuilderType(String name, CaveBuilder caveBuilder) {
        this.name = name;
        this.caveBuilder = caveBuilder;
    }

    /**
     * The name a profile record in {@code dungeon_profile.txt} uses to select this builder — the
     * string C compares with {@code streq} against the {@code name} member of
     * {@code cave_builders[]}. Matching is exact, so {@code "hard centre"} keeps its space.
     *
     * <p>Function getName coded on 260930, commented in full on 270102.
     *
     * @return the name this builder is known by in {@code dungeon_profile.txt}
     */
    public String getName() {
        return name;
    }

    /**
     * Build a level in this style, by handing off to the builder held on the constant.
     *
     * <p>C stores the function pointer in the profile ({@code c->builder} in
     * {@code parse_profile_name}) and {@code cave_generate} in {@code generate.c} calls it through
     * that pointer; here the profile holds a {@code BuilderType} and the caller calls this method.
     * Nothing is added: the arguments and the result pass straight through, including the
     * {@code null} chunk and the reason of a failed attempt.
     *
     * <p>Function build coded on 260930, commented in full on 270102.
     *
     * @param player    the player the level is being built for
     * @param minHeight the smallest acceptable level height, in grids
     * @param minWidth  the smallest acceptable level width, in grids
     * @return the newly built level, or a {@code null} chunk and the reason if this attempt failed
     * @see CaveBuilder#build
     */
    public CaveBuilderResult build(Player player, int minHeight, int minWidth) {
        return caveBuilder.build(player, minHeight, minWidth);
    }

    /**
     * Find the builder a profile name selects — the port of the search loop in
     * {@code parse_profile_name} in {@code generate.c}, which walks {@code cave_builders[]}
     * comparing each entry's name with {@code streq}.
     *
     * <p>Matching is exact and case-sensitive, so {@code "Town"}, {@code "hard_centre"} and
     * {@code "hard centre "} all miss. Names are unique, so the first match is the only one, as in
     * C where the loop stops at the first hit.
     *
     * <p>C reports a miss as {@code PARSE_ERROR_NO_BUILDER_FOUND} and the profile record is
     * refused. Here a miss returns {@code null} and the caller must turn it into that error. A
     * {@code null} or empty {@code name} is a miss too; C cannot be handed a {@code NULL} name,
     * because {@code parser_getstr} always returns a string for a required field.
     *
     * <p>Function lookupStrict coded on 261021, commented in full on 270102.
     *
     * @param name the text of a {@code name:} line in {@code dungeon_profile.txt}
     * @return the matching builder type, or {@code null} if no builder has that name
     */
    public static BuilderType lookupStrict(String name) {
        if (name == null) return null;

        return Stream.of(BuilderType.values())
                .filter(s -> s.getName().equals(name))
                .findFirst().orElse(null);
    }

    /**
     * What one attempt at building a level produced — the two things a C builder hands back: the
     * {@code struct chunk *} it returns, and the reason it writes through {@code p_error}.
     *
     * <p>A {@code null} chunk is a failed attempt, and goes with any reason except
     * {@link CaveGenerationResult#SUCCESS}; a built chunk goes with {@code SUCCESS}. The record does
     * not check that the two agree.
     *
     * <p>{@code cave_generate} in {@code generate.c} tests both. It tries again when the chunk is
     * {@code NULL}, and would also throw away a built chunk that came with a reason. No C builder
     * returns one: each returns {@code NULL} straight after setting {@code p_error}.
     *
     * <p>C sets its reason to {@code NULL} before each attempt, so a builder leaves it alone to
     * report success. {@code result} takes no such default and every builder has to say which it
     * is. Where {@code lair_gen} returns {@code NULL} without setting a reason, the Java result is
     * {@link CaveGenerationResult#NO_REASON_GIVEN}, not a {@code null} {@code result}.
     *
     * <p>Record CaveBuilderResult coded on 270102, commented in full on 270102.
     *
     * @param chunk  the newly built level, or {@code null} if the attempt failed
     * @param result why the attempt failed, or {@link CaveGenerationResult#SUCCESS}
     */
    public record CaveBuilderResult(Chunk chunk,
                                    CaveGenerationResult result) {}
}
