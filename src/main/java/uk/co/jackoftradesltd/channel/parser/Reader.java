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

import org.jetbrains.annotations.NotNull;

import java.io.IOException;

/**
 * The common contract of the readers that turn one data file into a list of game objects through a
 * generated ANTLR4 lexer and grammar.
 * <p>
 * It has one method, {@link #parseWithResults}. The callers are the loaders, the classes in
 * {@code middle/game/globals/loaders} and {@code UIDataLoader}: each builds the reader it needs by
 * class, calls the method and installs the items in a registry.
 * <p>
 * Not every reader implements it: {@code GameConstantsReader}, {@code RandomReader} and
 * {@code VisualsReader} do not. {@code LoreReader} does, but it is a parked stub that reads nothing
 * and has no caller yet.
 * <p>
 * The C counterpart is {@code struct file_parser} ({@code datafile.h}) as {@code run_parser()}
 * ({@code datafile.c}) drives it: each data file supplies {@code init}, {@code run},
 * {@code finish} and {@code cleanup} functions. {@link #parseWithResults} stands for the first
 * two and for the record-building part of {@code finish}. Installing the records, the rest of
 * {@code finish}, is left to the caller, as are any passes that need other registries.
 * {@code cleanup} has no counterpart here, as the garbage collector frees what a parse built.
 *
 * <p>Interface Reader coded before 261212, commented in full on 261228, description reworded on
 * 261212, and again on 261228 when {@link #parseWithResults} replaced {@code parse}, and on
 * 261228 for the C counterpart.
 *
 * @param <T> the type of each item the reader returns
 * @author Rowan Crowther
 */
public interface Reader<T> {
    /**
     * Runs the lexer, the grammar and the assembler over one data file and returns the items they
     * give, wrapped in a {@link ParseResult}.
     * <p>
     * Every error is fatal, as in C, where {@code run_parser()} ({@code datafile.c}) quits on the
     * first one: it is thrown, and no partial result is returned. The two unchecked exceptions
     * below come out through {@link GrammarDriver#run}, which describes each way out. The
     * {@code LoreReader} stub does not use it and throws nothing.
     * <p>
     * Only the path given is opened. C's {@code parse_file()} ({@code datafile.c}) takes a file
     * name instead, and looks for it in the user directory before the game data directory, so that
     * a player's own copy wins. That override is not ported yet (see {@code docs/Parked.md}).
     *
     * <p>Function parseWithResults coded on 261228, commented in full on 261228, in place of
     * {@code parse}, which returned the bare list, and updated on 261228 for the path opened.
     *
     * @param filename the path of the data file to read
     * @return the assembled items, never {@code null}. Each reader documents their order, and any
     *         item it adds that is not in the file, as {@code ObjectBaseReader} and
     *         {@code UIEntryReader} do
     * @throws IOException if the file cannot be opened or read
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the file has a lexer or
     *         grammar error
     * @throws DataFileParseException if the assembler refuses a record
     */
    @NotNull
    ParseResult<T> parseWithResults(@NotNull String filename) throws IOException;
}
