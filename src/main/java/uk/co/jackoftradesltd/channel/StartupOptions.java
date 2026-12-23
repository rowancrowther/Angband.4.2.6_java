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

package uk.co.jackoftradesltd.channel;

import uk.co.jackoftradesltd.channel.directories.AngbandDirs;

import java.util.List;

/**
 * The command line, parsed: the start-up settings the {@code -} switches chose, in one immutable
 * value. C has no single counterpart. Its {@code main()} ({@code src/main.c}) walks {@code argv}
 * and keeps {@code -c}, {@code -n} and {@code -m} in locals of its own ({@code select_game},
 * {@code new_game}, {@code mstr}) and {@code -s} in the file-level {@code soundstr}, while
 * {@code -w}, {@code -g} and {@code -u} set the globals {@code arg_wizard} ({@code src/ui-game.c}),
 * {@code arg_graphics} and {@code arg_name} ({@code src/ui-prefs.c}).
 *
 * <p>Some switches have no component. {@code -d} is applied as it is parsed, {@code -l} is
 * answered without starting the game, and C's {@code -f} ({@code arg_force_name},
 * {@code src/ui-birth.c}) and {@code --} are not ported.
 *
 * <p>Lives outside Main on purpose. It is consumed by the front end and, later, by the
 * game loop, and nesting it in the entry point would make both of them depend on the class that
 * happens to hold {@code main()}. As a top-level record it is data that anyone may read and
 * nobody may change.
 *
 * <p>Deliberately holds no behaviour beyond copying {@code useModuleSystem} as it is built, so that
 * a caller who later changes its own list cannot change this value. The copy cannot be modified
 * either, and a {@code null} list or element is refused with a {@link NullPointerException}.
 *
 * <p>An earlier version carried the quit hook as an eighth component; that moved out because a
 * collaborator among the values stops this being a value - it cannot be compared or logged as
 * one, and only the front end could ever have reached the hook, while C's
 * {@code quit_aux} is reachable from everywhere. It also once carried the {@code -d} overrides as
 * a map, which became redundant when {@link AngbandDirs#setDirectory} started applying them as
 * they are parsed.
 *
 * <p>Not everything here is wanted at the same moment, which is worth knowing before threading it
 * further in. {@code requestGraphicsMode} is a display decision the front end needs as it builds;
 * the savefile group - {@code selectSavefile}, {@code startNewCharacter},
 * {@code resurrectDeadCharacter}, {@code useSpecificCharacter} - is not read until the game
 * starts, and {@code selectSavefile} positively requires a display to already exist, since it
 * draws a menu.
 *
 * <p>Class StartupOptions coded before 261223, list copy added on 261223, commented in full on
 * 261223.
 *
 * @param selectSavefile        {@code -c}: pick the savefile from a menu at start-up, overriding
 *                               {@code startNewCharacter}
 * @param startNewCharacter      {@code -n}: roll a new character rather than loading the existing
 *                               savefile
 * @param resurrectDeadCharacter {@code -w}: bring a dead character back, marking the savefile
 * @param requestGraphicsMode    {@code -g}: ask for tiles instead of plain text. A flag is enough
 *                               although C's {@code arg_graphics} is a tile-set number: the only
 *                               value its {@code main()} lets through is 2, because a number after
 *                               {@code -g} ends in usage
 * @param useSpecificCharacter   {@code -u<who>}: the savefile to use. Without {@code -u}, {@code main()}
 *                               passes the login name, or {@code PLAYER} if there is none, and
 *                               nothing here records whether the name was typed or
 *                               that default. The name is held as given: nothing here shortens
 *                               or sanitizes it. Outstanding: C's {@code user_name()}
 *                               ({@code src/main.c}) capitalizes the login name, and
 *                               {@code Main.main} does not
 * @param useSoundModule         {@code -s<mod>}: the sound backend to use. Always empty - the
 *                               option is not parsed yet
 * @param useModuleSystem        {@code -m<sys>}: the front-end modules to use. Always empty, as the
 *                               option is not parsed. C keeps one name, the last given, and
 *                               starts the front end of that name from its own table; this port
 *                               does not need that while Swing is the only one
 * @author Rowan Crowther
 */
public record StartupOptions(boolean selectSavefile,
                             boolean startNewCharacter,
                             boolean resurrectDeadCharacter,
                             boolean requestGraphicsMode,
                             String useSpecificCharacter,
                             String useSoundModule,
                             List<String> useModuleSystem) {
    /**
     * Replace {@code useModuleSystem} with an unmodifiable copy, and take the other six components
     * as given.
     *
     * <p>Constructor StartupOptions coded on 261223, commented in full on 261223.
     *
     * @throws NullPointerException if {@code useModuleSystem} is {@code null} or holds a
     *                              {@code null} element
     */
    public StartupOptions{
        useModuleSystem = List.copyOf(useModuleSystem);
    }
}
