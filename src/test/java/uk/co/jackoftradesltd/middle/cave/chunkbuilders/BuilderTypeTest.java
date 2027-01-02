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

    /**
     * One row for each different string a builder in {@code gen-cave.c} writes to {@code p_error},
     * plus {@code lair_gen}'s exit that writes none. Every one goes with a {@code NULL} chunk, and
     * together with success they are all the ways an attempt can end.
     *
     * <p>Function aFailedAttemptCarriesEachCReasonWithNoChunk coded on 270102, commented in full on 270102.
     */
    @Test
    void aFailedAttemptCarriesEachCReasonWithNoChunk() {
        List<CaveGenerationResult> cReasons = List.of(
                CaveGenerationResult.NO_PERSISTENT_LABYRINTH,             // labyrinth_gen
                CaveGenerationResult.LABYRINTH_NOT_CREATED,
                CaveGenerationResult.CANNOT_PLACE_PLAYER,
                CaveGenerationResult.CAVERN_NOT_CREATED,                  // cavern_gen
                CaveGenerationResult.MODIFIED_NOT_CREATED,                // modified_gen
                CaveGenerationResult.MORIA_NOT_CREATED,                   // moria_gen
                CaveGenerationResult.NO_PERSISTENT_HARD_CENTRE,           // hard_centre_gen
                CaveGenerationResult.NO_VAULT_ENTRANCE,
                CaveGenerationResult.VAULT_ENTRANCE_SELECTION_FAILED,
                CaveGenerationResult.SURROUNDING_CAVERNS_NOT_CREATED,
                CaveGenerationResult.NO_PERSISTENT_GAUNTLET,              // gauntlet_gen
                CaveGenerationResult.GAUNTLET_LABYRINTH_NOT_GENERATED,
                CaveGenerationResult.LEFT_CAVERN_NOT_GENERATED,
                CaveGenerationResult.RIGHT_CAVERN_NOT_GENERATED,
                CaveGenerationResult.CANNOT_OPEN_LABYRINTH_ENTRANCE,
                CaveGenerationResult.NO_REASON_GIVEN);                    // lair_gen

        for (CaveGenerationResult reason : cReasons) {
            CaveBuilderResult failed = new CaveBuilderResult(null, reason);
            assertNull(failed.chunk(), reason.name());
            assertSame(reason, failed.result(), reason.name());
        }

        HashSet<CaveGenerationResult> every = new HashSet<>(cReasons);
        every.add(CaveGenerationResult.SUCCESS);
        assertEquals(every, new HashSet<>(Arrays.asList(CaveGenerationResult.values())));
    }

    /**
     * A built level comes back as the chunk itself, with {@code SUCCESS} standing for C's unset
     * {@code p_error}.
     *
     * <p>Function aBuiltLevelKeepsItsChunk coded on 270102, commented in full on 270102.
     */
    @Test
    void aBuiltLevelKeepsItsChunk() throws ReflectiveOperationException {
        Chunk chunk = bareChunk();
        CaveBuilderResult built = new CaveBuilderResult(chunk, CaveGenerationResult.SUCCESS);

        assertSame(chunk, built.chunk());
        assertSame(CaveGenerationResult.SUCCESS, built.result());
    }

    /**
     * C's {@code cave_generate} reads the chunk and the reason separately, and would throw away a
     * built chunk that came with a reason. The record must therefore be able to hold that pair
     * and hand both halves on, without rejecting it or correcting either.
     *
     * <p>Function theRecordDoesNotCheckThatChunkAndReasonAgree coded on 270102, commented in full on 270102.
     */
    @Test
    void theRecordDoesNotCheckThatChunkAndReasonAgree() throws ReflectiveOperationException {
        Chunk chunk = bareChunk();
        CaveBuilderResult odd = new CaveBuilderResult(chunk, CaveGenerationResult.CANNOT_PLACE_PLAYER);

        assertSame(chunk, odd.chunk());
        assertSame(CaveGenerationResult.CANNOT_PLACE_PLAYER, odd.result());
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
