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

package uk.co.jackoftradesltd.backend.parser;

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;
import uk.co.jackoftradesltd.frontend.entries.enums.UIEntryRendererEnum;
import uk.co.jackoftradesltd.frontend.entries.enums.UIEntrySignEnum;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.assembler.UIEntryRendererAssembler;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader.UIEntryRendererReader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end tests for the migrated UIEntryRenderer pipeline: text file → ANTLR lexer/parser →
 * {@link UIEntryRendererReader} → {@link UIEntryRendererAssembler}
 * → resolved {@link UIEntryRenderer} domain objects, wrapped in a {@link ParseResult}.
 *
 * <p>These drive real fixtures through the whole chain, so they exercise both ways a load stops:
 * <ul>
 *   <li>grammar/lex errors, caught by {@code ParseErrors} and thrown as a
 *       {@code ParseCancellationException} (a record missing a mandatory field);</li>
 *   <li>assembler refusals, thrown as a {@code DataFileParseException} (unknown {@code code},
 *       invalid {@code sign}).</li>
 * </ul>
 * The several-failures test confirms the first bad record stops the load and names its line, and
 * nothing after it is reached.
 *
 * <p>Test class UIEntryRendererReaderTest coded before 261105, updated on 261105 for the removal of
 * the soft-error path, on 261227 for {@code parse}, a missing file and an empty file, and on 270102
 * for the line a bad record names, what C does with an unknown {@code code}, the palette and
 * {@code ndigit:} text that only C takes, a directive written twice in one block, a repeated
 * name with {@code code:} in every block, every field of the shipped records and the line endings.
 *
 * @author Rowan Crowther
 */
class UIEntryRendererReaderTest {

    private static final String REAL_FILE = "lib/gamedata/ui_entry_renderer.txt";

    /**
     * A code whose value/label/symbol/digit/sign defaults are all distinct.
     */
    private static final UIEntryRendererEnum FLAG =
            UIEntryRendererEnum.UI_ENTRY_RENDERER_COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX;

    @TempDir
    Path tempDir;

    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    // ---- happy path -------------------------------------------------------------------------

    @Test
    void cleanLoadOfTheRealFileResolvesAllRenderers() throws IOException {
        ParseResult<UIEntryRenderer> result = new UIEntryRendererReader().parseWithResults(REAL_FILE);

        assertEquals(5, result.items().size());

        // First renderer omits ndigit/sign -> both default from the resolved code.
        UIEntryRendererEnum firstCode = UIEntryRendererEnum.UI_ENTRY_RENDERER_COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX;
        UIEntryRenderer first = result.items().get(0);
        assertEquals("char_screen1_resist_renderer", first.getName());
        assertEquals(firstCode, first.getCode());
        assertEquals("wwwwwwGGGrrGGGwGrGwwrwWWWWWWGGGrrGGGWGrGWWrW", first.getColours());
        assertEquals(OptionalInt.of(firstCode.getDefaultDigits()), first.getnDigit());
        assertEquals(firstCode.getDefaultEntrySign(), first.getUIEntrySign());

        // Last renderer is the only one that sets ndigit and sign explicitly.
        UIEntryRenderer last = result.items().get(4);
        assertEquals("char_screen1_stat_mod_renderer", last.getName());
        assertEquals(UIEntryRendererEnum.UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_BOOL_AUX, last.getCode());
        assertEquals(OptionalInt.of(1), last.getnDigit());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, last.getUIEntrySign());
    }

    /**
     * Every field of every shipped record, in the order C's {@code parse_renderer_name} appends them.
     * Each palette in the shipped file is as long as its backend's default in
     * {@code list-ui-entry-renderers.h}, so {@code augment_colors} and {@code augment_symbols} change
     * none of them. The first four records set no {@code ndigit:} or {@code sign:} and take the
     * backend's 0 and {@code NO_SIGN}.
     *
     * <p>Function everyShippedRendererLoadsAsCLeavesIt coded on 270102, commented in full on 270102.
     */
    @Test
    void everyShippedRendererLoadsAsCLeavesIt() throws IOException {
        // name, code, colours, label colours, symbols, digits
        String[][] rows = {
                {"char_screen1_resist_renderer", "COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX",
                        "wwwwwwGGGrrGGGwGrGwwrwWWWWWWGGGrrGGGWGrGWWrW", "swBrgwBrwBwBr", "?..+-*!^.=.%%%~!=%~+=~", "0"},
                {"char_screen1_flag_renderer", "COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX",
                        "wwwwGWWWWG", "swBw", "?..+!", "0"},
                {"char_screen1_flag_with_cancel_renderer", "COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX",
                        "wwwwwGwwGGwWWWWWGWWGGW", "swwwwBw", "?..+-!+-=.-", "0"},
                {"char_screen1_numeric_as_sign_renderer", "NUMERIC_AS_SIGN_RENDERER_WITH_COMBINED_AUX",
                        "wwwGowGowGoWWWGoWGoWGo", "swwwBBBrrr", "?....+!+--=", "0"},
                {"char_screen1_stat_mod_renderer", "NUMERIC_RENDERER_WITH_BOOL_AUX",
                        "sdsgGgrRsdsgGgrR", "wwwwwww", "? .s*=", "1"},
        };

        List<UIEntryRenderer> items = new UIEntryRendererReader().parseWithResults(REAL_FILE).items();

        assertEquals(rows.length, items.size());
        for (int i = 0; i < rows.length; i++) {
            String[] row = rows[i];
            UIEntryRenderer u = items.get(i);
            assertEquals(row[0], u.getName());
            assertEquals(UIEntryRendererEnum.valueOf("UI_ENTRY_RENDERER_" + row[1]), u.getCode(), row[0]);
            assertEquals(row[2], u.getColours(), row[0]);
            assertEquals(row[3], u.getLabelColours(), row[0]);
            assertEquals(row[4], u.getSymbols(), row[0]);
            assertEquals(OptionalInt.of(Integer.parseInt(row[5])), u.getnDigit(), row[0]);
            assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, u.getUIEntrySign(), row[0]);
        }
    }

    /**
     * C's {@code file_getl} ({@code z-file.c}) ends a line at {@code \n}, {@code \r\n} or a lone
     * {@code \r}, and returns a last line that has no ending, so each of these files holds the same
     * record.
     *
     * <p>Function everyLineEndingCTakesLoadsTheSameRecord coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void everyLineEndingCTakesLoadsTheSameRecord() throws IOException {
        for (String end : List.of("\n", "\r\n", "\r")) {
            for (String last : List.of(end, "")) {
                String path = tempFile("endings.txt", String.join(end,
                        "name:x", "code:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX", "colors:GG",
                        "labelcolors:BB", "symbols:XY", "ndigit:2", "sign:ALWAYS_SIGN") + last);
                String what = (end + "|" + last).replace("\r", "CR").replace("\n", "LF");

                List<UIEntryRenderer> items = new UIEntryRendererReader().parseWithResults(path).items();

                assertEquals(1, items.size(), what);
                UIEntryRenderer u = items.get(0);
                assertEquals("x", u.getName(), what);
                assertEquals(FLAG, u.getCode(), what);
                assertEquals("GGwwGWWWWG", u.getColours(), what);
                assertEquals("BBBw", u.getLabelColours(), what);
                assertEquals("XY.+!", u.getSymbols(), what);
                assertEquals(OptionalInt.of(2), u.getnDigit(), what);
                assertEquals(UIEntrySignEnum.UI_ENTRY_ALWAYS_SIGN, u.getUIEntrySign(), what);
            }
        }
    }

    @Test
    void omittedColourFieldsDefaultThroughTheWholePipeline() throws IOException {
        // Only the two mandatory fields; the loosened grammar accepts this, and every optional
        // field must fall back to the resolved code's backend default (decision (b), end-to-end).
        String path = tempFile("defaults.txt",
                "name:only_mandatory\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\n");

        ParseResult<UIEntryRenderer> result = new UIEntryRendererReader().parseWithResults(path);

        assertEquals(1, result.items().size());
        UIEntryRenderer u = result.items().get(0);
        assertEquals(FLAG, u.getCode());
        assertEquals(FLAG.getDefaultColours(), u.getColours());
        assertEquals(FLAG.getDefaultLabelColours(), u.getLabelColours());
        assertEquals(FLAG.getDefaultSymbols(), u.getSymbols());
        assertEquals(OptionalInt.of(FLAG.getDefaultDigits()), u.getnDigit());
        assertEquals(FLAG.getDefaultEntrySign(), u.getUIEntrySign());
    }

    // ---- assembler refusals ------------------------------------------------------------------

    @Test
    void unknownCodeIsFatal() throws IOException {
        // C crashes here: lookup_backend_by_name passes the NULL that ends backend_names to strcmp.
        // The pin is anUnknownCodeIsRefusedHereWhereCCrashes in UIEntryRendererAssemblerTest.
        String path = tempFile("bad-code.txt",
                "name:x\ncode:NOTACODE\n");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new UIEntryRendererReader().parseWithResults(path));

        assertTrue(e.getMessage().contains("illegal code value") && e.getMessage().contains("NOTACODE"),
                e::getMessage);
    }

    @Test
    void invalidSignIsFatal() throws IOException {
        // C: parse_renderer_sign accepts only NO_SIGN, ALWAYS_SIGN and NEGATIVE_SIGN.
        for (String bad : List.of("BOGUS", "SIGN_DEFAULT")) {
            String path = tempFile("bad-sign-" + bad + ".txt",
                    "name:x\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\nsign:" + bad + "\n");

            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> new UIEntryRendererReader().parseWithResults(path), bad);

            assertTrue(e.getMessage().contains("illegal") && e.getMessage().contains("sign")
                    && e.getMessage().contains(bad), e::getMessage);
        }
    }

    // ---- grammar errors -----------------------------------------------------------------------

    /**
     * C leaves the {@code backend} of a record with no {@code code:} unset and
     * {@code finish_parse_ui_entry_renderer} skips it, so the record loads. The grammar here needs the
     * line. Parked, in {@code docs/Parked.md}.
     *
     * <p>Function aRecordWithNoCodeIsRefusedHereWhereCLoadsIt coded before 261227, renamed from
     * recordMissingMandatoryCodeFailsClosed and commented in full on 261227.
     */
    @Test
    void aRecordWithNoCodeIsRefusedHereWhereCLoadsIt() throws IOException {
        String path = tempFile("no-code.txt",
                "name:x\ncolors:w\n");

        assertThrows(ParseCancellationException.class, () -> new UIEntryRendererReader().parseWithResults(path));
    }

    /**
     * Each {@code parse_renderer_*} callback in C overwrites what an earlier line of the same block
     * set, so the last line wins and the record loads. Rule {@code uiEntry} in
     * {@code UIEntryRendererGrammar.g4} takes each directive once at most, so the second is a syntax
     * error. The block is checked with the line given once first, so only the repeat can be at fault.
     * Parked, in {@code docs/Parked.md}.
     *
     * <p>Function aDirectiveWrittenTwiceIsRefusedHereWhereCKeepsTheLast coded on 270102, commented in
     * full on 270102.
     */
    @Test
    void aDirectiveWrittenTwiceIsRefusedHereWhereCKeepsTheLast() throws IOException {
        String header = "name:x\n";
        String code = "code:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\n";

        for (String[] pair : new String[][]{
                {"code:NUMERIC_RENDERER_WITH_BOOL_AUX\n", code},
                {code + "colors:ww\n", "colors:rr\n"},
                {code + "labelcolors:ww\n", "labelcolors:rr\n"},
                {code + "symbols:ab\n", "symbols:cd\n"},
                {code + "ndigit:1\n", "ndigit:2\n"},
                {code + "sign:NO_SIGN\n", "sign:ALWAYS_SIGN\n"}}) {
            String once = tempFile("once.txt", header + pair[0]);
            String twice = tempFile("twice.txt", header + pair[0] + pair[1]);

            assertEquals(1, new UIEntryRendererReader().parseWithResults(once).items().size(), pair[0]);
            assertThrows(ParseCancellationException.class,
                    () -> new UIEntryRendererReader().parseWithResults(twice), pair[1]);
        }
    }

    // ---- palette and number text the lexer does not take (parked, in docs/Parked.md) ------------

    private void assertRefusedByTheGrammar(String directive) throws IOException {
        String path = tempFile("refused.txt",
                "name:x\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\n" + directive + "\n");

        assertThrows(ParseCancellationException.class,
                () -> new UIEntryRendererReader().parseWithResults(path), directive);
    }

    /**
     * C reads {@code colors:} and {@code labelcolors:} as {@code str}, so any text loads, and
     * {@code color_char_to_attr} ({@code z-color.c}) makes a space dark and an unknown letter white.
     * {@code COLOURCHARS} in {@code UIEntryRendererLexer.g4} takes only the 28 colour letters, so each
     * of these stops the load. Parked, in {@code docs/Parked.md}.
     *
     * <p>Function aPaletteWithANonColourCharacterIsRefusedHereWhereCLoadsIt coded on 270102,
     * commented in full on 270102.
     */
    @Test
    void aPaletteWithANonColourCharacterIsRefusedHereWhereCLoadsIt() throws IOException {
        for (String palette : List.of("wwxw", "ww w", " ww", "w1")) {
            assertRefusedByTheGrammar("colors:" + palette);
            assertRefusedByTheGrammar("labelcolors:" + palette);
        }
    }

    /**
     * C keeps a blank at the end of a palette as one more colour, dark, so {@code colors:ww} with a
     * space after it gives three colours. The lexer drops the blank, so the third colour here is the
     * backend's default. Parked, in {@code docs/Parked.md}.
     *
     * <p>Function aBlankAfterAPaletteIsDroppedHereWhereCReadsItAsDark coded on 270102, commented in
     * full on 270102.
     */
    @Test
    void aBlankAfterAPaletteIsDroppedHereWhereCReadsItAsDark() throws IOException {
        String path = tempFile("trailing.txt",
                "name:x\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\ncolors:rr \n");

        UIEntryRenderer u = new UIEntryRendererReader().parseWithResults(path).items().get(0);
        assertEquals("rrwwGWWWWG", u.getColours());   // C: red, red, dark, then "wGWWWWG"
    }

    /**
     * C reads {@code ndigit:} with {@code strtol} in base 0, so these are 2, 3 and 3.
     * {@code INTEGER} in {@code UIEntryRendererLexer.g4} is decimal digits with an optional minus, so
     * each stops the load. Parked, in {@code docs/Parked.md}.
     *
     * <p>Function aHexSignedOrTrailedNdigitIsRefusedHereWhereCReadsIt coded on 270102, commented in
     * full on 270102.
     */
    @Test
    void aHexSignedOrTrailedNdigitIsRefusedHereWhereCReadsIt() throws IOException {
        for (String number : List.of("0x2", "+3", "3x"))
            assertRefusedByTheGrammar("ndigit:" + number);
    }

    // ---- reader plumbing ---------------------------------------------------------------------

    @Test
    void missingFileIsAnIOException() {
        String path = tempDir.resolve("does-not-exist.txt").toString();

        assertThrows(IOException.class, () -> new UIEntryRendererReader().parseWithResults(path));
    }

    // ---- several distinct failures at once ---------------------------------------------------

    @Test
    void theFirstBadRecordStopsTheLoadAndNamesItsLine() throws IOException {
        // Soft errors were made fatal: the NOTACODE record is the first failure, so the load
        // stops there and nothing after it (the BOGUS sign) is reached. The line named is that
        // record's name: line, line 3.
        String path = tempFile("mixed.txt", String.join("\n",
                "name:good_first",
                "code:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX",
                "name:bad_code",
                "code:NOTACODE",
                "name:bad_sign",
                "code:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX",
                "sign:BOGUS",
                "name:good_last",
                "code:NUMERIC_RENDERER_WITH_BOOL_AUX",
                ""));

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new UIEntryRendererReader().parseWithResults(path));

        assertTrue(e.getMessage().contains("NOTACODE"), e::getMessage);
        assertTrue(e.getMessage().contains("line: 3 of file: " + path), e::getMessage);
        assertFalse(e.getMessage().contains("BOGUS"), e::getMessage);
    }

    // ---- palette top-up and cap (C: augment_colors, augment_symbols, MAX_PALETTE) ------------

    /**
     * Header for a one-record file bound to the flag backend, whose defaults in C's
     * {@code list-ui-entry-renderers.h} are colours {@code wwwwGWWWWG}, label colours
     * {@code swBw}, symbols {@code ?..+!}, 0 digits and no sign.
     */
    private static final String FLAG_HEADER =
            "name:x\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\n";

    private UIEntryRenderer loadOne(String body) throws IOException {
        ParseResult<UIEntryRenderer> result = new UIEntryRendererReader()
                .parseWithResults(tempFile("one.txt", FLAG_HEADER + body));
        assertEquals(1, result.items().size());
        return result.items().get(0);
    }

    @Test
    void shortColoursAreToppedUpFromTheBackendDefaultAtTheSameIndex() throws IOException {
        // augment_colors keeps the two file entries and copies default[2..] after them.
        assertEquals("GGwwGWWWWG", loadOne("colors:GG\n").getColours());
    }

    @Test
    void shortLabelColoursAreToppedUpFromTheBackendDefaultAtTheSameIndex() throws IOException {
        assertEquals("BBBw", loadOne("labelcolors:BB\n").getLabelColours());
    }

    @Test
    void shortSymbolsAreToppedUpFromTheBackendDefaultAtTheSameIndex() throws IOException {
        // augment_symbols: "XY" then default[2..] = ".+!".
        assertEquals("XY.+!", loadOne("symbols:XY\n").getSymbols());
    }

    @Test
    void aPaletteEqualToTheDefaultLengthIsUnchanged() throws IOException {
        UIEntryRenderer u = loadOne("colors:GGGGGGGGGG\nlabelcolors:BBBB\nsymbols:abcde\n");
        assertEquals("GGGGGGGGGG", u.getColours());
        assertEquals("BBBB", u.getLabelColours());
        assertEquals("abcde", u.getSymbols());
    }

    @Test
    void aPaletteLongerThanTheDefaultIsKeptWhole() throws IOException {
        // augment_* only act when the file's palette is shorter than the default.
        UIEntryRenderer u = loadOne("colors:wwwwGWWWWGw\nlabelcolors:swBwwww\nsymbols:?..+!abc\n");
        assertEquals("wwwwGWWWWGw", u.getColours());
        assertEquals("swBwwww", u.getLabelColours());
        assertEquals("?..+!abc", u.getSymbols());
    }

    @Test
    void palettesAreCappedAtSixtyFourEntries() throws IOException {
        // MAX_PALETTE is 64 in ui-entry-renderers.c.
        UIEntryRenderer u = loadOne("colors:" + "w".repeat(70) + "\nlabelcolors:" + "s".repeat(70)
                + "\nsymbols:" + "a".repeat(70) + "\n");
        assertEquals("w".repeat(64), u.getColours());
        assertEquals("s".repeat(64), u.getLabelColours());
        assertEquals("a".repeat(64), u.getSymbols());
    }

    // ---- ndigit and sign (C: parse_renderer_ndigit, parse_renderer_sign) ---------------------

    @Test
    void explicitNdigitBelowOneIsRejectedButABackendDefaultOfZeroIsNot() throws IOException {
        // C checks ndigit < 1 only on the explicit directive; the flag backend's default of 0 is fine.
        assertEquals(OptionalInt.of(0), loadOne("").getnDigit());

        for (String bad : List.of("0", "-3")) {
            String path = tempFile("nd" + bad + ".txt", FLAG_HEADER + "ndigit:" + bad + "\n");
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> new UIEntryRendererReader().parseWithResults(path), "ndigit:" + bad);
            assertTrue(e.getMessage().contains("number of digits") && e.getMessage().contains(bad), e::getMessage);
        }
    }

    @Test
    void explicitNdigitIsStoredAndOverridesTheBackendDefault() throws IOException {
        assertEquals(OptionalInt.of(1), loadOne("ndigit:1\n").getnDigit());
        assertEquals(OptionalInt.of(7), loadOne("ndigit:7\n").getnDigit());
    }

    @Test
    void everySignNameResolvesToItsEnumValue() throws IOException {
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, loadOne("sign:NO_SIGN\n").getUIEntrySign());
        assertEquals(UIEntrySignEnum.UI_ENTRY_ALWAYS_SIGN, loadOne("sign:ALWAYS_SIGN\n").getUIEntrySign());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NEGATIVE_SIGN, loadOne("sign:NEGATIVE_SIGN\n").getUIEntrySign());
    }

    // ---- backend defaults (C: list-ui-entry-renderers.h) -------------------------------------

    @Test
    void everyBackendDefaultsFromTheCHeaderWhenOnlyNameAndCodeAreGiven() throws IOException {
        // code, colours, label colours, symbols, digits - copied from list-ui-entry-renderers.h.
        String[][] rows = {
                {"COMPACT_RESIST_RENDERER_WITH_COMBINED_AUX",
                        "wwwwwwGGGrrGGGwGrGwwrwWWWWWWGGGrrGGGWGrGWWrW", "swBrgwBrwBwBr", "?..+-*!^.=.%%%~!=%~+=~", "0"},
                {"COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX", "wwwwGWWWWG", "swBw", "?..+!", "0"},
                {"COMPACT_FLAG_WITH_CANCEL_RENDERER_WITH_COMBINED_AUX",
                        "wwwwwGwwGGwWWWWWGWWGGW", "swwwwBw", "?..+-!+-=.-", "0"},
                {"NUMERIC_AS_SIGN_RENDERER_WITH_COMBINED_AUX",
                        "wwwGowGowGoWWWGoWGoWGo", "swwwBBBrrr", "?....+!+--=", "0"},
                {"NUMERIC_RENDERER_WITH_COMBINED_AUX",
                        "wwwboBbPrRowwwboBbPrRo", "swwwBBBrrr", "?0000+-", "1"},
                {"NUMERIC_RENDERER_WITH_BOOL_AUX", "wdsgGgrRwdsgGgrR", "wwwwwww", "? .s*=", "1"},
        };
        for (String[] row : rows) {
            String path = tempFile(row[0] + ".txt", "name:x\ncode:" + row[0] + "\n");
            ParseResult<UIEntryRenderer> result = new UIEntryRendererReader().parseWithResults(path);
            UIEntryRenderer u = result.items().get(0);
            assertEquals(row[1], u.getColours(), row[0]);
            assertEquals(row[2], u.getLabelColours(), row[0]);
            assertEquals(row[3], u.getSymbols(), row[0]);
            assertEquals(OptionalInt.of(Integer.parseInt(row[4])), u.getnDigit(), row[0]);
            assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, u.getUIEntrySign(), row[0]);
        }
    }

    @Test
    void codeNoneIsRejectedAsAnUnknownBackend() throws IOException {
        // NONE is not in list-ui-entry-renderers.h, so C crashes on it as on any unknown name.
        String path = tempFile("none.txt", "name:x\ncode:NONE\n");

        assertThrows(DataFileParseException.class, () -> new UIEntryRendererReader().parseWithResults(path));
    }

    /**
     * C's {@code parse_file} returns 0 for a file with no records and
     * {@code finish_parse_ui_entry_renderer} loops over none, so the load succeeds.
     *
     * <p>Function anEmptyFileLoadsNothingAsInC coded on 261227, commented in full on 261227.
     */
    @Test
    void anEmptyFileLoadsNothingAsInC() throws IOException {
        assertTrue(new UIEntryRendererReader().parseWithResults(tempFile("empty.txt", "")).items().isEmpty());
    }

    /**
     * C's {@code parse_renderer_name} reopens the renderer that already has the name, so the third
     * block here changes the first renderer and adds none. {@code finish_parse_ui_entry_renderer}
     * then pads the palette the first block gave from the backend the third block set, whose default
     * colours in {@code list-ui-entry-renderers.h} are {@code wdsgGgrRwdsgGgrR}. Every block has a
     * {@code code:}, as the grammar needs one; {@link #aRepeatedNameMergesIntoOneRendererFieldByField}
     * is the case without.
     *
     * <p>Function aRepeatedNameWithACodeInEveryBlockMergesAsInC coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void aRepeatedNameWithACodeInEveryBlockMergesAsInC() throws IOException {
        String path = tempFile("repeat.txt", """
                name:a
                code:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX
                colors:GG
                ndigit:2
                name:b
                code:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX
                name:a
                code:NUMERIC_RENDERER_WITH_BOOL_AUX
                sign:ALWAYS_SIGN
                """);

        List<UIEntryRenderer> items = new UIEntryRendererReader().parseWithResults(path).items();

        assertEquals(List.of("a", "b"), items.stream().map(UIEntryRenderer::getName).toList());
        UIEntryRenderer a = items.get(0);
        assertEquals(UIEntryRendererEnum.UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_BOOL_AUX, a.getCode());
        assertEquals("GGsgGgrRwdsgGgrR", a.getColours());
        assertEquals(OptionalInt.of(2), a.getnDigit());
        assertEquals(UIEntrySignEnum.UI_ENTRY_ALWAYS_SIGN, a.getUIEntrySign());
    }

    // ---- known divergences from C, parked (docs/Parked.md) -----------------------------------
    // Each pins what C does; disabled until the port catches up, so the gap stays visible.

    @Test
    @Disabled("Known divergence: the grammar fixes the directive order; C accepts any order")
    void directivesAfterNameMayComeInAnyOrder() throws IOException {
        String path = tempFile("order.txt",
                "name:x\nsymbols:?\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\ncolors:GG\n");

        ParseResult<UIEntryRenderer> result = new UIEntryRendererReader().parseWithResults(path);

        assertEquals("GGwwGWWWWG", result.items().get(0).getColours());
    }

    @Test
    @Disabled("Known divergence: combine, units and combined-renderer are not in the grammar or the parse record")
    void combineUnitsAndCombinedRendererDirectivesAreAccepted() throws IOException {
        String path = tempFile("extras.txt",
                "name:x\ncode:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\n"
                        + "combine:ADD\nunits:%\ncombined-renderer:x\n");

        ParseResult<UIEntryRenderer> result = new UIEntryRendererReader().parseWithResults(path);

        assertEquals(1, result.items().size());
    }

    @Test
    @Disabled("Known divergence: the grammar needs a code: line in the second block; C and the assembler merge without one")
    void aRepeatedNameMergesIntoOneRendererFieldByField() throws IOException {
        // parse_renderer_name reopens the existing renderer, so the second block only overrides sign.
        String path = tempFile("merge.txt", "name:foo\ncode:NUMERIC_RENDERER_WITH_BOOL_AUX\n"
                + "ndigit:2\nname:foo\nsign:NO_SIGN\n");

        ParseResult<UIEntryRenderer> result = new UIEntryRendererReader().parseWithResults(path);

        assertEquals(1, result.items().size());
        UIEntryRenderer u = result.items().get(0);
        assertEquals(UIEntryRendererEnum.UI_ENTRY_RENDERER_NUMERIC_RENDERER_WITH_BOOL_AUX, u.getCode());
        assertEquals(OptionalInt.of(2), u.getnDigit());
        assertEquals(UIEntrySignEnum.UI_ENTRY_NO_SIGN, u.getUIEntrySign());
    }

    // ---- lines that are not records -----------------------------------------------------------

    /**
     * C's {@code parser_parse} ({@code parser.c}) passes over blank lines and {@code #} lines, so a
     * file of nothing else is as clean as an empty one.
     *
     * <p>Function aFileOfCommentsAndBlankLinesLoadsNothing coded on 261227, commented in full on
     * 261227.
     */
    @Test
    void aFileOfCommentsAndBlankLinesLoadsNothing() throws IOException {
        String path = tempFile("comments.txt", "# a comment\n\n# another\n\n");

        assertTrue(new UIEntryRendererReader().parseWithResults(path).items().isEmpty());
    }

    /**
     * A directive with no {@code name:} above it. C's {@code parse_renderer_code} returns
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER}, which ends the load.
     *
     * <p>Function aDirectiveBeforeAnyNameStopsTheLoad coded on 261227, commented in full on 261227.
     */
    @Test
    void aDirectiveBeforeAnyNameStopsTheLoad() throws IOException {
        String path = tempFile("headless.txt", "code:COMPACT_FLAG_RENDERER_WITH_COMBINED_AUX\n");

        assertThrows(ParseCancellationException.class,
                () -> new UIEntryRendererReader().parseWithResults(path));
    }
}
