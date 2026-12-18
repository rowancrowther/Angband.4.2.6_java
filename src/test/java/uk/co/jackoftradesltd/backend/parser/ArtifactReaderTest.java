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
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link ArtifactReader}: file text -> {@code ArtifactLexer}/
 * {@code ArtifactGrammar} -> {@link uk.co.jackoftradesltd.backend.parser.artifact.ArtifactParseRecord}
 * -> {@link uk.co.jackoftradesltd.backend.parser.artifact.ArtifactAssembler} -> {@link Artifact}.
 *
 * <p>The artifact assembler resolves four registries through {@link ObjectRegistry} — brands by code,
 * slays by code, curses by name and activations by name — so rather than run the whole heavy
 * {@code GameConstants.init()}, {@link #seed()} loads each dependency directly through its own reader
 * and injects it into the private static registries by reflection, restoring them afterwards so no
 * global state leaks into other suites.
 *
 * <p>The suite is the three tests that were asked for:
 * <ol>
 *   <li><b>The happy path</b> — the real {@code artifact.txt} loads all 138 artifacts with no
 *       errors (itself proof that every brand/slay/curse/activation cross-reference resolved),
 *       plus field-level checks on the Phial of Galadriel and on the two records that exercise
 *       the trickier legs: element resistances and a curse.</li>
 *   <li><b>Every reachable error site</b> — one artifact record per place the assembler can stop the
 *       load. Each is a hard stop ({@link DataFileParseException}), as C's parser ends the load on a
 *       parse error, so each site gets its own file.</li>
 *   <li><b>Fail-fast</b> — two bad flags on a single record, pinning that the load stops at the first
 *       rather than collecting both.</li>
 * </ol>
 *
 * <p><b>What is deliberately not tested:</b> the assembler guards every numeric field with a
 * {@code NumberFormatException} catch (to-hit, to-dam, AC, weight, cost, level, alloc, curse power,
 * value integers), but each of those is lexed as an integer token (ARTIFACT_INTEGER / ALLOC_INT /
 * DELIM_INTEGER / VALUES_INTEGER), so a non-numeric value is rejected by the <em>grammar</em> as a
 * hard syntax error and never reaches the {@code parseInt}. The malformed-{@code time:} guard is
 * unreachable for the same reason — {@code time:} only accepts SIMPLE_DICE_STRING or
 * ARTIFACT_INTEGER, both of which {@link Random#parseStr} accepts. Those catches are defensive and
 * cannot be exercised through a data file.
 *
 * <p>The older assertions here read {@link Artifact}'s private fields reflectively via {@link #field};
 * the tests added on 261017 use its getters.
 *
 * <p>The second half pins the reader's own contract against {@code artifact_parser} in
 * {@code obj-init.c}: a missing file, the list in file order with every field of the 138 shipped
 * artifacts worked out from the upstream {@code artifact.txt} by a separate parser (the table at the
 * foot of the class), which repeated directives overwrite and which accumulate, the error cases C
 * shares, and each place the grammar or assembler differs from C. The differences are written up in
 * {@code docs/grammar_issues.md} and {@code docs/Assembler_Issues.md}.
 *
 * <p>Class ArtifactReaderTest coded before 261017, reader-contract tests added and commented in full
 * on 261017.
 *
 * @author Rowan Crowther
 */
class ArtifactReaderTest {

    private static final String ARTIFACT_FILE = "lib/gamedata/artifact.txt";
    private static final String PAIN_FILE = "lib/gamedata/pain.txt";
    private static final String BASE_FILE = "lib/gamedata/monster_base.txt";
    private static final String SUMMON_FILE = "lib/gamedata/summon.txt";
    private static final String SLAY_FILE = "lib/gamedata/slay.txt";
    private static final String BRAND_FILE = "lib/gamedata/brand.txt";
    private static final String OBJECT_BASE_FILE = "lib/gamedata/object_base.txt";
    private static final String OBJECT_FILE = "lib/gamedata/object.txt";
    private static final String SHAPE_FILE = "lib/gamedata/shape.txt";
    private static final String CURSE_FILE = "lib/gamedata/curse.txt";
    private static final String ACTIVATION_FILE = "lib/gamedata/activation.txt";

    /**
     * The size of the kind table after object.txt alone, i.e. the value {@code objectBaseKindMax}
     * takes in a real load. Every kind at or above this index is one the artifact assembler
     * synthesised.
     */
    private static final int ORDINARY_KIND_MAX = 375;

    /**
     * The 14 artifacts whose {@code base-object:} sval does not resolve against object.txt, and so
     * must have a kind minted for them. Exactly the 14 records carrying a {@code graphics:} line.
     */
    private static final int SYNTHESISED_KINDS = 14;

    private static Object savedPains, savedBases, savedSummons, savedSlays,
            savedBrands, savedObjectBases, savedCurses, savedActivations,
            savedObjectKinds, savedKindsByTvalSval, savedObjectBaseKindMax, savedPlayerShapes;

    /**
     * The one shared load of the real file; the happy-path test asserts against this.
     */
    private static ParseResult<Artifact> result;

    @TempDir
    Path tempDir;

    /**
     * Seeds the registries the artifact assembler resolves against, then loads the real
     * {@code artifact.txt} once for the happy-path test.
     */
    @BeforeAll
    static void seed() throws Exception {
        // Dependency order: pains <- bases <- summons/slays; object bases + summons <- curses.
        savedPains = setStatic("monsterPains", new PainReader().parse(PAIN_FILE));
        savedBases = setStatic("monsterBases", new MonsterBaseReader().parse(BASE_FILE));
        savedSummons = setStatic("summons", new SummonReader().parse(SUMMON_FILE));
        savedSlays = setStatic("slays", new SlayReader().parse(SLAY_FILE));
        savedBrands = setStatic("brands", new BrandReader().parse(BRAND_FILE));
        savedObjectBases = setStatic("objectBases", new ObjectBaseReader().parse(OBJECT_BASE_FILE));
        savedCurses = setStatic("curses", new CurseReader().parse(CURSE_FILE));
        savedActivations = setStatic("activations", new ActivationReader().parse(ACTIVATION_FILE));

        // object.txt's effects include EST_SHAPECHANGE, whose subtype resolves against playerShapes.
        savedPlayerShapes = setStatic("playerShapes", new ShapeReader().parse(SHAPE_FILE));

        // The assembler resolves each base-object: against the kind table and mints a kind when the
        // sval does not resolve, so object.txt has to be loaded and registered exactly as
        // GameConstants.loadItemObjects() does it -- addObjectKind is what allocates the sval and
        // the kind index the synthesis path then gates on.
        savedObjectKinds = setStatic("objectKinds", new ArrayList<ObjectKind>());
        savedKindsByTvalSval = setStatic("kindsByTvalSval", new HashMap<TValue, Map<Integer, ObjectKind>>());
        for (ObjectKind kind : new ItemObjectReader().parse(OBJECT_FILE)) {
            ObjectRegistry.addObjectKind(kind);
        }
        savedObjectBaseKindMax = setStatic("objectBaseKindMax", ObjectRegistry.getObjectKindCount());

        result = new ArtifactReader().parseWithResults(ARTIFACT_FILE);
    }

    /**
     * Restores the registries mutated by {@link #seed()} so the shared static state on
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
        setStatic("activations", savedActivations);
        setStatic("objectKinds", savedObjectKinds);
        setStatic("kindsByTvalSval", savedKindsByTvalSval);
        setStatic("objectBaseKindMax", savedObjectBaseKindMax);
        setStatic("playerShapes", savedPlayerShapes);
    }

    // ---- fixture + reflection helpers ------------------------------------

    /**
     * Writes {@code content} to a temp file and drives it through the reader.
     */
    private ParseResult<Artifact> load(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return new ArtifactReader().parseWithResults(file.toString());
    }


    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) throws Exception {
        Field f = Artifact.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(target);
    }

    /**
     * As {@link #field}, but for {@link ObjectKind} — which exposes no {@code getTime()}.
     */
    @SuppressWarnings("unchecked")
    private static <T> T kindField(ObjectKind target, String name) throws Exception {
        Field f = ObjectKind.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(target);
    }

    private static Artifact byName(String name) throws Exception {
        for (Artifact a : result.items()) {
            if (name.equals(field(a, "name"))) return a;
        }
        return null;
    }

    // =====================================================================
    // (1) HAPPY PATH
    // =====================================================================

    @Test
    void theRealFileLoadsAll138ArtifactsWithNoErrorsAndTheirFieldsAreCorrect() throws Exception {
        // A clean load is the end-to-end proof: any unresolved brand, slay or curse would have
        // stopped the load with a DataFileParseException.
        assertEquals(138, result.items().size());

        // ---- the Phial of Galadriel: the first record, and a full spread of field types ----
        Artifact phial = byName("of Galadriel");
        assertNotNull(phial);

        assertSame(TValue.TV_LIGHT, field(phial, "tValue"));   // base-object:light:Phial
        assertEquals("Phial", field(phial, "sValue"));
        assertEquals(5, (int) field(phial, "level"));          // level:5
        assertEquals(10, (int) field(phial, "weight"));        // weight:10
        assertEquals(10000, (int) field(phial, "cost"));       // cost:10000
        assertEquals(40, (int) field(phial, "allocProb"));     // alloc:40:5 to 100
        assertEquals(5, (int) field(phial, "allocMin"));
        assertEquals(100, (int) field(phial, "allocMax"));
        assertEquals(1, (int) field(phial, "damageDice"));     // attack:1d1:0:0
        assertEquals(1, (int) field(phial, "damageSides"));
        assertEquals(0, (int) field(phial, "toHit"));
        assertEquals(0, (int) field(phial, "toDam"));
        assertEquals(0, (int) field(phial, "ac"));             // armor:0:0
        assertEquals(0, (int) field(phial, "toAC"));

        Flag<ObjectFlag> flags = field(phial, "flags");        // flags:NO_FUEL
        assertTrue(flags.has(ObjectFlag.OF_NO_FUEL));

        Map<ObjectModifier, Integer> modifiers = field(phial, "modifiers");  // values:LIGHT[4]
        assertEquals(4, (int) modifiers.get(ObjectModifier.OM_LIGHT));

        // act:/time: on a SPECIAL light are a property of the base object, not the artifact:
        // C's parse_artifact_act/_time write k-> instead of a-> when tval is TV_LIGHT and the kind
        // was synthesised (obj-init.c, parse_artifact_act and parse_artifact_time). It is either/or, so the artifact keeps no
        // activation and a zero time, which is what C's zeroed record holds.
        assertNull(field(phial, "activation"), "special light: activation belongs to the kind");
        assertEquals("0+0d0", dice(field(phial, "time")), "special light: time belongs to the kind, the artifact keeps a zero");

        ObjectKind phialKind = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Phial");
        assertNotNull(phialKind, "the Phial's kind is synthesised, so lookup by sval name finds it");
        assertEquals(1, phialKind.getActivations().size());
        assertEquals("ILLUMINATION", phialKind.getActivations().get(0).getName());
        assertNotNull(kindField(phialKind, "time"), "time:10+d10 parsed to a Random on the kind");

        assertTrue(((String) field(phial, "text"))
                .contains("light of Eärendil's Star"));   // desc: accumulates

        // ---- Angrist: the brand/slay leg resolved against the seeded registries ----
        Artifact angrist = byName("'Angrist'");
        assertNotNull(angrist);
        Set<Brand> brands = field(angrist, "brands");          // brand:ACID_3
        Set<Slay> slays = field(angrist, "slays");             // slay:EVIL_2 / TROLL_3 / ORC_3
        assertEquals(1, brands.size());
        assertTrue(brands.stream().anyMatch(b -> b.getCode().equals("ACID_3")));
        assertEquals(3, slays.size());

        // ---- Calris: the two legs the port most recently fixed — RES_* element info, and a
        // curse whose power lexes as an integer rather than a string.
        Artifact calris = byName("'Calris'");
        assertNotNull(calris);

        // values:CON[5] | RES_DISEN[1] -> the two-family split: CON to modifiers, RES_ to el_info.
        Map<ObjectModifier, Integer> calrisMods = field(calris, "modifiers");
        assertEquals(5, (int) calrisMods.get(ObjectModifier.OM_CON));
        Map<ElementEnum, ElementInfo> elInfo = field(calris, "elInfo");
        assertNotNull(elInfo.get(ElementEnum.ELEM_DISEN));
        assertEquals(1, elInfo.get(ElementEnum.ELEM_DISEN).getResLevel());
        assertFalse(calrisMods.containsKey(ObjectModifier.OM_CON) && elInfo.isEmpty());

        // curse:air swing:30 -- the one curse line in the file. C keeps `int *curses` indexed by
        // curse holding the power (obj-init.c, parse_artifact_curse); the port keys by Curse and carries the
        // power in the entry's CurseData, whose timeout stays 0 until the item is in the world.
        Map<Curse, CurseData> curses = field(calris, "curses");
        assertEquals(1, curses.size());
        Curse curse = curses.keySet().iterator().next();
        assertEquals("air swing", curse.getName());
        assertEquals(30, curses.get(curse).getPower());
        assertEquals(0, curses.get(curse).getTimeout(), "timeout is runtime-only");
    }

    // =====================================================================
    // (1a) EVERY ARTIFACT IGNORES THE BASE ELEMENTS
    // =====================================================================

    /**
     * C's parse_artifact_name ends by setting EL_INFO_IGNORE across ELEM_BASE_MIN..ELEM_HIGH_MIN
     * (obj-init.c, parse_artifact_name) — an exclusive range that is exactly ACID/ELEC/FIRE/COLD
     * (object.h), poison excluded. Artifacts cannot be burnt, frozen, melted or shocked away.
     *
     * <p>The port filters on {@link ElementEnum#isBase()} rather than the C index range, which is
     * necessary as well as tidier: the port's enum has ELEM_NONE at ordinal 0 where C's ELEM_ACID is
     * 0, so a literal index port would be off by one.
     *
     * <p>The Phial has no base element in its values: line, so all four entries here exist only
     * because of that sweep.
     */
    @Test
    void everyArtifactIgnoresTheFourBaseElements() throws Exception {
        Artifact phial = byName("of Galadriel");
        assertNotNull(phial);
        Map<ElementEnum, ElementInfo> elInfo = field(phial, "elInfo");

        for (ElementEnum e : ElementEnum.values()) {
            if (!e.isBase()) continue;
            ElementInfo info = elInfo.get(e);
            assertNotNull(info, () -> e + " must have an el_info entry");
            assertTrue(info.getFlags().has(ElementInfoEnum.EL_INFO_IGNORE),
                    () -> e + " must be ignored");
        }

        // The range is exclusive of ELEM_POIS: poison is a "high" element, never swept.
        assertNull(elInfo.get(ElementEnum.ELEM_POIS), "POIS is not a base element");
    }

    /**
     * The merge case, and the reason the sweep must use computeIfAbsent rather than overwrite: C
     * ORs the ignore flag into the same el_info[] slot the values: line writes its resist level to.
     * Angrist declares values:DEX[4] | RES_ACID[1] | RES_DARK[1] (artifact.txt:189), so ACID must
     * carry BOTH a res level and the ignore flag on one entry, while DARK — not a base element —
     * gets its res level and no flag.
     */
    @Test
    void aBaseElementResistMergesWithTheIgnoreSweepRatherThanReplacingIt() throws Exception {
        Artifact angrist = byName("'Angrist'");
        assertNotNull(angrist);
        Map<ElementEnum, ElementInfo> elInfo = field(angrist, "elInfo");

        ElementInfo acid = elInfo.get(ElementEnum.ELEM_ACID);
        assertNotNull(acid);
        assertEquals(1, acid.getResLevel(), "RES_ACID[1] survives the sweep");
        assertTrue(acid.getFlags().has(ElementInfoEnum.EL_INFO_IGNORE), "and is still ignored");

        ElementInfo dark = elInfo.get(ElementEnum.ELEM_DARK);
        assertNotNull(dark);
        assertEquals(1, dark.getResLevel());
        assertFalse(dark.getFlags().has(ElementInfoEnum.EL_INFO_IGNORE),
                "DARK is not a base element, so the sweep must not touch it");
    }

    // =====================================================================
    // (1b) SPECIAL-ARTIFACT KIND SYNTHESIS
    // =====================================================================

    /**
     * C's write_dummy_object_record (obj-init.c) mints an object kind for an artifact whose
     * base-object sval does not resolve; detection is not a flag but the lookup_sval failure itself
     * (parse_artifact_base_object). In artifact.txt that is exactly the 14 records carrying a graphics: line — 3
     * lights, 6 rings, 5 amulets — so the kind table must grow by 14 and no more.
     *
     * <p>A clean 138-artifact load cannot see any of this: it passes whether synthesis mints 14
     * kinds or 138.
     */
    @Test
    void exactlyTheFourteenUnresolvableBaseObjectsGetASynthesisedKind() {
        assertEquals(ORDINARY_KIND_MAX, ObjectRegistry.getObjectBaseKindMax(),
                "object.txt's own kind count, i.e. C's ordinary_kind_max");

        List<ObjectKind> synthesised = ObjectRegistry.getObjectKinds().stream()
                .filter(k -> k.getKindIndex() >= ORDINARY_KIND_MAX)
                .toList();

        assertEquals(SYNTHESISED_KINDS, synthesised.size(),
                () -> "synthesised: " + synthesised.stream().map(ObjectKind::getName).toList());
        assertEquals(ORDINARY_KIND_MAX + SYNTHESISED_KINDS, ObjectRegistry.getObjectKindCount());

        // kf_on(dummy->kind_flags, KF_INSTA_ART) -- obj-init.c, write_dummy_object_record.
        for (ObjectKind k : synthesised) {
            assertTrue(k.getKindFlags().has(ObjectKindFlag.KF_INSTA_ART),
                    () -> k.getName() + " must be INSTA_ART");
        }
    }

    /**
     * The Phial is the fully-worked case: an unresolvable sval, so its kind is minted, named from
     * the <em>sval</em> not the artifact name (strnfmt("& %s~", name), obj-init.c — the artifact
     * is only "of Galadriel"), given the artifact's weight/cost, and its graphics: line
     * overrides the '*'/red default. Its level is 0, not the artifact's 5: write_dummy_object_record
     * copies art->level while base-object: is being read, and level: comes later in the record.
     */
    @Test
    void thePhialsSynthesisedKindTakesItsNameFromTheSvalAndItsFieldsFromTheArtifact() throws Exception {
        ObjectKind phial = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Phial");
        assertNotNull(phial);

        assertEquals("& Phial~", phial.getName(), "templated from the base-object sval, not the artifact");
        assertEquals("Phial", phial.getsValueName(), "what lookupObjectKind(tval, sval) matches on");
        assertTrue(phial.getKindIndex() >= ORDINARY_KIND_MAX, "synthesised kinds sit above ordinary_kind_max");
        assertTrue(phial.getKindFlags().has(ObjectKindFlag.KF_INSTA_ART));
        assertEquals(TValue.TV_LIGHT, phial.gettValue());
        assertEquals(0, (int) kindField(phial, "level"));      // level:5 follows base-object:, so C's dummy kind keeps 0
        assertEquals(10, (int) kindField(phial, "weight"));    // weight:10 -- copied: kidx >= max
        assertEquals(10000, (int) kindField(phial, "cost"));   // cost:10000

        // graphics:~:y -- gates on kf_has(KF_INSTA_ART) (obj-init.c, parse_artifact_graphics), overriding '*'/red.
        AngbandDisplayCharacter glyph = kindField(phial, "character");
        assertEquals('~', glyph.getNarrowCharacter());
    }

    /**
     * Grond is the trap the two gates exist to avoid. Its base-object (hafted:Mighty Hammer) DOES
     * resolve, and object.txt:5287 declares INSTA_ART on it — so it is INSTA_ART yet NOT synthesised,
     * and sits below ordinary_kind_max. weight:/cost: gate on kidx (obj-init.c, parse_artifact_weight and parse_artifact_cost), not on
     * the flag, so Grond's artifact weight:1000/cost:500000 must NOT reach the shared kind, which
     * keeps object.txt's weight:200/cost:1000. Collapsing the two gates clobbers it silently.
     */
    @Test
    void grondIsInstaArtButNotSynthesisedSoItsKindKeepsObjectTxtsWeightAndCost() throws Exception {
        ObjectKind hammer = ObjectRegistry.lookupObjectKind(TValue.TV_HAFTED, "Mighty Hammer");
        assertNotNull(hammer);

        assertTrue(hammer.getKindFlags().has(ObjectKindFlag.KF_INSTA_ART), "declared in object.txt");
        assertTrue(hammer.getKindIndex() < ORDINARY_KIND_MAX, "an ordinary kind, not synthesised");
        assertEquals(200, (int) kindField(hammer, "weight"), "object.txt's weight, NOT the artifact's 1000");
        assertEquals(1000, (int) kindField(hammer, "cost"), "object.txt's cost, NOT the artifact's 500000");
    }

    // =====================================================================
    // (2) EVERY REACHABLE ERROR SITE, IN ONE FILE
    // =====================================================================

    /**
     * Loads {@code content} and insists it stops with a {@link DataFileParseException} whose message
     * names {@code fragment}.
     */
    private void assertStops(String fileName, String content, String fragment) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load(fileName, content),
                fileName + " should have stopped the load");
        assertTrue(e.getMessage().contains(fragment), () -> "expected '" + fragment + "' in: " + e.getMessage());
    }

    @Test
    void everyReachableErrorSiteStopsTheLoadAndNamesTheOffendingValue() {
        // One record per place the assembler can stop the load. Each stops at once, so each needs its
        // own file; every file is valid to the grammar, so the stop is the assembler's.
        assertStops("bad-tval.txt", "name:BadTval\nbase-object:notatval:Thing\n",
                "unknown base-obj tvalue: notatval");
        assertStops("bad-flag.txt", "name:BadFlag\nflags:NOTAFLAG\n",
                "unknown ignore/hates flag: NOTAFLAG");
        assertStops("bad-modifier.txt", "name:BadModifier\nvalues:NOTAMOD[1]\n",
                "unknown modifier/element name: NOTAMOD");
        // RES_ is stripped for the ELEM_ lookup, but the message echoes the name as the file wrote it.
        assertStops("bad-element.txt", "name:BadElement\nvalues:RES_NOTANELEM[1]\n",
                "unknown modifier/element name: RES_NOTANELEM");
        assertStops("bad-brand.txt", "name:BadBrand\nbrand:NOTABRAND\n",
                "unknown brand: NOTABRAND");
        assertStops("bad-slay.txt", "name:BadSlay\nslay:NOTASLAY\n",
                "unknown slay: NOTASLAY");
        assertStops("bad-curse.txt", "name:BadCurse\ncurse:notacurse:10\n",
                "unknown curse: notacurse");
    }

    // =====================================================================
    // (3) FAIL-FAST
    // =====================================================================

    @Test
    void twoBadFlagsOnOneArtifactStopAtTheFirst() {
        // The flag loop throws on the first bad flag, so the second is never reached.
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                load("two-bad-flags.txt", "name:DoublyBad\nflags:NOTAFLAG | ALSONOTAFLAG\n"));

        assertTrue(e.getMessage().contains("unknown ignore/hates flag: NOTAFLAG"), e::getMessage);
        assertFalse(e.getMessage().contains("ALSONOTAFLAG"), e::getMessage);
    }

    // =====================================================================
    // (4) THE READER'S OWN CONTRACT AGAINST artifact_parser IN obj-init.c
    // =====================================================================

    /**
     * The minimal {@code base-object:} line the contract tests use: an ordinary kind in
     * {@code object.txt}, so no kind is minted and the registry is left as {@link #seed()} made it.
     */
    private static final String BASE = "base-object:sword:Dagger\n";

    /**
     * The two artifacts whose {@code desc:} text this repository's {@code artifact.txt} gives without
     * the colon the upstream file has ("war-cry: ", "echo: "), one character shorter than the table's
     * length, which is the upstream one.
     */
    private static final Set<String> SHIPPED_COPY_DROPS_A_COLON = Set.of("of Húrin", "of Tuor");

    private static List<String> names(ParseResult<Artifact> r) {
        return r.items().stream().map(Artifact::getName).toList();
    }

    /**
     * A grammar or lexer error: the load stops with a {@link ParseCancellationException}.
     *
     * <p>Function assertHardError coded before 261104, rewritten on 261104 for the removal of the
     * soft-error path.
     */
    private void assertHardError(String fileName, String content) {
        assertThrows(ParseCancellationException.class, () -> load(fileName, content));
    }

    /**
     * Loads one artifact named X on the Dagger kind with {@code body} after its base line, and
     * insists on a clean result.
     */
    private Artifact loadClean(String fileName, String body) throws IOException {
        ParseResult<Artifact> r = load(fileName, "name:X\n" + BASE + body);
        assertEquals(1, r.items().size());
        return r.items().get(0);
    }

    private static String flagNames(Artifact a) {
        return Arrays.stream(ObjectFlag.values()).filter(f -> a.getFlags().has(f))
                .map(f -> f.name().substring(3)).sorted().collect(Collectors.joining(","));
    }

    private static String valueList(Artifact a) {
        List<String> values = new ArrayList<>();
        a.getModifiers().forEach((m, v) -> values.add(m.name().substring(3) + "=" + v));
        a.getElInfo().forEach((e, info) -> {
            if (info.getResLevel() != 0) values.add("RES_" + e.name().substring(5) + "=" + info.getResLevel());
        });
        Collections.sort(values);
        return String.join(",", values);
    }

    private static String dice(Random r) {
        return r == null ? "" : r.getBase() + "+" + r.getDice() + "d" + r.getSides();
    }

    /**
     * The artifact's damage dice as {@code NdS}, from C's {@code dd} and {@code ds}.
     *
     * <p>Function damage coded on 261112, commented in full on 261112.
     */
    private static String damage(Artifact a) {
        return a.getDamageDice() + "d" + a.getDamageSides();
    }

    @Test
    void aMissingFileIsAnIOExceptionWhereCQuits() {
        // parse_file_quit_not_found calls quit() on a file that cannot be opened; here it surfaces
        // as an exception for the caller to treat as fatal.
        String missing = tempDir.resolve("absent.txt").toString();
        assertThrows(IOException.class, () -> new ArtifactReader().parseWithResults(missing));
        assertThrows(IOException.class, () -> new ArtifactReader().parse(missing));
    }

    @Test
    void parseReturnsTheSameArtifactsAsParseWithResultsInFileOrder() throws Exception {
        List<Artifact> viaParse = new ArtifactReader().parse(ARTIFACT_FILE);

        assertEquals(138, viaParse.size());
        assertEquals("of Galadriel", viaParse.get(0).getName());
        assertEquals("of Morgoth", viaParse.get(137).getName());
        for (int i = 0; i < viaParse.size(); i++) {
            assertEquals(result.items().get(i).getName(), viaParse.get(i).getName(), "record " + i);
        }
    }

    /**
     * A syntax error is thrown from both entry points: {@code parse} no longer hides it as an
     * empty list.
     *
     * <p>Function bothEntryPointsThrowOnASyntaxError coded on 261104, commented in full on 261104.
     * It replaces parseHidesASyntaxErrorAsAnEmptyListWhereParseWithResultsReportsIt.
     */
    @Test
    void bothEntryPointsThrowOnASyntaxError() throws IOException {
        Path file = tempDir.resolve("unknown-directive.txt");
        Files.writeString(file, "name:X\n" + BASE + "foo:bar\n");

        assertThrows(ParseCancellationException.class, () -> new ArtifactReader().parse(file.toString()));
        assertThrows(ParseCancellationException.class, () -> new ArtifactReader().parseWithResults(file.toString()));
    }

    /**
     * The shipped file has no {@code record-count:} header, as upstream {@code artifact.txt} has
     * none, and holds the 138 {@code name:} records C's file does.
     *
     * <p>Function theShippedFileHasNoHeaderAndTheUpstreamRecordCount coded on 261104, commented in
     * full on 261104. It replaces theShippedFileDeclaresItsRecordCountAndAMiscountKeepsTheRecords.
     */
    @Test
    void theShippedFileHasNoHeaderAndTheUpstreamRecordCount() throws IOException {
        List<String> lines = Files.readAllLines(Path.of(ARTIFACT_FILE));
        assertEquals(0, lines.stream().filter(l -> l.startsWith("record-count:")).count());
        assertEquals(138, lines.stream().filter(l -> l.startsWith("name:")).count());
    }

    /**
     * Every artifact of the shipped file, in file order, against a table worked out from the upstream
     * {@code artifact.txt} with a separate parser following the {@code parse_artifact_*} handlers in
     * {@code obj-init.c}: scalars take the last line, {@code flags:} and {@code values:} accumulate
     * through {@code strtok} on {@code " |"}, {@code msg:} and {@code desc:} append with no separator,
     * and the {@code RES_} entries of {@code values:} go to {@code el_info}. The columns are name,
     * tval, sval, level, weight, cost, alloc chance, alloc min, alloc max, attack dice, to-hit,
     * to-dam, AC, to-AC, flags, values, brands, slays, curses, activation, time as base+dice d sides,
     * message, length of the description, glyph and colour letter. A special light keeps its
     * activation and time on its kind, as {@code parse_artifact_act} and {@code parse_artifact_time}
     * put them there, so those two columns are read from the kind for the three of them.
     */
    @Test
    void theShippedFileMatchesTheTableWorkedOutFromTheUpstreamFile() throws Exception {
        List<String> rows = EXPECTED_TABLE.lines().toList();
        Map<String, String> colours = Map.of("y", "COLOUR_YELLOW", "d", "COLOUR_DARK",
                "g", "COLOUR_GREEN", "w", "COLOUR_WHITE");

        assertEquals(138, rows.size());
        assertEquals(rows.size(), result.items().size());
        for (int i = 0; i < rows.size(); i++) {
            String[] c = rows.get(i).split("\\|", -1);
            assertEquals(25, c.length, rows.get(i));
            Artifact a = result.items().get(i);
            String who = "#" + i + " " + c[0] + ": ";

            assertEquals(c[0], a.getName(), who + "name");
            assertSame(TValue.valueOf(c[1]), a.gettValue(), who + "tval");
            assertEquals(c[2], a.getsValue(), who + "sval");
            assertEquals(Integer.parseInt(c[3]), a.getLevel(), who + "level");
            assertEquals(Integer.parseInt(c[4]), a.getWeight(), who + "weight");
            assertEquals(Integer.parseInt(c[5]), a.getCost(), who + "cost");
            assertEquals(Integer.parseInt(c[6]), a.getAllocProb(), who + "alloc chance");
            assertEquals(Integer.parseInt(c[7]), a.getAllocMin(), who + "alloc min");
            assertEquals(Integer.parseInt(c[8]), a.getAllocMax(), who + "alloc max");
            // No attack: line leaves dd and ds at 0, as in C.
            assertEquals(c[9].isEmpty() ? "0d0" : c[9], damage(a), who + "attack dice");
            assertEquals(Integer.parseInt(c[10]), a.getToHit(), who + "to-hit");
            assertEquals(Integer.parseInt(c[11]), a.getToDam(), who + "to-dam");
            assertEquals(Integer.parseInt(c[12]), a.getAc(), who + "AC");
            assertEquals(Integer.parseInt(c[13]), a.getToAC(), who + "to-AC");
            assertEquals(c[14], flagNames(a), who + "flags");
            assertEquals(c[15], valueList(a), who + "values");
            assertEquals(c[16], a.getBrands().stream().map(Brand::getCode).sorted()
                    .collect(Collectors.joining(",")), who + "brands");
            assertEquals(c[17], a.getSlays().stream().map(Slay::getCode).sorted()
                    .collect(Collectors.joining(",")), who + "slays");
            assertEquals(c[18], a.getCurses().entrySet().stream()
                    .map(e -> e.getKey().getName() + "=" + e.getValue().getPower()).sorted()
                    .collect(Collectors.joining(",")), who + "curses");

            ObjectKind kind = ObjectRegistry.lookupObjectKind(a.gettValue(), a.getsValue());
            assertNotNull(kind, who + "kind");
            if (a.gettValue() == TValue.TV_LIGHT && !c[23].isEmpty()) {
                assertNull(a.getActivation(), who + "a special light's activation is the kind's");
                assertEquals("0+0d0", dice(a.getTime()), who + "a special light's time is the kind's, the artifact keeps a zero");
                assertEquals(c[19], kind.getActivations().get(0).getName(), who + "kind activation");
                assertEquals(c[20], dice(kindField(kind, "time")), who + "kind time");
            } else {
                assertEquals(c[19], a.getActivation() == null ? "" : a.getActivation().getName(), who + "activation");
                // An artifact with no time: line keeps the zero random of C's zeroed record.
                assertEquals(c[20].isEmpty() ? "0+0d0" : c[20], dice(a.getTime()), who + "time");
            }
            // An artifact with no msg: line keeps C's NULL alt_msg.
            assertEquals(c[21].isEmpty() ? null : c[21], a.getActivationMessage(), who + "message");
            int length = Integer.parseInt(c[22]) - (SHIPPED_COPY_DROPS_A_COLON.contains(c[0]) ? 1 : 0);
            assertEquals(length, a.getText().length(), who + "description length");
            if (!c[23].isEmpty()) {
                assertEquals(c[23].charAt(0), kind.getCharacter().getNarrowCharacter(), who + "glyph");
                assertEquals(colours.get(c[24]), kind.getCharacter().getAttributeColour().name(), who + "colour");
            }
        }
    }

    @Test
    void theDescriptionLinesOfAnArtifactAreJoinedWithNoSeparator() {
        // desc: lines are appended as written; the second line's leading space is the only gap.
        assertEquals("A small crystal phial containing the light of Eärendil's Star.  "
                        + "Its light is imperishable, and near it darkness cannot endure.",
                byNameOrFail("of Galadriel").getText());
    }

    @Test
    void anActivationMessageIsReadFromMsgLines() {
        assertEquals("Your {kind} grow{s} magical spikes...", byNameOrFail("of Fingolfin").getActivationMessage());
        assertEquals("{name} glows deep red...", byNameOrFail("'Narya'").getActivationMessage());
    }

    private static Artifact byNameOrFail(String name) {
        return result.items().stream().filter(a -> name.equals(a.getName())).findFirst().orElseThrow();
    }

    // ---- List order and numbering ----------------------------------------

    /**
     * C numbers by place in the file, and a parse error there ends the load, so a bad record means no
     * list at all and no later artifact is read.
     */
    @Test
    void aBadRecordEndsTheLoadSoNoListComesBack() {
        assertStops("skip.txt", "name:A\n" + BASE + "name:Bad\n" + BASE + "flags:NOTAFLAG\n" + "name:C\n" + BASE,
                "unknown ignore/hates flag: NOTAFLAG");
    }

    @Test
    void twoRecordsWithTheSameNameBothLoad() throws IOException {
        // parse_artifact_name allocates a new record each time and checks nothing against the others.
        ParseResult<Artifact> r = load("dupes.txt", "name:A\n" + BASE + "level:1\n" + "name:A\n" + BASE + "level:3\n");

        assertEquals(List.of("A", "A"), names(r));
        assertEquals(1, r.items().get(0).getLevel());
        assertEquals(3, r.items().get(1).getLevel());
    }

    @Test
    void recordsComeBackInFileOrderNotSortedOrder() throws IOException {
        ParseResult<Artifact> r = load("order.txt", "name:B\n" + BASE + "name:A\n" + BASE + "name:C\n" + BASE);

        assertEquals(List.of("B", "A", "C"), names(r));
    }

    // ---- Directive order, repeats and accumulation -----------------------

    /**
     * Nothing in the handlers for these twelve reads another directive's value, so any order loads.
     * ({@code weight:}, {@code cost:}, {@code act:}, {@code time:} and {@code graphics:} look the
     * kind up through the base object in C, so they would have to follow it there; they do here.)
     */
    @Test
    void directivesMayComeInAnyOrder() throws IOException {
        ParseResult<Artifact> r = load("any-order.txt", "name:X\nlevel:7\nflags:NO_FUEL\nbase-object:sword:Dagger\nalloc:5:10 to 20\n"
                        + "attack:2d4:3:4\narmor:1:2\nvalues:STR[2]\nslay:EVIL_2\nbrand:ACID_3\n"
                        + "curse:air swing:30\ndesc: d\nmsg:m\nweight:12\ncost:99\n");
        Artifact a = r.items().get(0);

        assertEquals(7, a.getLevel());
        assertEquals(12, a.getWeight());
        assertEquals(99, a.getCost());
        assertEquals("5/10/20", a.getAllocProb() + "/" + a.getAllocMin() + "/" + a.getAllocMax());
        assertEquals("2d4", damage(a));
        assertEquals(3, a.getToHit());
        assertEquals(4, a.getToDam());
        assertEquals(1, a.getAc());
        assertEquals(2, a.getToAC());
        assertEquals("NO_FUEL", flagNames(a));
        assertEquals("STR=2", valueList(a));
        assertEquals(1, a.getSlays().size());
        assertEquals(1, a.getBrands().size());
        assertEquals(1, a.getCurses().size());
        assertEquals(" d", a.getText());
        assertEquals("m", a.getActivationMessage());
    }

    @Test
    void repeatedScalarDirectivesKeepTheLastLine() throws IOException {
        // parse_artifact_level, _weight, _cost, _alloc, _attack, _armor, _act and _time all assign.
        Artifact a = loadClean("repeat-scalars.txt",
                "level:5\nlevel:9\nweight:1\nweight:2\ncost:3\ncost:4\nalloc:1:1 to 2\nalloc:3:4 to 5\n"
                        + "attack:1d1:1:1\nattack:2d2:2:2\narmor:1:1\narmor:2:2\n"
                        + "act:ILLUMINATION\nact:FIRE_BOLT\ntime:5\ntime:7+d3\n");

        assertEquals(9, a.getLevel());
        assertEquals(2, a.getWeight());
        assertEquals(4, a.getCost());
        assertEquals("3/4/5", a.getAllocProb() + "/" + a.getAllocMin() + "/" + a.getAllocMax());
        assertEquals("2d2", damage(a));
        assertEquals(2, a.getToHit());
        assertEquals(2, a.getToDam());
        assertEquals(2, a.getAc());
        assertEquals(2, a.getToAC());
        assertEquals("FIRE_BOLT", a.getActivation().getName());
        assertEquals("7+1d3", dice(a.getTime()));
    }

    @Test
    void repeatedAccumulatingDirectivesAddUp() throws IOException {
        // flags: and values: strtok every line into the same arrays (a later value for the same
        // modifier overwrites), slay: and brand: set a bit each, and msg: and desc: string_append.
        Artifact a = loadClean("accumulate.txt",
                "flags:NO_FUEL\nflags:SEE_INVIS\nvalues:STR[1]\nvalues:DEX[2] | STR[3]\n"
                        + "slay:EVIL_2\nslay:ORC_3\nslay:EVIL_2\nbrand:ACID_3\nbrand:FIRE_3\n"
                        + "msg:m1\nmsg: m2\ndesc: a\ndesc:b\ndesc: c:d\n");

        assertEquals("NO_FUEL,SEE_INVIS", flagNames(a));
        assertEquals("DEX=2,STR=3", valueList(a));
        assertEquals(Set.of("EVIL_2", "ORC_3"), a.getSlays().stream().map(Slay::getCode).collect(Collectors.toSet()));
        assertEquals(Set.of("ACID_3", "FIRE_3"), a.getBrands().stream().map(Brand::getCode).collect(Collectors.toSet()));
        assertEquals("m1 m2", a.getActivationMessage());
        assertEquals(" ab c:d", a.getText());
    }

    @Test
    void aCurseWithNoPowerIsNotAddedAndALaterPowerReplacesAnEarlierOne() throws IOException {
        // parse_artifact_curse only stores a power above zero, and stores it over the old one.
        assertEquals(0, loadClean("curse-zero.txt", "curse:air swing:0\n").getCurses().size());
        assertEquals(0, loadClean("curse-negative.txt", "curse:air swing:-5\n").getCurses().size());

        Artifact twice = loadClean("curse-twice.txt", "curse:air swing:30\ncurse:air swing:40\n");
        assertEquals(40, twice.getCurses().values().iterator().next().getPower());
    }

    @Test
    void anUnknownCurseNameStopsTheLoad() {
        assertStops("curse-unknown.txt", "name:X\n" + BASE + "curse:zzz:5\n", "unknown curse: zzz");
    }

    @Test
    void commentsAndBlankLinesBetweenDirectivesAreIgnored() throws IOException {
        ParseResult<Artifact> r = load("comments.txt",
                "# header comment\n\n# before\nname:X\n# middle\n" + BASE + "\nlevel:3\n# end\n");

        assertEquals(3, r.items().get(0).getLevel());
    }

    @Test
    void windowsLineEndingsLoad() throws IOException {
        ParseResult<Artifact> r = load("crlf.txt",
                "name:X\r\nbase-object:sword:Dagger\r\nlevel:3\r\ndesc: a\r\n");

        assertEquals(3, r.items().get(0).getLevel());
        assertEquals(" a", r.items().get(0).getText());
    }

    @Test
    void aNameKeepsItsTrailingBlankAsInC() throws IOException {
        // name is a str, which takes the rest of the line.
        ParseResult<Artifact> r = load("name-blank.txt", "name:X \n" + BASE);

        assertEquals(List.of("X "), names(r));
    }

    @Test
    void tvalAndSvalAreMatchedWithoutRegardToCaseAndTheBritishSpellingOfArmourIsAccepted() throws IOException {
        // tval_find_idx runs de_armour over the name and compares with my_stricmp; lookup_sval
        // compares the kind name with my_stricmp too.
        for (String base : List.of("SWORD:Dagger", "sword:DAGGER", "soft armour:Soft Leather Armour",
                "soft armor:Soft Leather Armour")) {
            ParseResult<Artifact> r = load("base.txt", "name:X\nbase-object:" + base + "\n");
            assertEquals(1, r.items().size(), base);
        }
    }

    @Test
    void allocFiguresOfZeroAnd255AreAccepted() throws IOException {
        Artifact a = loadClean("alloc-limits.txt", "alloc:0:0 to 255\n");

        assertEquals("0/0/255", a.getAllocProb() + "/" + a.getAllocMin() + "/" + a.getAllocMax());
    }

    @Test
    void trailingBlanksAfterIntegersDiceAndABarAreAcceptedAsInC() throws IOException {
        // parser_parse reads the figures with strtol and parse_random, which stop at the blank, and
        // strtok on " |" drops a trailing separator. The upstream file has such lines.
        Artifact a = loadClean("trailing-blanks.txt",
                "level:5 \narmor:1:2 \nattack:1d1:0:0 \ntime:5+d5 \nflags:NO_FUEL | \nvalues:STR[1] | \n");

        assertEquals(5, a.getLevel());
        assertEquals(1, a.getAc());
        assertEquals("1d1", damage(a));
        assertEquals("5+1d5", dice(a.getTime()));
        assertEquals("NO_FUEL", flagNames(a));
        assertEquals("STR=1", valueList(a));
    }

    @Test
    void valuesTakeANegativeFigure() throws IOException {
        Artifact a = loadClean("values-negative.txt", "values:STEALTH[-2] | RES_FIRE[-1]\n");

        assertEquals("RES_FIRE=-1,STEALTH=-2", valueList(a));
    }

    // ---- time: and attack: -----------------------------------------------

    /**
     * {@code time:} is a {@code rand}, so {@code parse_random} in {@code parser.c} reads it. A bare
     * figure with no {@code d} and no {@code +} is the base alone, so dice, sides and the m-bonus
     * stay 0.
     *
     * <p>Method aBareTimeFigureIsABaseWithNoDiceAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void aBareTimeFigureIsABaseWithNoDiceAsInC() throws IOException {
        assertEquals("5+0d0", dice(loadClean("time-5.txt", "time:5\n").getTime()));
        assertEquals("40+0d0", dice(loadClean("time-40.txt", "time:40\n").getTime()));
        assertEquals("-5+0d0", dice(loadClean("time-neg5.txt", "time:-5\n").getTime()));
    }

    /**
     * {@code parse_random} reads digits with {@code strtoul} in base 10, so {@code 010} is ten, not
     * the eight a base-0 read would give.
     *
     * <p>Method aLeadingZeroInTimeIsDecimalAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void aLeadingZeroInTimeIsDecimalAsInC() throws IOException {
        assertEquals("10+0d0", dice(loadClean("time-010.txt", "time:010\n").getTime()));
    }

    /**
     * Each shapes {@code parse_random} accepts, with its base, dice, sides and m-bonus. A {@code d}
     * with no number before it means one die, and a negated value has its base pushed down by
     * {@code m_bonus + dice * (sides + 1)} so the random part stays positive: {@code -5+d5} is a
     * base of {@code -5 - 1 * (5 + 1) = -11}.
     *
     * <p>Method everyTimeShapeParseRandomAcceptsLoadsAsInC coded on 261112, commented in full on
     * 261112.
     */
    @Test
    void everyTimeShapeParseRandomAcceptsLoadsAsInC() throws IOException {
        assertEquals("0+1d5/0", timeParts("time-d5.txt", "d5"));
        assertEquals("0+1d1/0", timeParts("time-1d1.txt", "1d1"));
        assertEquals("5+1d5/0", timeParts("time-5pd5.txt", "5+d5"));
        assertEquals("0+2d3/4", timeParts("time-2d3m4.txt", "2d3M4"));
        assertEquals("5+1d5/2", timeParts("time-5pd5m2.txt", "5+d5M2"));
        assertEquals("-11+1d5/0", timeParts("time-neg5pd5.txt", "-5+d5"));
    }

    /**
     * {@code time:} with a trailing blank loads, because {@code parse_random} accepts spaces after
     * the last figure.
     *
     * <p>Method aTrailingBlankAfterTimeLoadsAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void aTrailingBlankAfterTimeLoadsAsInC() throws IOException {
        assertEquals("5+1d5", dice(loadClean("time-blank-dice.txt", "time:5+d5 \n").getTime()));
        assertEquals("40+0d0", dice(loadClean("time-blank-bare.txt", "time:40 \n").getTime()));
    }

    /**
     * {@code time:0x10} and {@code time:5M3} are refused by {@code parse_random}: its {@code strtoul}
     * is base 10, so it stops at the {@code x}, and a base followed by {@code M} is not a shapes it
     * knows. An empty {@code time:} has no figure at all. The lexer or the grammar refuses each.
     *
     * <p>Method timeFiguresParseRandomRefusesAreHardErrorsAsInC coded on 261112, commented in full
     * on 261112.
     */
    @Test
    void timeFiguresParseRandomRefusesAreHardErrorsAsInC() {
        assertHardError("time-hex.txt", "name:X\n" + BASE + "time:0x10\n");
        assertHardError("time-base-m.txt", "name:X\n" + BASE + "time:5M3\n");
        assertHardError("time-empty.txt", "name:X\n" + BASE + "time:\n");
        assertHardError("time-upper-d.txt", "name:X\n" + BASE + "time:1D5\n");
    }

    /**
     * {@code attack:} splits into the dice, then {@code to-h} and {@code to-d}, each of which C
     * reads as an {@code int}.
     *
     * <p>Method attackLoadsItsDiceToHitAndToDamAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void attackLoadsItsDiceToHitAndToDamAsInC() throws IOException {
        Artifact a = loadClean("attack-basic.txt", "attack:2d4:3:4\n");

        assertEquals("2d4", damage(a));
        assertEquals(3, a.getToHit());
        assertEquals(4, a.getToDam());

        Artifact zero = loadClean("attack-zero.txt", "attack:0d0:10:14\n");

        assertEquals("0d0", damage(zero));
        assertEquals(10, zero.getToHit());
        assertEquals(14, zero.getToDam());
    }

    /**
     * {@code to-h} and {@code to-d} are {@code int}, read by {@code strtol} in base 0: a sign is
     * allowed, so is a {@code 0x} prefix, and a leading zero is octal. A negative figure is kept,
     * unlike a {@code uint}.
     *
     * <p>Method attackBonusesTakeASignHexAndOctalAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void attackBonusesTakeASignHexAndOctalAsInC() throws IOException {
        Artifact signed = loadClean("attack-signed.txt", "attack:1d1:+3:-4\n");

        assertEquals(3, signed.getToHit());
        assertEquals(-4, signed.getToDam());

        Artifact radix = loadClean("attack-radix.txt", "attack:1d1:0x5:010\n");

        assertEquals(5, radix.getToHit());
        assertEquals(8, radix.getToDam());
    }

    /**
     * The attack bonuses stop at the first {@code :}, and a blank after the last one is dropped by
     * {@code strtol}, so it loads.
     *
     * <p>Method aTrailingBlankAfterAttackLoadsAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void aTrailingBlankAfterAttackLoadsAsInC() throws IOException {
        Artifact a = loadClean("attack-blank.txt", "attack:1d1:2:3 \n");

        assertEquals("1d1", damage(a));
        assertEquals(2, a.getToHit());
        assertEquals(3, a.getToDam());
    }

    /**
     * {@code parse_artifact_attack} keeps only {@code hd.dice} and {@code hd.sides}, so the base, the
     * m-bonus and any minus sign of the dice figure are dropped: {@code attack:5:1:2} leaves
     * {@code dd} and {@code ds} at 0, and {@code attack:-1d5:1:2} leaves 1 and 5. The assembler
     * keeps the same two figures.
     *
     * <p>Method aBaseFigureInAttackIsDroppedAsInC coded on 261112, commented in full on 261112
     * (replaces aBaseFigureInAttackIsKeptHereWhereCDropsIt, which pinned the dice text before the
     * assembler split it).
     */
    @Test
    void aBaseFigureInAttackIsDroppedAsInC() throws IOException {
        assertEquals("0d0", damage(loadClean("attack-base.txt", "attack:5:1:2\n")));
        assertEquals("1d5", damage(loadClean("attack-base-dice.txt", "attack:5+d5:1:2\n")));
        assertEquals("2d3", damage(loadClean("attack-m-bonus.txt", "attack:2d3M4:1:2\n")));
        assertEquals("1d5", damage(loadClean("attack-negated.txt", "attack:-1d5:1:2\n")));
        assertEquals("1d5", damage(loadClean("attack-d5.txt", "attack:d5:1:2\n")));
    }

    /**
     * Each shapes {@code parse_random} or {@code strtol} refuses stops the load: no dice, a missing
     * bonus, an upper-case {@code D}, an empty bonus, and a bonus that is not a number. A fourth
     * field is dropped by C but refused here; that is the accepted extra-colon-field difference.
     *
     * <p>Method attackShapesCRefusesAreHardErrorsAsInC coded on 261112, commented in full on
     * 261112.
     */
    @Test
    void attackShapesCRefusesAreHardErrorsAsInC() {
        assertHardError("attack-empty.txt", "name:X\n" + BASE + "attack:\n");
        assertHardError("attack-one-bonus.txt", "name:X\n" + BASE + "attack:1d1:0\n");
        assertHardError("attack-upper-d.txt", "name:X\n" + BASE + "attack:1D5:0:0\n");
        assertHardError("attack-empty-bonus.txt", "name:X\n" + BASE + "attack:1d1::2\n");
        assertHardError("attack-no-dice.txt", "name:X\n" + BASE + "attack::1:2\n");
    }

    /**
     * {@code ab} is all hex letters, so the lexer takes it as an integer, but {@code strtol} finds no
     * digit in it and C refuses it. The assembler stops the load and names the field.
     *
     * <p>Method attackBonusesThatAreNotNumbersStopTheLoadAndNameTheField coded on 261112, commented
     * in full on 261112.
     */
    @Test
    void attackBonusesThatAreNotNumbersStopTheLoadAndNameTheField() {
        assertStops("attack-ab-hit.txt", "name:X\n" + BASE + "attack:1d1:ab:0\n", "To hit value: ab");
        assertStops("attack-ab-dam.txt", "name:X\n" + BASE + "attack:1d1:0:ab\n", "To damage value: ab");
    }

    /**
     * C drops anything after the last registered field of a line, so {@code attack:1d1:0:0:7} loads
     * there. The lexer hands the extra {@code :7} to the grammar here and the load stops. This is
     * the accepted extra-colon-field difference.
     *
     * <p>Method aFourthAttackFieldIsAHardErrorHereWhereCDropsIt coded on 261112, commented in full on
     * 261112.
     */
    @Test
    void aFourthAttackFieldIsAHardErrorHereWhereCDropsIt() {
        assertHardError("attack-four-fields.txt", "name:X\n" + BASE + "attack:1d1:0:0:7\n");
    }

    /**
     * Loads {@code time:<figure>} on one artifact and shows its base, dice and sides as
     * {@code base+NdS}, then the m-bonus after a slash.
     *
     * <p>Function timeParts coded on 261112, commented in full on 261112.
     */
    private String timeParts(String fileName, String figure) throws IOException {
        Random r = loadClean(fileName, "time:" + figure + "\n").getTime();
        return dice(r) + "/" + r.getMBonus();
    }

    // ---- Errors that are errors in C too ---------------------------------

    @Test
    void aDirectiveBeforeAnyNameIsAHardErrorAsInC() throws IOException {
        // PARSE_ERROR_MISSING_RECORD_HEADER.
        assertHardError("before-name.txt", "level:5\nname:X\n" + BASE);
    }

    @Test
    void anUnknownDirectiveIsAHardErrorAsInC() throws IOException {
        // PARSE_ERROR_UNDEFINED_DIRECTIVE.
        assertHardError("unknown-directive.txt", "name:X\n" + BASE + "foo:bar\n");
    }

    @Test
    void anEmptyDescOrMsgIsAHardErrorAsInC() throws IOException {
        // A str field with nothing after the colon is PARSE_ERROR_MISSING_FIELD.
        assertHardError("desc-empty.txt", "name:X\n" + BASE + "desc:\n");
        assertHardError("msg-empty.txt", "name:X\n" + BASE + "msg:\n");
    }

    @Test
    void aLowercaseFlagOrModifierIsRejectedAsInC() throws IOException {
        // grab_flag and grab_int_value compare with streq, so only the upper-case names match.
        assertHardError("flag-lower.txt", "name:X\n" + BASE + "flags:no_fuel\n");
        assertHardError("value-lower.txt", "name:X\n" + BASE + "values:str[2]\n");
    }

    /**
     * {@code find_value_arg} in {@code datafile.c} reads the figure with {@code strtol} and refuses
     * {@code lv <= INT_MIN || lv >= INT_MAX}, so the two boundary figures themselves stop the load, as
     * does anything beyond them. The figures one inside each boundary load.
     */
    @Test
    void aValueOfIntMaxOrIntMinOrBeyondStopsTheLoadAsInC() throws IOException {
        assertStops("value-int-max.txt", "name:X\n" + BASE + "values:STR[2147483647]\n",
                "value out of bounds: 2147483647");
        assertStops("value-int-min.txt", "name:X\n" + BASE + "values:STR[-2147483648]\n",
                "value out of bounds: -2147483648");
        assertStops("value-res-int-max.txt", "name:X\n" + BASE + "values:RES_FIRE[2147483647]\n",
                "value out of bounds: 2147483647");
        assertStops("value-above-int.txt", "name:X\n" + BASE + "values:STR[2147483648]\n",
                "malformed value integer: 2147483648");
        assertStops("value-below-int.txt", "name:X\n" + BASE + "values:STR[-2147483649]\n",
                "malformed value integer: -2147483649");

        assertEquals("STR=2147483646", valueList(loadClean("value-max-less-one.txt", "values:STR[2147483646]\n")));
        assertEquals("STR=-2147483647", valueList(loadClean("value-min-plus-one.txt", "values:STR[-2147483647]\n")));
    }

    // ---- Where the grammar is stricter than C ----------------------------

    /**
     * {@code parse_artifact_name} builds a complete record from the name alone, and a file of no
     * records loads nothing. The grammar takes both. A name with no {@code base-object:} still ends
     * in a {@link DataFileParseException} from the assembler, which is the accepted deviation
     * (C loads the record with tval 0).
     */
    @Test
    void aFileOfNoRecordsLoadsNothingAndANameWithNoBaseObjectIsRefusedByTheAssembler() throws IOException {
        assertEquals(0, load("no-records.txt", "").items().size());
        assertThrows(DataFileParseException.class, () -> load("name-only.txt", "name:X\n"));
    }

    /**
     * {@code flags ?str flags} is optional, and {@code parse_artifact_flags} returns no error when
     * {@code parser_hasval} is false. A bare {@code flags:}, a lone blank and a line of only bars and
     * blanks all load with no flags, since {@code strtok} finds no name.
     *
     * <p>Method anEmptyOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC coded on 261119, commented in
     * full on 261119 (replaces anEmptyFlagsLineIsASyntaxErrorHereWhereCAcceptsIt).
     */
    @Test
    void anEmptyOrDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC() throws IOException {
        assertEquals("", flagNames(loadClean("flags-empty.txt", "flags:\n")));
        assertEquals("", flagNames(loadClean("flags-blank.txt", "flags: \n")));
        assertEquals("", flagNames(loadClean("flags-bar.txt", "flags:|\n")));
        assertEquals("", flagNames(loadClean("flags-bars.txt", "flags: | |\n")));
        assertEquals("", flagNames(loadClean("flags-bars-then-line.txt", "flags:|  |\nlevel:5\n")));
        assertEquals("", flagNames(load("flags-empty-last.txt", "name:X\n" + BASE + "flags:").items().get(0)));
    }

    /**
     * Both handlers walk their text with {@code strtok(s, " |")}, so any run of spaces and bars is one
     * separator, with a leading or trailing run skipped. The three-flag and three-value lines are the
     * shapes most of the shipped file uses.
     *
     * <p>Method anyRunOfBlanksAndBarsSeparatesFlagsAndValuesAsInC coded on 261119, commented in full
     * on 261119 (replaces
     * flagsOrValuesSeparatedBySpaceAloneOrByOddBarsAreSyntaxErrorsHereWhereCAcceptsThem).
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsAndValuesAsInC() throws IOException {
        String twoFlags = "NO_FUEL,SEE_INVIS";
        String threeFlags = "HOLD_LIFE,NO_FUEL,SEE_INVIS";
        String[] flagLines = {"NO_FUEL SEE_INVIS", "NO_FUEL    SEE_INVIS", "NO_FUEL|SEE_INVIS", "NO_FUEL |SEE_INVIS",
                "NO_FUEL| SEE_INVIS", "NO_FUEL||SEE_INVIS", "NO_FUEL || SEE_INVIS", "NO_FUEL | | SEE_INVIS",
                "NO_FUEL| |SEE_INVIS", "NO_FUEL |  | SEE_INVIS", "NO_FUEL | SEE_INVIS |", "NO_FUEL | SEE_INVIS "};
        for (String line : flagLines) {
            assertEquals(twoFlags, flagNames(loadClean("flags-run.txt", "flags:" + line + "\n")), line);
        }
        assertEquals(threeFlags, flagNames(loadClean("flags-three.txt", "flags:NO_FUEL | SEE_INVIS | HOLD_LIFE\n")));
        assertEquals(threeFlags, flagNames(loadClean("flags-three-odd.txt", "flags:NO_FUEL | | SEE_INVIS | | HOLD_LIFE |\n")));

        String[] valueLines = {"STR[1] DEX[2]", "STR[1]    DEX[2]", "STR[1]|DEX[2]", "STR[1] |DEX[2]",
                "STR[1]| DEX[2]", "STR[1]||DEX[2]", "STR[1] || DEX[2]", "STR[1] | | DEX[2]",
                "STR[1]| |DEX[2]", "STR[1] |  | DEX[2]", "STR[1] | DEX[2] |", "STR[1] | DEX[2] | |", "STR[1] | DEX[2] "};
        for (String line : valueLines) {
            assertEquals("DEX=2,STR=1", valueList(loadClean("values-run.txt", "values:" + line + "\n")), line);
        }
        assertEquals("CON=3,DEX=2,STR=1", valueList(loadClean("values-three.txt", "values:STR[1] | DEX[2] | CON[3]\n")));
        assertEquals("CON=3,DEX=2,STR=1", valueList(loadClean("values-three-odd.txt", "values:STR[1] | | DEX[2] | | CON[3]\n")));
    }

    /**
     * A leading blank or bar on {@code flags:} is skipped as {@code strtok} skips it, and a
     * {@code values:} line of only bars loads with no values. An empty {@code values:} is
     * {@code PARSE_ERROR_MISSING_FIELD} in C, because the directive is a {@code str}, and is refused.
     *
     * <p>Method aLeadingDelimiterOnFlagsAndADelimiterOnlyValuesLineLoadAsInC coded on 261119,
     * commented in full on 261119.
     */
    @Test
    void aLeadingDelimiterOnFlagsAndADelimiterOnlyValuesLineLoadAsInC() throws IOException {
        assertEquals("NO_FUEL", flagNames(loadClean("flags-leading-blank.txt", "flags: NO_FUEL\n")));
        assertEquals("NO_FUEL", flagNames(loadClean("flags-leading-bar.txt", "flags:| NO_FUEL\n")));
        assertEquals("NO_FUEL", flagNames(loadClean("flags-leading-blank-bar.txt", "flags: | NO_FUEL\n")));

        assertEquals("", valueList(loadClean("values-bar.txt", "values:|\n")));
        assertEquals("", valueList(loadClean("values-bars.txt", "values: | |\n")));
        assertEquals("", valueList(loadClean("values-bars-then-line.txt", "values:|  |\nlevel:5\n")));
        assertEquals("", valueList(load("values-bar-last.txt", "name:X\n" + BASE + "values:|").items().get(0)));

        assertHardError("values-empty.txt", "name:X\n" + BASE + "values:\n");
        assertHardError("values-empty-then-line.txt", "name:X\n" + BASE + "values:\nlevel:5\n");
    }

    /**
     * A delimiter before the first {@code values:} pair is skipped by {@code strtok} in C, so
     * {@code values:| STR[1]} reads one pair; the grammar takes a delimiter-only run or a pair, not a
     * delimiter and then a pair, so it is a syntax error. Parked with the other lists in
     * {@code docs/Parked.md}.
     *
     * <p>Method aLeadingDelimiterBeforeTheFirstValueIsRefusedHereWhereCSkipsIt coded on 261119,
     * commented in full on 261119.
     */
    @Test
    void aLeadingDelimiterBeforeTheFirstValueIsRefusedHereWhereCSkipsIt() {
        assertHardError("values-leading-blank.txt", "name:X\n" + BASE + "values: STR[1]\n");
        assertHardError("values-leading-bar.txt", "name:X\n" + BASE + "values:| STR[1]\n");
    }

    /**
     * {@code values:} followed by a lone blank is a value with no names in C ({@code values str
     * values} is present, {@code strtok} finds nothing), so it loads. The lexer's {@code NL}
     * fragment takes blanks before the newline, so {@code values: } reaches the grammar as a bare
     * {@code values:}, which is refused. Parked in {@code docs/Parked.md}.
     *
     * <p>Method aBlanksOnlyValuesLineIsRefusedHereWhereCLoadsIt coded on 261119, commented in full
     * on 261119.
     */
    @Test
    void aBlanksOnlyValuesLineIsRefusedHereWhereCLoadsIt() {
        assertHardError("values-lone-blank.txt", "name:X\n" + BASE + "values: \n");
        assertHardError("values-two-blanks.txt", "name:X\n" + BASE + "values:  \n");
    }

    /**
     * A blank after the last flag, value or alloc figure loads, as {@code strtok} and {@code strtol}
     * ignore it in C. The mode rules that end those lines share {@code EOL_POP_MODE}, which takes
     * spaces before the newline. This is the line of the upstream file that used to fail: the
     * {@code flags:} line of "'Bladeturner'", which ends {@code PROT_CONF }.
     */
    @Test
    void aBlankAfterTheLastFlagValueOrAllocFigureLoadsAsInC() throws IOException {
        assertEquals("NO_FUEL", flagNames(loadClean("flags-blank.txt", "flags:NO_FUEL \n")));
        assertEquals("STR=1", valueList(loadClean("values-blank.txt", "values:STR[1] \n")));

        Artifact alloc = loadClean("alloc-blank.txt", "alloc:1:2 to 3 \n");
        assertEquals("1/2/3", alloc.getAllocProb() + "/" + alloc.getAllocMin() + "/" + alloc.getAllocMax());
    }

    /**
     * {@code grab_int_range} in {@code datafile.c} reads each figure with {@code strtol}, which
     * skips leading white space, takes any run of spaces or tabs before {@code to}, and allows only
     * spaces or tabs after the second figure. So C loads every shapes below as 1, 2, 3. The lexer's
     * {@code ALLOC_COLON} takes blanks or tabs after the colon, {@code ALLOC_TO} takes any run of
     * them on each side of {@code to}, and {@code ALLOC_EOL} takes them before the newline.
     *
     * <p>Method allocWithAnyRunOfBlanksOrTabsRoundTheFiguresLoadsAsInC coded before 261120,
     * commented in full on 261120 (was allocSpacingOtherThanOneSpaceEitherSideOfToIsASyntaxErrorHereWhereCAcceptsIt;
     * its two-space case flipped to the C behaviour on 261120 when {@code ALLOC_TO} became
     * one-or-more blanks or tabs each side and {@code ALLOC_COLON} took the blanks after the colon.
     * Its {@code 2to3} case, which C refuses too, moved to
     * {@link #allocWithNoBlankEitherSideOfToIsAHardErrorAsInC}).
     */
    @Test
    void allocWithAnyRunOfBlanksOrTabsRoundTheFiguresLoadsAsInC() throws IOException {
        String[] ranges = {"2  to 3", "2  to  3", "2\tto\t3", "2 \t to \t 3", " 2 to 3", "\t2 to 3", "2 to 3\t"};
        for (String range : ranges) {
            Artifact a = loadClean("alloc-spacing.txt", "alloc:1:" + range + "\n");

            assertEquals("1/2/3", a.getAllocProb() + "/" + a.getAllocMin() + "/" + a.getAllocMax(), range);
        }
    }

    /**
     * {@code grab_int_range} in {@code datafile.c} needs white space straight after the first
     * figure and straight after {@code to}, so C refuses {@code 2to3}, {@code 2 to3} and
     * {@code 2to 3} with {@code PARSE_ERROR_INVALID_ALLOCATION}. The lexer's {@code ALLOC_TO}
     * needs one or more blanks or tabs on each side of {@code to}, so all three are refused here
     * too.
     *
     * <p>Method allocWithNoBlankEitherSideOfToIsAHardErrorAsInC coded on 261120, commented in full
     * on 261120 (its {@code 2to3} case came from
     * allocSpacingOtherThanOneSpaceEitherSideOfToIsASyntaxErrorHereWhereCAcceptsIt, where it was
     * wrongly listed as a shapes C accepts).
     */
    @Test
    void allocWithNoBlankEitherSideOfToIsAHardErrorAsInC() {
        assertHardError("alloc-no-spaces.txt", "name:X\n" + BASE + "alloc:1:2to3\n");
        assertHardError("alloc-tight-after.txt", "name:X\n" + BASE + "alloc:1:2 to3\n");
        assertHardError("alloc-tight-before.txt", "name:X\n" + BASE + "alloc:1:2to 3\n");
    }

    /**
     * {@code parser_parse} reads an {@code int} with {@code strtol(tok, &z, 0)}, which skips blanks
     * before the number. The lexer does not, so a blank after {@code level:} is a lexer error here.
     * This is the accepted leading-blank difference in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Method aBlankBeforeAnIntegerIsALexerErrorHereWhereCAcceptsIt coded on 261112, commented in
     * full on 261112 (replaces the blank case of
     * integersWithLeadingSpaceAPlusSignOrAHexPrefixAreLexerErrorsHereWhereCAcceptsThem).
     */
    @Test
    void aBlankBeforeAnIntegerIsALexerErrorHereWhereCAcceptsIt() {
        assertHardError("level-space.txt", "name:X\n" + BASE + "level: 5\n");
    }

    /**
     * {@code strtol(tok, &z, 0)} accepts a leading {@code +} and a {@code 0x} prefix, so
     * {@code level:+5} is 5 and {@code level:0x10} is 16. The lexer's integer rules take both now,
     * as does the {@code [n]} figure of {@code values:} for the sign, so {@code values:STR[+2]} is 2.
     *
     * <p>Method aPlusSignOrAHexPrefixLoadsAsInC coded on 261112, commented in full on 261112
     * (replaces the plus and hex cases of
     * integersWithLeadingSpaceAPlusSignOrAHexPrefixAreLexerErrorsHereWhereCAcceptsThem, which
     * pinned them as lexer errors before the integer rules took a sign and a prefix).
     */
    @Test
    void aPlusSignOrAHexPrefixLoadsAsInC() throws IOException {
        assertEquals(5, loadClean("level-plus.txt", "level:+5\n").getLevel());
        assertEquals(16, loadClean("level-hex.txt", "level:0x10\n").getLevel());
        assertEquals("STR=2", valueList(loadClean("value-plus.txt", "values:STR[+2]\n")));
    }

    /**
     * {@code strtol(tok, &z, 0)} reads a leading zero as octal, and the assembler's integer helper does
     * the same, so {@code 010} is eight, as in C.
     */
    @Test
    void aLeadingZeroIsOctalAsInC() throws IOException {
        assertEquals(8, loadClean("level-octal.txt", "level:010\n").getLevel());
    }

    /**
     * {@code tval_find_idx} and {@code lookup_sval} both accept a number, the tval's value or the
     * sval itself, and so does the port: the lexer gives the two names to the {@code baseObject} rule
     * as {@code STRING_BETWEEN_COLONS} whatever they hold, and the assembler reads the number. The
     * sword's own tval number and sword sval 1 both name kinds that exist, so no kind is made. The
     * cases that make or skip a kind are in {@code ArtifactNumericSvalTest}, which keeps its minted
     * kinds out of this class's kind counts.
     *
     * <p>Function aNumericTvalOrSvalInBaseObjectLoadsAsInC coded on 261121, commented in full on
     * 261121. It replaces aNumericTvalOrSvalInBaseObjectIsASyntaxErrorHereWhereCAcceptsIt.
     */
    @Test
    void aNumericTvalOrSvalInBaseObjectLoadsAsInC() throws IOException {
        int kinds = ObjectRegistry.getObjectKindCount();

        Artifact byTvalNumber = load("tval-number.txt",
                "name:X\nbase-object:" + TValue.TV_SWORD.ordinal() + ":Dagger\n").items().get(0);
        Artifact bySvalNumber = load("sval-number.txt", "name:X\nbase-object:sword:1\n").items().get(0);

        assertSame(TValue.TV_SWORD, byTvalNumber.gettValue());
        assertSame(TValue.TV_SWORD, bySvalNumber.gettValue());
        assertEquals(kinds, ObjectRegistry.getObjectKindCount());
    }

    /**
     * {@code parse_artifact_curse} stores a power only above zero and never clears one, so
     * {@code curse:air swing:30} then {@code curse:air swing:0} leaves the 30 in C. The grammar now
     * hands over every {@code curse:} line in file order and the assembler ignores a power of 0 or
     * below, so the 30 survives here too.
     *
     * <p>Method aLaterCurseWithNoPowerLeavesAnEarlierOneAsInC coded before 261105, commented in full
     * on 261105 (was aLaterCurseWithNoPowerErasesAnEarlierOneHereWhereCKeepsIt; flipped to the C
     * behaviour on 261105 when the curse lines became a list).
     */
    @Test
    void aLaterCurseWithNoPowerLeavesAnEarlierOneAsInC() throws IOException {
        Artifact artifact = loadClean("curse-then-zero.txt", "curse:air swing:30\ncurse:air swing:0\n");

        assertEquals(1, artifact.getCurses().size());
        assertEquals(30, artifact.getCurses().values().iterator().next().getPower());
    }

    // ---- Where the assembler differs from C ------------------------------

    @Test
    void ignoreAndHatesFlagsSetElementInfoAsInC() throws IOException {
        // grab_element_flag turns IGNORE_POIS and HATES_FIRE into EL_INFO bits on el_info. Poison is
        // not a base element, so the ignore sweep cannot be what set its bit.
        Artifact ignore = loadClean("flag-ignore.txt", "flags:IGNORE_POIS\n");
        Artifact hates = loadClean("flag-hates.txt", "flags:HATES_FIRE\n");

        assertTrue(ignore.getElInfo().get(ElementEnum.ELEM_POIS).getFlags().has(ElementInfoEnum.EL_INFO_IGNORE));
        assertTrue(hates.getElInfo().get(ElementEnum.ELEM_FIRE).getFlags().has(ElementInfoEnum.EL_INFO_HATES));
        assertEquals("", flagNames(ignore), "an element flag is not an object flag");
    }

    @Test
    void allocFiguresAbove255OrBelowZeroStopTheLoadAsInC() throws IOException {
        // parse_artifact_alloc returns PARSE_ERROR_OUT_OF_BOUNDS for a figure above 255 or below 0.
        assertStops("alloc-high.txt", "name:X\n" + BASE + "alloc:1:300 to 400\n",
                "min value: 300");
        assertStops("alloc-negative.txt", "name:X\n" + BASE + "alloc:1:-5 to 10\n",
                "min value: -5");

        // C has no check on the order, so this one loads.
        Artifact backwards = loadClean("alloc-backwards.txt", "alloc:1:50 to 10\n");
        assertEquals("50/10", backwards.getAllocMin() + "/" + backwards.getAllocMax());
    }

    @Test
    void anUnknownActNameLeavesTheRecordWithNoActivationAsInC() throws IOException {
        // findact walks the list and returns NULL at the end; parse_artifact_act stores it without
        // a complaint. The assembler only logs a warning.
        Artifact a = loadClean("act-unknown.txt", "act:NOPE\n");

        assertNull(a.getActivation());
    }

    @Test
    void graphicsOnAnOrdinaryKindStopsTheLoadAsInC() {
        // parse_artifact_graphics returns PARSE_ERROR_NOT_SPECIAL_ARTIFACT unless the kind is
        // INSTA_ART, and otherwise writes d_char and d_attr.
        ObjectKind dagger = ObjectRegistry.lookupObjectKind(TValue.TV_SWORD, "Dagger");
        char glyph = dagger.getCharacter().getNarrowCharacter();
        Object colour = dagger.getCharacter().getAttributeColour();

        assertStops("graphics-ordinary.txt", "name:X\n" + BASE + "graphics:#:r\n",
                "glyph value: #");

        assertEquals(glyph, dagger.getCharacter().getNarrowCharacter());
        assertEquals(colour, dagger.getCharacter().getAttributeColour());
    }

    @Test
    void aRecordWithNoBaseObjectStopsTheLoadHereWhereCKeepsItWithTvalZero() {
        // parse_artifact_name zeroes the record, so tval and sval stay 0. (weight:, cost:, graphics:,
        // act: and time: would then assert on a missing kind; level: and the rest do not.)
        assertStops("no-base.txt", "name:X\nlevel:3\n", "no assigned bases");
    }

    /**
     * Birth parses the file a second time to restore the standard artifacts after a random set.
     * C's {@code parse_artifact_act} and {@code parse_artifact_time} decide where a light's
     * activation goes from the kind's index (special kinds sit above {@code ordinary_kind_max}), so
     * the second run gives the kind the same values again and the artifact still holds none. The
     * assembler decides the same way, so the second load gives the same split as the first.
     */
    @Test
    void aSecondParseKeepsTheSpecialLightsActivationAndTimeOnTheKindAsInC() throws Exception {
        int kindsBefore = ObjectRegistry.getObjectKindCount();

        ParseResult<Artifact> second = new ArtifactReader().parseWithResults(ARTIFACT_FILE);

        assertEquals(138, second.items().size());
        assertEquals(kindsBefore, ObjectRegistry.getObjectKindCount(), "the special kinds are found again, not added again");

        Artifact again = second.items().get(0);
        assertEquals("of Galadriel", again.getName());
        assertNull(again.getActivation(), "the activation stays on the kind");
        assertEquals("0+0d0", dice(again.getTime()), "the time stays on the kind");

        ObjectKind phialKind = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Phial");
        assertEquals(1, phialKind.getActivations().size());
        assertEquals("ILLUMINATION", phialKind.getActivations().get(0).getName());
        assertEquals("10+1d10", dice(kindField(phialKind, "time")));
    }

    /**
     * C's {@code parse_artifact_weight}, {@code parse_artifact_cost} and {@code parse_artifact_time}
     * write to the kind only when their own line is read. A record that finds an existing special
     * light's kind and leaves those lines out therefore leaves the kind's weight, cost and time as
     * they were, and a line that is there overwrites them, a written {@code 0} included.
     */
    @Test
    void aSpecialKindIsWrittenOnlyByTheLinesTheRecordHas() throws Exception {
        ObjectKind phial = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Phial");
        int weight = kindField(phial, "weight");
        int cost = kindField(phial, "cost");
        String time = dice(kindField(phial, "time"));
        assertEquals(10, weight, "the shipped file's weight:10");
        assertEquals(10000, cost, "the shipped file's cost:10000");
        assertEquals("10+1d10", time, "the shipped file's time:10+d10");

        try {
            ParseResult<Artifact> bare = load("phial-bare.txt", "name:X\nbase-object:light:Phial\n");
            assertEquals(weight, (int) kindField(phial, "weight"), "no weight: line, so the kind keeps its weight");
            assertEquals(cost, (int) kindField(phial, "cost"), "no cost: line, so the kind keeps its cost");
            assertEquals(time, dice(kindField(phial, "time")), "no time: line, so the kind keeps its time");

            ParseResult<Artifact> onlyWeight = load("phial-weight.txt",
                    "name:X\nbase-object:light:Phial\nweight:77\n");
            assertEquals(77, (int) kindField(phial, "weight"), "weight: is written");
            assertEquals(cost, (int) kindField(phial, "cost"), "cost: is absent, so it is not");

            ParseResult<Artifact> onlyCost = load("phial-cost.txt",
                    "name:X\nbase-object:light:Phial\ncost:55\n");
            assertEquals(77, (int) kindField(phial, "weight"), "weight: is absent, so it is not");
            assertEquals(55, (int) kindField(phial, "cost"), "cost: is written");

            ParseResult<Artifact> zeros = load("phial-zeros.txt",
                    "name:X\nbase-object:light:Phial\nweight:0\ncost:0\ntime:0\n");
            assertEquals(0, (int) kindField(phial, "weight"), "a written weight:0 is a line, not an absent one");
            assertEquals(0, (int) kindField(phial, "cost"), "a written cost:0 is a line, not an absent one");
            assertEquals("0+0d0", dice(kindField(phial, "time")), "a written time:0 is a line, not an absent one");
        } finally {
            phial.setWeight(weight);
            phial.setCost(cost);
            phial.setTime(Random.parseStr("10+d10"));
        }
    }

    /**
     * C's {@code parse_artifact_act} sets a special light's kind activation to {@code findact(name)}
     * when the {@code act:} line is read, and {@code findact} gives {@code NULL} for a name it does
     * not know, so the kind's old activation is cleared. With no {@code act:} line nothing is
     * written. The artifact keeps none either way, as the activation belongs to the kind.
     */
    @Test
    void aSpecialLightsActIsWrittenToTheKindOnlyWhenTheLineIsThereAndClearsOnAnUnknownName() throws Exception {
        ObjectKind phial = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Phial");
        List<Activation> original = new ArrayList<>(phial.getActivations());
        assertEquals(1, original.size());
        assertEquals("ILLUMINATION", original.get(0).getName(), "the shipped file's act:ILLUMINATION");

        try {
            ParseResult<Artifact> bare = load("phial-no-act.txt", "name:X\nbase-object:light:Phial\n");
            assertEquals(original, phial.getActivations(), "no act: line, so the kind keeps its activation");

            ParseResult<Artifact> changed = load("phial-act.txt",
                    "name:X\nbase-object:light:Phial\nact:MAPPING\n");
            assertEquals(1, phial.getActivations().size());
            assertEquals("MAPPING", phial.getActivations().get(0).getName(), "a known act: replaces the kind's");
            assertNull(changed.items().get(0).getActivation(), "the artifact keeps none");

            ParseResult<Artifact> unknown = load("phial-bad-act.txt",
                    "name:X\nbase-object:light:Phial\nact:NO_SUCH_ACTIVATION\n");
            assertTrue(phial.getActivations().isEmpty(), "an unknown act: clears the kind's, as findact's NULL does");
            assertNull(unknown.items().get(0).getActivation(), "the artifact keeps none");
        } finally {
            phial.getActivations().clear();
            phial.getActivations().addAll(original);
        }
    }

    /**
     * {@code parse_artifact_graphics} sets the kind's colour with {@code color_text_to_attr} when the
     * colour is longer than one character and {@code color_char_to_attr} when it is one. The text match
     * ignores case ({@code my_stricmp}); the character match does not, so {@code G} is light green and
     * {@code g} is green. The Phial's kind is a special light, so it carries {@code KF_INSTA_ART} and
     * takes the line.
     *
     * <p>C answers white for a colour it does not know. The lexer takes any colour text, so the last
     * case here loads and the assembler supplies the white.
     *
     * <p>Method theGraphicsColourIsMatchedAsCMatchesItAndAnUnknownOneIsWhite coded on 261107,
     * commented in full on 261107, last case changed from a syntax error to white on 261108.
     */
    @Test
    void theGraphicsColourIsMatchedAsCMatchesItAndAnUnknownOneIsWhite() throws Exception {
        ObjectKind phial = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "Phial");
        AngbandDisplayCharacter original = kindField(phial, "character");

        try {
            String[][] cases = {
                    {"Green", "COLOUR_GREEN"},
                    {"green", "COLOUR_GREEN"},
                    {"G", "COLOUR_LIGHT_GREEN"},
                    {"g", "COLOUR_GREEN"}};
            for (String[] c : cases) {
                load("phial-colour.txt", "name:X\nbase-object:light:Phial\ngraphics:~:" + c[0] + "\n");
                AngbandDisplayCharacter glyph = kindField(phial, "character");
                assertEquals('~', glyph.getNarrowCharacter(), c[0]);
                assertEquals(c[1], glyph.getAttributeColour().name(), "graphics colour " + c[0]);
            }
            // C's color_text_to_attr answers white for a name it does not know; the lexer takes any text.
            load("phial-bad-colour.txt", "name:X\nbase-object:light:Phial\ngraphics:~:Nosuchcolour\n");
            AngbandDisplayCharacter bad = kindField(phial, "character");
            assertEquals('~', bad.getNarrowCharacter());
            assertEquals("COLOUR_WHITE", bad.getAttributeColour().name(), "unknown graphics colour");
        } finally {
            phial.setCharacter(original);
        }
    }

    /**
     * {@code parse_artifact_alloc} returns {@code PARSE_ERROR_OUT_OF_BOUNDS} when either figure of the
     * range is above 255 or below 0, so the maximum is checked as the minimum is. The existing alloc
     * test stops at the minimum in both its cases, so these two put the bad figure second.
     *
     * <p>Method anAllocMaximumAbove255OrBelowZeroStopsTheLoadAsInC coded on 261213, commented in full
     * on 261213.
     */
    @Test
    void anAllocMaximumAbove255OrBelowZeroStopsTheLoadAsInC() {
        assertStops("alloc-max-high.txt", "name:X\n" + BASE + "alloc:1:10 to 300\n", "max value: 300");
        assertStops("alloc-max-negative.txt", "name:X\n" + BASE + "alloc:1:10 to -5\n", "max value: -5");
    }

    /**
     * C's {@code grab_flag} searches {@code list_obj_flag_names} from index 1, so {@code NONE}, which
     * is index 0, is not found, and the table has no {@code MAX}. {@code grab_element_flag} finds
     * neither either, so {@code parse_artifact_flags} returns {@code PARSE_ERROR_INVALID_FLAG}. The
     * Java enum has {@code OF_NONE} and {@code OF_MAX}, and the assembler refuses both.
     *
     * <p>Method theSentinelFlagNamesAreRefusedAsInC coded on 261213, commented in full on 261213.
     */
    @Test
    void theSentinelFlagNamesAreRefusedAsInC() {
        assertStops("flag-none.txt", "name:X\n" + BASE + "flags:NONE\n", "unknown flag: NONE");
        assertStops("flag-max.txt", "name:X\n" + BASE + "flags:MAX\n", "unknown flag: MAX");
    }

    /**
     * C's {@code grab_int_value} and {@code grab_index_and_int} search the modifier and element name
     * tables, which hold no {@code NONE} or {@code MAX}, so {@code parse_artifact_values} returns
     * {@code PARSE_ERROR_INVALID_VALUE} for all four of these. Java has the sentinels in its enums and
     * the assembler refuses them by name, with the {@code RES_} prefix kept in the message.
     *
     * <p>Method theSentinelValueNamesAreRefusedAsInC coded on 261213, commented in full on 261213.
     */
    @Test
    void theSentinelValueNamesAreRefusedAsInC() {
        assertStops("value-none.txt", "name:X\n" + BASE + "values:NONE[1]\n", "unknown value: NONE");
        assertStops("value-max.txt", "name:X\n" + BASE + "values:MAX[1]\n", "unknown value: MAX");
        assertStops("value-res-none.txt", "name:X\n" + BASE + "values:RES_NONE[1]\n", "unknown value: RES_NONE");
        assertStops("value-res-max.txt", "name:X\n" + BASE + "values:RES_MAX[1]\n", "unknown value: RES_MAX");
    }

    /**
     * C's {@code kb_info} is zero-filled for every tval, so a {@code base-object:} on a tval that
     * {@code object_base.txt} never declares loads in C. Java has no {@code ObjectBase} for it and the
     * assembler refuses the record. This is the open entry in {@code docs/Assembler_Issues.md}
     * ("a tval with no {@code object_base.txt} record has a {@code null} base"); none of the shipped
     * data reaches it. {@code other book} is a tval the shipped {@code object_base.txt} never declares.
     *
     * <p>Method aTvalWithNoObjectBaseRecordIsRefusedHereWhereCLoadsIt coded on 261213, commented in
     * full on 261213.
     */
    @Test
    void aTvalWithNoObjectBaseRecordIsRefusedHereWhereCLoadsIt() {
        assertStops("no-base-record.txt", "name:X\nbase-object:other book:Thing\n",
                "unknown base from tvalue: other book");
    }

    /**
     * C parses a bad {@code flags:} on line 2 before it reads a bad {@code cost:} on line 3, so it
     * names the flag. The assembler checks the cost before the flags, so it names the cost. Both stop
     * the load. This is the line-order difference parked in {@code docs/Parked.md} with the move to
     * one directive per line.
     *
     * <p>Method aBadCostAfterABadFlagsLineNamesTheCostHereWhereCNamesTheFlags coded on 261213,
     * commented in full on 261213.
     */
    @Test
    void aBadCostAfterABadFlagsLineNamesTheCostHereWhereCNamesTheFlags() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () ->
                load("bad-flags-then-cost.txt", "name:X\n" + BASE + "flags:NOTAFLAG\ncost:ab\n"));
        assertTrue(e.getMessage().contains("Cost"), e::getMessage);
        assertFalse(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    /**
     * C's {@code parse_artifact_base_object} finds or makes a kind for each {@code base-object:}
     * line, and each later {@code weight:} goes to the kind current at its own line, so a
     * {@code weight:} between two such lines is written to the first kind. The assembler makes both
     * kinds but sends every kind write to the last one. This is the accepted deviation under
     * "Artifact" in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Method aWeightBetweenTwoBaseObjectLinesGoesToTheLastKindHereWhereCSendsItToTheFirst coded on
     * 261213, commented in full on 261213.
     */
    @Test
    void aWeightBetweenTwoBaseObjectLinesGoesToTheLastKindHereWhereCSendsItToTheFirst() throws Exception {
        load("two-bases.txt",
                "name:X\nbase-object:light:TwoBasesFirst\nweight:77\nbase-object:light:TwoBasesSecond\n");

        ObjectKind first = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "TwoBasesFirst");
        ObjectKind second = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, "TwoBasesSecond");
        assertNotNull(first, "each base-object: line makes its kind, as in C");
        assertNotNull(second, "each base-object: line makes its kind, as in C");

        assertEquals(77, (int) kindField(second, "weight"), "Java: the weight goes to the last kind");
        assertEquals(0, (int) kindField(first, "weight"), "C would give the first kind 77 and leave this one at 0");
    }

    /**
     * {@code parse_artifact_attack} and {@code parse_artifact_time} read their dice with
     * {@code parser_getrand}, and C refuses a figure it cannot hold. The lexer takes only the simple
     * dice form, so the assembler's own refusal is reached only by a figure too large for the dice
     * reader. This pins which messages come from the assembler and which from the grammar.
     *
     * <p>Method aDiceFigureTooLargeForTheDiceReaderIsRefusedByTheAssembler coded on 261213, commented
     * in full on 261213.
     */
    @Test
    void aDiceFigureTooLargeForTheDiceReaderIsRefusedByTheAssembler() {
        assertStops("attack-huge.txt", "name:X\n" + BASE + "attack:99999999999d5:0:0\n",
                "unknown base damage value: 99999999999d5");
        assertStops("time-huge.txt", "name:X\n" + BASE + "time:99999999999\n",
                "malformed time dice string: 99999999999");
    }

    // ---- The table -------------------------------------------------------

    private static final String EXPECTED_TABLE = """
            of Galadriel|TV_LIGHT|Phial|5|10|10000|40|5|100|1d1|0|0|0|0|NO_FUEL|LIGHT=4||||ILLUMINATION|10+1d10||126|~|y
            of Elendil|TV_LIGHT|Star|30|5|30000|4|30|100|1d1|0|0|0|0|NO_FUEL,SEE_INVIS|LIGHT=4||||MAPPING|50+1d50||71|~|y
            of Thráin|TV_LIGHT|Arkenstone|50|5|50000|2|50|127|1d1|0|0|0|0|HOLD_LIFE,NO_FUEL,SEE_INVIS|LIGHT=4,RES_DARK=1,RES_LIGHT=1||||CLAIRVOYANCE|50+1d50||198|~|y
            'Angrist'|TV_SWORD|Dagger|20|12|100000|2|60|100|2d7|18|16|0|5|FREE_ACT,SUST_DEX|DEX=4,RES_ACID=1,RES_DARK=1|ACID_3|EVIL_2,ORC_3,TROLL_3|||||213||
            'Narthanc'|TV_SWORD|Dagger|1|12|12000|40|1|50|1d4|9|12|0|10||RES_FIRE=1|FIRE_3|||FIRE_BOLT|8+1d8||68||
            'Nimthanc'|TV_SWORD|Dagger|1|12|11000|40|1|50|1d4|9|12|0|10||RES_COLD=1|COLD_3|||COLD_BOLT|7+1d8||70||
            'Dethanc'|TV_SWORD|Dagger|1|12|13000|40|1|50|1d4|9|12|0|10||RES_ELEC=1|ELEC_3|||ELEC_BOLT|6+1d6||52||
            of Rilia|TV_SWORD|Dagger|5|12|15000|5|5|75|2d4|14|13|0|0||RES_DISEN=1,RES_POIS=1|POIS_3|ORC_3,TROLL_3||STINKING_CLOUD|4+1d4||99||
            'Belangil'|TV_SWORD|Dagger|10|12|40000|2|10|80|3d4|16|14|0|0|REGEN,SEE_INVIS,SLOW_DIGEST|DEX=2,RES_COLD=1|COLD_3|||COLD_BALL50|5+1d5||98||
            of Azaghâl|TV_SWORD|Main Gauche|18|30|50000|3|18|100|2d5|12|14|0|0|PROT_FEAR|RES_ACID=1,RES_FIRE=3||DRAGON_5|||||288||
            of Maedhros|TV_SWORD|Main Gauche|15|30|20000|3|15|65|2d6|12|15|0|0|FREE_ACT,SEE_INVIS|DEX=3,INT=3||GIANT_3,TROLL_3|||||148||
            'Forasgil'|TV_SWORD|Rapier|1|40|15000|38|5|50|1d12|12|19|0|0||LIGHT=1,RES_COLD=1,RES_LIGHT=1|COLD_3|ANIMAL_2|||||68||
            'Careth Asdriag'|TV_SWORD|Rapier|15|40|25000|10|15|80|2d6|16|12|0|0||BLOWS=1,CON=2,DEX=2,STR=2||ANIMAL_2,DRAGON_3,GIANT_3,ORC_3,TROLL_3|||||116||
            'Sting'|TV_SWORD|Short Sword|20|75|100000|6|20|100|1d7|7|8|0|0|FREE_ACT,PROT_FEAR,SEE_INVIS|BLOWS=2,CON=1,DEX=1,LIGHT=1,RES_LIGHT=1,SPEED=3,STR=1||ANIMAL_2,EVIL_2,ORC_3,UNDEAD_3|||||244||
            'Dagmor'|TV_SWORD|Short Sword|20|80|15000|12|20|80|1d7|13|11|0|0|REGEN,SLOW_DIGEST|BLOWS=2|POIS_3|ANIMAL_2|||||81||
            'Gondricam'|TV_SWORD|Cutlass|20|110|28000|12|20|65|1d8|10|11|0|50|FEATHER,FREE_ACT,REGEN,SEE_INVIS|DEX=4,RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,STEALTH=2|||||||180||
            'Haradekket'|TV_SWORD|Scimitar|20|130|30000|7|20|80|4d2|9|11|0|0|SEE_INVIS|BLOWS=2,DEX=2||ANIMAL_2,EVIL_2,UNDEAD_3|||||125||
            'Ringil'|TV_SWORD|Long Sword|40|130|300000|1|20|127|4d5|22|25|0|0|BLESSED,FREE_ACT,PROT_FEAR,REGEN,SEE_INVIS,SLOW_DIGEST|LIGHT=1,RES_COLD=1,RES_LIGHT=1,SPEED=10|COLD_3|DEMON_5,EVIL_2,TROLL_3,UNDEAD_3||COLD_BALL100|40+0d0||224||
            'Andúril'|TV_SWORD|Long Sword|35|130|80000|3|20|127|3d5|10|15|0|10|BLESSED,FREE_ACT,PROT_FEAR,SEE_INVIS,SUST_DEX,SUST_STR|DEX=4,RES_DISEN=1,RES_FIRE=1,STR=4|FIRE_3|EVIL_2,ORC_3,TROLL_3,UNDEAD_3||FIRE_BALL72|40+0d0||189||
            'Anguirel'|TV_SWORD|Long Sword|20|130|40000|3|20|127|2d5|10|12|0|0|AGGRAVATE,FREE_ACT,SEE_INVIS|BLOWS=1,CON=2,LIGHT=1,RES_DARK=1,RES_ELEC=1,RES_LIGHT=1,SPEED=3,STR=2|POIS_3|DEMON_3,EVIL_2|||||166||
            'Elvagil'|TV_SWORD|Long Sword|1|130|30000|50|10|50|2d5|12|12|0|0|FEATHER,SEE_INVIS|DEX=2,STEALTH=2||ORC_3,TROLL_3|||||104||
            'Aranrúth'|TV_SWORD|Broad Sword|20|150|50000|2|20|100|3d5|20|12|0|0|FEATHER,FREE_ACT,SLOW_DIGEST|DEX=4,RES_COLD=1||DEMON_3,ORC_3||COLD_BOLT2|50+0d0||198||
            'Glamdring'|TV_SWORD|Broad Sword|20|150|40000|5|20|80|2d5|10|15|0|0|BLESSED,SLOW_DIGEST|LIGHT=1,RES_FIRE=1,RES_LIGHT=1,SEARCH=1|FIRE_3|DEMON_3,EVIL_2,ORC_3|||||126||
            'Aeglin'|TV_SWORD|Broad Sword|20|150|45000|3|20|100|2d5|12|16|0|0|BLESSED,PROT_BLIND,SLOW_DIGEST|LIGHT=1,RES_ELEC=1,SEARCH=1|ELEC_3|GIANT_3,ORC_3,TROLL_3|||||192||
            'Orcrist'|TV_SWORD|Broad Sword|20|150|40000|5|20|80|2d5|10|15|0|0|BLESSED,SLOW_DIGEST|LIGHT=1,RES_COLD=1,RES_DARK=1,SEARCH=1|COLD_3|DRAGON_3,EVIL_2,ORC_3|||||120||
            'Calris'|TV_SWORD|Bastard Sword|30|140|100000|7|30|127|3d7|0|20|0|0|AGGRAVATE|CON=5,RES_DISEN=1||DEMON_3,DRAGON_5,EVIL_2,TROLL_3|air swing=30||||150||
            of Éowyn|TV_SWORD|Bastard Sword|30|140|120000|3|30|127|4d4|12|16|0|0|PROT_FEAR|RES_COLD=1,RES_DARK=1,RES_NETHER=1,STEALTH=2,STR=4||ANIMAL_2,EVIL_2,GIANT_3,UNDEAD_5|||||177||
            'Aglarang'|TV_SWORD|Katana|30|50|40000|4|30|100|6d6|10|10|0|0|SUST_DEX|BLOWS=1,DEX=5,SPEED=5|||||||171||
            'Gurthang'|TV_SWORD|Zweihander|30|200|100000|3|30|100|3d6|13|17|0|0|FREE_ACT,REGEN,SLOW_DIGEST|RES_FIRE=1,RES_POIS=1,STR=2|FIRE_3,POIS_3|DRAGON_5|||||152||
            'Zarcuthra'|TV_SWORD|Zweihander|30|240|200000|1|30|127|3d8|19|21|0|0|AGGRAVATE,FREE_ACT,SEE_INVIS|INFRA=2,RES_CHAOS=1,RES_FIRE=1,STR=4|FIRE_3|ANIMAL_2,DEMON_3,DRAGON_5,EVIL_2,GIANT_3,ORC_3,TROLL_3,UNDEAD_3|||||158||
            'Mormegil'|TV_SWORD|Zweihander|30|250|10000|7|30|100|3d6|-15|-15|0|-10|AGGRAVATE,DRAIN_EXP,HOLD_LIFE,SEE_INVIS|SPEED=-10|POIS_3|DRAGON_5,UNDEAD_3|||||177||
            'Crisdurian'|TV_SWORD|Executioner's Sword|40|260|100000|4|40|127|4d6|18|19|0|0|SEE_INVIS|||DRAGON_3,EVIL_2,GIANT_3,ORC_3,TROLL_3,UNDEAD_3|||||176||
            'Doomcaller'|TV_SWORD|Blade of Chaos|70|180|200000|4|70|127|4d7|18|28|0|-50|AGGRAVATE,FREE_ACT,SEE_INVIS,TELEPATHY|RES_ACID=1,RES_CHAOS=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1|COLD_3|ANIMAL_2,DEMON_3,DRAGON_5,EVIL_2,TROLL_3|||||208||
            of Gothmog|TV_HAFTED|Whip|60|90|25000|4|60|127|6d3|13|15|0|0|AGGRAVATE|DEX=-3,INT=-3,LIGHT=1,RES_DARK=1,RES_ELEC=1,RES_FIRE=3,STR=3,WIS=-3|FIRE_3|ANIMAL_2,DRAGON_5,GIANT_3,TROLL_3||FIRE_BALL|15+0d0||89||
            of Fundin Bluecloak|TV_HAFTED|Ball-and-Chain|65|130|60000|2|65|127|4d4|13|17|0|10|HOLD_LIFE|LIGHT=1,RES_ELEC=1,RES_FIRE=1,RES_NETHER=1,STR=4,WIS=4||EVIL_2,UNDEAD_3||DISPEL_EVIL|100+1d100||99||
            'Bloodspike'|TV_HAFTED|Morning Star|20|150|30000|3|20|75|2d6|8|22|0|0|SEE_INVIS|RES_NEXUS=1,STR=4|POIS_3|ANIMAL_2,ORC_3,TROLL_3|||||106||
            'Firestar'|TV_HAFTED|Morning Star|25|150|35000|7|20|100|2d6|15|17|0|2||RES_FIRE=3|FIRE_3|||FIRE_BALL72|20+0d0||88||
            'Totila'|TV_HAFTED|Flail|20|150|55000|12|20|65|3d6|16|12|0|0|PROT_CONF|RES_FIRE=1,SPEED=2,STEALTH=2|FIRE_3|EVIL_2||CONFUSE2|15+0d0||114||
            'Thunderfist'|TV_HAFTED|Two-Handed Great Flail|45|300|160000|3|45|127|3d9|5|18|0|0|PROT_FEAR|CON=3,RES_DARK=1,RES_ELEC=1,RES_FIRE=1,STR=4|ELEC_3,FIRE_3|ANIMAL_2,ORC_3,TROLL_3|||||168||
            'Taratol'|TV_HAFTED|Mace|35|200|50000|7|20|100|3d6|12|12|0|0||RES_ELEC=3|ELEC_3|DRAGON_5||HASTE1|100+1d100||165||
            'Nar-i-vagil'|TV_HAFTED|Quarterstaff|20|150|70000|5|20|80|1d9|10|20|0|0||INT=4,RES_FIRE=1,RES_POIS=1|FIRE_3|ANIMAL_2|||||98||
            'Eriril'|TV_HAFTED|Quarterstaff|15|150|20000|5|20|100|1d9|13|15|0|0|SEE_INVIS|INT=4,LIGHT=1,RES_LIGHT=1,WIS=4||EVIL_2||DETECT_OBJECTS|50+1d50||132||
            of Olórin|TV_HAFTED|Quarterstaff|20|150|130000|1|30|100|2d9|10|13|0|0|HOLD_LIFE,SEE_INVIS|INT=4,RES_FIRE=1,RES_NETHER=1,WIS=4|FIRE_3|DEMON_5,EVIL_2,ORC_3,TROLL_3||PROBING|20+0d0||224||
            of Aulë|TV_HAFTED|Great Hammer|40|120|250000|1|40|127|18d1|19|21|0|5|FREE_ACT,PROT_FEAR,SEE_INVIS|RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,RES_NEXUS=1,TUNNEL=8,WIS=4|ACID_3|DEMON_3,DRAGON_5,EVIL_2,UNDEAD_3|||||217||
            'Deathwreaker'|TV_HAFTED|Mace of Disruption|80|400|400000|3|80|127|7d8|18|18|0|0|AGGRAVATE|RES_CHAOS=1,RES_DARK=1,RES_DISEN=1,RES_FIRE=3,STR=6,TUNNEL=4|FIRE_3|ANIMAL_2,DRAGON_3,EVIL_2,UNDEAD_5|||||303||
            'Aiglos'|TV_POLEARM|Spear|40|50|140000|2|15|100|3d6|15|25|0|5|BLESSED,FREE_ACT,PROT_FEAR,SLOW_DIGEST|DEX=4,RES_COLD=1,WIS=2|COLD_3|EVIL_2,ORC_3,TROLL_3,UNDEAD_5||COLD_BALL100|35+0d0||139||
            of Oromë|TV_POLEARM|Spear|5|50|60000|2|15|127|4d6|15|15|0|0|BLESSED,FEATHER,SEE_INVIS|INFRA=4,INT=4,LIGHT=1,RES_FIRE=1,RES_LIGHT=1,SPEED=4|FIRE_3|ANIMAL_2,GIANT_3||STONE_TO_MUD|5+0d0||119||
            'Nimloth'|TV_POLEARM|Spear|15|50|30000|8|15|65|1d7|11|13|0|0|BLESSED,SEE_INVIS|RES_COLD=1,SPEED=3,STEALTH=3|COLD_3|UNDEAD_3|||||224||
            of Melkor|TV_POLEARM|Spear|65|200|100000|2|65|127|4d6|-12|20|0|0|AGGRAVATE,DRAIN_EXP,PROT_BLIND|RES_DARK=1,RES_LIGHT=1,RES_NETHER=1,STEALTH=-4,WIS=-4|POIS_3||||||180||
            of Wrath|TV_POLEARM|Trident|15|70|90000|3|15|100|3d10|16|18|0|0|BLESSED,SEE_INVIS|DEX=2,RES_DARK=1,RES_LIGHT=1,STR=2|POIS_3|EVIL_2,UNDEAD_5|||||156||
            of Ulmo|TV_POLEARM|Trident|27|70|120000|1|30|127|4d10|15|19|0|0|BLESSED,FREE_ACT,HOLD_LIFE,REGEN,SEE_INVIS,SLOW_DIGEST|DEX=4,RES_ACID=3,RES_NETHER=1||ANIMAL_2,DRAGON_3||TELE_OTHER|50+0d0||213||
            'Osondir'|TV_POLEARM|Halberd|20|140|22000|12|25|80|3d7|16|12|0|0|BLESSED,FEATHER,SEE_INVIS|RES_FIRE=1,RES_SOUND=1,STR=3,WIS=3|FIRE_3|GIANT_3,UNDEAD_3|||||131||
            'Til-i-arc'|TV_POLEARM|Pike|20|160|32000|7|20|80|1d15|10|12|0|10|SLOW_DIGEST,SUST_INT|INT=3,RES_COLD=1,RES_FIRE=1,SPEED=2,STR=3|COLD_3,FIRE_3|DEMON_3,GIANT_3,TROLL_3|||||130||
            of Théoden|TV_POLEARM|Beaked Axe|30|180|40000|7|20|100|2d6|8|10|0|0|SLOW_DIGEST,TELEPATHY|CON=3,WIS=3||DRAGON_3||DRAIN_LIFE2|40+0d0||134||
            of Húrin|TV_POLEARM|Beaked Axe|20|180|90000|7|20|100|3d6|12|15|0|0||CON=2,LIGHT=1,RES_ACID=1,RES_DARK=1,RES_FIRE=1,STR=2|ACID_3|DEMON_5,DRAGON_3,TROLL_3||BERSERKER|80+1d80||327||
            'Barukkheled'|TV_POLEARM|Broad Axe|20|160|50000|12|20|75|2d6|13|19|0|0|SEE_INVIS|CON=3||EVIL_2,GIANT_3,ORC_3,TROLL_3|||||93||
            of Balli Stonehand|TV_POLEARM|Battle Axe|30|170|90000|7|30|100|3d8|8|11|0|5|FEATHER,FREE_ACT,PROT_BLIND,REGEN,SEE_INVIS|CON=3,RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,STEALTH=1,STR=3||DEMON_3,ORC_3,TROLL_3|||||126||
            'Lotharang'|TV_POLEARM|Battle Axe|30|170|21000|7|30|100|2d8|14|13|0|0||BLOWS=1,DEX=3,RES_DISEN=1,STR=3||ORC_3,TROLL_3||CURE_SERIOUS|3+1d3||96||
            'Mundwine'|TV_POLEARM|Lochaber Axe|30|240|30000|12|30|100|3d10|12|17|0|0||RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1||ANIMAL_2,DEMON_3,EVIL_2|||||189||
            of Durin|TV_POLEARM|Great Axe|30|230|150000|1|40|127|4d4|10|20|0|15|FREE_ACT,PROT_FEAR|CON=3,RES_ACID=1,RES_CHAOS=1,RES_DARK=1,RES_FIRE=1,RES_LIGHT=1,STEALTH=-1,STR=3,TUNNEL=5|ACID_3,FIRE_3|DEMON_3,DRAGON_5,ORC_3,TROLL_3|||||193||
            of Eönwë|TV_POLEARM|Great Axe|30|230|200000|1|40|127|5d4|15|18|0|8|BLESSED,FREE_ACT,PROT_FEAR,SEE_INVIS|CON=2,DEX=2,INT=2,RES_COLD=3,STR=2,WIS=2|COLD_3|DEMON_5,EVIL_2,ORC_3,UNDEAD_3||LOSKILL|1000+0d0||189||
            'Avavir'|TV_POLEARM|Scythe|20|180|18000|12|45|100|5d3|18|12|0|30|FREE_ACT,SEE_INVIS|DEX=3,LIGHT=1,RES_COLD=1,RES_FIRE=1,RES_LIGHT=1,SPEED=3|COLD_3,FIRE_3|||RECALL|200+0d0||153||
            of Pain|TV_POLEARM|Glaive|30|300|50000|4|30|127|6d9|0|30|0|0|||||||||150||
            of the Eorlingas|TV_POLEARM|Lance|20|360|55000|4|20|100|2d17|3|21|0|0|PROT_FEAR,SEE_INVIS|DEX=2,SPEED=2,STR=2||EVIL_2,ORC_3,TROLL_3|||||162||
            'Turmil'|TV_HAFTED|Lead-Filled Mace|20|120|30000|7|20|100|4d4|10|11|0|8|BLESSED,REGEN|INFRA=4,LIGHT=1,RES_COLD=3,RES_LIGHT=1,WIS=4|COLD_3|ORC_3||DRAIN_LIFE1|40+0d0||155||
            of Amrod|TV_BOW|Short Bow|25|30|9000|10|30|100|0d0|12|15|0|0|REGEN|CON=2,MIGHT=2,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,STR=2|||||||142||
            of Amras|TV_BOW|Short Bow|25|30|9000|10|30|80|0d0|12|15|0|0|SLOW_DIGEST|DEX=2,INT=2,MIGHT=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,SHOTS=5,SPEED=1,WIS=2|||||||142||
            'Belthronding'|TV_BOW|Long Bow|40|40|35000|5|40|127|0d0|20|22|0|0||DEX=3,RES_DISEN=1,SHOTS=10,SPEED=1,STEALTH=1|||||||174||
            of Bard|TV_BOW|Long Bow|30|40|20000|5|40|127|0d0|17|19|0|0|FREE_ACT|DEX=1,MIGHT=2,SPEED=1|||||||85||
            'Cubragol'|TV_BOW|Light Crossbow|50|110|50000|4|50|127|0d0|10|14|0|0||RES_FIRE=1,SPEED=10|FIRE_3||||||95||
            of Umbar|TV_BOW|Heavy Crossbow|45|200|35000|5|60|127|4d1|18|18|0|0|AGGRAVATE,PROT_BLIND|CON=1,MIGHT=2,RES_DARK=1,RES_ELEC=1,RES_LIGHT=1,STR=1||||ARROW|20+1d20||131||
            of Erebor|TV_DIGGING|Pick|55|180|30000|20|55|100|4d3|5|20|0|0|SUST_STR|CON=3,LIGHT=1,RES_CHAOS=1,RES_DARK=1,RES_LIGHT=1,STR=3,TUNNEL=5|ACID_3|DEMON_3,ORC_3,TROLL_3|||||127||
            of Náin|TV_DIGGING|Mattock|10|240|30000|12|60|100|2d8|12|18|0|0||INFRA=4,RES_DARK=1,RES_DISEN=1,SEARCH=4,STR=4,TUNNEL=6||DRAGON_3,GIANT_3,ORC_3,TROLL_3||STONE_TO_MUD|2+0d0||258||
            of Fëanor|TV_BOOTS|Pair of Leather Boots|30|20|300000|1|40|127|1d1|0|0|2|20||RES_NEXUS=1,SPEED=15||||HASTE1|200+0d0||302||
            'Dal-i-thalion'|TV_BOOTS|Pair of Leather Boots|10|20|40000|4|50|100|1d1|0|0|2|15|FREE_ACT,PROT_CONF,SUST_CON|DEX=5,RES_NETHER=1,SPEED=5||||REM_FEAR_POIS|5+0d0||117||
            of Wormtongue|TV_BOOTS|Pair of Leather Boots|10|20|17000|8|15|80|1d1|-1|-1|2|0|FEATHER,TRAP_IMMUNE|DEX=2,INT=2,MOVES=1,STEALTH=2||||TELE_PHASE|20+0d0||172||
            of Radagast|TV_BOOTS|Pair of Leather Boots|10|20|7000|8|15|70|1d1|0|0|2|12|FEATHER,FREE_ACT|INFRA=5,RES_COLD=1,STEALTH=3,WIS=1|||||||134||
            of Thrór|TV_BOOTS|Pair of Steel Shod Boots|30|60|12000|5|30|100|1d1|0|0|7|20|PROT_FEAR|CON=3,SPEED=3,STEALTH=-1,STR=3|||||||107||
            'Stormwalker'|TV_BOOTS|Pair of Mithril Shod Boots|30|40|40000|3|60|127|1d1|0|0|8|24||RES_ELEC=3,RES_SOUND=1,SPEED=6||||BERSERKER|100+0d0||357||
            of Thranduil|TV_HELM|Hard Leather Cap|50|15|50000|14|40|100|0d0|0|0|2|10|PROT_BLIND,TELEPATHY|INT=2,WIS=2|||||||91||
            of Thengel|TV_HELM|Metal Cap|10|20|22000|18|10|100|1d1|0|0|3|12|PROT_CONF|WIS=3|||||||138||
            of Celebrimbor|TV_HELM|Metal Cap|55|20|45000|8|55|100|1d1|0|0|3|18||DEX=2,INT=2,RES_ACID=1,RES_DISEN=1,RES_FIRE=1,RES_SHARD=1,SEARCH=3|||||||171||
            of Dor-Lómin|TV_HELM|Iron Helm|40|50|300000|5|40|127|1d3|0|0|7|20|PROT_FEAR,SEE_INVIS,TELEPATHY|CON=4,DEX=2,RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,STEALTH=-1,STR=4|||||||252||
            'Holhenneth'|TV_HELM|Iron Helm|20|50|100000|18|20|100|1d3|0|0|7|10|PROT_BLIND,PROT_CONF,SEE_INVIS|INT=2,SEARCH=2,WIS=2||||DETECT_ALL|55+1d55||78||
            of Gorlim|TV_HELM|Iron Helm|20|75|1|18|20|75|1d3|8|8|7|10|AGGRAVATE,FREE_ACT,PROT_FEAR,SEE_INVIS|INT=-3,SEARCH=-5,WIS=-3|||||||84||
            of Hammerhand|TV_HELM|Steel Helm|20|60|45000|11|40|127|1d3|0|0|9|20|FREE_ACT|CON=3,DEX=3,RES_ACID=1,RES_COLD=1,RES_DARK=1,RES_NEXUS=1,STEALTH=-2,STR=3|||||||263||
            of Berúthiel|TV_CROWN|Iron Crown|40|20|1|8|45|100|1d1|0|0|0|20|FREE_ACT,SEE_INVIS,TELEPATHY|CON=-5,DEX=-3,STR=-3|||||||149||
            of Gondor|TV_CROWN|Golden Crown|40|30|100000|5|45|127|1d1|0|0|0|15|PROT_BLIND,PROT_CONF,PROT_STUN,REGEN,SEE_INVIS|CON=3,LIGHT=1,RES_COLD=1,RES_FIRE=1,RES_LIGHT=1,STR=3,WIS=2||||HEAL1|250+0d0||110||
            of Númenor|TV_CROWN|Jewel Encrusted Crown|60|40|50000|5|60|127|1d1|0|0|0|18|FREE_ACT,PROT_BLIND,PROT_STUN,SEE_INVIS|DEX=2,INT=3,LIGHT=1,RES_COLD=1,RES_DARK=1,RES_LIGHT=1,RES_SHARD=1,SEARCH=3|||||||115||
            'Hithlomir'|TV_SOFT_ARMOR|Soft Leather Armour|20|80|45000|20|20|80|0d0|0|0|10|20||RES_ACID=1,RES_COLD=1,RES_DARK=1,RES_ELEC=1,RES_FIRE=1,RES_NETHER=1,STEALTH=3|||||||101||
            of Himring|TV_SOFT_ARMOR|Hard Leather Armour|30|100|35000|20|25|90|0d0|0|0|20|15||RES_CHAOS=1,RES_NETHER=1,RES_POIS=1||||PROTEVIL|100+1d100||139||
            'Thalkettoth'|TV_SOFT_ARMOR|Leather Scale Mail|20|60|25000|20|30|100|1d1|-1|0|20|25|FREE_ACT|DEX=3,RES_ACID=1,RES_SHARD=1,SPEED=3|||||||143||
            of Arvedui|TV_HARD_ARMOR|Chain Mail|20|220|32000|30|20|75|1d4|-2|0|40|15||RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,RES_NEXUS=1,RES_SHARD=1,STR=2|||||||166||
            of Caspanion|TV_HARD_ARMOR|Augmented Chain Mail|25|270|40000|11|35|100|1d4|-2|0|45|20|PROT_CONF|CON=3,INT=2,RES_ACID=1,RES_POIS=1,WIS=2||||DESTROY_DOORS|10+0d0||219||
            of the Rohirrim|TV_HARD_ARMOR|Metal Brigandine Armour|30|200|30000|30|45|100|1d4|0|0|50|15|PROT_CONF,PROT_FEAR|DEX=2,RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,RES_SOUND=1,STR=2|||||||211||
            of Isildur|TV_HARD_ARMOR|Full Plate Armour|30|300|50000|30|55|127|2d4|0|0|75|25|PROT_CONF|CON=1,RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,RES_NEXUS=1,RES_SOUND=1|||||||130||
            'Belegennon'|TV_HARD_ARMOR|Mithril Chain Mail|20|150|105000|30|55|127|1d4|-1|0|35|20||DAM_RED=5,RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,RES_POIS=1||||TELE_PHASE|2+0d0||300||
            of Celeborn|TV_HARD_ARMOR|Mithril Plate Mail|40|250|150000|30|65|127|2d4|-3|0|65|25||RES_ACID=1,RES_COLD=1,RES_DARK=1,RES_DISEN=1,RES_ELEC=1,RES_FIRE=1,STR=3||||BANISHMENT|500+0d0||177||
            'Soulkeeper'|TV_HARD_ARMOR|Adamantite Plate Mail|75|420|300000|11|75|127|2d4|-4|0|90|20|HOLD_LIFE,PROT_FEAR,SUST_CON|CON=2,RES_ACID=1,RES_CHAOS=1,RES_COLD=1,RES_DARK=1,RES_NETHER=1,RES_NEXUS=1||||HEAL2|444+0d0||159||
            'Colluin'|TV_CLOAK|Cloak|12|10|50000|2|5|100|0d0|0|0|1|15||RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1,RES_POIS=1||||RESIST_ALL|111+0d0||81||
            'Holcolleth'|TV_CLOAK|Cloak|13|10|18000|5|5|100|0d0|0|0|1|4||INT=2,RES_ACID=1,STEALTH=3,WIS=2||||SLEEPII|55+0d0||146||
            of Thingol|TV_CLOAK|Cloak|62|10|35000|5|5|100|0d0|0|0|1|18|FREE_ACT|DEX=3,RES_ACID=1,RES_COLD=1,RES_FIRE=1||||RECHARGE|70+0d0||122||
            of Thorongil|TV_CLOAK|Cloak|5|10|8000|10|5|75|0d0|0|0|1|10|FREE_ACT,PROT_FEAR,SEE_INVIS|RES_ACID=1|||||||149||
            'Colannon'|TV_CLOAK|Cloak|26|10|20000|5|5|100|0d0|0|0|1|15||RES_NEXUS=1,SPEED=2,STEALTH=2||||TELE_LONG|45+0d0||135||
            of Lúthien|TV_CLOAK|Elven Cloak|40|5|45000|2|40|127|0d0|0|0|6|20||INT=4,RES_ACID=1,RES_COLD=1,RES_FIRE=1,SPEED=2,STEALTH=3,WIS=4||||RESTORE_LIFE|250+0d0||216||
            of Tuor|TV_CLOAK|Ethereal Cloak|40|0|35000|2|70|127|0d0|0|0|6|12|FREE_ACT,SEE_INVIS|DEX=4,RES_ACID=3,STEALTH=4|||||||161||
            'Cambeleg'|TV_GLOVES|Set of Leather Gloves|10|5|36000|3|10|100|0d0|8|8|1|15|FREE_ACT|CON=2,STR=2|||||||53||
            'Cammithrim'|TV_GLOVES|Set of Leather Gloves|10|5|30000|18|10|80|0d0|5|5|1|10|FREE_ACT,SUST_CON|LIGHT=1,RES_LIGHT=1||||MISSILE|2+0d0||109||
            'Paurhach'|TV_GLOVES|Set of Gauntlets|1|25|15000|40|10|60|1d1|0|0|3|14|REGEN|RES_FIRE=1||||FIRE_BOLT|8+1d8||56||
            'Paurnimmen'|TV_GLOVES|Set of Gauntlets|1|25|13000|5|50|127|1d1|0|0|3|14|SLOW_DIGEST|RES_COLD=1|COLD_2|||COLD_BOLT|7+1d7||48||
            'Pauraegen'|TV_GLOVES|Set of Gauntlets|1|25|11000|23|10|75|1d1|0|0|3|14||LIGHT=1,RES_ELEC=1,RES_LIGHT=1||||ELEC_BOLT|6+1d6||68||
            'Paurnen'|TV_GLOVES|Set of Gauntlets|1|25|12000|30|10|60|1d1|3|3|3|14|FEATHER|RES_ACID=1||||ACID_BOLT|5+1d5||76||
            'Camlost'|TV_GLOVES|Set of Gauntlets|10|25|0|5|10|100|1d1|-12|-12|3|0|AGGRAVATE,DRAIN_EXP,FREE_ACT|DEX=-3,RES_DISEN=1,RES_FIRE=1,STR=-3|||||||133||
            of Eöl|TV_GLOVES|Set of Gauntlets|55|25|40000|3|55|127|1d1|0|0|3|14|AGGRAVATE,FEATHER,FREE_ACT|INT=3,RES_DARK=1,RES_ELEC=1,RES_FIRE=3,RES_POIS=1||||MANA_BOLT|30+1d30||108||
            of Fingolfin|TV_GLOVES|Set of Caestus|40|40|110000|3|40|127|1d1|10|10|5|20|FREE_ACT|DEX=4,RES_ACID=1||||ARROW|30+1d30|Your {kind} grow{s} magical spikes...|141||
            of Elros|TV_SHIELD|Wicker Shield|40|30|60000|10|50|127|1d1|0|0|2|20|HOLD_LIFE,PROT_CONF|CON=4,INT=1,RES_ELEC=1,RES_SHARD=1,WIS=1|||||||128||
            of Thorin|TV_SHIELD|Small Metal Shield|40|65|60000|14|40|127|1d2|0|0|5|25|FREE_ACT,PROT_FEAR|CON=4,RES_ACID=3,RES_CHAOS=1,RES_SOUND=1,STEALTH=-1,STR=3|||||||135||
            of Celegorm|TV_SHIELD|Leather Shield|30|60|12000|28|30|100|1d3|0|0|8|20|PROT_BLIND|RES_ACID=1,RES_COLD=1,RES_DARK=1,RES_ELEC=1,RES_FIRE=1,RES_LIGHT=1|||||||185||
            of the Haradrim|TV_SHIELD|Leather Shield|35|90|25000|10|35|127|1d3|5|5|9|15|PROT_BLIND,PROT_FEAR,SUST_CON,SUST_STR|CON=2,RES_POIS=1,STEALTH=-2,STR=2||||BERSERKER|50+0d0||169||
            of Anárion|TV_SHIELD|Large Metal Shield|40|120|160000|11|40|100|1d5|0|0|12|20|SUST_CON,SUST_DEX,SUST_INT,SUST_STR,SUST_WIS|RES_ACID=1,RES_COLD=1,RES_ELEC=1,RES_FIRE=1|||||||98||
            of Eärendil|TV_SHIELD|Knight's Shield|32|160|90000|6|65|127|1d6|0|0|10|15|PROT_BLIND|LIGHT=1,RES_DARK=1,RES_ELEC=1,RES_FIRE=1,RES_NETHER=1||||CURE_TEMP|100+0d0|Your {kind} throbs deep blue...|130||
            of Gil-galad|TV_SHIELD|Mithril Shield|30|80|65000|25|70|127|1d4|0|0|20|20|SUST_DEX,SUST_WIS|LIGHT=1,RES_ACID=1,RES_DARK=1,RES_DISEN=1,RES_ELEC=1,WIS=5||||STARLIGHT2|100+0d0||138||
            of Barahir|TV_RING|Ring|50|2|65000|4|50|100||0|0|0|0||CON=1,DEX=1,INT=1,RES_DARK=1,RES_POIS=1,STEALTH=1,STR=1,WIS=1|||||||128|=|d
            of Tulkas|TV_RING|Band|60|2|150000|2|70|127||0|0|0|0|PROT_FEAR|CON=4,DEX=4,STR=4||||HASTE2|150+1d150||61|=|d
            'Narya'|TV_RING|Ring of Fire|30|2|100000|2|70|127|0d0|2|2|0|0|FREE_ACT,PROT_FEAR,REGEN,SEE_INVIS,SLOW_DIGEST,SUST_CON,SUST_STR,TELEPATHY|CON=1,DEX=1,INT=1,RES_FIRE=3,SPEED=5,STR=1,WIS=1||||PROTEVIL|200+4d50|{name} glows deep red...|175|=|d
            'Nenya'|TV_RING|Ring of Adamant|40|2|200000|2|80|127|0d0|3|3|0|0|FEATHER,FREE_ACT,HOLD_LIFE,PROT_BLIND,REGEN,SEE_INVIS,SUST_CON,SUST_INT,SUST_WIS,TELEPATHY|CON=2,DEX=2,INT=2,RES_COLD=3,SPEED=5,STR=2,WIS=2||||RESTORE_LIFE|200+2d50|{name} glows bright white...|178|=|d
            'Vilya'|TV_RING|Ring of Firmament|80|2|300000|1|90|127|0d0|5|5|0|0|FEATHER,FREE_ACT,HOLD_LIFE,REGEN,SEE_INVIS,SLOW_DIGEST,SUST_CON,SUST_DEX,SUST_INT,TELEPATHY|CON=3,DEX=3,INT=3,RES_DARK=1,RES_ELEC=3,RES_POIS=1,SPEED=5,STR=3,WIS=3||||HEAL2|200+2d50|{name} glows deep blue...|250|=|d
            'The One Ring'|TV_RING|Ring of Power|75|2|5000000|1|100|127|0d0|15|15|0|0|AGGRAVATE,DRAIN_EXP,REGEN,SEE_INVIS,STICKY,SUST_CON,SUST_DEX,SUST_INT,SUST_STR,SUST_WIS,TELEPATHY|CON=5,DEX=5,INT=5,RES_ACID=3,RES_COLD=3,RES_DARK=1,RES_DISEN=1,RES_ELEC=3,RES_FIRE=3,RES_NETHER=1,RES_POIS=1,SPEED=5,STR=5,WIS=5||||BIZARRE|200+9d50||304|=|y
            of Carlammas|TV_AMULET|Amulet|30|3|60000|10|50|100||0|0|0|0||CON=3,RES_FIRE=1,STR=1||||PROTEVIL|225+1d225||73|\"|d
            of Ingwë|TV_AMULET|Pendant|65|3|90000|3|65|127||0|0|0|0|FREE_ACT,PROT_CONF,SEE_INVIS|INFRA=4,INT=3,RES_ACID=1,RES_COLD=1,RES_ELEC=1,WIS=3||||DISPEL_EVIL|50+1d50||97|\"|d
            of the Dwarves|TV_AMULET|Necklace|50|3|75000|2|50|127||0|0|0|0|FREE_ACT,PROT_FEAR,REGEN,SEE_INVIS|CON=3,INFRA=5,LIGHT=1,STR=3|||||||299|\"|y
            'Elessar'|TV_AMULET|Elfstone|60|3|40000|2|60|127|0d0|0|0|0|10|PROT_FEAR|RES_FIRE=1,RES_POIS=1,SPEED=2,STR=2,WIS=2||||HEAL1|200+0d0||196|\"|g
            'Evenstar'|TV_AMULET|Jewel|40|3|25000|2|30|70||0|0|0|0|HOLD_LIFE,REGEN,SUST_CON,SUST_WIS|RES_COLD=1,RES_DARK=1,RES_NETHER=1,WIS=2||||RESTORE_LIFE|150+0d0||90|\"|w
            'Razorback'|TV_DRAG_ARMOR|Multi-Hued Dragon Scale Mail|60|200|400000|11|90|127|2d4|-4|0|50|25|AGGRAVATE,FREE_ACT,SEE_INVIS|LIGHT=1,RES_ACID=1,RES_COLD=1,RES_DARK=1,RES_DISEN=1,RES_ELEC=3,RES_FIRE=1,RES_LIGHT=1,RES_POIS=1||||STAR_BALL|50+0d0||180||
            'Mediator'|TV_DRAG_ARMOR|Balance Dragon Scale Mail|60|250|400000|8|95|127|2d4|-4|0|60|25|FREE_ACT,REGEN,SLOW_DIGEST|RES_CHAOS=1,RES_DISEN=1,RES_NEXUS=1,RES_SHARD=1,RES_SOUND=1||||STAR_BALL|50+0d0||135||
            'Bladeturner'|TV_DRAG_ARMOR|Power Dragon Scale Mail|55|250|500000|6|100|127|2d4|-8|0|80|35|HOLD_LIFE,PROT_BLIND,PROT_CONF,PROT_FEAR,REGEN|RES_ACID=1,RES_CHAOS=1,RES_COLD=1,RES_DARK=1,RES_DISEN=1,RES_ELEC=1,RES_FIRE=1,RES_LIGHT=1,RES_NETHER=1,RES_NEXUS=1,RES_POIS=1,RES_SHARD=1,RES_SOUND=1||||RAGE_BLESS_RESIST|50+0d0||143||
            'Grond'|TV_HAFTED|Mighty Hammer|100|1000|500000|0|100|100|9d9|5|25|0|10|AGGRAVATE,IMPACT,SEE_INVIS,TELEPATHY|||ANIMAL_2,DEMON_5,DRAGON_5,EVIL_2,ORC_3,TROLL_3,UNDEAD_5|||||143||
            of Morgoth|TV_CROWN|Massive Iron Crown|100|400|10000000|0|100|100|1d1|0|0|0|0|PROT_CONF,PROT_FEAR,SEE_INVIS,STICKY,TELEPATHY|CON=50,DEX=50,INFRA=50,INT=50,LIGHT=1,RES_ACID=1,RES_COLD=1,RES_DARK=1,RES_ELEC=1,RES_FIRE=1,RES_LIGHT=1,RES_NETHER=1,RES_NEXUS=1,RES_POIS=1,STR=50,WIS=50|||||||181||
            """;
}
