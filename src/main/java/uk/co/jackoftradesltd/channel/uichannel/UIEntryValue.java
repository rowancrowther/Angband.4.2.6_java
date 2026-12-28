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

/**
 * A UI entry's computed display value, the Java form of the {@code (val, auxval)} out-parameter pair
 * C's {@code compute_ui_entry_values_for_object} and {@code compute_ui_entry_values_for_player}
 * ({@code [C] ui-entry.c}) each write into, returned as one value instead of through two pointers.
 *
 * <p>The record only carries the pair; {@code UIEntryValueRegistry} decides what goes in it. Both
 * components can hold one of the three sentinels of C's {@code ui-entry-combiner.h}, declared here
 * on {@code Combiner}, so they have to be tested for before either is read as a number:
 * <ul>
 *     <li>{@code UI_ENTRY_UNKNOWN_VALUE} ({@code INT_MAX}): the player does not know the real
 *     value</li>
 *     <li>{@code UI_ENTRY_VALUE_NOT_PRESENT} ({@code INT_MAX - 1}): there is no value to show</li>
 *     <li>{@code UI_ENTRY_RESIST0_RES_VUL} ({@code INT_MAX - 2}): from the {@code RESIST_0}
 *     combiner, a resistance and a vulnerability to the same element, with no immunity</li>
 * </ul>
 *
 * <p>The two computations differ when nothing contributes, following C. For an object with bound
 * object properties, a half with nothing to combine is {@code 0}; both halves are
 * {@code NOT_PRESENT} only for a missing object or an entry with no bound object properties. For a
 * player, both halves are {@code NOT_PRESENT} for a missing player or when no property contributed,
 * and otherwise are the combiner's totals as they stand.
 *
 * <p>Record UIEntryValue coded before 260924, commented in full on 261228.
 *
 * @param val    the combined value across the entry's non-auxiliary bound properties, or a sentinel
 * @param auxVal the combined value across the entry's auxiliary bound properties, or a sentinel.
 *               For an entry flagged {@code ENTRY_FLAG_TIMED_AS_AUX} (C's
 *               {@code ENTRY_FLAG_TIMED_AUX}) those properties are skipped, and a value computed
 *               for a player carries the player's current timed effects here instead
 * @author Rowan Crowther
 */
public record UIEntryValue(int val,
                           int auxVal) {
}
