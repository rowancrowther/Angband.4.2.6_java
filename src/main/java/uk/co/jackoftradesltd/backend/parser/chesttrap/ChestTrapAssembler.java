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

package uk.co.jackoftradesltd.backend.parser.chesttrap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.grammars.EffectAssembler;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.objects.ChestTrap;
import uk.co.jackoftradesltd.middle.objects.enums.ChestTrapCode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Turns each {@link ChestTrapParseRecord} parsed from {@code chest_trap.txt} into a
 * {@link ChestTrap}, resolving the fields the grammar left as text: the code, the level and the
 * {@code destroy:} and {@code magic:} flags, plus the effect blocks through
 * {@link EffectAssembler}. This is the Java port of the record handlers in [C]
 * {@code obj-chest.c}, {@code parse_chest_trap_name} through {@code parse_chest_trap_msg_death},
 * gathered into one place by the suite's "grammars extract, assemblers resolve" split.
 *
 * <p><strong>The file must match {@link ChestTrapCode} record for record.</strong> C gives each
 * trap its pval bit from its position in the file (the doubling in {@code parse_chest_trap_name})
 * and never reads {@code code:} again, so it loads any number of traps in any order. Here the bit
 * is {@code 1 << ordinal()} on {@link ChestTrapCode}, so a record whose code is not the constant
 * at its position, a file with more or fewer records than there are constants, or a level lower
 * than the record before it ends the load. That is the accepted deviation "{@code chest_trap.txt}
 * must match {@code ChestTrapCode} record for record, with levels that never descend" in
 * {@code docs/Accepted_Deviations.md}; it enforces the rules C relies on but only states in the
 * comments at the top of {@code chest_trap.txt}.
 *
 * <p><strong>Every error ends the load.</strong> As C's handlers return
 * {@code PARSE_ERROR_NOT_NUMBER} or an effect error from {@code grab_effect_data} and stop the
 * whole {@code chest_trap.txt} load, each problem is logged and thrown as a
 * {@link DataFileParseException} at the first record that has it. No partial list is ever
 * returned.
 *
 * <p>Class ChestTrapAssembler coded before 260915, commented in full on 261215 (previously 261107, 261023).
 *
 * @author Rowan Crowther
 */
public class ChestTrapAssembler implements Assembler<ChestTrapParseRecord, List<ChestTrap>> {
    /**
     * The logger this assembler writes to: a fatal message, with the same text, just before each
     * {@link DataFileParseException} it throws.
     *
     * <p>Field logger coded before 260915, commented in full on 261215 (previously 261107, 261023).
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles the parsed chest-trap records into {@link ChestTrap}s, one per record, in file
     * order. File order is also C's {@code chest_traps} list order, because
     * {@code parse_chest_trap_name} appends each new trap to the tail.
     *
     * <p>For each record, in this order:
     * <ul>
     *   <li><strong>The code</strong> must name a {@link ChestTrapCode} constant, matched
     *       case-sensitively by {@code valueOf}, and must be the constant at the record's position.
     *       A record past the last constant ends the load before its code is compared. C stores
     *       {@code code:} as a plain string and checks none of this.</li>
     *   <li><strong>The level</strong> is read as C's {@code parser_getint} reads it,
     *       {@code strtol} in base 0, through
     *       {@link ParseUtils#parseIntString(String, String, int, String, String)}, so
     *       {@code level:010} is 8. It must not be lower than the previous record's level, and the
     *       first record's is compared against 0, so a negative first level ends the load. An
     *       absent {@code level:} gives 0, the value C's {@code mem_zalloc} leaves.</li>
     *   <li><strong>The effects</strong>, when the record has any, go to
     *       {@link EffectAssembler#assemble}. A block that fails to resolve makes that method throw
     *       {@link DataFileParseException}, which ends the load as an error from
     *       {@code grab_effect_data} ends it in C; it never returns {@code null}. A record
     *       with no effect block, such as {@code locked}, gets an empty list where C leaves
     *       {@code effect} {@code NULL}.</li>
     *   <li><strong>{@code destroy:} and {@code magic:}</strong> are true for any non-zero value,
     *       as {@code parse_chest_trap_destroy} and {@code parse_chest_trap_magic} test
     *       {@code if (val)}, and false when absent. An absent directive arrives as {@code ""}
     *       and is skipped, leaving false as C's {@code mem_zalloc} does, which is what lets
     *       {@code locked}, with neither line, load. A value that is not a number, including a
     *       {@code null} from a hand-built record, goes to {@link ParseUtils#isTrue(String)}, which
     *       answers empty, and ends the load.</li>
     *   <li><strong>{@code msg:} and {@code msg-death:}</strong> are copied as they are, with
     *       {@code null} when absent, as C leaves {@code NULL}. Code that reads them must test for
     *       {@code null} where C tests {@code if (trap->msg)}: no message.</li>
     * </ul>
     *
     * <p>A {@code level:} too big for an {@code int} is clamped to {@link Integer#MAX_VALUE} (or
     * {@link Integer#MIN_VALUE}) where C wraps it to the low 32 bits, the accepted deviation
     * recorded in {@link ParseUtils}. A {@code destroy:} or {@code magic:} too big for an
     * {@code int} is not clamped: {@link ParseUtils#isTrue(String)} cannot read it, answers empty,
     * and the load ends, where C wraps it and sets the flag unless the low 32 bits are zero.
     *
     * <p>The {@code null} guards on the code, {@code destroy:} and {@code magic:} cover a record
     * built by hand. The grammar does not make those {@code null}s: a directive with no value, such
     * as a bare {@code level:}, is a syntax error, and {@code ChestTrapReader} throws on any syntax
     * error before this runs (see {@link ChestTrapParseRecord}). {@code level:} has no such guard,
     * so a {@code null} level built by hand would throw {@link NullPointerException} rather than
     * {@link DataFileParseException}.
     *
     * <p>This method sees only the one {@code destroy:} and one {@code magic:} string the record
     * carries. {@code ChestTrapGrammar} keeps the <em>last</em> line of each, whereas C's
     * {@code parse_chest_trap_destroy} and {@code parse_chest_trap_magic} only ever set the flag
     * ({@code if (val)}) and never clear it, so {@code destroy:1} followed by {@code destroy:0} is
     * true in C and false here. The difference arises before this method runs; see
     * {@code ChestTrapGrammar.g4}, rule {@code chestTrap}.
     *
     * <p>Function assemble coded before 260915, rewritten for the load-ending errors on 261023,
     * absent and malformed {@code destroy:} and {@code magic:} corrected on 261107, oversized
     * {@code destroy:} and {@code magic:} corrected on 261107, commented in full on 261215
     * (previously 261107), {@code null} guard note corrected on 261215.
     *
     * @param records  the raw {@link ChestTrapParseRecord}s, in file order, expected in
     *                 {@link ChestTrapCode} declaration order
     * @param filename the name of the data file, used in the error messages
     * @return the assembled chest traps, one per {@link ChestTrapCode} constant, in file order
     * @throws DataFileParseException on a code that is missing, names no {@link ChestTrapCode}
     *                                constant or is out of declaration order; on more or fewer
     *                                records than there are constants; on a level lower than the
     *                                one before it; on a {@code level:} with no leading digits; on
     *                                a {@code destroy:} or {@code magic:} that is not a number or is
     *                                too big for an {@code int}; or on an effect block that fails
     *                                to resolve
     */
    @Override
    public List<ChestTrap> assemble(@NotNull List<ChestTrapParseRecord> records,
                                    String filename) {
        List<ChestTrap> chestTraps = new ArrayList<>();
        ChestTrapCode[] expected = ChestTrapCode.values();
        int index = 0;
        // Seeds the descending-level check, so the first record's level is compared against 0 and a
        // negative first level ends the load. Accepted deviation: C checks no level order.
        int previousLevel = 0;

        for (ChestTrapParseRecord record : records) {
            int line = record.line();
            String name = record.name() == null ? "" : record.name();
            String codeStr = record.code();
            if (codeStr == null) {
                throw createError("a non-existent code value", line, filename, "");
            }
            ChestTrapCode trapCode = null;
            // An empty code (no code: line) skips valueOf and leaves trapCode null, so the
            // position check below ends the load with "should be <the constant at this position>".
            if (!codeStr.isEmpty()) {
                try {
                    trapCode = ChestTrapCode.valueOf(codeStr);
                } catch (IllegalArgumentException e) {
                    throw createError("an invalid trap code value: ", line, filename, record.code());
                }
            }
            // valueOf has already run, so a record past the last constant that also has an unknown
            // code reports the code, not this error. Either way the load ends.
            if (index >= expected.length) {
                throw createError("an invalid index (out of bounds) value: ", line, filename,
                        index + " out of " + expected.length);
            }
            if (trapCode != expected[index]) {
                throw createError("an invalid code value; ", line, filename, record.code() + " should be " + expected[index]);
            }
            int level = ParseUtils.parseIntString("Chest trap", record.level(), line, filename, "level");
            if (level < previousLevel) {
                throw createError("an invalid level value: ", line, filename, record.level() + " level values must not descend");
            }
            previousLevel = level;
            List<Effect> effects = new ArrayList<>();
            if (record.effect() != null && !record.effect().isEmpty()) {
                effects = EffectAssembler.assemble(record.effect(), filename);
            }
            boolean destroy = checkBoolean(record.destroy(), line, filename, "a invalid destroy value: ");
            boolean magic = checkBoolean(record.magic(), line, filename, "an invalid magic value: ");
            String msg = record.msg();
            String msgDeath = record.msgDeath();

            chestTraps.add(new ChestTrap(name, trapCode, level, effects, destroy, magic, msg, msgDeath));
            
            index++;
        }

        if (chestTraps.size() != expected.length) {
            // Bespoke error message, can't go through createError - no line value
            String message = "Chest Trap datafile: " + filename + " has " +
                    "an invalid number of traps. Expected: " + expected.length +
                    " received: " + chestTraps.size();
            logger.fatal(message);
            throw new DataFileParseException(message);
        }

        return chestTraps;
    }
    
    /**
     * Reads a {@code destroy:} or {@code magic:} value as C's {@code parse_chest_trap_destroy} and
     * {@code parse_chest_trap_magic} do: {@code parser_getint} reads it, and the flag is set when it
     * is non-zero. The reading is {@link ParseUtils#isTrue(String)}, which uses {@code strtol}'s base
     * 0 rules, so {@code "0x10"} and {@code "010"} are non-zero and {@code "0"} is not.
     *
     * <ul>
     *   <li>{@code ""}, a directive that was absent, gives {@code false}, the value C's
     *       {@code mem_zalloc} leaves, without calling {@link ParseUtils#isTrue(String)}.</li>
     *   <li>{@code null}, which only a hand-built record carries (the grammar's answer to a bare
     *       {@code destroy:} is a syntax error), is passed on to
     *       {@link ParseUtils#isTrue(String)}, which answers empty, so it ends the load. The
     *       {@code null} test therefore cannot be dropped.</li>
     *   <li>Text with no digit, or digits too big for an {@code int}, also answers empty and ends
     *       the load (see the accepted deviation recorded in {@link ParseUtils}).</li>
     * </ul>
     *
     * <p>Function checkBoolean coded before 261107, commented in full on 261215, {@code null} case
     * corrected on 261215.
     *
     * @param value        the raw {@code destroy:} or {@code magic:} text from the record
     * @param line         the line the record starts on
     * @param filename     the file being read
     * @param errorMessage the description for {@link #createError}, ending with {@code ": "}
     * @return whether the flag is set
     * @throws DataFileParseException if the value is {@code null} or not a number {@code int} can hold
     */
    private static boolean checkBoolean(String value, int line, String filename, String errorMessage) {
        // Only "" (directive absent) is skipped, leaving false as C's mem_zalloc does. null can only
        // come from a hand-built record: it must reach isTrue, which refuses it, so the null test
        // looks removable but is not.
        if (value == null || !value.isEmpty()) {
            Optional<Boolean> bool = ParseUtils.isTrue(value);
            if (bool.isEmpty()) {
                throw createError(errorMessage, line, filename, value);
            }
            return bool.get();
        }
        
        return false;
    }

    /**
     * Builds, and logs at fatal level, the exception every error in this class ends the load with.
     * The message reads {@code "ChestTrap starting at line: N of file: F has <errorType><value>"},
     * so {@code errorType} must end with its own separator: {@code ": "}, with two exceptions. The
     * out-of-order code message ends {@code "; "}, and the null-code message,
     * {@code "a non-existent code value"}, has no separator and is called with an empty
     * {@code value}, so it reads as a complete sentence. The caller throws the result. C has no
     * counterpart: it returns a {@code parser_error} code and {@code parser.c} keeps the line
     * number.
     *
     * <p>Function createError coded before 261105, commented in full on 261215.
     *
     * @param errorType the description that follows "has", ending with its separator except in the
     *                  two cases above
     * @param line      the line the record starts on
     * @param filename  the file being read
     * @param value     the text that follows the description: the offending text for most errors,
     *                  but a short sentence where the error needs more than the value, as in
     *                  {@code "LOSE_CON should be LOSE_STR"}, {@code "1 level values must not
     *                  descend"} and {@code "7 out of 7"} for a record past the last constant
     * @return the exception to throw
     */
    private static DataFileParseException createError(String errorType, int line, String filename, String value) {
        String msg = "ChestTrap starting at line: "  + line + " of file: " + filename +
                " has " + errorType + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}