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
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;
import uk.co.jackoftradesltd.middle.monsters.MonsterSpellType;
import uk.co.jackoftradesltd.middle.monsters.Summon;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link MonsterSpellReader}: file text -&gt;
 * {@code MonsterSpellLexer}/{@code MonsterSpellGrammar} -&gt; {@code MonsterSpellParseRecord} -&gt;
 * {@code MonsterSpellAssembler} -&gt; {@link MonsterSpellType}.
 *
 * <p>{@code monster_spell.txt} is the most structurally awkward file in the suite, and the
 * tests concentrate on the four places where that structure has to reproduce a C behaviour
 * that no other grammar exercises:
 * <ul>
 *   <li><b>The implicit level-0 block.</b> [C] {@code parse_mon_spell_name} in {@code mon-init.c}
 *       allocates a {@code monster_spell_level} the moment a {@code name:} is seen, so the
 *       {@code lore:}/{@code message-*:} lines that appear <em>before</em> the first
 *       {@code power-cutoff:} belong to a level whose power is 0. Every one of the 91 shipped
 *       records relies on this.</li>
 *   <li><b>The optional {@code msgt:} directive.</b> 49 of the 91 records omit it entirely; in
 *       [C] they keep the zeroed {@code msgt} rather than failing.</li>
 *   <li><b>The teleport effect subtypes.</b> {@code monster_spell.txt} is the only data file in
 *       the game that supplies a subtype to {@code TELEPORT}/{@code TELEPORT_TO}, and
 *       [C] {@code effect_subtype} ({@code effects.c}) accepts exactly one string for each -
 *       {@code AWAY} for the former, {@code SELF} for the latter - and rejects everything else,
 *       including the other's string and {@code NONE}.</li>
 *   <li><b>Repeated free-text directives.</b> [C] {@code string_append}s successive
 *       {@code lore:}/{@code message-*:} lines within one level rather than overwriting.</li>
 * </ul>
 *
 * <p><b>Observability note.</b> {@link MonsterSpellType} and {@code MonsterSpellLevel} expose no
 * accessors, so the value assertions read their private fields reflectively through {@link #field}.
 * The tests added on 261017 do this to pin what the reader hands back - file order, and the hit,
 * message type, effect count and level powers of all 91 shipped records, worked out from the
 * upstream file rather than from the Java - and the places the grammar and assembler differ from
 * C (see {@code docs/grammar_issues.md} and {@code docs/Assembler_Issues.md}). The older tests
 * above them still assert accept/reject only.
 *
 * @author Rowan Crowther
 *
 * <p>Class MonsterSpellReaderTest coded before 261017, commented in full on 261017.
 */
class MonsterSpellReaderTest {

    private static final String REAL_FILE = "lib/gamedata/monster_spell.txt";

    /**
     * The number of {@code name:} blocks in the shipped file.
     *
     * <p>Field REAL_FILE_RECORDS coded before 261017, updated on 261211 once the record-count
     * header had gone.
     */
    private static final int REAL_FILE_RECORDS = 91;

    /**
     * One row per {@code name:} block of the upstream {@code lib/gamedata/monster_spell.txt}, in
     * file order, worked out from that file and not from the Java: spell name, {@code msgt:} text
     * ("" if the record has none), {@code hit:}, the number of {@code effect:} lines, and the level
     * powers C's chain would hold. C allocates a level at {@code name:} time with power 0, and each
     * {@code power-cutoff:} appends another, so the list always starts with 0.
     */
    private static final String[][] UPSTREAM = {
            {"SHRIEK", "SHRIEK", "100", "2", "0"},
            {"WHIP", "", "100", "1", "0"},
            {"SPIT", "", "100", "1", "0"},
            {"SHOT", "", "50", "1", "0,25,50"},
            {"ARROW", "", "50", "1", "0,16,32,48"},
            {"BOLT", "", "50", "1", "0,25,50"},
            {"BR_ACID", "BR_ACID", "100", "1", "0"},
            {"BR_ELEC", "BR_ELEC", "100", "1", "0"},
            {"BR_FIRE", "BR_FIRE", "100", "1", "0"},
            {"BR_COLD", "BR_FROST", "100", "1", "0"},
            {"BR_POIS", "BR_GAS", "100", "1", "0"},
            {"BR_NETH", "BR_NETHER", "100", "1", "0"},
            {"BR_LIGHT", "BR_LIGHT", "100", "1", "0"},
            {"BR_DARK", "BR_DARK", "100", "1", "0"},
            {"BR_SOUN", "BR_SOUND", "100", "1", "0"},
            {"BR_CHAO", "BR_CHAOS", "100", "1", "0"},
            {"BR_DISE", "BR_DISEN", "100", "1", "0"},
            {"BR_NEXU", "BR_NEXUS", "100", "1", "0"},
            {"BR_TIME", "BR_TIME", "100", "1", "0"},
            {"BR_INER", "BR_INERTIA", "100", "1", "0"},
            {"BR_GRAV", "BR_GRAVITY", "100", "1", "0"},
            {"BR_SHAR", "BR_SHARDS", "100", "1", "0"},
            {"BR_PLAS", "BR_PLASMA", "100", "1", "0"},
            {"BR_WALL", "BR_FORCE", "100", "1", "0"},
            {"BR_MANA", "", "100", "1", "0"},
            {"BOULDER", "", "60", "1", "0"},
            {"WEAVE", "CREATE_TRAP", "100", "1", "0"},
            {"BA_ACID", "", "100", "1", "0"},
            {"BA_ELEC", "", "100", "1", "0"},
            {"BA_FIRE", "", "100", "1", "0,80"},
            {"BA_COLD", "", "100", "1", "0,80"},
            {"BA_POIS", "", "100", "1", "0,60"},
            {"BA_SHAR", "", "100", "1", "0,70"},
            {"BA_NETH", "", "100", "1", "0,80"},
            {"BA_WATE", "", "100", "1", "0"},
            {"BA_MANA", "", "100", "1", "0"},
            {"BA_HOLY", "", "100", "1", "0"},
            {"BA_DARK", "", "100", "1", "0,70"},
            {"BA_LIGHT", "", "100", "1", "0,70"},
            {"STORM", "", "100", "3", "0,80"},
            {"DRAIN_MANA", "", "100", "1", "0"},
            {"MIND_BLAST", "", "100", "2", "0"},
            {"BRAIN_SMASH", "", "100", "5", "0"},
            {"WOUND", "", "100", "2", "0,16,32,50,80"},
            {"BO_ACID", "", "100", "1", "0"},
            {"BO_ELEC", "", "100", "1", "0"},
            {"BO_FIRE", "", "100", "1", "0"},
            {"BO_COLD", "", "100", "1", "0"},
            {"BO_POIS", "", "100", "1", "0"},
            {"BO_NETH", "", "100", "1", "0"},
            {"BO_WATE", "", "100", "1", "0"},
            {"BO_MANA", "", "100", "1", "0"},
            {"BO_PLAS", "", "100", "1", "0"},
            {"BO_ICE", "", "100", "1", "0"},
            {"MISSILE", "", "100", "1", "0"},
            {"BE_ELEC", "", "100", "1", "0"},
            {"BE_NETH", "", "100", "1", "0,80"},
            {"SCARE", "CAST_FEAR", "100", "1", "0"},
            {"BLIND", "", "100", "1", "0"},
            {"CONF", "", "100", "1", "0"},
            {"SLOW", "", "100", "1", "0"},
            {"HOLD", "", "100", "1", "0"},
            {"HASTE", "", "100", "1", "0"},
            {"HEAL", "", "100", "1", "0"},
            {"HEAL_KIN", "", "100", "1", "0"},
            {"BLINK", "", "100", "1", "0"},
            {"TPORT", "", "100", "1", "0"},
            {"TELE_TO", "TELEPORT", "100", "1", "0"},
            {"TELE_SELF_TO", "TELEPORT", "100", "1", "0"},
            {"TELE_AWAY", "TELEPORT", "100", "1", "0"},
            {"TELE_LEVEL", "TPLEVEL", "100", "1", "0"},
            {"DARKNESS", "", "100", "2", "0"},
            {"TRAPS", "CREATE_TRAP", "100", "1", "0"},
            {"FORGET", "", "100", "1", "0"},
            {"SHAPECHANGE", "", "100", "1", "0"},
            {"S_KIN", "SUM_MONSTER", "100", "1", "0"},
            {"S_MONSTER", "SUM_MONSTER", "100", "1", "0"},
            {"S_MONSTERS", "SUM_MONSTER", "100", "1", "0"},
            {"S_ANIMAL", "SUM_ANIMAL", "100", "1", "0"},
            {"S_SPIDER", "SUM_SPIDER", "100", "1", "0"},
            {"S_HOUND", "SUM_HOUND", "100", "1", "0"},
            {"S_HYDRA", "SUM_HYDRA", "100", "1", "0"},
            {"S_AINU", "SUM_AINU", "100", "1", "0"},
            {"S_DEMON", "SUM_DEMON", "100", "1", "0"},
            {"S_UNDEAD", "SUM_UNDEAD", "100", "1", "0"},
            {"S_DRAGON", "SUM_DRAGON", "100", "1", "0"},
            {"S_HI_DEMON", "SUM_HI_DEMON", "100", "1", "0"},
            {"S_HI_UNDEAD", "SUM_HI_UNDEAD", "100", "1", "0"},
            {"S_HI_DRAGON", "SUM_HI_DRAGON", "100", "1", "0"},
            {"S_WRAITH", "SUM_WRAITH", "100", "1", "0"},
            {"S_UNIQUE", "SUM_UNIQUE", "100", "1", "0"},
    };

    private static Object savedPains;
    private static Object savedBases;
    private static Object savedSummons;

    @TempDir
    Path tempDir;

    /**
     * Seed the globals the effect assembler reaches into. Two of the shipped spells carry a
     * {@code SUMMON} effect, which resolves through {@link MonsterRegistry#lookupSummon}; loading
     * summons needs monster bases, which need monster pains. Cheaper than a full
     * {@code GameConstants.init()}, and the same seeding trick {@code CurseReaderTest} uses.
     */
    @BeforeAll
    static void seed() throws Exception {
        List<MonsterPain> pains = new PainReader()
                .parseWithResults("lib/gamedata/pain.txt").items();
        savedPains = setStatic("monsterPains", pains);

        List<MonsterBase> bases = new MonsterBaseReader()
                .parseWithResults("lib/gamedata/monster_base.txt").items();
        savedBases = setStatic("monsterBases", bases);

        List<Summon> summons = new SummonReader()
                .parseWithResults("lib/gamedata/summon.txt").items();
        savedSummons = setStatic("summons", summons);
    }

    @AfterAll
    static void restore() throws Exception {
        setStatic("monsterPains", savedPains);
        setStatic("monsterBases", savedBases);
        setStatic("summons", savedSummons);
    }

    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    // ---- fixture helpers -------------------------------------------------


    /**
     * Render one minimal but complete spell block: a name, a hit chance, and the level-0
     * lore/message lines that every record needs in order to have a level at all.
     *
     * @param name  the RSF_ name, without its prefix
     * @param msgt  the message type without its MSG_ prefix, or {@code null} to omit the line
     * @param extra any additional directives to splice in before the lore block
     */
    private static String entry(String name, String msgt, String extra) {
        return "name:" + name + "\n"
                + (msgt == null ? "" : "msgt:" + msgt + "\n")
                + "hit:100\n"
                + (extra == null ? "" : extra)
                + "lore:do something\n"
                + "lore-color-base:Orange\n"
                + "message-vis:{name} does something.\n"
                + "message-invis:Something happens.\n";
    }

    private ParseResult<MonsterSpellType> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new MonsterSpellReader().parseWithResults(file.toString());
    }

    // ---- Happy path: the real shipped file -------------------------------

    @Test
    void cleanLoadOfTheRealFileYieldsAllNinetyOneSpells() throws IOException {
        // The assembler stops the load on a name that fails MonsterSpell.valueOf("RSF_" + name), so
        // a full count with no errors is also proof that all 91 names matched list-mon-spells.h.
        ParseResult<MonsterSpellType> result = new MonsterSpellReader().parseWithResults(REAL_FILE);

        assertEquals(REAL_FILE_RECORDS, result.items().size());
    }

    /**
     * C's {@code parse_file} on a file with no lines calls no handler, so the parser's private
     * pointer stays NULL and {@code finish_parse_mon_spell} sets {@code monster_spells} to NULL with
     * no error. The Java load gives an empty list and does not throw.
     *
     * <p>Function anEmptyFileLoadsNoSpellsWithoutAnError coded on 261211, commented in full on
     * 261211.
     */
    @Test
    void anEmptyFileLoadsNoSpellsWithoutAnError() throws IOException {
        assertEquals(0, load("empty.txt", "").items().size());
    }

    // ---- The optional msgt: directive ------------------------------------

    @Test
    void omittedMsgtLineDoesNotDropTheRecord() throws IOException {
        // [C] never runs parse_mon_spell_message_type for an absent line, leaving the mem_zalloc'd
        // msgt. 49 of the 91 shipped records rely on this; treating "" as an invalid message type
        // silently discarded more than half the spell table.
        ParseResult<MonsterSpellType> result =
                load("no-msgt.txt", entry("BLINK", null, null));

        assertEquals(1, result.items().size(), "a missing msgt: must not drop the record");
    }

    @Test
    void presentMsgtLineIsStillResolvedAndValidated() throws IOException {
        ParseResult<MonsterSpellType> good =
                load("good-msgt.txt", entry("BLINK", "TELEPORT", null));
        assertEquals(1, good.items().size());

        // [C] message_lookup_by_name() returns -1 and the handler returns PARSE_ERROR_INVALID_MESSAGE,
        // which stops the load.
        String badFile = entry("BLINK", "NOT_A_MESSAGE", null);
        DataFileParseException bad = assertThrows(DataFileParseException.class,
                () -> load("bad-msgt.txt", badFile), "an unrecognised msgt: stops the load");
        assertTrue(bad.getMessage().contains("illegal message type value: NOT_A_MESSAGE"), bad::getMessage);
    }

    // ---- Record-level validation -----------------------------------------

    @Test
    void unknownSpellNameStopsTheLoad() {
        // [C] grab_name() fails, parse_mon_spell_name returns PARSE_ERROR_INVALID_SPELL_NAME.
        String file = entry("NOT_A_SPELL", "TELEPORT", null);
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-name.txt", file));

        assertTrue(e.getMessage().contains("Monster spell starting at line: " + lineOf(file, "name:NOT_A_SPELL")),
                e::getMessage);
        assertTrue(e.getMessage().contains("illegal monster spell value: NOT_A_SPELL"), e::getMessage);
    }

    // ---- Effect subtypes: the teleport pair ------------------------------

    @Test
    void teleportAwayAndTeleportToSelfBothResolve() throws IOException {
        // The two shipped uses, and the only place in lib/gamedata where TELEPORT/TELEPORT_TO
        // are given a subtype at all.
        ParseResult<MonsterSpellType> away =
                load("tele-away.txt", entry("TELE_AWAY", "TELEPORT",
                        "effect:TELEPORT:AWAY\ndice:100\n"));
        assertEquals(1, away.items().size());

        ParseResult<MonsterSpellType> self =
                load("tele-self.txt", entry("TELE_SELF_TO", "TELEPORT",
                        "effect:TELEPORT_TO:SELF\n"));
        assertEquals(1, self.items().size());
    }

    @Test
    void teleportSubtypesAreNotInterchangeable() throws IOException {
        // [C] effect_subtype tests one string per effect and falls through to its -1 error return
        // for anything else, so SELF on TELEPORT and AWAY on TELEPORT_TO are both invalid. An
        // enum-based lookup accepted either on either, which is why this is worth pinning.
        // Each -1 from effect_subtype is an error from grab_effect_data, and C quits on it, so the
        // load stops with an exception naming the effect's own line.
        String selfFile = entry("TELE_AWAY", "TELEPORT", "effect:TELEPORT:SELF\n");
        DataFileParseException selfOnTeleport = assertThrows(DataFileParseException.class,
                () -> load("tele-cross-1.txt", selfFile), "SELF is not valid on TELEPORT");
        assertTrue(selfOnTeleport.getMessage().contains("Effect starting at line: "
                + lineOf(selfFile, "effect:TELEPORT:SELF")), selfOnTeleport::getMessage);
        assertTrue(selfOnTeleport.getMessage().contains("illegal teleport value: SELF"),
                selfOnTeleport::getMessage);

        String awayFile = entry("TELE_SELF_TO", "TELEPORT", "effect:TELEPORT_TO:AWAY\n");
        DataFileParseException awayOnTeleportTo = assertThrows(DataFileParseException.class,
                () -> load("tele-cross-2.txt", awayFile), "AWAY is not valid on TELEPORT_TO");
        assertTrue(awayOnTeleportTo.getMessage().contains("Effect starting at line: "
                + lineOf(awayFile, "effect:TELEPORT_TO:AWAY")), awayOnTeleportTo::getMessage);
        assertTrue(awayOnTeleportTo.getMessage().contains("illegal teleport to value: AWAY"),
                awayOnTeleportTo::getMessage);
    }

    @Test
    void teleportWithNoSubtypeIsAccepted() throws IOException {
        // A missing subtype is not an error: [C] leaves effect->subtype at 0, i.e. the flag off.
        // The port has to route this through the subtype switch anyway so that the false-valued
        // wrapper is built rather than a bare EST_NONE.
        ParseResult<MonsterSpellType> result =
                load("tele-bare.txt", entry("BLINK", "TELEPORT",
                        "effect:TELEPORT\ndice:10\n"));

        assertEquals(1, result.items().size());
    }

    @Test
    void unknownTeleportSubtypeStopsTheLoad() {
        // effect_subtype returns -1 for SIDEWAYS, grab_effect_data reports it, and C quits
        String file = entry("TELE_AWAY", "TELEPORT", "effect:TELEPORT:SIDEWAYS\n");
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("tele-bad.txt", file));

        assertTrue(e.getMessage().contains("Effect starting at line: "
                + lineOf(file, "effect:TELEPORT:SIDEWAYS")), e::getMessage);
        assertTrue(e.getMessage().contains("illegal teleport value: SIDEWAYS"), e::getMessage);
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

    // ---- Structure: levels and repeated free text ------------------------

    @Test
    void loreBeforeAnyPowerCutoffFormsTheImplicitLevelZero() throws IOException {
        // No power-cutoff: line at all - the record still has to produce one level, because [C]
        // allocates it at name: time. If the grammar required a power-cutoff to open a level
        // block, this record would fail to parse.
        ParseResult<MonsterSpellType> result =
                load("level-zero.txt", entry("BLINK", "TELEPORT", null));

        assertEquals(1, result.items().size());
    }

    @Test
    void aPowerCutoffOpensAFurtherLevelWithoutDisturbingLevelZero() throws IOException {
        String body = entry("BLINK", "TELEPORT", null)
                + "power-cutoff:40\n"
                + "lore:do something impressive\n"
                + "lore-color-base:Light Red\n"
                + "message-vis:{name} does something impressive.\n";
        ParseResult<MonsterSpellType> result = load("two-levels.txt", body);

        assertEquals(1, result.items().size());
    }

    @Test
    void repeatedLoreAndMessageLinesDoNotBreakTheRecord() throws IOException {
        // [C] string_appends each successive line rather than overwriting. This proves only that
        // the grammar accepts the repetition; the concatenation itself is asserted by
        // repeatedLoreAndMessageLinesAreConcatenatedWithoutASeparator.
        String body = "name:BLINK\nmsgt:TELEPORT\nhit:100\n"
                + "lore:do something\nlore: and then something else\n"
                + "lore-color-base:Orange\n"
                + "message-vis:{name} acts.\nmessage-vis: Twice.\n"
                + "message-invis:Something happens.\n";
        ParseResult<MonsterSpellType> result = load("repeated.txt", body);

        assertEquals(1, result.items().size());
    }

    @Test
    void multipleSpellsInOneFileAreAllKept() throws IOException {
        String body = entry("BLINK", "TELEPORT", null)
                + entry("TPORT", "TELEPORT", null)
                + entry("DARKNESS", null, null);
        ParseResult<MonsterSpellType> result = load("three.txt", body);

        assertEquals(3, result.items().size());
    }

    // ---- Reflection helpers -----------------------------------------------

    /**
     * Read a private field of a domain object, which has no getters.
     */
    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> levelsOf(MonsterSpellType spell) throws Exception {
        return (List<Object>) field(spell, "levels");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> effectsOf(MonsterSpellType spell) throws Exception {
        return (List<Object>) field(spell, "effects");
    }

    private static List<Integer> powersOf(MonsterSpellType spell) throws Exception {
        List<Integer> powers = new ArrayList<>();
        for (Object level : levelsOf(spell)) {
            powers.add((Integer) field(level, "power"));
        }
        return powers;
    }

    // ---- The reader's contract: values, order and the two error channels --

    @Test
    void realFileComesBackInCsOrderLastRecordFirst() throws IOException {
        // C's parse_mon_spell_name pushes each record on the head of a chain (s->next = h), so
        // monster_spells runs last record first. Nothing observable depends on it for the shipped
        // data, because monster_spell_by_index() looks a spell up by index and every name appears
        // once. The Java list is built with addFirst to match, which is what this pins.
        ParseResult<MonsterSpellType> result = new MonsterSpellReader().parseWithResults(REAL_FILE);

        assertEquals(UPSTREAM.length, result.items().size());
        for (int i = 0; i < UPSTREAM.length; i++) {
            Object index = null;
            try {
                index = field(result.items().get(i), "index");
            } catch (Exception e) {
                fail(e);
            }
            assertEquals("RSF_" + UPSTREAM[UPSTREAM.length - 1 - i][0], index.toString(), "position " + i);
        }
    }

    @Test
    void everyRecordOfTheRealFileAgreesWithTheUpstreamFile() throws Exception {
        ParseResult<MonsterSpellType> result = new MonsterSpellReader().parseWithResults(REAL_FILE);
        assertEquals(UPSTREAM.length, result.items().size());

        for (int i = 0; i < UPSTREAM.length; i++) {
            String[] row = UPSTREAM[i];
            // The list runs last record first, as C's chain does.
            MonsterSpellType spell = result.items().get(UPSTREAM.length - 1 - i);

            // A record with no msgt: keeps C's zeroed msgt, which is MSG_GENERIC (index 0 of
            // list-message.h).
            String expectedMsgT = "MSG_" + (row[1].isEmpty() ? "GENERIC" : row[1]);
            assertEquals(expectedMsgT, field(spell, "msgT").toString(), row[0] + " msgT");
            assertEquals(Integer.parseInt(row[2]), field(spell, "hit"), row[0] + " hit");
            assertEquals(Integer.parseInt(row[3]), effectsOf(spell).size(), row[0] + " effects");

            List<Integer> expectedPowers = new ArrayList<>();
            for (String p : row[4].split(",")) {
                expectedPowers.add(Integer.parseInt(p));
            }
            assertEquals(expectedPowers, powersOf(spell), row[0] + " level powers");
        }
    }

    /**
     * The {@code Reader} contract: {@code parse} is {@code parseWithResults().items()}, so a clean
     * file gives the same spells through either, last record first as in C.
     *
     * <p>Function parseReturnsTheSameSpellsAsParseWithResults coded before 261228, renamed and made
     * to compare the spells in order on 261228.
     */
    @Test
    void parseReturnsTheSameSpellsAsParseWithResults() throws Exception {
        String body = entry("BLINK", "TELEPORT", null) + entry("TPORT", null, null);
        Path file = tempDir.resolve("parse-only.txt");
        Files.writeString(file, body);

        List<Object> viaParse = new ArrayList<>();
        for (MonsterSpellType spell : new MonsterSpellReader().parse(file.toString())) {
            viaParse.add(field(spell, "index").toString());
        }
        List<Object> viaResults = new ArrayList<>();
        for (MonsterSpellType spell : new MonsterSpellReader().parseWithResults(file.toString()).items()) {
            viaResults.add(field(spell, "index").toString());
        }

        assertEquals(List.of("RSF_TPORT", "RSF_BLINK"), viaParse);
        assertEquals(viaResults, viaParse);
    }

    @Test
    void missingFileIsAnIoExceptionWhereCQuits() {
        // C's run_parse_mon_spell calls parse_file_quit_not_found, which quit()s. Here the caller
        // gets the exception and decides.
        assertThrows(IOException.class, () -> new MonsterSpellReader()
                .parseWithResults(tempDir.resolve("no-such-file.txt").toString()));
    }

    @Test
    void syntaxErrorIsAHardErrorThatLoadsNothing() throws IOException {
        // A line that is no directive at all is a grammar error, and it ends the load.
        assertThrows(ParseCancellationException.class, () -> load("garbage.txt", "not a directive\n"));

    }

    @Test
    void aDirectiveBeforeAnyNameIsAHardError() throws IOException {
        // C: every parse_mon_spell_* handler returns PARSE_ERROR_MISSING_RECORD_HEADER when no
        // name: has been seen. Java agrees, by way of the file rule starting a record at name:.
        assertThrows(ParseCancellationException.class, () -> load("no-name.txt",
                "hit:100\n" + entry("BLINK", "TELEPORT", null)));

    }

    @Test
    void aNonNumericHitIsAHardError() throws IOException {
        // C: parser_getuint fails on text with PARSE_ERROR_NOT_NUMBER and the load stops.
        assertThrows(ParseCancellationException.class, () -> load("hit-text.txt", "name:BLINK\nmsgt:TELEPORT\nhit:lots\nlore:x\n"));

    }

    @Test
    void anUnknownSpellNameInTheMiddleStopsTheWholeLoad() {
        // C stops the whole load at the first bad record (PARSE_ERROR_INVALID_SPELL_NAME), and
        // so does the assembler: the neighbours do not load.
        String file = entry("BLINK", "TELEPORT", null)
                + entry("NOT_A_SPELL", null, null)
                + entry("TPORT", "TELEPORT", null);
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("one-bad.txt", file));

        assertTrue(e.getMessage().contains("starting at line: " + lineOf(file, "name:NOT_A_SPELL")),
                e::getMessage);
    }

    @Test
    void duplicateSpellNamesAreBothKeptLastRecordFirst() throws Exception {
        // C holds both, and its chain runs last-first, so monster_spell_by_index() finds the later
        // of the two. The Java list runs last-first too, so a first-match search agrees.
        String first = "name:BLINK\nmsgt:TELEPORT\nhit:10\nlore:first\n";
        String second = "name:BLINK\nmsgt:TELEPORT\nhit:20\nlore:second\n";
        ParseResult<MonsterSpellType> result = load("dupes.txt", first + second);

        assertEquals(2, result.items().size());
        assertEquals(20, field(result.items().get(0), "hit"));
        assertEquals(10, field(result.items().get(1), "hit"));
    }

    @Test
    void repeatedLoreAndMessageLinesAreConcatenatedWithoutASeparator() throws Exception {
        // C: string_append() copies the new text straight onto the end, so a leading space has to
        // be in the data file. The text after the colon is kept exactly, leading space included.
        String body = "name:BLINK\nmsgt:TELEPORT\nhit:100\n"
                + "lore:do something\nlore: and then something else\n"
                + "message-vis:{name} acts.\nmessage-vis: Twice.\n";
        ParseResult<MonsterSpellType> result = load("append.txt", body);

        Object level = levelsOf(result.items().get(0)).get(0);
        assertEquals("do something and then something else", field(level, "loreDesc"));
        assertEquals("{name} acts. Twice.", field(level, "message"));
    }

    @Test
    void directivesMayComeInAnyOrderAfterTheName() throws Exception {
        // C: every directive after name: just fills the last record, in any order. The lore and
        // message lines are kept together here; apart, they split the level (see below).
        String body = "name:BLINK\nlore:text\nmessage-vis:seen\nhit:60\nmsgt:TELEPORT\n"
                + "effect:TELEPORT:AWAY\ndice:100\n";
        ParseResult<MonsterSpellType> result = load("any-order.txt", body);

        MonsterSpellType spell = result.items().get(0);
        assertEquals(60, field(spell, "hit"));
        assertEquals("MSG_TELEPORT", field(spell, "msgT").toString());
        assertEquals(1, effectsOf(spell).size());
        assertEquals("seen", field(levelsOf(spell).get(0), "message"));
    }

    // ---- Where the grammar differs from C (docs/grammar_issues.md) --------

    @Test
    void aRecordWithOnlyANameLoadsAsInC() throws IOException {
        // C: parse_mon_spell_name needs nothing after it, and the grammar now takes it.
        assertEquals(1, load("name-only.txt", "name:BLINK\n").items().size());
    }

    @Test
    void loreAfterAnEffectIsAppendedToTheFirstLevelAsInC() throws Exception {
        // C: every lore:/message-*: line goes onto the last level in the chain, whatever came
        // between. The grammar closes its level block at the effect, so the later lore arrives as a
        // second, power-less record, which the level assembler merges into the level before it.
        String body = "name:BLINK\nmsgt:TELEPORT\nhit:100\nlore:one\n"
                + "effect:TELEPORT:AWAY\ndice:100\nlore: two\n";
        ParseResult<MonsterSpellType> result = load("lore-split.txt", body);

        List<Object> levels = levelsOf(result.items().get(0));
        assertEquals(1, levels.size());
        assertEquals("one two", field(levels.get(0), "loreDesc"));
    }

    @Test
    void aHitOrMsgtLineBetweenTwoLoreLinesAlsoLeavesOneLevelAsInC() throws Exception {
        // The same split as above, caused by a plain directive instead of an effect: any
        // non-text directive closes the grammar's level block.
        String body = "name:BLINK\nlore:one\nhit:100\nlore: two\n";
        ParseResult<MonsterSpellType> result = load("lore-split-hit.txt", body);

        List<Object> levels = levelsOf(result.items().get(0));
        assertEquals(1, levels.size());
        assertEquals("one two", field(levels.get(0), "loreDesc"));
    }

    @Test
    void loreAfterAnEffectInsideAPowerCutoffLevelJoinsThatLevelAsInC() throws Exception {
        // C: the lore: after the effect still goes onto the last level, which is the 40 one.
        String body = "name:BLINK\nmsgt:TELEPORT\nhit:100\nlore:zero\npower-cutoff:40\nlore:forty\n"
                + "effect:TELEPORT:AWAY\ndice:100\nlore: more\n";
        ParseResult<MonsterSpellType> result = load("lore-split-40.txt", body);

        List<Object> levels = levelsOf(result.items().get(0));
        assertEquals(List.of(0, 40), powersOf(result.items().get(0)));
        assertEquals("zero", field(levels.get(0), "loreDesc"));
        assertEquals("forty more", field(levels.get(1), "loreDesc"));
    }

    @Test
    void twoPowerCutoffsInARowGiveAnEmptyLevelAsInC() throws Exception {
        // C: parse_mon_spell_power_cutoff() appends a level whatever follows, so the 10 level is
        // there with no text, and the chain is [0, 10, 20].
        String body = entry("BLINK", "TELEPORT", null)
                + "power-cutoff:10\npower-cutoff:20\nlore:x\n";
        ParseResult<MonsterSpellType> result = load("empty-level.txt", body);

        assertEquals(List.of(0, 10, 20), powersOf(result.items().get(0)));
        assertNull(field(levelsOf(result.items().get(0)).get(1), "loreDesc"));
        assertEquals("x", field(levelsOf(result.items().get(0)).get(2), "loreDesc"));
    }

    @Test
    void effectYxThenDiceOnTheSameEffectBothLoadAsInC() throws Exception {
        // C: effect-yx and dice both attach to the last effect, in either order.
        ParseResult<MonsterSpellType> r = load("yx-dice.txt", entry("BLINK", "TELEPORT", "effect:TELEPORT:AWAY\neffect-yx:1:2\ndice:100\n"));

        List<Object> effects = effectsOf(r.items().get(0));
        assertEquals(1, effects.size());
        assertEquals("1,2,100", EffectProbe.yxBase(effects.getFirst()));
    }

    /**
     * C ({@code parse_mon_spell_dice}) frees the last effect's old dice and installs the new one, so
     * a second {@code dice:} on one effect replaces the first.
     *
     * <p>Function aSecondDiceLineOnOneEffectReplacesTheFirstAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void aSecondDiceLineOnOneEffectReplacesTheFirstAsInC() throws Exception {
        ParseResult<MonsterSpellType> r = load("dice-twice.txt", entry("BLINK", "TELEPORT", "effect:TELEPORT:AWAY\ndice:100\ndice:200\n"));

        List<Object> effects = effectsOf(r.items().get(0));
        assertEquals(1, effects.size());
        assertEquals("0,0,200", EffectProbe.yxBase(effects.getFirst()));
    }

    @Test
    void diceThenEffectYxOnTheSameEffectBothLoadAsInC() throws Exception {
        ParseResult<MonsterSpellType> r = load("dice-yx.txt", entry("BLINK", "TELEPORT", "effect:TELEPORT:AWAY\ndice:100\neffect-yx:1:2\n"));

        List<Object> effects = effectsOf(r.items().get(0));
        assertEquals(1, effects.size());
        assertEquals("1,2,100", EffectProbe.yxBase(effects.getFirst()));
    }

    @Test
    void aDiceLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        // C: parse_mon_spell_dice returns PARSE_ERROR_NONE when the record has no effect yet,
        // "assume that this is human and not parser error".
        ParseResult<MonsterSpellType> r = load("orphan-dice.txt", entry("BLINK", "TELEPORT", "dice:100\n"));

        assertEquals(0, effectsOf(r.items().get(0)).size());
    }

    @Test
    void strayEffectLinesAheadOfTheFirstEffectAreDroppedAsInC() throws Exception {
        // parse_mon_spell_effect_yx and parse_mon_spell_expr have the same no-effect guard.
        ParseResult<MonsterSpellType> r = load("stray-first.txt", entry("BLINK", "TELEPORT",
                "dice:100\neffect-yx:1:2\nexpr:B:PLAYER_LEVEL:+ 0\neffect:TELEPORT:AWAY\n"));

        List<Object> effects = effectsOf(r.items().get(0));
        assertEquals(1, effects.size());
        assertEquals("0,0,", EffectProbe.yxBase(effects.getFirst()));
    }

    @Test
    void aDiceLineSeparatedFromItsEffectByAnotherDirectiveStillReachesThatEffectAsInC() throws Exception {
        // C: parse_mon_spell_dice acts on the last effect of the record wherever the line falls,
        // so a hit: between the effect: and the dice: makes no difference.
        ParseResult<MonsterSpellType> r = load("dice-separated.txt", entry("BLINK", "TELEPORT",
                "effect:TELEPORT:AWAY\nhit:50\ndice:100\n"));

        List<Object> effects = effectsOf(r.items().get(0));
        assertEquals(1, effects.size());
        assertEquals("0,0,100", EffectProbe.yxBase(effects.getFirst()));
    }

    @Test
    void anEffectYxLineSeparatedFromItsEffectByAnotherDirectiveStillReachesThatEffectAsInC() throws Exception {
        // C: parse_mon_spell_effect_yx also takes the last effect of the record, wherever it falls.
        ParseResult<MonsterSpellType> r = load("yx-separated.txt", entry("BLINK", "TELEPORT",
                "effect:TELEPORT:AWAY\nhit:50\neffect-yx:3:4\n"));

        List<Object> effects = effectsOf(r.items().get(0));
        assertEquals(1, effects.size());
        assertEquals("3,4,", EffectProbe.yxBase(effects.getFirst()));
    }

    @Test
    void anExprLineOnAnEffectWithNoDiceIsIgnoredAsInC() throws Exception {
        // C: parse_mon_spell_expr returns PARSE_ERROR_NONE when the last effect has no dice,
        // "assume that this is human and not parser error".
        ParseResult<MonsterSpellType> r = load("expr-no-dice.txt", entry("BLINK", "TELEPORT",
                "effect:TELEPORT:AWAY\nexpr:B:PLAYER_LEVEL:+ 0\n"));

        List<Object> effects = effectsOf(r.items().get(0));
        assertEquals(1, effects.size());
        assertEquals("0,0,", EffectProbe.yxBase(effects.getFirst()));
    }

    /**
     * C's {@code mon_spell_parser} registers no {@code effect-msg:} line, so it is
     * {@code PARSE_ERROR_UNDEFINED_DIRECTIVE}. The shared effect block no longer takes it, so the
     * load stops here too.
     *
     * <p>Function anEffectMsgIsARefusedLineAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void anEffectMsgIsARefusedLineAsInC() {
        assertThrows(ParseCancellationException.class, () -> load("effect-msg.txt",
                entry("BLINK", "TELEPORT", "effect:TELEPORT:AWAY\ndice:100\neffect-msg:Hello\n")));
    }

    @Test
    void aNegativeHitStopsTheLoadAsCDoes() {
        // C: hit is "uint", and parser.c rejects a token starting with '-' (PARSE_ERROR_NOT_NUMBER),
        // whatever the value, so -0 goes too.
        for (String hit : new String[]{"-5", "-0"}) {
            String file = "name:BLINK\nmsgt:TELEPORT\nhit:" + hit + "\nlore:x\n";
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> load("neg-hit.txt", file), "hit:" + hit);
            assertTrue(e.getMessage().contains("illegal monster hit value: " + hit), e::getMessage);
        }
    }

    // ---- Numbers: hit: (uint), power-cutoff:, effect-yx: and effect: radius/other (int) ----

    /**
     * Load one spell whose only variable part is the directive text, with the lore line every
     * record needs to be valid. The lore line goes after the directive, so a {@code power-cutoff:}
     * has text under it.
     *
     * <p>Function loadWith coded on 261112, commented in full on 261112.
     *
     * @param directives the line(s) under test, each ending in a newline
     * @return the reader's result for a one-spell file
     */
    private ParseResult<MonsterSpellType> loadWith(String directives) throws IOException {
        return load("number-" + System.nanoTime() + ".txt",
                "name:BLINK\nmsgt:TELEPORT\n" + directives + "lore:x\n");
    }

    /**
     * C reads {@code hit:} as a {@code uint} with {@code strtoul} in base 0 ({@code parser_parse} in
     * {@code parser.c}): an optional {@code +}, a {@code 0x} prefix for hex, a leading 0 for octal,
     * and text after the digits is ignored. {@code 08} is 0 because the 8 is not an octal digit, and
     * {@code 0x} on its own is 0 because the prefix is read as the digit 0.
     *
     * <p>Function aHitReadsAsStrtoulDoes coded on 261112, commented in full on 261112.
     */
    @Test
    void aHitReadsAsStrtoulDoes() throws Exception {
        Object[][] cases = {{"5", 5}, {"0", 0}, {"+5", 5}, {"0x10", 16}, {"0xff", 255}, {"010", 8},
                {"08", 0}, {"0x", 0}, {"5abc", 5}};
        for (Object[] c : cases) {
            ParseResult<MonsterSpellType> result = loadWith("hit:" + c[0] + "\n");
            assertEquals(c[1], field(result.items().get(0), "hit"), "hit:" + c[0]);
        }
    }

    /**
     * C refuses a {@code uint} in which {@code strtoul} finds no digit ({@code ff} without the
     * {@code 0x}, a lone sign, nothing at all). {@code ff} reaches the assembler and is refused
     * there; the other two have no {@code HIT_UINT} to lex.
     *
     * <p>Function aHitWithNoDigitIsRefusedAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void aHitWithNoDigitIsRefusedAsInC() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> loadWith("hit:ff\n"), "hit:ff");
        assertTrue(e.getMessage().contains("invalid hit value: ff"), e::getMessage);

        for (String hit : new String[]{"+", ""}) {
            assertThrows(ParseCancellationException.class, () -> loadWith("hit:" + hit + "\n"),
                    "hit:" + hit);
        }
    }

    /**
     * A blank or tab between the number and the end of the line is part of the {@code HIT_UINT}
     * tail and reads as in C. Shipped files write such blanks elsewhere, so this is the boundary of
     * the accepted tail deviation, not part of it.
     *
     * <p>Function aTrailingBlankAfterAHitLoadsAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void aTrailingBlankAfterAHitLoadsAsInC() throws Exception {
        for (String hit : new String[]{"100  ", "100\t"}) {
            ParseResult<MonsterSpellType> result = loadWith("hit:" + hit + "\n");
            assertEquals(100, field(result.items().get(0), "hit"), "hit:" + hit);
        }
    }

    /**
     * Accepted deviation (docs/Accepted_Deviations.md, "Numbers in every data file"): C's
     * {@code strtoul} skips a blank before the number, and {@code hit:} being the last field C
     * drops anything after a {@code :}. The lexer refuses both.
     *
     * <p>Function aBlankBeforeAHitOrAColonFieldAfterItIsRefusedWhereCAcceptsIt coded on 261112,
     * commented in full on 261112.
     */
    @Test
    void aBlankBeforeAHitOrAColonFieldAfterItIsRefusedWhereCAcceptsIt() {
        for (String hit : new String[]{"  5", "5:6"}) {
            assertThrows(ParseCancellationException.class, () -> loadWith("hit:" + hit + "\n"),
                    "hit:" + hit);
        }
    }

    /**
     * C reads {@code power-cutoff:} as an {@code int} with {@code strtol} in base 0, so it takes a
     * sign of either kind, hex, octal and trailing text, and {@code -0} is 0. The spell has the
     * implicit level 0 first, then the level with the cutoff.
     *
     * <p>Function aPowerCutoffReadsAsStrtolDoes coded on 261112, commented in full on 261112.
     */
    @Test
    void aPowerCutoffReadsAsStrtolDoes() throws Exception {
        Object[][] cases = {{"10", 10}, {"-5", -5}, {"+5", 5}, {"0x10", 16}, {"-0x10", -16},
                {"0xff", 255}, {"010", 8}, {"08", 0}, {"-0", 0}, {"5abc", 5}, {"10  ", 10}};
        for (Object[] c : cases) {
            ParseResult<MonsterSpellType> result = loadWith("power-cutoff:" + c[0] + "\n");
            assertEquals(List.of(0, c[1]), powersOf(result.items().get(0)), "power-cutoff:" + c[0]);
        }
    }

    /**
     * C refuses an {@code int} in which {@code strtol} finds no digit, and a missing value. The
     * second pair is the accepted deviation: a blank before the number, and a {@code :} field
     * after it, which C skips and drops.
     *
     * <p>Function aPowerCutoffWithNoDigitIsRefusedAsInC coded on 261112, commented in full on
     * 261112.
     */
    @Test
    void aPowerCutoffWithNoDigitIsRefusedAsInC() {
        for (String power : new String[]{"ff", "-", "", "  5", "5:6"}) {
            assertThrows(Exception.class, () -> loadWith("power-cutoff:" + power + "\n"),
                    "power-cutoff:" + power);
        }
    }

    /**
     * {@code effect-yx:} is two {@code int} fields; each reads as {@code strtol} base 0 does, and
     * text after the digits, or a trailing blank, is ignored.
     *
     * <p>Function anEffectYxReadsAsStrtolDoes coded on 261112, commented in full on 261112.
     */
    @Test
    void anEffectYxReadsAsStrtolDoes() throws Exception {
        Object[][] cases = {{"1:2", 1, 2}, {"-3:4", -3, 4}, {"+3:4", 3, 4}, {"0x10:010", 16, 8},
                {"3abc:4", 3, 4}, {"3:4abc", 3, 4}, {"3:4  ", 3, 4}};
        for (Object[] c : cases) {
            ParseResult<MonsterSpellType> result = loadWith("effect:BOLT:ARROW\neffect-yx:" + c[0] + "\n");
            Object effect = effectsOf(result.items().get(0)).getFirst();
            assertEquals(c[1], field(effect, "y"), "effect-yx:" + c[0] + " y");
            assertEquals(c[2], field(effect, "x"), "effect-yx:" + c[0] + " x");
        }
    }

    /**
     * C refuses an {@code effect-yx:} with a field that holds no digit or with a field missing. The
     * lexer takes {@code ff} as a number, so the assembler refuses it with a
     * {@link DataFileParseException}, as {@code strtol} finding no digit does. A missing field
     * is a syntax error. The extra {@code :3} of {@code 1:2:3} is the accepted deviation: C drops
     * it, the grammar refuses it.
     *
     * <p>Function anEffectYxWithABadOrMissingFieldIsRefusedAsInC coded on 261112, commented in
     * full on 261112; flipped to the assembler's exception on 261119.
     */
    @Test
    void anEffectYxWithABadOrMissingFieldIsRefusedAsInC() {
        for (String yx : new String[]{"ff:1", "1:ff"}) {
            assertThrows(DataFileParseException.class,
                    () -> loadWith("effect:BOLT:ARROW\neffect-yx:" + yx + "\n"), "effect-yx:" + yx);
        }
        for (String yx : new String[]{"1:", "1", "1:2:3"}) {
            assertThrows(ParseCancellationException.class,
                    () -> loadWith("effect:BOLT:ARROW\neffect-yx:" + yx + "\n"), "effect-yx:" + yx);
        }
    }

    /**
     * The optional radius and other fields of {@code effect:} are {@code int} fields cut at the
     * {@code :}, so each reads as {@code strtol} base 0 does, with text after the digits ignored.
     *
     * <p>Function anEffectRadiusAndOtherReadAsStrtolDoes coded on 261112, commented in full on
     * 261112.
     */
    @Test
    void anEffectRadiusAndOtherReadAsStrtolDoes() throws Exception {
        Object[][] cases = {{"5:3", 5, 3}, {"-1:+2", -1, 2}, {"0x10:010", 16, 8}, {"5abc:3", 5, 3},
                {"5:3abc", 5, 3}, {"5:3  ", 5, 3}, {"5", 5, 0}};
        for (Object[] c : cases) {
            ParseResult<MonsterSpellType> result = loadWith("effect:BOLT:ARROW:" + c[0] + "\n");
            Object effect = effectsOf(result.items().get(0)).getFirst();
            assertEquals(c[1], field(effect, "radius"), "effect:BOLT:ARROW:" + c[0] + " radius");
            assertEquals(c[2], field(effect, "otherParameter"), "effect:BOLT:ARROW:" + c[0] + " other");
        }
    }

    /**
     * C refuses a radius that holds no digit. The lexer takes {@code ff} as a number, so the
     * assembler refuses it with a {@link DataFileParseException}. The extra {@code :9} of
     * {@code 5:3:9} is the accepted deviation: C drops it, the grammar refuses it.
     *
     * <p>Function anEffectRadiusWithNoDigitOrAnExtraFieldIsRefused coded on 261112, commented in
     * full on 261112; flipped to the assembler's exception on 261119.
     */
    @Test
    void anEffectRadiusWithNoDigitOrAnExtraFieldIsRefused() {
        assertThrows(DataFileParseException.class,
                () -> loadWith("effect:BOLT:ARROW:ff:3\n"), "effect:BOLT:ARROW:ff:3");
        assertThrows(ParseCancellationException.class,
                () -> loadWith("effect:BOLT:ARROW:5:3:9\n"), "effect:BOLT:ARROW:5:3:9");
    }

    /**
     * Accepted deviation (docs/Accepted_Deviations.md, "An empty ':' field on an effect line"): C
     * cuts the effect's fields with {@code strtok(sp, ":")}, which skips an empty token, so a
     * doubled {@code :} before the sub-type is no field at all. The grammar expects the sub-type
     * straight after the first {@code :} and refuses the line.
     *
     * <p>Function anEmptyColonFieldOnAnEffectLineIsRefusedWhereCSkipsIt coded on 261112,
     * commented in full on 261112, and on 261228 now that this is the only case refused.
     */
    @Test
    void anEmptyColonFieldOnAnEffectLineIsRefusedWhereCSkipsIt() {
        // A doubled colon between the sub-type and the numbers is the one case the grammar still
        // refuses; C reads ARROW as the sub-type and 5 as the radius.
        assertThrows(ParseCancellationException.class, () -> loadWith("effect:BOLT::ARROW:5\n"),
                "effect:BOLT::ARROW:5");
    }

    /**
     * C skips an empty {@code :} field, so a trailing or doubled {@code :} just leaves an optional
     * field absent. The grammar now does the same for these five, and the values land as C puts
     * them. {@code effect:BOLT::ARROW:5} is still refused, pinned by
     * {@link #anEmptyColonFieldOnAnEffectLineIsRefusedWhereCSkipsIt}.
     *
     * <p>Function anEmptyColonFieldOnAnEffectLineLoadsAsInC coded on 261119.
     */
    @Test
    void anEmptyColonFieldOnAnEffectLineLoadsAsInC() throws Exception {
        Object[][] cases = {{"BOLT:ARROW:5:", 5, 0}, {"BOLT:ARROW:", 0, 0}, {"BOLT:", 0, 0},
                {"BOLT:ARROW:5::3", 5, 3}, {"BOLT:ARROW::3", 3, 0}};
        for (Object[] c : cases) {
            ParseResult<MonsterSpellType> result = loadWith("effect:" + c[0] + "\n");
            List<Object> effects = effectsOf(result.items().get(0));
            assertEquals(1, effects.size(), "effect:" + c[0] + " effects");
            assertEquals(c[1], field(effects.getFirst(), "radius"), "effect:" + c[0] + " radius");
            assertEquals(c[2], field(effects.getFirst(), "otherParameter"), "effect:" + c[0] + " other");
        }
    }

    // ---- Where the assembler differs from C (docs/Assembler_Issues.md) ----

    @Test
    void anAbsentHitLoadsWithZeroAsCDoes() throws Exception {
        // C: mem_zalloc leaves hit at 0 when there is no hit: line.
        String body = "name:BLINK\nmsgt:TELEPORT\nlore:x\n";
        ParseResult<MonsterSpellType> result = load("no-hit.txt", body);

        assertEquals(1, result.items().size());
        assertEquals(0, field(result.items().get(0), "hit"));
    }

    @Test
    void anUnknownLoreColourReadsWhiteAsInC() throws Exception {
        // C: color_text_to_attr() and color_char_to_attr() fall back to white, so no colour is ever
        // invalid and the spell loads with its level.
        String body = "name:BLINK\nmsgt:TELEPORT\nhit:100\nlore:x\nlore-color-base:Nonsense\n";
        ParseResult<MonsterSpellType> result = load("bad-colour.txt", body);

        assertEquals(1, result.items().size());
        List<Object> levels = levelsOf(result.items().get(0));
        assertEquals(1, levels.size());
        assertEquals(ColourEnum.COLOUR_WHITE, field(levels.get(0), "loreAttr"));
        assertEquals(ColourEnum.COLOUR_DARK, field(levels.get(0), "loreAttrResist"));
    }

    @Test
    void msgtNotInCapitalsStopsTheLoadHereWhereCAcceptsIt() {
        // C: message_lookup_by_name() uses my_stricmp, so teleport loads there. Names are strict here
        // (docs/Accepted_Deviations.md, "Enum lookups").
        String file = "name:BLINK\nmsgt:teleport\nhit:100\nlore:x\n";
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("msgt-lower.txt", file));

        assertTrue(e.getMessage().contains("illegal message type value: teleport"), e::getMessage);
    }

    @Test
    void msgtMayBeANameOrANumberAsInC() throws Exception {
        // C: message_lookup_by_name() accepts a number below MSG_MAX. In list-message.h GENERIC is 0,
        // BIRTH 1, HIT 2, MISS 3, FLEE 4, DROP 5 and KILL 6.
        String[][] cases = {{"TELEPORT", "MSG_TELEPORT"}, {"6", "MSG_KILL"}, {"0", "MSG_GENERIC"}};
        for (String[] c : cases) {
            ParseResult<MonsterSpellType> result = load("msgt-" + c[0] + ".txt",
                    "name:BLINK\nmsgt:" + c[0] + "\nhit:100\nlore:x\n");
            assertEquals(c[1], field(result.items().get(0), "msgT").toString(), "msgt:" + c[0]);
        }
    }

    @Test
    void msgtNoneStopsTheLoadAsCHasNoSuchMessage() {
        // MSG_NONE is a Java-only constant (an accepted divergence); list-message.h has no NONE,
        // so message_lookup_by_name() returns -1 and C stops the load.
        String file = "name:BLINK\nmsgt:NONE\nhit:100\nlore:x\n";
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("msgt-none.txt", file));

        assertTrue(e.getMessage().contains("illegal message type value: NONE"), e::getMessage);
    }

    @Test
    void aLeadingPowerCutoffKeepsTheImplicitLevelZeroAsInC() throws Exception {
        // C: the level made at name: time (power 0, no text) is always first, so a record that
        // opens with power-cutoff:20 has levels [0, 20]. No shipped record starts this way.
        String body = "name:BLINK\nmsgt:TELEPORT\nhit:100\npower-cutoff:20\nlore:x\n";
        ParseResult<MonsterSpellType> result = load("lead-cutoff.txt", body);

        assertEquals(List.of(0, 20), powersOf(result.items().get(0)));
        assertNull(field(levelsOf(result.items().get(0)).get(0), "loreDesc"));
    }

    @Test
    void aRecordWithNoTextHasTheOneEmptyLevelAsInC() throws Exception {
        // C: spell->level is allocated at name: time, and mon-spell.c dereferences it without a
        // check. Every shipped record has lore, so this cannot happen with the real file.
        String body = "name:BLINK\nmsgt:TELEPORT\nhit:100\neffect:TELEPORT:AWAY\ndice:100\n";
        ParseResult<MonsterSpellType> result = load("no-text.txt", body);

        List<Object> levels = levelsOf(result.items().get(0));
        assertEquals(1, levels.size());
        assertEquals(0, field(levels.get(0), "power"));
        assertNull(field(levels.get(0), "loreDesc"));
    }

    /*
     * Still blocked on domain accessors - or on the colour model:
     *
     *   1. Colour resolution through the real file - assert loreAttr is the Orange colour for a
     *      shipped record. MonsterSpellLevelAssemblerTest covers the colour rules directly, and a
     *      level with no lore-color-* line holds COLOUR_DARK as C's zeroed lore_attr does.
     *   2. teleportAwayAndTeleportToSelfBothResolve - reach the effect's EffectSubTypeWrapper and
     *      assert getTeleportMonsterMayCast() / getTeleportToMonsterMayCast() are true, and that
     *      the discriminator is EST_TELEPORT / EST_TELEPORT_TO respectively. This is the one that
     *      would have caught the teleportTo(...) copy-paste slip.
     *   3. teleportWithNoSubtypeIsAccepted - assert the flag is false rather than the wrapper
     *      being EST_NONE.
     */
}
