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
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.data.EventDataGrid;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.game.event.EventHandlerInterface;
import uk.co.jackoftradesltd.middle.game.event.EventsHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.middle.player.enums.PlayerRedraw;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link Chunk#squareLightSpot}, {@link Chunk#decreaseTrapTimeout} and the level-generation
 * stubs beside them.
 *
 * <p>{@code squareLightSpot} is the level's way of telling the interface that one grid has changed,
 * and it does two things at once: raises the item-list redraw on the player and signals a map event
 * for the grid. Both halves are asserted, and so is the guard — a grid off the level is ignored
 * rather than signalled, which is what lets the trap sweep below call it for every grid without
 * checking.
 *
 * <p>The coordinate order in that signal is worth pinning: it is sent x-then-y where the rest of the
 * class works y-then-x, deliberately, because that is what C does. A test is the only place that
 * asymmetry is written down.
 *
 * <p>The stubs are covered too, and stated as stubs. A test that calls one and asserts it does
 * nothing is not much of a test, but it does say plainly which methods are not yet ported — and it
 * fails the day one of them starts doing something without its tests being written.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkTrapsAndStubsTest {

    /**
     * The level under test.
     */
    private Chunk level;

    /**
     * The player it belongs to.
     */
    private Player player;

    /**
     * The bus this test listens on.
     */
    private CapturingBus bus;

    /**
     * The bus the engine had before.
     */
    private EventsHandler realBus;

    /**
     * The player the game held before.
     */
    private Player savedPlayer;

    /**
     * The cave the game held before.
     */
    private Chunk savedCave;

    /**
     * Puts the bus, player and cave back.
     */
    @AfterEach
    void tearDown() {
        GameEngine.setEventsBusHandler(realBus);
        GameState.setPlayer(savedPlayer);
        GameState.setCave(savedCave);
    }

    /**
     * Wires a level, a player and a capturing bus.
     */
    @BeforeEach
    void setUp() {
        savedPlayer = GameState.getPlayer();
        savedCave = GameState.getCave();
        realBus = GameEngine.getEventsBusHandler();

        player = new Player();
        level = new Chunk("level", 0, 0, 0, 0, 0, false, 6, 6, 0, 4, 0, 0, player);
        player.setCave(new Chunk("known", 0, 0, 0, 0, 0, false, 6, 6, 0, 4, 0, 0, player));
        GameState.setPlayer(player);
        GameState.setCave(level);
        level.setCurrentLevel(level);

        bus = new CapturingBus();
        GameEngine.setEventsBusHandler(bus);
    }

    /**
     * An event bus that records what the level raises.
     */
    private static final class CapturingBus implements EventsHandler {

        /**
         * Every event type seen, in order.
         */
        private final List<GameEventType> types = new ArrayList<>();

        /**
         * The payload of every event seen, in the same order as {@link #types}.
         */
        private final List<GameEventData> payloads = new ArrayList<>();

        @Override
        public void eventAddHandler(GameEventType eventType, EventHandlerInterface handler) {
        }

        @Override
        public void eventRemoveHandler(GameEventType eventType, EventHandlerInterface handler) {
        }

        @Override
        public void eventRemoveHandlerType(GameEventType eventType) {
        }

        @Override
        public void gameEventDispatch(GameEventType eventType, GameEventData data) {
            types.add(eventType);
            payloads.add(data);
        }
    }

    /**
     * The single-grid redraw.
     */
    @Nested
    @DisplayName("squareLightSpot")
    class LightSpot {

        /**
         * A grid on the level raises the item-list redraw and signals a map event.
         */
        @Test
        @DisplayName("a grid on the level is signalled and raises the redraw")
        void gridOnLevelIsSignalled() {
            level.squareLightSpot(Loc.row(2).col(3));

            assertTrue(player.getPlayerUpkeep().getRedrawFlags().has(PlayerRedraw.PR_ITEMLIST));
            assertEquals(1, bus.types.size());
            assertEquals(GameEventType.EVENT_MAP, bus.types.get(0));
        }

        /**
         * A grid off the level is logged and ignored — it does not throw, and there is no redraw and
         * no signal. C does not check the grid, so there it is an out-of-range access. All four
         * edges are tried, so a grid that was clamped or wrapped on to the level would show as a
         * signal.
         */
        @Test
        @DisplayName("a grid off the level is logged and ignored")
        void gridOffLevelIsIgnored() {
            assertDoesNotThrow(() -> level.squareLightSpot(Loc.row(-1).col(0)));
            assertDoesNotThrow(() -> level.squareLightSpot(Loc.row(0).col(-1)));
            assertDoesNotThrow(() -> level.squareLightSpot(Loc.row(0).col(99)));
            assertDoesNotThrow(() -> level.squareLightSpot(Loc.row(99).col(0)));

            assertFalse(player.getPlayerUpkeep().getRedrawFlags().has(PlayerRedraw.PR_ITEMLIST));
            assertTrue(bus.types.isEmpty());
        }

        /**
         * Several grids raise several signals — the event is per grid, not a single "something
         * changed" for the whole level.
         */
        @Test
        @DisplayName("each grid raises its own signal")
        void eachGridSignalsSeparately() {
            level.squareLightSpot(Loc.row(1).col(1));
            level.squareLightSpot(Loc.row(2).col(2));

            assertEquals(2, bus.types.size());
        }

        /**
         * C's guard is {@code c == cave}, so the player's remembered copy, which shares the class,
         * signals nothing even when it is told which chunk the live level is.
         */
        @Test
        @DisplayName("the player's remembered copy is ignored")
        void rememberedCopyIsIgnored() {
            Chunk known = player.getCave();
            known.setCurrentLevel(level);

            known.squareLightSpot(Loc.row(2).col(3));

            assertFalse(player.getPlayerUpkeep().getRedrawFlags().has(PlayerRedraw.PR_ITEMLIST));
            assertTrue(bus.types.isEmpty());
        }

        /**
         * A chunk that was never given a current level is not the live level either, so it signals
         * nothing.
         */
        @Test
        @DisplayName("a chunk that was never made the current level is ignored")
        void chunkWithNoCurrentLevelIsIgnored() {
            Chunk stranger = new Chunk("stranger", 0, 0, 0, 0, 0, false, 6, 6, 0, 4, 0, 0, player);

            stranger.squareLightSpot(Loc.row(2).col(3));

            assertFalse(player.getPlayerUpkeep().getRedrawFlags().has(PlayerRedraw.PR_ITEMLIST));
            assertTrue(bus.types.isEmpty());
        }

        /**
         * C's guard also needs {@code player->cave}, so the live level signals nothing before the
         * player has a remembered cave.
         */
        @Test
        @DisplayName("the live level is ignored while the player has no remembered cave")
        void noRememberedCaveIsIgnored() {
            player.setCave(null);

            level.squareLightSpot(Loc.row(2).col(3));

            assertFalse(player.getPlayerUpkeep().getRedrawFlags().has(PlayerRedraw.PR_ITEMLIST));
            assertTrue(bus.types.isEmpty());
        }
    }

    /**
     * The trap countdown, which sweeps every grid on the level.
     *
     * <p>C's loop in {@code process_world()} ticks every trap with a running timeout down by one and
     * notes the grid as changed if one of them reached zero. A changed grid is memorized and redrawn
     * only if the player can see it. Each test below pins one branch of that, on a six-by-six level
     * and grids chosen off the diagonal so that a transposed index shows.
     */
    @Nested
    @DisplayName("decreaseTrapTimeout")
    class TrapTimeout {

        /**
         * Marks a grid as seen by the player, the {@code SQUARE_SEEN} flag.
         *
         * @param grid the grid to mark
         */
        @SuppressWarnings("unchecked")
        private void markSeen(Loc grid) throws ReflectiveOperationException {
            Field info = Square.class.getDeclaredField("info");
            info.setAccessible(true);
            ((Flag<SquareEnum>) info.get(level.getSquare(grid))).on(SquareEnum.SQUARE_SEEN);
        }

        /**
         * Puts a trap with the given timeout on a grid.
         *
         * @param grid    the grid to put it on
         * @param timeout the timeout to give it
         * @return the new trap
         */
        private Trap addTrap(Loc grid, int timeout) throws ReflectiveOperationException {
            Trap trap = new Trap();
            Field field = Trap.class.getDeclaredField("timeout");
            field.setAccessible(true);
            field.setInt(trap, timeout);
            level.getSquare(grid).getTraps().add(trap);
            return trap;
        }

        /**
         * A level with no traps at all sweeps quietly — the common case, and the one that proves the
         * sweep is not signalling per grid regardless.
         */
        @Test
        @DisplayName("a level with no traps signals nothing")
        void noTrapsSignalsNothing() {
            level.decreaseTrapTimeout();

            assertTrue(bus.types.isEmpty());
        }

        /**
         * A running timeout loses exactly one per sweep, and a trap that has not reached zero does
         * not mark its grid as changed, so nothing is signalled even on a seen grid.
         */
        @Test
        @DisplayName("a running timeout loses one and does not signal until it reaches zero")
        void countdownLosesOne() throws ReflectiveOperationException {
            Loc grid = Loc.row(1).col(4);
            markSeen(grid);
            Trap trap = addTrap(grid, 3);

            level.decreaseTrapTimeout();

            assertEquals(2, trap.getTimeout());
            assertTrue(bus.types.isEmpty());
        }

        /**
         * A trap reaching zero on a grid the player can see is re-lit: one map signal, for that grid
         * and no other.
         */
        @Test
        @DisplayName("a trap reaching zero on a seen grid signals that grid")
        void reachingZeroOnSeenGridSignals() throws ReflectiveOperationException {
            Loc grid = Loc.row(1).col(4);
            markSeen(grid);
            Trap trap = addTrap(grid, 1);

            level.decreaseTrapTimeout();

            assertEquals(0, trap.getTimeout());
            assertEquals(List.of(GameEventType.EVENT_MAP), bus.types);
            assertEquals(new EventDataGrid(1, 4), bus.payloads.get(0));
        }

        /**
         * A trap reaching zero out of sight still counts down but is not redrawn, which is why a trap
         * re-arming out of sight waits until the player next sees the grid.
         */
        @Test
        @DisplayName("a trap reaching zero on an unseen grid counts down silently")
        void reachingZeroOnUnseenGridIsSilent() throws ReflectiveOperationException {
            Loc grid = Loc.row(3).col(1);
            Trap trap = addTrap(grid, 1);

            level.decreaseTrapTimeout();

            assertEquals(0, trap.getTimeout());
            assertTrue(bus.types.isEmpty());
        }

        /**
         * A trap already at zero is untouched and does not mark its grid as changed, so a seen grid
         * holding only such a trap is not redrawn on every sweep.
         */
        @Test
        @DisplayName("a trap already at zero stays at zero and does not signal")
        void alreadyZeroIsUntouched() throws ReflectiveOperationException {
            Loc grid = Loc.row(2).col(3);
            markSeen(grid);
            Trap trap = addTrap(grid, 0);

            level.decreaseTrapTimeout();

            assertEquals(0, trap.getTimeout());
            assertTrue(bus.types.isEmpty());
        }

        /**
         * Two traps on one grid are each ticked, and the grid signals once however many reach zero,
         * since the changed flag is per grid and not per trap.
         */
        @Test
        @DisplayName("two traps on one grid are both ticked and the grid signals once")
        void twoTrapsOneSignal() throws ReflectiveOperationException {
            Loc grid = Loc.row(4).col(2);
            markSeen(grid);
            Trap first = addTrap(grid, 1);
            Trap second = addTrap(grid, 1);
            Trap third = addTrap(grid, 3);

            level.decreaseTrapTimeout();

            assertEquals(0, first.getTimeout());
            assertEquals(0, second.getTimeout());
            assertEquals(2, third.getTimeout());
            assertEquals(1, bus.types.size());
        }

        /**
         * The grids are swept row by row, as C does with {@code y} outside and {@code x} inside. The
         * two grids are chosen so that row order and column order disagree: row 1, column 4 comes
         * first by rows, but row 3, column 1 comes first by columns.
         */
        @Test
        @DisplayName("grids are swept row by row, the order C signals them in")
        void sweepIsRowByRow() throws ReflectiveOperationException {
            markSeen(Loc.row(3).col(1));
            markSeen(Loc.row(1).col(4));
            addTrap(Loc.row(3).col(1), 1);
            addTrap(Loc.row(1).col(4), 1);

            level.decreaseTrapTimeout();

            assertEquals(List.of(new EventDataGrid(1, 4), new EventDataGrid(3, 1)), bus.payloads);
        }

        /**
         * The sweep covers every grid, including the boundary — unlike the scent ageing beside it,
         * which deliberately skips the outer ring. The two loops sit within a few lines of each
         * other and differ in exactly that, so it is worth stating which is which. The two opposite
         * corners are the first and last grids of the sweep.
         */
        @Test
        @DisplayName("the sweep covers the whole grid array, boundary included")
        void sweepCoversTheBoundary() throws ReflectiveOperationException {
            Loc first = Loc.row(0).col(0);
            Loc last = Loc.row(5).col(5);
            markSeen(first);
            markSeen(last);
            Trap a = addTrap(first, 1);
            Trap b = addTrap(last, 1);

            level.decreaseTrapTimeout();

            assertEquals(0, a.getTimeout());
            assertEquals(0, b.getTimeout());
            assertEquals(List.of(new EventDataGrid(0, 0), new EventDataGrid(5, 5)), bus.payloads);
        }

        /**
         * C's loops in {@code process_world()} run {@code y < c->height} and {@code x < c->width}, so
         * a chunk with no rows, no columns or neither runs no iterations and signals nothing. The
         * sweep takes its bounds from the chunk's dimensions and not from the grid array, whose
         * first column does not exist when the width is zero.
         */
        @Test
        @DisplayName("a chunk with no rows or no columns is swept without error")
        void emptyChunkRunsNoIterations() {
            int[][] heightAndWidth = {{6, 0}, {0, 6}, {0, 0}};

            for (int[] size : heightAndWidth) {
                Chunk empty = new Chunk("empty", 0, 0, 0, 0, 0, false, size[0], size[1], 0, 4, 0, 0, player);
                empty.setCurrentLevel(empty);

                assertDoesNotThrow(empty::decreaseTrapTimeout,
                        "height " + size[0] + ", width " + size[1]);
            }

            assertTrue(bus.types.isEmpty());
        }
    }

    /**
     * The methods that are not yet ported. Each is called and asserted to be harmless, which records
     * what is outstanding and fails the day one of them starts doing something untested.
     */
    @Nested
    @DisplayName("stubs")
    class Stubs {

        /**
         * Lighting the level does nothing yet. C's version lights every room by daylight or leaves
         * the dungeon dark; the port's comment also notes that the daytime test should come from the
         * world rather than an argument once it is written.
         */
        @Test
        @DisplayName("illuminate does nothing yet")
        void illuminateIsAStub() {
            level.illuminate(true);
            level.illuminate(false);

            assertTrue(bus.types.isEmpty());
        }

        /**
         * Remembering the traps on a square does nothing yet, which is why the trap sweep above can
         * call it for every changed square without effect.
         */
        @Test
        @DisplayName("squareMemorizeTraps does nothing yet")
        void memorizeTrapsIsAStub() {
            level.squareMemorizeTraps(Loc.row(2).col(3));

            assertTrue(bus.types.isEmpty());
        }

        /**
         * Placing a distant monster always reports failure, so callers behave as though the level
         * were too crowded to spawn one.
         */
        @Test
        @DisplayName("pickAndPlaceDistantMonster always reports failure")
        void distantMonsterIsAStub() {
            assertFalse(level.pickAndPlaceDistantMonster(Loc.row(2).col(3), 10, false, 1));
        }

        /**
         * Telling the player how the level feels does nothing yet.
         */
        @Test
        @DisplayName("displayFeeling does nothing yet")
        void displayFeelingIsAStub() {
            level.displayFeeling(true);
            level.displayFeeling(false);

            assertTrue(bus.types.isEmpty());
        }
    }
}
