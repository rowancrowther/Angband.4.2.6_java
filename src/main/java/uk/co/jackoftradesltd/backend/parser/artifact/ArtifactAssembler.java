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

package uk.co.jackoftradesltd.backend.parser.artifact;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.curse.FullCurseDataParseRecord;
import uk.co.jackoftradesltd.backend.parser.gameconstants.GameConstantsAssembler;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.Activation;
import uk.co.jackoftradesltd.middle.enums.ElementInfoEnum;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.*;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectKindFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectModifier;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.util.*;

/**
 * Assembles the raw {@link ArtifactParseRecord}s parsed from {@code artifact.txt} into the
 * finished {@link Artifact} domain objects (reader &rarr; ParseRecord &rarr; assembler &rarr;
 * domain), resolving names, curses, brands, slays and element info as it goes. It also works on
 * the object kinds: it registers a special {@link ObjectKind} for a {@code base-object:} line that
 * matches none, and writes an artifact's weight, cost, activation, time and glyph into the kind
 * where C does. It does the work of the {@code parse_artifact_*} handlers in C's
 * {@code obj-init.c}.
 *
 * <p>Integers from the record are read through {@link ParseUtils#parseIntString}, which
 * reads them as C's {@code strtol} with base 0 does, so a leading zero is octal. The figures in
 * {@code values:} are decimal, as {@code find_value_arg} in {@code datafile.c} reads them.
 *
 * <p>Brands and slays are stored in C's order, not file order. C keeps them as flag arrays
 * indexed by registry position, so the assembler collects the named ones and then walks the
 * registry to fill a {@link LinkedHashSet}.
 *
 * <p>Class ArtifactAssembler coded before 260915, commented in full on 261023, first paragraph
 * reworded to say it also works on the object kinds on 261213.
 *
 * @author Rowan Crowther
 */
public class ArtifactAssembler implements Assembler<ArtifactParseRecord, List<Artifact>> {
    /**
     * The logger this assembler writes its messages to: a fatal one just before it throws
     * {@link DataFileParseException}, carrying the same text, and a warning for an unknown
     * {@code act:} name, which does not end the load.
     *
     * <p>Field logger coded before 260915, commented in full on 261023.
     */
    private static final Logger logger = LogManager.getLogger();
    
    /**
     * Turns each raw {@link ArtifactParseRecord} into an {@link Artifact}, and finds or makes the
     * {@link ObjectKind} that its {@code base-object:} lines name, then writes the record's weight,
     * cost, activation, time and glyph into that kind where C does. It does the work of the
     * {@code parse_artifact_*} handlers in C's {@code obj-init.c}, for every record in the list.
     *
     * <p>For the artifact itself it resolves the record's text fields: the numeric to-hit,
     * to-damage, AC, weight, cost, level and alloc-range fields, the base damage dice, the object
     * flags, the {@code values:} map (fanned out into {@link ObjectModifier}s and element resist
     * levels the same way {@link GameConstantsAssembler} fans out its {@code RES_}-prefixed keys),
     * brands, slays, curses (by registry lookup), and an optional activation and time. The
     * artifact's own base type is the last {@code base-object:} line's.
     *
     * <p>The kinds are shared state, not part of the result. A new special kind is registered with
     * {@link ObjectRegistry}, and the weight, cost, activation, time and glyph writes go to a
     * special kind, which can be one the registry already holds, so assembling a record can change
     * the registry even when the load later stops on a bad field. Each {@code base-object:} line is
     * handled as C's {@code parse_artifact_base_object} handles it: the kind for that type and
     * sub-type is reused when one exists, and otherwise a new special kind is made and registered,
     * as {@code write_dummy_object_record} does. A kind at or above the ordinary kind limit is
     * special, as C tests {@code kidx >= z_info->ordinary_kind_max}.
     *
     * <p>A new kind takes the level that was in force when its {@code base-object:} line was read,
     * or 0 if no {@code level:} line came before it, because {@code write_dummy_object_record}
     * copies {@code art->level} at that moment. The grammar takes that snapshot into
     * {@link ArtifactParseRecord.ArtifactBaseObjectParseRecord#level()}, one per
     * {@code base-object:} line. Every shipped record puts {@code level:} after
     * {@code base-object:}, so every special kind is level 0, and a second run at birth finds the
     * kind and leaves its level alone.
     *
     * <p>A record with two {@code base-object:} lines makes or finds a kind for each, as C does.
     * The artifact's own base type, and every later weight, cost, activation, time and glyph
     * write, go to the last one. That is an accepted deviation: C sends each of those to
     * whichever kind was current at the line. It is recorded in {@code docs/Accepted_Deviations.md}
     * under "Artifact".
     *
     * <p>Line order is lost in a second way. C acts on {@code weight:}, {@code cost:}, {@code act:},
     * {@code time:} and {@code graphics:} as each line is read, and until a {@code base-object:} line
     * has run the artifact's tval and sval are 0, so {@code lookup_kind} finds a kind that is not
     * special and has no {@code KF_INSTA_ART}. In C, then, a {@code weight:} or {@code cost:} line
     * ahead of {@code base-object:} leaves the later special kind alone, an {@code act:} or
     * {@code time:} line ahead of it stays on the artifact, and a {@code graphics:} line ahead of it
     * ends the load. This method sees the whole record and sends every one of them to the kind of the
     * last {@code base-object:} line, so {@code weight:77} then {@code base-object:light:Phial} gives
     * the Phial's kind the weight 77 here and not in C. Only a hand-edited file reaches it, since
     * every shipped record has {@code base-object:} straight after {@code name:}. It is parked, not
     * accepted, with the move to one directive per line, in {@code docs/Parked.md}, and pinned by
     * {@code ArtifactDirectiveOrderTest}.
     *
     * <p>A special kind takes the artifact's weight and cost only when the record has a
     * {@code weight:} or {@code cost:} line. A special light also takes the activation and time
     * that the record carries, and the artifact keeps none. Its activations are cleared and refilled
     * only when the record has an {@code act:} line, and its time is set only when the record has a
     * {@code time:} line. An unknown {@code act:} name is a warning, not an error, and leaves no
     * activation, as {@code findact} returns {@code NULL} in C.
     *
     * <p>A record with no {@code desc:} line holds {@code null} text, as C's {@code text} starts
     * {@code NULL}, and the grammar delivers that {@code null}, which the assembler passes
     * straight through. A record with no {@code msg:} line holds a {@code null} message for the
     * same reason, but the grammar delivers an empty string there, and the assembler turns it into
     * {@code null}. A {@code curse:} line with power 0 adds nothing, and leaves any earlier line
     * for the same curse in place, as C's {@code parse_artifact_curse} does.
     *
     * <p>A record with no {@code base-object:} line is refused, where C zero-fills the artifact
     * and loads it as tval 0. This is an accepted deviation, recorded in
     * {@code docs/Accepted_Deviations.md} under "Artifact". Every record in the shipped
     * {@code artifact.txt} has the line, so only a modded file reaches the error.
     *
     * <p>A {@code base-object:} sval is read as C's {@code lookup_sval} reads it. Blanks and tabs
     * may come before and after the digits, one sign is allowed, a minus sign only on zero (C's
     * {@code strtoul} wraps it past {@code INT_MAX}), and the value must be below {@code INT_MAX}.
     * Such an sval is the sval itself. It names a kind if one has it, and when none does no kind is
     * made, as {@code write_dummy_object_record} does not run: the artifact keeps the text as its
     * sval. Any other text is a name, and a name that matches no kind gets a dummy kind, so
     * {@code -1}, {@code 2147483647}, {@code 12abc} and {@code 0x10} each make one. The same test
     * decides the lookup in {@link ObjectRegistry#lookupObjectKind(TValue, String)}, so the kind
     * made here is the kind found afterwards.
     *
     * <p>A directive that reads a kind which is not there stops C: {@code weight:}, {@code cost:}
     * and {@code graphics:} assert, and {@code act:} and {@code time:} read the kind only when the
     * tval is a light. Each is refused here with a {@link DataFileParseException} that names the
     * directive and its value, and only when the record has that line, so a bare numeric sval loads
     * and {@code act:} or {@code time:} on any other tval loads too. This is the accepted
     * deviation for every place C crashes on a data file, recorded under "Artifact" in
     * {@code docs/Accepted_Deviations.md}.
     *
     * <p>The {@code attack:} dice string is read by {@link Random#parseStr}, and its dice and
     * sides become the artifact's base damage, C's {@code dd} and {@code ds}. A record with no
     * {@code attack:} line has base damage 0 and 0, and the to-hit and to-damage figures, which
     * share the line, parse to 0.
     *
     * <p>Every base element ends up marked ignore, as C's {@code parse_artifact_name} marks them
     * when the record opens. The {@code IGNORE_} and {@code HATES_} flags and the {@code RES_}
     * levels add to that entry and do not clear it.
     *
     * <p>A {@code graphics:} line sets the glyph and colour of the kind of the last
     * {@code base-object:} line, and only a kind with {@code KF_INSTA_ART} (a special artifact's
     * kind) takes it. A colour that matches no name or code is white, as C's
     * {@code color_text_to_attr} and {@code color_char_to_attr} both default. A new special kind
     * starts as a red {@code *}, until a {@code graphics:} line replaces it.
     *
     * <p>As C's {@code artifact_parser} does, a bad field ends the load, and no later record is
     * read. That covers an unknown tvalue or base object, a malformed integer, an unknown flag,
     * modifier, element, brand, slay or curse, a {@code values:} figure of {@code INT_MAX} or
     * {@code INT_MIN} or beyond, an {@code alloc:} figure outside 0 to 255, a base damage dice
     * string that {@link Random#parseStr} refuses, a malformed {@code time:} dice string, and a
     * {@code graphics:} line on a kind without {@code KF_INSTA_ART}. Each one is logged and
     * thrown as a {@link DataFileParseException}.
     *
     * <p>Which bad field is named can differ from C. C acts on each line as it is read, so it
     * names the first bad line of the record. This method checks the fields of a record in its own
     * order (to-hit, to-damage, armour, base damage, weight, cost, flags, values, brands, slays,
     * curses, level, alloc, time, the {@code base-object:} lines, then the writes to the kind), so a bad
     * {@code cost:} on line 5 and a bad {@code flags:} on line 3 name the cost here and the flags in
     * C. The load stops either way. It is parked with the move to one directive per line, in
     * {@code docs/Parked.md}.
     *
     * <p>Function assemble coded before 260915, commented in full on 260915, rewritten for the
     * load-ending errors on 261023, special-kind level note added on 261023, absent-text,
     * zero-power curse and no-base-object notes added on 261106, rewritten for the per-line level
     * snapshot, the msg/desc null note and the numeric-sval deviation on 261107, attack, ignored
     * elements and graphics notes added on 261112, numeric-sval and missing-kind notes rewritten on
     * 261121 once the grammar let a numeric sval through, "which bad field is named" note added
     * on 261213, first two paragraphs reworded to say the method also makes and writes to the object
     * kinds on 261213, directive-before-{@code base-object:} note added on 261213.
     *
     * @param records the raw artifact records from the grammar, in file order
     * @param filename the name of the data file, used in the error messages
     * @return the assembled artifacts, in file order
     * @throws DataFileParseException on the first record with a field C would refuse
     */
    @Override
    public List<Artifact> assemble(@NotNull List<ArtifactParseRecord> records,
                                   String filename) {
        List<Artifact> artifacts = new ArrayList<>();

        for (ArtifactParseRecord record : records) {
            // The record's own line, for the error messages. The text fields below are read through
            // ParseUtils.parseIntString, where a field the record has no line for is empty and
            // reads 0, as C's zero-filled artifact holds it.
            int line = record.line();
            
            String name = record.name();
            
            // null when the record has no desc: line, as C's text starts NULL
            String text = record.desc();
            
            // To-hit and to-damage come from the attack: line, with the dice, and armour class
            // from the armor: line, so each is 0 when its line is missing.            
            int toh = ParseUtils.parseIntString("Artifact", record.toh(), line, filename, "To hit");
            
            int tod = ParseUtils.parseIntString("Artifact", record.tod(), line, filename, "To damage");
            
            int baseAC = ParseUtils.parseIntString("Artifact", record.baseAC(), line, filename, "Base AC");
            
            int toa = ParseUtils.parseIntString("Artifact", record.toa(), line, filename, "To AC");
            
            // Base damage dice: C's dd and ds, 0 and 0 with no attack: line
            int baseDamDD = 0;
            int baseDamDS = 0;
            if (!record.baseDamage().isEmpty()) {
                String baseDamageString = record.baseDamage();
                Random baseDamage = Random.parseStr(baseDamageString);
                if (baseDamage == null) {
                    String message = "Artifact at line: " + line + " of file: " + filename + " has " +
                            "an unknown base damage value: " + baseDamageString;
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
                baseDamDD = baseDamage.getDice();
                baseDamDS = baseDamage.getSides();
            }
            
            // Weight and cost go to the artifact here. A special kind takes them too, further down,
            // and only when the record has the line.
            int weight = ParseUtils.parseIntString("Artifact", record.weight(), line, filename, "Weight");
            
            int cost = ParseUtils.parseIntString("Artifact", record.cost(), line, filename, "Cost");
            
            // Object/element flags. As C's parse_artifact_flags does, a name is tried as an object
            // flag first and then as an IGNORE_ or HATES_ element flag, and a name that is neither
            // ends the load. OF_NONE and OF_MAX are not flags a file can name.
            Flag<ObjectFlag> flags = new Flag<>(ObjectFlag.class);
            Map<ElementEnum, ElementInfo> elInfo = new HashMap<>();
            for (String flag : record.flagList()) {
                try {
                    ObjectFlag oFlag = ObjectFlag.valueOf("OF_" + flag);
                    if (oFlag != ObjectFlag.OF_NONE && oFlag != ObjectFlag.OF_MAX)
                        flags.on(oFlag);
                    else {
                        String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                                "an unknown flag: " + flag;
                        logger.fatal(message);
                        throw new DataFileParseException(message);
                    }
                } catch (IllegalArgumentException e) {
                    boolean eFlagFound = ParseUtils.grabElementFlag(elInfo, flag);
                    
                    if (!eFlagFound) {
                        String message = "Artifact at line: " + line + " of file: " + filename + " has " +
                                "an unknown ignore/hates flag: " + flag;
                        logger.fatal(message);
                        throw new DataFileParseException(message);
                    }
                }
            }
            
            // The values: figures. A RES_ key sets an element's resist level and any other key is an
            // object modifier. The key is stripped of RES_ for the lookup, so holder keeps the
            // name as the file wrote it for the error message.
            Map<ObjectModifier, Integer> modifiers = new HashMap<>();
            for (String key : record.values().keySet()) {
                String holder = key;
                try {
                    int value = Integer.parseInt(record.values().get(key));
                    if (value == Integer.MIN_VALUE || value == Integer.MAX_VALUE) {
                        String message = "Artifact at line: " + line + " of file: " + filename + " has " +
                                "a value out of bounds: " + value;
                        logger.fatal(message);
                        throw new DataFileParseException(message);
                    }
                    if (key.startsWith("RES_")) {
                        key = key.substring(4);
                        if (key.equals("NONE") || key.equals("MAX")) {
                            String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                                "an unknown value: " + "RES_" + key;
                            logger.fatal(message);
                            throw new DataFileParseException(message);
                        }
                        ElementEnum element = ElementEnum.valueOf("ELEM_" + key);
                        ElementInfo eInfo = elInfo.computeIfAbsent(element, k -> new ElementInfo());
                        eInfo.setResLevel(value);
                    } else {
                        if (key.equals("NONE") || key.equals("MAX")) {
                            String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                                    "an unknown value: " + key;
                            logger.fatal(message);
                            throw new DataFileParseException(message);
                        }
                        ObjectModifier mod = ObjectModifier.valueOf("OM_" + key);
                        modifiers.put(mod, value);
                    }
                } catch (NumberFormatException e) {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "a malformed value integer: " + record.values().get(key);
                    logger.fatal(message, e);
                    throw new DataFileParseException(message);
                } catch (IllegalArgumentException e) {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "an unknown modifier/element name: " + holder;
                    logger.fatal(message, e);
                    throw new DataFileParseException(message);
                }
            }
            
            // Ignored elements: C's parse_artifact_name marks every base element ignore when the
            // record opens. The flags and RES_ levels above only add to that entry.
            for (ElementEnum e : Arrays.stream(ElementEnum.values()).filter(ElementEnum::isBase)
                    .toList()) {
                ElementInfo ei = elInfo.computeIfAbsent(e, k -> new ElementInfo());
                ei.on(ElementInfoEnum.EL_INFO_IGNORE);
            }
            
            // Brands. C keeps them as a flag array indexed by registry position, so they come out in
            // registry order whatever order the file named them in. The names are collected first,
            // then the registry is walked to fill the ordered set.
            Set<Brand> fileBrands = new HashSet<>();
            Set<Brand> brands = new LinkedHashSet<>();
            for (String b : record.brand()) {
                Brand brand = ObjectRegistry.lookupBrandCode(b);
                if (brand != null) {
                    fileBrands.add(brand);
                } else {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "an unknown brand: " + b;
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
            }
            for (Brand brand : ObjectRegistry.getBrands()) {
                if (fileBrands.contains(brand)) 
                    brands.add(brand);
            }
            
            // Slays, in registry order for the same reason as the brands
            Set<Slay> fileSlays = new HashSet<>();
            Set<Slay> slays = new LinkedHashSet<>();
            for (String s : record.slay()) {
                Slay slay = ObjectRegistry.lookupSlay(s);
                if (slay != null) {
                    fileSlays.add(slay);
                } else {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "an unknown slay: " + s;
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
            }
            for (Slay slay : ObjectRegistry.getSlays()) {
                if (fileSlays.contains(slay))
                    slays.add(slay);
            }
            
            // Curses
            TreeMap<Curse, CurseData> curses = new TreeMap<>(Curse.CURSE_ORDER);
            for (FullCurseDataParseRecord curseDataRecord : record.curse()) {
                String key = curseDataRecord.name();
                Curse curse = ObjectRegistry.lookupCurse(key);
                if (curse == null) {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "an unknown curse: " + key;
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                } else {
                    int power;
                    CurseData curseData;
                    String value = curseDataRecord.power();
                    power = ParseUtils.parseIntString("Artifact", value, line, filename, "power");
                    // Only a curse with power is added, as C's parse_artifact_curse does. A power of
                    // 0 adds nothing and leaves an earlier line for the same curse in place.
                    if (power > 0) {
                        curseData = new CurseData(power, 0);
                        curses.put(curse, curseData);
                    }
                }
            }
            
            // Level
            int level = ParseUtils.parseIntString("Artifact", record.level(), line, filename, "Level");
            
            // Commonness
            int commonness = ParseUtils.parseIntString("Artifact", record.commonness(), line, filename, "Commonness");
            
            // The alloc: minimum. C reads the two figures of the range in base 10 (grab_int_range),
            // so the final false asks parseIntString for base 10 and not base 0. C then refuses a
            // figure outside 0 to 255, as parse_artifact_alloc does.
            int min = ParseUtils.parseIntString("Artifact", record.min(), line, filename, "Min", ParseUtils.Radix.DECIMAL);
            if (0 > min || min > 255) {
                String message = "Artifact beginning at line: " + line + " of file: " + filename
                        + " has an unknown error with token min value: " + record.min();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            
            // The alloc: maximum, read in base 10 and refused outside 0 to 255 in the same way. The
            // order of the two figures is not checked, as in C.
            int max = ParseUtils.parseIntString("Artifact", record.max(), line, filename, "Max", ParseUtils.Radix.DECIMAL);
            if (0 > max || max > 255) {
                String message = "Artifact beginning at line: " + line + " of file: " + filename
                        + " has an unknown error with token max value: " + record.max();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            
            // Activation
            Activation activation = null;
            if (!record.activation().isEmpty()) {
                activation = ObjectRegistry.lookupActivation(record.activation());
                if (activation == null) {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "an unknown activation: " + record.activation();
                    logger.warn(message);
                }
            }
            
            // Activation message
            String activationMsg = record.msg().isEmpty() ? null : record.msg();
            
            // Time
            Random time = Random.Zero();
            if (!record.time().isEmpty()) {
                time = Random.parseStr(record.time());
                if (time == null) {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "a malformed time dice string: " + record.time();
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
            }
            
            // Refuse a record with no base-object: line. C zero-fills the artifact and loads it as
            // tval 0. This is an accepted deviation, in docs/Accepted_Deviations.md under "Artifact".
            if (record.baseObjects().isEmpty()) {
                String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                        "no assigned bases";
                logger.fatal(message);
                throw new DataFileParseException(message);                
            }
            
            // Get the last object base details
            List<ArtifactParseRecord.ArtifactBaseObjectParseRecord> objectBases = record.baseObjects();
            ArtifactParseRecord.ArtifactBaseObjectParseRecord baseParseRecord = objectBases.getLast();

            // Find or make the kind of every base-object: line, as C's parse_artifact_base_object
            // does for each line it reads. A numeric sval makes no kind (see the method Javadoc).
            
            
            for (ArtifactParseRecord.ArtifactBaseObjectParseRecord objectBaseParseRecord : objectBases) {
                String tValStr = objectBaseParseRecord.tValue();
                String sValStr = objectBaseParseRecord.sValue();
                String levelStr = objectBaseParseRecord.level();
                int levelInt = ParseUtils.parseIntString("Artifact", levelStr, line, filename, "level");

                TValue tVal = TValue.fromName(tValStr);
                if (tVal == null) {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "an unknown base-obj tvalue: " + tValStr;
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }

                ObjectBase base = ObjectRegistry.getBaseFromTVal(tVal);
                if (base == null) {
                    String message = "Artifact at line: "+ line + " of file: " + filename + " has " +
                            "an unknown base from tvalue: " + tValStr;
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
                
                int sValInt = ParseUtils.isTextNumber(sValStr);
                
                if (sValInt == -1) {
                    ObjectKind newKind = ObjectRegistry.lookupObjectKind(tVal, sValStr);
                    if (newKind == null) {
                        newKind = new ObjectKind();
                        newKind.setBase(base);
                        newKind.setTval(tVal);
                        newKind.setsValueName(sValStr);
                        Map<ElementEnum, ElementInfo> elementInfoMap = new HashMap<>();
                        newKind.setLevel(levelInt);
                        for (ElementEnum elementEnum : base.getElementMap().keySet()) {
                            elementInfoMap.put(elementEnum, base.getElementMap().get(elementEnum).copy());
                        }
                        newKind.setElInfo(elementInfoMap);
                        Flag<ObjectFlag> oFlags = base.getFlags();
                        for (ObjectFlag oFlag : oFlags) {
                            newKind.setFlag(oFlag);
                        }
                        Flag<ObjectKindFlag> kFlags = base.getKindFlags();
                        for (ObjectKindFlag kFlag : kFlags) {
                            newKind.setKindFlag(kFlag);
                        }
                        newKind.setCharacter(new AngbandDisplayCharacter('*', ColourEnum.COLOUR_RED));
                        newKind.setKindFlag(ObjectKindFlag.KF_INSTA_ART);
                        ObjectRegistry.addObjectKind(newKind);
                        newKind.setSpecialArtifactKind(newKind.getKindIndex() >= ObjectRegistry.getObjectBaseKindMax());
                    }
                }
            }

            // The artifact's own base type is the last base-object: line's
            TValue lastTValue = TValue.fromName(baseParseRecord.tValue());
            
            // The last base-object: line is one of the lines the loop above walked, and that loop
            // throws for any tvalue that does not resolve, so this cannot be null. The assert
            // states that and is only checked when assertions are enabled (-ea).
            assert(lastTValue != null);
            ObjectKind kind = ObjectRegistry.lookupObjectKind(lastTValue, baseParseRecord.sValue());
            boolean special;
            if (kind == null) {
                special = false;
            } else {
                special = kind.getKindIndex() >= ObjectRegistry.getObjectBaseKindMax();
            }
            // Only a special light takes its activation and time on the kind, as C's
            // parse_artifact_act and parse_artifact_time test tval == TV_LIGHT and kidx at or above
            // the ordinary kind limit. Every other artifact keeps them itself.
            boolean specialLight = special && lastTValue == TValue.TV_LIGHT;

            // Artifact activation & time initial values
            Activation artActivation = activation;
            Random artTime = time;
            Activation kindActivation = null;
            Random kindTime = null;

            // Artifact activation & time special light values
            if (specialLight) {
                if (!record.time().isEmpty())
                    kindTime = artTime;
                artTime = Random.Zero();
                kindActivation = artActivation;
                artActivation = null;
            }

            // Artifact constructor
            Artifact artifact = new Artifact(name, text, lastTValue, baseParseRecord.sValue(), toh, tod, toa,
                    baseAC, baseDamDD, baseDamDS, weight, cost, flags, modifiers, elInfo,
                    brands, slays, curses, level, commonness, min, max, artActivation,
                    activationMsg, artTime);
            
            // Weight for special kinds. A weight: line on a tval and sval that name no kind stops C
            // on an assert, so it stops the load here (C crashes, Java throws).
            if (kind == null && !record.weight().isEmpty()) {
                String message = "Artifact beginning at line: " + line + " of file: " + filename
                        + " has a null kind value used at weight: " + record.weight();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            if (!record.weight().isEmpty()) {
                if (special) {
                    kind.setWeight(weight);
                }
            }
            
            // Cost for special kinds, with the same refusal as the weight
            if (kind == null && !record.cost().isEmpty()) {
                String message = "Artifact beginning at line: " + line + " of file: " + filename
                        + " has a null kind value used at cost: " + record.cost();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            if (!record.cost().isEmpty()) {
                if (special) {
                    kind.setCost(cost);
                }
            }

            // Special kind activations list. C reads the kind for act: and time: only when the tval
            // is a light, so a missing kind stops the load for a light and for no other tval.
            if (kind == null && !record.activation().isEmpty() && lastTValue.isLight()) {
                String message = "Artifact beginning at line: " + line + " of file: " + filename
                        + " has a null kind value used at activation: " + record.activation();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            if (!record.activation().isEmpty()) {
                if (specialLight) {
                    List<Activation> kindActivations = kind.getActivations();
                    kindActivations.clear();
                    if (kindActivation != null) {
                        kindActivations.add(kindActivation);
                    }
                }
            }

            // Special light recharge time on the kind, when the record has a time: line
            if (kind == null && !record.time().isEmpty() && lastTValue.isLight()) {
                String message = "Artifact beginning at line: " + line + " of file: " + filename
                        + " has a null kind value used at time: " + record.time();
                logger.fatal(message);
                throw new DataFileParseException(message);
            }
            
            if (!record.time().isEmpty()) {
                if (kindTime != null) {
                    kind.setTime(kindTime);
                }
            }

            // Angband display character (graphics: line). C asserts on a missing kind here, so it is
            // refused, and a kind without KF_INSTA_ART is refused as C's
            // PARSE_ERROR_NOT_SPECIAL_ARTIFACT refuses it.
            if (!record.glyph().isEmpty() && !record.colour().isEmpty()) {
                // parseADCGlyph answers null for empty text or more than one code point. The grammar's
                // GLYPH_VALUES token is exactly one code point and the test above rules out empty, so
                // it cannot answer null here and glyphCharacter is used below without a null check.
                ParseUtils.GlyphCharacter glyphCharacter = ParseUtils.parseADCGlyph(record.glyph());
                
                if (kind != null) {
                    if (kind.getKindFlags().has(ObjectKindFlag.KF_INSTA_ART)) {
                        ColourEnum colour = ColourEnum.lookup(record.colour());
                        if (colour == null) colour = ColourEnum.COLOUR_WHITE;
                        if (glyphCharacter.wideGlyphChar() == 0)
                            kind.setCharacter(new AngbandDisplayCharacter(glyphCharacter.glyphChar(), colour));
                        else
                            kind.setCharacter(new AngbandDisplayCharacter(glyphCharacter.wideGlyphChar(), colour));
                    } else {
                        String message = "Artifact beginning at line: " + line + " of file: " + filename
                                + " has an unknown error with token glyph value: " + record.glyph();
                        logger.fatal(message);
                        throw new DataFileParseException(message);
                    }
                } else {
                    String message = "Artifact beginning at line: " + line + " of file: " + filename
                            + " has a null kind value used at glyph: " + record.glyph();
                    logger.fatal(message);
                    throw new DataFileParseException(message);
                }
            }

            // Add to the results list
            artifacts.add(artifact);
        }

        // Return the results list
        return artifacts;
    }
}
