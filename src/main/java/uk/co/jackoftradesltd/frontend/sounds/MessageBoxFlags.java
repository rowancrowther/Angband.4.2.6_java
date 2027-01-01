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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.sounds;

import uk.co.jackoftradesltd.channel.directories.AngbandDirs;

import java.io.File;

/**
 * Names the Win32 {@code MessageBox} {@code MB_*} flags, and gives each one the
 * sound file to play for it, if it has one. C's Windows front end
 * ({@code [C] src/main-win.c}) uses seven of these flags: {@code MB_OK},
 * {@code MB_YESNO}, {@code MB_ICONASTERISK}, {@code MB_ICONEXCLAMATION},
 * {@code MB_ICONINFORMATION}, {@code MB_ICONSTOP} and {@code MB_ICONWARNING}.
 * The rest come from the Win32 API. The constant names are the standard Win32
 * flag names and are self-describing, so all but {@link #MB_ICONASTERISK} are
 * documented here as a group rather than individually.
 *
 * <p>C makes a sound from a flag in one place only: {@code Term_xtra_win_noise}
 * ({@code [C] src/main-win.c}) always calls
 * {@code MessageBeep(MB_ICONASTERISK)}, a sound Windows supplies. Every other
 * flag C names goes to {@code MessageBox()}, which puts up a dialog. So
 * {@link #MB_ICONASTERISK} is the only constant the port raises, and the only
 * one with a real path: the port's own {@code message.wav} in
 * {@link AngbandDirs.ANGBAND_DIRS#SOUNDS}, which stands in for the Windows
 * sound. Every other constant carries an empty path, purely to keep the Win32
 * flag name available for reference.
 *
 * <p>In Win32 some of these names are aliases for one value:
 * {@code MB_ICONINFORMATION} is {@code MB_ICONASTERISK},
 * {@code MB_ICONWARNING} is {@code MB_ICONEXCLAMATION}, and
 * {@code MB_ICONERROR} and {@code MB_ICONSTOP} are {@code MB_ICONHAND}. Here
 * each name is a constant of its own, so {@link #MB_ICONINFORMATION} carries no
 * sound.
 *
 * <p>Class MessageBoxFlags coded before 260916, commented in full on 270101,
 * provenance stamp added on 260916.
 *
 * @author Rowan Crowther
 */
public enum MessageBoxFlags {
    MB_OK(""),
    MB_OKCANCEL(""),
    MB_ABORTRETRYIGNORE(""),
    MB_YESNOCANCEL(""),
    MB_YESNO(""),
    MB_RETRYCANCEL(""),
    MB_CANCELTRYCONTINUE(""),
    MB_ICONHAND(""),
    MB_ICONQUESTION(""),
    MB_ICONEXCLAMATION(""),
    /**
     * The terminal beep, and the only flag that carries a sound. C's
     * {@code Term_xtra_win_noise} ({@code [C] src/main-win.c}) passes it to
     * {@code MessageBeep()}, which plays a sound Windows supplies, so the game's
     * sounds directory has no effect on it there.
     *
     * <p>Here it plays {@code message.wav} from
     * {@link AngbandDirs.ANGBAND_DIRS#SOUNDS}, which a {@code -dsounds=} switch
     * moves. If the folder it names has no {@code message.wav}, the caller logs an
     * error and there is no beep. That difference from C is parked until the sound
     * code is ported.
     *
     * <p>Field MB_ICONASTERISK coded before 260916, commented in full on 270101.
     */
    MB_ICONASTERISK(AngbandDirs.ANGBAND_DIRS.SOUNDS.getPath() + "message.wav"),
    MB_USERICON(""),
    MB_ICONWARNING(""),
    MB_ICONERROR(""),
    MB_ICONINFORMATION(""),
    MB_ICONSTOP(""),
    MB_DEFBUTTON1(""),
    MB_DEFBUTTON2(""),
    MB_DEFBUTTON3(""),
    MB_DEFBUTTON4(""),
    MB_APPLMODAL(""),
    MB_SYSTEMMODAL(""),
    MB_TASKMODAL(""),
    MB_HELP(""),
    MB_SETFOREGROUND(""),
    MB_DEFAULT_DESKTOP_ONLY(""),
    MB_TOPMOST(""),
    MB_RIGHT(""),
    MB_RTLREADING("");

    /**
     * The sound file associated with this message-box style, or a {@link File}
     * wrapping an empty path when no sound is configured. It is built once, when
     * the enum initializes, so the sounds directory in force at that moment is
     * the one it keeps. C holds no file here: the sound behind
     * {@code MessageBeep} ({@code [C] src/main-win.c}) belongs to Windows.
     *
     * <p>Field file coded before 260916, commented in full on 270101,
     * provenance stamp added on 260916.
     */
    private final File file;

    /**
     * Build the constant, wrapping the given path as its associated sound file.
     * The path is not checked: a missing or unreadable file only shows when the
     * caller tries to open it. There is no C counterpart, as the {@code MB_*}
     * flags there are plain numbers from the Win32 headers.
     *
     * <p>Constructor MessageBoxFlags coded before 260916, commented in full on
     * 270101, provenance stamp added on 260916.
     *
     * @param path the sound file path, or empty for no sound
     */
    MessageBoxFlags(String path) {
        file = new File(path);
    }

    /**
     * Returns the sound file associated with this message-box style, so the
     * caller can open and play it. For every constant except
     * {@link #MB_ICONASTERISK} this is a {@link File} wrapping an empty path,
     * which is not a file, so opening it as audio fails. It may still report that
     * it exists, as some JDKs take an empty path to be the working directory. The
     * one caller, the port of C's {@code Term_xtra_win_noise}
     * ({@code [C] src/main-win.c}), passes {@code MB_ICONASTERISK}.
     *
     * <p>Function getFile coded before 260916, commented in full on 270101, renamed
     * from getFileName on 270101.
     *
     * @return the {@link File} associated with this message-box style
     */
    public File getFile() {
        return file;
    }
}
