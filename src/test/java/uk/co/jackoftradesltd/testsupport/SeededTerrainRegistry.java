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

package uk.co.jackoftradesltd.testsupport;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.Feature;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.game.globals.registry.TerrainRegistry;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;

import java.util.List;

/**
 * A JUnit extension that makes a test class load the terrain features before it builds a
 * {@link uk.co.jackoftradesltd.middle.cave.Chunk}, which is the order the running game keeps.
 *
 * <p><b>The order it echoes.</b> {@code GameEngine.loadGameConstants} reads {@code terrain.txt}
 * inside {@code GameConstants.init(Core)} and only afterwards builds the stub level, so no
 * {@code Chunk} exists in the game until the {@link TerrainRegistry} holds the {@code FEAT_NONE}
 * feature. In C a square is zero-filled, which makes its {@code feat} index 0, {@code FEAT_NONE},
 * and {@code f_info} is already loaded by the time {@code cave_new()} runs. {@code GameEngineLoadTest}
 * pins that order in the real load; this extension gives each test that builds a chunk by hand the
 * same starting point.
 *
 * <p><b>What it seeds.</b> One feature, the {@code code:NONE} record of {@code terrain.txt}: name
 * "unknown grid", priority 2, a blank white glyph, no flags. It is seeded only if the registry has
 * never been loaded, so when the whole suite runs and a reader has already loaded the real file,
 * that is left in place. A list this extension seeded is set back to {@code null} afterwards, so
 * the next class does not find a stub. A test that swaps the list in its own {@code @BeforeEach}
 * and restores it in its own {@code @AfterEach} composes with this: the extension's callbacks wrap
 * those.
 *
 * <p>Use it as {@code @ExtendWith(SeededTerrainRegistry.class)} on the test class. It sits beside
 * {@link SeededPlayerRegistry}, which does the same for the player registries.
 *
 * <p>Class SeededTerrainRegistry coded on 261201, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
public class SeededTerrainRegistry implements BeforeAllCallback, AfterAllCallback {

    /**
     * Whether this extension seeded the feature list and so is responsible for clearing it.
     */
    private boolean seeded;

    /**
     * The {@code FEAT_NONE} record as {@code terrain.txt} gives it: {@code name:unknown grid},
     * {@code graphics: :w} and {@code priority:2}, with no flags, messages or mimic.
     *
     * @return a fresh feature for the unknown grid
     */
    public static Feature unknownGrid() {
        return new Feature(TerrainFlags.FEAT_NONE, "unknown grid", "", null, 2, 0,
                new Flag<>(TerrainFeatureFlags.class),
                new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE),
                "", "", "", "", "", "", "", MonsterRaceFlag.RF_NONE);
    }

    /**
     * Seeds the registry with {@link #unknownGrid()} if no feature list has been loaded.
     * {@code getFeatures()} throws {@code NullPointerException} for a list that was never set,
     * which is read here as "nothing loaded".
     *
     * @param context the extension context; a {@code @Nested} class is skipped
     */
    @Override
    public void beforeAll(ExtensionContext context) {
        if (isNested(context)) return;
        try {
            TerrainRegistry.getFeatures();
        } catch (NullPointerException e) {
            TerrainRegistry.setFeatures(List.of(unknownGrid()));
            seeded = true;
        }
    }

    /**
     * Whether the container is a {@code @Nested} class. JUnit calls the before-all and after-all
     * callbacks of an extension registered on the outer class for each nested class too; acting on
     * them would clear the list after the first nested class and seed a new one over whatever the
     * outer class installed in its own {@code @BeforeAll}.
     */
    private static boolean isNested(ExtensionContext context) {
        return context.getRequiredTestClass().getEnclosingClass() != null;
    }

    /**
     * Clears the list if this extension seeded it.
     *
     * @param context the extension context; a {@code @Nested} class is skipped
     */
    @Override
    public void afterAll(ExtensionContext context) {
        if (isNested(context)) return;
        if (seeded) {
            TerrainRegistry.setFeatures(null);
            seeded = false;
        }
    }
}
