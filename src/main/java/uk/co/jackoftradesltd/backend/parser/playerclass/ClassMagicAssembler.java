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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.magic.ClassMagic;
import uk.co.jackoftradesltd.middle.magic.MagicBook;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a class's raw {@link ClassMagicParseRecord} into a domain {@link ClassMagic} — the caster
 * profile. It parses the three {@code magic:} scalars (first-spell level, spell weight, book count)
 * and delegates the book list to {@link ClassSpellBookAssembler}, which does the heavier
 * cross-file resolution.
 *
 * <p>Although the {@link Assembler} contract is list-shaped, a class has at most one {@code magic:}
 * record; {@link PlayerClassAssembler} wraps the single record in a list and unwraps the single
 * result. This class is the port of {@code parse_class_magic()} in {@code init.c}, together with
 * the one check of {@code parse_class_book()} that reads what the {@code magic:} line declared:
 * C remembers the declared book count in {@code class_max_books} and returns
 * {@code PARSE_ERROR_TOO_MANY_ENTRIES} for a {@code book:} line once that many have been read.
 *
 * <p>A malformed scalar or a surplus book is fatal, as it is in C, where the matching
 * {@code PARSE_ERROR_*} stops the parse: the problem is logged and a
 * {@link DataFileParseException} naming the line and file is thrown. The books are built by
 * {@link ClassSpellBookAssembler}, which throws in the same way for a book it cannot build, so no
 * book is skipped and the declared limit is checked against every book in the record.
 *
 * <p>Differences from C, none of which a shipped {@code class.txt} reaches:
 * <ul>
 *   <li>A figure outside the range of an {@code int} is clamped, where C wraps it into its 32-bit
 *       field (see {@code docs/Accepted_Deviations.md}).</li>
 *   <li>The declared book count is checked after the books have been assembled, where C checks it
 *       at each {@code book:} line. Both end the load; only the message differs, and only when a
 *       surplus book is itself bad.</li>
 *   <li>The declared count is not stored on the result, which holds the number of books actually
 *       read (see {@link ClassMagic}). C keeps it only as the parser's limit.</li>
 *   <li>Outside this class, {@code PlayerClassGrammar.g4} hands a second {@code magic:} block of
 *       one class on as a record with all three scalars null, which this class refuses (C:
 *       {@code PARSE_ERROR_REPEATED_DIRECTIVE}). C tests whether the first block allocated any
 *       books, so a second {@code magic:} after a first that declared 0 books loads in C and
 *       replaces it; the grammar refuses it here. No shipped {@code class.txt} declares 0 books.</li>
 * </ul>
 *
 * <p>Class ClassMagicAssembler coded before 260915, commented in full on 261028, updated on 261105
 * for the removal of the soft-error path and on 261123 for the repeated {@code magic:} block.
 *
 * @author Rowan Crowther
 */
public class ClassMagicAssembler implements Assembler<ClassMagicParseRecord, List<ClassMagic>> {
    /**
     * Receives the fatal message for each rejected {@code magic:} record before the
     * {@link DataFileParseException} carrying the same text is thrown.
     *
     * <p>Field logger coded before 260915, commented in full on 261028.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles the (at most one) parsed {@code magic:} record into a {@link ClassMagic}, reading
     * its three scalars and building its books via {@link ClassSpellBookAssembler}.
     *
     * <p><b>The scalars</b> are C's three {@code uint} fields, read in the order the line gives
     * them: first-spell level, spell weight, then book count. {@code parser.c} reads each with
     * {@code strtoul} in base 0 and refuses it as {@code PARSE_ERROR_NOT_NUMBER} when the text
     * starts with {@code -} (so {@code -0} is refused too) or has no digit. Here a leading
     * {@code -} is refused first, using {@link ParseUtils#minusFound(String)}, and the rest is read
     * by {@link ParseUtils#parseIntString(String, String, int, String, String)}, which is the
     * base-0 reading: {@code 010} is 8, {@code 08} is 0 and {@code 0x10} is 16. The scalars reach
     * this class as the imported {@code EFFECT_INTEGER} token: an optional {@code -} or {@code +},
     * an optional {@code 0x}, one or more hex-digit characters, then any trailing text up to the
     * next colon or the end of the line. So {@code +5}, {@code 0x10}, {@code 010} and {@code abc}
     * all arrive from a data file; only leading whitespace cannot. A figure past
     * {@code Integer.MAX_VALUE} is clamped to it.
     *
     * <p>A record is refused with a {@link DataFileParseException} when:
     * <ul>
     *   <li>all three scalars are {@code null}, which is how {@code PlayerClassGrammar.g4} hands on
     *       a second {@code magic:} block of one class (C: {@code PARSE_ERROR_REPEATED_DIRECTIVE},
     *       raised in {@code parse_class_magic()} when the class's book array is already
     *       allocated). This is the first test, before any scalar is read;</li>
     *   <li>the first-spell level, the spell weight or the book count starts with {@code -};</li>
     *   <li>any of the three has no digit; or</li>
     *   <li>the record holds more {@code book:} blocks than the book count declares (C:
     *       {@code PARSE_ERROR_TOO_MANY_ENTRIES}). A count of 0 therefore refuses every book,
     *       which matches C, where a zero-length allocation leaves the book array {@code NULL} and
     *       the first {@code book:} line fails the same test.</li>
     * </ul>
     * Fewer books than declared is accepted, as in C, where the count only sizes the array. The
     * repeated-block test comes first. The three scalars are then taken one field at a time, in
     * the order of the line (first spell, spell weight, book count), and for each field the
     * leading-{@code -} test comes before the no-digit test, as C tests the fields in line order.
     * So a first spell with no digit is reported even when the spell weight starts with
     * {@code -}. The surplus-book test comes last. A fault in an earlier record stops the load
     * before a later record is read.
     *
     * <p>The books are assembled after the three scalars have passed and before the book count is
     * tested, so a surplus book that is itself bad reports {@link ClassSpellBookAssembler}'s message
     * and not the count message (see the class Javadoc). The result is built from the scalars as
     * read and the books actually assembled; C's {@code spell_first} and {@code spell_weight} are
     * {@code int} fields, and the declared count is not kept (see {@link ClassMagic}).
     *
     * <p>Function assemble coded before 260915, commented in full on 261220 (after 261028), updated on
     * 261105 for the removal of the soft-error path.
     *
     * @param records  the raw magic record(s) for one class, normally exactly one
     * @param filename the class file being read, for the error message
     * @return one {@link ClassMagic} per record, in order, holding every book of that record
     * @throws DataFileParseException if a scalar is negative or not a number, the record has more
     *                                books than it declares, or {@link ClassSpellBookAssembler}
     *                                refuses a book
     */
    @Override
    public List<ClassMagic> assemble(@NotNull List<ClassMagicParseRecord> records,
                                    String filename) {
        List<ClassMagic> results = new ArrayList<>();
        
        for (ClassMagicParseRecord record : records) {
            int line = record.line();
            // The grammar hands on a second magic: block of one class as a record with all three
            // scalars null. This test must stay first: minusFound(null) below would throw a
            // NullPointerException instead of the repeated-block message.
            if (record.firstSpell() == null && record.spellWeight() == null && record.numBooks() == null) {
                String msg = "Class magic starting at line: " + line + " of file: " + filename + " has " +
                        "illegal multiple defined 'magic' blocks";
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            // For each scalar the minus test is made on the raw text, before parseIntString: C
            // refuses any uint field whose first character is '-', so "-0" is refused although its
            // value is 0, and the parsed number could not tell it from "0".
            if (ParseUtils.minusFound(record.firstSpell())) {
                String msg = "Class magic starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal negative first spell value: " + record.firstSpell();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            int firstSpell = ParseUtils.parseIntString("Class magic", record.firstSpell(), line, filename, "first spell");

            if (ParseUtils.minusFound(record.spellWeight())) {
                String msg = "Class magic starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal negative spell weight value: " + record.spellWeight();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            int spellWeight = ParseUtils.parseIntString("Class magic", record.spellWeight(), line, filename, "spell weight");

            if (ParseUtils.minusFound(record.numBooks())) {
                String msg = "Class magic starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal negative number of books value: " + record.numBooks();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            int numBooks = ParseUtils.parseIntString("Class magic", record.numBooks(), line, filename, "number of books");
            
            // The books are assembled before the count is tested on purpose: C quits at the first
            // bad book: line, so a bad book must report its own fault and win over the count
            // message. Swapping these two steps changes which message a surplus bad book gives.
            List<MagicBook> magicBooks = new ClassSpellBookAssembler().assemble(record.books(), filename);
            
            if (record.books().size() > numBooks) {
                String msg = "Class magic starting at line: " + line + " of file: " + filename + " has " +
                        "one or more illegal book entries in the game datafile";
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }

            results.add(new ClassMagic(firstSpell, spellWeight, magicBooks));
        }

        return results;
    }
}
