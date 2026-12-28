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

package uk.co.jackoftradesltd.channel.uichannel;

import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.utils.FlagView;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;

/**
 * The slice of a {@link uk.co.jackoftradesltd.frontend.entries.UIEntry} the core needs while it loads
 * its own data files, carried across the channel inside {@code UIMessage.UIEntriesLoaded}.
 *
 * <p>C has no such type. Its nearest counterpart is three members of {@code struct ui_entry}
 * ({@code ui-entry.c}): {@code name}, {@code combiner_index} and {@code flags}. C keeps that struct
 * private to {@code ui-entry.c}, and other files bind to an entry or read it through that file's
 * functions, all on one thread. This port's core and UI halves run on separate threads with no shared
 * entry list, so the UI side, which loads the entries, sends the core these three fields of each
 * rather than the whole entry.
 *
 * <p>{@link #entryName} is what the core binds properties to, by exact comparison, as C's
 * {@code ui_entry_search} compares with {@code strcmp} for
 * {@code bind_object_property_to_ui_entry_by_name} and
 * {@code bind_player_ability_to_ui_entry_by_name}. C's search covers the template-only records of
 * {@code ui_entry_base.txt} as well as those of {@code ui_entry.txt}, so a spec is sent for every
 * registered entry, templates included. {@link #combinerName} and {@link #entryFlags} are stored with
 * the binding, for {@code UIEntryValueRegistry} to use when it computes the entry's value.
 *
 * <p>Record UIEntrySpec coded before 260924, commented in full on 261228.
 *
 * @param entryName    the entry's internal name, matching {@link uk.co.jackoftradesltd.frontend.entries.UIEntry#getName()}
 * @param combinerName the entry's value-combining strategy, matching {@link uk.co.jackoftradesltd.frontend.entries.UIEntry#getCombineType()}
 * @param entryFlags   the entry's behavioural flags, matching {@link uk.co.jackoftradesltd.frontend.entries.UIEntry#getEntryFlag()}.
 *                     This is the UI entry's own set, not a copy, so both threads hold the same object
 *                     and it must not be changed in place once the spec has been sent
 * @author Rowan Crowther
 */
public record UIEntrySpec(String entryName,
                          CombinerName combinerName,
                          FlagView<ChannelEntryFlag> entryFlags) {
}
