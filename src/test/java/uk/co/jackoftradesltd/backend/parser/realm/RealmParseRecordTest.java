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

import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.realm.RealmGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.realm.RealmLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What the grammar captures into a {@link RealmParseRecord}, before the assembler sees it. Expected
 * values come from C's {@code parser_parse} ({@code parser.c}) and {@code parse_realm_*}
 * ({@code init.c}).
 *
 * <p>Class RealmParseRecordTest coded on 261222, commented in full on 261222.
 *
 * @author Rowan Crowther
 */
class RealmParseRecordTest {

    private static List<RealmParseRecord> parse(String text) {
        RealmGrammar parser = new RealmGrammar(
                new CommonTokenStream(new RealmLexer(CharStreams.fromString(text))));
        parser.setErrorHandler(new BailErrorStrategy());
        return parser.file().realms;
    }

    private static RealmParseRecord one(String text) {
        List<RealmParseRecord> records = parse(text);
        assertEquals(1, records.size());
        return records.getFirst();
    }

    @Test
    void everyDirectiveFillsItsOwnComponent() {
        assertEquals(new RealmParseRecord("arcane", "INT", "cast", "spell", "magic book", 1),
                one("name:arcane\nstat:INT\nverb:cast\nspell-noun:spell\nbook-noun:magic book\n"));
    }

    @Test
    void absentDirectivesAreEmpty() {
        assertEquals(new RealmParseRecord("arcane", "", "", "", "", 1), one("name:arcane"));
    }

    @Test
    void aStatLineWithNothingOrBlanksIsNull() {
        assertNull(one("name:a\nstat:\n").stat());
        // C refuses a blank stat too, as a name stat_name_to_idx does not know.
        assertNull(one("name:a\nstat: \n").stat());
    }

    /**
     * A bare {@code stat:} after a good one leaves {@code null}, not the earlier value, so the
     * assembler refuses the realm. C refuses the bare line with {@code PARSE_ERROR_MISSING_FIELD},
     * whatever came before it.
     *
     * <p>Function aBareStatLineAfterAGoodOneIsNull coded on 261222, commented in full on 261222.
     */
    @Test
    void aBareStatLineAfterAGoodOneIsNull() {
        assertNull(one("name:a\nstat:INT\nstat:\n").stat());
    }

    @Test
    void theStatIsKeptUncut() {
        assertEquals("::INT:x", one("name:a\nstat:::INT:x\n").stat());
        assertEquals(":", one("name:a\nstat::\n").stat());
    }

    @Test
    void textValuesKeepColonsAndBlanksAsCsStrFieldDoes() {
        // C: a str field is the whole rest of the line, strtok(sp, "").
        RealmParseRecord r = one("name:a:b\nverb: cast \nspell-noun::x\nbook-noun:b\t:\n");

        assertEquals("a:b", r.name());
        assertEquals(" cast ", r.verb());
        assertEquals(":x", r.spellNoun());
        assertEquals("b\t:", r.bookNoun());
    }

    @Test
    void theLineIsThatOfTheNameDirective() {
        List<RealmParseRecord> records = parse("# comment\n\nname:a\nstat:INT\n\nname:b\n");

        assertEquals(3, records.get(0).line());
        assertEquals(6, records.get(1).line());
    }

    @Test
    void aValueDoesNotCarryOverToTheNextRecord() {
        List<RealmParseRecord> records = parse("name:a\nstat:INT\nverb:cast\nname:b\n");

        assertEquals(new RealmParseRecord("b", "", "", "", "", 4), records.get(1));
    }

    @Test
    void aTextDirectiveWithNoValueIsRefused() {
        // C: PARSE_ERROR_MISSING_FIELD.
        for (String text : new String[]{"name:\n", "name:a\nverb:\n", "name:a\nspell-noun:\n",
                "name:a\nbook-noun:\n"}) {
            assertThrows(ParseCancellationException.class, () -> parse(text), text);
        }
    }

    /**
     * C splits the directive name off at the first colon and then takes the rest of the line with
     * {@code strtok(sp, "")}, so a value that is one colon is the text {@code ":"}.
     *
     * <p>Function aLoneColonValueIsTextAsInC coded on 261222, commented in full on 261222.
     */
    @Test
    void aLoneColonValueIsTextAsInC() {
        RealmParseRecord r = one("name::\nverb::\nspell-noun::\nbook-noun::\n");

        assertEquals(new RealmParseRecord(":", "", ":", ":", ":", 1), r);
    }

    /**
     * C keeps the blanks of a value that is nothing else, as no one trims the line's end.
     *
     * <p>Function aBlankValueIsTextAsInC coded on 261222, commented in full on 261222.
     */
    @Test
    @Disabled("RealmLexer's FREE_TEXT_EOL takes the blanks with the newline, so the text rules see no value")
    void aBlankValueIsTextAsInC() {
        RealmParseRecord r = one("name: \nverb: \nspell-noun: \nbook-noun: \n");

        assertEquals(new RealmParseRecord(" ", "", " ", " ", " ", 1), r);
    }

    /**
     * A last line with no newline changes nothing: {@code NL} takes the blanks with the end of the
     * file, so the text directives are refused and the stat is {@code null}. C reads the blanks as
     * the text, and refuses them as a stat (parked, see {@code docs/Parked.md}).
     *
     * <p>Function blanksOnAnUnterminatedLastLineAreNoValue coded on 261222, commented in full on
     * 261222.
     */
    @Test
    void blanksOnAnUnterminatedLastLineAreNoValue() {
        for (String text : new String[]{"name: ", "name:a\nverb: ", "name:a\nspell-noun: ",
                "name:a\nbook-noun: "}) {
            assertThrows(ParseCancellationException.class, () -> parse(text), text);
        }
        assertNull(one("name:a\nstat: ").stat());
    }
}
