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

package uk.co.jackoftradesltd.middle.game.event.eventhandlers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.Sender;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.data.*;
import uk.co.jackoftradesltd.middle.game.event.EventsBusHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the redraw chain {@link RedrawHandlers} owns: bus signal, to handler, to the sending end of
 * the core channel. There is no C function to test against directly - C's UI handlers for these
 * events (for example {@code prt_hp}, {@code prt_sp}, {@code prt_race}, {@code prt_class} and
 * {@code prt_title}, {@code [C] ui-display.c}) read the values they need off the shared
 * {@code player} global at signal time, so {@link RedrawHandlers} exists only because the port's
 * front end has no such global to read on its side of the core-to-front-end boundary.
 *
 * <p>What is worth pinning is therefore the translation itself: that a redraw event carrying the
 * expected payload is forwarded as a {@link CoreMessage.GameEventCoreMessage} with that payload
 * unchanged, and that a signal carrying the wrong shape is dropped rather than forwarded.
 *
 * <p><b>A fake {@link Sender}, not a real channel</b> - the same reason {@code InitHandlersTest}
 * uses one: this asks what the handler does and can see the answer synchronously, with no queue and
 * no second thread.
 *
 * @author Rowan Crowther
 */
class RedrawHandlersTest {

    private EventsBusHandler bus;
    private RecordingSender sender;

    @BeforeEach
    void setUp() {
        bus = new EventsBusHandler();
        GameEngine.setEventsBusHandler(bus);
        sender = new RecordingSender();
        new RedrawHandlers(sender).initHandlers();
    }

    /**
     * An {@code EVENT_HP} signal carrying an {@link EventDataStat} is forwarded whole, as the
     * message's payload, with the event type it was signalled under.
     */
    @Test
    void hpSignalReachesTheSenderAsAGameEventCoreMessage() {
        bus.eventSignalStat(GameEventType.EVENT_HP, 17, 30);

        assertEquals(List.of(new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_HP,
                        new EventDataStat(17, 30))),
                sender.sent);
    }

    /**
     * The second {@code EVENT_HP} signal, the warning option as an {@link EventDataInt}, is
     * forwarded too. C's {@code player_hp_attr} ({@code [C] player.c}) needs it to choose between
     * yellow and red. The value is 7 because C's default is 3.
     *
     * <p>Function hpWarningSignalReachesTheSender coded on 261227, commented in full on 261227.
     */
    @Test
    void hpWarningSignalReachesTheSender() {
        bus.eventSignalInt(GameEventType.EVENT_HP, 7);

        assertEquals(List.of(new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_HP,
                        new EventDataInt(7))),
                sender.sent);
    }

    /**
     * A bare {@code eventSignal} carries no payload, so the guard on
     * {@link RedrawHandlers#initHandlers()}'s handler rejects it - the same shape of guard
     * {@code InitHandlers.enterInit} uses, and for the same reason: a caller that used
     * {@code eventSignal} instead of {@code eventSignalStat} would otherwise send a message with no
     * data to forward.
     */
    @Test
    void bareHpSignalSendsNothing() {
        bus.eventSignal(GameEventType.EVENT_HP);

        assertTrue(sender.sent.isEmpty(), "eventHP requires an EventDataStat or EventDataInt payload");
    }

    /**
     * An {@code EVENT_MANA} signal carrying an {@link EventDataStat} is forwarded whole, as the
     * message's payload, with the event type it was signalled under - the same shape as
     * {@link #hpSignalReachesTheSenderAsAGameEventCoreMessage()}, for {@link RedrawHandlers#eventSP}
     * rather than {@link RedrawHandlers#eventHP}.
     */
    @Test
    void manaSignalReachesTheSenderAsAGameEventCoreMessage() {
        bus.eventSignalStat(GameEventType.EVENT_MANA, 4, 20);

        assertEquals(List.of(new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_MANA,
                        new EventDataStat(4, 20))),
                sender.sent);
    }

    /**
     * The second {@code EVENT_MANA} signal, the level of the class's first spell as an
     * {@link EventDataInt}, is forwarded too. C's {@code prt_sp} ({@code [C] ui-display.c}) draws
     * no row below that level.
     *
     * <p>Function firstSpellLevelSignalReachesTheSender coded on 261227, commented in full on
     * 261227.
     */
    @Test
    void firstSpellLevelSignalReachesTheSender() {
        bus.eventSignalInt(GameEventType.EVENT_MANA, 5);

        assertEquals(List.of(new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_MANA,
                        new EventDataInt(5))),
                sender.sent);
    }

    /**
     * The third {@code EVENT_MANA} signal, whether the class has any spells as an
     * {@link EventDataBoolean}, is forwarded for both answers. C's {@code prt_sp}
     * ({@code [C] ui-display.c}) draws no row when {@code magic.total_spells} is zero, so a
     * {@code false} has to arrive as well as a {@code true}.
     *
     * <p>Function hasSpellsSignalReachesTheSender coded on 261227, commented in full on 261227.
     */
    @Test
    void hasSpellsSignalReachesTheSender() {
        bus.eventSignalFlag(GameEventType.EVENT_MANA, true);
        bus.eventSignalFlag(GameEventType.EVENT_MANA, false);

        assertEquals(List.of(
                        new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_MANA,
                                new EventDataBoolean(true)),
                        new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_MANA,
                                new EventDataBoolean(false))),
                sender.sent);
    }

    /**
     * A bare {@code eventSignal} carries no payload, so the guard on
     * {@link RedrawHandlers#eventSP} rejects it, the same way {@link #bareHpSignalSendsNothing()}
     * pins the guard on {@link RedrawHandlers#eventHP}.
     */
    @Test
    void bareManaSignalSendsNothing() {
        bus.eventSignal(GameEventType.EVENT_MANA);

        assertTrue(sender.sent.isEmpty(), "eventSP requires an EventDataStat, EventDataInt or EventDataBoolean payload");
    }

    /**
     * An {@code EVENT_PLAYERTITLE} signal carrying an {@link EventDataStrings} is forwarded whole,
     * as the message's payload, with the event type it was signalled under. The four strings are the
     * ones {@code PlayerCalcs.redrawStuff} sends: class title, wizard flag, winner flag and shape
     * name, the values C's {@code fmt_title} ({@code ui-display.c}) chooses between.
     *
     * <p>The contents are read out and compared, for the reason given on
     * {@link #raceClassSignalReachesTheSenderAsAGameEventCoreMessage()}.
     *
     * <p>Method titleSignalReachesTheSenderAsAGameEventCoreMessage coded before 261225, commented in
     * full on 261225, updated on 261225 to signal four strings instead of one.
     */
    @Test
    void titleSignalReachesTheSenderAsAGameEventCoreMessage() {
        bus.eventSignalStrings(GameEventType.EVENT_PLAYERTITLE, "Cutpurse", "true", "false", "fox");

        assertEquals(1, sender.sent.size());
        CoreMessage.GameEventCoreMessage message =
                assertInstanceOf(CoreMessage.GameEventCoreMessage.class, sender.sent.get(0));
        assertEquals(GameEventType.EVENT_PLAYERTITLE, message.gameEventType());
        EventDataStrings strings = assertInstanceOf(EventDataStrings.class, message.data());
        assertArrayEquals(new String[]{"Cutpurse", "true", "false", "fox"}, strings.strings());
    }

    /**
     * A bare {@code eventSignal} carries no payload, so the guard on
     * {@link RedrawHandlers#eventTitle} rejects it.
     */
    @Test
    void bareTitleSignalSendsNothing() {
        bus.eventSignal(GameEventType.EVENT_PLAYERTITLE);

        assertTrue(sender.sent.isEmpty(), "eventTitle requires an EventDataStrings payload");
    }

    /**
     * An {@code EVENT_PLAYER_NAME} signal carrying an {@link EventDataString} is forwarded whole,
     * as the message's payload, with the event type it was signalled under - the same shape as
     * {@link #hpSignalReachesTheSenderAsAGameEventCoreMessage()}, for
     * {@link RedrawHandlers#eventName} rather than {@link RedrawHandlers#eventHP}.
     */
    @Test
    void nameSignalReachesTheSenderAsAGameEventCoreMessage() {
        bus.eventSignalString(GameEventType.EVENT_PLAYER_NAME, "Legolas");

        assertEquals(List.of(new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_PLAYER_NAME,
                        new EventDataString("Legolas"))),
                sender.sent);
    }

    /**
     * A bare {@code eventSignal} carries no payload, so the guard on
     * {@link RedrawHandlers#eventName} rejects it.
     */
    @Test
    void bareNameSignalSendsNothing() {
        bus.eventSignal(GameEventType.EVENT_PLAYER_NAME);

        assertTrue(sender.sent.isEmpty(), "eventName requires an EventDataString payload");
    }

    /**
     * An {@code EVENT_RACE_CLASS} signal carrying an {@link EventDataStrings} is forwarded whole,
     * as the message's payload, with the event type it was signalled under - the same shape as
     * {@link #hpSignalReachesTheSenderAsAGameEventCoreMessage()}, for
     * {@link RedrawHandlers#eventRaceClass} rather than {@link RedrawHandlers#eventHP}.
     *
     * <p>{@link EventDataStrings}'s generated {@code equals()} compares its {@code String[]}
     * component by identity, not content (see that record's own Javadoc), so - unlike the sibling
     * tests above - this reads the sent message apart and checks its payload with
     * {@link org.junit.jupiter.api.Assertions#assertArrayEquals} rather than comparing the whole
     * message with {@code assertEquals}.
     */
    @Test
    void raceClassSignalReachesTheSenderAsAGameEventCoreMessage() {
        bus.eventSignalStrings(GameEventType.EVENT_RACE_CLASS, "Elf", "Ranger");

        assertEquals(1, sender.sent.size());
        CoreMessage.GameEventCoreMessage message =
                assertInstanceOf(CoreMessage.GameEventCoreMessage.class, sender.sent.get(0));
        assertEquals(GameEventType.EVENT_RACE_CLASS, message.gameEventType());
        EventDataStrings strings = assertInstanceOf(EventDataStrings.class, message.data());
        assertArrayEquals(new String[]{"Elf", "Ranger"}, strings.strings());
    }

    /**
     * A bare {@code eventSignal} carries no payload, so the guard on
     * {@link RedrawHandlers#eventRaceClass} rejects it.
     */
    @Test
    void bareRaceClassSignalSendsNothing() {
        bus.eventSignal(GameEventType.EVENT_RACE_CLASS);

        assertTrue(sender.sent.isEmpty(), "eventRaceClass requires an EventDataStrings payload");
    }

    /**
     * A recording stand-in for the core's end of the channel.
     */
    private static final class RecordingSender implements Sender<CoreMessage> {
        private final List<CoreMessage> sent = new ArrayList<>();

        @Override
        public void send(CoreMessage message) {
            sent.add(message);
        }
    }
}
