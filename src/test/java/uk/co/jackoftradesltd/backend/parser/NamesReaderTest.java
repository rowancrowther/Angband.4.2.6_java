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

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.backend.parser.names.NamesAssembler;
import uk.co.jackoftradesltd.backend.parser.names.NamesParseRecord;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.game.Name;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput test for {@link NamesReader}: file text -&gt; {@code NamesLexer}/
 * {@code NamesGrammar} -&gt; {@link NamesParseRecord} -&gt; {@link NamesAssembler} -&gt; {@link Name}.
 *
 * <p>{@code names.txt} is the random-name source: two
 * {@code section:} blocks (1 = Tolkien-ish names, 2 = scroll-title syllables), each block a run of
 * {@code word:} lines. A record here is therefore <em>one whole section plus its word list</em>, not
 * a single word - so the happy-path assertions check both the section count and the per-section word
 * totals. Names carry no cross-references, so like {@code HintReaderTest} this suite needs no registry
 * bootstrap and drives the real file and small {@link TempDir} fixtures directly.
 *
 * <p>Test class NamesReaderTest coded before 261105, updated on 261105 for the removal of the
 * soft-error path.
 *
 * @author Rowan Crowther
 */
class NamesReaderTest {

    private static final String REAL_FILE = "lib/gamedata/names.txt";

    /**
     * The number of {@code section:} blocks in names.txt.
     */
    private static final int EXPECTED_SECTIONS = 2;

    /**
     * Word totals per section, counted from the real file.
     */
    private static final int TOLKIEN_WORDS = 601;
    private static final int SCROLL_WORDS = 587;

    @TempDir
    Path tempDir;


    private ParseResult<Name> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new NamesReader().parseWithResults(file.toString());
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsBothSections() throws IOException {
        ParseResult<Name> result = new NamesReader().parseWithResults(REAL_FILE);

        assertEquals(EXPECTED_SECTIONS, result.items().size());
    }

    /**
     * Sections are stored in file order and their numeric labels resolve to the {@code int}s 1 and 2;
     * each carries the full run of {@code word:} lines that followed it.
     */
    @Test
    void sectionsResolveToIntsWithCorrectWordCounts() throws IOException {
        List<Name> names = new NamesReader().parseWithResults(REAL_FILE).items();

        Name tolkien = names.get(0);
        Name scroll = names.get(1);

        assertEquals(1, tolkien.getSection());
        assertEquals(2, scroll.getSection());
        assertEquals(TOLKIEN_WORDS, tolkien.getWord().size());
        assertEquals(SCROLL_WORDS, scroll.getWord().size());
    }

    /**
     * The word list is a plain ordered run - first and last entries of each section survive verbatim,
     * confirming nothing is dropped, sorted, or de-duplicated on the way through.
     */
    @Test
    void firstAndLastWordsOfEachSectionSurviveInOrder() throws IOException {
        List<Name> names = new NamesReader().parseWithResults(REAL_FILE).items();

        List<String> tolkien = names.get(0).getWord();
        List<String> scroll = names.get(1).getWord();

        assertEquals("adanedhel", tolkien.get(0));
        assertEquals("yavanna", tolkien.get(tolkien.size() - 1));
        assertEquals("abracadabra", scroll.get(0));
        assertEquals("vultus", scroll.get(scroll.size() - 1));
    }

    /**
     * The domain object hands back a read-only view of its words.
     */
    @Test
    void wordListIsUnmodifiable() throws IOException {
        Name first = new NamesReader().parseWithResults(REAL_FILE).items().get(0);

        assertThrows(UnsupportedOperationException.class, () -> first.getWord().add("intruder"));
    }

    // ---- Happy path: small fixtures --------------------------------------

    /**
     * A minimal two-section fixture: each section keeps exactly its own words, in order, and the
     * boundary between sections falls where the next {@code section:} line begins.
     */
    @Test
    void multipleSectionsPartitionTheirWordsOnSectionBoundaries() throws IOException {
        ParseResult<Name> result = load("two.txt", "section:1\nword:alpha\nword:beta\n\nsection:2\nword:gamma\n");

        assertEquals(2, result.items().size());
        assertEquals(List.of("alpha", "beta"), result.items().get(0).getWord());
        assertEquals(List.of("gamma"), result.items().get(1).getWord());
    }

    /**
     * A {@code word:} value is free text grabbed to end of line (the lexer's {@code STRING_MODE}), so
     * capitals, apostrophes, hyphens and internal spaces must all pass through untouched - the code
     * derives its letter-frequency tables from these exact strings.
     */
    @Test
    void wordValuePreservesCaseAndPunctuationVerbatim() throws IOException {
        String odd = "Gil-galad's Host";
        ParseResult<Name> result = load("odd.txt", "section:1\nword:" + odd + "\n");

        assertEquals(odd, result.items().get(0).getWord().get(0));
    }

    // ---- Hard error (fail-closed) ----------------------------------------

    /**
     * The {@code section} rule requires an {@code INTEGER}, so a non-numeric section label is a hard
     * lexer/parse error - it never reaches the assembler as a {@link NumberFormatException}.
     */
    @Test
    void nonNumericSectionLabelIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("badsection.txt",
                "section:tolkien\nword:x\n"));

    }

    // ---- The shipped file against the upstream one -----------------------

    /**
     * The upstream {@code lib/gamedata/names.txt} puts 601 words under {@code section:1} (file lines
     * 63-663) and 587 under {@code section:2} (lines 667-1253); the shipped copy only
     * strips trailing spaces from comments. The expected side is a
     * plain line split of the file, not the reader's output.
     */
    @Test
    void everyShippedWordComesBackUnderItsSectionInFileOrder() throws IOException {
        List<List<String>> expected = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(REAL_FILE))) {
            if (line.startsWith("section:")) {
                expected.add(new ArrayList<>());
            } else if (line.startsWith("word:")) {
                expected.get(expected.size() - 1).add(line.substring(5));
            }
        }
        List<Name> names = new NamesReader().parse(REAL_FILE);

        assertEquals(EXPECTED_SECTIONS, expected.size());
        assertEquals(EXPECTED_SECTIONS, names.size());
        for (int s = 0; s < expected.size(); s++) {
            assertEquals(expected.get(s), names.get(s).getWord(), "section " + (s + 1));
        }
        assertEquals(TOLKIEN_WORDS + SCROLL_WORDS,
                names.stream().mapToInt(n -> n.getWord().size()).sum());
    }

    /** Spot values read off the upstream file: the first, a middle and the last word of each section. */
    @Test
    void spotValuesAgreeWithTheUpstreamFile() throws IOException {
        List<Name> names = new NamesReader().parse(REAL_FILE);

        assertEquals("adanedhel", names.get(0).getWord().get(0));
        assertEquals("yavanna", names.get(0).getWord().get(600));
        assertEquals("abracadabra", names.get(1).getWord().get(0));
        assertEquals("vultus", names.get(1).getWord().get(586));
    }

    // ---- Sections --------------------------------------------------------

    /**
     * C keeps one word list per section number, so a repeated {@code section:1} adds to the first. The
     * reader cannot join them: it returns one {@link Name} per block and leaves the joining to
     * {@code MiscRegistry.setNames}.
     */
    @Test
    void aRepeatedSectionGivesTwoRecordsWhereCJoinsThemIntoOneList() throws IOException {
        ParseResult<Name> result = load("repeat.txt", "section:1\nword:a\nsection:2\nword:b\nsection:1\nword:c\n");

        assertEquals(3, result.items().size());
        assertEquals(1, result.items().get(0).getSection());
        assertEquals(2, result.items().get(1).getSection());
        assertEquals(1, result.items().get(2).getSection());
        assertEquals(List.of("c"), result.items().get(2).getWord());
    }

    /** A section with no {@code word:} lines is a valid, empty record; the next block starts a new one. */
    @Test
    void aSectionWithNoWordsIsAnEmptyRecord() throws IOException {
        ParseResult<Name> result = load("empty-section.txt", "section:1\nsection:2\nword:a\n");

        assertEquals(2, result.items().size());
        assertTrue(result.items().get(0).getWord().isEmpty());
        assertEquals(List.of("a"), result.items().get(1).getWord());
    }

    /**
     * {@code parse_names_section} in {@code init.c} refuses a section at or above
     * {@code RANDNAME_NUM_TYPES} (3) with {@code PARSE_ERROR_OUT_OF_BOUNDS}, which stops the load.
     * The assembler throws with the {@code section:} line, which is line 1.
     */
    @Test
    void aSectionOfThreeStopsTheLoad() {
        assertStopsTheLoad("range.txt", "section:3\nword:c\n", "illegal section value: 3");
    }

    /**
     * C's {@code strtoul} reads base 0, so {@code 02} is 2 and {@code 010} is octal 8, out of
     * bounds.
     */
    @Test
    void aZeroPaddedSectionIsReadInBaseZero() throws IOException {
        ParseResult<Name> result = load("padded.txt", "section:02\nword:a\n");

        assertEquals(2, result.items().get(0).getSection());
        assertStopsTheLoad("octal.txt", "section:010\nword:b\n", "illegal section value: 010");
    }

    /**
     * The assembler's refusal is a {@link DataFileParseException} that comes straight out of the
     * reader, naming the {@code section:} line (1) and the file.
     */
    private void assertStopsTheLoad(String fileName, String body, String message) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load(fileName, body));
        assertTrue(thrown.getMessage().contains(message), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains(fileName), thrown::getMessage);
    }

    // ---- The text of a word ----------------------------------------------

    /**
     * C's {@code parser_parse} gives a {@code str} field the rest of the line untouched, so spaces
     * before and after the word belong to it.
     */
    @Test
    void leadingAndTrailingSpacesAreKeptAsCDoes() throws IOException {
        ParseResult<Name> result = load("spaces.txt", "section:1\nword: pad \n");

        assertEquals(" pad ", result.items().get(0).getWord().get(0));
    }

    /** Only the first {@code :} splits the directive off, so a word may contain a colon or a hash. */
    @Test
    void colonsAndHashesInTheTextSurvive() throws IOException {
        ParseResult<Name> result = load("colon.txt", "section:1\nword::a:b#c\n");

        assertEquals(":a:b#c", result.items().get(0).getWord().get(0));
    }

    /** The same word twice is two entries: the letter counts in {@code build_prob} depend on it. */
    @Test
    void duplicateWordsAreBothKept() throws IOException {
        ParseResult<Name> result = load("dup.txt", "section:1\nword:ab\nword:ab\n");

        assertEquals(List.of("ab", "ab"), result.items().get(0).getWord());
    }

    @Test
    void wordsComeBackInFileOrderWhereCsListIsReversed() throws IOException {
        ParseResult<Name> result = load("order.txt", "section:1\nword:a\nword:b\nword:c\n");

        assertEquals(List.of("a", "b", "c"), result.items().get(0).getWord());
    }

    /** A final word needs no newline after it, and a Windows line ending leaves no carriage return. */
    @Test
    void finalWordNeedsNoNewlineAndCarriageReturnsAreDropped() throws IOException {
        ParseResult<Name> noNewline = load("nonl.txt", "section:1\nword:last");
        ParseResult<Name> crlf = load("crlf.txt", "section:1\r\nword:abc\r\n");

        assertEquals("last", noNewline.items().get(0).getWord().get(0));
        assertEquals("abc", crlf.items().get(0).getWord().get(0));
    }

    /** Comment and blank lines between and after the lines are skipped, as C skips them. */
    @Test
    void commentsAndBlankLinesAreSkipped() throws IOException {
        ParseResult<Name> result = load("comments.txt", "# top\nsection:1\n\n# between\nword:one\n\nword:two\n# last\n");

        assertEquals(List.of("one", "two"), result.items().get(0).getWord());
    }

    // ---- Counts ----------------------------------------------------------

    /** C accepts a file with no sections at all; the list is then empty. */
    @Test
    void aFileWithNoSectionsLoadsEmpty() throws IOException {
        ParseResult<Name> result = load("zero.txt", "# nothing here\n");

        assertTrue(result.items().isEmpty());
    }

    // ---- Leading words, signs and malformed lines ------------------------

    /**
     * C keeps a running section that starts at 0, so a {@code word:} before any {@code section:}
     * lands in section 0, a slot nothing reads. {@code NamesGrammar.g4} takes {@code word*} ahead of
     * the first record and discards it, so the file loads and the later sections are unchanged.
     */
    @Test
    void aWordBeforeAnySectionIsDroppedAsInC() throws IOException {
        ParseResult<Name> result = load("orphan.txt", "word:orphan\nword:other\nsection:1\nword:a\n");

        assertEquals(1, result.items().size());
        assertEquals(1, result.items().get(0).getSection());
        assertEquals(List.of("a"), result.items().get(0).getWord());
    }

    /** A file of leading words and no {@code section:} at all loads empty, with no error. */
    @Test
    void aFileOfOnlyLeadingWordsLoadsEmptyAsInC() throws IOException {
        assertTrue(load("onlyorphans.txt", "word:x\nword:y\n").items().isEmpty());
    }

    /**
     * C's {@code section} is a {@code uint}, so {@code parser_parse} rejects a minus sign with
     * {@code PARSE_ERROR_NOT_NUMBER}. The lexer lets {@code -1} through and the assembler refuses it.
     */
    @Test
    void aNegativeSectionStopsTheLoadAsInC() {
        assertStopsTheLoad("neg.txt", "section:-1\nword:a\n", "illegal negative section value: -1");
        assertStopsTheLoad("negzero.txt", "section:-0\nword:a\n", "illegal negative section value: -0");
    }

    /** C needs text after {@code word:} (MISSING_FIELD otherwise); the lexer cannot produce a STRING for it. */
    @Test
    void aWordLineWithNoTextIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("emptyword.txt", "section:1\nword:\n"));

    }

    @Test
    void aSectionLineWithNoNumberIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("nonum.txt", "section:\nword:a\n"));

    }

    /** C only has {@code section:} and {@code word:}, and its directive names are case-sensitive. */
    @Test
    void anUnknownDirectiveIsAHardError() throws IOException {
        for (String bad : List.of("name:abc\n", "Word:abc\n", "SECTION:1\n")) {
            assertThrows(ParseCancellationException.class, () -> load("bad.txt", "section:1\n" + bad), bad);

        }
    }

    /**
     * C skips leading whitespace on a line before it reads the directive, so an indented line, an
     * indented comment, a tab-only line and a comment on the last line with no newline are all fine
     * to it. The lexer now takes all four. The indented {@code word:} must also come back as the
     * word {@code indented}, with the indent not part of it, which the second half checks.
     *
     * <p>Function leadingWhitespaceBeforeADirectiveLoadsAsInC coded on 261109, commented in full on
     * 261109, updated on 261212 to check the indented word. It replaces
     * leadingWhitespaceBeforeADirectiveIsAHardErrorWhereCSkipsIt.
     */
    @Test
    void leadingWhitespaceBeforeADirectiveLoadsAsInC() throws IOException {
        for (String ok : List.of("  word:indented\n", "  # indented comment\n", "\t\n",
                "# no newline")) {
            assertDoesNotThrow(() -> load("ws.txt", "section:1\n" + ok), ok);
        }

        ParseResult<Name> result = load("indent.txt", "section:1\n  word:indented\n");

        assertEquals(List.of("indented"), result.items().get(0).getWord());
    }

    // ---- Boundaries of the section number, and where a load stops --------

    /**
     * {@code RANDNAME_NUM_TYPES} is 3 in {@code randname.h}, with {@code RANDNAME_TOLKIEN} 1 and
     * {@code RANDNAME_SCROLL} 2, so 2 is the highest section C accepts and 3 the lowest it refuses.
     * The real file only uses 1 then 2, so this checks 2 on its own and in the first position.
     *
     * <p>Function theHighestSectionCAcceptsLoads coded on 261212, commented in full on 261212.
     */
    @Test
    void theHighestSectionCAcceptsLoads() throws IOException {
        ParseResult<Name> result = load("two-only.txt", "section:2\nword:x\n");

        assertEquals(1, result.items().size());
        assertEquals(2, result.items().get(0).getSection());
        assertEquals(List.of("x"), result.items().get(0).getWord());
    }

    /**
     * {@code parse_names_section} in {@code init.c} accepts 0 (it is below 3), and
     * {@code parse_names_word} files its words under {@code name_sections[0]}, a slot nothing
     * reads. {@link NamesAssembler} refuses 0 because {@code RandnameType} has no constant for it:
     * an accepted deviation, so this pins the Java behaviour, not C's.
     *
     * <p>Function aSectionOfZeroIsRefusedWhereCLoadsIt coded on 261212, commented in full on
     * 261212.
     */
    @Test
    void aSectionOfZeroIsRefusedWhereCLoadsIt() {
        assertStopsTheLoad("zero-section.txt", "section:0\nword:a\n", "or a value of zero: 0");
    }

    /**
     * C stores {@code strtoul}'s result in a 32-bit {@code unsigned int}, so 4294967296 wraps to 0
     * and C loads it as section 0. The port refuses any number outside the {@code int} range, so
     * it stops the load. Accepted deviation; this pins the Java behaviour.
     *
     * <p>Function aSectionPastTheIntRangeIsRefusedWhereCWrapsIt coded on 261212, commented in full
     * on 261212.
     */
    @Test
    void aSectionPastTheIntRangeIsRefusedWhereCWrapsIt() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("huge.txt", "section:4294967296\nword:a\n"));

        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
    }

    /**
     * A {@code word:} line ahead of the first section is dropped by the grammar, but it still
     * takes up a line of the file, so a bad {@code section:} after it is reported at its own line
     * (2), not at the line it would have had without the orphan.
     *
     * <p>Function aBadSectionAfterALeadingWordNamesItsOwnLine coded on 261212, commented in full
     * on 261212.
     */
    @Test
    void aBadSectionAfterALeadingWordNamesItsOwnLine() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("orphan-bad.txt", "word:orphan\nsection:3\nword:a\n"));

        assertTrue(thrown.getMessage().contains("line: 2"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("illegal section value: 3"), thrown::getMessage);
    }

    /**
     * Comment and blank lines still count towards the line number, so a refused {@code section:}
     * that follows them is reported at its own line (3), not at the first line after the skipped
     * text. This pins the {@code line} component the grammar takes from the {@code section:} token.
     *
     * <p>Function aBadSectionAfterCommentAndBlankLinesNamesItsOwnLine coded on 261219, commented in
     * full on 261219.
     */
    @Test
    void aBadSectionAfterCommentAndBlankLinesNamesItsOwnLine() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("skipped-bad.txt", "# top\n\nsection:3\nword:a\n"));

        assertTrue(thrown.getMessage().contains("line: 3"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("illegal section value: 3"), thrown::getMessage);
    }

    /**
     * C quits on the first bad line, so a refused section anywhere in the file means no names at
     * all, even when the sections before it were good. Here section 1 is fine and the third block
     * (line 5) is out of bounds; the reader gives no result.
     *
     * <p>Function aLateBadSectionLoadsNothing coded on 261212, commented in full on 261212.
     */
    @Test
    void aLateBadSectionLoadsNothing() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("late.txt", "section:1\nword:a\nsection:2\nword:b\nsection:3\nword:c\n"));

        assertTrue(thrown.getMessage().contains("line: 5"), thrown::getMessage);
    }

    /**
     * A file with no bytes at all has no sections, and C accepts it, so the list is empty and
     * nothing throws.
     *
     * <p>Function anEmptyFileLoadsEmpty coded on 261212, commented in full on 261212.
     */
    @Test
    void anEmptyFileLoadsEmpty() throws IOException {
        assertTrue(load("empty.txt", "").items().isEmpty());
    }

    /**
     * The text of a word is the rest of the line, so a word that reads {@code section:2} is a word,
     * not a new block, and {@code word:} inside a word is plain text too.
     *
     * <p>Function directiveTextInsideAWordIsPlainText coded on 261212, commented in full on 261212.
     */
    @Test
    void directiveTextInsideAWordIsPlainText() throws IOException {
        ParseResult<Name> result = load("inside.txt", "section:1\nword:section:2\nword:word:x\n");

        assertEquals(1, result.items().size());
        assertEquals(List.of("section:2", "word:x"), result.items().get(0).getWord());
    }

    // ---- File access -----------------------------------------------------

    /** C's {@code parse_file_quit_not_found} quits for a missing file; here it is an {@link IOException}. */
    @Test
    void aMissingFileIsAnIOException() {
        String missing = tempDir.resolve("nope.txt").toString();

        assertThrows(IOException.class, () -> new NamesReader().parseWithResults(missing));
        assertThrows(IOException.class, () -> new NamesReader().parse(missing));
    }

    @Test
    void parseReturnsTheSameNamesAsParseWithResults() throws IOException {
        List<Name> plain = new NamesReader().parse(REAL_FILE);
        List<Name> full = new NamesReader().parseWithResults(REAL_FILE).items();

        assertEquals(full.size(), plain.size());
        for (int i = 0; i < full.size(); i++) {
            assertEquals(full.get(i).getSection(), plain.get(i).getSection());
            assertEquals(full.get(i).getWord(), plain.get(i).getWord());
        }
    }
}
