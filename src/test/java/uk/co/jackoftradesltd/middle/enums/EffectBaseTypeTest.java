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

package uk.co.jackoftradesltd.middle.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests {@link EffectBaseType#lookup(String)} against C's {@code effect_value_base_by_name()}
 * in {@code effects.c}.
 *
 * <p>C walks a table of seven rows and compares each row's name with {@code my_stricmp}, so the
 * rows are the expected values. {@link #cRowNames()} reads them out of the C source when it is
 * present, and {@link #C_ROWS} restates them by hand for the tests that must run without it; one
 * test checks the two agree. Neither is derived from {@code EffectBaseType.java}.
 *
 * <p>The accepted deviations (optional {@code EFB_} prefix, sentinels found, null name, and
 * non-ASCII letters folded to ASCII by {@code toUpperCase}) are pinned as such, so a later change
 * to any of them has to be deliberate.
 *
 * <p>Class EffectBaseTypeTest coded and commented in full on 261207, updated on 261209 with the
 * non-ASCII folding pin, the MAX/MAX_SIGHT test and the mixed-case prefix test.
 *
 * @author Rowan Crowther
 */
class EffectBaseTypeTest {

    private static final Path C_SOURCE = Path.of("/home/rowan/Desktop/Angband-4.2.6/src/effects.c");

    /** The seven rows of the {@code value_bases} table, in C's order, with the Java constant each stands for. */
    private static final String[] C_ROWS = {
            "SPELL_POWER", "PLAYER_LEVEL", "DUNGEON_LEVEL", "MAX_SIGHT",
            "WEAPON_DAMAGE", "PLAYER_HP", "MONSTER_PERCENT_HP_GONE"
    };

    private static List<String> cRowNames() throws IOException {
        String text = Files.readString(C_SOURCE);
        int start = text.indexOf("value_bases[] = {");
        int end = text.indexOf("{ NULL, NULL }", start);
        Matcher m = Pattern.compile("\\{\\s*\"([A-Z_]+)\"").matcher(text.substring(start, end));
        List<String> names = new ArrayList<>();
        while (m.find()) names.add(m.group(1));
        return names;
    }

    @Test
    @DisplayName("the hand-written row list matches the C table")
    void restatedRowsMatchC() throws IOException {
        assumeTrue(Files.exists(C_SOURCE), "C source not present");
        assertEquals(List.of(C_ROWS), cRowNames());
    }

    @Test
    @DisplayName("every C row is found by its bare name, in C's order")
    void everyRowFoundByBareName() {
        EffectBaseType[] real = {
                EffectBaseType.EFB_SPELL_POWER, EffectBaseType.EFB_PLAYER_LEVEL,
                EffectBaseType.EFB_DUNGEON_LEVEL, EffectBaseType.EFB_MAX_SIGHT,
                EffectBaseType.EFB_WEAPON_DAMAGE, EffectBaseType.EFB_PLAYER_HP,
                EffectBaseType.EFB_MONSTER_PERCENT_HP_GONE
        };
        assertEquals(real.length, C_ROWS.length);
        for (int i = 0; i < C_ROWS.length; i++) {
            assertSame(real[i], EffectBaseType.lookup(C_ROWS[i]), C_ROWS[i]);
            // The enum order is the table order: constants 1..7 sit between the sentinels.
            assertEquals(i + 1, EffectBaseType.lookup(C_ROWS[i]).ordinal(), C_ROWS[i]);
        }
    }

    @Test
    @DisplayName("the enum holds exactly the seven rows plus the two sentinels")
    void enumHasSevenRowsAndTwoSentinels() {
        assertEquals(C_ROWS.length + 2, EffectBaseType.values().length);
        assertEquals(EffectBaseType.EFB_NONE, EffectBaseType.values()[0]);
        assertEquals(EffectBaseType.EFB_MAX, EffectBaseType.values()[EffectBaseType.values().length - 1]);
    }

    @Test
    @DisplayName("matching ignores ASCII case, as my_stricmp does")
    void caseIsIgnored() {
        assertSame(EffectBaseType.EFB_SPELL_POWER, EffectBaseType.lookup("spell_power"));
        assertSame(EffectBaseType.EFB_MAX_SIGHT, EffectBaseType.lookup("Max_Sight"));
        assertSame(EffectBaseType.EFB_MONSTER_PERCENT_HP_GONE,
                EffectBaseType.lookup("monster_percent_hp_gone"));
        assertSame(EffectBaseType.EFB_PLAYER_HP, EffectBaseType.lookup("pLaYeR_hP"));
    }

    @Test
    @DisplayName("an unknown name finds nothing, as C returns NULL")
    void unknownNameFindsNothing() {
        assertNull(EffectBaseType.lookup("XYZZY"));
        assertNull(EffectBaseType.lookup("PLAYER"));
        assertNull(EffectBaseType.lookup("PLAYER_LEVELS"));
        assertNull(EffectBaseType.lookup("SPELL-POWER"));
    }

    @Test
    @DisplayName("the empty string finds nothing")
    void emptyStringFindsNothing() {
        assertNull(EffectBaseType.lookup(""));
    }

    @Test
    @DisplayName("blanks are part of the name: C compares the whole string")
    void blanksAreNotTrimmed() {
        assertNull(EffectBaseType.lookup("PLAYER_HP "));
        assertNull(EffectBaseType.lookup(" PLAYER_HP"));
        assertNull(EffectBaseType.lookup("PLAYER HP"));
    }

    @Test
    @DisplayName("a bare prefix with nothing after it finds nothing")
    void barePrefixFindsNothing() {
        assertNull(EffectBaseType.lookup("EFB_"));
        assertNull(EffectBaseType.lookup("efb_"));
    }

    @Test
    @DisplayName("accepted deviation 261207: the EFB_ prefix is optional, C refuses it")
    void prefixedNameFindsInJavaWhereCRefuses() {
        for (EffectBaseType e : EffectBaseType.values()) {
            if (e == EffectBaseType.EFB_NONE || e == EffectBaseType.EFB_MAX) continue;
            assertSame(e, EffectBaseType.lookup(e.name()), e.name());
            assertSame(e, EffectBaseType.lookup(e.name().toLowerCase()), e.name());
        }
        // Only a leading prefix is dropped, and only once.
        assertNull(EffectBaseType.lookup("EFB_EFB_PLAYER_HP"));
        assertNull(EffectBaseType.lookup("PLAYER_HP_EFB_"));
    }

    @Test
    @DisplayName("MAX_SIGHT is a row of its own: MAX finds the sentinel, MAX_ and MAX_SIGHT_ find nothing")
    void maxSightIsNotConfusedWithMax() {
        assertSame(EffectBaseType.EFB_MAX_SIGHT, EffectBaseType.lookup("MAX_SIGHT"));
        assertSame(EffectBaseType.EFB_MAX, EffectBaseType.lookup("MAX"));
        assertNull(EffectBaseType.lookup("MAX_"));
        assertNull(EffectBaseType.lookup("MAX_SIGHT_"));
        assertNull(EffectBaseType.lookup("SIGHT"));
    }

    @Test
    @DisplayName("accepted deviation 261209: case and prefix leniency combine, a mixed-case prefix finds")
    void mixedCasePrefixFinds() {
        assertSame(EffectBaseType.EFB_PLAYER_HP, EffectBaseType.lookup("Efb_Player_Hp"));
        assertSame(EffectBaseType.EFB_WEAPON_DAMAGE, EffectBaseType.lookup("eFb_WEAPON_damage"));
    }

    @Test
    @DisplayName("accepted deviation 261206: the sentinels are found, C has no row for them")
    void sentinelsAreFound() {
        assertSame(EffectBaseType.EFB_NONE, EffectBaseType.lookup("NONE"));
        assertSame(EffectBaseType.EFB_NONE, EffectBaseType.lookup("EFB_NONE"));
        assertSame(EffectBaseType.EFB_MAX, EffectBaseType.lookup("MAX"));
        assertSame(EffectBaseType.EFB_MAX, EffectBaseType.lookup("efb_max"));
    }

    @Test
    @DisplayName("accepted deviation: a null name returns null where C crashes in my_stricmp")
    void nullNameReturnsNull() {
        assertNull(EffectBaseType.lookup(null));
    }

    @Test
    @DisplayName("accepted deviation (non-ASCII case folding): a dotless i finds in Java, C finds nothing")
    void nonAsciiLettersFoldInJavaWhereCFindsNothing() {
        // C's my_stricmp folds ASCII letters only, so "max_sıght" (dotless i, U+0131) is not
        // "MAX_SIGHT" there. Java's toUpperCase turns U+0131 into 'I', so the name finds.
        assertSame(EffectBaseType.EFB_MAX_SIGHT, EffectBaseType.lookup("max_sıght"));
        // U+017F (long s) upper-cases to 'S' in the same way.
        assertSame(EffectBaseType.EFB_SPELL_POWER, EffectBaseType.lookup("ſpell_power"));
    }

    @Test
    @DisplayName("lookup does not depend on the default locale")
    void localeIndependent() {
        java.util.Locale saved = java.util.Locale.getDefault();
        try {
            // In a Turkish locale a plain toUpperCase() turns 'i' into a dotted capital I,
            // which would break "max_sight" and "player_hp".
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"));
            assertSame(EffectBaseType.EFB_MAX_SIGHT, EffectBaseType.lookup("max_sight"));
            assertSame(EffectBaseType.EFB_PLAYER_HP, EffectBaseType.lookup("player_hp"));
        } finally {
            java.util.Locale.setDefault(saved);
        }
    }
}
