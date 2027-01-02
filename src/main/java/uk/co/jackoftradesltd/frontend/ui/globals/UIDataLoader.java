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

package uk.co.jackoftradesltd.frontend.ui.globals;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.utils.StringUtils;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.entries.UIEntryRenderer;
import uk.co.jackoftradesltd.frontend.ui.entry.reader.UIEntryReader;
import uk.co.jackoftradesltd.frontend.ui.entrybase.reader.UIEntryBaseReader;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader.UIEntryRendererReader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Startup loader for the UI slice: parses the UI-entry gamedata files
 * ({@code ui_entry_renderer.txt}, {@code ui_entry_base.txt}, {@code ui_entry.txt}) and populates
 * {@link UIRegistry} through its setters.
 *
 * <p>This is the write side of the UI slice, paired with {@code UIRegistry} (the read side).
 * Unlike the rest of the {@code GameConstants}-driven loaders this was split out of, its three
 * public loaders are invoked from the UI thread — by {@code UILoop}'s {@code EVENT_ENTER_INIT}
 * handler, not by {@code GameConstants.init()} — in dependency order: renderers, then bases (which
 * {@code UIEntryBaseAssembler} folds into {@code TEMPLATE_ONLY} placeholder entries and returns,
 * for {@link #loadUIEntryBases()} to register in {@link UIRegistry}), then the real, file-parsed
 * entries, which
 * {@code UIEntryAssembler} merges into that same list before the finishing pass below runs. In C
 * the same order is set by the {@code pl[]} table in {@code init.c}, where "ui renderers" and
 * "ui entries" precede the player-property and object-property parsers that resolve their
 * {@code bindui} targets against the loaded UI entries.
 *
 * <p>The two private methods, {@link #finalPass(List)} and {@link #fillOutShortened(UIEntry)}, are
 * the Java form of C's {@code finish_parse_ui_entry} and {@code fill_out_shortened}
 * ({@code ui-entry.c}). C's {@code finish_parse_ui_entry_renderer} has no method here: its backend
 * defaulting is done by {@code UIEntryRendererAssembler}, and its lookup of each
 * {@code combined-renderer:} name has no counterpart, as that directive is not parsed.
 *
 * <p>C's {@code parse_file} ({@code datafile.c}) opens a customised copy of each file in the user
 * directory first, and reads the gamedata copy only when there is none. The loaders here pass the
 * gamedata path alone, so a copy in the user directory is not read; this is parked until the user
 * directory is set up.
 *
 * <p>Every error is fatal, as in C, where {@code parse_file} returns an error for a missing file or
 * a bad line and {@code run_parser} (both {@code datafile.c}) then quits. Each loader catches
 * {@code Exception}, logs it under the file's name and rethrows it unchanged, so an IO failure, a
 * grammar or lexer error
 * ({@code ParseCancellationException}) and a record the assembler refuses
 * ({@code DataFileParseException}) all stop the load. Nothing is registered from a file that fails.
 * There is no check on the number of records, as in C. A {@code ui_entry_renderer.txt} or
 * {@code ui_entry_base.txt} with no records registers an empty list; a {@code ui_entry.txt} with none
 * registers the base entries alone, as C's one {@code entries[]} still holds them.
 *
 * <p>Class UIDataLoader coded before 260916, commented in full on 261102, failure paragraph
 * rewritten on 261104 for the removal of the soft-error path, and corrected on 270101 for how C
 * quits on a missing file and on 270102 for a file with no records, the user-directory copy and the
 * {@code combined-renderer:} lookup.
 *
 * @author Rowan Crowther
 */
public class UIDataLoader {
    /**
     * Logger for the failures each loader below reports: every exception, whether an IO failure, a
     * grammar error or an assembler error, is logged here at {@code ERROR} immediately before the
     * catch block rethrows it.
     *
     * <p>Field logger coded before 260916, commented in full on 261102, updated on 261104 for the
     * removal of the soft-error path.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Load the UI entries from {@code ui_entry.txt} into {@link UIRegistry}. Must run after the entry
     * bases and renderers it references. Corresponds to the second half of C's
     * {@code run_parse_ui_entry} ({@code ui-entry.c}), which parses {@code ui_entry.txt} once the
     * bases are in, followed by {@code finish_parse_ui_entry}, here {@link #finalPass(List)}.
     * <p>
     * Every error stops the load and nothing is registered. The catch is on {@code Exception}
     * rather than {@code IOException} and <em>rethrows</em>, so an unresolvable base or renderer
     * stops the load here rather than leaving the renderer subsystem half-built.
     *
     * <p>The list handed to {@link #finalPass(List)} is the one {@code UIEntryAssembler} returns: the
     * {@code ui_entry_base.txt} placeholders plus the new entries, sorted by name as C's
     * {@code entries[]} is. {@link UIRegistry#setUIEntries} replaces the placeholder-only list that
     * {@link #loadUIEntryBases()} left there.
     *
     * <p>Function loadUIEntries coded before 260916, commented in full on 261102, updated on 261104
     * for the removal of the soft-error path and on 270102 for the exceptions.
     *
     * @throws IOException if {@code ui_entry.txt} is missing or cannot be read
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the file holds a syntax error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if {@code UIEntryAssembler} refuses a record
     * @throws NullPointerException if {@link #loadUIEntryBases()} has not run
     * @throws IllegalArgumentException if a record has a {@code renderer:} line and
     *                                  {@link #loadUIEntryRenderers()} has not run
     */
    public static void loadUIEntries() throws IOException {
        UIEntryReader reader = new UIEntryReader();
        String filename = AngbandDirs.ANGBAND_DIRS.GAMEDATA.getPath() + "ui_entry.txt";
        ParseResult<UIEntry> result;

        try {
            result = reader.parseWithResults(filename);
            
            UIRegistry.setUIEntries(finalPass(result.items()));
        } catch (Exception e) {
            logger.error("Error while loading file {}", filename, e);
            throw e;
        }
    }

    /**
     * Load the UI entry bases from {@code ui_entry_base.txt} into {@link UIRegistry}. Must run after
     * {@link #loadUIEntryRenderers()}, as each base looks up its {@code renderer:} there, and before
     * {@link #loadUIEntries()}, whose records may name these bases as their {@code template:}. Corresponds
     * to the first half of C's {@code run_parse_ui_entry} ({@code ui-entry.c}), which parses
     * {@code ui_entry_base.txt} and then ORs {@code ENTRY_FLAG_TEMPLATE_ONLY} into every entry so far;
     * in Java that flagging happens in {@code UIEntryBaseAssembler} as each record is parsed, and the
     * assembler returns the flagged entries.
     * <p>
     * Every error stops the load and nothing is registered. The catch is on {@code Exception} and
     * <em>rethrows</em>; a missing base here would resurface as an unresolvable reference while
     * loading the entries, so it is stopped at source.
     *
     * <p>This method is what registers the bases: it stores the list {@code UIEntryBaseAssembler}
     * returns with {@link UIRegistry#setUIEntries}, as {@link #loadUIEntries()} does for the entries,
     * because the assembler itself no longer touches the registry. No finishing pass runs after this
     * file, as in C, where {@code finish_parse_ui_entry} runs once, after {@code ui_entry.txt}.
     *
     * <p>Function loadUIEntryBases coded before 260916, commented in full on 261102, updated on
     * 261104 for the removal of the soft-error path and on 270102 for the load order and the
     * exceptions.
     *
     * @throws IOException if {@code ui_entry_base.txt} is missing or cannot be read
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the file holds a syntax error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if {@code UIEntryBaseAssembler} refuses a record
     * @throws IllegalArgumentException if the file holds a record and {@link #loadUIEntryRenderers()}
     *                                  has not run
     */
    public static void loadUIEntryBases() throws IOException {
        UIEntryBaseReader reader = new UIEntryBaseReader();
        String filename = AngbandDirs.ANGBAND_DIRS.GAMEDATA.getPath() + "ui_entry_base.txt";
        try {
            ParseResult<UIEntry> result = reader.parseWithResults(filename);

            UIRegistry.setUIEntries(result.items());
        } catch (Exception e) {
            logger.error("Error while loading file {}", filename, e);
            throw e;
        }
    }

    /**
     * Load the UI entry renderers from {@code ui_entry_renderer.txt} into {@link UIRegistry}. Must
     * run before both {@link #loadUIEntryBases()} and {@link #loadUIEntries()}, which look up the
     * {@code renderer:} names in their files among these renderers.
     * Corresponds to {@code run_parse_ui_entry_renderer} in {@code ui-entry-renderers.c}, which is
     * just {@code parse_file} on {@code ui_entry_renderer.txt}.
     * <p>
     * Every error stops the load and nothing is registered. The catch is on {@code Exception} and
     * <em>rethrows</em>, for the same reason as the bases above.
     *
     * <p>Function loadUIEntryRenderers coded before 260916, commented in full on 261102, updated on
     * 261104 for the removal of the soft-error path and on 270102 for the load order and the
     * exceptions.
     *
     * @throws IOException if {@code ui_entry_renderer.txt} is missing or cannot be read
     * @throws org.antlr.v4.runtime.misc.ParseCancellationException if the file holds a syntax error
     * @throws uk.co.jackoftradesltd.channel.parser.DataFileParseException if {@code UIEntryRendererAssembler} refuses a record
     */
    public static void loadUIEntryRenderers() throws IOException {
        UIEntryRendererReader reader = new UIEntryRendererReader();
        String filename = AngbandDirs.ANGBAND_DIRS.GAMEDATA.getPath() + "ui_entry_renderer.txt";

        try {
            ParseResult<UIEntryRenderer> result = reader.parseWithResults(filename);

            UIRegistry.setUIEntryRenderers(result.items());
        } catch (Exception e) {
            logger.error("Error while loading file {}", filename, e);
            throw e;
        }
    }

    /**
     * Finishing pass applied once, after both {@code ui_entry_base.txt} and {@code ui_entry.txt} have
     * been parsed and folded into one list: fills any entry's still-empty label from its name, fills
     * out its shortened labels (see {@link #fillOutShortened(UIEntry)}), and resolves any still-unset
     * category priority to the entry's own default priority. The name is cut to
     * {@link UIRegistry#MAX_ENTRY_LABEL} (80) characters when it becomes the label, as C's
     * {@code text_mbstowcs(label, name, MAX_ENTRY_LABEL)} cuts it; a 100-character name gives an
     * 80-character label, and a label the data file set is left as it is. The cut is made by
     * {@link StringUtils#cutToSize}, which counts whole characters as C counts {@code wchar_t}s, so it
     * never splits one above {@code U+FFFF}. The Java form of the per-entry loop in
     * {@code finish_parse_ui_entry} ({@code ui-entry.c}), run over the same combined set
     * C's single {@code n_entry} covers there - both the {@code ui_entry_base.txt} placeholders and
     * the real {@code ui_entry.txt} entries - since {@code entries} here is seeded from
     * {@link UIRegistry#getUIEntries()} by {@code UIEntryAssembler} before this is called.
     *
     * <p>Two things C does there are not reproduced. C's {@code hatch_last_embryo} is the assemblers'
     * job here, and C's {@code -1} results (a label that will not convert to wide characters) have no
     * Java counterpart, as a Java string cannot fail that way. An entry whose label is {@code null}
     * rather than empty would throw a {@link NullPointerException} at the {@code isEmpty()} test,
     * where C's {@code nlabel == 0} covers both, so the label must be non-null by the time it
     * gets here.
     *
     * <p>Function finalPass coded before 260919, commented in full on 261102, updated on 270101 for
     * the cut by whole characters.
     *
     * @param entries the merged entry list to finish, as {@code UIEntryAssembler} returns it, sorted
     *                by name; each entry is mutated in place
     * @return a new list holding the same entry objects, each finished in place
     */
    private static List<UIEntry> finalPass(List<UIEntry> entries) {
        List<UIEntry> results = new ArrayList<>();

        for (UIEntry entry : entries) {
            if (entry.getLabel().isEmpty()) {
                String name = StringUtils.cutToSize(entry.getName(), UIRegistry.MAX_ENTRY_LABEL);
                entry.setLabel(name);
            }

            // Must follow the label fill above: an entry with no label: line takes its shortened labels
            // from its name, as in C's finish_parse_ui_entry (ui-entry.c).
            fillOutShortened(entry);

            for (UIEntryCategory category : entry.getCategories()) {
                if (!category.isPrioritySet()) {
                    category.setPriority(entry.getDefaultPriority());
                    category.setPrioritySet(true);
                }
            }

            results.add(entry);
        }

        return results;
    }

    /**
     * Fills in an entry's shortened labels at any index left unset, working from the nearest longer
     * shortened label already set (or the full label, if none is) - the Java form of
     * {@code fill_out_shortened} ({@code ui-entry.c}). An index counts as "set" when its
     * label string is non-null and non-empty, corresponding to C's {@code nshortened[i] != 0}.
     *
     * <p>The label at index {@code i} is truncated to at most {@code i + 1} characters, C's
     * {@code (n < i + 1) ? n : i + 1}. {@link StringUtils#cutToSize} makes the cut and counts whole
     * characters, as C's {@code n} counts {@code wchar_t}s. Indices are visited in ascending order, so a label filled at
     * a lower index is never the source for a higher one; only labels set by the data file, or the
     * full label, are.
     *
     * <p>An index is filled even when its source is shorter than {@code i + 1} (a two-character label
     * gives {@code "ab"} at every index from 1 up, never padded), and an empty source leaves
     * {@code ""} there, which C leaves as {@code nshortened == 0}. C's wide-character buffer sizing
     * has no counterpart.
     *
     * <p>Function fillOutShortened coded before 260919, commented in full on 261102, updated on 270101
     * for the cut by whole characters.
     *
     * @param entry the entry whose shortened labels are filled in place
     */
    private static void fillOutShortened(UIEntry entry) {
        for (int index = 0; index < UIRegistry.MAX_SHORTENED; index++) {
            String source;

            String current = entry.getShortenedLabel(index);
            if (current != null && !current.isEmpty())
                continue;

            int j = index + 1;
            while (true) {
                if (j >= UIRegistry.MAX_SHORTENED) {
                    source = entry.getLabel();
                    break;
                }
                if (entry.getShortenedLabel(j) != null && !entry.getShortenedLabel(j).isEmpty()) {
                    source = entry.getShortenedLabel(j);
                    break;
                }
                j++;
            }
            String newLabel = StringUtils.cutToSize(source, index + 1);
            entry.setShortenedLabel(index, newLabel);
        }
    }
}
