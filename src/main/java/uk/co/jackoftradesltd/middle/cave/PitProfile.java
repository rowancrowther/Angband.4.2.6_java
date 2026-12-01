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

import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.cave.enums.PitRoomType;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterRace;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterSpell;

import java.util.List;

/**
 * The recipe for a themed monster pit or nest (as loaded from {@code pit.txt}):
 * which monsters may appear (by allowed/forbidden race flags, spell flags and
 * base types), how deep/rare it is, and the colours used for its theme. The level
 * generator uses this to select and populate pit/nest rooms. This is the Java
 * port of the C original's {@code struct pit_profile} ({@code src/generate.h}).
 *
 * <p>C's struct also carries {@code pit_idx} and {@code next}, which this class leaves out.
 * {@code pit_idx} is written by {@code finish_parse_pit} in {@code mon-init.c} and never read, and
 * {@code next} chains the profiles in C, where Java holds them in a list in file order.
 *
 * <p>C allocates {@code pit_info} one slot larger than the record count, the extra slot blank. The
 * Java list of profiles holds only real records, so there is no blank slot to skip (accepted
 * deviation, decided 261009).
 *
 * <p>Class PitProfile coded before 261128, commented in full on 261128.
 *
 * @author Rowan Crowther
 */
public class PitProfile {
    /**
     * The pit profile's name, from the {@code name:} line of {@code pit.txt} (C's {@code name}).
     * {@code lookup_pit_profile} in {@code gen-monster.c} finds a profile by it, and
     * {@code set_pit_type} in {@code gen-room.c} skips a profile with no name when it is asked for
     * one room type.
     *
     * <p>Field name coded before 261128, commented in full on 261128.
     */
    private final String name;
    /**
     * Whether this profile describes a pit, a nest or another room type (C's {@code room_type}, an
     * {@code int}). {@code set_pit_type} in {@code gen-room.c} is asked for 1 (pit), 2 (nest) or 0
     * (any profile), and when it is asked for 1 or 2 it skips a profile whose room type differs.
     * Java holds the value as the enum; how {@code PitAssembler} converts the number written on the
     * {@code room:} line is documented there.
     *
     * <p>Field roomType coded before 261128, commented in full on 261128.
     */
    private final PitRoomType roomType;
    /**
     * The level where this pit is most common (C's {@code ave}, the second number on the
     * {@code alloc:} line). {@code set_pit_type} in {@code gen-room.c} rolls a normal distribution
     * with this mean and a standard deviation of 10 for each candidate and keeps the profile whose
     * roll lands closest to the depth, and the pit and nest builders add {@code ave / 20} to the
     * level's monster rating.
     *
     * <p>Field ave coded before 261128, commented in full on 261128.
     */
    private final int ave;
    /**
     * How unusual this profile is: {@code set_pit_type} in {@code gen-room.c} lets a candidate
     * through with a 1-in-{@code rarity} chance, so a higher number is rarer.
     *
     * <p>Field rarity coded before 261128, commented in full on 261128.
     */
    private final int rarity;
    /**
     * How often an object is placed in the pit or nest (C's {@code obj_rarity}, from the
     * {@code obj-rarity:} line). The pit and nest builders in {@code gen-room.c} copy it into
     * {@code alloc_obj} and place an object on a square when {@code randint0(100)} is below it, so it
     * is a percentage chance and a higher number gives more objects.
     *
     * <p>Field objectRarity coded before 261128, commented in full on 261128.
     */
    private final int objectRarity;
    /**
     * Race flags a monster must have to belong in this pit (C's {@code flags}, from {@code flags-req:}).
     * {@code mon_pit_hook} in {@code gen-room.c} rejects a race unless every flag set here is also set
     * on the race, so an empty set accepts any race.
     *
     * <p>Field flags coded before 261128, commented in full on 261128.
     */
    private final Flag<MonsterRaceFlag> flags;
    /**
     * Race flags that exclude a monster from this pit (C's {@code forbidden_flags}, from
     * {@code flags-ban:}). {@code mon_pit_hook} in {@code gen-room.c} rejects a race that has any one
     * of them, so an empty set excludes nothing.
     *
     * <p>Field forbiddenFlags coded before 261128, commented in full on 261128.
     */
    private final Flag<MonsterRaceFlag> forbiddenFlags;
    /**
     * Required innate-attack frequency for eligible monsters, held as {@code 100 / pct} where
     * {@code pct} is the percentage on the {@code innate-freq:} line of {@code pit.txt}. This is the
     * same convention as a race's {@code freqInnate}, so the two compare directly: a race is
     * rejected for the pit when its {@code freqInnate} is lower than this value. A pit with no
     * {@code innate-freq:} line holds 0, which no race falls below.
     *
     * <p>Field freqInnate coded before 261011, commented in full on 261011, updated on 261011 to say
     * it holds {@code 100 / pct}.
     */
    private final int freqInnate;
    /**
     * Spell flags a monster must have to belong in this pit (C's {@code spell_flags}, from
     * {@code spell-req:}). {@code mon_pit_hook} in {@code gen-room.c} rejects a race unless every
     * spell set here is also set on the race, so an empty set accepts any race.
     *
     * <p>Field spellsFlags coded before 261128, commented in full on 261128.
     */
    private final Flag<MonsterSpell> spellsFlags;
    /**
     * Spell flags that exclude a monster from this pit (C's {@code forbidden_spell_flags}, from
     * {@code spell-ban:}). {@code mon_pit_hook} in {@code gen-room.c} rejects a race that has any one
     * of them, so an empty set excludes nothing.
     *
     * <p>Field forbiddenSpellFlags coded before 261128, commented in full on 261128.
     */
    private final Flag<MonsterSpell> forbiddenSpellFlags;
    /**
     * Monster base types allowed in this pit, in the reverse of file order, as C's head-pushed list
     * holds them (C's {@code bases}, from {@code mon-base:}). {@code mon_pit_hook} in
     * {@code gen-room.c} accepts a race only if its base is one of these; an empty list accepts any
     * base, as C's {@code NULL} list does.
     *
     * <p>Field bases coded before 261128, commented in full on 261128.
     */
    private final List<MonsterBase> bases;
    /**
     * Theme colours of this pit, in the reverse of file order, as C's head-pushed list holds them
     * (C's {@code colors}, from {@code color:}). {@code mon_pit_hook} in {@code gen-room.c} accepts a
     * race only if its display colour is one of these; an empty list accepts any colour, as C's
     * {@code NULL} list does.
     *
     * <p>Field colours coded before 261128, commented in full on 261128.
     */
    private final List<ColourEnum> colours;
    /**
     * Specific monster races explicitly forbidden from this pit, in the reverse of file order, as C's
     * head-pushed list holds them (C's {@code forbidden_monsters}, from {@code mon-ban:}).
     * {@code mon_pit_hook} in {@code gen-room.c} rejects a race that is on the list. An entry is
     * {@code null} where a {@code mon-ban:} name matched no monster, as C stores the {@code NULL}
     * that {@code lookup_monster} returns; no race equals it, so it bans nothing.
     *
     * <p>Field forbiddenMonsters coded before 261128, commented in full on 261128.
     */
    private final List<MonsterRace> forbiddenMonsters;

    /**
     * Build a pit profile from its parsed data-file fields. The values are stored as given, so the
     * caller does the conversions C's pit parser does: {@code freqInnate} must already be
     * {@code 100 / pct}, not the percentage as written in the data file.
     *
     * <p>Function PitProfile coded before 261011, commented in full on 261011, updated on 261011 to
     * document the {@code freqInnate} convention, and on 261201 to correct the {@code ave},
     * {@code rarity} and {@code objectRarity} parameter descriptions.
     *
     * @param name               the profile name
     * @param roomType           pit/nest/other room type
     * @param ave                the level where this pit is most common
     * @param rarity             how unusual the profile is; a candidate passes with a 1-in-{@code rarity} chance, so higher is rarer
     * @param objectRarity       percentage chance of an object on a square of the pit or nest; higher gives more objects
     * @param flags               required race flags
     * @param forbiddenFlags      excluding race flags
     * @param freqInnate          required innate-attack frequency, as {@code 100 / pct} (0 if the pit has none)
     * @param spellsFlags         required spell flags
     * @param forbiddenSpellFlags excluding spell flags
     * @param bases               allowed monster base types
     * @param colours             theme colours
     * @param forbiddenMonsters   explicitly forbidden races
     */
    public PitProfile(String name, PitRoomType roomType, int ave, int rarity, int objectRarity,
                      Flag<MonsterRaceFlag> flags, Flag<MonsterRaceFlag> forbiddenFlags, int freqInnate,
                      Flag<MonsterSpell> spellsFlags, Flag<MonsterSpell> forbiddenSpellFlags, List<MonsterBase> bases,
                      List<ColourEnum> colours, List<MonsterRace> forbiddenMonsters) {
        this.name = name;
        this.roomType = roomType;
        this.ave = ave;
        this.rarity = rarity;
        this.objectRarity = objectRarity;
        this.flags = flags;
        this.forbiddenFlags = forbiddenFlags;
        this.freqInnate = freqInnate;
        this.spellsFlags = spellsFlags;
        this.forbiddenSpellFlags = forbiddenSpellFlags;
        this.bases = bases;
        this.colours = colours;
        this.forbiddenMonsters = forbiddenMonsters;
    }

    /**
     * Get the level where this pit is most common.
     *
     * <p>Function getAve coded before 261128, commented in full on 261128.
     *
     * @return {@link #ave}, C's {@code ave}
     */
    public int getAve() {
        return ave;
    }

    /**
     * Get the monster base types allowed in this pit.
     *
     * <p>Function getBases coded before 261128, commented in full on 261128.
     *
     * @return the live list, in the reverse of file order; empty if the pit restricts no base
     */
    public List<MonsterBase> getBases() {
        return bases;
    }

    /**
     * Get the theme colours of this pit.
     *
     * <p>Function getColours coded before 261128, commented in full on 261128.
     *
     * @return the live list, in the reverse of file order; empty if the pit restricts no colour
     */
    public List<ColourEnum> getColours() {
        return colours;
    }

    /**
     * Get the race flags a monster must have to belong in this pit.
     *
     * <p>Function getFlags coded before 261128, commented in full on 261128.
     *
     * @return {@link #flags}, C's {@code flags}
     */
    public Flag<MonsterRaceFlag> getFlags() {
        return flags;
    }

    /**
     * Get the race flags that exclude a monster from this pit.
     *
     * <p>Function getForbiddenFlags coded before 261128, commented in full on 261128.
     *
     * @return {@link #forbiddenFlags}, C's {@code forbidden_flags}
     */
    public Flag<MonsterRaceFlag> getForbiddenFlags() {
        return forbiddenFlags;
    }

    /**
     * Get the races explicitly forbidden from this pit.
     *
     * <p>Function getForbiddenMonsters coded before 261128, commented in full on 261128.
     *
     * @return the live list, in the reverse of file order; an entry is {@code null} where a
     *         {@code mon-ban:} name matched no monster
     */
    public List<MonsterRace> getForbiddenMonsters() {
        return forbiddenMonsters;
    }

    /**
     * Get the spell flags that exclude a monster from this pit.
     *
     * <p>Function getForbiddenSpellFlags coded before 261128, commented in full on 261128.
     *
     * @return {@link #forbiddenSpellFlags}, C's {@code forbidden_spell_flags}
     */
    public Flag<MonsterSpell> getForbiddenSpellFlags() {
        return forbiddenSpellFlags;
    }

    /**
     * Get the required innate-attack frequency, held as {@code 100 / pct}.
     *
     * <p>Function getFreqInnate coded before 261128, commented in full on 261128.
     *
     * @return {@link #freqInnate}, C's {@code freq_innate}; 0 if the pit has no {@code innate-freq:} line
     */
    public int getFreqInnate() {
        return freqInnate;
    }

    /**
     * Get the profile's name.
     *
     * <p>Function getName coded before 261128, commented in full on 261128.
     *
     * @return {@link #name}, C's {@code name}
     */
    public String getName() {
        return name;
    }

    /**
     * Get the percentage chance of an object on a square of the pit or nest.
     *
     * <p>Function getObjectRarity coded before 261128, commented in full on 261128.
     *
     * @return {@link #objectRarity}, C's {@code obj_rarity}
     */
    public int getObjectRarity() {
        return objectRarity;
    }

    /**
     * Get how unusual this profile is.
     *
     * <p>Function getRarity coded before 261128, commented in full on 261128.
     *
     * @return {@link #rarity}, C's {@code rarity}; {@code set_pit_type} lets a candidate through with
     *         a 1-in-{@code rarity} chance
     */
    public int getRarity() {
        return rarity;
    }

    /**
     * Get whether this profile describes a pit, a nest or another room type.
     *
     * <p>Function getRoomType coded before 261128, commented in full on 261128.
     *
     * @return {@link #roomType}, the enum form of C's {@code room_type}
     */
    public PitRoomType getRoomType() {
        return roomType;
    }

    /**
     * Get the spell flags a monster must have to belong in this pit.
     *
     * <p>Function getSpellsFlags coded before 261128, commented in full on 261128.
     *
     * @return {@link #spellsFlags}, C's {@code spell_flags}
     */
    public Flag<MonsterSpell> getSpellsFlags() {
        return spellsFlags;
    }
}
