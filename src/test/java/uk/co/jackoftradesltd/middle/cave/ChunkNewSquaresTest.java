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
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.game.globals.registry.TerrainRegistry;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what a new {@link Chunk} puts in its squares: the registry's {@code FEAT_NONE} feature, the
 * Java form of C's zero-filled square.
 *
 * <p>{@code cave_new()} in {@code cave.c} allocates every square with {@code mem_zalloc}, so its
 * {@code feat} is 0 and every square reads {@code f_info[FEAT_NONE]}, the {@code code:NONE} record
 * of {@code terrain.txt}. That record has no mimic, so {@code map_info()} in {@code cave-map.c}
 * keeps the feature index for a never-seen grid. A Java square holds the {@link Feature} itself,
 * so each one must hold that same registry entry; all of them share the one object, as C's squares
 * share the one {@code f_info} slot.
 *
 * <p>Class ChunkNewSquaresTest coded on 261201, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkNewSquaresTest {

    private static final int WIDTH = 5;
    private static final int HEIGHT = 4;

    /**
     * What the registry held before the test, or {@code null} if nothing was loaded.
     */
    private List<Feature> savedFeatures;

    @BeforeEach
    void saveRegistry() {
        try {
            savedFeatures = new ArrayList<>(TerrainRegistry.getFeatures());
        } catch (NullPointerException notLoaded) {
            savedFeatures = null;
        }
    }

    @AfterEach
    void restoreRegistry() {
        TerrainRegistry.setFeatures(savedFeatures);
    }

    private static Chunk newChunk() {
        return new Chunk("test level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, new Player());
    }

    @Test
    @DisplayName("every new square holds the registry's FEAT_NONE feature, the one shared object")
    void everySquareHoldsTheRegistryNone() {
        Feature none = SeededTerrainRegistry.unknownGrid();
        Feature granite = new Feature(TerrainFlags.FEAT_GRANITE, "granite wall", "", null, 0, 0,
                new uk.co.jackoftradesltd.channel.utils.Flag<>(
                        uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags.class),
                null, "", "", "", "", "", "", "",
                uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag.RF_NONE);
        TerrainRegistry.setFeatures(List.of(granite, none));

        Chunk chunk = newChunk();

        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                Loc grid = Loc.row(y).col(x);
                assertSame(none, chunk.getSquare(grid).getFeature(), "grid " + grid);
            }
        }
    }

    @Test
    @DisplayName("a new square reads as the unknown grid and does not mimic, as f_info[FEAT_NONE] does")
    void aNewSquareIsTheUnknownGrid() {
        TerrainRegistry.setFeatures(List.of(SeededTerrainRegistry.unknownGrid()));

        Feature feature = newChunk().getSquare(Loc.row(2).col(3)).getFeature();

        assertAll(
                () -> assertTrue(feature.isNoFeat()),
                () -> assertEquals("unknown grid", feature.getName()),
                () -> assertEquals(2, feature.getPriority()),
                () -> assertNotNull(feature.getDisplayCharacter()),
                () -> assertFalse(feature.isMimicing(), "FEAT_NONE has a NULL mimic pointer"),
                () -> assertSame(feature, feature.getMimic()));
    }

    @Test
    @DisplayName("a chunk built before the terrain is loaded is refused, as cave_new() needs f_info")
    void aChunkNeedsTheTerrainLoaded() {
        TerrainRegistry.setFeatures(null);

        assertThrows(IllegalStateException.class, ChunkNewSquaresTest::newChunk);
    }
}
