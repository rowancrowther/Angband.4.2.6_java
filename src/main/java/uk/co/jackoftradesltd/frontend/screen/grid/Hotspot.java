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

/**
 * A clickable rectangle on the screen and what a click there means, held in the {@link Frame}
 * whose grid shows it. No C original: this record is new architecture, not a port -
 * {@code docs/UIPanelArchitecture.md} ("The return path") introduces it because a bare
 * {@link CellGrid} carries no meaning of its own; a click at a row and column means
 * nothing until something records what was drawn there.
 *
 * <p>Hit-testing is planned, not built: no hotspot is created yet, and nothing listens for the
 * mouse. The plan is that the event dispatch thread posts the raw hit, the UI thread uses the
 * hotspot's {@code event} to turn it into meaning, and only then does a {@code UIMessage} reach
 * the core - the design doc's "Send meaning, never coordinates".
 *
 * <p>{@code top}/{@code left}/{@code rows}/{@code cols} give the rectangle in the same
 * {@code [row][col]} addressing {@link CellGrid} and {@link GridRegion} use. Row {@code top} and
 * column {@code left} are inside it; row {@code top + rows} and column {@code left + cols} are
 * just outside. C's {@code region_inside} ({@code ui-output.c}) treats the edges of a
 * {@code struct region} the same way when it tests a mouse click.
 *
 * <p>The nearest C shape is that {@code struct region} ({@code ui-output.h}): its {@code row},
 * {@code col}, {@code page_rows} and {@code width} answer to {@code top}, {@code left},
 * {@code rows} and {@code cols}. A region may also be written relative to the terminal's edges,
 * with a negative {@code row} or {@code col} or a non-positive {@code page_rows} or
 * {@code width}, which {@code region_calculate} ({@code ui-output.c}) turns into real positions
 * and sizes. A hotspot has no such convention. The numbers are held as given, with no check and no
 * resolving, and under the reading above a zero or negative {@code rows} or {@code cols} covers no
 * cell at all.
 *
 * <p>{@code event} should be immutable. {@link Screen#frame()} copies the list of hotspots but not
 * the hotspots or their events, so the UI thread and the event dispatch thread share each one.
 * Nothing here checks it.
 *
 * <p>Two hotspots are equal when all five components are. {@code event} is compared with its own
 * {@code equals}, so two events of a type that does not define one are equal only if they are the
 * same object.
 *
 * <p>Record Hotspot coded on 260909, commented in full on 261231.
 *
 * @param top   the hotspot's top row
 * @param left  the hotspot's left column
 * @param rows  the hotspot's height in rows
 * @param cols  the hotspot's width in columns
 * @param event what a click on this hotspot means, for the UI thread to interpret; should be
 *              immutable
 */
public record Hotspot(int top, int left, int rows, int cols,
                      Object event) {
}