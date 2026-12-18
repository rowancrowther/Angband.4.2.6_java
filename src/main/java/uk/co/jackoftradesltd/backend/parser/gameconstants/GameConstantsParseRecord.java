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

package uk.co.jackoftradesltd.backend.parser.gameconstants;

import java.util.List;

/**
 * Thin parse-DTO produced by the GameConstantsGrammar grammar for a single
 * line of lib/gamedata/constants.txt: its category, its field values and its line number.
 *
 * <p>C has no such object. {@code init.c} registers one format string per category in
 * {@code init_parse_constants()} (for example {@code "mon-gen sym label int value"} or
 * {@code "melee-critical-level int cutoff int mult int add str msg"}) and its parser splits and
 * converts each line in one step. Here the split is separated from the conversion: the
 * category is the leading token and {@code fields} holds every token after it, untouched, in
 * file order. A {@code sym label int value} line therefore arrives as two strings and a
 * {@code melee-critical-level} line as four.</p>
 *
 * <p>This class is the boundary between the grammar layer and the reader layer.
 * The grammar's only job is to extract raw text from the data file and populate
 * this record — no enum resolution, no number conversion, no domain-object construction, no
 * calls to GameConstants. Whether a category is known, how many fields it needs, whether a
 * label or number is valid and whether a message name exists are all decided later by
 * GameConstantsAssembler, which is where the {@code parse_constants_*()} handlers live.</p>
 *
 * <p>A DTO is used rather than returning domain values directly from the grammar, because the
 * domain model was still being ported and its constructors changed frequently. This is a
 * deliberate design decision, to uncouple a grammar from a changing constructor: the grammar is
 * "done" once it parses correctly, regardless of whether the domain class it feeds is ready.</p>
 *
 * <p>Field types are kept as Strings and primitives. The record is immutable only in its
 * references: the constructor stores the list it is given without copying it.</p>
 *
 * <p>Class GameConstantsParseRecord coded before 261218 / commented in full on 261218.
 *
 * @author Rowan Crowther
 */
public class GameConstantsParseRecord {
    /**
     * The line of constants.txt this record starts on, taken from the first token of the line
     * ({@code $start.getLine()} in the grammar's {@code line} rule), counting from 1.
     * Comment and blank lines are skipped but still counted, so it is the line number as seen in
     * an editor. Error messages quote it; it does not mark where an error occurred.
     *
     * <p>Field lineNumber coded on or before 260915 / commented in full on 261218.
     */
    private final int lineNumber;

    /**
     * The category for this group of fields, e.g. 'mon-gen'. This is the leading token of the
     * line, exactly as written; it is not checked against the categories C registers.
     *
     * <p>Field category coded on or before 260915 / commented in full on 261218.
     */
    private final String category;

    /**
     * The strings that followed the category on the line, in file order, e.g. 'chance', '500'.
     * The grammar guarantees at least one entry; it does not check the count against what the
     * category needs, and it does not convert numbers: '-1' is the text '-1'.
     *
     * <p>Field fields coded on or before 260915 / commented in full on 261218.
     */
    private final List<String> fields;

    /**
     * Builds the record for one line of constants.txt. Called once per line by the {@code file}
     * rule of GameConstantsGrammar. Nothing is validated or copied: all three arguments are
     * stored as given.
     *
     * <p>Constructor GameConstantsParseRecord coded before 260915 / commented in full on 261218.
     *
     * @param category   the main category for this group of fields
     * @param fields     the remaining strings in this group of fields
     * @param lineNumber the line number of this line - used in error handling
     */
    public GameConstantsParseRecord(String category, List<String> fields, int lineNumber) {
        this.category = category;
        this.fields = fields;
        this.lineNumber = lineNumber;
    }

    /**
     * Returns the line of constants.txt this record starts on, for use in error messages.
     *
     * <p>Function getLineNumber coded before 260915 / commented in full on 261218.
     *
     * @return the line this group of fields was on in the datafile 'constants.txt'
     */
    public int getLineNumber() {
        return lineNumber;
    }

    /**
     * Returns the category of the line, e.g. 'mon-gen'; GameConstantsAssembler dispatches on it.
     *
     * <p>Function getCategory coded before 260915 / commented in full on 261218.
     *
     * @return the main category for this group of fields, designated by the token at the start
     * of the line.
     */
    public String getCategory() {
        return category;
    }

    /**
     * Returns the fields after the category, in file order, as raw strings; e.g. 'chance', '500'.
     * This is the grammar's own list, not a copy, so a caller that changes it changes the record.
     *
     * <p>Function getFields coded before 260915 / commented in full on 261218.
     *
     * @return the fields of this line, separated into a List of Strings.
     */
    public List<String> getFields() {
        return fields;
    }
}
