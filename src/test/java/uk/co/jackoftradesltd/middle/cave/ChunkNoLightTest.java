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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@code Chunk.noLight}, the port of C's {@code no_light} ({@code cave-view.c}).
 *
 * <p>The C is one line — {@code return (!square_isseen(cave, p->grid))} — so the tests are about
 * what that line means rather than about branches it does not have. Three things are worth
 * pinning down. The answer comes from {@code SQUARE_SEEN} at the player's <em>own</em> grid, not
 * from any light the player carries and not from a neighbouring grid; it inverts, so a seen grid
 * must answer false; and it must follow the player, so moving between a seen grid and an unseen
 * one flips the answer with nothing else changed.
 *
 * <p>A fourth pin covers blindness. C's {@code update_view} marks the player's grid seen whenever
 * the player has light, and {@code update_one} then clears {@code SQUARE_SEEN} from every grid of a
 * blind player, so a blind player with a lit torch still gets {@code no_light} true. The test marks
 * the grid seen by hand, as the light branch of {@code update_view} would, and runs the real
 * {@code updateOne} over it.
 *
 * <p>The seen grid and the dark grid are both off the diagonal and are not each other's transpose,
 * so a chunk indexing {@code squares[x][y]} would fail here rather than agree with itself. The
 * chunk is not square for the same reason.
 *
 * <p>The out-of-bounds test records a deliberate divergence rather than a bug, listed under Chunk in
 * {@code docs/Accepted_Deviations.md}. C asserts the grid is in
 * bounds and would abort; {@link Chunk#squareIsSeen(Loc)} answers false out of bounds, so the port
 * reports an out-of-bounds player as being in the dark. The test states the port's behaviour, and
 * it is the test to change if that guard ever becomes an exception.
 *
 * <p>Class ChunkNoLightTest coded on 260828, commented in full on 260828, blindness pin added on
 * 261130.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkNoLightTest {

    /**
     * The chunk's width, in grids. Different from {@link #HEIGHT} so that a transposed index shows.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids. Different from {@link #WIDTH} so that a transposed index shows.
     */
    private static final int HEIGHT = 6;

    /**
     * A grid the tests mark as seen. Off the diagonal, and inside the level.
     */
    private static final Loc SEEN = Loc.row(1).col(7);

    /**
     * A grid the tests leave unseen. Off the diagonal, and the transpose of no grid used here.
     */
    private static final Loc DARK = Loc.row(4).col(2);

    /**
     * A grid outside the level, for the bounds test.
     */
    private static final Loc OUTSIDE = Loc.row(-1).col(-1);

    /**
     * The level under test.
     */
    private Chunk level;

    /**
     * The player whose grid is asked about.
     */
    private Player player;

    /**
     * A small level with a player attached, every grid starting with empty info flags.
     */
    @BeforeEach
    void newLevel() {
        player = new Player();
        level = new Chunk("test level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);
    }

    /**
     * Moves the player to a grid. {@code Player} has no setter for its grid — placing a character
     * is the dungeon's job, and that is not ported — so the field is set directly.
     *
     * @param grid the grid to stand the player on
     */
    private void placePlayer(Loc grid) {
        try {
            Field field = Player.class.getDeclaredField("grid");
            field.setAccessible(true);
            field.set(player, grid);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Player.grid is no longer reachable", e);
        }
    }

    /**
     * Marks a grid of the level under test as seen.
     *
     * @param grid the grid to mark
     */
    private void markSeen(Loc grid) {
        level.getSquare(grid).sqInfoOn(SquareEnum.SQUARE_SEEN);
    }

    /**
     * Blinds the player, or restores their sight. {@code Player} has no setter that skips the
     * timed-effect machinery, so the map is set directly.
     *
     * @param turns the turns of {@code TMD_BLIND} left, zero for a sighted player
     */
    @SuppressWarnings("unchecked")
    private void blind(int turns) {
        try {
            Field field = Player.class.getDeclaredField("timed");
            field.setAccessible(true);
            ((Map<TimedEffect, Integer>) field.get(player)).put(TimedEffect.TMD_BLIND, turns);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot reach Player.timed", e);
        }
    }

    /**
     * Runs the private {@code Chunk.updateOne} over one grid, the sweep that clears
     * {@code SQUARE_SEEN} for a blind player.
     *
     * @param grid the grid to settle
     */
    private void updateOne(Loc grid) {
        try {
            Method method = Chunk.class.getDeclaredMethod("updateOne", Loc.class);
            method.setAccessible(true);
            method.invoke(level, grid);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("updateOne threw", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot reach updateOne", e);
        }
    }

    /**
     * A player standing on a seen grid is not in the dark, whatever light they carry.
     */
    @Test
    @DisplayName("a seen grid is not dark")
    void seenGridIsNotDark() {
        markSeen(SEEN);
        placePlayer(SEEN);

        assertFalse(level.noLight());
    }

    /**
     * A player standing on an unseen grid is in the dark. This is the default state of every grid
     * of a fresh chunk, so it is also the answer before any view calculation has run.
     */
    @Test
    @DisplayName("an unseen grid is dark")
    void unseenGridIsDark() {
        placePlayer(DARK);

        assertTrue(level.noLight());
    }

    /**
     * Only the player's own grid counts. A seen grid elsewhere on the level does not light the
     * player up, which is what would happen if the method looked at the chunk rather than the grid.
     */
    @Test
    @DisplayName("a seen grid elsewhere does not help")
    void seenGridElsewhereIsIgnored() {
        markSeen(SEEN);
        placePlayer(DARK);

        assertTrue(level.noLight());
    }

    /**
     * The answer follows the player. Both grids are set up once and only the player moves, so a
     * method that cached its answer, or read a fixed grid, would fail one half of this.
     */
    @Test
    @DisplayName("the answer tracks the player's grid")
    void answerFollowsThePlayer() {
        markSeen(SEEN);

        placePlayer(SEEN);
        assertFalse(level.noLight());

        placePlayer(DARK);
        assertTrue(level.noLight());
    }

    /**
     * A player outside the level counts as being in the dark. C asserts here instead; see the class
     * comment.
     */
    @Test
    @DisplayName("a grid outside the level is dark")
    void outOfBoundsGridIsDark() {
        placePlayer(OUTSIDE);

        assertTrue(level.noLight());
    }

    /**
     * Blindness puts a player in the dark whatever light they carry. The grid is marked seen as
     * {@code update_view} does for a player with light, then {@code update_one} runs with the
     * player blind and takes {@code SQUARE_SEEN} off it, as C's does. The same sweep for a sighted
     * player leaves the grid seen, so the dark answer comes from the blindness and not from the
     * sweep itself. {@code SQUARE_WASSEEN} is left off so that the sweep has no redraw to raise.
     */
    @Test
    @DisplayName("a blind player with a seen grid is dark")
    void blindPlayerIsDarkWhateverTheirLight() {
        markSeen(SEEN);
        placePlayer(SEEN);

        updateOne(SEEN);
        assertFalse(level.noLight(), "a sighted player on a seen grid is not in the dark");

        blind(4);
        updateOne(SEEN);
        assertTrue(level.noLight(), "a blind player on the same grid is");
    }
}
