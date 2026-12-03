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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the {@code feat != null} guard on the {@link Square} predicates that read the terrain, and
 * the predicates built on them.
 *
 * <p><b>C has nothing to test here.</b> {@code square->feat} is an index into {@code f_info[]}, so
 * every grid has terrain, and {@code cave-square.c} never asks whether it has. The port holds the
 * {@link Feature} itself and {@code new Square(null, ...)} is legal, so each predicate has to decide
 * what a square with no terrain answers. The class Javadoc of {@link Square} says it answers false
 * and does not throw; this class pins that for each predicate.
 *
 * <p>Each row pairs a predicate with the terrain flags that make it true, and is asked three
 * things. A square with no feature answers false. A square whose terrain carries the flags answers
 * true, which is the control: without it a guard that was {@code return false;} would pass. A square
 * whose terrain carries no flags answers false, so the true answer is the flags' doing.
 *
 * <p>{@link Square#isMineral} has a test of its own, since that is the guard written as
 * {@code feat != null && (a || b || c)} and the one that needs its brackets: without them, a null
 * feature makes the {@code &&} false and the {@code ||} arms run on it.
 *
 * <p>Class SquareNullFeatureTest coded on 261201, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
class SquareNullFeatureTest {

    /**
     * A predicate on a square and the terrain flags that make it answer true.
     *
     * @param name  the predicate's name, for the failure message
     * @param ask   the predicate
     * @param flags the terrain flags that make it true, and nothing else
     */
    private record Row(String name, Predicate<Square> ask, TerrainFeatureFlags... flags) {
    }

    /**
     * Every {@link Square} predicate that reads the terrain directly, with the flags C's definition
     * tests. The expected flags come from {@code cave-square.c}, not from the Java.
     */
    private static final List<Row> ROWS = List.of(
            new Row("isFloor", Square::isFloor, TerrainFeatureFlags.TF_FLOOR),
            new Row("isTrappable", Square::isTrappable, TerrainFeatureFlags.TF_TRAP),
            new Row("isObjectHolding", Square::isObjectHolding, TerrainFeatureFlags.TF_OBJECT),
            new Row("isRock", Square::isRock, TerrainFeatureFlags.TF_GRANITE),
            new Row("featSeemsLikeWall", Square::featSeemsLikeWall, TerrainFeatureFlags.TF_ROCK),
            new Row("isInteresting", Square::isInteresting, TerrainFeatureFlags.TF_INTERESTING),
            new Row("isGranite", Square::isGranite, TerrainFeatureFlags.TF_GRANITE),
            new Row("isPerm", Square::isPerm, TerrainFeatureFlags.TF_PERMANENT, TerrainFeatureFlags.TF_ROCK),
            new Row("isMagma", Square::isMagma, TerrainFeatureFlags.TF_MAGMA),
            new Row("isQuartz", Square::isQuartz, TerrainFeatureFlags.TF_QUARTZ),
            new Row("isMineral", Square::isMineral, TerrainFeatureFlags.TF_MAGMA),
            new Row("hasGoldVein", Square::hasGoldVein, TerrainFeatureFlags.TF_GOLD),
            new Row("isRubble", Square::isRubble, TerrainFeatureFlags.TF_ROCK),
            new Row("isSecretDoor", Square::isSecretDoor, TerrainFeatureFlags.TF_DOOR_ANY,
                    TerrainFeatureFlags.TF_ROCK),
            new Row("isOpenDoor", Square::isOpenDoor, TerrainFeatureFlags.TF_CLOSABLE),
            new Row("isClosedDoor", Square::isClosedDoor, TerrainFeatureFlags.TF_DOOR_CLOSED),
            new Row("isBrokenDoor", Square::isBrokenDoor, TerrainFeatureFlags.TF_DOOR_ANY,
                    TerrainFeatureFlags.TF_PASSABLE),
            new Row("isDoor", Square::isDoor, TerrainFeatureFlags.TF_DOOR_ANY),
            new Row("isStairs", Square::isStairs, TerrainFeatureFlags.TF_STAIR),
            new Row("isUpStairs", Square::isUpStairs, TerrainFeatureFlags.TF_UPSTAIR),
            new Row("isDownStairs", Square::isDownStairs, TerrainFeatureFlags.TF_DOWNSTAIR),
            new Row("isShop", Square::isShop, TerrainFeatureFlags.TF_SHOP),
            new Row("featIsMonsterWalkable", Square::featIsMonsterWalkable, TerrainFeatureFlags.TF_PASSABLE),
            new Row("featIsPassable", Square::featIsPassable, TerrainFeatureFlags.TF_PASSABLE),
            new Row("featIsProjectable", Square::featIsProjectable, TerrainFeatureFlags.TF_PROJECT),
            new Row("featAllowsLOS", Square::featAllowsLOS, TerrainFeatureFlags.TF_LOS),
            new Row("featIsWall", Square::featIsWall, TerrainFeatureFlags.TF_WALL),
            new Row("featIsBright", Square::featIsBright, TerrainFeatureFlags.TF_BRIGHT),
            new Row("featIsFiery", Square::featIsFiery, TerrainFeatureFlags.TF_FIERY),
            new Row("featIsNoFlow", Square::featIsNoFlow, TerrainFeatureFlags.TF_NO_FLOW),
            new Row("featIsNoScent", Square::featIsNoScent, TerrainFeatureFlags.TF_NO_SCENT),
            new Row("isDamaging", Square::isDamaging, TerrainFeatureFlags.TF_FIERY));

    /**
     * A square whose terrain carries exactly the given flags.
     *
     * @param flags the terrain flags the feature carries
     * @return the constructed square
     */
    private static Square withFlags(TerrainFeatureFlags... flags) {
        Flag<TerrainFeatureFlags> set = new Flag<>(TerrainFeatureFlags.class);
        for (TerrainFeatureFlags flag : flags) {
            set.on(flag);
        }
        Feature feature = new Feature(null, "test", "", null, 0, 0, set, null, "", "", "", "", "", "", "",
                MonsterRaceFlag.RF_NONE);
        return new Square(feature, 0, 0);
    }

    /**
     * Asks a predicate and fails with its name if it throws, so a guard that is missing names itself
     * in the report instead of showing a bare {@code NullPointerException}.
     *
     * @param row    the predicate
     * @param square the square to ask it of
     * @return the answer
     */
    private static boolean answer(Row row, Square square) {
        try {
            return row.ask().test(square);
        } catch (RuntimeException e) {
            return fail(row.name() + " threw " + e);
        }
    }

    /**
     * A square with no terrain answers false to every predicate that reads the terrain.
     */
    @Test
    @DisplayName("a square with no feature answers false, and does not throw")
    void noFeatureAnswersFalse() {
        Square bare = new Square(null, 0, 0);
        List<Executable> checks = new ArrayList<>();
        for (Row row : ROWS) {
            checks.add(() -> assertFalse(answer(row, bare), row.name()));
        }
        assertAll(checks);
    }

    /**
     * The control: with the terrain flags C tests, each predicate answers true. This is what stops
     * the guard being a constant false.
     */
    @Test
    @DisplayName("terrain carrying the flag C tests answers true")
    void flaggedTerrainAnswersTrue() {
        List<Executable> checks = new ArrayList<>();
        for (Row row : ROWS) {
            checks.add(() -> assertTrue(answer(row, withFlags(row.flags())), row.name()));
        }
        assertAll(checks);
    }

    /**
     * Terrain with no flags answers false, so the true answers above are the flags' doing and not a
     * predicate that is true for any terrain.
     */
    @Test
    @DisplayName("terrain with no flags answers false")
    void bareTerrainAnswersFalse() {
        List<Executable> checks = new ArrayList<>();
        for (Row row : ROWS) {
            checks.add(() -> assertFalse(answer(row, withFlags()), row.name()));
        }
        assertAll(checks);
    }

    /**
     * C's {@code square_ismineral} is {@code square_isrock || square_ismagma || square_isquartz}.
     * Each of the three alone makes it true, plain floor does not, and a square with no terrain is
     * false rather than a throw.
     */
    @Test
    @DisplayName("isMineral is any of granite, magma or quartz, and false with no feature")
    void mineralIsAnyOfThree() {
        assertAll(
                () -> assertTrue(withFlags(TerrainFeatureFlags.TF_GRANITE).isMineral()),
                () -> assertTrue(withFlags(TerrainFeatureFlags.TF_MAGMA).isMineral()),
                () -> assertTrue(withFlags(TerrainFeatureFlags.TF_QUARTZ).isMineral()),
                () -> assertFalse(withFlags(TerrainFeatureFlags.TF_FLOOR).isMineral()),
                () -> assertFalse(new Square(null, 0, 0).isMineral()));
    }

    /**
     * The predicates built on the guarded ones inherit the answer: a square with no terrain is not
     * open, empty, arrivable, a lock or an unlock, and cannot take an item.
     */
    @Test
    @DisplayName("the behaviour predicates built on them answer false for no feature")
    void derivedPredicatesAnswerFalse() {
        Square bare = new Square(null, 0, 0);
        assertAll(
                () -> assertFalse(bare.isOpen()),
                () -> assertFalse(bare.isEmpty()),
                () -> assertFalse(bare.isArrivable()),
                () -> assertFalse(bare.isLockedDoor()),
                () -> assertFalse(bare.isUnlockedDoor()),
                () -> assertFalse(bare.canPutItem()),
                () -> assertFalse(bare.allowsFeel()));
    }
}
