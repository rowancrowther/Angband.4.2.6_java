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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.combat.enums.ProjectEnum;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;

import java.util.ArrayList;
import java.util.List;

/**
 * Static geometry helpers over a {@link Chunk} that answer questions about a level without
 * belonging to any one grid. At present that is {@link #los}, the port of C's {@code los}
 * ({@code src/cave-view.c}), {@link #isProjectable}, and {@link #projectionPath}, the port of
 * C's {@code project_path} ({@code src/project.c}).
 * <p>
 * These live outside {@link Chunk} because they hold no state of their own and work on any level
 * passed in; the level is the argument, not {@code this}. They read grids through {@code Chunk}'s
 * package-private predicates ({@code squareIsProjectable} and {@code squareIsBelievedWall}) and
 * through {@link Square}. {@link #isProjectable} also reads the player from {@link GameState}
 * and the maximum range from {@link GameConstants}, so it is not a function of the level alone.
 * Sight and projection logic that does maintain state — the view update and the grid flags it
 * sets — stays on {@link Chunk} and {@link Square}.
 * <p>
 * The class is a namespace only: it has no instance state, and its private constructor stops it
 * being constructed.
 *
 * <p>Class ChunkUtils coded before 261126, commented in full on 261126.
 *
 * @author Rowan Crowther
 */
public class ChunkUtils {
    /**
     * The class logger. {@link #isProjectable} and {@link #projectionPath} write to it at
     * {@code fatal} level just before they throw for a grid off the level, where C's assert would
     * halt. C has no equivalent; the port adds it so the failure is recorded as well as thrown.
     *
     * <p>Field logger coded before 261126, commented in full on 261130.
     */
    private static final Logger logger = LogManager.getLogger(ChunkUtils.class);

    /**
     * Stops the class being constructed. It is a namespace for static helpers and has no state, so
     * an instance would mean nothing.
     *
     * <p>Constructor ChunkUtils coded on 261126, commented in full on 261126.
     */
    private ChunkUtils() {}

    /**
     * Test whether an unobstructed line of sight runs between two grids. The port of C's
     * {@code los} ({@code cave-view.c}), Joseph Hall's integer line-of-sight algorithm. Line of
     * sight holds when every grid the traced ray passes through, endpoints excepted, is
     * projectable.
     *
     * <p>This is only one of the three line-of-sight notions the original carries, and the one it
     * uses least: projection paths are traced by {@code project}, and what the player can actually
     * see is decided by the view update. It is used as a final check inside that update
     * ({@code Chunk.updateViewOne}), to decide which grids a light or unlight source reaches
     * ({@code Chunk.addLight}), and to break the player's {@code TMD_COMMAND} control of a monster
     * once the monster is out of sight ({@code GameWorld}).
     *
     * <p>The trace is fixed-point rather than floating-point. Both the slope and the fractional
     * component of the shorter axis are scaled by {@code factor1}, twice the product of the two
     * absolute offsets, which makes the slope an exact integer and keeps the whole walk in integer
     * arithmetic. The walk then steps one grid at a time along the longer axis, starting on the
     * boundary between the first and second grids so that the initial fraction is half a slope,
     * and consults the fraction to decide when a step along the shorter axis is due.
     *
     * <p>Three details of the C are load-bearing and are reproduced exactly:
     * <ul>
     *   <li>The degenerate cases are settled first and separately — adjacent or identical grids
     *       are always in sight without any grid being examined, and the two axis-aligned cases
     *       walk a simple exclusive range.</li>
     *   <li>The knight's moves are deliberately generous. Where the offset is one by two, sight is
     *       granted if the single grid orthogonally beside the origin is projectable, even though
     *       the true ray clips the diagonal neighbour. C's comment gives the reason as gameplay
     *       feel, and notes that these cases are the sole place the function is not reflexive:
     *       swapping the endpoints can change the answer, because the grid consulted is chosen
     *       relative to {@code grid1}.</li>
     *   <li>When the fraction lands exactly on {@code factor2} the ray meets the corner of a grid
     *       rather than entering it, so the shorter-axis step is taken without the extra
     *       projectability check that the strictly-greater branch makes. Sight is not blocked by
     *       brushing a corner.</li>
     * </ul>
     *
     * <p>C works in {@code short}s here and warns that the arithmetic overflows once either offset
     * exceeds 90. Java's {@code int} lifts that limit well beyond any level size, so the warning
     * is recorded rather than reproduced.
     *
     * <p>Method los coded on 260828, commented in full on 261126.
     *
     * @param cave  the level the grids belong to
     * @param grid1 the grid sight is traced from; the knight's-move cases are judged relative to
     *              this end
     * @param grid2 the grid sight is traced to
     * @return {@code true} if the two grids can see each other
     */
    public static boolean los(@NotNull Chunk cave, @NotNull Loc grid1, @NotNull Loc grid2) {
        int deltaY = grid2.getY() - grid1.getY();
        int deltaX = grid2.getX() - grid1.getX();

        int absY = Math.abs(deltaY);
        int absX = Math.abs(deltaX);

        // Are squares adjacent
        if (absY < 2 && absX < 2) return true;

        // Directly north/south
        if (deltaX == 0) {
            if (deltaY > 0) { // South
                for (int tempY = grid1.getY() + 1; tempY < grid2.getY(); tempY++) {
                    if (!cave.squareIsProjectable(Loc.row(tempY).col(grid1.getX()))) return false;
                }
            } else { // North
                for (int tempY = grid1.getY() - 1; tempY > grid2.getY(); tempY--) {
                    if (!cave.squareIsProjectable(Loc.row(tempY).col(grid1.getX()))) return false;
                }
            }

            // Assume LoS
            return true;
        }

        // Directly east/west
        if (deltaY == 0) {
            if (deltaX > 0) { // East
                for (int tempX = grid1.getX() + 1; tempX < grid2.getX(); tempX++) {
                    if (!cave.squareIsProjectable(Loc.row(grid1.getY()).col(tempX))) return false;
                }
            } else { // West
                for (int tempX = grid1.getX() - 1; tempX > grid2.getX(); tempX--) {
                    if (!cave.squareIsProjectable(Loc.row(grid1.getY()).col(tempX))) return false;
                }
            }

            // Assume LoS
            return true;
        }

        // Get the signs
        int signX = (deltaX < 0) ? -1 : 1;
        int signY = (deltaY < 0) ? -1 : 1;

        // Vertical and horizontal 'knights'
        if (absX == 1 && absY == 2 && cave.squareIsProjectable(Loc.row(grid1.getY() + signY).col(grid1.getX()))) {
            return true;
        } else if (absX == 2 && absY == 1
                && cave.squareIsProjectable(Loc.row(grid1.getY()).col(grid1.getX() + signX))) {
            return true;
        }

        // calculate the scale factor div 2
        int factor2 = (absX * absY);

        // calculate the scale factor
        int factor1 = factor2 << 1;

        // Travel horizontally
        if (absX >= absY) {
            /* Let m = (absy / absx) * f1
             *       = (absy / absx) * 2 * (absy * absx)
             *       = 2 * absy * absy */
            int quotientY = absY * absY;
            int m = quotientY << 1;

            int tempX = grid1.getX() + signX;
            int tempY;

            // Consider special case where slope == 1
            if (quotientY == factor2) {
                tempY = grid1.getY() + signY;
                quotientY -= factor1;
            } else {
                tempY = grid1.getY();
            }

            // Note the case (quotientY == factor2) where the LOS exactly meets the corner of a tile
            while (grid2.getX() - tempX != 0) {
                if (!cave.squareIsProjectable(Loc.row(tempY).col(tempX))) return false;

                quotientY += m;

                if (quotientY < factor2) {
                    tempX += signX;
                } else if (quotientY > factor2) {
                    tempY += signY;
                    if (!cave.squareIsProjectable(Loc.row(tempY).col(tempX))) return false;

                    quotientY -= factor1;
                    tempX += signX;
                } else {
                    tempY += signY;
                    quotientY -= factor1;
                    tempX += signX;
                }
            }
        } else { // Travel vertically
            // Similar calculation for m
            int quotientX = absX * absX;
            int m = quotientX << 1;

            int tempY = grid1.getY() + signY;
            int tempX;

            if (quotientX == factor2) {
                tempX = grid1.getX() + signX;
                quotientX -= factor1;
            } else {
                tempX = grid1.getX();
            }

            // Note the case (quotientX == factor2) where the LOS exactly meets the corner of a tile
            while (grid2.getY() - tempY != 0) {
                if (!cave.squareIsProjectable(Loc.row(tempY).col(tempX))) return false;

                quotientX += m;

                if (quotientX < factor2) {
                    tempY += signY;
                } else if (quotientX > factor2) {
                    tempX += signX;
                    if (!cave.squareIsProjectable(Loc.row(tempY).col(tempX))) return false;
                    quotientX -= factor1;
                    tempY += signY;
                } else {
                    tempX += signX;
                    quotientX -= factor1;
                    tempY += signY;
                }
            }
        }

        // Assume LoS
        return true;
    }

    /**
     * Decide whether a bolt cast from one grid will arrive at another, assuming no monster gets in
     * the way. The port of C's {@code projectable} ({@code project.c}), which uses
     * {@link #projectionPath} to trace the route. C uses it to judge whether the player can easily
     * target a grid and whether a monster can target the player. At present the only Java caller is
     * {@code Target.targetable}, the player's side of that.
     *
     * <p>The check runs in this order:
     * <ol>
     *   <li>the range is the player's maximum range, cut to a quarter (integer division) when
     *       {@code PROJECT_SHORT} is set and the player has {@code TMD_COVERTRACKS};</li>
     *   <li>the path is traced with {@link #projectionPath}, and an empty path answers
     *       {@code false}, because no grid is ever projectable from itself;</li>
     *   <li>the last grid on the path must be passable, so a bolt that ends in a wall fails;</li>
     *   <li>the last grid on the path must be {@code toGrid}, so a bolt that is stopped short by
     *       the range limit or by an obstruction fails.</li>
     * </ol>
     *
     * <p>C takes its flags as an {@code int} bitmask. Java takes a {@link Flag} set, so several
     * {@code ProjectEnum} values can be combined and are handed on to {@link #projectionPath}
     * unchanged. A caller with no flags to give passes a set holding {@code PROJECT_NONE}, as
     * {@code Target.targetable} does.
     *
     * <p>C has no assert in {@code projectable} itself. The in-bounds assert sits inside
     * {@code square_ispassable}, which {@code projectable} calls on the last grid on the path, so
     * an off-level last grid halts C at that call. Java makes the same check up front with
     * {@link Chunk#inBounds}, logs at {@code fatal} level and throws an
     * {@link IllegalArgumentException} whose message gives the grid's row and column, where C
     * halts. Only a grid beyond the level's edge fails the check; a grid on the outermost ring is
     * in bounds and is tested as usual. The trace saves a grid before it tests it, so without
     * {@code PROJECT_ROCK} an off-level last grid can only happen if the level's outermost ring is
     * not wall: on a level whose edge is solid the wall test ends the trace on the edge grid, which
     * is inside the level. {@code PROJECT_ROCK} skips the wall test, so with it the trace can walk
     * past a solid edge, either because {@code PROJECT_THRU} carries it beyond {@code toGrid} or
     * because {@code toGrid} is itself off the level, and the throw then fires.
     *
     * <p>Method isProjectable coded on 261001, commented in full on 261130.
     *
     * @param cave     the level the grids belong to
     * @param fromGrid the grid the bolt is cast from; it is never part of the traced path
     * @param toGrid   the grid the bolt is meant to reach
     * @param flag     the projection flags; {@code PROJECT_SHORT} also shortens the range when the
     *                 player has covered their tracks
     * @return {@code true} if the bolt would end on {@code toGrid} and that grid is passable
     */
    public static boolean isProjectable(Chunk cave, Loc fromGrid, Loc toGrid, Flag<ProjectEnum> flag) {
        List<Loc> gridSquares;
        int maxRange = GameConstants.getPlayerMaxRange();

        // Check for shortened projection range
        if (flag.has(ProjectEnum.PROJECT_SHORT)
                && GameState.getPlayer().getTimedEffect(TimedEffect.TMD_COVERTRACKS) != 0) {
            maxRange /= 4;
        }

        // check projection path
        gridSquares = projectionPath(cave, maxRange, fromGrid, toGrid, flag);

        // No grid is projectable from itself
        if (gridSquares.isEmpty()) return false;

        int lastSquareIndex = (gridSquares.size() - 1);
        Loc last = gridSquares.get(lastSquareIndex);

        // The last grid must lie inside the level, edge ring included. C asserts this in
        // square_ispassable; here it is a logged throw, as ruled in docs/C_Crashes_Java_Throws.md.
        if (!cave.inBounds(last)) {
            String msg = "Projection path ends outside the level at " +
                    "y: " + last.getY() +
                   " x: " + last.getX();
            logger.fatal(msg);
            throw new IllegalArgumentException(msg);
        }

        // may not end in a wall
        if (!cave.getSquare(last).featIsPassable()) return false;

        // May not end in an unrequested grid
        return last.equals(toGrid);
    }

    /**
     * Traces the path a projectile, bolt or beam takes between two grids. The port of C's
     * {@code project_path} ({@code project.c}). The initial grid is never part of the path, not
     * even when it is also the final grid.
     *
     * <p>C fills a caller-supplied {@code struct loc} array and returns the count. Java returns
     * the grids as a new {@link List} instead, so the count is {@code size()} and the empty list
     * stands for C's return of 0. As in C, the list is empty if and only if the two grids are
     * equal.
     *
     * <p>The trace is fixed-point, like {@link #los}. {@code half} is the product of the two
     * absolute offsets and {@code full} is twice that. The walk steps one grid at a time along the
     * longer axis, and the fraction decides when a step along the shorter axis is due. The vertical,
     * horizontal and diagonal cases are separate branches, as in C.
     *
     * <p>After each grid is saved the walk stops, in this order:
     * <ol>
     *   <li>at the range limit;</li>
     *   <li>at the finish grid, unless {@code PROJECT_THRU} is set;</li>
     *   <li>at a grid that is not projectable, unless {@code PROJECT_ROCK} is set. With
     *       {@code PROJECT_INFO} the test is {@link Chunk#squareIsBelievedWall}, so a path drawn
     *       for targeting does not leak what the player has not learned;</li>
     *   <li>with {@code PROJECT_STOP}, at a grid holding a monster or the player, or at the
     *       decoy.</li>
     * </ol>
     * The first grid is saved before any of these tests, so none of them can leave it out.
     *
     * <p>The range limit is the part to read carefully. C counts {@code n}, the grids saved, and
     * {@code k}, the steps taken along the shorter axis, and stops when
     * {@code n + (k >> 1) >= range}. The vertical and horizontal branches track {@code k} in
     * {@code steps}, incremented only when the fraction overflows. A straight line therefore has
     * {@code k = 0} and runs for {@code range} grids. The diagonal branch has no shorter axis, and C
     * uses {@code n + (n >> 1)} there, so a diagonal path is about two thirds as long as a straight
     * one. The path normally uses fewer than {@code range} grids, so its length must never be
     * compared with {@code range} directly.
     *
     * <p>C tests the flags with {@code flg & PROJECT_X}. Java takes a {@link Flag} and tests with
     * {@link Flag#has}, which is the same for a single bit. {@code PROJECT_JUMP} is documented in C
     * as unimplemented and is ignored here too.
     *
     * <p>The decoy is read once, at the start, from {@link Chunk#caveFindDecoy}. A level with no
     * decoy answers {@link Loc#zero}, as C's zeroed {@code c->decoy} does, so under
     * {@code PROJECT_STOP} a path that reaches grid (0,0) stops there even though no decoy exists.
     * C's {@code n > 0} guards on the wall, monster and decoy tests are always true once a grid
     * has been saved, so Java leaves them out.
     *
     * <p>C asserts in {@code square()} when the walk reads the occupant of a grid off the level, and
     * that read happens only under {@code PROJECT_STOP}. Java throws an
     * {@link IndexOutOfBoundsException} there, logged at {@code fatal} level, whose message names
     * the branch and the grid's row and column. It is reachable only with {@code PROJECT_ROCK}: without
     * it the wall test stops the path at the first off-level grid, which is saved first, as in C. The
     * rule is recorded in {@code docs/C_Crashes_Java_Throws.md}; unlike the {@link #isProjectable}
     * throw, which is an {@link IllegalArgumentException}, this one is an
     * {@link IndexOutOfBoundsException}.
     *
     * <p>Method projectionPath coded on 261001, commented in full on 261130.
     *
     * @param cave     the level to trace through
     * @param maxRange the range limit, C's {@code range}
     * @param fromGrid the grid the path starts from; never included in the result
     * @param toGrid   the grid the path aims at
     * @param flag     the {@code PROJECT_} flags that modify the trace
     * @return the grids of the path in order, empty if {@code fromGrid} equals {@code toGrid}
     * @throws IndexOutOfBoundsException if {@code PROJECT_STOP} is set and the walk reaches a grid
     *                                   off the level before another test ends it
     */
    public static List<Loc> projectionPath(Chunk cave, int maxRange, Loc fromGrid, Loc toGrid,
                                           Flag<ProjectEnum> flag) {
        List<Loc> result = new ArrayList<>();
        int absY;
        int absX;
        int signY;
        int signX;
        int steps = 0;

        // Possible decoy. Loc.zero means there is none, but it is still a real grid: as in C, under
        // PROJECT_STOP a path that reaches grid (0,0) stops there.
        Loc decoy = cave.caveFindDecoy();

        // No path necessary (or allowed)
        if (fromGrid.equals(toGrid)) return result;

        // Analyse dy
        if (toGrid.getY() < fromGrid.getY()) {
            absY = fromGrid.getY() - toGrid.getY();
            signY = -1;
        } else {
            absY = toGrid.getY() - fromGrid.getY();
            signY = 1;
        }

        // Analyse dx
        if (toGrid.getX() < fromGrid.getX()) {
            absX = fromGrid.getX() - toGrid.getX();
            signX = -1;
        } else {
            absX = toGrid.getX() - fromGrid.getX();
            signX = 1;
        }

        // Number of units in one half grid
        int half = (absX * absY);

        // Number of units in one full grid
        int full = half << 1;

        int frac;
        int m;
        int y;
        int x;
        int resultSize;

        // vertical
        if (absY > absX) {
            // start at tile edge
            frac = absX * absX;

            // m = ((dx/dy) * full) = (dx * dx * 2) = (frac * 2)
            m = frac << 1;

            // Start
            y = fromGrid.getY() + signY;
            x = fromGrid.getX();

            while (true) {
                Loc newGrid = Loc.row(y).col(x);
                Square square = cave.getSquare(newGrid);
                result.add(newGrid);
                resultSize = result.size();

                // Check maximum range
                if (resultSize + (steps >> 1) >= maxRange) break;

                // sometimes stop at finish grid
                if (!flag.has(ProjectEnum.PROJECT_THRU))
                    if (newGrid.equals(toGrid)) break;

                // Don't stop if making paths through rock for generation
                if (!flag.has(ProjectEnum.PROJECT_ROCK)) {
                    // Stop at non-initial wall grids, except where that would
                    // leak info during targetting
                    if (!flag.has(ProjectEnum.PROJECT_INFO)) {
                        if (!cave.squareIsProjectable(newGrid)) {
                            break;
                        }
                    } else if (cave.squareIsBelievedWall(newGrid))
                        break;
                }

                // Sometime stop at non-initial monsters/players/decoys
                if (flag.has(ProjectEnum.PROJECT_STOP)) {
                    if (square == null) {

                        // C asserts in square() here, the only place the walk reads the square.
                        // Reachable only with PROJECT_ROCK, which skips the wall test that would
                        // otherwise stop the path at the first off-level grid.
                        String message = "Projection path ends vertically outside the level at y: " +
                                 newGrid.getY() + " x: " + newGrid.getX();
                        logger.fatal(message);
                        throw new IndexOutOfBoundsException(message);
                    }

                    if (square.getMonsterIndex() != 0)
                        break;
                    if (newGrid.equals(decoy)) break;
                }

                // Slant
                if (m != 0) {
                    // Advance (x) part 1
                    frac += m;

                    // Horizontal change;
                    if (frac >= half) {
                        // Advance (x) part 2
                        x += signX;

                        // Advance (x) part 3
                        frac -= full;
                        steps++;
                    }
                }
                // Advance (y)
                y += signY;
            }

            // Horizontal
        } else if (absX > absY) {
            // Start at tile edge
            frac = absY * absY;

            // m = ((dy/dx) * full) = (dy * dy * 2) = (frac * 2)
            m = frac << 1;

            // Start
            y = fromGrid.getY();
            x = fromGrid.getX() + signX;

            // create the projection path
            while (true) {
                Loc newGrid = Loc.row(y).col(x);
                Square square = cave.getSquare(newGrid);

                // Save the grid
                result.add(newGrid);
                resultSize = result.size();

                // check maximum distance
                if (resultSize + (steps >> 1) >= maxRange) break;

                // Sometimes stop at finish grid
                if (!flag.has(ProjectEnum.PROJECT_THRU))
                    if (newGrid.equals(toGrid)) break;

                // Don't stop if making paths through rock for generation
                if (!flag.has(ProjectEnum.PROJECT_ROCK)) {
                    // Stop on non-initial wall grids, except where that would
                    // leak info during targetting
                    if (!flag.has(ProjectEnum.PROJECT_INFO)) {
                        if (!cave.squareIsProjectable(newGrid)) {
                            break;
                        }
                    } else if (cave.squareIsBelievedWall(newGrid)) {
                        break;
                    }
                }

                // Sometimes stop at non-initial monsters/players/decoys
                if (flag.has(ProjectEnum.PROJECT_STOP)) {
                    if (square == null) {
                        // C asserts in square() here; see the vertical branch.
                        String message = "Projection path ends horizontally outside the level at y: " +
                                newGrid.getY() + " x: " + newGrid.getX();
                        logger.fatal(message);
                        throw new IndexOutOfBoundsException(message);
                    }

                    if (square.getMonsterIndex() != 0)
                        break;
                    if (newGrid.equals(decoy)) break;
                }

                // Slant
                if (m != 0) {
                    // Advance (Y) part 1
                    frac += m;

                    // vertical change
                    if (frac >= half) {
                        // advance (Y) part 2
                        y += signY;

                        // Advance (Y) part 3
                        frac -= full;
                        steps++;
                    }
                }

                // Advance (X)
                x += signX;
            }

            // Diagonal
        } else {
            // Start
            y = fromGrid.getY() + signY;
            x = fromGrid.getX() + signX;

            // Create the projection path
            while (true) {
                Loc newGrid = Loc.row(y).col(x);
                Square square = cave.getSquare(newGrid);
                result.add(newGrid);
                resultSize = result.size();

                // Check maximum range
                if (resultSize + (resultSize >> 1) >= maxRange) break;

                // Sometimes stop at finish grid
                if (!flag.has(ProjectEnum.PROJECT_THRU))
                    if (newGrid.equals(toGrid)) break;

                // Don't stop if making paths through rock for generation
                if (!flag.has(ProjectEnum.PROJECT_ROCK)) {
                    // Stop at non-initial wall grids, except where that would
                    // leak info during targeting
                    if (!flag.has(ProjectEnum.PROJECT_INFO)) {
                        if (!cave.squareIsProjectable(newGrid)) {
                            break;
                        }
                    } else if (cave.squareIsBelievedWall(newGrid)) {
                        break;
                    }
                }

                // Sometimes stop at non-initial monsters/players, decoys
                if (flag.has(ProjectEnum.PROJECT_STOP)) {
                    if (square == null) {
                        // C asserts in square() here; see the vertical branch.
                        String message = "Projection path ends diagonally outside the level at y: " +
                                newGrid.getY() + " x: " + newGrid.getX();
                        logger.fatal(message);
                        throw new IndexOutOfBoundsException(message);
                    }

                    if (square.getMonsterIndex() != 0)
                        break;
                    if (newGrid.equals(decoy)) break;
                }

                // Advance
                y += signY;
                x += signX;
            }
        }

        return result;
    }
}
