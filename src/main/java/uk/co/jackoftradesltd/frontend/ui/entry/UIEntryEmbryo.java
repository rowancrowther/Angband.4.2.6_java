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

import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.ui.entry.assembler.UIEntryAssembler;

import java.util.List;

/**
 * A new {@code ui_entry.txt} entry still being assembled: the entry itself and the categories
 * gathered for it so far. The Java form of the {@code entry} and {@code categories} fields of C's
 * {@code struct embryonic_ui_entry} ({@code ui-entry.c}).
 *
 * <p>C reads a record one line at a time, so it carries one of these structs between lines in
 * {@code parser_priv} and refills it for each record in the file. {@code hatch_embryo} then turns a
 * new record into finished entries, one for each element or stat if the record has a
 * {@code parameter:} line and a single one if not.
 *
 * <p>{@link UIEntryAssembler} is given the whole record at once. Its {@code parseEachEntry} method
 * builds one embryo for each new entry, so a {@code parameter:} record builds several, and a record
 * that edits an existing entry builds none. Records from {@code ui_entry_base.txt} do not use this
 * class.
 *
 * <p>C's other four fields, {@code param_index}, {@code psource_index}, {@code last_category_index}
 * and {@code exists}, have no counterpart here. They remember what earlier lines of the record said,
 * which the assembler reads from the parsed record or looks up in its list of entries instead.
 *
 * <p>Class UIEntryEmbryo coded before 260920, commented in full on 270101.
 *
 * @author Rowan Crowther
 */
public class UIEntryEmbryo {
    /**
     * The entry being assembled. The Java form of C's {@code embryonic_ui_entry.entry}
     * ({@code ui-entry.c}).
     *
     * <p>Field uiEntry coded before 260920, commented in full on 270101.
     */
    private final UIEntry uiEntry;
    /**
     * The categories accumulated for this entry so far, in the order they were added. The Java form of
     * C's {@code embryonic_ui_entry.categories} ({@code ui-entry.c}), which
     * {@code insert_embryo_category} keeps sorted by name instead. {@link UIEntryAssembler} does that
     * sort on the entry's own category list, not on this one.
     *
     * <p>Field categories coded before 260920, commented in full on 270101.
     */
    private final List<EmbryonicCategoryReference> categories;

    /**
     * Build an embryo around an entry and its category list. Both objects are kept, not copied. The
     * Java form of {@code parse_entry_name} ({@code ui-entry.c}) setting {@code entry} and
     * {@code categories} when it opens a new record.
     *
     * <p>Function UIEntryEmbryo coded before 260920, commented in full on 270101.
     *
     * @param uiEntry    the entry being assembled
     * @param categories the list to gather this entry's categories in
     */
    public UIEntryEmbryo(UIEntry uiEntry, List<EmbryonicCategoryReference> categories) {
        this.uiEntry = uiEntry;
        this.categories = categories;
    }

    /**
     * Returns the entry being assembled, the Java form of reading C's
     * {@code embryonic_ui_entry.entry} ({@code ui-entry.c}). This is the held object itself, so a
     * change made through it is made to the entry, as the {@code parse_entry_*} callbacks change it
     * through C's pointer.
     *
     * <p>Function getUiEntry coded before 260920, commented in full on 270101.
     *
     * @return this embryo's entry
     */
    public UIEntry getUiEntry() {
        return uiEntry;
    }

    /**
     * Returns the categories accumulated for this entry so far, the Java form of reading C's
     * {@code embryonic_ui_entry.categories} ({@code ui-entry.c}). This is the held list itself, and a
     * caller adds a category by adding to it. It is separate from the entry's own category list: C
     * counts the embryonic array in {@code entry->n_category} and builds the entry's array only in
     * {@code parameterize_category_list}, while {@link UIEntryAssembler} adds each category to both
     * lists as it goes.
     *
     * <p>Function getCategories coded before 260920, commented in full on 270101.
     *
     * @return this embryo's accumulated categories
     */
    public List<EmbryonicCategoryReference> getCategories() {
        return categories;
    }
}
