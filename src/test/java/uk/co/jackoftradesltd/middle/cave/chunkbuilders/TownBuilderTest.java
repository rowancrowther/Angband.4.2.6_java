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

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.co.jackoftradesltd.middle.cave.Chunk;
import uk.co.jackoftradesltd.middle.cave.Loc;
import uk.co.jackoftradesltd.middle.cave.Square;
import uk.co.jackoftradesltd.middle.cave.chunkbuilders.BuilderType.CaveBuilderResult;
import uk.co.jackoftradesltd.middle.cave.enums.CaveGenerationResult;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks {@link TownBuilder} against C's {@code town_gen} and {@code town_gen_layout} in
 * {@code gen-cave.c}.
 *
 * <p>{@code TownBuilder} is a stub, so only the rule every builder keeps can run: a level comes with
 * success and a failure comes without one. The rest describe what the written builder must do on a
 * first visit, and are disabled until it exists. They will also need the shipped
 * {@code constants.txt}, {@code terrain.txt} and {@code dungeon_profile.txt} loaded, which this class
 * does not yet do. The return visit, where C copies the saved town off its chunk list, has no test
 * here.
 *
 * <p>Class TownBuilderTest coded on 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class TownBuilderTest {
    /**
     * Why the tests of the finished builder do not run.
     *
     * <p>Field NOT_PORTED coded on 270102, commented in full on 270102.
     */
    private static final String NOT_PORTED = "TownBuilder.build is a stub: town_gen not ported yet";

    /**
     * How many towns each disabled test builds, as the layout is random.
     *
     * <p>Field ATTEMPTS coded on 270102, commented in full on 270102.
     */
    private static final int ATTEMPTS = 20;

    /**
     * The features {@code terrain.txt} gives the {@code SHOP} flag, in file order. C counts them to
     * get {@code z_info->store_max}, and {@code town_gen_layout} builds one store for each.
     *
     * <p>Field STORES coded on 270102, commented in full on 270102.
     */
    private static final List<TerrainFlags> STORES = List.of(
            TerrainFlags.FEAT_STORE_GENERAL, TerrainFlags.FEAT_STORE_ARMOR,
            TerrainFlags.FEAT_STORE_WEAPON, TerrainFlags.FEAT_STORE_BOOK,
            TerrainFlags.FEAT_STORE_ALCHEMY, TerrainFlags.FEAT_STORE_MAGIC,
            TerrainFlags.FEAT_STORE_BLACK, TerrainFlags.FEAT_HOME);

    /**
     * A new player at depth 0, where C's {@code choose_profile} picks the town.
     *
     * <p>Function playerInTown coded on 270102, commented in full on 270102.
     */
    private static Player playerInTown() {
        Player player = new Player();
        player.setDepth(0);
        return player;
    }

    /**
     * Build a town for a new player, failing the test if none comes back.
     *
     * <p>Function buildTown coded on 270102, commented in full on 270102.
     */
    private static Chunk buildTown(Player player) {
        Chunk chunk = new TownBuilder().build(player, 0, 0).chunk();
        assertNotNull(chunk, "no town built");
        return chunk;
    }

    /**
     * C returns a chunk and leaves {@code p_error} unset, or returns {@code NULL} and sets it. So
     * the chunk is missing exactly when the result is not {@code SUCCESS}, and the result itself is
     * never {@code null}. This holds for the stub and for the finished builder.
     *
     * <p>Function aChunkComesBackExactlyWhenTheAttemptSucceeds coded on 270102, commented in full on
     * 270102.
     */
    @ParameterizedTest
    @CsvSource({"0, 0", "22, 66", "66, 198"})
    void aChunkComesBackExactlyWhenTheAttemptSucceeds(int minHeight, int minWidth) {
        CaveBuilderResult attempt = new TownBuilder().build(playerInTown(), minHeight, minWidth);

        assertNotNull(attempt);
        assertNotNull(attempt.result());
        assertEquals(attempt.result() == CaveGenerationResult.SUCCESS, attempt.chunk() != null);
    }

    /**
     * {@code town_gen} has one exit, which returns the new chunk, and it never writes
     * {@code p_error}. A layout that does not fit is started again inside {@code town_gen_layout}
     * and never reaches the caller.
     *
     * <p>Function everyAttemptSucceeds coded on 270102, commented in full on 270102.
     */
    @Test
    @Disabled(NOT_PORTED)
    void everyAttemptSucceeds() {
        for (int i = 0; i < ATTEMPTS; i++) {
            CaveBuilderResult attempt = new TownBuilder().build(playerInTown(), 0, 0);
            assertSame(CaveGenerationResult.SUCCESS, attempt.result());
            assertNotNull(attempt.chunk());
        }
    }

    /**
     * {@code town_gen} makes its chunk {@code z_info->town_hgt} by {@code z_info->town_wid} and does
     * not read the minimums. The shipped {@code constants.txt} has {@code town-hgt} 22 and
     * {@code town-wid} 66. The rows ask for nothing, for less, for exactly that and for more.
     *
     * <p>Function theSizeIsFixedWhateverIsAskedFor coded on 270102, commented in full on 270102.
     */
    @ParameterizedTest
    @CsvSource({"0, 0", "10, 30", "22, 66", "66, 198"})
    @Disabled(NOT_PORTED)
    void theSizeIsFixedWhateverIsAskedFor(int minHeight, int minWidth) {
        Chunk chunk = new TownBuilder().build(playerInTown(), minHeight, minWidth).chunk();

        assertNotNull(chunk);
        assertEquals(22, chunk.getHeight());
        assertEquals(66, chunk.getWidth());
    }

    /**
     * {@code town_gen_layout} draws the edge in {@code FEAT_PERM} before anything else. Nothing later
     * reaches it: the granite, the floor and the lava stay inside it, and the lots and streets keep
     * at least one grid away.
     *
     * <p>Function theTownIsEdgedWithPermanentWall coded on 270102, commented in full on 270102.
     */
    @Test
    @Disabled(NOT_PORTED)
    void theTownIsEdgedWithPermanentWall() {
        for (int i = 0; i < ATTEMPTS; i++) {
            Chunk chunk = buildTown(playerInTown());
            for (int x = 0; x < chunk.getWidth(); x++) {
                assertPermanentWall(chunk, 0, x);
                assertPermanentWall(chunk, chunk.getHeight() - 1, x);
            }
            for (int y = 0; y < chunk.getHeight(); y++) {
                assertPermanentWall(chunk, y, 0);
                assertPermanentWall(chunk, y, chunk.getWidth() - 1);
            }
        }
    }

    /**
     * {@code town_gen_layout} ends by making one grid {@code FEAT_MORE} and placing the player on it,
     * and it makes no other stairs. Both the player's own grid and the mark on the square must agree.
     *
     * <p>Function thePlayerStandsOnTheOnlyStaircase coded on 270102, commented in full on 270102.
     */
    @Test
    @Disabled(NOT_PORTED)
    void thePlayerStandsOnTheOnlyStaircase() {
        for (int i = 0; i < ATTEMPTS; i++) {
            Player player = playerInTown();
            Chunk chunk = buildTown(player);
            List<Loc> stairs = new ArrayList<>();
            for (int y = 0; y < chunk.getHeight(); y++) {
                for (int x = 0; x < chunk.getWidth(); x++) {
                    Loc grid = Loc.row(y).col(x);
                    if (chunk.getSquare(grid).isStairs()) stairs.add(grid);
                }
            }

            assertEquals(List.of(player.getGrid()), stairs);
            Square square = chunk.getSquare(player.getGrid());
            assertSame(TerrainFlags.FEAT_MORE, square.getFeature().getCode());
            assertTrue(square.isPlayer());
        }
    }

    /**
     * {@code build_store} runs once for each store and sets one door grid to that store's feature, on
     * a lot that was clear floor, so each shop feature is on the level exactly once.
     *
     * <p>Function eachStoreHasOneDoor coded on 270102, commented in full on 270102.
     */
    @Test
    @Disabled(NOT_PORTED)
    void eachStoreHasOneDoor() {
        for (int i = 0; i < ATTEMPTS; i++) {
            Chunk chunk = buildTown(playerInTown());
            List<TerrainFlags> doors = new ArrayList<>();
            for (int y = 0; y < chunk.getHeight(); y++) {
                for (int x = 0; x < chunk.getWidth(); x++) {
                    Square square = chunk.getSquare(Loc.row(y).col(x));
                    if (square.isShop()) doors.add(square.getFeature().getCode());
                }
            }

            assertEquals(STORES, doors.stream().sorted().toList());
        }
    }

    /**
     * Fail unless the grid holds {@code FEAT_PERM}. Shop doors and stairs are permanent too, so this
     * checks the feature and not the flag.
     *
     * <p>Function assertPermanentWall coded on 270102, commented in full on 270102.
     */
    private static void assertPermanentWall(Chunk chunk, int y, int x) {
        Loc grid = Loc.row(y).col(x);
        assertSame(TerrainFlags.FEAT_PERM, chunk.getSquare(grid).getFeature().getCode(), "grid " + grid);
    }
}
