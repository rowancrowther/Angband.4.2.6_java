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

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.playerclass.PlayerClassGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.playerclass.PlayerClassLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pins what {@code PlayerClassLexer} and {@code PlayerClassGrammar} put into a
 * {@link ClassEquipParseRecord}, before any assembler sees it.
 *
 * <p>C registers the line in {@code init.c} as
 * {@code "equip sym tval sym sval uint min uint max sym eopts"}. {@code parser_parse} in
 * {@code parser.c} cuts each of those fields on {@code ':'} alone, so the last field, {@code eopts},
 * ends at the next colon, and a {@code uint} is refused only when {@code strtoul} reads nothing or
 * the first character is {@code '-'}. The record holds the five fields as text, so a value C would
 * refuse later (a leading minus) is still captured here, and a value C could not read at all
 * (no digits) is a syntax error and no record is made.
 *
 * <p>These tests drive the lexer and the grammar directly and never reach
 * {@link ClassEquipAssembler}, so they cannot be passed by an assembler that quietly repairs bad
 * text. {@code PlayerClassReaderTest} covers the same lines end to end.
 *
 * <p>Class ClassEquipParseRecordTest coded and commented in full on 261220.
 *
 * @author Rowan Crowther
 */
class ClassEquipParseRecordTest {

    /** Turns any lexer or grammar error into an exception, so a bad line cannot be skipped silently. */
    private static final BaseErrorListener THROWING = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new ParseCancellationException("line " + line + ":" + charPositionInLine + " " + msg);
        }
    };

    /**
     * Lexes and parses {@code text} as a {@code class.txt} and returns the {@code equip:} records
     * of its first class, in the order the grammar gathered them.
     */
    private static List<ClassEquipParseRecord> equipRecords(String text) {
        PlayerClassLexer lexer = new PlayerClassLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        PlayerClassGrammar parser = new PlayerClassGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        parser.setErrorHandler(new BailErrorStrategy());
        List<PlayerClassParseRecord> classes = parser.file().playerClasses;
        assertEquals(1, classes.size());
        return classes.get(0).equipment();
    }

    @Test
    void anOrdinaryLineFillsAllSixComponents() {
        // Five fields in spec order, and the line of the equip: directive (line 2, after name:).
        List<ClassEquipParseRecord> records = equipRecords("name:Adventurer\nequip:sword:Dagger:1:2:none\n");

        assertEquals(List.of(new ClassEquipParseRecord("sword", "Dagger", "1", "2", "none", 2)), records);
    }

    @Test
    void recordsKeepFileOrderAndEachItsOwnLine() {
        // C pushes each line on the head of its chain, so C walks them in reverse; the record list is
        // still in file order and the assembler does the reversing.
        List<ClassEquipParseRecord> records = equipRecords("name:Adventurer\n"
                + "equip:food:Ration of Food:1:3:none\n"
                + "equip:light:Wooden Torch:1:3:none\n");

        assertEquals(2, records.size());
        assertEquals("food", records.get(0).tValue());
        assertEquals(2, records.get(0).line());
        assertEquals("light", records.get(1).tValue());
        assertEquals(3, records.get(1).line());
    }

    @Test
    void aSubtypeNameKeepsItsSpaces() {
        // sym fields are cut on ':' alone, so a blank inside the name is part of the name.
        ClassEquipParseRecord record = equipRecords("name:Adventurer\nequip:food:Ration of Food:1:1:none\n").get(0);

        assertEquals("Ration of Food", record.sValue());
    }

    @Test
    void aNumericTvalAndSvalAreKeptAsText() {
        // tval_find_idx and lookup_sval take a number as an index; the record leaves it as text.
        ClassEquipParseRecord record = equipRecords("name:Adventurer\nequip:9:1:1:1:none\n").get(0);

        assertEquals("9", record.tValue());
        assertEquals("1", record.sValue());
    }

    @Test
    void aSignedHexOrTrailingTextQuantityIsKeptAsWritten() {
        // strtoul in base 0 reads +7, 0x07 and 7x as 7; the record does not read them at all.
        ClassEquipParseRecord plusHex = equipRecords("name:Adventurer\nequip:food:Ration of Food:+7:0x07:none\n").get(0);
        ClassEquipParseRecord tail = equipRecords("name:Adventurer\nequip:food:Ration of Food:7x:7x:none\n").get(0);

        assertEquals("+7", plusHex.min());
        assertEquals("0x07", plusHex.max());
        assertEquals("7x", tail.min());
        assertEquals("7x", tail.max());
    }

    @Test
    void aNegativeQuantityIsStillCapturedForTheAssemblerToRefuse() {
        // parser.c refuses a uint whose first character is '-', but only when it is parsed; the
        // lexer's number rule takes a sign, so the record holds "-1" in each position.
        ClassEquipParseRecord record = equipRecords("name:Adventurer\nequip:food:Ration of Food:-1:-1:none\n").get(0);

        assertEquals("-1", record.min());
        assertEquals("-1", record.max());
    }

    @Test
    void aQuantityOverNinetyNineIsStillCapturedForTheAssemblerToRefuse() {
        // parse_class_equip returns PARSE_ERROR_INVALID_ITEM_NUMBER above 99, after the fields are read.
        ClassEquipParseRecord record = equipRecords("name:Adventurer\nequip:food:Ration of Food:100:255:none\n").get(0);

        assertEquals("100", record.min());
        assertEquals("255", record.max());
    }

    @Test
    void anEoptsListKeepsItsSeparatorsAndNotPrefixes() {
        // strtok(" |") is applied later by the assembler; the record holds the clause whole.
        ClassEquipParseRecord record = equipRecords("name:Adventurer\n"
                + "equip:food:Ration of Food:1:1:birth_no_recall | NOT-birth_force_descend\n").get(0);

        assertEquals("birth_no_recall | NOT-birth_force_descend", record.eopts());
    }

    @Test
    void anEoptsTokenEndsAtTheNextColon() {
        // eopts is the last sym, so strtok(sp, ":") stops at the colon and nothing after it is read.
        ClassEquipParseRecord record = equipRecords("name:Adventurer\n"
                + "equip:food:Ration of Food:1:1:birth_no_recall:junk\n").get(0);

        assertEquals("birth_no_recall", record.eopts());
    }

    @Test
    void aQuantityWithNoDigitsMakesNoRecord() {
        // strtoul reads nothing from "abc" or a lone sign, which is PARSE_ERROR_NOT_NUMBER in C; the
        // lexer has no token for either, so the line is a syntax error here and no record is made.
        for (String text : new String[]{"abc", "+"}) {
            assertThrows(ParseCancellationException.class,
                    () -> equipRecords("name:Adventurer\nequip:food:Ration of Food:" + text + ":1:none\n"),
                    "min " + text);
            assertThrows(ParseCancellationException.class,
                    () -> equipRecords("name:Adventurer\nequip:food:Ration of Food:1:" + text + ":none\n"),
                    "max " + text);
        }
    }

    @Test
    void aLineWithTooFewFieldsMakesNoRecord() {
        // C: parser_parse returns PARSE_ERROR_MISSING_FIELD when a non-optional field has no token.
        assertThrows(ParseCancellationException.class,
                () -> equipRecords("name:Adventurer\nequip:food:Ration of Food:1:1\n"));
    }
}
