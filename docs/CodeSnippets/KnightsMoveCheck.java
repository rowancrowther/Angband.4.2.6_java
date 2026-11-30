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

/*
 * 261129
 *
 * A standalone transcription of the part of C's cave-view.c that decides whether one grid joins the
 * player's view: distance(), los() and update_view_one(), plus the terrain tests they lean on
 * (square_isprojectable, square_allowslos). It uses no project code, so it cannot agree with the
 * Java port by sharing its mistakes.
 *
 * It answers one question: do the two "knight's move" branches in update_view_one ever change
 * which grid line of sight is traced to? It runs three checks:
 *
 *   1. Exhaustive: for each of the eight knight offsets, every combination of "allows LOS" on the
 *      three grids the branches read (the target, the grid one step towards the player, and the
 *      side grid). The checked grid must be the same with the branches and without them.
 *   2. Random: a large number of random maps, every grid, every player position drawn, with all
 *      four combinations of the two terrain flags. The "becomes viewable" answer must be the same
 *      with the branches and without them. It counts how often a branch's condition was true, so
 *      a run that never reached them cannot pass quietly.
 *   3. Sensitivity: the same random run against a deliberately broken branch (it drops the second
 *      condition). It must find differences, or checks 1 and 2 would prove nothing.
 *
 * It then prints, for each knight offset and each wall/open combination of the grid one step
 * towards the player and the side grid, what C says about a wall at the target. Those lines are the
 * expected values for ChunkUpdateViewOneTest.
 *
 * Run from the project root with:  java docs/CodeSnippets/KnightsMoveCheck.java
 */

import java.util.Random;

public class KnightsMoveCheck {

    /** C's z_info->max_sight from constants.txt. */
    static final int MAX_SIGHT = 20;

    /** How the two knight's-move branches are treated. */
    enum Mode {
        /** As C has them. */
        C,
        /** Left out. */
        NO_KNIGHT,
        /** Deliberately wrong: the second condition of each branch is dropped. */
        MUTANT
    }

    static int width;
    static int height;
    /** TF_LOS per grid, indexed [y][x]. */
    static boolean[][] losFlag;
    /** TF_PROJECT per grid, indexed [y][x]. */
    static boolean[][] projectFlag;

    /** How many times a knight branch's whole condition was true, in mode C. */
    static long branchConditionTrue;
    /** How many of those times it changed the grid being traced to. */
    static long branchChangedTheGrid;

    static boolean inBounds(int x, int y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    /** square_isprojectable: false off the level. */
    static boolean isProjectable(int x, int y) {
        return inBounds(x, y) && projectFlag[y][x];
    }

    /** square_allowslos: C asserts the grid is in bounds, so a stray grid here is a harness bug. */
    static boolean allowsLos(int x, int y) {
        if (!inBounds(x, y)) throw new IllegalStateException("allowslos off the level " + x + "," + y);
        return losFlag[y][x];
    }

    /** distance() from cave-view.c. */
    static int distance(int x1, int y1, int x2, int y2) {
        int ay = Math.abs(y2 - y1);
        int ax = Math.abs(x2 - x1);
        return ay > ax ? ay + (ax >> 1) : ax + (ay >> 1);
    }

    /** los() from cave-view.c, statement for statement. */
    static boolean los(int x1, int y1, int x2, int y2) {
        int dx, dy, ax, ay, sx, sy, qx, qy, tx, ty, f1, f2, m;

        dy = y2 - y1;
        dx = x2 - x1;

        ay = Math.abs(dy);
        ax = Math.abs(dx);

        if (ax < 2 && ay < 2) return true;

        if (dx == 0) {
            if (dy > 0) {
                for (ty = y1 + 1; ty < y2; ty++)
                    if (!isProjectable(x1, ty)) return false;
            } else {
                for (ty = y1 - 1; ty > y2; ty--)
                    if (!isProjectable(x1, ty)) return false;
            }
            return true;
        }

        if (dy == 0) {
            if (dx > 0) {
                for (tx = x1 + 1; tx < x2; tx++)
                    if (!isProjectable(tx, y1)) return false;
            } else {
                for (tx = x1 - 1; tx > x2; tx--)
                    if (!isProjectable(tx, y1)) return false;
            }
            return true;
        }

        sx = (dx < 0) ? -1 : 1;
        sy = (dy < 0) ? -1 : 1;

        if (ax == 1 && ay == 2 && isProjectable(x1, y1 + sy)) {
            return true;
        } else if (ay == 1 && ax == 2 && isProjectable(x1 + sx, y1)) {
            return true;
        }

        f2 = ax * ay;
        f1 = f2 << 1;

        if (ax >= ay) {
            qy = ay * ay;
            m = qy << 1;

            tx = x1 + sx;

            if (qy == f2) {
                ty = y1 + sy;
                qy -= f1;
            } else {
                ty = y1;
            }

            while (x2 - tx != 0) {
                if (!isProjectable(tx, ty)) return false;

                qy += m;

                if (qy < f2) {
                    tx += sx;
                } else if (qy > f2) {
                    ty += sy;
                    if (!isProjectable(tx, ty)) return false;
                    qy -= f1;
                    tx += sx;
                } else {
                    ty += sy;
                    qy -= f1;
                    tx += sx;
                }
            }
        } else {
            qx = ax * ax;
            m = qx << 1;

            ty = y1 + sy;

            if (qx == f2) {
                tx = x1 + sx;
                qx -= f1;
            } else {
                tx = x1;
            }

            while (y2 - ty != 0) {
                if (!isProjectable(tx, ty)) return false;

                qx += m;

                if (qx < f2) {
                    ty += sy;
                } else if (qx > f2) {
                    tx += sx;
                    if (!isProjectable(tx, ty)) return false;
                    qx -= f1;
                    ty += sy;
                } else {
                    tx += sx;
                    qx -= f1;
                    ty += sy;
                }
            }
        }

        return true;
    }

    /**
     * The wall-lighting block of update_view_one: the grid that line of sight is traced to.
     *
     * @return {x, y} of the grid passed to los()
     */
    static int[] pickCheckGrid(Mode mode, int px, int py, int x, int y) {
        int xc = x;
        int yc = y;

        if (!allowsLos(x, y)) {
            int dx = x - px;
            int dy = y - py;
            int ax = Math.abs(dx);
            int ay = Math.abs(dy);
            int sx = dx > 0 ? 1 : -1;
            int sy = dy > 0 ? 1 : -1;

            xc = (x < px) ? (x + 1) : (x > px) ? (x - 1) : x;
            yc = (y < py) ? (y + 1) : (y > py) ? (y - 1) : y;

            if (!allowsLos(xc, yc)) {
                xc = x;
                yc = y;
            }

            if (mode != Mode.NO_KNIGHT) {
                boolean fires = false;
                if (ax == 2 && ay == 1) {
                    fires = allowsLos(x - sx, y)
                            && (mode == Mode.MUTANT || !allowsLos(x - sx, y - sy));
                } else if (ax == 1 && ay == 2) {
                    fires = allowsLos(x, y - sy)
                            && (mode == Mode.MUTANT || !allowsLos(x - sx, y - sy));
                }
                if (fires) {
                    if (mode == Mode.C) {
                        branchConditionTrue++;
                        if (xc != x || yc != y) branchChangedTheGrid++;
                    }
                    xc = x;
                    yc = y;
                }
            }
        }
        return new int[]{xc, yc};
    }

    /** update_view_one: would become_viewable() be called for this grid? */
    static boolean becomesViewable(Mode mode, int px, int py, int x, int y) {
        if (distance(x, y, px, py) > MAX_SIGHT) return false;
        int[] check = pickCheckGrid(mode, px, py, x, y);
        return los(px, py, check[0], check[1]);
    }

    static void newMap(int w, int h) {
        width = w;
        height = h;
        losFlag = new boolean[h][w];
        projectFlag = new boolean[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                losFlag[y][x] = true;
                projectFlag[y][x] = true;
            }
    }

    static void wall(int x, int y) {
        losFlag[y][x] = false;
        projectFlag[y][x] = false;
    }

    /** The eight offsets from the player to the target that the knight branches apply to. */
    static final int[][] KNIGHT_OFFSETS = {
            {2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

    /** Check 1. */
    static int exhaustiveDecision() {
        int cases = 0;
        int differences = 0;
        for (int[] offset : KNIGHT_OFFSETS) {
            for (int bits = 0; bits < 8; bits++) {
                newMap(9, 9);
                int px = 4;
                int py = 4;
                int x = px + offset[0];
                int y = py + offset[1];
                int sx = offset[0] > 0 ? 1 : -1;
                int sy = offset[1] > 0 ? 1 : -1;
                int ax = Math.abs(offset[0]);

                int sideX = ax == 2 ? x - sx : x;
                int sideY = ax == 2 ? y : y - sy;

                losFlag[y][x] = (bits & 1) != 0;
                losFlag[y - sy][x - sx] = (bits & 2) != 0;
                losFlag[sideY][sideX] = (bits & 4) != 0;

                int[] withBranches = pickCheckGrid(Mode.C, px, py, x, y);
                int[] without = pickCheckGrid(Mode.NO_KNIGHT, px, py, x, y);
                cases++;
                if (withBranches[0] != without[0] || withBranches[1] != without[1]) differences++;
            }
        }
        System.out.println("Check 1, exhaustive decision: " + cases + " cases, " + differences
                + " where the checked grid differs");
        return differences;
    }

    /** Checks 2 and 3. */
    static long randomMaps(Mode against, int maps, long seed) {
        Random random = new Random(seed);
        long differences = 0;
        for (int n = 0; n < maps; n++) {
            newMap(15, 11);
            for (int y = 0; y < height; y++)
                for (int x = 0; x < width; x++) {
                    int roll = random.nextInt(100);
                    if (roll < 50) continue;                       // open: LOS and PROJECT
                    if (roll < 80) wall(x, y);                     // wall: neither
                    else if (roll < 90) projectFlag[y][x] = false; // LOS only
                    else losFlag[y][x] = false;                    // PROJECT only
                }
            int px = random.nextInt(width);
            int py = random.nextInt(height);
            for (int y = 0; y < height; y++)
                for (int x = 0; x < width; x++) {
                    // Off the level the loan grids may fall outside it; C asserts there, so the
                    // harness only visits grids whose loan grids exist, which is every grid.
                    boolean a = becomesViewable(Mode.C, px, py, x, y);
                    boolean b = becomesViewable(against, px, py, x, y);
                    if (a != b) differences++;
                }
        }
        return differences;
    }

    /** Check 2 and 3 report. */
    static void randomChecks() {
        int maps = 300_000;
        branchConditionTrue = 0;
        branchChangedTheGrid = 0;
        long d2 = randomMaps(Mode.NO_KNIGHT, maps, 261129L);
        System.out.println("Check 2, random maps: " + maps + " maps x 165 grids, branches in vs out: "
                + d2 + " differences; branch condition true " + branchConditionTrue
                + " times, changed the checked grid " + branchChangedTheGrid + " times");
        long d3 = randomMaps(Mode.MUTANT, maps, 261129L);
        System.out.println("Check 3, sensitivity: same maps against a broken branch: " + d3
                + " differences (must be above zero)");
    }

    /** The expected values for the test: a wall at a knight offset, every wall/open combination. */
    static void expectedValues() {
        System.out.println();
        System.out.println("Expected values for ChunkUpdateViewOneTest (player at column 12, row 5,"
                + " light radius 3, everything else open):");
        int px = 12;
        int py = 5;
        for (int[] offset : KNIGHT_OFFSETS) {
            for (int bits = 0; bits < 4; bits++) {
                boolean lWall = (bits & 1) != 0;
                boolean sWall = (bits & 2) != 0;
                newMap(25, 11);
                int x = px + offset[0];
                int y = py + offset[1];
                int sx = offset[0] > 0 ? 1 : -1;
                int sy = offset[1] > 0 ? 1 : -1;
                int ax = Math.abs(offset[0]);
                int sideX = ax == 2 ? x - sx : x;
                int sideY = ax == 2 ? y : y - sy;

                wall(x, y);
                if (lWall) wall(x - sx, y - sy);
                if (sWall) wall(sideX, sideY);

                boolean viewable = becomesViewable(Mode.C, px, py, x, y);
                System.out.println("Arguments.of(" + offset[0] + ", " + offset[1] + ", " + lWall + ", "
                        + sWall + ", " + viewable + "),");
            }
        }
    }

    public static void main(String[] args) {
        int exhaustive = exhaustiveDecision();
        randomChecks();
        expectedValues();
        if (exhaustive != 0 || branchChangedTheGrid != 0) {
            System.out.println("RESULT: a knight branch changed an outcome");
            System.exit(1);
        }
        System.out.println();
        System.out.println("RESULT: the knight branches never change which grid is traced to");
    }
}
