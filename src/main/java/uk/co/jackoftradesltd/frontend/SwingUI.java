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

package uk.co.jackoftradesltd.frontend;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.EDTChannel;
import uk.co.jackoftradesltd.channel.StartupOptions;
import uk.co.jackoftradesltd.channel.UIChannel;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.globals.Angband;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.colour.Colour;
import uk.co.jackoftradesltd.frontend.globals.UIGlobals;
import uk.co.jackoftradesltd.frontend.inputfromuser.UILoop;
import uk.co.jackoftradesltd.frontend.screen.Term;
import uk.co.jackoftradesltd.frontend.screen.TermData;
import uk.co.jackoftradesltd.frontend.screen.Window;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;

import javax.swing.*;
import javax.swing.plaf.basic.BasicGraphicsUtils;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Swing front end: builds the game's window, the {@link Screen} drawn into it and the
 * {@link UILoop} that reads this half's inbox, and closes the window at the end. It stands in for
 * C's {@code main-*.c} modules ({@code [C] src/main-gcu.c} and friends), each of which builds its
 * platform's terms and installs the hooks the core calls back through.
 *
 * <p><b>Two threads share this object, and which is which matters.</b> {@link #init()} is queued
 * onto Swing's event dispatch thread (EDT) by {@code main()}, so everything it builds is built
 * there, and the window listener fires there too. {@link #startLoop()} runs on the UI thread and
 * stays there for the session, blocking on the inbox; the painting it drives hops back to the EDT
 * through {@code invokeLater}. The middle end is a third thread this class knows nothing about.
 *
 * <p><b>The import list now respects the boundary.</b> Stage 4 removed the last of the middle-end
 * imports: this class held a {@code Core} as its single handle on the middle end, and built a
 * core-side display object to push into a static slot the core read. {@code main()} now gives each
 * half its channel ends, and the core's own handlers send on theirs, so what is left here names
 * {@code channel} and the front end's own packages - which is what makes the boundary checkable by
 * reading the imports, and what {@code BoundaryTest} now checks on every build.
 *
 * <p>The fields of this class are per-instance. A previous version made them static so a static
 * {@code closeDown} could reach them, which would have let a second front end quietly overwrite the
 * first one's windows. Three things are still shared by the whole JVM: the constructor puts its
 * terminal in both static terminal slots of {@link UIGlobals}, main and active, the screen's size is
 * in the static {@link #COLUMNS} and {@link #ROWS}, and {@link JPanelArea}'s font and cell sizes are
 * static. A second front end would overwrite them all.
 *
 * <p>Barely started: the window list only ever holds the one 80x24 window it was constructed
 * with. Its {@link JPanelArea} holds and paints a grid of coloured characters, which is filled
 * two ways: {@code UILoop} publishes the {@link Screen}'s frames to it through
 * {@code Window.show}, and the splash screen writes to the panel directly.
 *
 * <p>Class SwingUI coded before 261229, comment updated on 261230.
 *
 * @author Rowan Crowther
 */
public class SwingUI {
    /**
     * The width of the game screen in character cells, which {@link JPanelArea} sizes itself by. The
     * constructor copies it from the main terminal's {@link Term#getWid}. Until then it is 80, the
     * width C's {@code Term_get_size} ({@code [C] src/ui-term.c}) gives when there is no terminal.
     *
     * <p>It is static, so every panel shares it: windows of different sizes will each need their own.
     *
     * <p>Field COLUMNS coded on 261230, commented in full on 261230.
     */
    private static int COLUMNS = 80;

    /**
     * The height of the game screen in character cells, copied from {@link Term#getHgt} and shared by
     * every panel in the same way as {@link #COLUMNS}. Until then it is 24.
     *
     * <p>Field ROWS coded on 261230, commented in full on 261230.
     */
    private static int ROWS = 24;

    /**
     * Logger for this class, though only {@link JPanelArea#setChars} and
     * {@link JPanelArea#paintComponent} currently write to it - a wrongly-shaped grid handed in and
     * a cell that would have been drawn past the panel's edge, the two failure cases that would
     * otherwise be silent.
     *
     * <p>Field logger coded before 261229.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * This half's pair of channel ends: the inbox {@link #uiLoop} reads, and the sender
     * {@link #sendStartToCore} reports readiness on.
     *
     * <p>Field uiChannel coded before 261229.
     */
    private UIChannel uiChannel;

    /**
     * The EDT's whole view of the channels: a send-only end, given to the window listener.
     *
     * <p>Narrow on purpose. A listener holding a full {@link UIChannel} could call {@code receive()}
     * and park the event dispatch thread, which is the one thing the front end must never do; there
     * is no method here to do it with, so the rule is enforced by what the EDT was handed rather
     * than by remembering it.
     *
     * <p>Field edtChannel coded before 261229.
     */
    private EDTChannel edtChannel;

    /**
     * Every {@link TermData} this front end has built, one per game window. The port of
     * C's {@code static term_data data[MAX_TERM_DATA]} ({@code [C] src/main-win.c}) - a
     * growable list standing in for a fixed array of eight ({@code MAX_TERM_DATA}). Holds
     * exactly one entry today, built alongside {@link #activeTermData} in the constructor;
     * nothing here yet corresponds to C building the rest of {@code data[]} in
     * {@code init_windows}.
     *
     * <p>Field terms coded before 261229.
     */
    private List<TermData> terms;

    /**
     * The {@link TermData} whose window the front end currently draws into and sizes - see
     * {@link #getActiveWindow()}. Stands in for the role of C's global {@code term *Term}
     * ({@code [C] src/ui-term.c}, reassigned by {@code Term_activate}), except that it
     * tracks the whole {@link TermData} rather than a bare
     * {@link uk.co.jackoftradesltd.frontend.screen.Term Term}, and nothing here yet plays
     * the part of {@code Term_activate}: it is set once, in the constructor, and never
     * reassigned.
     *
     * <p>Field activeTermData coded before 261229.
     */
    private TermData activeTermData;

    /**
     * The consumer half: the loop that reads this half's inbox and paints what the core sent.
     *
     * <p>Built in the constructor and entered by {@link #startLoop()}, which is the UI thread's
     * whole body from then on. It is given this front end, so the two refer to each other: the loop
     * needs a window to paint into and this class needs somewhere for the thread to go.
     *
     * <p>That mutual reference is the one shortcut stage 4 left in place. The alternative was for
     * {@code main()} to build the loop and pass it the front end, which would make this class the
     * display and nothing else; keeping it here makes {@code SwingUI} the single public face of the
     * front end. Either is defensible, and the choice is recorded rather than settled.
     *
     * <p>Field uiLoop coded before 261229.
     */
    private UILoop uiLoop;

    /**
     * The parsed command line, handed in at construction by {@code main()}.
     *
     * <p>It arrived through {@link #init} until stage 4, which is why that method used to take a
     * parameter it no longer needs; both halves are now given their own copy up front.
     *
     * <p>Nothing reads it yet. {@code requestGraphicsMode} is the component that belongs to this
     * class - tiles or plain text is a decision taken while building the window - and the
     * savefile group is not the front end's to act on.
     *
     * <p>Field startupOptions coded before 261229.
     */
    private StartupOptions startupOptions;

    /**
     * The main terminal's live {@link Screen}. The main {@link TermData} builds it and passes it to
     * {@link Term#termInit}. The constructor fetches it with {@link TermData#getScreen} and hands it
     * to {@link #uiLoop}, which calls {@code screen.frame()} to publish what the EDT paints. Nothing
     * here reads it after the constructor.
     *
     * <p>Field screen coded before 261229, commented in full on 261230.
     */
    private Screen screen;

    /**
     * The game window's listener. It acts on one event, the player closing the window, and
     * {@link WindowAdapter} ignores the rest.
     *
     * <p>Field windowListener coded before 261229, comment updated on 261230.
     */
    private WindowListener windowListener = new WindowAdapter() {
        /**
         * The player closed the window: report it, and stop. The first step of the shutdown
         * handshake and the only one taken on the EDT.
         *
         * <p>This runs at all only because the frame is {@code DO_NOTHING_ON_CLOSE} - the close
         * button is routed here rather than disposing the window, so there is a chance to save
         * before the display goes.
         *
         * <p><b>Forwarding, and nothing else.</b> The whole body is one message onto the UI
         * thread's inbox. It decides nothing - not whether to save, not whether to exit, not even
         * whether the window really should close - because deciding here would mean deciding on
         * the EDT, and every interesting answer involves waiting for the core. A listener that
         * waits is a frozen window. So the EDT states the fact and the UI thread, which is allowed
         * to block, runs the exchange: see {@code UILoop.loop} for the other three steps.
         *
         * <p>The {@link WindowEvent} itself does not cross. It is a Swing object belonging to this
         * thread, and the channel exists to keep exactly that kind of thing on the side it came
         * from; what crosses is a record saying what happened.
         *
         * <p>Function windowClosing coded before 261229.
         *
         * @param e the close event, not inspected - there is one window, and its identity is
         *          implied
         */
        @Override
        public void windowClosing(WindowEvent e) {
            UIMessage closingDown = new UIMessage.WindowCloseRequested();
            edtChannel.edtSender().send(closingDown);
        }
    };

    /**
     * Build the front end around the channel ends {@code main()} gives it, and make its first
     * window.
     *
     * <p>Only assembles state: nothing is shown until {@link #init()} and nothing is read from the
     * inbox until {@link #startLoop()}. The three arguments are the whole of what this half is
     * given - no handle on the core, and no way to obtain one.
     *
     * <p><b>Runs on the UI thread, not the EDT</b>, unlike everything it builds. That is the benign
     * case rather than a violation: the {@link Window} made here is not yet realized, no other
     * thread has used it, and the {@code invokeAndWait} that runs {@link #init()}
     * establishes the happens-before edge the EDT needs before it touches any of it.
     *
     * <p>Constructor SwingUI coded before 261229, comment updated on 261230.
     *
     * @param uiChannel      this half's pair of channel ends
     * @param edtChannel     the send-only end the window listener will post on
     * @param startupOptions the parsed command line
     */
    public SwingUI(UIChannel uiChannel, EDTChannel edtChannel, StartupOptions startupOptions) {
        this.uiChannel = uiChannel;
        this.edtChannel = edtChannel;
        this.startupOptions = startupOptions;

        Term mainTerm = new Term();
        TermData mainTermData = new TermData();
        screen = mainTermData.getScreen();
        mainTermData.termDataLink(mainTerm);

        ROWS = mainTerm.getHgt();
        COLUMNS = mainTerm.getWid();

        uiLoop = new UILoop(uiChannel, this, screen);

        terms = new ArrayList<>();
        terms.add(mainTermData);
        mainTermData.setWindow(new Window());
        UIGlobals.setMainTermData(mainTermData);

        // TODO: deal with this when we are dealing with multiple windows, to allow the current active
        // TODO: window to be different from the main window
        activeTermData = mainTermData;
        UIGlobals.setActiveTermData(activeTermData);
    }

    /**
     * Dispose every window. The last step of the shutdown handshake, and now the whole of it that
     * happens front-end side.
     *
     * <p><b>Must run on the EDT.</b> {@link java.awt.Window#dispose()} touches Swing state, and
     * this method is called from the UI thread's loop, so the call is wrapped in
     * {@code invokeLater} by its caller rather than here - the same convention the painting
     * methods follow. Called directly from another thread it would be a race, not an error, which
     * is the kind that shows up once and never reproduces.
     *
     * <p>Two callers queue it. {@code UILoop.loop} does when the core's {@code STOPPED} arrives, and
     * the {@code finally} in {@code Main.startSwingUI} does as the UI thread ends, so an ordinary
     * shutdown runs it twice. The second run finds the windows already disposed and does nothing.
     *
     * <p><b>Three things this deliberately no longer does.</b> It does not stop the game thread:
     * after {@code STOPPED} that thread has already finished, and on the crash path it is
     * {@code SAVE_AND_STOP} that stops it. It does not call {@link System#exit}: with every window
     * disposed the EDT has nothing left to keep it alive, so the JVM exits on its own once the last non-daemon
     * thread finishes. And it is no longer the window listener's target - the listener posts a
     * message and this runs at the end of the exchange that message begins.
     *
     * <p>The window is set to {@code DO_NOTHING_ON_CLOSE} to make that exchange possible: the
     * close button starts the handshake instead of quietly disposing the frame, which is the
     * port's equivalent of C routing a quit through {@code quit_aux} rather than letting the
     * display vanish underneath the game. The disposal itself is the counterpart of
     * {@code quit_hook} ({@code [C] src/main.c}), which nukes each terminal. Logging the quit
     * message is not part of that hook in C: {@code quit()} does it afterwards, and here
     * {@code Quit} does.
     *
     * <p>C's hook walks its terminals from the highest index down, so the main one goes last,
     * while this walks {@link #terms} forwards. With one window the two are the same.
     *
     * <p>Function closeDown coded before 261229, comment updated on 261230.
     */
    public void closeDown() {
        for (TermData termData : terms) {
            termData.dispose();
        }
    }
    
    /**
     * Tell the core the front end is up. The document's step 1.5.
     *
     * <p>Sent from the EDT, on {@link #init()}'s last line, once the window is visible. Everything
     * else this half tells the core is sent by the UI thread, from {@code UILoop} or
     * {@code Main.startSwingUI}.
     *
     * <p>The core does not wait for this before loading the data: {@code Core.gameLoop} starts the
     * load as soon as its own thread runs. The channel buffers, so the message sits on the core's
     * inbox until something reads it. That is either the load, when it stops part-way through to
     * wait for {@code UIEntriesLoaded}, or the loop that follows the load.
     *
     * <p>Outstanding: {@code Core.handleChannelOutput} only logs {@code START}, whichever of the two
     * reads it. One read during the load is used up there and not kept for afterwards, which will
     * matter once character birth hangs off it.
     *
     * <p><b>Which makes this the one place the EDT reaches past its own end.</b> The whole point of
     * {@link EDTChannel} is that the event dispatch thread is given a send-only view and so cannot
     * block on a receive; but {@link #init()} now runs on the EDT and this method sends through
     * {@link #uiChannel}, the full pair, because it is a field of an object the EDT is running
     * inside. Harmless in itself - a send is a send - but it means the containment rests on nobody
     * calling {@code receive()} here rather than on there being no way to. {@code BoundaryTest}
     * cannot catch it, because it checks which packages a file names and not which thread runs the
     * code. Note that simply switching to {@link #edtChannel} would not do it:
     * that end writes to this half's own inbox, not the core's, so the EDT would be telling the UI
     * thread to tell the core - the shape the close request already has, and a defensible answer,
     * but a different one from what this line does today.
     *
     * <p>Function sendStartToCore coded before 261224, commented in full on 261224, comment updated
     * on 261230.
     */
    private void sendStartToCore() {
        UIMessage.LifecycleUIMessage uiMessage = new UIMessage.LifecycleUIMessage(UILifecycleEvent.START);
        uiChannel.uiSender().send(uiMessage);
    }

    /**
     * The window display calls currently act on, playing the role of C's global {@code Term}
     * pointer without being one - see {@link #activeTermData}.
     *
     * <p>Function getActiveWindow coded before 261229, comment updated on 261230.
     *
     * @return the active window
     */
    public Window getActiveWindow() {
        return activeTermData.getWindow();
    }

    /**
     * The {@link TermData} {@link #activeTermData} currently names. No single C function
     * matches this getter; the closest analogue is dereferencing the global {@code Term}
     * pointer ({@code [C] src/ui-term.c}) after a {@code Term_activate} call.
     *
     * <p>Function getActiveTermData coded on 260909, commented in full on 260909.
     *
     * @return the active terminal's window data
     */
    public TermData getActiveTermData() {
        return activeTermData;
    }

    /**
     * Bring the front end up: size the window from the chosen font, wire the close handler, show
     * it, and tell the core to begin. The port of a {@code main-*.c} module's {@code init_*}
     * function, which C calls before {@code init_angband()} so the display exists to report
     * loading errors on.
     *
     * <p><b>Runs on the EDT.</b> {@code Main.startSwingUI} runs it there with
     * {@code invokeAndWait} rather than calling it on the UI thread, because it touches Swing
     * components throughout and the window is realized part-way through.
     *
     * <p>The metrics drive everything. Angband is written against a character grid, so the window
     * is sized as 80x24 cells of whatever the font's {@code 'M'} measures - the port's equivalent
     * of C asking a terminal how big it is. {@code TerminalVector} is preferred and the platform
     * monospace is the fallback, so the grid stays square-ish on a machine without the game font.
     *
     * <p>Ordering worth keeping: the listener is attached before the window is shown, so a close
     * can never arrive before there is something to handle it, and {@link #sendStartToCore} comes
     * last, so {@code START} is only sent once the window is up. The core does not wait for it: it
     * has been loading since its own thread started, and what it reports meanwhile waits on this
     * half's inbox until {@link #startLoop()} begins to read.
     *
     * <p>An exception here goes back to the UI thread, which is waiting in {@code invokeAndWait},
     * and {@code Main.startSwingUI} ends the program with status -1. C does the same in
     * {@code main()} ({@code [C] src/main.c}), which quits when no display module can be prepared.
     *
     * <p><b>The last line is the whole of the channel wiring left here.</b> It used to be four:
     * this method also built a core-side status display and pushed it into the core's holder, and
     * started a separate {@code angband-display} thread for the inbox loop. Stage 4 took both away
     * - the core installs its own display now, and the loop runs on the UI thread that waits for
     * this method rather than on one of its own.
     *
     * <p><b>This method returns as soon as the window is up; it waits for nothing.</b> The session
     * carries on in two other places: {@link #startLoop()} on the UI thread, and the core on its.
     * The program ends when both of those finish and {@code main()}'s two joins return.
     *
     * <p>Function init coded before 261229, comment updated on 261230.
     */
    public void init() {
        Colour.init();

        List<String> fontNames = Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        Font font;
        int fontSize = 24;
        if (fontNames.contains("TerminalVector"))
            font = new Font("TerminalVector", Font.PLAIN, fontSize);
        else
            font = new Font(Font.MONOSPACED, Font.PLAIN, fontSize);

        JPanelArea.font = font;
        Window activeWindow = activeTermData.getWindow();

        FontMetrics metrics = activeWindow.getFontMetrics(font);
        int charWidth = metrics.charWidth('M');
        int charHeight = metrics.getHeight();

        JPanelArea.charAscent = metrics.getAscent();
        JPanelArea.charHeight = charHeight;
        JPanelArea.charWidth = charWidth;

        activeWindow.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        activeWindow.setTitle(Angband.buildId);
        activeWindow.addWindowListener(windowListener);

        JPanelArea mainPanel = new JPanelArea();
        mainPanel.setToolTipText("Main Panel");
        mainPanel.setPreferredSize(new Dimension(COLUMNS * charWidth, ROWS * charHeight));
        activeWindow.add(mainPanel);
        activeWindow.pack();
        activeWindow.setLocationRelativeTo(null);

        activeWindow.setVisible(true);

        // Last, so START means the window is up. The core does not wait for it before loading.
        sendStartToCore();
    }

    /**
     * Hand the calling thread to the inbox loop. One line, and the line that makes a thread the UI
     * thread.
     *
     * <p><b>This does not return until the session ends.</b> {@code main()} calls it as the last
     * statement of the UI thread's body, so the thread spends its life inside
     * {@code UILoop.loop()}, blocked on the queue; when the core's {@code STOPPED} arrives the loop
     * returns, this returns, and that thread finishes - which is one of the two events that let the
     * JVM exit.
     *
     * <p>Called once {@link #init()} has finished, because {@code Main.startSwingUI} waits for it
     * with {@code invokeAndWait}, so there is always a window to paint into. The core may have sent
     * messages by then, since it starts loading without waiting for the front end. They stay on the
     * inbox until this reads them.
     *
     * <p>Function startLoop coded before 261229, comment updated on 261230.
     */
    public void startLoop() {
        uiLoop.loop();
    }

    /**
     * The character grid: the component the game is actually drawn on. Holds one
     * {@link AngbandDisplayCharacter} per cell of an 80x24 terminal, and paints the whole of it
     * on every repaint. Not a port of {@code term} or {@code term_win} - see
     * {@link uk.co.jackoftradesltd.frontend.screen.Term Term} and
     * {@link uk.co.jackoftradesltd.frontend.screen.TermWin TermWin} for those - but the thing a
     * {@code text_hook} would draw into, playing the part of the destination C's hooks are
     * handed a platform-specific pointer to.
     *
     * <p>Repainting everything is deliberate, and is what makes "change one cell and show the
     * screen with only that changed" fall out for free: callers write into the buffer and call
     * {@code repaint()}, and the unchanged cells come back identical because they come from the
     * same array. C has to work harder - {@code Term_fresh} ({@code [C] src/ui-term.c}) diffs the
     * working grid against the displayed one and emits only the runs that differ - because a real
     * terminal charges per character written. Swing does not, so the diffing can wait until there
     * is a measured reason for it.
     *
     * <p><b>Indexed {@code [row][column]} throughout</b> - the grid, {@link #put}, the callers of
     * {@link #setChars} and {@link #paintComponent} all agree, and it is the order C stores its
     * {@code term_win} grids in. Keep it that way: the disagreement this class briefly had was
     * invisible in a blank grid and showed up as a screen painted sideways.
     *
     * <p>The font and metrics are static, so they are shared by every panel in the JVM rather than
     * belonging to the front end that measured them. They are per-front-end values, and a second
     * front end with a different font would overwrite them.
     *
     * <p>Class JPanelArea coded before 261229.
     *
     * @author Rowan Crowther
     */
    public static class JPanelArea extends JPanel {
        /**
         * The grid font, measured and installed by {@link SwingUI#init}.
         *
         * <p>Field font coded before 261229.
         */
        public static Font font;
        /**
         * Cell width in pixels, from the font's {@code 'M'}.
         *
         * <p>Field charWidth coded before 261229.
         */
        public static int charWidth;
        /**
         * Cell height in pixels, the font's full line height.
         *
         * <p>Field charHeight coded before 261229.
         */
        public static int charHeight;
        /**
         * Baseline offset within a cell, in pixels from its top, where the glyph is drawn.
         *
         * <p>Field charAscent coded before 261229, comment updated on 261230.
         */
        public static int charAscent;

        /**
         * The screen contents, one cell per character position. Every repaint is rendered from
         * this and nothing else, so it is the single source of truth for what is on screen.
         *
         * <p>Allocated {@code [row][column]}, matching {@link #put}, {@link #paintComponent}, the
         * callers of {@link #setChars}, and C's {@code term_win} grids.
         *
         * <p>Field display coded before 261229.
         */
        private AngbandDisplayCharacter[][] display = new AngbandDisplayCharacter[ROWS][COLUMNS];

        /**
         * The number of columns in {@link #display}. The port of half of {@code Term_get_size}
         * ({@code [C] src/ui-term.c}), which writes both dimensions through out-parameters in one
         * call - split here into two getters since Java has no equivalent of writing through a
         * pointer. C falls back to {@code 80} when its global {@code Term} pointer is unset;
         * {@link #display} has no such unset state; it is populated in the constructor and never
         * emptied, so this always returns that same {@code 80} regardless of which path produces
         * it.
         *
         * <p>Function getDisplayWidth coded on 260909, commented in full on 260909.
         *
         * @return the number of columns, 80 for the current fixed grid
         */
        public int getDisplayWidth() {
            return display[0].length;
        }

        /**
         * The number of rows in {@link #display}, the counterpart {@link #getDisplayWidth}
         * describes - the other half of {@code Term_get_size}'s {@code *h} out-parameter
         * ({@code [C] src/ui-term.c}).
         *
         * <p>Function getDisplayHeight coded on 260909, commented in full on 260909.
         *
         * @return the number of rows, 24 for the current fixed grid
         */
        public int getDisplayHeight() {
            return display.length;
        }

        /**
         * Build a panel over a blank screen: every cell a white space, so the grid is fully
         * populated before anything paints and no cell is ever null on the first repaint.
         *
         * <p>Constructor JPanelArea coded before 261229, comment updated on 261230.
         */
        public JPanelArea() {
            super();
            for (int i = 0; i < display.length; i++) {
                for (int j = 0; j < display[i].length; j++) {
                    display[i][j] = new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE);
                }
            }
        }

        /**
         * Replace the whole screen in one go, for callers that have built a full grid rather than
         * writing cell by cell.
         *
         * <p>The array is taken by reference, not copied, so the caller must not keep writing to it
         * afterwards - the panel would repaint mid-change.
         *
         * <p>The number of rows and the width of the first row are checked, so a grid of the wrong
         * size is rejected here rather than overrunning on the next repaint. The other rows are
         * taken to be as wide as the first, which they always are in a {@link CellGrid}. A bad grid
         * is an error, unlike a position off the edge, which {@link #put} ignores.
         *
         * <p>Function setChars coded before 261229, comment updated on 261230.
         *
         * @param display the replacement grid, which must be exactly 24 rows of 80 columns
         * @throws IllegalStateException if the grid is not 24x80
         */
        public void setChars(AngbandDisplayCharacter[][] display) {
            if (display.length != ROWS || display[0].length != COLUMNS) {
                String message = "Displays must be " + ROWS + " rows by " + COLUMNS + " columns";
                logger.fatal(message);
                throw new IllegalStateException(message);
            }
            this.display = display;
        }

        /**
         * Repaint the whole screen from {@link #display}: black the panel out, fill every cell with
         * its background colour, then draw every glyph in its own colour. The port of the
         * {@code text_hook} a {@code main-*.c} module installs ({@code [C] src/ui-term.c} calls it),
         * except that C is handed only the runs that changed and this redraws everything.
         *
         * <p>All the backgrounds are filled before any glyph is drawn, because a glyph can be wider
         * than its cell. Filling and drawing one cell at a time would let the next cell's background
         * cover the part that sticks out. {@code term_text_hook} ({@code [C] src/main-sdl2.c}) does the
         * same for each run it is given: one filled rectangle, then the glyphs.
         *
         * <p>One {@code drawString} per cell - 1,920 of them - which is more calls than needed but
         * not enough to matter at this size. The optimization, when it is wanted, is the one C's
         * interface already implies: batch each run of same-coloured cells into a single call.
         *
         * <p>Null cells are tolerated and drawn as dark spaces, which covers a grid handed in by
         * {@link #setChars} that was not fully populated - {@code SplashScreen} leaves every cell
         * past the end of a news line unset.
         *
         * <p>A cell that would cross the panel's edge gets no background and no glyph, and neither does
         * the rest of its row; the next row is then tried as usual. So a panel one pixel too narrow
         * loses only its last column and one a pixel too short loses only its last row. At the exact
         * size, {@code 80 * charWidth} by {@code 24 * charHeight}, every cell fits. Each row cut
         * short logs one warning per repaint.
         *
         * <p>Function paintComponent coded before 261229, comment updated on 261230, updated on 261231
         * to paint the backgrounds.
         *
         * @param g the graphics context, which Swing may pass as {@code null} before the panel is
         *          realized
         */
        @Override
        public void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (g == null) return;

            g.setColor(new Color(0, 0, 0));
            g.fillRect(0, 0, getWidth(), getHeight());

            g.setFont(font);

            // Backgrounds
            for (int row = 0; row < display.length; row++) {
                for (int col = 0; col < display[0].length; col++) {
                    AngbandDisplayCharacter character = display[row][col];
                    if (character == null)
                        character = new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_DARK);
                    int testTop = (row + 1) * charHeight;
                    int testLeft = (col + 1) * charWidth;

                    if (testTop <= this.getHeight() && testLeft <= this.getWidth()) {
                        int top = (row * charHeight);
                        int drawLeft = col * charWidth;
                        g.setColor(Colour.getColour(character.getBackgroundColour()));
                        g.fillRect(drawLeft, top, charWidth, charHeight);
                    }
                }
            }

            // Characters
            for (int row = 0; row < display.length; row++) {
                for (int col = 0; col < display[0].length; col++) {
                    AngbandDisplayCharacter character = display[row][col];
                    if (character == null)
                        character = new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_DARK);
                    int testTop = (row + 1) * charHeight;
                    int testLeft = (col + 1) * charWidth;

                    if (testTop > this.getHeight() || testLeft > this.getWidth()) {
                        logger.warn("Character attempted to be drawn outside the window.");
                        break;
                    } else {
                        int top = (row * charHeight);
                        int drawTop = top + charAscent;
                        int drawLeft = col * charWidth;
                        g.setColor(Colour.getColour(character.getAttributeColour()));
                        BasicGraphicsUtils.drawString(g, character.toString(), -1,
                                drawLeft, drawTop);
                    }
                }
            }
        }

        /**
         * Write one coloured character into a cell, overwriting whatever was there. The port of
         * {@code Term_putch} ({@code [C] src/ui-term.c}).
         *
         * <p>Changes the buffer only - the caller repaints when it has finished writing, so a run
         * of writes costs one repaint rather than one each.
         *
         * <p>An off-screen row or column is declined silently: the bounds check returns before
         * touching {@link #display}, and nothing is written. This is the port's equivalent of C's
         * {@code Term_putch} returning an error code for a write outside the terminal, on the
         * grounds that a caller computing a position off the edge is common and not fatal - the
         * Java side has no error code to return, so declining quietly is the closest match.
         *
         * <p>A NUL glyph is refused and the cell keeps what it had, as C's {@code Term_addch} does.
         *
         * <p>Function put(int, int, int, ColourEnum) coded on 260830, commented in full on 260916,
         * retyped from {@code char} to {@code int} on 261230 when it began refusing NUL.
         *
         * @param row    the row to write to, from the top
         * @param col    the column to write to, from the left
         * @param c      the glyph, as a code point
         * @param colour the colour to draw it in
         */
        public void put(int row, int col, int c, ColourEnum colour) {
            if (c == 0) return;

            if (row >= ROWS || row < 0 || col >= COLUMNS || col < 0)
                return;
            display[row][col] = new AngbandDisplayCharacter(c, colour);
        }

        /**
         * Write a string along a row, one code point per cell, starting at a column. The port of
         * {@code Term_putstr} ({@code [C] src/ui-term.c}).
         *
         * <p>Clipped at the right-hand edge rather than wrapped, which is what C does and what the
         * grid demands: a terminal has no row below the last one to continue onto, and wrapping
         * would silently corrupt whatever was on the next row. Only the part that fits is written.
         *
         * <p>A negative {@code col} declines the whole call rather than drawing whatever trailing
         * part of the string would have landed on-screen. This matches C: {@code Term_putstr} calls
         * {@code Term_gotoxy} first, which rejects a negative {@code x} outright, so
         * {@code Term_addstr} never runs and nothing is drawn.
         *
         * <p>A glyph above {@code 0xFFFF} takes one cell, though it is two {@code char}s long. C
         * gets the same by turning the text into {@code wchar_t}s before it counts them. A NUL
         * ends the string, as it does in C, so nothing from there on is written.
         *
         * <p>Function put(int, int, String, ColourEnum) coded on 260830, commented in full on
         * 260916, updated on 261230 to count code points and to stop at a NUL.
         *
         * @param row    the row to write along, from the top
         * @param col    the column to start at, from the left
         * @param s      the string to write
         * @param colour the colour to draw it in
         */
        public void put(int row, int col, String s, ColourEnum colour) {
            if (col < 0) return;

            int[] codePoints = s.codePoints().toArray();

            int end = col + codePoints.length;
            if (end > COLUMNS) end = COLUMNS;

            for (int i = col; i < end; i++) {
                int c = codePoints[i - col];
                if (c == 0) break;
                put(row, i, c, colour);
            }
        }
    }
}
