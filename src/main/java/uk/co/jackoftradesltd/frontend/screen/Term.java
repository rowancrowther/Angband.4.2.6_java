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

package uk.co.jackoftradesltd.frontend.screen;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.frontend.events.Event;
import uk.co.jackoftradesltd.frontend.screen.enums.Sidebar;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.screen.hooks.TermEventHook;
import uk.co.jackoftradesltd.frontend.screen.hooks.TermScreenHook;
import uk.co.jackoftradesltd.frontend.screen.hooks.TermTextHook;

import java.util.ArrayDeque;
import java.util.ArrayList;

/**
 * The abstract terminal: a platform-independent model of a text display, ported
 * from the C original's {@code term} struct ({@code [C] src/ui-term.h}). It holds the
 * cursor, the terminal's size, an input key queue, behaviour flags and the hooks the
 * front end installs.
 *
 * <p>It does not hold the text on the screen. C writes text into {@code Term->scr} and
 * {@code Term_fresh} later draws whatever differs from {@code Term->old}. Here each write goes
 * straight through {@link #outputHook} to the {@link Screen}, whose grid is the only record of
 * what is displayed. {@link #scr} is used for its cursor alone. {@link #old} and the change bounds
 * {@link #y1}, {@link #y2}, {@link #x1} and {@link #x2} are set up by {@link #termInit} and not
 * read.
 *
 * <p>Deliberately holds no reference to a platform window. C's {@code term.data} is a
 * {@code void*} the owning front end fills in with its own struct - for the Windows front end,
 * {@code term_data} ({@code [C] src/win/win-term.h}, {@code struct _term_data}), which pairs
 * the {@code term} with an {@code HWND}. {@link #data}, typed {@link TermData}, is the port of
 * that pointer; a {@link Window} belongs on {@link TermData}, not here.
 *
 * <p>Class Term coded before 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
public class Term {
    /**
     * The port of C's {@code user}, a {@code void*} left free for whoever owns the terminal.
     * {@link #termInit} clears it, and nothing else here reads or writes it.
     *
     * <p>Field user coded before 261230, commented in full on 261230.
     */
    private Object user;

    /**
     * The front end's window state for this terminal, the port of C's {@code data}, a {@code void*}.
     * Set with {@link #setData}, read with {@link #getTermData}.
     *
     * <p>Field data coded before 261230, commented in full on 261230.
     */
    private TermData data;

    /**
     * A spare flag for the application's own use: C's {@code user_flag}, which {@code ui-term.h}
     * declares and nothing in C uses.
     *
     * <p>Field userFlag coded before 261230, commented in full on 261230.
     */
    private boolean userFlag;
    /**
     * A spare flag for the front end's own use: C's {@code data_flag}, which {@code ui-term.h}
     * declares and nothing in C uses.
     *
     * <p>Field dataFlag coded before 261230, commented in full on 261230.
     */
    private boolean dataFlag;

    /**
     * Whether this terminal has been started. The port of C's {@code active_flag}:
     * {@code Term_activate()} in {@code ui-term.c} sets it after calling the init hook the first
     * time, and {@code term_nuke()} clears it. It does not say which terminal is the current one.
     * Only {@link #termInit} writes it here.
     *
     * <p>Field activeFlag coded before 261230, commented in full on 261230.
     */
    private boolean activeFlag;
    /**
     * Whether this terminal is on show. The port of C's {@code mapped_flag}; {@code Term_fresh()} in
     * {@code ui-term.c} draws nothing while it is off. Only {@link #termInit} writes it here.
     *
     * <p>Field mappedFlag coded before 261230, commented in full on 261230.
     */
    private boolean mappedFlag;
    /**
     * Whether the next refresh should wipe the whole window and draw it again. The port of C's
     * {@code total_erase}, which {@code Term_fresh()} in {@code ui-term.c} acts on and switches off.
     * {@link #termInit} switches it on and nothing here reads it.
     *
     * <p>Field totalErase coded before 261230, commented in full on 261230.
     */
    private boolean totalErase;
    /**
     * Whether the terminal refuses to be resized. The port of C's {@code fixed_shape}, which makes
     * {@code Term_resize()} in {@code ui-term.c} fail. Only {@link #termInit} writes it here.
     *
     * <p>Field fixedShape coded before 261230, commented in full on 261230.
     */
    private boolean fixedShape;
    /**
     * Whether drawing in the bottom-right cell is unsafe, as on a dumb terminal that would scroll.
     * The port of C's {@code icky_corner}, which {@code Term_fresh()} in {@code ui-term.c} works
     * around. Only {@link #termInit} writes it here.
     *
     * <p>Field ickyCorner coded before 261230, commented in full on 261230.
     */
    private boolean ickyCorner;
    /**
     * Whether the cursor is one that the game draws and erases, as on a graphical display, and not
     * the display's own. The port of C's {@code soft_cursor}. Set with {@link #setSoftCursor};
     * nothing here reads it.
     *
     * <p>Field softCursor coded before 261230, commented in full on 261230.
     */
    private boolean softCursor;
    /**
     * Whether every cell is drawn with the picture hook, never the text hook. The port of C's
     * {@code always_pict}. Only {@link #termInit} writes it here.
     *
     * <p>Field alwaysPict coded before 261230, commented in full on 261230.
     */
    private boolean alwaysPict;
    /**
     * Whether special attr/char pairs, the ones with the high bit set in both halves, are drawn with
     * the picture hook while the rest are drawn as text. The port of C's {@code higher_pict}, which
     * C ignores when {@code always_pict} is on.
     *
     * <p>Field higherPict coded before 261230, commented in full on 261230.
     */
    private boolean higherPict;
    /**
     * Whether black text, which includes blanked cells, is drawn with the text hook instead of being
     * cleared with the wipe hook. The port of C's {@code always_text}.
     *
     * <p>Field alwaysText coded before 261230, commented in full on 261230.
     */
    private boolean alwaysText;
    /**
     * Whether the front end is spared the "bored" action. The port of C's {@code never_bored}: when
     * it is off, {@code Term_inkey()} in {@code ui-term.c} sends {@code TERM_XTRA_BORED} to the extra
     * hook while looking for input. Only {@link #termInit} writes it here.
     *
     * <p>Field neverBored coded before 261230, commented in full on 261230.
     */
    private boolean neverBored;
    /**
     * Whether the front end is spared the per-row flush. The port of C's {@code never_frosh}: when it
     * is off, {@code Term_fresh()} in {@code ui-term.c} sends {@code TERM_XTRA_FROSH} after each row
     * it draws. Only {@link #termInit} writes it here.
     *
     * <p>Field neverFrosh coded before 261230, commented in full on 261230.
     */
    private boolean neverFrosh;

    /**
     * Where the status sidebar sits, which decides where the map starts. The port of C's
     * {@code sidebar_mode}; {@link #termInit} puts it on the left, as {@code term_init} does, and
     * nothing here reads it.
     *
     * <p>Field sidebarMode coded before 261230, commented in full on 261230.
     */
    private Sidebar sidebarMode;

    /**
     * Whether the front end tells Enter from {@code ^M} and {@code ^J}, Tab from {@code ^I}, and so
     * on. The port of C's {@code complex_input}: when it is off, {@code Term_keypress()} in
     * {@code ui-term.c} turns those control codes into the Enter, Backspace, Tab and Escape keys.
     *
     * <p>Field complexInput coded before 261230, commented in full on 261230.
     */
    private boolean complexInput;

    /**
     * The input events waiting to be read, oldest first. C's {@code key_queue} is a fixed ring of
     * {@code key_size} slots indexed by {@code key_head} and {@code key_tail}, and it forgets every
     * waiting event when it fills up. This queue grows instead, which was accepted on 261230
     * ({@code docs/Accepted_Deviations.md}).
     *
     * <p>Field keyQueue coded before 261230, changed to an {@link ArrayDeque} and commented in full
     * on 261230.
     */
    private ArrayDeque<Event> keyQueue;

    /**
     * The port of C's {@code key_xtra}, which {@code ui-term.h} declares and nothing in C uses.
     *
     * <p>Field keyXtra coded before 261230, commented in full on 261230.
     */
    private int keyXtra;

    /**
     * The terminal's width in columns, the port of C's {@code wid}. {@link #gotoXY} and
     * {@link #addstr} stop at it.
     *
     * <p>Field wid coded before 261230, commented in full on 261230.
     */
    private int wid;
    /**
     * The terminal's height in rows, the port of C's {@code hgt}. {@link #gotoXY} and
     * {@link #clearFrom} stop at it.
     *
     * <p>Field hgt coded before 261230, commented in full on 261230.
     */
    private int hgt;

    /**
     * The first row with a change waiting to be drawn, the port of C's {@code y1}.
     * {@link #termInit} sets it to the top row; the writing methods do not move it, and nothing here
     * reads it.
     *
     * <p>Field y1 coded before 261230, commented in full on 261230.
     */
    private int y1;
    /**
     * The last row with a change waiting to be drawn, the port of C's {@code y2}.
     * {@link #termInit} sets it to the bottom row; the writing methods do not move it, and nothing
     * here reads it.
     *
     * <p>Field y2 coded before 261230, commented in full on 261230.
     */
    private int y2;

    /**
     * For each row, the first column with a change waiting to be drawn: the port of C's {@code x1}
     * array. {@link #termInit} sets every entry to {@code 0}, and nothing here reads it.
     *
     * <p>Field x1 coded before 261230, commented in full on 261230.
     */
    private ArrayList<Integer> x1;
    /**
     * For each row, the last column with a change waiting to be drawn: the port of C's {@code x2}
     * array. {@link #termInit} sets every entry to the last column, and nothing here reads it.
     *
     * <p>Field x2 coded before 261230, commented in full on 261230.
     */
    private ArrayList<Integer> x2;

    /**
     * The dungeon column shown at the left edge of the map. The port of C's {@code offset_x}.
     *
     * <p>Field offsetX coded before 261230, commented in full on 261230.
     */
    private int offsetX;
    /**
     * The dungeon row shown at the top edge of the map. The port of C's {@code offset_y}.
     *
     * <p>Field offsetY coded before 261230, commented in full on 261230.
     */
    private int offsetY;

    /**
     * The port of C's {@code old}, the screen as last drawn, which {@code Term_fresh} compares with
     * {@code scr}. {@link #termInit} creates it and nothing reads it, because text goes straight to
     * the {@link Screen}.
     *
     * <p>Field old coded before 261230, commented in full on 261230.
     */
    private TermWin old;
    /**
     * The holder of the cursor's position and its "unusable" flag. In C, {@code scr} is also the
     * text waiting to be drawn; here text goes straight to the {@link Screen}, and this buffer's
     * cells stay blank.
     *
     * <p>Field scr coded before 261230, commented in full on 261230.
     */
    private TermWin scr;

    /**
     * The port of C's {@code tmp}, a "temporary" screen image that {@code ui-term.c} describes as
     * currently unused.
     *
     * <p>Field tmp coded before 261230, commented in full on 261230.
     */
    private TermWin tmp;
    /**
     * The newest saved copy of the screen, the port of C's {@code mem}, the head of the list that
     * {@code Term_save()} adds to and {@code Term_load()} takes from. {@link #termInit} empties it,
     * and nothing here reads it.
     *
     * <p>Field mem coded before 261230, commented in full on 261230.
     */
    private TermWin mem;

    /**
     * How many screen saves are waiting to be loaded, the port of C's {@code saved}.
     * {@link #termInit} zeroes it, and nothing here reads it.
     *
     * <p>Field saved coded before 261230, commented in full on 261230.
     */
    private int saved;

    /**
     * The port of C's {@code init_hook}, which {@code Term_activate()} calls the first time a
     * terminal is activated. It has no setter, so it stays {@code null}.
     *
     * <p>Field initHook coded before 261230, commented in full on 261230.
     */
    private Object initHook;
    /**
     * The port of C's {@code nuke_hook}, which {@code term_nuke()} calls to shut a terminal down. It
     * has no setter, so it stays {@code null}.
     *
     * <p>Field nukeHook coded before 261230, commented in full on 261230.
     */
    private Object nukeHook;

    /**
     * The hook for the platform's "extra" actions, such as noise, flush, clear and delay, chosen by a
     * {@code TERM_XTRA_*} code. The port of C's {@code xtra_hook}. Set with {@link #setXtraHook};
     * this class does not call it.
     *
     * <p>Field xtraHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook xtraHook;
    /**
     * The hook that moves or draws the cursor, the port of C's {@code curs_hook}. Set with
     * {@link #setCursHook}; this class does not call it.
     *
     * <p>Field cursHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook cursHook;
    /**
     * The hook that draws the cursor around a big tile, the port of C's {@code bigcurs_hook}. Set
     * with {@link #setBigcursHook}; this class does not call it.
     *
     * <p>Field bigcursHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook bigcursHook;
    /**
     * The hook that blanks a run of cells, the port of C's {@code wipe_hook}. Set with
     * {@link #setWipeHook}; this class does not call it, and blanks through {@link #outputHook}.
     *
     * <p>Field wipeHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook wipeHook;
    /**
     * The hook that draws a run of text in one colour, the port of C's {@code text_hook}. Set with
     * {@link #setTextHook}; this class does not call it, and writes through {@link #outputHook}.
     *
     * <p>Field textHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook textHook;
    /**
     * The hook that draws a run of tiles, the port of C's {@code pict_hook}. Set with
     * {@link #setPictHook}; this class does not call it.
     *
     * <p>Field pictHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook pictHook;
    /**
     * The front end's own drawing of the map overview, the port of C's {@code view_map_hook}, which
     * {@code ui-map.c} calls when it is set. Set with {@link #setViewMapHook}; this class does not
     * call it.
     *
     * <p>Field viewMapHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook viewMapHook;
    /**
     * Hook that tests whether an attr/char pair is a double-height tile. The port of C's
     * {@code dblh_hook}, which draws nothing itself; {@code null} means no pair is double-height.
     *
     * <p>Field dblhHook coded before 261230, commented in full on 261230.
     */
    private TermEventHook dblhHook;

    /**
     * Hook for text output onto the underlying display, installed once by
     * {@link #termInit} as a {@link uk.co.jackoftradesltd.frontend.screen.hooks.TermScreenHook}
     * wrapping this terminal's {@link Screen}. {@link #addstr}, {@link #termErase} and
     * {@link #clearFrom} call it directly, and the other writing methods reach it through those -
     * the boundary through which every write this class makes actually reaches the screen.
     *
     * <p>Field outputHook coded before 261230, commented in full on 261230.
     */
    private TermTextHook outputHook;

    /**
     * Initialize this terminal to the given size: reset every field, create the
     * {@link #old}/{@link #scr} buffers, the per-row change bounds and an empty key queue, and clear
     * all the front end's hooks. This is the Java port of the C original's {@code term_init}, which
     * wipes the whole struct with {@code memset} before filling it in.
     *
     * <p>Unlike C, this also takes the {@link Screen} that {@link #outputHook} is built around. It is
     * the only place {@link #outputHook} is assigned, so every write this class makes reaches the
     * screen through the {@link Screen} passed here.
     *
     * <p>Method termInit coded before 260929, updated and commented in full on 261230.
     *
     * @param width  terminal width in columns
     * @param height terminal height in rows
     * @param keys   the key queue's starting size; unlike C's {@code key_size} it is not a limit
     * @param screen the character grid the output hook draws onto
     */
    public void termInit(int width, int height, int keys, Screen screen) {
        user = null;

        userFlag = false;
        dataFlag = false;
        activeFlag = false;
        mappedFlag = false;
        totalErase = false;
        fixedShape = false;
        ickyCorner = false;
        softCursor = false;
        alwaysPict = false;
        higherPict = false;
        alwaysText = false;
        neverBored = false;
        neverFrosh = false;
        sidebarMode = Sidebar.SIDEBAR_LEFT;
        complexInput = false;
        keyQueue = new ArrayDeque<>(keys);
        keyXtra = 0;
        wid = width;
        hgt = height;
        x1 = new ArrayList<>();
        x2 = new ArrayList<>();

        old = new TermWin();
        old.init(width, height);

        scr = new TermWin();
        scr.init(width, height);

        for (int index = 0; index < height; index++) {
            x1.add(0);
            x2.add(width - 1);
        }

        y1 = 0;
        y2 = height - 1;

        totalErase = true;
        saved = 0;

        initHook = null;
        nukeHook = null;
        textHook = null;
        pictHook = null;
        viewMapHook = null;
        dblhHook = null;
        xtraHook = null;
        cursHook = null;
        bigcursHook = null;
        wipeHook = null;
        outputHook = new TermScreenHook(screen);

        data = null;
        offsetX = 0;
        offsetY = 0;
        tmp = null;
        mem = null;
    }

    /**
     * Set whether the cursor is drawn by the game; see {@link #softCursor}. C front ends assign
     * {@code soft_cursor} directly, and {@link TermData#termDataLink} switches it on here.
     *
     * <p>Function setSoftCursor coded before 261230, commented in full on 261230.
     *
     * @param softCursor true to draw the cursor in software
     */
    public void setSoftCursor(boolean softCursor) {
        this.softCursor = softCursor;
    }

    /**
     * Set whether special attr/char pairs are drawn with the picture hook; see {@link #higherPict}.
     *
     * <p>Function setHigherPict coded before 261230, commented in full on 261230.
     *
     * @param higherPict true to draw special pairs with the picture hook
     */
    public void setHigherPict(boolean higherPict) {
        this.higherPict = higherPict;
    }

    /**
     * Set whether the front end tells Enter from {@code ^M} and {@code ^J}, Tab from {@code ^I}, and
     * so on; see {@link #complexInput}.
     *
     * <p>Function setComplexInput coded before 261230, commented in full on 261230.
     *
     * @param complexInput true if the front end tells those keys apart itself
     */
    public void setComplexInput(boolean complexInput) {
        this.complexInput = complexInput;
    }

    /**
     * Install the "extra" platform-action hook; see {@link #xtraHook}. Called by
     * {@link TermData#termDataLink}, where C assigns {@code xtra_hook} directly.
     *
     * <p>Function setXtraHook coded before 261230, commented in full on 261230.
     *
     * @param xtraHook the hook to install
     */
    public void setXtraHook(TermEventHook xtraHook) {
        this.xtraHook = xtraHook;
    }

    /**
     * Install the cursor-drawing hook; see {@link #cursHook}. Called by
     * {@link TermData#termDataLink}, where C assigns {@code curs_hook} directly.
     *
     * <p>Function setCursHook coded before 261230, commented in full on 261230.
     *
     * @param cursHook the hook to install
     */
    public void setCursHook(TermEventHook cursHook) {
        this.cursHook = cursHook;
    }

    /**
     * Install the big-cursor drawing hook; see {@link #bigcursHook}. Called by
     * {@link TermData#termDataLink}, where C assigns {@code bigcurs_hook} directly.
     *
     * <p>Function setBigcursHook coded before 261230, commented in full on 261230.
     *
     * @param bigcursHook the hook to install
     */
    public void setBigcursHook(TermEventHook bigcursHook) {
        this.bigcursHook = bigcursHook;
    }

    /**
     * Install the cell-wipe hook; see {@link #wipeHook}. Called by {@link TermData#termDataLink},
     * where C assigns {@code wipe_hook} directly.
     *
     * <p>Function setWipeHook coded before 261230, commented in full on 261230.
     *
     * @param wipeHook the hook to install
     */
    public void setWipeHook(TermEventHook wipeHook) {
        this.wipeHook = wipeHook;
    }

    /**
     * Install the text-drawing hook; see {@link #textHook}. Called by
     * {@link TermData#termDataLink}, where C assigns {@code text_hook} directly.
     *
     * <p>Function setTextHook coded before 261230, commented in full on 261230.
     *
     * @param textHook the hook to install
     */
    public void setTextHook(TermEventHook textHook) {
        this.textHook = textHook;
    }

    /**
     * Install the tile-drawing hook; see {@link #pictHook}. Called by
     * {@link TermData#termDataLink}, where C assigns {@code pict_hook} directly.
     *
     * <p>Function setPictHook coded before 261230, commented in full on 261230.
     *
     * @param pictHook the hook to install
     */
    public void setPictHook(TermEventHook pictHook) {
        this.pictHook = pictHook;
    }

    /**
     * Install the hook that tests whether an attr/char pair is a double-height tile.
     *
     * <p>Function setDblhHook coded before 261230, commented in full on 261230.
     *
     * @param dblhHook the hook to install, or {@code null} for no double-height tiles
     */
    public void setDblhHook(TermEventHook dblhHook) {
        this.dblhHook = dblhHook;
    }

    /**
     * Install the map-view drawing hook; see {@link #viewMapHook}. Called by
     * {@link TermData#termDataLink}, where C assigns {@code view_map_hook} directly.
     *
     * <p>Function setViewMapHook coded before 261230, commented in full on 261230.
     *
     * @param viewMapHook the hook to install
     */
    public void setViewMapHook(TermEventHook viewMapHook) {
        this.viewMapHook = viewMapHook;
    }

    /**
     * Attach the front end's window data to this terminal; see {@link #data}. Called by
     * {@link TermData#termDataLink}, where C assigns {@code data} directly.
     *
     * <p>Function setData coded before 261230, commented in full on 261230.
     *
     * @param data the window data
     */
    public void setData(TermData data) {
        this.data = data;
    }

    /**
     * Get the front end's window data for this terminal, as C reads {@code data} directly.
     *
     * <p>Function getTermData coded before 261230, commented in full on 261230.
     *
     * @return the window data, or {@code null} if none has been attached since {@link #termInit}
     */
    public TermData getTermData() {
        return data;
    }

    /**
     * Move the cursor to a given cell, the Java port of the C original's
     * {@code Term_gotoxy} ({@code [C] src/ui-term.c}). An out-of-range {@code x} or
     * {@code y} leaves the cursor exactly where it was and returns {@code -1}; C's own
     * comment on {@code Term_gotoxy} - "illegal requests do not move the cursor" - is
     * exactly this behaviour, not a Java addition.
     *
     * <p>Bounds are checked against {@link #wid}/{@link #hgt}, this terminal's own stored
     * dimensions from {@link #termInit}, matching C's {@code Term->wid}/{@code Term->hgt} -
     * not the front end's live window size, which can differ from what this terminal was
     * initialized to.
     *
     * <p>On success, writes the new column and row into {@link #scr} via
     * {@link TermWin#setCx}/{@link TermWin#setCy}, then clears the cursor's "unused" flag
     * with {@link TermWin#setCu}, matching {@code Term->scr->cx}/{@code cy}/{@code cu} in
     * that order.
     *
     * <p>Function gotoXY coded on 260909, commented in full on 260909.
     *
     * @param x the target column
     * @param y the target row
     * @return {@code 0} on success, {@code -1} if the coordinate is outside the terminal
     */
    public int gotoXY(int x, int y) {
        if (x < 0 || y < 0 || x >= this.wid || y >= this.hgt) return -1;

        scr.setCx(x);
        scr.setCy(y);
        scr.setCu(false);

        return 0;
    }

    /**
     * Move the cursor to a cell and write a coloured string there, the Java port of the
     * C original's {@code c_put_str} ({@code [C] src/ui-output.c}). Makes one call to
     * {@link #termPutstr}, as {@code c_put_str} does to {@code Term_putstr}.
     *
     * <p>An out-of-range {@code row}/{@code col} leaves the screen untouched and returns
     * {@code -1}. C's {@code c_put_str} is {@code void} and discards this outcome; the Java port
     * keeps it. The positive count {@link #termPutstr} returns when the string reaches the right
     * edge is not passed on: it is reported as {@code 0}.
     *
     * <p>The string is always written with C's {@code n = -1} ("no explicit length"),
     * matching the fixed {@code -1} that {@code c_put_str} passes to {@code Term_putstr}.
     *
     * <p>Function cPutStr coded on 260910, updated and commented in full on 261230.
     *
     * @param colour the colour to draw the string in
     * @param str    the string to write
     * @param row    the row to write it on
     * @param col    the column to start at
     * @return {@code 0} on success, {@code -1} if the coordinate is outside the terminal
     */
    public int cPutStr(ColourEnum colour, String str, int row, int col) {
        int result = termPutstr(col, row, -1, colour, str);

        if (result < 0) return -1;
        return 0;
    }

    /**
     * As {@link #cPutStr}, but always in {@link ColourEnum#COLOUR_WHITE}, the Java port
     * of the C original's {@code put_str} ({@code [C] src/ui-output.c}).
     *
     * <p>Function putStr coded on 260910, commented in full on 260910.
     *
     * @param str the string to write
     * @param row the row to write it on
     * @param col the column to start at
     * @return {@code 0} on success, {@code -1} if the coordinate is outside the terminal
     */
    public int putStr(String str, int row, int col) {
        return cPutStr(ColourEnum.COLOUR_WHITE, str, row, col);
    }

    /**
     * Move the cursor to a cell and write a string there in white, clearing the rest of
     * that row first, the Java port of the C original's {@code prt} ({@code [C] src/ui-output.c}).
     * Delegates entirely to {@link #cPrt} in {@link ColourEnum#COLOUR_WHITE}, matching
     * {@code prt}'s own delegation to {@code c_prt}.
     *
     * <p>Function prt coded on 260910, commented in full on 261230.
     *
     * @param str the string to write
     * @param row the row to write it on
     * @param col the column to start at
     */
    public void prt(String str, int row, int col) {
        cPrt(ColourEnum.COLOUR_WHITE, str, row, col);
    }

    /**
     * Write a coloured string at a cell, first clearing the rest of that row, the Java
     * port of the C original's {@code c_prt} ({@code [C] src/ui-output.c}). C does this in
     * two steps - {@code Term_erase(col, row, 255)} then {@code Term_addstr(-1, attr, str)}
     * - and the Java port keeps exactly that shape, composing {@link #termErase} (the port
     * of {@code Term_erase}) with {@link #addstr}. Neither step's outcome is
     * checked before the other runs, matching {@code c_prt} calling both unconditionally.
     *
     * <p>Unlike {@link #cPutStr}, this reports nothing: C's {@code c_prt} is {@code void}, and the
     * value {@link #addstr} returns is ignored, as C ignores it. An out-of-range
     * {@code row}/{@code col} is not rejected up front either - {@link #termErase} does nothing for
     * one (mirroring {@code Term_erase}'s own {@code Term_gotoxy} guard), after which
     * {@link #addstr} still runs and writes at whatever cursor position was already current, or
     * writes nothing if that cursor is unusable.
     *
     * <p>Function cPrt coded on 260910, commented in full on 261230.
     *
     * @param colour the colour to draw the string in
     * @param str    the string to write
     * @param row    the row to write it on
     * @param col    the column to start at
     */
    public void cPrt(ColourEnum colour, String str, int row, int col) {
        termErase(col, row, 255);
        addstr(-1, colour, str);
    }

    /**
     * Place the cursor at a cell and blank {@code n} characters from it, the Java port of
     * the C original's {@code Term_erase} ({@code [C] src/ui-term.c}). Delegates the move
     * to {@link #gotoXY}; an out-of-range {@code col}/{@code row} leaves the cursor
     * untouched and this method returns immediately without writing anything, matching
     * C's {@code if (Term_gotoxy(x, y)) return (-1);} guard. That guard was missing on
     * first port - an out-of-range column fell through to {@link #outputHook}, which
     * clipped it rather than rejecting it, so a row could still end up written to for a
     * call meant to touch nothing; {@code uk.co.jackoftradesltd.frontend.screen.TermPrtTest}
     * caught it and the guard was added on 260916.
     *
     * <p>On success, writes {@code n} spaces in {@link ColourEnum#COLOUR_WHITE} through
     * {@link #outputHook}, the port of C filling {@code Term->scr->a}/{@code c} with the
     * blank attr/char pair for that run. The right-edge clipping C does itself with
     * {@code if (x + n > w) n = w - x;} happens inside the hook here instead, not in this
     * method.
     *
     * <p>A negative {@code n} moves the cursor and blanks nothing, because C's blanking loop never
     * starts. It is handled on its own here because {@link String#repeat} throws on a negative
     * count.
     *
     * <p>{@code void} rather than returning C's {@code errr}: neither {@link #cPrt} nor the health
     * bar in {@link uk.co.jackoftradesltd.frontend.screen.handlers.HandlersHolder HandlersHolder}
     * needs the outcome.
     *
     * <p>Function termErase coded on 260910, updated and commented in full on 261230.
     *
     * @param col the column to start blanking at
     * @param row the row to blank
     * @param n   how many characters to blank; negative blanks none
     */
    public void termErase(int col, int row, int n) {
        if (n < 0) {
            gotoXY(col, row);
            return;
        }

        String spaces = " ".repeat(n);
        if (gotoXY(col, row) == -1) return;
        outputHook.putStr(col, row, n, ColourEnum.COLOUR_WHITE, spaces);
    }

    /**
     * Move to a cell and add a string there with an explicit maximum length, the Java
     * port of the C original's {@code Term_putstr} ({@code [C] src/ui-term.c}). Delegates
     * the move to {@link #gotoXY} and the write to {@link #addstr}, matching C's own two
     * internal steps ({@code Term_gotoxy} then {@code Term_addstr}); C additionally guards
     * on a null {@code Term} pointer before either step, which has no equivalent here
     * since this method can only run on an already-constructed {@code Term}.
     *
     * <p>Propagates whichever step returns non-zero first, exactly as given.
     * {@link #gotoXY} only ever returns {@code 0} or {@code -1}, so checking it against
     * {@code -1} and returning {@code -1} are equivalent; {@link #addstr}'s result is
     * returned unchanged, matching C's {@code if ((res = ...) != 0) return (res);} pattern used for
     * both steps. {@link #addstr} cannot return its {@code -1} for an unusable cursor here, because
     * a successful {@link #gotoXY} has just made the cursor usable.
     *
     * <p>Function termPutstr coded on 260910, renamed from {@code putstr} and commented in full on
     * 261230.
     *
     * @param x      the column to start at
     * @param y      the row to write on
     * @param n      the maximum number of characters to write; negative means "as many
     *               as fit"
     * @param colour the colour to draw the string in
     * @param str    the string to write
     * @return {@code 0} if the string ends short of the right edge, {@code -1} if the coordinate is
     * out of range, or a positive count of characters written if the string reaches the right edge,
     * whether or not any of it was cut off
     */
    public int termPutstr(int x, int y, int n, ColourEnum colour, String str) {
        int output = gotoXY(x, y);
        if (output == -1) return -1;

        output = addstr(n, colour, str);
        return output;
    }

    /**
     * At the cursor's current position, write up to {@code length} characters of a
     * string and advance the cursor, the Java port of the C original's
     * {@code Term_addstr} ({@code [C] src/ui-term.c}). A negative {@code length} means
     * "as many as fit", ported as {@code wid + 1} - deliberately one past the terminal
     * width, since the usable length is still capped below by both the string's own
     * length and, if needed, the distance remaining to the right edge.
     *
     * <p>Width is read from {@link #wid}, this terminal's own stored width from
     * {@link #termInit} - matching C's {@code Term->wid} - not any front end's live
     * window size, for the same reason given on {@link #gotoXY}.
     *
     * <p>A cursor already marked unusable ({@link TermWin#getCu}) writes nothing and
     * returns {@code -1} immediately, before anything else is computed - matching C's
     * {@code if (Term->scr->cu) return (-1);} guard. Otherwise, if the requested run
     * would reach or pass {@link #wid}, it is clipped to the columns actually remaining
     * ({@code wid - cx}), that clipped count becomes both the number of characters
     * written and the returned value, and the cursor is marked unusable via
     * {@link TermWin#setCu} for next time - matching C's
     * {@code if (cx + n >= w) res = n = w - cx;} followed by {@code if (res) cu = 1;}.
     *
     * <p>Function addstr coded on 260910, commented in full on 261230.
     *
     * @param length the maximum number of characters to write; negative means "as many
     *               as fit"
     * @param colour the colour to draw the string in
     * @param str    the string to write
     * @return {@code 0} if the string ends short of the right edge, {@code -1} if the cursor was
     * already unusable, or a positive count of characters written if the string reaches the right
     * edge, whether or not any of it was cut off
     */
    public int addstr(int length, ColourEnum colour, String str) {
        // Is the cursor usable
        if (scr.getCu()) return -1;

        // Get the maximal length
        int k = (length < 0) ? wid + 1 : length;

        // Get the usable string length
        int strLength = str.codePointCount(0, str.length());
        int n = Math.min(k, strLength);

        int res = 0;
        // Check we don't overrun the screen. The >= is C's: a string that exactly fills the row also
        // returns its length and leaves the cursor unusable, though nothing is cut off.
        if (scr.getCx() + n >= wid) {
            n = wid - scr.getCx();
            res = n;
        }

        outputHook.putStr(scr.getCx(), scr.getCy(), n, colour, str);

        scr.setCx(scr.getCx() + n);

        if (res != 0) scr.setCu(true);

        return res;
    }

    /**
     * Blanks every row from {@code row} to the bottom of the terminal, the Java port of C's
     * {@code clear_from} ({@code [C] src/ui-input.c}). Height is read from {@link #hgt}, this
     * terminal's own stored height from {@link #termInit} - matching C's {@code Term->hgt} -
     * not any front end's live window size, for the same reason given on {@link #gotoXY}.
     *
     * <p>Each row from {@code row} up to but not including {@link #hgt} is erased through
     * {@link TermTextHook#erase}, called with a column count of {@code 255} - deliberately
     * larger than any real row width, as in C, since the boundary this hook implements clips
     * it to the row's remaining columns rather than needing the exact count - matching C's
     * {@code for (y = row; y < Term->hgt; y++) Term_erase(0, y, 255);}. A {@code row} already
     * at or past {@link #hgt} clears nothing.
     *
     * <p>The cursor ends usable at column {@code 0} of the last row, whichever row the clearing
     * started from, because each {@code Term_erase} in C's loop moves it. It stays where it was when
     * there is nothing to clear. {@link TermTextHook#erase} does not move the cursor, so this method
     * does it with one {@link #gotoXY} after the loop.
     *
     * <p>Function clearFrom coded on 260910, updated and commented in full on 261230.
     *
     * @param row the first row to clear; rows above it are left untouched
     */
    public void clearFrom(int row) {
        for (int index = row; index < hgt; index++) {
            outputHook.erase(0, index, 255);
        }

        if (row < hgt)
            gotoXY(0, hgt - 1);
    }

    /**
     * Get the terminal's width: the {@code w} half of C's {@code Term_get_size}
     * ({@code [C] src/ui-term.c}). C answers 80 when there is no terminal, a case that cannot arise
     * here.
     *
     * <p>Function getWid coded on 261230, commented in full on 261230.
     *
     * @return the width in columns, as given to {@link #termInit}
     */
    public int getWid() {
        return wid;
    }

    /**
     * Get the terminal's height: the {@code h} half of C's {@code Term_get_size}
     * ({@code [C] src/ui-term.c}). C answers 24 when there is no terminal, a case that cannot arise
     * here.
     *
     * <p>Function getHgt coded on 261230, commented in full on 261230.
     *
     * @return the height in rows, as given to {@link #termInit}
     */
    public int getHgt() {
        return hgt;
    }
}