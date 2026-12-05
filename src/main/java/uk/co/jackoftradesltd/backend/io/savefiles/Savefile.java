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

import uk.co.jackoftradesltd.backend.io.AngFile;
import uk.co.jackoftradesltd.backend.io.enums.FileModeEnum;
import uk.co.jackoftradesltd.backend.io.enums.FileTypeEnum;

import java.nio.file.Path;

/**
 * Savefile-level operations, ported from {@code savefile.c}. At present this holds only the reader for the
 * {@code description} block, {@link #savefileGetDescription(Path)}, which the savefile picker uses to label each
 * entry. Loading and saving the blocks themselves are not ported yet.
 * <p>
 * C keeps most of the block machinery ({@code check_header}, {@code next_blockheader}, {@code skip_block},
 * {@code load_block}) in the same file as static functions. {@code rd_string}, which reads a string out of a loaded
 * block and cuts it to the size of the buffer it is given, is not static: it is declared in {@code savefile.h}.
 * The port has none of them yet, so {@link #savefileGetDescription(Path)} is a partial port.
 * <p>
 * Class Savefile coded on 261017, commented in full on 261205.
 */
public class Savefile {
    /**
     * Try to get the {@code description} block from a savefile, failing gracefully; at present only the open step
     * is ported, so the block is never read. The picker in {@link SavefileGetterImpl} passes the full path of each
     * savefile it finds to this, and keeps the result as that entry's description.
     * <p>
     * Port of {@code savefile_get_description} in {@code savefile.c}. C opens the file for reading, returns
     * {@code NULL} if it cannot, then blanks its static 120-byte description buffer. It then runs
     * {@code check_header}: a bad header gives the text {@code "Invalid savefile"}; a good one makes it walk the
     * block headers, {@code skip_block} every block not named {@code "description"}, read that one with
     * {@code rd_string} and stop. The file is closed on every path that opened it, and the buffer is returned.
     * <p>
     * <b>Outstanding:</b> only the open step is ported. The file is opened and closed, {@code null} is returned
     * if it could not be opened (C's {@code NULL}), and otherwise the result is always the empty string, as the
     * description is never read. Header checking, block scanning and the 119-character cap that C's buffer
     * imposes are not done. The caller in {@link SavefileGetterImpl} passes the result straight to
     * {@code SavefileDetails.setDescription} without a null check.
     * <p>
     * Function savefileGetDescription coded on 261017, commented in full on 261205.
     * @param path the savefile to read
     * @return the text of the description block, {@code null} if the file could not be opened; at present the
     * empty string for any file that opens
     */
    public static String savefileGetDescription(Path path) {
        // Partial port: the open and close below are the port of file_open and file_close, and stay when the rest
        // is written. The empty string is a placeholder, not a C result: in C a file that opens gives either
        // "Invalid savefile" or the text of the description block.
        // TODO check_header, the block scan with skip_block, and rd_string's 119-character cut

        AngFile saveFile = new AngFile(path.toString(), FileModeEnum.MODE_READ);
        
        boolean opened = saveFile.open(FileTypeEnum.FTYPE_TEXT);
        saveFile.close();
        
        if (!opened) return null;
        
        return "";
    }
}
