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

package uk.co.jackoftradesltd.frontend.ui.output;

/**
 * A rectangle on the screen bound to a panel or subpanel - the port of C's {@code struct region}
 * in {@code ui-output.h}.
 *
 * <p>The struct's four fields carry the same conditional meanings here that they do in C, but this
 * class only stores them; it does no interpreting. A negative {@link #col} is relative to the right
 * of the screen and a negative {@link #row} to the bottom. A non-positive {@link #width} is relative
 * to the right of the screen and a non-positive {@link #pageRows} to the bottom. Resolving those
 * relative values to absolute ones - the job of C's {@code region_calculate} in
 * {@code ui-output.c} - is a boundary this class does not own.
 *
 * <p>The class is mutable, as an unqualified C {@code struct region} is, so callers may adjust a
 * region in place through the setters. C declares {@code SCREEN_REGION} {@code const}, which is why
 * {@link #screenRegion()} is a factory rather than a shared instance.
 *
 * <p>C copies a {@code struct region} on assignment and when passing it by value:
 * {@code region_calculate} works on its own copy and hands back the resolved one, leaving the
 * caller's region relative. A Java reference is shared instead, and this class has no copy method, so
 * code that ports a by-value use builds a new region from the four getters before altering it.
 *
 * <p>Class OutputRegion coded on 260911, commented in full on 270102.
 *
 * @author Rowan Crowther
 */
public class OutputRegion {
    /**
     * The x-coordinate of the region's upper left corner - the port of C's {@code col} in
     * {@code struct region}. A negative value is relative to the right of the screen: C's
     * {@code region_calculate} adds the screen width to it. The comment in {@code ui-output.h} says
     * "upper right", but {@code region_erase} starts at {@code col} and works rightwards.
     *
     * <p>Field col coded on 260911, commented in full on 260929, comment updated on 270102.
     */
    private int col;
    /**
     * The y-coordinate of the region's upper left corner - the port of C's {@code row} in
     * {@code struct region}. A negative value is relative to the bottom of the screen: C's
     * {@code region_calculate} adds the screen height to it.
     *
     * <p>Field row coded on 260911, commented in full on 260929, comment updated on 270102.
     */
    private int row;
    /**
     * The width of the display area - the port of C's {@code width} in {@code struct region}. A
     * non-positive value is relative to the right of the screen rather than an absolute width. The
     * comment in {@code ui-output.h} says {@code 1} means "use system default", but C's
     * {@code region_calculate} leaves it alone, so it is a width of one column.
     *
     * <p>Field width coded on 260911, commented in full on 260929, comment updated on 270102.
     */
    private int width;
    /**
     * The number of rows in the region's page - the port of C's {@code page_rows} in
     * {@code struct region}. A non-positive value is relative to the bottom of the screen rather
     * than an absolute row count.
     *
     * <p>Field pageRows coded on 260911, commented in full on 260929.
     */
    private int pageRows;

    /**
     * Returns a new region covering the full screen - the port of C's {@code SCREEN_REGION}
     * ({@code static const region SCREEN_REGION = {0, 0, 0, 0}} in {@code ui-output.h}). C's is
     * read-only, and each translation unit gets its own copy; a shared Java instance would be
     * writable through the setters, so every call builds a fresh {@code OutputRegion(0, 0, 0, 0)} that a
     * caller may alter without affecting anyone else. The zero column and row are literal, the upper
     * left of the screen; the zero width and page rows are relative, so C's
     * {@code region_calculate} resolves the region to the whole screen.
     *
     * <p>Method screenRegion coded on 260929, commented in full on 260929, comment updated on
     * 270102.
     *
     * @return a new full-screen region
     */
    public static OutputRegion screenRegion() {
        return new OutputRegion(0, 0, 0, 0);
    }

    /**
     * Builds a region from its four raw field values, stored exactly as given - the port of a C
     * {@code struct region} literal or field-by-field initialization. No validation or resolution
     * of relative values happens here; see the class Javadoc.
     *
     * <p>Constructor OutputRegion coded on 260911, commented in full on 260911, comment updated on
     * 270102.
     *
     * @param col      the x-coordinate of the region's upper left corner, negative for relative to
     *                 the right of the screen
     * @param row      the y-coordinate of the region's upper left corner, negative for relative to
     *                 the bottom of the screen
     * @param width    the display width, non-positive for relative to the right of the screen
     * @param pageRows the page row count, non-positive for relative to the bottom of the screen
     */
    public OutputRegion(int col, int row, int width, int pageRows) {
        this.col = col;
        this.row = row;
        this.width = width;
        this.pageRows = pageRows;
    }

    /**
     * Returns the region's column exactly as stored, with a negative value left unresolved.
     *
     * <p>Method getCol coded on 260911, commented in full on 260911, comment updated on 270102.
     *
     * @return the x-coordinate of the region's upper left corner, negative for relative to the right
     * of the screen
     */
    public int getCol() {
        return col;
    }

    /**
     * Returns the region's row exactly as stored, with a negative value left unresolved.
     *
     * <p>Method getRow coded on 260911, commented in full on 260911, comment updated on 270102.
     *
     * @return the y-coordinate of the region's upper left corner, negative for relative to the bottom
     * of the screen
     */
    public int getRow() {
        return row;
    }

    /**
     * Returns the region's width exactly as stored, with a non-positive value left unresolved.
     *
     * <p>Method getWidth coded on 260911, commented in full on 260911, comment updated on 270102.
     *
     * @return the raw display width, non-positive for relative to the right of the screen
     */
    public int getWidth() {
        return width;
    }

    /**
     * Returns the region's page row count exactly as stored, with a non-positive value left
     * unresolved.
     *
     * <p>Method getPageRows coded on 260911, commented in full on 260911, comment updated on 270102.
     *
     * @return the raw page row count, non-positive for relative to the bottom of the screen
     */
    public int getPageRows() {
        return pageRows;
    }

    /**
     * Replaces the region's column, leaving the other three fields alone.
     *
     * <p>Method setCol coded on 260929, commented in full on 260929, comment updated on 270102.
     *
     * @param col the new x-coordinate of the region's upper left corner, stored as given - negative
     *            for relative to the right of the screen
     */
    public void setCol(int col) {
        this.col = col;
    }

    /**
     * Replaces the region's row, leaving the other three fields alone.
     *
     * <p>Method setRow coded on 260929, commented in full on 260929, comment updated on 270102.
     *
     * @param row the new y-coordinate of the region's upper left corner, stored as given - negative
     *            for relative to the bottom of the screen
     */
    public void setRow(int row) {
        this.row = row;
    }

    /**
     * Replaces the region's width, leaving the other three fields alone.
     *
     * <p>Method setWidth coded on 260929, commented in full on 260929, comment updated on 270102.
     *
     * @param width the new display width, stored as given - non-positive for relative to the right
     *              of the screen
     */
    public void setWidth(int width) {
        this.width = width;
    }

    /**
     * Replaces the region's page row count, leaving the other three fields alone.
     *
     * <p>Method setPageRows coded on 260929, commented in full on 260929, comment updated on 270102.
     *
     * @param pageRows the new page row count, stored as given - non-positive for relative to the
     *                 bottom of the screen
     */
    public void setPageRows(int pageRows) {
        this.pageRows = pageRows;
    }
}
