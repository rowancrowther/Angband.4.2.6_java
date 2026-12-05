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
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.io.enums.FileModeEnum;
import uk.co.jackoftradesltd.backend.io.enums.FileTypeEnum;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;

import java.io.*;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/**
 * The boundary between the game and the file system for one file. It holds the path and the
 * stream I/O behind {@link AngFile}, and carries the path-level helpers of {@code z-file.c}.
 * <p>
 * C's {@code ang_file} wraps a single {@code FILE *}. A handler holds a path and at most one
 * open stream at a time, either the read side ({@code inputStream}, a {@link PushbackInputStream}
 * over a {@link BufferedInputStream}) or the write side ({@code outputStream}). Opening one side
 * closes the other, once the new one has opened. Every byte-level read ({@link #readCharacter()},
 * {@link #read(int)}, {@link #skipBytes(long)}, {@link #getLine(int)}) goes through the one
 * read stream, so they can be mixed freely and each carries on from where the last stopped,
 * as C's {@code file_readc}, {@code file_read}, {@code file_skip} and {@code file_getl} do over
 * one {@code FILE *}.
 * <p>
 * The C functions map onto the methods like this:
 * <ul>
 *   <li>{@code file_delete} is {@link #delete()};</li>
 *   <li>{@code file_move} is {@link #fileMove(Path)};</li>
 *   <li>{@code file_exists} is {@link #fileExists()};</li>
 *   <li>{@code file_get_savefile} is {@link #fileGetSavefile(String, String, String)};</li>
 *   <li>{@code file_newer} is {@link #fileNewer(String, String)};</li>
 *   <li>{@code file_open} is {@link #open(FileModeEnum, FileTypeEnum)};</li>
 *   <li>{@code file_close} is {@link #close()};</li>
 *   <li>{@code file_skip} is {@link #skipBytes(long)};</li>
 *   <li>{@code file_readc} is {@link #readCharacter()};</li>
 *   <li>{@code file_writec} is {@link #writeCharacter(int)};</li>
 *   <li>{@code file_read} is {@link #read(int)};</li>
 *   <li>{@code file_write} is {@link #write(byte[])};</li>
 *   <li>{@code file_getl} is {@link #getLine(int)};</li>
 *   <li>{@code file_put} is {@link #putLine(String)}.</li>
 * </ul>
 * {@code file_putf} and {@code file_vputf} have no method here: {@link
 * AngFile#putFormattedLine(String, Object...)} formats the text and hands it to {@link
 * #putLine(String)}.
 * <p>
 * Where C takes a file name in each call, the path-level methods here act on the handler's own
 * path ({@link #delete()}, {@link #fileMove(Path)}, {@link #fileExists()}); the exceptions are
 * {@link #fileNewer(String, String)} and {@link #fileGetSavefile(String, String, String)}, which take
 * names and ignore it. C has no unopened state and no lazy open. Here the three write methods
 * ({@link #writeCharacter(int)}, {@link #write(byte[])}, {@link #putLine(String)}) open the
 * file for appending themselves if no write side is open yet, and C's crash on a {@code NULL}
 * handle becomes a {@code false}, {@code null} or {@code -1} result.
 * <p>
 * The divergences from C that have been accepted are recorded in the FileHandler section of
 * {@code docs/Accepted_Deviations.md}. There are ten:
 * <ul>
 *   <li>the UTF-8 cut and the {@code len} floor of {@link #getLine(int)};</li>
 *   <li>the NUL byte that {@link #getLine(int)} keeps, with the rest of the line;</li>
 *   <li>the negative count that {@link #skipBytes(long)} refuses;</li>
 *   <li>the full-precision compare of {@link #fileNewer(String, String)};</li>
 *   <li>the UUID name of {@link #fileGetSavefile(String, String, String)}, which takes the place
 *       of C's random number and its 100 retries, and the long name it does not cut;</li>
 *   <li>the directory that {@link #open(FileModeEnum, FileTypeEnum)} refuses to open for
 *       read;</li>
 *   <li>the append handler, which is write-only;</li>
 *   <li>the negative size for which {@link #read(int)} returns {@code null};</li>
 *   <li>the empty array that {@link #read(int)} returns, where C returns -1, when the read
 *       fails before any byte arrives;</li>
 *   <li>the path of 1024 bytes or more that C cuts to 1023, where Java uses it whole (see
 *       {@link #FileHandler(String)}).</li>
 * </ul>
 * C's {@code file_lock}, {@code file_unlock}, {@code file_get_tempfile} and {@code
 * file_open_hook} have no counterpart here.
 * <p>
 * Class FileHandler coded before 260914, commented in full on 261016, list of accepted
 * divergences completed on 261204, path cut added to the list on 261205, savefile-name item
 * reworded for the UUID on 261205.
 */
public class FileHandler {
    /**
     * True when the last successful {@link #open(FileModeEnum, FileTypeEnum)} was in {@link
     * FileModeEnum#MODE_APPEND}. A successful read or write open clears it. Only {@code open}
     * assigns it: {@link #openInputStream()} and {@link #openOutputStream} retire the old sides
     * and leave it alone. A failed open leaves it as it was, so a failed read over an append
     * side still reports append. {@link #getFileMode()} reads it, together with {@link
     * #outputStream}, to tell append from write.
     * <p>
     * {@link #close()} does not reset it, and a write method that opens the file lazily does
     * not change it. So after a close, a lazy write side (which always appends) reports
     * append only if the last successful {@code open} was an append, and write otherwise.
     * <p>
     * Field appendFile coded before 261016, commented in full on 261016, updated on 261204
     * now that only a successful open changes it, wording corrected on 261205 to say that only
     * {@code open} assigns it.
     */
    private boolean appendFile;

    /**
     * True when the last successful {@link #open(FileModeEnum, FileTypeEnum)} was a write or
     * append open of {@link FileTypeEnum#FTYPE_SAVE}. A successful read open, or any other
     * successful write or append open, clears it. A failed open leaves it as it was, and
     * {@link #close()} does not reset it. False until the first successful {@code open}.
     * <p>
     * C looks at the file type only while opening; here it is kept so that a write method
     * opening the file lazily makes a savefile with owner-only permissions and not an
     * ordinary file. That holds after an append open too, though the append open itself
     * gives the file ordinary permissions, as C's {@code "a+"} does.
     * <p>
     * Field isSave coded before 261016, commented in full on 261016, updated on 261204 now
     * that only a successful open changes it.
     */
    private boolean isSave = false;

    /**
     * Path of the file this handler operates on. Set by the constructor and replaced by {@link
     * #fileMove(Path)} after a successful move. {@link #delete()}, {@link #fileExists()} and
     * every open use it.
     * <p>
     * Field filePath coded before 260914, commented in full on 261016.
     */
    private Path filePath;
    /**
     * Active read stream, or {@code null} when the file is not open for reading. The four-byte
     * pushback lets {@link #getLine(int)} give back up to three bytes of an incomplete UTF-8
     * character, or the one byte that follows a lone {@code '\r'}, and lets {@link
     * #skipBytes(long)} test for the end of the file without losing a byte.
     * <p>
     * Field inputStream coded before 260914, commented in full on 261016.
     */
    private PushbackInputStream inputStream;

    /**
     * Active write stream, or {@code null} when the file is not open for writing. {@link
     * #putLine(String)} wraps it in {@link #bufferedWriter}; the other write methods use it
     * directly.
     * <p>
     * Field outputStream coded before 260914, commented in full on 261016.
     */
    private OutputStream outputStream;

    /**
     * UTF-8 writer over {@link #outputStream}, made by the first {@link #putLine(String)} and
     * flushed after every call, so nothing is held back and the other write methods can use
     * {@code outputStream} directly in between. {@code null} until then and again after any
     * close or reopen of the write side. When set, closing it closes {@code outputStream} too.
     * <p>
     * Field bufferedWriter coded before 261016, commented in full on 261016.
     */
    private BufferedWriter bufferedWriter = null;

    /**
     * Logger used to report I/O failures without throwing to callers.
     * <p>
     * Field logger coded before 260914, commented in full on 261016.
     */
    private final Logger logger = LogManager.getLogger(FileHandler.class);

    /**
     * Creates a new FileHandler from a string path. Nothing is opened, created or looked at on
     * disk: the handler is closed, and {@link #open(FileModeEnum, FileTypeEnum)} makes it
     * usable. C has no such step, as {@code file_open} returns a handle already open. The
     * path is only parsed, so a string the platform cannot parse throws {@link
     * InvalidPathException}.
     * <p>
     * The path is kept whole. C's {@code file_delete}, {@code file_move} and {@code file_open}
     * pass the name through {@code path_parse}, which is {@code my_strcpy} into a 1024-byte
     * buffer, so a name of 1024 bytes or more is cut to its first 1023 and C acts on a
     * different file. Here {@link #delete()}, {@link #fileMove(Path)} and {@link
     * #open(FileModeEnum, FileTypeEnum)} use the full path. {@code path_parse} does no {@code
     * ~} expansion, and the limit is the size of C's buffer on every platform, so nothing
     * differs by operating system. C's {@code file_exists}, {@code file_newer} and {@code
     * file_get_savefile} do not call {@code path_parse}, so {@link #fileExists()} and {@link
     * #fileNewer(String, String)} match C. Recorded as accepted in the FileHandler section of
     * {@code docs/Accepted_Deviations.md}.
     * <p>
     * Function FileHandler coded before 260914, commented in full on 261016, path cut
     * recorded on 261205.
     * @param path The path to create this FileHandler from.
     */
    public FileHandler(String path) {
        filePath = Paths.get(path);
        appendFile = false;
    }

    /**
     * Check to see if this fileHandler is open. C has no counterpart, as an {@code ang_file}
     * exists only while it is open.
     * <p>
     * Function isOpen coded before 260914, commented in full on 261016.
     * @return true if either the inputStream or the outputStream is not null, false if they are
     * both null
     */
    public boolean isOpen() {
        return (inputStream != null || outputStream != null);
    }

    /**
     * Delete the file this is a FileHandler of.
     * <p>
     * Port of {@code file_delete} in {@code z-file.c}, which is {@code remove()} on the name:
     * a missing path gives false, and an empty directory is removed as a file would be. Unlike
     * C, the handler closes itself first so that it does not hold the file open, and the result
     * of that close is ignored: the delete is tried even if the close failed.
     * <p>
     * Function delete coded before 260914, commented in full on 261016.
     * @return True if the file was deleted, false otherwise.
     */
    public boolean delete() {
        File file = new File(filePath.toString());
        
        // Close handles errors internally - no need to catch them here
        close();

        return file.delete();
    }

    /**
     * Moves a file to a new location/name.
     * <p>
     * Port of {@code file_move} in {@code z-file.c}, which is {@code rename()}. An existing
     * target is replaced, and a missing source gives false. Off Windows the move is requested
     * as atomic, as {@code rename} is, so a move across file systems fails where C's
     * {@code rename} fails; on Windows it is an ordinary move that replaces the target.
     * <p>
     * A failed move changes nothing, as in C: an open handler stays open, on its old path,
     * and carries on reading or writing where it was. Two things after a successful move are
     * the handler's own. It closes itself, because the stream it held was opened on the old
     * name and C's handle would go on pointing at the moved file, and its path becomes
     * {@code newFilePath}, so the handler follows the file. A {@code null} target gives false
     * without touching anything.
     * <p>
     * Function fileMove coded before 260914, updated on 261016 to close only after the move
     * has worked, commented in full on 261016.
     * @param newFilePath The path to the new file
     * @return true if the movement occurred, false otherwise
     */
    public boolean fileMove(Path newFilePath) {
        if (newFilePath == null)
            return false;
        
        try {
            String os = System.getProperty("os.name").toLowerCase();
            
            if (os.contains("win")) {
                Files.move(filePath, newFilePath, REPLACE_EXISTING);
            } else {
                Files.move(filePath, newFilePath, REPLACE_EXISTING, ATOMIC_MOVE);
            }
            
            close();
            filePath = newFilePath;
            return true;
        } catch (Exception e) {
            logger.error("An exception has occurred: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Determines whether this file exists.
     * <p>
     * Port of {@code file_exists} in {@code z-file.c}, in the {@code stat()} form that Unix
     * builds use: any path that can be {@code stat}ed exists, so a directory counts, and a
     * symbolic link is followed. (C's Windows form refuses a directory; that form is not the
     * one ported.) C takes the name as an argument; here it is the handler's own path.
     * <p>
     * Function fileExists coded before 260914, commented in full on 261016.
     * @return true if the file exists on the system, false otherwise
     */
    public boolean fileExists() {
        return filePath.toFile().exists();
    }

    /**
     * Makes a new savefile name beside {@code base}: the directory of {@code base}, then {@code
     * userName}, a {@code '-'}, a random UUID, a {@code '.'} and {@code ext}. For example, a
     * {@code base} of {@code /save/Rowan}, an {@code ext} of {@code old} and a {@code userName}
     * of {@code Rowan} give {@code /save/Rowan-3f2b8c1e-9a4d-4e7b-b1c2-5d6e7f8a9b0c.old}. The
     * name returned does not exist yet.
     * <p>
     * Port of {@code file_get_savefile} in {@code z-file.c}, which joins {@code base}, a number
     * below 1000000, {@code '.'} and {@code ext} by plain concatenation. {@code base} keeps
     * C's meaning, the path of the savefile, and the directory is worked out from it like this:
     * <ul>
     *   <li>a {@code base} ending in {@link File#separator} is a directory and is used whole,
     *       so {@code /save/} gives {@code /save/}. The test is made on the string, before it
     *       becomes a {@link Path}, because a {@code Path} drops a trailing separator;</li>
     *   <li>any other {@code base} is a file path, so its last component is dropped and its
     *       parent used: {@code /save/Rowan} gives {@code /save/}, and {@code /save} gives
     *       {@code /}, as C's {@code /save482107.old} lies in the root;</li>
     *   <li>a {@code base} with no parent ({@code Rowan}, {@code .}), and a null or empty
     *       {@code base}, use the working directory, {@code user.dir}. C has no such case.</li>
     * </ul>
     * <p>
     * The name is checked against the disk with {@link Files#exists(Path, LinkOption...)} and
     * drawn again, with a new UUID, while it exists. A UUID carries 122 random bits, so a name
     * that is already taken is very unlikely, and the loop will almost always stop after its
     * first draw; two or more iterations should never be seen in practice. C stops after 100
     * retries and returns the last name even if it exists. Java sets no cap, because the loop
     * could only run on if every UUID it drew named an existing file, which a real disk does
     * not do.
     * <p>
     * Where C's names depend on a random number from {@code Rand_simple}, so that two calls can
     * give the same name, a UUID never repeats in practice, and naming a file never touches
     * the game's generator. C also cuts the name to the size of the caller's buffer, which Java
     * does not. Both differences, and the length of the name, are in the FileHandler section of
     * {@code docs/Accepted_Deviations.md}. C's shorter {@code DJGPP} naming is not ported.
     * <p>
     * {@code userName} is used as given: the caller passes the safe name made by {@code
     * playerSafeName}. A null gives the text {@code null}, and a name holding a separator or
     * {@code ..} leaves {@code base}'s directory.
     * <p>
     * Function fileGetSavefile coded before 260914, commented in full on 261016, reworked to
     * name by UUID and commented in full again on 261205.
     * @param base The path of the savefile, or a directory if it ends in a separator; null or
     *             empty means the working directory
     * @param ext The extension of this file
     * @param userName The player's safe name, the start of the file name
     * @return The full filepath as a string, which did not exist when it was drawn
     */
    public String fileGetSavefile(String base, String ext, String userName) {
        if (base == null || base.isEmpty())
            return getUUIDFileName(System.getProperty("user.dir") + File.separator, userName, ext);
        
        String path;
        
        if (base.endsWith(File.separator)) {
            // This is a directory - simply add on the filename here
            path = base;
        } else {
            // Drop the filename (not needed) and save the directory to a path
            Path filepath = Paths.get(base);
            Path parent = filepath.getParent();
            if (parent == null) parent = Paths.get(System.getProperty("user.dir"));
            path = parent.toString();
        }
        
        if (!path.endsWith(File.separator))
            path = path.concat(File.separator);
        
        String result = getUUIDFileName(path, userName, ext);
        
        while (Files.exists(Paths.get(result)))
            result = getUUIDFileName(path, userName, ext);
        
        return result;
    }
    
    /**
     * Builds one candidate name for {@link #fileGetSavefile(String, String, String)}: {@code
     * path}, {@code username}, {@code '-'}, a fresh {@link UUID#randomUUID()}, {@code '.'} and
     * {@code ext}. It adds no separator, so {@code path} must already end in one, and it does not
     * look at the disk, so the caller tests whether the name is free.
     * <p>
     * Function getUUIDFileName coded on 261205, commented in full on 261205.
     * @param path The directory, ending in a separator
     * @param username The start of the file name
     * @param ext The extension, without the dot
     * @return The candidate name
     */
    private String getUUIDFileName(String path, String username, String ext) {
        return path + username + "-" +  UUID.randomUUID() + "." + ext;
    }

    /**
     * Returns true if the first file was modified more recently than the second,
     * and false otherwise.
     * <p>
     * A missing first file is never newer, and a missing second file is always
     * older than an existing first one, so the existence checks come before any
     * comparison. When both files exist their last-modified times are compared
     * at the full precision the file system reports, with no rounding to whole
     * seconds. A file that cannot be inspected because of an {@link IOException}
     * is logged and treated as not newer.
     * <p>
     * Port of {@code file_newer} in {@code z-file.c}, which {@code stat}s both names and
     * compares {@code st_mtime}. The order of the tests and the strict "later than" are the
     * same; the whole-second compare of C is the one difference, and it is recorded in the
     * FileHandler section of {@code docs/Accepted_Deviations.md}. Both files are named by the
     * arguments and the handler's own path plays no part.
     * <p>
     * Function fileNewer coded before 260914, commented in full on 261016.
     *
     * @param firstFileName  the name of the file that is expected to be newer
     * @param secondFileName the name of the file it is compared against
     * @return false if the first file does not exist<br>
     * true if the first file exists and the second does not<br>
     * true if both exist and the first one's last-modified time is later than
     * the second's<br>
     * false if both exist and the first one's last-modified time is equal to or
     * earlier than the second's, or if reading either time throws an
     * {@link IOException}
     */
    public boolean fileNewer(String firstFileName, String secondFileName) {
        Path firstFilePath = Paths.get(firstFileName);
        Path secondFilePath = Paths.get(secondFileName);

        // Existence first, as C's two stat() calls, then the modified times
        try {
            if (!Files.exists(firstFilePath)) return false;

            if (!Files.exists(secondFilePath)) return true;

            FileTime firstFileTime = Files.getLastModifiedTime(firstFilePath);
            FileTime secondFileTime = Files.getLastModifiedTime(secondFilePath);

            // Accepted deviation (docs/Accepted_Deviations.md): C compares st_mtime in whole
            // seconds; these are compared at full precision
            return firstFileTime.compareTo(secondFileTime) > 0;
        } catch (IOException e) {
            logger.error("An exception has occurred: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Open the file for reading. This is the {@code MODE_READ} branch of {@code file_open} in
     * {@code z-file.c}, {@code fopen(buf, "rb")}. The path is resolved with {@code toRealPath},
     * so a missing file fails and a symbolic link is followed.
     * <p>
     * The new stream is opened first, and no field is touched until it has. A failed open
     * therefore leaves both sides as they were: a read stream already open carries on from
     * where it was, and a write side stays open and writable, as a failed {@code file_open} in
     * C touches no other handle.
     * <p>
     * Once the new stream has opened, the old sides are retired, because only one direction is
     * ever active at a time. A write side is closed (through {@link #bufferedWriter} when there
     * is one, which has nothing left to flush) and forgotten, by {@link #closeOldSides()}. This
     * method leaves {@link #appendFile} alone; {@link #open(FileModeEnum, FileTypeEnum)} clears
     * it once this returns true. An old read stream is closed, so a second open starts again at
     * the beginning of the file. A close that fails is logged and does not undo the open, which
     * still returns true.
     * <p>
     * A directory cannot be opened here, where C's {@code fopen} of a directory succeeds on
     * Linux and only fails when it is read.
     * <p>
     * Function openInputStream coded before 260914, commented in full on 261016, updated on
     * 261204 to open the new stream before retiring either side, wording corrected on 261205
     * to say that it does not touch {@code appendFile}.
     * @return true if the read stream is open, false if the open failed (the reason is logged)
     */
    private boolean openInputStream() {
        PushbackInputStream newStream;
        try {
            // Accepted deviation (docs/Accepted_Deviations.md): FileInputStream refuses a
            // directory here, where C's fopen succeeds and only the first read fails.
            // The pushback size of 4 is the most getLine gives back: up to 3 bytes of a cut
            // UTF-8 character (see incompleteTailLength), or the one byte after a lone '\r'
            newStream = new PushbackInputStream(
                          new BufferedInputStream(
                          new FileInputStream(filePath.toRealPath().toString())), 4);
        } catch (IOException e) {
            logger.error("An exception has occurred while trying to create an input stream: {}", e.getMessage(), e);
            return false;
        }

        closeOldSides();
        
        inputStream = newStream;
        return true;
    }
    
    /**
     * Closes and forgets whichever sides are open, once a new stream has opened in their place.
     * {@link #openInputStream()} and {@link #openOutputStream} call it after the new stream
     * exists and before they store it, so a failed open never reaches it. C has no
     * counterpart: a C handle is one {@code FILE *} and is never swapped.
     * <p>
     * The read stream is closed, then the write side: through {@link #bufferedWriter} when
     * there is one, which closes {@link #outputStream} with it, and directly when there is not.
     * A close that throws is logged and ignored, and the fields are cleared whatever happens,
     * so the caller can store its new stream straight away. {@link #appendFile} and {@link
     * #isSave} are not touched; {@link #open(FileModeEnum, FileTypeEnum)} sets them.
     * <p>
     * Function closeOldSides coded before 261205, commented in full on 261205.
     */
    private void closeOldSides() {
        if (inputStream != null) {
            try {
                inputStream.close();
            } catch (IOException e) {
                logger.error("An exception has occurred while trying to close the input stream: {}", e.getMessage(), e);
            } finally {
                inputStream = null;
            }
        }

        if (outputStream != null) {
            try {
                if (bufferedWriter != null)
                    bufferedWriter.close();
                else
                    outputStream.close();
            } catch (IOException e) {
                logger.error("An exception has occurred while trying to close the output stream: {}", e.getMessage(), e);
            } finally {
                outputStream = null;
                bufferedWriter = null;
            }
        }
    }

    /**
     * Open the file for writing. This is the write and append branches of {@code file_open} in
     * {@code z-file.c}, and the open that the lazy writers use.
     * <p>
     * On a file system with POSIX permissions, {@link FileTypeEnum#FTYPE_SAVE} opens through a
     * byte channel that creates the file with {@code rw-------}, as C's {@code open()} with
     * {@code S_IRUSR | S_IWUSR} does. Every other type opens with {@link
     * Files#newOutputStream}, which gives a new file the default permissions, as {@code fopen}
     * does. {@code options} decide the rest: {@code CREATE_NEW} makes the open fail if the file
     * exists (C's {@code O_EXCL}), {@code TRUNCATE_EXISTING} is {@code "wb"}, and {@code APPEND}
     * is {@code "a+"}.
     * <p>
     * The new stream is opened first, and no field is touched until it has. A failed open
     * therefore leaves both sides as they were: an old write stream stays open and writable,
     * and a read stream carries on from where it was, as a failed {@code file_open} in C
     * touches no other handle. So a handler writing to a savefile that asks for {@code
     * FTYPE_SAVE} again gets false, and goes on writing where it was.
     * <p>
     * Once the new stream has opened, the old sides are retired, as in {@link
     * #openInputStream()}, by {@link #closeOldSides()}. An old write stream is closed through
     * {@link #bufferedWriter} when there is one, and directly when there is not, and both
     * fields are then cleared, so the writer can never outlive its stream ({@link
     * #putLine(String)} flushes after every call, so nothing is lost). Any read stream is
     * closed and forgotten. A close that fails is logged and does not undo the open, which
     * still returns true.
     * <p>
     * Function openOutputStream coded before 260914, commented in full on 261016, updated on
     * 261204 to open the new stream before retiring either side, wording corrected on 261205
     * to describe how the old write side is closed.
     * @param type the file type; only {@code FTYPE_SAVE} changes how the file is created
     * @param options how to open the file
     * @return true if the write stream is open, false if the open failed (the reason is
     * logged)
     */
    private boolean openOutputStream(FileTypeEnum type, OpenOption... options) {
        OutputStream newStream;        
        try {
            Set<OpenOption> optionSet = Set.of(options);
            Set<PosixFilePermission> attrs = PosixFilePermissions
                    .fromString("rw-------");
            
            // Deal with POSIX presence
            if (filePath.getFileSystem().supportedFileAttributeViews().contains("posix") 
                    && type == FileTypeEnum.FTYPE_SAVE) {
                newStream = Channels.newOutputStream(Files.newByteChannel(filePath, optionSet,
                        PosixFilePermissions.asFileAttribute(attrs)));
            } else
                newStream = Files.newOutputStream(filePath, options);

        } catch (IOException e) {
            logger.error("An exception has occurred while trying to create newStream: {}", e.getMessage(), e);
            return false;
        }

        closeOldSides();
        
        outputStream = newStream;
        return true;
    }

    /**
     * Open up a file for reading or writing. It will open up a Stream, either input
     * or output, and once that has worked close down the other stream if it exists.
     * <p>
     * Port of {@code file_open} in {@code z-file.c}, which returns an {@code ang_file} or
     * {@code NULL}; here the handler already exists, so success or failure comes back as a
     * boolean and a failure is logged. The modes follow C's:
     * <ul>
     *   <li>{@link FileModeEnum#MODE_READ} fails on a missing file ({@code "rb"});</li>
     *   <li>{@link FileModeEnum#MODE_WRITE} creates a missing file and truncates an existing
     *       one ({@code "wb"});</li>
     *   <li>{@link FileModeEnum#MODE_WRITE} with {@link FileTypeEnum#FTYPE_SAVE} fails if the
     *       file already exists and creates it owner-only otherwise ({@code O_CREAT | O_EXCL}
     *       with {@code S_IRUSR | S_IWUSR});</li>
     *   <li>{@link FileModeEnum#MODE_APPEND} creates a missing file and keeps an existing
     *       one's contents ({@code "a+"}), whatever the type, so a savefile opened for append
     *       gets ordinary permissions as in C.</li>
     * </ul>
     * {@link #appendFile} and {@link #isSave} are set only once the open has worked, so they
     * describe the last successful open:
     * <ul>
     *   <li>{@link FileModeEnum#MODE_READ} clears both;</li>
     *   <li>{@link FileModeEnum#MODE_WRITE} clears {@code appendFile}, and sets {@code isSave}
     *       only for {@link FileTypeEnum#FTYPE_SAVE};</li>
     *   <li>{@link FileModeEnum#MODE_APPEND} sets {@code appendFile}, and sets {@code isSave}
     *       only for {@link FileTypeEnum#FTYPE_SAVE}, so a later lazy reopen of that savefile
     *       is owner-only even though this open gave it ordinary permissions.</li>
     * </ul>
     * A failed open leaves both flags and both streams as they were, as a failed {@code
     * file_open} in C touches no other handle: whatever was open, in either direction, is still
     * open and usable, and {@link #getFileMode()} still describes it. A successful open retires
     * whatever was open before only once the new stream has opened (see {@link
     * #openInputStream()} and {@link #openOutputStream}).
     * <p>
     * C's {@code file_open_hook}, which C calls after opening in any mode but read, is not
     * ported. A mode with no case here gives false and leaves both flags and both streams as
     * they were, where C asserts; every {@link FileModeEnum} value has a case today, so that
     * path is not reached.
     * <p>
     * Two small differences from C are recorded in the FileHandler section of {@code
     * docs/Accepted_Deviations.md}. A handler opened for append is write-only, where {@code
     * "a+"} also lets C read. And {@link FileModeEnum#MODE_READ} on a directory fails here (see
     * {@link #openInputStream()}).
     * <p>
     * Function open coded before 260914, commented in full on 261016, updated on 261204 to
     * set {@code appendFile} and {@code isSave} only once the open has worked, and again on
     * 261204 now that a failed open leaves a stream in the same direction open too, sentence
     * on a mode with no case corrected on 261205.
     * @param mode The mode to open this file up
     * @param type The type of file; it matters only for {@code FTYPE_SAVE}
     * @return true if the file was opened, false otherwise (C returns {@code NULL})
     */
    public boolean open(@NotNull FileModeEnum mode, @NotNull FileTypeEnum type) {
        boolean result = false;
        
        switch (mode) {
            case FileModeEnum.MODE_READ ->
                result = openInputStream(); 
            case FileModeEnum.MODE_WRITE -> {
                if (type == FileTypeEnum.FTYPE_SAVE)
                    result = openOutputStream(type, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                else
                    result = openOutputStream(type, StandardOpenOption.WRITE,
                            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            }
            case FileModeEnum.MODE_APPEND -> {
                // C's "a+" has no owner-only mode, so a savefile opened for append is created
                // as an ordinary file: FTYPE_TEXT is passed on purpose. Accepted deviation
                // (docs/Accepted_Deviations.md): "a+" lets C read as well, but an append
                // handler here is write-only
                if (type == FileTypeEnum.FTYPE_SAVE)
                    result = openOutputStream(FileTypeEnum.FTYPE_TEXT, StandardOpenOption.APPEND, StandardOpenOption.CREATE);
                else
                    result = openOutputStream(type, StandardOpenOption.APPEND, StandardOpenOption.CREATE);
            }
        }
        
        if (result) {
            appendFile = (mode == FileModeEnum.MODE_APPEND);
            isSave = (mode != FileModeEnum.MODE_READ && type == FileTypeEnum.FTYPE_SAVE);
        }
        
        return result;
    }

    /**
     * Skip a number of bytes in the open stream.
     * <p>
     * Port of {@code file_skip} in {@code z-file.c}, which is {@code fseek(fh, bytes,
     * SEEK_CUR)}. A zero count returns true without moving, and a skip past the end of the
     * file returns true as {@code fseek} does on a regular file, the next read reporting the
     * end. Differences from C: backward skips are not allowed, so a negative count returns
     * false and leaves the position alone, where {@code fseek} would move back (recorded in
     * the FileHandler section of {@code docs/Accepted_Deviations.md}). C's only caller, {@code
     * skip_block} in {@code savefile.c}, never skips back on a sound savefile; a damaged block
     * size of {@code 0x80000000} or more wraps negative in C and can send it back over the
     * header it has just read, which is refused here. And only the read side can be skipped,
     * so a closed handler or one open for writing returns false, where {@code fseek} works on
     * any handle.
     * <p>
     * Function skipBytes coded before 260914, commented in full on 261016, negative count
     * restated on 261204 as a rule against backward skips.
     * @param bytesToSkip The number of bytes to skip
     * @return true if the bytes were successfully skipped, false otherwise
     */
    public boolean skipBytes(long bytesToSkip) {
        if (inputStream == null) return false;
        if (bytesToSkip == 0) return true;

        try {
            // Accepted deviation (docs/Accepted_Deviations.md): fseek would seek back here;
            // backward skips are refused and the position does not move
            if (bytesToSkip < 0) return false;

            long totalLeft = bytesToSkip;
            long skipped = inputStream.skip(bytesToSkip);
            totalLeft -= skipped;
            // skip() can stop short of the end of the file, so probe one byte: if there is
            // one, put it back and skip again; if not, the skip ran past the end, which
            // fseek allows
            while (totalLeft > 0) {
                int b = inputStream.read();
                if (b != -1) {
                    inputStream.unread(b);
                    skipped = inputStream.skip(totalLeft);
                    totalLeft -= skipped;
                } else
                    return true;
            }
            return true;
        } catch (IOException e) {
            logger.error("An exception has occurred: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Closes whichever side of the handler is open, read or write.
     * <p>
     * Port of {@code file_close} in {@code z-file.c}, which is {@code fclose} and returns
     * false if that fails. The read side is closed and cleared first, then the write side
     * (through {@link #bufferedWriter} when there is one). A handler with nothing open returns
     * true, as C has no unopened handle to close. On an {@link IOException} the failure is
     * logged and false returned, and the side that failed is left set. {@link #appendFile} and
     * {@link #isSave} are not reset.
     * <p>
     * Function close coded before 260914, commented in full on 261016, summary rewritten on
     * 261204.
     * @return True if the streams were closed, false otherwise
     */
    public boolean close() {
        if (inputStream == null && outputStream == null 
                && bufferedWriter == null) return true;

        try {
            if (inputStream != null) {
                inputStream.close();
                inputStream = null;
            }
            if (bufferedWriter != null) bufferedWriter.close();
            else if (outputStream != null) outputStream.close();
            outputStream = null;
            bufferedWriter = null;
        } catch (IOException e) {
            logger.error("An exception has occurred: " + e.getMessage(), e);
            return false;
        }

        return true;
    }
    
    /**
     * Says which way the handler is open, as C's {@code ang_file} carries it in its {@code
     * mode} field. The read side wins if it is open, then append, then write.
     * <p>
     * A write side opened lazily by {@link #writeCharacter(int)}, {@link #write(byte[])} or
     * {@link #putLine(String)} always appends to the file, but the lazy open leaves {@link
     * #appendFile} alone, so it reports whatever the last successful {@link #open(FileModeEnum,
     * FileTypeEnum)} left there: {@link FileModeEnum#MODE_APPEND} if that was an append open
     * (closed since), and {@link FileModeEnum#MODE_WRITE} otherwise, including on a handler that
     * has never been opened. C has no lazy open, and its {@code mode} is set by {@code file_open}
     * alone.
     * <p>
     * Function getFileMode coded before 260914, commented in full on 261016, lazy-open paragraph
     * corrected on 261204 to cover a lazy write after an append open.
     * @return {@code MODE_READ}, {@code MODE_APPEND} or {@code MODE_WRITE} for the side that is
     * open, or {@code null} if neither is
     */
    public FileModeEnum getFileMode() {
        if (inputStream != null) return FileModeEnum.MODE_READ;
        if (appendFile && outputStream != null) return FileModeEnum.MODE_APPEND;
        if (outputStream != null) return FileModeEnum.MODE_WRITE;
        return null;
    }

    /**
     * Returns the next character in the input stream.
     * <p>
     * Port of {@code file_readc} in {@code z-file.c}, which returns a bool and hands the byte
     * back through a {@code uint8_t} pointer. Here the byte comes back as 0 to 255 and {@code
     * -1} stands in for C's false. {@code -1} is returned at the end of the file, when no read
     * stream is open (where C would use a {@code NULL} handle), and when an {@link
     * IOException} is logged; C cannot tell the end from an error either. It reads the one
     * stream that {@link #getLine(int)}, {@link #read(int)} and {@link #skipBytes(long)} use,
     * so it carries on from wherever they stopped.
     * <p>
     * Function readCharacter coded before 260914, commented in full on 261016.
     * @return The next character in the input stream, as 0 to 255, or -1
     */
    public int readCharacter() {
        int i = -1;

        if (inputStream == null) return i;

        try {
            i = inputStream.read();
        } catch (IOException e) {
            logger.error("An exception has occurred: " + e.getMessage(), e);
            return -1;
        }

        return i;
    }

    /**
     * Write a character input as an integer to the outputStream.
     * <p>
     * Port of {@code file_writec} in {@code z-file.c}, which is {@code file_write} of one
     * {@code uint8_t}. Only the low eight bits of {@code c} are written. The byte goes
     * straight to {@link #outputStream}, which is safe beside {@link #putLine(String)}
     * because that flushes after every call. Returns false if the read side is open.
     * <p>
     * C has no lazy open. If no write side is open yet, this opens the file for appending,
     * creating it if it is missing, as a savefile (owner-only) if the last {@link
     * #open(FileModeEnum, FileTypeEnum)} was {@code FTYPE_SAVE}; if that open fails the write
     * fails and false is returned.
     * <p>
     * Function writeCharacter coded before 260914, commented in full on 261016.
     * @param c the character to write
     * @return true if the character was written and no exception occurred, false otherwise
     */
    public boolean writeCharacter(int c) {
        if (openOutputStreamToWrite()) {
            try {
                outputStream.write(c);
                return true;
            } catch (Exception e) {
                logger.error("An exception has occurred: " + e.getMessage(), e);
                return false;
            }
        }

        return false;
    }

    /**
     * Makes sure a write side is open before {@link #writeCharacter(int)}, {@link
     * #write(byte[])} or {@link #putLine(String)} writes to it. This is the lazy open those
     * three share. C has no counterpart, because every C write goes to a handle that {@code
     * file_open} has already opened.
     * <p>
     * There are three outcomes:
     * <ul>
     *   <li>the read side is open: false, and nothing is opened or closed;</li>
     *   <li>a write side is already open: true, and that stream is used as it is, so a stream
     *       opened with {@link FileModeEnum#MODE_WRITE} keeps writing where it is, with no
     *       reopen and no truncate;</li>
     *   <li>nothing is open: the result of {@link #openOutputStream(FileTypeEnum,
     *       OpenOption...)}, asked to create the file if it is missing and to append to it
     *       otherwise ({@code CREATE} and {@code APPEND}). The file type is {@code FTYPE_SAVE}
     *       if {@link #isSave} is set, so the new file is owner-only, and {@code FTYPE_TEXT}
     *       if not; only {@code FTYPE_SAVE} changes how the file is created, so the other
     *       label is arbitrary. On failure that has logged the reason and left {@link
     *       #outputStream} {@code null}.</li>
     * </ul>
     * A lazy open leaves {@link #appendFile} and {@link #isSave} alone, so {@link
     * #getFileMode()} reports it as {@link FileModeEnum#MODE_WRITE} unless the last successful
     * {@link #open(FileModeEnum, FileTypeEnum)} was an append.
     * <p>
     * Function openOutputStreamToWrite coded on 261204, commented in full on 261204, updated
     * on 261205 to choose the file type and options itself instead of taking them from each
     * caller.
     * @return true if a write side is open and ready, false if the read side is open or the
     * lazy open failed
     */
    private boolean openOutputStreamToWrite() {
        if (inputStream != null) return false;
        
        if (outputStream != null) return true;
        
        FileTypeEnum type = isSave ? FileTypeEnum.FTYPE_SAVE : FileTypeEnum.FTYPE_TEXT;
        
        return openOutputStream(type, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * Read up to a number of raw bytes from the input stream, blocking until
     * {@code size} bytes have been read or the end of the file is reached. The
     * bytes are returned exactly as stored, with no character decoding, so values
     * above 127 survive unchanged.
     * <p>
     * Port of {@code file_read} in {@code z-file.c}, which is {@code fread(buf, 1, n, fh)}.
     * C fills a caller-supplied buffer and returns the count; here the array's length is
     * the count, so a short array (including a zero-length one at the end of the file) means
     * the file ran out. The bytes are read one at a time from the one read stream, so the
     * end of the file is the {@code -1} that {@link PushbackInputStream#read()} returns, and
     * a byte of value {@code 0xFF} is data.
     * <p>
     * A read that fails part-way logs the {@link IOException} and returns the bytes read
     * before it, as {@code fread} returns its count. Two edges differ from C:
     * <ul>
     *   <li>a negative {@code size} returns {@code null}, the value that stands for C's
     *       {@code -1}, because C's {@code size_t} cannot be negative. Nothing is read. It is
     *       recorded in the FileHandler section of {@code docs/Accepted_Deviations.md};</li>
     *   <li>an {@link IOException} before any byte has been read returns an empty array, where
     *       C returns {@code -1} (it reads nothing and {@code ferror} is set). It is recorded in
     *       the same section.</li>
     * </ul>
     * <p>
     * Function read coded before 260914, retyped from String to byte[] on 261015
     * so the bytes are no longer decoded with the platform's default charset,
     * commented in full on 261016, rewritten on 261205 to return the bytes read before a
     * failure and to return {@code null} for a negative size.
     * @param size The number of bytes to read
     * @return The bytes read, which may be fewer than {@code size} (or none) at the end of
     * the file or after an {@link IOException}; or {@code null} if no input stream is open or
     * {@code size} is negative
     */
    public byte [] read(int size) {
        // Accepted deviation (docs/Accepted_Deviations.md): C's size_t has no negative value;
        // null stands for C's -1, and nothing is read
        if (size < 0) return null;
        if (inputStream == null) return null;
        List<Byte> bytes = new ArrayList<>();

        try {
            for (int index = 0; index < size; index++) {
                int byteRead = inputStream.read();
                if (byteRead != -1) bytes.add((byte) byteRead);
                else break;
            }
        } catch (IOException e) {
            // After some bytes, the bytes so far come back, as fread's count does. Accepted
            // deviation (docs/Accepted_Deviations.md): before any byte, the empty list gives an
            // empty array, where C returns -1
            logger.error("An exception has occurred: {}", e.getMessage(), e);
        }

        byte [] result = new byte[bytes.size()];
        for (int i = 0; i < bytes.size(); i++) {
            result[i] = bytes.get(i);
        }
        
        return result;
    }

    /**
     * Attempt to append raw bytes to the current outputStream, exactly as given.
     * <p>
     * Port of {@code file_write} in {@code z-file.c}, which is {@code fwrite(buf, 1, n, fh) ==
     * n}. Here the whole array is written, so the array's length is C's {@code n}; a caller
     * with fewer bytes to write passes a shorter array. Returns false if the read side is
     * open or an exception occurs.
     * <p>
     * C has no lazy open. If no write side is open yet, this opens the file for appending,
     * creating it if it is missing, as a savefile (owner-only) if the last {@link
     * #open(FileModeEnum, FileTypeEnum)} was {@code FTYPE_SAVE}; if that open fails the write
     * fails and false is returned.
     * <p>
     * Function write coded before 260914, commented in full on 261016.
     * @param toWrite the bytes to append to the stream
     * @return true if the bytes are correctly written, false if an error occurs
     */
    public boolean write(byte [] toWrite) {
        if (openOutputStreamToWrite()) {
            try {
                outputStream.write(toWrite);
                return true;
            } catch (Exception e) {
                logger.error("An exception has occurred: " + e.getMessage(), e);
                return false;
            }
        }

        return false;
    }

    /**
     * Read a line from the inputStream, in at most {@code len - 1} bytes.
     * <p>
     * Port of {@code file_getl} in {@code z-file.c}, built as C builds it on the single-byte
     * read, so it mixes freely with {@link #readCharacter()}, {@link #read(int)} and {@link
     * #skipBytes(long)}. The bytes are collected and decoded once as UTF-8 at the end. Counts
     * are of bytes, as in C. A line ends at:
     * <ul>
     *   <li>{@code '\n'}, {@code "\r\n"} or a lone {@code '\r'}: the ending is consumed and not
     *       returned. Any run of {@code '\r'} before the next byte is swallowed, and the byte
     *       after it is pushed back unless it is {@code '\n'};</li>
     *   <li>the end of the file: the bytes so far are returned, or {@code null} if there are
     *       none (C returns false), so a lone {@code '\r'} at the end of the file is
     *       {@code null};</li>
     *   <li>{@code len - 1} bytes: the line is returned there and the rest comes on the next
     *       call. If a newline follows at once, the next call returns an empty line, as in
     *       C;</li>
     *   <li>a tab that does not fit: the tab is consumed and the line ends early.</li>
     * </ul>
     * A tab otherwise becomes spaces up to the next multiple of {@code TAB_COLUMNS}, counted
     * from the start of the line.
     * <p>
     * Three differences from C, all in the FileHandler section of {@code
     * docs/Accepted_Deviations.md}. When the line stopped because the buffer was full and its
     * last bytes are an incomplete UTF-8 character, those bytes are dropped from the line and
     * pushed back, so the next call starts on a whole character and a line can be up to 3
     * bytes shorter than {@code len - 1}; C returns the cut character as stray bytes. A line
     * that ends at a tab that does not fit is not tested: a tab is never a continuation byte,
     * so in valid UTF-8 it cannot cut a character, and malformed bytes before it come back as
     * {@code U+FFFD}. A {@code len} below 5 is refused with an {@link IllegalArgumentException},
     * checked before anything else, because a buffer under 4 bytes cannot hold the longest
     * character and the pushback would return an empty line without consuming a byte. C takes
     * any {@code len}. A NUL byte stays in the returned string, with the rest of the line
     * after it, where C's buffer is a C string and the line ends at the NUL. Bytes that are
     * not valid UTF-8 decode to {@code U+FFFD}.
     * <p>
     * Function getLine coded before 260914, commented in full on 261016, {@code @return}
     * corrected on 261204 to say how a read error ends the line, NUL difference recorded as
     * accepted on 261204, tab removed from the pushback description on 261205.
     * @param len the size of the buffer in bytes, as C's {@code len}; at most {@code len - 1}
     *            bytes of line are read. Must be 5 or more.
     * @return the line without its ending; {@code null} at the end of the file with nothing
     * read, or when no read stream is open. A read error is logged by {@link #readCharacter()}
     * and ends the line as the end of the file does, as C's {@code file_readc} reports both as
     * false: the bytes read so far come back, or {@code null} if there are none. Also {@code
     * null} if pushing bytes back fails with an {@link IOException}
     * @throws IllegalArgumentException if {@code len} is below 5
     */
    public String getLine(int len) {
        // check enough bytes are to be read to get the longest character
        if (len < 5) {
            String message = "Illegal length for getLine, must be greater than 4";
            logger.fatal(message);
            throw new IllegalArgumentException(message);
        }
        
        if (inputStream == null) return null;
                
        byte [] buffer = new byte[len - 1];
        int index = 0;
        boolean seenCr = false;
        
        try {
            while (index < len - 1) {
                int ch = readCharacter();

                // EOF
                if (ch == -1) {
                    if (index == 0)
                        return null;
                    return new String(buffer, 0, index, StandardCharsets.UTF_8);
                }

                // Any '\r', lone or before '\n': note it and decide on the next byte
                if (ch == '\r') {
                    seenCr = true;
                    continue;
                }

                // not part of \r\n
                if (seenCr && ch != '\n') {
                    inputStream.unread(ch);
                    return new String(buffer, 0, index, StandardCharsets.UTF_8);
                }

                // EOL
                if (ch == '\n') return new String(buffer, 0, index, StandardCharsets.UTF_8);

                // Tab
                if (ch == '\t') {
                    int tabStop = ((index + GameConstants.TAB_COLUMNS)
                            / GameConstants.TAB_COLUMNS)
                            * GameConstants.TAB_COLUMNS;
                    // C's bound is len, not len - 1: a stop at len - 1 fills the buffer exactly
                    if (tabStop >= len) return new String(buffer, 0, index, StandardCharsets.UTF_8);
                    for (int i = index; i < tabStop; i++) {
                        buffer[i] = (byte) ' ';
                    }
                    index = tabStop;
                    continue;
                }

                // Anything else
                buffer[index++] = (byte) ch;
            }

            // Accepted deviation (UTF-8 cut, docs/Accepted_Deviations.md): if the buffer filled
            // part-way through a multi-byte character, push that character's bytes back so the
            // next call starts on a whole character. The tab return above skips this on purpose:
            // a tab cannot cut a valid character
            int bytesToPushBack = incompleteTailLength(buffer, index);
            
            inputStream.unread(buffer, index - bytesToPushBack, bytesToPushBack);
            
            return new String(buffer, 0, index - bytesToPushBack, StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.error("An exception has occurred: {}", e.getMessage(), e);
            return null;
        }
    }
    
    /**
     * Counts the bytes at the end of {@code buffer} that are the start of a UTF-8 character
     * whose remaining bytes have not arrived. {@link #getLine(int)} calls it when a line stops
     * because its buffer is full, and pushes that many bytes back so the next call starts on a
     * whole character. C has no counterpart: its {@code file_getl} cuts the line wherever the
     * buffer fills (see the FileHandler section of {@code docs/Accepted_Deviations.md}).
     * <p>
     * It looks at the last byte and walks back over up to three continuation bytes to the lead
     * byte, then compares the number of bytes present with the length the lead byte promises.
     * The answer is 0 to 3: a complete character, an ASCII byte, a run of stray continuation
     * bytes with no lead byte, and a lead byte followed by too many continuation bytes all give
     * 0, so malformed input is left alone and decodes to {@code U+FFFD}. The most it returns is
     * 3, which is why the read stream has a four-byte pushback.
     * <p>
     * Function incompleteTailLength coded before 261205, commented in full on 261205.
     * @param buffer the bytes collected so far
     * @param index  how many bytes of {@code buffer} are in use; must be at least 1
     * @return the number of trailing bytes to give back, from 0 to 3
     */
    private static int incompleteTailLength(byte[] buffer, int index) {
        int ch = buffer[index - 1] & 0XFF;
        int bytesPresent = 1;
        int pointer = index;
        
        // Count back from the pointer until we either count back 3 bytes
        // or we reach a non-continuation byte
        while ((ch & 0XC0) == 0X80 && pointer > 1 && bytesPresent < 4) {
            bytesPresent++;
            pointer--;
            ch = buffer[pointer - 1] & 0XFF;
        }
        
        int expectedLength = 1;
        
        // Lead byte of a 2-byte character (110xxxxx)
        if ((ch & 0XE0) == 0XC0) expectedLength = 2;

        // Lead byte of a 3-byte character (1110xxxx)
        if ((ch & 0XF0) == 0XE0) expectedLength = 3;

        // Lead byte of a 4-byte character (11110xxx)
        if ((ch & 0XF8) == 0XF0) expectedLength = 4;
        
        // If we have bytesPresent bytes of a split character of
        // length expectedLength, and not all of it, 
        // push back the present bytes
        if (bytesPresent < expectedLength)
            return bytesPresent;
        
        return 0;
    }

    /**
     * Append text to the outputStream exactly as given, encoded as UTF-8 and flushed
     * straight away. No line ending is added, so a caller that wants the text to end
     * a line must include its own {@code '\n'}.
     * <p>
     * Port of {@code file_put} in {@code z-file.c}, which writes its buffer verbatim;
     * {@code file_putf} callers likewise supply their own newline. If no output stream
     * is open yet, one is opened first, creating the file if it is missing and
     * appending to it otherwise (as a savefile, owner-only, if the last {@link
     * #open(FileModeEnum, FileTypeEnum)} was {@code FTYPE_SAVE}). C has no lazy open.
     * <p>
     * The text ends at the first NUL, as it does in C where {@code strlen} sets the length:
     * the NUL and everything after it are not written. A line that begins with a NUL writes
     * nothing and still returns true, as {@code fwrite} of zero bytes does.
     * <p>
     * A write that fails once the write side is open (a full disk, say) returns false and
     * closes the write side, forgetting both {@link #outputStream} and {@link #bufferedWriter},
     * so {@link #isOpen()} is false and {@link #getFileMode()} {@code null} until the next
     * write. That next write opens the file lazily, for appending, so it lands after whatever
     * reached the file before the failure, even when the handler was opened with {@link
     * FileModeEnum#MODE_WRITE}. C's failed {@code fwrite} leaves the {@code FILE *} open and
     * the next {@code file_put} writes at the same place, so the file ends up the same. The
     * stream is dropped because the writer chain over it ({@code BufferedWriter} over {@code
     * OutputStreamWriter}) keeps the text that failed in its buffers, so it cannot be trusted
     * for the next write. {@link #writeCharacter(int)} and {@link #write(byte[])} have no such buffer,
     * and leave the write side open when they fail.
     * <p>
     * Function putLine coded before 260914, updated on 261015 to stop appending a
     * {@code '\n'} so that it writes verbatim like C, updated on 261016 to stop the text at a
     * NUL like {@code strlen}, commented in full on 261016, failed-write paragraph added on
     * 261204.
     * @param line the text to write, with any line ending already in it
     * @return true if the text was written, false if an exception occurred (including
     * the lazy open having failed, or {@code line} being {@code null})
     */
    public boolean putLine(String line) {
        if (line == null || inputStream != null)
            return false;

        if (line.contains(String.valueOf('\0'))) {
            int cut = line.indexOf('\0');
            line = line.substring(0, cut);
        }
        
        if (openOutputStreamToWrite()) {
            try {
                if (bufferedWriter == null)
                    bufferedWriter = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
                bufferedWriter.write(line);
                bufferedWriter.flush();
                return true;
            } catch (Exception e) {
                // Close outputStream itself, not bufferedWriter: closing the writer would try
                // to flush the text that has just failed. Then forget both, so the next write
                // opens the file again and appends, rather than reusing a writer whose buffers
                // still hold the failed text
                try {
                    outputStream.close();
                } catch (IOException e1) {
                    logger.error("An exception has occurred: {}", e1.getMessage(), e1);
                } finally {
                    bufferedWriter = null;
                    outputStream = null;
                }

                logger.error("An exception has occurred: " + e.getMessage(), e);
                return false;
            }
        }
        
        return false;
    }
}