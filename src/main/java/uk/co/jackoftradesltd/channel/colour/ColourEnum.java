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

package uk.co.jackoftradesltd.channel.colour;

import org.apache.commons.lang3.stream.Streams;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The game's named colours - the Java form of C's {@code COLOUR_*} defines
 * ({@code [C] src/z-color.h}) together with the name and translation columns of its
 * {@code color_table[]} ({@code [C] src/z-color.c}).
 * <p>
 * Each constant carries the three things a {@code color_type} row holds: the one-character
 * index code used in data files ({@code index_char}), the display name ({@code name}), and a
 * nine-entry translation row saying what the colour becomes under each
 * {@link ColourTranslation} ({@code color_translate}). Declaration order is C's colour
 * numbering, so {@link #ordinal()} is the C colour index.
 * <p>
 * The translation rows differ from C in one respect. C stores each entry as a colour number;
 * here each entry is the target colour's index code, resolved at use through
 * {@link #lookup(char)}. A mistyped code that names no colour therefore shows up as
 * {@code null} from {@link #forTranslation(ColourTranslation)}; one that names another colour is
 * simply a wrong colour, which {@code ColourEnumTest} guards against by checking every row against
 * C's table.
 * <p>
 * The RGB values live elsewhere: in the frontend's {@code Colour} class, the Java form of C's
 * {@code angband_color_table[][]}.
 * <p>
 * There are 29 constants, C's {@code BASIC_COLORS}. The first 28 are the {@code color_table[]} rows
 * C fills, {@code 'd'} (Dark) to {@code 'Z'} (Deep Light Blue). The last is {@link #COLOUR_SHADE},
 * which has RGB values in C but no name or index character, so no data file can name it.
 *
 * <p>Class ColourEnum coded before 261020, commented in full on 261020, updated on 261120
 * for the removal of {@code COLOUR_SHADE}, on 261224 for where C uses that colour and what a
 * mistyped translation code does, and on 261231 for the return of {@code COLOUR_SHADE}.
 *
 * @author Rowan Crowther
 */
public enum ColourEnum {
    /**
     * Dark, colour 0: C's {@code COLOUR_DARK}.
     *
     * <p>Constant COLOUR_DARK coded before 261224, commented in full on 261224.
     */
    COLOUR_DARK('d', "Dark",
            new char[]{'d', 'd', 'd', 'd', 'D', 'd', 'D', 'D', 'd'}),
    /**
     * White, colour 1: C's {@code COLOUR_WHITE}.
     *
     * <p>Constant COLOUR_WHITE coded before 261224, commented in full on 261224.
     */
    COLOUR_WHITE('w', "White",
            new char[]{'w', 'w', 'w', 'w', 'y', 'W', 'B', 'y', 'w'}),
    /**
     * Slate, colour 2: C's {@code COLOUR_SLATE}.
     *
     * <p>Constant COLOUR_SLATE coded before 261224, commented in full on 261224.
     */
    COLOUR_SLATE('s', "Slate",
            new char[]{'s', 'w', 's', 's', 'W', 'D', 'W', 'W', 's'}),
    /**
     * Orange, colour 3: C's {@code COLOUR_ORANGE}.
     *
     * <p>Constant COLOUR_ORANGE coded before 261224, commented in full on 261224.
     */
    COLOUR_ORANGE('o', "Orange",
            new char[]{'o', 'w', 'o', 'W', 'y', 's', 'y', 'y', 'o'}),
    /**
     * Red, colour 4: C's {@code COLOUR_RED}.
     *
     * <p>Constant COLOUR_RED coded before 261224, commented in full on 261224.
     */
    COLOUR_RED('r', "Red",
            new char[]{'r', 'w', 'r', 's', 'R', 's', 'R', 'R', 'r'}),
    /**
     * Green, colour 5: C's {@code COLOUR_GREEN}.
     *
     * <p>Constant COLOUR_GREEN coded before 261224, commented in full on 261224.
     */
    COLOUR_GREEN('g', "Green",
            new char[]{'g', 'w', 'g', 's', 'G', 's', 'G', 'G', 'g'}),
    /**
     * Blue, colour 6: C's {@code COLOUR_BLUE}.
     *
     * <p>Constant COLOUR_BLUE coded before 261224, commented in full on 261224.
     */
    COLOUR_BLUE('b', "Blue",
            new char[]{'b', 'w', 'b', 's', 'B', 's', 'B', 'B', 'b'}),
    /**
     * Umber, colour 7: C's {@code COLOUR_UMBER}.
     *
     * <p>Constant COLOUR_UMBER coded before 261224, commented in full on 261224.
     */
    COLOUR_UMBER('u', "Umber",
            new char[]{'u', 'w', 'u', 'D', 'U', 'D', 'U', 'U', 'u'}),
    /**
     * Light Dark, colour 8: C's {@code COLOUR_L_DARK}.
     *
     * <p>Constant COLOUR_LIGHT_DARK coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_DARK('D', "Light Dark",
            new char[]{'D', 'w', 'D', 'D', 's', 'D', 's', 's', 'D'}),
    /**
     * Light Slate, colour 9: C's {@code COLOUR_L_WHITE}. The constant here follows the display
     * name in {@code color_table[]}, not the C define, so C code that says {@code COLOUR_L_WHITE}
     * ports to this one.
     *
     * <p>Constant COLOUR_LIGHT_SLATE coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_SLATE('W', "Light Slate",
            new char[]{'W', 'w', 'W', 'W', 'w', 's', 'w', 'w', 's'}),
    /**
     * Light Purple, colour 10: C's {@code COLOUR_L_PURPLE}.
     *
     * <p>Constant COLOUR_LIGHT_PURPLE coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_PURPLE('P', "Light Purple",
            new char[]{'P', 'w', 'P', 's', 'y', 's', 'y', 'y', 'P'}),
    /**
     * Yellow, colour 11: C's {@code COLOUR_YELLOW}.
     *
     * <p>Constant COLOUR_YELLOW coded before 261224, commented in full on 261224.
     */
    COLOUR_YELLOW('y', "Yellow",
            new char[]{'y', 'w', 'y', 'W', 'Y', 'W', 'w', 'w', 'y'}),
    /**
     * Light Red, colour 12: C's {@code COLOUR_L_RED}.
     *
     * <p>Constant COLOUR_LIGHT_RED coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_RED('R', "Light Red",
            new char[]{'R', 'w', 'R', 'W', 'y', 'r', 'y', 'y', 'R'}),
    /**
     * Light Green, colour 13: C's {@code COLOUR_L_GREEN}.
     *
     * <p>Constant COLOUR_LIGHT_GREEN coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_GREEN('G', "Light Green",
            new char[]{'G', 'w', 'G', 'W', 'y', 'g', 'y', 'y', 'G'}),
    /**
     * Light Blue, colour 14: C's {@code COLOUR_L_BLUE}.
     *
     * <p>Constant COLOUR_LIGHT_BLUE coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_BLUE('B', "Light Blue",
            new char[]{'B', 'w', 'B', 'W', 'y', 'b', 'y', 'y', 'B'}),
    /**
     * Light Umber, colour 15: C's {@code COLOUR_L_UMBER}.
     *
     * <p>Constant COLOUR_LIGHT_UMBER coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_UMBER('U', "Light Umber",
            new char[]{'U', 'w', 'U', 'W', 'y', 'u', 'y', 'y', 'U'}),
    /**
     * Purple, colour 16: C's {@code COLOUR_PURPLE}.
     *
     * <p>Constant COLOUR_PURPLE coded before 261224, commented in full on 261224.
     */
    COLOUR_PURPLE('p', "Purple",
            new char[]{'p', 'w', 'P', 's', 'P', 's', 'P', 'P', 'P'}),
    /**
     * Violet, colour 17: C's {@code COLOUR_VIOLET}.
     *
     * <p>Constant COLOUR_VIOLET coded before 261224, commented in full on 261224.
     */
    COLOUR_VIOLET('v', "Violet",
            new char[]{'v', 'w', 'P', 's', 'P', 's', 'P', 'P', 'P'}),
    /**
     * Teal, colour 18: C's {@code COLOUR_TEAL}.
     *
     * <p>Constant COLOUR_TEAL coded before 261224, commented in full on 261224.
     */
    COLOUR_TEAL('t', "Teal",
            new char[]{'t', 'w', 'b', 's', 'T', 's', 'T', 'T', 'B'}),
    /**
     * Mud, colour 19: C's {@code COLOUR_MUD}.
     *
     * <p>Constant COLOUR_MUD coded before 261224, commented in full on 261224.
     */
    COLOUR_MUD('m', "Mud",
            new char[]{'m', 'w', 'g', 's', 'M', 's', 'M', 'M', 'u'}),
    /**
     * Light Yellow, colour 20: C's {@code COLOUR_L_YELLOW}.
     *
     * <p>Constant COLOUR_LIGHT_YELLOW coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_YELLOW('Y', "Light Yellow",
            new char[]{'Y', 'w', 'y', 'w', 'w', 'y', 'w', 'w', 'Y'}),
    /**
     * Magenta-Pink, colour 21: C's {@code COLOUR_MAGENTA}. The constant here follows the display
     * name in {@code color_table[]}, not the C define, so C code that says {@code COLOUR_MAGENTA}
     * ports to this one.
     *
     * <p>Constant COLOUR_MAGENTA_PINK coded before 261224, commented in full on 261224.
     */
    COLOUR_MAGENTA_PINK('i', "Magenta-Pink",
            new char[]{'i', 'w', 'R', 's', 'I', 'r', 'I', 'I', 'P'}),
    /**
     * Light Teal, colour 22: C's {@code COLOUR_L_TEAL}.
     *
     * <p>Constant COLOUR_LIGHT_TEAL coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_TEAL('T', "Light Teal",
            new char[]{'T', 'w', 'B', 'W', 'y', 't', 'y', 'y', 'B'}),
    /**
     * Light Violet, colour 23: C's {@code COLOUR_L_VIOLET}.
     *
     * <p>Constant COLOUR_LIGHT_VIOLET coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_VIOLET('V', "Light Violet",
            new char[]{'V', 'w', 'P', 'W', 'y', 'v', 'y', 'y', 'P'}),
    /**
     * Light Pink, colour 24: C's {@code COLOUR_L_PINK}.
     *
     * <p>Constant COLOUR_LIGHT_PINK coded before 261224, commented in full on 261224.
     */
    COLOUR_LIGHT_PINK('I', "Light Pink",
            new char[]{'I', 'w', 'R', 'W', 'y', 'i', 'y', 'y', 'P'}),
    /**
     * Mustard, colour 25: C's {@code COLOUR_MUSTARD}.
     *
     * <p>Constant COLOUR_MUSTARD coded before 261224, commented in full on 261224.
     */
    COLOUR_MUSTARD('M', "Mustard",
            new char[]{'M', 'w', 'y', 's', 'y', 's', 'y', 'y', 'y'}),
    /**
     * Blue Slate, colour 26: C's {@code COLOUR_BLUE_SLATE}.
     *
     * <p>Constant COLOUR_BLUE_SLATE coded before 261224, commented in full on 261224.
     */
    COLOUR_BLUE_SLATE('z', "Blue Slate",
            new char[]{'z', 'w', 'W', 's', 'Z', 's', 'Z', 'Z', 'W'}),
    /**
     * Deep Light Blue, colour 27: C's {@code COLOUR_DEEP_L_BLUE}.
     *
     * <p>Constant COLOUR_DEEP_LIGHT_BLUE coded before 261224, commented in full on 261224.
     */
    COLOUR_DEEP_LIGHT_BLUE('Z', "Deep Light Blue",
            new char[]{'Z', 'w', 'B', 'W', 'B', 'z', 'B', 'B', 'B'}),


    /**
     * Shade, colour 28: C's {@code COLOUR_SHADE}, a very dark grey "for shaded backgrounds". C uses
     * it by name as the background of the {@code BG_DARK} glyph set, in the front ends and in the
     * screenshot code of {@code ui-command.c}. That set draws walls when the {@code hybrid_walls}
     * option is on. The colour can also turn up by number, as {@link #basicColours} describes.
     *
     * <p>C leaves row 28 of {@code color_table[]} unfilled, so its index character is {@code '\0'},
     * its name is empty and all its translations are 0, Dark. The values here say the same, since
     * {@link #lookup(char)} answers Dark for {@code '\0'}. Neither {@code lookup} method ever
     * returns this constant.
     *
     * <p>Constant COLOUR_SHADE coded on 261231, commented in full on 261231.
     */
    COLOUR_SHADE('\0', "",
            new char[]{'\0', '\0', '\0', '\0', '\0', '\0', '\0', '\0', '\0'});

    /**
     * The number of colours, 29: C's {@code BASIC_COLORS} ({@code [C] src/z-color.h}). It counts
     * every constant in this enum, {@link #COLOUR_SHADE} included, so the largest valid
     * {@link #ordinal()} is {@code basicColours - 1}. The RGB table in the frontend's {@code Colour}
     * class has the same 29 rows.
     * <p>
     * C that does sums with {@code BASIC_COLORS} can be ported with this field as it stands. For a
     * shimmering monster, {@code mon-make.c} and {@code ui-display.c} pick a colour with
     * {@code randint1(BASIC_COLORS - 1)}, which is 1 to 28 and so can be {@link #COLOUR_SHADE}.
     *
     * <p>Field basicColours coded before 261020, commented in full on 261020, updated on
     * 261120 for the removal of {@code COLOUR_SHADE}, on 261224 for C's random colours, on
     * 261230 for the removal of {@code Colour.basicColours}, and on 261231, when it went back to 29,
     * for the return of {@code COLOUR_SHADE}.
     */
    public final static int basicColours = 29;
    /**
     * Single-character code identifying this colour in data files and preferences - C's
     * {@code index_char}. Searched, case-sensitively, by {@link #lookup(char)}.
     *
     * <p>Field colourCharacter coded before 261020, commented in full on 261020.
     */
    private final char colourCharacter;
    /**
     * Human-readable name of this colour, such as {@code "Light Green"} - C's {@code name}.
     * Searched, case-insensitively, by {@link #lookup(String)} and returned by
     * {@link #attributeToString(ColourEnum)}.
     *
     * <p>Field colourName coded before 261020, commented in full on 261020.
     */
    private final String colourName;
    /**
     * What this colour becomes under each display mode: nine index codes, positioned by
     * {@link ColourTranslation#getValue()} - C's {@code color_translate}, with codes in place
     * of colour numbers. Column 0 ({@code ATTR_FULL}) is the colour's own code and is never
     * read, since {@link #forTranslation(ColourTranslation)} returns early for it.
     *
     * <p>Field colourTranslate coded before 261020, commented in full on 261020.
     */
    private final char[] colourTranslate;
    /**
     * Builds one colour-table entry. Called only by the constant declarations above, each of
     * which transcribes one {@code color_table[]} row.
     *
     * <p>Constructor ColourEnum(char, String, char[]) coded before 261020, commented in
     * full on 261020.
     *
     * @param c      the single-character colour code
     * @param name   the colour's display name
     * @param table  the 9-entry per-context translation table, one code per
     *               {@link ColourTranslation}
     */
    ColourEnum(char c, String name, char[] table) {
        colourCharacter = c;
        colourName = name;
        colourTranslate = table;
    }

    /**
     * The colour's display name, as data files spell it - the port of
     * {@code attr_to_text()} ({@code [C] src/z-color.c}).
     *
     * <p>C's version takes a colour number and answers {@code "Icky"} for one past
     * {@code BASIC_COLORS}; an enum constant cannot be out of range, so that branch has no
     * Java counterpart. {@link #COLOUR_SHADE} has an empty name in both.
     *
     * <p>Function attributeToString coded before 261020, commented in full on 261020,
     * updated on 261120 for the removal of {@code COLOUR_SHADE} and on 261231 for its return.
     *
     * @param colour the colour to name
     * @return its display name, e.g. {@code "Light Green"}, or an empty string for
     *         {@link #COLOUR_SHADE}
     */
    @NotNull
    @Contract(pure = true)
    @CheckReturnValue
    public static String attributeToString(@NotNull ColourEnum colour) {
        return colour.colourName;
    }

    /**
     * Resolve a data-file colour to its constant, accepting either spelling: a single character is
     * the index code ({@code "y"}), anything longer is the display name ({@code "Light Green"}),
     * matched without regard to case. This pairs C's {@code color_char_to_attr()} and
     * {@code color_text_to_attr()} ({@code [C] src/z-color.c}) behind one entry point, since a
     * data file may use either.
     *
     * <p>An unrecognized name yields {@code null}, so the caller can tell a miss from a match. C
     * gives a caller no such answer: {@code color_text_to_attr()} walks all 32 rows of
     * {@code color_table[]}, compares the name with each row's {@code name} (a {@code char[32]},
     * empty in rows 28 to 31) and, when nothing matches, answers {@code COLOUR_WHITE}
     * ({@code "Default to white"} in the source). It does not crash. Here the caller decides what a
     * miss means. {@code FlavourAssembler}, for one, turns it into white, so its result equals C's;
     * {@code color_char_to_attr()} answers white for a one-character miss in the same way.
     *
     * <p>An empty string is a miss here and yields {@code null}. It is tested for first, because it
     * would otherwise match the empty name of {@link #COLOUR_SHADE}, and {@code ObjectBaseAssembler}
     * relies on the {@code null} for a record with no {@code graphics:} line. In C it does match that
     * name, so {@code color_text_to_attr("")} answers 28, {@code COLOUR_SHADE}. C's data-file and
     * preference handlers never ask: {@code parser_parse()} ({@code [C] src/parser.c}) splits
     * fields with {@code strtok()}, which never returns an empty one. The one caller that can is
     * {@code text_out_e()} ({@code [C] src/z-textblock.c}), given an empty <code>{}</code> tag.
     *
     * <p>A one-character string is handed to {@link #lookup(char)}, so the blank handling
     * described there applies to it as well. That follows the C handlers which choose between the
     * two functions by length. It is not what {@code color_text_to_attr()} does alone: that
     * compares names only, so given {@code "r"} it answers white, where this method answers Red.
     * A port of a C caller that uses only {@code color_text_to_attr()}, such as
     * {@code text_out_e()}, sees that difference.
     *
     * <p>Function lookup(String) coded before 261020, commented in full on 261217, updated on
     * 261217 for what C's {@code color_text_to_attr()} does on a miss, corrected on 261217
     * because C answers white there and does not crash, and updated on 261224 for the empty string
     * and for its new name, which was {@code fromCode} until then. Updated on 261224 for
     * single letters given to {@code color_text_to_attr()}, and on 261231 for the test for an empty
     * string that the return of {@code COLOUR_SHADE} needs.
     *
     * @param code a one-character index code, or a full display name
     * @return the matching colour, or {@code null} if the code names none
     */
    @Nullable
    @CheckReturnValue
    @Contract(pure = true)
    public static ColourEnum lookup(@NotNull String code) {
        if (code.isEmpty())
            return null;

        if (code.length() == 1) {
            return lookup(code.charAt(0));
        }

        return Streams.of(values()).filter(c -> code.equalsIgnoreCase(c.colourName))
                .findFirst().orElse(null);
    }

    /**
     * Resolve a single index character to its colour - C's {@code color_char_to_attr()}
     * ({@code [C] src/z-color.c}).
     *
     * <p>Case matters, and catches people out: {@code 'w'} is White but {@code 'W'} is Light
     * Slate, {@code 'v'} is Violet but {@code 'V'} is Light Violet.
     *
     * <p>Like C, a space or a {@code '\0'} answers {@link #COLOUR_DARK} without searching, so
     * a blank colour field means "no colour" rather than failing. In both, that early return also
     * stops {@code '\0'} matching colour 28, {@link #COLOUR_SHADE}, whose index character it is. C's
     * search covers the first {@code BASIC_COLORS} rows, 0 to 28, which are the constants here.
     *
     * <p>Unlike C, whose version ends with {@code "we assume white"}, a character that matches
     * no colour yields {@code null} so the caller can tell a miss from a match - see
     * {@link #lookup(String)} for the reasoning.
     *
     * <p>C also hands a negative {@code char} (a byte with the high bit set, where {@code char} is
     * signed) straight back. Most of its data-file callers then refuse the line; the object and
     * projection ones store the number unchecked. Java characters are never negative, so a character
     * such as {@code U+00E9} is an ordinary miss and yields {@code null}. The effect on data files
     * is an accepted deviation: see the high-bit colour entry in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Function lookup(char) coded before 261020, commented in full on 261020, updated
     * on 261120 for the removal of {@code COLOUR_SHADE}, on 261224 for the rows C searches, the
     * name of {@code 'V'}, the high-bit characters and its new name, which was {@code fromCode}
     * until then, and on 261231 for the return of {@code COLOUR_SHADE}.
     *
     * @param colourChar the index character from a data file
     * @return the matching colour, {@link #COLOUR_DARK} for a space or {@code '\0'}, or
     *         {@code null} if no colour uses that character
     */
    @Nullable
    @CheckReturnValue
    @Contract(pure = true)
    public static ColourEnum lookup(char colourChar) {
        if (colourChar == ' ' || colourChar == '\0') {
            return ColourEnum.COLOUR_DARK;
        }

        return Streams.of(values()).filter(c -> colourChar == c.colourCharacter)
                .findFirst().orElse(null);
    }

    /**
     * What this colour becomes under one display mode - one step of C's {@code get_color()}
     * ({@code [C] src/z-color.c}), which reads {@code color_table[a].color_translate[attr]}.
     * <p>
     * {@link ColourTranslation#ATTR_FULL} answers this colour unchanged without consulting the
     * table, as {@code get_color()} does for a zero {@code attr}. Every other mode looks up the
     * target's index code in {@link #colourTranslate} and resolves it with
     * {@link #lookup(char)}, so a row entry of {@code '\0'} comes back as {@link #COLOUR_DARK}. Every
     * entry in the row of {@link #COLOUR_SHADE} is one, which matches the zeros in C's row 28.
     * <p>
     * C's {@code get_color()} also returns a graphical attr (high bit set) untouched; there is
     * no Java counterpart, since the high bit is not part of this enum.
     *
     * <p>Function forTranslation coded before 261020, commented in full on 261020,
     * updated on 261120 for the removal of {@code COLOUR_SHADE} and on 261231 for its return.
     *
     * @param index the display mode to translate for
     * @return the translated colour, or {@code null} if the table row holds a code that names no
     *         colour - a transcription error, which {@code ColourEnumTest} checks cannot happen
     */
    @Nullable
    @CheckReturnValue
    @Contract(pure = true)
    public ColourEnum forTranslation(ColourTranslation index) {
        if (index == ColourTranslation.ATTR_FULL)
            return this;
        
        return ColourEnum.lookup(colourTranslate[index.getValue()]);
    }

    /**
     * Applies a display-mode translation repeatedly - the port of {@code get_color()}
     * ({@code [C] src/z-color.c}), whose {@code n} is {@code numberOfTimes}. The ui-map code
     * uses it to lighten or darken terrain, for example {@code ATTR_DARK} once for a lit grid
     * and twice for a dark one.
     * <p>
     * {@link ColourTranslation#ATTR_FULL} returns {@code startColour} at once, whatever
     * {@code numberOfTimes} is. For any other mode, {@code numberOfTimes} of zero or less
     * returns {@code startColour}, and a {@code null} anywhere in the chain stays {@code null}
     * rather than throwing.
     *
     * <p>Function translateColour coded before 261020, commented in full on 261020.
     *
     * @param startColour   the colour to translate
     * @param translation   the display mode to translate for
     * @param numberOfTimes how many steps to apply
     * @return the colour after the steps, or {@code null} if a step reached an unresolvable code
     */
    @Nullable
    @CheckReturnValue
    @Contract(pure = true)
    public static ColourEnum translateColour(@NotNull ColourEnum startColour, @NotNull ColourTranslation translation,
                                             int numberOfTimes) {
        if (translation == ColourTranslation.ATTR_FULL)
            return startColour;
        
        ColourEnum currentColour = startColour;

        for (int i = 0; i < numberOfTimes; i++) {
            if (currentColour != null) {
                currentColour = currentColour.forTranslation(translation);
            }
        }

        return currentColour;
    }
}
