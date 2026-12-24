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
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CoreReceiver} on a queue of its own, without {@code Channels}. C has no counterpart, so the
 * expectations come from the class's own promises. Delivery between the channel views is held by
 * {@code ChannelsTest}.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
class CoreReceiverTest {

    private static final UIMessage START =
            new UIMessage.LifecycleUIMessage(UILifecycleEvent.START);

    @Test
    @DisplayName("receive takes the oldest message from the given queue, one per call")
    void takesTheOldestFirst() throws InterruptedException {
        LinkedBlockingQueue<UIMessage> queue = new LinkedBlockingQueue<>();
        UIMessage second = new UIMessage.WindowCloseRequested();
        queue.add(START);
        queue.add(second);
        CoreReceiver receiver = new CoreReceiver(queue);

        assertSame(START, receiver.receive());
        assertEquals(1, queue.size());
        assertSame(second, receiver.receive());
        assertTrue(queue.isEmpty());
    }

    @Test
    @DisplayName("receive waits on an empty queue until a message is added")
    void waitsForAMessage() throws Exception {
        LinkedBlockingQueue<UIMessage> queue = new LinkedBlockingQueue<>();
        CoreReceiver receiver = new CoreReceiver(queue);
        CompletableFuture<UIMessage> received = new CompletableFuture<>();
        Thread reader = new Thread(() -> {
            try {
                received.complete(receiver.receive());
            } catch (InterruptedException e) {
                received.completeExceptionally(e);
            }
        });
        reader.setDaemon(true);
        reader.start();

        awaitWaiting(reader);
        assertFalse(received.isDone());
        queue.add(START);

        assertSame(START, received.get(2, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("an interrupt ends the wait with InterruptedException")
    void interruptEndsTheWait() throws InterruptedException {
        CoreReceiver receiver = new CoreReceiver(new LinkedBlockingQueue<>());
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread reader = new Thread(() -> {
            try {
                receiver.receive();
            } catch (InterruptedException e) {
                thrown.set(e);
            }
        });
        reader.setDaemon(true);
        reader.start();

        awaitWaiting(reader);
        reader.interrupt();
        reader.join(2000);

        assertInstanceOf(InterruptedException.class, thrown.get());
    }

    @Test
    @DisplayName("a pending interrupt throws even with a message waiting, which stays queued")
    void pendingInterruptLeavesTheMessage() {
        LinkedBlockingQueue<UIMessage> queue = new LinkedBlockingQueue<>();
        queue.add(START);
        CoreReceiver receiver = new CoreReceiver(queue);

        Thread.currentThread().interrupt();
        try {
            assertThrows(InterruptedException.class, receiver::receive);
            assertFalse(Thread.currentThread().isInterrupted());
            assertSame(START, queue.peek());
        } finally {
            Thread.interrupted();
        }
    }

    private static void awaitWaiting(Thread thread) throws InterruptedException {
        while (thread.getState() != Thread.State.WAITING) {
            Thread.sleep(1);
        }
    }
}
