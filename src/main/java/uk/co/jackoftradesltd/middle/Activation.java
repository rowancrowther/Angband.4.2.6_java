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

import uk.co.jackoftradesltd.middle.effect.Effect;

import java.util.ArrayList;
import java.util.List;

/**
 * A named, reusable activation (as loaded from {@code activation.txt}) — the
 * triggerable power shared by artifacts and some items, defined by the list of
 * {@link Effect}s it runs plus its level, power, aim requirement and flavour
 * messages. This is the Java port of the C original's {@code struct activation}
 * ({@code src/object.h}).
 *
 * <p>Each activation also carries its {@link #index}, its slot in the registry's activation list,
 * which C's {@code finish_parse_act} ({@code obj-init.c}) numbers once the whole file is read and
 * the savefile code ({@code save.c}, {@code load.c}) writes and reads back to identify an
 * activation. {@code ActivationAssembler} numbers it through {@link #setIndex(int)}, and
 * {@link #getIndex()} reads it back. Nothing in the port calls the getter yet, because the savefile
 * is not ported.
 *
 * <p>Two C members are not fields here. {@code next}, the link that chains the records into a list,
 * is replaced by the registry's own {@link List} of activations; and {@code effect}, the head of a
 * linked chain of {@code struct effect}, is a {@link List} of {@link Effect}s in the same order. C's
 * "no effect" is a {@code NULL} head, which is an empty list here: the assembler always passes a
 * non-null list, and {@link #copy()} would throw on a {@code null} one.
 *
 * <p>C's activation file parser is the source of every field's value: {@code parse_act_name} starts
 * a record; {@code parse_act_aim}, {@code parse_act_level}, {@code parse_act_power},
 * {@code parse_act_msg} and {@code parse_act_desc} fill in the plain fields;
 * {@code parse_act_effect}, {@code parse_act_effect_yx}, {@code parse_act_dice} and
 * {@code parse_act_expr} build the effects; and {@code finish_parse_act} sets the index (all
 * {@code obj-init.c}). The port of that reading is {@code ActivationAssembler}; this class only holds
 * the result. Each field has one setter and one getter. The assembler calls most setters as their
 * line is read, but {@link #setEffects(List)} after the record's last line and
 * {@link #setIndex(int)} after the last record. Nothing in C changes a record after the file is
 * read, so the setters are for loading only.
 *
 * <p>Class Activation coded before 261013, commented in full on 261208, updated on 270102 for the
 * effect handlers, the index and when each setter is called.
 *
 * @author Rowan Crowther
 */
public class Activation {
    /**
     * The activation's name — C's {@code activation->name}, the {@code name:} line that starts the
     * record in {@code activation.txt} ({@code parse_act_name}, {@code obj-init.c}).
     *
     * <p>It is the key other data files use to refer to the activation: C's {@code findact}
     * ({@code obj-init.c}) finds an activation by an exact {@code streq} on this name. The 8-argument
     * constructor sets it, as does {@link #setName(String)}: {@code ActivationAssembler} builds the
     * activation with the no-argument constructor, which leaves it {@code null}, and sets the name
     * from the {@code name:} line. It is read through {@link #getName()}.
     *
     * <p>Field name coded before 261125, commented in full on 261208.
     */
    private String name;

    /**
     * Index of this activation in the global activation table — C's {@code activation->index}.
     *
     * <p>It is the activation's position in the registry's activation list, counting from 0 at the
     * head of the list, which holds the file's last record first. C counts from 1 for the same
     * records, because slot 0 of {@code activations[]} is a blank record the port does not keep (an
     * accepted deviation recorded in {@code ObjectRegistry}), so every Java index is C's minus one.
     * The 8-argument constructor takes whatever it is given. The no-argument constructor that
     * {@code ActivationAssembler} uses leaves it 0, and the assembler sets the real value with
     * {@link #setIndex(int)} once the list is complete. It is read through {@link #getIndex()}.
     *
     * <p>C's savefile code relies on counting from 1: {@code save.c} writes 0 for an object with no
     * activation, and {@code load.c} sets one only for a non-zero number. Here 0 is a real
     * activation, so a port of those two cannot write the index as it stands.
     *
     * <p>Field index coded before 261013, commented in full on 261013, updated on 270102 for the
     * savefile's use of 0.
     */
    private int index;

    /**
     * Whether using this activation requires aiming at a target — C's {@code activation->aim}.
     *
     * <p>C reads the {@code aim:} line as an unsigned number and stores {@code true} for any
     * non-zero value ({@code parse_act_aim}, {@code obj-init.c}). Nothing else in the C source
     * reads the stored value: whether an item needs a direction is decided from its effects
     * ({@code obj_needs_aim} in {@code obj-util.c} asks {@code effect_aim}), so this field is
     * carried for fidelity to the data file and has no reader in the port either: {@link #setAim(boolean)}
     * stores it and {@link #isAim()} reads it back, and nothing calls the getter. A leading
     * {@code -} on the data line is read as a sign, where C refuses it; that is an accepted
     * deviation recorded in {@code docs/Accepted_Deviations.md}, section Activation.
     *
     * <p>Field aim coded before 261125, commented in full on 261208.
     */
    private boolean aim;

    /**
     * The level associated with this activation — C's {@code activation->level}, read from the
     * {@code level:} line as a signed integer ({@code parse_act_level}, {@code obj-init.c}).
     *
     * <p>C uses it as the item level when the object has an activation but no artifact: the device
     * skill check in {@code cmd-obj.c} (activation use), the activation description in
     * {@code obj-info.c} and the object level in {@code obj-util.c}. The random artifact generator
     * in {@code obj-randart.c} also copies it into the artifact's own level. The port has no reader
     * yet: it is stored by {@link #setLevel(int)} and read back through {@link #getLevel()}, which
     * nothing calls.
     *
     * <p>Field level coded before 261125, commented in full on 261208, updated on 270102 for the
     * random artifact use.
     */
    private int level;

    /**
     * The activation's power rating — C's {@code activation->power}, read from the {@code power:}
     * line as an unsigned integer ({@code parse_act_power}, {@code obj-init.c}).
     *
     * <p>C adds it to the power of an object that carries the activation ({@code obj-power.c}) and
     * compares it against the inhibit limit when the random artifact generator looks for the
     * strongest effect ({@code obj-randart.c}). It is stored by {@link #setPower(int)} and read through
     * {@link #getPower()}.
     * A negative value is refused at load by {@code ActivationAssembler}.
     *
     * <p>Field power coded before 261125, commented in full on 261208.
     */
    private int power;

    /**
     * The effects this activation runs when used, in file order — C's {@code activation->effect}.
     *
     * <p>C builds a linked chain by appending each {@code effect:} line to the tail
     * ({@code parse_act_effect}, {@code obj-init.c}), so the first effect in the file runs first.
     * The port holds the same order in a {@link List}; an activation with no {@code effect:} line
     * (C's {@code NULL} chain) holds an empty list, never {@code null}. {@link Effect} is mutable,
     * so {@link #copy()} rebuilds the list instead of sharing it. It is read through
     * {@link #getEffects()}, which hands out the list itself, not a copy, and replaced as a whole through
     * {@link #setEffects(List)}.
     *
     * <p>Field effects coded before 261125, commented in full on 261208.
     */
    private List<Effect> effects;

    /**
     * The message shown when the activation is used — C's {@code activation->message}, the
     * {@code msg:} lines of the record.
     *
     * <p>C joins repeated {@code msg:} lines end to end with {@code string_append}
     * ({@code parse_act_msg}, {@code obj-init.c}) and leaves the pointer {@code NULL} when the
     * record has none; the port holds {@code null} in that case. C prints it when an activation is
     * used, unless the artifact has its own alternative message ({@code activation_message} in
     * {@code cmd-obj.c}). It is stored by {@link #setMessage(String)} and read through
     * {@link #getMessage()}; only {@code ActivationAssembler}
     * calls it so far, to append a repeated {@code msg:} line.
     *
     * <p>Field message coded before 261125, commented in full on 261208.
     */
    private String message;

    /**
     * Human-readable description of the activation — C's {@code activation->desc}, the
     * {@code desc:} lines of the record.
     *
     * <p>C joins repeated {@code desc:} lines with {@code string_append} ({@code parse_act_desc},
     * {@code obj-init.c}) and leaves the pointer {@code NULL} when the record has none; the port
     * holds {@code null} in that case. C's item information screen shows it after "When activated,
     * it " ({@code obj-info.c}), and falls back to a generated description when it is {@code NULL}.
     * It is stored by {@link #setDesc(String)} and read through {@link #getDesc()}; only {@code ActivationAssembler} calls it so far, to
     * append a repeated {@code desc:} line.
     *
     * <p>Field desc coded before 261125, commented in full on 261208.
     */
    private String desc;

    /**
     * Build an activation from its parsed data-file fields.
     *
     * <p>The constructor stores every argument as given: no range check, no null check and no
     * defensive copy, so the activation holds the caller's {@code effects} list itself. C's
     * equivalent is a {@code mem_zalloc} of the struct filled in by the {@code parse_act_*}
     * handlers one line at a time ({@code obj-init.c}), and {@code ActivationAssembler} works the
     * same way: it uses the no-argument constructor and the setters. This constructor takes every
     * field at once, for a caller that already has them all: {@link #copy()} and the tests.
     * {@link #copy()} passes the original's index through, and a caller that has no index yet
     * passes {@code 0} and sets the real one afterwards with {@link #setIndex(int)}.
     *
     * <p>Function Activation coded before 261125, commented in full on 261208, updated on 270102 to
     * say that the assembler does not use it.
     *
     * @param name    activation name; C's {@code name}
     * @param index   position in the registry's activation list; see {@link #index}
     * @param aim     whether it must be aimed; C's {@code aim}
     * @param level   associated level; C's {@code level}
     * @param power   power rating; C's {@code power}
     * @param effects the effects it runs, in file order, empty for none; must not be {@code null}
     *                if {@link #copy()} is to be used
     * @param message use message, or {@code null} for none; C's {@code message}
     * @param desc    description, or {@code null} for none; C's {@code desc}
     */
    public Activation(String name, int index, boolean aim, int level, int power, List<Effect> effects, String message, String desc) {
        this.name = name;
        this.index = index;
        this.aim = aim;
        this.level = level;
        this.power = power;
        this.effects = effects;
        this.message = message;
        this.desc = desc;
    }

    /**
     * Build an empty activation for the assembler to fill in, one directive at a time.
     *
     * <p>Every field takes the value C's {@code mem_zalloc} gives a new {@code struct activation}
     * in {@code parse_act_name} ({@code obj-init.c}): a {@code null} name, index 0, {@code aim}
     * false, level and power 0, and {@code null} message and description. The one difference is
     * the effects, which are an empty list here where C holds a {@code NULL} chain. A line that is
     * absent from the data file therefore leaves its field at that value, as C does when the
     * handler is never called.
     *
     * <p>Function Activation coded before 261208, commented in full on 261208.
     */
    public Activation() {
        this.name = null;
        this.index = 0;
        this.aim = false;
        this.level = 0;
        this.power = 0;
        this.effects = new ArrayList<>();
        this.message = null;
        this.desc = null;
    }

    /**
     * Getter for this activation's tag - its name.
     *
     * <p>C reads the name straight from {@code activation->name}; the lookup that matches a name
     * against the whole list is {@code findact} ({@code obj-init.c}), which is not part of this
     * class.
     *
     * <p>Function getName coded before 261125, commented in full on 261208, updated on 270102 for
     * the {@code null} return.
     *
     * @return the text of the {@code name:} line, or {@code null} for an activation built with the
     *         no-argument constructor and not yet named
     */
    public String getName() {
        return name;
    }

    /**
     * Returns an independent copy of this activation, effects included.
     *
     * <p>The effect list is rebuilt rather than shared: {@link Effect} is mutable, so handing the
     * same list to two activations would let a change to one show up on the other. Every other field
     * is a primitive or an immutable {@link String} and is simply passed through the constructor.
     *
     * <p>C has no function that copies a {@code struct activation}: an object, kind or ego holds a
     * pointer to the one record in the global {@code activations[]} table. The assemblers do the
     * same, putting the registry's own instance into a kind or an ego. It is {@code ObjectKind.copy}
     * and {@code EgoItem.copy} that call this method, so that the duplicate holds {@link Effect}s of
     * its own. The copy keeps the original's index, so it still names the same slot, but it is a
     * different instance: where C compares two activation pointers, a comparison of references
     * would not match a copy with its original.
     *
     * <p>{@link Effect#copy()} gives an effect with no sub-type wrapper an {@code EST_NONE} one, so
     * such an effect in the copy is not {@code equals} to its source. It stands for the same thing
     * as C's zero {@code subtype}. The method throws {@link NullPointerException} if the effect
     * list is {@code null}; an activation from the assembler never has one.
     *
     * <p>Function copy coded before 261125, commented in full on 261208, updated on 270102 for the
     * return value and for who shares the registry's instance.
     *
     * @return a new activation with the same name, index, aim, level, power, message and
     *         description, and a new list of copied effects; this class has no {@code equals} of
     *         its own, so {@code equals} between the two is false
     */
    public Activation copy() {
        List<Effect> copiedEffects = new ArrayList<>();

        for (Effect e : this.effects) {
            copiedEffects.add(e.copy());
        }

        return new Activation(this.name, this.index, this.aim, this.level,
                this.power, copiedEffects, this.message, this.desc);
    }

    /**
     * Getter for this activation's power rating, the amount it adds to the power of an object that
     * carries it.
     *
     * <p>Function getPower coded before 261125, commented in full on 261208.
     *
     * @return the power this activation adds to an object that carries it - C's
     * {@code activation->power}, read by {@code ItemObject.effectsPower}
     */
    public int getPower() {
        return power;
    }

    /**
     * Sets this activation's slot number — the port of the assignment
     * {@code activations[count].index = count} in C's {@code finish_parse_act}
     * ({@code obj-init.c}), which has no function of its own.
     *
     * <p>It is a separate step from construction because C numbers an activation only after the
     * whole file is read and the list is in its final order, so the number cannot be known when the
     * record is assembled. The value is stored as given, with no range check, as C stores it. The
     * caller counts in the list's own order from 0; see {@link #index} for how that differs from
     * C's count.
     *
     * <p>{@link #copy()} carries the index across, so a copy keeps its original's slot.
     *
     * <p>Function setIndex coded on 261013, commented in full on 261013.
     *
     * @param index the activation's position in the registry's activation list, from 0
     */
    public void setIndex(int index) {
        this.index = index;
    }

    /**
     * Sets whether this activation must be aimed — the store C's {@code parse_act_aim} makes
     * ({@code obj-init.c}).
     *
     * <p>The value is stored as given. Turning the {@code aim:} number into true or false is the
     * assembler's job; see {@link #aim}.
     *
     * <p>Function setAim coded before 261208, commented in full on 261208.
     *
     * @param aim true if using the activation needs a direction
     */
    public void setAim(boolean aim) {
        this.aim = aim;
    }

    /**
     * Sets the description — the store C's {@code parse_act_desc} makes ({@code obj-init.c}).
     *
     * <p>The value replaces the old one. Joining a repeated {@code desc:} line onto the first, as
     * {@code string_append} does, is done by the caller, which reads {@link #getDesc()} first.
     *
     * <p>Function setDesc coded before 261208, commented in full on 261208.
     *
     * @param desc the whole description, or {@code null} for none
     */
    public void setDesc(String desc) {
        this.desc = desc;
    }

    /**
     * Sets the effects this activation runs — the list C builds one {@code effect:} line at a time
     * in {@code parse_act_effect} ({@code obj-init.c}).
     *
     * <p>The activation keeps the caller's list itself, with no copy and no null check, so a
     * {@code null} list makes {@link #copy()} throw. Pass an empty list for none.
     *
     * <p>Function setEffects coded before 261208, commented in full on 261208.
     *
     * @param effects the effects in file order, empty for none; not {@code null} if
     *                {@link #copy()} is to be used
     */
    public void setEffects(List<Effect> effects) {
        this.effects = effects;
    }

    /**
     * Sets the level — the store C's {@code parse_act_level} makes ({@code obj-init.c}).
     *
     * <p>The value is stored as given, negative included, as C's signed {@code level} is.
     *
     * <p>Function setLevel coded before 261208, commented in full on 261208.
     *
     * @param level the associated level
     */
    public void setLevel(int level) {
        this.level = level;
    }

    /**
     * Sets the use message — the store C's {@code parse_act_msg} makes ({@code obj-init.c}).
     *
     * <p>The value replaces the old one. Joining a repeated {@code msg:} line onto the first, as
     * {@code string_append} does, is done by the caller, which reads {@link #getMessage()} first.
     *
     * <p>Function setMessage coded before 261208, commented in full on 261208.
     *
     * @param message the whole message, or {@code null} for none
     */
    public void setMessage(String message) {
        this.message = message;
    }

    /**
     * Sets the activation's name — the store C's {@code parse_act_name} makes ({@code obj-init.c}).
     *
     * <p>The name is stored whole and unchecked: case, inner blanks and trailing blanks stay, and
     * {@code null} is accepted. {@code ActivationAssembler} calls it first, from the
     * {@code name:} line, on an activation built with the no-argument constructor.
     *
     * <p>Function setName coded before 261208, commented in full on 261208.
     *
     * @param name the activation's name
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * Sets the power rating — the store C's {@code parse_act_power} makes ({@code obj-init.c}).
     *
     * <p>The value is stored as given. C reads {@code power:} as an unsigned number, and the
     * refusal of a negative one is made by {@code ActivationAssembler} before this is called, not
     * here.
     *
     * <p>Function setPower coded before 261208, commented in full on 261208.
     *
     * @param power the power rating
     */
    public void setPower(int power) {
        this.power = power;
    }

    /**
     * Getter for whether this activation must be aimed — C's {@code activation->aim}.
     *
     * <p>Nothing in the port calls it yet, as nothing in C reads the stored value either; see
     * {@link #aim}.
     *
     * <p>Function isAim coded before 261208, commented in full on 261208.
     *
     * @return true if the {@code aim:} line was a non-zero number
     */
    public boolean isAim() {
        return aim;
    }

    /**
     * Getter for the description — C's {@code activation->desc}.
     *
     * <p>Function getDesc coded before 261208, commented in full on 261208.
     *
     * @return the description, or {@code null} if the record had no {@code desc:} line
     */
    public String getDesc() {
        return desc;
    }

    /**
     * Getter for the effects this activation runs — C's {@code activation->effect} chain.
     *
     * <p>It returns the list itself, not a copy, so a change to it changes the activation. Use
     * {@link #copy()} for an independent list.
     *
     * <p>Function getEffects coded before 261208, commented in full on 261208.
     *
     * @return the effects in file order; empty for none, never {@code null} for an activation made
     *         by the assembler
     */
    public List<Effect> getEffects() {
        return effects;
    }

    /**
     * Getter for the activation's slot number — C's {@code activation->index}.
     *
     * <p>The number counts from 0 where C counts from 1; see {@link #index}.
     *
     * <p>Function getIndex coded before 261208, commented in full on 261208.
     *
     * @return the activation's position in the registry's activation list
     */
    public int getIndex() {
        return index;
    }

    /**
     * Getter for the level — C's {@code activation->level}.
     *
     * <p>Nothing in the port calls it yet; see {@link #level}.
     *
     * <p>Function getLevel coded before 261208, commented in full on 261208.
     *
     * @return the level from the {@code level:} line, 0 if the record had none
     */
    public int getLevel() {
        return level;
    }

    /**
     * Getter for the use message — C's {@code activation->message}.
     *
     * <p>Function getMessage coded before 261208, commented in full on 261208.
     *
     * @return the message, or {@code null} if the record had no {@code msg:} line
     */
    public String getMessage() {
        return message;
    }
}
