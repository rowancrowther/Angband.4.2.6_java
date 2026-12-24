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

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.objectproperty.ObjectProperty2Assembler;
import uk.co.jackoftradesltd.backend.parser.objectproperty.ObjectProperty2ParseRecord;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.objects.ObjectProperty;
import uk.co.jackoftradesltd.middle.objects.enums.*;
import uk.co.jackoftradesltd.testsupport.UIRegistryFixture;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks {@link ObjectProperty2Assembler} against C's {@code parse_object_property_*} handlers
 * in {@code obj-init.c}: the cases where C refuses a record or keeps the last of a repeated
 * line. The real-file comparison is not here because Gradle does not yet compile
 * {@code ObjectProperty2Grammar}, which lives in {@code src/main/gen}.
 *
 * <p>The cases build {@link Directive}s directly, so they test the assembler alone
 * and not the grammar.
 */
class ObjectProperty2AssemblerTest {

    /**
     * The UI registry as the previous test class left it, put back by {@link #restoreUIEntries()}.
     */
    private static UIRegistryFixture.Saved savedUIEntries;

    /**
     * Loads the real UI entries. The assembler drops a {@code bindui:} whose entry it cannot find,
     * as C does, and throws if the registry is not loaded at all.
     *
     * @throws IOException if a UI data file cannot be read
     */
    @BeforeAll
    static void loadUIEntries() throws IOException {
        savedUIEntries = UIRegistryFixture.loadReal();
        UIRegistryFixture.addEntries("ui_a", "ui_b", "ui_entry", "ui_a<STR>");
    }

    /**
     * Puts the UI registry back as it was found.
     */
    @AfterAll
    static void restoreUIEntries() {
        UIRegistryFixture.restore(savedUIEntries);
    }
    private static Directive d(String name, int line, String... values) {
        return new Directive(name, Arrays.asList(values), line);
    }

    private static List<ObjectProperty> assemble(Directive... directives) {
        return new ObjectProperty2Assembler().assemble(
                List.of(new ObjectProperty2ParseRecord(Arrays.asList(directives))), "test.txt");
    }

    @Test
    @DisplayName("a record with no type-mult or bindui line has an empty map and list, and mult 1 for any tval")
    void defaultsAreNotNull() {
        List<ObjectProperty> result = assemble(d("name", 1, "plain"));
        ObjectProperty p = result.getFirst();
        assertNotNull(p.getBoundEntries());
        assertTrue(p.getBoundEntries().isEmpty());
        assertEquals(1, p.getTypeMult(TValue.TV_SWORD));
    }

    @Test
    @DisplayName("bindui with no type: line is refused (C: PARSE_ERROR_MISSING_OBJ_PROP_TYPE)")
    void binduiWithoutTypeRefused() {
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("bindui", 2, "ui_entry", "", "0", null)));
    }

    @Test
    @DisplayName("bindui with a type but no code: line loads (C checks only the type)")
    void binduiWithTypeButNoCodeLoads() {
        List<ObjectProperty> result = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("bindui", 3, "ui_entry", "", "0", null));
        assertEquals(1, result.getFirst().getBoundEntries().size());
    }

    @Test
    @DisplayName("code: with no type: line is refused")
    void codeWithoutTypeRefused() {
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("code", 2, "SLOW_DIGEST")));
    }

    @Test
    @DisplayName("unknown subtype, id-type and code are refused")
    void unknownTokensRefused() {
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("subtype", 2, "nonsense")));
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("id-type", 2, "nonsense")));
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, "NOT_A_FLAG")));
    }

    @Test
    @DisplayName("a repeated msg: or desc: replaces the earlier text; every bindui: binds")
    void repeatedLines() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("msg", 3, "first"), d("msg", 4, "second"),
                d("desc", 5, "one"), d("desc", 6, "two"),
                d("bindui", 7, "ui_a", "", "0", null),
                d("bindui", 8, "ui_b", "", "1", "3")).getFirst();
        assertEquals("second", p.getMessage());
        assertEquals("two", p.getDescription());
        assertEquals(2, p.getBoundEntries().size());
        assertNull(p.getBoundEntries().get(0).value());
        assertEquals(3, p.getBoundEntries().get(1).value());
        assertTrue(p.getBoundEntries().get(1).aux());
    }

    @Test
    @DisplayName("a record with no type: line keeps no type (C: OBJ_PROPERTY_NONE)")
    void noTypeLoads() {
        ObjectProperty p = assemble(d("name", 1, "x")).getFirst();
        assertTrue(p.getType() == null || p.getType() == ObjPropertyType.OBJ_PROPERTY_NONE);
    }

    @Test
    @DisplayName("a repeated type: leaves getType and getPayload agreeing (C keeps the index, new type)")
    void repeatedTypeKeepsTypeAndPayloadTogether() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("code", 3, "SLOW_DIGEST"), d("type", 4, "stat")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_STAT, p.getType());
        assertEquals(p.getType(), p.getPayload().getType(),
                "payload still says " + p.getPayload().getType());
    }

    @Test
    @DisplayName("a record with a type: and no code: holds that type's index 0 (C: zeroed index, new type)")
    void typeOnlyRecordHoldsIndexZeroUnderItsType() {
        ObjectProperty flag = assemble(d("name", 1, "x"), d("type", 2, "flag")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_FLAG, flag.getType());
        assertEquals(ObjPropertyType.OBJ_PROPERTY_FLAG, flag.getPayload().getType());
        assertEquals(ObjectFlag.values()[0], flag.getPayload().getFlag(ObjPropertyType.OBJ_PROPERTY_FLAG));

        // C's obj_mods and element_names have no NONE, so index 0 is STR and ACID. The Java enums
        // carry a NONE placeholder at ordinal 0, which is why this is not values()[0].
        ObjectProperty mod = assemble(d("name", 1, "x"), d("type", 2, "mod")).getFirst();
        assertEquals(ObjectModifier.OM_STR, mod.getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));

        ObjectProperty resist = assemble(d("name", 1, "x"), d("type", 2, "resistance")).getFirst();
        assertEquals(ElementEnum.ELEM_ACID, resist.getPayload().getElement(ObjPropertyType.OBJ_PROPERTY_RESIST));
    }

    @Test
    @DisplayName("type:stat, code, type:mod keeps the same modifier under the new type (same table in C)")
    void statRetypedToModKeepsTheModifier() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "stat"),
                d("code", 3, "STR"), d("type", 4, "mod")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_MOD, p.getType());
        assertEquals(ObjPropertyType.OBJ_PROPERTY_MOD, p.getPayload().getType());
        assertEquals(ObjectModifier.OM_STR, p.getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));
    }

    @Test
    @DisplayName("a retype between two element types keeps the element and takes the new type")
    void elementRetypedToAnotherElementTypeKeepsTheElement() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "resistance"),
                d("code", 3, "FIRE"), d("type", 4, "immunity")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_IMM, p.getType());
        assertEquals(ObjPropertyType.OBJ_PROPERTY_IMM, p.getPayload().getType());
        assertEquals(ElementEnum.ELEM_FIRE, p.getPayload().getElement(ObjPropertyType.OBJ_PROPERTY_IMM));
    }

    @Test
    @DisplayName("a cross-table retype keeps the index and reads it in the new table when it fits (C does the same)")
    void crossTableRetypeKeepsTheIndexWhenItFits() {
        // SUST_STR is index 1 in obj_flags (NONE is 0); index 1 in obj_mods is INT (STR is 0).
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("code", 3, "SUST_STR"), d("type", 4, "mod")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_MOD, p.getType());
        assertEquals(ObjPropertyType.OBJ_PROPERTY_MOD, p.getPayload().getType());
        assertEquals(ObjectModifier.OM_INT, p.getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));

        // An element index also fits in the larger flag table. ACID is index 0 in element_names,
        // and index 0 in obj_flags is NONE.
        ObjectProperty q = assemble(d("name", 1, "x"), d("type", 2, "ignore"),
                d("code", 3, "ACID"), d("type", 4, "flag")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_FLAG, q.getPayload().getType());
        assertEquals(ObjectFlag.OF_NONE, q.getPayload().getFlag(ObjPropertyType.OBJ_PROPERTY_FLAG));
    }

    @Test
    @DisplayName("retyping away and back leaves the original code in place (C: the index never changed)")
    void retypingAwayAndBackKeepsTheOriginalCode() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("code", 3, "SUST_STR"), d("type", 4, "mod"), d("type", 5, "flag")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_FLAG, p.getType());
        assertEquals(ObjectFlag.OF_SUST_STR, p.getPayload().getFlag(ObjPropertyType.OBJ_PROPERTY_FLAG));
    }

    @Test
    @DisplayName("a later code: after a retype resolves in the new table and replaces the earlier one")
    void aCodeAfterARetypeResolvesInTheNewTable() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("code", 3, "SUST_STR"), d("type", 4, "mod"), d("code", 5, "DEX")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_MOD, p.getPayload().getType());
        assertEquals(ObjectModifier.OM_DEX, p.getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));
    }

    @Test
    @DisplayName("a retype whose carried index is past the new table is refused (C: stores the index and loads)")
    void retypeWithAnIndexPastTheNewTableIsRefused() {
        // OF_BLESSED and OF_DRAIN_EXP both have a flag index past the modifier and element tables.
        DataFileParseException toMod = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, "BLESSED"), d("type", 4, "mod")));
        assertTrue(toMod.getMessage().contains("out of range"), toMod.getMessage());
        assertTrue(toMod.getMessage().contains("line: 4"), toMod.getMessage());

        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, "BLESSED"), d("type", 4, "stat")));
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, "DRAIN_EXP"), d("type", 4, "ignore")));
    }

    @Test
    @DisplayName("a flag at index 16 retyped to mod loads, holding OM_MAX; index 17 is refused (accepted)")
    void aRetypeLandingOnOmMaxLoads() {
        // obj_mods has 16 entries (index 0 to 15), so index 16 is the NULL slot. The Java enum has
        // OM_MAX there (ordinal 17, one more than the C index), so it loads. Index 17 is past it.
        ObjectFlag flag = ObjectFlag.values()[ObjectModifier.OM_MAX.ordinal() - 1];
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("code", 3, flag.name()), d("type", 4, "mod")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_MOD, p.getPayload().getType());
        assertEquals(ObjectModifier.OM_MAX, p.getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));

        ObjectFlag next = ObjectFlag.values()[ObjectModifier.OM_MAX.ordinal()];
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, next.name()), d("type", 4, "mod")));
    }

    @Test
    @DisplayName("the last slot of each table a retype can land in loads, and the next index is refused")
    void theEdgeOfEachRetypeTargetTable() {
        // Flag index 25 is ELEM_MAX's slot (element_names has 25 entries, 0 to 24); 26 is past it.
        ObjectFlag landsOnElemMax = ObjectFlag.values()[ElementEnum.ELEM_MAX.ordinal() - 1];
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("code", 3, landsOnElemMax.name()), d("type", 4, "resistance")).getFirst();
        assertEquals(ElementEnum.ELEM_MAX, p.getPayload().getElement(ObjPropertyType.OBJ_PROPERTY_RESIST));
        ObjectFlag pastElements = ObjectFlag.values()[ElementEnum.ELEM_MAX.ordinal()];
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, pastElements.name()),
                        d("type", 4, "resistance")));

        // Element index 16 is OM_MAX's slot in obj_mods; element index 17 is past it.
        ElementEnum landsOnOmMax = ElementEnum.values()[ObjectModifier.OM_MAX.ordinal()];
        ObjectProperty q = assemble(d("name", 1, "x"), d("type", 2, "resistance"),
                d("code", 3, bareElement(landsOnOmMax)), d("type", 4, "mod")).getFirst();
        assertEquals(ObjectModifier.OM_MAX, q.getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));
        ElementEnum pastMods = ElementEnum.values()[ObjectModifier.OM_MAX.ordinal() + 1];
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "resistance"), d("code", 3, bareElement(pastMods)),
                        d("type", 4, "mod")));
        // The refusal must come from the retype, not from the code: line before it.
        assertTrue(e.getMessage().contains("out of range"), e.getMessage());
    }

    /** The name C's {@code element_names} holds, which is all that {@code code:} accepts. */
    private static String bareElement(ElementEnum element) {
        return element.name().substring("ELEM_".length());
    }

    @Test
    @DisplayName("an element index past the modifier table is refused on a retype to mod or stat")
    void elementRetypedToModPastTheTableIsRefused() {
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "resistance"), d("code", 3, "FORCE"), d("type", 4, "mod")));
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "immunity"), d("code", 3, "FORCE"), d("type", 4, "stat")));
    }

    @Test
    @DisplayName("the carried code does not leak into the next record")
    void theCarriedCodeDoesNotLeakIntoTheNextRecord() {
        List<ObjectProperty> result = new ObjectProperty2Assembler().assemble(List.of(
                new ObjectProperty2ParseRecord(Arrays.asList(d("name", 1, "a"), d("type", 2, "flag"),
                        d("code", 3, "BLESSED"))),
                new ObjectProperty2ParseRecord(Arrays.asList(d("name", 4, "b"), d("type", 5, "mod")))), "test.txt");
        // The second record holds the zeroed index, which is STR in obj_mods, not BLESSED's index.
        assertEquals(ObjectModifier.OM_STR,
                result.get(1).getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));
    }

    // ---- code: values that name a sentinel or another table's constant ----
    // C resolves a code: line with code_index_in_array over the table the type: selects:
    // obj_mods (stats then modifiers, no NONE, no MAX), obj_flags ("NONE" first, "MAX" last)
    // and element_names (no NONE, no MAX). A name the table lacks is refused.

    @ParameterizedTest(name = "[{index}] type:{0} code:{1} is refused")
    @CsvSource({"stat, NONE", "stat, OM_NONE", "stat, MAX", "stat, OM_MAX",
            "mod, NONE", "mod, OM_NONE", "mod, MAX", "mod, OM_MAX"})
    @DisplayName("a modifier code that names a sentinel is refused (obj_mods has neither)")
    void modifierSentinelCodesAreRefused(String type, String code) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, type), d("code", 3, code)));
        assertTrue(e.getMessage().contains("sentinel"), e.getMessage());
    }

    @ParameterizedTest(name = "[{index}] type:{0} code:{1} is refused")
    @CsvSource({"ignore, NONE", "ignore, ELEM_NONE", "ignore, MAX", "ignore, ELEM_MAX",
            "resistance, NONE", "resistance, ELEM_NONE", "resistance, MAX", "resistance, ELEM_MAX",
            "vulnerability, NONE", "vulnerability, ELEM_MAX", "immunity, NONE", "immunity, ELEM_MAX"})
    @DisplayName("an element code that names a sentinel is refused (element_names has neither)")
    void elementSentinelCodesAreRefused(String type, String code) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, type), d("code", 3, code)));
        assertTrue(e.getMessage().contains("illegal Elemental enum value: " + code), e.getMessage());
    }

    @ParameterizedTest(name = "[{index}] type:{0} code:{1} is refused")
    @CsvSource({"resistance, fire", "resistance, ELEM_FIRE", "ignore, Fire", "vulnerability, elem_fire",
            "immunity, ELEM_ACID"})
    @DisplayName("an element code in the wrong case or with the ELEM_ prefix is refused, as streq refuses it")
    void elementCodesAreMatchedExactlyAsInC(String type, String code) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, type), d("code", 3, code)));
        assertTrue(e.getMessage().contains("illegal Elemental enum value: " + code), e.getMessage());
    }

    @ParameterizedTest(name = "[{index}] type:flag code:{0} loads as OF_NONE")
    @CsvSource({"NONE", "OF_NONE"})
    @DisplayName("type:flag with code:NONE loads as index 0 (obj_flags starts with NONE)")
    void flagNoneLoadsAsIndexZero(String code) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, code)).getFirst();
        assertEquals(ObjectFlag.OF_NONE, p.getPayload().getFlag(ObjPropertyType.OBJ_PROPERTY_FLAG));
    }

    @ParameterizedTest(name = "[{index}] type:flag code:{0} loads as OF_MAX")
    @CsvSource({"MAX", "OF_MAX"})
    @DisplayName("type:flag with code:MAX loads as the last index (obj_flags ends with MAX)")
    void flagMaxLoadsAsTheLastIndex(String code) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, code)).getFirst();
        assertEquals(ObjectFlag.OF_MAX, p.getPayload().getFlag(ObjPropertyType.OBJ_PROPERTY_FLAG));
    }

    @ParameterizedTest(name = "[{index}] adjective:\"{0}\" is stored as written")
    @ValueSource(strings = {"fast", "fast moving", "Slow", "half-hearted", " foo", "foo ", " "})
    @DisplayName("B6: adjective: and neg-adjective: keep the whole value as written (C: a str takes the rest of the line)")
    void anAdjectiveIsStoredAsWritten(String value) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "stat"),
                d("adjective", 3, value), d("neg-adjective", 4, value)).getFirst();
        assertEquals(value, p.getAdjective());
        assertEquals(value, p.getNegAdjective());
    }

    @Test
    @DisplayName("B6: a repeated adjective: or neg-adjective: replaces the earlier one")
    void aRepeatedAdjectiveKeepsTheLast() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "stat"),
                d("adjective", 3, "first one"), d("adjective", 4, "Second"),
                d("neg-adjective", 5, "weak one"), d("neg-adjective", 6, "Weaker")).getFirst();
        assertEquals("Second", p.getAdjective());
        assertEquals("Weaker", p.getNegAdjective());
    }

    @ParameterizedTest(name = "[{index}] type:{0} code:{1} is refused")
    @CsvSource({"flag, NOT_A_FLAG", "flag, OF_NOT_A_FLAG", "flag, OM_NONE", "flag, OM_MAX", "flag, ELEM_NONE",
            "flag, ELEM_MAX", "mod, NOT_A_FLAG", "mod, OF_NONE", "mod, OF_MAX", "mod, ELEM_NONE", "mod, ELEM_MAX",
            "stat, OF_MAX", "resistance, NOT_A_FLAG", "resistance, OM_NONE", "resistance, OM_MAX",
            "resistance, OF_NONE", "resistance, OF_MAX", "ignore, OF_NONE", "immunity, OM_MAX"})
    @DisplayName("a name the selected table lacks is refused, whichever table it belongs to")
    void aNameTheTableLacksIsRefused(String type, String code) {
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, type), d("code", 3, code)));
    }

    @Test
    @DisplayName("a bindui: is frozen at its line: a later code: does not change it (C binds at the line)")
    void aBindingKeepsTheCodeCurrentAtItsLine() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"), d("code", 3, "SUST_STR"),
                d("bindui", 4, "ui_a", "", "0", "0"), d("code", 5, "FREE_ACT")).getFirst();
        ObjectProperty.UIBinding binding = p.getBoundEntries().getFirst();
        assertEquals(ObjectFlag.OF_SUST_STR, binding.code().getFlag(ObjPropertyType.OBJ_PROPERTY_FLAG));
        assertEquals(ObjectFlag.OF_FREE_ACT, p.getPayload().getFlag(ObjPropertyType.OBJ_PROPERTY_FLAG));
    }

    @Test
    @DisplayName("a bindui: with no code: yet binds index 0 (STR) even if code: SPEED follows (C index 0)")
    void aBindingBeforeAnyCodeBindsIndexZero() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "mod"),
                d("bindui", 3, "ui_a", "", "0", "0"), d("code", 4, "SPEED")).getFirst();
        ObjectProperty.UIBinding binding = p.getBoundEntries().getFirst();
        assertEquals(ObjectModifier.OM_STR, binding.code().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));
        assertEquals(ObjectModifier.OM_SPEED, p.getPayload().getModifier(ObjPropertyType.OBJ_PROPERTY_MOD));
    }

    @Test
    @DisplayName("a bindui: keeps the type current at its line when type: is changed afterwards")
    void aBindingKeepsTheTypeCurrentAtItsLine() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("bindui", 3, "ui_a", "", "0", "0"), d("type", 4, "mod")).getFirst();
        assertEquals(ObjPropertyType.OBJ_PROPERTY_FLAG, p.getBoundEntries().getFirst().type());
        assertEquals(ObjPropertyType.OBJ_PROPERTY_MOD, p.getType());
    }

    @Test
    @DisplayName("a bindui: naming no UI entry is dropped without error (C: the bind returns 1 and is ignored)")
    void aBinduiNamingNoEntryIsDropped() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("bindui", 3, "no_such_entry", "", "0", null),
                d("bindui", 4, "ui_a", "", "0", null)).getFirst();
        assertEquals(1, p.getBoundEntries().size());
        assertEquals("ui_a", p.getBoundEntries().getFirst().entry());
    }

    @Test
    @DisplayName("the tag is part of the name looked up: ui_a<STR> binds, ui_a<DEX> is dropped")
    void theTagIsPartOfTheNameLookedUp() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("bindui", 3, "ui_a", "STR", "0", null),
                d("bindui", 4, "ui_a", "DEX", "0", null)).getFirst();
        assertEquals(1, p.getBoundEntries().size());
        assertEquals("ui_a<STR>", p.getBoundEntries().getFirst().entry());
    }

    @Test
    @DisplayName("a bindui: with a bad aux or value is refused even when no UI entry has its name (C reads the numbers first)")
    void aBadNumberIsRefusedWhateverTheEntry() {
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"),
                        d("bindui", 3, "no_such_entry", "", "abc", null)));
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"),
                        d("bindui", 3, "no_such_entry", "", "0", "abc")));
    }

    // ---- the number of values, the unknown directive and the name check ----
    // The grammar always builds the right number of values, always starts a record with name: and builds
    // only the thirteen directives, so these cases are built by hand.

    /**
     * C's {@code parser_parse} refuses a line with a field missing before any handler runs. Three
     * values is wrong for every directive, which takes one, two ({@code type-mult}) or four
     * ({@code bindui}). The message names the directive's noun, the number expected and every value.
     *
     * <p>Function aDirectiveWithTheWrongNumberOfValuesIsRefused coded on 261219.
     *
     * @param directive the directive under test
     * @param noun      the word its message uses for it
     * @param expected  the number of values the directive takes
     */
    @ParameterizedTest(name = "[{index}] {0} with three values is refused (should be {2})")
    @CsvSource({"name, name, 1", "type, type, 1", "subtype, subtype, 1", "id-type, id type, 1",
            "code, code, 1", "power, power, 1", "mult, mult, 1", "type-mult, type-mult, 2",
            "adjective, adjective, 1", "neg-adjective, neg-adjective, 1", "msg, msg, 1",
            "bindui, bindui, 4", "desc, desc, 1"})
    @DisplayName("a directive with the wrong number of values is refused, naming the directive and the values")
    void aDirectiveWithTheWrongNumberOfValuesIsRefused(String directive, String noun, int expected) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d(directive, 3, "a", "b", "c")));
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
        assertTrue(e.getMessage().contains("incorrect number of " + noun + " values (should be " + expected
                + "): a, b, c"), e.getMessage());
    }

    /**
     * A directive with no values at all is refused like any other wrong count, with nothing after
     * the colon in the message. It is not a crash in the code that builds the message.
     *
     * <p>Function aDirectiveWithNoValuesIsRefusedWithAnEmptyList coded on 261219.
     */
    @Test
    @DisplayName("a directive with no values is refused with an empty list, not a StringIndexOutOfBoundsException")
    void aDirectiveWithNoValuesIsRefusedWithAnEmptyList() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> assemble(d("name", 1)));
        assertTrue(e.getMessage().endsWith("(should be 1): "), e.getMessage());
    }

    /**
     * Function anUnknownDirectiveIsRefused coded on 261219.
     */
    @Test
    @DisplayName("a directive the assembler has no handler for is refused, naming it and its line")
    void anUnknownDirectiveIsRefused() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("frobnicate", 2, "y")));
        assertTrue(e.getMessage().contains("line: 2"), e.getMessage());
        assertTrue(e.getMessage().contains("an unknown directive: frobnicate"), e.getMessage());
    }

    /**
     * Every C handler but {@code parse_object_property_name} returns
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER} when there is no current struct.
     *
     * <p>Function aDirectiveBeforeTheNameIsRefused coded on 261219.
     *
     * @param directive the directive placed first in the record
     */
    @ParameterizedTest(name = "[{index}] {0} before the name is refused")
    @ValueSource(strings = {"type", "subtype", "id-type", "code", "power", "mult", "type-mult", "adjective",
            "neg-adjective", "msg", "bindui", "desc"})
    @DisplayName("a directive that comes before the name: line is refused, naming the directive")
    void aDirectiveBeforeTheNameIsRefused(String directive) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d(directive, 1, "x")));
        assertTrue(e.getMessage().contains("a directive: " + directive + " before the name directive"),
                e.getMessage());
    }

    // ---- type-mult: ----
    // C's parse_object_property_type_mult resolves each line with tval_find_idx as it reads it and writes
    // type_mult[tval] at once. tval_find_idx reads a number (blanks allowed after it, below TV_MAX), else
    // compares the whole text with the tval names, so a name with a blank on either side matches nothing.

    /**
     * Function aTvalWrittenTwiceUnderTwoSpellingsKeepsTheLaterFigure coded on 261219.
     */
    @Test
    @DisplayName("type-mult: soft armor 2, soft armour 3, soft armor 4 ends at 4 (C writes the slot at each line)")
    void aTvalWrittenTwiceUnderTwoSpellingsKeepsTheLaterFigure() {
        ObjectProperty p = assemble(d("name", 1, "x"),
                d("type-mult", 2, "soft armor", "2"),
                d("type-mult", 3, "soft armour", "3"),
                d("type-mult", 4, "soft armor", "4")).getFirst();
        assertEquals(4, p.getTypeMult(TValue.TV_SOFT_ARMOR));
    }

    /**
     * The tval number 3 is the same slot as the name at index 3, so the expected tval is taken by
     * its number and not by writing the name out.
     *
     * <p>Function aTvalWrittenAsANumberLoadsWithOrWithoutATrailingBlank coded on 261219.
     *
     * @param tval the tval text as written
     */
    @ParameterizedTest(name = "[{index}] type-mult:\"{0}\" loads as tval 3")
    @ValueSource(strings = {"3", "3 "})
    @DisplayName("a tval written as a number loads, with or without a trailing blank (C: contains_only_spaces)")
    void aTvalWrittenAsANumberLoadsWithOrWithoutATrailingBlank(String tval) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type-mult", 2, tval, "2")).getFirst();
        assertEquals(2, p.getTypeMult(TValue.fromName(3)));
    }

    /**
     * Function aTvalThatMatchesNothingIsRefused coded on 261219.
     *
     * @param tval the tval text as written
     */
    @ParameterizedTest(name = "[{index}] type-mult:\"{0}\" is refused")
    @ValueSource(strings = {"gloves ", " gloves", "3x", "", "-", "not a tval"})
    @DisplayName("a tval that matches no name or number is refused, quoted as written (a name is not trimmed)")
    void aTvalThatMatchesNothingIsRefused(String tval) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type-mult", 2, tval, "2")));
        assertTrue(e.getMessage().contains("an unknown TValue value: " + tval), e.getMessage());
    }

    /**
     * C's {@code tval_find_idx} takes a number only below {@code TV_MAX}, and {@code list-tvals.h}
     * has 36 rows ({@code NULL} to {@code GOLD}), so 35 is the last tval and 36 is refused.
     *
     * <p>Function theLastTvalNumberLoadsAndTheNextIsRefused coded on 261219.
     */
    @Test
    @DisplayName("type-mult: a tval number of 35 (gold) loads and 36 (TV_MAX) is refused")
    void theLastTvalNumberLoadsAndTheNextIsRefused() {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type-mult", 2, "35", "2")).getFirst();
        assertEquals(2, p.getTypeMult(TValue.TV_GOLD));
        assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type-mult", 2, "36", "2")));
    }

    // ---- subtype: and id-type: ----
    // C's parse_object_property_subtype and parse_object_property_id_type compare the whole text with
    // streq against each token in turn and refuse anything else. An empty field never reaches them:
    // parser_parse gives PARSE_ERROR_MISSING_FIELD. Neither handler looks at the property's type.

    /**
     * Function eachSubtypeTokenGivesItsGrouping coded on 261219.
     *
     * @param token    the {@code subtype:} text, as C's {@code streq} chain spells it
     * @param expected the {@code OFT_*} constant C's chain assigns
     */
    @ParameterizedTest(name = "[{index}] subtype:{0} gives {1}")
    @CsvSource({"sustain, OFT_SUST", "protection, OFT_PROT", "misc ability, OFT_MISC", "light, OFT_LIGHT",
            "melee, OFT_MELEE", "bad, OFT_BAD", "dig, OFT_DIG", "throw, OFT_THROW",
            "curse-only, OFT_CURSE_ONLY"})
    @DisplayName("each of the nine subtype: tokens gives the grouping C's chain assigns")
    void eachSubtypeTokenGivesItsGrouping(String token, ObjectFlagType expected) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"), d("subtype", 3, token)).getFirst();
        assertEquals(expected, p.getSubtype());
    }

    /**
     * Function aSubtypeNeedNotBelongToAFlag coded on 261219.
     */
    @Test
    @DisplayName("subtype: loads on a stat record and on a record with no type (C stores it on any property)")
    void aSubtypeNeedNotBelongToAFlag() {
        assertEquals(ObjectFlagType.OFT_SUST,
                assemble(d("name", 1, "x"), d("type", 2, "stat"), d("subtype", 3, "sustain")).getFirst().getSubtype());
        assertEquals(ObjectFlagType.OFT_DIG,
                assemble(d("name", 1, "x"), d("subtype", 2, "dig")).getFirst().getSubtype());
    }

    /**
     * Function aSubtypeThatIsNotExactlyATokenIsRefused coded on 261219.
     *
     * @param token the {@code subtype:} text as written
     */
    @ParameterizedTest(name = "[{index}] subtype:\"{0}\" is refused")
    @ValueSource(strings = {"", "Sustain", "SUSTAIN", "sustain ", " sustain", "misc  ability", "miscability",
            "none", "NONE", "OFT_SUST", "OFT_NONE", "OFT_MAX", "SUST", "curse_only", "x"})
    @DisplayName("subtype: other than an exact token is refused, the empty text included (C: streq, or a missing field)")
    void aSubtypeThatIsNotExactlyATokenIsRefused(String token) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("subtype", 3, token)));
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
        assertTrue(e.getMessage().contains("an unknown subtype value: " + token), e.getMessage());
    }

    /**
     * Function aRepeatedSubtypeKeepsTheLast coded on 261219.
     */
    @Test
    @DisplayName("a repeated subtype: replaces the earlier one, and a record with none keeps OFT_NONE")
    void aRepeatedSubtypeKeepsTheLast() {
        assertEquals(ObjectFlagType.OFT_BAD, assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("subtype", 3, "light"), d("subtype", 4, "bad")).getFirst().getSubtype());
        assertEquals(ObjectFlagType.OFT_NONE, assemble(d("name", 1, "x")).getFirst().getSubtype());
    }

    /**
     * Function eachIdTypeTokenGivesItsCategory coded on 261219.
     *
     * @param token    the {@code id-type:} text, as C's {@code streq} chain spells it
     * @param expected the {@code OFID_*} constant C's chain assigns
     */
    @ParameterizedTest(name = "[{index}] id-type:{0} gives {1}")
    @CsvSource({"on effect, OFID_NORMAL", "timed, OFID_TIMED", "on wield, OFID_WIELD"})
    @DisplayName("each of the three id-type: tokens gives the category C's chain assigns")
    void eachIdTypeTokenGivesItsCategory(String token, ObjectFlagID expected) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"), d("id-type", 3, token)).getFirst();
        assertEquals(expected, p.getIdType());
    }

    /**
     * Function anIdTypeThatIsNotExactlyATokenIsRefused coded on 261219.
     *
     * @param token the {@code id-type:} text as written
     */
    @ParameterizedTest(name = "[{index}] id-type:\"{0}\" is refused")
    @ValueSource(strings = {"", "On Effect", "TIMED", "timed ", " timed", "on  wield", "onwield", "normal",
            "none", "NONE", "OFID_TIMED", "OFID_NONE", "x"})
    @DisplayName("id-type: other than an exact token is refused, the empty text included (C: streq, or a missing field)")
    void anIdTypeThatIsNotExactlyATokenIsRefused(String token) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d("type", 2, "flag"), d("id-type", 3, token)));
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
        assertTrue(e.getMessage().contains("an unknown id-type value: " + token), e.getMessage());
    }

    /**
     * Function anIdTypeNeedNotBelongToAFlagAndTheLastOneWins coded on 261219.
     */
    @Test
    @DisplayName("id-type: loads on a stat record and a record with no type; the last one wins; none keeps OFID_NONE")
    void anIdTypeNeedNotBelongToAFlagAndTheLastOneWins() {
        assertEquals(ObjectFlagID.OFID_TIMED,
                assemble(d("name", 1, "x"), d("type", 2, "stat"), d("id-type", 3, "timed")).getFirst().getIdType());
        assertEquals(ObjectFlagID.OFID_WIELD,
                assemble(d("name", 1, "x"), d("id-type", 2, "on effect"), d("id-type", 3, "on wield"))
                        .getFirst().getIdType());
        assertEquals(ObjectFlagID.OFID_NONE, assemble(d("name", 1, "x")).getFirst().getIdType());
    }

    // ---- power:, mult: and the name ----
    // C reads each with parser_getint, which is strtol with base 0: decimal, 0x hex, leading-0 octal,
    // an optional sign. A record with neither line keeps the 0 of C's zero-filled struct.

    /**
     * Function powerAndMultAreReadWithBaseZeroAndStoredSeparately coded on 261219.
     *
     * @param text     the figure as written
     * @param expected what {@code strtol(text, &end, 0)} gives
     */
    @ParameterizedTest(name = "[{index}] power:{0} and mult:{0} give {1}")
    @CsvSource({"5, 5", "0, 0", "-3, -3", "+7, 7", "0x10, 16", "0X1f, 31", "010, 8", "-010, -8", "007, 7"})
    @DisplayName("power: and mult: read their figure as strtol base 0 does, each into its own field")
    void powerAndMultAreReadWithBaseZeroAndStoredSeparately(String text, int expected) {
        ObjectProperty onlyPower = assemble(d("name", 1, "x"), d("power", 2, text)).getFirst();
        assertEquals(expected, onlyPower.getPower());
        assertEquals(0, onlyPower.getMult());
        ObjectProperty onlyMult = assemble(d("name", 1, "x"), d("mult", 2, text)).getFirst();
        assertEquals(expected, onlyMult.getMult());
        assertEquals(0, onlyMult.getPower());
    }

    /**
     * Function aPowerOrMultThatIsNotANumberIsRefused coded on 261219.
     *
     * @param directive {@code power} or {@code mult}
     */
    @ParameterizedTest(name = "[{index}] {0}:abc is refused")
    @ValueSource(strings = {"power", "mult"})
    @DisplayName("power: or mult: with no number to read is refused, naming its line")
    void aPowerOrMultThatIsNotANumberIsRefused(String directive) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                assemble(d("name", 1, "x"), d(directive, 2, "abc")));
        assertTrue(e.getMessage().contains("line: 2"), e.getMessage());
    }

    /**
     * Function aRepeatedPowerAndMultKeepTheLastAndDefaultsAreZero coded on 261219.
     */
    @Test
    @DisplayName("a repeated power: or mult: keeps the last; a record with neither has 0; the name is stored")
    void aRepeatedPowerAndMultKeepTheLastAndDefaultsAreZero() {
        ObjectProperty p = assemble(d("name", 1, "Slow Digestion"), d("power", 2, "4"), d("power", 3, "9"),
                d("mult", 4, "2"), d("mult", 5, "3")).getFirst();
        assertEquals("Slow Digestion", p.getName());
        assertEquals(9, p.getPower());
        assertEquals(3, p.getMult());
        ObjectProperty plain = assemble(d("name", 1, "plain")).getFirst();
        assertEquals(0, plain.getPower());
        assertEquals(0, plain.getMult());
        assertNull(plain.getMessage());
        assertNull(plain.getDescription());
        assertNull(plain.getAdjective());
        assertNull(plain.getNegAdjective());
    }

    /**
     * C starts a new zero-filled struct at each {@code name:}, so nothing set on one record shows in
     * the next.
     *
     * <p>Function nothingCarriesFromOneRecordToTheNext coded on 261219.
     */
    @Test
    @DisplayName("a second record starts clean: power, subtype, id-type, type-mult and messages do not carry over")
    void nothingCarriesFromOneRecordToTheNext() {
        ObjectProperty2ParseRecord first = new ObjectProperty2ParseRecord(Arrays.asList(
                d("name", 1, "a"), d("type", 2, "flag"), d("subtype", 3, "dig"), d("id-type", 4, "timed"),
                d("power", 5, "7"), d("type-mult", 6, "soft armor", "5"), d("msg", 7, "m")));
        ObjectProperty2ParseRecord second = new ObjectProperty2ParseRecord(List.of(d("name", 8, "b")));
        List<ObjectProperty> result = new ObjectProperty2Assembler().assemble(List.of(first, second), "test.txt");
        assertEquals(2, result.size());
        ObjectProperty b = result.get(1);
        assertEquals("b", b.getName());
        assertEquals(ObjPropertyType.OBJ_PROPERTY_NONE, b.getType());
        assertEquals(ObjectFlagType.OFT_NONE, b.getSubtype());
        assertEquals(ObjectFlagID.OFID_NONE, b.getIdType());
        assertEquals(0, b.getPower());
        assertEquals(1, b.getTypeMult(TValue.TV_SOFT_ARMOR));
        assertNull(b.getMessage());
    }

    // ---- bindui: aux and value ----
    // C: isaux = (parser_getint(p, "aux") != 0) and val = parser_getint(p, "uival") when the field is
    // present, both strtol base 0. have_val keeps "no value" apart from a written 0.

    /**
     * Function theAuxFigureIsTrueWhenStrtolReadsItAsNonZero coded on 261219.
     *
     * @param text     the aux figure as written
     * @param expected whether {@code strtol(text, &end, 0) != 0}
     */
    @ParameterizedTest(name = "[{index}] bindui aux {0} gives aux={1}")
    @CsvSource({"0, false", "1, true", "2, true", "-1, true", "+1, true", "0x0, false", "0x1, true", "00, false",
            "010, true", "-0, false"})
    @DisplayName("bindui: aux is true exactly when strtol base 0 reads a non-zero figure")
    void theAuxFigureIsTrueWhenStrtolReadsItAsNonZero(String text, boolean expected) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("bindui", 3, "ui_a", "", text, null)).getFirst();
        assertEquals(expected, p.getBoundEntries().getFirst().aux());
    }

    /**
     * Function theBindingValueKeepsNoValueApartFromZero coded on 261219.
     *
     * @param text     the explicit value as written
     * @param expected what {@code strtol(text, &end, 0)} gives
     */
    @ParameterizedTest(name = "[{index}] bindui value {0} gives {1}")
    @CsvSource({"0, 0", "5, 5", "-5, -5", "0x10, 16", "010, 8"})
    @DisplayName("bindui: an explicit value is read as strtol base 0 does; a written 0 is a value, not 'none'")
    void theBindingValueKeepsNoValueApartFromZero(String text, int expected) {
        ObjectProperty p = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("bindui", 3, "ui_a", "", "0", text)).getFirst();
        assertEquals(expected, p.getBoundEntries().getFirst().value());
        ObjectProperty none = assemble(d("name", 1, "x"), d("type", 2, "flag"),
                d("bindui", 3, "ui_a", "", "0", null)).getFirst();
        assertNull(none.getBoundEntries().getFirst().value());
    }
}
