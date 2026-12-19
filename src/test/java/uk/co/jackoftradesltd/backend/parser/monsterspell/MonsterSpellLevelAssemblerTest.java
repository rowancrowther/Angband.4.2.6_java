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

package uk.co.jackoftradesltd.backend.parser.monsterspell;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.monsterspell.MonsterSpellParseRecord.MonsterSpellLevelParseRecord;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.monsters.MonsterSpellLevel;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link MonsterSpellLevelAssembler} on hand-built {@link MonsterSpellLevelParseRecord}s, so
 * the chain of levels is exercised without the grammar in front of it.
 *
 * <p>Every expected value comes from the C source, not from the Java. In {@code mon-init.c},
 * {@code parse_mon_spell_name()} allocates a zeroed level (power 0, no text, colours 0 which is
 * {@code COLOUR_DARK}); {@code parse_mon_spell_power_cutoff()} appends another zeroed level
 * carrying {@code parser_getint()}'s value; and the lore, colour and message handlers all walk to
 * the last level, {@code string_append()}ing text and overwriting a colour. The colour handlers
 * go through {@code color_text_to_attr()} (more than one character, case-blind name) or
 * {@code color_char_to_attr()} (one character, case-sensitive), both in {@code z-color.c}, and
 * both answer white for something they do not know and {@code COLOUR_DARK} for a space.
 *
 * <p>Class MonsterSpellLevelAssemblerTest coded and commented in full on 261027, updated on 261219
 * with the resist and immune merge, later-level dark colour and accepted high-bit colour pins.
 */
class MonsterSpellLevelAssemblerTest {

    private static final String FILE = "monster_spell.txt";

    /** A record with the grammar's defaults: empty text, no colours, and the given power (or null). */
    private static MonsterSpellLevelParseRecord level(String power) {
        return new MonsterSpellLevelParseRecord(power, "", null, null, null, "", "", "", "", 5);
    }

    private static MonsterSpellLevelParseRecord text(String power, String lore, String vis,
                                                      String invis, String miss, String save) {
        return new MonsterSpellLevelParseRecord(power, lore, null, null, null, vis, invis, miss, save, 5);
    }

    private static MonsterSpellLevelParseRecord colours(String power, String base, String resist,
                                                         String immune) {
        return new MonsterSpellLevelParseRecord(power, "", base, resist, immune, "", "", "", "", 5);
    }

    private static List<MonsterSpellLevel> assemble(MonsterSpellLevelParseRecord... records) {
        return new MonsterSpellLevelAssembler().assemble(List.of(records), FILE);
    }

    private static List<Integer> powers(List<MonsterSpellLevel> levels) {
        List<Integer> powers = new ArrayList<>();
        for (MonsterSpellLevel level : levels) {
            powers.add(level.getPower());
        }
        return powers;
    }

    private static void assertBlank(MonsterSpellLevel level) {
        assertEquals(0, level.getPower());
        assertNull(level.getLoreDesc());
        assertEquals(ColourEnum.COLOUR_DARK, level.getLoreAttr());
        assertEquals(ColourEnum.COLOUR_DARK, level.getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_DARK, level.getLoreAttrImmune());
        assertNull(level.getMessage());
        assertNull(level.getBlindMessage());
        assertNull(level.getMissMessage());
        assertNull(level.getSaveMessage());
    }

    private static ColourEnum baseColourOf(String colour) {
        return assemble(colours(null, colour, null, null)).get(0).getLoreAttr();
    }

    // ---- The implicit level 0 ----------------------------------------------

    @Test
    void noRecordsStillGiveTheOneBlankLevelCAllocatesAtNameTime() {
        List<MonsterSpellLevel> levels = assemble();

        assertEquals(1, levels.size());
        assertBlank(levels.get(0));
    }

    @Test
    void aFirstRecordWithNoPowerIsLevelZeroItself() {
        List<MonsterSpellLevel> levels = assemble(text(null, "lore", "seen", "unseen", "miss", "save"));

        assertEquals(1, levels.size());
        MonsterSpellLevel only = levels.get(0);
        assertEquals(0, only.getPower());
        assertEquals("lore", only.getLoreDesc());
        assertEquals("seen", only.getMessage());
        assertEquals("unseen", only.getBlindMessage());
        assertEquals("miss", only.getMissMessage());
        assertEquals("save", only.getSaveMessage());
    }

    @Test
    void aLeadingPowerCutoffKeepsABlankLevelZeroInFrontOfIt() {
        List<MonsterSpellLevel> levels = assemble(text("20", "lore", "", "", "", ""));

        assertEquals(List.of(0, 20), powers(levels));
        assertBlank(levels.get(0));
        assertEquals("lore", levels.get(1).getLoreDesc());
    }

    @Test
    void aLeadingPowerCutoffOfZeroIsStillALevelOfItsOwn() {
        // parse_mon_spell_power_cutoff() appends whatever power it is given, 0 included.
        assertEquals(List.of(0, 0), powers(assemble(level("0"))));
    }

    @Test
    void theNumberOfLevelsIsOneMoreThanTheNumberOfPowerCutoffs() {
        assertEquals(1, assemble(level(null)).size());
        assertEquals(2, assemble(level(null), level("10")).size());
        assertEquals(4, assemble(level(null), level("10"), level("20"), level("30")).size());
    }

    // ---- Powers --------------------------------------------------------------

    @Test
    void powersComeBackInFileOrderWithNoCheckThatTheyRise() {
        // C never sorts or compares: the chain is in the order the lines were read.
        assertEquals(List.of(0, 50, 25, 25), powers(assemble(level(null), level("50"), level("25"), level("25"))));
    }

    @Test
    void aPowerIsReadByStrtolInBaseZero() {
        // parser_getint() is strtol(tok, &z, 0): 0x prefix is hex, a leading 0 is octal.
        assertEquals(25, powers(assemble(level("25"))).get(1));
        assertEquals(16, powers(assemble(level("0x10"))).get(1));
        assertEquals(8, powers(assemble(level("010"))).get(1));
        assertEquals(-5, powers(assemble(level("-5"))).get(1));
    }

    @Test
    void aPowerWithNoDigitsStopsTheLoad() {
        // parser_parse() answers PARSE_ERROR_NOT_NUMBER when strtol consumes nothing.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> assemble(new MonsterSpellLevelParseRecord("abc", "", null, null, null, "", "", "", "", 7)));

        assertEquals("Monster spell level beginning at line: 7 of file: " + FILE
                + " has an invalid power cutoff value: abc", e.getMessage());
    }

    @Test
    void aBadPowerLaterInTheListStopsTheLoadAllTheSame() {
        assertThrows(DataFileParseException.class,
                () -> assemble(level(null), level("10"), level("x")));
    }

    // ---- Repeated text and colours go to the last level ---------------------------

    @Test
    void aPowerLessRecordAfterTheFirstIsAppendedToTheLevelBeforeIt() {
        // The grammar emits one when a run of lore:, lore-color-*: or message-*: lines comes back
        // after an effect:, effect-yx:, dice:, expr:, hit: or msgt: line. C's handlers work on the
        // last level, string_append()ing each line.
        List<MonsterSpellLevel> levels = assemble(
                text(null, "one", "a", "b", "c", "d"),
                text(null, " two", "A", "B", "C", "D"));

        assertEquals(1, levels.size());
        MonsterSpellLevel merged = levels.get(0);
        assertEquals("one two", merged.getLoreDesc());
        assertEquals("aA", merged.getMessage());
        assertEquals("bB", merged.getBlindMessage());
        assertEquals("cC", merged.getMissMessage());
        assertEquals("dD", merged.getSaveMessage());
    }

    @Test
    void aPowerLessRecordIsAppendedToTheLastLevelAndKeepsItsPower() {
        List<MonsterSpellLevel> levels = assemble(
                text(null, "zero", "", "", "", ""),
                text("40", "forty", "", "", "", ""),
                text(null, " more", "", "", "", ""));

        assertEquals(List.of(0, 40), powers(levels));
        assertEquals("zero", levels.get(0).getLoreDesc());
        assertEquals("forty more", levels.get(1).getLoreDesc());
    }

    @Test
    void textMissingFromOneSideOfAMergeIsLeftAsTheOtherSideHadIt() {
        // string_append(NULL, s) copies s, and appending nothing leaves the string alone.
        List<MonsterSpellLevel> levels = assemble(
                text(null, "lore", "", "", "", ""),
                text(null, "", "seen", "", "", ""));

        MonsterSpellLevel merged = levels.get(0);
        assertEquals("lore", merged.getLoreDesc());
        assertEquals("seen", merged.getMessage());
        assertNull(merged.getBlindMessage());
        assertNull(merged.getMissMessage());
        assertNull(merged.getSaveMessage());
    }

    @Test
    void aMergeOfTwoEmptyTextsLeavesNullAsCsUnsetStringIs() {
        List<MonsterSpellLevel> levels = assemble(level(null), level(null));

        assertEquals(1, levels.size());
        assertBlank(levels.get(0));
    }

    @Test
    void aColourInALaterRecordReplacesAndOneNotNamedIsKept() {
        // The colour handlers assign: lore_attr = attr. Resist and immune are not touched by a
        // lore-color-base: line.
        List<MonsterSpellLevel> levels = assemble(
                colours(null, "Red", "Green", "Blue"),
                colours(null, "Yellow", null, null));

        assertEquals(1, levels.size());
        assertEquals(ColourEnum.COLOUR_YELLOW, levels.get(0).getLoreAttr());
        assertEquals(ColourEnum.COLOUR_GREEN, levels.get(0).getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_BLUE, levels.get(0).getLoreAttrImmune());
    }

    @Test
    void aLaterRecordNamingTheDarkColourStillReplaces() {
        // Naming COLOUR_DARK is a directive like any other, not the same as saying nothing.
        List<MonsterSpellLevel> levels = assemble(
                colours(null, "Red", null, null),
                colours(null, "Dark", null, null));

        assertEquals(ColourEnum.COLOUR_DARK, levels.get(0).getLoreAttr());
    }

    /**
     * A later power-less record replaces the resist and immune colours as well as the base one, and
     * an unknown name replaces with white. {@code parse_mon_spell_lore_color_resist} and
     * {@code parse_mon_spell_lore_color_immune} ({@code mon-init.c}) assign to the last level just
     * as the base handler does, and {@code color_text_to_attr} ({@code z-color.c}) answers white for
     * a name it does not know. The base colour, not named again, is kept.
     *
     * <p>Function aLaterRecordReplacesTheResistAndImmuneColoursToo coded on 261219, commented in
     * full on 261219.
     */
    @Test
    void aLaterRecordReplacesTheResistAndImmuneColoursToo() {
        List<MonsterSpellLevel> levels = assemble(
                colours(null, "Red", "Green", "Blue"),
                colours(null, null, "Violet", "Nonsense"));

        assertEquals(1, levels.size());
        assertEquals(ColourEnum.COLOUR_RED, levels.get(0).getLoreAttr());
        assertEquals(ColourEnum.COLOUR_VIOLET, levels.get(0).getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_WHITE, levels.get(0).getLoreAttrImmune());
    }

    /**
     * A level opened by a later {@code power-cutoff:} with no colour lines of its own holds
     * {@code COLOUR_DARK} in all three colours, not the colours of the level before it.
     * {@code parse_mon_spell_power_cutoff} ({@code mon-init.c}) appends a {@code mem_zalloc}'d level,
     * and colour 0 is {@code COLOUR_DARK}.
     *
     * <p>Function aLaterLevelWithAPowerAndNoColourHoldsColourDark coded on 261219, commented in full
     * on 261219.
     */
    @Test
    void aLaterLevelWithAPowerAndNoColourHoldsColourDark() {
        List<MonsterSpellLevel> levels = assemble(
                colours(null, "Red", "Green", "Blue"),
                text("30", "thirty", "", "", "", ""));

        assertEquals(List.of(0, 30), powers(levels));
        assertEquals(ColourEnum.COLOUR_DARK, levels.get(1).getLoreAttr());
        assertEquals(ColourEnum.COLOUR_DARK, levels.get(1).getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_DARK, levels.get(1).getLoreAttrImmune());
    }

    @Test
    void aRecordWithAPowerNeverMergesEvenAtTheSamePower() {
        List<MonsterSpellLevel> levels = assemble(
                text("10", "a", "", "", "", ""),
                text("10", "b", "", "", "", ""));

        assertEquals(List.of(0, 10, 10), powers(levels));
        assertEquals("a", levels.get(1).getLoreDesc());
        assertEquals("b", levels.get(2).getLoreDesc());
    }

    // ---- Colours -----------------------------------------------------------------

    @Test
    void aLevelWithNoColourDirectiveHoldsColourDarkAsCsZeroedFieldDoes() {
        MonsterSpellLevel level = assemble(text(null, "lore", "", "", "", "")).get(0);

        assertEquals(ColourEnum.COLOUR_DARK, level.getLoreAttr());
        assertEquals(ColourEnum.COLOUR_DARK, level.getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_DARK, level.getLoreAttrImmune());
    }

    @Test
    void eachOfTheThreeColoursIsReadIntoItsOwnField() {
        MonsterSpellLevel level = assemble(colours(null, "Orange", "Light Red", "Teal")).get(0);

        assertEquals(ColourEnum.COLOUR_ORANGE, level.getLoreAttr());
        assertEquals(ColourEnum.COLOUR_LIGHT_RED, level.getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_TEAL, level.getLoreAttrImmune());
    }

    @Test
    void aColourNameIsCaseBlindAsMyStricmpIs() {
        assertEquals(ColourEnum.COLOUR_LIGHT_RED, baseColourOf("Light Red"));
        assertEquals(ColourEnum.COLOUR_LIGHT_RED, baseColourOf("light red"));
        assertEquals(ColourEnum.COLOUR_LIGHT_RED, baseColourOf("LIGHT RED"));
    }

    @Test
    void aColourCharacterIsCaseSensitive() {
        // color_char_to_attr() compares index_char exactly: r is Red, R is Light Red.
        assertEquals(ColourEnum.COLOUR_RED, baseColourOf("r"));
        assertEquals(ColourEnum.COLOUR_LIGHT_RED, baseColourOf("R"));
        assertEquals(ColourEnum.COLOUR_WHITE, baseColourOf("w"));
        assertEquals(ColourEnum.COLOUR_LIGHT_SLATE, baseColourOf("W"));
    }

    @Test
    void aColourNothingMatchesReadsWhiteNotAFailure() {
        // Both lookups end "Default to white" / "we assume white", and the handlers only reject a
        // negative answer, which neither gives.
        assertEquals(ColourEnum.COLOUR_WHITE, baseColourOf("Nonsense"));
        assertEquals(ColourEnum.COLOUR_WHITE, baseColourOf("#"));
        assertEquals(ColourEnum.COLOUR_WHITE, baseColourOf("q"));
    }

    @Test
    void anUnknownColourOnAnyOfTheThreeDirectivesReadsWhite() {
        MonsterSpellLevel level = assemble(colours(null, "Nonsense", "#", "zzz")).get(0);

        assertEquals(ColourEnum.COLOUR_WHITE, level.getLoreAttr());
        assertEquals(ColourEnum.COLOUR_WHITE, level.getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_WHITE, level.getLoreAttrImmune());
    }

    @Test
    void aSpaceColourCharacterIsDarkAsInColorCharToAttr() {
        assertEquals(ColourEnum.COLOUR_DARK, baseColourOf(" "));
    }

    /**
     * Each text and colour field of a record that carries a power lands in its own field of the
     * new level, on the first-record route (blank level 0 in front) and the later-record route.
     * C's handlers store {@code message-vis} in {@code message}, {@code message-invis} in
     * {@code blind_message}, {@code message-miss} in {@code miss_message} and {@code message-save}
     * in {@code save_message} ({@code mon-init.c}); the four values here are all different so a
     * swapped pair shows.
     *
     * <p>Function everyFieldOfARecordWithAPowerLandsInItsOwnField coded and commented in full on
     * 261219.
     */
    @Test
    void everyFieldOfARecordWithAPowerLandsInItsOwnField() {
        MonsterSpellLevelParseRecord withPower = new MonsterSpellLevelParseRecord(
                "10", "lore", "r", "g", "b", "vis", "invis", "miss", "save", 5);

        for (List<MonsterSpellLevel> levels : List.of(
                assemble(withPower),
                assemble(text(null, "zero", "", "", "", ""), withPower))) {
            MonsterSpellLevel level = levels.get(1);

            assertEquals(10, level.getPower());
            assertEquals("lore", level.getLoreDesc());
            assertEquals(ColourEnum.COLOUR_RED, level.getLoreAttr());
            assertEquals(ColourEnum.COLOUR_GREEN, level.getLoreAttrResist());
            assertEquals(ColourEnum.COLOUR_BLUE, level.getLoreAttrImmune());
            assertEquals("vis", level.getMessage());
            assertEquals("invis", level.getBlindMessage());
            assertEquals("miss", level.getMissMessage());
            assertEquals("save", level.getSaveMessage());
        }
    }

    /**
     * A long chain mixing records with and without a power: each power-less record joins the
     * level before it, wherever that level is, and each record with a power opens a new one. C's
     * handlers always work on the last level of the chain, so the lore text of the three levels
     * is "a", "bcd" and "ef".
     *
     * <p>Function aLongChainOfPowerLessAndPowerRecordsJoinsEachRunToTheLevelBeforeIt coded and
     * commented in full on 261219.
     */
    @Test
    void aLongChainOfPowerLessAndPowerRecordsJoinsEachRunToTheLevelBeforeIt() {
        List<MonsterSpellLevel> levels = assemble(
                text(null, "a", "", "", "", ""),
                text("10", "b", "", "", "", ""),
                text(null, "c", "", "", "", ""),
                text(null, "d", "", "", "", ""),
                text("20", "e", "", "", "", ""),
                text(null, "f", "", "", "", ""));

        assertEquals(List.of(0, 10, 20), powers(levels));
        assertEquals("a", levels.get(0).getLoreDesc());
        assertEquals("bcd", levels.get(1).getLoreDesc());
        assertEquals("ef", levels.get(2).getLoreDesc());
    }

    /**
     * A colour value of more than one character is a name, never a code with trailing text. C's
     * handlers test {@code strlen(color) > 1} and then call {@code color_text_to_attr()}, which
     * compares the whole value with each colour name and answers white when none matches, so
     * {@code "dd"} (two dark codes) and {@code "Light Green "} (a name with a trailing space) are
     * white, while {@code "Light Green"} and {@code "light green"} are light green.
     *
     * <p>Function aMultiCharacterColourIsMatchedAsAWholeNameOrIsWhite coded and commented in full
     * on 261219.
     */
    @Test
    void aMultiCharacterColourIsMatchedAsAWholeNameOrIsWhite() {
        assertEquals(ColourEnum.COLOUR_WHITE, baseColourOf("dd"));
        assertEquals(ColourEnum.COLOUR_WHITE, baseColourOf("Light Green "));
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, baseColourOf("Light Green"));
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, baseColourOf("light green"));
    }

    /**
     * A one-character colour is a code, not a name: {@code color_char_to_attr()} compares the
     * character with each colour's {@code index_char} and ignores names, so {@code "G"} is light
     * green and {@code "g"} is green, and the names of one-letter colours do not exist to be
     * matched.
     *
     * <p>Function aSingleCharacterColourIsAnIndexCodeAndCaseDecidesWhichColour coded and commented
     * in full on 261219.
     */
    @Test
    void aSingleCharacterColourIsAnIndexCodeAndCaseDecidesWhichColour() {
        assertEquals(ColourEnum.COLOUR_GREEN, baseColourOf("g"));
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, baseColourOf("G"));
    }

    /**
     * A single high-bit colour character is white on all three directives. C's
     * {@code color_char_to_attr} ({@code z-color.c}) hands a negative {@code char} straight back, and
     * {@code parse_mon_spell_lore_color} and its resist and immune twins ({@code mon-init.c}) then
     * return {@code PARSE_ERROR_INVALID_COLOR}, so a lone byte with the high bit set ends the load
     * where {@code char} is signed. The port has no negative character: the characters a decoder
     * gives for such a byte, U+00E9 from Latin-1 or U+FFFD from UTF-8, match no colour and are white.
     * Accepted deviation, extended to monster spells on 261219.
     *
     * <p>Function aHighBitColourCharacterIsWhiteWhereCRefusesOnASignedCharPlatform coded on 261219,
     * commented in full on 261219.
     */
    @Test
    void aHighBitColourCharacterIsWhiteWhereCRefusesOnASignedCharPlatform() {
        for (String character : List.of("\u00E9", "\uFFFD")) {
            MonsterSpellLevel level = assemble(colours(null, character, character, character)).get(0);

            assertEquals(ColourEnum.COLOUR_WHITE, level.getLoreAttr(), "base " + character);
            assertEquals(ColourEnum.COLOUR_WHITE, level.getLoreAttrResist(), "resist " + character);
            assertEquals(ColourEnum.COLOUR_WHITE, level.getLoreAttrImmune(), "immune " + character);
        }
    }
}
