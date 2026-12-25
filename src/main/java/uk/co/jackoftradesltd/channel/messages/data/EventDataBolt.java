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

package uk.co.jackoftradesltd.channel.messages.data;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;

/**
 * {@link GameEventData} payload describing one frame of a bolt travelling between two grids —
 * the port of C's {@code game_event_data.bolt} ({@code src/game-event.h}), signalled by
 * {@code event_signal_bolt}. Sent repeatedly as the projectile advances; each message is one
 * step, not the whole flight.
 *
 * <p>The display layer animates it: C's {@code bolt_pict} ({@code ui-display.c}) derives the
 * direction of travel from the two grids. In text mode it picks the character from
 * {@code "*|/-\\"} by that direction and takes the colour from the projection; with graphics on it
 * looks up both the tile's attribute and its character by projection and direction. Nothing here
 * says where on the screen any of that goes — the grids are map coordinates, and translating them
 * into a screen position is the UI's business.
 *
 * <p>C's {@code project()} ({@code project.c}), the only sender there, sends no bolt event at all
 * while the player is blind or when the projection is hidden ({@code PROJECT_HIDE}).
 *
 * <p>Class EventDataBolt coded before 261225, commented in full on 261225.
 *
 * @param projectionType what is being thrown, C's {@code proj_type}; selects the colour, or the
 *                       tile, the display draws it in
 * @param drawing        whether a step the player cannot see should still take its usual delay.
 *                       C's {@code display_bolt} ({@code ui-display.c}) reads it only when
 *                       {@code seen} is false, and {@code project()} always sends it as false
 * @param seen           whether the grid reached is in the player's view. The display paints the
 *                       step only when this is true; a step out of view is still sent, but must
 *                       not be drawn
 * @param beam           whether the bolt leaves a trail. C paints each seen step, waits, then
 *                       erases it; when this is true it then repaints the grid with the
 *                       no-motion picture, so the grids already crossed stay lit up
 * @param origin         the grid the bolt is moving from
 * @param current        the grid it has reached
 * @author Rowan Crowther
 */
public record EventDataBolt(ProjectionEnum projectionType, boolean drawing, boolean seen, boolean beam,
                            EventDataGrid origin,
                            EventDataGrid current) implements GameEventData {
    /**
     * Where the constructor reports a refused payload, at fatal level, before it throws.
     *
     * <p>Field logger coded on 261225, commented in full on 261225.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Refuses a {@code null} projection type, origin or current grid. C's {@code event_signal_bolt}
     * ({@code game-event.c}) takes the type and all four coordinates as plain {@code int}s, so none
     * of them can be missing there, and a {@code null} here is a caller's bug. The failure is logged
     * at fatal level and then thrown; one message covers all three and does not say which was
     * {@code null}. The three flags are stored as given.
     *
     * <p>The checks read the constructor's parameters by their bare names. The accessors, such as
     * {@code current()}, cannot be used here: a compact constructor fills the fields only after its
     * body has finished, so an accessor would still return {@code null}.
     *
     * <p>Constructor EventDataBolt coded on 261225, commented in full on 261225.
     *
     * @throws IllegalArgumentException if {@code projectionType}, {@code origin} or {@code current}
     *                                  is {@code null}
     */
    public EventDataBolt {
        if (projectionType == null || origin == null || current == null) {
            logger.fatal("ProjectionType, Origin or Current is null");
            throw new IllegalArgumentException("ProjectionType, Origin or Current is null");
        }
    }
}
