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

package uk.co.jackoftradesltd.channel.enums;

import java.util.Arrays;
import java.util.Locale;

/**
 * The elements used in spells and other attacks, and by objects, curses, races and shapes to say
 * what they resist, ignore or are damaged by. Brands and slays do not use this list.
 * Mirrors the C original's {@code ELEM_*} list; the constants are self-describing
 * and documented collectively here. {@code ELEM_MAX} is the count sentinel.
 *
 * <p>The declaration order matches {@code src/list-elements.h} exactly, and must: C's projection
 * parser checks each of the first {@code ELEM_MAX} entries of {@code projection.txt} against the
 * element of the same position and refuses to load if they disagree, so the two files are locked
 * together. {@link #getProjectionEnum} relies on the same correspondence, by name rather than by
 * position.
 *
 * <p>Unlike C, this enum carries an {@code ELEM_NONE} zero placeholder, so an element's
 * {@link #ordinal()} is one greater than its C value. Most of the port holds the constant itself,
 * but code that needs C's number has to allow for the difference: {@code ObjectProperty2Assembler},
 * {@code UIEntryAssembler}, {@code UIEntryBaseAssembler}, {@code UIEntry.setParamIndex} and
 * {@code HelperFunctions.getElementName} each add or subtract one. Moving {@code ELEM_NONE} would
 * break all of them.
 *
 * <p>The same placeholders are visible to {@link #lookup(String)}, which finds an element by its
 * name with or without the {@code ELEM_} prefix: C's bare name ({@code "FIRE"}) and the whole
 * constant name ({@code "ELEM_FIRE"}) find the same constant. C's name list holds only the real
 * elements, so {@link #ELEM_NONE} and {@link #ELEM_MAX} are answers that lookup can give and C's
 * search cannot. {@link #lookupStrictNoSentinel(String)} finds exactly the names C does, and is the
 * one for a data-file name that C compares exactly.
 *
 * <p>Each constant is built with three flags, in the order {@code isBase}, {@code isHigh},
 * {@code hasResistRune}. The four base elements (acid to cold) are base and resistable; poison to
 * disenchantment are "high" and resistable; water to arrow are none of the three, and so are the
 * two placeholders. The flags stand in for the ordinal ranges C delimits in {@code src/object.h}
 * with {@code ELEM_BASE_MIN}/{@code ELEM_BASE_MAX} and {@code ELEM_HIGH_MIN}/{@code ELEM_HIGH_MAX}.
 *
 * <p>Enum ElementEnum coded before 260817, commented in full on 261224.
 *
 * @author Rowan Crowther
 */
public enum ElementEnum {
    // The three flags are isBase, isHigh, hasResistRune. The order of the constants is locked to
    // C's list-elements.h: ordinal() - 1 is C's index, and some callers rely on that.
    ELEM_NONE(false, false, false),
    ELEM_ACID(true, false, true),
    ELEM_ELEC(true, false, true),
    ELEM_FIRE(true, false, true),
    ELEM_COLD(true, false, true),
    ELEM_POIS(false, true, true),
    ELEM_LIGHT(false, true, true),
    ELEM_DARK(false, true, true),
    ELEM_SOUND(false, true, true),
    ELEM_SHARD(false, true, true),
    ELEM_NEXUS(false, true, true),
    ELEM_NETHER(false, true, true),
    ELEM_CHAOS(false, true, true),
    ELEM_DISEN(false, true, true),
    ELEM_WATER(false, false, false),
    ELEM_ICE(false, false, false),
    ELEM_GRAVITY(false, false, false),
    ELEM_INERTIA(false, false, false),
    ELEM_FORCE(false, false, false),
    ELEM_TIME(false, false, false),
    ELEM_PLASMA(false, false, false),
    ELEM_METEOR(false, false, false),
    ELEM_MISSILE(false, false, false),
    ELEM_MANA(false, false, false),
    ELEM_HOLY_ORB(false, false, false),
    ELEM_ARROW(false, false, false),
    ELEM_MAX(false, false, false);

    /**
     * Whether this is a "base" element — the four physical damage types (acid, electricity, fire,
     * cold) that objects can ignore/be affected by as a group. Ports the ordinal range C fixes with
     * {@code ELEM_BASE_MIN}/{@code ELEM_BASE_MAX} ({@code src/object.h}) into a per-constant flag;
     * used e.g. when a dungeon spellbook is set to ignore every base element.
     *
     * <p>Exposed via {@link #isBase()}.
     *
     * <p>Field isBase coded before 260817, commented in full on 261107.
     */
    private final boolean isBase;

    /**
     * Whether this is a "high" element — one of the resistable elements beyond the four base
     * physical types, running from poison to disenchantment. Ports the stretch C delimits with
     * {@code ELEM_HIGH_MIN} and {@code ELEM_HIGH_MAX} ({@code src/object.h}), which it expresses
     * as an ordinal range because the constants are ordered to make that work.
     *
     * <p>Recorded per constant rather than derived from {@link #ordinal()} for the same reason as
     * {@link #hasResistRune}: it keeps the port from depending on declaration order. Note that
     * "high" and "resistable" are not the same question — {@link #hasResistRune} is true for the
     * base elements as well — which is why both are carried.
     *
     * <p>Exposed via {@link #isHigh()}.
     *
     * <p>Field isHigh coded before 260817, commented in full on 260915.
     */
    private final boolean isHigh;

    /**
     * Whether objects can resist this element, and so whether it has a resistance rune. True for
     * the base elements and the "high" elements up to and including disenchantment; false for the
     * remainder, which are damage types used by spells and monster attacks but which nothing grants
     * resistance to.
     *
     * <p>Ports C's {@code ELEM_HIGH_MAX} bound, which relies on the {@code ELEM_*} constants being
     * ordered so that everything resistable comes first. Making it a per-constant flag rather than
     * an ordinal comparison keeps this port independent of that ordering.
     *
     * <p>Exposed via {@link #isHasResistRune()}.
     *
     * <p>Field hasResistRune coded before 260817, commented in full on 261107.
     */
    private final boolean hasResistRune;

    /**
     * Builds one element constant from its three classification flags. The flags are supplied per
     * constant rather than computed from {@link #ordinal()}, so that they hold whatever the
     * declaration order, in place of the ordinal ranges C delimits in {@code src/object.h}. The
     * values are never changed after construction.
     *
     * <p>Constructor ElementEnum coded before 260817, commented in full on 261107.
     *
     * @param isBase       whether this element is one of the four base (physical) damage types
     * @param isHigh        whether this element is one of the resistable elements above the base four
     * @param hasResistRune whether objects can resist this element
     */
    ElementEnum(boolean isBase, boolean isHigh, boolean hasResistRune) {
        this.isBase = isBase;
        this.isHigh = isHigh;
        this.hasResistRune = hasResistRune;
    }

    /**
     * Finds a real element by name, leniently: the same search as {@link #lookup(String)}, but both
     * sentinels, {@link #ELEM_NONE} and {@link #ELEM_MAX}, are answered as "not found". C builds its
     * element names from {@code list-elements.h} alone, which holds the real elements and neither
     * sentinel, so {@code "NONE"} and {@code "MAX"} name no element there.
     *
     * <p>Whatever {@link #lookup(String)} accepts beyond C's exact names (the accepted "Enum
     * lookups" deviation in {@code docs/Accepted_Deviations.md}) is accepted here too. A
     * {@code null} argument or an unknown name gives {@code null}.
     *
     * <p>{@code PlayerTimedAssembler} uses it for the element of a {@code resist:} line, which C reads
     * with {@code proj_name_to_idx} ({@code project.c}), ignoring case. {@link
     * #isFlagNoSentinel(String)} is built on it. For a name that C compares exactly, use
     * {@link #lookupStrictNoSentinel(String)}.
     *
     * <p>Method lookupNoSentinel coded before 261216, commented in full on 261216, callers corrected
     * on 261224.
     *
     * @param key the element name as written in the data file
     * @return the matching real element, or {@code null} for a sentinel or an unknown name
     */
    public static ElementEnum lookupNoSentinel(String key) {
        ElementEnum result = lookup(key);
        if (result == ELEM_NONE || result == ELEM_MAX)
            result = null;
        
        return result;
    }

    /**
     * Whether a name is that of a real element, sentinels refused: {@code true} exactly when
     * {@link #lookupNoSentinel(String)} finds a constant. So {@code "FIRE"} gives {@code true},
     * while {@code "NONE"}, {@code "MAX"}, an unknown name and {@code null} give {@code false}.
     * Case is ignored and the {@code ELEM_} prefix is optional, as in that method.
     *
     * <p>{@link #isFlag(String)} is the form that counts the sentinels as well. Nothing in
     * {@code src/main} calls this form now: {@code ParseUtils.isElementNoSentinel} did, and moved to
     * {@link #lookupStrictNoSentinel(String)} on 261224.
     *
     * <p>Method isFlagNoSentinel coded before 261224, commented in full on 261224.
     *
     * @param flag the element name, with or without the {@code ELEM_} prefix; may be {@code null}
     * @return {@code true} if the name is a real element, {@code false} for a sentinel, an unknown
     *         name or {@code null}
     */
    public static boolean isFlagNoSentinel(String flag) {
        return lookupNoSentinel(flag) != null;
    }

    /**
     * Whether a name is that of any constant here, the sentinels {@link #ELEM_NONE} and
     * {@link #ELEM_MAX} included: {@code true} exactly when {@link #lookup(String)} finds a
     * constant. So {@code "FIRE"}, {@code "NONE"} and {@code "MAX"} all give {@code true}, where
     * C's {@code element_names} table has only the first. Case is ignored and the {@code ELEM_}
     * prefix is optional, as in that method.
     *
     * <p>{@link #isFlagNoSentinel(String)} is the form that refuses the sentinels. Nothing in
     * {@code src/main} calls this form yet; it is kept for later in the port.
     *
     * <p>Method isFlag coded before 261224, commented in full on 261224.
     *
     * @param flag the element name, with or without the {@code ELEM_} prefix; may be {@code null}
     * @return {@code true} if the name is a constant, sentinels included, {@code false} for an
     *         unknown name or {@code null}
     */
    public static boolean isFlag(String flag) {
        return lookup(flag) != null;
    }

    /**
     * Whether this is a "base" element — one of the four physical damage types (acid,
     * electricity, fire, cold) that objects can ignore or be affected by as a group, such as a
     * dungeon spellbook set to ignore every base element in one flag check. Ports the ordinal
     * range C fixes with {@code ELEM_BASE_MIN}/{@code ELEM_BASE_MAX} ({@code src/object.h}) into
     * a per-constant flag, so the port does not depend on {@link #ordinal()} to answer the
     * question.
     *
     * <p>Method isBase coded before 260817, commented in full on 260915.
     *
     * @return {@code true} if this is a base (physical) element
     */
    public boolean isBase() {
        return isBase;
    }

    /**
     * Whether this is a "high" element — one of the resistable elements beyond the four base
     * physical types, running from poison to disenchantment. Ports the stretch C delimits with
     * {@code ELEM_HIGH_MIN} and {@code ELEM_HIGH_MAX} ({@code src/object.h}), which it expresses
     * as an ordinal range because the constants are ordered to make that work.
     *
     * <p>"High" and "resistable" are not the same question — {@link #isHasResistRune()} is true
     * for the base elements as well — which is why both are exposed.
     *
     * <p>Method isHigh coded on 260915, commented in full on 260915.
     *
     * @return {@code true} if this is one of the resistable elements above the base four
     */
    public boolean isHigh() {
        return isHigh;
    }

    /**
     * Whether objects can resist this element, and so whether it has a corresponding resistance
     * rune. True for the four base elements and the "high" elements up to and including
     * disenchantment ({@link #ELEM_ACID} through {@link #ELEM_DISEN}); false for the remainder,
     * which are damage types used only by spells and monster attacks and which nothing in the
     * game grants resistance to.
     *
     * <p>Ports C's {@code ELEM_HIGH_MAX} bound ({@code src/object.h}), which relies on the
     * {@code ELEM_*} constants being ordered so that everything resistable comes first
     * (the {@code for (i = 0; i < ELEM_HIGH_MAX; i++)} loops in {@code obj-knowledge.c}).
     * Recording it as a per-constant flag rather than an ordinal comparison keeps this port
     * independent of that ordering.
     *
     * <p>Method isHasResistRune coded before 260817, commented in full on 260915.
     *
     * @return {@code true} if objects can resist this element, and so if it has a resistance rune
     */
    public boolean isHasResistRune() {
        return hasResistRune;
    }

    /**
     * Finds the projection this element is dealt as — {@link #ELEM_FIRE} gives
     * {@link ProjectionEnum#PROJ_FIRE}, and so on. Every element has one: C's projection parser
     * refuses to load {@code projection.txt} unless its leading entries match the element list
     * position for position, so the elements are simply the first stretch of the projection list.
     *
     * <p>C exploits that alignment directly, subscripting its projection array with an element's
     * value. Here the correspondence is resolved by name instead, which keeps the port clear of
     * both enums' {@link #ordinal()}s — each carries a {@code NONE} placeholder that C lacks, so
     * neither set of ordinals matches the original's numbering anyway.
     *
     * <p>Lives here rather than on {@link ProjectionEnum} because the question it answers is
     * "how is this element delivered?", which is a property of the element, not of the
     * projection it resolves to.
     *
     * <p>The placeholders resolve too: {@link #ELEM_NONE} gives {@link ProjectionEnum#PROJ_NONE}
     * and {@link #ELEM_MAX} gives {@link ProjectionEnum#PROJ_MAX}, since both enums carry them.
     *
     * <p>Method getProjectionEnum coded before 261107, commented in full on 261107.
     *
     * @return the matching projection, or {@code null} if no constant of that name exists, which
     * means the two enums have drifted apart
     */
    public ProjectionEnum getProjectionEnum() {
        try {
            return ProjectionEnum.valueOf("PROJ_" + name().substring(5));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Finds the element named by {@code flag}, with or without the {@code ELEM_} prefix. The
     * steps are:
     * <ol>
     *   <li>{@code flag} is upper-cased;</li>
     *   <li>if it does not start with {@code ELEM_}, that prefix is put on the front;</li>
     *   <li>the constant whose name is exactly the result is searched for and returned;</li>
     *   <li>if there is no such constant, {@code null} is returned.</li>
     * </ol>
     * So {@code "FIRE"} and {@code "ELEM_FIRE"} both give {@link #ELEM_FIRE}, and
     * {@code "HOLY_ORB"} and {@code "ELEM_HOLY_ORB"} both give {@link #ELEM_HOLY_ORB}.
     *
     * <p>Stands in for {@code proj_name_to_idx()} ({@code project.c}), which ignores case
     * ({@code my_stricmp}) and whose list begins with the elements. {@code BlowEffect2Assembler} is
     * the direct caller, for the blow effect {@code resist:} line ({@code parse_eff_resist()} in
     * {@code mon-init.c}). A projection that is no element, such as {@code "KILL_WALL"}, finds
     * nothing here; {@link ProjectionEnum#lookup(String)} is the search for those. Where
     * C compares an element name exactly, with {@code streq}, use {@link #lookupStrict(String)} or
     * {@link #lookupStrictNoSentinel(String)}.
     *
     * <p>C's names have no prefix, so it finds {@code "fire"} but not {@code "ELEM_FIRE"}. Taking the
     * whole constant name as well is a deliberate widening. The text is upper-cased before the
     * prefix test, so {@code "elem_fire"} counts as prefixed and gives {@link #ELEM_FIRE} too. This
     * is the accepted deviation of 2026-12-09 that every enum {@code lookup(String)} ignores case and
     * takes the prefix as optional ({@code docs/Accepted_Deviations.md}); Rowan may revisit it.
     *
     * <p>The search can return the placeholders {@link #ELEM_NONE} and {@link #ELEM_MAX}, because the
     * constants exist here; {@code lookup("NONE")} and {@code lookup("ELEM_NONE")} both give
     * {@link #ELEM_NONE}. Neither is an element in C. Dealing with them is left to the caller:
     * {@code BlowEffect2Assembler} treats both as no element, and {@link #lookupNoSentinel(String)}
     * gives {@code null} for them.
     *
     * <p>The prefix and the placeholders are the only widenings for the ASCII data files.
     * Nothing is trimmed and no suffix or partial name is accepted, so the empty string and a name
     * with leading or trailing space find nothing, as in C. A doubled prefix
     * ({@code "ELEM_ELEM_FIRE"}) finds nothing, since it already starts with {@code ELEM_} and is
     * searched for as given. A {@code null} argument also gives {@code null}; C never reaches the
     * search with a null name. Each name is unique, so the order of the constants does not affect
     * the answer.
     *
     * <p>Method lookup coded before 261105, commented in full on 261215, rewritten for the optional
     * prefix on 261115 and corrected for the case folding on 261215, and for its callers on 261224
     * once the exact comparisons moved to the strict lookups.
     *
     * @param flag the element name, with or without the {@code ELEM_} prefix
     * @return the matching constant, or {@code null} if there is none
     */
    public static ElementEnum lookup(String flag) {
        if (flag == null) return null;
        
        // As C's proj_name_to_idx ignores case. For names C compares exactly, use lookupStrict.
        flag = flag.toUpperCase(Locale.ROOT);
        String search;
        if (!flag.startsWith("ELEM_"))
            search = "ELEM_" + flag;
        else
            search = flag;
        
        return Arrays.stream(ElementEnum.values()).filter(e -> e.name().equals(search))
                .findFirst().orElse(null);
    }

    /**
     * Finds the element with a given bare name, compared exactly as C's {@code streq} compares it.
     * {@code "FIRE"} gives {@link #ELEM_FIRE}, while {@code "fire"} and {@code "ELEM_FIRE"} find
     * nothing and give {@code null}. {@link #lookup(String)} is the form that ignores case and takes
     * the {@code ELEM_} prefix as optional.
     *
     * <p>One difference from C's {@code element_names} table is left: {@code "NONE"} and
     * {@code "MAX"} find {@link #ELEM_NONE} and {@link #ELEM_MAX}, which C does not have.
     * {@link #lookupStrictNoSentinel(String)} refuses those too, and is the one to use on a name from
     * a data file. It is the only caller of this one.
     *
     * <p>Method lookupStrict coded on 261224, commented in full on 261224.
     *
     * @param element the bare element name, without the {@code ELEM_} prefix; may be {@code null}
     * @return the matching constant, sentinels included, or {@code null} for a prefixed name, a name
     *         in the wrong case, an unknown name or {@code null}
     */
    public static ElementEnum lookupStrict(String element) {
        if (element == null) return null;

        String search = "ELEM_" + element;

        return Arrays.stream(values()).filter(e -> e.name().equals(search)).findFirst().orElse(null);
    }

    /**
     * Finds the real element with a given bare name, accepting exactly the 25 names of C's
     * {@code list-elements.h} and nothing else. It is {@link #lookupStrict(String)} with
     * {@link #ELEM_NONE} and {@link #ELEM_MAX} answered as "not found", so {@code "FIRE"} gives
     * {@link #ELEM_FIRE}, while {@code "fire"}, {@code "ELEM_FIRE"}, {@code "NONE"} and
     * {@code "MAX"} all give {@code null}.
     *
     * <p>It is the lookup for element names that C compares with {@code streq}. The one other such
     * site is {@code ArtifactAssembler}, which refuses {@code NONE} and {@code MAX} itself and then
     * calls {@code valueOf}, also an exact comparison. The caller must pass the bare name: this
     * method puts the {@code ELEM_} on itself. It is used for:
     * <ul>
     *   <li>the element of a {@code RES_} entry of {@code values:}, by {@code CurseAssembler},
     *       {@code EgoItemAssembler}, {@code ItemObjectAssembler}, {@code PlayerRaceAssembler} and
     *       {@code ShapeAssembler};</li>
     *   <li>the element of an {@code IGNORE_} or {@code HATES_} flag, by {@code ObjectBaseAssembler}
     *       and the element-flag methods of {@code ParseUtils};</li>
     *   <li>the {@code code:} of an element property, by {@code ObjectProperty2Assembler};</li>
     *   <li>the element of a {@code fail:} line, by {@code PlayerTimedAssembler}.</li>
     * </ul>
     *
     * <p>Method lookupStrictNoSentinel coded on 261224, commented in full on 261224.
     *
     * @param element the bare element name, without the {@code ELEM_} prefix; may be {@code null}
     * @return the matching real element, or {@code null} for a sentinel, a prefixed name, a name in
     *         the wrong case, an unknown name or {@code null}
     */
    public static ElementEnum lookupStrictNoSentinel(String element) {
        ElementEnum result = lookupStrict(element);

        if (result == ELEM_NONE || result == ELEM_MAX)
            return null;

        return result;
    }
}
