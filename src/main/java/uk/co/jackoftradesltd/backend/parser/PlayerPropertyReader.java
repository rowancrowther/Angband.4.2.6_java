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
import uk.co.jackoftradesltd.backend.parser.grammars.playerproperty.PlayerPropertyGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.playerproperty.PlayerPropertyLexer;
import uk.co.jackoftradesltd.backend.parser.playerproperty.PlayerPropertyAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.player.PlayerProperty;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code player_property.txt} into {@link PlayerProperty}s (the catalogue of every player flag,
 * object flag and elemental resistance, immunity and vulnerability, each with a display name, a
 * description and any bindings to the user-interface entries of {@code ui_entry.txt}) by driving
 * {@code PlayerPropertyLexer} and {@code PlayerPropertyGrammar}, the hand-written bridge between the
 * generated parser and the game. It stands in for {@code player_property_parser} in the C original's
 * {@code init.c}: {@code init_parse_player_prop} (the six directives {@code type}, {@code code},
 * {@code desc}, {@code name}, {@code value} and {@code bindui}, which the grammar's {@code property}
 * rule takes), {@code run_parse_player_prop} (a single call to {@code parse_file_quit_not_found}) and
 * the list-building half of {@code finish_parse_player_prop}.
 *
 * <p>The rest of C's work is done elsewhere. The {@code parse_player_prop_*} handlers and the
 * expansion in {@code finish_parse_player_prop} are {@link PlayerPropertyAssembler}: it resolves the
 * {@code code} against {@code PlayerFlag} or {@code ObjectFlag}, reads the numbers, and turns each
 * {@code type:element} record into one property per element. C binds each {@code bindui} to its UI
 * entry at that point with {@code bind_player_ability_to_ui_entry_by_name}; the Java property keeps
 * the raw entry name for the UI layer to resolve. {@code cleanup_player_prop} has no counterpart, as
 * the garbage collector frees the properties. The caller is
 * {@code PlayerDataLoader.loadPlayerProperties()}, which stops the load on an unreadable file.
 *
 * <p>The properties come back in file order, which is C's {@code player_abilities} order: each
 * {@code parse_player_prop_type} links its record after the last, and {@code finish_parse_player_prop}
 * copies the records over in that order. An {@code element} record is expanded in place, one property
 * per element in {@code list_element_names} order, so the shipped file's 44 records give 116
 * properties. C adds a blank ability to the list when the file has no records; the Java list holds
 * only real properties.
 *
 * <p>C quits on the first bad line, and so does this reader: a lexer or grammar error is thrown
 * from {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a {@code code:} or
 * {@code bindui:} value the assembler cannot resolve is thrown as a
 * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here, and
 * no properties are returned. A file that cannot be opened is an {@link IOException}, where C
 * quits.
 *
 * <p>The grammar takes the lines of a record as C does. After its {@code type:}, a record may carry
 * any mix of {@code code}, {@code bindui}, {@code name}, {@code desc} and {@code value}, in any
 * order and any number of times, or none of them. A repeated {@code code:}, {@code name:} or
 * {@code value:} keeps the last, the {@code desc:} lines are joined end to end wherever they sit,
 * and every {@code bindui:} is kept, in file order. A file with no records loads nothing. The
 * grammar is still stricter than C on a {@code type:} other than {@code player}, {@code object} or
 * {@code element}, on a {@code bindui:} name with a stray {@code <} or {@code >} or an empty tag,
 * and on a {@code value:} written in hex or followed by text; each is a hard error where C reads
 * it. The {@code bindui:} one is accepted, in {@code docs/Accepted_Deviations.md}, and the other
 * two are in {@code docs/grammar_issues.md}. A {@code value:} on a {@code player} or {@code object}
 * record is read and then dropped, as in C. A record with no {@code name:} or {@code desc:} gets
 * the empty string where C has {@code NULL}.
 *
 * <p>Class PlayerPropertyReader coded before 260915, commented in full on 261018, updated on 261105
 * for the removal of the soft-error path and the {@code record-count:} header, and for the
 * assembler now refusing a sentinel {@code code:} and reading {@code aux} as C does, and on 261119
 * for the grammar taking a record's lines in any order and any number of times, and on 261227 once
 * {@code extract} became a lambda, and on 261228 for the dropped {@code value:} and the accepted
 * {@code bindui:} names.
 *
 * @author Rowan Crowther
 */
public class PlayerPropertyReader implements Reader<PlayerProperty> {
    /**
     * Logger handed to {@link GrammarDriver#run}, which logs an {@link IOException} under this
     * reader's name before rethrowing it. The reader itself never logs.
     *
     * <p>Field logger coded before 260915, commented in full on 261018.
     */
    private final static Logger logger = LogManager.getLogger();

    /**
     * Reads {@code filename} and returns the assembled properties in file order, unwrapped from the
     * {@link ParseResult} that {@link #parseWithResults} gives. Any error throws exactly as it does
     * there.
     *
     * <p>Function parse coded before 260915, commented in full on 261018, updated on 261105 for
     * the removal of the soft-error path, and on 261228 when its empty {@code @Contract} went.
     *
     * @param filename the {@code player_property.txt} file to read
     * @return every player property in the file, in file order
     * @throws IOException if the file cannot be opened or read
     */
    @NotNull
    @Override
    public List<PlayerProperty> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Reads {@code filename} and returns the assembled {@link PlayerProperty}s wrapped in a
     * {@link ParseResult}. This is the Java form of C's {@code run_parse_player_prop} followed by
     * {@code finish_parse_player_prop}, and the entry point
     * {@code PlayerDataLoader.loadPlayerProperties()} uses. {@link GrammarDriver#run} does the lex,
     * parse, extract and assemble.
     *
     * <p>As C quits on a {@code code:} it cannot find or one on an {@code element} record, and on a
     * {@code bindui} value that is not a number or is {@code 2147483647} or more, the assembler
     * throws a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException} on each, and no
     * result is returned. A {@code type:} other than {@code player}, {@code object} or
     * {@code element} never gets that far: the lexer rejects it, and it is thrown as a
     * {@code ParseCancellationException}. A file that cannot be opened is an {@link IOException},
     * where C's {@code parse_file_quit_not_found} quits.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261018, updated on
     * 261105 for the removal of the soft-error path, and on 261228 for the {@code @NotNull} return
     * and the full list of refusals.
     *
     * @param filename the {@code player_property.txt} file to read
     * @return every player property in the file, in file order
     * @throws IOException if the file cannot be opened or read
     */
    public @NotNull ParseResult<PlayerProperty> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                PlayerPropertyLexer::new,
                PlayerPropertyGrammar::new,
                parser -> parser.file().properties,
                new PlayerPropertyAssembler(),
                logger);
    }
}