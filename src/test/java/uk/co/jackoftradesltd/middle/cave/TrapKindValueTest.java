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

package uk.co.jackoftradesltd.middle.cave;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.enums.EffectEnum;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the value behaviour of {@link TrapKind}: the copying constructor, the getters that hand out views and
 * copies, and {@link TrapKind#equals(Object)} with {@link TrapKind#hashCode()}.
 *
 * <p>C never compares two {@code struct trap_kind} by value ({@code square_set_door_lock} in {@code trap.c} tests
 * {@code trap->kind == lock}), so there is no C result to copy. The expectations come from the Javadoc contract
 * instead: two kinds are equal when all 17 fields match, so a kind assembled by a separate load of
 * {@code trap.txt} equals the first, and equal kinds hash alike. The 40-kind reload of the shipped file is pinned
 * in {@code TrapKindReloadEqualityTest}, which needs the parser registries.
 *
 * <p>Class TrapKindValueTest coded on 261203, commented in full on 261203.
 *
 * @author Rowan Crowther
 */
class TrapKindValueTest {

    /**
     * The 17 constructor arguments with defaults, so a test changes one field and builds.
     */
    private static final class Spec {
        String name = "pit";
        String text = "A pit in the floor.";
        String description = "pit";
        String message = "You fall into a pit!";
        String messageOnSave = "You float gently down.";
        String messageOnFailure = "You are hurt.";
        String messageOnExtraEffect = "Spikes!";
        int index = 3;
        AngbandDisplayCharacter glyph = new AngbandDisplayCharacter('^', ColourEnum.COLOUR_RED);
        int rarity = 1;
        int minDepth = 2;
        int maxNum = 4;
        String power = "1d4";
        Flag<TrapEnum> flags = new Flag<>(TrapEnum.class);
        Flag<ObjectFlag> saveFlags = new Flag<>(ObjectFlag.class);
        List<Effect> effect = new ArrayList<>(List.of(effect(0)));
        List<Effect> effectXtra = new ArrayList<>(List.of(effect(5)));

        TrapKind build() {
            return new TrapKind(name, text, description, message, messageOnSave, messageOnFailure,
                    messageOnExtraEffect, index, glyph, rarity, minDepth, maxNum, Random.parseStr(power), flags,
                    saveFlags, effect, effectXtra);
        }
    }

    /**
     * A bolt effect that differs from another only in {@code y}.
     */
    private static Effect effect(int y) {
        return new Effect(EffectEnum.EF_BOLT, null, null, y, 0, null, null, 0, 0, List.of(), null);
    }

    private static TrapKind kind() {
        return new Spec().build();
    }

    /**
     * What the constructor does with the lists and flag sets it is handed.
     */
    @Nested
    @DisplayName("constructor")
    class Constructor {

        @Test
        @DisplayName("later changes to the caller's lists and flags do not reach the kind")
        void copiesItsArguments() {
            Spec spec = new Spec();
            TrapKind kind = spec.build();

            spec.effect.clear();
            spec.effectXtra.clear();
            spec.flags.on(TrapEnum.values()[1]);
            spec.saveFlags.on(ObjectFlag.values()[1]);

            assertAll(
                    () -> assertEquals(1, kind.getEffect().size()),
                    () -> assertEquals(1, kind.getEffectXtra().size()),
                    () -> assertFalse(kind.getFlags().has(TrapEnum.values()[1])),
                    () -> assertFalse(kind.getSaveFlags().has(ObjectFlag.values()[1])));
        }

        @Test
        @DisplayName("the Effect objects themselves are shared, not copied")
        void effectsAreShared() {
            Spec spec = new Spec();
            Effect first = spec.effect.getFirst();

            assertSame(first, spec.build().getEffect().getFirst());
        }

        @Test
        @DisplayName("a null flag set or effect list becomes an empty one")
        void nullsBecomeEmpty() {
            TrapKind kind = new TrapKind("pit", "t", "pit", "m", "s", "f", "x", 3, null, 1, 2, 4,
                    Random.parseStr("1d4"), null, null, null, null);

            assertAll(
                    () -> assertTrue(kind.getEffect().isEmpty()),
                    () -> assertTrue(kind.getEffectXtra().isEmpty()),
                    () -> assertEquals(new Flag<>(TrapEnum.class), kind.getFlags()),
                    () -> assertEquals(new Flag<>(ObjectFlag.class), kind.getSaveFlags()));
        }

        @Test
        @DisplayName("a kind built with nulls equals one built with empty arguments, and hashes alike")
        void nullsEqualEmpties() {
            Spec empties = new Spec();
            empties.effect = new ArrayList<>();
            empties.effectXtra = new ArrayList<>();
            TrapKind withNulls = new TrapKind("pit", empties.text, "pit", empties.message, empties.messageOnSave,
                    empties.messageOnFailure, empties.messageOnExtraEffect, 3, empties.glyph, 1, 2, 4,
                    Random.parseStr("1d4"), null, null, null, null);
            TrapKind withEmpties = empties.build();

            assertAll(
                    () -> assertEquals(withEmpties, withNulls),
                    () -> assertEquals(withEmpties.hashCode(), withNulls.hashCode()));
        }
    }

    /**
     * The getters that return something other than a field.
     */
    @Nested
    @DisplayName("getters")
    class Getters {

        @Test
        @DisplayName("the effect lists are unmodifiable views")
        void effectListsAreViews() {
            TrapKind kind = kind();

            assertAll(
                    () -> assertThrows(UnsupportedOperationException.class, () -> kind.getEffect().clear()),
                    () -> assertThrows(UnsupportedOperationException.class, () -> kind.getEffectXtra().clear()));
        }

        @Test
        @DisplayName("each flag getter returns a copy, so changing it does not change the kind")
        void flagGettersCopy() {
            TrapKind kind = kind();

            kind.getFlags().on(TrapEnum.values()[1]);
            kind.getSaveFlags().on(ObjectFlag.values()[1]);

            assertAll(
                    () -> assertFalse(kind.getFlags().has(TrapEnum.values()[1])),
                    () -> assertFalse(kind.getSaveFlags().has(ObjectFlag.values()[1])));
        }
    }

    /**
     * Value equality over the 17 fields.
     */
    @Nested
    @DisplayName("equals and hashCode")
    class Equality {

        @Test
        @DisplayName("two kinds built from separate but equal arguments are equal and hash alike")
        void separateEqualKindsAreEqual() {
            TrapKind a = kind();
            TrapKind b = kind();

            assertAll(
                    () -> assertEquals(a, b),
                    () -> assertEquals(a.hashCode(), b.hashCode()));
        }

        @Test
        @DisplayName("a kind equals itself, never null and never another type")
        void identityNullAndType() {
            TrapKind a = kind();

            assertAll(
                    () -> assertEquals(a, a),
                    () -> assertNotEquals(null, a),
                    () -> assertNotEquals("pit", a));
        }

        @Test
        @DisplayName("equals is symmetric")
        void symmetric() {
            TrapKind a = kind();
            TrapKind b = kind();
            Spec other = new Spec();
            other.rarity = 9;
            TrapKind c = other.build();

            assertAll(
                    () -> assertEquals(a.equals(b), b.equals(a)),
                    () -> assertEquals(a.equals(c), c.equals(a)));
        }

        @Test
        @DisplayName("hashCode is the same on every call")
        void hashIsStable() {
            TrapKind a = kind();

            assertEquals(a.hashCode(), a.hashCode());
        }

        @Test
        @DisplayName("changing any one of the 17 fields makes two kinds unequal")
        void everyFieldMatters() {
            Map<String, Consumer<Spec>> changes = new LinkedHashMap<>();
            changes.put("trapKindName", s -> s.name = "other");
            changes.put("text", s -> s.text = "other");
            changes.put("description", s -> s.description = "other");
            changes.put("message", s -> s.message = "other");
            changes.put("messageOnSave", s -> s.messageOnSave = "other");
            changes.put("messageOnFailure", s -> s.messageOnFailure = "other");
            changes.put("messageOnExtraEffect", s -> s.messageOnExtraEffect = "other");
            changes.put("trapKindIndex", s -> s.index = 4);
            changes.put("angbandDisplayCharacter",
                    s -> s.glyph = new AngbandDisplayCharacter('^', ColourEnum.COLOUR_BLUE));
            changes.put("rarity", s -> s.rarity = 9);
            changes.put("minDepth", s -> s.minDepth = 9);
            changes.put("maxNum", s -> s.maxNum = 9);
            changes.put("power", s -> s.power = "1d6");
            changes.put("flags", s -> s.flags.on(TrapEnum.values()[1]));
            changes.put("saveFlags", s -> s.saveFlags.on(ObjectFlag.values()[1]));
            changes.put("effect", s -> s.effect = new ArrayList<>(List.of(effect(7))));
            changes.put("effectXtra", s -> s.effectXtra = new ArrayList<>());

            TrapKind base = kind();
            List<org.junit.jupiter.api.function.Executable> checks = new ArrayList<>();
            changes.forEach((field, change) -> checks.add(() -> {
                Spec spec = new Spec();
                change.accept(spec);
                assertNotEquals(base, spec.build(), field + " should make the kinds unequal");
            }));

            assertEquals(17, changes.size());
            assertAll(checks);
        }

        @Test
        @DisplayName("the same effects in a different order are not equal")
        void effectOrderMatters() {
            Spec ab = new Spec();
            ab.effect = new ArrayList<>(List.of(effect(1), effect(2)));
            Spec ba = new Spec();
            ba.effect = new ArrayList<>(List.of(effect(2), effect(1)));

            assertNotEquals(ab.build(), ba.build());
        }

        @Test
        @DisplayName("separate but equal effects make two kinds equal, with the same hash")
        void effectsCompareByValue() {
            Spec a = new Spec();
            a.effect = new ArrayList<>(List.of(effect(1), effect(2)));
            Spec b = new Spec();
            b.effect = new ArrayList<>(List.of(effect(1), effect(2)));

            TrapKind kindA = a.build();
            TrapKind kindB = b.build();

            assertAll(
                    () -> assertEquals(kindA, kindB),
                    () -> assertEquals(kindA.hashCode(), kindB.hashCode()));
        }
    }
}
