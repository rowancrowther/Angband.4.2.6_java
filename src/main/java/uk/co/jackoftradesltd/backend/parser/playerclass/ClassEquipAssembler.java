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

package uk.co.jackoftradesltd.backend.parser.playerclass;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;
import uk.co.jackoftradesltd.middle.player.StartItem;
import uk.co.jackoftradesltd.middle.player.StartOptionExclusion;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionEnum;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionTypes;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link ClassEquipParseRecord}s captured from a class's {@code equip:} lines into
 * domain {@link StartItem}s. This is the birth-equipment leg of the class loader and the port of
 * {@code parse_class_equip()} in {@code init.c}.
 *
 * <p>It is <em>not</em> self-contained: each entry's subtype is resolved against the loaded object
 * kinds through {@link ObjectRegistry#lookupObjectKind(TValue, String)}, which reads the text as
 * C's {@code lookup_sval()} does, so the object kinds must be loaded before any class file. That
 * method throws {@link IllegalStateException} if they are not. The {@link StartItem} stores the
 * subtype as it was written in the file, a number or a name; the kind found here is used only to
 * prove the entry resolves.
 *
 * <p>A malformed entry is fatal, as it is in C, where the matching {@code PARSE_ERROR_*} stops the
 * parse: the problem is logged and a {@link DataFileParseException} naming the line and file is
 * thrown. That includes a bad exclusion option, which in C fails the whole line with
 * {@code PARSE_ERROR_INVALID_OPTION} (see {@link #parseEopts}). No entry is skipped.
 *
 * <p>Where C crashes, Java throws (ruled 261220): a numeric subtype that no loaded kind carries is
 * refused at load, naming the line. C's {@code lookup_sval()} in {@code obj-util.c} returns the
 * number without looking for a kind, so the entry loads, and the failure comes at birth, where
 * {@code player_outfit()} in {@code player-birth.c} asserts the kind it looks up. The case is
 * recorded in {@code docs/C_Crashes_Java_Throws.md}. Numbers outside the {@code int} range in
 * {@code min} and {@code max} are refused rather than wrapped, as everywhere in the port.
 *
 * <p>The two numeric-subtype deviations accepted on 261028 no longer exist, because the subtype now
 * goes through {@link ObjectRegistry#lookupObjectKind(TValue, String)}: a number of {@code INT_MAX}
 * or more is read as a name and refused, as in C, and {@code -0} is read as the number 0, as in C.
 *
 * <p>Class ClassEquipAssembler coded before 260915, commented in full on 261028, updated on 261105
 * for the removal of the soft-error path and on 261220 for the single subtype lookup.
 *
 * @author Rowan Crowther
 */
public class ClassEquipAssembler implements Assembler<ClassEquipParseRecord, List<StartItem>> {
    /**
     * Receives the fatal message for each rejected {@code equip:} line before the
     * {@link DataFileParseException} carrying the same text is thrown.
     *
     * <p>Field logger coded before 260915, commented in full on 261028.
     */
    private final static Logger logger = LogManager.getLogger();
    
    /**
     * The largest {@code min} or {@code max} an {@code equip:} line may carry. C writes it as the
     * literal 99 in {@code parse_class_equip()} ({@code init.c}) and refuses a bigger figure with
     * {@code PARSE_ERROR_INVALID_ITEM_NUMBER}. Despite the name it is a quantity, the number of
     * items handed out at birth, not a quality.
     *
     * <p>Field MAX_START_ITEM_QUALITY coded before 261220, commented in full on 261220.
     */
    private final static int MAX_START_ITEM_QUALITY = 99;
    
    /**
     * Assembles every parsed {@code equip:} line into a {@link StartItem}, resolving the tval and
     * subtype, parsing the quantity range and expanding the exclusion options.
     *
     * <p><b>The subtype</b> is read as C's {@code lookup_sval()} reads it, by one call to
     * {@link ObjectRegistry#lookupObjectKind(TValue, String)}. Text that is a number, after leading
     * whitespace, an optional {@code +} and trailing spaces or tabs, and below {@code INT_MAX}, is
     * the sval itself, and the kind with that tval and sval is found. Anything else is matched by
     * name, case-insensitively. The {@link StartItem} keeps the text exactly as written in the
     * file, so {@code +5} stays {@code +5}.
     *
     * <p>The line is refused with a {@link DataFileParseException} when:
     * <ul>
     *   <li>the tval name is unknown (C: {@code PARSE_ERROR_UNRECOGNISED_TVAL});</li>
     *   <li>the subtype finds no kind with that tval: a name that none carries, or text C refuses
     *       outright because it is not a whole number below {@code INT_MAX} ({@code -5},
     *       {@code 5x}, {@code 0x10}, {@code 2147483647}), which is read as a name and matches none
     *       (C: {@code PARSE_ERROR_UNRECOGNISED_SVAL});</li>
     *   <li>the subtype is a number that no kind with that tval carries, so {@code sword:99:1:1:none}
     *       is refused here (see the C-crash note below);</li>
     *   <li>{@code min} or {@code max} is empty, which C reports as a missing field;</li>
     *   <li>{@code min} or {@code max} has no number to read ({@code abc}, a lone sign); text after
     *       the digits is ignored, as {@code strtoul} ignores it;</li>
     *   <li>{@code min} or {@code max} is negative, which C's {@code uint} field rejects as not a
     *       number;</li>
     *   <li>{@code min} or {@code max} is above 99 (C: {@code PARSE_ERROR_INVALID_ITEM_NUMBER}); or</li>
     *   <li>the {@code eopts} clause names an option that is unknown or not a birth option (C:
     *       {@code PARSE_ERROR_INVALID_OPTION}), even if its other options are valid.</li>
     * </ul>
     * Like C, it does not check that {@code min} is no greater than {@code max}. The checks run in
     * a different order from C, which reads {@code min} and {@code max} before the callback runs,
     * so a line with two faults can report a different one first.
     *
     * <p>Where C crashes, Java throws (ruled 261220): C's {@code lookup_sval()} accepts a number
     * with no kind behind it, and the entry fails only at birth, where {@code player_outfit()}
     * asserts the kind. Java refuses it here, at load, naming the line and the text.
     *
     * <p>The two numeric-subtype deviations accepted on 261028 are gone: {@code 2147483647} is now
     * refused and {@code -0} is read as 0, both as in C.
     *
     * <p><b>Order.</b> The result is in <em>reverse</em> file order. C pushes each entry onto the head
     * of the class's {@code start_items} chain, and {@code player_outfit()} walks that chain
     * head-first, so the last {@code equip:} line is given out first.
     *
     * <p>Function assemble coded before 260915, commented in full on 261028, updated on 261220 for
     * the single subtype lookup, re-commented in full on 261220.
     *
     * @param records  the raw equipment lines for one class, in file order
     * @param filename the class file being read, for the error message
     * @return the resolved starting items in reverse file order
     * @throws DataFileParseException if any line is malformed, as listed above
     * @throws IllegalStateException  if a subtype is looked up before the object kinds are loaded
     */
    @Override
    public List<StartItem> assemble(@NotNull List<ClassEquipParseRecord> records,
                                    String filename) {
        List<StartItem> results = new ArrayList<>();

        for (ClassEquipParseRecord record : records) {
            int line = record.line();
            TValue tVal = TValue.fromName(record.tValue());
            if (tVal == null) {
                String msg = "Class equipment starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal tValue value: " + record.tValue();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            // record.sValue() is a string representation of either a sValue name, or a numeric sValue
            String sValue = record.sValue();

            // C's lookup_sval() takes a number without looking for a kind, and player_outfit() asserts
            // the missing kind at birth. Java refuses it here, at load: a C crash that Java turns into
            // a throw (ruled 261220, docs/C_Crashes_Java_Throws.md).
            ObjectKind kind = ObjectRegistry.lookupObjectKind(tVal, sValue);
            if (kind == null) {
                String msg = "Class equipment starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal sValue: " + sValue;
                logger.fatal(msg);
                throw new DataFileParseException(msg);    
            }
        
            int min = parseMinMax(record.min(), "minimum", line, filename);
            int max = parseMinMax(record.max(), "maximum", line, filename);
            List<StartOptionExclusion> eopts = parseEopts(record.eopts(), line, filename);
            
            // The subtype is kept as written (a name or a number); PlayerBirth looks the kind up again.
            results.add(new StartItem(tVal, sValue, min, max, eopts));
        }

        // C pushes each entry on the head of start_items, so the chain is the file in reverse.
        // reversed() is a view of results, hence the copy.
        return new ArrayList<>(results.reversed());
    }

    /**
     * Reads the {@code min} or {@code max} figure of an {@code equip:} line, which C declares as a
     * {@code uint} field, and refuses it unless it is a number from 0 to MAX_START_ITEM_QUALITY.
     *
     * <p>The checks run in this order: a leading {@code -} (C's {@code PARSE_ERROR_NOT_NUMBER} for a
     * {@code uint}), then empty text (a missing field in C), then the number itself, read through
     * {@link ParseUtils#parseIntString(String, String, int, String, String)}, then a figure above
     * MAX_START_ITEM_QUALITY (C: {@code PARSE_ERROR_INVALID_ITEM_NUMBER} in {@code parse_class_equip()},
     * {@code init.c}). Each refusal is logged and thrown as a {@link DataFileParseException} naming
     * the line, the file and the value. Whether {@code min} is no greater than {@code max} is not
     * checked, as in C.
     *
     * <p>The number is read as {@code strtoul} in base 0 reads it, so {@code 7}, {@code +7},
     * {@code 0x07} and {@code 007} are all 7, and text after the digits is ignored ({@code 7x} is
     * 7). {@code -0} is refused although its value is 0, because the minus test looks at the first
     * character of the text, as C's {@code *tok == '-'} does. {@code 100} is refused and {@code 99}
     * is not. A figure outside the {@code int} range is refused here by the clamp, where C keeps
     * the low 32 bits (the accepted deviation for numbers outside the {@code int} range).
     *
     * <p>Function parseMinMax coded before 261220, commented in full on 261220.
     *
     * @param value    the raw text of the figure
     * @param name     {@code "minimum"} or {@code "maximum"}, for the error message
     * @param line     the 1-based source line, for the error message
     * @param filename the class file being read, for the error message
     * @return the figure, from 0 to MAX_START_ITEM_QUALITY
     * @throws DataFileParseException if the figure is negative, empty, not a number or above MAX_START_ITEM_QUALITY
     */
    private int parseMinMax(String value, String name, int line, String filename) {
        // The minus test comes first because C tests the token's first character, so "-0" is
        // refused although its value is 0; the parsed number could not tell it from "0".
        if (ParseUtils.minusFound(value)) {
            String msg = "Class equipment starting at line: " + line + " of file: " + filename + " has " +
                    "an illegal negative " + name + " value: " + value;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
        if (value.isEmpty()) {
            String msg = "Class equipment starting at line: " + line + " of file: " + filename + " has " +
                    "an blank " + name + " value: " + value;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
        int val = ParseUtils.parseIntString("Class equipment", value, line, filename, name);
        if (val > MAX_START_ITEM_QUALITY) {
            String msg = "Class equipment starting at line: " + line + " of file: " + filename + " has " +
                    "an out of range " + name + " value: " + value;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
        
        return val;
    }

    /**
     * Parses the {@code eopts} clause of an {@code equip:} line into a list of
     * {@link StartOptionExclusion}s — the birth options that suppress (or, when {@code NOT-}
     * prefixed, require) this item. The literal {@code none} and empty tokens are ignored; the
     * clause may separate options with spaces or {@code |}.
     *
     * <p>Only birth options are valid here, as in {@code parse_class_equip()} ({@code init.c}), so a
     * non-birth or unknown option is an error. C returns {@code PARSE_ERROR_INVALID_OPTION} and
     * stops the parse, so this method does the same: the first bad token is logged and a
     * {@link DataFileParseException} is thrown, and no partial list is returned.
     *
     * <p>Tokens are split on spaces and {@code |} only, as C's {@code strtok(eopts, " |")} does, so
     * a tab is part of a token. {@code NOT-none} is ignored along with {@code none}, because C
     * strips the {@code NOT-} before it tests for {@code none}. A bare {@code NOT-}, and a doubled
     * {@code NOT-NOT-}, name no option and are errors.
     *
     * <p>Function parseEopts coded before 260915, commented in full on 261028.
     *
     * @param eopts    the raw exclusion clause text
     * @param line     the 1-based source line, for the error message
     * @param filename the class file being read, for the error message
     * @return the resolved exclusions, empty for {@code none}; never {@code null}
     * @throws DataFileParseException if any token names an unknown or non-birth option
     */
    private List<StartOptionExclusion> parseEopts(@NotNull String eopts, int line, String filename) {
        List<StartOptionExclusion> result = new ArrayList<>();
        String[] eoptPart = eopts.split("[ |]+");

        for (String part : eoptPart) {
            if (part.equals("NOT-none") || part.equals("none"))
                continue;
            boolean negated = part.startsWith("NOT-");
            String suffix = negated ? part.substring("NOT-".length()) : part;
            // split() gives an empty first token for text that starts with a separator, where C's
            // strtok skips the leading delimiters; an empty token names nothing, so skip it.
            if (part.isEmpty()) continue;

            String partFlag = "OP_" + suffix;
            PlayerOptionEnum partOption;
            try {
                partOption = PlayerOptionEnum.valueOf(partFlag);
                if (partOption.getPlayerOptionType() != PlayerOptionTypes.BIRTH) {
                    String msg = "Class equipment starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal non-birth option value: " + partFlag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                } else
                    result.add(new StartOptionExclusion(partOption, negated));
            } catch (IllegalArgumentException e) {
                String msg = "Class equipment starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal birth option value: " + part;
                logger.fatal(msg, e);
                throw new DataFileParseException(msg);
            }
        }
        
        return result;
    }
}