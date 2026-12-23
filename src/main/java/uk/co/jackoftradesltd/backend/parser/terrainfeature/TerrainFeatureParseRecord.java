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

package uk.co.jackoftradesltd.backend.parser.terrainfeature;

import java.util.List;

/**
 * The text of a single {@code terrain.txt} block, as {@code TerrainFeatureGrammar} collected it and
 * before any of it is interpreted. The values from the file are kept as Strings (or a list of
 * Strings) with only the directive keyword removed; the enum lookups, integer parsing and
 * glyph/colour construction are left to {@link TerrainFeatureAssembler}. The two {@code int}s,
 * {@code line} and {@code nameCount}, are the grammar's own notes about the block.
 *
 * <p>It stands in for the text that the {@code parse_feat_*} handlers ({@code init.c}) are given
 * while they fill one {@code struct feature} ({@code cave.h}). C resolves each line into the struct
 * as it reads it; here the text is collected first and resolved once the whole file has parsed. The
 * struct's {@code fidx} and {@code shopnum} have no component, as neither is read from the file.
 *
 * <p><strong>Repeated lines</strong> are folded together, as C's handlers do:
 * <ul>
 *   <li>{@code desc:}, the five messages, {@code look-prefix:} and {@code look-in-preposition:} are
 *       joined in file order with no separator, as {@code string_append()} joins them.</li>
 *   <li>{@code flags:} lines add to one list, in file order.</li>
 *   <li>{@code graphics:}, {@code mimic:}, {@code priority:}, {@code digging:} and
 *       {@code resist-flag:} keep the last line. An earlier line's value is lost, so the assembler
 *       never checks it, where C checks each line as it reads it. So a bad {@code mimic:},
 *       {@code priority:}, {@code digging:} or {@code resist-flag:} followed by a good one loads,
 *       where C stops. This is parked in {@code docs/Parked.md}.</li>
 *   <li>{@code name:} keeps the last line, but C refuses a second one, so {@code nameCount} tells the
 *       assembler to refuse it too.</li>
 * </ul>
 *
 * <p><strong>Prefixes</strong> are not stripped: a code or flag is held as written, normally the
 * bare name ({@code FLOOR}, {@code LOS}, {@code IM_FIRE}), but {@code TF_LOS} if the file says so. C
 * refuses the prefixed form; the assembler's lookups accept it, an accepted deviation.
 *
 * <p>Optional directives that were absent arrive as the empty string (or an empty list), never
 * {@code null} - the grammar's {@code @init} blocks seed those defaults - so the assembler can
 * distinguish "absent" with an {@code isEmpty()} guard rather than a null check.
 *
 * <p>Class TerrainFeatureParseRecord coded before 261118, updated on 261118 for the name count,
 * commented in full on 261223.
 *
 * @param code              the terrain code from {@code code:}, as written
 * @param name              the printable terrain name (the last {@code name:} line), or empty if none
 * @param desc              the flavour description, joined across {@code desc:} lines, or empty
 * @param mimic             the code of the terrain this one mimics, as written, or empty if none
 * @param priority          the mini-map display priority as text, or empty
 * @param dig               the digging-difficulty index as text, or empty
 * @param flags             the terrain flag names from every {@code flags:} line, as written, or an
 *                          empty list
 * @param glyph             the raw display glyph from {@code graphics:} (the last line), or empty if
 *                          the record has none
 * @param colour            the raw display colour from {@code graphics:} (the last line), or empty
 *                          if the record has none; empty exactly when {@code glyph} is. It is the
 *                          rest of the line, colons included, where C's {@code parser_parse()}
 *                          ({@code parser.c}) cuts it at the next colon; parked in
 *                          {@code docs/Parked.md}
 * @param walkMsg           the message shown when walking onto this terrain, or empty
 * @param runMsg            the message shown when running onto this terrain, or empty
 * @param hurtMsg           the message shown when this terrain hurts the player, or empty
 * @param dieMsg            the message shown when this terrain kills the player, or empty
 * @param confusedMsg       the message for a confused monster moving into this terrain, or empty
 * @param lookPrefix        the prefix shown before the name when looking, or empty
 * @param lookInPreposition the preposition used when looking at one's own position, or empty
 * @param resistFlag        the one monster race flag name that resists this terrain, as written, or
 *                          empty if none
 * @param line              the 1-based line of the record's {@code code:}, for error reporting
 * @param nameCount         how many {@code name:} lines the record held; the assembler refuses a count
 *                          above one, as C's {@code parse_feat_name()} refuses a repeated name
 * @author Rowan Crowther
 */
public record TerrainFeatureParseRecord(String code, String name, String desc,
                                        String mimic, String priority,
                                        String dig, List<String> flags, String glyph,
                                        String colour, String walkMsg, String runMsg,
                                        String hurtMsg, String dieMsg, String confusedMsg,
                                        String lookPrefix, String lookInPreposition,
                                        String resistFlag, int line, int nameCount) {
}
