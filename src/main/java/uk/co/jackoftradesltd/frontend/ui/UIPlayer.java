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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.globals.ChannelRegistry;
import uk.co.jackoftradesltd.channel.messages.data.PlayerEventStatusUpdate;
import uk.co.jackoftradesltd.channel.utils.StringUtils;
import uk.co.jackoftradesltd.frontend.entries.UIEntry;
import uk.co.jackoftradesltd.frontend.entries.UIEntryIterator;
import uk.co.jackoftradesltd.frontend.globals.UIGlobals;
import uk.co.jackoftradesltd.frontend.screen.Term;
import uk.co.jackoftradesltd.frontend.screen.TermData;
import uk.co.jackoftradesltd.frontend.ui.globals.UIRegistry;
import uk.co.jackoftradesltd.frontend.ui.output.OutputRegion;
import uk.co.jackoftradesltd.frontend.ui.player.CharSheetConfig;
import uk.co.jackoftradesltd.frontend.ui.player.CharSheetResist;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Character-sheet display driver — the partial Java port of C's {@code ui-player.c} ("character
 * screens and dumps").
 *
 * <p>Owns the resistance-panel layout cache ({@link #cachedConfig}) built by
 * {@link #configureCharSheet()}, reused across draws while {@link #haveValidCharSheetConfig()}
 * still holds, and consulted by {@link #displayPlayer(PlayerDisplayMode)} before each draw.
 *
 * <p>Also owns the five-entry {@link #panels} dispatch table built once by the constructor,
 * pairing each of the top-left/misc/mid-left/combat/skills panels with its screen
 * {@link OutputRegion} and builder — the Java form of C's file-scope {@code panels[]} table in
 * {@code ui-player.c}.
 *
 * <p>Unlike C, which draws to the one global {@code Term}, each instance draws onto the
 * {@link TermData} handed to {@link #setTermData(TermData)}, and reads the player through the
 * {@link PlayerEventStatusUpdate} views and {@link SidebarModel} that carry player state across
 * the core-to-front-end message boundary rather than a {@code player} global. All five panel
 * builders ({@code getPanelX}) and the row helpers they call are ported.
 *
 * <p>Two parts of {@code ui-player.c} are not ported. The first is the rest of the drawing:
 * {@code display_panel}, {@code display_player_sust_info}, {@code display_player_flag_info} and
 * the {@code display_resistance_panel} and {@code display_player_equippy} it draws with, and
 * {@code display_player_xtra_info}. Until they are, {@link #displayPlayer(PlayerDisplayMode)}
 * draws only the stat block. The second is the character dump, {@code write_character_dump} and
 * {@code dump_save}, and {@code do_cmd_change_name}, the command that shows the sheet.
 *
 * <p>{@link #cnvStat(int, int)} is the one public static method, shared with the sidebar's stat
 * rows in {@code HandlersHolder}.
 *
 * <p>Class UIPlayer coded before 260925, commented in full on 260929, comment updated on 270101.
 *
 * @author Rowan Crowther
 */
public class UIPlayer {
    /**
     * The most characters of the speed text that {@link #showSpeed()} keeps. C's
     * {@code show_speed} ({@code [C] ui-player.c}) writes the text to a {@code char buffer[10]},
     * and the last byte holds the terminator, so nine characters are shown.
     *
     * <p>Field SPEED_BUFFER_SIZE coded on 270101, commented in full on 270101.
     */
    private static final int SPEED_BUFFER_SIZE = 9;

    /**
     * The eleven display colours a percentage-style skill rating is banded into, indexed by that
     * rating divided by ten (or, for Magic Devices, by thirteen) — the port of C's file-scope
     * {@code colour_table} array ({@code [C] ui-player.c}), read only by {@link #getPanelSkills()}.
     *
     * <p>Field colourTable coded before 260926, commented in full on 260926.
     */
    private static ColourEnum[] colourTable = new ColourEnum[]{ColourEnum.COLOUR_RED,
            ColourEnum.COLOUR_RED, ColourEnum.COLOUR_RED, ColourEnum.COLOUR_LIGHT_RED,
            ColourEnum.COLOUR_ORANGE, ColourEnum.COLOUR_YELLOW, ColourEnum.COLOUR_YELLOW,
            ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_GREEN, ColourEnum.COLOUR_LIGHT_GREEN,
            ColourEnum.COLOUR_LIGHT_BLUE};

    /**
     * The five character-sheet panel builders paired with their screen regions, built once by
     * the constructor — the Java form of C's file-scope {@code panels[]} table in
     * {@code ui-player.c}.
     *
     * <p>C reads the table in {@code display_player}, which takes the first entry, and in
     * {@code display_player_xtra_info}, which takes all five. {@link #displayPlayer(PlayerDisplayMode)}
     * reads the first entry here; {@code display_player_xtra_info} is not ported yet.
     *
     * <p>Field panels coded on 260925, commented in full on 260925, comment updated on 270101.
     */
    private PanelRegions[] panels;

    /**
     * The cached resistance-panel layout for the current player, built by
     * {@link #configureCharSheet()} and read back by {@link #haveValidCharSheetConfig()} on every
     * draw — the Java form of C's file-scope static {@code cached_config}
     * ({@code [C] ui-player.c}).
     *
     * <p>{@code null} until the first {@link #configureCharSheet()} call, mirroring C's
     * {@code static struct char_sheet_config *cached_config = NULL;} initialization. Once built,
     * it is reused across draws for as long as {@link #haveValidCharSheetConfig()} reports the
     * layout still matches the player's current body shape; when it does not, a fresh
     * {@link CharSheetConfig} replaces this field outright rather than being mutated in place.
     *
     * <p>Field cachedConfig coded before 260925, commented in full on 260925, comment updated on
     * 270101.
     */
    private CharSheetConfig cachedConfig = null;

    /**
     * The {@link TermData} this instance draws its character sheet onto, set once via
     * {@link #setTermData(TermData)}. Read by {@link #displayPlayer(PlayerDisplayMode)} for its
     * screen-clear and its {@link UIGlobals#getMainTermData()} comparison, and by
     * {@link #displayPlayerStatInfo()} to reach the {@link Term} its {@code cPutStr}/{@code putStr}
     * calls draw with. C carries the equivalent state globally rather than per-instance, since
     * {@code display_player_stat_info} ({@code [C] ui-player.c}) draws to the single active
     * terminal directly rather than through a field.
     *
     * <p>Field termData coded before 260925, commented in full on 260925, comment updated on 261230
     * and 270101.
     */
    private TermData termData;

    /**
     * Builds the five character-sheet panel/region pairings, in the same order as C's
     * file-scope {@code panels[]} table in {@code ui-player.c}: top-left
     * (name/class/title/HP/SP), misc (age/height/weight/etc.), mid-left, combat, and skills.
     * Each {@link PanelRegions} pairs a {@link OutputRegion} (position and size) and a
     * value-alignment flag with a method reference standing in for C's
     * {@code get_panel_*} function pointer, all read straight off C's brace-initialized rows.
     * Stores the five in {@link #panels}, the Java form of the same file-scope array.
     *
     * <p>Constructor UIPlayer coded on 260925, commented in full on 260925, comment updated on
     * 270101.
     */
    public UIPlayer() {
        OutputRegion region1 = new OutputRegion(1, 1, 40, 7);
        OutputRegion region2 = new OutputRegion(21, 1, 18, 3);
        OutputRegion region3 = new OutputRegion(1, 9, 24, 9);
        OutputRegion region4 = new OutputRegion(29, 9, 19, 9);
        OutputRegion region5 = new OutputRegion(52, 9, 20, 8);
        PanelRegions pr1 = new PanelRegions(region1, true, this::getPanelTopLeft);
        PanelRegions pr2 = new PanelRegions(region2, false, this::getPanelMisc);
        PanelRegions pr3 = new PanelRegions(region3, false, this::getPanelMidLeft);
        PanelRegions pr4 = new PanelRegions(region4, false, this::getPanelCombat);
        PanelRegions pr5 = new PanelRegions(region5, false, this::getPanelSkills);

        panels = new PanelRegions[]{pr1, pr2, pr3, pr4, pr5};
    }

    /**
     * Tests whether a UI entry belongs to both of the two categories named in {@code closure} —
     * the port of C's {@code check_for_two_categories} ({@code [C] ui-player.c}), used as
     * the iterator predicate throughout {@link #configureCharSheet()}.
     *
     * <p>A {@code null} entry is treated as not matching rather than passed on to
     * {@link UIEntry#uiEntryHasCategory(String)}, mirroring the fact that C's
     * {@code ui_entry_has_category} is never called with a null {@code entry} either — the
     * iterator only ever offers real entries to its predicate.
     *
     * <p>{@code closure} carries the two category names to test, in the same order on every call:
     * {@code closure[0]} is always {@code "CHAR_SCREEN1"} across every {@link #configureCharSheet()}
     * use, while {@code closure[1]} changes per call — {@code "stat_modifiers"} for the
     * stat-modifier pass, then in turn each of {@code "resistances"}, {@code "abilities"},
     * {@code "hindrances"} and {@code "modifiers"} for the four resistance-panel regions.
     *
     * <p>Method checkForTwoCategories coded before 260925, commented in full on 260925, comment
     * updated on 270101.
     *
     * @param closure a two-element array of category names to test against
     * @param entry   the UI entry to test, or {@code null}
     * @return {@code true} if {@code entry} is non-null and belongs to both named categories
     */
    private static boolean checkForTwoCategories(String[] closure,
                                                 UIEntry entry) {
        if (entry == null) return false;

        Optional<Integer> res1 = entry.uiEntryHasCategory(closure[0]);
        Optional<Integer> res2 = entry.uiEntryHasCategory(closure[1]);

        return (res1.isPresent() && res2.isPresent());
    }

    /**
     * Sets the {@link TermData} this instance draws its character sheet onto. C has no
     * equivalent setter, since {@code display_player_stat_info} and its neighbours write
     * straight to the active terminal rather than through a stored handle; see {@link #termData}
     * for why this instance carries one anyway.
     *
     * <p>Method setTermData coded before 260925, commented in full on 260925.
     *
     * @param termData the terminal this instance's character-sheet draws target from now on
     */
    public void setTermData(TermData termData) {
        this.termData = termData;
    }

    /**
     * Converts a raw stat value into its six-character, right-justified display form — the port of
     * C's {@code cnv_stat} ({@code [C] ui-display.c}, function {@code cnv_stat}).
     *
     * <p>Stats at or below 18 render as a plain right-justified number ({@code "    %2d"}). Above
     * 18, {@code stat} carries a bonus ({@code stat - 18}) rendered after a {@code "18/"} prefix:
     * a bonus of 220 or more collapses to the literal {@code "18/***"} (C's cap on displaying
     * a stat past its practical maximum); a bonus of 100 or more prints as three digits
     * ({@code "18/%03d"}); anything below that prints as two digits with a leading space
     * ({@code " 18/%02d"}) so every branch's output stays six characters wide. The 100 threshold is
     * inclusive on both sides ({@code bonus >= 100}), matching C's {@code else if (bonus >= 100)} —
     * a bonus of exactly 100 (a stat of 118) takes the three-digit branch, not the padded one.
     *
     * <p>{@code len} stands in for C's {@code out_len} argument, the size of the caller's output
     * buffer. {@code strnfmt} writes at most {@code out_len - 1} characters and reserves the last
     * byte for the terminating null, so the result is cut to {@code len - 1} characters when that
     * is shorter than the six the formatting produces: {@code cnvStat(18, 6)} gives {@code "    1"},
     * while {@code cnvStat(18, 32)} gives the full {@code "    18"}. Every current caller passes
     * 32 (C's callers pass {@code sizeof(buf)}, 80 in {@code display_player_stat_info}), so in
     * practice the string is never cut. A {@code len} of one yields the empty string; a {@code len}
     * of zero or less makes {@code len - 1} a negative {@link String#substring} bound and throws
     * {@link StringIndexOutOfBoundsException}, which C has no equivalent of, so callers must not
     * pass one.
     *
     * <p>Method cnvStat coded before 260925, commented in full on 260929.
     *
     * @param stat the raw stat value to format
     * @param len  the size of the notional output buffer, terminator included; the result holds at
     *             most {@code len - 1} characters
     * @return the six-character display string for {@code stat}, cut to {@code len - 1}
     * characters if that is shorter
     */
    public static String cnvStat(int stat, int len) {
        String result = "";
        // Stats above 18 need special treatment
        if (stat > 18) {
            int bonus = (stat - 18);

            if (bonus >= 220) {
                result = "18/***";
            } else if (bonus >= 100) {
                result = String.format(Locale.ROOT, "18/%03d", bonus);
            } else {
                result = String.format(Locale.ROOT, " 18/%02d", bonus);
            }
        } else {
            result = String.format(Locale.ROOT, "    %2d", stat);
        }

        int min = Math.min(len - 1, result.length());

        return result.substring(0, min);
    }

    /**
     * Builds an empty {@link Panel} with room for {@code size} rows — the Java form of C's
     * {@code panel_allocate} ({@code ui-player.c}, function {@code panel_allocate}), which
     * {@code mem_zalloc}s a {@code struct panel} and then sets {@code len} to zero, {@code max} to
     * its {@code n} argument, and {@code lines} to a freshly {@code mem_zalloc}'d, {@code max}-element
     * array. This port sets {@link Panel#len} and {@link Panel#max} the same way, field for field.
     * {@link Panel#lines} needs nothing here, because each new {@link Panel} creates its own list: an
     * empty, growable {@link ArrayList} rather than a pre-sized, zero-filled C array. The difference
     * is handled by the row fillers:
     * {@link Panel#panelLine(ColourEnum, String, String, Object...)} appends to that list, and
     * {@link Panel#space()} appends an explicit blank row where C's {@code panel_space} merely walks
     * past an already-zeroed slot, so {@link Panel#len} and the list's size stay equal throughout.
     *
     * <p>Called once per panel by each of the five {@code getPanelX} builders, each of which
     * then fills and returns the {@link Panel} it gets back. C's five
     * {@code get_panel_topleft}/{@code get_panel_midleft}/{@code get_panel_combat}/
     * {@code get_panel_skills}/{@code get_panel_misc} functions all open with their own
     * {@code panel_allocate} call. C's matching {@code panel_free} has no Java counterpart, since
     * the garbage collector reclaims the {@link Panel} once the caller drops it.
     *
     * <p>Method panelAllocate coded before 260925, commented in full on 260929, updated on 270101 when
     * the list moved to the field.
     *
     * @param size the panel's fixed row capacity, the Java form of C's {@code n} argument
     * @return a freshly built {@link Panel} with {@link Panel#len} zero and {@link Panel#max} set to
     * {@code size}
     */
    private Panel panelAllocate(int size) {
        Panel panel = new Panel();
        panel.setLen(0);
        panel.setMax(size);

        return panel;
    }

    /**
     * Builds the top-left character-sheet panel — name, race, class, title, HP and SP — the port
     * of C's {@code get_panel_topleft} ({@code [C] ui-player.c}, function {@code get_panel_topleft}).
     *
     * <p>Allocates a six-row {@link Panel} via {@link #panelAllocate(int)} and fills it, in the
     * same order as C, via six {@link Panel#panelLine(ColourEnum, String, String, Object...)}
     * calls, all in {@link ColourEnum#COLOUR_LIGHT_BLUE} matching C's {@code COLOUR_L_BLUE}: Name,
     * Race and Class each a plain {@code "%s"} of {@link SidebarModel#getName()},
     * {@link SidebarModel#getRaceName()} and {@link SidebarModel#getClassName()}, standing in for
     * C's {@code player->full_name}, {@code player->race->name} and {@code player->class->name};
     * Title a {@code "%s"} of the text chosen as described below; HP a {@code "%d/%d"} of
     * {@link SidebarModel#getCurrentHP()}/{@link SidebarModel#getMaxHP()}, standing in for C's
     * {@code player->chp}/{@code mhp}; and SP a {@code "%d/%d"} of
     * {@link SidebarModel#getCurrentSP()}/{@link SidebarModel#getMaxSP()}, standing in for C's
     * {@code player->csp}/{@code msp}. All six rows read {@link SidebarModel}, the front end's own
     * copy of these values, rather than a shared-cache view — the first panel moved wholesale onto
     * the core-to-front-end message boundary, per
     * {@code docs/implementation/260926_change_in_architecture_from_cache_to_messages.md}.
     *
     * <p>The Title row makes the choice C's {@code show_title} ({@code [C] ui-player.c}) makes:
     * {@code "[=-WIZARD-=]"} for a wizard, otherwise {@code "***WINNER***"} for a winner or for
     * anyone above {@link ChannelRegistry#getPYMaxLevel()}, otherwise the class title. The tests are
     * one chain in the same order as C's, so a wizard who has also won gets the wizard text alone.
     *
     * <p>The constructor stores a reference to this method as {@code pr1}'s builder.
     * {@link #displayPlayer(PlayerDisplayMode)} calls it through {@link PanelRegions#getPanel()} for
     * {@link PlayerDisplayMode#DISPLAY_FULL}; the returned {@link Panel} is not yet drawn, since
     * the {@code display_panel} renderer ({@code [C] ui-player.c}, function {@code display_panel})
     * that would read it is not ported yet.
     *
     * <p>Method getPanelTopLeft coded on 260925, commented in full on 260929, updated on 270101 for
     * the title choice and its order.
     *
     * @return a freshly built, fully populated six-row {@link Panel} for the top-left name/
     * race/class/title/HP/SP block
     */
    private Panel getPanelTopLeft() {
        Panel topLeft = panelAllocate(6);
        ColourEnum attr = ColourEnum.COLOUR_LIGHT_BLUE;

        topLeft.panelLine(attr, "Name", "%s",
                SidebarModel.getName());
        topLeft.panelLine(attr, "Race", "%s",
                SidebarModel.getRaceName());
        topLeft.panelLine(attr, "Class", "%s",
                SidebarModel.getClassName());
        String title;
        if (SidebarModel.isWizard())
            title = "[=-WIZARD-=]";
        else if (SidebarModel.isTotalWinner() || SidebarModel.getLevel() > ChannelRegistry.getPYMaxLevel())
            title = "***WINNER***";
        else
            title = SidebarModel.getTitle();
        topLeft.panelLine(attr, "Title", "%s",
                title);
        topLeft.panelLine(attr, "HP", "%d/%d",
                SidebarModel.getCurrentHP(),
                SidebarModel.getMaxHP());
        topLeft.panelLine(attr, "SP", "%d/%d",
                SidebarModel.getCurrentSP(),
                SidebarModel.getMaxSP());

        return topLeft;
    }

    /**
     * Builds the misc character-sheet panel — age, height, weight and turn counts — the port of
     * C's {@code get_panel_misc} ({@code [C] ui-player.c}, function {@code get_panel_misc}).
     *
     * <p>Allocates a seven-row {@link Panel} via {@link #panelAllocate(int)} and fills it, in the
     * same order as C, via seven {@link Panel#panelLine(ColourEnum, String, String, Object...)}
     * calls, all in {@link ColourEnum#COLOUR_LIGHT_BLUE} matching C's {@code COLOUR_L_BLUE}: Age a
     * plain {@code "%d"} of {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}'s
     * {@code age()}, standing in for C's {@code player->age}; Height a {@code "%d'%d\""} of that
     * same view's {@code height()} split into feet and inches ({@code height / 12} and
     * {@code height % 12}), matching C's {@code player->ht / 12}/{@code player->ht % 12} split and
     * its trailing literal inch mark; Weight a {@code "%dst %dlb"} of {@code weight()} split into
     * stone and pounds ({@code weight / 14} and {@code weight % 14}), matching C's
     * {@code player->wt / 14}/{@code player->wt % 14}; a label-only "Turns used:" spacer row with
     * no value; Game a plain {@code "%d"} of {@link PlayerEventStatusUpdate#getPlayerStatusView()}'s
     * {@code turn()}, standing in for C's global {@code turn}; Standard a plain {@code "%d"} of that
     * same view's {@code totalEnergy()} divided by 100, matching C's
     * {@code player->total_energy / 100}; and Resting a plain {@code "%d"} of
     * {@code restingTurn()}, matching C's {@code player->resting_turn}.
     *
     * <p>The "Turns used:" row is a real {@link Panel#panelLine(ColourEnum, String, String,
     * Object...)} call with an empty value string, not a {@link Panel#space()} call: as in C, it
     * carries a label and so is drawn by {@code display_panel}, which skips only rows whose label
     * is {@code null}.
     *
     * <p>The constructor stores a reference to this method as {@code pr2}'s builder. Nothing calls it
     * yet: in C the caller is {@code display_player_xtra_info} ({@code [C] ui-player.c}), which is not
     * ported.
     *
     * <p>Method getPanelMisc coded on 260926, commented in full on 260929, comment updated on 270101.
     *
     * @return a freshly built, fully populated seven-row {@link Panel} for the age/height/weight/
     * turn-count block
     */
    private Panel getPanelMisc() {
        Panel misc = panelAllocate(7);
        ColourEnum attr = ColourEnum.COLOUR_LIGHT_BLUE;

        int height = PlayerEventStatusUpdate.getPlayerCharSheetView().height();
        int weight = PlayerEventStatusUpdate.getPlayerCharSheetView().weight();

        misc.panelLine(attr, "Age", "%d",
                PlayerEventStatusUpdate.getPlayerCharSheetView().age());
        misc.panelLine(attr, "Height", "%d'%d\"", height / 12, height % 12);
        misc.panelLine(attr, "Weight", "%dst %dlb", weight / 14, weight % 14);
        misc.panelLine(attr, "Turns used:", "");
        misc.panelLine(attr, "Game", "%d",
                PlayerEventStatusUpdate.getPlayerStatusView().turn());
        misc.panelLine(attr, "Standard", "%d",
                PlayerEventStatusUpdate.getPlayerStatusView().totalEnergy() / 100);
        misc.panelLine(attr, "Resting", "%d",
                PlayerEventStatusUpdate.getPlayerStatusView().restingTurn());

        return misc;
    }

    /**
     * Builds the "Max Depth" panel value — the port of C's {@code show_depth} ({@code [C]
     * ui-player.c}, function {@code show_depth}).
     *
     * <p>A recorded maximum depth of zero returns the literal {@code "Town"}, matching C's own
     * {@code player->max_depth == 0} early return. Otherwise returns a {@code "%d' (L%d)"} of the
     * depth in feet ({@code depth * 50}) and the depth in dungeon levels ({@code depth}), reading
     * {@link PlayerEventStatusUpdate#getPlayerStatusView()}'s {@code maxDepth()} in place of C's
     * direct {@code player->max_depth} field read.
     *
     * <p>Called from {@link #getPanelMidLeft()} to build the mid-left panel's "Max Depth" row.
     *
     * <p>Method showDepth coded before 260925, commented in full on 260926.
     *
     * @return the formatted depth figure, or {@code "Town"} at depth zero
     */
    private String showDepth() {
        int depth = PlayerEventStatusUpdate.getPlayerStatusView().maxDepth();
        if (depth == 0)
            return "Town";

        return String.format(Locale.ROOT, "%d' (L%d)", depth * 50, depth);
    }

    /**
     * Builds the "Adv Exp" panel value — the port of C's {@code show_adv_exp}
     * ({@code ui-player.c}, function {@code show_adv_exp}).
     *
     * <p>Below the level cap ({@link ChannelRegistry#getPYMaxLevel()}), returns the experience
     * still needed to reach the next level: the {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}
     * {@code expToLevel()} table entry for the player's current level, indexed at
     * {@code level() - 1} to line a one-based {@link PlayerEventStatusUpdate#getPlayerStatusView()}
     * {@code level()} up with C's zero-based {@code player_exp[player->lev - 1]} lookup, scaled by
     * {@code expFactor()} and divided by 100, matching C's own
     * {@code player_exp[player->lev - 1] * player->expfact / 100L}. At or past the cap, returns the
     * literal {@code "********"} placeholder, matching C's cap branch exactly.
     *
     * <p>Called from {@link #getPanelMidLeft()} to build the mid-left panel's "Adv Exp" row.
     *
     * <p>Method showAdvanceExperience coded before 260925, commented in full on 260926.
     *
     * @return the formatted experience-still-needed figure, or {@code "********"} at or past the
     * level cap
     */
    private String showAdvanceExperience() {
        int maxLevel = ChannelRegistry.getPYMaxLevel();
        if (PlayerEventStatusUpdate.getPlayerStatusView().level() < maxLevel) {
            long advance = PlayerEventStatusUpdate.getPlayerCharSheetView()
                    .expToLevel()[PlayerEventStatusUpdate.getPlayerStatusView().level() - 1]
                    * PlayerEventStatusUpdate.getPlayerCharSheetView().expFactor() / 100L;
            return String.format(Locale.ROOT, "%d", advance);
        }
        return "********";
    }

    /**
     * Builds the mid-left character-sheet panel — level, experience, gold, encumbrance and
     * dungeon depth — the port of C's {@code get_panel_midleft} ({@code [C] ui-player.c},
     * function {@code get_panel_midleft}).
     *
     * <p>Allocates a nine-row {@link Panel} via {@link #panelAllocate(int)}, computes
     * {@code diff} via {@link #weightRemaining()} and an {@code attr} colour from it
     * ({@link ColourEnum#COLOUR_LIGHT_RED} when {@code diff} is negative,
     * {@link ColourEnum#COLOUR_LIGHT_GREEN} otherwise), matching C's own
     * {@code weight_remaining(player)} call and {@code diff < 0} colour choice. Fills the panel
     * in the same order as C's nine {@code panel_line}/{@code panel_space} calls: Level and Cur
     * Exp (each coloured via {@link #maxColour(int, int)}/{@link #maxColour(long, long)} against
     * the player's recorded maximum), Max Exp, Adv Exp (via {@link #showAdvanceExperience()}), a
     * blank spacer row (via {@link Panel#space()}), Gold, Burden ({@code attr}-coloured, a
     * {@code "%.1f lb"} of {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}'s
     * {@code totalWeight()} divided by ten), Overweight ({@code attr}-coloured, {@code diff}
     * split into whole and tenths via {@code -diff / 10} and {@code Math.abs(diff) % 10}), and
     * Max Depth (via {@link #showDepth()}).
     *
     * <p>The Level/Cur Exp/Max Exp/Adv Exp rows read
     * {@link PlayerEventStatusUpdate#getPlayerStatusView()}, and Gold the same view's
     * {@code gold()}; the encumbrance rows read
     * {@link PlayerEventStatusUpdate#getPlayerCharSheetView()} via {@link #weightRemaining()}.
     * Overweight's whole-and-tenths split takes {@code -diff / 10} and {@code Math.abs(diff) % 10}
     * separately, exactly as C does: {@code diff = -25} (over the limit) prints {@code "2.5 lb"},
     * {@code diff = 25} (under it) prints {@code "-2.5 lb"}, and a {@code diff} between 0 and 9
     * loses its sign because {@code -diff / 10} truncates to zero ({@code diff = 5} prints
     * {@code "0.5 lb"}). The "Burden" and "Overweight" rows share {@code attr}, so both turn light
     * red together.
     *
     * <p>The constructor stores a reference to this method as {@code pr3}'s builder. Nothing calls it
     * yet: in C the caller is {@code display_player_xtra_info} ({@code [C] ui-player.c}), which is not
     * ported.
     *
     * <p>Method getPanelMidLeft coded before 260925, commented in full on 260929, comment updated on
     * 270101.
     *
     * @return a freshly built, fully populated nine-row {@link Panel} for the mid-left
     * level/experience/gold/encumbrance/depth block
     */
    private Panel getPanelMidLeft() {
        Panel midLeft = panelAllocate(9);
        int diff = weightRemaining();
        ColourEnum attr = diff < 0 ? ColourEnum.COLOUR_LIGHT_RED : ColourEnum.COLOUR_LIGHT_GREEN;

        midLeft.panelLine(maxColour(PlayerEventStatusUpdate.getPlayerStatusView().level(),
                        PlayerEventStatusUpdate.getPlayerStatusView().maxLevel()), "Level", "%d",
                PlayerEventStatusUpdate.getPlayerStatusView().level());
        midLeft.panelLine(maxColour(PlayerEventStatusUpdate.getPlayerStatusView().experience(),
                        PlayerEventStatusUpdate.getPlayerStatusView().maxExperience()), "Cur Exp", "%d",
                PlayerEventStatusUpdate.getPlayerStatusView().experience());
        midLeft.panelLine(ColourEnum.COLOUR_LIGHT_GREEN, "Max Exp", "%d",
                PlayerEventStatusUpdate.getPlayerStatusView().maxExperience());
        midLeft.panelLine(ColourEnum.COLOUR_LIGHT_GREEN, "Adv Exp", "%s",
                showAdvanceExperience());
        midLeft.space();
        midLeft.panelLine(ColourEnum.COLOUR_LIGHT_GREEN, "Gold", "%d",
                PlayerEventStatusUpdate.getPlayerStatusView().gold());
        midLeft.panelLine(attr, "Burden", "%.1f lb",
                PlayerEventStatusUpdate.getPlayerCharSheetView().totalWeight() / 10.0F);
        // As in C, 0.1 to 0.9 lb under the limit shows no minus sign, because -diff / 10 is zero
        midLeft.panelLine(attr, "Overweight", "%d.%d lb", -diff / 10,
                Math.abs(diff) % 10);
        midLeft.panelLine(ColourEnum.COLOUR_LIGHT_GREEN, "Max Depth", "%s", showDepth());

        return midLeft;
    }

    /**
     * Builds the combat character-sheet panel — armour class, melee and ranged figures — the port
     * of C's {@code get_panel_combat} ({@code [C] ui-player.c}, function {@code get_panel_combat}).
     *
     * <p>Allocates a nine-row {@link Panel} via {@link #panelAllocate(int)} and fills it, all in
     * {@link ColourEnum#COLOUR_LIGHT_BLUE} matching C's {@code COLOUR_L_BLUE}: Armour a
     * {@code "[%d,%+d]"} of {@link SidebarModel#getBaseAc()} and {@link SidebarModel#getToAc()},
     * standing in for C's {@code player->known_state.ac}/{@code to_a}; a blank
     * spacer row (via {@link Panel#space()}); Melee a {@code "%dd%d,%+d"} of {@code meleeDice()},
     * {@code meleeSides()} and {@code meleeToD()}; To-hit a {@code "%d,%+d"} of a locally computed
     * {@code bth} ({@code meleeSkill() * 10 / BTH_PLUS_ADJ}, matching C's
     * {@code (player->state.skills[SKILL_TO_HIT_MELEE] * 10) / BTH_PLUS_ADJ}) divided by ten, and
     * {@code meleeToH()}; Blows a {@code "%d.%d/turn"} of {@code numBlows()} split into whole and
     * tenths ({@code numBlows() / 100} and {@code numBlows() / 10 % 10}); another blank spacer row;
     * Shoot to-dam a {@code "%+d"} of {@code rangedToD()}; To-hit again, of a freshly recomputed
     * {@code bth} for the bow ({@code shootSkill() * 10 / BTH_PLUS_ADJ}, matching C's own repeated
     * {@code * 10} for {@code SKILL_TO_HIT_BOW}) and {@code rangedToH()}; and Shots a
     * {@code "%d.%d/turn"} of {@code numShots()} split into whole and tenths. The melee and ranged
     * bonuses are separate components because C works them out separately: melee from the player's own
     * bonuses and the weapon's, ranged from the player's to-hit and the launcher's, leaving the
     * player's own to-dam out.
     *
     * <p>Unlike {@link #getPanelTopLeft()}, {@link #getPanelMisc()} and {@link #getPanelMidLeft()},
     * C's own {@code get_panel_combat} does not read flat {@code player} fields alone: it looks up
     * the equipped weapon and shooter itself via {@code equipped_item_by_slot_name} and, only when
     * one is equipped and identified, overrides {@code melee_dice}/{@code melee_sides} from the
     * weapon's {@code dd}/{@code ds} and adds {@code object_to_dam}/{@code object_to_hit} to
     * {@code dam}/{@code hit}, plus a further {@code +2} to melee {@code hit} when
     * {@code known_state.bless_wield} holds ({@code [C] ui-player.c}, function
     * {@code get_panel_combat}). This port keeps that lookup out of the method entirely: the
     * {@code meleeDice}/{@code meleeSides}/{@code meleeToD}/{@code meleeToH}/{@code rangedToD}/
     * {@code rangedToH} fields this method reads off
     * {@link PlayerEventStatusUpdate#getPlayerCharSheetView()} are meant to already carry that same
     * computation by the time they are pushed into the view from the middle side, keeping this
     * method — like its four siblings — a pure formatter over whatever the view hands it, and
     * keeping {@link uk.co.jackoftradesltd.channel.messages.data.PlayerCharSheetView} itself no
     * larger than it needs to be. That includes C's {@code melee_dice = 1, melee_sides = 1}
     * fallback for a player with no identified weapon: this method applies no default of its own,
     * so the values pushed into the view must already be {@code 1} and {@code 1} in that case.
     *
     * <p>The "Armour" label is a deliberate British-spelling divergence from C's American "Armor"
     * ({@code [C] ui-player.c}, function {@code get_panel_combat}); every other label matches C's
     * text verbatim, including the lowercase "To-hit" shared by both the melee and ranged rows here,
     * matching C's own identical lowercase spelling in both its own melee and ranged
     * {@code panel_line} calls.
     *
     * <p>The constructor stores a reference to this method as {@code pr4}'s builder. Nothing calls it
     * yet: in C the caller is {@code display_player_xtra_info} ({@code [C] ui-player.c}), which is not
     * ported.
     *
     * <p>Method getPanelCombat coded on 260926, commented in full on 260929, updated on 261227 to read
     * separate melee and ranged bonuses, and the armour figures from {@link SidebarModel}, comment
     * updated on 270101.
     *
     * @return a freshly built, fully populated nine-row {@link Panel} for the armour/melee/ranged
     * combat block
     */
    private Panel getPanelCombat() {
        Panel combat = panelAllocate(9);

        combat.panelLine(ColourEnum.COLOUR_LIGHT_BLUE, "Armour", "[%d,%+d]",
                SidebarModel.getBaseAc(), SidebarModel.getToAc());

        // Melee
        int bth = PlayerEventStatusUpdate.getPlayerCharSheetView().meleeSkill() * 10
                / ChannelRegistry.BTH_PLUS_ADJ;
        int dam = PlayerEventStatusUpdate.getPlayerCharSheetView().meleeToD();
        int hit = PlayerEventStatusUpdate.getPlayerCharSheetView().meleeToH();
        int meleeDice = PlayerEventStatusUpdate.getPlayerCharSheetView().meleeDice();
        int meleeSides = PlayerEventStatusUpdate.getPlayerCharSheetView().meleeSides();
        int blows = PlayerEventStatusUpdate.getPlayerCharSheetView().numBlows();

        combat.space();
        combat.panelLine(ColourEnum.COLOUR_LIGHT_BLUE, "Melee", "%dd%d,%+d", meleeDice,
                meleeSides, dam);
        combat.panelLine(ColourEnum.COLOUR_LIGHT_BLUE, "To-hit", "%d,%+d", bth / 10, hit);
        combat.panelLine(ColourEnum.COLOUR_LIGHT_BLUE, "Blows", "%d.%d/turn",
                blows / 100, blows / 10 % 10);

        // Ranged
        bth = (PlayerEventStatusUpdate.getPlayerCharSheetView().shootSkill() * 10)
                / ChannelRegistry.BTH_PLUS_ADJ;
        dam = PlayerEventStatusUpdate.getPlayerCharSheetView().rangedToD();
        hit = PlayerEventStatusUpdate.getPlayerCharSheetView().rangedToH();

        combat.space();
        combat.panelLine(ColourEnum.COLOUR_LIGHT_BLUE, "Shoot to-dam", "%+d", dam);
        combat.panelLine(ColourEnum.COLOUR_LIGHT_BLUE, "To-hit", "%d,%+d", bth / 10, hit);
        combat.panelLine(ColourEnum.COLOUR_LIGHT_BLUE, "Shots", "%d.%d/turn",
                PlayerEventStatusUpdate.getPlayerCharSheetView().numShots() / 10,
                PlayerEventStatusUpdate.getPlayerCharSheetView().numShots() % 10);

        return combat;
    }

    /**
     * Builds the "Speed" skills-panel value — the port of C's {@code show_speed}
     * ({@code [C] ui-player.c}, function {@code show_speed}).
     *
     * <p>A speed of exactly 110 (normal) returns the literal {@code "Normal"}, matching C's own
     * {@code tmp == 110} early return. Otherwise the multiplier C's {@code extract_energy} table
     * gives for {@code tmp} against the multiplier it gives for 110 is scaled by ten and split into
     * whole and tenths ({@code multiplier / 10} and {@code multiplier % 10}), and the result is
     * formatted one of two ways depending on
     * {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}'s {@code optionEffectiveSpeed()}
     * (C's {@code OPT(player, effective_speed)}): {@code "%d.%dx (%d)"} of the multiplier followed
     * by the raw speed offset from 110 when the option is on, or {@code "%d (%d.%dx)"} with the two
     * swapped when it is off. These are the formats of C's two {@code strnfmt} branches.
     *
     * <p>The text is then cut to {@link #SPEED_BUFFER_SIZE} characters, as {@code strnfmt} cuts it to
     * fit C's {@code char buffer[10]}. The longer texts lose their end in both: a speed of -10 with the
     * option off shows as {@code "-10 (0.5x"}, with no closing bracket. The text is all ASCII, so
     * counting characters here gives the same cut as C's count of bytes.
     *
     * <p>Reads {@code calcSpeed()} as {@code tmp} with no further adjustment. C's own
     * {@code show_speed} (and {@code get_panel_skills}'s separate local {@code skill}) each read
     * {@code player->state.speed} and then undo that state's own {@code TMD_FAST}/{@code TMD_SLOW}
     * adjustment locally ({@code tmp -= 10}/{@code tmp += 10}) before using it, recovering the
     * player's un-hastened, un-slowed speed for display. {@code calcSpeed()} is meant to arrive with
     * that adjustment already made on the middle side, rather than being adjusted here — the same
     * "computed upstream, formatted here" split {@link #getPanelCombat()}'s Javadoc describes for its
     * own fields. Nothing in the game sets it yet; see the note in {@link #getPanelSkills()}.
     *
     * <p>Called from {@link #getPanelSkills()} to build the panel's "Speed" row.
     *
     * <p>Method showSpeed coded before 260926, commented in full on 260926, updated on 270101 to cut
     * the text as C does.
     *
     * @return the formatted speed figure, or {@code "Normal"} at exactly 110
     */
    private String showSpeed() {
        int tmp = PlayerEventStatusUpdate.getPlayerCharSheetView().calcSpeed();
        if (tmp == 110)
            return "Normal";

        int multiplier = 10 * ChannelRegistry.extractEnergy(tmp)
                / ChannelRegistry.extractEnergy(110);
        int intMul = multiplier / 10;
        int decMul = multiplier % 10;
        String speedString;
        if (PlayerEventStatusUpdate.getPlayerCharSheetView().optionEffectiveSpeed())
            speedString = String.format(Locale.ROOT, "%d.%dx (%d)", intMul, decMul, tmp - 110);
        else
            speedString = String.format(Locale.ROOT, "%d (%d.%dx)", tmp - 110, intMul, decMul);

        int cut = Math.min(SPEED_BUFFER_SIZE, speedString.length());
        return speedString.substring(0, cut);
    }

    /**
     * Rates {@code skill} against {@code level} and pairs the rating with its display colour —
     * the Java form of C's {@code likert(int x, int y, uint8_t *attr)} in {@code ui-player.c},
     * which returns the rating string and sets {@code attr} to the same colour as a side effect.
     *
     * <p>Treats a non-positive {@code level} as {@code 1} first (C's "paranoia" guard against a
     * divide-by-zero), then a negative {@code skill} always rates "Very Bad" in red regardless of
     * {@code level}. Otherwise {@code skill / level} is bucketed into one of nine named ratings
     * — "Bad" through "Legendary" — each with a fixed colour, matching {@code ui-player.c}'s
     * {@code switch} clause for clause: "Bad" and "Poor" are red, "Fair", "Good" and "Very Good" are
     * yellow, and the four above them are light green.
     *
     * <p>Method likert coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @param skill the raw value being rated, e.g. the player's stealth skill
     * @param level the divisor applied to {@code skill} before bucketing; non-positive values are
     *              treated as {@code 1}
     * @return the rating string paired with the colour it should be drawn in
     */
    private StringAndColour likert(int skill, int level) {
        // Check for lower bounds
        if (level <= 0) level = 1;

        if (skill < 0) {
            return new StringAndColour("Very Bad", ColourEnum.COLOUR_RED);
        }

        // Analyse the value
        return switch (skill / level) {
            case 0, 1 -> new StringAndColour("Bad", ColourEnum.COLOUR_RED);
            case 2 -> new StringAndColour("Poor", ColourEnum.COLOUR_RED);
            case 3, 4 -> new StringAndColour("Fair", ColourEnum.COLOUR_YELLOW);
            case 5 -> new StringAndColour("Good", ColourEnum.COLOUR_YELLOW);
            case 6 -> new StringAndColour("Very Good", ColourEnum.COLOUR_YELLOW);
            case 7, 8 -> new StringAndColour("Excellent", ColourEnum.COLOUR_LIGHT_GREEN);
            case 9, 10, 11, 12, 13 -> new StringAndColour("Superb", ColourEnum.COLOUR_LIGHT_GREEN);
            case 14, 15, 16, 17 -> new StringAndColour("Heroic", ColourEnum.COLOUR_LIGHT_GREEN);
            default -> new StringAndColour("Legendary", ColourEnum.COLOUR_LIGHT_GREEN);
        };
    }

    /**
     * Builds the skills character-sheet panel — saving throw, stealth, the two disarm skills,
     * device use, searching, infravision and speed — the port of C's {@code get_panel_skills}
     * ({@code [C] ui-player.c}, function {@code get_panel_skills}).
     *
     * <p>Allocates an eight-row {@link Panel} via {@link #panelAllocate(int)} and fills it, in the
     * same order as C: Saving Throw a {@code "%d%%"} of {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}'s
     * {@code saveSkill()} clamped to 0–100, coloured via {@link #colourTable}, standing in for C's
     * {@code player->state.skills[SKILL_SAVE]}; Stealth a {@code "%s"} via {@link #likert(int, int)}
     * of {@code stealthSkill()}; Disarm - phys. and Disarm - magic each a {@code "%d%%"} of their
     * skill minus {@code depth / 5} (read from
     * {@link PlayerEventStatusUpdate#getPlayerStatusView()}'s {@code depth()}, standing in for C's
     * {@code cave ? cave->depth : 0}), clamped to 2–100; Magic Devices a plain {@code "%d"} of
     * {@code deviceSkill()}, coloured via {@link #colourTable} at a thirteenth rather than a tenth
     * of the skill, matching C's own {@code colour_table[skill / 13]}; Searching a {@code "%d%%"} of
     * {@code searchSkill()} clamped to 0–100; Infravision a {@code "%d ft"} of {@code infra()}
     * multiplied by ten, standing in for C's {@code player->state.see_infra * 10} — {@code infra()}
     * itself is stored in the same ten-foot units as C's {@code see_infra}; and Speed a {@code "%s"}
     * via {@link #showSpeed()}, coloured {@link ColourEnum#COLOUR_LIGHT_UMBER} below 110 and
     * {@link ColourEnum#COLOUR_LIGHT_GREEN} at or above it, matching C's own {@code skill < 110}
     * test on {@code calcSpeed()} — see {@link #showSpeed()} for why neither this test nor that
     * method itself re-applies a fast/slow adjustment the way C's own {@code get_panel_skills} and
     * {@code show_speed} each do locally.
     *
     * <p>{@link #colourTable} has eleven entries, so the Magic Devices row's {@code skill / 13}
     * index runs off the end once {@code deviceSkill()} reaches 143. C indexes past its own
     * {@code colour_table} there (undefined behaviour); this port throws
     * {@link ArrayIndexOutOfBoundsException} instead. The other rows are clamped to 0–100 first,
     * so their {@code skill / 10} index never exceeds ten.
     *
     * <p>The constructor stores a reference to this method as {@code pr5}'s builder. Nothing calls it
     * yet: in C the caller is {@code display_player_xtra_info} ({@code [C] ui-player.c}), which is not
     * ported.
     *
     * <p><b>Outstanding:</b> {@code saveSkill}, {@code stealthSkill}, {@code disarmPhysSkill},
     * {@code disarmMagicSkill}, {@code deviceSkill}, {@code searchSkill}, {@code infra} and
     * {@code calcSpeed} have no {@code updatePlayerCharSheet*} setter yet, so every row this method
     * builds currently reads {@link PlayerEventStatusUpdate}'s all-zero construction default rather
     * than a real value.
     *
     * <p>Method getPanelSkills coded before 260926, commented in full on 260929, comment updated on
     * 270101.
     *
     * @return a freshly built, fully populated eight-row {@link Panel} for the skills block
     */
    private Panel getPanelSkills() {
        Panel skills = panelAllocate(8);

        int depth = PlayerEventStatusUpdate.getPlayerStatusView().depth();

        // Saving throws
        int skill = Math.clamp(PlayerEventStatusUpdate.getPlayerCharSheetView().saveSkill(), 0, 100);
        skills.panelLine(colourTable[skill / 10], "Saving Throw", "%d%%", skill);

        // Stealth
        StringAndColour col = likert(PlayerEventStatusUpdate.getPlayerCharSheetView().stealthSkill(), 1);
        skills.panelLine(col.attr(), "Stealth", "%s", col.string());

        // Physical disarming - based on disarming a dungeon trap
        skill = Math.clamp(PlayerEventStatusUpdate.getPlayerCharSheetView().disarmPhysSkill() - depth / 5,
                2, 100);
        skills.panelLine(colourTable[skill / 10], "Disarm - phys.", "%d%%", skill);

        // Magical disarming 
        skill = Math.clamp(PlayerEventStatusUpdate.getPlayerCharSheetView().disarmMagicSkill() - depth / 5,
                2, 100);
        skills.panelLine(colourTable[skill / 10], "Disarm - magic", "%d%%", skill);

        // Magic devices. Not clamped, as in C: a skill of 143 or more runs off the end of colourTable
        skill = PlayerEventStatusUpdate.getPlayerCharSheetView().deviceSkill();
        skills.panelLine(colourTable[skill / 13], "Magic Devices", "%d", skill);

        // Searching ability
        skill = Math.clamp(PlayerEventStatusUpdate.getPlayerCharSheetView().searchSkill(), 0, 100);
        skills.panelLine(colourTable[skill / 10], "Searching", "%d%%", skill);

        // Infravision
        skills.panelLine(ColourEnum.COLOUR_LIGHT_GREEN, "Infravision", "%d ft",
                PlayerEventStatusUpdate.getPlayerCharSheetView().infra() * 10);

        // Speed
        skill = PlayerEventStatusUpdate.getPlayerCharSheetView().calcSpeed();
        ColourEnum attr = skill < 110 ? ColourEnum.COLOUR_LIGHT_UMBER
                : ColourEnum.COLOUR_LIGHT_GREEN;
        skills.panelLine(attr, "Speed", "%s", showSpeed());

        return skills;
    }

    /**
     * Chooses the colour a value/maximum pair displays in — the port of C's {@code max_color}
     * ({@code [C] ui-player.c}, function {@code max_color}; the C name keeps the American
     * spelling even though this project's colour vocabulary elsewhere follows British spelling).
     *
     * <p>{@code val < max} — the value is still short of its recorded maximum — returns
     * {@link ColourEnum#COLOUR_YELLOW}; anything else, including {@code val == max}, returns
     * {@link ColourEnum#COLOUR_LIGHT_GREEN}, matching C's {@code val < max} test exactly (the
     * boundary sits on the green side in both).
     *
     * <p>In C, {@code get_panel_midleft} calls {@code max_color} twice, for the Level and Cur Exp
     * rows; {@link #getPanelMidLeft()} calls this overload the same way, for its Level row.
     *
     * <p>Method maxColour(int, int) coded on 260925, commented in full on 260925.
     *
     * @param val the value being displayed, e.g. the player's current level
     * @param max the value's recorded maximum, e.g. the player's max level
     * @return {@link ColourEnum#COLOUR_YELLOW} if {@code val} is below {@code max},
     * {@link ColourEnum#COLOUR_LIGHT_GREEN} if it is at or above it
     */
    private ColourEnum maxColour(int val, int max) {
        return val < max ? ColourEnum.COLOUR_YELLOW : ColourEnum.COLOUR_LIGHT_GREEN;
    }

    /**
     * Chooses the colour a value/maximum pair displays in — the {@code long} overload of
     * {@link #maxColour(int, int)}, itself the port of C's {@code max_color} ({@code [C]
     * ui-player.c}, function {@code max_color}). C's {@code max_color} only ever takes
     * {@code int} ({@code player->lev}/{@code max_lev} are {@code int16_t}, and
     * {@code player->exp}/{@code max_exp} are {@code int32_t}); this overload exists because
     * {@link uk.co.jackoftradesltd.channel.messages.data.PlayerStatusView#experience()} and
     * {@link uk.co.jackoftradesltd.channel.messages.data.PlayerStatusView#maxExperience()} are
     * held as {@code long} on the Java side, so the Cur Exp row can call {@code maxColour}
     * without narrowing either argument first.
     *
     * <p>{@code val < max} — the value is still short of its recorded maximum — returns
     * {@link ColourEnum#COLOUR_YELLOW}; anything else, including {@code val == max}, returns
     * {@link ColourEnum#COLOUR_LIGHT_GREEN}, matching C's {@code val < max} test exactly (the
     * boundary sits on the green side in both).
     *
     * <p>In C, {@code get_panel_midleft} calls {@code max_color} twice, for the Level and Cur
     * Exp rows; {@link #getPanelMidLeft()} calls this overload for its Cur Exp row and the
     * {@code int} overload for its Level row.
     *
     * <p>Method maxColour(long, long) coded on 260925, commented in full on 260925, comment updated on
     * 270101.
     *
     * @param val the value being displayed, e.g. the player's current experience
     * @param max the value's recorded maximum, e.g. the player's max experience
     * @return {@link ColourEnum#COLOUR_YELLOW} if {@code val} is below {@code max},
     * {@link ColourEnum#COLOUR_LIGHT_GREEN} if it is at or above it
     */
    private ColourEnum maxColour(long val, long max) {
        return val < max ? ColourEnum.COLOUR_YELLOW : ColourEnum.COLOUR_LIGHT_GREEN;
    }

    /**
     * Computes how much more weight the player can carry before becoming burdened — the port
     * of C's {@code weight_remaining}, {@code player-calcs.c}.
     *
     * <p>{@code 60 * weightLimit - totalWeight - 1}, both operands in tenth-pounds. C recomputes
     * {@code adj_str_wgt[state.stat_ind[STAT_STR]]} directly here rather than routing through
     * its own {@code weight_limit} helper (also {@code player-calcs.c}), which returns that same
     * table entry multiplied by 100 for a different calculation (the carry-limit used for the
     * speed-penalty threshold). {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}'s
     * {@code weightLimit} field carries the raw, unscaled table entry to match — not
     * {@link uk.co.jackoftradesltd.middle.player.PlayerState#weightLimit()}'s ×100 figure,
     * despite the shared name.
     *
     * <p>The {@code - 1} makes the boundary exclusive: a player carrying exactly
     * {@code 60 * weightLimit} tenth-pounds gets {@code -1}, and so counts as over the limit.
     *
     * <p>Called once, from {@link #getPanelMidLeft()}, whose result ({@code diff}) picks the
     * colour of the "Burden" and "Overweight" rows and supplies the "Overweight" figure itself.
     *
     * <p>Method weightRemaining coded on 260925, commented in full on 260929.
     *
     * @return the tenth-pounds still available before the player is burdened; negative once over
     * the limit
     */
    private int weightRemaining() {
        return 60 * PlayerEventStatusUpdate.getPlayerCharSheetView().weightLimit() -
                PlayerEventStatusUpdate.getPlayerCharSheetView().totalWeight() - 1;
    }

    /**
     * Displays the character sheet in one of two modes - the port of C's {@code display_player}
     * ({@code [C] ui-player.c}, function {@code display_player}).
     *
     * <p>Rebuilds the cached resistance-panel layout first if {@link #haveValidCharSheetConfig()}
     * reports it stale, matching C's own {@code have_valid_char_sheet_config}/
     * {@code configure_char_sheet} guard, then clears the screen. The guard that follows mirrors
     * C's {@code Term != angband_term[0] && !player->upkeep->playing}: when this instance is not
     * drawing onto the main terminal and the player is not currently playing, the method returns
     * without drawing anything. {@link #termData} stands in for C's {@code Term}, and
     * {@link UIGlobals#getMainTermData()} for {@code angband_term[0]}. Past that guard,
     * {@link #displayPlayerStatInfo()} draws the stat block common to both modes.
     *
     * <p>{@link PlayerDisplayMode#DISPLAY_FULL} only goes as far as building the top-left panel via
     * {@link PanelRegions#getPanel()} - the {@code display_panel} call that would draw it, the
     * sustain-flags panel ({@code display_player_sust_info}) and the other-flags panel
     * ({@code display_player_flag_info}) that C's own {@code mode} branch goes on to call are none
     * of them ported yet, so the built {@link Panel} is discarded rather than drawn.
     * {@link PlayerDisplayMode#DISPLAY_EXTRA} does even less: the stand-in for C's
     * {@code display_player_xtra_info} call is only a commented-out line, so this branch draws
     * nothing beyond the shared stat block.
     *
     * <p><b>Outstanding:</b> neither mode draws a finished character sheet yet - both are stubs
     * beyond {@link #displayPlayerStatInfo()}, awaiting {@code display_panel},
     * {@code display_player_sust_info}, {@code display_player_flag_info} and
     * {@code display_player_xtra_info}.
     *
     * <p>Where C tests {@code mode} for truthiness, this takes a {@link PlayerDisplayMode}: any
     * value other than {@link PlayerDisplayMode#DISPLAY_FULL} takes the {@code else} arm, matching
     * C's {@code mode == 0} branch. Unlike C, a {@code null} {@link #termData} (no prior
     * {@link #setTermData(TermData)} call) throws {@link NullPointerException} at the screen clear.
     *
     * <p>Method displayPlayer coded before 260925, commented in full on 260929, updated on 261230 to
     * compare with the main terminal rather than the active one, comment updated on 270101.
     *
     * @param mode which of the two character-sheet layouts to draw
     */
    public void displayPlayer(PlayerDisplayMode mode) {
        if (!haveValidCharSheetConfig()) {
            configureCharSheet();
        }

        // Erase the screen
        termData.getTerm().clearFrom(0);

        if (termData != UIGlobals.getMainTermData()
                && !PlayerEventStatusUpdate.getPlayerCharSheetView().playerIsPlaying())
            return;

        displayPlayerStatInfo();

        if (mode == PlayerDisplayMode.DISPLAY_FULL) {
            Panel p = panels[0].getPanel();
            // TODO draw p with display_panel, then call display_player_sust_info and
            // display_player_flag_info, once those three are ported
        } else {
            // displayPlayerXtraInfo();
        }

    }

    /**
     * Draws the six stat-block columns (current/self, race bonus, class bonus, equipment bonus,
     * modified maximum, and — when a stat is drained — the currently-used value) for every stat in
     * turn — the port of C's {@code display_player_stat_info} ({@code [C] ui-player.c}, function
     * {@code display_player_stat_info}).
     *
     * <p>Column headers are written once at {@code row - 1}, then each of the
     * {@link ChannelRegistry#STAT_MAX} stats gets one row starting at {@code row = 2}: the stat's
     * name (from {@link UIRegistry#statNames} normally, {@link UIRegistry#statReducedNames} when
     * {@code currentStats[index] < maxStats[index]} indicates a drained stat, mirroring C's
     * {@code stat_cur[i] < stat_max[i]} choice between {@code stat_names} and
     * {@code stat_names_reduced}), a {@code "!"} marker when {@code maxStats[index]} equals
     * {@code 18 + 100} (C's natural-maximum indicator), the natural maximum and modified maximum
     * via {@link #cnvStat(int, int)}, and the race/class/equipment bonuses each formatted as a signed
     * three-digit number ({@code "%+3d"}, matching C's {@code strnfmt} calls). The drained-use
     * column is gated on the same {@code currentStats[index] < maxStats[index]} test as the
     * name-column choice, exactly as C tests {@code stat_cur[i] < stat_max[i]} twice rather than
     * caching the comparison.
     *
     * <p>The seven stat arrays are the Java stand-ins for C's direct field reads, from two views:
     * {@link PlayerEventStatusUpdate#getPlayerStatusView()} supplies {@code currentStats()} and
     * {@code maxStats()} ({@code player->stat_cur}, {@code player->stat_max}), and
     * {@link PlayerEventStatusUpdate#getPlayerCharSheetView()} supplies
     * {@code playerRaceStatBonuses()} ({@code player->race->r_adj}),
     * {@code playerClassStatBonuses()} ({@code player->class->c_adj}),
     * {@code playerEquipStatBonuses()} ({@code player->state.stat_add}),
     * {@code playerStatTop()} ({@code player->state.stat_top}) and
     * {@code playerStatUse()} ({@code player->state.stat_use}). All three {@link #cnvStat(int, int)}
     * calls pass a {@code len} of 32, where C passes {@code sizeof(buf)}, which is 80; the text is six
     * characters, so neither cuts it. Drawing itself goes through
     * {@link #termData}'s {@link Term}, standing in for C's implicit draw onto the active terminal.
     *
     * <p>Called from {@link #displayPlayer(PlayerDisplayMode)} as the second stage of the
     * character-sheet draw, after the screen clear and before the (not yet ported) resistance-panel
     * and stat-modifier passes.
     *
     * <p>Method displayPlayerStatInfo coded before 260925, commented in full on 260929, comment updated
     * on 270101.
     */
    private void displayPlayerStatInfo() {
        int[] currentStats = PlayerEventStatusUpdate.getPlayerStatusView().currentStats();
        int[] maxStats = PlayerEventStatusUpdate.getPlayerStatusView().maxStats();
        int[] raceStatBonuses = PlayerEventStatusUpdate.getPlayerCharSheetView().playerRaceStatBonuses();
        int[] classStatBonuses = PlayerEventStatusUpdate.getPlayerCharSheetView().playerClassStatBonuses();
        int[] equipStatBonuses = PlayerEventStatusUpdate.getPlayerCharSheetView().playerEquipStatBonuses();
        int[] statTop = PlayerEventStatusUpdate.getPlayerCharSheetView().playerStatTop();
        int[] statUse = PlayerEventStatusUpdate.getPlayerCharSheetView().playerStatUse();

        Term term = termData.getTerm();

        int row = 2;
        int col = 42;

        // Print out the labels for the columns
        term.cPutStr(ColourEnum.COLOUR_WHITE, "  Self", row - 1, col + 5);
        term.cPutStr(ColourEnum.COLOUR_WHITE, " RB", row - 1, col + 12);
        term.cPutStr(ColourEnum.COLOUR_WHITE, " CB", row - 1, col + 16);
        term.cPutStr(ColourEnum.COLOUR_WHITE, " EB", row - 1, col + 20);
        term.cPutStr(ColourEnum.COLOUR_WHITE, "  Best", row - 1, col + 24);

        // Display the stats
        for (int index = 0; index < ChannelRegistry.STAT_MAX; index++) {
            // Reduced or normal
            if (currentStats[index] < maxStats[index]) {
                term.putStr(UIRegistry.statReducedNames[index], row + index, col);
            } else {
                term.putStr(UIRegistry.statNames[index], row + index, col);
            }

            // Indicate natural maximum
            if (maxStats[index] == 18 + 100)
                term.putStr("!", row + index, col + 3);

            // Internal "natural" maximum
            String max = cnvStat(maxStats[index], 32);
            term.cPutStr(ColourEnum.COLOUR_LIGHT_GREEN, max, row + index, col + 5);

            // Race bonuses
            String race = String.format(Locale.ROOT, "%+3d", raceStatBonuses[index]);
            term.cPutStr(ColourEnum.COLOUR_LIGHT_BLUE, race, row + index, col + 12);

            // Class bonuses
            String classBonus = String.format(Locale.ROOT, "%+3d", classStatBonuses[index]);
            term.cPutStr(ColourEnum.COLOUR_LIGHT_BLUE, classBonus, row + index, col + 16);

            // Equipment bonuses
            String equip = String.format(Locale.ROOT, "%+3d", equipStatBonuses[index]);
            term.cPutStr(ColourEnum.COLOUR_LIGHT_BLUE, equip, row + index, col + 20);

            // Resulting modified max value
            String total = cnvStat(statTop[index], 32);
            term.cPutStr(ColourEnum.COLOUR_LIGHT_GREEN, total, row + index, col + 24);

            // Only display statUse if there has been draining.
            if (currentStats[index] < maxStats[index]) {
                String use = cnvStat(statUse[index], 32);
                term.cPutStr(ColourEnum.COLOUR_YELLOW, use, row + index, col + 31);
            }
        }

    }

    /**
     * Builds and caches the character-sheet's resistance-panel layout for the current player —
     * the port of C's {@code configure_char_sheet} ({@code [C] ui-player.c}, function
     * {@code configure_char_sheet}). Replaces {@link #cachedConfig} outright with a
     * freshly-populated {@link CharSheetConfig}; C instead frees and reallocates
     * {@code cached_config} via {@code release_char_sheet_config} ({@code [C] ui-player.c}, function
     * {@code release_char_sheet_config}), but the two reach the same end state, since neither
     * leaves any part of the previous layout observable afterwards.
     *
     * <p>First builds the stat-modifier entry list: every {@link UIEntry} in both the
     * {@code "CHAR_SCREEN1"} and {@code "stat_modifiers"} categories, capped at
     * {@link ChannelRegistry#STAT_MAX} because the stat-modifier display is hardwired to that many
     * rows — C applies the same {@code STAT_MAX} clamp for the same reason, in the same function.
     *
     * <p>Then, for each of the four resistance-panel regions ({@code "resistances"},
     * {@code "abilities"}, {@code "hindrances"}, {@code "modifiers"}, in that order): positions
     * the region's {@link OutputRegion} at column {@code index * (resCols + 1)}, row
     * {@code 2 + STAT_MAX} and width {@code resCols}; counts the matching entries and, if fitting
     * them plus two rows of chrome below that region's row would overflow row 22, shortens the
     * count to {@code 20 - row} instead — the same 22/20 bounds C uses to keep the panel inside
     * its display; then, for each matching entry in turn, builds
     * a {@link CharSheetResist} wrapping it, files it under that region's index and that entry's
     * position within the region via
     * {@link CharSheetConfig#setResistsByRegion(int, int, CharSheetResist)}, and computes its
     * display label via {@link #getUIEntryLabel} with a trailing {@code ":"} appended — standing
     * in for C's separate {@code get_ui_entry_label} plus {@code text_mbstowcs} call that writes
     * the colon over the terminating null in the last slot of the entry's own six-character label
     * buffer. With {@code resNLabel} of 6, {@link #getUIEntryLabel} yields five characters, so the
     * stored label is those five plus {@code ":"}, six in all. {@link CharSheetConfig}'s resist
     * storage, keyed by (region, entry-within-region), is the Java form of C's
     * {@code resists_by_region[i][j]} — an array of pointers, each to a separately-sized array of
     * per-region entries.
     *
     * <p>{@link CharSheetConfig#getResRows()} tracks the largest per-region entry count seen
     * across all four regions as the loop runs; once every region has been processed, every
     * region's {@code pageRows} is set to that maximum plus two, in a final pass mirroring C's own
     * closing loop.
     *
     * <p>C's {@code initialize_ui_entry_iterator}/{@code release_ui_entry_iterator} pairing has no
     * explicit release here: {@link UIEntryCode#initializeUIEntryIterator} returns an ordinary
     * object that is simply dropped once the pass is done. {@code resNLabel} is fixed at 6 and
     * {@code resCols} is derived from it plus one and the body part count from
     * {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}, which is exactly the sum
     * {@link #haveValidCharSheetConfig()} later re-derives to detect a stale layout.
     *
     * <p>Called from {@link #displayPlayer(PlayerDisplayMode)} whenever
     * {@link #haveValidCharSheetConfig()} reports no usable layout.
     *
     * <p>Method configureCharSheet coded before 260925, commented in full on 260929, comment updated on
     * 270102.
     */
    private void configureCharSheet() {
        String[] regionCategories = {"resistances", "abilities", "hindrances", "modifiers"};
        cachedConfig = new CharSheetConfig();

        String[] testCategories = {"CHAR_SCREEN1", "stat_modifiers"};
        UIEntryIterator uiIter = UIEntryCode.initializeUIEntryIterator(UIPlayer::checkForTwoCategories, testCategories,
                testCategories[1]);
        int num = Math.min(uiIter.getNum(), ChannelRegistry.STAT_MAX);

        cachedConfig.setNStatModEntries(num);
        cachedConfig.initStatModEntries(num);
        for (int index = 0; index < num; index++) {
            cachedConfig.setStatModEntry(index, uiIter.advance());
        }

        cachedConfig.setResNLabel(6);
        cachedConfig.setResCols(cachedConfig.getResNLabel() + 1
                + PlayerEventStatusUpdate.getPlayerCharSheetView().bodyCount());
        cachedConfig.setResRows(0);

        for (int index = 0; index < 4; index++) {
            cachedConfig.getResRegion(index).setCol(index *
                    (cachedConfig.getResCols() + 1));
            cachedConfig.getResRegion(index).setRow(2 + ChannelRegistry.STAT_MAX);
            cachedConfig.getResRegion(index).setWidth(cachedConfig.getResCols());

            testCategories[1] = regionCategories[index];
            uiIter = UIEntryCode.initializeUIEntryIterator(UIPlayer::checkForTwoCategories, testCategories,
                    regionCategories[index]);
            num = uiIter.getNum();
            // Fit in a 24 row display; leave at least one row blank before prompt on last row.
            if (num + 2 + cachedConfig.getResRegion(index).getRow() > 22) {
                num = 20 - cachedConfig.getResRegion(index).getRow();
            }
            cachedConfig.setNResistsByRegion(index, num);
            for (int iterIndex = 0; iterIndex < num; iterIndex++) {
                UIEntry uiEntry = uiIter.advance();

                CharSheetResist resist = new CharSheetResist(uiEntry);
                cachedConfig.setResistsByRegion(index, iterIndex, resist);
                String label = getUIEntryLabel(uiEntry, cachedConfig.getResNLabel(), true,
                        cachedConfig.getResistsByRegion(index, iterIndex).getLabel()) + ":";
                cachedConfig.getResistsByRegion(index, iterIndex).setLabel(label);
            }

            if (cachedConfig.getResRows() < cachedConfig.getNResistsByRegion(index)) {
                cachedConfig.setResRows(cachedConfig.getNResistsByRegion(index));
            }
        }

        for (int index = 0; index < 4; index++) {
            cachedConfig.getResRegion(index).setPageRows(cachedConfig.getResRows() + 2);
        }
    }

    /**
     * Builds a label for a UI entry, padded or truncated to an exact display width — the port of
     * C's {@code get_ui_entry_label} ({@code [C] ui-entry.c}, function {@code get_ui_entry_label}).
     *
     * <p>{@code length} counts the visible characters only; C's buffer additionally reserves a
     * terminating null, so where C computes padding and truncation against {@code length - 1},
     * the returned {@link String} (no terminator to reserve) reproduces that same
     * {@code length - 1} content width directly. A {@code length} of zero or less is a no-op
     * that returns {@code label} unchanged, matching C's early return before the buffer is ever
     * touched; a {@code length} of one returns the empty string, standing in for C's single
     * null-only buffer.
     *
     * <p>The source text comes from {@link UIEntry#getShortenedLabel(int)} when {@code length}
     * falls within {@link UIRegistry#MAX_SHORTENED} plus one, and from {@link UIEntry#getLabel()}
     * otherwise, exactly as C selects between {@code entry->shortened_labels} and
     * {@code entry->label}. The shortened label is fetched at index {@code length - 2}, the same
     * subscript C uses on {@code shortened_labels[]}, and the text's length is taken from the
     * {@link String} itself rather than from C's separately-stored {@code nshortened}/{@code nlabel}
     * counts. If that source text is too long for the requested width it is
     * truncated to {@code length - 1} characters; if it is too short it is padded with spaces on
     * the side {@code padLeft} names, {@code length - 1 - numChars} of them, so the padded and
     * truncated cases both end up with the same content width.
     *
     * <p>The padding is a literal {@code " "}, repeated. C pads with a wide-character space that it
     * converts once, on the first call, and keeps in the function-static {@code spc}; Java has nothing
     * to convert, so neither {@code spc} nor its {@code first_call} flag is ported.
     *
     * <p>Called from {@link #configureCharSheet()} while laying out the resistance panel.
     *
     * <p>Method getUIEntryLabel coded before 260925, commented in full on 260929, comment updated on
     * 270101.
     *
     * @param entry   the UI entry whose label text is being formatted
     * @param length  the desired content width in characters; zero or less is a no-op, one
     *                returns the empty string
     * @param padLeft {@code true} pads on the left, {@code false} pads on the right
     * @param label   the fallback value returned unchanged when {@code length} is zero or less
     * @return the entry's label padded or truncated to {@code length - 1} characters, the empty
     * string when {@code length} is one, or {@code label} unchanged when {@code length} is zero
     * or less
     */
    private String getUIEntryLabel(UIEntry entry, int length, boolean padLeft, String label) {
        String src;
        int numChars;

        if (length <= 0) return label;

        if (length == 1) {
            return "";
        }

        if (length <= UIRegistry.MAX_SHORTENED + 1) {
            src = entry.getShortenedLabel(length - 2);
        } else {
            src = entry.getLabel();
        }
        numChars = src.length();
        if (numChars < length - 1) {
            if (padLeft) {
                String left = " ".repeat(length - numChars - 1);
                label = left + src;
            } else {
                label = src + " ".repeat(length - numChars - 1);
            }
        } else {
            label = src.substring(0, length - 1);
        }
        return label;
    }

    /**
     * Reports whether the cached character-sheet layout is still usable for the current
     * player — the port of C's {@code have_valid_char_sheet_config} ({@code [C] ui-player.c}).
     *
     * <p>There is nothing to reuse until a layout has been built at least once, so a
     * {@code null} {@link #cachedConfig} fails outright. Once one exists, the check is
     * narrower: it only re-derives {@code resCols} from {@code resNLabel} and the player's
     * current body part count and compares that against the cached value. C computes
     * {@code res_cols} the same way in {@code configure_char_sheet} ({@code [C] ui-player.c}),
     * so the two can only disagree when the player's body shape has changed since the
     * layout was cached — a race switch mid-game being the case that matters, since a
     * different race can bring a different equipment slot count.
     *
     * <p>{@link #displayPlayer(PlayerDisplayMode)} calls this as a boundary guard before
     * drawing; a stale cache should trigger a rebuild before rendering continues.
     *
     * <p>Method haveValidCharSheetConfig coded on 260911, commented in full on 260911, comment updated
     * on 270101.
     *
     * @return {@code true} if the cached layout's resistance-panel column count still
     * matches the current player's body, {@code false} if there is no cached layout
     * or it is stale
     */
    private boolean haveValidCharSheetConfig() {
        if (cachedConfig == null) {
            return false;
        }
        return cachedConfig.getResCols() == cachedConfig.getResNLabel() + 1
                + PlayerEventStatusUpdate.getPlayerCharSheetView().bodyCount();
    }

    /**
     * The two display modes {@link #displayPlayer(PlayerDisplayMode)} accepts — the Java form of
     * the raw {@code int mode} parameter C's {@code display_player} switches on
     * ({@code [C] ui-player.c}), where C tests {@code mode} for truthiness rather than naming the two
     * states.
     *
     * <p>{@link #displayPlayer(PlayerDisplayMode)} chooses between its two arms on this type, but
     * neither arm is finished: {@link #DISPLAY_FULL} builds the top-left panel without drawing it, and
     * {@link #DISPLAY_EXTRA} adds nothing to the stat block.
     *
     * <p>Enum PlayerDisplayMode coded before 260925, commented in full on 260925, comment updated on
     * 270101.
     */
    public enum PlayerDisplayMode {
        /**
         * C's truthy {@code mode} (called as {@code display_player(1)}), which draws the top-left
         * name/class/HP/SP panel followed by the stat-sustain and other-flag panels
         * ({@code [C] ui-player.c}) — described in C's own comment as the "special display with
         * equipment flags".
         *
         * <p>Enum constant DISPLAY_FULL coded before 260925, commented in full on 260925, comment
         * updated on 270101.
         */
        DISPLAY_FULL,
        /**
         * C's falsy {@code mode} (called as {@code display_player(0)}), which calls
         * {@code display_player_xtra_info} to draw the five summary panels plus the player's
         * history text ({@code [C] ui-player.c}) — C's own comment calls this the
         * "standard display with skills/history".
         *
         * <p>Enum constant DISPLAY_EXTRA coded before 260925, commented in full on 260925, comment
         * updated on 270101.
         */
        DISPLAY_EXTRA
    }

    /**
     * A rating string paired with the colour it should be drawn in — the Java form of the
     * two-part result C's {@code likert()} returns via its {@code const char *} return value
     * and its {@code uint8_t *attr} out-parameter, folded here into a single record so
     * {@link #likert(int, int)} can return both at once instead of writing through a pointer.
     *
     * <p>Record StringAndColour coded on 260926, commented in full on 260926, comment updated on 270101.
     *
     * @param string the rating text, from "Very Bad" to "Legendary"
     * @param attr   the colour to draw the rating in
     */
    private record StringAndColour(String string,
                                   ColourEnum attr) {
    }

    /**
     * A titled group of {@link PanelLine} rows awaiting layout on the character screen — the port
     * of C's {@code struct panel} ({@code [C] ui-player.c}, struct {@code panel}).
     *
     * <p>{@link #lines} takes the place of C's separately-tracked {@code struct panel_line *lines}
     * pointer plus {@link #len}/{@link #max} counters: C pre-allocates {@code max} slots via
     * {@code panel_allocate} and fills them one at a time via {@code panel_line}/{@code panel_space},
     * tracking how many of the {@code max} slots are filled in {@link #len}; a {@link List} could
     * grow on demand instead, but this class keeps both counters so the ports of
     * {@code panel_allocate}/{@code panel_line}/{@code panel_space} —
     * {@link UIPlayer#panelAllocate(int)}, {@link Panel#panelLine(ColourEnum, String, String,
     * Object...)} and {@link Panel#space()} — can mirror C's fixed-capacity assertions rather than
     * silently dropping them. {@link Panel#space()} also appends its own blank {@link PanelLine} to
     * {@link #lines}, standing in for the already-allocated zeroed slot that C's
     * {@code panel_space} merely walks past, so that {@link #lines}{@code .size()} keeps equalling
     * {@link #len} even after a spacer row.
     *
     * <p>Built by {@link UIPlayer#panelAllocate(int)}. All five {@code getPanelX} builders now fill
     * one completely before returning it — {@link UIPlayer#getPanelMidLeft()}'s fill includes one
     * {@link Panel#space()} spacer row, and {@link UIPlayer#getPanelCombat()}'s includes two.
     * Whatever {@link Panel} does get built, nothing reads it back yet — the {@code display_panel}
     * renderer ({@code [C] ui-player.c}, function {@code display_panel}) that would fill the screen
     * from one is not ported yet.
     *
     * <p>Class Panel coded before 260925, commented in full on 260926.
     */
    private class Panel {
        /**
         * Log4j logger for {@link Panel}, used by {@link #panelLine} and {@link #space()} to record
         * an over-capacity request just before they throw. C has no equivalent: its
         * {@code assert(p->len != p->max)} simply aborts a debug build.
         *
         * <p>Field logger coded before 260925, commented in full on 260929.
         */
        private static final Logger logger = LogManager.getLogger();

        /**
         * The number of {@link #lines} entries filled so far — the Java form of C's {@code size_t len}
         * ({@code [C] ui-player.c}, struct {@code panel}), which both {@code panel_line} and
         * {@code panel_space} ({@code [C] ui-player.c}, functions {@code panel_line} and
         * {@code panel_space}) increment on every call. {@link Panel#panelLine} and
         * {@link Panel#space()} both reproduce that increment, and both keep {@link #lines} growing
         * in step so this field always equals {@link #lines}{@code .size()}.
         *
         * <p>Field len coded before 260925, commented in full on 260926.
         */
        private int len;
        /**
         * The panel's fixed capacity, set once at construction — the Java form of C's
         * {@code size_t max} ({@code [C] ui-player.c}, struct {@code panel}), which
         * {@code panel_allocate} sets from its {@code n} argument and which both {@code panel_line}
         * and {@code panel_space} ({@code [C] ui-player.c}, functions {@code panel_line} and
         * {@code panel_space}) assert {@link #len} never reaches. {@link Panel#panelLine} and
         * {@link Panel#space()} both reproduce that same bound check.
         *
         * <p>Field max coded before 260925, commented in full on 260926.
         */
        private int max;
        /**
         * The panel's rows in display order — the Java form of C's {@code struct panel_line *lines}
         * array pointer ({@code [C] ui-player.c}, struct {@code panel}), sized by
         * {@code panel_allocate} to {@link #max} zeroed entries and filled one at a time by
         * {@code panel_line}/{@code panel_space} ({@code [C] ui-player.c}, functions
         * {@code panel_line} and {@code panel_space}). C's array is pre-allocated, so
         * {@code panel_space} only has to walk past a slot that already exists, already zeroed to a
         * blank row; this growable {@link List} instead starts empty, so {@link Panel#space()} has
         * to append an explicit blank {@link PanelLine} of its own to keep this field's size equal
         * to {@link #len}.
         *
         * <p>Field lines coded before 260925, commented in full on 260926.
         */
        private List<PanelLine> lines = new ArrayList<>();

        /**
         * Sets {@link #len} — the Java form of C's direct {@code p->len = 0} assignment inside
         * {@code panel_allocate} ({@code ui-player.c}, function {@code panel_allocate}). C also
         * writes this slot from {@code panel_line} on every call it makes, incrementing it as rows
         * are filled ({@code ui-player.c}, function {@code panel_line}); {@link Panel#panelLine}
         * reproduces that increment too, but by writing {@link #len} directly ({@code len++})
         * rather than by calling this setter.
         *
         * <p>Method setLen coded before 260925, commented in full on 260925.
         *
         * @param i the new {@link #len} value
         */
        public void setLen(int i) {
            this.len = i;
        }

        /**
         * Sets {@link #max} — the Java form of C's direct {@code p->max = n} assignment inside
         * {@code panel_allocate} ({@code ui-player.c}, function {@code panel_allocate}).
         *
         * <p>Method setMax coded before 260925, commented in full on 260925.
         *
         * @param i the new {@link #max} value
         */
        public void setMax(int i) {
            this.max = i;
        }

        /**
         * Formats and appends one row to this panel — the port of C's {@code panel_line}
         * ({@code [C] ui-player.c}, function {@code panel_line}).
         *
         * <p>Refuses to write past capacity: when {@link #len} has already reached {@link #max}
         * this logs an error and throws a {@link RuntimeException}, standing in for C's
         * {@code assert(p->len != p->max)}, which only aborts in a debug build; this Java port
         * enforces the bound unconditionally.
         *
         * <p>{@code format} and {@code formatArgs} are combined via
         * {@link StringUtils#strnfmt(String, int, Object...)}, the Java form of C's
         * {@code vstrnfmt(pl->value, sizeof pl->value, fmt, vp)}. The size passed is 20, the size of
         * C's {@code char value[20]} buffer, whose last byte holds the terminator, so both keep at
         * most 19 bytes of UTF-8. An accented letter takes two bytes, so a value that holds one is cut
         * a letter sooner. Where the cut falls inside a letter C keeps half of it and Java drops it;
         * see {@code docs/Accepted_Deviations.md}. A {@code null} argument prints as nothing.
         *
         * <p>The cut value, together with {@code attribute} and {@code label}, is wrapped in
         * a new {@link PanelLine}, appended to {@link #lines}, and {@link #len} is incremented —
         * the Java form of C's {@code pl = &p->lines[p->len++]; pl->attr = attr; pl->label =
         * label;}. C takes the slot (and so increments {@code p->len}) before filling it; this
         * port builds the complete {@link PanelLine} first and appends it afterwards, incrementing
         * {@link #len} last — a difference in ordering only, since both happen sequentially
         * within one call with no observer in between.
         *
         * <p>Called with real player data by all five {@code getPanelX} builders:
         * {@link UIPlayer#getPanelTopLeft()} fills all six of its rows this way;
         * {@link UIPlayer#getPanelMidLeft()} fills eight of its nine rows this way (the ninth is a
         * blank spacer via {@link Panel#space()}); {@link UIPlayer#getPanelMisc()} fills all seven
         * of its rows this way; {@link UIPlayer#getPanelCombat()} fills seven of its nine rows this
         * way (the other two are blank spacers via {@link Panel#space()}); and
         * {@link UIPlayer#getPanelSkills()} fills all eight of its rows this way.
         *
         * <p>Method panelLine coded on 260925, commented in full on 260925, updated on 270101 to cut by
         * bytes as C does.
         *
         * @param attribute  this row's display colour
         * @param label      this row's fixed label text
         * @param format     the {@link String#format} pattern used to build this row's value text
         * @param formatArgs the arguments {@code format} is applied to
         * @throws RuntimeException if the panel already holds {@link #max} rows
         */
        public void panelLine(ColourEnum attribute, String label, String format, Object... formatArgs) {
            if (len == max) {
                logger.error("Too many lines requested for a panel.");
                throw new RuntimeException("Too many lines requested for a panel.");
            }

            String lineString = StringUtils.strnfmt(format, 20, formatArgs);
            PanelLine line = new PanelLine(attribute, label, lineString);
            lines.add(line);
            len++;
        }

        /**
         * Appends a blank spacer row to this panel and reserves its slot — the port of C's
         * {@code panel_space} ({@code [C] ui-player.c}, function {@code panel_space}).
         *
         * <p>Refuses to write past capacity: when {@link #len} has already reached {@link #max}
         * this logs a fatal message and throws a {@link RuntimeException}, standing in for C's
         * {@code assert(p->len != p->max)}, which only aborts in a debug build; this Java port
         * enforces the bound unconditionally, the same way {@link Panel#panelLine} does.
         *
         * <p>C's {@code panel_space} only increments {@code p->len}, because {@code p->lines} is a
         * fixed array {@code panel_allocate} pre-sizes to {@link #max} zeroed
         * {@code struct panel_line}s: walking past one leaves an already-existing blank slot behind
         * it, which the (not yet ported) {@code display_panel} renderer ({@code [C] ui-player.c},
         * function {@code display_panel}) skips printing but still counts as a row. Since
         * {@link #lines} is a growable {@link List} rather than a pre-sized array, this method
         * instead builds and appends that blank row itself — a {@link PanelLine} with an empty
         * {@code label} and {@code value} and an arbitrary {@link ColourEnum#COLOUR_WHITE} colour,
         * none of which C ever reads for a row {@code display_panel} skips — so that
         * {@link #lines}{@code .size()} keeps equalling {@link #len} and every row appended after a
         * spacer keeps its correct position.
         *
         * <p>Called three times: once by {@link UIPlayer#getPanelMidLeft()}, between its "Adv Exp"
         * row and its "Gold" row, and twice by {@link UIPlayer#getPanelCombat()}, before its Melee
         * block and before its Shoot block. It logs at fatal level where {@link #panelLine} logs at
         * error level; both then throw the same {@link RuntimeException} type.
         *
         * <p>Method space coded on 260926, commented in full on 260929, comment updated on 270101.
         *
         * @throws RuntimeException if the panel already holds {@link #max} rows
         */
        public void space() {
            if (len == max) {
                String message = "Trying to add a blank line after the end of the panel.";
                logger.fatal(message);
                throw new RuntimeException(message);
            }
            PanelLine line = new PanelLine(ColourEnum.COLOUR_WHITE, "", "");
            lines.add(line);
            len++;
        }
    }

    /**
     * One labelled row of a {@link Panel} — the port of C's {@code struct panel_line}
     * ({@code [C] ui-player.c}, struct {@code panel_line}).
     *
     * <p>Built by {@link Panel#panelLine(ColourEnum, String, String, Object...)} on every call,
     * and by {@link Panel#space()} for a blank row (empty label and value). Across the five
     * {@code getPanelX} builders that is 39 rows per full draw: six from
     * {@link UIPlayer#getPanelTopLeft()}, seven from {@link UIPlayer#getPanelMisc()}, nine each
     * from {@link UIPlayer#getPanelMidLeft()} and {@link UIPlayer#getPanelCombat()} (each including
     * its spacer rows), and eight from {@link UIPlayer#getPanelSkills()}. The {@code display_panel}
     * renderer that would read a filled {@link Panel} back and draw its {@link PanelLine}s to
     * screen is not ported yet, so none built so far reach the screen.
     *
     * <p>C's {@code display_panel} skips a row whose {@code label} is {@code NULL}. This class
     * holds an empty string for a spacer row's label instead, so the eventual port will need to
     * test for that rather than for {@code null}.
     *
     * <p>Class PanelLine coded before 260925, commented in full on 260929.
     */
    private class PanelLine {
        /**
         * The row's display colour — the Java form of C's {@code uint8_t attr}
         * ({@code [C] ui-player.c}, struct {@code panel_line}), set from a {@code COLOUR_*} constant
         * by every {@code panel_line} call.
         *
         * <p>Field attribute coded before 260925, commented in full on 260925, comment updated on
         * 270101.
         */
        ColourEnum attribute;
        /**
         * The row's fixed label text — the Java form of C's {@code const char *label}
         * ({@code [C] ui-player.c}, struct {@code panel_line}), a caller-owned string literal
         * {@code panel_line} stores by reference rather than copying.
         *
         * <p>Field label coded before 260925, commented in full on 260925, comment updated on 270101.
         */
        String label;
        /**
         * The row's formatted value text — the Java form of C's {@code char value[20]} field
         * ({@code [C] ui-player.c}, struct {@code panel_line}), a fixed 20-byte buffer
         * {@code panel_line} fills via {@code vstrnfmt} from its {@code fmt}/varargs. {@code vstrnfmt}
         * ({@code z-form.c}, function {@code vstrnfmt}) stops appending content once it has written
         * 19 of that buffer's 20 bytes, reserving the last for the null terminator.
         * {@link Panel#panelLine(ColourEnum, String, String, Object...)} has already cut the value to
         * the same 19 bytes of UTF-8 before it is stored here.
         *
         * <p>Field value coded before 260925, commented in full on 260925, comment updated on 270101.
         */
        String value;

        /**
         * Pairs a colour, label and already-formatted value into one row, storing all three as
         * given — the Java form of C's {@code panel_line} filling a freshly claimed
         * {@code struct panel_line} slot: {@code pl->attr = attr; pl->label = label;} plus the
         * {@code vstrnfmt} call that fills {@code pl->value}. Unlike C, this constructor does not
         * do the formatting or truncation itself — {@link Panel#panelLine(ColourEnum, String,
         * String, Object...)} has already built and cut {@code value} before calling this. The other
         * caller, {@link Panel#space()}, passes an empty label and an empty value.
         *
         * <p>Constructor PanelLine coded on 260925, commented in full on 260925, comment updated on
         * 270101.
         *
         * @param attribute this row's display colour
         * @param label     this row's fixed label text
         * @param value     this row's already-formatted, already-truncated value text
         */
        public PanelLine(ColourEnum attribute, String label, String value) {
            this.attribute = attribute;
            this.label = label;
            this.value = value;
        }

        /**
         * Returns this row's display colour, the Java form of reading C's {@code uint8_t attr}
         * field directly off a {@code struct panel_line} ({@code [C] ui-player.c}).
         *
         * <p>Method getAttribute coded before 260925, commented in full on 260928, comment updated on
         * 270101.
         *
         * @return this row's display colour
         */
        public ColourEnum getAttribute() {
            return attribute;
        }

        /**
         * Returns this row's fixed label text, the Java form of reading C's
         * {@code const char *label} field directly off a {@code struct panel_line}
         * ({@code [C] ui-player.c}).
         *
         * <p>Method getLabel coded before 260925, commented in full on 260928, comment updated on
         * 270101.
         *
         * @return this row's fixed label text
         */
        public String getLabel() {
            return label;
        }

        /**
         * Returns this row's formatted value text, the Java form of reading C's
         * {@code char value[20]} field directly off a {@code struct panel_line}
         * ({@code [C] ui-player.c}).
         *
         * <p>Method getValue coded before 260925, commented in full on 260928.
         *
         * @return this row's already-formatted, already-truncated value text
         */
        public String getValue() {
            return value;
        }
    }

    /**
     * One entry of the character-sheet panel layout table — the port of the anonymous
     * per-element struct type C declares inline for its file-scope {@code panels[]} array in
     * {@code ui-player.c}. Each instance pairs a screen region with the flag/builder needed to
     * fill it: {@link #bounds} and {@link #alignLeft} are read directly by the eventual port of
     * {@code display_panel}, while {@link #panelFunc} takes the place of C's function pointer,
     * called once per draw to obtain the single {@link Panel} that belongs in {@link #bounds}.
     *
     * <p>The {@link UIPlayer} constructor builds five of these into {@link UIPlayer#panels},
     * wiring the five {@code getPanelX} builders in as {@link #panelFunc} through method
     * references, in C's table order. So far only {@link UIPlayer#displayPlayer(PlayerDisplayMode)}
     * reads the table, taking the first entry's {@link #getPanel()} for
     * {@link PlayerDisplayMode#DISPLAY_FULL}; nothing yet reads {@link #bounds} or
     * {@link #alignLeft}, which wait on the {@code display_panel} port.
     *
     * <p>Class PanelRegions coded before 260925, commented in full on 260929.
     */
    private class PanelRegions {
        /**
         * The screen area this entry draws into — the Java form of C's {@code region bounds}
         * field inside {@code ui-player.c}'s {@code panels[]} element struct.
         *
         * <p>Field bounds coded before 260925, commented in full on 260925.
         */
        OutputRegion bounds;
        /**
         * How the values of this panel line up — the Java form of C's {@code bool align_left}
         * field, read by {@code display_panel} ({@code [C] ui-player.c}, function
         * {@code display_panel}). The labels always start at the left edge of {@link #bounds},
         * whatever this holds. When it is {@code true}, every value starts in one column, two past
         * the end of the longest label. When it is {@code false}, every value ends at the right edge
         * of {@link #bounds}. Nothing reads it in Java until {@code display_panel} is ported.
         *
         * <p>Field alignLeft coded before 260925, commented in full on 260925, comment updated on
         * 270101.
         */
        boolean alignLeft;
        /**
         * Builds the single {@link Panel} that belongs in {@link #bounds} — the Java form of
         * C's function-pointer field {@code struct panel *(*panel)(void);}. C calls the pointer
         * directly at each draw ({@code panels[i].panel()}); {@link #getPanel()} calls
         * {@link Supplier#get()} in its place.
         *
         * <p>Field panelFunc coded before 260925, commented in full on 260925.
         */
        Supplier<Panel> panelFunc;

        /**
         * Pairs a region, its alignment, and its panel builder into one table entry, storing all
         * three by reference exactly as assigned — the Java form of C's brace-initialized
         * {@code panels[]} element ({@code ui-player.c}).
         *
         * <p>Constructor PanelRegions coded before 260925, commented in full on 260929, comment
         * updated on 270101.
         *
         * @param bounds    the screen area this entry draws into
         * @param alignLeft {@code true} to start the values in one column after the longest label,
         *                  {@code false} to end them at the right edge of {@code bounds}
         * @param panelFunc the builder invoked to obtain this entry's {@link Panel}
         */
        public PanelRegions(OutputRegion bounds, boolean alignLeft, Supplier<Panel> panelFunc) {
            this.bounds = bounds;
            this.alignLeft = alignLeft;
            this.panelFunc = panelFunc;
        }

        /**
         * Returns this entry's screen area, the Java form of reading C's {@code region bounds}
         * field directly off a {@code panels[]} element.
         *
         * <p>Method getBounds coded before 260925, commented in full on 260925.
         *
         * @return the region this entry draws into
         */
        public OutputRegion getBounds() {
            return bounds;
        }

        /**
         * Returns how this entry's values line up, the Java form of reading C's
         * {@code bool align_left} field directly off a {@code panels[]} element. See
         * {@link #alignLeft}.
         *
         * <p>Method isAlignLeft coded before 260925, commented in full on 260925, comment updated
         * on 270101.
         *
         * @return {@code true} if the values start in one column after the longest label,
         * {@code false} if they end at the right edge of the region
         */
        public boolean isAlignLeft() {
            return alignLeft;
        }

        /**
         * Invokes {@link #panelFunc} to build this entry's {@link Panel} — the Java form of C
         * calling its {@code panel} function pointer, e.g. {@code panels[i].panel()} in
         * {@code display_player_xtra_info} ({@code ui-player.c}).
         *
         * <p>Method getPanel coded before 260925, commented in full on 260925.
         *
         * @return a freshly built {@link Panel} for this entry's {@link #bounds}
         */
        public Panel getPanel() {
            return panelFunc.get();
        }
    }
}
