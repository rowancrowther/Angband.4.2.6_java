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
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.uichannel.UIEntrySpec;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.globals.UIDataLoader;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;
import uk.co.jackoftradesltd.middle.cave.enums.RoomFlags;
import uk.co.jackoftradesltd.middle.cave.profiles.vault.Vault;
import uk.co.jackoftradesltd.middle.cave.roombuilders.RoomType;
import uk.co.jackoftradesltd.middle.game.gameengine.Core;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput test for {@link VaultReader}: file text -> {@code VaultLexer}/
 * {@code VaultGrammar} -> {@code VaultParseRecord} -> {@code VaultAssembler} -> {@link Vault}.
 *
 * <p>Expected values are taken from {@code lib/gamedata/vault.txt} itself and from the C parser it
 * ports, {@code init_parse_vault} in {@code generate.c}.
 *
 * @author Rowan Crowther
 */
class VaultReaderTest {

    private static final String REAL_FILE = "lib/gamedata/vault.txt";

    /**
     * The number of {@code name:} records in vault.txt.
     */
    private static final int EXPECTED_VAULTS = 162;

    /**
     * How many records carry a {@code flags:} line; all 35 carry {@code FEW_ENTRANCES}.
     */
    private static final int EXPECTED_FLAGGED = 35;

    /**
     * How many records declare {@code max-depth:0}, meaning "no maximum"; the other 33 declare a
     * real cap.
     */
    private static final int EXPECTED_UNCAPPED = 129;

    /**
     * A minimal well-formed record, the base the fixtures below edit one directive of, and the
     * clean neighbour in the error fixtures, which a bad record now takes down with it as in C.
     */
    private static final String GOOD_RECORD = String.join("\n",
            "name:Good vault",
            "type:Lesser vault",
            "rating:5",
            "rows:3",
            "columns:3",
            "min-depth:0",
            "max-depth:0",
            "D:###",
            "D:#.#",
            "D:###");

    @TempDir
    Path tempDir;

    /**
     * @param vaults the assembled vaults
     * @param name   the vault name to look for
     * @return the vault with that name
     * @throws java.util.NoSuchElementException if no vault has that name
     */
    private static Vault byName(List<Vault> vaults, String name) {
        return vaults.stream().filter(v -> v.getName().equals(name)).findFirst().orElseThrow();
    }

    /**
     * {@code max-depth:} is rewritten to the world's maximum depth when the file says 0, so the
     * assembler needs the game constants loaded.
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
    }

    /**
     * {@code GameConstants.init(CoreChannel)} populates the shared object-kind registries in place; reset them
     * to the empty baseline so this heavy load does not leak into order-sensitive suites (matching
     * {@code PitReaderTest}'s and {@code MonsterReaderTest}'s cleanup).
     */
    @AfterAll
    static void cleanup() {
        ObjectRegistry.reset();
    }

    /**
     * @return the names of the vaults that survived assembly, in the list's order (C's reverse file order)
     */
    private static List<String> names(ParseResult<Vault> result) {
        return result.items().stream().map(Vault::getName).toList();
    }

    /**
     * Writes {@code content} to a file in the temp dir and returns its absolute path.
     */
    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    @Test
    void parsesEveryVaultWithoutError() throws Exception {
        ParseResult<Vault> result = new VaultReader().parseWithResults(REAL_FILE);

        assertEquals(EXPECTED_VAULTS, result.items().size());
    }

    @Test
    void readsTheFirstVaultsFields() throws Exception {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        // C prepends each record (parse_vault_name), so the file's first vault is the tail.
        Vault round = vaults.getLast();
        assertEquals("Round", round.getName());
        assertEquals(RoomType.LESSER_VAULT, round.getType());
        assertEquals(5, round.getRating());
        assertEquals(12, round.getHeight());
        assertEquals(20, round.getWidth());
        assertEquals(0, round.getMinLevel());
        assertTrue(round.getFlags().isEmpty());
    }

    /**
     * C's {@code parse_vault_max_depth} turns a declared 0 into {@code z_info->max_depth}
     * ({@code generate.c}), so no assembled vault may keep a 0 maximum.
     *
     * <p>129 of the 162 records declare 0 and so come out at the world maximum; the other 33
     * declare a real cap and must keep it untouched.
     */
    @Test
    void rewritesAZeroMaxDepthToTheWorldMaximum() throws Exception {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        for (Vault vault : vaults) {
            assertNotEquals(0, vault.getMaxLevel(), vault.getName() + " kept a 0 maximum");
        }

        long atWorldMaximum = vaults.stream()
                .filter(v -> v.getMaxLevel() == GameConstants.getWorldMaxDepth())
                .count();
        assertEquals(EXPECTED_UNCAPPED, atWorldMaximum);

        Vault hatchery = byName(vaults, "Baby dragon hatchery -ES-");
        assertEquals(16, hatchery.getMaxLevel(), "a declared maximum must survive the rewrite");
        assertEquals(8, hatchery.getMinLevel());
    }

    /**
     * The layout is stored twice: as one line per row, and as the rows concatenated into the flat
     * string C keeps in {@code vault.text} and indexes as {@code text[y * wid + x]}. Both must agree
     * with the declared {@code rows:}/{@code columns:} - the port of the length check in
     * {@code parse_vault_d} ({@code generate.c}).
     */
    @Test
    void everyLayoutMatchesItsDeclaredDimensions() throws Exception {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        for (Vault vault : vaults) {
            assertEquals(vault.getHeight(), vault.getMap().size(), vault.getName() + " row count");
            for (String row : vault.getMap()) {
                assertEquals(vault.getWidth(), row.length(), vault.getName() + " row width");
            }
            assertEquals(vault.getHeight() * vault.getWidth(), vault.getMapLines().length(),
                    vault.getName() + " flat layout length");
        }
    }

    /**
     * No vault may be larger than the cap its room type carries from {@code list-rooms.h}, the
     * check C makes in {@code parse_vault_rows}/{@code parse_vault_columns}
     * ({@code generate.c}).
     */
    @Test
    void noVaultExceedsItsRoomTypeSizeCap() throws Exception {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        for (Vault vault : vaults) {
            assertTrue(vault.getHeight() <= vault.getType().getMaxHeight(),
                    vault.getName() + " is taller than " + vault.getType().getName() + " allows");
            assertTrue(vault.getWidth() <= vault.getType().getMaxWidth(),
                    vault.getName() + " is wider than " + vault.getType().getName() + " allows");
        }
    }

    @Test
    void readsTheFlagsLines() throws Exception {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        long flagged = vaults.stream().filter(v -> !v.getFlags().isEmpty()).count();
        assertEquals(EXPECTED_FLAGGED, flagged);

        // vault.txt has two vaults called "Cross"; the flagged one is the Lesser vault.
        Vault cross = vaults.stream()
                .filter(v -> v.getName().equals("Cross") && v.getType() == RoomType.LESSER_VAULT)
                .findFirst().orElseThrow();
        assertTrue(cross.getFlags().has(RoomFlags.FEW_ENTRANCES));
        assertEquals(1, cross.getFlags().count());
    }

    /**
     * Every vault type named in the file must resolve to a {@link RoomType}; C treats a name it
     * cannot match as {@code PARSE_ERROR_NO_ROOM_FOUND}.
     */
    @Test
    void resolvesEveryVaultType() throws Exception {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        for (Vault vault : vaults) {
            assertNotNull(vault.getType(), vault.getName());
        }
    }

    // ---- Fixtures: the error paths ---------------------------------------

    /**
     * The fixture the error tests build on loads cleanly by itself — so a failure below is the
     * injected defect, not the fixture.
     */
    @Test
    void theFixtureRecordLoadsCleanly() throws IOException {
        String path = tempFile("good.txt", GOOD_RECORD + "\n");

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        Vault good = result.items().getFirst();
        assertEquals("Good vault", good.getName());
        assertEquals(RoomType.LESSER_VAULT, good.getType());
        assertEquals("####.#" + "###", good.getMapLines());
        assertEquals(GameConstants.getWorldMaxDepth(), good.getMaxLevel());
    }

    /**
     * A {@code type:} matching none of the room-builder names in {@code list-rooms.h} — C's
     * {@code PARSE_ERROR_NO_ROOM_FOUND} ({@code generate.c}), which ends the whole load.
     */
    @Test
    void anUnknownVaultTypeEndsTheLoad() throws IOException {
        String badType = GOOD_RECORD.replace("name:Good vault", "name:Bad type")
                .replace("type:Lesser vault", "type:Enormous vault");
        String path = tempFile("bad-type.txt",
                badType + "\n" + GOOD_RECORD + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(path));
    }

    /**
     * C matches the type with {@code streq}, which is case-sensitive, so {@code "lesser vault"} is
     * no room builder at all.
     */
    @Test
    void aLowerCaseVaultTypeEndsTheLoad() throws IOException {
        String lower = GOOD_RECORD.replace("type:Lesser vault", "type:lesser vault");
        String path = tempFile("lower-type.txt", lower + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(path));
    }

    /**
     * {@code rows:} over {@link RoomType#getMaxHeight()} — C's {@code PARSE_ERROR_VAULT_TOO_BIG} in
     * {@code parse_vault_rows} ({@code generate.c}). The bound is per type, so a lesser vault is
     * capped at 22.
     */
    @Test
    void rowsOverTheTypesCapEndTheLoad() throws IOException {
        String tooTall = GOOD_RECORD.replace("name:Good vault", "name:Too tall")
                .replace("rows:3", "rows:23");
        String path = tempFile("bad-rows.txt", tooTall + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(path));
    }

    /**
     * The same bound on the other axis ({@code parse_vault_columns}, {@code generate.c}).
     */
    @Test
    void columnsOverTheTypesCapEndTheLoad() throws IOException {
        String tooWide = GOOD_RECORD.replace("name:Good vault", "name:Too wide")
                .replace("columns:3", "columns:23");
        String path = tempFile("bad-columns.txt", tooWide + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(path));
    }

    /**
     * The bound is read off the record's own {@code type:}, not a global — 23 rows is too many for
     * a lesser vault but well inside an interesting room's 40. This is what makes the type having
     * to resolve first load-bearing rather than incidental.
     */
    @Test
    void theSizeCapComesFromTheRecordsOwnType() throws IOException {
        String interesting = GOOD_RECORD.replace("name:Good vault", "name:Tall interesting room")
                .replace("type:Lesser vault", "type:Interesting room")
                .replace("rows:3", "rows:23")
                .replace("D:###\nD:#.#\nD:###", "D:###\n".repeat(22) + "D:###");
        String path = tempFile("interesting.txt", interesting + "\n");

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        Vault tall = result.items().getFirst();
        assertEquals(RoomType.INTERESTING, tall.getType());
        assertEquals(23, tall.getHeight());
    }

    /**
     * A {@code D:} line whose length disagrees with {@code columns:} — C checks this line by line
     * as it parses ({@code strlen(desc) != v->wid}, {@code generate.c}) and returns
     * {@code PARSE_ERROR_VAULT_DESC_WRONG_LENGTH}, which ends the load.
     */
    @Test
    void aRaggedMapEndsTheLoad() throws IOException {
        String ragged = GOOD_RECORD.replace("name:Good vault", "name:Ragged")
                .replace("D:#.#", "D:#..#");
        String path = tempFile("ragged.txt", ragged + "\n" + GOOD_RECORD + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(path));
    }

    /**
     * Fewer {@code D:} lines than {@code rows:} promises. C never compares the two, so the record
     * loads with its declared height and a short map.
     */
    @Test
    void tooFewMapRowsLoadAsInC() throws IOException {
        String shortMap = GOOD_RECORD.replace("name:Good vault", "name:Short")
                .replace("D:#.#\nD:###", "D:#.#");
        String path = tempFile("short-map.txt", shortMap + "\n");

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        Vault vault = result.items().getFirst();
        assertEquals(3, vault.getHeight());
        assertEquals(List.of("###", "#.#"), vault.getMap());
    }

    /**
     * An unknown flag name — C's {@code PARSE_ERROR_INVALID_FLAG} from {@code parse_vault_flags},
     * which ends the load at the first bad name.
     */
    @Test
    void anUnknownFlagEndsTheLoad() throws IOException {
        String badFlags = GOOD_RECORD.replace("name:Good vault", "name:Bad flags")
                .replace("max-depth:0", "max-depth:0\nflags:NOT_A_FLAG|ALSO_NOT_A_FLAG");
        String path = tempFile("bad-flags.txt",
                badFlags + "\n" + GOOD_RECORD + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(path));
    }

    /**
     * Several {@code flags:} lines OR into one set rather than the last one winning — the file's
     * own header says so, and C appends ({@code generate.c}). {@link RoomFlags} carries
     * only the one real flag, so accumulation shows up two ways: repeating it is idempotent (a
     * {@code Flag} is a set), and a bad name on the <em>second</em> line still ends the load, which
     * is what proves the line was read at all rather than overwritten.
     */
    @Test
    void everyFlagsLineIsRead() throws IOException {
        String repeated = GOOD_RECORD.replace("max-depth:0",
                "max-depth:0\nflags:FEW_ENTRANCES\nflags:FEW_ENTRANCES");
        String secondLineBad = GOOD_RECORD.replace("name:Good vault", "name:Second line bad")
                .replace("max-depth:0", "max-depth:0\nflags:FEW_ENTRANCES\nflags:NOT_A_FLAG");

        ParseResult<Vault> both = new VaultReader().parseWithResults(
                tempFile("repeated-flags.txt", repeated + "\n"));
        assertEquals(1, both.items().getFirst().getFlags().count());
        assertTrue(both.items().getFirst().getFlags().has(RoomFlags.FEW_ENTRANCES));

        String badPath = tempFile("second-flag-line-bad.txt",
                secondLineBad + "\n" + GOOD_RECORD + "\n");
        assertThrows(DataFileParseException.class,
                () -> new VaultReader().parseWithResults(badPath));
    }

    /**
     * A rating too large for an {@code int}. C narrows {@code strtol}'s result into an {@code int},
     * which wraps; the port clamps it to {@link Integer#MAX_VALUE} instead, an accepted deviation.
     * The byte {@code rat} then wraps that to 255.
     *
     * <p>The figure is 99999999998 (0x174876E7FE), not 99999999999, because the latter ends in
     * 0xFF and so gives 255 whether the port clamps or wraps. Wrapped to 32 bits as C does, this
     * one is 0x4876E7FE and the byte is 254, so only the clamp gives the 255 asserted here.
     *
     * <p>Function anOverflowingRatingIsClampedThenWrappedToAByte coded before 261212, figure
     * changed and commented in full on 261212.
     */
    @Test
    void anOverflowingRatingIsClampedThenWrappedToAByte() throws IOException {
        String huge = GOOD_RECORD.replace("name:Good vault", "name:Huge rating")
                .replace("rating:5", "rating:99999999998");
        String path = tempFile("overflow.txt", huge + "\n");

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        assertEquals(255, result.items().getFirst().getRating());
    }

    /**
     * Only {@code name:} is mandatory, as in C, where {@code name:} starts the struct and every
     * other handler is optional. A record with no {@code rating:} loads with the zeroed rating C's
     * {@code mem_zalloc} leaves, and its neighbour is untouched.
     */
    @Test
    void aMissingRatingLoadsAsZero() throws IOException {
        String noRating = GOOD_RECORD.replace("rating:5\n", "");
        String path = tempFile("no-rating.txt",
                noRating + "\n" + GOOD_RECORD + "\n");

        List<Vault> vaults = new VaultReader().parseWithResults(path).items();

        assertEquals(2, vaults.size());
        assertEquals(5, vaults.getFirst().getRating(), "the second record in the file is first in C's list");
        assertEquals(0, vaults.getLast().getRating());
    }

    /**
     * Order is free, as in C: {@code rows:} ahead of {@code rating:} loads, because neither needs
     * the other. (The ones that do need an earlier directive are tested in
     * {@code VaultAssemblerTest}.)
     */
    @Test
    void directivesInADifferentOrderLoad() throws IOException {
        String swapped = GOOD_RECORD.replace("rating:5\nrows:3", "rows:3\nrating:5");
        String path = tempFile("out-of-order.txt", swapped + "\n");

        Vault vault = new VaultReader().parseWithResults(path).items().getFirst();

        assertEquals(3, vault.getHeight());
        assertEquals(5, vault.getRating());
    }

    /**
     * Every directive after {@code name:} in a scrambled order, with each dependency still ahead of
     * what needs it ({@code type:} before {@code columns:}, {@code columns:} before the first
     * {@code D:}). All eight kinds are present and every field comes out right.
     *
     * <p>Function aShuffledRecordLoadsEveryField coded on 261119, commented in full on 261119.
     */
    @Test
    void aShuffledRecordLoadsEveryField() throws IOException {
        String path = tempFile("shuffled.txt", String.join("\n",
                "name:Shuffled", "max-depth:9", "flags:FEW_ENTRANCES", "min-depth:2",
                "type:Lesser vault", "rating:5", "columns:3", "D:###", "rows:3", "D:#.#", "D:###") + "\n");

        Vault vault = new VaultReader().parseWithResults(path).items().getFirst();

        assertEquals(RoomType.LESSER_VAULT, vault.getType());
        assertEquals(5, vault.getRating());
        assertEquals(3, vault.getHeight());
        assertEquals(3, vault.getWidth());
        assertEquals(2, vault.getMinLevel());
        assertEquals(9, vault.getMaxLevel());
        assertTrue(vault.getFlags().has(RoomFlags.FEW_ENTRANCES));
        assertEquals(List.of("###", "#.#", "###"), vault.getMap());
    }

    /**
     * A directive that repeats keeps its last line, as C's handlers overwrite the field each time.
     * Checked for the five numeric directives, with {@code columns:} repeated at the same width so
     * the {@code D:} line still fits.
     *
     * <p>Function aRepeatedNumericDirectiveLastLineWins coded on 261119, commented in full on
     * 261119.
     */
    @Test
    void aRepeatedNumericDirectiveLastLineWins() throws IOException {
        String path = tempFile("repeats.txt", String.join("\n",
                "name:Repeats", "type:Lesser vault", "rating:1", "rating:7", "rows:2", "rows:3",
                "columns:3", "columns:3", "min-depth:1", "min-depth:4", "max-depth:5", "max-depth:6",
                "D:###") + "\n");

        Vault vault = new VaultReader().parseWithResults(path).items().getFirst();

        assertEquals(7, vault.getRating());
        assertEquals(3, vault.getHeight());
        assertEquals(3, vault.getWidth());
        assertEquals(4, vault.getMinLevel());
        assertEquals(6, vault.getMaxLevel());
    }

    /**
     * Several {@code flags:} lines in one record all land in the one flag set, the second naming
     * {@code MAX} (accepted, as in C) so it shows that the first line's flag was kept as well.
     *
     * <p>Function severalFlagsLinesInOneRecordAreAllKept coded on 261119, commented in full on
     * 261119.
     */
    @Test
    void severalFlagsLinesInOneRecordAreAllKept() throws IOException {
        String path = tempFile("two-flag-lines.txt", String.join("\n",
                "name:Flags", "flags:FEW_ENTRANCES", "type:Lesser vault", "flags:MAX") + "\n");

        Vault vault = new VaultReader().parseWithResults(path).items().getFirst();

        assertTrue(vault.getFlags().has(RoomFlags.FEW_ENTRANCES));
        assertTrue(vault.getFlags().has(RoomFlags.MAX));
    }

    /**
     * {@code D:} lines separated by other directives are still one layout, in file order, and are
     * also joined into the flat text C keeps in {@code v->text}.
     *
     * <p>Function interleavedMapLinesStayOneLayoutInOrder coded on 261119, commented in full on
     * 261119.
     */
    @Test
    void interleavedMapLinesStayOneLayoutInOrder() throws IOException {
        String path = tempFile("interleaved.txt", String.join("\n",
                "name:Interleaved", "type:Lesser vault", "columns:3", "D:###", "flags:FEW_ENTRANCES",
                "D:#.#", "rows:2", "D:###", "max-depth:3") + "\n");

        Vault vault = new VaultReader().parseWithResults(path).items().getFirst();

        assertEquals(List.of("###", "#.#", "###"), vault.getMap());
        assertEquals("###" + "#.#" + "###", vault.getMapLines());
        assertEquals(2, vault.getHeight(), "rows: is never compared with the number of D: lines");
        assertEquals(3, vault.getMaxLevel());
    }

    /**
     * Each record in a file has its own order, and nothing from one leaks into the next: the
     * second record has no {@code type:} at all, and the third only a {@code rating:}.
     *
     * <p>Function eachRecordKeepsItsOwnOrderAndValues coded on 261119, commented in full on
     * 261119.
     */
    @Test
    void eachRecordKeepsItsOwnOrderAndValues() throws IOException {
        String path = tempFile("three-records.txt", String.join("\n",
                "name:A", "max-depth:3", "type:Lesser vault", "columns:3", "D:###",
                "name:B", "type:Lesser vault", "columns:1", "D:#",
                "name:C", "rating:2") + "\n");

        List<Vault> vaults = new VaultReader().parseWithResults(path).items();

        assertEquals(List.of("C", "B", "A"), vaults.stream().map(Vault::getName).toList());
        Vault c = vaults.get(0), b = vaults.get(1), a = vaults.get(2);
        assertEquals(2, c.getRating());
        assertNull(c.getType());
        assertEquals(List.of("#"), b.getMap());
        assertEquals(0, b.getMaxLevel());
        assertEquals(List.of("###"), a.getMap());
        assertEquals(3, a.getMaxLevel());
    }

    /**
     * Order is free in the grammar but not in C: a {@code D:} line ahead of {@code columns:} is
     * measured against a width of 0, so the load ends, however late {@code columns:} arrives.
     *
     * <p>Function aMapLineAheadOfColumnsEndsTheLoadThroughTheReader coded on 261119, commented in
     * full on 261119.
     */
    @Test
    void aMapLineAheadOfColumnsEndsTheLoadThroughTheReader() throws IOException {
        String path = tempFile("d-first.txt", String.join("\n",
                "name:Early", "D:###", "type:Lesser vault", "columns:3") + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(path));
    }

    /**
     * Inside a {@code D:} line a leading {@code #} is granite, not a comment — the imported
     * {@code CommentsAndEol} rules apply only in the default lexer mode, never inside
     * {@code REST_OF_LINE}. Trailing spaces survive for the same reason: they are what pads a short
     * row out to the declared width.
     */
    @Test
    void aMapRowKeepsItsHashesAndItsTrailingPadding() throws IOException {
        String padded = GOOD_RECORD.replace("D:#.#", "D:#. ");
        String path = tempFile("padded.txt", "# a real comment\n" + padded + "\n");

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        Vault vault = result.items().getFirst();
        assertEquals(List.of("###", "#. ", "###"), vault.getMap());
        assertEquals("####. ###", vault.getMapLines());
    }

    /**
     * {@link VaultReader#parse} is {@link VaultReader#parseWithResults} with the
     * {@link ParseResult} unwrapped: the same items, in the same order.
     *
     * <p>Function parseReturnsTheSameItemsAsParseWithResults coded before 261212, comment
     * corrected on 261212 for the removal of the soft-error path.
     */
    @Test
    void parseReturnsTheSameItemsAsParseWithResults() throws IOException {
        VaultReader reader = new VaultReader();

        List<Vault> viaParse = reader.parse(REAL_FILE);
        List<Vault> viaResults = reader.parseWithResults(REAL_FILE).items();

        assertEquals(viaResults.size(), viaParse.size());
        assertEquals(viaResults.stream().map(Vault::getName).toList(),
                viaParse.stream().map(Vault::getName).toList());
    }

    @Test
    void aMissingFileThrows() {
        assertThrows(IOException.class,
                () -> new VaultReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    /**
     * {@code parse} is the unwrapping shortcut, so a missing file must fail the same way it does
     * through {@code parseWithResults}: C's {@code run_parse_vault} is
     * {@code parse_file_quit_not_found}, which quits rather than returning an empty list.
     *
     * <p>Function parseAlsoThrowsOnAMissingFile coded on 261212, commented in full on 261212.
     */
    @Test
    void parseAlsoThrowsOnAMissingFile() {
        assertThrows(IOException.class,
                () -> new VaultReader().parse(tempDir.resolve("absent.txt").toString()));
    }

    /**
     * C's {@code parser_parse} ignores a blank line and a line starting with {@code #}, so a file
     * of nothing else has no record and {@code vaults} stays null; the list here is empty, not an
     * error.
     *
     * <p>Function aFileOfOnlyCommentsAndBlankLinesLoadsAnEmptyList coded on 261212, commented in
     * full on 261212.
     */
    @Test
    void aFileOfOnlyCommentsAndBlankLinesLoadsAnEmptyList() throws IOException {
        String path = tempFile("comments.txt", "# a comment\n\n   \n# another\n");

        assertTrue(new VaultReader().parse(path).isEmpty());
    }

    /**
     * Each call builds its own vaults, as each C {@code run_parser} does (a fresh {@code struct vault}
     * per {@code name:} line), so reading the same file twice shares neither a list nor a vault.
     *
     * <p>Function eachCallBuildsItsOwnVaults coded on 261212, commented in full on 261212.
     */
    @Test
    void eachCallBuildsItsOwnVaults() throws IOException {
        VaultReader reader = new VaultReader();
        String path = tempFile("one.txt", GOOD_RECORD + "\n");

        List<Vault> first = reader.parse(path);
        List<Vault> second = reader.parse(path);

        assertNotSame(first, second);
        assertEquals(1, first.size());
        assertEquals(1, second.size());
        assertNotSame(first.getFirst(), second.getFirst());
        assertEquals(first.getFirst().getName(), second.getFirst().getName());
    }

    // ---- Reader contract and the differences from C -----------------------

    /**
     * Parses a one-record file made from {@link #GOOD_RECORD} with {@code from} replaced by
     * {@code to}.
     */
    private ParseResult<Vault> parseVariant(String fileName, String from, String to)
            throws IOException {
        String record = GOOD_RECORD.replace(from, to);
        return new VaultReader().parseWithResults(
                tempFile(fileName, record + "\n"));
    }

    /**
     * C's {@code parse_vault_name} points each new record's {@code next} at the previous head, so
     * {@code vaults} runs from the last record in {@code vault.txt} to the first. The list handed
     * back is in that order: "Golden Flower " is the final {@code name:} in the file.
     */
    @Test
    void theListRunsFromTheLastVaultInTheFileToTheFirst() throws IOException {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        assertEquals("Golden Flower ", vaults.getFirst().getName());
        assertEquals("Round", vaults.getLast().getName());
    }

    /**
     * Two records in one file come out second-first, whatever their names.
     */
    @Test
    void twoRecordsComeBackSecondFirst() throws IOException {
        String first = GOOD_RECORD.replace("name:Good vault", "name:First");
        String second = GOOD_RECORD.replace("name:Good vault", "name:Second");
        String path = tempFile("two.txt", first + "\n" + second + "\n");

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        assertEquals(List.of("Second", "First"), names(result));
    }

    /**
     * A {@code str} directive takes the whole rest of the line, so the trailing space on
     * "Golden Flower " in the shipped file is part of the name, as it is in C.
     */
    @Test
    void aNameKeepsItsTrailingSpaceAndAnyColon() throws IOException {
        ParseResult<Vault> result = parseVariant("name.txt", "name:Good vault", "name:Odd: name ");

        assertEquals("Odd: name ", result.items().getFirst().getName());
    }

    /**
     * The count of each room-builder type in {@code vault.txt}, taken by counting the {@code type:}
     * lines of the upstream file: 14 + 15 + 27 lesser, medium and greater vaults, 12 + 15 + 13 of
     * their {@code (new)} variants, and 66 interesting rooms (162 in all).
     */
    @Test
    void theShippedFileHasTheExpectedNumberOfEachType() throws IOException {
        List<Vault> vaults = new VaultReader().parse(REAL_FILE);

        java.util.Map<RoomType, Long> counts = new java.util.EnumMap<>(RoomType.class);
        for (Vault vault : vaults) {
            counts.merge(vault.getType(), 1L, Long::sum);
        }
        assertEquals(14L, counts.get(RoomType.LESSER_VAULT));
        assertEquals(15L, counts.get(RoomType.MEDIUM_VAULT));
        assertEquals(27L, counts.get(RoomType.GREATER_VAULT));
        assertEquals(12L, counts.get(RoomType.NEW_LESSER_VAULT));
        assertEquals(15L, counts.get(RoomType.NEW_MEDIUM_VAULT));
        assertEquals(13L, counts.get(RoomType.NEW_GREATER_VAULT));
        assertEquals(66L, counts.get(RoomType.INTERESTING));
    }

    /**
     * The size caps at their exact edge, from {@code list-rooms.h}: a lesser vault may be 22 by 22
     * and no more, and C's test is {@code > max}, so the cap itself is accepted.
     */
    @Test
    void aVaultAtExactlyItsSizeCapIsAccepted() throws IOException {
        String row = "D:" + "#".repeat(22) + "\n";
        String record = String.join("\n", "name:Full size", "type:Lesser vault", "rating:1",
                "rows:22", "columns:22", "min-depth:0", "max-depth:0") + "\n" + row.repeat(22);
        String path = tempFile("full.txt", record);

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        assertEquals(22 * 22, result.items().getFirst().getMapLines().length());
    }

    /**
     * C reads {@code min-depth:} and {@code max-depth:} with {@code parser_getuint}, which refuses
     * a leading minus with {@code PARSE_ERROR_NOT_NUMBER}. The lexer's {@code INTEGER} is signed,
     * so the minus reaches the assembler, which ends the load as C does.
     */
    @Test
    void negativeDepthsEndTheLoadAsInC() {
        assertThrows(DataFileParseException.class,
                () -> parseVariant("neg-min.txt", "min-depth:0", "min-depth:-5"));
        assertThrows(DataFileParseException.class,
                () -> parseVariant("neg-max.txt", "max-depth:0", "max-depth:-5"));
    }

    /**
     * {@code rating:} is the one signed field: C reads it with {@code parser_getint}, so a negative
     * rating is legal there and here. C then stores it in the {@code uint8_t rat}, so -3 is 253.
     */
    @Test
    void aNegativeRatingIsAcceptedAndWrapsToAByte() throws IOException {
        ParseResult<Vault> result = parseVariant("neg-rating.txt", "rating:5", "rating:-3");

        assertEquals(253, result.items().getFirst().getRating());
    }

    /**
     * C's only test on {@code rows:} is {@code > max_height}, so {@code rows:0} loads there, and
     * the three {@code D:} lines are not counted against it. The same holds here.
     */
    @Test
    void zeroRowsLoadAsInC() throws IOException {
        ParseResult<Vault> result = parseVariant("zero-rows.txt", "rows:3", "rows:0");

        assertEquals(0, result.items().getFirst().getHeight());
    }

    /**
     * The grammar takes the directives in any order, but C's {@code parse_vault_rows()} and
     * {@code parse_vault_columns()} run {@code streq} on {@code v->typ}, which is still the NULL
     * that {@code mem_zalloc} left when {@code type:} has not yet arrived, so C crashes in
     * {@code strcmp}. Here the assembler throws a {@code DataFileParseException} naming the line,
     * as {@code docs/C_Crashes_Java_Throws.md} records. A {@code type:} that comes after
     * {@code rows:} or after {@code columns:} is refused, however late it is.
     *
     * <p>Function aTypeAfterRowsOrColumnsIsRefusedHereWhereCCrashes coded on 261212, commented in
     * full on 261212. It replaces typeAfterRowsEndsTheLoadAsInC, which said C ends the load and
     * covered {@code rows:} only.
     */
    @Test
    void aTypeAfterRowsOrColumnsIsRefusedHereWhereCCrashes() throws IOException {
        String rowsFirst = GOOD_RECORD.replace("type:Lesser vault\nrating:5\nrows:3",
                "rating:5\nrows:3\ntype:Lesser vault");
        String columnsFirst = GOOD_RECORD.replace("type:Lesser vault\nrating:5\nrows:3\ncolumns:3",
                "rating:5\ncolumns:3\ntype:Lesser vault");
        String rowsPath = tempFile("type-after-rows.txt", rowsFirst + "\n");
        String columnsPath = tempFile("type-after-columns.txt", columnsFirst + "\n");

        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(rowsPath));
        assertThrows(DataFileParseException.class, () -> new VaultReader().parseWithResults(columnsPath));
    }

    /**
     * C: every {@code parse_vault_*} handler except {@code parse_vault_name} returns
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER} when no {@code name:} has made a vault yet, so a
     * directive ahead of the first {@code name:} ends the load. {@code VaultGrammar} opens every
     * record with {@code name:}, so each of the other eight directives is a syntax error here, and
     * both entry points throw a {@code ParseCancellationException} instead of a
     * {@code DataFileParseException}. The difference is in the exception, not in whether the load
     * stops.
     *
     * <p>Function aDirectiveBeforeTheFirstNameIsASyntaxErrorHereWhereCNamesAMissingHeader coded on
     * 261212, commented in full on 261212.
     */
    @Test
    void aDirectiveBeforeTheFirstNameIsASyntaxErrorHereWhereCNamesAMissingHeader() throws IOException {
        for (String line : List.of("type:Lesser vault", "rating:5", "rows:3", "columns:3",
                "min-depth:0", "max-depth:0", "flags:FEW_ENTRANCES", "D:###")) {
            String path = tempFile("before-name.txt", line + "\n" + GOOD_RECORD + "\n");
            VaultReader reader = new VaultReader();

            assertThrows(ParseCancellationException.class, () -> reader.parseWithResults(path), line);
            assertThrows(ParseCancellationException.class, () -> reader.parse(path), line);
        }
    }

    /**
     * A file with no records. C accepts an empty vault file and leaves {@code vaults} null; the
     * grammar's {@code (profileRecord)* EOF} accepts it too and the list is empty.
     */
    @Test
    void aFileWithNoVaultsLoadsAnEmptyList() throws IOException {
        assertTrue(new VaultReader().parseWithResults(tempFile("empty.txt", "")).items().isEmpty());
    }

    /**
     * C's {@code parser_parse} skips leading whitespace on a line before it looks at it. The shared
     * {@code INDENT} rule does the same, so an indented directive loads.
     *
     * <p>Function anIndentedDirectiveLoadsAsInC coded on 261109, commented in full on 261109. It
     * replaces anIndentedDirectiveIsRefusedHereWhereCSkipsTheIndent.
     */
    @Test
    void anIndentedDirectiveLoadsAsInC() throws IOException {
        int expected = parseVariant("plain.txt", "rating:5", "rating:5").items().size();

        assertEquals(expected, parseVariant("indent.txt", "rating:5", "  rating:5").items().size());
    }

    /**
     * C reads {@code rows:} and {@code columns:} with {@code strtoul} in base zero, so
     * {@code rows:0x3}, {@code rows:0X3} and {@code rows:03} are all 3 there, and so here.
     * {@code INTEGER} takes the {@code 0x} and {@code 0X} forms and the assembler reads the figure
     * through {@code ParseUtils}.
     */
    @Test
    void aHexadecimalOrOctalRowOrColumnCountLoadsAsInC() throws IOException {
        for (String rows : List.of("rows:0x3", "rows:0X3", "rows:03")) {
            assertEquals(3, parseVariant("hex-rows.txt", "rows:3", rows).items().getFirst().getHeight(), rows);
        }
        for (String columns : List.of("columns:0x3", "columns:0X3", "columns:03")) {
            assertEquals(3, parseVariant("hex-cols.txt", "columns:3", columns).items().getFirst().getWidth(), columns);
        }
    }

    /**
     * The size cap is applied to the figure C reads, not to the text: 22 is the Lesser vault cap, so
     * {@code 0x16} loads and {@code 0x17} (23) ends the load, as C's
     * {@code PARSE_ERROR_VAULT_TOO_BIG} does. Only the rows and columns are checked, so the
     * layout is left at its three {@code D:} lines.
     */
    @Test
    void aHexadecimalSizeIsHeldToTheCapAsInC() throws IOException {
        assertEquals(22, parseVariant("hex-cap-r.txt", "rows:3", "rows:0x16").items().getFirst().getHeight());
        assertThrows(DataFileParseException.class, () -> parseVariant("hex-over-r.txt", "rows:3", "rows:0x17"));
        assertThrows(DataFileParseException.class, () -> parseVariant("hex-over-c.txt", "columns:3", "columns:0x17"));
    }

    /**
     * {@code min-depth:} and {@code max-depth:} are {@code uint} in C and read in base zero, so
     * {@code 0x1F} is 31 and {@code 010} is 8. A minus on a hexadecimal figure is refused, as C's
     * {@code parser_getuint} refuses any leading {@code -}.
     */
    @Test
    void aHexadecimalOrOctalDepthLoadsAsInC() throws IOException {
        Vault min = parseVariant("hex-min.txt", "min-depth:0", "min-depth:0x1F").items().getFirst();
        assertEquals(31, min.getMinLevel());
        assertEquals(8, parseVariant("oct-min.txt", "min-depth:0", "min-depth:010").items().getFirst().getMinLevel());
        assertEquals(31, parseVariant("hex-max.txt", "max-depth:0", "max-depth:0x1F").items().getFirst().getMaxLevel());
        assertEquals(8, parseVariant("oct-max.txt", "max-depth:0", "max-depth:010").items().getFirst().getMaxLevel());
        assertThrows(DataFileParseException.class,
                () -> parseVariant("neg-hex-min.txt", "min-depth:0", "min-depth:-0x5"));
        assertThrows(DataFileParseException.class,
                () -> parseVariant("neg-hex-max.txt", "max-depth:0", "max-depth:-0x5"));
    }

    /**
     * {@code rating:} is the signed field, read with {@code parser_getint} in base zero: {@code 0x10}
     * is 16, {@code 010} is 8, {@code +0x10} is 16 and {@code -0x10} is -16, which the byte
     * stores as 240. Letters after decimal digits are ignored ({@code 3abc} is 3) and letters
     * with no digit are refused, as in C.
     */
    @Test
    void aHexadecimalOrOctalRatingLoadsAsInC() throws IOException {
        assertEquals(16, parseVariant("hex-rat.txt", "rating:5", "rating:0x10").items().getFirst().getRating());
        assertEquals(31, parseVariant("hex-rat-u.txt", "rating:5", "rating:0X1f").items().getFirst().getRating());
        assertEquals(8, parseVariant("oct-rat.txt", "rating:5", "rating:010").items().getFirst().getRating());
        assertEquals(16, parseVariant("plus-rat.txt", "rating:5", "rating:+0x10").items().getFirst().getRating());
        assertEquals(240, parseVariant("neg-rat.txt", "rating:5", "rating:-0x10").items().getFirst().getRating());
        assertEquals(3, parseVariant("tail-rat.txt", "rating:5", "rating:3abc").items().getFirst().getRating());
        assertThrows(DataFileParseException.class, () -> parseVariant("abc-rat.txt", "rating:5", "rating:abc"));
    }

    /**
     * Pinned difference: a prefix with no digit after it ({@code rows:0x}) or text that is not a
     * hex digit after a figure ({@code rows:3x}) is a lexer error here, where C's {@code strtoul}
     * reads the digits it can and ignores the rest. This is the accepted "text after a number"
     * shapes, not a base 0 fault.
     */
    @Test
    void aBarePrefixOrTextAfterTheFigureIsRefusedHereWhereCIgnoresIt() {
        assertThrows(ParseCancellationException.class, () -> parseVariant("bare-0x.txt", "rows:3", "rows:0x"));
        assertThrows(ParseCancellationException.class, () -> parseVariant("tail-x.txt", "rows:3", "rows:3x"));
    }

    /**
     * C splits the flag list on spaces and bars alike ({@code strtok(s, " |")}), so spaces around
     * the bar are separators. The lexer's {@code OR} rule takes any run of blanks and bars, so the
     * spaces and the bar make one separator. The other separator shapes are pinned by
     * {@link #anyRunOfBlanksAndBarsSeparatesFlagsAsInC}.
     */
    @Test
    void spacesAroundTheBarSeparateFlags() throws IOException {
        ParseResult<Vault> result = parseVariant("flag-spaces.txt", "max-depth:0",
                "max-depth:0\nflags:FEW_ENTRANCES | FEW_ENTRANCES");

        assertTrue(result.items().getFirst().getFlags().has(RoomFlags.FEW_ENTRANCES));
    }

    /**
     * The upstream file ends without a final newline after its last {@code D:} line; the lexer's
     * {@code REST_OF_LINE} mode ends at end of file instead.
     */
    @Test
    void aFinalMapRowWithoutANewlineStillLoads() throws IOException {
        String path = tempFile("no-newline.txt", GOOD_RECORD);

        ParseResult<Vault> result = new VaultReader().parseWithResults(path);

        assertEquals("###", result.items().getFirst().getMap().getLast());
    }

    /**
     * A grammar error is thrown from both entry points, so {@link VaultReader#parse} can no longer
     * mistake it for a file with no vaults.
     *
     * <p>Function bothEntryPointsThrowOnAGrammarError coded on 261104, commented in full on 261104.
     * It replaces parseCannotTellAHardErrorFromAnEmptyFile.
     */
    @Test
    void bothEntryPointsThrowOnAGrammarError() throws IOException {
        String path = tempFile("garbage.txt", "this is not a vault\n");
        VaultReader reader = new VaultReader();

        assertThrows(ParseCancellationException.class, () -> reader.parse(path));
        assertThrows(ParseCancellationException.class, () -> reader.parseWithResults(path));
    }

    // ---- flags: separators (Stage 7d) ---------------------------------------
    // C: parse_vault_flags in generate.c splits the value with strtok(s, " |"), so any run of
    // blanks and bars separates two names, and a run before the first name or after the last is
    // skipped. It stops at the first name grab_flag refuses (PARSE_ERROR_INVALID_FLAG). flags is a
    // required str in init_parse_vault, so an empty value is PARSE_ERROR_MISSING_FIELD, while a
    // value of blanks and bars alone reaches the handler, where strtok finds no name and it loads
    // with no flags.

    /**
     * Separators between two names, each one a run of blanks and bars that {@code strtok(s, " |")}
     * collapses into a single break.
     */
    private static final List<String> SEPARATORS = List.of(" ", "    ", "|", " |", "| ", " | ", "  |  ",
            "||", " | | ", "| |", " |  | ");

    /**
     * Runs of blanks and bars with no name in them, which {@code strtok} skips at either end of a
     * list.
     */
    private static final List<String> DELIMITER_RUNS = List.of(" ", "  ", "|", " | ", "||", " | | ", "|  |");

    /**
     * Loads a {@link #GOOD_RECORD} carrying {@code flagsLine} (no line end of its own) after its
     * {@code max-depth:} line, followed by a second, flagless record. Checks that both records
     * loaded and that the flagged record kept all three {@code D:} lines, so the {@code flags:} line
     * ended cleanly, then returns the flagged record. C prepends each record, so it is the last in
     * the list.
     */
    private Vault withFlagsMidFile(String flagsLine) throws IOException {
        String body = GOOD_RECORD.replace("max-depth:0", "max-depth:0\n" + flagsLine) + "\n"
                + GOOD_RECORD.replace("Good vault", "Second vault") + "\n";

        List<Vault> items = new VaultReader().parseWithResults(tempFile("flags-mid.txt", body)).items();

        assertEquals(2, items.size(), flagsLine);
        assertEquals("Second vault", items.getFirst().getName(), flagsLine);
        assertTrue(items.getFirst().getFlags().isEmpty(), flagsLine);
        assertEquals("Good vault", items.getLast().getName(), flagsLine);
        assertEquals(List.of("###", "#.#", "###"), items.getLast().getMap(), flagsLine);
        return items.getLast();
    }

    /**
     * Loads a {@link #GOOD_RECORD} followed by {@code flagsLine} as the last line of the file, with
     * no final newline, checks that the one record loaded, and returns it.
     */
    private Vault withFlagsAsLastLine(String flagsLine) throws IOException {
        List<Vault> items = new VaultReader()
                .parseWithResults(tempFile("flags-last.txt", GOOD_RECORD + "\n" + flagsLine)).items();

        assertEquals(1, items.size(), flagsLine);
        return items.getFirst();
    }

    /**
     * C: {@code strtok(s, " |")} splits on any run of blanks and bars, so every separator in
     * {@link #SEPARATORS} gives two names. {@code MAX} is a name C's {@code lookup_flag} finds, so
     * both flags are set. {@code WIBBLE} is not, so a second name that is split off reaches
     * {@code grab_flag} and stops the load as {@code PARSE_ERROR_INVALID_FLAG}, which an unsplit
     * line could not do.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsAsInC() throws IOException {
        for (String sep : SEPARATORS) {
            Vault vault = withFlagsMidFile("flags:FEW_ENTRANCES" + sep + "MAX");
            assertTrue(vault.getFlags().has(RoomFlags.FEW_ENTRANCES), () -> "sep=[" + sep + "]");
            assertTrue(vault.getFlags().has(RoomFlags.MAX), () -> "sep=[" + sep + "]");

            String split = GOOD_RECORD.replace("max-depth:0", "max-depth:0\nflags:FEW_ENTRANCES" + sep + "WIBBLE");
            String path = tempFile("flags-split.txt", split + "\n");
            DataFileParseException thrown = assertThrows(DataFileParseException.class,
                    () -> new VaultReader().parseWithResults(path), () -> "sep=[" + sep + "]");
            assertTrue(thrown.getMessage().contains("unknown room flag value: WIBBLE"),
                    () -> "sep=[" + sep + "]: " + thrown.getMessage());
        }
    }

    /**
     * C: {@code strtok} skips delimiters before the first name and finds nothing after the last,
     * so a run of blanks and bars at either end of the list adds nothing and loses nothing.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnFlagsLoadsAsInC coded on 261120, commented in full
     * on 261120.
     */
    @Test
    void aLeadingOrTrailingDelimiterOnFlagsLoadsAsInC() throws IOException {
        for (String run : DELIMITER_RUNS) {
            for (String line : List.of("flags:" + run + "FEW_ENTRANCES", "flags:FEW_ENTRANCES" + run)) {
                Vault vault = withFlagsMidFile(line);
                assertTrue(vault.getFlags().has(RoomFlags.FEW_ENTRANCES), () -> "[" + line + "]");
                assertFalse(vault.getFlags().has(RoomFlags.MAX), () -> "[" + line + "]");
            }
        }
    }

    /**
     * C: a value of blanks and bars alone is present, so the required {@code str} reaches
     * {@code parse_vault_flags}, where {@code strtok} finds no name and the handler returns
     * {@code PARSE_ERROR_NONE}. The record loads with no flags.
     *
     * <p>Function aDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC coded on 261120, commented in full
     * on 261120.
     */
    @Test
    void aDelimiterOnlyFlagsLineLoadsWithNoFlagsAsInC() throws IOException {
        for (String run : DELIMITER_RUNS) {
            assertTrue(withFlagsMidFile("flags:" + run).getFlags().isEmpty(), () -> "run=[" + run + "]");
        }
    }

    /**
     * C: {@code flags} is a required {@code str}, so {@code parser_parse} finds nothing after the
     * colon of a bare {@code flags:} and stops the load with {@code PARSE_ERROR_MISSING_FIELD}.
     * The shared {@code NL} fragment takes any blanks before the newline, so the grammar cannot
     * tell {@code flags:} from {@code flags: }, and both load with no flags. Parked in
     * {@code docs/Parked.md} (a bare {@code X:} and a blank-only {@code X: }), direction undecided.
     *
     * <p>Function aBareFlagsLineLoadsWithNoFlagsHereWhereCRefusesIt coded on 261120, commented in
     * full on 261120.
     */
    @Test
    void aBareFlagsLineLoadsWithNoFlagsHereWhereCRefusesIt() throws IOException {
        assertTrue(withFlagsMidFile("flags:").getFlags().isEmpty());
        assertTrue(withFlagsAsLastLine("flags:").getFlags().isEmpty());
    }

    /**
     * C: {@code file_getl} hands an unterminated last line to the parser as it stands, so a
     * {@code flags:} line with no final newline gives the same answer as the same line with one.
     * {@code FLAG_EOL} pops the flag mode on a newline only, and end of file ends the parse
     * cleanly without it.
     *
     * <p>Function aFlagsLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void aFlagsLineWithNoFinalNewlineLoadsAsInC() throws IOException {
        List<String> one = List.of("flags:FEW_ENTRANCES", "flags: FEW_ENTRANCES", "flags:| FEW_ENTRANCES",
                "flags:||FEW_ENTRANCES", "flags:FEW_ENTRANCES |", "flags:FEW_ENTRANCES ||");
        List<String> two = List.of("flags:FEW_ENTRANCES MAX", "flags:FEW_ENTRANCES|MAX",
                "flags:FEW_ENTRANCES | | MAX");
        List<String> none = List.of("flags: ", "flags:|", "flags:||", "flags: | ", "flags:| |");

        for (String line : one) {
            Vault vault = withFlagsAsLastLine(line);
            assertTrue(vault.getFlags().has(RoomFlags.FEW_ENTRANCES), () -> "[" + line + "]");
            assertFalse(vault.getFlags().has(RoomFlags.MAX), () -> "[" + line + "]");
        }
        for (String line : two) {
            Vault vault = withFlagsAsLastLine(line);
            assertTrue(vault.getFlags().has(RoomFlags.FEW_ENTRANCES), () -> "[" + line + "]");
            assertTrue(vault.getFlags().has(RoomFlags.MAX), () -> "[" + line + "]");
        }
        for (String line : none) {
            assertTrue(withFlagsAsLastLine(line).getFlags().isEmpty(), () -> "[" + line + "]");
        }
    }
}
