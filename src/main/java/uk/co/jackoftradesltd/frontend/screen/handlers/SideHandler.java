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

package uk.co.jackoftradesltd.frontend.screen.handlers;

import uk.co.jackoftradesltd.channel.enums.GameEventType;

/**
 * The Java port of C's {@code side_handler_t} struct ({@code [C] ui-display.c}), which
 * pairs a sidebar-row drawing hook with the priority that decides whether it is drawn when space is
 * tight and the {@code game_event_type} that triggers it. Each instance is one row of C's
 * {@code side_handlers[]} table; {@link HandlersHolder#initHandlers()} builds the Java equivalent of
 * that table, with all twenty-two of C's rows.
 *
 * <p>Four of those rows are blank lines on the sidebar. C gives them a {@code NULL} hook and a type
 * of {@code 0}; here both are {@code null}. {@code 0} is also the value of {@code EVENT_MAP}
 * ({@code [C] game-event.h}), so it is C's test of the hook that keeps a blank row from answering
 * that event.
 *
 * <p>The struct's one reader in C is {@code update_sidebar} ({@code [C] ui-display.c}), which is not
 * ported. The priority and type have accessors here, and the hook is reached only through
 * {@link #draw(Integer, Integer)}. In the table {@link HandlersHolder} builds, a row has no hook
 * exactly when its type is {@code null}.
 *
 * <p>Class SideHandler coded on 260927, commented in full on 261231, updated on 261231 to cover the
 * complete table and its blank rows.
 *
 * @author Rowan Crowther
 */
public class SideHandler {
    /**
     * The drawing hook itself - the port of C's {@code void (*hook)(int, int)} function pointer.
     * Typed as {@link HandlersHolder.PrtFunction}, a bespoke functional interface whose
     * {@code apply(T, U)} returns {@code void}, so the wrapped hook is called purely for its side
     * effect of writing to the terminal, exactly as every C hook it stands in for is; see
     * {@link #draw(Integer, Integer)}. It is {@code null} on a blank row, as in C.
     *
     * <p>Field hook coded on 260927, commented in full on 260927, updated on 261231 to cover blank
     * rows.
     */
    private final HandlersHolder.PrtFunction<Integer, Integer> hook;

    /**
     * The display priority - the port of C's {@code int priority}. A lower number is more
     * important. C's {@code update_sidebar} ({@code [C] ui-display.c}) shows a row only when its
     * priority is no higher than the screen height less two, so on a short screen the
     * highest-numbered rows are dropped first.
     *
     * <p>C also allows a negative priority, which is compared without its sign and draws the row at a
     * line counted from the bottom of the screen. No row of C's table uses one.
     *
     * <p>Field priority coded on 260927, commented in full on 260927, updated on 261231 to correct
     * when a row is shown.
     */
    private final int priority;

    /**
     * The redraw event this hook answers - the port of C's {@code game_event_type type}, one of the
     * {@code EVENT_*} values. C's own comment calls it a {@code PR_*} flag; those are the separate
     * redraw flags that {@code [C] player-calcs.c} turns into these events. It is {@code null} on a
     * blank row, where C has {@code 0}.
     *
     * <p>Field type coded on 260927, commented in full on 260927, updated on 261231 to correct the
     * kind of value held and to cover blank rows.
     */
    private final GameEventType type;

    /**
     * Builds one row of the sidebar handler table - the port of populating one entry of C's
     * {@code side_handlers[]} initializer ({@code [C] ui-display.c}), in the same
     * (hook, priority, type) order the C struct literal lists them in.
     *
     * <p>Constructor SideHandler coded on 260927, commented in full on 260927, updated on 261231 to
     * cover blank rows.
     *
     * @param hook     the drawing function this row invokes, or {@code null} for a blank row
     * @param priority the display priority, lower is more important
     * @param type     the redraw event that triggers this hook, or {@code null} for a blank row
     */
    public SideHandler(HandlersHolder.PrtFunction<Integer, Integer> hook, int priority, GameEventType type) {
        this.hook = hook;
        this.priority = priority;
        this.type = type;
    }

    /**
     * Reads this row's display priority, the port of reading C's {@code hnd->priority} in
     * {@code update_sidebar} ({@code [C] ui-display.c}). The value is the one the constructor was
     * given, sign included; C takes the sign off in {@code update_sidebar}, not in the table.
     *
     * <p>Method getPriority coded on 260927, commented in full on 261231.
     *
     * @return this row's priority, lower is more important
     */
    public int getPriority() {
        return priority;
    }

    /**
     * Invokes this row's drawing hook at the given row and column, for its side effect of writing to
     * the terminal - the port of the {@code hnd->hook(row, 0)} call in C's {@code update_sidebar}
     * ({@code [C] ui-display.c}), which always passes column {@code 0}. C's hooks are all
     * {@code void (int, int)}, and so is {@link HandlersHolder.PrtFunction#apply}; nothing is
     * returned or read back on either side.
     *
     * <p>{@code update_sidebar} itself is not ported, so only the tests call this. C checks there
     * that the row has a hook before calling it. This method makes no such check, so calling it on a
     * blank row throws.
     *
     * <p>Method draw coded on 260927, commented in full on 260927, renamed from {@code getResult} on
     * 261231, updated on 261231 to correct the C call and to cover blank rows.
     *
     * @param row the row to draw at
     * @param col the column to draw at
     * @throws NullPointerException if this is a blank row, which has no hook
     */
    public void draw(Integer row, Integer col) {
        hook.apply(row, col);
    }

    /**
     * Reads the event this row redraws on, the port of reading C's {@code hnd->type}.
     * {@code update_sidebar} ({@code [C] ui-display.c}) draws a row only when this equals the event
     * just signalled; every row that is shown takes up a line, whether it matches or not.
     *
     * <p>Method getType coded on 260927, commented in full on 261231, updated on 261231 to cover
     * blank rows.
     *
     * @return the {@code game_event_type} this row's hook answers, or {@code null} for a blank row
     */
    public GameEventType getType() {
        return type;
    }
}
