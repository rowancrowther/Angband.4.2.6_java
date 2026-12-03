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

package uk.co.jackoftradesltd.middle.cave;

import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.game.globals.registry.TerrainRegistry;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The immutable template describing one type of trap (as loaded from
 * {@code trap.txt}) — its display glyph, depth/rarity, power, effect(s) and the
 * messages shown when it is saved against or triggers. Live traps on the map are
 * {@link Trap} instances referring back to a {@code TrapKind}. This is the Java
 * port of the C original's {@code struct trap_kind} ({@code trap.h}).
 *
 * <p>The C {@code next} link is dropped (kinds live in a {@code List}), and {@code d_attr}/{@code d_char} are
 * folded into one {@link AngbandDisplayCharacter}. As in C, index 0 of the trap-kind table is the real
 * {@code no trap} kind from the first record of {@code trap.txt}, not padding, and {@code lookup_trap()} skips it by
 * position.
 *
 * <p>Class coded before 260930, commented in full on 260930, index-0 note corrected on 261009.
 *
 * @author Rowan Crowther
 */
public class TrapKind {
    /**
     * The trap type's internal grouping name (C {@code name}, first field of the {@code name:} line). Not
     * unique across kinds; a {@code null} name marks an unused table slot and makes {@link #lookupTrap} skip it.
     *
     * <p>Field trapKindName coded before 261203.
     */
    private final String trapKindName;
    /**
     * The trap's flavour text (C {@code text}, from the {@code desc:} directive).
     *
     * <p>Field text coded before 261203.
     */
    private final String text;
    /**
     * Short description (C {@code desc}, second field of the {@code name:} line). This is the key
     * {@link #lookupTrap} matches against.
     *
     * <p>Field description coded before 261203.
     */
    private final String description;
    /**
     * Message shown to the player when the trap triggers (C {@code msg}, from the {@code msg:}
     * directive).
     *
     * <p>Field message coded before 261203.
     */
    private final String message;
    /**
     * Message shown when the player saves against (avoids) the trap (C {@code msg_good}, from the {@code msg-good:}
     * directive). In C a repeated {@code msg-good:} line is appended to the same string.
     *
     * <p>Field messageOnSave coded before 261203, commented in full on 261203.
     */
    private final String messageOnSave;
    /**
     * Message shown when the player fails to avoid the trap (C {@code msg_bad}, from the {@code msg-bad:}
     * directive). In C a repeated {@code msg-bad:} line is appended to the same string.
     *
     * <p>Field messageOnFailure coded before 261203, commented in full on 261203.
     */
    private final String messageOnFailure;
    /**
     * Message shown when the trap's extra effect fires (C {@code msg_xtra}, from the {@code msg-xtra:}
     * directive). In C a repeated {@code msg-xtra:} line is appended to the same string.
     *
     * <p>Field messageOnExtraEffect coded before 261203, commented in full on 261203.
     */
    private final String messageOnExtraEffect;

    /**
     * This trap type's index in the global trap-kind table (C {@code tidx}). C's {@code finish_parse_trap} numbers
     * the kinds by file position from 0, so the {@code no trap} record is 0; {@link #lookupTrap} skips that index.
     *
     * <p>Field trapKindIndex coded before 261203, commented in full on 261203.
     */
    private final int trapKindIndex;

    /**
     * The glyph and colour used to draw this trap: C's {@code d_char} and {@code d_attr}, from the
     * {@code graphics:} directive, held as one value.
     *
     * <p>Field angbandDisplayCharacter coded before 261203, commented in full on 261203.
     */
    private final AngbandDisplayCharacter angbandDisplayCharacter;

    /**
     * Rarity weighting controlling how often this trap is chosen (C {@code rarity}, first number of the
     * {@code appear:} line).
     *
     * <p>Field rarity coded before 261203, commented in full on 261203.
     */
    private final int rarity;
    /**
     * Shallowest dungeon level this trap can appear on (C {@code min_depth}, second number of the {@code appear:}
     * line).
     *
     * <p>Field minDepth coded before 261203, commented in full on 261203.
     */
    private final int minDepth;
    /**
     * Maximum number of this trap allowed on a single level (C {@code max_num}). Unused by the
     * current game logic — kept for fidelity to the {@code appear:} line.
     *
     * <p>Field maxNum coded before 261203.
     */
    private final int maxNum;
    /**
     * The trap's power (C {@code power}, "visibility of player trap"), as a dice/random expression.
     *
     * <p>Field power coded before 261203.
     */
    private final Random power;

    /**
     * Behavioural flags for this trap type (C {@code flags}, the {@code TRF_} set, from the {@code flags:} directive;
     * "all traps of this kind"). A live {@link Trap} carries its own flag set.
     *
     * <p>Field flags coded before 261203, commented in full on 261203.
     */
    private final Flag<TrapEnum> flags;
    /**
     * Object flags that grant a saving throw against this trap (C {@code save_flags}, the {@code OF_} set, from the
     * {@code save:} directive).
     *
     * <p>Field saveFlags coded before 261203, commented in full on 261203.
     */
    private final Flag<ObjectFlag> saveFlags;

    /**
     * The primary effects applied when the trap triggers (C {@code effect}, a linked list built from the
     * {@code effect:} lines, here a {@code List} in file order). Empty where C holds {@code NULL}.
     *
     * <p>Field effect coded before 261203, commented in full on 261203.
     */
    private final List<Effect> effect;
    /**
     * The optional secondary ("extra") effects (C {@code effect_xtra}, a linked list built from the
     * {@code effect-xtra:} lines, here a {@code List} in file order). Empty where C holds {@code NULL}.
     *
     * <p>Field effectXtra coded before 261203, commented in full on 261203.
     */
    private final List<Effect> effectXtra;

    /**
     * Build a trap-kind template from its parsed data-file fields.
     *
     * <p>The two flag sets and the two effect lists are copied in, not kept, so later changes to the
     * objects the caller passed do not reach the kind. An argument of {@code null} gives an empty set
     * or an empty list, as an absent line in {@code trap.txt} does; {@code TrapAssembler} always passes
     * non-null ones. The {@link Effect} objects inside the lists are shared, not copied.
     *
     * <p>Function TrapKind coded before 261203, commented in full on 261203.
     *
     * @param trapKindName            internal grouping name — C {@code name}, the {@code name:}
     *                                line's first field; not unique across traps
     * @param text                    flavour description — C {@code text}, from the {@code desc:}
     *                                directive
     * @param description             the trap's short description — C {@code desc}, the
     *                                {@code name:} line's second field and the {@code lookupTrap} key
     * @param message                 message shown when the trap triggers (the {@code msg:} line)
     * @param messageOnSave           message on a successful save
     * @param messageOnFailure        message on a failed save
     * @param messageOnExtraEffect    message when the extra effect fires
     * @param trapKindIndex           this trap's index in the trap-kind table (its position among the records that assemble)
     * @param angbandDisplayCharacter display glyph and colour
     * @param rarity                  rarity weighting
     * @param minDepth                shallowest level it appears on
     * @param maxNum                  maximum number allowed on a single level (C {@code max_num})
     * @param power                   power/visibility as a random expression
     * @param flags                   behavioural trap flags
     * @param saveFlags               object flags that grant the player a save
     * @param effect                  primary effect(s) run when the trap triggers
     * @param effectXtra              optional secondary effect(s); as one chain, one time in two, after the primary
     *                                effects have run
     */
    public TrapKind(String trapKindName, String text, String description, String message,
                    String messageOnSave, String messageOnFailure,
                    String messageOnExtraEffect, int trapKindIndex,
                    AngbandDisplayCharacter angbandDisplayCharacter, int rarity, int minDepth, int maxNum,
                    Random power, Flag<TrapEnum> flags, Flag<ObjectFlag> saveFlags,
                    List<Effect> effect, List<Effect> effectXtra) {
        this.trapKindName = trapKindName;
        this.text = text;
        this.description = description;
        this.message = message;
        this.messageOnSave = messageOnSave;
        this.messageOnFailure = messageOnFailure;
        this.messageOnExtraEffect = messageOnExtraEffect;
        this.trapKindIndex = trapKindIndex;
        this.angbandDisplayCharacter = angbandDisplayCharacter;
        this.rarity = rarity;
        this.minDepth = minDepth;
        this.maxNum = maxNum;
        this.power = power;
        this.flags = new Flag<>(TrapEnum.class);
        if (flags != null)
            this.flags.copyFrom(flags);
        this.saveFlags = new Flag<>(ObjectFlag.class);
        if (saveFlags != null)
            this.saveFlags.copyFrom(saveFlags);
        this.effect = new ArrayList<>();
        if (effect != null)
            this.effect.addAll(effect);
        this.effectXtra = new ArrayList<>();
        if (effectXtra != null)
            this.effectXtra.addAll(effectXtra);
    }

    /**
     * Finds a trap kind from its short description, the Java form of {@code lookup_trap()} in {@code trap.c}. It
     * delegates to {@link TerrainRegistry#lookupTrap}, which walks the kinds in table order, skipping the kind at
     * index 0 (the {@code no trap} kind) and any kind with a {@code null} name. The first kind whose description
     * equals the argument exactly (case-sensitive) wins immediately; failing that, the first kind whose description
     * contains the argument case-insensitively (C {@code my_stristr}) is returned. An empty argument never makes a
     * close match, because C's {@code my_stristr} returns NULL for an empty pattern, so {@code ""} returns
     * {@code null} unless a kind's own description is {@code ""}. An argument with no match, or {@code "no trap"},
     * returns {@code null}.
     *
     * <p>Function lookupTrap coded before 260930, commented in full on 260930, delegation to the registry and
     * index-0 note updated on 261009, empty-argument note corrected on 261203.
     *
     * @param description the trap description to match, exactly or as a substring
     * @return the matching trap kind, or {@code null} if nothing matches
     */
    public static TrapKind lookupTrap(String description) {
        return TerrainRegistry.lookupTrap(description);
    }

    /**
     * Returns the short description, the key {@link #lookupTrap} matches on.
     *
     * <p>Function getDescription coded before 260930, commented in full on 260930.
     *
     * @return this trap type's short description (C {@code desc})
     */
    public String getDescription() {
        return description;
    }

    /**
     * Returns the internal grouping name (C {@code name}); {@code null} for an unused table slot.
     *
     * <p>Function getTrapKindName coded before 260930, commented in full on 260930.
     *
     * @return this trap type's internal name
     */
    public String getTrapKindName() {
        return trapKindName;
    }

    /**
     * Returns this kind's index in the trap-kind table (C {@code tidx}). It is the 0-based position among the
     * records that assemble, so it matches the kind's place in {@link TerrainRegistry#getTrapKinds()}. Index 0 is
     * normally the {@code no trap} kind, which {@link #lookupTrap} never returns.
     *
     * <p>Function getTrapKindIndex coded before 261009, commented in full on 261009.
     *
     * @return this trap type's index in the trap-kind table
     */
    public int getTrapKindIndex() {
        return trapKindIndex;
    }

    /**
     * Returns the secondary ("extra") effects, C's {@code effect_xtra}. In {@code hit_trap} in
     * {@code trap.c} they run only after the primary effects have run on a failed save, and then one
     * time in two, as a whole chain, if the trap and the player are both still there. The list is empty
     * when the record has no {@code effect-xtra:} lines, where C holds {@code NULL}.
     *
     * <p>Function getEffectXtra coded before 261203, commented in full on 261203.
     *
     * @return an unmodifiable view of this trap's secondary effects
     */
    public List<Effect> getEffectXtra() {
        return Collections.unmodifiableList(effectXtra);
    }

    /**
     * Returns the primary effects, C's {@code effect}: the chain {@code hit_trap} in {@code trap.c} runs
     * in order when the player fails to avoid the trap.
     *
     * <p>Function getEffect coded before 261203, commented in full on 261203.
     *
     * @return an unmodifiable view of this trap's primary effects
     */
    public List<Effect> getEffect() {
        return Collections.unmodifiableList(effect);
    }

    /**
     * Returns the behavioural flags that hold for every trap of this kind, C's {@code flags} (the
     * {@code TRF_} set). Each call builds a new {@link Flag}, so changing it does not change the kind.
     *
     * <p>Function getFlags coded before 261203, commented in full on 261203.
     *
     * @return a copy of this trap's behavioural flags
     */
    public Flag<TrapEnum> getFlags() {
        Flag<TrapEnum> flag = new Flag<>(TrapEnum.class);
        flag.copyFrom(flags);
        return flag;
    }

    /**
     * Returns the object flags that let a player save against this trap, C's {@code save_flags}.
     * In {@code hit_trap} in {@code trap.c} a player who has any one of them has saved. Each call builds
     * a new {@link Flag}, so changing it does not change the kind.
     *
     * <p>Function getSaveFlags coded before 261203, commented in full on 261203.
     *
     * @return a copy of the object flags that grant a saving throw against this trap
     */
    public Flag<ObjectFlag> getSaveFlags() {
        Flag<ObjectFlag> flag = new Flag<>(ObjectFlag.class);
        flag.copyFrom(saveFlags);
        return flag;
    }

    /**
     * Returns the flavour text, C's {@code text}, from the {@code desc:} directive.
     *
     * <p>Function getText coded before 261203, commented in full on 261203.
     *
     * @return this trap's flavour description text
     */
    public String getText() {
        return text;
    }

    /**
     * Tests two trap kinds for value equality: all 17 fields must match. The two flag sets compare by the
     * flags switched on, and the two effect lists by position, each pair of effects with
     * {@link Effect#equals(Object)}, so kinds assembled by separate loads of {@code trap.txt} compare equal.
     *
     * <p>Java-only. C never compares two {@code struct trap_kind} by value: {@code square_set_door_lock} and
     * {@code square_door_power} in {@code trap.c} test {@code trap->kind == lock}, a pointer comparison.
     * The Java code that needs "the same kind", {@link Square#trapSpecific(TrapKind)}, compares
     * {@link #getTrapKindIndex()}, which is unique to each table entry.
     *
     * <p>Function equals coded before 261203, rewritten on 261203, commented in full on 261203.
     *
     * @param o the object to compare against
     * @return true if {@code o} is a {@code TrapKind} whose 17 fields all match this one's
     */
    @Override
    public boolean equals(Object o) {
        if (!(o instanceof TrapKind trapKind)) return false;
        return getTrapKindIndex() == trapKind.getTrapKindIndex() && rarity == trapKind.rarity 
                && minDepth == trapKind.minDepth && maxNum == trapKind.maxNum 
                && Objects.equals(getTrapKindName(), trapKind.getTrapKindName()) 
                && Objects.equals(getText(), trapKind.getText()) && Objects.equals(getDescription(), trapKind.getDescription())
                && Objects.equals(message, trapKind.message) && Objects.equals(messageOnSave, trapKind.messageOnSave) 
                && Objects.equals(messageOnFailure, trapKind.messageOnFailure) 
                && Objects.equals(messageOnExtraEffect, trapKind.messageOnExtraEffect)
                && Objects.equals(angbandDisplayCharacter, trapKind.angbandDisplayCharacter)
                && Objects.equals(power, trapKind.power) && Objects.equals(getFlags(), trapKind.getFlags()) 
                && Objects.equals(getSaveFlags(), trapKind.getSaveFlags()) 
                && Objects.equals(getEffect(), trapKind.getEffect()) 
                && Objects.equals(getEffectXtra(), trapKind.getEffectXtra());
    }

    /**
     * Hash code over the same 17 fields as {@link #equals(Object)}, so equal kinds always hash alike. The
     * flag sets and the colour hash through enum constants, whose hash codes are identity hashes, so the
     * value is stable within a run but not from one run to the next; nothing should store it.
     *
     * <p>Function hashCode coded before 261203, rewritten on 261203, commented in full on 261203.
     *
     * @return this trap kind's hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(getTrapKindName(), getText(), getDescription(), message, messageOnSave, messageOnFailure, 
                messageOnExtraEffect, getTrapKindIndex(), angbandDisplayCharacter, rarity, minDepth, maxNum, power, 
                getFlags(), getSaveFlags(), getEffect(), getEffectXtra());
    }
}