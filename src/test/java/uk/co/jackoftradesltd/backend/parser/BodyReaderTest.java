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

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.objects.enums.EquipmentSlotsEnum;
import uk.co.jackoftradesltd.middle.player.PlayerBody;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link BodyReader}: file text -> {@code BodyLexer}/
 * {@code BodyGrammar} -> {@link uk.co.jackoftradesltd.backend.parser.body.BodyParseRecord}
 * -> {@link uk.co.jackoftradesltd.backend.parser.body.BodyAssembler} -> {@link PlayerBody}.
 *
 * <p>These pin the assembler's job: a {@code body:} line plus its {@code slot:} lines become one
 * {@link PlayerBody} holding an <em>ordered</em> list of {@link uk.co.jackoftradesltd.middle.player.EquipSlot}s,
 * each slot's {@code TYPE} resolved to an {@link EquipmentSlotsEnum}. Order is significant (slots are
 * index-addressed) and duplicate slot types are legal (the two {@code RING} fingers), so both are
 * asserted directly. The suite also covers the load-ending {@code DataFileParseException} on a bad
 * slot type (C's {@code parse_body_slot} returns {@code PARSE_ERROR_INVALID_FLAG}, which ends the
 * whole file), C's newest-first body order, a body with no slots and a file with no bodies (both
 * load, as in C), the {@code ParseCancellationException} a lexer or grammar error throws, the
 * {@link IOException} for a missing file, and the one pin for the accepted colon in a slot name.
 *
 * <p>No registry seeding is required — a body resolves entirely against a compile-time enum, with no
 * cross-file references, so nothing needs {@code GameConstants} loaded first.
 *
 * <p>Class BodyReaderTest coded before 261023, updated on 261023 for the load-ending slot errors and
 * C's body order, and on 261211 for the removed soft-error channel, the accepted colon in a slot
 * name, the slot-to-body binding after the reversal, the full slot-type table and a repeated body name,
 * and on 261214 for the body line the grammar records.
 *
 * @author Rowan Crowther
 */
class BodyReaderTest {

    private static final String REAL_FILE = "lib/gamedata/body.txt";

    @TempDir
    Path tempDir;

    // ---- fixture helpers -------------------------------------------------


    private ParseResult<PlayerBody> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new BodyReader().parseWithResults(file.toString());
    }

    private static PlayerBody byName(List<PlayerBody> bodies, String name) {
        return bodies.stream().filter(b -> b.getName().equals(name)).findFirst().orElse(null);
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsOneHumanoidBodyWithNoErrors() throws IOException {
        ParseResult<PlayerBody> result = new BodyReader().parseWithResults(REAL_FILE);

        assertEquals(1, result.items().size());

        PlayerBody humanoid = result.items().get(0);
        assertEquals("Humanoid", humanoid.getName());
        assertEquals(12, humanoid.getCount());
    }

    @Test
    void slotsKeepDeclaredOrderWithResolvedTypesAndNames() throws IOException {
        // Position is the slot's identity, so the exact index -> (type, name) mapping matters.
        PlayerBody body = new BodyReader().parseWithResults(REAL_FILE).items().get(0);

        assertEquals(EquipmentSlotsEnum.EQUIP_WEAPON, body.getSlot(0).getType());
        assertEquals("weapon", body.getSlot(0).getName());
        assertEquals(EquipmentSlotsEnum.EQUIP_BOW, body.getSlot(1).getType());
        // BODY_ARMOR proves the underscore-bearing slot type lexes and resolves.
        assertEquals(EquipmentSlotsEnum.EQUIP_BODY_ARMOR, body.getSlot(6).getType());
        assertEquals("body", body.getSlot(6).getName());
        assertEquals(EquipmentSlotsEnum.EQUIP_BOOTS, body.getSlot(11).getType());
        assertEquals("feet", body.getSlot(11).getName());
    }

    @Test
    void duplicateRingSlotsAreBothKeptDistinctByName() throws IOException {
        // Two RING slots are legal; they are distinguished only by index and name.
        PlayerBody body = new BodyReader().parseWithResults(REAL_FILE).items().get(0);

        assertEquals(EquipmentSlotsEnum.EQUIP_RING, body.getSlot(2).getType());
        assertEquals("right hand", body.getSlot(2).getName());
        assertEquals(EquipmentSlotsEnum.EQUIP_RING, body.getSlot(3).getType());
        assertEquals("left hand", body.getSlot(3).getName());

        long rings = body.getSlots().stream()
                .filter(s -> s.getType() == EquipmentSlotsEnum.EQUIP_RING).count();
        assertEquals(2, rings);
    }

    @Test
    void multipleBodiesEachLoadWithTheirOwnSlots() throws IOException {
        ParseResult<PlayerBody> result = load("two-bodies.txt", "body:First\nslot:WEAPON:weapon\n"
                        + "body:Second\nslot:AMULET:neck\nslot:LIGHT:light\n");

        assertEquals(2, result.items().size());
        assertEquals(1, byName(result.items(), "First").getCount());
        assertEquals(2, byName(result.items(), "Second").getCount());
    }

    @Test
    void aBodyWithNoSlotsLoadsWithACountOfZeroAsInC() throws IOException {
        // The grammar takes a body: line alone, and PlayerBody.setSlots accepts the empty slot
        // list, so the body loads with a count of 0 as in C.
        List<PlayerBody> bodies = load("no-slots.txt", "body:Empty\n").items();

        assertEquals(1, bodies.size());
        assertEquals("Empty", bodies.get(0).getName());
        assertEquals(0, bodies.get(0).getCount());
    }

    @Test
    void aFileWithNoBodiesLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("empty.txt", "").items().size());
    }

    // ---- Load-ending slot errors: C's parse_body_slot returns PARSE_ERROR_INVALID_FLAG ----

    @Test
    void invalidSlotTypeEndsTheLoad() {
        assertThrows(DataFileParseException.class, () -> load("bad-slot.txt", "body:Weird\nslot:WEAPON:weapon\nslot:NOTASLOT:somewhere\n"));
    }

    @Test
    void oneBadBodyEndsTheLoadForTheGoodOneToo() {
        // C's first parser error ends the whole file, so there is no partial result.
        assertThrows(DataFileParseException.class, () -> load("mixed.txt", "body:Good\nslot:WEAPON:weapon\n"
                        + "body:Bad\nslot:NOTASLOT:somewhere\n"));
    }

    // ---- Hard errors: fail closed, nothing loads -------------------------

    @Test
    void slotWithoutAPrecedingBodyIsAHardError() throws IOException {
        // A record must open with a body: line; a leading slot has nothing to attach to.
        assertThrows(ParseCancellationException.class, () -> load("orphan-slot.txt", "slot:WEAPON:weapon\n"));

    }

    // ---- Reader contract and the C-derived table -------------------------

    @Test
    void theRealFileSlotsAgreeWithTheUpstreamFileLineForLine() throws IOException {
        // Expected pairs are the twelve slot: lines of Angband-4.2.6/lib/gamedata/body.txt, in order.
        String[][] upstream = {
                {"WEAPON", "weapon"}, {"BOW", "shooting"}, {"RING", "right hand"}, {"RING", "left hand"},
                {"AMULET", "neck"}, {"LIGHT", "light"}, {"BODY_ARMOR", "body"}, {"CLOAK", "back"},
                {"SHIELD", "arm"}, {"HAT", "head"}, {"GLOVES", "hands"}, {"BOOTS", "feet"}};

        PlayerBody body = new BodyReader().parseWithResults(REAL_FILE).items().get(0);

        assertEquals(upstream.length, body.getCount());
        for (int i = 0; i < upstream.length; i++) {
            assertEquals(EquipmentSlotsEnum.valueOf("EQUIP_" + upstream[i][0]), body.getSlot(i).getType(), "type " + i);
            assertEquals(upstream[i][1], body.getSlot(i).getName(), "name " + i);
        }
    }

    @Test
    void parseReturnsTheSameBodiesAsParseWithResults() throws IOException {
        List<PlayerBody> viaParse = new BodyReader().parse(REAL_FILE);
        List<PlayerBody> viaResults = new BodyReader().parseWithResults(REAL_FILE).items();

        assertEquals(1, viaParse.size());
        assertEquals(viaResults.get(0).getName(), viaParse.get(0).getName());
        assertEquals(viaResults.get(0).getCount(), viaParse.get(0).getCount());
    }

    @Test
    void parseThrowsOnAHardGrammarError() throws IOException {
        Path file = tempDir.resolve("hard.txt");
        Files.writeString(file, "not a directive\n");

        assertThrows(ParseCancellationException.class, () -> new BodyReader().parse(file.toString()));
    }

    @Test
    void aMissingFileIsAnIOExceptionWhereCQuits() {
        assertThrows(IOException.class,
                () -> new BodyReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    @Test
    void bodiesComeBackNewestFirstAsCListsThem() throws IOException {
        // C's parse_body_body pushes each body on the front, so its list reads Third, Second, First.
        ParseResult<PlayerBody> result = load("order.txt", "body:First\nslot:WEAPON:a\nbody:Second\nslot:BOW:b\nbody:Third\nslot:LIGHT:c\n");

        assertEquals(List.of("Third", "Second", "First"),
                result.items().stream().map(PlayerBody::getName).toList());
    }

    @Test
    void eachSlotStaysWithTheBodyItFollowsWhenTheOrderIsReversed() throws IOException {
        // C's parse_body_slot appends to the body most recently pushed, so reversing the list
        // does not move a slot: Third holds LIGHT:c, Second holds BOW:b then CLOAK:d, First holds WEAPON:a.
        List<PlayerBody> bodies = load("binding.txt", "body:First\nslot:WEAPON:a\n"
                + "body:Second\nslot:BOW:b\nslot:CLOAK:d\nbody:Third\nslot:LIGHT:c\n").items();

        assertEquals("Third", bodies.get(0).getName());
        assertEquals(1, bodies.get(0).getCount());
        assertEquals(EquipmentSlotsEnum.EQUIP_LIGHT, bodies.get(0).getSlot(0).getType());
        assertEquals(2, bodies.get(1).getCount());
        assertEquals(EquipmentSlotsEnum.EQUIP_BOW, bodies.get(1).getSlot(0).getType());
        assertEquals(EquipmentSlotsEnum.EQUIP_CLOAK, bodies.get(1).getSlot(1).getType());
        assertEquals(EquipmentSlotsEnum.EQUIP_WEAPON, bodies.get(2).getSlot(0).getType());
    }

    @Test
    void everySlotTypeInCsTableOtherThanNoneResolves() throws IOException {
        // list-equip-slots.h, after NONE: WEAPON BOW RING AMULET LIGHT BODY_ARMOR CLOAK SHIELD HAT
        // GLOVES BOOTS. lookup_flag starts at FLAG_START (1), so each of these is found.
        String[] types = {"WEAPON", "BOW", "RING", "AMULET", "LIGHT", "BODY_ARMOR", "CLOAK",
                "SHIELD", "HAT", "GLOVES", "BOOTS"};
        StringBuilder text = new StringBuilder("body:All\n");
        for (String type : types)
            text.append("slot:").append(type).append(":n").append(type).append('\n');

        PlayerBody body = load("all-types.txt", text.toString()).items().get(0);

        assertEquals(types.length, body.getCount());
        for (int i = 0; i < types.length; i++)
            assertEquals(EquipmentSlotsEnum.valueOf("EQUIP_" + types[i]), body.getSlot(i).getType(), types[i]);
    }

    @Test
    void twoBodiesMayShareANameAsInC() throws IOException {
        // parse_body_body does no duplicate check; both bodies load, newest first.
        List<PlayerBody> bodies = load("dup.txt", "body:Same\nslot:WEAPON:a\nbody:Same\nslot:BOW:b\n").items();

        assertEquals(2, bodies.size());
        assertEquals(EquipmentSlotsEnum.EQUIP_BOW, bodies.get(0).getSlot(0).getType());
        assertEquals(EquipmentSlotsEnum.EQUIP_WEAPON, bodies.get(1).getSlot(0).getType());
    }

    @Test
    void aBodyNameKeepsItsColonsAndASlotNameItsSpaces() throws IOException {
        // C registers the body name as a str, which takes the rest of the line, colons included.
        // The slot name is a sym, which keeps its spaces; its colons are the pin further down.
        ParseResult<PlayerBody> result = load("names.txt", "body:Two Words: more\nslot:RING:on the left hand\n");

        assertEquals("Two Words: more", result.items().get(0).getName());
        assertEquals("on the left hand", result.items().get(0).getSlot(0).getName());
    }

    @Test
    void theGrammarRecordsTheBodyLineOfEachBodyAndTheErrorNamesIt() {
        // BodyReader hands back PlayerBodys, not records, so the record's line is read through the
        // assembler's message, which names the line of the body: line, not the bad slot: line.
        // The body: lines below are 6 and 2, counting the comment and the blank line.
        // Bodies reach the assembler newest first, so the later body is the first one reported.
        DataFileParseException later = assertThrows(DataFileParseException.class,
                () -> load("lines.txt", "# first body\nbody:Good\nslot:WEAPON:weapon\n\n"
                        + "# second body\nbody:Bad\nslot:NOTASLOT:x\n"));
        assertTrue(later.getMessage().contains("line: 6"), later.getMessage());

        DataFileParseException only = assertThrows(DataFileParseException.class,
                () -> load("line-two.txt", "# comment\nbody:Bad\nslot:NOTASLOT:x\n"));
        assertTrue(only.getMessage().contains("line: 2"), only.getMessage());
    }

    @Test
    void slotTypeNoneEndsTheLoadAsInC() {
        // C: lookup_flag(slots, "NONE") returns 0, so parse_body_slot returns PARSE_ERROR_INVALID_FLAG.
        assertThrows(DataFileParseException.class,
                () -> load("none.txt", "body:Odd\nslot:NONE:nothing\n"));
    }

    @Test
    void slotTypeMaxEndsTheLoadAsInC() {
        // C: "MAX" is not in the slots table, so lookup_flag returns 0 and the line is an invalid flag.
        assertThrows(DataFileParseException.class,
                () -> load("max.txt", "body:Odd\nslot:MAX:nothing\n"));
    }

    // ---- Differences from C ------------------------------------------------

    @Test
    void aLowerCaseSlotTypeIsAHardLexerErrorWhereCReportsAnInvalidFlag() throws IOException {
        // Both fail the load; only the channel differs (C: parser error, Java: the lexer's SLOT_NAME is A-Z and _).
        assertThrows(ParseCancellationException.class, () -> load("lower.txt", "body:Odd\nslot:weapon:weapon\n"));

    }

    @Test
    void aColonInASlotNameIsKeptHereWhereCCutsTheNameThere() throws IOException {
        // Accepted deviation, 2026-12-11. C registers the slot name as a sym, which parser_parse
        // cuts at the next ':' with strtok, so C names this slot "on the left". BodyLexer's COLON
        // switches to FREE_TEXT_MODE, whose STRING takes the rest of the line.
        ParseResult<PlayerBody> result = load("slot-colon.txt", "body:Odd\nslot:RING:on the left: hand\n");

        assertEquals("on the left: hand", result.items().get(0).getSlot(0).getName());
    }
}
