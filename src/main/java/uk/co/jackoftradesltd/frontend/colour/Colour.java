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

package uk.co.jackoftradesltd.frontend.colour;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;

import java.awt.*;
import java.util.EnumMap;

/**
 * Runtime RGB colour table for the display. Holds both the colours as
 * originally defined ({@link #originalColours}) and the colours in effect now
 * ({@link #currentColours}), keyed by {@link ColourEnum}. This is the Java port
 * of the C original's {@code angband_color_table} ({@code [C] src/z-color.c}).
 * The names, index characters and translations in C's other table,
 * {@code color_table}, are in {@link ColourEnum}.
 *
 * <p>In C the interactive palette editor in {@code ui-options.c} and the
 * {@code color:} preference-file directive in {@code ui-prefs.c} both write
 * into {@code angband_color_table} at runtime. Neither is ported yet, so
 * {@link #init()} is the only thing that writes to the colours here.
 *
 * <p>The C original keeps no separate copy of the compiled-in defaults once
 * {@code angband_color_table} has been overwritten - {@link #originalColours}
 * is this port's addition, kept so that a later restore-defaults feature has
 * something to read. Nothing reads it yet.
 *
 * <p>Class Colour coded on 260902, commented in full on 260916, comment
 * updated on 261230.
 *
 * @author Rowan Crowther
 */
public class Colour {
    /**
     * Total number of palette slots - the Java form of C's {@code MAX_COLORS}
     * ({@code [C] src/z-color.h}), which sizes {@code angband_color_table} and
     * {@code color_table} to 32. C compiles in values for 29 rows of the first
     * and 28 of the second; its palette editor and {@code color:} preference
     * directive can set the RGB values of any of the 32.
     *
     * <p>Field maxColours coded on 260902, commented in full on 260916, comment
     * updated on 261230.
     */
    public final static int maxColours = 32;

    /**
     * The 29 default RGB triples, in {@link ColourEnum} declaration order -
     * the Java form of the C original's {@code angband_color_table[MAX_COLORS][4]}
     * ({@code [C] src/z-color.c}), read there as {@code {k, r, g, b}} per row.
     * The {@code k} column is left out: it is 0 in every compiled-in row, and
     * only some of C's front ends use it, {@code main-win.c} for one, as the
     * palette index in 16-colour mode. Only the 29 rows C gives values are
     * here; C's array is sized to {@link #maxColours} but leaves the remaining
     * rows zeroed.
     * <p>
     * The last row, {@code (40, 40, 40)}, is {@link ColourEnum#COLOUR_SHADE},
     * the background C puts behind walls when {@code hybrid_walls} is on.
     *
     * <p>Field colourTable coded on 260902, commented in full on 260916,
     * updated on 261120 for the removal of {@code COLOUR_SHADE}, comment updated
     * on 261230, and on 261231 for the return of {@code COLOUR_SHADE}.
     */
    private static final Color colourTable[] = {
            new Color(0, 0, 0),         // 0  COLOUR_DARK
            new Color(255, 255, 255),   // 1  COLOUR_WHITE
            new Color(128, 128, 128),   // 2  COLOUR_SLATE
            new Color(255, 128, 0),     // 3  COLOUR_ORANGE
            new Color(192, 0, 0),       // 4  COLOUR_RED
            new Color(0, 128, 64),      // 5  COLOUR_GREEN
            new Color(0, 64, 255),      // 6  COLOUR_BLUE
            new Color(128, 64, 0),      // 7  COLOUR_UMBER
            new Color(96, 96, 96),      // 8  COLOUR_LIGHT_DARK
            new Color(192, 192, 192),   // 9  COLOUR_LIGHT_SLATE
            new Color(255, 0, 255),     // 10 COLOUR_LIGHT_PURPLE
            new Color(255, 255, 0),     // 11 COLOUR_YELLOW
            new Color(255, 64, 64),     // 12 COLOUR_LIGHT_RED
            new Color(0, 255, 0),       // 13 COLOUR_LIGHT_GREEN
            new Color(0, 255, 255),     // 14 COLOUR_LIGHT_BLUE
            new Color(192, 128, 64),    // 15 COLOUR_LIGHT_UMBER
            new Color(144, 0, 144),     // 16 COLOUR_PURPLE
            new Color(144, 32, 255),    // 17 COLOUR_VIOLET
            new Color(0, 160, 160),     // 18 COLOUR_TEAL
            new Color(108, 108, 48),    // 19 COLOUR_MUD
            new Color(255, 255, 144),   // 20 COLOUR_LIGHT_YELLOW
            new Color(255, 0, 160),     // 21 COLOUR_MAGENTA_PINK
            new Color(32, 255, 220),    // 22 COLOUR_LIGHT_TEAL
            new Color(184, 168, 255),   // 23 COLOUR_LIGHT_VIOLET
            new Color(255, 128, 128),   // 24 COLOUR_LIGHT_PINK
            new Color(180, 180, 0),     // 25 COLOUR_MUSTARD
            new Color(160, 192, 208),   // 26 COLOUR_BLUE_SLATE
            new Color(0, 176, 255),     // 27 COLOUR_DEEP_LIGHT_BLUE
            new Color(40, 40, 40)};     // 28 COLOUR_SHADE
    /**
     * The colours as originally defined, indexed by {@link ColourEnum} and
     * kept so that customized colours can be reset once that is ported; nothing
     * reads it yet. Written only by {@link #init()}, from {@link #colourTable}.
     * The C original has no equivalent, since it overwrites
     * {@code angband_color_table} in place and keeps no separate copy of the
     * compiled-in defaults.
     *
     * <p>Field originalColours coded on 260902, commented in full on 260916,
     * comment updated on 261230.
     */
    private static final EnumMap<ColourEnum, Color> originalColours = new EnumMap<>(ColourEnum.class);
    /**
     * The colours currently in effect, indexed by {@link ColourEnum} - the
     * Java form of the C original's {@code angband_color_table}
     * ({@code [C] src/z-color.c}), which C's palette editor and
     * preference-file loader write into directly. Here only {@link #init()}
     * writes to it so far. {@link #getColour(ColourEnum)} always reads from
     * here, never from {@link #originalColours}.
     * <p>
     * C can set any of its 32 rows. Rows 29 to 31 have no {@link ColourEnum}
     * constant, so this map has no place for them.
     *
     * <p>Field currentColours coded on 260902, commented in full on 260916,
     * comment updated on 261230, and on 261231 for the return of
     * {@code COLOUR_SHADE}.
     */
    private static final EnumMap<ColourEnum, Color> currentColours = new EnumMap<>(ColourEnum.class);

    /**
     * Private constructor preventing instantiation of this static colour
     * holder; every member is static, mirroring the C original's file-scope
     * arrays.
     *
     * <p>Function Colour() coded on 260902, commented in full on 260916.
     */
    private Colour() {
    }

    /**
     * Populates both {@link #originalColours} and {@link #currentColours}
     * from {@link #colourTable}, keyed by {@link ColourEnum} in
     * {@code values()} declaration order - which matches the row order of the
     * C original's {@code angband_color_table} ({@code [C] src/z-color.c})
     * index for index. Must be called once before
     * {@link #getColour(ColourEnum)} is used; C has no equivalent step, since
     * its array is populated by its initializer at compile time rather than
     * at runtime. A second call puts every colour back to its default.
     *
     * <p>Function init() coded on 260902, commented in full on 260916, comment
     * updated on 261230.
     */
    public static void init() {
        int index = 0;

        for (ColourEnum colour : ColourEnum.values()) {
            originalColours.put(colour, colourTable[index]);
            currentColours.put(colour, colourTable[index]);
            index++;
        }
    }

    /**
     * Looks up the colour currently in effect for {@code colour} - the Java
     * form of indexing the C original's {@code angband_color_table}
     * ({@code [C] src/z-color.c}) by attribute number. Always reads
     * {@link #currentColours}, never {@link #originalColours}, so a customized
     * palette will show at once when the port can set one.
     *
     * <p>Function getColour(ColourEnum) coded on 260902, commented in full on
     * 260916, comment updated on 261230.
     *
     * @param colour the colour to look up
     * @return the {@link Color} currently mapped to {@code colour}, or
     * {@code null} if {@code colour} is {@code null} or {@link #init()} has not
     * been called yet
     */
    public static Color getColour(ColourEnum colour) {
        return currentColours.get(colour);
    }
}