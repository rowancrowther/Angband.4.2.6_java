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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.Channels;
import uk.co.jackoftradesltd.channel.StartupOptions;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.uichannel.UIEntrySpec;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.globals.UIDataLoader;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;
import uk.co.jackoftradesltd.middle.cave.PitProfile;
import uk.co.jackoftradesltd.middle.cave.enums.PitRoomType;
import uk.co.jackoftradesltd.middle.game.gameengine.Core;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterRace;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterSpell;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput test for {@link PitReader}: file text -> {@code PitLexer}/{@code PitGrammar}
 * -> {@code PitParseRecord} -> {@code PitAssembler} -> {@link PitProfile}.
 *
 * <p>The pit assembler resolves {@code mon-base:} names against the loaded monster bases,
 * {@code mon-ban:} names against the loaded monster races, and {@code spell-*}/{@code flags-*}/
 * {@code color:} tokens against their enums/colour table. Those registries come from the full
 * {@code GameConstants.init(CoreChannel)} chain (which loads both {@code monster_base.txt} and
 * {@code monster.txt}), mirroring {@code MonsterReaderTest}'s bootstrap.
 *
 * <p>Field-level assertions read each {@link PitProfile} value through its getter.
 * {@code PitProfileTest} covers the getters themselves.
 *
 * @author Rowan Crowther
 */
class PitReaderTest {

    private static final String REAL_FILE = "lib/gamedata/pit.txt";

    /**
     * The number of {@code name:} records in pit.txt.
     */
    private static final int EXPECTED_PITS = 40;

    /**
     * A minimal record touching every directive the error fixtures perturb, used as the clean
     * neighbour of a bad record so the fixture shows that the bad one alone ends the load. Every
     * name in it resolves against the registries {@link #bootstrap()} loads.
     */
    private static final String GOOD_RECORD = String.join("\n",
            "name:Good pit",
            "room:1",
            "alloc:1:25",
            "obj-rarity:0",
            "color:r",
            "mon-base:orc",
            "mon-ban:Horned Reaper",
            "flags-req:ANIMAL",
            "flags-ban:UNIQUE",
            "innate-freq:5",
            "spell-req:BR_ACID",
            "spell-ban:BR_ELEC");

    @TempDir
    Path tempDir;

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
    }

    /**
     * {@code GameConstants.init(CoreChannel)} populates the shared object-kind registries in place; reset them
     * to the empty baseline so this heavy load does not leak into order-sensitive suites (matching
     * {@code MonsterReaderTest}'s cleanup).
     */
    @AfterAll
    static void cleanup() throws Exception {
        ObjectRegistry.reset();
    }

    /**
     * Reads a private static field off {@link MonsterRegistry} (no getter exists for the pit registry).
     */
    @SuppressWarnings("unchecked")
    private static <T> T staticField(String name) throws Exception {
        Field f = MonsterRegistry.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }

    private static PitProfile byName(List<PitProfile> pits, String name) throws Exception {
        for (PitProfile p : pits) {
            if (name.equals(p.getName())) return p;
        }
        return null;
    }

    /**
     * @return the names of the pits that survived assembly, in file order
     */
    private static List<String> names(ParseResult<PitProfile> result) throws Exception {
        List<String> names = new ArrayList<>();
        for (PitProfile pit : result.items()) {
            names.add(pit.getName());
        }
        return names;
    }

    /**
     * Writes {@code content} to a file in the temp dir and returns its absolute path.
     */
    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAllPitsWithNoErrors() throws IOException {
        ParseResult<PitProfile> result = new PitReader().parseWithResults(REAL_FILE);

        assertEquals(EXPECTED_PITS, result.items().size());
    }

    /**
     * The genuine startup path: {@code GameConstants.init(CoreChannel)} (run in {@link #bootstrap()}) calls
     * {@code loadPitProfiles()}, which only stores into {@code monsterPitProfiles} when the parse is
     * error-free — otherwise it logs fatal and leaves the field {@code null}. So a non-null registry
     * of the expected size proves pit.txt loaded cleanly as part of the real init chain.
     */
    @Test
    void initPopulatesThePitRegistry() throws Exception {
        List<PitProfile> registry = staticField("monsterPitProfiles");

        assertNotNull(registry, "init() left monsterPitProfiles null - loadPitProfiles reported errors");
        assertEquals(EXPECTED_PITS, registry.size());
    }

    /**
     * Spot-checks a few records that exercise every non-trivial leg: multi-line spell-req
     * accumulation, spell-ban, multiple colours, banned flags, and a mon-ban race lookup.
     */
    @Test
    void representativeRecordsResolveCorrectly() throws Exception {
        List<PitProfile> pits = new PitReader().parseWithResults(REAL_FILE).items();

        // Multi-hued dragons: two spell-req lines accumulate into one flag set; no spell-ban.
        PitProfile multi = byName(pits, "Multi-hued dragons");
        assertNotNull(multi);
        assertEquals(PitRoomType.PIT_TYPE_PIT, multi.getRoomType());
        Flag<MonsterSpell> multiSpells = multi.getSpellsFlags();
        for (String s : List.of("RSF_BR_ACID", "RSF_BR_ELEC", "RSF_BR_FIRE", "RSF_BR_COLD", "RSF_BR_POIS")) {
            assertTrue(multiSpells.has(MonsterSpell.valueOf(s)), s + " should be set");
        }

        // Warriors: three colours, two banned spells.
        PitProfile warriors = byName(pits, "Warriors");
        assertNotNull(warriors);
        List<ColourEnum> cols = warriors.getColours();
        assertEquals(3, cols.size());
        Flag<MonsterSpell> banned = warriors.getForbiddenSpellFlags();
        assertTrue(banned.has(MonsterSpell.RSF_DARKNESS), "DARKNESS should be banned");
        assertTrue(banned.has(MonsterSpell.RSF_ARROW), "ARROW should be banned");

        // Demons: the sole mon-ban line resolves to a real monster race.
        PitProfile demons = byName(pits, "Demons");
        assertNotNull(demons);
        List<MonsterRace> forbidden = demons.getForbiddenMonsters();
        assertEquals(1, forbidden.size());

        // Jelly: multiple mon-base entries all resolve.
        PitProfile jelly = byName(pits, "Jelly");
        assertNotNull(jelly);
        List<MonsterBase> bases = jelly.getBases();
        assertEquals(4, bases.size());
    }

    // ---- Fixtures: the error paths ---------------------------------------

    /**
     * The fixture the error tests build on loads cleanly by itself — so a failure below is the
     * injected defect, not the fixture.
     */
    @Test
    void theFixtureRecordLoadsCleanly() throws Exception {
        String path = tempFile("good.txt", GOOD_RECORD + "\n");

        ParseResult<PitProfile> result = new PitReader().parseWithResults(path);

        PitProfile good = result.items().getFirst();
        assertEquals("Good pit", good.getName());
        assertEquals(PitRoomType.PIT_TYPE_PIT, good.getRoomType());
        // alloc:1:25 is rarity first, average depth second - the two are easy to transpose.
        int rarity = good.getRarity();
        int ave = good.getAve();
        int innateFreq = good.getFreqInnate();
        assertEquals(1, rarity);
        assertEquals(25, ave);
        // innate-freq:5 is stored as 100 / 5, as parse_pit_innate_freq does, not as written.
        assertEquals(20, innateFreq);
        List<ColourEnum> colours = good.getColours();
        assertEquals(List.of(ColourEnum.COLOUR_RED), colours);
        List<MonsterBase> bases = good.getBases();
        assertEquals(1, bases.size());
        List<MonsterRace> banned = good.getForbiddenMonsters();
        assertEquals(1, banned.size());
    }

    /**
     * An unknown {@code flags-req:} code. The codes are the bare tails of {@link MonsterRaceFlag}
     * constants, so the assembler re-attaches {@code RF_} before resolving; anything that does not
     * name a constant ends the load, as {@code PARSE_ERROR_INVALID_FLAG} does in C, and the first bad
     * code is the one named.
     */
    @Test
    void anUnknownRequiredFlagEndsTheLoadAtTheFirstBadCode() throws Exception {
        String badFlags = GOOD_RECORD.replace("name:Good pit", "name:Bad flags")
                .replace("flags-req:ANIMAL", "flags-req:NOT_A_FLAG | ALSO_NOT_A_FLAG");
        String path = tempFile("bad-flags.txt",
                badFlags + "\n" + GOOD_RECORD + "\n");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new PitReader().parseWithResults(path));

        assertTrue(e.getMessage().endsWith("an illegal monster race flag value: NOT_A_FLAG"), e.getMessage());
    }

    /**
     * {@code flags-ban:} resolves out of the same {@link MonsterRaceFlag} family and fails the same
     * way - worth pinning separately, since the two are separate loops in the assembler and only a
     * test tells you the second one reads {@code bannedFlags()} rather than {@code flags()}.
     */
    @Test
    void anUnknownBannedFlagEndsTheLoad() throws Exception {
        String badBan = GOOD_RECORD.replace("name:Good pit", "name:Bad flag ban")
                .replace("flags-ban:UNIQUE", "flags-ban:NOT_A_FLAG");
        String path = tempFile("bad-flag-ban.txt",
                badBan + "\n" + GOOD_RECORD + "\n");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new PitReader().parseWithResults(path));

        assertTrue(e.getMessage().endsWith("an illegal banned monster race flag value: NOT_A_FLAG"),
                e.getMessage());
    }

    /**
     * The spell codes take the {@code RSF_} prefix rather than {@code RF_}, and {@code spell-req:}
     * and {@code spell-ban:} are again separate loops over separate record fields. Each ends the
     * load on its own.
     */
    @Test
    void anUnknownSpellEndsTheLoadOnEitherSpellLine() throws Exception {
        String badReq = GOOD_RECORD.replace("name:Good pit", "name:Bad spell req")
                .replace("spell-req:BR_ACID", "spell-req:BR_NOTHING");
        String badBan = GOOD_RECORD.replace("name:Good pit", "name:Bad spell ban")
                .replace("spell-ban:BR_ELEC", "spell-ban:BR_NOTHING_ELSE");
        String reqPath = tempFile("bad-spell-req.txt", badReq + "\n" + GOOD_RECORD + "\n");
        String banPath = tempFile("bad-spell-ban.txt", badBan + "\n" + GOOD_RECORD + "\n");

        DataFileParseException req = assertThrows(DataFileParseException.class,
                () -> new PitReader().parseWithResults(reqPath));
        DataFileParseException ban = assertThrows(DataFileParseException.class,
                () -> new PitReader().parseWithResults(banPath));

        assertTrue(req.getMessage().endsWith("an illegal spell value: BR_NOTHING"), req.getMessage());
        assertTrue(ban.getMessage().endsWith("an illegal banned spell value: BR_NOTHING_ELSE"), ban.getMessage());
    }

    /**
     * {@code mon-base:} names are resolved against the loaded monster bases and {@code mon-ban:}
     * against the loaded monster races - different registries, and the reason pit loading has to run
     * after both {@code monster_base.txt} and {@code monster.txt}. They also part ways on a name that
     * resolves to nothing: {@code parse_pit_mon_base} returns {@code PARSE_ERROR_UNRECOGNISED_TVAL},
     * which ends the load, but {@code parse_pit_mon_ban} stores the {@code NULL} race that
     * {@code lookup_monster} gave it and the load goes on.
     */
    @Test
    void anUnresolvableMonBaseEndsTheLoadButAnUnresolvableMonBanLoadsAsNull() throws Exception {
        String badBase = GOOD_RECORD.replace("name:Good pit", "name:Bad base")
                .replace("mon-base:orc", "mon-base:hippogriff");
        String badBan = GOOD_RECORD.replace("name:Good pit", "name:Bad ban")
                .replace("mon-ban:Horned Reaper", "mon-ban:Norman the Unlikely");
        String basePath = tempFile("bad-base.txt", badBase + "\n" + GOOD_RECORD + "\n");
        String banPath = tempFile("bad-ban.txt", badBan + "\n" + GOOD_RECORD + "\n");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new PitReader().parseWithResults(basePath));
        ParseResult<PitProfile> result = new PitReader().parseWithResults(banPath);

        assertTrue(e.getMessage().endsWith("an illegal monster base value: hippogriff"), e.getMessage());
        assertEquals(List.of("Bad ban", "Good pit"), names(result));
        List<MonsterRace> banned = byName(result.items(), "Bad ban").getForbiddenMonsters();
        assertEquals(1, banned.size());
        assertNull(banned.getFirst());
    }

    /**
     * parse_pit_innate_freq rejects a percentage outside 1 to 100 and stores {@code 100 / pct}.
     * 0 and 101 end the load; 1, 4 and 100 are accepted and stored as 100, 25 and 1.
     */
    @Test
    void innateFreqIsRangeCheckedAndStoredAsHundredOverPercent() throws Exception {
        for (String bad : List.of("0", "101")) {
            String record = GOOD_RECORD.replace("innate-freq:5", "innate-freq:" + bad);
            String badPath = tempFile("freq-" + bad + ".txt", record + "\n");

            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> new PitReader().parseWithResults(badPath));

            assertTrue(e.getMessage().endsWith("an out of range innate frequency value: " + bad), e.getMessage());
        }
        String one = GOOD_RECORD.replace("name:Good pit", "name:One").replace("innate-freq:5", "innate-freq:1");
        String four = GOOD_RECORD.replace("name:Good pit", "name:Four").replace("innate-freq:5", "innate-freq:4");
        String hundred = GOOD_RECORD.replace("name:Good pit", "name:Hundred").replace("innate-freq:5", "innate-freq:100");
        String path = tempFile("freq-range.txt", one + "\n" + four + "\n" + hundred + "\n");

        ParseResult<PitProfile> result = new PitReader().parseWithResults(path);

        assertEquals(List.of("One", "Four", "Hundred"), names(result));
        int storedOne = result.items().get(0).getFreqInnate();
        int storedFour = result.items().get(1).getFreqInnate();
        int storedHundred = result.items().get(2).getFreqInnate();
        assertEquals(100, storedOne);
        assertEquals(25, storedFour);
        assertEquals(1, storedHundred);
    }

    /**
     * A number too large for an {@code int} is clamped to {@link Integer#MAX_VALUE} in the three
     * {@code uint} fields (accepted deviation, decided 261027: C keeps the low 32 bits), and the
     * clamped {@code innate-freq:} is far above 100, so it ends the load as out of range.
     */
    @Test
    void anOverflowingNumberIsClampedAndAnOverflowingInnateFreqIsOutOfRange() throws Exception {
        String hugeUints = GOOD_RECORD.replace("name:Good pit", "name:Huge")
                .replace("alloc:1:25", "alloc:99999999999:99999999999")
                .replace("obj-rarity:0", "obj-rarity:99999999999");
        String badFreq = GOOD_RECORD.replace("name:Good pit", "name:Huge freq")
                .replace("innate-freq:5", "innate-freq:99999999999");
        String path = tempFile("overflow.txt", hugeUints + "\n");
        String freqPath = tempFile("overflow-freq.txt", badFreq + "\n");

        ParseResult<PitProfile> result = new PitReader().parseWithResults(path);
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new PitReader().parseWithResults(freqPath));

        PitProfile pit = result.items().getFirst();
        int rarity = pit.getRarity();
        int ave = pit.getAve();
        int objectRarity = pit.getObjectRarity();
        assertEquals(Integer.MAX_VALUE, rarity);
        assertEquals(Integer.MAX_VALUE, ave);
        assertEquals(Integer.MAX_VALUE, objectRarity);
        assertTrue(e.getMessage().endsWith("an out of range innate frequency value: 99999999999"), e.getMessage());
    }

    /**
     * Every directive except {@code name:} is optional, and the grammar accepts them in any order —
     * C's parser does too. A record carrying nothing but {@code name:} loads as well; see
     * {@link #aRecordWithNoDirectivesLoadsAsInC}.
     */
    @Test
    void directivesAreOptionalAndUnordered() throws Exception {
        String reordered = String.join("\n",
                "name:Backwards",
                "spell-ban:BR_ELEC",
                "mon-base:orc",
                "alloc:2:30",
                "room:2");
        String path = tempFile("reordered.txt", reordered + "\n");

        ParseResult<PitProfile> result = new PitReader().parseWithResults(path);

        PitProfile pit = result.items().getFirst();
        assertEquals(PitRoomType.PIT_TYPE_NEST, pit.getRoomType());
        int rarity = pit.getRarity();
        int ave = pit.getAve();
        assertEquals(2, rarity);
        assertEquals(30, ave);
        // The omitted directives leave their neutral defaults rather than nulls.
        int objectRarity = pit.getObjectRarity();
        int innateFreq = pit.getFreqInnate();
        assertEquals(0, objectRarity);
        assertEquals(0, innateFreq);
        List<ColourEnum> colours = pit.getColours();
        assertTrue(colours.isEmpty());
    }

    /**
     * A {@code room:} digit outside 1..3 is deliberately <em>not</em> an error: it falls through to
     * {@link PitRoomType#PIT_TYPE_NONE}, the same value an absent {@code room:} leaves.
     */
    @Test
    void anUnrecognisedRoomDigitFallsBackToNoneRatherThanErroring() throws Exception {
        String oddRoom = GOOD_RECORD.replace("room:1", "room:9");
        String noRoom = GOOD_RECORD.replace("name:Good pit", "name:No room").replace("room:1\n", "");
        String path = tempFile("room-digits.txt",
                oddRoom + "\n" + noRoom + "\n");

        ParseResult<PitProfile> result = new PitReader().parseWithResults(path);

        assertEquals(PitRoomType.PIT_TYPE_NONE, result.items().getFirst().getRoomType());
        assertEquals(PitRoomType.PIT_TYPE_NONE, result.items().getLast().getRoomType());
    }

    /**
     * A record with a {@code name:} and nothing else is a whole pit in C, and the grammar now takes
     * it, so the file loads both pits.
     */
    @Test
    void aRecordWithNoDirectivesLoadsAsInC() throws IOException {
        String path = tempFile("name-only.txt",
                "name:Nothing but a name\n" + GOOD_RECORD + "\n");

        assertEquals(2, new PitReader().parseWithResults(path).items().size());
    }

    /**
     * {@code color_char_to_attr} answers {@code COLOUR_WHITE} for a letter that is not in
     * {@code color_table}, and {@code color_text_to_attr} does the same for a name that matches
     * none, so C never rejects a {@code color:} value. The lexer takes the whole line, so the
     * assembler's fallback to white is reachable from a file.
     */
    @Test
    void anUnknownColourCodeOrNameLoadsAsWhite() throws Exception {
        for (String value : List.of("q", "Q", "1", "nonsense", "Light Bleu")) {
            ParseResult<PitProfile> result = load("bad-colour.txt", "name:Bad", "color:" + value);

            assertEquals(List.of(ColourEnum.COLOUR_WHITE), result.items().getFirst().getColours(), value);
        }
    }

    /**
     * {@link PitReader#parse} is {@link PitReader#parseWithResults} unwrapped: the same pits, in the
     * same order.
     *
     * <p>Test parseReturnsTheSameItemsAsParseWithResults coded before 261228, reworded and made to
     * compare the names in order on 261228.
     */
    @Test
    void parseReturnsTheSameItemsAsParseWithResults() throws Exception {
        PitReader reader = new PitReader();

        List<String> viaResults = names(reader.parseWithResults(REAL_FILE));
        List<String> viaParse = reader.parse(REAL_FILE).stream().map(PitProfile::getName).toList();

        assertFalse(viaResults.isEmpty());
        assertEquals(viaResults, viaParse);
    }

    @Test
    void aMissingFileThrows() {
        assertThrows(IOException.class,
                () -> new PitReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    /**
     * {@code parse_pit_name} pushes each record on the head of a chain, so after three records the head
     * is the last one written. {@code finish_parse_pit} then walks that chain from the head with
     * {@code pit_idx} starting at {@code pit_max - 1} and counting down, so the last record lands in the
     * highest slot and the first in slot 0: {@code pit_info} is in file order. The reader hands back
     * that order, whatever the names or room types.
     *
     * <p>Test threeRecordsComeBackInFileOrderAsPitInfoHoldsThem coded on 261212, commented in full on
     * 261212.
     */
    @Test
    void threeRecordsComeBackInFileOrderAsPitInfoHoldsThem() throws Exception {
        ParseResult<PitProfile> result = load("three-records.txt",
                "name:Zulu\nroom:2",
                "name:Alpha\nroom:1",
                "name:Mike\nroom:3");

        assertEquals(List.of("Zulu", "Alpha", "Mike"), names(result));
        assertEquals(PitRoomType.PIT_TYPE_NEST, result.items().get(0).getRoomType());
        assertEquals(PitRoomType.PIT_TYPE_PIT, result.items().get(1).getRoomType());
        assertEquals(PitRoomType.PIT_TYPE_OTHER, result.items().get(2).getRoomType());
    }

    /**
     * C parses a line at a time and quits at the first refusal, so for a file whose first record has an
     * unknown flag and whose second has a syntax error ({@code alloc:} with one number) it names the
     * unknown flag on the earlier line. The reader parses the whole file before it assembles anything,
     * so the syntax error is the one thrown. Either way the load ends and nothing is returned; only
     * which line is named differs (accepted 261211, "syntax errors reported first").
     *
     * <p>Test aLaterSyntaxErrorIsThrownBeforeAnEarlierRefusedValue coded on 261212, commented in full
     * on 261212.
     */
    @Test
    void aLaterSyntaxErrorIsThrownBeforeAnEarlierRefusedValue() {
        assertThrows(ParseCancellationException.class, () -> load("syntax-later.txt",
                "name:Refused\nflags-req:NOT_A_FLAG",
                "name:Broken\nalloc:3"));
    }

    // ---- The reader against the upstream pit.txt -------------------------

    /**
     * Every record of the upstream {@code pit.txt}, worked out by hand from the file and from
     * {@code parse_pit_*} in {@code mon-init.c}, not read back from the Java parser. One row per record,
     * in file order, ';'-separated: name, room digit, alloc rarity, alloc level, obj-rarity,
     * {@code freq_innate} (100 / the innate-freq percentage, 0 when absent), flags-req, flags-ban,
     * spell-req, spell-ban, mon-base names, color letters, mon-ban names. The multi-value columns are
     * ','-separated.
     */
    private static final String[] UPSTREAM = {
            "Orc;1;1;25;0;0;;;;;orc;;",
            "Troll;1;1;45;0;0;;;;;troll;;",
            "Giant;1;1;65;0;0;;;;;giant;;",
            "Acid dragons;1;6;85;0;0;;;BR_ACID;BR_ELEC;dragon,ancient dragon;;",
            "Electric dragons;1;6;85;0;0;;;BR_ELEC;BR_ACID;dragon,ancient dragon;;",
            "Fire dragons;1;6;85;0;0;;;BR_FIRE;BR_COLD;dragon,ancient dragon;;",
            "Ice dragons;1;6;85;0;0;;;BR_COLD;BR_FIRE;dragon,ancient dragon;;",
            "Poison dragons;1;6;85;0;0;;;BR_POIS;BR_FIRE;dragon,ancient dragon;;",
            "Multi-hued dragons;1;6;85;0;0;;;BR_ACID,BR_ELEC,BR_FIRE,BR_COLD,BR_POIS;;dragon,ancient dragon;;",
            "Demons;1;1;105;0;0;;;;;major demon;;Horned Reaper",
            "Jelly;2;1;20;5;0;;;;;icky thing,jelly,mold,mushroom;;",
            "Animals;2;1;50;10;0;ANIMAL;;;;;;",
            "Undead;2;1;80;20;0;UNDEAD;;;;;;",
            "Ants;2;1;15;5;0;;KILL_BODY;;;ant;;",
            "Kobolds;1;1;15;0;0;;;;;kobold;;",
            "Creepy crawlies;2;1;20;5;0;;;;BLINK,CONF,SLOW;centipede,killer beetle,spider;;",
            "Minor demons;1;1;20;5;0;;;;S_DEMON;minor demon;;",
            "Spellcasters;1;1;20;0;0;;;MISSILE;;;;",
            "Archers;1;1;50;0;25;;;ARROW;;;;",
            "Naga;1;1;25;0;0;;;;;naga;;",
            "Thieves;1;1;25;0;0;;;;;person;b;",
            "Warriors;1;1;25;0;0;;;;DARKNESS,ARROW;person;u,s,M;",
            "Dark dwarves;1;1;40;0;0;;;;BRAIN_SMASH;humanoid;D,B,u,P,s,R;",
            "Eyes;1;1;30;5;0;;;;S_UNDEAD,S_KIN;eye;;",
            "Ogres;1;1;30;0;0;;;;;ogre;;",
            "Believers;1;1;35;0;0;;;HEAL;S_ANIMAL;person;;",
            "Serpents;2;1;40;5;0;;;;BA_POIS,BR_FIRE;snake,naga,hydra;;",
            "Lesser undead;2;1;40;10;0;;;;BO_NETH,TELE_AWAY;skeleton,zombie,wraith;;",
            "Wizards;1;1;45;0;0;;;CONF;;person;;",
            "Vampires;1;1;55;0;0;UNDEAD;;;;bat,vampire;;",
            "Hydra;2;1;60;8;0;;;;;hydra;;",
            "Golems;1;1;65;10;0;;DRAGON,UNDEAD,DEMON;;;golem;;",
            "Gold dragons;1;6;85;0;0;;;BR_SOUN;BR_SHAR;dragon,ancient dragon;;",
            "Ainur;1;1;90;0;0;;;;;ainu;;",
            "Insects;3;2;15;0;0;;;;;ant,centipede,dragon fly,insect,killer beetle;;",
            "Reptiles;3;1;20;0;0;;;;;naga,snake,reptile;;",
            "Cave dwellers;3;1;25;0;0;;;;;yeek,kobold,orc,troll,ogre;;",
            "Moria dwellers;3;8;30;0;0;;;;;orc,ogre,troll,giant;;",
            "Creatures of Earth;3;8;35;0;0;;;;;xorn;;",
            "Elemental creatures;3;1;40;0;0;;;;;elemental,vortex;;",
    };

    /**
     * The colour letters pit.txt uses, with the colour each names in {@code color_table} in
     * {@code z-color.c}: 'b' Blue, 'u' Umber, 's' Slate, 'M' Mustard, 'D' Light Dark, 'B' Light Blue,
     * 'P' Light Purple and 'R' Light Red.
     */
    private static final Map<String, ColourEnum> COLOUR_LETTERS = Map.of(
            "b", ColourEnum.COLOUR_BLUE,
            "u", ColourEnum.COLOUR_UMBER,
            "s", ColourEnum.COLOUR_SLATE,
            "M", ColourEnum.COLOUR_MUSTARD,
            "D", ColourEnum.COLOUR_LIGHT_DARK,
            "B", ColourEnum.COLOUR_LIGHT_BLUE,
            "P", ColourEnum.COLOUR_LIGHT_PURPLE,
            "R", ColourEnum.COLOUR_LIGHT_RED);

    private static List<String> split(String column) {
        return column.isEmpty() ? List.of() : List.of(column.split(","));
    }

    /**
     * Every field of every record, against {@link #UPSTREAM}. The profiles must also come back in file
     * order, which is {@code pit_info} order in C: {@code parse_pit_name} pushes each record on the head
     * of a chain and {@code finish_parse_pit} fills the array downward from the end, so slot 0 is the
     * first record. The room digit is C's {@code room_type} and {@link PitRoomType} is declared in the
     * same order, so the digit is the ordinal. Inside each profile the bases, colours and forbidden
     * monsters are the reverse of the file, because each entry is pushed on the head of its list.
     */
    @Test
    void realFileMatchesTheUpstreamFileRecordForRecordInFileOrder() throws Exception {
        List<PitProfile> pits = new PitReader().parseWithResults(REAL_FILE).items();

        assertEquals(UPSTREAM.length, pits.size());
        for (int i = 0; i < UPSTREAM.length; i++) {
            String[] row = UPSTREAM[i].split(";", -1);
            assertEquals(13, row.length, "fixture row " + i);
            String label = "record " + i + " (" + row[0] + ")";
            PitProfile pit = pits.get(i);

            assertEquals(row[0], pit.getName(), label);
            assertEquals(PitRoomType.values()[Integer.parseInt(row[1])], pit.getRoomType(), label);
            int rarity = pit.getRarity();
            int ave = pit.getAve();
            int objectRarity = pit.getObjectRarity();
            int freqInnate = pit.getFreqInnate();
            assertEquals(Integer.parseInt(row[2]), rarity, label + " rarity");
            assertEquals(Integer.parseInt(row[3]), ave, label + " ave");
            assertEquals(Integer.parseInt(row[4]), objectRarity, label + " obj-rarity");
            assertEquals(Integer.parseInt(row[5]), freqInnate, label + " freq_innate");

            assertFlags(row[6], pit.getFlags(), "RF_", label + " flags-req");
            assertFlags(row[7], pit.getForbiddenFlags(), "RF_", label + " flags-ban");
            assertSpells(row[8], pit.getSpellsFlags(), label + " spell-req");
            assertSpells(row[9], pit.getForbiddenSpellFlags(), label + " spell-ban");

            List<MonsterBase> bases = pit.getBases();
            // The fixture columns list each profile's bases, colours and bans as the file writes them;
            // the profile holds them last-written first, so the expected lists are reversed.
            assertEquals(split(row[10]).reversed(), bases.stream().map(MonsterBase::getCodeName).toList(), label + " mon-base");
            List<ColourEnum> colours = pit.getColours();
            assertEquals(split(row[11]).reversed().stream().map(COLOUR_LETTERS::get).toList(), colours, label + " color");
            List<MonsterRace> banned = pit.getForbiddenMonsters();
            // monster.txt spells the race "horned reaper"; lookup_monster matches the file's "Horned Reaper"
            // to it ignoring case, so the comparison here does too.
            assertEquals(split(row[12]).reversed().stream().map(String::toLowerCase).toList(),
                    banned.stream().map(r -> r.getName().toLowerCase()).toList(), label + " mon-ban");
        }
    }

    private static void assertFlags(String column, Flag<MonsterRaceFlag> flags, String prefix, String label) {
        List<String> expected = split(column);
        assertEquals(expected.size(), flags.count(), label);
        for (String code : expected) {
            assertTrue(flags.has(MonsterRaceFlag.valueOf(prefix + code)), label + " " + code);
        }
    }

    private static void assertSpells(String column, Flag<MonsterSpell> flags, String label) {
        List<String> expected = split(column);
        assertEquals(expected.size(), flags.count(), label);
        for (String code : expected) {
            assertTrue(flags.has(MonsterSpell.valueOf("RSF_" + code)), label + " " + code);
        }
    }

    // ---- Where the directives meet: what C keeps, what it overwrites -----

    /**
     * Writes a file of the given records, one after another, and loads it.
     */
    private ParseResult<PitProfile> load(String name, String... records) throws IOException {
        String path = tempFile(name, String.join("\n", records) + "\n");
        return new PitReader().parseWithResults(path);
    }

    /**
     * {@code parse_pit_room}, {@code parse_pit_alloc}, {@code parse_pit_obj_rarity} and
     * {@code parse_pit_innate_freq} each assign their fields, so a second line replaces the first.
     */
    @Test
    void aRepeatedScalarDirectiveKeepsTheLastValue() throws Exception {
        ParseResult<PitProfile> result = load("repeat-scalars.txt", String.join("\n",
                "name:Twice",
                "room:1", "room:3",
                "alloc:1:2", "alloc:5:60",
                "obj-rarity:1", "obj-rarity:7",
                "innate-freq:10", "innate-freq:50"));

        PitProfile pit = result.items().getFirst();
        assertEquals(PitRoomType.PIT_TYPE_OTHER, pit.getRoomType());
        int rarity = pit.getRarity();
        int ave = pit.getAve();
        int objectRarity = pit.getObjectRarity();
        int freqInnate = pit.getFreqInnate();
        assertEquals(5, rarity);
        assertEquals(60, ave);
        assertEquals(7, objectRarity);
        assertEquals(2, freqInnate);
    }

    /**
     * {@code flags-req}, {@code flags-ban}, {@code spell-req} and {@code spell-ban} set bits in the
     * profile's bit set, and {@code mon-base}, {@code mon-ban} and {@code color} push onto a list, so a
     * repeated line adds to what is there. A flag named on two lines is one bit, not two.
     */
    @Test
    void aRepeatedListDirectiveAccumulates() throws Exception {
        ParseResult<PitProfile> result = load("repeat-lists.txt", String.join("\n",
                "name:Lists",
                "flags-req:ANIMAL", "flags-req:EVIL | ANIMAL",
                "flags-ban:UNIQUE", "flags-ban:UNDEAD",
                "spell-req:BR_ACID", "spell-req:BR_FIRE",
                "spell-ban:BR_COLD", "spell-ban:BR_POIS | BR_COLD",
                "mon-base:orc", "mon-base:troll",
                "mon-ban:Horned Reaper", "mon-ban:Grip, Farmer Maggot's Dog",
                "color:r", "color:g"));

        PitProfile pit = result.items().getFirst();
        Flag<MonsterRaceFlag> flags = pit.getFlags();
        Flag<MonsterRaceFlag> forbiddenFlags = pit.getForbiddenFlags();
        Flag<MonsterSpell> spells = pit.getSpellsFlags();
        Flag<MonsterSpell> forbiddenSpells = pit.getForbiddenSpellFlags();
        assertEquals(2, flags.count());
        assertEquals(2, forbiddenFlags.count());
        assertEquals(2, spells.count());
        assertEquals(2, forbiddenSpells.count());
        assertEquals(2, pit.getBases().size());
        assertEquals(2, pit.getForbiddenMonsters().size());
        assertEquals(List.of(ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_RED), pit.getColours());
    }

    /**
     * C pushes each base, colour and forbidden monster on the head of its list, so it holds them in
     * reverse file order, and the Java lists are built with {@code addFirst} to hold them the same
     * way (Stage 4 of {@code docs/Old Docs/Issue_Approach_Order.md}). {@code mon_pit_hook} only asks whether a
     * race matches some entry, so play never sees the order.
     */
    @Test
    void listsInsideAProfileAreInTheReverseOfFileOrderAsInC() throws Exception {
        ParseResult<PitProfile> result = load("list-order.txt", String.join("\n",
                "name:Order",
                "mon-base:orc", "mon-base:troll", "mon-base:giant",
                "color:r", "color:g", "color:b",
                "mon-ban:Horned Reaper", "mon-ban:Grip, Farmer Maggot's Dog"));

        List<MonsterBase> bases = result.items().getFirst().getBases();
        assertEquals(List.of("giant", "troll", "orc"), bases.stream().map(MonsterBase::getCodeName).toList());
        assertEquals(List.of(ColourEnum.COLOUR_BLUE, ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_RED),
                result.items().getFirst().getColours());
        List<MonsterRace> banned = result.items().getFirst().getForbiddenMonsters();
        assertEquals(List.of("grip, farmer maggot's dog", "horned reaper"),
                banned.stream().map(r -> r.getName().toLowerCase()).toList());
    }

    /**
     * {@code parse_pit_name} never looks for an existing record of the same name, so two records called
     * the same both load, in file order.
     */
    @Test
    void twoRecordsWithTheSameNameBothLoad() throws Exception {
        ParseResult<PitProfile> result = load("dup-names.txt",
                "name:Same\nalloc:1:10", "name:Same\nalloc:2:20");

        assertEquals(List.of("Same", "Same"), names(result));
        int first = result.items().get(0).getAve();
        int second = result.items().get(1).getAve();
        assertEquals(10, first);
        assertEquals(20, second);
    }

    /**
     * {@code lookup_monster} matches the exact name case-insensitively (and otherwise the first name
     * containing the text), so a {@code mon-ban:} in upper case bans the race {@code monster.txt}
     * spells in lower case.
     */
    @Test
    void aMonBanNameMatchesCaseInsensitivelyAsLookupMonsterDoes() throws Exception {
        ParseResult<PitProfile> result = load("ban-case.txt", "name:Case\nmon-ban:HORNED REAPER");

        List<MonsterRace> banned = result.items().getFirst().getForbiddenMonsters();
        assertEquals("horned reaper", banned.getFirst().getName());
    }

    /**
     * {@code lookup_monster_base} compares with {@code streq}, so {@code mon-base:Orc} names no base.
     * C stops the load with {@code PARSE_ERROR_UNRECOGNISED_TVAL}, and so does the port.
     */
    @Test
    void aMonBaseNameIsCaseSensitive() throws Exception {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("base-case.txt", "name:Case\nmon-base:Orc", GOOD_RECORD));

        assertTrue(e.getMessage().endsWith("an illegal monster base value: Orc"), e.getMessage());
    }

    // ---- The four flag lists, split as strtok splits them ----------------
    // parse_pit_flags_req, parse_pit_flags_ban, parse_pit_spell_req and parse_pit_spell_ban in
    // mon-init.c each split their value with strtok(s, " |"), and all four directives are ?str.

    /**
     * One of the four pit list directives: the directive text, the {@link PitProfile} field it fills,
     * how a bare code becomes its enum constant, and two codes that resolve.
     *
     * <p>Class PitList coded on 261120, commented in full on 261120.
     *
     * @param directive the directive, colon included
     * @param flags     the {@link PitProfile} getter for the flag set the directive fills
     * @param code      turns a bare code from the file into its enum constant
     * @param first     a code that resolves
     * @param second    another code that resolves
     */
    private record PitList(String directive, Function<PitProfile, Flag<?>> flags, Function<String, Enum<?>> code,
                           String first, String second) {
    }

    /**
     * The four list directives. The race flags take {@code RF_} and the spells {@code RSF_}, as the
     * assembler adds them.
     *
     * <p>Field PIT_LISTS coded on 261120, commented in full on 261120.
     */
    private static final List<PitList> PIT_LISTS = List.of(
            new PitList("flags-req:", PitProfile::getFlags, c -> MonsterRaceFlag.valueOf("RF_" + c), "ANIMAL", "EVIL"),
            new PitList("flags-ban:", PitProfile::getForbiddenFlags, c -> MonsterRaceFlag.valueOf("RF_" + c), "UNIQUE", "EVIL"),
            new PitList("spell-req:", PitProfile::getSpellsFlags, c -> MonsterSpell.valueOf("RSF_" + c), "BR_ACID", "BR_FIRE"),
            new PitList("spell-ban:", PitProfile::getForbiddenSpellFlags, c -> MonsterSpell.valueOf("RSF_" + c), "BR_ELEC",
                    "BR_COLD"));

    /**
     * Separators to put between two codes. Each is a run of blanks and bars, which C's {@code strtok}
     * collapses into one break.
     *
     * <p>Field LIST_SEPARATORS coded on 261120, commented in full on 261120.
     */
    private static final List<String> LIST_SEPARATORS = List.of(
            " ", "    ", "|", " |", "| ", " | ", " |  ", "  |  ", "||", " | | ", "| |", " |  | ");

    /**
     * Shapes that put a delimiter before or after one code, each with a {@code %s} for the code. C's
     * {@code strtok} skips a leading run and a trailing one, so every shape gives the one code.
     *
     * <p>Field EDGE_SHAPES coded on 261120, commented in full on 261120.
     */
    private static final List<String> EDGE_SHAPES = List.of(
            " %s", "| %s", " | | %s", "||%s", "%s ", "%s |", "%s | ", "%s||");

    /**
     * Values with no code in them: an empty value, which C's {@code ?str} lets through to a handler
     * that returns at once, and values of delimiters only, where {@code strtok} finds no code.
     *
     * <p>Field EMPTY_VALUES coded on 261120, commented in full on 261120.
     */
    private static final List<String> EMPTY_VALUES = List.of("", "|", "||", " | |", "|  |", " ");

    /**
     * Loads a {@code Listed} record holding the given list line and a {@code room:2} line after it,
     * followed by {@link #GOOD_RECORD}. The room type shows the list line's mode ended and the next
     * directive was read, and the second record shows the load went on past it.
     *
     * <p>Function withList coded on 261120, commented in full on 261120.
     *
     * @param file the temporary file's name
     * @param line the list line, directive included
     * @return the {@code Listed} profile
     */
    private PitProfile withList(String file, String line) throws Exception {
        ParseResult<PitProfile> result = load(file, "name:Listed\n" + line + "\nroom:2", GOOD_RECORD);

        assertEquals(List.of("Listed", "Good pit"), names(result), "[" + line + "]");
        PitProfile pit = result.items().getFirst();
        assertEquals(PitRoomType.PIT_TYPE_NEST, pit.getRoomType(), "[" + line + "]");
        return pit;
    }

    /**
     * Checks that the list's flag set on {@code pit} holds exactly the given codes.
     *
     * <p>Function assertListHolds coded on 261120, commented in full on 261120.
     *
     * @param pit   the loaded profile
     * @param list  the directive whose field is read
     * @param codes the bare codes the field should hold, and no others
     * @param label the line under test, for the failure message
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void assertListHolds(PitProfile pit, PitList list, List<String> codes, String label)
            throws Exception {
        Flag flags = list.flags().apply(pit);
        assertEquals(codes.size(), flags.count(), label);
        for (String code : codes) {
            assertTrue(flags.has(list.code().apply(code)), label + " " + code);
        }
    }

    /**
     * C's {@code strtok(s, " |")} breaks on any run of blanks and bars, so {@code flags-req:ANIMAL EVIL},
     * {@code ANIMAL||EVIL} and {@code ANIMAL |  | EVIL} all give the same two codes, on every one of the
     * four list directives.
     *
     * <p>Test anyRunOfBlanksAndBarsSeparatesEveryPitListAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesEveryPitListAsInC() throws Exception {
        int n = 0;
        for (PitList list : PIT_LISTS) {
            for (String sep : LIST_SEPARATORS) {
                String line = list.directive() + list.first() + sep + list.second();
                assertListHolds(withList("list-sep-" + n++ + ".txt", line), list,
                        List.of(list.first(), list.second()), "[" + line + "]");
            }
        }
    }

    /**
     * C's {@code strtok} skips a run of delimiters before the first code and after the last, so
     * {@code flags-req: ANIMAL}, {@code spell-ban:| BR_ELEC} and {@code flags-ban:UNIQUE |} each give
     * one code.
     *
     * <p>Test aLeadingOrTrailingDelimiterOnEveryPitListLoadsAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void aLeadingOrTrailingDelimiterOnEveryPitListLoadsAsInC() throws Exception {
        int n = 0;
        for (PitList list : PIT_LISTS) {
            for (String shape : EDGE_SHAPES) {
                String line = list.directive() + shape.formatted(list.first());
                assertListHolds(withList("list-edge-" + n++ + ".txt", line), list, List.of(list.first()),
                        "[" + line + "]");
            }
        }
    }

    /**
     * All four directives are {@code ?str} in C, so a bare {@code flags-req:} loads, and the handler
     * returns at once because {@code parser_hasval} is false. A value of delimiters only
     * ({@code |}, {@code ||}, {@code  | |}, a lone blank) reaches the handler, and {@code strtok}
     * finds no code in it. Either way the record loads with nothing from that line.
     *
     * <p>Test aBareOrDelimiterOnlyPitListLoadsEmptyAsInC coded on 261120, commented in full on 261120.
     */
    @Test
    void aBareOrDelimiterOnlyPitListLoadsEmptyAsInC() throws Exception {
        int n = 0;
        for (PitList list : PIT_LISTS) {
            for (String value : EMPTY_VALUES) {
                String line = list.directive() + value;
                assertListHolds(withList("list-empty-" + n++ + ".txt", line), list, List.of(), "[" + line + "]");
            }
        }
    }

    /**
     * C reads a last line that has no final newline, so a list line at the very end of the file gives
     * the same answer as the same line followed by a newline: one code whether the line ends on the
     * code, on a trailing bar or after a leading one; two codes split by a blank; and nothing for a
     * bar alone or a bare directive.
     *
     * <p>Test aPitListLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in full on 261120.
     */
    @Test
    void aPitListLineWithNoFinalNewlineLoadsAsInC() throws Exception {
        int n = 0;
        for (PitList list : PIT_LISTS) {
            Map<String, List<String>> shapes = new java.util.LinkedHashMap<>();
            shapes.put(list.first(), List.of(list.first()));
            shapes.put(list.first() + " |", List.of(list.first()));
            shapes.put("| " + list.first(), List.of(list.first()));
            shapes.put(list.first() + " " + list.second(), List.of(list.first(), list.second()));
            shapes.put("|", List.of());
            shapes.put("", List.of());
            for (Map.Entry<String, List<String>> shape : shapes.entrySet()) {
                String line = list.directive() + shape.getKey();
                String path = tempFile("list-last-" + n++ + ".txt", "name:Last\n" + line);

                ParseResult<PitProfile> result = new PitReader().parseWithResults(path);

                assertEquals(List.of("Last"), names(result), "[" + line + "]");
                assertListHolds(result.items().getFirst(), list, shape.getValue(), "[" + line + " last line]");
            }
        }
    }

    // ---- Where the grammar is stricter than C ----------------------------
    // Each of these loads in C. They are pinned so the difference is on record; see docs/grammar_issues.md.

    /**
     * {@code strtok(flags, " |")} skips a trailing separator, so {@code flags-req:ANIMAL } loads the
     * one flag.
     */
    @Test
    void aTrailingBlankAfterAFlagListIsIgnoredAsInC() throws Exception {
        ParseResult<PitProfile> result = load("trailing-blank-flags.txt", "name:Padded\nflags-req:ANIMAL \n");

        Flag<MonsterRaceFlag> flags = result.items().getFirst().getFlags();
        assertEquals(1, flags.count());
    }

    /**
     * {@code parse_pit_color} takes a colour name longer than one character through
     * {@code color_text_to_attr}, which matches {@code color_table} names case-insensitively
     * ({@code my_stricmp}). A one-character value goes through {@code color_char_to_attr}, which is
     * case-sensitive: {@code w} is White but {@code W} is Light Slate.
     */
    @Test
    void aColourNameIsMatchedCaseInsensitivelyAndACodeCaseSensitively() throws Exception {
        Map<String, ColourEnum> expected = new java.util.LinkedHashMap<>();
        expected.put("Red", ColourEnum.COLOUR_RED);
        expected.put("red", ColourEnum.COLOUR_RED);
        expected.put("RED", ColourEnum.COLOUR_RED);
        expected.put("Light Blue", ColourEnum.COLOUR_LIGHT_BLUE);
        expected.put("light blue", ColourEnum.COLOUR_LIGHT_BLUE);
        expected.put("Deep Light Blue", ColourEnum.COLOUR_DEEP_LIGHT_BLUE);
        expected.put("w", ColourEnum.COLOUR_WHITE);
        expected.put("W", ColourEnum.COLOUR_LIGHT_SLATE);
        for (Map.Entry<String, ColourEnum> e : expected.entrySet()) {
            ParseResult<PitProfile> result = load("colour-name.txt", "name:Named", "color:" + e.getKey());

            assertEquals(List.of(e.getValue()), result.items().getFirst().getColours(), e.getKey());
        }
    }

    /**
     * {@code parse_pit_color} reads the value with {@code parser_getsym}, which skips no blanks, so a
     * value of one blank goes to {@code color_char_to_attr}, which answers {@code COLOUR_DARK} for
     * {@code ' '}. A blank is not an empty value.
     */
    @Test
    void aColourOfOnlyABlankIsDarkAsInC() throws Exception {
        ParseResult<PitProfile> result = load("colour-blank.txt", "name:Blank", "color: ");

        assertEquals(List.of(ColourEnum.COLOUR_DARK), result.items().getFirst().getColours());
    }

    /**
     * {@code parse_pit_color} reads the colour as a {@code sym}, which {@code parser_parse} cuts at
     * the next {@code ':'} with {@code strtok}, skipping colons in front of it and ignoring anything
     * after the last field. So {@code color:r:junk} and {@code color::r} are both red in C.
     * {@code COLOUR_LINE} takes the rest of the line, so {@code PitAssembler} sees {@code r:junk} or
     * {@code :r}, an unknown name, and makes it white. Parked 2026-11-20 for a later release
     * ({@code docs/Parked.md}); this pin flips when that work lands.
     *
     * <p>Function aColonAfterTheColourMakesItWhiteHereWhereCCutsTheValueThere coded on 261120,
     * commented in full on 261120.
     */
    @Test
    void aColonAfterTheColourMakesItWhiteHereWhereCCutsTheValueThere() throws Exception {
        for (String value : List.of("r:junk", ":r")) {
            ParseResult<PitProfile> result = load("colour-colon.txt", "name:Colon", "color:" + value);

            assertEquals(List.of(ColourEnum.COLOUR_WHITE), result.items().getFirst().getColours(), value);
        }
    }

    /**
     * {@code room}, {@code alloc} and {@code obj-rarity} are {@code uint} in {@code init_parse_pit}, and
     * {@code parser_parse} refuses a token that starts with '-'. The lexer takes a leading minus, and
     * the assembler stops the load on it, in each of the four fields.
     */
    @Test
    void aNegativeUnsignedValueStopsTheLoad() {
        for (String line : List.of("room:-1", "alloc:-2:3", "alloc:2:-3", "obj-rarity:-4")) {
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> load("negative.txt", "name:Negative\n" + line), line);

            assertTrue(e.getMessage().startsWith("Pit record starting at line: 1 of file: "), e.getMessage());
        }
    }

    /**
     * The line a refused record is reported at is the line of its own {@code name:}, not the first line
     * of the file and not the line of the bad directive. The refused record here is the second, its
     * {@code name:} is on line 4 after a blank line, and its bad {@code room:} is on line 5.
     *
     * <p>Test aRefusedRecordIsReportedAtItsOwnNameLine coded on 261219, commented in full on 261219.
     */
    @Test
    void aRefusedRecordIsReportedAtItsOwnNameLine() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("name-line.txt", "name:Good", "room:1", "", "name:Bad", "room:-1"));

        assertTrue(e.getMessage().startsWith("Pit record starting at line: 4 of file: "), e.getMessage());
    }

    /**
     * Pin for the accepted deviation "A blank between a directive's colon and its number is a lexer
     * error, where C skips it" in {@code docs/Accepted_Deviations.md}. {@code parser_parse} cuts the
     * field at the next ':' and reads it with {@code strtoul} or {@code strtol}, both of which skip
     * leading white space, so {@code room: 3} is 3 in C. None of the four number rules in
     * {@code PitLexer} has a rule for the blank, so the load stops. It goes red when a rule is given
     * one, which is the prompt to take the entry out.
     *
     * <p>Function aBlankBeforeANumberIsAHardErrorWhereCSkipsIt coded on 261112, commented in full on
     * 261112.
     */
    @Test
    void aBlankBeforeANumberIsAHardErrorWhereCSkipsIt() {
        for (String line : List.of("room: 3", "alloc: 1:25", "alloc:1: 25", "obj-rarity: 5", "innate-freq: 5")) {
            assertThrows(ParseCancellationException.class, () -> load("blank-before.txt", "name:Blank\n" + line), line);
        }
    }

    /**
     * Pin for the accepted deviation "Text after a number, or an extra ':' field, is an error, where
     * C ignores it", first shape: text on the number itself. {@code strtoul} and {@code strtol} stop
     * at the first character they cannot use, so {@code 5xyz} is 5 in C. The three {@code uint}
     * rules take the whole field up to a ':' or the line end, so they agree and the value loads.
     * {@code PIT_INTEGER} has no tail, so the {@code xyz} is left over and the load stops.
     *
     * <p>Function aTailOnAUintLoadsAsCDoesButOneOnInnateFreqIsAHardError coded on 261112, commented
     * in full on 261112.
     */
    @Test
    void aTailOnAUintLoadsAsCDoesButOneOnInnateFreqIsAHardError() throws Exception {
        ParseResult<PitProfile> result = load("uint-tail.txt",
                "name:Tail\nroom:2xyz\nalloc:3x:4y\nobj-rarity:5z");

        PitProfile pit = result.items().getFirst();
        int rarity = pit.getRarity();
        int ave = pit.getAve();
        int objectRarity = pit.getObjectRarity();
        assertEquals(PitRoomType.PIT_TYPE_NEST, pit.getRoomType());
        assertEquals(3, rarity);
        assertEquals(4, ave);
        assertEquals(5, objectRarity);
        assertThrows(ParseCancellationException.class,
                () -> load("freq-tail.txt", "name:Tail\ninnate-freq:5xyz"));
    }

    /**
     * Pin for the second shape of the same deviation: a ':' after the last field. {@code parser_parse}
     * drops anything left on the line once the last registered field is read, so {@code room:3:x}
     * is 3 and {@code alloc:1:2:3} is 1 and 2 in C. Here the {@code UINT} tail stops at the ':', which
     * has no rule in that mode (after {@code alloc:}, it is read as one more field), so the load
     * stops.
     *
     * <p>Function anExtraColonFieldIsAHardErrorWhereCIgnoresIt coded on 261112, commented in full on
     * 261112.
     */
    @Test
    void anExtraColonFieldIsAHardErrorWhereCIgnoresIt() {
        for (String line : List.of("room:3:x", "alloc:1:2:3", "obj-rarity:5:x", "innate-freq:5:x")) {
            assertThrows(ParseCancellationException.class, () -> load("extra-colon.txt", "name:Colon\n" + line), line);
        }
    }

    /**
     * A blank or tab after the last digit is not part of the deviation: C reads the number and the
     * blank is dropped, and so does the lexer, through the {@code UINT} tail or, for
     * {@code innate-freq:}, the end-of-line rule. Pinned so a change that fixes the two entries above
     * cannot start refusing the trailing blanks that shipped files do carry.
     *
     * <p>Function aTrailingBlankAfterANumberLoadsAsInC coded on 261112, commented in full on 261112.
     */
    @Test
    void aTrailingBlankAfterANumberLoadsAsInC() throws Exception {
        ParseResult<PitProfile> result = load("number-blank.txt",
                "name:Blank\nroom:2 \nalloc:3 :4\t\nobj-rarity:5 \ninnate-freq:5 ");

        PitProfile pit = result.items().getFirst();
        int rarity = pit.getRarity();
        int ave = pit.getAve();
        int objectRarity = pit.getObjectRarity();
        int freqInnate = pit.getFreqInnate();
        assertEquals(PitRoomType.PIT_TYPE_NEST, pit.getRoomType());
        assertEquals(3, rarity);
        assertEquals(4, ave);
        assertEquals(5, objectRarity);
        assertEquals(20, freqInnate);
    }

    /**
     * {@code finish_parse_pit} copes with a chain of no records ({@code pit_max} becomes 1 and
     * {@code pit_info} holds the blank slot), so an empty file loads, and the grammar now takes it.
     */
    @Test
    void aFileWithNoRecordsLoadsNothingAsInC() throws IOException {
        String path = tempFile("no-records.txt", "");

        assertEquals(0, new PitReader().parseWithResults(path).items().size());
    }

    // ---- Hard errors, which C also treats as fatal -----------------------

    /**
     * A directive before the first {@code name:} has no record to fill. C's handlers return
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER}; the grammar has no rule that starts with anything but
     * {@code name:}.
     */
    @Test
    void aDirectiveBeforeAnyNameIsAHardError() throws IOException {
        String path = tempFile("no-header.txt", "room:1\n" + GOOD_RECORD + "\n");

        assertThrows(ParseCancellationException.class, () -> new PitReader().parseWithResults(path));

    }

    /**
     * {@code name str name} is not optional, so C refuses a {@code name:} line with nothing after it
     * ({@code PARSE_ERROR_MISSING_FIELD}); so does the grammar.
     */
    @Test
    void aNameLineWithNoNameIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("empty-name.txt", "name:\nroom:1"));

    }

    /**
     * {@code alloc uint rarity uint level} needs both fields; with one, C returns
     * {@code PARSE_ERROR_MISSING_FIELD}.
     */
    @Test
    void anAllocLineWithOneNumberIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("alloc-one.txt", "name:One\nalloc:3"));

    }

    /**
     * {@code grab_flag} compares with {@code streq} against the upper-case names in
     * {@code r_info_flags}, so a lower-case code names no flag and C stops the load with
     * {@code PARSE_ERROR_INVALID_FLAG}. The lexer's flag alphabet is upper case, so the file fails
     * closed here.
     */
    @Test
    void aLowerCaseFlagCodeIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("lower-flag.txt", "name:Lower\nflags-req:animal"));

    }

    /**
     * {@code parser_parse} skips blank lines and lines starting with '#' wherever they fall, and a file
     * with no final newline or with Windows line ends is read like any other.
     */
    @Test
    void blankLinesCommentsCrlfAndNoFinalNewlineAreAllRead() throws Exception {
        String text = "# header\r\n\r\n\r\n# note\r\nname:Plain\r\n\r\nroom:2\r\n# tail\r\nalloc:3:4";

        ParseResult<PitProfile> result = new PitReader().parseWithResults(tempFile("layout.txt", text));

        assertEquals(List.of("Plain"), names(result));
        assertEquals(PitRoomType.PIT_TYPE_NEST, result.items().getFirst().getRoomType());
        int ave = result.items().getFirst().getAve();
        assertEquals(4, ave);
    }

    // ---- The uint fields as C's strtoul reads them (base 0) ----------------

    /**
     * Load one record holding the single directive line {@code line} and return its profile.
     */
    private PitProfile loadOne(String line) throws Exception {
        return new PitReader().parseWithResults(tempFile("uint.txt", "name:x\n" + line + "\n"))
                .items().getFirst();
    }

    /**
     * {@code room:} is stored as the enum, so the reading shows through which of 1, 2 and 3 it
     * gives: {@code 0x2} and {@code 02} are 2, {@code +3} and {@code 3} followed by a blank are 3,
     * {@code 2abc} is 2, {@code 010} is 8 and {@code 08} is 0, both of which are no room type.
     *
     * <p>Test roomIsReadAsStrtoulReadsIt coded on 261112, commented in full on 261112.
     */
    @ParameterizedTest(name = "room:[{0}] is {1}")
    @CsvSource({
            "1,PIT_TYPE_PIT", "0x1,PIT_TYPE_PIT", "2,PIT_TYPE_NEST", "0x2,PIT_TYPE_NEST",
            "02,PIT_TYPE_NEST", "2abc,PIT_TYPE_NEST", "3,PIT_TYPE_OTHER", "+3,PIT_TYPE_OTHER",
            "'3 ',PIT_TYPE_OTHER", "010,PIT_TYPE_NONE", "08,PIT_TYPE_NONE", "0x,PIT_TYPE_NONE"
    })
    void roomIsReadAsStrtoulReadsIt(String text, PitRoomType expected) throws Exception {
        assertEquals(expected, loadOne("room:" + text).getRoomType());
    }

    /**
     * The numeric directives read like {@code type:} in {@code pain.txt}: base 0, a leading
     * {@code +} allowed, text after the digits ignored. {@code alloc:} is checked in both halves
     * (C reads the rarity first and the level second), and {@code obj-rarity:} on its own.
     *
     * <p>Test theNumbersAreReadAsStrtoulReadsThem coded on 261112, commented in full on 261112.
     */
    @ParameterizedTest(name = "[{0}] is {1}")
    @CsvSource({
            "0,0", "5,5", "010,8", "08,0", "0x10,16", "0X1f,31", "0x,0", "0xg,0",
            "+5,5", "5abc,5", "'5 ',5"
    })
    void theNumbersAreReadAsStrtoulReadsThem(String text, int expected) throws Exception {
        int rarity = loadOne("alloc:" + text + ":7").getRarity();
        int depth = loadOne("alloc:7:" + text).getAve();
        int objRarity = loadOne("obj-rarity:" + text).getObjectRarity();

        assertEquals(expected, rarity, "alloc: rarity");
        assertEquals(expected, depth, "alloc: level");
        assertEquals(expected, objRarity, "obj-rarity:");
    }

    /**
     * A leading {@code -} (even {@code -0}) or no digit for {@code strtoul} to read ({@code ff},
     * {@code abc}) ends the load, in {@code room:}, both halves of {@code alloc:} and
     * {@code obj-rarity:}.
     *
     * <p>Test aNumberStrtoulRefusesEndsTheLoad coded on 261112, commented in full on 261112.
     */
    @ParameterizedTest(name = "[{0}] ends the load")
    @ValueSource(strings = {"-0", "-5", "ff", "abc"})
    void aNumberStrtoulRefusesEndsTheLoad(String text) {
        for (String line : List.of("room:" + text, "alloc:" + text + ":7", "alloc:7:" + text,
                "obj-rarity:" + text)) {
            assertThrows(DataFileParseException.class, () -> loadOne(line), line);
        }
    }

    /**
     * {@code +-5} has no digit after the first sign; the lexer refuses it before the assembler is
     * reached.
     *
     * <p>Test aDoubleSignedNumberIsRefusedByTheLexer coded on 261112, commented in full on 261112.
     */
    @Test
    void aDoubleSignedNumberIsRefusedByTheLexer() {
        for (String line : List.of("room:+-5", "alloc:+-5:7", "alloc:7:+-5", "obj-rarity:+-5")) {
            assertThrows(ParseCancellationException.class, () -> loadOne(line), line);
        }
    }

}
