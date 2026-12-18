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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourKindAssembler;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourKindParseRecord;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourParseRecord;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.objects.FlavourKind;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the name path of the {@code fixed:} sval in {@link FlavourKindAssembler} against C's
 * {@code lookup_sval} ({@code obj-util.c}) and the {@code uint8_t sval} of {@code struct flavor}
 * ({@code object.h}), for the cases the miss and numeric tests leave out.
 *
 * <p>{@code lookup_sval} walks {@code k_info} in table order and returns the sval of the first kind
 * of the right tval whose name matches, so of two kinds with one name the earlier wins. The sval it
 * returns is an {@code int}, and the flavour holds it in a {@code uint8_t}, so a kind sval of 300 is
 * stored as 44. Each {@code kind:} block resolves against its own tval, so one name can be a hit in
 * one block and a miss in the next.
 *
 * <p>The object-kind table is seeded afresh for each test and restored afterwards.
 *
 * <p>Class FlavourKindAssemblerKindNameTest coded on 261217, commented in full on 261217.
 *
 * @author Rowan Crowther
 */
class FlavourKindAssemblerKindNameTest {

    private static final String FILE = "flavor.txt";

    private Object savedObjectKinds;
    private Object savedKindsByTvalSval;

    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    @BeforeEach
    void seed() throws Exception {
        savedObjectKinds = setStatic("objectKinds", new ArrayList<ObjectKind>());
        savedKindsByTvalSval = setStatic("kindsByTvalSval", new HashMap<TValue, Map<Integer, ObjectKind>>());
    }

    @AfterEach
    void restore() throws Exception {
        setStatic("objectKinds", savedObjectKinds);
        setStatic("kindsByTvalSval", savedKindsByTvalSval);
    }

    private static void addKind(TValue tval, String name, int sval) {
        ObjectKind kind = new ObjectKind(null, 0, 0, 0, 0, name, tval, name, null, false);
        ObjectRegistry.addObjectKind(kind);
        kind.setsVal(sval);
    }

    private static FlavourKindParseRecord block(String tval, String glyph, int line, String sval) {
        return new FlavourKindParseRecord(tval, glyph,
                List.of(new FlavourParseRecord("1", sval, "Yellow", "Foo", 2)), line);
    }

    private static int svalOf(FlavourKind kind) {
        return kind.getFlavours().getFirst().getsVal();
    }

    /** A kind sval of 300 does not fit a {@code uint8_t}: C stores 300 mod 256, which is 44. */
    @Test
    void aKindSvalPastEightBitsIsWrapped() {
        addKind(TValue.TV_RING, "Ring of Power", 300);
        addKind(TValue.TV_RING, "Ring of Zero", 256);
        addKind(TValue.TV_RING, "Ring of Edge", 255);
        List<FlavourKind> kinds = new FlavourKindAssembler().assemble(List.of(
                block("ring", "=", 1, "Ring of Power"),
                block("ring", "=", 5, "Ring of Zero"),
                block("ring", "=", 9, "Ring of Edge")), FILE);
        assertEquals(44, svalOf(kinds.get(0)));
        assertEquals(0, svalOf(kinds.get(1)));
        assertEquals(255, svalOf(kinds.get(2)));
    }

    /** {@code lookup_sval} returns on the first match in table order, so the earlier of two twins wins. */
    @Test
    void theFirstKindOfANameInTableOrderWins() {
        addKind(TValue.TV_RING, "Ring of Twins", 3);
        addKind(TValue.TV_RING, "Ring of Twins", 9);
        List<FlavourKind> kinds = new FlavourKindAssembler().assemble(
                List.of(block("ring", "=", 1, "Ring of Twins")), FILE);
        assertEquals(3, svalOf(kinds.getFirst()));
    }

    /**
     * A ring kind exists and an amulet kind does not, so the same symbol is a hit in the ring block and
     * a miss (255) in the amulet block that follows it, and the order of the blocks does not matter.
     */
    @Test
    void eachBlockResolvesAgainstItsOwnTval() {
        addKind(TValue.TV_RING, "Shared Name", 7);
        List<FlavourKind> kinds = new FlavourKindAssembler().assemble(List.of(
                block("ring", "=", 1, "Shared Name"),
                block("amulet", "\"", 5, "Shared Name"),
                block("ring", "=", 9, "Shared Name")), FILE);
        assertEquals(7, svalOf(kinds.get(0)));
        assertEquals(255, svalOf(kinds.get(1)));
        assertEquals(7, svalOf(kinds.get(2)));
    }
}
