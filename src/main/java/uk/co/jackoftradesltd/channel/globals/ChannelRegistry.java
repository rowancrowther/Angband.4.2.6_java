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

package uk.co.jackoftradesltd.channel.globals;

import uk.co.jackoftradesltd.middle.enums.Stats;

/**
 * Game constants for both the core and the front end: the number of player stats, the skill each point
 * of to-hit is worth, the energy a creature gains at each speed, and the highest character level.
 *
 * <p>C keeps these where any file can include them: {@code STAT_MAX}, {@code BTH_PLUS_ADJ} and
 * {@code PY_MAX_LEVEL} in {@code player.h}, and {@code extract_energy} in {@code game-world.c}. They
 * sit in the channel package here so that neither half has to reach into the other for them.
 *
 * <p>{@link #STAT_MAX}, {@link #BTH_PLUS_ADJ} and the energy table are fixed when the class loads.
 * The level cap is not: it is handed over by {@code GameConstants.init(Core)}, and is {@code 0} until
 * then.
 *
 * <p>Class ChannelRegistry coded before 261224, commented in full on 261224, updated on 261227 to
 * include {@link #BTH_PLUS_ADJ}.
 *
 * @author Rowan Crowther
 */
public class ChannelRegistry {
    /**
     * The number of player stats, 5: strength, intelligence, wisdom, dexterity and constitution. The
     * port of C's {@code STAT_MAX} ({@code player.h}), the count that closes the enum C builds from
     * {@code list-stats.h}.
     *
     * <p>Taken from {@link Stats#STAT_MAX}, which carries the same count, so the figure is written
     * down in one place.
     *
     * <p>Field STAT_MAX coded before 261224, commented in full on 261224, updated on 261224 to read
     * {@link Stats} instead of the cached player view.
     */
    public static final int STAT_MAX = Stats.STAT_MAX.getValue();

    /**
     * How many points of to-hit skill each point of to-hit bonus is worth, 3. The port of C's
     * {@code BTH_PLUS_ADJ} ({@code player.h}).
     *
     * <p>C multiplies a bonus by it to get a chance to hit ({@code player-attack.c}), and divides the
     * melee and shooting skills by it to show them on the character sheet ({@code get_panel_combat},
     * {@code ui-player.c}).
     *
     * <p>Field BTH_PLUS_ADJ coded on 261227, commented in full on 261227.
     */
    public static final int BTH_PLUS_ADJ = 3;

    /**
     * The energy gained per game turn at normal speed, 110, before the world's move-energy scaling.
     * C has no name for it: it reads {@code extract_energy[110]} ({@code game-world.c}) wherever it
     * needs the figure, as {@code prt_speed_aux} ({@code ui-display.c}) does for the divisor of the
     * speed multiplier.
     *
     * <p>It repeats the entry {@link #extractEnergy(int)} returns for 110, so the two must be
     * changed together.
     *
     * <p>Field NORMAL_ENERGY coded on 261227, commented in full on 261227.
     */
    public static final int NORMAL_ENERGY = 10;

    /**
     * The energy gained per game turn at each speed, indexed by the speed itself: 200 entries for
     * speeds 0 to 199, where 110 is normal. The port of C's {@code extract_energy[200]}
     * ({@code game-world.c}).
     *
     * <p>The scale is deliberately uneven. Normal speed gains 10, ten points faster gains 20, and
     * the gains then flatten out to 49 at the top; at the slow end every speed below 70 gains 1.
     *
     * <p>C declares the table {@code const}. A {@code final} Java array can still have its entries
     * overwritten, so the array is private and is read one entry at a time through
     * {@link #extractEnergy(int)}. Do not add a getter that returns the array.
     *
     * <p>Field energyPerSpeed coded before 261224, commented in full on 261224, made private and
     * renamed from {@code extractEnergy} on 261224.
     */
    private static final int[] energyPerSpeed = new int[]
            {
                    /* Slow */     1,  1,  1,  1,  1,  1,  1,  1,  1,  1,
                    /* Slow */     1,  1,  1,  1,  1,  1,  1,  1,  1,  1,
                    /* Slow */     1,  1,  1,  1,  1,  1,  1,  1,  1,  1,
                    /* Slow */     1,  1,  1,  1,  1,  1,  1,  1,  1,  1,
                    /* Slow */     1,  1,  1,  1,  1,  1,  1,  1,  1,  1,
                    /* Slow */     1,  1,  1,  1,  1,  1,  1,  1,  1,  1,
                    /* S-50 */     1,  1,  1,  1,  1,  1,  1,  1,  1,  1,
                    /* S-40 */     2,  2,  2,  2,  2,  2,  2,  2,  2,  2,
                    /* S-30 */     2,  2,  2,  2,  2,  2,  2,  3,  3,  3,
                    /* S-20 */     3,  3,  3,  3,  3,  4,  4,  4,  4,  4,
                    /* S-10 */     5,  5,  5,  5,  6,  6,  7,  7,  8,  9,
                    /* Norm */    10, 11, 12, 13, 14, 15, 16, 17, 18, 19,
                    /* F+10 */    20, 21, 22, 23, 24, 25, 26, 27, 28, 29,
                    /* F+20 */    30, 31, 32, 33, 34, 35, 36, 36, 37, 37,
                    /* F+30 */    38, 38, 39, 39, 40, 40, 40, 41, 41, 41,
                    /* F+40 */    42, 42, 42, 43, 43, 43, 44, 44, 44, 44,
                    /* F+50 */    45, 45, 45, 45, 45, 46, 46, 46, 46, 46,
                    /* F+60 */    47, 47, 47, 47, 47, 48, 48, 48, 48, 48,
                    /* F+70 */    49, 49, 49, 49, 49, 49, 49, 49, 49, 49,
                    /* Fast */    49, 49, 49, 49, 49, 49, 49, 49, 49, 49
            };

    /**
     * Returns the energy a creature moving at {@code speed} gains in one game turn, before the
     * world's move-energy scaling. The port of a read of C's {@code extract_energy[speed]}
     * ({@code game-world.c}).
     *
     * <p>A speed outside 0 to 199 throws {@link ArrayIndexOutOfBoundsException}, where C would read
     * outside the array.
     *
     * <p>Method extractEnergy coded on 261224, commented in full on 261224.
     *
     * @param speed the creature's speed, 0 to 199, where 110 is normal
     * @return the energy gained per game turn at that speed, 1 to 49
     */
    public static int extractEnergy(int speed) {
        return energyPerSpeed[speed];
    }

    /**
     * The highest character level. The port of C's {@code PY_MAX_LEVEL} ({@code player.h}), which is
     * 50.
     *
     * <p>C's is a compile-time constant; despite the name, this one is not. It is {@code 0} until
     * {@code GameConstants.init(Core)} sets it, as its first step, from
     * {@code PlayerRegistry.PY_MAX_LEVEL}. Read before then, it makes every level above 0 look past
     * the cap.
     *
     * <p>Field PY_MAX_LEVEL coded before 261224, commented in full on 261224.
     */
    private static int PY_MAX_LEVEL;

    /**
     * Returns the highest character level, C's {@code PY_MAX_LEVEL} ({@code player.h}).
     *
     * <p>Method getPYMaxLevel coded before 261224, commented in full on 261224.
     *
     * @return the level cap, or {@code 0} if {@code GameConstants.init(Core)} has not yet run
     */
    public static int getPYMaxLevel() {
        return PY_MAX_LEVEL;
    }

    /**
     * Sets the highest character level. C has no counterpart, since its {@code PY_MAX_LEVEL} is a
     * {@code #define}; here {@code GameConstants.init(Core)} hands the core's figure over for the
     * front end to read.
     *
     * <p>The value is stored as given, with no range check.
     *
     * <p>Method setPYMaxLevel coded before 261224, commented in full on 261224.
     *
     * @param val the level cap, 50 in C
     */
    public static void setPYMaxLevel(int val) {
        PY_MAX_LEVEL = val;
    }
}
