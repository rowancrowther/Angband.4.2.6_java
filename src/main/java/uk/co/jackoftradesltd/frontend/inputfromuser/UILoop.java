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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.UIChannel;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;
import uk.co.jackoftradesltd.channel.enums.CoreLifecycleEvent;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.ChannelMessage;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;
import uk.co.jackoftradesltd.channel.uichannel.UIEntrySpec;
import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.events.BirthEvents;
import uk.co.jackoftradesltd.frontend.events.MainEvents;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.screen.splash.SplashScreen;
import uk.co.jackoftradesltd.frontend.ui.RedrawRouter;
import uk.co.jackoftradesltd.frontend.ui.globals.UIDataLoader;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import javax.swing.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * The UI half's body: the loop that drains this half's inbox and turns each message the core sent
 * into painting. This is the consumer of the migration's producer-consumer pair (see
 * {@code docs/primers/producer-consumer.md}), and the reason the core no longer calls the front end
 * at all - it puts a message on a queue and moves on.
 *
 * <p><b>The loop has no C counterpart, and there could not be one.</b> C is single-threaded:
 * {@code game-event.c} dispatches straight into the {@code ui-*.c} handler, on the game's own thread,
 * and the drawing happens inside the signal call. This loop is what that arrangement becomes once the
 * two halves are separate threads - the dispatch still happens core-side, but what it produces is a
 * message, and this is where it is picked up again.
 *
 * <p>Some of the methods it calls on do port C, all from {@code ui-display.c}:
 * {@link #doEnterInitEvent()} is {@code show_splashscreen()}, {@link #handleNote} and
 * {@link #writeInitString(String)} are {@code splashscreen_note()}, {@link #initAngbandAux(String)}
 * is {@code init_angband_aux()}, and the redraw arms of {@link #handleGameEvent} do the job of the
 * {@code side_handlers} table. {@link #handlePhase} stands where C's subscriptions to
 * {@code ui_enter_init()}, {@code ui_leave_world()} and the rest stand.
 *
 * <p><b>Three threads, and this is the middle one.</b> It runs on {@code angband-ui} - the thread
 * {@code main()} starts and {@code SwingUI.startLoop} hands over to - which is neither the game
 * thread nor Swing's event dispatch thread (EDT). Both of those matter: {@code receive()} blocks, so
 * running this on the EDT would freeze the window for the whole data load (see
 * {@code docs/primers/edt-and-invokelater.md}), and painting touches Swing components, so every
 * paint below has to hop onto the EDT. The title screen and the notes are written into
 * {@link #screen} on this thread, and {@code Window.show} then hands the EDT a finished copy with
 * its own {@code invokeLater}. So the hop is a property of the painting call rather than something
 * this loop has to remember. The one hop made here is closing the windows, in
 * {@link #stopSwingUI()}.
 *
 * <p><b>The ordering constraint the bus has, this does not.</b> A message sent before this loop
 * starts simply waits on the queue: the channel buffers, so there is no "was anyone listening yet?"
 * window of the kind that makes {@code InitHandlers}' registration timing load-bearing core-side.
 *
 * <p><b>Two writers, one inbox, and that is what the class is for.</b> The core sends events to be
 * painted; the EDT sends window events it is not allowed to act on itself. Both land on the same
 * queue, and this loop is the one thread that reads it - so it is also the one place where a raw
 * AWT event becomes a message the core understands. The package name, {@code inputfromuser}, was
 * chosen for that half of the job before it existed; the close handler below is its first member,
 * and keypresses join it in Chapter 5.
 *
 * <p>Class UILoop coded before 260916, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
public class UILoop {
    /**
     * The loop's log. It traces messages as they are taken off the inbox at {@code info}, warns
     * about one that is out of order or on the wrong queue, and records the two ways the loop can
     * fail: an interrupt, and a broken {@code lib} directory. The warnings matter most, because a
     * message nothing handles is otherwise simply dropped.
     *
     * <p>Field logger coded before 260916, commented in full on 261230.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Whether the title screen has been read into {@link #screen}, and so whether a progress note
     * has anything to be painted under. {@link #doEnterInitEvent()} sets it, {@link #handleNote}
     * reads it, and nothing clears it.
     *
     * <p>In C the same job is done by when the handler is registered: {@code ui_enter_init()}
     * ({@code [C] src/ui-display.c}) adds {@code splashscreen_note} only after the title screen has
     * been drawn, so an earlier note reaches nobody.
     *
     * <p>C's {@code ui_leave_init()} also removes the handler, so no note is painted once loading is
     * over. The port does that half on the core's side, where {@code InitHandlers} stops forwarding
     * notes on {@code EVENT_LEAVE_INIT}, which is why this flag does not have to be cleared.
     *
     * <p>Field splashScreenShown coded on 261230, commented in full on 261230.
     */
    private boolean splashScreenShown = false;

    /**
     * This half's pair of channel ends: the receiver the loop blocks on, and the sender it answers
     * the core with.
     *
     * <p>Named for the half that owns it, not for a direction - the messages read from
     * {@code uiChannel.uiReceiver()} are the ones the <em>core</em> sent. Handed in rather than
     * created here, because a channel built at the point of use is a channel with no other end;
     * {@code Channels} is the one place a matched pair comes from.
     *
     * <p>Field uiChannel coded before 260916, commented in full on 260916.
     */
    private UIChannel uiChannel;

    /**
     * The front end this loop works on: new frames are shown in its active window, the
     * {@link SplashScreen} is built from it, and its {@code closeDown} disposes the windows at the
     * end.
     *
     * <p>A concrete class rather than an interface, so anything that paints or closes needs a real
     * Swing window. That is why some of {@code UILoopTest} is skipped on a machine with no display.
     *
     * <p>Field swingUI coded before 260916, commented in full on 260916, comment updated on 261230.
     */
    private SwingUI swingUI;

    /**
     * The character grid the title screen and its progress notes are painted onto, shared with
     * {@link SplashScreen} for the duration of the data load - the same instance is threaded
     * through {@link #writeInitString(String)} so a note lands on the screen the title was parsed
     * into rather than a blank one.
     *
     * <p>Field screen coded before 260916, commented in full on 260916.
     */
    private Screen screen;

    /**
     * Build the loop around the channel ends it reads and the front end it paints through.
     *
     * <p>Constructed by {@code SwingUI}, whose {@code startLoop()} then hands this loop the UI
     * thread. The channel arrives from outside rather than being built here, which is what keeps
     * this loop's queue the same object the core is sending on.
     *
     * <p>Constructor UILoop coded before 260916, commented in full on 260916.
     *
     * @param uiChannel this half's pair of channel ends
     * @param swingUI   the front end whose active window the messages are painted into
     * @param screen    the character grid the title screen and progress notes are painted onto
     */
    public UILoop(UIChannel uiChannel, SwingUI swingUI, Screen screen) {
        this.uiChannel = uiChannel;
        this.swingUI = swingUI;
        this.screen = screen;
    }

    /**
     * Report that the {@code lib} directory is unusable and give up. The port of
     * {@code init_angband_aux()} ({@code [C] src/ui-display.c}), which passes the same
     * four lines to {@code quit_fmt} - a fatal, non-returning quit, since C's {@code quit_fmt}
     * ultimately calls {@code exit()}.
     *
     * <p>C can put this on the terminal it started from; the port has no terminal, so it logs and
     * throws. The exception ends {@link #loop()} and reaches the {@code catch} in
     * {@code Main.startSwingUI}, which logs it again as {@code angband-ui died.}, tells the core to
     * stop and, unless {@code debug} is set, exits with status -1. Nothing shows the message in the
     * game window, so a player has to look in the log for it.
     *
     * <p>Function initAngbandAux coded before 260916, commented in full on 260919, comment updated
     * on 261230.
     *
     * @param why what could not be read, used as the first line of the message
     * @throws RuntimeException always; this method does not return
     */
    private void initAngbandAux(String why) {
        String message = why + "\n\n" +
                "The 'lib' directory is probably missing or broken.\n" +
                "Perhaps the archive was not extracted correctly.\n" +
                "See the 'readme.txt' file for more information.";
        logger.fatal(message);
        throw new RuntimeException(message);
    }

    /**
     * Block on the inbox and act on each message until one of them ends the loop. This is all the UI
     * thread does once {@code SwingUI.startLoop} has handed it over.
     *
     * <p>Each arm of the {@code switch} passes its message to one helper, and this method only
     * decides when to stop.
     *
     * <p>The {@code switch} is over the sealed {@code ChannelMessage}, so the compiler checks the
     * arms cover the protocol: a new record added to {@code CoreMessage} makes this fail to compile
     * rather than silently doing nothing when the message arrives. That is the whole reason the
     * protocol is sealed records. The switches over {@code GameEventType} in
     * {@link #handlePhase}, {@link #handleNote} and {@link #handleGameEvent} are the opposite
     * case and are deliberately partial - 65 events and an end marker, most of which the core never
     * sends here - so an unrecognized event is ignored rather than being an error.
     *
     * <p><b>Two of the arms are the shutdown handshake, and they are its middle and its end.</b>
     * {@code WindowCloseRequested} is the EDT saying what the player did; this loop turns it into
     * {@code SAVE_AND_STOP} for the core, which is the whole of the translation the EDT was kept
     * from doing itself. {@code STOPPED} is the core's reply, and the only message that ends this
     * loop: the windows go, the method returns, and the thread finishes. Ending by returning
     * rather than by being killed is the point of the exchange - see
     * {@code docs/Architecture.md}'s shutdown sequence.
     *
     * <p><b>The last arm is a message that should never arrive.</b> A {@code UIMessage} that is
     * not the close request came from this half and belongs on the core's queue, so it means the
     * wiring is wrong rather than that the sender is early. It throws instead of logging on,
     * because a misrouted message on a queue nobody else reads is lost silently otherwise, and a
     * loop that quietly drops half the protocol is the hardest kind of channel bug to find. The
     * arm is also what makes the {@code switch} exhaustive over {@code ChannelMessage}.
     *
     * <p>An interrupt ends the loop, which is what a thread being interrupted means anywhere it
     * is not being used as a signal - and nothing interrupts this thread, so reaching it at all is
     * a bug worth the log line. This method does not close the windows on that path, but they go
     * anyway: the loop returns, and the {@code finally} in {@code Main.startSwingUI} queues
     * {@code closeDown}. Nothing tells the core, which would be left waiting on its own inbox.
     *
     * <p>Function loop coded before 260916, commented in full on 260916, updated on 261230 when the
     * arms moved into helpers.
     */
    public void loop() {
        try {
            while (true) {
                ChannelMessage message = uiChannel.uiReceiver().receive();
                switch (message) {
                    case CoreMessage.SimpleCoreMessage m -> handlePhase(m.gameEventType());
                    case CoreMessage.TextCoreMessage m -> handleNote(m);
                    case CoreMessage.TextCoreCategoryMessage ignored -> {
                        // TODO: parked. This will carry the MSG_BIRTH savefile note, which nothing
                        // sends until savefile loading is ported. See docs/Parked.md.
                    }
                    case CoreMessage.GameEventCoreMessage m -> handleGameEvent(m.gameEventType(), m.data());
                    case CoreMessage.LifecycleCoreMessage m -> {
                        if (handleLifecycle(m.event())) return;
                    }
                    case UIMessage.WindowCloseRequested ignored -> requestSaveAndStop();
                    case UIMessage m -> rejectMisrouted(m);
                }
            }
        } catch (InterruptedException e) {
                // Not a shutdown path: nothing interrupts this thread, so this is a failure. The
                // windows are not closed here; Main.startSwingUI does that as the thread ends.
                logger.error("Interrupted receive in uiChannel", e);
        }
    }

    /**
     * Refuse a message this half sent to itself by mistake: it should have gone to the core's inbox.
     *
     * <p>Loud rather than ignored. Nothing else reads this queue, so a message dropped here would
     * disappear without trace. The exception ends {@link #loop()}, and {@code Main.startSwingUI}
     * treats it as a crash of the UI half.
     *
     * <p>Function rejectMisrouted coded on 261230, commented in full on 261230.
     *
     * @param m the misrouted message, named in both the log and the exception
     * @throws RuntimeException always; this method does not return
     */
    private void rejectMisrouted(UIMessage m) {
        logger.warn("UI message on the UI inbox: {}", m);
        throw new RuntimeException("UI message on the UI inbox: " + m);
    }

    /**
     * Paint a progress note from the core under the title screen. With {@link #writeInitString}, the
     * port of the ordinary branch of {@code splashscreen_note()} ({@code [C] src/ui-display.c}); the
     * {@code MSG_BIRTH} branch is parked.
     *
     * <p>Only {@code EVENT_INITSTATUS} is acted on. A note that arrives before the title screen is
     * logged and dropped, because a blank screen with one line on it would say less than the log
     * does. C drops it too, without saying so: its handler is not registered yet.
     *
     * <p>Function handleNote coded on 261230, commented in full on 261230.
     *
     * @param message the note, and the event it arrived under
     */
    private void handleNote(CoreMessage.TextCoreMessage message) {
        GameEventType eventType = message.gameEventType();
        String eventMessage = message.message();
        logger.info("Received text message: {}", eventMessage);
        switch (eventType) {
            case EVENT_INITSTATUS -> {
                if (!splashScreenShown)
                    logger.warn("CoreMessage.EVENT_INITSTATUS received before CoreMessage.EVENT_ENTER_INIT");
                else
                    writeInitString(eventMessage);
            }
            default -> { }
        }
    }

    /**
     * Turn the EDT's report that the player closed the window into the request the core understands,
     * {@code SAVE_AND_STOP}.
     *
     * <p>This is the one place that translation happens. It happens on this thread because the EDT
     * must not be the one to wait for what comes back. The loop carries on afterwards, and ends when
     * the core answers with {@code STOPPED}.
     *
     * <p>Function requestSaveAndStop coded on 261230, commented in full on 261230.
     */
    private void requestSaveAndStop() {
        UILifecycleEvent event = UILifecycleEvent.SAVE_AND_STOP;
        logger.info("Requesting save and stop UI channel");

        UIMessage uiMessageToSend = new UIMessage.LifecycleUIMessage(event);
        uiChannel.uiSender().send(uiMessageToSend);
    }

    /**
     * Act on the core reporting on its own lifecycle, which is protocol rather than gameplay, and say
     * whether the loop should end.
     *
     * <p>{@code STOPPED} is the only event there is, and it closes the windows and ends the loop.
     * Because of the {@code default}, a constant added to {@link CoreLifecycleEvent} later would
     * leave the loop running until it is given an arm here, and the compiler would not point it out.
     *
     * <p>Function handleLifecycle coded on 261230, commented in full on 261230.
     *
     * @param event what the core is reporting
     * @return {@code true} if the loop should end
     */
    private boolean handleLifecycle(CoreLifecycleEvent event) {
        logger.info("Received lifecycle event: {}", event);
        return switch (event) {
            case STOPPED -> {
                stopSwingUI();
                yield true;
            }
            default -> false;
        };
    }

    /**
     * Queue the closing of every window on the EDT, now that the core has finished.
     *
     * <p>The hop is required, because {@code dispose()} is a Swing call and this is not the EDT. It
     * is {@code invokeLater} rather than {@code invokeAndWait} because there is nothing left to wait
     * for: the loop returns next, and the disposal runs on its own.
     *
     * <p>No {@link System#exit} follows here, deliberately. Once the windows are gone the EDT has
     * nothing to keep it alive, so the JVM can end by running out of threads. The {@code finally} in
     * {@code Main.startSwingUI} queues {@code closeDown} a second time as this thread ends.
     *
     * <p>Function stopSwingUI coded on 261230, commented in full on 261230.
     */
    private void stopSwingUI() {
        SwingUtilities.invokeLater(() -> {
                swingUI.closeDown();
        });
    }

    /**
     * Pass a game event that carries data to the code that wants it: the start of character creation
     * to {@link BirthEvents}, and each redraw event to its own method on {@link RedrawRouter}.
     *
     * <p>The redraw arms do the job of the {@code side_handlers} table ({@code [C]
     * src/ui-display.c}), which pairs each event with the function that prints that part of the
     * sidebar. C's functions read the shared {@code player}; here the values come in the message and
     * are stored for the drawing code to read. {@code EVENT_PLAYER_NAME} is not in C's table.
     *
     * <p>Function handleGameEvent coded on 261230, commented in full on 261230.
     *
     * @param type which event occurred; one with no arm here is ignored
     * @param data the event's payload, passed on unchecked for the receiver to judge
     */
    private void handleGameEvent(GameEventType type, GameEventData data) {
        logger.info("Received game event: {}: {}", type, data);

        switch (type) {
            case EVENT_ENTER_BIRTH -> new BirthEvents().enterBirth(data);
            case EVENT_HP -> RedrawRouter.setHP(data);
            case EVENT_MANA -> RedrawRouter.setSP(data);
            case EVENT_RACE_CLASS -> RedrawRouter.setRaceClass(data);
            case EVENT_PLAYERTITLE -> RedrawRouter.setTitle(data);
            case EVENT_PLAYER_NAME -> RedrawRouter.setName(data);
            case EVENT_PLAYERLEVEL -> RedrawRouter.setPlayerLevel(data);
            case EVENT_EXPERIENCE -> RedrawRouter.setExperience(data);
            case EVENT_GOLD -> RedrawRouter.setGold(data);
            case EVENT_EQUIPMENT -> RedrawRouter.setEquippy(data);
            case EVENT_STATS -> RedrawRouter.setStats(data);
            case EVENT_AC -> RedrawRouter.setAC(data);
            case EVENT_MONSTERHEALTH -> RedrawRouter.setMonsterHealth(data);
            case EVENT_PLAYERSPEED -> RedrawRouter.setPlayerSpeed(data);
            case EVENT_DUNGEONLEVEL -> RedrawRouter.setPlayerDepth(data);
            default -> {
            }
        }
    }

    /**
     * Pass a change of phase, an event with no data of its own, to the method that stands for it.
     * The start of the data load is handled here, in {@link #doEnterInitEvent()}; the rest go to
     * {@link MainEvents} and {@link BirthEvents}, the split C makes between {@code ui-display.c} and
     * {@code ui-birth.c}.
     *
     * <p>{@code EVENT_ENTER_BIRTH} is not here with its partner {@code EVENT_LEAVE_BIRTH}. It
     * carries the quickstart flag, so it arrives through {@link #handleGameEvent}.
     *
     * <p>Function handlePhase coded on 261230, commented in full on 261230.
     *
     * @param gameEventType which event occurred; one with no arm here is ignored
     */
    private void handlePhase(GameEventType gameEventType) {
        logger.info("Received simple core message: {}", gameEventType);
        switch (gameEventType) {
            // The data load has started. The core only signals; that this means news.txt on the
            // screen is the front end's decision, as it is in C.
            case EVENT_ENTER_INIT -> doEnterInitEvent();
            case EVENT_LEAVE_INIT -> new MainEvents().leaveInit();
            case EVENT_ENTER_GAME -> new MainEvents().enterGame();
            case EVENT_LEAVE_GAME -> new MainEvents().leaveGame();
            case EVENT_ENTER_WORLD -> new MainEvents().enterWorld();
            case EVENT_LEAVE_WORLD -> new MainEvents().leaveWorld();
            case EVENT_LEAVE_BIRTH -> new BirthEvents().leaveBirth();
            default -> { }
        }
    }

    /**
     * Start the data load on this side: show the title screen, load the three UI entry files, and
     * send the core the entries it needs.
     *
     * <p>The first half is the port of {@code show_splashscreen()} ({@code [C] src/ui-display.c}).
     * The path to {@code news.txt} is looked up when this runs, so a {@code -d} override on the
     * command line is honoured. C calls {@code Term_clear()} before printing the file. There is no
     * call for that here, because {@link #screen} is still blank when the one
     * {@code EVENT_ENTER_INIT} arrives; a second data load in the same run would need one.
     *
     * <p>The second half is work C does in {@code init_arrays()} ({@code [C] src/init.c}), among the
     * core's own files. Here the entries belong to the front end, so it loads them and sends the core
     * a {@code UIEntriesLoaded}. {@code GameConstants.init} blocks until that arrives, because the
     * property files it reads next name these entries. The order of the three loads matters: the
     * bases use the renderers, and the entries use both.
     *
     * <p>Function doEnterInitEvent coded on 261230, commented in full on 261230.
     *
     * @throws RuntimeException if {@code news.txt} does not exist, or a UI entry file cannot be read
     *                          or is refused by its parser
     */
    private void doEnterInitEvent() {
        String newsFilename = AngbandDirs.ANGBAND_DIRS.SCREENS.getPath() + "news.txt";
        Path newsPath = Paths.get(newsFilename);
        if (!Files.exists(newsPath)) {
            initAngbandAux("Cannot access the '" + newsFilename + "' file!");
        }

        SplashScreen splashScreen = new SplashScreen(swingUI);
        splashScreen.readAndParse(newsPath, screen);
        splashScreenShown = true;

        swingUI.getActiveWindow().show(screen.frame());

        try {
            writeInitString("Initializing UI Entry Renderers...");
            UIDataLoader.loadUIEntryRenderers();
            writeInitString("Initializing UI Entry Bases...");
            UIDataLoader.loadUIEntryBases();         // Dependent on UIEntryRenderers
            writeInitString("Initializing UI Entries...");
            UIDataLoader.loadUIEntries();            // Dependent on the base entries & UIEntryRenderers

            List<UIEntrySpec> result = new ArrayList<>();

            for (UIEntry entry : UIRegistry.getUIEntries()) {
                result.add(new UIEntrySpec(entry.getName(), entry.getCombineType(),
                        entry.getEntryFlag()));
            }

            UIMessage.UIEntriesLoaded loadingFinishedMessage = new UIMessage.UIEntriesLoaded(result);
            uiChannel.uiSender().send(loadingFinishedMessage);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Paint one line of progress text and flush it to the window - the port's counterpart to the
     * {@code Term_fresh()} call at the end of C's {@code splashscreen_note()} ({@code [C]
     * src/ui-display.c}). The line-drawing itself - erasing the old note and centring the new one -
     * is {@link Screen#splashScreenNote(String)}'s job, not this method's; painting onto
     * {@code screen}'s grid is invisible until the active window is told to show it again, which is
     * the one thing this method adds.
     *
     * <p>Two callers: {@link #handleNote} for the core's notes, and {@link #doEnterInitEvent()} for
     * the three UI entry files this half loads itself. The title screen must already be on
     * {@code screen}, which both callers see to.
     *
     * <p>Function writeInitString coded before 260916, commented in full on 261230.
     *
     * @param string the progress line to paint, one per data file
     */
    private void writeInitString(String string) {
        screen.splashScreenNote(string);

        swingUI.getActiveWindow().show(screen.frame());
    }
}
