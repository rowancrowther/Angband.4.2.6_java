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

package uk.co.jackoftradesltd.backend.parser.realm;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.magic.MagicRealm;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link RealmParseRecord}s from {@code realm.txt} into typed {@link MagicRealm}
 * domain objects — the port's equivalent of C's {@code parse_realm_*} handlers in {@code init.c}.
 *
 * <p>One textual field names an enum constant and is resolved here: the {@code stat:} value, via a
 * {@code STAT_} prefix, into {@link Stats}. The verb, spell-noun and book-noun are carried through as
 * free text, as C stores them; the book-noun is deliberately not resolved to a tval, because C
 * accepts any text there. There are no cross-file references, so — unlike most assemblers — this one
 * needs nothing loaded into {@code GameConstants} first.
 *
 * <p><b>Every fault that reaches this class stops the load.</b> Three can: a
 * {@code stat:} line with no name in it, a name that matches no stat, and a realm with no
 * {@code spell-noun:} line (see "Free text" below). Each logs at {@code fatal} and throws
 * {@link DataFileParseException}. C ends the whole {@code realm.txt} load for the two stat faults:
 * {@code PARSE_ERROR_MISSING_FIELD} from {@code parser_parse} when the {@code sym} field has no token,
 * and {@code PARSE_ERROR_INVALID_SPELL_STAT} from {@code parse_realm_stat} when
 * {@code stat_name_to_idx} answers {@code -1}. No realm is ever dropped. One fault does not reach
 * it: C checks each {@code stat:} line as it is read, but the grammar keeps only a realm's last one,
 * so {@code stat:ZZZ} followed by {@code stat:INT} loads as {@code INT} where C refuses the first
 * line (parked, see {@code docs/Parked.md}).
 *
 * <p><b>The stat.</b> {@code stat} is a {@code sym} in C, which {@code parser_parse} reads with
 * {@code strtok(sp, ":")}: leading colons are skipped and the value stops at the next colon. The
 * assembler does the same to the raw text, so {@code stat:INT:extra}, {@code stat:INT:} and
 * {@code stat::INT} all read {@code INT}, and only the text before the first colon is looked up.
 * Blanks are kept, as {@code strtok} keeps them, so {@code stat: INT} and {@code stat:INT :x} name no
 * stat. The text then goes through {@link Stats#statNameToIdx(String)}, the port of C's
 * {@code stat_name_to_idx}, so it is matched ignoring case, {@code NONE} is refused (C's
 * {@code stat_name_list} has no such name), and {@code MAX} is accepted and gives
 * {@link Stats#STAT_MAX}, as C's list holds {@code "MAX"} after the five real stats.
 *
 * <p><b>Three kinds of empty.</b> The record's {@code stat} field is one of three things, and they
 * must not be mixed up:
 * <ul>
 *   <li>{@code ""} means the record has no {@code stat:} line at all. It reads as
 *       {@link Stats#STAT_STR}: C zero-fills each new realm in {@code parse_realm_name},
 *       {@code parse_realm_stat} never runs for it, and 0 is {@code STAT_STR}. This test comes
 *       before any cutting.</li>
 *   <li>{@code null} means the line is there but has nothing, or only blanks, after {@code stat:},
 *       so the grammar's {@code stat} rule matched no {@code STRING}. C refuses both, so the
 *       assembler throws "has an empty stat value".</li>
 *   <li>Colons only, as in {@code stat::}, arrives as text. The cut leaves nothing, nothing matches,
 *       and the assembler throws "has an illegal stat value: :". C refuses it as well; only the
 *       wording differs from the {@code null} case.</li>
 * </ul>
 *
 * <p><b>Free text.</b> The name, verb, spell-noun and book-noun keep the whole rest of their line,
 * colons included, as C's {@code str} fields do. The grammar seeds {@code ""} for a directive the
 * record lacks, where C leaves the pointer {@code NULL}. A realm with no {@code verb:} line gets the
 * verb {@code "execute"}, where C's {@code msg} prints nothing for the {@code NULL} (accepted
 * 261222, see {@code docs/Accepted_Deviations.md}). A realm with no {@code spell-noun:} line is
 * refused, where C loads it and crashes in play, when {@code calc_spells} ({@code player-calcs.c})
 * copies the {@code NULL} (see {@code docs/C_Crashes_Java_Throws.md}). A missing
 * {@code book-noun:} stays {@code ""}, as C never reads that text after the load. Nothing in the
 * port reads the three texts yet.
 *
 * <p>Class RealmAssembler coded before 260915, commented in full on 261222, updated on 261105 for
 * the removal of the soft-error path, on 261122 to cut the stat at its first colon as C's
 * {@code sym} field does and on 261222 to record the repeated {@code stat:} line and to give a
 * realm with no verb {@code "execute"} and refuse one with no spell-noun.
 *
 * @author Rowan Crowther
 */
public class RealmAssembler implements Assembler<RealmParseRecord, List<MagicRealm>> {
    /**
     * Logger the assembler uses for its three failures: the {@code fatal} line written just before the
     * {@link DataFileParseException} for a {@code stat:} with no name, for one that names no stat and
     * for a realm with no {@code spell-noun:} line.
     *
     * <p>Field logger coded before 260915, commented in full on 261222, updated on 261122 for the
     * second failure and on 261222 for the third.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles every parsed realm record into a {@link MagicRealm}, with the {@code stat:} text
     * cut at its first colon and resolved to a {@link Stats} (see the class block for the rules, and
     * for the three kinds of empty stat) and the name, verb, spell-noun and book-noun passed through
     * unchanged, whatever they say. A realm with no verb gets {@code "execute"}. A stat that resolves to nothing stops the load: the method logs at
     * {@code fatal} and throws {@link DataFileParseException} with "Realm starting at line: N of file:
     * F has an illegal stat value: X", where X is the raw {@code stat:} text, before the cut. A
     * {@code stat:} line with no name stops it the same way with "has an empty stat value", and a
     * realm with no {@code spell-noun:} line with "has an empty spell noun value". N is the line of
     * the record's {@code name:} directive in all three; for the stat, C's parser would name the
     * {@code stat:} line itself.
     *
     * <p><b>Order.</b> The result is in <em>reverse</em> file order. C's {@code parse_realm_name}
     * pushes each realm onto the head of the {@code realms} list and {@code finish_parse_realm}
     * keeps the list as built, so the last realm in {@code realm.txt} is first. The loop does the
     * same with {@code addFirst}, so the shipped file gives shadow, nature, divine, arcane. The order
     * decides a lookup by name only when two realms share a name: the lookup takes the first match,
     * so the later realm in the file is found, as in C's {@code lookup_realm} ({@code player.c}).
     *
     * <p>Function assemble coded before 260915, updated on 261014 to stop resolving the book-noun
     * to a {@link TValue} and on 261029 to stop the load on an unresolvable stat and to read an
     * absent stat as strength, commented in full on 261222, updated on 261122 to cut the stat at its
     * first colon and to refuse a {@code stat:} line with no name, and on 261222 to correct what the
     * order affects, to default the verb and to refuse a missing spell-noun.
     *
     * @param records  the raw per-realm parse records, in file order
     * @param filename the file the records came from, named in the failure message
     * @return the assembled realms in reverse file order, one per record
     * @throws DataFileParseException if a record's {@code stat:} line has no name, or names no stat, or if
     *                                the record has no {@code spell-noun:} line
     */
    @Override
    public List<MagicRealm> assemble(@NotNull List<RealmParseRecord> records,
                                    String filename) {
        List<MagicRealm> realms = new ArrayList<>();

        for (RealmParseRecord record : records) {
            int line = record.line();
            String name = record.name();
            String statName = record.stat();
            Stats stat;
            // null: a stat: line with no name (C: MISSING_FIELD). "" is a record with no stat: line.
            if (statName == null) {
                String message = "Realm starting at line: " + line + " of file: " + filename + " has " +
                        "an empty stat value";
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            if (statName.isEmpty()) {
                // C zero-fills a new realm, and index 0 is STAT_STR.
                stat = Stats.STAT_STR;
            } else {
                // Cut to first colon
                String singleStat = firstToken(statName);

                stat = Stats.statNameToIdx(singleStat);
                if (stat == null) {
                    String message = "Realm starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal stat value: " + record.stat();
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
            }
            
            String verb = record.verb();
            if (verb.isEmpty()) {
                verb = "execute";
            }
            String spellNoun = record.spellNoun();
            if (spellNoun.isEmpty()) {
                String message = "Realm starting at line: " + line + " of file: " + filename + " has " +
                        "an empty spell noun value";
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            // C never uses bookNoun - just store whatever comes in
            String bookNoun = record.bookNoun();

            // addFirst, not add: C pushes each new realm onto the head of its list.
            realms.addFirst(new MagicRealm(name, stat, verb, spellNoun, bookNoun));
        }

        return realms;
    }
    
    /**
     * The first colon-delimited token of a raw value, as C's {@code strtok(sp, ":")} finds it for a
     * {@code sym} field in {@code parser_parse} ({@code parser.c}). Leading colons are skipped and the
     * token stops at the next colon, so {@code "INT"}, {@code "::INT"} and {@code "INT:x"} all give
     * {@code "INT"}. Blanks are kept, so {@code "INT :x"} gives {@code "INT "}.
     *
     * <p>Text with nothing but colons in it gives {@code ""}, where {@code strtok} returns
     * {@code NULL}. Only the stat goes through here. The name, verb, spell-noun and book-noun are
     * {@code str} fields, which C does not cut.
     *
     * <p>Function firstToken coded on 261222, commented in full on 261222.
     *
     * @param string the raw text of the value, not {@code null}
     * @return the first token, or {@code ""} if there is none
     */
    private String firstToken(String string) {
        int start = 0;
        while (start < string.length() && string.charAt(start) == ':') {
            start++;
        }
        
        int end = string.indexOf(':', start);
        return end == -1 ? string.substring(start) : string.substring(start, end);
    }
}
