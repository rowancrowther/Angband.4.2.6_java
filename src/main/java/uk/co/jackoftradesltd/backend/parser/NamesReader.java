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

package uk.co.jackoftradesltd.backend.parser;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.grammars.names.NamesGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.names.NamesLexer;
import uk.co.jackoftradesltd.backend.parser.names.NamesAssembler;
import uk.co.jackoftradesltd.backend.parser.names.NamesParseRecord;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.game.Name;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code names.txt} into {@link Name}s by driving {@code NamesLexer} and {@code NamesGrammar},
 * the hand-written bridge between the generated parser and the game. It stands in for
 * {@code names_parser} in the C original's {@code init.c}: {@code init_parse_names} (the two
 * directives {@code section:} and {@code word:}, which the grammar's {@code section} and
 * {@code word} rules take), {@code run_parse_names} (a single call to
 * {@code parse_file_quit_not_found}) and the reading half of {@code finish_parse_names}.
 *
 * <p>The rest of C's work is done elsewhere. {@code parse_names_section} and
 * {@code parse_names_word} are the grammar and {@link NamesAssembler}: the grammar gathers each
 * {@code section:} line and the {@code word:} lines that follow it into a {@link NamesParseRecord},
 * and the assembler turns the section text into the {@code int} of a {@link Name}. The flattening
 * of the words into one list per section, which {@code finish_parse_names} does into
 * {@code name_sections}, is {@code MiscRegistry.setNames}, called by
 * {@code MiscDataLoader.loadNames()}. The range check on the section number, C's
 * {@code PARSE_ERROR_OUT_OF_BOUNDS}, is made by {@link NamesAssembler}, and {@code setNames}
 * checks it again. {@code cleanup_names} has no counterpart, as the garbage collector frees the
 * words.
 *
 * <p>A record here is a whole section block, not a single word. C keeps a running section number
 * and a word list per section, so a second {@code section:1} block adds to the first; this reader
 * returns two {@link Name}s with section 1 and leaves it to {@code setNames} to join them. Each
 * block's words come back in file order where C's list holds them reversed, which nothing can tell
 * apart because {@code build_prob} in {@code randname.c} only counts letter transitions.
 *
 * <p>The text of a word is everything after {@code word:} to the end of the line, as it is in C.
 * Spaces before and after it belong to it, and only the first {@code :} splits the directive
 * off, so a word may itself contain a colon or a hash.
 *
 * <p>C's running section number starts at 0, so a {@code word:} line ahead of the first
 * {@code section:} is filed under section 0, a slot nothing reads. The grammar's {@code file}
 * rule takes those words and throws them away, so the file loads and no {@link Name} is made
 * for them; a file of nothing but such words, like a file with no lines at all, loads as an
 * empty list.
 *
 * <p>C quits on the first bad line, and so does this reader: a lexer or grammar error is thrown
 * from {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a section number the
 * assembler refuses (negative, zero or past the last name type) is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here, and
 * no names are returned. A file that cannot be opened is an {@link IOException}, where C quits. One
 * of those refusals is not C's: C loads {@code section:0} into the slot nothing reads, and refusing
 * it here is an accepted deviation ({@code docs/Accepted_Deviations.md}, "Names").
 *
 * <p>Class NamesReader coded before 260915, commented in full on 261018, updated on 261105 for the
 * removal of the soft-error path and the {@code record-count:} header, and on 261212 for the
 * leading-word and word-text notes, and on 261227 once {@code extract} became a lambda, and on
 * 261228 for the refusal of section 0.
 *
 * @author Rowan Crowther
 */
public class NamesReader implements Reader<Name> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * reader's name before rethrowing it. The reader itself never logs.
     *
     * <p>Field logger coded before 260915, commented in full on 261018.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Reads {@code filename} and returns the assembled names, one per {@code section:} block in
     * file order, unwrapped from the {@link ParseResult} that {@link #parseWithResults} gives. Any
     * error throws exactly as it does there, so an empty list only ever means a file with no
     * {@code section:} line: an empty or comment-only file, or one whose only {@code word:} lines
     * come before any section and are dropped.
     *
     * <p>Function parse coded before 260915, commented in full on 261018, updated on 261105 for
     * the removal of the soft-error path, and on 261212 for the leading-word case.
     *
     * @param filename the names data file to read
     * @return every name section in the file, in file order
     * @throws IOException if the file cannot be opened or read
     */
    @Override
    public @NotNull List<Name> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Reads {@code filename} and returns the assembled {@link Name}s, in file order, wrapped in a
     * {@link ParseResult}. This is the Java form of C's {@code run_parse_names} followed by the
     * reading half of {@code finish_parse_names}, and the entry point
     * {@code MiscDataLoader.loadNames()} uses.
     *
     * <p>A clean file gives the names; the shipped file gives two, section 1 with 601 words and
     * section 2 with 587. A lexer or grammar error throws a {@code ParseCancellationException}, a
     * section number out of range throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, and neither gives a
     * result. A file that cannot be opened is an {@link IOException}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261018, updated on
     * 261105 for the removal of the soft-error path, and on 261228 for the {@code @NotNull} return.
     *
     * @param filename the names data file to read
     * @return every name section in the file, in file order
     * @throws IOException if the file cannot be opened or read
     */
    public @NotNull ParseResult<Name> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                NamesLexer::new,
                NamesGrammar::new,
                parser -> parser.file().records,
                new NamesAssembler(), logger);
    }
}
