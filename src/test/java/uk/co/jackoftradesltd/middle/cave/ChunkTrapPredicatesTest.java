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

package uk.co.jackoftradesltd.middle.cave;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Pins the {@code Chunk} trap predicates with truth tables: {@code squareIsPlayerTrap},
 * {@code squareIsVisibleTrap}, {@code squareIsSecretTrap}, {@code squareIsDisabledTrap},
 * {@code squareIsDisarmableTrap} and {@code squareTrapFlag}. They are {@code private}, so each call
 * goes through {@link ChunkPrivateCalls}.
 *
 * <p>One table of grids serves the five single-argument predicates. A row is a grid (is the
 * {@code SQUARE_TRAP} marker on, and which traps lie on it) and the five answers C gives for it.
 * The expected columns were worked out from C's {@code cave-square.c} and {@code trap.c}, not from
 * the Java: a player trap is the marker plus a trap carrying {@code TRF_TRAP}, a visible trap the
 * marker plus {@code TRF_VISIBLE}, secret is {@code !visible && player}, disabled is visible plus a
 * non-zero timeout anywhere on the grid, and disarmable is visible and player and not disabled.
 *
 * <p>Three rows carry the quirks a hand-written case would miss. Visible and player are each asked
 * of the whole trap list, so one grid can be both with two different traps carrying one flag each.
 * The timeout scan skips a zero timeout rather than stopping at it, so a later trap can still
 * disable the grid. And the timeout scan ignores the marker, which is why a disabled answer still
 * needs the visible half to be true. The timeout rows at 0, 1 and 5 are what pin the {@code > 0}
 * direction in {@code squareIsDisabledTrap}.
 *
 * <p>A grid off the level answers {@code false} for every predicate where C would assert, and a
 * neighbouring grid is checked untouched in every row so a transposed index shows.
 *
 * <p>Test class ChunkTrapPredicatesTest coded on 261126.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkTrapPredicatesTest {

    /**
     * The chunk's width, in grids. Different from {@link #HEIGHT} so a transposed index shows.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 6;

    /**
     * The grid the traps are laid on.
     */
    private static final Loc GRID = Loc.row(2).col(6);

    /**
     * A second grid, left alone.
     */
    private static final Loc OTHER = Loc.row(3).col(2);

    /**
     * A grid off the level.
     */
    private static final Loc OFF = Loc.row(HEIGHT + 3).col(WIDTH + 3);

    /**
     * The level under test.
     */
    private Chunk level;

    /**
     * One trap on a grid, as the two flags the predicates read and a timeout.
     *
     * @param player  true if the trap carries {@code TRF_TRAP}
     * @param visible true if the trap carries {@code TRF_VISIBLE}
     * @param timeout the turns until the trap re-arms; zero means live
     */
    private record TrapSpec(boolean player, boolean visible, int timeout) {
    }

    /**
     * One row of the table: a grid and what each predicate must answer for it.
     *
     * @param name       the row's label, shown as the test name
     * @param marked     true if {@code SQUARE_TRAP} is on
     * @param traps      the traps on the grid, in list order
     * @param player     the expected {@code squareIsPlayerTrap}
     * @param visible    the expected {@code squareIsVisibleTrap}
     * @param secret     the expected {@code squareIsSecretTrap}
     * @param disabled   the expected {@code squareIsDisabledTrap}
     * @param disarmable the expected {@code squareIsDisarmableTrap}
     */
    private record Row(String name, boolean marked, List<TrapSpec> traps,
                       boolean player, boolean visible, boolean secret,
                       boolean disabled, boolean disarmable) {
        @Override
        public String toString() {
            return name;
        }
    }

    /**
     * Shorthand for a trap.
     */
    private static TrapSpec trap(boolean player, boolean visible, int timeout) {
        return new TrapSpec(player, visible, timeout);
    }

    /**
     * The grids and C's answers for them. Columns after the traps: player, visible, secret,
     * disabled, disarmable.
     *
     * @return the table
     */
    static Stream<Row> grids() {
        final boolean T = true;
        final boolean F = false;
        return Stream.of(
                new Row("bare grid", F, List.of(), F, F, F, F, F),
                new Row("marker but no traps", T, List.of(), F, F, F, F, F),
                new Row("hidden player trap", T, List.of(trap(T, F, 0)), T, F, T, F, F),
                new Row("visible player trap", T, List.of(trap(T, T, 0)), T, T, F, F, T),
                new Row("visible player trap, timeout 1", T, List.of(trap(T, T, 1)), T, T, F, T, F),
                new Row("visible player trap, timeout 5", T, List.of(trap(T, T, 5)), T, T, F, T, F),
                new Row("visible non-player trap", T, List.of(trap(F, T, 0)), F, T, F, F, F),
                new Row("hidden non-player trap", T, List.of(trap(F, F, 0)), F, F, F, F, F),
                new Row("hidden player trap, timeout 5", T, List.of(trap(T, F, 5)), T, F, T, F, F),
                new Row("unmarked grid, flags and timeout set", F, List.of(trap(T, T, 5)),
                        F, F, F, F, F),
                new Row("hidden player trap plus visible non-player trap", T,
                        List.of(trap(T, F, 0), trap(F, T, 0)), T, T, F, F, T),
                new Row("live visible player trap then a timed one", T,
                        List.of(trap(T, T, 0), trap(T, T, 5)), T, T, F, T, F)
        );
    }

    /**
     * Builds a fresh level with nothing on it.
     */
    @BeforeEach
    void newLevel() {
        Player player = new Player();
        level = new Chunk("level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);
        level.setCurrentLevel(level);
    }

    /**
     * Sets a private field on a trap, since {@link Trap} has no setters for its state.
     */
    private static void set(Trap trap, String field, Object value) {
        try {
            Field f = Trap.class.getDeclaredField(field);
            f.setAccessible(true);
            f.set(trap, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * Builds a trap carrying exactly the given flags and timeout.
     */
    private static Trap trapOf(int timeout, List<TrapEnum> flags) {
        Trap trap = new Trap();
        Flag<TrapEnum> set = new Flag<>(TrapEnum.class);
        for (TrapEnum flag : flags) set.on(flag);
        set(trap, "timeout", timeout);
        set(trap, "flags", set);
        return trap;
    }

    /**
     * Lays a row's traps on {@link #GRID}, with the marker on if the row says so.
     */
    private void lay(boolean marked, List<Trap> traps) {
        Square square = level.getSquare(GRID);
        square.getTraps().addAll(traps);
        if (marked) square.sqInfoOn(SquareEnum.SQUARE_TRAP);
    }

    /**
     * Lays a table row on {@link #GRID}.
     */
    private void lay(Row row) {
        lay(row.marked(), row.traps().stream().map(t -> {
            Stream.Builder<TrapEnum> flags = Stream.builder();
            if (t.player()) flags.add(TrapEnum.TRF_TRAP);
            if (t.visible()) flags.add(TrapEnum.TRF_VISIBLE);
            return trapOf(t.timeout(), flags.build().toList());
        }).toList());
    }

    /**
     * Asks one predicate about a row and checks the neighbour stayed {@code false}.
     */
    private void check(String method, Row row, boolean expected) {
        lay(row);
        assertEquals(expected, ChunkPrivateCalls.predicate(level, method, GRID), method + " on " + row);
        assertFalse(ChunkPrivateCalls.predicate(level, method, OTHER), method + " leaked to a neighbour");
    }

    /**
     * {@code squareIsPlayerTrap} is the marker plus a trap carrying {@code TRF_TRAP}.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("grids")
    void playerTrap(Row row) {
        check("squareIsPlayerTrap", row, row.player());
    }

    /**
     * {@code squareIsVisibleTrap} is the marker plus a trap carrying {@code TRF_VISIBLE}.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("grids")
    void visibleTrap(Row row) {
        check("squareIsVisibleTrap", row, row.visible());
    }

    /**
     * {@code squareIsSecretTrap} is a player trap that is not visible. The visible-and-player row
     * must answer {@code false}, which a swapped negation would not.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("grids")
    void secretTrap(Row row) {
        check("squareIsSecretTrap", row, row.secret());
    }

    /**
     * {@code squareIsDisabledTrap} is a visible trap with a timeout above zero. Timeouts of 0, 1
     * and 5 pin the direction of the comparison.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("grids")
    void disabledTrap(Row row) {
        check("squareIsDisabledTrap", row, row.disabled());
    }

    /**
     * {@code squareIsDisarmableTrap} is a visible player trap that is not disabled.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("grids")
    void disarmableTrap(Row row) {
        check("squareIsDisarmableTrap", row, row.disarmable());
    }

    /**
     * A grid off the level answers {@code false} to every one of them, where C would assert.
     */
    @ParameterizedTest(name = "{0} off the level")
    @ValueSource(strings = {"squareIsPlayerTrap", "squareIsVisibleTrap", "squareIsSecretTrap",
            "squareIsDisabledTrap", "squareIsDisarmableTrap"})
    void offTheLevelAnswersFalse(String method) {
        assertFalse(ChunkPrivateCalls.predicate(level, method, OFF));
    }

    /**
     * One row of the {@code squareTrapFlag} table.
     *
     * @param name     the row's label
     * @param marked   true if {@code SQUARE_TRAP} is on
     * @param traps    the flags of each trap on the grid, in list order
     * @param asked    the flag asked for
     * @param expected C's answer
     */
    private record FlagRow(String name, boolean marked, List<List<TrapEnum>> traps,
                           TrapEnum asked, boolean expected) {
        @Override
        public String toString() {
            return name;
        }
    }

    /**
     * The {@code squareTrapFlag} rows: the marker gate, an empty list, the flag on a later trap
     * only, and a different flag set.
     *
     * @return the table
     */
    static Stream<FlagRow> flagRows() {
        return Stream.of(
                new FlagRow("unmarked grid with the flag set", false,
                        List.of(List.of(TrapEnum.TRF_TRAP)), TrapEnum.TRF_TRAP, false),
                new FlagRow("marker but an empty list", true, List.of(), TrapEnum.TRF_TRAP, false),
                new FlagRow("flag on the only trap", true,
                        List.of(List.of(TrapEnum.TRF_VISIBLE)), TrapEnum.TRF_VISIBLE, true),
                new FlagRow("flag on the second trap only", true,
                        List.of(List.of(TrapEnum.TRF_GLYPH), List.of(TrapEnum.TRF_VISIBLE)),
                        TrapEnum.TRF_VISIBLE, true),
                new FlagRow("other flags set, not the one asked", true,
                        List.of(List.of(TrapEnum.TRF_TRAP, TrapEnum.TRF_VISIBLE)),
                        TrapEnum.TRF_GLYPH, false),
                new FlagRow("a trap with no flags", true, List.of(List.of()), TrapEnum.TRF_TRAP, false)
        );
    }

    /**
     * {@code squareTrapFlag} tests the marker first, then scans every trap for the flag.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("flagRows")
    void trapFlag(FlagRow row) {
        lay(row.marked(), row.traps().stream().map(flags -> trapOf(0, flags)).toList());

        assertEquals(row.expected(),
                ChunkPrivateCalls.predicate(level, "squareTrapFlag", GRID, row.asked()));
        assertFalse(ChunkPrivateCalls.predicate(level, "squareTrapFlag", OTHER, row.asked()),
                "a different grid is untouched");
    }

    /**
     * {@code squareTrapFlag} off the level answers {@code false}.
     */
    @ParameterizedTest(name = "{0} off the level")
    @ValueSource(strings = {"TRF_TRAP", "TRF_VISIBLE"})
    void trapFlagOffTheLevel(String flag) {
        assertFalse(ChunkPrivateCalls.predicate(level, "squareTrapFlag", OFF, TrapEnum.valueOf(flag)));
    }
}
