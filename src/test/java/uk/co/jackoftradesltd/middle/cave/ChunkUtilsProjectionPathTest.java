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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.combat.enums.ProjectEnum;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link ChunkUtils#projectionPath}, the port of C's {@code project_path}
 * ({@code project.c}).
 *
 * <p>Every expected path was worked out by hand-executing the C, not by reading the Java. The
 * fixed-point walk visits a specific set of grids, and a Bresenham-style line would agree with it
 * on most open levels and disagree exactly where these cases look. Paths are compared as text,
 * {@code "(x,y) (x,y) ..."}, so a failure shows the whole path.
 *
 * <p>The three things most likely to diverge are covered on purpose: the slant tie
 * ({@code frac >= half}, where {@code frac} lands exactly on {@code half}), the sign handling when
 * the path runs towards lower coordinates, and the range limit, which C computes as
 * {@code n + (k >> 1)} for the vertical and horizontal branches and {@code n + (n >> 1)} for the
 * diagonal.
 *
 * <p>Test class ChunkUtilsProjectionPathTest coded on 261001, commented in full on 261001, extended on
 * 261126 with the vertical and diagonal stopping rules and the {@code PROJECT_INFO} cases, and on
 * 261130 with the no-decoy case, the off-level throws and the horizontal slant range limit.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkUtilsProjectionPathTest {

    /**
     * The level's size in both directions. Larger than any path below, so only the range limit and
     * the stopping rules end a path, never the edge of the level.
     */
    private static final int SIZE = 45;

    /**
     * A range far beyond every case that is not about the range limit.
     */
    private static final int FAR = 100;

    /**
     * The level under test.
     */
    private Chunk level;

    /**
     * A terrain feature carrying the given flags and nothing else.
     */
    private static Feature feature(TerrainFeatureFlags... flags) {
        Flag<TerrainFeatureFlags> set = new Flag<>(TerrainFeatureFlags.class);
        for (TerrainFeatureFlags flag : flags)
            set.on(flag);
        return new Feature(null, "test", "", null, 0, 0, set, null, "", "", "", "", "", "", "",
                MonsterRaceFlag.RF_NONE);
    }

    /**
     * Shorthand for a grid, in column/row order.
     */
    private static Loc at(int x, int y) {
        return Loc.row(y).col(x);
    }

    /**
     * A level of unknown terrain: every grid still holds {@code FEAT_NONE}, which is what the
     * player's remembered cave looks like before anything has been seen.
     */
    private static Chunk blankLevel(Player owner) {
        return new Chunk("test level", 0, 0, 0, 0, 0, false,
                SIZE, SIZE, 0, 4, 0, 0, owner);
    }

    /**
     * A level whose every grid is projectable.
     */
    private static Chunk openLevel(Player owner) {
        Chunk chunk = blankLevel(owner);
        for (int y = 0; y < SIZE; y++)
            for (int x = 0; x < SIZE; x++)
                chunk.getSquare(at(x, y)).setFeature(feature(TerrainFeatureFlags.TF_PROJECT));
        return chunk;
    }

    /**
     * A level whose every grid is projectable.
     */
    @BeforeEach
    void newLevel() {
        level = openLevel(new Player());
    }

    /**
     * Makes a grid unprojectable.
     */
    private void wall(int x, int y) {
        level.getSquare(at(x, y)).setFeature(feature());
    }

    /**
     * Writes the private {@code decoy} field, standing in for the decoy-placing code that is not
     * ported yet.
     */
    private void placeDecoy(Loc grid) throws ReflectiveOperationException {
        Field field = Chunk.class.getDeclaredField("decoy");
        field.setAccessible(true);
        field.set(level, grid);
    }

    /**
     * Traces a path and renders it as text.
     */
    private String path(int x1, int y1, int x2, int y2, int range, ProjectEnum... flags) {
        Flag<ProjectEnum> set = new Flag<>(ProjectEnum.class);
        for (ProjectEnum flag : flags)
            set.on(flag);
        List<Loc> grids = ChunkUtils.projectionPath(level, range, at(x1, y1), at(x2, y2), set);
        StringBuilder text = new StringBuilder();
        for (Loc grid : grids) {
            if (text.length() > 0) text.append(' ');
            text.append('(').append(grid.getX()).append(',').append(grid.getY()).append(')');
        }
        return text.toString();
    }

    /**
     * The cases settled before any grid is looked at.
     */
    @Nested
    @DisplayName("degenerate cases")
    class Degenerate {

        /**
         * C returns 0 if and only if the grids are equal, so the list is empty.
         */
        @Test
        @DisplayName("equal grids give an empty path")
        void equalGrids() {
            assertEquals("", path(5, 5, 5, 5, FAR));
        }

        /**
         * The start is never saved, so an adjacent target gives exactly one grid.
         */
        @Test
        @DisplayName("adjacent grid gives just that grid")
        void adjacent() {
            assertEquals("(1,0)", path(0, 0, 1, 0, FAR));
        }
    }

    /**
     * Straight and diagonal lines, where the slope is zero or exact.
     */
    @Nested
    @DisplayName("exact lines")
    class ExactLines {

        /**
         * Horizontal branch with {@code m = 0}: only x advances.
         */
        @Test
        @DisplayName("due east")
        void east() {
            assertEquals("(1,0) (2,0) (3,0)", path(0, 0, 3, 0, FAR));
        }

        /**
         * Vertical branch running towards lower y, so {@code sy = -1}.
         */
        @Test
        @DisplayName("due north")
        void north() {
            assertEquals("(5,4) (5,3) (5,2)", path(5, 5, 5, 2, FAR));
        }

        /**
         * Diagonal branch, both signs positive.
         */
        @Test
        @DisplayName("diagonal south-east")
        void southEast() {
            assertEquals("(3,3) (4,4) (5,5)", path(2, 2, 5, 5, FAR));
        }

        /**
         * Diagonal branch, both signs negative.
         */
        @Test
        @DisplayName("diagonal north-west")
        void northWest() {
            assertEquals("(4,4) (3,3)", path(5, 5, 3, 3, FAR));
        }
    }

    /**
     * Slanted lines, where {@code frac >= half} decides when the shorter axis steps.
     */
    @Nested
    @DisplayName("slanted lines")
    class Slants {

        /**
         * From (0,0) to (1,5): {@code half = 5}, {@code frac = 1}, {@code m = 2}. The fraction runs
         * 3, then exactly 5 at the third grid. {@code 5 >= 5} steps x, which is the tie the
         * boundary turns on. A port with {@code half = ax + ay} (6) steps one grid later.
         */
        @Test
        @DisplayName("vertical slant steps x on the tie")
        void verticalTie() {
            assertEquals("(0,1) (0,2) (1,3) (1,4) (1,5)", path(0, 0, 1, 5, FAR));
        }

        /**
         * The mirror of the vertical case: from (0,0) to (5,1).
         */
        @Test
        @DisplayName("horizontal slant steps y on the tie")
        void horizontalTie() {
            assertEquals("(1,0) (2,0) (3,1) (4,1) (5,1)", path(0, 0, 5, 1, FAR));
        }

        /**
         * Both signs negative: from (5,5) to (0,4).
         */
        @Test
        @DisplayName("horizontal slant towards lower coordinates")
        void horizontalNegative() {
            assertEquals("(4,5) (3,5) (2,4) (1,4) (0,4)", path(5, 5, 0, 4, FAR));
        }
    }

    /**
     * The range limit: {@code n + (k >> 1) >= range} for vertical and horizontal paths, and
     * {@code n + (n >> 1) >= range} for the diagonal.
     */
    @Nested
    @DisplayName("range limit")
    class RangeLimit {

        /**
         * A straight line has {@code k = 0}, so it runs for exactly {@code range} grids.
         */
        @Test
        @DisplayName("straight line runs for range grids")
        void straight() {
            assertEquals("(1,20) (2,20) (3,20) (4,20) (5,20) (6,20) (7,20) (8,20) (9,20) (10,20)",
                    path(0, 20, 40, 20, 10));
        }

        /**
         * A diagonal stops when {@code n + (n >> 1) >= 10}: n = 6 gives 9, n = 7 gives 10.
         */
        @Test
        @DisplayName("diagonal stops at n + n/2")
        void diagonal() {
            assertEquals("(1,1) (2,2) (3,3) (4,4) (5,5) (6,6) (7,7)", path(0, 0, 30, 30, 10));
        }

        /**
         * A shallow vertical slant, from (0,0) to (9,10): {@code half = 90}, {@code frac} starts at
         * 81 and {@code m = 162}. The fraction overflows at every grid, so {@code k} rises by one
         * each time and the path stops at n = 7 where {@code 7 + (6 >> 1) = 10}. A port that left
         * {@code k} out would run to n = 10.
         */
        @Test
        @DisplayName("slanted path stops early as the shorter axis steps")
        void slantedStopsEarly() {
            assertEquals("(0,1) (1,2) (2,3) (3,4) (4,5) (5,6) (6,7)", path(0, 0, 9, 10, 10));
        }

        /**
         * The mirror of {@link #slantedStopsEarly}, on the horizontal branch, from (0,0) to (10,9):
         * {@code half = 90}, {@code frac} starts at 81 and {@code m = 162}. The fraction overflows
         * at every grid, so {@code k} rises by one each time and the path stops at n = 7 where
         * {@code 7 + (6 >> 1) = 10}. A port that left {@code k} out of the horizontal test would run
         * to n = 10.
         */
        @Test
        @DisplayName("horizontal slanted path stops early as the shorter axis steps")
        void horizontalSlantedStopsEarly() {
            assertEquals("(1,0) (2,1) (3,2) (4,3) (5,4) (6,5) (7,6)", path(0, 0, 10, 9, 10));
        }
    }

    /**
     * The stopping rules that follow the range check.
     */
    @Nested
    @DisplayName("stopping rules")
    class Stopping {

        /**
         * Without {@code PROJECT_THRU} the path ends at the finish grid.
         */
        @Test
        @DisplayName("stops at the finish grid")
        void stopsAtFinish() {
            assertEquals("(1,0) (2,0)", path(0, 0, 2, 0, FAR));
        }

        /**
         * With {@code PROJECT_THRU} the path carries on past the finish grid, to the range limit.
         */
        @Test
        @DisplayName("PROJECT_THRU runs on to the range limit")
        void thru() {
            assertEquals("(1,0) (2,0) (3,0) (4,0) (5,0) (6,0)",
                    path(0, 0, 2, 0, 6, ProjectEnum.PROJECT_THRU));
        }

        /**
         * A wall grid is saved, then the path stops.
         */
        @Test
        @DisplayName("a wall ends the path after being saved")
        void wallEndsPath() {
            wall(3, 0);
            assertEquals("(1,0) (2,0) (3,0)", path(0, 0, 5, 0, FAR));
        }

        /**
         * The first grid is saved before any test, so a wall right beside the start still appears.
         */
        @Test
        @DisplayName("a wall beside the start is still saved")
        void wallAtFirstGrid() {
            wall(1, 0);
            assertEquals("(1,0)", path(0, 0, 5, 0, FAR));
        }

        /**
         * {@code PROJECT_ROCK} skips the wall test, so the path goes through.
         */
        @Test
        @DisplayName("PROJECT_ROCK passes through walls")
        void rock() {
            wall(3, 0);
            assertEquals("(1,0) (2,0) (3,0) (4,0) (5,0)",
                    path(0, 0, 5, 0, FAR, ProjectEnum.PROJECT_ROCK));
        }

        /**
         * With {@code PROJECT_STOP} a monster ends the path, itself included.
         */
        @Test
        @DisplayName("PROJECT_STOP ends at a monster")
        void stopAtMonster() {
            level.getSquare(at(3, 0)).setMonsterIndex(1);
            assertEquals("(1,0) (2,0) (3,0)", path(0, 0, 5, 0, FAR, ProjectEnum.PROJECT_STOP));
        }

        /**
         * Without {@code PROJECT_STOP} the same monster does not stop the path.
         */
        @Test
        @DisplayName("a monster is ignored without PROJECT_STOP")
        void monsterIgnored() {
            level.getSquare(at(3, 0)).setMonsterIndex(1);
            assertEquals("(1,0) (2,0) (3,0) (4,0) (5,0)", path(0, 0, 5, 0, FAR));
        }

        /**
         * With {@code PROJECT_STOP} the decoy ends the path, itself included.
         */
        @Test
        @DisplayName("PROJECT_STOP ends at the decoy")
        void stopAtDecoy() throws ReflectiveOperationException {
            placeDecoy(at(2, 0));
            assertEquals("(1,0) (2,0)", path(0, 0, 5, 0, FAR, ProjectEnum.PROJECT_STOP));
        }

        /**
         * A decoy is only tested under {@code PROJECT_STOP}.
         */
        @Test
        @DisplayName("the decoy is ignored without PROJECT_STOP")
        void decoyIgnored() throws ReflectiveOperationException {
            placeDecoy(at(2, 0));
            assertTrue(path(0, 0, 5, 0, FAR).endsWith("(5,0)"));
        }

        /**
         * With no decoy placed C's {@code c->decoy} is the zeroed {@code loc(0, 0)}, and
         * {@code project_path} tests {@code loc_eq(loc(x, y), decoy)} under {@code PROJECT_STOP}
         * without asking whether a decoy exists. So a path running west along the top row stops
         * on grid (0,0), itself included. Without {@code PROJECT_STOP} the same path carries on
         * to (-1,0), which is off the level and so not projectable, and ends there.
         */
        @Test
        @DisplayName("with no decoy PROJECT_STOP still ends at grid (0,0)")
        void noDecoyStopsAtOrigin() {
            assertEquals("(2,0) (1,0) (0,0)", path(3, 0, -5, 0, FAR, ProjectEnum.PROJECT_STOP));
            assertEquals("(2,0) (1,0) (0,0) (-1,0)", path(3, 0, -5, 0, FAR));
        }
    }

    /**
     * The same stopping rules as {@code Stopping}, run down a column. C repeats the rules in the
     * vertical branch, so a slip there would not show in the horizontal cases. The column is
     * {@code x = 20}, away from the level's edge.
     */
    @Nested
    @DisplayName("stopping rules, vertical branch")
    class VerticalStopping {

        /**
         * Without {@code PROJECT_THRU} the path ends at the finish grid.
         */
        @Test
        @DisplayName("stops at the finish grid")
        void stopsAtFinish() {
            assertEquals("(20,11) (20,12)", path(20, 10, 20, 12, FAR));
        }

        /**
         * A straight vertical line has {@code k = 0}, so {@code PROJECT_THRU} runs for exactly
         * {@code range} grids.
         */
        @Test
        @DisplayName("PROJECT_THRU runs on to the range limit")
        void thru() {
            assertEquals("(20,11) (20,12) (20,13) (20,14) (20,15) (20,16)",
                    path(20, 10, 20, 12, 6, ProjectEnum.PROJECT_THRU));
        }

        /**
         * A wall grid is saved, then the path stops.
         */
        @Test
        @DisplayName("a wall ends the path after being saved")
        void wallEndsPath() {
            wall(20, 13);
            assertEquals("(20,11) (20,12) (20,13)", path(20, 10, 20, 15, FAR));
        }

        /**
         * The first grid is saved before any test, so a wall right beside the start still appears.
         */
        @Test
        @DisplayName("a wall beside the start is still saved")
        void wallAtFirstGrid() {
            wall(20, 11);
            assertEquals("(20,11)", path(20, 10, 20, 15, FAR));
        }

        /**
         * {@code PROJECT_ROCK} skips the wall test, so the path goes through.
         */
        @Test
        @DisplayName("PROJECT_ROCK passes through walls")
        void rock() {
            wall(20, 13);
            assertEquals("(20,11) (20,12) (20,13) (20,14) (20,15)",
                    path(20, 10, 20, 15, FAR, ProjectEnum.PROJECT_ROCK));
        }

        /**
         * With {@code PROJECT_STOP} a monster ends the path, itself included.
         */
        @Test
        @DisplayName("PROJECT_STOP ends at a monster")
        void stopAtMonster() {
            level.getSquare(at(20, 13)).setMonsterIndex(1);
            assertEquals("(20,11) (20,12) (20,13)",
                    path(20, 10, 20, 15, FAR, ProjectEnum.PROJECT_STOP));
        }

        /**
         * Without {@code PROJECT_STOP} the same monster does not stop the path.
         */
        @Test
        @DisplayName("a monster is ignored without PROJECT_STOP")
        void monsterIgnored() {
            level.getSquare(at(20, 13)).setMonsterIndex(1);
            assertEquals("(20,11) (20,12) (20,13) (20,14) (20,15)", path(20, 10, 20, 15, FAR));
        }

        /**
         * With {@code PROJECT_STOP} the decoy ends the path, itself included.
         */
        @Test
        @DisplayName("PROJECT_STOP ends at the decoy")
        void stopAtDecoy() throws ReflectiveOperationException {
            placeDecoy(at(20, 12));
            assertEquals("(20,11) (20,12)", path(20, 10, 20, 15, FAR, ProjectEnum.PROJECT_STOP));
        }

        /**
         * A decoy is only tested under {@code PROJECT_STOP}.
         */
        @Test
        @DisplayName("the decoy is ignored without PROJECT_STOP")
        void decoyIgnored() throws ReflectiveOperationException {
            placeDecoy(at(20, 12));
            assertEquals("(20,11) (20,12) (20,13) (20,14) (20,15)", path(20, 10, 20, 15, FAR));
        }
    }

    /**
     * The same stopping rules again, run along a diagonal, from (10,10) down and to the right.
     */
    @Nested
    @DisplayName("stopping rules, diagonal branch")
    class DiagonalStopping {

        /**
         * Without {@code PROJECT_THRU} the path ends at the finish grid.
         */
        @Test
        @DisplayName("stops at the finish grid")
        void stopsAtFinish() {
            assertEquals("(11,11) (12,12)", path(10, 10, 12, 12, FAR));
        }

        /**
         * The diagonal range test is {@code n + (n >> 1) >= range}. With a range of 6, n = 3 gives
         * 4 and n = 4 gives 6, so {@code PROJECT_THRU} runs for four grids.
         */
        @Test
        @DisplayName("PROJECT_THRU runs on to the diagonal range limit")
        void thru() {
            assertEquals("(11,11) (12,12) (13,13) (14,14)",
                    path(10, 10, 12, 12, 6, ProjectEnum.PROJECT_THRU));
        }

        /**
         * A wall grid is saved, then the path stops.
         */
        @Test
        @DisplayName("a wall ends the path after being saved")
        void wallEndsPath() {
            wall(13, 13);
            assertEquals("(11,11) (12,12) (13,13)", path(10, 10, 15, 15, FAR));
        }

        /**
         * The first grid is saved before any test, so a wall right beside the start still appears.
         */
        @Test
        @DisplayName("a wall beside the start is still saved")
        void wallAtFirstGrid() {
            wall(11, 11);
            assertEquals("(11,11)", path(10, 10, 15, 15, FAR));
        }

        /**
         * {@code PROJECT_ROCK} skips the wall test, so the path goes through.
         */
        @Test
        @DisplayName("PROJECT_ROCK passes through walls")
        void rock() {
            wall(13, 13);
            assertEquals("(11,11) (12,12) (13,13) (14,14) (15,15)",
                    path(10, 10, 15, 15, FAR, ProjectEnum.PROJECT_ROCK));
        }

        /**
         * With {@code PROJECT_STOP} a monster ends the path, itself included.
         */
        @Test
        @DisplayName("PROJECT_STOP ends at a monster")
        void stopAtMonster() {
            level.getSquare(at(13, 13)).setMonsterIndex(1);
            assertEquals("(11,11) (12,12) (13,13)",
                    path(10, 10, 15, 15, FAR, ProjectEnum.PROJECT_STOP));
        }

        /**
         * Without {@code PROJECT_STOP} the same monster does not stop the path.
         */
        @Test
        @DisplayName("a monster is ignored without PROJECT_STOP")
        void monsterIgnored() {
            level.getSquare(at(13, 13)).setMonsterIndex(1);
            assertEquals("(11,11) (12,12) (13,13) (14,14) (15,15)", path(10, 10, 15, 15, FAR));
        }

        /**
         * With {@code PROJECT_STOP} the decoy ends the path, itself included.
         */
        @Test
        @DisplayName("PROJECT_STOP ends at the decoy")
        void stopAtDecoy() throws ReflectiveOperationException {
            placeDecoy(at(12, 12));
            assertEquals("(11,11) (12,12)", path(10, 10, 15, 15, FAR, ProjectEnum.PROJECT_STOP));
        }

        /**
         * A decoy is only tested under {@code PROJECT_STOP}.
         */
        @Test
        @DisplayName("the decoy is ignored without PROJECT_STOP")
        void decoyIgnored() throws ReflectiveOperationException {
            placeDecoy(at(12, 12));
            assertEquals("(11,11) (12,12) (13,13) (14,14) (15,15)", path(10, 10, 15, 15, FAR));
        }
    }

    /**
     * {@code PROJECT_INFO} swaps the real-terrain wall test for {@code squareIsBelievedWall}, which
     * reads the player's remembered cave. C's {@code square_isbelievedwall} answers {@code true}
     * for an edge grid, {@code false} for a grid the player has no memory of, and otherwise the
     * opposite of whether the remembered terrain is projectable. Each branch of the path gets a
     * believed-wall case (remembered wall over real open ground) and a real-wall case (remembered
     * open ground over a real wall).
     *
     * <p>The player's remembered cave starts blank, so a grid is unknown until {@code remember} or
     * {@code rememberWall} is called for it. Paths avoid the level's edge except in the edge case.
     */
    @Nested
    @DisplayName("PROJECT_INFO and the believed wall")
    class Info {

        /**
         * The player's remembered cave, which {@code squareIsBelievedWall} reads.
         */
        private Chunk known;

        /**
         * An open level with a player whose remembered cave is blank, and the level registered as
         * the live one so {@code isKnown} recognizes it.
         */
        @BeforeEach
        void rememberedCave() {
            Player player = new Player();
            level = openLevel(player);
            known = blankLevel(player);
            level.setCurrentLevel(level);
            player.setCave(known);
        }

        /**
         * The player remembers the grid as open ground.
         */
        private void remember(int x, int y) {
            known.getSquare(at(x, y)).setFeature(feature(TerrainFeatureFlags.TF_PROJECT));
        }

        /**
         * The player remembers the grid as a wall.
         */
        private void rememberWall(int x, int y) {
            known.getSquare(at(x, y)).setFeature(feature());
        }

        /**
         * Horizontal branch. A remembered wall ends the path, though the real grid is open. Without
         * {@code PROJECT_INFO} the real terrain decides, and the path runs to the finish.
         */
        @Test
        @DisplayName("horizontal: a remembered wall stops the path")
        void horizontalBelievedWall() {
            rememberWall(13, 20);
            assertEquals("(11,20) (12,20) (13,20)",
                    path(10, 20, 15, 20, FAR, ProjectEnum.PROJECT_INFO));
            assertEquals("(11,20) (12,20) (13,20) (14,20) (15,20)", path(10, 20, 15, 20, FAR));
        }

        /**
         * Horizontal branch. A real wall remembered as open ground does not stop the path.
         * Without {@code PROJECT_INFO} the real wall does.
         */
        @Test
        @DisplayName("horizontal: a real wall remembered as open is ignored")
        void horizontalRealWall() {
            wall(13, 20);
            remember(13, 20);
            assertEquals("(11,20) (12,20) (13,20) (14,20) (15,20)",
                    path(10, 20, 15, 20, FAR, ProjectEnum.PROJECT_INFO));
            assertEquals("(11,20) (12,20) (13,20)", path(10, 20, 15, 20, FAR));
        }

        /**
         * Vertical branch. A remembered wall ends the path, though the real grid is open.
         */
        @Test
        @DisplayName("vertical: a remembered wall stops the path")
        void verticalBelievedWall() {
            rememberWall(20, 13);
            assertEquals("(20,11) (20,12) (20,13)",
                    path(20, 10, 20, 15, FAR, ProjectEnum.PROJECT_INFO));
            assertEquals("(20,11) (20,12) (20,13) (20,14) (20,15)", path(20, 10, 20, 15, FAR));
        }

        /**
         * Vertical branch. A real wall remembered as open ground does not stop the path.
         */
        @Test
        @DisplayName("vertical: a real wall remembered as open is ignored")
        void verticalRealWall() {
            wall(20, 13);
            remember(20, 13);
            assertEquals("(20,11) (20,12) (20,13) (20,14) (20,15)",
                    path(20, 10, 20, 15, FAR, ProjectEnum.PROJECT_INFO));
            assertEquals("(20,11) (20,12) (20,13)", path(20, 10, 20, 15, FAR));
        }

        /**
         * Diagonal branch. A remembered wall ends the path, though the real grid is open.
         */
        @Test
        @DisplayName("diagonal: a remembered wall stops the path")
        void diagonalBelievedWall() {
            rememberWall(13, 13);
            assertEquals("(11,11) (12,12) (13,13)",
                    path(10, 10, 15, 15, FAR, ProjectEnum.PROJECT_INFO));
            assertEquals("(11,11) (12,12) (13,13) (14,14) (15,15)", path(10, 10, 15, 15, FAR));
        }

        /**
         * Diagonal branch. A real wall remembered as open ground does not stop the path.
         */
        @Test
        @DisplayName("diagonal: a real wall remembered as open is ignored")
        void diagonalRealWall() {
            wall(13, 13);
            remember(13, 13);
            assertEquals("(11,11) (12,12) (13,13) (14,14) (15,15)",
                    path(10, 10, 15, 15, FAR, ProjectEnum.PROJECT_INFO));
            assertEquals("(11,11) (12,12) (13,13)", path(10, 10, 15, 15, FAR));
        }

        /**
         * C assumes a grid it has no memory of is open, so the player's path is not cut short by a
         * real wall the player has never seen.
         */
        @Test
        @DisplayName("an unknown grid is not believed to be a wall, even if it is one")
        void unknownGrid() {
            wall(13, 20);
            assertEquals("(11,20) (12,20) (13,20) (14,20) (15,20)",
                    path(10, 20, 15, 20, FAR, ProjectEnum.PROJECT_INFO));
        }

        /**
         * C treats the outermost ring of the level as a wall whatever the player remembers. Here
         * nothing is remembered, and the path still ends on the edge grid (44,1). Without
         * {@code PROJECT_INFO} the edge grid is real open ground, so the path goes one grid
         * further, to (45,1), which is off the level and so not projectable.
         */
        @Test
        @DisplayName("an edge grid is always believed to be a wall")
        void edgeGrid() {
            assertEquals("(41,1) (42,1) (43,1) (44,1)",
                    path(40, 1, 46, 1, FAR, ProjectEnum.PROJECT_INFO));
            assertEquals("(41,1) (42,1) (43,1) (44,1) (45,1)", path(40, 1, 46, 1, FAR));
        }

        /**
         * {@code PROJECT_ROCK} skips the wall test altogether, believed or real, so it wins over
         * {@code PROJECT_INFO}.
         */
        @Test
        @DisplayName("PROJECT_ROCK overrides PROJECT_INFO")
        void rockOverridesInfo() {
            rememberWall(13, 20);
            assertEquals("(11,20) (12,20) (13,20) (14,20) (15,20)",
                    path(10, 20, 15, 20, FAR, ProjectEnum.PROJECT_INFO, ProjectEnum.PROJECT_ROCK));
        }
    }

    /**
     * A path that walks off the level. C saves each grid before it tests it, and the wall test
     * stops the path on the first off-level grid because {@code square_isprojectable} answers
     * false there, so no assertion is reached. With {@code PROJECT_ROCK} the wall test is skipped,
     * and under {@code PROJECT_STOP} the walk reads {@code square(c, grid)->mon}, where
     * {@code square()} asserts the grid is in bounds. Java throws an
     * {@code IndexOutOfBoundsException} naming the branch and the grid. The level is
     * {@code SIZE = 45} wide and high, so column or row 45 is the first off-level grid.
     */
    @Nested
    @DisplayName("a path that walks off the level")
    class OffLevel {

        /**
         * The wall test ends the path on the first off-level grid, itself included, so the
         * occupant is never read and nothing is thrown.
         */
        @Test
        @DisplayName("without PROJECT_ROCK the path ends on the first off-level grid and does not throw")
        void wallTestEndsPath() {
            assertEquals("(41,1) (42,1) (43,1) (44,1) (45,1)",
                    path(40, 1, 50, 1, FAR, ProjectEnum.PROJECT_STOP));
            assertEquals("(20,41) (20,42) (20,43) (20,44) (20,45)",
                    path(20, 40, 20, 50, FAR, ProjectEnum.PROJECT_STOP));
            assertEquals("(41,41) (42,42) (43,43) (44,44) (45,45)",
                    path(40, 40, 50, 50, FAR, ProjectEnum.PROJECT_STOP));
        }

        /**
         * Without {@code PROJECT_STOP} the occupant is never read, so {@code PROJECT_ROCK} alone
         * carries the path past the edge, as it does in C, until the range ends it.
         */
        @Test
        @DisplayName("PROJECT_ROCK without PROJECT_STOP walks past the edge and does not throw")
        void rockAlonePassesTheEdge() {
            assertEquals("(41,1) (42,1) (43,1) (44,1) (45,1) (46,1)",
                    path(40, 1, 46, 1, FAR, ProjectEnum.PROJECT_ROCK));
        }

        /**
         * Horizontal branch: east along row 1, off the level at column 45.
         */
        @Test
        @DisplayName("PROJECT_ROCK with PROJECT_STOP off the level throws, horizontal branch")
        void horizontalThrowsHereWhereCCrashes() {
            IndexOutOfBoundsException thrown = assertThrows(IndexOutOfBoundsException.class,
                    () -> path(40, 1, 50, 1, FAR, ProjectEnum.PROJECT_ROCK, ProjectEnum.PROJECT_STOP));
            assertEquals("Projection path ends horizontally outside the level at y: 1 x: 45",
                    thrown.getMessage());
        }

        /**
         * Vertical branch: south along column 20, off the level at row 45.
         */
        @Test
        @DisplayName("PROJECT_ROCK with PROJECT_STOP off the level throws, vertical branch")
        void verticalThrowsHereWhereCCrashes() {
            IndexOutOfBoundsException thrown = assertThrows(IndexOutOfBoundsException.class,
                    () -> path(20, 40, 20, 50, FAR, ProjectEnum.PROJECT_ROCK, ProjectEnum.PROJECT_STOP));
            assertEquals("Projection path ends vertically outside the level at y: 45 x: 20",
                    thrown.getMessage());
        }

        /**
         * Diagonal branch: south-east from (40,40), off the level at (45,45).
         */
        @Test
        @DisplayName("PROJECT_ROCK with PROJECT_STOP off the level throws, diagonal branch")
        void diagonalThrowsHereWhereCCrashes() {
            IndexOutOfBoundsException thrown = assertThrows(IndexOutOfBoundsException.class,
                    () -> path(40, 40, 50, 50, FAR, ProjectEnum.PROJECT_ROCK, ProjectEnum.PROJECT_STOP));
            assertEquals("Projection path ends diagonally outside the level at y: 45 x: 45",
                    thrown.getMessage());
        }
    }
}
