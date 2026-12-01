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

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.middle.cave.enums.DirectionEnum;

/**
 * The eight compass headings in <em>clockwise</em> order starting at north (N, NE, E, SE, S, SW,
 * W, NW), with one position held in {@code index}. It is the Java form of the C original's paired
 * arrays {@code clockwise_ddd[]} (keypad numbers {@code 8, 9, 6, 3, 2, 1, 4, 7}) and
 * {@code clockwise_grid[]} (the {@link Loc} step for each heading), both in {@code cave.c}. C reads
 * both arrays with the same index {@code d}; here that index is {@code index}, and each heading is a
 * {@link DirectionEnum}, which already carries both the keypad number
 * ({@link DirectionEnum#getKey()}) and the step ({@link DirectionEnum#ddx()},
 * {@link DirectionEnum#ddy()}), so no second array is needed.
 * <p>
 * C's arrays have a ninth entry for the centre ({@code 5}, {@code {0, 0}}). It is not held here:
 * neither C caller reads it. {@code effect_handler_SWEEP()} loops {@code i < 8}, and
 * {@code effect_handler_MOVE_ATTACK()} takes every index modulo 8 (both in
 * {@code effect-handler-attack.c}).
 * <p>
 * {@code MOVE_ATTACK} picks a heading {@code d} from the direction of its target, then tries
 * {@code d}, {@code d + 1} and {@code d - 1}, each taken as {@code (d + choice + 8) % 8}.
 * {@link #setIndex(int)} chooses the starting heading, {@link #getClockwiseDirection()} and
 * {@link #getAnticlockwiseDirection()} give the {@code d + 1} and {@code d - 1} headings without
 * moving, and {@link #moveNext()} and {@link #movePrev()} move to them. Every step wraps within
 * the eight headings, so one step anticlockwise from north is north-west and one step clockwise
 * from north-west is north. {@code SWEEP} starts a new loop at north and calls {@link #moveNext()}
 * seven times to visit all eight headings once.
 * <p>
 * Each {@code new ClockwiseDirectionLoop()} owns its own {@code index}, which starts at north, so
 * any number of loops can run at once without affecting each other. This is the Java equivalent of
 * each C caller holding its own {@code d}.
 * <p>
 * coded on 260930 / commented in full on 261201
 *
 * @author Rowan Crowther
 */
public class ClockwiseDirectionLoop {
    /**
     * The eight compass headings in clockwise order from north, the Java form of positions 0 to 7 of
     * C's {@code clockwise_grid[]} and {@code clockwise_ddd[]} in {@code cave.c}. Each
     * {@link DirectionEnum} gives both the step and the keypad number for its position. C's ninth
     * entry, the centre, is not held because neither C caller reads it.
     * <p>
     * coded on 261201 / commented in full on 261201
     */
    private static final DirectionEnum[] clockwiseLoop = { DirectionEnum.DIR_N, DirectionEnum.DIR_NE, DirectionEnum.DIR_E,
        DirectionEnum.DIR_SE, DirectionEnum.DIR_S, DirectionEnum.DIR_SW, DirectionEnum.DIR_W, DirectionEnum.DIR_NW };
    
    /**
     * This loop's position in {@link #clockwiseLoop}, 0 (north) to 7 (north-west): the Java form of
     * the index {@code d} that each C caller holds. It is an instance field, so each loop has its
     * own position. It starts at north and is always kept in 0 to 7 by {@link #setIndex(int)},
     * {@link #moveNext()} and {@link #movePrev()}.
     * <p>
     * coded on 261201 / commented in full on 261201
     */
    private int index = 0;
    
    /**
     * Put this loop at heading {@code clockwiseIndex}, the equivalent of C assigning {@code d}
     * (in {@code MOVE_ATTACK}, from the direction of the target: 0 for up, 4 for down, 6 for left,
     * 2 for right, and 7, 5, 1 or 3 for the diagonals). A value outside 0 to 7 wraps modulo 8, so
     * 8 is north and -1 is north-west. C callers never pass one, so that wrap is Java-only.
     * <p>
     * coded on 261201 / commented in full on 261201
     *
     * @param clockwiseIndex the position to move to, 0 (north) to 7 (north-west)
     */
    public void setIndex(int clockwiseIndex) {
        index = Math.floorMod(clockwiseIndex, clockwiseLoop.length);
    }
    
    /**
     * The heading one step clockwise of this loop's position, without moving: C's
     * {@code (d + 1 + 8) % 8}, the second choice {@code MOVE_ATTACK} tries. From north-west it is
     * north.
     * <p>
     * coded on 261201 / commented in full on 261201
     *
     * @return the next heading clockwise
     */
    public DirectionEnum getClockwiseDirection() {
        return clockwiseLoop[Math.floorMod(index + 1, clockwiseLoop.length)];
    }
    
    /**
     * The heading at this loop's position. Its {@link DirectionEnum#getKey()} is C's
     * {@code clockwise_ddd[d]} (8, 9, 6, 3, 2, 1, 4, 7 for positions 0 to 7), the number
     * {@code MOVE_ATTACK} passes to {@code move_player()}.
     * <p>
     * coded on 261201 / commented in full on 261201
     *
     * @return the current heading
     */
    public DirectionEnum getDirection() {
        return clockwiseLoop[index];
    }
    
    /**
     * The heading one step anticlockwise of this loop's position, without moving: C's
     * {@code (d - 1 + 8) % 8}, the third choice {@code MOVE_ATTACK} tries. From north it is
     * north-west.
     * <p>
     * coded on 261201 / commented in full on 261201
     *
     * @return the next heading anticlockwise
     */
    public DirectionEnum getAnticlockwiseDirection() {
        return clockwiseLoop[Math.floorMod(index - 1, clockwiseLoop.length)];
    }
    
    /**
     * Move this loop one heading clockwise, wrapping from north-west to north: C's
     * {@code d = (d + 1) % 8}. {@code SWEEP} calls it once per heading after the first, and an
     * eighth call returns to north.
     * <p>
     * coded on 261201 / commented in full on 261201
     */
    public void moveNext() {
        index = Math.floorMod(index + 1, clockwiseLoop.length);
    }
    
    /**
     * Move this loop one heading anticlockwise, wrapping from north to north-west: C's
     * {@code d = (d - 1 + 8) % 8}.
     * <p>
     * coded on 261201 / commented in full on 261201
     */
    public void movePrev() {
        index = Math.floorMod(index - 1, clockwiseLoop.length);
    }

    /**
     * The column step of the heading at this loop's position: the {@code x} of
     * {@code clockwise_grid[d]} in C.
     * <p>
     * coded on 261201 / commented in full on 261201
     *
     * @return the column step, -1, 0 or 1
     */
    public int getXOffset() {
        return clockwiseLoop[index].ddx();
    }
    
    /**
     * The row step of the heading at this loop's position: the {@code y} of
     * {@code clockwise_grid[d]} in C, with south positive.
     * <p>
     * coded on 261201 / commented in full on 261201
     *
     * @return the row step, -1, 0 or 1
     */
    public int getYOffset() {
        return clockwiseLoop[index].ddy();
    }
    
    /**
     * The step of the heading at {@code index} as a new {@link Loc}, the equivalent of reading
     * {@code clockwise_grid[d]} in C. Each call returns a fresh object. The centre entry
     * {@code {0, 0}} is not held, so the result is always one of the eight compass steps.
     * <p>
     * coded on 260930 / commented in full on 261201
     *
     * @return the current heading's step as a {@link Loc}
     */
    @Contract(" -> new")
    public @NotNull Loc getGrid() {
        DirectionEnum direction = clockwiseLoop[index];
        
        return Loc.row(direction.ddy()).col(direction.ddx());
    }
}