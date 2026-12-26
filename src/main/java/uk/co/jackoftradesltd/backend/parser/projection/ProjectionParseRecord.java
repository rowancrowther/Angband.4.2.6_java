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

package uk.co.jackoftradesltd.backend.parser.projection;

import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;

/**
 * The raw, still-textual capture of one {@code projection.txt} record, built by
 * {@code ProjectionReader} from the rows the grammar produces and resolved into a
 * {@link uk.co.jackoftradesltd.middle.game.event.projection.Projection} by
 * {@link ProjectionAssembler}.
 *
 * <p>A directive that is left out of a record is {@code null}, as C's zero-filled record holds
 * NULL or 0 there. Only {@code code} is always present, because the grammar starts a record at
 * {@code code:}, and {@code lineNumber} is always set. Every other field can be {@code null}:
 * {@code name}, {@code type}, {@code desc}, {@code playerDesc}, {@code blindDesc},
 * {@code lashDesc}, {@code numerator}, {@code denominator}, {@code divisor}, {@code damageCap},
 * {@code msgt}, {@code obvious}, {@code willWake} and {@code colour}.
 *
 * <p>The record stands in for C's {@code struct projection} in {@code obj-init.c}, as the
 * {@code parse_projection_*} handlers fill it. Its fifteen directive components follow the fifteen
 * directives {@code init_parse_projection} registers, in the same order, and each holds the text
 * after the tag. C's handlers read a {@code uint}, a {@code rand} or a {@code sym} there; here
 * {@link ProjectionAssembler} does that reading. C's {@code index} (the record's position, from 0)
 * and {@code next} (the link that builds its list) are not carried, because the reader hands the
 * assembler the records in file order. {@code lineNumber} has no counterpart in C's struct.
 *
 * <p>Where C's zero-filled record keeps 0, {@link ProjectionAssembler} gives {@code 0} for a
 * left-out {@code numerator}, {@code denominator}, {@code divisor} or {@code damageCap},
 * {@code false} for {@code obvious} and {@code willWake}, {@code MSG_GENERIC} for {@code msgt}
 * and {@code COLOUR_DARK} for {@code colour}.
 *
 * <p>Class ProjectionParseRecord coded before 260815, commented in full on 261020, absent
 * optional lines documented as {@code null}; updated on 261113 once every directive but
 * {@code code} became optional, on 261221 for the {@code code} and {@code colour} parameter
 * wording, the three spelling fixes and the class summary, and on 261222 for the correspondence
 * with C's struct, the directive tags and the values for a left-out directive.
 *
 * @param code        Computer code for this projection used by the game. In the first
 *                    25 records it must name the {@link ProjectionEnum} constant at
 *                    that position, in {@code list-elements.h} order. From the 26th
 *                    record on C never reads it, and a code that matches no constant
 *                    is stored as {@code PROJ_NONE} with no error
 * @param name        Human readable name for this projection.
 *                    {@link uk.co.jackoftradesltd.middle.objects.Brand} is linked
 *                    by this
 * @param type        Either 'element', 'environs', or 'monster'. Stored as a
 *                    {@link uk.co.jackoftradesltd.middle.combat.enums.ProjectionType}
 * @param desc        Descriptive name of this projection, used in object descriptions
 * @param playerDesc  The {@code player-desc:} directive. Similar to 'desc', used primarily
 *                    when describing: ball, orb...
 * @param blindDesc   The {@code blind-desc:} directive. How the projection is described when
 *                    the player can't see it
 * @param lashDesc    The {@code lash-desc:} directive. Description used for the "lash"
 *                    effect, i.e. spit or whip
 * @param numerator   Numerator of fraction of damage allowed through a player
 *                    resistance to an element
 * @param denominator Denominator of fraction of damage allowed through a player
 *                    resistance to an element. If this evaluates to 0, all damage
 *                    goes through. Can either be a single integer, or a simple
 *                    dice string
 * @param divisor     HP divisor used to divide the attacking creature's HP to
 *                    determine breath damage
 * @param damageCap   The {@code damage-cap:} directive. Maximum amount of damage regardless
 *                    of monster HP before resistance is applied
 * @param msgt        The message type name, resolved to a
 *                    {@link MessageType} used by the
 *                    message system. C refuses a name that is not a message type
 * @param obvious     Indicates whether the nature of the projection effect is
 *                    obvious to the player. Should be "1" if it is, or any other
 *                    non-negative number if it is not (normally "0"). C stores
 *                    {@code true} only for exactly 1
 * @param willWake    The {@code wake:} directive. Indicates whether this projection will
 *                    automatically wake affected monsters. Should be "1" if it will, or any
 *                    other non-negative number if it will not (normally "0"). C stores
 *                    {@code true} only for exactly 1
 * @param colour      The {@code color:} directive. Colour of the projection. Use either the
 *                    one-character colour code, which is matched case-sensitively, or the
 *                    full colour name, which is matched case-insensitively. C reads a name
 *                    of two or more characters as a full name, and makes a colour that
 *                    matches nothing white
 * @param lineNumber  Line number on which this projection record starts in
 *                    lib/gamedata/projection.txt
 * @author Rowan Crowther
 */
public record ProjectionParseRecord(String code, String name, String type, String desc,
                                    String playerDesc, String blindDesc, String lashDesc,
                                    String numerator, String denominator, String divisor,
                                    String damageCap, String msgt, String obvious,
                                    String willWake, String colour, int lineNumber) {
}