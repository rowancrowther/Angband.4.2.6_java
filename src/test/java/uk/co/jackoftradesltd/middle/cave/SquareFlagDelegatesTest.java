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
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the one-line {@link Square} predicates that each ask one flag and nothing else:
 * {@link Square#hasGoldVein}, {@link Square#isTrappable}, {@link Square#isObjectHolding},
 * {@link Square#isUpStairs}, {@link Square#isDownStairs} and {@link Square#isRoom}.
 *
 * <p><b>What can go wrong with a one-line method is the flag it names.</b> Each of these is
 * {@code tf_has(flags, TF_X)} or {@code sqinfo_has(info, SQUARE_X)} in {@code cave-square.c}, and the
 * neighbouring flags are easy to swap: {@code TF_TRAP} against {@code TF_OBJECT}, {@code TF_UPSTAIR}
 * against {@code TF_DOWNSTAIR}, {@code TF_GOLD} against the vein flags it usually travels with. So
 * each predicate is asked of a terrain carrying only its own flag, and of terrain carrying only the
 * flag next to it, and has to say yes to the first and no to the second.
 *
 * <p>The terrain is built directly with the flags given and nothing else, so the answers cannot come
 * from anything but the flag under test.
 *
 * <p>Class SquareFlagDelegatesTest coded on 261201, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
class SquareFlagDelegatesTest {

    /**
     * A square whose terrain carries exactly the given flags.
     *
     * @param flags the terrain flags the feature carries
     * @return the constructed square
     */
    private static Square square(TerrainFeatureFlags... flags) {
        Flag<TerrainFeatureFlags> set = new Flag<>(TerrainFeatureFlags.class);
        for (TerrainFeatureFlags flag : flags) {
            set.on(flag);
        }
        Feature feature = new Feature(null, "test", "", null, 0, 0, set, null, "", "", "", "", "", "", "",
                MonsterRaceFlag.RF_NONE);
        return new Square(feature, 0, 0);
    }

    /**
     * C's {@code square_hasgoldvein} is {@code TF_GOLD}. The flag marks treasure on both magma and
     * quartz, and a vein without it is just a vein, so the bare vein flags answer false and the
     * treasure flag answers true whichever vein it rides on.
     */
    @Test
    @DisplayName("hasGoldVein reads TF_GOLD and not the vein flags")
    void goldVein() {
        assertAll(
                () -> assertTrue(square(TerrainFeatureFlags.TF_GOLD).hasGoldVein()),
                () -> assertTrue(square(TerrainFeatureFlags.TF_WALL, TerrainFeatureFlags.TF_ROCK,
                        TerrainFeatureFlags.TF_GOLD, TerrainFeatureFlags.TF_MAGMA).hasGoldVein()),
                () -> assertTrue(square(TerrainFeatureFlags.TF_WALL, TerrainFeatureFlags.TF_ROCK,
                        TerrainFeatureFlags.TF_GOLD, TerrainFeatureFlags.TF_QUARTZ).hasGoldVein()),
                () -> assertFalse(square(TerrainFeatureFlags.TF_WALL, TerrainFeatureFlags.TF_ROCK,
                        TerrainFeatureFlags.TF_MAGMA).hasGoldVein()),
                () -> assertFalse(square(TerrainFeatureFlags.TF_WALL, TerrainFeatureFlags.TF_ROCK,
                        TerrainFeatureFlags.TF_QUARTZ).hasGoldVein()),
                () -> assertFalse(square(TerrainFeatureFlags.TF_FLOOR).hasGoldVein()));
    }

    /**
     * C's {@code square_istrappable} is {@code feat_is_trap_holding}, {@code TF_TRAP}, and
     * {@code square_isobjectholding} is {@code feat_is_object_holding}, {@code TF_OBJECT}. They are
     * different questions that a floor usually answers together, so each is asked of terrain that
     * has only the other's flag.
     */
    @Test
    @DisplayName("trap-holding and object-holding are different flags")
    void trapAndObjectHolding() {
        Square trapOnly = square(TerrainFeatureFlags.TF_TRAP);
        Square objectOnly = square(TerrainFeatureFlags.TF_OBJECT);
        Square neither = square(TerrainFeatureFlags.TF_FLOOR);
        assertAll(
                () -> assertTrue(trapOnly.isTrappable()),
                () -> assertFalse(trapOnly.isObjectHolding()),
                () -> assertTrue(objectOnly.isObjectHolding()),
                () -> assertFalse(objectOnly.isTrappable()),
                () -> assertFalse(neither.isTrappable()),
                () -> assertFalse(neither.isObjectHolding()));
    }

    /**
     * C's {@code square_isupstairs} is {@code TF_UPSTAIR} and {@code square_isdownstairs} is
     * {@code TF_DOWNSTAIR}. A staircase has one direction, so terrain with only one of the two
     * flags must answer yes to its own predicate and no to the other.
     */
    @Test
    @DisplayName("up-stairs and down-stairs are different flags")
    void stairDirection() {
        Square up = square(TerrainFeatureFlags.TF_STAIR, TerrainFeatureFlags.TF_UPSTAIR);
        Square down = square(TerrainFeatureFlags.TF_STAIR, TerrainFeatureFlags.TF_DOWNSTAIR);
        Square plain = square(TerrainFeatureFlags.TF_FLOOR);
        assertAll(
                () -> assertTrue(up.isUpStairs()),
                () -> assertFalse(up.isDownStairs()),
                () -> assertTrue(down.isDownStairs()),
                () -> assertFalse(down.isUpStairs()),
                () -> assertFalse(plain.isUpStairs()),
                () -> assertFalse(plain.isDownStairs()));
    }

    /**
     * C's {@code square_isroom} is {@code SQUARE_ROOM}. With every other info flag set it must
     * still answer false, which is the case that catches the predicate reading a neighbouring flag;
     * with the room flag set it answers true, and false again once it is cleared.
     */
    @Test
    @DisplayName("isRoom reads SQUARE_ROOM and no other info flag")
    void room() {
        Square s = square();
        for (SquareEnum flag : SquareEnum.values()) {
            if (flag != SquareEnum.SQUARE_ROOM) {
                s.sqInfoOn(flag);
            }
        }
        assertFalse(s.isRoom(), "every flag but SQUARE_ROOM is set");

        s.sqInfoOn(SquareEnum.SQUARE_ROOM);
        assertTrue(s.isRoom());

        s.sqInfoOff(SquareEnum.SQUARE_ROOM);
        assertFalse(s.isRoom());
    }
}
