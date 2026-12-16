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

package uk.co.jackoftradesltd.backend.parser.egoitem;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.curse.FullCurseDataParseRecord;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.Activation;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.*;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectKindFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectModifier;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.util.*;

/**
 * Assembles the raw {@link EgoItemParseRecord}s parsed from {@code ego_item.txt} into the
 * finished {@link EgoItem} domain objects (reader &rarr; ParseRecord &rarr; assembler &rarr;
 * domain). Each record becomes one {@link EgoItem}, in file order.
 *
 * <p>The C counterpart is the {@code parse_ego_*} handlers in {@code obj-init.c}, which build one
 * {@code struct ego_item} per {@code name:} line, and {@code finish_parse_ego}, which numbers
 * them by their place in the file. C resolves each line as it is read and ends the load on the
 * first one that fails. Here the grammar collects a whole record first and this class resolves
 * it afterwards, but the outcome is the same: a bad field ends the load (see {@link #assemble}).
 *
 * <p>Class EgoItemAssembler coded before 260915, commented in full on 261216 (first commented
 * 261024).
 *
 * @author Rowan Crowther
 */
public class EgoItemAssembler implements Assembler<EgoItemParseRecord, List<EgoItem>> {
    /**
     * Receives the fatal message before each {@link DataFileParseException} is thrown.
     *
     * <p>Field logger coded before 260915, commented in full on 261024.
     */
    private static final Logger logger = LogManager.getLogger();
    
    /**
     * The value of a {@code min-combat:} floor that means "no minimum", C's {@code NO_MINIMUM} in
     * {@code obj-make.h}. {@code parse_ego_name} in {@code obj-init.c} sets all three floors to it
     * when it starts a record, so {@link #assemble} uses it as the figure for a floor the record
     * leaves out. It is a marker and not a bonus: an ego whose floor is 255 has no floor.
     *
     * <p>Field NO_MINIMUM coded before 261216, commented in full on 261216.
     */
    private static final int NO_MINIMUM = 255;

    /**
     * The largest depth an {@code alloc:} line may name, 255. {@code parse_ego_alloc} in
     * {@code obj-init.c} ends the load with {@code PARSE_ERROR_OUT_OF_BOUNDS} when either figure of
     * the range is above it or below 0. This is the same number as {@link #NO_MINIMUM} but a
     * different thing: that one marks an absent floor, this one limits a depth.
     *
     * <p>Field ALLOC_BOUND coded before 261216, commented in full on 261216.
     */
    private static final int ALLOC_BOUND = 255;

    /**
     * The size of the buffer C copies a {@code values:} dice string into, 40 characters, which
     * includes the terminating NUL. {@code grab_rand_value} in {@code datafile.c} copies the text
     * between the brackets into {@code char dice_string[40]}, and {@code find_value_arg} refuses
     * text that does not fit. A string of 39 characters is the longest that loads, so {@link #assemble}
     * refuses a length of this value or more, not only one above it.
     *
     * <p>Field DICE_STRING_MAX_LENGTH coded before 261216, commented in full on 261216.
     */
    private static final int DICE_STRING_MAX_LENGTH = 40;
    
    /**
     * Resolves every raw {@link EgoItemParseRecord} field into its domain form and builds one
     * {@link EgoItem} per record, in file order. Each directive follows the matching
     * {@code parse_ego_*} handler in {@code obj-init.c}.
     *
     * <p><b>Stopping the load.</b> A field that cannot be resolved (an unknown tvalue, svalue,
     * flag, modifier, element, brand, slay or curse name, a bad number or dice string, an
     * {@code alloc:} depth outside 0 to 255) throws a {@link DataFileParseException} naming the
     * record's {@code name:} line and {@code filename}, as C ends the load on the first parse
     * error. No record is skipped, so an ego's index is its place in the file counted from 0, as
     * {@code finish_parse_ego} numbers it.
     *
     * <p><b>Eligible kinds.</b> {@code possItems} follows C's head-pushed {@code poss_items}
     * chain. The grammar hands over the {@code type:} and {@code item:} lines last first. An
     * {@code item:} adds its one kind, and a {@code type:} adds every kind of that tvalue in
     * reverse table order. An unknown tvalue or svalue, or a tvalue with no kinds, stops the load.
     *
     * <p><b>Flags.</b> A {@code flags:} token is an element flag when the text before its first
     * underscore is a leading part of {@code IGNORE} or {@code HATES} and the rest names an
     * element. {@code grab_element_flag} compares that text with {@code strncmp} over its own
     * length, so {@code IGN_FIRE} and {@code H_FIRE} count, and {@code IGNORE} is tried first.
     * Any other token is tried as an object flag and then as a kind flag. {@code NONE} is refused,
     * as C's flag lookup starts after it, and {@code MAX} is accepted, as C's tables carry it.
     * The element names {@code NONE} and {@code MAX} are refused, since C's element names carry
     * neither. {@code flags-off:} takes object flags only, with the same {@code NONE} rule.
     * C tries the object, kind and element lookups on every token and applies each one that
     * matches; here a token that reads as an element flag is not looked up as an object or kind
     * flag. No object or kind flag name has the shape {@code <IGNORE/HATES prefix>_<element>}, so
     * the two agree on every token the data can hold.
     *
     * <p><b>Values.</b> In {@code values:} a {@code RES_<element>[n]} entry sets that element's
     * resistance level from an integer, and every other entry is a modifier whose bracket is a
     * dice string. The {@code min-values:} brackets are integers too. C reads those integers with
     * {@code strtol} in base 10 and wants the closing bracket straight after them
     * ({@code find_value_arg} in {@code datafile.c}), so the text must be one optional sign and
     * then digits only ({@link ParseUtils#nonDigitFound}), read in base 10. A figure at or past
     * {@code INT_MIN} or {@code INT_MAX} is refused, as C refuses it; the clamp in
     * {@link ParseUtils#parseIntString} marks it with those two values. Inside that range a
     * {@code RES_} figure is stored the way C stores it in the {@code int16_t res_level} of
     * {@code struct element_info}, so it keeps only its low 16 bits ({@code 40000} becomes
     * {@code -25536}), while a {@code min-values:} figure is kept whole. A repeated key keeps its
     * last line, as C's assignment does. A leading {@code +}, which {@code strtol} accepts, is
     * accepted here too, but such a line never arrives: the lexer's dice token cannot open with
     * one, so it is a syntax error (the "Numbers" item in {@code docs/Issue_Approach_Order.md}).
     *
     * <p><b>Brands, slays and curses.</b> The {@code brand:} and {@code slay:} lines name codes,
     * and the sets are built by walking {@link ObjectRegistry#getBrands()} and
     * {@link ObjectRegistry#getSlays()}, so they come out in registry order, C's index order and
     * the reverse of file order, whatever order the lines were written in. A repeated code changes
     * nothing, as C sets one flag per index. Each {@code curse:} line is applied in file order, as
     * {@code parse_ego_curse} does: an unknown name stops the load, a power above 0 stores the
     * curse with a timeout of 0 (replacing an earlier line for the same curse), and a power of 0
     * or below is ignored, so it never removes an earlier line. C's three name loops start at
     * index 1 and skip the blank record in slot 0; the registries here hold only real records, so
     * there is nothing to skip (the blank-slot deviation of 261009 on {@link ObjectRegistry}).
     *
     * <p><b>Numbers.</b> The {@code info:} figures and the {@code alloc:} commonness are read in
     * base 0, as {@code parser_getint} reads them. The two {@code alloc:} depths are read in
     * base 10, as {@code grab_int_range} reads them, and must lie in 0 to 255
     * ({@code PARSE_ERROR_OUT_OF_BOUNDS}). A figure too big for an {@code int} is clamped where C
     * wraps it, the accepted deviation recorded under {@code ParseUtils} in
     * {@code docs/Accepted_Deviations.md}.
     *
     * <p><b>Absent directives.</b> A missing directive takes the value C's zeroed record holds:
     * the {@code combat:} and {@code time:} dice are a zero {@link Random}, the three
     * {@code min-combat:} floors are 255 ({@code NO_MINIMUM}), and the description is
     * {@code null}. An ego with no {@code act:} line, or one naming an unknown activation, has a
     * {@code null} activation with no error, as {@code findact} answers {@code NULL}.
     *
     * <p><b>Names and numbers in {@code type:} and {@code item:}.</b> C's {@code tval_find_idx} and
     * {@code lookup_sval} take a number where a name is expected, so {@code type:9} is
     * {@code type:sword} (a number at or above {@code TV_MAX} is no tval); {@link TValue#fromName(String)}
     * and {@link ObjectRegistry#lookupObjectKind(TValue, String)} do the same here, the latter once
     * the kinds have been numbered. C's
     * {@code parse_ego_item} then reads {@code lookup_kind(tval, sval)->kidx} without a null test,
     * so a number that names no kind crashes C where this class throws, as the project does for
     * every C crash on a data file. The brand, slay, curse and activation names are compared with
     * {@code streq} in C and with {@code equals} here, so they are case-sensitive in both.
     *
     * <p><b>Indexing.</b> {@code finish_parse_ego} allocates {@code e_max + 1} slots and leaves the
     * last one blank, and counts {@code e_max} one higher than the number of egos. The list built
     * here holds only the real egos, so its size is the count of records and no blank slot exists
     * (the accepted deviation of 261009 on blank slots, with no registry of its own to record it
     * on: the list goes to the caller).
     *
     * <p>Function assemble coded before 260915, commented in full on 261216 (updated on 261105 for
     * the removal of the soft-error path; numeric forms, lookup case and indexing added 261216).
     *
     * @param records  the raw ego-item records from the grammar, in file order
     * @param filename the file the records were read from, named in the message of a failure
     * @return the assembled ego items, one per record, in file order
     * @throws DataFileParseException if any field of any record cannot be resolved
     */
    @Override
    public List<EgoItem> assemble(@NotNull List<EgoItemParseRecord> records,
                                    String filename) {
        List<EgoItem> items = new ArrayList<>();
        
        int index = 0;

        for (EgoItemParseRecord record : records) {
            int line = record.line();

            String name = record.name();
            
            List<ObjectKind> possItems = new ArrayList<>();
            int cost = ParseUtils.parseIntString("EgoItem", record.cost(), line, filename, "cost");
            Flag<ObjectFlag> oFlags = new Flag<>(ObjectFlag.class);
            Flag<ObjectKindFlag> kFlags = new Flag<>(ObjectKindFlag.class);
            Map<ElementEnum, ElementInfo> elInfo = new HashMap<>();
            for (String flag : record.flags()) {
                boolean eFlagFound = ParseUtils.grabElementFlag(elInfo, flag);
                
                boolean oFlagFound = false;
                boolean kFlagFound = false;

                ObjectFlag oFlag;
                ObjectKindFlag kFlag;

                oFlag = ObjectFlag.lookupNoSentinel(flag);
                if (oFlag != null)
                    oFlagFound = true;
                
                kFlag = ObjectKindFlag.lookupNoSentinel(flag);
                if (kFlag != null)
                    kFlagFound = true;
                
                if (!eFlagFound) {
                    if (oFlagFound) {
                        oFlags.on(oFlag);
                    }
                    if (kFlagFound) {
                        kFlags.on(kFlag);
                    } 
                    if (!kFlagFound && !oFlagFound) {
                        throw createError("an illegal flag value: ", line, filename, flag);
                    }
                }
            }
            Flag<ObjectFlag> oFlagsOff = new Flag<>(ObjectFlag.class);
            for (String flag : record.flagsOff()) {
                ObjectFlag oFlag = ObjectFlag.lookupNoSentinel(flag);
                if (oFlag == null) {
                    throw createError("an invalid object flag (off) name: ", line, filename, flag);
                }
                oFlagsOff.on(oFlag);
            }
            Map<ObjectModifier, Random> modifiers = new HashMap<>();
            for (String key : record.values().keySet()) {
                String value = record.values().get(key);
                if (key.startsWith("RES_")) {
                    key = key.substring("RES_".length());
                    ElementEnum eEnum = ElementEnum.lookupNoSentinel(key);
                    if (eEnum == null) {
                        throw createError("an illegal Element value: ", line, filename, key);
                    }
                    if (ParseUtils.nonDigitFound(value, ParseUtils.Radix.DECIMAL)) {
                        throw createError("a non digit in the element value: ", line, filename, value);
                    }
                    int val = ParseUtils.parseIntString("EgoItem", value, line, filename, "element resistance", false);
                    if (val == Integer.MIN_VALUE || val == Integer.MAX_VALUE) {
                        throw createError("an out of bounds value: ", line, filename, value);
                    }
                    // Narrowed on purpose: C stores the figure in the int16_t res_level of
                    // struct element_info, so it keeps only its low 16 bits (40000 becomes -25536).
                    short sVal = (short) val;
                    ElementInfo info = elInfo.computeIfAbsent(eEnum, k -> new ElementInfo());
                    info.setResLevel(sVal);
                } else {
                    // C's grab_rand_value copies the dice into char dice_string[40], so a string of
                    // 40 characters or more does not fit and ends the load.
                    if (value.length() >= DICE_STRING_MAX_LENGTH) {
                        throw createError("a modifier dice value that is too long: ", line, filename, value);
                    }
                    Random dice = Random.parseStr(value);
                    if (dice == null) {
                        throw createError("an invalid object modifier dice value: ", line, filename, value);
                    } else {
                        ObjectModifier oMod = ObjectModifier.lookupNoSentinel(key);
                        if (oMod == null) {
                            throw createError("an invalid object modifier name: ", line, filename, key);
                        }
                        modifiers.put(oMod, dice);
                    }
                }
            }
            Map<ObjectModifier, Integer> minModifiers = new HashMap<>();
            for (String key : record.minValues().keySet()) {
                String value = record.minValues().get(key);
                if (value.isEmpty()) value = "0";
                ObjectModifier oMod = ObjectModifier.lookupNoSentinel(key);
                if (oMod == null) {
                    throw createError("an unknown modifier key: ", line, filename, key);
                }
                if (ParseUtils.nonDigitFound(value, ParseUtils.Radix.DECIMAL)) {
                    throw createError("a non-digit in the modifier value: ", line, filename, value);
                }
                int val = ParseUtils.parseIntString("EgoItem", value, line, filename, "minimum modifier value", false);
                if (val == Integer.MIN_VALUE || val == Integer.MAX_VALUE) {
                    throw createError("an out of range modifier value: ", line, filename, value);    
                }
                minModifiers.put(oMod, val);
            }
            Set<Brand> brands = new LinkedHashSet<>();
            Set<Brand> tempBrands = new LinkedHashSet<>();
            for (String brand : record.brands()) {
                Brand b = ObjectRegistry.lookupBrandCode(brand);
                if (b == null) {
                    throw createError("an invalid brand value: ", line, filename, brand);
                } else
                    tempBrands.add(b);
            }
            // Walk the registry, not the record: the set comes out in registry order, which is C's
            // index order and the reverse of file order, whatever order the brand: lines came in.
            for (Brand brand : ObjectRegistry.getBrands()) {
                if (tempBrands.contains(brand)) {
                    brands.add(brand);
                }
            }
            Set<Slay> slays = new LinkedHashSet<>();
            Set<Slay> tempSlays = new LinkedHashSet<>();
            for (String slay : record.slays()) {
                Slay s = ObjectRegistry.lookupSlay(slay);
                if (s == null) {
                    throw createError("an invalid slay value: ", line, filename, slay);
                } else
                    tempSlays.add(s);
            }
            // Same as the brands: registry order, whatever order the slay: lines came in.
            for (Slay slay : ObjectRegistry.getSlays()) {
                if (tempSlays.contains(slay)) {
                    slays.add(slay);
                }
            }
            TreeMap<Curse, CurseData> curses = new TreeMap<>(Curse.CURSE_ORDER);
            for (FullCurseDataParseRecord curseDataRecord : record.curses()) {
                String cursePower = curseDataRecord.power();
                Curse c = ObjectRegistry.lookupCurse(curseDataRecord.name());
                if (c == null) {
                    throw createError("an invalid to curse name value: ", line, filename, curseDataRecord.name());
                } else {
                    int power = ParseUtils.parseIntString("EgoItem", cursePower, line, filename, "curse power");
                    if (power > 0) {
                        CurseData data = new CurseData(power, 0);
                        curses.put(c, data);
                    }
                }
            }
            int rating = ParseUtils.parseIntString("EgoItem", record.rating(), line, filename, "rating info");
            int commonness = ParseUtils.parseIntString("EgoItem", record.commonness(), line, filename, "alloc commonness");
            int lower = ParseUtils.parseIntString("EgoItem", record.lower(), line, filename, "alloc lower bound", false);
            if (0 > lower || lower > ALLOC_BOUND) {
                throw createError("an out of bounds alloc lower bound: ", line, filename, record.lower());
            }
            int upper = ParseUtils.parseIntString("EgoItem", record.upper(), line, filename, "alloc upper bound", false);
            if (0 > upper || upper > ALLOC_BOUND) {
                throw createError("an out of bounds alloc upper bound: ", line, filename, record.upper());
            }
            for (EgoItemParseRecord.ItemRef item : record.itemRefs()) {
                try {
                    TValue tValue = TValue.fromName(item.tVal());
                    if (tValue == null) {
                        throw createError("an invalid tValue: ", line, filename, item.tVal());
                    }
                    ObjectKind o;
                    if (!item.sVal().isEmpty()) {
                        o = ObjectRegistry.lookupObjectKind(tValue, item.sVal());
                        if (o == null) {
                            throw createError("an invalid sValue: ", line, filename, item.sVal());
                        } else
                            possItems.add(o);
                    } else {
                        List<ObjectKind> objectKinds = ObjectRegistry.lookupObjectKind(tValue);
                        if (objectKinds.isEmpty()) {
                            throw createError("an invalid tValue: ", line, filename, item.tVal());
                        } else {
                            // C pushes each kind on the head of poss_items, so a type: line's kinds
                            // end up in reverse k_info order.
                            possItems.addAll(objectKinds.reversed());
                        }
                    }
                } catch (IllegalArgumentException e) {
                    throw createError("an invalid tValue/sValue pair: ", line, filename, 
                            item.tVal() + "/" + item.sVal());
                }
            }
            Random toH = Random.Zero();
            if (!record.toH().isEmpty()) {
                toH = Random.parseStr(record.toH());
                if (toH == null) {
                    throw createError("an invalid to hit dice value: ", line, filename, record.toH());
                }
            }
            Random toD = Random.Zero();
            if (!record.toD().isEmpty()) {
                toD = Random.parseStr(record.toD());
                if (toD == null) {
                    throw createError("an invalid to damage dice value: ", line, filename, record.toD());
                }
            }
            Random toA = Random.Zero();
            if (!record.toA().isEmpty()) {
                toA = Random.parseStr(record.toA());
                if (toA == null) {
                    throw createError("an invalid to AC dice value: ", line, filename, record.toA());
                }
            }
            int minToh = ParseUtils.parseIntString("EgoItem", record.minToH(), line, filename, "min combat to hit", NO_MINIMUM);
            int minTod = ParseUtils.parseIntString("EgoItem", record.minToD(), line, filename, "min combat to damage", NO_MINIMUM);
            int minToa = ParseUtils.parseIntString("EgoItem", record.minToA(), line, filename, "min combat to AC",NO_MINIMUM);
            Activation activation = null;
            if (!record.act().isEmpty()) {
                // An unknown name leaves this null with no error, as C's findact answers NULL.
                activation = ObjectRegistry.lookupActivation(record.act());
            }
            Random time = Random.Zero();
            if (!record.timeout().isEmpty()) {
                time = Random.parseStr(record.timeout());
                if (time == null) {
                    throw createError("an invalid time dice value: ", line, filename, record.timeout());
                }
            }
            String desc = record.desc().isEmpty() ? null : record.desc();
            
            boolean hasBeenSeen = false;

            items.add(new EgoItem(name, desc, index,
                    cost, oFlags, oFlagsOff, kFlags,
                    modifiers, minModifiers, elInfo, brands,
                    slays, curses, rating, commonness, lower,
                    upper, possItems, toH, toD, toA, minToh,
                    minTod, minToa, activation, time, hasBeenSeen));
            index++;
        }

        return items;
    }

    /**
     * Logs a fatal message and builds the {@link DataFileParseException} that ends the load, so
     * every failed field in {@link #assemble} reports itself the same way. The message reads
     * {@code Ego Item starting at line: N of file: F has <errorType><value>}, where {@code N} is
     * the line of the record's {@code name:} line and not of the field that failed. The caller
     * writes any separator between the description and the value into {@code errorType}, because
     * this method adds none.
     *
     * <p>Function createError coded before 261216, commented in full on 261216.
     *
     * @param errorType the description of what is wrong, which follows the word "has" in the message
     * @param line      the line of the record's {@code name:} line
     * @param filename  the file the record was read from
     * @param value     the offending text, appended to {@code errorType} as given
     * @return the exception for the caller to throw; it is built here and not thrown here
     */
    private static DataFileParseException createError(String errorType, int line, String filename, String value) {
        String msg = "Ego Item starting at line: "  + line + " of file: " + filename +
                " has " + errorType + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}