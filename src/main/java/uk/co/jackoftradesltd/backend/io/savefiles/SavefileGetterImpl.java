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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.backend.io.AngDir;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Enumerates the savefiles available to the current player, one call to
 * {@link #gotSavefile()} at a time.
 * <p>
 * This is the Java port of {@code struct savefile_getter_impl} together with
 * {@code got_savefile()} from the original C source ({@code src/ui-game.c}).
 * The C original threads its state through an opaque {@code savefile_getter}
 * pointer that a caller re-passes into {@code got_savefile()} on every call,
 * with {@code *pg == NULL} meaning "start a fresh enumeration"; this class
 * folds that into ordinary object state instead &mdash; construction is the
 * "start from scratch" branch, and every field the C struct carries in a
 * build without {@code SETGID} ({@code d}, {@code details}, {@code
 * have_details}, {@code have_savedir}) has a matching field here. The
 * struct's third field, {@code uid_c}, exists only under {@code SETGID}
 * and is not ported (see below). The one addition, {@link
 * #directoryExhausted}, has no field of its own in C: the original tells
 * "never opened" and "ran out of entries" apart by which branch of {@code
 * got_savefile()} it is in when it finds {@code (*pg)->d == NULL} &mdash;
 * the {@code *pg == NULL} set-up branch for the former, the {@code else}
 * branch for the latter &mdash; whereas this class reuses {@link
 * #directory} to record both causes of "nothing left to read from" and so
 * needs a separate flag to tell them apart.
 * <p>
 * Not ported, because this platform has no multi-user savefile-directory
 * convention: the {@code SETGID} branches of {@code got_savefile()}, that
 * is the {@code uid_c} player-id prefix set-up and the per-entry {@code
 * prefix(fname, uid_c)} check that skips savefiles belonging to other
 * players. C's {@code while (1)} read loop exists for that skip (it
 * {@code continue}s); with it gone every call here reads at most one entry.
 * <p>
 * Outstanding: {@code got_savefile_dir()}, {@code get_savefile_details()}
 * and {@code cleanup_savefile_getter()} (all in {@code ui-game.c}) are not
 * yet ported to this class. Until {@code cleanup_savefile_getter()} is,
 * a caller that stops before {@link #gotSavefile()} returns {@code false}
 * leaves the directory handle open.
 * <p>
 * Class SavefileGetterImpl coded on 260915, commented in full on 261205.
 *
 * @author Rowan Crowther
 */
public class SavefileGetterImpl {
    /**
     * Log for this class. Written to only by {@link #gotSavefile()}, when it is
     * called on a getter whose savefile directory never opened; C reports
     * nothing in that case.
     * <p>
     * Field logger coded before 261205, commented in full on 261205.
     */
    private static final Logger logger = LogManager.getLogger(SavefileGetterImpl.class);

    /**
     * Handle to the savefile directory, opened once in the constructor and
     * read one entry at a time by {@link #gotSavefile()}. Corresponds to
     * {@code d} in {@code struct savefile_getter_impl} ({@code ui-game.c}).
     * Set back to {@code null} once the directory is drained, mirroring the
     * C original's {@code (*pg)->d = NULL} after {@code my_dclose()}; {@link
     * #directoryExhausted} is what then distinguishes that from never
     * having opened a directory at all.
     * <p>
     * Field directory coded on 260915, commented in full on 261205.
     */
    private AngDir directory;
    /**
     * The details of the savefile most recently found by {@link
     * #gotSavefile()}, meaningful only while {@link #haveDetails} is {@code
     * true}. Corresponds to {@code details} in {@code struct
     * savefile_getter_impl}.
     * <p>
     * Field details coded on 260915, commented in full on 261205.
     */
    private final SavefileDetails details;
    /**
     * True once {@link #gotSavefile()} has populated {@link #details} for a
     * savefile it found. Corresponds to {@code have_details} in {@code
     * struct savefile_getter_impl}. Written here but not yet read, because the
     * C reader {@code get_savefile_details()} is not ported.
     * <p>
     * Field haveDetails coded on 260915, commented in full on 261205.
     */
    private boolean haveDetails;
    /**
     * True if the savefile directory was opened successfully, regardless of
     * whether it has since been drained. Corresponds to {@code have_savedir}
     * in {@code struct savefile_getter_impl}, which the C original sets
     * only inside the successful-open branch of {@code got_savefile()} and
     * never clears afterwards. Written here but not yet read, because the
     * C reader {@code got_savefile_dir()} is not ported.
     * <p>
     * Field haveSaveDir coded on 260915, commented in full on 261205.
     */
    private final boolean haveSaveDir;
    /**
     * True once {@link #gotSavefile()} has read every entry in {@link
     * #directory} and closed it. Has no counterpart field in the C original;
     * see the class Javadoc for why this class needs one where C does not.
     * <p>
     * Field directoryExhausted coded on 260915, commented in full on 261205.
     */
    private boolean directoryExhausted;

    /**
     * Opens the savefile directory and starts a fresh enumeration, the Java
     * equivalent of the C original's {@code *pg == NULL} set-up branch
     * inside {@code got_savefile()}. If the
     * directory cannot be opened, {@link #directory} is left {@code null}
     * and {@link #haveSaveDir} {@code false}, matching the C original
     * leaving {@code have_savedir} at its zero-initialized value when
     * {@code my_dopen()} fails; nothing is reported here, since the C
     * original has no separate construction step to report it from. Every
     * later call to {@link #gotSavefile()} on such a getter returns {@code
     * false}, and logs an error each time (C returns {@code false} silently).
     * The {@code SETGID} player-prefix set-up in the C original is not
     * ported, as this platform has no equivalent multi-user
     * savefile-directory convention to guard against.
     * <p>
     * Timing differs from C: the original opens the directory inside the
     * first {@code got_savefile()} call, immediately before it reads the first
     * entry, whereas this opens it at construction. A getter that is built
     * and never called therefore holds an open directory handle until
     * {@link #gotSavefile()} drains it, because {@code
     * cleanup_savefile_getter()} is not ported.
     * <p>
     * Function SavefileGetterImpl coded on 260915, commented in full on
     * 261205, updated on 261205 when the open-timing note was added.
     */
    public SavefileGetterImpl() {
        directoryExhausted = false;
        directory = AngDir.angDirFactory(AngbandDirs.ANGBAND_DIRS.SAVE.getPath());
        haveSaveDir = directory != null;
        // Stands in for C's mem_zalloc'd struct, including details.foff = 0 (the non-SETGID value). C builds it
        // before my_dopen(), so it exists even when the open failed; this does the same.
        details = new SavefileDetails();
    }

    /**
     * Advances the enumeration by one savefile, the Java equivalent of the
     * C original's {@code got_savefile()}.
     * <p>
     * The C original tells apart the two reasons {@code (*pg)->d} can be
     * {@code NULL} on entry &mdash; the directory was never opened, or a
     * previous call already drained it &mdash; by which branch it is in:
     * the {@code *pg == NULL} branch for the former, the {@code
     * assert(!(*pg)->have_details)} branch for the latter. In C both return
     * {@code false} silently. This class folds both causes into the one
     * {@link #directory} field, so it draws the same distinction with {@link
     * #directoryExhausted} instead: {@link #directory} {@code null} with
     * {@link #directoryExhausted} still {@code false} returns {@code false}
     * and, unlike C, logs an error on every such call; {@link #directory}
     * {@code null} with {@link #directoryExhausted} {@code true} returns
     * {@code false} without logging, matching the C original's
     * assert-guarded return for an enumeration that has already finished.
     * <p>
     * Past those guards, this reads one directory entry per call, the single
     * pass that C's {@code while (1)} loop over {@code my_dread()} makes
     * when no {@code SETGID} entry is skipped (see the class Javadoc). An
     * entry populates {@link #details} and returns {@code true} immediately,
     * without looking at any further entries. C builds the entry's path with
     * {@code path_build()}; that is not ported, so the path is the save
     * directory with a separator added if it lacks one, followed by the
     * entry name. {@code path_build()} also reads a leaf that starts with
     * {@code ~} as a home-directory reference on Unix, which this join does
     * not do. In C that case never reaches this point, because {@code
     * my_dread()} builds the same path itself, cannot {@code stat()} it and
     * skips the entry; the join here relies on {@link AngDir#read()} to
     * filter such names in the same way. (A leaf starting with a separator,
     * the other special case, cannot be a directory entry name.) Running out of
     * entries closes {@link #directory}, sets it back to {@code null},
     * clears {@link #haveDetails} and marks {@link #directoryExhausted},
     * mirroring the C original's {@code my_dclose()}/{@code (*pg)->d =
     * NULL} cleanup.
     * <p>
     * Function gotSavefile coded on 260915, commented in full on 261205,
     * updated on 261205 when the read loop and the path join were reworked,
     * and again on 261205 when the {@code path_build()} note was corrected.
     *
     * @return {@code true} if another savefile was found, in which case
     * {@link #details} now describes it; {@code false} if the
     * directory could not be opened or has been fully enumerated
     */
    public boolean gotSavefile() {
        // Never opened: C returns false silently here. The logged error is a Java addition and repeats on
        // every call, because nothing records that it has already been reported.
        if (directory == null && !directoryExhausted) {
            String message = "Savefile directory could not be opened";
            logger.error(message);
            return false;
        }
        if (directoryExhausted)
            return false;

        // C wraps this read in a while (1) so the SETGID prefix check can skip an entry and read the next;
        // SETGID is not ported, so there is nothing to skip and one read per call is the whole loop.
        // AngDir.read() returns "" where my_dread() returns false.
        String filename = directory.read();
        boolean noEntry = (filename.isEmpty());

        if (noEntry) {
            directoryExhausted = true;
            // Redundant with AngDir.read(), which has already closed the stream at the end of the listing, but
            // deliberate: it mirrors my_dclose(), and a second close is harmless. Do not remove it as dead code.
            directory.close();
            directory = null;
            haveDetails = false;
            return false;
        }

        // Stands in for path_build(): it adds the separator when the base lacks one, and a -d override
        // stores the path as given, so the default's trailing separator cannot be assumed.
        String base = AngbandDirs.ANGBAND_DIRS.SAVE.getPath();
        if (!base.endsWith(File.separator)) {
            base += File.separator;
        }

        Path path = Paths.get(base + filename);
        String desc = Savefile.savefileGetDescription(path);
        details.setFileName(filename);
        details.setDescription(desc);
        haveDetails = true;
        return true;
    }
}
