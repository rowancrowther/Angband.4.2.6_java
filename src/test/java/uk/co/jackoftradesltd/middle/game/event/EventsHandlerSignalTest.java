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

package uk.co.jackoftradesltd.middle.game.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.messages.data.*;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.middle.cave.Loc;
import uk.co.jackoftradesltd.middle.objects.ItemObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the {@code eventSignal*} family on {@link EventsHandler} — the port of C's
 * {@code event_signal_*} functions ({@code src/game-event.c}). Each takes the caller's loose
 * arguments, wraps them in the matching {@link GameEventData} shape and dispatches.
 *
 * <p>Wrapping is the whole job, so the only thing that can go wrong is <b>wrapping them in the
 * wrong order</b> — and every one of these signatures has a run of same-typed parameters that
 * makes that a silent mistake. The tests therefore drive each signal with values chosen so no
 * permutation reproduces them, and assert the constructed payload as a whole.
 *
 * <p>The bus itself is replaced by a capture, so what is under test is the wrapping alone rather
 * than the wrapping plus the dispatch. {@link EventsHandler} is an interface whose signal methods
 * are all {@code default}, so implementing the four abstract members is enough to exercise them.
 *
 * @author Rowan Crowther
 */
class EventsHandlerSignalTest {

    private CapturingHandler handler;

    @BeforeEach
    void setUp() {
        handler = new CapturingHandler();
    }

    /**
     * The payload-free signal sends a null payload, which the bus is required to deliver as-is.
     * This is the shape most of the 65 event types travel in.
     */
    @Test
    void aBareSignalCarriesTheEventTypeAndNoPayload() {
        handler.eventSignal(GameEventType.EVENT_ENTER_INIT);

        assertEquals(GameEventType.EVENT_ENTER_INIT, handler.lastType);
        assertNull(handler.lastData);
    }

    @Test
    void aFlagSignalWrapsItsBoolean() {
        handler.eventSignalFlag(GameEventType.EVENT_GEN_LEVEL_END, true);

        assertEquals(GameEventType.EVENT_GEN_LEVEL_END, handler.lastType);
        assertEquals(new EventDataBoolean(true), handler.lastData);
    }

    /**
     * C's {@code event_signal_flag} copies the {@code bool} into {@code data.flag} untouched, so
     * a "no" has to arrive as a payload holding false — not as a bare signal. This is the case
     * {@code EVENT_ENTER_BIRTH} sends when quickstart is not allowed.
     *
     * <p>Function aFalseFlagSignalStillCarriesAPayload coded on 261225, commented in full on
     * 261225.
     */
    @Test
    void aFalseFlagSignalStillCarriesAPayload() {
        handler.eventSignalFlag(GameEventType.EVENT_ENTER_BIRTH, false);

        assertEquals(GameEventType.EVENT_ENTER_BIRTH, handler.lastType);
        EventDataBoolean flag = assertInstanceOf(EventDataBoolean.class, handler.lastData);
        assertFalse(flag.value());
    }

    @Test
    void aStringSignalWrapsItsText() {
        handler.eventSignalString(GameEventType.EVENT_INITSTATUS, "Initializing arrays...");

        assertEquals(new EventDataString("Initializing arrays..."), handler.lastData);
    }

    /**
     * The strings signal wraps its varargs straight through, in the order given.
     *
     * <p>{@link EventDataStrings}'s generated {@code equals()} compares its {@code String[]}
     * component by identity, not content (see that record's own Javadoc), so this reads
     * {@link EventDataStrings#strings()} back and checks it with
     * {@link org.junit.jupiter.api.Assertions#assertArrayEquals} rather than comparing the payload
     * as a whole with {@code assertEquals}.
     */
    @Test
    void aStringsSignalWrapsItsTextInOrder() {
        handler.eventSignalStrings(GameEventType.EVENT_RACE_CLASS, "Elf", "Ranger");

        assertEquals(GameEventType.EVENT_RACE_CLASS, handler.lastType);
        EventDataStrings strings = assertInstanceOf(EventDataStrings.class, handler.lastData);
        assertArrayEquals(new String[]{"Elf", "Ranger"}, strings.strings());
    }

    @Test
    void aMessageSignalWrapsItsTypeAndText() {
        handler.eventSignalMessage(GameEventType.EVENT_MESSAGE, MessageType.MSG_HIT, "You hit the orc.");

        assertEquals(new EventDataMessage(MessageType.MSG_HIT, "You hit the orc."), handler.lastData);
    }

    /**
     * The coordinate signal takes {@code (x, y)} — C's parameter order in
     * {@code event_signal_point(game_event_type type, int x, int y)} — while
     * {@link EventDataGrid} is declared row-first. So the wrapping has to <em>cross</em> the pair,
     * and this is the assertion that says so.
     *
     * <p>Driven with distinct values on purpose: {@code (17, 3)} and {@code (3, 17)} are different
     * grids, so a straight-through wrapping cannot pass this by accident.
     */
    @Test
    void aPointSignalCrossesFromXyToRowColumn() {
        handler.eventSignalPoint(GameEventType.EVENT_MAP, 17, 3);

        assertEquals(new EventDataGrid(3, 17), handler.lastData,
                "x=17,y=3 must become row=3,col=17 - EventDataGrid is row-first, "
                        + "event_signal_point takes x first");
    }

    /**
     * C's {@code event_signal_point} copies both coordinates unchecked, so the whole-map value
     * (-1, -1) and a half of it such as x=-1, y=0 reach the receiver as given.
     */
    @Test
    void aPointSignalCarriesMinusOneUnchanged() {
        handler.eventSignalPoint(GameEventType.EVENT_MAP, -1, -1);
        assertEquals(new EventDataGrid(-1, -1), handler.lastData);

        handler.eventSignalPoint(GameEventType.EVENT_MAP, -1, 0);
        assertEquals(new EventDataGrid(0, -1), handler.lastData);

        handler.eventSignalPoint(GameEventType.EVENT_MAP, 0, -1);
        assertEquals(new EventDataGrid(-1, 0), handler.lastData);
    }

    /**
     * The {@link Loc} overload has to agree with the loose-coordinate one: the same square
     * expressed either way must produce the same payload. This is the cheapest guard against the
     * two overloads drifting apart, and it needs no reference to C at all.
     */
    @Test
    void bothPointOverloadsAgreeOnTheSameSquare() {
        handler.eventSignalPoint(GameEventType.EVENT_MAP, 17, 3);
        GameEventData fromCoordinates = handler.lastData;

        handler.eventSignalPoint(GameEventType.EVENT_MAP, Loc.row(3).col(17));
        GameEventData fromLoc = handler.lastData;

        assertEquals(fromLoc, fromCoordinates,
                "signalling the same square as (x, y) and as a Loc must build the same payload");
    }

    /**
     * C passes the point by value, so it cannot be null there, and (0, 0) is a real grid that a
     * receiver would act on. A {@code null} {@link Loc} is therefore rejected rather than
     * replaced with {@link Loc#zero}, and nothing is dispatched.
     */
    @Test
    void aNullPointIsRejectedAndNothingIsDispatched() {
        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> handler.eventSignalPoint(GameEventType.EVENT_MAP, (Loc) null));

        assertTrue(thrown.getMessage().contains("point"), thrown.getMessage());
        assertNull(handler.lastType, "a rejected point must not reach the bus");
        assertNull(handler.lastData);
    }

    /**
     * The payload constructor rejects a null blast list, centre or element, and the signal
     * method builds the payload before it dispatches, so the throw leaves the bus untouched.
     * Each of the three nulls is driven through the signal to say so.
     */
    @Test
    void aBlastSignalWithANullGridOrCentreIsRejectedAndNothingIsDispatched() {
        ArrayList<EventDataGrid> withNullElement = new ArrayList<>(Arrays.asList(new EventDataGrid(1, 2), null));
        ArrayList<EventDataGrid> grids = new ArrayList<>(List.of(new EventDataGrid(1, 2)));

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> blast(null, new EventDataGrid(1, 2))),
                () -> assertThrows(IllegalArgumentException.class, () -> blast(grids, null)),
                () -> assertThrows(IllegalArgumentException.class, () -> blast(withNullElement, new EventDataGrid(1, 2))));

        assertNull(handler.lastType, "a rejected explosion must not reach the bus");
        assertNull(handler.lastData);
    }

    /**
     * A valid blast arrives as one payload under the given type, each of C's
     * {@code event_signal_blast} ({@code game-event.c}) arguments in its own field. C's
     * {@code project()} ({@code project.c}) always sends {@code drawing} false, and the grids
     * nearest first; the order given is the order received.
     *
     * <p>Function aBlastSignalCarriesEveryArgumentToItsField coded on 261225, commented in full on
     * 261225.
     */
    @Test
    void aBlastSignalCarriesEveryArgumentToItsField() {
        ArrayList<Integer> distances = new ArrayList<>(List.of(0, 1));
        ArrayList<Boolean> seen = new ArrayList<>(List.of(false, true));
        ArrayList<EventDataGrid> grids = new ArrayList<>(List.of(new EventDataGrid(3, 7), new EventDataGrid(2, 7)));

        handler.eventSignalBlast(GameEventType.EVENT_EXPLOSION, ProjectionEnum.PROJ_FIRE, 2,
                distances, false, seen, grids, new EventDataGrid(3, 7));

        assertEquals(GameEventType.EVENT_EXPLOSION, handler.lastType);
        assertEquals(new EventDataExplosion(ProjectionEnum.PROJ_FIRE, 2, List.of(0, 1), false,
                List.of(false, true), List.of(new EventDataGrid(3, 7), new EventDataGrid(2, 7)),
                new EventDataGrid(3, 7)), handler.lastData);
    }

    private void blast(ArrayList<EventDataGrid> blastGrid, EventDataGrid centre) {
        handler.eventSignalBlast(GameEventType.EVENT_EXPLOSION, ProjectionEnum.PROJ_FIRE, 1,
                new ArrayList<>(List.of(0)), true, new ArrayList<>(List.of(true)), blastGrid, centre);
    }

    /**
     * The stat signal wraps its two numbers straight through, {@code main} into
     * {@link EventDataStat#current()} and {@code other} into {@link EventDataStat#other()} - there
     * is no C {@code event_signal_*} counterpart to cross against, since C's handlers for these
     * events read the pair off the shared {@code player} global instead of receiving it. Driven
     * with distinct values so a swap of the two parameters cannot pass unnoticed.
     */
    @Test
    void aStatSignalWrapsCurrentAndOtherInOrder() {
        handler.eventSignalStat(GameEventType.EVENT_HP, 17, 30);

        assertEquals(new EventDataStat(17, 30), handler.lastData);
    }

    /**
     * The full-stat signal wraps its four numbers straight through, {@code index} into
     * {@link EventDataFullStat#statIndex()}, {@code main} into {@link EventDataFullStat#current()},
     * {@code other} into {@link EventDataFullStat#max()} and {@code use} into
     * {@link EventDataFullStat#use()} - there is no C {@code event_signal_*} counterpart to cross
     * against, for the same reason {@link #aStatSignalWrapsCurrentAndOtherInOrder()} has none: C's
     * {@code prt_stat} ({@code [C] ui-display.c}) reads the four values off the shared
     * {@code player} global instead of receiving them. Driven with four distinct values so no
     * permutation of the four parameters could pass unnoticed.
     */
    @Test
    void aFullStatSignalWrapsIndexCurrentMaxAndUseInOrder() {
        handler.eventSignalFullStat(GameEventType.EVENT_STATS, 3, 11, 18, 14);

        assertEquals(new EventDataFullStat(3, 11, 18, 14), handler.lastData);
    }

    /**
     * The int signal wraps its number straight through - there is no C {@code event_signal_*}
     * counterpart to cross against, for the same reason {@link #aStatSignalWrapsCurrentAndOtherInOrder()}
     * has none: C's {@code prt_ac} ({@code [C] ui-display.c}) reads
     * {@code player->known_state.ac}/{@code to_a} off the shared global instead of receiving their
     * sum.
     */
    @Test
    void anIntSignalWrapsItsValue() {
        handler.eventSignalInt(GameEventType.EVENT_AC, 15);

        assertEquals(new EventDataInt(15), handler.lastData);
    }

    /**
     * The monster-info signal wraps two numbers and ten adjacent booleans straight through. There is
     * no C {@code event_signal_*} counterpart to cross against: C's {@code prt_health_aux} and
     * {@code monster_health_attr} ({@code [C] ui-display.c}) read the monster and the player directly.
     * Each boolean is set on its own in turn, and every component is read back by name, so neither a
     * crossed parameter nor a reordered record can pass.
     *
     * <p>Function aMonsterInfoSignalCarriesEachArgumentToItsComponent coded on 261227, commented in
     * full on 261227.
     */
    @Test
    void aMonsterInfoSignalCarriesEachArgumentToItsComponent() {
        List<String> names = List.of("exists", "visible", "feared", "disenchanted", "commanded",
                "confused", "stunned", "asleep", "held", "hallucinating");
        for (int alone = 0; alone < names.size(); alone++) {
            handler.eventSignalMonInfo(GameEventType.EVENT_MONSTERHEALTH, 7, 20,
                    alone == 0, alone == 1, alone == 2, alone == 3, alone == 4,
                    alone == 5, alone == 6, alone == 7, alone == 8, alone == 9);

            EventDataMonsterInfo info = assertInstanceOf(EventDataMonsterInfo.class, handler.lastData);
            String message = names.get(alone) + " alone";
            assertEquals(7, info.monHP(), message);
            assertEquals(20, info.monMaxHP(), message);
            assertEquals(alone == 0, info.monsterExists(), message);
            assertEquals(alone == 1, info.monsterVisible(), message);
            assertEquals(alone == 2, info.feared(), message);
            assertEquals(alone == 3, info.disen(), message);
            assertEquals(alone == 4, info.command(), message);
            assertEquals(alone == 5, info.conf(), message);
            assertEquals(alone == 6, info.stunned(), message);
            assertEquals(alone == 7, info.slept(), message);
            assertEquals(alone == 8, info.held(), message);
            assertEquals(alone == 9, info.playerTmdImage(), message);
        }
    }

    /**
     * The size signal is height-first, matching C's {@code event_signal_size(type, h, w)} and its
     * {@code struct { int h, w; }}.
     */
    @Test
    void aSizeSignalKeepsHeightFirst() {
        handler.eventSignalSize(GameEventType.EVENT_GEN_ROOM_CHOOSE_SIZE, 11, 33);

        assertEquals(new EventDataSize(11, 33), handler.lastData);
    }

    /**
     * Six components, five of them {@code int}. Each given a distinct value so a transposed pair
     * changes the payload.
     */
    @Test
    void aTunnelSignalKeepsItsCountsInOrder() {
        handler.eventSignalTunnel(GameEventType.EVENT_GEN_TUNNEL_FINISHED, 40, 3, 31, 25, 7, true);

        assertEquals(new EventDataTunnel(40, 3, 31, 25, 7, true), handler.lastData);
    }

    /**
     * The bolt signal now takes grids rather than four loose coordinates, so the transposition
     * risk has moved to the caller — but the three adjacent booleans remain. Any single pattern of
     * three booleans survives one swap, so each flag is set on its own in turn.
     *
     * <p>Function aBoltSignalPassesEveryComponentThrough coded before 261225, commented in full on
     * 261225, changed on 261225 to set one flag at a time.
     */
    @Test
    void aBoltSignalPassesEveryComponentThrough() {
        EventDataGrid origin = new EventDataGrid(2, 5);
        EventDataGrid current = new EventDataGrid(7, 11);

        handler.eventSignalBolt(GameEventType.EVENT_BOLT, ProjectionEnum.PROJ_FIRE,
                true, false, false, origin, current);
        assertEquals(new EventDataBolt(ProjectionEnum.PROJ_FIRE, true, false, false, origin, current),
                handler.lastData, "drawing alone");

        handler.eventSignalBolt(GameEventType.EVENT_BOLT, ProjectionEnum.PROJ_FIRE,
                false, true, false, origin, current);
        assertEquals(new EventDataBolt(ProjectionEnum.PROJ_FIRE, false, true, false, origin, current),
                handler.lastData, "seen alone");

        handler.eventSignalBolt(GameEventType.EVENT_BOLT, ProjectionEnum.PROJ_FIRE,
                false, false, true, origin, current);
        assertEquals(new EventDataBolt(ProjectionEnum.PROJ_FIRE, false, false, true, origin, current),
                handler.lastData, "beam alone");
    }

    /**
     * The missile signal passes the object, the flag and the grid straight through, as C's
     * {@code event_signal_missile} ({@code game-event.c}) does with {@code obj}, {@code seen},
     * {@code y} and {@code x}. The flag is sent both ways, so a fixed value cannot pass.
     *
     * <p>Function aMissileSignalPassesEveryComponentThrough coded on 261226, commented in full on
     * 261226.
     */
    @Test
    void aMissileSignalPassesEveryComponentThrough() {
        ItemObject arrow = new ItemObject();

        handler.eventSignalMissile(GameEventType.EVENT_MISSILE, arrow, true, new EventDataGrid(7, 41));
        assertEquals(GameEventType.EVENT_MISSILE, handler.lastType);
        EventDataMissile seen = assertInstanceOf(EventDataMissile.class, handler.lastData);
        assertSame(arrow, seen.itemObject());
        assertTrue(seen.seen());
        assertEquals(new EventDataGrid(7, 41), seen.location());

        handler.eventSignalMissile(GameEventType.EVENT_MISSILE, arrow, false, new EventDataGrid(7, 41));
        assertFalse(assertInstanceOf(EventDataMissile.class, handler.lastData).seen());
    }

    /**
     * The colour-string signal wraps its array straight through, reference and all - there is no
     * C {@code event_signal_*} counterpart to cross against, for the same reason
     * {@link #aStatSignalWrapsCurrentAndOtherInOrder()} has none: C's {@code prt_equippy}
     * ({@code [C] ui-display.c}) reads {@code player->body} directly rather than through a signal.
     */
    @Test
    void aColourStringSignalWrapsItsArray() {
        AngbandDisplayCharacter[] glyphs = {
                new AngbandDisplayCharacter('/', ColourEnum.COLOUR_WHITE),
                new AngbandDisplayCharacter(')', ColourEnum.COLOUR_UMBER)
        };

        handler.eventSignalColourString(GameEventType.EVENT_EQUIPMENT, glyphs);

        EventDataColourString data = assertInstanceOf(EventDataColourString.class, handler.lastData);
        assertSame(glyphs, data.string());
    }

    /**
     * The event type reaches the bus unchanged. Trivial, but it is the half of the dispatch that
     * says which handlers run, and nothing else here asserts it for a payload-carrying signal.
     */
    @Test
    void theEventTypeIsPassedThroughAlongsideThePayload() {
        handler.eventSignalString(GameEventType.EVENT_GEN_ROOM_CHOOSE_SUBTYPE, "moat");

        assertEquals(GameEventType.EVENT_GEN_ROOM_CHOOSE_SUBTYPE, handler.lastType);
        assertInstanceOf(EventDataString.class, handler.lastData);
    }

    /**
     * An {@link EventsHandler} that keeps what it was asked to dispatch instead of delivering it.
     * The three registration methods are unused here and left empty.
     *
     * @author Rowan Crowther
     */
    private static final class CapturingHandler implements EventsHandler {
        private GameEventType lastType;
        private GameEventData lastData;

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
            lastType = eventType;
            lastData = data;
        }
    }
}