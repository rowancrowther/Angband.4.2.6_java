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

package uk.co.jackoftradesltd.backend.parser.realm;

/**
 * The raw text values and the source line of one realm record from {@code realm.txt}, produced by
 * {@link uk.co.jackoftradesltd.backend.parser.grammars.realm.RealmGrammar} before any value is looked
 * up. It is the hand-off from the ANTLR parse to
 * {@link uk.co.jackoftradesltd.backend.parser.realm.RealmAssembler}, which turns it into a typed
 * {@link uk.co.jackoftradesltd.middle.magic.MagicRealm}. The assembler resolves the stat name, gives
 * a realm with no {@code verb:} line the verb {@code "execute"} and refuses one with no
 * {@code spell-noun:} line. Any other name, verb, spell-noun or book-noun passes through as it is.
 *
 * <p>It holds what C's {@code parse_realm_name}, {@code parse_realm_stat}, {@code parse_realm_verb},
 * {@code parse_realm_spell_noun} and {@code parse_realm_book_noun} ({@code init.c}) write into
 * {@code struct magic_realm} ({@code player.h}). That struct's {@code code} has no component here, as
 * no directive sets it, and its {@code next} link is the order of the assembled list.
 *
 * <p>Three differences from the C struct follow from keeping raw text:
 * <ul>
 *   <li>The stat is text, where C holds the index that {@code stat_name_to_idx} gave.</li>
 *   <li>A directive the realm lacks is {@code ""}, where C's zero-filled struct holds {@code NULL}
 *       for a text and 0, which is strength, for the stat.</li>
 *   <li>There is one value for each directive and the last line wins. C overwrites too, but it
 *       checks every {@code stat:} line as it reads it, so a bad earlier one stops C and is never
 *       seen here (parked, see {@code docs/Parked.md}).</li>
 * </ul>
 *
 * <p>{@code name:}, {@code verb:}, {@code spell-noun:} and {@code book-noun:} need a value: one with
 * nothing after its colon is a grammar error, so no record reaches the assembler. A value of
 * only blanks is refused the same way, with or without a newline after it, although C reads it as
 * that text (parked, see {@code docs/Parked.md}). Colons are kept, so {@code verb::} gives {@code ":"}, as in C.
 *
 * <p>Record RealmParseRecord coded before 260915, commented in full on 261222, updated on
 * 261222 to record what the assembler does with a missing verb and spell-noun and that a blank
 * value is refused on an unterminated last line too.
 *
 * @param name      the {@code name:} value, the realm's display name (e.g. {@code "arcane"}), with
 *                  any colons it holds
 * @param stat      the {@code stat:} value, the primary casting stat's name, uncut (e.g.
 *                  {@code "INT"}); {@code ""} if the realm has no {@code stat:} line, and
 *                  {@code null} if the line has nothing or only blanks after
 *                  {@code stat:}, which the assembler refuses
 * @param verb      the {@code verb:} value, the casting verb (e.g. {@code "cast"}); {@code ""} if
 *                  the realm has no such line
 * @param spellNoun the {@code spell-noun:} value, what a casting is called (e.g. {@code "spell"});
 *                  {@code ""} if the realm has no such line
 * @param bookNoun  the {@code book-noun:} value, the noun for the realm's spellbooks, free text
 *                  (e.g. {@code "magic book"}); {@code ""} if the realm has no such line
 * @param line      the 1-based source line of this record's {@code name:} directive, which the
 *                  assembler names in its error messages
 * @author Rowan Crowther
 */
public record RealmParseRecord(String name,
                               String stat,
                               String verb,
                               String spellNoun,
                               String bookNoun,
                               int line) {
}
