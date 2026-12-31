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

package uk.co.jackoftradesltd.frontend.screen.hooks;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;

/**
 * Draws text and blanks cells for a terminal: the Java counterpart to two of the ten hooks in C's
 * {@code struct term} ({@code [C] src/ui-term.h}), {@code text_hook} ({@link #putStr}) and
 * {@code wipe_hook} ({@link #erase}). The other eight, {@code init_hook},
 * {@code nuke_hook}, {@code xtra_hook}, {@code curs_hook}, {@code bigcurs_hook},
 * {@code pict_hook}, {@code view_map_hook} and {@code dblh_hook}, are not part of
 * this interface's boundary. Higher-level C functions that write text, such as
 * {@code c_prt} ({@code [C] src/ui-output.c}), are not hooks in C either - they are ported
 * as ordinary composition (see
 * {@link uk.co.jackoftradesltd.frontend.screen.Term#cPrt}), not as further methods on this
 * interface.
 *
 * <p>There are two {@code putStr} methods because C packs two things into {@code text_hook}'s one
 * {@code int a}: a colour, and one of three backgrounds. Here they are separate colours. The shorter
 * method is for text on the ordinary background, which is all that
 * {@link uk.co.jackoftradesltd.frontend.screen.Term} writes; the longer one takes any background.
 *
 * <p>The two hooks are called at a different point from C's. There, writing or erasing text only changes
 * {@code Term->scr}, and {@code Term_fresh} ({@code [C] src/ui-term.c}) calls the hooks later, for
 * the cells that differ from what is displayed. Here
 * {@link uk.co.jackoftradesltd.frontend.screen.Term} calls them at once, on every write.
 *
 * <p>{@link TermScreenHook} is the only implementation, and
 * {@link uk.co.jackoftradesltd.frontend.screen.Term} is the only caller, reaching this
 * interface through its own {@code outputHook} field.
 *
 * <p>Interface TermTextHook coded on 260910, commented in full on 261231, updated on 261231 for the
 * background colour.
 *
 * @author Rowan Crowther
 */
public interface TermTextHook {
    /**
     * Draw up to {@code n} characters of {@code string} at ({@code x}, {@code y}), the
     * counterpart to C's {@code text_hook} function pointer. C calls that from the row helpers of
     * {@code Term_fresh} ({@code [C] src/ui-term.c}), always with an {@code n} of at least 1. Here
     * a negative {@code n} means "no limit" - implementations draw the string as given, relying on
     * their own painting surface's right-edge clipping - while {@code n >= 0} keeps the first
     * {@code n} characters, or the whole string if it is shorter.
     *
     * <p>A character here is a whole code point, as C counts {@code wchar_t}s. A glyph above
     * {@code 0xFFFF} is two {@code char}s in a Java string, but it counts as one towards {@code n}
     * and must not be cut in half.
     *
     * <p>The background is {@link ColourEnum#COLOUR_DARK}, the ordinary one: C's {@code BG_BLACK}
     * set, which leaves the colour number as it is.
     *
     * <p>C's hooks return an error code, which every caller ignores, so this returns nothing.
     *
     * <p>Method putStr(int, int, int, ColourEnum, String) coded on 260910, commented in full on
     * 261231.
     *
     * @param x      the column to draw at
     * @param y      the row to draw at
     * @param n      the maximum number of characters to draw, in code points; negative means "as
     *               many as fit"
     * @param colour the colour to draw the string in
     * @param string the string to draw
     */
    void putStr(int x, int y, int n, ColourEnum colour, String string);

    /**
     * Draw up to {@code n} characters of {@code string} at ({@code x}, {@code y}) on a background of
     * the caller's choosing. {@code n} and {@code string} mean what they do in
     * {@link #putStr(int, int, int, ColourEnum, String)}.
     *
     * <p>C sends the background inside {@code text_hook}'s colour number, by adding
     * {@code MULT_BG} times a set number ({@code [C] src/z-color.h}). A port of C that does so picks
     * the colours like this:
     * <ul>
     *     <li>{@code BG_BLACK}, the default: {@link ColourEnum#COLOUR_DARK}.</li>
     *     <li>{@code BG_SAME}: the same colour as the text, which makes a solid block.</li>
     *     <li>{@code BG_DARK}: {@link ColourEnum#COLOUR_SHADE}.</li>
     * </ul>
     *
     * <p>In the game only {@code grid_get_attr} ({@code [C] src/ui-map.c}) adds a set, to draw walls
     * as text: {@code BG_DARK} when the {@code hybrid_walls} option is on, otherwise {@code BG_SAME}
     * when {@code solid_walls} is. That function is not ported, so nothing asks for a background
     * other than Dark yet.
     *
     * <p>Method putStr(int, int, int, ColourEnum, ColourEnum, String) coded on 261231, commented in
     * full on 261231.
     *
     * @param x                the column to draw at
     * @param y                the row to draw at
     * @param n                the maximum number of characters to draw, in code points; negative
     *                         means "as many as fit"
     * @param colour           the colour to draw the string in
     * @param backgroundColour the colour to fill each character's cell with, behind it
     * @param string           the string to draw
     */
    void putStr(int x, int y, int n, ColourEnum colour, ColourEnum backgroundColour, String string);

    /**
     * Blank {@code n} columns of a row starting at {@code (col, row)}, the counterpart to
     * C's {@code wipe_hook} function pointer. C calls that from the row helpers of
     * {@code Term_fresh} ({@code [C] src/ui-term.c}), and only for a run of cells in colour 0;
     * the white spaces {@code Term_erase} writes are drawn by {@code text_hook}. Here every erase
     * {@link uk.co.jackoftradesltd.frontend.screen.Term} makes comes through this method, so
     * implementations write what {@code Term_erase} does: a space in
     * {@link ColourEnum#COLOUR_WHITE} in each cell.
     *
     * <p>Callers are free to pass an {@code n} larger than any real row width - as many of C's
     * callers of {@code Term_erase} do - and rely on the implementation to clip it to the row's
     * remaining columns rather than needing the exact count. They may also pass a zero or negative
     * {@code n}, which must blank nothing, as the loop in {@code Term_erase} never starts for one.
     *
     * <p>Method erase coded on 260910, commented in full on 260916, comment updated on 261231.
     *
     * @param col the column the blanked run starts at
     * @param row the row to blank
     * @param n   how many columns to blank; zero or negative blanks none
     */
    void erase(int col, int row, int n);
}
