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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.brand.BrandParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.brand.BrandGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.brand.BrandLexer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests of {@link BrandParseRecord} as {@code BrandGrammar} writes it: the raw text of each
 * directive, with no conversion, which is what the record promises and what {@code BrandAssembler}
 * relies on. The record has no logic, so every test runs a few lines of {@code brand.txt} through
 * the lexer and grammar and reads the record back, without the assembler. The assembler's reading
 * of the same text is pinned in {@code BrandAssemblerTest} and {@code BrandReaderTest}.
 *
 * <p>The expected values come from the handlers in [C] {@code obj-init.c} ({@code parse_brand_code}
 * through {@code parse_brand_vuln_flag}) and from {@code struct brand} in {@code object.h}: a
 * directive that is never read leaves the {@code mem_zalloc}'d zero or {@code NULL}, a repeated
 * {@code name:} or {@code verb:} line assigns over the earlier one, and a new {@code code:} line
 * starts a fresh, zeroed brand. The five number and flag directives keep every line here, where C
 * keeps the last, because C checks each line as it reads it.
 *
 * <p>Class BrandParseRecordTest coded on 261215, commented in full on 261215.
 *
 * @author Rowan Crowther
 */
class BrandParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, as {@code BrandReader} does but
     * without the assembler, and returns the raw records in file order.
     *
     * <p>Function records coded on 261215, commented in full on 261215.
     *
     * @param text the lines of a {@code brand.txt}
     * @return the parse records, in file order
     */
    private static List<BrandParseRecord> records(String text) {
        BrandLexer lexer = new BrandLexer(CharStreams.fromString(text));
        BrandGrammar parser = new BrandGrammar(new CommonTokenStream(lexer));
        return parser.file().records;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261215, commented in full on 261215.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static BrandParseRecord record(String text) {
        List<BrandParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component as the text written, with nothing converted: the
     * numbers are still digits and the flag is still a name.
     *
     * <p>Function everyDirectiveIsKeptAsRawText coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("every directive is kept as the text written, unconverted")
    void everyDirectiveIsKeptAsRawText() {
        BrandParseRecord r = record(
                "code:FIRE_3\nname:fire\nverb:burn\nmultiplier:3\no-multiplier:25\npower:113\n"
                        + "resist-flag:IM_FIRE\nvuln-flag:HURT_FIRE\n");

        assertEquals(new BrandParseRecord("FIRE_3", "fire", List.of("3"), List.of("25"),
                List.of("113"), "burn", List.of("IM_FIRE"), List.of("HURT_FIRE"), 1), r);
    }

    /**
     * {@code line} is the line {@code code:} is on, for each record, and not the first line of the
     * file or the line of a later directive.
     *
     * <p>Function lineIsWhereCodeIs coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("line is the line of code:, record by record")
    void lineIsWhereCodeIs() {
        List<BrandParseRecord> all = records(
                "# a comment\n\ncode:ONE\nname:one\nverb:a\ncode:TWO\nname:two\n");

        assertEquals(List.of("ONE", "TWO"), all.stream().map(BrandParseRecord::code).toList());
        assertEquals(List.of(3, 6), all.stream().map(BrandParseRecord::line).toList());
    }

    /**
     * A bare {@code code:} is a whole record, as C's {@code parse_brand_code} makes one: the
     * strings were never set, so they are {@code null}, and the five repeatable directives are
     * empty lists for the assembler to turn into C's zeros.
     *
     * <p>Function aCodeOnlyRecordCarriesTheAbsentValues coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a bare code: gives null name and verb and empty lists")
    void aCodeOnlyRecordCarriesTheAbsentValues() {
        BrandParseRecord r = record("code:FIRE_3\n");

        assertEquals("FIRE_3", r.code());
        assertNull(r.name());
        assertNull(r.verb());
        assertEquals(List.of(), r.multiplier());
        assertEquals(List.of(), r.oMultiplier());
        assertEquals(List.of(), r.power());
        assertEquals(List.of(), r.resistFlag());
        assertEquals(List.of(), r.vulnFlag());
    }

    /**
     * C's {@code parse_brand_name} and {@code parse_brand_verb} free the old string and make a new
     * one, so the last line wins; the record does the same for these two.
     *
     * <p>Function aRepeatedNameOrVerbKeepsTheLastLine coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a repeated name: or verb: keeps the last line, as C overwrites")
    void aRepeatedNameOrVerbKeepsTheLastLine() {
        BrandParseRecord r = record("code:X\nname:first\nverb:one\nname:second\nverb:two\n");

        assertEquals("second", r.name());
        assertEquals("two", r.verb());
    }

    /**
     * The five repeatable directives keep every line, in file order. C keeps only the last, but it
     * checks each line as it reads it, so a bad first line must still reach the assembler.
     *
     * <p>Function repeatedNumbersAndFlagsKeepEveryLineInOrder coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("repeated number and flag directives keep every line, in order")
    void repeatedNumbersAndFlagsKeepEveryLineInOrder() {
        BrandParseRecord r = record(
                "code:X\nmultiplier:2\nmultiplier:5\no-multiplier:7\no-multiplier:9\n"
                        + "power:1\npower:2\nresist-flag:IM_ACID\nresist-flag:IM_FIRE\n"
                        + "vuln-flag:HURT_FIRE\nvuln-flag:HURT_COLD\n");

        assertEquals(List.of("2", "5"), r.multiplier());
        assertEquals(List.of("7", "9"), r.oMultiplier());
        assertEquals(List.of("1", "2"), r.power());
        assertEquals(List.of("IM_ACID", "IM_FIRE"), r.resistFlag());
        assertEquals(List.of("HURT_FIRE", "HURT_COLD"), r.vulnFlag());
    }

    /**
     * Number text is not converted or checked here: the sign, the radix prefix and the octal zero
     * all reach the assembler, which reads them as C's {@code strtoul} in base 0 does.
     *
     * <p>Function numberTextIsNotInterpreted coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("number text keeps its sign and radix prefix for the assembler")
    void numberTextIsNotInterpreted() {
        BrandParseRecord r = record("code:X\nmultiplier:-3\no-multiplier:0x10\npower:010\n");

        assertEquals(List.of("-3"), r.multiplier());
        assertEquals(List.of("0x10"), r.oMultiplier());
        assertEquals(List.of("010"), r.power());
    }

    /**
     * The resist flag and the vuln flag are independent, as C's two handlers make no cross-check:
     * both, one or neither may be present, and each is empty when not written. A flag keeps the
     * {@code RF_} prefix when it is written, which the assembler then accepts.
     *
     * <p>Function resistAndVulnFlagsAreIndependent coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("resist-flag and vuln-flag are independent, and RF_ is kept as written")
    void resistAndVulnFlagsAreIndependent() {
        BrandParseRecord both = record("code:A\nresist-flag:IM_FIRE\nvuln-flag:HURT_FIRE\n");
        BrandParseRecord resistOnly = record("code:B\nresist-flag:IM_FIRE\n");
        BrandParseRecord vulnOnly = record("code:C\nvuln-flag:RF_HURT_FIRE\n");

        assertEquals(List.of("IM_FIRE"), both.resistFlag());
        assertEquals(List.of("HURT_FIRE"), both.vulnFlag());
        assertEquals(List.of("IM_FIRE"), resistOnly.resistFlag());
        assertEquals(List.of(), resistOnly.vulnFlag());
        assertEquals(List.of(), vulnOnly.resistFlag());
        assertEquals(List.of("RF_HURT_FIRE"), vulnOnly.vulnFlag());
    }

    /**
     * A second {@code code:} line starts a new record, as C's {@code parse_brand_code} allocates a
     * new zeroed brand: nothing from the first record carries into the second, and the directive
     * lines after it belong to the second.
     *
     * <p>Function aNewCodeStartsAFreshRecord coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("a second code: starts a fresh record that inherits nothing")
    void aNewCodeStartsAFreshRecord() {
        List<BrandParseRecord> all = records(
                "code:ONE\nname:one\nmultiplier:3\nresist-flag:IM_FIRE\ncode:TWO\nverb:zap\n");

        assertEquals(2, all.size());
        assertEquals("one", all.get(0).name());
        assertEquals(List.of("3"), all.get(0).multiplier());
        assertNull(all.get(0).verb());
        assertNull(all.get(1).name());
        assertEquals("zap", all.get(1).verb());
        assertEquals(List.of(), all.get(1).multiplier());
        assertEquals(List.of(), all.get(1).resistFlag());
    }

    /**
     * Directives may come in any order after {@code code:}, each landing in its own component.
     *
     * <p>Function directiveOrderDoesNotMatter coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("directives in any order land in the same components")
    void directiveOrderDoesNotMatter() {
        BrandParseRecord r = record(
                "code:X\nvuln-flag:HURT_FIRE\npower:4\nverb:burn\nresist-flag:IM_FIRE\n"
                        + "o-multiplier:2\nname:fire\nmultiplier:3\n");

        assertEquals(new BrandParseRecord("X", "fire", List.of("3"), List.of("2"), List.of("4"),
                "burn", List.of("IM_FIRE"), List.of("HURT_FIRE"), 1), r);
    }

    /**
     * An empty file is no records, as C accepts an empty {@code brand.txt}.
     *
     * <p>Function anEmptyFileIsNoRecords coded on 261215, commented in full on 261215.
     */
    @Test
    @DisplayName("an empty file gives no records")
    void anEmptyFileIsNoRecords() {
        assertEquals(0, records("").size());
    }
}
