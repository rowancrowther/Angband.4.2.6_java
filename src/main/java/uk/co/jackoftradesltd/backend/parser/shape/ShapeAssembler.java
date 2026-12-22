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

package uk.co.jackoftradesltd.backend.parser.shape;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.backend.parser.grammars.EffectAssembler;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.objects.ElementInfo;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectModifier;
import uk.co.jackoftradesltd.middle.player.PlayerBlow;
import uk.co.jackoftradesltd.middle.player.PlayerShape;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerSkill;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the raw {@link ShapeParseRecord}s from {@code ShapeGrammar} into domain
 * {@link PlayerShape}s (Java port of {@code parse_shape_*} in {@code init.c}).
 *
 * <p>This is where interpretation happens: integers are parsed, enum tokens are resolved, and the
 * {@code values:} line is fanned out into its two C destinations — the {@code obj_mods} half
 * (unprefixed, e.g. {@code STR}, {@code SPEED}) into a {@code Map<}{@link ObjectModifier}{@code ,
 * Integer>}, and the {@code RES_}-prefixed half into a {@code Map<}{@link ElementEnum}{@code ,}
 * {@link ElementInfo}{@code >} carrying the per-element resistance level. Effects are delegated to
 * {@link EffectAssembler}.
 *
 * <p><b>Error policy:</b> the first thing that does not resolve ends the load. A number that does
 * not parse, an unknown or sentinel flag name, an unknown or sentinel {@code values:} name, or an
 * effect that does not resolve throws a {@link DataFileParseException}, and no shape is returned.
 * Stopping is C's behaviour: each {@code parse_shape_*} handler returns a parse error and
 * {@code init.c} quits on the first one. The line reported can differ. C names the line the fault
 * is on; here a bad number, flag or {@code values:} name is reported against the shape's
 * {@code name:} line, and only a bad effect against its own.
 * Hard grammar and lexer errors are handled upstream by {@code GrammarDriver}.
 *
 * <p><b>Order:</b> the shapes come back in reverse file order, as C's {@code shapes} list is
 * ({@code parse_shape_name} in {@code init.c} sets {@code shape->next} to the list so far, so
 * each new shape goes on the head). The last shape in {@code shape.txt} is therefore at index 0,
 * and of two shapes with one name the later one comes first, which is the one C's
 * {@code lookup_player_shape} finds. A shape's position in the list is not its {@code sidx}:
 * each shape is numbered from its place in the file ({@code z_info->shape_max++}, so the first
 * {@code name:} line is 0) and holds that number in {@link PlayerShape#getShapeIndex()}, which
 * is what {@code PlayerRegistry.lookupPlayerShape(int)} matches on, as {@code player_shape_by_idx}
 * does. Each shape's blows are held the same way round: {@code parse_shape_blow} pushes every
 * {@code blow:} line on the head of the chain, and the player-attack code walks that chain from
 * the head, so index 0 is the last {@code blow:} line.
 *
 * <p>Class ShapeAssembler coded before 260915, commented in full on 261029, updated on 261108
 * for the reversed list and the stored {@code sidx}, updated on 261222 for the line each error names.
 *
 * @author Rowan Crowther
 */
public class ShapeAssembler implements Assembler<ShapeParseRecord, List<PlayerShape>> {
    /**
     * Logger for a flag or {@code values:} name that does not resolve: {@link #createError} writes
     * the message at fatal level before the {@link DataFileParseException} carrying it is thrown.
     * A bad number is logged by {@link ParseUtils} and a bad effect by {@link EffectAssembler},
     * each through its own logger.
     *
     * <p>Field logger coded before 260915, commented in full on 261029, updated on 261222 to say
     * which failures it records.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles every parsed shape record into a {@link PlayerShape}, returned in reverse file
     * order as C's list is. The port of the {@code parse_shape_*} handlers in {@code init.c}, run
     * record by record.
     *
     * <p>Per record: the three {@code combat:} figures and the eight {@code skill-*} figures are
     * parsed as integers. An absent line reaches here as an empty string and is 0, which is what
     * C's zero-filled {@code struct player_shape} holds. The skills map always holds all eight
     * skills (disarm physical, disarm magic, save, search, stealth, melee, throw, digging), zeros
     * included. Any other skill is absent here and 0 in C's array.
     *
     * <p>Each {@code obj-flags:} and {@code player-flags:} name is resolved against
     * {@link ObjectFlag} and {@link PlayerFlag}. C compares the bare name with {@code streq}; here
     * the {@code OF_} or {@code PF_} prefix may also be written, an accepted deviation.
     * {@link PlayerFlag#lookupNoSentinel} ignores case too, but the lexer takes upper case only, so
     * a lower-case name in the file never gets this far. {@code NONE} is refused for both, since
     * C's lookup starts past the {@code NONE} slot. {@code MAX} loads for the object flags, because C's object-flag table
     * ends with a {@code MAX} entry that the lookup finds; the player-flag table has none, and
     * {@code PF_MAX} is not in {@link PlayerFlag}, so it fails as an unknown name.
     * Each {@code values:} entry whose name starts {@code RES_} sets the resistance level of that
     * element; any other name is an {@link ObjectModifier} (the stats first, then the modifiers),
     * and either kind of figure is read as a decimal, so {@code 010} is ten, where the
     * {@code combat:} and {@code skill-*} figures are read in base 0 and {@code 010} is eight. A
     * {@code values:} figure of {@code INT_MAX} or {@code INT_MIN}, or beyond them, is kept or
     * clamped here, where C's {@code find_value_arg} in {@code datafile.c} refuses it, an accepted
     * deviation. A modifier name must be bare, as in C: {@code STR} loads
     * and {@code OM_STR} is refused. The {@code NONE} and {@code MAX} names are refused for both.
     * The entries are not checked in file order, because the grammar hands them over in a
     * {@code HashMap}: of two bad names on a line, C reports the first and this may report the
     * second (parked, see {@code docs/Parked.md}). The effects go to {@link EffectAssembler}, and the blows are described in the class
     * comment. The blow count is the number of {@code blow:} lines, duplicates included.
     *
     * <p>Each shape's {@code sidx} is set from the number of records built before it, so it is the
     * shape's place in the file whatever its place in the returned list. The count C keeps in
     * {@code z_info->shape_max} is taken from the size of this list by
     * {@code PlayerRegistry.setPlayerShape}.
     *
     * <p>Function assemble coded before 260915, updated on 261105 to accept {@code OF_MAX},
     * commented in full on 261105, updated on 261108 to return the list reversed and to set the
     * {@code sidx}, updated on 261222 for the optional flag prefix, the bare
     * modifier names and the order the {@code values:} entries are checked in, and on 261222 for
     * the base and range of the figures.
     *
     * @param records  the raw shape records captured by the grammar
     * @param filename the data file the records came from, for the error messages
     * @return the assembled shapes in reverse file order, one per record, each holding its file
     *         position as its {@code sidx}
     * @throws DataFileParseException if a number, flag name, {@code values:} name or effect does
     *                                not resolve
     */
    @Override
    public List<PlayerShape> assemble(@NotNull List<ShapeParseRecord> records,
                                    String filename) {
        List<PlayerShape> shapes = new ArrayList<>();

        for (ShapeParseRecord record : records) {
            int line = record.line();

            String name = record.name();
            int toh = ParseUtils.parseIntString("Shape", record.combatToh(), line, filename, "combat to hit");
            int tod = ParseUtils.parseIntString("Shape", record.combatTod(), line, filename, "combat to damage");
            int toa = ParseUtils.parseIntString("Shape", record.combatToa(), line, filename, "combat to AC");
            Map<PlayerSkill, Integer> skills = new HashMap<>();
            int skillDisarmPhys = ParseUtils.parseIntString("Shape", record.skillDisarmPhys(), line, filename, "disarm physical skill");
            skills.put(PlayerSkill.SKILL_DISARM_PHYS, skillDisarmPhys);
            int skillDisarmMagic = ParseUtils.parseIntString("Shape", record.skillDisarmMagic(), line, filename, "disarm magic skill");
            skills.put(PlayerSkill.SKILL_DISARM_MAGIC, skillDisarmMagic);
            int skillSave = ParseUtils.parseIntString("Shape", record.skillSave(), line, filename, "save skill");
            skills.put(PlayerSkill.SKILL_SAVE, skillSave);
            int skillSearch = ParseUtils.parseIntString("Shape", record.skillSearch(), line, filename, "search skill");
            skills.put(PlayerSkill.SKILL_SEARCH, skillSearch);
            int skillStealth = ParseUtils.parseIntString("Shape", record.skillStealth(), line, filename, "stealth skill");
            skills.put(PlayerSkill.SKILL_STEALTH, skillStealth);
            int skillMelee = ParseUtils.parseIntString("Shape", record.skillMelee(), line, filename, "melee skill");
            skills.put(PlayerSkill.SKILL_TO_HIT_MELEE, skillMelee);
            int skillThrow = ParseUtils.parseIntString("Shape", record.skillThrow(), line, filename, "throw skill");
            skills.put(PlayerSkill.SKILL_TO_HIT_THROW, skillThrow);
            int skillDig = ParseUtils.parseIntString("Shape", record.skillDig(), line, filename, "digging skill");
            skills.put(PlayerSkill.SKILL_DIGGING, skillDig);
            Flag<ObjectFlag> oFlags = new Flag<>(ObjectFlag.class);
            for (String oFlag : record.oFlags()) {
                if (!oFlags.grab(oFlag, ObjectFlag::lookupNoSentinel)) {
                    throw createError(line, filename, "an illegal object flag value: " + oFlag);
                }
            }
            Flag<PlayerFlag> pFlags = new Flag<>(PlayerFlag.class);
            for (String pFlag : record.pFlags()) {
                if (!pFlags.grab(pFlag, PlayerFlag::lookupNoSentinel)) {
                    throw createError(line, filename, "an illegal player flag value: " + pFlag);
                }
            }
            Map<ObjectModifier, Integer> values = new HashMap<>();
            Map<ElementEnum, ElementInfo> elementValues = new HashMap<>();
            // Both figures below are read as DECIMAL on purpose: C's find_value_arg calls strtol in base
            // 10, so [010] is ten. The combat: and skill-*: figures above are base 0, where 010 is eight.
            for (String key : record.values().keySet()) {
                String value = record.values().get(key);
                if (key.startsWith("RES_")) {
                    String keyStr = "ELEM_" + key.substring("RES_".length());
                    ElementEnum keyVal = ElementEnum.lookupNoSentinel(keyStr);
                    if (keyVal == null) {
                        throw createError(line, filename, "an illegal element name value: " + key);
                    }
                    int resLevel = ParseUtils.parseIntString("Shape", value, line, filename, "resist element", ParseUtils.Radix.DECIMAL);
                    ElementInfo info = elementValues.computeIfAbsent(keyVal, k -> new ElementInfo());
                    info.setResLevel(resLevel); 
                } else {
                    ObjectModifier omMod = ObjectModifier.lookupStrictNoSentinel(key);
                    if (omMod == null) {
                        throw createError(line, filename, "an illegal object modifier name value: " + key);
                    }
                    int intVal = ParseUtils.parseIntString("Shape", value, line, filename, "object modifier", ParseUtils.Radix.DECIMAL);
                    values.put(omMod, intVal);
                }
            }
            // EffectAssembler is all-or-nothing: the first effect that fails to resolve throws,
            // so a shape is never built with an effect silently missing.
            List<Effect> effects = EffectAssembler.assemble(record.effects(), filename);
            List<PlayerBlow> blowList = new ArrayList<>();
            // addFirst because C's parse_shape_blow pushes on the head: the last blow: line is index 0.
            for (String blow : record.blowMethod()) {
                blowList.addFirst(new PlayerBlow(blow));
            }

            PlayerShape shape = new PlayerShape(name, toa, toh, tod, skills, oFlags, pFlags,
                    values, elementValues, effects,
                    record.blowMethod().size(), blowList);
            // Set the index before adding the shape: size() is then the number of shapes already built,
            // which is C's shape_max++. The other way round, every sidx would be one too high.
            shape.setShapeIndex(shapes.size());
            shapes.addFirst(shape);
        }
        
        return shapes;
    }
    
    /**
     * Builds the exception for a flag or {@code values:} name that does not resolve, and logs its
     * message at fatal level. It returns the exception for the caller to throw; it does not throw it.
     *
     * <p>Function createError coded before 261222, commented in full on 261222.
     *
     * @param line         the line of the shape's {@code name:} directive
     * @param filename     the data file the shape came from
     * @param errorMessage what is wrong, worded to follow "has", such as
     *                     {@code "an illegal object flag value: BOGUS"}
     * @return the exception to throw, carrying the logged message
     */
    private DataFileParseException createError(int line, String filename, String errorMessage) {
        String message = "Shape starting at line: " + line + " of file: " + filename + " has " + errorMessage;
        logger.fatal(message);
        return new DataFileParseException(message);
    }
}