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

package uk.co.jackoftradesltd.backend.parser.trap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.grammars.EffectAssembler;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.TrapKind;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link TrapParseRecord}s from {@code TrapGrammar} into domain {@link TrapKind}s —
 * C's {@code struct trap_kind}, the trap template loaded from {@code trap.txt} (Java port of the
 * {@code parse_trap_*} handlers in {@code src/init.c}).
 *
 * <p>This is where interpretation happens:
 * <ul>
 *   <li>the {@code name:}/{@code desc:} crossover is preserved — the {@code name:} line's second
 *       field becomes {@link TrapKind}'s {@code description} (C {@code desc}, the
 *       {@code lookupTrap} key) while the {@code desc:} directive becomes its {@code text}
 *       (C {@code text});</li>
 *   <li>{@code graphics:} resolves its colour through {@link ColourEnum#fromCode(String)} into an
 *       {@link AngbandDisplayCharacter}. As in C's {@code parse_trap_graphics()}, a one-character
 *       colour is read as an index character ({@code color_char_to_attr()}) and a longer one as a
 *       name ({@code color_text_to_attr()}); both default an unknown colour to white, so neither
 *       language fails on a colour. A glyph outside the Basic Multilingual Plane is kept whole as a
 *       code point, as C's {@code parser_getchar} keeps a {@code wchar_t};</li>
 *   <li>the {@code appear:} triple becomes {@code rarity}/{@code minDepth}/{@code maxNum}. C reads
 *       each as a {@code uint}, refusing a leading {@code -} with {@code PARSE_ERROR_NOT_NUMBER} and
 *       otherwise reading it with {@code strtoul} in base 0, so the port refuses a minus with
 *       {@link ParseUtils#minusFound(String)} and reads the rest through
 *       {@link ParseUtils#parseIntString(String, String, int, String, String)}, also in base
 *       0, so {@code 010} is 8 in both. {@code parseIntString} would take a {@code 0x} prefix too,
 *       but none reaches it from a file: {@code TrapLexer} passes only decimal digits with an
 *       optional minus, so a {@code 0x}, a leading {@code +} or a trailing blank is a syntax error
 *       where C loads it (parked 261223, {@code docs/Parked.md});</li>
 *   <li>{@code visibility:} becomes the {@code power} {@link Random} through
 *       {@link Random#parseStr(String)}; text it cannot read ends the load, as C's
 *       {@code PARSE_ERROR_NOT_RANDOM} does. C reads the line with {@code dice_parse_string()} and
 *       {@code dice_random_value()} ({@code z-dice.c}), where {@code parseStr} follows
 *       {@code parse_random()} ({@code parser.c}). The two agree on every form the shipped file
 *       uses, and differ on a minus, a leading zero, a {@code $} variable and a number past the
 *       {@code int} range (parked 261223, {@code docs/Parked.md});</li>
 *   <li>a directive the record leaves out takes C's zeroed value, because C's {@code mem_zalloc}
 *       leaves the fields at zero: {@code power} is {@link Random#Zero()} (five shipped kinds,
 *       {@code no trap}, {@code glyph of warding}, {@code decoy}, {@code door lock} and
 *       {@code web}, have no {@code visibility:} line), the display character is {@code '\0'} in
 *       {@link ColourEnum#COLOUR_DARK}, and the {@code appear:} numbers are 0 (the
 *       grammar leaves an absent field as empty text, which {@code parseIntString} reads as 0;
 *       {@code no trap} has no {@code appear:} line). The messages are the exception: an absent
 *       {@code msg:}, {@code msg-good:}, {@code msg-bad:} or {@code msg-xtra:} is empty text here,
 *       where C holds {@code NULL} and tests the pointer before printing;</li>
 *   <li>{@code flags:} resolve to {@link TrapEnum} ({@code TRF_}) and {@code save:} to
 *       {@link ObjectFlag} ({@code OF_}) — two distinct flag vocabularies. C's
 *       {@code lookup_flag()} matches both with {@code streq}, bare name and exact case. Here the
 *       {@code TRF_} or {@code OF_} prefix is optional, and the case is ignored for {@code flags:}
 *       but exact for {@code save:} (accepted, {@code docs/Accepted_Deviations.md}). {@code NONE} is
 *       refused for both: C's {@code trap_flags} and {@code list_obj_flag_names} tables hold
 *       {@code "NONE"} at index 0, which {@code lookup_flag()} never reaches because it starts at
 *       {@code FLAG_START} (1). {@code MAX} is refused for {@code flags:}, as {@code trap_flags}
 *       has no such entry, but loads for {@code save:}, because {@code list_obj_flag_names} ends
 *       with {@code "MAX"} and {@code lookup_flag()} finds it;</li>
 *   <li>primary and extra effects are delegated to {@link EffectAssembler}; and
 *       {@code trapKindIndex} is assigned by file position from 0, matching the {@code tidx} that
 *       {@code finish_parse_trap()} gives each kind as it walks its reversed list down from
 *       {@code trap_max - 1}. Index 0 is the first record, {@code no trap}, which
 *       {@code lookup_trap()} skips.</li>
 * </ul>
 *
 * <p><b>Error policy:</b> every bad value is fatal, as it is in C, which stops the load at the
 * first handler that returns an error. A {@code name:} line with no description, a negative
 * {@code appear:} number, unreadable {@code visibility:} dice, an unknown or sentinel flag, an
 * unknown or {@code NONE} save flag, and a bad effect block (thrown from inside
 * {@link EffectAssembler}) each log a fatal message and throw a
 * {@link DataFileParseException}, so no record is dropped and no index is skipped. Hard
 * grammar/lexer errors are handled upstream by {@code GrammarDriver}.
 *
 * <p>Class TrapAssembler coded before 260915, commented in full on 261030 (first commented 260915,
 * updated 261020 for the zeroed defaults; rewritten 261030 once soft errors became fatal and the
 * sentinels were refused; updated on 261105 for the removal of the soft-error path and to let
 * {@code save:MAX} load; updated on 261223 for the {@code visibility:} differences, the lenient flag
 * lookups, the missing description, the {@code '\0'} default glyph and the {@code appear:} number
 * forms).
 *
 * @author Rowan Crowther
 */
public class TrapAssembler implements Assembler<TrapParseRecord, List<TrapKind>> {
    /**
     * Receives the fatal message logged before each {@link DataFileParseException} this class
     * throws.
     *
     * <p>Field logger coded before 260915, commented in full on 261030.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles every parsed trap record into a {@link TrapKind}, in file order — the Java form of
     * the {@code parse_trap_*} handlers in {@code init.c} filling each {@code struct trap_kind},
     * followed by {@code finish_parse_trap()} numbering them. The checks run in this order for each
     * record: the description, the three {@code appear:} numbers, {@code visibility:}, flags, save
     * flags, then the primary and extra effects; {@code graphics:} is read after the description and
     * cannot fail. The first failure throws, so a file loads whole or not at all, as in C.
     *
     * <p>A kind never leaves here with a {@code null} power, display character or effect list: an
     * absent {@code visibility:} line gives {@link Random#Zero()}, an absent {@code graphics:} line
     * gives {@code '\0'} in {@link ColourEnum#COLOUR_DARK}, which is C's zeroed {@code d_char} and
     * {@code d_attr}, and absent effects give an empty list. Every shipped record has a
     * {@code graphics:} line, so that default shows only in a modded file.
     *
     * <p>Function assemble coded before 260915, commented in full on 261030 (first commented
     * 260915, updated 261020 for the zeroed defaults; rewritten 261030 for the fatal errors; updated
     * on 261223 for the description check and the {@code '\0'} default glyph).
     *
     * @param records  the raw trap records captured by the grammar
     * @param filename the data file the records came from, for error messages
     * @return the assembled trap kinds, in source order, indexed from 0
     * @throws DataFileParseException if a {@code name:} line has no description, any appear number
     *                                is negative or not a number, the visibility dice cannot be
     *                                read, a flag is unknown or a sentinel, a save flag is unknown
     *                                or {@code NONE}, or an effect block fails to resolve
     */
    @Override
    public List<TrapKind> assemble(@NotNull List<TrapParseRecord> records,
                                    String filename) {
        List<TrapKind> traps = new ArrayList<>();
        int index = -1;

        for (TrapParseRecord record : records) {
            int line = record.line();
            String trapKindName = record.name();
            String trapText = record.text();
            String trapDescription = record.description();
            // The description is null only when nothing follows the name's colon ("name:trap:"), which
            // C's parser_parse refuses as a missing field. A description of blanks is text and loads.
            if (trapDescription == null) {
                throw createError(line, filename,
                        "an illegal missing description in its name value, name:" + record.name() + ":");
            }
            String trapMessage = record.message();
            String saveMessage = record.saveMessage();
            String failMessage = record.failMessage();
            String extraMessage = record.xtraMessage();
            AngbandDisplayCharacter adc = new AngbandDisplayCharacter('\0', ColourEnum.COLOUR_DARK);
            String glyph = record.glyph();
            int wideGlyph;
            String colour = record.colour();
            // Check that they both exist
            if (!glyph.isEmpty() && !colour.isEmpty()) {
                ColourEnum colourType = ColourEnum.fromCode(colour);
                // fromCode found no colour: C's color_char_to_attr and color_text_to_attr answer white
                if (colourType == null) {
                    colourType = ColourEnum.COLOUR_WHITE;
                }
                wideGlyph = Character.codePointAt(glyph, 0);
                adc = new AngbandDisplayCharacter(wideGlyph, colourType);
            }
            if (ParseUtils.minusFound(record.rarity())) {
                throw createError(line, filename, "an illegal negative rarity value: " + record.rarity());
            }
            int rarity = ParseUtils.parseIntString("Trap", record.rarity(), line, filename, "rarity");
            if (ParseUtils.minusFound(record.minDepth())) {
                throw createError(line, filename, "an illegal negative minimum depth value: " + record.minDepth());
            }
            int minDepth = ParseUtils.parseIntString("Trap", record.minDepth(), line, filename, "minimum depth");
            if (ParseUtils.minusFound(record.maxNum())) {
                throw createError(line, filename, "an illegal negative maximum value: " + record.maxNum());
            }
            int maxNum = ParseUtils.parseIntString("Trap", record.maxNum(), line, filename, "maximum");
            Random power = Random.Zero();
            String powerStr = record.power();
            if (!powerStr.isEmpty()) {
                power = Random.parseStr(powerStr);
                if (power == null) {
                    throw createError(line, filename, "an illegal power value: " + record.power());
                }
            }
            Flag<TrapEnum> flags = new Flag<>(TrapEnum.class);
            for (String flag : record.flags()) {
                if (!flags.grab(flag, TrapEnum::lookupNoSentinel)) {
                    throw createError(line, filename, "an illegal trap value: " + flag);
                }
            }
            Flag<ObjectFlag> saveFlags = new Flag<>(ObjectFlag.class);
            for (String flag : record.saveFlags()) {
                if (!saveFlags.grab(flag, ObjectFlag::lookupNoSentinel)) {
                    throw createError(line, filename, "an illegal trap save value: " + flag);
                }
            }
            List<Effect> effects = EffectAssembler.assemble(record.effects(), filename);
            List<Effect> xtraEffects = EffectAssembler.assemble(record.xtraEffects(), filename);
            index++;

            traps.add(new TrapKind(trapKindName, trapText, trapDescription,
                    trapMessage, saveMessage, failMessage, extraMessage,
                    index, adc, rarity, minDepth, maxNum, power, flags,
                    saveFlags, effects, xtraEffects));
        }
        
        return traps;
    }
    
    /**
     * Logs a fatal message for a refused record and builds the exception that carries it. It does
     * not throw: each caller in {@link #assemble} writes {@code throw createError(...)}, so the
     * compiler sees that the path ends there. A number that is not a number and a bad effect block
     * do not come through here; {@link ParseUtils} and {@link EffectAssembler} word their own.
     *
     * <p>Function createError coded before 261223, commented in full on 261223.
     *
     * @param line     the line the record's {@code name:} is on
     * @param filename the file being read
     * @param error    what is wrong, worded to follow "has", with the offending value
     * @return the exception to throw, carrying the logged message
     */
    private DataFileParseException createError(int line, String filename, String error) {
        String message = "Trap starting at line: " + line + " of file: " + filename + " has " + error;
        logger.fatal(message);
        return new DataFileParseException(message);
    }
}
