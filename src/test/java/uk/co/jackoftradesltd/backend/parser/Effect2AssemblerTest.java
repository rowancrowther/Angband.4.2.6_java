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
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.grammars.Effect2Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.effect.EffectSubTypeEnum;
import uk.co.jackoftradesltd.middle.effect.Expression;
import uk.co.jackoftradesltd.middle.enums.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Effect2Assembler}, built from hand-made {@link Directive}s so the assembler
 * is exercised with no lexer, grammar or reader in front of it.
 *
 * <p>{@code ActivationReaderTest} already drives the assembler from {@code activation.txt} text, and
 * it is the place for every case the lexer can produce. This class covers what that route cannot
 * reach: the guards against a directive with the wrong number of values (the grammar always gives
 * the right count), the empty sub-type token (the lexer never gives one), and the parked
 * {@code expr:} letter binding.
 *
 * <p>The expected values come from C: {@code parse_act_effect}, {@code parse_act_effect_yx},
 * {@code parse_act_dice} and {@code parse_act_expr} in {@code obj-init.c}; {@code grab_effect_data}
 * in {@code init.c}; {@code effect_subtype} in {@code effects.c}; and {@code dice_bind_expression}
 * in {@code z-dice.c}. Where a case is a Java-only guard, with no C behaviour behind it, the test
 * says so.
 *
 * <p>Class Effect2AssemblerTest coded on 261209, commented in full on 261209.
 *
 * @author Rowan Crowther
 */
class Effect2AssemblerTest {
    private static final String FILE = "effects.txt";

    private static Directive d(String name, int line, String... values) {
        return new Directive(name, List.of(values), line);
    }

    private static List<Effect> assemble(Directive... directives) {
        return new Effect2Assembler().assemble(List.of(directives), FILE);
    }

    private static DataFileParseException refused(Directive... directives) {
        return assertThrows(DataFileParseException.class, () -> assemble(directives));
    }

    /**
     * No directive gives no effect: C's activation keeps a NULL effect list, and Java returns an
     * empty list, never {@code null}.
     *
     * <p>Function noDirectivesGiveAnEmptyList coded on 261209, commented in full on 261209.
     */
    @Test
    void noDirectivesGiveAnEmptyList() {
        assertEquals(List.of(), assemble());
    }

    /**
     * {@code parse_act_effect_yx}, {@code parse_act_dice} and {@code parse_act_expr} each return
     * {@code PARSE_ERROR_NONE} when {@code act->effect} is NULL ("assume that this is human and not
     * parser error"), so all three are dropped, even a {@code dice:} that could not be read.
     *
     * <p>Function directivesBeforeAnyEffectAreDroppedAsInC coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void directivesBeforeAnyEffectAreDroppedAsInC() {
        List<Effect> effects = assemble(d("effect-yx", 1, "3", "4"), d("dice", 2, "garbage!"),
                d("expr", 3, "B", "PLAYER_LEVEL", "+ 1"));

        assertEquals(List.of(), effects);
    }

    /**
     * A directive that is none of the four is not in this assembler's remit; the activation
     * assembler reads its own, and a stray one is skipped, not refused.
     *
     * <p>Function aDirectiveWithAnotherNameIsIgnored coded on 261209, commented in full on 261209.
     */
    @Test
    void aDirectiveWithAnotherNameIsIgnored() {
        List<Effect> effects = assemble(d("effect", 1, "DAMAGE"), d("msg", 2, "hello"),
                d("aim", 3, "1"));

        assertEquals(1, effects.size());
    }

    /**
     * Each directive goes to the effect started last, and the effects keep file order, as the
     * {@code while (effect->next)} walk in each C handler does.
     *
     * <p>Function directivesApplyToTheLastEffectStartedAndEffectsKeepFileOrder coded on 261209,
     * commented in full on 261209.
     */
    @Test
    void directivesApplyToTheLastEffectStartedAndEffectsKeepFileOrder() {
        List<Effect> effects = assemble(
                d("effect", 1, "DAMAGE"),
                d("effect-yx", 2, "1", "2"),
                d("effect", 3, "HEAL_HP"),
                d("dice", 4, "5"),
                d("effect-yx", 5, "-3", "7"));

        assertEquals(2, effects.size());
        assertEquals(EffectEnum.EF_DAMAGE, effects.get(0).getIndex());
        assertEquals(1, effects.get(0).getY());
        assertEquals(2, effects.get(0).getX());
        assertNull(effects.get(0).getDice());
        assertEquals(EffectEnum.EF_HEAL_HP, effects.get(1).getIndex());
        assertEquals(-3, effects.get(1).getY());
        assertEquals(7, effects.get(1).getX());
        assertEquals(5, effects.get(1).getDice().getBase());
    }

    /**
     * {@code grab_effect_data} reads {@code radius} and {@code other} with {@code parser_getint},
     * which is {@code strtol} base 0, so {@code 010} is 8 and {@code 0x10} is 16; a missing one
     * leaves the zero {@code mem_zalloc} gave.
     *
     * <p>Function radiusAndOtherAreReadBaseZeroAndDefaultToZero coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void radiusAndOtherAreReadBaseZeroAndDefaultToZero() {
        Effect both = assemble(d("effect", 1, "BALL", "ACID", "010", "0x10")).getFirst();
        assertEquals(8, both.getRadius());
        assertEquals(16, both.getOtherParameter());

        Effect radiusOnly = assemble(d("effect", 1, "BALL", "ACID", "-3")).getFirst();
        assertEquals(-3, radiusOnly.getRadius());
        assertEquals(0, radiusOnly.getOtherParameter());

        Effect neither = assemble(d("effect", 1, "BALL", "ACID")).getFirst();
        assertEquals(0, neither.getRadius());
        assertEquals(0, neither.getOtherParameter());
    }

    /**
     * With no second token {@code parser_hasval(p, "type")} is false and C leaves
     * {@code effect->subtype} 0. Java leaves the kind {@code EST_NONE} and the payload {@code null}
     * whatever kind the effect takes.
     *
     * <p>Function aLineWithNoSubTypeLeavesTheKindNoneAndNoPayload coded on 261209, commented in full
     * on 261209.
     */
    @Test
    void aLineWithNoSubTypeLeavesTheKindNoneAndNoPayload() {
        Effect cure = assemble(d("effect", 1, "CURE")).getFirst();

        assertEquals(EffectSubTypeEnum.EST_NONE, cure.getSubType());
        assertNull(cure.getValue());
    }

    /**
     * {@code grab_name} refuses a name that is not in the effect list, and the load stops with
     * {@code PARSE_ERROR_INVALID_EFFECT}.
     *
     * <p>Function anUnknownEffectNameIsRefusedWithItsLine coded on 261209, commented in full on 261209.
     */
    @Test
    void anUnknownEffectNameIsRefusedWithItsLine() {
        DataFileParseException e = refused(d("effect", 7, "FROBNICATE"));

        assertTrue(e.getMessage().contains("line: 7"), e.getMessage());
        assertTrue(e.getMessage().contains("effects.txt"), e.getMessage());
        assertTrue(e.getMessage().contains("FROBNICATE"), e.getMessage());
    }

    /**
     * Java-only guard: the grammar never gives more than four values on an {@code effect:} line
     * (name, sub-type, radius, other), the count {@code parser_reg} allows in C.
     *
     * <p>Function anEffectDirectiveWithMoreThanFourValuesIsRefused coded on 261209, commented in full
     * on 261209.
     */
    @Test
    void anEffectDirectiveWithMoreThanFourValuesIsRefused() {
        DataFileParseException e = refused(d("effect", 4, "BALL", "ACID", "1", "2", "3"));

        assertTrue(e.getMessage().contains("no more than 4"), e.getMessage());
        assertTrue(e.getMessage().contains("BALL, ACID, 1, 2, 3"), e.getMessage());
    }

    /**
     * Java-only guard: {@code effect-yx} takes two values, {@code dice} one and {@code expr} three,
     * as the {@code parser_reg} formats say, and a hand-built directive with another count is
     * refused with the values listed.
     *
     * <p>Function aDirectiveWithTheWrongNumberOfValuesIsRefused coded on 261209, commented in full on
     * 261209 (expected wording updated to {@code checkDirectiveValueCount}'s "Expected N received:"
     * 261218).
     */
    @Test
    void aDirectiveWithTheWrongNumberOfValuesIsRefused() {
        Directive effect = d("effect", 1, "DAMAGE");

        DataFileParseException yx = refused(effect, d("effect-yx", 2, "1"));
        assertTrue(yx.getMessage().contains("effect-yx values. Expected 2 received: 1"), yx.getMessage());

        DataFileParseException dice = refused(effect, d("dice", 2, "1", "2"));
        assertTrue(dice.getMessage().contains("dice values. Expected 1"), dice.getMessage());
        assertTrue(dice.getMessage().endsWith("1, 2"), dice.getMessage());

        DataFileParseException expr = refused(effect, d("dice", 2, "$B"), d("expr", 3, "B", "PLAYER_LEVEL"));
        assertTrue(expr.getMessage().contains("expression values. Expected 3"), expr.getMessage());
    }

    /**
     * A non-numeric {@code effect-yx} value, radius or other parameter stops the load, as
     * {@code parser_getint} fails on a token with no digits.
     *
     * <p>Function aNonNumericYxRadiusOrOtherIsRefused coded on 261209, commented in full on 261209.
     */
    @Test
    void aNonNumericYxRadiusOrOtherIsRefused() {
        refused(d("effect", 1, "BALL", "ACID", "wide"));
        refused(d("effect", 1, "BALL", "ACID", "1", "many"));
        refused(d("effect", 1, "DAMAGE"), d("effect-yx", 2, "up", "1"));
        refused(d("effect", 1, "DAMAGE"), d("effect-yx", 2, "1", "left"));
    }

    /**
     * Java-only: the lexer never gives an empty sub-type token, so C has no behaviour to copy. Each
     * kind that reads the token resolves an empty one to its first value, which is what the Javadoc
     * of the {@code build...} helpers promises.
     *
     * <p>Function anEmptySubTypeTokenResolvesToTheKindsDefault coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void anEmptySubTypeTokenResolvesToTheKindsDefault() throws Exception {
        assertEquals(EffectNourish.EN_INC_BY,
                assemble(d("effect", 1, "NOURISH", "")).getFirst().getValue().getNourishWrapper());
        assertEquals(Stats.STAT_STR,
                assemble(d("effect", 1, "GAIN_STAT", "")).getFirst().getValue().getStatsWrapper());
        assertEquals(GlyphType.GLYPH_NONE,
                assemble(d("effect", 1, "GLYPH", "")).getFirst().getValue().getGlyphType());
        assertTrue(assemble(d("effect", 1, "ENCHANT", "")).getFirst().getValue()
                .getEnchantWrapper().isEmpty());
        assertFalse(assemble(d("effect", 1, "TELEPORT", "")).getFirst().getValue()
                .getTeleportMonsterMayCast());
        assertFalse(assemble(d("effect", 1, "TELEPORT_TO", "")).getFirst().getValue()
                .getTeleportToMonsterMayCast());
    }

    /**
     * Java-only: an empty token on an effect that takes no sub-type is read as no token, where C's
     * {@code default} case would refuse it. A real token other than {@code NONE} is refused, as C
     * refuses it.
     *
     * <p>Function aSubTypelessEffectTakesOnlyNoneOrAnEmptyToken coded on 261209, commented in full on
     * 261209.
     */
    @Test
    void aSubTypelessEffectTakesOnlyNoneOrAnEmptyToken() {
        assertEquals(1, assemble(d("effect", 1, "DAMAGE", "NONE")).size());
        assertEquals(1, assemble(d("effect", 1, "DAMAGE", "")).size());
        refused(d("effect", 1, "DAMAGE", "FIRE"));
        refused(d("effect", 1, "DAMAGE", "none"));
    }

    /**
     * {@code effect_subtype} for {@code EF_TELEPORT} accepts only {@code AWAY} and for
     * {@code EF_TELEPORT_TO} only {@code SELF}, each giving 1; the other word, and {@code NONE},
     * give -1 and the load stops.
     *
     * <p>Function theTeleportKindsTakeOnlyTheirOwnFlag coded on 261209, commented in full on 261209.
     */
    @Test
    void theTeleportKindsTakeOnlyTheirOwnFlag() throws Exception {
        assertTrue(assemble(d("effect", 1, "TELEPORT", "AWAY")).getFirst().getValue()
                .getTeleportMonsterMayCast());
        assertTrue(assemble(d("effect", 1, "TELEPORT_TO", "SELF")).getFirst().getValue()
                .getTeleportToMonsterMayCast());

        refused(d("effect", 1, "TELEPORT", "SELF"));
        refused(d("effect", 1, "TELEPORT", "NONE"));
        refused(d("effect", 1, "TELEPORT_TO", "AWAY"));
        refused(d("effect", 1, "TELEPORT_TO", "NONE"));
    }

    /**
     * A new {@code dice:} makes the old one go, with every expression bound to it ({@code dice_free}
     * in {@code parse_act_dice}), and a plain string replaces a {@code $} one entirely.
     *
     * <p>Function aNewDiceReplacesTheOldDiceStringAndItsExpressions coded on 261209, commented in full
     * on 261209.
     */
    @Test
    void aNewDiceReplacesTheOldDiceStringAndItsExpressions() {
        Effect e = assemble(d("effect", 1, "DAMAGE"),
                d("dice", 2, "$B+1"),
                d("expr", 3, "B", "PLAYER_LEVEL", "+ 1"),
                d("dice", 4, "2d6")).getFirst();

        assertNull(e.getDiceString());
        assertEquals(List.of(), e.getExpression());
        assertEquals(2, e.getDice().getDice());
        assertEquals(6, e.getDice().getSides());
    }

    /**
     * Pins a difference, parked 261209 ("A repeated {@code expr:} letter adds a second expression,
     * where C replaces the first" in {@code docs/Parked.md}; it waits on expression parsing).
     *
     * <p>C's {@code dice_bind_expression} finds the variable slot whose name matches the letter
     * ({@code my_stricmp}, so {@code b} is {@code B}) and overwrites its expression, so after
     * {@code dice:$B}, {@code expr:B:PLAYER_LEVEL:* 2} and {@code expr:B:DUNGEON_LEVEL:+ 1} the dice
     * hold one expression for {@code B}, the dungeon-level one. Java adds each {@code expr:} to the
     * effect's list, so it holds both, in file order, and a lower-case {@code b} is a third
     * entry rather than the same one. When this is fixed the sizes below become 1 and the surviving
     * entry the last one written.
     *
     * <p>Function aRepeatedExprLetterAddsASecondExpressionHereWhereCReplacesTheFirst coded on 261209,
     * commented in full on 261209.
     */
    @Test
    void aRepeatedExprLetterAddsASecondExpressionHereWhereCReplacesTheFirst() {
        Effect e = assemble(d("effect", 1, "DAMAGE"),
                d("dice", 2, "$B"),
                d("expr", 3, "B", "PLAYER_LEVEL", "* 2"),
                d("expr", 4, "B", "DUNGEON_LEVEL", "+ 1")).getFirst();

        assertEquals(2, e.getExpression().size());
        assertEquals(new Expression("B", EffectBaseType.lookup("PLAYER_LEVEL"), "* 2"),
                e.getExpression().get(0));
        assertEquals(new Expression("B", EffectBaseType.lookup("DUNGEON_LEVEL"), "+ 1"),
                e.getExpression().get(1));

        Effect mixedCase = assemble(d("effect", 1, "DAMAGE"),
                d("dice", 2, "$B"),
                d("expr", 3, "B", "PLAYER_LEVEL", "* 2"),
                d("expr", 4, "b", "DUNGEON_LEVEL", "+ 1")).getFirst();

        assertEquals(2, mixedCase.getExpression().size());
    }

    /**
     * An {@code expr:} base name that is not one of C's seven rows is kept, not refused, and its
     * base is {@code EFB_NONE} ({@code effect_value_base_by_name} in {@code effects.c} returns
     * {@code NULL} for it, and the expression is stored with that {@code NULL} base). The names
     * tried are an unknown name, the empty name, the port's {@code NONE} and {@code MAX} sentinels
     * with and without the {@code EFB_} prefix and in any case. {@code MAX} is the one that
     * needs the fold: {@code lookup} finds {@code EFB_MAX}, which C has no row for. {@code MAX_SIGHT}
     * and {@code MONSTER_PERCENT_HP_GONE} keep their own constants.
     *
     * <p>Function anUnknownOrSentinelBaseNameIsStoredAsEfbNone coded on 261209, commented in full on 261209.
     */
    @Test
    void anUnknownOrSentinelBaseNameIsStoredAsEfbNone() {
        for (String name : new String[]{"XYZZY", "", "NONE", "EFB_NONE", "MAX", "EFB_MAX", "efb_max", "max"}) {
            Effect e = assemble(d("effect", 1, "DAMAGE"),
                    d("dice", 2, "$B"),
                    d("expr", 3, "B", name, "+ 1")).getFirst();

            assertEquals(1, e.getExpression().size(), name);
            assertEquals(new Expression("B", EffectBaseType.EFB_NONE, "+ 1"),
                    e.getExpression().getFirst(), "base for [" + name + "]");
        }

        for (String name : new String[]{"MAX_SIGHT", "MONSTER_PERCENT_HP_GONE", "player_level", "EFB_PLAYER_HP"}) {
            Effect e = assemble(d("effect", 1, "DAMAGE"),
                    d("dice", 2, "$B"),
                    d("expr", 3, "B", name, "+ 1")).getFirst();

            assertEquals(new Expression("B", EffectBaseType.lookup(name), "+ 1"),
                    e.getExpression().getFirst(), "base for [" + name + "]");
            assertNotEquals(EffectBaseType.EFB_NONE, EffectBaseType.lookup(name), name);
        }
    }

    /**
     * Control for the pin above: expressions for different letters are all kept, in file order, as C
     * keeps one per variable slot.
     *
     * <p>Function expressionsForDifferentLettersAreAllKept coded on 261209, commented in full on 261209.
     */
    @Test
    void expressionsForDifferentLettersAreAllKept() {
        Effect e = assemble(d("effect", 1, "DAMAGE"),
                d("dice", 2, "$B+$C"),
                d("expr", 3, "B", "PLAYER_LEVEL", "* 2"),
                d("expr", 4, "C", "DUNGEON_LEVEL", "+ 1")).getFirst();

        assertEquals(2, e.getExpression().size());
        assertEquals(new Expression("B", EffectBaseType.lookup("PLAYER_LEVEL"), "* 2"),
                e.getExpression().get(0));
        assertEquals(new Expression("C", EffectBaseType.lookup("DUNGEON_LEVEL"), "+ 1"),
                e.getExpression().get(1));
    }

    private static Flag<EffectEnchant> enchant(String token) throws Exception {
        return assemble(d("effect", 1, "ENCHANT", token)).getFirst().getValue().getEnchantWrapper();
    }

    private static Flag<EffectEnchant> set(EffectEnchant... flags) {
        Flag<EffectEnchant> f = new Flag<>(EffectEnchant.class);
        for (EffectEnchant e : flags) f.on(e);
        return f;
    }

    /**
     * An all-digit enchant token is read as bits, as {@code effect_handler_ENCHANT}
     * ({@code effect-handler-general.c}) tests them against {@code ENCH_TOHIT} 1, {@code ENCH_TODAM}
     * 2 and {@code ENCH_TOAC} 4 ({@code effect-handler.h}). Higher bits are ignored, so {@code 8}
     * enchants nothing, and the digits are base 10, so {@code 012} is twelve, which is armour only.
     *
     * <p>Function enchantDigitsAreReadAsCsBits coded on 261218, commented in full on 261218.
     */
    @Test
    void enchantDigitsAreReadAsCsBits() throws Exception {
        assertTrue(enchant("0").isEqual(set()));
        assertTrue(enchant("1").isEqual(set(EffectEnchant.EE_TOHIT)));
        assertTrue(enchant("2").isEqual(set(EffectEnchant.EE_TODAM)));
        assertTrue(enchant("3").isEqual(set(EffectEnchant.EE_TOHIT, EffectEnchant.EE_TODAM)));
        assertTrue(enchant("4").isEqual(set(EffectEnchant.EE_TOAC)));
        assertTrue(enchant("7").isEqual(
                set(EffectEnchant.EE_TOHIT, EffectEnchant.EE_TODAM, EffectEnchant.EE_TOAC)));
        assertTrue(enchant("8").isEqual(set()));
        assertTrue(enchant("012").isEqual(set(EffectEnchant.EE_TOAC)));
    }

    /**
     * The enchant names match {@code effect_subtype} ({@code effects.c}): {@code TOBOTH} is
     * {@code ENCH_TOBOTH}, to-hit and to-damage; the match is exact, so {@code tohit} is refused.
     *
     * <p>Function enchantNamesMatchCsFour coded on 261218, commented in full on 261218.
     */
    @Test
    void enchantNamesMatchCsFour() throws Exception {
        assertTrue(enchant("TOHIT").isEqual(set(EffectEnchant.EE_TOHIT)));
        assertTrue(enchant("TODAM").isEqual(set(EffectEnchant.EE_TODAM)));
        assertTrue(enchant("TOAC").isEqual(set(EffectEnchant.EE_TOAC)));
        assertTrue(enchant("TOBOTH").isEqual(set(EffectEnchant.EE_TOHIT, EffectEnchant.EE_TODAM)));
        refused(d("effect", 1, "ENCHANT", "tohit"));
        refused(d("effect", 1, "ENCHANT", "TOALL"));
    }

    /**
     * C's {@code effect_subtype} ({@code effects.c}) keeps a number only when
     * {@code lv < INT_MAX && lv > INT_MIN}, and returns -1 otherwise, which
     * {@code grab_effect_data} ({@code init.c}) refuses. So {@code 2147483646} is the largest enchant
     * figure accepted (bits 2 and 4: to-damage and armour), and {@code INT_MAX} itself and every
     * larger figure are refused. Before the 261218 fix Java clamped these to {@code INT_MAX} and read
     * them as all three enchantments.
     *
     * <p>Function enchantFigureOfIntMaxOrMoreIsRefused coded on 261218, commented in full on 261218.
     */
    @Test
    void enchantFigureOfIntMaxOrMoreIsRefused() throws Exception {
        assertTrue(enchant("2147483646").isEqual(set(EffectEnchant.EE_TODAM, EffectEnchant.EE_TOAC)));
        assertTrue(refused(d("effect", 4, "ENCHANT", "2147483647")).getMessage().contains("line: 4"));
        refused(d("effect", 1, "ENCHANT", "2147483648"));
        refused(d("effect", 1, "ENCHANT", "99999999999"));
    }

    /**
     * The same C bound applied to the index kinds: a stat, nourish or glyph figure of
     * {@code INT_MAX} or more is refused, as {@code effect_subtype} ({@code effects.c}) refuses it.
     * In C an in-range figure is stored as it is, but these are past the end of every list, so the
     * port refuses them anyway; this pins that the clamp does not wrap any of them into range.
     *
     * <p>Function indexKindFigureOfIntMaxOrMoreIsRefused coded on 261218, commented in full on
     * 261218.
     */
    @Test
    void indexKindFigureOfIntMaxOrMoreIsRefused() {
        for (String effect : List.of("GAIN_STAT", "NOURISH", "GLYPH")) {
            for (String token : List.of("2147483647", "2147483648", "99999999999")) {
                refused(d("effect", 1, effect, token));
            }
        }
    }
}
