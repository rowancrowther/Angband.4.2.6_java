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

package uk.co.jackoftradesltd.middle.effect;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.middle.enums.EffectBaseType;
import uk.co.jackoftradesltd.middle.enums.EffectEnum;
import uk.co.jackoftradesltd.middle.numerics.Random;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link Effect#equals(Object)}, {@link Effect#hashCode()}, {@link Expression#equals(Object)} and
 * {@link Expression#hashCode()}.
 *
 * <p>C compares effects by pointer, so there is no C result to copy ({@code object_effect_is_known} in
 * {@code obj-knowledge.c} tests {@code obj->effect == obj->known->effect}). The Java methods compare by value so
 * that records from separate loads of a data file are equal; the expectations here come from that Javadoc
 * contract. The places that mirror a C pointer comparison, {@code ItemObject.effectIsKnown} and
 * {@link Effect#isAim(List)}, are pinned in {@code ItemObjectMergeHelpersTest} and {@code EffectAccessorsTest}.
 *
 * <p>Class EffectValueEqualityTest coded on 261203, commented in full on 261203.
 *
 * @author Rowan Crowther
 */
class EffectValueEqualityTest {

    /**
     * The eleven constructor arguments with defaults, so a test changes one field and builds.
     */
    private static final class Spec {
        EffectEnum index = EffectEnum.EF_BOLT;
        String dice = "1d4";
        String diceString = "1d4";
        int y = 1;
        int x = 2;
        EffectSubTypeEnum subType = EffectSubTypeEnum.EST_PROJ;
        ProjectionEnum projection = ProjectionEnum.PROJ_ACID;
        int radius = 3;
        int otherParameter = 4;
        List<Expression> expression = new ArrayList<>(List.of(expression()));
        String msg = "a message";

        Effect build() {
            return new Effect(index, Random.parseStr(dice), diceString, y, x, subType,
                    new EffectSubTypeWrapper(projection), radius, otherParameter, expression, msg);
        }
    }

    private static Expression expression() {
        return new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "+ 5");
    }

    /**
     * Value equality over the eleven fields of an effect.
     */
    @Nested
    @DisplayName("Effect")
    class EffectEquality {

        @Test
        @DisplayName("two effects built from separate but equal arguments are equal and hash alike")
        void separateEqualEffectsAreEqual() {
            Effect a = new Spec().build();
            Effect b = new Spec().build();

            assertAll(
                    () -> assertEquals(a, b),
                    () -> assertEquals(a.hashCode(), b.hashCode()));
        }

        @Test
        @DisplayName("an effect equals itself, never null and never another type")
        void identityNullAndType() {
            Effect a = new Spec().build();

            assertAll(
                    () -> assertEquals(a, a),
                    () -> assertNotEquals(null, a),
                    () -> assertNotEquals("effect", a));
        }

        @Test
        @DisplayName("changing any one of the eleven fields makes two effects unequal")
        void everyFieldMatters() {
            Map<String, Consumer<Spec>> changes = new LinkedHashMap<>();
            changes.put("index", s -> s.index = EffectEnum.EF_HEAL_HP);
            changes.put("dice", s -> s.dice = "1d6");
            changes.put("diceString", s -> s.diceString = "other");
            changes.put("y", s -> s.y = 9);
            changes.put("x", s -> s.x = 9);
            changes.put("subType", s -> s.subType = EffectSubTypeEnum.EST_NONE);
            changes.put("value", s -> s.projection = ProjectionEnum.PROJ_FIRE);
            changes.put("radius", s -> s.radius = 9);
            changes.put("otherParameter", s -> s.otherParameter = 9);
            changes.put("expression", s -> s.expression = new ArrayList<>());
            changes.put("msg", s -> s.msg = "other");

            Effect base = new Spec().build();
            List<Executable> checks = new ArrayList<>();
            changes.forEach((field, change) -> checks.add(() -> {
                Spec spec = new Spec();
                change.accept(spec);
                assertNotEquals(base, spec.build(), field + " should make the effects unequal");
            }));

            assertEquals(11, changes.size());
            assertAll(checks);
        }

        @Test
        @DisplayName("expressions compare by value, so separate equal ones make effects equal")
        void expressionsCompareByValue() {
            Spec a = new Spec();
            a.expression = new ArrayList<>(List.of(expression()));
            Spec b = new Spec();
            b.expression = new ArrayList<>(List.of(expression()));

            assertEquals(a.build(), b.build());
        }

        @Test
        @DisplayName("a copy equals the effect it was made from")
        void copyIsEqual() {
            Effect a = new Spec().build();

            assertAll(
                    () -> assertEquals(a, a.copy()),
                    () -> assertEquals(a.hashCode(), a.copy().hashCode()));
        }
    }

    /**
     * Value equality over the three fields of an expression.
     */
    @Nested
    @DisplayName("Expression")
    class ExpressionEquality {

        @Test
        @DisplayName("two expressions built from the same arguments are equal and hash alike")
        void separateEqualExpressionsAreEqual() {
            assertAll(
                    () -> assertEquals(expression(), expression()),
                    () -> assertEquals(expression().hashCode(), expression().hashCode()));
        }

        @Test
        @DisplayName("an expression equals itself, never null and never another type")
        void identityNullAndType() {
            Expression a = expression();

            assertAll(
                    () -> assertEquals(a, a),
                    () -> assertNotEquals(null, a),
                    () -> assertNotEquals("expression", a));
        }

        @Test
        @DisplayName("the letter, the base and the operations each matter")
        void everyFieldMatters() {
            assertAll(
                    () -> assertNotEquals(expression(), new Expression("C", EffectBaseType.EFB_PLAYER_LEVEL, "+ 5")),
                    () -> assertNotEquals(expression(), new Expression("B", EffectBaseType.EFB_SPELL_POWER, "+ 5")),
                    () -> assertNotEquals(expression(), new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "+ 6")));
        }

        /**
         * A null letter, base or operation chain is compared as a value, not dereferenced: it equals
         * another null in the same place, differs from a real value in either direction, and hashes
         * alike when equal. The constructor accepts null, so a hand-built expression can hold one.
         */
        @Test
        @DisplayName("a null letter, base or operations is compared without throwing")
        void nullFieldsAreComparedAsValues() {
            Expression noLetter = new Expression(null, EffectBaseType.EFB_PLAYER_LEVEL, "+ 5");
            Expression noBase = new Expression("B", null, "+ 5");
            Expression noOperations = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, null);

            assertAll(
                    () -> assertEquals(noLetter, new Expression(null, EffectBaseType.EFB_PLAYER_LEVEL, "+ 5")),
                    () -> assertEquals(noLetter.hashCode(),
                            new Expression(null, EffectBaseType.EFB_PLAYER_LEVEL, "+ 5").hashCode()),
                    () -> assertNotEquals(noLetter, expression()),
                    () -> assertNotEquals(expression(), noLetter),
                    () -> assertEquals(noBase, new Expression("B", null, "+ 5")),
                    () -> assertNotEquals(noBase, expression()),
                    () -> assertNotEquals(expression(), noBase),
                    () -> assertEquals(noOperations, new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, null)),
                    () -> assertNotEquals(noOperations, expression()),
                    () -> assertNotEquals(expression(), noOperations));
        }
    }
}
