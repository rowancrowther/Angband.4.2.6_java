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
 * The grouping of object flags by purpose — sustains, protections, light, melee,
 * "bad" (negative) flags, digging, throwing, curse-only, etc. Used to organize
 * flags in displays. Mirrors the C original's {@code OFT_*} flag types
 * ({@code enum object_flag_type} in {@code src/obj-properties.h}). {@code OFT_MAX}
 * is the last constant and {@code OFT_NONE} the zero placeholder.
 *
 * <p>The string beside each constant is the exact {@code subtype:} token used in
 * {@code object_property.txt}, matched by {@link #lookupSubtype}; these
 * mirror the {@code streq} chain in C's {@code parse_object_property_subtype}
 * ({@code obj-init.c}). Note that three tokens do not transliterate from the
 * constant name — {@code sustain}/{@code protection}/{@code misc ability} map to
 * {@code OFT_SUST}/{@code OFT_PROT}/{@code OFT_MISC} — so the mapping has to be
 * spelled out rather than derived.
 *
 * <p>{@code subtype:} appears only on {@code type:flag} properties in the shipped data, though C's
 * handler stores it on whatever kind of property the record is. A property with no
 * {@code subtype:} line keeps {@link #OFT_NONE} (matching C's zero-initialized default).
 *
 * <p><b>Lookups.</b> There are two families, which answer different questions:
 * <ul>
 *   <li>By data-file token, the port of C's {@code streq} chain: {@link #lookupSubtype}, exact and
 *       case-sensitive, and {@link #lookupSubtypeNoSentinel}, which also refuses the empty token
 *       because C refuses an empty {@code subtype:} field. {@code ObjectProperty2Assembler} calls the
 *       second.</li>
 *   <li>By Java constant name, which C does not have: {@link #lookup}, case-blind with the
 *       {@code OFT_} prefix optional, and {@link #lookupNoSentinel}, which refuses the two
 *       placeholders.</li>
 * </ul>
 *
 * <p>The grouping is stored in {@code ObjectProperty}'s {@code subtype} (C's
 * {@code obj_property.subtype}). C's {@code init_rune} ({@code obj-knowledge.c}) skips
 * {@link #OFT_NONE}, {@link #OFT_LIGHT}, {@link #OFT_DIG}, {@link #OFT_THROW} and
 * {@link #OFT_CURSE_ONLY} when it counts and then lists the flag runes, so a flag of one of those
 * groupings is never a rune. {@code create_obj_flag_mask} ({@code obj-properties.c}) takes a
 * list of groupings (or, when its {@code id} argument is true, of {@code OFID_*} categories) that
 * must end with {@link #OFT_MAX}: the constant is the list's terminator, not a grouping to match.
 * {@code obj-make.c} calls it with {@link #OFT_SUST}, and with {@link #OFT_PROT} and
 * {@link #OFT_MISC}.
 *
 * <p>coded on 2026-10-08 / commented in full on 2026-10-08, updated on 2026-12-19 to describe the
 * two families of lookup
 *
 * @author Rowan Crowther
 */
public enum ObjectFlagType {
    /** Placeholder: a property with no {@code subtype:} line. C's {@code OFT_NONE = 0}. */
    OFT_NONE(""),
    /** Sustains a stat. */
    OFT_SUST("sustain"),
    /** Protection from an effect. */
    OFT_PROT("protection"),
    /** A good property, suitable for ego items. */
    OFT_MISC("misc ability"),
    /** Applicable only to light sources. */
    OFT_LIGHT("light"),
    /** Applicable only to melee weapons. */
    OFT_MELEE("melee"),
    /** An undesirable flag. */
    OFT_BAD("bad"),
    /** Applicable only to diggers. */
    OFT_DIG("dig"),
    /** Applicable only to throwables. */
    OFT_THROW("throw"),
    /** Only relevant as part of a curse. */
    OFT_CURSE_ONLY("curse-only"),
    /**
     * Last constant, not a real grouping: C's {@code OFT_MAX}, which ends the argument list of
     * {@code create_obj_flag_mask}. Its empty token is never reached by
     * {@link #lookupSubtype} because {@link #OFT_NONE} matches first. C's {@code OFT_MAX}.
     */
    OFT_MAX("");

    /**
     * The {@code subtype:} token this constant is written as in the data file.
     * Empty for the two non-data placeholders ({@link #OFT_NONE}, {@link #OFT_MAX}).
     * C has no counterpart: the tokens live only in the {@code streq} chain of
     * {@code parse_object_property_subtype} ({@code obj-init.c}).
     *
     * <p>coded on 2026-10-08 / commented in full on 2026-10-08
     */
    private final String subtypeText;

    /**
     * Bind a flag grouping to its data-file token. Java-only: C's enum carries no
     * payload.
     *
     * <p>coded on 2026-10-08 / commented in full on 2026-10-08
     *
     * @param subtypeText the {@code subtype:} token
     */
    ObjectFlagType(String subtypeText) {
        this.subtypeText = subtypeText;
    }

    /**
     * Resolve a data-file {@code subtype:} token to its grouping. Case-sensitive and
     * exact, mirroring C's {@code streq} dispatch.
     *
     * <p>The empty string resolves to {@link #OFT_NONE} because {@code OFT_NONE} is declared
     * before {@code OFT_MAX}, the other constant carrying an empty token — first match wins. That is
     * a property of this lookup and not of C's chain, which has no branch for {@code ""}; a caller
     * resolving a {@code subtype:} line wants {@link #lookupSubtypeNoSentinel}, which refuses it. Any
     * other spelling, including a different case or surrounding whitespace, is unrecognized, and so
     * is a {@code null} token.
     *
     * <p>Replaces the {@code streq} chain in C's {@code parse_object_property_subtype}
     * ({@code obj-init.c}). C writes the result straight into the record and returns
     * the error; this returns {@code null} and leaves the error to the caller.
     *
     * <p>coded on 2026-10-08 / commented in full on 2026-12-19
     *
     * @param subtype the token from {@code object_property.txt}
     * @return the matching grouping, or {@code null} if the token is unrecognized
     * (C returns {@code PARSE_ERROR_INVALID_SUBTYPE})
     */
    public static ObjectFlagType lookupSubtype(String subtype) {
        if (subtype == null) return null;
        
        return Arrays.stream(values())
                .filter(o -> o.getSubtypeText().equals(subtype))
                .findFirst().orElse(null);
    }
    
    /**
     * Resolve a data-file {@code subtype:} token as {@link #lookupSubtype} does, but answer
     * {@code null} for the two placeholders, {@link #OFT_NONE} and {@link #OFT_MAX}, which both carry
     * the empty text. This is the form {@code ObjectProperty2Assembler.parseSubtype} calls: a line
     * whose value is {@code ""} is refused, as C refuses it ({@code parser_parse} gives
     * {@code PARSE_ERROR_MISSING_FIELD}, and no {@code streq} branch of
     * {@code parse_object_property_subtype} in {@code obj-init.c} matches {@code ""}). A
     * {@code null} token also gives {@code null}.
     *
     * <p>Function lookupSubtypeNoSentinel coded on 261219, commented in full on 261219.
     *
     * @param subtype the token from {@code object_property.txt}
     * @return the matching grouping, or {@code null} if the token is unrecognized or empty
     */
    public static ObjectFlagType lookupSubtypeNoSentinel(String subtype) {
        ObjectFlagType result = lookupSubtype(subtype);
        
        if (result == OFT_NONE || result == OFT_MAX)
            result = null;
        
        return result;
    }
    
    /**
     * Resolve a Java constant name to its grouping: {@code "DIG"}, {@code "dig"}, {@code "OFT_DIG"}
     * and {@code "oft_dig"} all give {@link #OFT_DIG}. The comparison is case-blind
     * ({@code toUpperCase(Locale.ROOT)}) and the {@code OFT_} prefix is added when it is missing, so
     * the placeholders are found too: {@code "NONE"} gives {@link #OFT_NONE} and {@code "MAX"} gives
     * {@link #OFT_MAX}. A data-file token such as {@code "sustain"} or {@code "misc ability"} is not a
     * name and gives {@code null}; use {@link #lookupSubtype} for those. The empty string becomes
     * {@code "OFT_"}, which names nothing, and gives {@code null}.
     *
     * <p>C has no counterpart: its enum is read only through the {@code streq} chain.
     *
     * <p>Function lookup coded on 2026-12-19, commented in full on 2026-12-19.
     *
     * @param name the constant name, with or without the {@code OFT_} prefix, in any case
     * @return the matching grouping, or {@code null} if no constant has that name
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public static ObjectFlagType lookup(String name) {
        if (!name.toUpperCase(Locale.ROOT).startsWith("OFT_"))
            name = "OFT_" + name;
        
        String search = name.toUpperCase(Locale.ROOT);
        
        return Arrays.stream(values()).filter(n -> search.equals(n.name())).findFirst().orElse(null);
    }

    /**
     * Resolve a Java constant name as {@link #lookup} does, but answer {@code null} for the two
     * placeholders, {@link #OFT_NONE} and {@link #OFT_MAX}, which are not real groupings.
     *
     * <p>Function lookupNoSentinel coded on 2026-12-19, commented in full on 2026-12-19.
     *
     * @param name the constant name, with or without the {@code OFT_} prefix, in any case
     * @return the matching grouping, or {@code null} if no constant has that name or it is a placeholder
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public static ObjectFlagType lookupNoSentinel(String name) {
        ObjectFlagType result = lookup(name);
        
        if (result == OFT_NONE || result == OFT_MAX)
            result = null;
        
        return result;
    }

    /**
     * The {@code subtype:} token for this grouping, the inverse of
     * {@link #lookupSubtype}. Empty for {@link #OFT_NONE} and {@link #OFT_MAX}.
     *
     * <p>coded on 2026-10-08 / commented in full on 2026-12-19
     *
     * @return the {@code subtype:} token for this grouping
     */
    public String getSubtypeText() {
        return subtypeText;
    }
}
