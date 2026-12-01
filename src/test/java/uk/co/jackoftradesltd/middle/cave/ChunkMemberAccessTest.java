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
import org.junit.jupiter.api.function.Executable;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.monsters.Monster;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the small {@link Chunk} accessors ported from fields of C's {@code struct chunk}
 * ({@code cave.h}): {@code width}, {@code height}, {@code mon_cnt}, {@code mon_current} and
 * {@code feeling}.
 *
 * <p>The one with a real behavioural boundary is {@code monsterCount}. C's
 * {@code cave_monster_count()} ({@code cave.c}) returns the live count, which rises when a monster
 * is placed and falls when its slot is wiped in {@code delete_monster_idx()} ({@code mon-make.c}).
 * It is not the capacity, which is {@code cave_monster_max()}. An earlier port returned the array
 * length, so {@code process_world}'s two compaction tests compared a constant to the limit.
 *
 * <p>Test class ChunkMemberAccessTest coded on 260929, commented in full on 260929, setFeeling test tightened on 261129, getName tests added on 261129, getMonsterRoster tests added on 261129.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkMemberAccessTest {

    /**
     * The chunk's width, in grids. Deliberately different from {@link #HEIGHT}, so a swapped pair of
     * getters fails.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 5;

    /**
     * The chunk under test, built with {@code monCurrent} at C's "nobody acting" value.
     */
    private Chunk chunk;

    /**
     * A blank monster to occupy a slot; only its presence matters to the count.
     */
    private static Monster monster() {
        return new Monster(null, null, null, 0, 0, null, 0, 0, 0, null,
                null, null, null, null, null, null, 0, 0);
    }

    /**
     * Builds a chunk with an empty monster roster.
     */
    @BeforeEach
    void newChunk() {
        chunk = new Chunk("test level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, -1, 0, new Player());
    }

    /**
     * Width and height are C's {@code c->width} and {@code c->height}.
     */
    @Nested
    @DisplayName("width and height")
    class Dimensions {

        /**
         * Each getter returns its own constructor argument, not the other's.
         */
        @Test
        @DisplayName("each getter returns its own dimension")
        void dimensions() {
            assertEquals(WIDTH, chunk.getWidth());
            assertEquals(HEIGHT, chunk.getHeight());
        }
    }

    /**
     * {@code monsterCount} is C's {@code cave_monster_count()}, the live count.
     */
    @Nested
    @DisplayName("monsterCount")
    class MonsterCount {

        /**
         * A fresh chunk has no monsters, whatever its capacity.
         */
        @Test
        @DisplayName("an empty chunk counts none, not its capacity")
        void emptyChunk() {
            assertEquals(0, chunk.monsterCount());
        }

        /**
         * Each occupied slot adds one, and the capacity is unchanged.
         */
        @Test
        @DisplayName("each occupied slot adds one")
        void occupiedSlotsCount() {
            chunk.getMonsterRoster().put(1, monster());
            assertEquals(1, chunk.monsterCount());

            chunk.getMonsterRoster().put(3, monster());
            assertEquals(2, chunk.monsterCount(), "gaps between occupied ids are not counted");
        }

        /**
         * Removing a monster from the roster, as {@code delete_monster_idx()} does, takes the count back down.
         */
        @Test
        @DisplayName("removing a monster lowers the count")
        void clearedSlotFalls() {
            chunk.getMonsterRoster().put(1, monster());
            chunk.getMonsterRoster().put(2, monster());

            chunk.getMonsterRoster().remove(1);

            assertEquals(1, chunk.monsterCount());
        }
    }

    /**
     * {@code mon_current} is {@code -1} when no monster is acting.
     */
    @Nested
    @DisplayName("getMonCurrent")
    class MonCurrent {

        /**
         * The constructor's value comes back untouched, {@code -1} included, since callers test
         * {@code > 0}.
         */
        @Test
        @DisplayName("returns the nobody-acting value -1 as constructed")
        void nobodyActing() {
            assertEquals(-1, chunk.getMonCurrent());
        }

        /**
         * A positive index is returned as given.
         */
        @Test
        @DisplayName("returns an acting monster's index")
        void someoneActing() {
            Chunk acting = new Chunk("test level", 0, 0, 0, 0, 0, false,
                    HEIGHT, WIDTH, 0, 4, 2, 0, new Player());
            assertEquals(2, acting.getMonCurrent());
        }
    }

    /**
     * {@code setFeeling} records the packed value.
     */
    @Nested
    @DisplayName("setFeeling")
    class Feeling {

        /**
         * Reads the private {@code feeling} field, since the class has no getter for it yet.
         *
         * @return the packed feeling the chunk holds
         * @throws ReflectiveOperationException if the field cannot be reached
         */
        private int storedFeeling() throws ReflectiveOperationException {
            Field field = Chunk.class.getDeclaredField("feeling");
            field.setAccessible(true);
            return field.getInt(chunk);
        }

        /**
         * C's {@code c->feeling = feeling} stores the number unchanged, and the object feeling and
         * the monster feeling are unpacked from it later as {@code feeling / 10} and
         * {@code feeling % 10}. The value 43 is the object feeling 4 over the monster feeling 3, so
         * a store that split, scaled or swapped the two would not read back as 43. A second call
         * replaces the first, as an assignment does.
         *
         * @throws ReflectiveOperationException if the field cannot be reached
         */
        @Test
        @DisplayName("recording a packed feeling stores it unchanged, and a second call replaces it")
        void storesTheValueUnchanged() throws ReflectiveOperationException {
            assertEquals(0, storedFeeling(), "a new chunk holds no feeling");

            chunk.setFeeling(43);
            assertEquals(43, storedFeeling());
            assertEquals(4, storedFeeling() / 10, "the object feeling");
            assertEquals(3, storedFeeling() % 10, "the monster feeling");

            chunk.setFeeling(0);
            assertEquals(0, storedFeeling());
        }
    }

    /**
     * {@code getName} is the read of C's {@code c->name}.
     */
    @Nested
    @DisplayName("getName")
    class Name {

        /**
         * The name given to the constructor comes back unchanged, so the arena test that compares
         * it against a level name sees what generation set.
         */
        @Test
        @DisplayName("returns the constructor's name unchanged")
        void returnsTheName() {
            assertEquals("test level", chunk.getName());
        }

        /**
         * An unnamed chunk, built with {@code null}, answers {@code null} and not an empty string,
         * as the Javadoc says. C's {@code c->name} is a {@code NULL} string pointer there.
         */
        @Test
        @DisplayName("an unnamed chunk answers null")
        void unnamedAnswersNull() {
            Chunk unnamed = new Chunk(null, 0, 0, 0, 0, 0, false,
                    HEIGHT, WIDTH, 0, 4, -1, 0, new Player());

            assertNull(unnamed.getName());
        }
    }

    /**
     * What a freshly built chunk holds, and what {@code caveMonster} answers at the edges of its
     * array.
     */
    @Nested
    @DisplayName("construction and monster lookup")
    class ConstructionAndLookup {

        /**
         * C's {@code cave_new()} ({@code cave.c}) zero-fills every square, so a fresh grid is dark
         * and unoccupied. An occupant of zero is what makes the grid free and a light of zero is what
         * makes it unlit; anything else would read as a monster standing on every grid.
         */
        @Test
        @DisplayName("a new chunk's squares are zeroed, as cave_new() leaves them")
        void newChunkSquaresAreZeroed() {
            List<Executable> checks = new ArrayList<>();
            for (int x = 0; x < WIDTH; x++) {
                for (int y = 0; y < HEIGHT; y++) {
                    Square s = chunk.getSquare(Loc.row(y).col(x));
                    String at = "(" + x + "," + y + ")";
                    checks.add(() -> assertEquals(0, s.getLight(), at + " light"));
                    checks.add(() -> assertEquals(0, s.getMonsterIndex(), at + " occupant"));
                }
            }
            assertAll(checks);
        }

        /**
         * C's {@code cave_monster()} returns {@code NULL} for an index of zero or below. An index
         * absent from the roster has no C answer, because C reads a zeroed struct, so {@code null} is
         * the safe reading, whether the id was never issued or is far above anything it could hold.
         */
        @Test
        @DisplayName("caveMonster answers null for index 0, negative and absent ids")
        void caveMonsterBoundaries() {
            assertAll(
                    () -> assertNull(chunk.caveMonster(0), "the reserved dummy slot"),
                    () -> assertNull(chunk.caveMonster(-1), "C returns NULL for idx <= 0"),
                    () -> assertNull(chunk.caveMonster(1), "an id never issued"),
                    () -> assertNull(chunk.caveMonster(GameConstants.getLevelMaxMonsters()),
                            "an id above anything the roster could hold"));
        }
    }

    /**
     * {@code getMonsterRoster} has no C function; it hands out the roster that stands in for C's
     * {@code c->monsters}, {@code c->mon_cnt} and {@code c->mon_max}. C's {@code cave_new()}
     * ({@code cave.c}) sizes that array to {@code z_info->level_monster_max}, the
     * {@code level-max:monsters} constant.
     */
    @Nested
    @DisplayName("getMonsterRoster")
    class MonsterRosterAccess {

        /**
         * A new chunk holds no monsters, as {@code cave_new()} zero-fills the array and sets the
         * live count to zero.
         */
        @Test
        @DisplayName("a new chunk's roster is present and empty")
        void freshRosterIsEmpty() {
            MonsterRoster roster = chunk.getMonsterRoster();

            assertNotNull(roster);
            assertEquals(0, roster.size());
        }

        /**
         * The roster is the live one, not a copy: every call answers the same object, so a
         * monster put through one call is seen through the next.
         */
        @Test
        @DisplayName("every call answers the same live roster")
        void sameRosterEveryCall() {
            assertSame(chunk.getMonsterRoster(), chunk.getMonsterRoster());

            chunk.getMonsterRoster().put(2, monster());

            assertTrue(chunk.getMonsterRoster().contains(2));
        }

        /**
         * A change made through the roster shows in the chunk's own readers at once: the lookup
         * ({@code cave_monster()}), the processing-order list and the live count
         * ({@code cave_monster_count()}).
         */
        @Test
        @DisplayName("a put through the roster shows in caveMonster, getMonsters and monsterCount")
        void changesShowInChunkReaders() {
            Monster mon = monster();

            chunk.getMonsterRoster().put(4, mon);

            assertAll(
                    () -> assertSame(mon, chunk.caveMonster(4)),
                    () -> assertEquals(List.of(mon), chunk.getMonsters()),
                    () -> assertEquals(1, chunk.monsterCount()));
        }

        /**
         * The roster is sized by {@code level-max:monsters}, what C sizes the array to. C never
         * uses slot 0, so the level holds one fewer monster than that; the cap counts live
         * monsters, so the roster takes exactly that many and refuses the next.
         */
        @Test
        @DisplayName("the roster holds level-max:monsters minus one and refuses one more")
        void capIsLevelMaxMonsters() {
            int cap = GameConstants.getLevelMaxMonsters() - 1;
            MonsterRoster roster = chunk.getMonsterRoster();

            for (int id = 1; id <= cap; id++) {
                assertTrue(roster.put(id, monster()), "id " + id + " is within the cap");
            }

            assertAll(
                    () -> assertEquals(cap, chunk.monsterCount()),
                    () -> assertFalse(roster.put(cap + 1, monster()), "one past the cap"),
                    () -> assertEquals(0, roster.add(monster()), "add reports a full roster with 0"));
        }

        /**
         * Two chunks never share a roster, so a monster on one level is not on another.
         */
        @Test
        @DisplayName("two chunks have separate rosters")
        void rostersAreNotShared() {
            Chunk other = new Chunk("other level", 0, 0, 0, 0, 0, false,
                    HEIGHT, WIDTH, 0, 4, -1, 0, new Player());

            chunk.getMonsterRoster().put(1, monster());

            assertAll(
                    () -> assertNotSame(chunk.getMonsterRoster(), other.getMonsterRoster()),
                    () -> assertEquals(0, other.monsterCount()));
        }
    }
}
