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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.CaveProfile;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.RoomProfile;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.StreamerProfile;
import uk.co.jackoftradesltd.middle.cave.profiles.dungeon.TunnelProfile;
import uk.co.jackoftradesltd.middle.cave.roombuilders.RoomType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reader/assembly tests for {@link DungeonProfileReader}: {@code dungeon_profile.txt} text ->
 * {@code DungeonProfileLexer}/{@code DungeonProfileGrammar} -> {@code DungeonProfileParseRecord} ->
 * {@code DungeonProfileAssembler} (plus its three sub-assemblers) -> {@link CaveProfile}.
 *
 * <p>Assertions are on the assembled {@link CaveProfile}s rather than the intermediate DTOs, since
 * that is where the file stops being text: the sub-records become {@link TunnelProfile} /
 * {@link StreamerProfile} / {@link RoomProfile}, and a room name becomes a {@link RoomType} (the
 * port's stand-in for C's {@code room_builder} function pointer).
 *
 * <p>The happy path runs against the real shipped file. The error paths build one-defect fixtures in
 * a temp dir. Note which channel each defect lands on: the lexer's {@code INTEGER} token is an
 * optional sign, an optional {@code 0x}, a hexadecimal digit and any text up to the next {@code :},
 * so a field that cannot start a number ({@code x5}) is a <em>grammar</em> error, while one that
 * lexes but has no digit for {@code strtol} ({@code abc}) is an assembly one from {@code ParseUtils}.
 * {@code params:}, {@code tunnel:}, {@code streamer:}, {@code room:}, {@code min-level:} and
 * {@code alloc:} are read by {@code ParseUtils} in base 0, as {@code parser_getint} reads them, so a
 * value too big for {@code int} is clamped (the accepted deviation from C's wrap) and loads. The
 * assemblers stop the load, as {@code print_error} in {@code datafile.c} does, on an unknown profile
 * name and an unknown room name, which C quits on too. Each throws {@link DataFileParseException}
 * out of {@code parseWithResults}.
 *
 * @author Rowan Crowther
 */
class DungeonProfileReaderTest {

    /**
     * The real shipped data file, relative to the Gradle working directory (project root).
     */
    private static final String REAL_FILE = "lib/gamedata/dungeon_profile.txt";

    /**
     * The number of {@code name:} records in the real file.
     */
    private static final int EXPECTED_PROFILES = 9;

    @TempDir
    Path tempDir;

    private static CaveProfile byName(List<CaveProfile> profiles, String name) {
        return profiles.stream()
                .filter(p -> name.equals(p.getName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no profile named " + name));
    }

    /**
     * Loads {@code path} expecting the assembler to stop the load, and returns what it threw.
     */
    private static DataFileParseException loadAndStop(String path) {
        return assertThrows(DataFileParseException.class,
                () -> new DungeonProfileReader().parseWithResults(path));
    }

    /**
     * Asserts {@code s} is the all-zero streamer C's {@code mem_zalloc} leaves in a profile with no
     * {@code streamer:} line.
     */
    private static void assertAllZero(StreamerProfile s, String profile) {
        assertNotNull(s, profile + " has a streamer profile, as C's embedded str always exists");
        assertAll(profile + " streamer is C's zero-fill",
                () -> assertEquals(0, s.getDen()),
                () -> assertEquals(0, s.getRng()),
                () -> assertEquals(0, s.getMam()),
                () -> assertEquals(0, s.getMc()),
                () -> assertEquals(0, s.getQua()),
                () -> assertEquals(0, s.getQc()));
    }

    /**
     * Asserts {@code t} is the all-zero tunnel C's {@code mem_zalloc} leaves in a profile with no
     * {@code tunnel:} line.
     */
    private static void assertAllZero(TunnelProfile t, String profile) {
        assertNotNull(t, profile + " has a tunnel profile, as C's embedded tun always exists");
        assertAll(profile + " tunnel is C's zero-fill",
                () -> assertEquals(0, t.getRnd()),
                () -> assertEquals(0, t.getChg()),
                () -> assertEquals(0, t.getCon()),
                () -> assertEquals(0, t.getPen()),
                () -> assertEquals(0, t.getJct()));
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
    void theRealFileLoadsAllNineProfilesInFileOrder() throws IOException {
        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(REAL_FILE);

        List<CaveProfile> profiles = result.items();
        assertEquals(EXPECTED_PROFILES, profiles.size());

        // File order is preserved - the level generator walks these in order.
        assertEquals(
                List.of("town", "labyrinth", "cavern", "classic", "modified", "moria", "lair",
                        "gauntlet", "hard centre"),
                profiles.stream().map(CaveProfile::getName).toList());
    }

    /**
     * The town: the one profile whose directives are out of the usual order ({@code streamer:}
     * before {@code params:}), with no tunnel and no rooms at all.
     */
    @Test
    void townTakesItsDirectivesInAnyOrderAndHasNoTunnelOrRooms() throws IOException {
        CaveProfile town = byName(new DungeonProfileReader().parseWithResults(REAL_FILE).items(), "town");

        assertEquals(1, town.getBlockSize());
        assertEquals(0, town.getDunRooms());
        assertEquals(200, town.getDunUnusual());
        assertEquals(0, town.getMaxRarity());

        assertAllZero(town.getTun(), "town");
        assertNotNull(town.getStr(), "town's streamer: line precedes its params: line");
        assertEquals(1, town.getStr().getDen());
        assertEquals(1, town.getStr().getRng());
        assertEquals(0, town.getStr().getMam());

        assertTrue(town.getRoomProfiles().isEmpty());
        // alloc:-1 - reachable only by generate.c's hard-coded profile tests.
        assertEquals(-1, town.getAlloc());
        // No min-level: line, so the assembler's default stands.
        assertEquals(0, town.getMinLevel());
    }

    /**
     * The classic profile carries all four numeric directives, so it pins every field of
     * {@link TunnelProfile} and {@link StreamerProfile} against the file at once.
     */
    @Test
    void classicResolvesEveryDirective() throws IOException {
        CaveProfile classic = byName(new DungeonProfileReader().parseWithResults(REAL_FILE).items(), "classic");

        // params:11:50:200:2
        assertEquals(11, classic.getBlockSize());
        assertEquals(50, classic.getDunRooms());
        assertEquals(200, classic.getDunUnusual());
        assertEquals(2, classic.getMaxRarity());

        // tunnel:10:30:15:25:50
        TunnelProfile tunnel = classic.getTun();
        assertNotNull(tunnel);
        assertEquals(10, tunnel.getRnd());
        assertEquals(30, tunnel.getChg());
        assertEquals(15, tunnel.getCon());
        assertEquals(25, tunnel.getPen());
        assertEquals(50, tunnel.getJct());

        // streamer:5:2:3:90:2:40
        StreamerProfile streamer = classic.getStr();
        assertNotNull(streamer);
        assertEquals(5, streamer.getDen());
        assertEquals(2, streamer.getRng());
        assertEquals(3, streamer.getMam());
        assertEquals(90, streamer.getMc());
        assertEquals(2, streamer.getQua());
        assertEquals(40, streamer.getQc());

        assertEquals(90, classic.getAlloc());
        assertEquals(14, classic.getRoomProfiles().size());
    }

    /**
     * Every {@code room:} line in the file resolves to a {@link RoomType}. The assembler refuses an
     * unresolved name (see {@link #unknownRoomNameStopsTheLoadAsInC()}), so a clean load already
     * implies this; it is kept as the direct assertion that the enum's names agree with the data.
     */
    @Test
    void everyRoomNameInTheRealFileResolvesToARoomType() throws IOException {
        List<CaveProfile> profiles = new DungeonProfileReader().parseWithResults(REAL_FILE).items();

        for (CaveProfile profile : profiles) {
            for (RoomProfile room : profile.getRoomProfiles()) {
                assertNotNull(room.getRoomType(),
                        () -> "unresolved room name '" + room.getName() + "' in profile " + profile.getName());
            }
        }
    }

    /**
     * Rooms keep file order, and the fields of the two special cases are read across correctly: the
     * pit flag (a 0/1 int in the file, a bool in C, compared rather than parsed here) and the
     * staircase room's rarity 99, which exists to keep it out of the random draw.
     */
    @Test
    void classicRoomsKeepFileOrderAndNarrowTheirFieldsCorrectly() throws IOException {
        List<RoomProfile> rooms =
                byName(new DungeonProfileReader().parseWithResults(REAL_FILE).items(), "classic").getRoomProfiles();

        // room:Greater vault:0:44:66:35:0:0:100 - first in the file, so first here.
        RoomProfile greater = rooms.getFirst();
        assertEquals("Greater vault", greater.getName());
        assertEquals(RoomType.GREATER_VAULT, greater.getRoomType());
        assertEquals(0, greater.getRating());
        assertEquals(44, greater.getHeight());
        assertEquals(66, greater.getWidth());
        assertEquals(35, greater.getLevel());
        assertFalse(greater.isPit());
        assertEquals(0, greater.getRarity());
        assertEquals(100, greater.getCutoff());

        // room:monster pit:0:11:33:5:1:2:8 - the pit field is the only true in the profile.
        RoomProfile pit = rooms.get(1);
        assertEquals(RoomType.PIT, pit.getRoomType());
        assertTrue(pit.isPit(), "monster pit is the one room with pit set");

        // The three "room template" lines differ only by rating, and are ordered 1, 2, 3.
        List<RoomProfile> templates = rooms.stream()
                .filter(r -> r.getRoomType() == RoomType.TEMPLATE)
                .toList();
        assertEquals(List.of(1, 2, 3), templates.stream().map(RoomProfile::getRating).toList());

        // room:staircase room:0:3:3:1:0:99:0 - last, rarity 99 keeps it out of the random draw.
        RoomProfile staircase = rooms.getLast();
        assertEquals(RoomType.STAIRCASE, staircase.getRoomType());
        assertEquals(99, staircase.getRarity());
        assertEquals(0, staircase.getCutoff());
    }

    /**
     * {@code min-level:} is present on only four profiles; the rest fall back to 0.
     */
    @Test
    void minLevelIsReadWhenPresentAndDefaultsToZeroOtherwise() throws IOException {
        List<CaveProfile> profiles = new DungeonProfileReader().parseWithResults(REAL_FILE).items();

        assertEquals(15, byName(profiles, "cavern").getMinLevel());
        assertEquals(20, byName(profiles, "lair").getMinLevel());
        assertEquals(20, byName(profiles, "gauntlet").getMinLevel());
        assertEquals(50, byName(profiles, "hard centre").getMinLevel());

        assertEquals(0, byName(profiles, "classic").getMinLevel());
        assertEquals(0, byName(profiles, "modified").getMinLevel());
    }

    // ---- Fixtures: defaults and error paths -------------------------------

    /**
     * A profile with nothing but its {@code name:} and {@code alloc:} lines. C's
     * {@code parse_profile_name} makes the record with {@code mem_zalloc}, so the four
     * {@code params:} numbers and {@code min_level} are 0. The tunnel and the streamer are all zero,
     * as C's embedded {@code tun} and {@code str} are.
     */
    @Test
    void absentDirectivesReadAsZeroAsInC() throws IOException {
        String path = tempFile("bare.txt", String.join("\n",
                "name:town",
                "alloc:5",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        CaveProfile bare = result.items().getFirst();

        // No params: line - mem_zalloc's 0 in all four.
        assertEquals(0, bare.getBlockSize());
        assertEquals(0, bare.getDunRooms());
        assertEquals(0, bare.getDunUnusual());
        assertEquals(0, bare.getMaxRarity());

        assertAllZero(bare.getTun(), "bare");
        assertAllZero(bare.getStr(), "bare");
        assertTrue(bare.getRoomProfiles().isEmpty());
        assertEquals(0, bare.getMinLevel());
        assertEquals(5, bare.getAlloc());
    }

    /**
     * A repeated single-valued directive: the last one wins, mirroring C, where each callback simply
     * overwrites the field.
     */
    @Test
    void aRepeatedDirectiveIsOverwrittenByItsLastOccurrence() throws IOException {
        String path = tempFile("repeat.txt", String.join("\n",
                "name:classic",
                "alloc:1",
                "alloc:2",
                "params:1:0:200:0",
                "params:2:0:100:1",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        CaveProfile profile = result.items().getFirst();
        assertEquals(2, profile.getAlloc());
        assertEquals(2, profile.getBlockSize());
        assertEquals(100, profile.getDunUnusual());
    }

    /**
     * C: {@code parser_getint} on {@code params:99999999999} gives 99999999999 in a 64-bit
     * {@code long}, and the {@code int} field keeps the low 32 bits, 1215752191; the profile loads.
     * Here it loads too, with the value clamped to {@link Integer#MAX_VALUE} (the accepted
     * deviation), and no profile is dropped or reported.
     */
    @Test
    void anOverflowingParamsValueClampsWhereCWraps() throws IOException {
        String path = tempFile("overflow-params.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "params:99999999999:0:-99999999999:0",
                "alloc:1",
                "name:cavern",
                "alloc:1",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        assertEquals(List.of("town", "classic", "cavern"),
                result.items().stream().map(CaveProfile::getName).toList());
        CaveProfile classic = result.items().get(1);
        assertEquals(Integer.MAX_VALUE, classic.getBlockSize(), "C would hold 1215752191");
        assertEquals(Integer.MIN_VALUE, classic.getDunUnusual(), "C would hold -1215752191");
    }

    /**
     * The same for an overflowing {@code alloc:} or {@code min-level:} value, which the assembler
     * converts itself rather than through a sub-assembler.
     */
    @Test
    void anOverflowingAllocOrMinLevelClampsWhereCWraps() throws IOException {
        String path = tempFile("overflow-alloc.txt", String.join("\n",
                "name:classic",
                "alloc:99999999999",
                "name:modified",
                "min-level:99999999999",
                "alloc:-99999999999",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        assertEquals(2, result.items().size());
        assertEquals(Integer.MAX_VALUE, result.items().get(0).getAlloc(), "C would hold 1215752191");
        assertEquals(Integer.MAX_VALUE, result.items().get(1).getMinLevel(), "C would hold 1215752191");
        assertEquals(Integer.MIN_VALUE, result.items().get(1).getAlloc(), "C would hold -1215752191");
    }

    /**
     * C: {@code parser_getint} is {@code strtol(tok, &z, 0)}, so a leading {@code 0} means octal and
     * reading stops at the first digit that is not octal: {@code params:010:08:017:-010} is 8, 0, 15
     * and -8, {@code min-level:019} is 1 and {@code alloc:-0} is 0. {@code 08} is accepted because
     * the {@code 0} is a digit, so {@code z != tok}.
     */
    @Test
    void paramsMinLevelAndAllocAreReadInBase0AsInC() throws IOException {
        String path = tempFile("base0.txt", String.join("\n",
                "name:classic",
                "params:010:08:017:-010",
                "min-level:019",
                "alloc:-0",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        CaveProfile p = result.items().getFirst();
        assertEquals(8, p.getBlockSize());
        assertEquals(0, p.getDunRooms());
        assertEquals(15, p.getDunUnusual());
        assertEquals(-8, p.getMaxRarity());
        assertEquals(1, p.getMinLevel());
        assertEquals(0, p.getAlloc());
    }

    /**
     * C: an absent {@code alloc:} leaves the field at {@code mem_zalloc}'s 0, which the weighted pick
     * skips ({@code alloc <= 0}), so a modded {@code moria} with no {@code alloc:} line is never
     * chosen. The same here.
     */
    @Test
    void anAbsentAllocIsZeroAsInC() throws IOException {
        String path = tempFile("no-alloc.txt", String.join("\n",
                "name:moria",
                "params:1:50:250:2",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        assertEquals(0, result.items().getFirst().getAlloc());
    }

    /**
     * C: {@code parse_profile_name} compares with {@code streq}, which is exact, so a name with the
     * wrong case, a trailing space or an underscore for the space matches no builder and the load
     * quits on {@code PARSE_ERROR_NO_BUILDER_FOUND}, even after a good profile.
     */
    @ParameterizedTest
    @ValueSource(strings = {"Town", "CLASSIC", "classic ", "hard_centre", "hardcentre", "hard  centre"})
    void aNearMissProfileNameStopsTheLoadAfterAGoodProfile(String bad) throws IOException {
        String path = tempFile("near-miss-profile.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:" + bad,
                "alloc:1",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
    }

    /**
     * C: {@code parser_getint} reads {@code 99999999999} with {@code strtol} and no range check, so
     * the room loads with the low 32 bits as its level (1215752191). Here the value is clamped to
     * {@link Integer#MAX_VALUE} instead (the {@code ParseUtils} clamp, an accepted deviation), and
     * the room still loads: nothing is dropped and nothing is reported.
     */
    @Test
    void anOverflowingRoomFieldIsClampedAndTheRoomKept() throws IOException {
        String path = tempFile("overflow-room.txt", String.join("\n",
                "name:classic",
                "params:11:50:200:2",
                "alloc:90",
                "room:simple room:0:11:33:1:0:0:100",
                "room:large room:0:11:33:99999999999:0:1:15",
                "room:staircase room:0:3:3:1:0:99:0",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        List<RoomProfile> rooms = result.items().getFirst().getRoomProfiles();
        assertEquals(List.of("simple room", "large room", "staircase room"),
                rooms.stream().map(RoomProfile::getName).toList());
        assertEquals(Integer.MAX_VALUE, rooms.get(1).getLevel());
    }

    /**
     * C: {@code parse_profile_room} returns {@code PARSE_ERROR_NO_ROOM_FOUND} when the name matches
     * no entry in {@code room_builders[]}, and {@code print_error} in {@code datafile.c} quits. The
     * assembler throws, naming the room, the line and the file.
     */
    @Test
    void unknownRoomNameStopsTheLoadAsInC() throws IOException {
        String path = tempFile("unknown-room.txt", String.join("\n",
                "name:classic",
                "alloc:1",
                "room:no such room:0:11:33:1:0:0:100",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains("no such room"), e.getMessage());
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
        assertTrue(e.getMessage().contains(path), e.getMessage());
    }

    /**
     * {@code streq} is exact, so a room name with the wrong case or a trailing space misses too, and
     * a good room before it does not save the file.
     */
    @ParameterizedTest
    @ValueSource(strings = {"Simple room", "simple room ", "simple_room", "Greater Vault"})
    void aNearMissRoomNameStopsTheLoadAfterAGoodRoom(String bad) throws IOException {
        String path = tempFile("near-miss-room.txt", String.join("\n",
                "name:classic",
                "alloc:1",
                "room:simple room:0:11:33:1:0:0:100",
                "room:" + bad + ":0:11:33:1:0:0:100",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains("line: 4"), e.getMessage());
    }

    /**
     * A {@code name:} line with no directives after it is a whole profile in C, and the
     * {@code profile} rule now takes it, so it loads as one profile.
     */
    @Test
    void aProfileWithNoDirectivesLoadsAsInC() throws IOException {
        String path = tempFile("empty-profile.txt", "name:town\n");

        assertEquals(1, new DungeonProfileReader().parseWithResults(path).items().size());
    }

    /**
     * Comments and blank lines are dropped by the imported {@code CommentsAndEol} rules, so a file
     * padded with them assembles exactly as the bare one does.
     */
    @Test
    void commentsAndBlankLinesAreIgnored() throws IOException {
        String path = tempFile("commented.txt", String.join("\n",
                "# a leading comment",
                "",
                "",
                "## Town",
                "name:town",
                "# the streamer line comes first here",
                "streamer:1:1:0:0:0:0",
                "params:1:0:200:0",
                "alloc:-1",
                "",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        assertEquals(1, result.items().size());
        assertEquals("town", result.items().getFirst().getName());
        assertEquals(-1, result.items().getFirst().getAlloc());
    }

    /**
     * {@link Reader#parse} is {@link DungeonProfileReader#parseWithResults} unwrapped from its
     * {@link ParseResult}: the same items, in the same order.
     */
    @Test
    void parseReturnsTheSameItemsAsParseWithResults() throws IOException {
        DungeonProfileReader reader = new DungeonProfileReader();

        List<CaveProfile> viaParse = reader.parse(REAL_FILE);
        List<CaveProfile> viaResults = reader.parseWithResults(REAL_FILE).items();

        assertEquals(viaResults.size(), viaParse.size());
        assertEquals(viaResults.stream().map(CaveProfile::getName).toList(),
                viaParse.stream().map(CaveProfile::getName).toList());
    }

    @Test
    void aMissingFileThrows() {
        assertThrows(IOException.class,
                () -> new DungeonProfileReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    // ---- C-derived: the shipped file, profile by profile -------------------

    /**
     * Every profile of the shipped file against its directives in the C file's own
     * {@code dungeon_profile.txt}: {@code name}, {@code params}, {@code min-level} (0 when the line
     * is absent, as {@code mem_zalloc} leaves it) and {@code alloc}, and the number of
     * {@code room:} lines each carries (0, 0, 0, 14, 20, 12, 20, 0 and 0).
     */
    @Test
    void everyShippedProfileMatchesTheCFileLineForLine() throws IOException {
        List<CaveProfile> profiles = new DungeonProfileReader().parseWithResults(REAL_FILE).items();

        // block, rooms, unusual, rarity, min-level, alloc, room lines
        int[][] expected = {
                {1, 0, 200, 0, 0, -1, 0},      // town
                {1, 0, 200, 0, 0, -1, 0},      // labyrinth
                {1, 0, 200, 0, 15, 10, 0},     // cavern
                {11, 50, 200, 2, 0, 90, 14},   // classic
                {1, 50, 300, 2, 0, 97, 20},    // modified
                {1, 50, 250, 2, 0, -1, 12},    // moria
                {1, 50, 500, 2, 20, 1, 20},    // lair
                {1, 0, 200, 0, 20, 1, 0},      // gauntlet
                {1, 0, 200, 0, 50, 1, 0},      // hard centre
        };
        assertEquals(expected.length, profiles.size());
        for (int i = 0; i < expected.length; i++) {
            CaveProfile p = profiles.get(i);
            int[] e = expected[i];
            int index = i;
            assertEquals(e[0], p.getBlockSize(), () -> p.getName() + " block (index " + index + ")");
            assertEquals(e[1], p.getDunRooms(), () -> p.getName() + " rooms");
            assertEquals(e[2], p.getDunUnusual(), () -> p.getName() + " unusual");
            assertEquals(e[3], p.getMaxRarity(), () -> p.getName() + " rarity");
            assertEquals(e[4], p.getMinLevel(), () -> p.getName() + " min-level");
            assertEquals(e[5], p.getAlloc(), () -> p.getName() + " alloc");
            assertEquals(e[6], p.getRoomProfiles().size(), () -> p.getName() + " room count");
        }
    }

    /**
     * The tunnel and streamer lines of the three profiles that differ from {@code classic}: moria
     * has {@code jct} 30 where the others have 50, and the town has a streamer but no tunnel,
     * while labyrinth, cavern, gauntlet and hard centre have neither. Those four get C's all-zero
     * streamer and all-zero tunnel, as {@code mem_zalloc} leaves them.
     */
    @Test
    void tunnelAndStreamerLinesAreAttachedToTheRightProfiles() throws IOException {
        List<CaveProfile> profiles = new DungeonProfileReader().parseWithResults(REAL_FILE).items();

        assertEquals(30, byName(profiles, "moria").getTun().getJct());
        assertEquals(50, byName(profiles, "modified").getTun().getJct());
        assertEquals(50, byName(profiles, "lair").getTun().getJct());
        assertEquals(90, byName(profiles, "lair").getStr().getMc());

        for (String bare : List.of("labyrinth", "cavern", "gauntlet", "hard centre")) {
            assertAllZero(byName(profiles, bare).getTun(), bare);
            assertAllZero(byName(profiles, bare).getStr(), bare);
        }
    }

    /**
     * Rooms whose names hold spaces and parentheses, and the rarity/cutoff fields on the last room
     * of moria, are read from the right columns: {@code room:Greater vault (new):0:44:66:35:0:0:100}
     * and {@code room:monster pit:0:11:33:5:1:2:12}.
     */
    @Test
    void roomNamesWithSpacesAndParenthesesAreReadWhole() throws IOException {
        List<RoomProfile> rooms =
                byName(new DungeonProfileReader().parseWithResults(REAL_FILE).items(), "moria").getRoomProfiles();

        RoomProfile second = rooms.get(1);
        assertEquals("Greater vault (new)", second.getName());
        assertEquals(RoomType.NEW_GREATER_VAULT, second.getRoomType());
        assertEquals(100, second.getCutoff());

        RoomProfile pit = rooms.stream().filter(RoomProfile::isPit).findFirst().orElseThrow();
        assertEquals("monster pit", pit.getName());
        assertEquals(12, pit.getCutoff());
        assertEquals(2, pit.getRarity());

        assertEquals("moria room", rooms.get(rooms.size() - 2).getName());
    }

    // ---- Where the Java and C differ, pinned so a change is noticed --------

    /**
     * C: {@code r->pit = (parser_getint(p, "pit") == 1)}, and {@code parser_getint} is
     * {@code strtol} in base 0, so {@code pit:01} is 1 and the room is a pit. Java now parses the
     * value before comparing, so it agrees; this was a pinned difference until 261023, when the
     * text compare with {@code "1"} was replaced.
     */
    @Test
    void aPitWrittenWithALeadingZeroIsAPitAsInC() throws IOException {
        String path = tempFile("pit-01.txt", String.join("\n",
                "name:classic",
                "alloc:1",
                "room:monster pit:0:11:33:5:01:2:8",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        assertTrue(result.items().getFirst().getRoomProfiles().getFirst().isPit());
    }

    /**
     * C: {@code parse_profile_name} fails with {@code PARSE_ERROR_NO_BUILDER_FOUND} when the name
     * is not in {@code cave_builders[]}, and the load quits. The assembler throws, naming the
     * profile, the line and the file.
     */
    @Test
    void anUnknownProfileNameStopsTheLoadAsInC() throws IOException {
        String path = tempFile("unknown-profile.txt", String.join("\n",
                "name:no such profile",
                "alloc:1",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains("no such profile"), e.getMessage());
        assertTrue(e.getMessage().contains("line: 1"), e.getMessage());
        assertTrue(e.getMessage().contains(path), e.getMessage());
    }

    /**
     * C's {@code parse_profile_tunnel} does not quit on a {@code tunnel:} field past
     * {@code INT_MAX}: {@code parser.c} only refuses text with no digit, and the 64-bit
     * {@code strtol} result is cut to 32 bits, so {@code 99999999999} becomes 1215752191. Here it
     * is clamped to 2147483647 (accepted deviation, {@code ParseUtils}); either way the file loads.
     * This replaced a stop-the-load test on 261023, when {@code TunnelAssembler} moved off
     * {@code Integer.parseInt}.
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void anOverflowingTunnelFieldIsClampedWhereCWraps(int field) throws IOException {
        String[] values = {"10", "30", "15", "25", "50"};
        values[field] = "99999999999";
        String path = tempFile("overflow-tunnel.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "params:11:50:200:2",
                "tunnel:" + String.join(":", values),
                "alloc:90",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        TunnelProfile t = byName(result.items(), "classic").getTun();
        int[] got = {t.getRnd(), t.getChg(), t.getCon(), t.getPen(), t.getJct()};
        int[] expected = {10, 30, 15, 25, 50};
        expected[field] = Integer.MAX_VALUE;
        assertArrayEquals(expected, got);
    }

    /**
     * C's {@code parse_profile_streamer} does not quit on a {@code streamer:} field past
     * {@code INT_MAX}: {@code parser.c} only refuses text with no digit, and the 64-bit
     * {@code strtol} result is cut to 32 bits, so {@code 99999999999} becomes 1215752191. Here it
     * is clamped to 2147483647 (accepted deviation, {@code ParseUtils}); either way the file loads.
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5})
    void anOverflowingStreamerFieldIsClampedWhereCWraps(int field) throws IOException {
        String[] values = {"5", "2", "3", "90", "2", "40"};
        values[field] = "99999999999";
        String path = tempFile("overflow-streamer.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "params:11:50:200:2",
                "streamer:" + String.join(":", values),
                "alloc:90",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        StreamerProfile s = byName(result.items(), "classic").getStr();
        int[] got = {s.getDen(), s.getRng(), s.getMam(), s.getMc(), s.getQua(), s.getQc()};
        int[] expected = {5, 2, 3, 90, 2, 40};
        expected[field] = Integer.MAX_VALUE;
        assertArrayEquals(expected, got);
    }

    /**
     * C: a file with no profiles is accepted ({@code profile_max} 0). The grammar's {@code file}
     * rule takes it, so the result is an empty list.
     */
    @Test
    void aFileWithNoProfilesLoadsAnEmptyListAsInC() throws IOException {
        String path = tempFile("no-profiles.txt", "");

        assertEquals(0, new DungeonProfileReader().parseWithResults(path).items().size());
    }

    /**
     * C: every directive but {@code name:} needs a current record
     * ({@code PARSE_ERROR_MISSING_RECORD_HEADER}). The grammar agrees, as the profile rule starts
     * with {@code name}, so a leading {@code params:} loses the file.
     */
    @Test
    void aDirectiveBeforeAnyNameFailsClosedAsInC() throws IOException {
        String path = tempFile("headless.txt", String.join("\n",
                "params:1:0:200:0",
                "name:town",
                "alloc:-1",
                ""));

        assertThrows(ParseCancellationException.class, () -> new DungeonProfileReader().parseWithResults(path));

    }

    /**
     * C: {@code parser_getint} is {@code strtol} in base 0, which reads a {@code 0x} prefix as
     * hexadecimal after an optional sign, a leading {@code 0} as octal, a {@code 0} or {@code 0x}
     * with no digit of its base after it as 0, and stops at the first character it cannot use,
     * the rest of the field being ignored. Each loads here with the value C gives.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "alloc:0x10     | 16",
            "alloc:0X1f     | 31",
            "alloc:-0x10    | -16",
            "alloc:+0x10    | 16",
            "alloc:0x       | 0",
            "alloc:0xg      | 0",
            "alloc:0x1g     | 1",
            "alloc:010      | 8",
            "alloc:08       | 0",
            "alloc:5junk    | 5",
            "alloc:1e5      | 1",
            "alloc:5 # note | 5",
            "alloc:5 6      | 5"})
    void hexOctalAndTrailingTextLoadAsInC(String line, int expected) throws IOException {
        String path = tempFile("strtol.txt", String.join("\n",
                "name:town",
                line,
                ""));

        assertEquals(expected, new DungeonProfileReader().parseWithResults(path).items().getFirst().getAlloc(), line);
    }

    /**
     * C: every numeric field of every directive goes through {@code parser_getint}, so the
     * {@code strtol} reading reaches {@code params:}, {@code tunnel:}, {@code streamer:},
     * {@code room:} and {@code min-level:} too: {@code 0x10} is 16, {@code 5abc} is 5, {@code 010}
     * is 8, and a {@code room:} pit of {@code 0x1} or {@code 1z} is 1, so a pit.
     */
    @Test
    void hexAndTrailingTextReachEveryNumericField() throws IOException {
        String path = tempFile("strtol-fields.txt", String.join("\n",
                "name:classic",
                "params:0x10:5abc:010:+2",
                "tunnel:0x10:30:15:25:50",
                "streamer:5:2:3:90:2:0x28",
                "room:simple room:0x1:11:33:1:1z:1:100",
                "room:simple room:1:11:33:1:0x1:1:100",
                "min-level:0xA",
                ""));

        CaveProfile p = new DungeonProfileReader().parseWithResults(path).items().getFirst();

        assertAll(
                () -> assertEquals(16, p.getBlockSize()),
                () -> assertEquals(5, p.getDunRooms()),
                () -> assertEquals(8, p.getDunUnusual()),
                () -> assertEquals(2, p.getMaxRarity()),
                () -> assertEquals(16, p.getTun().getRnd()),
                () -> assertEquals(40, p.getStr().getQc()),
                () -> assertEquals(1, p.getRoomProfiles().get(0).getRating()),
                () -> assertTrue(p.getRoomProfiles().get(0).isPit(), "1z is 1"),
                () -> assertTrue(p.getRoomProfiles().get(1).isPit(), "0x1 is 1"),
                () -> assertEquals(10, p.getMinLevel()));
    }

    /**
     * C: a value with no digit for {@code strtol} to read is {@code PARSE_ERROR_NOT_NUMBER}, which
     * ends the load. Text starting with a hexadecimal letter lexes as an {@code INTEGER} here, so it
     * reaches {@code ParseUtils}, which ends the load with a {@link DataFileParseException}; text
     * starting with any other character is a lexer error. Both end the load as C does.
     */
    @Test
    void aValueWithNoDigitEndsTheLoadAsInC() throws IOException {
        for (String line : List.of("alloc:abc", "alloc:ff")) {
            String path = tempFile("hex-letters.txt", String.join("\n", "name:town", line, ""));
            assertThrows(DataFileParseException.class,
                    () -> new DungeonProfileReader().parseWithResults(path), line);
        }
        String path = tempFile("x5.txt", String.join("\n", "name:town", "alloc:x5", ""));
        assertThrows(ParseCancellationException.class,
                () -> new DungeonProfileReader().parseWithResults(path));
    }

    /**
     * C: a {@code params:} number with no digit for {@code strtol} to read is
     * {@code PARSE_ERROR_NOT_NUMBER}, which ends the load, whichever of the four it is. The
     * assembler ends it with a {@link DataFileParseException} naming the field, the text and the
     * profile's {@code name:} line.
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void aParamsFieldWithNoDigitEndsTheLoadAsInC(int field) throws IOException {
        String[] tokens = {"block size", "rooms", "unusual", "rarity"};
        String[] values = {"11", "50", "200", "2"};
        values[field] = "abc";
        String path = tempFile("params-no-digit.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "params:" + String.join(":", values),
                "alloc:90",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains(tokens[field]), e.getMessage());
        assertTrue(e.getMessage().contains("abc"), e.getMessage());
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
    }

    /**
     * C: a {@code min-level:} number with no digit for {@code strtol} to read is
     * {@code PARSE_ERROR_NOT_NUMBER} and ends the load, as an {@code alloc:} one does.
     */
    @Test
    void aMinLevelWithNoDigitEndsTheLoadAsInC() throws IOException {
        String path = tempFile("min-level-no-digit.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "min-level:abc",
                "alloc:90",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains("min level"), e.getMessage());
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
    }

    /**
     * C: an {@code alloc:} number with no digit for {@code strtol} to read is
     * {@code PARSE_ERROR_NOT_NUMBER} and ends the load. {@code DungeonProfileAssembler} reports it
     * at the profile's {@code name:} line (3 here), not the {@code alloc:} line (4): the one-line
     * difference from C that the class Javadoc records.
     */
    @Test
    void anAllocWithNoDigitIsReportedAtTheNameLine() throws IOException {
        String path = tempFile("alloc-no-digit.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "alloc:abc",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains("allocation"), e.getMessage());
        assertTrue(e.getMessage().contains("abc"), e.getMessage());
        assertTrue(e.getMessage().contains("line: 3"), e.getMessage());
    }

    /**
     * C: a {@code tunnel:} number with no digit for {@code strtol} to read is
     * {@code PARSE_ERROR_NOT_NUMBER}, whichever of the five it is, and the load quits. Unlike
     * {@code params:}, the fault is reported at the {@code tunnel:} line itself (5 here), because
     * {@code TunnelAssembler} uses the line its own record carries, not the profile's.
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void aTunnelFieldWithNoDigitIsReportedAtTheTunnelLine(int field) throws IOException {
        String[] tokens = {"random chance", "direction change chance", "conclude chance",
                "door at room entrance chance", "junction chance"};
        String[] values = {"30", "30", "15", "25", "50"};
        values[field] = "abc";
        String path = tempFile("tunnel-no-digit.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "params:11:50:200:2",
                "tunnel:" + String.join(":", values),
                "alloc:90",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains(tokens[field]), e.getMessage());
        assertTrue(e.getMessage().contains("line: 5"), e.getMessage());
    }

    /**
     * C: a {@code streamer:} number with no digit for {@code strtol} to read is
     * {@code PARSE_ERROR_NOT_NUMBER}, whichever of the six it is, and the load quits. The fault is
     * reported at the {@code streamer:} line (5 here), as {@code StreamerAssembler} uses the line
     * its own record carries.
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5})
    void aStreamerFieldWithNoDigitIsReportedAtTheStreamerLine(int field) throws IOException {
        String[] tokens = {"density", "range", "magma streamers per level", "magma treasure chance",
                "quartz streamers per level", "quartz treasure chance"};
        String[] values = {"5", "2", "3", "90", "2", "40"};
        values[field] = "abc";
        String path = tempFile("streamer-no-digit.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "params:11:50:200:2",
                "streamer:" + String.join(":", values),
                "alloc:90",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains(tokens[field]), e.getMessage());
        assertTrue(e.getMessage().contains("line: 5"), e.getMessage());
    }

    /**
     * C: a {@code room:} number with no digit for {@code strtol} to read is
     * {@code PARSE_ERROR_NOT_NUMBER}, whichever of the seven it is, and the load quits. The fault
     * is reported at the {@code room:} line (5 here), after the room name has been found.
     */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void aRoomFieldWithNoDigitIsReportedAtTheRoomLine(int field) throws IOException {
        String[] tokens = {"rating", "height", "width", "level", "pit", "rarity", "cutoff"};
        String[] values = {"0", "11", "33", "1", "0", "0", "100"};
        values[field] = "abc";
        String path = tempFile("room-no-digit.txt", String.join("\n",
                "name:town",
                "alloc:1",
                "name:classic",
                "params:11:50:200:2",
                "room:simple room:" + String.join(":", values),
                "alloc:90",
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains(tokens[field]), e.getMessage());
        assertTrue(e.getMessage().contains("line: 5"), e.getMessage());
    }

    /**
     * C stops at the first bad line in file order. The assembler stops at the first bad field in the
     * order it checks them (name, {@code params:}, {@code tunnel:}, {@code streamer:},
     * {@code room:}, {@code min-level:}, {@code alloc:}), whatever order the file wrote them in, so
     * each pair here is written the other way round and the later-in-file one is reported. The load
     * fails either way: this pins the one documented difference, which message comes first.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "tunnel:abc:30:15:25:50 | params:abc:0:200:0 | block size",
            "streamer:abc:2:3:90:2:40 | tunnel:abc:30:15:25:50 | random chance",
            "min-level:abc | streamer:abc:2:3:90:2:40 | density",
            "alloc:abc | min-level:abc | min level"})
    void twoBadFieldsReportTheOneTheAssemblerChecksFirst(String earlierInFile, String laterInFile,
                                                         String reported) throws IOException {
        String path = tempFile("two-faults.txt", String.join("\n",
                "name:classic",
                earlierInFile,
                laterInFile,
                ""));

        DataFileParseException e = loadAndStop(path);

        assertTrue(e.getMessage().contains(reported), e.getMessage());
    }

    /**
     * C: {@code parser_parse} reads one {@code :} field for {@code alloc:} and ignores anything
     * after it, so {@code alloc:5:junk} and {@code alloc:5:7} give 5. A further field is a lexer or
     * syntax error here and costs the whole file: the accepted "numbers in every data file"
     * deviation.
     */
    @ParameterizedTest
    @ValueSource(strings = {"alloc:5:junk", "alloc:5:7"})
    void aFurtherFieldAfterTheValueIsRefusedHereWhereCIgnoresIt(String line) throws IOException {
        String path = tempFile("further-field.txt", String.join("\n",
                "name:town",
                line,
                ""));

        assertThrows(ParseCancellationException.class,
                () -> new DungeonProfileReader().parseWithResults(path), line);
    }

    /**
     * C: the parser skips leading whitespace, so an indented {@code alloc:5} sets the weight to 5.
     * The {@code INDENT} rule in {@code CommentsAndEol} skips whitespace at column 0, so the line
     * loads as in C.
     */
    @Test
    void anIndentedAllocLineLoadsAsInC() throws IOException {
        String path = tempFile("indented.txt", String.join("\n",
                "name:town",
                "  alloc:5",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        assertEquals(5, result.items().getFirst().getAlloc());
    }

    /**
     * C: a {@code params:} line with a field missing is {@code PARSE_ERROR_MISSING_FIELD}, which is
     * fatal. The grammar agrees: three fields where four are needed is a syntax error.
     */
    @Test
    void aParamsLineWithAFieldMissingFailsClosedAsInC() throws IOException {
        String path = tempFile("short-params.txt", String.join("\n",
                "name:short",
                "params:1:0:200",
                ""));

        assertThrows(ParseCancellationException.class, () -> new DungeonProfileReader().parseWithResults(path));

    }

    /**
     * The profile order is the file's, not the order of the builder table: C prepends then fills the array from
     * the far end, so {@code cave_profiles[0]} is the first {@code name:} in the file.
     */
    @Test
    void profilesComeBackInFileOrderNotBuilderTableOrder() throws IOException {
        String path = tempFile("order.txt", String.join("\n",
                "name:cavern",
                "alloc:1",
                "name:town",
                "alloc:1",
                "name:classic",
                "alloc:1",
                ""));

        ParseResult<CaveProfile> result = new DungeonProfileReader().parseWithResults(path);

        assertEquals(List.of("cavern", "town", "classic"),
                result.items().stream().map(CaveProfile::getName).toList());
    }

    /**
     * C: {@code parse_profile_params}, {@code _tunnel}, {@code _streamer}, {@code _min_level} and
     * {@code _alloc} each return {@code PARSE_ERROR_MISSING_RECORD_HEADER} when no {@code name:}
     * has opened a record, and {@code parse_profile_room} reads {@code c->room_profiles} before it
     * tests {@code c}, so it crashes on the NULL record. Every one ends the load; here the
     * {@code profile} rule opens with {@code name}, so each is a syntax error and the whole file is
     * lost, a good profile after it included.
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "params:1:0:200:0",
            "tunnel:10:30:15:25:50",
            "streamer:5:2:3:90:2:40",
            "room:monster pit:0:11:33:5:1:2:12",
            "min-level:5",
            "alloc:10"})
    void everyDirectiveAheadOfTheFirstNameLosesTheFile(String directive) throws IOException {
        String path = tempFile("headless-each.txt", String.join("\n",
                directive,
                "name:town",
                "alloc:-1",
                ""));

        assertThrows(ParseCancellationException.class,
                () -> new DungeonProfileReader().parseWithResults(path), directive);
    }

    /**
     * C: {@code strtol} base 0 takes one leading {@code +} and then reads the digits by their
     * prefix, so {@code +5} is 5 and {@code +010} is octal 8, on every numeric field of every
     * directive. {@code parse_profile_room} sets {@code pit} when the value {@code == 1}, so
     * {@code +1} is a pit. The lexer's {@code INTEGER} takes an optional {@code +}, and
     * {@code ParseUtils} reads it as {@code strtol} does, so each loads as in C.
     */
    @Test
    void aLeadingPlusSignLoadsAsInC() throws IOException {
        String path = tempFile("plus.txt", String.join("\n",
                "name:classic",
                "params:+11:+50:+200:+2",
                "tunnel:+10:+30:+15:+25:+50",
                "streamer:+5:+2:+3:+90:+2:+40",
                "room:simple room:+1:+11:+33:+1:+1:+1:+100",
                "min-level:+3",
                "alloc:+010",
                ""));

        CaveProfile p = new DungeonProfileReader().parseWithResults(path).items().getFirst();
        RoomProfile room = p.getRoomProfiles().getFirst();

        assertAll(
                () -> assertEquals(11, p.getBlockSize()),
                () -> assertEquals(50, p.getDunRooms()),
                () -> assertEquals(200, p.getDunUnusual()),
                () -> assertEquals(2, p.getMaxRarity()),
                () -> assertEquals(10, p.getTun().getRnd()),
                () -> assertEquals(50, p.getTun().getJct()),
                () -> assertEquals(5, p.getStr().getDen()),
                () -> assertEquals(40, p.getStr().getQc()),
                () -> assertEquals(1, room.getRating()),
                () -> assertEquals(11, room.getHeight()),
                () -> assertEquals(33, room.getWidth()),
                () -> assertEquals(1, room.getLevel()),
                () -> assertTrue(room.isPit(), "+1 == 1, so a pit"),
                () -> assertEquals(1, room.getRarity()),
                () -> assertEquals(100, room.getCutoff()),
                () -> assertEquals(3, p.getMinLevel()),
                () -> assertEquals(8, p.getAlloc(), "+010 is octal after the sign"));
    }

    /**
     * C: {@code strtol} takes one sign and then needs a digit, so {@code +} alone, {@code ++5},
     * {@code +-5} and {@code -+5} convert nothing and end the load with
     * {@code PARSE_ERROR_NOT_NUMBER}. The lexer's {@code INTEGER} takes one sign then digits, so
     * each is a syntax error here and the load ends too.
     */
    @ParameterizedTest
    @ValueSource(strings = {"alloc:+", "alloc:++5", "alloc:+-5", "alloc:-+5"})
    void aSignWithNoDigitAfterItEndsTheLoadAsInC(String line) throws IOException {
        String path = tempFile("bad-sign.txt", String.join("\n",
                "name:town",
                line,
                ""));

        assertThrows(ParseCancellationException.class,
                () -> new DungeonProfileReader().parseWithResults(path), line);
    }

    /**
     * C: {@code strtol} skips leading blanks, so {@code alloc: 5} gives 5. A blank after the
     * directive is a lexer error here and costs the file: the accepted "numbers in every data
     * file" deviation.
     */
    @Test
    void aBlankBeforeAValueIsRefusedHereWhereCSkipsIt() throws IOException {
        String path = tempFile("blank.txt", String.join("\n",
                "name:town",
                "alloc: 5",
                ""));

        assertThrows(ParseCancellationException.class,
                () -> new DungeonProfileReader().parseWithResults(path));
    }

    /**
     * C: {@code strtol} reads a leading {@code -} on every numeric field, and nothing after
     * {@code parser_getint} range-checks {@code params:} or {@code min-level:}, so a negative value
     * is stored as it stands. The lexer takes {@code -} on any {@code INTEGER}, so the four
     * {@code params:} fields and {@code min-level:} load as negatives here too.
     */
    @Test
    void negativeParamsAndMinLevelLoadAsInC() throws IOException {
        String path = tempFile("negatives.txt", String.join("\n",
                "name:classic",
                "params:-1:-2:-3:-4",
                "min-level:-5",
                "alloc:-6",
                ""));

        CaveProfile profile = new DungeonProfileReader().parseWithResults(path).items().getFirst();

        assertAll(
                () -> assertEquals(-1, profile.getBlockSize()),
                () -> assertEquals(-2, profile.getDunRooms()),
                () -> assertEquals(-3, profile.getDunUnusual()),
                () -> assertEquals(-4, profile.getMaxRarity()),
                () -> assertEquals(-5, profile.getMinLevel()),
                () -> assertEquals(-6, profile.getAlloc()));
    }

    /**
     * C: a {@code room:} line is appended to the record opened by the latest {@code name:}, so the
     * rooms of two profiles never mix, and the same room name repeated within a profile keeps its
     * file order. The list is read profile by profile here, not pooled.
     */
    @Test
    void roomsStayWithTheProfileThatOpenedThemAndKeepFileOrder() throws IOException {
        String path = tempFile("two-profiles-rooms.txt", String.join("\n",
                "name:classic",
                "room:simple room:1:11:33:1:0:1:100",
                "room:simple room:2:11:33:1:0:1:100",
                "name:modified",
                "room:simple room:3:11:33:1:0:1:100",
                ""));

        List<CaveProfile> profiles = new DungeonProfileReader().parseWithResults(path).items();

        assertEquals(List.of(1, 2), profiles.get(0).getRoomProfiles().stream()
                .map(RoomProfile::getRating).toList());
        assertEquals(List.of(3), profiles.get(1).getRoomProfiles().stream()
                .map(RoomProfile::getRating).toList());
    }

    /**
     * C stops at the first bad line in file order, so an unknown {@code name:} on line 1 is the
     * error there even when a short {@code params:} follows. Here the whole file is parsed before
     * any record is assembled, so the later syntax error is the one that surfaces (the accepted
     * "syntax errors reported first" deviation). Either way the load ends with no result.
     */
    @Test
    void aLaterSyntaxErrorIsReportedBeforeAnEarlierUnknownProfileName() throws IOException {
        String path = tempFile("two-faults.txt", String.join("\n",
                "name:nosuchprofile",
                "params:1:0:200",
                ""));

        assertThrows(ParseCancellationException.class,
                () -> new DungeonProfileReader().parseWithResults(path));
    }
}
