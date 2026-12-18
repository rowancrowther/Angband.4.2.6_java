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
import uk.co.jackoftradesltd.backend.parser.bloweffect.BlowEffect2ParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Tests of {@link BlowEffect2ParseRecord}: that it hands back the {@link Directive}s it was given,
 * in the order given, with a repeated line kept whole. It holds a list and nothing else, so these
 * tests build the list by hand, without the grammar. The {@code blowEffect} rule of
 * {@code BlowEffect2Grammar} is what writes the record in a real load.
 *
 * <p>The record has no logic of its own, so only what it promises is pinned here. The behaviour
 * that depends on it is pinned elsewhere, against the grammar and the assembler:
 * <ul>
 *   <li>File order, and a repeated directive kept whole, as the grammar writes them:
 *       {@code directivesKeepFileOrderNotCanonicalOrder} and
 *       {@code repeatedDirectiveIsKeptWholeNotCollapsed} in {@code BlowEffect2GrammarTest}.</li>
 *   <li>The order of {@code resist:} and {@code effect-type:}, which matters because C's
 *       {@code parse_eff_resist} in {@code mon-init.c} reads the {@code effect_type} that an
 *       earlier line stored: {@code aResistNeedsAnEffectTypeAboveItInTheRecord} in
 *       {@code BlowEffect2AssemblerTest}.</li>
 * </ul>
 *
 * <p>The directive names these tests use are {@code name}, {@code power}, {@code eval} and
 * {@code desc}. They are the same in the parse record as C's keywords in {@code init_parse_eff}, so
 * the tests do not touch the five that differ ({@code base-colour}, {@code resist-colour},
 * {@code immune-colour}, {@code effect} and {@code lash}; see {@code docs/Accepted_Deviations.md},
 * Blow effect). {@code parse_eff_desc} appends with {@code string_append}, so two {@code desc:}
 * lines are two lines to the record, not one.
 *
 * <p>Class BlowEffect2ParseRecordTest coded on 261116, commented in full on 261116, Javadoc
 * reworded and two tests that only mirrored the carrier removed on 261214.
 *
 * @author Rowan Crowther
 */
class BlowEffect2ParseRecordTest {

    /**
     * Builds one directive with a single value, as every {@code blow_effects.txt} directive has.
     *
     * <p>Function directive coded on 261116, commented in full on 261116.
     *
     * @param name  the directive's name as the grammar writes it into the parse record; the tests
     *              pass only {@code name}, {@code power}, {@code eval} and {@code desc}, which are
     *              also C's keywords
     * @param value the raw value
     * @param line  the 1-based line
     * @return the directive
     */
    private static Directive directive(String name, String value, int line) {
        return new Directive(name, List.of(value), line);
    }

    /**
     * The record returns the very list it was given, so nothing is copied, reordered or dropped.
     *
     * <p>Function theRecordHoldsTheListItWasGiven coded on 261116, commented in full on 261116.
     */
    @Test
    @DisplayName("the record holds the list it was given, in the order given")
    void theRecordHoldsTheListItWasGiven() {
        List<Directive> lines = List.of(
                directive("name", "ACID", 1),
                directive("power", "0", 2),
                directive("eval", "20", 3),
                directive("desc", "acid", 4));

        BlowEffect2ParseRecord record = new BlowEffect2ParseRecord(lines);

        assertSame(lines, record.directives());
        assertEquals(List.of("name", "power", "eval", "desc"),
                record.directives().stream().map(Directive::name).toList());
    }

    /**
     * Two {@code desc:} lines are two entries, in file order, where one final value would have
     * lost the first. C appends the second to the first.
     *
     * <p>Function aRepeatedDescLineIsKeptWhole coded on 261116, commented in full on 261116.
     */
    @Test
    @DisplayName("a repeated desc: is two entries, each with its own line")
    void aRepeatedDescLineIsKeptWhole() {
        BlowEffect2ParseRecord record = new BlowEffect2ParseRecord(List.of(
                directive("name", "FIRE", 10),
                directive("desc", "burn", 11),
                directive("desc", " you", 12)));

        List<Directive> descs = record.directives().stream()
                .filter(d -> d.name().equals("desc")).toList();
        assertEquals(2, descs.size());
        assertEquals("burn", descs.get(0).values().getFirst());
        assertEquals(11, descs.get(0).line());
        assertEquals(" you", descs.get(1).values().getFirst());
        assertEquals(12, descs.get(1).line());
    }

    /**
     * C overwrites a repeated {@code power:} ({@code parse_eff_power} assigns), so the assembler
     * needs both lines in file order to reach the last value. The record keeps both.
     *
     * <p>Function aRepeatedPowerLineIsKeptWhole coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("a repeated power: is two entries in file order, not collapsed to the last")
    void aRepeatedPowerLineIsKeptWhole() {
        BlowEffect2ParseRecord record = new BlowEffect2ParseRecord(List.of(
                directive("name", "POISON", 1),
                directive("power", "5", 2),
                directive("power", "60", 3)));

        List<Directive> powers = record.directives().stream()
                .filter(d -> d.name().equals("power")).toList();
        assertEquals(List.of("5", "60"),
                powers.stream().map(d -> d.values().getFirst()).toList());
        assertEquals(List.of(2, 3), powers.stream().map(Directive::line).toList());
    }

    /**
     * The record enforces no shapes. A list with no {@code name:} first is held as given, because
     * C's refusal of it ({@code PARSE_ERROR_MISSING_RECORD_HEADER} from the colour handlers, a
     * crash from the rest) belongs to the assembler.
     *
     * <p>Function theRecordDoesNotRequireANameLineFirst coded on 261214, commented in full on
     * 261214.
     */
    @Test
    @DisplayName("a list that does not start with name: is held as given")
    void theRecordDoesNotRequireANameLineFirst() {
        List<Directive> lines = List.of(
                directive("power", "10", 1),
                directive("name", "ACID", 2));

        BlowEffect2ParseRecord record = new BlowEffect2ParseRecord(lines);

        assertSame(lines, record.directives());
        assertEquals("power", record.directives().getFirst().name());
    }

    /**
     * An empty list is held as given: the record does not reject it or invent a {@code name:}
     * entry.
     *
     * <p>Function theRecordHoldsAnEmptyListAsGiven coded on 261214, commented in full on 261214.
     */
    @Test
    @DisplayName("an empty list is held as given")
    void theRecordHoldsAnEmptyListAsGiven() {
        List<Directive> lines = List.of();

        BlowEffect2ParseRecord record = new BlowEffect2ParseRecord(lines);

        assertSame(lines, record.directives());
        assertEquals(0, record.directives().size());
    }
}
