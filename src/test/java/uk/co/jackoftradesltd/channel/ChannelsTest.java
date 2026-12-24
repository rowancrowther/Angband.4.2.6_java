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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.enums.CoreLifecycleEvent;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the transport itself — {@link Channels} and the five views onto its two queues.
 *
 * <p>What is worth testing here is not the queues, which are the JDK's and already work, but the
 * <b>wiring</b>: that a sender and the receiver meant to read it hold the same queue object.
 * Nothing in the type system can check that, and getting it wrong does not throw. Separately
 * created queues compile perfectly and simply never deliver — both threads block forever with no
 * exception to point at. A crossed pair does not compile today, because the two queues have
 * different element types, but it would if those types were ever widened to match. So the tests
 * assert delivery in both directions, and, just as importantly, assert that messages do
 * <em>not</em> arrive where they should not.
 *
 * <p>The threading tests use two real threads rather than driving the queues from one, because the
 * property under test is that a receiver <em>blocks</em> until the other thread speaks. That
 * cannot be observed from a single thread: {@code take()} on an empty queue would simply deadlock
 * the test. Every test carries a timeout, so a wiring mistake fails the build in seconds instead
 * of hanging it.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 10, unit = TimeUnit.SECONDS)
class ChannelsTest {

    /**
     * How long to wait before concluding that a message is genuinely not coming.
     */
    private static final long NOT_COMING_MILLIS = 250;

    /**
     * A representative core message; the payload is irrelevant to the transport.
     */
    private static final CoreMessage ENTER_INIT =
            new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT);

    /**
     * A representative UI message.
     */
    private static final UIMessage START =
            new UIMessage.LifecycleUIMessage(UILifecycleEvent.START);

    /**
     * Everything thrown by a thread that {@link #run} started, checked by
     * {@link #noThreadFailed()}. An instance field, so each test starts with it empty.
     *
     * <p>Field threadFailures coded on 261223, commented in full on 261223.
     */
    private final Queue<Throwable> threadFailures = new ConcurrentLinkedQueue<>();

    /**
     * Fails the test if any thread it started threw, with what was thrown as the cause. Without
     * this a broken thread shows up only as a message that never arrived.
     *
     * <p>Function noThreadFailed coded on 261223, commented in full on 261223.
     */
    @AfterEach
    void noThreadFailed() {
        Throwable first = threadFailures.peek();

        if (first != null) {
            fail("a thread started by this test threw", first);
        }
    }

    /**
     * Starts a thread and returns it, so a test can join on it. Anything the body throws is kept
     * and reported by {@link #noThreadFailed()} once the test ends.
     *
     * <p>Function run coded before 261223, commented in full on 261223.
     *
     * @param name what to call the thread, so a stack trace says which half failed
     * @param body what the thread should do
     * @return the running thread
     */
    private Thread run(String name, ThrowingRunnable body) {
        Thread thread = new Thread(() -> {
            try {
                body.run();
            } catch (Throwable t) {
                threadFailures.add(t);
            }
        }, name);

        thread.start();

        return thread;
    }

    /**
     * Asserts that nothing arrives on a receiver within {@link #NOT_COMING_MILLIS}.
     *
     * <p>Necessarily a negative proved by waiting: there is no way to ask a blocking receiver
     * "is anything there?" without either blocking forever or reaching past it to the queue,
     * which would test something other than the view. A quarter of a second is long enough that a
     * genuinely delivered message would have arrived, and short enough not to slow the suite.
     *
     * @param receiver the receiver that should stay empty
     * @param what     what would have arrived, for the failure message
     */
    private void assertNothingArrives(Receiver<?> receiver, String what)
            throws InterruptedException {
        AtomicReference<Object> arrived = new AtomicReference<>();

        Thread waiter = run("waiter", () -> {
            try {
                arrived.set(receiver.receive());
            } catch (InterruptedException expected) {
                // The interrupt below is how the wait ends when nothing arrives, not a failure.
            }
        });
        waiter.join(NOT_COMING_MILLIS);

        boolean stillWaiting = waiter.isAlive();
        waiter.interrupt();
        waiter.join();

        assertNull(arrived.get(), what + " arrived somewhere it should never reach");
        assertTrue(stillWaiting, "the receiver should still have been blocked, empty");
    }

    /**
     * A body that may throw, since everything on these channels throws InterruptedException.
     */
    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    /**
     * Sends a run of core messages and remembers what it sent, so a test can compare the two
     * sequences without building both by hand.
     *
     * @author Rowan Crowther
     */
    private record CoreSenderFixture(Channels channels) {

        /**
         * @param notes the text of each message to send, in order
         * @return the messages sent, in the same order
         */
        List<CoreMessage> sendNotes(String... notes) {
            List<CoreMessage> sent = new ArrayList<>();

            for (String note : notes) {
                CoreMessage message =
                        new CoreMessage.TextCoreMessage(GameEventType.EVENT_INITSTATUS, note);
                channels.coreChannel().coreSender().send(message);
                sent.add(message);
            }

            return sent;
        }
    }

    /**
     * The views must be wired onto exactly two queues, crossed so that each sender feeds the
     * other half's receiver. The EDT's end has a nest of its own, below.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Wiring {

        /**
         * The core's route to the front end. This is the one that carries every game event, so a
         * break here is a game that runs invisibly.
         */
        @Test
        void coreSenderReachesUiReceiver() throws InterruptedException {
            Channels channels = Channels.create();

            channels.coreChannel().coreSender().send(ENTER_INIT);

            assertEquals(ENTER_INIT, channels.uiChannel().uiReceiver().receive());
        }

        /**
         * The front end's route to the core, and the only way the player reaches the game.
         */
        @Test
        void uiSenderReachesCoreReceiver() throws InterruptedException {
            Channels channels = Channels.create();

            channels.uiChannel().uiSender().send(START);

            assertEquals(START, channels.coreChannel().coreReceiver().receive());
        }

        /**
         * The two queues must be distinct. The element types stop {@code create} using one queue
         * for both directions today. Were they ever widened to match, the delivery tests above
         * would still pass on a single queue, while each half could read its own traffic back.
         */
        @Test
        void aSenderDoesNotFeedItsOwnHalfsReceiver() throws InterruptedException {
            Channels channels = Channels.create();

            channels.coreChannel().coreSender().send(ENTER_INIT);

            assertNothingArrives(channels.coreChannel().coreReceiver(), "the core's own message");
        }

        /**
         * The mirror of the above, for the UI half.
         */
        @Test
        void uiSenderDoesNotFeedUiReceiver() throws InterruptedException {
            Channels channels = Channels.create();

            channels.uiChannel().uiSender().send(START);

            assertNothingArrives(channels.uiChannel().uiReceiver(), "the UI's own message");
        }

        /**
         * Two sets of channels must not share queues. This is what makes the class safe to
         * construct per test — and it is the property a static field would have destroyed, since
         * one test's unread message would then surface in the next.
         */
        @Test
        void separateChannelsAreIndependent() throws InterruptedException {
            Channels first = Channels.create();
            Channels second = Channels.create();

            assertNotSame(first.coreChannel(), second.coreChannel());

            first.coreChannel().coreSender().send(ENTER_INIT);

            assertNothingArrives(second.uiChannel().uiReceiver(), "the first set's message");
        }

        /**
         * The other two writers are independent between sets too. The test above sends from the
         * core only, so it would still pass if the core's inbox were shared by every set.
         *
         * <p>Function separateChannelsShareNeitherInbox coded on 261224, commented in full on
         * 261224.
         */
        @Test
        void separateChannelsShareNeitherInbox() throws InterruptedException {
            Channels first = Channels.create();
            Channels second = Channels.create();

            first.uiChannel().uiSender().send(START);
            first.edtChannel().edtSender().send(new UIMessage.WindowCloseRequested());

            assertNothingArrives(second.coreChannel().coreReceiver(), "the first set's command");
            assertNothingArrives(second.uiChannel().uiReceiver(), "the first set's window event");
        }

        /**
         * A set is exactly the three holders. A component of another type, such as a bare queue,
         * would hand whoever holds the set a way round the holders' restrictions.
         *
         * <p>Function aSetIsExactlyTheThreeHolders coded on 261224, commented in full on 261224.
         */
        @Test
        void aSetIsExactlyTheThreeHolders() {
            List<Class<?>> componentTypes = new ArrayList<>();
            for (RecordComponent component : Channels.class.getRecordComponents()) {
                componentTypes.add(component.getType());
            }

            assertEquals(List.of(CoreChannel.class, UIChannel.class, EDTChannel.class),
                    componentTypes);
        }

        /**
         * The views are handed out as constructed, not rebuilt per call, so a half can hold on to
         * its sender rather than reaching through the record every time.
         */
        @Test
        void accessorsReturnTheSameViewsEachTime() {
            Channels channels = Channels.create();

            assertSame(channels.coreChannel(), channels.coreChannel());
            assertSame(channels.coreChannel().coreSender(), channels.coreChannel().coreSender());
            assertSame(channels.uiChannel().uiReceiver(), channels.uiChannel().uiReceiver());
        }
    }

    /**
     * The EDT's end: the third view, and the narrowest.
     *
     * <p>Its wiring is the one most easily got wrong, because it is the one that looks wrong. The
     * EDT is part of the UI half, so the obvious reading is that it should write to the core; it
     * writes to the <em>UI thread's own inbox</em> instead, because that is the only queue anyone
     * on this side is waiting on. A close click posted to the core's queue would still be
     * delivered - to a thread that has no idea what to do with it - and the window would simply
     * never shut. These tests pin the counter-intuitive direction so it survives a tidy-up.
     *
     * @author Rowan Crowther
     */
    @Nested
    class EdtView {

        /**
         * A window event reaches the UI thread. Without this the close button does nothing at all.
         */
        @Test
        void edtSenderReachesUiReceiver() throws InterruptedException {
            Channels channels = Channels.create();
            UIMessage closed = new UIMessage.WindowCloseRequested();

            channels.edtChannel().edtSender().send(closed);

            assertEquals(closed, channels.uiChannel().uiReceiver().receive());
        }

        /**
         * And does not reach the core. The core has an arm for this message and ignores it, so a
         * click sent there would be swallowed silently and the game would look frozen rather than
         * broken. The compiler rejects that wiring today, because {@code EDTSender} takes a queue
         * of {@code ChannelMessage}; this test holds if the types are ever widened.
         */
        @Test
        void edtSenderDoesNotReachTheCore() throws InterruptedException {
            Channels channels = Channels.create();

            channels.edtChannel().edtSender().send(new UIMessage.WindowCloseRequested());

            assertNothingArrives(channels.coreChannel().coreReceiver(), "a raw window event");
        }

        /**
         * The EDT writes to the same queue the core does, so the UI thread has one inbox rather
         * than two to choose between - which is what lets its loop be a single blocking receive.
         */
        @Test
        void bothWritersShareTheUiInboxAndKeepTheirOrder() throws InterruptedException {
            Channels channels = Channels.create();
            UIMessage closed = new UIMessage.WindowCloseRequested();

            channels.coreChannel().coreSender().send(ENTER_INIT);
            channels.edtChannel().edtSender().send(closed);

            Receiver<ChannelMessage> inbox = channels.uiChannel().uiReceiver();
            assertEquals(ENTER_INIT, inbox.receive());
            assertEquals(closed, inbox.receive());
        }

        /**
         * The record gives the EDT no way to read anything, which is the containment it exists for
         * rather than a convenience it happens to lack. A receiver added here would compile and
         * work; the first listener to call it would block the event dispatch thread and freeze the
         * window, and nothing else in the build would object.
         *
         * <p>So the whole component list is asserted, not just the absence of a {@link Receiver}:
         * a {@code UIChannel} or a bare queue is not a {@code Receiver}, yet either would let the
         * EDT block.
         *
         * <p>Function theEdtIsGivenNoReceiver coded before 261224, updated on 261224 to check the
         * whole component list.
         */
        @Test
        void theEdtIsGivenNoReceiver() {
            Channels channels = Channels.create();

            List<Class<?>> componentTypes = new ArrayList<>();
            for (RecordComponent component : EDTChannel.class.getRecordComponents()) {
                componentTypes.add(component.getType());
            }

            assertEquals(List.of(EDTSender.class), componentTypes,
                    "the EDT must be handed its sender and nothing else");
            assertFalse(Receiver.class.isAssignableFrom(EDTSender.class),
                    "the EDT's sender must not double as a receiver");
            assertNotNull(channels.edtChannel().edtSender());
        }

        /**
         * One EDT sender per set, handed out as constructed. The window listener fetches it
         * through the record on every close request, so each fetch must give the same sender.
         *
         * <p>Function theEdtSenderIsTheSameViewEachTime coded before 261224, Javadoc updated on
         * 261224.
         */
        @Test
        void theEdtSenderIsTheSameViewEachTime() {
            Channels channels = Channels.create();

            assertSame(channels.edtChannel(), channels.edtChannel());
            assertSame(channels.edtChannel().edtSender(), channels.edtChannel().edtSender());
        }

        /**
         * Posting never waits, and nothing posted is lost. This call happens on the EDT, so a send
         * that blocked would freeze the window it was trying to close. The messages are read back
         * because {@code EDTSender} discards what {@code offer} returns: were the queue given a
         * bound, the excess would vanish without a sound, and the read-back would time out.
         *
         * <p>Function postingFromTheEdtDoesNotWaitForAReader coded before 261224, updated on 261224
         * to check that every message arrives.
         */
        @Test
        void postingFromTheEdtDoesNotWaitForAReader() throws InterruptedException {
            Channels channels = Channels.create();
            Sender<UIMessage> sender = channels.edtChannel().edtSender();
            List<UIMessage> sent = new ArrayList<>();

            for (int i = 0; i < 1_000; i++) {
                UIMessage message = new UIMessage.WindowCloseRequested();
                sender.send(message);
                sent.add(message);
            }

            for (UIMessage message : sent) {
                assertSame(message, channels.uiChannel().uiReceiver().receive());
            }
        }
    }

    /**
     * What the queue guarantees about the traffic it carries.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Delivery {

        /**
         * Messages arrive in the order they were sent. The core relies on this without ever
         * saying so: a progress line that overtook the message announcing the stage it belongs to
         * would be nonsense, and the shutdown handshake depends on {@code STOPPED} arriving after
         * everything the core sent before it.
         */
        @Test
        void messagesArriveInTheOrderSent() throws InterruptedException {
            Channels channels = Channels.create();
            CoreSenderFixture core = new CoreSenderFixture(channels);

            List<CoreMessage> sent = core.sendNotes("first", "second", "third");

            List<ChannelMessage> received = new ArrayList<>();
            for (int i = 0; i < sent.size(); i++) {
                received.add(channels.uiChannel().uiReceiver().receive());
            }

            assertEquals(sent, received);
        }

        /**
         * Sending never blocks, however far behind the reader is, and nothing sent is lost. The
         * core must not be paced by the display: a burst of events during level generation has to
         * be absorbed, not waited on. The messages are read back because {@code CoreSender}
         * discards what {@code offer} returns, so a dropped message would otherwise go unnoticed.
         *
         * <p>Function sendingDoesNotWaitForAReader coded before 261224, updated on 261224 to check
         * that every message arrives.
         */
        @Test
        void sendingDoesNotWaitForAReader() throws InterruptedException {
            Channels channels = Channels.create();
            Sender<CoreMessage> sender = channels.coreChannel().coreSender();
            List<CoreMessage> sent = new ArrayList<>();

            for (int i = 0; i < 1_000; i++) {
                CoreMessage message = new CoreMessage.TextCoreMessage(
                        GameEventType.EVENT_INITSTATUS, "note " + i);
                sender.send(message);
                sent.add(message);
            }

            for (CoreMessage message : sent) {
                assertSame(message, channels.uiChannel().uiReceiver().receive());
            }
        }
    }

    /**
     * The behaviour that needs two real threads: blocking, waking, and interruption.
     *
     * @author Rowan Crowther
     */
    @Nested
    class AcrossTwoThreads {

        /**
         * A receiver with nothing to read sleeps until the other half speaks, rather than
         * returning null or spinning. This is the property the whole design rests on — it is why
         * the UI thread costs nothing while the player is thinking.
         */
        @Test
        void receiveBlocksUntilAMessageArrives() throws Exception {
            Channels channels = Channels.create();
            CountDownLatch receiverIsWaiting = new CountDownLatch(1);
            AtomicReference<ChannelMessage> received = new AtomicReference<>();

            Thread ui = run("ui", () -> {
                receiverIsWaiting.countDown();
                received.set(channels.uiChannel().uiReceiver().receive());
            });

            assertTrue(receiverIsWaiting.await(5, TimeUnit.SECONDS), "the UI thread never started");
            Thread.sleep(NOT_COMING_MILLIS);

            assertNull(received.get(), "the receiver returned before anything was sent");
            assertTrue(ui.isAlive(), "the receiver should still be blocked, waiting");

            channels.coreChannel().coreSender().send(ENTER_INIT);
            ui.join(5_000);

            assertFalse(ui.isAlive(), "the receiver should have woken when the message arrived");
            assertEquals(ENTER_INIT, received.get());
        }

        /**
         * Interrupting a blocked receiver raises {@link InterruptedException} rather than
         * returning. No shutdown path relies on it, since that goes by message, but a thread
         * interrupted while parked on an empty channel must find out, so the exception has to
         * escape the queue rather than be swallowed by it.
         *
         * <p>Function interruptingABlockedReceiverEndsTheWait coded before 261224, Javadoc updated
         * on 261224.
         */
        @Test
        void interruptingABlockedReceiverEndsTheWait() throws Exception {
            Channels channels = Channels.create();
            CountDownLatch interrupted = new CountDownLatch(1);

            Thread core = new Thread(() -> {
                try {
                    channels.coreChannel().coreReceiver().receive();
                    fail("receive returned although nothing was sent");
                } catch (InterruptedException expected) {
                    interrupted.countDown();
                }
            }, "core");

            core.start();
            Thread.sleep(NOT_COMING_MILLIS);
            core.interrupt();

            assertTrue(interrupted.await(5, TimeUnit.SECONDS),
                    "the blocked receiver did not report being interrupted");
        }

        /**
         * The whole shutdown handshake, end to end, with each half on its own thread and neither
         * touching the other's ends.
         *
         * <p>This is the traffic the migration actually has today, and it is the test that would
         * catch separately created queues in the way it matters: the UI asks to save and stop, the core
         * hears it, does its work, reports {@code STOPPED}, and only then may the front end
         * finish. A break anywhere in that chain leaves one thread waiting forever, which the
         * class timeout turns into a failure rather than a hung build.
         */
        @Test
        void theShutdownHandshakeCompletes() throws Exception {
            Channels channels = Channels.create();
            AtomicReference<UIMessage> coreHeard = new AtomicReference<>();
            AtomicReference<ChannelMessage> uiHeard = new AtomicReference<>();

            Thread core = run("core", () -> {
                UIMessage request = channels.coreChannel().coreReceiver().receive();
                coreHeard.set(request);

                if (request instanceof UIMessage.LifecycleUIMessage(UILifecycleEvent event)
                        && event == UILifecycleEvent.SAVE_AND_STOP) {
                    channels.coreChannel().coreSender().send(
                            new CoreMessage.LifecycleCoreMessage(CoreLifecycleEvent.STOPPED));
                }
            });

            Thread ui = run("ui", () -> {
                channels.uiChannel().uiSender().send(
                        new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP));
                uiHeard.set(channels.uiChannel().uiReceiver().receive());
            });

            core.join(5_000);
            ui.join(5_000);

            assertFalse(core.isAlive(), "the core never finished its half of the handshake");
            assertFalse(ui.isAlive(), "the front end never heard that the core had stopped");

            assertEquals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP),
                    coreHeard.get());
            assertEquals(new CoreMessage.LifecycleCoreMessage(CoreLifecycleEvent.STOPPED),
                    uiHeard.get());
        }
    }
}