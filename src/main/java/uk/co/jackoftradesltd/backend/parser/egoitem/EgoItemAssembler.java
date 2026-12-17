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
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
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
 * <p>Class EgoItemAssembler coded before 260915, commented in full on 261217 (first commented
 * 261024; earlier update 261216).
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
     * when it starts a record. Here {@link EgoItem}'s own constructor holds the same 255 for a
     * record with no {@code min-combat:} line, and {@link #parseMinCombat} passes this copy to
     * {@link ParseUtils#parseIntString} as the figure for empty text. That default never fires:
     * the {@code INTEGER} rule of {@code EgoItemsLexer.g4} needs at least one digit, so the
     * grammar cannot hand over an empty figure, and C cannot either, since {@code parser_parse} in
     * {@code parser.c} cuts the line with {@code strtok} and ends the load with
     * {@code PARSE_ERROR_MISSING_FIELD} when a field is missing. It is a marker and not a bonus: an
     * ego whose floor is 255 has no floor.
     *
     * <p>Field NO_MINIMUM coded before 261216, commented in full on 261217 (empty-text default
     * described as unreachable on 261217; earlier update on 261216).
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
     * text that does not fit. A string of 39 characters is the longest that loads, so
     * {@link #parseValues} refuses a length of this value or more, not only one above it. The
     * limit belongs to the dice of a {@code values:} modifier alone. A {@code RES_} figure in the
     * same directive is read by {@code grab_index_and_int}, which has no buffer, so it meets no
     * length test here. {@code time:} goes through {@code parse_random} in {@code parser.c}, which
     * has no length limit either, so {@link #parseTime} does not test it.
     *
     * <p>Field DICE_STRING_MAX_LENGTH coded before 261216, commented in full on 261217 (limit
     * narrowed to modifier dice on 261217; {@code time:} note added on 261217).
     */
    private static final int DICE_STRING_MAX_LENGTH = 40;
    
    /**
     * The name of the thing being assembled, which opens every failure message ({@code Ego Item at
     * line: N of file: F has ...}) and is passed to {@link ParseUtils#parseIntString} so its
     * messages open the same way.
     *
     * <p>Field EGO_ITEM_NAME coded before 261217, commented in full on 261217.
     */
    private static final String EGO_ITEM_NAME = "Ego Item";

    /**
     * Builds one {@link EgoItem} from each record's directives, in file order, and numbers the
     * finished list. Each directive goes to the {@code parse*} method for its name, and each of
     * those follows the matching {@code parse_ego_*} handler in {@code obj-init.c}.
     *
     * <p><b>Stopping the load.</b> A directive that cannot be resolved (an unknown directive name,
     * a wrong count of values, an unknown tvalue, svalue, flag, modifier, element, brand, slay or
     * curse name, a bad number or dice string, an {@code alloc:} depth outside 0 to 255) throws a
     * {@link DataFileParseException} that names the line of that directive and the file, as C ends
     * the load at {@code p->lineno} on the first parse error. No record is skipped, so an ego's
     * index is its place in the file counted from 0, as {@code finish_parse_ego} numbers it.
     *
     * <p><b>Order within a record.</b> A record is its directives in file order, and the grammar
     * puts {@code name:} first. A directive other than {@code name:} met before a name is refused
     * ({@link #checkForName}). When a record's directives are done its brand and slay sets are put
     * into registry order ({@link #orderBrands}, {@link #orderSlay}), which C holds them in.
     *
     * <p><b>Absent directives.</b> A directive a record leaves out keeps the value {@link EgoItem}'s
     * constructor gives, which is the value C's zeroed record holds: zero dice for {@code combat:}
     * and {@code time:}, 255 ({@code NO_MINIMUM}) for the three {@code min-combat:} floors, no
     * activation and no description ({@code null}). An {@code act:} line naming an unknown
     * activation also leaves {@code null}, with no error ({@link #parseActivation}).
     *
     * <p><b>Indexing.</b> {@code finish_parse_ego} allocates {@code e_max + 1} slots, leaves the
     * last one blank, and counts {@code e_max} one higher than the number of egos. The list built
     * here holds only the real egos, so its size is the count of records and no blank slot exists
     * (the accepted deviation of 261009 on blank slots, with no registry of its own to record it
     * on: the list goes to the caller).
     *
     * <p>Function assemble coded before 260915, commented in full on 261217 (rewritten on 261217
     * for the directive form of the parse record; earlier updates 261105 and 261216).
     *
     * @param records  the raw ego-item records from the grammar, in file order
     * @param filename the file the records were read from, named in the message of a failure
     * @return the assembled ego items, one per record, in file order, numbered from 0
     * @throws DataFileParseException if any directive of any record cannot be resolved
     */
    @Override
    public List<EgoItem> assemble(@NotNull List<EgoItemParseRecord> records,
                                    String filename) {
        List<EgoItem> items = new ArrayList<>();

        for (EgoItemParseRecord record : records) {
            EgoItem egoItem = new EgoItem();
            for (Directive directive : record.directives()) {
                String directiveName = directive.name();
                if (!directiveName.equals("name"))
                    checkForName(egoItem, directive, filename);

                switch (directiveName) {
                    case "name" ->       parseName(directive, filename, egoItem);
                    case "info" ->       parseInfo(directive, filename, egoItem);
                    case "alloc" ->      parseAlloc(directive, filename, egoItem);
                    case "combat" ->     parseCombat(directive, filename, egoItem);
                    case "min-combat" -> parseMinCombat(directive, filename, egoItem);
                    case "type" ->       parseType(directive, filename, egoItem);
                    case "item" ->       parseItem(directive, filename, egoItem);
                    case "flags" ->      parseFlag(directive, filename, egoItem);
                    case "flags-off" ->  parseFlagOff(directive, filename, egoItem);
                    case "values" ->     parseValues(directive, filename, egoItem);
                    case "min-values" -> parseMinValues(directive, filename, egoItem);
                    case "act" ->        parseActivation(directive, filename, egoItem);
                    case "time" ->       parseTime(directive, filename, egoItem);
                    case "brand" ->      parseBrand(directive, filename, egoItem);
                    case "slay" ->       parseSlay(directive, filename, egoItem);
                    case "curse" ->      parseCurse(directive, filename, egoItem);
                    case "desc" ->       parseDesc(directive, filename, egoItem);
                    default ->           throw createError("an unknown directive: ", directive.line(), filename, directiveName);
                }
            }
            
            orderBrands(egoItem);
            orderSlay(egoItem);
            
            items.add(egoItem);
        }
        
        int egoIndex = 0;
        for (EgoItem item : items) {
            item.setEgoIndex(egoIndex);
            egoIndex++;
        }
        
        return items;
    }
    
    /**
     * Handles one {@code desc:} line, the port of {@code parse_ego_desc} in {@code obj-init.c}.
     * C appends the line's text to the ego's {@code text} with {@code string_append}, so several
     * lines run together with nothing between them. The same happens here, and an ego with no
     * {@code desc:} line keeps {@code null} text.
     *
     * <p>Function parseDesc coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code desc} directive, with one value
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its text grows by the line
     * @throws DataFileParseException if the directive does not have exactly one value
     */
    private void parseDesc(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 1, "desc");
        
        String toAppend = directive.values().getFirst();
        String oldString = egoItem.getText();
        if (oldString == null) oldString = "";
        if (toAppend == null) toAppend = "";
        
        egoItem.setText(oldString + toAppend);
    }
    
    /**
     * Handles one {@code curse:} line, the port of {@code parse_ego_curse} in {@code obj-init.c}.
     * C finds the name among the curses with {@code streq}, so the match is case-sensitive, and
     * ends the load if there is none. It then keeps the power only when it is above 0: a power of
     * 0 or below is ignored, and never removes an earlier line for the same curse. A later line
     * with a power above 0 replaces an earlier one. The power is read in base 0, as
     * {@code parser_getint} reads it.
     *
     * <p>C keeps nothing but the power, so the {@link CurseData} stored here has a timeout of 0.
     * C rolls the timeout from the curse's own {@code time:} line when the curse is put on an
     * object. C's name loop starts at index 1 and skips the blank record in slot 0; the registry
     * here holds only real records, so there is nothing to skip (the blank-slot deviation of
     * 261009 on {@link ObjectRegistry}).
     *
     * <p>Function parseCurse coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code curse} directive: the curse name, then the power
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its curses gain the line's curse when the power is above 0
     * @throws DataFileParseException if the directive does not have two values, the name is not a
     *                                curse, or the power is not a number
     */
    private void parseCurse(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 2, "curse");
        
        String curseName = directive.values().getFirst();
        String powerStr  = directive.values().getLast();
        
        Curse curse = ObjectRegistry.lookupCurse(curseName);
        if (curse == null) {
            throw createError("an unknown curse: ", directive.line(), filename, curseName);
        }
        
        int power = ParseUtils.parseIntString(EGO_ITEM_NAME, powerStr, directive.line(), filename, "curse power");
        
        // C only adds a curse that has power; a power of 0 or below is dropped with no error.
        // The timeout is 0 because C keeps the power alone.
        if (power > 0) {
            CurseData curseData = new CurseData(power, 0);
            Map<Curse, CurseData> curses = egoItem.getCurses();
            Map<Curse, CurseData> newMap = new TreeMap<>(Curse.CURSE_ORDER);
            for (Curse c : curses.keySet()) {
                newMap.put(c, curses.get(c));
            }
            newMap.put(curse, curseData);
            egoItem.setCurses(newMap);
        }
    }
    
    /**
     * Handles one {@code slay:} line, the port of {@code parse_ego_slay} in {@code obj-init.c}.
     * C finds the code among the slays with {@code streq}, so the match is case-sensitive, ends
     * the load if there is none, and sets one flag per slay, so a repeated code changes nothing.
     * The slay is added to the ego's set here. The set is put into registry order afterwards by
     * {@link #orderSlay}, because the order the lines were written in is not C's order. C's loop
     * starts at index 1 and skips the blank record in slot 0; the registry here holds only real
     * records (the blank-slot deviation of 261009 on {@link ObjectRegistry}).
     *
     * <p>Function parseSlay coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code slay} directive, with one value: the slay's code
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its slays gain the named slay
     * @throws DataFileParseException if the directive does not have exactly one value or the code
     *                                names no slay
     */
    private void parseSlay(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 1, "slay");

        String slayStr = directive.values().getFirst();
        Slay slay = ObjectRegistry.lookupSlay(slayStr);

        if (slay == null) {
            throw createError("an unknown slay name: ", directive.line(), filename, slayStr);
        }

        Set<Slay> slays = egoItem.getSlays();
        Set<Slay> newSet = new LinkedHashSet<>();
        newSet.addAll(slays);
        newSet.add(slay);
        egoItem.setSlays(newSet);
    }

    /**
     * Puts the ego's slays into registry order, which is the order C holds them in. C keeps a flag
     * per slay index and walks the table by index, and the table runs in the reverse of the order
     * the slays are written in {@code slay.txt}, so the order the ego's own {@code slay:} lines
     * came in does not show. The set is rebuilt by walking {@link ObjectRegistry#getSlays()} and
     * keeping the ones the ego has.
     *
     * <p>Function orderSlay coded before 261217, commented in full on 261217.
     *
     * @param egoItem the ego whose slays are put in order; its slay set is replaced
     */
    private void orderSlay(EgoItem egoItem) {
        // Walk the registry, not the ego's own set: registry order is C's index order.
        Set<Slay> slaySet = new LinkedHashSet<>();
        Set<Slay> currentSlays = egoItem.getSlays();
        
        for (Slay slay : ObjectRegistry.getSlays()) {
            if (currentSlays.contains(slay))
                slaySet.add(slay);
        }
        
        egoItem.setSlays(slaySet);
    }
    
    /**
     * Handles one {@code brand:} line, the port of {@code parse_ego_brand} in {@code obj-init.c}.
     * C finds the code among the brands with {@code streq}, so the match is case-sensitive, ends
     * the load if there is none, and sets one flag per brand, so a repeated code changes nothing.
     * The brand is added to the ego's set here, and {@link #orderBrands} puts the set into
     * registry order afterwards. C's loop starts at index 1 and skips the blank record in slot 0;
     * the registry here holds only real records (the blank-slot deviation of 261009 on
     * {@link ObjectRegistry}).
     *
     * <p>Function parseBrand coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code brand} directive, with one value: the brand's code
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its brands gain the named brand
     * @throws DataFileParseException if the directive does not have exactly one value or the code
     *                                names no brand
     */
    private void parseBrand(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 1, "brand");
        
        String brandStr = directive.values().getFirst();
        Brand brand = ObjectRegistry.lookupBrandCode(brandStr);
        
        if (brand == null) {
            throw createError("an unknown brand name: ", directive.line(), filename, brandStr);
        }
        
        Set<Brand> brands = egoItem.getBrands();
        Set<Brand> newSet = new LinkedHashSet<>();
        newSet.addAll(brands);
        newSet.add(brand);
        egoItem.setBrands(newSet);
    }
    
    /**
     * Puts the ego's brands into registry order, which is the order C holds them in. C keeps a
     * flag per brand index and walks the table by index, and the table runs in the reverse of the
     * order the brands are written in {@code brand.txt}, so the order the ego's own {@code brand:}
     * lines came in does not show. The set is rebuilt by walking {@link ObjectRegistry#getBrands()}
     * and keeping the ones the ego has.
     *
     * <p>Function orderBrands coded before 261217, commented in full on 261217.
     *
     * @param egoItem the ego whose brands are put in order; its brand set is replaced
     */
    private void orderBrands(EgoItem egoItem) {
        // Walk the registry, not the ego's own set: registry order is C's index order.
        Set<Brand> brandSet = new LinkedHashSet<>();
        Set<Brand> currentBrands = egoItem.getBrands();
        
        for (Brand brand : ObjectRegistry.getBrands()) {
            if (currentBrands.contains(brand))
                brandSet.add(brand);
        }
        
        egoItem.setBrands(brandSet);
    }
    
    /**
     * Handles one {@code time:} line, the port of {@code parse_ego_time} in {@code obj-init.c}.
     * C reads the dice with {@code parser_getrand}, whose {@code parse_random} in {@code parser.c}
     * refuses text it cannot read ({@code PARSE_ERROR_NOT_RANDOM}) and has no length limit, so
     * this method refuses such text and tests no length. An ego with no {@code time:} line keeps
     * the zero dice {@link EgoItem}'s constructor gives. A repeated line replaces the earlier one.
     *
     * <p>Function parseTime coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code time} directive, with one value: the dice
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its recharge time is set
     * @throws DataFileParseException if the directive does not have exactly one value or the dice
     *                                cannot be read
     */
    private void parseTime(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 1, "time");
    
        String timeString = directive.values().getFirst();
        
        Random timeRandom = Random.parseStr(timeString);
        
        if (timeRandom == null) {
            throw createError("an illegal time value: ", directive.line(), filename, timeString);
        }
        
        egoItem.setTime(timeRandom);
    }
    
    /**
     * Handles one {@code act:} line, the port of {@code parse_ego_act} in {@code obj-init.c}. C
     * stores {@code findact(name)}, and {@code findact} answers {@code NULL} for a name that is
     * not an activation, so an unknown name is not an error: the ego simply has no activation. The
     * same happens here, and the match is exact, as {@code streq} makes it in C. A repeated line
     * replaces the earlier one, and an unknown name in a later line clears an earlier good one.
     *
     * <p>Function parseActivation coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code act} directive, with one value: the activation's name
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its activation is set, possibly to {@code null}
     * @throws DataFileParseException if the directive does not have exactly one value
     */
    private void parseActivation(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 1, "activation (act)");
        
        String activationName = directive.values().getFirst();
        
        Activation activation = ObjectRegistry.lookupActivation(activationName);
        
        egoItem.setActivation(activation);
    }
    
    /**
     * Handles one {@code min-values:} line, the port of {@code parse_ego_min_val} in
     * {@code obj-init.c}. The directive's values are pairs: a modifier name, then the text between
     * its brackets. C reads each pair with {@code grab_int_value}, so the bracket must hold one
     * optional sign and digits only, read with {@code strtol} in base 10, and a figure at or past
     * {@code INT_MIN} or {@code INT_MAX} is refused ({@code find_value_arg} in {@code datafile.c}).
     * An empty bracket is 0. A name that is not a modifier ends the load, a repeated name keeps
     * its last figure, and the figure is kept whole, with no narrowing.
     *
     * <p>The clamp in {@link ParseUtils#parseIntString} marks an out-of-range figure with
     * {@code Integer.MIN_VALUE} or {@code Integer.MAX_VALUE}, and this method refuses those two
     * values, as C does.
     *
     * <p>Function parseMinValues coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code min-values} directive: name and figure, repeated
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its minimum modifiers gain the pairs
     * @throws DataFileParseException if the values are not in pairs, a name is not a modifier, or
     *                                a figure is not a base-10 integer inside the range
     */
    private void parseMinValues(Directive directive, String filename, EgoItem egoItem) {
        if (directive.values().size() % 2 != 0)
            throw createError("an odd number of min-values directives: ", directive.line(), filename,
                    Integer.toString(directive.values().size()));
        
        Map<ObjectModifier, Integer> modifiers = egoItem.getMinModifiers();
        
        for (int index = 0; index < directive.values().size() / 2; index++) {
            String keyStr = directive.values().get(index * 2);
            String valStr = directive.values().get(index * 2 + 1);
            
            ObjectModifier om = ObjectModifier.lookupNoSentinel(keyStr);
            if (om == null) {
                throw createError("an illegal min-modifier name: ", directive.line(), filename, keyStr);
            }
            
            if (valStr.isEmpty()) valStr = "0";
            if (ParseUtils.nonDigitFound(valStr, ParseUtils.Radix.DECIMAL)) {
                throw createError("a non-digit found in an integer value: ", directive.line(), filename, valStr);
            }
            int valInt = ParseUtils.parseIntString(EGO_ITEM_NAME, valStr, directive.line(), filename, "min-modifier", ParseUtils.Radix.DECIMAL);
            if (valInt == Integer.MAX_VALUE || valInt == Integer.MIN_VALUE) {
                throw createError("an out of range value: ", directive.line(), filename, valStr);
            }
             
            modifiers.put(om, valInt);
        }
        
        egoItem.setMinModifiers(modifiers);
    }

    /**
     * Handles one {@code values:} line, the port of {@code parse_ego_values} in
     * {@code obj-init.c}. The directive's values are pairs: a name, then the text between its
     * brackets. C tries two readings of each token. {@code grab_rand_value} takes a modifier name
     * with a dice string, and {@code grab_index_and_int} takes {@code RES_<element>} with an
     * integer, which it stores as that element's {@code res_level}. Here a name that starts with
     * {@code RES_} is the second kind and every other name is the first.
     *
     * <p>A {@code RES_} figure follows the same rules as a {@code min-values:} figure (base 10, one
     * optional sign, digits only, {@code INT_MIN} and {@code INT_MAX} refused). It is then stored
     * the way C stores it in the {@code int16_t res_level} of {@code struct element_info}, so it
     * keeps only its low 16 bits ({@code 40000} becomes {@code -25536}). The element name must be
     * one of C's, so {@code NONE} and {@code MAX} are refused. A modifier name must be one of C's
     * modifier names too, with the same refusal, and its dice text must be one {@link Random} can
     * read. A modifier's bracket of {@link #DICE_STRING_MAX_LENGTH} characters or more is refused,
     * because C's {@code char dice_string[40]} in {@code grab_rand_value} cannot hold it. The limit
     * belongs to the dice reading only, so a {@code RES_} figure of any length loads, as in C, so
     * long as it is digits (leading zeros can make one 40 characters or more). A repeated key
     * keeps its last line.
     *
     * <p>Function parseValues coded before 261217, commented in full on 261217 (length limit
     * moved into the modifier branch on 261217).
     *
     * @param directive the {@code values} directive: name and bracket text, repeated
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its modifiers and element resistances gain the pairs
     * @throws DataFileParseException if the values are not in pairs, a name is not a modifier or
     *                                element, or a bracket cannot be read
     */
    private void parseValues(Directive directive, String filename, EgoItem egoItem) {
        if (directive.values().size() % 2 != 0)
            throw createError("an odd number of values directives: ", directive.line(), filename, 
                    Integer.toString(directive.values().size()));
        
        Map<ObjectModifier, Random> modifiers = egoItem.getModifiers();
        Map<ElementEnum, ElementInfo> elInfo = egoItem.getElInfo();
        
        for (int index = 0; index < directive.values().size() / 2; index++) {
            String keyStr = directive.values().get(index * 2);
            String valStr = directive.values().get(index * 2 + 1);
            
            boolean isElement = keyStr.startsWith("RES_");
            
            if (isElement) {
                String key = keyStr.substring("RES_".length());
                ElementEnum element = ElementEnum.lookupNoSentinel(key);
                if (element == null) {
                    throw createError("an illegal element name: ", directive.line(), filename, keyStr);
                }
                
                if (ParseUtils.nonDigitFound(valStr, ParseUtils.Radix.DECIMAL)) {
                    throw createError("a non-digit found in what should be an integer: ", directive.line(),
                            filename, valStr);
                }
                
                int valInt = ParseUtils.parseIntString(EGO_ITEM_NAME, valStr, directive.line(), filename, "modifier value", ParseUtils.Radix.DECIMAL);
                
                if (valInt == Integer.MAX_VALUE || valInt == Integer.MIN_VALUE) {
                    throw createError("an out of bounds value: ", directive.line(), filename, keyStr);
                }
                
                // C stores res_level in an int16_t, so only the low 16 bits are kept.
                short valShort = (short) valInt;
                
                ElementInfo info = elInfo.computeIfAbsent(element, k -> new ElementInfo());
                info.setResLevel(valShort);
            } else {
                ObjectModifier om = ObjectModifier.lookupNoSentinel(keyStr);
                if (om == null) {
                    throw createError("an illegal modifier name: ", directive.line(), filename, keyStr);
                }

                if (valStr.length() >= DICE_STRING_MAX_LENGTH) {
                    throw createError("a modifier dice value that is too long: ", directive.line(), filename, valStr);
                }
                
                Random valRdm = Random.parseStr(valStr);

                if (valRdm == null) {
                    throw createError("an illegal property value for property: ", directive.line(), filename,
                            keyStr + " [" + valStr + "]");
                }
                
                modifiers.put(om, valRdm);
            }
        }
        
        egoItem.setModifiers(modifiers);
        egoItem.setElInfo(elInfo);
    }

    /**
     * Handles one {@code flags-off:} line, the port of {@code parse_ego_flags_off} in
     * {@code obj-init.c}. C takes object flags only, sets each into the ego's {@code flags_off},
     * and ends the load on the first token that is not an object flag, so a kind flag or an
     * element flag is refused there, and here too. {@code NONE} is refused, as C's flag lookup
     * starts after it.
     * The list may be empty, as C's optional field allows.
     *
     * <p>Function parseFlagOff coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code flags-off} directive: one value per flag
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its {@code flags_off} gain each flag
     * @throws DataFileParseException if a token is not an object flag
     */
    private void parseFlagOff(Directive directive, String filename, EgoItem egoItem) {
        for (String flag : directive.values()) {
            boolean isOFlag = ObjectFlag.isFlagNoSentinel(flag);

            if (isOFlag) {
                Flag<ObjectFlag> oFlags = egoItem.getFlagsOff();
                oFlags.grab(flag, ObjectFlag::lookupNoSentinel);
                egoItem.setFlagsOff(oFlags);
            } else
                throw createError("an unknown object flag: ", directive.line(), filename, flag);
        }
    }

    /**
     * Handles one {@code flags:} line, the port of {@code parse_ego_flags} in {@code obj-init.c}.
     * C tries every token as an object flag, a kind flag and an element flag, applies each reading
     * that matches, and ends the load on a token that matches none of them. The same happens here.
     * {@code NONE} is refused as an object or kind flag, as C's flag lookup starts after it, and
     * {@code MAX} is accepted, as C's tables carry it.
     *
     * <p>A token is an element flag when the text before its first underscore is a leading part of
     * {@code IGNORE} or {@code HATES} and the rest names an element ({@link
     * ParseUtils#isElementNoSentinel}). {@code grab_element_flag} compares that text with
     * {@code strncmp} over its own length, so {@code IGN_FIRE} and {@code H_FIRE} count. The
     * element names {@code NONE} and {@code MAX} are refused, since C's element names carry
     * neither. The list may be empty, as C's optional field allows.
     *
     * <p>Function parseFlag coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code flags} directive: one value per flag
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its object flags, kind flags and element info gain the flags
     * @throws DataFileParseException if a token matches no object, kind or element flag
     */
    private void parseFlag(Directive directive, String filename, EgoItem egoItem) {
        for (String flag : directive.values()) {
            boolean isOFlag = ObjectFlag.isFlagNoSentinel(flag);
            boolean isKFlag = ObjectKindFlag.isFlagNoSentinel(flag);
            boolean isEFlag = ParseUtils.isElementNoSentinel(flag);

            if (isEFlag || isKFlag || isOFlag) {
                if (isOFlag) {
                    Flag<ObjectFlag> oFlags = egoItem.getFlags();
                    oFlags.grab(flag, ObjectFlag::lookupNoSentinel);
                    egoItem.setFlags(oFlags);
                }

                if (isKFlag) {
                    Flag<ObjectKindFlag> kFlags = egoItem.getKindFlags();
                    kFlags.grab(flag, ObjectKindFlag::lookupNoSentinel);
                    egoItem.setKindFlags(kFlags);
                }

                if (isEFlag) {
                    Map<ElementEnum, ElementInfo> eInfo = egoItem.getElInfo();
                    ParseUtils.grabElementFlag(eInfo, flag);
                    egoItem.setElInfo(eInfo);
                }
            } else
                throw createError("an unknown flag: ", directive.line(), filename, flag);
        }
    }
    
    /**
     * Handles one {@code item:} line, the port of {@code parse_ego_item} in {@code obj-init.c}. The
     * line names one object kind by tvalue and svalue, and that kind is added to the ego's list of
     * eligible kinds. C's {@code tval_find_idx} and {@code lookup_sval} take a number where a name
     * is expected, so {@code item:9:3} names a kind by two numbers (a tvalue number at or above
     * {@code TV_MAX} is no tvalue); {@link TValue#fromName(String)} and
     * {@link ObjectRegistry#lookupObjectKind(TValue, String)} do the same here, the latter once the
     * kinds have been numbered. C then reads {@code lookup_kind(tval, sval)->kidx} without a null
     * test, so a number that names no kind crashes C where this method throws, as the project does
     * for every C crash on a data file.
     *
     * <p>C pushes each kind on the head of {@code poss_items}, so the list ends up in the reverse
     * of the order the lines were written in. {@code addFirst} does the same here.
     *
     * <p>Function parseItem coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code item} directive: the tvalue, then the svalue
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; the kind goes on the front of its eligible kinds
     * @throws DataFileParseException if the directive does not have two values, the tvalue is
     *                                unknown, or no kind has that tvalue and svalue
     */
    private void parseItem(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 2, "item");
        
        String tValStr = directive.values().getFirst();
        String sValStr = directive.values().getLast();

        TValue tValue = TValue.fromName(tValStr);
        if (tValue == null) {
            throw createError("an invalid tValue value for type: ", directive.line(), filename, tValStr);
        }
        
        // -1 means the svalue is a name, not a number; a real svalue is never negative.
        int sValInt = -1;
        if (ParseUtils.onlyDigits(sValStr)) {
            sValInt = ParseUtils.parseIntString(EGO_ITEM_NAME, sValStr, directive.line(), filename, "sVal");
        }
        
        ObjectKind kind;
        if (sValInt == -1)
            kind = ObjectRegistry.lookupObjectKind(tValue, sValStr);
        else
            kind = ObjectRegistry.lookupObjectKind(tValue, sValInt);
        
        if (kind == null) {
            throw createError("no object for the type tValue: ", directive.line(), filename, 
                    tValStr + " and sValue: " + sValStr);
        }

        // C pushes each kind on the head of poss_items, so each new kind goes on the front.
        List<ObjectKind> kinds = egoItem.getPossItems();
        kinds.addFirst(kind);
        egoItem.setPossItems(kinds);
    }
    
    /**
     * Handles one {@code type:} line, the port of {@code parse_ego_type} in {@code obj-init.c}. The
     * line names a tvalue, and every object kind with that tvalue is added to the ego's list of
     * eligible kinds. C walks {@code k_info} in table order and pushes each match on the head of
     * {@code poss_items}, so the kinds of one {@code type:} line end up in reverse table order and
     * the whole list is the reverse of the order the lines were written in. The loop below does the
     * same with {@code addFirst}. A tvalue number is accepted where a name is expected
     * ({@code tval_find_idx}), as {@link #parseItem} describes. C ends the load on a tvalue that
     * is unknown ({@code PARSE_ERROR_UNRECOGNISED_TVAL}) or has no kinds
     * ({@code PARSE_ERROR_NO_KIND_FOR_EGO_TYPE}), and so does this method.
     *
     * <p>Function parseType coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code type} directive, with one value: the tvalue
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; the tvalue's kinds go on the front of its eligible kinds
     * @throws DataFileParseException if the directive does not have exactly one value, the tvalue
     *                                is unknown, or no object kind has it
     */
    private void parseType(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 1, "type");
        
        String typeStr = directive.values().getFirst();
        
        TValue tValue = TValue.fromName(typeStr);
        if (tValue == null) {
            throw createError("an invalid tValue value for type: ", directive.line(), filename, typeStr);
        }
        
        List<ObjectKind> kinds = ObjectRegistry.lookupObjectKind(tValue);
        if (kinds.isEmpty()) {
            throw createError("no object kinds for type: ", directive.line(), filename, typeStr);
        }
        
        // Table order in, reverse table order out: each kind goes on the front, as C's head-push does.
        List<ObjectKind> possKinds = egoItem.getPossItems();
        for (ObjectKind kind : kinds) {
            possKinds.addFirst(kind);
        }
        egoItem.setPossItems(possKinds);
    }
    
    /**
     * Handles one {@code min-combat:} line, the port of {@code parse_ego_min} in
     * {@code obj-init.c}. The three figures are the floors on the to-hit, to-damage and to-AC
     * bonuses, read with {@code parser_getint}, which is {@code strtol} in base 0. A floor of 255
     * ({@link #NO_MINIMUM}) means no floor. A repeated line replaces the earlier one, and an ego
     * with no line keeps the 255 {@link EgoItem}'s constructor gives. Each call passes 255 as the
     * figure for empty text, but the grammar never hands over an empty figure and C refuses a
     * missing one, so that default does not fire (see {@link #NO_MINIMUM}).
     *
     * <p>Function parseMinCombat coded before 261217, commented in full on 261217 (empty-text
     * claim corrected on 261217).
     *
     * @param directive the {@code min-combat} directive: the to-hit, to-damage and to-AC floors
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its three floors are set
     * @throws DataFileParseException if the directive does not have three values or a figure is
     *                                not a number
     */
    private void parseMinCombat(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 3, "minimum combat");
        
        int toH = ParseUtils.parseIntString(EGO_ITEM_NAME, directive.values().getFirst(), directive.line(), filename, "minimum to hit", NO_MINIMUM);
        int toD = ParseUtils.parseIntString(EGO_ITEM_NAME, directive.values().get(1), directive.line(), filename, "minimum to damage", NO_MINIMUM);
        int toA = ParseUtils.parseIntString(EGO_ITEM_NAME, directive.values().getLast(), directive.line(), filename, "minimum to AC", NO_MINIMUM);
        
        egoItem.setMinToHit(toH);
        egoItem.setMinToDam(toD);
        egoItem.setMinToAC(toA);
    }
    
    /**
     * Handles one {@code combat:} line, the port of {@code parse_ego_combat} in
     * {@code obj-init.c}. The three values are the to-hit, to-damage and to-AC dice. C reads each
     * with {@code parser_getrand}, whose {@code parse_random} in {@code parser.c} refuses text it
     * cannot read ({@code PARSE_ERROR_NOT_RANDOM}) and so ends the load. This method refuses the
     * line when any of the three cannot be read, and the message gives all three. An ego with no
     * {@code combat:} line keeps the zero dice {@link EgoItem}'s constructor gives, and a repeated
     * line replaces the earlier one.
     *
     * <p>Function parseCombat coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code combat} directive: the to-hit, to-damage and to-AC dice
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its three bonus dice are set
     * @throws DataFileParseException if the directive does not have three values or any dice
     *                                cannot be read
     */
    private void parseCombat(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 3, "combat");
        
        Random toH = Random.parseStr(directive.values().getFirst());
        Random toD = Random.parseStr(directive.values().get(1));
        Random toA = Random.parseStr(directive.values().getLast());
        
        if (toH == null || toD == null || toA == null) {
            throw createError("an incorrect to-H, to-D or to AC value: ", directive.line(), filename,
                    "to-H: " + directive.values().getFirst() +
                    " to-D: " + directive.values().get(1) +
                    " to-A: " + directive.values().getLast());
        }
        
        egoItem.setToHit(toH);
        egoItem.setToDam(toD);
        egoItem.setToAC(toA);
    }
    
    /**
     * Handles one {@code alloc:} line, the port of {@code parse_ego_alloc} in {@code obj-init.c}.
     * The three values are the commonness, the shallowest depth and the deepest depth, written
     * {@code alloc:<commonness>:<min> to <max>}. C reads the commonness with {@code parser_getint},
     * which is {@code strtol} in base 0, and the two depths with {@code grab_int_range}, which
     * reads base 10. C ends the load with {@code PARSE_ERROR_OUT_OF_BOUNDS} when either depth is
     * above 255 or below 0, and so does this method ({@link #ALLOC_BOUND}). A minimum above the
     * maximum is not an error. The upper depth is tested first here, so a line with both depths
     * wrong is reported for the upper one. The grammar has already split the range into its two
     * figures, so C's {@code PARSE_ERROR_INVALID_ALLOCATION} for a badly shaped range is the
     * grammar's to raise.
     *
     * <p>Function parseAlloc coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code alloc} directive: the commonness, the minimum depth and the maximum depth
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its commonness and depth range are set
     * @throws DataFileParseException if the directive does not have three values, a figure is not
     *                                a number, or a depth is outside 0 to 255
     */
    private void parseAlloc(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 3, "alloc");
        
        String commStr = directive.values().getFirst();
        String minStr  = directive.values().get(1);
        String maxStr  = directive.values().getLast();
        
        int comm = ParseUtils.parseIntString(EGO_ITEM_NAME, commStr, directive.line(), filename, "commonness");
        int max  = ParseUtils.parseIntString(EGO_ITEM_NAME, maxStr,  directive.line(), filename, "max alloc", ParseUtils.Radix.DECIMAL);
        if (0 > max || max > ALLOC_BOUND)
            throw createError("an out of bounds alloc upper bound: ", directive.line(), filename, maxStr);
        
        int min  = ParseUtils.parseIntString(EGO_ITEM_NAME, minStr,  directive.line(), filename, "min alloc", ParseUtils.Radix.DECIMAL);
        if (0 > min || min > ALLOC_BOUND)
            throw createError("an out of bounds alloc lower bound: ", directive.line(), filename, minStr);
        
        egoItem.setAllocProb(comm);
        egoItem.setAllocMax(max);
        egoItem.setAllocMin(min);
    }
    
    /**
     * Handles one {@code info:} line, the port of {@code parse_ego_info} in {@code obj-init.c}. The
     * two values are the cost and the rating, read with {@code parser_getint}, which is
     * {@code strtol} in base 0. A repeated line replaces the earlier one, and an ego with no
     * {@code info:} line holds 0 for both.
     *
     * <p>Function parseInfo coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code info} directive: the cost, then the rating
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its cost and rating are set
     * @throws DataFileParseException if the directive does not have two values or a figure is not
     *                                a number
     */
    private void parseInfo(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 2, "info");
        String costStr = directive.values().getFirst();
        String ratingStr = directive.values().getLast();
        
        int cost = ParseUtils.parseIntString(EGO_ITEM_NAME, costStr, directive.line(), filename, "cost");
        int rating = ParseUtils.parseIntString(EGO_ITEM_NAME, ratingStr, directive.line(), filename, "rating");
        
        egoItem.setCost(cost);
        egoItem.setRating(rating);
    }
    
    /**
     * Handles a {@code name:} line, the part of {@code parse_ego_name} in {@code obj-init.c} that
     * sets the name. C also allocates the new record there and sets the three {@code min-combat:}
     * floors to {@code NO_MINIMUM}; here {@link #assemble} creates the record, and
     * {@link EgoItem}'s constructor holds the floors.
     *
     * <p>Function parseName coded before 261217, commented in full on 261217.
     *
     * @param directive the {@code name} directive, with one value: the ego's name
     * @param filename  the file being read, named in a failure message
     * @param egoItem   the ego being built; its name is set
     * @throws DataFileParseException if the directive does not have exactly one value
     */
    private void parseName(Directive directive, String filename, EgoItem egoItem) {
        checkStart(directive, filename, 1, "name");
        egoItem.setName(directive.values().getFirst());
    }

    /**
     * Refuses a directive that arrives before the record's {@code name:}, the port of the
     * {@code if (!e) return PARSE_ERROR_MISSING_RECORD_HEADER} test that opens every
     * {@code parse_ego_*} handler except {@code parse_ego_name}. C tests whether any record has
     * been started in the file, and this method tests whether the current ego has a name. The
     * grammar starts every record with {@code name:} and its text cannot be empty, so this
     * method fires only for a hand-built record.
     *
     * <p>Function checkForName coded before 261217, commented in full on 261217.
     *
     * @param item      the ego being built
     * @param directive the directive about to be handled
     * @param filename  the file being read, named in a failure message
     * @throws DataFileParseException if the ego has no name yet
     */
    private void checkForName(EgoItem item, Directive directive, String filename) {
        if (item.getName() == null || item.getName().isEmpty()) {
            throw createError("a directive before the name directive has been found: ", directive.line(), 
                    filename, directive.name());
        }
    }

    /**
     * Refuses a directive with the wrong number of values. C's {@code parser_parse} in
     * {@code parser.c} compares the line with the format string each directive was registered
     * with (for example {@code "alloc int common str minmax"}) and ends the load with
     * {@code PARSE_ERROR_MISSING_FIELD} when a field is missing; it has no test for a surplus
     * one. The grammar hands over the right count, so this method guards the boundary between the
     * grammar and the assembler, and is stricter than C only for a surplus value that the grammar
     * would have to produce. The message reads {@code Ego Item at line: N
     * of file: F has an incorrect number of <noun> values (should be <n>): <values>}, with the
     * values joined by commas.
     *
     * <p>Function checkStart coded before 261217, commented in full on 261217.
     *
     * @param directive    the directive being checked
     * @param filename     the file being read, named in the failure message
     * @param expectedSize the number of values the directive must have
     * @param noun         what the directive is called in the message
     * @throws DataFileParseException if the directive's value count is not {@code expectedSize}
     */
    private void checkStart(Directive directive, String filename, int expectedSize, String noun) {
        if (directive.values().size() != expectedSize) {
            StringBuilder values = new StringBuilder();
            for (String value : directive.values()) {
                values.append(value);
                values.append(", ");
            }
            if (values.length() > 1) values = new StringBuilder(values.substring(0, values.length() - 2));

            String msg = EGO_ITEM_NAME+ " at line: " + directive.line() + " of file: " + filename + " has " +
                    "an incorrect number of " + noun + " values (should be " +
                    expectedSize + "): " + values;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
    }

    /**
     * Logs a fatal message and builds the {@link DataFileParseException} that ends the load, so
     * every failed field in {@link #assemble} reports itself the same way. The message reads
     * {@code Ego Item at line: N of file: F has <errorType><value>}, where {@code N} is the line of
     * the directive that failed, as C reports {@code p->lineno}. The caller writes any separator
     * between the description and the value into {@code errorType}, because this method adds
     * none. The wording "at line:" is deliberate.
     *
     * <p>Function createError coded before 261216, commented in full on 261216 (line and wording
     * corrected on 261217).
     *
     * @param errorType the description of what is wrong, which follows the word "has" in the message
     * @param line      the line of the directive that failed
     * @param filename  the file the record was read from
     * @param value     the offending text, appended to {@code errorType} as given
     * @return the exception for the caller to throw; it is built here and not thrown here
     */
    private static DataFileParseException createError(String errorType, int line, String filename, String value) {
        String msg = EGO_ITEM_NAME + " at line: "  + line + " of file: " + filename +
                " has " + errorType + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}
