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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests for {@link FileHandler#fileGetSavefile(String, String, String)}, which names a savefile by UUID.
 * <p>
 * C's {@code file_get_savefile} joins {@code base}, a number, {@code '.'} and {@code ext} by plain concatenation,
 * with no separator of its own. So a {@code base} of {@code /save/} puts the file in {@code /save/}, a {@code base}
 * of {@code /save/Rowan} puts it beside {@code Rowan} in {@code /save/}, a {@code base} of {@code /save} puts it in
 * the root as {@code /save482107.old}, and a {@code base} with no directory part puts it in the working directory.
 * The expected directories below come from that rule. The name itself, {@code userName-UUID.ext}, is the accepted
 * deviation recorded in {@code docs/Accepted_Deviations.md}.
 * <p>
 * The existence loop cannot be reached from a test: it runs again only if a freshly drawn UUID names a file that
 * is already there, and the loop cannot be given a UUID. What can be pinned is that the name returned is free.
 * <p>
 * Class FileHandlerSavefileNameTest coded on 261015, rewritten for the UUID name and commented in full on 261205.
 *
 * @author Rowan Crowther
 */
class FileHandlerSavefileNameTest {
    private static final String UUID_TEXT =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @TempDir
    Path dir;

    private FileHandler handler() {
        return new FileHandler(dir.resolve("anything.txt").toString());
    }

    /** The pattern for a name made in {@code directory}, which must end in a separator. */
    private static Pattern nameIn(String directory, String user, String ext) {
        return Pattern.compile(Pattern.quote(directory + user + "-") + UUID_TEXT + Pattern.quote("." + ext));
    }

    /** The ordinary case: a path to a file, so the name goes in that file's directory. */
    @Test
    void nameIsInTheDirectoryOfAFilePath() {
        String name = handler().fileGetSavefile(dir.resolve("hero").toString(), "sav", "Rowan");

        assertTrue(nameIn(dir + File.separator, "Rowan", "sav").matcher(name).matches(), "unexpected name: " + name);
    }

    /** C's concatenation: a {@code base} ending in a separator is a directory, so the name goes inside it. */
    @Test
    void trailingSeparatorMeansADirectory() {
        String name = handler().fileGetSavefile(dir + File.separator, "old", "Rowan");

        assertTrue(nameIn(dir + File.separator, "Rowan", "old").matcher(name).matches(), "unexpected name: " + name);
    }

    /** Without the separator the last component is a file name and is dropped, even if it names a directory. */
    @Test
    void lastComponentIsDroppedWithoutATrailingSeparator() throws IOException {
        Path sub = Files.createDirectory(dir.resolve("save"));

        String name = handler().fileGetSavefile(sub.toString(), "old", "Rowan");

        assertTrue(nameIn(dir + File.separator, "Rowan", "old").matcher(name).matches(), "unexpected name: " + name);
        assertFalse(name.startsWith(sub + File.separator), "the directory itself was used: " + name);
    }

    /** One more level of the same rule, with the trailing separator giving the deeper directory. */
    @Test
    void trailingSeparatorGivesTheDeeperDirectory() throws IOException {
        Path sub = Files.createDirectory(dir.resolve("save"));

        String name = handler().fileGetSavefile(sub + File.separator, "new", "Rowan");

        assertTrue(nameIn(sub + File.separator, "Rowan", "new").matcher(name).matches(), "unexpected name: " + name);
    }

    /** C: {@code "/save" + "482107" + ".old"} is {@code /save482107.old}, a file in the root. */
    @Test
    void aTopLevelNameLiesInTheRoot() {
        assumeTrue(File.separatorChar == '/');

        String name = handler().fileGetSavefile("/save", "old", "Rowan");

        assertTrue(nameIn("/", "Rowan", "old").matcher(name).matches(), "unexpected name: " + name);
    }

    /** C: {@code "/" + "482107" + ".old"}. The root ends in a separator, so it is a directory and used whole. */
    @Test
    void theRootIsADirectory() {
        assumeTrue(File.separatorChar == '/');

        String name = handler().fileGetSavefile("/", "old", "Rowan");

        assertTrue(nameIn("/", "Rowan", "old").matcher(name).matches(), "unexpected name: " + name);
    }

    /** C: a {@code base} with no directory part gives a name in the working directory. */
    @Test
    void aBaseWithNoDirectoryUsesTheWorkingDirectory() {
        String where = System.getProperty("user.dir") + File.separator;

        for (String base : new String[]{"hero", ".", ".."}) {
            String name = handler().fileGetSavefile(base, "sav", "Rowan");

            assertTrue(nameIn(where, "Rowan", "sav").matcher(name).matches(), base + " gave: " + name);
        }
    }

    /** A null or empty {@code base} uses the working directory too; C has no such case. */
    @Test
    void nullAndEmptyBaseUseTheWorkingDirectory() {
        String where = System.getProperty("user.dir") + File.separator;

        String fromNull = handler().fileGetSavefile(null, "sav", "Rowan");
        String fromEmpty = handler().fileGetSavefile("", "sav", "Rowan");

        assertTrue(nameIn(where, "Rowan", "sav").matcher(fromNull).matches(), "null gave: " + fromNull);
        assertTrue(nameIn(where, "Rowan", "sav").matcher(fromEmpty).matches(), "empty gave: " + fromEmpty);
    }

    /** A relative path with a directory part keeps that part and stays relative. */
    @Test
    void aRelativePathKeepsItsDirectoryPart() {
        String name = handler().fileGetSavefile("save" + File.separator + "hero", "sav", "Rowan");

        assertTrue(nameIn("save" + File.separator, "Rowan", "sav").matcher(name).matches(), "unexpected name: " + name);
    }

    /** The extension is joined with a single dot, as in C's {@code "%s%lu.%s"}. */
    @Test
    void extensionFollowsASingleDot() {
        FileHandler fh = handler();
        String old = fh.fileGetSavefile(dir + File.separator, "old", "Rowan");
        String neu = fh.fileGetSavefile(dir + File.separator, "new", "Rowan");

        assertTrue(old.endsWith(".old"), old);
        assertTrue(neu.endsWith(".new"), neu);
        assertFalse(old.endsWith("..old"), old);
    }

    /** C with an empty extension gives a name ending in the dot; Java does the same. */
    @Test
    void anEmptyExtensionLeavesTheDot() {
        String name = handler().fileGetSavefile(dir + File.separator, "", "Rowan");

        assertTrue(name.endsWith("."), name);
        assertTrue(Pattern.compile(Pattern.quote(dir + File.separator + "Rowan-") + UUID_TEXT + "\\.").matcher(name)
                .matches(), name);
    }

    /** The name made does not exist, and asking for it does not create it. */
    @Test
    void theNameIsFreeAndIsNotCreated() {
        FileHandler fh = handler();

        for (int i = 0; i < 20; i++) {
            String name = fh.fileGetSavefile(dir + File.separator, "sav", "Rowan");

            assertTrue(Files.notExists(Path.of(name)), "exists: " + name);
        }
        assertEquals(0, dir.toFile().list().length, "naming a file created something");
    }

    /**
     * C's names can repeat when the random number repeats; a UUID does not. A thousand calls with the same
     * arguments give a thousand different names. The old retry-number check does not apply any more.
     */
    @Test
    void repeatedCallsGiveDifferentNames() {
        FileHandler fh = handler();
        Set<String> seen = new HashSet<>();

        for (int i = 0; i < 1000; i++) {
            assertTrue(seen.add(fh.fileGetSavefile(dir + File.separator, "sav", "Rowan")), "a name repeated");
        }
    }

    /**
     * The existence test is on the candidate as a full path: files already in the directory do not change the
     * answer, and the name still comes back free.
     */
    @Test
    void existingFilesDoNotChangeTheDirectory() throws IOException {
        Files.createFile(dir.resolve("Rowan-existing.sav"));
        Files.createFile(dir.resolve("hero"));

        String name = handler().fileGetSavefile(dir.resolve("hero").toString(), "sav", "Rowan");

        assertTrue(nameIn(dir + File.separator, "Rowan", "sav").matcher(name).matches(), "unexpected name: " + name);
        assertTrue(Files.notExists(Path.of(name)));
    }

    /** The handler's own path plays no part: two handlers built on different paths name alike. */
    @Test
    void theHandlersOwnPathPlaysNoPart() {
        String name = new FileHandler("/definitely/not/here.txt")
                .fileGetSavefile(dir.resolve("hero").toString(), "sav", "Rowan");

        assertTrue(nameIn(dir + File.separator, "Rowan", "sav").matcher(name).matches(), "unexpected name: " + name);
    }

    /** {@code userName} is used as given, so a null gives the text {@code null}, as the Javadoc says. */
    @Test
    void aNullUserNameGivesTheTextNull() {
        String name = handler().fileGetSavefile(dir + File.separator, "sav", null);

        assertTrue(nameIn(dir + File.separator, "null", "sav").matcher(name).matches(), "unexpected name: " + name);
    }

    /** {@code userName} is not cleaned, so a name with {@code ..} and a separator leaves the directory. */
    @Test
    void aUserNameWithASeparatorLeavesTheDirectory() {
        assumeTrue(File.separatorChar == '/');

        String name = handler().fileGetSavefile(dir + File.separator, "sav", "../x");

        assertTrue(name.startsWith(dir + File.separator + "../x-"), "unexpected name: " + name);
    }
}
