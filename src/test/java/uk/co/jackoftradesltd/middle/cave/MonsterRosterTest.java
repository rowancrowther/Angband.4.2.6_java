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
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.data.EventDataMessage;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;
import uk.co.jackoftradesltd.middle.game.GameWorld;
import uk.co.jackoftradesltd.middle.game.event.EventHandlerInterface;
import uk.co.jackoftradesltd.middle.game.event.EventsHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;
import uk.co.jackoftradesltd.middle.monsters.Monster;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link MonsterRoster}, the Java replacement for C's fixed monster array
 * {@code c->monsters} with its high-water mark {@code mon_max}, its slot allocator
 * {@code mon_pop()} ({@code mon-make.c}) and {@code monster_index_move()}.
 *
 * <p>The roster has no C counterpart, so the expected values come from what it promises, not
 * from a C function: an id is issued once and never reused or changed; the processing order is
 * the order of the chain, ascending by id until a move or swap; {@code add} answers 0 when the
 * roster is full, as {@code mon_pop()} does when there is no slot; and a lookup never reorders
 * anything. There is no {@code Chunk} and no {@code Player}: a {@link Monster} built from
 * nulls is enough, because the roster only stores it and sets its index.
 *
 * <p>Test class MonsterRosterTest coded on 261128, commented in full on 261128.
 *
 * @author Rowan Crowther
 */
class MonsterRosterTest {

    /**
     * The cap used by most tests, well above any count they reach.
     */
    private static final int CAP = 10;

    /**
     * A blank monster whose only job is to be stored and have its index set.
     */
    private static Monster monster() {
        return new Monster(null, null, null, 0, 0, null, 0, 0, 0, null,
                null, null, null, null, null, null, 0, 0);
    }

    /**
     * A roster of {@link #CAP} holding {@code count} monsters added in order, so ids 1 to
     * {@code count}.
     */
    private static MonsterRoster filled(int count) {
        MonsterRoster roster = new MonsterRoster(CAP);
        for (int i = 0; i < count; i++) {
            roster.add(monster());
        }
        return roster;
    }

    /**
     * The ids of the given monsters, in the order given, read from each monster's own index.
     */
    private static List<Integer> ids(List<Monster> monsters) {
        return monsters.stream().map(Monster::getMonIndex).toList();
    }

    /**
     * {@code add} is C's {@code mon_pop()}: it issues the id, sets the monster's index and
     * answers 0 when there is no room.
     */
    @Nested
    @DisplayName("add")
    class Add {

        /**
         * Ids count up from 1, each monster is told its id, and the chain is in issue order.
         */
        @Test
        @DisplayName("issues 1, 2, 3 in order and sets each monster's index")
        void issuesAscendingIds() {
            MonsterRoster roster = new MonsterRoster(CAP);
            Monster a = monster();
            Monster b = monster();
            Monster c = monster();
            assertAll(
                    () -> assertEquals(1, roster.add(a)),
                    () -> assertEquals(2, roster.add(b)),
                    () -> assertEquals(3, roster.add(c)),
                    () -> assertEquals(1, a.getMonIndex()),
                    () -> assertEquals(2, b.getMonIndex()),
                    () -> assertEquals(3, c.getMonIndex()),
                    () -> assertEquals(List.of(1, 2, 3), ids(roster.inOrder())));
        }

        /**
         * Add, remove, add again: the new monster gets a new id, not the freed one.
         */
        @Test
        @DisplayName("never reuses the id of a removed monster")
        void idsNeverReused() {
            MonsterRoster roster = new MonsterRoster(CAP);
            roster.add(monster());
            roster.remove(1);
            assertEquals(2, roster.add(monster()));
        }

        /**
         * The freed id is the highest one issued, which is the case a lazy counter gets wrong.
         */
        @Test
        @DisplayName("never reuses the highest id after it is removed")
        void highestIdNeverReused() {
            MonsterRoster roster = filled(3);
            roster.remove(3);
            assertEquals(4, roster.add(monster()));
        }

        /**
         * At the cap {@code add} answers 0 and changes nothing, and the monster is not told an id.
         * C's slot 0 is never used, so a cap of 3 slots holds 2 monsters.
         */
        @Test
        @DisplayName("at the cap returns 0 and changes nothing")
        void fullRosterRefuses() {
            MonsterRoster roster = new MonsterRoster(3);
            roster.add(monster());
            roster.add(monster());
            Monster third = monster();
            assertAll(
                    () -> assertEquals(0, roster.add(third)),
                    () -> assertEquals(0, third.getMonIndex()),
                    () -> assertEquals(2, roster.size()),
                    () -> assertEquals(List.of(1, 2), ids(roster.inOrder())));
        }

        /**
         * The cap is on live monsters, not slot numbers: removing one makes room at once, and the
         * new monster still gets a fresh id. C's cap counts holes, so this is a deliberate
         * difference.
         */
        @Test
        @DisplayName("a removed monster makes room, and the next id is still new")
        void capCountsLiveMonsters() {
            MonsterRoster roster = new MonsterRoster(3);
            roster.add(monster());
            roster.add(monster());
            roster.remove(1);
            assertEquals(3, roster.add(monster()));
        }

        /**
         * C's {@code mon_pop()} starts {@code mon_max} at 1 and allocates only while it is below
         * {@code level_monster_max}, so with 1024 slots the slots are 1 to 1023 and the 1024th
         * call returns 0. The roster must give the same 1023 ids and refuse the next.
         */
        @Test
        @DisplayName("a 1024-slot level holds 1023 monsters, as C's slot 0 is never used")
        void slotZeroCostsOneMonster() {
            MonsterRoster roster = new MonsterRoster(1024);
            int lastId = 0;
            for (int i = 0; i < 1023; i++) {
                lastId = roster.add(monster());
            }
            Monster refused = monster();
            int finalLastId = lastId;
            assertAll(
                    () -> assertEquals(1023, finalLastId),
                    () -> assertEquals(1023, roster.size()),
                    () -> assertEquals(0, roster.add(refused)),
                    () -> assertEquals(0, refused.getMonIndex()),
                    () -> assertEquals(1023, roster.size()));
        }

        /**
         * One slot is only slot 0, and no slots at all is smaller still: C's {@code mon_max}
         * starts at 1, which is not below either, so nothing can be allocated.
         */
        @Test
        @DisplayName("a roster of one slot, or none, holds no monster")
        void tinyCapsHoldNothing() {
            MonsterRoster one = new MonsterRoster(1);
            MonsterRoster none = new MonsterRoster(0);
            assertAll(
                    () -> assertEquals(0, one.add(monster())),
                    () -> assertEquals(0, none.add(monster())),
                    () -> assertEquals(0, one.size()),
                    () -> assertEquals(0, none.size()));
        }

        /**
         * A roster of two slots holds exactly one monster, the smallest cap that holds any.
         */
        @Test
        @DisplayName("a roster of two slots holds one monster")
        void twoSlotsHoldOne() {
            MonsterRoster roster = new MonsterRoster(2);
            assertAll(
                    () -> assertEquals(1, roster.add(monster())),
                    () -> assertEquals(0, roster.add(monster())),
                    () -> assertEquals(1, roster.size()));
        }

        /**
         * After {@code put(5, ...)}, {@code add} must issue above 5, so it cannot overwrite it.
         */
        @Test
        @DisplayName("issues above an id that was put")
        void addAfterPut() {
            MonsterRoster roster = new MonsterRoster(CAP);
            Monster putMonster = monster();
            roster.put(5, putMonster);
            assertAll(
                    () -> assertEquals(6, roster.add(monster())),
                    () -> assertSame(putMonster, roster.get(5)),
                    () -> assertEquals(List.of(5, 6), ids(roster.inOrder())));
        }
    }

    /**
     * {@code put} stores a monster under an id the caller chooses, for tests, {@code chunk_copy}
     * and the loader.
     */
    @Nested
    @DisplayName("put")
    class Put {

        /**
         * The monster is stored under the id, told that id, and later ids are issued above it.
         */
        @Test
        @DisplayName("stores under the given id, sets the index and advances the next id")
        void stores() {
            MonsterRoster roster = new MonsterRoster(CAP);
            Monster a = monster();
            assertAll(
                    () -> assertTrue(roster.put(7, a)),
                    () -> assertEquals(7, a.getMonIndex()),
                    () -> assertSame(a, roster.get(7)),
                    () -> assertEquals(8, roster.add(monster())));
        }

        /**
         * A taken id is refused: the first monster stays, the second is not told an id.
         */
        @Test
        @DisplayName("refuses a taken id and keeps the first monster")
        void refusesTakenId() {
            MonsterRoster roster = new MonsterRoster(CAP);
            Monster first = monster();
            Monster second = monster();
            roster.put(2, first);
            assertAll(
                    () -> assertFalse(roster.put(2, second)),
                    () -> assertSame(first, roster.get(2)),
                    () -> assertEquals(0, second.getMonIndex()),
                    () -> assertEquals(1, roster.size()));
        }

        /**
         * Id 0 is C's "no monster" and negative ids are reserved for the player marker in
         * {@code Square}, so neither is ever stored.
         */
        @Test
        @DisplayName("refuses 0 and negative ids")
        void refusesNonPositiveIds() {
            MonsterRoster roster = new MonsterRoster(CAP);
            assertAll(
                    () -> assertFalse(roster.put(0, monster())),
                    () -> assertFalse(roster.put(-1, monster())),
                    () -> assertEquals(0, roster.size()));
        }

        /**
         * A full roster refuses a put as it refuses an add.
         */
        @Test
        @DisplayName("refuses when the roster is full")
        void refusesWhenFull() {
            MonsterRoster roster = new MonsterRoster(2);
            roster.put(1, monster());
            assertAll(
                    () -> assertFalse(roster.put(2, monster())),
                    () -> assertEquals(1, roster.size()),
                    () -> assertFalse(roster.contains(2)));
        }

        /**
         * The limit is the same one {@code add} uses: a 1024-slot level takes 1023 puts, and the
         * 1024th is refused whatever id it carries, with the monster left untold.
         */
        @Test
        @DisplayName("takes 1023 monsters on a 1024-slot level and refuses the 1024th")
        void putStopsAtSlotCountMinusOne() {
            MonsterRoster roster = new MonsterRoster(1024);
            for (int id = 1; id <= 1023; id++) {
                assertTrue(roster.put(id, monster()), "id " + id + " is within the cap");
            }
            Monster refused = monster();
            assertAll(
                    () -> assertFalse(roster.put(1024, refused)),
                    () -> assertEquals(0, refused.getMonIndex()),
                    () -> assertEquals(1023, roster.size()));
        }

        /**
         * Three slots hold two monsters. With two stored, removing one makes room for a put under
         * any new id, even one above the slot count: the cap is on the live count, not on the id.
         */
        @Test
        @DisplayName("a removed monster makes room for a put")
        void putAfterRemoveFits() {
            MonsterRoster roster = new MonsterRoster(3);
            roster.put(1, monster());
            roster.put(2, monster());
            roster.remove(1);
            assertTrue(roster.put(9, monster()));
        }

        /**
         * Add three, remove 3, remove 1, then put 1. A put of a low id must not pull the next id
         * back down, or {@code add} would reissue 3, which was already used.
         */
        @Test
        @DisplayName("never lowers the next id")
        void nextIdOnlyMovesUp() {
            MonsterRoster roster = filled(3);
            roster.remove(3);
            roster.remove(1);
            roster.put(1, monster());
            assertEquals(4, roster.add(monster()));
        }

        /**
         * Add three, remove 1, then put a new monster under 1. {@code put} may restore a freed id,
         * which is the one way an id comes back: it is stored, told its id, and appended at the
         * tail, so the chain is 2, 3, 1.
         */
        @Test
        @DisplayName("restores a freed id and appends it at the tail")
        void restoresFreedId() {
            MonsterRoster roster = filled(3);
            roster.remove(1);
            Monster restored = monster();
            assertAll(
                    () -> assertTrue(roster.put(1, restored)),
                    () -> assertSame(restored, roster.get(1)),
                    () -> assertEquals(1, restored.getMonIndex()),
                    () -> assertEquals(List.of(2, 3, 1), ids(roster.inOrder())));
        }

        /**
         * Entries are appended in call order, so ids put out of ascending order give a chain that
         * is not in id order.
         */
        @Test
        @DisplayName("appends in call order, not id order")
        void appendsInCallOrder() {
            MonsterRoster roster = new MonsterRoster(CAP);
            roster.put(5, monster());
            roster.put(2, monster());
            assertEquals(List.of(5, 2), ids(roster.inOrder()));
        }
    }

    /**
     * {@code remove} closes the chain up and never lets an id be issued twice.
     */
    @Nested
    @DisplayName("remove")
    class Remove {

        /**
         * Ids 5, 9, 7 put in that order: removing 9 leaves 5 then 7, each still found. This is the
         * case that a position-versus-value mix-up in a list would get wrong.
         */
        @Test
        @DisplayName("removes the right monster from the middle and closes the chain")
        void removeFromMiddle() {
            MonsterRoster roster = new MonsterRoster(CAP);
            Monster five = monster();
            Monster nine = monster();
            Monster seven = monster();
            roster.put(5, five);
            roster.put(9, nine);
            roster.put(7, seven);
            assertAll(
                    () -> assertSame(nine, roster.remove(9)),
                    () -> assertEquals(List.of(5, 7), ids(roster.inOrder())),
                    () -> assertSame(five, roster.get(5)),
                    () -> assertSame(seven, roster.get(7)),
                    () -> assertEquals(2, roster.size()));
        }

        /**
         * An absent id answers {@code null} and leaves everything as it was.
         */
        @Test
        @DisplayName("an absent id returns null and changes nothing")
        void removeAbsent() {
            MonsterRoster roster = filled(3);
            assertAll(
                    () -> assertNull(roster.remove(99)),
                    () -> assertNull(roster.remove(0)),
                    () -> assertEquals(List.of(1, 2, 3), ids(roster.inOrder())));
        }

        /**
         * Removing twice: the second time there is nothing there.
         */
        @Test
        @DisplayName("a second remove of the same id returns null")
        void removeTwice() {
            MonsterRoster roster = filled(2);
            roster.remove(1);
            assertNull(roster.remove(1));
        }
    }

    /**
     * {@code get}, {@code contains} and {@code size}: the lookups behind C's
     * {@code cave_monster()} and {@code mon_cnt}.
     */
    @Nested
    @DisplayName("get, contains and size")
    class Lookups {

        /**
         * Nothing is stored under 0, a negative id, or an id that was never issued.
         */
        @Test
        @DisplayName("get answers null for 0, a negative id and an id never issued")
        void getAbsent() {
            MonsterRoster roster = filled(3);
            assertAll(
                    () -> assertNull(roster.get(0)),
                    () -> assertNull(roster.get(-1)),
                    () -> assertNull(roster.get(99)),
                    () -> assertFalse(roster.contains(0)),
                    () -> assertFalse(roster.contains(99)));
        }

        /**
         * Reading the first, last and a middle id must not move anything: an access-ordered map
         * would move each one to the tail.
         */
        @Test
        @DisplayName("get does not reorder")
        void getDoesNotReorder() {
            MonsterRoster roster = filled(3);
            roster.get(1);
            roster.get(3);
            roster.get(2);
            roster.contains(1);
            assertEquals(List.of(1, 2, 3), ids(roster.inOrder()));
        }

        /**
         * The count follows adds and removes.
         */
        @Test
        @DisplayName("size counts live monsters")
        void sizeCountsLive() {
            MonsterRoster roster = filled(3);
            roster.remove(2);
            assertEquals(2, roster.size());
        }
    }

    /**
     * {@code inOrder} and {@code inReverseOrder} hand out snapshots, never the map.
     */
    @Nested
    @DisplayName("snapshots")
    class Snapshots {

        /**
         * After a run of adds the order is ascending and the reverse is its mirror.
         */
        @Test
        @DisplayName("inOrder is ascending and inReverseOrder is its mirror")
        void orderAndMirror() {
            MonsterRoster roster = filled(4);
            assertAll(
                    () -> assertEquals(List.of(1, 2, 3, 4), ids(roster.inOrder())),
                    () -> assertEquals(List.of(4, 3, 2, 1), ids(roster.inReverseOrder())));
        }

        /**
         * A snapshot keeps what it held when it was taken.
         */
        @Test
        @DisplayName("a snapshot is not affected by a later remove or add")
        void snapshotIsDetached() {
            MonsterRoster roster = filled(3);
            List<Monster> snapshot = roster.inOrder();
            roster.remove(2);
            roster.add(monster());
            assertAll(
                    () -> assertEquals(List.of(1, 2, 3), ids(snapshot)),
                    () -> assertEquals(List.of(1, 3, 4), ids(roster.inOrder())));
        }

        /**
         * Neither snapshot can be changed by the caller.
         */
        @Test
        @DisplayName("a snapshot cannot be modified")
        void snapshotIsReadOnly() {
            MonsterRoster roster = filled(3);
            List<Monster> forward = roster.inOrder();
            List<Monster> backward = roster.inReverseOrder();
            assertAll(
                    () -> assertThrows(UnsupportedOperationException.class,
                            () -> forward.add(monster())),
                    () -> assertThrows(UnsupportedOperationException.class,
                            () -> forward.remove(0)),
                    () -> assertThrows(UnsupportedOperationException.class,
                            () -> backward.add(monster())),
                    () -> assertEquals(3, roster.size()));
        }

        /**
         * The reason for snapshots: a loop may delete as it goes.
         */
        @Test
        @DisplayName("removing inside a loop over a snapshot does not throw")
        void deleteInsideLoop() {
            MonsterRoster roster = filled(4);
            assertDoesNotThrow(() -> {
                for (Monster each : roster.inOrder()) {
                    roster.remove(each.getMonIndex());
                }
            });
            assertEquals(0, roster.size());
        }
    }

    /**
     * {@code moveToFront} is one reading of C's swap effect: the target goes to the head and the
     * rest keep their relative order.
     */
    @Nested
    @DisplayName("moveToFront")
    class MoveToFront {

        /**
         * Id 3 moves to the head, the others close up behind it in their old order, and no id or
         * lookup changes.
         */
        @Test
        @DisplayName("puts the monster first and keeps the others in order")
        void movesToHead() {
            MonsterRoster roster = filled(4);
            Monster three = roster.get(3);
            roster.moveToFront(3);
            assertAll(
                    () -> assertEquals(List.of(3, 1, 2, 4), ids(roster.inOrder())),
                    () -> assertSame(three, roster.get(3)),
                    () -> assertEquals(3, three.getMonIndex()),
                    () -> assertEquals(4, roster.size()));
        }

        /**
         * The head is the last one the reverse sweep reaches.
         */
        @Test
        @DisplayName("the moved monster is last in the reverse order")
        void lastInReverse() {
            MonsterRoster roster = filled(3);
            roster.moveToFront(2);
            assertEquals(List.of(3, 1, 2), ids(roster.inReverseOrder()));
        }

        /**
         * Moving the monster that is already first changes nothing.
         */
        @Test
        @DisplayName("the monster already first stays first")
        void alreadyFirst() {
            MonsterRoster roster = filled(3);
            roster.moveToFront(1);
            assertEquals(List.of(1, 2, 3), ids(roster.inOrder()));
        }

        /**
         * An absent id must be ignored, not inserted: inserting would skip the cap and the id
         * counter.
         */
        @Test
        @DisplayName("an absent id is ignored and nothing is inserted")
        void absentIgnored() {
            MonsterRoster roster = filled(3);
            roster.moveToFront(99);
            assertAll(
                    () -> assertEquals(3, roster.size()),
                    () -> assertFalse(roster.contains(99)),
                    () -> assertEquals(List.of(1, 2, 3), ids(roster.inOrder())));
        }
    }

    /**
     * {@code swapPositions} is the other reading of C's swap effect: two monsters exchange
     * places and nothing else moves.
     */
    @Nested
    @DisplayName("swapPositions")
    class SwapPositions {

        /**
         * Two apart: the monsters between and around them stay where they are, and every id still
         * finds its own monster.
         */
        @Test
        @DisplayName("exchanges two positions and leaves ids and lookups alone")
        void swapsTwoApart() {
            MonsterRoster roster = filled(5);
            Monster two = roster.get(2);
            Monster four = roster.get(4);
            roster.swapPositions(2, 4);
            assertAll(
                    () -> assertEquals(List.of(1, 4, 3, 2, 5), ids(roster.inOrder())),
                    () -> assertSame(two, roster.get(2)),
                    () -> assertSame(four, roster.get(4)),
                    () -> assertEquals(2, two.getMonIndex()),
                    () -> assertEquals(4, four.getMonIndex()),
                    () -> assertEquals(5, roster.size()));
        }

        /**
         * The same swap with the arguments the other way round gives the same order.
         */
        @Test
        @DisplayName("argument order does not matter")
        void symmetric() {
            MonsterRoster roster = filled(5);
            roster.swapPositions(4, 2);
            assertEquals(List.of(1, 4, 3, 2, 5), ids(roster.inOrder()));
        }

        /**
         * Neighbours, and the two ends.
         */
        @Test
        @DisplayName("swaps neighbours and the two ends")
        void neighboursAndEnds() {
            MonsterRoster roster = filled(4);
            roster.swapPositions(1, 2);
            assertEquals(List.of(2, 1, 3, 4), ids(roster.inOrder()));
            roster.swapPositions(2, 4);
            assertEquals(List.of(4, 1, 3, 2), ids(roster.inOrder()));
        }

        /**
         * An id that is not there means nothing is swapped.
         */
        @Test
        @DisplayName("an absent id changes nothing")
        void absentIgnored() {
            MonsterRoster roster = filled(3);
            roster.swapPositions(1, 99);
            roster.swapPositions(99, 1);
            assertAll(
                    () -> assertEquals(List.of(1, 2, 3), ids(roster.inOrder())),
                    () -> assertEquals(3, roster.size()));
        }

        /**
         * The same id twice is not a swap, whether it is present or absent; an absent pair once
         * threw, because both positions came back as -1.
         */
        @Test
        @DisplayName("the same id twice changes nothing and does not throw")
        void sameIdIgnored() {
            MonsterRoster roster = filled(3);
            assertAll(
                    () -> assertDoesNotThrow(() -> roster.swapPositions(2, 2)),
                    () -> assertDoesNotThrow(() -> roster.swapPositions(99, 99)),
                    () -> assertEquals(List.of(1, 2, 3), ids(roster.inOrder())));
        }
    }

    /**
     * C's {@code mon_pop()} says "Too many monsters!" when it finds no slot, but only
     * {@code if (character_dungeon)}, and only on that path: the {@code loading} branch of
     * {@code place_new_monster_one()} never calls {@code mon_pop()}, so a restore says nothing.
     * The message is a game message and the game carries on, so none of these cases throws.
     */
    @Nested
    @DisplayName("the 'Too many monsters!' message")
    class TooManyMonstersMessage {

        private EventsHandler realBus;
        private CapturingBus bus;
        private boolean realCharacterDungeon;

        @BeforeEach
        void setUp() {
            realBus = GameEngine.getEventsBusHandler();
            realCharacterDungeon = GameWorld.hasCharacterDungeon();
            bus = new CapturingBus();
            GameEngine.setEventsBusHandler(bus);
        }

        @AfterEach
        void tearDown() {
            GameEngine.setEventsBusHandler(realBus);
            GameWorld.setCharacterDungeon(realCharacterDungeon);
        }

        /**
         * A roster of 2 slots holds one monster, full after one add.
         */
        private MonsterRoster fullRoster() {
            MonsterRoster roster = new MonsterRoster(2);
            roster.add(monster());
            return roster;
        }

        /**
         * Dungeon built, no free slot: C prints the message and {@code mon_pop()} returns 0.
         */
        @Test
        @DisplayName("add on a full roster says it once while the dungeon exists")
        void addSaysItWhenDungeonBuilt() {
            MonsterRoster roster = fullRoster();
            GameWorld.setCharacterDungeon(true);
            assertAll(
                    () -> assertEquals(0, roster.add(monster())),
                    () -> assertEquals(List.of("Too many monsters!"), bus.messages));
        }

        /**
         * Level generation: {@code character_dungeon} is false, so C prints nothing and still
         * returns 0.
         */
        @Test
        @DisplayName("add on a full roster is silent while no dungeon exists")
        void addSilentWhenNoDungeon() {
            MonsterRoster roster = fullRoster();
            GameWorld.setCharacterDungeon(false);
            assertAll(
                    () -> assertEquals(0, roster.add(monster())),
                    () -> assertEquals(List.of(), bus.messages));
        }

        /**
         * C's restore path skips {@code mon_pop()}, so a refused {@code put} says nothing even with
         * the dungeon built.
         */
        @Test
        @DisplayName("put on a full roster is silent even while the dungeon exists")
        void putIsSilent() {
            MonsterRoster roster = fullRoster();
            GameWorld.setCharacterDungeon(true);
            assertAll(
                    () -> assertFalse(roster.put(5, monster())),
                    () -> assertEquals(List.of(), bus.messages));
        }

        /**
         * A slot was free, so {@code mon_pop()} has nothing to complain about.
         */
        @Test
        @DisplayName("add with room says nothing")
        void addWithRoomIsSilent() {
            MonsterRoster roster = new MonsterRoster(CAP);
            GameWorld.setCharacterDungeon(true);
            assertAll(
                    () -> assertEquals(1, roster.add(monster())),
                    () -> assertEquals(List.of(), bus.messages));
        }

        /**
         * Catches what {@link uk.co.jackoftradesltd.middle.Message} signals; the real bus is put
         * back after each test.
         */
        private static final class CapturingBus implements EventsHandler {
            private final List<String> messages = new ArrayList<>();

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
                if (eventType != GameEventType.EVENT_MESSAGE) return;
                messages.add(((EventDataMessage) data).message());
            }
        }
    }
}
