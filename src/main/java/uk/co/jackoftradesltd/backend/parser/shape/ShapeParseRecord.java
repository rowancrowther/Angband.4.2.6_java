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

package uk.co.jackoftradesltd.backend.parser.shape;

import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;

import java.util.List;
import java.util.Map;

/**
 * The raw, un-interpreted capture of one {@code shape.txt} record, produced by
 * {@code ShapeGrammar} and consumed by {@link ShapeAssembler}.
 *
 * <p>Everything taken from the file is kept as the text that was written: no enum resolution, integer
 * parsing or cross-field validation happens here. That is all left to the assembler, which turns
 * this into a {@link uk.co.jackoftradesltd.middle.player.PlayerShape}. Each effect is an
 * {@link EffectParseRecord}, itself unresolved, and {@link #line} is the one number, supplied by the
 * parser. A directive that was absent arrives as an empty string or an empty collection, not
 * {@code null} (the grammar seeds them), so the only required field is {@link #name}.
 *
 * <p>C has no such intermediate stage: the {@code parse_shape_*} handlers in {@code init.c} write
 * each line straight into {@code struct player_shape} ({@code player.h}). That struct's
 * {@code sidx} and {@code num_blows} have no component here, being counts rather than anything
 * written in the file.
 *
 * <p>The directives {@code obj-flags}, {@code player-flags}, {@code values}, {@code blow} and
 * {@code effect} may be repeated, and the grammar gathers every such line of one shape into one
 * collection. The lists keep file order and any duplicates. {@link #values} keeps the last figure
 * for a name given twice, as C's {@code parse_shape_values} in {@code init.c} does, and does not
 * keep file order. A repeated {@code combat:} or {@code skill-*} line replaces the earlier one.
 *
 * <p>Class ShapeParseRecord coded before 261222, commented in full on 261222.
 *
 * @param name             the shape's display name (the record header; the only required field)
 * @param combatToh        raw to-hit modifier from the {@code combat:} line, or {@code ""}
 * @param combatTod        raw to-damage modifier from the {@code combat:} line, or {@code ""}
 * @param combatToa        raw to-armour modifier from the {@code combat:} line, or {@code ""}
 * @param skillDisarmPhys  raw {@code skill-disarm-phys:} value, or {@code ""}
 * @param skillDisarmMagic raw {@code skill-disarm-magic:} value, or {@code ""}
 * @param skillSave        raw {@code skill-save:} value, or {@code ""}
 * @param skillStealth     raw {@code skill-stealth:} value, or {@code ""}
 * @param skillSearch      raw {@code skill-search:} value, or {@code ""}
 * @param skillMelee       raw {@code skill-melee:} value, or {@code ""}
 * @param skillThrow       raw {@code skill-throw:} value, or {@code ""}
 * @param skillDig         raw {@code skill-dig:} value, or {@code ""}
 * @param oFlags           object-flag tokens from every {@code obj-flags:} line, as written: an {@code OF_}
 *                         prefix is kept if the file has one
 * @param pFlags           player-flag tokens from every {@code player-flags:} line, as written: a
 *                         {@code PF_} prefix is kept if the file has one
 * @param values           {@code values:} entries as token -> int-string (both {@code obj_mods}
 *                         and {@code RES_}-prefixed elements; the assembler splits the two);
 *                         an empty bracket, {@code STR[]}, is held as {@code "0"}
 * @param effects          one raw {@link EffectParseRecord} per effect block of the shape, in file order
 * @param blows            every {@code blow:} verb in file order, duplicates preserved (they weight
 *                         selection frequency)
 * @param line             1-based source line of the {@code name:} header, for error reporting
 * @author Rowan Crowther
 */
public record ShapeParseRecord(String name,
                               String combatToh,
                               String combatTod,
                               String combatToa,
                               String skillDisarmPhys,
                               String skillDisarmMagic,
                               String skillSave,
                               String skillStealth,
                               String skillSearch,
                               String skillMelee,
                               String skillThrow,
                               String skillDig,
                               List<String> oFlags,
                               List<String> pFlags,
                               Map<String, String> values,
                               List<EffectParseRecord> effects,
                               List<String> blows,
                               int line) {
}
