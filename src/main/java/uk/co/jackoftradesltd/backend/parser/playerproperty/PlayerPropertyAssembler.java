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

package uk.co.jackoftradesltd.backend.parser.playerproperty;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.middle.game.event.projection.Projection;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.game.globals.registry.WorldRegistry;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectModifier;
import uk.co.jackoftradesltd.middle.player.PlayerProperty;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Second stage of the {@code player_property.txt} pipeline: turns the raw string
 * {@link PlayerPropertyParseRecord}s emitted by the {@code PlayerPropertyGrammar}
 * parser into fully resolved {@link PlayerProperty} domain objects. This is where
 * the look-ups the grammar deliberately avoids finally happen (Java port of the
 * {@code parse_player_prop_*} handlers in {@code init.c}):
 * <ul>
 *   <li>{@code type} - {@code player}/{@code object}/{@code element} - into a
 *       {@link PlayerProperty.PlayerPropertyType};</li>
 *   <li>{@code code} into a flag enum: for a {@code player} property the
 *       {@code PF_}-prefixed {@link PlayerFlag}, for an {@code object} property the
 *       {@code OF_}-prefixed {@link ObjectFlag} ({@code element} properties carry no
 *       code, so both default to their {@code _NONE} member);</li>
 *   <li>each {@code bindui} into a {@link PlayerProperty.BindUI} that carries the combined
 *       {@code name + tag} string (e.g. {@code stat_mod_ui_compact_0<STR>}) and the binding's
 *       value, {@code special} and {@code aux} flags. The entry name is kept raw: nothing here
 *       looks it up in the UI-entry registry (see {@link GameConstants}), so a name that matches
 *       no entry survives, where C's {@code bind_player_ability_to_ui_entry_by_name} discards
 *       the binding without a message;</li>
 *   <li>{@code value} - {@code 1} (resistance), {@code 3} (immunity) or {@code -1}
 *       (vulnerability) - into the {@code int} that {@link PlayerProperty#getValue()} returns,
 *       as {@code parse_player_prop_value} stores it with {@code parser_getint}. A record with no
 *       {@code value:} line keeps {@code 0}. C parses the line for every type but only an
 *       {@code element} record's value reaches the stored ability, so this keeps the value for
 *       {@code element} records and gives {@code 0} to the other two.</li>
 * </ul>
 * <p>
 * An {@code element}-typed record is a template, not a finished property: C's
 * {@code finish_parse_player_prop} in {@code init.c} expands one such record into
 * one {@code player_ability} per real element, and {@link #spreadPlayerPropertyOut} is that
 * expansion. For each {@link ElementEnum} it looks up the {@link Projection} the element
 * resolves to (by {@link ElementEnum#getProjectionEnum()}, since the port has no positional
 * array to index the way C indexes {@code projections[i]}) and builds the display name and
 * description from {@link Projection#getName()} exactly as C builds them from
 * {@code projections[i].name} - capitalizing only the string's first character, the way
 * {@code my_strcap} ({@code z-util.c}) does, not every word. The record's own
 * {@code name:}/{@code desc:} text (e.g. {@code "Resistance"}/{@code "You resist"}) supplies
 * the fixed half of each of the two built strings, so the same template correctly yields
 * {@code "Cold Resistance"}, {@code "Fire Immunity"} and {@code "Poison Vulnerability"}
 * depending on which of {@code player_property.txt}'s three element-type records it came
 * from. Each expanded property's {@code bindui} entries are also re-suffixed with
 * {@code <ELEMENT_CODE>}, mirroring C's {@code list_element_names[i]} tag on the bound UI
 * entry name - note this is the element's own code, not the {@link Projection} name, so
 * {@code ELEM_ELEC} tags as {@code <ELEC>} even though it displays as "Lightning".
 * <p>
 * Assembly is fail-fast, as the C parser is: the first bad field ends the load with a
 * {@link DataFileParseException} that names the record's source line and the file. These are
 * refused, each as C refuses it:
 * <ul>
 *   <li>a {@code code} that is not in the flag list for the record's type ({@code NONE} is in
 *       both of C's lists and loads, and {@code MAX} is in the object list and loads);</li>
 *   <li>any {@code code} on an {@code element} record;</li>
 *   <li>a {@code value:} or a {@code bindui} aux that is not a number. Both are {@code int}
 *       fields to C's parser, which reads them with {@code strtol} in base 0 ({@code 0x1}, {@code 010}
 *       and {@code +1} are numbers); the aux goes through {@link ParseUtils#isTrue(String)}, which
 *       answers only whether the figure is non-zero;</li>
 *   <li>a {@code bindui} value that is neither {@code special} nor a decimal number, or that
 *       is {@code INT_MAX} or beyond.</li>
 * </ul>
 * <p>
 * Accepted deviations, none of which the shipped data can reach:
 * <ul>
 *   <li>(decided 261027) a number outside the {@code int} range is refused or clamped, where C
 *       wraps it to 32 bits;</li>
 *   <li>(decided 261029) a {@code bindui} value of {@code -2147483648} or below loads as
 *       {@code -2147483647}, where C refuses it; only the positive limit is refused;</li>
 *   <li>(decided 261029) a record's bindings stay in file order. C prepends each
 *       {@code bindui:} line to a list and binds from the head, so it binds the last line first.
 *       The order is only observable when one property binds the same UI entry twice, and no
 *       shipped record does;</li>
 *   <li>a record with no {@code desc:} line has the empty string for its description, where C
 *       has {@code NULL};</li>
 *   <li>a record with no {@code name:} line has the empty string for its name, where C has
 *       {@code NULL}.</li>
 * </ul>
 * <p>
 * The {@code default} arm of the {@code type} switch, which builds a
 * {@link PlayerProperty.PlayerPropertyType#PROP_TYPE_OBJECT_MODIFIER} property and resolves an
 * {@code OM_} code, has no counterpart in C and cannot be reached through the grammar, whose
 * {@code TYPE_VALUE} token admits only {@code player}, {@code object} and {@code element}.
 * Only a hand-built {@link PlayerPropertyParseRecord} gets there.
 *
 * <p>Class PlayerPropertyAssembler coded before 260915, commented in full on 261221 (the aux and
 * {@code value:} reading described 261107).
 *
 * @author Rowan Crowther
 */
public class PlayerPropertyAssembler implements Assembler<PlayerPropertyParseRecord, List<PlayerProperty>> {
    /**
     * Sink for the {@code fatal} line logged just before each {@link DataFileParseException} is
     * thrown, so the message reaches the log as well as the caller.
     *
     * <p>Field logger coded before 260915, commented in full on 261221.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Resolve each {@link PlayerPropertyParseRecord} into a {@link PlayerProperty}, in file order,
     * following the {@code parse_player_prop_*} handlers and {@code finish_parse_player_prop} in
     * {@code init.c}. Per record:
     * <ol>
     *   <li>the {@code type} picks the property type;</li>
     *   <li>a non-empty {@code code} is looked up as {@code PF_<code>} for a {@code player}
     *       record or {@code OF_<code>} for an {@code object} record. {@code NONE} is accepted for
     *       both, and {@code OF_MAX} for an {@code object} record, as C's two lists do. A code on
     *       an {@code element} record is refused;</li>
     *   <li>each {@code bindui} gives a {@link PlayerProperty.BindUI}, named by the grammar's entry
     *       name followed by its {@code <TAG>} (C keeps the two as one symbol): the aux is a flag
     *       when non-zero, read by {@link ParseUtils#isTrue(String)} with {@code strtol} base 0 rules
     *       ({@code 00} and {@code -0} are not, {@code 0x1} and {@code -1} are), {@code special} gives value 0 with the
     *       special flag, and any other value is read in base 10 and refused at {@code INT_MAX}
     *       or {@code INT_MIN} (the negative limit is the accepted deviation in the class
     *       block);</li>
     *   <li>the {@code value:} text is read as {@code parser_getint} does, with no text giving 0.
     *       An {@code element} record keeps it; the other two types store 0, as C leaves the
     *       field zeroed;</li>
     *   <li>an {@code element} record is expanded into one property per element,
     *       {@code ELEM_ACID} to {@code ELEM_ARROW} (C's {@code list_element_names} less its
     *       {@code NULL} end), through {@link #spreadPlayerPropertyOut}. A property whose element
     *       finds no {@link Projection} is left out, which C cannot meet.</li>
     * </ol>
     * Bindings keep file order, not C's reverse order (accepted deviation, class block).
     *
     * <p>Every refusal logs at {@code fatal} and throws, so no record is skipped.
     *
     * <p>The checks on one record run in a fixed order: {@code code}, then each {@code bindui} in
     * file order, then {@code value}. C runs each handler as its line is read, so when a record
     * has two bad directives C stops at the one that comes first in the file, where this stops at
     * the first of those three. The load ends either way; only the message can differ. The line
     * quoted is the one the record starts on ({@code type:}), as the parse record carries no
     * other.
     *
     * <p>Function assemble coded before 260915, commented in full on 261221 (soft-error path
     * removed 261105, {@code OF_MAX} accepted 261105, aux and {@code value:} reading 261107, check
     * order described 261221).
     *
     * @param records  the raw parse records, in file order, from the grammar.
     * @param filename the file being read, quoted in each message.
     * @return the {@link PlayerProperty} objects, in file order, with each {@code element}
     * record expanded in place.
     * @throws DataFileParseException on the first field C refuses.
     */
    @Override
    public List<PlayerProperty> assemble(@NotNull List<PlayerPropertyParseRecord> records,
                                         @NotNull String filename) {
        List<PlayerProperty> results = new ArrayList<>();

        for (PlayerPropertyParseRecord record : records) {
            int line = record.line();
            PlayerProperty.PlayerPropertyType ppt = switch (record.type()) {
                case "element" -> PlayerProperty.PlayerPropertyType.PROP_TYPE_ELEMENT;
                case "object" -> PlayerProperty.PlayerPropertyType.PROP_TYPE_OBJECT;
                case "player" -> PlayerProperty.PlayerPropertyType.PROP_TYPE_PLAYER;
                default -> PlayerProperty.PlayerPropertyType.PROP_TYPE_OBJECT_MODIFIER;
            };
            ObjectFlag oFlag = ObjectFlag.OF_NONE;
            PlayerFlag pFlag = PlayerFlag.PF_NONE;
            ElementEnum eCode = ElementEnum.ELEM_NONE;
            ObjectModifier omCode = ObjectModifier.OM_NONE;
            boolean extendToAllElements = ppt == PlayerProperty.PlayerPropertyType.PROP_TYPE_ELEMENT;

            if (!record.code().isEmpty()) {
                if (ppt == PlayerProperty.PlayerPropertyType.PROP_TYPE_OBJECT) {
                    oFlag = ObjectFlag.lookup(record.code());
                    if (oFlag == null) {
                        String msg = "Player property starting at line: " + line + " of file: " + filename + " has " +
                                "an illegal object flag value: " + record.code();
                        logger.fatal(msg);
                        throw new DataFileParseException(msg);
                    }
                } else if (ppt == PlayerProperty.PlayerPropertyType.PROP_TYPE_PLAYER) {
                    pFlag = PlayerFlag.lookup(record.code());
                    if (pFlag == null) {
                        String msg = "Player property starting at line: " + line + " of file: " + filename + " has " +
                                "an illegal player flag value: " + record.code();
                        logger.fatal(msg);
                        throw new DataFileParseException(msg);
                    }
                } else if (ppt == PlayerProperty.PlayerPropertyType.PROP_TYPE_ELEMENT) {
                    String msg = "Player property starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal code for an element value: " + record.code();
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                } else {
                    omCode = ObjectModifier.lookupNoSentinel(record.code());
                    if (omCode == null) 
                    {
                        String msg = "Player property starting at line: " + line + " of file: " + filename + " has " +
                                "an illegal object modifier value: " + record.code();
                        logger.fatal(msg);
                        throw new DataFileParseException(msg);
                    }
                }
            }
            
            List<PlayerProperty.BindUI> bindings = new ArrayList<>();
            for (List<String> b : record.bindui()) {
                Optional<Boolean> auxVal = ParseUtils.isTrue(b.get(2));
                if (auxVal.isEmpty()) {
                    String msg = "Player property starting at line: " + line + " of file: " + filename + " has " +
                            "an invalid bindui auxiliary value: " + b.get(2);
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                boolean aux = auxVal.get();
                int value;
                String b3 = b.get(3);
                boolean special = b3.equals("special");
                if (special) {
                    value = 0;
                } else {
                    int sign = ParseUtils.signFound(b3);
                    if (sign != 0) {
                        b3 = b3.substring(1);
                    }
                    
                    if (ParseUtils.onlyDigits(b3)) {
                        value = ParseUtils.parseIntString("Player property", b3, line, filename, "bindui", ParseUtils.Radix.DECIMAL);
                        if (sign != 0)
                            value = value * sign;
                    } else {
                        String msg = "Player property starting at line: " + line + " of file: " + filename + " has " +
                                "an invalid bindui value: " + b.get(3);
                        logger.fatal(msg);
                        throw new DataFileParseException(msg);
                    }
                }
                // C refuses v <= INT_MIN || v >= INT_MAX in parse_player_prop_bindui. The digits are read
                // unsigned and clamped at 2147483647 before the sign is applied, so -2147483648 arrives as
                // -2147483647 and the INT_MIN test cannot fire (accepted deviation, class block).
                if (value == Integer.MIN_VALUE || value == Integer.MAX_VALUE) {
                    String msg = "Player property starting at line: " + line + " of file: " + filename + " has " +
                            "an out of range bindui value: " + value;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                String bindui = b.get(0);
                if (!b.get(1).isEmpty())
                    bindui = bindui + "<" + b.get(1) + ">";
                bindings.add(new PlayerProperty.BindUI(bindui, value, special, aux));
            }
            String name = record.name();
            String desc = record.desc();
            // Read for every type, not just element: C's parse_player_prop_value runs parser_getint
            // whatever the type, so a bad figure on a player or object record ends the load too.
            int value = ParseUtils.parseIntString("Player property", record.value(), line, filename, "");

            if (extendToAllElements) {
                for (ElementEnum e : ElementEnum.values()) {
                    // C loops i over list_element_names less its NULL end, which has no NONE or MAX row.
                    if (e == ElementEnum.ELEM_MAX || e == ElementEnum.ELEM_NONE)
                        continue;

                    PlayerProperty pp = new PlayerProperty(ppt, pFlag, oFlag, e, omCode, bindings, name, desc, value);

                    pp = spreadPlayerPropertyOut(pp, e);

                    if (pp != null)
                        results.add(pp);
                }
            } else {
                // The 0 is deliberate, not a missed argument: finish_parse_player_prop never copies the
                // value for a player or object record, so only an element record keeps it.
                results.add(new PlayerProperty(
                        ppt, pFlag, oFlag, eCode, omCode, bindings, name, desc, 0)
                );
            }
        }

        return results;
    }

    /**
     * Expands one {@code element}-typed template property into the concrete property for a
     * single element - the per-element body of C's expansion loop in
     * {@code finish_parse_player_prop} in {@code init.c}.
     *
     * <p>Re-suffixes every bound {@code bindui} entry's UI-entry name with {@code <ELEMENT>}
     * (C: {@code list_element_names[i]}) and looks up the {@link Projection}
     * {@code e} resolves to via {@link ElementEnum#getProjectionEnum()} - the port's substitute
     * for C's positional {@code projections[i]}, since the two enums carry no shared array
     * index. If no such projection exists (the two enums have drifted apart; see
     * {@link ElementEnum#getProjectionEnum()}) this contributes nothing rather than building a
     * name from a missing lookup, which C cannot do because its indexing is guaranteed valid by
     * {@code parse_projection_code}'s element/order check.
     *
     * <p>Builds the finished display name and description the way C does in
     * {@code finish_parse_player_prop}: the name is the projection's {@link Projection#getName()} with
     * only its first character capitalized (C: {@code my_strcap}, {@code z-util.c}) followed
     * by {@code pp}'s own name (e.g. {@code "Cold" + " " + "Resistance"}); the description is
     * {@code pp}'s own description followed by the projection name and a trailing period (C:
     * {@code format("%s %s.", ...)}), matching C's asymmetry of putting the period only on the
     * description, never the name.
     *
     * <p>The bindings are re-suffixed in the order {@code pp} holds them, which is file order (the
     * accepted deviation in the class block; C walks its reversed list).
     *
     * <p>The tag is the element's constant name without its {@code ELEM_} prefix, which is what
     * {@code list_element_names} holds ({@code ELEM_HOLY_ORB} tags as {@code <HOLY_ORB>}). The
     * caller visits every {@link ElementEnum} but {@code ELEM_NONE} and {@code ELEM_MAX}, which
     * is the twenty-five entries C's loop covers.
     *
     * <p>Function spreadPlayerPropertyOut coded on 260924, commented in full on 261221.
     *
     * @param pp the template property for one {@code type:element} record, carrying that
     *           record's own name/description/bindings/value ahead of expansion
     * @param e  the element to expand {@code pp} for
     * @return the property built for {@code e}, or {@code null} if {@code e} has no matching
     * {@link Projection}
     */
    private PlayerProperty spreadPlayerPropertyOut(PlayerProperty pp, ElementEnum e) {
        List<PlayerProperty.BindUI> newBindings = new ArrayList<>();

        String tag = e.name().substring("ELEM_".length());
        for (PlayerProperty.BindUI bindUI : pp.getEntries()) {
            PlayerProperty.BindUI newBindUI =
                    new PlayerProperty.BindUI(bindUI.uiEntry() + "<" + tag + ">",   // BINDUI<ACID>
                            bindUI.value(), bindUI.special(), bindUI.aux());
            newBindings.add(newBindUI);
        }

        ProjectionEnum projCode = e.getProjectionEnum();

        Projection projection = WorldRegistry.lookupProjectionByCode(projCode);

        if (projection == null)
            return null;

        String projName = projection.getName();

        String resistName = projName.substring(0, 1).toUpperCase() + projName.substring(1) + " "
                + pp.getName();

        String nameStr = pp.getDescription() + " " + projName + ".";

        return new PlayerProperty(pp.getPlayerPropertyType(), pp.getpCode(), pp.getoCode(),
                e, pp.getomCode(), newBindings, resistName, nameStr, pp.getValue());
    }
}