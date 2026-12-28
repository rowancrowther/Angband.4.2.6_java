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

package uk.co.jackoftradesltd.channel.uichannel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link UIReceiver} on a queue of its own, without {@code Channels}. C has no counterpart, so the
 * expectations come from the class's own promises. Delivery between the channel views is held by
 * {@code ChannelsTest}, whose interrupt test uses the core's receiver, so interrupts are pinned here
 * for this one.
 *
 * <p>Class UIReceiverTest coded on 261228, commented in full on 261228.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
class UIReceiverTest {

    /**
     * A message of the kind the core writes to this inbox.
     *
     * <p>Field FROM_CORE coded on 261228, commented in full on 261228.
     */
    private static final ChannelMessage FROM_CORE =
            new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT);

    /**
     * Messages of both senders' kinds come off oldest first, one per call, as the objects that went
     * on.
     *
     * <p>Function takesTheOldestFirst coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("receive takes the oldest message from the given queue, one per call")
    void takesTheOldestFirst() throws InterruptedException {
        LinkedBlockingQueue<ChannelMessage> queue = new LinkedBlockingQueue<>();
        ChannelMessage fromEdt = new UIMessage.WindowCloseRequested();
        queue.add(FROM_CORE);
        queue.add(fromEdt);
        UIReceiver receiver = new UIReceiver(queue);

        assertSame(FROM_CORE, receiver.receive());
        assertEquals(1, queue.size());
        assertSame(fromEdt, receiver.receive());
        assertTrue(queue.isEmpty());
    }

    /**
     * An empty inbox is waited on, not answered with {@code null}, and a message added later through
     * the caller's own reference to the queue ends the wait.
     *
     * <p>Function waitsForAMessage coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("receive waits on an empty queue until a message is added")
    void waitsForAMessage() throws Exception {
        LinkedBlockingQueue<ChannelMessage> queue = new LinkedBlockingQueue<>();
        UIReceiver receiver = new UIReceiver(queue);
        CompletableFuture<ChannelMessage> received = new CompletableFuture<>();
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
        queue.add(FROM_CORE);

        assertSame(FROM_CORE, received.get(2, TimeUnit.SECONDS));
    }

    /**
     * An interrupt during the wait reaches the caller as an exception.
     *
     * <p>Function interruptEndsTheWait coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("an interrupt ends the wait with InterruptedException")
    void interruptEndsTheWait() throws InterruptedException {
        UIReceiver receiver = new UIReceiver(new LinkedBlockingQueue<>());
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

    /**
     * An interrupt from before the call wins over a waiting message, which is not lost.
     *
     * <p>Function pendingInterruptLeavesTheMessage coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("a pending interrupt throws even with a message waiting, which stays queued")
    void pendingInterruptLeavesTheMessage() {
        LinkedBlockingQueue<ChannelMessage> queue = new LinkedBlockingQueue<>();
        queue.add(FROM_CORE);
        UIReceiver receiver = new UIReceiver(queue);

        Thread.currentThread().interrupt();
        try {
            assertThrows(InterruptedException.class, receiver::receive);
            assertFalse(Thread.currentThread().isInterrupted());
            assertSame(FROM_CORE, queue.peek());
        } finally {
            // Clears the status if receive did not, so it cannot leak into the next test.
            Thread.interrupted();
        }
    }

    /**
     * Returns once the thread is parked, so a test acts on a wait that has really begun. The class
     * timeout ends the test if it never is.
     *
     * <p>Function awaitWaiting coded on 261228, commented in full on 261228.
     *
     * @param thread the thread expected to park
     */
    private static void awaitWaiting(Thread thread) throws InterruptedException {
        while (thread.getState() != Thread.State.WAITING) {
            Thread.sleep(1);
        }
    }
}
