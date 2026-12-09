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
import uk.co.jackoftradesltd.middle.effect.EffectSubTypeEnum;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests {@link EffectEnum} against the C original's {@code list-effects.h} and {@code effects.c}.
 *
 * <p>The row data (aim, info label, argument count, info category, description, menu format) is
 * read from the C header itself, so the expected values never pass through the port. The sub-type
 * column is not in the header; its expected values are transcribed from the {@code switch} in
 * {@code effect_subtype()} in {@code effects.c}. The whole-table comparison is skipped when the C
 * tree is not on this machine; the hand-written cases below it always run. The description and
 * menu-format columns are compared after normalizing C's US spelling to the port's Oxford spelling.
 *
 * <p>Class EffectEnumTest coded on 261001, commented in full on 261008, lookup and label-count tests
 * added on 261209.
 */
class EffectEnumTest {

    private static final Path C_HEADER = Path.of("/home/rowan/Desktop/Angband-4.2.6/src/list-effects.h");

    /**
     * One {@code EFFECT(...)} row; the odd newline in the GRANITE row is flattened before matching.
     */
    private static final Pattern ROW = Pattern.compile(
            "EFFECT\\((\\w+),\\s*(true|false),\\s*(NULL|\"[^\"]*\"),\\s*(\\d+),\\s*(\\w+),\\s*"
                    + "\"((?:[^\"\\\\]|\\\\.)*)\",\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\)");

    /**
     * Normalizes C's US spelling in player-visible text to the port's Oxford spelling, so the
     * header's strings can be compared with the enum's. Only the words {@code list-effects.h}
     * actually uses are listed ("armor", in the {@code CURSE_ARMOR} description); extend the
     * replacements if a later C release adds another.
     *
     * <p>Method oxford coded on 261008, commented in full on 261008.
     *
     * @param cText a description or menu format as written in the C header
     * @return the same text with US spellings replaced
     */
    private static String oxford(String cText) {
        return cText.replace("armor", "armour");
    }

    @Test
    @DisplayName("every list-effects.h row matches its Java constant on all six columns")
    void everyCRowMatches() throws IOException {
        assumeTrue(Files.exists(C_HEADER), "C source tree not present");
        String text = Files.readString(C_HEADER).replaceAll("NULL,\\s*\\n\\s*0", "NULL, 0");
        Matcher m = ROW.matcher(text);
        int rows = 0;
        while (m.find()) {
            rows++;
            EffectEnum e = EffectEnum.valueOf("EF_" + m.group(1));
            String label = m.group(3).equals("NULL") ? null : m.group(3).substring(1, m.group(3).length() - 1);
            assertEquals(Boolean.parseBoolean(m.group(2)), e.getAim(), e + " aim");
            assertEquals(label, e.getInfoLabel(), e + " info label");
            assertEquals(Integer.parseInt(m.group(4)), e.getNumberOfArguments(), e + " args");
            assertEquals(EffectInfoEnum.valueOf(m.group(5)), e.getEffectInfo(), e + " info flags");
            assertEquals(oxford(m.group(6)), e.getDescription(), e + " description");
            assertEquals(oxford(m.group(7)), e.getMenuFormat(), e + " menu format");
        }
        assertEquals(112, rows, "rows parsed from list-effects.h");
    }

    @Test
    @DisplayName("order is EF_NONE, the 112 header rows in order, then EF_MAX")
    void ordering() {
        EffectEnum[] all = EffectEnum.values();
        assertEquals(114, all.length);
        assertEquals(EffectEnum.EF_NONE, all[0]);
        assertEquals(EffectEnum.EF_RANDOM, all[1]);
        assertEquals(EffectEnum.EF_UNSCRAMBLE_STATS, all[112]);
        assertEquals(EffectEnum.EF_MAX, all[113]);
    }

    /**
     * C's effect index is the row position in {@code list-effects.h}, with {@code EF_NONE} ahead of
     * the rows and {@code EF_MAX} after them. Here every header row is looked up by name and must sit
     * at ordinal row number + 1, so two constants swapped anywhere in the middle fail.
     *
     * <p>Function headerOrderIsTheOrdinalOrder coded on 261209, commented in full on 261209.
     *
     * @throws IOException if the header cannot be read
     */
    @Test
    @DisplayName("every list-effects.h row sits at its row position + 1 in the enum")
    void headerOrderIsTheOrdinalOrder() throws IOException {
        assumeTrue(Files.exists(C_HEADER), "C source tree not present");
        String text = Files.readString(C_HEADER).replaceAll("NULL,\\s*\\n\\s*0", "NULL, 0");
        Matcher m = ROW.matcher(text);
        int position = 0;
        while (m.find()) {
            position++;
            assertEquals(position, EffectEnum.valueOf("EF_" + m.group(1)).ordinal(), "EF_" + m.group(1) + " ordinal");
        }
        assertEquals(112, position, "rows parsed from list-effects.h");
        assertEquals(position + 1, EffectEnum.EF_MAX.ordinal(), "EF_MAX follows the last row");
    }

    /**
     * Pins the two {@code lookup} paths the reader test does not reach: a null name gives null, and the
     * sentinels are found by name (accepted, see {@code docs/Accepted_Deviations.md}, "Enum lookups").
     * The case and prefix leniency has its one pin in {@code ActivationReaderTest}.
     *
     * <p>Function lookupNullAndSentinels coded on 261209, commented in full on 261209.
     */
    @Test
    @DisplayName("lookup: null gives null; NONE and MAX find the sentinels")
    void lookupNullAndSentinels() {
        assertNull(EffectEnum.lookup(null));
        assertEquals(EffectEnum.EF_NONE, EffectEnum.lookup("NONE"));
        assertEquals(EffectEnum.EF_MAX, EffectEnum.lookup("MAX"));
    }

    @Test
    @DisplayName("the parenthesised descriptions keep their brackets")
    void parenthesisedDescriptions() {
        assertEquals("%s for %s turns (%s percent)", EffectEnum.EF_NOURISH.getDescription());
        assertEquals("extends %s for %s turns (unresistable)", EffectEnum.EF_TIMED_INC_NO_RES.getDescription());
    }

    @Test
    @DisplayName("NONE and MAX are blank, unaimed, argument-free")
    void sentinels() {
        for (EffectEnum e : new EffectEnum[]{EffectEnum.EF_NONE, EffectEnum.EF_MAX}) {
            assertEquals(false, e.getAim());
            assertNull(e.getInfoLabel());
            assertEquals(0, e.getNumberOfArguments());
            assertEquals(EffectInfoEnum.EFINFO_NONE, e.getEffectInfo());
            assertEquals("", e.getDescription());
            assertEquals("", e.getMenuFormat());
            assertEquals(EffectSubTypeEnum.EST_NONE, e.getSubType());
        }
    }

    @Test
    @DisplayName("sub-types follow the switch in effect_subtype(); everything unlisted is EST_NONE")
    void subTypes() {
        Map<EffectEnum, EffectSubTypeEnum> expected = new EnumMap<>(EffectEnum.class);
        // "Projection name" arm
        for (EffectEnum e : new EffectEnum[]{
                EffectEnum.EF_PROJECT_LOS, EffectEnum.EF_PROJECT_LOS_AWARE, EffectEnum.EF_DESTRUCTION,
                EffectEnum.EF_SPOT, EffectEnum.EF_SPHERE, EffectEnum.EF_BALL, EffectEnum.EF_BREATH,
                EffectEnum.EF_ARC, EffectEnum.EF_SHORT_BEAM, EffectEnum.EF_LASH, EffectEnum.EF_SWARM,
                EffectEnum.EF_STRIKE, EffectEnum.EF_STAR, EffectEnum.EF_STAR_BALL, EffectEnum.EF_BOLT,
                EffectEnum.EF_BEAM, EffectEnum.EF_BOLT_OR_BEAM, EffectEnum.EF_LINE, EffectEnum.EF_ALTER,
                EffectEnum.EF_BOLT_STATUS, EffectEnum.EF_BOLT_STATUS_DAM, EffectEnum.EF_BOLT_AWARE,
                EffectEnum.EF_MELEE_BLOWS, EffectEnum.EF_TOUCH, EffectEnum.EF_TOUCH_AWARE}) {
            expected.put(e, EffectSubTypeEnum.EST_PROJ);
        }
        // "Timed effect name" arm
        for (EffectEnum e : new EffectEnum[]{
                EffectEnum.EF_CURE, EffectEnum.EF_TIMED_SET, EffectEnum.EF_TIMED_INC,
                EffectEnum.EF_TIMED_INC_NO_RES, EffectEnum.EF_TIMED_DEC}) {
            expected.put(e, EffectSubTypeEnum.EST_TMD);
        }
        // "Stat name" arm
        for (EffectEnum e : new EffectEnum[]{
                EffectEnum.EF_RESTORE_STAT, EffectEnum.EF_DRAIN_STAT, EffectEnum.EF_LOSE_RANDOM_STAT,
                EffectEnum.EF_GAIN_STAT}) {
            expected.put(e, EffectSubTypeEnum.EST_STAT);
        }
        expected.put(EffectEnum.EF_NOURISH, EffectSubTypeEnum.EST_NOURISH);
        expected.put(EffectEnum.EF_MON_TIMED_INC, EffectSubTypeEnum.EST_MON_TMD);
        expected.put(EffectEnum.EF_SUMMON, EffectSubTypeEnum.EST_SUMMON);
        expected.put(EffectEnum.EF_ENCHANT, EffectSubTypeEnum.EST_ENCHANT);
        expected.put(EffectEnum.EF_SHAPECHANGE, EffectSubTypeEnum.EST_SHAPECHANGE);
        expected.put(EffectEnum.EF_EARTHQUAKE, EffectSubTypeEnum.EST_EARTHQUAKE);
        expected.put(EffectEnum.EF_GLYPH, EffectSubTypeEnum.EST_GLYPH);
        expected.put(EffectEnum.EF_TELEPORT, EffectSubTypeEnum.EST_TELEPORT);
        expected.put(EffectEnum.EF_TELEPORT_TO, EffectSubTypeEnum.EST_TELEPORT_TO);

        for (EffectEnum e : EffectEnum.values()) {
            assertEquals(expected.getOrDefault(e, EffectSubTypeEnum.EST_NONE), e.getSubType(), e + " sub-type");
        }
    }

    @Test
    @DisplayName("22 effects require aiming, as in list-effects.h")
    void aimedSet() {
        int aimed = 0;
        for (EffectEnum e : EffectEnum.values()) {
            if (e.getAim()) aimed++;
        }
        // C rows with aim == true: BALL..STRIKE (7), BOLT..BOLT_AWARE (8), CURSE, COMMAND,
        // MOVE_ATTACK, SINGLE_COMBAT, MELEE_BLOWS, BIZARRE, WONDER (7) = 22
        assertEquals(22, aimed);
    }

    /**
     * Every header row's name must be found by {@code lookup} in its bare form (as the data files write
     * it, and as C's {@code grab_name} and {@code effect_lookup} take it), with the {@code EF_} prefix,
     * and in lower case, and each spelling must give the constant at the row's position + 1. The names
     * come from the C header, not from the enum.
     *
     * <p>Function lookupFindsEveryHeaderRow coded on 261209, commented in full on 261209.
     *
     * @throws IOException if the header cannot be read
     */
    @Test
    @DisplayName("lookup finds every list-effects.h name bare, EF_-prefixed and lower-case")
    void lookupFindsEveryHeaderRow() throws IOException {
        assumeTrue(Files.exists(C_HEADER), "C source tree not present");
        String text = Files.readString(C_HEADER).replaceAll("NULL,\\s*\\n\\s*0", "NULL, 0");
        Matcher m = ROW.matcher(text);
        int position = 0;
        while (m.find()) {
            position++;
            String name = m.group(1);
            EffectEnum expected = EffectEnum.values()[position];
            assertEquals(expected, EffectEnum.lookup(name), name + " bare");
            assertEquals(expected, EffectEnum.lookup("EF_" + name), name + " prefixed");
            assertEquals(expected, EffectEnum.lookup(name.toLowerCase(Locale.ROOT)), name + " lower case");
        }
        assertEquals(112, position, "rows parsed from list-effects.h");
    }

    /**
     * {@code grab_name} in C searches {@code effect_list} in {@code init.c}: "NONE", the 112 rows, then
     * "MAX", so the index it returns for the two sentinels is the C {@code effect_index} of {@code
     * EF_NONE} (0) and {@code EF_MAX} (113). {@code lookup} must land on the same ordinals, in either
     * spelling.
     *
     * <p>Function lookupSentinelsLandOnTheCIndexes coded on 261209, commented in full on 261209.
     */
    @Test
    @DisplayName("lookup: NONE and MAX sit at the indexes grab_name gives them, 0 and 113")
    void lookupSentinelsLandOnTheCIndexes() {
        assertEquals(0, EffectEnum.lookup("NONE").ordinal());
        assertEquals(0, EffectEnum.lookup("EF_NONE").ordinal());
        assertEquals(113, EffectEnum.lookup("MAX").ordinal());
        assertEquals(113, EffectEnum.lookup("EF_MAX").ordinal());
    }

    /**
     * Names that C refuses by any route and Java must refuse too: a truncated name, a doubled prefix,
     * the prefix alone, the empty string, and names with a stray blank. None is rescued by the case
     * or prefix leniency.
     *
     * <p>Function lookupMissesGiveNull coded on 261209, commented in full on 261209.
     */
    @Test
    @DisplayName("lookup: truncated, doubled-prefix, empty and padded names give null")
    void lookupMissesGiveNull() {
        assertNull(EffectEnum.lookup("CUR"));
        assertNull(EffectEnum.lookup("CURES"));
        assertNull(EffectEnum.lookup("EF_EF_CURE"));
        assertNull(EffectEnum.lookup("EF_"));
        assertNull(EffectEnum.lookup(""));
        assertNull(EffectEnum.lookup(" CURE"));
        assertNull(EffectEnum.lookup("CURE "));
        assertNull(EffectEnum.lookup("TIMED INC"));
        assertNull(EffectEnum.lookup("NOT_AN_EFFECT"));
    }

    /**
     * {@code lookup} upper-cases with {@code Locale.ROOT}. Under a Turkish default locale {@code
     * "i".toUpperCase()} is the dotted capital {@code İ}, which would make {@code timed_inc} miss
     * {@code EF_TIMED_INC}; the C table is plain ASCII and has no such effect.
     *
     * <p>Function lookupIgnoresTheDefaultLocale coded on 261209, commented in full on 261209.
     */
    @Test
    @DisplayName("lookup: a Turkish default locale does not break lower-case names containing i")
    void lookupIgnoresTheDefaultLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(EffectEnum.EF_TIMED_INC, EffectEnum.lookup("timed_inc"));
            assertEquals(EffectEnum.EF_DETECT_INVISIBLE_MONSTERS, EffectEnum.lookup("detect_invisible_monsters"));
        } finally {
            Locale.setDefault(saved);
        }
    }

    /**
     * Counts the header rows whose info column is {@code NULL} and checks the enum against the count:
     * 85 of the 112 rows, the figure the field and accessor Javadoc quote. No constant may hold the
     * empty string as a label, since {@code null} is the one stand-in for C's {@code NULL} and callers
     * test for it.
     *
     * <p>Function infoLabelsAreNullNeverEmpty coded on 261209, commented in full on 261209.
     *
     * @throws IOException if the header cannot be read
     */
    @Test
    @DisplayName("85 header rows have a NULL info label; the enum holds null for them and never \"\"")
    void infoLabelsAreNullNeverEmpty() throws IOException {
        assumeTrue(Files.exists(C_HEADER), "C source tree not present");
        String text = Files.readString(C_HEADER).replaceAll("NULL,\\s*\\n\\s*0", "NULL, 0");
        Matcher m = ROW.matcher(text);
        int headerNulls = 0;
        while (m.find()) {
            if (m.group(3).equals("NULL")) headerNulls++;
        }
        int enumNulls = 0;
        for (EffectEnum e : EffectEnum.values()) {
            String label = e.getInfoLabel();
            if (label == null) {
                if (e != EffectEnum.EF_NONE && e != EffectEnum.EF_MAX) enumNulls++;
            } else {
                assertTrue(!label.isEmpty(), e + " has an empty-string label");
            }
        }
        assertEquals(85, headerNulls, "NULL info columns in list-effects.h");
        assertEquals(headerNulls, enumNulls, "constants with a null label, sentinels excluded");
    }
}
