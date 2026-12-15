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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.backend.parser.body.BodyAssembler;
import uk.co.jackoftradesltd.backend.parser.body.BodyParseRecord;
import uk.co.jackoftradesltd.backend.parser.body.BodyParseRecord.BodySlotRecord;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.objects.enums.EquipmentSlotsEnum;
import uk.co.jackoftradesltd.middle.player.PlayerBody;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BodyAssembler}.
 *
 * <p>These construct {@link BodyParseRecord}s directly - no grammar, no reader - so slot types the
 * lexer would never produce (lower case, an {@code EQUIP_} prefix) can still reach the assembler.
 * End-to-end cases live in {@code BodyReaderTest}.
 *
 * <p>The expected values are worked out from C, not from the Java:
 * <ul>
 *   <li>slot resolution from {@code parse_body_slot} in {@code init.c}, which calls
 *       {@code lookup_flag} in {@code datafile.c} against the {@code slots[]} table built from
 *       {@code list-equip-slots.h}. The search starts at {@code FLAG_START} (1), so {@code NONE} at
 *       index 0 is never matched; {@code MAX} is not in the table; and any miss returns 0, which is
 *       {@code PARSE_ERROR_INVALID_FLAG}. The compare is {@code streq}, so C is case-sensitive, but
 *       Java's {@code EquipmentSlotsEnum.lookup} is not (accepted, see
 *       {@code aLowerCaseOrPrefixedSlotTypeResolvesHereWhereCRefusesIt});</li>
 *   <li>slot order from {@code parse_body_slot} appending each slot at the tail, and the count
 *       from its {@code b->count++} per slot;</li>
 *   <li>the stop-the-load policy: C's first parser error ends the whole file.</li>
 * </ul>
 *
 * <p>Class BodyAssemblerTest coded on 261023, commented in full on 261023, case and prefix pin moved on 261214,
 * sentinel spellings and near misses added on 261214, first-error and C-index pins added on 261214.
 *
 * @author Rowan Crowther
 */
class BodyAssemblerTest {

    private static final String FILE = "body.txt";

    private static BodySlotRecord slot(String type, String name) {
        return new BodySlotRecord(type, name);
    }

    private static List<PlayerBody> assemble(List<BodyParseRecord> records) {
        return new BodyAssembler().assemble(records, FILE);
    }

    private static PlayerBody one(String type) {
        List<PlayerBody> bodies = assemble(
                List.of(new BodyParseRecord("Solo", List.of(slot(type, "somewhere")), 2)));
        assertEquals(1, bodies.size());
        return bodies.getFirst();
    }

    // ---- Ordinary path -----------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"WEAPON", "BOW", "RING", "AMULET", "LIGHT", "BODY_ARMOR", "CLOAK", "SHIELD",
            "HAT", "GLOVES", "BOOTS"})
    void everySlotNameInCsTableAfterNoneResolves(String type) {
        // Indices 1-11 of C's slots[]: lookup_flag finds each one and returns a non-zero index.
        assertEquals(EquipmentSlotsEnum.valueOf("EQUIP_" + type), one(type).getSlot(0).getType());
    }

    @Test
    void theHumanoidBodyKeepsItsSlotsInFileOrderWithTheCountC_Gives() {
        // The twelve slot: lines of lib/gamedata/body.txt; C appends each and counts twelve.
        String[][] upstream = {
                {"WEAPON", "weapon"}, {"BOW", "shooting"}, {"RING", "right hand"}, {"RING", "left hand"},
                {"AMULET", "neck"}, {"LIGHT", "light"}, {"BODY_ARMOR", "body"}, {"CLOAK", "back"},
                {"SHIELD", "arm"}, {"HAT", "head"}, {"GLOVES", "hands"}, {"BOOTS", "feet"}};
        List<BodySlotRecord> slots = new ArrayList<>();
        for (String[] pair : upstream) {
            slots.add(slot(pair[0], pair[1]));
        }

        PlayerBody body = assemble(List.of(new BodyParseRecord("Humanoid", slots, 2))).getFirst();

        assertEquals("Humanoid", body.getName());
        assertEquals(12, body.getCount());
        for (int i = 0; i < upstream.length; i++) {
            assertEquals(EquipmentSlotsEnum.valueOf("EQUIP_" + upstream[i][0]), body.getSlot(i).getType(), "type " + i);
            assertEquals(upstream[i][1], body.getSlot(i).getName(), "name " + i);
        }
    }

    @Test
    void aRepeatedSlotTypeIsKeptAsTwoSlots() {
        PlayerBody body = assemble(List.of(new BodyParseRecord("Hands",
                List.of(slot("RING", "right hand"), slot("RING", "left hand")), 2))).getFirst();

        assertEquals(2, body.getCount());
        assertEquals(EquipmentSlotsEnum.EQUIP_RING, body.getSlot(0).getType());
        assertEquals(EquipmentSlotsEnum.EQUIP_RING, body.getSlot(1).getType());
        assertEquals("right hand", body.getSlot(0).getName());
        assertEquals("left hand", body.getSlot(1).getName());
    }

    @Test
    void bodiesComeBackInTheOrderTheyArriveWithoutReordering() {
        // The grammar already supplies C's newest-first order; the assembler must not undo it.
        List<PlayerBody> bodies = assemble(List.of(
                new BodyParseRecord("Third", List.of(slot("LIGHT", "c")), 6),
                new BodyParseRecord("Second", List.of(slot("BOW", "b")), 4),
                new BodyParseRecord("First", List.of(slot("WEAPON", "a")), 2)));

        assertEquals(List.of("Third", "Second", "First"), bodies.stream().map(PlayerBody::getName).toList());
    }

    @Test
    void namesAreCopiedVerbatim() {
        PlayerBody body = assemble(List.of(new BodyParseRecord("Two Words: more",
                List.of(slot("RING", "on the left hand")), 2))).getFirst();

        assertEquals("Two Words: more", body.getName());
        assertEquals("on the left hand", body.getSlot(0).getName());
    }

    @Test
    void noRecordsGiveNoBodies() {
        assertTrue(assemble(List.of()).isEmpty());
    }

    @Test
    void aRecordWithNoSlotsGivesABodyWithACountOfZero() {
        // C's parse_body_body allocates the body with count 0 and nothing later requires a slot:
        // line, so the body is kept, not refused.
        List<PlayerBody> bodies = assemble(List.of(new BodyParseRecord("Empty", List.of(), 2)));

        assertEquals(1, bodies.size());
        assertEquals("Empty", bodies.getFirst().getName());
        assertEquals(0, bodies.getFirst().getCount());
    }

    // ---- Load-ending errors ------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
            "NONE",          // index 0 of slots[]: lookup_flag starts at FLAG_START (1) and never sees it
            "MAX",           // not in slots[] at all
            "NOTASLOT",      // not in slots[]
            "EQUIP_",        // a prefix with no name after it is not a name
            ""})
    void aSlotTypeCsLookupFlagCannotFindEndsTheLoad(String type) {
        List<BodyParseRecord> records = List.of(new BodyParseRecord("Odd", List.of(slot(type, "x")), 2));

        assertThrows(DataFileParseException.class, () -> assemble(records));
    }

    @ParameterizedTest
    @ValueSource(strings = {"weapon", "Weapon", "EQUIP_WEAPON", "equip_weapon"})
    void aLowerCaseOrPrefixedSlotTypeResolvesHereWhereCRefusesIt(String type) {
        // C: lookup_flag compares with streq against the bare upper-case names in slots[], so each of
        // these is PARSE_ERROR_INVALID_FLAG. Java: EquipmentSlotsEnum.lookup ignores case and takes the
        // EQUIP_ prefix as optional. Accepted for every enum lookup (docs/Accepted_Deviations.md,
        // "Enum lookups"). This is the one pin for it.
        assertEquals(EquipmentSlotsEnum.EQUIP_WEAPON, one(type).getSlot(0).getType());
    }

    @Test
    void aBadSlotInALaterBodyEndsTheWholeLoadNotJustThatBody() {
        // C's first parser error ends the file; there is no partial result.
        List<BodyParseRecord> records = List.of(
                new BodyParseRecord("Good", List.of(slot("WEAPON", "weapon")), 2),
                new BodyParseRecord("Bad", List.of(slot("WEAPON", "weapon"), slot("NOTASLOT", "x")), 4));

        assertThrows(DataFileParseException.class, () -> assemble(records));
    }

    @Test
    void theErrorMessageNamesTheLineFileAndBadSlot() {
        List<BodyParseRecord> records = List.of(new BodyParseRecord("Odd", List.of(slot("NOTASLOT", "x")), 17));

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(records));

        assertTrue(e.getMessage().contains("line: 17"), e.getMessage());
        assertTrue(e.getMessage().contains(FILE), e.getMessage());
        assertTrue(e.getMessage().contains("NOTASLOT"), e.getMessage());
    }

    @Test
    void theMessageNamesTheBadSlotInFileOrderTypeThenName() {
        // body.txt writes slot:TYPE:name, so the offending line reads back as TYPE:name.
        List<BodyParseRecord> records = List.of(new BodyParseRecord("Odd", List.of(slot("NOTASLOT", "x")), 17));

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(records));

        assertTrue(e.getMessage().contains("has an invalid equipment slot value: NOTASLOT:x"), e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"NONE", "MAX", "none", "None", "max", "Max", "EQUIP_NONE", "equip_none",
            "Equip_None", "EQUIP_MAX", "equip_max"})
    void aSentinelSlotTypeIsNamedAsASentinelInTheMessage(String type) {
        // C: NONE is never matched (lookup_flag starts at FLAG_START) and MAX is not in slots[], and the
        // lower-case and EQUIP_ spellings are misses under streq, so C refuses every one of these.
        // Java: EquipmentSlotsEnum.lookup resolves each to EQUIP_NONE or EQUIP_MAX, and the assembler
        // refuses whatever the lookup resolves to either sentinel, so every spelling is refused, not
        // just the bare one.
        List<BodyParseRecord> records = List.of(new BodyParseRecord("Odd", List.of(slot(type, "x")), 17));

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(records));

        assertTrue(e.getMessage().contains("has an invalid sentinel equipment slot value: " + type + ":x"),
                e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"EQUIP_EQUIP_NONE", "EQUIP_EQUIP_MAX", "NONE ", " MAX", "EQUIP_NON", "MA"})
    void aNearMissOfASentinelIsAnOrdinaryBadSlotNotASentinel(String type) {
        // The lookup strips no second prefix and trims nothing, so none of these resolves; each is an
        // ordinary miss, as in C, and is reported with the plain wording.
        List<BodyParseRecord> records = List.of(new BodyParseRecord("Odd", List.of(slot(type, "x")), 17));

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(records));

        assertTrue(e.getMessage().contains("has an invalid equipment slot value: " + type + ":x"), e.getMessage());
    }

    @Test
    void aSentinelSlotAfterGoodSlotsStillEndsTheWholeLoad() {
        // C returns PARSE_ERROR_INVALID_FLAG from parse_body_slot however many slots came before it.
        List<BodyParseRecord> records = List.of(
                new BodyParseRecord("Good", List.of(slot("WEAPON", "weapon")), 2),
                new BodyParseRecord("Bad", List.of(slot("WEAPON", "weapon"), slot("equip_none", "x")), 4));

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(records));

        assertTrue(e.getMessage().contains("line: 4"), e.getMessage());
    }

    @Test
    void theFirstBadSlotInABodyIsTheOneReported() {
        // C returns at the first slot: line that fails, so a later bad slot is never reached.
        List<BodyParseRecord> records = List.of(new BodyParseRecord("Odd",
                List.of(slot("WEAPON", "weapon"), slot("NOTASLOT", "first"), slot("NONE", "second")), 9));

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(records));

        assertTrue(e.getMessage().contains("has an invalid equipment slot value: NOTASLOT:first"), e.getMessage());
        assertFalse(e.getMessage().contains("second"), e.getMessage());
    }

    @Test
    void theFirstBadBodyInRecordOrderIsTheOneReported() {
        List<BodyParseRecord> records = List.of(
                new BodyParseRecord("EarlyBad", List.of(slot("NOTASLOT", "x")), 3),
                new BodyParseRecord("LaterBad", List.of(slot("NONE", "y")), 8));

        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(records));

        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
        assertFalse(e.getMessage().contains("line: 8"), e.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"WEAPON,1", "BOW,2", "RING,3", "AMULET,4", "LIGHT,5", "BODY_ARMOR,6", "CLOAK,7",
            "SHIELD,8", "HAT,9", "GLOVES,10", "BOOTS,11"})
    void aResolvedTypeSitsAtTheIndexCStoresInSlotType(String type, int cIndex) {
        // C: slot->type = n, where n is lookup_flag's index into slots[], i.e. the row of
        // list-equip-slots.h counting NONE as 0. The enum's declaration order must keep that numbering,
        // as the gear code addresses slot types by it.
        assertEquals(cIndex, one(type).getSlot(0).getType().ordinal());
    }
}
