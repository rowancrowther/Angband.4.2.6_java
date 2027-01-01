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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.messages.data.*;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code RedrawRouter}'s setters against what their own payload records are documented to carry,
 * not against re-reading {@link RedrawRouter}'s own body. {@link RedrawRouter#setHP},
 * {@link RedrawRouter#setSP} and {@link RedrawRouter#setPlayerLevel} are pinned against the two
 * things C's {@code prt_hp}/{@code prt_sp}/{@code prt_level} and {@code get_panel_topleft}
 * ({@code [C] ui-display.c} and {@code [C] ui-player.c}) rely on when they read
 * {@code player->chp}/{@code mhp}, {@code player->csp}/{@code msp} or
 * {@code player->lev}/{@code max_lev} directly: which value is current and which is the maximum,
 * and that there is always a pair to read. {@link RedrawRouter#setRaceClass} gets the same "which
 * value lands where" treatment for {@link EventDataStrings#strings()}'s three elements, and
 * {@link RedrawRouter#setTitle} for its four; {@link RedrawRouter#setName} carries only one value,
 * so there is nothing to transpose. There is no C function to diverge from for any of them - this
 * is the port's own translation step.
 *
 * <p>Some payloads are pinned beside the sidebar row they feed, in
 * {@code uk.co.jackoftradesltd.frontend.screen.handlers}: {@link RedrawRouter#setMonsterHealth} in
 * {@code HealthBarTest}, {@link RedrawRouter#setPlayerSpeed} in {@code SpeedRowTest},
 * {@link RedrawRouter#setPlayerDepth} in {@code DepthRowTest}, and the warning option, first-spell
 * level and has-spells flag that {@link RedrawRouter#setHP} and {@link RedrawRouter#setSP} also take
 * in {@code HpSpRowsTest}.
 *
 * <p>Class RedrawRouterTest coded on 260926, commented in full on 260928, updated on 261227 for the
 * armour class sent as two figures, updated on 270101 for the refused payloads, short arrays, the
 * stat index range and the winner flag on its own.
 *
 * @author Rowan Crowther
 */
class RedrawRouterTest {

    /**
     * {@link SidebarModel}'s state before this test ran, since it is static and shared across the
     * whole suite.
     */
    private int savedCurrentHp;
    private int savedMaxHp;
    private int savedCurrentSp;
    private int savedMaxSp;
    private String savedTitle;
    private String savedClassName;
    private String savedRaceName;
    private String savedName;
    private String savedShapeName;
    private boolean savedWizard;
    private boolean savedTotalWinner;
    private boolean savedShapechanged;
    private int savedLevel;
    private int savedMaxLevel;
    private long savedGold;
    private long savedExperience;
    private long savedMaxXp;
    private long savedXpToLevel;
    private int savedBaseAc;
    private int savedToAc;
    private AngbandDisplayCharacter[] savedEquipString;
    private int[] savedCurrentStats;
    private int[] savedMaxStats;
    private int[] savedUseStats;
    private int savedHpWarn;
    private int savedFirstSpell;
    private boolean savedMagic;

    @BeforeEach
    void saveModel() {
        savedCurrentHp = SidebarModel.getCurrentHP();
        savedMaxHp = SidebarModel.getMaxHP();
        savedCurrentSp = SidebarModel.getCurrentSP();
        savedMaxSp = SidebarModel.getMaxSP();
        savedTitle = SidebarModel.getTitle();
        savedClassName = SidebarModel.getClassName();
        savedRaceName = SidebarModel.getRaceName();
        savedName = SidebarModel.getName();
        savedShapeName = SidebarModel.getShapeName();
        savedWizard = SidebarModel.isWizard();
        savedTotalWinner = SidebarModel.isTotalWinner();
        savedShapechanged = SidebarModel.isPlayerIsShapechanged();
        savedLevel = SidebarModel.getLevel();
        savedMaxLevel = SidebarModel.getMaxLevel();
        savedGold = SidebarModel.getGold();
        savedExperience = SidebarModel.getExperience();
        savedMaxXp = SidebarModel.getMaxXp();
        savedXpToLevel = SidebarModel.getXpToLevel();
        savedBaseAc = SidebarModel.getBaseAc();
        savedToAc = SidebarModel.getToAc();
        savedEquipString = SidebarModel.getEquippyString();
        savedHpWarn = SidebarModel.getPlayerOptHPWarn();
        savedFirstSpell = SidebarModel.getFirstSpell();
        savedMagic = SidebarModel.hasMagic();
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
    void restoreModel() {
        SidebarModel.setCurrentHP(savedCurrentHp);
        SidebarModel.setMaxHP(savedMaxHp);
        SidebarModel.setCurrentSP(savedCurrentSp);
        SidebarModel.setMaxSP(savedMaxSp);
        SidebarModel.setTitle(savedTitle);
        SidebarModel.setClassName(savedClassName);
        SidebarModel.setRaceName(savedRaceName);
        SidebarModel.setName(savedName);
        SidebarModel.setShapeName(savedShapeName);
        SidebarModel.setWizard(savedWizard);
        SidebarModel.setTotalWinner(savedTotalWinner);
        SidebarModel.setPlayerIsShapechanged(savedShapechanged);
        SidebarModel.setLevel(savedLevel);
        SidebarModel.setMaxLevel(savedMaxLevel);
        SidebarModel.setGold(savedGold);
        SidebarModel.setExperience(savedExperience);
        SidebarModel.setMaxXp(savedMaxXp);
        SidebarModel.setXpToLevel(savedXpToLevel);
        SidebarModel.setBaseAc(savedBaseAc);
        SidebarModel.setToAc(savedToAc);
        SidebarModel.setEquippyString(savedEquipString);
        SidebarModel.setPlayerOptHPWarn(savedHpWarn);
        SidebarModel.setFirstSpell(savedFirstSpell);
        SidebarModel.setMagic(savedMagic);
        for (int index = 0; index < 5; index++) {
            SidebarModel.setCurrentStat(index, savedCurrentStats[index]);
            SidebarModel.setMaxStat(index, savedMaxStats[index]);
            SidebarModel.setUseStat(index, savedUseStats[index]);
        }
    }

    /**
     * {@link EventDataStat#current()} becomes {@link SidebarModel#getCurrentHP()} and
     * {@link EventDataStat#other()} becomes {@link SidebarModel#getMaxHP()} - deliberately distinct
     * values, so a router that swapped the pair would be caught rather than passing by
     * coincidence.
     */
    @Test
    void currentAndMaxAreNotSwapped() {
        RedrawRouter.setHP(new EventDataStat(7, 99));

        assertEquals(7, SidebarModel.getCurrentHP(), "current() must land in currentHP");
        assertEquals(99, SidebarModel.getMaxHP(), "other() must land in maxHP");
    }

    /**
     * A later {@code EVENT_HP} overwrites the model rather than merging with it, matching a redraw
     * always sending the player's whole current state.
     */
    @Test
    void aSecondMessageOverwritesTheFirst() {
        RedrawRouter.setHP(new EventDataStat(7, 99));
        RedrawRouter.setHP(new EventDataStat(3, 40));

        assertEquals(3, SidebarModel.getCurrentHP());
        assertEquals(40, SidebarModel.getMaxHP());
    }

    /**
     * A payload of the wrong shape is dropped rather than routed - the same guard
     * {@code RedrawHandlers.eventHP} applies on the sending side. Nothing sends {@code EVENT_HP}
     * this way today, but the model must be left exactly as it was rather than reading garbage
     * out of an unrelated record.
     */
    @Test
    void aNonStatPayloadLeavesTheModelUntouched() {
        RedrawRouter.setHP(new EventDataStat(7, 99));

        RedrawRouter.setHP(new EventDataBoolean(true));

        assertEquals(7, SidebarModel.getCurrentHP(), "a mismatched payload must not overwrite current");
        assertEquals(99, SidebarModel.getMaxHP(), "a mismatched payload must not overwrite max");
    }

    /**
     * {@link EventDataStat#current()} becomes {@link SidebarModel#getCurrentSP()} and
     * {@link EventDataStat#other()} becomes {@link SidebarModel#getMaxSP()} - the same shape as
     * {@link #currentAndMaxAreNotSwapped()}, for {@code EVENT_MANA} rather than {@code EVENT_HP}.
     */
    @Test
    void spCurrentAndMaxAreNotSwapped() {
        RedrawRouter.setSP(new EventDataStat(5, 40));

        assertEquals(5, SidebarModel.getCurrentSP(), "current() must land in currentSP");
        assertEquals(40, SidebarModel.getMaxSP(), "other() must land in maxSP");
    }

    /**
     * A later {@code EVENT_MANA} overwrites the model rather than merging with it, matching a
     * redraw always sending the player's whole current state.
     */
    @Test
    void aSecondSpMessageOverwritesTheFirst() {
        RedrawRouter.setSP(new EventDataStat(5, 40));
        RedrawRouter.setSP(new EventDataStat(2, 15));

        assertEquals(2, SidebarModel.getCurrentSP());
        assertEquals(15, SidebarModel.getMaxSP());
    }

    /**
     * {@code EVENT_MANA} carries a pair, a number and a flag, so a payload that is none of the three
     * is dropped rather than routed - the same guard {@code RedrawHandlers.eventSP} applies on the
     * sending side. All four values {@link RedrawRouter#setSP} writes must be left as they were.
     *
     * <p>Function aPayloadOfNoSpShapeLeavesTheModelUntouched coded before 270101, commented in full
     * on 270101, renamed from {@code aNonStatSpPayloadLeavesTheModelUntouched} on 270101, when it
     * stopped sending the {@link EventDataBoolean} that {@link RedrawRouter#setSP} now accepts.
     */
    @Test
    void aPayloadOfNoSpShapeLeavesTheModelUntouched() {
        RedrawRouter.setSP(new EventDataStat(5, 40));
        RedrawRouter.setSP(new EventDataInt(3));
        RedrawRouter.setSP(new EventDataBoolean(true));

        RedrawRouter.setSP(new EventDataString("5"));

        assertEquals(5, SidebarModel.getCurrentSP(), "a mismatched payload must not overwrite current");
        assertEquals(40, SidebarModel.getMaxSP(), "a mismatched payload must not overwrite max");
        assertEquals(3, SidebarModel.getFirstSpell(), "a mismatched payload must not overwrite firstSpell");
        assertTrue(SidebarModel.hasMagic(), "a mismatched payload must not overwrite magic");
    }

    /**
     * {@link EventDataStrings#strings()}'s four elements land in {@link SidebarModel#getTitle()},
     * {@link SidebarModel#isWizard()}, {@link SidebarModel#isTotalWinner()} and
     * {@link SidebarModel#getShapeName()} respectively - deliberately distinct values, so a router
     * that mis-ordered them would be caught rather than passing by coincidence.
     */
    @Test
    void titleWizardWinnerAndShapeAreNotSwapped() {
        RedrawRouter.setTitle(new EventDataStrings("Rogue", "true", "false", "Wolf"));

        assertEquals("Rogue", SidebarModel.getTitle(), "strings()[0] must land in title");
        assertEquals(true, SidebarModel.isWizard(), "strings()[1] must land in wizard");
        assertEquals(false, SidebarModel.isTotalWinner(), "strings()[2] must land in totalWinner");
        assertEquals("Wolf", SidebarModel.getShapeName(), "strings()[3] must land in shapeName");
    }

    /**
     * A payload of the wrong shape is dropped rather than routed, the same guard
     * {@link #aNonStatPayloadLeavesTheModelUntouched()} pins for {@link RedrawRouter#setHP}.
     */
    @Test
    void aNonStringsTitlePayloadLeavesTheModelUntouched() {
        RedrawRouter.setTitle(new EventDataStrings("Rogue", "true", "false", "Wolf"));

        RedrawRouter.setTitle(new EventDataBoolean(true));

        assertEquals("Rogue", SidebarModel.getTitle(), "a mismatched payload must not overwrite title");
        assertEquals(true, SidebarModel.isWizard(), "a mismatched payload must not overwrite wizard");
    }

    /**
     * {@link RedrawRouter#setTitle} does not check how many strings it is given, so three, one short
     * of the four {@code PlayerCalcs.redrawStuff} sends, throws rather than being dropped. C has no
     * such case, as {@code fmt_title} ({@code [C] ui-display.c}) reads {@code player} directly.
     *
     * <p>Function aTitlePayloadOneStringShortThrows coded on 270101, commented in full on 270101.
     */
    @Test
    void aTitlePayloadOneStringShortThrows() {
        EventDataStrings noShape = new EventDataStrings("Rogue", "true", "false");

        assertThrows(ArrayIndexOutOfBoundsException.class, () -> RedrawRouter.setTitle(noShape));
    }

    /**
     * {@link EventDataString#string()} becomes {@link SidebarModel#getName()}.
     */
    @Test
    void nameIsWrittenFromTheStringPayload() {
        RedrawRouter.setName(new EventDataString("Legolas"));

        assertEquals("Legolas", SidebarModel.getName());
    }

    /**
     * A payload of the wrong shape is dropped rather than routed.
     */
    @Test
    void aNonStringNamePayloadLeavesTheModelUntouched() {
        RedrawRouter.setName(new EventDataString("Legolas"));

        RedrawRouter.setName(new EventDataBoolean(true));

        assertEquals("Legolas", SidebarModel.getName(), "a mismatched payload must not overwrite name");
    }

    /**
     * {@link EventDataStrings#strings()}'s first element becomes {@link SidebarModel#getRaceName()},
     * its second {@link SidebarModel#getClassName()} and its third
     * {@link SidebarModel#isPlayerIsShapechanged()} - deliberately distinct values, so a router
     * that mis-ordered them would be caught rather than passing by coincidence.
     */
    @Test
    void raceClassAndShapechangedAreNotSwapped() {
        RedrawRouter.setRaceClass(new EventDataStrings("Elf", "Ranger", "true"));

        assertEquals("Elf", SidebarModel.getRaceName(), "strings()[0] must land in raceName");
        assertEquals("Ranger", SidebarModel.getClassName(), "strings()[1] must land in className");
        assertEquals(true, SidebarModel.isPlayerIsShapechanged(), "strings()[2] must land in playerIsShapechanged");
    }

    /**
     * A payload of the wrong shape is dropped rather than routed.
     */
    @Test
    void aNonStringsRaceClassPayloadLeavesTheModelUntouched() {
        RedrawRouter.setRaceClass(new EventDataStrings("Elf", "Ranger", "true"));

        RedrawRouter.setRaceClass(new EventDataBoolean(true));

        assertEquals("Elf", SidebarModel.getRaceName(), "a mismatched payload must not overwrite race");
        assertEquals("Ranger", SidebarModel.getClassName(), "a mismatched payload must not overwrite class");
        assertEquals(true, SidebarModel.isPlayerIsShapechanged(), "a mismatched payload must not overwrite shapechanged");
    }

    /**
     * {@link RedrawRouter#setRaceClass} does not check how many strings it is given, so two, one
     * short of the three {@code PlayerCalcs.redrawStuff} sends, throws rather than being dropped. C
     * has no such case, as {@code prt_race} and {@code prt_class} ({@code [C] ui-display.c}) read
     * {@code player} directly.
     *
     * <p>Function aRaceClassPayloadOneStringShortThrows coded on 270101, commented in full on 270101.
     */
    @Test
    void aRaceClassPayloadOneStringShortThrows() {
        EventDataStrings noFlag = new EventDataStrings("Elf", "Ranger");

        assertThrows(ArrayIndexOutOfBoundsException.class, () -> RedrawRouter.setRaceClass(noFlag));
    }

    /**
     * {@link EventDataStat#current()} becomes {@link SidebarModel#getLevel()} and
     * {@link EventDataStat#other()} becomes {@link SidebarModel#getMaxLevel()} - deliberately
     * distinct values, so a router that swapped the pair would be caught rather than passing by
     * coincidence.
     */
    @Test
    void levelAndMaxLevelAreNotSwapped() {
        RedrawRouter.setPlayerLevel(new EventDataStat(9, 12));

        assertEquals(9, SidebarModel.getLevel(), "current() must land in level");
        assertEquals(12, SidebarModel.getMaxLevel(), "other() must land in maxLevel");
    }

    /**
     * A later {@code EVENT_PLAYERLEVEL} overwrites the model rather than merging with it, matching
     * a redraw always sending the player's whole current state.
     */
    @Test
    void aSecondLevelMessageOverwritesTheFirst() {
        RedrawRouter.setPlayerLevel(new EventDataStat(9, 12));
        RedrawRouter.setPlayerLevel(new EventDataStat(13, 13));

        assertEquals(13, SidebarModel.getLevel());
        assertEquals(13, SidebarModel.getMaxLevel());
    }

    /**
     * A payload of the wrong shape is dropped rather than routed, the same guard
     * {@link #aNonStatPayloadLeavesTheModelUntouched()} pins for {@link RedrawRouter#setHP}.
     */
    @Test
    void aNonStatLevelPayloadLeavesTheModelUntouched() {
        RedrawRouter.setPlayerLevel(new EventDataStat(9, 12));

        RedrawRouter.setPlayerLevel(new EventDataBoolean(true));

        assertEquals(9, SidebarModel.getLevel(), "a mismatched payload must not overwrite level");
        assertEquals(12, SidebarModel.getMaxLevel(), "a mismatched payload must not overwrite maxLevel");
    }

    /**
     * {@code EVENT_EXPERIENCE}'s lone number is the figure C's {@code prt_exp}
     * ({@code [C] ui-display.c}) prints, and it is separate from the {@code player->exp} and
     * {@code player->max_exp} that function compares to choose the colour. So it must land in
     * {@link SidebarModel#getXpToLevel()} and leave the pair sent before it alone.
     *
     * <p>Function theLoneExperienceNumberIsTheDisplayedFigure coded on 261226, commented in full on
     * 261226.
     */
    @Test
    void theLoneExperienceNumberIsTheDisplayedFigure() {
        RedrawRouter.setExperience(new EventDataLongStat(300L, 350L));

        RedrawRouter.setExperience(new EventDataLong(144L));

        assertEquals(144L, SidebarModel.getXpToLevel());
        assertEquals(300L, SidebarModel.getExperience(), "the lone number must not overwrite experience");
        assertEquals(350L, SidebarModel.getMaxXp(), "the lone number must not overwrite maxXp");
    }

    /**
     * {@code EVENT_EXPERIENCE} carries a pair and a lone number, both {@code long}, so a payload that
     * is neither is dropped rather than routed. The {@code int} pair {@link EventDataStat} is the
     * nearest wrong shape, and it must leave all three values as they were.
     *
     * <p>Function anIntPairLeavesTheExperienceUntouched coded on 270101, commented in full on 270101.
     */
    @Test
    void anIntPairLeavesTheExperienceUntouched() {
        RedrawRouter.setExperience(new EventDataLongStat(300L, 350L));
        RedrawRouter.setExperience(new EventDataLong(144L));

        RedrawRouter.setExperience(new EventDataStat(7, 99));

        assertEquals(300L, SidebarModel.getExperience(), "a mismatched payload must not overwrite experience");
        assertEquals(350L, SidebarModel.getMaxXp(), "a mismatched payload must not overwrite maxXp");
        assertEquals(144L, SidebarModel.getXpToLevel(), "a mismatched payload must not overwrite xpToLevel");
    }

    /**
     * {@link EventDataLong#value()} becomes {@link SidebarModel#getGold()}.
     */
    @Test
    void goldIsWrittenFromTheLongPayload() {
        RedrawRouter.setGold(new EventDataLong(1234L));

        assertEquals(1234L, SidebarModel.getGold());
    }

    /**
     * A later {@code EVENT_GOLD} overwrites the model rather than merging with it, matching a
     * redraw always sending the player's whole current state.
     */
    @Test
    void aSecondGoldMessageOverwritesTheFirst() {
        RedrawRouter.setGold(new EventDataLong(1234L));
        RedrawRouter.setGold(new EventDataLong(50L));

        assertEquals(50L, SidebarModel.getGold());
    }

    /**
     * A payload of the wrong shape is dropped rather than routed, the same guard
     * {@link #aNonStatPayloadLeavesTheModelUntouched()} pins for {@link RedrawRouter#setHP}.
     */
    @Test
    void aNonLongGoldPayloadLeavesTheModelUntouched() {
        RedrawRouter.setGold(new EventDataLong(1234L));

        RedrawRouter.setGold(new EventDataBoolean(true));

        assertEquals(1234L, SidebarModel.getGold(), "a mismatched payload must not overwrite gold");
    }

    /**
     * {@link EventDataStat#current()} becomes {@link SidebarModel#getBaseAc()} and
     * {@link EventDataStat#other()} becomes {@link SidebarModel#getToAc()}. The two differ, so a swap
     * would show.
     */
    @Test
    void acIsWrittenFromTheStatPayload() {
        RedrawRouter.setAC(new EventDataStat(12, 3));

        assertEquals(12, SidebarModel.getBaseAc());
        assertEquals(3, SidebarModel.getToAc());
    }

    /**
     * A later {@code EVENT_AC} overwrites the model rather than merging with it, matching a redraw
     * always sending the player's whole current armour class. The second bonus is a penalty, which C
     * allows, since {@code known_state.to_a} is a signed {@code int}.
     */
    @Test
    void aSecondAcMessageOverwritesTheFirst() {
        RedrawRouter.setAC(new EventDataStat(12, 3));
        RedrawRouter.setAC(new EventDataStat(4, -1));

        assertEquals(4, SidebarModel.getBaseAc());
        assertEquals(-1, SidebarModel.getToAc());
    }

    /**
     * A payload of the wrong shape is dropped rather than routed, the same guard
     * {@link #aNonStatPayloadLeavesTheModelUntouched()} pins for {@link RedrawRouter#setHP}.
     */
    @Test
    void aNonStatAcPayloadLeavesTheModelUntouched() {
        RedrawRouter.setAC(new EventDataStat(12, 3));

        RedrawRouter.setAC(new EventDataInt(15));

        assertEquals(12, SidebarModel.getBaseAc(), "a mismatched payload must not overwrite the base");
        assertEquals(3, SidebarModel.getToAc(), "a mismatched payload must not overwrite the bonus");
    }

    /**
     * {@link EventDataColourString#string()} becomes {@link SidebarModel#getEquippyString()},
     * array reference and all - the port has no C counterpart here, since C's {@code prt_equippy}
     * ({@code [C] ui-display.c}) reads {@code player->body} directly rather than through a model.
     */
    @Test
    void equippyIsWrittenFromTheColourStringPayload() {
        AngbandDisplayCharacter[] glyphs = {
                new AngbandDisplayCharacter('/', ColourEnum.COLOUR_WHITE),
                new AngbandDisplayCharacter(')', ColourEnum.COLOUR_UMBER)
        };

        RedrawRouter.setEquippy(new EventDataColourString(glyphs));

        assertSame(glyphs, SidebarModel.getEquippyString());
    }

    /**
     * A later {@code EVENT_EQUIPMENT} overwrites the model rather than merging with it, matching a
     * redraw always sending the player's whole current equipment row.
     */
    @Test
    void aSecondEquippyMessageOverwritesTheFirst() {
        RedrawRouter.setEquippy(new EventDataColourString(new AngbandDisplayCharacter[]{
                new AngbandDisplayCharacter('/', ColourEnum.COLOUR_WHITE)
        }));

        AngbandDisplayCharacter[] second = {
                new AngbandDisplayCharacter('|', ColourEnum.COLOUR_LIGHT_BLUE)
        };
        RedrawRouter.setEquippy(new EventDataColourString(second));

        assertArrayEquals(second, SidebarModel.getEquippyString());
    }

    /**
     * A payload of the wrong shape is dropped rather than routed, the same guard
     * {@link #aNonStatPayloadLeavesTheModelUntouched()} pins for {@link RedrawRouter#setHP}.
     */
    @Test
    void aNonColourStringEquippyPayloadLeavesTheModelUntouched() {
        AngbandDisplayCharacter[] glyphs = {
                new AngbandDisplayCharacter('/', ColourEnum.COLOUR_WHITE)
        };
        RedrawRouter.setEquippy(new EventDataColourString(glyphs));

        RedrawRouter.setEquippy(new EventDataBoolean(true));

        assertArrayEquals(glyphs, SidebarModel.getEquippyString(),
                "a mismatched payload must not overwrite the equippy row");
    }

    /**
     * {@link EventDataFullStat#statIndex()}, {@link EventDataFullStat#current()},
     * {@link EventDataFullStat#max()} and {@link EventDataFullStat#use()} land in
     * {@link SidebarModel#getCurrentStat(int)}, {@link SidebarModel#getMaxStat(int)} and
     * {@link SidebarModel#getUseStat(int)} at the given index - deliberately distinct values, so a
     * router that mis-ordered them would be caught rather than passing by coincidence.
     */
    @Test
    void statIndexCurrentMaxAndUseAreNotSwapped() {
        RedrawRouter.setStats(new EventDataFullStat(2, 11, 18, 14));

        assertEquals(11, SidebarModel.getCurrentStat(2), "current() must land in currentStats[index]");
        assertEquals(18, SidebarModel.getMaxStat(2), "max() must land in maxStats[index]");
        assertEquals(14, SidebarModel.getUseStat(2), "use() must land in useStats[index]");
    }

    /**
     * Only the stat named by the payload's index is written - the other stats are untouched,
     * matching {@code PlayerCalcs.redrawStuff}'s {@code PR_STATS} arm dispatching one
     * {@code EVENT_STATS} signal per stat rather than one for all five at once.
     */
    @Test
    void onlyTheNamedStatIndexIsWritten() {
        SidebarModel.setCurrentStat(0, 99);
        SidebarModel.setMaxStat(0, 99);
        SidebarModel.setUseStat(0, 99);

        RedrawRouter.setStats(new EventDataFullStat(2, 11, 18, 14));

        assertEquals(99, SidebarModel.getCurrentStat(0), "an unrelated stat index must not be touched");
        assertEquals(11, SidebarModel.getCurrentStat(2));
    }

    /**
     * A later {@code EVENT_STATS} for the same index overwrites the model rather than merging with
     * it, matching a redraw always sending the stat's whole current state.
     */
    @Test
    void aSecondStatsMessageOverwritesTheFirstForTheSameIndex() {
        RedrawRouter.setStats(new EventDataFullStat(1, 11, 18, 14));
        RedrawRouter.setStats(new EventDataFullStat(1, 5, 18, 5));

        assertEquals(5, SidebarModel.getCurrentStat(1));
        assertEquals(18, SidebarModel.getMaxStat(1));
        assertEquals(5, SidebarModel.getUseStat(1));
    }

    /**
     * A payload of the wrong shape is dropped rather than routed, the same guard
     * {@link #aNonStatPayloadLeavesTheModelUntouched()} pins for {@link RedrawRouter#setHP}.
     */
    @Test
    void aNonFullStatPayloadLeavesTheModelUntouched() {
        RedrawRouter.setStats(new EventDataFullStat(3, 11, 18, 14));

        RedrawRouter.setStats(new EventDataBoolean(true));

        assertEquals(11, SidebarModel.getCurrentStat(3), "a mismatched payload must not overwrite currentStats");
        assertEquals(18, SidebarModel.getMaxStat(3), "a mismatched payload must not overwrite maxStats");
        assertEquals(14, SidebarModel.getUseStat(3), "a mismatched payload must not overwrite useStats");
    }

    /**
     * The winner flag on its own. C's {@code fmt_title} ({@code [C] ui-display.c}) tests
     * {@code player->wizard} and {@code player->total_winner} separately, so one being clear must
     * not clear the other, and each is read from its own string.
     *
     * <p>Function aWinnerWhoIsNotAWizardIsStoredAsOne coded on 270101, commented in full on 270101.
     */
    @Test
    void aWinnerWhoIsNotAWizardIsStoredAsOne() {
        RedrawRouter.setTitle(new EventDataStrings("Rogue", "false", "true", ""));

        assertFalse(SidebarModel.isWizard(), "strings()[1] must land in wizard");
        assertTrue(SidebarModel.isTotalWinner(), "strings()[2] must land in totalWinner");
    }

    /**
     * C has five stats, {@code STAT_STR} to {@code STAT_CON} ({@code list-stats.h}), so indices 0
     * and 4 are the ends of the range and both are written.
     *
     * <p>Function theFirstAndLastStatIndicesAreWritten coded on 270101, commented in full on 270101.
     */
    @Test
    void theFirstAndLastStatIndicesAreWritten() {
        RedrawRouter.setStats(new EventDataFullStat(0, 11, 12, 13));
        RedrawRouter.setStats(new EventDataFullStat(4, 15, 16, 17));

        assertEquals(11, SidebarModel.getCurrentStat(0));
        assertEquals(13, SidebarModel.getUseStat(0));
        assertEquals(15, SidebarModel.getCurrentStat(4));
        assertEquals(17, SidebarModel.getUseStat(4));
    }

    /**
     * An index one outside either end of the five stats is dropped without throwing, and the
     * stats at the ends are left as they were. C sends no such index: its {@code prt_str} to
     * {@code prt_con} ({@code [C] ui-display.c}) name the five constants.
     *
     * <p>Function aStatIndexOutsideTheFiveStatsIsDropped coded on 270101, commented in full on
     * 270101.
     */
    @Test
    void aStatIndexOutsideTheFiveStatsIsDropped() {
        RedrawRouter.setStats(new EventDataFullStat(0, 11, 12, 13));
        RedrawRouter.setStats(new EventDataFullStat(4, 15, 16, 17));

        assertDoesNotThrow(() -> RedrawRouter.setStats(new EventDataFullStat(-1, 99, 99, 99)));
        assertDoesNotThrow(() -> RedrawRouter.setStats(new EventDataFullStat(5, 99, 99, 99)));

        assertEquals(11, SidebarModel.getCurrentStat(0));
        assertEquals(15, SidebarModel.getCurrentStat(4));
    }
}
