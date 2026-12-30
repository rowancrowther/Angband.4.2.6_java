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

package uk.co.jackoftradesltd.frontend.inputfromuser;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import uk.co.jackoftradesltd.channel.Channels;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;
import uk.co.jackoftradesltd.channel.enums.CoreLifecycleEvent;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.messages.data.*;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.uichannel.UIEntrySpec;
import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.ui.RedrawRouter;
import uk.co.jackoftradesltd.frontend.ui.SidebarModel;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Stage 3's UI half: {@link UILoop} as the thread that turns window events into requests the core
 * understands, and the core's reply into a closed window.
 *
 * <p>Two things are under test here, and they are different in kind. The first is a
 * <b>translation</b> - a {@code WindowCloseRequested} in, a {@code SAVE_AND_STOP} out - which is
 * pure message handling and needs no Swing at all. The second is the <b>ending</b>: on
 * {@code STOPPED} the loop must dispose the windows on the event dispatch thread and then return,
 * so the thread finishes rather than being killed. That one is about which thread runs what, so it
 * is asserted by recording the thread the disposal happened on.
 *
 * <p><b>The loop is run on a real thread throughout,</b> because "and then the thread ends" is
 * half of what stage 3 claims. A test that called {@code loop()} inline could assert what it sends
 * but never that it stops - and stopping is the part that used to be done by killing the thread.
 * Every test carries a timeout, so a loop that fails to end fails the build rather than hanging
 * it.
 *
 * <p><b>Where {@code SwingUI} is needed it is subclassed, not mocked.</b> {@link RecordingSwingUI}
 * overrides {@code closeDown} to note that it was called and on which thread, which keeps the real
 * constructor - and so the real window - out of the assertions while still exercising the call the
 * loop actually makes. Building any {@code SwingUI} means building a {@code JFrame}, so those
 * tests are skipped on a headless machine; the translation tests are not, and pass a {@code null}
 * front end deliberately, since an arm that touched it would then fail loudly rather than quietly
 * passing.
 *
 * <p>Class UILoopTest coded before 260916, commented in full on 260916, updated on 261230 with the
 * data-load arm and the rest of the redraw arms.
 *
 * @author Rowan Crowther
 */
@Timeout(value = 10, unit = TimeUnit.SECONDS)
class UILoopTest {

    /**
     * How long to wait before concluding that the loop is not going to do something.
     */
    private static final long NOT_COMING_MILLIS = 250;

    /**
     * How long to give a thread that should be finishing.
     */
    private static final long SHOULD_FINISH_MILLIS = 5_000;
    /**
     * Whatever the loop threw, if anything - the loop's failures happen on another thread, so they
     * have to be caught there and re-examined here.
     */
    private final AtomicReference<Throwable> uiFailure = new AtomicReference<>();
    /**
     * A fresh pair of queues per test, so nothing one test leaves unread reaches the next.
     */
    private Channels channels;
    /**
     * The loop under test, running on its own thread; joined and cleaned up after each test.
     */
    private Thread uiThread;

    /**
     * Skips a test on a machine with no display, where no {@code JFrame} can be built.
     */
    private static void requireADisplay() {
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: constructing SwingUI builds a JFrame");
    }

    @BeforeEach
    void setUp() {
        channels = Channels.create();
    }

    /**
     * Stops the loop's thread however the test left it, so a test that fails mid-handshake does
     * not leave a thread blocked on a queue for the rest of the run.
     */
    @AfterEach
    void tearDown() throws InterruptedException {
        if (uiThread != null && uiThread.isAlive()) {
            uiThread.interrupt();
            uiThread.join(SHOULD_FINISH_MILLIS);
        }
    }

    /**
     * Starts the loop on its own thread, catching anything it throws.
     *
     * @param swingUI the front end the loop paints and closes through
     * @return the running thread
     */
    private Thread startLoop(SwingUI swingUI) {
        Screen screen = new Screen(new CellGrid(24, 80), new ArrayList<>());
        UILoop loop = new UILoop(channels.uiChannel(), swingUI, screen);

        uiThread = new Thread(loop::loop, "angband-display-under-test");
        uiThread.setUncaughtExceptionHandler((thread, thrown) -> uiFailure.set(thrown));
        uiThread.start();

        return uiThread;
    }

    /**
     * The EDT's part: post a close request the way the window listener does.
     */
    private void clickTheCloseButton() {
        channels.edtChannel().edtSender().send(new UIMessage.WindowCloseRequested());
    }

    /**
     * The core's part: reply that it has finished.
     */
    private void coreReportsStopped() {
        channels.coreChannel().coreSender()
                .send(new CoreMessage.LifecycleCoreMessage(CoreLifecycleEvent.STOPPED));
    }

    /**
     * Returns once the loop has dealt with everything sent before this call.
     *
     * <p>The inbox is read in order, so a close request goes in behind the messages under test and
     * its {@code SAVE_AND_STOP} comes back only when they are done. Taking that reply off a queue
     * is also what makes the loop's writes to {@link SidebarModel}'s plain static fields visible to
     * this thread, which a sleep would not promise.
     *
     * <p>Function waitForTheLoopToCatchUp coded on 261230, commented in full on 261230.
     */
    private void waitForTheLoopToCatchUp() throws InterruptedException {
        clickTheCloseButton();

        assertEquals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP),
                channels.coreChannel().coreReceiver().receive());
    }

    /**
     * A front end that records the shutdown call instead of performing it.
     *
     * <p>Subclassing rather than standing in for {@code SwingUI} wholesale is what keeps this
     * honest: the loop calls the real method signature on a real instance, so a rename or a
     * changed contract breaks the test rather than sliding past it. The constructor still builds a
     * window, which is why every user of this class checks for a display first.
     *
     * @author Rowan Crowther
     */
    private static class RecordingSwingUI extends SwingUI {

        /**
         * Released once the disposal has run, since it happens on the EDT and not inline.
         */
        private final CountDownLatch closed = new CountDownLatch(1);

        /**
         * Whether the disposal ran on the event dispatch thread, as Swing requires.
         */
        private final AtomicBoolean closedOnTheEdt = new AtomicBoolean();

        RecordingSwingUI() {
            super(null, null, null);
        }

        @Override
        public void closeDown() {
            closedOnTheEdt.set(SwingUtilities.isEventDispatchThread());
            closed.countDown();
        }

        /**
         * @return whether the windows were disposed within the timeout
         */
        boolean awaitClose() throws InterruptedException {
            return closed.await(SHOULD_FINISH_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * The one job the EDT is not allowed to do itself.
     *
     * @author Rowan Crowther
     */
    @Nested
    class TranslatingWindowEvents {

        /**
         * A close click becomes a save-and-stop request to the core. This is the whole reason the
         * EDT posts a message rather than acting: the decision is taken here, on a thread that is
         * allowed to wait for an answer.
         */
        @Test
        void aCloseRequestBecomesSaveAndStop() throws Exception {
            startLoop(null);

            clickTheCloseButton();

            assertEquals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP),
                    channels.coreChannel().coreReceiver().receive());
        }

        /**
         * The request goes to the core's inbox, not back onto the loop's own. Sending it to the
         * wrong queue would be a loop that reads its own message, translates it again, and spins -
         * so this is worth pinning even though the previous test would also fail.
         */
        @Test
        void theRequestDoesNotComeBackRound() throws Exception {
            startLoop(null);

            clickTheCloseButton();
            channels.coreChannel().coreReceiver().receive();

            Thread.sleep(NOT_COMING_MILLIS);

            assertNull(uiFailure.get(), "the loop saw its own message come back");
            assertTrue(uiThread.isAlive(), "the loop should still be waiting for the core's reply");
        }

        /**
         * Translating is not stopping. The loop must go on serving the core until the core says it
         * has finished - the window stays up and painting while the save runs.
         */
        @Test
        void theLoopKeepsRunningAfterTheRequest() throws Exception {
            startLoop(null);

            clickTheCloseButton();
            channels.coreChannel().coreReceiver().receive();

            assertTrue(uiThread.isAlive(), "the loop stopped before the core had replied");
        }
    }

    /**
     * The end of the handshake, which is also the end of the thread.
     *
     * @author Rowan Crowther
     */
    @Nested
    class EndingOnStopped {

        /**
         * {@code STOPPED} disposes the windows and ends the loop. Both halves matter: a loop that
         * disposed but kept running would leave a non-daemon thread holding the JVM open with
         * nothing on screen, which looks exactly like a hang.
         */
        @Test
        void stoppedDisposesTheWindowsAndEndsTheLoop() throws Exception {
            requireADisplay();
            RecordingSwingUI swingUI = new RecordingSwingUI();

            Thread ui = startLoop(swingUI);
            coreReportsStopped();

            assertTrue(swingUI.awaitClose(), "the windows were never disposed");
            ui.join(SHOULD_FINISH_MILLIS);

            assertFalse(ui.isAlive(), "the loop did not end after the core reported STOPPED");
            assertNull(uiFailure.get(), "the loop failed on its way out");
        }

        /**
         * The disposal happens on the event dispatch thread. It is a Swing call made from a thread
         * that is not the EDT, so the {@code invokeLater} is not a nicety - without it this is a
         * race that will mostly work, which is the worst kind.
         */
        @Test
        void theDisposalHappensOnTheEdt() throws Exception {
            requireADisplay();
            RecordingSwingUI swingUI = new RecordingSwingUI();

            startLoop(swingUI);
            coreReportsStopped();

            assertTrue(swingUI.awaitClose(), "the windows were never disposed");
            assertTrue(swingUI.closedOnTheEdt.get(),
                    "closeDown must be hopped onto the EDT, not called on the UI thread");
        }

        /**
         * The whole exchange in the order it really happens: the player clicks, the loop asks, a
         * stand-in core answers, the loop closes down and finishes.
         *
         * <p>This is the test that would catch the handshake being wired up backwards - each half
         * of it can pass alone while the two do not meet.
         */
        @Test
        void theFullHandshakeFromClickToClosedWindow() throws Exception {
            requireADisplay();
            RecordingSwingUI swingUI = new RecordingSwingUI();

            Thread ui = startLoop(swingUI);
            clickTheCloseButton();

            UIMessage request = channels.coreChannel().coreReceiver().receive();
            assertEquals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP), request);

            coreReportsStopped();

            assertTrue(swingUI.awaitClose(), "the windows were never disposed");
            ui.join(SHOULD_FINISH_MILLIS);
            assertFalse(ui.isAlive(), "the UI thread outlived the handshake");
        }

        /**
         * The core may say {@code STOPPED} without having been asked - a fatal error core-side
         * would arrive that way. The loop shuts down all the same rather than waiting for a
         * request it will never see.
         */
        @Test
        void stoppedIsObeyedEvenWithoutACloseRequest() throws Exception {
            requireADisplay();
            RecordingSwingUI swingUI = new RecordingSwingUI();

            Thread ui = startLoop(swingUI);
            coreReportsStopped();
            ui.join(SHOULD_FINISH_MILLIS);

            assertFalse(ui.isAlive(), "an unprompted STOPPED should still end the loop");
        }
    }

    /**
     * The paths that are not a shutdown, kept distinct from the paths that are.
     *
     * @author Rowan Crowther
     */
    @Nested
    class FailureAndOtherTraffic {

        /**
         * Game traffic does not end the loop. Obvious, and worth a test only because the switch
         * gained two arms that do: a mis-placed {@code return} would turn the first painted
         * message into a shutdown.
         */
        @Test
        void ordinaryCoreTrafficLeavesTheLoopRunning() throws Exception {
            startLoop(null);

            channels.coreChannel().coreSender()
                    .send(new CoreMessage.TextCoreMessage(GameEventType.EVENT_INITSTATUS, "note"));
            Thread.sleep(NOT_COMING_MILLIS);

            assertTrue(uiThread.isAlive(), "a progress note must not end the loop");
        }

        /**
         * A UI message that is not the close request has been posted to the wrong queue, and the
         * loop says so loudly. Only this half sends {@code UIMessage}s, so one arriving here is a
         * wiring mistake, and nothing else reads this queue - stay quiet and the message is simply
         * gone.
         */
        @Test
        void aMisroutedUiMessageIsRejected() throws Exception {
            startLoop(null);

            channels.edtChannel().edtSender()
                    .send(new UIMessage.LifecycleUIMessage(UILifecycleEvent.START));
            uiThread.join(SHOULD_FINISH_MILLIS);

            assertFalse(uiThread.isAlive(), "the loop carried on after a misrouted message");
            RuntimeException thrown = assertInstanceOf(RuntimeException.class, uiFailure.get(),
                    "a message on the wrong queue must not be swallowed");
            assertTrue(thrown.getMessage() != null && thrown.getMessage().contains("UI inbox"),
                    "the loop must refuse the message by name, not trip over it: " + thrown);
        }

        /**
         * An interrupt ends the loop, but is not a shutdown: nothing interrupts this thread in
         * normal running, so reaching that path means something has gone wrong, and the windows
         * are deliberately left alone rather than being disposed as though the core had finished
         * cleanly.
         */
        @Test
        void anInterruptEndsTheLoopWithoutDisposingAnything() throws Exception {
            requireADisplay();
            RecordingSwingUI swingUI = new RecordingSwingUI();

            Thread ui = startLoop(swingUI);
            Thread.sleep(NOT_COMING_MILLIS);
            ui.interrupt();
            ui.join(SHOULD_FINISH_MILLIS);

            assertFalse(ui.isAlive(), "an interrupted loop should end");
            assertFalse(swingUI.closed.await(NOT_COMING_MILLIS, TimeUnit.MILLISECONDS),
                    "an interrupt is a failure, not a clean shutdown: nothing should be disposed");
        }
    }

    /**
     * Messages that paint nothing and end nothing. The front end is {@code null} throughout, so an
     * arm that painted or closed anything would fail the loop.
     *
     * <p>Class TrafficThatDoesNotPaint coded on 261230, commented in full on 261230.
     *
     * @author Rowan Crowther
     */
    @Nested
    class TrafficThatDoesNotPaint {

        /**
         * Sends one message and checks that the loop dealt with it and carried on.
         *
         * <p>Function assertTheLoopSurvives coded on 261230, commented in full on 261230.
         *
         * @param message the core's message
         */
        private void assertTheLoopSurvives(CoreMessage message) throws Exception {
            startLoop(null);

            channels.coreChannel().coreSender().send(message);
            waitForTheLoopToCatchUp();

            assertNull(uiFailure.get(), "the loop failed on " + message);
            assertTrue(uiThread.isAlive(), "the loop ended on " + message);
        }

        /**
         * The changes of phase C subscribes to in {@code ui-display.c} and {@code ui-birth.c}. Their
         * bodies are stubs, so this pins only that each one is dispatched without ending the loop.
         *
         * <p>Function aChangeOfPhaseLeavesTheLoopRunning coded on 261230, commented in full on
         * 261230.
         */
        @ParameterizedTest
        @EnumSource(value = GameEventType.class, names = {"EVENT_LEAVE_INIT", "EVENT_ENTER_GAME",
                "EVENT_LEAVE_GAME", "EVENT_ENTER_WORLD", "EVENT_LEAVE_WORLD", "EVENT_LEAVE_BIRTH",
                "EVENT_MAP"})
        void aChangeOfPhaseLeavesTheLoopRunning(GameEventType event) throws Exception {
            assertTheLoopSurvives(new CoreMessage.SimpleCoreMessage(event));
        }

        /**
         * The start of character creation, with the quickstart flag C's
         * {@code ui_enter_birthscreen()} ({@code [C] ui-birth.c}) reads, and an event no arm wants.
         *
         * <p>Function aGameEventWithNoDrawingLeavesTheLoopRunning coded on 261230, commented in
         * full on 261230.
         */
        @ParameterizedTest
        @EnumSource(value = GameEventType.class, names = {"EVENT_ENTER_BIRTH", "EVENT_MAP"})
        void aGameEventWithNoDrawingLeavesTheLoopRunning(GameEventType event) throws Exception {
            assertTheLoopSurvives(
                    new CoreMessage.GameEventCoreMessage(event, new EventDataBoolean(true)));
        }

        /**
         * Only {@code EVENT_INITSTATUS} carries a note for the title screen: C's
         * {@code splashscreen_note} is added for that event alone.
         *
         * <p>Function aNoteUnderAnotherEventIsIgnored coded on 261230, commented in full on 261230.
         */
        @Test
        void aNoteUnderAnotherEventIsIgnored() throws Exception {
            assertTheLoopSurvives(
                    new CoreMessage.TextCoreMessage(GameEventType.EVENT_MESSAGE, "note"));
        }

        /**
         * The savefile note is parked ({@code docs/Parked.md}): its arm is empty, and must stay
         * harmless until savefile loading sends one.
         *
         * <p>Function aCategorizedNoteIsIgnoredForNow coded on 261230, commented in full on 261230.
         */
        @Test
        void aCategorizedNoteIsIgnoredForNow() throws Exception {
            assertTheLoopSurvives(new CoreMessage.TextCoreCategoryMessage(
                    GameEventType.EVENT_INITSTATUS, MessageType.MSG_BIRTH, "note"));
        }
    }

    /**
     * The one arm of the switch that writes into shared UI state rather than acting through
     * {@code swingUI} or {@code screen} - a {@code GameEventCoreMessage} carrying redraw data has
     * to reach the model it belongs in, not just be received and discarded.
     *
     * @author Rowan Crowther
     */
    @Nested
    class RoutingGameEvents {

        /**
         * Every {@link SidebarModel} field as it was before the test, arrays copied, so that it can
         * be put back afterwards. The model is static and shared by the whole test run. Reflection
         * is used because its setters are package-private to
         * {@code uk.co.jackoftradesltd.frontend.ui}.
         *
         * <p>Field savedModel coded on 261230, commented in full on 261230.
         */
        private final Map<Field, Object> savedModel = new LinkedHashMap<>();

        /**
         * One row per redraw arm the two tests below do not cover: the event, a payload of the
         * shape its {@link RedrawRouter} method accepts, the values that should land, and how to
         * read them back. Which event goes with which value is C's {@code side_handlers} table
         * ({@code [C] ui-display.c}), for example {@code EVENT_GOLD} with {@code prt_gold}.
         * {@code EVENT_PLAYER_NAME} has no row there, as the name is on the character sheet only.
         *
         * <p>Several arms share a payload shape, so each row reads the fields only its own arm
         * writes. Two crossed arms therefore fail both of their rows.
         *
         * <p>Function redrawArms coded on 261230, commented in full on 261230.
         *
         * @return the event, payload, expected values and reader for each arm
         */
        static Stream<Arguments> redrawArms() {
            AngbandDisplayCharacter[] equippy = {
                    new AngbandDisplayCharacter('|', ColourEnum.COLOUR_WHITE)};

            return Stream.of(
                    arm(GameEventType.EVENT_RACE_CLASS,
                            new EventDataStrings("Half-Troll", "Blackguard", "true"),
                            List.of("Half-Troll", "Blackguard", true),
                            () -> List.of(SidebarModel.getRaceName(), SidebarModel.getClassName(),
                                    SidebarModel.isPlayerIsShapechanged())),
                    arm(GameEventType.EVENT_PLAYERTITLE,
                            new EventDataStrings("Runt", "true", "true", "fox"),
                            List.of("Runt", true, true, "fox"),
                            () -> List.of(SidebarModel.getTitle(), SidebarModel.isWizard(),
                                    SidebarModel.isTotalWinner(), SidebarModel.getShapeName())),
                    arm(GameEventType.EVENT_PLAYER_NAME,
                            new EventDataString("Grip the Tester"),
                            List.of("Grip the Tester"),
                            () -> List.of(SidebarModel.getName())),
                    arm(GameEventType.EVENT_PLAYERLEVEL,
                            new EventDataStat(23, 29),
                            List.of(23, 29),
                            () -> List.of(SidebarModel.getLevel(), SidebarModel.getMaxLevel())),
                    arm(GameEventType.EVENT_EXPERIENCE,
                            new EventDataLongStat(12_345L, 67_890L),
                            List.of(12_345L, 67_890L),
                            () -> List.of(SidebarModel.getExperience(), SidebarModel.getMaxXp())),
                    arm(GameEventType.EVENT_GOLD,
                            new EventDataLong(54_321L),
                            List.of(54_321L),
                            () -> List.of(SidebarModel.getGold())),
                    arm(GameEventType.EVENT_EQUIPMENT,
                            new EventDataColourString(equippy),
                            List.of(List.of(equippy)),
                            () -> List.of(List.of(SidebarModel.getEquippyString()))),
                    arm(GameEventType.EVENT_STATS,
                            new EventDataFullStat(3, 14, 17, 16),
                            List.of(14, 17, 16),
                            () -> List.of(SidebarModel.getCurrentStat(3), SidebarModel.getMaxStat(3),
                                    SidebarModel.getUseStat(3))),
                    arm(GameEventType.EVENT_AC,
                            new EventDataStat(41, 37),
                            List.of(41, 37),
                            () -> List.of(SidebarModel.getBaseAc(), SidebarModel.getToAc())),
                    arm(GameEventType.EVENT_MONSTERHEALTH,
                            new EventDataMonsterInfo(31, 83, true, true, true, false,
                                    false, false, false, false, false, false),
                            List.of(31, 83, true, true, true),
                            () -> List.of(SidebarModel.getMonHealth(), SidebarModel.getMonMaxHealth(),
                                    SidebarModel.monExists(), SidebarModel.isMonVisible(),
                                    SidebarModel.isMonFeared())),
                    arm(GameEventType.EVENT_PLAYERSPEED,
                            new EventDataPlayerSpeed(127, true),
                            List.of(127, true),
                            () -> List.of(SidebarModel.getPlayerSpeed(),
                                    SidebarModel.getPlayerEffectiveSpeed())),
                    arm(GameEventType.EVENT_DUNGEONLEVEL,
                            new EventDataInt(43),
                            List.of(43),
                            () -> List.of(SidebarModel.getPlayerDepth())));
        }

        /**
         * Builds one row for {@link #redrawArms()}, so the compiler checks the four columns.
         *
         * <p>Function arm coded on 261230, commented in full on 261230.
         */
        private static Arguments arm(GameEventType event, GameEventData payload,
                                     List<?> expected, Supplier<List<?>> modelValues) {
            return Arguments.of(event, payload, expected, modelValues);
        }

        @BeforeEach
        void saveSidebarModel() throws IllegalAccessException {
            for (Field field : SidebarModel.class.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers()))
                    continue;
                field.setAccessible(true);
                Object value = field.get(null);
                savedModel.put(field, value instanceof int[] stats ? stats.clone() : value);
            }
        }

        @AfterEach
        void restoreSidebarModel() throws IllegalAccessException {
            for (Map.Entry<Field, Object> saved : savedModel.entrySet()) {
                saved.getKey().set(null, saved.getValue());
            }
        }

        /**
         * Each remaining redraw event reaches the model fields that belong to it. The routing
         * methods themselves are {@code RedrawRouterTest}'s business; this is about which arm of
         * the loop calls which of them.
         *
         * <p>Function aRedrawEventWritesItsOwnModelFields coded on 261230, commented in full on
         * 261230.
         */
        @ParameterizedTest(name = "{0}")
        @MethodSource("redrawArms")
        void aRedrawEventWritesItsOwnModelFields(GameEventType event, GameEventData payload,
                                                 List<?> expected, Supplier<List<?>> modelValues)
                throws Exception {
            startLoop(null);

            channels.coreChannel().coreSender()
                    .send(new CoreMessage.GameEventCoreMessage(event, payload));
            waitForTheLoopToCatchUp();

            assertEquals(expected, modelValues.get(), event + " went to the wrong place");
        }

        /**
         * An {@code EVENT_HP} message's current/maximum pair lands in {@link SidebarModel} in the
         * same order C's {@code get_panel_topleft} ({@code [C] ui-player.c}) reads
         * {@code player->chp} then {@code player->mhp} - distinct values on each side, so a router
         * that swapped them would be caught rather than passing by coincidence.
         */
        @Test
        void anEventHpMessageWritesIntoTheSidebarModel() throws Exception {
            startLoop(null);

            channels.coreChannel().coreSender().send(new CoreMessage.GameEventCoreMessage(
                    GameEventType.EVENT_HP, new EventDataStat(7, 99)));
            Thread.sleep(NOT_COMING_MILLIS);

            assertEquals(7, SidebarModel.getCurrentHP(), "current HP");
            assertEquals(99, SidebarModel.getMaxHP(), "max HP");
            assertTrue(uiThread.isAlive(), "an EVENT_HP message must not end the loop");
        }

        /**
         * An {@code EVENT_MANA} message's current/maximum pair lands in {@link SidebarModel} in
         * the same order C's {@code get_panel_topleft} ({@code [C] ui-player.c}) reads
         * {@code player->csp} then {@code player->msp} - the same shape as
         * {@link #anEventHpMessageWritesIntoTheSidebarModel()}, for mana rather than hit points.
         */
        @Test
        void anEventManaMessageWritesIntoTheSidebarModel() throws Exception {
            startLoop(null);

            channels.coreChannel().coreSender().send(new CoreMessage.GameEventCoreMessage(
                    GameEventType.EVENT_MANA, new EventDataStat(4, 20)));
            Thread.sleep(NOT_COMING_MILLIS);

            assertEquals(4, SidebarModel.getCurrentSP(), "current SP");
            assertEquals(20, SidebarModel.getMaxSP(), "max SP");
            assertTrue(uiThread.isAlive(), "an EVENT_MANA message must not end the loop");
        }
    }

    /**
     * The {@code EVENT_ENTER_INIT} arm when nothing is wrong: the title screen goes up, the UI entry
     * files are loaded, and the core is sent the entries it is waiting for. The port of C's
     * {@code show_splashscreen()} ({@code [C] ui-display.c}), plus the two UI entry parsers that C
     * runs from {@code init_arrays()} ({@code [C] init.c}).
     *
     * <p>These run against the shipped {@code lib} files and a real window, which is built but
     * never shown, so they are skipped on a machine with no display.
     *
     * <p>Class StartingTheDataLoad coded on 261230, commented in full on 261230.
     *
     * @author Rowan Crowther
     */
    @Nested
    class StartingTheDataLoad {

        /**
         * {@link UIRegistry}'s two lists before the test, which the load replaces. Read by
         * reflection because the getters throw when nothing has been loaded yet.
         *
         * <p>Field savedRegistry coded on 261230, commented in full on 261230.
         */
        private final Map<Field, Object> savedRegistry = new LinkedHashMap<>();

        /**
         * The front end the loop paints through, with the character grid that
         * {@code SwingUI.init} would have added.
         *
         * <p>Field swingUI coded on 261230, commented in full on 261230.
         */
        private RecordingSwingUI swingUI;

        @BeforeEach
        void saveRegistryAndBuildTheWindow() throws Exception {
            requireADisplay();

            for (String name : List.of("uiEntries", "uiEntryRenderers")) {
                Field field = UIRegistry.class.getDeclaredField(name);
                field.setAccessible(true);
                savedRegistry.put(field, field.get(null));
            }

            swingUI = new RecordingSwingUI();
            swingUI.getActiveWindow().add(new SwingUI.JPanelArea());
        }

        @AfterEach
        void restoreRegistry() throws IllegalAccessException {
            for (Map.Entry<Field, Object> saved : savedRegistry.entrySet()) {
                saved.getKey().set(null, saved.getValue());
            }
        }

        /**
         * The core's part: signal that the data load has started.
         *
         * <p>Function coreStartsTheLoad coded on 261230, commented in full on 261230.
         */
        private void coreStartsTheLoad() {
            channels.coreChannel().coreSender()
                    .send(new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT));
        }

        /**
         * One row of what the window is showing, once every paint queued so far has run. Read from
         * the window's own grid, not the loop's {@code Screen}, so a write that was never flushed
         * to the window does not count.
         *
         * <p>Function shownRow coded on 261230, commented in full on 261230.
         *
         * @param row the row to read, from 0
         * @return its 80 characters, with a space for each cell nothing has written to
         */
        private String shownRow(int row) throws Exception {
            Field field = SwingUI.JPanelArea.class.getDeclaredField("display");
            field.setAccessible(true);
            StringBuilder text = new StringBuilder();

            SwingUtilities.invokeAndWait(() -> {
                try {
                    AngbandDisplayCharacter[][] display =
                            (AngbandDisplayCharacter[][]) field.get(swingUI.getActiveWindow().getArea());
                    for (AngbandDisplayCharacter cell : display[row]) {
                        text.appendCodePoint(cell == null ? ' ' : cell.getCharacter());
                    }
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            });

            return text.toString();
        }

        /**
         * The names the two data files should produce. A record with no {@code parameter:} line
         * gives one entry under its own name. One with {@code parameter:stat} gives an entry for
         * each stat instead, named {@code name<STR>} and so on, as {@code hatch_last_embryo()}
         * ({@code [C] ui-entry.c}) does. {@code parameter:element} works the same way, and is left
         * out here because the file also names thirteen of those entries itself.
         *
         * <p>Function namesInTheDataFiles coded on 261230, commented in full on 261230.
         *
         * @return every entry name that can be read straight off the files
         */
        private Set<String> namesInTheDataFiles() throws Exception {
            Set<String> names = new HashSet<>();

            for (String file : List.of("ui_entry_base.txt", "ui_entry.txt")) {
                String name = null;
                for (String line : Files.readAllLines(
                        Path.of(AngbandDirs.ANGBAND_DIRS.GAMEDATA.getPath() + file))) {
                    if (line.startsWith("name:")) {
                        name = line.substring("name:".length());
                        names.add(name);
                    } else if (line.startsWith("parameter:")) {
                        names.remove(name);
                        if (line.equals("parameter:stat")) {
                            for (String stat : List.of("STR", "INT", "WIS", "DEX", "CON")) {
                                names.add(name + "<" + stat + ">");
                            }
                        }
                    }
                }
            }

            return names;
        }

        /**
         * The core is sent the loaded entries. {@code GameConstants.init} blocks until this message
         * arrives, so losing it would hang the game on the title screen.
         *
         * <p>Function theLoadedEntriesAreSentToTheCore coded on 261230, commented in full on
         * 261230.
         */
        @Test
        void theLoadedEntriesAreSentToTheCore() throws Exception {
            startLoop(swingUI);

            coreStartsTheLoad();

            UIMessage.UIEntriesLoaded loaded = assertInstanceOf(UIMessage.UIEntriesLoaded.class,
                    channels.coreChannel().coreReceiver().receive());
            Set<String> sent = new HashSet<>();
            for (UIEntrySpec spec : loaded.entrySpecs()) {
                assertTrue(sent.add(spec.entryName()), spec.entryName() + " was sent twice");
            }

            Set<String> missing = namesInTheDataFiles();
            assertFalse(missing.isEmpty(), "the data files gave no names to check");
            missing.removeAll(sent);
            assertEquals(Set.of(), missing, "entries in the data files that never reached the core");
            assertFalse(sent.contains("stat_mod_ui_compact_0"),
                    "a parameterized record is replaced by its entries, not sent as well");
        }

        /**
         * The title screen is on the window. The website is on the nineteenth line of
         * {@code news.txt}, so C's {@code show_splashscreen()} prints it on row 18 of a 24-row
         * terminal, counting from 0.
         *
         * <p>Function theTitleScreenIsShown coded on 261230, commented in full on 261230.
         */
        @Test
        void theTitleScreenIsShown() throws Exception {
            startLoop(swingUI);

            coreStartsTheLoad();
            channels.coreChannel().coreReceiver().receive();

            assertEquals("Website: http://rephial.org/", shownRow(18).strip());
        }

        /**
         * A progress note that follows the title screen is painted under it, and the title stays.
         * C's {@code splashscreen_note()} ({@code [C] ui-display.c}) puts the note in brackets on
         * row 23, starting at {@code (80 - 23) / 2 = 28} for this one's 23 characters.
         *
         * <p>The other order, a note with no title screen yet, is
         * {@code ordinaryCoreTrafficLeavesTheLoopRunning}.
         *
         * <p>Function aNoteAfterTheTitleScreenIsPaintedUnderIt coded on 261230, commented in full
         * on 261230.
         */
        @Test
        void aNoteAfterTheTitleScreenIsPaintedUnderIt() throws Exception {
            startLoop(swingUI);

            coreStartsTheLoad();
            channels.coreChannel().coreReceiver().receive();
            channels.coreChannel().coreSender().send(new CoreMessage.TextCoreMessage(
                    GameEventType.EVENT_INITSTATUS, "Initializing world..."));
            waitForTheLoopToCatchUp();

            assertEquals(" ".repeat(28) + "[Initializing world...]" + " ".repeat(29), shownRow(23));
            assertEquals("Website: http://rephial.org/", shownRow(18).strip(),
                    "the note must not disturb the title screen");
        }

        /**
         * Each note replaces the one before it. C's {@code splashscreen_note()}
         * ({@code [C] ui-display.c}) calls {@code Term_erase} on the whole row before writing, so a
         * short note leaves nothing of a longer one behind. {@code [Done]} is 6 characters, so it
         * starts at {@code (80 - 6) / 2 = 37}.
         *
         * <p>Function aShorterNoteErasesTheLongerOne coded on 261230, commented in full on 261230.
         */
        @Test
        void aShorterNoteErasesTheLongerOne() throws Exception {
            startLoop(swingUI);

            coreStartsTheLoad();
            channels.coreChannel().coreReceiver().receive();
            for (String note : List.of("Initializing world...", "Done")) {
                channels.coreChannel().coreSender().send(new CoreMessage.TextCoreMessage(
                        GameEventType.EVENT_INITSTATUS, note));
            }
            waitForTheLoopToCatchUp();

            assertEquals(" ".repeat(37) + "[Done]" + " ".repeat(37), shownRow(23));
        }

        /**
         * A note too long for the row leaves nothing behind either. C's {@code splashscreen_note()}
         * ({@code [C] ui-display.c}) erases the row before every note, whatever was on it, so only
         * {@code [Done]} is left. Rows 0 to 22 are compared before and after, because a long note must
         * not run on to another row.
         *
         * <p>What the long note itself looks like is not checked: C draws nothing for it, and the
         * port draws as much as fits.
         *
         * <p>Function aNoteErasesOneTooLongForTheRow coded on 261230, commented in full on 261230.
         */
        @Test
        void aNoteErasesOneTooLongForTheRow() throws Exception {
            startLoop(swingUI);

            coreStartsTheLoad();
            channels.coreChannel().coreReceiver().receive();
            List<String> titleBefore = new ArrayList<>();
            for (int row = 0; row < 23; row++) titleBefore.add(shownRow(row));

            for (String note : List.of("x".repeat(100), "Done")) {
                channels.coreChannel().coreSender().send(new CoreMessage.TextCoreMessage(
                        GameEventType.EVENT_INITSTATUS, note));
            }
            waitForTheLoopToCatchUp();

            assertEquals(" ".repeat(37) + "[Done]" + " ".repeat(37), shownRow(23));
            for (int row = 0; row < 23; row++) {
                assertEquals(titleBefore.get(row), shownRow(row),
                        "the long note must stay on its own row, but changed row " + row);
            }
        }

        /**
         * Loading is not stopping: the loop is still there for the rest of the session.
         *
         * <p>Function theLoopKeepsRunningAfterTheLoad coded on 261230, commented in full on 261230.
         */
        @Test
        void theLoopKeepsRunningAfterTheLoad() throws Exception {
            startLoop(swingUI);

            coreStartsTheLoad();
            channels.coreChannel().coreReceiver().receive();
            waitForTheLoopToCatchUp();

            assertTrue(uiThread.isAlive(), "the data load must not end the loop");
            assertNull(uiFailure.get(), "the loop failed during the load");
        }
    }

    /**
     * The exact wording of the "lib is broken" report, pinned because it drifted from C twice over
     * successive fixes before landing right: first a missing pair of quotes and the wrong closing
     * punctuation, then a blank line in the wrong place, then in the wrong place again.
     *
     * @author Rowan Crowther
     */
    @Nested
    class ReportingABrokenLibDirectory {

        /**
         * The path {@link AngbandDirs.ANGBAND_DIRS#SCREENS} pointed at before a test moved it -
         * the constant is process-wide, so it has to go back.
         */
        private String savedScreensPath;

        @BeforeEach
        void saveScreensPath() {
            savedScreensPath = AngbandDirs.ANGBAND_DIRS.SCREENS.getPath();
        }

        @AfterEach
        void restoreScreensPath() {
            AngbandDirs.ANGBAND_DIRS.SCREENS.setPath(savedScreensPath);
        }

        /**
         * Calls the private method directly. C's {@code init_angband_aux()} has exactly one
         * caller too, so reflection is the honest way in rather than a reason to widen the port.
         */
        private RuntimeException reportBrokenLib(String why) throws Exception {
            Method method = UILoop.class.getDeclaredMethod("initAngbandAux", String.class);
            method.setAccessible(true);
            UILoop loop = new UILoop(channels.uiChannel(), null, null);
            try {
                method.invoke(loop, why);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException cause) return cause;
                throw e;
            }
            throw new AssertionError("initAngbandAux returned instead of throwing");
        }

        /**
         * C's {@code init_angband_aux()} ({@code [C] src/ui-display.c}) builds
         * {@code quit_fmt("%s\n\n%s", why, "...")} - a blank line straight after {@code why}, then
         * the three fixed lines run together with single newlines between them. Two earlier
         * attempts at this port put the blank line after the first or the second fixed line
         * instead; this pins it in the one place it belongs.
         */
        @Test
        void theBlankLineFollowsWhyNotOneOfTheFixedLines() throws Exception {
            RuntimeException thrown =
                    reportBrokenLib("Cannot access the 'lib/screens/news.txt' file!");

            assertEquals("Cannot access the 'lib/screens/news.txt' file!\n\n"
                            + "The 'lib' directory is probably missing or broken.\n"
                            + "Perhaps the archive was not extracted correctly.\n"
                            + "See the 'readme.txt' file for more information.",
                    thrown.getMessage());
        }

        /**
         * The missing-file path in {@code loop()}'s {@code EVENT_ENTER_INIT} arm has to build the
         * same quoted, exclamation-marked wording as C's {@code show_splashscreen()}
         * ({@code strnfmt(why, sizeof(why), "Cannot access the '%s' file!", buf)},
         * {@code [C] src/ui-display.c}) - not the unquoted, full-stopped wording an earlier
         * version of the port used.
         */
        @Test
        void aMissingNewsFileIsReportedInCsWording() throws Exception {
            Path emptyDir = Files.createTempDirectory("angband-screens-missing");
            String screensPath = emptyDir + File.separator;
            AngbandDirs.ANGBAND_DIRS.SCREENS.setPath(screensPath);

            startLoop(null);
            channels.coreChannel().coreSender()
                    .send(new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT));
            uiThread.join(SHOULD_FINISH_MILLIS);

            assertFalse(uiThread.isAlive(), "a broken lib directory should end the loop");
            assertInstanceOf(RuntimeException.class, uiFailure.get());
            assertEquals("Cannot access the '" + screensPath + "news.txt' file!",
                    firstLineOf(uiFailure.get().getMessage()));
        }

        /**
         * @return the text before the first newline, since the rest is the fixed four-line block
         * checked separately above
         */
        private String firstLineOf(String message) {
            return message.split("\n", 2)[0];
        }
    }
}