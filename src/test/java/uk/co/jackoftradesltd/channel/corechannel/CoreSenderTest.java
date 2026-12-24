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

package uk.co.jackoftradesltd.channel.corechannel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CoreSender} on a queue of its own, without {@code Channels}. C has no counterpart, so the
 * expectations come from the class's own promises. Delivery between the channel views is held by
 * {@code ChannelsTest}.
 */
class CoreSenderTest {

    private static final CoreMessage ENTER_INIT =
            new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT);

    @Test
    @DisplayName("send appends the same object to the given queue, behind what is already there")
    void appendsToTheGivenQueue() {
        LinkedBlockingQueue<ChannelMessage> queue = new LinkedBlockingQueue<>();
        ChannelMessage waiting = new UIMessage.WindowCloseRequested();
        queue.add(waiting);

        new CoreSender(queue).send(ENTER_INIT);

        assertEquals(2, queue.size());
        assertSame(waiting, queue.poll());
        assertSame(ENTER_INIT, queue.poll());
    }

    @Test
    @DisplayName("a repeated message is kept each time")
    void keepsRepeatedMessages() {
        LinkedBlockingQueue<ChannelMessage> queue = new LinkedBlockingQueue<>();
        CoreSender sender = new CoreSender(queue);

        sender.send(ENTER_INIT);
        sender.send(ENTER_INIT);

        assertEquals(List.of(ENTER_INIT, ENTER_INIT), List.copyOf(queue));
    }

    @Test
    @DisplayName("a null message is refused and nothing is added")
    void refusesNull() {
        LinkedBlockingQueue<ChannelMessage> queue = new LinkedBlockingQueue<>();

        assertThrows(NullPointerException.class, () -> new CoreSender(queue).send(null));
        assertTrue(queue.isEmpty());
    }
}
