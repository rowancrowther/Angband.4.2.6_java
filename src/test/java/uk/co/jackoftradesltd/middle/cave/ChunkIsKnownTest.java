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
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests {@link Chunk#isKnown(Loc)}, the port of C's {@code square_isknown} ({@code cave-square.c}):
 *
 * <pre>
 * if (c != cave &amp;&amp; (!player || c != player-&gt;cave)) return false;
 * if (!player-&gt;cave) return false;
 * return square(player-&gt;cave, grid)-&gt;feat == FEAT_NONE ? false : true;
 * </pre>
 *
 * <p>Each test pins one line of that. The first is the refusal for a chunk that is neither the live
 * level nor the player's remembered copy; the second is the refusal when the player has no
 * remembered cave; the third and fourth are the terrain test itself. The port adds one refusal C
 * does not need, because C asserts: a grid off the level answers {@code false}.
 *
 * <p>The features are built directly, so no terrain registry is involved: {@code isKnown} reads
 * only whether the remembered feature's code is {@code FEAT_NONE}.
 *
 * <p>Test class ChunkIsKnownTest written on 261128.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkIsKnownTest {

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
     * The live level.
     */
    private Chunk level;

    /**
     * The player's remembered copy of it.
     */
    private Chunk memory;

    /**
     * The player they belong to.
     */
    private Player player;

    /**
     * Builds a live level and a remembered copy, with everything remembered as {@code FEAT_NONE}.
     */
    @BeforeEach
    void newLevel() {
        player = new Player();
        level = new Chunk("level", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, player);
        memory = new Chunk("memory", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, player);
        level.setCurrentLevel(level);
        memory.setCurrentLevel(level);
        player.setCave(memory);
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
     * The live level answers from the player's memory: a remembered floor is known, and a grid
     * remembered as {@code FEAT_NONE} is not. The real terrain is irrelevant.
     */
    @Test
    @DisplayName("the live level asks the player's memory, not its own terrain")
    void liveLevelReadsTheMemory() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        level.getSquare(OTHER).setFeature(feature(TerrainFlags.FEAT_FLOOR));

        assertTrue(level.isKnown(GRID));
        assertFalse(level.isKnown(OTHER), "real terrain is not memory");
    }

    /**
     * The remembered copy answers from itself, so a floor in its own squares is known.
     */
    @Test
    @DisplayName("the player's remembered copy asks itself")
    void memoryReadsItself() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));

        assertTrue(memory.isKnown(GRID));
        assertFalse(memory.isKnown(OTHER));
    }

    /**
     * C's first line: a chunk that is neither the live level nor the player's remembered copy
     * answers {@code false}, even where the memory holds real terrain at that grid.
     */
    @Test
    @DisplayName("a chunk that is neither the live level nor the memory answers false")
    void strangerAnswersFalse() {
        memory.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        Chunk stranger = new Chunk("stranger", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, player);
        stranger.setCurrentLevel(level);

        assertFalse(stranger.isKnown(GRID));
    }

    /**
     * C's second line: with no remembered cave there is nothing to ask, so the live level answers
     * {@code false}.
     */
    @Test
    @DisplayName("the live level answers false while the player has no remembered cave")
    void noRememberedCaveAnswersFalse() {
        level.getSquare(GRID).setFeature(feature(TerrainFlags.FEAT_FLOOR));
        player.setCave(null);

        assertFalse(level.isKnown(GRID));
    }

    /**
     * The port's own refusal, where C asserts: a grid off the level is never known, on either
     * chunk, and the answer does not depend on the memory holding anything there.
     */
    @Test
    @DisplayName("a grid off the level answers false")
    void offLevelAnswersFalse() {
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                memory.getSquare(Loc.row(y).col(x)).setFeature(feature(TerrainFlags.FEAT_FLOOR));
            }
        }

        for (Loc grid : new Loc[]{Loc.row(-1).col(0), Loc.row(0).col(-1),
                Loc.row(HEIGHT).col(0), Loc.row(0).col(WIDTH)}) {
            assertFalse(level.isKnown(grid), "level at " + grid);
            assertFalse(memory.isKnown(grid), "memory at " + grid);
        }
    }
}
