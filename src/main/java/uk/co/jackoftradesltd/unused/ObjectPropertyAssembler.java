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

package uk.co.jackoftradesltd.unused;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.objects.ObjectProperty;
import uk.co.jackoftradesltd.middle.objects.ObjectPropertyTypeWrapper;
import uk.co.jackoftradesltd.middle.objects.enums.*;

import java.util.*;

/**
 * Assembles the raw {@link ObjectPropertyParseRecord}s parsed from {@code object_property.txt}
 * into finished {@link ObjectProperty} domain objects (reader &rarr; ParseRecord &rarr; assembler
 * &rarr; domain).
 *
 * <p>It stands in for the resolving half of the {@code parse_object_property_*} handlers in
 * {@code obj-init.c}: {@code parse_object_property_type}, {@code _subtype}, {@code _id_type},
 * {@code _code}, {@code _power}, {@code _mult}, {@code _type_mult} and {@code _bindui}. The
 * handlers that only copy a string ({@code name:}, {@code adjective:}, {@code neg-adjective:},
 * {@code msg:}, {@code desc:}) are passed through unchanged. {@code finish_parse_object_property},
 * which copies C's linked list into the {@code obj_properties} array, has no counterpart here: the
 * list this class returns is that array.
 *
 * <p>Every field that cannot be resolved ends the load. C's handler returns a parser error and
 * {@code init_angband} quits, so this class logs the message at fatal level and throws
 * {@link DataFileParseException} naming the record's line and the file; no record is skipped. The
 * cases are an unrecognized {@code type:},
 * {@code subtype:} or {@code id-type:}, a {@code code:} that names nothing in the table its type
 * selects, a {@code code:} or a {@code bindui:} on a record with no type, a {@code type-mult:}
 * tval that resolves to nothing, a number that
 * {@link ParseUtils#parseIntString} cannot read, and a {@code bindui:} aux figure that
 * {@link ParseUtils#isTrue} cannot read.
 *
 * <p>The checks run in a different order from C's, which meets the lines of a record in file
 * order: here a {@code bindui:} on a record with no type is checked first, then the type, the
 * subtype and id-type, the code, the two numbers, the {@code type-mult:} lines and last the
 * {@code bindui:} numbers. A record with more than one fault therefore reports a different one
 * first, and the load ends either way.
 *
 * <p><b>Type.</b> The seven tokens are matched exactly as C's {@code streq} chain matches them.
 * A record with no {@code type:} line loads, as it does in C, where {@code parse_object_property_name}
 * zero-fills the struct: the type is {@code OBJ_PROPERTY_NONE} and the payload is the NONE
 * wrapper ({@code OBJ_PROPERTY_NONE} with {@code ELEM_NONE}), which stands for C's index 0 (see
 * {@link ObjectProperty} for why nothing ever looks it up).
 *
 * <p>C refuses a {@code code:} or {@code bindui:} line that arrives before any {@code type:} line
 * ({@code PARSE_ERROR_MISSING_OBJ_PROP_TYPE}). The parse record keeps no line order, so this class
 * sees only the record's final type. A {@code code:} or {@code bindui:} on a record with no type
 * at all ends the load, with "an illegal property type value" for the code and "a bindui and no
 * type" for the binding. One that comes before a later {@code type:} line loads, where C refuses it.
 * This difference is not yet recorded in {@code docs/Accepted_Deviations.md}.
 *
 * <p><b>Subtype and id-type.</b> C stores both on whatever kind of property the record is, and
 * only {@code flag} records carry them in the shipped data. This class does the same: it does
 * not reject a {@code subtype:} or {@code id-type:} on a stat, a modifier or an element. An absent
 * line gives {@code OFT_NONE} or {@code OFID_NONE}, the zero C's zero-filled allocation leaves.
 * Both are matched exactly, as C's {@code streq} chains match them: {@code sustain},
 * {@code protection}, {@code misc ability}, {@code light}, {@code melee}, {@code bad},
 * {@code dig}, {@code throw} and {@code curse-only} for the subtype, and {@code on effect},
 * {@code timed} and {@code on wield} for the id-type. The empty token reaches the lookup as the
 * record's "absent" value and resolves to the {@code _NONE} constant, which is listed first and so
 * is found before {@code OFT_MAX}, whose text is also empty; the {@code _MAX} constant therefore
 * cannot be produced.
 *
 * <p><b>Code.</b> The table is chosen by the type: {@code stat} and {@code mod} read
 * {@code obj_mods}, {@code flag} reads {@code obj_flags}, and {@code ignore}, {@code resistance},
 * {@code vulnerability} and {@code immunity} read {@code element_names}. Each Java enum has the
 * same members, in the same order, as the C table it stands for. Two sentinels are valid in C and
 * so here: {@code obj_flags} starts with {@code NONE} and its list ends with {@code OF(MAX, "")},
 * so {@code type:flag} accepts {@code code:NONE} and {@code code:MAX}. The other two tables hold
 * only real entries, so {@code NONE} and {@code MAX} on a stat, a modifier or an element end the
 * load. An absent {@code code:} line gives index 0 of the table, which is what C's zeroed
 * {@code index} reads as: {@code OF_NONE}, {@code OM_STR} or {@code ELEM_ACID}, or the NONE wrapper
 * when the record has no type.
 *
 * <p>C resolves a {@code code:} line against the table the type holds when the line is read, and a
 * later {@code type:} line only overwrites the type, so {@code type:stat}, {@code code:STR},
 * {@code type:flag} loads in C as a flag with index 0 ({@code STR} is entry 0 of {@code obj_mods},
 * and entry 0 of {@code obj_flags} is {@code NONE}). This class resolves the code once, against the
 * final type, looks {@code STR} up as a flag and ends the load. Not yet recorded in
 * {@code docs/Accepted_Deviations.md}.
 *
 * <p><b>Numbers.</b> {@link ParseUtils#parseIntString} reads {@code power:}, {@code mult:} and
 * each {@code type-mult:} figure as {@code parser_getint} does, and an absent line gives 0, the
 * zero C's zero-filled allocation leaves. Accepted deviation ("An integer too big for its C type
 * is clamped, where C wraps it" in {@code docs/Accepted_Deviations.md}): a value outside the range
 * of an {@code int} is clamped to it, where C keeps the low 32 bits.
 *
 * <p><b>Type multipliers.</b> Each key is resolved by {@link TValue#fromName}, which stands in for
 * {@code tval_find_idx}, so a number, a display name in any case and either spelling of "armour"
 * all resolve. {@link TValue#fromName} also falls back to the Java constant name, so a key such as
 * {@code drag armor} or {@code soft_armor} resolves where {@code tval_find_idx} returns -1 and C
 * ends the load; the shipped data writes only the display names. Only the tvals the record names
 * are stored; {@link ObjectProperty#getTypeMult} supplies the default of 1 that C writes into
 * every slot before the first line is read. Accepted
 * deviation ("A {@code type-mult:} tval written twice under two spellings can keep the earlier
 * line, where C keeps the later one" in {@code docs/Accepted_Deviations.md}): the record keeps one
 * figure per spelling, so a tval named by two spellings with the first spelling repeated after the
 * second ends on the second's figure, where C ends on the last line.
 *
 * <p><b>The UI binding.</b> C's {@code parse_object_property_bindui} pushes a bound property
 * straight onto the named {@code struct ui_entry} and drops the bind silently if no entry has that
 * name. This class cannot do that, because no UI entry exists yet when the file is read, so it
 * only builds the {@link ObjectProperty.UIBinding} (entry name with its {@code <TAG>} folded in,
 * optional literal value, and the aux flag) and leaves the matching to
 * {@code GameConstants}. The aux figure is read by {@link ParseUtils#isTrue}, which answers
 * whether {@code strtol} base 0 would read a non-zero number, so {@code 1}, {@code -1},
 * {@code 0x10} and {@code 010} are aux and {@code 0}, {@code 00}, {@code 08} and {@code 0x} are
 * not; a figure with no readable digit ends the load. The optional value is read by
 * {@link ParseUtils#parseIntString} like the other numbers, and a missing value stays
 * {@code null}, C's {@code parser_hasval} false. The parse record carries one {@code bindui:}
 * line, so a record that repeats the directive keeps only the last, where C binds every line; no
 * shipped record repeats it. C also binds with the {@code index} the property holds when the {@code bindui:} line is
 * read, so a line above {@code code:} would bind index 0; this class always uses the final
 * {@code code:}. No shipped record puts {@code bindui:} above {@code code:}. C refuses the line
 * outright while the type is still 0; see the Type paragraph for how far this class matches that.
 *
 * <p><b>The result.</b> The list is in file order and holds only real records. C's
 * {@code finish_parse_object_property} stores them from index 1 of {@code obj_properties}, leaves
 * slot 0 blank, and sets {@code z_info->property_max} one higher than the record count. Accepted
 * deviation (decided 261009, "for the time being"): the list here is base 0, has no blank slot,
 * and its size is the record count.
 *
 * <p>Class ObjectPropertyAssembler coded before 260915, commented in full on 261113 (updated on
 * 261105 for the removal of the soft-error path; aux reading and the list of fatal cases
 * completed 261107; subtype and id-type token lists added 261107; type-less records, the
 * bindui check and the code-resolution difference added 261113; deprecated 261223).
 *
 * @author Rowan Crowther
 * @deprecated unused; {@code ObjectProperty2Assembler} replaced it.
 */
@Deprecated
public class ObjectPropertyAssembler implements Assembler<ObjectPropertyParseRecord, List<ObjectProperty>> {
    /**
     * Receives the message of each fatal path, at fatal level, just before the
     * {@link DataFileParseException} carrying the same text is thrown. Nothing else is logged.
     *
     * <p>Field logger coded before 260915, commented in full on 261028.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Resolve every parsed {@code object_property.txt} record into an {@link ObjectProperty}: the
     * type, subtype and id-type tokens to their enums, the code to a
     * {@link ObjectPropertyTypeWrapper} against the table the type selects, the integer fields to
     * {@code int}s, the {@code type-mult:} lines to a {@link TValue} map, and, when the record has
     * a {@code bindui:} line, the one {@link ObjectProperty.UIBinding} (its aux flag read by
     * {@link ParseUtils#isTrue}). An unresolvable field ends
     * the load with a {@link DataFileParseException} (see the class comment for the cases and for
     * every place the result differs from C).
     *
     * <p>The properties come back in file order, one per record, with nothing appended. A record
     * with no {@code type:} line comes back as an {@code OBJ_PROPERTY_NONE} property with the NONE
     * wrapper as its payload, unless it has a {@code bindui:} line, which ends the load. Where the
     * data file gives no {@code adjective:}, {@code neg-adjective:}, {@code msg:} or {@code desc:}
     * line the property holds the empty string, where C leaves a {@code NULL} pointer.
     *
     * <p>Function assemble coded before 260915, commented in full on 261113 (aux reading added
     * 261107; type-less records and the bindui check added 261113).
     *
     * @param records  the raw records extracted by the grammar, in file order; none may be {@code null}
     * @param filename the file the records came from, named in the message of each failure
     * @return the resolved properties, in file order; empty if there are no records
     * @throws DataFileParseException if a type, subtype, id-type, code, tval, number or aux figure
     *                                cannot be resolved, or a record has a {@code code:} or a
     *                                {@code bindui:} and no type
     */
    @Override
    public List<ObjectProperty> assemble(@NotNull List<ObjectPropertyParseRecord> records,
                                    String filename) {
        List<ObjectProperty> objectProperties = new ArrayList<>();

        for (ObjectPropertyParseRecord record : records) {
            int line = record.line();
            
            // C's parse_object_property_bindui returns PARSE_ERROR_MISSING_OBJ_PROP_TYPE while the
            // type is 0. This reads the finished record, so a type: line that arrives after the
            // bindui: still satisfies it (see the class comment).
            if (!record.bindui().isEmpty() && record.type().isEmpty()) {
                String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                        "a bindui and no type";
                logger.fatal(msg);
                throw new DataFileParseException(msg);                
            }

            // type: selects both the property's category and the table its code resolves
            // against, so it resolves first. An absent type stays OBJ_PROPERTY_NONE, C's zero, and
            // the record loads. The record keeps no line order, so C's
            // PARSE_ERROR_MISSING_OBJ_PROP_TYPE (code or bindui before type) is only caught when
            // the record has no type at all. An unrecognized type ends the load, as C's
            // PARSE_ERROR_INVALID_PROPERTY does.
            String type = record.type();
            ObjPropertyType objPropertyType = ObjPropertyType.OBJ_PROPERTY_NONE;
            if (!type.isEmpty()) {
                objPropertyType = ObjPropertyType.fromValue(type);
                if (objPropertyType == null) {
                    String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal type value: " + type;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            }

            // subtype: C stores it on whatever the property's type is, so it is not rejected on a
            // non-flag. An empty token resolves to OFT_NONE (the no-subtype case), so
            // lookup returns null only for a genuinely unrecognized token, which
            // ends the load as C's PARSE_ERROR_INVALID_SUBTYPE does. id-type below is the same,
            // against PARSE_ERROR_INVALID_ID_TYPE.
            String subtype = record.subtype();
            ObjectFlagType flagSubtype = ObjectFlagType.lookup(subtype);
            if (flagSubtype == null) {
                String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal subtype value: " + subtype;
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            ObjectFlagID idType = ObjectFlagID.lookup(record.idType());
            if (idType == null) {
                String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal id type value: " + record.idType();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }

            // code: -> the typed "index" wrapper. The table is chosen by type (stat/mod ->
            // ObjectModifier, flag -> ObjectFlag, ignore/resist/vuln/imm -> ElementEnum), so
            // the same code string can mean different things under different types (e.g. LIGHT
            // is a modifier or an element). Resolved unconditionally here, not in the bindui
            // block, so records with no bindui still get an index (mirrors C's code handler).
            // An absent code takes index 0 of the table, as C's zeroed index does, and a record
            // with no type gets the NONE wrapper. A code on a record with no type reaches the
            // default arm below and ends the load (C: PARSE_ERROR_MISSING_OBJ_PROP_TYPE). A name
            // in no table ends the load (PARSE_ERROR_INVALID_OBJ_PROP_CODE); NONE and MAX are
            // valid for a flag only, because C's obj_flags holds both and its other two tables
            // neither.
            ObjectPropertyTypeWrapper index;
            String code = record.code();
            if (code.isEmpty()) {
                index = switch (objPropertyType) {
                    case OBJ_PROPERTY_FLAG -> new ObjectPropertyTypeWrapper(objPropertyType, ObjectFlag.OF_NONE);
                    case OBJ_PROPERTY_IGNORE, OBJ_PROPERTY_RESIST, OBJ_PROPERTY_VULN, OBJ_PROPERTY_IMM
                            -> new ObjectPropertyTypeWrapper(objPropertyType, ElementEnum.ELEM_ACID);
                    case OBJ_PROPERTY_MOD, OBJ_PROPERTY_STAT -> new ObjectPropertyTypeWrapper(objPropertyType, ObjectModifier.OM_STR);
                    case OBJ_PROPERTY_NONE -> new ObjectPropertyTypeWrapper(objPropertyType, ElementEnum.ELEM_NONE);
                    default -> null;
                };
                if (index == null) {
                    String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal sentinel object property value: " + code;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            } else {
                try {
                    switch (objPropertyType) {
                        case OBJ_PROPERTY_STAT, OBJ_PROPERTY_MOD -> {
                            ObjectModifier om = ObjectModifier.valueOf("OM_" + code);
                            if (om == ObjectModifier.OM_MAX || om == ObjectModifier.OM_NONE) {
                                String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                                        "an illegal sentinel object modifier value: " + code;
                                logger.fatal(msg);
                                throw new DataFileParseException(msg);
                            }
                            index = new ObjectPropertyTypeWrapper(objPropertyType, om);
                        }
                        case OBJ_PROPERTY_FLAG -> {
                            ObjectFlag flag = ObjectFlag.valueOf("OF_" + code);
                            index = new ObjectPropertyTypeWrapper(objPropertyType, flag);
                        }
                        case OBJ_PROPERTY_IGNORE, OBJ_PROPERTY_RESIST,
                             OBJ_PROPERTY_VULN, OBJ_PROPERTY_IMM -> {
                            ElementEnum elementEnum = ElementEnum.valueOf("ELEM_" + code);
                            if (elementEnum == ElementEnum.ELEM_MAX || elementEnum == ElementEnum.ELEM_NONE) {
                                String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                                        "an illegal sentinel element value: " + code;
                                logger.fatal(msg);
                                throw new DataFileParseException(msg);
                            }
                            index = new ObjectPropertyTypeWrapper(objPropertyType, elementEnum);
                        }
                        default -> {
                            String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                                    "an illegal property type value: " + record.type();
                            logger.fatal(msg);
                            throw new DataFileParseException(msg);
                        }
                    }
                } catch (IllegalArgumentException e) {
                    String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal code value: " + code;
                    logger.fatal(msg, e);
                    throw new DataFileParseException(msg);
                }
            }
            int power = ParseUtils.parseIntString("Object property", record.power(), line, filename, "power");
            int mult = ParseUtils.parseIntString("Object property", record.mult(), line, filename, "mult");
            // type-mult: -> per-tval multiplier map. The key is the tval text as written in the
            // data file (e.g. "gloves", "dragon armor"), resolved by TValue.fromName as C's
            // tval_find_idx does; a key that resolves to nothing ends the load
            // (PARSE_ERROR_UNRECOGNISED_TVAL). Absent tvals are assumed 1 by consumers. Keys
            // arrive in file order, but a tval written under two spellings can still end on the
            // earlier line's figure (see the class comment).
            Map<TValue, Integer> typeMults = new HashMap<>();
            for (String key : record.typeMult().keySet()) {
                String value = record.typeMult().get(key);
                TValue tValue = TValue.fromName(key);
                if (tValue == null) {
                    String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal tValue value: " + key;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                int multVal = ParseUtils.parseIntString("Object property", value, line, filename, "tValue mult");
                typeMults.put(tValue, multVal);
            }
            String name = record.name();
            String adjective = record.adjective();
            String negAdjective = record.negAdjective();
            String message = record.msg();
            String description = record.desc();
            // bindui: -> at most one UI-entry binding. Guarded so a record with no bindui line
            // keeps an empty list rather than a binding to nothing (C only pushes a bound
            // property when the directive is present). The list shapes allows more than one bind
            // as the file format permits, but the parse record carries a single bindui line, so
            // a repeated directive keeps only the last (see the class comment). A bindui on a
            // record with no type has already ended the load, above.
            List<ObjectProperty.UIBinding> boundEntries = new ArrayList<>();
            if (!record.bindui().isEmpty()) {
                // aux is the mandatory second param; C treats any non-zero value as the aux flag.
                Optional<Boolean> auxVal = ParseUtils.isTrue(record.aux());
                if (auxVal.isEmpty()) {
                    String msg = "Object property starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal auxiliary value: " + record.aux();
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                boolean isAux = auxVal.get();
                // value is the optional third param: null means "send the property's natural
                // value" (C's parser_hasval == false), a number means "send this literal value".
                Integer value = null;
                String val = record.value();
                if (val != null) {
                    value = ParseUtils.parseIntString("Object property", record.value(), line, filename, "optional property");
                }
                // The <TAG> is part of the target entry's name in ui_entry.txt (e.g.
                // "resist_ui_compact_0<ACID>"), not a separate field, so it is folded into the
                // lookup key. The name is not looked up here: GameConstants matches it later, and
                // a name that matches no entry is dropped there, as C silently drops the bind.
                String uiEntryName = record.bindui();
                if (!record.tag().isEmpty())
                    uiEntryName = uiEntryName + "<" + record.tag() + ">";
                ObjectProperty.UIBinding uibinding = new ObjectProperty.UIBinding(uiEntryName, value, isAux, null, null);
                boundEntries.add(uibinding);
            }

            objectProperties.add(new ObjectProperty(objPropertyType, flagSubtype, idType,
                    index, power, mult, typeMults, name, adjective, negAdjective,
                    message, description, boundEntries));
        }

        return objectProperties;
    }
}
