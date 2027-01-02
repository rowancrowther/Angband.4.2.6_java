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

package uk.co.jackoftradesltd.middle.cave.enums;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for {@link CaveGenerationResult}, which stands in for the strings the level builders of
 * {@code gen-cave.c} write through {@code p_error}.
 *
 * <p>Expected values come from the C source: every different string any builder assigns to
 * {@code *p_error}, plus one constant each for a built chunk and for {@code lair_gen}'s failure with
 * no string.
 */
class CaveGenerationResultTest {

    /** Each different {@code *p_error} string in {@code gen-cave.c}, and the constant for it. */
    private static final Map<String, CaveGenerationResult> C_REASONS = Map.ofEntries(
            Map.entry("could not place player", CaveGenerationResult.CANNOT_PLACE_PLAYER),
            Map.entry("no labyrinth levels in persistent dungeons",
                    CaveGenerationResult.NO_PERSISTENT_LABYRINTH),
            Map.entry("labyrinth chunk could not be created",
                    CaveGenerationResult.LABYRINTH_NOT_CREATED),
            Map.entry("cavern chunk could not be created", CaveGenerationResult.CAVERN_NOT_CREATED),
            Map.entry("modified chunk could not be created",
                    CaveGenerationResult.MODIFIED_NOT_CREATED),
            Map.entry("moria chunk could not be created", CaveGenerationResult.MORIA_NOT_CREATED),
            Map.entry("no hard centre levels in persistent dungeons",
                    CaveGenerationResult.NO_PERSISTENT_HARD_CENTRE),
            Map.entry("no SQUARE_WALL_OUTER grid for an entrance to the centre vault",
                    CaveGenerationResult.NO_VAULT_ENTRANCE),
            Map.entry("random selection of entrance to the centre vault failed",
                    CaveGenerationResult.VAULT_ENTRANCE_SELECTION_FAILED),
            Map.entry("could not create one or more of the surrounding caverns",
                    CaveGenerationResult.SURROUNDING_CAVERNS_NOT_CREATED),
            Map.entry("no gauntlet levels in persistent dungeons",
                    CaveGenerationResult.NO_PERSISTENT_GAUNTLET),
            Map.entry("labyrinth chunk could not be generated",
                    CaveGenerationResult.GAUNTLET_LABYRINTH_NOT_GENERATED),
            Map.entry("left cavern chunk could not be generated",
                    CaveGenerationResult.LEFT_CAVERN_NOT_GENERATED),
            Map.entry("right cavern chunk could not be generated",
                    CaveGenerationResult.RIGHT_CAVERN_NOT_GENERATED),
            Map.entry("could not open entrance to the labyrinth",
                    CaveGenerationResult.CANNOT_OPEN_LABYRINTH_ENTRANCE));

    @Test
    void eachCStringHasItsOwnConstant() {
        assertEquals(15, C_REASONS.size());
        assertEquals(C_REASONS.size(), EnumSet.copyOf(C_REASONS.values()).size());
    }

    @Test
    void onlySuccessAndNoReasonGivenHaveNoCString() {
        EnumSet<CaveGenerationResult> withoutString = EnumSet.allOf(CaveGenerationResult.class);
        withoutString.removeAll(C_REASONS.values());

        assertEquals(EnumSet.of(CaveGenerationResult.NO_REASON_GIVEN, CaveGenerationResult.SUCCESS),
                withoutString);
    }
}
