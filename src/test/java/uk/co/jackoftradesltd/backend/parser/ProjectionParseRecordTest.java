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

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.projection.ProjectionParseRecord;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ProjectionParseRecord}, the raw capture of one {@code projection.txt}
 * record. The expected shape comes from {@code init_parse_projection()} in the C original's
 * {@code obj-init.c}, which registers fifteen directives in the order {@code code}, {@code name},
 * {@code type}, {@code desc}, {@code player-desc}, {@code blind-desc}, {@code lash-desc},
 * {@code numerator}, {@code denominator}, {@code divisor}, {@code damage-cap}, {@code msgt},
 * {@code obvious}, {@code wake} and {@code color}, and from {@code struct projection} in
 * {@code project.h}, which C fills from a zero-initialized record.
 *
 * <p>The record holds no logic, so these tests pin the three things {@code ProjectionReader}
 * and {@code ProjectionAssembler} rely on: the component order (the reader builds the record
 * from a row by position), the component types (every directive is raw text, and only the line
 * number is an {@code int}) and the {@code null} for a directive a record leaves out. How each
 * value is read is pinned by {@code ProjectionAssemblerTest} and {@code ProjectionReaderTest}.
 *
 * <p>Test class ProjectionParseRecordTest coded on 261222, commented in full on 261222.
 *
 * @author Rowan Crowther
 */
class ProjectionParseRecordTest {

    /**
     * The components in the order of C's registered directives, with {@code wake} as
     * {@code willWake} and {@code color} as {@code colour}, then the line number Java adds.
     */
    private static final List<String> COMPONENTS = List.of("code", "name", "type", "desc",
            "playerDesc", "blindDesc", "lashDesc", "numerator", "denominator", "divisor",
            "damageCap", "msgt", "obvious", "willWake", "colour", "lineNumber");

    /**
     * One distinct value per directive, so a swapped pair of components shows up.
     */
    private static ProjectionParseRecord distinct() {
        return new ProjectionParseRecord("c", "n", "t", "d", "pd", "bd", "ld", "num", "den",
                "div", "cap", "msgt", "ob", "wk", "col", 42);
    }

    /**
     * C registers fifteen directives and the record adds the line number, so it has sixteen
     * components, in the registered order.
     */
    @Test
    void theComponentsFollowTheDirectiveOrderOfInitParseProjectionThenTheLine() {
        List<String> names = Arrays.stream(ProjectionParseRecord.class.getRecordComponents())
                .map(RecordComponent::getName).toList();

        assertEquals(COMPONENTS, names);
        assertEquals(16, names.size());
    }

    /**
     * Every directive component is {@code String}, because C's handlers read the {@code uint},
     * {@code rand} and {@code sym} there and the Java assembler does that reading. Only the line
     * number is an {@code int}.
     */
    @Test
    void everyDirectiveIsRawTextAndOnlyTheLineNumberIsAnInt() {
        for (RecordComponent component : ProjectionParseRecord.class.getRecordComponents()) {
            if (component.getName().equals("lineNumber")) {
                assertEquals(int.class, component.getType(), component.getName());
            } else {
                assertEquals(String.class, component.getType(), component.getName());
            }
        }
    }

    /**
     * Each accessor returns the value passed in its own slot: a pair of arguments swapped in the
     * canonical constructor, such as {@code divisor} and {@code damageCap}, would show here.
     */
    @Test
    void eachAccessorReturnsTheValueOfItsOwnSlot() {
        ProjectionParseRecord r = distinct();

        assertEquals("c", r.code());
        assertEquals("n", r.name());
        assertEquals("t", r.type());
        assertEquals("d", r.desc());
        assertEquals("pd", r.playerDesc());
        assertEquals("bd", r.blindDesc());
        assertEquals("ld", r.lashDesc());
        assertEquals("num", r.numerator());
        assertEquals("den", r.denominator());
        assertEquals("div", r.divisor());
        assertEquals("cap", r.damageCap());
        assertEquals("msgt", r.msgt());
        assertEquals("ob", r.obvious());
        assertEquals("wk", r.willWake());
        assertEquals("col", r.colour());
        assertEquals(42, r.lineNumber());
    }

    /**
     * A record that holds only {@code code:} is legal, as in C where {@code parse_projection_code()}
     * allocates a zero-filled record and every other directive is optional. Each left-out
     * directive is {@code null}, not an empty string, so the assembler can tell "left out" from
     * "given empty".
     */
    @Test
    void aRecordWithOnlyACodeHoldsNullForEveryOtherDirective() {
        ProjectionParseRecord r = new ProjectionParseRecord("ACID", null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, 7);

        assertEquals("ACID", r.code());
        assertNull(r.name());
        assertNull(r.type());
        assertNull(r.desc());
        assertNull(r.playerDesc());
        assertNull(r.blindDesc());
        assertNull(r.lashDesc());
        assertNull(r.numerator());
        assertNull(r.denominator());
        assertNull(r.divisor());
        assertNull(r.damageCap());
        assertNull(r.msgt());
        assertNull(r.obvious());
        assertNull(r.willWake());
        assertNull(r.colour());
        assertEquals(7, r.lineNumber());
    }

    /**
     * An empty directive value is kept as the empty string and is not the same record as one
     * with the directive left out, which the assembler reads as a missing directive.
     */
    @Test
    void anEmptyDirectiveIsNotTheSameRecordAsALeftOutOne() {
        ProjectionParseRecord leftOut = new ProjectionParseRecord("ACID", null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, 7);
        ProjectionParseRecord empty = new ProjectionParseRecord("ACID", null, null, null, null,
                null, null, null, null, null, null, null, null, null, "", 7);

        assertNull(leftOut.colour());
        assertEquals("", empty.colour());
        assertNotEquals(leftOut, empty);
    }

    /**
     * A record is a value: two built from the same arguments are equal, and the line number is
     * part of the value.
     */
    @Test
    void recordsWithTheSameValuesAreEqualAndTheLineIsPartOfTheValue() {
        ProjectionParseRecord a = distinct();
        ProjectionParseRecord b = distinct();
        ProjectionParseRecord otherLine = new ProjectionParseRecord("c", "n", "t", "d", "pd", "bd",
                "ld", "num", "den", "div", "cap", "msgt", "ob", "wk", "col", 43);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, otherLine);
    }
}
