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

package uk.co.jackoftradesltd.backend.parser.activation;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.grammars.Effect2Assembler;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.Activation;
import uk.co.jackoftradesltd.middle.effect.Effect;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw {@link ActivationParseRecord}s produced by the grammar into resolved
 * domain {@link Activation}s. It is the Java port of the {@code parse_act_name},
 * {@code parse_act_aim}, {@code parse_act_level}, {@code parse_act_power}, {@code parse_act_msg}
 * and {@code parse_act_desc} handlers in {@code obj-init.c}, plus the ordering and numbering that
 * {@code finish_parse_act} does in the same file.
 *
 * <p>Each {@link ActivationParseRecord} is the list of one block's {@link Directive}s, in file
 * order, each with its name, its text values and its own line. The grammar only captures text;
 * this is where the reading happens. The directives are handled one at a time in that order,
 * as C's handlers are run line by line:
 * <ul>
 *   <li>{@code name:} sets the name;</li>
 *   <li>{@code aim:}, {@code level:} and {@code power:} become a boolean and two ints. A repeated
 *       line is read again and overwrites the one before, as C's handlers each overwrite their
 *       field, so every line is checked, not only the last;</li>
 *   <li>{@code msg:} and {@code desc:} are appended to what is already there, as C's
 *       {@code string_append} does, and stay {@code null} when the line is absent, as C leaves the
 *       pointer;</li>
 *   <li>{@code effect:}, {@code effect-yx:}, {@code dice:} and {@code expr:} are not read here.
 *       They are collected, in order, and handed to {@link Effect2Assembler#assemble} once the
 *       rest of the block is done. That class ports {@code parse_act_effect},
 *       {@code parse_act_effect_yx}, {@code parse_act_dice} and {@code parse_act_expr} (with
 *       {@code grab_effect_data} in {@code init.c}).</li>
 * </ul>
 * The grammar puts {@code name:} first and gives it at least one character, so
 * {@link #checkForName}, the unknown-directive branch, the empty-record check and the blank-name
 * check in {@link #assemble} are guards that the grammar's output does not reach. They protect
 * against a hand-built record. C can make none of those shapes: {@code parse_act_name} is the only
 * place a {@code struct activation} comes into being, so there is no activation without a
 * {@code name:} line, and every other handler returns {@code PARSE_ERROR_MISSING_RECORD_HEADER}
 * until one has run.
 *
 * <p><b>One name, one record.</b> In C every {@code name:} line allocates a new activation
 * ({@code parse_act_name} makes it and chains it on), so a second {@code name:} starts another
 * record and never renames the first. The grammar does the same: its {@code activation} rule is
 * one {@code name:} followed by the other directives, and the file is a run of those rules, so a
 * second {@code name:} closes the record and opens the next. No {@link ActivationParseRecord}
 * holds two names, and {@link #parseName} never meets a second one. Two records with the same
 * name are both kept, as in C; nothing here looks for a duplicate.
 *
 * <p>C quietly drops a {@code dice:}, {@code expr:} or {@code effect-yx:} line that comes before
 * any {@code effect:} line in the record, because there is no effect to apply it to. This class
 * hands every effect directive on without looking, and {@link Effect2Assembler#assemble} drops
 * those lines in the same way, so such a record keeps the empty effect list.
 *
 * <p><b>Reading the numbers.</b> The three fields are read through
 * {@link ParseUtils#parseIntString(String, String, int, String, String)}, as C's {@code strtol}
 * and {@code strtoul} read them, with base 0:
 * <ul>
 *   <li>A leading {@code 0} means octal, digits {@code 0} to {@code 7}; anything else is decimal.
 *       Reading stops at the first character that is not a digit of that base, so {@code 08} is 0,
 *       {@code 019} is 1 and {@code 12abc} is 12. Text with no digits at all stops the load.</li>
 *   <li>{@code power:} is a {@code uint} in C, so a leading {@code -} stops the load, even for
 *       {@code -0}; {@link ParseUtils#minusFound(String)} makes that test before the number is
 *       read. {@code level:} is an {@code int} and may be negative. {@code aim:} is also a
 *       {@code uint} in C, but here its sign is read and not refused (see the accepted deviations
 *       below).</li>
 *   <li>{@code aim:} is true for any non-zero number, as {@code val ? true : false} makes it.
 *       An absent {@code aim:}, {@code level:} or {@code power:} is false or 0, as C's
 *       {@code mem_zalloc} leaves it: the handler is simply never called.</li>
 * </ul>
 *
 * <p><b>Error policy.</b> The first bad directive stops the load: a number that cannot be read, a
 * negative {@code power:}, or an effect {@link Effect2Assembler} cannot resolve
 * throws {@link DataFileParseException}, as C's {@code print_error} in {@code datafile.c} quits.
 * Nothing is skipped. Records are checked in file order, and within a record the name, numbers
 * and text are checked in the order they are written, then the effects. Each message names the
 * line of the directive that failed, as C does. A bad effect throws from inside
 * {@link Effect2Assembler#assemble}, which names the effect's own line; that method never returns
 * a partial list and never returns {@code null}. Hard grammar and lexer errors are handled
 * upstream by {@code GrammarDriver}.
 *
 * <p>Because the effects are assembled after the other directives, a block with a bad effect and a
 * bad number reports the number first, even when the effect is written nearer the top. C stops at
 * whichever line comes first.
 *
 * <p>The load-time refusal of a bad {@code dice:} or {@code expr:} string is not made here. It
 * belongs to {@link Effect2Assembler} and, for what needs the roll engine, waits for it
 * (decided 261025, listed in {@code docs/Parked.md}).
 *
 * <p><b>Accepted deviations</b> (all in {@code docs/Accepted_Deviations.md}, section Activation):
 * <ul>
 *   <li>A {@code level:} or {@code power:} too big for its C type is clamped to
 *       {@code Integer.MIN_VALUE} or {@code Integer.MAX_VALUE}, where C keeps the low 32 bits.</li>
 *   <li>An {@code aim:} outside the {@code int} range is clamped in the same way, so it is true
 *       (accepted 261207). C keeps the low 32 bits, so {@code 4294967296} and {@code 8589934592}
 *       are 0, false, and {@code 2147483648} is true.</li>
 *   <li>A leading {@code -} on {@code aim:} is read as a sign and not refused (accepted 261107):
 *       {@code aim:-1} loads as true and {@code aim:-0} as false, where C stops the load on
 *       any {@code uint} token that starts with {@code -}. {@code aim:-} with no digit and
 *       {@code aim:-abc} are still refused.</li>
 * </ul>
 * The list is also base 0 and holds only real records, the accepted base-0 deviation, so each
 * activation's index is one lower than C's {@code activations[]} slot. For the same reason there is
 * no counter to port: C's {@code finish_parse_act} sets {@code z_info->act_max} to the record count
 * plus one for the blank slot 0, and here the count is simply the size of the returned list.
 *
 * <p>Class ActivationAssembler coded before 260915, commented in full on 261102 (error policy
 * brought into line with {@link Effect2Assembler} throwing), updated on 261105 for the removal of
 * the soft-error path, on 261107 for the {@code aim:} deviations and the {@code act_max} note, and
 * on 261208 for the per-directive reading (the grammar no longer keeps only the last line), the
 * {@code aim:} clamp, the effect hand-off and the removal of the outstanding notes the code had
 * overtaken. Re-checked against {@code obj-init.c} on 261208, when the one-name-per-record and
 * dropped-effect-line paragraphs were added, and again on 261212, when the two private helpers
 * {@link #throwError} and {@link #buildCheckError} gained their own blocks. Updated on 261213 for
 * the empty-record and blank-name guards.
 *
 * @author Rowan Crowther
 */
public class ActivationAssembler implements Assembler<ActivationParseRecord, List<Activation>> {
    /**
     * The logger this assembler writes its fatal messages to, just before it throws
     * {@link DataFileParseException}. The thrown message carries the same text.
     *
     * <p>Field logger coded before 260915, commented in full on 261102.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assemble the parsed activation records into resolved {@link Activation}s, one per record.
     * A record that cannot be resolved stops the load with a {@link DataFileParseException} that
     * names the file and the line of the directive that failed; no record is skipped.
     *
     * <p>For each record in file order it handles the directives in the order written: the name,
     * {@code aim:}, {@code level:} and {@code power:} are read (see the class block for how the
     * numbers are read and which values are refused), and {@code msg:} and {@code desc:} are
     * appended to any earlier line of the same kind. The {@code effect:}, {@code effect-yx:},
     * {@code dice:} and {@code expr:} directives are collected and, if there are any, handed to
     * {@link Effect2Assembler#assemble} after the loop; a record with none keeps the empty
     * effect list the {@link Activation} constructor gives it.
     *
     * <p>The result is in reverse file order, because C's parser prepends each activation to a list
     * and {@code finish_parse_act} ({@code obj-init.c}) copies that list into {@code activations[]}
     * from the head: the last record in {@code activation.txt} comes first, as {@code activations[1]}.
     * Each activation is then numbered by its place in that list, from 0 where C counts from 1.
     * The {@code 0} the empty {@link Activation} constructor gives is only a placeholder: the index
     * is not known until the list is complete, so the second loop sets the real one with
     * {@link Activation#setIndex(int)}, as {@code finish_parse_act} sets {@code index} when it
     * copies each node.
     *
     * <p>Any number text that does not read as a number stops the load, as does a {@code power:}
     * whose first character is {@code -}, which is refused before it is read, as C refuses a
     * {@code uint} token that starts with {@code -}. An absent {@code aim:}, {@code level:} or
     * {@code power:} never reaches those tests and leaves false or 0.
     *
     * <p>Two checks guard the shapes of the record itself, and both are for a hand-built record,
     * since the grammar never builds one that fails them. A record with no directives at all is
     * refused before anything is read, because C has no activation without a {@code name:} line.
     * There is no directive to take a line from, so that message names the file only, and reads
     * "Activation of file: F has a record with no directives". After the loop, a record whose
     * name is {@code null} or the empty string is refused at the line of the record's first
     * directive. A blank name followed by another directive never gets that far: the next
     * directive is refused by {@link #checkForName} at its own line, so the end-of-record check
     * only fires for a record whose directives are all {@code name:}.
     *
     * <p>Function assemble coded before 260915, commented in full on 261102, updated on 261022 to
     * stop the load on a bad record, re-checked and expanded on 261107 (placeholder index
     * explained), and updated on 261208 for the per-directive loop, the effect hand-off and the
     * removal of the {@code isTrue} and {@code power < 0} notes, which the code no longer has;
     * re-checked against {@code obj-init.c} on 261212 with no change to the behaviour described,
     * and updated on 261213 for the empty-record and blank-name checks.
     *
     * @param records  the raw activation records captured by the grammar
     * @param filename the file the records came from, named in every stop-the-load message
     * @return the assembled activations, in reverse file order (C's {@code activations[]} order)
     * @throws DataFileParseException if a number cannot be read, {@code power:} is negative,
     *                                an effect does not resolve (thrown by
     *                                {@link Effect2Assembler}), a record has no directives, or a
     *                                record ends with no name or an empty one
     */
    @Override
    public List<Activation> assemble(@NotNull List<ActivationParseRecord> records, 
                                     String filename) {
        List<Activation> activations = new ArrayList<>();

        for (ActivationParseRecord record : records) {
            List<Directive> effectDirectives = new ArrayList<>();
            List<Directive> directives = record.directives();
            
            if (directives.isEmpty()) {
                String msg = "Activation of file: " + filename + " has a record with no directives";
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            
            int firstLine = directives.getFirst().line(); 
            Activation activation = new Activation();
            for (Directive directive : directives) {
                switch (directive.name()) {
                    case "name" -> {
                        parseName(activation, directive, filename);
                    }
                    case "aim" -> {
                        checkForName(activation, directive, filename);
                        parseAim(activation, directive, filename);
                    }
                    case "level" -> {
                        checkForName(activation, directive, filename);
                        parseLevel(activation, directive, filename);
                    }
                    case "power" -> {
                        checkForName(activation, directive, filename);
                        parsePower(activation, directive, filename);
                    }
                    case "effect", "dice", "expr", "effect-yx" -> {
                        checkForName(activation, directive, filename);
                        effectDirectives.add(directive);
                    }
                    case "msg" -> {
                        checkForName(activation, directive, filename);
                        parseMsg(activation, directive, filename);
                    }
                    case "desc" -> {
                        checkForName(activation, directive, filename);
                        parseDesc(activation, directive, filename);
                    }
                    default -> {
                        throwError("an unknown directive: ", directive.name(), filename, directive.line());
                    }
                }
            }
            // The effect directives are assembled after the loop, so a bad effect is reported after a bad
            // number even when the effect is written first. C stops at whichever line comes first. Accepted
            // deviation: docs/Accepted_Deviations.md, section Activation.
            if (!effectDirectives.isEmpty()) {
                List<Effect> effects = new Effect2Assembler().assemble(effectDirectives, filename);
                activation.setEffects(effects);
            }
            
            if (activation.getName() == null || activation.getName().isEmpty()) {
                throwError("no name value given", "", filename, firstLine);
            }
            
            // addFirst, not add: C's parse_act_name prepends each activation, so the list runs in reverse
            // file order and the last record in activation.txt comes first.
            activations.addFirst(activation);
        }
        
        // The real index is only known once the list is complete, as in C's finish_parse_act. It counts from
        // 0 where C counts from 1 (the accepted base-0 deviation).
        int index = 0;
        for (Activation activation : activations) {
            activation.setIndex(index);
            index++;
        }
        
        return activations;
    }
    
    /**
     * Log a fatal message and stop the load, as C's {@code print_error} in {@code datafile.c} quits
     * on a {@code parse_act_*} handler that fails. The message opens "Activation at line: N of file:
     * F has " and then carries {@code prefix} followed by {@code suffix}, so the caller splits its
     * wording at the point where the offending text is slotted in (a directive name, a bad number).
     * The same text goes to the log and to the exception, and the method never returns.
     *
     * <p>Method throwError coded before 261208, commented in full on 261212.
     *
     * @param prefix   the first part of the wording, after "has "
     * @param suffix   the second part, usually the offending text or a closing phrase
     * @param filename the file being read, for the message
     * @param line     the line of the directive that failed, for the message
     * @throws DataFileParseException always
     */
    private void throwError(String prefix, String suffix, String filename, int line) {
        String msg = "Activation at line: " + line + " of file: " + filename + " has " +
                prefix + suffix;
        logger.fatal(msg);
        throw new DataFileParseException(msg);
    }
    
    /**
     * Start the "wrong number of values" message for a directive and hand it to
     * {@link #checkValues}. The message opens "Activation at line: N of file: F has ", then
     * {@code suffix}, then the expected {@code count} and "): ", and {@link #checkValues} appends
     * the values it found if the count is wrong. Every {@code parse_act_*} handler that reads a
     * value calls it first, with a count of 1, matching the one field each of C's registered
     * formats ({@code name str name}, {@code aim uint aim} and so on) takes.
     *
     * <p>Method buildCheckError coded before 261208, commented in full on 261212.
     *
     * @param suffix    the wording up to the expected count, such as "an incorrect number of aim
     *                  values (should be "
     * @param filename  the file being read, for the message
     * @param directive the directive being read, for its line and its values
     * @param count     the number of values the directive should have
     * @throws DataFileParseException if the directive has a different number of values
     */
    private void buildCheckError(String suffix, String filename, Directive directive, int count) {
        String message = "Activation at line: " + directive.line() + " of file: " + filename + " has " + suffix
                + count + "): ";
        checkValues(message, directive, count);
    }
    
    /**
     * Stop the load if a directive turns up before the record has a name, as C's handlers return
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER} when no {@code name:} line has made the record.
     * The grammar always puts {@code name:} first and gives it at least one character, so the
     * parse records it builds never reach this; it guards a hand-built record. A name that is the
     * empty string counts as no name, so a blank {@code name:} followed by another directive is
     * refused here, at the following directive's line. A record that is only a name, or has no
     * directives, never calls this method; {@link #assemble} checks those itself.
     *
     * <p>Method checkForName coded before 261208, commented in full on 261208, updated on 261213
     * for the blank name and for what {@link #assemble} checks instead.
     *
     * @param activation the activation being built
     * @param directive  the directive about to be read, for the line in the message
     * @param filename   the file being read, for the message
     * @throws DataFileParseException if the activation has no name yet, or an empty one
     */
    private void checkForName(Activation activation, Directive directive, String filename) {
        if (activation.getName() == null || activation.getName().isEmpty()) {
            throwError("a directive: " + directive.name(), " before the name directive has been found", 
                    filename, directive.line());
        }
    }

    /**
     * Stop the load if a directive carries a different number of values from the one its C
     * handler is registered for ({@code name str}, {@code aim uint} and so on, each one field).
     * The grammar gives each of the directives read here exactly one value, so this too is a guard
     * that grammar output does not reach.
     *
     * <p>Method checkValues coded before 261208, commented in full on 261208.
     *
     * @param msg          the start of the message, ending where the values are listed
     * @param directive    the directive whose values are counted
     * @param correctValue the number of values it should have
     * @throws DataFileParseException if the count is different; the message lists the values found
     */
    private void checkValues(String msg, Directive directive, int correctValue) {
        if (directive.values().size() != correctValue) {
            StringBuilder names = new StringBuilder();
            for (String name : directive.values()) {
                names.append(name);
                names.append(", ");
            }

            if (!names.isEmpty()) names = new StringBuilder(names.substring(0, names.length() - 2));

            msg = msg + names;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
    }
    
    /**
     * Port of {@code parse_act_name} ({@code obj-init.c}): store the text of {@code name:} as the
     * activation's name, whole, as C reads it as a {@code str}. Case, inner blanks and trailing
     * blanks all stay.
     *
     * <p>Method parseName coded before 261208, commented in full on 261208.
     *
     * @param activation the activation being built
     * @param directive  the {@code name:} directive
     * @param filename   the file being read, for the message
     */
    private void parseName(Activation activation, Directive directive, String filename) {
        buildCheckError("an incorrect number of name values (should be ", filename, directive, 1);
        activation.setName(directive.values().getFirst());
    }
    
    /**
     * Port of {@code parse_act_aim} ({@code obj-init.c}): read {@code aim:} as a number and set
     * the activation's aim to true if it is not 0, as {@code val ? true : false} does. A repeated
     * line overwrites the one before. The sign is read and an out-of-range figure is clamped;
     * both are accepted deviations (see the class block).
     *
     * <p>Method parseAim coded before 261208, commented in full on 261208.
     *
     * @param activation the activation being built
     * @param directive  the {@code aim:} directive
     * @param filename   the file being read, for the message
     * @throws DataFileParseException if the text has no number in it
     */
    private void parseAim(Activation activation, Directive directive, String filename) {
        buildCheckError("an incorrect number of aim values (should be ", filename, directive, 1);
        String aim = directive.values().getFirst();
        
        int aimVal = ParseUtils.parseIntString("Activation", aim, directive.line(), filename, "aim");
        
        activation.setAim(aimVal != 0);
    }
    
    /**
     * Port of {@code parse_act_level} ({@code obj-init.c}): read {@code level:} as a signed
     * number, base 0, and store it. {@code level:} is an {@code int} in C, so a negative figure
     * is allowed. A repeated line overwrites the one before.
     *
     * <p>Method parseLevel coded before 261208, commented in full on 261208.
     *
     * @param activation the activation being built
     * @param directive  the {@code level:} directive
     * @param filename   the file being read, for the message
     * @throws DataFileParseException if the text has no number in it
     */
    private void parseLevel(Activation activation, Directive directive, String filename) {
        buildCheckError("an incorrect number of level values (should be ", filename, directive, 1);

        String level = directive.values().getFirst();
        int levelVal = ParseUtils.parseIntString("Activation", level, directive.line(), filename, "level");
        activation.setLevel(levelVal);
    }
    
    /**
     * Port of {@code parse_act_power} ({@code obj-init.c}): read {@code power:} as a number, base
     * 0, and store it. {@code power:} is a {@code uint} in C, so text whose first character is
     * {@code -} is refused before it is read, even {@code -0}. A repeated line overwrites the one
     * before, but is checked all the same, so {@code power:-3} followed by {@code power:5} stops
     * the load at the first line, as in C.
     *
     * <p>Method parsePower coded before 261208, commented in full on 261208.
     *
     * @param activation the activation being built
     * @param directive  the {@code power:} directive
     * @param filename   the file being read, for the message
     * @throws DataFileParseException if the text starts with {@code -} or has no number in it
     */
    private void parsePower(Activation activation, Directive directive, String filename) {
        buildCheckError("an incorrect number of power values (should be ", filename, directive, 1);
        
        String power = directive.values().getFirst();
        if (ParseUtils.minusFound(power)) {
            throwError("a negative power directive: ", power, filename, directive.line());
        }
        
        int powerVal = ParseUtils.parseIntString("Activation", power, directive.line(), filename, "power");
        activation.setPower(powerVal);
    }
    
    /**
     * Port of {@code parse_act_msg} ({@code obj-init.c}): append the text of {@code msg:} to the
     * activation's message, as {@code string_append} does, so a second {@code msg:} line follows
     * the first with nothing between them. The first line starts the message from {@code null}.
     *
     * <p>Method parseMsg coded before 261208, commented in full on 261208.
     *
     * @param activation the activation being built
     * @param directive  the {@code msg:} directive
     * @param filename   the file being read, for the message
     */
    private void parseMsg(Activation activation, Directive directive, String filename) {
        buildCheckError("an incorrect number of msg values (should be ", filename, directive, 1);
        
        String message = directive.values().getFirst();
        String prevMessage = activation.getMessage();
        
        if (prevMessage != null) {
            message = prevMessage + message;
        }
        activation.setMessage(message);
    }

    /**
     * Port of {@code parse_act_desc} ({@code obj-init.c}): append the text of {@code desc:} to the
     * activation's description, as {@code string_append} does, so a second {@code desc:} line
     * follows the first with nothing between them. The first line starts the description from
     * {@code null}.
     *
     * <p>Method parseDesc coded before 261208, commented in full on 261208.
     *
     * @param activation the activation being built
     * @param directive  the {@code desc:} directive
     * @param filename   the file being read, for the message
     */
    private void parseDesc(Activation activation, Directive directive, String filename) {
        buildCheckError("an incorrect number of desc values (should be ", filename, directive, 1);
        
        String desc = directive.values().getFirst();
        String prevDesc = activation.getDesc();
        
        if (prevDesc != null) {
            desc = prevDesc + desc;
        }
        activation.setDesc(desc);
    }
}
