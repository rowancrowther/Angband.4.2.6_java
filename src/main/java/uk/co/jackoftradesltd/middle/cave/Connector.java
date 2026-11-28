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

package uk.co.jackoftradesltd.middle.cave;

import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;

/**
 * A connection point between dungeon pieces during level generation — the grid
 * to join, the terrain feature to place there, and extra info flags. This is the
 * Java port of the C original's {@code connector} struct ({@code src/cave.h})
 * used when stitching rooms/chunks together. C's {@code next} link is not carried
 * here: a chunk keeps its connectors in an {@code ArrayList<Connector>}
 * (see {@code Chunk.join}) instead of a linked list. The class has no behaviour
 * yet, only the three fields.
 *
 * <p>Class Connector coded before 261127, commented in full on 261127.
 *
 * @author Rowan Crowther
 */
public class Connector {
    /**
     * The grid where this connection is made, C's {@code struct loc grid}. It starts at
     * {@link Loc#zero}, as C's zero-filled struct does, and is never {@code null}.
     *
     * <p>Field grid coded before 261127, initialized to {@code Loc.zero} on 261012,
     * commented in full on 261127.
     */
    private Loc grid = Loc.zero;
    /**
     * The terrain feature to place at the connection grid, an index in the
     * {@code FEAT_*} sequence. C stores it as a {@code uint8_t}; here it is a plain
     * {@code int}, which holds every terrain index. It starts at 0, as C's
     * zero-filled struct does.
     *
     * <p>Field feat coded before 261127, commented in full on 261127.
     */
    private int feat;
    /**
     * The set of square flags to apply at the connection grid, C's {@code bitflag *info}
     * sized {@code SQUARE_SIZE}. It starts empty and is never {@code null}.
     *
     * <p>Field info coded before 261127, commented in full on 261127.
     */
    private final Flag<SquareEnum> info = new Flag<>(SquareEnum.class);
}
