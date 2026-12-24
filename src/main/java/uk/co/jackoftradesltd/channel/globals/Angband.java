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

package uk.co.jackoftradesltd.channel.globals;

public class Angband {
    /**
     * The game's name - C's {@code VERSION_NAME} ({@code [C] src/buildid.h}).
     *
     * <p>It carries no version number. C uses it where the name alone is wanted, such as in the Hall
     * of Fame heading ({@code [C] src/ui-score.c}) and in the path of the user's private directory
     * ({@code [C] src/init.c}).
     *
     * <p>Field versionName coded before 260915, commented in full on 261224.
     */
    public static final String versionName = "Angband";
    /**
     * The game's version number - C's {@code VERSION_STRING} ({@code [C] src/buildid.c}), which
     * this port always resolves to the fallback literal since neither of C's build-time overrides
     * ({@code HAVE_VERSION_H}, {@code BUILD_ID}) is ported.
     *
     * <p>C's {@code VERSION_STRING} is private to {@code buildid.c}; the rest of C reads the number
     * through {@code buildver}, ported as {@link #buildVer}.
     *
     * <p>Field versionString coded before 260915, commented in full on 261224.
     */
    public static final String versionString = "4.2.6";

    /**
     * The game's name and version number joined by one space, {@code "Angband 4.2.6"} - C's
     * {@code buildid} ({@code [C] src/buildid.c}).
     *
     * <p>C writes it where a record should say which game made it, such as the character dump
     * ({@code [C] src/ui-player.c}), a high score entry ({@code [C] src/score.c}) and the spoiler
     * files ({@code [C] src/wiz-spoil.c}).
     *
     * <p>Field buildId coded before 260915, commented in full on 261224.
     */
    public static final String buildId = versionName + " " + versionString;
    /**
     * The version number without the game's name (same as {@link #versionString}) - C's
     * {@code buildver} ({@code [C] src/buildid.c}).
     *
     * <p>C shows it in the heading of {@code do_cmd_version()} ({@code [C] src/ui-command.c}) and on
     * the splash screen ({@code [C] src/ui-display.c}), padded on the right to eight characters.
     *
     * <p>Field buildVer coded before 260915, commented in full on 261224.
     */
    public static final String buildVer = versionString;

    /**
     * The full copyright and licence notice - C's {@code copyright} ({@code [C] src/buildid.c}),
     * followed by a blank line and a line crediting the Java port.
     *
     * <p>C shows its notice to the player from {@code do_cmd_version()}
     * ({@code [C] src/ui-command.c}). No screen in this port shows it yet.
     *
     * <p>Field copyright coded before 260915, commented in full on 260915, updated on 261224 once
     * the credit line named the ANTLR4 grammars.
     */
    public static final String copyright =
            """
                    Copyright (c) 1987-2022 Angband contributors.
                    
                    This work is free software; you can redistribute it and/or modify it
                    under the terms of either:
                    
                    a) the GNU General Public License as published by the Free Software
                       Foundation, version 2, or
                    
                    b) the Angband licence:
                       This software may be copied and distributed for educational, research,
                       and not for profit purposes provided that this copyright and statement
                       are included in all such copies.  Other copyrights may also apply.
                    
                    Java code and ANTLR4 grammars copyright (c) 2026 Rowan Crowther""";
}
