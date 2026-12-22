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

package uk.co.jackoftradesltd.backend.parser.shape;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.shape.ShapeGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.shape.ShapeLexer;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins what the grammar puts in each component of a {@link ShapeParseRecord}, before
 * {@link ShapeAssembler} interprets any of it. Expected values follow the {@code parse_shape_*}
 * handlers in C's {@code init.c}; an empty string stands for the zero that {@code parse_shape_name}'s
 * {@code mem_zalloc} leaves.
 *
 * <p>Class ShapeParseRecordTest coded on 261222, commented in full on 261222.
 *
 * @author Rowan Crowther
 */
class ShapeParseRecordTest {

    private static List<ShapeParseRecord> parse(String text) {
        ShapeGrammar parser = new ShapeGrammar(
                new CommonTokenStream(new ShapeLexer(CharStreams.fromString(text))));
        List<ShapeParseRecord> records = parser.file().shapes;
        assertEquals(0, parser.getNumberOfSyntaxErrors());
        return records;
    }

    private static ShapeParseRecord nameOnly(String name, int line) {
        return new ShapeParseRecord(name, "", "", "", "", "", "", "", "", "", "", "",
                List.of(), List.of(), Map.of(), List.of(), List.of(), line);
    }

    /**
     * Every figure differs, so two components passed in the wrong order show up.
     *
     * <p>Function eachDirectiveReachesItsOwnComponent coded on 261222, commented in full on 261222.
     */
    @Test
    void eachDirectiveReachesItsOwnComponent() {
        ShapeParseRecord record = parse("""
                # comment
                name:Pukel-man
                combat:1:-2:3
                skill-disarm-phys:4
                skill-disarm-magic:5
                skill-save:6
                skill-stealth:7
                skill-search:8
                skill-melee:9
                skill-throw:10
                skill-dig:11
                obj-flags:REGEN
                player-flags:ROCK
                values:STR[12] | RES_POIS[13]
                blow:punch
                """).getFirst();

        assertEquals(new ShapeParseRecord("Pukel-man", "1", "-2", "3", "4", "5", "6", "7", "8", "9",
                "10", "11", List.of("REGEN"), List.of("ROCK"), Map.of("STR", "12", "RES_POIS", "13"),
                List.of(), List.of("punch"), 2), record);
    }

    /**
     * Only {@code name:} is needed; the rest is empty, never {@code null}.
     *
     * <p>Function aRecordWithOnlyANameHasEmptyStringsAndCollections coded on 261222, commented in
     * full on 261222.
     */
    @Test
    void aRecordWithOnlyANameHasEmptyStringsAndCollections() {
        assertEquals(nameOnly("normal", 1), parse("name:normal\n").getFirst());
    }

    /**
     * C starts a fresh zeroed shape at each {@code name:}, so nothing carries over.
     *
     * <p>Function aSecondRecordTakesNothingFromTheFirst coded on 261222, commented in full on 261222.
     */
    @Test
    void aSecondRecordTakesNothingFromTheFirst() {
        List<ShapeParseRecord> records = parse("name:One\ncombat:1:2:3\nskill-dig:4\nobj-flags:REGEN\n"
                + "player-flags:ROCK\nvalues:STR[1]\neffect:DAMAGE\nblow:hit\nname:Two\n");

        assertEquals(2, records.size());
        assertEquals(nameOnly("Two", 9), records.get(1));
    }

    /**
     * Figures and flag names are held as written: the base, the sign and the prefix are the
     * assembler's business.
     *
     * <p>Function figuresAndFlagNamesAreHeldAsWritten coded on 261222, commented in full on 261222.
     */
    @Test
    void figuresAndFlagNamesAreHeldAsWritten() {
        ShapeParseRecord record = parse("name:raw\ncombat:0x10:+5:010\nobj-flags:OF_REGEN | BOGUS\n"
                + "player-flags:PF_ROCK\nvalues:STR[+010]\n").getFirst();

        assertEquals("0x10", record.combatToh());
        assertEquals("+5", record.combatTod());
        assertEquals("010", record.combatToa());
        assertEquals(List.of("OF_REGEN", "BOGUS"), record.oFlags());
        assertEquals(List.of("PF_ROCK"), record.pFlags());
        assertEquals(Map.of("STR", "+010"), record.values());
    }

    /**
     * An empty bracket is the one figure the grammar supplies: {@code strtol} gives C 0 for it.
     *
     * <p>Function anEmptyValuesBracketIsHeldAsZero coded on 261222, commented in full on 261222.
     */
    @Test
    void anEmptyValuesBracketIsHeldAsZero() {
        assertEquals(Map.of("STR", "0", "INT", "2"),
                parse("name:e\nvalues:STR[] | INT[2]\n").getFirst().values());
    }

    /**
     * The lists keep file order and duplicates, so the blows are not yet in the reversed order of
     * C's chain; {@link ShapeAssembler} does that.
     *
     * <p>Function repeatedListLinesKeepFileOrderAndDuplicates coded on 261222, commented in full on
     * 261222.
     */
    @Test
    void repeatedListLinesKeepFileOrderAndDuplicates() {
        ShapeParseRecord record = parse("name:r\nblow:hit\nobj-flags:REGEN\nblow:bite\n"
                + "obj-flags:FREE_ACT | REGEN\nblow:hit\n").getFirst();

        assertEquals(List.of("hit", "bite", "hit"), record.blows());
        assertEquals(List.of("REGEN", "FREE_ACT", "REGEN"), record.oFlags());
    }

    /**
     * {@code parse_shape_combat}, the skill handlers and {@code parse_shape_values} all assign, so
     * the last figure given is the one kept; other {@code values:} names stay.
     *
     * <p>Function aRepeatedFigureKeepsTheLastOne coded on 261222, commented in full on 261222.
     */
    @Test
    void aRepeatedFigureKeepsTheLastOne() {
        ShapeParseRecord record = parse("name:r\ncombat:1:1:1\nskill-dig:1\nvalues:STR[1] | INT[5]\n"
                + "combat:2:3:4\nskill-dig:7\nvalues:STR[2]\n").getFirst();

        assertEquals(List.of("2", "3", "4"),
                List.of(record.combatToh(), record.combatTod(), record.combatToa()));
        assertEquals("7", record.skillDig());
        assertEquals(Map.of("STR", "2", "INT", "5"), record.values());
    }

    /**
     * {@code parse_shape_effect} adds each effect at the tail, and each holds its own line and dice.
     *
     * <p>Function eachEffectBlockIsItsOwnRecordInFileOrder coded on 261222, commented in full on
     * 261222.
     */
    @Test
    void eachEffectBlockIsItsOwnRecordInFileOrder() {
        List<EffectParseRecord> effects = parse("name:bat\neffect:DAMAGE\ndice:5\n"
                + "effect:CURE:STUN\n").getFirst().effects();

        assertEquals(List.of("DAMAGE", "CURE"), effects.stream().map(EffectParseRecord::typeInit).toList());
        assertEquals(List.of("5", ""), effects.stream().map(EffectParseRecord::diceString).toList());
        assertEquals("STUN", effects.get(1).subTypeWrapper());
        assertEquals(List.of(2, 4), effects.stream().map(EffectParseRecord::line).toList());
    }

    /**
     * {@code parse_shape_effect_yx}, {@code parse_shape_dice}, {@code parse_shape_expr} and
     * {@code parse_shape_effect_msg} accept a line that comes before any effect and drop it.
     *
     * <p>Function effectLinesBeforeAnyEffectAreDropped coded on 261222, commented in full on 261222.
     */
    @Test
    void effectLinesBeforeAnyEffectAreDropped() {
        assertEquals(nameOnly("o", 1), parse("name:o\neffect-yx:1:2\ndice:5\n"
                + "expr:B:PLAYER_LEVEL:/ 10\neffect-msg:lost\n").getFirst());
    }

    /**
     * Those four handlers walk to the last effect of the shape, so an intervening directive does not
     * detach a later line from it.
     *
     * <p>Function aLateEffectLineStillJoinsTheLastEffect coded on 261222, commented in full on
     * 261222.
     */
    @Test
    void aLateEffectLineStillJoinsTheLastEffect() {
        List<EffectParseRecord> effects = parse("name:l\neffect:DAMAGE\neffect:CURE:STUN\n"
                + "blow:hit\ndice:5\nblow:bite\neffect-yx:2:3\n").getFirst().effects();

        assertEquals(List.of("", "5"), effects.stream().map(EffectParseRecord::diceString).toList());
        assertEquals(List.of("2", "3"),
                List.of(effects.get(1).yVal(), effects.get(1).xVal()));
    }

    /**
     * Both flag directives are optional-value ({@code ?str}) in C, so a bare line sets nothing.
     *
     * <p>Function aBareFlagLineAddsNothing coded on 261222, commented in full on 261222.
     */
    @Test
    void aBareFlagLineAddsNothing() {
        assertEquals(nameOnly("f", 1),
                parse("name:f\nobj-flags:\nplayer-flags:\n").getFirst());
    }
}
