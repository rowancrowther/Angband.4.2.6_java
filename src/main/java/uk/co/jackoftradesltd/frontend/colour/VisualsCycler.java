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

package uk.co.jackoftradesltd.frontend.colour;

import java.util.List;
import java.util.Map;

/**
 * The named-cycle table: colour cycles keyed by (group, name). Port of the C {@code visuals_cycler}
 * plus its {@code visuals_cycle_group} buckets ({@code ui-visuals.c}).
 * <p>
 * <strong>Read at load, not at draw.</strong> While {@code monster.txt} loads, a
 * {@code color-cycle:<group>:<name>} line is looked up here once and the race keeps the cycle it
 * finds. When C draws, {@code do_animation} ({@code ui-display.c}) tries the race's stored cycle
 * first and the {@link FlickerTable} second; it does not come back to this table.
 * <p>
 * The two-level map mirrors the data file's two-part key: {@code cycle:fancy:rainbow} lands under
 * group {@code fancy}, name {@code rainbow}. Same {@link ColourCycle} primitive as the flicker
 * table - only the lookup differs (by name here, by base attribute there). A missing group or name
 * gives {@code null}, as C's {@code visuals_cycler_cycle_by_name} gives {@code NULL}.
 * <p>
 * This class sets no limit on the number of groups or cycles. C's limits of 8 groups and 64 names per
 * group are applied earlier, by {@code VisualsCycleAssembler}, which drops anything past them before
 * it builds the map.
 *
 * <p>C also has {@code visuals_cycler_get_attr_for_frame}, which looks a cycle up by name at draw
 * time. Nothing in C calls it, and it is not ported.
 *
 * <p>Class VisualsCycler coded before 261223, commented in full on 261230, updated on
 * 261230 for when the table is read and what a miss returns.
 *
 * @author Rowan Crowther
 */
public final class VisualsCycler {
    /**
     * Cycles nested group-then-name. The outer key is the {@code cycle:} group; the inner map holds
     * that group's cycles by their block name. Java form of the {@code groups} array of C's
     * {@code struct visuals_cycler} and the {@code cycles} array of each
     * {@code struct visuals_cycle_group}. C finds an entry by comparing names along each array;
     * here the names are the map keys.
     *
     * <p>Field byGroupThenName coded before 261230, commented in full on 261230.
     */
    private final Map<String, Map<String, ColourCycle>> byGroupThenName;

    /**
     * Wrap an already-built group-then-name map. Ownership of the map passes to the cycler, which
     * does not copy it. Stands in for {@code visuals_cycler_new} and
     * {@code visuals_cycle_group_new} ({@code ui-visuals.c}) and the filling of what they allocate.
     * <p>
     * C's {@code visuals_cycler_new} returns {@code NULL} for a count of no groups. This constructor
     * accepts an empty map; {@code VisualsCycleAssembler} refuses that case before it gets here.
     *
     * <p>Function VisualsCycler(Map) coded before 261230, commented in full on 261230.
     *
     * @param byGroupThenName the nested cycles, as assembled from the {@code cycle:} blocks
     */
    public VisualsCycler(Map<String, Map<String, ColourCycle>> byGroupThenName) {
        this.byGroupThenName = byGroupThenName;
    }

    /**
     * List the groups present in this cycler (the outer keys, e.g. {@code fancy}, {@code flicker}).
     *
     * <p>C has no such function. The list is a snapshot that cannot be changed.
     *
     * <p>Function getGroups() coded before 261230, commented in full on 261230, renamed from
     * getKeys on 261230.
     *
     * @return the group names, in no guaranteed order
     */
    public List<String> getGroups() {
        return byGroupThenName.keySet().stream().toList();
    }

    /**
     * Fetch one group's cycles by their block name. C has no such function: it searches for the
     * group inside {@code visuals_cycler_cycle_by_name}, which {@link #getByGroupAndName} ports.
     * The map returned is the cycler's own, not a copy, so a change to it changes the cycler.
     *
     * <p>Function getByGroup(String) coded before 261230, commented in full on 261230.
     *
     * @param group the group name to look up
     * @return the group's name-to-cycle map, or {@code null} if no such group exists
     */
    public Map<String, ColourCycle> getByGroup(String group) {
        return byGroupThenName.get(group);
    }

    /**
     * Find one cycle by its group and its name, both matched exactly, case included. Java port of
     * {@code visuals_cycler_cycle_by_name} ({@code ui-visuals.c}). C also returns {@code NULL} at once
     * for a {@code NULL} or empty group or name; here {@code MonsterAssembler} skips the lookup when
     * either is empty.
     *
     * <p>Function getByGroupAndName(String, String) coded on 261230, commented in full on 261230.
     *
     * @param group the group name to look up
     * @param name  the cycle's name within that group
     * @return the cycle, or {@code null} if the group does not exist or holds no cycle of that name
     */
    public ColourCycle getByGroupAndName(String group, String name) {
        if (byGroupThenName.containsKey(group))
            return byGroupThenName.get(group).get(name);

        return null;
    }
}
