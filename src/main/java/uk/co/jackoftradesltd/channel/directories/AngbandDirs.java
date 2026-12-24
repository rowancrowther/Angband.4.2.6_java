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

package uk.co.jackoftradesltd.channel.directories;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Arrays;

/**
 * Where the game's files live: one entry per data directory, each overridable from the command
 * line. This is the port of C's {@code ANGBAND_DIR_*} globals ({@code [C] src/init.c}), which are
 * string pointers. C's {@code init_file_paths()} sets them all, and {@code change_path()}
 * ({@code [C] src/main.c}) frees one and points it at a new string for each {@code -d}, before
 * {@code init_angband()} opens anything.
 *
 * <p><b>The enum is the store.</b> {@link ANGBAND_DIRS} holds the live path for each directory and
 * is what the rest of the port reads; the private constants below only supply the start-up
 * defaults, copied into the constants once when the enum initializes. Nothing else may hold a
 * path, and that is the whole design: an earlier version had the mapping written in three places -
 * these fields, the enum, and a {@code switch} in {@link #setDirectory} - and that produced
 * two bugs. One name was spelled {@code "archives"} in the switch and {@code "archive"} in
 * the enum, so that override was accepted and silently dropped; and because the enum copied the
 * fields at class-init and {@code setDirectory} wrote the fields, an override never reached the
 * only copy anyone read. Both vanish once there is one place to write and one place to read.
 *
 * <p>The default paths are absolute, built from the working directory, and each ends in a separator
 * so callers can concatenate a file name directly. A {@code -d} path is kept as typed, so it may be
 * relative, as in C; {@code Main.main} adds the separator if it is missing. {@link #setDirectory}
 * and {@link ANGBAND_DIRS#setPath} store what they are given and check neither.
 *
 * <p>Class AngbandDirs coded before 260915, commented in full before 260915, provenance stamp added on 260915,
 * updated on 261224.
 *
 * @author Rowan Crowther
 */
public class AngbandDirs {
    /**
     * The {@code lib/} path segment every default below is built on, directly or through
     * {@link #userPath}. It stands for all three base paths C passes to {@code init_file_paths()}
     * ({@code [C] src/init.c}): {@code configpath}, {@code libpath} and {@code datapath}, whose
     * defaults in {@code config.h} are all {@code ./lib/}. C can change them when it is built; here
     * the segment is fixed.
     *
     * <p>Field libPath coded before 260915, commented in full on 260915, updated on 261224.
     */
    private static final String libPath = File.separator + "lib" + File.separator;

    // C's layout depends on how it was built. This follows the Windows build, which defines
    // USE_PRIVATE_PATHS and has no PRIVATE_USER_PATH: scores, save and panic sit under lib/user/.
    // Without USE_PRIVATE_PATHS those three sit directly under lib/, and a Unix build puts the user
    // directory itself under ~/.angband (config.h, and init_file_paths in init.c).
    /**
     * The {@code lib/user/} path segment every player-accumulated default below is built on. It
     * stands for what C's {@code init_file_paths()} ({@code [C] src/init.c}) holds in
     * {@code ANGBAND_DIR_USER}, and in {@code userpath} when {@code USE_PRIVATE_PATHS} is defined.
     *
     * <p>Field userPath coded before 260915, commented in full on 261224.
     */
    private static final String userPath = libPath + "user" + File.separator;
    /**
     * Logger for the unknown directory name {@link #setDirectory} rejects, which C's
     * {@code change_path()} ({@code [C] src/main.c}) reports through {@code quit_fmt()}.
     *
     * <p>Field logger coded before 260915, commented in full on 261224.
     */
    private static final Logger logger = LogManager.getLogger();
    /**
     * The directory the game was launched from, which every default path is built on. Unlike the
     * directory paths it has no separator added at the end, so a caller joining a file name to it
     * must add one.
     *
     * <p>C has no equivalent variable: its default base paths in {@code config.h} are the relative
     * {@code ./lib/}, resolved against the working directory each time a file is opened. Here the
     * working directory is read once and the defaults are made absolute.
     *
     * <p>Field BASE_DIR coded before 260915, commented in full on 261224.
     */
    public static final String BASE_DIR = System.getProperty("user.dir");

    /*
     * Start-up defaults, and nothing more. Each is read exactly once - by the ANGBAND_DIRS
     * constant that names it - and is final because an override goes to the enum, never here.
     * The two-tier layout mirrors the tree on disk: lib/ holds what ships with the game,
     * lib/user/ what a player accumulates.
     */
    /**
     * Default location of the game's own icon images - C's {@code ANGBAND_DIR_ICONS}
     * ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_ICONS coded before 260915, commented in full on 260915, updated on 261224.
     */
    private static final String ANGBAND_DIR_ICONS = BASE_DIR + libPath + "icons" + File.separator;
    /**
     * Default location of the sound files - C's {@code ANGBAND_DIR_SOUNDS} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_SOUNDS coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_SOUNDS = BASE_DIR + libPath + "sounds" + File.separator;
    /**
     * Default location of the tile sets - C's {@code ANGBAND_DIR_TILES} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_TILES coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_TILES = BASE_DIR + libPath + "tiles" + File.separator;
    /**
     * Default location of the bitmap fonts - C's {@code ANGBAND_DIR_FONTS} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_FONTS coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_FONTS = BASE_DIR + libPath + "fonts" + File.separator;
    /**
     * Default location of the screen/splash text files - C's {@code ANGBAND_DIR_SCREENS}
     * ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_SCREENS coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_SCREENS = BASE_DIR + libPath + "screens" + File.separator;
    /**
     * Default location of the in-game help files - C's {@code ANGBAND_DIR_HELP} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_HELP coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_HELP = BASE_DIR + libPath + "help" + File.separator;
    /**
     * Default location of the game data - C's {@code ANGBAND_DIR_GAMEDATA} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_GAMEDATA coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_GAMEDATA = BASE_DIR + libPath + "gamedata" + File.separator;
    /**
     * Default location of the user-editable customization files (pref files and the like) - C's
     * {@code ANGBAND_DIR_CUSTOMIZE} ({@code [C] src/init.c}), matched on the command line by
     * {@link ANGBAND_DIRS#PREF}'s command-line name, {@code "pref"}.
     *
     * <p>Field ANGBAND_DIR_CUSTOMIZE coded before 260915, commented in full on 260915, updated on 261224.
     */
    private static final String ANGBAND_DIR_CUSTOMIZE = BASE_DIR + libPath + "customize" + File.separator;
    /**
     * Default location of the player's own data - C's {@code ANGBAND_DIR_USER} ({@code [C] src/init.c}),
     * the root the score, save, panic and archive directories sit under.
     *
     * <p>Field ANGBAND_DIR_USER coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_USER = BASE_DIR + userPath;
    /**
     * Default location of panic saves - C's {@code ANGBAND_DIR_PANIC} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_PANIC coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_PANIC = BASE_DIR + userPath + "panic" + File.separator;
    /**
     * Default location of save files - C's {@code ANGBAND_DIR_SAVE} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_SAVE coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_SAVE = BASE_DIR + userPath + "save" + File.separator;
    /**
     * Default location of the score file - C's {@code ANGBAND_DIR_SCORES} ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_SCORES coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_SCORES = BASE_DIR + userPath + "scores" + File.separator;
    /**
     * Default location archived data files are moved to - C's {@code ANGBAND_DIR_ARCHIVE}
     * ({@code [C] src/init.c}).
     *
     * <p>Field ANGBAND_DIR_ARCHIVE coded before 260915, commented in full on 260915.
     */
    private static final String ANGBAND_DIR_ARCHIVE = BASE_DIR + userPath + "archive" + File.separator;
    
    /**
     * Point a directory somewhere else for the rest of the run - the {@code -d<dir>=<path>}
     * switch, and the port of the part of C's {@code change_path()} ({@code [C] src/main.c}) that
     * finds the name and replaces the path. Splitting the argument and creating the directory, which
     * C does in the same function, are done in {@code Main}.
     *
     * <p>Looks the name up and writes through the constant it finds, so the override lands in the
     * one place {@link ANGBAND_DIRS#getPath()} reads from. There is no second table to keep in
     * step: an unknown name simply fails to resolve.
     *
     * <p>Overriding is only safe before anything has opened a file under the old path, which in
     * practice means during argument parsing.
     *
     * <p>An unknown name is fatal, as in C, where {@code change_path()} ends in {@code quit_fmt()}.
     * That is blunt for a class this far from the command line: it logs and ends the JVM with status
     * -1 rather than letting the caller decide, so a test has to run it in a JVM of its own. The
     * caller already validates, so nothing reaches this in practice - {@code Main.main} calls
     * {@code Main.checkDirectoryOption} first, which checks {@link ANGBAND_DIRS#contains} and
     * returns its own error.
     *
     * <p>Function setDirectory coded before 260915, commented in full before 260915, provenance stamp added on 260915,
     * updated on 261224.
     *
     * @param name      the directory's command-line name, as it appears in {@link ANGBAND_DIRS}
     * @param directory the path to use instead, absolute or relative, which should end in a
     *                  separator like the defaults
     */
    public static void setDirectory(String name, String directory) {
        ANGBAND_DIRS dir = ANGBAND_DIRS.getDirectory(name);

        if (dir == null) {
            String message = "Invalid directory name: " + name;
            logger.error(message);
            // Doesn't go through ControlUtils.quit as the UI side isn't yet created
            System.exit(-1);
        } else dir.setPath(directory);
    }

    /**
     * The game's directories: one constant each, pairing the name the command line uses with the
     * path currently in force. The names and their order are those of C's
     * {@code change_path_values} table ({@code [C] src/main.c}).
     *
     * <p>Unusually for an enum these constants are mutable - {@link #setPath} rewrites a path in
     * place. That is deliberate, and faithful: C's {@code ANGBAND_DIR_*} are mutable globals for
     * exactly this reason, and holding the path anywhere else would recreate the two-copies
     * problem described on the enclosing class. The identity of a constant never changes; only
     * where it points.
     *
     * <p>The {@code name} is the command-line spelling, not the constant's, and the two differ where
     * C's history left them differing - {@code PREF} is written {@code "pref"} but points at the
     * customize directory. Always match on {@link #getName()}, never {@link #name()}.
     *
     * <p>Class ANGBAND_DIRS coded before 260915, commented in full before 260915, provenance stamp added on 260915,
     * updated on 261224.
     *
     * @author Rowan Crowther
     */
    public enum ANGBAND_DIRS {
        /**
         * The high score files, {@code scores.raw} and its working copies in C's {@code score.c}.
         *
         * <p>Field SCORES coded before 261224, commented in full on 261224.
         */
        SCORES("scores", ANGBAND_DIR_SCORES),
        /**
         * The data files that define the game, such as {@code monster.txt} and {@code object.txt} -
         * C's {@code ANGBAND_DIR_GAMEDATA}. The port's data loaders build their file names on it.
         *
         * <p>Field GAMEDATA coded before 261224, commented in full on 261224.
         */
        GAMEDATA("gamedata", ANGBAND_DIR_GAMEDATA),
        /**
         * The full-screen text files, such as the {@code news.txt} splash screen and the
         * {@code dead.txt} tombstone - C's {@code ANGBAND_DIR_SCREENS}.
         *
         * <p>Field SCREENS coded before 261224, commented in full on 261224.
         */
        SCREENS("screens", ANGBAND_DIR_SCREENS),
        /**
         * The in-game help files, opened by C's {@code ui-help.c}.
         *
         * <p>Field HELP coded before 261224, commented in full on 261224.
         */
        HELP("help", ANGBAND_DIR_HELP),
        /**
         * The pref files that ship with the game, which C's {@code process_pref_file()}
         * ({@code ui-prefs.c}) reads before the player's own in {@link #USER}. The one constant whose
         * name does not match its directory: {@code -dpref=} moves {@code lib/customize/}.
         *
         * <p>Field PREF coded before 261224, commented in full on 261224.
         */
        PREF("pref", ANGBAND_DIR_CUSTOMIZE),
        /**
         * The font files C's Windows and SDL front ends load.
         *
         * <p>Field FONTS coded before 261224, commented in full on 261224.
         */
        FONTS("fonts", ANGBAND_DIR_FONTS),
        /**
         * The graphical tile sets, and the {@code list.txt} that C's {@code grafmode.c} reads to find
         * them.
         *
         * <p>Field TILES coded before 261224, commented in full on 261224.
         */
        TILES("tiles", ANGBAND_DIR_TILES),
        /**
         * The sound files, opened by C's {@code sound-core.c}.
         *
         * <p>Field SOUNDS coded before 261224, commented in full on 261224.
         */
        SOUNDS("sounds", ANGBAND_DIR_SOUNDS),
        /**
         * The game's own icon and logo images, such as {@code att-32.png}, which C's SDL front ends
         * use. Not the map tiles, which are in {@link #TILES}.
         *
         * <p>Field ICONS coded before 261224, commented in full on 261224.
         */
        ICONS("icons", ANGBAND_DIR_ICONS),
        /**
         * The player's own files, such as pref files and saved option defaults - C's
         * {@code ANGBAND_DIR_USER}. By default
         * {@link #SCORES}, {@link #SAVE}, {@link #PANIC} and {@link #ARCHIVE} are directories inside
         * it, but moving this one does not move them, as in C.
         *
         * <p>Field USER coded before 261224, commented in full on 261224.
         */
        USER("user", ANGBAND_DIR_USER),
        /**
         * The savefiles - C's {@code ANGBAND_DIR_SAVE}. The port's {@code SavefileGetterImpl} and
         * the {@code -l} switch in {@code Main} read it.
         *
         * <p>Field SAVE coded before 261224, commented in full on 261224.
         */
        SAVE("save", ANGBAND_DIR_SAVE),
        /**
         * The panic saves, the emergency savefiles written when the game stops unexpectedly. C builds
         * their paths in {@code savefile.c}.
         *
         * <p>Field PANIC coded before 261224, commented in full on 261224.
         */
        PANIC("panic", ANGBAND_DIR_PANIC),
        /**
         * Data files moved out of {@link #USER} for keeping, such as old {@code randart.txt} files, by
         * C's {@code file_archive()} ({@code datafile.c}).
         *
         * <p>Field ARCHIVE coded before 261224, commented in full on 261224.
         */
        ARCHIVE("archive", ANGBAND_DIR_ARCHIVE);

        /**
         * The name this directory goes by in a {@code -d} switch and in the usage text - the
         * {@code name} member of C's {@code change_path_values} ({@code [C] src/main.c}). Fixed.
         *
         * <p>Field name coded before 260915, commented in full on 261224.
         */
        private final String name;
        /**
         * Where this directory currently points. Not final - {@code -d} replaces it during
         * argument parsing, and this field is the only copy anyone reads. It is the string C's
         * {@code change_path_values} reaches through its {@code path} member, one of the
         * {@code ANGBAND_DIR_*} globals.
         *
         * <p>Field path coded before 260915, commented in full on 261224.
         */
        private String path;

        /**
         * Pair a directory with its command-line name and default path. This does the work of one
         * row of C's {@code change_path_values} ({@code [C] src/main.c}) together with that
         * directory's assignment in {@code init_file_paths()} ({@code [C] src/init.c}).
         *
         * <p>Constructor ANGBAND_DIRS coded before 260915, commented in full on 261224.
         *
         * @param name the command-line name for this directory
         * @param path the default path, taken from the enclosing class's constants
         */
        ANGBAND_DIRS(final String name, final String path) {
            this.name = name;
            this.path = path;
        }

        /**
         * Find the constant whose {@link #getName()} matches, or {@code null} if none does. Case is
         * ignored, as in C's {@code change_path()}, which compares with {@code my_stricmp()}.
         *
         * <p>Function getDirectory coded before 260915, commented in full before 260915, provenance stamp added on
         * 260915, updated on 261224.
         *
         * @param name the command-line name to look for
         * @return the matching constant, or {@code null} if the name is not one of these
         */
        public static ANGBAND_DIRS getDirectory(@NotNull String name) {
            return Arrays.stream(ANGBAND_DIRS.values())
                    .filter(a -> a.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
        }

        /**
         * Whether {@code dirName} names one of these directories - the check the command line
         * makes before accepting a {@code -d} override.
         *
         * <p>Asks {@link #getDirectory}, so the two always agree on what counts as a match. C has no
         * separate function for this: {@code change_path()} ({@code [C] src/main.c}) does the
         * search and the replacement in one loop.
         *
         * <p>Function contains coded before 260915, commented in full on 261224.
         *
         * @param dirName the command-line name to test
         * @return {@code true} if some constant uses that name
         */
        public static boolean contains(String dirName) {
            return (getDirectory(dirName) != null);
        }

        /**
         * The command-line name for this directory, as spelled in C's {@code change_path_values}
         * ({@code [C] src/main.c}).
         *
         * <p>Function getName coded before 260915, commented in full on 261224.
         *
         * @return the command-line name for this directory, which is what {@code -d} matches on
         */
        public String getName() {
            return name;
        }

        /**
         * The path this directory currently points at - the port's equivalent of reading one of
         * C's {@code ANGBAND_DIR_*} globals. C's defaults carry no trailing separator and
         * {@code path_build()} ({@code z-file.c}) adds one; here the path carries it, so a file
         * name is appended directly.
         *
         * <p>Function getPath coded before 260915, commented in full on 261224.
         *
         * @return the path in force now, overrides included; it ends in a separator as long as
         * whoever set it supplied one, as {@code Main.main} does
         */
        public String getPath() {
            return path;
        }

        /**
         * Repoint this directory. Called by {@link AngbandDirs#setDirectory} for {@code -d}, and
         * by tests restoring what they changed - the constants are process-wide, so a test that
         * moves one has to put it back.
         *
         * <p>It is the replacement step of C's {@code change_path()} ({@code [C] src/main.c}), which
         * frees the old string and stores a copy of the new one. Only this directory moves.
         *
         * <p>Function setPath coded before 260915, commented in full on 261224.
         *
         * @param path the path to use, absolute or relative, which should end in a separator like the
         *             defaults
         */
        public void setPath(String path) {
            this.path = path;
        }
    }
}
