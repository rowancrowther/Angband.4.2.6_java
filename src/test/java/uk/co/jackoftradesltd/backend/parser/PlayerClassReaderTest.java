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
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.game.globals.registry.PlayerRegistry;
import uk.co.jackoftradesltd.middle.magic.ClassMagic;
import uk.co.jackoftradesltd.middle.magic.MagicBook;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;
import uk.co.jackoftradesltd.middle.player.PlayerClass;
import uk.co.jackoftradesltd.middle.player.StartItem;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionEnum;
import uk.co.jackoftradesltd.middle.player.enums.PlayerSkill;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link PlayerClassReader}: file text ->
 * {@code PlayerClassLexer}/{@code PlayerClassGrammar} ->
 * {@link uk.co.jackoftradesltd.backend.parser.playerclass.PlayerClassParseRecord} ->
 * {@link uk.co.jackoftradesltd.backend.parser.playerclass.PlayerClassAssembler} -> {@link PlayerClass}.
 *
 * <p>The class assembler is the deepest cross-referencing loader in the port: for casters it
 * descends class -&gt; magic -&gt; book -&gt; spell -&gt; effect, resolving three registries through
 * the domain registries along the way — magic {@link uk.co.jackoftradesltd.middle.magic.MagicRealm}s (a
 * book's {@code realm}), {@link uk.co.jackoftradesltd.middle.objects.ObjectBase}s (a book's object base,
 * used to synthesise the book's {@link uk.co.jackoftradesltd.middle.objects.ObjectKind}), and
 * {@link uk.co.jackoftradesltd.middle.player.PlayerShape}s (every {@code SHAPECHANGE} spell effect).
 * {@link #seed()} loads the real {@code realm.txt}, {@code object_base.txt} and {@code shape.txt}
 * through their own readers and injects them into the private static registries by reflection,
 * restoring them afterwards so no global state leaks to other suites.
 *
 * <p>The suite has five parts:
 * <ol>
 *   <li><b>The happy path</b> — the real {@code class.txt} loads all nine classes with no errors
 *       (itself proof the whole descent resolved), plus targeted field checks and a synthetic
 *       minimal caster built from scratch.</li>
 *   <li><b>Every reachable load-stopping error</b> — one focused test per place the pipeline can
 *       refuse a record and end the load. See the note below on what "reachable" means here.</li>
 *   <li><b>Two different errors on one path</b> — two distinct bad lines in one block, proving
 *       the first stops the load and the second is never reached, as C quits on the first.</li>
 *   <li><b>The reader contract</b> — what {@link PlayerClassReader} itself promises: classes in
 *       file order, {@code parse} agreeing with {@code parseWithResults}, a missing file as an
 *       {@link IOException}, and a hard grammar error returning no classes.</li>
 *   <li><b>Where the grammar or assembler meets {@code init.c}</b> — inputs C accepts, refuses or
 *       treats in a particular way (flag-list separators, repeated {@code magic:}, spell caps,
 *       effect lines), each pinned as C behaves or as a recorded deviation.</li>
 * </ol>
 *
 * <p><b>What is deliberately not tested:</b> the assemblers guard every numeric field with a
 * {@code NumberFormatException} catch, but each of those fields is lexed as an integer token
 * (INTEGER / DELIM_INTEGER / PROP_INT), so a non-numeric value is rejected by the <em>grammar</em>
 * as a hard syntax error and never reaches the {@code parseInt}. Those catches are therefore
 * defensive and unreachable through a data file; a file cannot exercise them. The same is true of the
 * stat/skill enum-name guards — the grammar hard-codes those key names ({@code STAT_STR},
 * {@code SKILL_TO_HIT_MELEE}, …), so they are always valid.
 *
 * <p>{@link PlayerClass} exposes no getters, so field-level assertions read its private fields
 * reflectively via {@link #field}.
 *
 * <p>Test class PlayerClassReaderTest coded before 261105, updated on 261105 for the removal of the
 * soft-error path, on 261212 for the five-part description, and on 261220 for the {@code equip:}
 * numeric-form tests.
 *
 * @author Rowan Crowther
 */
class PlayerClassReaderTest {

    private static final String CLASS_FILE = "lib/gamedata/class.txt";
    private static final String REALM_FILE = "lib/gamedata/realm.txt";
    private static final String OBJECT_BASE_FILE = "lib/gamedata/object_base.txt";
    private static final String SHAPE_FILE = "lib/gamedata/shape.txt";

    private static Object savedRealms, savedObjectBases, savedShapes, savedObjectKinds;

    /**
     * The one shared load of the real file; the happy-path tests assert against this.
     */
    private static ParseResult<PlayerClass> result;

    @TempDir
    Path tempDir;

    /**
     * Seeds the registries the class assembler resolves against — realms, object bases, player
     * shapes and object kinds — then loads the real {@code class.txt} once for the happy-path tests.
     *
     * <p>The object kinds are minimal stand-ins, one per distinct tval and subtype named by an
     * {@code equip:} line of {@code class.txt}, because {@code ClassEquipAssembler} resolves every
     * subtype as C's {@code parse_class_equip()} does and loading the real {@code object.txt}
     * would drag in the slay, brand and curse loaders. Reading the pairs from the file keeps the
     * seed from drifting from the data.
     */
    @BeforeAll
    static void seed() throws Exception {
        savedRealms = setStatic("realms", new RealmReader().parse(REALM_FILE));
        savedObjectBases = setStatic("objectBases", new ObjectBaseReader().parse(OBJECT_BASE_FILE));
        savedShapes = setStatic("playerShapes", new ShapeReader().parse(SHAPE_FILE));
        savedObjectKinds = setStatic("objectKinds", equipKinds());

        result = new PlayerClassReader().parseWithResults(CLASS_FILE);
    }

    /**
     * Restores the registries mutated by {@link #seed()} so the shared static state on
     * the registries do not leak into other test suites.
     */
    @AfterAll
    static void restore() throws Exception {
        setStatic("realms", savedRealms);
        setStatic("objectBases", savedObjectBases);
        setStatic("playerShapes", savedShapes);
        setStatic("objectKinds", savedObjectKinds);
    }

    /**
     * Builds one bare {@link ObjectKind} for each distinct tval and subtype named by an
     * {@code equip:} line of {@code class.txt}. Only the tval and the subtype name are set, which
     * is all {@code ObjectRegistry.lookupObjectKind(TValue, String)} compares.
     */
    private static List<ObjectKind> equipKinds() throws Exception {
        Set<String> pairs = new LinkedHashSet<>();
        for (String line : Files.readAllLines(Path.of(CLASS_FILE))) {
            if (!line.startsWith("equip:")) continue;
            String[] parts = line.split(":");
            pairs.add(parts[1] + ":" + parts[2]);
        }

        List<ObjectKind> kinds = new ArrayList<>();
        for (String pair : pairs) {
            String[] parts = pair.split(":", 2);
            ObjectKind kind = new ObjectKind();
            field(kind, ObjectKind.class, "tValue", TValue.fromName(parts[0]));
            field(kind, ObjectKind.class, "sValueName", parts[1]);
            kinds.add(kind);
        }
        return kinds;
    }

    // ---- fixture + reflection helpers ------------------------------------

    /**
     * Writes {@code content} to a temp file and drives it through the reader.
     */
    private ParseResult<PlayerClass> load(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return new PlayerClassReader().parseWithResults(file.toString());
    }

    /**
     * Writes {@code content} to a temp file and drives it through the reader, expecting the
     * assembler to stop the load, and returns what it threw. The message names the file, so the
     * path is returned through {@link DataFileParseException#getMessage()}.
     */
    private DataFileParseException loadAndStop(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return assertThrows(DataFileParseException.class,
                () -> new PlayerClassReader().parseWithResults(file.toString()));
    }


    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    private static void field(Object target, Class<?> owner, String name, Object value) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(target);
    }

    private static <T> T field(PlayerClass c, String name) throws Exception {
        return field(c, PlayerClass.class, name);
    }

    private static PlayerClass byName(List<PlayerClass> classes, String name) throws Exception {
        for (PlayerClass c : classes) {
            if (name.equals(field(c, "name"))) return c;
        }
        return null;
    }

    private static PlayerClass byName(String name) throws Exception {
        return byName(result.items(), name);
    }

    // =====================================================================
    // (1) HAPPY PATH
    // =====================================================================

    @Test
    void realFileLoadsAllNineClassesWithNoErrors() {
        // A clean load is the end-to-end proof: any unresolved realm, book base or shapechange
        // target would have thrown and ended the load.
        assertEquals(9, result.items().size());
    }

    @Test
    void everyExpectedClassIsPresent() throws Exception {
        for (String name : List.of("Warrior", "Mage", "Druid", "Priest", "Necromancer",
                "Paladin", "Rogue", "Ranger", "Blackguard")) {
            assertNotNull(byName(name), () -> "missing class: " + name);
        }
    }

    @Test
    void warriorIsANonCasterWithItsScalarsAndFlags() throws Exception {
        PlayerClass warrior = byName("Warrior");
        assertNotNull(warrior);

        // Non-casters get the ClassMagic.NONE sentinel, not null.
        ClassMagic magic = field(warrior, "magic");
        assertSame(ClassMagic.NONE, magic);
        assertFalse(magic.isCaster());

        assertEquals(6, (int) field(warrior, "maxAttacks"));    // max-attacks:6
        assertEquals(30, (int) field(warrior, "minWeight"));    // min-weight:30
        assertEquals(5, (int) field(warrior, "attMultiplier")); // strength-multiplier:5

        List<String> titles = field(warrior, "titles");
        assertEquals(10, titles.size());
        assertEquals("Rookie", titles.getFirst());
        assertEquals("Lord", titles.getLast());

        Flag<PlayerFlag> pf = field(warrior, "pFlags");
        assertTrue(pf.has(PlayerFlag.PF_NO_MANA));       // player-flags:... NO_MANA ...
        assertTrue(pf.has(PlayerFlag.PF_SHIELD_BASH));
    }

    @Test
    void warriorStatsAndSkillsAreParsedIncludingNegatives() throws Exception {
        PlayerClass warrior = byName("Warrior");

        // stats:3:-2:-2:2:2  ->  STR INT WIS DEX CON
        Map<Stats, Integer> stats = field(warrior, "stats");
        assertEquals(3, (int) stats.get(Stats.STAT_STR));
        assertEquals(-2, (int) stats.get(Stats.STAT_INT));
        assertEquals(-2, (int) stats.get(Stats.STAT_WIS));
        assertEquals(2, (int) stats.get(Stats.STAT_DEX));
        assertEquals(2, (int) stats.get(Stats.STAT_CON));

        // skill-melee:70:45  -> base 70 into classSkills, increment 45 into extraSkills
        Map<PlayerSkill, Integer> base = field(warrior, "classSkills");
        Map<PlayerSkill, Integer> extra = field(warrior, "extraSkills");
        assertEquals(70, (int) base.get(PlayerSkill.SKILL_TO_HIT_MELEE));
        assertEquals(45, (int) extra.get(PlayerSkill.SKILL_TO_HIT_MELEE));
    }

    @Test
    void mageIsACasterWithAllFiveBooksAndTheirSpells() throws Exception {
        PlayerClass mage = byName("Mage");
        assertNotNull(mage);

        ClassMagic magic = field(mage, "magic");
        assertNotSame(ClassMagic.NONE, magic);
        assertTrue(magic.isCaster());

        // magic:1:300:5  -> firstSpellLevel 1, spellWeight 300, numBooks 5
        assertEquals(1, (int) field(magic, ClassMagic.class, "firstSpellLevel"));
        assertEquals(300, (int) field(magic, ClassMagic.class, "spellWeight"));
        assertEquals(5, (int) field(magic, ClassMagic.class, "numBooks"));

        List<MagicBook> books = field(magic, ClassMagic.class, "magicBooks");
        assertEquals(5, books.size());

        // [First Spells] declares 7 spells; totalSpells sums getNumOfSpells across the books.
        assertEquals(7, books.getFirst().getNumOfSpells());
        int expectedTotal = books.stream().mapToInt(MagicBook::getNumOfSpells).sum();
        assertEquals(expectedTotal, (int) field(magic, ClassMagic.class, "totalSpells"));
    }

    @Test
    void druidCastsAndItsShapechangeSpellsResolved() throws Exception {
        // The Druid's books contain Fox Form / Bear Form / Eagle's Flight etc. — each an
        // EF_SHAPECHANGE whose target must resolve against the seeded shapes registry. Reaching a
        // caster here with the suite-wide no-error assertion intact proves those resolved.
        PlayerClass druid = byName("Druid");
        assertNotNull(druid);
        ClassMagic magic = field(druid, "magic");
        assertTrue(magic.isCaster());
        assertEquals(5, (int) field(magic, ClassMagic.class, "numBooks"));
    }

    @Test
    void aSyntheticMinimalCasterLoadsCleanlyFromScratch() throws Exception {
        // Build one caster from nothing but the mandatory pieces: name, magic line, one book, one
        // spell with a well-formed effect. Proves the whole caster path works on hand-built input,
        // not just the shipped file.
        ParseResult<PlayerClass> r = load("mini.txt", "name:TestMage\n"
                        + "magic:1:100:1\n"
                        + "book:magic book:town:[Test Book]:1:arcane\n"
                        + "spell:Test Bolt:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\n"
                        + "dice:1\n");

        assertEquals(1, r.items().size());
        assertTrue(this.<ClassMagic>castMagic(r).isCaster());
    }

    @Test
    void effectYxThenDiceOnTheSameSpellEffectBothLoadAsInC() throws Exception {
        // C: parse_class_effect_yx and parse_class_dice both act on the spell's last effect.
        ParseResult<PlayerClass> r = load("yx-dice.txt", "name:TestMage\nmagic:1:100:1\n"
                        + "book:magic book:town:[Test Book]:1:arcane\n"
                        + "spell:Test Bolt:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\neffect-yx:2:3\ndice:5\n");

        assertEquals("2,3,5", EffectProbe.yxBase(onlySpellEffects(r).getFirst()));
    }

    @Test
    void diceThenEffectYxOnTheSameSpellEffectBothLoadAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("dice-yx.txt", "name:TestMage\nmagic:1:100:1\n"
                        + "book:magic book:town:[Test Book]:1:arcane\n"
                        + "spell:Test Bolt:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\ndice:5\neffect-yx:2:3\n");

        assertEquals("2,3,5", EffectProbe.yxBase(onlySpellEffects(r).getFirst()));
    }

    private List<?> onlySpellEffects(ParseResult<PlayerClass> r) throws Exception {
        List<?> effects = firstSpellEffects(r);
        assertEquals(1, effects.size());
        return effects;
    }

    /** The first spell's effect list, whatever its size (an effect-less spell gives an empty list). */
    private List<?> firstSpellEffects(ParseResult<PlayerClass> r) throws Exception {
        MagicBook book = this.<List<MagicBook>>field(castMagic(r), ClassMagic.class, "magicBooks").getFirst();
        Object spell = this.<List<?>>field(book, MagicBook.class, "spells").getFirst();
        return field(spell, spell.getClass(), "effects");
    }

    private ClassMagic castMagic(ParseResult<PlayerClass> r) throws Exception {
        return field(r.items().getFirst(), "magic");
    }

    // =====================================================================
    // (2) EVERY REACHABLE LOAD-STOPPING ERROR  (one test per site)
    // =====================================================================

    // ---- PlayerClassAssembler: flag resolution ---------------------------

    @Test
    void unknownObjectFlagStopsTheLoad() throws IOException {
        // C: grab_flag() gives PARSE_ERROR_INVALID_FLAG and the load quits.
        String file = "name:Weird\nobj-flags:NOTAFLAG\n";
        DataFileParseException e = loadAndStop("bad-oflag.txt", file);

        assertTrue(e.getMessage().contains("Player class starting at line: " + lineOf(file, "name:Weird")),
                e::getMessage);
        assertTrue(e.getMessage().contains("has an unknown object flag value: NOTAFLAG"), e::getMessage);
    }

    @Test
    void unknownPlayerFlagStopsTheLoad() throws IOException {
        // C: grab_flag() gives PARSE_ERROR_INVALID_FLAG and the load quits.
        String file = "name:Weird\nplayer-flags:NOTAFLAG\n";
        DataFileParseException e = loadAndStop("bad-pflag.txt", file);

        assertTrue(e.getMessage().contains("Player class starting at line: " + lineOf(file, "name:Weird")),
                e::getMessage);
        assertTrue(e.getMessage().contains("has an unknown player flag value: NOTAFLAG"), e::getMessage);
    }

    // ---- ClassEquipAssembler: item + option resolution -------------------

    /**
     * Throws if loading {@code file} does not stop with a {@link DataFileParseException}, and checks
     * that the message names the {@code equip:} line it came from and carries each {@code part}.
     */
    private void assertEquipStops(String fileName, String file, String equipLine, String... parts) {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load(fileName, file));

        assertTrue(e.getMessage().contains("Class equipment starting at line: " + lineOf(file, equipLine)),
                e::getMessage);
        for (String part : parts)
            assertTrue(e.getMessage().contains(part), () -> "expected \"" + part + "\" in: " + e.getMessage());
    }

    @Test
    void invalidEquipTvalStopsTheLoad() {
        // C returns PARSE_ERROR_UNRECOGNISED_TVAL and the load quits, so the class never loads.
        assertEquipStops("bad-tval.txt",
                "name:Adventurer\nequip:notatval:Thing:1:1:none\ntitle:X\n",
                "equip:notatval", "illegal tValue value: notatval");
    }

    @Test
    void nonBirthEquipOptionStopsTheLoad() {
        // use_sound is an INTERFACE option, not a birth option; only birth options are valid here.
        assertEquipStops("nonbirth-opt.txt",
                "name:Adventurer\nequip:food:Ration of Food:1:1:use_sound\n",
                "equip:food", "illegal non-birth option value: OP_use_sound");
    }

    @Test
    void unknownEquipOptionStopsTheLoad() {
        assertEquipStops("bad-opt.txt",
                "name:Adventurer\nequip:food:Ration of Food:1:1:notanoption\n",
                "equip:food", "illegal birth option value: notanoption");
    }

    @Test
    void badEquipOptionStopsTheLoadAtItsOwnLineAsCDoes() {
        // parse_class_equip() returns PARSE_ERROR_INVALID_OPTION and the load quits, so the good
        // food line before it is not kept and the valid birth_no_recall beside the bad token does not
        // save the line.
        assertEquipStops("bad-opt-drops.txt", "name:Adventurer\n"
                        + "equip:food:Ration of Food:1:3:none\n"
                        + "equip:scroll:Word of Recall:1:1:birth_no_recall | notanoption\n"
                        + "title:X\n",
                "equip:scroll", "illegal birth option value: notanoption");
    }

    @Test
    void startItemsAreHeldInReverseFileOrder() throws IOException {
        // C pushes each equip: line on the head of the chain, so the last line is walked first.
        ParseResult<PlayerClass> r = load("equip-order.txt", "name:Adventurer\n"
                        + "equip:food:Ration of Food:1:3:none\n"
                        + "equip:light:Wooden Torch:1:3:none\n"
                        + "title:X\n");

        List<StartItem> items = r.items().get(0).getStartItems();
        assertEquals(2, items.size());
        assertEquals(TValue.TV_LIGHT, items.get(0).gettValue());
        assertEquals(TValue.TV_FOOD, items.get(1).gettValue());
    }

    // ---- equip: numeric tval and sval, base-zero min and max, eopts cut at a colon (261220) ----
    //
    // init.c registers "equip sym tval sym sval uint min uint max sym eopts". parser_parse in
    // parser.c cuts each of those on ':' alone and reads a uint with strtoul in base 0, refusing it
    // (PARSE_ERROR_NOT_NUMBER) only when nothing was read or the first character is '-'.
    // tval_find_idx and lookup_sval each take a leading number as the index. These tests go through
    // a real file, because ClassEquipAssemblerTest builds its records by hand and so cannot show
    // whether the lexer lets the text through.

    /**
     * Seeds the tval-and-sval index that a numeric subtype is looked up in: a sword with sval 1 and
     * a food with sval 5. {@code seed()} fills only the kind list, which is enough for names.
     */
    private static Map<TValue, Map<Integer, ObjectKind>> numericEquipKindIndex() throws Exception {
        Map<TValue, Map<Integer, ObjectKind>> index = new HashMap<>();
        Object[][] rows = {{TValue.TV_SWORD, "Dagger", 1}, {TValue.TV_FOOD, "Flask of Whisky", 5}};
        for (Object[] row : rows) {
            ObjectKind kind = new ObjectKind();
            kind.setsVal((Integer) row[2]);
            field(kind, ObjectKind.class, "tValue", row[0]);
            field(kind, ObjectKind.class, "sValueName", row[1]);
            index.computeIfAbsent((TValue) row[0], t -> new HashMap<>()).put((Integer) row[2], kind);
        }
        return index;
    }

    private List<StartItem> startItemsOf(String fileName, String equipLines) throws IOException {
        return load(fileName, "name:Adventurer\n" + equipLines).items().get(0).getStartItems();
    }

    @Test
    void aNumericTvalAndSvalLoadAsInC() throws Exception {
        // tval_find_idx reads 9 as the sword tval and lookup_sval reads 1 and 5 as the svals, so
        // both lines load, and the item keeps the text as written. The list is in reverse file order.
        Object saved = setStatic("kindsByTvalSval", numericEquipKindIndex());
        try {
            List<StartItem> items = startItemsOf("equip-numeric.txt",
                    "equip:9:1:1:1:none\nequip:food:5:2:3:none\n");

            assertEquals(2, items.size());
            assertEquals(TValue.TV_FOOD, items.get(0).gettValue());
            assertEquals("5", items.get(0).getsValue());
            assertEquals(TValue.TV_SWORD, items.get(1).gettValue());
            assertEquals("1", items.get(1).getsValue());
        } finally {
            setStatic("kindsByTvalSval", saved);
        }
    }

    @Test
    void aPlusHexOrOctalMinAndMaxAreReadInBaseZeroAsInC() throws IOException {
        // strtoul base 0: +7, 0x07, 0X07 and 007 are all 7.
        int n = 0;
        for (String text : new String[]{"7", "+7", "0x07", "0X07", "007"}) {
            List<StartItem> items = startItemsOf("equip-base0-" + n++ + ".txt",
                    "equip:food:Ration of Food:" + text + ":" + text + ":none\n");

            assertEquals(1, items.size(), text);
            assertEquals(7, items.get(0).getMin(), "min " + text);
            assertEquals(7, items.get(0).getMax(), "max " + text);
        }
    }

    @Test
    void aMinOrMaxWithTrailingTextLoadsTheNumberAsInC() throws IOException {
        // parser.c refuses a uint only when strtoul read nothing, so 7x is 7 and the x is ignored.
        List<StartItem> items = startItemsOf("equip-tail.txt", "equip:food:Ration of Food:7x:7x:none\n");

        assertEquals(7, items.get(0).getMin());
        assertEquals(7, items.get(0).getMax());
    }

    @Test
    void aMinOrMaxWithNoDigitsIsRefusedAsInC() {
        // strtoul reads nothing from abc or a lone sign: PARSE_ERROR_NOT_NUMBER, and the load stops.
        for (String text : new String[]{"abc", "+"}) {
            assertThrows(ParseCancellationException.class, () -> load("equip-nodigits-min.txt",
                    "name:Adventurer\nequip:food:Ration of Food:" + text + ":1:none\n"), "min " + text);
            assertThrows(ParseCancellationException.class, () -> load("equip-nodigits-max.txt",
                    "name:Adventurer\nequip:food:Ration of Food:1:" + text + ":none\n"), "max " + text);
        }
    }

    @Test
    void aNegativeMinOrMaxStopsTheLoadAsInC() throws IOException {
        // A uint that starts with '-' is PARSE_ERROR_NOT_NUMBER. The lexer lets the text through and
        // the assembler refuses it, naming the line.
        DataFileParseException min = loadAndStop("equip-negative-min.txt",
                "name:Adventurer\nequip:food:Ration of Food:-1:1:none\n");
        assertTrue(min.getMessage().contains("line: 2"), min::getMessage);
        assertTrue(min.getMessage().contains("negative minimum value: -1"), min::getMessage);

        DataFileParseException max = loadAndStop("equip-negative-max.txt",
                "name:Adventurer\nequip:food:Ration of Food:1:-1:none\n");
        assertTrue(max.getMessage().contains("negative maximum value: -1"), max::getMessage);
    }

    @Test
    void anEoptsTokenEndsAtTheNextColonAsInC() throws IOException {
        // eopts is the last sym, so strtok(sp, ":") ends it at the next colon, and parser_parse
        // looks at nothing after the last field. birth_no_recall:junk is the one option.
        List<StartItem> items = startItemsOf("equip-eopts-colon.txt",
                "equip:food:Ration of Food:1:1:birth_no_recall:junk\n");

        assertEquals(1, items.get(0).geteOpts().size());
        assertEquals(PlayerOptionEnum.OP_birth_no_recall, items.get(0).geteOpts().get(0).option());
    }

    // ---- ClassSpellBookAssembler: base + realm resolution ----------------

    @Test
    void unknownBookTvalStopsTheLoad() throws IOException {
        // "notabase" resolves to no tval; C returns PARSE_ERROR_UNRECOGNISED_TVAL and the load stops.
        DataFileParseException e = loadAndStop("bad-base.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:notabase:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\n");

        // The message echoes the tval exactly as the file spelled it, and names the book: line.
        assertTrue(e.getMessage().contains("line: 3"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal tValue value: notabase"), e::getMessage);
    }

    /**
     * An unknown realm stops the load. {@link PlayerRegistry#lookupRealm} matches C's
     * {@code lookup_realm} in {@code player.c}, which ends its walk in
     * {@code quit_fmt("Failed to find %s magic realm", name)} and never returns, so the lookup
     * throws rather than answering {@code null}; the book assembler turns that into a
     * {@link DataFileParseException} naming the book's line and the file.
     */
    @Test
    void unknownBookRealmStopsTheLoad() throws IOException {
        DataFileParseException e = loadAndStop("bad-realm.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:notarealm\n"
                        + "spell:S:1:1:1:1\n");

        assertTrue(e.getMessage().contains("line: 3"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal realm value: notarealm"), e::getMessage);
    }

    // ---- ClassMagicAssembler: declared book count -------------------------

    /**
     * C's {@code parse_class_book} returns {@code PARSE_ERROR_TOO_MANY_ENTRIES} for a
     * {@code book:} line once {@code num_books} has reached the count declared on the
     * {@code magic:} line. Two books against a declared one stop the load, naming the
     * {@code magic:} line.
     */
    @Test
    void moreBooksThanDeclaredStopsTheLoad() {
        String file = "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[Book One]:1:arcane\n"
                        + "spell:S1:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\n"
                        + "dice:1\n"
                        + "book:magic book:town:[Book Two]:1:arcane\n"
                        + "spell:S2:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\n"
                        + "dice:1\n";
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("too-many-books.txt", file));

        assertTrue(e.getMessage().contains("Class magic starting at line: " + lineOf(file, "magic:1:100:1")),
                e::getMessage);
        assertTrue(e.getMessage().contains("one or more illegal book entries"), e::getMessage);
    }

    /**
     * The declared count matching the books actually listed is the ordinary case, and must raise
     * nothing.
     */
    @Test
    void declaredBookCountMatchingIsAccepted() throws IOException {
        ParseResult<PlayerClass> r = load("two-books.txt", "name:Caster\nmagic:1:100:2\n"
                        + "book:magic book:town:[Book One]:1:arcane\n"
                        + "spell:S1:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\n"
                        + "dice:1\n"
                        + "book:magic book:town:[Book Two]:1:arcane\n"
                        + "spell:S2:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\n"
                        + "dice:1\n");

        assertEquals(1, r.items().size());
    }

    /**
     * C accepts fewer {@code book:} lines than declared: the declared count only sizes the array,
     * and {@code num_books} ends at the number actually read. The port does the same, and the class
     * keeps the one book it was given.
     */
    @Test
    void fewerBooksThanDeclaredIsAcceptedAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("too-few-books.txt", "name:Caster\nmagic:1:100:2\n"
                        + "book:magic book:town:[Book One]:1:arcane\n"
                        + "spell:S1:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\n"
                        + "dice:1\n");

        assertEquals(1, castMagic(r).getNumBooks());
    }

    /**
     * A book rejected for its own fault (here an unknown realm) is reported for that fault, and no
     * count error follows: the load has already stopped.
     */
    @Test
    void aBadBookIsReportedForItsOwnFaultNotAsACountError() throws Exception {
        DataFileParseException e = loadAndStop("bad-book.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:notarealm\n"
                        + "spell:S:1:1:1:1\n");

        assertTrue(e.getMessage().contains("illegal realm value: notarealm"), e::getMessage);
        assertFalse(e.getMessage().contains("one or more illegal book entries"), e::getMessage);
    }

    /**
     * C reads the {@code book:} lines in order and quits on the first fault, so a bad first book is
     * reported before the second book is reached, even though the second would overflow the
     * declared count. The port assembles the books before it checks the count, and reports the same
     * fault.
     */
    @Test
    void aBadBookIsReportedBeforeTheCountOfBooksIsChecked() {
        String file = "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:notarealm\n"
                        + "spell:S:1:1:1:1\n"
                        + "book:magic book:town:[Book Two]:1:arcane\n"
                        + "spell:S2:1:1:20:4\n"
                        + "effect:BOLT:MISSILE\n"
                        + "dice:1\n";
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("dropped-plus-extra.txt", file));

        assertTrue(e.getMessage().contains("illegal realm value: notarealm"), e::getMessage);
        assertFalse(e.getMessage().contains("one or more illegal book entries"), e::getMessage);
    }

    // ---- EffectAssembler (reached via a spell) ---------------------------

    @Test
    void unknownEffectTypeInASpellStopsTheLoad() {
        // grab_name finds no such effect, so grab_effect_data fails and C quits
        String file = "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\n"
                        + "effect:NOTANEFFECT\n";
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-effect.txt", file));

        assertTrue(e.getMessage().contains("Effect starting at line: " + lineOf(file, "effect:NOTANEFFECT")),
                e::getMessage);
        assertTrue(e.getMessage().contains("illegal element value: NOTANEFFECT"), e::getMessage);
    }

    @Test
    void unknownShapechangeTargetInASpellStopsTheLoad() {
        // Exercises the EST_SHAPECHANGE registry lookup (C: shape_name_to_idx, which returns -1 for
        // a name lookup_player_shape cannot find, so effect_subtype fails and C quits).
        String file = "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\n"
                        + "effect:SHAPECHANGE:notashape\n";
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-shape.txt", file));

        // As in C, the sub-type token reaches the case-exact shapes lookup as written in the file,
        // so the message carries the name in its original case.
        assertTrue(e.getMessage().contains("Effect starting at line: "
                + lineOf(file, "effect:SHAPECHANGE:notashape")), e::getMessage);
        assertTrue(e.getMessage().contains("illegal shapes name value: notashape"), e::getMessage);
    }

    @Test
    void invalidProjectionSubtypeInASpellStopsTheLoad() {
        // BOLT's sub-type is a projection; NOTAPROJ is not one (proj_name_to_idx gives -1).
        String file = "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\n"
                        + "effect:BOLT:NOTAPROJ\n";
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-proj.txt", file));

        assertTrue(e.getMessage().contains("Effect starting at line: " + lineOf(file, "effect:BOLT:NOTAPROJ")),
                e::getMessage);
        assertTrue(e.getMessage().contains("illegal projection value: NOTAPROJ"), e::getMessage);
    }


    /**
     * @param text   a whole data file
     * @param needle a line (or the start of one) that occurs in it
     * @return the 1-based number of the first line of {@code text} that starts with {@code needle}
     */
    private static int lineOf(String text, String needle) {
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith(needle)) return i + 1;
        }
        throw new AssertionError("no line starting with " + needle);
    }

    // ---- GrammarDriver: record-count + hard structural errors ------------

    @Test
    void aRecordWithNoNameLineIsAHardError() throws IOException {
        // A class record must open with name:; a leading directive has nothing to attach to.
        assertThrows(ParseCancellationException.class, () -> load("no-name.txt", "title:X\n"));

    }

    /**
     * C: {@code name} is a required {@code str}, and {@code parse_line} in {@code parser.c} finds
     * nothing after the colon (the {@code strtok} on the rest of the line gives NULL), so it returns
     * {@code PARSE_ERROR_MISSING_FIELD} and the load quits. Java agrees: the grammar needs a
     * {@code STRING} after {@code name:}, so the bare line is a hard error and no class loads.
     *
     * <p>Function aNameLineWithNothingAfterItIsAHardErrorAsInC coded on 261212, commented in full on 261212.
     */
    @Test
    void aNameLineWithNothingAfterItIsAHardErrorAsInC() {
        assertThrows(ParseCancellationException.class, () -> load("bare-name.txt", "name:\ntitle:X\n"));
    }

    // =====================================================================
    // (3) TWO DIFFERENT ERRORS ON THE SAME PATH
    // =====================================================================

    @Test
    void theFirstBadEffectInABlockStopsTheLoadAndTheSecondIsNeverReached() {
        // C quits at the first line grab_effect_data rejects, so of two bad effects in one spell's
        // block only the first is reported; the bad projection sub-type is never looked at.
        String file = "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\n"
                        + "effect:NOTANEFFECT\n"
                        + "effect:BOLT:NOTAPROJ\n";
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("two-effect-errors.txt", file));

        assertTrue(e.getMessage().contains("Effect starting at line: " + lineOf(file, "effect:NOTANEFFECT")),
                e::getMessage);
        assertTrue(e.getMessage().contains("illegal element value: NOTANEFFECT"), e::getMessage);
        assertFalse(e.getMessage().contains("NOTAPROJ"), e::getMessage);
    }

    @Test
    void theFirstBadEquipLineStopsTheLoadAndTheSecondIsNeverReached() {
        // C quits at the first equip: line parse_class_equip() rejects, so only the unresolvable
        // tval is reported; the non-birth option on the line after it is never looked at.
        String file = "name:Adventurer\n"
                        + "equip:notatval:Thing:1:1:none\n"
                        + "equip:food:Ration of Food:1:1:use_sound\n";
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("two-equip-errors.txt", file));

        assertTrue(e.getMessage().contains("Class equipment starting at line: " + lineOf(file, "equip:notatval")),
                e::getMessage);
        assertTrue(e.getMessage().contains("illegal tValue value: notatval"), e::getMessage);
        assertFalse(e.getMessage().contains("use_sound"), e::getMessage);
    }

    // =====================================================================
    // (4) READER CONTRACT  (what PlayerClassReader itself promises)
    // =====================================================================

    private static List<String> namesOf(List<PlayerClass> classes) throws Exception {
        List<String> names = new ArrayList<>();
        for (PlayerClass c : classes) names.add(field(c, "name"));
        return names;
    }

    /**
     * C builds {@code classes} newest first, because {@code parse_class_name} puts each new class on
     * the front of the list, and {@code finish_parse_class} then counts {@code cidx} down the list
     * so that the first class in the file is {@code cidx} 0. The reader's list position is that
     * {@code cidx}, so the list must come back in file order.
     */
    @Test
    void classesComeBackInFileOrderSoThatPositionIsCsClassIndex() throws Exception {
        assertEquals(List.of("Warrior", "Mage", "Druid", "Priest", "Necromancer",
                "Paladin", "Rogue", "Ranger", "Blackguard"), namesOf(result.items()));
    }

    @Test
    void classIndexLookupFollowsFileOrder() throws Exception {
        Object saved = setStatic("playerClasses", result.items());
        try {
            assertEquals("Warrior", field(PlayerClass.getClassFromIndex(0), "name"));
            assertEquals("Blackguard", field(PlayerClass.getClassFromIndex(8), "name"));
            assertNull(PlayerClass.getClassFromIndex(9));
        } finally {
            setStatic("playerClasses", saved);
        }
    }

    @Test
    void parseReturnsTheSameClassesAsParseWithResults() throws Exception {
        List<PlayerClass> items = new PlayerClassReader().parse(CLASS_FILE);

        assertEquals(namesOf(result.items()), namesOf(items));
    }

    /** C's {@code parse_file_quit_not_found} quits; the port throws so the loader can stop. */
    @Test
    void aMissingFileIsAnIOException() {
        assertThrows(IOException.class,
                () -> new PlayerClassReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    @Test
    void aHardGrammarErrorReturnsNoClasses() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("hard.txt", "name:Good\ntitle:X\nname:Bad\nnonsense:1\n"));

    }

    @Test
    void classesComeBackInFileOrderForASyntheticFile() throws Exception {
        ParseResult<PlayerClass> r = load("order.txt", "name:Third\ntitle:X\nname:First\ntitle:X\nname:Second\ntitle:X\n");

        assertEquals(List.of("Third", "First", "Second"), namesOf(r.items()));
    }

    /**
     * C stops the load on a bad class, so no class after it is read and none of them gets a
     * {@code cidx}. The port does the same: the exception names the bad class's {@code name:} line
     * and nothing is returned.
     */
    @Test
    void aBadClassInTheMiddleStopsTheWholeLoad() throws Exception {
        String file = "name:A\ntitle:X\n"
                        + "name:B\nobj-flags:NOTAFLAG\n"
                        + "name:C\ntitle:X\n";
        DataFileParseException e = loadAndStop("dropped-middle.txt", file);

        assertTrue(e.getMessage().contains("Player class starting at line: " + lineOf(file, "name:B")),
                e::getMessage);
        assertTrue(e.getMessage().contains("object flag value: NOTAFLAG"), e::getMessage);
    }

    // =====================================================================
    // (5) WHERE THE GRAMMAR OR ASSEMBLER DIFFERS FROM init.c
    // =====================================================================

    /** C: a {@code name:} line alone allocates a zeroed class, and nothing else is required. */
    @Test
    void aNameOnlyClassLoadsAsInC() throws IOException {
        assertEquals(1, load("name-only.txt", "name:Empty\n").items().size());
    }

    /** C: a file with no {@code name:} line leaves {@code classes} NULL and loads without error. */
    @Test
    void aFileWithNoClassesLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("no-classes.txt", "").items().size());
    }

    /**
     * One of the class's two flag-list directives, with two real flag names to put on it and the
     * constants they load as. C's {@code parse_class_obj_flags} and {@code parse_class_play_flags}
     * in {@code init.c} split the value the same way, so every flag-list test runs over both.
     *
     * <p>Record ClassFlagList coded on 261120, commented in full on 261120.
     *
     * @param directive   the directive with its colon, as it starts the line
     * @param field       the {@link PlayerClass} field the flags land in
     * @param first       the first flag name, as written in the file
     * @param second      the second flag name, as written in the file
     * @param firstConst  the constant {@code first} loads as
     * @param secondConst the constant {@code second} loads as
     */
    private record ClassFlagList(String directive, String field, String first, String second,
                                 String firstConst, String secondConst) {
    }

    /**
     * Both flag-list directives of {@code class.txt}: {@code obj-flags:} into {@code oFlags} and
     * {@code player-flags:} into {@code pFlags}.
     *
     * <p>Field CLASS_FLAG_LISTS coded on 261120, commented in full on 261120.
     */
    private static final List<ClassFlagList> CLASS_FLAG_LISTS = List.of(
            new ClassFlagList("obj-flags:", "oFlags", "PROT_FEAR", "SUST_STR", "OF_PROT_FEAR", "OF_SUST_STR"),
            new ClassFlagList("player-flags:", "pFlags", "NO_MANA", "SHIELD_BASH", "PF_NO_MANA", "PF_SHIELD_BASH"));

    /**
     * Loads a one-class file whose second line is {@code list}'s directive followed by
     * {@code value}, and returns the names of the flags that landed in the list's field. With
     * {@code finalNewline} false the flag line is the last line of the file and has no newline.
     *
     * <p>Function loadClassFlags coded on 261120, commented in full on 261120.
     *
     * @param fileName     the temp file to write
     * @param list         the directive under test
     * @param value        the text after the directive's colon
     * @param finalNewline whether the flag line ends in a newline
     * @return the constant names set in the class's flag field
     * @throws Exception if the load or the reflective read fails
     */
    private Set<String> loadClassFlags(String fileName, ClassFlagList list, String value,
                                       boolean finalNewline) throws Exception {
        String content = "name:X\n" + list.directive() + value + (finalNewline ? "\n" : "");
        List<PlayerClass> classes = load(fileName, content).items();
        assertEquals(1, classes.size(), () -> "[" + content + "]");
        Flag<?> flags = field(classes.getFirst(), list.field());
        Set<String> names = new HashSet<>();
        for (Enum<?> flag : flags) names.add(flag.name());
        return names;
    }

    /**
     * C splits a flag list with {@code strtok(flags, " |")}, so any run of blanks and bars between
     * two names is one separator: {@code PROT_FEAR SUST_STR}, {@code PROT_FEAR||SUST_STR} and
     * {@code PROT_FEAR |  | SUST_STR} all give the same two flags as {@code PROT_FEAR | SUST_STR},
     * on {@code obj-flags:} and on {@code player-flags:}.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesClassFlagsAsInC coded on 261120, commented in full on 261120.
     *
     * @throws Exception if a load or a reflective read fails
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesClassFlagsAsInC() throws Exception {
        int n = 0;
        for (ClassFlagList list : CLASS_FLAG_LISTS) {
            for (String sep : List.of(" ", "    ", "|", " | ", "||", " | | ", "| |", " |  | ")) {
                String value = list.first() + sep + list.second();
                assertEquals(Set.of(list.firstConst(), list.secondConst()),
                        loadClassFlags("flag-sep-" + n++ + ".txt", list, value, true),
                        "[" + list.directive() + value + "]");
            }
        }
    }

    /**
     * {@code strtok} skips delimiters before the first name and after the last, so a leading or
     * trailing blank, bar or run of them adds nothing: {@code | PROT_FEAR}, {@code  PROT_FEAR} and
     * {@code PROT_FEAR |} each give one flag, and {@code  | | PROT_FEAR | SUST_STR} gives two.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnClassFlagsLoadsAsInC coded on 261120, commented in full on 261120.
     *
     * @throws Exception if a load or a reflective read fails
     */
    @Test
    void aLeadingOrTrailingDelimiterOnClassFlagsLoadsAsInC() throws Exception {
        int n = 0;
        for (ClassFlagList list : CLASS_FLAG_LISTS) {
            for (String shape : List.of("| %s", "|%s", " %s", " | | %s", "%s |", "%s ", "%s||")) {
                String value = shape.formatted(list.first());
                assertEquals(Set.of(list.firstConst()),
                        loadClassFlags("flag-edge-" + n++ + ".txt", list, value, true),
                        "[" + list.directive() + value + "]");
            }
            String value = " | | " + list.first() + " | " + list.second();
            assertEquals(Set.of(list.firstConst(), list.secondConst()),
                    loadClassFlags("flag-edge-" + n++ + ".txt", list, value, true),
                    "[" + list.directive() + value + "]");
        }
    }

    /**
     * Both directives are {@code ?str} in C, so a bare line has no value and the handler returns at
     * once, and a value of blanks or bars only ({@code |}, {@code ||}, {@code  | |}, a lone blank)
     * reaches the handler, where {@code strtok} finds no name. Either way the class loads with no
     * flags from that line.
     *
     * <p>Function aBareOrDelimiterOnlyClassFlagsLineLoadsEmptyAsInC coded on 261120, commented in full on 261120.
     *
     * @throws Exception if a load or a reflective read fails
     */
    @Test
    void aBareOrDelimiterOnlyClassFlagsLineLoadsEmptyAsInC() throws Exception {
        int n = 0;
        for (ClassFlagList list : CLASS_FLAG_LISTS) {
            for (String value : List.of("", " ", "   ", "|", "||", " | |")) {
                assertEquals(Set.of(), loadClassFlags("flag-empty-" + n++ + ".txt", list, value, true),
                        "[" + list.directive() + value + "]");
            }
        }
    }

    /**
     * C reads a last line that has no final newline, so a flag line at the very end of the file
     * gives the same answer as the same line followed by a newline: two flags split by a blank or
     * a bar, one with a leading or trailing delimiter, and none for a bare line or a bar alone.
     *
     * <p>Function aClassFlagsLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in full on 261120.
     *
     * @throws Exception if a load or a reflective read fails
     */
    @Test
    void aClassFlagsLineWithNoFinalNewlineLoadsAsInC() throws Exception {
        int n = 0;
        for (ClassFlagList list : CLASS_FLAG_LISTS) {
            Map<String, Set<String>> shapes = new LinkedHashMap<>();
            shapes.put(list.first(), Set.of(list.firstConst()));
            shapes.put(list.first() + " " + list.second(), Set.of(list.firstConst(), list.secondConst()));
            shapes.put(list.first() + " | " + list.second(), Set.of(list.firstConst(), list.secondConst()));
            shapes.put(list.first() + " |", Set.of(list.firstConst()));
            shapes.put("| " + list.first(), Set.of(list.firstConst()));
            shapes.put("|", Set.of());
            shapes.put(" ", Set.of());
            shapes.put("", Set.of());
            for (Map.Entry<String, Set<String>> shape : shapes.entrySet()) {
                assertEquals(shape.getValue(),
                        loadClassFlags("flag-eof-" + n++ + ".txt", list, shape.getKey(), false),
                        "[" + list.directive() + shape.getKey() + "] at end of file");
            }
        }
    }

    private static final String FIRST_BOOK = "book:magic book:town:[First]:1:arcane\n"
            + "spell:A:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n";
    private static final String SECOND_BOOK = "book:magic book:town:[Second]:1:arcane\n"
            + "spell:B:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n";

    /**
     * C: {@code parse_class_magic} returns {@code PARSE_ERROR_REPEATED_DIRECTIVE} for a second
     * {@code magic:} in one class once the first declared a book, so the load stops. The message
     * names the second line.
     */
    @Test
    void aRepeatedMagicLineIsRefusedAsInC() throws Exception {
        String file = "name:Caster\n"
                + "magic:1:100:1\n" + FIRST_BOOK
                + "magic:2:200:1\n" + SECOND_BOOK;

        DataFileParseException e = loadAndStop("two-magic.txt", file);

        assertTrue(e.getMessage().contains("Class magic starting at line: " + lineOf(file, "magic:2:200:1")),
                e.getMessage());
        assertTrue(e.getMessage().contains("illegal multiple defined 'magic' blocks"), e.getMessage());
    }

    /** C: a first {@code magic:} that declared a book is repeated even if no {@code book:} line followed it. */
    @Test
    void aRepeatedMagicLineAfterNoBookLineIsRefusedAsInC() throws Exception {
        String file = "name:Caster\nmagic:1:100:1\nmagic:2:200:1\n" + SECOND_BOOK;

        DataFileParseException e = loadAndStop("magic-magic-book.txt", file);

        assertTrue(e.getMessage().contains("Class magic starting at line: " + lineOf(file, "magic:2:200:1")),
                e.getMessage());
    }

    /** C: another directive between the two {@code magic:} lines does not make the second a first. */
    @Test
    void aRepeatedMagicLineAfterAnotherDirectiveIsRefusedAsInC() throws Exception {
        String file = "name:Caster\nmagic:1:100:1\n" + FIRST_BOOK
                + "title:Wizard\nmagic:2:200:1\n" + SECOND_BOOK;

        DataFileParseException e = loadAndStop("magic-title-magic.txt", file);

        assertTrue(e.getMessage().contains("Class magic starting at line: " + lineOf(file, "magic:2:200:1")),
                e.getMessage());
    }

    /** C: a repeat of {@code magic:} that declares 0 books is still a repeat when the first declared one. */
    @Test
    void aZeroBookMagicLineAfterABookedOneIsRefusedAsInC() throws Exception {
        String file = "name:Caster\nmagic:1:100:1\n" + FIRST_BOOK + "magic:2:200:0\n";

        DataFileParseException e = loadAndStop("magic-then-zero.txt", file);

        assertTrue(e.getMessage().contains("Class magic starting at line: " + lineOf(file, "magic:2:200:0")),
                e.getMessage());
    }

    /**
     * C: each class has its own {@code magic:}, so one per class is no repeat. The check is
     * per class, not per file, and a class with no {@code magic:} between two casters does not
     * disturb it.
     */
    @Test
    void oneMagicLinePerClassLoadsAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("magic-per-class.txt", "name:First\nmagic:1:100:1\n" + FIRST_BOOK
                + "name:Fighter\ntitle:Rookie\n"
                + "name:Second\nmagic:2:200:1\n" + SECOND_BOOK);

        assertEquals(3, r.items().size());
    }

    /**
     * C: {@code magic:1:100:0} allocates nothing, so {@code c->magic.books} stays NULL and a later
     * {@code magic:} is not a repeat; it loads and replaces the first. Java refuses it, because
     * the grammar notes only that a {@code magic:} was seen. No shipped class declares 0 books.
     * Flip this pin if the grammar is changed to follow C.
     */
    @Test
    void aMagicLineAfterAZeroBookOneIsRefusedHereWhereCLoadsIt() throws Exception {
        String file = "name:Caster\nmagic:1:100:0\nmagic:2:200:1\n" + SECOND_BOOK;

        DataFileParseException e = loadAndStop("zero-then-magic.txt", file);

        assertTrue(e.getMessage().contains("Class magic starting at line: " + lineOf(file, "magic:2:200:1")),
                e.getMessage());
    }

    /** C: a class may have a {@code magic:} line declaring books and then no {@code book:} lines. */
    @Test
    void aMagicLineWithNoBookLoadsAsInC() throws IOException {
        assertEquals(1, load("magic-no-book.txt", "name:X\nmagic:1:100:1\ntitle:Y\n").items().size());
    }

    /** C: a book declaring {@code spells} 0 needs no {@code spell:} lines. */
    @Test
    void aBookWithNoSpellLineLoadsAsInC() throws IOException {
        assertEquals(1, load("book-no-spell.txt",
                "name:X\nmagic:1:100:1\nbook:magic book:town:[B]:0:arcane\n").items().size());
    }

    /**
     * C: {@code parse_class_spell} returns {@code PARSE_ERROR_TOO_MANY_ENTRIES} for a {@code spell:}
     * line once the book holds the number its {@code book:} line declared, and {@code print_error}
     * stops the load. The port stops with the file and the book's line in the message.
     */
    @Test
    void moreSpellsThanDeclaredStopTheLoadAsInC() throws Exception {
        DataFileParseException e = loadAndStop("extra-spell.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:A:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n"
                        + "spell:B:2:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        assertTrue(e.getMessage().contains("too many spells declared"), e.getMessage());
        assertTrue(e.getMessage().contains("2 spells found. 1 declared"), e.getMessage());
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
        assertTrue(e.getMessage().contains("extra-spell.txt"), e.getMessage());
        assertTrue(e.getMessage().endsWith("First extra spell: B"), e.getMessage());
    }

    /**
     * C: a book that declares {@code spells} 0 and is followed by a {@code spell:} line is refused
     * the same way, because {@code book_max_spells} is 0.
     */
    @Test
    void aSpellAfterABookDeclaringNoneStopsTheLoadAsInC() throws Exception {
        DataFileParseException e = loadAndStop("zero-declared.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:0:arcane\n"
                        + "spell:A:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        assertTrue(e.getMessage().contains("1 spells found. 0 declared"), e.getMessage());
    }

    /**
     * C: the declared count only sizes the spell array, so a book holding fewer spells than it
     * declared loads. The cap is an upper bound only.
     */
    @Test
    void fewerSpellsThanDeclaredLoadAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("few-spells.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:3:arcane\n"
                        + "spell:A:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        MagicBook book = this.<List<MagicBook>>field(castMagic(r), ClassMagic.class, "magicBooks").getFirst();
        assertEquals(1, this.<List<?>>field(book, MagicBook.class, "spells").size());
    }

    /**
     * C counts each book's spells against that book's own declaration: the second book's
     * {@code spells} figure is not shared with the first, so one over-full book among good ones
     * still stops the load.
     */
    @Test
    void theSpellCapIsPerBookAsInC() throws Exception {
        DataFileParseException e = loadAndStop("cap-per-book.txt", "name:Caster\nmagic:1:100:2\n"
                        + "book:magic book:town:[One]:2:arcane\n"
                        + "spell:A:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n"
                        + "spell:B:2:1:1:1\neffect:BOLT:MISSILE\ndice:1\n"
                        + "book:magic book:town:[Two]:1:arcane\n"
                        + "spell:C:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n"
                        + "spell:D:2:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        assertTrue(e.getMessage().contains("2 spells found. 1 declared"), e.getMessage());
        assertTrue(e.getMessage().contains("line: 10"), e.getMessage());
        assertTrue(e.getMessage().endsWith("First extra spell: D"), e.getMessage());
    }

    /** C: {@code lookup_realm} compares with {@code my_stricmp}, so the realm name is case-blind. */
    @Test
    void aRealmNameInADifferentCaseResolvesAsInC() throws IOException {
        ParseResult<PlayerClass> r = load("realm-case.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:Arcane\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        assertEquals(1, r.items().size());
    }

    /** C: any directive may follow {@code magic:} before its first {@code book:}. */
    @Test
    void aTitleBetweenMagicAndItsFirstBookIsAHardErrorHereWhereCAcceptsIt() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("magic-title.txt", "name:Caster\nmagic:1:100:1\ntitle:Y\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n"));

    }

    /**
     * C: no directive of a class is tied to a position, so a {@code title:} may fall between one
     * book's spells and the next {@code book:}. Java ends the book block at the {@code title:}, and
     * the second {@code book:} then has no {@code magic:} block to join, so the grammar fails.
     */
    @Test
    void aTitleBetweenTwoBooksIsAHardErrorHereWhereCAcceptsIt() {
        assertThrows(ParseCancellationException.class, () -> load("book-title-book.txt",
                "name:Caster\nmagic:1:100:2\n" + FIRST_BOOK + "title:Y\n" + SECOND_BOOK));
    }

    /** The first book of the first class, for the tests that check where a book's lines landed. */
    private MagicBook firstBook(ParseResult<PlayerClass> r) throws Exception {
        return this.<List<MagicBook>>field(castMagic(r), ClassMagic.class, "magicBooks").getFirst();
    }

    /**
     * C: {@code book-properties:} and {@code book-graphics:} each act on the latest book, in either
     * order, so properties ahead of graphics loads and both take effect on that book.
     */
    @Test
    void bookPropertiesAheadOfBookGraphicsLoadsAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("props-then-graphics.txt",
                "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "book-properties:25:40:1 to 100\nbook-graphics:?:R\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        MagicBook book = firstBook(r);
        assertEquals(25, (int) field(book, MagicBook.class, "cost"));
        assertEquals(40, (int) field(book, MagicBook.class, "commonness"));
        assertEquals(1, (int) field(book, MagicBook.class, "min"));
        assertEquals(100, (int) field(book, MagicBook.class, "max"));
        Object display = field(book, MagicBook.class, "character");
        assertEquals('?', (char) field(display, display.getClass(), "character"));
        assertEquals(1, book.getNumOfSpells());
    }

    /** One caster with one town book whose {@code book-properties:} line ends in {@code minmax}. */
    private static String bookWithMinMax(String minmax) {
        return "name:Caster\nmagic:1:100:1\n"
                + "book:magic book:town:[B]:1:arcane\n"
                + "book-properties:25:40:" + minmax + "\n"
                + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n";
    }

    /**
     * C: {@code grab_int_range} ({@code datafile.c}) needs at least one blank straight after the
     * first figure and straight after {@code to}, and allows any run of spaces and tabs in either
     * place ({@code strspn(range, " \t")} before the separator, {@code strtol} skipping blanks
     * after it). So one blank, a run of blanks, a tab and a mix all load, with the figures intact.
     */
    @Test
    void bookPropertiesMinMaxWithAnyRunOfBlanksRoundToLoadsAsInC() throws Exception {
        String[] spellings = {"5 to 20", "5  to  20", "5\tto\t20", "5 \t to \t 20"};
        int n = 0;
        for (String minmax : spellings) {
            MagicBook book = firstBook(load("minmax-blanks-" + n++ + ".txt", bookWithMinMax(minmax)));
            assertEquals(5, (int) field(book, MagicBook.class, "min"), minmax);
            assertEquals(20, (int) field(book, MagicBook.class, "max"), minmax);
        }
    }

    /**
     * C: with no blank straight after the first figure, or none straight after {@code to},
     * {@code grab_int_range} returns {@code PARSE_ERROR_INVALID_VALUE} and the load stops
     * ({@code PARSE_ERROR_INVALID_ALLOCATION}). {@code to} is matched with {@code strstr}, so
     * {@code To} is not the separator either.
     */
    @Test
    void bookPropertiesMinMaxWithNoBlankRoundToIsAHardErrorAsInC() {
        String[] spellings = {"5to20", "5 to20", "5to 20", "5 To 20"};
        int n = 0;
        for (String minmax : spellings) {
            String file = "minmax-noblank-" + n++ + ".txt";
            assertThrows(ParseCancellationException.class, () -> load(file, bookWithMinMax(minmax)), minmax);
        }
    }

    /**
     * C: {@code grab_int_range} reads both figures with {@code strtol} in base 10, where
     * {@code parser_getint} for the cost reads base 0. So a leading zero in the minimum or maximum
     * is still decimal ({@code 010} is 10, {@code 08} is 8, {@code 030} is 30), and the same
     * {@code 010} as a cost would be octal 8.
     */
    @Test
    void bookPropertiesMinMaxLeadingZeroIsDecimalAsInC() throws Exception {
        MagicBook book = firstBook(load("minmax-leading-zero.txt", bookWithMinMax("010 to 030")));
        assertEquals(10, (int) field(book, MagicBook.class, "min"));
        assertEquals(30, (int) field(book, MagicBook.class, "max"));

        MagicBook eight = firstBook(load("minmax-leading-zero-8.txt", bookWithMinMax("08 to 020")));
        assertEquals(8, (int) field(eight, MagicBook.class, "min"));
        assertEquals(20, (int) field(eight, MagicBook.class, "max"));
    }

    /**
     * C: {@code grab_int_range} refuses either end at {@code INT_MIN} or {@code INT_MAX}, and
     * {@code parse_class_book_properties} turns that into {@code PARSE_ERROR_INVALID_ALLOCATION}.
     * {@code ClassSpellBookAssembler} refuses both ends at {@code Integer.MIN_VALUE} and
     * {@code Integer.MAX_VALUE}. Text far outside the {@code int} range is clamped onto those two
     * values by the number reader, and C refuses it as well ({@code strtol} gives {@code LONG_MAX},
     * which is at or beyond {@code INT_MAX}), so the last two spellings stop the load in both.
     */
    @Test
    void bookPropertiesMinMaxAtIntLimitsIsAHardErrorAsInC() {
        String[] spellings = {"2147483647 to 20", "1 to 2147483647", "-2147483648 to 20", "1 to -2147483648",
                "99999999999 to 20", "1 to -99999999999"};
        int n = 0;
        for (String minmax : spellings) {
            String file = "minmax-limit-" + n++ + ".txt";
            assertThrows(DataFileParseException.class, () -> load(file, bookWithMinMax(minmax)), minmax);
        }
    }

    /**
     * C: {@code book-graphics:} acts on the latest book wherever it falls, so one written after
     * the book's spells loads and the glyph reaches that book.
     */
    @Test
    void bookGraphicsAfterASpellLoadsAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("graphics-after-spell.txt",
                "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n"
                        + "book-graphics:?:R\n");

        MagicBook book = firstBook(r);
        Object display = field(book, MagicBook.class, "character");
        assertEquals('?', (char) field(display, display.getClass(), "character"));
        assertEquals(1, book.getNumOfSpells());
    }

    /**
     * C: {@code book-graphics:} writes the latest book's kind each time it is read, so a second
     * one on the same book wins.
     */
    @Test
    void aRepeatedBookGraphicsLineTakesTheLastAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("graphics-twice.txt",
                "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "book-graphics:?:R\nbook-graphics:!:G\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        Object display = field(firstBook(r), MagicBook.class, "character");
        assertEquals('!', (char) field(display, display.getClass(), "character"));
    }

    /** C: {@code dice:} with no effect before it is ignored ("assume that this is human"). */
    @Test
    void aDiceLineWithNoEffectIsDroppedAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("dice-no-effect.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\ndice:1\n");

        assertEquals(0, firstSpellEffects(r).size());
    }

    @Test
    void strayEffectLinesAheadOfASpellsFirstEffectAreDroppedAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("stray-first.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\ndice:1\neffect-yx:2:3\nexpr:B:PLAYER_LEVEL:+ 0\neffect:BOLT:MISSILE\n");

        assertEquals(1, onlySpellEffects(r).size());
        assertEquals("0,0,", EffectProbe.yxBase(onlySpellEffects(r).getFirst()));
    }

    @Test
    void aSecondDiceLineOnASpellsEffectReplacesTheFirstAsInC() throws Exception {
        // C: parse_class_dice frees the effect's old dice and installs the new one, so no error.
        ParseResult<PlayerClass> r = load("second-dice.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\ndice:2\n");

        assertEquals("0,0,2", EffectProbe.yxBase(onlySpellEffects(r).getFirst()));
    }

    /**
     * C: {@code parse_class_effect_msg} acts on the last effect of the last spell, so the message
     * lands on {@code BOLT} and the effect before it gets none.
     *
     * <p>Function anEffectMsgReachesTheSpellsLastEffectAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void anEffectMsgReachesTheSpellsLastEffectAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("msg.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\neffect:WAKE\neffect:BOLT:MISSILE\ndice:5\neffect-msg:hello\n");

        List<?> effects = firstSpellEffects(r);
        assertEquals(2, effects.size());
        assertNull(EffectProbe.message(effects.get(0)));
        assertEquals("hello", EffectProbe.message(effects.get(1)));
    }

    /**
     * C: {@code parse_class_effect_msg} uses {@code string_append}, so two lines join with nothing
     * between them.
     *
     * <p>Function twoEffectMsgsOnOneSpellEffectAreAppendedAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void twoEffectMsgsOnOneSpellEffectAreAppendedAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("msg-twice.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:5\neffect-msg:one\neffect-msg:two\n");

        assertEquals("onetwo", EffectProbe.message(onlySpellEffects(r).getFirst()));
    }

    /**
     * C: with no effect on the spell yet, {@code parse_class_effect_msg} returns
     * {@code PARSE_ERROR_NONE} and does nothing ("assume that this is human and not parser error"),
     * so the line is dropped and the effect that follows carries no message.
     *
     * <p>Function anEffectMsgAheadOfASpellsFirstEffectIsDroppedAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void anEffectMsgAheadOfASpellsFirstEffectIsDroppedAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("msg-first.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\neffect-msg:early\neffect:BOLT:MISSILE\ndice:5\n");

        assertNull(EffectProbe.message(onlySpellEffects(r).getFirst()));
    }

    // ---- boundaries and ordinary behaviour C and Java agree on -----------

    /** C: {@code N_ELEMENTS(c->title)} is 10; the eleventh title is {@code TOO_MANY_ENTRIES}. */
    @Test
    void tenTitlesLoadAndAnEleventhStopsTheLoad() throws Exception {
        StringBuilder ten = new StringBuilder("name:X\n");
        for (int i = 1; i <= 10; i++) ten.append("title:T").append(i).append('\n');

        ParseResult<PlayerClass> ok = load("ten-titles.txt", ten.toString());
        assertEquals(1, ok.items().size());

        String file = ten + "title:T11\n";
        DataFileParseException e = loadAndStop("eleven-titles.txt", file);
        assertTrue(e.getMessage().contains("Player class starting at line: " + lineOf(file, "name:X")),
                e::getMessage);
        assertTrue(e.getMessage().contains("has an illegal number of titles: 11"), e::getMessage);
    }

    /** C: {@code si->min > 99 || si->max > 99} is {@code PARSE_ERROR_INVALID_ITEM_NUMBER}. */
    @Test
    void equipCountsOfNinetyNineLoadAndOneHundredStopsTheLoad() throws Exception {
        ParseResult<PlayerClass> ok = load("equip-99.txt", "name:X\nequip:food:Ration of Food:99:99:none\n");
        assertEquals(1, ok.items().getFirst().getStartItems().size());

        assertEquipStops("equip-min-100.txt",
                "name:X\nequip:food:Ration of Food:100:1:none\n",
                "equip:food", "out of range minimum value: 100");

        assertEquipStops("equip-max-100.txt",
                "name:X\nequip:food:Ration of Food:1:100:none\n",
                "equip:food", "out of range maximum value: 100");
    }

    /** C: each handler overwrites, so the last {@code hitdie:} wins. */
    @Test
    void aRepeatedScalarTakesTheLastValueAsInC() throws Exception {
        ParseResult<PlayerClass> r = load("repeat-hitdie.txt", "name:X\nhitdie:3\nhitdie:9\n");

        assertEquals(9, (int) field(r.items().getFirst(), "hpAdj"));
    }

    /** C: {@code parse_class_desc} appends with {@code string_append}, so desc lines join in order. */
    @Test
    void descLinesJoinInFileOrderAndMayContainAColon() throws Exception {
        ParseResult<PlayerClass> r = load("desc.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:arcane\n"
                        + "spell:S:1:1:1:1\n"
                        + "effect:BOLT:MISSILE\ndice:1\n"
                        + "desc:First part: with a colon,\n"
                        + "desc: then the second.\n");

        MagicBook book = this.<List<MagicBook>>field(castMagic(r), ClassMagic.class, "magicBooks").getFirst();
        Object spell = this.<List<?>>field(book, MagicBook.class, "spells").getFirst();
        assertEquals("First part: with a colon, then the second.", field(spell, spell.getClass(), "spellDescription"));
    }

    /**
     * C quits on a bad book, so a class whose only book is bad is never left behind as a caster
     * with no books: the load stops and no class is returned.
     */
    @Test
    void aClassWhoseOnlyBookIsBadStopsTheLoad() throws Exception {
        DataFileParseException e = loadAndStop("bad-only-book.txt", "name:Caster\nmagic:1:100:1\n"
                        + "book:magic book:town:[B]:1:notarealm\n"
                        + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        assertTrue(e.getMessage().contains("illegal realm value: notarealm"), e::getMessage);
    }
}
