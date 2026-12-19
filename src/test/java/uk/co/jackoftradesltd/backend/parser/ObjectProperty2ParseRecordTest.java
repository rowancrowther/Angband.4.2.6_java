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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.objectproperty.ObjectProperty2ParseRecord;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of {@link ObjectProperty2ParseRecord}: that it hands back the {@link Directive}s it was
 * given, in the order given, with a repeated line kept whole and a {@code null} value kept as
 * {@code null}. It holds a list and nothing else, so these tests build the list by hand, without
 * the grammar. The {@code objectProperty} rule of {@code ObjectProperty2Grammar} is what writes the
 * record in a real load.
 *
 * <p>The record has no logic of its own, so only what it promises is pinned here. What C does with
 * each line is pinned against the assembler, in {@code ObjectProperty2AssemblerTest}. The orders
 * that matter come from {@code obj-init.c}: {@code parse_object_property_code} and
 * {@code parse_object_property_bindui} read the {@code type} the record holds when their line
 * arrives, {@code parse_object_property_msg} and {@code parse_object_property_desc} free the
 * earlier text and keep the last, and {@code parse_object_property_bindui} passes
 * {@code parser_hasval} to the binding, which is why an absent {@code uival} is {@code null} and
 * not {@code ""}.
 *
 * <p>Class ObjectProperty2ParseRecordTest coded on 261219, commented in full on 261219.
 *
 * @author Rowan Crowther
 */
class ObjectProperty2ParseRecordTest {

    /**
     * Builds one directive with the values given, {@code null} allowed.
     *
     * <p>Function directive coded on 261219, commented in full on 261219.
     *
     * @param name   the directive's name as C spells it
     * @param line   the 1-based line
     * @param values the raw values, in order; {@code Arrays.asList} so a {@code null} is allowed
     * @return the directive
     */
    private static Directive directive(String name, int line, String... values) {
        return new Directive(name, Arrays.asList(values), line);
    }

    /**
     * The record returns the very list it was given, so nothing is copied, reordered or dropped.
     *
     * <p>Function theRecordHoldsTheListItWasGiven coded on 261219, commented in full on 261219.
     */
    @Test
    @DisplayName("the record holds the list it was given, in the order given")
    void theRecordHoldsTheListItWasGiven() {
        List<Directive> lines = List.of(
                directive("name", 1, "STR"),
                directive("type", 2, "stat"),
                directive("code", 3, "STR"),
                directive("power", 4, "10"));

        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(lines);

        assertSame(lines, record.directives());
        assertEquals(List.of("name", "type", "code", "power"),
                record.directives().stream().map(Directive::name).toList());
    }

    /**
     * {@code code:} before {@code type:} is kept in that order. C refuses it with
     * {@code PARSE_ERROR_MISSING_OBJ_PROP_TYPE} because the record's type is still 0 when the
     * {@code code:} line arrives; a record that sorted its lines into a canonical order would
     * hide the refusal.
     *
     * <p>Function aCodeLineBeforeTheTypeLineKeepsItsPlace coded on 261219, commented in full on
     * 261219.
     */
    @Test
    @DisplayName("code: before type: stays before it, as C reads them")
    void aCodeLineBeforeTheTypeLineKeepsItsPlace() {
        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(List.of(
                directive("name", 1, "STR"),
                directive("code", 2, "STR"),
                directive("type", 3, "stat")));

        assertEquals(List.of("name", "code", "type"),
                record.directives().stream().map(Directive::name).toList());
        assertEquals(List.of(1, 2, 3), record.directives().stream().map(Directive::line).toList());
    }

    /**
     * Two {@code type:} lines are two entries, in file order. C overwrites the type on each, so
     * the later line wins and a {@code code:} between them is resolved against the earlier one.
     *
     * <p>Function aRepeatedTypeLineIsKeptWhole coded on 261219, commented in full on 261219.
     */
    @Test
    @DisplayName("a repeated type: is two entries with a code: between them kept in place")
    void aRepeatedTypeLineIsKeptWhole() {
        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(List.of(
                directive("name", 1, "X"),
                directive("type", 2, "flag"),
                directive("code", 3, "SLOW_DIGEST"),
                directive("type", 4, "mod")));

        List<Directive> types = record.directives().stream()
                .filter(d -> d.name().equals("type")).toList();
        assertEquals(List.of("flag", "mod"),
                types.stream().map(d -> d.values().getFirst()).toList());
        assertEquals(List.of(2, 4), types.stream().map(Directive::line).toList());
        assertEquals("code", record.directives().get(2).name());
    }

    /**
     * Two {@code msg:} lines are two entries in file order, where one final value would have lost
     * the first. C frees the earlier text and keeps the last, so the assembler needs both to reach
     * it. The same holds for {@code desc:}, {@code adjective:} and {@code neg-adjective:}.
     *
     * <p>Function aRepeatedMsgLineIsKeptWhole coded on 261219, commented in full on 261219.
     */
    @Test
    @DisplayName("a repeated msg: is two entries, each with its own line")
    void aRepeatedMsgLineIsKeptWhole() {
        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(List.of(
                directive("name", 10, "FREE_ACT"),
                directive("msg", 11, "first"),
                directive("msg", 12, "second")));

        List<Directive> msgs = record.directives().stream()
                .filter(d -> d.name().equals("msg")).toList();
        assertEquals(2, msgs.size());
        assertEquals("first", msgs.get(0).values().getFirst());
        assertEquals(11, msgs.get(0).line());
        assertEquals("second", msgs.get(1).values().getFirst());
        assertEquals(12, msgs.get(1).line());
    }

    /**
     * Two {@code bindui:} lines are two entries. C calls the binding for each one, so a property
     * bound to two UI entries needs both.
     *
     * <p>Function everyBinduiLineIsKept coded on 261219, commented in full on 261219.
     */
    @Test
    @DisplayName("every bindui: line is its own entry")
    void everyBinduiLineIsKept() {
        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(List.of(
                directive("name", 1, "STR"),
                directive("bindui", 2, "stat_mod_ui_compact_0", "STR", "0", null),
                directive("bindui", 3, "stat_mod_ui_compact_1", "STR", "1", "5")));

        List<Directive> binds = record.directives().stream()
                .filter(d -> d.name().equals("bindui")).toList();
        assertEquals(List.of(2, 3), binds.stream().map(Directive::line).toList());
        assertEquals("stat_mod_ui_compact_0", binds.get(0).values().get(0));
        assertEquals("stat_mod_ui_compact_1", binds.get(1).values().get(0));
    }

    /**
     * A {@code bindui} entry keeps all four values, and an absent {@code uival} stays
     * {@code null}, not {@code ""}. C's {@code parser_hasval} separates "no value" from a real 0,
     * and the record is where that survives from the grammar to the assembler.
     *
     * <p>Function aBinduiEntryKeepsAnAbsentValueAsNull coded on 261219, commented in full on
     * 261219.
     */
    @Test
    @DisplayName("bindui keeps four values; an absent uival is null, and an explicit 0 is \"0\"")
    void aBinduiEntryKeepsAnAbsentValueAsNull() {
        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(List.of(
                directive("name", 1, "STR"),
                directive("bindui", 2, "stat_mod_ui_compact_0", "STR", "0", null),
                directive("bindui", 3, "stat_mod_ui_compact_0", "", "0", "0")));

        List<String> noValue = record.directives().get(1).values();
        assertEquals(4, noValue.size());
        assertEquals("STR", noValue.get(1));
        assertNull(noValue.get(3));

        List<String> zeroValue = record.directives().get(2).values();
        assertEquals(4, zeroValue.size());
        assertEquals("", zeroValue.get(1));
        assertEquals("0", zeroValue.get(3));
    }

    /**
     * A {@code type-mult} entry keeps the tval name as written, with its space, and the multiplier
     * as a second value. The shipped file has {@code type-mult:dragon armor:3}, and C's
     * {@code tval_find_idx} matches the name {@code dragon armor} from {@code list-tvals.h}.
     *
     * <p>Function aTypeMultEntryKeepsASpacedTvalName coded on 261219, commented in full on 261219.
     */
    @Test
    @DisplayName("type-mult keeps a tval name with a space as one value, and the multiplier as the second")
    void aTypeMultEntryKeepsASpacedTvalName() {
        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(List.of(
                directive("name", 1, "X"),
                directive("type-mult", 2, "dragon armor", "3")));

        assertEquals(List.of("dragon armor", "3"), record.directives().get(1).values());
    }

    /**
     * The record enforces no shapes. A list with no {@code name:} first is held as given, because
     * C's refusal of it ({@code PARSE_ERROR_MISSING_RECORD_HEADER}) belongs to the grammar and the
     * assembler.
     *
     * <p>Function theRecordDoesNotRequireANameLineFirst coded on 261219, commented in full on
     * 261219.
     */
    @Test
    @DisplayName("a list that does not start with name: is held as given")
    void theRecordDoesNotRequireANameLineFirst() {
        List<Directive> lines = List.of(
                directive("power", 1, "10"),
                directive("name", 2, "STR"));

        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(lines);

        assertSame(lines, record.directives());
        assertEquals("power", record.directives().getFirst().name());
    }

    /**
     * An empty list is held as given: the record does not reject it or invent a {@code name:}
     * entry.
     *
     * <p>Function theRecordHoldsAnEmptyListAsGiven coded on 261219, commented in full on 261219.
     */
    @Test
    @DisplayName("an empty list is held as given")
    void theRecordHoldsAnEmptyListAsGiven() {
        List<Directive> lines = List.of();

        ObjectProperty2ParseRecord record = new ObjectProperty2ParseRecord(lines);

        assertSame(lines, record.directives());
        assertEquals(0, record.directives().size());
    }
}
