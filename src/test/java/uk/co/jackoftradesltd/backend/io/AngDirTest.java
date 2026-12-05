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

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Unit tests for {@link AngDir}, the port of C's {@code ang_dir}/{@code my_dopen}/
 * {@code alter_ang_dir_only_files}/{@code my_dread} ({@code src/z-file.c}).
 * <p>
 * Expected values are derived from the POSIX branch of {@code my_dread} ({@code z-file.c}, the
 * {@code HAVE_DIRENT_H} arm), not from {@link AngDir} itself: files-only iteration skips anything
 * {@code S_ISDIR} reports as a directory, a {@code stat()} failure (modelled here with a broken
 * symlink) is skipped silently rather than surfaced, and once {@code only_files} is cleared the two
 * synthetic {@code "."}/{@code ".."} entries appear alongside sub-directories. Every way
 * {@code opendir()} can fail, an empty name included, gives a {@code null} handle, and an error from
 * {@code readdir()} ends the listing as its end does. The error is simulated by swapping the
 * handle's private iterator for a failing one through reflection, as there is no portable way to
 * make a real directory fail partway through a listing.
 * <p>
 * Class AngDirTest coded on 260914, extended on 261204, commented in full on 261204.
 *
 * @author Rowan Crowther
 */
class AngDirTest {

    /**
     * Reads every entry from {@code dir} until it reports exhaustion.
     *
     * @param dir the handle to drain
     * @return every name {@link AngDir#read()} produced, in order
     */
    private static List<String> drain(AngDir dir) {
        List<String> names = new ArrayList<>();
        String name = dir.read();

        while (!name.isEmpty()) {
            names.add(name);
            name = dir.read();
        }

        return names;
    }

    @Test
    void filesOnlyByDefaultSkipsSubdirectories(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("a.txt"));
        Files.createFile(root.resolve("b.txt"));
        Files.createDirectory(root.resolve("sub"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);

        assertEquals(Set.of("a.txt", "b.txt"), new HashSet<>(drain(dir)));
    }

    @Test
    void readReturnsBareFileNamesNotFullPaths(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("a.txt"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);

        String name = dir.read();
        assertEquals("a.txt", name);
        assertFalse(name.contains(root.toString()));
    }

    @Test
    void exhaustedDirectoryKeepsReturningEmptyString(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("a.txt"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);

        assertEquals("a.txt", dir.read());
        assertEquals("", dir.read());
        assertEquals("", dir.read());
    }

    @Test
    void aBrokenSymlinkIsSkippedRatherThanReturned(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("a.txt"));
        Files.createSymbolicLink(root.resolve("dangling"), root.resolve("does-not-exist"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);

        assertEquals(List.of("a.txt"), drain(dir));
    }

    @Test
    void alterOnlyFilesReturnsThePreviousValue(@TempDir Path root) {
        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);

        assertTrue(dir.alterOnlyFiles(false), "onlyFiles defaults to true, matching my_dopen()");
        assertFalse(dir.alterOnlyFiles(true));
    }

    @Test
    void clearingOnlyFilesYieldsDotAndDotDotFirst(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("a.txt"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);
        dir.alterOnlyFiles(false);

        assertEquals(".", dir.read());
        assertEquals("..", dir.read());
        assertEquals("a.txt", dir.read());
        assertEquals("", dir.read());
    }

    @Test
    void clearingOnlyFilesAlsoYieldsSubdirectories(@TempDir Path root) throws IOException {
        Files.createDirectory(root.resolve("sub"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);
        dir.alterOnlyFiles(false);

        List<String> names = drain(dir);
        assertTrue(names.contains("sub"), "sub-directories should survive once only_files is false");
    }

    @Test
    void angDirFactoryReturnsNullForAMissingDirectory(@TempDir Path root) {
        AngDir dir = AngDir.angDirFactory(root.resolve("does-not-exist").toString());

        assertNull(dir, "my_dopen() returns NULL when opendir() fails; the factory mirrors that");
    }

    /**
     * {@code opendir("")} fails with {@code ENOENT}, so {@code my_dopen("")} is {@code NULL}. The
     * working directory here is the project root, which is never empty, so a handle opened on it
     * would visibly list entries rather than look like an empty directory.
     */
    @Test
    void angDirFactoryReturnsNullForAnEmptyName() {
        assertNull(AngDir.angDirFactory(""),
                "opendir(\"\") fails in C; Path.of(\"\") would open the working directory");
    }

    @Test
    void angDirFactoryReturnsNullForANullName() {
        assertNull(AngDir.angDirFactory(null));
    }

    /** {@code opendir()} on a plain file fails with {@code ENOTDIR}, so {@code my_dopen} is NULL. */
    @Test
    void angDirFactoryReturnsNullForAPlainFile(@TempDir Path root) throws IOException {
        Path file = Files.createFile(root.resolve("a.txt"));

        assertNull(AngDir.angDirFactory(file.toString()));
    }

    @Test
    void angDirFactoryOpensDot() {
        AngDir dir = AngDir.angDirFactory(".");

        assertNotNull(dir, "opendir(\".\") succeeds in C");
        dir.close();
    }

    /**
     * {@code stat()} follows a symbolic link, so a link to a directory is {@code S_ISDIR} and is
     * skipped while {@code only_files} is set, and returned once it is cleared.
     */
    @Test
    void aSymlinkToADirectoryCountsAsADirectory(@TempDir Path root) throws IOException {
        Path target = Files.createDirectory(root.resolve("target"));
        Path listed = Files.createDirectory(root.resolve("listed"));
        Files.createFile(listed.resolve("a.txt"));
        Files.createSymbolicLink(listed.resolve("link"), target);

        AngDir filesOnly = AngDir.angDirFactory(listed.toString());
        assertNotNull(filesOnly);
        assertEquals(List.of("a.txt"), drain(filesOnly));

        AngDir withDirectories = AngDir.angDirFactory(listed.toString());
        assertNotNull(withDirectories);
        withDirectories.alterOnlyFiles(false);
        assertEquals(Set.of(".", "..", "a.txt", "link"), new HashSet<>(drain(withDirectories)));
    }

    /** {@code stat()} follows a link to a file, which is not {@code S_ISDIR}, so it is returned. */
    @Test
    void aSymlinkToAFileIsReturnedInFilesOnlyMode(@TempDir Path root) throws IOException {
        Path target = Files.createFile(root.resolve("target.txt"));
        Path listed = Files.createDirectory(root.resolve("listed"));
        Files.createSymbolicLink(listed.resolve("link"), target);

        AngDir dir = AngDir.angDirFactory(listed.toString());
        assertNotNull(dir);

        assertEquals(List.of("link"), drain(dir));
    }

    /** An empty directory in files-only mode has nothing but {@code .}/{@code ..}, both skipped. */
    @Test
    void anEmptyDirectoryReadsAsExhaustedAtOnce(@TempDir Path root) {
        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);

        assertEquals("", dir.read());
    }

    /**
     * Replace the handle's live iterator with one whose every call fails, as
     * {@code DirectoryStream}'s does when {@code readdir()} reports an I/O error.
     *
     * @param dir the handle to break
     */
    private static void breakIterator(AngDir dir) throws ReflectiveOperationException {
        Field field = AngDir.class.getDeclaredField("iterator");
        field.setAccessible(true);
        field.set(dir, new Iterator<Path>() {
            @Override
            public boolean hasNext() {
                throw new DirectoryIteratorException(new IOException("simulated readdir failure"));
            }

            @Override
            public Path next() {
                throw new DirectoryIteratorException(new IOException("simulated readdir failure"));
            }
        });
    }

    /**
     * {@code my_dread()} returns {@code false} whenever {@code readdir()} returns {@code NULL},
     * which it does on an error as well as at the end, so an error ends the listing rather than
     * escaping to the caller.
     */
    @Test
    void anIteratorErrorEndsTheListingInsteadOfThrowing(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Files.createFile(root.resolve("a.txt"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);
        breakIterator(dir);

        assertEquals("", assertDoesNotThrow(dir::read));
        assertEquals("", assertDoesNotThrow(dir::read));
    }

    /**
     * An error after some entries have already been returned still ends the listing with
     * {@code ""}, not with the last name returned.
     */
    @Test
    void anIteratorErrorAfterAnEntryStillReturnsEmpty(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Files.createFile(root.resolve("a.txt"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);
        assertEquals("a.txt", dir.read());
        breakIterator(dir);

        assertEquals("", assertDoesNotThrow(dir::read));
    }

    /**
     * On Unix, {@code my_dread()} builds each entry's path with {@code path_build()}, which reads a leaf starting
     * with {@code ~} as a home directory. For a user that does not exist the path comes out empty, {@code stat()}
     * fails and the entry is skipped; a bare {@code ~} gives the caller's own home directory, which the files-only
     * filter skips as a directory. Either way the entry is never returned.
     */
    @Test
    void aNameStartingWithATildeIsSkippedOnUnixAsInC(@TempDir Path root) throws IOException {
        assumeTrue(File.separatorChar == '/', "C only reads a leading ~ as a home directory under UNIX");
        Files.createFile(root.resolve("~zz_no_such_user_xq"));
        Files.createFile(root.resolve("~"));
        Files.createFile(root.resolve("a.txt"));

        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);

        Set<String> listed = new HashSet<>();
        for (String name = dir.read(); !name.isEmpty(); name = dir.read()) {
            listed.add(name);
        }

        assertEquals(Set.of("a.txt"), listed, "the two ~ names are skipped, leaving the ordinary file");
    }

    /** With {@code only_files} cleared, {@code .} and {@code ..} are still returned before an error. */
    @Test
    void anIteratorErrorWithDirectoriesStillYieldsDotAndDotDotFirst(@TempDir Path root)
            throws ReflectiveOperationException {
        AngDir dir = AngDir.angDirFactory(root.toString());
        assertNotNull(dir);
        dir.alterOnlyFiles(false);
        breakIterator(dir);

        assertEquals(".", dir.read());
        assertEquals("..", dir.read());
        assertEquals("", assertDoesNotThrow(dir::read));
    }
}
