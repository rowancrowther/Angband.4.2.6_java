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
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.middle.enums.EffectBaseType;
import uk.co.jackoftradesltd.middle.enums.EffectEnum;
import uk.co.jackoftradesltd.middle.numerics.Random;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link Effect}'s delegating accessors and its copy, along with {@link Expression}'s dice
 * string.
 *
 * <p>{@code isAim}, {@code getInfo} and {@code getDescription} all read from the effect's identity
 * rather than from the effect itself — C keeps the same information in its {@code effect_kind}
 * table. Each is therefore guarded by {@link Effect#isValid()}, and the guard is the part worth
 * testing: an effect whose identity is the {@code EF_NONE} placeholder or the {@code EF_MAX}
 * sentinel is not a real effect, and must answer harmlessly rather than reach through to a table row
 * that means nothing.
 *
 * @author Rowan Crowther
 */
class EffectAccessorsTest {

    /**
     * Builds an effect around one identity, with everything else empty.
     *
     * @param index the effect's identity
     * @return the effect
     */
    private static Effect effect(EffectEnum index) {
        return new Effect(index, new Random(0, 1, 1, 1, false), "1d1", 0, 0,
                EffectSubTypeEnum.EST_PROJ,
                new EffectSubTypeWrapper(ProjectionEnum.PROJ_ACID),
                0, 0, new ArrayList<>(), "a message");
    }

    /**
     * Asks whether an effect is aimed when it is the only one in its list.
     *
     * @param e the effect
     * @return {@code e.isAim} over a one-element list
     */
    private static boolean aimAlone(Effect e) {
        return e.isAim(List.of(e));
    }

    /**
     * The three accessors that read the effect's identity.
     */
    @Nested
    @DisplayName("identity-backed accessors")
    class IdentityBacked {

        /**
         * A real effect answers from its table row: a bolt is aimed, and carries the damage label
         * the description code prints.
         */
        @Test
        @DisplayName("a real effect answers from its identity")
        void realEffectAnswers() {
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertTrue(bolt.isValid());
            assertTrue(aimAlone(bolt), "a bolt is aimed at something");
            assertEquals("dam", bolt.getInfo());
        }

        /**
         * Not every real effect is aimed, so the aim test is reading the row rather than answering
         * true for anything valid.
         */
        @Test
        @DisplayName("an unaimed effect reports so")
        void unaimedEffectReportsFalse() {
            Effect bolt = effect(EffectEnum.EF_BOLT);
            Effect unaimed = effect(EffectEnum.EF_HEAL_HP);

            assertTrue(aimAlone(bolt));
            assertFalse(aimAlone(unaimed));
        }

        /**
         * A valid effect whose {@code list-effects.h} info column is {@code NULL} has no label, so
         * {@code effect_info} returns {@code NULL} and callers such as {@code player-spell.c} return
         * early on it. The port must answer null, not an empty string, while still being valid.
         */
        @Test
        @DisplayName("a valid effect with no info label answers null")
        void validEffectWithNoLabel() {
            Effect random = effect(EffectEnum.EF_RANDOM);
            Effect nourish = effect(EffectEnum.EF_NOURISH);

            assertAll(
                    () -> assertTrue(random.isValid()),
                    () -> assertNull(random.getInfo()),
                    () -> assertTrue(nourish.isValid()),
                    () -> assertNull(nourish.getInfo()));
        }

        /**
         * Info labels, taken from the info column of {@code list-effects.h}, for effects whose row has
         * one: {@code EF_DAMAGE} "hurt", {@code EF_HEAL_HP} "heal", {@code EF_TIMED_INC} "dur".
         */
        @Test
        @DisplayName("labelled effects return the info column of their row")
        void labelledEffectsReturnTheirLabel() {
            assertAll(
                    () -> assertEquals("hurt", effect(EffectEnum.EF_DAMAGE).getInfo()),
                    () -> assertEquals("heal", effect(EffectEnum.EF_HEAL_HP).getInfo()),
                    () -> assertEquals("dur", effect(EffectEnum.EF_TIMED_INC).getInfo()),
                    () -> assertEquals("dam", effect(EffectEnum.EF_BOLT).getInfo()));
        }

        /**
         * Descriptions, taken from the description column of {@code list-effects.h}. A valid effect
         * answers its template, including an effect with no info label such as {@code EF_NOURISH}.
         */
        @Test
        @DisplayName("a real effect returns the description column of its row")
        void descriptionComesFromTheRow() {
            assertAll(
                    () -> assertEquals("does %s damage to the player",
                            effect(EffectEnum.EF_DAMAGE).getDescription()),
                    () -> assertEquals("heals %s hitpoints%s", effect(EffectEnum.EF_HEAL_HP).getDescription()),
                    () -> assertEquals("casts a bolt of %s dealing %s damage",
                            effect(EffectEnum.EF_BOLT).getDescription()),
                    () -> assertEquals("%s for %s turns (%s percent)",
                            effect(EffectEnum.EF_NOURISH).getDescription()));
        }

        /**
         * {@code effect_valid} is {@code index > EF_NONE && index < EF_MAX}, so every constant of
         * the enum is valid except those two ends. A valid effect's description is never null,
         * because no row of {@code list-effects.h} has a {@code NULL} description, and it answers
         * the same aim test as its table row when it is alone in its list.
         */
        @Test
        @DisplayName("every constant is valid except EF_NONE and EF_MAX")
        void validityAcrossTheWholeEnum() {
            for (EffectEnum e : EffectEnum.values()) {
                Effect eff = effect(e);
                boolean ends = e == EffectEnum.EF_NONE || e == EffectEnum.EF_MAX;

                assertEquals(!ends, eff.isValid(), e + " validity");
                if (ends) {
                    assertNull(eff.getDescription(), e + " description");
                    assertFalse(aimAlone(eff), e + " aim");
                } else {
                    assertNotNull(eff.getDescription(), e + " description");
                    assertEquals(e.getAim(), aimAlone(eff), e + " aim");
                }
            }
        }

        /**
         * The placeholder identity is not a real effect. Both accessors take their guarded exit —
         * {@code false} and {@code null} — rather than reading a row that describes nothing.
         */
        @Test
        @DisplayName("the placeholder identity answers harmlessly")
        void placeholderIsGuarded() {
            Effect none = effect(EffectEnum.EF_NONE);

            assertFalse(none.isValid());
            assertFalse(aimAlone(none));
            assertNull(none.getInfo());
        }

        /**
         * So does the count sentinel at the far end of the enum, which is the other value
         * {@link Effect#isValid()} excludes.
         */
        @Test
        @DisplayName("the count sentinel answers harmlessly too")
        void sentinelIsGuarded() {
            Effect max = effect(EffectEnum.EF_MAX);

            assertFalse(max.isValid());
            assertFalse(aimAlone(max));
            assertNull(max.getInfo());
        }
    }

    /**
     * {@code isAim} over a list, derived from {@code effect_aim} in {@code effects.c}: an invalid
     * head is false at once, otherwise the walk starts at the effect itself and runs to the end of
     * the chain.
     */
    @Nested
    @DisplayName("isAim over a chain")
    class IsAimChain {

        /**
         * The walk is inclusive of the starting effect, so a lone aimed effect is aimed.
         */
        @Test
        @DisplayName("the starting effect is tested itself")
        void startIsInclusive() {
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertTrue(bolt.isAim(List.of(bolt)));
        }

        /**
         * The last element of the chain is still reached.
         */
        @Test
        @DisplayName("an aimed effect at the end is reached from an earlier one")
        void laterEffectCounts() {
            Effect heal = effect(EffectEnum.EF_HEAL_HP);
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertTrue(heal.isAim(List.of(heal, bolt)));
        }

        /**
         * Only effects from the starting point onward count, so an aimed effect before it is
         * ignored.
         */
        @Test
        @DisplayName("effects before the starting one are ignored")
        void earlierEffectIgnored() {
            Effect bolt = effect(EffectEnum.EF_BOLT);
            Effect heal = effect(EffectEnum.EF_HEAL_HP);

            assertFalse(heal.isAim(List.of(bolt, heal)));
            assertTrue(bolt.isAim(List.of(bolt, heal)));
        }

        /**
         * An invalid head is false even though a valid aimed effect follows, because C returns
         * before it walks.
         */
        @Test
        @DisplayName("an invalid head is false despite an aimed successor")
        void invalidHeadShortCircuits() {
            Effect none = effect(EffectEnum.EF_NONE);
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertFalse(none.isAim(List.of(none, bolt)));
            assertTrue(bolt.isAim(List.of(none, bolt)));
        }

        /**
         * An invalid effect in the middle of the chain is passed over, and the aimed effect behind
         * it is still found.
         */
        @Test
        @DisplayName("an invalid effect mid-chain does not stop the walk")
        void invalidMiddleSkipped() {
            Effect heal = effect(EffectEnum.EF_HEAL_HP);
            Effect none = effect(EffectEnum.EF_NONE);
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertTrue(heal.isAim(List.of(heal, none, bolt)));
        }

        /**
         * A chain with nothing aimed in it is false.
         */
        @Test
        @DisplayName("a chain with no aimed effect is false")
        void noneAimed() {
            Effect heal = effect(EffectEnum.EF_HEAL_HP);
            Effect damage = effect(EffectEnum.EF_DAMAGE);

            assertFalse(heal.isAim(List.of(heal, damage)));
        }

        /**
         * An effect that is not in the list has no position to start from. C cannot express this;
         * the port answers false.
         */
        @Test
        @DisplayName("an effect outside the list is false")
        void notInList() {
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertFalse(bolt.isAim(List.of(effect(EffectEnum.EF_BOLT))));
        }

        /**
         * C's chain walk starts at the node it is handed, and two nodes with the same contents are still two
         * nodes. Two heals that are equal in value but are different instances must each start at their own
         * position, so the second one does not see the bolt that sits between them.
         */
        @Test
        @DisplayName("an equal effect earlier in the list does not supply the starting position")
        void equalEarlierEffectIsNotTheStart() {
            Effect firstHeal = effect(EffectEnum.EF_HEAL_HP);
            Effect bolt = effect(EffectEnum.EF_BOLT);
            Effect secondHeal = effect(EffectEnum.EF_HEAL_HP);
            List<Effect> chain = List.of(firstHeal, bolt, secondHeal);

            assertAll(
                    () -> assertEquals(firstHeal, secondHeal),
                    () -> assertTrue(firstHeal.isAim(chain)),
                    () -> assertFalse(secondHeal.isAim(chain)));
        }
    }

    /**
     * The copy, which duplicates the mutable parts and shares the identity.
     *
     * <p>What a test can observe is the magnitude dice and the expression list, both through their
     * getters, and the identity-backed answers, which must survive the copy unchanged. The effect
     * no longer holds recharge or duration dice, which belong to its owner.
     */
    @Nested
    @DisplayName("copy")
    class Copy {

        /**
         * The magnitude dice are copied rather than shared, so the two effects can be re-diced
         * independently.
         */
        @Test
        @DisplayName("the magnitude dice are duplicated")
        void diceDuplicated() {
            Effect original = effect(EffectEnum.EF_BOLT);
            Effect duplicate = original.copy();

            assertNotSame(original, duplicate);
            assertNotSame(original.getDice(), duplicate.getDice());
            assertEquals(original.getDice().getSides(), duplicate.getDice().getSides());
        }

        /**
         * The expression list is a new list, so adding to the copy leaves the original alone. The
         * entries it starts with are equal to the original's.
         */
        @Test
        @DisplayName("the expression list is independent of the original's")
        void expressionListIndependent() {
            Effect original = effect(EffectEnum.EF_BOLT);
            Expression first = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2");
            original.addExpression(first);

            Effect duplicate = original.copy();
            duplicate.addExpression(new Expression("C", EffectBaseType.EFB_SPELL_POWER, "+ 1"));

            assertAll(
                    () -> assertNotSame(original.getExpression(), duplicate.getExpression()),
                    () -> assertEquals(List.of(first), original.getExpression()),
                    () -> assertEquals(2, duplicate.getExpression().size()),
                    () -> assertEquals(first, duplicate.getExpression().getFirst()));
        }

        /**
         * Each entry in the copy's expression list is a copy of the original's entry, not the same
         * object, so changing an entry's dice string on the copy leaves the original's entry alone.
         */
        @Test
        @DisplayName("the expression entries are copied, not shared")
        void expressionEntriesAreCopies() {
            Effect original = effect(EffectEnum.EF_BOLT);
            Expression first = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2");
            original.addExpression(first);

            Effect duplicate = original.copy();
            Expression copied = duplicate.getExpression().getFirst();
            copied.setDiceString("$B+1");

            assertAll(
                    () -> assertNotSame(first, copied),
                    () -> assertNotEquals(first, copied),
                    () -> assertEquals(new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2"), first));
        }

        /**
         * An effect with no sub-type has a null payload, as an {@code effect:} line with one field
         * produces. Copying it must not throw, and the copy holds a payload of its own; the source
         * is left as it was.
         */
        @Test
        @DisplayName("an effect with no sub-type payload copies without throwing")
        void nullValueCopies() {
            Effect original = new Effect();
            original.setIndex(EffectEnum.EF_HEAL_HP);

            Effect duplicate = assertDoesNotThrow(original::copy);

            assertAll(
                    () -> assertNotNull(duplicate.getValue()),
                    () -> assertNull(original.getValue()),
                    () -> assertEquals(EffectEnum.EF_HEAL_HP, duplicate.getIndex()));
        }

        /**
         * The identity is shared rather than copied, because it is what the effect <em>is</em>: two
         * copies of a bolt must both be a bolt, and must both answer from the same table row.
         */
        @Test
        @DisplayName("the identity survives the copy")
        void identitySurvives() {
            Effect original = effect(EffectEnum.EF_BOLT);
            Effect duplicate = original.copy();

            assertTrue(duplicate.isValid());
            assertEquals(aimAlone(original), aimAlone(duplicate));
            assertEquals(original.getInfo(), duplicate.getInfo());
            assertEquals(original.getDescription(), duplicate.getDescription());
        }

        /**
         * Copying an invalid effect keeps it invalid, rather than promoting it to something the
         * guards would let through.
         */
        @Test
        @DisplayName("an invalid effect copies as invalid")
        void invalidStaysInvalid() {
            Effect duplicate = effect(EffectEnum.EF_NONE).copy();

            assertFalse(duplicate.isValid());
            assertNull(duplicate.getInfo());
        }
    }

    /**
     * An effect built with the no-argument constructor, before any index is set. C's effect is
     * zeroed on allocation, so its index is 0, {@code EF_NONE}, and {@code effect_valid} is false.
     * The port holds null instead, and every guard must treat it as invalid rather than reach
     * through it.
     */
    @Nested
    @DisplayName("an effect with no index yet")
    class NoIndexYet {

        /**
         * The guard itself: null is invalid, as C's zero index is.
         */
        @Test
        @DisplayName("is invalid")
        void freshEffectIsInvalid() {
            assertFalse(new Effect().isValid());
        }

        /**
         * The two table readers return null, as they do for {@code EF_NONE}, rather than throwing.
         */
        @Test
        @DisplayName("has no info label or description")
        void labelsAreNull() {
            Effect fresh = new Effect();

            assertAll(
                    () -> assertNull(fresh.getInfo()),
                    () -> assertNull(fresh.getDescription()));
        }

        /**
         * As the head of a chain it is false at once, as an invalid head is in C.
         */
        @Test
        @DisplayName("as the head of a chain is not aimed")
        void freshHeadIsNotAimed() {
            Effect fresh = new Effect();
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertFalse(fresh.isAim(List.of(fresh, bolt)));
        }

        /**
         * Later in a chain it is passed over like any invalid effect: it does not throw, and an
         * aimed effect behind it is still found.
         */
        @Test
        @DisplayName("later in a chain is skipped")
        void freshLaterEffectIsSkipped() {
            Effect heal = effect(EffectEnum.EF_HEAL_HP);
            Effect fresh = new Effect();
            Effect bolt = effect(EffectEnum.EF_BOLT);

            assertAll(
                    () -> assertFalse(heal.isAim(List.of(heal, fresh))),
                    () -> assertTrue(heal.isAim(List.of(heal, fresh, bolt))));
        }

        /**
         * Once an index is set it answers from the table row like any other effect.
         */
        @Test
        @DisplayName("becomes valid when an index is set")
        void settingIndexMakesItValid() {
            Effect fresh = new Effect();
            fresh.setIndex(EffectEnum.EF_BOLT);

            assertAll(
                    () -> assertTrue(fresh.isValid()),
                    () -> assertEquals("dam", fresh.getInfo()));
        }
    }

    /**
     * {@link Effect#resetExpressions()}, which the effect assembler calls on every {@code dice:}
     * line.
     */
    @Nested
    @DisplayName("resetExpressions")
    class ResetExpressions {

        /**
         * Every entry is removed, and the live list that {@link Effect#getExpression()} returns is
         * the one that was emptied.
         */
        @Test
        @DisplayName("empties the expression list")
        void emptiesTheList() {
            Effect e = effect(EffectEnum.EF_BOLT);
            List<Expression> live = e.getExpression();
            e.addExpression(new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2"));
            e.addExpression(new Expression("C", EffectBaseType.EFB_SPELL_POWER, "+ 1"));

            e.resetExpressions();

            assertAll(
                    () -> assertTrue(e.getExpression().isEmpty()),
                    () -> assertSame(live, e.getExpression()));
        }

        /**
         * Expressions added after a reset are the only ones in the list.
         */
        @Test
        @DisplayName("later additions start from an empty list")
        void additionsAfterResetStartFresh() {
            Effect e = effect(EffectEnum.EF_BOLT);
            Expression stale = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2");
            Expression fresh = new Expression("C", EffectBaseType.EFB_SPELL_POWER, "+ 1");
            e.addExpression(stale);

            e.resetExpressions();
            e.addExpression(fresh);

            assertEquals(List.of(fresh), e.getExpression());
        }

        /**
         * Resetting an effect with no expressions does nothing and does not throw.
         */
        @Test
        @DisplayName("on an empty list is harmless")
        void emptyListStaysEmpty() {
            Effect e = new Effect();

            assertDoesNotThrow(e::resetExpressions);
            assertTrue(e.getExpression().isEmpty());
        }
    }

    /**
     * {@link Effect#addExpression(Expression)}, which appends to the effect's own list.
     */
    @Nested
    @DisplayName("addExpression")
    class AddExpression {

        /**
         * Entries are appended in call order, and are visible through the live list that
         * {@link Effect#getExpression()} returns.
         */
        @Test
        @DisplayName("entries are appended in order")
        void appendsInOrder() {
            Effect e = effect(EffectEnum.EF_BOLT);
            Expression first = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2");
            Expression second = new Expression("C", EffectBaseType.EFB_SPELL_POWER, "+ 1");

            e.addExpression(first);
            e.addExpression(second);

            assertEquals(List.of(first, second), e.getExpression());
        }
    }

    /**
     * {@link Expression}'s dice string, which the constructor does not take.
     *
     * <p>There is no accessor for it — the field is written by the parser and read by the effect
     * evaluation, neither of which goes through a getter — so these tests reach it by reflection.
     * That is the only way to show that {@link Expression#copy()} carries it, which matters because
     * the copy assigns it after construction rather than passing it through, and an omission there
     * would leave a copied expression pointing at no dice at all.
     */
    @Nested
    @DisplayName("Expression dice string")
    class ExpressionDiceString {

        /**
         * Reads an expression's dice string, which has no accessor.
         *
         * @param expression the expression to read
         * @return its dice string, or {@code null} if it has none
         * @throws Exception if the field cannot be reached
         */
        private String diceStringOf(Expression expression) throws Exception {
            Field field = Expression.class.getDeclaredField("diceString");
            field.setAccessible(true);
            return (String) field.get(expression);
        }

        /**
         * A fresh expression has none, because the constructor takes the three fields that identify
         * it and not the dice it feeds.
         *
         * @throws Exception if the field cannot be reached
         */
        @Test
        @DisplayName("a fresh expression has no dice string")
        void freshHasNone() throws Exception {
            assertNull(diceStringOf(new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2")));
        }

        /**
         * Setting it stores it.
         *
         * @throws Exception if the field cannot be reached
         */
        @Test
        @DisplayName("the dice string is stored")
        void diceStringStored() throws Exception {
            Expression expression = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2");
            expression.setDiceString("$B+2d4");

            assertEquals("$B+2d4", diceStringOf(expression));
        }

        /**
         * And the copy carries it across, along with the three identifying fields.
         *
         * @throws Exception if the field cannot be reached
         */
        @Test
        @DisplayName("a copy carries the dice string")
        void copyCarriesDiceString() throws Exception {
            Expression original = new Expression("B", EffectBaseType.EFB_PLAYER_LEVEL, "* 2");
            original.setDiceString("$B+2d4");

            Expression duplicate = original.copy();

            assertNotSame(original, duplicate);
            assertEquals("$B+2d4", diceStringOf(duplicate));
        }
    }
}
