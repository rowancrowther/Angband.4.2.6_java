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

package uk.co.jackoftradesltd.frontend.screen.grid;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;

import java.util.List;

/**
 * The owner of the screen's live state, and the only route out of it: the boundary between the
 * thread that composes a screen and the thread that paints it. The class as a whole has no C
 * original: it is new architecture. The one method ported from C is
 * {@link #splashScreenNote(String)}, from {@code splashscreen_note} ({@code ui-display.c}).
 *
 * <p>{@code docs/UIPanelArchitecture.md} splits the drawing layer into three concerns: the data
 * ({@link CellGrid}), the operations ({@link GridRegion}) and the presentation (a Swing panel).
 * This class is none of the three. It holds the data, hands out the operations through
 * {@link #root()}, and publishes a {@link Frame} for the presentation to paint. It also draws the
 * start-up progress note, through those same operations.
 *
 * <p>{@link #live} is mutated freely by whatever holds this {@code Screen} — through
 * {@link #root()} and the {@link GridRegion} it returns — on the composing thread only. Nothing
 * about that mutation is thread-safe, by design: safety comes from a single owner, not from
 * synchronization, per {@code docs/UIPanelArchitecture.md}'s "Option B" ("Who owns the grid").
 *
 * <p>{@link #frame()} is the one crossing point. It publishes an immutable {@link Frame} —
 * a defensive copy of both {@link #live} and {@link #hotspots} — for handing to the event
 * dispatch thread, so the invariant "once a frame is handed to the EDT, the composing thread
 * must never touch that grid again" is enforced here in one place rather than trusted at
 * every call site.
 *
 * <p>Class Screen coded on 260909, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class Screen {
    /**
     * The screen's live contents, mutated in place by the composing thread through
     * {@link #root()}. Never handed out directly — {@link #frame()} always hands out a copy.
     *
     * <p>Field live coded on 260909, commented in full on 260909.
     */
    private final CellGrid live;
    /**
     * The clickable regions that go with {@link #live}. Never handed out directly:
     * {@link #frame()} always hands out a copy via {@link List#copyOf}.
     *
     * <p>Nothing in this class adds to the list or changes it, and nothing creates a
     * {@link Hotspot} yet, so it is empty in the running game.
     *
     * <p>Field hotspots coded on 260909, commented in full on 260909, comment updated on 261231.
     */
    private final List<Hotspot> hotspots;

    /**
     * Wraps an existing grid and hotspot list as the live screen. Neither argument is copied —
     * this constructor trusts the caller to hand over ownership, not merely a reference it
     * intends to keep mutating from elsewhere.
     *
     * <p>Constructor Screen coded on 260909, commented in full on 260909, comment updated on
     * 261231.
     *
     * @param live     the grid this screen owns and mutates
     * @param hotspots the hotspot list this screen owns and copies into each frame
     */
    public Screen(CellGrid live, List<Hotspot> hotspots) {
        this.live = live;
        this.hotspots = hotspots;
    }

    /**
     * A region spanning the whole of {@link #live}, at offset {@code (0, 0)} and sized to
     * exactly match the grid. This is the entry point the composing thread draws through —
     * every write to the screen passes through a {@link GridRegion} this returned. Each call
     * builds a new region over the same grid.
     *
     * <p>Method root coded on 260909, commented in full on 260909, comment updated on 261231.
     *
     * @return a region covering the entire live grid
     */
    public GridRegion root() {
        return new GridRegion(live, 0, 0, live.rows(), live.cols());
    }

    /**
     * An immutable snapshot of the screen, safe to publish to the event dispatch thread.
     * Copies both halves of the live state — {@link CellGrid#copy()} for the grid,
     * {@link List#copyOf} for the hotspots — so the returned {@link Frame} can never be
     * mutated by anything this {@code Screen} goes on to do afterwards.
     *
     * <p>Must be called on the composing thread, and the result posted rather than built
     * inside the {@code invokeLater} lambda itself — calling it there would hand the EDT a
     * frame built on its own thread instead of the composing thread's, per
     * {@code docs/UIPanelArchitecture.md}'s "The flush point".
     *
     * <p>Method frame coded on 260909, commented in full on 260909.
     *
     * @return an independent snapshot of the current grid and hotspots
     */
    public Frame frame() {
        return new Frame(live.copy(), List.copyOf(hotspots));
    }

    /**
     * The port of the non-birth branch of {@code splashscreen_note} ({@code [C] src/ui-display.c}):
     * clears the note row, brackets {@code eventMessage} as {@code [message]}, and writes it centred
     * on that row in white while game data loads. C's other branch, taken when the message carries
     * {@code MSG_BIRTH}, prints down lines 2 to 23 with a pause after each line instead of
     * overwriting one row. This method has no equivalent for it: the birth note is parked
     * ({@code docs/Parked.md}).
     *
     * <p>The one caller is {@code UILoop.writeInitString}, which shows a new frame afterwards. That
     * does the job of the {@code Term_fresh} call at the end of C's function; nothing drawn here is
     * visible before it.
     *
     * <p>The position comes from the size of {@link #live}, as C's comes from {@code Term->hgt} and
     * {@code Term->wid}. The row is C's {@code (Term->hgt - 23) / 5 + 23}, which is 23, the bottom
     * row, on the game's 80x24 screen. With fewer than 24 rows it falls off the bottom, and nothing
     * is drawn in either.
     *
     * <p>A note wider than the screen, counting its brackets, is drawn as far as it fits, where C's
     * {@code Term_putstr} refuses the negative starting column and leaves the row blank. Accepted on
     * 261230 ({@code docs/Accepted_Deviations.md}). C works the column out in unsigned arithmetic,
     * because {@code strlen} returns a {@code size_t}, so a note one column too wide starts at
     * {@code -1} there. Java's signed division gives {@code 0} for it, and only the closing bracket
     * is lost.
     *
     * <p>C measures the note in bytes and this measures it in {@code char}s. The two agree for
     * ASCII text.
     *
     * <p>Method splashScreenNote coded on 260910, commented in full on 261231.
     *
     * @param eventMessage the note to display, already unwrapped from its event payload
     */
    public void splashScreenNote(String eventMessage) {
        int row = (live.rows() - 23) / 5 + 23;

        // Without this, the ends of a longer earlier note would show either side of this one
        this.root().erase(row, 0, live.cols());

        String toWrite = String.format("[%s]", eventMessage);
        // 0 for a note one column too wide, negative for anything wider. put clips what overhangs,
        // where C draws nothing: an accepted deviation, see docs/Accepted_Deviations.md
        int col = (live.cols() - toWrite.length()) / 2;

        this.root().put(row, col, toWrite, ColourEnum.COLOUR_WHITE);
    }
}
