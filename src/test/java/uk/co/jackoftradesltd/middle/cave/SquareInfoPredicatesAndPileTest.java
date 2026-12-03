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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.objects.Artifact;
import uk.co.jackoftradesltd.middle.objects.Curse;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the parts of {@link Square} that no other {@code Square*Test} reaches: the twenty public
 * info predicates, the light and occupant accessors, and the object-pile readers
 * ({@link Square#getTopObject()}, {@link Square#getSquarePileIterator()},
 * {@link Square#hasObjectArtifact()}, {@link Square#pileExcise(ItemObject)}).
 *
 * <p>The expected values come from {@code cave-square.c}, not from the port. Each info predicate
 * there is {@code sqinfo_has(square(c, grid)->info, SQUARE_X)} for one named flag, and the first
 * group pins that mapping. {@code SquareInfoFlagsTest} reads every flag through
 * {@code hasInfoFlag}, so it cannot see a predicate wired to the wrong flag, such as
 * {@code isNoMap} reading {@code SQUARE_NO_ESP}. Each flag is turned on alone and every predicate is
 * asked, so a crossed pair shows up as one false negative and one false positive.
 *
 * <p>The pile readers are pinned for order. C's {@code square_object} is the head of the list and
 * {@code pile_insert} makes the newest object the head, so the object put on the floor last is the
 * top object and the first one a walk meets. {@code Pile} keeps its head at index 0, as C's list
 * does, so the order a caller sees is the list's own.
 *
 * <p>Class SquareInfoPredicatesAndPileTest coded on 261202, commented in full on 261202, stale
 * wording about the pile's order corrected on 261203.
 *
 * @author Rowan Crowther
 */
class SquareInfoPredicatesAndPileTest {

    /**
     * The twenty info predicates against the flag each one tests in {@code cave-square.c}, in the
     * order the C file lists them. Insertion order is kept so a failure names the first crossed pair.
     */
    private static final Map<SquareEnum, Predicate<Square>> PREDICATES = new LinkedHashMap<>();

    static {
        PREDICATES.put(SquareEnum.SQUARE_MARK, Square::isMark);
        PREDICATES.put(SquareEnum.SQUARE_GLOW, Square::isGlow);
        PREDICATES.put(SquareEnum.SQUARE_VAULT, Square::isVault);
        PREDICATES.put(SquareEnum.SQUARE_ROOM, Square::isRoom);
        PREDICATES.put(SquareEnum.SQUARE_SEEN, Square::isSeen);
        PREDICATES.put(SquareEnum.SQUARE_VIEW, Square::isView);
        PREDICATES.put(SquareEnum.SQUARE_WASSEEN, Square::wasSeen);
        PREDICATES.put(SquareEnum.SQUARE_FEEL, Square::isFeel);
        PREDICATES.put(SquareEnum.SQUARE_TRAP, Square::isTrap);
        PREDICATES.put(SquareEnum.SQUARE_INVIS, Square::isInvis);
        PREDICATES.put(SquareEnum.SQUARE_WALL_INNER, Square::isWallInner);
        PREDICATES.put(SquareEnum.SQUARE_WALL_OUTER, Square::isWallOuter);
        PREDICATES.put(SquareEnum.SQUARE_WALL_SOLID, Square::isWallSolid);
        PREDICATES.put(SquareEnum.SQUARE_MON_RESTRICT, Square::isMonRestrict);
        PREDICATES.put(SquareEnum.SQUARE_NO_TELEPORT, Square::isNoTeleport);
        PREDICATES.put(SquareEnum.SQUARE_NO_MAP, Square::isNoMap);
        PREDICATES.put(SquareEnum.SQUARE_NO_ESP, Square::isNoEsp);
        PREDICATES.put(SquareEnum.SQUARE_PROJECT, Square::isProject);
        PREDICATES.put(SquareEnum.SQUARE_DTRAP, Square::isDTrap);
        PREDICATES.put(SquareEnum.SQUARE_NO_STAIRS, Square::isNoStairs);
    }

    /**
     * Writes a private field on an {@link ItemObject} by reflection; {@code artifact} has no setter.
     *
     * @param item  the item to modify
     * @param name  the declared field name
     * @param value the value to write
     */
    private static void set(ItemObject item, String name, Object value) {
        try {
            Field field = ItemObject.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(item, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("ItemObject." + name + " is no longer settable by reflection", e);
        }
    }

    /**
     * An item whose {@code artifact} field is non-null, which is all {@code obj->artifact} asks.
     *
     * @return an artefact item
     */
    private static ItemObject artefact() {
        ItemObject item = new ItemObject();
        set(item, "artifact", new Artifact("Test", null, TValue.TV_SWORD, null, 0, 0, 0, 0, 0, 0, 0, 0,
                new Flag<>(ObjectFlag.class), Map.of(), Map.of(), Set.of(), Set.of(),
                new TreeMap<>(Curse.CURSE_ORDER), 0, 0, 0, 0, null, null, null));
        return item;
    }

    /**
     * A bare square: no feature, dark, empty.
     *
     * @return a new square
     */
    private static Square bare() {
        return new Square(null, 0, 0);
    }

    /**
     * Mapping of each public info predicate to its C flag.
     */
    @Nested
    @DisplayName("info predicates")
    class InfoPredicates {

        /**
         * A fresh square has no flag on, so every predicate is false. C's squares are zeroed.
         */
        @Test
        @DisplayName("a fresh square answers false to all twenty")
        void freshSquareIsAllFalse() {
            Square square = bare();
            PREDICATES.forEach((flag, predicate) ->
                    assertFalse(predicate.test(square), flag + " should be off on a new square"));
        }

        /**
         * With one flag on, exactly the predicate C ties to that flag is true. Checking the other
         * nineteen is what catches two predicates swapped.
         */
        @Test
        @DisplayName("each flag turns on its own predicate and no other")
        void eachFlagHitsOnlyItsPredicate() {
            for (SquareEnum flag : PREDICATES.keySet()) {
                Square square = bare();
                square.sqInfoOn(flag);

                PREDICATES.forEach((other, predicate) -> assertEquals(other == flag, predicate.test(square),
                        "with only " + flag + " on, the predicate for " + other));
            }
        }

        /**
         * Turning the flag off again returns the predicate to false, so the predicate is reading the
         * live field and not a value cached when the flag went on.
         */
        @Test
        @DisplayName("clearing the flag clears the predicate")
        void clearingTheFlagClearsThePredicate() {
            for (SquareEnum flag : PREDICATES.keySet()) {
                Square square = bare();
                square.sqInfoOn(flag);
                square.sqInfoOff(flag);

                assertFalse(PREDICATES.get(flag).test(square), flag + " predicate after on then off");
            }
        }

        /**
         * {@code SQUARE_CLOSE_PLAYER} has no predicate in {@code cave-square.c}, so setting it must
         * not make any of the twenty answer true.
         */
        @Test
        @DisplayName("the flag with no C predicate moves none of them")
        void closePlayerHasNoPredicate() {
            Square square = bare();
            square.sqInfoOn(SquareEnum.SQUARE_CLOSE_PLAYER);

            PREDICATES.forEach((flag, predicate) ->
                    assertFalse(predicate.test(square), flag + " with only SQUARE_CLOSE_PLAYER on"));
        }

        /**
         * Every predicate true together, the state {@code setUpTest(true)} builds, to show none of
         * them depends on another flag being off.
         */
        @Test
        @DisplayName("all flags on, all twenty true")
        void allOn() {
            Square square = bare();
            PREDICATES.keySet().forEach(square::sqInfoOn);

            PREDICATES.forEach((flag, predicate) ->
                    assertTrue(predicate.test(square), flag + " with every flag on"));
        }
    }

    /**
     * Light and occupant accessors.
     */
    @Nested
    @DisplayName("light and occupant")
    class LightAndOccupant {

        /**
         * C: {@code square_islit} is {@code square_light(c, grid) > 0}, so the boundary is between
         * 0 and 1, and a negative light, which darkness sources produce, is not lit.
         */
        @Test
        @DisplayName("lit means light above zero")
        void litBoundary() {
            Square square = new Square(null, 0, 0);
            assertEquals(0, square.getLight());
            assertFalse(square.isLit());

            square.setLight(1);
            assertEquals(1, square.getLight());
            assertTrue(square.isLit());

            square.setLight(0);
            assertFalse(square.isLit());

            square.setLight(-3);
            assertEquals(-3, square.getLight(), "a negative light is stored as given, not clamped");
            assertFalse(square.isLit());
        }

        /**
         * The constructor's light is the starting value and is read back unchanged.
         */
        @Test
        @DisplayName("the constructor's light is the starting light")
        void constructorLight() {
            assertTrue(new Square(null, 2, 0).isLit());
            assertFalse(new Square(null, 0, 0).isLit());
        }

        /**
         * Light is independent of the permanent glow flag, as C keeps {@code square->light} and
         * {@code SQUARE_GLOW} apart.
         */
        @Test
        @DisplayName("light and the glow flag are independent")
        void lightIsNotGlow() {
            Square square = bare();
            square.sqInfoOn(SquareEnum.SQUARE_GLOW);
            assertTrue(square.isGlow());
            assertFalse(square.isLit());

            Square lit = new Square(null, 4, 0);
            assertTrue(lit.isLit());
            assertFalse(lit.isGlow());
        }

        /**
         * C: {@code square_set_mon} is one assignment, {@code mon < 0} is the player, {@code != 0}
         * is occupied. A monster index, the player, and then empty again.
         */
        @Test
        @DisplayName("setMonsterIndex is read back by every occupancy predicate")
        void setMon() {
            Square square = bare();
            assertEquals(0, square.getMonsterIndex());
            assertFalse(square.isOccupied());

            square.setMonsterIndex(7);
            assertEquals(7, square.getMonsterIndex());
            assertTrue(square.isOccupied());
            assertFalse(square.isPlayer());
            assertFalse(square.isFree());

            square.setMonsterIndex(-1);
            assertEquals(-1, square.getMonsterIndex());
            assertTrue(square.isOccupied());
            assertTrue(square.isPlayer());

            square.setMonsterIndex(0);
            assertEquals(0, square.getMonsterIndex());
            assertFalse(square.isOccupied());
            assertFalse(square.isPlayer());
            assertTrue(square.isFree());
        }
    }

    /**
     * Readers over the object pile.
     */
    @Nested
    @DisplayName("object pile")
    class ObjectPile {

        /**
         * C: {@code square_object} is {@code NULL} for an empty list, and a walk meets nothing.
         */
        @Test
        @DisplayName("an empty pile has no top object and an empty walk")
        void emptyPile() {
            Square square = bare();
            assertNull(square.getTopObject());
            assertFalse(square.getSquarePileIterator().hasNext());
            assertFalse(square.hasObjectArtifact());
        }

        /**
         * C: {@code pile_insert} links the new object in at the head, and {@code square_object}
         * returns the head. Three objects put down in order a, b, c give c on top.
         */
        @Test
        @DisplayName("the object put down last is the top object")
        void newestIsTop() {
            Square square = bare();
            ItemObject a = new ItemObject();
            ItemObject b = new ItemObject();
            ItemObject c = new ItemObject();
            square.getObjectPile().insert(a);
            assertSame(a, square.getTopObject());
            square.getObjectPile().insert(b);
            assertSame(b, square.getTopObject());
            square.getObjectPile().insert(c);
            assertSame(c, square.getTopObject());
        }

        /**
         * C's walk {@code for (obj = square_object(c, grid); obj; obj = obj->next)} runs head to
         * tail, so the objects come out newest first.
         */
        @Test
        @DisplayName("the walk runs head first, newest to oldest")
        void walkIsHeadFirst() {
            Square square = bare();
            ItemObject a = new ItemObject();
            ItemObject b = new ItemObject();
            ItemObject c = new ItemObject();
            square.getObjectPile().insert(a);
            square.getObjectPile().insert(b);
            square.getObjectPile().insert(c);

            List<ItemObject> walked = new ArrayList<>();
            Iterator<ItemObject> it = square.getSquarePileIterator();
            while (it.hasNext()) walked.add(it.next());

            assertEquals(List.of(c, b, a), walked);
            assertSame(square.getTopObject(), walked.getFirst(), "the first object met is the top object");
        }

        /**
         * C: {@code square_changeable} refuses a grid if any object in the walk has
         * {@code obj->artifact} set. Position in the pile must not matter, so the artefact is tried
         * at the head, the middle and the tail.
         */
        @Test
        @DisplayName("an artefact anywhere in the pile is found")
        void artefactAnywhere() {
            for (int position = 0; position < 3; position++) {
                Square square = bare();
                for (int i = 0; i < 3; i++) {
                    square.getObjectPile().insert(i == position ? artefact() : new ItemObject());
                }
                assertTrue(square.hasObjectArtifact(), "artefact inserted " + position + " of 3");
            }
        }

        /**
         * Ordinary objects alone are not an artefact grid.
         */
        @Test
        @DisplayName("a pile of ordinary objects has no artefact")
        void noArtefact() {
            Square square = bare();
            square.getObjectPile().insert(new ItemObject());
            square.getObjectPile().insert(new ItemObject());

            assertFalse(square.hasObjectArtifact());
        }

        /**
         * C: {@code square_excise_object} unlinks one object and leaves the rest in order. Taking
         * the head makes the next one the top object.
         */
        @Test
        @DisplayName("excising the head promotes the next object")
        void exciseHead() {
            Square square = bare();
            ItemObject a = new ItemObject();
            ItemObject b = new ItemObject();
            ItemObject c = new ItemObject();
            square.getObjectPile().insert(a);
            square.getObjectPile().insert(b);
            square.getObjectPile().insert(c);

            square.pileExcise(c);

            assertFalse(square.holdsObject(c));
            assertSame(b, square.getTopObject());
            assertTrue(square.holdsObject(a));
            assertTrue(square.holdsObject(b));
        }

        /**
         * Excising from the middle leaves head and tail in their order.
         */
        @Test
        @DisplayName("excising the middle keeps the rest in order")
        void exciseMiddle() {
            Square square = bare();
            ItemObject a = new ItemObject();
            ItemObject b = new ItemObject();
            ItemObject c = new ItemObject();
            square.getObjectPile().insert(a);
            square.getObjectPile().insert(b);
            square.getObjectPile().insert(c);

            square.pileExcise(b);

            List<ItemObject> walked = new ArrayList<>();
            square.getSquarePileIterator().forEachRemaining(walked::add);
            assertEquals(List.of(c, a), walked);
        }

        /**
         * Excising the only object empties the pile, and the object is orphaned so it can go into
         * another pile, as C's "leaving it orphaned" says.
         */
        @Test
        @DisplayName("excising the only object empties the pile and frees the object")
        void exciseOnly() {
            Square square = bare();
            ItemObject a = new ItemObject();
            square.getObjectPile().insert(a);

            square.pileExcise(a);

            assertNull(square.getTopObject());
            assertNull(a.getOwningPile());
            Square other = bare();
            other.getObjectPile().insert(a);
            assertTrue(other.holdsObject(a));
        }

        /**
         * C: {@code pile_excise} fails its integrity check for an object that is not in the pile.
         * The port throws rather than quit, and the pile is left as it was.
         */
        @Test
        @DisplayName("excising an object that is not here throws and changes nothing")
        void exciseStranger() {
            Square square = bare();
            ItemObject a = new ItemObject();
            square.getObjectPile().insert(a);

            assertThrows(RuntimeException.class, () -> square.pileExcise(new ItemObject()));

            assertSame(a, square.getTopObject());
        }

        /**
         * An object lying on another square's pile is not on this one, so excising it here throws
         * and leaves its owner alone.
         */
        @Test
        @DisplayName("excising an object from another square's pile throws")
        void exciseFromOtherSquare() {
            Square here = bare();
            Square there = bare();
            ItemObject a = new ItemObject();
            there.getObjectPile().insert(a);

            assertThrows(RuntimeException.class, () -> here.pileExcise(a));

            assertTrue(there.holdsObject(a));
        }
    }
}
