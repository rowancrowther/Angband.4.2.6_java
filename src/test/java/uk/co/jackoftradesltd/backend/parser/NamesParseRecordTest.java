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

package uk.co.jackoftradesltd.backend.parser;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.names.NamesGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.names.NamesLexer;
import uk.co.jackoftradesltd.backend.parser.names.NamesAssembler;
import uk.co.jackoftradesltd.backend.parser.names.NamesParseRecord;
import uk.co.jackoftradesltd.middle.game.Name;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what the {@code NamesGrammar} puts into each {@link NamesParseRecord}, before the assembler
 * touches it. C's counterpart is {@code struct names_parse} in {@code init.c}: a running section
 * number, a count of words per section and a list of words per section, filled by
 * {@code parse_names_section} and {@code parse_names_word}.
 *
 * <p>The expected values come from C. {@code parse_names_section} stores the section as read and
 * range-checks it, {@code parse_names_word} counts every word and keeps its whole text through
 * {@code parser_getstr}, and the running section starts at 0, so a word ahead of any section is
 * filed in a slot nothing reads. The grammar drives the lexer directly here, with no reader and
 * no assembler, so the record is seen as the grammar built it.
 *
 * <p>Test class NamesParseRecordTest coded on 261219.
 *
 * @author Rowan Crowther
 */
class NamesParseRecordTest {

    /**
     * Runs the grammar's {@code file} rule over {@code text} and returns the records it built.
     */
    private static List<NamesParseRecord> records(String text) {
        NamesLexer lexer = new NamesLexer(CharStreams.fromString(text));
        NamesGrammar parser = new NamesGrammar(new CommonTokenStream(lexer));

        return parser.file().records;
    }

    /**
     * One section with two words: the section text, the words in file order and the line of the
     * {@code section:} directive.
     */
    @Test
    void oneSectionGivesOneRecordWithSectionWordsAndLine() {
        List<NamesParseRecord> records = records("section:1\nword:ab\nword:cd\n");

        assertEquals(1, records.size());
        assertEquals("1", records.getFirst().section());
        assertEquals(List.of("ab", "cd"), records.getFirst().word());
        assertEquals(1, records.getFirst().line());
    }

    /**
     * C's {@code nnames} for the section is the number of {@code word:} lines, duplicates included;
     * here that is the size of the list.
     */
    @Test
    void wordListSizeIsCsCountOfWordsIncludingDuplicates() {
        NamesParseRecord record = records("section:2\nword:x\nword:y\nword:x\n").getFirst();

        assertEquals(3, record.word().size());
        assertEquals(List.of("x", "y", "x"), record.word());
    }

    /**
     * C's list for a section is prepended to, so it comes out reversed. The record is the grammar's
     * own list, appended to, so it is in file order; the assembler's Javadoc records why nothing
     * can tell the two apart.
     */
    @Test
    void wordsAreInFileOrderWhereCsListIsReversed() {
        NamesParseRecord record = records("section:1\nword:first\nword:middle\nword:last\n").getFirst();

        assertEquals("first", record.word().getFirst());
        assertEquals("last", record.word().getLast());
    }

    /**
     * {@code parser_getstr} on the last field gives everything after {@code word:}, so spaces at
     * either end, colons and hashes stay in the word.
     */
    @Test
    void wordKeepsTheWholeTextAfterTheDirective() {
        NamesParseRecord record = records("section:1\nword: a:b #c \n").getFirst();

        assertEquals(List.of(" a:b #c "), record.word());
    }

    /**
     * The record keeps the section as text. C reads it with {@code strtoul} in {@code parse_names_section};
     * here the assembler does, so {@code 02} and {@code -1} arrive unread.
     */
    @Test
    void sectionIsKeptAsTextUnread() {
        List<NamesParseRecord> records = records("section:02\nword:a\nsection:-1\nword:b\n");

        assertEquals("02", records.get(0).section());
        assertEquals("-1", records.get(1).section());
    }

    /**
     * The line is that of the {@code section:} directive: comments and blank lines before it count,
     * and the {@code word:} lines after it do not move it.
     */
    @Test
    void lineIsTheSectionDirectiveLineNotTheWordLines() {
        List<NamesParseRecord> records = records("# comment\n\nsection:1\nword:a\nword:b\nsection:2\n");

        assertEquals(3, records.get(0).line());
        assertEquals(6, records.get(1).line());
    }

    /**
     * A section with no {@code word:} lines is a record with an empty list, not a null: C's count for
     * it is 0 and its list is just the terminator.
     */
    @Test
    void sectionWithNoWordsHasAnEmptyList() {
        NamesParseRecord record = records("section:1\n").getFirst();

        assertNotNull(record.word());
        assertTrue(record.word().isEmpty());
    }

    /**
     * Words are filed under the {@code section:} line before them: the words of one block never
     * land in its neighbour.
     */
    @Test
    void wordsBelongToTheSectionLineAboveThem() {
        List<NamesParseRecord> records = records("section:1\nword:a\nsection:2\nword:b\nword:c\n");

        assertEquals(List.of("a"), records.get(0).word());
        assertEquals(List.of("b", "c"), records.get(1).word());
    }

    /**
     * Where C keeps one list for a repeated {@code section:1}, the grammar gives one record per
     * {@code section:} line (accepted deviation; {@code MiscRegistry.setNames} joins them).
     */
    @Test
    void aRepeatedSectionIsTwoRecordsWhereCKeepsOneList() {
        List<NamesParseRecord> records = records("section:1\nword:a\nsection:2\nword:b\nsection:1\nword:c\n");

        assertEquals(3, records.size());
        assertEquals("1", records.get(0).section());
        assertEquals("1", records.get(2).section());
        assertEquals(List.of("c"), records.get(2).word());
    }

    /**
     * C's running section starts at 0, so a {@code word:} ahead of the first {@code section:} goes
     * to slot 0, which nothing reads. The grammar takes it and makes no record for it.
     */
    @Test
    void aWordBeforeAnySectionMakesNoRecord() {
        List<NamesParseRecord> records = records("word:lost\nsection:1\nword:kept\n");

        assertEquals(1, records.size());
        assertEquals(List.of("kept"), records.getFirst().word());
    }

    /**
     * A file with no {@code section:} line gives no records at all.
     */
    @Test
    void noSectionLineMeansNoRecords() {
        assertTrue(records("# nothing here\n").isEmpty());
    }

    /**
     * The record is only shallowly immutable: {@code word()} hands back the grammar's own mutable
     * list, the same instance each time, so a change through it shows in the record.
     */
    @Test
    void wordListIsTheGrammarsOwnMutableList() {
        NamesParseRecord record = records("section:1\nword:a\n").getFirst();

        assertSame(record.word(), record.word());
        record.word().add("b");
        assertEquals(List.of("a", "b"), record.word());
    }

    /**
     * The assembler copies the list before building the {@link Name}, so a change made to the
     * record afterwards does not reach it.
     */
    @Test
    void assemblerCopyShieldsTheNameFromALaterChangeToTheRecord() {
        List<NamesParseRecord> records = records("section:1\nword:a\n");
        List<Name> names = new NamesAssembler().assemble(records, "names.txt");

        records.getFirst().word().add("late");

        assertEquals(List.of("a"), names.getFirst().getWord());
    }
}
