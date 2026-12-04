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

/**
 * The Java home for functions ported from C's {@code datafile.c}.
 *
 * <p>For now it holds one stub, {@link #deactivateRandartFile()}, so that
 * {@code PlayerBirth.doCmdAcceptCharacter} can be ported and tested before the save/load work in
 * chapter 8. The rest of {@code datafile.c} (the parse and write routines, {@code file_archive},
 * {@code randart_file_exists}, {@code activate_randart_file}) is not ported in this class.
 *
 * <p>Class Datafile coded before 261204, commented in full on 261204.
 */
public class Datafile {

    /**
     * Archives the randart file for the current randart seed. This is a stub of C's
     * {@code deactivate_randart_file} ({@code datafile.c}) and does nothing yet.
     *
     * <p>In C it writes {@code seed_randart} as eight lower-case hex digits ({@code "%08lx"}) and
     * passes that to {@code file_archive("randart", buf)}. That moves {@code randart.txt} out of the
     * user directory into the archive directory as {@code randart_<seed>.txt}, with
     * {@code archive_user_pfx} in front of the name when one is set. C calls it from
     * {@code do_cmd_accept_character} ({@code player-birth.c}), from loading a savefile
     * ({@code load.c}) and from {@code ui-game.c}, and also from the spoiler front end
     * ({@code main-spoil.c}), the stats wizard ({@code wiz-stats.c}) and the borg
     * ({@code borg-reincarnate.c}). In the port, the only callers so far are the two in
     * {@code PlayerBirth.doCmdAcceptCharacter}.
     *
     * <p>The finished port reads the seed from {@code GameState.getSeedRandart()}. It also needs
     * {@code file_archive}, which builds the archive name and calls {@code file_move}, and the
     * {@code archive_user_pfx} setter {@code set_archive_user_prefix}. Neither of those two is ported
     * yet.
     *
     * <p>Function deactivateRandartFile coded before 261204, commented in full on 261204.
     */
    public static void deactivateRandartFile() {
        // Stub method: C's deactivate_randart_file formats seed_randart as "%08lx" and calls
        // file_archive("randart", buf). file_archive is not ported yet.
        // TODO: Implement this in chapter 8
    }
}
