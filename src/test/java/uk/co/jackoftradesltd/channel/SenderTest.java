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
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The {@link Sender} contract, held against all three senders {@link Channels#create()} hands out.
 * C has no channel, so the expectations come from the interface's own promises. The one figure
 * taken from C is the 20-slot bound of {@code cmd_queue} in {@code cmd-core.c}, which a channel
 * does not share.
 */
@Timeout(value = 10, unit = TimeUnit.SECONDS)
class SenderTest {

    /** {@code CMD_QUEUE_SIZE} in {@code cmd-core.c}. */
    private static final int C_CMD_QUEUE_SIZE = 20;

    private static final CoreMessage FROM_CORE =
            new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT);

    @Test
    @DisplayName("a sender offers send and nothing else")
    void offersOnlyTheWritingEnd() {
        List<String> methods = Arrays.stream(Sender.class.getMethods())
                .map(Method::getName)
                .toList();

        assertEquals(List.of("send"), methods);
    }

    @Test
    @DisplayName("every sender refuses null and leaves nothing behind")
    void everySenderRefusesNull() throws InterruptedException {
        Channels channels = Channels.create();

        assertThrows(NullPointerException.class,
                () -> channels.coreChannel().coreSender().send(null));
        assertThrows(NullPointerException.class,
                () -> channels.uiChannel().uiSender().send(null));
        assertThrows(NullPointerException.class,
                () -> channels.edtChannel().edtSender().send(null));

        channels.coreChannel().coreSender().send(FROM_CORE);

        assertSame(FROM_CORE, channels.uiChannel().uiReceiver().receive());
    }

    @Test
    @DisplayName("sends past C's command bound are all kept, in order")
    void keepsMoreThanCsCommandBound() throws InterruptedException {
        Channels channels = Channels.create();
        Sender<UIMessage> sender = channels.uiChannel().uiSender();
        List<UIMessage> sent = new ArrayList<>();

        for (int i = 0; i <= C_CMD_QUEUE_SIZE; i++) {
            UIMessage message = new UIMessage.WindowCloseRequested();
            sender.send(message);
            sent.add(message);
        }

        for (UIMessage message : sent) {
            assertSame(message, channels.coreChannel().coreReceiver().receive());
        }
    }

    @Test
    @DisplayName("a lambda can stand in for a sender")
    void canBeSuppliedAsALambda() {
        List<ChannelMessage> sent = new ArrayList<>();
        Sender<CoreMessage> sender = sent::add;

        sender.send(FROM_CORE);

        assertEquals(List.of(FROM_CORE), sent);
    }
}
