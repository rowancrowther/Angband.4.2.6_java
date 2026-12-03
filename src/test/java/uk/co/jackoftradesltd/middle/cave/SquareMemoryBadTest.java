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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link Square#isMemoryBad(Chunk, Loc)}, the port of C's {@code square_ismemorybad}
 * ({@code cave-square.c}):
 *
 * <pre>
 * return !square_isknown(c, grid)
 *     || square(player-&gt;cave, grid)-&gt;feat != square(cave, grid)-&gt;feat;
 * </pre>
 *
 * <p>Each test pins one reading of that. The grid is bad when the player does not know it, whatever
 * the live terrain is; it is good when the player's remembered feature is the live one; it is bad
 * when the two differ. Before either operand runs, the port's own guards answer {@code true} for a
 * missing piece: no player, no remembered cave, no remembered square (an out-of-bounds grid), no
 * remembered feature, and the same three for the live level. C has no such guards, since its
 * features are indexes that cannot be missing; each guard has a test here. The method reads nothing
 * of the {@code Square} it is called on, so every answer here is asserted from several receivers.
 *
 * <p>C's {@code cave} and {@code player} are globals, which the port reads through
 * {@code GameState}; each test sets them to the level and the player it builds and puts back what
 * it found. The features are built directly, so the only terrain in play is the code each is given.
 *
 * <p>Class SquareMemoryBadTest coded on 261201, commented in full on 261201, guard pins added and
 * the known-test-first wording corrected on 261203.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class SquareMemoryBadTest {

    /**
     * The chunks' width, in grids.
     */
    private static final int WIDTH = 9;

    /**
     * The chunks' height, in grids. Different from {@link #WIDTH}, so a transposed index fails.
     */
    private static final int HEIGHT = 5;

    /**
     * A grid on the level, off the diagonal.
     */
    private static final Loc GRID = Loc.row(2).col(6);

    /**
     * A different grid on the level.
     */
    private static final Loc OTHER = Loc.row(3).col(1);

    /**
     * The live level, C's {@code cave}.
     */
    private Chunk level;

    /**
     * The player's remembered copy of it, C's {@code player->cave}.
     */
    private Chunk memory;

    /**
     * The player they belong to.
     */
    private Player player;

    /**
     * The {@code GameState} level found on entry, put back afterwards.
     */
    private Chunk savedCave;

    /**
     * The {@code GameState} player found on entry, put back afterwards.
     */
    private Player savedPlayer;

    /**
     * A square that is none of the grids under test. {@code isMemoryBad} never reads its receiver,
     * so this must give the same answers as a square taken from the level.
     */
    private Square stranger;

    /**
     * Builds a live level and a remembered copy, with everything remembered as {@code FEAT_NONE},
     * and makes them the current level and player.
     */
    @BeforeEach
    void newLevel() {
        savedCave = GameState.getCave();
        savedPlayer = GameState.getPlayer();

        player = new Player();
        level = new Chunk("level", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, player);
        memory = new Chunk("memory", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, player);
        level.setCurrentLevel(level);
        memory.setCurrentLevel(level);
        player.setCave(memory);
        GameState.setCave(level);
        GameState.setPlayer(player);

        stranger = new Square(null, 0, 0);
    }

    /**
     * Puts the {@code GameState} level and player back as the test found them.
     */
    @AfterEach
    void restoreGameState() {
        GameState.setCave(savedCave);
        GameState.setPlayer(savedPlayer);
    }

    /**
     * Builds a feature of the given terrain code, with no flags.
     *
     * @param code the terrain code
     * @return a bare feature
     */
    private static Feature feature(TerrainFlags code) {
        return new Feature(code, "", "", TerrainFlags.FEAT_NONE, 0, 0,
                new Flag<>(TerrainFeatureFlags.class), null, "", "", "", "", "",
                "", "", MonsterRaceFlag.RF_NONE);
    }

    /**
     * The receivers every answer is asserted from: a square on neither chunk, and the square at the
     * grid on each of the two chunks.
     *
     * @param grid the grid the question is about
     * @return three squares that should all give the same answer
     */
    private Square[] receivers(Loc grid) {
        return new Square[]{stranger, level.getSquare(grid), memory.getSquare(grid)};
    }

    /**
     * C's first operand: a grid the player has no terrain memory of is bad, even though the live
     * level holds a floor there. The remembered grid is {@code FEAT_NONE}, so
     * {@code square_isknown} is false.
     */
    @Test
    @DisplayName("a grid the player does not know is bad")
    void unknownGridIsBad() {
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));

        for (Square receiver : receivers(GRID)) {
            assertTrue(receiver.isMemoryBad(level, GRID));
            assertTrue(receiver.isMemoryBad(memory, GRID));
        }
    }

    /**
     * C's second operand, false: the remembered feature is the live one, so the memory is good. The
     * two features are separate objects with the same terrain code, which is what C's comparison of
     * two indexes comes to.
     */
    @Test
    @DisplayName("a remembered feature that is the live one is good")
    void matchingFeatureIsGood() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));

        for (Square receiver : receivers(GRID)) {
            assertFalse(receiver.isMemoryBad(level, GRID));
            assertFalse(receiver.isMemoryBad(memory, GRID));
        }
    }

    /**
     * C's second operand, true: the player remembers a floor where the live level now has a closed
     * door, so the memory is wrong.
     */
    @Test
    @DisplayName("a remembered feature that differs from the live one is bad")
    void differingFeatureIsBad() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_CLOSED));

        for (Square receiver : receivers(GRID)) {
            assertTrue(receiver.isMemoryBad(level, GRID));
            assertTrue(receiver.isMemoryBad(memory, GRID));
        }
    }

    /**
     * The answer is about the grid it is given: a grid remembered as the live feature is good while
     * another grid the player has never seen is bad.
     */
    @Test
    @DisplayName("the answer is per grid")
    void answerIsPerGrid() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        level.getSquare(OTHER).setFeature(feature(TerrainFlags.FEAT_FLOOR));

        assertFalse(stranger.isMemoryBad(level, GRID));
        assertTrue(stranger.isMemoryBad(level, OTHER));
    }

    /**
     * C's {@code square_isknown} answers false for a chunk that is neither {@code cave} nor
     * {@code player->cave}, so a third chunk is bad even when the memory and the live level agree
     * at the grid.
     */
    @Test
    @DisplayName("a chunk that is neither the live level nor the memory is bad")
    void strangerChunkIsBad() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        Chunk third = new Chunk("third", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, player);
        third.setCurrentLevel(level);

        assertTrue(stranger.isMemoryBad(third, GRID));
    }

    /**
     * With no remembered cave there is nothing to compare. The port's guard for it answers
     * {@code true} before {@code isKnown} runs, so the remembered cave is never dereferenced;
     * without the guard this would throw instead of answering {@code true}.
     */
    @Test
    @DisplayName("with no remembered cave the grid is bad, and nothing is dereferenced")
    void noRememberedCaveIsBad() {
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        player.setCave(null);

        assertTrue(stranger.isMemoryBad(level, GRID));
    }

    /**
     * A remembered grid with no feature at all. C's remembered feature is an index and cannot be
     * missing; the nearest it has is {@code FEAT_NONE}, which {@code square_isknown} reads as
     * unknown, so {@code square_ismemorybad} answers {@code true}. The port can hold {@code null}
     * there, and it has to give C's answer for that and not throw. Asked through both chunks that
     * {@code isKnown} accepts, because that is where the remembered feature is dereferenced.
     */
    @Test
    @DisplayName("a remembered grid with no feature is bad, and nothing is dereferenced")
    void nullRememberedFeatureIsBad() throws ReflectiveOperationException {
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        // setFeature is @NotNull, and the IDE's runner enforces that, so the null goes in by field.
        Field feat = Square.class.getDeclaredField("feat");
        feat.setAccessible(true);
        feat.set(memory.getSquare(GRID), null);

        for (Square receiver : receivers(GRID)) {
            assertTrue(receiver.isMemoryBad(level, GRID));
            assertTrue(receiver.isMemoryBad(memory, GRID));
        }
    }

    /**
     * Puts {@code null} in a square's feature by field, since {@code setFeature} is {@code @NotNull}
     * and the IDE's runner enforces that.
     *
     * @param square the square to strip
     * @throws ReflectiveOperationException if the field is no longer there
     */
    private static void clearFeature(Square square) throws ReflectiveOperationException {
        Field feat = Square.class.getDeclaredField("feat");
        feat.setAccessible(true);
        feat.set(square, null);
    }

    /**
     * Makes the grid good, so that each guard test below can only be true because of its own guard:
     * the same set-up, left alone, is asserted false first.
     */
    private void rememberFloorAtGrid() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        assertFalse(stranger.isMemoryBad(level, GRID), "the control grid should be good");
    }

    /**
     * With no player there is no remembered cave to read; C would dereference {@code player}. The
     * port answers {@code true}.
     */
    @Test
    @DisplayName("with no player the grid is bad")
    void noPlayerIsBad() {
        rememberFloorAtGrid();
        GameState.setPlayer(null);

        assertTrue(stranger.isMemoryBad(level, GRID));
    }

    /**
     * A grid outside the remembered cave has no remembered square at all. C asserts the grid is in
     * bounds; the port's {@code Chunk.getSquare} answers {@code null} and the method answers
     * {@code true}. The grid is one row past the bottom of both chunks.
     */
    @Test
    @DisplayName("an out-of-bounds grid has no remembered square and is bad")
    void noRememberedSquareIsBad() {
        rememberFloorAtGrid();

        assertTrue(stranger.isMemoryBad(level, Loc.row(HEIGHT).col(0)));
    }

    /**
     * With no live level there is nothing to compare the memory with.
     */
    @Test
    @DisplayName("with no live level the grid is bad")
    void noLiveCaveIsBad() {
        rememberFloorAtGrid();
        GameState.setCave(null);

        assertTrue(stranger.isMemoryBad(level, GRID));
    }

    /**
     * The grid is inside the remembered cave but outside the live level, which is a smaller chunk,
     * so the live square is missing while the remembered one is there.
     */
    @Test
    @DisplayName("a grid with no live square is bad")
    void noLiveSquareIsBad() {
        rememberFloorAtGrid();
        Chunk small = new Chunk("small", 0, 0, 0, 0, 0, false, 2, 2, 0, 4, -1, 0, player);
        small.setCurrentLevel(small);
        GameState.setCave(small);

        assertTrue(stranger.isMemoryBad(level, GRID));
    }

    /**
     * The live square is there but holds no feature, while the remembered one does.
     */
    @Test
    @DisplayName("a live square with no feature is bad, and nothing is dereferenced")
    void noLiveFeatureIsBad() throws ReflectiveOperationException {
        rememberFloorAtGrid();
        clearFeature(level.getSquare(GRID));

        assertTrue(stranger.isMemoryBad(level, GRID));
    }
}
