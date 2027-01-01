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

package uk.co.jackoftradesltd.frontend.ui;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.ChannelEntryFlag;
import uk.co.jackoftradesltd.channel.globals.ChannelRegistry;
import uk.co.jackoftradesltd.channel.messages.data.PlayerCharSheetView;
import uk.co.jackoftradesltd.channel.messages.data.PlayerEventStatusUpdate;
import uk.co.jackoftradesltd.channel.messages.data.PlayerStatusView;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryCategory;
import uk.co.jackoftradesltd.frontend.globals.UIGlobals;
import uk.co.jackoftradesltd.frontend.screen.Term;
import uk.co.jackoftradesltd.frontend.screen.TermData;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;
import uk.co.jackoftradesltd.frontend.ui.output.OutputRegion;
import uk.co.jackoftradesltd.frontend.ui.player.CharSheetConfig;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.objects.enums.EquipmentSlotsEnum;
import uk.co.jackoftradesltd.middle.player.EquipSlot;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.Bodies;
import uk.co.jackoftradesltd.testsupport.CalcBonusesFixture;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link UIPlayer#haveValidCharSheetConfig()} against C's
 * {@code have_valid_char_sheet_config} ({@code [C] ui-player.c}), and, in the nested classes,
 * the rest of {@link UIPlayer} against the C function each one ports.
 *
 * <p>C's check has exactly two outcomes to prove: no config at all fails outright, and an
 * existing config fails the moment its cached {@code res_cols} stops matching
 * {@code res_nlabel + 1 + player->body.count}. Both fields and the method itself are private, so
 * every test reaches them by reflection rather than through a port-provided setter that does not
 * exist.
 *
 * <p>The interesting case is a body-count change after the layout was cached, standing in for a
 * race switch mid-game. The humanoid body from
 * {@link SeededPlayerRegistry#humanoidBody()} gives a known count of twelve slots for the
 * ordinary-path tests; the staleness test swaps that for a differently-sized body once a config
 * has already been cached against the original.
 *
 * <p>Class UIPlayerTest coded on 260911, commented in full on 260911, comment updated on 270101.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
class UIPlayerTest {

    /**
     * The object under test.
     */
    private UIPlayer uiPlayer;

    /**
     * The current player, twelve equipment slots per {@link SeededPlayerRegistry#humanoidBody()}.
     */
    private Player player;

    /**
     * A fresh player and a fresh {@link UIPlayer}, with the player installed as the current game's
     * player so {@code GameState.getPlayer().getPlayerBody().getCount()} resolves the way C's
     * {@code player->body.count} does.
     *
     * @throws Exception if a fixture field cannot be reached
     */
    @BeforeEach
    void setUp() throws Exception {
        uiPlayer = new UIPlayer();
        player = CalcBonusesFixture.plainCharacter().player();
        GameState.setPlayer(player);
    }

    /**
     * Clears the player back out of the shared game state so this test cannot leak one into a
     * class that runs after it.
     */
    @AfterEach
    void tearDown() {
        GameState.setPlayer(null);
    }

    /**
     * Writes {@link UIPlayer}'s private {@code cachedConfig} field.
     *
     * @param config the config to install, or {@code null}
     * @throws Exception if the field cannot be reached
     */
    private void setCachedConfig(CharSheetConfig config) throws Exception {
        Field field = UIPlayer.class.getDeclaredField("cachedConfig");
        field.setAccessible(true);
        field.set(uiPlayer, config);
    }

    /**
     * Builds a {@link CharSheetConfig} with only the two fields the check reads.
     *
     * @param resNLabel the cached label width
     * @param resCols   the cached resistance-panel column count
     * @return the config
     * @throws Exception if a field cannot be reached
     */
    private CharSheetConfig configWith(int resNLabel, int resCols) throws Exception {
        CharSheetConfig config = new CharSheetConfig();
        Field nLabelField = CharSheetConfig.class.getDeclaredField("resNLabel");
        nLabelField.setAccessible(true);
        nLabelField.set(config, resNLabel);
        Field colsField = CharSheetConfig.class.getDeclaredField("resCols");
        colsField.setAccessible(true);
        colsField.set(config, resCols);
        return config;
    }

    /**
     * Replaces the current player's body with one of a chosen slot count, the stand-in for a race
     * switch changing {@code player->body.count} out from under a cached layout.
     *
     * @param slotCount the number of slots the replacement body should have
     */
    private void setPlayerBodySlotCount(int slotCount) {
        List<EquipSlot> slots = new ArrayList<>();
        for (int i = 0; i < slotCount; i++) {
            slots.add(new EquipSlot(EquipmentSlotsEnum.EQUIP_WEAPON, "slot" + i));
        }
        player.setBody(Bodies.of("Test", slots));
    }

    /**
     * Invokes the private method under test.
     *
     * @return its result
     * @throws Exception if the method cannot be reached or throws
     */
    private boolean invoke() throws Exception {
        Method method = UIPlayer.class.getDeclaredMethod("haveValidCharSheetConfig");
        method.setAccessible(true);
        return (boolean) method.invoke(uiPlayer);
    }

    /**
     * Runs {@code call} as if the computer were set to another language, then puts the setting
     * back.
     *
     * <p>Function inLocale coded on 270101, commented in full on 270101.
     *
     * @param tag  the language tag, such as {@code "ar-EG"}, whose numbers use Arabic digits
     * @param call what to run
     * @param <T>  the type of its result
     * @return the result of {@code call}
     * @throws Exception if {@code call} throws
     */
    private static <T> T inLocale(String tag, Callable<T> call) throws Exception {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag(tag));
            return call.call();
        } finally {
            Locale.setDefault(saved);
        }
    }

    /**
     * No layout has ever been cached — C's {@code !cached_config} branch.
     */
    @Nested
    @DisplayName("with no cached config")
    class NoCachedConfig {

        /**
         * A freshly constructed {@link UIPlayer} starts with a {@code null} cache and reports it
         * as invalid, without looking at the player at all.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("reports invalid")
        void reportsInvalid() throws Exception {
            assertFalse(invoke());
        }
    }

    /**
     * A cached layout whose {@code res_cols} still agrees with the current player's body.
     */
    @Nested
    @DisplayName("with a cache matching the current body")
    class MatchingCache {

        /**
         * The ordinary path: {@code res_cols} equal to {@code res_nlabel + 1 + body.count} for the
         * twelve-slot humanoid body reports valid, exactly as C's equality test would.
         *
         * @throws Exception if a fixture field cannot be reached
         */
        @Test
        @DisplayName("reports valid")
        void reportsValid() throws Exception {
            setCachedConfig(configWith(6, 6 + 1 + 12));

            assertTrue(invoke());
        }

        /**
         * {@code res_nlabel} of zero is not special-cased in C's formula, so a config built with a
         * zero label width and the matching column count is just as valid as any other.
         *
         * @throws Exception if a fixture field cannot be reached
         */
        @Test
        @DisplayName("reports valid when res_nlabel is zero")
        void reportsValidWithZeroLabelWidth() throws Exception {
            setCachedConfig(configWith(0, 0 + 1 + 12));

            assertTrue(invoke());
        }
    }

    /**
     * A cached layout whose {@code res_cols} no longer agrees with the current player's body.
     */
    @Nested
    @DisplayName("with a cache that disagrees with the current body")
    class MismatchedCache {

        /**
         * One column too many fails the equality test, the same as it would in C.
         *
         * @throws Exception if a fixture field cannot be reached
         */
        @Test
        @DisplayName("reports invalid when res_cols is one too high")
        void reportsInvalidWhenTooHigh() throws Exception {
            setCachedConfig(configWith(6, 6 + 1 + 12 + 1));

            assertFalse(invoke());
        }

        /**
         * One column too few fails the same way.
         *
         * @throws Exception if a fixture field cannot be reached
         */
        @Test
        @DisplayName("reports invalid when res_cols is one too low")
        void reportsInvalidWhenTooLow() throws Exception {
            setCachedConfig(configWith(6, 6 + 1 + 12 - 1));

            assertFalse(invoke());
        }

        /**
         * The layout was cached for the player's body as it stood, then the body changed shape —
         * standing in for a race switch mid-game, which can bring a different equipment slot count.
         * The cache is now stale and must fail even though nothing about the config itself was
         * touched.
         *
         * @throws Exception if a fixture field cannot be reached
         */
        @Test
        @DisplayName("reports invalid once the player's body slot count changes underneath it")
        void reportsInvalidAfterBodyChanges() throws Exception {
            setCachedConfig(configWith(6, 6 + 1 + 12));
            assertTrue(invoke());

            setPlayerBodySlotCount(3);

            assertFalse(invoke());
        }
    }

    /**
     * Tests {@link UIPlayer#getUIEntryLabel(UIEntry, int, boolean, String)} against C's
     * {@code get_ui_entry_label} ({@code [C] ui-entry.c}).
     *
     * <p>Expected values are derived from the C source directly: the no-op guard for a
     * {@code length} of zero or less, the empty text for a {@code length} of one, the
     * shortened/full label cutoff (against {@code UIRegistry.MAX_SHORTENED == 10}), the
     * {@code length - 1 - n} padding counts, and the {@code length - 1} truncation width. The
     * method is private, so every test reaches it by reflection.
     *
     * <p>Class GetUIEntryLabel coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("getUIEntryLabel")
    class GetUIEntryLabel {

        /**
         * Builds a minimal {@link UIEntry} carrying only the default-width label the test needs;
         * every other constructor argument is irrelevant to label formatting.
         *
         * @param label the default-width label text
         * @return the entry
         */
        private UIEntry entryWithLabel(String label) {
            return new UIEntry("test", null, null, null, null, null, List.of(), 0, null, null,
                    "desc", label, null, null);
        }

        /**
         * Invokes the private method under test.
         *
         * @param entry   the entry to format a label for
         * @param length  the desired content width, including C's reserved terminator slot
         * @param padLeft which side to pad on when the source text is shorter than requested
         * @param label   the fallback value for a zero-or-less length
         * @return the formatted label
         * @throws Exception if the method cannot be reached or throws
         */
        private String invoke(UIEntry entry, int length, boolean padLeft, String label) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("getUIEntryLabel", UIEntry.class,
                    int.class, boolean.class, String.class);
            method.setAccessible(true);
            return (String) method.invoke(uiPlayer, entry, length, padLeft, label);
        }

        /**
         * A {@code length} of zero is C's no-op guard ({@code length <= 0}) — the fallback
         * {@code label} comes back unchanged and the entry is never consulted.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the fallback label unchanged when length is zero")
        void returnsFallbackWhenLengthZero() throws Exception {
            assertEquals("unchanged", invoke(entryWithLabel("Fire"), 0, true, "unchanged"));
        }

        /**
         * A negative {@code length} hits the same C guard as zero.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the fallback label unchanged when length is negative")
        void returnsFallbackWhenLengthNegative() throws Exception {
            assertEquals("unchanged", invoke(entryWithLabel("Fire"), -3, true, "unchanged"));
        }

        /**
         * A {@code length} of one stands in for C's single null-only buffer.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the empty string when length is one")
        void returnsEmptyWhenLengthOne() throws Exception {
            assertEquals("", invoke(entryWithLabel("Fire"), 1, true, "unchanged"));
        }

        /**
         * {@code length <= MAX_SHORTENED + 1} selects the shortened-label slot at index
         * {@code length - 2}, then pads it on the left with {@code length - 1 - n} spaces.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("uses the shortened label and left-pads when length is within MAX_SHORTENED + 1")
        void usesShortenedLabelWithLeftPadding() throws Exception {
            UIEntry entry = entryWithLabel("should not be used");
            entry.setShortenedLabel(2, "Ac");

            assertEquals(" Ac", invoke(entry, 4, true, "unused"));
        }

        /**
         * Same shortened-label selection, right-padded instead: {@code length - 1 - n} trailing
         * spaces rather than leading ones.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("right-pads when padLeft is false")
        void usesShortenedLabelWithRightPadding() throws Exception {
            UIEntry entry = entryWithLabel("should not be used");
            entry.setShortenedLabel(2, "Ac");

            assertEquals("Ac ", invoke(entry, 4, false, "unused"));
        }

        /**
         * At the boundary {@code length == MAX_SHORTENED + 1 == 11}, the shortened-label slot at
         * index 9 is still used, not the default-width label.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("still uses the shortened label at the MAX_SHORTENED + 1 boundary")
        void usesShortenedLabelAtBoundary() throws Exception {
            UIEntry entry = entryWithLabel("should not be used");
            entry.setShortenedLabel(9, "Confuse");

            assertEquals("   Confuse", invoke(entry, 11, true, "unused"));
        }

        /**
         * One past the boundary, {@code length == MAX_SHORTENED + 2 == 12}, switches to the
         * default-width label.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("uses the default-width label just past the MAX_SHORTENED + 1 boundary")
        void usesDefaultLabelPastBoundary() throws Exception {
            UIEntry entry = entryWithLabel("Nether");

            assertEquals("     Nether", invoke(entry, 12, true, "unused"));
        }

        /**
         * The source text is longer than the requested content width ({@code numChars >=
         * length - 1}), so it is truncated to exactly {@code length - 1} characters.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("truncates to length minus one when the source text is too long")
        void truncatesWhenSourceTooLong() throws Exception {
            UIEntry entry = entryWithLabel("should not be used");
            entry.setShortenedLabel(2, "Poison");

            assertEquals("Poi", invoke(entry, 4, true, "unused"));
        }

        /**
         * The boundary between padding and truncation: source text exactly {@code length - 1}
         * characters long takes the truncation branch in C ({@code n < length - 1} is false) but
         * comes back whole, since truncating to its own length changes nothing.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the source text unchanged when it exactly fills length minus one")
        void returnsWholeTextAtExactWidth() throws Exception {
            UIEntry entry = entryWithLabel("should not be used");
            entry.setShortenedLabel(3, "Acid");

            assertEquals("Acid", invoke(entry, 5, true, "unused"));
        }
    }

    /**
     * Tests {@link UIPlayer#configureCharSheet()} against C's {@code configure_char_sheet}
     * ({@code [C] ui-player.c}).
     *
     * <p>Expected values are derived from the C source directly: the {@code STAT_MAX} clamp on
     * stat-modifier entries, the per-region column/row/width formulas and the 22/20 row-fit clamp,
     * and the requirement that {@code resists_by_region[i]} retain every matching entry for region
     * {@code i}, not just the last one. The method and {@link UIPlayer#cachedConfig}
     * are both private, so every test reaches them by reflection. {@link UIRegistry}'s entries are
     * reset to empty before and after each test, the same convention {@code UIEntryCodeTest} uses,
     * rather than saved and restored — {@link UIRegistry#getUIEntries()} throws if the registry's
     * backing list is ever read before something has called {@link UIRegistry#setUIEntries}, so
     * capturing "whatever was there before" is not safe this early in a suite run.
     * {@link PlayerEventStatusUpdate}'s cached body count has no such hazard and is saved and
     * restored properly, since it is process-wide state this method also reads.
     *
     * <p>Class ConfigureCharSheet coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("configureCharSheet")
    class ConfigureCharSheet {

        private PlayerCharSheetView savedCharSheetView;

        /**
         * Saves the char-sheet cache so this test's body count cannot leak into another test,
         * then clears the UI-entry registry.
         */
        @BeforeEach
        void saveGlobalState() {
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
            UIRegistry.setUIEntries(List.of());
        }

        /**
         * Restores the char-sheet cache saved by {@link #saveGlobalState()} and clears the
         * UI-entry registry back to empty.
         */
        @AfterEach
        void restoreGlobalState() {
            UIRegistry.setUIEntries(List.of());
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
        }

        /**
         * Builds a UI entry carrying {@code categories}, with its shortened label at index 4 (the
         * slot {@code getUIEntryLabel} reads for the resistance panel's fixed {@code resNlabel} of
         * 6) set to {@code shortLabel}.
         *
         * @param shortLabel the four-index shortened-label text
         * @param categories the categories this entry belongs to
         * @return the entry
         */
        private UIEntry entry(String shortLabel, UIEntryCategory... categories) {
            return new UIEntry("entry", null, null, null, null, null, List.of(categories), 0, null,
                    new Flag<>(ChannelEntryFlag.class), "test", "unused", shortLabel, "unused2");
        }

        /**
         * @return the {@code "CHAR_SCREEN1"} category every {@code configureCharSheet} predicate
         * requires alongside a region- or stat-modifier-specific one
         */
        private UIEntryCategory charScreen1() {
            return new UIEntryCategory("CHAR_SCREEN1", 0, false);
        }

        /**
         * @param name     the category name
         * @param priority its explicit sort priority
         * @return the category
         */
        private UIEntryCategory category(String name, int priority) {
            return new UIEntryCategory(name, priority, true);
        }

        /**
         * Invokes the private method under test.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        private void invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("configureCharSheet");
            method.setAccessible(true);
            method.invoke(uiPlayer);
        }

        /**
         * Reads {@link UIPlayer}'s private {@code cachedConfig} field after {@link #invoke()}.
         *
         * @return the built config
         * @throws Exception if the field cannot be reached
         */
        private CharSheetConfig cachedConfig() throws Exception {
            Field field = UIPlayer.class.getDeclaredField("cachedConfig");
            field.setAccessible(true);
            return (CharSheetConfig) field.get(uiPlayer);
        }

        /**
         * Reads {@link CharSheetConfig}'s private {@code nStatModEntries} field, which has no
         * public getter.
         *
         * @param config the config to read
         * @return how many stat-modifier entries it holds
         * @throws Exception if the field cannot be reached
         */
        private int nStatModEntries(CharSheetConfig config) throws Exception {
            Field field = CharSheetConfig.class.getDeclaredField("nStatModEntries");
            field.setAccessible(true);
            return (int) field.get(config);
        }

        /**
         * The ordinary path: a handful of entries spread across the stat-modifier list and three
         * of the four resistance-panel regions, with a known player body count. Every region's
         * column/row/width/pageRows formula and entry count is checked against C's formulas
         * directly, and — the case this method's fixes were about — every individual entry within
         * the three-entry "resistances" region is confirmed present with its own label, not just
         * the last one written.
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("lays out regions and retains every entry within a region")
        void laysOutRegionsAndRetainsEveryEntry() throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(12);
            UIRegistry.setUIEntries(List.of(
                    entry("s1", charScreen1(), category("stat_modifiers", 1)),
                    entry("s2", charScreen1(), category("stat_modifiers", 2)),
                    entry("Ac", charScreen1(), category("resistances", 3)),
                    entry("El", charScreen1(), category("resistances", 2)),
                    entry("Fi", charScreen1(), category("resistances", 1)),
                    entry("a1", charScreen1(), category("abilities", 1)),
                    entry("m1", charScreen1(), category("modifiers", 1))
            ));

            invoke();
            CharSheetConfig config = cachedConfig();

            assertEquals(2, nStatModEntries(config));

            assertEquals(6, config.getResNLabel());
            assertEquals(6 + 1 + 12, config.getResCols());

            for (int region = 0; region < 4; region++) {
                assertEquals(region * (config.getResCols() + 1), config.getResRegion(region).getCol());
                assertEquals(2 + 5, config.getResRegion(region).getRow());
                assertEquals(config.getResCols(), config.getResRegion(region).getWidth());
            }

            assertEquals(3, config.getnResistsByRegion(0));
            assertEquals(1, config.getnResistsByRegion(1));
            assertEquals(0, config.getnResistsByRegion(2));
            assertEquals(1, config.getnResistsByRegion(3));

            assertEquals(3, config.getResRows());
            for (int region = 0; region < 4; region++) {
                assertEquals(5, config.getResRegion(region).getPageRows());
            }

            assertEquals("   Ac:", config.getResistsByRegion(0, 0).getLabel());
            assertEquals("   El:", config.getResistsByRegion(0, 1).getLabel());
            assertEquals("   Fi:", config.getResistsByRegion(0, 2).getLabel());
            assertEquals("   a1:", config.getResistsByRegion(1, 0).getLabel());
            assertEquals("   m1:", config.getResistsByRegion(3, 0).getLabel());
        }

        /**
         * More than {@code STAT_MAX} matching stat-modifier entries are clamped to
         * {@code STAT_MAX}, mirroring C's {@code if (n > STAT_MAX) n = STAT_MAX;}
         * in {@code configure_char_sheet} ({@code [C] ui-player.c}).
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("clamps stat-modifier entries to STAT_MAX")
        void clampsStatModEntriesToStatMax() throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(0);
            List<UIEntry> entries = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                entries.add(entry("s" + i, charScreen1(), category("stat_modifiers", i)));
            }
            UIRegistry.setUIEntries(entries);

            invoke();

            assertEquals(5, nStatModEntries(cachedConfig()));
        }

        /**
         * A region whose matching entry count would overflow row 22 once the two rows of chrome
         * below it are added is shortened to {@code 20 - row} instead of kept at its full count —
         * the same 22/20 bounds C applies ({@code [C] ui-player.c}). With
         * {@code row == 2 + STAT_MAX == 7}, twenty matching entries clamp to
         * {@code 20 - 7 == 13}.
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("clamps a region's entry count to fit the display")
        void clampsRegionEntryCountToFitDisplay() throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(0);
            List<UIEntry> entries = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                entries.add(entry("r" + i, charScreen1(), category("resistances", i)));
            }
            UIRegistry.setUIEntries(entries);

            invoke();
            CharSheetConfig config = cachedConfig();

            assertEquals(13, config.getnResistsByRegion(0));
            assertEquals(13, config.getResRows());
            assertEquals(15, config.getResRegion(0).getPageRows());
        }

        /**
         * The edge of C's fit test. A region starts on row 7, so thirteen entries give
         * {@code 13 + 2 + 7 == 22}, which is not above 22 and is kept. Fourteen give 23 and are
         * shortened to {@code 20 - 7 == 13}.
         *
         * <p>Function keepsThirteenEntriesAndCutsFourteen coded on 270101, commented in full on
         * 270101.
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("keeps thirteen entries in a region and cuts fourteen to thirteen")
        void keepsThirteenEntriesAndCutsFourteen() throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(0);
            for (int count : new int[]{13, 14}) {
                List<UIEntry> entries = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    entries.add(entry("r" + i, charScreen1(), category("resistances", i)));
                }
                UIRegistry.setUIEntries(entries);

                invoke();

                assertEquals(13, cachedConfig().getnResistsByRegion(0), count + " entries");
            }
        }

        /**
         * An entry carrying only the region's own category, not {@code "CHAR_SCREEN1"}, is not a
         * match — C's predicate requires both categories ({@code check_for_two_categories},
         * {@code [C] ui-player.c}).
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("excludes entries missing the CHAR_SCREEN1 category")
        void excludesEntriesMissingCharScreen1() throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(0);
            UIRegistry.setUIEntries(List.of(entry("no", category("resistances", 1))));

            invoke();

            assertEquals(0, cachedConfig().getnResistsByRegion(0));
        }
    }

    /**
     * Tests {@link UIPlayer#cnvStat(int, int)} against C's {@code cnv_stat}
     * ({@code [C] ui-display.c}).
     *
     * <p>Expected values are derived from the C source directly: the plain {@code "    %2d"} form
     * at or below 18, the {@code "18/***"} literal at a bonus of 220 or more, the inclusive
     * {@code bonus >= 100} threshold for the three-digit {@code "18/%03d"} form, and the padded
     * {@code " 18/%02d"} form below that. The method is public; the tests call it by reflection, as
     * the rest of this file does.
     *
     * <p>Class CnvStat coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("cnvStat")
    class CnvStat {

        /**
         * Invokes the method under test with the length its callers pass, 32.
         *
         * @param stat the raw stat value to format
         * @return the formatted string
         * @throws Exception if the method cannot be reached or throws
         */
        private String invoke(int stat) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("cnvStat", int.class, int.class);
            method.setAccessible(true);
            return (String) method.invoke(null, stat, 32);
        }

        /**
         * A stat at 18 or below takes C's plain {@code "    %2d"} branch, unrelated to the bonus
         * formatting below it.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats a stat of 18 or below as a plain right-justified number")
        void formatsPlainNumberAtOrBelowEighteen() throws Exception {
            assertEquals("     3", invoke(3));
            assertEquals("    18", invoke(18));
        }

        /**
         * A bonus below 100 pads to two digits with a leading space before the slash.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("pads a bonus below 100 to two digits")
        void padsBonusBelowOneHundred() throws Exception {
            assertEquals(" 18/01", invoke(19));
            assertEquals(" 18/99", invoke(117));
        }

        /**
         * The inclusive threshold C tests with {@code bonus >= 100}: a bonus of exactly 100 takes
         * the three-digit branch, not the padded one.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("switches to three digits at a bonus of exactly 100")
        void switchesToThreeDigitsAtOneHundred() throws Exception {
            assertEquals("18/100", invoke(118));
        }

        /**
         * A bonus above 100 continues in the three-digit form up to the {@code "18/***"} cutoff.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats a bonus above 100 with three digits")
        void formatsBonusAboveOneHundred() throws Exception {
            assertEquals("18/101", invoke(119));
            assertEquals("18/219", invoke(237));
        }

        /**
         * The inclusive {@code bonus >= 220} cutoff collapses to the literal {@code "18/***"}, and
         * stays there for anything higher.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("collapses to the literal cap at a bonus of 220 or more")
        void collapsesToCapAtTwoHundredTwenty() throws Exception {
            assertEquals("18/***", invoke(238));
            assertEquals("18/***", invoke(300));
        }

        /**
         * Invokes the method under test with an explicit output length.
         *
         * @param stat the raw stat value to format
         * @param len  C's {@code out_len}: the buffer size, terminator included
         * @return the formatted string
         * @throws Exception if the method cannot be reached or throws
         */
        private String invoke(int stat, int len) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("cnvStat", int.class, int.class);
            method.setAccessible(true);
            return (String) method.invoke(null, stat, len);
        }

        /**
         * C passes {@code out_len} to {@code strnfmt}, which writes at most {@code out_len - 1}
         * characters and reserves the last byte for the null, so a buffer of seven holds the whole
         * six-character result but a buffer of six drops the last character.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("keeps the whole six characters at len 7 but drops the last at len 6")
        void truncatesToLenMinusOne() throws Exception {
            assertEquals("    18", invoke(18, 7));
            assertEquals("    1", invoke(18, 6));
            assertEquals(" 18/05", invoke(23, 7));
            assertEquals(" 18/0", invoke(23, 6));
            assertEquals("18/100", invoke(118, 7));
            assertEquals("18/10", invoke(118, 6));
            assertEquals("18/***", invoke(300, 7));
            assertEquals("18/**", invoke(300, 6));
        }

        /**
         * The lower bound: a one-byte buffer holds only the terminator, so no characters survive;
         * a two-byte buffer keeps exactly the first character (a space for a plain number).
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("keeps no characters at len 1 and one at len 2")
        void truncatesAtLowestLengths() throws Exception {
            assertEquals("", invoke(18, 1));
            assertEquals(" ", invoke(18, 2));
            assertEquals("1", invoke(118, 2));
        }

        /**
         * A buffer larger than the result changes nothing, so the lengths the callers use (32
         * here, {@code sizeof(buf)} = 80 in C) give the same string as C.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("leaves the result untouched when len exceeds its length")
        void leavesResultUntouchedForLargeLen() throws Exception {
            assertEquals("    18", invoke(18, 32));
            assertEquals("    18", invoke(18, 80));
            assertEquals("18/***", invoke(300, 80));
        }

        /**
         * A non-positive {@code len} makes {@code len - 1} a negative substring bound. C has no
         * equivalent (a zero-size {@code strnfmt} writes nothing), so this records the Java
         * behaviour rather than a C-derived value.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("throws StringIndexOutOfBoundsException when len is zero")
        void throwsWhenLenIsZero() throws Exception {
            java.lang.reflect.InvocationTargetException thrown = assertThrows(
                    java.lang.reflect.InvocationTargetException.class, () -> invoke(18, 0));
            assertTrue(thrown.getCause() instanceof StringIndexOutOfBoundsException);
        }

        /**
         * C formats numbers in its "C" locale whatever the computer is set to, so a computer set to
         * Arabic shows the same digits.
         *
         * <p>Function showsPlainDigitsInAnyLocale coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("shows plain digits on a computer set to Arabic")
        void showsPlainDigitsInAnyLocale() throws Exception {
            assertEquals("    18", inLocale("ar-EG", () -> invoke(18)));
            assertEquals(" 18/05", inLocale("ar-EG", () -> invoke(23)));
            assertEquals("18/100", inLocale("ar-EG", () -> invoke(118)));
        }
    }

    /**
     * Tests {@link UIPlayer#displayPlayerStatInfo()} against C's {@code display_player_stat_info}
     * ({@code [C] ui-player.c}).
     *
     * <p>Expected values are derived from the C source directly: the reduced/normal name choice
     * and the {@code 18 + 100} natural-maximum marker, gated on
     * {@code stat_cur[i] < stat_max[i]} and {@code stat_max[i] == 18+100}, the {@code cnv_stat}
     * formatting of the natural and modified maximum columns, the {@code "%+3d"}
     * race/class/equipment bonus columns, and the drained-only {@code stat_use} column gated on the
     * same comparison a second time. The method is private, so every test reaches it by
     * reflection, and cell contents are read back from the
     * {@link CellGrid} a hand-built {@link Term}/{@link TermData} pair writes into, the same
     * fixture shape {@code TermPutStrTest} uses.
     *
     * <p>The five fixture stats are chosen to each exercise a different combination: index 0
     * (STR) is undrained with an ordinary maximum; index 1 (INT) is drained with the natural
     * maximum exactly at {@code 18 + 100} and a modified maximum past it; index 2 (WIS) is
     * drained but at or below 18 throughout; index 3 (DEX) is undrained with a modified maximum
     * past the {@code "18/***"} cutoff; index 4 (CON) is undrained at the lowest ordinary values.
     *
     * <p>Class DisplayPlayerStatInfo coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("displayPlayerStatInfo")
    class DisplayPlayerStatInfo {

        private static final int WIDTH = 100;
        private static final int HEIGHT = 24;
        private static final int ROW = 2;
        private static final int COL = 42;

        private CellGrid grid;
        private PlayerStatusView savedStatusView;
        private PlayerCharSheetView savedCharSheetView;

        /**
         * Wires a fresh {@link CellGrid}-backed {@link Term} into {@code uiPlayer} via a
         * hand-built {@link TermData} (its private {@code t} field is set directly by
         * reflection, bypassing {@link TermData#termDataLink}, which would make the {@link Term}
         * 80 columns wide, narrower than this grid), then
         * installs a five-stat fixture split across the current {@link PlayerStatusView} (the
         * current/maximum stat arrays) and {@link PlayerCharSheetView} (the four stat-bonus
         * columns plus the drained-use column).
         *
         * @throws Exception if the field cannot be reached
         */
        @BeforeEach
        void arrange() throws Exception {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();

            grid = new CellGrid(HEIGHT, WIDTH);
            Term term = new Term();
            term.termInit(WIDTH, HEIGHT, 1024, new Screen(grid, new ArrayList<>()));

            TermData termData = new TermData();
            Field tField = TermData.class.getDeclaredField("t");
            tField.setAccessible(true);
            tField.set(termData, term);

            uiPlayer.setTermData(termData);

            PlayerEventStatusUpdate.updatePlayerStatusView(new PlayerStatusView(null, null, null,
                    null, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0,
                    new int[]{18, 17, 5, 25, 1},
                    new int[]{18, 118, 10, 25, 1},
                    new String[]{"STR", "INT", "WIS", "DEX", "CON"}, 0, 0, false,
                    false, false, false,
                    false, false, false,
                    false, false, false,
                    0, 0, null, null, null,
                    null, null, null,
                    0, 0, 0, 0));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[]{2, -2, 0, 10, 1},
                    new int[]{-1, 5, 0, -10, -1},
                    new int[]{0, -3, 0, 99, 2},
                    new int[]{19, 137, 10, 258, 1},
                    new int[]{0, 20, 5, 0, 0}, 0, 0, new long[]{}, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, false));
        }

        /**
         * Restores the caches saved by {@link #arrange()}.
         */
        @AfterEach
        void restore() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
        }

        private AngbandDisplayCharacter cell(int row, int col) {
            return grid.get(row, col);
        }

        /**
         * Reads back {@code length} consecutive characters from the grid as a string.
         *
         * @param row    the row to read
         * @param col    the starting column
         * @param length how many characters to read
         * @return the characters at {@code (row, col)} through {@code (row, col + length - 1)}
         */
        private String text(int row, int col, int length) {
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < length; i++) {
                builder.appendCodePoint(cell(row, col + i).getCharacter());
            }
            return builder.toString();
        }

        /**
         * Invokes the private method under test.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        private void invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("displayPlayerStatInfo");
            method.setAccessible(true);
            method.invoke(uiPlayer);
        }

        /**
         * The five column headers, written once above the stat rows regardless of any stat's
         * value.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("writes the column headers above the stat rows")
        void writesColumnHeaders() throws Exception {
            invoke();

            assertEquals("  Self", text(ROW - 1, COL + 5, 6));
            assertEquals(" RB", text(ROW - 1, COL + 12, 3));
            assertEquals(" CB", text(ROW - 1, COL + 16, 3));
            assertEquals(" EB", text(ROW - 1, COL + 20, 3));
            assertEquals("  Best", text(ROW - 1, COL + 24, 6));
        }

        /**
         * An undrained stat ({@code stat_cur == stat_max}) uses the uppercase name and, since its
         * maximum is not {@code 18 + 100}, leaves the marker column holding the name's own
         * trailing colon rather than a {@code "!"}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("uses the uppercase name and no marker when a stat is undrained")
        void usesUppercaseNameWithNoMarkerWhenUndrained() throws Exception {
            invoke();

            assertEquals(UIRegistry.statNames[0], text(ROW, COL, 5));
            assertEquals(':', cell(ROW, COL + 3).getCharacter());
        }

        /**
         * A drained stat ({@code stat_cur < stat_max}) uses the lowercase name; when its maximum
         * is exactly {@code 18 + 100}, the marker write follows the name write and overwrites the
         * name's own trailing colon (both land at {@code col + 3}) with {@code "!"}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("uses the lowercase name and shows the marker when drained at the natural maximum")
        void usesLowercaseNameWithMarkerWhenDrainedAtNaturalMaximum() throws Exception {
            invoke();

            assertEquals(UIRegistry.statReducedNames[1].substring(0, 3) + "! ", text(ROW + 1, COL, 5));
        }

        /**
         * A drained stat whose maximum is not {@code 18 + 100} still takes the lowercase name,
         * but leaves the marker column alone.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("uses the lowercase name and no marker when drained below the natural maximum")
        void usesLowercaseNameWithNoMarkerWhenDrainedBelowNaturalMaximum() throws Exception {
            invoke();

            assertEquals(UIRegistry.statReducedNames[2], text(ROW + 2, COL, 5));
            assertEquals(':', cell(ROW + 2, COL + 3).getCharacter());
        }

        /**
         * The natural-maximum and modified-maximum columns both go through {@link
         * UIPlayer#cnvStat(int, int)}: an ordinary at-or-below-18 value, the exact {@code 18 + 100}
         * boundary, and a value past the {@code "18/***"} cutoff.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats the natural and modified maximum columns via cnvStat")
        void formatsMaximumColumnsViaCnvStat() throws Exception {
            invoke();

            assertEquals("    18", text(ROW, COL + 5, 6));
            assertEquals(" 18/01", text(ROW, COL + 24, 6));

            assertEquals("18/100", text(ROW + 1, COL + 5, 6));
            assertEquals("18/119", text(ROW + 1, COL + 24, 6));

            assertEquals(" 18/07", text(ROW + 3, COL + 5, 6));
            assertEquals("18/***", text(ROW + 3, COL + 24, 6));
        }

        /**
         * The race, class and equipment bonus columns are each formatted as {@code "%+3d"} -
         * positive, negative and zero all fit within three characters, but a two-digit magnitude
         * fills the width with no leading space.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats the race, class and equipment bonus columns as signed three-character numbers")
        void formatsBonusColumnsSigned() throws Exception {
            invoke();

            assertEquals(" +2", text(ROW, COL + 12, 3));
            assertEquals(" -1", text(ROW, COL + 16, 3));
            assertEquals(" +0", text(ROW, COL + 20, 3));

            assertEquals("+10", text(ROW + 3, COL + 12, 3));
            assertEquals("-10", text(ROW + 3, COL + 16, 3));
            assertEquals("+99", text(ROW + 3, COL + 20, 3));
        }

        /**
         * C formats numbers in its "C" locale whatever the computer is set to, so a computer set to
         * Arabic shows the same digits.
         *
         * <p>Function showsPlainDigitsInAnyLocale coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("shows plain digits on a computer set to Arabic")
        void showsPlainDigitsInAnyLocale() throws Exception {
            inLocale("ar-EG", () -> {
                invoke();
                return null;
            });

            assertEquals(" +2", text(ROW, COL + 12, 3));
            assertEquals("-10", text(ROW + 3, COL + 16, 3));
            assertEquals("+99", text(ROW + 3, COL + 20, 3));
        }

        /**
         * The {@code stat_use} column is gated on the same drained comparison as the name
         * column: a drained stat gets its used value via {@link UIPlayer#cnvStat(int, int)}, but an
         * undrained one leaves the column untouched.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("shows the used-value column only for a drained stat")
        void showsUsedValueColumnOnlyWhenDrained() throws Exception {
            invoke();

            assertEquals(" 18/02", text(ROW + 1, COL + 31, 6));
            assertEquals("     5", text(ROW + 2, COL + 31, 6));
            assertNull(cell(ROW, COL + 31));
            assertNull(cell(ROW + 3, COL + 31));
            assertNull(cell(ROW + 4, COL + 31));
        }

        /**
         * Tests the early return in {@link UIPlayer#displayPlayer(UIPlayer.PlayerDisplayMode)}
         * against C's {@code display_player} ({@code [C] src/ui-player.c}), which stops after the
         * screen clear when {@code Term != angband_term[0] && !player->upkeep->playing}.
         *
         * <p>Whether the stat block was drawn is read from the first letter of the first stat's
         * name. The active slot always holds the terminal being drawn to, as C's {@code Term}
         * would, so a guard that compared with the active slot would fail the subwindow case.
         *
         * <p>Class MainTerminalGuard coded on 261230, commented in full on 261230.
         *
         * @author Rowan Crowther
         */
        @Nested
        @DisplayName("displayPlayer's main-terminal guard")
        class MainTerminalGuard {

            private TermData drawnTo;
            private TermData savedMain;
            private TermData savedActive;

            /**
             * Saves both terminal slots, makes the terminal under test the active one, and caches
             * a layout that is valid for the fixture's body so that no rebuild is needed.
             *
             * @throws Exception if a field cannot be reached
             */
            @BeforeEach
            void arrangeSlots() throws Exception {
                savedMain = UIGlobals.getMainTermData();
                savedActive = UIGlobals.getActiveTermData();

                Field field = UIPlayer.class.getDeclaredField("termData");
                field.setAccessible(true);
                drawnTo = (TermData) field.get(uiPlayer);
                UIGlobals.setActiveTermData(drawnTo);

                int bodyCount = PlayerEventStatusUpdate.getPlayerCharSheetView().bodyCount();
                setCachedConfig(configWith(6, 6 + 1 + bodyCount));
            }

            /**
             * Restores both terminal slots.
             */
            @AfterEach
            void restoreSlots() {
                UIGlobals.setMainTermData(savedMain);
                UIGlobals.setActiveTermData(savedActive);
            }

            /**
             * Draws the sheet and reports whether the stat block reached the grid.
             *
             * @param onMain  whether the terminal drawn to is also the main one
             * @param playing C's {@code player->upkeep->playing}
             * @return {@code true} if the first stat's name was drawn
             */
            private boolean draws(boolean onMain, boolean playing) {
                UIGlobals.setMainTermData(onMain ? drawnTo
                        : new TermData());
                PlayerEventStatusUpdate.updatePlayerCharSheetIsPlaying(playing);

                uiPlayer.displayPlayer(UIPlayer.PlayerDisplayMode.DISPLAY_EXTRA);

                AngbandDisplayCharacter first = cell(ROW, COL);
                return first != null && first.getCharacter() == 'S';
            }

            /**
             * The main terminal is drawn to even when the player is not playing.
             */
            @Test
            @DisplayName("draws on the main terminal when not playing")
            void drawsOnMainWhenNotPlaying() {
                assertTrue(draws(true, false));
            }

            /**
             * The main terminal is drawn to while the player is playing.
             */
            @Test
            @DisplayName("draws on the main terminal when playing")
            void drawsOnMainWhenPlaying() {
                assertTrue(draws(true, true));
            }

            /**
             * The one case C stops: a subwindow, with the player not playing.
             */
            @Test
            @DisplayName("draws nothing in a subwindow when not playing")
            void drawsNothingInSubwindowWhenNotPlaying() {
                assertFalse(draws(false, false));
            }

            /**
             * A subwindow is drawn to once the player is playing.
             */
            @Test
            @DisplayName("draws in a subwindow when playing")
            void drawsInSubwindowWhenPlaying() {
                assertTrue(draws(false, true));
            }
        }

        /**
         * Tests what {@link UIPlayer#displayPlayer(UIPlayer.PlayerDisplayMode)} does before and after
         * its guard, against C's {@code display_player} ({@code [C] ui-player.c}): it calls
         * {@code configure_char_sheet} only when {@code have_valid_char_sheet_config} says there is no
         * usable layout, and it draws the stat block in both modes.
         *
         * <p>The fixture gives the player twelve body slots, so a layout is usable when it has
         * {@code 6 + 1 + 12} columns. The sheet is drawn on the main terminal, so the guard never
         * stops it.
         *
         * <p>Class SheetLayout coded on 270101, commented in full on 270101.
         *
         * @author Rowan Crowther
         */
        @Nested
        @DisplayName("displayPlayer's layout and modes")
        class SheetLayout {

            private TermData savedMain;

            /**
             * Makes the terminal under test the main one, empties the UI-entry registry that a
             * rebuild reads, and sets the body count.
             *
             * <p>Function arrangeLayout coded on 270101, commented in full on 270101.
             *
             * @throws Exception if a field cannot be reached
             */
            @BeforeEach
            void arrangeLayout() throws Exception {
                savedMain = UIGlobals.getMainTermData();
                Field field = UIPlayer.class.getDeclaredField("termData");
                field.setAccessible(true);
                UIGlobals.setMainTermData((TermData) field.get(uiPlayer));

                UIRegistry.setUIEntries(List.of());
                PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(12);
            }

            /**
             * Restores the main terminal and leaves the UI-entry registry empty.
             *
             * <p>Function restoreLayout coded on 270101, commented in full on 270101.
             */
            @AfterEach
            void restoreLayout() {
                UIGlobals.setMainTermData(savedMain);
                UIRegistry.setUIEntries(List.of());
            }

            /**
             * Reads {@link UIPlayer}'s private {@code cachedConfig} field.
             *
             * <p>Function cachedConfig coded on 270101, commented in full on 270101.
             *
             * @return the layout held now, or {@code null}
             * @throws Exception if the field cannot be reached
             */
            private CharSheetConfig cachedConfig() throws Exception {
                Field field = UIPlayer.class.getDeclaredField("cachedConfig");
                field.setAccessible(true);
                return (CharSheetConfig) field.get(uiPlayer);
            }

            /**
             * The first draw has no layout, so C builds one.
             *
             * <p>Function buildsAMissingLayout coded on 270101, commented in full on 270101.
             *
             * @throws Exception if a field cannot be reached
             */
            @Test
            @DisplayName("builds the layout when there is none")
            void buildsAMissingLayout() throws Exception {
                setCachedConfig(null);

                uiPlayer.displayPlayer(UIPlayer.PlayerDisplayMode.DISPLAY_EXTRA);

                assertNotNull(cachedConfig());
                assertEquals(6 + 1 + 12, cachedConfig().getResCols());
            }

            /**
             * A layout built for an eleven-slot body does not fit a twelve-slot one, so C replaces
             * it.
             *
             * <p>Function replacesAStaleLayout coded on 270101, commented in full on 270101.
             *
             * @throws Exception if a field cannot be reached
             */
            @Test
            @DisplayName("replaces a layout built for another body")
            void replacesAStaleLayout() throws Exception {
                CharSheetConfig stale = configWith(6, 6 + 1 + 11);
                setCachedConfig(stale);

                uiPlayer.displayPlayer(UIPlayer.PlayerDisplayMode.DISPLAY_EXTRA);

                assertNotSame(stale, cachedConfig());
                assertEquals(6 + 1 + 12, cachedConfig().getResCols());
            }

            /**
             * A layout that fits the body is used again, not rebuilt.
             *
             * <p>Function keepsAUsableLayout coded on 270101, commented in full on 270101.
             *
             * @throws Exception if a field cannot be reached
             */
            @Test
            @DisplayName("keeps a layout that still fits")
            void keepsAUsableLayout() throws Exception {
                CharSheetConfig usable = configWith(6, 6 + 1 + 12);
                setCachedConfig(usable);

                uiPlayer.displayPlayer(UIPlayer.PlayerDisplayMode.DISPLAY_EXTRA);

                assertSame(usable, cachedConfig());
            }

            /**
             * C calls {@code display_player_stat_info} before it looks at the mode, so the full
             * display has the stat block too. The panels C adds to it are not ported, so nothing is
             * checked about them here.
             *
             * <p>Function drawsTheStatBlockInTheFullDisplay coded on 270101, commented in full on
             * 270101.
             */
            @Test
            @DisplayName("draws the stat block in the full display")
            void drawsTheStatBlockInTheFullDisplay() {
                uiPlayer.displayPlayer(UIPlayer.PlayerDisplayMode.DISPLAY_FULL);

                assertEquals(UIRegistry.statNames[0], text(ROW, COL, 5));
                assertEquals("  Best", text(ROW - 1, COL + 24, 6));
            }
        }
    }

    /**
     * Tests {@link UIPlayer.PlayerDisplayMode} against the raw {@code int mode} states C's
     * {@code display_player} switches on and the {@code do_cmd_change_name} toggle that flips between
     * them (both {@code [C] ui-player.c}).
     *
     * <p>C never names its two modes, so there is no C-derived value to compare a mapped
     * {@code int} against; what the port owes C is that there are exactly two states, standing in
     * for C's {@code #define INFO_SCREENS 2}. What each mode draws is covered by
     * {@code SheetLayout} above.
     *
     * <p>Class PlayerDisplayModeEnum coded before 270101, commented in full on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("PlayerDisplayMode")
    class PlayerDisplayModeEnum {

        /**
         * Exactly two modes exist, matching C's {@code INFO_SCREENS} count for the two states
         * {@code do_cmd_change_name} toggles between.
         */
        @Test
        @DisplayName("has exactly two modes")
        void hasExactlyTwoModes() {
            assertEquals(2, UIPlayer.PlayerDisplayMode.values().length);
        }
    }

    /**
     * Tests the private {@code panelAllocate(int)} against C's {@code panel_allocate}
     * ({@code [C] ui-player.c}).
     *
     * <p>C's version {@code mem_zalloc}s a {@code struct panel}, then sets {@code len} to zero,
     * {@code max} to its {@code n} argument, and {@code lines} to a freshly {@code mem_zalloc}'d,
     * {@code max}-element array. The Java port's {@code lines} is instead an empty, growable list
     * rather than a pre-sized array, so these tests check {@code len}/{@code max} against C's exact
     * values and {@code lines} only for non-null emptiness, not element count. Both the returned
     * {@code Panel} and its fields are private, so every test reaches them by reflection.
     *
     * <p>Class PanelAllocate coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("panelAllocate")
    class PanelAllocate {

        /**
         * Invokes the private method under test.
         *
         * @param size the requested panel capacity
         * @return the resulting {@code Panel}, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object invoke(int size) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("panelAllocate", int.class);
            method.setAccessible(true);
            return method.invoke(uiPlayer, size);
        }

        /**
         * Reads an {@code int} field off a returned {@code Panel} by reflection.
         *
         * @param panel     the {@code Panel} instance to read from
         * @param fieldName {@code "len"} or {@code "max"}
         * @return the field's value
         * @throws Exception if the field cannot be reached
         */
        private int readInt(Object panel, String fieldName) throws Exception {
            Field field = panel.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (int) field.get(panel);
        }

        /**
         * Reads the {@code lines} field off a returned {@code Panel} by reflection.
         *
         * @param panel the {@code Panel} instance to read from
         * @return the {@code lines} list
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * C sets {@code len} to zero and {@code max} to its {@code n} argument unconditionally
         * ({@code [C] ui-player.c}).
         *
         * @throws Exception if the method or its fields cannot be reached
         */
        @Test
        @DisplayName("sets max from size and leaves len at zero")
        void setsMaxAndZeroesLen() throws Exception {
            Object panel = invoke(6);
            assertEquals(0, readInt(panel, "len"));
            assertEquals(6, readInt(panel, "max"));
        }

        /**
         * C's {@code lines} pointer is never {@code NULL} after {@code panel_allocate} returns
         * ({@code [C] ui-player.c}); the Java port's list is likewise never {@code null},
         * though it starts at size zero rather than C's {@code max} pre-sized, zeroed slots.
         *
         * @throws Exception if the method or its field cannot be reached
         */
        @Test
        @DisplayName("initialises lines to a non-null, empty list")
        void initialisesEmptyLines() throws Exception {
            Object panel = invoke(6);
            List<?> lines = readLines(panel);
            assertNotNull(lines);
            assertTrue(lines.isEmpty());
        }

        /**
         * Every one of C's five {@code get_panel_*} constructors passes a different {@code n}
         * ({@code [C] ui-player.c}); {@code max} must track each one
         * exactly.
         *
         * @throws Exception if the method or its field cannot be reached
         */
        @Test
        @DisplayName("matches every panel size the C constructors allocate")
        void matchesEveryConstructorSize() throws Exception {
            assertEquals(6, readInt(invoke(6), "max"));
            assertEquals(9, readInt(invoke(9), "max"));
            assertEquals(8, readInt(invoke(8), "max"));
            assertEquals(7, readInt(invoke(7), "max"));
        }

        /**
         * C's {@code mem_zalloc} returns a fresh block on every call, so two calls with the same
         * {@code n} never alias; the Java port must not silently cache or share a {@code Panel}
         * either.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns a fresh Panel on every call rather than a shared instance")
        void returnsDistinctInstances() throws Exception {
            Object first = invoke(6);
            Object second = invoke(6);
            assertNotSame(first, second);
        }

        /**
         * {@code n = 0} is not special-cased in C — {@code mem_zalloc(0)} still returns a valid,
         * zero-length allocation, and {@code len}/{@code max} are set the same way regardless.
         *
         * @throws Exception if the method or its fields cannot be reached
         */
        @Test
        @DisplayName("allocates a zero-capacity panel when size is zero")
        void allocatesZeroCapacity() throws Exception {
            Object panel = invoke(0);
            assertEquals(0, readInt(panel, "len"));
            assertEquals(0, readInt(panel, "max"));
        }
    }

    /**
     * Tests the private {@code Panel.panelLine(ColourEnum, String, String, Object...)} against
     * C's {@code panel_line} ({@code [C] src/ui-player.c}, function {@code panel_line}).
     *
     * <p>Expected values are derived from the C source directly: the {@code assert(p->len !=
     * p->max)} full-panel guard, the direct pass-through of {@code attr}/{@code label} onto the
     * new row, and {@code vstrnfmt}'s silent truncation of the formatted value into the fixed
     * {@code char value[20]} buffer. {@code vstrnfmt} ({@code z-form.c}, function
     * {@code vstrnfmt}) stops appending content once it has written 19 of that buffer's 20 bytes,
     * reserving the last for the null terminator a Java {@link String} does not need, so the
     * content width C ever displays is 19 characters, not 20. {@code Panel} and {@code PanelLine}
     * are both private non-static nested classes, so every test reaches them, and the fields of
     * the rows they produce, by reflection.
     *
     * <p>Class PanelLineMethod coded on 260925, commented in full on 260925.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("Panel.panelLine")
    class PanelLineMethod {

        /**
         * Builds a {@code Panel} of the given capacity via the already-tested
         * {@code panelAllocate}.
         *
         * @param size the panel's capacity
         * @return the {@code Panel} instance, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object allocate(int size) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("panelAllocate", int.class);
            method.setAccessible(true);
            return method.invoke(uiPlayer, size);
        }

        /**
         * Invokes the private method under test. Reflection does not pack trailing positional
         * arguments into a varargs array the way ordinary calls do, so {@code formatArgs} is
         * passed as a single already-built array occupying the method's fourth formal parameter.
         *
         * @param panel      the {@code Panel} to append to
         * @param attribute  the row's display colour
         * @param label      the row's fixed label text
         * @param format     the {@link String#format} pattern for the row's value text
         * @param formatArgs the arguments {@code format} is applied to
         * @throws Exception if the method cannot be reached; any exception it throws is unwrapped
         *                   from the reflective {@link InvocationTargetException} and rethrown
         *                   directly
         */
        private void invoke(Object panel, ColourEnum attribute, String label, String format,
                            Object... formatArgs) throws Exception {
            Method method = panel.getClass().getDeclaredMethod("panelLine", ColourEnum.class,
                    String.class, String.class, Object[].class);
            method.setAccessible(true);
            try {
                method.invoke(panel, new Object[]{attribute, label, format, formatArgs});
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw e;
            }
        }

        /**
         * Reads {@code Panel}'s private {@code len} field.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its current {@code len}
         * @throws Exception if the field cannot be reached
         */
        private int readLen(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("len");
            field.setAccessible(true);
            return (int) field.get(panel);
        }

        /**
         * Reads {@code Panel}'s private {@code lines} field.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its current rows, each a private {@code PanelLine} typed as {@link Object}
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * Reads a {@code PanelLine} row's colour via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code attribute}
         * @throws Exception if the method cannot be reached
         */
        private ColourEnum readAttribute(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getAttribute");
            method.setAccessible(true);
            return (ColourEnum) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's label via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code label}
         * @throws Exception if the method cannot be reached
         */
        private String readLabel(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getLabel");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's value via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code value}
         * @throws Exception if the method cannot be reached
         */
        private String readValue(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getValue");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * The ordinary path: {@code attribute} and {@code label} are stored unchanged, the
         * formatted value is stored whole when it fits, and {@code len} advances by one —
         * mirroring C's {@code pl->attr = attr; pl->label = label;} plus a {@code vstrnfmt} call
         * short enough not to truncate.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("appends a row with attribute, label and formatted value, incrementing len")
        void appendsRowWithAttributeLabelAndFormattedValue() throws Exception {
            Object panel = allocate(3);

            invoke(panel, ColourEnum.COLOUR_LIGHT_BLUE, "HP", "%d/%d", 10, 20);

            assertEquals(1, readLen(panel));
            List<?> lines = readLines(panel);
            assertEquals(1, lines.size());
            Object line = lines.get(0);
            assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, readAttribute(line));
            assertEquals("HP", readLabel(line));
            assertEquals("10/20", readValue(line));
        }

        /**
         * Several calls append in order rather than overwriting a single slot, each advancing
         * {@code len} by one — the Java form of C's {@code p->lines[p->len++]} claiming a fresh
         * slot on every call.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("appends successive rows in call order")
        void appendsSuccessiveRowsInOrder() throws Exception {
            Object panel = allocate(3);

            invoke(panel, ColourEnum.COLOUR_LIGHT_BLUE, "Name", "%s", "Bob");
            invoke(panel, ColourEnum.COLOUR_LIGHT_GREEN, "Race", "%s", "Half-Troll");

            assertEquals(2, readLen(panel));
            List<?> lines = readLines(panel);
            assertEquals("Name", readLabel(lines.get(0)));
            assertEquals("Bob", readValue(lines.get(0)));
            assertEquals("Race", readLabel(lines.get(1)));
            assertEquals("Half-Troll", readValue(lines.get(1)));
        }

        /**
         * A value that formats to exactly 19 characters is stored whole — C's {@code vstrnfmt}
         * only breaks its copy loop once {@code n} reaches {@code max - 1} (19, for the 20-byte
         * buffer), so a 19-character result fills the loop's full budget without ever hitting
         * that break.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("stores a value of exactly nineteen characters unchanged")
        void storesNineteenCharacterValueUnchanged() throws Exception {
            Object panel = allocate(1);
            String nineteenChars = "1234567890123456789";

            invoke(panel, ColourEnum.COLOUR_WHITE, "L", "%s", nineteenChars);

            assertEquals(nineteenChars, readValue(readLines(panel).get(0)));
        }

        /**
         * A value longer than 19 characters is silently cut down to the first 19 — the Java form
         * of C's {@code vstrnfmt} breaking its copy loop as soon as {@code n} reaches
         * {@code max - 1}, leaving the 20th of the buffer's bytes for the null terminator that a
         * Java {@link String} has no need of.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("truncates a value longer than nineteen characters to the first nineteen")
        void truncatesValueLongerThanNineteenCharacters() throws Exception {
            Object panel = allocate(1);

            invoke(panel, ColourEnum.COLOUR_WHITE, "L", "%s", "12345678901234567890123");

            List<?> lines = readLines(panel);
            assertEquals("1234567890123456789", readValue(lines.get(0)));
        }

        /**
         * A full panel ({@code len == max}) refuses the write — the Java form of C's
         * {@code assert(p->len != p->max)}, enforced unconditionally here rather than only in a
         * debug build.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("throws once the panel is full")
        void throwsOncePanelIsFull() throws Exception {
            Object panel = allocate(1);
            invoke(panel, ColourEnum.COLOUR_WHITE, "First", "%s", "fits");

            assertThrows(RuntimeException.class,
                    () -> invoke(panel, ColourEnum.COLOUR_WHITE, "Second", "%s", "overflow"));
        }

        /**
         * A zero-capacity panel is already full before any row is added, matching C's assertion
         * against {@code p->max} regardless of its value.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("throws immediately on a zero-capacity panel")
        void throwsImmediatelyOnZeroCapacityPanel() throws Exception {
            Object panel = allocate(0);

            assertThrows(RuntimeException.class,
                    () -> invoke(panel, ColourEnum.COLOUR_WHITE, "L", "%s", "x"));
        }
    }

    /**
     * Tests the private {@code Panel.space()} against C's {@code panel_space}
     * ({@code [C] src/ui-player.c}, function {@code panel_space}).
     *
     * <p>Expected values are derived from the C source directly: the {@code assert(p->len !=
     * p->max)} full-panel guard C only enforces in a debug build but this port enforces
     * unconditionally, and {@code p->len++} advancing past a slot {@code panel_allocate} has
     * already zeroed to a blank row. {@code Panel} and {@code PanelLine} are both private
     * non-static nested classes, so every test reaches them, and the fields of the rows they
     * produce, by reflection. C never reads a skipped row's {@code attr} or {@code value}
     * ({@code display_panel} continues past it before either is touched), so these tests pin down
     * only the C-derived properties — {@code len}/{@code lines} staying in step, an empty label,
     * and the capacity guard — not this port's particular placeholder colour, which C leaves
     * unspecified.
     *
     * <p>Class SpaceMethod coded on 260926, commented in full on 260926.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("Panel.space")
    class SpaceMethod {

        /**
         * Builds a {@code Panel} of the given capacity via the already-tested
         * {@code panelAllocate}.
         *
         * @param size the panel's capacity
         * @return the {@code Panel} instance, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object allocate(int size) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("panelAllocate", int.class);
            method.setAccessible(true);
            return method.invoke(uiPlayer, size);
        }

        /**
         * Invokes the private {@code panelLine}, used here only to fill rows around a spacer so
         * ordering can be checked.
         *
         * @param panel      the {@code Panel} to append to
         * @param attribute  the row's display colour
         * @param label      the row's fixed label text
         * @param format     the {@link String#format} pattern for the row's value text
         * @param formatArgs the arguments {@code format} is applied to
         * @throws Exception if the method cannot be reached; any exception it throws is unwrapped
         *                   from the reflective {@link InvocationTargetException} and rethrown
         *                   directly
         */
        private void invokePanelLine(Object panel, ColourEnum attribute, String label,
                                     String format, Object... formatArgs) throws Exception {
            Method method = panel.getClass().getDeclaredMethod("panelLine", ColourEnum.class,
                    String.class, String.class, Object[].class);
            method.setAccessible(true);
            try {
                method.invoke(panel, new Object[]{attribute, label, format, formatArgs});
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw e;
            }
        }

        /**
         * Invokes the private method under test.
         *
         * @param panel the {@code Panel} to append the spacer row to
         * @throws Exception if the method cannot be reached; any exception it throws is unwrapped
         *                   from the reflective {@link InvocationTargetException} and rethrown
         *                   directly
         */
        private void invokeSpace(Object panel) throws Exception {
            Method method = panel.getClass().getDeclaredMethod("space");
            method.setAccessible(true);
            try {
                method.invoke(panel);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw e;
            }
        }

        /**
         * Reads {@code Panel}'s private {@code len} field.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its current {@code len}
         * @throws Exception if the field cannot be reached
         */
        private int readLen(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("len");
            field.setAccessible(true);
            return (int) field.get(panel);
        }

        /**
         * Reads {@code Panel}'s private {@code lines} field.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its current rows, each a private {@code PanelLine} typed as {@link Object}
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * Reads a {@code PanelLine} row's label via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code label}
         * @throws Exception if the method cannot be reached
         */
        private String readLabel(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getLabel");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's value via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code value}
         * @throws Exception if the method cannot be reached
         */
        private String readValue(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getValue");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * The ordinary path: one blank row is appended and {@code len} advances by one, mirroring
         * C's {@code p->len++} advancing past an already-zeroed slot. The row's label and value
         * are empty, matching the {@code NULL} label and zeroed {@code value} buffer of that
         * slot — the property a future renderer would need to tell a spacer row apart from a real
         * one.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("appends a blank row and advances len by one")
        void appendsBlankRowAndAdvancesLen() throws Exception {
            Object panel = allocate(2);

            invokeSpace(panel);

            assertEquals(1, readLen(panel));
            List<?> lines = readLines(panel);
            assertEquals(1, lines.size());
            Object line = lines.get(0);
            assertEquals("", readLabel(line));
            assertEquals("", readValue(line));
        }

        /**
         * A row appended after a spacer keeps its own position rather than overwriting the
         * spacer's slot — the Java form of C's {@code panel_line} claiming
         * {@code p->lines[p->len++]}, which after a {@code panel_space} call is the very next
         * array slot, not the one the spacer already advanced past.
         *
         * @throws Exception if a method cannot be reached or throws
         */
        @Test
        @DisplayName("keeps later rows in their own slot after a spacer")
        void keepsLaterRowsInOwnSlotAfterSpacer() throws Exception {
            Object panel = allocate(3);

            invokePanelLine(panel, ColourEnum.COLOUR_LIGHT_GREEN, "Adv Exp", "%s", "1234");
            invokeSpace(panel);
            invokePanelLine(panel, ColourEnum.COLOUR_LIGHT_GREEN, "Gold", "%d", 500);

            assertEquals(3, readLen(panel));
            List<?> lines = readLines(panel);
            assertEquals(3, lines.size());
            assertEquals("Adv Exp", readLabel(lines.get(0)));
            assertEquals("", readLabel(lines.get(1)));
            assertEquals("Gold", readLabel(lines.get(2)));
            assertEquals("500", readValue(lines.get(2)));
        }

        /**
         * A full panel ({@code len == max}) refuses the spacer — the Java form of C's
         * {@code assert(p->len != p->max)}, enforced unconditionally here rather than only in a
         * debug build, the same bound {@code panelLine} enforces.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("throws once the panel is full")
        void throwsOncePanelIsFull() throws Exception {
            Object panel = allocate(1);
            invokeSpace(panel);

            assertThrows(RuntimeException.class, () -> invokeSpace(panel));
        }

        /**
         * A zero-capacity panel is already full before any row is added, matching C's assertion
         * against {@code p->max} regardless of its value.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("throws immediately on a zero-capacity panel")
        void throwsImmediatelyOnZeroCapacityPanel() throws Exception {
            Object panel = allocate(0);

            assertThrows(RuntimeException.class, () -> invokeSpace(panel));
        }
    }

    /**
     * Tests the {@link UIPlayer#UIPlayer()} constructor against C's file-scope {@code panels[]}
     * table ({@code [C] ui-player.c}).
     *
     * <p>Expected values are read straight off C's brace-initialised rows: each entry's
     * {@code region} (col, row, width, page_rows), its {@code align_left} flag, and which of the
     * five {@code get_panel_*} builders it pairs with, in table order. {@link UIPlayer#panels} is
     * private, so every test reaches it by reflection; each entry's builder is confirmed
     * indirectly, by invoking the {@link java.util.function.Supplier} it holds and checking the
     * size of the {@code Panel} it returns.
     *
     * <p>Class Constructor coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("constructor")
    class Constructor {

        private PlayerStatusView savedStatusView;
        private PlayerCharSheetView savedCharSheetView;
        private int savedMaxLevel;

        /**
         * Saves the current global player-view state and {@code PY_MAX_LEVEL}, then installs a
         * minimal, valid fixture — a level of 10 against a fifty-entry {@code expToLevel} table —
         * so invoking each builder in {@link #panels()} (in particular
         * {@link UIPlayer#getPanelMidLeft()}, which reaches {@link UIPlayer#showAdvanceExperience()}
         * and so indexes {@code expToLevel}) has real player state to read rather than whatever a previously run test class happened to leave
         * behind in these process-wide caches.
         */
        @BeforeEach
        void installFixture() {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
            savedMaxLevel = ChannelRegistry.getPYMaxLevel();

            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(new PlayerStatusView(
                    "Test", "Test", "Test", "Test", 10, 50, 0L, 0L, 0L,
                    0, 0, 0, 0, 0, 0,
                    new int[0], new int[0], new String[0],
                    0, 0, false, false, false, false, false, false, false, false, false, false,
                    0, 0, null, null, null, null, null, null,
                    0, 0, 0, 0));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0], 0, 0,
                    new long[50], 100, 0, 0, 0,
                    5, 3, 2, 3, 2, 40, 30, 2, 6, 150, 20,
                    0, 0, 0, 0, 0, 0, 0, 0, false));
        }

        /**
         * Restores the state saved by {@link #installFixture()}.
         */
        @AfterEach
        void restoreFixture() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
            ChannelRegistry.setPYMaxLevel(savedMaxLevel);
        }

        /**
         * Reads {@link UIPlayer}'s private {@code panels} field, freshly built by
         * {@link UIPlayer#UIPlayer()} in {@link #setUp()}.
         *
         * @return the five panel/region pairings, each typed as {@link Object} since
         * {@code PanelRegions} is private
         * @throws Exception if the field cannot be reached
         */
        private Object[] panels() throws Exception {
            Field field = UIPlayer.class.getDeclaredField("panels");
            field.setAccessible(true);
            return (Object[]) field.get(uiPlayer);
        }

        /**
         * Reads a {@code PanelRegions} entry's screen region via its public getter.
         *
         * @param panelRegions the entry, typed as {@link Object} since the class is private
         * @return its {@link OutputRegion}
         * @throws Exception if the method cannot be reached
         */
        private OutputRegion bounds(Object panelRegions) throws Exception {
            Method method = panelRegions.getClass().getDeclaredMethod("getBounds");
            method.setAccessible(true);
            return (OutputRegion) method.invoke(panelRegions);
        }

        /**
         * Reads a {@code PanelRegions} entry's alignment flag via its public getter.
         *
         * @param panelRegions the entry, typed as {@link Object} since the class is private
         * @return {@code true} if this entry aligns flush left
         * @throws Exception if the method cannot be reached
         */
        private boolean alignLeft(Object panelRegions) throws Exception {
            Method method = panelRegions.getClass().getDeclaredMethod("isAlignLeft");
            method.setAccessible(true);
            return (boolean) method.invoke(panelRegions);
        }

        /**
         * Invokes a {@code PanelRegions} entry's builder via its public {@code getPanel()}.
         *
         * @param panelRegions the entry, typed as {@link Object} since the class is private
         * @return the {@code Panel} its builder produces
         * @throws Exception if the method cannot be reached
         */
        private Object panel(Object panelRegions) throws Exception {
            Method method = panelRegions.getClass().getDeclaredMethod("getPanel");
            method.setAccessible(true);
            return method.invoke(panelRegions);
        }

        /**
         * Reads an {@code int} field off a {@code Panel} by reflection.
         *
         * @param panel     the {@code Panel} instance to read from
         * @param fieldName {@code "len"} or {@code "max"}
         * @return the field's value
         * @throws Exception if the field cannot be reached
         */
        private int readInt(Object panel, String fieldName) throws Exception {
            Field field = panel.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (int) field.get(panel);
        }

        /**
         * C's {@code panels[]} table has exactly five rows.
         *
         * @throws Exception if the field cannot be reached
         */
        @Test
        @DisplayName("builds exactly five panel/region pairings")
        void buildsFivePairings() throws Exception {
            assertEquals(5, panels().length);
        }

        /**
         * Each region's col/row/width/page_rows matches C's brace-initialised values, in table
         * order: top-left, misc, mid-left, combat, skills.
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("matches C's five regions in table order")
        void matchesRegionsInTableOrder() throws Exception {
            Object[] panels = panels();
            int[][] expected = {
                    {1, 1, 40, 7},
                    {21, 1, 18, 3},
                    {1, 9, 24, 9},
                    {29, 9, 19, 9},
                    {52, 9, 20, 8}
            };

            for (int i = 0; i < 5; i++) {
                OutputRegion region = bounds(panels[i]);
                assertEquals(expected[i][0], region.getCol(), "index " + i + " col");
                assertEquals(expected[i][1], region.getRow(), "index " + i + " row");
                assertEquals(expected[i][2], region.getWidth(), "index " + i + " width");
                assertEquals(expected[i][3], region.getPageRows(), "index " + i + " pageRows");
            }
        }

        /**
         * Only the top-left entry aligns flush left in C's table; the other four are flush
         * right.
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("aligns only the top-left panel flush left")
        void alignsOnlyTopLeftFlushLeft() throws Exception {
            Object[] panels = panels();

            assertTrue(alignLeft(panels[0]));
            for (int i = 1; i < 5; i++) {
                assertFalse(alignLeft(panels[i]), "index " + i);
            }
        }

        /**
         * Each region is paired with its own builder, in C's table order: {@code getPanelTopLeft}
         * (which allocates a six-row {@code Panel}) at index 0, {@code getPanelMisc} (which
         * allocates a seven-row {@code Panel}) at index 1, {@code getPanelMidLeft} (which
         * allocates a nine-row {@code Panel}) at index 2, {@code getPanelCombat} (which also
         * allocates a nine-row {@code Panel}) at index 3, and {@code getPanelSkills} (which
         * allocates an eight-row {@code Panel}) at index 4.
         *
         * @throws Exception if a field or method cannot be reached
         */
        @Test
        @DisplayName("pairs each region with its own C-matching builder")
        void pairsEachRegionWithItsOwnBuilder() throws Exception {
            Object[] panels = panels();

            Object topLeft = panel(panels[0]);
            assertNotNull(topLeft);
            assertEquals(6, readInt(topLeft, "max"));

            Object misc = panel(panels[1]);
            assertNotNull(misc);
            assertEquals(7, readInt(misc, "max"));

            Object midLeft = panel(panels[2]);
            assertNotNull(midLeft);
            assertEquals(9, readInt(midLeft, "max"));

            Object combat = panel(panels[3]);
            assertNotNull(combat);
            assertEquals(9, readInt(combat, "max"));

            Object skills = panel(panels[4]);
            assertNotNull(skills);
            assertEquals(8, readInt(skills, "max"));
        }
    }

    /**
     * Tests {@link UIPlayer#weightRemaining()} against C's {@code weight_remaining}
     * ({@code [C] player-calcs.c}).
     *
     * <p>Expected values are computed directly from C's formula, {@code 60 * weightLimit -
     * totalWeight - 1}: an ordinary case with room to spare, the exact boundary where the result
     * is zero, and an over-burdened case where the result goes negative (C's caller in
     * {@code show_inven}, {@code [C] ui-object.c}, treats a negative result as
     * "overweight" rather than "remaining"). {@code weightLimit} here is C's raw, unscaled
     * {@code adj_str_wgt} table entry, not {@code weight_limit()}'s ×100 figure — see
     * {@link UIPlayer#weightRemaining()}'s own Javadoc. The method is private, so every test
     * reaches it by reflection.
     *
     * <p>Class WeightRemaining coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("weightRemaining")
    class WeightRemaining {

        private PlayerCharSheetView savedCharSheetView;

        /**
         * Saves the char-sheet cache so this test's fixture cannot leak into another test.
         */
        @BeforeEach
        void saveCharSheetView() {
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
        }

        /**
         * Restores the char-sheet cache saved by {@link #saveCharSheetView()}.
         */
        @AfterEach
        void restoreCharSheetView() {
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
        }

        /**
         * Installs a {@link PlayerCharSheetView} carrying only the two fields the method reads.
         *
         * @param weightLimit the raw, unscaled {@code adj_str_wgt} table entry
         * @param totalWeight the total weight carried, in tenth-pounds
         */
        private void installView(int weightLimit, int totalWeight) {
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[]{0, 0, 0, 0, 0}, new int[]{0, 0, 0, 0, 0}, new int[]{0, 0, 0, 0, 0},
                    new int[]{0, 0, 0, 0, 0}, new int[]{0, 0, 0, 0, 0}, totalWeight, weightLimit,
                    new long[]{}, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, false));
        }

        /**
         * Invokes the private method under test.
         *
         * @return its result
         * @throws Exception if the method cannot be reached or throws
         */
        private int invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("weightRemaining");
            method.setAccessible(true);
            return (int) method.invoke(uiPlayer);
        }

        /**
         * The ordinary path: plenty of room left, {@code 60 * 15 - 200 - 1 == 699}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("computes 60 times the weight limit minus total weight minus one")
        void computesTheOrdinaryFormula() throws Exception {
            installView(15, 200);

            assertEquals(699, invoke());
        }

        /**
         * The exact boundary: {@code 60 * 10 - 599 - 1 == 0}, carrying no weight to spare but not
         * yet over.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns exactly zero at the carrying boundary")
        void returnsZeroAtBoundary() throws Exception {
            installView(10, 599);

            assertEquals(0, invoke());
        }

        /**
         * Carrying more than the limit allows drives the result negative — C's caller reads a
         * negative result as "overweight" rather than "remaining".
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("goes negative once total weight exceeds the limit")
        void goesNegativeWhenOverburdened() throws Exception {
            installView(5, 1000);

            assertEquals(-701, invoke());
        }
    }

    /**
     * Tests the private {@code maxColour(int, int)} against C's {@code max_color}
     * ({@code [C] ui-player.c}).
     *
     * <p>C's formula is a single ternary, {@code val < max ? COLOUR_YELLOW : COLOUR_L_GREEN}, so
     * there are exactly three cases worth proving: below the maximum, at it, and above it. The
     * method is overloaded with a {@code (long, long)} sibling, covered separately by
     * {@link MaxColourLong}, that {@link UIPlayer#getPanelMidLeft()} uses for
     * {@code experience()}/{@code maxExperience()} — {@code long} fields on
     * {@link PlayerStatusView}; this class covers only the {@code (int, int)} overload, the one
     * C's {@code get_panel_midleft} uses for {@code player->lev}/{@code max_lev}.
     *
     * <p>Class MaxColour coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("maxColour(int, int)")
    class MaxColour {

        /**
         * Invokes the private method under test.
         *
         * @param val the value being displayed
         * @param max the value's recorded maximum
         * @return the chosen colour
         * @throws Exception if the method cannot be reached or throws
         */
        private ColourEnum invoke(int val, int max) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("maxColour", int.class, int.class);
            method.setAccessible(true);
            return (ColourEnum) method.invoke(uiPlayer, val, max);
        }

        /**
         * A value below its maximum takes C's {@code COLOUR_YELLOW} branch.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns yellow when val is below max")
        void returnsYellowWhenBelowMax() throws Exception {
            assertEquals(ColourEnum.COLOUR_YELLOW, invoke(5, 10));
        }

        /**
         * The boundary: {@code val == max} is not less than {@code max}, so it falls into C's
         * {@code COLOUR_L_GREEN} branch rather than the yellow one.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns light green when val equals max")
        void returnsLightGreenWhenEqualToMax() throws Exception {
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, invoke(10, 10));
        }

        /**
         * A value above its maximum also takes C's {@code COLOUR_L_GREEN} branch.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns light green when val is above max")
        void returnsLightGreenWhenAboveMax() throws Exception {
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, invoke(15, 10));
        }

        /**
         * Negative values are not special-cased in C's ternary; the same {@code val < max} test
         * applies unchanged.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("compares negative values the same way")
        void comparesNegativeValues() throws Exception {
            assertEquals(ColourEnum.COLOUR_YELLOW, invoke(-5, 0));
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, invoke(0, -5));
        }
    }

    /**
     * Tests the private {@code maxColour(long, long)} against C's {@code max_color}
     * ({@code [C] ui-player.c}).
     *
     * <p>C's {@code max_color} only ever takes {@code int} — {@code player->exp} and
     * {@code player->max_exp} are both {@code int32_t} — so this overload has no direct C
     * counterpart of its own; it exists purely because
     * {@link PlayerStatusView#experience()}/{@link PlayerStatusView#maxExperience()} are held as
     * {@code long} on the Java side. The formula is identical to the {@code (int, int)} overload
     * covered by {@link MaxColour}, so this class repeats its three boundary cases and adds one
     * proving the wider type: a pair of values outside {@code int} range, which the {@code (int,
     * int)} overload could not even accept.
     *
     * <p>Class MaxColourLong coded on 260925, commented in full on 260925, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("maxColour(long, long)")
    class MaxColourLong {

        /**
         * Invokes the private method under test.
         *
         * @param val the value being displayed
         * @param max the value's recorded maximum
         * @return the chosen colour
         * @throws Exception if the method cannot be reached or throws
         */
        private ColourEnum invoke(long val, long max) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("maxColour", long.class, long.class);
            method.setAccessible(true);
            return (ColourEnum) method.invoke(uiPlayer, val, max);
        }

        /**
         * A value below its maximum takes C's {@code COLOUR_YELLOW} branch.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns yellow when val is below max")
        void returnsYellowWhenBelowMax() throws Exception {
            assertEquals(ColourEnum.COLOUR_YELLOW, invoke(5L, 10L));
        }

        /**
         * The boundary: {@code val == max} is not less than {@code max}, so it falls into C's
         * {@code COLOUR_L_GREEN} branch rather than the yellow one.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns light green when val equals max")
        void returnsLightGreenWhenEqualToMax() throws Exception {
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, invoke(10L, 10L));
        }

        /**
         * A value above its maximum also takes C's {@code COLOUR_L_GREEN} branch.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns light green when val is above max")
        void returnsLightGreenWhenAboveMax() throws Exception {
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, invoke(15L, 10L));
        }

        /**
         * Negative values are not special-cased in C's ternary; the same {@code val < max} test
         * applies unchanged.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("compares negative values the same way")
        void comparesNegativeValues() throws Exception {
            assertEquals(ColourEnum.COLOUR_YELLOW, invoke(-5L, 0L));
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, invoke(0L, -5L));
        }

        /**
         * Values outside {@code int} range are the one case this overload can reach that the
         * {@code (int, int)} overload cannot; the comparison still behaves identically to C's
         * narrower {@code int} version because the formula never depends on the operand width.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("compares values outside int range the same way")
        void comparesOutOfIntRangeValues() throws Exception {
            long beyondIntMax = (long) Integer.MAX_VALUE + 1_000_000L;
            assertEquals(ColourEnum.COLOUR_YELLOW, invoke(beyondIntMax, beyondIntMax + 1));
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, invoke(beyondIntMax + 1, beyondIntMax));
        }
    }

    /**
     * Tests {@code getPanelTopLeft()} against C's {@code get_panel_topleft}
     * ({@code [C] ui-player.c}, function {@code get_panel_topleft}).
     *
     * <p>C's version allocates a six-row panel and fills it, in order, with Name, Race, Class,
     * Title, HP and SP, each row in {@code COLOUR_L_BLUE}. This installs a {@link SidebarModel}
     * fixture carrying known values for all six, then checks that the returned {@code Panel}'s rows
     * match in order, colour, label and formatted value. {@code Panel} and {@code PanelLine} are
     * both private non-static nested classes, so every test reaches them, and the fields of the
     * rows they produce, by reflection.
     *
     * <p>C takes the Title row's text from {@code show_title} ({@code [C] ui-player.c}), which
     * returns the wizard text, the winner text or the class title. The tests from
     * {@code anOrdinaryCharacterShowsTheClassTitle} down pin that choice; the fixture is a level 15
     * character who is neither a wizard nor a winner.
     *
     * <p>Class GetPanelTopLeft coded on 260925, commented in full on 260926, fixture updated on
     * 260926 to install Name/Race/Class/Title through {@link SidebarModel} rather than
     * {@link PlayerStatusView} once {@code getPanelTopLeft()} migrated its reads the same way,
     * updated on 270101 for the title choice.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("getPanelTopLeft")
    class GetPanelTopLeft {

        private int savedCurrentHp;
        private int savedMaxHp;
        private int savedCurrentSp;
        private int savedMaxSp;
        private String savedTitle;
        private String savedClassName;
        private String savedRaceName;
        private String savedName;
        private boolean savedWizard;
        private boolean savedTotalWinner;
        private int savedLevel;
        private int savedLevelCap;

        /**
         * Saves every {@link SidebarModel} field this method reads so this test's fixture cannot
         * leak into another test, then installs values for all six rows. The wizard and winner flags,
         * the level and the level cap are installed too, because they decide the Title row's text.
         *
         * <p>All six rows come from {@link SidebarModel} rather than {@link PlayerStatusView} — see
         * {@code docs/implementation/260926_change_in_architecture_from_cache_to_messages.md} —
         * which is why this fixture has nothing left to install on {@link PlayerStatusView} at all,
         * unlike the sibling {@code getPanelX} fixtures that still read fields off it.
         *
         * <p>Function installFixture coded before 270101, commented in full on 270101.
         */
        @BeforeEach
        void installFixture() {
            savedCurrentHp = SidebarModel.getCurrentHP();
            savedMaxHp = SidebarModel.getMaxHP();
            savedCurrentSp = SidebarModel.getCurrentSP();
            savedMaxSp = SidebarModel.getMaxSP();
            savedTitle = SidebarModel.getTitle();
            savedClassName = SidebarModel.getClassName();
            savedRaceName = SidebarModel.getRaceName();
            savedName = SidebarModel.getName();
            savedWizard = SidebarModel.isWizard();
            savedTotalWinner = SidebarModel.isTotalWinner();
            savedLevel = SidebarModel.getLevel();
            savedLevelCap = ChannelRegistry.getPYMaxLevel();

            SidebarModel.setName("Legolas");
            SidebarModel.setRaceName("Elf");
            SidebarModel.setClassName("Ranger");
            SidebarModel.setTitle("Rogue");
            SidebarModel.setCurrentHP(42);
            SidebarModel.setMaxHP(50);
            SidebarModel.setCurrentSP(8);
            SidebarModel.setMaxSP(12);
            SidebarModel.setWizard(false);
            SidebarModel.setTotalWinner(false);
            SidebarModel.setLevel(15);
            ChannelRegistry.setPYMaxLevel(50);
        }

        /**
         * Restores everything saved by {@link #installFixture()}.
         *
         * <p>Function restoreFixture coded before 270101, commented in full on 270101.
         */
        @AfterEach
        void restoreFixture() {
            SidebarModel.setCurrentHP(savedCurrentHp);
            SidebarModel.setMaxHP(savedMaxHp);
            SidebarModel.setCurrentSP(savedCurrentSp);
            SidebarModel.setMaxSP(savedMaxSp);
            SidebarModel.setTitle(savedTitle);
            SidebarModel.setClassName(savedClassName);
            SidebarModel.setRaceName(savedRaceName);
            SidebarModel.setName(savedName);
            SidebarModel.setWizard(savedWizard);
            SidebarModel.setTotalWinner(savedTotalWinner);
            SidebarModel.setLevel(savedLevel);
            ChannelRegistry.setPYMaxLevel(savedLevelCap);
        }

        /**
         * Invokes the private method under test.
         *
         * @return the built {@code Panel}, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("getPanelTopLeft");
            method.setAccessible(true);
            return method.invoke(uiPlayer);
        }

        /**
         * Reads the {@code lines} field off a returned {@code Panel} by reflection.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its rows, each a private {@code PanelLine} typed as {@link Object}
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * Reads a {@code PanelLine} row's colour via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code attribute}
         * @throws Exception if the method cannot be reached
         */
        private ColourEnum readAttribute(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getAttribute");
            method.setAccessible(true);
            return (ColourEnum) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's label via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code label}
         * @throws Exception if the method cannot be reached
         */
        private String readLabel(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getLabel");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's value via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code value}
         * @throws Exception if the method cannot be reached
         */
        private String readValue(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getValue");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Six rows, in C's order, each carrying {@code COLOUR_L_BLUE} and the matching field from
         * the installed {@link SidebarModel} fixture.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("builds Name/Race/Class/Title/HP/SP in order, all light blue")
        void buildsSixRowsInOrder() throws Exception {
            Object panel = invoke();
            List<?> lines = readLines(panel);

            assertEquals(6, lines.size());

            String[] expectedLabels = {"Name", "Race", "Class", "Title", "HP", "SP"};
            String[] expectedValues = {"Legolas", "Elf", "Ranger", "Rogue", "42/50", "8/12"};

            for (int i = 0; i < 6; i++) {
                Object line = lines.get(i);
                assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, readAttribute(line), "index " + i + " colour");
                assertEquals(expectedLabels[i], readLabel(line), "index " + i + " label");
                assertEquals(expectedValues[i], readValue(line), "index " + i + " value");
            }
        }

        /**
         * The panel is allocated with room for exactly six rows, matching C's
         * {@code panel_allocate(6)} call.
         *
         * @throws Exception if the method or its field cannot be reached
         */
        @Test
        @DisplayName("allocates a six-row panel")
        void allocatesSixRowCapacity() throws Exception {
            Object panel = invoke();
            Field field = panel.getClass().getDeclaredField("max");
            field.setAccessible(true);
            assertEquals(6, (int) field.get(panel));
        }

        /**
         * Checks that the fourth row is labelled "Title", as in C whatever the title is, and holds
         * the expected text.
         *
         * <p>Function assertTitleRow coded on 270101, commented in full on 270101.
         *
         * @param expected the text C's {@code show_title} ({@code [C] ui-player.c}) returns
         * @throws Exception if the method cannot be reached or throws
         */
        private void assertTitleRow(String expected) throws Exception {
            List<?> lines = readLines(invoke());

            assertEquals(6, lines.size());
            assertEquals("Title", readLabel(lines.get(3)));
            assertEquals(expected, readValue(lines.get(3)));
        }

        /**
         * C's {@code panel_line} keeps 19 bytes of UTF-8, and {@code é} is two of them. So a name of 19
         * letters that starts with one is 20 bytes long and loses its last letter.
         *
         * <p>Function anAccentedNameIsCutByBytes coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("cuts an accented name by bytes, not letters")
        void anAccentedNameIsCutByBytes() throws Exception {
            SidebarModel.setName("ébcdefghijklmnopqrs");

            assertEquals("ébcdefghijklmnopqr", readValue(readLines(invoke()).get(0)));
        }

        /**
         * Neither a wizard nor a winner, and below the level cap: C falls through to the class title.
         *
         * <p>Function anOrdinaryCharacterShowsTheClassTitle coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("an ordinary character shows the class title")
        void anOrdinaryCharacterShowsTheClassTitle() throws Exception {
            assertTitleRow("Rogue");
        }

        /**
         * C tests {@code player->wizard} first and returns {@code "[=-WIZARD-=]"} in place of the class
         * title.
         *
         * <p>Function aWizardShowsTheWizardText coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("a wizard shows only the wizard text")
        void aWizardShowsTheWizardText() throws Exception {
            SidebarModel.setWizard(true);

            assertTitleRow("[=-WIZARD-=]");
        }

        /**
         * C returns {@code "***WINNER***"} for {@code player->total_winner} in place of the class
         * title.
         *
         * <p>Function aWinnerShowsTheWinnerText coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("a winner shows only the winner text")
        void aWinnerShowsTheWinnerText() throws Exception {
            SidebarModel.setTotalWinner(true);

            assertTitleRow("***WINNER***");
        }

        /**
         * C's winner test is an {@code else if} after the wizard test, so a wizard who has also won gets
         * the wizard text alone.
         *
         * <p>Function aWizardWhoHasWonShowsOnlyTheWizardText coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("a wizard who has won shows only the wizard text")
        void aWizardWhoHasWonShowsOnlyTheWizardText() throws Exception {
            SidebarModel.setWizard(true);
            SidebarModel.setTotalWinner(true);

            assertTitleRow("[=-WIZARD-=]");
        }

        /**
         * C's test is {@code player->lev > PY_MAX_LEVEL}, and {@code PY_MAX_LEVEL} is 50
         * ({@code [C] player.h}), so level 50 itself still shows the class title. The character's own
         * highest level is set lower, to show that it plays no part.
         *
         * <p>Function theLevelCapItselfIsNotAWin coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("level 50 shows the class title")
        void theLevelCapItselfIsNotAWin() throws Exception {
            int savedMaxLevel = SidebarModel.getMaxLevel();
            try {
                SidebarModel.setLevel(50);
                SidebarModel.setMaxLevel(49);

                assertTitleRow("Rogue");
            } finally {
                SidebarModel.setMaxLevel(savedMaxLevel);
            }
        }

        /**
         * One level above the cap counts as a win in C, with the winner flag clear. The character's own
         * highest level is 51 as well, as it would be in play, so a test against that instead of the
         * cap fails here.
         *
         * <p>Function aLevelAboveTheCapShowsTheWinnerText coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("level 51 shows the winner text")
        void aLevelAboveTheCapShowsTheWinnerText() throws Exception {
            int savedMaxLevel = SidebarModel.getMaxLevel();
            try {
                SidebarModel.setLevel(51);
                SidebarModel.setMaxLevel(51);

                assertTitleRow("***WINNER***");
            } finally {
                SidebarModel.setMaxLevel(savedMaxLevel);
            }
        }
    }

    /**
     * Tests the private {@code getPanelMisc()} against C's {@code get_panel_misc}
     * ({@code [C] src/ui-player.c}, function {@code get_panel_misc}).
     *
     * <p>C's version allocates a seven-row panel and fills it, in order, with Age, Height,
     * Weight, a blank "Turns used:" label, Game, Standard and Resting, each row in
     * {@code COLOUR_L_BLUE}. This installs a {@link PlayerCharSheetView}/{@link PlayerStatusView}
     * fixture carrying known values for all six numeric fields and checks that the returned
     * {@code Panel}'s rows match in order, colour, label and formatted value — including the
     * trailing literal inch mark on Height ({@code "%d'%d\""}) that this method's stage-1 fix
     * restored. {@code Panel} and {@code PanelLine} are both private non-static nested classes, so
     * every test reaches them, and the fields of the rows they produce, by reflection.
     *
     * <p>Class GetPanelMisc coded on 260926, commented in full on 260926.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("getPanelMisc")
    class GetPanelMisc {

        private PlayerStatusView savedStatusView;
        private PlayerCharSheetView savedCharSheetView;

        /**
         * Saves both view caches so this test's fixture cannot leak into another test, then
         * installs ones carrying known values for the six fields this method reads.
         */
        @BeforeEach
        void installFixture() {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();

            PlayerEventStatusUpdate.updatePlayerStatusView(new PlayerStatusView(
                    "Test", "Test", "Test", "Test", 0, 0, 0L, 0L, 0L,
                    0, 0, 0, 0, 0, 0,
                    new int[0], new int[0], new String[0],
                    0, 0, false, false, false, false, false, false, false, false, false, false,
                    0, 0, null, null, null, null, null, null,
                    0, 12345, 2550, 7));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0], 0, 0,
                    new long[0], 0, 71, 203, 42, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, false));
        }

        /**
         * Restores the views saved by {@link #installFixture()}.
         */
        @AfterEach
        void restoreFixture() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
        }

        /**
         * Invokes the private method under test.
         *
         * @return the built {@code Panel}, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("getPanelMisc");
            method.setAccessible(true);
            return method.invoke(uiPlayer);
        }

        /**
         * Reads the {@code lines} field off a returned {@code Panel} by reflection.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its rows, each a private {@code PanelLine} typed as {@link Object}
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * Reads a {@code PanelLine} row's colour via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code attribute}
         * @throws Exception if the method cannot be reached
         */
        private ColourEnum readAttribute(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getAttribute");
            method.setAccessible(true);
            return (ColourEnum) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's label via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code label}
         * @throws Exception if the method cannot be reached
         */
        private String readLabel(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getLabel");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's value via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code value}
         * @throws Exception if the method cannot be reached
         */
        private String readValue(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getValue");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Seven rows, in C's order, each carrying {@code COLOUR_L_BLUE} and the matching value
         * derived from the installed fixture — Height split into feet/inches with its trailing
         * inch mark, Weight split into stone/pounds, Standard divided by 100, and the label-only
         * "Turns used:" spacer carrying an empty value.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("builds Age/Height/Weight/Turns-used/Game/Standard/Resting in order, all light blue")
        void buildsSevenRowsInOrder() throws Exception {
            Object panel = invoke();
            List<?> lines = readLines(panel);

            assertEquals(7, lines.size());

            String[] expectedLabels = {"Age", "Height", "Weight", "Turns used:", "Game", "Standard",
                    "Resting"};
            String[] expectedValues = {"42", "5'11\"", "14st 7lb", "", "12345", "25", "7"};

            for (int i = 0; i < 7; i++) {
                Object line = lines.get(i);
                assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, readAttribute(line), "index " + i + " colour");
                assertEquals(expectedLabels[i], readLabel(line), "index " + i + " label");
                assertEquals(expectedValues[i], readValue(line), "index " + i + " value");
            }
        }

        /**
         * The panel is allocated with room for exactly seven rows, matching C's
         * {@code panel_allocate(7)} call.
         *
         * @throws Exception if the method or its field cannot be reached
         */
        @Test
        @DisplayName("allocates a seven-row panel")
        void allocatesSevenRowCapacity() throws Exception {
            Object panel = invoke();
            Field field = panel.getClass().getDeclaredField("max");
            field.setAccessible(true);
            assertEquals(7, (int) field.get(panel));
        }
    }

    /**
     * Tests {@link UIPlayer#showAdvanceExperience()} against C's {@code show_adv_exp}
     * ({@code [C] ui-player.c}).
     *
     * <p>Expected values are derived from the C source directly: the
     * {@code player_exp[player->lev - 1]} lookup against a one-based level — the off-by-one this
     * method's fix was about, since {@code expToLevel()} is zero-based the same way
     * {@code player_exp[]} is — the {@code * player->expfact / 100L} scaling with C's truncating
     * {@code int32_t} division, and the {@code "********"} literal once {@code player->lev} reaches
     * {@code PY_MAX_LEVEL}. The method is private, so every test reaches it by reflection.
     *
     * <p>Class ShowAdvanceExperience coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("showAdvanceExperience")
    class ShowAdvanceExperience {

        private PlayerStatusView savedStatusView;
        private PlayerCharSheetView savedCharSheetView;
        private int savedMaxLevel;

        /**
         * Saves the status-view, char-sheet-view and {@code PY_MAX_LEVEL} state so this test's
         * fixtures cannot leak into another test.
         */
        @BeforeEach
        void saveGlobalState() {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
            savedMaxLevel = ChannelRegistry.getPYMaxLevel();
        }

        /**
         * Restores the state saved by {@link #saveGlobalState()}.
         */
        @AfterEach
        void restoreGlobalState() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
            ChannelRegistry.setPYMaxLevel(savedMaxLevel);
        }

        /**
         * Builds a {@link PlayerStatusView} carrying only the {@code level} this method reads;
         * every other field is irrelevant to {@code showAdvanceExperience}.
         *
         * @param level the player's current level
         * @return the view
         */
        private PlayerStatusView statusViewWithLevel(int level) {
            return new PlayerStatusView(
                    "Test", "Test", "Test", "Test", level, 0, 0L, 0L, 0L,
                    0, 0, 0, 0, 0, 0,
                    new int[0], new int[0], new String[0],
                    0, 0, false, false, false, false, false, false, false, false, false, false,
                    0, 0, null, null, null, null, null, null,
                    0, 0, 0, 0);
        }

        /**
         * Builds a {@link PlayerCharSheetView} carrying only the two fields this method reads.
         *
         * @param expToLevel the zero-based experience-to-level table
         * @param expFactor  the scaling percentage
         * @return the view
         */
        private PlayerCharSheetView charSheetViewWith(long[] expToLevel, int expFactor) {
            return new PlayerCharSheetView(0, true, new int[0], new int[0], new int[0],
                    new int[0], new int[0], 0, 0, expToLevel, expFactor, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, false);
        }

        /**
         * Invokes the private method under test.
         *
         * @return its result
         * @throws Exception if the method cannot be reached or throws
         */
        private String invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("showAdvanceExperience");
            method.setAccessible(true);
            return (String) method.invoke(uiPlayer);
        }

        /**
         * The ordinary path: an exact-division scaling below the cap.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the scaled experience-to-next-level figure below the cap")
        void returnsScaledFigureBelowCap() throws Exception {
            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithLevel(10));
            long[] expToLevel = new long[10];
            expToLevel[9] = 650L;
            PlayerEventStatusUpdate.updatePlayerCharSheetView(charSheetViewWith(expToLevel, 150));

            assertEquals("975", invoke());
        }

        /**
         * The boundary this method's stage-1 fix was about: at level 1, C reads
         * {@code player_exp[0]}, not {@code player_exp[1]}. A regression back to indexing
         * {@code expToLevel()} at {@code level()} rather than {@code level() - 1} would read 25
         * here instead of 10.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("indexes expToLevel at level - 1, not level")
        void indexesAtLevelMinusOne() throws Exception {
            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithLevel(1));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(
                    charSheetViewWith(new long[]{10L, 25L}, 100));

            assertEquals("10", invoke());
        }

        /**
         * C's {@code int32_t} scaling truncates rather than rounds: {@code 7 * 133 / 100} is
         * {@code 9.31}, which C's integer division floors to {@code 9}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("truncates the scaling division rather than rounding")
        void truncatesScalingDivision() throws Exception {
            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithLevel(5));
            long[] expToLevel = new long[5];
            expToLevel[4] = 7L;
            PlayerEventStatusUpdate.updatePlayerCharSheetView(charSheetViewWith(expToLevel, 133));

            assertEquals("9", invoke());
        }

        /**
         * Still computes the figure one level below the cap, the boundary just short of C's
         * {@code player->lev < PY_MAX_LEVEL} failing.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("still computes the figure one level below the cap")
        void computesFigureOneLevelBelowCap() throws Exception {
            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithLevel(49));
            long[] expToLevel = new long[50];
            expToLevel[48] = 5_000_000L;
            PlayerEventStatusUpdate.updatePlayerCharSheetView(charSheetViewWith(expToLevel, 100));

            assertEquals("5000000", invoke());
        }

        /**
         * C formats numbers in its "C" locale whatever the computer is set to, so a computer set to
         * Arabic shows the same digits.
         *
         * <p>Function showsPlainDigitsInAnyLocale coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("shows plain digits on a computer set to Arabic")
        void showsPlainDigitsInAnyLocale() throws Exception {
            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithLevel(1));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(
                    charSheetViewWith(new long[]{1234L}, 100));

            assertEquals("1234", inLocale("ar-EG", () -> invoke()));
        }

        /**
         * At the cap, C's {@code player->lev < PY_MAX_LEVEL} test fails and the literal placeholder
         * is returned without ever touching {@code player_exp}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the literal placeholder once level reaches the cap")
        void returnsPlaceholderAtCap() throws Exception {
            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithLevel(50));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(charSheetViewWith(new long[50], 100));

            assertEquals("********", invoke());
        }
    }

    /**
     * Tests {@link UIPlayer#getPanelMidLeft()} against C's {@code get_panel_midleft}
     * ({@code [C] ui-player.c}).
     *
     * <p>Expected values are derived from the C source directly: nine rows in C's exact call
     * order (Level, Cur Exp, Max Exp, Adv Exp, a blank spacer, Gold, Burden, Overweight, Max
     * Depth), the {@code attr} colour C computes once from {@code weight_remaining(player)} and
     * reuses for both Burden and Overweight, and the {@code "%.1f lb"}/{@code "%d.%d lb"} value
     * formats C's own {@code panel_line} calls use. The level/experience fixture is deliberately
     * chosen with each maximum strictly above its current value, so the Level and Cur Exp rows
     * exercise {@link UIPlayer#maxColour(int, int)}/{@link UIPlayer#maxColour(long, long)}'s
     * yellow branch rather than coincidentally landing on green — those methods' own full branch
     * coverage lives in {@link MaxColour}/{@link MaxColourLong}. The weight fixture is the same
     * over-limit pair {@link WeightRemaining#goesNegativeWhenOverburdened()} already proves
     * produces {@code -701}, so Burden/Overweight exercise the red, over-burdened branch. The
     * method is private, so every test reaches it by reflection.
     *
     * <p>Class GetPanelMidLeft coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("getPanelMidLeft")
    class GetPanelMidLeft {

        private PlayerStatusView savedStatusView;
        private PlayerCharSheetView savedCharSheetView;
        private int savedMaxLevel;

        /**
         * Saves the status-view, char-sheet-view and {@code PY_MAX_LEVEL} state so this test's
         * fixtures cannot leak into another test, then installs known values for every field the
         * method reads (directly, or via {@link UIPlayer#weightRemaining()},
         * {@link UIPlayer#showAdvanceExperience()} and {@link UIPlayer#showDepth()}).
         */
        @BeforeEach
        void installFixture() {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
            savedMaxLevel = ChannelRegistry.getPYMaxLevel();

            ChannelRegistry.setPYMaxLevel(50);
            PlayerEventStatusUpdate.updatePlayerStatusView(new PlayerStatusView(
                    "Test", "Test", "Test", "Test", 10, 20, 500L, 1000L, 250L,
                    0, 0, 0, 0, 0, 0,
                    new int[0], new int[0], new String[0],
                    0, 0, false, false, false, false, false, false, false, false, false, false,
                    0, 12, null, null, null, null, null, null,
                    0, 0, 0, 0));
            long[] expToLevel = new long[10];
            expToLevel[9] = 650L;
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0],
                    1000, 5, expToLevel, 150, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, false));
        }

        /**
         * Restores the state saved by {@link #installFixture()}.
         */
        @AfterEach
        void restoreFixture() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
            ChannelRegistry.setPYMaxLevel(savedMaxLevel);
        }

        /**
         * Invokes the private method under test.
         *
         * @return the built {@code Panel}, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("getPanelMidLeft");
            method.setAccessible(true);
            return method.invoke(uiPlayer);
        }

        /**
         * Reads the {@code lines} field off a returned {@code Panel} by reflection.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its rows, each a private {@code PanelLine} typed as {@link Object}
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * Reads a {@code PanelLine} row's colour via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code attribute}
         * @throws Exception if the method cannot be reached
         */
        private ColourEnum readAttribute(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getAttribute");
            method.setAccessible(true);
            return (ColourEnum) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's label via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code label}
         * @throws Exception if the method cannot be reached
         */
        private String readLabel(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getLabel");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's value via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code value}
         * @throws Exception if the method cannot be reached
         */
        private String readValue(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getValue");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Nine rows in C's exact order, each carrying the label, colour and formatted value C's
         * own {@code panel_line}/{@code panel_space} calls would produce from the installed
         * fixture: Level 10 below a max of 20 (yellow), Cur Exp 500 below a max of 1000 (yellow),
         * Max Exp 1000 (green), Adv Exp {@code (650 * 150) / 100 == 975} (green), a blank spacer,
         * Gold 250 (green), Burden {@code 1000 / 10.0 == "100.0 lb"} (red, since weightRemaining()
         * is negative), Overweight {@code -(-701) / 10 == 70}, {@code 701 % 10 == 1} formatted as
         * {@code "70.1 lb"} (red), and Max Depth {@code "600' (L12)"} (green).
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("builds all nine rows in C's order with matching colours and values")
        void buildsNineRowsInOrder() throws Exception {
            Object panel = invoke();
            List<?> lines = readLines(panel);

            assertEquals(9, lines.size());

            ColourEnum green = ColourEnum.COLOUR_LIGHT_GREEN;
            ColourEnum yellow = ColourEnum.COLOUR_YELLOW;
            ColourEnum red = ColourEnum.COLOUR_LIGHT_RED;
            ColourEnum white = ColourEnum.COLOUR_WHITE;

            ColourEnum[] expectedColours = {yellow, yellow, green, green, white, green, red, red, green};
            String[] expectedLabels =
                    {"Level", "Cur Exp", "Max Exp", "Adv Exp", "", "Gold", "Burden", "Overweight", "Max Depth"};
            String[] expectedValues =
                    {"10", "500", "1000", "975", "", "250", "100.0 lb", "70.1 lb", "600' (L12)"};

            for (int i = 0; i < 9; i++) {
                Object line = lines.get(i);
                assertEquals(expectedColours[i], readAttribute(line), "index " + i + " colour");
                assertEquals(expectedLabels[i], readLabel(line), "index " + i + " label");
                assertEquals(expectedValues[i], readValue(line), "index " + i + " value");
            }
        }

        /**
         * Installs a weight limit of 5, so C's limit is {@code 60 * 5 == 300} tenth-pounds, with the
         * given load, and checks the Burden and Overweight rows.
         *
         * <p>Function assertLoad coded on 270101, commented in full on 270101.
         *
         * @param totalWeight the weight carried, in tenth-pounds
         * @param burden      the Burden text C prints
         * @param overweight  the Overweight text C prints
         * @param colour      the colour of both rows
         * @throws Exception if the method cannot be reached or throws
         */
        private void assertLoad(int totalWeight, String burden, String overweight, ColourEnum colour)
                throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0],
                    totalWeight, 5, new long[10], 150, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, false));

            List<?> lines = readLines(invoke());

            assertEquals(burden, readValue(lines.get(6)), "Burden");
            assertEquals(overweight, readValue(lines.get(7)), "Overweight");
            assertEquals(colour, readAttribute(lines.get(6)), "Burden colour");
            assertEquals(colour, readAttribute(lines.get(7)), "Overweight colour");
        }

        /**
         * Under the limit both rows are light green, and Overweight is negative. 274 tenth-pounds
         * leaves {@code 300 - 274 - 1 == 25}, which C prints as {@code -25 / 10 == -2} and
         * {@code 25 % 10 == 5}.
         *
         * <p>Function underTheLimitIsGreenAndNegative coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("shows a load under the limit in green with a minus sign")
        void underTheLimitIsGreenAndNegative() throws Exception {
            assertLoad(274, "27.4 lb", "-2.5 lb", ColourEnum.COLOUR_LIGHT_GREEN);
        }

        /**
         * Less than a pound under the limit, C loses the minus sign: 294 tenth-pounds leaves 5, and
         * {@code -5 / 10} is zero. So 0.5 lb under reads the same as 0.5 lb over, but for the colour.
         *
         * <p>Function lessThanAPoundUnderTheLimitLosesItsMinusSign coded on 270101, commented in full
         * on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("loses the minus sign less than a pound under the limit, as C does")
        void lessThanAPoundUnderTheLimitLosesItsMinusSign() throws Exception {
            assertLoad(294, "29.4 lb", "0.5 lb", ColourEnum.COLOUR_LIGHT_GREEN);
            assertLoad(304, "30.4 lb", "0.5 lb", ColourEnum.COLOUR_LIGHT_RED);
        }

        /**
         * The edge of C's {@code diff < 0} colour test. The limit is 300 and C takes one more off,
         * so 299 tenth-pounds leaves 0 and is green, and 300 leaves -1 and is red.
         *
         * <p>Function turnsRedAtExactlyTheLimit coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("turns red at exactly sixty times the weight limit")
        void turnsRedAtExactlyTheLimit() throws Exception {
            assertLoad(299, "29.9 lb", "0.0 lb", ColourEnum.COLOUR_LIGHT_GREEN);
            assertLoad(300, "30.0 lb", "0.1 lb", ColourEnum.COLOUR_LIGHT_RED);
        }

        /**
         * C formats numbers in its "C" locale whatever the computer is set to. A computer set to German
         * would put a comma in the Burden row, and one set to Arabic would change the digits.
         *
         * <p>Function showsPlainNumbersInAnyLocale coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("shows plain numbers on a computer set to German or Arabic")
        void showsPlainNumbersInAnyLocale() throws Exception {
            for (String tag : new String[]{"de-DE", "ar-EG"}) {
                List<?> lines = readLines(inLocale(tag, () -> invoke()));

                assertEquals("10", readValue(lines.get(0)), tag + " Level");
                assertEquals("975", readValue(lines.get(3)), tag + " Adv Exp");
                assertEquals("100.0 lb", readValue(lines.get(6)), tag + " Burden");
                assertEquals("600' (L12)", readValue(lines.get(8)), tag + " Max Depth");
            }
        }

        /**
         * The panel is allocated with room for exactly nine rows, matching C's
         * {@code panel_allocate(9)} call.
         *
         * @throws Exception if the method or its field cannot be reached
         */
        @Test
        @DisplayName("allocates a nine-row panel")
        void allocatesNineRowCapacity() throws Exception {
            Object panel = invoke();
            Field field = panel.getClass().getDeclaredField("max");
            field.setAccessible(true);
            assertEquals(9, (int) field.get(panel));
        }
    }

    /**
     * Tests {@link UIPlayer#getPanelCombat()} against C's {@code get_panel_combat}
     * ({@code [C] src/ui-player.c}, function {@code get_panel_combat}).
     *
     * <p>C's version allocates a nine-row panel and fills it, in order, with Armour, a blank
     * spacer, Melee, To-hit, Blows, another blank spacer, Shoot to-dam, To-hit and Shots, each row
     * (bar the spacers) in {@code COLOUR_L_BLUE}. This installs a {@link PlayerCharSheetView}/
     * {@link PlayerStatusView} fixture carrying known, distinct values for every field the method
     * reads and checks that the returned {@code Panel}'s rows match in order, colour, label and
     * formatted value — deliberately choosing a {@code meleeSkill} of 55 and C's {@code BTH_PLUS_ADJ} of 3, whose
     * {@code bth} does not divide evenly by ten, so a stray truncation or a dropped {@code * 10}
     * (stage 1's original ranged-{@code bth} finding) would show up as a wrong "To-hit" figure,
     * and choosing {@code numBlows}/{@code numShots} values whose formatted rows would read
     * identically whether the separator is "/" or "." except for that one character, so a
     * regression on stage 1's other original finding (the "Blows" row's format string) would also
     * be caught. {@code Panel} and {@code PanelLine} are both private non-static nested classes, so
     * every test reaches them, and the fields of the rows they produce, by reflection.
     *
     * <p>Class GetPanelCombat coded on 260926, commented in full on 260926, updated on 261227 for the
     * split melee and ranged bonuses and the armour figures read from {@link SidebarModel}.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("getPanelCombat")
    class GetPanelCombat {

        private PlayerStatusView savedStatusView;
        private PlayerCharSheetView savedCharSheetView;
        private int savedBaseAc;
        private int savedToAc;

        /**
         * Saves both view caches and the two armour figures in {@link SidebarModel} so this test's
         * fixture cannot leak into another test, then installs known values for what this method
         * reads: base armour 45 and bonus 12 in {@link SidebarModel}, and {@code meleeToD}/{@code meleeToH}/
         * {@code rangedToD}/{@code rangedToH}/{@code meleeSkill}/{@code shootSkill}/
         * {@code meleeDice}/{@code meleeSides}/{@code numBlows}/{@code numShots} on the char-sheet
         * view. The four bonuses all differ, so a row reading its neighbour's shows up. The
         * views' own {@code armourClass} and {@code toA} hold 99 and 88, which must not be shown.
         */
        @BeforeEach
        void installFixture() {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
            savedBaseAc = SidebarModel.getBaseAc();
            savedToAc = SidebarModel.getToAc();

            SidebarModel.setBaseAc(45);
            SidebarModel.setToAc(12);

            PlayerEventStatusUpdate.updatePlayerStatusView(new PlayerStatusView(
                    "Test", "Test", "Test", "Test", 0, 0, 0L, 0L, 0L,
                    0, 0, 0, 0, 99, 0,
                    new int[0], new int[0], new String[0],
                    0, 0, false, false, false, false, false, false, false, false, false, false,
                    0, 0, null, null, null, null, null, null,
                    0, 0, 0, 0));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0], 0, 0,
                    new long[0], 0, 0, 0, 0,
                    88, 7, -2, 4, 9, 55, 27, 3, 8, 234, 47,
                    0, 0, 0, 0, 0, 0, 0, 0, false));
        }

        /**
         * Restores the views and armour figures saved by {@link #installFixture()}.
         */
        @AfterEach
        void restoreFixture() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
            SidebarModel.setBaseAc(savedBaseAc);
            SidebarModel.setToAc(savedToAc);
        }

        /**
         * Invokes the private method under test.
         *
         * @return the built {@code Panel}, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("getPanelCombat");
            method.setAccessible(true);
            return method.invoke(uiPlayer);
        }

        /**
         * Reads the {@code lines} field off a returned {@code Panel} by reflection.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its rows, each a private {@code PanelLine} typed as {@link Object}
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * Reads a {@code PanelLine} row's colour via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code attribute}
         * @throws Exception if the method cannot be reached
         */
        private ColourEnum readAttribute(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getAttribute");
            method.setAccessible(true);
            return (ColourEnum) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's label via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code label}
         * @throws Exception if the method cannot be reached
         */
        private String readLabel(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getLabel");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's value via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code value}
         * @throws Exception if the method cannot be reached
         */
        private String readValue(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getValue");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Nine rows in C's exact order, each carrying the label, colour and formatted value C's
         * own {@code panel_line}/{@code panel_space} calls would produce from the installed
         * fixture: Armour {@code "[45,+12]"}, a blank spacer, Melee {@code "3d8,+7"}, To-hit
         * {@code (55 * 10 / 3) / 10 == 18} paired with {@code meleeToH == -2} as {@code "18,-2"}, Blows
         * {@code 234 / 100 == 2} and {@code 234 / 10 % 10 == 3} as {@code "2.3/turn"}, another blank
         * spacer, Shoot to-dam {@code "+4"} from {@code rangedToD}, To-hit
         * {@code (27 * 10 / 3) / 10 == 9} paired with {@code rangedToH == 9} as
         * {@code "9,+9"}, and Shots {@code 47 / 10 == 4} and {@code 47 % 10 == 7} as
         * {@code "4.7/turn"}.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("builds all nine rows in C's order with matching colours and values")
        void buildsNineRowsInOrder() throws Exception {
            Object panel = invoke();
            List<?> lines = readLines(panel);

            assertEquals(9, lines.size());

            ColourEnum blue = ColourEnum.COLOUR_LIGHT_BLUE;
            ColourEnum white = ColourEnum.COLOUR_WHITE;

            ColourEnum[] expectedColours = {blue, white, blue, blue, blue, white, blue, blue, blue};
            String[] expectedLabels = {"Armour", "", "Melee", "To-hit", "Blows", "",
                    "Shoot to-dam", "To-hit", "Shots"};
            String[] expectedValues = {"[45,+12]", "", "3d8,+7", "18,-2", "2.3/turn", "",
                    "+4", "9,+9", "4.7/turn"};

            for (int i = 0; i < 9; i++) {
                Object line = lines.get(i);
                assertEquals(expectedColours[i], readAttribute(line), "index " + i + " colour");
                assertEquals(expectedLabels[i], readLabel(line), "index " + i + " label");
                assertEquals(expectedValues[i], readValue(line), "index " + i + " value");
            }
        }

        /**
         * A 1d4 dagger (+1,+2) and a sling (+7,+6) in hand together, on a player whose known bonuses
         * are +1 to-hit and +2 to-dam. C's {@code get_panel_combat} adds the player's bonuses to the
         * dagger's for the melee rows ({@code 1 + 1} and {@code 2 + 2}). For the ranged rows it adds
         * the player's to-hit to the sling's ({@code 1 + 7}) but shows the sling's to-dam alone
         * ({@code 6}).
         *
         * <p>Method keepsMeleeAndRangedBonusesApart coded on 261227, commented in full on 261227.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("shows a dagger's bonuses in the melee rows and a sling's in the ranged rows")
        void keepsMeleeAndRangedBonusesApart() throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0], 0, 0,
                    new long[0], 0, 0, 0, 0,
                    0, 2 + 2, 1 + 1, 6, 1 + 7, 55, 27, 1, 4, 110, 10,
                    0, 0, 0, 0, 0, 0, 0, 0, false));

            List<?> lines = readLines(invoke());

            assertEquals("1d4,+4", readValue(lines.get(2)), "Melee");
            assertEquals("18,+2", readValue(lines.get(3)), "melee To-hit");
            assertEquals("+6", readValue(lines.get(6)), "Shoot to-dam");
            assertEquals("9,+8", readValue(lines.get(7)), "ranged To-hit");
        }

        /**
         * C divides whole numbers, dropping the remainder towards zero. A melee skill of -5 gives
         * {@code -50 / 3 == -16} and then {@code -16 / 10 == -1}. A bow skill of 59 gives
         * {@code 590 / 3 == 196} and then 19. 299 blows reads 2.9 and 19 shots reads 1.9, with no
         * rounding up.
         *
         * <p>Function dropsRemaindersAsCDoes coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("drops remainders towards zero, as C's whole-number division does")
        void dropsRemaindersAsCDoes() throws Exception {
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0], 0, 0,
                    new long[0], 0, 0, 0, 0, 0,
                    -2, -3, 0, 0, -5, 59, 1, 1, 299, 19,
                    0, 0, 0, 0, 0, 0, 0, 0, false));

            List<?> lines = readLines(invoke());

            assertEquals("1d1,-2", readValue(lines.get(2)), "Melee");
            assertEquals("-1,-3", readValue(lines.get(3)), "melee To-hit");
            assertEquals("2.9/turn", readValue(lines.get(4)), "Blows");
            assertEquals("+0", readValue(lines.get(6)), "Shoot to-dam");
            assertEquals("19,+0", readValue(lines.get(7)), "ranged To-hit");
            assertEquals("1.9/turn", readValue(lines.get(8)), "Shots");
        }

        /**
         * The panel is allocated with room for exactly nine rows, matching C's
         * {@code panel_allocate(9)} call.
         *
         * @throws Exception if the method or its field cannot be reached
         */
        @Test
        @DisplayName("allocates a nine-row panel")
        void allocatesNineRowCapacity() throws Exception {
            Object panel = invoke();
            Field field = panel.getClass().getDeclaredField("max");
            field.setAccessible(true);
            assertEquals(9, (int) field.get(panel));
        }
    }

    /**
     * Tests the private {@code getPanelSkills()} against C's {@code get_panel_skills}
     * ({@code [C] src/ui-player.c}, function {@code get_panel_skills}).
     *
     * <p>C's version allocates an eight-row panel and fills it, in order, with Saving Throw,
     * Stealth, Disarm - phys., Disarm - magic, Magic Devices, Searching, Infravision and Speed.
     * This installs a {@link PlayerCharSheetView}/{@link PlayerStatusView} fixture carrying known
     * values for every field the method reads and checks that the returned {@code Panel}'s rows
     * match in order, colour, label and formatted value — including the {@code * 10} scaling on
     * Infravision this method's stage-1 fix restored. {@code Panel} and {@code PanelLine} are both
     * private non-static nested classes, so every test reaches them, and the fields of the rows
     * they produce, by reflection.
     *
     * <p>Class GetPanelSkills coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("getPanelSkills")
    class GetPanelSkills {

        private PlayerStatusView savedStatusView;
        private PlayerCharSheetView savedCharSheetView;

        /**
         * Saves both view caches so this test's fixture cannot leak into another test.
         */
        @BeforeEach
        void saveViews() {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
        }

        /**
         * Restores the views saved by {@link #saveViews()}.
         */
        @AfterEach
        void restoreViews() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
        }

        /**
         * Installs a fixture carrying only the fields this method reads: {@code depth} on the
         * status view, and the seven skill fields plus {@code infra}/{@code calcSpeed}/
         * {@code optionEffectiveSpeed} on the char-sheet view.
         *
         * @param saveSkill            C's {@code skills[SKILL_SAVE]}
         * @param stealthSkill         C's {@code skills[SKILL_STEALTH]}
         * @param disarmPhysSkill      C's {@code skills[SKILL_DISARM_PHYS]}
         * @param disarmMagicSkill     C's {@code skills[SKILL_DISARM_MAGIC]}
         * @param deviceSkill          C's {@code skills[SKILL_DEVICE]}
         * @param searchSkill          C's {@code skills[SKILL_SEARCH]}
         * @param infra                the infravision range, ten-foot units
         * @param calcSpeed            the already fast/slow-adjusted speed value
         * @param optionEffectiveSpeed C's {@code OPT(player, effective_speed)}
         * @param depth                C's {@code cave ? cave->depth : 0}
         */
        private void installFixture(int saveSkill, int stealthSkill, int disarmPhysSkill,
                                    int disarmMagicSkill, int deviceSkill, int searchSkill,
                                    int infra, int calcSpeed, boolean optionEffectiveSpeed,
                                    int depth) {
            PlayerEventStatusUpdate.updatePlayerStatusView(new PlayerStatusView(
                    "Test", "Test", "Test", "Test", 0, 0, 0L, 0L, 0L,
                    0, 0, 0, 0, 0, 0,
                    new int[0], new int[0], new String[0],
                    0, 0, false, false, false, false, false, false, false, false, false, false,
                    depth, 0, null, null, null, null, null, null,
                    0, 0, 0, 0));
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0], 0, 0,
                    new long[0], 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    saveSkill, stealthSkill, disarmPhysSkill, disarmMagicSkill, deviceSkill,
                    searchSkill, infra, calcSpeed, optionEffectiveSpeed));
        }

        /**
         * Invokes the private method under test.
         *
         * @return the built {@code Panel}, typed as {@link Object} since the class is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("getPanelSkills");
            method.setAccessible(true);
            return method.invoke(uiPlayer);
        }

        /**
         * Reads the {@code lines} field off a returned {@code Panel} by reflection.
         *
         * @param panel the {@code Panel} instance to read from
         * @return its rows, each a private {@code PanelLine} typed as {@link Object}
         * @throws Exception if the field cannot be reached
         */
        private List<?> readLines(Object panel) throws Exception {
            Field field = panel.getClass().getDeclaredField("lines");
            field.setAccessible(true);
            return (List<?>) field.get(panel);
        }

        /**
         * Reads a {@code PanelLine} row's colour via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code attribute}
         * @throws Exception if the method cannot be reached
         */
        private ColourEnum readAttribute(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getAttribute");
            method.setAccessible(true);
            return (ColourEnum) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's label via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code label}
         * @throws Exception if the method cannot be reached
         */
        private String readLabel(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getLabel");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Reads a {@code PanelLine} row's value via its public getter.
         *
         * @param line the row, typed as {@link Object} since the class is private
         * @return its {@code value}
         * @throws Exception if the method cannot be reached
         */
        private String readValue(Object line) throws Exception {
            Method method = line.getClass().getDeclaredMethod("getValue");
            method.setAccessible(true);
            return (String) method.invoke(line);
        }

        /**
         * Eight rows in C's exact order, each carrying the label, colour and formatted value C's
         * own {@code panel_line} calls would produce from the installed fixture: Saving Throw
         * {@code clamp(55, 0, 100) == 55}, {@code colour_table[5]}; Stealth via {@code likert(7, 1)}
         * — 7 falls in the "Excellent" band; Disarm - phys. {@code clamp(50 - 20/5, 2, 100) == 46},
         * {@code colour_table[4]}; Disarm - magic {@code clamp(30 - 20/5, 2, 100) == 26},
         * {@code colour_table[2]}; Magic Devices the raw, unclamped {@code 39}, banded at a
         * thirteenth rather than a tenth ({@code colour_table[3]}); Searching
         * {@code clamp(5, 0, 100) == 5}, {@code colour_table[0]}; Infravision {@code 3 * 10 == 30}
         * feet; and Speed via {@link UIPlayer#showSpeed()} at {@code calcSpeed == 120}, which is
         * not below 110 so the colour is light green.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("builds all eight rows in C's order with matching colours and values")
        void buildsEightRowsInOrder() throws Exception {
            installFixture(55, 7, 50, 30, 39, 5, 3, 120, true, 20);

            Object panel = invoke();
            List<?> lines = readLines(panel);

            assertEquals(8, lines.size());

            ColourEnum[] expectedColours = {ColourEnum.COLOUR_YELLOW, ColourEnum.COLOUR_LIGHT_GREEN,
                    ColourEnum.COLOUR_ORANGE, ColourEnum.COLOUR_RED, ColourEnum.COLOUR_LIGHT_RED,
                    ColourEnum.COLOUR_RED, ColourEnum.COLOUR_LIGHT_GREEN, ColourEnum.COLOUR_LIGHT_GREEN};
            String[] expectedLabels = {"Saving Throw", "Stealth", "Disarm - phys.", "Disarm - magic",
                    "Magic Devices", "Searching", "Infravision", "Speed"};
            String[] expectedValues = {"55%", "Excellent", "46%", "26%", "39", "5%", "30 ft",
                    "2.0x (10)"};

            for (int i = 0; i < 8; i++) {
                Object line = lines.get(i);
                assertEquals(expectedColours[i], readAttribute(line), "index " + i + " colour");
                assertEquals(expectedLabels[i], readLabel(line), "index " + i + " label");
                assertEquals(expectedValues[i], readValue(line), "index " + i + " value");
            }
        }

        /**
         * The panel is allocated with room for exactly eight rows, matching C's
         * {@code panel_allocate(8)} call.
         *
         * @throws Exception if the method or its field cannot be reached
         */
        @Test
        @DisplayName("allocates an eight-row panel")
        void allocatesEightRowCapacity() throws Exception {
            installFixture(0, 0, 0, 0, 0, 0, 0, 110, false, 0);

            Object panel = invoke();
            Field field = panel.getClass().getDeclaredField("max");
            field.setAccessible(true);
            assertEquals(8, (int) field.get(panel));
        }

        /**
         * Saving Throw, Disarm - phys., Disarm - magic and Searching are all clamped via
         * {@code BOUND}/{@link Math#clamp}; a value above the upper bound is capped rather than
         * displayed raw, matching C's {@code MIN(max, MAX(min, x))} for each.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("clamps skills to their upper bound")
        void clampsSkillsToUpperBound() throws Exception {
            installFixture(500, 0, 500, 500, 0, 500, 0, 110, false, 0);

            List<?> lines = readLines(invoke());

            assertEquals("100%", readValue(lines.get(0)), "Saving Throw clamps to 100");
            assertEquals("100%", readValue(lines.get(2)), "Disarm - phys. clamps to 100");
            assertEquals("100%", readValue(lines.get(3)), "Disarm - magic clamps to 100");
            assertEquals("100%", readValue(lines.get(5)), "Searching clamps to 100");
        }

        /**
         * Disarm - phys. and Disarm - magic clamp to a floor of 2, not 0, once
         * {@code skill - depth / 5} goes negative — C's {@code BOUND(..., 2, 100)}, unlike Saving
         * Throw and Searching's {@code BOUND(..., 0, 100)}.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("floors the disarm skills at two rather than zero")
        void floorsDisarmSkillsAtTwo() throws Exception {
            installFixture(0, 0, 0, 0, 0, 0, 0, 110, false, 500);

            List<?> lines = readLines(invoke());

            assertEquals("2%", readValue(lines.get(2)), "Disarm - phys. floors at two");
            assertEquals("2%", readValue(lines.get(3)), "Disarm - magic floors at two");
        }

        /**
         * Saving Throw and Searching floor at zero rather than two, since C's own {@code BOUND} call
         * for each uses a {@code min} of zero.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("floors Saving Throw and Searching at zero")
        void floorsSaveAndSearchAtZero() throws Exception {
            installFixture(-10, 0, 0, 0, 0, -10, 0, 110, false, 0);

            List<?> lines = readLines(invoke());

            assertEquals("0%", readValue(lines.get(0)), "Saving Throw floors at zero");
            assertEquals("0%", readValue(lines.get(5)), "Searching floors at zero");
        }

        /**
         * Magic Devices has no {@code BOUND} call in C at all — the raw skill is displayed and
         * banded, even past 100.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("does not clamp Magic Devices")
        void doesNotClampMagicDevices() throws Exception {
            installFixture(0, 0, 0, 0, 130, 0, 0, 110, false, 0);

            List<?> lines = readLines(invoke());

            assertEquals("130", readValue(lines.get(4)));
            assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, readAttribute(lines.get(4)),
                    "130 / 13 == 10, the last colour_table index");
        }

        /**
         * C's {@code colour_table} has eleven entries, so a device skill of 142 uses the last one
         * ({@code 142 / 13 == 10}) and 143 reads past the end, which is undefined. Java throws there.
         *
         * <p>Function aDeviceSkillOf143RunsOffTheColourTable coded on 270101, commented in full on
         * 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("throws at a device skill of 143, where C reads past its colour table")
        void aDeviceSkillOf143RunsOffTheColourTable() throws Exception {
            installFixture(0, 0, 0, 0, 142, 0, 0, 110, false, 0);
            assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, readAttribute(readLines(invoke()).get(4)));

            installFixture(0, 0, 0, 0, 143, 0, 0, 110, false, 0);
            InvocationTargetException thrown = assertThrows(InvocationTargetException.class, this::invoke);
            assertInstanceOf(ArrayIndexOutOfBoundsException.class, thrown.getCause());
        }

        /**
         * C takes {@code depth / 5} off both disarm skills, in whole numbers: nothing down to level
         * 4, and one from level 5 to level 9.
         *
         * <p>Function takesAFifthOfTheDepthOffTheDisarmSkills coded on 270101, commented in full on
         * 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("takes a whole fifth of the depth off the disarm skills")
        void takesAFifthOfTheDepthOffTheDisarmSkills() throws Exception {
            int[][] cases = {{4, 50}, {5, 49}, {9, 49}, {10, 48}};
            for (int[] testCase : cases) {
                installFixture(0, 0, 50, 50, 0, 0, 0, 110, false, testCase[0]);

                List<?> lines = readLines(invoke());

                assertEquals(testCase[1] + "%", readValue(lines.get(2)), "phys. at " + testCase[0]);
                assertEquals(testCase[1] + "%", readValue(lines.get(3)), "magic at " + testCase[0]);
            }
        }

        /**
         * The last speed C colours as slow. Its test is {@code skill < 110}.
         *
         * <p>Function colours109AsSlow coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("colours a speed of 109 as slow")
        void colours109AsSlow() throws Exception {
            installFixture(0, 0, 0, 0, 0, 0, 0, 109, false, 0);

            assertEquals(ColourEnum.COLOUR_LIGHT_UMBER, readAttribute(readLines(invoke()).get(7)));
        }

        /**
         * The Speed row's colour comes from {@code calcSpeed} directly, matching C's own
         * {@code skill < 110} test: light umber below 110, light green at or above it.
         *
         * @throws Exception if the method cannot be reached or throws
         */
        @Test
        @DisplayName("colours the Speed row by whether calcSpeed is below 110")
        void coloursSpeedRowByThreshold() throws Exception {
            installFixture(0, 0, 0, 0, 0, 0, 0, 100, false, 0);
            assertEquals(ColourEnum.COLOUR_LIGHT_UMBER, readAttribute(readLines(invoke()).get(7)));

            installFixture(0, 0, 0, 0, 0, 0, 0, 110, false, 0);
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, readAttribute(readLines(invoke()).get(7)));
        }
    }

    /**
     * Tests the private {@code showSpeed()} against C's {@code show_speed}
     * ({@code [C] ui-player.c}).
     *
     * <p>Expected values are derived from the C source and {@link ChannelRegistry#extractEnergy}
     * directly: the {@code tmp == 110} early return, the {@code 10 * extract_energy[tmp] /
     * extract_energy[110]} multiplier split into whole and tenths, and the two {@code strnfmt}
     * branches gated on {@code optionEffectiveSpeed} — the two literal {@code $d} placeholders this
     * method's stage-1 fix replaced with real {@code %d} conversions. Unlike C, which recomputes
     * {@code tmp} from {@code player->state.speed} and reverses that state's own fast/slow
     * adjustment locally, this method reads {@code calcSpeed} as already carrying that reversed,
     * un-hastened figure — see the method's own Javadoc for why. The method is private, so every
     * test reaches it by reflection.
     *
     * <p>Class ShowSpeed coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("showSpeed")
    class ShowSpeed {

        private PlayerCharSheetView savedCharSheetView;

        /**
         * Saves the char-sheet cache so this test's fixture cannot leak into another test.
         */
        @BeforeEach
        void saveCharSheetView() {
            savedCharSheetView = PlayerEventStatusUpdate.getPlayerCharSheetView();
        }

        /**
         * Restores the char-sheet cache saved by {@link #saveCharSheetView()}.
         */
        @AfterEach
        void restoreCharSheetView() {
            PlayerEventStatusUpdate.updatePlayerCharSheetView(savedCharSheetView);
        }

        /**
         * Installs a {@link PlayerCharSheetView} carrying only the two fields this method reads.
         *
         * @param calcSpeed            the already fast/slow-adjusted speed value
         * @param optionEffectiveSpeed C's {@code OPT(player, effective_speed)}
         */
        private void installView(int calcSpeed, boolean optionEffectiveSpeed) {
            PlayerEventStatusUpdate.updatePlayerCharSheetView(new PlayerCharSheetView(0, true,
                    new int[0], new int[0], new int[0], new int[0], new int[0], 0, 0,
                    new long[0], 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, calcSpeed, optionEffectiveSpeed));
        }

        /**
         * Invokes the private method under test.
         *
         * @return its result
         * @throws Exception if the method cannot be reached or throws
         */
        private String invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("showSpeed");
            method.setAccessible(true);
            return (String) method.invoke(uiPlayer);
        }

        /**
         * The boundary C tests explicitly: {@code tmp == 110} returns the literal placeholder
         * without ever reaching {@code strnfmt}, regardless of {@code optionEffectiveSpeed}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the literal \"Normal\" at exactly 110")
        void returnsNormalAtOneHundredTen() throws Exception {
            installView(110, true);
            assertEquals("Normal", invoke());

            installView(110, false);
            assertEquals("Normal", invoke());
        }

        /**
         * Above 110 with {@code effective_speed} on: {@code extract_energy[120] == 20},
         * {@code extract_energy[110] == 10}, multiplier {@code 10 * 20 / 10 == 20}, split into
         * {@code 2} and {@code 0}; the parenthetical carries the raw offset, {@code 120 - 110 == 10}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats the effective-speed-on branch as a multiplier with the raw offset in parens")
        void formatsEffectiveSpeedOnBranch() throws Exception {
            installView(120, true);

            assertEquals("2.0x (10)", invoke());
        }

        /**
         * Below 110 with {@code effective_speed} off: {@code extract_energy[100] == 5},
         * {@code extract_energy[110] == 10}, multiplier {@code 10 * 5 / 10 == 5}, split into
         * {@code 0} and {@code 5}; the leading figure carries the raw, negative offset,
         * {@code 100 - 110 == -10}. The whole text, {@code "-10 (0.5x)"}, is ten characters. C's
         * {@code char buffer[10]} has room for nine and the terminator, so the closing bracket is
         * lost.
         *
         * <p>Function formatsEffectiveSpeedOffBranch coded on 260926, commented in full on 260926,
         * corrected on 270101 to expect the cut text.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats the effective-speed-off branch as the raw offset with the multiplier in parens")
        void formatsEffectiveSpeedOffBranch() throws Exception {
            installView(100, false);

            assertEquals("-10 (0.5x", invoke());
        }

        /**
         * The same speed with {@code effective_speed} on. {@code "0.5x (-10)"} is ten characters
         * too, so C cuts its closing bracket as well.
         *
         * <p>Function cutsTheEffectiveSpeedTextToNineCharacters coded on 270101, commented in full on
         * 270101.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("cuts the effective-speed-on text to nine characters")
        void cutsTheEffectiveSpeedTextToNineCharacters() throws Exception {
            installView(100, true);

            assertEquals("0.5x (-10", invoke());
        }

        /**
         * A text shorter than C's buffer is kept whole. At 111 {@code extract_energy} is 11, so the
         * multiplier is {@code 10 * 11 / 10 == 11}, and both texts are eight characters.
         *
         * <p>Function keepsAShortSpeedTextWhole coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("keeps a speed text shorter than nine characters whole")
        void keepsAShortSpeedTextWhole() throws Exception {
            installView(111, false);
            assertEquals("1 (1.1x)", invoke());

            installView(111, true);
            assertEquals("1.1x (1)", invoke());
        }

        /**
         * C formats numbers in its "C" locale whatever the computer is set to, so a computer set to
         * Arabic shows the same digits.
         *
         * <p>Function showsPlainDigitsInAnyLocale coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("shows plain digits on a computer set to Arabic")
        void showsPlainDigitsInAnyLocale() throws Exception {
            installView(120, true);
            assertEquals("2.0x (10)", inLocale("ar-EG", () -> invoke()));

            installView(120, false);
            assertEquals("10 (2.0x)", inLocale("ar-EG", () -> invoke()));
        }
    }

    /**
     * Tests {@link UIPlayer#showDepth()} against C's {@code show_depth}
     * ({@code [C] ui-player.c}).
     *
     * <p>C has exactly two branches: {@code player->max_depth == 0} returns the literal
     * {@code "Town"} without touching {@code strnfmt} at all, and anything else formats
     * {@code "%d' (L%d)"} from {@code max_depth * 50} and {@code max_depth} directly, with no
     * separate rounding or clamping to trip over. The method is private, so every test reaches it
     * by reflection.
     *
     * <p>Class ShowDepth coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("showDepth")
    class ShowDepth {

        private PlayerStatusView savedStatusView;

        /**
         * Saves the status-view cache so this test's fixture cannot leak into another test.
         */
        @BeforeEach
        void saveStatusView() {
            savedStatusView = PlayerEventStatusUpdate.getPlayerStatusView();
        }

        /**
         * Restores the status view saved by {@link #saveStatusView()}.
         */
        @AfterEach
        void restoreStatusView() {
            PlayerEventStatusUpdate.updatePlayerStatusView(savedStatusView);
        }

        /**
         * Builds a {@link PlayerStatusView} carrying only the {@code maxDepth} this method reads;
         * every other field is irrelevant to {@code showDepth}.
         *
         * @param maxDepth the player's recorded maximum dungeon level
         * @return the view
         */
        private PlayerStatusView statusViewWithMaxDepth(int maxDepth) {
            return new PlayerStatusView(
                    "Test", "Test", "Test", "Test", 0, 0, 0L, 0L, 0L,
                    0, 0, 0, 0, 0, 0,
                    new int[0], new int[0], new String[0],
                    0, 0, false, false, false, false, false, false, false, false, false, false,
                    0, maxDepth, null, null, null, null, null, null,
                    0, 0, 0, 0);
        }

        /**
         * Invokes the private method under test.
         *
         * @return its result
         * @throws Exception if the method cannot be reached or throws
         */
        private String invoke() throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("showDepth");
            method.setAccessible(true);
            return (String) method.invoke(uiPlayer);
        }

        /**
         * The boundary C tests explicitly: a recorded maximum depth of zero returns the literal
         * placeholder without ever reaching {@code strnfmt}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("returns the literal \"Town\" at depth zero")
        void returnsTownAtDepthZero() throws Exception {
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithMaxDepth(0));

            assertEquals("Town", invoke());
        }

        /**
         * The ordinary path: depth one level below the surface, {@code 1 * 50 == 50}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats the shallowest non-Town depth as 50' (L1)")
        void formatsShallowestDepth() throws Exception {
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithMaxDepth(1));

            assertEquals("50' (L1)", invoke());
        }

        /**
         * An ordinary mid-game depth, {@code 12 * 50 == 600}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("formats an ordinary depth as feet and dungeon level")
        void formatsOrdinaryDepth() throws Exception {
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithMaxDepth(12));

            assertEquals("600' (L12)", invoke());
        }

        /**
         * C formats numbers in its "C" locale whatever the computer is set to, so a computer set to
         * Arabic shows the same digits.
         *
         * <p>Function showsPlainDigitsInAnyLocale coded on 270101, commented in full on 270101.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("shows plain digits on a computer set to Arabic")
        void showsPlainDigitsInAnyLocale() throws Exception {
            PlayerEventStatusUpdate.updatePlayerStatusView(statusViewWithMaxDepth(12));

            assertEquals("600' (L12)", inLocale("ar-EG", () -> invoke()));
        }
    }

    /**
     * Tests the private {@code likert(int, int)} against C's {@code likert(int x, int y,
     * uint8_t *attr)} ({@code [C] ui-player.c}).
     *
     * <p>Expected values are derived from the C source directly: the {@code y <= 0} divisor
     * guard, the {@code x < 0} early return, and the nine ratings of {@code switch ((x / y))},
     * of which C colours three ("Fair", "Good" and "Very Good") yellow. The method and the
     * {@code StringAndColour} record it returns are both private, so every test reaches them by
     * reflection.
     *
     * <p>Class Likert coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @author Rowan Crowther
     */
    @Nested
    @DisplayName("likert")
    class Likert {

        /**
         * Invokes the private method under test.
         *
         * @param skill the raw value to rate
         * @param level the divisor applied before bucketing
         * @return the resulting {@code StringAndColour}, typed as {@link Object} since the
         * record is private
         * @throws Exception if the method cannot be reached or throws
         */
        private Object invoke(int skill, int level) throws Exception {
            Method method = UIPlayer.class.getDeclaredMethod("likert", int.class, int.class);
            method.setAccessible(true);
            return method.invoke(uiPlayer, skill, level);
        }

        /**
         * Reads a {@code StringAndColour} record's {@code string} component.
         *
         * @param result the record instance, typed as {@link Object} since the class is private
         * @return its rating string
         * @throws Exception if the accessor cannot be reached
         */
        private String readString(Object result) throws Exception {
            Method method = result.getClass().getDeclaredMethod("string");
            method.setAccessible(true);
            return (String) method.invoke(result);
        }

        /**
         * Reads a {@code StringAndColour} record's {@code attr} component.
         *
         * @param result the record instance, typed as {@link Object} since the class is private
         * @return its display colour
         * @throws Exception if the accessor cannot be reached
         */
        private ColourEnum readAttr(Object result) throws Exception {
            Method method = result.getClass().getDeclaredMethod("attr");
            method.setAccessible(true);
            return (ColourEnum) method.invoke(result);
        }

        /**
         * Asserts the rating and colour {@code likert(skill, 1)} produces.
         *
         * @param skill          the value to rate
         * @param expectedString the expected rating string
         * @param expectedColour the expected display colour
         * @throws Exception if the method cannot be reached
         */
        private void assertRating(int skill, String expectedString, ColourEnum expectedColour)
                throws Exception {
            Object result = invoke(skill, 1);
            assertEquals(expectedString, readString(result), "skill " + skill);
            assertEquals(expectedColour, readAttr(result), "skill " + skill);
        }

        /**
         * A negative {@code skill} always rates "Very Bad" in red, regardless of {@code level} —
         * C's {@code x < 0} check runs before the divisor is ever applied
         * ({@code [C] ui-player.c}).
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("rates a negative skill as Very Bad regardless of level")
        void ratesNegativeSkillAsVeryBad() throws Exception {
            Object result = invoke(-1, 5);
            assertEquals("Very Bad", readString(result));
            assertEquals(ColourEnum.COLOUR_RED, readAttr(result));
        }

        /**
         * C's "paranoia" guard treats a non-positive {@code level} as {@code 1}
         * ({@code [C] ui-player.c}), so a {@code level} of zero or negative produces the same
         * rating as {@code level == 1} for the same {@code skill}.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("treats a non-positive level as one")
        void treatsNonPositiveLevelAsOne() throws Exception {
            Object viaOne = invoke(5, 1);
            Object viaZero = invoke(5, 0);
            Object viaNegative = invoke(5, -3);

            assertEquals(readString(viaOne), readString(viaZero));
            assertEquals(readAttr(viaOne), readAttr(viaZero));
            assertEquals(readString(viaOne), readString(viaNegative));
            assertEquals(readAttr(viaOne), readAttr(viaNegative));
        }

        /**
         * Every named bucket and its colour, walked at {@code level == 1} so {@code skill} is the
         * value bucketed directly, matching {@code ui-player.c}'s {@code switch} clause for
         * clause, including the three bands, "Fair", "Good" and "Very Good", that are yellow.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("buckets every rating band with its C colour")
        void bucketsEveryRatingBand() throws Exception {
            assertRating(0, "Bad", ColourEnum.COLOUR_RED);
            assertRating(1, "Bad", ColourEnum.COLOUR_RED);
            assertRating(2, "Poor", ColourEnum.COLOUR_RED);
            assertRating(3, "Fair", ColourEnum.COLOUR_YELLOW);
            assertRating(4, "Fair", ColourEnum.COLOUR_YELLOW);
            assertRating(5, "Good", ColourEnum.COLOUR_YELLOW);
            assertRating(6, "Very Good", ColourEnum.COLOUR_YELLOW);
            assertRating(7, "Excellent", ColourEnum.COLOUR_LIGHT_GREEN);
            assertRating(8, "Excellent", ColourEnum.COLOUR_LIGHT_GREEN);
            assertRating(9, "Superb", ColourEnum.COLOUR_LIGHT_GREEN);
            assertRating(13, "Superb", ColourEnum.COLOUR_LIGHT_GREEN);
            assertRating(14, "Heroic", ColourEnum.COLOUR_LIGHT_GREEN);
            assertRating(17, "Heroic", ColourEnum.COLOUR_LIGHT_GREEN);
            assertRating(18, "Legendary", ColourEnum.COLOUR_LIGHT_GREEN);
            assertRating(100, "Legendary", ColourEnum.COLOUR_LIGHT_GREEN);
        }

        /**
         * {@code level} divides {@code skill} with C's truncating integer division before
         * bucketing, not rounding — {@code 17 / 2 == 8}, landing in the "Excellent" band rather
         * than "Superb", which a rounded {@code 8.5} would reach.
         *
         * @throws Exception if the method cannot be reached
         */
        @Test
        @DisplayName("divides skill by level with integer truncation before bucketing")
        void dividesWithIntegerTruncation() throws Exception {
            Object result = invoke(17, 2);
            assertEquals("Excellent", readString(result));
            assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, readAttr(result));
        }
    }
}
