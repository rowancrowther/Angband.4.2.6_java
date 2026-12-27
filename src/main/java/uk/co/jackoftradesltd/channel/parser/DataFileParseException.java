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

/**
 * Thrown when a game data file parses cleanly but holds a value the game cannot accept, such as
 * an unknown name or a number out of range. It ends the load.
 *
 * <p>C has no exception to match it. It stands in for the two places where {@code run_parser()}
 * ({@code datafile.c}) reports bad data and calls {@code quit_fmt()}:
 * <ul>
 *   <li>a directive handler returns an error while the file is being read ("Parse error in
 *       &lt;file&gt; line ...");</li>
 *   <li>the {@code finish} hook returns a non-zero value ("Parser finish error in
 *       &lt;file&gt;").</li>
 * </ul>
 * C's message carries only a general error category. Java also throws this in some places where C
 * does not report an error at all, such as a file on which C would crash
 * ({@code docs/C_Crashes_Java_Throws.md}).
 *
 * <p>A syntax error is a different exception: {@link ParseErrors#throwIfAny()} throws ANTLR's
 * {@code ParseCancellationException} before any record is assembled.
 *
 * <p>It is unchecked because a bad data file cannot be recovered from during the load, so no
 * caller in between is made to handle it. {@link GrammarDriver#run} lets it through untouched.
 *
 * <p><strong>The thrower does the logging.</strong> This class logs nothing itself, so whoever
 * builds one logs the same message at {@code FATAL} first. {@code InvalidTokenFoundDuringParse}
 * works the other way round and logs in its own constructor.
 *
 * <p>Class DataFileParseException coded before 261227, commented in full on 261227.
 *
 * @author Rowan Crowther
 */
public class DataFileParseException extends RuntimeException {
    /**
     * Builds the exception with the thrower's message, which {@link #getMessage()} returns
     * unchanged. There is no error code, line or column field as in C's {@code print_error()}
     * ({@code datafile.c}), so the message has to carry whatever the thrower knows: usually the
     * line, the file and the value that was refused.
     *
     * <p>It takes no cause. A thrower that is replacing another exception logs that one along with
     * the message if its details are worth keeping.
     *
     * <p>Constructor DataFileParseException coded before 261227, commented in full on 261227.
     *
     * @param message what was refused and where, already logged by the thrower
     */
    public DataFileParseException(String message) {
        super(message);
    }
}
