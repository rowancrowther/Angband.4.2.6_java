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

package uk.co.jackoftradesltd.middle.monsters;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.TestOnly;
import uk.co.jackoftradesltd.backend.io.bespokeexceptions.InvalidTokenFoundDuringParse;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.frontend.colour.ColourCycle;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterRaceFlag;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterSpell;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;

import java.util.List;

/**
 * The full definition of a kind of monster (as loaded from {@code monster.txt})
 * — name and flavour text, its {@link MonsterBase}, combat/sense stats, spell and
 * blow lists, generation level/rarity, display glyph, drops, companions, mimic
 * kinds, shapes and the accumulated {@link MonsterLore}. This is the shared
 * template behind every live {@link Monster}, and the Java port of the C
 * original's {@code struct monster_race} ({@code monster.h}).
 *
 * <p>Differences from the C struct worth knowing about:
 * <ul>
 *   <li>C's {@code ridx} and {@code next} fields are not carried. A race is found through
 *       {@link MonsterRegistry}, and the lore record lives on the race itself (see
 *       {@link #getLore()}) where C indexes the global {@code l_list} by {@code ridx}.</li>
 *   <li>C's {@code d_attr}/{@code d_char} pair is held as one {@link AngbandDisplayCharacter}, and
 *       C's {@code spell_flags} bitfield is the {@link Flag} of {@link MonsterSpell} called
 *       {@code spells}.</li>
 *   <li>C's singly linked lists become {@link List}s. C builds the blow list by appending, so blows
 *       run in file order, but it builds the friends, friends-base, drops, mimic, shapes and spell
 *       message lists by prepending, so a walk from the head runs in <em>reverse</em> file order. The
 *       Java lists keep C's order: {@code MonsterGrammar.g4} pushes each of those six onto the front
 *       as it reads the line, so they too run in reverse file order, and only the blow list runs in
 *       file order. A loop ported from C over any of them, consuming random numbers as it goes, sees
 *       them in the same order as C.</li>
 *   <li>C's {@code spell_msgs} chain holds one {@code monster_altmsg} for each {@code message-vis:},
 *       {@code message-invis:} and {@code message-miss:} line, carrying the message, which of the
 *       spell's messages it overrides and the spell's index. {@link #spellMessages} keeps that
 *       shape: one {@link MonsterSpellText} per line, holding the type, the {@link MonsterSpell} and
 *       the message text.</li>
 *   <li>C's {@code finish_parse_monster} copies each race's blows into an array padded with blank
 *       records out to {@code mon_blows_max}. The Java blow list holds only the real blows.</li>
 * </ul>
 *
 * <p>The two <em>resolution</em> methods, {@link #resolveFriends()} and {@link #resolveShapes()},
 * stand in for the name-to-race conversion loop at the end of {@code finish_parse_monster}
 * ({@code mon-init.c}); {@code MonsterDataLoader} runs them once every race has been registered.
 *
 * <p>Class MonsterRace coded before 261010, commented in full on 261020.
 *
 * @author Rowan Crowther
 */
public class MonsterRace {
    /**
     * Log4j logger for this class. Only {@link #getLore()} logs through it, at fatal level, just
     * before it throws for a race with no lore record. A data problem found while resolving friends
     * or shape is raised as an exception without logging here.
     *
     * <p>Field logger coded before 261010, commented in full on 261011.
     */
    public static final Logger logger = LogManager.getLogger();

    /**
     * Returns an independent copy of this race.
     *
     * <p><b>Stub:</b> not yet implemented, awaiting the monster subsystem in chapter 6; returns
     * {@code null} for every input.
     *
     * <p>Callers should be sure they want a copy at all before this is filled in. C never copies a
     * race: {@code monster_race} is a shared template that every monster and every dropped object
     * points at, and identity is what tells two references apart - {@code object_origin_combine}
     * compares {@code origin_race} pointers directly. Any implementation that returns a new instance
     * makes two objects from the same monster compare as coming from different ones, so sharing the
     * reference is usually what a caller wants instead.
     *
     * <p>Function copy stubbed before 260827, commented in full on 260827.
     *
     * @return {@code null} until implemented
     */
    public MonsterRace copy() {
        // STUB class: TODO Implement in chapter 6
        return null;
    }

    /**
     * Sets the number of this race currently alive on the level, C's {@code race->cur_num}. C
     * writes this field directly rather than through an accumulator — reset to zero on level
     * generation, decremented on death, incremented on generation ({@code mon-make.c}) — and this
     * setter carries the same plain assignment, with no clamping against {@link #maxNum}.
     *
     * <p>Function setCurNum coded on 260903, commented in full on 260903.
     *
     * @param num the new current population for this race
     */
    public void setCurNum(int num) {
        this.curNum = num;
    }

    /**
     * Sets the maximum number of this race permitted alive at once, C's {@code race->max_num}
     * (typically {@code 100} for an ordinary monster, {@code 1} for a unique, and {@code 0} once a
     * unique has been slain — see {@code load.c} and {@code mon-util.c}). C only ever writes this
     * field directly, never derives it, and this setter does the same with no range checking, even
     * though C declares the field as an unsigned byte.
     *
     * <p>Function setMaxNum coded on 260903, commented in full on 260903.
     *
     * @param num the new population cap for this race
     */
    public void setMaxNum(int num) {
        this.maxNum = num;
    }

    /**
     * Returns this race's melee blows, C's {@code race->blow}, in the order the {@code blow:} lines
     * appear in {@code monster.txt}. C appends each blow to the end of its list as it parses, so the
     * order agrees with C. The list holds only the real blows: C's {@code finish_parse_monster} then
     * copies them into an array padded with blank records out to {@code z_info->mon_blows_max}, and
     * that padding is not reproduced here, so the list's size is this race's blow count rather than
     * the global maximum.
     *
     * <p>The list is the live one, not a copy, so a caller that edits it edits the race.
     *
     * <p>Function getBlows coded before 261010, commented in full on 261010.
     *
     * @return this race's blows, in file order
     */
    public List<MonsterBlow> getBlows() {
        return blow;
    }

    /**
     * A visible / invisible / miss triple of spell-cast messages. <b>Nothing in the main code uses
     * it</b>, and it is not what the {@link #spellMessages} field holds: the assembler builds one
     * {@link MonsterSpellText} for each {@code message-vis:}, {@code message-invis:} and
     * {@code message-miss:} line. Nothing else in the main code uses {@link MonsterSpellMessage},
     * a record with the same three components under different names, either. This nested record is
     * exercised only by {@code MonsterRaceResolutionTest}.
     *
     * <p>It is also not a port of anything in C. C's {@code monster_altmsg} holds <em>one</em>
     * message per record, with a {@code msg_type} saying which of the spell's messages it overrides
     * and an {@code index} saying which spell, so a spell with three overrides is three records.
     * {@link MonsterSpellText} has that shape.
     *
     * <p>Record MonsterSpellMessages coded before 261010, commented in full on 261020.
     *
     * @param visible   message shown when the casting monster is visible
     * @param invisible message shown when the caster is unseen but the spell is noticed
     * @param miss      message shown when the spell misses or fails
     * @author Rowan Crowther
     */
    public record MonsterSpellMessages(String visible, String invisible, String miss) {
    }

    /**
     * The alternate spell messages, C's {@code race->spell_msgs}: one {@link MonsterSpellText} for
     * each {@code message-vis:}, {@code message-invis:} and {@code message-miss:} line, naming its
     * message type, the spell it overrides and the text. The list is in reverse file order with the
     * three types interleaved as they appeared, because C pushes each message on the head of its
     * chain and {@code MonsterGrammar.g4} pushes onto the front of the list in the same way. It is
     * empty for a race with no message lines. There is no accessor for it yet.
     *
     * <p>Field spellMessages coded before 261020, commented in full on 261020.
     */
    private List<MonsterSpellText> spellMessages;

    /**
     * The monster's name, C's {@code race->name}, the text of the {@code name:} line. The registry's
     * {@code lookupMonsterRace} matches against it, and no two shipped races share a name.
     *
     * <p>Field name coded before 261010, commented in full on 261010.
     */
    private String name;
    /**
     * The monster's description, C's {@code race->text}: the free text shown by monster recall,
     * assembled from the {@code desc:} lines of {@code monster.txt}.
     *
     * <p>Field text coded before 261010, commented in full on 261010.
     */
    private String text;
    /**
     * The optional plural form of the name, C's {@code race->plural}. C leaves it {@code NULL} when
     * the {@code plural:} line is absent or empty. Here the grammar starts the record's plural as an
     * empty string and the assembler passes it on unchanged, so a loaded race has {@code ""} where
     * C has {@code NULL}. A caller testing for C's {@code NULL} has to test for an empty string.
     *
     * <p>Field plural coded before 261010, commented in full on 261020.
     */
    private String plural;

    /**
     * The base type this race belongs to, C's {@code race->base}. The base supplies the default
     * glyph and the default race flags, which the {@code base:} line copies in before the race's own
     * {@code flags:} lines are applied.
     *
     * <p>Field base coded before 261010, commented in full on 261010.
     */
    private MonsterBase base;

    /**
     * Average hit points, C's {@code race->avg_hp}, from the {@code hit-points:} line.
     *
     * <p>Field averageHP coded before 261010, commented in full on 261010.
     */
    private int averageHP;

    /**
     * Armour class, C's {@code race->ac}.
     *
     * <p>Field ac coded before 261010, commented in full on 261010.
     */
    private int ac;

    /**
     * The base inactivity counter, C's {@code race->sleep}: how deeply the monster starts out asleep.
     * Higher means harder to wake.
     *
     * <p>Field sleep coded before 261010, commented in full on 261010.
     */
    private int sleep;
    /**
     * Hearing, C's {@code race->hearing}: how far away the monster notices noise. C's comment gives
     * the range as 1 to 100 with 20 standard, and its parser scales the data-file value by
     * {@code z_info->max_sight / 20}. The assembler does the same, multiplying by
     * {@code GameConstants.getPlayerMaxSight()} before dividing by 20 in integer arithmetic, so a
     * {@code max_sight} other than its default of 20 changes the stored value exactly as in C.
     *
     * <p>Field hearing coded before 261010, commented in full on 261010.
     */
    private int hearing;
    /**
     * Sense of smell, C's {@code race->smell}: how far away the monster can follow the player's
     * scent. C's comment gives the range as 0 to 50 with 20 standard.
     *
     * <p>Field smell coded before 261010, commented in full on 261010.
     */
    private int smell;
    /**
     * Base speed, C's {@code race->speed}. Normal speed is 110.
     *
     * <p>Field speed coded before 261010, commented in full on 261010.
     */
    private int speed;
    /**
     * Light intensity, C's {@code race->light}. Signed: positive lights the grids around the
     * monster, negative darkens them. See {@link #getLight()}.
     *
     * <p>Field light coded before 261010, commented in full on 261010.
     */
    private int light;

    /**
     * Experience value for a kill, C's {@code race->mexp}.
     *
     * <p>Field mexp coded before 261010, commented in full on 261010.
     */
    private int mexp;

    /**
     * Innate-attack frequency, C's {@code race->freq_innate}. It holds the "one in N" figure
     * {@code 100 / pct}, not the percentage on the {@code innate-freq:} line. The assembler does the
     * division and rejects a line outside 1 to 100. With no such line the value is zero, unless the
     * race has an innate spell (one of type {@code RST_INNATE}), when the assembler sets it to
     * {@code 4}, as C's {@code parse_monster_spells} does.
     *
     * <p>Field freqInnate coded before 261010, commented in full on 261020.
     */
    private int freqInnate;
    /**
     * Spell-casting frequency, C's {@code race->freq_spell}. Same convention as {@link #freqInnate}:
     * {@code 100 / pct} from the {@code spell-freq:} line, which the assembler also limits to 1 to
     * 100. With no such line the value is zero, unless the race has a spell that is neither innate
     * nor a breath, when the assembler sets it to {@code 4}, as C's {@code parse_monster_spells}
     * does.
     *
     * <p>Field freqSpell coded before 261010, commented in full on 261020.
     */
    private int freqSpell;
    /**
     * The power of the monster's spells, C's {@code race->spell_power}. The level is the default: C's
     * {@code parse_monster_depth} sets it to the race's level when it reads the {@code depth:} line,
     * and a {@code spell-power:} line overrides it. {@code MonsterGrammar.g4} does the same, so the
     * order of the lines matters in both: a {@code spell-power:} line that comes before the
     * {@code depth:} line is overwritten by the level. It is zero when neither line is present.
     *
     * <p>Field spellPower coded before 261010, commented in full on 261020.
     */
    private int spellPower;

    /**
     * The race flags this monster has set, C's {@code race->flags}. Tested with
     * {@link #hasMonsterRaceFlag(MonsterRaceFlag)}.
     *
     * <p>Field flags coded before 261010, commented in full on 261010.
     */
    private Flag<MonsterRaceFlag> flags;
    /**
     * Intended to hold race flags cleared for this monster, overriding its base. <b>Dead:</b> C has
     * no such field (its {@code flags-off:} line removes the named flag from {@code flags}
     * directly, via {@code parse_monster_flags_off} in {@code mon-init.c}), and nothing in
     * this class assigns or reads this one, so it is always {@code null} for a race built by the
     * main constructor.
     *
     * <p>Field flagsOff coded before 261010, commented in full on 261010.
     */
    private Flag<MonsterRaceFlag> flagsOff;
    /**
     * The spells this monster can cast, C's {@code race->spell_flags}.
     *
     * <p>Field spells coded before 261010, commented in full on 261010.
     */
    private Flag<MonsterSpell> spells;

    /**
     * The monster's melee blows, C's {@code race->blow}, in file order. See {@link #getBlows()}.
     *
     * <p>Field blow coded before 261010, commented in full on 261010.
     */
    private List<MonsterBlow> blow;

    /**
     * The monster's native dungeon level, C's {@code race->level}, from the {@code depth:} line.
     *
     * <p>Field level coded before 261010, commented in full on 261010.
     */
    private int level;
    /**
     * Rarity of generation, C's {@code race->rarity}: a larger value makes the monster less likely
     * to be chosen.
     *
     * <p>Field rarity coded before 261010, commented in full on 261010.
     */
    private int rarity;

    /**
     * The default display glyph and colour, C's {@code race->d_char} and {@code race->d_attr}
     * folded into one value.
     *
     * <p>Field adc coded before 261010, commented in full on 261010.
     */
    private AngbandDisplayCharacter adc;

    /**
     * Maximum population allowed on a level, C's {@code race->max_num}: normally {@code 100}, and
     * {@code 1} for a unique. C declares it {@code uint8_t}; here it is an {@code int} and
     * {@link #setMaxNum(int)} does not range-check it. It is zero until set: the constructor does
     * not assign it, and the loop over the races in {@code PlayerBirth.java} gives every race after
     * the first the cap of 100, or 1 if it has {@code RF_UNIQUE}.
     *
     * <p>Field maxNum coded before 261010, commented in full on 261020.
     */
    private int maxNum;
    /**
     * Population on the current level, C's {@code race->cur_num}. See {@link #setCurNum(int)}. It is
     * zero until set, and the loop over the races in {@code PlayerBirth.java} resets it to zero for
     * every race after the first.
     *
     * <p>Field curNum coded before 261010, commented in full on 261020.
     */
    private int curNum;
    
    /**
     * What the monster may drop on death, C's {@code race->drops}, in reverse file order, as C's
     * chain runs. C pushes each {@code drop:} and {@code drop-base:} line on the head of one chain,
     * and {@code MonsterGrammar.g4} pushes onto the front of one list in the same way, so the two
     * kinds are interleaved as they appeared. The assembler builds a {@code drop-base:} entry
     * without an object kind, which is how the two are told apart.
     *
     * <p>Field drops coded before 261010, commented in full on 261020.
     */
    private List<MonsterDrop> drops;

    /**
     * Companion races that may be generated with this monster, C's {@code race->friends}, in
     * reverse file order, as C's chain runs. {@link #friendsBase} is a separate list and is never
     * merged with this one. Each entry names its race as text until {@link #resolveFriends()}
     * points it at the race itself.
     *
     * <p>Field friends coded before 261010, commented in full on 261020.
     */
    private List<MonsterFriends> friends;
    /**
     * Companion base types that may be generated with this monster, C's {@code race->friends_base},
     * in reverse file order, as C's chain runs. Unlike {@link #friends} these are resolved when
     * parsed, as C does, because a base is always loaded before any race.
     *
     * <p>Field friendsBase coded before 261010, commented in full on 261020.
     */
    private List<MonsterFriendsBase> friendsBase;

    /**
     * The object kinds this monster can pose as, C's {@code race->mimic_kinds}, in reverse file
     * order, as C's chain runs. C wraps each kind in a {@code monster_mimic} record; here the list
     * holds the kinds directly.
     *
     * <p>Field mimicKinds coded before 261010, commented in full on 261020.
     */
    private List<ObjectKind> mimicKinds;

    /**
     * The shapes this monster can change into, C's {@code race->shapes}, in reverse file order, as
     * C's chain runs. Each entry holds its name until {@link #resolveShapes()} fills in a base or
     * a race.
     *
     * <p>Field shapes coded before 261010, commented in full on 261020.
     */
    private List<MonsterShape> shapes;
    /**
     * The number of shapes, C's {@code race->num_shapes}, which C increments once per
     * {@code shape:} line. The assembler passes {@code shapes.size()}, so this always equals the
     * size of {@link #shapes}.
     *
     * <p>Field numShapes coded before 261010, commented in full on 261010.
     */
    private int numShapes;

    /**
     * The player's accumulated lore about this monster. C keeps these records in the global
     * {@code l_list}, one per race, found by {@code get_lore}; here the record is a field of the
     * race. It is {@code null} until {@link #setLore(MonsterLore)} is called. The only caller that
     * runs today is {@code MonsterDataLoader.loadMonsters}, which gives every loaded race a blank
     * record, as C's {@code finish_parse_monster} does. {@code LoreGrammar.g4} also attaches a
     * record to the race named in each lore entry, but {@code LoreReader.parseWithResults} is a
     * parked stub that never opens the lore file, so that path is not reached yet. A race built by
     * hand, as the tests do, has {@code null} here until one is attached.
     *
     * <p>Field lore coded before 261010, commented in full on 261020, updated on 261228 for the name
     * of the {@code LoreReader} method.
     */
    private MonsterLore lore;

    /**
     * The colour-cycling animation driving this race's display glyph, resolved by group/cycle name
     * by the assembler before the constructor runs; {@code null} for a race whose glyph does not
     * animate. In C, the {@code color-cycle:} line calls {@code visuals_cycler_set_cycle_for_race}
     * at parse time.
     *
     * <p>Field colourCycle coded before 261010, commented in full on 261010, renamed from
     * {@code cycler} on 261230.
     */
    private ColourCycle colourCycle;

    /**
     * Build a fully-specified monster race from its parsed data-file fields. Every argument is
     * stored as given: nothing is validated, scaled or defaulted here (the assembler does the
     * defaulting), and the lists and flag sets are kept by reference, not copied. The lore record
     * is not an argument; attach it with {@link #setLore(MonsterLore)}. Friend and shape names are
     * still unresolved text, to be resolved by {@link #resolveFriends()} and
     * {@link #resolveShapes()}. The lists are stored in the order they are given, and the assembler
     * gives the drops, friends, friends-base, mimic, shapes and spell message lists in reverse file
     * order and the blows in file order, to match C (see the class block).
     *
     * <p>Constructor coded before 261010, commented in full on 261020.
     *
     * @param name          monster name
     * @param text          flavour text
     * @param plural        plural name form; the assembler passes {@code ""} when the data gives none
     * @param base          base type
     * @param averageHP     average hit points
     * @param ac            armour class
     * @param sleep         sleepiness
     * @param hearing       hearing acuity
     * @param smell         sense of smell
     * @param speed         base speed
     * @param light         emitted light radius
     * @param mexp          experience for killing
     * @param freqInnate    innate-attack frequency, as the "one in N" figure {@code 100 / pct}
     * @param freqSpell     spell frequency, as the "one in N" figure {@code 100 / pct}
     * @param spellPower    spell power
     * @param flags         set race flags
     * @param spells        castable spells
     * @param blow          melee blows, in file order
     * @param level         native level
     * @param rarity        rarity weighting
     * @param adc           display glyph/colour
     * @param spellMessages alternate spell messages, in reverse file order
     * @param drops         death drops, in reverse file order
     * @param friends       companion races, in reverse file order
     * @param friendsBase   companion base types, in reverse file order
     * @param mimicKinds    mimic object kinds, in reverse file order
     * @param shapes        shape names, in reverse file order
     * @param numShapes     number of shapes
     * @param colourCycle        colour-cycling animation for the display glyph, or {@code null} if it does
     *                      not animate
     */
    public MonsterRace(String name, String text, String plural, MonsterBase base,
                       int averageHP, int ac, int sleep, int hearing, int smell,
                       int speed, int light, int mexp, int freqInnate, int freqSpell,
                       int spellPower, Flag<MonsterRaceFlag> flags,
                       Flag<MonsterSpell> spells,
                       List<MonsterBlow> blow, int level, int rarity,
                       AngbandDisplayCharacter adc,
                       List<MonsterSpellText> spellMessages,
                       List<MonsterDrop> drops, List<MonsterFriends> friends,
                       List<MonsterFriendsBase> friendsBase,
                       List<ObjectKind> mimicKinds, List<MonsterShape> shapes, int numShapes,
                       ColourCycle colourCycle) {
        this.name = name;
        this.text = text;
        this.plural = plural;
        this.base = base;
        this.averageHP = averageHP;
        this.ac = ac;
        this.sleep = sleep;
        this.hearing = hearing;
        this.smell = smell;
        this.speed = speed;
        this.light = light;
        this.mexp = mexp;
        this.freqInnate = freqInnate;
        this.freqSpell = freqSpell;
        this.spellPower = spellPower;
        this.flags = flags;
        this.spells = spells;
        this.blow = blow;
        this.level = level;
        this.rarity = rarity;
        this.adc = adc;
        this.spellMessages = spellMessages;
        this.drops = drops;
        this.friends = friends;
        this.friendsBase = friendsBase;
        this.mimicKinds = mimicKinds;
        this.shapes = shapes;
        this.numShapes = numShapes;
        this.colourCycle = colourCycle;
    }

    /**
     * Attach this race's accumulated lore record. This is the Java stand-in for the allocation of
     * C's {@code l_list} at the end of {@code finish_parse_monster}, which gives every race a lore
     * record with room for {@code mon_blows_max} blows. {@code MonsterDataLoader.loadMonsters}
     * calls it once for each race that has no record yet. {@code LoreGrammar.g4} also calls it once
     * per lore entry, but {@code LoreReader.parseWithResults} is a parked stub that never opens the
     * lore file, so that call is not reached yet. A call replaces any record already attached rather
     * than filling it in, which C's {@code lore_parser} does not do: it fills
     * {@code l_list[race->ridx]} in place. Nothing checks the argument, so passing {@code null}
     * clears the record.
     *
     * <p>Function setLore coded before 261010, commented in full on 261020, updated on 261228 for the
     * name of the {@code LoreReader} method.
     *
     * @param lore the lore to attach
     */
    public void setLore(MonsterLore lore) {
        this.lore = lore;
    }

    /**
     * Returns this race's accumulated lore record. C's {@code get_lore} instead indexes a global
     * {@code l_list} array by {@code race->ridx}; this class stores the record directly on the race
     * as a field (see {@link #setLore(MonsterLore)}) rather than reproducing that lookup table, so
     * this accessor is a plain field read rather than a search.
     *
     * <p>C's {@code get_lore} ({@code mon-lore.c}) asserts that the race is not {@code NULL} and
     * always hands back a valid record, because {@code finish_parse_monster} allocates one for every
     * race. A race loaded through {@code MonsterDataLoader.loadMonsters} has the same guarantee.
     * For a race that has no record, such as one built by hand, this accessor never returns
     * {@code null}: it logs at fatal level and throws {@link IllegalStateException} naming the
     * race, so a caller fails here rather than later with a {@link NullPointerException}. Use
     * {@link #hasLore()} first where a missing record is expected.
     *
     * <p>Function getLore coded on 260903, commented in full on 261011.
     *
     * @return this race's lore record, never {@code null}
     * @throws IllegalStateException if no lore record has been attached to this race
     */
    @NotNull
    public MonsterLore getLore() {
        if (lore == null) {
            String msg = "No lore record attached to race " + name +
                    "; MonsterDataLoader.loadMonsters attaches one to every loaded race";
            logger.fatal(msg);
            throw new IllegalStateException(msg);
        }
        return lore;
    }

    /**
     * Test-only constructor producing a bare race with an empty flag set. Every other field keeps
     * its default ({@code null} or zero), so the race can be used for {@link #hasMonsterRaceFlag}
     * and for the setters, but not for anything that reads its lists or {@link #name}.
     *
     * <p>Constructor coded before 261010, commented in full on 261010.
     */
    @TestOnly
    public MonsterRace() {
        flags = new Flag<>(MonsterRaceFlag.class);
    }

    /**
     * Returns this race's flag set directly. Private and not called anywhere in this class; use
     * {@link #hasMonsterRaceFlag(MonsterRaceFlag)} to test a flag.
     *
     * <p>Function getFlags coded before 261010, commented in full on 261010.
     *
     * @return this race's set race flags
     */
    private Flag<MonsterRaceFlag> getFlags() {
        return flags;
    }

    /**
     * Test whether this race has a given race flag set — the port of C's {@code rf_has}. C's macro
     * expands to {@code flag_has_dbg}, which adds only a bounds check on the flag's byte offset
     * that an enum argument cannot violate, so this is a single {@link Flag#has} lookup.
     *
     * <p>Function hasMonsterRaceFlag coded before 261010, commented in full on 261010.
     *
     * @param flag the race flag to test
     * @return true if the flag is set on this race
     */
    public boolean hasMonsterRaceFlag(MonsterRaceFlag flag) {
        return flags.has(flag);
    }

    /**
     * Returns this race's name, C's {@code race->name}. {@code null} only for a race built with the
     * test-only constructor.
     *
     * <p>Function getName coded before 261010, commented in full on 261010.
     *
     * @return this race's name
     */
    public String getName() {
        return name;
    }

    /**
     * Resolve each companion ("friends") entry to its race by name, now that every race has loaded. A
     * {@code "same"} self-reference has already been substituted for this race's own name in the
     * assembler, so every entry here is a concrete race name resolved by a global lookup. This must
     * run as a second pass because a friend may name a race defined later in {@code monster.txt} (a
     * forward reference).
     *
     * <p>This is the friends half of the conversion loop in C's {@code finish_parse_monster}. C
     * tests for {@code "same"} (any case) there and points the entry at the race itself by
     * identity; every other name goes through {@code lookup_monster}, which takes an exact
     * case-insensitive match if there is one and otherwise the first race whose name contains the
     * text. Here the substitution happens earlier and the lookup is {@code lookupMonsterRace},
     * which has the same exact-then-substring rule, so the two agree whenever race names are unique
     * (the shipped {@code monster.txt} has no duplicate names). A pair of races sharing a name would
     * resolve a {@code "same"} friend to the <em>first</em> of them, where C would pick the one
     * being resolved.
     *
     * <p>A name that matches no race throws {@link IllegalArgumentException} from
     * {@link MonsterFriends#setRace(String)}, standing in for C's {@code quit_fmt}. Its message names
     * the missing friend but not the race that asked for it, which C's does.
     *
     * <p>Function resolveFriends coded before 261010, commented in full on 261010.
     */
    public void resolveFriends() {
        for (MonsterFriends f : friends) {
            f.setRace(f.getName());
        }
    }

    /**
     * Resolve each shape entry, now that every base and race has loaded. Each shape name is tried
     * first as a monster base (a generic, whole-family shapechange) and, failing that, as a specific
     * race; a name that is neither is a fatal data error. Like {@link #resolveFriends()} this is a
     * second pass, since a shape may name a race defined later in {@code monster.txt}.
     *
     * <p>This is the shape half of the conversion loop in C's {@code finish_parse_monster}. C looks
     * the base up at parse time, with {@code lookup_monster_base} (an exact, case-sensitive match
     * with no substring fallback), and in the second pass looks up a race with {@code lookup_monster}
     * only for a shape whose base came back {@code NULL}. Doing both lookups here gives the same
     * answer, because every base is loaded before the races. A shape that names a base ends with
     * its base set and its race {@code null}; a shape that names a race ends with its race set and
     * its base {@code null}. Both agree with C's zero-filled record.
     *
     * <p>A name that is neither throws {@link InvalidTokenFoundDuringParse}, standing in for C's
     * {@code quit_fmt}; as with {@link #resolveFriends()} the message omits the race that asked.
     *
     * <p>Function resolveShapes coded before 261010, commented in full on 261010.
     */
    public void resolveShapes() {
        for (MonsterShape s : shapes) {
            MonsterBase base = MonsterRegistry.lookupMonsterBase(s.getName());
            if (base == null) {
                MonsterRace race = MonsterRegistry.lookupMonsterRace(s.getName());
                if (race == null) {
                    String message = "Unknown shape name: " + s.getName();
                    throw new InvalidTokenFoundDuringParse(message);
                } else {
                    s.setRace(race);
                    s.setBase(null);
                }
            } else {
                s.setBase(base);
                s.setRace(null);
            }
        }
    }

    /**
     * Returns this race's native dungeon level, C's {@code race->level}, from the {@code depth:}
     * line.
     *
     * <p>Function getLevel coded before 261010, commented in full on 261010.
     *
     * @return this race's native dungeon depth/level
     */
    public int getLevel() {
        return level;
    }

    /**
     * Returns the light intensity this race radiates, C's {@code race->light}. The value is signed
     * and is read directly wherever C reads the field: a positive value lights the grids around the
     * monster, zero means it neither lights nor darkens, and a negative value darkens them. C treats
     * the magnitudes as distinct, so callers should compare rather than test for truth &mdash; the
     * lore code distinguishes {@code > 1}, {@code == 1}, {@code == -1} and {@code < -1}, while the
     * attack code counts a monster with {@code light > 0} as visible even when it is not otherwise
     * seen.
     *
     * <p>There is no clamping or scaling on either side: the parser stores the {@code light:} line's
     * integer as written, and a race whose entry omits the line keeps zero.
     *
     * <p>Function getLight coded on 260828, commented in full on 261010.
     *
     * @return the light radius this race emits, negative for a race that darkens its surroundings
     */
    public int getLight() {
        return light;
    }

    /**
     * Tests whether a lore record is attached to this race. C has no equivalent, because
     * {@code finish_parse_monster} gives every race a record, so this exists to let
     * {@code MonsterDataLoader.loadMonsters} and any caller that may see a hand-built race avoid the
     * {@link IllegalStateException} that {@link #getLore()} throws.
     *
     * <p>Function hasLore coded before 261011, commented in full on 261011.
     *
     * @return true if {@link #setLore(MonsterLore)} has attached a record that has not been cleared
     */
    public boolean hasLore() {
        return lore != null;
    }

    /**
     * Returns the colour this race's own colour cycle shows at a given animation frame, or
     * {@code null} if the race has no cycle. Java port of {@code visuals_cycler_get_attr_for_race}
     * ({@code ui-visuals.c}), which finds the cycle in a separate table by {@code race->ridx} and
     * answers {@code BASIC_COLORS} when there is none. Here the race holds its own cycle, and
     * {@link ColourCycle#getColour} wraps the frame onto it.
     *
     * <p>This does not test whether the race should animate. C's {@code do_animation}
     * ({@code ui-display.c}) makes that decision before it asks for the colour: only a visible monster
     * with {@code RF_ATTR_FLICKER} and without {@code RF_ATTR_MULTI} gets this far. When there is no
     * cycle, C goes on to the flicker table. {@code do_animation} is not ported, so only tests call
     * this method so far.
     *
     * <p>Function getColour(int) coded on 261230, commented in full on 261230.
     *
     * @param frame the animation frame, C's {@code flicker} counter
     * @return the colour to show at {@code frame}, or {@code null} if this race has no colour cycle
     */
    public ColourEnum getColour(int frame) {
        if (colourCycle == null)
            return null;

        return colourCycle.getColour(frame);
    }
}
