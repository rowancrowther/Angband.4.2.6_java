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

/**
 * The complete set of projection ("GF") types — every kind of bolt, ball, beam
 * or area effect the game can resolve, from elemental damage (acid, fire, …)
 * through terrain alteration (kill/make wall, door, trap) to monster-targeting
 * effects (teleport away, turn, dispel, sleep, polymorph, …). This is the Java
 * port of the C original's projection type list: the {@code PROJ_*} enum in {@code project.h} and
 * the names in {@code proj_name_list} in {@code project.c}. C builds both from {@code list-elements.h} followed by {@code list-projections.h}, so the
 * elements ({@code ACID} to {@code ARROW}) come first and an element's value is also its projection
 * value ({@code PROJ_ACID == ELEM_ACID}). The constants here follow that same order.
 *
 * <p>Each constant says in a line what the projection is or does. The effects described are those
 * on monsters ({@code project-mon.c}) and on terrain ({@code project-feat.c}); what a projection
 * does to the player or to objects is not covered.
 *
 * <p>There are two placeholders. {@link #PROJ_NONE} is a leading zero entry that C lacks, so the
 * ordinal of every later constant is one more than its C value. {@link #PROJ_MAX} is the count
 * sentinel that C does have: {@code PROJ_MAX} in the enum and the trailing {@code "MAX"} in the name
 * list.
 *
 * <p>Class ProjectionEnum coded before 261116, commented in full on 261116, updated on 261224 when
 * the constants gained their own Javadoc.
 *
 * @author Rowan Crowther
 */
public enum ProjectionEnum {
    /**
     * No projection: the port's own placeholder at ordinal 0, which C does not have.
     *
     * <p>Constant PROJ_NONE coded before 261224, commented in full on 261224.
     */
    PROJ_NONE,

    /**
     * Acid, one of the four base elements. A monster immune to acid takes a ninth of the damage
     * ({@code project-mon.c}, {@code project_monster_handler_ACID()}).
     *
     * <p>Constant PROJ_ACID coded before 261224, commented in full on 261224.
     */
    PROJ_ACID,

    /**
     * Electricity, named "lightning" in {@code projection.txt}; one of the four base elements. A
     * monster immune to it takes a ninth of the damage ({@code project-mon.c},
     * {@code project_monster_handler_ELEC()}).
     *
     * <p>Constant PROJ_ELEC coded before 261224, commented in full on 261224.
     */
    PROJ_ELEC,

    /**
     * Fire, one of the four base elements; it burns away webs and, if very strong, turns floor to lava.
     *
     * <p>Constant PROJ_FIRE coded before 261224, commented in full on 261224.
     */
    PROJ_FIRE,

    /**
     * Cold, one of the four base elements; if strong enough it solidifies lava.
     *
     * <p>Constant PROJ_COLD coded before 261224, commented in full on 261224.
     */
    PROJ_COLD,

    /**
     * Poison, or poison gas. A monster immune to poison takes a ninth of the damage
     * ({@code project-mon.c}, {@code project_monster_handler_POIS()}).
     *
     * <p>Constant PROJ_POIS coded before 261224, commented in full on 261224.
     */
    PROJ_POIS,

    /**
     * Strong light, which damages monsters and lights the grids it reaches.
     *
     * <p>Constant PROJ_LIGHT coded before 261224, commented in full on 261224.
     */
    PROJ_LIGHT,

    /**
     * Strong darkness, which damages monsters and darkens the grids it reaches.
     *
     * <p>Constant PROJ_DARK coded before 261224, commented in full on 261224.
     */
    PROJ_DARK,

    /**
     * Sound, which can also stun a monster.
     *
     * <p>Constant PROJ_SOUND coded before 261224, commented in full on 261224.
     */
    PROJ_SOUND,

    /**
     * Flying shards. A monster that breathes shards takes much reduced damage
     * ({@code project-mon.c}, {@code project_monster_handler_SHARD()}).
     *
     * <p>Constant PROJ_SHARD coded before 261224, commented in full on 261224.
     */
    PROJ_SHARD,

    /**
     * Nexus, which can also teleport a monster a short or medium distance.
     *
     * <p>Constant PROJ_NEXUS coded before 261224, commented in full on 261224.
     */
    PROJ_NEXUS,

    /**
     * Nether, which undead monsters are immune to and evil monsters partly resist.
     *
     * <p>Constant PROJ_NETHER coded before 261224, commented in full on 261224.
     */
    PROJ_NETHER,

    /**
     * Chaos, which can also confuse or polymorph a monster.
     *
     * <p>Constant PROJ_CHAOS coded before 261224, commented in full on 261224.
     */
    PROJ_CHAOS,

    /**
     * Disenchantment, which can also disenchant a monster that has non-innate spells.
     *
     * <p>Constant PROJ_DISEN coded before 261224, commented in full on 261224.
     */
    PROJ_DISEN,

    /**
     * Water. A monster immune to water takes no damage ({@code project-mon.c},
     * {@code project_monster_handler_WATER()}).
     *
     * <p>Constant PROJ_WATER coded before 261224, commented in full on 261224.
     */
    PROJ_WATER,

    /**
     * Ice, which acts on a monster as cold does and can also stun it.
     *
     * <p>Constant PROJ_ICE coded before 261224, commented in full on 261224.
     */
    PROJ_ICE,

    /**
     * Gravity, which can also teleport a monster a short distance.
     *
     * <p>Constant PROJ_GRAVITY coded before 261224, commented in full on 261224.
     */
    PROJ_GRAVITY,

    /**
     * Inertia. A monster that breathes inertia takes much reduced damage
     * ({@code project-mon.c}, {@code project_monster_handler_INERTIA()}).
     *
     * <p>Constant PROJ_INERTIA coded before 261224, commented in full on 261224.
     */
    PROJ_INERTIA,

    /**
     * Force, which can also stun a monster and thrusts it away from the source.
     *
     * <p>Constant PROJ_FORCE coded before 261224, commented in full on 261224.
     */
    PROJ_FORCE,

    /**
     * Time. A monster that breathes time takes much reduced damage ({@code project-mon.c},
     * {@code project_monster_handler_TIME()}).
     *
     * <p>Constant PROJ_TIME coded before 261224, commented in full on 261224.
     */
    PROJ_TIME,

    /**
     * Plasma, which if very strong turns floor to lava.
     *
     * <p>Constant PROJ_PLASMA coded before 261224, commented in full on 261224.
     */
    PROJ_PLASMA,

    /**
     * A meteor; no monster resists it.
     *
     * <p>Constant PROJ_METEOR coded before 261224, commented in full on 261224.
     */
    PROJ_METEOR,

    /**
     * A magic missile; no monster resists it.
     *
     * <p>Constant PROJ_MISSILE coded before 261224, commented in full on 261224.
     */
    PROJ_MISSILE,

    /**
     * Raw mana; no monster resists it.
     *
     * <p>Constant PROJ_MANA coded before 261224, commented in full on 261224.
     */
    PROJ_MANA,

    /**
     * Holy power, which does double damage to evil monsters.
     *
     * <p>Constant PROJ_HOLY_ORB coded before 261224, commented in full on 261224.
     */
    PROJ_HOLY_ORB,

    /**
     * An arrow; no monster resists it. The last of the projections that are also elements.
     *
     * <p>Constant PROJ_ARROW coded before 261224, commented in full on 261224.
     */
    PROJ_ARROW,

    /**
     * Weak light, which lights grids and damages only monsters that are hurt by light.
     *
     * <p>Constant PROJ_LIGHT_WEAK coded before 261224, commented in full on 261224.
     */
    PROJ_LIGHT_WEAK,

    /**
     * Weak darkness, which darkens grids and does nothing to monsters.
     *
     * <p>Constant PROJ_DARK_WEAK coded before 261224, commented in full on 261224.
     */
    PROJ_DARK_WEAK,

    /**
     * Turns walls, rubble and doors to mud, and damages only monsters that are hurt by rock remover.
     *
     * <p>Constant PROJ_KILL_WALL coded before 261224, commented in full on 261224.
     */
    PROJ_KILL_WALL,

    /**
     * Destroys doors.
     *
     * <p>Constant PROJ_KILL_DOOR coded before 261224, commented in full on 261224.
     */
    PROJ_KILL_DOOR,

    /**
     * Disables traps, unlocks doors and reveals secret doors.
     *
     * <p>Constant PROJ_KILL_TRAP coded before 261224, commented in full on 261224.
     */
    PROJ_KILL_TRAP,

    /**
     * Creates closed doors on floor grids that hold no monster or player.
     *
     * <p>Constant PROJ_MAKE_DOOR coded before 261224, commented in full on 261224.
     */
    PROJ_MAKE_DOOR,

    /**
     * Creates traps on some of the empty floor grids it reaches.
     *
     * <p>Constant PROJ_MAKE_TRAP coded before 261224, commented in full on 261224.
     */
    PROJ_MAKE_TRAP,

    /**
     * Teleports undead monsters away.
     *
     * <p>Constant PROJ_AWAY_UNDEAD coded before 261224, commented in full on 261224.
     */
    PROJ_AWAY_UNDEAD,

    /**
     * Teleports monsters with a spirit away.
     *
     * <p>Constant PROJ_AWAY_SPIRIT coded before 261224, commented in full on 261224.
     */
    PROJ_AWAY_SPIRIT,

    /**
     * Teleports evil monsters away.
     *
     * <p>Constant PROJ_AWAY_EVIL coded before 261224, commented in full on 261224.
     */
    PROJ_AWAY_EVIL,

    /**
     * Teleports any monster away.
     *
     * <p>Constant PROJ_AWAY_ALL coded before 261224, commented in full on 261224.
     */
    PROJ_AWAY_ALL,

    /**
     * Frightens undead monsters.
     *
     * <p>Constant PROJ_TURN_UNDEAD coded before 261224, commented in full on 261224.
     */
    PROJ_TURN_UNDEAD,

    /**
     * Frightens evil monsters.
     *
     * <p>Constant PROJ_TURN_EVIL coded before 261224, commented in full on 261224.
     */
    PROJ_TURN_EVIL,

    /**
     * Frightens living monsters: those that are neither undead nor flagged as nonliving.
     *
     * <p>Constant PROJ_TURN_LIVING coded before 261224, commented in full on 261224.
     */
    PROJ_TURN_LIVING,

    /**
     * Frightens any monster.
     *
     * <p>Constant PROJ_TURN_ALL coded before 261224, commented in full on 261224.
     */
    PROJ_TURN_ALL,

    /**
     * Damages undead monsters only.
     *
     * <p>Constant PROJ_DISP_UNDEAD coded before 261224, commented in full on 261224.
     */
    PROJ_DISP_UNDEAD,

    /**
     * Damages evil monsters only.
     *
     * <p>Constant PROJ_DISP_EVIL coded before 261224, commented in full on 261224.
     */
    PROJ_DISP_EVIL,

    /**
     * Damages any monster.
     *
     * <p>Constant PROJ_DISP_ALL coded before 261224, commented in full on 261224.
     */
    PROJ_DISP_ALL,

    /**
     * Tries to put undead monsters to sleep.
     *
     * <p>Constant PROJ_SLEEP_UNDEAD coded before 261224, commented in full on 261224.
     */
    PROJ_SLEEP_UNDEAD,

    /**
     * Tries to put evil monsters to sleep.
     *
     * <p>Constant PROJ_SLEEP_EVIL coded before 261224, commented in full on 261224.
     */
    PROJ_SLEEP_EVIL,

    /**
     * Tries to put any monster to sleep.
     *
     * <p>Constant PROJ_SLEEP_ALL coded before 261224, commented in full on 261224.
     */
    PROJ_SLEEP_ALL,

    /**
     * Heals a monster fully, hastes it and tries to duplicate it.
     *
     * <p>Constant PROJ_MON_CLONE coded before 261224, commented in full on 261224.
     */
    PROJ_MON_CLONE,

    /**
     * Tries to polymorph a monster into another kind.
     *
     * <p>Constant PROJ_MON_POLY coded before 261224, commented in full on 261224.
     */
    PROJ_MON_POLY,

    /**
     * Heals a monster, up to its maximum hit points.
     *
     * <p>Constant PROJ_MON_HEAL coded before 261224, commented in full on 261224.
     */
    PROJ_MON_HEAL,

    /**
     * Hastes a monster.
     *
     * <p>Constant PROJ_MON_SPEED coded before 261224, commented in full on 261224.
     */
    PROJ_MON_SPEED,

    /**
     * Tries to slow a monster.
     *
     * <p>Constant PROJ_MON_SLOW coded before 261224, commented in full on 261224.
     */
    PROJ_MON_SLOW,

    /**
     * Tries to confuse a monster.
     *
     * <p>Constant PROJ_MON_CONF coded before 261224, commented in full on 261224.
     */
    PROJ_MON_CONF,

    /**
     * Tries to hold a monster still.
     *
     * <p>Constant PROJ_MON_HOLD coded before 261224, commented in full on 261224.
     */
    PROJ_MON_HOLD,

    /**
     * Tries to stun a monster.
     *
     * <p>Constant PROJ_MON_STUN coded before 261224, commented in full on 261224.
     */
    PROJ_MON_STUN,

    /**
     * Drains life: damages living monsters only.
     *
     * <p>Constant PROJ_MON_DRAIN coded before 261224, commented in full on 261224.
     */
    PROJ_MON_DRAIN,

    /**
     * Kills a monster that has fewer hit points than the projection's damage, and does nothing to others.
     *
     * <p>Constant PROJ_MON_CRUSH coded before 261224, commented in full on 261224.
     */
    PROJ_MON_CRUSH,

    /**
     * The end marker, not a projection: C's {@code PROJ_MAX}, whose value there is the number of
     * projections. Its ordinal here is one more than that, because of {@link #PROJ_NONE}.
     *
     * <p>Constant PROJ_MAX coded before 261224, commented in full on 261224.
     */
    PROJ_MAX;

    /**
     * Finds the projection corresponding to a damage element — {@link ElementEnum#ELEM_FIRE} to
     * {@link #PROJ_FIRE}, and so on. Every element has one, since C's projection parser refuses to
     * load {@code projection.txt} unless its leading entries match the element list position for
     * position; the elements are simply the first stretch of the projection list.
     *
     * <p>C exploits that alignment directly, subscripting its projection array with an element's
     * value. Here the correspondence is resolved by name instead. Both enums carry a matching
     * {@code NONE} placeholder that C lacks, so their ordinals line up from {@code NONE} to
     * {@code ARROW}. They part at {@code MAX}, because the projection list goes on after the
     * elements. Resolving by name gives the right answer for both.
     *
     * <p>{@link ElementEnum#ELEM_NONE} gives {@link #PROJ_NONE} and {@link ElementEnum#ELEM_MAX}
     * gives {@link #PROJ_MAX}, since the placeholders share their suffixes.
     *
     * <p>Function getFromElementEnum coded before 261116, commented in full on 261116, updated on
     * 261224 to say where the two enums' ordinals stop lining up.
     *
     * @param elementEnum the element to find the projection for
     * @return the matching projection, or {@code null} if no constant of that name exists, which
     * means the two enums have drifted apart
     */
    public static ProjectionEnum getFromElementEnum(ElementEnum elementEnum) {
        return lookup(elementEnum.name().substring("ELEM_".length()));
    }

    /**
     * Finds a projection by name — the Java counterpart of {@code proj_name_to_idx} in
     * {@code project.c}, which scans its name list for the first entry that equals the text,
     * ignoring ASCII case, and gives its index or -1.
     *
     * <p>C's names are bare ({@code "FIRE"}, {@code "HOLY_ORB"}, {@code "MAX"}). This method adds
     * {@code PROJ_} if the text does not already start with it, then compares against each constant
     * name ignoring case, so the bare and the whole constant name ({@code "PROJ_FIRE"}) find the
     * same constant, as with {@link ElementEnum#lookup(String)}. The prefix test itself is
     * case-sensitive, so {@code "proj_fire"} finds nothing. Matching is otherwise exact: no
     * trimming and no partial names.
     *
     * <p>Where this differs from C: the placeholders {@code "NONE"} and {@code "PROJ_NONE"} find
     * {@link #PROJ_NONE}, which C's name list does not hold; and the answer is a constant or
     * {@code null} rather than an index or -1. {@code "MAX"} finds {@link #PROJ_MAX}, as C's
     * trailing {@code "MAX"} entry does. This method does not refuse {@link #PROJ_NONE}: each caller
     * decides whether to keep it or to treat it as a name that was not found.
     *
     * <p>Function lookup coded before 261116, commented in full on 261116, updated on 261224 to
     * correct what callers do with {@link #PROJ_NONE}.
     *
     * @param projectionString the projection name, bare or prefixed, in any ASCII case; may be
     *                         {@code null}
     * @return the matching constant, or {@code null} if the text is {@code null} or names no
     * constant
     */
    public static ProjectionEnum lookup(String projectionString) {
        if (projectionString == null) return null;
        
        String searchString;
        if (projectionString.startsWith("PROJ_")) 
            searchString = projectionString;
        else
            searchString = "PROJ_" + projectionString;
        
        return Arrays.stream(ProjectionEnum.values()).filter(e -> e.name().equalsIgnoreCase(searchString))
                .findFirst().orElse(null);
    }
}
