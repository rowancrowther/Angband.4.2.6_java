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

package uk.co.jackoftradesltd.channel.enums;

import org.apache.commons.lang3.stream.Streams;

/**
 * The per-entry configuration flags a UI entry's {@code flags} field can carry — the Java form of
 * the unnamed enum in C's {@code ui-entry.c} ({@code ENTRY_FLAG_TIMED_AUX = 1},
 * {@code ENTRY_FLAG_TEMPLATE_ONLY = (1UL << 20)}) and of the {@code entry_flags[]} table there, an
 * array of {@code struct entry_flag} that pairs the one settable flag's data-file string with its bit.
 *
 * <p>Held as a {@link uk.co.jackoftradesltd.channel.utils.Flag} of this enum rather than as raw
 * bits, so — unlike C, which packs {@link #ENTRY_FLAG_TIMED_AS_AUX} at bit 0 and
 * {@link #ENTRY_FLAG_TEMPLATE_ONLY} at bit 20 purely to keep the two from colliding — membership is
 * what every caller tests, and neither constant's ordinal carries any meaning.
 *
 * <p>Class ChannelEntryFlag coded before 260919, commented in full on 261224.
 *
 * @author Rowan Crowther
 */
public enum ChannelEntryFlag {
    /**
     * Marks an entry as existing only to be copied from via a {@code template:} directive, never to
     * be displayed or computed on its own — the Java form of C's {@code ENTRY_FLAG_TEMPLATE_ONLY}
     * ({@code ui-entry.c}). No {@code flags:} directive can set it: C's own comment calls it
     * "used internally; not set from within the configuration files". Instead, {@code run_parse_ui_entry}
     * ({@code ui-entry.c}) stamps every entry loaded from {@code ui_entry_base.txt} with it
     * before {@code ui_entry.txt} is parsed, and {@code parse_entry_template}
     * ({@code ui-entry.c}) clears it again on the real entry a {@code template:} directive
     * builds from one of those bases — {@code tentry->flags & ~ENTRY_FLAG_TEMPLATE_ONLY}. The port
     * keeps the same pairing: {@code UIEntryBaseAssembler} sets it on every base it assembles, and
     * {@code UIEntryAssembler} clears it on a real entry that copies a base's flags, which is what
     * lets {@code UIEntryCode} skip templates when it walks the registry for display.
     *
     * <p>Constant ENTRY_FLAG_TEMPLATE_ONLY coded before 260919, commented in full on 261224.
     */
    ENTRY_FLAG_TEMPLATE_ONLY,

    /**
     * Treats the entry's timed value as an auxiliary (secondary) figure rather than its primary
     * one — the Java form of C's {@code ENTRY_FLAG_TIMED_AUX}, bound to the data-file string
     * {@code "TIMED_AS_AUX"} in C's {@code entry_flags[]} table ({@code ui-entry.c}) and switched
     * on by a record's own {@code flags:} directive naming it. This constant is named after that
     * data-file string rather than after C's internal identifier, which is why the two spellings
     * differ.
     *
     * <p>On an entry that carries it, C's value computations in {@code ui-entry.c} put the timed
     * effect's value in the auxiliary figure, and skip the object properties and player abilities
     * that are themselves bound as auxiliary, so the two do not share that figure.
     * {@code UIEntryValueRegistry} is where the port tests it.
     *
     * <p>Constant ENTRY_FLAG_TIMED_AS_AUX coded before 260916, commented in full on 261224.
     */
    ENTRY_FLAG_TIMED_AS_AUX;

    /**
     * Finds the flag with a given bare name, compared exactly, as {@code parse_entry_flags}
     * ({@code ui-entry.c}) compares it with {@code streq}. {@code "TIMED_AS_AUX"} gives
     * {@link #ENTRY_FLAG_TIMED_AS_AUX}, while {@code "timed_as_aux"} and
     * {@code "ENTRY_FLAG_TIMED_AS_AUX"} give {@code null}.
     *
     * <p>It differs from a search of C's {@code entry_flags[]} table in one name:
     * {@code "TEMPLATE_ONLY"} finds {@link #ENTRY_FLAG_TEMPLATE_ONLY}, which has no row there.
     * {@link #lookupStrictNoSentinel(String)} refuses that too, and is the one to use on a name from
     * a data file.
     *
     * <p>Function lookupStrict coded before 261224, commented in full on 261224.
     *
     * @param text the bare flag name, without the {@code ENTRY_FLAG_} prefix; may be {@code null}
     * @return the matching constant, or {@code null} for a prefixed name, a name in the wrong case,
     *         an unknown name or {@code null}
     */
    public static ChannelEntryFlag lookupStrict(String text) {
        if (text == null) return null;

        String flag = "ENTRY_FLAG_" + text;
        return Streams.of(values()).filter(e -> e.name().equals(flag)).findFirst().orElse(null);
    }

    /**
     * Finds the flag a data file's {@code flags:} directive names, accepting exactly the names in C's
     * {@code entry_flags[]} table ({@code ui-entry.c}), which has one row: {@code "TIMED_AS_AUX"}. It
     * is {@link #lookupStrict(String)} with {@link #ENTRY_FLAG_TEMPLATE_ONLY} answered as "not found".
     * Where this gives {@code null}, C's {@code parse_entry_flags} returns
     * {@code PARSE_ERROR_INVALID_FLAG}.
     *
     * <p>{@code UIEntryAssembler} and {@code UIEntryBaseAssembler} pass it to
     * {@link uk.co.jackoftradesltd.channel.utils.Flag#grab} for the {@code flags:} names of
     * {@code ui_entry.txt} and {@code ui_entry_base.txt}.
     *
     * <p>Function lookupStrictNoSentinel coded before 261224, commented in full on 261224.
     *
     * @param text the bare flag name, without the {@code ENTRY_FLAG_} prefix; may be {@code null}
     * @return {@link #ENTRY_FLAG_TIMED_AS_AUX} for {@code "TIMED_AS_AUX"}, otherwise {@code null}
     */
    public static ChannelEntryFlag lookupStrictNoSentinel(String text) {
        ChannelEntryFlag flag = lookupStrict(text);

        // A real flag, not a NONE or MAX, but internal: C's entry_flags[] has no row for it, so no data file can set it.
        if (flag == ENTRY_FLAG_TEMPLATE_ONLY) return null;

        return flag;
    }
}
