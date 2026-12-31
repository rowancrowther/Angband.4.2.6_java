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

package uk.co.jackoftradesltd.frontend.screen.handlers;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.globals.ChannelRegistry;
import uk.co.jackoftradesltd.channel.messages.data.*;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.frontend.screen.Term;
import uk.co.jackoftradesltd.frontend.screen.TermData;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.ui.RedrawRouter;
import uk.co.jackoftradesltd.frontend.ui.SidebarModel;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link HandlersHolder}'s {@code prt_field}/{@code prt_race}/{@code prt_class}/{@code prt_level}/
 * {@code prt_title}/{@code fmt_title}/{@code prt_exp}/{@code prt_gold}/{@code prt_stat}/
 * {@code prt_ac} port and its
 * {@code side_handlers[]} table, checked against C's originals ({@code [C] ui-display.c},
 * functions {@code prt_field}, {@code prt_race}, {@code prt_class}, {@code prt_level},
 * {@code prt_title}, {@code fmt_title}, {@code prt_exp}, {@code prt_gold}, {@code prt_stat}, {@code prt_ac} and its
 * {@code prt_str}/{@code prt_int}/{@code prt_wis}/{@code prt_dex}/{@code prt_con} wrappers, and the
 * {@code side_handlers[]} initializer). All of these are private static
 * methods with no public
 * entry point yet - {@link SideHandler#getResult} is never invoked from anywhere in the port today
 * - so this test reaches them the same way {@code PlayerIsImmuneTest} reaches
 * {@link uk.co.jackoftradesltd.middle.player.Player}'s private fields: reflectively, with
 * {@code setAccessible(true)}.
 *
 * <p>Not in the same package as {@link SidebarModel} - its writers are exercised reflectively too,
 * rather than moving this test into {@code frontend.ui} - since the class under test here is
 * {@link HandlersHolder}, not {@link SidebarModel} (which has its own test).
 *
 * <p>Class HandlersHolderTest coded on 260927, commented in full on 260928, updated on 261227 for the
 * armour class held as two figures, and on 261231 to cover {@code prt_exp}, the hook on every row of
 * the table, the title's length and {@link HandlersHolder#setTermData}.
 *
 * @author Rowan Crowther
 */
class HandlersHolderTest {

    private static final int WIDTH = 80;
    private static final int HEIGHT = 24;

    private CellGrid grid;
    private Term savedTerm;
    private String savedRaceName;
    private String savedClassName;
    private String savedTitle;
    private String savedShapeName;
    private boolean savedShapechanged;
    private boolean savedWizard;
    private boolean savedTotalWinner;
    private int savedLevel;
    private int savedMaxLevel;
    private long savedGold;
    private int savedBaseAc;
    private int savedToAc;
    private int savedPyMaxLevel;
    private AngbandDisplayCharacter[] savedEquipString;
    private int[] savedCurrentStats;
    private int[] savedMaxStats;
    private int[] savedUseStats;

    private static Field termField() throws Exception {
        Field field = HandlersHolder.class.getDeclaredField("term");
        field.setAccessible(true);
        return field;
    }

    private static Method prtFieldMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtField", String.class, int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtRaceMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtRace", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtClassMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtClass", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtLevelMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtLevel", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtTitleMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtTitle", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method fmtTitleMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("fmtTitle", int.class, boolean.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtGoldMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtGold", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtEquippyMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtEquippy", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtStrMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtStr", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtIntMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtInt", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtWisMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtWis", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtDexMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtDex", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtConMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtCon", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtStatMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtStat", int.class, int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method prtAcMethod() throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtAc", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setCurrentStatMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setCurrentStat", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setMaxStatMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setMaxStat", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setUseStatMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setUseStat", int.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setRaceNameMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setRaceName", String.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setClassNameMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setClassName", String.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setTitleMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setTitle", String.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setShapeNameMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setShapeName", String.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setWizardMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setWizard", boolean.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setTotalWinnerMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setTotalWinner", boolean.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setLevelMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setLevel", int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setMaxLevelMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setMaxLevel", int.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setShapechangedMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setPlayerIsShapechanged", boolean.class);
        method.setAccessible(true);
        return method;
    }

    private static Method setGoldMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setGold", long.class);
        method.setAccessible(true);
        return method;
    }

    /**
     * Writes the two armour figures into {@link SidebarModel}, whose setters are package-private.
     *
     * @param base  C's {@code known_state.ac}
     * @param bonus C's {@code known_state.to_a}
     * @throws Exception if a setter cannot be reached
     */
    private static void setArmour(int base, int bonus) throws Exception {
        Method setBase = SidebarModel.class.getDeclaredMethod("setBaseAc", int.class);
        setBase.setAccessible(true);
        setBase.invoke(null, base);

        Method setBonus = SidebarModel.class.getDeclaredMethod("setToAc", int.class);
        setBonus.setAccessible(true);
        setBonus.invoke(null, bonus);
    }

    private static Method setEquippyStringMethod() throws Exception {
        Method method = SidebarModel.class.getDeclaredMethod("setEquippyString", AngbandDisplayCharacter[].class);
        method.setAccessible(true);
        return method;
    }

    private AngbandDisplayCharacter cell(int row, int col) {
        return grid.get(row, col);
    }

    @BeforeEach
    void buildTermAndSaveState() throws Exception {
        grid = new CellGrid(HEIGHT, WIDTH);
        Term term = new Term();
        term.termInit(WIDTH, HEIGHT, 1024, new Screen(grid, new ArrayList<>()));

        Field field = termField();
        savedTerm = (Term) field.get(null);
        field.set(null, term);

        savedRaceName = SidebarModel.getRaceName();
        savedClassName = SidebarModel.getClassName();
        savedTitle = SidebarModel.getTitle();
        savedShapeName = SidebarModel.getShapeName();
        savedShapechanged = SidebarModel.isPlayerIsShapechanged();
        savedWizard = SidebarModel.isWizard();
        savedTotalWinner = SidebarModel.isTotalWinner();
        savedLevel = SidebarModel.getLevel();
        savedMaxLevel = SidebarModel.getMaxLevel();
        savedGold = SidebarModel.getGold();
        savedBaseAc = SidebarModel.getBaseAc();
        savedToAc = SidebarModel.getToAc();
        savedPyMaxLevel = ChannelRegistry.getPYMaxLevel();
        savedEquipString = SidebarModel.getEquippyString();
        savedCurrentStats = new int[5];
        savedMaxStats = new int[5];
        savedUseStats = new int[5];
        for (int index = 0; index < 5; index++) {
            savedCurrentStats[index] = SidebarModel.getCurrentStat(index);
            savedMaxStats[index] = SidebarModel.getMaxStat(index);
            savedUseStats[index] = SidebarModel.getUseStat(index);
        }
    }

    @AfterEach
    void restoreState() throws Exception {
        termField().set(null, savedTerm);
        setRaceNameMethod().invoke(null, savedRaceName);
        setClassNameMethod().invoke(null, savedClassName);
        setTitleMethod().invoke(null, savedTitle);
        setShapeNameMethod().invoke(null, savedShapeName);
        setShapechangedMethod().invoke(null, savedShapechanged);
        setWizardMethod().invoke(null, savedWizard);
        setTotalWinnerMethod().invoke(null, savedTotalWinner);
        setLevelMethod().invoke(null, savedLevel);
        setMaxLevelMethod().invoke(null, savedMaxLevel);
        setGoldMethod().invoke(null, savedGold);
        setArmour(savedBaseAc, savedToAc);
        ChannelRegistry.setPYMaxLevel(savedPyMaxLevel);
        setEquippyStringMethod().invoke(null, (Object) savedEquipString);
        for (int index = 0; index < 5; index++) {
            setCurrentStatMethod().invoke(null, index, savedCurrentStats[index]);
            setMaxStatMethod().invoke(null, index, savedMaxStats[index]);
            setUseStatMethod().invoke(null, index, savedUseStats[index]);
        }

        // The rest of the model, back to the values it starts with
        RedrawRouter.setExperience(new EventDataLongStat(0, 0));
        RedrawRouter.setExperience(new EventDataLong(0));
        RedrawRouter.setHP(new EventDataStat(0, 0));
        RedrawRouter.setHP(new EventDataInt(0));
        RedrawRouter.setSP(new EventDataStat(0, 0));
        RedrawRouter.setSP(new EventDataInt(0));
        RedrawRouter.setSP(new EventDataBoolean(false));
        RedrawRouter.setMonsterHealth(new EventDataMonsterInfo(0, 0, false, false,
                false, false, false, false, false, false, false, false));
        RedrawRouter.setPlayerSpeed(new EventDataPlayerSpeed(0, false));
        RedrawRouter.setPlayerDepth(new EventDataInt(0));
    }

    /**
     * Reads a run of cells back as text.
     */
    private String text(int row, int col, int length) {
        StringBuilder sb = new StringBuilder();
        for (int index = 0; index < length; index++) {
            sb.appendCodePoint(cell(row, col + index).getCharacter());
        }
        return sb.toString();
    }

    /**
     * {@code prt_field} dumps 13 spaces in white before writing the text, so a shorter
     * replacement value leaves the tail of the field blank in white rather than showing
     * whatever the previous, longer value left there.
     */
    @Test
    void prtFieldClearsThirteenCellsThenWritesTheText() throws Exception {
        prtFieldMethod().invoke(null, "Elf", 3, 5);

        assertEquals('E', cell(3, 5).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, cell(3, 5).getAttributeColour());
        assertEquals('l', cell(3, 6).getCharacter());
        assertEquals('f', cell(3, 7).getCharacter());

        // The remaining ten cells of the thirteen-cell field are still the white-space clear.
        for (int col = 8; col < 5 + 13; col++) {
            assertEquals(' ', cell(3, col).getCharacter(), "cell at col " + col + " should be the clear");
            assertEquals(ColourEnum.COLOUR_WHITE, cell(3, col).getAttributeColour());
        }
    }

    /**
     * An empty field (C's {@code prt_field("", row, col)}) writes nothing over the clear, so
     * every one of the thirteen cells is left as the white-space blank.
     */
    @Test
    void prtFieldWithEmptyTextLeavesTheWholeFieldBlank() throws Exception {
        prtFieldMethod().invoke(null, "", 3, 5);

        for (int col = 5; col < 5 + 13; col++) {
            assertEquals(' ', cell(3, col).getCharacter());
            assertEquals(ColourEnum.COLOUR_WHITE, cell(3, col).getAttributeColour());
        }
    }

    /**
     * The ordinary path: not shapechanged, so {@code prt_race} ({@code [C] ui-display.c})
     * writes {@code player->race->name} - here, {@link SidebarModel#getRaceName()} - into the
     * field in light blue.
     */
    @Test
    void prtRaceWritesTheRaceNameWhenNotShapechanged() throws Exception {
        setShapechangedMethod().invoke(null, false);
        setRaceNameMethod().invoke(null, "Half-Troll");

        prtRaceMethod().invoke(null, 4, 0);

        assertEquals('H', cell(4, 0).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, cell(4, 0).getAttributeColour());
        assertEquals('a', cell(4, 1).getCharacter());
    }

    /**
     * The shapechanged branch: C's {@code prt_race} blanks the field with {@code prt_field("",
     * row, col)} rather than showing the race name, when {@code player_is_shapechanged(player)}
     * is true. In the running game {@code RedrawRouter.setRaceClass} writes the flag; here it is set
     * directly.
     */
    @Test
    void prtRaceBlanksTheFieldWhenShapechanged() throws Exception {
        setRaceNameMethod().invoke(null, "Half-Troll");
        setShapechangedMethod().invoke(null, true);

        prtRaceMethod().invoke(null, 4, 0);

        for (int col = 0; col < 13; col++) {
            assertEquals(' ', cell(4, col).getCharacter(), "race name must not appear when shapechanged");
            assertEquals(ColourEnum.COLOUR_WHITE, cell(4, col).getAttributeColour());
        }
    }

    /**
     * {@code HandlersHolder.initHandlers} registers all twenty-two rows of C's
     * {@code side_handlers[]} ({@code [C] ui-display.c}), each at the priority and against the event
     * C gives it, and in C's order. The four {@code NULL} rows carry no event; C writes theirs as
     * {@code 0}. Which hook each row holds is checked by
     * {@link #everyTableRowDrawsWithItsOwnHook()}.
     */
    @Test
    @SuppressWarnings("unchecked")
    void initHandlersRegistersAllTwentyTwoRowsInTableOrder() throws Exception {
        Field field = HandlersHolder.class.getDeclaredField("sideHandlers");
        field.setAccessible(true);
        List<SideHandler> handlers = (List<SideHandler>) field.get(null);

        assertEquals(22, handlers.size());

        assertEquals(19, handlers.get(0).getPriority());
        assertEquals(GameEventType.EVENT_RACE_CLASS, handlers.get(0).getType());

        assertEquals(18, handlers.get(1).getPriority());
        assertEquals(GameEventType.EVENT_PLAYERTITLE, handlers.get(1).getType());

        assertEquals(22, handlers.get(2).getPriority());
        assertEquals(GameEventType.EVENT_RACE_CLASS, handlers.get(2).getType());

        assertEquals(10, handlers.get(3).getPriority());
        assertEquals(GameEventType.EVENT_PLAYERLEVEL, handlers.get(3).getType());

        assertEquals(16, handlers.get(4).getPriority());
        assertEquals(GameEventType.EVENT_EXPERIENCE, handlers.get(4).getType());

        assertEquals(11, handlers.get(5).getPriority());
        assertEquals(GameEventType.EVENT_GOLD, handlers.get(5).getType());

        assertEquals(17, handlers.get(6).getPriority());
        assertEquals(GameEventType.EVENT_EQUIPMENT, handlers.get(6).getType());

        assertEquals(6, handlers.get(7).getPriority());
        assertEquals(GameEventType.EVENT_STATS, handlers.get(7).getType());

        assertEquals(5, handlers.get(8).getPriority());
        assertEquals(GameEventType.EVENT_STATS, handlers.get(8).getType());

        assertEquals(4, handlers.get(9).getPriority());
        assertEquals(GameEventType.EVENT_STATS, handlers.get(9).getType());

        assertEquals(3, handlers.get(10).getPriority());
        assertEquals(GameEventType.EVENT_STATS, handlers.get(10).getType());

        assertEquals(2, handlers.get(11).getPriority());
        assertEquals(GameEventType.EVENT_STATS, handlers.get(11).getType());

        assertEquals(15, handlers.get(12).getPriority());
        assertEquals(null, handlers.get(12).getType());

        assertEquals(7, handlers.get(13).getPriority());
        assertEquals(GameEventType.EVENT_AC, handlers.get(13).getType());

        // C: { prt_hp, 8, EVENT_HP }, { prt_sp, 9, EVENT_MANA }, { NULL, 21, 0 }
        assertEquals(8, handlers.get(14).getPriority());
        assertEquals(GameEventType.EVENT_HP, handlers.get(14).getType());

        assertEquals(9, handlers.get(15).getPriority());
        assertEquals(GameEventType.EVENT_MANA, handlers.get(15).getType());

        assertEquals(21, handlers.get(16).getPriority());
        assertEquals(null, handlers.get(16).getType());

        // C: { prt_health, 12, EVENT_MONSTERHEALTH }, { NULL, 20, 0 }, { NULL, 22, 0 }
        assertEquals(12, handlers.get(17).getPriority());
        assertEquals(GameEventType.EVENT_MONSTERHEALTH, handlers.get(17).getType());

        assertEquals(20, handlers.get(18).getPriority());
        assertEquals(null, handlers.get(18).getType());

        assertEquals(22, handlers.get(19).getPriority());
        assertEquals(null, handlers.get(19).getType());

        assertEquals(13, handlers.get(20).getPriority());
        assertEquals(GameEventType.EVENT_PLAYERSPEED, handlers.get(20).getType());

        // C: { prt_depth, 14, EVENT_DUNGEONLEVEL } closes the table
        assertEquals(14, handlers.get(21).getPriority());
        assertEquals(GameEventType.EVENT_DUNGEONLEVEL, handlers.get(21).getType());
    }

    /**
     * Every row of the table holds the hook C's {@code side_handlers[]} ({@code [C] ui-display.c})
     * names there. The model is filled so that no two hooks draw the same text, then each row is
     * drawn through the table and read back, so two hooks swapped in the table would show.
     *
     * <p>Function everyTableRowDrawsWithItsOwnHook coded on 261231, commented in full on 261231.
     */
    @Test
    @SuppressWarnings("unchecked")
    void everyTableRowDrawsWithItsOwnHook() throws Exception {
        ChannelRegistry.setPYMaxLevel(50);
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        setShapechangedMethod().invoke(null, false);
        setRaceNameMethod().invoke(null, "Dwarf");
        setTitleMethod().invoke(null, "Cutpurse");
        setClassNameMethod().invoke(null, "Mage");
        setLevelMethod().invoke(null, 10);
        setMaxLevelMethod().invoke(null, 10);
        setGoldMethod().invoke(null, 42L);
        setEquippyStringMethod().invoke(null, (Object) new AngbandDisplayCharacter[]{
                new AngbandDisplayCharacter('/', ColourEnum.COLOUR_WHITE)
        });
        for (int index = 0; index < 5; index++) {
            setCurrentStatMethod().invoke(null, index, 18);
            setMaxStatMethod().invoke(null, index, 18);
            setUseStatMethod().invoke(null, index, 18);
        }
        setArmour(12, 3);
        RedrawRouter.setExperience(new EventDataLongStat(90, 90));
        RedrawRouter.setExperience(new EventDataLong(25));
        RedrawRouter.setHP(new EventDataStat(20, 20));
        RedrawRouter.setSP(new EventDataStat(7, 7));
        RedrawRouter.setSP(new EventDataInt(1));
        RedrawRouter.setSP(new EventDataBoolean(true));
        RedrawRouter.setMonsterHealth(new EventDataMonsterInfo(100, 100, true, true,
                false, false, false, false, false, false, false, false));
        RedrawRouter.setPlayerSpeed(new EventDataPlayerSpeed(120, false));
        RedrawRouter.setPlayerDepth(new EventDataInt(1));

        // In C's table order; null is a row with no hook
        String[] expected = {
                "Dwarf", "Cutpurse", "Mage", "LEVEL ", "NXT", "AU ", "/",
                "STR: ", "INT: ", "WIS: ", "DEX: ", "CON: ", null,
                "Cur AC ", "HP ", "SP ", null, "[**********]", null, null,
                "Fast (+10)", "50' (L1)"
        };

        Field field = HandlersHolder.class.getDeclaredField("sideHandlers");
        field.setAccessible(true);
        List<SideHandler> handlers = (List<SideHandler>) field.get(null);
        assertEquals(expected.length, handlers.size());

        Field hook = SideHandler.class.getDeclaredField("hook");
        hook.setAccessible(true);
        for (int index = 0; index < expected.length; index++) {
            SideHandler handler = handlers.get(index);
            if (expected[index] == null) {
                assertNull(hook.get(handler), "row " + index + " has no hook in C");
            } else {
                handler.getResult(index, 0);
                assertEquals(expected[index], text(index, 0, expected[index].length()), "row " + index);
            }
        }
    }

    /**
     * {@code prt_equippy} ({@code [C] ui-display.c}): draws one glyph per equipment slot, in slot
     * order, straight from {@link SidebarModel#getEquippyString()} - there is no {@code player}
     * global on this side of the boundary for the method to read itself, unlike C's original,
     * which calls {@code object_attr}/{@code object_char} on each slot directly.
     */
    @Test
    void prtEquippyDrawsEachGlyphAtItsOwnColumn() throws Exception {
        setEquippyStringMethod().invoke(null, (Object) new AngbandDisplayCharacter[]{
                new AngbandDisplayCharacter('/', ColourEnum.COLOUR_WHITE),
                new AngbandDisplayCharacter(')', ColourEnum.COLOUR_UMBER),
                new AngbandDisplayCharacter(' ', ColourEnum.COLOUR_WHITE)
        });

        prtEquippyMethod().invoke(null, 11, 0);

        assertEquals('/', cell(11, 0).getCharacter());
        assertEquals(ColourEnum.COLOUR_WHITE, cell(11, 0).getAttributeColour());
        assertEquals(')', cell(11, 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_UMBER, cell(11, 1).getAttributeColour());
        assertEquals(' ', cell(11, 2).getCharacter());
    }

    /**
     * {@code prt_equippy} ({@code [C] ui-display.c}) hands each slot's whole {@code wchar_t} to
     * {@code Term_putch}, so any glyph fills exactly one cell. A Java string holds a glyph above
     * {@code 0xFFFF} as two {@code char}s, so this checks that the pair is not split: the slot's
     * cell holds the whole glyph, and the cell after the last slot is left alone.
     *
     * <p>Function prtEquippyDrawsAGlyphAboveFfffWholeInOneCell coded on 261225, commented in full
     * on 261225.
     */
    @Test
    void prtEquippyDrawsAGlyphAboveFfffWholeInOneCell() throws Exception {
        AngbandDisplayCharacter wide = new AngbandDisplayCharacter(0x1F5E1, ColourEnum.COLOUR_WHITE);
        AngbandDisplayCharacter narrow = new AngbandDisplayCharacter('/', ColourEnum.COLOUR_UMBER);
        AngbandDisplayCharacter afterTheRow = cell(11, 3);
        setEquippyStringMethod().invoke(null, (Object) new AngbandDisplayCharacter[]{wide, narrow, wide});

        prtEquippyMethod().invoke(null, 11, 0);

        assertEquals(wide, cell(11, 0), "a wide glyph with a slot after it");
        assertEquals(narrow, cell(11, 1), "the slot after a wide glyph");
        assertEquals(wide, cell(11, 2), "a wide glyph in the last slot");
        assertEquals(afterTheRow, cell(11, 3), "the cell after the row");
    }

    /**
     * {@code prt_class} ({@code [C] ui-display.c}): the ordinary path writes
     * {@code player->class->name} - here, {@link SidebarModel#getClassName()} - into the field.
     */
    @Test
    void prtClassWritesTheClassNameWhenNotShapechanged() throws Exception {
        setShapechangedMethod().invoke(null, false);
        setClassNameMethod().invoke(null, "Ranger");

        prtClassMethod().invoke(null, 5, 0);

        assertEquals('R', cell(5, 0).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, cell(5, 0).getAttributeColour());
        assertEquals('a', cell(5, 1).getCharacter());
    }

    /**
     * {@code prt_class} ({@code [C] ui-display.c}): the shapechanged branch blanks the field with
     * {@code prt_field("", row, col)} rather than showing the class name, the same guard
     * {@code prt_race} applies.
     */
    @Test
    void prtClassBlanksTheFieldWhenShapechanged() throws Exception {
        setClassNameMethod().invoke(null, "Ranger");
        setShapechangedMethod().invoke(null, true);

        prtClassMethod().invoke(null, 5, 0);

        for (int col = 0; col < 13; col++) {
            assertEquals(' ', cell(5, col).getCharacter(), "class name must not appear when shapechanged");
        }
    }

    /**
     * {@code prt_level} ({@code [C] ui-display.c}): the current level, level-at-maximum path writes
     * "LEVEL " in light green followed by the level right-justified in a six-wide field, matching
     * C's {@code "%6d"}.
     */
    @Test
    void prtLevelWritesLevelInLightGreenWhenAtMaximum() throws Exception {
        setLevelMethod().invoke(null, 12);
        setMaxLevelMethod().invoke(null, 12);

        prtLevelMethod().invoke(null, 7, 0);

        assertEquals('L', cell(7, 0).getCharacter());
        assertEquals('E', cell(7, 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, cell(7, 6).getAttributeColour());
        // "%6d" of 12 is four spaces then "12"
        assertEquals(' ', cell(7, 6).getCharacter());
        assertEquals('1', cell(7, 10).getCharacter());
        assertEquals('2', cell(7, 11).getCharacter());
    }

    /**
     * {@code prt_level} ({@code [C] ui-display.c}): below the recorded maximum, the row switches
     * to "Level " in yellow instead.
     */
    @Test
    void prtLevelWritesLevelInYellowWhenBelowMaximum() throws Exception {
        setLevelMethod().invoke(null, 9);
        setMaxLevelMethod().invoke(null, 12);

        prtLevelMethod().invoke(null, 7, 0);

        // "Level " and "LEVEL " both start with 'L'; the second character is what distinguishes them.
        assertEquals('e', cell(7, 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_YELLOW, cell(7, 6).getAttributeColour());
        assertEquals('9', cell(7, 11).getCharacter());
    }

    /**
     * {@code prt_title} ({@code [C] ui-display.c}): draws whatever {@code fmt_title} builds through
     * the same 13-character field {@code prt_race}/{@code prt_class} use - here, the wizard branch,
     * so the test does not depend on {@code fmt_title}'s own behaviour being separately correct.
     */
    @Test
    void prtTitleDrawsTheFormattedTitleText() throws Exception {
        setWizardMethod().invoke(null, true);

        prtTitleMethod().invoke(null, 8, 0);

        assertEquals('[', cell(8, 0).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, cell(8, 0).getAttributeColour());
    }

    /**
     * {@code fmt_title} ({@code [C] ui-display.c}): wizard mode wins over every other case,
     * matching C's {@code my_strcpy(buf, "[=-WIZARD-=]", max)} - including the dashes, not tildes.
     */
    @Test
    void fmtTitleReturnsWizardTextWhenWizard() throws Exception {
        setWizardMethod().invoke(null, true);
        setTotalWinnerMethod().invoke(null, true);

        String result = (String) fmtTitleMethod().invoke(null, 32, false);

        assertEquals("[=-WIZARD-=]", result);
    }

    /**
     * {@code fmt_title}: the total-winner flag alone produces "***WINNER***", matching C's
     * {@code player->total_winner} half of the {@code ||}.
     */
    @Test
    void fmtTitleReturnsWinnerTextWhenTotalWinner() throws Exception {
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, true);

        String result = (String) fmtTitleMethod().invoke(null, 32, false);

        assertEquals("***WINNER***", result);
    }

    /**
     * {@code fmt_title}: exceeding the level cap also produces "***WINNER***" even with the flag
     * unset, matching C's {@code (player->lev > PY_MAX_LEVEL)} half of the {@code ||} -
     * a case the flag alone would miss.
     */
    @Test
    void fmtTitleReturnsWinnerTextWhenLevelExceedsCap() throws Exception {
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        ChannelRegistry.setPYMaxLevel(50);
        setLevelMethod().invoke(null, 51);

        String result = (String) fmtTitleMethod().invoke(null, 32, false);

        assertEquals("***WINNER***", result);
    }

    /**
     * {@code fmt_title}: the shapechanged branch capitalizes the shape name's first letter, the
     * port of C's {@code my_strcap(buf)}, and leaves the rest of the name as given.
     */
    @Test
    void fmtTitleCapitalizesTheShapeNameWhenShapechanged() throws Exception {
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        ChannelRegistry.setPYMaxLevel(50);
        setLevelMethod().invoke(null, 10);
        setShapechangedMethod().invoke(null, true);
        setShapeNameMethod().invoke(null, "wolf");

        String result = (String) fmtTitleMethod().invoke(null, 32, false);

        assertEquals("Wolf", result);
    }

    /**
     * {@code fmt_title}: a shape name shorter than the buffer is copied whole, as C's
     * {@code my_strcpy} ({@code [C] z-util.c}) copies it.
     */
    @Test
    void fmtTitleDoesNotThrowWhenShapeNameIsShorterThanSize() throws Exception {
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        ChannelRegistry.setPYMaxLevel(50);
        setLevelMethod().invoke(null, 10);
        setShapechangedMethod().invoke(null, true);
        setShapeNameMethod().invoke(null, "bat");

        String result = (String) fmtTitleMethod().invoke(null, 32, false);

        assertEquals("Bat", result);
    }

    /**
     * {@code fmt_title}: with none of wizard, winner or shapechanged, and {@code short_mode}
     * false, the plain class title is returned. One shorter than the buffer is copied whole.
     */
    @Test
    void fmtTitleReturnsThePlainTitleWhenNoOtherCaseApplies() throws Exception {
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        ChannelRegistry.setPYMaxLevel(50);
        setLevelMethod().invoke(null, 10);
        setShapechangedMethod().invoke(null, false);
        setTitleMethod().invoke(null, "Rogue");

        String result = (String) fmtTitleMethod().invoke(null, 32, false);

        assertEquals("Rogue", result);
    }

    /**
     * {@code fmt_title}: with {@code short_mode} true and none of the first three cases applying,
     * C's {@code if}/{@code else if} chain never reaches its last clause, so {@code buf} stays the
     * empty string it was initialized to - this returns {@code ""} for the same case.
     */
    @Test
    void fmtTitleReturnsEmptyStringInShortModeWhenNoOtherCaseApplies() throws Exception {
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        ChannelRegistry.setPYMaxLevel(50);
        setLevelMethod().invoke(null, 10);
        setShapechangedMethod().invoke(null, false);
        setTitleMethod().invoke(null, "Rogue");

        String result = (String) fmtTitleMethod().invoke(null, 32, true);

        assertEquals("", result);
    }

    /**
     * {@code prt_gold} ({@code [C] ui-display.c}): writes the "AU " label followed by the gold
     * total right-justified in a nine-wide field, matching C's {@code "%9ld"} - here with
     * {@code "%9d"} of {@code 1234}, five leading spaces then the four digits.
     */
    @Test
    void prtGoldWritesLabelAndFormattedFigure() throws Exception {
        setGoldMethod().invoke(null, 1234L);

        prtGoldMethod().invoke(null, 9, 0);

        assertEquals('A', cell(9, 0).getCharacter());
        assertEquals('U', cell(9, 1).getCharacter());
        assertEquals(' ', cell(9, 2).getCharacter());

        // "%9d" of 1234 is five leading spaces then "1234".
        assertEquals(' ', cell(9, 3).getCharacter());
        assertEquals(' ', cell(9, 7).getCharacter());
        assertEquals('1', cell(9, 8).getCharacter());
        assertEquals('2', cell(9, 9).getCharacter());
        assertEquals('3', cell(9, 10).getCharacter());
        assertEquals('4', cell(9, 11).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, cell(9, 8).getAttributeColour());
    }

    /**
     * {@code prt_gold}: zero gold is a real total, not an "unset" sentinel, so it must format
     * through the same nine-wide field as any other value - eight leading spaces then "0".
     */
    @Test
    void prtGoldFormatsZeroAsNineWideField() throws Exception {
        setGoldMethod().invoke(null, 0L);

        prtGoldMethod().invoke(null, 9, 0);

        for (int col = 3; col < 11; col++) {
            assertEquals(' ', cell(9, col).getCharacter(), "cell at col " + col + " should be a leading space");
        }
        assertEquals('0', cell(9, 11).getCharacter());
    }

    /**
     * {@code prt_ac} ({@code [C] ui-display.c}): writes the "Cur AC " label followed by the armour
     * class right-justified in a five-wide field, matching C's {@code "%5d"}. C prints
     * {@code known_state.ac + known_state.to_a}, so a base of 12 and a bonus of 3 show as
     * {@code 15}: three leading spaces then the two digits.
     */
    @Test
    void prtAcWritesLabelAndFormattedFigure() throws Exception {
        setArmour(12, 3);

        prtAcMethod().invoke(null, 9, 0);

        assertEquals('C', cell(9, 0).getCharacter());
        assertEquals('u', cell(9, 1).getCharacter());
        assertEquals('r', cell(9, 2).getCharacter());
        assertEquals(' ', cell(9, 3).getCharacter());
        assertEquals('A', cell(9, 4).getCharacter());
        assertEquals('C', cell(9, 5).getCharacter());
        assertEquals(' ', cell(9, 6).getCharacter());

        // "%5d" of 15 is three leading spaces then "15", at col + 7.
        assertEquals(' ', cell(9, 7).getCharacter());
        assertEquals(' ', cell(9, 8).getCharacter());
        assertEquals(' ', cell(9, 9).getCharacter());
        assertEquals('1', cell(9, 10).getCharacter());
        assertEquals('5', cell(9, 11).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, cell(9, 10).getAttributeColour());
    }

    /**
     * {@code prt_ac}: zero AC is a real value, not an "unset" sentinel, so it must format through
     * the same five-wide field as any other value - four leading spaces then "0". Here a base of 5
     * is cancelled by a penalty of 5, so either figure printed alone would show.
     */
    @Test
    void prtAcFormatsZeroAsFiveWideField() throws Exception {
        setArmour(5, -5);

        prtAcMethod().invoke(null, 9, 0);

        for (int col = 7; col < 11; col++) {
            assertEquals(' ', cell(9, col).getCharacter(), "cell at col " + col + " should be a leading space");
        }
        assertEquals('0', cell(9, 11).getCharacter());
    }

    /**
     * {@code prt_stat} ({@code [C] ui-display.c}): the drained path (current below max)
     * writes the reduced/lowercase name in yellow and displays the stat's <em>use</em> value, not
     * its current value - matching C's {@code cnv_stat(player->state.stat_use[stat], ...)} call,
     * which reads {@code state.stat_use}, not {@code stat_cur}, in both branches.
     */
    @Test
    void prtStatWritesReducedNameAndUseValueWhenDrained() throws Exception {
        setCurrentStatMethod().invoke(null, 0, 10);
        setMaxStatMethod().invoke(null, 0, 18);
        setUseStatMethod().invoke(null, 0, 14);

        prtStatMethod().invoke(null, 0, 6, 0);

        assertEquals('S', cell(6, 0).getCharacter());
        assertEquals('t', cell(6, 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_YELLOW, cell(6, 6).getAttributeColour());
        // cnvStat(14, 32) is "    14" - four spaces then the two digits, at col + 6.
        assertEquals('1', cell(6, 10).getCharacter());
        assertEquals('4', cell(6, 11).getCharacter());
    }

    /**
     * {@code prt_stat}: the full path (current at or above max) writes the normal/uppercase name
     * in light green instead, still displaying the <em>use</em> value.
     */
    @Test
    void prtStatWritesNormalNameAndUseValueWhenFull() throws Exception {
        setCurrentStatMethod().invoke(null, 0, 18);
        setMaxStatMethod().invoke(null, 0, 18);
        setUseStatMethod().invoke(null, 0, 18);

        prtStatMethod().invoke(null, 0, 6, 0);

        assertEquals('S', cell(6, 0).getCharacter());
        assertEquals('T', cell(6, 1).getCharacter());
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, cell(6, 6).getAttributeColour());
    }

    /**
     * {@code prt_stat}: a recorded maximum of {@code 18 + 100} draws the natural-maximum "!"
     * marker at {@code col + 3}, over the label's colon, matching C's
     * {@code player->stat_max[stat] == 18+100} check.
     */
    @Test
    void prtStatDrawsNaturalMaximumMarker() throws Exception {
        setCurrentStatMethod().invoke(null, 4, 18 + 100);
        setMaxStatMethod().invoke(null, 4, 18 + 100);
        setUseStatMethod().invoke(null, 4, 18 + 100);

        prtStatMethod().invoke(null, 4, 6, 0);

        assertEquals('!', cell(6, 3).getCharacter());
    }

    /**
     * {@code prt_stat}: below the natural-maximum sentinel, no "!" marker overwrites the label -
     * {@code col + 3} is left as whichever character {@code "CON: "}/{@code "Con: "} already put
     * there (the colon), rather than being blanked.
     */
    @Test
    void prtStatDrawsNoMarkerBelowNaturalMaximum() throws Exception {
        setCurrentStatMethod().invoke(null, 4, 18);
        setMaxStatMethod().invoke(null, 4, 18);
        setUseStatMethod().invoke(null, 4, 18);

        prtStatMethod().invoke(null, 4, 6, 0);

        assertEquals(':', cell(6, 3).getCharacter(), "no '!' marker should overwrite the label's own colon");
    }

    /**
     * {@code prt_str}/{@code prt_int}/{@code prt_wis}/{@code prt_dex}/{@code prt_con}
     * ({@code [C] ui-display.c}): each is a thin wrapper calling {@code prt_stat} with its own
     * fixed stat index - checked here by giving each stat index a distinct use value and
     * confirming each wrapper reads its own slot, not another's.
     */
    @Test
    void statWrappersEachReadTheirOwnIndex() throws Exception {
        Method[] wrappers = {prtStrMethod(), prtIntMethod(), prtWisMethod(), prtDexMethod(), prtConMethod()};
        for (int index = 0; index < 5; index++) {
            setCurrentStatMethod().invoke(null, index, 18);
            setMaxStatMethod().invoke(null, index, 18);
            setUseStatMethod().invoke(null, index, 10 + index);
        }

        for (int index = 0; index < 5; index++) {
            wrappers[index].invoke(null, 6 + index, 0);
            // cnvStat(10 + index, 32) is "    1" followed by a digit, at col + 6; the last digit
            // identifies which index the wrapper actually read.
            char expectedDigit = Character.forDigit((10 + index) % 10, 10);
            assertEquals(expectedDigit, cell(6 + index, 11).getCharacter(),
                    "wrapper at index " + index + " must read SidebarModel's stat " + index);
        }
    }

    /**
     * {@code fmt_title}: C's {@code prt_title} passes the size of its {@code char buf[32]}, and
     * {@code my_strcpy} ({@code [C] z-util.c}) keeps one byte less, for the terminating NUL. So 31
     * letters are copied whole and a 32nd is cut, for a class title and for a shape name alike.
     *
     * <p>Function fmtTitleKeepsOneLetterLessThanTheBuffer coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void fmtTitleKeepsOneLetterLessThanTheBuffer() throws Exception {
        String letters31 = "abcdefghijklmnopqrstuvwxyzabcde";
        assertEquals(31, letters31.length());
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        ChannelRegistry.setPYMaxLevel(50);
        setLevelMethod().invoke(null, 10);

        setShapechangedMethod().invoke(null, false);
        setTitleMethod().invoke(null, letters31);
        assertEquals(letters31, fmtTitleMethod().invoke(null, 32, false));
        setTitleMethod().invoke(null, letters31 + "f");
        assertEquals(letters31, fmtTitleMethod().invoke(null, 32, false));

        setShapechangedMethod().invoke(null, true);
        setShapeNameMethod().invoke(null, letters31 + "f");
        assertEquals("A" + letters31.substring(1), fmtTitleMethod().invoke(null, 32, false));
    }

    /**
     * {@code fmt_title}: C tests {@code player->lev > PY_MAX_LEVEL}, so a character at level 50, the
     * cap itself, still has their ordinary title.
     *
     * <p>Function fmtTitleReturnsThePlainTitleAtTheLevelCap coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void fmtTitleReturnsThePlainTitleAtTheLevelCap() throws Exception {
        setWizardMethod().invoke(null, false);
        setTotalWinnerMethod().invoke(null, false);
        ChannelRegistry.setPYMaxLevel(50);
        setLevelMethod().invoke(null, 50);
        setShapechangedMethod().invoke(null, false);
        setTitleMethod().invoke(null, "Rogue");

        assertEquals("Rogue", fmtTitleMethod().invoke(null, 32, false));
    }

    /**
     * Draws the experience row and checks its label and figure, and the figure's colour.
     *
     * @param level  the character's level
     * @param exp    current experience
     * @param maxExp the most experience the character has had
     * @param shown  the figure the core sends to be printed
     * @param label  the label C draws in white at {@code col}
     * @param figure the figure as C's {@code "%8ld"} prints it, at {@code col + 4}
     * @param colour the colour C draws the figure in
     */
    private void checkExp(int level, long exp, long maxExp, long shown,
                          String label, String figure, ColourEnum colour) throws Exception {
        setLevelMethod().invoke(null, level);
        RedrawRouter.setExperience(new EventDataLongStat(exp, maxExp));
        RedrawRouter.setExperience(new EventDataLong(shown));

        Method prtExp = HandlersHolder.class.getDeclaredMethod("prtExp", int.class, int.class);
        prtExp.setAccessible(true);
        prtExp.invoke(null, 5, 0);

        assertEquals(label, text(5, 0, 3));
        assertEquals(ColourEnum.COLOUR_WHITE, cell(5, 0).getAttributeColour());
        assertEquals(figure, text(5, 4, 8));
        for (int col = 4; col < 12; col++) {
            assertEquals(colour, cell(5, col).getAttributeColour(), "col " + col);
        }
    }

    /**
     * {@code prt_exp} ({@code [C] ui-display.c}): the label is "NXT" below level 50 and "EXP" at it,
     * in capitals with a light green figure when {@code exp >= max_exp}, and in lower case with a
     * yellow one when experience has been drained.
     *
     * <p>Function prtExpLabelAndColourFollowLevelAndDrain coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void prtExpLabelAndColourFollowLevelAndDrain() throws Exception {
        checkExp(49, 90, 90, 25, "NXT", "      25", ColourEnum.COLOUR_LIGHT_GREEN);
        checkExp(49, 89, 90, 26, "Nxt", "      26", ColourEnum.COLOUR_YELLOW);
        checkExp(50, 5000000, 5000000, 5000000, "EXP", " 5000000", ColourEnum.COLOUR_LIGHT_GREEN);
        checkExp(50, 4999999, 5000000, 4999999, "Exp", " 4999999", ColourEnum.COLOUR_YELLOW);
    }

    /**
     * {@link HandlersHolder#setTermData} hands the hooks the {@link Term} inside the
     * {@link TermData}, the one C's drawing calls find through their global {@code Term}.
     *
     * <p>Function setTermDataSetsTheTermTheHooksDrawTo coded on 261231, commented in full on 261231.
     */
    @Test
    void setTermDataSetsTheTermTheHooksDrawTo() throws Exception {
        Term term = new Term();
        TermData termData = new TermData();
        Field t = TermData.class.getDeclaredField("t");
        t.setAccessible(true);
        t.set(termData, term);

        HandlersHolder.setTermData(termData);

        assertSame(term, termField().get(null));
    }

    /**
     * {@code prt_field} ({@code [C] ui-display.c}) blanks thirteen cells and then writes the text
     * with {@code c_put_str}, which does not cut it, so a longer text runs past the field.
     *
     * <p>Function prtFieldDoesNotCutTextLongerThanTheField coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void prtFieldDoesNotCutTextLongerThanTheField() throws Exception {
        String text = "abcdefghijklmnop";

        prtFieldMethod().invoke(null, text, 3, 0);

        assertEquals(text, text(3, 0, text.length()));
        for (int col = 0; col < text.length(); col++) {
            assertEquals(ColourEnum.COLOUR_LIGHT_BLUE, cell(3, col).getAttributeColour(), "col " + col);
        }
    }

    /**
     * {@code prt_stat} ({@code [C] ui-display.c}) tests {@code stat_max == 18+100} outside the
     * drained/full branches, so a drained stat with a natural maximum keeps the white "!" beside
     * its yellow value. {@code cnv_stat} of 100 is {@code " 18/82"}.
     *
     * <p>Function prtStatMarksADrainedStatAtNaturalMaximum coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void prtStatMarksADrainedStatAtNaturalMaximum() throws Exception {
        setCurrentStatMethod().invoke(null, 4, 100);
        setMaxStatMethod().invoke(null, 4, 18 + 100);
        setUseStatMethod().invoke(null, 4, 100);

        prtStatMethod().invoke(null, 4, 6, 0);

        assertEquals("Con! ", text(6, 0, 5));
        assertEquals(ColourEnum.COLOUR_WHITE, cell(6, 3).getAttributeColour());
        assertEquals(" 18/82", text(6, 6, 6));
        assertEquals(ColourEnum.COLOUR_YELLOW, cell(6, 7).getAttributeColour());
    }

    /**
     * {@code prt_level} ({@code [C] ui-display.c}) tests {@code lev >= max_lev}, not equality.
     *
     * <p>Function prtLevelTreatsALevelAboveTheMaximumAsFull coded on 261231, commented in full on
     * 261231.
     */
    @Test
    void prtLevelTreatsALevelAboveTheMaximumAsFull() throws Exception {
        setLevelMethod().invoke(null, 13);
        setMaxLevelMethod().invoke(null, 12);

        prtLevelMethod().invoke(null, 7, 0);

        assertEquals("LEVEL     13", text(7, 0, 12));
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, cell(7, 11).getAttributeColour());
    }

    /**
     * {@code prt_ac} ({@code [C] ui-display.c}) prints the sum with {@code "%5d"}, so a penalty
     * larger than the base armour shows its sign inside the five-wide field.
     *
     * <p>Function prtAcShowsANegativeTotal coded on 261231, commented in full on 261231.
     */
    @Test
    void prtAcShowsANegativeTotal() throws Exception {
        setArmour(2, -5);

        prtAcMethod().invoke(null, 9, 0);

        assertEquals("Cur AC    -3", text(9, 0, 12));
    }
}
