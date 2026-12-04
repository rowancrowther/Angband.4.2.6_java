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

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Unit tests for {@link Datafile}, the port of C's {@code datafile.c}.
 *
 * <p>Only {@link Datafile#deactivateRandartFile()} exists, and it is an empty stub. The enabled
 * tests pin the one thing callers rely on today: it can be called, repeatedly and in any state,
 * without throwing, which is what {@code PlayerBirth.doCmdAcceptCharacter} needs. The disabled
 * tests record what C's {@code deactivate_randart_file} does, with expected values worked out
 * from {@code datafile.c} ({@code "%08lx"} of {@code seed_randart}, then
 * {@code file_archive("randart", buf)}), so they are ready to switch on when {@code file_archive}
 * is ported in chapter 8.
 *
 * <p>Class DatafileTest coded on 261204, commented in full on 261204.
 *
 * @author Rowan Crowther
 */
class DatafileTest {

    /**
     * The stub must not throw, whatever the state of the game.
     *
     * <p>Test deactivateRandartFileDoesNotThrow coded on 261204, commented in full on 261204.
     */
    @Test
    void deactivateRandartFileDoesNotThrow() {
        assertDoesNotThrow(Datafile::deactivateRandartFile);
    }

    /**
     * {@code do_cmd_accept_character} calls it twice in one run when {@code birth_randarts} is
     * set, and the second call finds {@code randart.txt} already gone. C's {@code file_move} just
     * fails quietly there, so a second call must not throw either.
     *
     * <p>Test deactivateRandartFileTwiceDoesNotThrow coded on 261204, commented in full on 261204.
     */
    @Test
    void deactivateRandartFileTwiceDoesNotThrow() {
        assertDoesNotThrow(() -> {
            Datafile.deactivateRandartFile();
            Datafile.deactivateRandartFile();
        });
    }

    /**
     * With {@code seed_randart} = {@code 0x1a2b} and no archive prefix, C builds the name
     * {@code randart_00001a2b.txt}: {@code "%08lx"} pads to eight digits with zeros and writes
     * lower-case hex. {@code randart.txt} then leaves the user directory and appears in the archive
     * directory under that name.
     *
     * <p>Test deactivateRandartFileArchivesUnderPaddedLowerCaseSeed coded on 261204, commented in
     * full on 261204.
     */
    @Test
    @Disabled("file_archive is not ported yet (chapter 8)")
    void deactivateRandartFileArchivesUnderPaddedLowerCaseSeed() {
        // Set seed_randart to 0x1a2b, put randart.txt in the user dir, call the method, and expect
        // randart_00001a2b.txt in the archive dir and no randart.txt left in the user dir.
    }

    /**
     * With {@code archive_user_pfx} set to {@code "bob_"} and {@code seed_randart} =
     * {@code 0xdeadbeef}, the prefix goes in front of the whole file name, so the archived file is
     * {@code bob_randart_deadbeef.txt}.
     *
     * <p>Test deactivateRandartFileHonoursArchiveUserPrefix coded on 261204, commented in full on
     * 261204.
     */
    @Test
    @Disabled("file_archive and set_archive_user_prefix are not ported yet (chapter 8)")
    void deactivateRandartFileHonoursArchiveUserPrefix() {
        // Call set_archive_user_prefix("bob_"), set seed_randart to 0xdeadbeef, put randart.txt in
        // the user dir, call the method, and expect bob_randart_deadbeef.txt in the archive dir.
    }
}
