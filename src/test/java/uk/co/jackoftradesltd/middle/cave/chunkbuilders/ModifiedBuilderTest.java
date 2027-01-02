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
import uk.co.jackoftradesltd.middle.cave.chunkbuilders.BuilderType.CaveBuilderResult;
import uk.co.jackoftradesltd.middle.cave.enums.CaveGenerationResult;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks {@link ModifiedBuilder} against C's {@code modified_gen} and {@code modified_chunk} in
 * {@code gen-cave.c}.
 *
 * <p>{@code ModifiedBuilder} is a stub, so only the rule every builder keeps can run: a level comes
 * with success and a failure comes without one. The rest describe what the written builder must do,
 * and are disabled until it exists. They will also need the shipped {@code constants.txt},
 * {@code terrain.txt} and {@code dungeon_profile.txt} loaded, which this class does not yet do.
 *
 * <p>Class ModifiedBuilderTest coded on 270102, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ModifiedBuilderTest {
    /**
     * Why the tests of the finished builder do not run.
     *
     * <p>Field NOT_PORTED coded on 270102, commented in full on 270102.
     */
    private static final String NOT_PORTED = "ModifiedBuilder.build is a stub: modified_gen not ported yet";

    /**
     * How many levels each disabled test builds, as the size and contents are random.
     *
     * <p>Field ATTEMPTS coded on 270102, commented in full on 270102.
     */
    private static final int ATTEMPTS = 20;

    /**
     * Run one attempt for a new player at the given depth.
     *
     * <p>Function buildAt coded on 270102, commented in full on 270102.
     */
    private static CaveBuilderResult buildAt(int depth, int minHeight, int minWidth) {
        Player player = new Player();
        player.setDepth(depth);
        return new ModifiedBuilder().build(player, minHeight, minWidth);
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
    @CsvSource({"1, 0, 0", "30, 0, 0", "127, 66, 198"})
    void aChunkComesBackExactlyWhenTheAttemptSucceeds(int depth, int minHeight, int minWidth) {
        CaveBuilderResult attempt = buildAt(depth, minHeight, minWidth);

        assertNotNull(attempt);
        assertNotNull(attempt.result());
        assertEquals(attempt.result() == CaveGenerationResult.SUCCESS, attempt.chunk() != null);
    }

    /**
     * {@code modified_gen} has two failure exits, and both set a reason, so a failure without one
     * cannot come from it.
     *
     * <p>Function aFailureGivesOneOfTheTwoCReasons coded on 270102, commented in full on 270102.
     */
    @Test
    @Disabled(NOT_PORTED)
    void aFailureGivesOneOfTheTwoCReasons() {
        Set<CaveGenerationResult> cResults = Set.of(CaveGenerationResult.SUCCESS,
                CaveGenerationResult.MODIFIED_NOT_CREATED, CaveGenerationResult.CANNOT_PLACE_PLAYER);

        for (int i = 0; i < ATTEMPTS; i++) {
            CaveGenerationResult result = buildAt(10, 0, 0).result();
            assertTrue(cResults.contains(result), result.name());
        }
    }

    /**
     * The smallest and largest sizes C can give, for a level that is not a quest level. They come
     * from running the size lines of {@code modified_gen} over every roll of {@code randint1(10)}
     * and {@code randint0(10)}, with the shipped {@code dungeon-hgt} of 66 and {@code dungeon-wid}
     * of 198. The rows cover each side of the first step in {@code depth / 24}, the depth where only
     * the largest scale is left, a minimum that raises the size, and one above the full dungeon size,
     * which C cuts back.
     *
     * <p>Function theSizeStaysInCsRange coded on 270102, commented in full on 270102.
     */
    @ParameterizedTest
    @CsvSource({
            // depth, minHeight, minWidth, smallest height, smallest width
            "  1,   0,   0, 46, 138",
            " 23,   0,   0, 46, 138",
            " 24,   0,   0, 49, 148",
            "119,   0,   0, 59, 178",
            "120,   0,   0, 62, 188",
            "  1,  60, 180, 60, 180",
            "120,  60, 180, 62, 188",
            "  1,  66, 198, 66, 198",
            "  1, 500, 500, 66, 198"})
    @Disabled(NOT_PORTED)
    void theSizeStaysInCsRange(int depth, int minHeight, int minWidth, int smallestHeight, int smallestWidth) {
        int built = 0;
        for (int i = 0; i < ATTEMPTS; i++) {
            Chunk chunk = buildAt(depth, minHeight, minWidth).chunk();
            if (chunk == null) continue;
            built++;
            assertTrue(chunk.getHeight() >= smallestHeight && chunk.getHeight() <= 66,
                    "height " + chunk.getHeight());
            assertTrue(chunk.getWidth() >= smallestWidth && chunk.getWidth() <= 198,
                    "width " + chunk.getWidth());
        }
        assertTrue(built > 0, "no attempt built a level");
    }

    /**
     * {@code modified_chunk} turns its temporary outer wall back to granite, and
     * {@code modified_gen} then draws the real one, so every edge grid of the finished level is
     * {@code FEAT_PERM}. Nothing placed afterwards can change that: a streamer only converts rock
     * that is not permanent, and everything else goes on an empty floor grid.
     *
     * <p>Function theLevelIsEdgedWithPermanentWall coded on 270102, commented in full on 270102.
     */
    @Test
    @Disabled(NOT_PORTED)
    void theLevelIsEdgedWithPermanentWall() {
        int built = 0;
        for (int i = 0; i < ATTEMPTS; i++) {
            Chunk chunk = buildAt(10, 0, 0).chunk();
            if (chunk == null) continue;
            built++;
            for (int x = 0; x < chunk.getWidth(); x++) {
                assertPermanent(chunk, 0, x);
                assertPermanent(chunk, chunk.getHeight() - 1, x);
            }
            for (int y = 0; y < chunk.getHeight(); y++) {
                assertPermanent(chunk, y, 0);
                assertPermanent(chunk, y, chunk.getWidth() - 1);
            }
        }
        assertTrue(built > 0, "no attempt built a level");
    }

    /**
     * {@code new_player_spot} runs before {@code modified_gen} can succeed, so a finished level
     * always has the player on it, inside the outer wall.
     *
     * <p>Function thePlayerStartsInsideTheOuterWall coded on 270102, commented in full on 270102.
     */
    @Test
    @Disabled(NOT_PORTED)
    void thePlayerStartsInsideTheOuterWall() {
        int built = 0;
        for (int i = 0; i < ATTEMPTS; i++) {
            Player player = new Player();
            player.setDepth(10);
            Chunk chunk = new ModifiedBuilder().build(player, 0, 0).chunk();
            if (chunk == null) continue;
            built++;
            assertTrue(chunk.inBoundsFully(player.getGrid()), "player at " + player.getGrid());
        }
        assertTrue(built > 0, "no attempt built a level");
    }

    /**
     * Fail unless the grid holds {@code FEAT_PERM}.
     *
     * <p>Function assertPermanent coded on 270102, commented in full on 270102.
     */
    private static void assertPermanent(Chunk chunk, int y, int x) {
        Loc grid = Loc.row(y).col(x);
        assertTrue(chunk.getSquare(grid).getFeature().isPermanent(), "grid " + grid);
    }
}
