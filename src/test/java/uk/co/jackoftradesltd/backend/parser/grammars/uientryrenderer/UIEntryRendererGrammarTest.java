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

package uk.co.jackoftradesltd.backend.parser.grammars.uientryrenderer;

import org.antlr.v4.runtime.*;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.antlr4.uientryrenderer.UIEntryRendererGrammar;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.antlr4.uientryrenderer.UIEntryRendererLexer;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.assembler.UIEntryRendererParseRecord;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the generated {@link UIEntryRendererGrammar} parser (grammar-track step 8, parser
 * half; paired with {@link UIEntryRendererLexer}).
 *
 * <p>Class UIEntryRendererGrammarTest coded before 261104, updated on 261104 once the
 * {@code record-count:} header was removed, on 261227 once the grammar built
 * {@code UIEntryRendererParseRecord}s itself, and on 270102 once {@code lineNumber} became an
 * {@code int}.
 *
 * @author Rowan Crowther
 */
class UIEntryRendererGrammarTest {

    /**
     * Collects syntax errors raised during a parse.
     */
    private static final class Errors extends BaseErrorListener {
        final List<String> messages = new ArrayList<>();

        @Override
        public void syntaxError(Recognizer<?, ?> r, Object sym, int line, int pos,
                                String msg, RecognitionException e) {
            messages.add(line + ":" + pos + " " + msg);
        }
    }

    private UIEntryRendererGrammar parser(String src, Errors errors) {
        UIEntryRendererLexer lexer = new UIEntryRendererLexer(CharStreams.fromString(src));
        UIEntryRendererGrammar parser = new UIEntryRendererGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);
        return parser;
    }

    @Test
    void fullRecordKeepsEveryFieldVerbatimAndAppendsLineNumber() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:foo\ncode:BAR\ncolors:wG\nlabelcolors:sr\n"
                        + "symbols:?.+\nndigit:1\nsign:NO_SIGN\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(1, ctx.renderers.size());
        // lineNumber, name, code, colours, labelColours, symbols, nDigits, sign; name: is on source line 1.
        assertEquals(
                new UIEntryRendererParseRecord(1, "foo", "BAR", "wG", "sr", "?.+", "1", "NO_SIGN"),
                ctx.renderers.get(0));
    }

    @Test
    void absentNdigitAndSignAreEmptyStrings() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:foo\ncode:BAR\ncolors:wG\nlabelcolors:sr\nsymbols:?.+\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(
                new UIEntryRendererParseRecord(1, "foo", "BAR", "wG", "sr", "?.+", "", ""),
                ctx.renderers.get(0));
    }

    @Test
    void digitBearingFlagIsKeptVerbatim() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:foo\ncode:FOO_2\ncolors:wG\nlabelcolors:sr\nsymbols:?.+\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals("FOO_2", ctx.renderers.get(0).code());
    }

    @Test
    void lineNumbersSurviveSkippedComments() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:a\ncode:A\ncolors:w\nlabelcolors:s\nsymbols:?\n"
                        + "# a comment line\n"
                        + "name:b\ncode:B\ncolors:G\nlabelcolors:r\nsymbols:.\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        // First name: on line 1; second on line 7 (the comment on line 6 is skipped but still counted).
        assertEquals(1, ctx.renderers.get(0).lineNumber());
        assertEquals(7, ctx.renderers.get(1).lineNumber());
    }

    @Test
    void recordWithOnlyNameAndCodeParsesWithEveryOptionalFieldEmpty() {
        // colors/labelcolors/symbols/ndigit/sign are all optional (grammar decision (b)):
        // the assembler defaults each absent field from the resolved code, so a record that
        // supplies only the two mandatory fields (name, code) parses cleanly, with all five
        // optionals surfaced as empty strings.
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:foo\ncode:BAR\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(1, ctx.renderers.size());
        // lineNumber, name, code, colours, labelColours, symbols, nDigits, sign; name: is on source line 1.
        assertEquals(
                new UIEntryRendererParseRecord(1, "foo", "BAR", "", "", "", "", ""),
                ctx.renderers.get(0));
    }

    @Test
    void recordMissingAMandatoryFieldIsAParseError() {
        // code: is mandatory (unlike the optional colour/symbol fields), so a record that
        // supplies only name: cannot complete the mandatory name->code sequence.
        Errors errors = new Errors();
        parser("name:foo\n", errors).file();

        assertFalse(errors.messages.isEmpty(), "a record missing the mandatory code: field must not parse");
    }

    /**
     * Two records are collected in file order, each carrying the line of its {@code name:}.
     *
     * <p>Function multipleRecordsAreCollectedInOrder coded on 261104, commented in full on 261104.
     * It replaces recordCountIsCapturedAndMultipleRecordsAreCollectedInOrder, whose
     * {@code record-count:} half went with the header.
     */
    @Test
    void multipleRecordsAreCollectedInOrder() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:a\ncode:A\ncolors:w\nlabelcolors:s\nsymbols:?\n"
                        + "name:b\ncode:B\ncolors:G\nlabelcolors:r\nsymbols:.\n",
                errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(2, ctx.renderers.size());
        assertEquals("a", ctx.renderers.get(0).name());
        assertEquals("b", ctx.renderers.get(1).name());
        // First name: on line 1, second on line 6 (five directives per record).
        assertEquals(1, ctx.renderers.get(0).lineNumber());
        assertEquals(6, ctx.renderers.get(1).lineNumber());
    }

    /**
     * Each optional line fills its own component and no other, as each {@code parse_renderer_*}
     * callback in {@code ui-entry-renderers.c} writes its own field.
     *
     * <p>Function anOptionalLineAloneFillsOnlyItsOwnComponent coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void anOptionalLineAloneFillsOnlyItsOwnComponent() {
        assertOnlyRecord("colors:wG\n",
                new UIEntryRendererParseRecord(1, "foo", "BAR", "wG", "", "", "", ""));
        assertOnlyRecord("labelcolors:sr\n",
                new UIEntryRendererParseRecord(1, "foo", "BAR", "", "sr", "", "", ""));
        assertOnlyRecord("symbols:?.+\n",
                new UIEntryRendererParseRecord(1, "foo", "BAR", "", "", "?.+", "", ""));
        assertOnlyRecord("ndigit:3\n",
                new UIEntryRendererParseRecord(1, "foo", "BAR", "", "", "", "3", ""));
        assertOnlyRecord("sign:ALWAYS_SIGN\n",
                new UIEntryRendererParseRecord(1, "foo", "BAR", "", "", "", "", "ALWAYS_SIGN"));
    }

    /**
     * C reads {@code name:} and {@code symbols:} as {@code str} fields, which take the rest of the
     * line: capitals, inner spaces, {@code #} and {@code :} are all part of the value.
     *
     * <p>Function textValuesTakeTheRestOfTheLine coded on 270102, commented in full on 270102.
     */
    @Test
    void textValuesTakeTheRestOfTheLine() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:Foo bar:#2\ncode:BAR\nsymbols:?# :.\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(
                new UIEntryRendererParseRecord(1, "Foo bar:#2", "BAR", "", "", "?# :.", "", ""),
                ctx.renderers.get(0));
    }

    /**
     * The line number is that of the {@code name:} line, counting the comment and blank lines above
     * it, as C's parser counts every line of the file.
     *
     * <p>Function lineNumberIsTheNameLineAfterLeadingCommentsAndBlanks coded on 270102, commented
     * in full on 270102.
     */
    @Test
    void lineNumberIsTheNameLineAfterLeadingCommentsAndBlanks() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "# header\n\n# more\n\nname:foo\n\ncode:BAR\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(5, ctx.renderers.get(0).lineNumber());
    }

    /**
     * A repeated name gives a second record holding only what its own block says. The merge that
     * C's {@code parse_renderer_name} does is left to the assembler.
     *
     * <p>Function aRepeatedNameGivesASecondUnmergedRecord coded on 270102, commented in full on
     * 270102.
     */
    @Test
    void aRepeatedNameGivesASecondUnmergedRecord() {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:a\ncode:A\ncolors:w\nname:a\ncode:B\n", errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(List.of(
                        new UIEntryRendererParseRecord(1, "a", "A", "w", "", "", "", ""),
                        new UIEntryRendererParseRecord(4, "a", "B", "", "", "", "", "")),
                ctx.renderers);
    }

    /**
     * Parses one block of {@code name:foo}, {@code code:BAR} and the given line, and checks the
     * single record it gives.
     *
     * <p>Function assertOnlyRecord coded on 270102, commented in full on 270102.
     *
     * @param optionalLine the line that follows {@code code:}, with its line end
     * @param expected     the record the block should give
     */
    private void assertOnlyRecord(String optionalLine, UIEntryRendererParseRecord expected) {
        Errors errors = new Errors();
        UIEntryRendererGrammar.FileContext ctx = parser(
                "name:foo\ncode:BAR\n" + optionalLine, errors).file();

        assertTrue(errors.messages.isEmpty(), () -> "unexpected errors: " + errors.messages);
        assertEquals(List.of(expected), ctx.renderers);
    }
}
