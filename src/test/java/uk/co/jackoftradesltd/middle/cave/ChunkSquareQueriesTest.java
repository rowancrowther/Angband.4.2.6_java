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

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.game.globals.registry.TerrainRegistry;
import uk.co.jackoftradesltd.middle.monsters.Monster;
import uk.co.jackoftradesltd.middle.monsters.MonsterRace;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the package-visible grid queries on {@link Chunk} that no other test class names:
 * {@code squareIsGlow}, {@code squareIsTrap}, {@code squareIsPlayer}, {@code squareHasInfoFlag},
 * {@code squareIsLit}, {@code getPileIterator}, {@code getMonster}, {@code squareIsBelievedWall},
 * {@code squareMemorize} and {@code squareSetKnownFeat}.
 *
 * <p>Almost every one is a bounds guard in front of a one-line read of the {@link Square}, so each
 * group pins the same three things: the flag set answers {@code true}, the flag clear answers
 * {@code false}, and a grid off the level answers {@code false} where C would assert. The grids are
 * off the diagonal in a chunk that is not square, so a transposed index shows.
 *
 * <p>The private predicates in {@code Chunk} (the {@code squareIs...} family) have no pin here
 * because a test cannot reach them; they are exercised through their package-visible callers.
 * {@code deleteMonsterIndex}, {@code squareNoteSpot} and {@code squareRevealTrap} are private stubs
 * and cannot be named from a test either.
 *
 * <p>The terrain registry is seeded here and put back afterwards, because {@code isKnown} asks a
 * feature whether it is {@code FEAT_NONE} and a class relying on an earlier reader having loaded
 * {@code terrain.txt} would pass in a full run and fail alone.
 *
 * <p>Test class ChunkSquareQueriesTest coded on 261126, squareSetKnownFeat test tightened on 261129.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkSquareQueriesTest {

    /**
     * The chunk's width, in grids. Different from {@link #HEIGHT} so a transposed index shows.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 6;

    /**
     * The grid the tests act on: inside the level, off the diagonal, and not on the edge, so it
     * passes the fully-in-bounds test.
     */
    private static final Loc GRID = Loc.row(2).col(6);

    /**
     * A second grid, left alone, to show that a write lands only where it was aimed.
     */
    private static final Loc OTHER = Loc.row(3).col(2);

    /**
     * A grid off the level.
     */
    private static final Loc OFF = Loc.row(HEIGHT + 3).col(WIDTH + 3);

    /**
     * The "nothing known" feature, C's {@code FEAT_NONE}.
     */
    private static Feature none;

    /**
     * A wall: not projectable.
     */
    private static Feature granite;

    /**
     * A floor: passable and projectable.
     */
    private static Feature floor;

    /**
     * The registry's features before this class replaced them.
     */
    private static List<Feature> savedFeatures;

    /**
     * The live level.
     */
    private Chunk level;

    /**
     * The player's remembered copy.
     */
    private Chunk memory;

    /**
     * Seeds the terrain registry with three features of this file's own making.
     */
    @BeforeAll
    static void seedTerrain() {
        try {
            savedFeatures = new ArrayList<>(TerrainRegistry.getFeatures());
        } catch (NullPointerException notLoaded) {
            savedFeatures = null;
        }

        none = feature(TerrainFlags.FEAT_NONE, "unknown grid");
        granite = feature(TerrainFlags.FEAT_GRANITE, "granite wall");
        floor = feature(TerrainFlags.FEAT_FLOOR, "open floor",
                TerrainFeatureFlags.TF_PASSABLE, TerrainFeatureFlags.TF_PROJECT);

        TerrainRegistry.setFeatures(List.of(none, granite, floor));
    }

    /**
     * Puts the registry back.
     */
    @AfterAll
    static void restoreTerrain() {
        TerrainRegistry.setFeatures(savedFeatures);
    }

    /**
     * Builds a feature carrying only the code, name and flags a test needs.
     *
     * @param code  the terrain code
     * @param name  the feature's name
     * @param setOn the terrain flags to switch on
     * @return the feature
     */
    private static Feature feature(TerrainFlags code, String name, TerrainFeatureFlags... setOn) {
        Flag<TerrainFeatureFlags> flags = new Flag<>(TerrainFeatureFlags.class);
        for (TerrainFeatureFlags flag : setOn) flags.on(flag);

        return new Feature(code, name, "", null, 0, 0, flags, null,
                null, null, null, null, null, null, null, null);
    }

    /**
     * A race with nothing set; its presence is what makes a monster live.
     *
     * @return a bare race
     */
    private static MonsterRace liveRace() {
        return new MonsterRace("test", "", "", null, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                null, null, List.of(), 0, 0, null, null,
                List.of(), List.of(), List.of(), List.of(), List.of(), 0, null);
    }

    /**
     * Builds a live level and its remembered copy, both laid with granite.
     */
    @BeforeEach
    void newLevel() {
        Player player = new Player();
        level = new Chunk("level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);
        memory = new Chunk("memory", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);

        level.setCurrentLevel(level);
        memory.setCurrentLevel(level);
        player.setCave(memory);
        GameState.setCave(level);

        lay(level, granite);
        lay(memory, granite);
    }

    /**
     * Leaves no live level behind, since it is global static state.
     */
    @AfterEach
    void clearCave() {
        GameState.setCave(null);
    }

    /**
     * Puts one feature on every grid of a chunk.
     *
     * @param chunk   the chunk to lay
     * @param feature the feature to lay it with
     */
    private static void lay(Chunk chunk, Feature feature) {
        for (int y = 0; y < HEIGHT; y++)
            for (int x = 0; x < WIDTH; x++)
                chunk.getSquare(Loc.row(y).col(x)).setFeature(feature);
    }

    /**
     * The flag readers: glow, trap, player, light and the general info-flag test.
     */
    @Nested
    @DisplayName("flag readers")
    class FlagReaders {

        /**
         * {@code squareIsGlow} reads {@code SQUARE_GLOW} on the one grid and nowhere else.
         */
        @Test
        @DisplayName("squareIsGlow follows SQUARE_GLOW on the grid")
        void glow() {
            assertFalse(level.squareIsGlow(GRID));

            level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_GLOW);

            assertTrue(level.squareIsGlow(GRID));
            assertFalse(level.squareIsGlow(OTHER), "a different grid is untouched");
            assertFalse(level.squareIsGlow(OFF), "off the level answers false");
        }

        /**
         * {@code squareIsTrap} reads the {@code SQUARE_TRAP} marker, not the trap list.
         */
        @Test
        @DisplayName("squareIsTrap follows SQUARE_TRAP on the grid")
        void trap() {
            assertFalse(level.squareIsTrap(GRID));

            level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);

            assertTrue(level.squareIsTrap(GRID));
            assertFalse(level.squareIsTrap(OTHER));
            assertFalse(level.squareIsTrap(OFF));
        }

        /**
         * {@code squareIsPlayer} is true for a negative occupant, which is how the player is stored,
         * and false for a monster index.
         */
        @Test
        @DisplayName("squareIsPlayer is true only for a negative occupant")
        void player() {
            assertFalse(level.squareIsPlayer(GRID));

            level.getSquare(GRID).setMonsterIndex(1);
            assertFalse(level.squareIsPlayer(GRID), "a monster is not the player");

            level.getSquare(GRID).setMonsterIndex(-1);
            assertTrue(level.squareIsPlayer(GRID));
            assertFalse(level.squareIsPlayer(OFF));
        }

        /**
         * {@code squareIsLit} reads the light level, not the glow flag.
         */
        @Test
        @DisplayName("squareIsLit reads the light level, not SQUARE_GLOW")
        void lit() {
            level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_GLOW);
            assertFalse(level.squareIsLit(GRID), "glow without light is not lit");

            level.getSquare(OTHER).setLight(1);
            assertTrue(level.squareIsLit(OTHER));
            assertFalse(level.squareIsLit(OFF));
        }

        /**
         * {@code squareHasInfoFlag} tests exactly the flag it is given.
         */
        @Test
        @DisplayName("squareHasInfoFlag tests the flag it is given")
        void infoFlag() {
            level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_GLOW);

            assertTrue(level.squareHasInfoFlag(GRID, SquareEnum.SQUARE_GLOW));
            assertFalse(level.squareHasInfoFlag(GRID, SquareEnum.SQUARE_TRAP), "another flag is clear");
            assertFalse(level.squareHasInfoFlag(OFF, SquareEnum.SQUARE_GLOW));
        }
    }

    /**
     * The object pile iterator.
     */
    @Nested
    @DisplayName("getPileIterator")
    class PileIterator {

        /**
         * A grid with nothing on it yields an empty iterator.
         */
        @Test
        @DisplayName("an empty grid yields nothing")
        void empty() {
            assertFalse(level.getPileIterator(GRID).hasNext());
        }

        /**
         * Objects on the grid come back, and only those on that grid.
         */
        @Test
        @DisplayName("it walks the objects on that grid only")
        void walksThePile() {
            ItemObject item = new ItemObject();
            level.getSquare(GRID).getObjectPile().insert(item);

            Iterator<ItemObject> it = level.getPileIterator(GRID);

            assertTrue(it.hasNext());
            assertSame(item, it.next());
            assertFalse(it.hasNext());
            assertFalse(level.getPileIterator(OTHER).hasNext());
        }
    }

    /**
     * {@code getMonster} delegates to {@code squareMonster}, so it shares its dead-monster check.
     */
    @Nested
    @DisplayName("getMonster")
    class GetMonster {

        /**
         * A live monster in the occupant's slot is returned.
         */
        @Test
        @DisplayName("a live monster is returned")
        void live() {
            Monster monster = new Monster(liveRace(), null, GRID, 0, 0, null, 0, 0, 0, null,
                    null, null, null, null, null, null, 0, 0);
            level.getMonsterRoster().put(1, monster);
            level.getSquare(GRID).setMonsterIndex(1);

            assertSame(monster, level.getMonster(GRID));
        }

        /**
         * A slot whose monster has no race is dead, and answers {@code null}, as C's
         * {@code square_monster} does.
         */
        @Test
        @DisplayName("a monster with no race answers null")
        void raceless() {
            level.getMonsterRoster().put(1, new Monster(null, null, GRID, 0, 0, null, 0, 0, 0, null,
                    null, null, null, null, null, null, 0, 0));
            level.getSquare(GRID).setMonsterIndex(1);

            assertNull(level.getMonster(GRID));
        }

        /**
         * No occupant, the player's negative occupant, and an off-level grid all answer null.
         */
        @Test
        @DisplayName("no monster, the player and off-level all answer null")
        void none() {
            assertNull(level.getMonster(GRID));

            level.getSquare(GRID).setMonsterIndex(-1);
            assertNull(level.getMonster(GRID), "the player is not a monster");

            assertNull(level.getMonster(OFF));
        }
    }

    /**
     * What the player believes about a grid: {@code squareIsBelievedWall}, {@code squareMemorize}
     * and {@code squareSetKnownFeat}.
     */
    @Nested
    @DisplayName("the player's memory")
    class Memory {

        /**
         * A grid off the level, or on its border, is believed to be a wall without asking the
         * player's memory, as C does.
         */
        @Test
        @DisplayName("off-level and border grids are believed walls")
        void offLevelAndBorder() {
            assertTrue(level.squareIsBelievedWall(OFF));
            assertTrue(level.squareIsBelievedWall(Loc.row(0).col(3)), "the top border");
            assertTrue(level.squareIsBelievedWall(Loc.row(2).col(WIDTH - 1)), "the right border");
        }

        /**
         * A grid the player knows nothing about is not believed to be a wall.
         */
        @Test
        @DisplayName("an unknown grid is not believed a wall")
        void unknown() {
            memory.getSquare(GRID).setFeature(none);

            assertFalse(level.squareIsBelievedWall(GRID));
        }

        /**
         * A known grid is a wall exactly when the remembered feature is not projectable. The real
         * feature is irrelevant: it is the memory that is asked.
         */
        @Test
        @DisplayName("a known grid follows the remembered feature, not the real one")
        void known() {
            level.getSquare(GRID).setFeature(floor);
            memory.getSquare(GRID).setFeature(granite);
            assertTrue(level.squareIsBelievedWall(GRID));

            level.getSquare(GRID).setFeature(granite);
            memory.getSquare(GRID).setFeature(floor);
            assertFalse(level.squareIsBelievedWall(GRID));
        }

        /**
         * {@code squareMemorize} copies the real terrain into the player's copy at that grid only.
         */
        @Test
        @DisplayName("squareMemorize copies the real feature into memory at that grid only")
        void memorize() {
            level.getSquare(GRID).setFeature(floor);
            memory.getSquare(GRID).setFeature(none);
            memory.getSquare(OTHER).setFeature(none);

            level.squareMemorize(GRID);

            assertSame(floor, memory.getSquare(GRID).getFeature());
            assertSame(none, memory.getSquare(OTHER).getFeature(), "another grid is untouched");
            assertSame(floor, level.getSquare(GRID).getFeature(), "the real level is not changed");
        }

        /**
         * A chunk that is not the live level writes nothing, as C returns early.
         */
        @Test
        @DisplayName("a chunk that is not the live level memorizes nothing")
        void notTheLiveLevel() {
            Chunk other = new Chunk("other", 0, 0, 0, 0, 0, false,
                    HEIGHT, WIDTH, 0, 4, 0, 0, new Player());
            lay(other, floor);
            memory.getSquare(GRID).setFeature(none);

            other.squareMemorize(GRID);

            assertSame(none, memory.getSquare(GRID).getFeature());
        }

        /**
         * {@code squareSetKnownFeat} writes the feature it is given at that grid of the player's
         * copy, and nowhere else on either chunk.
         */
        @Test
        @DisplayName("squareSetKnownFeat writes the given feature at that grid only")
        void setKnownFeat() {
            level.squareSetKnownFeat(GRID, floor);

            assertSame(floor, memory.getSquare(GRID).getFeature());
            assertSame(granite, level.getSquare(GRID).getFeature(), "the real level is not written");
            assertSame(granite, memory.getSquare(OTHER).getFeature(), "another grid is untouched");
        }

        /**
         * C's {@code square_memorize} does not check the grid, so one off the level is an
         * out-of-range array access in C. The port logs a warning and returns, on the live level and
         * on a chunk that is not the live level alike. Returning means no throw and no write: the
         * sweep checks every grid of the player's copy and of both real chunks, so a write that was
         * clamped, wrapped or transposed on to the level would show as a stray floor.
         */
        @Test
        @DisplayName("squareMemorize on an off-level grid writes nothing anywhere")
        void memorizeOffLevel() {
            Chunk other = new Chunk("other", 0, 0, 0, 0, 0, false,
                    HEIGHT, WIDTH, 0, 4, 0, 0, new Player());
            lay(other, floor);
            Loc[] offLevel = {OFF, Loc.row(-1).col(0), Loc.row(0).col(-1),
                    Loc.row(HEIGHT).col(0), Loc.row(0).col(WIDTH)};

            for (Loc grid : offLevel) {
                assertDoesNotThrow(() -> level.squareMemorize(grid), "live level at " + grid);
                assertDoesNotThrow(() -> other.squareMemorize(grid), "other chunk at " + grid);
            }

            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    Loc grid = Loc.row(y).col(x);
                    assertSame(granite, memory.getSquare(grid).getFeature(),
                            "the player's copy changed at " + grid);
                    assertSame(granite, level.getSquare(grid).getFeature(),
                            "the real level changed at " + grid);
                    assertSame(floor, other.getSquare(grid).getFeature(),
                            "the other chunk changed at " + grid);
                }
            }
        }

        /**
         * C's {@code square_set_known_feat} does not check the grid, so one off the level is an
         * out-of-range array write in C. The port logs a warning and returns. Returning means no
         * throw and no write: the sweep below checks every grid of both chunks, so a write that was
         * clamped, wrapped or transposed on to the level would show as a stray floor.
         */
        @Test
        @DisplayName("squareSetKnownFeat on an off-level grid writes nothing anywhere")
        void setKnownFeatOffLevel() {
            assertDoesNotThrow(() -> level.squareSetKnownFeat(OFF, floor));
            assertDoesNotThrow(() -> level.squareSetKnownFeat(Loc.row(-1).col(0), floor));
            assertDoesNotThrow(() -> level.squareSetKnownFeat(Loc.row(0).col(-1), floor));

            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    Loc grid = Loc.row(y).col(x);
                    assertSame(granite, memory.getSquare(grid).getFeature(),
                            "the player's copy changed at " + grid);
                    assertSame(granite, level.getSquare(grid).getFeature(),
                            "the real level changed at " + grid);
                }
            }
        }
    }
}
