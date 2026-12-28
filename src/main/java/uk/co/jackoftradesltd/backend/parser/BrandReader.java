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
import uk.co.jackoftradesltd.backend.parser.brand.BrandAssembler;
import uk.co.jackoftradesltd.backend.parser.grammars.brand.BrandGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.brand.BrandLexer;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.objects.Brand;

import java.io.IOException;
import java.util.List;

/**
 * Loads {@code lib/gamedata/brand.txt} into {@link Brand} objects - the catalogue of elemental
 * brands (ACID_3, FIRE_2 and so on) that ego items, artifacts, object kinds and timed effects name
 * by code. It is the thin hand-written bridge between the generated {@code BrandLexer} /
 * {@code BrandGrammar} pair and the game, plugged into the shared {@link GrammarDriver} pipeline
 * and implementing the common {@link Reader} contract.
 * <p>
 * It stands in for {@code brand_parser} in {@code obj-init.c}:
 * <ul>
 *   <li>{@code init_parse_brand} and the {@code parse_brand_*} handlers become the grammar plus
 *       {@link BrandAssembler}: the grammar collects each record's raw text, and the assembler
 *       resolves the {@code resist-flag:} and {@code vuln-flag:} names to monster race flags and
 *       turns the three numbers into ints;</li>
 *   <li>{@code run_parse_brand} (which calls {@code parse_file_quit_not_found}) becomes
 *       {@link GrammarDriver#run}, which opens the file; a file that cannot be read surfaces as an
 *       {@link IOException}, and the caller decides that it is fatal, as C's {@code quit()} is;</li>
 *   <li>{@code finish_parse_brand} becomes the list handed back, one {@link Brand} per
 *       {@code code:} block. Its 254-entry limit is applied by {@link BrandAssembler}, which
 *       refuses a 255th record as C returns {@code PARSE_ERROR_TOO_MANY_ENTRIES}, which
 *       {@code run_parser} in {@code datafile.c} turns into a {@code quit_fmt}. Copying the
 *       chain into the {@code brands} array and setting {@code z_info->brand_max} are not done
 *       here; {@code ObjectDataLoader.loadBrands} hands the list to {@code ObjectRegistry}.</li>
 * </ul>
 * This class itself only supplies the pieces {@link GrammarDriver#run} needs - the lexer and parser
 * constructors, the lambda that runs the {@code file} rule and returns its parse records, and the
 * assembler - and owns the logger.
 * <p>
 * <strong>List order.</strong> The grammar returns the parse records in file order, but the
 * {@link Brand} list that comes back is in <em>reverse</em> file order, because
 * {@link BrandAssembler} puts each brand at the front. That is C's order: {@code parse_brand_code}
 * pushes each record on the head of a chain, and {@code finish_parse_brand} fills {@code brands}
 * from slot 1 upward starting at that head, so slot 1 is the last record in the file (POIS_2 in the
 * shipped data) and ACID_3 comes last. It matters wherever two brands share a name and the first is
 * kept, such as {@code Rune.initRunes}.
 * <p>
 * As in C, the first error stops the load and nothing is returned: a syntax error is thrown from
 * {@link GrammarDriver#run} as a {@code ParseCancellationException}, and a record the assembler
 * refuses (an unknown, {@code NONE} or {@code MAX} resist or vulnerability flag, a number with a
 * leading {@code -} or with no digits to read, such as {@code power:ff}, a 255th brand) is thrown
 * as a {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}. Neither is caught here.
 * <p>
 * Directives. As in C, only {@code code:} is required: the other seven may come in any order, be
 * left out, or be repeated. The grammar reads them as independent optional lines after
 * {@code code:}, a second {@code code:} opens the next record, and a directive before any
 * {@code code:} is a syntax error (C's {@code PARSE_ERROR_MISSING_RECORD_HEADER}). A repeated
 * {@code name:} or {@code verb:} keeps the last line. The five numeric and flag directives reach
 * {@link BrandAssembler} line by line, so a bad earlier line ends the load even when a good one
 * follows, and the last line is the value kept.
 * <p>
 * Differences from C worth knowing about:
 * <ul>
 *   <li>A brand with no {@code vuln-flag:} line carries {@code RF_NONE}, as C's zero-filled record
 *       carries flag 0, and the same holds for a missing {@code resist-flag:}. A written
 *       {@code resist-flag:NONE} or {@code vuln-flag:NONE} ends the load, as C's {@code lookup_flag}
 *       refuses it, and so does {@code MAX}.</li>
 *   <li>A number too big for an int is clamped to {@link Integer#MAX_VALUE} where C wraps it, the
 *       accepted deviation recorded in {@code ParseUtils}.</li>
 *   <li>The list is base 0 and holds only real records: no blank slot 0. This is the accepted
 *       deviation recorded in the registry's class block, so {@code brand_max} is the plain record
 *       count, one lower than C's.</li>
 *   <li>The file is opened at exactly the path given. C's {@code parse_file} would look for a
 *       customized copy in the user directory first.</li>
 * </ul>
 *
 * <p>Class BrandReader coded before 260915, commented in full on 261017, updated on 261105 for the
 * removal of the soft-error path, on 261119 for the unordered and repeatable directives, and on
 * 261211 to say that the assembler applies the 254-brand limit, and re-checked against
 * {@code obj-init.c} and {@code datafile.c} the same day, and on 261227 once {@code extract} became
 * a lambda, and on 261228 for spelling, and on 261228 for the full list of refusals.
 *
 * @author Rowan Crowther
 */
public class BrandReader implements Reader<Brand> {
    /**
     * Logger handed to {@link GrammarDriver#run} so that an {@link IOException} while reading
     * {@code brand.txt} is logged under this reader's name before it is rethrown. Syntax and
     * assembler errors do not go through it: {@code ParseErrors} logs each syntax error,
     * and the assembler, or a helper it calls, logs each refused record, before throwing to the
     * caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261017, updated on 261105 for the
     * removal of the soft-error path, re-checked on 261211, and on 261228 for where syntax and
     * assembler errors are logged.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Parse the given file and return just the assembled brands, in C's order (the reverse of the
     * file's, see the class block), unwrapped from the {@link ParseResult} that
     * {@link #parseWithResults} gives. Satisfies the {@link Reader} contract.
     * <p>
     * A syntax error or a refused record throws, exactly as in {@link #parseWithResults}, so an
     * empty list only ever means a clean file with no records.
     *
     * <p>Function parse coded before 260915, commented in full on 261017, updated on 261105 for
     * the removal of the soft-error path, re-checked on 261211.
     *
     * @param filename the brand data file to read
     * @return every {@link Brand} in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    @Override
    public @NotNull List<Brand> parse(@NotNull String filename) throws IOException {
        return parseWithResults(filename).items();
    }

    /**
     * Parse the given file, returning the assembled {@link Brand} list (in C's order, the reverse
     * of the file's) wrapped in a {@link ParseResult}.
     * <p>
     * This is the Java counterpart of {@code run_parse_brand} and the {@code parse_brand_*}
     * handlers in {@code obj-init.c}: it wires {@code BrandLexer}, {@code BrandGrammar}, the
     * {@code file} rule lambda and {@link BrandAssembler} into {@link GrammarDriver#run}. As C
     * stops at the first error, so does this: a syntax error throws a
     * {@code ParseCancellationException}; an unknown, {@code NONE} or {@code MAX} resist or
     * vulnerability flag, a number with a leading {@code -} or with no digits to read, or a
     * 255th record throws a
     * {@link uk.co.jackoftradesltd.channel.parser.DataFileParseException}; and no result is
     * returned. A number too large for an int is not an error: it is clamped to
     * {@link Integer#MAX_VALUE} where C wraps it, the accepted deviation recorded in
     * {@code ParseUtils}. An unreadable file is an {@link IOException}, the analogue of
     * {@code parse_file_quit_not_found}'s {@code quit()}.
     *
     * <p>Function parseWithResults coded before 260915, commented in full before 260915, provenance
     * stamp added on 260915, commented in full again on 261017, updated on 261105 for the removal
     * of the soft-error path, and on 261211 for the full list of refusals and the clamp, re-checked
     * against {@code run_parse_brand} the same day, and on 261227 once {@code extract} became a
     * lambda, and on 261228 for the full list of refusals.
     *
     * @param filename the brand data file to read
     * @return every brand in the file, in C's order
     * @throws IOException if the file cannot be read
     */
    public @NotNull ParseResult<Brand> parseWithResults(@NotNull String filename) throws IOException {
        return GrammarDriver.run(filename,
                BrandLexer::new,
                BrandGrammar::new,
                parser -> parser.file().records,
                new BrandAssembler(), logger);
    }
}
