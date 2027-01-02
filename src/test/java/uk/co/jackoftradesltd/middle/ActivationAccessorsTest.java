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

package uk.co.jackoftradesltd.middle;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.middle.effect.Effect;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the no-argument {@link Activation} constructor and the plain getters and setters.
 *
 * <p>The defaults are read off C's {@code parse_act_name} in {@code obj-init.c}, which makes the
 * record with {@code mem_zalloc}: a {@code NULL} name, message and description, and zero for the
 * index, level and power, with {@code aim} false. C's {@code NULL} effect chain is an empty list
 * here, a recorded difference. The setters and getters have no C counterpart, so those tests pin
 * the contract in their Javadoc: a value set is the value read back, stored as given.
 *
 * <p>Class ActivationAccessorsTest coded on 261208, commented in full on 261208, updated on 270102
 * for the {@code null} name, {@code null} effect list and negative power, and to grow the list that
 * {@code getEffects} hands out.
 *
 * @author Rowan Crowther
 */
class ActivationAccessorsTest {

    @Test
    @DisplayName("an empty activation holds what mem_zalloc gives C: null text, zero numbers, aim false")
    void noArgumentConstructorGivesCsZeroedRecord() {
        Activation a = new Activation();

        assertNull(a.getName());
        assertEquals(0, a.getIndex());
        assertFalse(a.isAim());
        assertEquals(0, a.getLevel());
        assertEquals(0, a.getPower());
        assertNull(a.getMessage());
        assertNull(a.getDesc());
    }

    @Test
    @DisplayName("an empty activation holds an empty effect list where C holds a NULL chain")
    void noArgumentConstructorGivesAnEmptyEffectList() {
        Activation a = new Activation();

        assertNotNull(a.getEffects());
        assertTrue(a.getEffects().isEmpty());
    }

    @Test
    @DisplayName("two empty activations do not share an effect list")
    void noArgumentConstructorGivesEachActivationItsOwnList() {
        Activation first = new Activation();
        Activation second = new Activation();

        assertNotSame(first.getEffects(), second.getEffects());
    }

    @Test
    @DisplayName("every setter's value is read back by its getter")
    void aValueSetIsTheValueRead() {
        Activation a = new Activation();
        List<Effect> effects = new ArrayList<>();

        a.setName("TEST");
        a.setIndex(9);
        a.setAim(true);
        a.setLevel(30);
        a.setPower(80);
        a.setEffects(effects);
        a.setMessage("It glows.");
        a.setDesc("glows");

        assertEquals("TEST", a.getName());
        assertEquals(9, a.getIndex());
        assertTrue(a.isAim());
        assertEquals(30, a.getLevel());
        assertEquals(80, a.getPower());
        assertSame(effects, a.getEffects());
        assertEquals("It glows.", a.getMessage());
        assertEquals("glows", a.getDesc());
    }

    @Test
    @DisplayName("the setters store as given: a negative level, a name with blanks, null text")
    void settersStoreAsGiven() {
        Activation a = new Activation("OLD", 0, true, 5, 5, new ArrayList<>(), "old", "old");

        a.setLevel(-7);
        a.setName("  Mixed Case  ");
        a.setMessage(null);
        a.setDesc(null);
        a.setAim(false);

        assertEquals(-7, a.getLevel());
        assertEquals("  Mixed Case  ", a.getName());
        assertNull(a.getMessage());
        assertNull(a.getDesc());
        assertFalse(a.isAim());
    }

    @Test
    @DisplayName("getEffects hands out the list itself, so adding to it changes the activation")
    void getEffectsReturnsTheListItself() {
        Activation a = new Activation();
        Effect added = new Effect();

        a.getEffects().add(added);

        assertEquals(1, a.getEffects().size());
        assertSame(added, a.getEffects().getFirst());
    }

    @Test
    @DisplayName("setName stores null as given")
    void setNameAcceptsNull() {
        Activation a = new Activation();
        a.setName("OLD");

        a.setName(null);

        assertNull(a.getName());
    }

    @Test
    @DisplayName("setPower stores a negative number as given: the assembler refuses it, not the setter")
    void setPowerStoresANegativeNumber() {
        Activation a = new Activation();

        a.setPower(-1);

        assertEquals(-1, a.getPower());
    }

    @Test
    @DisplayName("setEffects stores null as given, and copy then throws NullPointerException")
    void setEffectsStoresNullAndCopyThenThrows() {
        Activation a = new Activation();

        a.setEffects(null);

        assertNull(a.getEffects());
        assertThrows(NullPointerException.class, a::copy);
    }
}
