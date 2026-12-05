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

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Unit tests for {@link SavefileGetterImpl}, the port of C's {@code struct
 * savefile_getter_impl} together with {@code got_savefile()} ({@code
 * src/ui-game.c}).
 * <p>
 * Expected values are derived from {@code got_savefile()} itself, not from
 * the Java implementation: a directory that fails to open returns {@code
 * false} immediately and keeps doing so on every later call (the {@code *pg
 * == NULL} set-up branch, then the {@code d == NULL} re-entry guard); an
 * opened-but-empty directory breaks out of the read loop on the first {@code
 * my_dread()} and, once closed, also returns {@code false} from then on; each
 * present entry is reported {@code true} once before the next call moves on
 * to the following entry, with {@code have_details} set and {@code fnam}
 * holding the entry's name, and {@code have_details} cleared when the
 * directory runs out; each entry's path is built with {@code path_build()},
 * which adds a separator when the save directory lacks one, so a path with no
 * trailing separator still reaches the file; sub-directories are skipped,
 * since {@link AngDir} defaults to files-only iteration matching {@code
 * my_dread()}'s {@code S_ISDIR} check ({@code z-file.c}). Every test points
 * {@code AngbandDirs.ANGBAND_DIRS.SAVE} at a {@code @TempDir} and restores the
 * original path afterwards, since that path is process-wide state.
 * <p>
 * The getter has no accessor for {@code details} or {@code haveDetails} until
 * {@code get_savefile_details()} is ported, so the tests that pin them read the
 * private fields by reflection.
 * <p>
 * The two log tests pin the one place the port is deliberately louder than C.
 * {@code got_savefile()} reports nothing on any path, so a getter whose
 * directory never opened logs an error on every call (a Java addition, with no
 * C value to derive it from), while a getter that opened its directory, or has
 * drained it, logs nothing, as C does. The log is the only observable
 * behaviour of that addition, so it is asserted on directly.
 * <p>
 * Class SavefileGetterImplTest coded on 260915, commented in full on 261205,
 * updated on 261205 when the details and separator-less path tests were added,
 * and again on 261205 when the {@code haveSaveDir} tests were added, and
 * once more on 261205 when the each-name-once and unreadable-file tests were
 * added, on 261205 when the log tests were added, and finally on 261205 when
 * the plain-file save directory, zero offset and tilde-name tests were added.
 *
 * @author Rowan Crowther
 */
class SavefileGetterImplTest {

    /**
     * One captured log record: the level it was logged at and its formatted text.
     */
    private record Logged(Level level, String text) {
    }

    /**
     * A log4j appender that keeps what {@link SavefileGetterImpl} logs instead of writing it anywhere.
     */
    private static final class Recorder extends AbstractAppender {
        private final List<Logged> events = new CopyOnWriteArrayList<>();

        Recorder() {
            super("SavefileGetterImplTestRecorder", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            events.add(new Logged(event.getLevel(), event.getMessage().getFormattedMessage()));
        }
    }

    private String originalSavePath;
    private Logger getterLogger;
    private Recorder recorder;

    @BeforeEach
    void attachRecorder() {
        getterLogger = (Logger) LogManager.getLogger(SavefileGetterImpl.class);
        recorder = new Recorder();
        recorder.start();
        getterLogger.addAppender(recorder);
    }

    @AfterEach
    void detachRecorder() {
        getterLogger.removeAppender(recorder);
        recorder.stop();
    }

    private static void pointSaveDirAt(Path dir) {
        AngbandDirs.ANGBAND_DIRS.SAVE.setPath(dir.toString() + File.separator);
    }

    private static Object readPrivateField(SavefileGetterImpl getter, String name) throws ReflectiveOperationException {
        Field field = SavefileGetterImpl.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(getter);
    }

    @BeforeEach
    void rememberOriginalSavePath() {
        originalSavePath = AngbandDirs.ANGBAND_DIRS.SAVE.getPath();
    }

    @AfterEach
    void restoreOriginalSavePath() {
        AngbandDirs.ANGBAND_DIRS.SAVE.setPath(originalSavePath);
    }

    @Test
    void gotSavefileReturnsFalseRepeatedlyWhenTheDirectoryCannotBeOpened(@TempDir Path root) {
        pointSaveDirAt(root.resolve("does-not-exist"));

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertFalse(getter.gotSavefile(),
                "my_dopen() failing returns false immediately");
        assertFalse(getter.gotSavefile(),
                "a repeat call must still return false, not throw (the d == NULL re-entry guard)");
    }

    @Test
    void gotSavefileLogsAnErrorOnEveryCallWhenTheDirectoryCannotBeOpened(@TempDir Path root) {
        pointSaveDirAt(root.resolve("does-not-exist"));

        SavefileGetterImpl getter = new SavefileGetterImpl();
        getter.gotSavefile();
        getter.gotSavefile();

        assertEquals(List.of(
                        new Logged(Level.ERROR, "Savefile directory could not be opened"),
                        new Logged(Level.ERROR, "Savefile directory could not be opened")),
                recorder.events,
                "C is silent here; the Java addition logs once per call because nothing records it was reported");
    }

    @Test
    void gotSavefileLogsNothingWhenTheDirectoryOpenedOrHasBeenDrained(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("1.PlayerOne"));
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();
        assertTrue(getter.gotSavefile(), "the one savefile is found");
        assertFalse(getter.gotSavefile(), "the directory is drained");
        assertFalse(getter.gotSavefile(), "a call after the drain takes the d == NULL re-entry guard");

        assertEquals(List.of(), recorder.events,
                "got_savefile() reports nothing on a found entry, the drain, or a call after it");
    }

    @Test
    void gotSavefileReturnsFalseWhenTheSaveDirectoryIsAPlainFile(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Path notADirectory = Files.createFile(root.resolve("savedir"));
        pointSaveDirAt(notADirectory);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertFalse((Boolean) readPrivateField(getter, "haveSaveDir"),
                "opendir() on a plain file fails (ENOTDIR), so my_dopen() returns NULL and have_savedir stays zero");
        assertFalse(getter.gotSavefile(), "a failed my_dopen() makes got_savefile() return false");
    }

    @Test
    void detailsOffsetIsZeroWhetherOrNotTheDirectoryOpened(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        pointSaveDirAt(root.resolve("does-not-exist"));
        SavefileGetterImpl failed = new SavefileGetterImpl();
        assertEquals(0, ((SavefileDetails) readPrivateField(failed, "details")).getOffset(),
                "the zeroed struct has foff 0 even when my_dopen() failed");

        Files.createFile(root.resolve("1.PlayerOne"));
        pointSaveDirAt(root);
        SavefileGetterImpl opened = new SavefileGetterImpl();
        assertTrue(opened.gotSavefile(), "the one savefile is found");
        assertEquals(0, ((SavefileDetails) readPrivateField(opened, "details")).getOffset(),
                "without SETGID the open branch sets details.foff = 0, and nothing later changes it");
    }

    @Test
    void gotSavefileNeverReportsANameStartingWithATilde(@TempDir Path root) throws IOException {
        assumeTrue(File.separatorChar == '/', "C only reads a leading ~ as a home directory under UNIX");
        Files.createFile(root.resolve("~zz_no_such_user_xq"));
        Files.createFile(root.resolve("~"));
        Files.createFile(root.resolve("1.PlayerOne"));
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertTrue(getter.gotSavefile(), "the ordinary savefile is found");
        assertFalse(getter.gotSavefile(),
                "my_dread() cannot stat the home-expanded ~ paths and skips them, so nothing else is reported");
    }

    @Test
    void haveSaveDirIsFalseWhenTheDirectoryCannotBeOpened(@TempDir Path root) throws ReflectiveOperationException {
        pointSaveDirAt(root.resolve("does-not-exist"));

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertFalse((Boolean) readPrivateField(getter, "haveSaveDir"),
                "have_savedir is set only inside the successful my_dopen() branch, so a failed open leaves it zero");
        getter.gotSavefile();
        assertFalse((Boolean) readPrivateField(getter, "haveSaveDir"),
                "got_savefile() on a never-opened getter does not set have_savedir");
    }

    @Test
    void haveSaveDirStaysTrueOnceTheDirectoryIsDrained(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Files.createFile(root.resolve("1.PlayerOne"));
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertTrue((Boolean) readPrivateField(getter, "haveSaveDir"),
                "a successful my_dopen() sets have_savedir");
        assertTrue(getter.gotSavefile(), "the one savefile is found");
        assertFalse(getter.gotSavefile(), "the directory is drained and closed");
        assertTrue((Boolean) readPrivateField(getter, "haveSaveDir"),
                "C never clears have_savedir, even after my_dclose()");
    }

    @Test
    void gotSavefileReturnsFalseRepeatedlyForAnEmptyDirectory(@TempDir Path root) {
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertFalse(getter.gotSavefile(),
                "no_entry on the first my_dread() breaks the loop");
        assertFalse(getter.gotSavefile(),
                "a repeat call after exhaustion must not touch the closed directory again "
                        + "(the d == NULL re-entry guard)");
    }

    @Test
    void gotSavefileReturnsTrueOnceForEachSavefileThenFalse(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("1.PlayerOne"));
        Files.createFile(root.resolve("2.PlayerTwo"));
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertTrue(getter.gotSavefile(), "first entry found");
        assertTrue(getter.gotSavefile(), "second entry found");
        assertFalse(getter.gotSavefile(), "directory drained after both entries");
    }

    @Test
    void gotSavefileReportsEachNameExactlyOnceAndStaysFalseAfterTheDrain(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Files.createFile(root.resolve("1.PlayerOne"));
        Files.createFile(root.resolve("2.PlayerTwo"));
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();
        Set<String> seen = new HashSet<>();

        assertTrue(getter.gotSavefile(), "first entry found");
        seen.add(((SavefileDetails) readPrivateField(getter, "details")).getFileName());
        assertTrue(getter.gotSavefile(), "second entry found");
        seen.add(((SavefileDetails) readPrivateField(getter, "details")).getFileName());

        assertEquals(Set.of("1.PlayerOne", "2.PlayerTwo"), seen,
                "each call replaces fnam with the next entry, so the two calls give two different names");

        assertFalse(getter.gotSavefile(), "the directory is drained");
        assertFalse(getter.gotSavefile(), "a call after the drain takes the d == NULL re-entry guard");
        assertFalse((Boolean) readPrivateField(getter, "haveDetails"),
                "the re-entry guard asserts have_details is already clear");
    }

    @Test
    void gotSavefileStillReturnsTrueForAFileThatCannotBeOpened(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Path unreadable = Files.createFile(root.resolve("1.PlayerOne"));
        assertTrue(unreadable.toFile().setReadable(false), "the test needs to make the file unreadable");
        assumeFalse(Files.isReadable(unreadable), "running as a user that ignores file permissions");
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertTrue(getter.gotSavefile(),
                "savefile_get_description() returning NULL does not stop got_savefile() reporting the entry");
        SavefileDetails details = (SavefileDetails) readPrivateField(getter, "details");
        assertEquals("1.PlayerOne", details.getFileName());
        assertNull(details.getDescription(),
                "string_make(NULL) returns NULL, so desc is NULL when the file will not open");
        assertTrue((Boolean) readPrivateField(getter, "haveDetails"), "the entry still sets have_details");
    }

    @Test
    void gotSavefileSkipsSubdirectoriesInTheSaveDirectory(@TempDir Path root) throws IOException {
        Files.createDirectory(root.resolve("sub"));
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertFalse(getter.gotSavefile(),
                "AngDir defaults to files-only, matching my_dread()'s S_ISDIR skip (z-file.c)");
    }

    @Test
    void gotSavefilePopulatesDetailsForTheEntryFoundAndClearsHaveDetailsWhenDrained(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Files.createFile(root.resolve("1.PlayerOne"));
        pointSaveDirAt(root);

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertFalse((Boolean) readPrivateField(getter, "haveDetails"),
                "a fresh getter has not found anything yet, as the zeroed have_details");

        assertTrue(getter.gotSavefile(), "the one savefile is found");
        SavefileDetails details = (SavefileDetails) readPrivateField(getter, "details");
        assertTrue((Boolean) readPrivateField(getter, "haveDetails"),
                "a found entry sets have_details");
        assertEquals("1.PlayerOne", details.getFileName(),
                "fnam holds the entry's name, without the directory");
        assertNotNull(details.getDescription(),
                "savefile_get_description() gives a string for a file that opens, never NULL");

        assertFalse(getter.gotSavefile(), "the directory is drained");
        assertFalse((Boolean) readPrivateField(getter, "haveDetails"),
                "running out of entries clears have_details");
    }

    @Test
    void gotSavefileFindsTheFileWhenTheSaveDirectoryHasNoTrailingSeparator(@TempDir Path root)
            throws IOException, ReflectiveOperationException {
        Files.createFile(root.resolve("1.PlayerOne"));
        // A -d override stores the path as given, so no separator is added by the caller.
        AngbandDirs.ANGBAND_DIRS.SAVE.setPath(root.toString());

        SavefileGetterImpl getter = new SavefileGetterImpl();

        assertTrue(getter.gotSavefile(), "the directory listing does not depend on the separator");
        SavefileDetails details = (SavefileDetails) readPrivateField(getter, "details");
        assertNotNull(details.getDescription(),
                "path_build() inserts the separator, so the file opens and has a description; "
                        + "a missing separator would join the names and give NULL");
    }
}
