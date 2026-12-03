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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.DirectionEnum;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.game.globals.registry.TerrainRegistry;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.objects.Artifact;
import uk.co.jackoftradesltd.middle.objects.Curse;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Pins the {@code Chunk} grid predicates that combine more than one test, one truth table each:
 * <ul>
 *   <li>terrain and occupant: {@code squareIsOpen}, {@code squareAllowsFeel};
 *   <li>the trap-kind lookups: {@code squareIsWarded}, {@code squareIsDecoyed},
 *       {@code squareIsWebbed}, {@code squareIsLockedDoor}, {@code squareIsUnlockedDoor};
 *   <li>placement: {@code squareIsArrivable}, {@code squareCanPutItem}, {@code squareIsEmpty},
 *       {@code squareIsWebbable}, {@code squareAllowsSummoning}, {@code squareChangeable};
 *   <li>terrain classes: {@code squareIsDiggable}, {@code squareIsStrongWall};
 *   <li>neighbourhood: {@code squareDTrapEdge}, {@code squareSuitsStairsWell},
 *       {@code squareSuitsStairsOK};
 *   <li>the player's memory: {@code squareIsKnownPassable}.
 * </ul>
 * They are mostly {@code private}, so each call goes through {@link ChunkPrivateCalls}.
 *
 * <p>The grids are described by their terrain flags, using the flag sets {@code terrain.txt} gives
 * the real features (granite is {@code WALL | ROCK | GRANITE}, the permanent wall is
 * {@code WALL | ROCK | PERMANENT}, a shop is {@code PERMANENT} without {@code ROCK}, and so on), so
 * a row means what it says. The expected answers were worked out from the C functions in
 * {@code cave-square.c} and {@code trap.c}, not from the Java.
 *
 * <p>The rows aimed at quirks rather than the happy path:
 * <ul>
 *   <li>The trap-kind lookups, the player-trap test and {@code squareCanPutItem} are all gated on
 *       the {@code SQUARE_TRAP} marker, so a trap on the list without the marker is invisible to
 *       them. {@code squareIsWebbable} is the exception: it tests the trap list itself.
 *   <li>The player counts as an occupant, so a grid holding the player is not open.
 *   <li>A secret door has {@code GRANITE} but is not {@code isRock}, so it is diggable but not a
 *       strong wall; shops and stairs carry {@code PERMANENT} without {@code ROCK}, so they are
 *       not permanent walls but are still refused by {@code squareChangeable}.
 *   <li>{@code squareDTrapEdge} ignores a neighbour that is on the border of the level, and
 *       ignores the diagonals.
 *   <li>{@code squareIsKnownPassable} reads the player's <em>remembered</em> terrain, so the rows set the
 *       live and remembered features to opposite answers.
 * </ul>
 *
 * <p>A grid off the level answers {@code false} to every one of them, where C would assert.
 *
 * <p>Test class ChunkCompoundPredicatesTest coded on 261126.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class ChunkCompoundPredicatesTest {

    /**
     * The chunk's width, in grids. Different from {@link #HEIGHT} so a transposed index shows.
     */
    private static final int WIDTH = 9;

    /**
     * The chunk's height, in grids.
     */
    private static final int HEIGHT = 6;

    /**
     * The grid the scenes are laid on, with room all round it.
     */
    private static final Loc GRID = Loc.row(2).col(6);

    /**
     * A grid off the level.
     */
    private static final Loc OFF = Loc.row(HEIGHT + 3).col(WIDTH + 3);

    /**
     * The level under test.
     */
    private Chunk level;

    /**
     * The player the level belongs to.
     */
    private Player player;

    /**
     * The trap registry before this test replaced it.
     */
    private List<TrapKind> savedRegistry;

    /**
     * The fixture trap kinds by description, as the registry holds them.
     */
    private Map<String, TrapKind> kinds;

    // ---------------------------------------------------------------------------------------
    // Terrain presets: the flag sets terrain.txt gives the real features.
    // ---------------------------------------------------------------------------------------

    private static Set<TerrainFeatureFlags> flags(TerrainFeatureFlags... on) {
        Set<TerrainFeatureFlags> set = EnumSet.noneOf(TerrainFeatureFlags.class);
        set.addAll(List.of(on));
        return set;
    }

    private static final Set<TerrainFeatureFlags> FLOOR = flags(TerrainFeatureFlags.TF_FLOOR,
            TerrainFeatureFlags.TF_LOS, TerrainFeatureFlags.TF_PROJECT, TerrainFeatureFlags.TF_PASSABLE,
            TerrainFeatureFlags.TF_OBJECT);
    private static final Set<TerrainFeatureFlags> GRANITE = flags(TerrainFeatureFlags.TF_WALL,
            TerrainFeatureFlags.TF_ROCK, TerrainFeatureFlags.TF_GRANITE);
    private static final Set<TerrainFeatureFlags> MAGMA = flags(TerrainFeatureFlags.TF_WALL,
            TerrainFeatureFlags.TF_ROCK, TerrainFeatureFlags.TF_MAGMA);
    private static final Set<TerrainFeatureFlags> QUARTZ = flags(TerrainFeatureFlags.TF_WALL,
            TerrainFeatureFlags.TF_ROCK, TerrainFeatureFlags.TF_QUARTZ);
    private static final Set<TerrainFeatureFlags> PERMANENT = flags(TerrainFeatureFlags.TF_WALL,
            TerrainFeatureFlags.TF_ROCK, TerrainFeatureFlags.TF_PERMANENT);
    private static final Set<TerrainFeatureFlags> RUBBLE = flags(TerrainFeatureFlags.TF_ROCK);
    private static final Set<TerrainFeatureFlags> SECRET_DOOR = flags(TerrainFeatureFlags.TF_WALL,
            TerrainFeatureFlags.TF_ROCK, TerrainFeatureFlags.TF_DOOR_ANY, TerrainFeatureFlags.TF_GRANITE);
    private static final Set<TerrainFeatureFlags> CLOSED_DOOR = flags(TerrainFeatureFlags.TF_DOOR_ANY,
            TerrainFeatureFlags.TF_DOOR_CLOSED);
    private static final Set<TerrainFeatureFlags> OPEN_DOOR = flags(TerrainFeatureFlags.TF_DOOR_ANY,
            TerrainFeatureFlags.TF_CLOSABLE, TerrainFeatureFlags.TF_PASSABLE, TerrainFeatureFlags.TF_LOS,
            TerrainFeatureFlags.TF_PROJECT);
    private static final Set<TerrainFeatureFlags> STAIRS = flags(TerrainFeatureFlags.TF_LOS,
            TerrainFeatureFlags.TF_PROJECT, TerrainFeatureFlags.TF_PASSABLE, TerrainFeatureFlags.TF_PERMANENT,
            TerrainFeatureFlags.TF_STAIR, TerrainFeatureFlags.TF_UPSTAIR);
    private static final Set<TerrainFeatureFlags> SHOP = flags(TerrainFeatureFlags.TF_SHOP,
            TerrainFeatureFlags.TF_LOS, TerrainFeatureFlags.TF_PROJECT, TerrainFeatureFlags.TF_PASSABLE,
            TerrainFeatureFlags.TF_PERMANENT);
    private static final Set<TerrainFeatureFlags> LAVA = flags(TerrainFeatureFlags.TF_LOS,
            TerrainFeatureFlags.TF_PROJECT, TerrainFeatureFlags.TF_FIERY, TerrainFeatureFlags.TF_PASSABLE);

    // ---------------------------------------------------------------------------------------
    // A grid's contents.
    // ---------------------------------------------------------------------------------------

    /**
     * One trap on a grid.
     *
     * @param kind  the description of the trap kind, as the registry holds it
     * @param power the trap's power, used by the door lock
     * @param flags the trap flags to carry
     */
    private record TrapSpec(String kind, int power, List<TrapEnum> flags) {
    }

    /**
     * Everything the predicates read about one grid: its terrain, its occupant, its traps and
     * whether the marker is on, and what is lying on it.
     *
     * @param terrain   the terrain flags of the feature
     * @param mon       the occupant: 0 empty, above 0 a monster, below 0 the player
     * @param traps     the traps, in list order
     * @param markerOff true to leave {@code SQUARE_TRAP} off even with traps on the list
     * @param items     how many ordinary objects lie on the grid
     * @param artifacts how many artefact objects lie on the grid
     */
    private record Scene(Set<TerrainFeatureFlags> terrain, int mon, List<TrapSpec> traps,
                         boolean markerOff, int items, int artifacts) {

        static Scene of(Set<TerrainFeatureFlags> terrain) {
            return new Scene(terrain, 0, List.of(), false, 0, 0);
        }

        Scene mon(int index) {
            return new Scene(terrain, index, traps, markerOff, items, artifacts);
        }

        Scene trap(String kind, int power, TrapEnum... flags) {
            List<TrapSpec> more = new ArrayList<>(traps);
            more.add(new TrapSpec(kind, power, List.of(flags)));
            return new Scene(terrain, mon, more, markerOff, items, artifacts);
        }

        Scene trap(String kind, TrapEnum... flags) {
            return trap(kind, 0, flags);
        }

        Scene noMarker() {
            return new Scene(terrain, mon, traps, true, items, artifacts);
        }

        Scene item() {
            return new Scene(terrain, mon, traps, markerOff, items + 1, artifacts);
        }

        Scene artifact() {
            return new Scene(terrain, mon, traps, markerOff, items, artifacts + 1);
        }
    }

    private static Scene on(Set<TerrainFeatureFlags> terrain) {
        return Scene.of(terrain);
    }

    /**
     * One row of a predicate's table.
     *
     * @param method   the {@code Chunk} predicate's name
     * @param name     the row's label
     * @param scene    the grid
     * @param expected C's answer
     */
    private record Case(String method, String name, Scene scene, boolean expected) {
        @Override
        public String toString() {
            return method + ": " + name;
        }
    }

    private static Case row(String method, String name, Scene scene, boolean expected) {
        return new Case(method, name, scene, expected);
    }

    // ---------------------------------------------------------------------------------------
    // The tables.
    // ---------------------------------------------------------------------------------------

    /**
     * Every single-grid table: one block of rows per predicate.
     *
     * @return the rows
     */
    static Stream<Case> cases() {
        final boolean T = true;
        final boolean F = false;
        final TrapEnum PLAYER = TrapEnum.TRF_TRAP;
        List<Case> all = new ArrayList<>();

        // squareIsOpen: a floor with nobody on it. Objects and traps do not matter.
        String m = "squareIsOpen";
        all.add(row(m, "empty floor", on(FLOOR), T));
        all.add(row(m, "floor with a monster", on(FLOOR).mon(5), F));
        all.add(row(m, "floor with the player", on(FLOOR).mon(-1), F));
        all.add(row(m, "floor with an object", on(FLOOR).item(), T));
        all.add(row(m, "floor with a trap", on(FLOOR).trap("dart trap", PLAYER), T));
        all.add(row(m, "granite", on(GRANITE), F));
        all.add(row(m, "lava is not a floor", on(LAVA), F));

        // squareAllowsFeel: passable and not damaging.
        m = "squareAllowsFeel";
        all.add(row(m, "floor", on(FLOOR), T));
        all.add(row(m, "staircase", on(STAIRS), T));
        all.add(row(m, "lava is passable but fiery", on(LAVA), F));
        all.add(row(m, "granite", on(GRANITE), F));
        all.add(row(m, "rubble", on(RUBBLE), F));

        // The trap-kind lookups: the marker gates them, and the kind must match.
        for (String[] kind : new String[][]{{"squareIsWarded", "glyph of warding", "web"},
                {"squareIsDecoyed", "decoy", "web"}, {"squareIsWebbed", "web", "decoy"}}) {
            m = kind[0];
            all.add(row(m, "the kind present", on(FLOOR).trap(kind[1]), T));
            all.add(row(m, "a different kind", on(FLOOR).trap(kind[2]), F));
            all.add(row(m, "the kind present but no marker", on(FLOOR).trap(kind[1]).noMarker(), F));
            all.add(row(m, "no trap", on(FLOOR), F));
            all.add(row(m, "the kind present as the second trap",
                    on(FLOOR).trap(kind[2]).trap(kind[1]), T));
        }

        // squareIsLockedDoor: a closed door whose lock has power above zero.
        m = "squareIsLockedDoor";
        all.add(row(m, "closed door, lock power 1", on(CLOSED_DOOR).trap("door lock", 1), T));
        all.add(row(m, "closed door, lock power 5", on(CLOSED_DOOR).trap("door lock", 5), T));
        all.add(row(m, "closed door, lock power 0", on(CLOSED_DOOR).trap("door lock", 0), F));
        all.add(row(m, "closed door, no lock", on(CLOSED_DOOR), F));
        all.add(row(m, "closed door, lock power 3 but no marker",
                on(CLOSED_DOOR).trap("door lock", 3).noMarker(), F));
        all.add(row(m, "open door with a lock trap", on(OPEN_DOOR).trap("door lock", 3), F));
        all.add(row(m, "floor with a lock trap", on(FLOOR).trap("door lock", 3), F));
        all.add(row(m, "closed door with a web only", on(CLOSED_DOOR).trap("web", 3), F));

        // squareIsUnlockedDoor: a closed door whose lock power is zero.
        m = "squareIsUnlockedDoor";
        all.add(row(m, "closed door, no lock", on(CLOSED_DOOR), T));
        all.add(row(m, "closed door, lock power 0", on(CLOSED_DOOR).trap("door lock", 0), T));
        all.add(row(m, "closed door, lock power 2", on(CLOSED_DOOR).trap("door lock", 2), F));
        all.add(row(m, "closed door with a web only", on(CLOSED_DOOR).trap("web", 3), T));
        all.add(row(m, "open door", on(OPEN_DOOR), F));
        all.add(row(m, "floor", on(FLOOR), F));

        // squareIsArrivable: no occupant, no player trap, no web, and a floor or stairs.
        m = "squareIsArrivable";
        all.add(row(m, "empty floor", on(FLOOR), T));
        all.add(row(m, "staircase", on(STAIRS), T));
        all.add(row(m, "floor with an object", on(FLOOR).item(), T));
        all.add(row(m, "floor with a monster", on(FLOOR).mon(5), F));
        all.add(row(m, "floor with the player", on(FLOOR).mon(-1), F));
        all.add(row(m, "floor with a player trap", on(FLOOR).trap("dart trap", PLAYER), F));
        all.add(row(m, "floor with a player trap but no marker",
                on(FLOOR).trap("dart trap", PLAYER).noMarker(), T));
        all.add(row(m, "floor with a web", on(FLOOR).trap("web"), F));
        all.add(row(m, "floor with a decoy", on(FLOOR).trap("decoy"), T));
        all.add(row(m, "closed door", on(CLOSED_DOOR), F));
        all.add(row(m, "lava", on(LAVA), F));
        all.add(row(m, "granite", on(GRANITE), F));

        // squareCanPutItem: holds objects, no trap marker, nothing lying there.
        m = "squareCanPutItem";
        all.add(row(m, "empty floor", on(FLOOR), T));
        all.add(row(m, "floor with an object", on(FLOOR).item(), F));
        all.add(row(m, "floor with a trap", on(FLOOR).trap("decoy"), F));
        all.add(row(m, "floor with a trap on the list but no marker", on(FLOOR).trap("decoy").noMarker(), T));
        all.add(row(m, "floor with a monster", on(FLOOR).mon(5), T));
        all.add(row(m, "granite does not hold objects", on(GRANITE), F));
        all.add(row(m, "staircase does not hold objects", on(STAIRS), F));

        // squareChangeable: not permanent, not a shop, not stairs, and no artefact lying there.
        m = "squareChangeable";
        all.add(row(m, "floor", on(FLOOR), T));
        all.add(row(m, "granite", on(GRANITE), T));
        all.add(row(m, "permanent wall", on(PERMANENT), F));
        all.add(row(m, "shop entrance", on(SHOP), F));
        all.add(row(m, "staircase", on(STAIRS), F));
        all.add(row(m, "floor with an ordinary object", on(FLOOR).item(), T));
        all.add(row(m, "floor with an artefact", on(FLOOR).artifact(), F));
        all.add(row(m, "floor with an ordinary object and an artefact", on(FLOOR).item().artifact(), F));

        // squareIsEmpty: open, no player trap, no web, and nothing lying there.
        m = "squareIsEmpty";
        all.add(row(m, "empty floor", on(FLOOR), T));
        all.add(row(m, "floor with an object", on(FLOOR).item(), F));
        all.add(row(m, "floor with a monster", on(FLOOR).mon(5), F));
        all.add(row(m, "floor with a player trap", on(FLOOR).trap("dart trap", PLAYER), F));
        all.add(row(m, "floor with a player trap but no marker",
                on(FLOOR).trap("dart trap", PLAYER).noMarker(), T));
        all.add(row(m, "floor with a web", on(FLOOR).trap("web"), F));
        all.add(row(m, "floor with a decoy", on(FLOOR).trap("decoy"), T));
        all.add(row(m, "granite", on(GRANITE), F));

        // squareIsDiggable: mineral, a secret door, or rubble.
        m = "squareIsDiggable";
        all.add(row(m, "granite", on(GRANITE), T));
        all.add(row(m, "magma", on(MAGMA), T));
        all.add(row(m, "quartz", on(QUARTZ), T));
        all.add(row(m, "rubble", on(RUBBLE), T));
        all.add(row(m, "secret door", on(SECRET_DOOR), T));
        all.add(row(m, "permanent wall", on(PERMANENT), F));
        all.add(row(m, "floor", on(FLOOR), F));
        all.add(row(m, "closed door", on(CLOSED_DOOR), F));
        all.add(row(m, "staircase", on(STAIRS), F));

        // squareIsWebbable: a floor with nothing on the trap list.
        m = "squareIsWebbable";
        all.add(row(m, "empty floor", on(FLOOR), T));
        all.add(row(m, "floor with a trap", on(FLOOR).trap("decoy"), F));
        all.add(row(m, "floor with a trap on the list but no marker", on(FLOOR).trap("decoy").noMarker(), F));
        all.add(row(m, "floor with an object", on(FLOOR).item(), T));
        all.add(row(m, "floor with a monster", on(FLOOR).mon(5), T));
        all.add(row(m, "granite", on(GRANITE), F));
        all.add(row(m, "lava", on(LAVA), F));

        // squareIsStrongWall: mineral or permanent.
        m = "squareIsStrongWall";
        all.add(row(m, "granite", on(GRANITE), T));
        all.add(row(m, "magma", on(MAGMA), T));
        all.add(row(m, "quartz", on(QUARTZ), T));
        all.add(row(m, "permanent wall", on(PERMANENT), T));
        all.add(row(m, "rubble", on(RUBBLE), F));
        all.add(row(m, "secret door", on(SECRET_DOOR), F));
        all.add(row(m, "floor", on(FLOOR), F));
        all.add(row(m, "closed door", on(CLOSED_DOOR), F));
        all.add(row(m, "shop entrance", on(SHOP), F));

        // squareAllowsSummoning: empty, not warded, not decoyed.
        m = "squareAllowsSummoning";
        all.add(row(m, "empty floor", on(FLOOR), T));
        all.add(row(m, "floor with an object", on(FLOOR).item(), F));
        all.add(row(m, "floor with a monster", on(FLOOR).mon(5), F));
        all.add(row(m, "floor with a glyph", on(FLOOR).trap("glyph of warding"), F));
        all.add(row(m, "floor with a decoy", on(FLOOR).trap("decoy"), F));
        all.add(row(m, "floor with a web", on(FLOOR).trap("web"), F));
        all.add(row(m, "floor with another kind of trap", on(FLOOR).trap("dart trap"), T));
        all.add(row(m, "granite", on(GRANITE), F));

        return all.stream();
    }

    // ---------------------------------------------------------------------------------------
    // Setup.
    // ---------------------------------------------------------------------------------------

    /**
     * Builds a fresh level and seeds the trap registry with the kinds the rows name.
     */
    @BeforeEach
    void newLevel() {
        player = new Player();
        level = new Chunk("level", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);
        level.setCurrentLevel(level);
        lay(level, feature(FLOOR));

        savedRegistry = new ArrayList<>(TerrainRegistry.getTrapInfo());
        kinds = new java.util.LinkedHashMap<>();
        List<TrapKind> registry = new ArrayList<>();
        registry.add(kind("no trap", 0));
        for (String name : List.of("web", "decoy", "door lock", "glyph of warding", "dart trap")) {
            TrapKind kind = kind(name, registry.size());
            kinds.put(name, kind);
            registry.add(kind);
        }
        TerrainRegistry.setTrapInfo(registry);
    }

    /**
     * Puts the registry back.
     */
    @AfterEach
    void restoreRegistry() {
        TerrainRegistry.setTrapInfo(savedRegistry);
    }

    private static TrapKind kind(String description, int index) {
        return new TrapKind(description, "", description, "", "", "", "", index, null, 0, 0, 0, null,
                new Flag<>(TrapEnum.class), null, new ArrayList<>(), new ArrayList<>());
    }

    private static Feature feature(Set<TerrainFeatureFlags> on) {
        return feature(null, on);
    }

    private static Feature feature(TerrainFlags code, Set<TerrainFeatureFlags> on) {
        Flag<TerrainFeatureFlags> flags = new Flag<>(TerrainFeatureFlags.class);
        for (TerrainFeatureFlags flag : on) flags.on(flag);
        return new Feature(code, "test", "", null, 0, 0, flags, null, "", "", "", "", "", "", "",
                MonsterRaceFlag.RF_NONE);
    }

    private static void lay(Chunk chunk, Feature feature) {
        for (int y = 0; y < HEIGHT; y++)
            for (int x = 0; x < WIDTH; x++)
                chunk.getSquare(Loc.row(y).col(x)).setFeature(feature);
    }

    private static void set(Object target, String field, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Artifact artifact() {
        return new Artifact("Test", null, TValue.TV_SWORD, null, 0, 0, 0, 0, 0, 0, 0, 0,
                new Flag<>(ObjectFlag.class), Map.of(), Map.of(), Set.of(), Set.of(),
                new TreeMap<>(Curse.CURSE_ORDER), 0, 0, 0, 0, null, null, null);
    }

    /**
     * Lays a scene on {@link #GRID} of a chunk.
     */
    private void arrange(Chunk chunk, Loc grid, Scene scene) {
        Square square = chunk.getSquare(grid);
        square.setFeature(feature(scene.terrain()));
        square.setMonsterIndex(scene.mon());

        for (TrapSpec spec : scene.traps()) {
            Trap trap = new Trap();
            Flag<TrapEnum> flags = new Flag<>(TrapEnum.class);
            for (TrapEnum flag : spec.flags()) flags.on(flag);
            set(trap, "kind", kinds.get(spec.kind()));
            set(trap, "power", spec.power());
            set(trap, "timeout", 0);
            set(trap, "flags", flags);
            square.getTraps().add(trap);
        }
        if (!scene.traps().isEmpty() && !scene.markerOff()) square.sqInfoOn(SquareEnum.SQUARE_TRAP);

        for (int i = 0; i < scene.items(); i++) square.getObjectPile().insert(new ItemObject());
        for (int i = 0; i < scene.artifacts(); i++) {
            ItemObject item = new ItemObject();
            set(item, "artifact", artifact());
            square.getObjectPile().insert(item);
        }
    }

    // ---------------------------------------------------------------------------------------
    // The single-grid tables.
    // ---------------------------------------------------------------------------------------

    /**
     * Each predicate answers what C does for each grid in its table.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void answersAsCDoes(Case c) {
        arrange(level, GRID, c.scene());

        assertEquals(c.expected(), ChunkPrivateCalls.predicate(level, c.method(), GRID), c.toString());
    }

    /**
     * A grid off the level answers {@code false} to every predicate here, where C would assert.
     */
    @ParameterizedTest(name = "{0} off the level")
    @ValueSource(strings = {"squareIsOpen", "squareAllowsFeel", "squareIsWarded", "squareIsDecoyed",
            "squareIsWebbed", "squareIsLockedDoor", "squareIsUnlockedDoor", "squareIsArrivable",
            "squareCanPutItem", "squareChangeable", "squareIsEmpty", "squareIsDiggable",
            "squareIsWebbable", "squareIsStrongWall", "squareAllowsSummoning", "squareDTrapEdge",
            "squareSuitsStairsWell", "squareSuitsStairsOK", "squareIsKnownPassable"})
    void offTheLevelAnswersFalse(String method) {
        assertFalse(ChunkPrivateCalls.predicate(level, method, OFF));
    }

    // ---------------------------------------------------------------------------------------
    // squareDTrapEdge.
    // ---------------------------------------------------------------------------------------

    /**
     * One row of the {@code squareDTrapEdge} table.
     *
     * @param name      the row's label
     * @param grid      the grid asked about
     * @param self      true if the grid itself carries {@code SQUARE_DTRAP}
     * @param detected  the neighbours that carry {@code SQUARE_DTRAP}
     * @param expected  C's answer
     */
    private record EdgeRow(String name, Loc grid, boolean self, Set<DirectionEnum> detected,
                           boolean expected) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static Set<DirectionEnum> dirs(DirectionEnum... dirs) {
        Set<DirectionEnum> set = EnumSet.noneOf(DirectionEnum.class);
        set.addAll(List.of(dirs));
        return set;
    }

    private static final Set<DirectionEnum> ORTHOGONAL = dirs(DirectionEnum.DIR_N, DirectionEnum.DIR_S,
            DirectionEnum.DIR_E, DirectionEnum.DIR_W);

    private static Set<DirectionEnum> orthogonalExcept(DirectionEnum gap) {
        Set<DirectionEnum> set = EnumSet.copyOf(ORTHOGONAL);
        set.remove(gap);
        return set;
    }

    /**
     * The grids and what C answers: the grid must be detected itself, and the edge is any of the
     * four orthogonal neighbours, inside the level proper, that is not.
     *
     * @return the table
     */
    static Stream<EdgeRow> edgeRows() {
        Loc top = Loc.row(1).col(4);
        Loc left = Loc.row(3).col(1);
        return Stream.of(
                new EdgeRow("not detected itself, no neighbours", GRID, false, dirs(), false),
                new EdgeRow("not detected itself, all neighbours detected", GRID, false, ORTHOGONAL, false),
                new EdgeRow("detected, no neighbours detected", GRID, true, dirs(), true),
                new EdgeRow("detected, all four neighbours detected", GRID, true, ORTHOGONAL, false),
                new EdgeRow("detected, only north undetected", GRID, true,
                        orthogonalExcept(DirectionEnum.DIR_N), true),
                new EdgeRow("detected, only south undetected", GRID, true,
                        orthogonalExcept(DirectionEnum.DIR_S), true),
                new EdgeRow("detected, only east undetected", GRID, true,
                        orthogonalExcept(DirectionEnum.DIR_E), true),
                new EdgeRow("detected, only west undetected", GRID, true,
                        orthogonalExcept(DirectionEnum.DIR_W), true),
                new EdgeRow("detected, only the diagonals undetected", GRID, true, ORTHOGONAL, false),
                new EdgeRow("detected, the only gap is on the level's top border", top, true,
                        orthogonalExcept(DirectionEnum.DIR_N), false),
                new EdgeRow("detected, a gap on the south of a top-border grid", top, true,
                        orthogonalExcept(DirectionEnum.DIR_S), true),
                new EdgeRow("detected, the only gap is on the level's left border", left, true,
                        orthogonalExcept(DirectionEnum.DIR_W), false),
                new EdgeRow("detected, a gap on the east of a left-border grid", left, true,
                        orthogonalExcept(DirectionEnum.DIR_E), true)
        );
    }

    /**
     * {@code squareDTrapEdge}: detected, with an undetected orthogonal neighbour that is inside the
     * level proper. The diagonals are not consulted.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("edgeRows")
    void dTrapEdge(EdgeRow row) {
        if (row.self()) level.getSquare(row.grid()).sqInfoOn(SquareEnum.SQUARE_DTRAP);
        for (DirectionEnum direction : row.detected())
            level.getSquare(row.grid().nextGrid(direction)).sqInfoOn(SquareEnum.SQUARE_DTRAP);

        assertEquals(row.expected(), ChunkPrivateCalls.predicate(level, "squareDTrapEdge", row.grid()),
                row.toString());
    }

    // ---------------------------------------------------------------------------------------
    // squareSuitsStairsWell and squareSuitsStairsOK.
    // ---------------------------------------------------------------------------------------

    /**
     * One row of the stairs table: a layout of walls round {@link #GRID}, what is on the grid, and
     * both answers.
     *
     * @param name     the row's label
     * @param walls    the neighbours, orthogonal and diagonal, that are walls
     * @param scene    the grid itself
     * @param vault    true to set {@code SQUARE_VAULT} on the grid
     * @param noStairs true to set {@code SQUARE_NO_STAIRS} on the grid
     * @param well     the expected {@code squareSuitsStairsWell}
     * @param ok       the expected {@code squareSuitsStairsOK}
     */
    private record StairsRow(String name, Set<DirectionEnum> walls, Scene scene, boolean vault,
                             boolean noStairs, boolean well, boolean ok) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static final DirectionEnum N = DirectionEnum.DIR_N;
    private static final DirectionEnum S = DirectionEnum.DIR_S;
    private static final DirectionEnum E = DirectionEnum.DIR_E;
    private static final DirectionEnum W = DirectionEnum.DIR_W;
    private static final DirectionEnum NE = DirectionEnum.DIR_NE;
    private static final DirectionEnum NW = DirectionEnum.DIR_NW;
    private static final DirectionEnum SE = DirectionEnum.DIR_SE;
    private static final DirectionEnum SW = DirectionEnum.DIR_SW;

    private static Set<DirectionEnum> walls(DirectionEnum... directions) {
        return dirs(directions);
    }

    /**
     * The layouts. A dead end has 3 walls among the four orthogonal neighbours and all 4 diagonals
     * walls; a corridor has 2 and all 4. Both also need the grid empty, and neither is allowed on a
     * vault or a no-stairs grid.
     *
     * @return the table
     */
    static Stream<StairsRow> stairsRows() {
        final boolean T = true;
        final boolean F = false;
        Scene floor = on(FLOOR);
        return Stream.of(
                new StairsRow("dead end: walls N S E, all diagonals", walls(N, S, E, NE, NW, SE, SW),
                        floor, F, F, T, F),
                new StairsRow("dead end: walls N S W, all diagonals", walls(N, S, W, NE, NW, SE, SW),
                        floor, F, F, T, F),
                new StairsRow("dead end: walls E W S, all diagonals", walls(E, W, S, NE, NW, SE, SW),
                        floor, F, F, T, F),
                new StairsRow("corridor: walls N S, all diagonals", walls(N, S, NE, NW, SE, SW),
                        floor, F, F, F, T),
                new StairsRow("corridor: walls E W, all diagonals", walls(E, W, NE, NW, SE, SW),
                        floor, F, F, F, T),
                new StairsRow("corner: walls N E, all diagonals", walls(N, E, NE, NW, SE, SW),
                        floor, F, F, F, T),
                new StairsRow("four orthogonal walls, all diagonals", walls(N, S, E, W, NE, NW, SE, SW),
                        floor, F, F, F, F),
                new StairsRow("one orthogonal wall, all diagonals", walls(N, NE, NW, SE, SW),
                        floor, F, F, F, F),
                new StairsRow("dead end with only three diagonals", walls(N, S, E, NE, NW, SE),
                        floor, F, F, F, F),
                new StairsRow("corridor with only three diagonals", walls(N, S, NE, NW, SE),
                        floor, F, F, F, F),
                new StairsRow("dead end, but a vault", walls(N, S, E, NE, NW, SE, SW), floor, T, F, F, F),
                new StairsRow("corridor, but a vault", walls(N, S, NE, NW, SE, SW), floor, T, F, F, F),
                new StairsRow("dead end, but no stairs", walls(N, S, E, NE, NW, SE, SW), floor, F, T, F, F),
                new StairsRow("corridor, but no stairs", walls(N, S, NE, NW, SE, SW), floor, F, T, F, F),
                new StairsRow("dead end with an object", walls(N, S, E, NE, NW, SE, SW),
                        floor.item(), F, F, F, F),
                new StairsRow("corridor with an object", walls(N, S, NE, NW, SE, SW),
                        floor.item(), F, F, F, F),
                new StairsRow("dead end with a monster", walls(N, S, E, NE, NW, SE, SW),
                        floor.mon(5), F, F, F, F),
                new StairsRow("corridor with a monster", walls(N, S, NE, NW, SE, SW),
                        floor.mon(5), F, F, F, F)
        );
    }

    /**
     * Lays the walls and the grid of a stairs row, and asks both predicates.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("stairsRows")
    void suitsStairs(StairsRow row) {
        Feature wall = feature(flags(TerrainFeatureFlags.TF_WALL));
        for (DirectionEnum direction : row.walls())
            level.getSquare(GRID.nextGrid(direction)).setFeature(wall);
        arrange(level, GRID, row.scene());
        if (row.vault()) level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_VAULT);
        if (row.noStairs()) level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_NO_STAIRS);

        assertEquals(row.well(), ChunkPrivateCalls.predicate(level, "squareSuitsStairsWell", GRID),
                "squareSuitsStairsWell on " + row);
        assertEquals(row.ok(), ChunkPrivateCalls.predicate(level, "squareSuitsStairsOK", GRID),
                "squareSuitsStairsOK on " + row);
    }

    // ---------------------------------------------------------------------------------------
    // squareIsKnownPassable.
    // ---------------------------------------------------------------------------------------

    /**
     * The kinds of feature a remembered or live grid can hold in the {@code squareIsKnownPassable} rows.
     */
    private enum Remembered {
        /**
         * Nothing known: {@code FEAT_NONE}.
         */
        NOTHING,
        /**
         * A known passable feature.
         */
        PASSABLE,
        /**
         * A known feature that is not passable.
         */
        BLOCKED
    }

    /**
     * One row of the {@code squareIsKnownPassable} table.
     *
     * @param name       the row's label
     * @param remembered what the player remembers of the grid
     * @param live       what is really there
     * @param expected   C's answer
     */
    private record KnownRow(String name, Remembered remembered, Remembered live, boolean expected) {
        @Override
        public String toString() {
            return name;
        }
    }

    /**
     * The rows. The live feature is set opposite to the remembered one wherever it can be, so a
     * predicate that read the live level instead of the memory would answer the other way.
     *
     * @return the table
     */
    static Stream<KnownRow> knownRows() {
        return Stream.of(
                new KnownRow("remembered passable, live passable", Remembered.PASSABLE, Remembered.PASSABLE, true),
                new KnownRow("remembered passable, live blocked", Remembered.PASSABLE, Remembered.BLOCKED, true),
                new KnownRow("remembered blocked, live passable", Remembered.BLOCKED, Remembered.PASSABLE, false),
                new KnownRow("remembered blocked, live blocked", Remembered.BLOCKED, Remembered.BLOCKED, false),
                new KnownRow("nothing remembered, live passable", Remembered.NOTHING, Remembered.PASSABLE, false),
                new KnownRow("nothing remembered, live blocked", Remembered.NOTHING, Remembered.BLOCKED, false)
        );
    }

    private static Feature rememberedFeature(Remembered kind) {
        return switch (kind) {
            case NOTHING -> feature(TerrainFlags.FEAT_NONE, Set.of());
            case PASSABLE -> feature(TerrainFlags.FEAT_FLOOR, flags(TerrainFeatureFlags.TF_PASSABLE));
            case BLOCKED -> feature(TerrainFlags.FEAT_GRANITE, Set.of());
        };
    }

    /**
     * Builds the player's memory beside the live level and returns it.
     */
    private Chunk remember(Remembered kind) {
        Chunk memory = new Chunk("memory", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);
        lay(memory, rememberedFeature(Remembered.BLOCKED));
        memory.getSquare(GRID).setFeature(rememberedFeature(kind));
        player.setCave(memory);
        return memory;
    }

    /**
     * {@code squareIsKnownPassable}: the terrain must be known, and the remembered terrain passable.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("knownRows")
    void knownPassable(KnownRow row) {
        remember(row.remembered());
        level.getSquare(GRID).setFeature(rememberedFeature(row.live()));

        assertEquals(row.expected(), ChunkPrivateCalls.predicate(level, "squareIsKnownPassable", GRID),
                row.toString());
    }

    /**
     * Asked of a chunk that is neither the live level nor the player's memory, the answer is
     * {@code false} even where the memory says passable, because C's {@code square_isknown} refuses.
     */
    @ParameterizedTest(name = "chunk that is not the level or the memory")
    @ValueSource(booleans = {true})
    void knownPassableOnAnotherChunk(boolean unused) {
        remember(Remembered.PASSABLE);
        Chunk stranger = new Chunk("stranger", 0, 0, 0, 0, 0, false,
                HEIGHT, WIDTH, 0, 4, 0, 0, player);
        lay(stranger, rememberedFeature(Remembered.PASSABLE));

        assertFalse(ChunkPrivateCalls.predicate(stranger, "squareIsKnownPassable", GRID));
    }

    /**
     * Asked of the player's memory itself, C's {@code square_isknown} accepts the chunk because it
     * is {@code player->cave}, and then reads the same memory for passability, so the answer
     * follows the remembered feature.
     */
    @ParameterizedTest(name = "the memory asked itself, remembered {0}")
    @EnumSource(Remembered.class)
    void knownPassableOnTheMemoryItself(Remembered kind) {
        Chunk memory = remember(kind);

        assertEquals(kind == Remembered.PASSABLE,
                ChunkPrivateCalls.predicate(memory, "squareIsKnownPassable", GRID), kind.toString());
    }

    /**
     * With no remembered cave there is nothing to ask, so C's {@code square_isknown} answers
     * {@code false} before the passability test is reached, even where the live level is passable.
     */
    @ParameterizedTest(name = "no remembered cave")
    @ValueSource(booleans = {true})
    void knownPassableWithNoRememberedCave(boolean unused) {
        level.getSquare(GRID).setFeature(rememberedFeature(Remembered.PASSABLE));
        player.setCave(null);

        assertFalse(ChunkPrivateCalls.predicate(level, "squareIsKnownPassable", GRID));
    }
}
