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
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what a {@link Chunk} built with no player does, as the {@code Chunk.player} field Javadoc
 * states it. C reads the global {@code player} everywhere and tests {@code !player} only inside
 * {@code square_isknown}, and only for a chunk that is not the live level. The port takes the
 * player at construction, so a chunk can be built without one, and each member either copes or
 * throws a {@link NullPointerException}. Three groups throw: the view and lighting family, the
 * knowledge accessors for an in-bounds grid, and the live-level-only members when the chunk is the
 * live level. Everything else, including {@code objectDelete} (which tests for the null itself),
 * carries on.
 *
 * <p>These are Java-side limits with no C counterpart, so each expected throw is a pin on the
 * Javadoc and not on C. If a throw is ever replaced by a guard, the matching test and the field
 * Javadoc change together.
 *
 * <p>Test class ChunkNullPlayerTest coded on 261129, commented in full on 261129.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkNullPlayerTest {

    /**
     * The chunk's width, in grids. Different from {@link #HEIGHT}, so a transposed grid shows up.
     */
    private static final int WIDTH = 8;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 6;

    /**
     * A grid well inside the level, so it passes both bounds tests.
     */
    private static final Loc INSIDE = Loc.row(2).col(3);

    /**
     * A grid on the outer ring: inside the chunk but not fully inside it.
     */
    private static final Loc EDGE = Loc.row(0).col(3);

    /**
     * A grid off the level.
     */
    private static final Loc OFF = Loc.row(-1).col(-1);

    /**
     * A chunk with no player that is not the live level: its current-level pointer is never set.
     */
    private Chunk stranger;

    /**
     * A chunk with no player that is its own live level.
     */
    private Chunk live;

    /**
     * Builds the two chunks, both with a {@code null} player.
     */
    @BeforeEach
    void newChunks() {
        stranger = new Chunk("stranger", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, null);

        live = new Chunk("live", 0, 0, 0, 0, 0, false, HEIGHT, WIDTH, 0, 4, -1, 0, null);
        live.setCurrentLevel(live);
    }

    /**
     * Adds an object to a chunk's master list, standing in for the generation code.
     *
     * @param chunk the chunk to list it in
     * @param item  the object to list
     * @throws ReflectiveOperationException if the list cannot be reached
     */
    @SuppressWarnings("unchecked")
    private static void list(Chunk chunk, ItemObject item) throws ReflectiveOperationException {
        Field field = Chunk.class.getDeclaredField("objects");
        field.setAccessible(true);
        ((List<ItemObject>) field.get(chunk)).add(item);
    }

    /**
     * Calls a {@code private void}/{@code boolean} method taking one {@link Loc} and rethrows
     * whatever it threw, unwrapped, so a test can assert on the real exception.
     *
     * @param chunk  the chunk to call it on
     * @param method the method's name
     * @param grid   the grid to pass
     * @throws Exception whatever the method threw, or a reflection failure
     */
    private static void callPrivate(Chunk chunk, String method, Loc grid) throws Exception {
        Method m = Chunk.class.getDeclaredMethod(method, Loc.class);
        m.setAccessible(true);
        try {
            m.invoke(chunk, grid);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw e;
        }
    }

    /**
     * The members that read the player whatever the grid.
     */
    @Nested
    @DisplayName("the view and lighting family throws")
    class ViewFamily {

        /**
         * {@code updateView} starts with {@code markWasSeen} and then {@code calcLighting}, which
         * reads the player's grid first. With no player that is a null dereference.
         */
        @Test
        @DisplayName("updateView throws")
        void updateViewThrows() {
            assertThrows(NullPointerException.class, live::updateView);
        }

        /**
         * {@code noLight} asks whether the player's own grid is seen, so it needs the player.
         */
        @Test
        @DisplayName("noLight throws")
        void noLightThrows() {
            assertThrows(NullPointerException.class, live::noLight);
        }
    }

    /**
     * The members that reach the player's remembered cave.
     */
    @Nested
    @DisplayName("the knowledge accessors throw for an in-bounds grid")
    class KnowledgeAccessors {

        /**
         * C's {@code square_isknown} tests {@code !player} only for a chunk that is not the live
         * level, and then reads {@code player->cave} for the live one with no guard. The port reads
         * the player for every chunk, so both the live level and a stranger throw.
         */
        @Test
        @DisplayName("isKnown throws on the live level and on a stranger")
        void isKnownThrows() {
            assertThrows(NullPointerException.class, () -> live.isKnown(INSIDE), "live level");
            assertThrows(NullPointerException.class, () -> stranger.isKnown(INSIDE), "stranger");
        }

        /**
         * The bounds test comes first, so a grid off the level answers {@code false} without
         * touching the player. This is the "for any grid that passes their bounds test" clause.
         */
        @Test
        @DisplayName("isKnown answers false off the level, before it reaches the player")
        void isKnownOffLevel() {
            assertFalse(live.isKnown(OFF));
        }

        /**
         * {@code squareIsKnownPassable} asks {@code isKnown} for any in-bounds grid.
         */
        @Test
        @DisplayName("squareIsKnownPassable throws for an in-bounds grid")
        void knownPassableThrows() {
            assertThrows(NullPointerException.class,
                    () -> callPrivate(live, "squareIsKnownPassable", INSIDE));
        }

        /**
         * C returns true at once for a grid that is not fully inside, before it asks what is
         * known, so the outer ring never reaches the player. A grid fully inside does.
         */
        @Test
        @DisplayName("squareIsBelievedWall is true on the ring without a player, and throws inside")
        void believedWall() {
            assertTrue(live.squareIsBelievedWall(EDGE), "outer ring");
            assertTrue(live.squareIsBelievedWall(OFF), "off the level");
            assertThrows(NullPointerException.class, () -> live.squareIsBelievedWall(INSIDE));
        }
    }

    /**
     * The members that read the player only when the chunk is the live level.
     */
    @Nested
    @DisplayName("the live-level-only members")
    class LiveLevelOnly {

        /**
         * On a chunk that is not the live level each of these returns before it gets to the
         * player, so a stranger with no player copes.
         *
         * @throws ReflectiveOperationException if a fixture field cannot be reached
         */
        @Test
        @DisplayName("on a stranger they return without touching the player")
        void strangerCopes() throws ReflectiveOperationException {
            ItemObject item = new ItemObject();
            list(stranger, item);
            Feature feature = stranger.getSquare(INSIDE).getFeature();

            assertDoesNotThrow(() -> stranger.squareMemorize(INSIDE), "squareMemorize");
            assertDoesNotThrow(() -> callPrivate(stranger, "squareForget", INSIDE), "squareForget");
            assertDoesNotThrow(() -> stranger.squareSetKnownFeat(INSIDE, feature),
                    "squareSetKnownFeat");
            assertDoesNotThrow(() -> stranger.squareLightSpot(INSIDE), "squareLightSpot");
            assertDoesNotThrow(() -> stranger.delistObject(item), "delistObject");
            assertFalse(stranger.getObjects().contains(item), "the object was delisted");
        }

        /**
         * On the live level the same calls go on to read the player's remembered cave, so with no
         * player they throw. {@code squareForget} is left out: it looks up the none-terrain from
         * the terrain registry before it reaches {@code squareSetKnownFeat}, so without terrain
         * loaded it fails for another reason, and {@code squareSetKnownFeat} is the call it ends on.
         *
         * @throws ReflectiveOperationException if a fixture field cannot be reached
         */
        @Test
        @DisplayName("on the live level they throw")
        void liveThrows() throws ReflectiveOperationException {
            ItemObject item = new ItemObject();
            list(live, item);
            Feature feature = live.getSquare(INSIDE).getFeature();

            assertThrows(NullPointerException.class, () -> live.squareMemorize(INSIDE),
                    "squareMemorize");
            assertThrows(NullPointerException.class, () -> live.squareSetKnownFeat(INSIDE, feature),
                    "squareSetKnownFeat");
            assertThrows(NullPointerException.class, () -> live.squareLightSpot(INSIDE),
                    "squareLightSpot");
            assertThrows(NullPointerException.class, () -> live.delistObject(item), "delistObject");
        }
    }

    /**
     * What a chunk with no player still does.
     */
    @Nested
    @DisplayName("what copes with no player")
    class Copes {

        /**
         * {@code objectDelete} tests for the player itself and skips its player-upkeep step, so it
         * still removes an unremembered object from the list. This holds on the live level too,
         * because it never reaches {@code player->cave}.
         *
         * @throws ReflectiveOperationException if a fixture field cannot be reached
         */
        @Test
        @DisplayName("objectDelete skips the upkeep step and still deletes")
        void objectDeleteCopes() throws ReflectiveOperationException {
            ItemObject item = new ItemObject();
            list(live, item);

            assertDoesNotThrow(() -> live.objectDelete(null, item));

            assertFalse(live.getObjects().contains(item));
        }

        /**
         * The predicates, accessors and flow maps never look at the player.
         */
        @Test
        @DisplayName("predicates, accessors and the flow maps never read the player")
        void restCopes() {
            assertAll(
                    () -> assertTrue(live.inBounds(INSIDE), "inBounds"),
                    () -> assertTrue(live.inBoundsFully(INSIDE), "inBoundsFully"),
                    () -> assertNotNull(live.getSquare(INSIDE), "getSquare"),
                    () -> assertFalse(live.squareIsLit(INSIDE), "squareIsLit"),
                    () -> assertFalse(live.squareIsSeen(INSIDE), "squareIsSeen"),
                    () -> assertFalse(live.squareHasInfoFlag(INSIDE, SquareEnum.SQUARE_VIEW),
                            "squareHasInfoFlag"),
                    () -> assertNull(live.caveMonster(1), "caveMonster"),
                    () -> assertEquals(0, live.monsterCount(), "monsterCount"),
                    () -> assertDoesNotThrow(live::resetNoise, "resetNoise"),
                    () -> assertDoesNotThrow(live::updateScent, "updateScent"),
                    () -> assertDoesNotThrow(live::decreaseTrapTimeout, "decreaseTrapTimeout"));
        }
    }
}
