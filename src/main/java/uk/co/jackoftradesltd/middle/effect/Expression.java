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

package uk.co.jackoftradesltd.middle.effect;

import uk.co.jackoftradesltd.middle.enums.EffectBaseType;

import java.util.Objects;

/**
 * A named, game-state-driven scaling expression attached to an {@link Effect}.
 * It binds a single-letter placeholder used in the effect's dice string to a
 * base quantity ({@link EffectBaseType}) plus a chain of arithmetic operations,
 * so an effect's magnitude can scale with (say) player level or spell power at
 * evaluation time. This is the Java port of the C original's {@code expression}
 * ({@code src/datafile.c} / {@code src/parser.c} expression support).
 *
 * @author Rowan Crowther
 */
public class Expression {
    /**
     * The single-letter placeholder this expression substitutes for in the dice string.
     */
    private String codeLetter;
    /**
     * The base game quantity the expression starts from.
     */
    private EffectBaseType baseType;
    /**
     * The chain of arithmetic operations applied to the base value.
     */
    private String operations;
    /**
     * The dice string the evaluated expression feeds into.
     */
    private String diceString;

    /**
     * Build an expression binding a placeholder to a base value and operations.
     *
     * @param codeLetter the placeholder letter
     * @param baseType   the base quantity
     * @param operations the arithmetic operation chain
     */
    public Expression(String codeLetter, EffectBaseType baseType, String operations) {
        this.codeLetter = codeLetter;
        this.baseType = baseType;
        this.operations = operations;

    }

    /**
     * Set the dice string this expression applies to.
     *
     * @param diceString the dice expression string
     */
    public void setDiceString(String diceString) {
        this.diceString = diceString;
    }

    /**
     * Returns an independent copy of this expression - the port of the copying C does when it
     * duplicates an effect that carries one.
     *
     * <p>A shallow copy is enough, and is deliberate: every field is either a primitive or an
     * immutable {@link String}, so the copy and its source can be scaled, re-diced or discarded
     * without either reaching the other. That is not true of the mutable value types elsewhere in
     * the port, which is why this method does not follow the copy-each-member pattern they use.
     *
     * <p>The three constructor arguments carry the expression's identity; {@link #diceString} is
     * assigned afterwards because it is not a constructor parameter.
     *
     * <p>Function copy commented in full on 260827.
     *
     * @return a new expression equal to this one and sharing no mutable state with it
     */
    public Expression copy() {
        Expression copy = new Expression(this.codeLetter, this.baseType, this.operations);
        copy.diceString = this.diceString;
        return copy;
    }

    /**
     * Tests two expressions for equality: the placeholder letter, the base quantity, the operation chain
     * and the dice string must all match.
     *
     * <p>Java-only. The nearest C function is {@code expression_test_copy} in {@code z-expression.c}, which
     * checks that a deep copy matches its source in value and is a different object; only C's unit tests
     * call it. {@link #setDiceString(String)} changes the dice string, so an expression used as a hash key
     * must not be changed afterwards.
     *
     * <p>Function equals coded on 261203, commented in full on 261203.
     *
     * @param o the object to compare against
     * @return true if {@code o} is an {@code Expression} whose four fields all match this one's
     */
    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Expression that)) return false;
        return codeLetter.equals(that.codeLetter) && baseType == that.baseType && Objects.equals(operations, that.operations) && Objects.equals(diceString, that.diceString);
    }

    /**
     * Hash code over the same four fields as {@link #equals(Object)}, so equal expressions always hash
     * alike. The base quantity hashes through an enum constant, whose hash code is an identity hash, so the
     * value is stable within a run but not from one run to the next; nothing should store it.
     *
     * <p>Function hashCode coded on 261203, commented in full on 261203.
     *
     * @return this expression's hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(codeLetter, baseType, operations, diceString);
    }
}