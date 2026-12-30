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

package uk.co.jackoftradesltd.frontend.entries.enums;

/**
 * Sign-display modes for a UI entry renderer's numeric value, choosing
 * whether and when a {@code +}/{@code -} is shown.
 *
 * <p>Ports the unnamed {@code UI_ENTRY_NO_SIGN} ... {@code UI_ENTRY_SIGN_DEFAULT}
 * enum in C's {@code ui-entry-renderers.c}, constant for constant and in the same
 * order. C holds the mode in the {@code int sign} of {@code struct renderer_info}
 * and {@code int default_sign} of {@code struct backend_info}. The data file
 * names a mode on a {@code sign:} line without the {@code UI_ENTRY_} prefix, as
 * {@code parse_renderer_sign} reads it.
 *
 * <p>Any mode other than {@link #UI_ENTRY_NO_SIGN} reserves one column for the
 * sign, ahead of the digits, when C works out a value's width.
 *
 * <p>Class UIEntrySignEnum coded before 261230, renamed from UIEntryEnum on 261230 /
 * commented in full on 261230.
 *
 * @author Rowan Crowther
 */
public enum UIEntrySignEnum {
    /**
     * Never show a sign, so a negative value is drawn as its digits alone.
     *
     * <p>Constant UI_ENTRY_NO_SIGN coded before 261230, commented in full on 261230.
     */
    UI_ENTRY_NO_SIGN,
    /**
     * Show a sign on positive and negative values alike, {@code +} or {@code -}.
     * A zero takes a {@code +} only where the renderer's symbol for zero is the
     * digit {@code 0}: {@code format_int} in C's {@code ui-entry-renderers.c}
     * leaves the sign off any other zero symbol, such as {@code .}.
     *
     * <p>Constant UI_ENTRY_ALWAYS_SIGN coded before 261230, commented in full on 261230.
     */
    UI_ENTRY_ALWAYS_SIGN,
    /**
     * Show a sign only for negative values: a {@code -} on those, and none on
     * positive values or zero. The sign's column is still reserved.
     *
     * <p>Constant UI_ENTRY_NEGATIVE_SIGN coded before 261230, commented in full on 261230.
     */
    UI_ENTRY_NEGATIVE_SIGN,
    /**
     * Marks a renderer that has been given no {@code sign:} line, rather than a
     * mode of its own. It is replaced by the backend's default sign when the
     * renderer is finished, as {@code finish_parse_ui_entry_renderer} does in C's
     * {@code ui-entry-renderers.c}, and stays only where the renderer has no
     * backend. {@code sign:SIGN_DEFAULT} in the data file is refused, as in C.
     * C gives this constant the value {@code INT_MIN}.
     *
     * <p>Constant UI_ENTRY_SIGN_DEFAULT coded before 261230, commented in full on 261230.
     */
    UI_ENTRY_SIGN_DEFAULT
}