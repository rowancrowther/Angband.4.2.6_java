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
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;

/**
 * One terminal's cursor state, with two grids of coloured characters that are created
 * blank and stay blank. This is the Java port of the C original's {@code term_win}
 * struct ({@code [C] src/ui-term.h}).
 *
 * <p>In C the grids hold the text: writes go into {@code Term->scr}, and
 * {@code Term_fresh} ({@code [C] src/ui-term.c}) draws whatever differs from
 * {@code Term->old}. Here {@link Term} sends its text straight to the {@link Screen},
 * whose grid is the only record of what is displayed, and uses a {@link TermWin} for the
 * cursor's position ({@link #cx}, {@link #cy}) and its "unused" flag ({@link #cu}) alone.
 *
 * <p>Where C stores each cell as a separate attribute ({@code int}) and character
 * ({@code wchar_t}), this port merges the pair into one {@link AngbandDisplayCharacter}
 * (glyph + colour). There are two layers, main ({@link #a}) and terrain ({@link #ta}).
 *
 * <p>C's {@code va}, {@code vc}, {@code vta} and {@code vtc} have no fields here. They are
 * the flat blocks of memory that the row pointers in {@code a}, {@code c}, {@code ta} and
 * {@code tc} point into, and a Java two-dimensional array holds its own rows. C's
 * {@code next}, which links one saved screen to the one saved before it, has no field
 * either, because {@code Term_save} and {@code Term_load} are not ported.
 *
 * <p>Of the C functions that work on a {@code term_win} ({@code [C] src/ui-term.c}), only
 * {@code term_win_init} is ported, as {@link #init}. {@code term_win_nuke} frees memory, which
 * Java's garbage collector does, and {@code term_win_copy} has no port.
 *
 * <p>Class TermWin coded before 261231, commented in full on 261231.
 *
 * @author Rowan Crowther
 */
public class TermWin {
    /**
     * Cursor "unused"/off-screen flag, {@code true} once the cursor has been pushed
     * past the row's last column and disabled. The port of C's {@code term_win.cu}
     * ({@code [C] src/ui-term.h}), a {@code bool} there too.
     *
     * <p>Field cu coded before 261231, commented in full on 261231.
     */
    private boolean cu;
    /**
     * Cursor visible flag, the port of C's {@code term_win.cv} ({@code [C] src/ui-term.h}).
     * {@code Term_set_cursor} ({@code [C] src/ui-term.c}) writes it, and {@code Term_fresh}
     * and {@code Term_get_cursor} read it. It starts {@code false}, an invisible cursor, as
     * C's zeroed struct does. No method here reads or writes it.
     *
     * <p>Field cv coded before 261231, commented in full on 261231.
     */
    private boolean cv;
    /**
     * Cursor column, the port of C's {@code term_win.cx} ({@code [C] src/ui-term.h}). It
     * starts at 0, as C's zeroed struct does. {@link #setCx} writes it and {@link #getCx}
     * reads it. It is where the next text goes, and {@link Term#addstr} moves it past what
     * it has written.
     *
     * <p>Field cx coded before 261231, commented in full on 261231.
     */
    private int cx;
    /**
     * Cursor row, the port of C's {@code term_win.cy} ({@code [C] src/ui-term.h}). It starts
     * at 0, as C's zeroed struct does. {@link #setCy} writes it and {@link #getCy} reads it.
     *
     * <p>Field cy coded before 261231, commented in full on 261231.
     */
    private int cy;
    /**
     * Cursor width, in cells: 1 for an ordinary cursor, the tile width for a "big" one. The
     * port of C's {@code term_win.cnx} ({@code [C] src/ui-term.h}). {@code Term_fresh}
     * ({@code [C] src/ui-term.c}) sets it when it draws the cursor, and on the next pass uses
     * {@code cx + cnx - 1} to find the rightmost column the old cursor covered. No method
     * here reads or writes it, so it stays 0, the value C's zeroed struct starts with.
     *
     * <p>Field cnx coded before 261231, commented in full on 261231.
     */
    private int cnx;
    /**
     * Cursor height, in cells: 1 for an ordinary cursor, the tile height for a "big" one.
     * The port of C's {@code term_win.cny} ({@code [C] src/ui-term.h}), the row counterpart
     * of {@link #cnx}. No method here reads or writes it, so it stays 0.
     *
     * <p>Field cny coded before 261231, commented in full on 261231.
     */
    private int cny;

    /**
     * The main (character) layer's cell grid, indexed {@code [row][col]}. The
     * port of C's {@code term_win.a}/{@code .c} pair ({@code [C]
     * src/ui-term.h}), and of the {@code va}/{@code vc} memory they point into.
     * {@link #init} fills it with blanks and nothing writes to it after that.
     *
     * <p>Field a coded before 261231, commented in full on 261231.
     */
    private AngbandDisplayCharacter[][] a;

    /**
     * The terrain layer's cell grid, indexed {@code [row][col]}. The port of C's
     * {@code term_win.ta}/{@code .tc} pair ({@code [C] src/ui-term.h}), and of the
     * {@code vta}/{@code vtc} memory they point into. {@link #init} fills it with
     * blanks and nothing writes to it after that.
     *
     * <p>Field ta coded before 261231, commented in full on 261231.
     */
    private AngbandDisplayCharacter[][] ta;

    /**
     * Allocate the main and terrain layers, {@link #a} and {@link #ta}, as
     * {@code height} rows of {@code width} columns each, and fill every cell with a
     * blank, uncoloured placeholder: {@code '\0'} at {@link ColourEnum#COLOUR_DARK}.
     * The port of C's {@code term_win_init} ({@code [C] src/ui-term.c}), which
     * allocates each layer as zeroed memory and points the rows into it. Zero is
     * {@code COLOUR_DARK} as an attribute and {@code '\0'} as a character, so C's cells
     * start as this same blank. A new Java array of objects holds only {@code null},
     * so this method has to build the blanks itself.
     *
     * <p>Function init coded on 260916, commented in full on 260916, updated on 261231
     * when the duplicate {@code va} and {@code vta} grids went.
     *
     * @param width  the terminal width, in columns; the grids' second dimension
     * @param height the terminal height, in rows; the grids' first dimension
     */
    public void init(int width, int height) {
        a = new AngbandDisplayCharacter[height][width];
        ta = new AngbandDisplayCharacter[height][width];

        for (int row = 0; row < height; row++) {
            for (int col = 0; col < width; col++) {
                a[row][col] = new AngbandDisplayCharacter('\0', ColourEnum.COLOUR_DARK);
                ta[row][col] = new AngbandDisplayCharacter('\0', ColourEnum.COLOUR_DARK);
            }
        }
    }

    /**
     * Get the cursor's "unused"/off-screen flag. The port of reading C's {@code scr->cu}
     * directly ({@code [C] src/ui-term.h}); as with {@link #setCu}, the original has no
     * dedicated getter function.
     *
     * <p>Function getCu coded on 260910, commented in full on 260916.
     *
     * @return {@code true} if the cursor is marked unused, {@code false} if it is live
     */
    public boolean getCu() {
        return cu;
    }

    /**
     * Set the cursor's "unused"/off-screen flag. The port of writing C's {@code scr->cu}
     * directly ({@code [C] src/ui-term.h}), where it is a {@code bool} too; as with
     * {@link #setCx}, the original has no dedicated setter function.
     *
     * <p>Function setCu coded on 260909, commented in full on 260916, comment updated on
     * 261231.
     *
     * @param cu {@code true} to mark the cursor unused, {@code false} to mark it live
     */
    public void setCu(boolean cu) {
        this.cu = cu;
    }

    /**
     * Get the cursor's column. The port of reading C's {@code scr->cx} directly
     * ({@code [C] src/ui-term.h}); as with {@link #setCx}, the original has no dedicated
     * getter function.
     *
     * <p>Function getCx coded on 260910, commented in full on 260916.
     *
     * @return the current cursor column
     */
    public int getCx() {
        return cx;
    }

    /**
     * Set the cursor's column. The port of writing C's {@code scr->cx} directly
     * ({@code [C] src/ui-term.h}); there is no dedicated C setter, since the original
     * assigns the struct field in place wherever it moves the cursor, for example in
     * {@code Term_gotoxy} and {@code Term_addstr} ({@code [C] src/ui-term.c}). Their
     * ports, {@link Term#gotoXY} and {@link Term#addstr}, call this. The value is stored
     * unchecked, as in C.
     *
     * <p>Function setCx coded on 260909, commented in full on 260916, comment updated on
     * 261231.
     *
     * @param x the new cursor column
     */
    public void setCx(int x) {
        this.cx = x;
    }

    /**
     * Get the cursor's row. The port of reading C's {@code scr->cy} directly
     * ({@code [C] src/ui-term.h}); as with {@link #setCy}, the original has no dedicated
     * getter function.
     *
     * <p>Function getCy coded on 260910, commented in full on 260916.
     *
     * @return the current cursor row
     */
    public int getCy() {
        return cy;
    }

    /**
     * Set the cursor's row. The port of writing C's {@code scr->cy} directly
     * ({@code [C] src/ui-term.h}); as with {@link #setCx}, the original has no dedicated
     * setter function.
     *
     * <p>Function setCy coded on 260909, commented in full on 260916.
     *
     * @param y the new cursor row
     */
    public void setCy(int y) {
        this.cy = y;
    }
}
