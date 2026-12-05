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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

/**
 * A thin wrapper around a single filesystem directory handle, opened once and
 * read one entry at a time.
 * <p>
 * This is the Java port of the directory-handle abstraction in the original C
 * source ({@code ang_dir} / {@code my_dopen}/{@code alter_ang_dir_only_files}/
 * {@code my_dread} in {@code src/z-file.c}), which Angband uses to enumerate
 * data files without exposing the platform's native directory APIs. By
 * default {@link #read()} yields plain files only, skipping sub-directories,
 * the same boundary the C original draws with {@code only_files}; a caller
 * that flips that with {@link #alterOnlyFiles(boolean)} gets sub-directories
 * back too, plus the two synthetic {@code "."}/{@code ".."} entries C's
 * {@code readdir()} would otherwise contribute for the directory itself and
 * its parent.
 * <p>
 * The port follows the POSIX ({@code HAVE_DIRENT_H}) branch of
 * {@code z-file.c}. Its two failure paths behave as C's do: an empty
 * directory name gives no handle, as {@code opendir("")} fails, rather than
 * the current working directory that {@code Path.of("")} would open; and an
 * I/O error partway through a listing ends it, as {@code readdir()} returning
 * {@code NULL} ends {@code my_dread()}, rather than throwing out of
 * {@link #read()}.
 * <p>
 * Class AngDir coded before 260914, commented in full on 261204.
 *
 * @author Rowan Crowther
 */
public class AngDir {
    private static final Logger logger = LogManager.getLogger(AngDir.class);

    /**
     * When true, {@link #read()} yields files only, not directories: the
     * counterpart of C's {@code ang_dir.only_files} ({@code z-file.c}),
     * {@code true} from the moment the handle opens. Only
     * {@link #alterOnlyFiles(boolean)} reads it, to hand back the old
     * value; {@link #read()} tests its inverse, {@link #directories}.
     * <p>
     * Field onlyFiles coded before 260914, commented in full on 261204.
     */
    private boolean onlyFiles;

    /**
     * Inverse of {@link #onlyFiles}; kept as its own field, mirroring the C
     * original's {@code only_files}, rather than negating {@code onlyFiles}
     * at every use.
     * <p>
     * Field directories coded before 260914, commented in full on 260914.
     */
    private boolean directories;

    /**
     * The open handle backing {@link #iterator}, kept only so {@link #close()}
     * has something to close.
     * <p>
     * Field stream coded before 260914, commented in full on 260914.
     */
    private final DirectoryStream<Path> stream;

    /**
     * Live cursor over {@link #stream}'s entries.
     * <p>
     * Field iterator coded before 260914, commented in full on 260914.
     */
    private final Iterator<Path> iterator;

    /**
     * True once {@link #read()} has produced (or considered and skipped) the
     * synthetic {@code "."} entry.
     * <p>
     * Field currentRead coded on 260914, commented in full on 260914.
     */
    private boolean currentRead;

    /**
     * True once {@link #read()} has produced (or considered and skipped) the
     * synthetic {@code ".."} entry.
     * <p>
     * Field prevRead coded on 260914, commented in full on 260914.
     */
    private boolean prevRead;

    /**
     * Open the directory stream for {@code directoryName} and default to
     * files-only iteration, matching {@code my_dopen()} defaulting
     * {@code only_files} to {@code true} ({@code z-file.c}).
     * <p>
     * An empty name is refused before {@link Path#of(String, String...)} sees
     * it. C's {@code opendir("")} fails, so {@code my_dopen("")} returns
     * {@code NULL}, but {@code Path.of("")} is the empty path, which
     * {@link Files#newDirectoryStream(Path)} opens as the current working
     * directory. For example, {@code ""} run from a folder holding
     * {@code a.txt} would otherwise list {@code a.txt}; with the guard,
     * {@link #angDirFactory(String)} returns {@code null}, as C does.
     * <p>
     * Function AngDir (constructor) coded before 260914, empty-name guard
     * coded on 261204, commented in full on 261204.
     *
     * @param directoryName the name of the directory to open
     * @throws IOException if the name is empty or the directory cannot be
     *         opened, propagated to {@link #angDirFactory(String)} which
     *         turns it into a {@code null} handle
     */
    private AngDir(String directoryName) throws IOException {
        if (directoryName.isEmpty())
            throw new IOException("Directory name cannot be empty");

        /**
         * Path of the directory this handle was opened on, the counterpart of
         * C's {@code ang_dir.dirname} ({@code z-file.c}). C keeps the name so
         * {@code my_dread()} can {@code path_build()} each entry's full path for
         * {@code stat()}; Java has no need of it there, because the entries
         * {@link #iterator} yields are already resolved against this path.
         * <p>
         * Field directoryPath coded before 261204, commented in full on 261204.
         */
        Path directoryPath = Path.of(directoryName);
        onlyFiles = true;
        directories = false;
        currentRead = false;
        prevRead = false;

        stream = Files.newDirectoryStream(directoryPath);
        iterator = stream.iterator();
    }

    /**
     * Open a directory handle, the Java equivalent of the C original's
     * {@code my_dopen()} ({@code z-file.c}).
     * <p>
     * Every way the open can fail ends in {@code null}, as every failure in
     * {@code my_dopen()} ends in {@code NULL}: a missing directory, a plain
     * file, an unreadable directory or an empty name (an
     * {@link IOException} from the constructor), and a malformed or
     * {@code null} name (a {@link RuntimeException} from
     * {@link Path#of(String, String...)} or {@link String#isEmpty()}). C
     * would crash on a {@code NULL} name rather than return {@code NULL}.
     * <p>
     * Function angDirFactory coded before 260914, commented in full on 261204.
     *
     * @param directoryName the name of the directory to open
     * @return a handle ready for {@link #read()}, or {@code null} if the
     *         directory could not be opened at all (mirroring
     *         {@code my_dopen} returning {@code NULL})
     */
    public static AngDir angDirFactory(String directoryName) {
        try {
            return new AngDir(directoryName);
        } catch (RuntimeException | IOException e) {
            return null;
        }
    }

    /**
     * Close the underlying directory stream, the Java equivalent of the C
     * original's {@code my_dclose()} ({@code z-file.c}). Unlike the C
     * original, {@link #read()} also calls this itself once the listing ends,
     * whether the directory ran out or an I/O error cut it short, so callers
     * do not have to remember to close a fully-drained handle by hand. A
     * caller that stops reading before the end must still call it.
     * <p>
     * Closing twice is harmless here: {@link DirectoryStream#close()} does
     * nothing on a closed stream, where a second {@code my_dclose()} in C
     * would free the handle twice.
     * <p>
     * Function close coded before 260914, commented in full on 261204.
     */
    public void close() {
        try {
            stream.close();
        } catch (IOException e) {
            logger.error("Error while closing stream", e);
        }
    }

    /**
     * Change the value of onlyFiles, and return the old value. The Java
     * equivalent of the C original's {@code alter_ang_dir_only_files()}.
     * <p>
     * Flipping {@code newValue} to {@code false} also lets {@link #read()}
     * yield sub-directories and the synthetic {@code "."}/{@code ".."}
     * entries; back in C this is the same {@code only_files} flag that
     * {@code my_dread()} tests directly ({@code z-file.c}). {@link #directories}
     * is kept as its inverse in the same step.
     * <p>
     * Function alterOnlyFiles coded before 260914, commented in full on 261204.
     *
     * @param newValue the value to change onlyFiles to
     * @return the old value of onlyFiles
     */
    public boolean alterOnlyFiles(boolean newValue) {
        boolean oldValue = onlyFiles;
        onlyFiles = newValue;
        directories = !newValue;
        return oldValue;
    }

    /**
     * Return the next directory entry, or {@code ""} once there are no more.
     * The Java equivalent of the C original's {@code my_dread()}, translated
     * from a {@code bool}-plus-out-parameter return into a single string,
     * with the empty string standing in for C's {@code false}.
     * <p>
     * The first two calls are special-cased to reproduce the {@code "."} and
     * {@code ".."} entries C's {@code readdir()} contributes for the current
     * and parent directory: they are returned only when {@link #onlyFiles} is
     * false, exactly mirroring how {@code my_dread()}'s {@code S_ISDIR} check
     * only lets {@code .}/{@code ..} survive when {@code only_files} is false
     * ({@code z-file.c}). Every other entry then comes from {@link #iterator}
     * directly; {@link Files#exists(Path, java.nio.file.LinkOption...)} plays
     * the role of the original's {@code stat()} guard against an entry that
     * vanished between being listed and being examined, and
     * {@link Files#isDirectory(Path, java.nio.file.LinkOption...)} plays the
     * role of {@code S_ISDIR} for every remaining entry.
     * <p>
     * An I/O error partway through the listing ends it, as in C:
     * {@code my_dread()} returns {@code false} whenever {@code readdir()}
     * returns {@code NULL}, and {@code readdir()} returns {@code NULL} on an
     * error as well as at the end. The {@link DirectoryIteratorException} that
     * {@link #iterator} throws in that case is logged and caught, and
     * {@code ""} is returned. For example, if the save directory goes away
     * while it is being listed, a caller sees the list end, not an exception.
     * The {@code path} returned from the catch is always {@code ""} at that
     * point, because a non-empty name is returned from inside the loop as
     * soon as {@link #readFiles(Path)} produces one.
     * <p>
     * Both ways the listing can end close the stream (see {@link #close()})
     * before returning {@code ""}, so a caller looping on this until it sees
     * an empty string needs no explicit clean-up call, unlike a C caller of
     * {@code my_dread()}/{@code my_dclose()}. The returns that hand back an
     * entry leave it open, as the caller will read again. After the stream
     * is closed, further calls keep returning {@code ""}, as further
     * {@code readdir()} calls past the end keep returning {@code NULL}.
     * <p>
     * Function read coded on 260914, error path coded on 261204, commented in
     * full on 261204.
     *
     * @return the next entry's bare file name, or {@code ""} when the
     *         listing has ended
     */
    public String read() {
        Path filePath;
        String path = "";

        if (!currentRead) {
            currentRead = true;

            if (directories)
                return ".";
        }

        if (!prevRead) {
            prevRead = true;

            if (directories) {
                return "..";
            }
        }

        try {
            while (iterator.hasNext()) {
                filePath = iterator.next();
                path = readFiles(filePath);
                if (path.isEmpty()) {
                    continue;
                }
                
                return path;
            }
        } catch (DirectoryIteratorException e) {
            logger.warn("Directory iterator exception", e);
            this.close();
            return path;
        }

        this.close();
        return "";
    }
    
    /**
     * Filter one entry from {@link #iterator}, returning its bare file name,
     * or {@code ""} if {@link #read()} should skip it. This is the body of
     * the loop in C's {@code my_dread()} ({@code z-file.c}), and the only
     * place {@link #read()}'s filters run.
     * <p>
     * An entry that {@link Files#exists(Path, java.nio.file.LinkOption...)}
     * cannot find is skipped, as C skips one whose {@code stat()} fails. A
     * directory is skipped while {@link #directories} is false, as C skips an
     * {@code S_ISDIR} entry while {@code only_files} is set. Both checks
     * follow symbolic links, as {@code stat()} does, so a broken link is
     * skipped and a link to a directory counts as a directory.
     * <p>
     * Function readFiles coded on 260914, commented in full on 260914,
     * Javadoc updated on 261204 once read() stopped repeating its checks.
     *
     * @param filePath the candidate entry from {@link #iterator}
     * @return the entry's bare file name, or {@code ""} if it is filtered out
     */
    private String readFiles(Path filePath) {
        if (filePath.getFileName().toString().startsWith("~"))
            return "";
        
        if (!Files.exists(filePath))
            return "";

        if (!directories && Files.isDirectory(filePath))
            return "";

        return filePath.getFileName().toString();
    }
}