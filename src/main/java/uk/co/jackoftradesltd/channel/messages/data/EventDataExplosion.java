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

import java.util.ArrayList;
import java.util.List;

/**
 * {@link GameEventData} payload describing an explosion ("ball") effect — the
 * projection type, the affected grids with their distances from the centre and
 * per-grid visibility, and the blast centre. It is meant for the display, to
 * animate the blast one radius at a time; as of 261225 nothing reads it yet.
 * <p>
 * Port of C's anonymous {@code explosion} struct nested in {@code game_event_data}
 * ({@code game-event.h}), populated and dispatched by
 * {@code event_signal_blast} ({@code game-event.c}), which is itself called
 * once, from {@code project()} ({@code project.c}), with {@code EVENT_EXPLOSION} as the
 * event type. That call is made for every projection, bolts and beams included.
 * <p>
 * C's {@code distance_to_grid}, {@code player_sees_grid} and {@code blast_grid} are pointers to
 * the caller's own arrays, where entry {@code i} of each describes the same grid.
 * {@code event_signal_blast} only stores the pointers; the handler, {@code display_explosion}
 * ({@code ui-display.c}), reads through them before the signal returns. The port carries three
 * parallel {@link List}s and copies nothing either: the record keeps the very lists it is given,
 * which {@code EventsHandler.eventSignalBlast} takes as {@link ArrayList}s. A payload handed on
 * to another thread is read after the signal has returned, so the sender must not change the
 * lists once they are sent.
 * <p>
 * C sorts the grids by distance, nearest first, before sending them, and
 * {@code display_explosion} depends on it: it ends a radius when the next distance is greater.
 * The record does not check the order.
 * <p>
 * Record EventDataExplosion coded before 260915, changed from a class to a record on 261225,
 * commented in full on 261225.
 *
 * @param projType       what is exploding, C's {@code proj_type}; selects the colour, or the tile,
 *                       the display draws it in
 * @param numGrids       how many grids the blast covers, and so the size of all three lists
 * @param distanceToGrid the distance of each grid from {@code centre}. C sends 0 for every grid
 *                       of a beam
 * @param drawing        whether each radius should still take its usual delay when the player has
 *                       seen none of the blast so far. C's {@code project()} always sends false
 * @param playerSeesGrid whether to draw each grid. C sends true only for a grid that is in the
 *                       player's view and on the part of the map being shown, and never while the
 *                       player is blind or when the projection is hidden ({@code PROJECT_HIDE})
 * @param blastGrid      the grids the blast covers, as map positions
 * @param centre         the grid the blast spreads from, where C also puts the cursor while it draws
 * @author Rowan Crowther
 */
public record EventDataExplosion (ProjectionEnum projType, int numGrids, List<Integer> distanceToGrid, boolean drawing,
                                  List<Boolean> playerSeesGrid, List<EventDataGrid> blastGrid, EventDataGrid centre) implements GameEventData {
    /**
     * Where the constructor reports a refused payload, at fatal level, before it throws.
     * <p>
     * Field logger coded before 261225, commented in full on 261225.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Refuses a payload with anything missing, or with a list whose size is not {@code numGrids}.
     * C's {@code project()} ({@code project.c}) always sends three real arrays with
     * {@code num_grids} entries filled in each, and passes the type and the centre by value, so
     * none of this can happen there and here it is a caller's bug. A missing grid is not replaced
     * by (0, 0), because that is a real grid on the map.
     * <p>
     * Each refusal is logged at fatal level and then thrown, and the message for a {@code null}
     * names the component. The sizes are compared last, once all three lists are known to exist.
     * {@code drawing} is stored as given.
     * <p>
     * Constructor EventDataExplosion coded before 261225, commented in full on 261225.
     *
     * @throws IllegalArgumentException if {@code projType}, {@code centre} or any of the three
     *                                  lists is {@code null}, if a list holds a {@code null}
     *                                  element, or if the size of a list is not {@code numGrids}
     */
    public EventDataExplosion {
        if (projType == null) {
            String msg = "Unable to deal with null value for projType in constructor";
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }
        if (blastGrid == null) {
            String msg = "Unable to deal with null values for blastGrid in constructor";
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }
        if (centre == null) {
            String msg = "Unable to deal with null values for centre in constructor";
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }
        for (EventDataGrid loc : blastGrid) {
            if (loc == null) {
                String msg = "Null value found in blastGrid array in constructor";
                logger.fatal(msg);
                throw new IllegalArgumentException(msg);
            }
        }
        if (distanceToGrid == null) {
            String msg = "Unable to deal with null value for distanceToGrid in constructor";
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }
        for (Integer distance : distanceToGrid) {
            if (distance == null) {
                String msg = "Null value found in distanceToGrid array in constructor";
                logger.fatal(msg);
                throw new IllegalArgumentException(msg);
            }
        }
        if (playerSeesGrid == null) {
            String msg = "Unable to deal with null values for playerSeesGrid in constructor";
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }
        for (Boolean playerSees : playerSeesGrid) {
            if (playerSees == null) {
                String msg = "Null value found in playerSeesGrid array in constructor";
                logger.fatal(msg);
                throw new IllegalArgumentException(msg);
            }
        }
        if (numGrids != distanceToGrid.size() || numGrids != blastGrid.size() || numGrids != playerSeesGrid.size()) {
            String msg = "Array parameters have incorrect sizes (should all be " + numGrids + " long)";
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }
    }
}
