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

package uk.co.jackoftradesltd.backend.parser.curse;

/**
 * One {@code curse:<name>:<power>} line, as an {@code object.txt}, {@code ego_item.txt} or
 * {@code artifact.txt} entry lists it. The three grammars that read those files
 * ({@code ItemObjectGrammar}, {@code EgoItemsGrammar} and {@code ArtifactGrammar}) build one
 * record per line, and the parse record of the entry holds them in file order.
 *
 * <p>C reads the line as {@code "curse sym name int power"} in {@code parse_object_curse},
 * {@code parse_ego_curse} and {@code parse_artifact_curse} ({@code obj-init.c}). Those three
 * functions are identical: each looks the name up in the {@code curses} array from slot 1, returns
 * {@code PARSE_ERROR_UNRECOGNISED_CURSE} if it is not found, and stores the power in the entry's
 * {@code curses} array only when it is above zero. None of that is done here. The record is a
 * plain carrier across the parser boundary: the name and the power are kept as the text of the
 * line, with no trimming and no check, and each assembler looks the name up and converts the
 * power ({@code power > 0} included).
 *
 * <p>A curse that is not found, or a power of zero or below, is therefore still a record. C
 * also never sees a blank name or a non-numeric power, because the parser refuses the line first;
 * here the grammar does that.
 *
 * <p>Record FullCurseDataParseRecord coded before 261215, commented in full on 261215.
 *
 * @param name    the curse name exactly as written between the first two colons; it may hold
 *                spaces, as {@code air swing} does, and is matched against the curse registry
 *                by the assembler
 * @param power   the power as the text of the line; the assembler converts it, and keeps the
 *                curse only when the number is above zero
 * @param timeout a Java-only component with no counterpart on the C line; the grammars always
 *                fill it with {@code "0"} and no assembler reads it, as the {@code CurseData}
 *                each assembler builds takes a literal 0 for its timeout. In C an object's curse
 *                timeout is set when the curse is applied, from the {@code time:} line of
 *                {@code curse.txt}, not from the entry's {@code curse:} line. It is a
 *                placeholder for a later requirement
 */
public record FullCurseDataParseRecord(String name,
                                       String power,
                                       String timeout) {

}
