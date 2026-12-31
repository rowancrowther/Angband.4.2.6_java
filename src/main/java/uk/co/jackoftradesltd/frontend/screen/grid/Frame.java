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

import java.util.List;

/**
 * An immutable snapshot of the screen, handed from the UI thread to the event dispatch thread -
 * the boundary crossing this drawing architecture is built around, set out in
 * {@code docs/UIPanelArchitecture.md}. No C original: this class is new architecture, not a
 * port. It carries both what to paint ({@link #grid}) and what the painted thing means
 * ({@link #hotspots}), so that when a click comes to be hit-tested, it can be tested against the
 * frame that was actually painted. Hit-testing is planned, not built: nothing reads
 * {@code hotspots} yet.
 *
 * <p>{@link Screen#frame()} is the route that makes one safe to publish: {@code grid} is a
 * defensive copy of the UI thread's live grid, and {@code hotspots} is wrapped in
 * {@link List#copyOf}, so no later change to the live screen reaches the frame. This record does
 * not repeat that copying in its own canonical constructor. A frame built directly holds exactly
 * the objects it was given, and is only as safe as the caller made them.
 *
 * <p>A frame from {@link Screen#frame()} is independent of the live grid, but not of the panel
 * that shows it. {@code Window.show} installs the frame's own rows in the window's
 * {@code JPanelArea}, so a {@code JPanelArea.put} after that writes into the frame's grid. The
 * live grid is not affected.
 *
 * <p><b>Record equality is shallower than it looks.</b> {@link CellGrid} declares no
 * {@code equals} or {@code hashCode} of its own, so the generated {@code equals} this record
 * inherits compares {@code grid} by reference, not by cell contents - two frames over
 * structurally identical but distinct {@code CellGrid} instances are unequal. {@code hotspots}
 * compares by value, because the {@link List} contract defines {@code equals} over the elements
 * in order, whichever implementation holds them.
 *
 * <p>Record Frame coded on 260909, commented in full on 261231.
 *
 * @param grid     the screen contents at the moment this frame was taken
 * @param hotspots the clickable regions live on {@code grid}, published alongside it so a click
 *                 can be interpreted against the same frame that was painted
 */
public record Frame(CellGrid grid, List<Hotspot> hotspots) {
}