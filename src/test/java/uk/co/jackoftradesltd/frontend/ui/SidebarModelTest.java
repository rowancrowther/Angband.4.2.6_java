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
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SidebarModel} holding exactly what is written to it - the port has no C counterpart to
 * diverge from here, since C's {@code prt_hp}/{@code prt_sp} ({@code [C] ui-display.c}, functions
 * {@code prt_hp} and {@code prt_sp}) read {@code player->chp}/{@code mhp} and
 * {@code player->csp}/{@code msp} straight off the shared global rather than through a model at
 * all. What is under test is the model's own contract: a value written to one field is the value
 * read back from it, and no two fields alias each other.
 *
 * <p>In the same package as {@link SidebarModel} so the package-private setters can be exercised
 * directly, without going through {@link RedrawRouter}, which has its own test. Covers the HP and
 * SP pairs, title, race, class and full name, the shapechanged, wizard and winner flags, shape
 * name, the level pair, gold, armour class, the equipment row and the stat arrays with their index
 * guard. It also covers the tracked monster's fields, the speed and depth figures, experience, and
 * the values the HP and SP rows are coloured and hidden by.
 *
 * <p>What is drawn from these fields is checked elsewhere, by the tests that send their messages:
 * {@link RedrawRouterTest}, {@code HpSpRowsTest}, {@code HealthBarTest}, {@code SpeedRowTest} and
 * {@code DepthRowTest}.
 *
 * <p>Class SidebarModelTest coded on 260926, commented in full on 260928, updated on 261227 for the
 * armour class held as two figures, coverage corrected and widened on 270101.
 *
 * @author Rowan Crowther
 */
class SidebarModelTest {

    /**
     * The model's state before this test ran: this field and the saved ones below it. Every field
     * of the model is static and shared across the whole suite, so each one these tests write is put
     * back afterwards.
     *
     * <p>Field savedCurrentHp coded before 270101, commented in full on 270101.
     */
    private int savedCurrentHp;
    private int savedMaxHp;
    private int savedCurrentSp;
    private int savedMaxSp;
    private String savedTitle;
    private String savedClassName;
    private String savedRaceName;
    private String savedName;
    private boolean savedShapechanged;
    private boolean savedWizard;
    private boolean savedTotalWinner;
    private String savedShapeName;
    private int savedLevel;
    private int savedMaxLevel;
    private long savedGold;
    private int savedBaseAc;
    private int savedToAc;
    private AngbandDisplayCharacter[] savedEquipString;
    private int[] savedCurrentStats;
    private int[] savedMaxStats;
    private int[] savedUseStats;
    private boolean[] savedMonsterFlags;
    private int savedMonHealth;
    private int savedMonMaxHealth;
    private int savedSpeed;
    private boolean savedEffectiveSpeed;
    private int savedEnergy;
    private int savedEnergyNormal;
    private int savedDepth;
    private long savedExperience;
    private long savedMaxXp;
    private long savedXpToLevel;
    private int savedHpWarn;
    private boolean savedMagic;
    private int savedFirstSpell;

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
        savedShapechanged = SidebarModel.isPlayerIsShapechanged();
        savedWizard = SidebarModel.isWizard();
        savedTotalWinner = SidebarModel.isTotalWinner();
        savedShapeName = SidebarModel.getShapeName();
        savedLevel = SidebarModel.getLevel();
        savedMaxLevel = SidebarModel.getMaxLevel();
        savedGold = SidebarModel.getGold();
        savedBaseAc = SidebarModel.getBaseAc();
        savedToAc = SidebarModel.getToAc();
        savedEquipString = SidebarModel.getEquippyString();
        savedCurrentStats = new int[5];
        savedMaxStats = new int[5];
        savedUseStats = new int[5];
        for (int index = 0; index < 5; index++) {
            savedCurrentStats[index] = SidebarModel.getCurrentStat(index);
            savedMaxStats[index] = SidebarModel.getMaxStat(index);
            savedUseStats[index] = SidebarModel.getUseStat(index);
        }
        savedMonsterFlags = monsterFlags();
        savedMonHealth = SidebarModel.getMonHealth();
        savedMonMaxHealth = SidebarModel.getMonMaxHealth();
        savedSpeed = SidebarModel.getPlayerSpeed();
        savedEffectiveSpeed = SidebarModel.getPlayerEffectiveSpeed();
        savedEnergy = SidebarModel.getEnergy();
        savedEnergyNormal = SidebarModel.getEnergyNormal();
        savedDepth = SidebarModel.getPlayerDepth();
        savedExperience = SidebarModel.getExperience();
        savedMaxXp = SidebarModel.getMaxXp();
        savedXpToLevel = SidebarModel.getXpToLevel();
        savedHpWarn = SidebarModel.getPlayerOptHPWarn();
        savedMagic = SidebarModel.hasMagic();
        savedFirstSpell = SidebarModel.getFirstSpell();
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
        SidebarModel.setPlayerIsShapechanged(savedShapechanged);
        SidebarModel.setWizard(savedWizard);
        SidebarModel.setTotalWinner(savedTotalWinner);
        SidebarModel.setShapeName(savedShapeName);
        SidebarModel.setLevel(savedLevel);
        SidebarModel.setMaxLevel(savedMaxLevel);
        SidebarModel.setGold(savedGold);
        SidebarModel.setBaseAc(savedBaseAc);
        SidebarModel.setToAc(savedToAc);
        SidebarModel.setEquippyString(savedEquipString);
        for (int index = 0; index < 5; index++) {
            SidebarModel.setCurrentStat(index, savedCurrentStats[index]);
            SidebarModel.setMaxStat(index, savedMaxStats[index]);
            SidebarModel.setUseStat(index, savedUseStats[index]);
        }
        for (int flag = 0; flag < savedMonsterFlags.length; flag++)
            setMonsterFlag(flag, savedMonsterFlags[flag]);
        SidebarModel.setMonHealth(savedMonHealth);
        SidebarModel.setMonMaxHealth(savedMonMaxHealth);
        SidebarModel.setPlayerSpeed(savedSpeed);
        SidebarModel.setPlayerEffectiveSpeed(savedEffectiveSpeed);
        SidebarModel.setEnergy(savedEnergy);
        SidebarModel.setEnergyNormal(savedEnergyNormal);
        SidebarModel.setPlayerDepth(savedDepth);
        SidebarModel.setExperience(savedExperience);
        SidebarModel.setMaxXp(savedMaxXp);
        SidebarModel.setXpToLevel(savedXpToLevel);
        SidebarModel.setPlayerOptHPWarn(savedHpWarn);
        SidebarModel.setMagic(savedMagic);
        SidebarModel.setFirstSpell(savedFirstSpell);
    }

    /**
     * The model's ten monster-bar flags, in the order C's {@code monster_health_attr} and
     * {@code prt_health_aux} ({@code [C] ui-display.c}) bring them in: tracked, visible, the seven
     * monster timers from fear to hold, and last the player's hallucination.
     *
     * <p>Function monsterFlags coded on 270101, commented in full on 270101.
     */
    private static boolean[] monsterFlags() {
        return new boolean[]{
                SidebarModel.monExists(), SidebarModel.isMonVisible(), SidebarModel.isMonFeared(),
                SidebarModel.isMonDisen(), SidebarModel.isMonCommand(), SidebarModel.isMonConf(),
                SidebarModel.isMonStunned(), SidebarModel.isMonSlept(), SidebarModel.isMonHeld(),
                SidebarModel.isPlayerTmdImage()};
    }

    /**
     * Writes one of the ten flags, numbered by its place in {@link #monsterFlags()}.
     *
     * <p>Function setMonsterFlag coded on 270101, commented in full on 270101.
     */
    private static void setMonsterFlag(int flag, boolean value) {
        switch (flag) {
            case 0 -> SidebarModel.setMonExists(value);
            case 1 -> SidebarModel.setMonVisible(value);
            case 2 -> SidebarModel.setMonFeared(value);
            case 3 -> SidebarModel.setMonDisen(value);
            case 4 -> SidebarModel.setMonCommand(value);
            case 5 -> SidebarModel.setMonConf(value);
            case 6 -> SidebarModel.setMonStunned(value);
            case 7 -> SidebarModel.setMonSlept(value);
            case 8 -> SidebarModel.setMonHeld(value);
            case 9 -> SidebarModel.setPlayerTmdImage(value);
            default -> throw new IllegalArgumentException("No monster flag " + flag);
        }
    }

    /**
     * A written current-HP value is the value read back, unrelated to whatever maximum is already
     * held.
     */
    @Test
    void currentHpRoundTrips() {
        SidebarModel.setMaxHP(50);
        SidebarModel.setCurrentHP(23);

        assertEquals(23, SidebarModel.getCurrentHP());
        assertEquals(50, SidebarModel.getMaxHP(), "writing current must not disturb max");
    }

    /**
     * A written maximum-HP value is the value read back, unrelated to whatever current is already
     * held.
     */
    @Test
    void maxHpRoundTrips() {
        SidebarModel.setCurrentHP(23);
        SidebarModel.setMaxHP(50);

        assertEquals(50, SidebarModel.getMaxHP());
        assertEquals(23, SidebarModel.getCurrentHP(), "writing max must not disturb current");
    }

    /**
     * Zero is a value a player can genuinely be at (0 HP, or an as-yet-uninitialized maximum before
     * birth), so it must round-trip like any other value rather than being mistaken for "unset".
     *
     * <p>Function zeroRoundTripsForBothFields coded before 270101, commented in full on 270101.
     */
    @Test
    void zeroRoundTripsForBothFields() {
        SidebarModel.setCurrentHP(0);
        SidebarModel.setMaxHP(0);

        assertEquals(0, SidebarModel.getCurrentHP());
        assertEquals(0, SidebarModel.getMaxHP());
    }

    /**
     * A written current-SP value is the value read back, unrelated to whatever maximum, or the HP
     * pair, is already held.
     */
    @Test
    void currentSpRoundTrips() {
        SidebarModel.setMaxSP(30);
        SidebarModel.setCurrentSP(11);

        assertEquals(11, SidebarModel.getCurrentSP());
        assertEquals(30, SidebarModel.getMaxSP(), "writing current must not disturb max");
    }

    /**
     * A written maximum-SP value is the value read back, unrelated to whatever current, or the HP
     * pair, is already held.
     */
    @Test
    void maxSpRoundTrips() {
        SidebarModel.setCurrentSP(11);
        SidebarModel.setMaxSP(30);

        assertEquals(30, SidebarModel.getMaxSP());
        assertEquals(11, SidebarModel.getCurrentSP(), "writing max must not disturb current");
    }

    /**
     * Zero is a value a player can genuinely be at (0 SP), so the SP pair must round-trip zero
     * like any other value too.
     */
    @Test
    void zeroRoundTripsForBothSpFields() {
        SidebarModel.setCurrentSP(0);
        SidebarModel.setMaxSP(0);

        assertEquals(0, SidebarModel.getCurrentSP());
        assertEquals(0, SidebarModel.getMaxSP());
    }

    /**
     * The HP and SP pairs are independent fields, not aliases of one another: writing one must not
     * disturb the other.
     */
    @Test
    void hpAndSpDoNotAliasEachOther() {
        SidebarModel.setCurrentHP(42);
        SidebarModel.setMaxHP(50);
        SidebarModel.setCurrentSP(8);
        SidebarModel.setMaxSP(12);

        assertEquals(42, SidebarModel.getCurrentHP());
        assertEquals(50, SidebarModel.getMaxHP());
        assertEquals(8, SidebarModel.getCurrentSP());
        assertEquals(12, SidebarModel.getMaxSP());
    }

    /**
     * A written title is the title read back, unrelated to whatever race, class or name is already
     * held.
     */
    @Test
    void titleRoundTrips() {
        SidebarModel.setRaceName("Elf");
        SidebarModel.setClassName("Ranger");
        SidebarModel.setName("Legolas");
        SidebarModel.setTitle("Rogue");

        assertEquals("Rogue", SidebarModel.getTitle());
        assertEquals("Elf", SidebarModel.getRaceName(), "writing title must not disturb race");
        assertEquals("Ranger", SidebarModel.getClassName(), "writing title must not disturb class");
        assertEquals("Legolas", SidebarModel.getName(), "writing title must not disturb name");
    }

    /**
     * A written class name is the class name read back, unrelated to the other three fields.
     */
    @Test
    void classNameRoundTrips() {
        SidebarModel.setTitle("Rogue");
        SidebarModel.setRaceName("Elf");
        SidebarModel.setName("Legolas");
        SidebarModel.setClassName("Ranger");

        assertEquals("Ranger", SidebarModel.getClassName());
        assertEquals("Rogue", SidebarModel.getTitle(), "writing class must not disturb title");
        assertEquals("Elf", SidebarModel.getRaceName(), "writing class must not disturb race");
        assertEquals("Legolas", SidebarModel.getName(), "writing class must not disturb name");
    }

    /**
     * A written race name is the race name read back, unrelated to the other three fields.
     */
    @Test
    void raceNameRoundTrips() {
        SidebarModel.setTitle("Rogue");
        SidebarModel.setClassName("Ranger");
        SidebarModel.setName("Legolas");
        SidebarModel.setRaceName("Elf");

        assertEquals("Elf", SidebarModel.getRaceName());
        assertEquals("Rogue", SidebarModel.getTitle(), "writing race must not disturb title");
        assertEquals("Ranger", SidebarModel.getClassName(), "writing race must not disturb class");
        assertEquals("Legolas", SidebarModel.getName(), "writing race must not disturb name");
    }

    /**
     * A written full name is the name read back, unrelated to the other three fields.
     */
    @Test
    void nameRoundTrips() {
        SidebarModel.setTitle("Rogue");
        SidebarModel.setClassName("Ranger");
        SidebarModel.setRaceName("Elf");
        SidebarModel.setName("Legolas");

        assertEquals("Legolas", SidebarModel.getName());
        assertEquals("Rogue", SidebarModel.getTitle(), "writing name must not disturb title");
        assertEquals("Ranger", SidebarModel.getClassName(), "writing name must not disturb class");
        assertEquals("Elf", SidebarModel.getRaceName(), "writing name must not disturb race");
    }

    /**
     * A written shapechanged flag is the flag read back, unrelated to the race/class/title/name
     * quartet - and {@code false} round-trips as faithfully as {@code true} does, since a player
     * who has resumed their normal shape is a real, not an "unset", state.
     */
    @Test
    void playerIsShapechangedRoundTrips() {
        SidebarModel.setRaceName("Elf");
        SidebarModel.setClassName("Ranger");

        SidebarModel.setPlayerIsShapechanged(true);
        assertEquals(true, SidebarModel.isPlayerIsShapechanged());
        assertEquals("Elf", SidebarModel.getRaceName(), "writing shapechanged must not disturb race");

        SidebarModel.setPlayerIsShapechanged(false);
        assertEquals(false, SidebarModel.isPlayerIsShapechanged());
        assertEquals("Ranger", SidebarModel.getClassName(), "writing shapechanged must not disturb class");
    }

    /**
     * A written wizard flag is the flag read back, unrelated to the total-winner flag - and
     * {@code false} round-trips as faithfully as {@code true} does.
     */
    @Test
    void wizardRoundTrips() {
        SidebarModel.setTotalWinner(true);

        SidebarModel.setWizard(true);
        assertEquals(true, SidebarModel.isWizard());
        assertEquals(true, SidebarModel.isTotalWinner(), "writing wizard must not disturb totalWinner");

        SidebarModel.setWizard(false);
        assertEquals(false, SidebarModel.isWizard());
    }

    /**
     * A written total-winner flag is the flag read back, unrelated to the wizard flag - and
     * {@code false} round-trips as faithfully as {@code true} does.
     */
    @Test
    void totalWinnerRoundTrips() {
        SidebarModel.setWizard(true);

        SidebarModel.setTotalWinner(true);
        assertEquals(true, SidebarModel.isTotalWinner());
        assertEquals(true, SidebarModel.isWizard(), "writing totalWinner must not disturb wizard");

        SidebarModel.setTotalWinner(false);
        assertEquals(false, SidebarModel.isTotalWinner());
    }

    /**
     * A written shape name is the name read back, unrelated to the wizard/total-winner pair.
     */
    @Test
    void shapeNameRoundTrips() {
        SidebarModel.setWizard(true);
        SidebarModel.setTotalWinner(true);
        SidebarModel.setShapeName("Wolf");

        assertEquals("Wolf", SidebarModel.getShapeName());
        assertEquals(true, SidebarModel.isWizard(), "writing shapeName must not disturb wizard");
        assertEquals(true, SidebarModel.isTotalWinner(), "writing shapeName must not disturb totalWinner");
    }

    /**
     * A written current level is the level read back, unrelated to whatever maximum level is
     * already held.
     */
    @Test
    void levelRoundTrips() {
        SidebarModel.setMaxLevel(20);
        SidebarModel.setLevel(15);

        assertEquals(15, SidebarModel.getLevel());
        assertEquals(20, SidebarModel.getMaxLevel(), "writing level must not disturb maxLevel");
    }

    /**
     * A written maximum level is the level read back, unrelated to whatever current level is
     * already held.
     */
    @Test
    void maxLevelRoundTrips() {
        SidebarModel.setLevel(15);
        SidebarModel.setMaxLevel(20);

        assertEquals(20, SidebarModel.getMaxLevel());
        assertEquals(15, SidebarModel.getLevel(), "writing maxLevel must not disturb level");
    }

    /**
     * A written gold total is the total read back, unrelated to whatever level pair is already
     * held.
     */
    @Test
    void goldRoundTrips() {
        SidebarModel.setLevel(15);
        SidebarModel.setGold(1234L);

        assertEquals(1234L, SidebarModel.getGold());
        assertEquals(15, SidebarModel.getLevel(), "writing gold must not disturb level");
    }

    /**
     * Zero gold is a value a player can genuinely be at (broke at birth or after spending it all),
     * so it must round-trip like any other value rather than being mistaken for "unset".
     */
    @Test
    void zeroGoldRoundTrips() {
        SidebarModel.setGold(0L);

        assertEquals(0L, SidebarModel.getGold());
    }

    /**
     * A written base armour class and bonus are the values read back, each from its own getter, and
     * neither disturbs whatever gold total is already held.
     */
    @Test
    void acRoundTrips() {
        SidebarModel.setGold(1234L);
        SidebarModel.setBaseAc(15);
        SidebarModel.setToAc(-4);

        assertEquals(15, SidebarModel.getBaseAc());
        assertEquals(-4, SidebarModel.getToAc());
        assertEquals(1234L, SidebarModel.getGold(), "writing ac must not disturb gold");
    }

    /**
     * Zero AC is a value a player can genuinely be at (an unarmoured character at birth), so it
     * must round-trip like any other value rather than being mistaken for "unset".
     */
    @Test
    void zeroAcRoundTrips() {
        SidebarModel.setBaseAc(0);
        SidebarModel.setToAc(0);

        assertEquals(0, SidebarModel.getBaseAc());
        assertEquals(0, SidebarModel.getToAc());
    }

    /**
     * A written equippy row is the array read back, unrelated to whatever gold total is already
     * held.
     */
    @Test
    void equippyStringRoundTrips() {
        SidebarModel.setGold(1234L);
        AngbandDisplayCharacter[] glyphs = {
                new AngbandDisplayCharacter('/', ColourEnum.COLOUR_WHITE),
                new AngbandDisplayCharacter(')', ColourEnum.COLOUR_UMBER)
        };

        SidebarModel.setEquippyString(glyphs);

        assertArrayEquals(glyphs, SidebarModel.getEquippyString());
        assertEquals(1234L, SidebarModel.getGold(), "writing the equippy row must not disturb gold");
    }

    /**
     * A written current-stat value at a given index is the value read back at that index,
     * unrelated to whatever maximum or displayed-use value is already held there.
     */
    @Test
    void currentStatRoundTrips() {
        SidebarModel.setMaxStat(1, 18);
        SidebarModel.setCurrentStat(1, 11);

        assertEquals(11, SidebarModel.getCurrentStat(1));
        assertEquals(18, SidebarModel.getMaxStat(1), "writing current must not disturb max at the same index");
    }

    /**
     * A written maximum-stat value at a given index is the value read back at that index,
     * unrelated to whatever current value is already held there.
     */
    @Test
    void maxStatRoundTrips() {
        SidebarModel.setCurrentStat(1, 11);
        SidebarModel.setMaxStat(1, 18);

        assertEquals(18, SidebarModel.getMaxStat(1));
        assertEquals(11, SidebarModel.getCurrentStat(1), "writing max must not disturb current at the same index");
    }

    /**
     * A written displayed-use value at a given index is the value read back at that index,
     * unrelated to whatever current value is already held there - deliberately distinct from
     * current, since equipment or a temporary effect can move it away from the stat's bare
     * current value.
     */
    @Test
    void useStatRoundTrips() {
        SidebarModel.setCurrentStat(1, 11);
        SidebarModel.setUseStat(1, 14);

        assertEquals(14, SidebarModel.getUseStat(1));
        assertEquals(11, SidebarModel.getCurrentStat(1), "writing use must not disturb current at the same index");
    }

    /**
     * Each of the five stat indices is an independent slot: writing one must not disturb another.
     */
    @Test
    void distinctStatIndicesDoNotAliasEachOther() {
        SidebarModel.setCurrentStat(0, 10);
        SidebarModel.setCurrentStat(4, 17);

        assertEquals(10, SidebarModel.getCurrentStat(0));
        assertEquals(17, SidebarModel.getCurrentStat(4));
    }

    /**
     * An index one outside either end of the five stats is reported as {@code 0} by every getter
     * rather than throwing. The check is the port's own: C indexes the arrays without one, and its
     * {@code prt_stat} ({@code [C] ui-display.c}) is only ever passed the five stat constants.
     *
     * <p>Function outOfRangeStatIndexReturnsZeroRatherThanThrowing coded before 270101, commented in
     * full on 270101, updated on 270101 to test both ends of all three arrays.
     */
    @Test
    void outOfRangeStatIndexReturnsZeroRatherThanThrowing() {
        assertEquals(0, SidebarModel.getCurrentStat(-1));
        assertEquals(0, SidebarModel.getCurrentStat(5));
        assertEquals(0, SidebarModel.getMaxStat(-1));
        assertEquals(0, SidebarModel.getMaxStat(5));
        assertEquals(0, SidebarModel.getUseStat(-1));
        assertEquals(0, SidebarModel.getUseStat(5));
    }

    /**
     * A setter given an out-of-range index logs an error and writes nothing, rather than throwing or
     * growing the array, so a real stat is left as it was. This tries the current-stat and
     * maximum-stat setters; {@link RedrawRouterTest} sends an index outside each end to all three.
     *
     * <p>Function outOfRangeStatIndexIsIgnoredBySetters coded before 270101, commented in full on
     * 270101.
     */
    @Test
    void outOfRangeStatIndexIsIgnoredBySetters() {
        SidebarModel.setCurrentStat(0, 10);

        SidebarModel.setCurrentStat(5, 99);
        SidebarModel.setMaxStat(-1, 99);

        assertEquals(10, SidebarModel.getCurrentStat(0), "an out-of-range write must not disturb a real stat");
    }

    /**
     * C's {@code stat_cur[]}, {@code stat_max[]} and {@code stat_use[]} each hold five slots, STR,
     * INT, WIS, DEX and CON in that order ({@code [C] list-stats.h}). All fifteen values are
     * separate.
     *
     * <p>Function everyStatSlotOfEveryArrayIsSeparate coded on 270101, commented in full on 270101.
     */
    @Test
    void everyStatSlotOfEveryArrayIsSeparate() {
        for (int index = 0; index < 5; index++) {
            SidebarModel.setCurrentStat(index, 10 + index);
            SidebarModel.setMaxStat(index, 20 + index);
            SidebarModel.setUseStat(index, 30 + index);
        }

        for (int index = 0; index < 5; index++) {
            assertEquals(10 + index, SidebarModel.getCurrentStat(index));
            assertEquals(20 + index, SidebarModel.getMaxStat(index));
            assertEquals(30 + index, SidebarModel.getUseStat(index));
        }
    }

    /**
     * Each monster-bar flag is a field of its own. C picks the bar's colour by testing the seven
     * timers one after another, each overriding the last, so two flags sharing a field would change
     * which colour wins.
     *
     * <p>Function eachMonsterFlagIsItsOwnField coded on 270101, commented in full on 270101.
     */
    @Test
    void eachMonsterFlagIsItsOwnField() {
        for (int flag = 0; flag < 10; flag++)
            setMonsterFlag(flag, false);

        for (int flag = 0; flag < 10; flag++) {
            setMonsterFlag(flag, true);

            boolean[] expected = new boolean[10];
            expected[flag] = true;
            assertArrayEquals(expected, monsterFlags(), "only flag " + flag + " was set");

            setMonsterFlag(flag, false);
        }
    }

    /**
     * A dead monster's hit points are below zero, which is what C's {@code mon->hp < 0} test reads,
     * so the sign is kept and the maximum is left alone.
     *
     * <p>Function monsterHitPointsKeepTheirSign coded on 270101, commented in full on 270101.
     */
    @Test
    void monsterHitPointsKeepTheirSign() {
        SidebarModel.setMonMaxHealth(30);
        SidebarModel.setMonHealth(-1);

        assertEquals(-1, SidebarModel.getMonHealth());
        assertEquals(30, SidebarModel.getMonMaxHealth());
    }

    /**
     * The speed row's four values and the dungeon level are five separate fields. The energy
     * figures are C's {@code extract_energy[120]} and {@code extract_energy[110]}.
     *
     * <p>Function speedAndDepthFiguresAreSeparate coded on 270101, commented in full on 270101.
     */
    @Test
    void speedAndDepthFiguresAreSeparate() {
        SidebarModel.setPlayerSpeed(120);
        SidebarModel.setPlayerEffectiveSpeed(true);
        SidebarModel.setEnergy(20);
        SidebarModel.setEnergyNormal(10);
        SidebarModel.setPlayerDepth(127);

        assertEquals(120, SidebarModel.getPlayerSpeed());
        assertEquals(true, SidebarModel.getPlayerEffectiveSpeed());
        assertEquals(20, SidebarModel.getEnergy());
        assertEquals(10, SidebarModel.getEnergyNormal());
        assertEquals(127, SidebarModel.getPlayerDepth());
    }

    /**
     * C holds {@code exp} and {@code max_exp} as 32-bit figures and compares them to tell whether
     * experience has been drained. Both, and the figure the row prints, are kept whole and apart.
     *
     * <p>Function experienceFiguresAreSeparate coded on 270101, commented in full on 270101.
     */
    @Test
    void experienceFiguresAreSeparate() {
        SidebarModel.setExperience(99_999_998L);
        SidebarModel.setMaxXp(Integer.MAX_VALUE);
        SidebarModel.setXpToLevel(10L);

        assertEquals(99_999_998L, SidebarModel.getExperience());
        assertEquals(Integer.MAX_VALUE, SidebarModel.getMaxXp());
        assertEquals(10L, SidebarModel.getXpToLevel());
    }

    /**
     * The warning option, the has-spells flag and the first-spell level are three separate fields.
     *
     * <p>Function hpAndSpRowSettingsAreSeparate coded on 270101, commented in full on 270101.
     */
    @Test
    void hpAndSpRowSettingsAreSeparate() {
        SidebarModel.setPlayerOptHPWarn(9);
        SidebarModel.setMagic(true);
        SidebarModel.setFirstSpell(5);

        assertEquals(9, SidebarModel.getPlayerOptHPWarn());
        assertEquals(true, SidebarModel.hasMagic());
        assertEquals(5, SidebarModel.getFirstSpell());

        SidebarModel.setMagic(false);
        assertEquals(false, SidebarModel.hasMagic());
        assertEquals(5, SidebarModel.getFirstSpell());
    }
}
