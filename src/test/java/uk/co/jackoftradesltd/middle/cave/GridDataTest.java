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

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.GridLightLevel;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFeatureFlags;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.game.globals.data.CarryCapData;
import uk.co.jackoftradesltd.middle.game.globals.data.GameConstantsData;
import uk.co.jackoftradesltd.middle.game.globals.data.LevelMaxData;
import uk.co.jackoftradesltd.middle.game.globals.data.PlayerData;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.game.globals.registry.TerrainRegistry;
import uk.co.jackoftradesltd.middle.monsters.Monster;
import uk.co.jackoftradesltd.middle.monsters.MonsterRace;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterFlag;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.numerics.RandomValueUtils;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.middle.player.PlayerOptions;
import uk.co.jackoftradesltd.middle.player.PlayerState;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionEnum;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link GridData#mapInfo(Loc)}, the port of C's {@code map_info} ({@code cave-map.c}).
 *
 * <p>Expected values come from reading the C:
 * <ul>
 *   <li>Every call starts from cleared values: no first kind, no trap, no pile, lighting
 *   {@code LIGHTING_LIT}, nothing unseen.</li>
 *   <li>Lighting is only worked out for a grid in view. Next to the player, a {@code PF_UNLIGHT}
 *   player with light 1 or less sees lit grids as {@code LOS} and unlit ones as {@code DARK};
 *   otherwise a lit grid is {@code TORCH} with {@code view_yellow_light} on and {@code LOS} with it
 *   off. Away from the player a lit grid is {@code LOS}. Anything else stays {@code LIT}.</li>
 *   <li>A grid in view is memorized, and the feature drawn is always the one the player's memory
 *   holds, with any mimic resolved.</li>
 *   <li>The trap is the first one on the remembered grid that is a trap, glyph or web with timeout
 *   0, and only when the remembered grid's trap list is not empty ({@code square_trap}, not the
 *   {@code SQUARE_TRAP} flag) and the terrain is known.</li>
 *   <li>Objects on the remembered grid: unknown gold sets unseen money, an unknown item sets unseen
 *   object, the first other kind is the first kind, and a second other kind marks a pile and stops
 *   the scan.</li>
 *   <li>A monster that is not visible is dropped.</li>
 *   <li>While hallucinating on a grid with no monster and no first kind, a {@code one_in_(128)} on a
 *   non-{@code FEAT_PERM} grid invents a monster ({@code m_idx = 1}). Otherwise a second
 *   {@code one_in_(128)} invents an object (the first kind). Otherwise hallucination is switched
 *   off for the grid.</li>
 * </ul>
 *
 * <p>The hallucination draws are made deterministic by scanning for a seed that gives the wanted
 * {@code oneIn(128)} results, then re-seeding with it just before the call. Nothing in
 * {@code mapInfo} draws a random number ahead of the hallucination branch.
 *
 * <p>The fixture uses two chunks, as C does. {@code level} is the live level (C's {@code cave}) and
 * {@code known} is the player's memory (C's {@code player->cave}). Every grid of both is given a
 * real feature from a small registered terrain table.
 *
 * <p>Test class GridDataTest coded on 261128, commented in full on 261128, pile order and walk
 * stop, memorize-before-trap, in-view mimic and UNLIGHT boundary cases added on 261201.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class GridDataTest {

    /**
     * The level's size in both directions.
     */
    private static final int SIZE = 10;

    /**
     * The grid most tests describe, away from the edges.
     */
    private static final Loc GRID = Loc.row(4).col(5);

    /**
     * The registered floor feature.
     */
    private static final Feature FLOOR = feature(TerrainFlags.FEAT_FLOOR, null);

    /**
     * The registered "nothing known" feature.
     */
    private static final Feature NONE = feature(TerrainFlags.FEAT_NONE, null);

    /**
     * The registered granite feature.
     */
    private static final Feature GRANITE = feature(TerrainFlags.FEAT_GRANITE, null);

    /**
     * The registered permanent wall, C's {@code FEAT_PERM}.
     */
    private static final Feature PERM = feature(TerrainFlags.FEAT_PERM, null);

    /**
     * A secret door, which mimics granite, as in {@code terrain.txt}.
     */
    private static final Feature SECRET = feature(TerrainFlags.FEAT_SECRET, TerrainFlags.FEAT_GRANITE);

    /**
     * A down staircase: carries the PERMANENT flag as in {@code terrain.txt} but is not
     * {@code FEAT_PERM}, which is the only code C's hallucination test excludes.
     */
    private static final Feature STAIRS = permanentFeature(TerrainFlags.FEAT_MORE);

    /**
     * The live level.
     */
    private Chunk level;

    /**
     * The player's remembered level.
     */
    private Chunk known;

    /**
     * The player the fixture installs.
     */
    private Player player;

    /**
     * The grid-data under test.
     */
    private GridData data;

    /**
     * The registered "first kind", the stand-in for C's {@code k_info}.
     */
    private ObjectKind firstRegistered;

    /**
     * Saved global state, put back after each test.
     */
    private Player realPlayer;
    private Chunk realCave;
    private GameConstantsData realConstants;
    private List<Feature> realFeatures;
    private List<ObjectKind> realKinds;
    private ObjectKind realUnknownGold;
    private ObjectKind realUnknownItem;

    /**
     * A terrain feature with the given code and mimic and no flags.
     */
    private static Feature feature(TerrainFlags code, TerrainFlags mimic) {
        return new Feature(code, code.name(), "", mimic, 0, 0, new Flag<>(TerrainFeatureFlags.class),
                null, "", "", "", "", "", "", "", MonsterRaceFlag.RF_NONE);
    }

    /**
     * A terrain feature with the given code, no mimic and the PERMANENT flag only.
     */
    private static Feature permanentFeature(TerrainFlags code) {
        Flag<TerrainFeatureFlags> flags = new Flag<>(TerrainFeatureFlags.class);
        flags.on(TerrainFeatureFlags.TF_PERMANENT);
        return new Feature(code, code.name(), "", null, 0, 0, flags,
                null, "", "", "", "", "", "", "", MonsterRaceFlag.RF_NONE);
    }

    /**
     * Sets a private field by reflection.
     */
    private static void set(Object target, Class<?> owner, String name, Object value)
            throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    /**
     * Reads a private field by reflection.
     */
    private static Object get(Object target, Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    /**
     * A trap with the given timeout and flags.
     */
    private static Trap trap(int timeout, TrapEnum... flags) throws ReflectiveOperationException {
        Trap trap = new Trap();
        Flag<TrapEnum> set = new Flag<>(TrapEnum.class);
        for (TrapEnum flag : flags)
            set.on(flag);
        set(trap, Trap.class, "timeout", timeout);
        set(trap, Trap.class, "flags", set);
        return trap;
    }

    /**
     * An object of the given kind.
     */
    private static ItemObject item(ObjectKind kind) {
        ItemObject item = new ItemObject();
        item.setKind(kind);
        return item;
    }

    /**
     * Puts a monster with a race in slot 1 of the live level and on {@link #GRID}.
     */
    private Monster placeMonster(boolean visible) {
        Monster mon = new Monster(new MonsterRace(), null, GRID, 0, 0, null, 0, 0, 0,
                new Flag<>(MonsterFlag.class), null, null, null, null, null, null, 0, 0);
        mon.setMonIndex(1);
        if (visible)
            mon.monsterFlagOn(MonsterFlag.MFLAG_VISIBLE);
        level.getMonsterRoster().put(1, mon);
        level.getSquare(GRID).setMonsterIndex(1);
        return mon;
    }

    /**
     * Makes the player remember {@link #GRID} as the given feature.
     */
    private void remember(Feature feature) {
        known.getSquare(GRID).setFeature(feature);
    }

    /**
     * Turns a player flag on in the player's calculated state.
     */
    @SuppressWarnings("unchecked")
    private void playerFlagOn(PlayerFlag flag) throws ReflectiveOperationException {
        ((Flag<PlayerFlag>) get(player.getPlayerState(), PlayerState.class, "pflags")).on(flag);
    }

    /**
     * Turns a player option on.
     */
    @SuppressWarnings("unchecked")
    private void optionOn(PlayerOptionEnum option) throws ReflectiveOperationException {
        ((Flag<PlayerOptionEnum>) get(player.getPlayerOptions(), PlayerOptions.class, "options")).on(option);
    }

    /**
     * Finds a seed whose first {@code oneIn(128)} draws give the wanted results, in order.
     */
    private static long seedFor(boolean... wanted) {
        for (long seed = 0; ; seed++) {
            RandomValueUtils.stateInit(seed);
            boolean match = true;
            for (boolean w : wanted) {
                if (RandomValueUtils.oneIn(128) != w) {
                    match = false;
                    break;
                }
            }
            if (match)
                return seed;
        }
    }

    /**
     * Installs a constants table, a terrain table, an object-kind table, a player with a fresh
     * calculated state (a new {@code Player} has none), the live level and
     * the player's memory of it, with every grid floor on the live level and floor in memory.
     */
    @BeforeEach
    @SuppressWarnings("unchecked")
    void fixture() throws ReflectiveOperationException {
        Field constants = GameConstants.class.getDeclaredField("data");
        constants.setAccessible(true);
        realConstants = (GameConstantsData) constants.get(null);
        constants.set(null, new GameConstantsData(
                new LevelMaxData(1024), null, null, null, null,
                new CarryCapData(23, 10, 40, 5, 16),
                null, null, new PlayerData(20, 20, 0, 0),
                null, null, null, null, null, null, null, null));

        realFeatures = (List<Feature>) get(null, TerrainRegistry.class, "features");
        TerrainRegistry.setFeatures(new ArrayList<>(List.of(NONE, FLOOR, SECRET, GRANITE, PERM)));

        realKinds = (List<ObjectKind>) get(null, ObjectRegistry.class, "objectKinds");
        realUnknownGold = ObjectRegistry.unknownGoldKind;
        realUnknownItem = ObjectRegistry.unknownItemKind;
        firstRegistered = new ObjectKind();
        ObjectRegistry.setObjectKinds(new ArrayList<>(List.of(firstRegistered, new ObjectKind())));
        ObjectRegistry.unknownGoldKind = new ObjectKind();
        ObjectRegistry.unknownItemKind = new ObjectKind();

        player = new Player();
        player.setState(new PlayerState());
        realPlayer = GameState.getPlayer();
        GameState.setPlayer(player);

        level = new Chunk("level", 0, 1, 0, 0, 0, false, SIZE, SIZE, 0, 0, -1, 0, player);
        known = new Chunk("known", 0, 1, 0, 0, 0, false, SIZE, SIZE, 0, 0, -1, 0, player);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                level.getSquare(Loc.row(y).col(x)).setFeature(FLOOR);
                known.getSquare(Loc.row(y).col(x)).setFeature(FLOOR);
            }
        }
        level.setCurrentLevel(level);
        known.setCurrentLevel(level);
        player.setCave(known);
        realCave = GameState.getCave();
        GameState.setCave(level);

        data = new GridData(null, null, false, false, false, null, null, 0, false, null, false, false);
    }

    /**
     * Puts back every piece of global state the fixture replaced.
     */
    @AfterEach
    void restore() throws ReflectiveOperationException {
        GameState.setPlayer(realPlayer);
        GameState.setCave(realCave);
        Field constants = GameConstants.class.getDeclaredField("data");
        constants.setAccessible(true);
        constants.set(null, realConstants);
        TerrainRegistry.setFeatures(realFeatures);
        set(null, ObjectRegistry.class, "objectKinds", realKinds);
        ObjectRegistry.unknownGoldKind = realUnknownGold;
        ObjectRegistry.unknownItemKind = realUnknownItem;
    }

    @Test
    @DisplayName("a grid one past the right edge throws; C asserts grid.x < cave->width")
    void gridPastTheEdgeThrowsHereWhereCCrashes() {
        assertThrows(IndexOutOfBoundsException.class, () -> data.mapInfo(Loc.row(0).col(SIZE)));
    }

    @Test
    @DisplayName("a grid one past the bottom edge throws; C asserts grid.y < cave->height")
    void gridPastTheBottomThrowsHereWhereCCrashes() {
        assertThrows(IndexOutOfBoundsException.class, () -> data.mapInfo(Loc.row(SIZE).col(0)));
    }

    @Test
    @DisplayName("a negative coordinate throws, though C asserts only the upper bounds")
    void negativeGridThrowsHereWhereCDoesNotAssert() {
        assertAll(
                () -> assertThrows(IndexOutOfBoundsException.class, () -> data.mapInfo(Loc.row(0).col(-1))),
                () -> assertThrows(IndexOutOfBoundsException.class, () -> data.mapInfo(Loc.row(-1).col(0))));
    }

    @Test
    @DisplayName("the constructor stores every value, each in its own field")
    void constructorStoresEachValue() {
        ObjectKind kind = new ObjectKind();
        Monster mon = new Monster(new MonsterRace(), null, GRID, 0, 0, null, 0, 0, 0,
                new Flag<>(MonsterFlag.class), null, null, null, null, null, null, 0, 0);
        Trap shown = new Trap();

        GridData all = new GridData(GRANITE, kind, false, false, false, GridLightLevel.LIGHTING_TORCH,
                mon, 1, false, shown, false, false);

        assertAll(
                () -> assertSame(GRANITE, all.getFeature()),
                () -> assertSame(kind, all.getFirstKind()),
                () -> assertEquals(GridLightLevel.LIGHTING_TORCH, all.getLighting()),
                () -> assertSame(mon, all.getMonster()),
                () -> assertEquals(1, all.getMonsterIndex()),
                () -> assertSame(shown, all.getTrap()));
    }

    @Test
    @DisplayName("each boolean argument lands in its own field: with one true, only its getter is true")
    void constructorBooleansDoNotCross() {
        GridData hallucinating = new GridData(null, null, true, false, false, null, null, 0, false, null, false, false);
        GridData viewed = new GridData(null, null, false, true, false, null, null, 0, false, null, false, false);
        GridData player = new GridData(null, null, false, false, true, null, null, 0, false, null, false, false);
        GridData pile = new GridData(null, null, false, false, false, null, null, 0, true, null, false, false);
        GridData money = new GridData(null, null, false, false, false, null, null, 0, false, null, true, false);
        GridData objects = new GridData(null, null, false, false, false, null, null, 0, false, null, false, true);

        assertAll(
                () -> assertArrayEquals(new boolean[]{true, false, false, false, false, false}, flags(hallucinating)),
                () -> assertArrayEquals(new boolean[]{false, true, false, false, false, false}, flags(viewed)),
                () -> assertArrayEquals(new boolean[]{false, false, true, false, false, false}, flags(player)),
                () -> assertArrayEquals(new boolean[]{false, false, false, true, false, false}, flags(pile)),
                () -> assertArrayEquals(new boolean[]{false, false, false, false, true, false}, flags(money)),
                () -> assertArrayEquals(new boolean[]{false, false, false, false, false, true}, flags(objects)));
    }

    /**
     * The six boolean getters, in constructor order.
     */
    private static boolean[] flags(GridData g) {
        return new boolean[]{g.isHallucinate(), g.isInView(), g.isPlayer(), g.isMultipleObjects(),
                g.isUnseenMoney(), g.isUnseenObjects()};
    }

    @Test
    @DisplayName("a plain unseen floor grid gives C's cleared values")
    void clearedValues() throws Exception {
        data.mapInfo(GRID);

        assertAll(
                () -> assertSame(FLOOR, data.getFeature()),
                () -> assertNull(data.getFirstKind()),
                () -> assertNull(data.getTrap()),
                () -> assertFalse(data.isMultipleObjects()),
                () -> assertEquals(GridLightLevel.LIGHTING_LIT, data.getLighting()),
                () -> assertFalse(data.isUnseenObjects()),
                () -> assertFalse(data.isUnseenMoney()),
                () -> assertFalse(data.isInView()),
                () -> assertFalse(data.isPlayer()),
                () -> assertNull(data.getMonster()),
                () -> assertEquals(0, data.getMonsterIndex()),
                () -> assertFalse(data.isHallucinate()));
    }

    @Nested
    @DisplayName("feature")
    class FeatureChoice {

        @Test
        @DisplayName("out of view, the remembered feature is drawn, not the real one")
        void rememberedFeature() throws Exception {
            remember(GRANITE);

            data.mapInfo(GRID);

            assertSame(GRANITE, data.getFeature());
        }

        @Test
        @DisplayName("out of view and unknown, the remembered FEAT_NONE is drawn")
        void unknownGrid() throws Exception {
            remember(NONE);

            data.mapInfo(GRID);

            assertSame(NONE, data.getFeature());
        }

        @Test
        @DisplayName("in view, the grid is memorized, so the real feature is drawn")
        void inViewMemorizes() throws Exception {
            level.getSquare(GRID).setFeature(GRANITE);
            level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_SEEN);
            remember(NONE);

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isInView()),
                    () -> assertSame(GRANITE, known.getSquare(GRID).getFeature()),
                    () -> assertSame(GRANITE, data.getFeature()));
        }

        @Test
        @DisplayName("in view, a real secret door is memorized and drawn as the granite it mimics")
        void inViewMimicResolved() throws Exception {
            level.getSquare(GRID).setFeature(SECRET);
            level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_SEEN);
            remember(NONE);

            data.mapInfo(GRID);

            assertAll(
                    () -> assertSame(SECRET, known.getSquare(GRID).getFeature()),
                    () -> assertSame(GRANITE, data.getFeature()));
        }

        @Test
        @DisplayName("a remembered secret door is drawn as the granite it mimics")
        void mimicResolved() throws Exception {
            remember(SECRET);

            data.mapInfo(GRID);

            assertSame(GRANITE, data.getFeature());
        }
    }

    @Nested
    @DisplayName("lighting")
    class Lighting {

        /**
         * Puts {@link #GRID} in view, optionally lit and next to the player.
         */
        private void inView(boolean lit, boolean close) {
            Square square = level.getSquare(GRID);
            square.sqInfoOn(SquareEnum.SQUARE_SEEN);
            if (lit)
                square.setLight(1);
            if (close)
                square.sqInfoOn(SquareEnum.SQUARE_CLOSE_PLAYER);
        }

        @Test
        @DisplayName("out of view, a lit grid stays LIT")
        void outOfViewLit() throws Exception {
            level.getSquare(GRID).setLight(1);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_LIT, data.getLighting());
        }

        @Test
        @DisplayName("in view, away from the player: lit is LOS")
        void farLit() throws Exception {
            inView(true, false);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_LOS, data.getLighting());
        }

        @Test
        @DisplayName("in view, away from the player: unlit stays LIT")
        void farUnlit() throws Exception {
            inView(false, false);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_LIT, data.getLighting());
        }

        @Test
        @DisplayName("next to the player, lit, view_yellow_light off (C's default): LOS")
        void closeLitNoYellow() throws Exception {
            inView(true, true);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_LOS, data.getLighting());
        }

        @Test
        @DisplayName("next to the player, lit, view_yellow_light on: TORCH")
        void closeLitYellow() throws Exception {
            inView(true, true);
            optionOn(PlayerOptionEnum.OP_view_yellow_light);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_TORCH, data.getLighting());
        }

        @Test
        @DisplayName("next to the player, unlit, no UNLIGHT: stays LIT")
        void closeUnlit() throws Exception {
            inView(false, true);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_LIT, data.getLighting());
        }

        @Test
        @DisplayName("UNLIGHT player with light 1, next to them and unlit: DARK")
        void unlightUnlit() throws Exception {
            inView(false, true);
            playerFlagOn(PlayerFlag.PF_UNLIGHT);
            player.getPlayerState().setCurLight(1);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_DARK, data.getLighting());
        }

        @Test
        @DisplayName("UNLIGHT player with light 0, next to them and unlit: DARK (the test is cur_light <= 1)")
        void unlightNoLight() throws Exception {
            inView(false, true);
            playerFlagOn(PlayerFlag.PF_UNLIGHT);
            player.getPlayerState().setCurLight(0);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_DARK, data.getLighting());
        }

        @Test
        @DisplayName("UNLIGHT player with light 1, away from them and unlit: stays LIT, the UNLIGHT rule is for close grids only")
        void unlightFarUnlit() throws Exception {
            inView(false, false);
            playerFlagOn(PlayerFlag.PF_UNLIGHT);
            player.getPlayerState().setCurLight(1);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_LIT, data.getLighting());
        }

        @Test
        @DisplayName("UNLIGHT player with light 1, next to them and lit: LOS even with view_yellow_light on")
        void unlightLit() throws Exception {
            inView(true, true);
            playerFlagOn(PlayerFlag.PF_UNLIGHT);
            player.getPlayerState().setCurLight(1);
            optionOn(PlayerOptionEnum.OP_view_yellow_light);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_LOS, data.getLighting());
        }

        @Test
        @DisplayName("UNLIGHT player with light 2 is treated as an ordinary player: lit with yellow is TORCH")
        void unlightBrightLight() throws Exception {
            inView(true, true);
            playerFlagOn(PlayerFlag.PF_UNLIGHT);
            player.getPlayerState().setCurLight(2);
            optionOn(PlayerOptionEnum.OP_view_yellow_light);

            data.mapInfo(GRID);

            assertEquals(GridLightLevel.LIGHTING_TORCH, data.getLighting());
        }
    }

    @Nested
    @DisplayName("traps")
    class Traps {

        @Test
        @DisplayName("an armed player trap on a remembered SQUARE_TRAP grid is shown")
        void armedTrapShown() throws Exception {
            Trap trap = trap(0, TrapEnum.TRF_TRAP);
            known.getSquare(GRID).getTraps().add(trap);
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);

            data.mapInfo(GRID);

            assertSame(trap, data.getTrap());
        }

        @Test
        @DisplayName("glyphs and webs are shown as well as traps")
        void glyphAndWeb() throws Exception {
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);
            Trap glyph = trap(0, TrapEnum.TRF_GLYPH);
            known.getSquare(GRID).getTraps().add(glyph);
            data.mapInfo(GRID);
            assertSame(glyph, data.getTrap());

            known.getSquare(GRID).getTraps().clear();
            Trap web = trap(0, TrapEnum.TRF_WEB);
            known.getSquare(GRID).getTraps().add(web);
            data.mapInfo(GRID);
            assertSame(web, data.getTrap());
        }

        @Test
        @DisplayName("a disabled trap (timeout above 0) is skipped and the next armed one is shown")
        void disabledSkipped() throws Exception {
            Trap disabled = trap(3, TrapEnum.TRF_TRAP);
            Trap armed = trap(0, TrapEnum.TRF_TRAP);
            known.getSquare(GRID).getTraps().addAll(List.of(disabled, armed));
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);

            data.mapInfo(GRID);

            assertSame(armed, data.getTrap());
        }

        @Test
        @DisplayName("only the first qualifying trap is taken")
        void firstOnly() throws Exception {
            Trap first = trap(0, TrapEnum.TRF_TRAP);
            Trap second = trap(0, TrapEnum.TRF_GLYPH);
            known.getSquare(GRID).getTraps().addAll(List.of(first, second));
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);

            data.mapInfo(GRID);

            assertSame(first, data.getTrap());
        }

        @Test
        @DisplayName("a trap that is not a trap, glyph or web is not shown")
        void otherKindNotShown() throws Exception {
            known.getSquare(GRID).getTraps().add(trap(0, TrapEnum.TRF_VISIBLE));
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);

            data.mapInfo(GRID);

            assertNull(data.getTrap());
        }

        @Test
        @DisplayName("without SQUARE_TRAP on the remembered grid, the trap is still shown: C tests square_trap, the list head")
        void noTrapFlag() throws Exception {
            Trap trap = trap(0, TrapEnum.TRF_TRAP);
            known.getSquare(GRID).getTraps().add(trap);

            data.mapInfo(GRID);

            assertSame(trap, data.getTrap());
        }

        @Test
        @DisplayName("SQUARE_TRAP on but no trap in the list: nothing is shown")
        void flagWithoutTrap() throws Exception {
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);

            data.mapInfo(GRID);

            assertNull(data.getTrap());
        }

        @Test
        @DisplayName("on an unknown grid (remembered FEAT_NONE), nothing is shown")
        void unknownGrid() throws Exception {
            remember(NONE);
            known.getSquare(GRID).getTraps().add(trap(0, TrapEnum.TRF_TRAP));
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);

            data.mapInfo(GRID);

            assertNull(data.getTrap());
        }

        @Test
        @DisplayName("in view, the grid is memorized before the trap test, so a trap on a previously unknown grid is shown")
        void inViewMemorizesBeforeTrapTest() throws Exception {
            level.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_SEEN);
            remember(NONE);
            Trap trap = trap(0, TrapEnum.TRF_TRAP);
            known.getSquare(GRID).getTraps().add(trap);

            data.mapInfo(GRID);

            assertSame(trap, data.getTrap());
        }

        @Test
        @DisplayName("a second call starts with no trap")
        void resetBetweenCalls() throws Exception {
            known.getSquare(GRID).getTraps().add(trap(0, TrapEnum.TRF_TRAP));
            known.getSquare(GRID).sqInfoOn(SquareEnum.SQUARE_TRAP);
            data.mapInfo(GRID);

            data.mapInfo(Loc.row(1).col(1));

            assertNull(data.getTrap());
        }
    }

    @Nested
    @DisplayName("objects")
    class Objects {

        @Test
        @DisplayName("unknown gold sets unseen money only")
        void unknownGold() throws Exception {
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownGoldKind));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isUnseenMoney()),
                    () -> assertFalse(data.isUnseenObjects()),
                    () -> assertNull(data.getFirstKind()));
        }

        @Test
        @DisplayName("an unknown item sets unseen object only")
        void unknownItem() throws Exception {
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownItemKind));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isUnseenObjects()),
                    () -> assertFalse(data.isUnseenMoney()),
                    () -> assertNull(data.getFirstKind()));
        }

        @Test
        @DisplayName("one known object is the first kind, with no pile")
        void oneObject() throws Exception {
            ObjectKind kind = new ObjectKind();
            known.getSquare(GRID).getObjectPile().insert(item(kind));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertSame(kind, data.getFirstKind()),
                    () -> assertFalse(data.isMultipleObjects()));
        }

        @Test
        @DisplayName("two known objects make a pile")
        void twoObjects() throws Exception {
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertNotNull(data.getFirstKind()),
                    () -> assertTrue(data.isMultipleObjects()));
        }

        @Test
        @DisplayName("unaware objects do not count towards a pile")
        void unawareNotAPile() throws Exception {
            ObjectKind kind = new ObjectKind();
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownItemKind));
            known.getSquare(GRID).getObjectPile().insert(item(kind));
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownGoldKind));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertSame(kind, data.getFirstKind()),
                    () -> assertFalse(data.isMultipleObjects()),
                    () -> assertTrue(data.isUnseenObjects()),
                    () -> assertTrue(data.isUnseenMoney()));
        }

        @Test
        @DisplayName("objects on the live level the player does not remember are not shown")
        void liveObjectsIgnored() throws Exception {
            level.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));

            data.mapInfo(GRID);

            assertNull(data.getFirstKind());
        }

        @Test
        @DisplayName("the pile is walked head first: the most recently inserted object is the first kind")
        void headIsFirstKind() throws Exception {
            ObjectKind older = new ObjectKind();
            ObjectKind newer = new ObjectKind();
            known.getSquare(GRID).getObjectPile().insert(item(older));
            known.getSquare(GRID).getObjectPile().insert(item(newer));

            data.mapInfo(GRID);

            assertSame(newer, data.getFirstKind());
        }

        @Test
        @DisplayName("the walk stops at the second known object, so an unaware object behind it is not flagged")
        void walkStopsAtSecondKnown() throws Exception {
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownGoldKind));
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownItemKind));
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isMultipleObjects()),
                    () -> assertFalse(data.isUnseenObjects()),
                    () -> assertFalse(data.isUnseenMoney()));
        }

        @Test
        @DisplayName("an unaware object ahead of the second known object is still flagged")
        void unawareBeforeTheBreakIsFlagged() throws Exception {
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownGoldKind));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isMultipleObjects()),
                    () -> assertTrue(data.isUnseenMoney()));
        }

        @Test
        @Disabled("ObjectIgnore.ignoreKnownItemOk is a stub that always answers false")
        @DisplayName("an ignored known object stays hidden")
        void ignoredHidden() {
            fail("write once ignoreKnownItemOk is ported");
        }

        @Test
        @DisplayName("a second call starts with no objects")
        void resetBetweenCalls() throws Exception {
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownGoldKind));
            known.getSquare(GRID).getObjectPile().insert(item(ObjectRegistry.unknownItemKind));
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));
            data.mapInfo(GRID);

            data.mapInfo(Loc.row(1).col(1));

            assertAll(
                    () -> assertNull(data.getFirstKind()),
                    () -> assertFalse(data.isMultipleObjects()),
                    () -> assertFalse(data.isUnseenObjects()),
                    () -> assertFalse(data.isUnseenMoney()));
        }
    }

    @Nested
    @DisplayName("monsters and the player")
    class Occupants {

        @Test
        @DisplayName("a visible monster is shown")
        void visibleMonster() throws Exception {
            Monster mon = placeMonster(true);

            data.mapInfo(GRID);

            assertSame(mon, data.getMonster());
        }

        @Test
        @DisplayName("a monster that is not visible is dropped")
        void invisibleMonster() throws Exception {
            placeMonster(false);

            data.mapInfo(GRID);

            assertNull(data.getMonster());
        }

        @Test
        @DisplayName("the player's grid is flagged, with no monster")
        void playerGrid() throws Exception {
            level.getSquare(GRID).setMonsterIndex(-1);

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isPlayer()),
                    () -> assertNull(data.getMonster()));
        }
    }

    @Nested
    @DisplayName("hallucination")
    class Hallucination {

        @BeforeEach
        void hallucinate() {
            player.putTimed(TimedEffect.TMD_IMAGE, 10);
        }

        @Test
        @DisplayName("with a visible monster, hallucination stays on and no draw is made")
        void realMonsterKeepsHallucination() throws Exception {
            Monster mon = placeMonster(true);

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isHallucinate()),
                    () -> assertSame(mon, data.getMonster()),
                    () -> assertEquals(0, data.getMonsterIndex()));
        }

        @Test
        @DisplayName("with a known object, hallucination stays on")
        void realObjectKeepsHallucination() throws Exception {
            known.getSquare(GRID).getObjectPile().insert(item(new ObjectKind()));

            data.mapInfo(GRID);

            assertTrue(data.isHallucinate());
        }

        @Test
        @DisplayName("first one_in_(128) succeeds: a monster is invented (marker 1)")
        void inventsMonster() throws Exception {
            RandomValueUtils.stateInit(seedFor(true));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isHallucinate()),
                    () -> assertEquals(1, data.getMonsterIndex()),
                    () -> assertNull(data.getFirstKind()));
        }

        @Test
        @DisplayName("first one_in_(128) fails and the second succeeds: the first kind is invented")
        void inventsObject() throws Exception {
            RandomValueUtils.stateInit(seedFor(false, true));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isHallucinate()),
                    () -> assertEquals(0, data.getMonsterIndex()),
                    () -> assertSame(firstRegistered, data.getFirstKind()));
        }

        @Test
        @DisplayName("both one_in_(128) fail: hallucination is switched off for the grid")
        void neitherDraw() throws Exception {
            RandomValueUtils.stateInit(seedFor(false, false));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertFalse(data.isHallucinate()),
                    () -> assertEquals(0, data.getMonsterIndex()),
                    () -> assertNull(data.getFirstKind()));
        }

        @Test
        @DisplayName("on a remembered FEAT_PERM grid nothing is invented, even when both draws succeed")
        void permanentWall() throws Exception {
            remember(PERM);
            RandomValueUtils.stateInit(seedFor(true, true));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertFalse(data.isHallucinate()),
                    () -> assertEquals(0, data.getMonsterIndex()),
                    () -> assertNull(data.getFirstKind()));
        }

        @Test
        @DisplayName("a remembered staircase (PERMANENT but not FEAT_PERM) can still invent a monster")
        void staircaseInventsMonster() throws Exception {
            remember(STAIRS);
            RandomValueUtils.stateInit(seedFor(true));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isHallucinate()),
                    () -> assertEquals(1, data.getMonsterIndex()));
        }

        @Test
        @DisplayName("a remembered staircase can still invent an object")
        void staircaseInventsObject() throws Exception {
            remember(STAIRS);
            RandomValueUtils.stateInit(seedFor(false, true));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertTrue(data.isHallucinate()),
                    () -> assertSame(firstRegistered, data.getFirstKind()));
        }

        @Test
        @DisplayName("an invisible monster is dropped before the draw, so a monster can still be invented")
        void invisibleMonsterDoesNotBlockTheDraw() throws Exception {
            placeMonster(false);
            RandomValueUtils.stateInit(seedFor(true));

            data.mapInfo(GRID);

            assertAll(
                    () -> assertNull(data.getMonster()),
                    () -> assertTrue(data.isHallucinate()),
                    () -> assertEquals(1, data.getMonsterIndex()));
        }

        @Test
        @DisplayName("an invented monster's marker is cleared on the next call, as C's m_idx is")
        void markerReset() throws Exception {
            RandomValueUtils.stateInit(seedFor(true));
            data.mapInfo(GRID);
            player.putTimed(TimedEffect.TMD_IMAGE, 0);

            data.mapInfo(GRID);

            assertAll(
                    () -> assertFalse(data.isHallucinate()),
                    () -> assertEquals(0, data.getMonsterIndex()));
        }
    }
}
