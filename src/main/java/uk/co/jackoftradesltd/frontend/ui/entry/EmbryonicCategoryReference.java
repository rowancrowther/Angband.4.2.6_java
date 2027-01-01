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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.ui.entry;

import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.ui.entry.assembler.helperfunctions.UIEntryPriorityScheme;

/**
 * One category of a {@code ui_entry.txt}/{@code ui_entry_base.txt} record while its entry is being
 * assembled, the Java form of C's {@code struct embryonic_category_reference} ({@code ui-entry.c}:
 * {@code name}, {@code psource_index}, {@code priority}, {@code priority_set}). The finished form,
 * {@link UIEntryCategory} ({@code struct category_reference} in {@code ui-entry.c}), holds a name, a
 * priority and the flag, but no priority scheme. The scheme is carried here because C cannot turn
 * one into a number until it knows the parameter index of the entry being generated.
 *
 * <p>In C ({@code ui-entry.c}) a category of a new record goes through these steps. A record that
 * reopens an existing entry writes straight into that entry's {@code struct category_reference} array
 * and does not use the embryonic struct.
 * <ul>
 *   <li>{@code parse_entry_category} adds it with the record's current scheme and default priority,
 *       and {@code priority_set} false. A category the record already has is not added again.</li>
 *   <li>{@code parse_entry_template} adds each of the template's categories the record does not
 *       already have, with no scheme and with the template's priority and flag.</li>
 *   <li>A {@code priority:} line after it ({@code parse_entry_priority}) stores a literal number or a
 *       scheme, and sets {@code priority_set}.</li>
 *   <li>{@code parameterize_category_list} builds the finished category array. A set priority becomes
 *       the scheme's number, or the literal one if there is no scheme; an unset one becomes 0, still
 *       unset.</li>
 *   <li>{@code finish_parse_ui_entry} then gives every unset category the entry's default
 *       priority.</li>
 * </ul>
 *
 * <p>Two fields differ in type from C's. {@link #category} is a full {@link UIEntryCategory} rather
 * than a name, and {@link #priorityScheme} is the {@link UIEntryPriorityScheme} constant rather than
 * an index into {@code priority_schemes[]}, so a caller can use its
 * {@link UIEntryPriorityScheme#getPriority(int)} with no table lookup.
 *
 * <p>The priority and its flag are therefore held twice, here and in {@link #category}. The
 * constructor and {@link #setCategory(UIEntryCategory)} copy them from the category, and
 * {@link #setPriority(int)} and {@link #setPrioritySet(boolean)} write to both. Changing them through
 * {@link #getCategory()} instead leaves the copies here out of date. The category object is held by
 * reference, not copied, so a write through this class is also seen by anything else holding that
 * object.
 *
 * <p>Class EmbryonicCategoryReference coded before 260920, commented in full on 260920, renamed from
 * EmbryonicCategoryReferencies and Javadoc corrected on 270101, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
public class EmbryonicCategoryReference implements Comparable<EmbryonicCategoryReference> {
    /**
     * Whether {@link #priority} has been configured for this category, by a {@code priority:} line or
     * by coming from a template category that already had one, as opposed to holding a placeholder
     * until the finishing pass supplies the entry's default priority. The Java form of C's
     * {@code embryonic_category_reference.priority_set} ({@code ui-entry.c}).
     *
     * <p>Field prioritySet coded before 260920, commented in full on 270101.
     */
    private boolean prioritySet;
    /**
     * The category this priority is being assembled for. The Java form of C's
     * {@code embryonic_category_reference.name} ({@code ui-entry.c}), except that this holds a
     * {@link UIEntryCategory} object rather than the name alone. In C the name points into the global
     * table of category names, which {@code insert_embryo_category} adds to on first sight.
     *
     * <p>Field category coded before 260920, commented in full on 270101.
     */
    private UIEntryCategory category;
    /**
     * The priority scheme (such as {@code index} or {@code negative_index}) this category's priority
     * is to be drawn from, or {@link UIEntryPriorityScheme#PRIORITY_SCHEME_NONE} for none. It only
     * takes effect when {@link #prioritySet} is {@code true}: C's {@code parse_entry_category} stores
     * the record's current scheme on a category whose {@code priority_set} is false, and
     * {@code parameterize_category_list} then ignores it. The Java form of C's
     * {@code embryonic_category_reference.psource_index} ({@code ui-entry.c}), except that this holds
     * the {@link UIEntryPriorityScheme} constant rather than C's table index.
     *
     * <p>Field priorityScheme coded before 260920, commented in full on 270101, renamed from
     * pSourceIndex on 270101.
     */
    private UIEntryPriorityScheme priorityScheme;
    /**
     * The category's literal priority, meaningful only when {@link #prioritySet} is {@code true} and
     * {@link #priorityScheme} is {@link UIEntryPriorityScheme#PRIORITY_SCHEME_NONE}. The Java form of
     * C's {@code embryonic_category_reference.priority} ({@code ui-entry.c}). Otherwise it is a
     * placeholder: C stores 0 here when a {@code priority:} line names a scheme, and the record's
     * default priority when {@code parse_entry_category} adds the category.
     *
     * <p>Field priority coded before 260920, commented in full on 270101.
     */
     private int priority;
    /**
     * Build an embryonic category reference from its category and priority scheme, taking the literal
     * priority and whether it has been set from the category. The Java form of the field assignments C
     * performs inline in {@code insert_embryo_category} ({@code ui-entry.c}) when a new category is
     * inserted into a record's in-progress category list, where the priority and its flag are passed
     * in separately. The category object is kept, not copied. C's function also keeps the list sorted
     * and records a new name in the global category table; this constructor does neither.
     *
     * <p>Function EmbryonicCategoryReference coded before 260920, commented in full on 270101, priority
     * and flag parameters removed and Javadoc corrected on 270101.
     *
     * @param category       the category this priority is being assembled for, which must not be
     *                       {@code null}
     * @param priorityScheme the priority scheme to draw the priority from, or
     *                       {@link UIEntryPriorityScheme#PRIORITY_SCHEME_NONE} for a literal priority
     */
    public EmbryonicCategoryReference(UIEntryCategory category, UIEntryPriorityScheme priorityScheme) {
        this.category = category;
        this.priorityScheme = priorityScheme;
        this.priority = category.getPriority();
        this.prioritySet = category.isPrioritySet();
    }

    /**
     * Orders two embryonic category references by their category's name, matching the way C keeps
     * both {@code categories} (the global list of category names seen so far, searched by
     * {@code search_categories} in {@code ui-entry.c}) and each entry's own {@code categories} array
     * sorted by name for binary search. Has no direct C counterpart as a named function - C never sorts
     * {@code embryonic_category_reference}s with a comparator, since {@code insert_embryo_category}
     * ({@code ui-entry.c}) keeps the array sorted by inserting at the position a binary
     * search already found - but this is the ordering that invariant depends on. C compares with
     * {@code strcmp}, which {@link String#compareTo(String)} agrees with for ASCII names, so names
     * differing only in case are different. Only the name is compared, and {@code equals} is not
     * overridden, so this ordering is not consistent with {@code equals}.
     *
     * <p>Function compareTo coded before 260920, commented in full on 270101.
     *
     * @param o the embryonic category reference to compare against
     * @return the result of comparing the two categories' names, as {@link String#compareTo(String)}
     */
    @Override
    public int compareTo(@NotNull EmbryonicCategoryReference o) {
        return this.getCategory().getName().compareTo(o.getCategory().getName());
    }

    /**
     * Returns the category this priority is being assembled for, the Java form of reading C's
     * {@code embryonic_category_reference.name} ({@code ui-entry.c}). This is the held object itself;
     * changing its priority or flag directly does not update the copies in this class.
     *
     * <p>Function getCategory coded before 260920, commented in full on 270101.
     *
     * @return this reference's category
     */
    public UIEntryCategory getCategory() {
        return category;
    }

    /**
     * Returns the priority scheme this category's priority is drawn from, the Java form of reading C's
     * {@code embryonic_category_reference.psource_index} ({@code ui-entry.c}). C's
     * {@code parameterize_category_list} treats an index above 0 as a scheme, and consults it only
     * when {@code priority_set} is true.
     *
     * <p>Function getPriorityScheme coded before 260920, commented in full on 270101, renamed from
     * getpSourceIndex on 270101.
     *
     * @return this reference's priority scheme, or {@link UIEntryPriorityScheme#PRIORITY_SCHEME_NONE}
     * if the priority is a literal number rather than scheme-derived
     */
    public UIEntryPriorityScheme getPriorityScheme() {
        return priorityScheme;
    }

    /**
     * Returns this category's literal priority, the Java form of reading C's
     * {@code embryonic_category_reference.priority} ({@code ui-entry.c}). Only meaningful when
     * {@link #isPrioritySet()} is {@code true} and {@link #getPriorityScheme()} is
     * {@link UIEntryPriorityScheme#PRIORITY_SCHEME_NONE}.
     *
     * <p>Function getPriority coded before 260920, commented in full on 270101.
     *
     * @return this reference's literal priority
     */
    public int getPriority() {
        return priority;
    }

    /**
     * Returns whether this category's priority has been configured yet, the Java form of reading C's
     * {@code embryonic_category_reference.priority_set} ({@code ui-entry.c}). When it is false, C's
     * {@code parameterize_category_list} writes priority 0 and leaves the flag false for
     * {@code finish_parse_ui_entry} to fill in.
     *
     * <p>Function isPrioritySet coded before 260920, commented in full on 270101.
     *
     * @return {@code true} if the priority has been explicitly set
     */
    public boolean isPrioritySet() {
        return prioritySet;
    }

    /**
     * Setter - marks whether this category's priority has been explicitly set, both here and in the
     * {@link UIEntryCategory} this reference holds. The Java form of C writing
     * {@code priority_set}, as {@code parse_entry_priority} ({@code ui-entry.c}) does for the
     * category last named in the record.
     *
     * <p>Function setPrioritySet coded before 260920, commented in full on 270101, updated on 270101 to
     * write to the category too.
     *
     * @param prioritySet whether the priority has been explicitly set
     */
    public void setPrioritySet(boolean prioritySet) {
        this.prioritySet = prioritySet;
        this.category.setPrioritySet(prioritySet);
    }

    /**
     * Setter - the category this priority is being assembled for. The priority and whether it has been
     * set are replaced by the new category's, as in the constructor; the priority scheme is left alone.
     * C has no counterpart: {@code ui-entry.c} never changes the name of an
     * {@code embryonic_category_reference} apart from moving whole elements to keep the array sorted.
     *
     * <p>Function setCategory coded before 260920, commented in full on 270101, updated on 270101 to
     * take the priority and flag from the new category.
     *
     * @param category the category this priority is being assembled for, which must not be {@code null}
     */
    public void setCategory(UIEntryCategory category) {
        this.category = category;
        this.prioritySet = category.isPrioritySet();
        this.priority = category.getPriority();
    }

    /**
     * Setter - the priority scheme this category's priority is drawn from. The Java form of C writing
     * {@code psource_index}, as {@code parse_entry_priority} ({@code ui-entry.c}) does for the category
     * last named in a new record. Neither the priority nor the flag is changed, where C's function
     * stores all three together.
     *
     * <p>Function setPriorityScheme coded before 260920, commented in full on 270101, renamed from
     * setpSourceIndex on 270101.
     *
     * @param priorityScheme the priority scheme, or {@link UIEntryPriorityScheme#PRIORITY_SCHEME_NONE}
     *                       for a literal priority
     */
    public void setPriorityScheme(UIEntryPriorityScheme priorityScheme) {
        this.priorityScheme = priorityScheme;
    }

    /**
     * Setter - this category's literal priority, both here and in the {@link UIEntryCategory} this
     * reference holds. Whether the priority counts as set is left alone, so a caller giving an unset
     * category a real priority must also call {@link #setPrioritySet(boolean)}. The Java form of C
     * writing {@code priority}, as {@code parse_entry_priority} ({@code ui-entry.c}) does for the
     * category last named in the record.
     *
     * <p>Function setPriority coded before 260920, commented in full on 270101, updated on 270101 to
     * write to the category too.
     *
     * @param priority the literal priority
     */
    public void setPriority(int priority) {
        this.priority = priority;
        this.category.setPriority(priority);
    }
}
