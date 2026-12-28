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
import uk.co.jackoftradesltd.backend.parser.grammars.vault.VaultGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.vault.VaultLexer;
import uk.co.jackoftradesltd.backend.parser.vault.VaultAssembler;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.cave.profiles.vault.Vault;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code vault.txt} into a list of {@link Vault}s. The four vault-specific pieces —
 * {@link VaultLexer}, {@link VaultGrammar}, the {@code file} rule lambda and {@link VaultAssembler}
 * — are handed to {@link GrammarDriver}, which owns the lex/parse/assemble ritual shared by the
 * readers that use it.
 *
 * <p>The one file covers all seven room-builder types C keeps in {@code vaults} — the three vault
 * sizes, their newer variants, and the interesting rooms — since the data distinguishes them only
 * by the {@code type:} line.
 *
 * <p><b>C counterpart:</b> {@code vault_parser} in {@code generate.c}, run as the last of the three
 * parsers in {@code run_template_parser}. Its nine {@code parse_vault_*} handlers, registered by
 * {@code init_parse_vault}, are performed by {@link VaultAssembler}, as is the building of the
 * list that {@code finish_parse_vault} hands to the global {@code vaults}; {@code run_parse_vault}
 * ({@code parse_file_quit_not_found}) is the file open inside {@link GrammarDriver}, where a
 * missing file is an {@link IOException} for {@code DungeonLoader.loadVaultTemplates} to turn into
 * a fatal error. This class itself only wires the grammar to the driver, so it has no C logic of
 * its own to mismatch.
 *
 * <p><b>Order of the result:</b> the list is in reverse file order, because {@link VaultAssembler}
 * prepends each vault, as {@code parse_vault_name} does by pointing the new record's {@code next}
 * at the previous head. The grammar itself keeps file order.
 *
 * <p><b>Directive order:</b> as in C, which registers nine independent one-line directives,
 * every record opens with {@code name:} and the other eight ({@code type:}, {@code rating:},
 * {@code rows:}, {@code columns:}, {@code min-depth:}, {@code max-depth:}, {@code flags:} and
 * {@code D:}) may follow in any order, be missing, or repeat. The order matters only where it
 * does in C, and {@link VaultAssembler} enforces that: {@code rows:} and {@code columns:} need
 * a {@code type:} before them, and each {@code D:} line is measured against the
 * {@code columns:} seen so far.
 *
 * <p><b>Where the Java differs from C</b> (the last two are recorded in
 * {@code docs/Accepted_Deviations.md} and {@code docs/Parked.md}): C accepts a directive ahead of
 * the first {@code name:} only to refuse it with {@code PARSE_ERROR_MISSING_RECORD_HEADER};
 * {@code VaultGrammar} refuses it as a syntax error, so it surfaces as a
 * {@code ParseCancellationException}. A blank before a number ({@code rating: 3}), text after one
 * ({@code rating:3x}) and a field after one ({@code rating:3:x}) are syntax errors here, where C
 * skips or ignores them. A bare {@code flags:} loads here with no flags, where C refuses it as a
 * missing field.
 *
 * <p><b>Errors:</b> as in C, where every {@code PARSE_ERROR_*} result stops the load, the first
 * error stops it here and nothing is returned. A syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses is thrown as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}.
 * Neither is caught here.
 *
 * <p><b>No counterpart for the clean-up:</b> {@code cleanup_vault}, which walks the global
 * {@code vaults} list and frees each name, type and text, has no Java equivalent. The garbage
 * collector reclaims the {@link Vault}s once the caller drops the list.
 *
 * <p>Class VaultReader coded before 260915, commented in full on 261019, updated on 261105 for the
 * removal of the soft-error path and the {@code record-count:} header, and on 261212 for the
 * clean-up note, and on 261227 once {@code extract} became a lambda, and on 261228 for the full
 * list of differences.
 *
 * @author Rowan Crowther
 */
public class VaultReader implements Reader<Vault> {
    /**
     * Logger handed to {@link GrammarDriver#run}, named after this class by
     * {@link LogManager#getLogger()}, so an I/O failure opening the data file is reported under
     * this reader's name. C has no counterpart: it reports a missing file through {@code quit()}.
     *
     * <p>Field logger coded before 260915, commented in full on 261019, updated on 261228 for how
     * the logger gets its name.
     */
    private final static Logger logger = LogManager.getLogger();

    /**
     * Parse the file and return just the assembled vaults, unwrapped from the {@link ParseResult}
     * that {@link #parseWithResults} gives.
     *
     * <p>Any error throws exactly as it does there, so there is no partial result, as in C. The C
     * counterpart is the {@code vault_parser} run as a whole ({@code generate.c}).
     *
     * <p>Function parse coded before 260915, commented in full on 261019, updated on 261105 for
     * the removal of the soft-error path.
     *
     * @param filename the data file to parse
     * @return every vault in the file, in reverse file order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<Vault> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parses {@code filename} and returns the assembled vaults, in reverse file order, wrapped in a
     * {@link ParseResult}. This is the entry point {@code DungeonLoader.loadVaultTemplates} uses.
     *
     * <p>A missing or unreadable file is an {@link IOException} (C:
     * {@code parse_file_quit_not_found} quits). A hard grammar or lexer error throws a
     * {@code ParseCancellationException}. Every problem {@link VaultAssembler} finds (a
     * {@code rows:} or {@code columns:} line whose {@code type:} names no room builder, a size over
     * the room builder's cap, a ragged layout, a bad flag) throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}, as C stops on a
     * {@code PARSE_ERROR_*}. No result is returned for a file that fails.
     *
     * <p>Function parseWithResults coded before 260915, commented in full on 261019, updated on
     * 261105 for the removal of the soft-error path, and on 261228 for the {@code @NotNull} return
     * and the unknown {@code type:}.
     *
     * @param filename the data file to parse
     * @return every vault in the file, in reverse file order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<Vault> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                VaultLexer::new,
                VaultGrammar::new,
                parser -> parser.file().profiles,
                new VaultAssembler(), logger);
    }
}
