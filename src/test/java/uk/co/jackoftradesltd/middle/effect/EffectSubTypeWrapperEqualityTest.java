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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.enums.EffectEnchant;
import uk.co.jackoftradesltd.middle.enums.EffectNourish;
import uk.co.jackoftradesltd.middle.enums.GlyphType;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.monsters.enums.MonTimed;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link EffectSubTypeWrapper#equals(Object)} and {@link EffectSubTypeWrapper#hashCode()}.
 *
 * <p>In C the sub-type is one int, {@code effect->subtype}, so there is no wrapper to compare. The expectations
 * come from the Javadoc contract: two wrappers are equal when they have the same sub-type and the same payload
 * for it, only the live payload is compared, and equal wrappers hash alike. Every payload that can be built
 * without a loaded registry is covered; the {@code Summon} and {@code PlayerShape} payloads compare by those
 * classes' own {@code equals}, which {@code TrapKindReloadEqualityTest} pins with real data.
 *
 * <p>Class EffectSubTypeWrapperEqualityTest coded on 261203, commented in full on 261203.
 *
 * @author Rowan Crowther
 */
class EffectSubTypeWrapperEqualityTest {

    private static Flag<EffectEnchant> enchant(boolean on) {
        Flag<EffectEnchant> flag = new Flag<>(EffectEnchant.class);
        if (on) flag.on(EffectEnchant.values()[1]);
        return flag;
    }

    /**
     * Checks one payload kind: two wrappers built from the same value are equal and hash alike, and one built
     * from a different value is not equal.
     */
    private static Executable payload(String label, EffectSubTypeWrapper a, EffectSubTypeWrapper sameAsA,
                                      EffectSubTypeWrapper different) {
        return () -> assertAll(label,
                () -> assertEquals(a, sameAsA, "same payload"),
                () -> assertEquals(a.hashCode(), sameAsA.hashCode(), "same hash"),
                () -> assertEquals(a, a.copy(), "its copy"),
                () -> assertEquals(a.hashCode(), a.copy().hashCode(), "its copy's hash"),
                () -> assertNotEquals(a, different, "different payload"));
    }

    @Test
    @DisplayName("each payload kind compares by its own value")
    void everyPayloadKind() {
        assertAll(
                payload("EST_NONE",
                        new EffectSubTypeWrapper(EffectSubTypeEnum.EST_NONE),
                        new EffectSubTypeWrapper(EffectSubTypeEnum.EST_NONE),
                        new EffectSubTypeWrapper(GlyphType.values()[0])),
                payload("EST_PROJ",
                        new EffectSubTypeWrapper(ProjectionEnum.PROJ_ACID),
                        new EffectSubTypeWrapper(ProjectionEnum.PROJ_ACID),
                        new EffectSubTypeWrapper(ProjectionEnum.PROJ_FIRE)),
                payload("EST_TMD",
                        new EffectSubTypeWrapper(TimedEffect.values()[0]),
                        new EffectSubTypeWrapper(TimedEffect.values()[0]),
                        new EffectSubTypeWrapper(TimedEffect.values()[1])),
                payload("EST_NOURISH",
                        new EffectSubTypeWrapper(EffectNourish.values()[0]),
                        new EffectSubTypeWrapper(EffectNourish.values()[0]),
                        new EffectSubTypeWrapper(EffectNourish.values()[1])),
                payload("EST_MON_TMD",
                        new EffectSubTypeWrapper(MonTimed.values()[0]),
                        new EffectSubTypeWrapper(MonTimed.values()[0]),
                        new EffectSubTypeWrapper(MonTimed.values()[1])),
                payload("EST_SUMMON_SPEC",
                        new EffectSubTypeWrapper(SummonType.values()[0]),
                        new EffectSubTypeWrapper(SummonType.values()[0]),
                        new EffectSubTypeWrapper(SummonType.values()[1])),
                payload("EST_STAT",
                        new EffectSubTypeWrapper(Stats.values()[0]),
                        new EffectSubTypeWrapper(Stats.values()[0]),
                        new EffectSubTypeWrapper(Stats.values()[1])),
                payload("EST_ENCHANT",
                        new EffectSubTypeWrapper(enchant(true)),
                        new EffectSubTypeWrapper(enchant(true)),
                        new EffectSubTypeWrapper(enchant(false))),
                payload("EST_EARTHQUAKE",
                        new EffectSubTypeWrapper(Earthquake.values()[0]),
                        new EffectSubTypeWrapper(Earthquake.values()[0]),
                        new EffectSubTypeWrapper(Earthquake.values()[1])),
                payload("EST_GLYPH",
                        new EffectSubTypeWrapper(GlyphType.values()[0]),
                        new EffectSubTypeWrapper(GlyphType.values()[0]),
                        new EffectSubTypeWrapper(GlyphType.values()[1])),
                payload("EST_TELEPORT",
                        EffectSubTypeWrapper.teleport(true),
                        EffectSubTypeWrapper.teleport(true),
                        EffectSubTypeWrapper.teleport(false)),
                payload("EST_TELEPORT_TO",
                        EffectSubTypeWrapper.teleportTo(true),
                        EffectSubTypeWrapper.teleportTo(true),
                        EffectSubTypeWrapper.teleportTo(false)));
    }

    @Test
    @DisplayName("a teleport-to wrapper that may be cast equals itself, its copy and a twin")
    void teleportToWithFlagSetEqualsItself() {
        // Regression: the branch once compared the other wrapper's teleport flag with this one's teleport-to
        // flag, so a SELF wrapper was unequal to everything, itself included.
        EffectSubTypeWrapper a = EffectSubTypeWrapper.teleportTo(true);

        assertAll(
                () -> assertEquals(a, a),
                () -> assertEquals(a, a.copy()),
                () -> assertEquals(a, EffectSubTypeWrapper.teleportTo(true)));
    }

    @Test
    @DisplayName("wrappers with different sub-types are unequal even when both flags read false")
    void differentSubTypesAreUnequal() {
        assertAll(
                () -> assertNotEquals(EffectSubTypeWrapper.teleport(false), EffectSubTypeWrapper.teleportTo(false)),
                () -> assertNotEquals(new EffectSubTypeWrapper(Stats.values()[0]),
                        new EffectSubTypeWrapper(GlyphType.values()[0])),
                () -> assertNotEquals(new EffectSubTypeWrapper(EffectSubTypeEnum.EST_NONE),
                        new EffectSubTypeWrapper(Earthquake.values()[0])));
    }

    @Test
    @DisplayName("equals and hashCode never throw, whichever sub-type is live")
    void neverThrows() {
        List<EffectSubTypeWrapper> wrappers = new ArrayList<>(List.of(
                new EffectSubTypeWrapper(EffectSubTypeEnum.EST_NONE),
                new EffectSubTypeWrapper(ProjectionEnum.PROJ_ACID),
                new EffectSubTypeWrapper(TimedEffect.values()[0]),
                new EffectSubTypeWrapper(Stats.values()[0]),
                new EffectSubTypeWrapper(GlyphType.values()[0]),
                EffectSubTypeWrapper.teleport(true),
                EffectSubTypeWrapper.teleportTo(true)));

        List<Executable> checks = new ArrayList<>();
        for (EffectSubTypeWrapper a : wrappers) {
            checks.add(a::hashCode);
            for (EffectSubTypeWrapper b : wrappers) checks.add(() -> a.equals(b));
        }

        assertAll(checks);
    }

    @Test
    @DisplayName("a wrapper equals itself, never null and never another type")
    void identityNullAndType() {
        EffectSubTypeWrapper a = new EffectSubTypeWrapper(Stats.values()[0]);

        assertAll(
                () -> assertEquals(a, a),
                () -> assertNotEquals(null, a),
                () -> assertNotEquals("wrapper", a));
    }
}
