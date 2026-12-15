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

package uk.co.jackoftradesltd.middle.monsters.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.utils.Flag;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins {@link MonsterRaceFlag#lookup(String)} and {@link MonsterRaceFlag#lookupNoSentinel(String)} against the names in {@code list-mon-race-flags.h}.
 *
 * <p>C's three flag-name tables ({@code mon_race_flags} in {@code init.c} and {@code obj-init.c},
 * {@code r_info_flags} in {@code mon-init.c}) are all built from that header's {@code RF()} rows
 * as bare names, and {@code lookup_flag} in {@code datafile.c} compares them exactly. The names
 * below are written out from the header, one per row, in its order. The position of a name is the
 * value C gives its {@code RF_} constant, because {@code NONE} is the header's own first row.
 *
 * <p>Java's lookup is deliberately more lenient than C (accepted 261209 for every enum lookup, see
 * "Enum lookups" in {@code docs/Accepted_Deviations.md}): it ignores case, takes the {@code RF_}
 * prefix as optional, and finds {@code NONE}, which C's search skips because it starts at
 * {@code FLAG_START}. Those differences are pinned here as the expected results, one test each.
 *
 * <p>{@code lookupNoSentinel} is C's {@code lookup_flag}: the same search with row 0 refused. It is
 * also pinned through {@link Flag#grab(String, java.util.function.Function)}, the counterpart of
 * {@code grab_flag} in {@code datafile.c}: a real name switches on its own flag and reports true, and
 * a refused name (including every spelling of {@code NONE}, which C's search never reaches) reports
 * false and leaves the set untouched, where C returns {@code PARSE_ERROR_INVALID_FLAG}.
 * {@link Flag#drop(String, java.util.function.Function)}, the counterpart of {@code remove_flag}, is
 * pinned the same way from a full set: a real name switches off its own flag only, and a refused name
 * leaves every flag on.
 *
 * <p>Class MonsterRaceFlagTest coded on 261214, updated on 261215 with the {@code drop} pins,
 * commented in full on 261215.
 *
 * @author Rowan Crowther
 */
class MonsterRaceFlagTest {

    /**
     * The 85 {@code RF()} names of {@code list-mon-race-flags.h}, bare, in the header's order. The
     * index of a name is the value C gives its {@code RF_} constant.
     */
    private static final List<String> C_NAMES = List.of(
            "NONE", "UNIQUE", "QUESTOR", "MALE", "FEMALE", "GROUP_AI", "NAME_COMMA", "CHAR_CLEAR",
            "ATTR_RAND", "ATTR_CLEAR", "ATTR_MULTI", "ATTR_FLICKER", "FORCE_DEPTH", "FORCE_SLEEP",
            "FORCE_EXTRA", "SEASONAL", "UNAWARE", "MULTIPLY", "REGENERATE", "FRIGHTENED",
            "NEVER_BLOW", "NEVER_MOVE", "RAND_25", "RAND_50", "MIMIC_INV", "STUPID", "SMART",
            "SPIRIT", "POWERFUL", "ONLY_GOLD", "ONLY_ITEM", "DROP_40", "DROP_60", "DROP_1", "DROP_2",
            "DROP_3", "DROP_4", "DROP_GOOD", "DROP_GREAT", "DROP_20", "INVISIBLE", "COLD_BLOOD",
            "EMPTY_MIND", "WEIRD_MIND", "OPEN_DOOR", "BASH_DOOR", "PASS_WALL", "KILL_WALL",
            "SMASH_WALL", "MOVE_BODY", "KILL_BODY", "TAKE_ITEM", "KILL_ITEM", "CLEAR_WEB",
            "PASS_WEB", "ORC", "TROLL", "GIANT", "DRAGON", "DEMON", "ANIMAL", "EVIL", "UNDEAD",
            "NONLIVING", "METAL", "HURT_LIGHT", "HURT_ROCK", "HURT_FIRE", "HURT_COLD", "IM_ACID",
            "IM_ELEC", "IM_FIRE", "IM_COLD", "IM_POIS", "IM_NETHER", "IM_WATER", "IM_PLASMA",
            "IM_NEXUS", "IM_DISEN", "NO_FEAR", "NO_STUN", "NO_CONF", "NO_SLEEP", "NO_HOLD", "NO_SLOW");

    @Test
    @DisplayName("the header has 85 rows, and the enum holds one constant for each")
    void theEnumHoldsOneConstantPerHeaderRow() {
        assertEquals(85, C_NAMES.size());
        assertEquals(C_NAMES.size(), MonsterRaceFlag.values().length);
    }

    @Test
    @DisplayName("every bare C name finds the constant at the same position")
    void everyBareNameFindsItsConstant() {
        for (int i = 0; i < C_NAMES.size(); i++) {
            MonsterRaceFlag found = MonsterRaceFlag.lookup(C_NAMES.get(i));
            assertNotNull(found, C_NAMES.get(i));
            assertEquals(i, found.ordinal(), C_NAMES.get(i));
            assertEquals("RF_" + C_NAMES.get(i), found.name(), C_NAMES.get(i));
        }
    }

    @Test
    @DisplayName("accepted 261209: the RF_ prefix is optional, where C compares the bare name exactly")
    void thePrefixIsOptional() {
        for (int i = 0; i < C_NAMES.size(); i++) {
            assertSame(MonsterRaceFlag.values()[i], MonsterRaceFlag.lookup("RF_" + C_NAMES.get(i)),
                    "RF_" + C_NAMES.get(i));
        }
    }

    @Test
    @DisplayName("accepted 261209: case is ignored, where C compares with streq")
    void caseIsIgnored() {
        for (int i = 0; i < C_NAMES.size(); i++) {
            String name = C_NAMES.get(i);
            assertSame(MonsterRaceFlag.values()[i], MonsterRaceFlag.lookup(name.toLowerCase(Locale.ROOT)), name);
            assertSame(MonsterRaceFlag.values()[i], MonsterRaceFlag.lookup("rf_" + name.toLowerCase(Locale.ROOT)),
                    "rf_" + name);
        }
        assertSame(MonsterRaceFlag.RF_IM_FIRE, MonsterRaceFlag.lookup("Im_Fire"));
        assertSame(MonsterRaceFlag.RF_IM_FIRE, MonsterRaceFlag.lookup("Rf_Im_Fire"));
    }

    @Test
    @DisplayName("accepted 261206: NONE is found, where C's search starts at FLAG_START and refuses it")
    void noneIsFound() {
        assertSame(MonsterRaceFlag.RF_NONE, MonsterRaceFlag.lookup("NONE"));
        assertSame(MonsterRaceFlag.RF_NONE, MonsterRaceFlag.lookup("RF_NONE"));
        assertSame(MonsterRaceFlag.RF_NONE, MonsterRaceFlag.lookup("none"));
    }

    @Test
    @DisplayName("a name with no row finds nothing; the header has no MAX row")
    void aNameWithNoRowFindsNothing() {
        assertNull(MonsterRaceFlag.lookup("MAX"));
        assertNull(MonsterRaceFlag.lookup("RF_MAX"));
        assertNull(MonsterRaceFlag.lookup("BOGUS"));
        assertNull(MonsterRaceFlag.lookup("RF_BOGUS"));
        assertNull(MonsterRaceFlag.lookup("RF_RF_UNIQUE"));
    }

    @Test
    @DisplayName("blank and padded text finds nothing, as C's exact comparison would")
    void blankAndPaddedTextFindsNothing() {
        assertNull(MonsterRaceFlag.lookup(""));
        assertNull(MonsterRaceFlag.lookup("RF_"));
        assertNull(MonsterRaceFlag.lookup(" "));
        assertNull(MonsterRaceFlag.lookup(" UNIQUE"));
        assertNull(MonsterRaceFlag.lookup("UNIQUE "));
    }

    @Test
    @DisplayName("accepted 261206: a null name gives null, where C would crash in streq")
    void aNullNameGivesNull() {
        assertNull(MonsterRaceFlag.lookup(null));
    }

    @Test
    @DisplayName("accepted 261023: a dotless i folds to I, so the name is found where C's ASCII-only fold finds nothing")
    void nonAsciiCaseFoldingIsAcceptedDeviation() {
        // U+0131 (dotless i) upper-cases to 'I' in Java; C's toupper() leaves it alone and streq fails.
        assertSame(MonsterRaceFlag.RF_INVISIBLE, MonsterRaceFlag.lookup("ınvisible"));
        assertSame(MonsterRaceFlag.RF_INVISIBLE, MonsterRaceFlag.lookupNoSentinel("ınvisible"));
    }

    // ---- lookupNoSentinel: C's lookup_flag over r_info_flags ----------------

    @Test
    @DisplayName("every real C name finds the constant at the same position; row 0 is not among them")
    void lookupNoSentinelFindsEveryRealName() {
        // Row 0 (NONE) is skipped: C's lookup_flag starts at FLAG_START (1).
        for (int i = 1; i < C_NAMES.size(); i++) {
            assertSame(MonsterRaceFlag.values()[i], MonsterRaceFlag.lookupNoSentinel(C_NAMES.get(i)), C_NAMES.get(i));
        }
    }

    @Test
    @DisplayName("accepted 261209: the prefix and any case find the constant, where C refuses them")
    void lookupNoSentinelIsLenientAboutPrefixAndCase() {
        for (String name : List.of("RF_IM_FIRE", "im_fire", "rf_im_fire", "Im_Fire")) {
            assertSame(MonsterRaceFlag.RF_IM_FIRE, MonsterRaceFlag.lookupNoSentinel(name), name);
        }
    }

    @Test
    @DisplayName("NONE in any spelling finds nothing, as C's search skips row 0")
    void lookupNoSentinelRefusesNone() {
        for (String name : List.of("NONE", "RF_NONE", "none", "rf_none", "None")) {
            assertNull(MonsterRaceFlag.lookupNoSentinel(name), name);
        }
    }

    @Test
    @DisplayName("a name with no row, blank or padded text, and null all find nothing")
    void lookupNoSentinelFindsNothingForAnythingElse() {
        for (String name : List.of("MAX", "RF_MAX", "BOGUS", "RF_BOGUS", "RF_RF_UNIQUE", "", "RF_", " ", " UNIQUE",
                "UNIQUE ", "UNIQUE|MALE")) {
            assertNull(MonsterRaceFlag.lookupNoSentinel(name), name);
        }
        // Accepted 261206: C would crash in streq on a null name.
        assertNull(MonsterRaceFlag.lookupNoSentinel(null));
    }

    // ---- Flag.grab over lookupNoSentinel: C's grab_flag over r_info_flags ---

    private static Flag<MonsterRaceFlag> emptySet() {
        return new Flag<>(MonsterRaceFlag.class);
    }

    @Test
    @DisplayName("every real C name switches on its own flag and no other, and grab reports success")
    void everyRealNameSwitchesOnExactlyItsFlag() {
        for (int i = 1; i < C_NAMES.size(); i++) {
            Flag<MonsterRaceFlag> flags = emptySet();
            assertTrue(flags.grab(C_NAMES.get(i), MonsterRaceFlag::lookupNoSentinel), C_NAMES.get(i));
            assertEquals(1, flags.count(), C_NAMES.get(i));
            assertTrue(flags.has(MonsterRaceFlag.values()[i]), C_NAMES.get(i));
        }
    }

    @Test
    @DisplayName("flags accumulate, and naming one twice leaves it set once, as flag_on is idempotent")
    void flagsAccumulateAndRepeatsChangeNothing() {
        Flag<MonsterRaceFlag> flags = emptySet();
        flags.grab("UNIQUE", MonsterRaceFlag::lookupNoSentinel);
        flags.grab("MALE", MonsterRaceFlag::lookupNoSentinel);
        flags.grab("UNIQUE", MonsterRaceFlag::lookupNoSentinel);

        assertEquals(2, flags.count());
        assertTrue(flags.has(MonsterRaceFlag.RF_UNIQUE));
        assertTrue(flags.has(MonsterRaceFlag.RF_MALE));
    }

    @Test
    @DisplayName("accepted 261209: the prefix and any case switch the flag on, where C refuses them")
    void prefixAndCaseAreLenient() {
        for (String name : List.of("RF_IM_FIRE", "im_fire", "rf_im_fire", "Im_Fire")) {
            Flag<MonsterRaceFlag> flags = emptySet();
            assertTrue(flags.grab(name, MonsterRaceFlag::lookupNoSentinel), name);
            assertEquals(1, flags.count(), name);
            assertTrue(flags.has(MonsterRaceFlag.RF_IM_FIRE), name);
        }
    }

    @Test
    @DisplayName("NONE in any spelling is refused and sets nothing, as C's search skips row 0")
    void noneIsRefusedAndSetsNothing() {
        for (String name : List.of("NONE", "RF_NONE", "none", "rf_none", "None")) {
            Flag<MonsterRaceFlag> flags = emptySet();
            assertFalse(flags.grab(name, MonsterRaceFlag::lookupNoSentinel), name);
            assertTrue(flags.isEmpty(), name);
        }
    }

    @Test
    @DisplayName("a name with no row, and null, are refused and the set is left as it was")
    void aNameWithNoRowIsRefusedAndTheSetIsUntouched() {
        // C returns PARSE_ERROR_INVALID_FLAG; Flag.grab reports it as false and the caller decides what to throw.
        for (String name : Arrays.asList("MAX", "RF_MAX", "BOGUS", "RF_BOGUS", "RF_RF_UNIQUE", "", "RF_", " UNIQUE",
                "UNIQUE ", "UNIQUE|MALE", null)) {
            Flag<MonsterRaceFlag> flags = emptySet();
            flags.grab("EVIL", MonsterRaceFlag::lookupNoSentinel);
            assertFalse(flags.grab(name, MonsterRaceFlag::lookupNoSentinel), name);
            assertEquals(1, flags.count(), name);
            assertTrue(flags.has(MonsterRaceFlag.RF_EVIL), name);
        }
    }

    // ---- Flag.drop over lookupNoSentinel: C's remove_flag over r_info_flags --

    private static Flag<MonsterRaceFlag> fullSet() {
        Flag<MonsterRaceFlag> flags = emptySet();
        for (int i = 1; i < C_NAMES.size(); i++) {
            flags.on(MonsterRaceFlag.values()[i]);
        }
        return flags;
    }

    @Test
    @DisplayName("every real C name switches off its own flag and no other, and drop reports success")
    void everyRealNameSwitchesOffExactlyItsFlag() {
        for (int i = 1; i < C_NAMES.size(); i++) {
            Flag<MonsterRaceFlag> flags = fullSet();
            assertTrue(flags.drop(C_NAMES.get(i), MonsterRaceFlag::lookupNoSentinel), C_NAMES.get(i));
            assertEquals(C_NAMES.size() - 2, flags.count(), C_NAMES.get(i));
            assertFalse(flags.has(MonsterRaceFlag.values()[i]), C_NAMES.get(i));
        }
    }

    @Test
    @DisplayName("naming a flag that is already off changes nothing and still reports success, as flag_off's 0 does")
    void droppingAFlagThatIsOffStillSucceeds() {
        Flag<MonsterRaceFlag> flags = emptySet();
        flags.grab("UNIQUE", MonsterRaceFlag::lookupNoSentinel);

        assertTrue(flags.drop("MALE", MonsterRaceFlag::lookupNoSentinel));
        assertEquals(1, flags.count());
        assertTrue(flags.has(MonsterRaceFlag.RF_UNIQUE));
    }

    @Test
    @DisplayName("a grab then a drop of the same name leaves the set empty, as flags: then flags-off: would")
    void grabThenDropLeavesTheSetEmpty() {
        Flag<MonsterRaceFlag> flags = emptySet();
        assertTrue(flags.grab("EVIL", MonsterRaceFlag::lookupNoSentinel));
        assertTrue(flags.drop("EVIL", MonsterRaceFlag::lookupNoSentinel));
        assertTrue(flags.isEmpty());
    }

    @Test
    @DisplayName("accepted 261209: the prefix and any case switch the flag off, where C refuses them")
    void dropPrefixAndCaseAreLenient() {
        for (String name : List.of("RF_IM_FIRE", "im_fire", "rf_im_fire", "Im_Fire")) {
            Flag<MonsterRaceFlag> flags = fullSet();
            assertTrue(flags.drop(name, MonsterRaceFlag::lookupNoSentinel), name);
            assertFalse(flags.has(MonsterRaceFlag.RF_IM_FIRE), name);
            assertEquals(C_NAMES.size() - 2, flags.count(), name);
        }
    }

    @Test
    @DisplayName("NONE in any spelling is refused by drop and clears nothing, as C's search skips row 0")
    void dropRefusesNoneAndClearsNothing() {
        for (String name : List.of("NONE", "RF_NONE", "none", "rf_none", "None")) {
            Flag<MonsterRaceFlag> flags = fullSet();
            assertFalse(flags.drop(name, MonsterRaceFlag::lookupNoSentinel), name);
            assertEquals(C_NAMES.size() - 1, flags.count(), name);
        }
    }

    @Test
    @DisplayName("a name with no row, and null, are refused by drop and the set is left as it was")
    void dropOfANameWithNoRowIsRefusedAndTheSetIsUntouched() {
        // C returns PARSE_ERROR_INVALID_FLAG; Flag.drop reports it as false and the caller decides what to throw.
        for (String name : Arrays.asList("MAX", "RF_MAX", "BOGUS", "RF_BOGUS", "RF_RF_UNIQUE", "", "RF_", " UNIQUE",
                "UNIQUE ", "UNIQUE|MALE", null)) {
            Flag<MonsterRaceFlag> flags = fullSet();
            assertFalse(flags.drop(name, MonsterRaceFlag::lookupNoSentinel), name);
            assertEquals(C_NAMES.size() - 1, flags.count(), name);
        }
    }
}
