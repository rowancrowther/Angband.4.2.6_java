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
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.middle.cave.Loc;
import uk.co.jackoftradesltd.middle.enums.MessageType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
     * Every payload shape is a {@link GameEventData}, which is what lets the bus carry them all
     * through one dispatch signature.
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
        assertInstanceOf(GameEventData.class, new EventDataExplosion(1, 0, new ArrayList<>(), false,
                new ArrayList<>(), new ArrayList<>(), Loc.zero));
        assertInstanceOf(GameEventData.class, new EventDataStat(1, 2));
        assertInstanceOf(GameEventData.class, new EventDataStrings("a", "b"));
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

        @Test
        void aBooleanPayloadCarriesItsFlag() {
            assertTrue(new EventDataBoolean(true).value());
            assertFalse(new EventDataBoolean(false).value());
        }
    }

    /**
     * Tests for {@link EventDataStat}, reused for {@code EVENT_HP} ({@code chp}/{@code mhp}),
     * {@code EVENT_MANA} ({@code csp}/{@code msp}) and {@code EVENT_PLAYERLEVEL} ({@code lev}/
     * {@code max_lev}) — three C globals read directly by {@code prt_hp}, {@code prt_sp} and
     * {@code prt_level} ({@code src/ui-display.c:207,314,332}), no struct behind any of them.
     *
     * @author Rowan Crowther
     */
    @Nested
    class StatPairs {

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
         * {@code ui-display.c:213}) — the record stores the equal pair verbatim; the colour choice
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
         * {@code current} at zero is a reachable value — a player at 0 HP is dead, not clamped to
         * a minimum by this payload — so it must round-trip like any other value.
         */
        @Test
        void currentAtZeroIsStoredUnchanged() {
            assertEquals(0, new EventDataStat(0, 40).current());
        }

        @Test
        void statPairsAreComparedByValue() {
            assertEquals(new EventDataStat(30, 40), new EventDataStat(30, 40));
        }
    }

    /**
     * Tests for {@link EventDataStrings}, reused for {@code EVENT_RACE_CLASS} ({@code race->name}/
     * {@code class->name}) — a C global pair read directly by {@code prt_race}/{@code prt_class}
     * ({@code src/ui-display.c:571,595}), no struct behind either of them.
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
         * The documented success test: {@code dEnd} of zero means the tunneller arrived. Nothing
         * enforces that reading, so this pins the two cases the Javadoc describes.
         */
        @Test
        void aTunnelThatStoppedShortIsDistinguishableFromOneThatArrived() {
            EventDataTunnel arrived = new EventDataTunnel(40, 3, 31, 25, 0, false);
            EventDataTunnel gaveUp = new EventDataTunnel(12, 0, 12, 25, 14, true);

            assertEquals(0, arrived.dEnd());
            assertNotEquals(0, gaveUp.dEnd());
            assertTrue(gaveUp.early());
            assertNotEquals(arrived, gaveUp);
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
     * ({@code game-event.h:141-150}).
     *
     * <p>{@code projType} and {@code numGrids} are both {@code int} and adjacent in the
     * constructor, the same argument-order risk the class doc above calls out, so
     * {@link #swappingProjTypeAndNumGridsIsADifferentPayload} pins the order against
     * {@code event_signal_blast}'s parameter list ({@code game-event.c:206-213}), which
     * takes {@code proj_type} before {@code num_grids}. The three per-grid lists are
     * different generic types ({@code ArrayList<Integer>}, {@code ArrayList<Boolean>},
     * {@code ArrayList<Loc>}), so a swap between any pair of them would not compile —
     * that risk does not need a runtime guard.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Explosions {

        /**
         * Every component read back by name, with the parallel lists holding values no
         * uniform pattern would survive a shuffle of.
         */
        @Test
        void anExplosionCarriesEveryComponentInOrder() {
            ArrayList<Integer> distances = new ArrayList<>(List.of(0, 1, 1, 2));
            ArrayList<Boolean> seen = new ArrayList<>(List.of(true, false, true, false));
            ArrayList<Loc> grids = new ArrayList<>(List.of(
                    Loc.row(5).col(5), Loc.row(4).col(5), Loc.row(5).col(6), Loc.row(6).col(5)));
            Loc centre = Loc.row(5).col(5);

            EventDataExplosion explosion = new EventDataExplosion(3, 4, distances, true, seen, grids, centre);

            assertEquals(3, explosion.getProjType(), "first int is the projection type");
            assertEquals(4, explosion.getNumGrids(), "second int is the grid count");
            assertEquals(distances, explosion.getDistanceToGrid());
            assertTrue(explosion.isDrawing());
            assertEquals(seen, explosion.getPlayerSeesGrid());
            assertEquals(grids, explosion.getBlastGrid());
            assertEquals(centre, explosion.getCentre());
        }

        /**
         * The transposition guard proper: the same two ints the other way round must not
         * read back the same values.
         */
        @Test
        void swappingProjTypeAndNumGridsIsADifferentPayload() {
            EventDataExplosion explosion = new EventDataExplosion(3, 9, new ArrayList<>(), false,
                    new ArrayList<>(), new ArrayList<>(), Loc.zero);

            assertEquals(3, explosion.getProjType());
            assertNotEquals(9, explosion.getProjType());
            assertEquals(9, explosion.getNumGrids());
        }

        /**
         * C's struct fields for the three per-grid arrays are bare pointers into the
         * caller's own arrays — {@code event_signal_blast} never copies. The port's
         * getters must be just as transparent: the very list instances handed to the
         * constructor, not defensive copies of them.
         */
        @Test
        void gettersReturnTheSameListInstancesGivenToTheConstructor() {
            ArrayList<Integer> distances = new ArrayList<>();
            ArrayList<Boolean> seen = new ArrayList<>();
            ArrayList<Loc> grids = new ArrayList<>();

            EventDataExplosion explosion = new EventDataExplosion(1, 0, distances, false, seen, grids, Loc.zero);

            assertSame(distances, explosion.getDistanceToGrid());
            assertSame(seen, explosion.getPlayerSeesGrid());
            assertSame(grids, explosion.getBlastGrid());
        }

        /**
         * {@code project.c:761-766}: when no grid has been recorded yet, the explosion
         * centre itself is stored first, as {@code blast_grid[0]} at
         * {@code distance_to_grid[0] == 0} — the one-grid case, and the real starting
         * state every wider blast grows from.
         */
        @Test
        void theCentreGridIsStoredAtDistanceZero() {
            ArrayList<Integer> distances = new ArrayList<>(List.of(0));
            ArrayList<Loc> grids = new ArrayList<>(List.of(Loc.row(10).col(10)));

            EventDataExplosion explosion = new EventDataExplosion(1, 1, distances, true,
                    new ArrayList<>(List.of(true)), grids, Loc.row(10).col(10));

            assertEquals(1, explosion.getNumGrids());
            assertEquals(0, explosion.getDistanceToGrid().get(0));
            assertEquals(explosion.getCentre(), explosion.getBlastGrid().get(0));
        }

        /**
         * Builds an explosion with the given blast list and centre and valid everything else.
         */
        private EventDataExplosion explosionWith(ArrayList<Loc> grids, Loc centre) {
            return new EventDataExplosion(1, 1, new ArrayList<>(List.of(0)), true,
                    new ArrayList<>(List.of(true)), grids, centre);
        }

        /**
         * C fills {@code blast_grid} with {@code num_grids} real grids, and (0, 0) is a real grid on
         * the map, so a missing list is a caller bug and is rejected rather than replaced.
         */
        @Test
        void aNullBlastGridListIsRejectedByName() {
            IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                    () -> explosionWith(null, Loc.row(3).col(4)));

            assertTrue(thrown.getMessage().contains("blastGrid"), thrown.getMessage());
            assertFalse(thrown.getMessage().contains("centre"), thrown.getMessage());
        }

        /**
         * C passes {@code centre} as a {@code struct loc} by value, which cannot be null; storing
         * {@link Loc#zero} would draw the blast in the top-left corner and hide the bug.
         */
        @Test
        void aNullCentreIsRejectedByName() {
            IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                    () -> explosionWith(new ArrayList<>(List.of(Loc.row(3).col(4))), null));

            assertTrue(thrown.getMessage().contains("centre"), thrown.getMessage());
            assertFalse(thrown.getMessage().contains("blastGrid"), thrown.getMessage());
        }

        /**
         * A null element is rejected, and the message gives the index of the first null so the
         * producer can find it. The list has two nulls, to show it is the first that is reported.
         */
        @Test
        void aNullBlastGridElementIsRejectedWithItsIndex() {
            ArrayList<Loc> grids = new ArrayList<>(Arrays.asList(
                    Loc.row(1).col(1), null, Loc.row(2).col(2), null));

            IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                    () -> explosionWith(grids, Loc.row(1).col(1)));

            assertTrue(thrown.getMessage().contains("blastGrid"), thrown.getMessage());
            assertTrue(thrown.getMessage().contains("value: 1 "), thrown.getMessage());
        }

        /**
         * The origin is a real grid, not a stand-in for a missing one: a list that holds
         * {@link Loc#zero} deliberately, and a centre at the origin, are accepted and kept as given.
         */
        @Test
        void theOriginIsAnAcceptedGridAndCentre() {
            ArrayList<Loc> grids = new ArrayList<>(List.of(Loc.zero, Loc.row(1).col(1)));

            EventDataExplosion explosion = explosionWith(grids, Loc.zero);

            assertSame(grids, explosion.getBlastGrid());
            assertSame(Loc.zero, explosion.getCentre());
        }
    }
}