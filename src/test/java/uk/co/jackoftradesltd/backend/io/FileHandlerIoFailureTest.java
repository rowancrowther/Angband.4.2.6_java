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

package uk.co.jackoftradesltd.backend.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.backend.io.enums.FileModeEnum;
import uk.co.jackoftradesltd.backend.io.enums.FileTypeEnum;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the {@link IOException} branches of {@link FileHandler} that a real file cannot be made
 * to reach: a write that fails, a close that fails, and a read that fails. Each test puts a stream
 * that fails on demand in the handler's private {@code outputStream} or {@code inputStream} field.
 * <p>
 * Expected values come from {@code z-file.c}. {@code file_write} is {@code fwrite(buf, 1, n, fh) ==
 * n}, so a failed write returns false, and C leaves the {@code FILE *} open, so a later write can
 * succeed. {@code file_close} is {@code fclose(fh) != 0}, so a failed close returns false.
 * {@code file_readc} is {@code fgetc}, which returns {@code EOF} for an end of file and for an
 * error alike, so both give false. {@code file_getl} ends the line on that false, returning the
 * bytes so far if there are any and false if there are none.
 * <p>
 * Where Java differs from C, the test says so. A failed close leaves the stream that failed set,
 * which has no C counterpart because C frees nothing on a failed {@code fclose}. A failed
 * pushback in {@code getLine} gives {@code null}, a case C cannot reach as it has no pushback
 * buffer.
 * <p>
 * Class FileHandlerIoFailureTest coded on 261205, commented in full on 261205.
 *
 * @author Rowan Crowther
 */
class FileHandlerIoFailureTest {
    @TempDir
    Path dir;

    /**
     * Passes everything to the real stream until {@code failWrites} is set, then fails every write.
     * When {@code failClose} is set, {@code close} closes the real stream and then throws.
     */
    private static final class FlakyOutput extends OutputStream {
        private final OutputStream real;
        boolean failWrites;
        boolean failClose;
        boolean closed;

        FlakyOutput(OutputStream real) {
            this.real = real;
        }

        @Override
        public void write(int b) throws IOException {
            if (failWrites) throw new IOException("No space left on device");
            real.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (failWrites) throw new IOException("No space left on device");
            real.write(b, off, len);
        }

        @Override
        public void close() throws IOException {
            closed = true;
            real.close();
            if (failClose) throw new IOException("close failed");
        }
    }

    /**
     * Yields the characters of {@code good}, then throws on every further read. When {@code
     * failClose} is set, {@code close} throws too.
     */
    private static final class FlakyInput extends InputStream {
        private final String good;
        private int given = 0;
        boolean failClose;

        FlakyInput(String good) {
            this.good = good;
        }

        @Override
        public int read() throws IOException {
            if (given >= good.length()) throw new IOException("disk error");
            return good.charAt(given++);
        }

        @Override
        public void close() throws IOException {
            if (failClose) throw new IOException("close failed");
        }
    }

    private static Object get(FileHandler fh, String name) throws ReflectiveOperationException {
        Field f = FileHandler.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(fh);
    }

    private static void set(FileHandler fh, String name, Object value) throws ReflectiveOperationException {
        Field f = FileHandler.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(fh, value);
    }

    /** Opens {@code p} for writing and puts a {@link FlakyOutput} in front of the open stream. */
    private static FlakyOutput openWithFlakyOutput(FileHandler fh) throws Exception {
        assertTrue(fh.open(FileModeEnum.MODE_WRITE, FileTypeEnum.FTYPE_TEXT));
        FlakyOutput flaky = new FlakyOutput((OutputStream) get(fh, "outputStream"));
        set(fh, "outputStream", flaky);
        return flaky;
    }

    /** Puts a read stream that yields {@code good} and then fails in the handler, as its read side. */
    private static FlakyInput putFlakyInput(FileHandler fh, String good) throws Exception {
        FlakyInput flaky = new FlakyInput(good);
        set(fh, "inputStream", new PushbackInputStream(flaky, 4));
        return flaky;
    }

    // ---- file_writec and file_write: a failed write leaves the write side open ----

    /**
     * C's failed {@code fwrite} returns false and leaves the {@code FILE *} open, and the next write
     * succeeds once there is room. {@code writeCharacter} does the same: false, the stream not
     * closed, and the next byte lands after the first.
     */
    @Test
    void failedWriteCharacterIsFalseAndLeavesTheWriteSideOpen() throws Exception {
        Path p = dir.resolve("a.txt");
        FileHandler fh = new FileHandler(p.toString());
        FlakyOutput flaky = openWithFlakyOutput(fh);
        assertTrue(fh.writeCharacter('a'));

        flaky.failWrites = true;
        assertFalse(fh.writeCharacter('b'));

        assertTrue(fh.isOpen());
        assertEquals(FileModeEnum.MODE_WRITE, fh.getFileMode());
        assertFalse(flaky.closed);
        flaky.failWrites = false;
        assertTrue(fh.writeCharacter('c'));
        assertTrue(fh.close());
        assertEquals("ac", Files.readString(p));
    }

    /** The same for {@code write}: false for the failed array, the stream left open, the next array written. */
    @Test
    void failedWriteIsFalseAndLeavesTheWriteSideOpen() throws Exception {
        Path p = dir.resolve("a.bin");
        FileHandler fh = new FileHandler(p.toString());
        FlakyOutput flaky = openWithFlakyOutput(fh);
        assertTrue(fh.write(new byte[]{1, 2}));

        flaky.failWrites = true;
        assertFalse(fh.write(new byte[]{3, 4}));

        assertTrue(fh.isOpen());
        assertEquals(FileModeEnum.MODE_WRITE, fh.getFileMode());
        assertFalse(flaky.closed);
        flaky.failWrites = false;
        assertTrue(fh.write(new byte[]{5}));
        assertTrue(fh.close());
        assertArrayEquals(new byte[]{1, 2, 5}, Files.readAllBytes(p));
    }

    // ---- file_close: a failed close is false ----

    /**
     * C's {@code file_close} returns false when {@code fclose} fails. Java does too, and leaves the
     * write side set (a difference: C has no handle to look at afterwards), so a second {@code close}
     * can try again and succeed.
     */
    @Test
    void failedCloseOfTheWriteSideIsFalseAndLeavesItSet() throws Exception {
        FileHandler fh = new FileHandler(dir.resolve("a.txt").toString());
        FlakyOutput flaky = openWithFlakyOutput(fh);
        flaky.failClose = true;

        assertFalse(fh.close());

        assertTrue(flaky.closed);
        assertTrue(fh.isOpen());
        assertEquals(FileModeEnum.MODE_WRITE, fh.getFileMode());
        flaky.failClose = false;
        assertTrue(fh.close());
        assertFalse(fh.isOpen());
    }

    /** The same for the read side: false, the read stream left set, and a second close succeeds. */
    @Test
    void failedCloseOfTheReadSideIsFalseAndLeavesItSet() throws Exception {
        Path p = dir.resolve("a.txt");
        Files.writeString(p, "abc");
        FileHandler fh = new FileHandler(p.toString());
        assertTrue(fh.open(FileModeEnum.MODE_READ, FileTypeEnum.FTYPE_TEXT));
        InputStream real = (InputStream) get(fh, "inputStream");
        FlakyInput flaky = putFlakyInput(fh, "abc");
        flaky.failClose = true;

        assertFalse(fh.close());

        assertTrue(fh.isOpen());
        assertEquals(FileModeEnum.MODE_READ, fh.getFileMode());
        flaky.failClose = false;
        assertTrue(fh.close());
        assertFalse(fh.isOpen());
        real.close();
    }

    // ---- file_readc and file_getl: a read error ends the read like the end of the file ----

    /** {@code fgetc} gives {@code EOF} on an error, so {@code file_readc} is false; here -1. */
    @Test
    void readCharacterOnAReadErrorIsMinusOne() throws Exception {
        FileHandler fh = new FileHandler(dir.resolve("a.txt").toString());
        putFlakyInput(fh, "a");

        assertEquals('a', fh.readCharacter());
        assertEquals(-1, fh.readCharacter());
    }

    /**
     * {@code file_getl} gets false from {@code file_readc} and ends the line there: the bytes so far
     * are the line, and the next call, with nothing read, is false (here {@code null}).
     */
    @Test
    void getLineOnAReadErrorReturnsTheBytesSoFarThenNull() throws Exception {
        FileHandler fh = new FileHandler(dir.resolve("a.txt").toString());
        putFlakyInput(fh, "ab");

        assertEquals("ab", fh.getLine(1024));
        assertNull(fh.getLine(1024));
    }

    /** A read error before any byte arrives is false, as {@code file_getl} returns for {@code i == 0}. */
    @Test
    void getLineOnAReadErrorBeforeAnyByteIsNull() throws Exception {
        FileHandler fh = new FileHandler(dir.resolve("a.txt").toString());
        putFlakyInput(fh, "");

        assertNull(fh.getLine(1024));
    }

    /**
     * A difference from C. The cut-off pushback needs room: a read stream with one byte of pushback
     * cannot take back the two bytes of a cut three-byte character, so {@code unread} throws and
     * {@code getLine} returns {@code null}. C has no pushback buffer and cannot reach this; the real
     * stream has four bytes of room, and {@code incompleteTailLength} never asks for more than three.
     */
    @Test
    void getLineIsNullWhenThePushbackHasNoRoom() throws Exception {
        FileHandler fh = new FileHandler(dir.resolve("a.txt").toString());
        // 'a', 'b', then the first two bytes of the euro sign E2 82 AC, filling the four-byte buffer
        byte[] data = {'a', 'b', (byte) 0xE2, (byte) 0x82, (byte) 0xAC};
        set(fh, "inputStream", new PushbackInputStream(new ByteArrayInputStream(data), 1));

        assertNull(fh.getLine(5));
    }
}
