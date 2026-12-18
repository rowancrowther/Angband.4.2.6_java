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

package uk.co.jackoftradesltd.backend.parser.monsterbase;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;

import java.util.ArrayList;
import java.util.List;

/**
 * Assembles the raw {@link MonsterBaseParseRecord}s parsed from {@code monster_base.txt} into
 * the finished {@link MonsterBase} domain objects (reader &rarr; ParseRecord &rarr; assembler
 * &rarr; domain).
 *
 * <p>It stands in for the handlers {@code parse_mon_base_name}, {@code parse_mon_base_glyph},
 * {@code parse_mon_base_pain}, {@code parse_mon_base_flags} and {@code parse_mon_base_desc} in
 * {@code mon-init.c}, which fill one {@code struct monster_base} a line at a time. Here the grammar
 * has already gathered each record's text, so this class only does the part that can fail: turning
 * flag codes, the glyph and the pain serial into real values.
 *
 * <p>Every unresolvable field is fatal, as in C, where each of these handlers returns a parser
 * error and the load stops: an unknown race flag, a glyph that is not exactly one code point and a
 * pain serial with no loaded set each log and throw {@link DataFileParseException}. No record is
 * skipped.
 *
 * <p>The bases come back in C's order, not file order. {@code parse_mon_base_name} pushes each new
 * record on the head of the chain ({@code rb->next = h}), so {@code rb_info} starts with the last
 * record in the file, and the assembler puts each base at the front of its list to match. It
 * matters only when a name is used twice: {@code lookup_monster_base} in {@code mon-util.c} then
 * answers the later record, and a first-match search over this list does the same.
 *
 * <p>Class MonsterBaseAssembler coded before 260915, commented in full on 261027, updated on 261105
 * for the removal of the soft-error path, and on 261218 for the port check of
 * {@code assemble}.
 *
 * @author Rowan Crowther
 */
public class MonsterBaseAssembler implements Assembler<MonsterBaseParseRecord, List<MonsterBase>> {
    /**
     * Logger that records the reason just before a {@link DataFileParseException} is thrown, so the
     * failing record's line and value are in the log as well as in the exception.
     *
     * <p>Field logger coded before 260915, commented in full on 261027.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Resolve every parsed {@code monster_base.txt} record into a {@link MonsterBase}. None of C's
     * {@code parse_mon_base_*} handlers is required after the name, so a directive the record left
     * out arrives from the grammar as {@code ""} ({@code null} for the text, an empty list for the
     * flags) and takes the zeroed default that {@code mem_zalloc} gives C's record:
     * <ul>
     *   <li><b>Flags.</b> Each code goes to {@code Flag.grab} with
     *       {@link MonsterRaceFlag#lookupNoSentinel}, as C hands it to {@code grab_flag}. A code
     *       with no row is fatal, as C's {@code PARSE_ERROR_INVALID_FLAG} is, and so is
     *       {@code NONE}: C's {@code lookup_flag} starts at {@code FLAG_START} (1) and never
     *       reaches row 0. The lookup takes an optional {@code RF_} prefix, so
     *       {@code flags:RF_ANIMAL} loads where C refuses it (accepted 261209); the lexer takes
     *       upper case only, so the lookup's case-blindness never shows here. A record with no
     *       {@code flags:} line, or only empty ones, gets an empty set, and several lines
     *       accumulate into one.</li>
     *   <li><b>Glyph.</b> A record with no {@code glyph:} line gets glyph 0 in both halves, as C's
     *       zeroed {@code d_char} is. Otherwise it must be exactly one code point, else fatal (C
     *       rejects a longer value with {@code PARSE_ERROR_FIELD_TOO_LONG}). C keeps it in a
     *       {@code wchar_t}; here a code point up to {@code 0xFFFF} goes in the narrow
     *       {@code char} half and a supplementary one goes in the wide {@code int} half, with the
     *       narrow half left at {@code '\0'}.</li>
     *   <li><b>Pain.</b> A record with no {@code pain:} line gets a {@code null} pain set, as C's
     *       NULL pointer is, and no lookup is made. Otherwise the serial is read as C reads a
     *       {@code uint} with {@code strtoul} in base 0, through {@link ParseUtils}: a {@code 0x}
     *       prefix is hex, a leading {@code 0} is octal and the first unusable character ends the
     *       number. A leading minus is fatal, as C refuses it. The serial is then looked up through
     *       {@link MonsterRegistry#lookupMonsterPain}, so {@code pain.txt} must be loaded first. C
     *       accepts any serial below {@code z_info->mp_max} and points at
     *       {@code pain_messages[idx]}; here a serial that is not a number, or that no loaded set
     *       carries, is fatal. C's blank slot 0 is the accepted blank-slot deviation recorded in
     *       the {@link MonsterRegistry} class block, so serial 0 is fatal unless a record carries
     *       it.</li>
     *   <li><b>Text.</b> The {@code desc:} text is stored as both the in-game name and the
     *       description, as {@link MonsterBase} records. A record with no {@code desc:} line gets
     *       {@code null} for both, as C's NULL {@code text} is, and the grammar has already passed
     *       it as {@code null}.</li>
     * </ul>
     * The first bad field throws, naming the record's starting line, the file and the value; no
     * record is skipped and no partial list is returned. The result is built by adding each base at
     * the front, so it ends up in the reverse of file order, which is the order of C's
     * {@code rb_info} chain.
     *
     * <p>Within one record the fields are checked in a fixed order: flags, then glyph, then pain.
     * C checks each directive as its line is read, so a record with two bad directives is refused
     * at whichever comes first in the file. Both versions end the load; only the field named in the
     * message can differ, as in {@code flags:BOGUS} written after {@code pain:99} (C names the
     * pain, Java names the flag).
     *
     * <p>Worked examples, each against C ({@code parse_mon_base_*} in {@code mon-init.c}):
     * <ul>
     *   <li>{@code flags:ANIMAL | EVIL}, {@code glyph:a}, {@code pain:1}: loads in both, with two
     *       flags, glyph {@code 'a'} and the first loaded pain set.</li>
     *   <li>{@code pain:0x0C} and {@code pain:012}: both read as C's {@code strtoul} base 0 does,
     *       as 12 and 10.</li>
     *   <li>{@code pain:13} with twelve sets loaded: C's {@code mp_max} is 13, so
     *       {@code PARSE_ERROR_OUT_OF_BOUNDS}; here no set carries 13, so it throws.</li>
     *   <li>{@code pain:0}: C loads it, pointing at the blank slot; here it throws (the accepted
     *       blank-slot deviation above).</li>
     *   <li>{@code flags:NONE} or {@code flags:BOGUS}: both refuse.</li>
     *   <li>{@code glyph:ab}: both refuse, C with {@code PARSE_ERROR_FIELD_TOO_LONG}.</li>
     *   <li>A record that is a {@code name:} alone: loads in both, with no flags, glyph 0, no pain
     *       set and no text.</li>
     *   <li>Records A, B, C in file order: the list is C, B, A, as {@code rb_info} is.</li>
     * </ul>
     *
     * <p>Function assemble coded before 260915, commented in full on 261027, updated on 261113 for
     * the absent glyph, pain and desc (Stage 7a) and the base 0 reading of the pain serial, on
     * 261218 for the {@code lookupNoSentinel} flag lookup, and on 261218 for the check order and the
     * worked examples.
     *
     * @param records  the raw monster-base records from the grammar, in file order
     * @param filename the data file being read, named in each exception
     * @return the assembled monster bases, in the reverse of file order
     * @throws DataFileParseException if a race flag is unknown or {@code NONE}, a glyph is present
     *                                and not exactly one code point, or a pain serial is present
     *                                and is negative, is not a number or has no loaded set
     */
    @Override
    public List<MonsterBase> assemble(@NotNull List<MonsterBaseParseRecord> records,
                                    String filename) {
        List<MonsterBase> results = new ArrayList<>();

        for (MonsterBaseParseRecord record : records) {
            int line = record.line();
            String name = record.codeName();
            String inGameName = null;
            if (record.inGameName() != null && !record.inGameName().isEmpty())
                inGameName = record.inGameName();
            Flag<MonsterRaceFlag> flags = new Flag<>(MonsterRaceFlag.class);
            for (String raceFlag : record.flags()) {
                if (!flags.grab(raceFlag, MonsterRaceFlag::lookupNoSentinel)) {
                    String msg = "Monster base starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal monster race value: " + raceFlag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            }
            char glyph = '\0';
            int wideGlyph = 0;
            String glyphString = record.glyph();
            if (!glyphString.isEmpty()) {
                int codePointCount = glyphString.codePointCount(0, glyphString.length());
                if (codePointCount != 1) {
                    String msg = "Monster base starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal glyph value: " + glyphString;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                if (!Character.isSupplementaryCodePoint(glyphString.codePointAt(0))) {
                    glyph = glyphString.charAt(0);
                } else {
                    wideGlyph = glyphString.codePointAt(0);
                }
            }
            // C's parser_parse refuses a uint token whose first character is '-' (even "-0"), but
            // parseIntString keeps the sign, so the raw text is tested here, before it is parsed.
            if (ParseUtils.minusFound(record.pain())) {
                String msg = "Monster base starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal negative pain value: " + record.pain();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            MonsterPain pain = null;
            if (!record.pain().isEmpty()) {
                int type = ParseUtils.parseIntString("Monster base", record.pain(), line, filename, "pain");
                pain = MonsterRegistry.lookupMonsterPain(type);
                if (pain == null) {
                    String msg = "Monster base starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal pain value: " + record.pain();
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            }
            String desc = null;
            if (record.description() != null && !record.description().isEmpty())
                desc = record.description();
            results.addFirst(new MonsterBase(name, inGameName, flags, glyph, wideGlyph, pain, desc));
        }

        return results;
    }
}
