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

package uk.co.jackoftradesltd.backend.io.bespokeexceptions;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Unchecked exception thrown when game data that is being loaded cannot be
 * accepted: a malformed token, an out-of-range number or a name that does not
 * resolve. The throwers are data-file loaders, record constructors and
 * resolve steps, not only the parser run step. It is a
 * {@link RuntimeException} because a malformed game data file is
 * unrecoverable at load time and should abort loading rather than force every
 * call site to handle it; the message is also logged on construction so the
 * failure is recorded even if the stack trace is swallowed higher up.
 *
 * <p>This class has no single C counterpart. It stands in for the fatal calls
 * to {@code quit_fmt()} in {@code datafile.c}, function {@code run_parser()}:
 * <ul>
 * <li>A non-zero result from the parser's run step goes to
 * {@code print_error()}, which reports the file name, line, column, parser
 * message and the {@code parser_error_str} description (the
 * {@code PARSE_ERROR_*} codes in {@code list-parser-errors.h}) with
 * {@code msg()}, then calls {@code quit_fmt()}.</li>
 * <li>A non-zero result from the finish step reports "Parser finish error in"
 * the file name and the {@code parser_error_str} description with
 * {@code msg()}, then calls {@code quit_fmt()}. That path has no line or
 * column.</li>
 * </ul>
 * C never returns from either, so the exception is the Java equivalent of
 * that {@code quit_fmt()} call. Java carries only a free-text message, not a
 * {@code PARSE_ERROR_*} code, line or column, so a thrower must put whatever
 * location and reason it has into the message.
 *
 * <p>Because the constructor logs the message at error level, a thrower should
 * not log it as well; doing so records the failure twice.
 *
 * <p>Class InvalidTokenFoundDuringParse coded before 261016, commented in full on 261205.
 *
 * @author Rowan Crowther
 */
public class InvalidTokenFoundDuringParse extends RuntimeException {
    /**
     * Logger used to record the failure as soon as the exception is built. It
     * is the Java counterpart of the {@code msg()} call in C's
     * {@code print_error()}, which reports the parse error before
     * {@code quit_fmt()} ends the program. It is a static field, so every
     * exception shares the one logger obtained from {@link LogManager}, named
     * after this class.
     *
     * <p>Field logger coded before 261016, commented in full on 261205.
     */
    private static final Logger logger = LogManager.getLogger(InvalidTokenFoundDuringParse.class);

    /**
     * Build the exception, logging the supplied message immediately. The
     * message is handed to {@link RuntimeException} unchanged, so
     * {@link #getMessage()} returns exactly what the thrower supplied. The log
     * entry is written here, when the exception is built, not when it is
     * thrown or caught, so building one without throwing it still logs.
     *
     * <p>Constructor InvalidTokenFoundDuringParse coded before 261016, commented in full on 261205.
     *
     * @param message description of the offending token, value or name, with
     *                whatever file, line and column the thrower knows
     */
    public InvalidTokenFoundDuringParse(String message) {
        super(message);
        logger.error(message);
    }
}
