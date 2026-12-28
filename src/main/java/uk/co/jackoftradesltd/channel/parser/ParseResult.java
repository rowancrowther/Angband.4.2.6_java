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

package uk.co.jackoftradesltd.channel.parser;

import java.util.List;

/**
 * A generic holder for the outcome of parsing one {@code lib/gamedata} file: the items
 * assembled from it, in the order the assembler returned them.
 * <p>
 * There is no single C original for this record to be checked against. C's
 * {@code run_parser()} ({@code datafile.c}) quits on the first error it is given, so a file
 * either loads whole or stops the game. The exception is {@code lore.txt}, where
 * {@code run_parse_lore()} ({@code mon-init.c}) ignores a parse error and carries on; its Java
 * reader is a stub that returns an empty list in this record and reads nothing.
 * <p>
 * This record follows the {@code run_parser()} rule. A grammar or lexer error
 * ({@link ParseErrors#throwIfAny()}) and a record the assembler refuses
 * ({@link DataFileParseException}) are both thrown before a {@code ParseResult} is built, so
 * there is no error list and no partial result. An instance has passed the grammar and the
 * assembler, but its file can still be refused: some checks need the whole list, and a loader or
 * registry makes them afterwards. One is the check in {@code WorldDataLoader} that every level
 * named in {@code world.txt} exists.
 * <p>
 * Every instance in {@code src/main} is built by {@link GrammarDriver#run}, except the empty one
 * the {@code LoreReader} stub returns. The loaders read it through {@code items()}.
 * <p>
 * {@code VisualsReader} parses {@code visuals.txt} twice and gives two results, each with a
 * single item: one holds the cycler table and the other the flicker table.
 * <p>
 * The one component could be returned as a bare {@code List<T>}; the record is kept so that the
 * readers' {@code parseWithResults} signatures ({@code parseCyclerWithResults} and
 * {@code parseFlickerWithResults} in {@code VisualsReader}) and the loaders' calls to
 * {@code items()} stay as they are. Whether to fold it away is a separate decision.
 *
 * <p>Record ParseResult coded on 260911, commented in full on 260915, errors component removed
 * and description rewritten on 261104 for the removal of the soft-error path, updated on 261228
 * for the checks made after assembly, {@code lore.txt}, the two {@code visuals.txt} results and
 * the shared list, and again on 261228 for where instances are built and read, and for the
 * {@code LoreReader} stub.
 *
 * @param items the items assembled from the file; this is the list the assembler returned, not a
 *              copy, so a change to either is seen in both
 * @param <T>   the type of each assembled item
 * @author Rowan Crowther
 */
public record ParseResult<T>(List<T> items) {
}
