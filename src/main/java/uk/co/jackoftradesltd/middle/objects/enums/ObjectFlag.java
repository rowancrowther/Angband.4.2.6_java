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

import org.apache.commons.lang3.stream.Streams;
import org.jetbrains.annotations.Contract;
import uk.co.jackoftradesltd.middle.player.enums.SustainStat;

import java.util.Arrays;

/**
 * The boolean property flags an object can carry (sustains, protections,
 * telepathy, free action, light, digging, throwing, curses, …), each with the
 * short label C uses in its object flag display. Mirrors the C original's
 * {@code OF_*} object flags, which {@code obj-properties.h} builds as an anonymous enum from
 * {@code list-object-flags.h}; each constant is described individually, and the rules that
 * apply to all of them are set out here.
 *
 * <p>This enum holds only the identity and display label of each flag. Everything else about a
 * flag lives in {@code lib/gamedata/object_property.txt}, where a {@code type:flag} entry's
 * {@code code:} (for example {@code SUST_STR}) is the constant's name without the {@code OF_}
 * prefix. That entry supplies the flag's group ({@code subtype:}, see {@link ObjectFlagType}),
 * how the player learns it ({@code id-type:}, see {@link ObjectFlagID}), its power rating, its
 * identification message and its object-information text; the per-constant notes below quote
 * the group, identification and text, and leave the power ratings to the data file. The flag
 * set operations C wraps in {@code of_has()}, {@code of_on()} and the other {@code of_*()}
 * macros are not part of this enum.
 *
 * <p>Order matters. C's header warns that changing flag order breaks savefiles, and the
 * constants here are in exactly the order of that header: {@code OF_NONE} first, standing in
 * for the zero C's {@code OF_NONE} holds, then the thirty-eight real {@code OF()} entries, then
 * the {@code OF(MAX, "")} entry that closes the list. {@code OF_NONE} and {@code OF_MAX} are
 * sentinels, not real flags, so a loop over every flag runs from {@code ordinal() == 1} up to
 * but excluding {@code OF_MAX}, as C's loops do from {@code 1} to {@code OF_MAX}.
 *
 * <p>Finding a flag by name is {@link #lookup(String)}, which stands in for C's
 * {@code lookup_flag()} and {@code code_index_in_array()} ({@code datafile.c}, {@code init.c})
 * run over the name tables built from the same header, with a {@code "NONE"} entry at index 0
 * and the header's {@code "MAX"} entry last. C's tables hold the bare names
 * ({@code "SUST_STR"}), and {@code lookup_flag()} starts at index 1, so {@code "NONE"} never
 * matches there, while {@code code_index_in_array()} starts at 0 and does find it. The port
 * accepts two deviations, both decided 261115: the name may be given with or without the
 * {@code OF_} prefix, and {@code "NONE"} finds {@link #OF_NONE} (a caller that wants
 * {@code lookup_flag()}'s refusal must test for it).
 *
 * <p>The first five real flags, {@code OF_SUST_STR} to {@code OF_SUST_CON}, must stay in the
 * same order as the stats in {@code list-stats.h}, because C's {@code sustain_flag()}
 * ({@code obj-properties.c}) finds a stat's sustain by adding one to the stat's index.
 * {@link uk.co.jackoftradesltd.middle.player.enums.SustainStat} records that pairing and
 * {@link #getSustainStatFlag} reads it.
 *
 * <p>Class ObjectFlag coded before 261005, commented in full on 261115.
 *
 * @author Rowan Crowther
 */
public enum ObjectFlag {
    /**
     * Sentinel for "no flag", standing in for the zero C's {@code OF_NONE} holds at the head of
     * its enum. It is not a real flag, and C's flag loops start after it. Its label is the empty
     * string.
     *
     * <p>C's name table carries a {@code "NONE"} entry for it at index 0.
     * {@code lookup_flag()} starts at index 1 and so skips it, but {@code code_index_in_array()}
     * starts at 0 and finds it. {@link #lookup(String)} follows the second and answers this
     * constant for {@code "OF_NONE"} and {@code "NONE"} (an accepted deviation, 261115), so a
     * caller that must refuse a flag list naming {@code NONE}, as {@code lookup_flag()} does, has
     * to test for it.
     *
     * <p>Constant OF_NONE coded before 261005, commented in full on 261115.
     */
    OF_NONE(""),
    /**
     * Sustains strength, so drain effects aimed at the stat fail. The first real flag, index 1.
     * Grouped as {@link ObjectFlagType#OFT_SUST}, identified {@link ObjectFlagID#OFID_NORMAL}
     * (on effect); the data file's message is "Your {name} glows.". Its position is tied to
     * {@code STAT_STR} by {@code sustain_flag()}.
     */
    OF_SUST_STR(" sStr"),
    /**
     * Sustains intelligence. Same group, identification and message as {@link #OF_SUST_STR}; index
     * 2, matching {@code STAT_INT}.
     */
    OF_SUST_INT(" sInt"),
    /**
     * Sustains wisdom. Same group, identification and message as {@link #OF_SUST_STR}; index 3,
     * matching {@code STAT_WIS}.
     */
    OF_SUST_WIS(" sWis"),
    /**
     * Sustains dexterity. Same group, identification and message as {@link #OF_SUST_STR}; index
     * 4, matching {@code STAT_DEX}.
     */
    OF_SUST_DEX(" sDex"),
    /**
     * Sustains constitution. Same group, identification and message as {@link #OF_SUST_STR}; the
     * last sustain, index 5, matching {@code STAT_CON}.
     */
    OF_SUST_CON(" sCon"),
    /**
     * Protection from fear. Grouped as {@link ObjectFlagType#OFT_PROT}, identified on effect;
     * the data file's message is "Your {name} strengthens your courage.".
     */
    OF_PROT_FEAR("pFear"),
    /**
     * Protection from blindness. Grouped as {@link ObjectFlagType#OFT_PROT}, identified on
     * effect; the message is "Your {name} soothes your eyes.".
     */
    OF_PROT_BLIND("pBlnd"),
    /**
     * Protection from confusion. Grouped as {@link ObjectFlagType#OFT_PROT}, identified on
     * effect; the message is "Your {name} clears your thoughts.".
     */
    OF_PROT_CONF("pConf"),
    /**
     * Protection from stunning. Grouped as {@link ObjectFlagType#OFT_PROT}, identified on
     * effect; the message is "Your {name} steadies you.".
     */
    OF_PROT_STUN("pStun"),
    /**
     * Slows the wearer's metabolism ("Slows your metabolism" in object information). A
     * {@link ObjectFlagType#OFT_MISC} ability, identified by the {@link ObjectFlagID#OFID_TIMED}
     * delay rather than at once.
     */
    OF_SLOW_DIGEST("S.Dig"),
    /**
     * Feather falling. A {@link ObjectFlagType#OFT_MISC} ability identified on effect; the
     * message is "Your {name} slows your fall.".
     */
    OF_FEATHER("Feath"),
    /**
     * Regeneration ("Speeds regeneration" in object information). A
     * {@link ObjectFlagType#OFT_MISC} ability identified by the timed delay. Not to be confused
     * with {@link #OF_IMPAIR_HP}, which is the bad flag that slows recovery.
     */
    OF_REGEN("Regen"),
    /**
     * Telepathy ("Grants telepathy"). A {@link ObjectFlagType#OFT_MISC} ability, identified
     * immediately on wielding ({@link ObjectFlagID#OFID_WIELD}). Its label {@code "  ESP"} is
     * padded with two spaces to five columns.
     */
    OF_TELEPATHY("  ESP"),
    /**
     * See invisible ("Grants the ability to see invisible things"). A
     * {@link ObjectFlagType#OFT_MISC} ability identified on wielding.
     */
    OF_SEE_INVIS("S.Inv"),
    /**
     * Free action ("Prevents paralysis"). A {@link ObjectFlagType#OFT_MISC} ability identified on
     * effect; the message is "Your {name} keeps you moving.".
     */
    OF_FREE_ACT("FrAct"),
    /**
     * Hold life ("Sustains your life force"), protecting against experience drain. A
     * {@link ObjectFlagType#OFT_MISC} ability identified on effect; the message is "Your {name}
     * warms your spirit.".
     */
    OF_HOLD_LIFE("HLife"),
    /**
     * Impact: the weapon sometimes creates an earthquake on impact. A
     * {@link ObjectFlagType#OFT_MELEE} flag, so it is meaningful only on melee weapons,
     * identified on effect; the message is "Your {name} causes an earthquake!".
     */
    OF_IMPACT("Impct"),
    /**
     * Blessed ("Blessed by the gods (combat bonuses for holy casters)"). A
     * {@link ObjectFlagType#OFT_MELEE} flag identified on wielding. Its label {@code " Bless"} is
     * six characters, one more than the five C's header says are used; it is copied as C has it.
     */
    OF_BLESSED(" Bless"),
    /**
     * The light source burns out. A
     * {@link ObjectFlagType#OFT_LIGHT} flag, so it applies only to light sources; the data file
     * gives it no player-visible description. Identified on wielding.
     */
    OF_BURNS_OUT("BuOut"),
    /**
     * The light source takes fuel and so can be refuelled. A {@link ObjectFlagType#OFT_LIGHT}
     * flag with no player-visible description, identified on wielding.
     */
    OF_TAKES_FUEL("TFuel"),
    /**
     * The light source needs no fuel. A {@link ObjectFlagType#OFT_LIGHT} flag with no
     * player-visible description, identified on wielding.
     */
    OF_NO_FUEL("NFuel"),
    /**
     * Impaired hitpoint recovery ("Impairs hitpoint recovery"). A {@link ObjectFlagType#OFT_BAD}
     * flag identified by the timed delay; the message is "You feel your {name} is slowing your
     * recovery.".
     */
    OF_IMPAIR_HP("ImpHP"),
    /**
     * Impaired mana recovery ("Impairs mana recovery"). A {@link ObjectFlagType#OFT_BAD} flag
     * identified by the timed delay; the message is "You feel your {name} is slowing your mana
     * recovery.".
     */
    OF_IMPAIR_MANA("ImpSP"),
    /**
     * Constant fear ("Makes you afraid of melee, and worse at shooting and casting spells"). A
     * {@link ObjectFlagType#OFT_BAD} flag identified on wielding. Its label {@code " Fear"} is
     * not the same as {@link #OF_PROT_FEAR}'s {@code "pFear"}.
     */
    OF_AFRAID(" Fear"),
    /**
     * Teleportation ban ("Prevents teleportation"). A {@link ObjectFlagType#OFT_BAD} flag
     * identified on effect; the message is "Your {name} prevents you teleporting.".
     */
    OF_NO_TELEPORT("NoTel"),
    /**
     * Aggravation ("Aggravates creatures nearby"). A {@link ObjectFlagType#OFT_BAD} flag
     * identified by the timed delay; the message is "You notice your {name} aggravating things
     * around you.".
     */
    OF_AGGRAVATE("Aggrv"),
    /**
     * Experience drain ("Drains experience"). A {@link ObjectFlagType#OFT_BAD} flag identified
     * by the timed delay; the message is "You sense your {name} is draining your life.". The
     * opposite number of {@link #OF_HOLD_LIFE}.
     */
    OF_DRAIN_EXP("DrExp"),
    /**
     * Stuck on: the object "Can't be removed" once worn. A {@link ObjectFlagType#OFT_BAD} flag
     * identified on wielding.
     */
    OF_STICKY("Stick"),
    /**
     * Fragile: the object "Can be destroyed if you attempt to remove its curses". A
     * {@link ObjectFlagType#OFT_BAD} flag identified on wielding.
     */
    OF_FRAGILE("Fragl"),
    /**
     * Light of intensity 2. A {@link ObjectFlagType#OFT_LIGHT} flag, so it applies only to light
     * sources; identified on wielding. {@link #OF_LIGHT_3} is the brighter step.
     */
    OF_LIGHT_2("Lght2"),
    /**
     * Light of intensity 3. A {@link ObjectFlagType#OFT_LIGHT} flag identified on wielding; the
     * stronger of the two light-intensity flags.
     */
    OF_LIGHT_3("Lght3"),
    /**
     * Digging power 1, the weakest of the three. Grouped as {@link ObjectFlagType#OFT_DIG},
     * identified on wielding.
     */
    OF_DIG_1(" Dig1"),
    /** Digging power 2. Grouped as {@link ObjectFlagType#OFT_DIG}, identified on wielding. */
    OF_DIG_2(" Dig2"),
    /**
     * Digging power 3, the strongest of the three. Grouped as {@link ObjectFlagType#OFT_DIG},
     * identified on wielding.
     */
    OF_DIG_3(" Dig3"),
    /**
     * The light source explodes. A {@link ObjectFlagType#OFT_LIGHT} flag with no player-visible
     * description, identified on wielding.
     */
    OF_EXPLODE("Expld"),
    /**
     * Trap immunity ("Gives immunity to traps"). A {@link ObjectFlagType#OFT_MISC} ability
     * identified on effect; the message is "Your {name} stops you from setting off the trap.".
     */
    OF_TRAP_IMMUNE("TrpIm"),
    /**
     * The object is suited to throwing. Grouped as {@link ObjectFlagType#OFT_THROW} and
     * identified on wielding; the data file gives it no player-visible description.
     */
    OF_THROWING("Throw"),
    /**
     * Multiplies the object's weight. Grouped as {@link ObjectFlagType#OFT_CURSE_ONLY}: the data
     * file notes it is only relevant as part of a curse, so it cannot be added directly to an
     * object. Identified on wielding. The last real flag, index 38.
     */
    OF_MULTIPLY_WEIGHT("MulWg"),
    /**
     * Count sentinel, the {@code OF_MAX} C's list ends on, one past the last real flag. It is
     * not a real flag; its label is the empty string.
     *
     * <p>C's header lists it as an ordinary {@code OF(MAX, "")} entry, so the name tables hold
     * {@code "MAX"} and {@code lookup_flag()} finds it at index 39. {@link #lookup(String)}
     * does the same and returns this constant for {@code "OF_MAX"} and {@code "MAX"}; nothing in
     * the lookup refuses it, so a caller that must not turn it on has to test for it.
     *
     * <p>Constant OF_MAX coded before 261005, commented in full on 261115.
     */
    OF_MAX("");

    /**
     * The short display label for this flag, the second argument of C's {@code OF()} entry in
     * {@code list-object-flags.h}. C's comment says at most the first five characters are
     * used; the labels are padded with a leading space where they are shorter, so a column of
     * them lines up. {@code OF_BLESSED} is the one exception, a six-character {@code " Bless"}
     * copied from C as it stands, so a caller that wants a five-column display must truncate.
     * {@code OF_NONE} and {@code OF_MAX} carry the empty string.
     *
     * <p>Field flag coded before 261005, commented in full on 261012.
     */
    private String flag;

    /**
     * Bind an object flag to its display label.
     *
     * <p>Constructor ObjectFlag coded before 261005, commented in full on 261012.
     *
     * @param flag the display label
     */
    ObjectFlag(String flag) {
        this.flag = flag;
    }

    /**
     * The sustain flag that protects a given stat, the object-flag half of C's
     * {@code sustain_flag()} ({@code obj-properties.c}). C returns the stat index plus one as
     * a bare {@code int}; here the {@link SustainStat} already holds that number, and this
     * method turns it into the {@code OF_SUST_*} constant at that position.
     *
     * <p>{@code SUS_STAT_STR}, {@code _INT}, {@code _WIS}, {@code _DEX} and {@code _CON} give
     * {@code OF_SUST_STR}, {@code _INT}, {@code _WIS}, {@code _DEX} and {@code _CON}. The two
     * sentinels, {@code SUS_STAT_NONE} and {@code SUS_STAT_MAX}, give {@code null}, which
     * stands for the {@code -1} C returns when the stat is outside 0 to 4. A caller must test
     * for {@code null} where C tests {@code flag < 0}. A {@code null} argument throws
     * {@link NullPointerException}; C's {@code int} parameter has no such case.
     *
     * <p>Method getSustainStatFlag coded before 261005, commented in full on 261115.
     *
     * @param sustainStat the stat whose sustain is wanted
     * @return the matching {@code OF_SUST_*} flag, or {@code null} for a sentinel
     */
    public static ObjectFlag getSustainStatFlag(SustainStat sustainStat) {
        return switch (sustainStat) {
            case SUS_STAT_CON -> OF_SUST_CON;
            case SUS_STAT_INT -> OF_SUST_INT;
            case SUS_STAT_WIS -> OF_SUST_WIS;
            case SUS_STAT_DEX -> OF_SUST_DEX;
            case SUS_STAT_STR -> OF_SUST_STR;
            default -> null;
        };
    }

    /**
     * Find a flag by its name, standing in for both of C's searches of the object flag name table
     * ({@code list_obj_flag_names[]} in {@code init.c}, {@code obj_flags[]} in
     * {@code obj-init.c}): {@code lookup_flag()} ({@code datafile.c}, used through
     * {@code grab_flag()}), which walks from index 1, and {@code code_index_in_array()}
     * ({@code init.c}), which walks from index 0. Both compare with {@code streq()} (exact, case
     * sensitive) against the bare names C holds, such as {@code "SUST_STR"}, and
     * {@code lookup_flag()} returns {@code FLAG_END} (0) when the table runs out.
     *
     * <p>Two accepted deviations (decided 261115):
     * <ul>
     * <li>The name may carry the {@code OF_} prefix or not: {@code "FREE_ACT"} and
     * {@code "OF_FREE_ACT"} find the same constant. C has no prefix, so {@code "OF_FREE_ACT"}
     * finds nothing there. A name with the prefix twice, such as {@code "OF_OF_FREE_ACT"}, finds
     * nothing.</li>
     * <li>{@code "NONE"} and {@code "OF_NONE"} find {@link #OF_NONE}, as
     * {@code code_index_in_array()} does; {@code lookup_flag()} would skip index 0 and fail. A
     * caller that wants {@code lookup_flag()}'s refusal must test for {@link #OF_NONE} itself, as
     * {@code ShapeAssembler} does.</li>
     * </ul>
     *
     * <p>{@code "SUST_STR"} to {@code "MULTIPLY_WEIGHT"} give their constants, and {@code "MAX"}
     * gives {@link #OF_MAX}, as C finds its {@code "MAX"} entry. Anything else, including a name
     * with the wrong case, stray blanks or no such flag, gives {@code null}. A {@code null}
     * argument gives {@code null}; C would crash in {@code streq()}.
     *
     * <p>Method lookup coded on 261107, commented in full on 261115.
     *
     * @param oFlag the flag name, with or without the {@code OF_} prefix, for example
     *              {@code "OF_FREE_ACT"} or {@code "FREE_ACT"}
     * @return the matching constant (which may be {@link #OF_NONE} or {@link #OF_MAX}), or
     *         {@code null} for no match
     */
    public static ObjectFlag lookup(String oFlag) {
        if (oFlag == null) return null;
        
        String search;
        if (!oFlag.startsWith("OF_"))
            search = "OF_" + oFlag;
        else
            search = oFlag;

        return Arrays.stream(ObjectFlag.values()).filter(of -> of.name().equals(search)).findFirst().orElse(null);
    }

    /**
     * Resolves an object flag name as C's {@code lookup_flag} ({@code datafile.c}) does: the same
     * search as {@link #lookup(String)}, but {@link #OF_NONE} is answered as "not found". C's
     * search starts at {@code FLAG_START} (1), past the {@code "NONE"} entry in slot 0 of the
     * {@code obj_flags} table in {@code obj-init.c}, so {@code "NONE"} is an invalid flag there.
     * {@link #OF_MAX} is still found, because C's table ends on a {@code MAX} entry that the
     * search reaches.
     *
     * <p>The {@code OF_} prefix is optional, as in {@link #lookup(String)} (the accepted deviation
     * of 261115), so {@code "NONE"} and {@code "OF_NONE"} both give {@code null} and {@code "MAX"}
     * gives {@link #OF_MAX}. The case is not ignored: this lookup is exact, as C's is, so
     * {@code "free_act"} gives {@code null}. A {@code null} argument or an unknown name gives
     * {@code null}. {@code EgoItemAssembler} uses this form for the {@code flags:} and
     * {@code flags-off:} tokens.
     *
     * <p>Method lookupNoSentinel coded before 261216, commented in full on 261216.
     *
     * @param flag the flag name, with or without the {@code OF_} prefix; may be {@code null}
     * @return the matching constant, which may be {@link #OF_MAX} but never {@link #OF_NONE}, or
     *         {@code null} for no match
     */
    public static ObjectFlag lookupNoSentinel(String flag) {
        ObjectFlag result = lookup(flag);
        
        if (result == ObjectFlag.OF_NONE)
            return null;
        
        return result;
    }
    
    public static ObjectFlag lookupStrict(String flag) {
        String searchFlag = "OF_" + flag;
        return Streams.of(values()).filter(f -> searchFlag.equals(f.name())).findFirst().orElse(null);
    }

    public static ObjectFlag lookupStrictNoSentinel(String flag) {
        ObjectFlag result = lookupStrict(flag);
        
        if (result == ObjectFlag.OF_NONE)
            return null;
        
        return result;
    }



    public static boolean isFlag(String flag) {
        return lookup(flag) != null;
    }
    
    public static boolean isFlagNoSentinel(String flag) {
        return lookupNoSentinel(flag) != null;
    }

    /**
     * The short display label for this flag, as C's {@code OF()} entry in
     * {@code list-object-flags.h} spells it, leading space included.
     *
     * <p>Method getFlag coded before 261005, commented in full on 261012.
     *
     * @return this flag's short display label
     */
    @Contract(pure = true)
    public String getFlag() {
        return flag;
    }
}
