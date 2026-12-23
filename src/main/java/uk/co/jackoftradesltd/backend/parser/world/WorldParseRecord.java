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

package uk.co.jackoftradesltd.backend.parser.world;

/**
 * The raw values of one {@code level:} line of {@code lib/gamedata/world.txt}, built by the
 * {@code line} rule of {@code WorldGrammar.g4} and read by {@link WorldAssembler}, which turns each
 * record into a {@link uk.co.jackoftradesltd.middle.cave.World}. C has no such record:
 * {@code parse_world_level} in {@code init.c} reads the fields {@code depth}, {@code name},
 * {@code up} and {@code down} straight from the parser into a {@code struct level}
 * ({@code game-world.h}), and links that onto the end of the {@code world} list. The first four
 * components here answer to those four fields in that order. There is no counterpart to
 * {@code next}: file order is the order of the list the grammar returns.
 *
 * <p>The four fields are held as the text read. Nothing is interpreted or checked here, so
 * {@code "None"} stays as text where C stores {@code NULL}, and a level number stays as written
 * ({@code "010"}, {@code "0x10"}) until the assembler reads it in base 0. C converts it as the line
 * is parsed and refuses one with no digits there; here that refusal comes from the assembler, after
 * the whole file has been through the grammar. Text after the {@code down} field, from a further
 * {@code :} on, is not part of any component, as C never reads it.
 *
 * <p>For example, {@code level:0:Town:None:Angband 1} on line 6 gives {@code "0"}, {@code "Town"},
 * {@code "None"}, {@code "Angband 1"} and 6.
 *
 * <p>Record WorldParseRecord coded on 261223, commented in full on 261223. It replaced a class of the
 * same name that held the line number as text.
 *
 * @param levelNumber the level number as written, e.g. {@code "0"} for the town; C's {@code depth}.
 *                    The assembler refuses it if it has no digits
 * @param levelName   the name of the level, e.g. {@code "Town"} or {@code "Angband 7"}; C's
 *                    {@code name}
 * @param up          the name of the level above, or {@code "None"} if there is none
 * @param down        the name of the level below, or {@code "None"} if there is none
 * @param lineNumber  the line of the file the record starts on, counted from 1 with comment and blank
 *                    lines included, for the message when the level number is refused
 * @author Rowan Crowther
 */
public record WorldParseRecord(String levelNumber,
                               String levelName,
                               String up,
                               String down,
                               int lineNumber) {

}
