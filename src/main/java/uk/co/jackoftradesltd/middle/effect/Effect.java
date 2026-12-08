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

import org.jetbrains.annotations.Contract;
import uk.co.jackoftradesltd.middle.cave.enums.DirectionEnum;
import uk.co.jackoftradesltd.middle.enums.EffectBaseType;
import uk.co.jackoftradesltd.middle.enums.EffectEnum;
import uk.co.jackoftradesltd.middle.game.event.projection.Source;
import uk.co.jackoftradesltd.middle.game.gameengine.Command;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.ItemObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One configured effect instance — the runtime pairing of an {@link EffectEnum}
 * with the concrete parameters it needs: dice for its magnitude, a sub-type
 * payload ({@link EffectSubTypeWrapper}), radius, target offset and any
 * {@link Expression}s that scale values at evaluation time. Effects are chained
 * to build spells, traps, activations, etc. This is the Java port of the C
 * original's {@code struct effect} ({@code object.h}), together with the utility functions that
 * read it in {@code effects.c}: {@code effect_valid}, {@code effect_aim}, {@code effect_info} and
 * {@code effect_desc}.
 *
 * <p>C chains effects through {@code ->next}; the port has no {@code next} field and holds effects
 * in a {@link List} owned by whatever uses them. {@code diceString} and {@code expression} are
 * port additions with no field in C's {@code struct effect}. C's {@code free_effect} is not
 * ported, as the garbage collector does that work.
 *
 * <p>Like C's {@code struct effect}, an effect carries no {@code time}. The {@code time:} line of
 * {@code object.txt} and {@code curse.txt} belongs to the object kind or curse object that owns
 * the effects, and is held there ({@code ObjectKind#getTime()}, or {@code getTime()} on the
 * curse's {@code ItemObject}). The port once hung it on the last effect of the block; that field
 * was removed on 261008.
 *
 * <p>Class Effect coded before 261001, commented in full on 261001, {@code time} field removed on
 * 261008, stale "timing" dropped from the summary on 261208.
 *
 * @author Rowan Crowther
 */
public class Effect {
    /**
     * Expressions that occur on the effect triggering. Each expression consists
     * of a char linked to the diceString, an {@link EffectBaseType} used to determine
     * which value is plugged into the equation to create the dice value, and
     * an operation, which is a string representation of a set of operator/operand
     * values used to calculate the exact value plugged into the dice value. A port addition; C's
     * {@code struct effect} has no such field. Mutable, so {@link #copy()} copies each one.
     *
     * <p>Field expression coded before 261001, commented in full on 261001.
     */
    private final List<Expression> expression;
    /**
     * This effect's type — which row of the effect table it uses. Anything other than
     * {@code EF_NONE} and {@code EF_MAX} counts as valid; see {@link #isValid()}. C's {@code index}.
     *
     * <p>Field index coded before 261001, commented in full on 261001.
     */
    private EffectEnum index;
    /**
     * The dice expression giving the effect's primary magnitude. C's {@code dice}, held there as a
     * {@code dice_t}.
     *
     * <p>Field dice coded before 261001, commented in full on 261001.
     */
    private Random dice;
    /**
     * The unparsed complex dice string linked with an expression (retained until expression is resolved).
     * A port addition; C's {@code struct effect} has no such field.
     *
     * <p>Field diceString coded before 261001, commented in full on 261001.
     */
    private String diceString;
    /**
     * Target vertical offset (for positioned effects). C's {@code y}, documented there as "Y
     * coordinate or distance".
     *
     * <p>Field y coded before 261001, commented in full on 261001.
     */
    private int y;
    /**
     * Target horizontal offset (for positioned effects). C's {@code x}, documented there as "X
     * coordinate or distance".
     *
     * <p>Field x coded before 261001, commented in full on 261001.
     */
    private int x;
    /**
     * The effect's sub-type category — whether the sub-type is a projection type, a timed effect
     * type, and so on. Paired with {@link #value}, which carries the payload. C stores both in the
     * single int {@code subtype}.
     *
     * <p>Field subType coded before 261001, commented in full on 261001.
     */
    private EffectSubTypeEnum subType;
    /**
     * The typed sub-type payload (its meaning depends on {@link #subType}). Mutable, so
     * {@link #copy()} copies it.
     *
     * <p>Field value coded before 261001, commented in full on 261001.
     */
    private EffectSubTypeWrapper value;
    /**
     * The effect's radius, as an int, for effects that have one. C's {@code radius}.
     *
     * <p>Field radius coded before 261001, commented in full on 261001.
     */
    private int radius;
    /**
     * A free-form extra parameter whose meaning depends on the effect, passed through to its
     * handler. C's {@code other}.
     *
     * <p>Field otherParameter coded before 261001, commented in full on 261001.
     */
    private int otherParameter;
    /**
     * The message displayed when the effect triggers; C's comment calls it the "message for death
     * or whatever". C's {@code msg}.
     *
     * <p>Field msg coded before 261001, commented in full on 261001.
     */
    private String msg;

    /**
     * Build a fully-specified effect from its parsed fields. Every argument is stored as given, with
     * no copying; use {@link #copy()} for an independent instance.
     *
     * <p>Constructor Effect coded before 261001, commented in full on 261001.
     *
     * @param index          the effect kind
     * @param dice           magnitude dice
     * @param diceString     unparsed complex dice string
     * @param y              target row offset
     * @param x              target column offset
     * @param subType        sub-type category
     * @param value          typed subtype payload
     * @param radius         radius int
     * @param otherParameter integer extra parameter
     * @param expression     value-scaling expressions
     * @param msg            String message on effect triggering
     */
    public Effect(EffectEnum index, Random dice, String diceString, int y, int x, EffectSubTypeEnum subType,
                  EffectSubTypeWrapper value, int radius, int otherParameter,
                  List<Expression> expression, String msg) {
        this.index = index;
        this.dice = dice;
        this.diceString = diceString;
        this.y = y;
        this.x = x;
        this.subType = subType;
        this.value = value;
        this.radius = radius;
        this.otherParameter = otherParameter;
        this.expression = expression;
        this.msg = msg;
    }

    /**
     * Build an empty effect for the effect assembler to fill in field by field. The expression list
     * is empty, the numbers are 0, and the {@code dice}, {@code index}, {@code subType},
     * {@code value}, {@code diceString} and {@code msg} are null.
     *
     * <p>{@code index} is null rather than {@code EF_NONE}, but {@link #isValid()} treats a null
     * index as invalid, so a fresh effect answers like C's zeroed {@code struct effect} (index 0,
     * {@code EF_NONE}): {@code isValid} is false, {@code getInfo} and {@code getDescription} return
     * null and {@code isAim} is false, until {@link #setIndex(EffectEnum)} is called.
     * {@code value} stays null for an {@code effect:} line with no sub-type; see {@link #copy()}.
     *
     * <p>Constructor Effect() coded before 261208, commented in full on 261208.
     */
    public Effect() {
        this.index = null;
        this.dice = null;
        this.diceString = null;
        this.y = 0;
        this.x = 0;
        this.subType = null;
        this.value = null;
        this.radius = 0;
        this.otherParameter = 0;
        this.expression = new ArrayList<>();
        this.msg = null;
    }
    
    /**
     * Determines whether this Effect has a valid Effect index. Port of {@code effect_valid} in
     * {@code effects.c}, which tests {@code index > EF_NONE && index < EF_MAX}; the enum comparison
     * here is equivalent. C's leading NULL check has no counterpart because a Java instance is never
     * null.
     *
     * <p>A null {@code index}, as on an effect built with the no-argument constructor before
     * {@link #setIndex(EffectEnum)} is called, is invalid. C reaches the same answer, as its zeroed
     * {@code struct effect} has index 0, which is {@code EF_NONE}.
     *
     * <p>Function isValid coded before 261001, commented in full on 261001, null index made invalid on
     * 261208.
     *
     * @return true if the index is set and is not EF_NONE or EF_MAX, false otherwise
     */
    @Contract(pure = true)
    public boolean isValid() {
        return index != null && index != EffectEnum.EF_NONE && index != EffectEnum.EF_MAX;
    }


    /**
     * Determines whether this effect, or any effect after it in the list, must be aimed. Port of
     * {@code effect_aim} in {@code effects.c}, which starts at the effect it is handed and walks
     * {@code ->next} to the end of the chain.
     *
     * <p>Here the chain is the {@code effects} list and the start is this effect's position in it,
     * found by identity: this effect is tested first, then each later one. An effect that is not
     * valid returns false at once, without looking further along the list, as in C. An effect that
     * is not in the list also returns false, a case C cannot express. Invalid effects later in the
     * list are skipped; C reads their table row instead, but the {@code EF_NONE} and {@code EF_MAX}
     * rows are both unaimed, so the answer is the same.
     *
     * <p>Function isAim coded on 261001, commented in full on 261001.
     *
     * @param effects the list this effect belongs to
     * @return True if this effect or a later one in {@code effects} is aimed, false otherwise
     */
    @Contract(pure = true)
    public boolean isAim(List<Effect> effects) {
        int effIndex;
        boolean found = false;
        
        for (effIndex = 0; effIndex < effects.size(); effIndex++) {
            // Identity, not equals(): C starts the walk at this node, and two effects with the same
            // contents are still two nodes. equals() here would start at the first equal effect.
            if (effects.get(effIndex) == this) {
                found = true;
                break;
            }
        }
        
        if (!found || !isValid()) return false;

        for (int idx = effIndex; idx < effects.size(); idx++) {
            if (effects.get(idx).isValid() && (effects.get(idx).index.getAim())) return true;
        }

        return false;
    }

    /**
     * Get the information label for this effect, the short word ({@code "dam"}, {@code "heal"},
     * {@code "dur"}) that spell tips print beside the rolled value. Port of {@code effect_info} in
     * {@code effects.c}: null for an invalid effect, otherwise the label from the effect table row.
     *
     * <p>That row's label is itself null for 85 of the 112 real effects ({@code EF_RANDOM} and
     * {@code EF_NOURISH} among them), as the info column of {@code list-effects.h} is {@code NULL}
     * there. {@code player-spell.c} returns early on that null, so it is passed through here rather
     * than turned into an empty string. A caller therefore cannot tell an invalid effect from a valid
     * one with no label by this method alone; {@link #isValid()} separates them.
     *
     * <p>Function getInfo coded before 261001, commented in full on 261208 (first commented 261001).
     *
     * @return the information label for this, or null if the effect is invalid or its table row has
     * no label
     */
    @Contract(pure = true)
    public String getInfo() {
        if (!isValid())
            return null;

        return index.getInfoLabel();
    }

    /**
     * Get the description template for this effect, a format string such as
     * {@code "casts a bolt of %s dealing %s damage"} that the effect-description code fills in. Port
     * of {@code effect_desc} in {@code effects.c}: null for an invalid effect, otherwise the
     * description from the effect table row.
     *
     * <p>Every real row of {@code list-effects.h} has a description, so a valid effect never answers
     * null here; the text is Oxford-spelled ({@code "armour"}) where C's is US.
     *
     * <p>Function getDescription coded before 261001, commented in full on 261208 (first commented
     * 261001).
     *
     * @return the description template for this effect, or null if the effect is invalid
     */
    @Contract(pure = true)
    public String getDescription() {
        if (!isValid()) return null;

        return index.getDescription();
    }

    /**
     * Returns an independent copy of this effect.
     *
     * <p>Deep-copied because their contents are mutable: the expression list (each
     * {@link Expression} copied in turn), the magnitude dice and the sub-type payload. Everything
     * else is a primitive, an immutable {@link String} or an enum constant and goes through the
     * constructor unchanged.
     *
     * <p>Note that {@code index} is shared rather than copied. It identifies which effect this is,
     * and two copies of the same effect are meant to point at the same one.
     *
     * <p><b>Not chained.</b> C's {@code effect} is a linked list and its copy walks {@code ->next};
     * the port holds effects in a {@link java.util.List} owned by the object, so a copy here is one
     * effect and the caller copies the list.
     *
     * <p><b>No sub-type.</b> An effect with no sub-type has a null {@code value}: the no-argument
     * constructor leaves it null, and an {@code effect:} line with no second field never sets it.
     * The copy then holds a fresh {@code EST_NONE} wrapper instead of null, so a copy of such an
     * effect is not {@link #equals(Object)} to its source.
     *
     * <p>Function copy coded before 261001, commented in full on 261001 (first commented 260827),
     * time dice dropped from the copy on 261008, null sub-type payload documented on 261208.
     *
     * @return a new effect that shares no mutable state with this one
     */
    public Effect copy() {
        List<Expression> exprList = new ArrayList<>();
        
        for (Expression expr : expression) {
            exprList.add(expr.copy());
        }
        
        Random newDice = this.dice == null ? null : this.dice.copy();

        EffectSubTypeWrapper newWrapper;
        if (this.value != null)
            newWrapper = this.value.copy();
        else
            newWrapper = new EffectSubTypeWrapper(EffectSubTypeEnum.EST_NONE);

        return new Effect(this.index, newDice, this.diceString, this.y, this.x,
                this.subType, newWrapper, this.radius, this.otherParameter,
                exprList, this.msg);
    }

    /**
     * Stub for {@code effect_do} in {@code effects.c}, which runs an effect chain. Does nothing and
     * always returns false until it is ported, which the TODO below places in Chapter 6. Nothing
     * has been compared against C here.
     *
     * <p>Function effectDo coded on 261001 as a stub, commented in full on 261001.
     *
     * @param origin       who or what the effect comes from
     * @param object       the object that carries the effect, if any
     * @param identifiable whether using the effect can identify the object
     * @param aware        whether the player is already aware of the object's flavour
     * @param direction    the direction chosen for an aimed effect
     * @param beamChance   the chance that a bolt becomes a beam
     * @param boost        the percentage boost applied to the effect
     * @param cmd          the command that triggered the effect
     * @return always false while this is a stub
     */
    public boolean effectDo(Source origin, ItemObject object, boolean identifiable, boolean aware,
                            DirectionEnum direction, int beamChance, int boost, Command cmd) {
        // STUB function: TODO: Implement as part of Chapter 6
        return false;
    }

    /**
     * Tests two effects for value equality: all eleven fields must match. The expression list, the dice and
     * the sub-type payload compare by their own {@code equals}, so two effects read from separate loads of
     * a data file compare equal.
     *
     * <p>Java-only. C holds an effect as a node in a chain and compares nodes by pointer, as
     * {@code object_effect_is_known} in {@code obj-knowledge.c} does. Code that mirrors a pointer comparison
     * must therefore not use this method: {@code ItemObject.effectIsKnown} and {@link #isAim(List)} compare
     * with {@code ==} on purpose.
     *
     * <p>Function equals coded on 261203, commented in full on 261203.
     *
     * @param o the object to compare against
     * @return true if {@code o} is an {@code Effect} whose eleven fields all match this one's
     */
    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Effect effect)) return false;
        return y == effect.y 
                && x == effect.x
                && radius == effect.radius
                && otherParameter == effect.otherParameter 
                && Objects.equals(expression, effect.expression) 
                && index == effect.index 
                && Objects.equals(dice, effect.dice)
                && Objects.equals(diceString, effect.diceString) 
                && subType == effect.subType 
                && Objects.equals(value, effect.value) 
                && Objects.equals(msg, effect.msg);
    }

    /**
     * Hash code over the same eleven fields as {@link #equals(Object)}, so equal effects always hash alike.
     * The effect type and the sub-type hash through enum constants, whose hash codes are identity hashes, so
     * the value is stable within a run but not from one run to the next; nothing should store it.
     *
     * <p>Function hashCode coded on 261203, commented in full on 261203.
     *
     * @return this effect's hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(expression, index, dice, diceString, y, x, subType, value, radius, otherParameter, msg);
    }

    /**
     * Get the dice giving the effect's primary magnitude. This is the live field, not a copy. C's
     * {@code dice}.
     *
     * <p>Function getDice coded before 261208, commented in full on 261208.
     *
     * @return the magnitude dice
     */
    public Random getDice() {
        return dice;
    }

    /**
     * Get the unparsed complex dice string, the one that holds a {@code $} placeholder for an
     * {@link Expression}. It is null unless a dice line with a placeholder, or the constructor, set
     * one.
     *
     * <p>Function getDiceString coded before 261208, commented in full on 261208.
     *
     * @return the complex dice string, or null
     */
    public String getDiceString() {
        return diceString;
    }

    /**
     * Get the effect's expressions. This is the live list, not a copy, so changing it changes the
     * effect.
     *
     * <p>Function getExpression coded before 261208, commented in full on 261208.
     *
     * @return the expression list, empty if the effect has none
     */
    public List<Expression> getExpression() {
        return expression;
    }

    /**
     * Get the effect's type. C's {@code index}.
     *
     * <p>Function getIndex coded before 261208, commented in full on 261208.
     *
     * @return the effect type, or null on an effect built with the no-argument constructor that has
     * not had one set
     */
    public EffectEnum getIndex() {
        return index;
    }

    /**
     * Get the message shown when the effect triggers. C's {@code msg}.
     *
     * <p>Function getMsg coded before 261208, commented in full on 261208.
     *
     * @return the message, or null if there is none
     */
    public String getMsg() {
        return msg;
    }

    /**
     * Get the free-form extra parameter passed to the effect's handler. C's {@code other}.
     *
     * <p>Function getOtherParameter coded before 261208, commented in full on 261208.
     *
     * @return the extra parameter
     */
    public int getOtherParameter() {
        return otherParameter;
    }

    /**
     * Get the effect's radius. C's {@code radius}.
     *
     * <p>Function getRadius coded before 261208, commented in full on 261208.
     *
     * @return the radius, 0 if the effect has none
     */
    public int getRadius() {
        return radius;
    }

    /**
     * Get the effect's sub-type category. It pairs with {@link #getValue()}, which holds the payload.
     *
     * <p>Function getSubType coded before 261208, commented in full on 261208.
     *
     * @return the sub-type category, or null if none has been set
     */
    public EffectSubTypeEnum getSubType() {
        return subType;
    }

    /**
     * Get the sub-type payload. This is the live wrapper, not a copy.
     *
     * <p>Function getValue coded before 261208, commented in full on 261208.
     *
     * @return the payload, or null for an effect with no sub-type
     */
    public EffectSubTypeWrapper getValue() {
        return value;
    }

    /**
     * Get the effect's horizontal offset or distance. C's {@code x}.
     *
     * <p>Function getX coded before 261208, commented in full on 261208.
     *
     * @return the x value
     */
    public int getX() {
        return x;
    }

    /**
     * Get the effect's vertical offset or distance. C's {@code y}.
     *
     * <p>Function getY coded before 261208, commented in full on 261208.
     *
     * @return the y value
     */
    public int getY() {
        return y;
    }

    /**
     * Add an expression to the end of the effect's expression list. The expression is stored as
     * given, with no check and no copy.
     *
     * <p>Function addExpression coded before 261208, commented in full on 261208.
     *
     * @param expr the dice string and expression pair to add
     */
    public void addExpression(Expression expr) {
        expression.add(expr);
    }

    /**
     * Set the dice giving the effect's primary magnitude. The dice are stored as given, not copied.
     *
     * <p>Function setDice coded before 261208, commented in full on 261208.
     *
     * @param dice the new magnitude dice
     */
    public void setDice(Random dice) {
        this.dice = dice;
    }

    /**
     * Set the unparsed complex dice string. It is stored as given, with no check that it is a valid
     * dice string.
     *
     * <p>Function setDiceString coded before 261208, commented in full on 261208.
     *
     * @param diceString the new complex dice string, or null to clear it
     */
    public void setDiceString(String diceString) {
        this.diceString = diceString;
    }

    /**
     * Set the effect's type. It is stored as given, so {@code EF_NONE}, {@code EF_MAX} and null are
     * all accepted; {@link #isValid()} says whether the result counts as a real effect.
     *
     * <p>Function setIndex coded before 261208, commented in full on 261208.
     *
     * @param index the new effect type
     */
    public void setIndex(EffectEnum index) {
        this.index = index;
    }

    /**
     * Set the message shown when the effect triggers.
     *
     * <p>Function setMsg coded before 261208, commented in full on 261208.
     *
     * @param msg the new message, or null for none
     */
    public void setMsg(String msg) {
        this.msg = msg;
    }

    /**
     * Set the free-form extra parameter passed to the effect's handler.
     *
     * <p>Function setOtherParameter coded before 261208, commented in full on 261208.
     *
     * @param otherParameter the new extra parameter
     */
    public void setOtherParameter(int otherParameter) {
        this.otherParameter = otherParameter;
    }

    /**
     * Set the effect's radius.
     *
     * <p>Function setRadius coded before 261208, commented in full on 261208.
     *
     * @param radius the new radius
     */
    public void setRadius(int radius) {
        this.radius = radius;
    }

    /**
     * Set the effect's sub-type category. This does not touch the payload, so a caller that changes
     * the category must also call {@link #setValue(EffectSubTypeWrapper)}.
     *
     * <p>Function setSubType coded before 261208, commented in full on 261208.
     *
     * @param subType the new sub-type category
     */
    public void setSubType(EffectSubTypeEnum subType) {
        this.subType = subType;
    }

    /**
     * Set the sub-type payload. The wrapper is stored as given, not copied, and the category set by
     * {@link #setSubType(EffectSubTypeEnum)} is not changed to match it.
     *
     * <p>Function setValue coded before 261208, commented in full on 261208.
     *
     * @param value the new payload, or null for no sub-type
     */
    public void setValue(EffectSubTypeWrapper value) {
        this.value = value;
    }

    /**
     * Set the effect's horizontal offset or distance.
     *
     * <p>Function setX coded before 261208, commented in full on 261208.
     *
     * @param x the new x value
     */
    public void setX(int x) {
        this.x = x;
    }

    /**
     * Set the effect's vertical offset or distance.
     *
     * <p>Function setY coded before 261208, commented in full on 261208.
     *
     * @param y the new y value
     */
    public void setY(int y) {
        this.y = y;
    }

    /**
     * Remove every expression from the effect's expression list, leaving it empty. The effect
     * assembler calls this on each {@code dice:} line, so the expressions of an earlier dice line
     * are dropped before the new line is read and the {@code expr:} lines that follow it start from
     * an empty list. Java-only: C's {@code struct effect} has no expression list.
     *
     * <p>Function resetExpressions coded before 261208, commented in full on 261208.
     */
    public void resetExpressions() {
        this.expression.clear();
    }
}
