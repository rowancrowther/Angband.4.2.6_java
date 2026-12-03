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
import uk.co.jackoftradesltd.channel.messages.data.EventDataMessage;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.game.event.EventHandlerInterface;
import uk.co.jackoftradesltd.middle.game.event.EventsHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;
import uk.co.jackoftradesltd.middle.monsters.Monster;
import uk.co.jackoftradesltd.middle.monsters.MonsterRace;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.numerics.RandomValueUtils;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link Chunk#cullMonsters(int)}, the culling half of C's {@code compact_monsters}
 * ({@code mon-make.c}), and the private {@code deleteMonster} that it calls.
 *
 * <p>{@code deleteMonsterIndex} is a stub waiting on Chapter 6, so a cull deletes nothing and the
 * roster looks the same afterwards. What the pass does leave behind is its saving throws: each
 * monster that gets past C's three {@code continue} tests draws one {@code randint0(100)}, and
 * the monsters it skips draw nothing. The tests seed the shared generator with
 * {@link RandomValueUtils#stateInit(long)}, run the pass, and then compare the generator's next
 * draw with a reference {@link java.util.Random} that has been advanced by the number of draws C's
 * rules call for. A pass that draws too many or too few leaves the two out of step.
 *
 * <p>The seeds were chosen from the stream, not from the port. Seed {@link #SEED_THIRD_DRAW_CULLS}
 * gives a first draw of 90 or more at its third draw. Seed {@link #SEED_NINETY_NINE} gives draws
 * between 90 and 98 before its first 99, which comes at its twenty-fourth. Each test checks that
 * about its seed before relying on it, so a change in the JDK's generator shows as a failed
 * precondition rather than a puzzling mismatch.
 *
 * <p>Test class ChunkCullMonstersTest written on 261128, boundary tests added on 261129,
 * multi-victim count and distance-zero pass-twenty tests added on 261129.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkCullMonstersTest {

    /**
     * The chunk's width, in grids.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 5;

    /**
     * A distance from the player that is never "nearby": C's nearest cut-off is
     * {@code 5 * (20 - 1) = 95} on the first pass, and a monster is ignored only when it is
     * strictly closer than that.
     */
    private static final int FAR = 100;

    /**
     * A distance from the player that is nearby on every pass before the twentieth, where C's cut-off
     * reaches {@code 0} and the test is switched off.
     */
    private static final int NEAR = 0;

    /**
     * The saving throw of an ordinary monster in C's {@code compact_monsters}.
     */
    private static final int ORDINARY_CHANCE = 90;

    /**
     * A seed whose first draw of 90 or more is its third.
     */
    private static final long SEED_THIRD_DRAW_CULLS = 10L;

    /**
     * A seed with a draw between 90 and 98 before its first 99, which is its twenty-fourth.
     */
    private static final long SEED_NINETY_NINE = 1L;

    /**
     * The chunk under test.
     */
    private Chunk chunk;

    /**
     * The bus this test listens on, so the pass's message can be read.
     */
    private CapturingBus bus;

    /**
     * The bus the engine had before.
     */
    private EventsHandler realBus;

    /**
     * Builds an empty chunk and installs the capturing bus.
     */
    @BeforeEach
    void setUp() {
        realBus = GameEngine.getEventsBusHandler();
        bus = new CapturingBus();
        GameEngine.setEventsBusHandler(bus);

        chunk = new Chunk("test level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, -1, 0, new Player());
    }

    /**
     * Puts the bus back.
     */
    @AfterEach
    void tearDown() {
        GameEngine.setEventsBusHandler(realBus);
    }

    /**
     * An event bus that records what is signalled.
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
     * Builds a race of the given level carrying the given race flags.
     *
     * @param level the monster level
     * @param raceFlags the race flags to switch on
     * @return a bare race
     */
    private static MonsterRace race(int level, MonsterRaceFlag... raceFlags) {
        Flag<MonsterRaceFlag> flags = new Flag<>(MonsterRaceFlag.class);
        for (MonsterRaceFlag flag : raceFlags) {
            flags.on(flag);
        }
        return new MonsterRace("test", "", "", null, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                flags, null, List.of(), level, 0, null, null, List.of(), List.of(), List.of(),
                List.of(), List.of(), 0, null);
    }

    /**
     * Builds a monster of the given race at the given distance from the player.
     *
     * @param race     its race, or {@code null} for a dead monster
     * @param distance its distance from the player, C's {@code mon->cdis}
     * @return a bare monster
     */
    private static Monster monster(MonsterRace race, int distance) {
        return new Monster(race, null, null, 0, 0, null, 0, 0, distance, null,
                null, null, null, null, null, null, 0, 0);
    }

    /**
     * Puts a monster on the roster under the next free id.
     *
     * @param monster the monster to add
     */
    private void put(Monster monster) {
        assertTrue(chunk.getMonsterRoster().put(chunk.getMonsterRoster().size() + 1, monster));
    }

    /**
     * Seeds the shared generator, runs a cull of one monster, and checks how many saving throws
     * the pass drew.
     *
     * @param seed          the seed for the shared generator
     * @param expectedDraws how many {@code randint0(100)} draws C's rules call for
     */
    private void cullOneAndAssertDraws(long seed, int expectedDraws) {
        cullAndAssertDraws(seed, 1, expectedDraws);
    }

    /**
     * Seeds the shared generator, runs a cull of the given count, and checks how many saving throws
     * the pass drew.
     *
     * @param seed          the seed for the shared generator
     * @param numToCull     the count handed to {@code cullMonsters}
     * @param expectedDraws how many {@code randint0(100)} draws C's rules call for
     */
    private void cullAndAssertDraws(long seed, int numToCull, int expectedDraws) {
        RandomValueUtils.stateInit(seed);

        chunk.cullMonsters(numToCull);

        Random reference = new Random(seed);
        for (int i = 0; i < expectedDraws; i++) {
            reference.nextInt(0, 100);
        }
        assertEquals(reference.nextInt(0, 1_000_000), RandomValueUtils.randInt0(1_000_000),
                "the pass drew a different number of saving throws than " + expectedDraws);
    }

    /**
     * The 1-based position of the first draw of at least {@code threshold}, at or after
     * {@code from}, in the stream a seed gives.
     *
     * @param seed      the seed
     * @param threshold the lowest value that counts
     * @param from      the 1-based position to start looking from
     * @return the 1-based position of that draw
     */
    private static int firstDrawAtOrAbove(long seed, int threshold, int from) {
        Random stream = new Random(seed);
        for (int position = 1; ; position++) {
            if (stream.nextInt(0, 100) >= threshold && position >= from) {
                return position;
            }
        }
    }

    /**
     * The first 1-based position at which a seed gives exactly {@code value}.
     *
     * @param seed  the seed
     * @param value the value to look for
     * @return the position of the first such draw
     */
    private static int firstDrawEqualTo(long seed, int value) {
        Random stream = new Random(seed);
        for (int position = 1; ; position++) {
            if (stream.nextInt(0, 100) == value) {
                return position;
            }
        }
    }

    /**
     * The message the pass prints.
     */
    @Nested
    @DisplayName("the message")
    class Message {

        /**
         * C prints "Compacting monsters..." once, before it looks at any monster.
         */
        @Test
        @DisplayName("one Compacting monsters... message is printed")
        void messageIsPrintedOnce() {
            put(monster(race(1), FAR));
            RandomValueUtils.stateInit(SEED_THIRD_DRAW_CULLS);

            chunk.cullMonsters(1);

            List<String> texts = new ArrayList<>();
            for (int i = 0; i < bus.types.size(); i++) {
                if (bus.types.get(i) == GameEventType.EVENT_MESSAGE) {
                    texts.add(((EventDataMessage) bus.payloads.get(i)).message());
                }
            }
            assertEquals(List.of("Compacting monsters..."), texts);
        }

        /**
         * C tests {@code if (num_to_compact)}, so a count of zero prints nothing and runs no pass.
         */
        @Test
        @DisplayName("a count of 0 prints nothing")
        void zeroPrintsNothing() {
            put(monster(race(1), FAR));
            RandomValueUtils.stateInit(SEED_THIRD_DRAW_CULLS);

            chunk.cullMonsters(0);

            assertTrue(bus.types.stream().noneMatch(t -> t == GameEventType.EVENT_MESSAGE));
        }

        /**
         * C's test is for non-zero, not for positive, so a negative count prints the message and
         * then runs no pass.
         */
        @Test
        @DisplayName("a count of -1 prints the message and draws no saving throw")
        void negativePrintsOnceAndRunsNoPass() {
            put(monster(race(1), FAR));
            RandomValueUtils.stateInit(SEED_THIRD_DRAW_CULLS);

            chunk.cullMonsters(-1);

            List<String> texts = new ArrayList<>();
            for (int i = 0; i < bus.types.size(); i++) {
                if (bus.types.get(i) == GameEventType.EVENT_MESSAGE) {
                    texts.add(((EventDataMessage) bus.payloads.get(i)).message());
                }
            }
            assertEquals(List.of("Compacting monsters..."), texts);
            Random reference = new Random(SEED_THIRD_DRAW_CULLS);
            assertEquals(reference.nextInt(0, 1_000_000), RandomValueUtils.randInt0(1_000_000),
                    "no saving throw should have been drawn");
        }
    }

    /**
     * Which monsters draw a saving throw, and which are skipped without one.
     */
    @Nested
    @DisplayName("who gets a saving throw")
    class SavingThrows {

        /**
         * A level-1 monster far from the player is eligible on the first pass, draws once per pass,
         * and is counted at the first draw of 90 or more, which ends the loop.
         */
        @Test
        @DisplayName("an ordinary monster draws until a draw of 90 or more culls it")
        void ordinaryMonster() {
            assertEquals(3, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1));
            put(monster(race(1), FAR));

            cullOneAndAssertDraws(SEED_THIRD_DRAW_CULLS, 3);
        }

        /**
         * C skips a monster with no race before it draws anything.
         */
        @Test
        @DisplayName("a dead monster is skipped and draws nothing")
        void deadMonsterIsSkipped() {
            assertEquals(3, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1));
            put(monster(null, FAR));
            put(monster(race(1), FAR));

            cullOneAndAssertDraws(SEED_THIRD_DRAW_CULLS, 3);
        }

        /**
         * C's cap on monster level is {@code 5 * iteration}, so a level-50 monster is immune until
         * the tenth pass, and the loop is over by the third.
         */
        @Test
        @DisplayName("a monster above the level cap is skipped and draws nothing")
        void highLevelMonsterIsImmune() {
            assertEquals(3, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1));
            put(monster(race(50), FAR));
            put(monster(race(1), FAR));

            cullOneAndAssertDraws(SEED_THIRD_DRAW_CULLS, 3);
        }

        /**
         * C's distance cut-off is {@code 5 * (20 - iteration)}, so a monster at distance 0 is
         * ignored on every pass before the twentieth, and the loop is over by the third.
         */
        @Test
        @DisplayName("a nearby monster is ignored and draws nothing")
        void nearbyMonsterIsIgnored() {
            assertEquals(3, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1));
            put(monster(race(1), NEAR));
            put(monster(race(1), FAR));

            cullOneAndAssertDraws(SEED_THIRD_DRAW_CULLS, 3);
        }

        /**
         * C's distance cut-off {@code 5 * (20 - iteration)} reaches 0 on the twentieth pass, and a
         * monster at distance 0 is then no longer ignored. A lone monster at distance 0 therefore
         * draws nothing for nineteen passes, then draws until a draw of 90 or more, which for this
         * seed is the third. The draw count alone cannot tell this from a monster that was never
         * ignored, so what the test pins is that the loop gets there at all: a version that kept
         * ignoring the monster would never end, and the timeout turns that into a failure.
         */
        @Test
        @DisplayName("a monster at distance 0 is eligible from the twentieth pass")
        void nearbyMonsterIsEligibleOnThePassTheCutOffReachesZero() {
            assertEquals(3, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1));
            put(monster(race(1), NEAR));

            assertTimeoutPreemptively(Duration.ofSeconds(10),
                    () -> cullOneAndAssertDraws(SEED_THIRD_DRAW_CULLS, 3));
        }

        /**
         * C adds one to {@code num_compacted} for every monster it deletes, and carries on through
         * the list after each. Two eligible monsters and a count of three, with
         * {@link #SEED_THIRD_DRAW_CULLS}, run as follows:
         *
         * <ul>
         *   <li>Pass 1: draws 1 and 2 (13, 80) are both saves.</li>
         *   <li>Pass 2: draws 3 (93) and 4 (90) both cull, which also shows 90 is not a save, as
         *   C's {@code randint0(100) < chance} says. The count is 2.</li>
         *   <li>Pass 3: draws 5 and 6 (46, 56) are saves.</li>
         *   <li>Pass 4: draw 7 (97) culls and brings the count to 3, and draw 8 (88) is still
         *   drawn for the second monster before the loop ends. Eight draws.</li>
         * </ul>
         *
         * <p>A count that went up once per pass, or that stopped a pass at its first victim, would
         * draw a different number.
         */
        @Test
        @DisplayName("every culled monster counts, and a count of three takes eight draws")
        void everyVictimCounts() {
            assertEquals(3, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1));
            assertEquals(4, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 4));
            assertEquals(4, firstDrawEqualTo(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE));
            assertEquals(7, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 5));
            put(monster(race(1), FAR));
            put(monster(race(1), FAR));

            cullAndAssertDraws(SEED_THIRD_DRAW_CULLS, 3, 8);
        }

        /**
         * A quest monster's saving throw is 100, so it is never culled until the thousandth pass,
         * when C's test {@code iter < 1000} stops applying and the throw falls back to 90. The pass
         * therefore draws on all of the first 999 passes and then until a draw of 90 or more.
         */
        @Test
        @DisplayName("a quest monster is safe until the thousandth pass")
        void questMonsterIsSafeUntilTheThousandthPass() {
            int expected = firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1000);
            assertEquals(1016, expected);
            put(monster(race(1, MonsterRaceFlag.RF_QUESTOR), FAR));

            cullOneAndAssertDraws(SEED_THIRD_DRAW_CULLS, expected);
        }

        /**
         * A unique's saving throw is 99, so only a draw of exactly 99 culls it, and a draw between
         * 90 and 98 does not.
         */
        @Test
        @DisplayName("a unique is culled only by a draw of 99")
        void uniqueIsCulledOnlyByNinetyNine() {
            int firstNinetyNine = firstDrawEqualTo(SEED_NINETY_NINE, 99);
            assertEquals(24, firstNinetyNine);
            assertTrue(firstDrawAtOrAbove(SEED_NINETY_NINE, ORDINARY_CHANCE, 1) < firstNinetyNine,
                    "the seed has no draw between 90 and 98 before its first 99");
            put(monster(race(1, MonsterRaceFlag.RF_UNIQUE), FAR));

            cullOneAndAssertDraws(SEED_NINETY_NINE, firstNinetyNine);
        }

        /**
         * C sets the unique's 99 after the quest monster's 100, so a monster that is both is
         * culled by a draw of 99 well before the thousandth pass.
         */
        @Test
        @DisplayName("a quest unique takes the unique's saving throw")
        void uniqueTakesOverFromQuest() {
            int firstNinetyNine = firstDrawEqualTo(SEED_NINETY_NINE, 99);
            assertEquals(24, firstNinetyNine);
            put(monster(race(1, MonsterRaceFlag.RF_QUESTOR, MonsterRaceFlag.RF_UNIQUE), FAR));

            cullOneAndAssertDraws(SEED_NINETY_NINE, firstNinetyNine);
        }
    }

    /**
     * The two cut-offs sit exactly on their lines: a monster whose level equals C's cap, or whose
     * distance equals C's minimum, is eligible; one grid or one level the wrong side of it is not.
     *
     * <p>A lone monster cannot show this, because the loop simply runs on until some pass draws a
     * 90 or more for it, and that takes the same number of draws whichever pass it starts on. So
     * each test puts a control monster, level 1 and far away and therefore eligible on every pass,
     * ahead of the monster under test. With {@link #SEED_THIRD_DRAW_CULLS} the third draw is the
     * first of 90 or more, and the loop stops at the end of the pass that draws it:
     *
     * <ul>
     *   <li>Under test eligible on pass 1: the control draws the first, the monster the second, and
     *   neither culls. Pass 2 has the control draw the third, which culls, and the monster draw a
     *   fourth. The pass ends with four draws.</li>
     *   <li>Under test skipped on pass 1: the control draws the first. On pass 2 the control draws
     *   the second and the monster draws the third, which culls. The pass ends with three draws.</li>
     * </ul>
     */
    @Nested
    @DisplayName("the cut-offs sit on their lines")
    class Boundaries {

        /**
         * Puts the control monster on the roster, then the one under test, and checks the draws.
         *
         * @param underTest     the monster whose eligibility on the first pass is in question
         * @param expectedDraws four if it is eligible on pass 1, three if it is not
         */
        private void controlThenCull(Monster underTest, int expectedDraws) {
            assertEquals(3, firstDrawAtOrAbove(SEED_THIRD_DRAW_CULLS, ORDINARY_CHANCE, 1));
            put(monster(race(1), FAR));
            put(underTest);

            cullOneAndAssertDraws(SEED_THIRD_DRAW_CULLS, expectedDraws);
        }

        /**
         * C skips a monster only when its level is greater than {@code 5 * iter}, so level 5 is
         * eligible on pass 1.
         */
        @Test
        @DisplayName("a monster at exactly the level cap is eligible")
        void levelAtTheCapIsEligible() {
            controlThenCull(monster(race(5), FAR), 4);
        }

        /**
         * Level 6 is one above the first pass's cap of 5, so it is immune on pass 1 and eligible on
         * pass 2, where the cap is 10.
         */
        @Test
        @DisplayName("a monster one level above the cap is skipped on that pass")
        void levelAboveTheCapIsSkipped() {
            controlThenCull(monster(race(6), FAR), 3);
        }

        /**
         * C ignores a monster only when its distance is strictly less than {@code 5 * (20 - iter)},
         * which is 95 on pass 1, so a monster at distance 95 is eligible.
         */
        @Test
        @DisplayName("a monster at exactly the minimum distance is eligible")
        void distanceAtTheMinimumIsEligible() {
            controlThenCull(monster(race(1), 95), 4);
        }

        /**
         * Distance 94 is one inside pass 1's minimum of 95, so it is ignored on pass 1 and eligible
         * on pass 2, where the minimum is 90.
         */
        @Test
        @DisplayName("a monster one grid inside the minimum distance is ignored on that pass")
        void distanceInsideTheMinimumIsIgnored() {
            controlThenCull(monster(race(1), 94), 3);
        }
    }

    /**
     * {@code deleteMonster}, which resolves a grid to the monster on it and hands that to the
     * {@code deleteMonsterIndex} stub.
     */
    @Nested
    @DisplayName("deleteMonster")
    class DeleteMonster {

        /**
         * Calls the private {@code deleteMonster(Loc)}.
         *
         * @param grid the grid to clear
         */
        private void deleteMonster(Loc grid) {
            try {
                Method method = Chunk.class.getDeclaredMethod("deleteMonster", Loc.class);
                method.setAccessible(true);
                method.invoke(chunk, grid);
            } catch (InvocationTargetException e) {
                throw new AssertionError("deleteMonster threw", e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("no private deleteMonster(Loc) on Chunk", e);
            }
        }

        /**
         * A grid off the level is logged and ignored, where C asserts: nothing is thrown and the
         * roster is left as it was. Four edges are tried, and the monster in the roster sits on a
         * grid of the level whose occupant index is set, so a bad grid that was clamped or wrapped
         * on to it would reach {@code deleteMonsterIndex} — a stub today, so the count alone cannot
         * show it, but the occupant index is checked too.
         */
        @Test
        @DisplayName("a grid off the level is logged and ignored")
        void offLevelGridIsIgnored() {
            put(monster(race(1), FAR));
            chunk.getSquare(Loc.row(2).col(3)).setMonsterIndex(1);

            assertDoesNotThrow(() -> deleteMonster(Loc.row(-1).col(0)));
            assertDoesNotThrow(() -> deleteMonster(Loc.row(0).col(-1)));
            assertDoesNotThrow(() -> deleteMonster(Loc.row(0).col(WIDTH)));
            assertDoesNotThrow(() -> deleteMonster(Loc.row(HEIGHT).col(0)));

            assertEquals(1, chunk.monsterCount());
            assertEquals(1, chunk.getSquare(Loc.row(2).col(3)).getMonsterIndex());
        }

        /**
         * A grid holding the player, whose occupant index is negative, is left alone.
         */
        @Test
        @DisplayName("a grid holding the player is left alone")
        void playerGridIsLeftAlone() {
            put(monster(race(1), FAR));
            chunk.getSquare(Loc.row(2).col(3)).setMonsterIndex(-1);

            deleteMonster(Loc.row(2).col(3));

            assertEquals(1, chunk.monsterCount());
        }

        /**
         * A grid holding a monster reaches {@code deleteMonsterIndex}, which is a stub, so the
         * roster still holds the monster afterwards. This is the pin that fails the day the stub
         * starts to delete, and tells whoever ports it to replace it with the real checks.
         */
        @Test
        @DisplayName("a monster's grid reaches the stub, which deletes nothing yet")
        void monsterGridReachesTheStub() {
            put(monster(race(1), FAR));
            chunk.getSquare(Loc.row(2).col(3)).setMonsterIndex(1);

            deleteMonster(Loc.row(2).col(3));

            assertEquals(1, chunk.monsterCount());
            assertNotNull(chunk.caveMonster(1));
        }
    }
}
