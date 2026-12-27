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
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.monsters.MonsterSpellType;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link MonsterSpellAssembler} on hand-built {@link MonsterSpellParseRecord}s, so each
 * conversion is exercised without the grammar in front of it. {@code MonsterSpellReaderTest} covers
 * the same class through the real file and the grammar.
 *
 * <p>Every expected value comes from the C source, not from the Java: the spell name from
 * {@code grab_name()} in {@code datafile.c} (the {@code NONE} to {@code MAX} rows of
 * {@code list-mon-spells.h}, scanned from row 0; C's exact case and bare names are relaxed by the
 * accepted enum-lookup leniency, which one test pins), the message type from {@code message_lookup_by_name()} in
 * {@code message.c} (case-blind, a number below {@code MSG_MAX}, no {@code NONE}; the indices are
 * the rows of {@code list-message.h}, where {@code GENERIC} is 0, {@code KILL} is 6 and
 * {@code SCRAMBLE} is 152), the hit chance from the {@code uint} test in {@code parser.c} (a token
 * starting with {@code -} is refused, base 0 otherwise), and the order from
 * {@code parse_mon_spell_name()} in {@code mon-init.c}, which pushes each record on the head of the
 * chain.
 *
 * <p>Class MonsterSpellAssemblerTest coded and commented in full on 261027, name tests split on
 * 261219 for the lenient {@code MonsterSpell.lookup}; {@code hit:} sign, prefix, blank and clamp
 * tests added on 261219; the {@code level()} helper changed on 261219 to build the null power and
 * null colours the grammar produces.
 */
class MonsterSpellAssemblerTest {

    private static final String FILE = "monster_spell.txt";

    private static MonsterSpellLevelParseRecord level() {
        // The grammar gives a level no power and no colours as null, and absent text as "".
        return new MonsterSpellLevelParseRecord(null, "lore", null, null, null, "", "", "", "", 4);
    }

    private static MonsterSpellParseRecord record(String name, String msgt, String hit) {
        return new MonsterSpellParseRecord(name, msgt, hit, List.of(), List.of(level()), 3);
    }

    private static List<MonsterSpellType> assemble(MonsterSpellParseRecord... records) {
        return new MonsterSpellAssembler().assemble(List.of(records), FILE);
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static String msgtOf(String msgt) throws Exception {
        return field(assemble(record("BLINK", msgt, "100")).get(0), "msgT").toString();
    }

    private static int hitOf(String hit) throws Exception {
        return (Integer) field(assemble(record("BLINK", "", hit)).get(0), "hit");
    }

    // ---- The spell name ---------------------------------------------------

    @Test
    void aKnownNameResolvesToItsRsfConstant() throws Exception {
        assertEquals("RSF_BLINK", field(assemble(record("BLINK", "", "100")).get(0), "index").toString());
    }

    @Test
    void noneAndMaxResolveAsTheyAreRowsOfListMonSpellsH() throws Exception {
        // r_info_spell_flags runs NONE ... MAX and grab_name() scans N_ELEMENTS - 1 of it.
        assertEquals("RSF_NONE", field(assemble(record("NONE", "", "100")).get(0), "index").toString());
        assertEquals("RSF_MAX", field(assemble(record("MAX", "", "100")).get(0), "index").toString());
    }

    @Test
    void aLowerCaseOrPrefixedNameResolvesUnderTheAcceptedLookupLeniency() throws Exception {
        // grab_name() uses streq() on a table holding BLINK, not RSF_BLINK, so C refuses all three.
        // Java accepts them: every enum lookup ignores case and takes its prefix as optional
        // (docs/Accepted_Deviations.md, "Enum lookups").
        for (String name : new String[]{"blink", "Blink", "RSF_BLINK"}) {
            assertEquals("RSF_BLINK", field(assemble(record(name, "", "100")).get(0), "index").toString(),
                    "name:" + name);
        }
    }

    @Test
    void anEmptyOrUnknownNameStopsTheLoad() {
        // grab_name() finds neither in r_info_spell_flags, and parse_mon_spell_name() answers
        // PARSE_ERROR_INVALID_SPELL_NAME.
        for (String name : new String[]{"", "NOT_A_SPELL"}) {
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> assemble(record(name, "", "100")), "name:" + name);
            assertEquals("Monster spell starting at line: 3 of file: " + FILE
                    + " has an illegal monster spell value: " + name, e.getMessage());
        }
    }

    // ---- The message type -------------------------------------------------

    @Test
    void anAbsentMsgtIsGenericAsCsZeroedFieldIs() throws Exception {
        assertEquals("MSG_GENERIC", msgtOf(""));
    }

    @Test
    void msgtNotInCapitalsStopsTheLoadHereWhereCAcceptsIt() throws Exception {
        // message_lookup_by_name() uses my_stricmp, so C loads all three. Names are strict here
        // (docs/Accepted_Deviations.md, "Enum lookups").
        assertEquals("MSG_BR_ACID", msgtOf("BR_ACID"));
        assertThrows(DataFileParseException.class, () -> msgtOf("br_acid"));
        assertThrows(DataFileParseException.class, () -> msgtOf("Br_Acid"));
    }

    @Test
    void msgtMayBeANumberBelowMsgMax() throws Exception {
        assertEquals("MSG_GENERIC", msgtOf("0"));
        assertEquals("MSG_KILL", msgtOf("6"));
        assertEquals("MSG_SCRAMBLE", msgtOf("152"));
    }

    @Test
    void msgtMaxResolvesByNameButNotByNumber() throws Exception {
        // MSG(MAX, NULL) is a row of list-message.h, so the name matches; the number 153 is not
        // below MSG_MAX.
        assertEquals("MSG_MAX", msgtOf("MAX"));
        assertThrows(DataFileParseException.class, () -> msgtOf("153"));
    }

    @Test
    void msgtNoneAndOtherBadTokensStopTheLoad() {
        // list-message.h has no NONE, and a number must not be negative.
        for (String msgt : new String[]{"NONE", "none", "NOT_A_MESSAGE", "-1", "6x"}) {
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> assemble(record("BLINK", msgt, "100")), "msgt:" + msgt);
            assertEquals("Monster spell starting at line: 3 of file: " + FILE
                    + " has an illegal message type value: " + msgt, e.getMessage());
        }
    }

    // ---- The hit chance ---------------------------------------------------

    @Test
    void anAbsentHitIsZeroAsCsZeroedFieldIs() throws Exception {
        assertEquals(0, hitOf(""));
    }

    @Test
    void hitIsReadInBaseZeroAndNotRangeChecked() throws Exception {
        // parser_getuint is strtoul with base 0; C does not check 0 to 100.
        assertEquals(0, hitOf("0"));
        assertEquals(100, hitOf("100"));
        assertEquals(8, hitOf("010"));
        assertEquals(500, hitOf("500"));
    }

    @Test
    void aLeadingMinusOnHitStopsTheLoadEvenForZero() {
        for (String hit : new String[]{"-1", "-5", "-0"}) {
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> assemble(record("BLINK", "", hit)), "hit:" + hit);
            assertEquals("Monster spell starting at line: 3 of file: " + FILE
                    + " has an illegal monster hit value: " + hit, e.getMessage());
        }
    }

    @Test
    void hitTakesAPlusSignAndAHexPrefixAsStrtoulDoes() throws Exception {
        // strtoul with base 0 takes one '+', and 0x starts hexadecimal; "0x" alone reads the 0.
        assertEquals(7, hitOf("+7"));
        assertEquals(31, hitOf("0x1F"));
        assertEquals(31, hitOf("0X1f"));
        assertEquals(0, hitOf("0x"));
    }

    @Test
    void aMinusAfterLeadingBlankIsNotRefusedAsCsFirstCharacterTestIsNot() throws Exception {
        // parser_parse() tests *tok == '-' on the first character only. " -5" passes it, strtoul skips
        // the blank and wraps the negative figure, and the int hit field then shows -5.
        assertEquals(-5, hitOf(" -5"));
        assertEquals(5, hitOf(" 5"));
    }

    @Test
    void hitWithNoDigitToReadStopsTheLoad() {
        // strtoul leaves z == tok for each of these, and parser_parse() answers PARSE_ERROR_NOT_NUMBER.
        for (String hit : new String[]{"abc", "+", "+-5", " ", "x10"}) {
            assertThrows(DataFileParseException.class, () -> assemble(record("BLINK", "", hit)),
                    "hit:'" + hit + "'");
        }
    }

    @Test
    void hitTooBigForAnIntIsClampedWhereCWraps() throws Exception {
        // C: strtoul gives 3000000000, truncated to unsigned int and stored in int hit, which is
        // -1294967296. Java clamps to Integer.MAX_VALUE (accepted deviation: an integer too big for
        // its C type is clamped, where C wraps it). Pinned so a change either way shows.
        assertEquals(Integer.MAX_VALUE, hitOf("3000000000"));
        assertEquals(Integer.MAX_VALUE, hitOf("2147483647"));
    }

    // ---- Levels and order ------------------------------------------------

    @Test
    void aPowerCutoffThatIsNotANumberStopsTheLoad() {
        // parser_parse() answers PARSE_ERROR_NOT_NUMBER for a power-cutoff strtol cannot read. The
        // level assembler throws it itself now, naming the line the level began on.
        MonsterSpellParseRecord bad = new MonsterSpellParseRecord("BLINK", "", "100", List.of(),
                List.of(new MonsterSpellLevelParseRecord("abc", "lore", "", "", "", "", "", "", "", 4)), 3);

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(bad));

        assertEquals("Monster spell level beginning at line: 4 of file: " + FILE
                + " has an invalid power cutoff value: abc", e.getMessage());
    }

    @Test
    void theSpellsComeBackLastRecordFirstAsInCsChain() throws Exception {
        List<MonsterSpellType> spells = assemble(record("BLINK", "", "10"),
                record("TPORT", "", "20"), record("HEAL", "", "30"));

        assertEquals(3, spells.size());
        assertEquals("RSF_HEAL", field(spells.get(0), "index").toString());
        assertEquals("RSF_TPORT", field(spells.get(1), "index").toString());
        assertEquals("RSF_BLINK", field(spells.get(2), "index").toString());
    }

    @Test
    void aRepeatedNameKeepsBothAndAFirstMatchFindsTheLaterRecord() throws Exception {
        // monster_spell_by_index() walks the chain from the head and stops at the first match, so
        // in C the later record in the file wins.
        List<MonsterSpellType> spells = assemble(record("BLINK", "", "10"), record("BLINK", "", "20"));

        assertEquals(2, spells.size());
        assertEquals(20, field(spells.get(0), "hit"));
        assertEquals(10, field(spells.get(1), "hit"));
    }

    @Test
    void noRecordsGiveAnEmptyList() {
        assertTrue(assemble().isEmpty());
    }

    @Test
    void theFatalErrorNamesTheLineOfTheNameDirective() {
        MonsterSpellParseRecord bad = new MonsterSpellParseRecord("NOPE", "", "100", List.of(),
                List.of(level()), 57);

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(bad));

        assertTrue(e.getMessage().contains("line: 57 of file: " + FILE), e::getMessage);
    }
}
