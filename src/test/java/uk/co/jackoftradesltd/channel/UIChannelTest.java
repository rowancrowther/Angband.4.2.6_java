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

package uk.co.jackoftradesltd.channel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.uichannel.UIReceiver;
import uk.co.jackoftradesltd.channel.uichannel.UISender;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The {@link UIChannel} view of the two queues. C has no channel to derive values from, so these
 * pin the contract the record's Javadoc states.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
class UIChannelTest {

    private static final UIMessage START = new UIMessage.LifecycleUIMessage(UILifecycleEvent.START);
    private static final CoreMessage ENTER_INIT =
            new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT);

    @Test
    @DisplayName("holds the UI thread's receiver and sender, and nothing else")
    void holdsExactlyTheUiEnds() {
        List<Class<?>> types = Arrays.stream(UIChannel.class.getRecordComponents())
                .<Class<?>>map(RecordComponent::getType)
                .toList();

        assertEquals(List.of(UIReceiver.class, UISender.class), types);
    }

    @Test
    @DisplayName("what the UI sends reaches the core and never its own inbox")
    void sendCrossesToTheCore() throws InterruptedException {
        Channels channels = Channels.create();
        UIChannel ui = channels.uiChannel();

        ui.uiSender().send(START);
        channels.coreChannel().coreSender().send(ENTER_INIT);

        assertEquals(START, channels.coreChannel().coreReceiver().receive());
        assertEquals(ENTER_INIT, ui.uiReceiver().receive());
    }

    @Test
    @DisplayName("the inbox carries the core's events and the EDT's window messages in send order")
    void inboxTakesBothWriters() throws InterruptedException {
        Channels channels = Channels.create();
        UIReceiver inbox = channels.uiChannel().uiReceiver();
        UIMessage closed = new UIMessage.WindowCloseRequested();

        channels.coreChannel().coreSender().send(ENTER_INIT);
        channels.edtChannel().edtSender().send(closed);

        assertEquals(ENTER_INIT, inbox.receive());
        assertEquals(closed, inbox.receive());
    }
}
