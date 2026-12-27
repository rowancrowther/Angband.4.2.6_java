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

package uk.co.jackoftradesltd.channel.messages.data;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.uichannel.UIEntryValueSnapshot;
import uk.co.jackoftradesltd.middle.game.event.EventDataMissile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the {@link GameEventData} payload shapes — the port of the arms of C's
 * {@code game_event_data} union ({@code src/game-event.h}).
 *
 * <p>These are data carriers with no behaviour, so the interesting failures are not logic errors
 * but <b>argument-order errors</b>. Several of them are two or more same-typed components in a
 * row: a grid is two {@code int}s, a size is two {@code int}s, a bolt has three adjacent
 * {@code boolean}s. Swap any pair and the code compiles perfectly and is wrong — a mirrored map,
 * a transposed room, an invisible bolt — with the symptom appearing a long way from the
 * constructor that caused it.
 *
 * <p>So the tests below deliberately use <b>asymmetric values</b>: never {@code (1, 1)}, never
 * two booleans set the same way. A test built from symmetric values passes under transposition
 * and is worse than no test, because it looks like cover. For the same reason there are no
 * round-trip assertions here: a round trip passes when both directions are wrong the same way.
 * Each ordering is instead pinned against the C original it is ported from.
 *
 * @author Rowan Crowther
 */
class EventDataTest {

    /**
     * Every payload shape in use is a {@link GameEventData}, which is what lets the bus carry them
     * all through one dispatch signature. Two of them live outside this package:
     * {@link EventDataMissile} and {@link UIEntryValueSnapshot}. The deprecated
     * {@code EventDataBirthStage} is left out, because nothing uses it.
     *
     * <p>Function everyShapeIsAGameEventData coded before 261227, commented in full on 261227,
     * given the two payloads from other packages on 261227.
     */
    @Test
    void everyShapeIsAGameEventData() {
        assertInstanceOf(GameEventData.class, new EventDataGrid(1, 2));
        assertInstanceOf(GameEventData.class, new EventDataSize(1, 2));
        assertInstanceOf(GameEventData.class, new EventDataString("x"));
        assertInstanceOf(GameEventData.class, new EventDataBoolean(true));
        assertInstanceOf(GameEventData.class, new EventDataMessage(MessageType.MSG_GENERIC, "x"));
        assertInstanceOf(GameEventData.class, new EventDataTunnel(1, 2, 3, 4, 5, false));
        assertInstanceOf(GameEventData.class, new EventDataBolt(ProjectionEnum.PROJ_FIRE, true, true, true,
                new EventDataGrid(1, 2), new EventDataGrid(3, 4)));
        assertInstanceOf(GameEventData.class, new EventDataBirthPoints(new int[5], new int[5], 20));
        assertInstanceOf(GameEventData.class, new EventDataExplosion(ProjectionEnum.PROJ_FIRE, 0,
                new ArrayList<>(), false, new ArrayList<>(), new ArrayList<>(), new EventDataGrid(0, 0)));
        assertInstanceOf(GameEventData.class, new EventDataStat(1, 2));
        assertInstanceOf(GameEventData.class, new EventDataFullStat(0, 1, 2, 3));
        assertInstanceOf(GameEventData.class, new EventDataStrings("a", "b"));
        assertInstanceOf(GameEventData.class, new EventDataInt(1));
        assertInstanceOf(GameEventData.class, new EventDataLong(1L));
        assertInstanceOf(GameEventData.class, new EventDataLongStat(1L, 2L));
        assertInstanceOf(GameEventData.class, new EventDataColourString(new AngbandDisplayCharacter[0]));
        assertInstanceOf(GameEventData.class, new EventDataMonsterInfo(1, 2, true, true, false, false,
                false, false, false, false, false, false));
        assertInstanceOf(GameEventData.class, new EventDataPlayerSpeed(110, false));
        assertInstanceOf(GameEventData.class, new EventDataMissile(null, true, new EventDataGrid(1, 2)));
        assertInstanceOf(GameEventData.class, new UIEntryValueSnapshot(Map.of()));
    }

    /**
     * Tests for {@link EventDataGrid}, the coordinate pair every position-carrying payload uses.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Grids {

        /**
         * Row first, column second. C's {@code struct loc} is {@code {int x, y;}}, so anything
         * translating from the core's own {@code Loc} crosses the order, and this is the assertion
         * that would fail if it stopped doing so.
         */
        @Test
        void aGridIsRowThenColumn() {
            EventDataGrid grid = new EventDataGrid(3, 17);

            assertEquals(3, grid.row(), "first component is the row - C's y");
            assertEquals(17, grid.col(), "second component is the column - C's x");
        }

        /**
         * The transposition guard proper: the same two numbers the other way round must not be an
         * equal grid.
         */
        @Test
        void aTransposedGridIsADifferentGrid() {
            assertNotEquals(new EventDataGrid(3, 17), new EventDataGrid(17, 3));
        }

        /**
         * C's {@code update_maps} ({@code ui-display.c}) redraws the whole map only when both
         * coordinates are -1, so both must be carried as given, and a grid with one -1 is a
         * different value from the whole-map one.
         */
        @Test
        void theWholeMapValueIsBothCoordinatesMinusOne() {
            EventDataGrid wholeMap = new EventDataGrid(-1, -1);

            assertEquals(-1, wholeMap.row());
            assertEquals(-1, wholeMap.col());
            assertNotEquals(wholeMap, new EventDataGrid(-1, 0));
            assertNotEquals(wholeMap, new EventDataGrid(0, -1));
        }

        @Test
        void gridsAreComparedByValue() {
            assertEquals(new EventDataGrid(3, 17), new EventDataGrid(3, 17));
        }

        /**
         * A grid is a payload in its own right, not only a component of one — C's union carries a
         * bare {@code struct loc} for events that concern a single square.
         */
        @Test
        void aGridIsItselfAPayload() {
            assertInstanceOf(GameEventData.class, new EventDataGrid(0, 0));
        }
    }

    /**
     * Tests for {@link EventDataSize}.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Sizes {

        /**
         * Height first. C declares {@code struct { int h, w; }} and passes
         * {@code event_signal_size(type, h, w)} — while the natural English phrase is "width and
         * height", which is the wrong way round. That mismatch is the whole reason this test
         * exists.
         */
        @Test
        void aSizeIsHeightThenWidth() {
            EventDataSize size = new EventDataSize(11, 33);

            assertEquals(11, size.height(), "first component is the height - C's h");
            assertEquals(33, size.width(), "second component is the width - C's w");
        }

        /**
         * C's {@code event_signal_size} assigns both {@code int}s straight into the union with no
         * range check or clamp, so whatever a room builder computes arrives unchanged.
         */
        @Test
        void sizesAreCarriedUnchangedWithoutRangeChecks() {
            for (int[] pair : new int[][]{{0, 0}, {-1, -2}, {Integer.MIN_VALUE, Integer.MAX_VALUE}}) {
                EventDataSize size = new EventDataSize(pair[0], pair[1]);

                assertEquals(pair[0], size.height(), "height");
                assertEquals(pair[1], size.width(), "width");
            }
        }

        @Test
        void aTransposedSizeIsADifferentSize() {
            assertNotEquals(new EventDataSize(11, 33), new EventDataSize(33, 11));
        }
    }

    /**
     * Tests for the single-component payloads.
     *
     * @author Rowan Crowther
     */
    @Nested
    class SimplePayloads {

        @Test
        void aStringPayloadCarriesItsText() {
            assertEquals("Initializing arrays...", new EventDataString("Initializing arrays...").string());
        }

        @Test
        void stringPayloadsAreComparedByValue() {
            assertEquals(new EventDataString("room"), new EventDataString("room"));
            assertNotEquals(new EventDataString("room"), new EventDataString("vault"));
        }

        /**
         * C's {@code event_signal_string} ({@code game-event.c}) stores the pointer it is given
         * without a check, and the handlers in {@code wiz-stats.c} test it for {@code NULL}. No
         * text is not empty text.
         *
         * <p>Method aStringPayloadMayCarryNoText coded on 261227, commented in full on 261227.
         */
        @Test
        void aStringPayloadMayCarryNoText() {
            EventDataString noText = new EventDataString(null);

            assertNull(noText.string());
            assertNotEquals(new EventDataString(""), noText);
        }

        @Test
        void aBooleanPayloadCarriesItsFlag() {
            assertTrue(new EventDataBoolean(true).value());
            assertFalse(new EventDataBoolean(false).value());
        }
    }

    /**
     * Tests for {@link EventDataStat}, reused for {@code EVENT_HP} ({@code chp}/{@code mhp}),
     * {@code EVENT_MANA} ({@code csp}/{@code msp}), {@code EVENT_PLAYERLEVEL} ({@code lev}/
     * {@code max_lev}) and {@code EVENT_AC} ({@code known_state.ac}/{@code known_state.to_a}) — pairs
     * read directly off C's {@code player} by {@code prt_hp}, {@code prt_sp}, {@code prt_level} and
     * {@code prt_ac} ({@code [C] ui-display.c}), with no payload struct behind any of them.
     *
     * @author Rowan Crowther
     */
    @Nested
    class StatPairs {

        /**
         * C's {@code get_panel_combat} ({@code [C] ui-player.c}) prints {@code known_state.to_a} with
         * {@code "%+d"} and no floor, so a penalty larger than the base is carried as it is.
         *
         * <p>Function aNegativeArmourBonusIsKept coded on 261227, commented in full on 261227.
         */
        @Test
        void aNegativeArmourBonusIsKept() {
            EventDataStat cursed = new EventDataStat(3, -10);

            assertEquals(3, cursed.current());
            assertEquals(-10, cursed.other());
        }

        /**
         * Current first, other second — asymmetric values, so a swap of the two would be visible.
         */
        @Test
        void aStatPairCarriesCurrentThenOther() {
            EventDataStat stat = new EventDataStat(30, 40);

            assertEquals(30, stat.current(), "first component is current - C's chp/csp/lev");
            assertEquals(40, stat.other(), "second component is other - C's mhp/msp/max_lev");
        }

        @Test
        void aTransposedStatPairIsADifferentPayload() {
            assertNotEquals(new EventDataStat(30, 40), new EventDataStat(40, 30));
        }

        /**
         * {@code prt_hp}/{@code prt_sp} colour full green when current has reached its pair and
         * {@code prt_level} switches "Level"/"LEVEL" the same way ({@code lev >= max_lev},
         * {@code [C] ui-display.c}) — the record stores the equal pair verbatim; the colour choice
         * itself is the front end's, not this payload's.
         */
        @Test
        void anEqualPairIsStoredAsGiven() {
            EventDataStat full = new EventDataStat(40, 40);

            assertEquals(40, full.current());
            assertEquals(40, full.other());
        }

        /**
         * {@code current} can be driven below {@code other} — an injured HP/mana pool, or a level
         * drained below its {@code max_lev} — and the record does not clamp or reorder it; that
         * comparison is left to whoever reads the pair.
         */
        @Test
        void currentBelowOtherIsStoredAsGiven() {
            EventDataStat drained = new EventDataStat(12, 40);

            assertEquals(12, drained.current());
            assertEquals(40, drained.other());
        }

        /**
         * {@code current} at zero is a reachable value: C's {@code take_hit}
         * ({@code [C] player-util.c}) kills only when {@code chp < 0}, so a player at 0 HP is alive
         * and their row is still drawn.
         */
        @Test
        void currentAtZeroIsStoredUnchanged() {
            assertEquals(0, new EventDataStat(0, 40).current());
        }

        /**
         * {@code current} below zero is reachable too: {@code take_hit} subtracts the damage and
         * raises {@code PR_HP} before it tests for death, and bloodlust can keep a player alive
         * there. The record does not clamp it to zero.
         *
         * <p>Function currentBelowZeroIsStoredUnchanged coded on 261227, commented in full on
         * 261227.
         */
        @Test
        void currentBelowZeroIsStoredUnchanged() {
            EventDataStat dying = new EventDataStat(-3, 40);

            assertEquals(-3, dying.current());
            assertEquals(40, dying.other());
        }

        /**
         * {@code prt_hp}, {@code prt_sp} and {@code prt_level} ({@code [C] ui-display.c}) each
         * treat current above its pair the same as equal to it ({@code >=}), so the record must
         * not clamp it down.
         *
         * <p>Function currentAboveOtherIsStoredAsGiven coded on 261227, commented in full on
         * 261227.
         */
        @Test
        void currentAboveOtherIsStoredAsGiven() {
            EventDataStat over = new EventDataStat(41, 40);

            assertEquals(41, over.current());
            assertEquals(40, over.other());
        }

        /**
         * C holds all six fields as {@code int16_t} ({@code [C] player.h}), so both ends of that
         * range must arrive unchanged in either position.
         *
         * <p>Function theSixteenBitLimitsArriveUnchanged coded on 261227, commented in full on
         * 261227.
         */
        @Test
        void theSixteenBitLimitsArriveUnchanged() {
            EventDataStat limits = new EventDataStat(Short.MIN_VALUE, Short.MAX_VALUE);

            assertEquals(-32768, limits.current());
            assertEquals(32767, limits.other());
        }

        @Test
        void statPairsAreComparedByValue() {
            assertEquals(new EventDataStat(30, 40), new EventDataStat(30, 40));
        }
    }

    /**
     * Tests for {@link EventDataFullStat}, the four numbers C's {@code prt_stat}
     * ({@code [C] ui-display.c}) works from: the stat index it is passed, and
     * {@code stat_cur}, {@code stat_max} and {@code state.stat_use} read off the player.
     *
     * <p>Class FullStats coded on 261226, commented in full on 261226.
     *
     * @author Rowan Crowther
     */
    @Nested
    class FullStats {

        /**
         * Each component is read back by name. The record is built and unpacked by position
         * everywhere else, so two components swapped in its declaration would go unnoticed without
         * this. All four values differ, so any swap is visible.
         *
         * <p>Function aFullStatCarriesIndexCurrentMaxAndUseInOrder coded on 261226, commented in
         * full on 261226.
         */
        @Test
        void aFullStatCarriesIndexCurrentMaxAndUseInOrder() {
            EventDataFullStat stat = new EventDataFullStat(3, 11, 18, 14);

            assertEquals(3, stat.statIndex(), "first component is the index - C's STAT_DEX is 3");
            assertEquals(11, stat.current(), "second component is current - C's stat_cur");
            assertEquals(18, stat.max(), "third component is max - C's stat_max");
            assertEquals(14, stat.use(), "fourth component is use - C's state.stat_use");
        }
    }

    /**
     * Tests for {@link EventDataStrings}, sent under {@code EVENT_RACE_CLASS} and
     * {@code EVENT_PLAYERTITLE}. C sends both with no data: {@code prt_race}, {@code prt_class} and
     * {@code fmt_title} ({@code [C] ui-display.c}) read the shared {@code player} instead. The record
     * does not fix how many strings it holds, so these tests use whatever number suits them; what each
     * event carries is pinned in {@code PlayerRedrawStuffTest}.
     *
     * <p>Class Strings coded before 261227, commented in full on 261227.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Strings {

        /**
         * The pieces of text come back in the order given, unmodified.
         */
        @Test
        void stringsCarryTheirTextInOrder() {
            EventDataStrings strings = new EventDataStrings("Elf", "Ranger");

            assertArrayEquals(new String[]{"Elf", "Ranger"}, strings.strings());
        }

        /**
         * A caution this record's own Javadoc calls out: {@code String...} desugars to a
         * {@code String[]} component, and arrays do not override {@code equals()}, so two instances
         * built from equal-content arrays are unequal by identity rather than by value. A test or
         * comparison against this payload has to read {@link EventDataStrings#strings()} back and
         * compare with {@link org.junit.jupiter.api.Assertions#assertArrayEquals}, never with this
         * record's own {@code equals}.
         */
        @Test
        void equalContentArraysAreNotEqualInstances() {
            assertNotEquals(new EventDataStrings("Elf", "Ranger"), new EventDataStrings("Elf", "Ranger"),
                    "String... desugars to an array component, and arrays compare by identity");
        }

        /**
         * A single string is a valid payload — there is no minimum arity the constructor enforces.
         */
        @Test
        void aSingleStringIsAValidPayload() {
            assertArrayEquals(new String[]{"solo"}, new EventDataStrings("solo").strings());
        }

        /**
         * Empty text and {@code null} are both carried as given, each in its own position, so the
         * later strings do not move up.
         */
        @Test
        void emptyAndNullElementsKeepTheirPositions() {
            EventDataStrings strings = new EventDataStrings(null, "false", "false", "");

            assertArrayEquals(new String[]{null, "false", "false", ""}, strings.strings());
        }

        /**
         * No strings at all gives an empty array, not {@code null}.
         */
        @Test
        void noStringsGivesAnEmptyArray() {
            assertArrayEquals(new String[0], new EventDataStrings().strings());
        }

        /**
         * The array is held, not copied, as the record's Javadoc says.
         */
        @Test
        void theArrayIsNotCopied() {
            String[] text = {"Elf", "Ranger"};

            assertSame(text, new EventDataStrings(text).strings());
        }
    }

    /**
     * Tests for {@link EventDataColourString}, the equippy row. It has no C counterpart:
     * {@code prt_equippy} ({@code src/ui-display.c}) reads {@code player->body} as it draws, so these
     * pin what the record's own Javadoc promises about its array.
     *
     * <p>Class ColourStrings coded on 261225, commented in full on 261225.
     *
     * @author Rowan Crowther
     */
    @Nested
    class ColourStrings {

        /**
         * The record hands back the array it was given, not a copy. Keeping a sent row from changing
         * is the sender's job.
         *
         * <p>Function theRecordStoresTheArrayItIsGiven coded on 261225, commented in full on 261225.
         */
        @Test
        void theRecordStoresTheArrayItIsGiven() {
            AngbandDisplayCharacter[] row = {
                    new AngbandDisplayCharacter('|', ColourEnum.COLOUR_WHITE),
                    new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE)
            };

            assertSame(row, new EventDataColourString(row).string());
        }

        /**
         * An array component is compared by identity, so equal cells in different arrays make unequal
         * payloads, and a reader has to compare the contents.
         *
         * <p>Function equalCellsInDifferentArraysAreNotEqualPayloads coded on 261225, commented in
         * full on 261225.
         */
        @Test
        void equalCellsInDifferentArraysAreNotEqualPayloads() {
            AngbandDisplayCharacter[] row = {
                    new AngbandDisplayCharacter('|', ColourEnum.COLOUR_WHITE),
                    new AngbandDisplayCharacter(')', ColourEnum.COLOUR_UMBER)
            };
            EventDataColourString first = new EventDataColourString(row.clone());
            EventDataColourString second = new EventDataColourString(row.clone());

            assertNotEquals(first, second);
            assertArrayEquals(first.string(), second.string());
        }
    }

    /**
     * Tests for {@link EventDataMessage}.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Messages {

        /**
         * C's {@code event_signal_message} ({@code game-event.c}) stores the text pointer as given:
         * it does not trim, format or cut it. So blanks, a {@code %} and an empty string all
         * arrive unchanged.
         *
         * <p>Method aMessagePayloadLeavesItsTextAsGiven coded on 261227, commented in full on
         * 261227.
         */
        @Test
        void aMessagePayloadLeavesItsTextAsGiven() {
            assertEquals("  50% of %s \n", new EventDataMessage(MessageType.MSG_GENERIC, "  50% of %s \n").message());
            assertEquals("", new EventDataMessage(MessageType.MSG_GENERIC, "").message());
            assertEquals("x".repeat(2000),
                    new EventDataMessage(MessageType.MSG_GENERIC, "x".repeat(2000)).message());
        }

        @Test
        void aMessagePayloadCarriesItsTypeAndText() {
            EventDataMessage message = new EventDataMessage(MessageType.MSG_GENERIC, "You miss the orc.");

            assertEquals(MessageType.MSG_GENERIC, message.type());
            assertEquals("You miss the orc.", message.message());
        }

        /**
         * The type is what the display colours and sounds by, so the same words under two
         * categories are two different messages.
         */
        @Test
        void theSameTextUnderADifferentTypeIsADifferentMessage() {
            assertNotEquals(new EventDataMessage(MessageType.MSG_GENERIC, "same words"),
                    new EventDataMessage(MessageType.MSG_HIT, "same words"));
        }

        /**
         * C's {@code sound} ({@code message.c}) signals a category with a {@code NULL} text, and
         * {@code bell} does the same under {@code MSG_BELL}. No text is not empty text.
         */
        @Test
        void aPayloadMayCarryACategoryAlone() {
            EventDataMessage sound = new EventDataMessage(MessageType.MSG_BELL, null);

            assertEquals(MessageType.MSG_BELL, sound.type());
            assertNull(sound.message());
            assertNotEquals(new EventDataMessage(MessageType.MSG_BELL, ""), sound);
        }
    }

    /**
     * Tests for {@link EventDataBolt}, the widest of the payloads and the one most exposed to
     * argument-order mistakes.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Bolts {

        /**
         * The type and the two grids read back individually. Origin and current are both grids, so
         * swapping them compiles; C's {@code event_signal_bolt} takes {@code (oy, ox, y, x)},
         * origin before current, and a bolt drawn from the wrong end animates backwards.
         *
         * <p>Function aBoltCarriesItsTypeAndGridsInOrder coded on 261225, commented in full on
         * 261225.
         */
        @Test
        void aBoltCarriesItsTypeAndGridsInOrder() {
            EventDataBolt bolt = boltWith(false, false, false);

            assertEquals(ProjectionEnum.PROJ_FIRE, bolt.projectionType());
            assertEquals(new EventDataGrid(2, 5), bolt.origin());
            assertEquals(new EventDataGrid(7, 11), bolt.current());
        }

        /**
         * Each flag set on its own, in the order of C's {@code event_signal_bolt}: drawing, seen,
         * beam. Three booleans cannot all differ, so any single pattern survives one swap; one flag
         * at a time leaves no swap unseen.
         *
         * <p>Function eachBoltFlagIsReadBackFromItsOwnPosition coded on 261225, commented in full
         * on 261225.
         */
        @Test
        void eachBoltFlagIsReadBackFromItsOwnPosition() {
            assertFlags(true, false, false, boltWith(true, false, false));
            assertFlags(false, true, false, boltWith(false, true, false));
            assertFlags(false, false, true, boltWith(false, false, true));
        }

        /**
         * C passes {@code proj_type} as an {@code int}, so a bolt always has a type; a missing one
         * is a caller's bug. Only the type is null here, so no other check can cause the throw.
         *
         * <p>Function aNullProjectionTypeIsRefused coded on 261225, commented in full on 261225.
         */
        @Test
        void aNullProjectionTypeIsRefused() {
            assertThrows(IllegalArgumentException.class,
                    () -> new EventDataBolt(null, false, true, false,
                            new EventDataGrid(2, 5), new EventDataGrid(7, 11)));
        }

        /**
         * C passes {@code oy} and {@code ox} as {@code int}s, so the grid a step starts from cannot
         * be missing. Only the origin is null here.
         *
         * <p>Function aNullOriginIsRefused coded on 261225, commented in full on 261225.
         */
        @Test
        void aNullOriginIsRefused() {
            assertThrows(IllegalArgumentException.class,
                    () -> new EventDataBolt(ProjectionEnum.PROJ_FIRE, false, true, false,
                            null, new EventDataGrid(7, 11)));
        }

        /**
         * C passes {@code y} and {@code x} as {@code int}s, so the grid a step reaches cannot be
         * missing. Only the current grid is null here.
         *
         * <p>Function aNullCurrentGridIsRefused coded on 261225, commented in full on 261225.
         */
        @Test
        void aNullCurrentGridIsRefused() {
            assertThrows(IllegalArgumentException.class,
                    () -> new EventDataBolt(ProjectionEnum.PROJ_FIRE, false, true, false,
                            new EventDataGrid(2, 5), null));
        }

        /**
         * A fire bolt between two fixed grids, with the flags given.
         *
         * <p>Function boltWith coded on 261225, commented in full on 261225.
         */
        private EventDataBolt boltWith(boolean first, boolean second, boolean third) {
            return new EventDataBolt(ProjectionEnum.PROJ_FIRE, first, second, third,
                    new EventDataGrid(2, 5), new EventDataGrid(7, 11));
        }

        /**
         * Checks the three flags of a bolt by name.
         *
         * <p>Function assertFlags coded on 261225, commented in full on 261225.
         */
        private void assertFlags(boolean drawing, boolean seen, boolean beam, EventDataBolt bolt) {
            assertEquals(drawing, bolt.drawing(), "drawing is the first of the three flags");
            assertEquals(seen, bolt.seen(), "seen is the second of the three flags");
            assertEquals(beam, bolt.beam(), "beam is the third of the three flags");
        }
    }

    /**
     * Tests for {@link EventDataTunnel}, six components of which five are {@code int}.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Tunnels {

        /**
         * All five counts given distinct values, so any two being swapped shows up. Reading them
         * back by name is the only thing that pins the order of a run of same-typed components.
         */
        @Test
        void aTunnelCarriesItsCountsInOrder() {
            EventDataTunnel tunnel = new EventDataTunnel(40, 3, 31, 25, 0, false);

            assertEquals(40, tunnel.nStep());
            assertEquals(3, tunnel.nPierce());
            assertEquals(31, tunnel.nDug());
            assertEquals(25, tunnel.dStart());
            assertEquals(0, tunnel.dEnd());
            assertFalse(tunnel.early());
        }

        /**
         * The three ways C's {@code build_tunnel} ({@code gen-cave.c}) can end, each with counts it
         * could send. {@code dEnd} of zero means the tunneller arrived; {@code early} alone does not
         * say so, because it is false at the loop limit too.
         *
         * <p>The random stop comes on a step into an existing corridor, which is not dug: twelve
         * steps here are one blocked try, ten squares dug and that last step. The loop limit is
         * tested as {@code main_loop_count++ > 2000}, so the count sent is 2002.
         *
         * <p>Function theThreeWaysATunnelEndsAreDistinguishable coded before 261227, commented in full
         * on 261227, renamed and given the loop-limit case on 261227.
         */
        @Test
        void theThreeWaysATunnelEndsAreDistinguishable() {
            EventDataTunnel arrived = new EventDataTunnel(40, 3, 31, 25, 0, false);
            EventDataTunnel stoppedAtRandom = new EventDataTunnel(12, 0, 10, 25, 14, true);
            EventDataTunnel hitLoopLimit = new EventDataTunnel(2002, 1, 60, 25, 6, false);

            assertEquals(0, arrived.dEnd());
            assertFalse(arrived.early());

            assertNotEquals(0, stoppedAtRandom.dEnd());
            assertTrue(stoppedAtRandom.early());

            assertNotEquals(0, hitLoopLimit.dEnd());
            assertFalse(hitLoopLimit.early(), "giving up at the loop limit is not an early stop");
        }

        /**
         * C's {@code build_tunnel} ({@code gen-cave.c}) tests for the random stop on a corridor
         * step before the loop condition is tested again, so a step onto a goal that is itself a
         * corridor can send {@code early} true with a {@code dEnd} of zero. The payload must carry
         * both as given.
         *
         * <p>Function anEarlyStopOnTheGoalCarriesBoth coded before 261227, commented in full on
         * 261227.
         */
        @Test
        void anEarlyStopOnTheGoalCarriesBoth() {
            EventDataTunnel tunnel = new EventDataTunnel(14, 0, 12, 13, 0, true);

            assertEquals(0, tunnel.dEnd());
            assertTrue(tunnel.early());
        }
    }

    /**
     * Tests for {@link EventDataBirthPoints}, the port of C's {@code birthpoints} struct
     * ({@code game-event.h}).
     *
     * <p>{@code points} and {@code incPoints} are both {@code int[]}, the same argument-order risk
     * the class doc above calls out for two same-typed components in a row, so the tests pin the
     * order against {@code event_signal_birthpoints}'s parameter list ({@code game-event.c}), which
     * takes {@code points} before {@code inc_points}.
     *
     * <p>How the arrays are filled from the core's maps is {@code EventsHandler}'s job, and is
     * tested in {@code PlayerBirthDoCmdRefreshStatsTest}.
     *
     * <p>Class BirthPoints coded before 261225, rewritten for arrays on 261225, commented in full on
     * 261225.
     *
     * @author Rowan Crowther
     */
    @Nested
    class BirthPoints {

        /**
         * The points spent on a character with base stats 17, 10, 13, 16 and 11, added up from
         * {@code birth_stat_costs} ({@code player-birth.c}): 1 for each step from 10 to 16, and 2
         * for the step to 17.
         */
        private static final int[] SPENT = {8, 0, 3, 6, 1};

        /**
         * What the next point costs on those same stats, from the same table: 4 to reach 18, 2 to
         * reach 17, and 1 for the rest.
         */
        private static final int[] COST = {4, 1, 1, 2, 1};

        /**
         * What is left of the 20 birth points once {@link #SPENT}'s 18 are gone.
         */
        private static final int REMAINING = 2;

        /**
         * Every component read back by name, with two arrays that differ so a swap would show.
         */
        @Test
        void birthPointsCarriesItsArraysAndRemainingInOrder() {
            EventDataBirthPoints birthPoints = new EventDataBirthPoints(SPENT, COST, REMAINING);

            assertArrayEquals(new int[]{8, 0, 3, 6, 1}, birthPoints.points(), "first array is points already spent");
            assertArrayEquals(new int[]{4, 1, 1, 2, 1}, birthPoints.incPoints(), "second array is the cost of the next point");
            assertEquals(2, birthPoints.remaining());
        }

        /**
         * The transposition guard proper: a payload built with the two arrays the other way round
         * reports the costs as points spent and the points spent as costs.
         */
        @Test
        void swappingPointsAndIncPointsIsADifferentPayload() {
            EventDataBirthPoints swapped = new EventDataBirthPoints(COST, SPENT, REMAINING);

            assertArrayEquals(COST, swapped.points());
            assertArrayEquals(SPENT, swapped.incPoints());
            assertFalse(Arrays.equals(SPENT, swapped.points()), "the swap must be visible");
        }

        /**
         * C's struct fields are bare {@code const int *} pointers, and the record is as transparent:
         * it hands back the arrays it was given. The copy that keeps a sent payload from changing is
         * made before the record is built.
         */
        @Test
        void theRecordStoresTheArraysItIsGiven() {
            int[] spent = new int[5];
            int[] cost = new int[5];

            EventDataBirthPoints birthPoints = new EventDataBirthPoints(spent, cost, 20);

            assertSame(spent, birthPoints.points());
            assertSame(cost, birthPoints.incPoints());
        }

        /**
         * The port's record has no C counterpart for equality. An array component is compared by
         * identity, so equal numbers in different arrays make unequal payloads, and a reader has to
         * compare the contents.
         */
        @Test
        void equalNumbersInDifferentArraysAreNotEqualPayloads() {
            EventDataBirthPoints first = new EventDataBirthPoints(SPENT.clone(), COST.clone(), REMAINING);
            EventDataBirthPoints second = new EventDataBirthPoints(SPENT.clone(), COST.clone(), REMAINING);

            assertNotEquals(first, second);
            assertArrayEquals(first.points(), second.points());
            assertArrayEquals(first.incPoints(), second.incPoints());
        }

        /**
         * {@code reset_stats} ({@code player-birth.c}) seeds {@code points_left_local} with
         * {@code MAX_BIRTH_POINTS}, 20, before anything has been spent — the top of the range.
         */
        @Test
        void remainingAtTheFullBirthPointBudgetIsStoredUnchanged() {
            EventDataBirthPoints birthPoints = new EventDataBirthPoints(new int[5], new int[5], 20);

            assertEquals(20, birthPoints.remaining());
        }

        /**
         * {@code buy_stat} ({@code player-birth.c}) only deducts a cost that is
         * {@code <= *points_left_local}, so it can drive {@code remaining} down to exactly zero
         * but never below it — the bottom of the range, and a real reachable value rather than
         * a clamp the payload itself would need to enforce.
         */
        @Test
        void remainingAtZeroIsStoredUnchanged() {
            EventDataBirthPoints birthPoints = new EventDataBirthPoints(new int[5], new int[5], 0);

            assertEquals(0, birthPoints.remaining());
        }
    }

    /**
     * Tests for {@link EventDataExplosion}, the port of C's {@code explosion} struct
     * ({@code game-event.h}).
     *
     * <p>No two neighbouring components share a type, and the three per-grid lists hold three
     * different element types, so a swapped pair of arguments does not compile and needs no test.
     * What the tests pin instead is what the constructor refuses. C's {@code project()}
     * ({@code project.c}) always sends three real arrays with {@code num_grids} entries filled in
     * each, and a type and a centre passed by value, so anything less is a caller's bug.
     *
     * <p>Class Explosions coded before 261225, rewritten for the record and its new guards on 261225,
     * commented in full on 261226.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Explosions {

        private static final ProjectionEnum FIRE = ProjectionEnum.PROJ_FIRE;
        private static final EventDataGrid CENTRE = new EventDataGrid(5, 9);

        /**
         * Two-grid lists that are valid together, for the tests that spoil one argument at a time.
         */
        private static final List<Integer> DISTANCES = List.of(0, 1);
        private static final List<Boolean> SEEN = List.of(true, false);
        private static final List<EventDataGrid> GRIDS = List.of(CENTRE, new EventDataGrid(4, 9));

        /**
         * Asserts that the payload is refused and that the message names the component at fault.
         */
        private void assertRefused(String component, Executable construction) {
            IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, construction);

            assertTrue(thrown.getMessage().contains(component), thrown.getMessage());
        }

        /**
         * Every component read back by name. The grids are listed nearest first, the order C's
         * {@code project()} sorts them into, with the distance of each from the centre.
         */
        @Test
        void anExplosionCarriesEveryComponent() {
            List<Integer> distances = List.of(0, 1, 1, 2);
            List<Boolean> seen = List.of(true, false, true, false);
            List<EventDataGrid> grids = List.of(CENTRE, new EventDataGrid(4, 9),
                    new EventDataGrid(5, 10), new EventDataGrid(7, 9));

            EventDataExplosion explosion = new EventDataExplosion(FIRE, 4, distances, true, seen, grids, CENTRE);

            assertEquals(ProjectionEnum.PROJ_FIRE, explosion.projType());
            assertEquals(4, explosion.numGrids());
            assertEquals(List.of(0, 1, 1, 2), explosion.distanceToGrid());
            assertTrue(explosion.drawing());
            assertEquals(List.of(true, false, true, false), explosion.playerSeesGrid());
            assertEquals(grids, explosion.blastGrid());
            assertEquals(new EventDataGrid(5, 9), explosion.centre());
        }

        /**
         * C's {@code event_signal_blast} ({@code game-event.c}) stores the three pointers it is given
         * and copies nothing, and the record does the same with its lists. The lists here are empty
         * and {@code numGrids} is 0, the smallest payload the size check lets through.
         */
        @Test
        void theRecordStoresTheListsItIsGiven() {
            ArrayList<Integer> distances = new ArrayList<>();
            ArrayList<Boolean> seen = new ArrayList<>();
            ArrayList<EventDataGrid> grids = new ArrayList<>();

            EventDataExplosion explosion = new EventDataExplosion(FIRE, 0, distances, false, seen, grids, CENTRE);

            assertSame(distances, explosion.distanceToGrid());
            assertSame(seen, explosion.playerSeesGrid());
            assertSame(grids, explosion.blastGrid());
        }

        /**
         * C passes {@code proj_type} as an {@code int}, which cannot be missing.
         */
        @Test
        void aNullProjectionTypeIsRejectedByName() {
            assertRefused("projType", () -> new EventDataExplosion(null, 2, DISTANCES, true, SEEN, GRIDS, CENTRE));
        }

        /**
         * C passes {@code centre} as a {@code struct loc} by value, which cannot be missing. Storing
         * (0, 0) in its place would draw the blast in the top-left corner and hide the bug.
         */
        @Test
        void aNullCentreIsRejectedByName() {
            assertRefused("centre", () -> new EventDataExplosion(FIRE, 2, DISTANCES, true, SEEN, GRIDS, null));
        }

        /**
         * C's three arrays always exist, so each list is refused when it is {@code null}.
         */
        @Test
        void aNullListIsRejectedByName() {
            assertAll(
                    () -> assertRefused("distanceToGrid",
                            () -> new EventDataExplosion(FIRE, 2, null, true, SEEN, GRIDS, CENTRE)),
                    () -> assertRefused("playerSeesGrid",
                            () -> new EventDataExplosion(FIRE, 2, DISTANCES, true, null, GRIDS, CENTRE)),
                    () -> assertRefused("blastGrid",
                            () -> new EventDataExplosion(FIRE, 2, DISTANCES, true, SEEN, null, CENTRE)));
        }

        /**
         * C's arrays hold plain {@code int}, {@code bool} and {@code struct loc} values, none of which
         * can be missing. The {@code null} is the second of two entries, so the sizes are right and
         * only the element check can refuse it.
         */
        @Test
        void aNullElementIsRejectedByTheNameOfItsList() {
            assertAll(
                    () -> assertRefused("distanceToGrid", () -> new EventDataExplosion(FIRE, 2,
                            Arrays.asList(0, null), true, SEEN, GRIDS, CENTRE)),
                    () -> assertRefused("playerSeesGrid", () -> new EventDataExplosion(FIRE, 2,
                            DISTANCES, true, Arrays.asList(true, null), GRIDS, CENTRE)),
                    () -> assertRefused("blastGrid", () -> new EventDataExplosion(FIRE, 2,
                            DISTANCES, true, SEEN, Arrays.asList(CENTRE, null), CENTRE)));
        }

        /**
         * C's {@code num_grids} counts the filled entries of all three arrays at once, and
         * {@code display_explosion} ({@code ui-display.c}) loops up to it. Each list is made one too
         * long on its own, so dropping any one of the three comparisons fails here, and the last case
         * makes the count itself too big.
         */
        @Test
        void aListWhoseSizeIsNotNumGridsIsRejected() {
            assertAll(
                    () -> assertRefused("2 long", () -> new EventDataExplosion(FIRE, 2,
                            List.of(0, 1, 1), true, SEEN, GRIDS, CENTRE)),
                    () -> assertRefused("2 long", () -> new EventDataExplosion(FIRE, 2,
                            DISTANCES, true, List.of(true, false, true), GRIDS, CENTRE)),
                    () -> assertRefused("2 long", () -> new EventDataExplosion(FIRE, 2,
                            DISTANCES, true, SEEN, List.of(CENTRE, CENTRE, CENTRE), CENTRE)),
                    () -> assertRefused("3 long", () -> new EventDataExplosion(FIRE, 3,
                            DISTANCES, true, SEEN, GRIDS, CENTRE)));
        }

        /**
         * {@code display_explosion} ({@code ui-display.c}) indexes all three arrays up to
         * {@code num_grids}, so a list that is too short would be read past its end. Each list is
         * made one entry short on its own.
         */
        @Test
        void aListShorterThanNumGridsIsRejected() {
            assertAll(
                    () -> assertRefused("2 long", () -> new EventDataExplosion(FIRE, 2,
                            List.of(0), true, SEEN, GRIDS, CENTRE)),
                    () -> assertRefused("2 long", () -> new EventDataExplosion(FIRE, 2,
                            DISTANCES, true, List.of(true), GRIDS, CENTRE)),
                    () -> assertRefused("2 long", () -> new EventDataExplosion(FIRE, 2,
                            DISTANCES, true, SEEN, List.of(CENTRE), CENTRE)));
        }

        /**
         * C's {@code project()} ({@code project.c}) sets {@code drawing} to false and never changes
         * it, so false is the value the game sends. It is stored as given.
         */
        @Test
        void aFalseDrawingFlagIsKept() {
            EventDataExplosion explosion = new EventDataExplosion(FIRE, 2, DISTANCES, false, SEEN, GRIDS, CENTRE);

            assertFalse(explosion.drawing());
        }

        /**
         * (0, 0) is a real grid on the map, not a stand-in for a missing one, so it is accepted both
         * in the list and as the centre.
         */
        @Test
        void theOriginIsAnAcceptedGridAndCentre() {
            EventDataGrid origin = new EventDataGrid(0, 0);

            EventDataExplosion explosion = new EventDataExplosion(FIRE, 2, DISTANCES, true, SEEN,
                    List.of(origin, new EventDataGrid(1, 0)), origin);

            assertEquals(new EventDataGrid(0, 0), explosion.blastGrid().get(0));
            assertEquals(new EventDataGrid(0, 0), explosion.centre());
        }
    }

    /**
     * Tests for {@link EventDataInt}, the single number the redraw sends where C's draw functions
     * read the {@code player} global.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Ints {

        /**
         * Zero is a value in its own right: C's {@code fmt_depth} ({@code [C] ui-display.c})
         * reads depth 0 as the town.
         *
         * <p>Function zeroIsKept coded on 261226, commented in full on 261226.
         */
        @Test
        void zeroIsKept() {
            assertEquals(0, new EventDataInt(0).value());
        }
    }

    /**
     * Tests for {@link EventDataLong}, the lone number under {@code EVENT_GOLD} and
     * {@code EVENT_EXPERIENCE}.
     *
     * <p>Class Longs coded on 261226, commented in full on 261226.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Longs {

        /**
         * C holds {@code au} as {@code int32_t} ({@code [C] player.h}), so both ends of that range
         * arrive unchanged, and so does {@code PY_MAX_EXP}, the most experience a player can have.
         *
         * <p>Function carriesTheWholeOfCsRange coded on 261226, commented in full on 261226.
         */
        @Test
        void carriesTheWholeOfCsRange() {
            assertEquals(2_147_483_647L, new EventDataLong(Integer.MAX_VALUE).value());
            assertEquals(-2_147_483_648L, new EventDataLong(Integer.MIN_VALUE).value());
            assertEquals(99_999_999L, new EventDataLong(99_999_999L).value());
            assertEquals(0L, new EventDataLong(0L).value());
        }

        /**
         * C's {@code prt_exp} ({@code [C] ui-display.c}) formats its {@code xp} as a signed
         * {@code long} with no floor, so a negative figure is carried as it is.
         *
         * <p>Function aNegativeFigureIsNotClamped coded on 261226, commented in full on 261226.
         */
        @Test
        void aNegativeFigureIsNotClamped() {
            assertEquals(-1L, new EventDataLong(-1L).value());
        }
    }

    /**
     * Tests for {@link EventDataLongStat}, the (current, maximum) experience pair under
     * {@code EVENT_EXPERIENCE} — the {@code player->exp} and {@code player->max_exp} that C's
     * {@code prt_exp} ({@code [C] ui-display.c}) compares.
     *
     * <p>Class LongStats coded on 261226, commented in full on 261226.
     *
     * @author Rowan Crowther
     */
    @Nested
    class LongStats {

        /**
         * Current first, other second. The pair is a drained one, 300 against a maximum of 350, so
         * swapping the two components would turn C's {@code exp >= max_exp} from false to true and
         * draw a drained row as a full one.
         *
         * <p>Function aLongStatCarriesCurrentThenOther coded on 261226, commented in full on 261226.
         */
        @Test
        void aLongStatCarriesCurrentThenOther() {
            EventDataLongStat drained = new EventDataLongStat(300L, 350L);

            assertEquals(300L, drained.current(), "first component is current - C's player->exp");
            assertEquals(350L, drained.other(), "second component is other - C's player->max_exp");
        }

        /**
         * The boundary of {@code prt_exp}'s {@code exp >= max_exp}: a character who has never been
         * drained has the two equal, and both must arrive equal for the row to be drawn full.
         *
         * <p>Function anUndrainedPairArrivesEqual coded on 261226, commented in full on 261226.
         */
        @Test
        void anUndrainedPairArrivesEqual() {
            EventDataLongStat undrained = new EventDataLongStat(350L, 350L);

            assertEquals(350L, undrained.current());
            assertEquals(undrained.current(), undrained.other());
        }

        /**
         * C holds {@code exp} and {@code max_exp} as {@code int32_t} ({@code [C] player.h}), so both
         * ends of that range arrive unchanged in either component.
         *
         * <p>Function bothComponentsCarryTheWholeOfCsRange coded on 261226, commented in full on
         * 261226.
         */
        @Test
        void bothComponentsCarryTheWholeOfCsRange() {
            EventDataLongStat lowThenHigh = new EventDataLongStat(Integer.MIN_VALUE, Integer.MAX_VALUE);
            EventDataLongStat highThenLow = new EventDataLongStat(Integer.MAX_VALUE, Integer.MIN_VALUE);

            assertEquals(-2_147_483_648L, lowThenHigh.current());
            assertEquals(2_147_483_647L, lowThenHigh.other());
            assertEquals(2_147_483_647L, highThenLow.current());
            assertEquals(-2_147_483_648L, highThenLow.other());
        }
    }

    /**
     * Tests for {@link EventDataMonsterInfo}, which carries what C's {@code monster_health_attr}
     * and {@code prt_health_aux} ({@code [C] ui-display.c}) read off the tracked monster and the
     * player.
     *
     * <p>Class MonsterInfos coded on 261227, commented in full on 261227.
     */
    @Nested
    class MonsterInfos {

        /**
         * Ten adjacent {@code boolean}s are the transposition risk, so exactly one is raised at a
         * time and must come back from its own accessor only. The order after the two monster
         * tests is C's: fear, disenchantment, command, confusion, stun, sleep, hold, then the
         * player's hallucination.
         *
         * <p>Function eachBooleanIsReadFromItsOwnComponent coded on 261227, commented in full on
         * 261227.
         */
        @Test
        void eachBooleanIsReadFromItsOwnComponent() {
            for (int raised = 0; raised < 10; raised++) {
                boolean[] b = new boolean[10];
                b[raised] = true;
                EventDataMonsterInfo info = new EventDataMonsterInfo(7, 20,
                        b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7], b[8], b[9]);

                boolean[] read = {info.monsterExists(), info.monsterVisible(), info.feared(),
                        info.disen(), info.command(), info.conf(), info.stunned(), info.slept(),
                        info.held(), info.playerTmdImage()};
                assertArrayEquals(b, read, "component " + raised);
            }
        }

        /**
         * C tests {@code mon->hp < 0} at draw time, so a negative value must arrive unclamped, and
         * current and maximum must not swap. Both are {@code int16_t} in C's
         * {@code struct monster}.
         *
         * <p>Function hitPointsArriveRaw coded on 261227, commented in full on 261227.
         */
        @Test
        void hitPointsArriveRaw() {
            for (int hp : new int[]{Short.MIN_VALUE, -1, 0, 1, Short.MAX_VALUE}) {
                EventDataMonsterInfo info = new EventDataMonsterInfo(hp, 20, true, true,
                        false, false, false, false, false, false, false, false);

                assertEquals(hp, info.monHP());
                assertEquals(20, info.monMaxHP());
            }
        }
    }

    /**
     * Tests for {@link EventDataPlayerSpeed}, the speed and the display option C's
     * {@code prt_speed_aux} ({@code [C] ui-display.c}) reads off the player.
     *
     * <p>Class PlayerSpeeds coded on 261227, commented in full on 261227.
     */
    @Nested
    class PlayerSpeeds {

        /**
         * The speed is C's raw {@code player->state.speed}, not the offset from 110 that C works
         * out while drawing, so both ends of {@code extract_energy[200]} and the values either side
         * of normal must arrive unchanged, whichever way the option is set.
         *
         * <p>Function speedArrivesRawBesideTheOption coded on 261227, commented in full on 261227.
         */
        @Test
        void speedArrivesRawBesideTheOption() {
            for (int speed : new int[]{0, 109, 110, 111, 199}) {
                for (boolean effective : new boolean[]{false, true}) {
                    EventDataPlayerSpeed payload = new EventDataPlayerSpeed(speed, effective);

                    assertEquals(speed, payload.speed());
                    assertEquals(effective, payload.optEffectiveSpeed(), "speed " + speed);
                }
            }
        }
    }
}
