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

/**
 * Holds the information that can be read back from a {@link SavefileGetterImpl}
 * for one savefile found while enumerating the savefile directory.
 * <p>
 * This is the Java port of {@code struct savefile_details} from the original C
 * source ({@code src/ui-game.h}). The C struct is a plain data holder with no
 * behaviour of its own &mdash; it is populated field-by-field by {@code
 * got_savefile()} in {@code src/ui-game.c} &mdash; so this class mirrors that
 * shape as a plain JavaBean rather than porting any control flow. Where the C
 * struct leaves its fields zero-initialized (via {@code mem_zalloc}) until
 * populated, this class starts {@link #fileName} and {@link #description} as
 * empty strings instead of {@code null}. The empty string holds only until the
 * first entry is populated: {@link #description} can then be {@code null}, as C's
 * {@code desc} can be {@code NULL}, meaning no description could be read (see
 * {@link #description}).
 * <p>
 * C's {@code got_savefile()} owns the strings and frees them on each refill
 * ({@code string_free} then {@code string_make}); Java strings are immutable
 * and garbage collected, so this class needs no equivalent. C code that
 * displays an entry prints {@code fnam + foff}, that is the file name with the
 * player-specific prefix skipped, followed by {@code desc} only when it is
 * non-{@code NULL} ({@code ui-game.c}, savefile picker; {@code main.c},
 * function {@code list_saves()}). The "no entry yet" state is not held here: C
 * keeps it in {@code have_details} on the getter, and {@code
 * get_savefile_details()} returns {@code NULL} while it is false, which is
 * {@link SavefileGetterImpl}'s concern, not this class's.
 * <p>
 * Class SavefileDetails coded before 260915, commented in full on 261205.
 *
 * @author Rowan Crowther
 */
public class SavefileDetails {
    /**
     * The file name component of the savefile's path, without any directory
     * prefix. Corresponds to {@code fnam} in {@code struct savefile_details}.
     * <p>
     * Starts as the empty string where C's {@code fnam} starts {@code NULL}
     * (accepted: Java holds no {@code NULL} until a caller passes one).
     * <p>
     * Field fileName coded before 260915, commented in full on 261205.
     */
    private String fileName;
    /**
     * The human-readable description of the savefile, as produced by the C
     * original's {@code savefile_get_description()}. Corresponds to {@code
     * desc} in {@code struct savefile_details}.
     * <p>
     * May be {@code null} once an entry has been populated, as C's {@code desc}
     * may be {@code NULL}: C's {@code string_make(NULL)} returns {@code NULL},
     * so {@code desc} is {@code NULL} when {@code savefile_get_description()}
     * could not open the file, and the savefile picker in {@code ui-game.c}
     * then shows the name with no description. {@code
     * SavefileGetterImpl.gotSavefile()} passes that result straight to {@link
     * #setDescription(String)}, so a caller reading {@link #getDescription()}
     * must null-check it. The empty string is only the state before any entry
     * has been populated.
     * <p>
     * Field description coded before 260915, commented in full on 261205.
     */
    private String description;
    /**
     * The offset into {@link #fileName} at which the player-specific prefix
     * ends, so callers can skip past it when displaying the name. Corresponds
     * to {@code foff} in {@code struct savefile_details}, which is a {@code
     * size_t} in C; this class narrows it to {@code int} since the prefix is
     * always a short string length and never negative. In C the value is
     * {@code strlen} of the {@code "<uid>."} prefix when built with {@code
     * SETGID}, and {@code 0} otherwise, which is the case this port covers.
     * <p>
     * Field offset coded before 260915, commented in full on 261205.
     */
    private int offset;

    /**
     * Creates an empty details holder, with {@link #fileName} and {@link
     * #description} set to the empty string and {@link #offset} set to zero.
     * The C struct has no equivalent constructor &mdash; it relies on {@code
     * got_savefile()} to zero-allocate and then populate it &mdash; so this
     * constructor exists only to give the Java port a well-defined starting
     * state before its setters are called.
     * <p>
     * Function SavefileDetails coded before 260915, commented in full on
     * 261205.
     */
    public SavefileDetails() {
        this.fileName = "";
        this.description = "";
        this.offset = 0;
    }

    /**
     * Returns the file name component of the savefile's path. Reads {@code
     * fnam} of {@code struct savefile_details}; the empty string until {@link
     * #setFileName(String)} is called.
     * <p>
     * Function getFileName coded before 260915, commented in full on 261205.
     *
     * @return the file name
     */
    public String getFileName() {
        return fileName;
    }

    /**
     * Sets the file name component of the savefile's path. Stores the value as
     * given, with no copy or validation; C's {@code got_savefile()} does the
     * equivalent with {@code string_make(fname)}.
     * <p>
     * Function setFileName coded before 260915, commented in full on 261205.
     * @param fileName the file name
     */
    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    /**
     * Returns the human-readable description of the savefile. Reads {@code
     * desc} of {@code struct savefile_details}. The result can be {@code null}
     * once an entry has been populated (C's {@code NULL} {@code desc}), so
     * callers must null-check it before appending it to a displayed name.
     * <p>
     * Function getDescription coded before 260915, commented in full on
     * 261205.
     * @return the description, or {@code null} if none could be read
     */
    public String getDescription() {
        return description;
    }

    /**
     * Sets the human-readable description of the savefile. A {@code null}
     * argument is stored as {@code null}, matching C's {@code
     * string_make(NULL)}, which returns {@code NULL}; it is not turned into
     * the empty string.
     * <p>
     * Function setDescription coded before 260915, commented in full on
     * 261205.
     * @param description the description, or {@code null} if none could be read
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * Returns the offset into {@link #fileName} at which the player-specific
     * prefix ends. Reads {@code foff} of {@code struct savefile_details};
     * {@code 0} until {@link #setOffset(int)} is called.
     * <p>
     * Function getOffset coded before 260915, commented in full on 261205.
     * @return the prefix offset
     */
    public int getOffset() {
        return offset;
    }

    /**
     * Sets the offset into {@link #fileName} at which the player-specific
     * prefix ends. Stores the value as given; a negative value is not
     * rejected, as C's unsigned {@code size_t} cannot hold one, so callers
     * must pass a non-negative value.
     * <p>
     * Function setOffset coded before 260915, commented in full on 261205.
     * @param offset the prefix offset
     */
    public void setOffset(int offset) {
        this.offset = offset;
    }
}
