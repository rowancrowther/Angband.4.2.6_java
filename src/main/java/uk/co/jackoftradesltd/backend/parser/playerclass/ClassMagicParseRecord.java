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
 * The raw capture of a class's {@code magic:} line together with all the {@code book:} blocks that
 * follow it — the caster half of a class definition. {@link ClassMagicAssembler} turns this into a
 * {@link uk.co.jackoftradesltd.middle.magic.ClassMagic}; a non-caster class produces no such record
 * (its {@link PlayerClassParseRecord#magic()} is {@code null}).
 *
 * <p>Format: {@code magic:firstSpell:spellWeight:numBooks} followed by one or more {@code book:} blocks.
 *
 * <p><b>A repeated {@code magic:} block.</b> C refuses a second {@code magic:} line in one class
 * ({@code PARSE_ERROR_REPEATED_DIRECTIVE} in {@code parse_class_magic()}, {@code init.c}).
 * {@code PlayerClassGrammar.g4} does not stop the parse there: it hands the second block on as a
 * record whose {@code firstSpell}, {@code spellWeight} and {@code numBooks} are all {@code null},
 * with that block's own {@code books} and {@code line}, and {@link ClassMagicAssembler} refuses it.
 * All-{@code null} scalars therefore mean "repeated block", not "missing value"; the grammar never
 * produces a record with only some of them {@code null}.
 *
 * <p>Record ClassMagicParseRecord coded before 261105, commented in full on 261220, updated on
 * 261105 for the removal of the soft-error path.
 *
 * @param firstSpell  the character level of the class's first spell, as raw text, or {@code null}
 *                    (with the other two scalars) for a repeated {@code magic:} block
 * @param spellWeight the per-book weight that burdens spellcasting, as raw text, or {@code null}
 *                    for a repeated block
 * @param numBooks    the declared number of books the class uses, as raw text, or {@code null}
 *                    for a repeated block
 * @param books       the parsed spellbook blocks, in file order
 * @param line        the 1-based source line, quoted in the {@code DataFileParseException} the
 *                    assembler throws if it refuses the record
 * @author Rowan Crowther
 */
public record ClassMagicParseRecord(String firstSpell,
                                    String spellWeight,
                                    String numBooks,
                                    List<ClassSpellBookParseRecord> books,
                                    int line) {
}
