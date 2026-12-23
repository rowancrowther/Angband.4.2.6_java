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

package uk.co.jackoftradesltd.middle.enums;

import org.jetbrains.annotations.Contract;

import java.util.Arrays;
import java.util.Locale;

/**
 * The trap flags, mirroring the C original's {@code TRF_*} constants, generated in C from
 * {@code list-trap-flags.h} ({@code trap.h}). Each constant carries the description string from
 * the same header. The declaration order matches C, so the order is the C numbering; a flag set
 * is held as a {@code Flag<TrapEnum>}. {@code TRF_NONE} is a real member here (it is C's flag 0
 * too), and {@code TRF_MAX} is the count sentinel.
 *
 * <p>Enum TrapEnum coded on 261001, commented in full on 261001.
 *
 * @author Rowan Crowther
 */
public enum TrapEnum {
    /**
     * No trap appears here
     */
    TRF_NONE(""),

    /**
     * This square/object is trapped by a glyph
     */
    TRF_GLYPH("Is a glyph"),

    /**
     * The player has set a trap here
     */
    TRF_TRAP("Is a player trap"),

    /**
     * This trap is visible
     */
    TRF_VISIBLE("Is visible"),

    /**
     * This trap is invisible - this flag is never used
     */
    TRF_INVISIBLE("Is invisible"), // UNUSED

    /**
     * This trap can be set on a floor
     */
    TRF_FLOOR("Can be set on a floor"),

    /**
     * This trap teleports the player down a level
     */
    TRF_DOWN("Takes the player down a level"),

    /**
     * This trap moves the player
     */
    TRF_PIT("Moves the player onto the trap"),

    /**
     * This trap disappears after being activated
     */
    TRF_ONETIME("Disappears after being activated"),

    /**
     * This trap is magical, if this trap flag is not set then the trap is physical
     */
    TRF_MAGICAL("Has magical activation (absence of this flag means physical)"),

    /**
     * The player can make a saving throw to avoid all effects
     */
    TRF_SAVE_THROW("Allows a save from all effects by standard saving throw"),

    /**
     * The player can avoid effects based on their AC
     */
    TRF_SAVE_ARMOR("Allows a save from all effects due to AC"),

    /**
     * This trap is set on a lock on a door
     */
    TRF_LOCK("Is a door lock"),

    /**
     * This trap's effect occurs a certain time after it is tripped
     */
    TRF_DELAY("Has a delayed effect"),

    /**
     * This trap is a web
     */
    TRF_WEB("Is a web"),

    /**
     * Count sentinel, C's {@code TRF_MAX}; not a real flag. Its description is empty.
     */
    TRF_MAX("");

    /**
     * The text C's {@code list-trap-flags.h} gives the flag, kept word for word (the empty string
     * for {@code TRF_NONE} and {@code TRF_MAX}).
     *
     * <p>Field description coded on 261001, commented in full on 261001.
     */
    private final String description;

    /**
     * Binds each constant to its description.
     *
     * <p>Constructor TrapEnum coded on 261001, commented in full on 261001.
     *
     * @param description the description string from {@code list-trap-flags.h}
     */
    @Contract(pure = true)
    TrapEnum(String description) {
        this.description = description;
    }

    /**
     * Gets the description string for this trap flag, as C's {@code list-trap-flags.h} words it.
     *
     * <p>Method getDescription coded on 261001, commented in full on 261001.
     *
     * @return the description string for this trap flag
     */
    @Contract(pure = true)
    public String getDescription() {
        return description;
    }
    
    /**
     * Finds a trap flag by name, sentinels included. It ignores case and takes the {@code TRF_}
     * prefix as optional, so {@code "TRAP"}, {@code "trap"} and {@code "TRF_TRAP"} all give
     * {@link #TRF_TRAP}.
     *
     * <p>C has no such search of its own: {@code lookup_flag} ({@code datafile.c}) walks the
     * {@code trap_flags} table ({@code init.c}) and compares the bare name with {@code streq}, so
     * only {@code "TRAP"} would be found there. The leniency, and finding {@link #TRF_NONE} and
     * {@link #TRF_MAX}, are accepted for every enum lookup ({@code docs/Accepted_Deviations.md},
     * "Enum lookups"). A data-file reader wants {@link #lookupNoSentinel(String)} instead.
     *
     * <p>Method lookup coded before 261223, commented in full on 261223.
     *
     * @param trap the flag name, with or without {@code TRF_}, in any case; may be {@code null}
     * @return the matching constant, or {@code null} if {@code trap} is {@code null} or names none
     */
    public static TrapEnum lookup(String trap) {
        if (trap == null) return null;
        
        trap = trap.toUpperCase(Locale.ROOT);
        
        if (!trap.startsWith("TRF_")) {
            trap = "TRF_" + trap;
        }
        
        String search = trap;
        
        return Arrays.stream(values()).filter(t -> search.equals(t.name())).findFirst().orElse(null);
    }

    /**
     * Finds a trap flag by name for a {@code flags:} line of {@code trap.txt}: the same search as
     * {@link #lookup(String)}, but {@link #TRF_NONE} and {@link #TRF_MAX} are answered as "not
     * found". {@code TrapAssembler} passes it to {@code Flag.grab}, which turns the {@code null}
     * into a refusal.
     *
     * <p>C refuses both names too. {@code lookup_flag} ({@code datafile.c}) starts at
     * {@code FLAG_START} (1), past the {@code "NONE"} in slot 0 of {@code trap_flags}
     * ({@code init.c}), and that table has no {@code "MAX"} entry. The table behind {@code save:}
     * does have one, which is why {@code ObjectFlag.lookupNoSentinel} still finds {@code OF_MAX}.
     *
     * <p>Method lookupNoSentinel coded before 261223, commented in full on 261223.
     *
     * @param s the flag name, with or without {@code TRF_}, in any case; may be {@code null}
     * @return the matching flag, or {@code null} if {@code s} is {@code null}, names no constant or
     *         names a sentinel
     */
    public static TrapEnum lookupNoSentinel(String s) {
        TrapEnum result = lookup(s);
        
        if (result == TRF_NONE || result == TRF_MAX)
            return null;
        
        return result;
    }
}
