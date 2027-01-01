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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.frontend.screen.hooks;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;

/**
 * Where coloured text goes once it has been formatted. This is the port of C's
 * {@code text_out_hook} function pointer ({@code [C] src/z-textblock.c}).
 *
 * <p>C points it at one of two functions: {@code text_out_to_screen} ({@code [C] src/ui-output.c})
 * or {@code text_out_to_file} ({@code [C] src/z-textblock.c}). {@link ScreenTextOutHook} is a
 * partial port of the first, and the second is not ported yet. C has one pointer for the whole game,
 * and here each {@link uk.co.jackoftradesltd.frontend.screen.TextOut TextOut} is given its own hook.
 *
 * <p>{@code TextOut} formats the text and then calls the hook, and
 * {@link uk.co.jackoftradesltd.frontend.screen.TextOut#textOutE TextOut.textOutE} also reads the
 * colour markup. Wrapping and indenting are the hook's job, as they are in C. C's two functions are
 * steered by the globals {@code text_out_wrap}, {@code text_out_indent} and, on the screen only,
 * {@code text_out_pad}, none of which is passed to the hook. Of the three, only
 * {@code text_out_indent} is ported, in
 * {@link uk.co.jackoftradesltd.frontend.globals.UIGlobals UIGlobals}.
 *
 * <p>Interface TextOutHook coded before 261231, commented in full on 261231, updated on 261231 when
 * the two formatting methods, both named {@code out}, were removed, on 261231 for C's layout
 * globals and the calls made by {@code textOutE}, and on 270101 for {@code ScreenTextOutHook}.
 *
 * @author Rowan Crowther
 */
public interface TextOutHook {
    /**
     * Write a finished string in the given colour, carrying on from where the last call stopped. One
     * message can arrive in several calls, as
     * {@link uk.co.jackoftradesltd.frontend.screen.TextOut#textOutE TextOut.textOutE} makes one for
     * each section of marked-up text, even where the colour does not change, so a call does not
     * start a new line of itself. A newline character in the text does.
     *
     * <p>The string is already formatted, so a percent sign or a brace in it is plain text. From
     * {@code TextOut} it is never longer than 1023 bytes, and it can be empty, in which case both of
     * C's functions write nothing.
     *
     * <p>Function output coded before 261231, commented in full on 261231, updated on 261231 for the
     * calls made by {@code textOutE}.
     *
     * @param attribute the colour to write the text in; C's {@code text_out_to_file} ignores it
     * @param string    the text to write
     */
    void output(ColourEnum attribute, String string);
}
