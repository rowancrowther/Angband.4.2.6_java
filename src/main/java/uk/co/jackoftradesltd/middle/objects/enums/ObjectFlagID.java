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

package uk.co.jackoftradesltd.middle.objects.enums;

import java.util.Arrays;
import java.util.Locale;

/**
 * How an object flag becomes known to the player — never, by normal use, after a
 * timed delay, or immediately on wielding. Mirrors the C original's
 * {@code OFID_*} identification categories ({@code enum object_flag_id} in
 * {@code src/obj-properties.h}). {@code OFID_NONE} is the zero placeholder; unlike
 * {@link ObjectFlagType} there is no {@code OFID_MAX}, and C's enum is not built from
 * an X-macro list, so the four values are simply spelled out in order
 * ({@code OFID_NONE = 0} up to {@code OFID_WIELD = 3}).
 *
 * <p>The string beside each constant is the exact {@code id-type:} token used in
 * {@code object_property.txt}, matched by {@link #lookupMethod}; these mirror the
 * {@code streq} chain in C's {@code parse_object_property_id_type}
 * ({@code obj-init.c}). {@code on effect} → {@link #OFID_NORMAL} is the one
 * mapping that shares nothing with the constant name, so it cannot be derived.
 * {@code id-type:} appears only on {@code type:flag} properties in the shipped data, though C's
 * handler stores it on whatever kind of property the record is.
 *
 * <p>A property with no {@code id-type:} line keeps {@link #OFID_NONE} (matching C's
 * zero-initialized {@code obj_property.id_type}). A data file cannot name {@code OFID_NONE}
 * explicitly: an {@code id-type:} line with nothing after it is a syntax error here
 * and a missing-field error in C's parser, and C's chain has no branch for it.
 *
 * <p><b>Lookups.</b> There are two families, which answer different questions:
 * <ul>
 *   <li>By data-file token, the port of C's {@code streq} chain: {@link #lookupMethod}, exact and
 *       case-sensitive, and {@link #lookupMethodNoSentinel}, which also refuses the empty token
 *       because C refuses an empty {@code id-type:} field. {@code ObjectProperty2Assembler} calls the
 *       second.</li>
 *   <li>By Java constant name, which C does not have: {@link #lookup}, case-blind with the
 *       {@code OFID_} prefix optional, and {@link #lookupNoSentinel}, which refuses
 *       {@link #OFID_NONE}.</li>
 * </ul>
 *
 * <p>The category is stored in {@code ObjectProperty}'s {@code idType} (C's
 * {@code obj_property.id_type}). C's {@code create_obj_flag_mask}
 * ({@code obj-properties.c}) selects flags by category when its {@code id} argument is true,
 * the list then naming {@code OFID_*} values and ending with {@code OFT_MAX}. {@code obj-knowledge.c}
 * asks for {@link #OFID_WIELD} (what a wielded object makes obvious) and {@link #OFID_TIMED}
 * (what is learned over time).
 *
 * <p>coded on 2026-10-08 / commented in full on 2026-10-14, updated on 2026-12-19 to describe the
 * two families of lookup
 *
 * @author Rowan Crowther
 */
public enum ObjectFlagID {
    /**
     * Never shown: the flag is not identified by any of the three methods, and is the
     * value a property with no {@code id-type:} line receives. C's
     * {@code OFID_NONE = 0}. Its token is the empty string.
     */
    OFID_NONE(""),
    /**
     * Identified through normal use: the flag becomes known when its effect is noticed.
     * C's {@code OFID_NORMAL}; the data-file token is {@code on effect}.
     */
    OFID_NORMAL("on effect"),
    /**
     * Identified after a timed delay of use: the flag becomes obvious after a while.
     * C's {@code OFID_TIMED}; the data-file token is {@code timed}.
     */
    OFID_TIMED("timed"),
    /**
     * Identified immediately on wielding: the flag is obvious as soon as the object is
     * worn. C's {@code OFID_WIELD}; the data-file token is {@code on wield}.
     */
    OFID_WIELD("on wield");

    /**
     * The {@code id-type:} token this constant is written as in the data file. Empty for
     * {@link #OFID_NONE}.
     *
     * <p>Field idMethod coded on 2026-10-08, commented in full on 2026-10-14.
     */
    private final String idMethod;

    /**
     * Bind an identification category to its data-file token.
     *
     * <p>coded on 2026-10-08 / commented in full on 2026-10-14
     *
     * @param idMethod the {@code id-type:} token
     */
    private ObjectFlagID(String idMethod) {
        this.idMethod = idMethod;
    }

    /**
     * The {@code id-type:} token for this category, the inverse of {@link #lookupMethod}.
     * Empty for {@link #OFID_NONE}.
     *
     * <p>coded on 2026-10-08 / commented in full on 2026-12-19
     *
     * @return the {@code id-type:} token for this category
     */
    public String getIdMethod() {
        return this.idMethod;
    }

    /**
     * Resolve a Java constant name to its category: {@code "WIELD"}, {@code "wield"},
     * {@code "OFID_WIELD"} and {@code "ofid_wield"} all give {@link #OFID_WIELD}. The comparison is
     * case-blind ({@code toUpperCase(Locale.ROOT)}) and the {@code OFID_} prefix is added when it is
     * missing, so {@code "NONE"} gives {@link #OFID_NONE}. A data-file token such as
     * {@code "on effect"} or {@code "timed "} is not a name and gives {@code null}, though
     * {@code "timed"} happens to be one; use {@link #lookupMethod} for tokens. The empty string
     * becomes {@code "OFID_"}, which names nothing, and gives {@code null}. There is no
     * {@code OFID_MAX}, so {@code "MAX"} gives {@code null}.
     *
     * <p>C has no counterpart: its enum is read only through the {@code streq} chain.
     *
     * <p>coded on 2026-10-08 / commented in full on 2026-12-19 (rewritten: the block described the
     * token lookup, which is now {@link #lookupMethod})
     *
     * @param id the constant name, with or without the {@code OFID_} prefix, in any case
     * @return the matching category, or {@code null} if no constant has that name
     * @throws NullPointerException if {@code id} is {@code null}
     */
    public static ObjectFlagID lookup(String id) {
        if (!id.toUpperCase(Locale.ROOT).startsWith("OFID_"))
            id = "OFID_" + id;
        
        String search = id.toUpperCase(Locale.ROOT);
        
        return Arrays.stream(values()).filter(o -> o.name().equals(search))
                .findFirst().orElse(null);
    }
    
    /**
     * Resolve a Java constant name as {@link #lookup} does, but answer {@code null} for the
     * placeholder {@link #OFID_NONE}, which is not a real category.
     *
     * <p>Function lookupNoSentinel coded on 2026-12-19, commented in full on 2026-12-19.
     *
     * @param id the constant name, with or without the {@code OFID_} prefix, in any case
     * @return the matching category, or {@code null} if no constant has that name or it is {@code OFID_NONE}
     * @throws NullPointerException if {@code id} is {@code null}
     */
    public static ObjectFlagID lookupNoSentinel(String id) {
        ObjectFlagID result = lookup(id);
        
        if (result == OFID_NONE)
            return null;
        
        return result;
    }
    
    /**
     * Resolve a data-file {@code id-type:} token by its text, exact and case-sensitive, as C's
     * {@code streq} chain in {@code parse_object_property_id_type} ({@code obj-init.c}) does:
     * {@code "on effect"}, {@code "timed"} and {@code "on wield"} give {@link #OFID_NORMAL},
     * {@link #OFID_TIMED} and {@link #OFID_WIELD}. The empty string gives {@link #OFID_NONE}, which
     * carries the empty text; {@link #lookupMethodNoSentinel} is the form that refuses it, and the
     * one a caller resolving an {@code id-type:} line wants. A {@code null} token gives {@code null}.
     *
     * <p>Function lookupMethod coded on 261219, commented in full on 261219.
     *
     * @param method the token from {@code object_property.txt}
     * @return the matching category, or {@code null} if no category has that text
     */
    public static ObjectFlagID lookupMethod(String method) {
        return Arrays.stream(values()).filter(f -> f.getIdMethod().equals(method)).findFirst().orElse(null);
    }
    
    /**
     * Resolve a data-file {@code id-type:} token as {@link #lookupMethod} does, but answer
     * {@code null} for {@link #OFID_NONE}, so an empty token is refused. This is the form
     * {@code ObjectProperty2Assembler.parseIdType} calls. C refuses an empty field before the handler
     * runs ({@code parser_parse} gives {@code PARSE_ERROR_MISSING_FIELD}), and no {@code streq} branch
     * matches {@code ""}.
     *
     * <p>Function lookupMethodNoSentinel coded on 261219, commented in full on 261219.
     *
     * @param method the token from {@code object_property.txt}
     * @return the matching category, or {@code null} if the token is unrecognized or empty
     */
    public static ObjectFlagID lookupMethodNoSentinel(String method) {
        ObjectFlagID result = lookupMethod(method);
        
        if (result == OFID_NONE)
            result = null;
        
        return result;
    }
}
