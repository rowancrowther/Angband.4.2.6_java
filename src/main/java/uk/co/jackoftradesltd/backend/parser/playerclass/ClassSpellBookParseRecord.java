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

package uk.co.jackoftradesltd.backend.parser.playerclass;

import java.util.List;

/**
 * The raw capture of one spellbook definition from {@code class.txt} — the {@code book:} line plus
 * its optional {@code book-graphics:}/{@code book-properties:} lines and the {@code spell:} blocks
 * that belong to it. {@link ClassSpellBookAssembler} turns this into a
 * {@link uk.co.jackoftradesltd.middle.magic.MagicBook} and, mirroring C's {@code write_book_kind},
 * synthesizes the backing {@link uk.co.jackoftradesltd.middle.objects.ObjectKind}.
 *
 * <p><b>Empty strings, never null:</b> the {@code book-graphics:} and {@code book-properties:} lines
 * are optional (a book re-referenced by a later class omits them), so the grammar seeds
 * {@link #glyph}, {@link #colour}, {@link #cost}, {@link #commonness}, {@link #min} and {@link #max}
 * to {@code ""} when the line is absent. C has no such convention: when a line is missing its
 * callback never runs and the kind keeps the defaults {@code write_book_kind} gave it. The assembler
 * relies on "empty string means absent" in two ways: its own {@code isEmpty()} guards for
 * {@link #glyph} and {@link #colour}, and the empty-text check inside {@code ParseUtils.parseIntString}
 * (which answers 0) for {@link #cost}, {@link #commonness}, {@link #min} and {@link #max}. A
 * {@code null} in any of the six would NPE it.
 *
 * <p>Format: {@code book:oBase:locFrom:name:noOfSpells:realm}, then optionally
 * {@code book-graphics:glyph:colour} and {@code book-properties:cost:commonness:min to max}.
 *
 * <p>C cross-reference: {@code init.c}, functions {@code parse_class_book} (the {@code book:} line,
 * registered as {@code "book sym tval sym quality sym name uint spells str realm"}),
 * {@code parse_class_book_graphics} ({@code "book-graphics char glyph sym color"}) and
 * {@code parse_class_book_properties} ({@code "book-properties int cost int common str minmax"}).
 * C's {@code minmax} text is split by {@code grab_int_range} on {@code "to"}; this record keeps the
 * two numbers as separate text fields, in file order, with no comparison between them. The two
 * optional lines may follow the {@code book:} line in either order, because each C callback acts on
 * the latest book.
 *
 * <p>Record ClassSpellBookParseRecord coded before 261105, commented in full on 261220, updated on
 * 261105 for the removal of the soft-error path, and on 261220 for the empty-string mechanism and
 * the quality wording.
 *
 * @param oBase      the book's object-base name, e.g. {@code "magic book"} (resolved to a {@code TValue})
 * @param locFrom    the book's quality, which C reads as a free {@code sym}: the data file writes
 *                   {@code "town"} or {@code "dungeon"}, the record keeps whatever text is there, and
 *                   only the exact text {@code "dungeon"} makes a dungeon book (anything else is town)
 * @param name       the book's display name, e.g. {@code "[First Spells]"}
 * @param noOfSpells the declared spell count, as raw text
 * @param realm      the magic realm name, e.g. {@code "arcane"} (resolved against the realm registry)
 * @param glyph      the display glyph from {@code book-graphics:}, or {@code ""} if absent
 * @param colour     the display colour from {@code book-graphics:}, or {@code ""} if absent
 * @param cost       the base cost from {@code book-properties:}, or {@code ""} if absent
 * @param commonness the drop commonness from {@code book-properties:}, or {@code ""} if absent
 * @param min        the minimum depth from {@code book-properties:}, or {@code ""} if absent
 * @param max        the maximum depth from {@code book-properties:}, or {@code ""} if absent
 * @param spells     the parsed spell blocks contained in this book, in file order
 * @param line       the 1-based source line, quoted in the {@code DataFileParseException} the
 *                   assembler throws if it refuses the record
 * @author Rowan Crowther
 */
public record ClassSpellBookParseRecord(String oBase,
                                        String locFrom,
                                        String name,
                                        String noOfSpells,
                                        String realm,
                                        String glyph,
                                        String colour,
                                        String cost,
                                        String commonness,
                                        String min,
                                        String max,
                                        List<ClassSpellParseRecord> spells,
                                        int line) {
}
