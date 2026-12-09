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
 * evaluation time. This is the Java port of the C original's {@code expression_t}
 * ({@code z-expression.c} and {@code z-expression.h}), joined to the variable name that C keeps in
 * the dice's expression slot rather than in {@code expression_t}: {@code dice_bind_expression}
 * ({@code z-dice.c}) binds a name to an expression, and here the letter is held on the expression
 * itself.
 *
 * <p>Two other differences from C. The base is an {@link EffectBaseType} constant where C keeps a
 * base-value function pointer. The operations are kept as raw text where C parses them into an
 * operation array when the data file loads; that parse waits for the roll engine (accepted 261025).
 *
 * <p><b>What is ported.</b> The constructor stands in for the three calls each C {@code expr:}
 * parser makes in turn, as {@code parse_trap_expr} in {@code init.c} does: {@code expression_new},
 * {@code expression_set_base_value} and {@code expression_add_operations_string}. {@link #copy()} is
 * {@code expression_copy}, and {@link #equals(Object)} is the nearest thing to
 * {@code expression_test_copy}. {@code expression_free} has no counterpart, because the garbage
 * collector does its work. {@code expression_evaluate} is not in this class, and nothing in the port
 * parses or evaluates the operations yet.
 *
 * <p>An expression is immutable: every field is final and is fixed by the constructor.
 *
 * <p>Class Expression coded before 261209, commented in full on 261209.
 *
 * @author Rowan Crowther
 */
public class Expression {
    /**
     * The placeholder this expression substitutes for in the dice string. In C this is the name
     * {@code dice_bind_expression} ({@code z-dice.c}) matches against the dice's {@code $} variables
     * with {@code my_stricmp}, so C ignores case there. It is kept here exactly as given and compared
     * exactly by {@link #equals(Object)}.
     *
     * <p>It is one character in practice: shipped data binds only B, D, M and S, and
     * {@code EffectAssembler} refuses a name of any other length (accepted 261209). This class checks
     * nothing, so a null or longer name can be stored.
     *
     * <p>Field codeLetter coded before 261209, commented in full on 261209.
     */
    private final String codeLetter;
    /**
     * The base game quantity the expression starts from. C keeps a {@code base_value} function pointer,
     * which {@code effect_value_base_by_name} ({@code effects.c}) picks by name. A name that finds no
     * function leaves C a {@code NULL} pointer, and {@code expression_evaluate} then starts from zero.
     * Both assemblers store {@link EffectBaseType#EFB_NONE} for that case, and for the
     * {@link EffectBaseType#EFB_MAX} sentinel, so whatever evaluates this expression must read
     * {@code EFB_NONE} as a base of zero.
     *
     * <p>Field baseType coded before 261209, commented in full on 261209.
     */
    private final EffectBaseType baseType;
    /**
     * The chain of arithmetic operations applied to the base value, as the raw text of the
     * {@code expr:} line, for example {@code "* 2"} or {@code "+ 1 2 n"}. C parses that text with
     * {@code expression_add_operations_string} into at most 50 operator and operand pairs when the file
     * loads: prefix notation, separated by blanks, each operand within 16 bits, and {@code ""} an
     * identity with no operations. It refuses a bad string there. Here nothing is parsed or checked
     * (accepted 261025, see the class comment) and the text is kept exactly, so an empty string is a
     * legal value.
     *
     * <p>Field operations coded before 261209, commented in full on 261209.
     */
    private final String operations;

    /**
     * Build an expression binding a placeholder to a base value and operations. It stands in for the
     * three calls C makes on each {@code expr:} line: {@code expression_new},
     * {@code expression_set_base_value} with the function {@code effect_value_base_by_name} returned,
     * and {@code expression_add_operations_string}.
     *
     * <p>The three values are stored as given and nothing is checked. C's
     * {@code expression_add_operations_string} would refuse a bad operation string at this point (and a
     * {@code NULL} one, which {@code parser_getstr} cannot supply for a required field); that check
     * waits with the parse of the operations (see the class comment).
     *
     * <p>Constructor Expression coded before 261209, commented in full on 261209.
     *
     * @param codeLetter the placeholder letter
     * @param baseType   the base quantity; {@link EffectBaseType#EFB_NONE} stands for C's {@code NULL} base
     * @param operations the arithmetic operation chain, as raw text
     */
    public Expression(String codeLetter, EffectBaseType baseType, String operations) {
        this.codeLetter = codeLetter;
        this.baseType = baseType;
        this.operations = operations;

    }

    /**
     * Returns an independent copy of this expression, the port of {@code expression_copy}
     * ({@code z-expression.c}). The game calls it from one place, {@code dice_bind_expression}
     * ({@code z-dice.c}), which copies the expression when an {@code expr:} line binds it to a dice
     * variable, so that each parse function can free its own; only C's unit test,
     * {@code tests/z-expression/expression.c}, calls it elsewhere. Here {@link Effect#copy()} calls it
     * for each expression when it copies an effect.
     *
     * <p>C's copy shares the {@code base_value} function pointer and gives the copy its own array of
     * operations, with the same operation count and allocation size; it returns {@code NULL} if an
     * allocation fails, which has no counterpart here.
     *
     * <p>A shallow copy is enough, and is deliberate: every field is final and is an immutable
     * {@link String} or an enum constant, so nothing done to the copy or its source can reach the
     * other. That is not true of the mutable value types elsewhere in the port, which is why this
     * method does not follow the copy-each-member pattern they use.
     *
     * <p>Function copy coded before 261209, commented in full on 261209 (first commented 260827).
     *
     * @return a new expression equal to this one and sharing no mutable state with it
     */
    public Expression copy() {
        return new Expression(this.codeLetter, this.baseType, this.operations);
    }

    /**
     * Tests two expressions for equality: the placeholder letter, the base quantity and the operation
     * chain must all match. A null letter or operation chain equals only another null one, and a null
     * base quantity likewise; the constructor checks none of them.
     *
     * <p>Java-only. The nearest C function is {@code expression_test_copy} in {@code z-expression.c}, which
     * checks that a deep copy matches its source in value and is a different object; only C's unit tests
     * call it. A null argument gives false here, as C's test returns false for a {@code NULL} pointer.
     * C's test also requires the two to be different objects and compares the operations' allocation
     * size; neither has a counterpart in {@code equals}, and the tests pin distinctness with
     * {@code assertNotSame}.
     *
     * <p>The operation chain is compared as text, exactly. {@code "+ 1"} and {@code "+  1"} (two blanks)
     * are different here, though C splits on blanks with {@code strtok} and parses both to the same
     * operation, which is what its test compares. The comparison will have to follow the parsed form
     * once the operations are parsed.
     *
     * <p>Function equals coded on 261203, commented in full on 261209.
     *
     * @param o the object to compare against
     * @return true if {@code o} is an {@code Expression} whose three fields all match this one's
     */
    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Expression that)) return false;
        return Objects.equals(codeLetter, that.codeLetter) && baseType == that.baseType && Objects.equals(operations, that.operations);
    }

    /**
     * Hash code over the same three fields as {@link #equals(Object)}, so equal expressions always hash
     * alike. The base quantity hashes through an enum constant, whose hash code is an identity hash, so the
     * value is stable within a run but not from one run to the next; nothing should store it.
     *
     * <p>Function hashCode coded on 261203, commented in full on 261209.
     *
     * @return this expression's hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(codeLetter, baseType, operations);
    }
}