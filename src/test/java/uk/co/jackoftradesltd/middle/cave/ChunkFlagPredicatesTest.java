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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2026
 */

package uk.co.jackoftradesltd.middle.cave;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the {@code Chunk} grid predicates that do nothing but read one flag: 16 that read a
 * {@code SQUARE_*} info flag and 12 that read a terrain flag from the grid's feature. They are
 * mostly {@code private}, so each call goes through {@link ChunkPrivateCalls}.
 *
 * <p>One table row is a predicate, the kind of flag it reads, and which flag. Four tests run over
 * every row:
 * <ul>
 *   <li>nothing set answers {@code false};
 *   <li>only its own flag set answers {@code true}, and a neighbouring grid stays {@code false};
 *   <li>every <em>other</em> flag set, of both kinds, but not its own answers {@code false};
 *   <li>a grid off the level answers {@code false}, where C would assert.
 * </ul>
 *
 * <p>The third test is the one that earns the table. A predicate wired to the wrong flag, or to the
 * wrong kind of flag, passes the first two on its own flag's row but fails here, because the flag
 * it really reads is switched on. The flag each row names was read from the C function in
 * {@code cave-square.c}, not from the Java: {@code square_isfiery} and {@code square_isdamaging}
 * both read {@code TF_FIERY}, and {@code square_ispassable} and
 * {@code square_is_monster_walkable} both read {@code TF_PASSABLE}, so those pairs are two rows on
 * one flag.
 *
 * <p>Not here: the predicates that read more than a flag ({@code squareIsOpen},
 * {@code squareIsWarded}, {@code squareIsDecoyed}, {@code squareIsWebbed},
 * {@code squareIsLockedDoor}, {@code squareIsUnlockedDoor}, {@code squareIsArrivable},
 * {@code squareCanPutItem}, {@code squareAllowsFeel}) and the trap ones, which have their own
 * tables.
 *
 * <p>Test class ChunkFlagPredicatesTest coded on 261126.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkFlagPredicatesTest {

    /**
     * The chunk's width, in grids. Different from {@link #HEIGHT} so a transposed index shows.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 6;

    /**
     * The grid the flags are set on.
     */
    private static final Loc GRID = Loc.row(2).col(6);

    /**
     * A second grid, left alone.
     */
    private static final Loc OTHER = Loc.row(3).col(2);

    /**
     * A grid off the level.
     */
    private static final Loc OFF = Loc.row(HEIGHT + 3).col(WIDTH + 3);

    /**
     * Every info flag the table reads. "Every other flag" in the third test is this set minus the
     * row's own.
     */
    private static final Set<SquareEnum> ALL_INFO = EnumSet.of(
            SquareEnum.SQUARE_MARK, SquareEnum.SQUARE_VAULT, SquareEnum.SQUARE_SEEN,
            SquareEnum.SQUARE_VIEW, SquareEnum.SQUARE_WASSEEN, SquareEnum.SQUARE_INVIS,
            SquareEnum.SQUARE_WALL_INNER, SquareEnum.SQUARE_WALL_OUTER, SquareEnum.SQUARE_WALL_SOLID,
            SquareEnum.SQUARE_MON_RESTRICT, SquareEnum.SQUARE_NO_TELEPORT, SquareEnum.SQUARE_NO_MAP,
            SquareEnum.SQUARE_NO_ESP, SquareEnum.SQUARE_PROJECT, SquareEnum.SQUARE_DTRAP,
            SquareEnum.SQUARE_NO_STAIRS);

    /**
     * Every terrain flag the table reads.
     */
    private static final Set<TerrainFeatureFlags> ALL_TERRAIN = EnumSet.of(
            TerrainFeatureFlags.TF_FLOOR, TerrainFeatureFlags.TF_PASSABLE, TerrainFeatureFlags.TF_LOS,
            TerrainFeatureFlags.TF_PROJECT, TerrainFeatureFlags.TF_BRIGHT, TerrainFeatureFlags.TF_FIERY,
            TerrainFeatureFlags.TF_NO_FLOW, TerrainFeatureFlags.TF_NO_SCENT, TerrainFeatureFlags.TF_ROCK,
            TerrainFeatureFlags.TF_INTERESTING);

    /**
     * The level under test.
     */
    private Chunk level;

    /**
     * One row of the table.
     *
     * @param method  the {@code Chunk} predicate's name
     * @param info    the info flag it reads, or null if it reads a terrain flag
     * @param terrain the terrain flag it reads, or null if it reads an info flag
     */
    private record Row(String method, SquareEnum info, TerrainFeatureFlags terrain) {
        @Override
        public String toString() {
            return method;
        }

        /**
         * The info flags to switch on to leave this predicate's own flag out.
         */
        Set<SquareEnum> otherInfo() {
            Set<SquareEnum> set = EnumSet.copyOf(ALL_INFO);
            if (info != null) set.remove(info);
            return set;
        }

        /**
         * The terrain flags to switch on to leave this predicate's own flag out.
         */
        Set<TerrainFeatureFlags> otherTerrain() {
            Set<TerrainFeatureFlags> set = EnumSet.copyOf(ALL_TERRAIN);
            if (terrain != null) set.remove(terrain);
            return set;
        }
    }

    private static Row info(String method, SquareEnum flag) {
        return new Row(method, flag, null);
    }

    private static Row terrain(String method, TerrainFeatureFlags flag) {
        return new Row(method, null, flag);
    }

    /**
     * The predicates and the flag C reads for each.
     *
     * @return the table
     */
    static Stream<Row> rows() {
        return Stream.of(
                info("squareIsMarked", SquareEnum.SQUARE_MARK),
                info("squareIsVault", SquareEnum.SQUARE_VAULT),
                info("squareIsSeen", SquareEnum.SQUARE_SEEN),
                info("squareIsView", SquareEnum.SQUARE_VIEW),
                info("squareWasSeen", SquareEnum.SQUARE_WASSEEN),
                info("squareIsInvis", SquareEnum.SQUARE_INVIS),
                info("squareIsWallInner", SquareEnum.SQUARE_WALL_INNER),
                info("squareIsWallOuter", SquareEnum.SQUARE_WALL_OUTER),
                info("squareIsWallSolid", SquareEnum.SQUARE_WALL_SOLID),
                info("squareIsMonRestrict", SquareEnum.SQUARE_MON_RESTRICT),
                info("squareIsNoTeleport", SquareEnum.SQUARE_NO_TELEPORT),
                info("squareIsNoMap", SquareEnum.SQUARE_NO_MAP),
                info("squareIsNoESP", SquareEnum.SQUARE_NO_ESP),
                info("squareIsProject", SquareEnum.SQUARE_PROJECT),
                info("squareIsDTrap", SquareEnum.SQUARE_DTRAP),
                info("squareIsNoStairs", SquareEnum.SQUARE_NO_STAIRS),

                terrain("squareIsFloor", TerrainFeatureFlags.TF_FLOOR),
                terrain("squareIsPassable", TerrainFeatureFlags.TF_PASSABLE),
                terrain("squareIsMonsterWalkable", TerrainFeatureFlags.TF_PASSABLE),
                terrain("squareAllowsLOS", TerrainFeatureFlags.TF_LOS),
                terrain("squareIsProjectable", TerrainFeatureFlags.TF_PROJECT),
                terrain("squareIsBright", TerrainFeatureFlags.TF_BRIGHT),
                terrain("squareIsFiery", TerrainFeatureFlags.TF_FIERY),
                terrain("squareIsDamaging", TerrainFeatureFlags.TF_FIERY),
                terrain("squareIsNoFlow", TerrainFeatureFlags.TF_NO_FLOW),
                terrain("squareIsNoScent", TerrainFeatureFlags.TF_NO_SCENT),
                terrain("squareSeemsLikeWall", TerrainFeatureFlags.TF_ROCK),
                terrain("squareIsInteresting", TerrainFeatureFlags.TF_INTERESTING)
        );
    }

    /**
     * Builds a fresh level, every grid laid with a feature that has no flags, so the terrain
     * predicates have a feature to ask.
     */
    @BeforeEach
    void newLevel() {
        Player player = new Player();
        level = new Chunk("level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);
        level.setCurrentLevel(level);

        Feature bare = feature(Set.of());
        for (int y = 0; y < HEIGHT; y++)
            for (int x = 0; x < WIDTH; x++)
                level.getSquare(Loc.row(y).col(x)).setFeature(bare);
    }

    /**
     * Builds a feature carrying only the given terrain flags.
     */
    private static Feature feature(Set<TerrainFeatureFlags> on) {
        Flag<TerrainFeatureFlags> flags = new Flag<>(TerrainFeatureFlags.class);
        for (TerrainFeatureFlags flag : on) flags.on(flag);
        return new Feature(null, "test", "", null, 0, 0, flags, null, "", "", "", "", "", "", "",
                MonsterRaceFlag.RF_NONE);
    }

    /**
     * Sets exactly these flags on {@link #GRID}: the info flags on the square, the terrain flags on
     * a feature laid there.
     */
    private void arrange(Set<SquareEnum> infoOn, Set<TerrainFeatureFlags> terrainOn) {
        Square square = level.getSquare(GRID);
        square.setFeature(feature(terrainOn));
        for (SquareEnum flag : infoOn) square.sqInfoOn(flag);
    }

    /**
     * With nothing set on the grid, the predicate answers {@code false}.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void nothingSetAnswersFalse(Row row) {
        arrange(Set.of(), Set.of());

        assertFalse(ChunkPrivateCalls.predicate(level, row.method(), GRID));
    }

    /**
     * With only its own flag set, the predicate answers {@code true}, and the neighbouring grid
     * stays {@code false}.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void ownFlagAnswersTrue(Row row) {
        arrange(row.info() == null ? Set.of() : Set.of(row.info()),
                row.terrain() == null ? Set.of() : Set.of(row.terrain()));

        assertTrue(ChunkPrivateCalls.predicate(level, row.method(), GRID));
        assertFalse(ChunkPrivateCalls.predicate(level, row.method(), OTHER), "a neighbour was touched");
    }

    /**
     * With every other flag set, of both kinds, but not its own, the predicate answers
     * {@code false}. A predicate reading the wrong flag fails here.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void everyOtherFlagAnswersFalse(Row row) {
        arrange(row.otherInfo(), row.otherTerrain());

        assertFalse(ChunkPrivateCalls.predicate(level, row.method(), GRID));
    }

    /**
     * A grid off the level answers {@code false}, where C would assert.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void offTheLevelAnswersFalse(Row row) {
        assertFalse(ChunkPrivateCalls.predicate(level, row.method(), OFF));
    }
}
