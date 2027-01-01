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

package uk.co.jackoftradesltd.channel.parser;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.middle.enums.ElementInfoEnum;
import uk.co.jackoftradesltd.middle.objects.ElementInfo;

import java.math.BigInteger;
import java.util.Map;
import java.util.Optional;

/**
 * Shared number and text reading for the assemblers: every assembler whose data file holds an
 * integer figure goes through it, the backend ones and the UI entry and UI entry renderer
 * assemblers alike, with one exception: {@code ArtifactAssembler} reads its {@code values:}
 * figures with {@link Integer#parseInt(String)}. The assemblers for the body, hint, realm, visuals
 * and UI entry base files have no integer figure to read and do not use the class. The grammar
 * hands over an integer as text, and these functions turn it into an {@code int} the way
 * {@code parser.c}, function {@code parser_parse()}, does for the {@code int} and {@code uint}
 * fields of a data-file line: it reads an {@code int} with {@code strtol} and a {@code uint} with
 * {@code strtoul}, both in base 0 ({@code parser_getint} and {@code parser_getuint} only hand the
 * stored result back), so a leading {@code 0} means octal and anything else decimal.
 *
 * <p>There are two ways in. The five-argument {@code parseIntString} is the base 0 reading
 * above. The six-argument one ending in {@link Radix} takes the base from its caller instead of from
 * the text, for the figures C reads in a fixed base: the two numbers of an {@code alloc:} range are
 * read by {@code grab_int_range} in {@code datafile.c} with {@code strtol} in base 10, so
 * {@code alloc:1:010 to 020} is ten to twenty there, where base 0 would make it eight to sixteen.
 * Both skip leading whitespace as {@code strtol} does, refuse text of nothing but whitespace, and
 * end in the same digit-by-digit reader.
 *
 * <p>A lone {@code -} or {@code +} has no digit, so both forms refuse it as C does
 * ({@code PARSE_ERROR_NOT_NUMBER}); only empty text gives 0.
 * One further difference from C: {@code grab_int_range} in {@code datafile.c} rejects a number at
 * or beyond {@code INT_MIN} or {@code INT_MAX} outright, where this clamps it, so the caller has to
 * make the refusal. For an ego-item or artifact {@code alloc:} the 0 to 255 range check does it;
 * {@code ItemObjectAssembler} and {@code ClassSpellBookAssembler}, which have no such check, refuse
 * a figure that comes back as {@link Integer#MIN_VALUE} or {@link Integer#MAX_VALUE}.
 *
 * <p>Accepted deviation (2026-10-22 for the activation fields, extended 2026-10-23 to every data
 * file; "An integer too big for its C type is clamped, where C wraps it" in
 * {@code docs/Accepted_Deviations.md}): C stores the 64-bit result in a 32-bit field with no
 * range check and keeps the low 32 bits, so {@code level:3000000000} becomes -1294967296 and
 * {@code aim:4294967296} becomes 0. Here the value is clamped to {@link Integer#MIN_VALUE} and
 * {@link Integer#MAX_VALUE}, so both become 2147483647. The figures read by {@link #isTrue(String)}
 * are the exception: it refuses a figure that does not fit in an {@code int} where the others clamp
 * it (accepted 2026-10-27, see its own block), and the "Excluded" line of the entry in
 * {@code docs/Accepted_Deviations.md} names them.
 *
 * <p>Base 0 reads what {@code strtol} reads: the whitespace {@code isspace} skips (space, tab,
 * newline, vertical tab, form feed and carriage return) before the sign, one leading {@code -} or
 * {@code +}, then {@code 0x} or {@code 0X} for hexadecimal, a leading {@code 0} for octal and
 * anything else decimal ({@code 0x10} is 16, {@code +010} is 8, {@code +5} is 5). Text with
 * trailing characters after the digits is read up to them, as {@code strtol} does. A {@code 0} or
 * {@code 0x} prefix with no digit of its base after it is itself the digit that {@code strtol}
 * reads, so {@code 0}, {@code 08}, {@code 0x} and {@code 0xg} are all 0; text with no digit at all
 * ({@code abc}, {@code +-5}) ends the load as {@code PARSE_ERROR_NOT_NUMBER} does. Most of the
 * assemblers' grammars never produce whitespace, a {@code +} or a {@code 0x} prefix, but the
 * reader does not rely on that.
 *
 * <p>The number readers never refuse a sign. For the {@code uint} fields, where C does, the
 * caller asks {@link #minusFound(String)} about the raw text and ends the load itself.
 *
 * <p>{@link #isTextNumber(String)} is the number half of {@code lookup_sval} in {@code
 * obj-util.c}: it reads a figure with {@code strtoul} base 10 rules and answers -1 where C does not
 * take the text as a number. Beside {@code grabElementFlag}, {@link #isElementNoSentinel(String)}
 * asks whether a word would be accepted without setting anything, and {@link
 * #dropElementFlag(Map, String)} turns the same flag off; neither is a C function of its own.
 *
 * <p>Three further public functions are small tests on the raw text, with no single C function
 * behind them: {@link #signFound(String)} reports the leading sign, {@link #onlyDigits(String)}
 * whether the text is nothing but digits, and {@link #nonDigitFound(String)} whether anything after
 * an optional sign is not a digit. {@code nonDigitFound} stands in for the {@code *tc != ']'} test
 * in {@code datafile.c}, function {@code find_value_arg()}, which the bracketed figures of the
 * ego-item {@code values:} and {@code min-values:} lines and of the object-kind {@code values:}
 * line go through, so trailing text in a bracketed figure ends the load where
 * {@link #parseIntString} on its own would read up to it.
 *
 * <p>The text helpers at the foot of the class work on strings and not on numbers.
 * {@link #onlySpaceAndTab(String)} is the port of {@code contains_only_spaces} in {@code
 * z-util.c}, which counts only space and tab. {@link #cTrimFront(String)} uses the wider set that
 * C's {@code isspace} accepts in the C locale (space, tab, newline, vertical tab, form feed,
 * carriage return), which is what {@code parser_parse()} in {@code parser.c} skips in front of a
 * line and {@code strtol} skips in front of a number. It has no single C function behind it: C
 * trims by moving a pointer, and this returns the shorter string. The wider set is written once, in
 * the private {@code isCWhiteSpace}.
 *
 * <p>{@link uk.co.jackoftradesltd.channel.utils.StringUtils#cutToSize(String, int)} is a text helper too, at the head of the class. It cuts a label to
 * a number of whole characters, as C's {@code text_mbstowcs} does with the limit it is given, and
 * {@code UIEntryAssembler} and {@code UIDataLoader} make every label cut with it.
 *
 * <p>Three private helpers are shared by the number readers. {@code getRadix} is the front half of the
 * base 0 reading (whitespace, sign and prefix), for the five-argument {@code parseIntString} and
 * {@link #isTrue(String)}. {@code isDigit} is the one place that says which characters are digits of
 * a base, so the readers and the digit tests cannot disagree about it. {@code refuse} logs a fatal
 * message and makes the exception that carries it.
 *
 * <p>{@link #grabElementFlag(Map, String)} is the one function here that reads a flag word and not
 * a number or a trim: it ports {@code grab_element_flag} in {@code obj-init.c}, which turns an
 * {@code IGNORE_<element>} or {@code HATES_<element>} word into a flag on that element.
 *
 * <p>{@link #parseADCGlyph(String)} and the {@link GlyphCharacter} it returns are the other
 * function here that is neither a number nor a trim. C reads a {@code PARSE_T_CHAR} field in
 * {@code parser_parse()} ({@code parser.c}) by converting the first character of the token to a
 * {@code wchar_t} with {@code text_mbstowcs} (and refuses a token with more than one character),
 * and the {@code graphics:} callbacks in {@code obj-init.c} take it with {@code parser_getchar}.
 * Java has no {@code wchar_t}, so the one code point of the glyph text comes back as a
 * {@code char} when it fits in one and as a wide code point when it needs two, and text of any
 * other length comes back as {@code null}. Its one caller in {@code src/main} is
 * {@code ArtifactAssembler}.
 *
 * <p>{@link #isTrue(String)} is the flag reader: it reads a figure with {@code strtoul} base 0 rules
 * and answers whether it is non-zero, as {@code parse_act_aim} in {@code obj-init.c} does for an
 * {@code aim:} line, with {@code Optional.empty()} standing for C's {@code PARSE_ERROR_NOT_NUMBER}.
 *
 * <p>Class ParseUtils coded on 261022, commented in full on 261107 (third way in added 261023,
 * sign and digit tests added 261024, fourth way in and the {@code 0x} reading added 261025,
 * {@code onlySpaceAndTab} added by 261026; the whitespace skipping in the fixed-base reading and
 * the trimmers were in place before 261028; {@code grabElementFlag} noted 261105; reader wording
 * and the caller lists corrected and the glyph reader described 261107; {@code isTrue}
 * described 261107; the two assemblers that do not use the class named, the {@code isTrue}
 * exception to the clamp noted and the shared whitespace test described 261211; caller list,
 * object-kind {@code alloc:} reach and {@code getRadix} described 261211; {@code FlavourKindAssembler}
 * dropped from the exceptions and the object-kind {@code alloc:} note corrected 261228; the unused
 * trimmers and {@code onlyCSpace} removed and {@code isDigit} described 261228; the four ways in
 * cut to two, {@code signOnly} removed and {@code refuse} described 261228; {@code isTextNumber}
 * and the other two element-flag functions added to the overview 261228; {@code cutToSize} described
 * 270101).
 */
public class ParseUtils {
    /**
     * Receives the fatal message before each {@link DataFileParseException} is thrown, so a bad
     * data-file figure is in the log as well as in the exception. Only {@code refuse}
     * writes to it, on behalf of the {@code parseIntString} forms and {@code getRadix}.
     *
     * <p>Field logger coded before 261105, commented in full on 261107 (writer named 261228).
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Read the text of an {@code int} figure as C's {@code strtol} with base 0 reads it, which is
     * the general reader of this class (the {@code aim:}, {@code level:} and {@code power:} lines of
     * {@code activation.txt} are one use of it, not the only one): skip leading whitespace, strip
     * one leading {@code -} or {@code +}
     * ({@link #signFound(String)}), choose hexadecimal if the digits start with {@code 0x} or
     * {@code 0X}, octal if they start with {@code 0} and decimal otherwise, and hand over to
     * {@code parseString}, which applies the sign before it clamps. Empty text, which is an absent
     * directive, gives 0. Text that is only whitespace, or only a sign, has no digits and ends the
     * load, as C's {@code z == tok} does.
     *
     * <p>A consumed prefix is itself a digit to {@code strtol}: {@code 0}, {@code 08}, {@code 0x}
     * and {@code 0xg} all read the {@code 0} and give 0, so the empty digit string after the
     * prefix returns 0 here, while text that has no digit and no prefix ({@code abc}, {@code +-5},
     * {@code x10}) throws, as {@code z == tok} gives {@code PARSE_ERROR_NOT_NUMBER}. This is why
     * the decision is made at the prefix, in {@code getRadix}, and not in {@code parseString},
     * which cannot tell the two apart.
     *
     * <p>It does not refuse a negative number. For a {@code uint} field, where C's
     * {@code *tok == '-'} test refuses one, the caller asks {@link #minusFound(String)} about the
     * raw text before calling, as {@code ActivationAssembler.parsePower} does for {@code power:}.
     * Every other figure keeps its sign, so a negative figure comes through for any {@code int}
     * field ({@code level:} is one) and for {@code aim:}, whose sign is read and not refused
     * (accepted 261107). {@code aim:} is true when the result is not 0; it is no longer read by
     * {@link #isTrue(String)}.
     *
     * <p>Whitespace is skipped only in front of the sign, as {@code strtol} skips it: {@code " 5"}
     * and {@code "\t-5"} read as 5 and -5, while {@code "- 5"} and {@code "+ 5"} throw, because
     * the space after the sign is not a digit. A zero prefix makes the {@code 0} itself the digit
     * read, so {@code "-0x"} and {@code "-08"} give 0, and {@code "-0"} gives 0 (not a negative
     * zero, which an {@code int} does not have).
     *
     * <p>Function parseIntString coded on 261022, commented in full on 261107 (leading
     * {@code +} read 261024, prefix and whitespace rewritten 261025, lone sign made fatal
     * 261028, whitespace and prefix examples added 261107, negative-figure and {@code aim:} note
     * corrected 261208, opening sentence widened to the general reader and whitespace skip moved
     * to {@code isCWhiteSpace} 261211; front half moved into {@code getRadix} and the
     * negative-figure note widened to every {@code int} field 261211).
     *
     * @param type     the kind of record being read, for the message ({@code "Activation"},
     *                 {@code "Artifact"})
     * @param string   the raw text from the parse record
     * @param line     the line the record starts on, for the message
     * @param filename the file being read, for the message
     * @param token    the directive name, for the message
     * @return the value, clamped to the range of an {@code int}
     * @throws DataFileParseException if the text has no leading digits, or is only a sign
     */
    public static int parseIntString(String type, String string, int line, String filename, String token) {
        if (string.isEmpty())
            return 0;

        // getRadix throws for text with no digit to read (only whitespace, a lone sign, a non-digit
        // first), so with toThrow true it never answers empty and the orElse(0) is not reached.
        // Text of nothing but whitespace ends at its "invalid value" message, where the Radix
        // form in base 10 says "illegal decimal token".
        Optional<MinusAndRadix> radix = getRadix(type, string, line, filename, token, true);

        return radix.map(minusAndRadix -> parseString(minusAndRadix.result(), minusAndRadix.foundMinus(),
                minusAndRadix.radix())).orElse(0);
    }

    /**
     * The front half of {@code strtol} in base 0, shared by the five-argument
     * {@link #parseIntString(String, String, int, String, String)} and {@link #isTrue(String)}: skip
     * C whitespace ({@link #cTrimFront(String)}), take one optional {@code -} or {@code +}
     * ({@link #signFound(String)}), then choose the base from what follows. {@code 0x} or
     * {@code 0X} is {@link Radix#HEX} and is stripped; any other leading {@code 0} is
     * {@link Radix#OCTAL} and is kept, because it is itself a digit; anything else must start with a
     * decimal digit and is {@link Radix#DECIMAL}. The digits themselves are read by the caller.
     *
     * <p>A consumed prefix with nothing readable after it is not a failure here: {@code 0x},
     * {@code 0xg} and {@code 08} come back as HEX with {@code ""} or {@code "g"}, or OCTAL with
     * {@code "08"}, and the caller's digit reader makes 0 of them, the {@code 0} that
     * {@code strtol} reads. Three kinds of text leave {@code strtol} no digit at all
     * ({@code z == tok}, {@code PARSE_ERROR_NOT_NUMBER} in {@code parser.c}): empty text or text of
     * nothing but whitespace, a lone sign after any whitespace ({@code "-"}, {@code " +"}), and text
     * whose first character after the sign is not a digit ({@code abc}, {@code +-5}, {@code - 5},
     * {@code x10}). With {@code toThrow} true each of these ends the load; with it false each gives
     * {@code Optional.empty()}, which {@code isTrue} reports as not a number.
     *
     * <p>The whitespace-only message says "invalid value", where the {@link Radix} form in base 10
     * says "illegal decimal token". A {@code null} {@code number} throws a
     * {@link NullPointerException}, which {@code isTrue} catches and answers empty.
     *
     * <p>Function getRadix coded on 261211, commented in full on 261211 (whitespace skip moved to
     * {@code cTrimFront} and the message note corrected 261228).
     *
     * @param type     the kind of record being read, for the message; unused when {@code toThrow}
     *                 is false
     * @param number   the raw text from the parse record, not {@code null}
     * @param line     the line the record starts on, for the message
     * @param filename the file being read, for the message
     * @param token    the directive name, for the message
     * @param toThrow  {@code true} to end the load on text with no digit, {@code false} to answer
     *                 empty instead
     * @return the sign, base and text left to read, or empty for text with no digit when
     *         {@code toThrow} is false
     * @throws DataFileParseException if {@code toThrow} is true and the text has no digit to read
     */
    private static Optional<MinusAndRadix> getRadix(String type, String number, int line, String filename, String token, boolean toThrow) {
        String holder = number;
        boolean minus;

        number = cTrimFront(number);

        if (number.isEmpty()) {
            if (!toThrow) return Optional.empty();
            throw refuse(type + " beginning at line: " + line + " of file: " + filename
                    + " has an invalid " + token + " value: " + holder);
        }

        int sign = signFound(number);
        minus = sign < 0;

        if (sign != 0) {
            number = number.substring(1);
            if (number.isEmpty()) {
                if (!toThrow) return Optional.empty();
                throw refuse(type + " beginning at line: " + line + " of file: " + filename
                        + " the " + token + " value consists solely of a sign: " + holder);
            }
        }

        // A consumed 0x or 0 prefix is itself the digit strtol reads, so nothing readable after it
        // is the value 0, not an error. Only the prefixless branch below can find "no digit".
        if (number.startsWith("0x") || number.startsWith("0X")) {
            number = number.substring(2);
            return Optional.of(new MinusAndRadix(minus, Radix.HEX, number));
        } else if (number.startsWith("0")) {
            return Optional.of(new MinusAndRadix(minus, Radix.OCTAL, number));
        } else {
            char ch = number.charAt(0);
            if (!isDigit(ch, Radix.DECIMAL)) {
                if (!toThrow) return Optional.empty();
                throw refuse(type + " beginning at line: " + line + " of file: " + filename + " has"
                        + " an invalid " + token + " value: " + holder);
            }
            
            return Optional.of(new MinusAndRadix(minus, Radix.DECIMAL, number));
        }
    }

    /**
     * Read the text of an {@code int} figure in a base the caller chooses, where the five-argument
     * form chooses it from the text. {@link Radix#DECIMAL} is C's {@code strtol} in base 10, so
     * {@code 010} is ten and {@code 08} is eight. {@link Radix#HEX} and {@link Radix#OCTAL} are the
     * base 0 reading of {@code strtol} split in two: the caller chooses the base from the prefix it
     * sees, and this strips the prefix and reads the digits. It was written for
     * {@code FlavourAssembler}, whose {@code index} is a {@code uint} that {@code parser_parse()}
     * in {@code parser.c} reads with {@code strtoul} in base 0, but that assembler now uses the
     * five-argument form. Every caller in {@code src/main} passes {@link Radix#DECIMAL}:
     * {@code ArtifactAssembler} for the two figures of its {@code alloc:} range,
     * {@code ItemObjectAssembler} for the two figures of an object kind's {@code alloc:} range, the
     * base 10 reading of {@code grab_int_range} in {@code datafile.c}, and for a resistance figure,
     * {@code ShapeAssembler} for a resist element and an object modifier,
     * {@code ProjectionAssembler} for {@code denominator:}, {@code PlayerPropertyAssembler} for
     * {@code bindui}, {@code UIEntryAssembler} for {@code priority:}, {@code CurseAssembler} for
     * the figure of a resist element or an object modifier in {@code values:},
     * {@code EgoItemAssembler} for its {@code alloc:} range, the bracketed figures of
     * {@code values:} and {@code min-values:} and a numeric {@code item:} sval,
     * {@code ClassSpellBookAssembler} for its {@code alloc:} range, {@code PlayerRaceAssembler} for
     * a resist figure and {@code Effect2Assembler} for a numeric effect sub-type. No caller chooses
     * {@link Radix#HEX} or {@link Radix#OCTAL}, so those two arms are reached only from tests.
     *
     * <p>One leading {@code -} or {@code +} is stripped here ({@link #signFound(String)}) before
     * the prefix is looked for, so the prefix test is on the unsigned text; a caller that chooses
     * the radix from the raw text has to look past the sign as well. Empty text gives 0 and a lone
     * sign ends the load, as in the five-argument form.
     *
     * <p>By {@code radix}:
     * <ul>
     *   <li>{@link Radix#HEX}: the text must start with {@code 0x} or {@code 0X}, which is
     *       stripped, then hexadecimal digits are read. {@code 0x} and {@code 0xg} give 0, since
     *       the {@code 0} is the digit {@code strtol} reads.</li>
     *   <li>{@link Radix#OCTAL}: the text must start with {@code 0}, which is stripped, then octal
     *       digits are read. {@code 0} and {@code 08} give 0.</li>
     *   <li>{@link Radix#DECIMAL}: nothing is stripped and decimal digits are read. Text with no
     *       digit ({@code abc}, {@code x10}, and {@code +-5} once the first sign is stripped) throws, as
     *       {@code PARSE_ERROR_NOT_NUMBER} stops the load.</li>
     *   <li>{@link Radix#BINARY}: not a base C reads and nothing passes it. It takes the decimal
     *       checks and then reads binary digits.</li>
     * </ul>
     *
     * <p>HEX text with no {@code 0x} and OCTAL text with no leading {@code 0} throw. A literal
     * {@code strtol} in base 16 or 8 would read {@code 10} as 16 or 8, but base 0 would not, and the
     * caller chooses HEX or OCTAL only after seeing the prefix, so the text without one is a
     * programming error and not data.
     *
     * <p>Leading whitespace is skipped before the sign ({@link #cTrimFront(String)}), as
     * {@code strtol} skips it, so {@code " 5"} is 5. A sign followed by a space throws, and so does
     * text of nothing but whitespace, since neither has a digit to read.
     *
     * <p>The range is left to the caller: C refuses a figure outside 0 to 255 for an ego-item or
     * artifact {@code alloc:} ({@code PARSE_ERROR_OUT_OF_BOUNDS} in {@code obj-init.c}), and this
     * does not.
     *
     * <p>In {@link Radix#BINARY}, which is not a base C reads, text such as {@code 2} passes the decimal
     * check and then has no binary digit, so it gives 0 and does not throw.
     *
     * <p>Function parseIntString (with radix) coded before 261025, commented in full on 261107
     * (callers corrected 261107, whitespace and binary behaviour noted 261107, {@code CurseAssembler}
     * added to the callers 261211, four more callers added 261228; whitespace now skipped,
     * {@code ArtifactAssembler} added and the range note moved here from the removed fixed-base form
     * 261228).
     *
     * @param type     the kind of record being read, for the message ({@code "Artifact"})
     * @param string   the raw text from the parse record, not {@code null}
     * @param line     the line the record starts on, for the message
     * @param filename the file being read, for the message
     * @param token    the directive name, for the message
     * @param radix    the base to read in
     * @return the value, clamped to the range of an {@code int}
     * @throws DataFileParseException if the text has no prefix that {@code radix} needs, or has no
     *                                digit in decimal
     */
    public static int parseIntString(String type, String string, int line, String filename, String token, Radix radix) {
        String holder = string;
        
        if (string.isEmpty())
            return 0;

        string = cTrimFront(string);

        int sign = signFound(string);
        if (sign != 0) {
            string = string.substring(1);
            if (string.isEmpty()) {
                throw refuse(type + " beginning at line: " + line + " of file: " + filename
                        + " the " + token + " value consists solely of a sign: " + holder);
            }
        }
        
        String stripped;
        
        switch (radix) {
            case HEX:
                if (string.startsWith("0x") || string.startsWith("0X"))
                    string = string.substring(2);
                else {
                    throw refuse(type + " beginning at line: " + line + " of file: " + filename
                            + " has an illegal hex token " + token + " value: " + holder);
                }
                stripped = stripStart(string, Radix.HEX);
                if (stripped.isEmpty())
                    return 0;
                break;
            case OCTAL:
                if (string.startsWith("0"))
                    string = string.substring(1);
                else {
                    throw refuse(type + " beginning at line: " + line + " of file: " + filename
                            + " has an illegal octal token " + token + " value: " + holder);
                }
                stripped = stripStart(string, Radix.OCTAL);
                if (stripped.isEmpty())
                    return 0;
                break;
            // DECIMAL, and BINARY too: BINARY takes the decimal check here, and parseString then
            // reads binary digits, so "2" gives 0 and does not throw.
            default:
                stripped = stripStart(string, Radix.DECIMAL);
                if (stripped.isEmpty()) {
                    throw refuse(type + " beginning at line: " + line + " of file: " + filename
                            + " has an illegal decimal token " + token + " value: " + holder);
                }
        }

        return parseString(stripped, sign < 0, radix);
    }
    
    /**
     * Build the number from the leading digits of {@code string} in {@code radix}. Reading stops
     * at the first character that is not a digit of that base, as {@code strtol} stops, so in octal
     * {@code 08} is 0, {@code 019} is 1 and {@code 017} is 15, in hexadecimal {@code 1g} is 1 and
     * in decimal {@code 12abc} is 12. The sign is applied first and the result is then clamped to
     * the range of an {@code int}, the accepted deviation from C's wrap to 32 bits (see the class
     * block). Digits are gathered with {@code BigInteger}, so a figure of any length is read before
     * it is clamped.
     *
     * <p>The callers have already refused text with no digit, so an empty run here is a consumed
     * prefix with nothing readable after it, and it gives 0, the {@code 0} that {@code strtol}
     * reads. It comes from the five-argument form, whose {@code getRadix} passes {@code ""} or
     * {@code "g"} on for {@code 0x} and {@code 0xg}, and from the {@link Radix#BINARY} arm of the
     * {@link Radix} form, which passes on decimal digits that may hold no binary one. Nothing here
     * throws: {@code stripStart} keeps only digits of the base and at least one is there, so
     * {@code BigInteger} always accepts them.
     *
     * <p>Function parseString coded on 261022, commented in full on 261025 (empty run described
     * 261211, message parameters removed 261211).
     *
     * @param string     the text with any leading sign and prefix already removed
     * @param foundMinus whether a leading {@code -} was removed
     * @param radix      the base to build the number in
     * @return the value, clamped to the range of an {@code int}
     */
    private static int parseString(String string, boolean foundMinus, Radix radix) {
        String stripped = stripStart(string, radix);

        if (stripped.isEmpty())
            return 0;

        int radixBase = radix.base();

        BigInteger bigValue = new BigInteger(stripped, radixBase);
        bigValue = foundMinus ? bigValue.negate() : bigValue;
        // Accepted deviation (class block): clamp to an int where C keeps the low 32 bits.
        bigValue = bigValue.min(BigInteger.valueOf(Integer.MAX_VALUE));
        bigValue = bigValue.max(BigInteger.valueOf(Integer.MIN_VALUE));
        return bigValue.intValue();
    }

    /**
     * Whether the raw text of a {@code uint} field starts with {@code -}: the second half of the
     * test in {@code parser.c}, function {@code parser_parse()}, which ends the load with
     * {@code PARSE_ERROR_NOT_NUMBER} when {@code strtoul} reads no digits <em>or</em> the token's
     * first character is {@code -}. Only the first character is looked at, as C's
     * {@code *tok == '-'} does, so {@code -0} counts although its value is 0, which is why the
     * callers test the text and not the number {@link #parseIntString} gives back.
     *
     * <p>Empty text, an absent optional field, gives {@code false}: C never reaches the test then,
     * and its {@code '\0'} would not match anyway. Text with a leading space is not looked past,
     * also as in C, though the lexer never produces one.
     *
     * <p>Function minusFound coded on 261023, commented in full on 261023.
     *
     * @param string the raw text from the parse record, not {@code null}
     * @return {@code true} if the first character is {@code -}
     */
    public static boolean minusFound(String string) {
        if (string.isEmpty())
            return false;

        return signFound(string) < 0;
    }
    
    /**
     * The sign at the front of the raw text, looking at the first character only. C's {@code strtol}
     * and {@code strtoul} take one optional {@code -} or {@code +} before the digits, and
     * {@code parser_parse()} in {@code parser.c} tests {@code *tok == '-'} on the {@code uint}
     * fields; this is the same first-character look, shared by {@code getRadix} (for the
     * five-argument {@link #parseIntString} and {@link #isTrue(String)}), the
     * {@link Radix} form of {@link #parseIntString}, {@link #minusFound(String)},
     * {@link #nonDigitFound(String)} and {@link #isTextNumber(String)}.
     * {@code PlayerPropertyAssembler}, {@code ProjectionAssembler} and {@code UIEntryAssembler}
     * call it directly as well.
     *
     * <p>Empty text gives 0, as does any first character that is not a sign. Nothing past the first
     * character is looked at, so {@code --5} is -1 and {@code +-5} is 1; the second sign is left for
     * the digit reader to refuse, as {@code strtol} refuses it.
     *
     * <p>Function signFound coded on 261024, commented in full on 261024 (callers listed 261211,
     * {@code getRadix} named in place of {@code isTrue} 261211, {@code ClassEquipAssembler} and
     * the removed functions dropped 261228).
     *
     * @param string the raw text from the parse record, not {@code null}
     * @return -1 if the first character is {@code -}, 1 if it is {@code +}, otherwise 0
     */
    public static int signFound(String string) {
        if (string.isEmpty())
            return 0;

        if (string.charAt(0) == '-')
            return -1;
        
        if (string.charAt(0) == '+')
            return 1;
        
        return 0;
    }
    
    /**
     * Whether the text is anything other than an optional sign followed by digits: the Java form of
     * the {@code *tc != ']'} test in {@code datafile.c}, function {@code find_value_arg()}. C reads
     * the figure inside the brackets of an ego-item {@code values:} or {@code min-values:} entry
     * with {@code strtol} in base 10 and refuses the entry if the next character is not the closing
     * bracket, so {@code [5x]} and {@code [-]} fail where {@link #parseIntString} on its own would
     * give 5 and 0. The caller hands over the text between the brackets.
     *
     * <p>Empty text gives {@code false}: C's {@code strtol} reads nothing from {@code []}, stops on
     * the {@code ]} and accepts it as 0, and {@link #parseIntString} gives 0 for empty text. A lone
     * sign gives {@code true}, since C stops on the sign and refuses.
     * One leading {@code -} or {@code +} is skipped before the digits are checked, so {@code +-5}
     * is {@code true}. Whitespace anywhere gives {@code true}, where C's {@code strtol} would skip
     * leading whitespace; the lexer never produces any.
     *
     * <p>Range is not checked here: C also refuses a figure at {@code INT_MIN} or {@code INT_MAX},
     * which the caller tests on the value {@link #parseIntString} gives back.
     *
     * <p>What follows the sign is judged by {@link #onlyDigits(String)}, so only the base 10 digits
     * count. {@code EgoItemAssembler} and {@code ItemObjectAssembler} call it, each for a bracketed
     * figure.
     *
     * <p>Function nonDigitFound coded on 261024, commented in full on 261107 (callers corrected
     * 261107, third caller added 261211 and dropped 261228, as it no longer calls this;
     * base 10 only 261228).
     *
     * @param string the text between the brackets, not {@code null}
     * @return {@code true} if the entry would be refused for what follows the optional sign
     */
    public static boolean nonDigitFound(String string) {
        if (string.isEmpty())
            return false;
        
        if (signFound(string) != 0) string = string.substring(1);

        return !onlyDigits(string);
    }
    
    /**
     * Whether the text is one or more decimal digits and nothing else, with no sign. There is no C
     * function behind it: it is a plain test for a caller that wants to refuse a sign as well as
     * trailing text, where {@link #nonDigitFound(String)} allows one sign. Empty text gives
     * {@code false}.
     *
     * <p>{@code EffectAssembler} and {@code Effect2Assembler} use it to tell a number from a name
     * in an effect sub-type, and {@code EgoItemAssembler} to tell a numeric {@code item:} sval from
     * a name. {@code PlayerPropertyAssembler} (the {@code bindui} figure),
     * {@code ProjectionAssembler} (the {@code denominator:} figure) and {@code UIEntryAssembler} (the
     * {@code priority:} figure) call it as well.
     *
     * <p>Function onlyDigits coded on 261024, commented in full on 261107 (callers listed 261107,
     * {@code Effect2Assembler} added 261211, callers corrected 261228).
     *
     * @param string the raw text from the parse record, not {@code null}
     * @return {@code true} if every character is {@code 0} to {@code 9} and there is at least one
     */
    public static boolean onlyDigits(String string) {
        if (string.isEmpty())
            return false;
        
        for (char c : string.toCharArray()) {
            if (!isDigit(c, Radix.DECIMAL))
                return false;
        }
        
        return true;
    }
    
    /**
     * The leading digits of {@code string} in {@code radix}, up to the first character that is not
     * one ({@code isDigit}): the run {@code strtol} would read. Empty if the text does not start
     * with a digit. So {@code 08} gives {@code 0} in octal and {@code 08} in decimal, and {@code 8}
     * in octal gives the empty string.
     *
     * <p>Function stripStart coded before 261025, commented in full on 261025 (one loop for every
     * base in place of a method for each, examples added 261228).
     *
     * @param string the text with any sign and prefix already removed
     * @param radix  the base whose digits are kept
     * @return the leading digits, possibly empty
     */
    private static String stripStart(String string, Radix radix) {
        StringBuilder builder = new StringBuilder();
        for (char ch : string.toCharArray()) {
            if (isDigit(ch, radix))
                builder.append(ch);
            else
                break;
        }

        return builder.toString();
    }

    /**
     * Whether the text holds nothing but spaces and tabs, the port of C's {@code contains_only_spaces}
     * ({@code z-util.c}), which {@code strspn}s over {@code " \t"} and tests that the next character is
     * the terminator. The empty text counts, as it does in C, and no other whitespace does: a newline,
     * carriage return, vertical tab or form feed makes the answer {@code false}.
     *
     * <p>{@code MonsterAssembler.assemble} uses it to turn a {@code message-vis:}, {@code message-invis:}
     * or {@code message-miss:} text of only spaces and tabs into {@code ""}, as C's
     * {@code add_alternate_spell_message} does. A {@code null} argument throws a
     * {@link NullPointerException}; C does not accept {@code NULL} here either, and the caller tests for
     * it first.
     *
     * <p>Function onlySpaceAndTab coded before 261026, commented in full on 261026.
     *
     * @param string the text to test, not {@code null}
     * @return {@code true} if every character is a space or a tab, or the text is empty
     */
    public static boolean onlySpaceAndTab(String string) {
        if (string.isEmpty())
            return true;
        
        for (char c : string.toCharArray()) {
            if (c != ' ' && c != '\t')
                return false;
        }
        
        return true;
    }

    /**
     * The text with its leading C whitespace ({@code isCWhiteSpace}) removed and the rear left
     * alone, which is the skip {@code strtol} makes before the sign. Text of nothing but C
     * whitespace, and empty text, gives {@code ""}. The {@link Radix} form of {@code parseIntString},
     * {@link #isTextNumber(String)} and {@code UIEntryAssembler} (on the {@code priority:} figure)
     * use it, and so does {@code getRadix}, for the five-argument {@code parseIntString} and
     * {@link #isTrue(String)}.
     *
     * <p>{@code null} is passed through and not refused. {@code getRadix} relies on that: it then
     * throws the {@link NullPointerException} that {@code isTrue} answers as not a number.
     *
     * <p>Function cTrimFront coded before 261028, commented in full on 261107 (callers listed 261107,
     * callers corrected 261211 and 261228, {@code null} described 261228).
     *
     * @param string the text to trim, or {@code null}
     * @return the trimmed text, or {@code null} if {@code string} is {@code null}
     */
    public static String cTrimFront(String string) {
        if (string == null) return null;

        while (!string.isEmpty()) {
            if (isCWhiteSpace(string.charAt(0)))
                string = string.substring(1);
            else
                break;
        }

        return string;
    }
    
    /**
     * Whether one character is C whitespace: the six that {@code isspace} accepts in the C locale
     * (space, tab, form feed, newline, carriage return and vertical tab, written {@code '\013'}).
     * It is the one place the set is written, and {@link #cTrimFront(String)} is its one caller.
     *
     * <p>Function isCWhiteSpace coded on 261211, commented in full on 261211 (callers corrected
     * 261228).
     *
     * @param ch the character to test
     * @return {@code true} if {@code ch} is C whitespace
     */
    private static boolean isCWhiteSpace(char ch) {
        return ch ==  ' ' || ch == '\t' || ch == '\f' ||
               ch == '\n' || ch == '\r' || ch == '\013';
    }
    
    /**
     * Reads the display glyph of a {@code graphics:} line as C reads a {@code PARSE_T_CHAR} field:
     * the glyph is exactly one character, and it is kept whole. In C that is
     * {@code text_mbstowcs(&v->u.cval, tok, 1)} in {@code parser_parse()} ({@code parser.c}), a
     * {@code wchar_t} that the {@code graphics:} callbacks in {@code obj-init.c} store in
     * {@code d_char}. Java cannot hold a code point above {@code U+FFFF} in a {@code char}, so the
     * answer is split: a code point in the basic plane comes back as {@code glyphChar}
     * with {@code wideGlyphChar} 0, and a supplementary code point comes back as
     * {@code wideGlyphChar} with {@code glyphChar} {@code '\0'}. A caller tests {@code wideGlyphChar}
     * for 0 to know which half holds the glyph, as {@code ArtifactAssembler} does.
     *
     * <p>Text of more than one code point is refused, with {@code null}. C's {@code parser_parse()}
     * skips one code point with {@code utf8_fskip} and, if anything but a {@code :} follows, fails
     * the line with {@code PARSE_ERROR_FIELD_TOO_LONG}, so {@code "ab"} never reaches a callback.
     * The text given here is the glyph token alone, with no {@code :} after it, so every code point
     * past the first is "too long". A letter with a combining mark after it ({@code "e"} then
     * {@code U+0301}) is two code points in both languages and is refused in both. The count is
     * of code points and not {@code char}s, so one supplementary glyph is accepted.
     *
     * <p>{@code null} and empty text give {@code null} as well. C has no such case: an empty
     * character field is a missing field, which {@code parser_parse()} refuses
     * ({@code PARSE_ERROR_MISSING_FIELD}) before any callback runs. All three refusals reach the
     * caller as the same {@code null}, which it turns into a fatal error.
     *
     * <p>Function parseADCGlyph coded before 261107, commented in full on 261107 (rewritten the same
     * day to say that more than one code point is refused, not ignored).
     *
     * @param glyph the glyph text from the parse record, or {@code null}
     * @return the one code point of {@code glyph}, split as above, or {@code null} if {@code glyph}
     * is {@code null}, empty, or longer than one code point
     */
    public static GlyphCharacter parseADCGlyph(String glyph) {
        if (glyph == null || glyph.isEmpty()) return null;
        int noWideChars = glyph.codePointCount(0, glyph.length());
        if (noWideChars > 1) return null;
        int wideChar = glyph.codePointAt(0);
        if (Character.isSupplementaryCodePoint(wideChar)) {
            return new GlyphCharacter('\0', wideChar);
        } else {
            return new GlyphCharacter(glyph.charAt(0), 0);
        }
    }

    /**
     * Reads one flag figure from a data file, the kind of field C stores as a bool, and says whether
     * it is non-zero. C has no function of this name: the model is {@code parse_act_aim} in
     * {@code obj-init.c}, which takes
     * {@code parser_getuint(p, "aim")} and stores {@code val ? true : false}, and the number itself
     * is read in {@code parser_parse()} ({@code parser.c}) with {@code strtoul(tok, &z, 0)}. This
     * method reproduces that read and that test together, with the same base 0 rules as the other
     * readers here:
     *
     * <ul>
     *   <li>leading C whitespace is skipped (by {@code getRadix}, which also takes the sign and
     *   chooses the base, as it does for the five-argument {@link #parseIntString});</li>
     *   <li>an optional {@code +} or {@code -} comes next, and the sign never changes the answer,
     *   since only zero or non-zero is asked: {@code "-5"} and {@code "+5"} are {@code true};</li>
     *   <li>{@code 0x} or {@code 0X} selects base 16, any other leading {@code 0} selects base 8,
     *   and anything else is base 10, so {@code "01"}, {@code "07"} and {@code "012"} are
     *   {@code true} and {@code "00"} is {@code false};</li>
     *   <li>reading stops at the first character that is not a digit of the base, and anything
     *   after it is ignored, so {@code "5abc"} is {@code true} and {@code "08"} is {@code false}
     *   (the {@code 0} is read, the {@code 8} is not an octal digit).</li>
     * </ul>
     *
     * <p>{@code Optional.empty()} stands for C's {@code PARSE_ERROR_NOT_NUMBER}, which
     * {@code parser_parse()} raises only when {@code strtoul} read no characters at all
     * ({@code z == tok}). That is the empty text, text of only whitespace, a sign with no digits
     * ({@code "-"}, {@code "- 5"}, {@code "--5"}) and text that starts with a non-digit
     * ({@code "abc"}). A prefix with nothing readable after it is not a failure: {@code "0x"},
     * {@code "0xg"} and {@code "08"} read the leading {@code 0} as the value zero, so they are
     * {@code false}, as in C. A {@code null} argument also gives empty; C has no such case.
     *
     * <p>C's refusal of a leading {@code -} on an unsigned field ({@code *tok == '-'} in
     * {@code parser_parse()}) is not made here: it tests the raw token before whitespace is skipped,
     * so the caller has to make it. This method answers {@code true} for {@code "-5"}.
     *
     * <p>Accepted deviation (261027, numbers outside the {@code int} range): C reads a 64-bit
     * {@code strtoul} result and stores it in a 32-bit {@code uval}, which wraps ({@code 4294967296}
     * is zero in C and {@code 2147483648} is non-zero). Here a figure that does not fit in an
     * {@code int} makes {@code Integer.parseInt} throw, and the answer is empty. Do not flag.
     *
     * <p>Callers: {@code SummonAssembler}
     * ({@code uniques:}), {@code BlowMethodAssembler} ({@code cut:}, {@code stun:}, {@code miss:},
     * {@code phys:}), {@code ChestTrapAssembler} ({@code destroy:}, {@code magic:}),
     * {@code ObjectProperty2Assembler} and {@code PlayerPropertyAssembler} (the {@code bindui:} aux
     * figure) and {@code PlayerTimedAssembler} (the {@code flag-synonym:} exactness).
     * {@code ParseUtilsIsTrueTest} pins the readings above. {@code RoomAssembler} does not call it:
     * C compares {@code pit:} with 1, not with 0, so it uses {@link #parseIntString} instead.
     *
     * <p>Function isTrue coded before 261107, commented in full on 261107 (opening and caller list
     * corrected 261107; {@code ActivationAssembler} dropped from the callers 261208, as it reads
     * {@code aim:} through {@link #parseIntString} now; body comments added 261211; whitespace
     * skip credited to {@code getRadix} 261211).
     *
     * @param string the figure as it appears in the data file, or {@code null}
     * @return {@code Optional.of(true)} if the figure reads as a non-zero number,
     * {@code Optional.of(false)} if it reads as zero, and {@code Optional.empty()} if C would
     * report it as not a number
     */
    public static Optional<Boolean> isTrue(String string) {
        try {
            Optional<MinusAndRadix> minusAndRadix = getRadix("", string, 0, "", "", false);
            if (minusAndRadix.isEmpty()) return Optional.empty();
            
            int radixValue = minusAndRadix.get().radix().base();
            String stripped = stripStart(minusAndRadix.get().result(), minusAndRadix.get().radix());
            if (stripped.isEmpty()) return Optional.of(false);
            
            // Throws NumberFormatException only for digits that do not fit in an int (the accepted
            // deviation above): getRadix has refused text with no digit, and an empty run after a
            // prefix has answered false. The catch below turns it into empty, and also the
            // NullPointerException that getRadix raises for a null argument.
            int value = Integer.parseInt(stripped, radixValue);

            return Optional.of(value != 0);
        } catch (NumberFormatException | NullPointerException e) {
            return Optional.empty();
        }
    }
    
    /**
     * Reads an sval as C's {@code lookup_sval} ({@code obj-util.c}) does, and says whether it is a
     * number. C runs {@code strtoul} in base 10. If it reads any digits, the text is a number only
     * when nothing but spaces and tabs follow them and the value is below {@code INT_MAX}; anything
     * else with digits is refused outright, and C does not try the text as a name. If it reads no
     * digits, the text is a name.
     *
     * <p>The same rules here:
     * <ul>
     *   <li>the whitespace that {@code strtoul} skips before the digits, which is all of C's
     *   {@code isspace} (space, tab, newline, vertical tab, form feed, carriage return;
     *   {@link #cTrimFront(String)}), is skipped, and only spaces and tabs are allowed after them,
     *   as {@code contains_only_spaces} allows ({@code " 99\t"} and {@code "\n99"} are 99,
     *   {@code "99\n"} is not a number);</li>
     *   <li>one {@code +} or {@code -} may come first. {@code strtoul} negates in unsigned 64-bit
     *   arithmetic, so a minus on an ordinary figure wraps past {@code INT_MAX}: {@code "-0"} is 0,
     *   while {@code "-1"} and {@code "-5"} are not numbers. A magnitude close to 2^64 wraps back
     *   below it, as in C: {@code "-18446744073709551615"} is 1;</li>
     *   <li>a second sign ({@code "+-5"}), a letter or other text after the digits
     *   ({@code "12abc"}, {@code "0x10"}, {@code "99 x"}), a bare sign, and a value of
     *   {@code 2147483647} or more are not numbers. A magnitude of 2^64 or more is
     *   {@code ULONG_MAX} to {@code strtoul}, whatever the sign, so it is not a number either.</li>
     * </ul>
     *
     * <p>The result is never negative when the text is a number, so -1 is free to mean "not a
     * number". The caller then decides what a non-number means: {@code ObjectRegistry} matches it
     * against kind names, {@code ArtifactAssembler} makes a dummy kind if none matches, and
     * {@code FlavourKindAssembler} gives a {@code fixed:} flavour the sval 255. All three call this
     * one method, so they cannot disagree about which text is a number.
     * {@code ParseUtilsTextNumberTest} pins the readings above.
     *
     * <p>{@code MessageType.lookupByName} calls it too, for a message type rather than an sval. C's
     * {@code message_lookup_by_name} ({@code message.c}) reads a number the same way, but stops at
     * {@code MSG_MAX} rather than {@code INT_MAX}; {@code MessageType} applies that lower limit
     * itself, and matches a non-number against the message names.
     *
     * <p>Function isTextNumber coded on 261121, commented in full on 261121 (leading whitespace
     * widened to C's set 261211, body comments added 261211, {@code MessageType} added to the callers
     * 261227, {@code FlavourKindAssembler} added 261228).
     *
     * @param text the sval or message type as it appears in the data file
     * @return the number, from 0 to {@code INT_MAX - 1}, or -1 if C does not read the text as one
     */
    public static int isTextNumber(String text) {
        boolean isNumber = true;
        String sValCheck = text;
        sValCheck = ParseUtils.cTrimFront(sValCheck);
        int sign = ParseUtils.signFound(sValCheck);
        if (sign != 0)
            sValCheck = sValCheck.substring(1);
        // A second sign leaves strtoul no digit to read, so the text is not a number.
        if (ParseUtils.signFound(sValCheck) != 0)
            isNumber = false;
        StringBuilder numberString = new StringBuilder();
        while (!sValCheck.isEmpty() && isDigit(sValCheck.charAt(0), Radix.DECIMAL)) {
            numberString.append(sValCheck.charAt(0));
            sValCheck = sValCheck.substring(1);
        }
        BigInteger r = null;
        try {
            BigInteger number = new BigInteger(numberString.toString());
            BigInteger two64 = BigInteger.ONE.shiftLeft(64);
            if (number.compareTo(two64) >= 0)
                r = two64.subtract(BigInteger.ONE);        // ERANGE: strtoul gives ULONG_MAX, whatever the sign
            else if (sign < 0)
                r = two64.subtract(number).mod(two64);     // unsigned negation, as strtoul does
            else
                r = number;

            // contains_only_spaces(pe) && r < INT_MAX
            if (!onlySpaceAndTab(sValCheck) || r.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) >= 0)
                isNumber = false;
        } catch (NumberFormatException e) {
            isNumber = false;
        }

        return isNumber ? r.intValueExact() : -1;
    }

    /**
     * Whether a flag word is one that {@link #grabElementFlag(Map, String)} would accept, without
     * setting anything: the text after the first underscore names a real element, and the text before
     * it is a leading part of {@code IGNORE} or {@code HATES}. So {@code IGNORE_FIRE},
     * {@code HATES_HOLY_ORB} and {@code IGN_FIRE} give {@code true}, while {@code IGNORE_fire},
     * {@code IGNORE_ELEM_FIRE}, {@code IGNORE_NONE}, {@code RESIST_FIRE} and a word with no
     * underscore give {@code false}.
     *
     * <p>C has no separate test: {@code grab_element_flag} ({@code obj-init.c}) sets the flag and
     * answers in one call. {@code EgoItemAssembler} asks first, because it checks a word against the
     * object, kind and element flags before applying any of them.
     *
     * <p>Function isElementNoSentinel coded before 261224, commented in full on 261224.
     *
     * @param flag the flag word, such as {@code IGNORE_ACID}
     * @return {@code true} if the word names a real element and a known {@code IGNORE} or
     *         {@code HATES} prefix
     */
    public static boolean isElementNoSentinel(String flag) {
        ElementBreakdown elementBreakdown = getElementBreakdown(flag);

        return elementBreakdown.flag() != null;
    }

    /**
     * Reads a flag word such as {@code IGNORE_ACID} or {@code HATES_FIRE} and sets that flag on the
     * element it names. The port of {@code grab_element_flag} in {@code obj-init.c}. The word is cut
     * at its first underscore; a word with none gives {@code false}.
     *
     * <p>The text after the underscore must be an element name exactly as C spells it, and it keeps
     * any underscore of its own ({@code HATES_HOLY_ORB} is the holy orb). It is looked up bare with
     * {@link ElementEnum#lookupStrictNoSentinel}, which matches as C's {@code streq} search of
     * {@code element_names} does, so {@code IGNORE_fire}, {@code IGNORE_ELEM_FIRE},
     * {@code IGNORE_NONE} and {@code HATES_MAX} all give {@code false}, as they do in C.
     *
     * <p>The text before the underscore is not compared whole. C calls {@code strncmp} with the
     * length of that text, so it only has to be a leading part of {@code IGNORE} or {@code HATES}:
     * {@code IGN_FIRE} and {@code H_FIRE} are accepted. Text longer than the word
     * ({@code IGNORED_FIRE}) or that begins neither ({@code RESIST_FIRE}) gives {@code false}.
     * {@code IGNORE} is tried first and ends the search, as in C. That matters for one word only:
     * {@code _FIRE}, whose empty prefix begins both, sets ignore and not hates.
     *
     * <p>C writes into a fixed array with one slot per element. Here the element's slot is created in
     * {@code eInfo} the first time the element is named. A repeated word finds the flag already set
     * and still gives {@code true}. Nothing is added to {@code eInfo} for a word that gives
     * {@code false}.
     *
     * <p>Function grabElementFlag coded before 261105, commented in full on 261224 (rewritten for the
     * strict lookup).
     *
     * @param eInfo the per-element flags to update, keyed by element; a slot is created for an
     *              element on its first flag
     * @param flag  the flag word, such as {@code IGNORE_ACID} or {@code HATES_HOLY_ORB}
     * @return {@code true} if the word named an element and a known {@code IGNORE} or {@code HATES}
     *         prefix, and the flag is now on; {@code false} if it was not such a word
     */
    public static boolean grabElementFlag(Map<ElementEnum, ElementInfo> eInfo, String flag) {
        ElementBreakdown elementBreakdown = getElementBreakdown(flag);

        ElementEnum element = elementBreakdown.element();

        boolean ignore = elementBreakdown.flag() == ElementInfoEnum.EL_INFO_IGNORE;
        boolean hates = elementBreakdown.flag() == ElementInfoEnum.EL_INFO_HATES;

        if (ignore || hates) {
            if (ignore) {
                eInfo.computeIfAbsent(element, k -> new ElementInfo()).on(ElementInfoEnum.EL_INFO_IGNORE);
                return true;
            }

            eInfo.computeIfAbsent(element, k -> new ElementInfo()).on(ElementInfoEnum.EL_INFO_HATES);
            return true;
        }

        return false;
    }

    /**
     * Turns off the flag that {@link #grabElementFlag(Map, String)} would turn on for the same word.
     * The word is read in the same way: cut at the first underscore, the element matched exactly,
     * the prefix a leading part of {@code IGNORE} or {@code HATES}, and {@code IGNORE} tried first.
     *
     * <p>An element with no slot in {@code eInfo} has no flag to turn off, so the answer is
     * {@code false} and no slot is created. An element with a slot gives {@code true} whether or not
     * the flag was on, and the slot stays even if no flag is left in it.
     *
     * <p>This is not a port of a C function, and nothing in {@code src/main} calls it yet.
     *
     * <p>Function dropElementFlag coded before 261224, commented in full on 261224.
     *
     * @param eInfo the per-element flags to update, keyed by element
     * @param flag  the flag word, such as {@code IGNORE_ACID} or {@code HATES_HOLY_ORB}
     * @return {@code true} if the word was an element flag and its element has a slot, so that the
     *         flag is now off; {@code false} otherwise
     */
    public static boolean dropElementFlag(Map<ElementEnum, ElementInfo> eInfo, String flag) {
        ElementBreakdown elementBreakdown = getElementBreakdown(flag);

        if (elementBreakdown.flag() != null) {
            if (!eInfo.containsKey(elementBreakdown.element()))
                return false;

            if (elementBreakdown.flag() == ElementInfoEnum.EL_INFO_IGNORE) {
                eInfo.get(elementBreakdown.element()).getFlags().off(ElementInfoEnum.EL_INFO_IGNORE);
            }

            if (elementBreakdown.flag() == ElementInfoEnum.EL_INFO_HATES) {
                eInfo.get(elementBreakdown.element()).getFlags().off(ElementInfoEnum.EL_INFO_HATES);
            }

            return true;
        }

        return false;
    }

    /**
     * Whether one character is a digit of {@code radix}: {@code 0} and {@code 1} for
     * {@link Radix#BINARY}, {@code 0} to {@code 7} for {@link Radix#OCTAL}, {@code 0} to {@code 9}
     * for {@link Radix#DECIMAL}, and those with {@code a} to {@code f} in either case for
     * {@link Radix#HEX}. It is the one place the digits are written, for {@code getRadix},
     * {@code stripStart}, {@link #onlyDigits(String)} and
     * {@link #isTextNumber(String)}.
     *
     * <p>Only ASCII digits count, as in C's {@code strtol} and {@code strtoul}.
     * {@link Character#digit(char, int)} would not do in its place, because it also accepts the
     * digits of other scripts, such as the Arabic-Indic five ({@code U+0665}).
     *
     * <p>Function isDigit coded on 261228, commented in full on 261228.
     *
     * @param ch    the character to test
     * @param radix the base whose digits count
     * @return {@code true} if {@code ch} is a digit of that base
     */
    private static boolean isDigit(char ch, Radix radix) {
        switch (radix) {
            case DECIMAL -> {
                return ch >= '0' && ch <= '9';
            }
            case OCTAL -> {
                return ch >= '0' && ch <= '7';
            }
            case HEX -> {
                return (ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'F') || (ch >= 'a' && ch <= 'f');
            }
            case BINARY -> {
                return (ch == '0' || ch == '1');
            }
        }
        return false;
    }

    /**
     * Logs a fatal message and hands back the exception that carries it, for the caller to throw. It
     * returns the exception and does not throw it, so that {@code throw refuse(...)} shows the
     * compiler that the method ends there.
     *
     * <p>It stands where C returns {@code PARSE_ERROR_NOT_NUMBER} from {@code parser_parse()} in
     * {@code parser.c}, which ends the load. The caller builds the whole message, which names the kind
     * of record, the line, the file and the directive.
     *
     * <p>Function refuse coded on 261228, commented in full on 261228.
     *
     * @param message what was wrong with the figure and where
     * @return the exception to throw
     */
    private static DataFileParseException refuse(String message) {
        logger.fatal(message);
        return new DataFileParseException(message);
    }

    /**
     * Takes a flag word such as {@code IGNORE_ACID} apart into the element it names and the flag it
     * asks for, without setting anything. It is the reading half of {@code grab_element_flag} in
     * {@code obj-init.c}, shared by {@link #isElementNoSentinel(String)},
     * {@link #grabElementFlag(Map, String)} and {@link #dropElementFlag(Map, String)}, so the three
     * cannot disagree about which words count.
     *
     * <p>The word is cut at its first underscore. The text after it must be a real element name exactly
     * as C spells it, and the text before it a leading part of {@code IGNORE} or {@code HATES}, tried
     * in that order. {@code HATES_HOLY_ORB} gives the holy orb and hates, {@code IGN_FIRE} gives fire
     * and ignore, and {@code _FIRE}, whose empty front begins both words, gives ignore as in C.
     *
     * <p>A word that is not an element flag comes back with a {@code null} flag, which is the one thing
     * the callers test. That covers a word with no underscore, an unknown element
     * ({@code IGNORE_FOO}) and an unknown front ({@code RESIST_FIRE}).
     *
     * <p>Function getElementBreakdown coded on 261228, commented in full on 261228.
     *
     * @param flag the flag word, not {@code null}
     * @return the element and flag the word names, with a {@code null} flag if it is not an element
     *         flag
     */
    private static ElementBreakdown getElementBreakdown(String flag) {
        if (!flag.contains("_")) return new ElementBreakdown(null, ElementEnum.ELEM_NONE);

        int underscorePosition = flag.indexOf("_");
        String token = flag.substring(0, underscorePosition);
        String name = flag.substring(underscorePosition + 1);

        ElementEnum ele = ElementEnum.lookupStrictNoSentinel(name);
        if (ele == null) {
            return new ElementBreakdown(null, ElementEnum.ELEM_NONE);
        }

        ElementInfoEnum hatesIgnores = null;

        // Not back to front: C's strncmp compares only as many characters as the file's text has, so
        // the token need only be a leading part of the word, and IGN_FIRE is accepted. IGNORE is
        // tried first below, as in C, which decides _FIRE, whose empty token begins both words.
        if ("IGNORE".startsWith(token)) {
            hatesIgnores = ElementInfoEnum.EL_INFO_IGNORE;
        } else if ("HATES".startsWith(token)) {
            hatesIgnores = ElementInfoEnum.EL_INFO_HATES;
        }

        return new ElementBreakdown(hatesIgnores, ele);
    }

    /**
     * The bases the readers work in. {@code strtol} base 0 chooses between {@link #HEX},
     * {@link #OCTAL} and {@link #DECIMAL}; {@link #BINARY} is not a base C reads and is here for
     * the {@code parseIntString} that takes a {@code Radix}, which gives it the decimal checks and then
     * reads binary digits. Nothing in {@code src/main} passes it.
     *
     * <p>Each constant carries its base as a number ({@link #base()}), so the mapping from a
     * {@code Radix} to 2, 8, 10 or 16 is written once, here, for {@code parseString} and
     * {@link ParseUtils#isTrue(String)} to hand to {@code BigInteger} and
     * {@link Integer#parseInt(String, int)}.
     *
     * <p>Enum Radix coded before 261025, commented in full on 261107 (BINARY's reach corrected
     * 261107 and 261228, the base carried by each constant 261211).
     */
    public enum Radix {
        /**
         * Base 2. Not a base C reads; the readers give it the decimal checks and then read binary
         * digits ({@code stripStart}), and nothing in {@code src/main} passes it.
         *
         * <p>Enum constant BINARY coded before 261025, commented in full on 261211 (digit reader
         * renamed 261228).
         */
        BINARY (2),
        /**
         * Base 8: what {@code strtol} base 0 chooses for text with a leading {@code 0}. Only
         * tests pass it to the {@link Radix} overload.
         *
         * <p>Enum constant OCTAL coded before 261025, commented in full on 261211 (removed fixed-base
         * form dropped 261228).
         */
        OCTAL (8),
        /**
         * Base 10: what {@code strtol} base 0 chooses for anything else, and the base of
         * every caller that passes a {@link Radix} in {@code src/main}.
         *
         * <p>Enum constant DECIMAL coded before 261025, commented in full on 261211 (removed fixed-base
         * form dropped 261228).
         */
        DECIMAL (10),
        /**
         * Base 16: what {@code strtol} base 0 chooses for text with a {@code 0x} or {@code 0X}
         * prefix. Only tests pass it to the {@link Radix} overload.
         *
         * <p>Enum constant HEX coded before 261025, commented in full on 261211.
         */
        HEX (16);

        /**
         * The base as a number: 2, 8, 10 or 16.
         *
         * <p>Field base coded on 261211, commented in full on 261211.
         */
        private final int base;

        /**
         * Gives the constant its base as a number.
         *
         * <p>Function Radix coded on 261211, commented in full on 261211.
         *
         * @param base the base as a number
         */
        Radix(int base) {
            this.base = base;
        }

        /**
         * The base as a number, the form {@code BigInteger} and {@link Integer#parseInt(String, int)}
         * take.
         *
         * <p>Function base coded on 261211, commented in full on 261211.
         *
         * @return 2, 8, 10 or 16
         */
        public int base() {
            return base;
        }
    }

    /**
     * One display glyph, split because Java's {@code char} cannot hold every code point that C's
     * {@code wchar_t} does. Exactly one half is meaningful: a glyph in the basic plane is in
     * {@code glyphChar} with {@code wideGlyphChar} 0, and a supplementary-plane glyph is in
     * {@code wideGlyphChar} with {@code glyphChar} {@code '\0'}. The port of the {@code wchar_t}
     * that C's {@code PARSE_T_CHAR} field holds; {@link #parseADCGlyph(String)} builds it.
     *
     * <p>Record GlyphCharacter coded before 261107, commented in full on 261107.
     *
     * @param glyphChar     the glyph when it fits in a {@code char}, otherwise {@code '\0'}
     * @param wideGlyphChar the glyph's code point when it does not fit in a {@code char},
     *                      otherwise 0
     */
    public record GlyphCharacter (char glyphChar,
                                  int wideGlyphChar) {}

    /**
     * What {@code getRadix} found at the front of a base 0 figure: whether a minus came first, the
     * base the prefix chose, and the text left to read. The five-argument {@link #parseIntString}
     * and {@link #isTrue(String)} are its two readers.
     *
     * <p>Record MinusAndRadix coded on 261211, commented in full on 261211.
     *
     * @param foundMinus whether a leading {@code -} was taken
     * @param radix      {@link Radix#HEX} for a {@code 0x} or {@code 0X} prefix, {@link Radix#OCTAL}
     *                   for any other leading {@code 0}, otherwise {@link Radix#DECIMAL}
     * @param result     the text after the whitespace and sign, with a {@code 0x} or {@code 0X}
     *                   prefix removed and an octal {@code 0} kept; any trailing text is still on
     *                   it
     */
    private record MinusAndRadix (boolean foundMinus,
                                 Radix radix,
                                 String result) {}

    /**
     * What {@code getElementBreakdown} found in a flag word: which flag it asks for, and on which
     * element. C has no such type, as {@code grab_element_flag} in {@code obj-init.c} sets the flag
     * on the spot.
     *
     * <p>Record ElementBreakdown coded on 261228, commented in full on 261228.
     *
     * @param flag    {@link ElementInfoEnum#EL_INFO_IGNORE} or {@link ElementInfoEnum#EL_INFO_HATES},
     *                or {@code null} if the word is not an element flag
     * @param element the element named, or {@link ElementEnum#ELEM_NONE} if the word has no underscore
     *                or names no real element
     */
    private record ElementBreakdown (ElementInfoEnum flag,
                                     ElementEnum element) {}
}
