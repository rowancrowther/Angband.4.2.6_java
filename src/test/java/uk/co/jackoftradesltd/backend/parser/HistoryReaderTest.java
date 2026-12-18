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
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.player.PlayerHistoryChart;
import uk.co.jackoftradesltd.middle.player.PlayerHistoryEntry;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link HistoryReader}: file text -> {@code HistoryLexer}/
 * {@code HistoryGrammar} -> {@link uk.co.jackoftradesltd.backend.parser.history.HistoryParseRecord}
 * -> {@link uk.co.jackoftradesltd.backend.parser.history.HistoryAssembler} -> {@link PlayerHistoryChart}.
 *
 * <p>These pin the assembler's job, which is the interesting half of History: the flat stream of
 * {@code chart:}/{@code phrase:} parse-records is <em>collapsed</em> into the chart graph — records
 * sharing a chart number fold into one {@link PlayerHistoryChart} carrying many
 * {@link PlayerHistoryEntry} rows, and each chart's {@code next} number is resolved in a second pass
 * into a direct successor reference (or {@code null} for the terminal {@code 0}). The suite also
 * covers the failures that stop the load — a negative chart number, a chart repeated with a
 * different successor (the one invariant the assembler enforces beyond C) and a non-zero successor
 * that names no chart — each thrown as a {@link DataFileParseException}, plus the lexer and grammar
 * errors, which {@code ParseErrors.throwIfAny} throws as a {@link ParseCancellationException} before
 * the assembler runs, so no {@link ParseResult} is built.
 *
 * <p>Two notes on the fixtures:
 * <ul>
 *   <li>No registry seeding is required — History resolves entirely against its own file, with no
 *       cross-file references, so nothing needs {@code GameConstants} loaded first.</li>
 *   <li>The {@code HistoryLexer} guarantees {@code INTEGER} is an optional {@code -} and a run of
 *       digits, so a <em>non-numeric</em> chart/next/percent value is a hard lexer error. The number
 *       reader is worked by a zero-padded value, read in octal as in C
 *       ({@link #zeroPaddedNumbersAreReadInOctalAsInC()}), and by integer <em>overflow</em>, which it
 *       clamps ({@link #integerOverflowInPercentIsClampedWhereCWrapsIt()}).</li>
 * </ul>
 *
 * <p>{@link PlayerHistoryChart} exposes no accessor for its entry list, so {@link #entriesOf} reads
 * the private field reflectively (as {@code EgoItemReaderTest} does for {@code EgoItem}).
 *
 * <p>Class HistoryReaderTest coded before 261211, updated on 261211 for the removal of the
 * {@code record-count:} header from its description.
 *
 * @author Rowan Crowther
 */
class HistoryReaderTest {

    private static final String REAL_FILE = "lib/gamedata/history.txt";

    /**
     * The number of {@code chart:} lines in the real file, each followed by one {@code phrase:} line,
     * and so the number of entries summed across every chart.
     *
     * <p>Field REAL_RECORD_COUNT coded before 261211, updated on 261211 once the
     * {@code record-count:} header it described was gone.
     */
    private static final int REAL_RECORD_COUNT = 165;
    /**
     * Distinct chart numbers in the real file — the number of assembled charts.
     */
    private static final int REAL_CHART_COUNT = 44;

    @TempDir
    Path tempDir;

    // ---- fixture helpers -------------------------------------------------


    /**
     * One parse-record: a chart line and its phrase line.
     */
    private static String record(int chart, int next, int percent, String phrase) {
        return "chart:" + chart + ":" + next + ":" + percent + "\n"
                + "phrase:" + phrase + "\n";
    }

    private ParseResult<PlayerHistoryChart> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new HistoryReader().parseWithResults(file.toString());
    }

    private static PlayerHistoryChart byNumber(List<PlayerHistoryChart> charts, int number) {
        return charts.stream().filter(c -> c.getChartNumber() == number).findFirst().orElse(null);
    }

    /**
     * Reads {@link PlayerHistoryChart}'s private entry list — no getter is exposed.
     */
    @SuppressWarnings("unchecked")
    private static List<PlayerHistoryEntry> entriesOf(PlayerHistoryChart chart) {
        try {
            Field field = PlayerHistoryChart.class.getDeclaredField("entries");
            field.setAccessible(true);
            return (List<PlayerHistoryEntry>) field.get(chart);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerHistoryChart entry field not found", e);
        }
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAll44ChartsWithNoErrors() throws IOException {
        ParseResult<PlayerHistoryChart> result = new HistoryReader().parseWithResults(REAL_FILE);

        assertEquals(REAL_CHART_COUNT, result.items().size());
    }

    @Test
    void everyPhraseIsPreservedAsAnEntry() throws IOException {
        // The 165 chart/phrase records collapse into 44 charts, but no phrase is lost:
        // the entries summed across all charts must equal the parse-record count.
        List<PlayerHistoryChart> charts = new HistoryReader().parseWithResults(REAL_FILE).items();

        int totalEntries = charts.stream().mapToInt(c -> entriesOf(c).size()).sum();
        assertEquals(REAL_RECORD_COUNT, totalEntries);
    }

    @Test
    void entriesAreGroupedByChartNumber() throws IOException {
        // Chart 1 has four chart:1 lines in the file, so its one PlayerHistoryChart holds four entries.
        List<PlayerHistoryChart> charts = new HistoryReader().parseWithResults(REAL_FILE).items();
        PlayerHistoryChart chartOne = byNumber(charts, 1);

        assertNotNull(chartOne);
        assertEquals(4, entriesOf(chartOne).size());
    }

    @Test
    void firstEntryOfChartOneHasExpectedRollAndText() throws IOException {
        // Entries keep file order, so entry 0 of chart 1 is 'chart:1:2:10' + its phrase.
        List<PlayerHistoryChart> charts = new HistoryReader().parseWithResults(REAL_FILE).items();
        PlayerHistoryEntry first = entriesOf(byNumber(charts, 1)).get(0);

        assertEquals(10, first.getRoll());
        // The phrase keeps its trailing space, as in C's history.txt; get_history joins phrases raw.
        assertEquals("You are the illegitimate and unacknowledged child ", first.getText());
    }

    @Test
    void successorReferencesAreResolvedToTheNextChart() throws IOException {
        // chart:1:2 -> successor is the chart-2 object; chart:2:3 -> the chart-3 object.
        List<PlayerHistoryChart> charts = new HistoryReader().parseWithResults(REAL_FILE).items();
        PlayerHistoryChart chartOne = byNumber(charts, 1);

        assertNotNull(chartOne.getSuccessor());
        assertEquals(2, chartOne.getSuccessor().getChartNumber());
        assertSame(byNumber(charts, 2), chartOne.getSuccessor());
        assertEquals(3, byNumber(charts, 2).getSuccessor().getChartNumber());
    }

    @Test
    void terminalChartHasNullSuccessor() throws IOException {
        // chart:53:0 is an end-of-chain node: successor number 0 resolves to no reference.
        List<PlayerHistoryChart> charts = new HistoryReader().parseWithResults(REAL_FILE).items();
        PlayerHistoryChart terminal = byNumber(charts, 53);

        assertEquals(0, terminal.getSuccessorNumber());
        assertNull(terminal.getSuccessor());
    }

    // ---- Failures that stop the load -------------------------------------

    /**
     * A bad record ends the load, as every parse error does in C ({@code print_error} in
     * {@code datafile.c}): the assembler throws a {@link DataFileParseException} naming the file and
     * nothing is returned.
     */
    private DataFileParseException assertStopsTheLoad(String fileName, String content, String message) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load(fileName, content));
        assertTrue(thrown.getMessage().contains(message), thrown::getMessage);
        assertTrue(thrown.getMessage().contains(fileName), thrown::getMessage);
        return thrown;
    }

    @Test
    void aChartRepeatedWithADifferentSuccessorStopsTheLoadHereWhereCAcceptsIt() {
        // C keeps isucc on every entry, so entries of chart 5 may name 0 and 7. The port holds one
        // successor per chart (PlayerHistoryChart), so the second record is refused. The message
        // names the line of the offending chart line and the successor the chart began with.
        DataFileParseException thrown = assertStopsTheLoad("mismatch.txt", record(5, 0, 50, "alpha") + record(5, 7, 60, "beta"),
                "a successor chart value: 7 that disagrees with 0");

        assertTrue(thrown.getMessage().contains("line: 3"), thrown::getMessage);
    }

    @Test
    void aChartRepeatedWithTheSameSuccessorKeepsEveryEntryInFileOrder() throws IOException {
        // findchart reuses chart 5, and finish_parse_history puts the entries back in file order.
        // parse_history_chart moves parser_priv only when it creates a chart, so it is still chart 6
        // when the second chart:5 line is read, and parse_history_phrase appends "b" to chart 6's
        // newest entry. Chart 5's second entry keeps no text: NULL in C, "" here (see
        // aChartWithNoPhraseHasEmptyTextHereWhereCHasNull). Checked against the compiled init.c
        // history functions and parser.c: chart 6 [100 "zb"], chart 5 [10 "a"] [100 NULL].
        ParseResult<PlayerHistoryChart> result = load("repeat.txt", record(5, 0, 10, "a") + record(6, 0, 100, "z") + record(5, 0, 100, "b"));

        assertEquals(2, result.items().size());
        List<PlayerHistoryEntry> entries = entriesOf(byNumber(result.items(), 5));
        assertEquals(List.of("a", ""), entries.stream().map(PlayerHistoryEntry::getText).toList());
        assertEquals(List.of(10, 100), entries.stream().map(PlayerHistoryEntry::getRoll).toList());
        assertEquals(List.of("zb"),
                entriesOf(byNumber(result.items(), 6)).stream().map(PlayerHistoryEntry::getText).toList());
    }

    @Test
    void danglingSuccessorStopsTheLoadAsInC() {
        // finish_parse_history returns -1 when findchart misses a non-zero isucc.
        assertStopsTheLoad("dangling.txt", record(1, 999, 50, "lonely"),
                "has an unknown successor chart: 999");
    }

    @Test
    void aNegativeSuccessorIsNonZeroSoItIsLookedUpAndStopsTheLoadAsInC() {
        // isucc is an int, -1 is non-zero, and findchart(-1) matches no chart.
        assertStopsTheLoad("negative-next.txt", record(1, -1, 50, "x"),
                "has an unknown successor chart: -1");
    }

    @Test
    void aSuccessorOfTheChartItselfLinksToItself() throws IOException {
        // findchart finds chart 4 for isucc 4, so the loop is allowed; the port links the same object.
        ParseResult<PlayerHistoryChart> result = load("self.txt", record(4, 4, 100, "x"));

        PlayerHistoryChart chart = byNumber(result.items(), 4);
        assertSame(chart, chart.getSuccessor());
    }

    @Test
    void aSuccessorMayNameAChartThatAppearsLaterInTheFile() throws IOException {
        // The reason C resolves in finish_parse_history and not at load.
        ParseResult<PlayerHistoryChart> result = load("forward.txt", record(1, 2, 100, "a") + record(2, 0, 100, "b"));

        assertSame(byNumber(result.items(), 2), byNumber(result.items(), 1).getSuccessor());
    }

    @Test
    void integerOverflowInPercentIsClampedWhereCWrapsIt() throws IOException {
        // strtol returns a long and C keeps the low 32 bits in the int field; ParseUtils clamps
        // instead (accepted deviation 2026-10-22). The record loads either way.
        ParseResult<PlayerHistoryChart> result = load("overflow.txt", "chart:1:0:99999999999999999\nphrase:too big\n");

        assertEquals(Integer.MAX_VALUE, entriesOf(byNumber(result.items(), 1)).get(0).getRoll());
    }

    // ---- Hard errors: fail closed, nothing loads -------------------------

    @Test
    void phraseWithoutAChartIsAHardError() throws IOException {
        // parse_history_phrase returns PARSE_ERROR_MISSING_RECORD_HEADER when no chart has been read;
        // the record rule starts at a chart line, so a phrase line first is a syntax error here.
        assertThrows(ParseCancellationException.class, () -> load("orphan-phrase.txt", "phrase:orphaned\n"));

    }

    @Test
    void aChartWithoutAPhraseLoadsAsInC() throws IOException {
        // C makes an entry with no text; the record rule takes a chart line alone.
        ParseResult<PlayerHistoryChart> result = load("chart-no-phrase.txt", "chart:1:0:50\n");

        assertEquals(1, entriesOf(byNumber(result.items(), 1)).size());
    }

    @Test
    void aChartWithNoPhraseHasEmptyTextHereWhereCHasNull() throws IOException {
        // parse_history_chart zero-allocates the entry, so its text stays NULL until a phrase: line
        // string_appends to it. Java has no NULL phrase to hand on, so the entry holds "".
        ParseResult<PlayerHistoryChart> result = load("chart-no-phrase-text.txt", "chart:1:0:50\n");

        assertEquals("", entriesOf(byNumber(result.items(), 1)).get(0).getText());
        assertEquals(50, entriesOf(byNumber(result.items(), 1)).get(0).getRoll());
    }

    @Test
    void parseReturnsTheChartsOfParseWithResultsInTheSameOrder() throws IOException {
        // parse() is the Reader contract and parseWithResults() the loader's entry point; both read
        // the same file, so they must give the same charts, newest first as C's list does.
        Path file = tempDir.resolve("both.txt");
        Files.writeString(file, record(7, 0, 100, "a") + record(3, 0, 100, "b") + record(5, 0, 100, "c"));

        List<PlayerHistoryChart> viaParse = new HistoryReader().parse(file.toString());

        assertEquals(List.of(5, 3, 7), viaParse.stream().map(PlayerHistoryChart::getChartNumber).toList());
        assertEquals(new HistoryReader().parseWithResults(file.toString()).items()
                        .stream().map(PlayerHistoryChart::getChartNumber).toList(),
                viaParse.stream().map(PlayerHistoryChart::getChartNumber).toList());
    }

    // ---- Against the upstream file and C's parser ------------------------

    /**
     * The 44 charts of the upstream {@code history.txt} as {@code chart:next:entries:rolls}, in the
     * order each chart first appears in the file, which is the reverse of the order C's list and the
     * reader return them in. Worked out from the upstream file with a line-by-line split, not from
     * the reader.
     */
    private static final String UPSTREAM_CHARTS =
            "1:2:4:10,20,95,100|2:3:7:40,65,80,90,96,99,100|3:50:3:20,80,100|4:1:8:15,30,50,70,85,95,98,100|5:6:2:60,100|6:9:3:40,70,100|7:8:2:60,100|8:9:3:75,95,100|9:54:6:40,70,87,95,99,100|10:11:2:85,100|11:3:8:20,30,40,50,80,95,99,100|13:14:2:85,100|14:3:5:20,50,75,95,100|16:17:2:25,100|17:18:6:10,25,75,90,99,100|18:57:3:15,85,100|19:20:2:25,100|20:2:2:20,100|21:22:6:30,60,75,90,95,100|22:62:4:5,95,99,100|23:24:3:20,80,100|24:25:6:15,40,70,85,95,100|25:26:5:25,50,75,95,100|26:67:3:20,95,100|50:51:6:20,60,70,80,90,100|51:52:3:70,90,100|52:53:5:30,70,80,90,100|53:0:5:10,30,80,90,100|54:55:3:85,95,100|55:56:2:75,100|56:0:4:75,85,95,100|57:58:2:99,100|58:59:2:90,100|59:60:2:75,100|60:61:4:25,60,90,100|61:0:1:100|62:63:4:60,85,99,100|63:64:3:33,66,100|64:65:3:33,66,100|65:66:4:25,50,75,100|66:0:3:33,66,100|67:68:5:10,40,80,99,100|68:69:4:40,60,95,100|69:0:3:10,90,100";

    @Test
    void everyShippedChartAgreesWithTheUpstreamTableInNewestFirstOrder() throws IOException {
        // The table is in file order; C's list is newest first, so the expected string is the table's
        // charts reversed. The rolls inside each chart stay ascending.
        List<String> fileOrder = java.util.Arrays.asList(UPSTREAM_CHARTS.split("\\|"));
        java.util.Collections.reverse(fileOrder);
        String expected = String.join("|", fileOrder);

        List<PlayerHistoryChart> charts = new HistoryReader().parseWithResults(REAL_FILE).items();

        StringBuilder actual = new StringBuilder();
        for (PlayerHistoryChart chart : charts) {
            if (actual.length() > 0) actual.append('|');
            actual.append(chart.getChartNumber()).append(':').append(chart.getSuccessorNumber()).append(':')
                    .append(entriesOf(chart).size()).append(':')
                    .append(entriesOf(chart).stream().map(e -> String.valueOf(e.getRoll()))
                            .collect(java.util.stream.Collectors.joining(",")));
        }
        assertEquals(expected, actual.toString());
    }

    @Test
    void everyShippedPhraseComesBackWhole() throws IOException {
        // Split the file by hand, chart line then phrase line, and compare each chart's entries in
        // order. C's str field takes everything after 'phrase:', so trailing spaces are kept.
        List<PlayerHistoryChart> charts = new HistoryReader().parseWithResults(REAL_FILE).items();
        java.util.Map<Integer, List<String>> expected = new java.util.LinkedHashMap<>();
        int chart = -1;
        for (String line : Files.readAllLines(Path.of(REAL_FILE))) {
            if (line.startsWith("chart:")) {
                chart = Integer.parseInt(line.split(":")[1]);
            } else if (line.startsWith("phrase:")) {
                expected.computeIfAbsent(chart, k -> new java.util.ArrayList<>()).add(line.substring(7));
            }
        }

        assertEquals(REAL_CHART_COUNT, expected.size());
        for (PlayerHistoryChart c : charts) {
            List<String> texts = entriesOf(c).stream().map(PlayerHistoryEntry::getText).toList();
            assertEquals(expected.get(c.getChartNumber()), texts, "chart " + c.getChartNumber());
        }
    }

    @Test
    void chartsComeBackNewestFirstAsInC() throws IOException {
        // C pushes each new chart on the front of 'histories', so the last chart to appear in the
        // file is first in the list. Entries inside a chart stay in file order.
        ParseResult<PlayerHistoryChart> result = load("order.txt", record(7, 0, 100, "a") + record(3, 0, 100, "b") + record(5, 0, 100, "c"));

        assertEquals(List.of(5, 3, 7),
                result.items().stream().map(PlayerHistoryChart::getChartNumber).toList());
    }

    @Test
    void aRepeatedChartKeepsItsFirstPlaceInTheNewestFirstList() throws IOException {
        // findchart reuses chart 7 on its second line, so only the first line creates the chart and
        // chart 7 is the oldest, however many lines follow, and the last in the list. The reuse
        // leaves parser_priv on chart 3, so parse_history_phrase appends "c" to chart 3's newest
        // entry and chart 7's second entry keeps no text (NULL in C, "" here). Checked against the
        // compiled init.c history functions and parser.c: chart 3 [100 "bc"], chart 7 [50 "a"]
        // [100 NULL].
        ParseResult<PlayerHistoryChart> result = load("order-repeat.txt",
                record(7, 0, 50, "a") + record(3, 0, 100, "b") + record(7, 0, 100, "c"));

        assertEquals(List.of(3, 7),
                result.items().stream().map(PlayerHistoryChart::getChartNumber).toList());
        assertEquals(List.of("a", ""),
                entriesOf(byNumber(result.items(), 7)).stream().map(PlayerHistoryEntry::getText).toList());
        assertEquals(List.of("bc"),
                entriesOf(byNumber(result.items(), 3)).stream().map(PlayerHistoryEntry::getText).toList());
    }

    @Test
    void everyPhraseLineAfterARepeatedChartJoinsTheNewestChartsNewestEntry() throws IOException {
        // Hand-derived from init.c. chart:7 creates chart 7 (priv = 7), "a" joins its entry. chart:3
        // creates chart 3 (priv = 3), "b" joins its entry. chart:7 finds chart 7, adds an entry
        // with no text and leaves priv on chart 3, so BOTH phrase lines "c" and "d" are string_appended
        // onto chart 3's newest entry: chart 3 [100 "bcd"], chart 7 [50 "a"] [100 NULL].
        ParseResult<PlayerHistoryChart> result = load("repeat-two-phrases.txt",
                "chart:7:0:50\nphrase:a\nchart:3:0:100\nphrase:b\nchart:7:0:100\nphrase:c\nphrase:d\n");

        assertEquals(List.of("bcd"),
                entriesOf(byNumber(result.items(), 3)).stream().map(PlayerHistoryEntry::getText).toList());
        assertEquals(List.of("a", ""),
                entriesOf(byNumber(result.items(), 7)).stream().map(PlayerHistoryEntry::getText).toList());
    }

    @Test
    void aChartRepeatedWhileItIsTheNewestKeepsEachPhraseOnItsOwnEntry() throws IOException {
        // Hand-derived from init.c. chart:3 is created last, so priv is chart 3 when the second
        // chart:3 line finds it; the new entry becomes chart 3's newest and "c" joins it, not "b":
        // chart 3 [10 "b"] [100 "c"], chart 7 [50 "a"].
        ParseResult<PlayerHistoryChart> result = load("repeat-newest.txt",
                record(7, 0, 50, "a") + record(3, 0, 10, "b") + record(3, 0, 100, "c"));

        List<PlayerHistoryEntry> three = entriesOf(byNumber(result.items(), 3));
        assertEquals(List.of("b", "c"), three.stream().map(PlayerHistoryEntry::getText).toList());
        assertEquals(List.of(10, 100), three.stream().map(PlayerHistoryEntry::getRoll).toList());
        assertEquals(List.of("a"),
                entriesOf(byNumber(result.items(), 7)).stream().map(PlayerHistoryEntry::getText).toList());
    }

    @Test
    void aChartCreatedAfterARepeatTakesOverThePhrasesFromThenOn() throws IOException {
        // Hand-derived from init.c. chart 7 then chart 3 are created; chart:7 repeats (phrase "c"
        // goes to chart 3); chart 5 is created, so priv moves to chart 5 and "d" joins its entry;
        // chart:3 repeats, priv stays on chart 5, so "e" is appended to chart 5's entry too:
        // chart 5 [100 "de"], chart 3 [100 "bc"] [100 NULL], chart 7 [50 "a"] [100 NULL], newest first.
        ParseResult<PlayerHistoryChart> result = load("repeat-then-new.txt",
                record(7, 0, 50, "a") + record(3, 0, 100, "b") + record(7, 0, 100, "c")
                        + record(5, 0, 100, "d") + record(3, 0, 100, "e"));

        assertEquals(List.of(5, 3, 7),
                result.items().stream().map(PlayerHistoryChart::getChartNumber).toList());
        assertEquals(List.of("de"),
                entriesOf(byNumber(result.items(), 5)).stream().map(PlayerHistoryEntry::getText).toList());
        assertEquals(List.of("bc", ""),
                entriesOf(byNumber(result.items(), 3)).stream().map(PlayerHistoryEntry::getText).toList());
        assertEquals(List.of("a", ""),
                entriesOf(byNumber(result.items(), 7)).stream().map(PlayerHistoryEntry::getText).toList());
    }

    @Test
    void aMissingFileIsAnIOExceptionWhereCQuits() {
        assertThrows(IOException.class,
                () -> new HistoryReader().parseWithResults(tempDir.resolve("nothing-here.txt").toString()));
    }

    @Test
    void aPhraseKeepsColonsAndLeadingSpaces() throws IOException {
        // C's 'str text' field consumes the rest of the line, so nothing in it is a separator.
        ParseResult<PlayerHistoryChart> result = load("raw.txt", record(1, 0, 100, "  a: b:c "));

        assertEquals("  a: b:c ", entriesOf(byNumber(result.items(), 1)).get(0).getText());
    }

    @Test
    void commentsAndBlankLinesBetweenTheLinesAreSkipped() throws IOException {
        ParseResult<PlayerHistoryChart> result = load("comments.txt",
                "# header\n\n\n# note\nchart:1:0:100\n\n# between\nphrase:kept\n\n");

        assertEquals("kept", entriesOf(byNumber(result.items(), 1)).get(0).getText());
    }

    @Test
    void aNegativeNextAndRollAreAcceptedAsInC() throws IOException {
        // 'next' and 'roll' are plain ints in C, so a minus sign is fine.
        ParseResult<PlayerHistoryChart> result = load("negative-roll.txt", record(1, 0, -5, "x"));

        assertEquals(-5, entriesOf(byNumber(result.items(), 1)).get(0).getRoll());
    }

    // ---- Where the grammar differs from C --------------------------------

    @Test
    void aChartWithNoPhraseBetweenTwoRecordsLoadsAsInC() throws IOException {
        // C makes an entry with no text, then the next chart line makes the next entry.
        ParseResult<PlayerHistoryChart> result =
                load("no-phrase-mid.txt", "chart:1:0:50\n" + record(1, 0, 100, "x"));

        assertEquals(2, entriesOf(byNumber(result.items(), 1)).size());
    }

    @Test
    void aSecondPhraseLineIsJoinedAsInC() throws IOException {
        // parse_history_phrase string_appends onto the newest entry, so C reads 'onetwo', and so does
        // the record: the phrase action appends to what the record already holds (Stage 7c).
        ParseResult<PlayerHistoryChart> result =
                load("two-phrases.txt", "chart:1:0:100\nphrase:one\nphrase:two\n");

        assertEquals("onetwo", entriesOf(byNumber(result.items(), 1)).get(0).getText());
    }

    @Test
    void anEmptyPhraseIsAHardErrorAsInC() throws IOException {
        // C: strtok on an empty remainder gives NULL, so PARSE_ERROR_MISSING_FIELD. Both refuse it.
        assertThrows(ParseCancellationException.class, () -> load("empty-phrase.txt", "chart:1:0:100\nphrase:\n"));

    }

    @Test
    void aNegativeChartNumberStopsTheLoadAsInC() {
        // 'chart' is a uint in init_parse_history and parser_parse refuses a leading '-'.
        DataFileParseException thrown = assertStopsTheLoad("negative-chart.txt", record(-1, 0, 100, "x"), "an illegal negative current chart value: -1");

        assertTrue(thrown.getMessage().contains("line: 1"), thrown::getMessage);
    }

    @Test
    void minusZeroIsRefusedAsInCBecauseTheTextIsTestedNotTheValue() {
        // parser_parse tests *tok == '-', so -0 is NOT_NUMBER even though its value is 0.
        assertStopsTheLoad("minus-zero.txt", "chart:-0:0:100\nphrase:x\n",
                "an illegal negative current chart value: -0");
    }

    @Test
    void chartZeroLoadsAsInC() throws IOException {
        // strtoul accepts 0 and findchart(0) misses, so C builds a chart whose idx is 0.
        ParseResult<PlayerHistoryChart> result = load("chart-zero.txt", record(0, 0, 100, "x"));

        assertEquals(1, result.items().size());
        assertEquals(0, result.items().get(0).getChartNumber());
    }

    @Test
    void aChartZeroCanNotBeNamedAsASuccessorBecauseZeroEndsTheChain() throws IOException {
        // isucc 0 is skipped in finish_parse_history, so chart 1 ends the chain even though a
        // chart 0 exists.
        ParseResult<PlayerHistoryChart> result = load("zero-target.txt", record(0, 0, 100, "zero") + record(1, 0, 100, "one"));

        assertNull(byNumber(result.items(), 1).getSuccessor());
    }

    @Test
    void textAfterTheRollIsAHardErrorHereWhereCIgnoresIt() throws IOException {
        // The last int field is the final strtok token on ':' and the rest is dropped, so C reads
        // roll 10 from both 'chart:1:0:10:extra' and 'chart:1:0:10abc'.
        for (String tail : new String[]{":extra", "abc"}) {
            assertThrows(ParseCancellationException.class, () -> load("tail.txt", "chart:1:0:10" + tail + "\nphrase:x\n"), tail);

        }
    }

    @Test
    void aHexRollIsAHardErrorHereWhereCReadsItInBaseSixteen() throws IOException {
        // strtol base 0 gives 16 for 0x10.
        assertThrows(ParseCancellationException.class, () -> load("hex.txt", "chart:1:0:0x10\nphrase:x\n"));

    }

    @Test
    void zeroPaddedNumbersAreReadInOctalAsInC() throws IOException {
        // strtoul and strtol base 0 read 010 as 8 for the chart, the next and the roll alike.
        ParseResult<PlayerHistoryChart> result = load("octal.txt", "chart:010:010:010\nphrase:x\n" + record(8, 8, 100, "y"));

        PlayerHistoryChart chart = byNumber(result.items(), 8);
        assertEquals(2, entriesOf(chart).size());
        assertEquals(8, chart.getSuccessorNumber());
        assertEquals(8, entriesOf(chart).get(0).getRoll());
    }

    @Test
    void anIndentedLineLoadsAsInC() throws IOException {
        // parser_parse skips leading whitespace, and the shared INDENT rule in CommentsAndEol does too.
        ParseResult<PlayerHistoryChart> result = load("indented.txt", "  chart:1:0:100\nphrase:x\n");

        assertEquals(1, result.items().size());
    }

    @Test
    void aFileWithNoRecordsLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("empty.txt", "").items().size());
    }
}
