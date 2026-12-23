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

package uk.co.jackoftradesltd.backend.parser.visuals;

import java.util.List;

/**
 * The raw, unassembled form of one {@code cycle:} block from visuals.txt - the grammar's output
 * before any colour resolution. A block is a {@code cycle:<group>:<name>} header followed by one or
 * more {@code cycle-color:<code>} step lines; this record carries those parts verbatim, as text, so
 * {@code VisualsCycleAssembler} can turn each colour code into a {@code ColourEnum} and bucket the
 * result into the {@code VisualsCycler} keyed group-then-name.
 * <p>
 * Holds what C's {@code visuals_parse_cycle()} and {@code visuals_parse_cycle_color()}
 * ({@code ui-visuals.c}) read from the file. C has no such record: it puts the cycle in its group at
 * the {@code cycle:} line, with no colours yet, and each {@code cycle-color:} line then adds one to
 * it. Java collects the whole block first, and the assembler places it.
 *
 * <p>Class VisualsCycleParseRecord coded before 261223, commented in full on 261223.
 *
 * @param group   the cycle's group (the first {@code cycle:} field, e.g. {@code fancy} or
 *                {@code flicker}); the outer selection key in {@code VisualsCycler}
 * @param name    the cycle's name (e.g. {@code rainbow}); the inner key. From the grammar it is
 *                everything after the second colon, so {@code cycle:fancy:rainbow:junk} gives
 *                {@code rainbow:junk}, where C stops at the next colon and gives {@code rainbow}. An
 *                extra colon before the name is kept the same way: {@code cycle:fancy::rainbow} gives
 *                {@code :rainbow}, where C skips the empty field and gives {@code rainbow}
 * @param colours the {@code cycle-color:} step texts in file order, one entry per line, still as
 *                {@code String}s awaiting {@code ColourEnum} resolution. From the grammar each is the
 *                whole text up to a colon or the end of the line, at least one character long;
 *                {@code VisualsCycleAssembler} reads only the first character, as C does, so
 *                {@code red} is {@code r}
 * @param line    the source line of the {@code cycle:} header, counted from 1 over every line of the
 *                file, comments and blank lines included, as C's parser counts them. It is the only line
 *                kept for the block, so an error on a {@code cycle-color:} line is reported here too,
 *                where C names the colour's own line (parked, {@code docs/Parked.md})
 * @author Rowan Crowther
 */
public record VisualsCycleParseRecord(String group,
                                      String name,
                                      List<String> colours,
                                      int line) {
}
