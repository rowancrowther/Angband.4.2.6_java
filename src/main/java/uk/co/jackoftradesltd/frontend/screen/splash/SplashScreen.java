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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.screen.splash;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.globals.Angband;
import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.globals.UIGlobals;
import uk.co.jackoftradesltd.frontend.screen.TextOut;
import uk.co.jackoftradesltd.frontend.screen.Window;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.GridRegion;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.screen.hooks.ScreenTextOutHook;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Scanner;

/**
 * Draws the title screen, {@code lib/screens/news.txt}, which the player sees while the data files
 * load. The port of most of {@code show_splashscreen()}, which C's {@code ui_enter_init()} calls, and
 * of the savefile-note branch of {@code splashscreen_note()}. All three are in
 * {@code [C] src/ui-display.c}. The rest of {@code show_splashscreen()}, the check that the file
 * exists and the flush to the window, is in {@code UILoop.doEnterInitEvent}.
 *
 * <p><b>No longer anything the core can name.</b> Until stage 2 an instance of this class sat in a
 * static slot the middle end read, and the core called it directly. It is now built by
 * {@code UILoop} when {@code EVENT_ENTER_INIT} arrives as a message - so this class implements
 * nothing, is named by no core code, and is reached only from the UI half. Stage 5 removed the slot
 * and its remaining implementations altogether. The methods kept their names because they still
 * answer the same two questions; what changed is who asks.
 *
 * <p><b>Writes straight into a caller-supplied {@link Screen}, and does not hop to the event dispatch
 * thread (EDT) itself.</b> {@link #readAndParse} changes the {@code Screen}'s live grid on whatever
 * thread calls it, which is the UI thread. {@link TextOut} reads the colour markup and
 * {@link ScreenTextOutHook} does the drawing, through a {@link GridRegion}. The progress notes under
 * the title are not drawn by this class: {@link Screen#splashScreenNote(String)} does that. Nothing
 * is visible until the caller passes a frame to {@link Window#show}, which makes the hop to the EDT.
 * {@link #splashScreenBirthNote(String)} is the one method still on the old path: it writes to
 * {@code activeWindow}'s own {@link SwingUI.JPanelArea} directly, with no EDT hop of its own either.
 *
 * <p>The title goes straight into the live grid, and not into a separate buffer to swap in, because
 * nothing worth keeping is on the screen this early in start-up. A cell no news line reaches is left
 * as {@link CellGrid} made it, {@code null}, so a short news line does not need padding.
 *
 * <p>Class SplashScreen coded on 260813, commented in full on 260917, comment updated on 261231 and
 * on 270101, when the title began to be drawn through {@code TextOut}.
 *
 * @author Rowan Crowther
 */
public class SplashScreen {
    /**
     * Logger for read failures on {@code news.txt}.
     *
     * <p>Field logger coded on 260813, commented in full on 260916.
     */
    private static final Logger logger = LogManager.getLogger();
    /**
     * The row the next birth note goes on. It starts at 2, goes up by one for each note, and returns
     * to 2 after 23.
     *
     * <p>{@code static}, so it belongs to the class rather than to a splash screen - see
     * {@link #splashScreenBirthNote(String)}, which is where that matters and where C's own
     * function-static is discussed.
     *
     * <p>Field birthLine coded on 260813, commented in full on 260916, comment updated on 270101.
     */
    private static int birthLine = 2;
    /**
     * The window to paint into, taken from the front end at construction.
     *
     * <p>Captured rather than looked up per call, so this splash screen is pinned to whichever
     * window was active when it was built. Fine while there is exactly one window; C's terms are an
     * array of eight, and the title screen belongs to the main one.
     *
     * <p>Field activeWindow coded on 260813, commented in full on 260916.
     */
    private Window activeWindow;

    /**
     * Build the title screen against a front end's active window.
     *
     * <p>Constructor SplashScreen coded on 260813, commented in full on 260916.
     *
     * @param swingUI the front end whose active window this paints into
     */
    public SplashScreen(SwingUI swingUI) {
        activeWindow = swingUI.getActiveWindow();
    }

    /**
     * Read {@code news.txt} and draw it on {@code screen}'s live grid, one line of the file to a row.
     * The port of the loop in {@code show_splashscreen()} ({@code [C] src/ui-display.c}).
     *
     * <p>{@code {colour}text{/}} draws {@code text} in that colour, and everything else is white.
     * {@link TextOut#textOutE} decides what counts as a tag, by C's rules. {@code $VERSION} is
     * replaced by the version, padded with spaces to eight characters; a longer version is kept
     * whole. The rest of that line is dropped, because C writes the version into the same buffer
     * with {@code strnfmt}, which ends the string there. C does this before it looks for tags, so a
     * {@code {/}} after the version is lost, and the tag it would have closed is printed as text.
     *
     * <p>One {@link ScreenTextOutHook} serves the whole file, because it remembers the row. It also
     * says how a long line wraps. Rows past the bottom of the screen are dropped, where C runs them
     * together along the last row. That difference is accepted ({@code docs/Accepted_Deviations.md}),
     * as are the three below, and the shipped file meets none of them.
     *
     * <p>C reads each line with {@code file_getl} ({@code [C] src/z-file.c}), and this reads it with a
     * {@link Scanner}. They differ in three ways:
     * <ul>
     *     <li>A tab is stored as it is, where C turns it into spaces.</li>
     *     <li>Each carriage return in a run ends a line, except that one followed by a newline counts
     *     with it, where C takes the whole run as one line end. {@code Scanner} also ends a line at
     *     U+0085, U+2028 and U+2029, where C does not.</li>
     *     <li>A line over 1023 bytes, tags included, loses its end when {@code textOutE} cuts it, where
     *     C draws the rest as the next line.</li>
     * </ul>
     *
     * <p>C centres an 80 by 23 picture on a larger terminal. This always starts at the top left,
     * which is where C's sums put it on the game's 80x24 screen.
     *
     * <p>Nothing here touches Swing. The caller makes the result visible afterwards, with
     * {@code screen.frame()} and {@link Window#show}.
     *
     * <p>A file that cannot be opened is logged, and the grid is left as it was. An error part-way
     * through reading is not reported, because {@link Scanner} treats it as the end of the file; the
     * rows read so far stay on the grid. C says nothing in either case. A missing file does not get
     * this far, because the caller checks for it first.
     *
     * <p>Method readAndParse coded on 260909, commented in full on 270101.
     *
     * @param path   the news file to read, resolved by the caller so a {@code -d} override is honoured
     * @param screen the screen whose grid this paints into
     */
    public void readAndParse(Path path, Screen screen) {
        try (Scanner newsScanner = new Scanner(path)) {
            TextOut t = new TextOut(UIGlobals.getMainTermData().getTerm(), new ScreenTextOutHook(screen.root()));

            while (newsScanner.hasNextLine()) {
                String line = newsScanner.nextLine();

                // C writes the version over the marker in its buffer, which ends the line there, so
                // whatever follows the marker is dropped. This comes before the tags are read, as in C
                if (line.contains("$VERSION")) {
                    line = line.substring(0, line.indexOf("$VERSION"));
                    line = String.format("%s%-8s", line, Angband.versionString);
                }

                t.textOutE("%s", line);
                t.textOut("%s", "\n");
            }
        } catch (IOException e) {
            logger.error("Failed to read news.txt", e);
        }
    }

    /**
     * Show a note about a savefile being loaded, stacking down the screen from row 2. The port of
     * {@code splashscreen_note}'s {@code MSG_BIRTH} branch ({@code [C] src/ui-display.c}). Despite the
     * name, C sends nothing about character creation this way: the only sender is {@code note()}
     * ({@code [C] src/savefile.c}).
     *
     * <p>These behave oppositely to {@link Screen#splashScreenNote(String)} and that is the point of the
     * split: a load note is one row rewritten over and over, while birth notes accumulate, each on
     * its own row, so the player can read the sequence. A birth note starts at column 0 and is not
     * centred.
     *
     * <p><b>C clears the row first and this does not.</b> C writes the note with {@code prt}
     * ({@code [C] src/ui-output.c}), which erases the row before it draws. Here the end of a longer
     * title line or earlier note stays visible after a shorter one. Parked with the rest of this
     * method ({@code docs/Parked.md}).
     *
     * <p>C reaches both kinds of note through one handler, which it registers for
     * {@code EVENT_INITSTATUS} with {@code event_add_handler}, and chooses between them at run time on
     * {@code data->message.type == MSG_BIRTH}. Here they are two methods, and the choice belongs to
     * {@code UILoop.loop}, where each kind arrives as its own message record.
     *
     * <p>Wraps the same way C does: {@code if (++y >= 24) y = 2} uses rows 2 to 23, and
     * {@code if (birthLine >= 24) birthLine = 2} below does the same. Row 23 is also the load note's
     * row, so the two can overwrite each other there, in both.
     *
     * <p>The row counter is {@code static}, so it belongs to the class rather than to this splash
     * screen. C's is a function-static and equally process-wide, so a single-window game behaves the
     * same; two front ends would share one counter, which is not what the field's placement
     * suggests.
     *
     * <p><b>C pauses here and this does not.</b> {@code splashscreen_note} calls
     * {@code pause_line(Term)} after each birth note, so the player reads them one at a time; these
     * will all appear at once. Closing that gap needs the input boundary, since a pause is a read.
     *
     * <p><b>Still on the old {@link SwingUI.JPanelArea} path</b>, unlike the load note: this writes
     * to {@code activeWindow}'s panel directly and calls {@code repaint()} with no EDT hop at all,
     * where {@link Screen#splashScreenNote(String)} writes into that {@link Screen}'s own grid, to
     * be shown afterwards.
     *
     * <p>No caller yet. {@code CoreMessage.TextCoreCategoryMessage} can carry a note with its
     * {@code MSG_BIRTH} category, and {@code UILoop.loop} has an empty case for it, but nothing sends
     * one until savefile loading is ported. {@code docs/Parked.md} lists what is left to do.
     *
     * <p>Method splashScreenBirthNote coded on 260813, commented in full on 260916, comment updated
     * on 261231 and on 270101.
     *
     * @param message the note to show, written from column 0 as given
     */
    public void splashScreenBirthNote(@NotNull String message) {
        SwingUI.JPanelArea panel = activeWindow.getArea();
        panel.put(birthLine, 0, message, ColourEnum.COLOUR_WHITE);
        birthLine++;
        // Rows 2 to 23, as in C: below the top two rows, down to the bottom of a 24-row screen
        if (birthLine >= 24)
            birthLine = 2;
        panel.repaint();
    }

}
