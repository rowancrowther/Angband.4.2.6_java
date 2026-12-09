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

package uk.co.jackoftradesltd.middle.enums;

import java.util.Locale;

/**
 * The base quantities an effect's magnitude can scale from (spell power, player
 * or dungeon level, weapon damage, the player's HP, etc.).
 *
 * <p>In C there is no such enum: each base is a function, {@code effect_value_base_spell_power()}
 * and its six siblings in {@code effects.c}, reached by name through the {@code value_bases}
 * table inside {@code effect_value_base_by_name()}. The seven rows of that table are the seven
 * real constants here, in the same order, and each constant stands for the function of the same
 * name. This enum only names the base; it does not compute it. The value itself is read from
 * the player, the dungeon or the current monster at the point an {@code Expression} is
 * evaluated.
 *
 * <p>{@link #EFB_NONE} and {@link #EFB_MAX} are the port's sentinels and have no C row. The
 * names below follow the C table with the {@code EFB_} prefix added; the data files spell them
 * without it ({@code expr:B:SPELL_POWER:+ 1}).
 *
 * <p>The constant is what an {@code Expression} keeps in place of C's function pointer: both
 * assemblers store the result of {@link #lookup(String)} on the expression, and the roll
 * engine, when it exists, is what turns each constant into a number.
 *
 * <p>Enum coded before 261207, commented in full on 261209.
 *
 * @author Rowan Crowther
 */
public enum EffectBaseType {
    /**
     * Sentinel: no base. Not a C row; C has no function for it. It is what {@code EffectAssembler}
     * stores for a name that finds no row, standing in for C's {@code NULL} function.
     *
     * <p>Constant EFB_NONE coded before 261209, commented in full on 261209.
     */
    EFB_NONE,
    /**
     * C row {@code "SPELL_POWER"}, function {@code effect_value_base_spell_power()}: the reference
     * race's spell power if there is a reference race, else the current monster's race's spell
     * power if a monster is acting, else 0.
     *
     * <p>Constant EFB_SPELL_POWER coded before 261209, commented in full on 261209.
     */
    EFB_SPELL_POWER,
    /**
     * C row {@code "PLAYER_LEVEL"}, function {@code effect_value_base_player_level()}: the
     * player's current level ({@code player->lev}).
     *
     * <p>Constant EFB_PLAYER_LEVEL coded before 261209, commented in full on 261209.
     */
    EFB_PLAYER_LEVEL,
    /**
     * C row {@code "DUNGEON_LEVEL"}, function {@code effect_value_base_dungeon_level()}: the
     * depth of the current level ({@code cave->depth}), in dungeon levels, not feet.
     *
     * <p>Constant EFB_DUNGEON_LEVEL coded before 261209, commented in full on 261209.
     */
    EFB_DUNGEON_LEVEL,
    /**
     * C row {@code "MAX_SIGHT"}, function {@code effect_value_base_max_sight()}: the
     * {@code max_sight} game constant ({@code z_info->max_sight}, from {@code constants.txt}).
     * Not the same name as {@link #EFB_MAX}, which is the count of bases.
     *
     * <p>Constant EFB_MAX_SIGHT coded before 261209, commented in full on 261209.
     */
    EFB_MAX_SIGHT,
    /**
     * C row {@code "WEAPON_DAMAGE"}, function {@code effect_value_base_weapon_damage()}: a fresh
     * roll of the wielded weapon's dice ({@code damroll(dd, ds)}) plus its to-dam, or 0 with
     * nothing in the {@code "weapon"} slot. Unlike the other bases it is random, so two
     * evaluations of the same expression can differ.
     *
     * <p>Constant EFB_WEAPON_DAMAGE coded before 261209, commented in full on 261209.
     */
    EFB_WEAPON_DAMAGE,
    /**
     * C row {@code "PLAYER_HP"}, function {@code effect_value_base_player_hp()}: the player's
     * current hit points ({@code player->chp}), not the maximum.
     *
     * <p>Constant EFB_PLAYER_HP coded before 261209, commented in full on 261209.
     */
    EFB_PLAYER_HP,
    /**
     * C row {@code "MONSTER_PERCENT_HP_GONE"}, function
     * {@code effect_value_base_monster_percent_hp_gone()}: for the targeted monster,
     * {@code ((maxhp - hp) * 100) / maxhp} in integer division (so the percentage truncates
     * towards zero), or 0 when there is no target.
     *
     * <p>Constant EFB_MONSTER_PERCENT_HP_GONE coded before 261209, commented in full on 261209.
     */
    EFB_MONSTER_PERCENT_HP_GONE,
    /**
     * Sentinel: the number of bases. Not a C row. {@code EffectAssembler} folds a found
     * {@code EFB_MAX} back to {@link #EFB_NONE} rather than keep it on an expression.
     *
     * <p>Constant EFB_MAX coded before 261209, commented in full on 261209.
     */
    EFB_MAX;

    /**
     * Finds the base with the given name: the Java form of {@code effect_value_base_by_name()}
     * in {@code effects.c}, which walks its {@code value_bases} table comparing each row's name
     * with {@code my_stricmp} and returns that row's function, or {@code NULL} if none matches.
     * Here the "function" is the {@link EffectBaseType} constant, and {@code null} stands in for
     * {@code NULL}. The Java caller is {@code Effect2Assembler.parseExpr}; C calls it
     * from the {@code expr:} handlers in {@code init.c}, {@code obj-init.c}, {@code mon-init.c},
     * {@code player-timed.c} and {@code obj-chest.c}.
     *
     * <p><b>What matches.</b> The name is upper-cased (ASCII, {@link Locale#ROOT}) and, if it
     * does not already begin with {@code EFB_}, has that prefix added before it is compared with
     * each constant's {@link #name()}. So {@code "SPELL_POWER"}, {@code "spell_power"},
     * {@code "Max_Sight"} and {@code "EFB_PLAYER_HP"} all find a constant. Anything else,
     * including the empty string, {@code "EFB_"}, {@code "PLAYER_HP "} (trailing blank) and
     * {@code "XYZZY"}, gives {@code null}.
     *
     * <p><b>Accepted divergences from C</b> (decided 261206 for sentinels, 261207 for the prefix,
     * 261209 for case and prefix leniency across every enum lookup):
     * <ul>
     *   <li><b>Optional {@code EFB_} prefix.</b> C's rows are named without it, so
     *       {@code "EFB_SPELL_POWER"} gives {@code NULL} there. Here it finds
     *       {@link #EFB_SPELL_POWER}, as the element, object-flag, projection and timed-effect
     *       lookups do.</li>
     *   <li><b>Sentinels are found.</b> {@code "NONE"}, {@code "MAX"}, {@code "EFB_NONE"} and
     *       {@code "EFB_MAX"} return {@link #EFB_NONE} and {@link #EFB_MAX}; C has no row of
     *       either name and returns {@code NULL}. A caller that must refuse a sentinel has to
     *       test for it itself.</li>
     *   <li><b>Null name.</b> C would crash in {@code my_stricmp(NULL, ...)}; here it returns
     *       {@code null}.</li>
     *   <li><b>Non-ASCII case folding.</b> {@code toUpperCase} folds a few non-ASCII letters that
     *       C's {@code my_stricmp} does not; the data files are ASCII.</li>
     * </ul>
     *
     * <p>A {@code null} result is not an error here. C stores the {@code NULL} function and goes
     * on, so the expression's base evaluates as 0; what to do with a {@code null} is up to the
     * caller.
     *
     * <p>Function lookup coded before 261207, commented in full on 261209.
     *
     * @param exprName the name to find, with or without the {@code EFB_} prefix, in any case; may
     *                 be {@code null}
     * @return the matching constant, or {@code null} if no constant has that name
     */
    public static EffectBaseType lookup(String exprName) {
        if (exprName == null) return null;

        // Locale.ROOT, not the default locale: in a Turkish locale toUpperCase turns 'i' into a
        // dotted capital I, so "max_sight" and "player_hp" would stop matching their constants.
        exprName = exprName.toUpperCase(Locale.ROOT);
        if (!exprName.startsWith("EFB_"))
            exprName = "EFB_" + exprName;

        for (EffectBaseType type : values()) {
            if (type.name().equals(exprName))
                return type;
        }
        return null;
    }
}
