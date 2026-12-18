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
import uk.co.jackoftradesltd.channel.Channels;
import uk.co.jackoftradesltd.channel.StartupOptions;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.uichannel.UIEntrySpec;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.globals.UIDataLoader;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;
import uk.co.jackoftradesltd.middle.game.gameengine.Core;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.monsters.*;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterGroupRole;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterSpell;
import uk.co.jackoftradesltd.middle.numerics.Random;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end tests for {@link MonsterReader}: data-file text -> {@code MonsterLexer}/
 * {@code MonsterGrammar} -> {@link uk.co.jackoftradesltd.backend.parser.monster.MonsterParseRecord}
 * -> {@link uk.co.jackoftradesltd.backend.parser.monster.MonsterAssembler} -> {@link MonsterRace}.
 *
 * <p>The monster assembler resolves five lookups across {@link MonsterRegistry} and {@link ObjectRegistry} — monster bases,
 * blow methods, blow effects, object kinds (for drops and mimics) and the visuals cycler table — so
 * rather than seed each by reflection, {@link #bootstrap()} runs the whole {@code GameConstants.init(CoreChannel)}
 * chain (the same order the game loads them), which every other registry-dependent reader test in this
 * package does too. That leaves every lookup the assembler makes populated exactly as at runtime.
 *
 * <p>The suite is three layers:
 * <ol>
 *   <li><b>The happy path</b> — the real {@code monster.txt} loads all 624 races with no errors
 *       (itself proof that every base/blow/drop/mimic cross-reference resolved), plus field-level
 *       checks on two early races: {@code scrawny cat} (a plain full-blow monster) and
 *       {@code filthy street urchin} (two {@code flags:} lines, three {@code friends:} lines, and
 *       method-only blows — {@code blow:BEG} and {@code blow:TOUCH:EAT_GOLD}).</li>
 *   <li><b>A bad record ends the load</b> — every failure in the assembler throws a
 *       {@code DataFileParseException} naming the record's line, as C ends the load on the parser error,
 *       so one bad record loses the good ones around it.</li>
 *   <li><b>A selection of individual error sites</b> — one minimal file per reachable failure site,
 *       each otherwise valid so the injected fault is the only one, and the sentinel rows C does and
 *       does not accept.</li>
 * </ol>
 *
 * <p>Three more sections pin the reader's own contract against {@code mon-init.c} (file order with
 * {@code <player>} first, every real race's stats and entry counts read independently from the text of the
 * file, the entry points, directives in any order) and the places where the grammar
 * ({@code docs/grammar_issues.md}) or the assembler ({@code docs/Assembler_Issues.md}) differs from C. A
 * test in those last two sections asserts what Java does today, and its name says what C does instead, so
 * fixing the difference turns that test red on purpose.
 *
 * <p>Each crafted record carries an explicit {@code glyph:t} and {@code color:w}: the glyph keeps the
 * record past the assembler's per-monster glyph check, and the colour past its colour check, so those
 * two mandatory legs never masquerade as the fault under test.
 *
 * <p><b>Not tested:</b> a non-numeric value in a scalar stat field is fronted by a {@code MON_INTEGER}
 * lexer token, so it is a hard grammar error that never reaches {@code ParseUtils.parseIntString}. An
 * integer too large for {@code int} does reach it and is clamped, which
 * {@link #anOverflowingIntegerIsClampedHereWhereCWraps()} exercises against {@code speed:}.
 *
 * <p>{@link MonsterRace} exposes only {@code getName()} and {@code hasMonsterRaceFlag(...)}, so other
 * field-level assertions read its private fields reflectively through {@link #field}.
 *
 * <p>Test class MonsterReaderTest coded before 261105, updated on 261105 for the removal of the
 * soft-error path.
 *
 * @author Rowan Crowther
 */
class MonsterReaderTest {

    private static final String MONSTER_FILE = "lib/gamedata/monster.txt";

    /**
     * The number of {@code name:} records in monster.txt, including the {@code <player>}
     * placeholder race (C's {@code r_info[0]}).
     *
     * <p>Field EXPECTED_RACES coded before 261105, updated on 261211 for the removal of the
     * {@code record-count:} header.
     */
    private static final int EXPECTED_RACES = 624;

    /**
     * The one shared load of the real file; the happy-path tests read from this.
     */
    private static ParseResult<MonsterRace> real;

    @TempDir
    Path tempDir;

    /**
     * Loads every registry the assembler resolves against (via the full init chain), then loads the
     * real monster.txt once for the happy-path tests.
     */
    @BeforeAll
    static void bootstrap() throws IOException {
        // Mirrors UILoop's EVENT_ENTER_INIT handler: the real init chain now blocks partway
        // through GameConstants.init() for this ack, so the front end's UIEntry load has to
        // actually happen before it is sent, or the assemblers below find an empty UIRegistry.
        UIDataLoader.loadUIEntryRenderers();
        UIDataLoader.loadUIEntryBases();
        UIDataLoader.loadUIEntries();

        List<UIEntrySpec> uiEntrySpecs = new ArrayList<>();
        for (UIEntry entry : UIRegistry.getUIEntries()) {
            uiEntrySpecs.add(new UIEntrySpec(entry.getName(), entry.getCombineType(), entry.getEntryFlag()));
        }

        Channels channels = Channels.create();
        channels.uiChannel().uiSender().send(new UIMessage.UIEntriesLoaded(uiEntrySpecs));
        Core core = new Core(channels.coreChannel(),
                new StartupOptions(false, false, false, false, "", "", List.of()));
        GameConstants.init(core);
        real = new MonsterReader().parseWithResults(MONSTER_FILE);
    }

    /**
     * {@code GameConstants.init(CoreChannel)} populates the shared object-kind registries ({@code objectKinds}
     * and its {@code kindsByTvalSval} index) in place. Reset them to the empty baseline init() itself
     * assumes at its start, so this heavy load does not leak into order-sensitive suites — notably
     * {@code EgoItemReaderTest}'s numeric-sval test, which needs {@code kindsByTvalSval} empty for a
     * numeric sval to resolve to no kind.
     */
    @AfterAll
    static void cleanup() throws Exception {
        ObjectRegistry.reset();
    }

    // ---- fixture + reflection helpers ------------------------------------

    /**
     * A minimal record that passes every mandatory leg (resolvable base, valid colour, one-char
     * glyph), with {@code extraLines} appended for the field under test.
     */
    private static String rec(String name, String... extraLines) {
        StringBuilder sb = new StringBuilder("name:").append(name).append('\n')
                .append("base:townsfolk\n")
                .append("color:w\n")
                .append("glyph:t\n");
        for (String line : extraLines) {
            sb.append(line).append('\n');
        }
        return sb.toString();
    }


    /**
     * Writes {@code content} to a temp file and drives it through the reader.
     */
    private ParseResult<MonsterRace> load(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return new MonsterReader().parseWithResults(file.toString());
    }

    /**
     * Loads {@code content} and returns the {@link DataFileParseException} it must throw: every failure in
     * {@code MonsterAssembler} ends the load, as C ends it on the parser error.
     */
    private DataFileParseException refused(String fileName, String content) {
        return assertThrows(DataFileParseException.class, () -> load(fileName, content));
    }

    /**
     * Loads {@code body} and checks the load ends with a message holding {@code fragment}.
     *
     * <p>Function assertRefusedWith coded before 261105, updated on 261211 for the removal of the
     * {@code record-count:} header.
     */
    private void assertRefusedWith(String fileName, String body, String fragment) {
        DataFileParseException e = refused(fileName, body);
        assertTrue(e.getMessage().contains(fragment), e::getMessage);
    }

    private static MonsterRace byName(ParseResult<MonsterRace> r, String name) {
        return r.items().stream().filter(m -> name.equals(m.getName())).findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(MonsterRace target, String name) throws Exception {
        Field f = MonsterRace.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(target);
    }

    /**
     * As {@link #field}, but reads a declared field off any object (e.g. an element of a list).
     */
    @SuppressWarnings("unchecked")
    private static <T> T declaredField(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(target);
    }

    // =====================================================================
    // (1) HAPPY PATH
    // =====================================================================

    @Test
    void theRealFileLoadsAll624MonstersWithNoErrors() {
        // A clean load is the end-to-end proof: any unresolved base, blow method/effect, drop, mimic
        // or colour cycle would have thrown and ended the load.
        assertEquals(EXPECTED_RACES, real.items().size());
    }

    @Test
    void aSimpleMonstersScalarFieldsFlagsAndSingleBlowAreAssembled() throws Exception {
        MonsterRace cat = byName(real, "scrawny cat");
        assertNotNull(cat, "scrawny cat should load once glyph-inheritance and optional blows are handled");

        assertNotNull(field(cat, "base"), "base:feline must resolve");
        assertEquals(2, (int) field(cat, "averageHP"));   // hit-points:2
        assertEquals(1, (int) field(cat, "ac"));          // armor-class:1
        assertEquals(10, (int) field(cat, "sleep"));      // sleepiness:10
        assertEquals(30, (int) field(cat, "hearing"));    // hearing:30
        assertEquals(30, (int) field(cat, "smell"));      // smell:30
        assertEquals(110, (int) field(cat, "speed"));     // speed:110
        assertEquals(0, (int) field(cat, "level"));       // depth:0
        assertEquals(3, (int) field(cat, "rarity"));      // rarity:3
        assertEquals(0, (int) field(cat, "mexp"));        // experience:0

        assertTrue(cat.hasMonsterRaceFlag(MonsterRaceFlag.RF_RAND_25));  // flags:RAND_25

        List<?> blows = field(cat, "blow");               // blow:CLAW:HURT:1d1
        assertEquals(1, blows.size());

        assertTrue(((List<?>) field(cat, "drops")).isEmpty());
        assertTrue(((List<?>) field(cat, "friends")).isEmpty());
        assertTrue(((List<?>) field(cat, "mimicKinds")).isEmpty());
    }

    @Test
    void aMonsterWithTwoFlagLinesThreeFriendsAndMethodOnlyBlowsIsAssembled() throws Exception {
        MonsterRace urchin = byName(real, "filthy street urchin");
        assertNotNull(urchin, "urchin should load once method-only blows (blow:BEG) are handled");

        // Two separate flags: lines must accumulate into one flag set, not overwrite.
        assertTrue(urchin.hasMonsterRaceFlag(MonsterRaceFlag.RF_MALE));       // flags:MALE
        assertTrue(urchin.hasMonsterRaceFlag(MonsterRaceFlag.RF_RAND_25));    // flags:RAND_25 | ...
        assertTrue(urchin.hasMonsterRaceFlag(MonsterRaceFlag.RF_OPEN_DOOR));
        assertTrue(urchin.hasMonsterRaceFlag(MonsterRaceFlag.RF_TAKE_ITEM));

        // blow:BEG (method only) and blow:TOUCH:EAT_GOLD (method + effect, no dice).
        assertEquals(2, ((List<?>) field(urchin, "blow")).size());

        // C appends each blow, so blows run in file order (unlike drops, friends, mimics, shapes and
        // spell messages, which C prepends): BEG first, then TOUCH:EAT_GOLD.
        List<MonsterBlow> blows = urchin.getBlows();
        assertEquals("BEG", blows.get(0).getMethod().getName());
        assertEquals("NONE", blows.get(0).getEffect().getName(), "no effect given, so C uses NONE");
        assertEquals("TOUCH", blows.get(1).getMethod().getName());
        assertEquals("EAT_GOLD", blows.get(1).getEffect().getName());

        // friends:50:2d1:Scrawny cat / friends:50:2d1:Scruffy little dog / friends:100:3d4:Same
        assertEquals(3, ((List<?>) field(urchin, "friends")).size());
    }

    @Test
    void aColourCyclingMonsterResolvesItsCycler() throws Exception {
        // color-cycle:fancy:crystal -- the assembler must look the "crystal" cycle up within the
        // "fancy" group (keyed by cycle name, not group name) and attach the resolved ColourCycle.
        MonsterRace drake = byName(real, "great crystal drake");
        assertNotNull(drake, "great crystal drake should load");
        assertNotNull(field(drake, "cycler"), "fancy:crystal must resolve to a ColourCycle, not null");
    }

    // ---- base inheritance: flags union, flags-off subtraction, glyph seed/override ----

    @Test
    void aMonsterInheritsItsBaseFlagsAndAddsItsOwn() {
        // townsfolk base declares SPIRIT | CLEAR_WEB; filthy street urchin names neither but adds MALE.
        // The assembled set must be base-union-own.
        MonsterRace urchin = byName(real, "filthy street urchin");
        assertNotNull(urchin);

        // Proof the base is the only source of these two (the urchin record never names them).
        assertTrue(MonsterRegistry.lookupMonsterBase("townsfolk").getFlags().has(MonsterRaceFlag.RF_SPIRIT));

        assertTrue(urchin.hasMonsterRaceFlag(MonsterRaceFlag.RF_SPIRIT), "inherited from townsfolk base");
        assertTrue(urchin.hasMonsterRaceFlag(MonsterRaceFlag.RF_CLEAR_WEB), "inherited from townsfolk base");
        assertTrue(urchin.hasMonsterRaceFlag(MonsterRaceFlag.RF_MALE), "its own flags:MALE");
    }

    @Test
    void aFlagsOffLineRemovesAnInheritedBaseFlagButKeepsTheOthers() {
        // mold base declares ...IM_POIS | HURT_FIRE | ...; red mold has flags-off:HURT_FIRE, which must
        // subtract from the accumulated set (base union already applied) yet leave the siblings intact.
        MonsterRace redMold = byName(real, "red mold");
        assertNotNull(redMold);

        assertTrue(MonsterRegistry.lookupMonsterBase("mold").getFlags().has(MonsterRaceFlag.RF_HURT_FIRE),
                "the base carries HURT_FIRE, so there is something to turn off");

        assertFalse(redMold.hasMonsterRaceFlag(MonsterRaceFlag.RF_HURT_FIRE), "flags-off:HURT_FIRE removed it");
        assertTrue(redMold.hasMonsterRaceFlag(MonsterRaceFlag.RF_IM_POIS), "sibling inherited flag survives");
        assertTrue(redMold.hasMonsterRaceFlag(MonsterRaceFlag.RF_NEVER_MOVE), "sibling inherited flag survives");
    }

    @Test
    void aMonsterWithoutAGlyphLineInheritsItsBaseGlyph() throws Exception {
        // scrawny cat has no glyph: line; base feline is glyph:f. Its own color:U supplies the colour.
        MonsterRace cat = byName(real, "scrawny cat");
        assertNotNull(cat);

        AngbandDisplayCharacter adc = field(cat, "adc");
        assertNotNull(adc, "glyph must be seeded from the base, not left null");
        assertEquals('f', adc.getNarrowCharacter(), "inherited from feline base glyph:f");
    }

    @Test
    void anExplicitGlyphOverridesTheBaseGlyph() throws Exception {
        // potion mimic carries glyph:! -- one of only four monsters that override their base glyph.
        MonsterRace mimic = byName(real, "potion mimic");
        assertNotNull(mimic);

        AngbandDisplayCharacter adc = field(mimic, "adc");
        assertNotNull(adc);
        assertEquals('!', adc.getNarrowCharacter(), "explicit glyph:! overrides the base glyph");
    }

    @Test
    void aMethodOnlyBlowGetsTheNoneEffectRatherThanNull() throws Exception {
        // blow:BEG names no effect; C resolves an omitted effect to findeff("NONE"), never a null, so
        // downstream combat/lore can dereference blow.effect unconditionally. The urchin's blows are,
        // in file order: [0] blow:BEG (method only), [1] blow:TOUCH:EAT_GOLD.
        MonsterRace urchin = byName(real, "filthy street urchin");
        assertNotNull(urchin);

        List<?> blows = field(urchin, "blow");
        Object begBlow = blows.get(0);

        BlowEffect effect = declaredField(begBlow, "effect");
        assertNotNull(effect, "an omitted blow effect must default to NONE, not null");
        assertSame(MonsterRegistry.lookupBlowEffect("NONE"), effect, "the omitted effect is the NONE effect");
    }

    // ---- friends: two-pass name resolution, Same, substring fallback, role default ----

    @Test
    void friendNamesResolveToRacesIncludingForwardRefsAndSame() throws Exception {
        // Resolution runs after every race is loaded (C's finish_parse_monster), so assert against the
        // fully-loaded global registry. filthy street urchin's friends are:
        //   Scrawny cat / Scruffy little dog -- both defined LATER in the file (forward refs) and
        //   case-mismatched vs their lowercase race names -- and Same (the self-reference).
        // The list is in reverse file order, as C's head-pushed chain is: Same, dog, cat.
        MonsterRace urchin = MonsterRegistry.lookupMonsterRace("filthy street urchin");
        assertNotNull(urchin);

        List<?> friends = field(urchin, "friends");
        assertEquals(3, friends.size());

        assertSame(urchin, declaredField(friends.get(0), "race"), "Same -> the owning race itself");
        assertEquals("scruffy little dog",
                ((MonsterRace) declaredField(friends.get(1), "race")).getName(),
                "Scruffy little dog -> scruffy little dog (forward ref)");
        assertEquals("scrawny cat",
                ((MonsterRace) declaredField(friends.get(2), "race")).getName(),
                "Scrawny cat -> scrawny cat (forward ref, case-insensitive)");

        // None of the three names a role, so each must take the MEMBER default (not NONE).
        for (Object f : friends) {
            assertEquals(MonsterGroupRole.MON_GROUP_MEMBER, declaredField(f, "role"),
                    "an omitted friend role defaults to MEMBER");
        }
    }

    @Test
    void aSameFriendIsSubstitutedToTheOwnerAndResolvesBackToIt() throws Exception {
        // filthy street urchin has friends:100:3d4:Same. The assembler rewrites "Same" to the owning
        // race's own name, so the second pass resolves it back to the urchin with no special-casing
        // in resolveFriends. Found by that substituted name rather than by list position, so this
        // guards the resolution even if the friend order changes.
        MonsterRace urchin = MonsterRegistry.lookupMonsterRace("filthy street urchin");
        assertNotNull(urchin);

        boolean foundSelf = false;
        for (Object f : (List<?>) field(urchin, "friends")) {
            if ("filthy street urchin".equals(declaredField(f, "name"))) {
                assertSame(urchin, declaredField(f, "race"), "the Same self-reference resolves to its owner");
                foundSelf = true;
            }
        }
        assertTrue(foundSelf, "expected the Same friend to carry the owning race's substituted name");
    }

    @Test
    void raceLookupIsCaseInsensitiveWithASubstringFallback() {
        // Exact, case-insensitive (C my_stricmp).
        assertEquals("scrawny cat", MonsterRegistry.lookupMonsterRace("Scrawny Cat").getName());

        // No race is exactly "spider"; friends:...:spider relies on C's my_stristr fallback, which
        // returns the first race whose name CONTAINS the query -- cave spider (the earliest one).
        MonsterRace spider = MonsterRegistry.lookupMonsterRace("spider");
        assertNotNull(spider, "must fall back to a substring match");
        assertEquals("cave spider", spider.getName());
    }

    // ---- shapes: base-vs-race resolution ----

    @Test
    void aSpecificRaceShapeResolvesToARaceAndNotABase() throws Exception {
        // Sauron, the Sorcerer: shapes:Wolf-Sauron / Vampire-Sauron / Serpent-Sauron -- each a specific
        // unique race (not a base), and each defined LATER in the file, so this also exercises the
        // deferred forward-ref resolution.
        MonsterRace sauron = MonsterRegistry.lookupMonsterRace("Sauron, the Sorcerer");
        assertNotNull(sauron);

        List<?> shapes = field(sauron, "shapes");
        assertFalse(shapes.isEmpty());

        List<String> raceNames = new ArrayList<>();
        for (Object o : shapes) {
            MonsterShape s = (MonsterShape) o;
            assertNull(s.getBase(), "a specific-race shapes must not resolve to a base");
            assertNotNull(s.getRace(), "so it must resolve to a race");
            raceNames.add(s.getRace().getName());
        }
        assertTrue(raceNames.contains("Wolf-Sauron"), () -> raceNames.toString());
    }

    @Test
    void aBaseShapeResolvesToABaseAndNotARace() throws Exception {
        // Maia of Varda: shapes:elemental and shapes:vortex -- both base families (generic shapechange),
        // resolved by name against the monster bases, never to a race.
        MonsterRace maia = MonsterRegistry.lookupMonsterRace("Maia of Varda");
        assertNotNull(maia);

        List<?> shapes = field(maia, "shapes");
        assertEquals(2, shapes.size());

        List<String> baseCodeNames = new ArrayList<>();
        for (Object o : shapes) {
            MonsterShape s = (MonsterShape) o;
            assertNull(s.getRace(), "a base shapes must not resolve to a race");
            assertNotNull(s.getBase(), "elemental/vortex are bases");
            baseCodeNames.add(s.getBase().getCodeName());
        }
        assertTrue(baseCodeNames.contains("elemental"), () -> baseCodeNames.toString());
        assertTrue(baseCodeNames.contains("vortex"), () -> baseCodeNames.toString());
    }

    // ---- spell messages, drop base-vs-specific, friends-base, explicit role, zero-dice ----

    @Test
    void spellMessagesShareOneListInReverseFileOrderWithTheTypesInterleaved() throws Exception {
        // C's add_alternate_spell_message pushes message-vis, message-invis and message-miss onto the
        // head of the one r->spell_msgs chain, so the chain is in reverse file order with the three
        // types interleaved as they appeared.
        ParseResult<MonsterRace> r = load("spell-messages.txt", rec("Yeller",
                "spells:SHRIEK | BLINK",
                "message-vis:SHRIEK:It lets out a piercing shriek!",
                "message-invis:BLINK:Something blinks nearby.",
                "message-miss:SHRIEK:The shriek misses."));

        MonsterRace yeller = byName(r, "Yeller");
        assertNotNull(yeller);

        List<MonsterSpellText> messages = field(yeller, "spellMessages");
        assertEquals(3, messages.size(), () -> messages.toString());

        assertEquals(MonsterSpellText.MonsterSpellMessageType.MISS, messages.get(0).getSpellType());
        assertEquals(MonsterSpell.RSF_SHRIEK, messages.get(0).getDamageType());
        assertEquals("The shriek misses.", messages.get(0).getSpellMessage());

        assertEquals(MonsterSpellText.MonsterSpellMessageType.INVIS, messages.get(1).getSpellType());
        assertEquals(MonsterSpell.RSF_BLINK, messages.get(1).getDamageType());
        assertEquals("Something blinks nearby.", messages.get(1).getSpellMessage());

        assertEquals(MonsterSpellText.MonsterSpellMessageType.VIS, messages.get(2).getSpellType());
        assertEquals(MonsterSpell.RSF_SHRIEK, messages.get(2).getDamageType());
        assertEquals("It lets out a piercing shriek!", messages.get(2).getSpellMessage());
    }

    @Test
    void spellMessagesDoNotLeakBetweenMonsters() throws Exception {
        // The list is built fresh per record; a regression once shared one across every monster.
        ParseResult<MonsterRace> r = load("spell-messages-two.txt", rec("Yeller", "spells:SHRIEK", "message-vis:SHRIEK:Loud.")
                        + rec("Quiet", "spells:SHRIEK"));

        List<MonsterSpellText> yeller = field(byName(r, "Yeller"), "spellMessages");
        List<MonsterSpellText> quiet = field(byName(r, "Quiet"), "spellMessages");
        assertEquals(1, yeller.size());
        assertTrue(quiet.isEmpty(), () -> quiet.toString());
    }

    @Test
    void aSpecificDropKeepsItsKindWhileADropBaseHasNullKind() throws Exception {
        // The core MonsterDrop semantic: drop: resolves to a specific ObjectKind; drop-base: is
        // "by base type" and carries a null kind. Both live in the one drops list.
        ParseResult<MonsterRace> r = load("drops.txt", rec("Dropper",
                "drop:scroll:Phase Door:100:1:1",
                "drop-base:mushroom:100:1:2"));

        MonsterRace dropper = byName(r, "Dropper");
        assertNotNull(dropper);

        List<?> drops = field(dropper, "drops");
        assertEquals(2, drops.size());

        int nullKinds = 0, resolvedKinds = 0;
        for (Object d : drops) {
            if (declaredField(d, "kind") == null) nullKinds++;
            else resolvedKinds++;
        }
        assertEquals(1, resolvedKinds, "drop:scroll:Phase Door keeps its resolved kind");
        assertEquals(1, nullKinds, "drop-base:mushroom is by base type -> null kind");
    }

    @Test
    void aFriendsBaseResolvesToItsBaseWithAnExplicitServantRole() throws Exception {
        // friends-base resolves its base at assembly time (bases load first), takes an explicit
        // servant/bodyguard role, and parses its count as dice.
        ParseResult<MonsterRace> r = load("friends-base.txt", rec("Leader",
                "friends-base:100:1d2:spider:servant"));

        MonsterRace leader = byName(r, "Leader");
        assertNotNull(leader);

        List<?> friendsBase = field(leader, "friendsBase");
        assertEquals(1, friendsBase.size());
        Object entry = friendsBase.get(0);

        MonsterBase base = declaredField(entry, "base");
        assertNotNull(base);
        assertEquals("spider", base.getCodeName());
        assertEquals(MonsterGroupRole.MON_GROUP_SERVANT, declaredField(entry, "role"));
        assertEquals(1, (int) declaredField(entry, "numberDice"));   // 1d2
        assertEquals(2, (int) declaredField(entry, "numberSides"));
    }

    @Test
    void anExplicitFriendRoleMapsToTheGroupRole() throws Exception {
        // The friends loop's explicit-role mapping: servant -> MON_GROUP_SERVANT (bodyguard is the
        // same code path). Race resolution is deferred, so the friend's race stays null here; only
        // the role, set at assembly, is under test.
        ParseResult<MonsterRace> r = load("friend-role.txt", rec("Boss",
                "friends:100:1d1:Some Monster:servant"));

        MonsterRace boss = byName(r, "Boss");
        assertNotNull(boss);

        List<?> friends = field(boss, "friends");
        assertEquals(1, friends.size());
        assertEquals(MonsterGroupRole.MON_GROUP_SERVANT, declaredField(friends.get(0), "role"));
    }

    @Test
    void anOmittedBlowDamageDefaultsToAZeroDiceRandomNotNull() throws Exception {
        // filthy street urchin's blow:BEG has no dice; C leaves dice as 0d0, not null, so combat can
        // roll it unconditionally.
        MonsterRace urchin = byName(real, "filthy street urchin");
        assertNotNull(urchin);

        List<?> blows = field(urchin, "blow");
        Random dice = declaredField(blows.get(0), "dice");   // blow:BEG, method only
        assertNotNull(dice, "an omitted blow damage must be a zero Random, not null");
        assertEquals(0, dice.getDice());
        assertEquals(0, dice.getSides());
    }

    // =====================================================================
    // (2) A BAD RECORD ENDS THE LOAD
    // =====================================================================

    @Test
    void aBadRecordAfterGoodOnesEndsTheWholeLoadAndNamesItsLine() {
        // Every failure throws, as C ends the load on the parser error. The good records before the bad
        // one are lost with it, and the message names the bad record's name: line (line 8 here).
        String body = rec("Good One", "drop:scroll:Phase Door:100:1:1", "mimic:gold:copper")
                + "name:BadBase\nbase:notabase\ncolor:w\nglyph:t\n"
                + rec("Good Two");

        DataFileParseException e = refused("many-errors.txt", body);

        assertTrue(e.getMessage().contains("Monster starting at line: 7 of file: "), e::getMessage);
        assertTrue(e.getMessage().contains("many-errors.txt"), e::getMessage);
        assertTrue(e.getMessage().contains("has an illegal base value: notabase"), e::getMessage);
    }

    @Test
    void theFirstBadRecordIsTheOneReportedWhenSeveralAreBad() {
        String body = rec("BadFlagRec", "flags:NOTAFLAG") + rec("BadEffectRec", "blow:CLAW:BADEFFECT:1d1");

        DataFileParseException e = refused("two-bad.txt", body);

        assertTrue(e.getMessage().contains("illegal flag on value: NOTAFLAG"), e::getMessage);
        assertFalse(e.getMessage().contains("BADEFFECT"), e::getMessage);
    }

    // =====================================================================
    // (3) A SELECTION OF INDIVIDUAL ERROR SITES
    // =====================================================================

    @Test
    void anUnknownBaseEndsTheLoad() {
        DataFileParseException e = refused("bad-base.txt", "name:Nope\nbase:notabase\ncolor:w\nglyph:t\n");
        assertTrue(e.getMessage().contains("Monster starting at line: 1 of file: "), e::getMessage);
        assertTrue(e.getMessage().contains("has an illegal base value: notabase"), e::getMessage);
    }

    @Test
    void aBaseNameIsMatchedExactlyAsInCsStreq() {
        // lookup_monster_base uses streq, so "Townsfolk" is not "townsfolk".
        DataFileParseException e = refused("base-case.txt", "name:Nope\nbase:Townsfolk\ncolor:w\nglyph:t\n");
        assertTrue(e.getMessage().contains("illegal base value: Townsfolk"), e::getMessage);
    }

    @Test
    void anUnknownFlagEndsTheLoad() {
        assertRefusedWith("bad-flag.txt", rec("Nope", "flags:BADFLAGON"), "illegal flag on value: BADFLAGON");
    }

    @Test
    void anUnknownFlagsOffFlagEndsTheLoad() {
        assertRefusedWith("bad-flagoff.txt", rec("Nope", "flags-off:BADFLAGOFF"),
                "illegal flag off value: BADFLAGOFF");
    }

    @Test
    void aRaceFlagNamedNoneIsRefusedAsInCsFlagLookupStartsAfterIt() {
        // lookup_flag starts at FLAG_START (1), past the NONE row, so grab_flag and remove_flag both fail.
        assertRefusedWith("flag-none.txt", rec("Nope", "flags:NONE"), "illegal flag on value: NONE");
        assertRefusedWith("flagoff-none.txt", rec("Nope", "flags-off:NONE"),
                "illegal flag off value: NONE");
    }

    @Test
    void aRaceFlagNamedMaxIsRefusedAsInCsTableHasNoMaxRow() {
        // list-mon-race-flags.h has no RF(MAX) row, so the name matches nothing in C either.
        assertRefusedWith("flag-max.txt", rec("Nope", "flags:MAX"), "illegal flag on value: MAX");
    }

    /**
     * {@code flags:RF_MALE} sets {@code RF_MALE} and {@code flags-off:RF_SPIRIT} clears the {@code SPIRIT} the
     * townsfolk base gave, where C refuses both: {@code r_info_flags} holds the bare names, so
     * {@code lookup_flag} finds no {@code RF_MALE} row and {@code grab_flag} and {@code remove_flag} return
     * {@code PARSE_ERROR_INVALID_FLAG}. Accepted 261209: every enum lookup takes the prefix as optional
     * ({@code docs/Accepted_Deviations.md}, the first entry). The lexer's flag token takes only upper case, so a
     * lower-case flag is a syntax error before it reaches the assembler, and only the prefix is pinned here.
     * Until 261218 {@code MonsterAssembler} rebuilt the flag with {@code valueOf("RF_" + name)}, so
     * {@code flags:RF_MALE} ended the load with a bare {@code IllegalArgumentException}.
     *
     * <p>Function anRfPrefixedFlagIsAcceptedHereWhereCRefusesIt coded on 261218, commented in full on 261218.
     */
    @Test
    void anRfPrefixedFlagIsAcceptedHereWhereCRefusesIt() throws Exception {
        ParseResult<MonsterRace> on = load("flag-prefix.txt", rec("Solo", "flags:RF_MALE"));
        assertTrue(byName(on, "Solo").hasMonsterRaceFlag(MonsterRaceFlag.RF_MALE));

        assertTrue(MonsterRegistry.lookupMonsterBase("townsfolk").getFlags().has(MonsterRaceFlag.RF_SPIRIT),
                "precondition: townsfolk gives SPIRIT");
        ParseResult<MonsterRace> off = load("flagoff-prefix.txt", rec("Solo", "flags-off:RF_SPIRIT"));
        assertFalse(byName(off, "Solo").hasMonsterRaceFlag(MonsterRaceFlag.RF_SPIRIT));
        assertTrue(byName(off, "Solo").hasMonsterRaceFlag(MonsterRaceFlag.RF_CLEAR_WEB),
                "the other townsfolk flag is untouched");
    }

    @Test
    void anUnknownSpellEndsTheLoad() {
        assertRefusedWith("bad-spell.txt", rec("Nope", "spells:NOTASPELL"), "illegal spell value: NOTASPELL");
    }

    @Test
    void aSpellNamedNoneIsRefusedAsInCsFlagLookupStartsAfterIt() {
        assertRefusedWith("spell-none.txt", rec("Nope", "spells:NONE"), "illegal spell value: NONE");
    }

    @Test
    void aSpellNamedMaxIsAcceptedAsInCsFlagTableHasAMaxRow() throws Exception {
        // list-mon-spells.h ends with RSF(MAX), so lookup_flag finds it and grab_flag sets that bit.
        ParseResult<MonsterRace> r = load("spell-max.txt", rec("Solo", "spells:MAX"));
        Flag<MonsterSpell> spells = field(byName(r, "Solo"), "spells");
        assertTrue(spells.has(MonsterSpell.RSF_MAX));
    }

    @Test
    void anUnknownBlowMethodEndsTheLoad() {
        // A full blow with a valid effect and dice, so the method is the only thing wrong.
        assertRefusedWith("bad-method.txt", rec("Nope", "blow:BADMETHOD:HURT:1d1"),
                "illegal blow method value: BADMETHOD");
    }

    @Test
    void aBlowMethodIsMatchedExactlyAsInCsStreq() {
        assertRefusedWith("method-case.txt", rec("Nope", "blow:claw:HURT:1d1"), "illegal blow method value: claw");
    }

    @Test
    void anUnknownBlowEffectEndsTheLoad() {
        assertRefusedWith("bad-effect.txt", rec("Nope", "blow:CLAW:BADEFFECT:1d1"),
                "illegal blow effect value: BADEFFECT");
    }

    @Test
    void anUnknownDropTvalEndsTheLoad() {
        assertRefusedWith("bad-drop-tval.txt", rec("Nope", "drop:notatv:Thing:100:1:1"),
                "illegal drop type value: notatv");
    }

    @Test
    void anUnknownDropBaseTvalEndsTheLoad() {
        assertRefusedWith("bad-dropbase-tval.txt", rec("Nope", "drop-base:notatv:100:1:1"),
                "illegal drop type value: notatv");
    }

    @Test
    void anUnknownDropObjectNameEndsTheLoad() {
        // A valid tval (scroll) with an sval that resolves to no kind -- so the base-name leg is reached.
        assertRefusedWith("bad-drop-sval.txt", rec("Nope", "drop:scroll:NotARealScroll:100:1:1"),
                "illegal drop base value: NotARealScroll");
    }

    @Test
    void anUnknownMimicTvalEndsTheLoad() {
        assertRefusedWith("bad-mimic-tval.txt", rec("Nope", "mimic:notatv:Thing"), "illegal mimic value: notatv");
    }

    @Test
    void anUnknownMimicObjectNameEndsTheLoad() {
        assertRefusedWith("bad-mimic-sval.txt", rec("Nope", "mimic:potion:NotARealPotion"),
                "illegal mimic value: NotARealPotion");
    }

    @Test
    void aMimicObjectNameOfOnlyABlankEndsTheLoad() {
        // mimic takes sym fields, so C reads the sval " " (strtok on ':' skips nothing), lookup_sval
        // finds no such object and the parse errors. The lexer now returns the blank as a value.
        assertRefusedWith("blank-mimic-sval.txt", rec("Nope", "mimic:potion: "), "illegal mimic value:  ");
    }

    @Test
    void aFriendChanceAboveOneHundredIsKeptAsWritten() throws Exception {
        // C's parse_monster_friends reads the chance with parser_getuint and applies no upper
        // bound, so 101 and 200 are valid and stored unchanged (they only ever behave as 100).
        ParseResult<MonsterRace> r = load("big-friend-chance.txt", rec("Boss",
                "friends:101:1d1:Some Monster", "friends:200:1d1:Another Monster"));
        assertEquals(1, r.items().size());
        List<?> friends = field(r.items().get(0), "friends");
        assertEquals(2, friends.size());
        // Reverse file order, as C's head-pushed chain holds them.
        assertEquals(Integer.valueOf(200), declaredField(friends.get(0), "percentChance"));
        assertEquals(Integer.valueOf(101), declaredField(friends.get(1), "percentChance"));
    }

    @Test
    void anUnknownFriendRoleEndsTheLoad() {
        assertRefusedWith("bad-friend-role.txt", rec("Nope", "friends:50:1d1:Some Monster:badrole"),
                "illegal friends role value: badrole");
    }

    @Test
    void anOverflowingIntegerIsClampedHereWhereCWraps() throws Exception {
        // speed: lexes as MON_INTEGER (all digits) but is above INT_MAX. C's strtol saturates at LONG_MAX
        // and the int field wraps; Java clamps to Integer.MAX_VALUE (docs/Accepted_Deviations.md, "An
        // integer too big for its C type is clamped, where C wraps it").
        ParseResult<MonsterRace> r = load("overflow-speed.txt", rec("Solo", "speed:99999999999"));
        assertEquals(Integer.MAX_VALUE, (int) field(byName(r, "Solo"), "speed"));
    }

    @Test
    void aGlyphOfTwoCharactersEndsTheLoad() {
        // parser_parse (parser.c, the char branch) reads one UTF-8 character and refuses the field
        // (PARSE_ERROR_FIELD_TOO_LONG) when the next character is neither a colon nor the end of the
        // line. GLYPH_PRE_COLON in MonsterLexer.g4 has no rule for a second character, so the lexer
        // reports it and the load ends before the assembler runs.
        for (String value : new String[]{"xy", "xy:z"}) {
            assertThrows(ParseCancellationException.class,
                    () -> load("two-char-glyph.txt", "name:Nope\nbase:townsfolk\ncolor:w\nglyph:" + value + "\n"),
                    "glyph:" + value);
        }
    }

    @Test
    void aGlyphFollowedByAColonLoadsTheFirstCharacterAsInC() throws Exception {
        // parser_parse skips one colon after the character and never reads what follows it, because
        // glyph is the directive's last field. So C loads the first character in each case.
        String[][] cases = {{"x:", "x"}, {"x:junk", "x"}, {"x:y:z", "x"}, {":", ":"}, {"::", ":"},
                {"é:", "é"}, {" ", " "}};
        for (String[] c : cases) {
            ParseResult<MonsterRace> r = load("glyph-colon.txt",
                    "name:Colon\nbase:townsfolk\ncolor:w\nglyph:" + c[0] + "\n");
            AngbandDisplayCharacter adc = field(byName(r, "Colon"), "adc");
            assertEquals(c[1].charAt(0), adc.getNarrowCharacter(), "glyph:" + c[0]);
        }
    }

    @Test
    void aGlyphOutsideTheBasicMultilingualPlaneFollowedByAColonLoadsWhole() throws Exception {
        // The character C reads is one UTF-8 character, however many bytes, so U+1F409 then ":z" loads
        // the dragon. The lexer reads code points, so the surrogate pair is one GLYPH_STRING.
        ParseResult<MonsterRace> r = load("astral-glyph-colon.txt",
                "name:Dragonfly\nbase:townsfolk\ncolor:w\nglyph:🐉:z\n");
        AngbandDisplayCharacter adc = field(byName(r, "Dragonfly"), "adc");
        assertEquals(0x1F409, adc.getWideCharacter());
        assertEquals('\0', adc.getNarrowCharacter());
    }

    @Test
    void anEmptyGlyphLineEndsTheLoad() {
        // parser_parse finds no token for the non-optional char field: PARSE_ERROR_MISSING_FIELD.
        assertThrows(ParseCancellationException.class,
                () -> load("empty-glyph.txt", "name:Nope\nbase:townsfolk\ncolor:w\nglyph:\n"));
    }

    // =====================================================================
    // (4) THE READER'S OWN CONTRACT (mon-init.c: run_parse_monster / finish_parse_monster)
    // =====================================================================

    /**
     * One race as C's parse_monster_* handlers would store it, read straight from the text of
     * monster.txt: the scalar stats and the number of entries each repeatable directive gave.
     */
    private record ExpectedRace(String name, Map<String, Integer> numbers) {
    }

    /**
     * Applies C's rules to the raw lines of a monster.txt-format file: hearing and smell are scaled
     * by {@code max_sight / 20}, and {@code drop:} and {@code drop-base:} share one list.
     */
    private static List<ExpectedRace> expectedFrom(List<String> lines) {
        Map<String, String> scalars = Map.of("speed", "speed", "hit-points", "averageHP", "light", "light",
                "hearing", "hearing", "smell", "smell", "armor-class", "ac", "sleepiness", "sleep",
                "depth", "level", "rarity", "rarity", "experience", "mexp");
        Map<String, String> counted = Map.of("blow", "blow", "drop", "drops", "drop-base", "drops",
                "friends", "friends", "friends-base", "friendsBase", "mimic", "mimicKinds", "shape", "shapes");
        List<ExpectedRace> out = new ArrayList<>();
        ExpectedRace current = null;
        for (String line : lines) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            int colon = line.indexOf(':');
            String key = line.substring(0, colon);
            String value = line.substring(colon + 1);
            if (key.equals("name")) {
                current = new ExpectedRace(value, new HashMap<>());
                out.add(current);
            } else if (scalars.containsKey(key)) {
                int n = Integer.parseInt(value.trim());
                if (key.equals("hearing") || key.equals("smell")) {
                    n = n * GameConstants.getPlayerMaxSight() / 20;
                }
                current.numbers().put(scalars.get(key), n);
                if (key.equals("depth")) {
                    // parse_monster_depth: "Level is default spell power". A later spell-power: overwrites it.
                    current.numbers().put("spellPower", n);
                }
            } else if (key.equals("spell-power")) {
                current.numbers().put("spellPower", Integer.parseInt(value.trim()));
            } else if (counted.containsKey(key)) {
                current.numbers().merge(counted.get(key), 1, Integer::sum);
            }
        }
        return out;
    }

    @Test
    void theRealFileComesBackInFileOrderWithThePlayerRecordFirst() {
        // C's chain is built head-first, but finish_parse_monster counts ridx down from r_max - 1 as
        // it walks from the head, so r_info is in file order. The expected names are the name:
        // lines of the data file itself.
        List<String> expected = fileNames(MONSTER_FILE);
        List<String> actual = real.items().stream().map(MonsterRace::getName).toList();

        assertEquals(EXPECTED_RACES, expected.size());
        assertEquals(expected, actual);
        assertEquals("<player>", actual.get(0));
        assertEquals("Morgoth, Lord of Darkness", actual.get(EXPECTED_RACES - 1));
    }

    private static List<String> fileNames(String file) {
        try {
            return Files.readAllLines(Path.of(file)).stream()
                    .filter(l -> l.startsWith("name:"))
                    .map(l -> l.substring("name:".length()))
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void everyRealRacesStatsAndEntryCountsMatchAnIndependentReadOfTheText() throws Exception {
        // Spell power is included: depth: sets it to the level and spell-power: overwrites it, in file
        // order. A mismatch on any race would mean the grammar or assembler lost, repeated or rescaled
        // a directive.
        List<ExpectedRace> expected = expectedFrom(Files.readAllLines(Path.of(MONSTER_FILE)));
        assertEquals(EXPECTED_RACES, expected.size());
        assertEquals(EXPECTED_RACES, real.items().size());

        List<String> mismatches = new ArrayList<>();
        for (int i = 0; i < expected.size(); i++) {
            ExpectedRace e = expected.get(i);
            MonsterRace race = real.items().get(i);
            for (String fieldName : List.of("speed", "averageHP", "light", "hearing", "smell", "ac", "sleep",
                    "level", "rarity", "mexp", "spellPower")) {
                int actual = field(race, fieldName);
                int wanted = e.numbers().getOrDefault(fieldName, 0);
                if (actual != wanted) {
                    mismatches.add(e.name() + "." + fieldName + ": C " + wanted + ", Java " + actual);
                }
            }
            for (String listName : List.of("blow", "drops", "friends", "friendsBase", "mimicKinds", "shapes")) {
                int actual = ((List<?>) field(race, listName)).size();
                int wanted = e.numbers().getOrDefault(listName, 0);
                if (actual != wanted) {
                    mismatches.add(e.name() + "." + listName + ": C " + wanted + ", Java " + actual);
                }
            }
        }
        assertTrue(mismatches.isEmpty(), mismatches.size() + " differ, first ones: "
                + mismatches.subList(0, Math.min(10, mismatches.size())));
    }

    @Test
    void parseReturnsTheSameRacesAsParseWithResults() throws IOException {
        List<String> viaParse = new MonsterReader().parse(MONSTER_FILE).stream().map(MonsterRace::getName).toList();
        List<String> viaResults = real.items().stream().map(MonsterRace::getName).toList();

        assertEquals(viaResults, viaParse);
    }

    @Test
    void aMissingFileThrowsFromBothEntryPoints() {
        String absent = tempDir.resolve("absent.txt").toString();

        assertThrows(IOException.class, () -> new MonsterReader().parseWithResults(absent));
        assertThrows(IOException.class, () -> new MonsterReader().parse(absent));
    }

    @Test
    void aSyntaxErrorEndsTheLoadThroughBothEntryPoints() throws IOException {
        Path file = tempDir.resolve("syntax.txt");
        Files.writeString(file, "name:Nope\nbase:townsfolk\nspeed:fast\n");

        assertThrows(ParseCancellationException.class, () -> new MonsterReader().parse(file.toString()));
        assertThrows(ParseCancellationException.class, () -> new MonsterReader().parseWithResults(file.toString()));
    }

    /**
     * A record the assembler refuses ends the load through {@code parse} as well as through
     * {@code parseWithResults}, as C ends it on the first parser error. {@code parse} unwraps the
     * result and so must not swallow the throw, and the good record before the bad one is lost with
     * it. An unresolved {@code base:} is refused by {@code parse_monster_base}.
     *
     * <p>Function aRefusedRecordEndsTheLoadThroughBothEntryPoints coded on 261211, commented in full
     * on 261211.
     */
    @Test
    void aRefusedRecordEndsTheLoadThroughBothEntryPoints() throws IOException {
        Path file = tempDir.resolve("refused.txt");
        Files.writeString(file, rec("Good") + "name:Bad\nbase:notabase\ncolor:w\nglyph:t\n");

        assertThrows(DataFileParseException.class, () -> new MonsterReader().parse(file.toString()));
        assertThrows(DataFileParseException.class, () -> new MonsterReader().parseWithResults(file.toString()));
    }

    /**
     * {@code speed} is a required {@code int} field in C's monster parser, so for a bare
     * {@code speed:} line {@code parser_parse} ({@code parser.c}) finds no token and returns
     * {@code PARSE_ERROR_MISSING_FIELD}, which stops the load. The {@code speed} rule needs an
     * {@code INTEGER} after {@code SPEED}, so the same line is a syntax error here, in the middle of
     * a file and on its last line.
     *
     * <p>Function aSpeedLineWithNoNumberIsAHardErrorAsInC coded on 261211, commented in full on
     * 261211.
     */
    @Test
    void aSpeedLineWithNoNumberIsAHardErrorAsInC() {
        assertThrows(ParseCancellationException.class,
                () -> load("speed-bare.txt", rec("Solo", "speed:", "hit-points:5")));
        assertThrows(ParseCancellationException.class,
                () -> load("speed-bare-last.txt", rec("Solo") + "speed:"));
    }

    @Test
    void aDirectiveBeforeTheFirstNameIsAHardError() throws IOException {
        // C: every handler but parse_monster_name returns PARSE_ERROR_MISSING_RECORD_HEADER.
        assertThrows(ParseCancellationException.class, () -> load("no-name.txt", "speed:110\n" + rec("Solo")));
    }

    @Test
    void directivesInAnyOrderLoadTheSameAsC() throws Exception {
        // C registers each directive separately, so only name: has to come first.
        ParseResult<MonsterRace> r = load("any-order.txt", "name:Shuffled\nspeed:120\nglyph:t\ndepth:7\ncolor:w\nhit-points:33\nbase:townsfolk\n"
                        + "experience:9\nrarity:2\n");

        MonsterRace m = byName(r, "Shuffled");
        assertNotNull(m);
        assertEquals(120, (int) field(m, "speed"));
        assertEquals(7, (int) field(m, "level"));
        assertEquals(33, (int) field(m, "averageHP"));
        assertEquals(9, (int) field(m, "mexp"));
        assertEquals(2, (int) field(m, "rarity"));
    }

    @Test
    void aRepeatedScalarDirectiveTakesTheLastValueAsInC() throws Exception {
        ParseResult<MonsterRace> r = load("repeat.txt", rec("Twice", "speed:100", "speed:130"));
        assertEquals(130, (int) field(byName(r, "Twice"), "speed"));
    }

    @Test
    void duplicateNamesAreBothKeptInFileOrderAsInCsRInfo() throws IOException {
        // C's chain is reversed but r_info is filled from the top, so the first record is the
        // lower index; lookup_monster therefore finds the first.
        ParseResult<MonsterRace> r = load("dup.txt", rec("Twin", "hit-points:1") + rec("Twin", "hit-points:2"));
        assertEquals(2, r.items().size());
        assertEquals("Twin", r.items().get(0).getName());
        assertEquals("Twin", r.items().get(1).getName());
    }

    @Test
    void repeatedDescLinesAreJoinedEndToEndLikeCsStringAppend() throws Exception {
        ParseResult<MonsterRace> r = load("desc.txt", rec("Wordy", "desc:It is a ", "desc:wordy monster."));
        assertEquals("It is a wordy monster.", field(byName(r, "Wordy"), "text"));
    }

    @Test
    void anIndentedDirectiveLoadsAsInC() throws Exception {
        // parser_parse skips leading isspace before reading the directive, and so does the INDENT rule.
        ParseResult<MonsterRace> r = load("indent.txt", rec("Solo", "  speed:110"));

        assertEquals(110, (int) field(byName(r, "Solo"), "speed"));
    }

    // =====================================================================
    // (5) WHERE THE GRAMMAR DIFFERS FROM C (see docs/grammar_issues.md)
    // =====================================================================

    @Test
    void aRecordWithOnlyANameLoadsAsInC() throws IOException {
        assertEquals(1, load("name-only.txt", "name:Bare\n").items().size());
    }

    @Test
    void anEmptyFileLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("empty.txt", "").items().size());
    }

    @Test
    void anEmptyPluralIsAHardErrorHereWhereCTakesItAsNoPlural() throws IOException {
        // plural is ?str in C, and an empty value leaves race->plural NULL.
        assertThrows(ParseCancellationException.class, () -> load("plural-empty.txt", rec("Solo", "plural:")));
    }

    // ---- flags:, flags-off: and spells: separators (Stage 7d) ----

    /**
     * The separators C's {@code strtok(s, " |")} treats as one: any run of blanks and bars. An
     * interior tab is left out, as it is an accepted Stage 6 deviation.
     *
     * <p>Field LIST_SEPARATORS coded on 261120, commented in full on 261120.
     */
    private static final List<String> LIST_SEPARATORS = List.of(
            " ", "    ", "|", " |", "| ", " | ", " |  ", "  |  ", "||", " | | ", "| |", " |  | ");

    /**
     * Shapes that put a delimiter before or after one name, each with a {@code %s} for the name. C's
     * {@code strtok} skips a leading run and a trailing one, so every shapes gives the one name.
     *
     * <p>Field EDGE_SHAPES coded on 261120, commented in full on 261120.
     */
    private static final List<String> EDGE_SHAPES = List.of(
            " %s", "| %s", " | | %s", "||%s", "%s ", "%s |", "%s | ", "%s||");

    /**
     * Values made only of delimiters. C hands {@code strtok} a non-empty string, which finds no
     * name, so the handler sets nothing and returns {@code PARSE_ERROR_NONE}.
     *
     * <p>Field DELIMITER_ONLY coded on 261120, commented in full on 261120.
     */
    private static final List<String> DELIMITER_ONLY = List.of("|", "||", " | |", "|  |", " ");

    /**
     * Loads one {@code Solo} record built by {@link #rec}, with the given list line and a
     * {@code speed:110} line after it. The speed shows that the list line's mode ended and the next
     * directive was read.
     *
     * <p>Function soloWithList coded on 261120, commented in full on 261120.
     *
     * @param fileName the temporary file name
     * @param listLine the list line, without its newline
     * @return the {@code Solo} race
     * @throws Exception if the file cannot be written or the speed field cannot be read
     */
    private MonsterRace soloWithList(String fileName, String listLine) throws Exception {
        MonsterRace solo = byName(load(fileName, rec("Solo", listLine, "speed:110")), "Solo");
        assertNotNull(solo, "[" + listLine + "]");
        assertEquals(110, (int) field(solo, "speed"), "[" + listLine + "]");
        return solo;
    }

    /**
     * Checks that {@code race} took nothing from its list line: its race flags are the same as
     * {@code plain}'s (the {@code townsfolk} base's), and it has no spells. One check on
     * {@code flags} covers both {@code flags:} and {@code flags-off:}, because, as in C, a
     * {@code flags-off:} line removes the named flag from {@code flags} directly (the
     * {@code flagsOff} field on {@link MonsterRace} is unused and always {@code null}).
     *
     * <p>Function assertNoListEntries coded on 261120, commented in full on 261120.
     *
     * @param race  the race under test
     * @param plain a race with the same base and no list line
     * @param shown the input, for the failure message
     * @throws Exception if a field cannot be read
     */
    private static void assertNoListEntries(MonsterRace race, MonsterRace plain, String shown) throws Exception {
        Flag<MonsterRaceFlag> flags = field(race, "flags");
        Flag<MonsterRaceFlag> plainFlags = field(plain, "flags");
        Flag<MonsterSpell> spells = field(race, "spells");

        assertTrue(flags.isEqual(plainFlags), shown);
        assertTrue(spells.isEmpty(), shown);
    }

    /**
     * Checks {@code race} has both {@code SHRIEK} and {@code BLINK}, and no other spell.
     *
     * <p>Function assertShriekAndBlink coded on 261120, commented in full on 261120.
     *
     * @param race  the race under test
     * @param shown the input, for the failure message
     * @throws Exception if the spells field cannot be read
     */
    private static void assertShriekAndBlink(MonsterRace race, String shown) throws Exception {
        Flag<MonsterSpell> spells = field(race, "spells");
        assertTrue(spells.has(MonsterSpell.RSF_SHRIEK), shown);
        assertTrue(spells.has(MonsterSpell.RSF_BLINK), shown);
        assertEquals(2, spells.count(), shown);
    }

    /**
     * {@code parse_monster_flags} in {@code mon-init.c} splits with {@code strtok(flags, " |")}, so
     * any run of blanks and bars between two names is one separator: {@code MALE EVIL},
     * {@code MALE||EVIL} and {@code MALE | | EVIL} all set both flags.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsAsInC() throws Exception {
        int n = 0;
        for (String sep : LIST_SEPARATORS) {
            String line = "flags:MALE" + sep + "EVIL";
            MonsterRace solo = soloWithList("flags-sep-" + n++ + ".txt", line);

            assertTrue(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_MALE), "[" + line + "]");
            assertTrue(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_EVIL), "[" + line + "]");
        }
    }

    /**
     * {@code parse_monster_flags_off} splits with {@code strtok(flags, " |")} as well. The
     * {@code townsfolk} base carries {@code SPIRIT} and {@code CLEAR_WEB}, so naming both with any
     * run of blanks and bars between them takes both off.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsOffAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsOffAsInC() throws Exception {
        assertTrue(MonsterRegistry.lookupMonsterBase("townsfolk").getFlags().has(MonsterRaceFlag.RF_CLEAR_WEB),
                "the base carries CLEAR_WEB, so there is something to turn off");
        int n = 0;
        for (String sep : LIST_SEPARATORS) {
            String line = "flags-off:SPIRIT" + sep + "CLEAR_WEB";
            MonsterRace solo = soloWithList("flagsoff-sep-" + n++ + ".txt", line);

            assertFalse(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_SPIRIT), "[" + line + "]");
            assertFalse(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_CLEAR_WEB), "[" + line + "]");
        }
    }

    /**
     * {@code parse_monster_spells} splits with {@code strtok(flags, " |")} too, so any run of blanks
     * and bars between two spell names gives both spells.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesSpellsAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesSpellsAsInC() throws Exception {
        int n = 0;
        for (String sep : LIST_SEPARATORS) {
            String line = "spells:SHRIEK" + sep + "BLINK";
            assertShriekAndBlink(soloWithList("spells-sep-" + n++ + ".txt", line), "[" + line + "]");
        }
    }

    /**
     * C's {@code strtok} skips a run of delimiters before the first name and after the last, so
     * {@code flags: MALE}, {@code flags:| MALE} and {@code flags:MALE |} each give one flag, and the
     * same holds for {@code flags-off:} and {@code spells:}.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnFlagsFlagsOffAndSpellsLoadsAsInC coded on 261120,
     * commented in full on 261120.
     */
    @Test
    void aLeadingOrTrailingDelimiterOnFlagsFlagsOffAndSpellsLoadsAsInC() throws Exception {
        int n = 0;
        for (String shape : EDGE_SHAPES) {
            String flags = "flags:" + shape.formatted("MALE");
            assertTrue(soloWithList("flags-edge-" + n + ".txt", flags).hasMonsterRaceFlag(MonsterRaceFlag.RF_MALE),
                    "[" + flags + "]");

            String flagsOff = "flags-off:" + shape.formatted("SPIRIT");
            MonsterRace off = soloWithList("flagsoff-edge-" + n + ".txt", flagsOff);
            assertFalse(off.hasMonsterRaceFlag(MonsterRaceFlag.RF_SPIRIT), "[" + flagsOff + "]");
            assertTrue(off.hasMonsterRaceFlag(MonsterRaceFlag.RF_CLEAR_WEB), "[" + flagsOff + "]");

            String spells = "spells:" + shape.formatted("SHRIEK");
            Flag<MonsterSpell> spellFlags = field(soloWithList("spells-edge-" + n++ + ".txt", spells), "spells");
            assertTrue(spellFlags.has(MonsterSpell.RSF_SHRIEK), "[" + spells + "]");
            assertEquals(1, spellFlags.count(), "[" + spells + "]");
        }
    }

    /**
     * A value of delimiters only ({@code |}, {@code ||}, {@code  | |}, a lone blank) reaches the C
     * handler as a non-empty string, and {@code strtok} finds no name in it, so the record loads
     * with nothing from that line. That holds for {@code spells:} too, though it is a required
     * {@code str}, because the value is not empty.
     *
     * <p>Function aDelimiterOrBlankOnlyFlagsFlagsOffAndSpellsLineLoadsEmptyAsInC coded on 261120,
     * commented in full on 261120.
     */
    @Test
    void aDelimiterOrBlankOnlyFlagsFlagsOffAndSpellsLineLoadsEmptyAsInC() throws Exception {
        MonsterRace plain = soloWithList("plain-delim.txt", "hearing:20");
        int n = 0;
        for (String value : DELIMITER_ONLY) {
            for (String directive : List.of("flags:", "flags-off:", "spells:")) {
                String line = directive + value;
                assertNoListEntries(soloWithList("delim-only-" + n++ + ".txt", line), plain, "[" + line + "]");
            }
        }
    }

    /**
     * {@code flags} and {@code flags-off} are {@code ?str} in C's monster parser, so a bare
     * {@code flags:} or {@code flags-off:} is legal and sets nothing.
     *
     * <p>Function aBareFlagsOrFlagsOffLineLoadsWithNoFlagsAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void aBareFlagsOrFlagsOffLineLoadsWithNoFlagsAsInC() throws Exception {
        MonsterRace plain = soloWithList("plain-bare.txt", "hearing:20");

        assertNoListEntries(soloWithList("flags-bare.txt", "flags:"), plain, "[flags:]");
        assertNoListEntries(soloWithList("flagsoff-bare.txt", "flags-off:"), plain, "[flags-off:]");
    }

    /**
     * C reads a last line that has no final newline, so a list line at the very end of the file
     * gives the same answer as the same line followed by a newline: one name, whether the line ends
     * on the name, on a trailing bar or after a leading one, and nothing for a bar alone.
     *
     * <p>Function aFlagsFlagsOffOrSpellsLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in
     * full on 261120.
     */
    @Test
    void aFlagsFlagsOffOrSpellsLineWithNoFinalNewlineLoadsAsInC() throws Exception {
        MonsterRace plain = byName(load("plain-last.txt", rec("Solo")), "Solo");
        int n = 0;
        for (String shape : List.of("%s", "%s |", "| %s", "SHRIEK %s")) {
            String flags = "flags:" + shape.formatted("MALE").replace("SHRIEK", "EVIL");
            MonsterRace f = byName(load("flags-last-" + n + ".txt", rec("Solo") + flags), "Solo");
            assertTrue(f.hasMonsterRaceFlag(MonsterRaceFlag.RF_MALE), "[" + flags + "]");

            String flagsOff = "flags-off:" + shape.formatted("SPIRIT").replace("SHRIEK", "CLEAR_WEB");
            MonsterRace off = byName(load("flagsoff-last-" + n + ".txt", rec("Solo") + flagsOff), "Solo");
            assertFalse(off.hasMonsterRaceFlag(MonsterRaceFlag.RF_SPIRIT), "[" + flagsOff + "]");

            String spells = "spells:" + shape.formatted("BLINK");
            Flag<MonsterSpell> spellFlags =
                    field(byName(load("spells-last-" + n++ + ".txt", rec("Solo") + spells), "Solo"), "spells");
            assertTrue(spellFlags.has(MonsterSpell.RSF_BLINK), "[" + spells + "]");
        }
        for (String directive : List.of("flags:", "flags-off:", "spells:")) {
            String line = directive + "|";
            assertNoListEntries(byName(load("last-bar-" + n++ + ".txt", rec("Solo") + line), "Solo"),
                    plain, "[" + line + " last line]");
        }
    }

    /**
     * {@code spells} is a required {@code str} in C's monster parser, so a bare {@code spells:} is
     * {@code PARSE_ERROR_MISSING_FIELD} and stops the load. The grammar cannot tell a bare line from
     * {@code spells: }, which C loads (the {@code NL} fragment takes the blanks before the newline),
     * and treats both as a list with no spells, in the middle of a file and on its last line. Parked
     * 2026-11-19 for every such list, in {@code docs/Parked.md} (the bare-against-blank item).
     *
     * <p>Function aBareSpellsLineLoadsWithNoSpellsHereWhereCRefusesIt coded on 261120, commented in
     * full on 261120.
     */
    @Test
    void aBareSpellsLineLoadsWithNoSpellsHereWhereCRefusesIt() throws Exception {
        MonsterRace plain = soloWithList("plain-bare-spells.txt", "hearing:20");

        assertNoListEntries(soloWithList("spells-bare.txt", "spells:"), plain, "[spells:]");
        assertNoListEntries(byName(load("spells-bare-last.txt", rec("Solo") + "spells:"), "Solo"),
                plain, "[spells: last line]");
    }

    @Test
    void aColourNameIsAcceptedAsInC() throws Exception {
        // parse_monster_color: a value longer than one character goes through color_text_to_attr,
        // which matches the name case-insensitively.
        ParseResult<MonsterRace> r = load("colour-name.txt", "name:Nope\nbase:townsfolk\nglyph:t\ncolor:white\n");
        AngbandDisplayCharacter adc = field(byName(r, "Nope"), "adc");
        assertEquals(ColourEnum.COLOUR_WHITE, adc.getAttributeColour());
    }

    /**
     * {@code parse_monster_color} reads the colour as a {@code sym}, which {@code parser_parse} cuts
     * at the next {@code ':'} with {@code strtok}, skipping colons in front of it and ignoring
     * anything after the last field. So {@code color:r:junk} and {@code color::r} are both red in C.
     * {@code COLOUR_LINE} takes the rest of the line, so {@code MonsterAssembler} sees an unknown name
     * and makes it white. Parked 2026-11-20 for a later release ({@code docs/Parked.md}); this pin
     * flips when that work lands.
     *
     * <p>Function aColonAfterTheColourMakesItWhiteHereWhereCCutsTheValueThere coded on 261120,
     * commented in full on 261120.
     */
    @Test
    void aColonAfterTheColourMakesItWhiteHereWhereCCutsTheValueThere() throws Exception {
        for (String value : List.of("r:junk", ":r")) {
            ParseResult<MonsterRace> r = load("colour-colon.txt",
                    "name:Colon\nbase:townsfolk\nglyph:t\ncolor:" + value + "\n");
            AngbandDisplayCharacter adc = field(byName(r, "Colon"), "adc");
            assertEquals(ColourEnum.COLOUR_WHITE, adc.getAttributeColour(), value);
        }
    }

    /**
     * {@code message-vis:}, {@code message-invis:} and {@code message-miss:} are {@code sym spell
     * ?str message} in C, and {@code add_alternate_spell_message} stores {@code ""} when the message
     * is missing or holds only spaces and tabs. So a line with no second colon, a second colon with
     * nothing after it, and a message of blanks all load, each with the text {@code ""}.
     *
     * <p>Function aMessageWithNoTextLoadsAsEmptyAsInC coded on 261121, commented in full on 261121.
     */
    @Test
    void aMessageWithNoTextLoadsAsEmptyAsInC() throws Exception {
        record Directive(String keyword, MonsterSpellText.MonsterSpellMessageType type) { }
        List<Directive> directives = List.of(
                new Directive("message-vis", MonsterSpellText.MonsterSpellMessageType.VIS),
                new Directive("message-invis", MonsterSpellText.MonsterSpellMessageType.INVIS),
                new Directive("message-miss", MonsterSpellText.MonsterSpellMessageType.MISS));
        for (Directive d : directives) {
            for (String tail : List.of("", ":", ":   ", ":\t ", ": \t")) {
                String line = d.keyword() + ":SHRIEK" + tail;
                ParseResult<MonsterRace> r = load("msg-notext.txt", rec("Solo", "spells:SHRIEK", line));
                List<MonsterSpellText> messages = field(byName(r, "Solo"), "spellMessages");
                assertEquals(1, messages.size(), line);
                assertEquals(d.type(), messages.get(0).getSpellType(), line);
                assertEquals(MonsterSpell.RSF_SHRIEK, messages.get(0).getDamageType(), line);
                assertEquals("", messages.get(0).getSpellMessage(), line);
            }
        }
    }

    /**
     * The message is the last field, so {@code parser_parse} hands the whole rest of the line to
     * {@code parser_getstr}, colons included: {@code message-vis:SHRIEK:It says: hello} stores
     * {@code It says: hello}. The same holds for {@code message-invis:} and {@code message-miss:}.
     *
     * <p>Function aMessageContainingAColonKeepsTheRestOfTheLineAsInC coded on 261121, commented in
     * full on 261121.
     */
    @Test
    void aMessageContainingAColonKeepsTheRestOfTheLineAsInC() throws Exception {
        for (String keyword : List.of("message-vis", "message-invis", "message-miss")) {
            for (String text : List.of("It says: hello", "a:b:c", ":leading", "trailing:")) {
                String line = keyword + ":SHRIEK:" + text;
                ParseResult<MonsterRace> r = load("msg-colon.txt", rec("Solo", "spells:SHRIEK", line));
                List<MonsterSpellText> messages = field(byName(r, "Solo"), "spellMessages");
                assertEquals(1, messages.size(), line);
                assertEquals(text, messages.get(0).getSpellMessage(), line);
            }
        }
    }

    @Test
    void aBareNumberFriendCountLoadsAsInCWhereParseRandomAcceptsIt() throws Exception {
        // parse_random accepts "5" (a base and no dice); FRIEND_DICE now takes a bare number too.
        ParseResult<MonsterRace> r = load("friend-bare.txt", rec("Solo", "friends:100:5:Somebody"));
        List<?> friends = field(byName(r, "Solo"), "friends");
        assertEquals(1, friends.size());
        assertEquals(Integer.valueOf(100), declaredField(friends.get(0), "percentChance"));
        // C keeps only number.dice and number.sides, so the base of 5 is dropped: 0 dice, 0 sides.
        assertEquals(Integer.valueOf(0), declaredField(friends.get(0), "numberDice"));
        assertEquals(Integer.valueOf(0), declaredField(friends.get(0), "numberSides"));
    }

    @Test
    void aLeadingZeroSpeedIsReadAsOctalAsInC() throws Exception {
        // strtol(tok, &z, 0): 010 is 8 in C.
        ParseResult<MonsterRace> r = load("speed-octal.txt", rec("Solo", "speed:010"));
        assertEquals(8, (int) field(byName(r, "Solo"), "speed"));
    }

    @Test
    void aHexSpeedIsReadAsSixteenAsInC() throws Exception {
        // strtol(tok, &z, 0): 0x10 is 16 in C, and INTEGER now takes the 0x prefix.
        ParseResult<MonsterRace> r = load("speed-hex.txt", rec("Solo", "speed:0x10"));
        assertEquals(16, (int) field(byName(r, "Solo"), "speed"));
    }

    @Test
    void aNegativeSpellPowerIsRefusedAsInCsUint() {
        // spell-power is "uint" in C and parser_parse refuses a leading minus.
        assertRefusedWith("power-negative.txt", rec("Solo", "spell-power:-1"), "illegal spell power value: -1");
    }

    @Test
    void aNegativeDropChanceIsRefusedAsInCsUint() {
        assertRefusedWith("drop-negative.txt", rec("Solo", "drop:scroll:Phase Door:-5:1:1"),
                "illegal percentage value: -5");
    }

    // =====================================================================
    // (6) WHERE THE ASSEMBLER DIFFERS FROM C (see docs/Assembler_Issues.md)
    // =====================================================================

    @Test
    void aMonsterWithNoSpellPowerLineGetsItsLevelAsSpellPower() throws Exception {
        // parse_monster_depth sets spell_power = level; spell-power: only overrides it afterwards.
        ParseResult<MonsterRace> r = load("power-default.txt", rec("Solo", "depth:20"));
        assertEquals(20, (int) field(byName(r, "Solo"), "spellPower"));
    }

    @Test
    void aMonsterWithNeitherDepthNorSpellPowerHasSpellPowerZero() throws Exception {
        // A zeroed race: level 0, so spell_power 0.
        ParseResult<MonsterRace> r = load("power-none.txt", rec("Solo"));
        assertEquals(0, (int) field(byName(r, "Solo"), "spellPower"));
    }

    @Test
    void theRealFilesRacesWithNoSpellPowerLineGetTheirLevelAsSpellPower() throws Exception {
        // grey mold is depth:1 with no spell-power: line, so C stores 1.
        MonsterRace mold = byName(real, "grey mold");
        assertNotNull(mold);
        assertEquals(1, (int) field(mold, "level"));
        assertEquals(1, (int) field(mold, "spellPower"));
    }

    @Test
    void aSpellPowerLineAfterDepthOverridesTheLevel() throws Exception {
        // parse_monster_spell_power runs after parse_monster_depth, so the explicit value wins.
        ParseResult<MonsterRace> r = load("depth-then-power.txt", rec("Solo", "depth:20", "spell-power:5"));
        assertEquals(5, (int) field(byName(r, "Solo"), "spellPower"));
    }

    @Test
    void aSpellPowerLineBeforeDepthIsOverwrittenByTheLevel() throws Exception {
        // C: depth: runs after spell-power: and sets spell_power = level, so C gives 20.
        ParseResult<MonsterRace> r = load("power-then-depth.txt", rec("Solo", "spell-power:5", "depth:20"));
        assertEquals(20, (int) field(byName(r, "Solo"), "spellPower"));
    }

    @Test
    void aSecondDepthLineResetsSpellPowerToTheNewLevel() throws Exception {
        // Each depth: line runs parse_monster_depth again, so it overwrites an earlier spell-power: too.
        ParseResult<MonsterRace> r = load("depth-power-depth.txt", rec("Solo", "depth:10", "spell-power:5", "depth:20"));
        assertEquals(20, (int) field(byName(r, "Solo"), "spellPower"));
    }

    @Test
    void aMonsterWithNoPluralLineHasANullPluralAsCDoes() throws Exception {
        ParseResult<MonsterRace> r = load("plural-absent.txt", rec("Solo"));
        assertNull(field(byName(r, "Solo"), "plural"));
    }

    @Test
    void aMonsterWithNoColourLineGetsDarkAsCLeavesTheAttrAtZero() throws Exception {
        ParseResult<MonsterRace> r = load("no-colour.txt", "name:Grey\nbase:townsfolk\nglyph:t\n");
        AngbandDisplayCharacter adc = field(byName(r, "Grey"), "adc");
        assertEquals(ColourEnum.COLOUR_DARK, adc.getAttributeColour());
        assertEquals('t', adc.getNarrowCharacter());
    }

    @Test
    void anExplicitGlyphOutsideTheBasicMultilingualPlaneIsKeptWhole() throws Exception {
        // parse_monster_glyph stores parser_getchar in a wchar_t, so U+1F409 loads. The port keeps it in
        // the wide half of the display character and leaves the narrow half at NUL.
        ParseResult<MonsterRace> r = load("astral-glyph.txt",
                "name:Dragonfly\nbase:townsfolk\ncolor:w\nglyph:🐉\n");

        AngbandDisplayCharacter adc = field(byName(r, "Dragonfly"), "adc");
        assertEquals(0x1F409, adc.getWideCharacter());
        assertEquals('\0', adc.getNarrowCharacter());
        assertEquals(0x1F409, adc.getCharacter().codePointAt(0));
        assertEquals(ColourEnum.COLOUR_WHITE, adc.getAttributeColour());
    }

    @Test
    void aMonsterWithoutAGlyphLineInheritsABaseGlyphOutsideTheBasicMultilingualPlane() throws Exception {
        // parse_monster_base copies the base's d_char, a wchar_t, into the race when it reads base:. The
        // base here holds U+1F409 in its wide half and NUL in its narrow half, as MonsterBaseAssembler
        // stores it, so the race must take the wide half or its display character is built from NUL.
        MonsterBase wideBase = new MonsterBase("wide-test-base", "wide", new Flag<>(MonsterRaceFlag.class),
                '\0', 0x1F409, null, "wide");
        List<MonsterBase> original = registeredBases();
        List<MonsterBase> withWide = new ArrayList<>(original);
        withWide.addFirst(wideBase);
        MonsterRegistry.setMonsterBases(withWide);
        try {
            ParseResult<MonsterRace> r = load("astral-base.txt", "name:Heir\nbase:wide-test-base\ncolor:w\n");

            AngbandDisplayCharacter adc = field(byName(r, "Heir"), "adc");
            assertEquals(0x1F409, adc.getWideCharacter(), "the base's wide glyph is inherited");
            assertEquals(0x1F409, adc.getCharacter().codePointAt(0));
        } finally {
            MonsterRegistry.setMonsterBases(original);
        }
    }

    /**
     * Reads the bases {@link MonsterRegistry} holds, so a test can add one and put the list back.
     */
    @SuppressWarnings("unchecked")
    private static List<MonsterBase> registeredBases() throws Exception {
        Field f = MonsterRegistry.class.getDeclaredField("monsterBases");
        f.setAccessible(true);
        return (List<MonsterBase>) f.get(null);
    }

    @Test
    void aMessageForAnUnknownSpellEndsTheLoadAsInC() {
        // C: grab_name fails -> PARSE_ERROR_INVALID_SPELL_NAME.
        assertRefusedWith("msg-unknown-spell.txt", rec("Solo", "spells:SHRIEK", "message-vis:NOTASPELL:Hello"),
                "illegal spell message: message-vis:NOTASPELL:Hello");
    }

    @Test
    void aMessageSpellNameInLowerCaseOrWithThePrefixEndsTheLoadAsInCsStreq() {
        // grab_name compares with streq against r_info_spell_flags, whose rows are the bare upper-case
        // names ("BLINK"). So "blink" and "RSF_BLINK" match no row: PARSE_ERROR_INVALID_SPELL_NAME.
        // (The spells: line is lenient on both, an accepted deviation; message lines are not.)
        assertRefusedWith("msg-lower.txt", rec("Solo", "message-vis:blink:Hello"),
                "illegal spell message: message-vis:blink:Hello");
        assertRefusedWith("msg-prefix.txt", rec("Solo", "message-invis:RSF_BLINK:Hello"),
                "illegal spell message: message-invis:RSF_BLINK:Hello");
    }

    @Test
    void aMessageForTheNoneAndMaxRowsIsAcceptedAsInCsGrabName() throws Exception {
        // grab_name scans N_ELEMENTS(r_info_spell_flags) - 1 rows, which is every row from NONE to MAX.
        ParseResult<MonsterRace> r = load("msg-sentinels.txt", rec("Solo",
                "message-vis:NONE:Nothing.", "message-miss:MAX:Everything."));
        List<MonsterSpellText> messages = field(byName(r, "Solo"), "spellMessages");
        assertEquals(2, messages.size());
        assertEquals(MonsterSpell.RSF_MAX, messages.get(0).getDamageType());
        assertEquals(MonsterSpell.RSF_NONE, messages.get(1).getDamageType());
    }

    @Test
    void aMessageOfOnlySpacesAndTabsIsStoredEmptyAsInC() throws Exception {
        // add_alternate_spell_message: a NULL message or one that contains_only_spaces becomes "".
        ParseResult<MonsterRace> r = load("msg-blank.txt", rec("Solo",
                "message-vis:SHRIEK: \t "));
        List<MonsterSpellText> messages = field(byName(r, "Solo"), "spellMessages");
        assertEquals(1, messages.size());
        assertEquals("", messages.get(0).getSpellMessage());
    }

    @Test
    void aMessageWithTextAfterLeadingSpacesIsKeptWhole() throws Exception {
        ParseResult<MonsterRace> r = load("msg-spaced.txt", rec("Solo",
                "message-vis:SHRIEK: a shriek "));
        List<MonsterSpellText> messages = field(byName(r, "Solo"), "spellMessages");
        assertEquals(" a shriek ", messages.get(0).getSpellMessage());
    }

    @Test
    void aMessageForASpellTheMonsterDoesNotCastIsKeptAsInC() throws Exception {
        // C keeps every message whose spell name is valid, whether or not spells: lists it.
        ParseResult<MonsterRace> r = load("msg-uncast-spell.txt", rec("Solo", "spells:SHRIEK", "message-vis:BLINK:Hello"));
        List<MonsterSpellText> messages = field(byName(r, "Solo"), "spellMessages");
        assertEquals(1, messages.size());
        assertEquals(MonsterSpell.RSF_BLINK, messages.get(0).getDamageType());
    }

    @Test
    void anUnknownColourCycleGroupIsSilentAsInC() throws Exception {
        // visuals_cycler_set_cycle_for_race returns quietly when the cycle is not found.
        ParseResult<MonsterRace> r = load("cycle-group.txt", rec("Solo", "color-cycle:nogroup:nocycle"));
        assertEquals(1, r.items().size());
        assertNull(field(byName(r, "Solo"), "cycler"));
    }

    @Test
    void anUnknownColourCycleNameInAKnownGroupIsSilentAsInC() throws Exception {
        ParseResult<MonsterRace> r = load("cycle-name.txt", rec("Solo", "color-cycle:fancy:nocycle"));
        assertNull(field(byName(r, "Solo"), "cycler"));
    }

    @Test
    void aDropWithMinOrMaxAbove99IsRefusedAsInCInvalidItemNumber() {
        assertRefusedWith("drop-big-min.txt", rec("Solo", "drop:scroll:Phase Door:100:100:5"),
                "out of bounds minimum value: 100");
        assertRefusedWith("drop-big-max.txt", rec("Solo", "drop:scroll:Phase Door:100:5:100"),
                "out of bounds maximum value: 100");
    }

    @Test
    void aDropWithMinAndMaxFrom0To99IsAcceptedAtBothEdges() throws Exception {
        ParseResult<MonsterRace> r = load("drop-edges.txt", rec("Solo",
                "drop:scroll:Phase Door:0:0:99"));
        List<?> drops = field(byName(r, "Solo"), "drops");
        assertEquals(Integer.valueOf(0), declaredField(drops.get(0), "min"));
        assertEquals(Integer.valueOf(99), declaredField(drops.get(0), "max"));
        assertEquals(Integer.valueOf(0), declaredField(drops.get(0), "percentChance"));
    }

    @Test
    void aDropWithANegativeMinOrMaxIsRefusedAsInCsUint() {
        assertRefusedWith("drop-neg-min.txt", rec("Solo", "drop:scroll:Phase Door:100:-1:5"),
                "illegal minimum value: -1");
        assertRefusedWith("drop-neg-max.txt", rec("Solo", "drop:scroll:Phase Door:100:5:-1"),
                "illegal maximum value: -1");
    }

    @Test
    void dropsAreInReverseFileOrderAsInCsChain() throws Exception {
        // parse_monster_drop pushes on the head of r->drops, so C walks the later line first.
        ParseResult<MonsterRace> r = load("drop-order.txt", rec("Solo",
                "drop:scroll:Phase Door:10:1:1", "drop:potion:Cure Light Wounds:20:1:1"));
        List<?> drops = field(byName(r, "Solo"), "drops");
        assertEquals(2, drops.size());
        assertEquals(Integer.valueOf(20), declaredField(drops.get(0), "percentChance"));
        assertEquals(Integer.valueOf(10), declaredField(drops.get(1), "percentChance"));
    }

    @Test
    void aDropFollowedByADropBaseHasTheDropBaseFirstAsInC() throws Exception {
        // drop: and drop-base: share one chain in C, each pushed on the head, so the later
        // drop-base: line is walked first. drop-base: carries no kind, drop: does.
        ParseResult<MonsterRace> r = load("drop-mixed.txt", rec("Solo",
                "drop:scroll:Phase Door:100:1:1", "drop-base:mushroom:100:1:2"));
        List<?> drops = field(byName(r, "Solo"), "drops");
        assertEquals(2, drops.size());
        assertNull(declaredField(drops.get(0), "kind"));
        assertNotNull(declaredField(drops.get(1), "kind"));
    }

    @Test
    void dropAndDropBaseLinesInterleaveInReverseFileOrderAsInC() throws Exception {
        // Three lines alternating kinds: the single chain is the whole file reversed, which a
        // drop:-list-then-drop-base:-list split could not reproduce.
        ParseResult<MonsterRace> r = load("drop-interleave.txt", rec("Solo",
                "drop:scroll:Phase Door:10:1:1",
                "drop-base:mushroom:20:1:2",
                "drop:potion:Cure Light Wounds:30:1:1"));
        List<?> drops = field(byName(r, "Solo"), "drops");
        assertEquals(3, drops.size());
        assertEquals(Integer.valueOf(30), declaredField(drops.get(0), "percentChance"));
        assertNotNull(declaredField(drops.get(0), "kind"));
        assertEquals(Integer.valueOf(20), declaredField(drops.get(1), "percentChance"));
        assertNull(declaredField(drops.get(1), "kind"));
        assertEquals(Integer.valueOf(10), declaredField(drops.get(2), "percentChance"));
        assertNotNull(declaredField(drops.get(2), "kind"));
    }

    @Test
    void friendsAreInReverseFileOrderAsInCsChain() throws Exception {
        ParseResult<MonsterRace> r = load("friend-order.txt", rec("Solo",
                "friends:100:1d1:Alpha", "friends:100:1d1:Beta"));
        List<?> friends = field(byName(r, "Solo"), "friends");
        assertEquals("Beta", declaredField(friends.get(0), "name"));
        assertEquals("Alpha", declaredField(friends.get(1), "name"));
    }

    @Test
    void friendsBaseAreInReverseFileOrderAsInCsChain() throws Exception {
        // parse_monster_friends_base pushes on the head of r->friends_base, so C walks the later
        // line first.
        ParseResult<MonsterRace> r = load("friend-base-order.txt", rec("Solo",
                "friends-base:100:1d1:spider", "friends-base:100:1d1:ant"));
        List<?> friendsBase = field(byName(r, "Solo"), "friendsBase");
        assertEquals(2, friendsBase.size());
        MonsterBase first = declaredField(friendsBase.get(0), "base");
        MonsterBase second = declaredField(friendsBase.get(1), "base");
        assertEquals("ant", first.getCodeName());
        assertEquals("spider", second.getCodeName());
    }

    @Test
    void mimicsAreInReverseFileOrderAsInCsChain() throws Exception {
        // parse_monster_mimic pushes on the head of r->mimic_kinds, so C walks the later line first.
        ParseResult<MonsterRace> r = load("mimic-order.txt", rec("Solo",
                "mimic:gold:copper", "mimic:potion:Cure Light Wounds"));
        List<?> mimics = field(byName(r, "Solo"), "mimicKinds");
        assertEquals(2, mimics.size());
        assertEquals("Cure Light Wounds", declaredField(mimics.get(0), "name"));
        assertEquals("copper", declaredField(mimics.get(1), "name"));
    }

    @Test
    void shapesAreInReverseFileOrderAsInCsChain() throws Exception {
        // parse_monster_shape pushes on the head of r->shapes, so C walks the later line first. The
        // names stay unresolved here: resolveShapes runs only once every race is loaded.
        ParseResult<MonsterRace> r = load("shapes-order.txt", rec("Solo",
                "shape:Alpha", "shape:Beta", "shape:Gamma"));
        List<?> shapes = field(byName(r, "Solo"), "shapes");
        assertEquals(3, shapes.size());
        assertEquals("Gamma", declaredField(shapes.get(0), "name"));
        assertEquals("Beta", declaredField(shapes.get(1), "name"));
        assertEquals("Alpha", declaredField(shapes.get(2), "name"));
    }

    @Test
    void aFriendsBaseChanceAbove100IsKeptAsInC() throws Exception {
        // parse_monster_friends_base stores parser_getuint(chance) with no upper bound.
        ParseResult<MonsterRace> r = load("fb-chance.txt", rec("Solo", "friends-base:150:1d2:spider"));
        List<?> friendsBase = field(byName(r, "Solo"), "friendsBase");
        assertEquals(Integer.valueOf(150), declaredField(friendsBase.get(0), "percentChance"));
    }

    @Test
    void aFriendRoleInCapitalsIsRefusedAsInCsCaseSensitiveStreq() {
        // streq(role_name, "servant") in C, so "Servant" is PARSE_ERROR_INVALID_MONSTER_ROLE.
        assertRefusedWith("role-case.txt", rec("Solo", "friends:100:1d2:Somebody:Servant"),
                "illegal friends role value: Servant");
        assertRefusedWith("role-case-base.txt", rec("Solo", "friends-base:100:1d2:spider:Bodyguard"),
                "illegal friends role value: Bodyguard");
    }

    @Test
    void aNegativeFriendChanceIsRefusedAsInCsUint() {
        assertRefusedWith("friend-neg.txt", rec("Solo", "friends:-5:1d2:Somebody"), "illegal chance value: -5");
        assertRefusedWith("friend-base-neg.txt", rec("Solo", "friends-base:-5:1d2:spider"),
                "illegal chance value: -5");
    }

    @Test
    void aFriendsBaseNamingNoBaseEndsTheLoad() {
        assertRefusedWith("friend-base-unknown.txt", rec("Solo", "friends-base:100:1d2:notabase"),
                "illegal friends base value: notabase");
    }

    @Test
    void aFriendCountThatOverflowsIntEndsTheLoadAsInC() {
        // C: parse_random rejects a number above INT_MAX, so the friends line is a parser error.
        assertRefusedWith("die-overflow.txt", rec("Solo", "friends:100:99999999999d2:Somebody"),
                "illegal friend die value: 99999999999d2");
    }

    @Test
    void aFriendBaseCountThatOverflowsIntEndsTheLoadAsInC() {
        assertRefusedWith("die-base-overflow.txt", rec("Solo", "friends-base:100:99999999999d2:spider"),
                "illegal friends base die value: 99999999999d2");
    }

    @Test
    void twoBadFriendsBaseLinesStillEndTheLoadButTheLaterLineIsReportedFirst() {
        // C stops at the first bad line in file order (the die, at parse time). The grammar keeps
        // friends-base: entries in C's head-pushed (reverse file) order and the assembler walks that list,
        // so the later line's fault is the one named. Either way the load ends.
        DataFileParseException e = refused("friends-base-two-bad.txt", rec("Solo",
                        "friends-base:100:99999999999d2:spider",
                        "friends-base:100:1d2:spider:wizard"));
        assertTrue(e.getMessage().contains("illegal friends role value: wizard"), e::getMessage);
    }

    @Test
    void aBadDieOnAFriendsBaseLineHidesThatLinesRoleErrorAsInC() {
        // C: parser_parse rejects the rand field before parse_monster_friends_base runs, so the
        // role is never looked at on a line whose die is bad.
        DataFileParseException e = refused("friends-base-two-faults.txt", rec("Solo", "friends-base:100:99999999999d2:spider:wizard"));
        assertTrue(e.getMessage().contains("illegal friends base die value"), e::getMessage);
        assertFalse(e.getMessage().contains("friends role"), e::getMessage);
    }

    @Test
    void aBlowDamageThatOverflowsIntEndsTheLoadAsInC() {
        assertRefusedWith("blow-overflow.txt", rec("Solo", "blow:CLAW:HURT:99999999999d2"),
                "illegal blow damage value: 99999999999d2");
    }

    @Test
    void aFlagsOffLineBeforeBaseRemovesTheBaseFlagHereWhereCAddsItBack() throws Exception {
        // C: parse_monster_base does rf_union with the base's flags when base: is read, after
        // flags-off: has run, so SPIRIT (a townsfolk flag) is set in C.
        ParseResult<MonsterRace> r = load("flagsoff-first.txt", "name:Solo\nflags-off:SPIRIT\nbase:townsfolk\ncolor:w\nglyph:t\n");
        assertFalse(byName(r, "Solo").hasMonsterRaceFlag(MonsterRaceFlag.RF_SPIRIT));
    }

    @Test
    void aGlyphLineBeforeBaseKeepsItsGlyphHereWhereCOverwritesItWithTheBases() throws Exception {
        // C: parse_monster_base sets d_char from the base ('t' for townsfolk) when base: is read.
        ParseResult<MonsterRace> r = load("glyph-first.txt", "name:Solo\nglyph:x\nbase:townsfolk\ncolor:w\n");
        AngbandDisplayCharacter adc = field(byName(r, "Solo"), "adc");
        assertEquals('x', adc.getNarrowCharacter());
    }

    @Test
    void aFlagsOffLineBeforeAFlagsLineNamingTheSameFlagLeavesItOffHereWhereCLeavesItOn() throws Exception {
        // C: parse_monster_flags and parse_monster_flags_off act one line at a time, so flags-off:EVIL
        // (nothing to remove yet) followed by flags:EVIL leaves EVIL set. Java applies every flags:
        // entry and then every flags-off: entry, so EVIL ends off. Accepted deviation, see
        // docs/Accepted_Deviations.md ("A flags-off: or glyph: line before base: ...", second part).
        ParseResult<MonsterRace> r = load("flagsoff-before-flags.txt",
                "name:Solo\nbase:townsfolk\ncolor:w\nflags-off:EVIL\nflags:EVIL\n");
        assertFalse(byName(r, "Solo").hasMonsterRaceFlag(MonsterRaceFlag.RF_EVIL));
    }

    /**
     * {@code base:townsfolk} then {@code base:mold} gives a race with only the mold's flags and glyph. C runs
     * {@code parse_monster_base} for each line, so the {@code rf_union} of the first keeps townsfolk's
     * {@code SPIRIT} and {@code CLEAR_WEB} alongside mold's flags; both take the last base's glyph {@code m} and
     * point {@code r->base} at mold. Accepted 2026-10-26 ({@code docs/Accepted_Deviations.md}, "A second
     * {@code base:} line replaces the first").
     *
     * <p>Function aSecondBaseLineReplacesTheFirstHereWhereCKeepsTheFlagsOfBoth coded on 261218, commented in full
     * on 261218.
     */
    @Test
    void aSecondBaseLineReplacesTheFirstHereWhereCKeepsTheFlagsOfBoth() throws Exception {
        ParseResult<MonsterRace> r = load("two-bases.txt", "name:Solo\nbase:townsfolk\nbase:mold\ncolor:w\n");
        MonsterRace solo = byName(r, "Solo");
        assertSame(MonsterRegistry.lookupMonsterBase("mold"), field(solo, "base"));
        assertTrue(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_HURT_FIRE), "mold's flag");
        assertTrue(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_NEVER_MOVE), "mold's flag");
        assertFalse(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_SPIRIT), "townsfolk's flag, which C keeps");
        assertFalse(solo.hasMonsterRaceFlag(MonsterRaceFlag.RF_CLEAR_WEB), "townsfolk's flag, which C keeps");
        AngbandDisplayCharacter adc = field(solo, "adc");
        assertEquals('m', adc.getNarrowCharacter(), "the last base's glyph, as in C");
    }

    /**
     * Two races named {@code Twin}, the second with {@code friends:100:1d2:same}: its friend resolves to the
     * first {@code Twin}. C's {@code finish_parse_monster} matches {@code same} with {@code my_stricmp} and points
     * the friend at the race being converted, so in C it is the second {@code Twin} itself. Java swaps
     * {@code same} for the race's name and looks that up, which finds the first race of that name. Accepted
     * 2026-10-26 ({@code docs/Accepted_Deviations.md}, "A {@code friends:} name of {@code same} is resolved by
     * name").
     *
     * <p>Resolution looks races up in {@link MonsterRegistry}, so the test swaps the two races in for the
     * loaded list, runs the second pass as {@code MonsterDataLoader.loadMonsters} does, and puts the loaded
     * list back afterwards.
     *
     * <p>Function aSameFriendOfARepeatedNameResolvesToTheFirstRaceHereWhereCPointsAtItself coded on 261218,
     * commented in full on 261218.
     */
    @Test
    void aSameFriendOfARepeatedNameResolvesToTheFirstRaceHereWhereCPointsAtItself() throws Exception {
        ParseResult<MonsterRace> r = load("twins.txt",
                rec("Twin") + rec("Twin", "friends:100:1d2:same"));
        MonsterRace first = r.items().get(0);
        MonsterRace second = r.items().get(1);
        assertEquals("Twin", first.getName());
        assertEquals("Twin", second.getName());

        List<MonsterRace> loaded = new ArrayList<>(MonsterRegistry.getMonsterRaces());
        try {
            MonsterRegistry.setMonsterRaces(r.items());
            second.resolveFriends();
            List<?> friends = field(second, "friends");
            assertEquals(1, friends.size());
            assertSame(first, declaredField(friends.get(0), "race"), "Java: the first Twin");
            assertNotSame(second, declaredField(friends.get(0), "race"), "C: the second Twin itself");
        } finally {
            MonsterRegistry.setMonsterRaces(loaded);
        }
    }

    // =====================================================================
    // (7) SPELL POWER: parse_monster_depth AND parse_monster_spell_power
    // =====================================================================

    @Test
    void aNegativeDepthLoadsWithTheSameNegativeSpellPowerAsInC() throws Exception {
        // parse_monster_depth reads level as a signed int and copies it to spell_power with no sign check.
        ParseResult<MonsterRace> r = load("depth-negative.txt", rec("Solo", "depth:-5"));
        assertEquals(-5, (int) field(byName(r, "Solo"), "level"));
        assertEquals(-5, (int) field(byName(r, "Solo"), "spellPower"));
    }

    @Test
    void aNegativeDepthFollowedBySpellPowerKeepsTheSpellPower() throws Exception {
        ParseResult<MonsterRace> r = load("depth-neg-power.txt", rec("Solo", "depth:-5", "spell-power:3"));
        assertEquals(-5, (int) field(byName(r, "Solo"), "level"));
        assertEquals(3, (int) field(byName(r, "Solo"), "spellPower"));
    }

    @Test
    void aSpellPowerOfMinusZeroIsRefusedAsInCsLeadingMinusTest() {
        // parser_parse tests *tok == '-', not the value, so -0 is refused too.
        assertRefusedWith("power-minus-zero.txt", rec("Solo", "spell-power:-0"), "illegal spell power value: -0");
    }

    @Test
    void aNegativeSpellPowerAfterDepthIsRefusedAsInC() {
        assertRefusedWith("depth-then-neg-power.txt", rec("Solo", "depth:20", "spell-power:-1"),
                "illegal spell power value: -1");
    }

    @Test
    void aNegativeSpellPowerOverwrittenByALaterDepthLoadsHereWhereCRefusesIt() throws Exception {
        // ACCEPTED DEVIATION (docs/Accepted_Deviations.md, "Monster"): C refuses "spell-power:-1" as it
        // reads the line. The parse record keeps only the last of the two lines, so the depth wins.
        ParseResult<MonsterRace> r = load("neg-power-then-depth.txt", rec("Solo", "spell-power:-1", "depth:20"));
        assertEquals(20, (int) field(byName(r, "Solo"), "spellPower"));
    }

    // =====================================================================
    // (8) SENTINEL ROWS, ABSENT BASE, BLANK AND NEGATIVE FIELDS
    // =====================================================================

    @Test
    void aSpellNamedNoneAmongOthersOnASpellsLineIsStillRefused() throws Exception {
        // spells: goes through grab_flag, which refuses NONE wherever it falls in the list; message-*:
        // goes through grab_name, which accepts it (pinned above).
        assertRefusedWith("spells-none-again.txt", rec("Solo", "spells:SHRIEK | NONE"),
                "illegal spell value: NONE");
    }

    @Test
    void aRecordWithNoBaseLineLoadsWithANullBaseAsInC() throws Exception {
        // parse_monster_base never runs, so r->base stays NULL and the flags and glyph come from the record.
        ParseResult<MonsterRace> r = load("no-base.txt", "name:Solo\nglyph:t\ncolor:w\n");
        MonsterRace solo = byName(r, "Solo");
        assertNull(field(solo, "base"));
        AngbandDisplayCharacter adc = field(solo, "adc");
        assertEquals('t', adc.getNarrowCharacter());
        assertEquals(ColourEnum.COLOUR_WHITE, adc.getAttributeColour());
    }

    @Test
    void aDropBaseWithNoKindKeepsItsTvalAndFigures() throws Exception {
        ParseResult<MonsterRace> r = load("dropbase-fields.txt", rec("Solo",
                "drop-base:mushroom:25:2:7"));
        List<?> drops = field(byName(r, "Solo"), "drops");
        assertEquals(1, drops.size());
        assertNull(declaredField(drops.get(0), "kind"));
        assertEquals(Integer.valueOf(25), declaredField(drops.get(0), "percentChance"));
        assertEquals(Integer.valueOf(2), declaredField(drops.get(0), "min"));
        assertEquals(Integer.valueOf(7), declaredField(drops.get(0), "max"));
    }

    @Test
    void aMonsterWithNoDescLineHasNullTextAsInC() throws Exception {
        ParseResult<MonsterRace> r = load("no-desc.txt", rec("Solo"));
        assertNull(field(byName(r, "Solo"), "text"));
    }
}
