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

package uk.co.jackoftradesltd.backend.parser.brand;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.objects.Brand;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns each {@link BrandParseRecord} parsed from {@code brand.txt} into a {@link Brand}, resolving
 * the fields the grammar left as text: the resist and vulnerability monster race flags, and the
 * multiplier, o-multiplier and power. This is the Java port of the record handlers in [C]
 * {@code obj-init.c}, {@code parse_brand_code} through {@code parse_brand_vuln_flag}, gathered into
 * one place by the suite's "grammars extract, assemblers resolve" split.
 *
 * <p><strong>The two flags are independent.</strong> Unlike a slay's race flag and base, which
 * exclude each other, a brand may carry a resist flag, a vuln flag, or both:
 * {@code parse_brand_resist_flag} and {@code parse_brand_vuln_flag} make no cross-check. Every
 * shipped brand has a {@code resist-flag}; {@code vuln-flag} is optional, and when absent is left
 * as {@link MonsterRaceFlag#RF_NONE}, the 0 that C's {@code mem_zalloc} leaves in
 * {@code vuln_flag}.
 *
 * <p><strong>The name is stored verbatim.</strong> A brand's {@code name} is a display word
 * ({@code lightning}, {@code poison}) that differs from the element in its code ({@code ELEC},
 * {@code POIS}); C never checks it against the element list, so neither does this.
 *
 * <p><strong>Every error ends the load.</strong> As C's handlers return
 * {@code PARSE_ERROR_INVALID_FLAG} or {@code PARSE_ERROR_NOT_NUMBER} and stop the whole
 * {@code brand.txt} load, the bad value is logged and thrown as a {@link DataFileParseException},
 * and no record is skipped.
 *
 * <p><strong>At most 254 brands.</strong> C's {@code finish_parse_brand} counts the records and
 * returns {@code PARSE_ERROR_TOO_MANY_ENTRIES} once 254 are already counted, so the 255th record
 * is the first one refused. The same limit is applied here, and it too ends the load.
 *
 * <p>Class BrandAssembler coded before 260915, commented in full on 261023, updated on 261105 for
 * the removal of the soft-error path, on 261108 for the 254-brand limit and on 261113 for the
 * repeatable directives arriving as lists.
 *
 * @author Rowan Crowther
 */
public class BrandAssembler implements Assembler<BrandParseRecord, List<Brand>> {
    /**
     * The logger this assembler writes to: a fatal message, with the same text, just before each
     * {@link DataFileParseException} it throws.
     *
     * <p>Field logger coded before 260915, commented in full on 261023.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * The most brands one load may produce: 254. C's {@code finish_parse_brand} ({@code obj-init.c})
     * counts the records and, once {@code z_info->brand_max} already stands at 254, returns
     * {@code PARSE_ERROR_TOO_MANY_ENTRIES} for the next one, so the 255th record is the first
     * refused. {@link #assemble(List, String)} tests {@code brands.size()} against this before each
     * add. C's {@code brand_max} ends one higher, as it counts the blank slot 0 of {@code brands[]};
     * the Java list has no such slot, so its size is the plain record count (accepted 261009).
     *
     * <p>Field MAX_BRAND_LIST_SIZE coded before 261108, commented in full on 261215.
     */
    private static final int MAX_BRAND_LIST_SIZE = 254;
    
    /**
     * Assembles the parsed brand records into {@link Brand}s, one per record, and returns them in
     * <em>reverse</em> file order. C's {@code parse_brand_code} pushes each new brand onto the head
     * of its list and {@code finish_parse_brand} copies that list into {@code brands[]} from the
     * head, so the last record in {@code brand.txt} becomes {@code brands[1]}; the grammar hands
     * the records over in file order, so each is added with {@code addFirst}. Consumers that keep
     * the first of several brands with one name, such as {@code Rune.initRunes}, depend on this.
     *
     * <p>The two flags are resolved by {@link MonsterRaceFlag#lookupNoSentinel(String)}, the
     * counterpart of C's {@code lookup_flag} ({@code datafile.c}) over the {@code mon_race_flags[]}
     * table built from {@code list-mon-race-flags.h}. A miss is {@code null}, and this method turns
     * each one into a {@link DataFileParseException}, as both C handlers turn {@code FLAG_END} into
     * {@code PARSE_ERROR_INVALID_FLAG}:
     * <ul>
     *   <li><strong>A listed flag</strong> such as {@code IM_FIRE} or {@code HURT_FIRE} becomes
     *       {@code RF_IM_FIRE} or {@code RF_HURT_FIRE}. The match ignores case and takes the
     *       {@code RF_} prefix as optional (accepted 261209), however the grammar rules deny the
     *       loading of a lower-case flag, so {@code im_fire} can be handled by this assembler, it
     *       cannot reach it from the grammar. {@code RF_IM_FIRE} can also load, where C's 
     *       {@code streq} against the bare names refuses them.</li>
     *   <li><strong>{@code NONE}</strong> ends the load, as does {@code none} or {@code RF_NONE}.
     *       C's table does hold {@code NONE}, at index 0, but {@code lookup_flag} starts its search
     *       at {@code FLAG_START} (1) and returns {@code FLAG_END}. {@code lookupNoSentinel}
     *       refuses {@link MonsterRaceFlag#RF_NONE} the same way, so it is reported with the same
     *       message as any other bad flag.</li>
     *   <li><strong>Any other flag</strong> ends the load. {@code MAX} is among them: C's table has
     *       no such row, and {@link MonsterRaceFlag} has no {@code RF_MAX}.</li>
     * </ul>
     *
     * <p>The three numbers are registered as {@code uint} in C's {@code init_parse_brand}, so
     * {@code parser.c} reads them with {@code strtoul} in base 0 and ends the load with
     * {@code PARSE_ERROR_NOT_NUMBER} on text that starts with {@code -}. The same reading is done
     * here by {@link ParseUtils#parseIntString(String, String, int, String, String)}, with a
     * leading {@code 0} read as octal ({@code multiplier:010} is 8). A leading {@code -} is refused
     * on the raw text through {@link ParseUtils#minusFound}, not on the value, so {@code -0}
     * ends the load as it does in C. A value too big for an {@code int} is clamped to
     * {@link Integer#MAX_VALUE} where C wraps it, the accepted deviation recorded in
     * {@link ParseUtils}.
     *
     * <p><strong>The five repeatable directives arrive as lists.</strong> {@code multiplier},
     * {@code o-multiplier}, {@code power}, {@code resist-flag} and {@code vuln-flag} each reach this
     * method as the {@link List} of every line the record wrote, in file order, and as an empty list
     * when it wrote none. C's {@code init_parse_brand} registers each directive as its own handler,
     * which runs once per line, so every entry is checked here as C checks its line: a bad number or
     * flag ends the load even when a good line follows it. Only the last line is kept, as each of
     * C's handlers overwrites the field, and an empty list leaves the 0 (or {@link MonsterRaceFlag#RF_NONE})
     * that {@code mem_zalloc} gave the record. {@code name} and {@code verb} are not lists: the
     * grammar keeps their last line itself and hands over {@code null} when there is none.
     *
     * <p>A 255th record ends the load, as C's {@code finish_parse_brand} refuses it: the record's
     * own checks run first, and the count is tested last, just before the brand is added.
     *
     * <p><strong>Which error is named can differ from C's.</strong> C checks each line as it reads
     * it, so a record with a bad {@code multiplier:} above a bad {@code resist-flag:} reports the
     * multiplier. Here the resist flags are checked first, then the vuln flags, then the three
     * numbers, so the same record reports the resist flag. The load ends either way; only the
     * message differs. Likewise C counts the entries in {@code finish_parse_brand}, after every
     * line of the file has been read, so a bad line in a 256th record is reported there before
     * the overflow, where this method reports the overflow at the 255th.
     *
     * <p>Function assemble coded before 260915, commented in full on 261013, rewritten for the
     * load-ending errors on 261023, updated on 261108 for the 254-brand limit and on 261113 so the
     * five repeatable directives arrive as lists, each line checked and only the last kept, and on
     * 261215 for the flag lookup through {@code lookupNoSentinel}, recommented in full on 261215
     * for the order in which errors are named.
     *
     * @param records  the raw {@link BrandParseRecord}s, in file order
     * @param filename the name of the data file, used in the error messages
     * @return the assembled brands, in reverse file order (C's {@code brands[]} order)
     * @throws DataFileParseException on a flag of {@code NONE} or one that names no
     *                                {@link MonsterRaceFlag} member, a number with a leading
     *                                {@code -}, or a 255th record
     */
    @Override
    public List<Brand> assemble(@NotNull List<BrandParseRecord> records,
                                String filename) {
        List<Brand> brands = new ArrayList<>();

        for (BrandParseRecord record : records) {
            int line = record.line();
            String code = record.code();
            String name = record.name();
            String verb = record.verb();
            MonsterRaceFlag rFlag = MonsterRaceFlag.RF_NONE;
            // lookupNoSentinel, not lookup: C's lookup_flag starts at FLAG_START and skips row 0, so
            // NONE must end the load. lookup would find RF_NONE and let it through.
            for (String rawRFlag : record.resistFlag()) {
                rFlag = MonsterRaceFlag.lookupNoSentinel(rawRFlag);
                if (rFlag == null)
                    throw createError("an invalid resist flag value: ", line, filename, rawRFlag);
            }
            // vuln-flag is optional; absent leaves the RF_NONE sentinel, present must resolve.
            MonsterRaceFlag vFlag = MonsterRaceFlag.RF_NONE;
            for (String rawVFlag : record.vulnFlag()) {
                vFlag = MonsterRaceFlag.lookupNoSentinel(rawVFlag);
                if (vFlag == null)
                    throw createError("an invalid vulnerable flag value: ", line, filename, rawVFlag);
            }
            // multiplier / o-multiplier / power are C uints: a too-large value is clamped, and a
            // leading '-' (even on -0) ends the load, as strtoul's caller in parser.c refuses it.
            int mult = getIntValue(record.multiplier(), line, filename, "multiplier");
            int oMult = getIntValue(record.oMultiplier(), line, filename, "o-multiplier");
            int power = getIntValue(record.power(), line, filename, "power");
            
            // addFirst, not add: C pushes each brand onto the head of its chain, so brands[] runs in
            // reverse file order, and Rune.initRunes keeps the first of two brands that share a name.
            if (brands.size() < MAX_BRAND_LIST_SIZE)
                brands.addFirst(new Brand(code, name, verb, rFlag, vFlag, mult, oMult, power));
            else {
                String value = Integer.toString(brands.size());
                throw createError("a size that would cause the brand array to overflow. Array size: ",
                        line, filename, value);
            }
        }

        return brands;
    }
    
    /**
     * Reads one of the three repeatable {@code uint} directives ({@code multiplier},
     * {@code o-multiplier}, {@code power}) as C's {@code parser_getuint} does, one line at a time.
     * Each entry is read in base 0 by {@link ParseUtils#parseIntString(String, String, int, String, String)}
     * and then refused if its raw text starts with {@code -} ({@link ParseUtils#minusFound(String)}),
     * which is the {@code *tok == '-'} half of the {@code PARSE_ERROR_NOT_NUMBER} test in
     * {@code parser.c}, function {@code parser_parse()}. Worked examples:
     * <ul>
     *   <li>{@code []}: the record wrote no such line, so 0, as {@code mem_zalloc} leaves it.</li>
     *   <li>{@code ["3"]}: 3.</li>
     *   <li>{@code ["2", "5"]}: 5, as each C handler overwrites the field; both lines are checked.</li>
     *   <li>{@code ["-3", "5"]}: throws, for the first line, though a good line follows it, as C
     *       stops at the first bad line.</li>
     *   <li>{@code ["-0"]}: throws; the text, not the value, is tested, as in C.</li>
     *   <li>{@code ["010"]}: 8, a leading {@code 0} being octal in base 0.</li>
     * </ul>
     *
     * <p>Function getIntValue coded before 261113, commented in full on 261215.
     *
     * @param stringList every line of the directive the record wrote, in file order; may be empty
     * @param line       the line the record starts on, for the message
     * @param filename   the file being read, for the message
     * @param noun       the directive name, for the message
     * @return the value of the last line, or 0 if there were none
     * @throws DataFileParseException on a number that has no digits, or whose text starts with
     *                                {@code -}
     */
    private static int getIntValue(List<String> stringList, int line, String filename, String noun) {
        int result = 0;
        for (String value : stringList) {
            result = ParseUtils.parseIntString("Brand", value, line, filename, noun);
            if (ParseUtils.minusFound(value))
                throw createError("an invalid " + noun + " value: ", line, filename, value);
        }
        
        return result;
    }

    /**
     * Builds, and logs at fatal level, the exception every error in this class ends the load with.
     * The message reads {@code "Brand starting at line: N of file: F has <errorType><value>"}, so
     * {@code errorType} must end with its own separator ({@code ": "}). The caller throws the
     * result. C has no counterpart: it returns a {@code parser_error} code and {@code parser.c}
     * keeps the line number.
     *
     * <p>Function createError coded before 261105, commented in full on 261215.
     *
     * @param errorType the description that follows "has", ending with its separator
     * @param line      the line the record starts on
     * @param filename  the file being read
     * @param value     the offending text, or the array size for an overflow
     * @return the exception to throw
     */
    private static DataFileParseException createError(String errorType, int line, String filename, String value) {
        String msg = "Brand starting at line: "  + line + " of file: " + filename +
                " has " + errorType + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}
