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

package uk.co.jackoftradesltd.frontend.ui.entrybase.assembler;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.StatElemType;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.channel.utils.FlagView;
import uk.co.jackoftradesltd.channel.utils.combiners.CombinerName;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;
import uk.co.jackoftradesltd.frontend.ui.entry.EmbryonicCategoryReference;
import uk.co.jackoftradesltd.frontend.ui.entry.assembler.helperfunctions.UIEntryPriorityScheme;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * Second stage of the {@code ui_entry_base.txt} pipeline: turns the raw string
 * {@link UIEntryBaseParseRecord}s emitted by the grammar into fully resolved
 * {@link UIEntry} template objects. This is where the domain look-ups that
 * the grammar deliberately avoids finally happen &mdash; the {@code renderer:}
 * name is resolved against the loaded {@code ui_entry_renderer.txt} renderers,
 * the {@code combine:} name against the {@link CombinerName} enum and the
 * {@code flags:} name against {@link ChannelEntryFlag}.
 * <p>
 * Assembly is fail-fast: the first record that cannot be resolved ends the
 * load, and nothing is skipped. An unknown renderer, combiner or flag name
 * throws a {@link DataFileParseException} naming the file and the line of the
 * record's {@code name:}. C names the line of the directive at fault instead; that
 * is parked, in {@code docs/Parked.md}.
 * <p>
 * Together with the grammar this stands for the {@code ui_entry_base.txt} half of the parser in C's
 * {@code ui-entry.c}: functions {@code parse_entry_name}, {@code parse_entry_renderer},
 * {@code parse_entry_combine}, {@code parse_entry_category}, {@code parse_entry_flags},
 * {@code parse_entry_desc}, {@code hatch_embryo} and {@code hatch_last_embryo}, and the
 * template-only loop of {@code run_parse_ui_entry}. The other {@code parse_entry_*} handlers read
 * directives that {@code UIEntryBaseGrammar} does not accept.
 *
 * <p>Class UIEntryBaseAssembler coded before 260920, commented in full on 270101, updated on 261105
 * for the removal of the soft-error path and on 270101 for the unknown renderer and the removal of the
 * parameter expansion.
 *
 * @author Rowan Crowther
 */
public class UIEntryBaseAssembler implements Assembler<UIEntryBaseParseRecord, List<UIEntry>> {
    /**
     * Logger for the fatal states this class throws on: an unknown renderer, combiner or flag name in
     * {@link #assemble}. Each is logged at {@code fatal} just before its
     * {@link DataFileParseException}. C logs the same errors and quits in {@code print_error}
     * ({@code datafile.c}), once {@code run_parser} sees the parse fail.
     *
     * <p>Field logger coded before 260920, commented in full on 270101, updated on 261105 for the
     * removal of the soft-error path and on 270101 for the unknown renderer and the removal of the
     * throws in {@code parseEachEntry}.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Resolves each {@link UIEntryBaseParseRecord} into a {@link UIEntry} and folds it into the
     * result list through {@code parseEachEntry}. The renderer name is looked up with
     * {@link UIRegistry#getUIEntryRenderer}, the combine name with
     * {@link CombinerName#lookupStrictNoSentinel}, and each {@code |}-separated flag with
     * {@link ChannelEntryFlag#lookupStrictNoSentinel}. The flag name is compared exactly, as C's
     * {@code parse_entry_flags} ({@code ui-entry.c}) does, so {@code TIMED_AS_AUX} is the only one
     * accepted: {@code timed_as_aux} and {@code TEMPLATE_ONLY} are both refused. C splits a
     * {@code flags:} line on spaces and bars; {@code UIEntryBaseGrammar} hands over a single flag
     * name, a difference parked in {@code docs/Parked.md}. The combine name is matched exactly and
     * against the same nine names as C's {@code ui_entry_combiner_lookup}
     * ({@code ui-entry-combiner.c}), and the renderer name exactly, as
     * {@code ui_entry_renderer_lookup} ({@code ui-entry-renderers.c}) matches it.
     *
     * <p>The three names are checked in the order renderer, combine, flags, which is the order the
     * grammar fixes for the lines, so a record with several bad names reports the one C would reach
     * first. The description is not stored, as {@code parse_entry_desc} does not store it. Every
     * category starts at priority 0 with no priority set.
     *
     * <p>The first record that fails ends the load; none is skipped and no partial list is
     * returned.
     *
     * <p>Function assemble coded before 260920, commented in full on 270101, updated on 261105 for
     * the removal of the soft-error path, on 261229 for the strict combiner lookup and on 270101 for
     * the unknown renderer and the exact-case flag lookup.
     *
     * @param records  the raw template records produced by the grammar
     * @param filename the file the records were read from, named in every error message
     * @return the assembled {@link UIEntry} templates, one per distinct name, in order of first
     * appearance
     * @throws IllegalArgumentException if the renderers have not been loaded
     * @throws DataFileParseException   if a renderer, combine or flag name is unknown
     */
    @Override
    public List<UIEntry> assemble(@NotNull List<UIEntryBaseParseRecord> records,
                                  @NotNull String filename) {
        List<UIEntry> entries = new ArrayList<>();

        for (UIEntryBaseParseRecord record : records) {
            int line = record.lineNumber();

            String name = record.name();
            String rendererName = record.renderer();
            UIEntryRenderer renderer = UIRegistry.getUIEntryRenderer(rendererName);

            if (renderer == null) {
                String message = "UI entry base starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal renderer name value: " + record.renderer();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }

            CombinerName combinerName = CombinerName.lookupStrictNoSentinel(record.combine());
            if (combinerName == null) {
                String message = "UI entry base starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal combiner name value: " + record.combine();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            List<String> categories = record.categories();
            String flags = record.flags();
            String desc = record.desc();

            List<UIEntryCategory> cats = new ArrayList<>();

            for (String category : categories) {
                cats.add(new UIEntryCategory(category, 0, false));
            }

            Flag<ChannelEntryFlag> flag = new Flag<>(ChannelEntryFlag.class);
            String[] flagStrings = flags.split("\\|");
            for (String flagString : flagStrings) {
                flagString = flagString.trim();
                if (!flag.grab(flagString, ChannelEntryFlag::lookupStrictNoSentinel)) {
                    String message = "UI entry base starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal flag value: " + flagString;
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
            }

            UIEntry entry = new UIEntry(name, null,
                    null, null, renderer, combinerName, cats,
                    0, "", flag, desc, "", "", "");

            parseEachEntry(entries, entry);
        }

        return entries;
    }

    /**
     * Folds one {@code ui_entry_base.txt} record's raw {@link UIEntry} into the shared entry list,
     * either merging it into an already-inserted entry of the same name (the override path) or
     * turning it into a fresh, {@code TEMPLATE_ONLY}-flagged entry (the create path). The flag is set
     * on both paths, which is the Java form of the loop in C's {@code run_parse_ui_entry}
     * ({@code ui-entry.c}) that ORs {@code ENTRY_FLAG_TEMPLATE_ONLY} into every entry once the base
     * file is read - done here per entry rather than in one pass afterwards.
     * <p>
     * The override path (an {@code entries} lookup by name finds an existing entry) does what C's
     * {@code parse_entry_*} handlers do to an entry whose name has come up before. The renderer and
     * combiner are replaced. The record's flags are added to those already there, and none is
     * cleared. Only categories not already present are added, at the existing entry's own default
     * priority and with {@code priority_set} left {@code false}, as {@code parse_entry_category} adds
     * them. C's {@code hatch_embryo} does nothing to such an entry, as it is already in the list.
     * <p>
     * The create path is the Java form of {@code hatch_embryo} for a record with no parameter. It
     * builds one {@link EmbryonicCategoryReference} per distinct category, standing for C's
     * {@code embryo->categories}, and makes one entry from the record, with every category's priority
     * 0 and unset.
     * <p>
     * Two things {@code hatch_embryo} does have no counterpart here. It can make one entry per
     * element or per stat, but only for a record with a {@code parameter:} line, which
     * {@code UIEntryBaseGrammar} does not accept. It also refuses a record with no combiner, which
     * {@link #assemble} has already done.
     * <p>
     * A name repeated on the very next record takes the override path too. C's
     * {@code parse_entry_name} instead goes on editing the embryo it still holds, with the same
     * result for the directives the grammar accepts.
     * <p>
     * C keeps an entry's categories sorted by name and finds them by binary search. Here they stay
     * in the order first seen and are found by a linear search, so a category is found or not found
     * just the same.
     *
     * <p>Function parseEachEntry coded before 260920, commented in full on 270101, updated on 261105
     * for the removal of the soft-error path and on 270101 for the removal of the parameter expansion
     * and both throws.
     *
     * @param entries  the shared entry list being built up across all of {@code ui_entry_base.txt};
     *                 mutated in place
     * @param entry    the raw {@link UIEntry} {@link #assemble} built from one parse record, not yet
     *                 folded into {@code entries}
     */
    private void parseEachEntry(List<UIEntry> entries, UIEntry entry) {
        Flag<ChannelEntryFlag> fullFlags = new Flag<>(ChannelEntryFlag.class);
        fullFlags.copyFrom(entry.getEntryFlag());
        fullFlags.on(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY);
        entry.setEntryFlags(fullFlags);
        UIEntry existing = entries.stream().filter(e -> e.getName().equals(entry.getName()))
                .findFirst().orElse(null);
        if (existing != null) {
            // C's parse_entry_flags ORs each flags: line into the entry, so a repeated name adds
            // flags and never clears them.
            Flag<ChannelEntryFlag> existingFlags = new Flag<>(ChannelEntryFlag.class);
            existingFlags.copyFrom(existing.getEntryFlag());
            for (ChannelEntryFlag flg : existingFlags)
                fullFlags.on(flg);
            // Override path
            existing.setRenderer(entry.getRenderer());
            existing.setCombinerType(entry.getCombineType());
            existing.setEntryFlags(fullFlags);

            for (UIEntryCategory category : entry.getCategories()) {
                if (existing.getCategories().stream()
                        .noneMatch(c -> c.getName().equals(category.getName()))) {
                    UIEntryCategory newCategory = new UIEntryCategory(category.getName(), existing.getDefaultPriority(),
                            false);

                    existing.getCategories().add(newCategory);

                }
            }
        } else {
            // Create path
            UIEntry nullEntry = new UIEntry(entry.getName(), null, ElementEnum.ELEM_NONE, StatElemType.NONE,
                    null, null, new ArrayList<>(), 0, "",
                    new Flag<>(ChannelEntryFlag.class), "", "", "", "");

            List<EmbryonicCategoryReference> embCats = new ArrayList<>();
            ElementEnum paramTable = ElementEnum.ELEM_NONE;
            int statIndex = -1;
            StatElemType statType = StatElemType.NONE;
            UIEntryPriorityScheme pSource = UIEntryPriorityScheme.PRIORITY_SCHEME_NONE;

            nullEntry.setStatOrElement(statType);
            nullEntry.setElementParameter(paramTable);
            nullEntry.setStatParameter(statIndex);

            nullEntry.setRenderer(entry.getRenderer());
            nullEntry.setCombinerType(entry.getCombineType());
            nullEntry.setLabel(entry.getLabel());
            nullEntry.setLabel2(entry.getLabel2());
            nullEntry.setLabel5(entry.getLabel5());
            FlagView<ChannelEntryFlag> flags = entry.getEntryFlag();
            Flag<ChannelEntryFlag> newFlags = new Flag<>(ChannelEntryFlag.class);
            newFlags.copyFrom(flags);
            nullEntry.setEntryFlags(newFlags);

            for (UIEntryCategory category : entry.getCategories()) {
                if (embCats.stream().noneMatch(e -> e.getCategory().getName().equals(category.getName()))) {
                    EmbryonicCategoryReference embCat = new EmbryonicCategoryReference(category, pSource);
                    embCats.add(embCat);
                }
            }

            // Hatch
            UIEntry out = nullEntry.copy();
            String name = entry.getName();
            out.setName(name);
            String label = entry.getLabel();
            out.setLabel(label);
            for (int index = 0; index < 10; index++) {
                String shortStr = entry.getShortenedLabel(index);
                if (shortStr == null) shortStr = "";
                out.setShortenedLabel(index, shortStr);
            }
            out.setDefaultPriority(entry.getDefaultPriority());

            for (EmbryonicCategoryReference embCat : embCats) {
                String catName = embCat.getCategory().getName();
                int catPriority = embCat.isPrioritySet()
                        ? (embCat.getPriorityScheme() != UIEntryPriorityScheme.PRIORITY_SCHEME_NONE)
                        ? embCat.getPriorityScheme().getPriority(0)
                        : embCat.getPriority()
                        : 0;
                boolean isSet = embCat.isPrioritySet();
                UIEntryCategory cat = new UIEntryCategory(catName, catPriority, isSet);
                out.getCategories().add(cat);
            }
            out.setParamIndex(-1);

            entries.add(out);

        }
    }
}
