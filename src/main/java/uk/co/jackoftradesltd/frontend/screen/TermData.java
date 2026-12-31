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

import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.screen.hooks.TermCursorWin;
import uk.co.jackoftradesltd.frontend.screen.hooks.TermPictWin;
import uk.co.jackoftradesltd.frontend.screen.hooks.TermViewMapWin;
import uk.co.jackoftradesltd.frontend.screen.hooks.TermXtraWin;

import java.util.ArrayList;
import java.util.Objects;

/**
 * Per-window front-end state for one terminal, pairing a logical {@link Term} with the
 * {@link Window} that draws it and all the platform geometry (position, size, fonts, tile
 * sizes) needed to lay it out. This is the Java port of the C original's {@code term_data}
 * struct ({@code [C] src/win/win-term.h}, {@code struct _term_data}), which the Windows front
 * end uses to track each game window as a {@code term t} and an {@code HWND w} side by side -
 * exactly what {@link #t} and {@link #window} are here. Neither {@link Term} nor {@link Window}
 * refers to the other; this class is the one place they meet.
 *
 * <p>Not every C field has a Java counterpart. {@code dwStyle}/{@code dwExStyle} (raw Win32
 * window-style bits) have nothing to port to, since {@link Window} extends {@code JFrame}
 * rather than wrapping an {@code HWND} directly; {@code font_want}/{@code font_file}/
 * {@code font_id} (the font resource itself, as opposed to its pixel cell size) likewise have no
 * counterpart, since this front end measures its font once in {@code SwingUI.init} rather than
 * storing a font handle per window.
 *
 * <p>Nothing sets these fields yet, so they stay at {@code 0} or {@code false}, and so do the
 * getters that read them:
 * <ul>
 *   <li>position and size: {@link #posX}, {@link #posY}, {@link #sizeWidth}, {@link #sizeHeight};</li>
 *   <li>borders: {@link #sizeOW1}, {@link #sizeOH1}, {@link #sizeOW2}, {@link #sizeOH2};</li>
 *   <li>flags: {@link #sizeHack}, {@link #xtraHack}, {@link #visible}, {@link #maximized},
 *       {@link #bizarre}, {@link #mapActive};</li>
 *   <li>cell sizes: {@link #fontWidth}, {@link #fontHeight}, {@link #tileWidth},
 *       {@link #tileHeight}, {@link #mapTileWidth}, {@link #mapTileHeight}.</li>
 * </ul>
 * C's {@code init_windows} ({@code [C] src/main-win.c}) starts the main window visible, with borders
 * of 2, at position 30, 20.
 *
 * <p>Class TermData coded before 260909, commented in full on 260916, comment updated on 261230.
 *
 * @author Rowan Crowther
 */
public class TermData {
    /**
     * The starting value of {@link #rows}: the 24 that C's {@code init_windows}
     * ({@code [C] src/main-win.c}) gives every window.
     *
     * <p>Field ROWS_INIT coded on 261230, commented in full on 261230.
     */
    private static final int ROWS_INIT = 24;

    /**
     * The starting value of {@link #cols}: the 80 that C's {@code init_windows}
     * ({@code [C] src/main-win.c}) gives every window.
     *
     * <p>Field COLS_INIT coded on 261230, commented in full on 261230.
     */
    private static final int COLS_INIT = 80;

    /**
     * The starting value of {@link #keys}: the 1024 that C's {@code init_windows}
     * ({@code [C] src/main-win.c}) gives the main window. C gives each sub-window 16.
     *
     * <p>Field KEYS_INIT coded on 261230, commented in full on 261230.
     */
    private static final int KEYS_INIT = 1024;

    /**
     * A place for this window's title, always blank and never read; {@link SwingUI#init()} sets the
     * title shown on screen. The Java counterpart of the C original's {@code const char *s}
     * ({@code [C] src/win/win-term.h}), which {@code init_windows} ({@code [C] src/main-win.c})
     * takes from {@code angband_term_name} and passes to {@code CreateWindowEx} as the title.
     *
     * <p>Field screenTitle coded before 260916, commented in full on 260916, comment updated on
     * 261230.
     */
    private final String screenTitle;
    /**
     * The logical terminal this window backs - the Java counterpart of the C original's
     * embedded {@code term t} ({@code [C] src/win/win-term.h}, {@code struct _term_data}).
     * C reaches it by direct struct access, {@code td->t}; Java holds it by reference and
     * binds it in {@link #termDataLink}.
     *
     * <p>Field t coded before 260909, commented in full on 260916.
     */
    private Term t;
    /**
     * The platform window this terminal draws into - the Java counterpart of the C original's
     * {@code HWND w} ({@code [C] src/win/win-term.h}), or a curses front end's
     * {@code WINDOW *win} ({@code [C] src/main-gcu.c}). Paired with {@link #t} here rather than
     * held by it, or holding it in turn.
     *
     * <p>Field window coded before 260909, commented in full on 260916.
     */
    private Window window;
    /**
     * The drawable grid this terminal's text output hook writes into once
     * {@link #termDataLink} binds a {@link Term} - the destination
     * {@link uk.co.jackoftradesltd.frontend.screen.hooks.TermScreenHook TermScreenHook}
     * ultimately reaches through {@code screen.root()}. Has no counterpart field in the C
     * original's {@code term_data}: C's Windows front end draws straight onto the {@code HWND}
     * via GDI calls made from the hook functions themselves, with no separate grid object to
     * hand the terminal.
     *
     * <p>Field screen coded before 260909, commented in full on 260916.
     */
    private Screen screen;
    /**
     * Starting size of this terminal's key-input queue, in events - the Java counterpart of the
     * C original's {@code uint keys} ({@code [C] src/win/win-term.h}), which
     * {@code term_data_link} ({@code [C] src/main-win.c}) passes straight into
     * {@code term_init} as the queue size; here {@link #termDataLink} passes it the same way
     * into {@link Term#termInit}. In C it is a limit; in Java the queue grows past it.
     *
     * <p>Field keys coded before 260916, commented in full on 261230.
     */
    private int keys;

    /**
     * Number of text rows in this terminal - the Java counterpart of the C original's
     * {@code uint16_t rows} ({@code [C] src/win/win-term.h}), passed into {@link Term#termInit}
     * by {@link #termDataLink} the same way {@code term_data_link} passes {@code td->rows} into
     * {@code term_init}.
     *
     * <p>Field rows coded before 260916, commented in full on 260916.
     */
    private int rows;
    /**
     * Number of text columns in this terminal - the Java counterpart of the C original's
     * {@code uint16_t cols} ({@code [C] src/win/win-term.h}), passed into {@link Term#termInit}
     * by {@link #termDataLink} the same way {@code term_data_link} passes {@code td->cols} into
     * {@code term_init}.
     *
     * <p>Field cols coded before 260916, commented in full on 260916.
     */
    private int cols;

    /**
     * Window X position on screen, in pixels - the Java counterpart of the C original's
     * {@code uint pos_x} ({@code [C] src/win/win-term.h}), which {@code init_windows}
     * ({@code [C] src/main-win.c}) reads into the {@code WINDOWPLACEMENT} it hands
     * {@code SetWindowPlacement}.
     *
     * <p>Field posX coded before 260916, commented in full on 260916.
     */
    private int posX;
    /**
     * Window Y position on screen, in pixels - the Java counterpart of the C original's
     * {@code uint pos_y} ({@code [C] src/win/win-term.h}), read the same way as {@link #posX}.
     *
     * <p>Field posY coded before 260916, commented in full on 260916.
     */
    private int posY;
    /**
     * Width in pixels of the whole window, frame included - the Java counterpart of the C
     * original's {@code uint size_wid} ({@code [C] src/win/win-term.h}). C does not load it: its
     * {@code term_getsize} ({@code [C] src/main-win.c}) works it out from {@link #cols}, the tile
     * width and the two side borders, and {@code init_windows} and {@code term_window_resize}, in
     * the same file, size the window with it.
     *
     * <p>Field sizeWidth coded before 260916, commented in full on 261230.
     */
    private int sizeWidth;
    /**
     * Height in pixels of the whole window, frame included - the Java counterpart of the C
     * original's {@code uint size_hgt} ({@code [C] src/win/win-term.h}), worked out and used as
     * {@link #sizeWidth} is, from {@link #rows}, the tile height and the top and bottom borders.
     *
     * <p>Field sizeHeight coded before 260916, commented in full on 261230.
     */
    private int sizeHeight;
    /**
     * Left border offset (outer width 1) used when sizing the client area - the Java
     * counterpart of the C original's {@code uint size_ow1} ({@code [C] src/win/win-term.h}).
     * The drawing hooks in {@code [C] src/main-win.c}, such as {@code Term_text_win}, add it to a
     * column's pixel offset. {@code term_getsize}, in the same file, adds it and {@link #sizeOW2}
     * when working out the window's width from {@link #cols} and the tile width.
     *
     * <p>Field sizeOW1 coded before 260916, commented in full on 260916, comment updated on 261230.
     */
    private int sizeOW1;
    /**
     * Top border offset (outer height 1) used when sizing the client area - the Java
     * counterpart of the C original's {@code uint size_oh1} ({@code [C] src/win/win-term.h}),
     * used the same way as {@link #sizeOW1} but for row offsets and paired with
     * {@link #sizeOH2}.
     *
     * <p>Field sizeOH1 coded before 260916, commented in full on 260916.
     */
    private int sizeOH1;
    /**
     * Right border offset (outer width 2) used when sizing the client area - the Java
     * counterpart of the C original's {@code uint size_ow2} ({@code [C] src/win/win-term.h}),
     * added to {@link #sizeOW1} when deriving total window width from {@link #cols} and the
     * tile width.
     *
     * <p>Field sizeOW2 coded before 260916, commented in full on 260916.
     */
    private int sizeOW2;
    /**
     * Bottom border offset (outer height 2) used when sizing the client area - the Java
     * counterpart of the C original's {@code uint size_oh2} ({@code [C] src/win/win-term.h}),
     * added to {@link #sizeOH1} when deriving total window height from {@link #rows} and the
     * tile height.
     *
     * <p>Field sizeOH2 coded before 260916, commented in full on 260916.
     */
    private int sizeOH2;

    /**
     * Re-entrancy guard set while a resize is being processed - the Java counterpart of the
     * C original's {@code bool size_hack} ({@code [C] src/win/win-term.h}). {@code WM_SIZE}
     * handling ({@code [C] src/main-win.c}) checks this at entry and returns immediately if it
     * is set, so the {@code ShowWindow} calls it makes on sub-windows while resizing cannot
     * recursively re-enter the same handler; {@code init_windows} sets it the same way around
     * its own initial {@code ShowWindow} call.
     *
     * <p>Field sizeHack coded before 260916, commented in full on 260916.
     */
    private boolean sizeHack;
    /**
     * Re-entrancy guard for an "extra" terminal action - the Java counterpart of the C
     * original's {@code bool xtra_hack} ({@code [C] src/win/win-term.h}). Declared on the
     * struct in the C original but never read or written anywhere in it at this version, so it
     * is dead there; this field mirrors that and is currently unused in the port as well.
     *
     * <p>Field xtraHack coded before 260916, commented in full on 260916.
     */
    private boolean xtraHack;

    /**
     * Whether this window is currently visible - the Java counterpart of the C original's
     * {@code bool visible} ({@code [C] src/win/win-term.h}), which the sub-window show/hide
     * loops in {@code init_windows} and the {@code WM_SIZE} handler ({@code [C]
     * src/main-win.c}) read to decide which windows to {@code ShowWindow}.
     *
     * <p>Field visible coded before 260916, commented in full on 260916.
     */
    private boolean visible;
    /**
     * Whether this window is maximized - the Java counterpart of the C original's
     * {@code bool maximized} ({@code [C] src/win/win-term.h}). C keeps it between runs:
     * {@code load_prefs_aux} reads it from the ini file, {@code save_prefs_aux} sets it from the
     * window's current placement and writes it back, and {@code init_windows} adds
     * {@code WS_MAXIMIZE} to the main window's style when it is set (all in
     * {@code [C] src/main-win.c}).
     *
     * <p>Field maximized coded before 260916, commented in full on 261230.
     */
    private boolean maximized;
    /**
     * Whether the "bizarre" display workaround is enabled for this window - the Java
     * counterpart of the C original's {@code bool bizarre} ({@code [C] src/win/win-term.h}), a
     * user-toggleable, ini-file-backed setting. When set (or when the tile size does not match
     * the font size), the C original's glyph-drawing code takes a slower path that erases the
     * whole cell rectangle before drawing, rather than relying on the font's own background
     * fill ({@code [C] src/main-win.c}).
     *
     * <p>Field bizarre coded before 260916, commented in full on 260916.
     */
    private boolean bizarre;

    /**
     * Character cell width in pixels for the current font - the Java counterpart of the C
     * original's {@code uint font_wid} ({@code [C] src/win/win-term.h}). C tracks the font
     * resource itself alongside this, in {@code font_want}/{@code font_file}/{@code font_id};
     * this front end has no counterpart to those fields, per the class-level note.
     *
     * <p>Field fontWidth coded before 260916, commented in full on 260916.
     */
    private int fontWidth;
    /**
     * Character cell height in pixels for the current font - the Java counterpart of the C
     * original's {@code uint font_hgt} ({@code [C] src/win/win-term.h}), tracked the same way
     * as {@link #fontWidth}.
     *
     * <p>Field fontHeight coded before 260916, commented in full on 260916.
     */
    private int fontHeight;

    /**
     * Width in pixels of one cell of the grid, for text and graphics tiles alike - the Java
     * counterpart of the C original's {@code uint tile_wid} ({@code [C] src/win/win-term.h}). C's
     * {@code term_getsize} ({@code [C] src/main-win.c}) works out the window's width from it. It can
     * differ from {@link #fontWidth}, and {@code Term_text_win} then centres each character in its
     * cell.
     *
     * <p>Field tileWidth coded before 260916, commented in full on 260916, comment updated on 261230.
     */
    private int tileWidth;
    /**
     * Height in pixels of one cell of the grid, for text and graphics tiles alike - the Java
     * counterpart of the C original's {@code uint tile_hgt} ({@code [C] src/win/win-term.h}), used
     * the same way as {@link #tileWidth}.
     *
     * <p>Field tileHeight coded before 260916, commented in full on 260916, comment updated on
     * 261230.
     */
    private int tileHeight;

    /**
     * Tile width in pixels when drawing the reduced-scale map view - the Java counterpart of
     * the C original's {@code uint map_tile_wid} ({@code [C] src/win/win-term.h}), derived from
     * {@link #tileWidth} scaled down to fit the whole level in the window and used in place of
     * it, for drawing, only while {@link #mapActive} is set.
     *
     * <p>Field mapTileWidth coded before 260916, commented in full on 260916.
     */
    private int mapTileWidth;
    /**
     * Tile height in pixels when drawing the reduced-scale map view - the Java counterpart of
     * the C original's {@code uint map_tile_hgt} ({@code [C] src/win/win-term.h}), related to
     * {@link #tileHeight} the same way {@link #mapTileWidth} is related to {@link #tileWidth}.
     *
     * <p>Field mapTileHeight coded before 260916, commented in full on 260916.
     */
    private int mapTileHeight;

    /**
     * Whether the reduced-scale map view is currently active in this window - the Java
     * counterpart of the C original's {@code bool map_active} ({@code [C] src/win/win-term.h}),
     * which gates whether drawing code reads {@link #mapTileWidth}/{@link #mapTileHeight} in
     * place of {@link #tileWidth}/{@link #tileHeight}.
     *
     * <p>Field mapActive coded before 260916, commented in full on 260916.
     */
    private boolean mapActive;

    /**
     * Create a terminal-window descriptor of the starting size, {@link #COLS_INIT} columns by
     * {@link #ROWS_INIT} rows, which is what {@code init_windows} ({@code [C] src/main-win.c})
     * gives every window. {@link #TermData(int, int)} does the work.
     *
     * <p>Constructor TermData coded before 260916, updated and commented in full on 261230.
     */
    public TermData() {
        this(COLS_INIT, ROWS_INIT);
    }

    /**
     * Create a terminal-window descriptor of the given size, with a blank title, its own blank
     * {@link Screen} and a key queue of {@link #KEYS_INIT}. The {@link Term} and the {@link Window}
     * are attached later, by {@link #termDataLink} and {@link #setWindow}. No direct C counterpart:
     * C keeps its {@code term_data} entries in a fixed {@code data[MAX_TERM_DATA]} array and
     * {@code init_windows} ({@code [C] src/main-win.c}) fills them in.
     *
     * <p>The {@link Screen}'s grid and the size {@link #termDataLink} gives the {@link Term} both come
     * from these two numbers, so every cell of the terminal has a cell on the grid. The columns come
     * first here, as in C's {@code term_init}, but {@link CellGrid} takes the rows first.
     *
     * <p>A size below 1 is not raised to 1, as C's {@code term_getsize} does.
     *
     * <p>Constructor TermData coded on 261230, commented in full on 261230.
     *
     * @param cols the width in columns
     * @param rows the height in rows
     */
    public TermData(int cols, int rows) {
        screenTitle = "";
        CellGrid screenCellGrid = new CellGrid(rows, cols);
        screen = new Screen(screenCellGrid, new ArrayList<>());
        this.cols = cols;
        this.rows = rows;
        keys = KEYS_INIT;
    }

    /**
     * Get the {@link Screen} this terminal writes to, so that the front end can publish it. It is the
     * one built with this object, not a copy. No C counterpart; see {@link #screen}.
     *
     * <p>Function getScreen coded on 261230, commented in full on 261230.
     *
     * @return this terminal's screen
     */
    public Screen getScreen() {
        return screen;
    }

    /**
     * Whether the reduced-scale map view is active. No dedicated C function backs this - the
     * original reads {@code td->map_active} ({@code [C] src/win/win-term.h}) directly, since
     * {@code term_data} is a plain struct with no accessor of its own.
     *
     * <p>Function isMapActive coded before 260916, commented in full on 260916.
     *
     * @return whether the reduced-scale map view is active
     */
    public boolean isMapActive() {
        return mapActive;
    }

    /**
     * The width in pixels of one cell of the grid, for text and graphics tiles alike. The port of
     * reading C's {@code td->tile_wid} ({@code [C] src/win/win-term.h}) directly; there is no
     * dedicated getter function in the original.
     *
     * <p>Function getTileWidth coded before 260916, commented in full on 260916, comment updated on
     * 261230.
     *
     * @return the cell width in pixels
     */
    public int getTileWidth() {
        return tileWidth;
    }

    /**
     * The height in pixels of one cell of the grid, for text and graphics tiles alike. The port of
     * reading C's {@code td->tile_hgt} ({@code [C] src/win/win-term.h}) directly; there is no
     * dedicated getter function in the original.
     *
     * <p>Function getTileHeight coded before 260916, commented in full on 260916, comment updated on
     * 261230.
     *
     * @return the cell height in pixels
     */
    public int getTileHeight() {
        return tileHeight;
    }

    /**
     * The bottom border offset used when sizing the client area. The port of reading C's
     * {@code td->size_oh2} ({@code [C] src/win/win-term.h}) directly; there is no dedicated
     * getter function in the original.
     *
     * <p>Function getSizeOH2 coded before 260916, commented in full on 260916.
     *
     * @return the bottom border offset
     */
    public int getSizeOH2() {
        return sizeOH2;
    }

    /**
     * The right border offset used when sizing the client area. The port of reading C's
     * {@code td->size_ow2} ({@code [C] src/win/win-term.h}) directly; there is no dedicated
     * getter function in the original.
     *
     * <p>Function getSizeOW2 coded before 260916, commented in full on 260916.
     *
     * @return the right border offset
     */
    public int getSizeOW2() {
        return sizeOW2;
    }

    /**
     * The top border offset used when sizing the client area. The port of reading C's
     * {@code td->size_oh1} ({@code [C] src/win/win-term.h}) directly; there is no dedicated
     * getter function in the original.
     *
     * <p>Function getSizeOH1 coded before 260916, commented in full on 260916.
     *
     * @return the top border offset
     */
    public int getSizeOH1() {
        return sizeOH1;
    }

    /**
     * The left border offset used when sizing the client area. The port of reading C's
     * {@code td->size_ow1} ({@code [C] src/win/win-term.h}) directly; there is no dedicated
     * getter function in the original.
     *
     * <p>Function getSizeOW1 coded before 260916, commented in full on 260916.
     *
     * @return the left border offset
     */
    public int getSizeOW1() {
        return sizeOW1;
    }

    /**
     * Bind a logical {@link Term} to this window and wire up its hooks. Uses {@code term} if
     * one is given, or creates a fresh {@link Term} otherwise, initializes it to this window's
     * column/row/key sizes, enables soft-cursor / complex-input / higher-pict modes, and
     * installs the "extra", cursor, big-cursor and picture hooks. This is the Java
     * port of the C original's {@code term_data_link} ({@code [C] src/main-win.c}), which always
     * links the {@code term} embedded in its own {@code term_data}; the {@code term} parameter
     * here exists only because Java has no equivalent embedded field to take the address of.
     *
     * <p>The double-height hook is left {@code null}, matching {@code t->dblh_hook = NULL} in
     * the C original - this front end installs no double-height hook at link time; C only wires
     * one up later, conditionally on the "overdraw" graphics setting, elsewhere in
     * {@code src/main-win.c}.
     *
     * <p>The "extra" hook is a {@link TermXtraWin}, for C's {@code Term_xtra_win}. The cursor and
     * big-cursor hooks are two separate {@link TermCursorWin} objects, for {@code Term_curs_win} and
     * {@code Term_bigcurs_win}, and the picture hook is a {@link TermPictWin}, for
     * {@code Term_pict_win}. C's {@code text_hook} and {@code wipe_hook} are not set here, because
     * {@link Term#termInit} installs one hook that does both jobs. C also sets
     * {@code view_map_hook}; that line is commented out here until {@link TermViewMapWin} draws
     * something, so the hook stays {@code null}.
     *
     * <p>Last, the {@link Term} is pointed back at this object, as C sets {@code t->data = td}.
     *
     * <p>Each call with {@code null} builds another {@link Term} and drops the one bound before,
     * where C would initialize the same embedded {@code term} again.
     *
     * <p>Function termDataLink coded on 260916, commented in full on 261230, updated on 261231 to
     * give each hook its own class.
     *
     * @param term the terminal to link, or {@code null} to create a new one
     */
    public void termDataLink(Term term) {
        t = Objects.requireNonNullElseGet(term, Term::new);

        // This has to come first: it clears every flag, every hook and the link back to this object,
        // as the memset in C's term_init does.
        t.termInit(cols, rows, keys, screen);

        t.setSoftCursor(true);
        t.setComplexInput(true);
        t.setHigherPict(true);

        t.setXtraHook(new TermXtraWin());
        t.setCursHook(new TermCursorWin());
        t.setBigcursHook(new TermCursorWin());
        t.setPictHook(new TermPictWin());

        // Purposefully null - will be installed later if the graphics mode changes.
        t.setDblhHook(null);
        // TODO: replace this line once TermViewMapWin.viewMap() does something
        // t.setViewMapHook(new TermViewMapWin());

        t.setData(this);
    }

    /**
     * The logical {@link Term} bound to this window. No dedicated C function backs this -
     * the original reaches the same value with the direct struct access {@code td->t},
     * since {@code term_data.t} ({@code [C] src/win/win-term.h}) is an embedded
     * {@code term}, not a pointer.
     *
     * <p>It is {@code null} until {@link #termDataLink} has been called. C's embedded {@code term}
     * always exists, zeroed until {@code term_init} fills it in.
     *
     * <p>Function getTerm coded on 260909, commented in full on 261230.
     *
     * @return the logical {@link Term} bound to this window, or {@code null} before one is linked
     */
    public Term getTerm() {
        return t;
    }

    /**
     * The platform {@link Window} this terminal draws into. The port of reading C's
     * {@code td->w} ({@code [C] src/win/win-term.h}) directly; there is no dedicated
     * getter function in the original.
     *
     * <p>Function getWindow coded on 260909, commented in full on 261230.
     *
     * @return the window this terminal draws into, or {@code null} if none has been attached
     */
    public Window getWindow() {
        return window;
    }

    /**
     * Attach the platform {@link Window} this terminal draws into. The port of assigning
     * C's {@code td->w} ({@code [C] src/win/win-term.h}) directly; there is no dedicated
     * setter function in the original, since C code writes the struct field in place.
     *
     * <p>Function setWindow coded on 260909, commented in full on 260909.
     *
     * @param window the window to attach
     */
    public void setWindow(Window window) {
        this.window = window;
    }

    /**
     * Release this terminal's platform window, by handing off to
     * {@link java.awt.Window#dispose()} - {@link Window} inherits it through
     * {@code JFrame}, and never overrides it. The Java-side extraction of one
     * per-window step from C's shutdown loop - {@code DestroyWindow(data[i].w)}
     * in {@code hook_quit} ({@code [C] src/main-win.c}) - into a method {@link SwingUI#closeDown()} can
     * call once per {@link TermData}, rather than walking a separate array of raw
     * windows of its own.
     *
     * <p>Does nothing if no window has been attached, as C's loop skips an entry whose {@code w} is
     * not set.
     *
     * <p>Deliberately narrower than that C loop's full per-window teardown, matching
     * the scope {@link SwingUI#closeDown()} already documents for itself: nothing
     * here nils {@link #window} afterwards, frees fonts, or calls {@code term_nuke}
     * on {@link #t} - the way C's loop does all three - because this object and
     * everything it holds go away with the process shortly after.
     *
     * <p>Function dispose coded on 260909, commented in full on 260909, updated on 261230 to skip a
     * missing window.
     */
    public void dispose() {
        if (window != null)
            window.dispose();
    }
}
