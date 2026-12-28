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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.utils.Combiner;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link UIEntryValueSnapshot}. The shape comes from C's {@code display_resistance_panel}
 * ({@code ui-player.c}), whose {@code vals} and {@code auxs} arrays hold one element per equipment
 * slot, in slot order, and then one for the player. The copying has no C counterpart: C computes and
 * draws in one thread.
 *
 * <p>Class UIEntryValueSnapshotTest coded on 261228, commented in full on 261228.
 *
 * @author Rowan Crowther
 */
class UIEntryValueSnapshotTest {

    /**
     * An entry name in the form the data files give it.
     *
     * <p>Field ACID coded on 261228, commented in full on 261228.
     */
    private static final String ACID = "resist_ui_compact_0<ACID>";

    /**
     * The number of {@code slot:} lines the Humanoid body has in {@code body.txt}.
     *
     * <p>Field HUMANOID_SLOTS coded on 261228, commented in full on 261228.
     */
    private static final int HUMANOID_SLOTS = 12;

    /**
     * What C's {@code compute_ui_entry_values_for_object} writes for a slot with nothing in it.
     *
     * <p>Field EMPTY_SLOT coded on 261228, commented in full on 261228.
     */
    private static final UIEntryValue EMPTY_SLOT = new UIEntryValue(
            Combiner.UI_ENTRY_VALUE_NOT_PRESENT, Combiner.UI_ENTRY_VALUE_NOT_PRESENT);

    /**
     * Slot values stay at their slot's index, empty slots included, and the player's is last. Every
     * filled slot has a different value, so a reordering cannot pass.
     *
     * <p>Function keepsSlotOrderWithThePlayerLast coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("an entry's values keep slot order, empty slots included, with the player last")
    void keepsSlotOrderWithThePlayerLast() {
        UIEntryValue player = new UIEntryValue(-1, 3);
        List<UIEntryValue> row = new ArrayList<>();
        for (int slot = 0; slot < HUMANOID_SLOTS; slot++) {
            row.add(slot == 4 ? EMPTY_SLOT : new UIEntryValue(slot, 100 + slot));
        }
        row.add(player);

        List<UIEntryValue> held = new UIEntryValueSnapshot(Map.of(ACID, row)).byEntryName().get(ACID);

        assertEquals(HUMANOID_SLOTS + 1, held.size());
        assertEquals(new UIEntryValue(0, 100), held.get(0));
        assertEquals(EMPTY_SLOT, held.get(4));
        assertEquals(new UIEntryValue(11, 111), held.get(11));
        assertEquals(player, held.get(HUMANOID_SLOTS));
    }

    /**
     * A body with no slots still has the player's column: C's {@code vals} and {@code auxs} are
     * {@code body.count + 1} long, so one element.
     *
     * <p>Function acceptsAListOfOnlyThePlayersValue coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("with no equipment slots an entry's list is the player's value alone")
    void acceptsAListOfOnlyThePlayersValue() {
        List<UIEntryValue> row = List.of(new UIEntryValue(-1, 3));

        assertEquals(row, new UIEntryValueSnapshot(Map.of(ACID, row)).byEntryName().get(ACID));
    }

    /**
     * Each entry keeps its own values.
     *
     * <p>Function keepsEachEntryUnderItsOwnName coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("each entry's values are found under its own name")
    void keepsEachEntryUnderItsOwnName() {
        UIEntryValueSnapshot snapshot = new UIEntryValueSnapshot(Map.of(
                "first", List.of(new UIEntryValue(1, 0)),
                "second", List.of(new UIEntryValue(2, 0))));

        assertEquals(2, snapshot.byEntryName().size());
        assertEquals(List.of(new UIEntryValue(1, 0)), snapshot.byEntryName().get("first"));
        assertEquals(List.of(new UIEntryValue(2, 0)), snapshot.byEntryName().get("second"));
    }

    /**
     * An empty map is a valid snapshot, not an error.
     *
     * <p>Function acceptsAnEmptyMap coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("an empty map makes an empty snapshot")
    void acceptsAnEmptyMap() {
        assertTrue(new UIEntryValueSnapshot(new HashMap<>()).byEntryName().isEmpty());
    }

    /**
     * The sender can reuse its map and lists after sending, and building the snapshot does not alter
     * them.
     *
     * <p>Function isUnaffectedByTheSendersLaterChanges coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("changing the sender's list or map afterwards leaves the snapshot alone")
    void isUnaffectedByTheSendersLaterChanges() {
        List<UIEntryValue> row = new ArrayList<>(List.of(new UIEntryValue(1, 0), new UIEntryValue(2, 0)));
        Map<String, List<UIEntryValue>> values = new HashMap<>();
        values.put(ACID, row);

        UIEntryValueSnapshot snapshot = new UIEntryValueSnapshot(values);
        assertEquals(Map.of(ACID, List.of(new UIEntryValue(1, 0), new UIEntryValue(2, 0))), values,
                "building the snapshot must not alter the sender's values");

        row.set(0, new UIEntryValue(9, 9));
        values.clear();

        assertEquals(Map.of(ACID, List.of(new UIEntryValue(1, 0), new UIEntryValue(2, 0))),
                snapshot.byEntryName());
    }

    /**
     * The receiver can change neither the map nor a list inside it.
     *
     * <p>Function cannotBeChangedByTheReceiver coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("the snapshot's map and its lists refuse changes")
    void cannotBeChangedByTheReceiver() {
        Map<String, List<UIEntryValue>> values = new HashMap<>();
        values.put(ACID, new ArrayList<>(List.of(new UIEntryValue(1, 0))));
        Map<String, List<UIEntryValue>> held = new UIEntryValueSnapshot(values).byEntryName();
        List<UIEntryValue> heldRow = held.get(ACID);

        assertThrows(UnsupportedOperationException.class, held::clear);
        assertThrows(UnsupportedOperationException.class, () -> heldRow.set(0, EMPTY_SLOT));
    }

    /**
     * A missing value is refused at the sender: an empty slot is {@link #EMPTY_SLOT}, never
     * {@code null}. The null link is the list for a name in the first case and an element of that
     * list in the second.
     *
     * <p>Function refusesNullListsAndNullValues coded on 261228, commented in full on 261228.
     */
    @Test
    @DisplayName("a null list, or a null inside a list, is refused")
    void refusesNullListsAndNullValues() {
        Map<String, List<UIEntryValue>> nullList = new HashMap<>();
        nullList.put(ACID, null);
        List<UIEntryValue> rowWithNull = new ArrayList<>();
        rowWithNull.add(null);
        Map<String, List<UIEntryValue>> nullValue = new HashMap<>();
        nullValue.put(ACID, rowWithNull);

        assertThrows(NullPointerException.class, () -> new UIEntryValueSnapshot(nullList));
        assertThrows(NullPointerException.class, () -> new UIEntryValueSnapshot(nullValue));
    }
}
