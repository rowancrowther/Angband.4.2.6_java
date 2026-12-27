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

package uk.co.jackoftradesltd.backend.parser.blowmethod;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.combat.BlowMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Turns the raw {@link BlowMethodParseRecord}s the grammar produced into domain
 * {@link BlowMethod} objects - the interpretation half of the {@code blow_methods.txt}
 * pipeline, where the deliberately unconverted token text finally becomes booleans and
 * a {@link MessageType}. This is the Java port of the {@code parse_meth_*} handlers in
 * [C] {@code mon-init.c} ({@code parse_meth_name} through {@code parse_meth_desc}), and
 * of the order {@code finish_parse_meth} leaves the records in.
 * <p>
 * There are two conversions, and both reproduce a C reading that is easy to get subtly
 * wrong: the four flags are C {@code uint}s tested for non-zero, and {@code msg:} goes
 * through C's {@code message_lookup_by_name}, which takes a number as well as a name.
 * See {@link #assemble} for each.
 * <p>
 * As C's handlers end the whole {@code blow_methods.txt} load on their first parser error
 * ({@code PARSE_ERROR_NOT_NUMBER}, {@code PARSE_ERROR_INVALID_MESSAGE}), so does this
 * assembler: a bad value is logged and thrown as a {@link DataFileParseException}, and no
 * record is skipped.
 * <p>
 * Two lists come out in <em>reverse</em> file order, as they do in C, and the order is
 * observable. The list of blow methods itself is reversed: C's {@code parse_meth_name}
 * pushes each new record onto the head of a linked list and {@code finish_parse_meth}
 * copies that list into the {@code blow_methods} array head first, so the last method in
 * {@code blow_methods.txt} sits at the lowest index. Each method's {@code act:} strings are
 * reversed too, because {@code parse_meth_act_msg} pushes onto the head of
 * {@code meth->messages} in the same way. Anything that indexes either list - by position, or
 * by a random pick along it - must expect the reversed order, not the file's.
 * <p>
 * Accepted deviation (decided 261009): C's {@code blow_methods} array keeps slot 0 blank
 * and starts its records at 1, so {@code z_info->blow_methods_max} is one more than the
 * record count. The list returned here holds only the real records, from index 0.
 *
 * <p>Class BlowMethodAssembler coded before 260915, commented in full on 261107, updated on 261105
 * for the removal of the soft-error path and on 261107 for the optional flags and the
 * {@code act:} order, and on 261124 for the reversed lists; re-checked against C and the helper
 * methods documented on 261214.
 *
 * @author Rowan Crowther
 */
public class BlowMethodAssembler implements Assembler<BlowMethodParseRecord, List<BlowMethod>> {
    /**
     * The logger this assembler writes to: a fatal message, with the same text, just before
     * each {@link DataFileParseException} it throws.
     *
     * <p>Field logger coded before 260915, commented in full on 261107.
     */
    private final static Logger logger = LogManager.getLogger();

    /**
     * Resolves every raw {@link BlowMethodParseRecord} into a {@link BlowMethod}, and
     * returns them in <em>reverse</em> file order, as C does. C's {@code parse_meth_name}
     * pushes each new record onto the head of its list, and {@code finish_parse_meth}
     * copies that list into the array head first, so {@code blow_methods[1]} is the last
     * method in the file. {@code addFirst} reproduces that.
     *
     * <p>Field by field, against [C] {@code mon-init.c}:
     * <ul>
     *   <li><strong>{@code cut:}, {@code stun:}, {@code miss:} and {@code phys:}</strong>
     *       are each read by {@link ParseUtils#isTrue(String)}, as C's
     *       {@code parser_getuint} reads them with {@code strtoul} in base 0, and then
     *       stored as {@code val ? true : false}. So any non-zero value is true, and
     *       {@code cut:00} is false, as octal 0. A leading {@code -} ends the load, as
     *       {@code parser_parse} refuses one with {@code PARSE_ERROR_NOT_NUMBER}; the
     *       lexer's {@code BOOL_INT} token lets one through, so
     *       {@link ParseUtils#minusFound(String)} makes the check here, on the raw text, which
     *       is why {@code -0} is refused although its value is 0. The raw text runs to the end
     *       of the line, so it can carry text or a further {@code :} field after the number;
     *       the reading stops where C's does, so {@code cut:5xyz} and {@code cut:1:x} are true
     *       and {@code cut:0:5} is false. A figure outside the range of
     *       an {@code int} ends the load too, where C wraps it into its 32-bit
     *       {@code unsigned int}: {@code cut:4294967296} is 0, and so false, in C, and
     *       {@code cut:4294967295} is non-zero, and so true. This is the accepted deviation
     *       "out-of-{@code int}-range numbers are refused", recorded on {@link ParseUtils}.</li>
     *   <li><strong>A flag the record never named is false.</strong> The directives may come
     *       in any order and any of them may be missing, as in C, where a missing line leaves
     *       the {@code mem_zalloc}'d zero. The grammar seeds each flag as {@code null} and
     *       the guard on each flag, {@code null} or empty, is the port of that zero. Each flag
     *       is guarded by its own field, so a record with {@code cut:0} and no {@code stun:}
     *       gives {@code stun} false and no error. Text that is present is never skipped:
     *       whitespace or a lone sign is still refused.</li>
     *   <li><strong>{@code msg:} is optional and defaults to {@code MSG_GENERIC}.</strong>
     *       C registers it as {@code "msg ?str msg"} and assigns {@code msgt} only when
     *       {@code parser_hasval} is true, leaving the {@code mem_zalloc}'d zero -
     *       {@code MSG_GENERIC}, the first entry in {@code list-message.h} - when it is not.
     *       The guard is the port of that {@code parser_hasval} check, and screens out
     *       {@code null} as well as {@code ""}, because the grammar produces both for an
     *       absent message (see {@link BlowMethodParseRecord}). The null test comes first,
     *       so {@code isEmpty()} is never called on a null.</li>
     *   <li><strong>A present {@code msg:}</strong> is resolved by
     *       {@link MessageType#lookupByName}, the port of [C] {@code message.c}'s
     *       {@code message_lookup_by_name}. That takes a name in capitals or a number below
     *       C's {@code MSG_MAX}, so {@code msg:MON_HIT} and {@code msg:34} both give
     *       {@code MSG_MON_HIT}. C ignores case, so {@code msg:mon_hit} loads in C and is
     *       refused here, an accepted deviation. A value it cannot resolve ends the load, as
     *       {@code parse_meth_message_type} returns
     *       {@code PARSE_ERROR_INVALID_MESSAGE}.</li>
     *   <li><strong>{@code act:}</strong> strings are reversed, as C holds them. The grammar
     *       collects them in file order, but C's {@code parse_meth_act_msg} pushes each onto
     *       the head of {@code meth->messages}, so its list is in reverse file order, and
     *       {@code mon-blows.c} picks one by walking {@code randint0(num_messages)} steps
     *       along it. Reversing here makes the same random number pick the same message. The
     *       record's own list is not changed: {@code reversed()} is a view of it, so the
     *       {@link BlowMethod} reads through to the record's list and would see a later change to it.</li>
     *   <li><strong>{@code name:} and {@code desc:}</strong> are copied as the parse record
     *       holds them. The grammar has already joined repeated {@code desc:} lines, as C's
     *       {@code parse_meth_desc} does with {@code string_append}, and a record with no
     *       {@code desc:} carries {@code ""} where C holds {@code NULL}.</li>
     *   <li><strong>Which error is reported first.</strong> C meets the directives in file order
     *       and ends the load at the first bad one. Here each record's values are checked in a
     *       fixed order - {@code cut:}, {@code stun:}, {@code miss:}, {@code phys:}, then
     *       {@code msg:} - after the grammar has read the whole record, so a record with two bad
     *       values can report a different one from C. The load ends either way, with no
     *       {@link BlowMethod} returned; only the text of the exception differs.</li>
     * </ul>
     *
     * <p>Function assemble coded before 260915, commented in full on 261107, rewritten for
     * the load-ending errors, base 0 flags and C's message lookup on 261023, absent flags,
     * the leading {@code -} check, out-of-range refusal and the {@code act:} reversal on 261107, error order noted 261107,
     * token name corrected from {@code INTEGER} to {@code UINT} on 261112, and from {@code UINT}
     * to {@code BOOL_INT}, with the text after the number noted, on 261211, re-checked clause by
     * clause against {@code mon-init.c} and {@code message.c} on 261214, and updated on 261227 for the
     * strict message names.
     *
     * @param records  the raw parse records, in file order
     * @param filename the name of the data file, used in the error messages
     * @return the assembled blow methods, in reverse file order
     * @throws DataFileParseException on a flag with a leading {@code -}, no digits or a figure
     *                                outside the range of an {@code int}, or a {@code msg:}
     *                                that names no message type
     */
    @Override
    public List<BlowMethod> assemble(@NotNull List<BlowMethodParseRecord> records,
                                     String filename) {
        List<BlowMethod> methods = new ArrayList<>();

        for (BlowMethodParseRecord record : records) {
            int line = record.line();
            
            String name = record.name();
            
            boolean cut = checkBoolean(record.cut(), line, filename, "cut");
            
            boolean stun = checkBoolean(record.stun(), line, filename, "stun");
            
            boolean miss = checkBoolean(record.miss(), line, filename, "miss");
            
            boolean phys = checkBoolean(record.phys(), line, filename, "phys");
            
            MessageType msgT = MessageType.MSG_GENERIC;
            // Null test first: a bare "msg:" gives null and an omitted line gives "", and both
            // mean no message type, as parser_hasval is false in C
            if (record.msg() != null && !record.msg().isEmpty()) {
                msgT = MessageType.lookupByName(record.msg());
                if (msgT == null) {
                    throw throwError("an unrecognized MessageType: ", line, filename, record.msg());
                }
            }
            
            // Act flavour text narrating the blows - reversed, as C's list of messages is
            // (parse_meth_act_msg pushes each one onto the head)
            List<String> act = record.act().reversed();
            
            String desc = record.desc();

            // addFirst, not add: the list comes out in reverse file order, as C's blow_methods
            // array does (parse_meth_name pushes each record onto the head of its list)
            methods.addFirst(new BlowMethod(name, cut, stun, miss, phys, msgT, act, desc));
        }

        return methods;
    }
    
    /**
     * Reads one of the four flag strings of a record - {@code cut:}, {@code stun:}, {@code miss:}
     * or {@code phys:} - as C's {@code parse_meth_cut}, {@code parse_meth_stun},
     * {@code parse_meth_miss} and {@code parse_meth_phys} read theirs: {@code parser_getuint}, then
     * {@code val ? true : false}. The four C handlers are identical apart from the field they
     * set, so one method serves all of them, and {@code noun} says which for the message.
     *
     * <p>Case by case:
     * <ul>
     *   <li>{@code null} or {@code ""} - the record never named the flag - is {@code false}, with no
     *       error, as the {@code mem_zalloc}'d zero C leaves when the line is missing.</li>
     *   <li>{@code 0}, {@code 00} and {@code 0x0} are {@code false}; {@code 1}, {@code 7},
     *       {@code 0x10} and {@code 5xyz} are {@code true}. {@link ParseUtils#isTrue(String)} does
     *       the reading, with {@code strtoul} base 0 rules, so any non-zero value is true and the
     *       text after the digits is ignored.</li>
     *   <li>{@code -1}, {@code -0}, {@code abc}, a lone {@code +} and a figure outside the range of
     *       an {@code int} end the load. {@code isTrue} answers empty for no digits or an
     *       out-of-range figure, and {@link ParseUtils#minusFound(String)} is asked about the raw
     *       text as well, because {@code -0} reads as 0 and {@code isTrue} alone would let it
     *       through, where {@code parser_parse} refuses any token whose first character is
     *       {@code -}.</li>
     * </ul>
     *
     * <p>Function checkBoolean coded before 261214, commented in full on 261214.
     *
     * @param value    the raw flag text from the parse record, or {@code null} if never named
     * @param line     the line the record starts on, for the message
     * @param filename the data file being read, for the message
     * @param noun     the directive name, {@code "cut"}, {@code "stun"}, {@code "miss"} or
     *                 {@code "phys"}, for the message
     * @return whether the flag is set
     * @throws DataFileParseException if the text has a leading {@code -}, no digits, or a figure
     *                                outside the range of an {@code int}
     */
    private static boolean checkBoolean(String value, int line, String filename, String noun) {
        // A flag the record never named is C's mem_zalloc'd zero: false, and not an error
        if (value != null && !value.isEmpty()) {
            Optional<Boolean> parseValue = ParseUtils.isTrue(value);
            // minusFound is needed as well as isTrue: "-0" reads as 0, but parser_getuint refuses
            // any token whose first character is '-'
            if (parseValue.isEmpty() || ParseUtils.minusFound(value)) {
                throw throwError("an invalid " + noun + " value: ", line, filename, value);
            }
            return parseValue.orElse(false);
        }
        
        return false;
    }

    /**
     * Builds the exception for a bad value, and logs it. The message reads
     * {@code "Blow Method starting at line: N of file: F has <prefix><value>"}, so a bad
     * {@code cut:} on line 12 of {@code blow_methods.txt} gives
     * {@code "... has an invalid cut value: -1"}. The same text goes to the fatal log and into the
     * exception.
     *
     * <p>The exception is returned and not thrown, so each caller writes {@code throw throwError(...)}
     * and the compiler can see that the path ends there. C ends the load at the same point, as the
     * handler returns a {@code parser_error}.
     *
     * <p>Function throwError coded before 261214, commented in full on 261214.
     *
     * @param prefix   the lead-in to the value, such as {@code "an invalid cut value: "}
     * @param line     the line the record starts on
     * @param filename the data file being read
     * @param value    the raw text that was refused
     * @return the exception for the caller to throw
     */
    private static DataFileParseException throwError(String prefix, int line, String filename, String value) {
        String msg = "Blow Method starting at line: "  + line + " of file: " + filename + " has " +
                prefix + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}
