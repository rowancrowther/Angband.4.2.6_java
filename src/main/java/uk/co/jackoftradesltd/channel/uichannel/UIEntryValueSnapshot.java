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

import uk.co.jackoftradesltd.channel.messages.data.GameEventData;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A point-in-time snapshot of the computed {@link UIEntryValue}s of a set of named UI entries, one
 * per equipment slot and one for the player, shaped to cross the channel as a single
 * {@link GameEventData} payload.
 *
 * <p>It has no C counterpart. C's front end calls {@code compute_ui_entry_values_for_object} and
 * {@code compute_ui_entry_values_for_player} ({@code ui-entry.c}) itself, whenever the character
 * sheet ({@code ui-player.c}) or the equipment comparison ({@code ui-equip-cmp.c}) needs a value.
 * This port's UI thread cannot reach the game state those calls read, so the core has to compute the
 * values and send them.
 *
 * <p>The list for each entry follows the {@code vals} and {@code auxs} arrays of C's
 * {@code display_resistance_panel} and {@code display_player_sust_info} ({@code ui-player.c}), which
 * are {@code player->body.count + 1} long.
 *
 * <p>The player's value is the one computed for the player, unaltered. C's
 * {@code display_player_sust_info} overwrites the player's {@code val} (not {@code auxval}) with
 * {@code 0} before drawing, so that the player column shows only the sustain. The sustain panel here
 * will have to do the same when it draws; the resistance panel does not.
 *
 * <p>Nothing builds or sends this record yet: it is the payload for a message still to be written.
 *
 * <p>Record UIEntryValueSnapshot coded before 260924, commented in full on 261228, given a list of
 * values per entry and its copying constructor on 261228.
 *
 * @param byEntryName the values for each entry, keyed by
 *                    {@link uk.co.jackoftradesltd.frontend.entries.UIEntry#getName()}. Each list
 *                    holds one value per equipment slot, in the body's slot order, then the player's
 *                    value last. An empty slot keeps its place, with
 *                    {@code UI_ENTRY_VALUE_NOT_PRESENT} in both halves. Neither the map nor its
 *                    lists can be changed
 * @author Rowan Crowther
 */
public record UIEntryValueSnapshot(Map<String, List<UIEntryValue>> byEntryName) implements GameEventData {
    /**
     * Copies the map and each list in it, so that nothing the sender does to its own collections
     * afterwards can reach the thread reading the snapshot. Both copies are unmodifiable. The
     * {@link UIEntryValue}s are shared, not copied, since they cannot change.
     *
     * <p>The constructor does not check the length of a list, which it has no body to compare with,
     * nor the names: a {@code null} name is accepted.
     *
     * <p>Function UIEntryValueSnapshot coded on 261228, commented in full on 261228.
     *
     * @param byEntryName the values to copy, in the form the record describes
     * @throws NullPointerException if the map is {@code null}, if the list for any name is
     *                              {@code null}, or if any list contains a {@code null}
     */
    public UIEntryValueSnapshot {
        Map<String, List<UIEntryValue>> newByEntryName = new HashMap<>();
        for (Map.Entry<String, List<UIEntryValue>> entry : byEntryName.entrySet()) {
            String newEntryName = entry.getKey();
            List<UIEntryValue> newEntryValues = List.copyOf(entry.getValue());
            newByEntryName.put(newEntryName, newEntryValues);
        }

        byEntryName = Collections.unmodifiableMap(newByEntryName);
    }
}
