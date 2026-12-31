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

package uk.co.jackoftradesltd.channel.strings;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;

/**
 * Immutable pairing of a display glyph and the colour it is drawn in, with the colour behind it -
 * one screen cell's worth of data.
 * <p>
 * The C original has no struct for this pairing: it threads {@code attr} and {@code char}
 * as sibling fields or parser arguments instead, for example the {@code int attr int char}
 * pairs that the {@code object}, {@code monster}, {@code monster-base}, {@code feat},
 * {@code trap} and {@code flavor} lines register in {@code [C] src/ui-prefs.c} (the {@code GF}
 * line registers the same pair as {@code uint}s). This class gives that pairing a name and value
 * semantics on the Java side of the boundary. So no C function corresponds to any method here:
 * what is ported is the storage, the {@code d_attr} and {@code d_char} members that
 * {@code object.h}, {@code monster.h}, {@code cave.h} and {@code trap.h} declare.
 *
 * <p>C holds the glyph in a single {@code wchar_t} ({@code d_char} in {@code object.h}), and this
 * class holds it in a single {@code int}, so {@code 'a'} and {@code 97} are the same glyph however
 * they were written. It is not a {@code char}, because that is one UTF-16 unit and cannot hold a
 * code point above {@code 0xFFFF}. A number outside {@code 0..0x10FFFF} is refused with an
 * {@link IllegalArgumentException} after a fatal log, where C would store any {@code wchar_t}
 * without a check.
 *
 * <p>The glyph reads back two ways: {@link #getCharacter()} gives the number, for comparing and for
 * building another cell, and {@link #toString()} gives the text, for drawing. Putting the number
 * where text is wanted compiles, since {@code StringBuilder.append} and {@code String.valueOf} both
 * take an {@code int}, and shows {@code 72} in place of {@code H}.
 *
 * <p>The colour arrives already resolved. A caller holding a data file's spelling of one asks
 * {@link ColourEnum#lookup(String)} first, and decides there what an unrecognized colour means.
 *
 * <p>The background is a second colour here. C has no separate member for it: it adds
 * {@code MULT_BG} times a set number ({@code [C] src/z-color.h}) to the colour number of a cell on
 * the screen, and the front end takes the two apart. No data file gives a background, so a cell built
 * without one has the ordinary {@link ColourEnum#COLOUR_DARK}.
 *
 * <p>Class AngbandDisplayCharacter coded before 260915, commented in full on 261228, updated on
 * 261228 when the glyph became one {@code int} and the colour-resolving constructors went, and on
 * 261231 for the background colour.
 *
 * @author Rowan Crowther
 */
public final class AngbandDisplayCharacter {
    /**
     * Class logger. Used only by the constructor, to log the fatal message before it refuses a
     * code point outside {@code 0..0x10FFFF}.
     *
     * <p>Field logger coded before 261020, commented in full on 261228.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * The code point of the glyph drawn for this cell, C's {@code wchar_t} {@code d_char}. Any
     * value from {@code 0} to {@code 0x10FFFF}, stored exactly as given: this class does no
     * interpretation, so {@code '\0'} and {@code ' '} are glyphs like any other.
     *
     * <p>Field character coded before 260915, commented in full on 261228, retyped from
     * {@code char} to {@code int} on 261228, when it took over from a second field that held the
     * glyphs above {@code 0xFFFF}.
     */
    private final int character;

    /**
     * The colour this glyph is drawn in, C's {@code d_attr}. The constructor asks for a
     * non-{@code null} colour but does not check, so this is {@code null} only if a caller passed
     * the {@code null} that {@link ColourEnum#lookup(String)} answers for an unrecognized colour.
     *
     * <p>Field attributeColour coded before 260915, commented in full on 261228.
     */
    private final ColourEnum attributeColour;

    /**
     * The colour the cell is filled with behind the glyph. {@link ColourEnum#COLOUR_DARK} is the
     * ordinary background, C's {@code BG_BLACK}. C's {@code BG_SAME} is the glyph's own colour here,
     * and its {@code BG_DARK} is {@link ColourEnum#COLOUR_SHADE}. The constructor asks for a
     * non-{@code null} colour but does not check.
     *
     * <p>Field backgroundColour coded on 261231, commented in full on 261231.
     */
    private final ColourEnum backgroundColour;

    /**
     * The shared empty cell: a space drawn in {@link ColourEnum#COLOUR_DARK}. Safe to hand out
     * by reference because instances are immutable.
     *
     * <p>It is not the cell a trap or terrain record with no {@code graphics:} line gets. That one
     * is a NUL glyph in dark, the zeroed {@code d_char} and {@code d_attr} of C, which
     * {@code TrapAssembler} and {@code TerrainFeatureAssembler} build for themselves.
     *
     * <p>Field blank coded before 261020, commented in full on 261228.
     */
    public static final AngbandDisplayCharacter blank = new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_DARK);

    /**
     * Builds a display cell from a code point and an already-resolved colour, on the ordinary
     * {@link ColourEnum#COLOUR_DARK} background. A {@code char} can be passed as it is, since Java
     * widens it to the same number. The number is checked as
     * {@link #AngbandDisplayCharacter(int, ColourEnum, ColourEnum)} describes.
     *
     * <p>Constructor AngbandDisplayCharacter(int, ColourEnum) coded before 261025, commented in full
     * on 261231, updated on 261231 when it began handing over to the other constructor.
     *
     * @param character the code point of the glyph to display
     * @param colour    the colour to draw it in
     * @throws IllegalArgumentException if {@code character} is not in {@code 0..0x10FFFF}
     */
    public AngbandDisplayCharacter(int character, @NotNull ColourEnum colour) {
        this(character, colour, ColourEnum.COLOUR_DARK);
    }

    /**
     * Builds a display cell from a code point, the colour to draw it in and the colour behind it.
     *
     * <p>A value outside {@code 0..0x10FFFF} is logged as fatal and refused, where C would store it
     * in a {@code wchar_t} unchecked. {@code 0} is accepted, because it is C's glyph for a record
     * that gives none. So is a lone surrogate such as {@code 0xD800}, which C's {@code wchar_t}
     * would hold too.
     *
     * <p>Constructor AngbandDisplayCharacter(int, ColourEnum, ColourEnum) coded on 261231, commented
     * in full on 261231.
     *
     * @param character        the code point of the glyph to display
     * @param colour           the colour to draw it in
     * @param backgroundColour the colour to fill the cell with, behind the glyph
     * @throws IllegalArgumentException if {@code character} is not in {@code 0..0x10FFFF}
     */
    public AngbandDisplayCharacter(int character, @NotNull ColourEnum colour, @NotNull ColourEnum backgroundColour) {
        if (!Character.isValidCodePoint(character)) {
            String message = "Invalid character code in AngbandDisplayCharacter: " + character;
            logger.fatal(message);
            throw new IllegalArgumentException(message);
        }
        this.character = character;
        this.attributeColour = colour;
        this.backgroundColour = backgroundColour;
    }

    /**
     * The glyph as its code point, the port of reading C's {@code d_char}. It can be compared with a
     * {@code char} directly ({@code getCharacter() == ' '}). To draw it or add it to text use
     * {@link #toString()}, because an {@code int} appended to text comes out as its digits.
     *
     * <p>Function getCharacter coded before 261025, commented in full on 261228, updated on 261228
     * to return the {@code int}; until then it returned the text that {@link #toString()} now does.
     *
     * @return the code point of the glyph, from {@code 0} to {@code 0x10FFFF}
     */
    public int getCharacter() {
        return character;
    }

    /**
     * The glyph as text, one code point long, without its colour. This is what is drawn: the screen
     * panel, the equippy row and {@code TextBlock} all take their text from here.
     *
     * <p>A glyph above {@code 0xFFFF} comes back whole, as a surrogate pair, so the text can be two
     * {@code char}s long. A NUL glyph comes back as the one-character string {@code "\0"} and not as
     * an empty one.
     *
     * <p>Function toString coded on 261228, commented in full on 261228.
     *
     * @return the glyph as a one-code-point string
     */
    @Override
    public String toString() {
        return Character.toString(character);
    }

    /**
     * The colour the glyph is drawn in, the port of reading C's {@code d_attr}. The colour behind it
     * is {@link #getBackgroundColour()}.
     *
     * <p>Function getAttributeColour coded before 260915, commented in full on 261228, comment
     * updated on 261231 for the background colour.
     *
     * @return the colour given at construction
     */
    @CheckReturnValue
    @Contract(pure = true)
    public ColourEnum getAttributeColour() {
        return attributeColour;
    }

    /**
     * Value equality: two display cells are equal when they are the same runtime class and
     * carry the same glyph, the same colour and the same background. In C the background is part of the
     * colour number, so two cells that differ only in it have different numbers there too.
     *
     * <p>The glyphs are compared as text, through {@link #toString()}. Each is exactly one code
     * point, so that gives the same answer as comparing the numbers: {@code 'a'} and {@code 97} make
     * equal cells, as C's single {@code wchar_t} would. The colours are compared by identity, which
     * is value comparison for an enum.
     *
     * <p>Function equals coded before 260915, commented in full on 261228, updated on 261231 to
     * compare the background.
     *
     * @param o the reference object with which to compare
     * @return {@code true} if {@code o} is an {@code AngbandDisplayCharacter} with the same
     * glyph, colour and background as this one
     */
    @CheckReturnValue
    @Contract(value = "null -> false", pure = true)
    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;

        AngbandDisplayCharacter that = (AngbandDisplayCharacter) o;
        return toString().equals(that.toString())
                && getAttributeColour() == that.getAttributeColour()
                && getBackgroundColour() == that.getBackgroundColour();
    }

    /**
     * The colour the cell is filled with behind the glyph. C has no member to read for this: a front
     * end works it out by dividing the colour number by {@code MULT_BG} ({@code [C] src/z-color.h}).
     *
     * <p>Function getBackgroundColour coded on 261231, commented in full on 261231.
     *
     * @return the background given at construction, {@link ColourEnum#COLOUR_DARK} if none was
     */
    public ColourEnum getBackgroundColour() {
        return backgroundColour;
    }

    /**
     * Hash consistent with {@link #equals(Object)}: the glyph's code point, the colour and the
     * background all contribute, so equal cells always hash alike and can be used safely as set/map
     * keys.
     *
     * <p>The colour is checked for {@code null} first, and a cell without one hashes on its glyph
     * alone. The constructor asks for a non-{@code null} colour, so this covers only a caller that
     * ignored it, and such a cell still agrees with {@link #equals(Object)}. The background has no
     * such check, so a {@code null} one throws here.
     *
     * <p>Function hashCode coded before 260915, commented in full on 261228, updated on 260915 to
     * null-check {@link #attributeColour} rather than throwing {@link NullPointerException}, on
     * 261228 for the single {@code int} glyph, and on 261231 for the background.
     *
     * @return a hash code for this instance
     */
    @CheckReturnValue
    @Contract(pure = true)
    @Override
    public int hashCode() {
        int result = getCharacter();
        if (getAttributeColour() != null) {
            result = 31 * result + getAttributeColour().hashCode();
            result = 31 * result + getBackgroundColour().hashCode();
        }
        
        return result;
    }
}