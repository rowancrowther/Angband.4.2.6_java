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
import uk.co.jackoftradesltd.channel.messages.data.EventDataInt;
import uk.co.jackoftradesltd.channel.messages.data.EventDataPlayerSpeed;
import uk.co.jackoftradesltd.frontend.screen.Term;
import uk.co.jackoftradesltd.frontend.screen.grid.CellGrid;
import uk.co.jackoftradesltd.frontend.screen.grid.Screen;
import uk.co.jackoftradesltd.frontend.ui.RedrawRouter;
import uk.co.jackoftradesltd.frontend.ui.SidebarModel;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link HandlersHolder}'s {@code prtSpeed} and the {@link RedrawRouter#setPlayerSpeed} payload that
 * feeds it, checked against C's originals ({@code [C] ui-display.c}, functions {@code prt_speed}
 * and {@code prt_speed_aux}). The model is written only through {@link RedrawRouter}, the way the
 * running game writes it.
 *
 * <p>Expected values are worked from the C source: 110 draws nothing; above it "Fast" in light
 * green, below it "Slow" in light umber; the offset form {@code "%s (%+d)"}; the multiplier form
 * {@code 10 * extract_energy[i] / extract_energy[110]} split into whole and tenths in {@code int}
 * arithmetic, with the table values read from {@code [C] game-world.c}; and the field padded to
 * eleven columns by {@code "%-11s"}.
 *
 * <p>Class SpeedRowTest coded on 260929, commented in full on 260929, updated on 261227 when the
 * payload stopped carrying the energy figures.
 *
 * @author Rowan Crowther
 */
class SpeedRowTest {

    private static final int WIDTH = 80;
    private static final int HEIGHT = 24;
    private static final int ROW = 5;

    private CellGrid grid;
    private Term savedTerm;

    private static Field termField() throws Exception {
        Field field = HandlersHolder.class.getDeclaredField("term");
        field.setAccessible(true);
        return field;
    }

    private static void prtSpeed(int row, int col) throws Exception {
        Method method = HandlersHolder.class.getDeclaredMethod("prtSpeed", int.class, int.class);
        method.setAccessible(true);
        method.invoke(null, row, col);
    }

    /**
     * Sends the payload the core would, then draws the row at column 0.
     */
    private void draw(int speed, boolean effective) throws Exception {
        RedrawRouter.setPlayerSpeed(new EventDataPlayerSpeed(speed, effective));
        prtSpeed(ROW, 0);
    }

    /**
     * The eleven cells of the field, as text.
     */
    private String field() {
        StringBuilder sb = new StringBuilder();
        for (int col = 0; col < 11; col++) {
            sb.appendCodePoint(grid.get(ROW, col).getCharacter());
        }
        return sb.toString();
    }

    private ColourEnum colourAt(int col) {
        return grid.get(ROW, col).getAttributeColour();
    }

    @BeforeEach
    void buildTerm() throws Exception {
        grid = new CellGrid(HEIGHT, WIDTH);
        Term term = new Term();
        term.termInit(WIDTH, HEIGHT, 1024, null, new Screen(grid, new ArrayList<>()));
        savedTerm = (Term) termField().get(null);
        termField().set(null, term);
    }

    @AfterEach
    void restore() throws Exception {
        termField().set(null, savedTerm);
        RedrawRouter.setPlayerSpeed(new EventDataPlayerSpeed(0, false));
    }

    /**
     * Normal speed prints nothing: the whole field is blanks.
     */
    @Test
    void normalSpeedBlanksTheField() throws Exception {
        draw(110, false);

        assertEquals("           ", field());
    }

    /**
     * A shorter string must wipe a longer one drawn before it.
     */
    @Test
    void returningToNormalSpeedWipesThePreviousText() throws Exception {
        draw(199, false);
        draw(110, false);

        assertEquals("           ", field());
    }

    /**
     * {@code "%s (%+d)"} with the offset from 110, padded to eleven.
     */
    @Test
    void offsetFormFast() throws Exception {
        draw(120, false);

        assertEquals("Fast (+10) ", field());
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, colourAt(0));
    }

    @Test
    void offsetFormSlow() throws Exception {
        draw(100, false);

        assertEquals("Slow (-10) ", field());
        assertEquals(ColourEnum.COLOUR_LIGHT_UMBER, colourAt(0));
    }

    /**
     * Either side of 110 flips the type and the sign.
     */
    @Test
    void oneStepEitherSideOfNormal() throws Exception {
        draw(111, false);
        assertEquals("Fast (+1)  ", field());

        draw(109, false);
        assertEquals("Slow (-1)  ", field());
    }

    /**
     * The table's ends: 0 gives the longest text C can print, 199 the largest offset.
     */
    @Test
    void extremesOfTheSpeedRange() throws Exception {
        draw(0, false);
        assertEquals("Slow (-110)", field());

        draw(199, false);
        assertEquals("Fast (+89) ", field());
    }

    /**
     * {@code extract_energy[]} values from game-world.c: 20, 5, 38 against 10.
     */
    @Test
    void multiplierForm() throws Exception {
        draw(120, true);
        assertEquals("Fast (2.0x)", field());
        assertEquals(ColourEnum.COLOUR_LIGHT_GREEN, colourAt(0));

        draw(100, true);
        assertEquals("Slow (0.5x)", field());
        assertEquals(ColourEnum.COLOUR_LIGHT_UMBER, colourAt(0));

        draw(140, true);
        assertEquals("Fast (3.8x)", field());
    }

    /**
     * At normal speed the option makes no difference: still blank.
     */
    @Test
    void normalSpeedWithEffectiveOptionIsBlank() throws Exception {
        draw(110, true);

        assertEquals("           ", field());
    }

    /**
     * The router writes the payload's speed and option into the model, and beside them the two
     * energies C reads from {@code extract_energy[]} ({@code [C] game-world.c}): 33 at speed 133
     * and 10 at 110.
     *
     * <p>Function routerWritesTheSpeedTheOptionAndBothEnergies coded on 260929, commented in full
     * on 261227, renamed from {@code routerWritesAllFourParts} on 261227.
     */
    @Test
    void routerWritesTheSpeedTheOptionAndBothEnergies() {
        RedrawRouter.setPlayerSpeed(new EventDataPlayerSpeed(133, true));

        assertEquals(133, SidebarModel.getPlayerSpeed());
        assertEquals(true, SidebarModel.getPlayerEffectiveSpeed());
        assertEquals(33, SidebarModel.getEnergy());
        assertEquals(10, SidebarModel.getEnergyNormal());
    }

    /**
     * The energy looked up for each payload speed is the entry C's {@code extract_energy[]}
     * ({@code [C] game-world.c}) holds there, at both ends of the table and either side of normal,
     * and the divisor stays at entry 110. The option is off, and the figures are written all the
     * same.
     *
     * <p>Function routerLooksUpTheEnergyAcrossTheTable coded on 261227, commented in full on 261227.
     */
    @Test
    void routerLooksUpTheEnergyAcrossTheTable() {
        int[][] speedAndEnergy = {{0, 1}, {109, 9}, {110, 10}, {111, 11}, {199, 49}};

        for (int[] row : speedAndEnergy) {
            RedrawRouter.setPlayerSpeed(new EventDataPlayerSpeed(row[0], false));

            assertEquals(row[0], SidebarModel.getPlayerSpeed());
            assertEquals(row[1], SidebarModel.getEnergy(), "speed " + row[0]);
            assertEquals(10, SidebarModel.getEnergyNormal(), "speed " + row[0]);
        }
    }

    /**
     * A payload of another shape is ignored, as with the other routing methods.
     */
    @Test
    void routerIgnoresOtherPayloads() {
        RedrawRouter.setPlayerSpeed(new EventDataPlayerSpeed(133, true));
        RedrawRouter.setPlayerSpeed(new EventDataInt(5));

        assertEquals(133, SidebarModel.getPlayerSpeed());
    }

    /**
     * The speed row is registered at priority 13 against EVENT_PLAYERSPEED, second from last as C's table has it (prt_depth follows).
     */
    @Test
    void registeredAtPriority13() throws Exception {
        Field f = HandlersHolder.class.getDeclaredField("sideHandlers");
        f.setAccessible(true);
        java.util.List<?> list = (java.util.List<?>) f.get(null);
        SideHandler speed = (SideHandler) list.get(list.size() - 2);
        assertEquals(13, speed.getPriority());
        assertEquals(GameEventType.EVENT_PLAYERSPEED, speed.getType());
        assertEquals(22, list.size());
    }
}
