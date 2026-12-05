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

package uk.co.jackoftradesltd.backend.io.savefiles;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Savefile#savefileGetDescription(Path)}, the port of {@code savefile_get_description} in
 * {@code savefile.c}.
 * <p>
 * Expected values are derived from the C function. It opens the path with {@code file_open} and returns
 * {@code NULL} when that fails. Otherwise it blanks its static buffer, runs {@code check_header}, and for a file
 * whose header is bad fills the buffer with {@code "Invalid savefile"}. Only the open step is ported, so the
 * tests that need the header check and block scan are {@link Disabled} and record the C result they are waiting
 * for.
 * <p>
 * The files for the block tests are built by {@code header()} and {@code block(String, String)} from the layout in
 * {@code savefile.c}, not from anything the Java returns.
 * <p>
 * Class SavefileTest coded on 261017, commented in full on 261205.
 *
 * @author Rowan Crowther
 */
class SavefileTest {

    @TempDir
    Path tempDir;

    @Test
    void missingFileReturnsNullAsCReturnsNull() {
        Path missing = tempDir.resolve("no-such-savefile");

        assertNull(Savefile.savefileGetDescription(missing),
                "file_open fails on a missing file in MODE_READ, so C returns NULL");
    }

    @Test
    void missingFileIsNotCreatedByTheLookup() {
        Path missing = tempDir.resolve("no-such-savefile");

        Savefile.savefileGetDescription(missing);

        assertFalse(Files.exists(missing),
                "MODE_READ never creates the file in C, so the lookup must not either");
    }

    @Test
    void existingFileReturnsAStringNotNull() throws IOException {
        Path file = tempDir.resolve("1.Player");
        Files.write(file, new byte[]{1, 2, 3, 4});

        assertNotNull(Savefile.savefileGetDescription(file),
                "C returns the static buffer, never NULL, once the file has opened");
    }

    @Test
    void emptyExistingFileReturnsAStringNotNull() throws IOException {
        Path file = tempDir.resolve("empty");
        Files.write(file, new byte[0]);

        assertNotNull(Savefile.savefileGetDescription(file),
                "an empty file opens, so C goes on to check_header and returns the buffer, not NULL");
    }

    @Test
    void lookupLeavesTheFileUnchanged() throws IOException {
        Path file = tempDir.resolve("1.Player");
        byte[] content = {9, 8, 7, 6, 5};
        Files.write(file, content);

        Savefile.savefileGetDescription(file);

        assertArrayEquals(content, Files.readAllBytes(file),
                "the lookup only reads");
    }

    @Test
    @Disabled("check_header is not ported yet")
    void garbageFileGivesInvalidSavefile() throws IOException {
        Path file = tempDir.resolve("garbage");
        Files.write(file, "this is not a savefile".getBytes());

        assertEquals("Invalid savefile", Savefile.savefileGetDescription(file),
                "a file that fails check_header gets my_strcpy(savefile_desc, \"Invalid savefile\")");
    }

    @Test
    @Disabled("check_header is not ported yet")
    void emptyFileGivesInvalidSavefile() throws IOException {
        Path file = tempDir.resolve("empty");
        Files.write(file, new byte[0]);

        assertEquals("Invalid savefile", Savefile.savefileGetDescription(file),
                "an empty file cannot supply the header bytes, so check_header fails");
    }

    @Test
    @Disabled("check_header is not ported yet")
    void fileShorterThanTheHeaderGivesInvalidSavefile() throws IOException {
        Path file = tempDir.resolve("short");
        Files.write(file, "SaveVNL".getBytes(StandardCharsets.US_ASCII));

        assertEquals("Invalid savefile", Savefile.savefileGetDescription(file),
                "check_header needs file_read to return 8 bytes, and 7 correct ones are not enough");
    }

    @Test
    @Disabled("check_header and the block scan are not ported yet")
    void headerWithNoDescriptionBlockGivesEmptyString() throws IOException {
        Path file = tempDir.resolve("no-description");
        Files.write(file, concat(header(), block("player", "not wanted")));

        assertEquals("", Savefile.savefileGetDescription(file),
                "the header is good, so C skips the player block, finds no more blocks, and returns the buffer"
                        + " it blanked on entry");
    }

    @Test
    @Disabled("check_header and the block scan are not ported yet")
    void descriptionBlockGivesItsText() throws IOException {
        Path file = tempDir.resolve("described");
        Files.write(file, concat(header(), block("player", "skipped over"), block("description", "Hello")));

        assertEquals("Hello", Savefile.savefileGetDescription(file),
                "C skips every block not named description, then loads that one with rd_string");
    }

    @Test
    @Disabled("rd_string's cut to the 120-byte buffer is not ported yet")
    void descriptionLongerThan119CharactersIsCutAt119() throws IOException {
        Path file = tempDir.resolve("long-description");
        String text = "x".repeat(200);
        Files.write(file, concat(header(), block("description", text)));

        assertEquals(text.substring(0, 119), Savefile.savefileGetDescription(file),
                "rd_string is given sizeof savefile_desc, 120, and writes the NUL at index 119");
    }

    /**
     * The 8 bytes {@code check_header} wants: {@code savefile_magic} ("Save") then {@code savefile_name} ("VNLA").
     */
    private static byte[] header() {
        return "SaveVNLA".getBytes(StandardCharsets.US_ASCII);
    }

    /**
     * One block as C's {@code next_blockheader} reads it: a 28-byte header (name at 0, padded with NULs so byte 15
     * is 0; version at 16 and size at 20, both little-endian; the last four bytes unused here), then the text and
     * its NUL, padded with NULs to a multiple of 4. {@code size} holds the unpadded length; C rounds it up on
     * reading, and {@code load_block} fails unless the padding is in the file.
     */
    private static byte[] block(String name, String text) {
        byte[] data = (text + "\0").getBytes(StandardCharsets.US_ASCII);
        int padded = (data.length + 3) / 4 * 4;

        ByteBuffer buf = ByteBuffer.allocate(28 + padded).order(ByteOrder.LITTLE_ENDIAN);
        buf.put(name.getBytes(StandardCharsets.US_ASCII));
        buf.position(16);
        buf.putInt(1);
        buf.putInt(data.length);
        buf.position(28);
        buf.put(data);
        return buf.array();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.writeBytes(part);
        return out.toByteArray();
    }
}
