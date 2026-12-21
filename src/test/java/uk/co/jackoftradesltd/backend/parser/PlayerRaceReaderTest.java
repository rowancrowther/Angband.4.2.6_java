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
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.game.globals.registry.PlayerRegistry;
import uk.co.jackoftradesltd.middle.objects.ElementInfo;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.player.PlayerBody;
import uk.co.jackoftradesltd.middle.player.PlayerHistoryChart;
import uk.co.jackoftradesltd.middle.player.PlayerRace;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerSkill;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link PlayerRaceReader}: file text -> {@code PlayerRaceLexer}/
 * {@code PlayerRaceGrammar} -> {@link uk.co.jackoftradesltd.backend.parser.playerrace.PlayerRaceParseRecord}
 * -> {@link uk.co.jackoftradesltd.backend.parser.playerrace.PlayerRaceAssembler} -> {@link PlayerRace}.
 *
 * <p>Unlike a self-contained reader, the race assembler resolves two cross-file references at load
 * time — the equipment {@link PlayerBody} (always index 0) and the background
 * {@link PlayerHistoryChart} — through {@link PlayerRegistry}. {@link #seed()} therefore loads the
 * real {@code body.txt} and {@code history.txt} through their own readers and injects them into the
 * private static registries by reflection, restoring them afterwards so no global state leaks to
 * other suites.
 *
 * <p>{@link PlayerRace} exposes only {@code getName()}, so the remaining assertions read its private
 * fields reflectively via {@link #field}. Several tests deliberately pin the fixes this round put in:
 * the {@code PF_}/{@code ELEM_} family prefixes, and {@code lookupPlayerBody(0)} returning the real
 * humanoid body rather than {@code null}.
 *
 * <p>Every error the assembler raises is a {@link DataFileParseException}, which ends the load as a
 * parser error does in C; the grammar's own errors are thrown as a {@link ParseCancellationException},
 * so a file that fails gives no {@link ParseResult}. The expected values for the assembler tests are worked from {@code init.c}, the {@code parse_p_race_*}
 * handlers and {@code finish_parse_p_race}, and {@code datafile.c}, not from the Java.
 *
 * <p>Class PlayerRaceReaderTest coded before 260915, updated on 261029 for the fatal assembler, commented in
 * full on 261029, updated on 261120 for C's flag and value list separators (Stage 7d), and on 261212 for the
 * unloaded-registry pin and the end of the soft-error wording.
 *
 * @author Rowan Crowther
 */
class PlayerRaceReaderTest {

    private static final String REAL_FILE = "lib/gamedata/p_race.txt";
    private static final String BODY_FILE = "lib/gamedata/body.txt";
    private static final String HISTORY_FILE = "lib/gamedata/history.txt";

    private static Object savedBodies, savedHistories;

    /**
     * Seeds the two registries the race assembler resolves against — bodies and history charts — so
     * that every record's {@code lookupPlayerBody(0)} and {@code history:} line can resolve.
     */
    @BeforeAll
    static void seed() throws Exception {
        savedBodies = setStatic("playerBodies", new BodyReader().parse(BODY_FILE));
        savedHistories = setStatic("playerHistoryCharts", new HistoryReader().parse(HISTORY_FILE));
    }

    /**
     * Restores the registries mutated by {@link #seed()} so the shared static state on
     * the registries do not leak into other test suites.
     */
    @AfterAll
    static void restore() throws Exception {
        setStatic("playerBodies", savedBodies);
        setStatic("playerHistoryCharts", savedHistories);
    }

    // ---- fixture + reflection helpers ------------------------------------

    @TempDir
    Path tempDir;

    private ParseResult<PlayerRace> load(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return new PlayerRaceReader().parseWithResults(file.toString());
    }

    /**
     * Loads {@code content} and expects the assembler to end the load, returning the exception so that
     * a test can check the message names the offending value.
     */
    private DataFileParseException rejects(String fileName, String content) {
        return assertThrows(DataFileParseException.class, () -> load(fileName, content));
    }


    /**
     * A single race record: a name line followed by whatever body lines the test supplies.
     */
    private static String race(String name, String body) {
        return "name:" + name + "\n" + body;
    }

    private static PlayerRace byName(List<PlayerRace> races, String name) {
        return races.stream().filter(r -> r.getName().equals(name)).findFirst().orElse(null);
    }

    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    /**
     * Reads a private field off a {@link PlayerRace} (which exposes only {@code getName()}).
     */
    @SuppressWarnings("unchecked")
    private static <T> T field(PlayerRace r, String name) throws Exception {
        Field f = PlayerRace.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(r);
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAllElevenRacesWithNoErrors() throws IOException {
        ParseResult<PlayerRace> result = new PlayerRaceReader().parseWithResults(REAL_FILE);

        assertEquals(11, result.items().size());
    }

    @Test
    void scalarFieldsAreParsedIncludingNegatives() throws Exception {
        PlayerRace troll = byName(new PlayerRaceReader().parse(REAL_FILE), "Half-Troll");
        assertNotNull(troll);

        assertEquals(12, (int) field(troll, "raceMhp"));   // hitdie
        assertEquals(120, (int) field(troll, "raceExp"));  // exp
        assertEquals(3, (int) field(troll, "infravision"));
        assertEquals(20, (int) field(troll, "baseAge"));
        assertEquals(10, (int) field(troll, "modAge"));
        assertEquals(90, (int) field(troll, "baseHeight"));
        assertEquals(16, (int) field(troll, "modHeight"));
        assertEquals(240, (int) field(troll, "baseWeight"));
        assertEquals(60, (int) field(troll, "modWeight"));
    }

    @Test
    void statsMapKeepsTheStrIntWisDexConOrderingAndNegatives() throws Exception {
        // stats:4:-4:-2:-4:3  ->  STR INT WIS DEX CON  (order matters, negatives allowed)
        PlayerRace troll = byName(new PlayerRaceReader().parse(REAL_FILE), "Half-Troll");
        Map<Stats, Integer> stats = field(troll, "statsAdj");

        assertEquals(4, (int) stats.get(Stats.STAT_STR));
        assertEquals(-4, (int) stats.get(Stats.STAT_INT));
        assertEquals(-2, (int) stats.get(Stats.STAT_WIS));
        assertEquals(-4, (int) stats.get(Stats.STAT_DEX));
        assertEquals(3, (int) stats.get(Stats.STAT_CON));
    }

    @Test
    void skillsResolveIncludingTheRenamedMeleeBowThrowDigKeys() throws Exception {
        PlayerRace troll = byName(new PlayerRaceReader().parse(REAL_FILE), "Half-Troll");
        Map<PlayerSkill, Integer> skills = field(troll, "skillsAdj");

        assertEquals(20, (int) skills.get(PlayerSkill.SKILL_TO_HIT_MELEE));   // skill-melee
        assertEquals(-10, (int) skills.get(PlayerSkill.SKILL_TO_HIT_BOW));    // skill-shoot
        assertEquals(-10, (int) skills.get(PlayerSkill.SKILL_TO_HIT_THROW));  // skill-throw
        assertEquals(-5, (int) skills.get(PlayerSkill.SKILL_DISARM_PHYS));

        PlayerRace dwarf = byName(new PlayerRaceReader().parse(REAL_FILE), "Dwarf");
        Map<PlayerSkill, Integer> dwarfSkills = field(dwarf, "skillsAdj");
        assertEquals(40, (int) dwarfSkills.get(PlayerSkill.SKILL_DIGGING));   // skill-dig
    }

    @Test
    void objectFlagsGetTheOfPrefixAndSplitOnThePipe() throws Exception {
        // obj-flags:SUST_STR | REGEN  -> both flags set, OF_ prefix applied by the assembler
        PlayerRace troll = byName(new PlayerRaceReader().parse(REAL_FILE), "Half-Troll");
        Flag<ObjectFlag> of = field(troll, "oFlags");

        assertTrue(of.has(ObjectFlag.OF_SUST_STR));
        assertTrue(of.has(ObjectFlag.OF_REGEN));
    }

    @Test
    void playerFlagsGetThePfPrefix() throws Exception {
        // Guards this round's fix: player-flags names carry no PF_ in the file.
        List<PlayerRace> races = new PlayerRaceReader().parse(REAL_FILE);

        assertTrue(this.<Flag<PlayerFlag>>reflect(byName(races, "Hobbit"), "pFlags")
                .has(PlayerFlag.PF_KNOW_MUSHROOM));
        assertTrue(this.<Flag<PlayerFlag>>reflect(byName(races, "Gnome"), "pFlags")
                .has(PlayerFlag.PF_KNOW_ZAPPER));
        assertTrue(this.<Flag<PlayerFlag>>reflect(byName(races, "Dwarf"), "pFlags")
                .has(PlayerFlag.PF_SEE_ORE));
    }

    @Test
    void resistValuesGetTheElemPrefixAndStoreTheirLevel() throws Exception {
        // Guards this round's fix: values:RES_LIGHT[1] -> ELEM_LIGHT resist level 1
        List<PlayerRace> races = new PlayerRaceReader().parse(REAL_FILE);

        Map<ElementEnum, ElementInfo> elf = field(byName(races, "Elf"), "resists");
        assertEquals(1, elf.get(ElementEnum.ELEM_LIGHT).getResLevel());

        Map<ElementEnum, ElementInfo> orc = field(byName(races, "Half-Orc"), "resists");
        assertEquals(1, orc.get(ElementEnum.ELEM_DARK).getResLevel());

        Map<ElementEnum, ElementInfo> kobold = field(byName(races, "Kobold"), "resists");
        assertEquals(1, kobold.get(ElementEnum.ELEM_POIS).getResLevel());
    }

    @Test
    void everyRaceGetsTheHumanoidBodyNotNull() throws Exception {
        // Guards the lookupPlayerBody(0) fix: it must return the real body, not null. Identity is
        // deliberately not asserted - the registry hands out a copy per call, so that a race (and
        // in turn a player) cannot write into the loaded template.
        PlayerBody humanoid = PlayerRegistry.lookupPlayerBody(0);
        for (PlayerRace r : new PlayerRaceReader().parse(REAL_FILE)) {
            PlayerBody body = field(r, "body");
            assertNotNull(body, () -> r.getName() + " has a null body");
            assertNotSame(humanoid, body, () -> r.getName() + " shares the registry's body");
            assertEquals(humanoid.getName(), body.getName());
            assertEquals(12, body.getCount());
            for (int index = 0; index < body.getCount(); index++) {
                assertEquals(humanoid.getSlot(index).getName(), body.getSlot(index).getName());
                assertEquals(humanoid.getSlot(index).getType(), body.getSlot(index).getType());
            }
        }
    }

    @Test
    void historyChartResolvesToTheReferencedChart() throws Exception {
        PlayerRace troll = byName(new PlayerRaceReader().parse(REAL_FILE), "Half-Troll");
        PlayerHistoryChart history = field(troll, "history");

        assertNotNull(history);
        assertEquals(21, history.getChartNumber());   // history:21
    }

    // ---- Fatal errors: a C parser error ends the load --------------------

    @Test
    void unknownObjectFlagEndsTheLoad() {
        DataFileParseException e = rejects("bad-oflag.txt", race("Weird", "obj-flags:NOTAFLAG\n"));

        assertTrue(e.getMessage().contains("illegal object flag value: NOTAFLAG"), e::getMessage);
    }

    @Test
    void unknownPlayerFlagEndsTheLoad() {
        DataFileParseException e = rejects("bad-pflag.txt", race("Weird", "player-flags:NOTAFLAG\n"));

        assertTrue(e.getMessage().contains("illegal player flag value: NOTAFLAG"), e::getMessage);
    }

    @Test
    void unknownResistNameEndsTheLoad() {
        DataFileParseException e = rejects("bad-resist.txt",
                race("Weird", "history:1\nvalues:RES_NOSUCH[1]\n"));

        assertTrue(e.getMessage().contains("illegal element name: RES_NOSUCH"), e::getMessage);
    }

    @Test
    void aResistNameWithoutThePrefixResIsRejectedAsCRejectsIt() {
        // grab_index_and_int builds "RES_" + each element name and compares the whole token, so
        // ELEM_FIRE and a bare FIRE match nothing. The assembler must not just drop four characters.
        DataFileParseException prefixed = rejects("elem-prefix.txt",
                race("P", "history:1\nvalues:ELEM_FIRE[1]\n"));
        DataFileParseException bare = rejects("bare-name.txt",
                race("B", "history:1\nvalues:FIRE[1]\n"));
        DataFileParseException short3 = rejects("short-name.txt",
                race("S", "history:1\nvalues:AB[1]\n"));

        assertTrue(prefixed.getMessage().contains("illegal resist value: ELEM_FIRE"), prefixed::getMessage);
        assertTrue(bare.getMessage().contains("illegal resist value: FIRE"), bare::getMessage);
        assertTrue(short3.getMessage().contains("illegal resist value: AB"), short3::getMessage);
    }

    @Test
    void anUnknownHistoryChartLoadsTheRaceWithANullHistory() throws Exception {
        // parse_p_race_history stores whatever findchart returns, and findchart returns NULL for a
        // chart that does not exist, with no error.
        ParseResult<PlayerRace> result = load("bad-history.txt", race("Weird", "history:99999\n"));

        assertEquals(1, result.items().size());
        assertNull(field(result.items().get(0), "history"));
    }

    @Test
    void oneBadRaceEndsTheWholeLoadAsCQuitsOnTheFirstParserError() {
        DataFileParseException e = rejects("mixed.txt", race("Good", "history:1\n")
                        + race("Bad", "obj-flags:NOTAFLAG\n"));

        assertTrue(e.getMessage().contains("line: 3"), e::getMessage);
    }

    // ---- FLAG lexing: digit-bearing flags tokenise as one FLAG -----------

    @Test
    void digitBearingFlagLexesAsASingleTokenThenFailsEnumLookup() {
        // FLAG_MODE allows digits in a flag body, so "NOPE_42" must reach the assembler intact
        // (one token) and be rejected by name — not split or cause a lexer error.
        DataFileParseException e = rejects("digit-flag.txt",
                race("Weird", "obj-flags:NOPE_42\n"));

        assertTrue(e.getMessage().contains("NOPE_42"), e::getMessage);
    }

    // ---- Record count + hard errors --------------------------------------

    @Test
    void aRecordWithNoNameLineIsAHardError() throws IOException {
        // A race record must open with name:; a leading directive has nothing to attach to.
        assertThrows(ParseCancellationException.class, () -> load("no-name.txt", "history:1\n"));

    }

    // ---- The upstream table -----------------------------------------------

    /** The eleven races of the upstream {@code p_race.txt}, in file order. */
    private static final String[] UPSTREAM_NAMES = {"Human", "Half-Elf", "Elf", "Hobbit", "Gnome", "Dwarf",
            "Half-Orc", "Half-Troll", "Dunadan", "High-Elf", "Kobold"};

    /**
     * Each race's numbers as the upstream file gives them: the five stats in the file's
     * {@code str:int:wis:dex:con} order, the ten skills in the order disarm-phys, disarm-magic,
     * device, save, stealth, search, melee, shoot, throw, dig, then hitdie, exp, infravision,
     * history, and the base and modifier of age, height and weight.
     */
    private static final int[][] UPSTREAM_NUMBERS = {
            {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 10, 100, 0, 1, 14, 6, 69, 10, 165, 35},
            {0, 1, -1, 1, -1, 2, 2, 3, 3, 1, 3, -1, 5, 5, 0, 10, 120, 2, 4, 24, 16, 71, 8, 115, 25},
            {-1, 2, -1, 1, -1, 5, 5, 6, 6, 2, 6, -5, 15, 15, 0, 9, 120, 3, 5, 75, 75, 73, 7, 90, 10},
            {-2, 2, 1, 3, 2, 15, 15, 18, 18, 4, 6, -10, 20, 20, 0, 7, 120, 4, 10, 21, 12, 34, 4, 55, 5},
            {-1, 2, 0, 2, 1, 10, 10, 22, 12, 3, 4, -8, 12, 12, 0, 8, 120, 4, 13, 50, 40, 40, 5, 80, 5},
            {2, -3, 2, -2, 2, 2, 2, 9, 9, -1, 2, 15, 0, 0, 40, 11, 120, 5, 16, 35, 15, 47, 4, 135, 20},
            {2, -1, 0, 0, 1, -3, -3, -3, -3, -1, -3, 12, -5, -5, 0, 10, 120, 3, 19, 11, 4, 64, 2, 135, 15},
            {4, -4, -2, -4, 3, -5, -5, -8, -8, -2, -9, 20, -10, -10, 0, 12, 120, 3, 21, 20, 10, 90, 16, 240, 60},
            {1, 2, 2, 2, 3, 4, 4, 5, 5, 1, 3, 15, 10, 10, 0, 10, 120, 0, 1, 50, 20, 80, 6, 190, 20},
            {1, 3, -1, 3, 1, 4, 4, 20, 20, 2, 10, 10, 25, 25, 0, 10, 145, 4, 7, 100, 30, 77, 6, 190, 20},
            {-1, -1, 0, 2, 2, 10, 10, 5, 0, 3, 10, -5, 10, 10, 0, 8, 120, 5, 23, 15, 10, 37, 4, 65, 5},
    };

    /** The {@code obj-flags:} names per race, without the {@code OF_} prefix. */
    private static final String[][] UPSTREAM_OBJ_FLAGS = {{}, {"SUST_DEX"}, {"SUST_DEX"}, {"HOLD_LIFE"},
            {"FREE_ACT"}, {"PROT_BLIND"}, {}, {"SUST_STR", "REGEN"}, {"SUST_CON"}, {"SEE_INVIS"}, {}};

    /** The {@code player-flags:} names per race, without the {@code PF_} prefix. */
    private static final String[][] UPSTREAM_PLAYER_FLAGS = {{}, {}, {}, {"KNOW_MUSHROOM"}, {"KNOW_ZAPPER"},
            {"SEE_ORE"}, {}, {}, {}, {}, {}};

    /** The element of each race's one {@code values:RES_x[1]} entry, or empty for none. */
    private static final String[][] UPSTREAM_RESISTS = {{}, {}, {"LIGHT"}, {}, {}, {}, {"DARK"}, {}, {},
            {"LIGHT"}, {"POIS"}};

    @Test
    void everyRaceAgreesWithATableWorkedOutFromTheUpstreamFile() throws Exception {
        List<PlayerRace> races = new PlayerRaceReader().parse(REAL_FILE);
        Stats[] statOrder = {Stats.STAT_STR, Stats.STAT_INT, Stats.STAT_WIS, Stats.STAT_DEX, Stats.STAT_CON};
        PlayerSkill[] skillOrder = {PlayerSkill.SKILL_DISARM_PHYS, PlayerSkill.SKILL_DISARM_MAGIC,
                PlayerSkill.SKILL_DEVICE, PlayerSkill.SKILL_SAVE, PlayerSkill.SKILL_STEALTH,
                PlayerSkill.SKILL_SEARCH, PlayerSkill.SKILL_TO_HIT_MELEE, PlayerSkill.SKILL_TO_HIT_BOW,
                PlayerSkill.SKILL_TO_HIT_THROW, PlayerSkill.SKILL_DIGGING};
        String[] scalarOrder = {"raceMhp", "raceExp", "infravision"};
        String[] spreadOrder = {"baseAge", "modAge", "baseHeight", "modHeight", "baseWeight", "modWeight"};

        assertEquals(UPSTREAM_NAMES.length, races.size());
        for (int i = 0; i < UPSTREAM_NAMES.length; i++) {
            PlayerRace r = races.get(i);
            String who = UPSTREAM_NAMES[i];
            int[] n = UPSTREAM_NUMBERS[i];
            assertEquals(who, r.getName());

            Map<Stats, Integer> stats = field(r, "statsAdj");
            assertEquals(5, stats.size(), who);
            for (int k = 0; k < 5; k++) assertEquals(n[k], (int) stats.get(statOrder[k]), who + " " + statOrder[k]);

            Map<PlayerSkill, Integer> skills = field(r, "skillsAdj");
            assertEquals(10, skills.size(), who);
            for (int k = 0; k < 10; k++)
                assertEquals(n[5 + k], (int) skills.get(skillOrder[k]), who + " " + skillOrder[k]);

            for (int k = 0; k < 3; k++)
                assertEquals(n[15 + k], (int) field(r, scalarOrder[k]), who + " " + scalarOrder[k]);
            PlayerHistoryChart history = field(r, "history");
            assertEquals(n[18], history.getChartNumber(), who + " history");
            for (int k = 0; k < 6; k++)
                assertEquals(n[19 + k], (int) field(r, spreadOrder[k]), who + " " + spreadOrder[k]);

            Set<ObjectFlag> wantObj = new HashSet<>();
            for (String f : UPSTREAM_OBJ_FLAGS[i]) wantObj.add(ObjectFlag.valueOf("OF_" + f));
            Set<ObjectFlag> haveObj = new HashSet<>();
            for (ObjectFlag f : this.<Flag<ObjectFlag>>reflect(r, "oFlags")) haveObj.add(f);
            assertEquals(wantObj, haveObj, who + " obj-flags");

            Set<PlayerFlag> wantPlayer = new HashSet<>();
            for (String f : UPSTREAM_PLAYER_FLAGS[i]) wantPlayer.add(PlayerFlag.valueOf("PF_" + f));
            Set<PlayerFlag> havePlayer = new HashSet<>();
            for (PlayerFlag f : this.<Flag<PlayerFlag>>reflect(r, "pFlags")) havePlayer.add(f);
            assertEquals(wantPlayer, havePlayer, who + " player-flags");

            Map<ElementEnum, ElementInfo> resists = field(r, "resists");
            Set<ElementEnum> wantResists = new HashSet<>();
            for (String e : UPSTREAM_RESISTS[i]) wantResists.add(ElementEnum.valueOf("ELEM_" + e));
            assertEquals(wantResists, resists.keySet(), who + " resists");
            for (ElementInfo info : resists.values()) assertEquals(1, info.getResLevel(), who);
        }
    }

    @Test
    void theRacesComeBackInFileOrderWhereCsListIsNewestFirst() throws IOException {
        // parse_p_race_name pushes each race on the head of C's list, so C's list starts at Kobold;
        // finish_parse_p_race numbers ridx down the list so Human is ridx 0. The port keeps file order.
        List<PlayerRace> races = new PlayerRaceReader().parse(REAL_FILE);

        for (int i = 0; i < UPSTREAM_NAMES.length; i++) assertEquals(UPSTREAM_NAMES[i], races.get(i).getName());
    }

    @Test
    void aMissingFileIsAnIoExceptionWhereCQuits() {
        assertThrows(IOException.class,
                () -> new PlayerRaceReader().parseWithResults(tempDir.resolve("nope.txt").toString()));
    }

    @Test
    void anUnloadedBodyOrHistoryRegistryIsAnIllegalStateWhereCHasNoSuchState() throws Exception {
        // C's bodies and histories lists are file-scope statics that the earlier parsers fill before
        // p_race runs, so it has no "not loaded" case. The port's registries are null until loaded, and
        // PlayerRegistry throws IllegalStateException rather than let the assembler read a null list.
        String oneRace = race("Lone", "history:1\n");

        for (String registry : List.of("playerBodies", "playerHistoryCharts")) {
            Object saved = setStatic(registry, null);
            try {
                assertThrows(IllegalStateException.class, () -> load("unloaded.txt", oneRace), registry);
            } finally {
                setStatic(registry, saved);
            }
        }
    }

    // ---- C behaviour that the port keeps ---------------------------------

    @Test
    void aDirectiveMayComeInAnyOrderAfterTheName() throws Exception {
        // The C handlers are independent, so only name: has to come first.
        PlayerRace r = load("order.txt", race("Odd",
                "weight:165:35\nhistory:1\nexp:100\nstats:1:2:3:4:5\nhitdie:10\n")).items().get(0);

        assertEquals(10, (int) field(r, "raceMhp"));
        assertEquals(100, (int) field(r, "raceExp"));
        assertEquals(165, (int) field(r, "baseWeight"));
        Map<Stats, Integer> stats = field(r, "statsAdj");
        assertEquals(3, (int) stats.get(Stats.STAT_WIS));
    }

    @Test
    void aDirectiveNeverGivenLeavesItsFieldAtZeroAsCsZeroedRecordDoes() throws Exception {
        // mem_zalloc in parse_p_race_name zeroes r_adj, r_skills and el_info, so a race with no
        // stats: or skill-*: line reads 0 for every stat and skill, not "no entry".
        PlayerRace r = load("bare.txt", race("Bare", "history:1\n")).items().get(0);

        for (String f : new String[]{"raceMhp", "raceExp", "infravision", "baseAge", "modAge", "baseHeight",
                "modHeight", "baseWeight", "modWeight"}) {
            assertEquals(0, (int) field(r, f), f);
        }
        Map<Stats, Integer> stats = field(r, "statsAdj");
        assertEquals(5, stats.size());
        for (Stats stat : stats.keySet()) assertEquals(0, (int) stats.get(stat), stat.name());
        Map<PlayerSkill, Integer> skills = field(r, "skillsAdj");
        assertEquals(10, skills.size());
        for (PlayerSkill skill : skills.keySet()) assertEquals(0, (int) skills.get(skill), skill.name());
        assertEquals(0, r.getStatAdjust(Stats.STAT_CON));
        assertEquals(0, r.getSkill(PlayerSkill.SKILL_DIGGING));
        Flag<ObjectFlag> of = field(r, "oFlags");
        assertTrue(of.isEmpty());
    }

    @Test
    void aSkillLineLeavesTheNineOthersAtZero() throws Exception {
        // Each skill-* directive sets one r_skills slot and touches no other.
        PlayerRace r = load("one-skill.txt", race("One", "history:1\nskill-dig:7\n")).items().get(0);

        assertEquals(7, r.getSkill(PlayerSkill.SKILL_DIGGING));
        for (PlayerSkill skill : PlayerSkill.values()) {
            if (skill == PlayerSkill.SKILL_NONE || skill == PlayerSkill.SKILL_MAX
                    || skill == PlayerSkill.SKILL_DIGGING) continue;
            assertEquals(0, r.getSkill(skill), skill.name());
        }
    }

    @Test
    void anElementTheRaceNeverNamesReadsAsNoResistance() throws Exception {
        // el_info is zeroed, so an element with no values: entry has res_level 0.
        PlayerRace r = load("one-res.txt", race("One", "history:1\nvalues:RES_FIRE[1]\n")).items().get(0);

        assertEquals(1, r.getResistanceLevel(ElementEnum.ELEM_FIRE));
        assertEquals(0, r.getResistanceLevel(ElementEnum.ELEM_COLD));
        assertFalse(r.getResistKnowledge(ElementEnum.ELEM_COLD));
    }

    @Test
    void aRepeatedScalarDirectiveTakesTheLaterValue() throws Exception {
        PlayerRace r = load("repeat.txt", race("Twice",
                "history:1\nexp:100\nexp:150\nstats:1:1:1:1:1\nstats:2:3:4:5:6\nage:1:2\nage:7:8\n")).items().get(0);

        assertEquals(150, (int) field(r, "raceExp"));
        Map<Stats, Integer> stats = field(r, "statsAdj");
        assertEquals(2, (int) stats.get(Stats.STAT_STR));
        assertEquals(6, (int) stats.get(Stats.STAT_CON));
        assertEquals(7, (int) field(r, "baseAge"));
        assertEquals(8, (int) field(r, "modAge"));
    }

    @Test
    void repeatedFlagAndValuesLinesAccumulateAsCsDo() throws Exception {
        PlayerRace r = load("accumulate.txt", race("Many", "history:1\n"
                + "obj-flags:SUST_STR\nobj-flags:REGEN\n"
                + "player-flags:SEE_ORE\nplayer-flags:KNOW_ZAPPER\n"
                + "values:RES_ACID[1]\nvalues:RES_FIRE[1]\n")).items().get(0);

        Flag<ObjectFlag> of = field(r, "oFlags");
        assertTrue(of.has(ObjectFlag.OF_SUST_STR) && of.has(ObjectFlag.OF_REGEN));
        Flag<PlayerFlag> pf = field(r, "pFlags");
        assertTrue(pf.has(PlayerFlag.PF_SEE_ORE) && pf.has(PlayerFlag.PF_KNOW_ZAPPER));
        Map<ElementEnum, ElementInfo> resists = field(r, "resists");
        assertEquals(Set.of(ElementEnum.ELEM_ACID, ElementEnum.ELEM_FIRE), resists.keySet());
    }

    @Test
    void anEmptyFlagLineLoadsTheRaceWithNoFlagsAsCDoes() throws Exception {
        // parse_p_race_obj_flags and parse_p_race_play_flags return no error when "flags" is absent.
        PlayerRace r = load("empty-flags.txt",
                race("Plain", "history:1\nobj-flags:\nplayer-flags:\n")).items().get(0);

        Flag<ObjectFlag> of = field(r, "oFlags");
        Flag<PlayerFlag> pf = field(r, "pFlags");
        assertTrue(of.isEmpty());
        assertTrue(pf.isEmpty());
    }

    @Test
    void aRepeatedResistTakesTheLaterLevelAndANegativeLevelIsKept() throws Exception {
        // grab_index_and_int reads the level with strtol, so [-1] is a level of -1.
        PlayerRace r = load("levels.txt", race("Levels", "history:1\n"
                + "values:RES_ACID[1] | RES_ACID[2] | RES_FIRE[-1]\n")).items().get(0);

        Map<ElementEnum, ElementInfo> resists = field(r, "resists");
        assertEquals(2, resists.get(ElementEnum.ELEM_ACID).getResLevel());
        assertEquals(-1, resists.get(ElementEnum.ELEM_FIRE).getResLevel());
    }

    @Test
    void aNameKeepsItsColonsAndSpacesAsCsStrFieldDoes() throws IOException {
        ParseResult<PlayerRace> result = load("colon-name.txt", race("Half Elf: the second", "history:1\n"));

        assertEquals("Half Elf: the second", result.items().get(0).getName());
    }

    @Test
    void aLowerCaseFlagIsRejectedAsCRejectsIt() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("lower-flag.txt",
                race("Low", "history:1\nobj-flags:sust_str\n")));

    }

    @Test
    void aStatsLineWithFewerThanFiveFieldsIsRejectedAsCRejectsIt() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("short-stats.txt",
                race("Short", "history:1\nstats:1:2:3:4\n")));

    }

    @Test
    void aNegativeHistoryChartIsRejectedAsCRejectsAUint() {
        // "history uint hist": parser_parse ends the load when the token's first character is '-'.
        DataFileParseException e = rejects("neg-history.txt", race("Neg", "history:-1\n"));

        assertTrue(e.getMessage().contains("negative player history value: -1"), e::getMessage);
    }

    @Test
    void aNegativeZeroHistoryChartIsRejectedToo() {
        // The test is on the first character, not the value, so -0 is refused although it is 0.
        DataFileParseException e = rejects("neg-zero-history.txt", race("Neg", "history:-0\n"));

        assertTrue(e.getMessage().contains("negative player history value: -0"), e::getMessage);
    }

    @Test
    void aPlayerFlagMaxIsRejectedAsCRejectsIt() {
        // PlayerFlag has no PF_MAX, so MAX fails as an unknown name.
        DataFileParseException e = rejects("pf-max.txt", race("Max", "history:1\nplayer-flags:MAX\n"));

        assertTrue(e.getMessage().contains("illegal player flag value: MAX"), e::getMessage);
    }

    // ---- Differences from C, pinned so that a change to either side shows up ----

    @Test
    void aNameOnlyRaceLoadsAsInC() throws IOException {
        assertEquals(1, load("name-only.txt", "name:Empty\n").items().size());
    }

    @Test
    void aFileWithNoRacesLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("no-races.txt", "").items().size());
    }

    @Test
    void aBareValuesLineLoadsWithNoValuesHereWhereCRefusesIt() throws Exception {
        // "values str values" is a required str, so parser_parse refuses a bare "values:" with
        // PARSE_ERROR_MISSING_FIELD. The Java loads it with no entries, with a newline after it or as
        // the last line of the file. Parked in docs/Parked.md (the bare-against-blank item).
        for (String end : List.of("\n", "")) {
            PlayerRace r = load("bare-values.txt", race("Bare", "history:1\nvalues:" + end)).items().get(0);

            Map<ElementEnum, ElementInfo> resists = field(r, "resists");
            assertTrue(resists.isEmpty(), () -> "end=" + end.replace("\n", "\\n"));
        }
    }

    @Test
    void textAfterANumberIsAHardErrorHereWhereCIgnoresIt() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("trailing.txt",
                race("Tr", "history:1\nhitdie:10abc\n")));

    }

    @Test
    void aHexNumberIsAHardErrorHereWhereCReadsItInBaseSixteen() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("hex.txt",
                race("Hx", "history:1\nhitdie:0x10\n")));

    }

    /**
     * {@code parser_parse} reads every {@code int} with {@code strtol(tok, &z, 0)}, which takes a leading
     * plus, and a {@code uint} with {@code strtoul} refusing only a leading minus, so {@code +5} is 5 in
     * every numeric field of {@code p_race.txt}: the three age, height and weight pairs, the five stats,
     * the skills, {@code hitdie}, {@code exp}, {@code infravision} and {@code history}.
     */
    @Test
    void aLeadingPlusOnAnyNumberLoadsAsInC() throws Exception {
        PlayerRace r = load("plus.txt", race("Plus",
                "stats:+1:+2:+3:+4:+5\nskill-disarm-phys:+6\nskill-dig:+7\nhitdie:+8\nexp:+9\n"
                        + "infravision:+10\nhistory:+1\nage:+11:+12\nheight:+13:+14\nweight:+15:+16\n"))
                .items().get(0);

        Map<Stats, Integer> stats = field(r, "statsAdj");
        assertEquals(1, (int) stats.get(Stats.STAT_STR));
        assertEquals(2, (int) stats.get(Stats.STAT_INT));
        assertEquals(3, (int) stats.get(Stats.STAT_WIS));
        assertEquals(4, (int) stats.get(Stats.STAT_DEX));
        assertEquals(5, (int) stats.get(Stats.STAT_CON));
        Map<PlayerSkill, Integer> skills = field(r, "skillsAdj");
        assertEquals(6, (int) skills.get(PlayerSkill.SKILL_DISARM_PHYS));
        assertEquals(7, (int) skills.get(PlayerSkill.SKILL_DIGGING));
        assertEquals(8, (int) field(r, "raceMhp"));
        assertEquals(9, (int) field(r, "raceExp"));
        assertEquals(10, (int) field(r, "infravision"));
        assertEquals(11, (int) field(r, "baseAge"));
        assertEquals(12, (int) field(r, "modAge"));
        assertEquals(13, (int) field(r, "baseHeight"));
        assertEquals(14, (int) field(r, "modHeight"));
        assertEquals(15, (int) field(r, "baseWeight"));
        assertEquals(16, (int) field(r, "modWeight"));
        PlayerHistoryChart history = field(r, "history");
        assertNotNull(history);
    }

    /**
     * The figure in the brackets of a {@code values:} entry goes through {@code strtol} too
     * ({@code grab_index_and_int}), so C reads {@code RES_FIRE[+1]} as 1. {@code VALUE_INT} and
     * {@code INTEGER} in {@code PlayerRaceLexer.g4} share the {@code INT} fragment, which takes the plus.
     */
    @Test
    void aLeadingPlusInAResistFigureLoadsAsInC() throws Exception {
        PlayerRace r = load("plus-resist.txt",
                race("PlusRes", "history:1\nvalues:RES_FIRE[+1] | RES_COLD[+0]\n")).items().get(0);

        Map<ElementEnum, ElementInfo> resists = field(r, "resists");
        assertEquals(1, resists.get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(0, resists.get(ElementEnum.ELEM_COLD).getResLevel());
    }

    @Test
    void anIndentedLineLoadsAsInC() throws IOException {
        // parser_parse skips leading white space, and the INDENT rule in CommentsAndEol does too.
        assertEquals(1, load("indent.txt", race("In", "history:1\n  hitdie:10\n")).items().size());
    }

    // ---- Behaviour now matching C ------------------------------------------

    /**
     * The separators C's {@code strtok(s, " |")} collapses: any run of blanks and bars, a single
     * blank included, splits two names. {@code parse_p_race_obj_flags}, {@code parse_p_race_play_flags}
     * and {@code parse_p_race_values} in {@code init.c} all split this way.
     */
    private static final List<String> SEPARATORS = List.of(" ", "    ", "|", " |", "| ", " | ", "  |  ",
            "||", " | | ", "| |", " |  | ");

    /**
     * Runs of blanks and bars with no name in them, which {@code strtok} skips at either end of a list.
     */
    private static final List<String> DELIMITER_RUNS = List.of(" ", "|", " | ", "||", " | | ", "|  |");

    /**
     * Loads one race whose only lines are {@code history:1} and {@code line}, which carries its own
     * line end (or none, for a last line with no final newline).
     */
    private PlayerRace raceWith(String line) throws IOException {
        return load("list.txt", race("List", "history:1\n" + line)).items().get(0);
    }

    @Test
    void anyRunOfBlanksAndBarsSeparatesRaceFlagsAsInC() throws Exception {
        for (String sep : SEPARATORS) {
            Flag<ObjectFlag> of = field(raceWith("obj-flags:SUST_STR" + sep + "REGEN\n"), "oFlags");
            assertTrue(of.has(ObjectFlag.OF_SUST_STR) && of.has(ObjectFlag.OF_REGEN), () -> "sep=[" + sep + "]");

            Flag<PlayerFlag> pf = field(raceWith("player-flags:SEE_ORE" + sep + "KNOW_ZAPPER\n"), "pFlags");
            assertTrue(pf.has(PlayerFlag.PF_SEE_ORE) && pf.has(PlayerFlag.PF_KNOW_ZAPPER), () -> "sep=[" + sep + "]");
        }
    }

    @Test
    void anyRunOfBlanksAndBarsSeparatesValuesAsInC() throws Exception {
        for (String sep : SEPARATORS) {
            PlayerRace r = raceWith("values:RES_ACID[1]" + sep + "RES_FIRE[2]\n");

            assertEquals(1, r.getResistanceLevel(ElementEnum.ELEM_ACID), () -> "sep=[" + sep + "]");
            assertEquals(2, r.getResistanceLevel(ElementEnum.ELEM_FIRE), () -> "sep=[" + sep + "]");
        }
    }

    @Test
    void aLeadingOrTrailingDelimiterOnEveryRaceListLoadsAsInC() throws Exception {
        // strtok skips delimiters before the first token and finds nothing after the last.
        for (String run : DELIMITER_RUNS) {
            for (String line : List.of("obj-flags:" + run + "SUST_STR\n", "obj-flags:SUST_STR" + run + "\n")) {
                Flag<ObjectFlag> of = field(raceWith(line), "oFlags");
                assertTrue(of.has(ObjectFlag.OF_SUST_STR), line);
            }
            for (String line : List.of("player-flags:" + run + "SEE_ORE\n", "player-flags:SEE_ORE" + run + "\n")) {
                Flag<PlayerFlag> pf = field(raceWith(line), "pFlags");
                assertTrue(pf.has(PlayerFlag.PF_SEE_ORE), line);
            }
            for (String line : List.of("values:" + run + "RES_ACID[1]\n", "values:RES_ACID[1]" + run + "\n")) {
                Map<ElementEnum, ElementInfo> resists = field(raceWith(line), "resists");
                assertEquals(Set.of(ElementEnum.ELEM_ACID), resists.keySet(), line);
                assertEquals(1, resists.get(ElementEnum.ELEM_ACID).getResLevel(), line);
            }
        }
    }

    @Test
    void aDelimiterOnlyRaceListLoadsEmptyAsInC() throws Exception {
        // The flags directives are ?str and values is str, but each has a value here, so the handler
        // runs, strtok finds no token, and it returns PARSE_ERROR_NONE with nothing set.
        for (String run : DELIMITER_RUNS) {
            Flag<ObjectFlag> of = field(raceWith("obj-flags:" + run + "\n"), "oFlags");
            assertTrue(of.isEmpty(), () -> "run=[" + run + "]");

            Flag<PlayerFlag> pf = field(raceWith("player-flags:" + run + "\n"), "pFlags");
            assertTrue(pf.isEmpty(), () -> "run=[" + run + "]");

            Map<ElementEnum, ElementInfo> resists = field(raceWith("values:" + run + "\n"), "resists");
            assertTrue(resists.isEmpty(), () -> "run=[" + run + "]");
        }
    }

    @Test
    void aValueWithAMissingOrDoubledBracketIsRefusedAsInC() {
        // find_value_arg in datafile.c needs a '[' in the token, reads the number with strtol, and
        // refuses unless the character strtol stops at is ']'. "RES_FIRE 1" is split by strtok into
        // "RES_FIRE" and "1", neither of which has a '['.
        for (String value : List.of("RES_FIRE[1", "RES_FIRE[[1]]", "RES_FIRE1", "RES_FIRE1]", "RES_FIRE 1")) {
            assertThrows(ParseCancellationException.class,
                    () -> load("bracket.txt", race("Br", "history:1\nvalues:" + value + "\n")), value);
        }
    }

    @Test
    void anEmptyBracketValueLoadsAsLevelZeroAsInC() throws Exception {
        // find_value_arg: strtol("]") converts nothing and leaves its end pointer on the ']', so the
        // check passes and C stores res_level 0. Each [] is 0 wherever it falls on the line, and is not
        // the number of the entry before it; a later RES_FIRE[] overwrites an earlier RES_FIRE[1].
        Map<String, Map<ElementEnum, Integer>> cases = Map.of(
                "RES_FIRE[]", Map.of(ElementEnum.ELEM_FIRE, 0),
                "| RES_FIRE[]", Map.of(ElementEnum.ELEM_FIRE, 0),
                "RES_ACID[1] RES_FIRE[]", Map.of(ElementEnum.ELEM_ACID, 1, ElementEnum.ELEM_FIRE, 0),
                "RES_ACID[1] | RES_COLD[5] | RES_FIRE[]",
                Map.of(ElementEnum.ELEM_ACID, 1, ElementEnum.ELEM_COLD, 5, ElementEnum.ELEM_FIRE, 0),
                "RES_ACID[1] | RES_COLD[] | RES_FIRE[3]",
                Map.of(ElementEnum.ELEM_ACID, 1, ElementEnum.ELEM_COLD, 0, ElementEnum.ELEM_FIRE, 3),
                "RES_FIRE[1] | RES_FIRE[]", Map.of(ElementEnum.ELEM_FIRE, 0));

        for (Map.Entry<String, Map<ElementEnum, Integer>> c : cases.entrySet()) {
            for (String end : List.of("\n", "")) {
                PlayerRace r = raceWith("values:" + c.getKey() + end);
                for (Map.Entry<ElementEnum, Integer> want : c.getValue().entrySet()) {
                    assertEquals(want.getValue(), r.getResistanceLevel(want.getKey()),
                            () -> c.getKey() + " " + want.getKey() + " end=" + end.replace("\n", "\\n"));
                }
            }
        }
    }

    @Test
    void aRaceListLineWithNoFinalNewlineLoadsAsInC() throws Exception {
        // file_getl hands parse_file an unterminated last line, which parses as if it had a newline.
        for (String sep : List.of(" ", " | ", " | | ")) {
            Flag<ObjectFlag> of = field(raceWith("obj-flags:SUST_STR" + sep + "REGEN"), "oFlags");
            assertTrue(of.has(ObjectFlag.OF_SUST_STR) && of.has(ObjectFlag.OF_REGEN), () -> "sep=[" + sep + "]");

            Flag<PlayerFlag> pf = field(raceWith("player-flags:SEE_ORE" + sep + "KNOW_ZAPPER"), "pFlags");
            assertTrue(pf.has(PlayerFlag.PF_SEE_ORE) && pf.has(PlayerFlag.PF_KNOW_ZAPPER), () -> "sep=[" + sep + "]");

            PlayerRace r = raceWith("values:RES_ACID[1]" + sep + "RES_FIRE[2]");
            assertEquals(1, r.getResistanceLevel(ElementEnum.ELEM_ACID), () -> "sep=[" + sep + "]");
            assertEquals(2, r.getResistanceLevel(ElementEnum.ELEM_FIRE), () -> "sep=[" + sep + "]");
        }
        for (String run : DELIMITER_RUNS) {
            Map<ElementEnum, ElementInfo> resists = field(raceWith("values:RES_ACID[1]" + run), "resists");
            assertEquals(Set.of(ElementEnum.ELEM_ACID), resists.keySet(), () -> "run=[" + run + "]");
        }
    }

    @Test
    void aRaceWithNoHistoryLineLoadsWithANullHistoryAsCDoes() throws Exception {
        // parse_p_race_history is the only thing that sets history, so C leaves it NULL.
        ParseResult<PlayerRace> result = load("no-history.txt", race("NoHist", "hitdie:10\n"));

        assertEquals(1, result.items().size());
        assertNull(field(result.items().get(0), "history"));
        assertEquals(10, (int) field(result.items().get(0), "raceMhp"));
    }

    @Test
    void historyChartZeroLoadsWithANullHistoryBecauseNoChartIsNumberedZero() throws Exception {
        // "history:0" is a valid uint and findchart finds nothing numbered 0 in the shipped charts.
        ParseResult<PlayerRace> result = load("history-zero.txt", race("Zero", "history:0\n"));

        assertEquals(1, result.items().size());
        assertNull(field(result.items().get(0), "history"));
    }

    @Test
    void aRaceWithNoHistoryLineKeepsANullHistoryEvenWhenAChartIsNumberedZero() throws Exception {
        // parse_p_race_history is the only thing that sets history, so a race with no history: line
        // keeps the NULL of C's zeroed record whatever charts exist. "history:0" is a different case:
        // it is a real uint, and findchart finds the chart numbered 0 when there is one.
        Path zeroChart = tempDir.resolve("history-with-zero.txt");
        Files.writeString(zeroChart, "chart:0:0:100\nphrase:Zero\n");
        Object saved = setStatic("playerHistoryCharts", new HistoryReader().parse(zeroChart.toString()));
        try {
            PlayerRace noLine = load("no-history-zero-chart.txt", race("NoLine", "hitdie:10\n")).items().get(0);
            PlayerRace explicitZero = load("explicit-zero-chart.txt", race("Zero", "history:0\n")).items().get(0);

            assertNull(field(noLine, "history"));
            PlayerHistoryChart chart = field(explicitZero, "history");
            assertNotNull(chart);
            assertEquals(0, chart.getChartNumber());
        } finally {
            setStatic("playerHistoryCharts", saved);
        }
    }

    @Test
    void objectFlagNoneIsRejectedAsCRejectsIt() {
        // lookup_flag starts at FLAG_START, so the "NONE" entry at index 0 can never be found.
        DataFileParseException e = rejects("of-none.txt", race("N", "history:1\nobj-flags:NONE\n"));

        assertTrue(e.getMessage().contains("illegal object flag value: NONE"), e::getMessage);
    }

    @Test
    void objectFlagMaxLoadsAsCAcceptsIt() throws Exception {
        // The object-flag table ends with a MAX entry, which lookup_flag finds.
        PlayerRace r = load("of-max.txt", race("M", "history:1\nobj-flags:MAX\n")).items().get(0);

        Flag<ObjectFlag> of = field(r, "oFlags");
        assertTrue(of.has(ObjectFlag.OF_MAX));
    }

    @Test
    void playerFlagNoneIsRejectedAsCRejectsIt() {
        DataFileParseException e = rejects("pf-none.txt", race("N", "history:1\nplayer-flags:NONE\n"));

        assertTrue(e.getMessage().contains("illegal player flag value: NONE"), e::getMessage);
    }

    @Test
    void aSentinelAfterARealFlagIsStillRejected() {
        // strtok walks every token and stops at the first grab_flag failure, wherever it falls.
        DataFileParseException e = rejects("of-late-none.txt",
                race("L", "history:1\nobj-flags:SUST_STR | NONE\n"));

        assertTrue(e.getMessage().contains("NONE"), e::getMessage);
    }

    @Test
    void resistNoneAndMaxAreRejectedAsCRejectsThem() {
        // list_element_names has no NONE or MAX, so grab_index_and_int fails for both.
        DataFileParseException none = rejects("res-none.txt",
                race("N", "history:1\nvalues:RES_NONE[1]\n"));
        DataFileParseException max = rejects("res-max.txt",
                race("M", "history:1\nvalues:RES_MAX[1]\n"));

        assertTrue(none.getMessage().contains("illegal element name: RES_NONE"), none::getMessage);
        assertTrue(max.getMessage().contains("illegal element name: RES_MAX"), max::getMessage);
    }

    @Test
    void everyRaceIsNumberedFromZeroInFileOrderAsFinishParsePRaceDoes() throws Exception {
        // finish_parse_p_race gives the first race in the file ridx 0 and the last count - 1.
        List<PlayerRace> races = new PlayerRaceReader().parse(REAL_FILE);

        for (int i = 0; i < races.size(); i++) {
            assertEquals(i, (int) field(races.get(i), "rIndex"), races.get(i).getName());
        }
    }

    @Test
    void theIndexFollowsFilePositionNotTheNameOrAnythingElse() throws Exception {
        ParseResult<PlayerRace> result = load("index.txt", race("Zed", "history:1\n") + race("Alpha", "history:1\n") + race("Mid", "history:1\n"));

        assertEquals(0, (int) field(byName(result.items(), "Zed"), "rIndex"));
        assertEquals(1, (int) field(byName(result.items(), "Alpha"), "rIndex"));
        assertEquals(2, (int) field(byName(result.items(), "Mid"), "rIndex"));
    }

    @Test
    void parseHandsBackTheSameRacesInTheSameOrderAsParseWithResults() throws Exception {
        // parse() only unwraps parseWithResults().items(); neither adds, drops nor reorders a race.
        List<PlayerRace> viaParse = new PlayerRaceReader().parse(REAL_FILE);
        List<PlayerRace> viaResults = new PlayerRaceReader().parseWithResults(REAL_FILE).items();

        assertEquals(viaResults.size(), viaParse.size());
        for (int i = 0; i < viaParse.size(); i++) {
            assertEquals(viaResults.get(i).getName(), viaParse.get(i).getName());
            assertEquals((int) field(viaResults.get(i), "rIndex"), (int) field(viaParse.get(i), "rIndex"));
        }
    }

    @Test
    void theLastRaceInTheFileIsCsListHeadAndHoldsTheHighestIndex() throws Exception {
        // player-birth.c sets p->race = races, the list head: the race read last, newest first in C.
        // The port keeps file order, so that head is the final element, numbered count - 1.
        List<PlayerRace> races = new PlayerRaceReader().parse(REAL_FILE);
        PlayerRace last = races.get(races.size() - 1);

        assertEquals(races.size() - 1, (int) field(last, "rIndex"));
        assertEquals(0, (int) field(races.get(0), "rIndex"));
    }

    @Test
    void aResistFigureAtOrPastTheLimitOfAnIntIsRefusedAsCRefusesIt() {
        // find_value_arg in datafile.c reads the figure with strtol and returns false when
        // lv <= INT_MIN or lv >= INT_MAX, so INT_MAX and INT_MIN themselves are refused, and so is
        // anything longer, which strtol clamps to LONG_MAX or LONG_MIN. grab_index_and_int then
        // fails and parse_p_race_values gives PARSE_ERROR_INVALID_VALUE.
        for (String figure : List.of("2147483647", "2147483648", "99999999999999999999",
                "-2147483648", "-2147483649", "-99999999999999999999")) {
            DataFileParseException e = rejects("res-limit.txt",
                    race("L", "history:1\nvalues:RES_FIRE[" + figure + "]\n"));

            assertTrue(e.getMessage().contains("out of bounds resist value: RES_FIRE"),
                    () -> figure + ": " + e.getMessage());
        }
    }

    @Test
    void aResistFigureJustInsideTheLimitOfAnIntLoadsAsInC() throws Exception {
        // INT_MAX - 1 and INT_MIN + 1 pass both of find_value_arg's comparisons, so C stores them,
        // but element_info.res_level in object.h is an int16_t, so only the low 16 bits are kept:
        // 0x7FFFFFFE keeps 0xFFFE, which is -2, and 0x80000001 keeps 0x0001, which is 1.
        PlayerRace high = raceWith("values:RES_FIRE[2147483646]\n");
        PlayerRace low = raceWith("values:RES_COLD[-2147483647]\n");

        assertEquals(-2, high.getResistanceLevel(ElementEnum.ELEM_FIRE));
        assertEquals(1, low.getResistanceLevel(ElementEnum.ELEM_COLD));
    }

    @Test
    void aResistFigureAtTheLimitStopsTheLoadEvenAfterGoodEntriesAsCQuitsOnTheFirstBadToken() {
        // parse_p_race_values breaks out of its strtok loop at the first token grab_index_and_int
        // refuses and returns PARSE_ERROR_INVALID_VALUE, which ends the load, so the good entries
        // before it do not rescue the race.
        DataFileParseException e = rejects("res-late.txt",
                race("L", "history:1\nvalues:RES_ACID[1] | RES_COLD[5] | RES_FIRE[2147483647]\n"));

        assertTrue(e.getMessage().contains("out of bounds resist value: RES_FIRE"), e::getMessage);
    }

    /**
     * Convenience wrapper so a reflected flag field reads inline in the flag tests.
     */
    private <T> T reflect(PlayerRace r, String name) throws Exception {
        return field(r, name);
    }
}
