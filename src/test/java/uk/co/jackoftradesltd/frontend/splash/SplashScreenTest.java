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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.splash;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.globals.Angband;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.screen.splash.SplashScreen;

import java.awt.*;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Tests {@link SplashScreen} against the parts of {@code show_splashscreen()} and
 * {@code splashscreen_note()} ({@code [C] src/ui-display.c}) it ports:
 * {@link SplashScreen#readAndParse} turning {@code news.txt} into a painted grid, and
 * {@link SplashScreen#splashScreenBirthNote(String)} stacking birth notes down the screen. The
 * other branch of {@code splashscreen_note()}, the bracketed load note, is
 * {@link Screen#splashScreenNote(String)}, and {@code ScreenTest} covers it.
 *
 * <p>Expected values are worked out from the C source directly - {@code next_section}/
 * {@code text_out_e} ({@code [C] src/z-textblock.c}), {@code color_text_to_attr}
 * ({@code [C] src/z-color.c}), and {@code strnfmt} ({@code [C] src/z-form.c}) for the parsing
 * half, and the {@code ++y >= 24} wrap in {@code splashscreen_note}'s {@code MSG_BIRTH} branch for
 * the birth-note half - not from re-reading the port, so a bug shared between the two would still
 * show up here.
 *
 * <p>Constructing a {@link SplashScreen} means constructing a {@link SwingUI}, the same reason
 * {@code JPanelAreaPutTest} needs a display; the {@code readAndParse} tests below never touch the
 * window that builds, but there is no other way to obtain a {@code SplashScreen} to call them on.
 *
 * <p>Class SplashScreenTest coded on 260916, commented in full on 260916, updated on 261231 when the
 * load-note tests were removed with the method they covered, and on 270101 when {@code readAndParse}
 * began to draw through {@code TextOut}.
 *
 * @author Rowan Crowther
 */
class SplashScreenTest {

    @TempDir
    Path tempDir;

    private static SplashScreen newSplashScreen() {
        return new SplashScreen(new SwingUI(null, null, null));
    }

    /**
     * Reads row {@code row} of {@code grid}, columns {@code 0} to {@code grid.cols() - 1}, as a
     * plain string - blank cells (still {@code null}, never written) come back as a space so a
     * freshly built grid reads the same as one filled with literal spaces.
     */
    private static String rowText(CellGrid grid, int row) {
        StringBuilder text = new StringBuilder();
        for (int col = 0; col < grid.cols(); col++) {
            AngbandDisplayCharacter cell = grid.get(row, col);
            text.appendCodePoint(cell == null ? ' ' : cell.getCharacter());
        }
        return text.toString();
    }

    /**
     * Row {@code row} of {@code grid} as {@link #rowText} gives it, without the blanks on the right.
     *
     * <p>Function trimmedRow coded on 270101, commented in full on 270101.
     */
    private static String trimmedRow(CellGrid grid, int row) {
        return rowText(grid, row).stripTrailing();
    }

    /**
     * Checks that no row of {@code grid} holds any text.
     *
     * <p>Function assertBlank coded on 270101, commented in full on 270101.
     */
    private static void assertBlank(CellGrid grid) {
        for (int row = 0; row < grid.rows(); row++) {
            assertEquals("", trimmedRow(grid, row), "row " + row);
        }
    }

    private static void resetBirthLine() throws Exception {
        Field field = SplashScreen.class.getDeclaredField("birthLine");
        field.setAccessible(true);
        field.set(null, 2);
    }

    private static AngbandDisplayCharacter[][] panelDisplay(SwingUI.JPanelArea area) throws Exception {
        Field field = SwingUI.JPanelArea.class.getDeclaredField("display");
        field.setAccessible(true);
        return (AngbandDisplayCharacter[][]) field.get(area);
    }

    private static String stringFrom(AngbandDisplayCharacter[][] display, int row, int length) {
        StringBuilder text = new StringBuilder();
        for (int col = 0; col < length; col++) {
            text.appendCodePoint(display[row][col].getCharacter());
        }
        return text.toString();
    }

    @BeforeEach
    void needsADisplay() {
        assumeFalse(GraphicsEnvironment.isHeadless(),
                "needs a display: constructing a SplashScreen constructs the SwingUI enclosing it");
    }

    private Path newsFile(String content) throws IOException {
        Path file = tempDir.resolve("news.txt");
        Files.writeString(file, content);
        return file;
    }

    /**
     * Draws a news file with the given content on a new 24 by 80 grid, and returns the grid.
     *
     * <p>Function paint coded on 270101, commented in full on 270101.
     */
    private CellGrid paint(String content) throws IOException {
        CellGrid live = new CellGrid(24, 80);
        newSplashScreen().readAndParse(newsFile(content), new Screen(live, List.of()));
        return live;
    }

    // readAndParse() ports the parsing half of show_splashscreen() ([C] src/ui-display.c): each line
    // of news.txt is scanned for {colour}...{/} spans (next_section/text_out_e semantics,
    // [C] src/z-textblock.c) and a $VERSION marker (replaced via strnfmt("%-8s", buildver),
    // [C] src/z-form.c), and painted from row 0, column 0 (Term_gotoxy(0, (Term->hgt-23)/5) == 0
    // for a 24-row terminal).

    @Test
    @DisplayName("readAndParse() paints plain text in white starting at row 0, column 0")
    void readAndParsePaintsPlainTextInWhite() throws IOException {
        CellGrid live = new CellGrid(24, 80);
        Screen screen = new Screen(live, List.of());
        Path path = newsFile("Hello");

        newSplashScreen().readAndParse(path, screen);

        assertEquals("Hello" + " ".repeat(75), rowText(live, 0));
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(0, 0).getAttributeColour());
    }

    @Test
    @DisplayName("readAndParse() colours text inside a {colour}...{/} span, matching color_text_to_attr")
    void readAndParseColoursTaggedSpan() throws IOException {
        CellGrid live = new CellGrid(24, 80);
        Screen screen = new Screen(live, List.of());
        Path path = newsFile("{red}Hi{/}there");

        newSplashScreen().readAndParse(path, screen);

        assertEquals("Hithere" + " ".repeat(73), rowText(live, 0));
        assertEquals(ColourEnum.COLOUR_RED, live.get(0, 0).getAttributeColour());
        assertEquals(ColourEnum.COLOUR_RED, live.get(0, 1).getAttributeColour());
        // "{/}" reverts to white, as C's text_out_e does for text outside any tag span.
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(0, 2).getAttributeColour());
    }

    @Test
    @DisplayName("readAndParse() defaults an unrecognised colour name to white, matching color_text_to_attr")
    void readAndParseUnrecognisedColourDefaultsToWhite() throws IOException {
        CellGrid live = new CellGrid(24, 80);
        Screen screen = new Screen(live, List.of());
        Path path = newsFile("{nosuchcolour}X{/}");

        newSplashScreen().readAndParse(path, screen);

        // color_text_to_attr() ([C] src/z-color.c) returns COLOUR_WHITE for any name it doesn't
        // recognise, rather than rejecting the line.
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(0, 0).getAttributeColour());
    }

    @Test
    @DisplayName("readAndParse() replaces $VERSION with the version string padded to eight characters")
    void readAndParseReplacesVersionTag() throws IOException {
        CellGrid live = new CellGrid(24, 80);
        Screen screen = new Screen(live, List.of());
        Path path = newsFile("$VERSION");

        newSplashScreen().readAndParse(path, screen);

        // strnfmt(version_marker, ..., "%-8s", buildver) ([C] src/z-form.c) pads "4.2.6" to
        // eight characters with trailing spaces.
        assertEquals(String.format("%-8s", Angband.versionString) + " ".repeat(72), rowText(live, 0));
    }

    @Test
    @DisplayName("readAndParse() discards the rest of the line after $VERSION, matching strnfmt's truncation")
    void readAndParseDiscardsTextAfterVersionTag() throws IOException {
        CellGrid live = new CellGrid(24, 80);
        Screen screen = new Screen(live, List.of());
        Path path = newsFile("$VERSIONtrailing");

        newSplashScreen().readAndParse(path, screen);

        // strnfmt() null-terminates the C buffer right after the 8-character substitution, so
        // "trailing" is never seen by text_out_e - it is discarded, not printed after the version
        // stamp the way the raw source line would suggest.
        assertEquals(String.format("%-8s", Angband.versionString) + " ".repeat(72), rowText(live, 0));
    }

    /**
     * Rows past the bottom of the screen are dropped. In C the cursor cannot leave the terminal, so
     * {@code Term_gotoxy} ({@code [C] src/ui-term.c}) refuses row 24 and every further line carries on
     * along row 23, which reads {@code row23row24row25} and so on. Accepted deviation
     * ({@code docs/Accepted_Deviations.md}).
     *
     * <p>Function rowsPastTheBottomAreDroppedHereWhereCRunsThemTogether coded on 260916, commented in
     * full on 270101, renamed on 270101 from {@code readAndParseStopsAfter24Rows}.
     */
    @Test
    @DisplayName("readAndParse() drops rows past the 24th, where C runs them together along the last row")
    void rowsPastTheBottomAreDroppedHereWhereCRunsThemTogether() throws IOException {
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            lines.append("row").append(i).append('\n');
        }

        CellGrid live = paint(lines.toString());

        assertEquals("row0", trimmedRow(live, 0));
        assertEquals("row23", trimmedRow(live, 23));
    }

    /**
     * A line too long for the screen wraps one column early. {@code text_out_to_screen}
     * ({@code [C] src/ui-output.c}) wraps any visible character that would land in the last column, so
     * 90 letters give 79 and then 11. The next line of the file follows on the row after.
     *
     * <p>Function aLongLineWrapsBeforeTheLastColumn coded on 270101, commented in full on 270101. It
     * replaces {@code readAndParseClipsLineWiderThan80Columns}, which expected 80 letters and no wrap.
     */
    @Test
    @DisplayName("readAndParse() wraps a long line before the last column, matching text_out_to_screen")
    void aLongLineWrapsBeforeTheLastColumn() throws IOException {
        CellGrid live = paint("x".repeat(90) + "\nnext\n");

        assertEquals("x".repeat(79), trimmedRow(live, 0));
        assertEquals("x".repeat(11), trimmedRow(live, 1));
        assertEquals("next", trimmedRow(live, 2));
    }

    /**
     * Every line of the shipped {@code news.txt} lands on its own row, with its tags removed and the
     * version in place. All its tags are well formed and no line reaches the edge, so C draws each line
     * with the tags taken out. The colours checked are those the file names for that text.
     *
     * <p>Function theShippedFileIsDrawnAsCDrawsIt coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() draws the shipped news.txt row for row")
    void theShippedFileIsDrawnAsCDrawsIt() throws IOException {
        Path shipped = Path.of("lib/screens/news.txt");
        List<String> lines = Files.readAllLines(shipped);
        CellGrid live = new CellGrid(24, 80);

        newSplashScreen().readAndParse(shipped, new Screen(live, List.of()));

        assertEquals(22, lines.size(), "the shipped file has 22 lines");
        for (int row = 0; row < 24; row++) {
            String expected = row < lines.size()
                    ? lines.get(row).replaceAll("\\{[a-z ]+}|\\{/}", "").replace("$VERSION", "4.2.6")
                    : "";
            assertEquals(expected.stripTrailing(), trimmedRow(live, row), "row " + row);
        }

        // {mud}        ^^^^^                {/}{red} |___/{/}  $VERSION
        String versionRow = rowText(live, 11);
        assertEquals(ColourEnum.COLOUR_MUD, live.get(11, versionRow.indexOf('^')).getAttributeColour());
        assertEquals(ColourEnum.COLOUR_RED, live.get(11, versionRow.indexOf('|')).getAttributeColour());
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(11, versionRow.indexOf('4')).getAttributeColour());
        // {light slate}         "When the world is old ...
        assertEquals(ColourEnum.COLOUR_LIGHT_SLATE,
                live.get(13, rowText(live, 13).indexOf('"')).getAttributeColour());
    }

    /**
     * Each line starts at column 0 of the next row, and a blank line takes a row too. C calls
     * {@code text_out("\n")} after every line it prints. The last line needs no newline of its own.
     *
     * <p>Function eachLineTakesTheNextRow coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() puts each line of the file on the next row")
    void eachLineTakesTheNextRow() throws IOException {
        CellGrid live = paint("\nfirst\n\nlast");

        assertEquals("", trimmedRow(live, 0));
        assertEquals("first", trimmedRow(live, 1));
        assertEquals("", trimmedRow(live, 2));
        assertEquals("last", trimmedRow(live, 3));
    }

    /**
     * An empty file leaves the screen blank. C's loop over {@code file_getl} ends at once.
     *
     * <p>Function anEmptyFileLeavesTheScreenBlank coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() leaves the screen blank for an empty file")
    void anEmptyFileLeavesTheScreenBlank() throws IOException {
        assertBlank(paint(""));
    }

    /**
     * A file that cannot be opened leaves the screen blank and throws nothing. C skips the whole loop
     * when {@code file_open} returns {@code NULL}. The port logs it as well. {@code UILoop} stops the
     * game for a missing file before it gets here, as C does.
     *
     * <p>Function aFileThatCannotBeOpenedLeavesTheScreenBlank coded on 270101, commented in full on
     * 270101.
     */
    @Test
    @DisplayName("readAndParse() leaves the screen blank when the file cannot be opened")
    void aFileThatCannotBeOpenedLeavesTheScreenBlank() {
        CellGrid live = new CellGrid(24, 80);

        newSplashScreen().readAndParse(tempDir.resolve("missing.txt"), new Screen(live, List.of()));

        assertBlank(live);
    }

    /**
     * Only the whole marker {@code $VERSION} is special. Any other dollar sign is plain text, since C
     * looks for the marker with {@code strstr}. A percent sign is plain text too: C passes the line as
     * an argument to {@code "%s"}, never as the format.
     *
     * <p>Function dollarAndPercentSignsArePlainText coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() prints other dollar signs and percent signs as they are")
    void dollarAndPercentSignsArePlainText() throws IOException {
        CellGrid live = paint("cost $5 $VERS\n100% %s %d\n$5 $VERSION!\n");

        assertEquals("cost $5 $VERS", trimmedRow(live, 0));
        assertEquals("100% %s %d", trimmedRow(live, 1));
        assertEquals("$5 4.2.6", trimmedRow(live, 2));
    }

    /**
     * Everything after the version is dropped, however long the line is and wherever the marker sits.
     * The old tag reader carried on from character 81 of the line, and printed the version again when
     * the marker itself was past character 80.
     *
     * <p>Function textAfterTheVersionIsDroppedOnALongLine coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() drops everything after the version, even past character 80 of the line")
    void textAfterTheVersionIsDroppedOnALongLine() throws IOException {
        CellGrid live = paint("$VERSION" + "y".repeat(100) + "\n"
                + "{light slate}{/}".repeat(5) + "abcde$VERSIONzzz\n");

        assertEquals("4.2.6", trimmedRow(live, 0));
        assertEquals("abcde4.2.6", trimmedRow(live, 1));
    }

    /**
     * A version that reaches the last column wraps like any other text. After 76 letters there is room
     * for {@code 4.2} and the rest goes on the next row. The text after the marker is still dropped.
     *
     * <p>Function aVersionAtTheEdgeWraps coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() wraps a version that reaches the edge")
    void aVersionAtTheEdgeWraps() throws IOException {
        CellGrid live = paint("x".repeat(76) + "$VERSIONabc\nnext\n");

        assertEquals("x".repeat(76) + "4.2", trimmedRow(live, 0));
        assertEquals(".6", trimmedRow(live, 1));
        assertEquals("next", trimmedRow(live, 2));
    }

    /**
     * The tags follow the rules of C's {@code next_section} ({@code [C] src/z-textblock.c}): a tag holds
     * only letters and blanks, needs a <code>{/}</code> after it, and does not nest. {@code TextOutETest}
     * covers the rules in full; this checks that the title screen uses them.
     *
     * <p>Function tagsFollowCsRules coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() reads tags by C's rules")
    void tagsFollowCsRules() throws IOException {
        CellGrid live = paint("HP {1} } b\n{red}Hi\n{red}a{blue}b{/}c\n{r}x{/}\n");

        assertEquals("HP {1} } b", trimmedRow(live, 0), "a digit makes it plain text");
        assertEquals("{red}Hi", trimmedRow(live, 1), "no {/}, so it is not a tag");
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(1, 0).getAttributeColour());

        assertEquals("a{blue}bc", trimmedRow(live, 2), "tags do not nest");
        assertEquals(ColourEnum.COLOUR_RED, live.get(2, 7).getAttributeColour(), "the b");
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(2, 8).getAttributeColour(), "the c");

        assertEquals("x", trimmedRow(live, 3));
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(3, 0).getAttributeColour(), "no colour is named r");
    }

    /**
     * C puts the version in before it looks for tags, and that cuts off the closing <code>{/}</code>. So
     * the opening tag is not a tag any more, and is printed.
     *
     * <p>Function aTagAroundTheVersionLosesItsClose coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() prints a tag whose {/} came after the version")
    void aTagAroundTheVersionLosesItsClose() throws IOException {
        CellGrid live = paint("{mud}$VERSION{/}\n");

        assertEquals("{mud}4.2.6", trimmedRow(live, 0));
        assertEquals(ColourEnum.COLOUR_WHITE, live.get(0, 5).getAttributeColour());
    }

    /**
     * A tab goes into one cell as it is. C's {@code file_getl} ({@code [C] src/z-file.c}) expands it to
     * the next multiple of 4 as it reads the file, so C draws {@code a}, three spaces and {@code b}.
     * Accepted deviation ({@code docs/Accepted_Deviations.md}).
     *
     * <p>Function aTabTakesOneCellHereWhereCExpandsIt coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() stores a tab in one cell, where C expands it to spaces")
    void aTabTakesOneCellHereWhereCExpandsIt() throws IOException {
        CellGrid live = paint("a\tb\n");

        assertEquals("a\tb", trimmedRow(live, 0));
    }

    /**
     * {@code \r\n} and a lone {@code \r} each end one line, as they do in C's {@code file_getl}
     * ({@code [C] src/z-file.c}), and the carriage return itself is not drawn.
     *
     * <p>Function aCarriageReturnEndsOneLine coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("readAndParse() takes \\r\\n and a lone \\r as one line end each, matching file_getl")
    void aCarriageReturnEndsOneLine() throws IOException {
        CellGrid live = paint("one\r\ntwo\rthree\r\n");

        assertEquals("one", trimmedRow(live, 0));
        assertEquals("two", trimmedRow(live, 1));
        assertEquals("three", trimmedRow(live, 2));
        assertEquals("", trimmedRow(live, 3));
    }

    /**
     * Each carriage return in a run ends a line, and so does a Unicode line separator. C's
     * {@code file_getl} ({@code [C] src/z-file.c}) takes the whole run as one line end and does not know
     * the separators, so C draws {@code a} and {@code b} on rows 0 and 1 for the first two files, and on
     * one row for the rest. Accepted deviation ({@code docs/Accepted_Deviations.md}).
     *
     * <p>Function extraLineEndsMakeExtraRowsHereWhereCTakesThemAsOne coded on 270101, commented in full
     * on 270101.
     */
    @Test
    @DisplayName("readAndParse() starts extra rows at repeated \\r and Unicode line ends, where C does not")
    void extraLineEndsMakeExtraRowsHereWhereCTakesThemAsOne() throws IOException {
        for (String lineEnd : List.of("\r\r\n", "\r\r")) {
            CellGrid live = paint("a" + lineEnd + "b");

            assertEquals("a", trimmedRow(live, 0));
            assertEquals("", trimmedRow(live, 1));
            assertEquals("b", trimmedRow(live, 2));
        }

        for (int separator : new int[]{0x85, 0x2028, 0x2029}) {
            CellGrid live = paint("a" + Character.toString(separator) + "b");

            assertEquals("a", trimmedRow(live, 0));
            assertEquals("b", trimmedRow(live, 1));
        }
    }

    /**
     * A line is cut to 1023 bytes and the rest is lost. C's {@code file_getl} ({@code [C] src/z-file.c})
     * hands the rest back as the next line, so C draws the {@code y}s on row 13 and {@code next} on row
     * 14. Accepted deviation ({@code docs/Accepted_Deviations.md}).
     *
     * <p>Function theEndOfALineOver1023BytesIsDroppedHereWhereCDrawsIt coded on 270101, commented in full
     * on 270101.
     */
    @Test
    @DisplayName("readAndParse() drops the end of a line over 1023 bytes, where C draws it as the next line")
    void theEndOfALineOver1023BytesIsDroppedHereWhereCDrawsIt() throws IOException {
        CellGrid live = paint("x".repeat(1023) + "y".repeat(77) + "\nnext\n");

        // 1023 characters at 79 to a row are 12 full rows and 75 on the next
        assertEquals("x".repeat(79), trimmedRow(live, 11));
        assertEquals("x".repeat(75), trimmedRow(live, 12));
        assertEquals("next", trimmedRow(live, 13));
        assertEquals("", trimmedRow(live, 14));
    }

    // splashScreenBirthNote() ports the MSG_BIRTH branch of splashscreen_note()
    // ([C] src/ui-display.c): prt(msg, y, 0) writes from column 0, uncentred, and if (++y >= 24) y = 2
    // wraps the row counter after row 23 - rows 2 through 23 inclusive, the same 22 rows this
    // method's own static birthLine counter walks. prt also erases the row before it writes, and this
    // method does not: that is parked with the rest of it (docs/Parked.md), so nothing here tests it.

    @Test
    @DisplayName("splashScreenBirthNote() writes the message from column 0 on row 2 first, uncentred")
    void splashScreenBirthNoteWritesFromColumnZero() throws Exception {
        resetBirthLine();
        SwingUI swingUI = new SwingUI(null, null, null);
        swingUI.getActiveWindow().add(new SwingUI.JPanelArea());

        new SplashScreen(swingUI).splashScreenBirthNote("Rolling stats");

        AngbandDisplayCharacter[][] display = panelDisplay(swingUI.getActiveWindow().getArea());
        assertEquals("Rolling stats", stringFrom(display, 2, "Rolling stats".length()));
    }

    @Test
    @DisplayName("splashScreenBirthNote() advances one row per call, matching C's ++y")
    void splashScreenBirthNoteAdvancesOneRowPerCall() throws Exception {
        resetBirthLine();
        SwingUI swingUI = new SwingUI(null, null, null);
        swingUI.getActiveWindow().add(new SwingUI.JPanelArea());
        SplashScreen splashScreen = new SplashScreen(swingUI);

        splashScreen.splashScreenBirthNote("one");
        splashScreen.splashScreenBirthNote("two");

        AngbandDisplayCharacter[][] display = panelDisplay(swingUI.getActiveWindow().getArea());
        assertEquals("one", stringFrom(display, 2, 3));
        assertEquals("two", stringFrom(display, 3, 3));
    }

    @Test
    @DisplayName("splashScreenBirthNote() wraps from row 23 back to row 2, matching C's if (++y >= 24) y = 2")
    void splashScreenBirthNoteWrapsAtTwentyFour() throws Exception {
        resetBirthLine();
        SwingUI swingUI = new SwingUI(null, null, null);
        swingUI.getActiveWindow().add(new SwingUI.JPanelArea());
        SplashScreen splashScreen = new SplashScreen(swingUI);

        // Rows 2 through 23 inclusive is 22 rows; the 22nd call lands on row 23, and the 23rd
        // wraps back to row 2 - matching C exactly. (An earlier version of this method's own
        // Javadoc claimed row 23 was never reached; it always was, in C and here.)
        for (int i = 0; i < 21; i++) {
            splashScreen.splashScreenBirthNote("filler");
        }
        splashScreen.splashScreenBirthNote("last");
        splashScreen.splashScreenBirthNote("wrapped");

        AngbandDisplayCharacter[][] display = panelDisplay(swingUI.getActiveWindow().getArea());
        assertEquals("last", stringFrom(display, 23, "last".length()));
        assertEquals("wrapped", stringFrom(display, 2, "wrapped".length()));
    }

    /**
     * A note wider than the screen stops at the edge, and an empty note still uses up its row. C's
     * {@code prt} writes with {@code Term_addstr} ({@code [C] src/ui-term.c}), which cuts the text at the
     * edge, and {@code ++y} runs whatever the note says.
     *
     * <p>Function aWideNoteIsCutAndAnEmptyNoteTakesARow coded on 270101, commented in full on 270101.
     */
    @Test
    @DisplayName("splashScreenBirthNote() cuts a wide note at the edge and gives an empty one a row")
    void aWideNoteIsCutAndAnEmptyNoteTakesARow() throws Exception {
        resetBirthLine();
        SwingUI swingUI = new SwingUI(null, null, null);
        swingUI.getActiveWindow().add(new SwingUI.JPanelArea());
        SplashScreen splashScreen = new SplashScreen(swingUI);

        splashScreen.splashScreenBirthNote("x".repeat(100));
        splashScreen.splashScreenBirthNote("");
        splashScreen.splashScreenBirthNote("after");

        AngbandDisplayCharacter[][] display = panelDisplay(swingUI.getActiveWindow().getArea());
        assertEquals("x".repeat(80), stringFrom(display, 2, 80));
        for (AngbandDisplayCharacter cell : display[3]) {
            assertTrue(cell == null || cell.getCharacter() == ' ', "nothing spills on to row 3");
        }
        assertEquals("after", stringFrom(display, 4, "after".length()));
    }
}
