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

package uk.co.jackoftradesltd.channel.messages;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.CoreLifecycleEvent;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.data.EventDataBoolean;
import uk.co.jackoftradesltd.channel.messages.data.EventDataGrid;
import uk.co.jackoftradesltd.channel.messages.data.EventDataMessage;
import uk.co.jackoftradesltd.channel.uichannel.UIEntrySpec;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.middle.enums.MessageType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the channel protocol: {@link ChannelMessage} and its two branches,
 * {@link CoreMessage} (what the core sends) and {@link UIMessage} (what the UI sends).
 *
 * <p>These types carry no behaviour, so there is no logic here to catch out. What the tests
 * defend is the <em>shapes</em> of the protocol, which later stages lean on in ways that fail
 * quietly if it drifts:
 *
 * <ul>
 *   <li><b>Sealedness.</b> The receive loops in stages 2 and 3 switch over these interfaces
 *       and rely on the compiler proving the switch exhaustive. That proof only exists while
 *       the hierarchy is sealed, and {@code sealed} is one keyword away from being lost in a
 *       refactor. The permits clauses are pinned here so the loss is loud.</li>
 *   <li><b>Record equality.</b> Every test that asserts "this message reached the channel"
 *       compares messages by value. Records give that for free — but only for as long as they
 *       stay records, and a payload-free message being a singleton-like value is precisely what
 *       makes the shutdown handshake assertable. The exception is a payload record holding an
 *       array, such as {@code EventDataStrings}: arrays compare by identity, so a test has to read
 *       the contents out and compare those.</li>
 *   <li><b>Queue round-trip.</b> The channels are {@code LinkedBlockingQueue}s of
 *       {@link ChannelMessage}, and both branches have to fit through one. That is checked
 *       directly rather than assumed from the type declaration.</li>
 * </ul>
 *
 * @author Rowan Crowther
 */
class ChannelMessageTest {

    /**
     * @param sealedType the sealed interface to read
     * @return the classes the interface permits, as a set so declaration order is not pinned
     */
    private static Set<Class<?>> permitted(Class<?> sealedType) {
        return Set.of(sealedType.getPermittedSubclasses());
    }

    /**
     * @param constants the enum constants to name
     * @return their names as a set
     */
    private static Set<String> names(Enum<?>[] constants) {
        return java.util.Arrays.stream(constants).map(Enum::name).collect(Collectors.toSet());
    }

    /**
     * The protocol root's two branches, one per sender. If a third ever appears, this fails and
     * whoever added it has to decide consciously whether a message that is neither the core's nor
     * the UI's makes sense.
     */
    @Test
    void channelMessageIsSealedOverExactlyTheTwoSenders() {
        assertTrue(ChannelMessage.class.isSealed(), "ChannelMessage must stay sealed - the UI loop's "
                + "exhaustive switch depends on it");

        assertEquals(Set.of(CoreMessage.class, UIMessage.class), permitted(ChannelMessage.class));
    }

    /**
     * The root declares nothing: it is only the type a queue and a switch are written against. A
     * member added here would be a first step back towards one message class with a tag field.
     * C has no counterpart, so the expectation comes from the protocol's design.
     */
    @Test
    void theProtocolRootDeclaresNothing() {
        assertTrue(ChannelMessage.class.isInterface(), "the root must not carry state");
        assertEquals(0, ChannelMessage.class.getDeclaredMethods().length);
        assertEquals(0, ChannelMessage.class.getDeclaredFields().length);
        assertEquals(0, ChannelMessage.class.getDeclaredClasses().length);
    }

    /**
     * Both branches are themselves sealed, so a switch can go a level deeper and still be
     * exhaustive without a default arm.
     */
    @Test
    void bothBranchesAreThemselvesSealed() {
        assertTrue(CoreMessage.class.isSealed(), "CoreMessage must stay sealed");
        assertTrue(UIMessage.class.isSealed(), "UIMessage must stay sealed");
    }

    /**
     * The core's five records: four ways for a game event to carry data, and the lifecycle report.
     * A sixth fails here, so that whoever adds it first asks whether a new payload class would do.
     * C has no counterpart, so the expectation comes from the protocol's design.
     *
     * <p>Method coreMessageIsSealedOverExactlyItsFiveRecords coded on 261225, commented in full on
     * 261225.
     */
    @Test
    void coreMessageIsSealedOverExactlyItsFiveRecords() {
        assertEquals(Set.of(CoreMessage.SimpleCoreMessage.class, CoreMessage.TextCoreMessage.class,
                        CoreMessage.LifecycleCoreMessage.class, CoreMessage.GameEventCoreMessage.class,
                        CoreMessage.TextCoreCategoryMessage.class),
                permitted(CoreMessage.class));
    }

    /**
     * The UI's four records: the lifecycle request, the window-close report, the loaded UI entries
     * and the bare event. A fifth fails here, so that whoever adds it decides which inbox it is for.
     * C has no counterpart, so the expectation comes from the protocol's design.
     *
     * <p>Method uiMessageIsSealedOverExactlyItsFourRecords coded on 261225, commented in full on
     * 261225.
     */
    @Test
    void uiMessageIsSealedOverExactlyItsFourRecords() {
        assertEquals(Set.of(UIMessage.LifecycleUIMessage.class, UIMessage.WindowCloseRequested.class,
                        UIMessage.SimpleUIMessage.class, UIMessage.UIEntriesLoaded.class),
                permitted(UIMessage.class));
    }

    /**
     * Every leaf of the protocol is a record. Anything that is not brings mutable state or
     * identity equality onto a queue shared by two threads.
     */
    @Test
    void everyLeafOfTheProtocolIsARecord() {
        List<Class<?>> leaves = new ArrayList<>();
        leaves.addAll(permitted(CoreMessage.class));
        leaves.addAll(permitted(UIMessage.class));

        assertFalse(leaves.isEmpty(), "the protocol should have at least one message in it");

        for (Class<?> leaf : leaves) {
            assertTrue(leaf.isRecord(), leaf.getSimpleName() + " must be a record - messages crossing "
                    + "a channel are compared by value and must not be mutable");
        }
    }

    /**
     * {@code uiQueue} is the UI thread's single inbox, so it is typed as the protocol root and
     * has to carry both senders' messages. Checked against a real queue rather than inferred from
     * the declaration.
     */
    @Test
    void bothSendersFitThroughOneChannelInOrder() throws InterruptedException {
        LinkedBlockingQueue<ChannelMessage> uiQueue = new LinkedBlockingQueue<>();

        ChannelMessage fromCore = new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT);
        ChannelMessage fromUi = new UIMessage.LifecycleUIMessage(UILifecycleEvent.START);

        uiQueue.put(fromCore);
        uiQueue.put(fromUi);

        assertEquals(fromCore, uiQueue.take());
        assertEquals(fromUi, uiQueue.take());
        assertTrue(uiQueue.isEmpty());
    }

    /**
     * {@code coreQueue}, the core's inbox, is typed to the UI's messages alone, so the core cannot send on it by type.
     * Nothing to assert at runtime — the check is that this compiles with the narrower element
     * type, and would not if {@code UIMessage} stopped being a distinct branch.
     */
    @Test
    void theCoreInboxAcceptsOnlyUiMessages() throws InterruptedException {
        LinkedBlockingQueue<UIMessage> coreQueue = new LinkedBlockingQueue<>();

        coreQueue.put(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP));

        assertEquals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP), coreQueue.take());
    }

    /**
     * Tests for the core's half of the protocol.
     *
     * @author Rowan Crowther
     */
    @Nested
    class CoreMessages {

        @Test
        void aSimpleMessageCarriesItsEventTypeAndNothingElse() {
            CoreMessage.SimpleCoreMessage message = new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_HP);

            assertEquals(GameEventType.EVENT_HP, message.gameEventType());
            assertInstanceOf(CoreMessage.class, message);
            assertInstanceOf(ChannelMessage.class, message);
        }

        /**
         * The point of one record serving many events: the payload-free constants all ride the
         * same shapes, and only the event type tells them apart. If that stopped being true the
         * record count would start tracking game content instead of payload variety.
         */
        @Test
        void simpleMessagesDifferOnlyByEventType() {
            CoreMessage.SimpleCoreMessage hp = new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_HP);
            CoreMessage.SimpleCoreMessage gold = new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_GOLD);

            assertEquals(hp, new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_HP));
            assertNotEquals(hp, gold);
        }

        @Test
        void aTextMessageCarriesItsEventTypeAndText() {
            CoreMessage.TextCoreMessage message =
                    new CoreMessage.TextCoreMessage(GameEventType.EVENT_INITSTATUS, "Initializing arrays...");

            assertEquals(GameEventType.EVENT_INITSTATUS, message.gameEventType());
            assertEquals("Initializing arrays...", message.message());
        }

        /**
         * Same text under a different event is a different message. Worth pinning because the
         * event type is what the UI switches on, and equality that ignored it would let a test
         * pass while the wrong branch ran. Both events carry text in C: {@code EVENT_INITSTATUS}
         * through {@code event_signal_message()} and {@code EVENT_GEN_ROOM_CHOOSE_SUBTYPE} through
         * {@code event_signal_string()}.
         */
        @Test
        void textMessagesAreDistinguishedByEventTypeAsWellAsText() {
            CoreMessage.TextCoreMessage initNote =
                    new CoreMessage.TextCoreMessage(GameEventType.EVENT_INITSTATUS, "same words");
            CoreMessage.TextCoreMessage roomSubtype =
                    new CoreMessage.TextCoreMessage(GameEventType.EVENT_GEN_ROOM_CHOOSE_SUBTYPE, "same words");

            assertNotEquals(initNote, roomSubtype);
        }

        /**
         * The three values C's {@code event_signal_message()} takes: the event, the category and the
         * text.
         *
         * <p>Method aCategoryMessageCarriesItsEventTypeCategoryAndText coded on 261225, commented in
         * full on 261225.
         */
        @Test
        void aCategoryMessageCarriesItsEventTypeCategoryAndText() {
            CoreMessage.TextCoreCategoryMessage message = new CoreMessage.TextCoreCategoryMessage(
                    GameEventType.EVENT_INITSTATUS, MessageType.MSG_BIRTH, "Error reading item");

            assertEquals(GameEventType.EVENT_INITSTATUS, message.gameEventType());
            assertEquals(MessageType.MSG_BIRTH, message.type());
            assertEquals("Error reading item", message.message());
        }

        /**
         * C's {@code splashscreen_note()} draws the same event and text in two ways and chooses by
         * the category alone, so the category must keep two messages apart.
         *
         * <p>Method categoryMessagesAreDistinguishedByCategory coded on 261225, commented in full on
         * 261225.
         */
        @Test
        void categoryMessagesAreDistinguishedByCategory() {
            CoreMessage.TextCoreCategoryMessage savefileNote = new CoreMessage.TextCoreCategoryMessage(
                    GameEventType.EVENT_INITSTATUS, MessageType.MSG_BIRTH, "same words");
            CoreMessage.TextCoreCategoryMessage progressNote = new CoreMessage.TextCoreCategoryMessage(
                    GameEventType.EVENT_INITSTATUS, MessageType.MSG_GENERIC, "same words");

            assertNotEquals(savefileNote, progressNote);
        }

        /**
         * The shutdown sentinel compares equal to any other instance of itself, which is what lets
         * the stage 3 handshake test assert on it without holding the original reference.
         */
        @Test
        void theLifecycleMessageIsComparableByValue() {
            assertEquals(new CoreMessage.LifecycleCoreMessage(CoreLifecycleEvent.STOPPED),
                    new CoreMessage.LifecycleCoreMessage(CoreLifecycleEvent.STOPPED));
        }

        @Test
        void aGameEventMessageCarriesItsEventTypeAndPolymorphicData() {
            CoreMessage.GameEventCoreMessage message =
                    new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_MAP, new EventDataGrid(3, 4));

            assertEquals(GameEventType.EVENT_MAP, message.gameEventType());
            assertEquals(new EventDataGrid(3, 4), message.data());
        }

        /**
         * C tags the union's live member by which {@code type} the handler registered for; here
         * there is no tag, so two messages sharing an event type but carrying data of different
         * runtime types must not collapse into one value — a receiver switching on
         * {@code data()}'s type has to see them apart.
         */
        @Test
        void gameEventMessagesWithTheSameTypeButDifferentDataAreNotEqual() {
            CoreMessage.GameEventCoreMessage asGrid =
                    new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_GEN_ROOM_END, new EventDataGrid(0, 0));
            CoreMessage.GameEventCoreMessage asFlag = new CoreMessage.GameEventCoreMessage(
                    GameEventType.EVENT_GEN_ROOM_END, new EventDataBoolean(true));

            assertNotEquals(asGrid, asFlag);
        }

        @Test
        void gameEventMessagesWithTheSameTypeAndEqualDataAreEqual() {
            CoreMessage.GameEventCoreMessage first =
                    new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_GEN_LEVEL_END, new EventDataBoolean(true));
            CoreMessage.GameEventCoreMessage second =
                    new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_GEN_LEVEL_END, new EventDataBoolean(true));

            assertEquals(first, second);
        }

        /**
         * C's {@code event_signal()} hands its handlers a NULL data pointer, so "no payload" is a
         * real state of an event. The record documents that it refuses nothing here.
         *
         * <p>Method aGameEventMessageDoesNotRefuseAMissingPayload coded on 261225, commented in
         * full on 261225.
         */
        @Test
        void aGameEventMessageDoesNotRefuseAMissingPayload() {
            CoreMessage.GameEventCoreMessage message =
                    new CoreMessage.GameEventCoreMessage(GameEventType.EVENT_MAP, null);

            assertEquals(GameEventType.EVENT_MAP, message.gameEventType());
            assertNull(message.data());
        }

        /**
         * C's {@code event_signal_message()} carries a category beside the text:
         * {@code note()} ({@code savefile.c}) sends {@code MSG_BIRTH} under
         * {@code EVENT_INITSTATUS} and the data load sends 0 under the same event, and
         * {@code splashscreen_note()} draws the two differently. A game event message holding an
         * {@link EventDataMessage} must keep them apart.
         *
         * <p>Method aGameEventMessageCanCarryTheCategoryOfAStatusNote coded on 261225, commented
         * in full on 261225.
         */
        @Test
        void aGameEventMessageCanCarryTheCategoryOfAStatusNote() {
            CoreMessage.GameEventCoreMessage birthNote = new CoreMessage.GameEventCoreMessage(
                    GameEventType.EVENT_INITSTATUS, new EventDataMessage(MessageType.MSG_BIRTH, "same words"));
            CoreMessage.GameEventCoreMessage loadNote = new CoreMessage.GameEventCoreMessage(
                    GameEventType.EVENT_INITSTATUS, new EventDataMessage(MessageType.MSG_GENERIC, "same words"));

            assertNotEquals(birthNote, loadNote);
            assertEquals(MessageType.MSG_BIRTH,
                    assertInstanceOf(EventDataMessage.class, birthNote.data()).type());
        }
    }

    /**
     * Tests for the UI's half of the protocol.
     *
     * @author Rowan Crowther
     */
    @Nested
    class UiMessages {

        /**
         * Start and save-and-stop share one record and are told apart by the enum inside it, which
         * is the same construction the core's lifecycle uses.
         */
        @Test
        void startAndSaveAndStopAreOneRecordDistinguishedByTheirEvent() {
            UIMessage.LifecycleUIMessage start = new UIMessage.LifecycleUIMessage(UILifecycleEvent.START);
            UIMessage.LifecycleUIMessage stop = new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP);

            assertEquals(UILifecycleEvent.START, start.event());
            assertEquals(UILifecycleEvent.SAVE_AND_STOP, stop.event());
            assertNotEquals(start, stop);
            assertEquals(start, new UIMessage.LifecycleUIMessage(UILifecycleEvent.START));
        }

        /**
         * The two halves' lifecycle vocabularies are separate enums, so neither end can name a
         * signal it has no business sending. This is a compile-time property; the test records the
         * intent so that merging them reads as the decision it would be.
         */
        @Test
        void eachHalfHasItsOwnLifecycleVocabulary() {
            Set<String> uiEvents = names(UILifecycleEvent.values());
            Set<String> coreEvents = names(CoreLifecycleEvent.values());

            assertEquals(Set.of("START", "SAVE_AND_STOP"), uiEvents);
            assertEquals(Set.of("STOPPED"), coreEvents);
            assertTrue(java.util.Collections.disjoint(uiEvents, coreEvents),
                    "neither half should be able to send the other's lifecycle signals");
        }

        /**
         * The window-close report carries no fields at all, so every instance must compare equal
         * to every other - that is what lets a receiver assert on it without holding the original
         * reference the EDT posted.
         */
        @Test
        void theWindowCloseRequestIsAnEmptyRecordComparableByValue() {
            UIMessage.WindowCloseRequested first = new UIMessage.WindowCloseRequested();
            UIMessage.WindowCloseRequested second = new UIMessage.WindowCloseRequested();

            assertEquals(first, second);
            assertInstanceOf(UIMessage.class, first);
            assertInstanceOf(ChannelMessage.class, first);
        }

        /**
         * The report carries nothing across the threads: no window, no event object. C's
         * {@code WM_CLOSE} case in {@code main-win.c} acts on the spot with the handle it was
         * given; here only the fact of the close may cross.
         *
         * <p>Method theWindowCloseRequestDeclaresNoComponents coded on 261225, commented in full on
         * 261225.
         */
        @Test
        void theWindowCloseRequestDeclaresNoComponents() {
            assertEquals(0, UIMessage.WindowCloseRequested.class.getRecordComponents().length);
        }

        /**
         * {@link UIMessage.SimpleUIMessage} is {@link CoreMessage.SimpleCoreMessage}'s counterpart
         * for the UI's own occasions - same shapes, opposite sender - so it is held to the same
         * "carries the event type and nothing else" contract.
         */
        @Test
        void aSimpleUiMessageCarriesItsEventTypeAndNothingElse() {
            UIMessage.SimpleUIMessage message = new UIMessage.SimpleUIMessage(GameEventType.EVENT_ENTER_INIT);

            assertEquals(GameEventType.EVENT_ENTER_INIT, message.type());
            assertInstanceOf(UIMessage.class, message);
            assertInstanceOf(ChannelMessage.class, message);
        }

        @Test
        void simpleUiMessagesDifferOnlyByEventType() {
            UIMessage.SimpleUIMessage enterInit = new UIMessage.SimpleUIMessage(GameEventType.EVENT_ENTER_INIT);
            UIMessage.SimpleUIMessage leaveInit = new UIMessage.SimpleUIMessage(GameEventType.EVENT_LEAVE_INIT);

            assertEquals(enterInit, new UIMessage.SimpleUIMessage(GameEventType.EVENT_ENTER_INIT));
            assertNotEquals(enterInit, leaveInit);
        }

        /**
         * The specs arrive in the order they were sent, which is the UI registry's, and two messages
         * built separately from the same values are equal. Order counts towards that equality.
         * C has no counterpart, so the expectation comes from the record's documented contract.
         *
         * <p>Method theLoadedEntriesKeepTheirOrderAndCompareByValue coded on 261225, commented in
         * full on 261225.
         */
        @Test
        void theLoadedEntriesKeepTheirOrderAndCompareByValue() {
            UIMessage.UIEntriesLoaded loaded =
                    new UIMessage.UIEntriesLoaded(List.of(spec("first"), spec("second")));

            assertEquals(List.of("first", "second"),
                    loaded.entrySpecs().stream().map(UIEntrySpec::entryName).toList());
            assertEquals(loaded, new UIMessage.UIEntriesLoaded(List.of(spec("first"), spec("second"))));
            assertNotEquals(loaded, new UIMessage.UIEntriesLoaded(List.of(spec("second"), spec("first"))));
        }

        /**
         * Builds a spec with its own flag set, so equality cannot pass by shared identity.
         *
         * <p>Method spec coded on 261225, commented in full on 261225.
         *
         * @param name the entry's name
         * @return a new spec of that name, combining by {@code ADD}
         */
        private UIEntrySpec spec(String name) {
            return new UIEntrySpec(name, CombinerName.ADD,
                    new Flag<>(ChannelEntryFlag.class, ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX));
        }
    }
}