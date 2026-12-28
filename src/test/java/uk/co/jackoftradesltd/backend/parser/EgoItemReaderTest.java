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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.Activation;
import uk.co.jackoftradesltd.middle.enums.ElementInfoEnum;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.*;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectKindFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectModifier;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link EgoItemReader}: file text -> {@code EgoItemsLexer}/
 * {@code EgoItemsGrammar} -> {@code EgoItemParseRecord} -> {@code EgoItemAssembler} ->
 * {@link EgoItem}.
 *
 * <p>Unlike the earlier readers, the ego-item assembler resolves its {@code type:} and
 * {@code item:} lines into concrete {@link ObjectKind}s at load time (the port's fail-fast
 * mirror of C's {@code parse_ego_type}/{@code parse_ego_item}, which build the
 * {@code poss_items} list of kind indices). A {@code type:} tval fans out to <em>every</em>
 * loaded kind of that tval; an {@code item:} tval+sval resolves to exactly one. Both therefore
 * require {@code object.txt} to already be loaded, so {@link #seed()} loads the whole dependency
 * chain (pains &lt;- bases &lt;- summons/slays/brands; +object bases &lt;- curses &lt;- shapes
 * &lt;- object kinds) plus activations directly through their readers and injects them into the
 * private static registries by reflection, restoring them afterwards so no global state leaks to
 * other suites.
 *
 * <p>{@link EgoItem} exposes few getters, so assertions read its private fields reflectively via
 * {@link #field}.
 *
 * <p>The second half pins the reader's own contract against {@code ego_parser} in {@code obj-init.c}:
 * a missing file, the list in file order with every field of the 107 shipped egos worked out from the
 * upstream {@code ego_item.txt} by a separate parser (the table at the foot of the class), which
 * repeated directives overwrite ({@code info:}, {@code alloc:}, {@code combat:}, {@code min-combat:},
 * {@code act:}, {@code time:}) and which accumulate, the tval and sval rules of {@code tval_find_idx}
 * and {@code lookup_sval}, and each place the grammar or assembler differs from C. The differences are
 * written up in {@code docs/grammar_issues.md} and {@code docs/Assembler_Issues.md}.
 *
 * <p>Class EgoItemReaderTest coded before 261017, reader-contract tests added and commented in full on
 * 261017.
 *
 * @author Rowan Crowther
 */
class EgoItemReaderTest {

    private static final String REAL_FILE = "lib/gamedata/ego_item.txt";
    private static final String PAIN_FILE = "lib/gamedata/pain.txt";
    private static final String BASE_FILE = "lib/gamedata/monster_base.txt";
    private static final String SUMMON_FILE = "lib/gamedata/summon.txt";
    private static final String SLAY_FILE = "lib/gamedata/slay.txt";
    private static final String BRAND_FILE = "lib/gamedata/brand.txt";
    private static final String OBJECT_BASE_FILE = "lib/gamedata/object_base.txt";
    private static final String CURSE_FILE = "lib/gamedata/curse.txt";
    private static final String SHAPE_FILE = "lib/gamedata/shape.txt";
    private static final String OBJECT_FILE = "lib/gamedata/object.txt";
    private static final String ACTIVATION_FILE = "lib/gamedata/activation.txt";

    private static Object savedPains, savedBases, savedSummons, savedSlays, savedBrands,
            savedObjectBases, savedCurses, savedShapes, savedObjectKinds, savedActivations;

    /**
     * Seeds every registry the ego-item resolution depends on, in dependency order, so that
     * {@code type:}/{@code item:} lines can be resolved against real object kinds and
     * brand/slay/curse/activation lines against real codes.
     */
    @BeforeAll
    static void seed() throws Exception {
        savedPains = setStatic("monsterPains", new PainReader().parse(PAIN_FILE));
        savedBases = setStatic("monsterBases", new MonsterBaseReader().parse(BASE_FILE));
        savedSummons = setStatic("summons", new SummonReader().parse(SUMMON_FILE));
        savedSlays = setStatic("slays", new SlayReader().parse(SLAY_FILE));
        savedBrands = setStatic("brands", new BrandReader().parse(BRAND_FILE));
        savedObjectBases = setStatic("objectBases", new ObjectBaseReader().parse(OBJECT_BASE_FILE));
        savedCurses = setStatic("curses", new CurseReader().parse(CURSE_FILE));
        savedShapes = setStatic("playerShapes", new ShapeReader().parse(SHAPE_FILE));
        savedObjectKinds = setStatic("objectKinds", new ItemObjectReader().parse(OBJECT_FILE));
        savedActivations = setStatic("activations", new ActivationReader().parse(ACTIVATION_FILE));
    }

    /**
     * Restores every registry mutated by {@link #seed()} so the shared static state on
     * the registries do not leak into other test suites.
     */
    @AfterAll
    static void restore() throws Exception {
        setStatic("monsterPains", savedPains);
        setStatic("monsterBases", savedBases);
        setStatic("summons", savedSummons);
        setStatic("slays", savedSlays);
        setStatic("brands", savedBrands);
        setStatic("objectBases", savedObjectBases);
        setStatic("curses", savedCurses);
        setStatic("playerShapes", savedShapes);
        setStatic("objectKinds", savedObjectKinds);
        setStatic("activations", savedActivations);
    }

    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    // ---- fixture + reflection helpers ------------------------------------

    @TempDir
    Path tempDir;

    private ParseResult<EgoItem> load(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return new EgoItemReader().parseWithResults(file.toString());
    }


    /**
     * A single ego record: a name line followed by whatever body lines the test supplies.
     */
    private static String ego(String name, String body) {
        return "name:" + name + "\n" + body;
    }

    /**
     * Loads exactly one ego record and returns it, asserting the parse was clean.
     */
    private EgoItem loadOne(String fileName, String body) throws IOException {
        ParseResult<EgoItem> result = load(fileName, ego("test", body));
        assertEquals(1, result.items().size());
        return result.items().get(0);
    }

    /**
     * Reads a private field off an {@link EgoItem} (which exposes no getters).
     */
    @SuppressWarnings("unchecked")
    private static <T> T field(EgoItem e, String name) throws Exception {
        Field f = EgoItem.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(e);
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAllEgosWithNoErrors() throws IOException {
        ParseResult<EgoItem> result = new EgoItemReader().parseWithResults(REAL_FILE);

        assertEquals(107, result.items().size());
    }

    // ---- type: fan-out and item: resolution ------------------------------

    @Test
    void typeLineExpandsToEveryKindOfThatTval() throws Exception {
        EgoItem e = loadOne("type.txt", "type:sword\n");

        List<ObjectKind> poss = field(e, "possItems");
        int swordKinds = ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).size();
        assertTrue(swordKinds > 1, "fixture assumes several sword kinds exist");
        assertEquals(swordKinds, poss.size());
        assertTrue(poss.stream().allMatch(k -> k.gettValue() == TValue.TV_SWORD));
    }

    @Test
    void multipleTypeLinesAccumulateIntoOneList() throws Exception {
        EgoItem e = loadOne("types.txt", "type:sword\ntype:hafted\n");

        List<ObjectKind> poss = field(e, "possItems");
        int expected = ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).size()
                + ObjectRegistry.lookupObjectKind(TValue.TV_HAFTED).size();
        assertEquals(expected, poss.size());
    }

    @Test
    void itemLineResolvesExactlyOneKindBySval() throws Exception {
        EgoItem e = loadOne("item.txt", "item:light:Lantern\n");

        List<ObjectKind> poss = field(e, "possItems");
        assertEquals(1, poss.size());
        assertEquals("Lantern", poss.get(0).getsValueName());
        assertSame(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Lantern"), poss.get(0));
    }

    @Test
    void typeAndItemLinesMergeIntoTheSameList() throws Exception {
        EgoItem e = loadOne("merge.txt", "type:hafted\nitem:light:Lantern\n");

        List<ObjectKind> poss = field(e, "possItems");
        int haftedKinds = ObjectRegistry.lookupObjectKind(TValue.TV_HAFTED).size();
        assertEquals(haftedKinds + 1, poss.size());
        assertTrue(poss.stream().anyMatch(k -> "Lantern".equals(k.getsValueName())));
    }

    // ---- Stop the load: an unresolvable field ends it, as a parse error does in C -----------

    @Test
    void unknownTypeTvalStopsTheLoadAsInC() {
        // parse_ego_type returns PARSE_ERROR_UNRECOGNISED_TVAL.
        assertStopsTheLoad("bad-type.txt", "type:no such tval\n", "invalid tValue value for type: no such tval");
    }

    @Test
    void unknownItemTvalStopsTheLoadAsInC() {
        // parse_ego_item returns PARSE_ERROR_UNRECOGNISED_TVAL.
        assertStopsTheLoad("bad-item-tval.txt", "item:no such tval:Whatever\n",
                "invalid tValue value for type: no such tval");
    }

    @Test
    void unknownItemSvalStopsTheLoadAsInC() {
        // parse_ego_item returns PARSE_ERROR_UNRECOGNISED_SVAL.
        assertStopsTheLoad("bad-item-sval.txt", "item:light:No Such Lantern\n",
                "no object for the type tValue: light and sValue: No Such Lantern");
    }

    @Test
    void numericItemSvalIsRejected() {
        // C's lookup_sval takes a number as the sval itself. The kinds seeded here come straight from
        // ItemObjectReader, so none has been numbered and the registry's (tval, sval) index is empty:
        // a numeric sval finds nothing and the load stops. (In a running game
        // ObjectDataLoader numbers the kinds first, and the registry reads an all-digit reference as
        // a number, as C does.)
        assertStopsTheLoad("numeric-sval.txt", "item:light:3\n",
                "no object for the type tValue: light and sValue: 3");
    }

    /** A test body that may throw, for {@link #withNumberedKinds}. */
    private interface Body {
        void run() throws Exception;
    }

    /**
     * Runs {@code body} with the object kinds numbered as {@code ObjectDataLoader} numbers them in a
     * running game, so that a numeric sval can find its kind, then puts the registry back. The bases
     * are read afresh too, because numbering a kind moves its base's sval counter on.
     *
     * <p>Function withNumberedKinds coded on 261228, commented in full on 261228.
     */
    private static void withNumberedKinds(Body body) throws Exception {
        Object bases = setStatic("objectBases", new ObjectBaseReader().parse(OBJECT_BASE_FILE));
        Object kinds = setStatic("objectKinds", new ArrayList<ObjectKind>());
        Object index = setStatic("kindsByTvalSval", new HashMap<TValue, Map<Integer, ObjectKind>>());
        try {
            for (ObjectKind kind : new ItemObjectReader().parse(OBJECT_FILE)) {
                ObjectRegistry.addObjectKind(kind);
            }
            body.run();
        } finally {
            setStatic("objectBases", bases);
            setStatic("objectKinds", kinds);
            setStatic("kindsByTvalSval", index);
        }
    }

    /**
     * C's {@code lookup_sval} ({@code obj-util.c}) reads a numeric sval with {@code strtoul} in base
     * 10, so a leading zero does not make it octal: {@code 010} is ten and {@code 08} is eight. In
     * upstream's {@code object.txt} the eighth sword is the Long Sword and the tenth the Bastard
     * Sword, and svals count from 1 in file order.
     *
     * <p>Function aNumericItemSvalIsReadInBaseTenAsInC coded on 261228, commented in full on 261228.
     */
    @Test
    void aNumericItemSvalIsReadInBaseTenAsInC() throws Exception {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("8", "Long Sword");
        expected.put("08", "Long Sword");
        expected.put("10", "Bastard Sword");
        expected.put("010", "Bastard Sword");
        expected.put("0010", "Bastard Sword");
        expected.put("+010", "Bastard Sword");

        withNumberedKinds(() -> {
            for (Map.Entry<String, String> row : expected.entrySet()) {
                List<ObjectKind> poss = field(
                        loadOne("base-ten-sval.txt", "item:sword:" + row.getKey() + "\n"), "possItems");
                assertEquals(1, poss.size(), row.getKey());
                assertEquals(row.getValue(), poss.getFirst().getsValueName(), row.getKey());
            }
        });
    }

    /**
     * {@code lookup_sval} answers -1 for a figure with other text after it, a negative one, and one
     * at or above {@code INT_MAX}, and {@code parse_ego_item} then returns
     * {@code PARSE_ERROR_UNRECOGNISED_SVAL}. The kinds are numbered here, so none of these is refused
     * merely because the index is empty.
     *
     * <p>Function aNumericItemSvalCRefusesStopsTheLoad coded on 261228, commented in full on 261228.
     */
    @Test
    void aNumericItemSvalCRefusesStopsTheLoad() throws Exception {
        withNumberedKinds(() -> {
            for (String sval : List.of("010x", "0x10", "-1", "2147483647", "4294967297")) {
                assertStopsTheLoad("refused-sval.txt", "item:sword:" + sval + "\n",
                        "no object for the type tValue: sword and sValue: " + sval);
            }
        });
    }

    /**
     * C's {@code tval_find_idx} ({@code obj-tval.c}) reads a number as the tval itself when it is
     * below {@code TV_MAX}. The order of {@code list-tvals.h} puts {@code TV_SWORD} at 9 and
     * {@code TV_LIGHT} at 19, so {@code type:9} is {@code type:sword} and {@code item:19:Lantern}
     * is {@code item:light:Lantern}.
     */
    @Test
    void aNumericTvalNamesTheSameKindsAsItsNameAsInC() throws Exception {
        List<ObjectKind> byName = field(loadOne("tval-name.txt", "type:sword\n"), "possItems");
        List<ObjectKind> byNumber = field(loadOne("tval-number.txt", "type:9\n"), "possItems");
        assertFalse(byName.isEmpty());
        assertEquals(byName, byNumber);

        List<ObjectKind> lantern = field(loadOne("tval-number-item.txt", "item:19:Lantern\n"), "possItems");
        assertEquals(1, lantern.size());
        assertSame(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Lantern"), lantern.get(0));
    }

    /**
     * {@code tval_find_idx} answers -1 for a number at or above {@code TV_MAX}, and
     * {@code parse_ego_type} and {@code parse_ego_item} then return
     * {@code PARSE_ERROR_UNRECOGNISED_TVAL}.
     */
    @Test
    void aNumericTvalPastTheLastTvalStopsTheLoadAsInC() {
        assertStopsTheLoad("tval-too-big.txt", "type:100\n", "invalid tValue value for type: 100");
        assertStopsTheLoad("tval-too-big-item.txt", "item:100:Lantern\n", "invalid tValue value for type: 100");
    }

    /**
     * {@code findact} compares names with {@code streq}, so a real activation written in lower case
     * is no match and the ego is left with a {@code NULL} activation, with no error.
     */
    @Test
    void anActivationNameIsMatchedExactlyAsInC() throws Exception {
        assertNotNull(ObjectRegistry.lookupActivation(ACT_A), "fixture assumes the activation exists");
        EgoItem e = loadOne("act-case.txt", "type:sword\nact:" + ACT_A.toLowerCase() + "\n");

        assertNull(field(e, "activation"));
    }

    /**
     * {@code find_value_arg} ({@code datafile.c}) hands {@code strtol} the text after the bracket,
     * and {@code strtol} reads nothing from {@code ]}, leaves its end pointer on the {@code ]} and
     * so passes the test {@code *tc != ']'} with a value of 0. {@code RES_FIRE[]} is therefore
     * resistance level 0 and {@code STEALTH[]} in {@code min-values:} is a floor of 0, in first
     * place or any later one.
     */
    @Test
    void anEmptyBracketInAResistanceOrMinValueIsZeroAsInC() throws Exception {
        Map<ElementEnum, ElementInfo> first = field(
                loadOne("empty-res-first.txt", "type:sword\nvalues:RES_FIRE[] | RES_COLD[1]\n"), "elInfo");
        assertEquals(0, first.get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(1, first.get(ElementEnum.ELEM_COLD).getResLevel());

        Map<ElementEnum, ElementInfo> later = field(
                loadOne("empty-res-later.txt", "type:sword\nvalues:RES_FIRE[1] | RES_COLD[]\n"), "elInfo");
        assertEquals(1, later.get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(0, later.get(ElementEnum.ELEM_COLD).getResLevel());

        Map<ObjectModifier, Integer> minFirst = field(
                loadOne("empty-min-first.txt", "type:sword\nmin-values:STEALTH[] | LIGHT[2]\n"), "minModifiers");
        assertEquals(0, minFirst.get(ObjectModifier.OM_STEALTH));
        assertEquals(2, minFirst.get(ObjectModifier.OM_LIGHT));

        Map<ObjectModifier, Integer> minLater = field(
                loadOne("empty-min-later.txt", "type:sword\nmin-values:STEALTH[1] | LIGHT[]\n"), "minModifiers");
        assertEquals(1, minLater.get(ObjectModifier.OM_STEALTH));
        assertEquals(0, minLater.get(ObjectModifier.OM_LIGHT));
    }

    /**
     * An empty bracket on a modifier of {@code values:} is a dice string with nothing in it.
     * {@code grab_rand_value} copies it out of the brackets, then {@code dice_parse_string}
     * ({@code z-dice.c}) takes the end-of-string input from its start state, which is an illegal
     * transition and returns false, so the result is {@code PARSE_ERROR_NOT_RANDOM} and the load
     * stops. (The integer forms above are read by {@code grab_index_and_int}, which does accept
     * {@code []}.)
     */
    @Test
    void anEmptyBracketOnAModifierDiceStopsTheLoadAsInC() {
        assertStopsTheLoad("empty-dice.txt", "type:sword\nvalues:STEALTH[]\n",
                "illegal property value for property: STEALTH []");
        assertStopsTheLoad("empty-dice-later.txt", "type:sword\nvalues:LIGHT[2] | STEALTH[]\n",
                "illegal property value for property: STEALTH []");
    }

    /**
     * A bracket with no name in front of it, or one never closed, has no {@code strchr} match for
     * the opening bracket or the closing one in {@code find_value_arg}, so C refuses the entry. Here
     * the grammar refuses them as syntax errors.
     */
    @Test
    void aStrayOrUnclosedBracketIsRefusedAsInC() throws IOException {
        assertHardError("stray-bracket.txt", "type:sword\nvalues:STEALTH[1] | ]\n");
        assertHardError("open-bracket.txt", "type:sword\nvalues:STEALTH[1] | LIGHT[\n");
        assertHardError("stray-bracket-min.txt", "type:sword\nmin-values:STEALTH[1] | ]\n");
    }

    // ---- flags: OF / KF / element split, digits, and the space regression -

    @Test
    void flagsSplitAcrossObjectKindAndElementFlags() throws Exception {
        EgoItem e = loadOne("flags.txt",
                "type:sword\nflags:FREE_ACT | DIG_1 | RAND_POWER | IGNORE_FIRE\n");

        Flag<ObjectFlag> of = field(e, "flags");
        Flag<ObjectKindFlag> kf = field(e, "kindFlags");
        Map<ElementEnum, ElementInfo> elInfo = field(e, "elInfo");

        assertTrue(of.has(ObjectFlag.OF_FREE_ACT));
        assertTrue(of.has(ObjectFlag.OF_DIG_1), "digit-bearing OF flag");
        assertTrue(kf.has(ObjectKindFlag.KF_RAND_POWER));
        assertTrue(elInfo.get(ElementEnum.ELEM_FIRE).getFlags().has(ElementInfoEnum.EL_INFO_IGNORE));
    }

    @Test
    void flagWithSpaceAfterColonStillResolves() throws Exception {
        // Regression: "flags: RAND_RES_POWER" (space after the colon, as on the of *Slay Demon*
        // record) was captured with a leading space by the FLAG lexer rule and failed KF lookup;
        // the .trim() in the flags/flagsOff grammar actions strips it.
        EgoItem e = loadOne("flag-space.txt", "type:sword\nflags: RAND_RES_POWER\n");

        Flag<ObjectKindFlag> kf = field(e, "kindFlags");
        assertTrue(kf.has(ObjectKindFlag.KF_RAND_RES_POWER));
    }

    @Test
    void unknownFlagStopsTheLoadAsInC() {
        // None of grab_flag (object), grab_flag (kind) and grab_element_flag knows it, so
        // parse_ego_flags returns PARSE_ERROR_INVALID_FLAG.
        assertStopsTheLoad("bad-flag.txt", "type:sword\nflags:NOTAFLAG\n", "unknown flag", "NOTAFLAG");
    }

    @Test
    void flagsOffAreParsedAsObjectFlags() throws Exception {
        EgoItem e = loadOne("flags-off.txt", "type:sword\nflags-off:SEE_INVIS\n");

        Flag<ObjectFlag> off = field(e, "flagsOff");
        assertTrue(off.has(ObjectFlag.OF_SEE_INVIS));
    }

    @Test
    void unknownFlagOffStopsTheLoadAsInC() {
        // parse_ego_flags_off returns PARSE_ERROR_INVALID_FLAG on the first token grab_flag refuses.
        assertStopsTheLoad("bad-flag-off.txt", "type:sword\nflags-off:NOTAFLAG\n",
                "unknown object flag", "NOTAFLAG");
    }

    // ---- values: dice-vs-RES_-int split, and min-values ints -------------

    @Test
    void valuesSplitDiceModifiersFromIntegerResistances() throws Exception {
        EgoItem e = loadOne("values.txt",
                "type:sword\nvalues:STEALTH[d2] | LIGHT[-4] | RES_FIRE[1]\n");

        Map<ObjectModifier, Random> mods = field(e, "modifiers");
        Map<ElementEnum, ElementInfo> elInfo = field(e, "elInfo");

        assertNotNull(mods.get(ObjectModifier.OM_STEALTH), "obj-mod parsed as dice");
        assertNotNull(mods.get(ObjectModifier.OM_LIGHT), "negative dice value parsed");
        assertFalse(mods.containsKey(ObjectModifier.OM_STR), "unrelated modifier absent");
        assertEquals(1, elInfo.get(ElementEnum.ELEM_FIRE).getResLevel(), "RES_ value stored as int");
    }

    @Test
    void minValuesStoredAsPlainInts() throws Exception {
        EgoItem e = loadOne("min-values.txt",
                "type:sword\nmin-values:STEALTH[2] | BLOWS[0]\n");

        Map<ObjectModifier, Integer> min = field(e, "minModifiers");
        assertEquals(2, min.get(ObjectModifier.OM_STEALTH));
        assertEquals(0, min.get(ObjectModifier.OM_BLOWS));
    }

    @Test
    void unknownModifierStopsTheLoadAsInC() {
        // Neither grab_rand_value nor grab_index_and_int knows the name: PARSE_ERROR_INVALID_VALUE.
        assertStopsTheLoad("bad-mod.txt", "type:sword\nvalues:NOTAMOD[1]\n",
                "illegal modifier name: NOTAMOD");
    }

    // ---- combat / min-combat ---------------------------------------------

    @Test
    void combatRandomFormsAreParsed() throws Exception {
        EgoItem e = loadOne("combat.txt", "type:sword\ncombat:-2:1d6M4:d4\n");

        assertNotNull(field(e, "toHit"), "negative combat form");
        assertNotNull(field(e, "toDam"), "base+dice+bonus form");
        assertNotNull(field(e, "toAC"), "bare-dice form");
    }

    @Test
    void minCombat255SentinelIsPreserved() throws Exception {
        // 255 means "no minimum"; the assembler stores it verbatim for the roll engine to honour.
        EgoItem e = loadOne("min-combat.txt", "type:sword\nmin-combat:255:0:255\n");

        assertEquals(255, (int) field(e, "minToHit"));
        assertEquals(0, (int) field(e, "minToDam"));
        assertEquals(255, (int) field(e, "minToAC"));
    }

    /**
     * C's {@code parse_ego_name} starts all three minimums at {@code NO_MINIMUM} (255), so an ego with
     * no {@code min-combat:} line has no minimum rather than a minimum of 0.
     */
    @Test
    void absentMinCombatDefaultsToNoMinimum() throws Exception {
        EgoItem e = loadOne("no-min-combat.txt", "type:sword\n");

        assertEquals(255, (int) field(e, "minToHit"));
        assertEquals(255, (int) field(e, "minToDam"));
        assertEquals(255, (int) field(e, "minToAC"));
    }

    /**
     * "of Accuracy" in the real {@code ego_item.txt} reads {@code min-combat:15:255:0}: a floor of 15
     * to-hit, no floor on damage, and a floor of 0 to-AC (which 255 exists to keep distinct).
     */
    @Test
    void realAccuracyEgoKeepsItsMinimums() throws Exception {
        ParseResult<EgoItem> result = new EgoItemReader().parseWithResults(REAL_FILE);

        EgoItem accuracy = result.items().get(33);
        assertEquals("of Accuracy", field(accuracy, "name"));
        assertEquals(15, (int) field(accuracy, "minToHit"));
        assertEquals(255, (int) field(accuracy, "minToDam"));
        assertEquals(0, (int) field(accuracy, "minToAC"));
    }

    /**
     * C's {@code finish_parse_ego} sets {@code eidx} to the record's place in the file, from 0. The
     * first, third and last records of the real file are "of Shadows", "(Everburning)" and "of Speed".
     */
    @Test
    void egoIndexIsFileOrderFromZero() throws Exception {
        ParseResult<EgoItem> result = new EgoItemReader().parseWithResults(REAL_FILE);

        for (int i = 0; i < result.items().size(); i++) {
            assertEquals(i, (int) field(result.items().get(i), "egoIndex"), "record " + i);
        }
        assertEquals("of Shadows", field(result.items().get(0), "name"));
        assertEquals("(Everburning)", field(result.items().get(2), "name"));
        assertEquals("of Speed", field(result.items().get(106), "name"));
    }

    // ---- brand / slay / curse --------------------------------------------

    /**
     * C's {@code parse_ego_curse} adds a curse "only if it has power": a power of 0 or less is
     * skipped, with no error, and the record loads without that curse.
     */
    @Test
    void curseWithNoPowerIsSkippedNotRejected() throws Exception {
        ParseResult<EgoItem> zero = load("curse-zero.txt",
                ego("test", "type:sword\ncurse:vulnerability:0\n"));
        ParseResult<EgoItem> negative = load("curse-negative.txt",
                ego("test", "type:sword\ncurse:vulnerability:-3\n"));

        for (ParseResult<EgoItem> result : List.of(zero, negative)) {
            assertEquals(1, result.items().size());
            Map<?, ?> curses = field(result.items().get(0), "curses");
            assertTrue(curses.isEmpty());
        }
    }

    @Test
    void brandAndSlayAndCurseResolveAgainstTheirRegistries() throws Exception {
        EgoItem e = loadOne("bsc.txt",
                "type:sword\nbrand:ACID_3\nslay:EVIL_2\ncurse:vulnerability:10\n");

        Set<?> brands = field(e, "brands");
        Set<?> slays = field(e, "slays");
        Map<?, CurseData> curses = field(e, "curses");
        assertEquals(1, brands.size());
        assertEquals(1, slays.size());
        assertEquals(1, curses.size());
        assertEquals(10, curses.values().iterator().next().getPower());
    }

    @Test
    void unknownBrandStopsTheLoadAsInC() {
        // parse_ego_brand returns PARSE_ERROR_UNRECOGNISED_BRAND.
        assertStopsTheLoad("bad-brand.txt", "type:sword\nbrand:NOTABRAND\n", "unknown brand name: NOTABRAND");
    }

    @Test
    void unknownSlayStopsTheLoadAsInC() {
        // parse_ego_slay returns PARSE_ERROR_UNRECOGNISED_SLAY.
        assertStopsTheLoad("bad-slay.txt", "type:sword\nslay:NOTASLAY\n", "unknown slay name: NOTASLAY");
    }

    @Test
    void unknownCurseStopsTheLoadAsInC() {
        // parse_ego_curse returns PARSE_ERROR_UNRECOGNISED_CURSE.
        assertStopsTheLoad("bad-curse.txt", "type:sword\ncurse:no such curse:10\n",
                "unknown curse: no such curse");
    }

    @Test
    void anUnknownCurseWithNoPowerStillStopsTheLoadAsInC() {
        // parse_ego_curse looks the name up before it tests the power, so power 0 does not excuse it.
        assertStopsTheLoad("bad-curse-zero.txt", "type:sword\ncurse:no such curse:0\n",
                "unknown curse: no such curse");
    }

    // ---- desc + latent act: (unused in real data, kept for futureproofing) -

    @Test
    void descriptionLinesAreConcatenated() throws Exception {
        EgoItem e = loadOne("desc.txt", "type:sword\ndesc:First part \ndesc:second part.\n");

        assertEquals("First part second part.", field(e, "text"));
    }

    /**
     * C's {@code parse_ego_act} stores {@code findact(name)} and returns no error, so an unknown name
     * leaves the ego loaded with a {@code NULL} activation.
     */
    @Test
    void anUnknownActivationLeavesTheEgoWithNoneAsInC() throws Exception {
        EgoItem e = loadOne("bad-act.txt", "type:sword\nact:NO_SUCH_ACT\n");

        assertNull(field(e, "activation"));
    }

    @Test
    void anEgoWithNoActLineHasNoActivation() throws Exception {
        EgoItem e = loadOne("no-act.txt", "type:sword\n");

        assertNull(field(e, "activation"));
    }

    /**
     * {@code parse_ego_name} zeroes the record, so an ego with no {@code desc:} line has a
     * {@code NULL} {@code text}, and {@code docs/Issue_Approach_Order.md} settles absent text as
     * {@code null}. The count of egos without one is taken from the file, not from the loader.
     */
    @Test
    void anEgoWithNoDescHasNullText() throws Exception {
        assertNull(field(loadOne("no-desc.txt", "type:sword\n"), "text"));
    }

    @Test
    void everyShippedEgoWithoutADescLineHasNullText() throws Exception {
        List<Boolean> hasDesc = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(REAL_FILE))) {
            if (line.startsWith("name:")) hasDesc.add(false);
            else if (line.startsWith("desc:")) hasDesc.set(hasDesc.size() - 1, true);
        }

        List<EgoItem> items = new EgoItemReader().parseWithResults(REAL_FILE).items();
        assertEquals(hasDesc.size(), items.size());
        for (int i = 0; i < items.size(); i++) {
            String text = field(items.get(i), "text");
            assertEquals(hasDesc.get(i), text != null, "record " + i);
        }
    }

    // ---- hard (fail-closed) errors ------------------------

    @Test
    void recordNotOpeningWithNameIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("no-name.txt", "type:sword\n"));

    }

    // ---- Reader contract, worked out from the upstream ego_item.txt and obj-init.c ----

    private static final String ACT_A = "CURE_POISON";
    private static final String ACT_B = "CURE_BLINDNESS";

    private static String dice(Random r) {
        return r.getBase() + "+" + r.getDice() + "d" + r.getSides() + "M" + r.getMBonus();
    }

    private static <E extends Enum<E>> String names(Iterable<E> flags, String prefix) {
        List<String> out = new ArrayList<>();
        for (E f : flags) out.add(f.name().substring(prefix.length()));
        Collections.sort(out);
        return String.join(",", out);
    }

    /**
     * Renders an ego as one row of {@link #EXPECTED_TABLE}: name, cost, rating, alloc
     * (common,min,max), min-combat, the three combat dice, the number of eligible kinds, the object
     * flags, flags-off, kind flags, ignored elements, hated elements, resistance levels, modifiers,
     * minimum modifiers, slay codes, brand codes, curse powers, activation, time and the description
     * (length and a character sum). An omitted {@code combat:} die shows as zero, as C holds it, and
     * an omitted {@code time:} as {@code -}.
     */
    private static String render(EgoItem e) throws Exception {
        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        List<String> ign = new ArrayList<>();
        List<String> hate = new ArrayList<>();
        List<String> res = new ArrayList<>();
        for (Map.Entry<ElementEnum, ElementInfo> en : el.entrySet()) {
            String n = en.getKey().name().substring("ELEM_".length());
            if (en.getValue().has(ElementInfoEnum.EL_INFO_IGNORE)) ign.add(n);
            if (en.getValue().has(ElementInfoEnum.EL_INFO_HATES)) hate.add(n);
            if (en.getValue().getResLevel() != 0) res.add(n + "=" + en.getValue().getResLevel());
        }
        Collections.sort(ign);
        Collections.sort(hate);
        Collections.sort(res);

        Map<ObjectModifier, Random> mods = field(e, "modifiers");
        List<String> modList = new ArrayList<>();
        mods.forEach((k, v) -> modList.add(k.name().substring("OM_".length()) + "=" + dice(v)));
        Collections.sort(modList);

        Map<ObjectModifier, Integer> mins = field(e, "minModifiers");
        List<String> minList = new ArrayList<>();
        mins.forEach((k, v) -> minList.add(k.name().substring("OM_".length()) + "=" + v));
        Collections.sort(minList);

        Set<Slay> slays = field(e, "slays");
        List<String> slayList = new ArrayList<>(slays.stream().map(Slay::getCode).toList());
        Collections.sort(slayList);
        Set<Brand> brands = field(e, "brands");
        List<String> brandList = new ArrayList<>(brands.stream().map(Brand::getCode).toList());
        Collections.sort(brandList);
        Map<Curse, CurseData> curses = field(e, "curses");
        List<String> curseList = new ArrayList<>();
        curses.forEach((k, v) -> curseList.add(k.getName() + "=" + v.getPower()));
        Collections.sort(curseList);

        Random toHit = field(e, "toHit");
        Random toDam = field(e, "toDam");
        Random toAC = field(e, "toAC");
        String combat = Stream.of(toHit, toDam, toAC)
                .map(r -> r == null ? "0+0d0M0" : dice(r)).collect(Collectors.joining(";"));
        Random time = field(e, "time");
        Activation act = field(e, "activation");
        List<ObjectKind> poss = field(e, "possItems");
        String text = field(e, "text");
        if (text == null) text = "";
        int sum = 0;
        for (char c : text.toCharArray()) sum += c;

        Flag<ObjectFlag> of = field(e, "flags");
        Flag<ObjectFlag> off = field(e, "flagsOff");
        Flag<ObjectKindFlag> kf = field(e, "kindFlags");
        return String.join("|",
                (String) field(e, "name"),
                String.valueOf((int) field(e, "cost")),
                String.valueOf((int) field(e, "rating")),
                field(e, "allocProb") + "," + field(e, "allocMin") + "," + field(e, "allocMax"),
                field(e, "minToHit") + "," + field(e, "minToDam") + "," + field(e, "minToAC"),
                combat,
                String.valueOf(poss.size()),
                names(of, "OF_"), names(off, "OF_"), names(kf, "KF_"),
                String.join(",", ign), String.join(",", hate), String.join(",", res),
                String.join(",", modList), String.join(",", minList),
                String.join(",", slayList), String.join(",", brandList), String.join(",", curseList),
                act == null ? "" : act.getName(),
                time == null ? "-" : dice(time),
                text.length() + ":" + (sum % 65521));
    }

    private void assertHardError(String fileName, String body) throws IOException {
        assertThrows(ParseCancellationException.class, () -> load(fileName, ego("test", body)));
    }

    /**
     * A bad field ends the load, as every parse error does in C ({@code print_error} in
     * {@code datafile.c}): the assembler throws a {@link DataFileParseException} whose message
     * gives the line of the failing directive, as C reports {@code p->lineno}, and the file, and
     * nothing is returned. This form does not pin which line; {@link #assertStopsTheLoadAtLine}
     * does, and {@link #theMessageNamesTheLineOfTheFailingDirective} pins it once for the whole
     * class.
     *
     * <p>Function assertStopsTheLoad coded on 261215, commented in full on 261217 (the line
     * check changed from the record's {@code name:} line to any line, and one message became
     * several, 261217).
     */
    private void assertStopsTheLoad(String fileName, String body, String... messages) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load(fileName, ego("test", body)));
        for (String message : messages) {
            assertTrue(thrown.getMessage().contains(message), thrown::getMessage);
        }
        assertTrue(thrown.getMessage().matches("(?s).* at line: \\d+ of file: .*"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains(fileName), thrown::getMessage);
    }

    /**
     * As {@link #assertStopsTheLoad} and also requires the message to give {@code line} as the
     * line of the failing directive, counting the {@code name:} line that {@link #ego} writes
     * first as line 1.
     *
     * <p>Function assertStopsTheLoadAtLine coded on 261217, commented in full on 261217.
     */
    private void assertStopsTheLoadAtLine(String fileName, String body, String message, int line) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load(fileName, ego("test", body)));
        assertTrue(thrown.getMessage().contains(message), thrown::getMessage);
        assertTrue(thrown.getMessage().contains(" at line: " + line + " of file: "), thrown::getMessage);
        assertTrue(thrown.getMessage().contains(fileName), thrown::getMessage);
    }

    /**
     * C reports a parse error at the line of the directive that failed ({@code p->lineno} in
     * {@code print_error}), not at the {@code name:} line of its record. A bad {@code flags:} on
     * line 3, after the {@code name:} on line 1 and a good {@code type:} on line 2, is reported at
     * line 3, and so is an unknown curse name.
     *
     * <p>Function theMessageNamesTheLineOfTheFailingDirective coded on 261217, commented in full
     * on 261217.
     */
    @Test
    void theMessageNamesTheLineOfTheFailingDirective() {
        assertStopsTheLoadAtLine("line-flags.txt", "type:sword\nflags:NOTAFLAG\n", "NOTAFLAG", 3);
        assertStopsTheLoadAtLine("line-curse.txt", "type:sword\ncurse:no such curse:5\n", "unknown curse", 3);
        assertStopsTheLoadAtLine("line-first.txt", "flags:NOTAFLAG\n", "NOTAFLAG", 2);
    }

    @Test
    void missingFileIsAnIOExceptionWhereCQuits() {
        // parse_file_quit_not_found calls quit() on a file that cannot be opened; here it surfaces
        // as an exception for the caller to treat as fatal.
        String missing = tempDir.resolve("absent.txt").toString();
        assertThrows(IOException.class, () -> new EgoItemReader().parseWithResults(missing));
        assertThrows(IOException.class, () -> new EgoItemReader().parse(missing));
    }

    @Test
    void parseReturnsTheSameEgosAsParseWithResultsInFileOrder() throws Exception {
        EgoItemReader reader = new EgoItemReader();
        List<EgoItem> viaParse = reader.parse(REAL_FILE);
        List<EgoItem> viaResults = reader.parseWithResults(REAL_FILE).items();

        assertEquals(107, viaParse.size());
        assertEquals(viaResults.size(), viaParse.size());
        for (int i = 0; i < viaParse.size(); i++) {
            assertEquals(render(viaResults.get(i)), render(viaParse.get(i)), "record " + i);
        }
    }

    @Test
    void bothEntryPointsThrowOnASyntaxError() throws IOException {
        Path file = tempDir.resolve("bad-directive.txt");
        Files.writeString(file, "bogus:1\n");

        assertThrows(ParseCancellationException.class, () -> new EgoItemReader().parse(file.toString()));
        assertThrows(ParseCancellationException.class, () -> new EgoItemReader().parseWithResults(file.toString()));
    }

    /**
     * Every ego of the shipped file, in file order, against a table worked out from the upstream
     * {@code ego_item.txt} with a separate parser following {@code parse_ego_*} in {@code obj-init.c}:
     * the token rules of {@code grab_flag}, {@code grab_element_flag}, {@code grab_rand_value},
     * {@code grab_index_and_int} and {@code grab_int_value}, {@code parse_random} in {@code parser.c}
     * for the dice, and the kind counts taken from {@code object.txt} by tval (what the {@code type:}
     * handler's loop over {@code k_info} finds) plus one for each {@code item:} line.
     */
    @Test
    void shippedFileMatchesTableWorkedOutFromTheUpstreamFile() throws Exception {
        ParseResult<EgoItem> result = new EgoItemReader().parseWithResults(REAL_FILE);
        String[] expected = EXPECTED_TABLE.strip().split("\n");

        assertEquals(expected.length, result.items().size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], render(result.items().get(i)), "record " + i);
        }
    }

    // ---- List order and numbering ----------------------------------------

    /**
     * C numbers by place in the file, and a parse error there ends the whole load, so no gap can
     * appear. Here a bad record in the middle does the same: the load stops at it, names the line
     * of the directive that failed, as C does, and the records before and after it come back from
     * nowhere.
     */
    @Test
    void aBadRecordInTheMiddleStopsTheWholeLoadAndNamesItsLine() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("skip-index.txt", ego("first", "type:sword\n")
                                + ego("second", "type:sword\nflags:NOTAFLAG\n")
                                + ego("third", "type:sword\n")));

        // "first" is lines 1-2, "second" opens on line 3, and its bad flags: line is line 5.
        assertTrue(thrown.getMessage().contains(" at line: 5 of file: "), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("skip-index.txt"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains("NOTAFLAG"), thrown::getMessage);
    }

    @Test
    void twoRecordsWithTheSameNameBothLoad() throws Exception {
        // parse_ego_name allocates a new record each time and checks nothing against the others.
        ParseResult<EgoItem> result = load("dupe-names.txt", ego("same", "info:100:1\n") + ego("same", "info:200:2\n"));

        assertEquals(2, result.items().size());
        assertEquals(100, (int) field(result.items().get(0), "cost"));
        assertEquals(200, (int) field(result.items().get(1), "cost"));
    }

    // ---- Directive order and repetition ----------------------------------

    @Test
    void directivesMayComeInAnyOrder() throws Exception {
        String[] lines = ("info:100:5\nalloc:10:1 to 2\ncombat:1:2:3\nmin-combat:4:5:6\ntype:sword\n"
                + "item:light:Lantern\nflags:SEE_INVIS\nflags-off:FREE_ACT\nvalues:STEALTH[2]\n"
                + "min-values:STEALTH[1]\nslay:EVIL_2\nbrand:ACID_3\ncurse:vulnerability:10\n"
                + "desc:text\n").split("\n");
        List<String> reversed = new ArrayList<>(List.of(lines));
        Collections.reverse(reversed);

        EgoItem forward = loadOne("order-forward.txt", String.join("\n", lines) + "\n");
        EgoItem backward = loadOne("order-backward.txt", String.join("\n", reversed) + "\n");

        assertEquals(render(forward), render(backward));
    }

    /**
     * {@code info:}, {@code alloc:}, {@code combat:}, {@code min-combat:}, {@code act:} and
     * {@code time:} each overwrite what an earlier line of the record set.
     */
    @Test
    void repeatedScalarDirectivesKeepTheLastLine() throws Exception {
        EgoItem e = loadOne("overwrite.txt",
                "info:100:5\ninfo:200:6\nalloc:10:1 to 2\nalloc:30:3 to 4\n"
                        + "combat:1:1:1\ncombat:2:3:4\nmin-combat:1:1:1\nmin-combat:7:8:9\n"
                        + "act:" + ACT_A + "\nact:" + ACT_B + "\ntime:1\ntime:2\n");

        assertEquals(200, (int) field(e, "cost"));
        assertEquals(6, (int) field(e, "rating"));
        assertEquals(30, (int) field(e, "allocProb"));
        assertEquals(3, (int) field(e, "allocMin"));
        assertEquals(4, (int) field(e, "allocMax"));
        assertEquals(2, ((Random) field(e, "toHit")).getBase());
        assertEquals(3, ((Random) field(e, "toDam")).getBase());
        assertEquals(4, ((Random) field(e, "toAC")).getBase());
        assertEquals(7, (int) field(e, "minToHit"));
        assertEquals(8, (int) field(e, "minToDam"));
        assertEquals(9, (int) field(e, "minToAC"));
        assertEquals(ACT_B, ((Activation) field(e, "activation")).getName());
        assertEquals(2, ((Random) field(e, "time")).getBase());
    }

    /**
     * {@code type:}, {@code item:}, {@code flags:}, {@code flags-off:}, {@code values:},
     * {@code min-values:}, {@code slay:}, {@code brand:}, {@code curse:} and {@code desc:} add to
     * what earlier lines set, and the description lines are joined with no separator.
     */
    @Test
    void repeatedAccumulatingDirectivesAddUp() throws Exception {
        EgoItem e = loadOne("accumulate.txt",
                "type:sword\ntype:hafted\nitem:light:Lantern\nitem:light:Wooden Torch\n"
                        + "flags:SEE_INVIS\nflags:FREE_ACT\nflags-off:FEATHER\nflags-off:TELEPATHY\n"
                        + "values:STEALTH[1]\nvalues:LIGHT[2]\nmin-values:STEALTH[1]\nmin-values:LIGHT[2]\n"
                        + "slay:EVIL_2\nslay:ORC_3\nbrand:ACID_3\nbrand:FIRE_3\n"
                        + "curse:vulnerability:10\ncurse:teleportation:20\n"
                        + "desc:one \ndesc:two \ndesc:three\n");

        List<ObjectKind> poss = field(e, "possItems");
        assertEquals(ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).size()
                + ObjectRegistry.lookupObjectKind(TValue.TV_HAFTED).size() + 2, poss.size());
        Flag<ObjectFlag> of = field(e, "flags");
        Flag<ObjectFlag> off = field(e, "flagsOff");
        assertEquals("FREE_ACT,SEE_INVIS", names(of, "OF_"));
        assertEquals("FEATHER,TELEPATHY", names(off, "OF_"));
        assertEquals(2, ((Map<?, ?>) field(e, "modifiers")).size());
        assertEquals(2, ((Map<?, ?>) field(e, "minModifiers")).size());
        assertEquals(2, ((Set<?>) field(e, "slays")).size());
        assertEquals(2, ((Set<?>) field(e, "brands")).size());
        assertEquals(2, ((Map<?, ?>) field(e, "curses")).size());
        assertEquals("one two three", field(e, "text"));
    }

    @Test
    void commentsAndBlankLinesBetweenDirectivesAreIgnored() throws Exception {
        // parser_parse skips a line that is empty after leading whitespace, or starts with '#'.
        EgoItem e = loadOne("comments.txt",
                "# a comment\n\ntype:sword\n   \n# another\ninfo:100:5\n");

        assertEquals(100, (int) field(e, "cost"));
    }

    @Test
    void windowsLineEndingsLoad() throws Exception {
        ParseResult<EgoItem> result = load("crlf.txt",
                "name:test\r\ntype:sword\r\ninfo:100:5\r\nflags:SEE_INVIS\r\n");

        assertEquals(1, result.items().size());
        assertEquals(100, (int) field(result.items().get(0), "cost"));
    }

    // ---- info:, alloc: and the combat figures ------------------------------

    @Test
    void infoAndAllocFigures() throws Exception {
        EgoItem e = loadOne("info-alloc.txt", "info:-500:12\nalloc:40:10 to 100\n");

        assertEquals(-500, (int) field(e, "cost"));
        assertEquals(12, (int) field(e, "rating"));
        assertEquals(40, (int) field(e, "allocProb"));
        assertEquals(10, (int) field(e, "allocMin"));
        assertEquals(100, (int) field(e, "allocMax"));
    }

    @Test
    void anEgoWithNoInfoOrAllocHoldsZeros() throws Exception {
        EgoItem e = loadOne("no-info-alloc.txt", "type:sword\n");

        assertEquals(0, (int) field(e, "cost"));
        assertEquals(0, (int) field(e, "rating"));
        assertEquals(0, (int) field(e, "allocProb"));
        assertEquals(0, (int) field(e, "allocMin"));
        assertEquals(0, (int) field(e, "allocMax"));
    }

    @Test
    void allocBoundsOfZeroAnd255AreAccepted() throws Exception {
        EgoItem e = loadOne("alloc-bounds.txt", "alloc:10:0 to 255\n");

        assertEquals(0, (int) field(e, "allocMin"));
        assertEquals(255, (int) field(e, "allocMax"));
    }

    @Test
    void allocMinimumAboveMaximumIsNotAnError() throws Exception {
        // parse_ego_alloc checks each figure against 0..255 and nothing else.
        EgoItem e = loadOne("alloc-inverted.txt", "alloc:10:50 to 20\n");

        assertEquals(50, (int) field(e, "allocMin"));
        assertEquals(20, (int) field(e, "allocMax"));
    }

    @Test
    void combatAcceptsNegatedDiceAndTheMBonusForms() throws Exception {
        // parse_random: a leading '-' negates the whole die, which is folded into the base.
        EgoItem e = loadOne("combat-forms.txt", "combat:-26+d25:1+M3:d4\n");

        Random toHit = field(e, "toHit");
        assertEquals(-52, toHit.getBase());
        assertEquals(1, toHit.getDice());
        assertEquals(25, toHit.getSides());
        Random toDam = field(e, "toDam");
        assertEquals(1, toDam.getBase());
        assertEquals(3, toDam.getMBonus());
        Random toAC = field(e, "toAC");
        assertEquals(0, toAC.getBase());
        assertEquals(1, toAC.getDice());
        assertEquals(4, toAC.getSides());
    }

    @Test
    void timeLineSetsTheRechargeDiceAndActivationNamesTheActivation() throws Exception {
        EgoItem e = loadOne("act-time.txt", "act:" + ACT_A + "\ntime:5+d10\n");

        Random time = field(e, "time");
        assertEquals(5, time.getBase());
        assertEquals(1, time.getDice());
        assertEquals(10, time.getSides());
        assertSame(ObjectRegistry.lookupActivation(ACT_A), field(e, "activation"));
    }

    // ---- type: and item: ----------------------------------------------------

    @Test
    void tvalAndSvalAreMatchedWithoutRegardToCase() throws Exception {
        // tval_find_idx and lookup_sval compare with my_stricmp.
        EgoItem e = loadOne("case.txt", "type:SWORD\nitem:LIGHT:lantern\n");

        List<ObjectKind> poss = field(e, "possItems");
        assertEquals(ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).size() + 1, poss.size());
    }

    @Test
    void aTvalMayBeWrittenWithTheBritishSpellingOfArmour() throws Exception {
        // de_armour turns "armour" into "armor" before the lookup.
        EgoItem e = loadOne("armour.txt", "type:soft armour\n");

        List<ObjectKind> poss = field(e, "possItems");
        assertEquals(ObjectRegistry.lookupObjectKind(TValue.TV_SOFT_ARMOR).size(), poss.size());
        assertFalse(poss.isEmpty());
    }

    @Test
    void aTrailingSpaceAfterATvalIsNotIgnoredAsInC() {
        // The sym token keeps the space, so my_stricmp("sword ", "sword") fails in C as well.
        assertStopsTheLoad("tval-space.txt", "type:sword \n", "invalid tValue value for type: sword ");
    }

    @Test
    void aTvalWithNoKindsInObjectTxtIsRejected() {
        // The books are created by class.txt, so no kind of this tval exists when the egos load.
        // parse_ego_type returns PARSE_ERROR_NO_KIND_FOR_EGO_TYPE.
        assertStopsTheLoad("no-kinds.txt", "type:magic book\n", "no object kinds for type: magic book");
    }

    // ---- flags:, flags-off: and values: --------------------------------------

    @Test
    void aTrailingBarAfterTheLastFlagIsAccepted() throws Exception {
        // The upstream file has "flags:FREE_ACT | " on one record.
        EgoItem e = loadOne("flags-trailing-bar.txt", "type:sword\nflags:FREE_ACT |\n");

        Flag<ObjectFlag> of = field(e, "flags");
        assertEquals("FREE_ACT", names(of, "OF_"));
    }

    @Test
    void flagsWithoutSpacesAroundTheBarAreAccepted() throws Exception {
        EgoItem e = loadOne("flags-tight-bar.txt", "type:sword\nflags:SEE_INVIS|FREE_ACT\n");

        Flag<ObjectFlag> of = field(e, "flags");
        assertEquals("FREE_ACT,SEE_INVIS", names(of, "OF_"));
    }

    @Test
    void aLowercaseFlagIsRejectedAsInC() throws IOException {
        // grab_flag compares with streq.
        assertHardError("flag-lower.txt", "type:sword\nflags:see_invis\n");
    }

    @Test
    void anIgnoreAndAResistanceOnTheSameElementShareOneRecord() throws Exception {
        // Both write to e->el_info[ELEM_FIRE].
        EgoItem e = loadOne("fire-both.txt", "type:sword\nflags:IGNORE_FIRE\nvalues:RES_FIRE[1]\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertEquals(1, el.size());
        assertTrue(el.get(ElementEnum.ELEM_FIRE).has(ElementInfoEnum.EL_INFO_IGNORE));
        assertEquals(1, el.get(ElementEnum.ELEM_FIRE).getResLevel());
    }

    @Test
    void aResistanceLevelMayBeNegative() throws Exception {
        EgoItem e = loadOne("res-neg.txt", "type:sword\nvalues:RES_FIRE[-1]\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertEquals(-1, el.get(ElementEnum.ELEM_FIRE).getResLevel());
    }

    /**
     * {@code grab_index_and_int} and {@code grab_int_value} read the bracket with
     * {@code strtol(..., 10)} through {@code find_value_arg} and want the {@code ]} straight after
     * the number, so any other text in it ends the load.
     */
    @Test
    void aDiceFigureInAResistanceIsRejectedAsInC() {
        assertStopsTheLoad("res-dice.txt", "type:sword\nvalues:RES_FIRE[d2]\n",
                "non-digit found in what should be an integer: d2");
        assertStopsTheLoad("res-dice-digit.txt", "type:sword\nvalues:RES_FIRE[1d2]\n",
                "non-digit found in what should be an integer: 1d2");
    }

    @Test
    void aDiceFigureInAMinValueIsRejectedAsInC() {
        assertStopsTheLoad("minval-dice.txt", "type:sword\nmin-values:STEALTH[d2]\n",
                "non-digit found in an integer value: d2");
        assertStopsTheLoad("minval-dice-digit.txt", "type:sword\nmin-values:STEALTH[1d2]\n",
                "non-digit found in an integer value: 1d2");
    }

    @Test
    void aNegatedDiceFigureInABracketIsRejectedAsInC() {
        // strtol takes the minus and the 1, then finds 'd' where the ']' should be.
        assertStopsTheLoad("res-neg-dice.txt", "type:sword\nvalues:RES_FIRE[-1d2]\n",
                "non-digit found in what should be an integer: -1d2");
        assertStopsTheLoad("minval-neg-dice.txt", "type:sword\nmin-values:STEALTH[-1d2]\n",
                "non-digit found in an integer value: -1d2");
    }

    /**
     * {@code find_value_arg} reads the figure in base 10, so a leading zero is not octal:
     * {@code [010]} is ten and {@code [08]} is eight.
     */
    @Test
    void bracketedIntegersAreReadInBase10AsInC() throws Exception {
        EgoItem e = loadOne("bracket-base10.txt",
                "type:sword\nvalues:RES_FIRE[010] | RES_COLD[08]\nmin-values:STEALTH[010] | LIGHT[08]\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertEquals(10, el.get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(8, el.get(ElementEnum.ELEM_COLD).getResLevel());
        Map<ObjectModifier, Integer> min = field(e, "minModifiers");
        assertEquals(10, min.get(ObjectModifier.OM_STEALTH));
        assertEquals(8, min.get(ObjectModifier.OM_LIGHT));
    }

    /**
     * {@code find_value_arg} refuses {@code INT_MIN} and {@code INT_MAX} themselves, and anything
     * past them (the {@code long} is compared with {@code >= INT_MAX}), so the entry ends the load.
     * One step inside the range it is accepted, and {@code parse_ego_values} then stores it in the
     * {@code int16_t res_level} of {@code struct element_info}, which keeps the low 16 bits.
     */
    @Test
    void aResistanceFigureAtOrPastTheIntLimitsStopsTheLoadAsInC() {
        assertStopsTheLoad("res-int-max.txt", "type:sword\nvalues:RES_FIRE[2147483647]\n", "out of bounds value");
        assertStopsTheLoad("res-int-min.txt", "type:sword\nvalues:RES_FIRE[-2147483648]\n", "out of bounds value");
        assertStopsTheLoad("res-past-int.txt", "type:sword\nvalues:RES_FIRE[3000000000]\n", "out of bounds value");
    }

    @Test
    void aResistanceFigureKeepsOnlyItsLow16BitsAsInC() throws Exception {
        EgoItem e = loadOne("res-wrap.txt",
                "type:sword\nvalues:RES_FIRE[40000] | RES_COLD[2147483646] | RES_ACID[-2147483647] | RES_POIS[32768]\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertEquals((short) 40000, el.get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(-25536, el.get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(-2, el.get(ElementEnum.ELEM_COLD).getResLevel());
        assertEquals(1, el.get(ElementEnum.ELEM_ACID).getResLevel());
        assertEquals(-32768, el.get(ElementEnum.ELEM_POIS).getResLevel());
    }

    /**
     * {@code grab_index_and_int} reads a {@code RES_} figure with {@code strtol} and no buffer, so
     * the 40-byte {@code dice_string} limit of {@code grab_rand_value} never applies to it. Leading
     * zeros can make the bracket as long as you like: 40 characters, which would stop the load for a
     * modifier, and 60, load as the figure 1.
     */
    @Test
    void aResistanceFigureOfFortyOrMoreCharactersLoadsAsInC() throws Exception {
        EgoItem e = loadOne("res-long.txt",
                "type:sword\nvalues:RES_FIRE[" + "0".repeat(39) + "1] | RES_COLD[" + "0".repeat(59) + "1]\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertEquals(1, el.get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(1, el.get(ElementEnum.ELEM_COLD).getResLevel());
    }

    /**
     * C refuses this line too: {@code grab_rand_value} ends it with {@code PARSE_ERROR_INVALID_VALUE}
     * at the length test of {@code find_value_arg}, before it looks at the name. Both end the load
     * on the same line; only the reason differs, and here the unknown name is reported before the
     * length is looked at.
     */
    @Test
    void anUnknownModifierWithAFortyCharacterBracketIsNamedForTheModifier() {
        assertStopsTheLoad("nosuch-long.txt", "type:sword\nvalues:NOSUCH[" + "0".repeat(40) + "]\n",
                "illegal modifier name", "NOSUCH");
    }

    /**
     * {@code grab_int_value} stores the figure in an {@code int} with no narrowing, so one step
     * inside {@code INT_MAX} and {@code INT_MIN} is kept whole, and the limits themselves end the load.
     */
    @Test
    void aMinValueFigureAtTheIntLimitsFollowsFindValueArg() throws Exception {
        assertStopsTheLoad("minval-int-max.txt", "type:sword\nmin-values:STEALTH[2147483647]\n",
                "out of range value: 2147483647");
        assertStopsTheLoad("minval-int-min.txt", "type:sword\nmin-values:STEALTH[-2147483648]\n",
                "out of range value: -2147483648");

        EgoItem e = loadOne("minval-edge.txt",
                "type:sword\nmin-values:STEALTH[2147483646] | LIGHT[-2147483647]\n");
        Map<ObjectModifier, Integer> min = field(e, "minModifiers");
        assertEquals(Integer.MAX_VALUE - 1, min.get(ObjectModifier.OM_STEALTH));
        assertEquals(Integer.MIN_VALUE + 1, min.get(ObjectModifier.OM_LIGHT));
    }

    /**
     * {@code grab_element_flag} splits at the first underscore, so the rest of the token is the
     * element name and {@code HOLY_ORB}, which has an underscore of its own, still resolves.
     */
    @Test
    void anElementNameWithAnUnderscoreResolvesAfterTheFirstUnderscore() throws Exception {
        EgoItem e = loadOne("holy-orb.txt", "type:sword\nflags:IGNORE_HOLY_ORB | HATES_HOLY_ORB\nvalues:RES_HOLY_ORB[1]\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertTrue(el.get(ElementEnum.ELEM_HOLY_ORB).has(ElementInfoEnum.EL_INFO_IGNORE));
        assertTrue(el.get(ElementEnum.ELEM_HOLY_ORB).has(ElementInfoEnum.EL_INFO_HATES));
        assertEquals(1, el.get(ElementEnum.ELEM_HOLY_ORB).getResLevel());
    }

    @Test
    void aMinValueMayBeNegative() throws Exception {
        // The shipped file has min-values:LIGHT[-4]; strtol takes the minus.
        EgoItem e = loadOne("minval-neg.txt", "type:sword\nmin-values:LIGHT[-4]\n");

        Map<ObjectModifier, Integer> min = field(e, "minModifiers");
        assertEquals(-4, min.get(ObjectModifier.OM_LIGHT));
    }

    @Test
    void anUnknownMinValueNameIsRejected() {
        assertStopsTheLoad("minval-name.txt", "type:sword\nmin-values:NOTAMOD[1]\n",
                "illegal min-modifier name: NOTAMOD");
    }

    // ---- slay:, brand: and curse: ----------------------------------------------

    @Test
    void slayBrandAndCurseNamesAreMatchedExactly() {
        // All three lookups in C are streq.
        assertStopsTheLoad("slay-case.txt", "type:sword\nslay:evil_2\n", "unknown slay name: evil_2");
        assertStopsTheLoad("brand-case.txt", "type:sword\nbrand:acid_3\n", "unknown brand name: acid_3");
        assertStopsTheLoad("curse-case.txt", "type:sword\ncurse:Vulnerability:5\n",
                "unknown curse: Vulnerability");
    }

    @Test
    void aCurseKeepsTheLastPowerWrittenForItsName() throws Exception {
        EgoItem e = loadOne("curse-repeat.txt",
                "type:sword\ncurse:vulnerability:10\ncurse:vulnerability:20\n");

        Map<?, CurseData> curses = field(e, "curses");
        assertEquals(1, curses.size());
        assertEquals(20, curses.values().iterator().next().getPower());
    }

    // ---- Where the grammar is stricter than C ------------------------------------

    /**
     * {@code parse_ego_name} builds a complete record from the name alone, and the grammar now takes
     * it.
     */
    @Test
    void aRecordOfOnlyANameLoadsAsInC() throws IOException {
        assertEquals(1, load("name-only.txt", "name:lonely\n").items().size());
    }

    @Test
    void aFileWithNoRecordsLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("no-records.txt", "").items().size());
    }

    // ---- Flag and value separators: C's strtok(s, " |") (Stage 7d) -----------------------

    /** Separators between two flags: a single blank, longer runs of blanks, and every mix with bars. */
    private static final String[] FLAG_SEPARATORS =
            {" ", "  ", "    ", "|", " |", "| ", " | ", "  |  ", "||", " | | ", "| |", " |  | "};

    /** Separators between two values: the same twelve shapes. */
    private static final String[] VALUE_SEPARATORS = FLAG_SEPARATORS;

    private static final String[] EDGE_FLAG_LINES =
            {" SEE_INVIS", "| SEE_INVIS", "|SEE_INVIS", "| | SEE_INVIS", "SEE_INVIS |", "SEE_INVIS ", "SEE_INVIS||"};

    private static final String[] EDGE_VALUE_LINES =
            {" STEALTH[1]", "| STEALTH[1]", "|STEALTH[1]", "| | STEALTH[1]", "STEALTH[1] |", "STEALTH[1] ", "STEALTH[1]||"};

    private static final String[] NO_ENTRY_LINES = {"|", " ", "| |", "||"};

    /**
     * {@code parse_ego_flags} in {@code obj-init.c} splits with {@code strtok(flags, " |")}, so any
     * run of blanks and bars between two names is one separator: {@code SEE_INVIS FREE_ACT},
     * {@code SEE_INVIS||FREE_ACT} and {@code SEE_INVIS | | FREE_ACT} all give the same two flags. The
     * single blank was refused until {@code FLAG} in {@code EgoItemsLexer.g4} stopped taking a
     * leading blank, which made it longer than {@code FLAG_OR}.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsAsInC coded on 261119, commented in full on
     * 261119 (replaces flagsSeparatedBySpaceAloneOrByOddBarsAreSyntaxErrorsHereWhereCAcceptsThem and
     * aSingleBlankBetweenFlagsIsRefusedHereWhereCAcceptsIt).
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsAsInC() throws Exception {
        int n = 0;
        for (String sep : FLAG_SEPARATORS) {
            EgoItem e = loadOne("flags-sep-" + n++ + ".txt", "type:sword\nflags:SEE_INVIS" + sep + "FREE_ACT\n");
            Flag<ObjectFlag> flags = field(e, "flags");
            assertTrue(flags.has(ObjectFlag.OF_SEE_INVIS), "[" + sep + "]");
            assertTrue(flags.has(ObjectFlag.OF_FREE_ACT), "[" + sep + "]");
        }
    }

    /**
     * {@code parse_ego_flags_off} runs the same {@code strtok(flags, " |")}.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsOffAsInC coded on 261119, commented in full on
     * 261119.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsOffAsInC() throws Exception {
        int n = 0;
        for (String sep : FLAG_SEPARATORS) {
            EgoItem e = loadOne("flags-off-sep-" + n++ + ".txt", "type:sword\nflags-off:SEE_INVIS" + sep + "FREE_ACT\n");
            Flag<ObjectFlag> off = field(e, "flagsOff");
            assertTrue(off.has(ObjectFlag.OF_SEE_INVIS), "[" + sep + "]");
            assertTrue(off.has(ObjectFlag.OF_FREE_ACT), "[" + sep + "]");
        }
    }

    /**
     * {@code strtok} skips delimiters at the start and the end of the value, so a leading or
     * trailing run adds nothing: each of these reads {@code SEE_INVIS} alone, in {@code flags:} and in
     * {@code flags-off:}.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnFlagsAndFlagsOffLoadsAsInC coded on 261119, commented
     * in full on 261119 (replaces the leading-bar assertion of
     * flagsSeparatedBySpaceAloneOrByOddBarsAreSyntaxErrorsHereWhereCAcceptsThem).
     */
    @Test
    void aLeadingOrTrailingDelimiterOnFlagsAndFlagsOffLoadsAsInC() throws Exception {
        int n = 0;
        for (String line : EDGE_FLAG_LINES) {
            Flag<ObjectFlag> flags = field(loadOne("flags-edge-" + n++ + ".txt", "type:sword\nflags:" + line + "\n"), "flags");
            assertTrue(flags.has(ObjectFlag.OF_SEE_INVIS), "flags [" + line + "]");
            Flag<ObjectFlag> off = field(loadOne("flags-off-edge-" + n++ + ".txt", "type:sword\nflags-off:" + line + "\n"), "flagsOff");
            assertTrue(off.has(ObjectFlag.OF_SEE_INVIS), "flags-off [" + line + "]");
        }
    }

    /**
     * {@code flags ?str flags} and {@code flags-off ?str flags} are optional, and the handlers return
     * no error when {@code parser_hasval} is false, so a bare line loads with no flags. A value of
     * delimiters only, a lone blank included, has no name for {@code strtok} to return and loads the
     * same way.
     *
     * <p>Function aBareOrDelimiterOnlyFlagsAndFlagsOffLoadWithNoFlagsAsInC coded on 261119, commented
     * in full on 261119 (replaces emptyFlagsAndFlagsOffLinesAreSyntaxErrorsHereWhereCAcceptsThem).
     */
    @Test
    void aBareOrDelimiterOnlyFlagsAndFlagsOffLoadWithNoFlagsAsInC() throws Exception {
        int n = 0;
        for (String line : new String[]{"", "|", " ", "| |", "||"}) {
            Flag<ObjectFlag> flags = field(loadOne("flags-only-" + n++ + ".txt", "type:sword\nflags:" + line + "\n"), "flags");
            assertTrue(flags.isEmpty(), "flags [" + line + "]");
            Flag<ObjectFlag> off = field(loadOne("flags-off-only-" + n++ + ".txt", "type:sword\nflags-off:" + line + "\n"), "flagsOff");
            assertTrue(off.isEmpty(), "flags-off [" + line + "]");
        }
    }

    /**
     * A {@code flags:} or {@code flags-off:} line that is the last line of the file, with no final
     * newline, is fed to the parser by {@code file_getl} as it stands, so C reads it.
     *
     * <p>Function aFlagsOrFlagsOffLineWithNoFinalNewlineLoadsAsInC coded on 261119, commented in full
     * on 261119.
     */
    @Test
    void aFlagsOrFlagsOffLineWithNoFinalNewlineLoadsAsInC() throws Exception {
        Flag<ObjectFlag> flags = field(load("flags-last.txt", "name:t\ntype:sword\nflags:SEE_INVIS |").items().get(0), "flags");
        Flag<ObjectFlag> off = field(load("flags-off-last.txt", "name:t\ntype:sword\nflags-off:SEE_INVIS |").items().get(0), "flagsOff");

        assertTrue(flags.has(ObjectFlag.OF_SEE_INVIS));
        assertTrue(off.has(ObjectFlag.OF_SEE_INVIS));
    }

    /**
     * {@code parse_ego_values} and {@code parse_ego_min_val} run {@code strtok(s, " |")}, so any run
     * of blanks and bars between two {@code NAME[n]} entries separates them, a lone blank and a bar,
     * blank, bar included.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesValuesAndMinValuesAsInC coded on 261119, commented in
     * full on 261119 (replaces the space and double-bar assertions of
     * valuesSeparatedBySpaceAloneOrEndingInABarAreSyntaxErrorsHereWhereCAcceptsThem).
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesValuesAndMinValuesAsInC() throws Exception {
        int n = 0;
        for (String sep : VALUE_SEPARATORS) {
            Map<ObjectModifier, Random> mods = field(
                    loadOne("values-sep-" + n++ + ".txt", "type:sword\nvalues:STEALTH[1]" + sep + "LIGHT[2]\n"), "modifiers");
            assertTrue(mods.containsKey(ObjectModifier.OM_STEALTH) && mods.containsKey(ObjectModifier.OM_LIGHT), "values [" + sep + "]");
            assertEquals(2, mods.size(), "values [" + sep + "]");

            Map<ObjectModifier, Integer> min = field(
                    loadOne("min-values-sep-" + n++ + ".txt", "type:sword\nmin-values:STEALTH[1]" + sep + "LIGHT[2]\n"), "minModifiers");
            assertEquals(1, min.get(ObjectModifier.OM_STEALTH), "min-values [" + sep + "]");
            assertEquals(2, min.get(ObjectModifier.OM_LIGHT), "min-values [" + sep + "]");
        }
    }

    /**
     * A leading or trailing run of delimiters adds nothing, as {@code strtok} skips it: each of these
     * reads {@code STEALTH[1]} alone, in {@code values:} and in {@code min-values:}.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnValuesAndMinValuesLoadsAsInC coded on 261119,
     * commented in full on 261119 (replaces the trailing-bar assertions of
     * valuesSeparatedBySpaceAloneOrEndingInABarAreSyntaxErrorsHereWhereCAcceptsThem).
     */
    @Test
    void aLeadingOrTrailingDelimiterOnValuesAndMinValuesLoadsAsInC() throws Exception {
        int n = 0;
        for (String line : EDGE_VALUE_LINES) {
            Map<ObjectModifier, Random> mods = field(loadOne("values-edge-" + n++ + ".txt", "type:sword\nvalues:" + line + "\n"), "modifiers");
            assertEquals(1, mods.size(), "values [" + line + "]");
            assertTrue(mods.containsKey(ObjectModifier.OM_STEALTH), "values [" + line + "]");

            Map<ObjectModifier, Integer> min = field(loadOne("min-values-edge-" + n++ + ".txt", "type:sword\nmin-values:" + line + "\n"), "minModifiers");
            assertEquals(1, min.size(), "min-values [" + line + "]");
            assertEquals(1, min.get(ObjectModifier.OM_STEALTH), "min-values [" + line + "]");
        }
    }

    /**
     * A {@code values:} or {@code min-values:} value of delimiters only is present but has no entry,
     * so {@code strtok} finds nothing and the handler returns {@code PARSE_ERROR_NONE}: the record
     * loads with no entries. A lone blank is one of these.
     *
     * <p>Function aDelimiterOnlyValuesAndMinValuesLoadWithNoEntriesAsInC coded on 261119, commented
     * in full on 261119.
     */
    @Test
    void aDelimiterOnlyValuesAndMinValuesLoadWithNoEntriesAsInC() throws Exception {
        int n = 0;
        for (String line : NO_ENTRY_LINES) {
            Map<ObjectModifier, Random> mods = field(loadOne("values-only-" + n++ + ".txt", "type:sword\nvalues:" + line + "\n"), "modifiers");
            assertTrue(mods.isEmpty(), "values [" + line + "]");
            Map<ObjectModifier, Integer> min = field(loadOne("min-values-only-" + n++ + ".txt", "type:sword\nmin-values:" + line + "\n"), "minModifiers");
            assertTrue(min.isEmpty(), "min-values [" + line + "]");
        }
    }

    /**
     * A {@code values:} or {@code min-values:} line that is the last line of the file, with no final
     * newline, loads, as in C.
     *
     * <p>Function aValuesOrMinValuesLineWithNoFinalNewlineLoadsAsInC coded on 261119, commented in
     * full on 261119.
     */
    @Test
    void aValuesOrMinValuesLineWithNoFinalNewlineLoadsAsInC() throws Exception {
        Map<ObjectModifier, Random> mods = field(
                load("values-last.txt", "name:t\ntype:sword\nvalues:STEALTH[1] |").items().get(0), "modifiers");
        Map<ObjectModifier, Integer> min = field(
                load("min-values-last.txt", "name:t\ntype:sword\nmin-values:STEALTH[1] |").items().get(0), "minModifiers");

        assertTrue(mods.containsKey(ObjectModifier.OM_STEALTH));
        assertEquals(1, min.get(ObjectModifier.OM_STEALTH));
    }

    /**
     * {@code values} and {@code min-values} are required {@code str} fields in
     * {@code init_parse_ego}, so a bare {@code values:} or {@code min-values:} is
     * {@code PARSE_ERROR_MISSING_FIELD} and stops the load. The grammar cannot tell it from
     * {@code values: }, which C loads (the {@code NL} fragment takes the blanks before the newline),
     * and treats both as a list with no entries. Parked 2026-11-19 for every such list, in
     * {@code docs/Parked.md}.
     *
     * <p>Function aBareValuesOrMinValuesLineLoadsWithNoEntriesHereWhereCRefusesIt coded on 261119,
     * commented in full on 261119.
     */
    @Test
    void aBareValuesOrMinValuesLineLoadsWithNoEntriesHereWhereCRefusesIt() throws Exception {
        Map<ObjectModifier, Random> mods = field(loadOne("values-bare.txt", "type:sword\nvalues:\n"), "modifiers");
        Map<ObjectModifier, Integer> min = field(loadOne("min-values-bare.txt", "type:sword\nmin-values:\n"), "minModifiers");

        assertTrue(mods.isEmpty());
        assertTrue(min.isEmpty());
    }

    /**
     * {@code grab_int_range} in {@code datafile.c} reads each figure with {@code strtol}, which
     * skips leading white space, takes any run of spaces or tabs before {@code to}, and allows only
     * spaces or tabs after the second figure. So C loads every shape below as 10, 5, 20. The
     * lexer's {@code ALLOC_COLON} takes blanks or tabs after the colon, {@code ALLOC_TO} takes any
     * run of them on each side of {@code to}, and {@code ALLOC_EOL} takes them before the newline
     * (see also {@link #aTrailingBlankAfterTheAllocRangeIsIgnoredAsInC}).
     *
     * <p>Method allocWithAnyRunOfBlanksOrTabsRoundTheFiguresLoadsAsInC coded before 261120,
     * commented in full on 261120 (was allocSpacingOtherThanOneSpaceEitherSideOfToIsASyntaxErrorHereWhereCAcceptsIt;
     * flipped to the C behaviour on 261120 when {@code ALLOC_TO} became one-or-more blanks or tabs
     * each side and {@code ALLOC_COLON} took the blanks after the colon).
     */
    @Test
    void allocWithAnyRunOfBlanksOrTabsRoundTheFiguresLoadsAsInC() throws Exception {
        String[] ranges = {"5  to  20", "5\tto\t20", "5 \t to \t 20", " 5 to 20", "\t5 to 20", "5 to 20\t"};
        for (String range : ranges) {
            EgoItem e = loadOne("alloc-spacing.txt", "type:sword\nalloc:10:" + range + "\n");

            int prob = field(e, "allocProb");
            int min = field(e, "allocMin");
            int max = field(e, "allocMax");
            assertEquals(10, prob, range);
            assertEquals(5, min, range);
            assertEquals(20, max, range);
        }
    }

    /**
     * {@code grab_int_range} in {@code datafile.c} needs white space straight after the first
     * figure and straight after {@code to}, so C refuses {@code 5to20}, {@code 5 to20} and
     * {@code 5to 20} with {@code PARSE_ERROR_INVALID_ALLOCATION}. The lexer's {@code ALLOC_TO}
     * needs one or more blanks or tabs on each side of {@code to}, so all three are refused here
     * too.
     *
     * <p>Method allocWithNoBlankEitherSideOfToIsAHardErrorAsInC coded on 261120, commented in full
     * on 261120.
     */
    @Test
    void allocWithNoBlankEitherSideOfToIsAHardErrorAsInC() throws IOException {
        assertHardError("alloc-tight.txt", "alloc:10:5to20\n");
        assertHardError("alloc-tight-after.txt", "alloc:10:5 to20\n");
        assertHardError("alloc-tight-before.txt", "alloc:10:5to 20\n");
    }

    /**
     * {@code grab_int_range} ignores trailing spaces, so {@code alloc:10:5 to 20 } loads as 10, 5, 20.
     */
    @Test
    void aTrailingBlankAfterTheAllocRangeIsIgnoredAsInC() throws Exception {
        EgoItem e = loadOne("alloc-trailing.txt", "type:sword\nalloc:10:5 to 20 \n");

        int prob = field(e, "allocProb");
        int min = field(e, "allocMin");
        int max = field(e, "allocMax");
        assertEquals(10, prob);
        assertEquals(5, min);
        assertEquals(20, max);
    }

    /**
     * {@code parser_parse} reads an {@code int} field with {@code strtol(tok, &z, 0)}: a plus sign is
     * allowed and the base is 0, so {@code +5} is 5, {@code 0x10} is 16 and {@code 010} is 8. The
     * {@code info:} figures take all three, as does the {@code alloc:} commonness.
     */
    @Test
    void integersWithAPlusSignOrAHexOrOctalPrefixLoadAsInC() throws Exception {
        EgoItem plus = loadOne("info-plus.txt", "info:+5:+6\nalloc:+7:1 to 2\n");
        EgoItem hex = loadOne("info-hex.txt", "info:0x10:0X1f\nalloc:0x28:1 to 2\n");
        EgoItem octal = loadOne("info-octal.txt", "info:010:-010\n");

        assertEquals(5, (int) field(plus, "cost"));
        assertEquals(6, (int) field(plus, "rating"));
        assertEquals(7, (int) field(plus, "allocProb"));
        assertEquals(16, (int) field(hex, "cost"));
        assertEquals(31, (int) field(hex, "rating"));
        assertEquals(40, (int) field(hex, "allocProb"));
        assertEquals(8, (int) field(octal, "cost"));
        assertEquals(-8, (int) field(octal, "rating"));
    }

    /**
     * {@code strtol} skips leading whitespace, so C reads {@code info: 5: 6} as 5 and 6. The lexer
     * has no rule for a blank before a number, so it is a hard error here, the accepted deviation
     * "Numbers: leading blank, trailing text" in {@code docs/Accepted_Deviations.md}.
     */
    @Test
    void aBlankBeforeANumberIsAHardErrorWhereCSkipsIt() throws IOException {
        assertHardError("info-space.txt", "info: 5: 6\n");
        assertHardError("alloc-space.txt", "alloc: 10:5 to 20\n");
    }

    /**
     * {@code find_value_arg} reads the figure inside the brackets with {@code strtol(..., 10)}, so
     * C loads {@code [+2]} as 2. {@code VALUE_INTEGER} in {@code EgoItemsLexer.g4} takes the
     * plus sign, and both {@code values} and {@code minValues} in {@code EgoItemsGrammar.g4}
     * accept it, so a resistance level and a minimum modifier load. A modifier in {@code values:}
     * is the exception: C reads it with {@code dice_parse_string}, whose state table refuses a
     * leading {@code +}, and so does the assembler. (Flipped from
     * {@code aPlusSignInsideBracketsIsAHardErrorHereWhereCAcceptsIt}, which pinned all three as
     * errors.)
     */
    @Test
    void aPlusSignInsideBracketsLoadsAsInC() throws Exception {
        EgoItem res = loadOne("res-plus.txt", "type:sword\nflags:IGNORE_FIRE | HATES_FIRE\nvalues:RES_FIRE[+1]\n");
        EgoItem min = loadOne("minval-plus.txt", "type:sword\nmin-values:STEALTH[+2]\n");

        Map<ElementEnum, ElementInfo> el = field(res, "elInfo");
        assertEquals(1, el.get(ElementEnum.ELEM_FIRE).getResLevel());

        Map<ObjectModifier, Integer> minMods = field(min, "minModifiers");
        assertEquals(2, minMods.get(ObjectModifier.OM_STEALTH));
    }

    @Test
    void aPlusSignOnAModifierValueIsRefusedAsInCsDiceParser() {
        assertStopsTheLoad("val-plus.txt", "type:sword\nvalues:STEALTH[+2]\n",
                "illegal property value for property: STEALTH [+2]");
    }

    /**
     * {@code parser_getrand} on the {@code combat:} line refuses a figure {@code parse_random}
     * cannot read, and C ends the load. {@code 99999999999} is digits only, so the lexer lets it
     * through and {@code Random.parseStr} refuses it as too big for an {@code int}. Each of the three
     * positions is tried alone so each message is pinned.
     *
     * <p>Method aBadCombatDiceStringStopsTheLoadAsInC coded on 261216, commented in full on 261216.
     */
    @Test
    void aBadCombatDiceStringStopsTheLoadAsInC() {
        assertStopsTheLoad("combat-bad-th.txt", "type:sword\ncombat:99999999999:0:0\n",
                "incorrect to-H, to-D or to AC value", "to-H: 99999999999");
        assertStopsTheLoad("combat-bad-td.txt", "type:sword\ncombat:0:99999999999:0\n",
                "incorrect to-H, to-D or to AC value", "to-D: 99999999999");
        assertStopsTheLoad("combat-bad-ta.txt", "type:sword\ncombat:0:0:99999999999\n",
                "incorrect to-H, to-D or to AC value", "to-A: 99999999999");
    }

    /**
     * {@code parse_ego_time} reads the {@code time:} line with {@code parser_getrand}, so a figure
     * {@code parse_random} refuses ends the load, as it does for {@code combat:}.
     *
     * <p>Method aBadTimeDiceStringStopsTheLoadAsInC coded on 261216, commented in full on 261216.
     */
    @Test
    void aBadTimeDiceStringStopsTheLoadAsInC() {
        assertStopsTheLoad("time-bad.txt", "type:sword\ntime:99999999999\n", "illegal time value: 99999999999");
    }

    /**
     * {@code parse_ego_values} tries {@code grab_rand_value} and then {@code grab_index_and_int}
     * on each entry. A {@code RES_} entry naming no element is found by neither, so
     * {@code PARSE_ERROR_INVALID_VALUE} ends the load.
     *
     * <p>Method anUnknownElementAfterResStopsTheLoadAsInC coded on 261216, commented in full on
     * 261216.
     */
    @Test
    void anUnknownElementAfterResStopsTheLoadAsInC() {
        assertStopsTheLoad("res-bogus.txt", "type:sword\nvalues:RES_BOGUS[1]\n", "illegal element name: RES_BOGUS");
    }

    @Test
    void aCombatLineWithTwoDiceIsASyntaxErrorAsInC() throws IOException {
        // "combat rand th rand td rand ta": a missing field is PARSE_ERROR_MISSING_FIELD.
        assertHardError("combat-two.txt", "combat:1:2\n");
    }

    @Test
    void anUnknownDirectiveIsASyntaxErrorAsInC() throws IOException {
        assertHardError("unknown-directive.txt", "banana:1\n");
    }

    // ---- Assembler: alloc:, curse:, element flags and sentinel names ------------------

    /**
     * {@code parse_ego_alloc} returns {@code PARSE_ERROR_OUT_OF_BOUNDS} for either figure above 255
     * or below 0.
     */
    @Test
    void allocFiguresOutsideZeroTo255StopTheLoadAsInC() {
        assertStopsTheLoad("alloc-above.txt", "alloc:10:256 to 300\n", "out of bounds alloc upper bound: 300");
        assertStopsTheLoad("alloc-below.txt", "alloc:10:-1 to 5\n", "out of bounds alloc lower bound: -1");
        assertStopsTheLoad("alloc-upper-above.txt", "alloc:10:5 to 256\n", "out of bounds alloc upper bound: 256");
        assertStopsTheLoad("alloc-upper-below.txt", "alloc:10:5 to -1\n", "out of bounds alloc upper bound: -1");
    }

    /**
     * {@code grab_int_range} reads the two depths with {@code strtol(..., 10)}, so a leading zero is
     * not octal: {@code 010 to 020} is 10 to 20 and {@code 08} is 8. The commonness is
     * {@code parser_getint}, base 0, so a leading zero there is octal.
     */
    @Test
    void allocDepthsAreReadInBase10AndCommonnessInBase0() throws Exception {
        EgoItem e = loadOne("alloc-base.txt", "alloc:010:010 to 020\n");
        EgoItem eight = loadOne("alloc-eight.txt", "alloc:10:08 to 09\n");

        assertEquals(8, (int) field(e, "allocProb"));
        assertEquals(10, (int) field(e, "allocMin"));
        assertEquals(20, (int) field(e, "allocMax"));
        assertEquals(8, (int) field(eight, "allocMin"));
        assertEquals(9, (int) field(eight, "allocMax"));
    }

    /**
     * {@code parse_ego_curse} adds a curse "only if it has power", so a later {@code curse:} line for
     * the same curse with power 0 or less changes nothing and the earlier power stays. The record
     * keeps every line, so the assembler sees both.
     */
    @Test
    void aLaterCurseLineWithNoPowerLeavesTheEarlierOneAsInC() throws Exception {
        EgoItem zero = loadOne("curse-then-zero.txt",
                "type:sword\ncurse:vulnerability:10\ncurse:vulnerability:0\n");
        EgoItem negative = loadOne("curse-then-negative.txt",
                "type:sword\ncurse:vulnerability:5\ncurse:vulnerability:-5\n");

        Map<?, CurseData> zeroCurses = field(zero, "curses");
        Map<?, CurseData> negativeCurses = field(negative, "curses");
        assertEquals(1, zeroCurses.size());
        assertEquals(10, zeroCurses.values().iterator().next().getPower());
        assertEquals(1, negativeCurses.size());
        assertEquals(5, negativeCurses.values().iterator().next().getPower());
    }

    @Test
    void aLaterPositiveCurseLineReplacesAnEarlierZeroOne() throws Exception {
        EgoItem e = loadOne("curse-zero-then-power.txt",
                "type:sword\ncurse:vulnerability:0\ncurse:vulnerability:7\n");

        Map<?, CurseData> curses = field(e, "curses");
        assertEquals(1, curses.size());
        assertEquals(7, curses.values().iterator().next().getPower());
        assertEquals(0, curses.values().iterator().next().getTimeout());
    }

    @Test
    void differentCursesAccumulateWhateverTheirOrder() throws Exception {
        EgoItem e = loadOne("curses-two.txt",
                "type:sword\ncurse:vulnerability:10\ncurse:teleportation:20\ncurse:vulnerability:0\n");

        Map<Curse, CurseData> curses = field(e, "curses");
        assertEquals(2, curses.size());
        assertEquals(10, curses.get(ObjectRegistry.lookupCurse("vulnerability")).getPower());
        assertEquals(20, curses.get(ObjectRegistry.lookupCurse("teleportation")).getPower());
    }

    /**
     * {@code grab_element_flag} takes the text after the first underscore as an element name and
     * accepts {@code IGNORE} or {@code HATES} for the text before it, tested with
     * {@code strncmp(flag_name, "IGNORE", under - flag_name)}: any leading piece of the word counts.
     * (An empty piece, as in {@code _FIRE}, would match {@code IGNORE} in C, but the lexer cannot
     * read a flag that starts with an underscore, so it never reaches the assembler; see
     * {@link #aFlagStartingWithAnUnderscoreIsASyntaxErrorHereWhereCAcceptsIt}.)
     */
    @Test
    void aHatesFlagSetsTheHatesBitAsInC() throws Exception {
        EgoItem e = loadOne("hates.txt", "type:sword\nflags:HATES_FIRE\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertTrue(el.get(ElementEnum.ELEM_FIRE).has(ElementInfoEnum.EL_INFO_HATES));
        assertFalse(el.get(ElementEnum.ELEM_FIRE).has(ElementInfoEnum.EL_INFO_IGNORE));
    }

    @Test
    void anElementFlagPrefixIsAnyLeadingPieceOfTheWordAsInC() throws Exception {
        EgoItem e = loadOne("prefixes.txt",
                "type:sword\nflags:IGN_FIRE | H_COLD | HAT_ACID | IGNORE_POIS | HATES_LIGHT\n");

        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertTrue(el.get(ElementEnum.ELEM_FIRE).has(ElementInfoEnum.EL_INFO_IGNORE));
        assertTrue(el.get(ElementEnum.ELEM_COLD).has(ElementInfoEnum.EL_INFO_HATES));
        assertTrue(el.get(ElementEnum.ELEM_ACID).has(ElementInfoEnum.EL_INFO_HATES));
        assertTrue(el.get(ElementEnum.ELEM_POIS).has(ElementInfoEnum.EL_INFO_IGNORE));
        assertTrue(el.get(ElementEnum.ELEM_LIGHT).has(ElementInfoEnum.EL_INFO_HATES));
        assertFalse(el.get(ElementEnum.ELEM_FIRE).has(ElementInfoEnum.EL_INFO_HATES));
        assertFalse(el.get(ElementEnum.ELEM_COLD).has(ElementInfoEnum.EL_INFO_IGNORE));
    }

    /**
     * {@code grab_element_flag} accepts {@code _FIRE} as {@code IGNORE_FIRE}, because an empty piece
     * matches the start of {@code IGNORE}, which is tried first. The lexer's flag token must open
     * with a letter, so the line is a syntax error here.
     */
    @Test
    void aFlagStartingWithAnUnderscoreIsASyntaxErrorHereWhereCAcceptsIt() throws IOException {
        assertHardError("flag-underscore.txt", "type:sword\nflags:_FIRE\n");
    }

    @Test
    void aPieceLongerThanTheWordIsNotAnElementFlagAsInC() {
        // "HATESX" against "HATES" over six characters reaches the NUL, so strncmp differs and
        // the token goes to the object and kind flag lookups, which refuse it.
        assertStopsTheLoad("hates-long.txt", "type:sword\nflags:HATESX_FIRE\n",
                "unknown flag", "HATESX_FIRE");
    }

    @Test
    void anElementFlagNamingNoElementStopsTheLoadAsInC() {
        assertStopsTheLoad("hates-bogus.txt", "type:sword\nflags:HATES_BOGUS\n",
                "unknown flag", "HATES_BOGUS");
        assertStopsTheLoad("ignore-bogus.txt", "type:sword\nflags:IGNORE_BOGUS\n",
                "unknown flag", "IGNORE_BOGUS");
    }

    @Test
    void aFlagWithNoUnderscoreNeverReachesTheElementLookup() throws Exception {
        // grab_element_flag returns false at once without an underscore; BLESSED is an object flag.
        EgoItem e = loadOne("no-underscore.txt", "type:sword\nflags:BLESSED\n");

        Flag<ObjectFlag> of = field(e, "flags");
        assertTrue(of.has(ObjectFlag.OF_BLESSED));
        Map<ElementEnum, ElementInfo> el = field(e, "elInfo");
        assertTrue(el.isEmpty());
    }

    /**
     * C's name tables stop short of the sentinels: {@code element_names} and {@code obj_mods} have
     * no {@code NONE} or {@code MAX}, so every one of these ends the load. An {@code IGNORE_} or
     * {@code HATES_} word naming a sentinel is refused by every flag table, so it ends the load with
     * the general flag message, not a sentinel one.
     *
     * <p>Method sentinelElementAndModifierNamesStopTheLoadAsInC coded before 261105, commented in
     * full on 261105 (flag-word message moved to "illegal flag value" on 261105, and to "unknown flag" on 261217).
     */
    @Test
    void sentinelElementAndModifierNamesStopTheLoadAsInC() {
        assertStopsTheLoad("sentinel-ignore-none.txt", "type:sword\nflags:IGNORE_NONE\n", "unknown flag", "IGNORE_NONE");
        assertStopsTheLoad("sentinel-ignore-max.txt", "type:sword\nflags:IGNORE_MAX\n", "unknown flag", "IGNORE_MAX");
        assertStopsTheLoad("sentinel-hates-none.txt", "type:sword\nflags:HATES_NONE\n", "unknown flag", "HATES_NONE");
        assertStopsTheLoad("sentinel-hates-max.txt", "type:sword\nflags:HATES_MAX\n", "unknown flag", "HATES_MAX");
        assertStopsTheLoad("sentinel-res-none.txt", "type:sword\nvalues:RES_NONE[1]\n", "illegal element name: RES_NONE");
        assertStopsTheLoad("sentinel-res-max.txt", "type:sword\nvalues:RES_MAX[1]\n", "illegal element name: RES_MAX");
        assertStopsTheLoad("sentinel-mod-none.txt", "type:sword\nvalues:NONE[1]\n",
                "illegal modifier name: NONE");
        assertStopsTheLoad("sentinel-mod-max.txt", "type:sword\nvalues:MAX[1]\n",
                "illegal modifier name: MAX");
        assertStopsTheLoad("sentinel-min-none.txt", "type:sword\nmin-values:NONE[1]\n",
                "illegal min-modifier name: NONE");
        assertStopsTheLoad("sentinel-min-max.txt", "type:sword\nmin-values:MAX[1]\n",
                "illegal min-modifier name: MAX");
    }

    /**
     * C's flag lookup starts at {@code FLAG_START}, past the {@code "NONE"} slot, so {@code NONE}
     * is refused for {@code flags:} and {@code flags-off:}. {@code MAX} is in the tables
     * ({@code OF(MAX, "")}, {@code KF(MAX, "")}) and is accepted.
     */
    @Test
    void flagNoneStopsTheLoadAsInC() {
        assertStopsTheLoad("flag-none.txt", "type:sword\nflags:NONE\n", "unknown flag", "NONE");
        assertStopsTheLoad("flag-off-none.txt", "type:sword\nflags-off:NONE\n",
                "unknown object flag", "NONE");
    }

    @Test
    void flagMaxLoadsAsInC() throws Exception {
        EgoItem e = loadOne("flag-max.txt", "type:sword\nflags:MAX\nflags-off:MAX\n");

        Flag<ObjectFlag> of = field(e, "flags");
        Flag<ObjectFlag> off = field(e, "flagsOff");
        assertTrue(of.has(ObjectFlag.OF_MAX));
        assertTrue(off.has(ObjectFlag.OF_MAX));
    }

    /**
     * {@code find_value_arg} in {@code datafile.c} copies the dice text into a 40-byte buffer and
     * refuses it when the closing bracket is more than 40 characters past the opening one, so a
     * dice string of 39 characters fits and one of 40 does not. Spaces cannot pad the string, since
     * {@code strtok} cuts the line at them, but zeros can: {@code dice_parse_string} keeps only the
     * first 16 characters of a token and {@code strtol} reads them as 0, so 39 zeros are the dice
     * {@code 0}. The check runs for {@code values:} dice only: a {@code RES_} figure is an integer
     * and never meets it.
     */
    @Test
    void aModifierDiceStringOfFortyCharactersStopsTheLoadAsInC() throws Exception {
        String d39 = "0".repeat(39);
        String d40 = "0".repeat(40);

        EgoItem e = loadOne("dice-39.txt", "type:sword\nvalues:STEALTH[" + d39 + "]\n");
        Map<ObjectModifier, Random> mods = field(e, "modifiers");
        assertEquals("0+0d0M0", dice(mods.get(ObjectModifier.OM_STEALTH)));

        assertStopsTheLoad("dice-40.txt", "type:sword\nvalues:STEALTH[" + d40 + "]\n",
                "modifier dice value that is too long");
    }

    // ---- brand: and slay: order ------------------------------------------------------

    /**
     * C keeps brands and slays as a {@code bool} per registry index, and the registry runs from the
     * last record of {@code slay.txt} (index 1) back to the first, so every walk meets them in the
     * reverse of file order, whatever order the ego wrote them. The expected order below is that
     * rule applied to {@code slay.txt}.
     */
    @Test
    void slaysComeOutInRegistryOrderWhateverOrderTheyWereWritten() throws Exception {
        List<String> fileOrder = Files.readAllLines(Path.of(SLAY_FILE)).stream()
                .filter(l -> l.startsWith("code:")).map(l -> l.substring("code:".length()).trim()).toList();
        List<String> registryOrder = new ArrayList<>(fileOrder.reversed());
        List<String> picked = List.of("EVIL_2", "UNDEAD_3", "DEMON_3");
        List<String> expected = registryOrder.stream().filter(picked::contains).toList();

        EgoItem forward = loadOne("slay-fwd.txt", "type:sword\nslay:EVIL_2\nslay:UNDEAD_3\nslay:DEMON_3\n");
        EgoItem backward = loadOne("slay-back.txt", "type:sword\nslay:DEMON_3\nslay:UNDEAD_3\nslay:EVIL_2\n");

        assertEquals(List.of("UNDEAD_3", "DEMON_3", "EVIL_2"), expected);
        assertEquals(expected, slayCodes(forward));
        assertEquals(expected, slayCodes(backward));
    }

    @Test
    void brandsComeOutInRegistryOrderWhateverOrderTheyWereWritten() throws Exception {
        List<String> fileOrder = Files.readAllLines(Path.of(BRAND_FILE)).stream()
                .filter(l -> l.startsWith("code:")).map(l -> l.substring("code:".length()).trim()).toList();
        List<String> picked = List.of("ACID_3", "FIRE_3", "COLD_3");
        List<String> expected = fileOrder.reversed().stream().filter(picked::contains).toList();

        EgoItem forward = loadOne("brand-fwd.txt", "type:sword\nbrand:ACID_3\nbrand:FIRE_3\nbrand:COLD_3\n");
        EgoItem backward = loadOne("brand-back.txt", "type:sword\nbrand:COLD_3\nbrand:FIRE_3\nbrand:ACID_3\n");

        assertEquals(3, expected.size());
        assertEquals(expected, brandCodes(forward));
        assertEquals(expected, brandCodes(backward));
    }

    @Test
    void aRepeatedSlayOrBrandCodeChangesNothing() throws Exception {
        EgoItem e = loadOne("repeat-slay.txt", "type:sword\nslay:EVIL_2\nslay:EVIL_2\nbrand:ACID_3\nbrand:ACID_3\n");

        assertEquals(List.of("EVIL_2"), slayCodes(e));
        assertEquals(List.of("ACID_3"), brandCodes(e));
    }

    /**
     * The four shipped egos with more than one slay, against the registry-order rule applied to
     * {@code slay.txt}. No shipped ego has more than one brand.
     */
    @Test
    void theShippedMultiSlayEgosRunInRegistryOrder() throws Exception {
        Map<String, List<String>> expected = Map.of(
                "(Holy Avenger)", List.of("UNDEAD_3", "DEMON_3", "EVIL_2"),
                "of Holy Might", List.of("UNDEAD_3", "DEMON_3", "EVIL_2"),
                "of Gondolin", List.of("DRAGON_3", "DEMON_3", "TROLL_3", "ORC_3"),
                "of Westernesse", List.of("GIANT_3", "TROLL_3", "ORC_3"));

        int seen = 0;
        for (EgoItem e : new EgoItemReader().parseWithResults(REAL_FILE).items()) {
            List<String> codes = expected.get((String) field(e, "name"));
            if (codes != null) {
                assertEquals(codes, slayCodes(e), (String) field(e, "name"));
                seen++;
            }
            assertTrue(((Set<?>) field(e, "brands")).size() <= 1);
        }
        assertEquals(4, seen);
    }

    private static List<String> slayCodes(EgoItem e) throws Exception {
        Set<Slay> slays = field(e, "slays");
        return slays.stream().map(Slay::getCode).toList();
    }

    private static List<String> brandCodes(EgoItem e) throws Exception {
        Set<Brand> brands = field(e, "brands");
        return brands.stream().map(Brand::getCode).toList();
    }

    /**
     * C's zeroed {@code struct ego_item} holds a zero {@code struct random} for each of the three
     * combat dice and for {@code time}, and the assembler starts them as a zero {@link Random} when
     * the line is absent, so a caller that rolls them need not guard.
     */
    @Test
    void omittedCombatAndTimeDiceAreAZeroRandomAsInC() throws Exception {
        EgoItem e = loadOne("no-dice.txt", "type:sword\n");

        for (String name : List.of("toHit", "toDam", "toAC", "time")) {
            Random dice = field(e, name);
            assertNotNull(dice, name);
            assertEquals(0, dice.getBase(), name);
            assertEquals(0, dice.getDice(), name);
            assertEquals(0, dice.getSides(), name);
            assertEquals(0, dice.getMBonus(), name);
        }
    }

    /**
     * On the shipped file no ego holds a {@code null} combat or time dice, and every one can be
     * copied.
     */
    @Test
    void realFileEgosHoldNoNullDiceAndAllCopy() throws Exception {
        ParseResult<EgoItem> result = new EgoItemReader().parseWithResults(REAL_FILE);

        for (EgoItem e : result.items()) {
            for (String name : List.of("toHit", "toDam", "toAC", "time"))
                assertNotNull(field(e, name), (String) field(e, "name") + " " + name);
            assertDoesNotThrow(e::copy, (String) field(e, "name"));
        }
    }

    /**
     * {@code parse_ego_type} and {@code parse_ego_item} push each kind on the head of
     * {@code poss_items}, so the list runs from the last kind added back to the first, and
     * {@code object_info_ego} takes the head as the example item. The whole list is the reverse of
     * the order the kinds were pushed: a later line sits in front of an earlier one whether it is
     * {@code type:} or {@code item:}, and one {@code type:} line's kinds run from the highest
     * {@code kidx} down.
     */
    @Test
    void eligibleKindsRunLastToFirstAsInC() throws Exception {
        EgoItem e = loadOne("poss-order.txt", "item:light:Lantern\ntype:sword\n");

        List<ObjectKind> expected = new ArrayList<>(ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).reversed());
        expected.add(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Lantern"));
        assertEquals(expected, field(e, "possItems"));
    }

    @Test
    void aSingleTypeLineRunsFromTheHighestKidxDown() throws Exception {
        EgoItem e = loadOne("poss-type.txt", "type:sword\n");

        assertEquals(ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).reversed(), field(e, "possItems"));
    }

    @Test
    void aLaterTypeLineSitsInFrontOfAnEarlierOne() throws Exception {
        EgoItem e = loadOne("poss-types.txt", "type:sword\ntype:hafted\n");

        List<ObjectKind> expected = new ArrayList<>(ObjectRegistry.lookupObjectKind(TValue.TV_HAFTED).reversed());
        expected.addAll(ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).reversed());
        assertEquals(expected, field(e, "possItems"));
    }

    @Test
    void anItemLineAfterATypeLineSitsAtTheHead() throws Exception {
        EgoItem e = loadOne("poss-type-item.txt", "type:sword\nitem:light:Lantern\n");

        List<ObjectKind> expected = new ArrayList<>();
        expected.add(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Lantern"));
        expected.addAll(ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).reversed());
        assertEquals(expected, field(e, "possItems"));
    }

    @Test
    void aLaterItemLineSitsInFrontOfAnEarlierOne() throws Exception {
        EgoItem e = loadOne("poss-items.txt", "item:light:Lantern\nitem:light:Wooden Torch\n");

        assertEquals(List.of(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Wooden Torch"),
                ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Lantern")), field(e, "possItems"));
    }

    @Test
    void mixedLinesInterleaveInReverseFileOrder() throws Exception {
        EgoItem e = loadOne("poss-mixed.txt",
                "type:sword\ntype:hafted\nitem:light:Lantern\nitem:light:Wooden Torch\ntype:polearm\nitem:light:Lantern\n");

        List<ObjectKind> expected = new ArrayList<>();
        expected.add(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Lantern"));
        expected.addAll(ObjectRegistry.lookupObjectKind(TValue.TV_POLEARM).reversed());
        expected.add(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Wooden Torch"));
        expected.add(ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Lantern"));
        expected.addAll(ObjectRegistry.lookupObjectKind(TValue.TV_HAFTED).reversed());
        expected.addAll(ObjectRegistry.lookupObjectKind(TValue.TV_SWORD).reversed());
        assertEquals(expected, field(e, "possItems"));
    }

    // ---- The table ----------------------------------------------------------------

    private static final String EXPECTED_TABLE = """
of Shadows|1000|10|40,10,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|1||||||LIGHT=1|LIGHT=-4+0d0M0,STEALTH=0+1d2M0|LIGHT=-4,STEALTH=0|||||0+0d0M0|0:0
of Brightness|2000|10|50,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|2|||||||LIGHT=1+0d0M0|LIGHT=1|||||0+0d0M0|0:0
(Everburning)|2500|10|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|1|NO_FUEL|TAKES_FUEL|||||||||||0+0d0M0|0:0
of True Sight|6000|10|10,20,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|1|PROT_BLIND,SEE_INVIS||||||||||||0+0d0M0|0:0
(Holy Avenger)|20000|30|10,15,127|255,255,255|0+1d6M0;0+1d6M0;0+1d4M0|44|BLESSED,PROT_FEAR,SEE_INVIS||RAND_SUSTAIN||||WIS=0+1d4M0|WIS=0|DEMON_3,EVIL_2,UNDEAD_3||||0+0d0M0|0:0
(Defender)|15000|25|10,10,80|255,255,255|0+1d4M0;0+1d4M0;0+1d8M0|44|FEATHER,FREE_ACT,REGEN,SEE_INVIS||RAND_SUSTAIN|ACID,COLD,ELEC,FIRE||ACID=1,COLD=1,ELEC=1,FIRE=1|STEALTH=0+1d4M0|STEALTH=0|||||0+0d0M0|0:0
(Blessed)|5000|20|20,1,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|BLESSED||RAND_POWER||||WIS=0+1d3M0|WIS=0|||||0+0d0M0|0:0
of Gondolin|25000|30|10,20,127|255,255,255|0+1d7M0;0+1d7M0;0+0d0M0|44|FREE_ACT,SEE_INVIS||RAND_POWER|ACID,FIRE||DARK=1|LIGHT=1+0d0M0|LIGHT=1|DEMON_3,DRAGON_3,ORC_3,TROLL_3||||0+0d0M0|0:0
of Westernesse|20000|20|10,10,70|255,255,255|0+1d5M0;0+1d5M0;0+0d0M0|44|FREE_ACT,SEE_INVIS||||||CON=0+1d2M0,DEX=0+1d2M0,STR=0+1d2M0|CON=1,DEX=1,STR=1|GIANT_3,ORC_3,TROLL_3||||0+0d0M0|0:0
of Extra Attacks|10000|20|10,10,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||BLOWS=0+1d2M0|BLOWS=0|||||0+0d0M0|0:0
of Fury|20000|30|2,50,127|255,255,255|0+1d10M0;0+1d10M0;0+0d0M0|0|AGGRAVATE,PROT_FEAR|||ACID,FIRE|||BLOWS=0+1d2M0,STR=1+1d2M2|BLOWS=1,STR=2|||||0+0d0M0|0:0
of Acid|5000|20|30,1,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44||||ACID||ACID=1||||ACID_3|||0+0d0M0|0:0
of Lightning|4500|20|30,1,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44||||ELEC||ELEC=1||||ELEC_3|||0+0d0M0|0:0
of Flame|3500|15|40,1,50|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44||||FIRE||FIRE=1||||FIRE_3|||0+0d0M0|0:0
of Frost|3000|15|40,1,50|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44||||COLD||COLD=1||||COLD_3|||0+0d0M0|0:0
of Venom|4000|15|60,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44||||||||||POIS_3|||0+0d0M0|0:0
of Slay Animal|3000|18|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||||ANIMAL_2||||0+0d0M0|0:0
of Slay Evil|3000|18|60,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||||EVIL_2||||0+0d0M0|0:0
of Slay Undead|3500|18|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|41|||||||||UNDEAD_3||||0+0d0M0|0:0
of Slay Demon|3500|14|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||||DEMON_3||||0+0d0M0|0:0
of Slay Orc|2500|10|150,1,20|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||||ORC_3||||0+0d0M0|0:0
of Slay Troll|2500|10|150,1,25|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||||TROLL_3||||0+0d0M0|0:0
of Slay Giant|2500|14|60,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||||GIANT_3||||0+0d0M0|0:0
of Slay Dragon|3500|18|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||||||||DRAGON_3||||0+0d0M0|0:0
of *Slay Animal*|6000|20|40,1,45|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||RAND_RES_POWER||||INT=0+1d2M0|INT=0|ANIMAL_2||||0+0d0M0|0:0
of *Slay Evil*|5000|20|15,10,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|BLESSED||RAND_RES_POWER||||WIS=0+1d2M0|WIS=0|EVIL_2||||0+0d0M0|0:0
of *Slay Undead*|8000|24|30,10,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|41|||RAND_RES_POWER||||WIS=0+1d2M0|WIS=0|UNDEAD_5||||0+0d0M0|0:0
of *Slay Demon*|8000|16|30,10,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||RAND_RES_POWER||||INT=0+1d2M0|INT=0|DEMON_5||||0+0d0M0|0:0
of *Slay Orc*|4000|14|60,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||RAND_RES_POWER||||DEX=0+1d2M0|DEX=0|ORC_3||||0+0d0M0|0:0
of *Slay Troll*|4000|14|60,1,45|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||RAND_RES_POWER||||STR=0+1d2M0|STR=0|TROLL_3||||0+0d0M0|0:0
of *Slay Giant*|4000|16|20,1,45|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||RAND_RES_POWER||||STR=0+1d2M0|STR=0|GIANT_3||||0+0d0M0|0:0
of *Slay Dragon*|8000|24|30,10,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|||RAND_RES_POWER||||CON=0+1d2M0|CON=0|DRAGON_5||||0+0d0M0|0:0
of Morgul|1|0|10,10,80|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|44|AGGRAVATE,DRAIN_EXP,HOLD_LIFE,SEE_INVIS||||||||UNDEAD_3|POIS_3|||0+0d0M0|0:0
of Accuracy|1000|10|100,5,70|15,255,0|0+1d15M0;0+1d5M0;0+0d0M0|5|||||||||||||0+0d0M0|72:6644
of Power|1000|10|100,5,70|255,15,0|0+1d5M0;0+1d15M0;0+0d0M0|5|||||||||||||0+0d0M0|72:6625
of Lothlórien|20000|30|5,20,127|255,255,255|0+1d10M0;0+1d10M0;0+0d0M0|2|FREE_ACT||RAND_POWER|ACID,FIRE|||DEX=1+1d2M2,MIGHT=0+1d2M0|DEX=2,MIGHT=1|||||0+0d0M0|0:0
of the Haradrim|20000|30|5,20,127|255,255,255|0+1d5M0;0+1d5M0;0+0d0M0|1||||ACID,FIRE|||MIGHT=1+0d0M0,SHOTS=0+2d3M0|MIGHT=1,SHOTS=2|||||0+0d0M0|0:0
of Extra Might|10000|20|20,15,100|255,255,255|0+1d5M0;0+1d10M0;0+0d0M0|5|||||||MIGHT=1+0d0M0|MIGHT=0|||||0+0d0M0|0:0
of Extra Shots|10000|20|10,15,100|255,255,255|0+1d10M0;0+1d5M0;0+0d0M0|5|||||||SHOTS=0+2d3M0|SHOTS=2|||||0+0d0M0|0:0
of Buckland|20000|25|5,20,127|255,255,255|0+1d8M0;0+1d8M0;0+0d0M0|1||||ACID,FIRE|||DEX=1+1d2M2,MIGHT=0+1d2M0,SHOTS=0+2d5M0|DEX=2,MIGHT=1,SHOTS=2|||||0+0d0M0|0:0
of the Nazgûl|0|0|10,10,80|255,255,255|0+1d10M0;0+1d10M0;0+0d0M0|5|DRAIN_EXP,SEE_INVIS||||||||||||0+0d0M0|0:0
of Slay Animal|20|10|80,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9|||||||||ANIMAL_2||||0+0d0M0|0:0
of Slay Evil|20|10|10,10,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9|||||||||EVIL_2||||0+0d0M0|0:0
of Slay Undead|25|10|15,5,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9|||||||||UNDEAD_3||||0+0d0M0|0:0
of Slay Demon|25|10|15,5,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9|||||||||DEMON_3||||0+0d0M0|0:0
of Acid|50|10|5,10,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9||||ACID||||||ACID_3|||0+0d0M0|0:0
of Lightning|45|10|5,10,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9||||ELEC||||||ELEC_3|||0+0d0M0|0:0
of Slay Giant|25|10|5,5,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9|||||||||GIANT_3||||0+0d0M0|0:0
of Slay Dragon|40|10|10,10,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9|||||||||DRAGON_3||||0+0d0M0|0:0
of Holy Might|60|20|2,30,127|255,255,255|0+1d10M0;0+1d10M0;0+0d0M0|5||||ACID,FIRE|||||DEMON_3,EVIL_2,UNDEAD_3||||0+0d0M0|0:0
of Venom|40|10|20,10,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9||||||||||POIS_3|||0+0d0M0|0:0
of Flame|35|10|10,10,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9||||FIRE||||||FIRE_3|||0+0d0M0|0:0
of Frost|30|10|10,10,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|9||||COLD||||||COLD_3|||0+0d0M0|0:0
of Wounding|20|5|15,15,127|255,255,255|3+1d5M0;3+1d5M0;0+0d0M0|9|||||||||||||0+0d0M0|73:6899
of Backbiting|0|0|0,10,80|255,255,0|-52+1d25M0;-52+1d25M0;0+0d0M0|9|||||||||||||0+0d0M0|0:0
of Digging|500|4|100,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|3|||||||TUNNEL=0+1d4M0|TUNNEL=1||ACID_3|||0+0d0M0|0:0
of Earthquakes|3000|8|10,10,127|255,255,255|0+1d10M0;0+1d10M0;0+0d0M0|3|IMPACT||||||STR=0+1d4M0,TUNNEL=0+1d6M0|STR=1,TUNNEL=1||ACID_3|||0+0d0M0|0:0
of Slow Descent|250|7|100,1,15|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6|FEATHER||||||||||||0+0d0M0|0:0
of Stealth|500|16|20,15,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|3|||||||STEALTH=0+1d3M0|STEALTH=0|||||0+0d0M0|0:0
of Free Action|1000|15|20,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6|FREE_ACT||||||||||||0+0d0M0|0:0
of Speed|100000|25|3,20,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6|||||||SPEED=2+0d0M8|SPEED=0|||||0+0d0M0|0:0
of Stability|5000|20|10,15,100|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6|FEATHER|||||NEXUS=1|||||||0+0d0M0|0:0
of Elvenkind|200000|30|3,60,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|2|FEATHER|||ACID,FIRE|||SPEED=4+0d0M5,STEALTH=0+1d4M0|SPEED=1,STEALTH=1|||||0+0d0M0|0:0
of Intelligence|500|13|100,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|SUST_INT||||||INT=0+1d2M0|INT=0|||||0+0d0M0|0:0
of Wisdom|500|13|100,1,40|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|SUST_WIS||||||WIS=0+1d2M0|WIS=0|||||0+0d0M0|0:0
of the Magi|7500|15|20,20,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|SUST_INT||RAND_POWER|ACID,COLD,ELEC,FIRE||ACID=1,COLD=1,ELEC=1,FIRE=1|INT=0+1d3M0|INT=0|||||0+0d0M0|0:0
of Might|7500|19|10,40,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|FREE_ACT,SUST_CON,SUST_DEX,SUST_STR|||ACID,COLD,ELEC,FIRE|||CON=0+1d3M0,DEX=0+1d3M0,STR=0+1d3M0|CON=1,DEX=1,STR=1|||||0+0d0M0|0:0
of Lordliness|7500|17|20,40,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|PROT_FEAR,SUST_WIS||RAND_POWER|ACID,COLD,ELEC,FIRE|||WIS=0+1d3M0|WIS=1|||||0+0d0M0|0:0
of Seeing|2000|8|50,10,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|PROT_BLIND,SEE_INVIS||||||SEARCH=0+1d5M0|SEARCH=0|||||0+0d0M0|0:0
of Infravision|500|11|100,1,20|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|||||||INFRA=0+1d5M0|INFRA=0|||||0+0d0M0|0:0
of Light|1000|6|50,5,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4||||||LIGHT=1|LIGHT=1+0d0M0|LIGHT=1|||||0+0d0M0|0:0
of Telepathy|50000|20|10,40,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|TELEPATHY||||||||||||0+0d0M0|0:0
of Regeneration|1500|10|20,1,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|REGEN||||||||||||0+0d0M0|0:0
of Serenity|4000|20|15,20,127|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|PROT_CONF,PROT_FEAR,PROT_STUN|||||SOUND=1|||||||0+0d0M0|0:0
of Night and Day|4000|18|15,10,80|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|PROT_BLIND,SEE_INVIS|||ACID||DARK=1,LIGHT=1|LIGHT=1+0d0M0|LIGHT=1|||||0+0d0M0|0:0
of Resist Acid|1000|16|100,1,30|255,0,0|0+0d0M0;0+0d0M0;0+0d0M0|11||||ACID||ACID=1|||||||0+0d0M0|0:0
of Resist Lightning|400|10|100,1,30|255,0,0|0+0d0M0;0+0d0M0;0+0d0M0|11||||ELEC||ELEC=1|||||||0+0d0M0|0:0
of Resist Fire|800|14|100,1,30|255,0,0|0+0d0M0;0+0d0M0;0+0d0M0|11||||FIRE||FIRE=1|||||||0+0d0M0|0:0
of Resist Cold|600|12|100,1,30|255,0,0|0+0d0M0;0+0d0M0;0+0d0M0|11||||COLD||COLD=1|||||||0+0d0M0|0:0
of Resistance|12500|20|50,10,100|255,0,0|0+0d0M0;0+0d0M0;0+1d10M0|17||||ACID,COLD,ELEC,FIRE||ACID=1,COLD=1,ELEC=1,FIRE=1|||||||0+0d0M0|0:0
of Elvenkind|15000|25|10,30,127|255,0,0|0+0d0M0;0+0d0M0;0+1d10M0|17|||RAND_HI_RES|ACID,COLD,ELEC,FIRE||ACID=1,COLD=1,ELEC=1,FIRE=1|STEALTH=0+1d2M0|STEALTH=0|||||0+0d0M0|0:0
of Permanence|30000|30|10,30,127|255,255,255|0+0d0M0;0+0d0M0;0+1d20M0|1|HOLD_LIFE,SUST_CON,SUST_DEX,SUST_INT,SUST_STR,SUST_WIS||RAND_HI_RES|ACID,COLD,ELEC,FIRE||ACID=1,COLD=1,ELEC=1,FIRE=1|||||||0+0d0M0|0:0
(Dwarven)|5000|18|20,20,127|255,0,0|0+0d0M0;0+0d0M0;0+1d15M0|12|FREE_ACT|||ACID,FIRE|||CON=0+1d2M0,INFRA=0+1d2M3,STR=0+1d2M0|CON=1,INFRA=1,STR=1|||||0+0d0M0|0:0
of Protection|1500|10|30,1,40|255,255,255|0+0d0M0;0+0d0M0;0+1d10M0|4||||ACID,COLD,ELEC,FIRE||SHARD=1|||||||0+0d0M0|0:0
of Stealth|500|10|60,1,70|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|4|||||||STEALTH=0+1d3M0|STEALTH=0|||||0+0d0M0|0:0
of Aman|4000|20|10,20,127|255,255,255|0+0d0M0;0+0d0M0;0+1d20M0|4|||RAND_HI_RES|ACID,COLD,ELEC,FIRE|||STEALTH=0+1d3M0|STEALTH=0|||||0+0d0M0|0:0
of the Magi|2000|15|10,30,127|255,255,255|0+0d0M0;0+0d0M0;0+1d4M0|4|SUST_INT||RAND_POWER|ACID|||INT=0+1d2M0,STEALTH=0+1d3M0|INT=1,STEALTH=1|||||0+0d0M0|0:0
of Free Action|1000|11|100,1,60|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|5|FREE_ACT||||||||||||0+0d0M0|0:0
of Slaying|1500|17|20,10,75|255,255,255|0+1d5M0;0+1d5M0;0+0d0M0|5|||||||||||||0+0d0M0|41:3800
of Agility|1000|14|10,20,50|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|5|||||||DEX=0+1d5M0|DEX=0|||||0+0d0M0|0:0
of Power|2500|22|5,30,127|255,255,255|0+1d5M0;0+1d5M0;0+0d0M0|5|||||||STR=0+1d5M0|STR=0|||||0+0d0M0|0:0
of Thievery|5000|22|5,40,127|255,255,255|0+1d8M0;0+1d3M0;0+0d0M0|2|FEATHER,FREE_ACT||||||DEX=1+0d0M4,SEARCH=1+1d2M3|DEX=1,SEARCH=2|||||0+0d0M0|0:0
of Combat|7000|22|5,50,127|255,255,255|0+1d5M0;0+1d8M0;0+0d0M0|3|AGGRAVATE||||||CON=0+1d2M0,STR=0+1d2M0|CON=1,STR=1|||||0+0d0M0|0:0
(Dwarven)|5000|20|20,40,127|255,255,255|1+0d0M3;1+0d0M3;0+1d5M0|1|FREE_ACT|||ACID,FIRE|||CON=0+1d2M0,STR=0+1d2M0|CON=1,STR=1|||||0+0d0M0|0:0
of Resist Acid|1000|16|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6||||ACID||ACID=1|||||||0+0d0M0|0:0
of Resist Lightning|400|10|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6||||ELEC||ELEC=1|||||||0+0d0M0|0:0
of Resist Fire|800|14|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6||||FIRE||FIRE=1|||||||0+0d0M0|0:0
of Resist Cold|600|12|100,1,30|255,255,255|0+0d0M0;0+0d0M0;0+0d0M0|6||||COLD||COLD=1|||||||0+0d0M0|0:0
of Resistance|12500|20|50,10,100|255,255,255|0+0d0M0;0+0d0M0;0+1d10M0|6||||ACID,COLD,ELEC,FIRE||ACID=1,COLD=1,ELEC=1,FIRE=1|||||||0+0d0M0|0:0
of Elvenkind|18000|25|10,30,127|255,255,255|0+0d0M0;0+0d0M0;0+1d10M0|6|||RAND_HI_RES|ACID,COLD,ELEC,FIRE||ACID=1,COLD=1,ELEC=1,FIRE=1|STEALTH=0+1d2M0|STEALTH=0|||||0+0d0M0|0:0
of Preservation|24000|25|5,40,127|255,255,255|0+0d0M0;0+0d0M0;0+1d20M0|6|HOLD_LIFE,SUST_CON,SUST_DEX,SUST_STR||RAND_HI_RES|ACID,COLD,ELEC,FIRE||DISEN=1|||||||0+0d0M0|0:0
of Craftsmanship|500|4|60,20,95|0,0,4|0+0d0M0;0+0d0M0;0+1d6M4|12|||||||||||||0+0d0M0|55:5318
of Stealth|500|16|10,20,100|255,0,0|0+0d0M0;0+0d0M0;0+0d0M0|12|||||||STEALTH=0+1d2M0|STEALTH=0|||||0+0d0M0|0:0
of Resistance|12500|10|5,40,100|255,0,0|0+0d0M0;0+0d0M0;0+1d10M0|5||||||ACID=1,COLD=1,ELEC=1,FIRE=1|||||||0+0d0M0|0:0
of Elvenkind|15000|25|3,50,127|255,255,255|0+0d0M0;0+0d0M0;0+1d10M0|5|||RAND_HI_RES|||ACID=1,COLD=1,ELEC=1,FIRE=1|STEALTH=0+1d2M0|STEALTH=0|||||0+0d0M0|0:0
(Dwarven)|5000|18|5,40,127|255,0,5|0+0d0M0;0+0d0M0;0+1d15M0|12|FREE_ACT||||||CON=0+1d2M0,INFRA=0+1d2M3,STR=0+1d2M0|CON=1,INFRA=1,STR=1|||||0+0d0M0|0:0
of Speed|100000|25|2,40,127|255,0,0|0+0d0M0;0+0d0M0;0+0d0M0|12|||||||SPEED=0+1d5M0|SPEED=0|||||0+0d0M0|0:0
""";
}
