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

package uk.co.jackoftradesltd.middle.cave.chunkbuilders;

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.middle.cave.Chunk;
import uk.co.jackoftradesltd.middle.cave.chunkbuilders.BuilderType.CaveBuilderResult;
import uk.co.jackoftradesltd.middle.cave.enums.CaveGenerationResult;
import uk.co.jackoftradesltd.middle.player.Player;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks {@link BuilderType} against C's {@code cave_builders[]}, which {@code generate.c} builds
 * from {@code list-dun-profiles.h}. The expected names and order are read from that header, not
 * from the enum.
 */
class BuilderTypeTest {
    /**
     * The {@code DUN(name, ...)} rows of {@code list-dun-profiles.h}, in file order.
     */
    private static final List<String> C_NAMES = List.of(
            "town", "modified", "moria", "lair", "gauntlet",
            "hard centre", "labyrinth", "cavern", "classic");

    @Test
    void sameNumberOfEntriesAsC() {
        assertEquals(C_NAMES.size(), BuilderType.values().length);
    }

    @Test
    void namesAndOrderMatchC() {
        List<String> actual = Arrays.stream(BuilderType.values()).map(BuilderType::getName).toList();
        assertEquals(C_NAMES, actual);
    }

    @Test
    void namesAreUnique() {
        assertEquals(C_NAMES.size(),
                new HashSet<>(Arrays.stream(BuilderType.values()).map(BuilderType::getName).toList()).size());
    }

    @Test
    void multiWordNameKeepsItsSpace() {
        assertEquals("hard centre", BuilderType.HARD_CENTRE.getName());
    }

    /**
     * The second column of each {@code DUN(name, builder)} row names the C function, so
     * {@code DUN("hard centre", hard_centre)} is {@code hard_centre_gen} and must be held here as a
     * {@link HardCentreBuilder}. The field is read by reflection because it has no getter.
     *
     * <p>Function eachConstantHoldsTheBuilderItsDunRowNames coded on 270102, commented in full on 270102.
     */
    @Test
    void eachConstantHoldsTheBuilderItsDunRowNames() throws ReflectiveOperationException {
        List<Class<? extends CaveBuilder>> cBuilders = List.of(
                TownBuilder.class, ModifiedBuilder.class, MoriaBuilder.class, LairBuilder.class,
                GauntletBuilder.class, HardCentreBuilder.class, LabyrinthBuilder.class,
                CavernBuilder.class, ClassicBuilder.class);
        Field caveBuilder = BuilderType.class.getDeclaredField("caveBuilder");
        caveBuilder.setAccessible(true);

        for (int i = 0; i < C_NAMES.size(); i++) {
            BuilderType type = BuilderType.lookupStrict(C_NAMES.get(i));
            assertSame(cBuilders.get(i), caveBuilder.get(type).getClass(), C_NAMES.get(i));
        }
    }

    /**
     * A {@link Chunk} made without running its constructor, which would need the terrain and game
     * constant registries loaded. Only its identity is used.
     *
     * <p>Function bareChunk coded on 270102, commented in full on 270102.
     */
    private static Chunk bareChunk() throws ReflectiveOperationException {
        Field theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        return (Chunk) ((sun.misc.Unsafe) theUnsafe.get(null)).allocateInstance(Chunk.class);
    }

    /**
     * C's {@code cave_generate} calls the profile's builder as
     * {@code builder(p, height, width, &error)} and uses what comes back, so {@code build} must hand
     * on the player (null here, as building a real one needs the game data) and the two sizes in
     * that order, once, to the constant's own builder, and return its result unchanged: the chunk
     * for a level that was built, and a {@code null} chunk with the reason, C's {@code p_error}, for
     * a failed attempt. The real builders are stubs, so each constant's builder is swapped for a
     * recording one and put back afterwards.
     *
     * <p>Function buildHandsItsArgumentsAndResultStraightThrough coded on 270102, commented in full on 270102.
     */
    @Test
    void buildHandsItsArgumentsAndResultStraightThrough() throws ReflectiveOperationException {
        Field caveBuilder = BuilderType.class.getDeclaredField("caveBuilder");
        caveBuilder.setAccessible(true);
        CaveBuilderResult built = new CaveBuilderResult(bareChunk(), CaveGenerationResult.SUCCESS);
        CaveBuilderResult failed = new CaveBuilderResult(null, CaveGenerationResult.CANNOT_PLACE_PLAYER);

        for (BuilderType type : BuilderType.values()) {
            Object original = caveBuilder.get(type);
            List<Object> seen = new ArrayList<>();
            CaveBuilderResult[] result = new CaveBuilderResult[1];
            CaveBuilder recorder = (Player player, int minHeight, int minWidth) -> {
                seen.add(player);
                seen.add(minHeight);
                seen.add(minWidth);
                return result[0];
            };
            try {
                caveBuilder.set(type, recorder);

                result[0] = built;
                assertSame(built, type.build(null, 22, 66), type.getName());
                assertEquals(Arrays.asList(null, 22, 66), seen, type.getName());

                result[0] = failed;
                CaveBuilderResult handedOn = type.build(null, 22, 66);
                assertNull(handedOn.chunk(), type.getName());
                assertEquals(CaveGenerationResult.CANNOT_PLACE_PLAYER, handedOn.result(), type.getName());
            } finally {
                caveBuilder.set(type, original);
            }
        }
    }

    @Test
    void lookupStrictFindsEveryCNameAtItsCIndex() {
        for (int i = 0; i < C_NAMES.size(); i++) {
            assertEquals(BuilderType.values()[i], BuilderType.lookupStrict(C_NAMES.get(i)), C_NAMES.get(i));
        }
    }

    @Test
    void lookupStrictKeepsTheSpaceInHardCentre() {
        assertEquals(BuilderType.HARD_CENTRE, BuilderType.lookupStrict("hard centre"));
    }

    @Test
    void lookupStrictIsAMissForAnythingStreqWouldRefuse() {
        for (String bad : List.of("Town", "TOWN", "hard_centre", "hard  centre", "hard centre ", " town",
                "", "vault", "cave", "classic\n", "moria\t")) {
            assertNull(BuilderType.lookupStrict(bad), "[" + bad + "]");
        }
    }

    @Test
    void lookupStrictOfNullIsAMiss() {
        assertNull(BuilderType.lookupStrict(null));
    }

    @Test
    void lookupStrictNeverMatchesTheEnumConstantName() {
        assertNull(BuilderType.lookupStrict("HARD_CENTRE"));
        assertNull(BuilderType.lookupStrict("MODIFIED"));
    }
}
