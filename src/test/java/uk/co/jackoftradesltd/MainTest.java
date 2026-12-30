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

package uk.co.jackoftradesltd;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.Channels;
import uk.co.jackoftradesltd.channel.EDTChannel;
import uk.co.jackoftradesltd.channel.StartupOptions;
import uk.co.jackoftradesltd.channel.UIChannel;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;
import uk.co.jackoftradesltd.channel.enums.CoreLifecycleEvent;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.channel.uichannel.UISender;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Unit tests for {@code Main}: mostly {@code checkDirectoryOption}, the validation behind the
 * {@code -d<dir>=<path>} switch - C's {@code change_path()} ({@code [C] src/main.c}) - plus the
 * switches that end in the usage window, the {@code -l} savefile list, and the UI half's crash path
 * ({@link TheUiHalfsCrashPath}).
 *
 * <p>These exist because the three rejection branches were previously untestable. The check used to
 * live inline in {@code main}, ending each failure in {@code System.exit(1)}, so any test that
 * reached one took the test worker down with it. Splitting the decision (this method, which returns
 * a message) from the consequence ({@code main}, which logs, prints and exits) is what makes them
 * reachable, and these tests are the reason that split exists.
 *
 * <p>The method checks an override without applying it: it never changes an {@code ANGBAND_DIRS}
 * path, so the {@code -d} tests need no teardown. {@link #aValidOptionChangesNothing} pins that,
 * since it is the property the separation depends on. It does write to the file system - a missing
 * path is created, as C's {@code dir_create()} does - which is why those tests work under a
 * {@code @TempDir}. The crash-path tests in {@link TheUiHalfsCrashPath} have their own setup and
 * teardown.
 *
 * <p>Several of these pin the behaviour of {@link String#split(String, int)} at the edges rather than anything
 * the port chose. That is deliberate: the arity check is the only thing standing between a
 * malformed argument and an {@code ArrayIndexOutOfBoundsException} two lines later in
 * {@code main}. The split takes a limit of 2, which changes those edges considerably from the
 * unlimited form - a trailing empty is kept rather than dropped, so {@code -dsave=} now reaches
 * the path check with an empty path instead of failing on arity, and a path containing
 * {@code '='} survives intact rather than splitting into three. Both are pinned below.
 *
 * @author Rowan Crowther
 */
class MainTest {

    // ---- accepted ---------------------------------------------------------

    /**
     * A well-formed override of a known directory onto a path that exists is accepted, and says so
     * by returning {@code null} rather than an empty string.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     */
    @Test
    void aWellFormedOverrideOfAKnownDirectoryIsAccepted(@TempDir Path tempDir) {
        assertNull(Main.checkDirectoryOption("-dsave=" + tempDir),
                "a known name and an existing path is the whole of what -d requires");
    }

    /**
     * Every name in {@link AngbandDirs.ANGBAND_DIRS} is accepted on the command line.
     *
     * <p>This is the test that would have caught the drift the {@code AngbandDirs} class comment
     * describes, where one directory was spelled {@code "archives"} in the accepting switch and
     * {@code "archive"} in the enum, so that override was taken and silently dropped. Driving the
     * check from {@code values()} means a new directory is covered by existing.
     *
     * <p>Matches on {@link AngbandDirs.ANGBAND_DIRS#getName()}, never {@code name()} - the two
     * differ for {@code PREF}, which is written {@code "pref"} and points at the customise
     * directory.
     *
     * @param dir     the directory constant under test
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     */
    @ParameterizedTest
    @EnumSource(AngbandDirs.ANGBAND_DIRS.class)
    void everyKnownDirectoryNameIsAcceptedOnTheCommandLine(AngbandDirs.ANGBAND_DIRS dir,
                                                           @TempDir Path tempDir) {
        assertNull(Main.checkDirectoryOption("-d" + dir.getName() + "=" + tempDir),
                dir.getName() + " is a real directory name and must be accepted");
    }

    /**
     * A known directory's name is matched case-insensitively - the port of C's {@code my_stricmp}
     * comparison in {@code change_path()} ({@code [C] src/main.c}), which upper-cases both sides
     * before comparing ({@code [C] src/z-util.c}). {@code SAVE} is used rather than a made-up
     * example because it is the mistake a player is most likely to make.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     */
    @Test
    void aKnownDirectoryNameIsMatchedCaseInsensitively(@TempDir Path tempDir) {
        assertNull(Main.checkDirectoryOption("-dSAVE=" + tempDir),
                "-d matches names case-insensitively, the same as C's my_stricmp");
    }

    /**
     * Checking an option does not apply it. The method reports and returns; {@code main} is what
     * acts on the answer.
     *
     * <p>The separation is the point of the extraction, and it is also what lets every other test
     * here run without teardown - {@code ANGBAND_DIRS} constants are process-wide and mutable, so a
     * check that quietly repointed one would leak into every test that ran afterwards in the same
     * JVM.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     */
    @Test
    void aValidOptionChangesNothing(@TempDir Path tempDir) {
        String before = AngbandDirs.ANGBAND_DIRS.SAVE.getPath();

        Main.checkDirectoryOption("-dsave=" + tempDir);

        assertEquals(before, AngbandDirs.ANGBAND_DIRS.SAVE.getPath(),
                "checkDirectoryOption must not apply the override it is validating");
    }

    // ---- rejected: malformed ---------------------------------------------

    /**
     * An argument that does not split into exactly a name and a path is rejected, and the message
     * quotes what was typed and the shape that was wanted.
     *
     * <p>With a limit of 2 there is only one way to come back with fewer than two parts: no
     * {@code '='} anywhere. {@code -dsave} is that case with a name, {@code -d} is that case with
     * nothing at all - the substring is empty, and splitting an empty string yields one empty part
     * rather than none. Either would index past the end of the array in {@code main} if this check
     * let it through.
     *
     * <p>The two arguments that used to be here, {@code -dsave=} and {@code -d=}, no longer fail
     * arity: the limit keeps the trailing empty, so both yield two parts and fall through. They are
     * caught one line later instead, by the empty-path guard - see
     * {@link #anEmptyPathIsRejectedRatherThanTakenAsTheWorkingDirectory}.
     *
     * <p>Asserting on the quoted argument rather than the whole sentence: the contract worth pinning
     * is that the player is told what they typed, not the exact wording around it.
     *
     * @param arg the malformed argument
     */
    @ParameterizedTest
    @ValueSource(strings = {"-dsave", "-d"})
    void anArgumentThatIsNotNameEqualsPathIsRejected(String arg) {
        String message = Main.checkDirectoryOption(arg);

        assertNotNull(message, arg + " does not split into a name and a path");
        assertTrue(message.contains("'" + arg + "'"),
                "the message must quote what was actually typed, so it can be corrected: " + message);
        assertTrue(message.contains("-d<dir>=<path>"),
                "the message must show the shape that was wanted: " + message);
    }

    /**
     * A path containing an equals sign is accepted whole, because the split takes a limit of 2 and
     * so stops at the first separator.
     *
     * <p>An accepted deviation (decided 261203; {@code docs/Accepted_Deviations.md}, "Main"), and
     * this is its one pin. C's {@code change_path()} ({@code [C] src/main.c}) splits with
     * {@code strtok(..., "=")}, so its path ends at the next {@code '='}: {@code -dsave=/tmp/a=b}
     * gives C the path {@code /tmp/a}, and {@code -dsave==/tmp} gives it {@code /tmp}, because
     * {@code strtok} skips the extra {@code '='}. Java keeps everything after the first
     * {@code '='}, so it takes {@code /tmp/a=b} and {@code =/tmp}.
     *
     * <p>{@code main} splits again, with the same limit, before calling
     * {@code AngbandDirs.setDirectory}, so the path it installs is the one checked here.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     * @throws IOException if the temporary directory cannot be created
     */
    @Test
    void aPathContainingAnEqualsSignIsAccepted(@TempDir Path tempDir) throws IOException {
        Path awkward = Files.createDirectory(tempDir.resolve("a=b"));

        assertNull(Main.checkDirectoryOption("-dsave=" + awkward),
                "the limit of 2 stops at the first '=', so the rest is the path: " + awkward);
    }

    /**
     * An empty path is rejected outright, rather than resolving to the working directory.
     *
     * <p>A regression test for a hole that was open for part of 2026-08-10, between the split
     * gaining its limit of 2 and the {@code dirs[1].isEmpty()} guard being added. The unlimited
     * split had dropped the trailing empty, so {@code -dsave=} came back with one part and was
     * caught on arity; keeping it meant two parts, a name that checked out, and a path of
     * {@code ""}. The path check passed anyway, because {@code Paths.get("").toFile().isDirectory()}
     * is <em>true</em> - Java resolves the empty abstract pathname against the process working
     * directory, so the question being asked was "is the working directory a directory", which it
     * always is. {@code -dsave=} silently installed the launch directory as the save directory.
     *
     * <p>That is the {@link #aPlainFileIsRejectedWhereADirectoryIsRequired} failure mode again, and
     * worse for being plausible to type: the mistake surfaces later and elsewhere, when a loader
     * opens a file under the wrong root. Nothing about the resulting {@code File} distinguishes the
     * case, which is why the guard has to run before {@code Paths.get} is ever reached, and why the
     * ordering is what this test protects.
     *
     * <p>{@code -d=} is empty on both sides. It is here rather than with the name tests because the
     * path guard comes first, so this is the branch it actually takes.
     *
     * @param arg an argument whose path half is empty
     */
    @ParameterizedTest
    @ValueSource(strings = {"-dsave=", "-d="})
    void anEmptyPathIsRejectedRatherThanTakenAsTheWorkingDirectory(String arg) {
        String message = Main.checkDirectoryOption(arg);

        assertNotNull(message, arg + " names no path, and the empty path is not an override");
        assertTrue(message.contains("-d<dir>=<path>"),
                "the message must show the shape that was wanted: " + message);
    }

    // ---- rejected: unknown name ------------------------------------------

    /**
     * A name that is not one of the game's directories is rejected, and the message names it.
     *
     * <p>{@code "archives"} and {@code "gamedata "} are here on purpose: matching is
     * case-insensitive (see {@link #aKnownDirectoryNameIsMatchedCaseInsensitively}), not
     * approximate, so neither the plural nor the trailing space is close enough to count.
     *
     * @param name the unknown directory name
     */
    @ParameterizedTest
    @ValueSource(strings = {"nosuchdir", "archives", "gamedata "})
    void anUnknownDirectoryNameIsRejectedAndNamed(String name) {
        String message = Main.checkDirectoryOption("-d" + name + "=/tmp");

        assertNotNull(message, name + " is not a directory this game knows");
        assertTrue(message.contains(name),
                "the message must name the directory it rejected: " + message);
    }

    /**
     * An empty name is rejected as unknown, not as malformed - {@code "=/tmp"} splits into two parts,
     * the first of them empty, so it clears the arity check and fails on the lookup instead.
     *
     * <p>The path has to be non-empty for this test to reach the lookup at all. The empty-path guard
     * runs first, so {@code -d=}, which is empty on both sides, is rejected for its path and never
     * reaches the name check - that ordering is pinned in
     * {@link #anEmptyPathIsRejectedRatherThanTakenAsTheWorkingDirectory}, not here.
     */
    @Test
    void anEmptyDirectoryNameIsRejected() {
        String message = Main.checkDirectoryOption("-d=/tmp");

        assertNotNull(message, "an empty name matches no directory");
        assertFalse(message.contains("-d<dir>=<path>"),
                "it splits into two parts with a usable path, so it is past both earlier checks: " + message);
    }

    // ---- rejected: missing path ------------------------------------------

    /**
     * A known directory pointed at a path that does not yet exist is accepted, and the path is
     * created - the port of C's {@code dir_create(dirpath)} call in {@code change_path()}
     * ({@code [C] src/main.c}), which creates the directory, and any missing parent segments,
     * rather than requiring it to already be there.
     *
     * <p>The path is built under a temporary directory rather than hard-coded, so the test does not
     * depend on some absolute path being absent from the machine it runs on.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     */
    @Test
    void aPathThatDoesNotExistIsCreated(@TempDir Path tempDir) {
        Path missing = tempDir.resolve("no-such-directory");

        assertNull(Main.checkDirectoryOption("-dsave=" + missing),
                "a missing path is created, not rejected, matching C's dir_create()");
        assertTrue(Files.isDirectory(missing),
                "checkDirectoryOption must actually create the directory it validated");
    }

    /**
     * The checks run in order: an unknown name is reported even when the path is also missing.
     *
     * <p>Worth pinning because reporting only the first problem is a choice. A player who typed both
     * wrong is told about the name, fixes it, and is then told about the path - which is the
     * behaviour C has too, since its checks are sequential and each one quits.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     */
    @Test
    void theNameIsCheckedBeforeThePath(@TempDir Path tempDir) {
        String missing = tempDir.resolve("also-missing").toString();

        String message = Main.checkDirectoryOption("-dnosuchdir=" + missing);

        assertNotNull(message, "both halves are wrong, so this cannot be accepted");
        assertTrue(message.contains("nosuchdir"),
                "the name is checked first, so the name is what gets reported: " + message);
        assertFalse(message.contains(missing),
                "only the first problem found is reported: " + message);
    }

    /**
     * A path whose parents are missing as well is created, parents and all - C's
     * {@code dir_create()} ({@code [C] src/z-file.c}) walks the path and makes each missing segment
     * before the last one.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     */
    @Test
    void aPathWithMissingParentsIsCreatedWhole(@TempDir Path tempDir) {
        Path nested = tempDir.resolve("missing-parent").resolve("missing-child");

        assertNull(Main.checkDirectoryOption("-dsave=" + nested),
                "C's dir_create makes every missing segment, so this is not an error");
        assertTrue(Files.isDirectory(nested),
                "the leaf and its missing parent must both now exist");
    }

    // ---- rejected: a plain file -------------------------------------------

    /**
     * A plain file is rejected where a directory is required. {@code checkDirectoryOption} asks
     * {@code File.isDirectory()}, not {@code File.exists()}, so a plain file goes on to the create
     * step, and creating a directory over an existing file fails.
     *
     * <p>A regression test for a hole that was open until 2026-08-09. {@code exists()} is true of a
     * regular file, so {@code -dsave=<some file>} used to be accepted and installed, and nothing
     * went wrong at the point of the mistake. It surfaced much later and much further away, when the
     * first loader built a name under it, opened {@code .../not-a-directory/constants.txt}, and
     * reported a missing data file with nothing left to connect that back to the {@code -d} that
     * caused it.
     *
     * <p>C refuses it too. {@code dir_create()} ({@code [C] src/z-file.c}) finds no directory there
     * and calls {@code mkdir} on the path, which fails because the file exists, so
     * {@code change_path()} ({@code [C] src/main.c}) quits with {@code Cannot create}.
     *
     * @param tempDir a directory that certainly exists, supplied and removed by JUnit
     * @throws IOException if the temporary file cannot be created
     */
    @Test
    void aPlainFileIsRejectedWhereADirectoryIsRequired(@TempDir Path tempDir) throws IOException {
        Path file = Files.createFile(tempDir.resolve("not-a-directory"));

        assertNotNull(Main.checkDirectoryOption("-dsave=" + file),
                "a regular file is not a directory: the check needs isDirectory(), not exists()");
    }

    // ---- arg parsing: trailing characters -----------------------------------

    /**
     * A single-letter switch with trailing characters after it is rejected exactly like an
     * unknown switch - the port of C's post-switch {@code if (*arg) goto usage;}
     * ({@code [C] src/main.c}), which every case reaching it (none of {@code c}/{@code n}/
     * {@code w}/{@code g} {@code continue}s) shares. {@code -u} and {@code -d} are excluded
     * because they consume what follows the letter rather than rejecting it.
     *
     * <p>Calling {@link Main#main} directly is safe for exactly these arguments: each ends the
     * method inside the parsing loop, before {@code Channels.create()} and the two threads it
     * feeds, so nothing here starts the game. The usage window it opens is detected the same way
     * {@link TheUiHalfsCrashPath} detects the game window - through {@link Frame#getFrames()} -
     * and disposed afterwards so it does not leak into another test.
     *
     * @param arg a well-formed switch letter with something appended after it
     */
    @ParameterizedTest
    @ValueSource(strings = {"-cx", "-nx", "-wx", "-gx"})
    void aTrailingCharacterAfterASingleLetterSwitchIsRejected(String arg) {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: usage opens a JFrame");

        String shown = runMainAndReadTheTextWindow(arg);

        assertTrue(shown.startsWith(USAGE_FIRST_LINE),
                arg + " must fall through to usage, the same as an unknown switch: " + shown);
    }

    /**
     * Everything else C sends to {@code usage}: a {@code -u} with no name ({@code if (!*arg) goto
     * usage}), an unknown switch letter (the {@code default} case), a lone {@code -} (a switch on
     * {@code '\0'}, which is the {@code default} too), and a word that is not a switch at all
     * ({@code if (*arg++ != '-') goto usage}). All in {@code main()} ({@code [C] src/main.c}).
     *
     * @param arg an argument that asks for the usage text rather than setting anything
     */
    @ParameterizedTest
    @ValueSource(strings = {"-u", "-x", "-", "word"})
    void anArgumentCDoesNotTakeOpensTheUsageWindow(String arg) {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: usage opens a JFrame");

        String shown = runMainAndReadTheTextWindow(arg);

        assertTrue(shown.startsWith(USAGE_FIRST_LINE),
                arg + " must show the usage text: " + shown);
    }

    // ---- -l: the savefile list ----------------------------------------------

    /**
     * An empty save directory gets the one line C's {@code list_saves()} ({@code [C] src/main.c})
     * prints when {@code got_savefile} finds nothing, and no header or footer.
     *
     * @param tempDir an empty directory standing in for the save directory
     * @throws Exception if {@code listSaves} cannot be reached by reflection
     */
    @Test
    void anEmptySaveDirectoryListsNoSavefiles(@TempDir Path tempDir) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: -l opens a JFrame");

        String shown = listSavesFrom(tempDir.toString());

        assertEquals("There are no savefiles you can use.\n", shown);
    }

    /**
     * A save directory with one file gets C's header, the name, and C's footer. A sub-directory is
     * not listed, since the savefile scan reads plain files only.
     *
     * <p>C also pads each name to 15 columns after a leading space and adds the savefile's
     * description, which needs the savefile reader; that is later-chapter work, so this pins only
     * the framing and the name.
     *
     * @param tempDir a directory standing in for the save directory
     * @throws Exception if the files cannot be made or {@code listSaves} cannot be reached
     */
    @Test
    void aSaveDirectoryWithOneFileListsItBetweenHeaderAndFooter(@TempDir Path tempDir) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: -l opens a JFrame");
        Files.createFile(tempDir.resolve("PLAYER"));
        Files.createDirectory(tempDir.resolve("not-a-save"));

        String shown = listSavesFrom(tempDir.toString());

        assertEquals("Savefiles you can use are:\nPLAYER\n\nUse angband -u<name> to use savefile <name>.",
                shown);
    }

    /**
     * A save directory that cannot be opened is reported, not listed as empty. C's
     * {@code list_saves()} ({@code [C] src/main.c}) quits with
     * {@code Cannot open savefile directory} when {@code got_savefile_dir} is false.
     *
     * @param tempDir a directory under which nothing called {@code absent} exists
     * @throws Exception if {@code listSaves} cannot be reached by reflection
     */
    @Test
    void aSaveDirectoryThatCannotBeOpenedIsReported(@TempDir Path tempDir) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: -l opens a JFrame");

        String shown = listSavesFrom(tempDir.resolve("absent").toString());

        assertTrue(shown.startsWith("Cannot open savefile directory"),
                "C reports the directory, it does not call it empty: " + shown);
    }

    /**
     * {@code -l} with text after the letter still lists. C's {@code main()} ({@code [C]
     * src/main.c}) calls {@code list_saves()} and {@code exit(0)} from inside the {@code switch},
     * so the post-switch {@code if (*arg) goto usage} is never reached for it.
     *
     * @param tempDir an empty directory standing in for the save directory
     */
    @Test
    void trailingTextAfterLStillListsTheSavefiles(@TempDir Path tempDir) {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: -l opens a JFrame");
        String original = AngbandDirs.ANGBAND_DIRS.SAVE.getPath();
        try {
            AngbandDirs.ANGBAND_DIRS.SAVE.setPath(tempDir.toString());

            String shown = runMainAndReadTheTextWindow("-lfoo");

            assertEquals("There are no savefiles you can use.\n", shown);
        } finally {
            AngbandDirs.ANGBAND_DIRS.SAVE.setPath(original);
        }
    }

    /**
     * {@code -g3} reaches usage. C's {@code -g} case does read the number with {@code atoi} into
     * {@code arg_graphics}, but it {@code break}s without advancing past it, so the post-switch
     * {@code if (*arg) goto usage} ({@code [C] src/main.c}) still sees the {@code 3}.
     */
    @Test
    void aGraphicsNumberAfterGReachesUsageAsInC() {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: usage opens a JFrame");

        String shown = runMainAndReadTheTextWindow("-g3");

        assertTrue(shown.startsWith(USAGE_FIRST_LINE), "-g3 must show the usage text: " + shown);
    }

    /**
     * The usage text lists the thirteen {@code -d} names in the order of C's
     * {@code change_path_values} table ({@code [C] src/main.c}), each on a line of its own
     * starting with four spaces.
     */
    @Test
    void theUsageListsTheDirectoriesInCsOrder() {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: usage opens a JFrame");

        String shown = runMainAndReadTheTextWindow("-h");

        List<String> names = shown.lines()
                .filter(line -> line.startsWith("    ") && line.contains(" (default is "))
                .map(line -> line.substring(4, line.indexOf(' ', 4)))
                .toList();
        assertEquals(List.of("scores", "gamedata", "screens", "help", "pref", "fonts", "tiles",
                "sounds", "icons", "user", "save", "panic", "archive"), names);
    }

    /**
     * A {@code -d} earlier on the command line is in force when a later {@code -h} prints the
     * usage. C's usage loop prints {@code *change_path_values[i].path}, which {@code change_path()}
     * has already replaced ({@code [C] src/main.c}). Java adds a trailing separator to the path
     * (see {@code Main.main}), so only the path's start is pinned.
     *
     * @param tempDir the directory the save path is pointed at
     */
    @Test
    void anEarlierDOptionShowsInTheUsageText(@TempDir Path tempDir) {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: usage opens a JFrame");
        String original = AngbandDirs.ANGBAND_DIRS.SAVE.getPath();
        try {
            String shown = runMainWithArgsAndReadTheTextWindow("-dsave=" + tempDir, "-h");

            assertTrue(shown.contains("    save (default is " + tempDir),
                    "the usage text must show the overridden save path: " + shown);
        } finally {
            AngbandDirs.ANGBAND_DIRS.SAVE.setPath(original);
        }
    }

    /**
     * A {@code -d} earlier on the command line is in force when a later {@code -l} lists. C's
     * {@code list_saves()} opens {@code ANGBAND_DIR_SAVE}, which {@code change_path()} has
     * already replaced ({@code [C] src/main.c}).
     *
     * @param tempDir the directory the save path is pointed at
     * @throws IOException if the savefile cannot be made
     */
    @Test
    void anEarlierDOptionIsTheDirectoryLLists(@TempDir Path tempDir) throws IOException {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: -l opens a JFrame");
        Files.createFile(tempDir.resolve("Rowan"));
        String original = AngbandDirs.ANGBAND_DIRS.SAVE.getPath();
        try {
            String shown = runMainWithArgsAndReadTheTextWindow("-dsave=" + tempDir, "-l");

            assertEquals("Savefiles you can use are:\nRowan\n\nUse angband -u<name> to use savefile <name>.",
                    shown);
        } finally {
            AngbandDirs.ANGBAND_DIRS.SAVE.setPath(original);
        }
    }

    /**
     * Pins parked behaviour ({@code docs/Parked.md}, "Command line"): {@code -f}, {@code --} and
     * {@code -m<sys>} reach usage here. C's {@code main()} ({@code [C] src/main.c}) takes all
     * three: {@code -f} sets {@code arg_force_name}, {@code --} stops option processing, and
     * {@code -m} names the display module. Flip this when they are ported.
     *
     * @param arg a switch C accepts and Java does not yet
     */
    @ParameterizedTest
    @ValueSource(strings = {"-f", "--", "-mgcu"})
    void aSwitchNotYetPortedReachesUsageHereWhereCTakesIt(String arg) {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display: usage opens a JFrame");

        String shown = runMainAndReadTheTextWindow(arg);

        assertTrue(shown.startsWith(USAGE_FIRST_LINE), arg + " reaches usage for now: " + shown);
    }

    /**
     * Pins parked behaviour ({@code docs/Parked.md}, "Command line"): {@code -d=save=<path>} is
     * refused with an empty name. C's {@code change_path()} ({@code [C] src/main.c}) splits with
     * {@code strtok(info_copy, "=")}, which skips the leading {@code =}, so C reads the name as
     * {@code save} and accepts it. The name is checked before anything is created, so nothing
     * is made on disk.
     *
     * @param tempDir a path that would be valid if the name were read as C reads it
     */
    @Test
    void aLeadingEqualsBeforeTheNameIsRefusedHereWhereCSkipsIt(@TempDir Path tempDir) {
        String error = Main.checkDirectoryOption("-d=save=" + tempDir.resolve("made"));

        assertEquals("Error: unrecognized -d parameter: ", error);
        assertFalse(Files.exists(tempDir.resolve("made")));
    }

    // ---- helpers for the text-window tests ----------------------------------

    /**
     * Run {@link Main#main} on several arguments and return the text of the window it opens, then
     * dispose every window it opened. The same limits as {@link #runMainAndReadTheTextWindow}: the
     * last argument must end the method inside the parsing loop.
     *
     * @param args the command line
     * @return the text in the pre-game window's text area
     */
    private static String runMainWithArgsAndReadTheTextWindow(String... args) {
        Set<Frame> before = new HashSet<>(Arrays.asList(Frame.getFrames()));
        Main.main(args);
        return readAndDisposeNewTextWindow(before, String.join(" ", args));
    }

    /** The first line of C's {@code usage} text, as {@code main()} ({@code [C] src/main.c}) puts it. */
    private static final String USAGE_FIRST_LINE = "Usage: angband [options] [-- subopts]";

    /**
     * Run {@link Main#main} on one argument and return the text of the window it opens, then
     * dispose every window it opened.
     *
     * <p>Only safe for arguments that end inside the parsing loop. One that falls through starts
     * the game in this JVM; the game window then has no text area, and this fails rather than
     * returning.
     *
     * @param arg the single command-line argument
     * @return the text in the pre-game window's text area
     */
    private static String runMainAndReadTheTextWindow(String arg) {
        Set<Frame> before = new HashSet<>(Arrays.asList(Frame.getFrames()));
        Main.main(new String[]{arg});
        return readAndDisposeNewTextWindow(before, arg);
    }

    /**
     * Point the save directory at {@code path}, call the private {@code listSaves}, and return the
     * text it shows. The save path is put back afterwards, since the constants are process-wide.
     *
     * @param path the directory to list
     * @return the text in the window {@code listSaves} opens
     * @throws Exception if {@code listSaves} cannot be reached, or throws
     */
    private static String listSavesFrom(String path) throws Exception {
        String original = AngbandDirs.ANGBAND_DIRS.SAVE.getPath();
        Set<Frame> before = new HashSet<>(Arrays.asList(Frame.getFrames()));
        try {
            AngbandDirs.ANGBAND_DIRS.SAVE.setPath(path);
            Method listSaves = Main.class.getDeclaredMethod("listSaves");
            listSaves.setAccessible(true);
            listSaves.invoke(null);
        } finally {
            AngbandDirs.ANGBAND_DIRS.SAVE.setPath(original);
        }
        return readAndDisposeNewTextWindow(before, "-l");
    }

    /**
     * Find the one frame not in {@code before}, read its text area, and dispose everything new.
     *
     * @param before the frames that existed before the call under test
     * @param what   what was run, for the failure message
     * @return the text area's contents
     */
    private static String readAndDisposeNewTextWindow(Set<Frame> before, String what) {
        List<Frame> opened = Arrays.stream(Frame.getFrames())
                .filter(frame -> !before.contains(frame))
                .toList();
        try {
            assertEquals(1, opened.size(), what + " must open exactly one window, found " + opened.size());
            JFrame frame = assertInstanceOf(JFrame.class, opened.getFirst());
            JScrollPane scroll = assertInstanceOf(JScrollPane.class, frame.getContentPane(),
                    what + " opened a window that is not the pre-game text window");
            JTextArea text = assertInstanceOf(JTextArea.class, scroll.getViewport().getView());
            return text.getText();
        } finally {
            for (Frame frame : opened) {
                SwingUtilities.invokeLater(frame::dispose);
            }
        }
    }

    /**
     * The UI half's crash path: what {@code startSwingUI}'s {@code try}/{@code catch}/{@code finally}
     * does when the loop it wraps dies, and what it does on the ordinary path as well.
     *
     * <p><b>Why this needs testing at all.</b> A thread that dies of an exception used to leave the
     * program running with nothing running in it - both halves gone, {@code main}'s joins returned,
     * and the event dispatch thread still holding an undisposed window, so the JVM never exited.
     * That was found by launching the game from the wrong working directory, where the data files
     * were not where the paths said; it cost a {@code kill}. The three tests below are that failure
     * turned into assertions, the fourth pins the {@code finally} they share with the clean
     * path, and the fifth covers a front end that never finishes starting.
     *
     * <p><b>The body is reached by reflection, and that is a statement about the code rather than a
     * trick.</b> {@code startSwingUI} is {@code private static} and its {@code SwingUI} is a local
     * of the lambda it returns, so there is no boundary to test at: nothing can hand in a front end to observe, and
     * {@code main} itself blocks for the session. The alternative is
     * {@link org.jetbrains.annotations.VisibleForTesting} and package-private, which
     * {@code checkDirectoryOption} above already uses for the same reason - Rowan's call, and these
     * tests would simplify by three lines if it were taken.
     *
     * <p>The window is therefore observed globally, through {@link Frame#getFrames()}, filtered to
     * the frames that appeared after the test began. Coarse, but it is the same thing a person
     * checks, and it is what the earlier bug would have failed.
     *
     * <p>The crash is provoked with a misrouted message rather than a broken data directory: a
     * {@code UIMessage} that is not a close request arriving on the UI's own inbox means the wiring
     * is wrong, and {@code UILoop} throws on it by design. That keeps the trigger inside the
     * protocol - no files moved, no static directory state changed, nothing another test could
     * inherit.
     *
     * @author Rowan Crowther
     */
    @Nested
    @Timeout(value = 15, unit = TimeUnit.SECONDS)
    class TheUiHalfsCrashPath {

        /**
         * Long enough that a loaded machine does not fail a passing case, short enough that a real
         * hang is reported by the class timeout instead.
         */
        private static final long SHOULD_FINISH_MILLIS = 5_000;

        /**
         * Defaults for every switch. Nothing reads them yet; passed rather than {@code null} so the
         * body under test is built exactly as {@code main} builds it.
         */
        private static final StartupOptions NO_OPTIONS =
                new StartupOptions(false, false, false, false, "", "", List.of());

        private Channels channels;
        private Thread uiThread;

        /**
         * Anything that escaped the UI body, recorded by the thread's own handler. Staying
         * {@code null} is the assertion in {@link #aCrashEndsTheThreadByReturningNotThrowing}.
         */
        private final AtomicReference<Throwable> escaped = new AtomicReference<>();

        /**
         * The frames that already existed when the test began, so the ones this test creates can be
         * told apart from those another test class left on screen.
         */
        private Set<Frame> framesBefore;

        /**
         * Sets {@code Main.debug}, which stops the UI body's {@code catch} ending the JVM with
         * {@code System.exit}. Without it the first crash test takes the Gradle test worker down
         * with it (exit status 255) and every test after it never runs.
         *
         * @param value the value to give the private flag
         * @throws Exception if the private field cannot be reached
         */
        private static void setMainDebug(boolean value) throws Exception {
            Field debug = Main.class.getDeclaredField("debug");
            debug.setAccessible(true);
            debug.setBoolean(null, value);
        }

        @BeforeEach
        void setUp() throws Exception {
            assumeFalse(GraphicsEnvironment.isHeadless(),
                    "needs a display: the UI body builds a JFrame");

            setMainDebug(true);
            channels = Channels.create();
            framesBefore = new HashSet<>(Arrays.asList(Frame.getFrames()));
        }

        /**
         * Leaves no thread blocked on a queue and no window on screen, however the test ended.
         */
        @AfterEach
        void tearDown() throws Exception {
            try {
                if (uiThread != null && uiThread.isAlive()) {
                    uiThread.interrupt();
                    uiThread.join(SHOULD_FINISH_MILLIS);
                }
                for (Frame frame : framesCreatedByThisTest()) {
                    SwingUtilities.invokeLater(frame::dispose);
                }
            } finally {
                // Last, so a thread still dying here cannot reach System.exit.
                setMainDebug(false);
            }
        }

        /**
         * Builds the real UI body and hands it a thread, as {@code main} does.
         *
         * @throws Exception if the private factory cannot be reached
         */
        private void startTheUiHalf() throws Exception {
            startTheUiHalf(channels.uiChannel());
        }

        /**
         * As {@link #startTheUiHalf()}, with a channel of the caller's choosing.
         *
         * @param uiChannel the UI half's pair of ends
         * @throws Exception if the private factory cannot be reached
         */
        private void startTheUiHalf(UIChannel uiChannel) throws Exception {
            Method factory = Main.class.getDeclaredMethod("startSwingUI",
                    UIChannel.class, EDTChannel.class, StartupOptions.class);
            factory.setAccessible(true);

            Runnable body = (Runnable) factory.invoke(null,
                    uiChannel, channels.edtChannel(), NO_OPTIONS);

            uiThread = new Thread(body, "angband-ui-under-test");
            uiThread.setUncaughtExceptionHandler((thread, thrown) -> escaped.set(thrown));
            uiThread.start();
        }

        /**
         * @return the frames that appeared since this test started
         */
        private List<Frame> framesCreatedByThisTest() {
            return Arrays.stream(Frame.getFrames())
                    .filter(frame -> !framesBefore.contains(frame))
                    .toList();
        }

        /**
         * Waits for the window {@code init} puts up, since it is built on the event dispatch thread
         * and so is not there the moment the thread starts.
         *
         * @return the realised game window
         */
        private Frame awaitTheGameWindow() throws InterruptedException {
            long deadline = System.currentTimeMillis() + SHOULD_FINISH_MILLIS;
            while (System.currentTimeMillis() < deadline) {
                for (Frame frame : framesCreatedByThisTest()) {
                    if (frame.isDisplayable()) return frame;
                }
                Thread.sleep(20);
            }
            return fail("the UI body never put a window up");
        }

        /**
         * Waits for a window to be disposed, which also happens on the event dispatch thread.
         *
         * @param window the window that should go
         * @return whether it went within the timeout
         */
        private boolean awaitDisposalOf(Frame window) throws InterruptedException {
            long deadline = System.currentTimeMillis() + SHOULD_FINISH_MILLIS;
            while (System.currentTimeMillis() < deadline) {
                if (!window.isDisplayable()) return true;
                Thread.sleep(20);
            }
            return false;
        }

        /**
         * Kills the loop the way the protocol allows: a {@code UIMessage} that is not a close
         * request, arriving on the UI's own inbox, which {@code UILoop} rejects by throwing.
         */
        private void crashTheLoop() {
            channels.edtChannel().edtSender()
                    .send(new UIMessage.LifecycleUIMessage(UILifecycleEvent.START));
        }

        /**
         * Reads the core's inbox until the shutdown request arrives, ignoring the {@code START}
         * that {@code init} sends first.
         *
         * @return the request, once it comes
         */
        private UIMessage awaitSaveAndStop() throws InterruptedException {
            while (true) {
                UIMessage message = channels.coreChannel().coreReceiver().receive();
                if (message instanceof UIMessage.LifecycleUIMessage lifecycle
                        && lifecycle.event() == UILifecycleEvent.SAVE_AND_STOP) {
                    return message;
                }
            }
        }

        /**
         * A dying UI half unparks the core before it goes.
         *
         * <p>The first of the two things it owes. Without this the core sits in {@code receive()}
         * for ever, waiting for a front end that no longer exists - a thread that cannot be joined
         * and a program that cannot end.
         */
        @Test
        void aCrashSendsSaveAndStopToTheCore() throws Exception {
            startTheUiHalf();
            awaitTheGameWindow();

            crashTheLoop();

            assertNotNull(awaitSaveAndStop(),
                    "a UI half that dies must still tell the core to stop");
        }

        /**
         * And disposes its windows, which is the half that actually ends the process.
         *
         * <p>This is the assertion the original bug would have failed: the loop died, nothing
         * disposed anything, and the event dispatch thread kept a dead program alive.
         */
        @Test
        void aCrashDisposesTheWindow() throws Exception {
            startTheUiHalf();
            Frame window = awaitTheGameWindow();

            crashTheLoop();

            assertTrue(awaitDisposalOf(window),
                    "an undisposed window holds the EDT, and the JVM with it");
        }

        /**
         * The thread ends by returning, not by throwing.
         *
         * <p>Which is why the UI half needs no {@code UncaughtExceptionHandler}: the exception is
         * caught where the front end it has to shut down is in scope, so nothing reaches the
         * handler. A recorded throwable here means the {@code catch} has stopped covering what the
         * loop can throw.
         */
        @Test
        void aCrashEndsTheThreadByReturningNotThrowing() throws Exception {
            startTheUiHalf();
            awaitTheGameWindow();

            crashTheLoop();
            uiThread.join(SHOULD_FINISH_MILLIS);

            assertFalse(uiThread.isAlive(), "the UI thread must finish after its loop dies");
            assertNull(escaped.get(),
                    "the crash should be caught in the body, not escape to a handler");
        }

        /**
         * The clean path disposes too, through the same {@code finally}.
         *
         * <p>On this path {@code UILoop} has already queued a disposal of its own before returning,
         * so the {@code finally} makes it happen twice. That is the point of the test: disposing a
         * disposed window does nothing, while a missing disposal hangs the program, so the
         * duplicate is the right way to be wrong.
         */
        @Test
        void theCleanPathDisposesTheWindowThroughTheSameFinally() throws Exception {
            startTheUiHalf();
            Frame window = awaitTheGameWindow();

            channels.coreChannel().coreSender()
                    .send(new CoreMessage.LifecycleCoreMessage(CoreLifecycleEvent.STOPPED));
            uiThread.join(SHOULD_FINISH_MILLIS);

            assertFalse(uiThread.isAlive(), "STOPPED ends the loop and so the thread");
            assertTrue(awaitDisposalOf(window), "the windows go on the ordinary path as well");
            assertNull(escaped.get(), "disposing an already-disposed window must not throw");
        }

        /**
         * A front end that fails while starting takes the same crash path, though it fails on the
         * event dispatch thread. C's {@code main()} ({@code [C] src/main.c}) likewise quits when it
         * cannot prepare a display module.
         *
         * <p>{@code init} ends by sending {@code START}, so a sender that throws on {@code START}
         * makes it fail. Left on the event dispatch thread, that failure would leave the core
         * waiting for a front end that never arrives.
         *
         * <p>The exit status is not checked, because {@code System.exit} would end the test JVM.
         *
         * <p>Function aFailedInitSendsSaveAndStopToTheCore coded on 261230, commented in full on
         * 261230.
         */
        @Test
        void aFailedInitSendsSaveAndStopToTheCore() throws Exception {
            LinkedBlockingQueue<UIMessage> coreInbox = new LinkedBlockingQueue<>();
            UISender failsOnStart = new UISender(coreInbox) {
                @Override
                public void send(UIMessage message) {
                    if (message.equals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.START)))
                        throw new IllegalStateException("init fails, on purpose");
                    super.send(message);
                }
            };

            startTheUiHalf(new UIChannel(channels.uiChannel().uiReceiver(), failsOnStart));

            assertEquals(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP),
                    coreInbox.poll(SHOULD_FINISH_MILLIS, TimeUnit.MILLISECONDS),
                    "a front end that fails to start must still tell the core to stop");
            uiThread.join(SHOULD_FINISH_MILLIS);
            assertFalse(uiThread.isAlive(), "the UI thread must finish");
            assertNull(escaped.get(), "the failure should be caught in the body");
        }
    }

}
