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

package uk.co.jackoftradesltd.middle.player;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.enums.MessageType;
import uk.co.jackoftradesltd.channel.messages.data.PlayerEventStatusUpdate;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.Message;
import uk.co.jackoftradesltd.middle.cave.Chunk;
import uk.co.jackoftradesltd.middle.cave.Loc;
import uk.co.jackoftradesltd.middle.effect.EffectSubTypeWrapper;
import uk.co.jackoftradesltd.middle.effect.EffectUtil;
import uk.co.jackoftradesltd.middle.enums.EffectEnum;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.game.event.projection.Source;
import uk.co.jackoftradesltd.middle.game.globals.registry.PlayerRegistry;
import uk.co.jackoftradesltd.middle.numerics.RandomValueUtils;
import uk.co.jackoftradesltd.middle.objects.Brand;
import uk.co.jackoftradesltd.middle.objects.KnownObject;
import uk.co.jackoftradesltd.middle.objects.Pile;
import uk.co.jackoftradesltd.middle.objects.Slay;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.player.enums.*;

import java.util.*;

/**
     * The player - the port of C's {@code struct player} (player.h), and the central mutable object of a
     * game in progress. It gathers everything about the current character: identity (race, class, name,
     * history), the birth and derived statistics, position and depth, resources (HP, SP, gold, food,
     * energy), the timed effects and options in force, the body plan and any assumed shape, the carried
     * gear, and the transient per-turn bookkeeping held in {@link PlayerUpkeep}.
     *
     * <p>The middle layer reaches the live player through the swappable
     * {@link uk.co.jackoftradesltd.middle.game.gameengine.GameState#getPlayer()} boundary rather than a global,
     * so there is exactly one player during play and a test can install its own.
     *
     * <p>Every field of C's {@code struct player} has a counterpart here, but not every one has an
     * accessor yet. {@code oldGrid}, {@code expFrac}, {@code food}, {@code diedFrom} and {@code noScore}
     * are set up by the constructor and cleared by {@link #wipe}, and nothing else reads or writes them,
     * because no ported code does either; they get their accessors when the code that uses them arrives.
     * No method in this class is a stub.
     *
     * <p>Several writers - {@link #setCurrentHP}, {@link #setExp} and {@link #setDepth} among them -
     * also forward the new value to {@link PlayerEventStatusUpdate}, the status cache the UI reads. C
     * has no counterpart, since its UI redraws from the struct. That cache is being replaced by messages
     * sent at redraw time (see {@code docs/implementation/260926_change_in_architecture_from_cache_to_messages.md}),
     * so those forwarding calls are expected to go.
     *
     * <p>Class Player coded before 260815, commented in full on 261008.
     *
     * @author Rowan Crowther
     */
public class Player {
    /**
     * Log destination for this class. It is used for one thing only: the fatal record written just
     * before the constructor and {@link #wipe} throw because no player race is loaded. C's
     * {@code player_init} points {@code p->race} at the head of the race list without checking it, so
     * this is the one condition where the port stops where C would carry on with a null race.
     *
     * <p>Field logger coded before 260815, commented in full on 261008.
     */
    private static final Logger logger = LogManager.getLogger();
    /**
     * The player's accumulated object knowledge ("runes") - the port of C's {@code p->obj_k}.
     *
     * <p>C types that field as a whole {@code struct object}, having nowhere else to hang a bag of
     * learned properties; this port gives it {@link KnownObject}, which carries the twelve fields
     * {@code obj_k} actually uses and none of the several dozen it does not. See that class for
     * why the split is safe.
     *
     * <p>Never null on a player that has just been built or wiped: the constructor and
     * {@link #wipe()} each allocate an empty {@code new KnownObject()}, which knows nothing, as C's
     * {@code init_player} ({@code player.c}) allocates {@code p->obj_k} with {@code object_new()}
     * and zero-filled {@code brands}, {@code slays} and {@code curses} arrays. Birth then replaces
     * it with a freshly initialized one, and {@link #setItemKnowledge} can replace or null it at any
     * time, so code that reaches through {@link #getItemKnowledge()} after such a call must not
     * assume it is present.
     *
     * <p>Field itemKnowledge coded before 260815, commented in full on 261010.
     */
    KnownObject itemKnowledge;
    /**
     * Current spell points (mana) - the port of C's {@code p->csp}.
     *
     * <p>Field curSp coded before 260815, commented in full on 261008.
     */
    private int curSp;
    /**
     * The player's race - the port of C's {@code p->race}.
     *
     * <p>Field race coded before 260815, commented in full on 261008.
     */
    private PlayerRace race;
    /**
     * The player's class - the port of C's {@code p->class}.
     *
     * <p>Field playerClass coded before 260815, commented in full on 261008.
     */
    private PlayerClass playerClass;
    /**
     * The player's current grid on the level - the port of C's {@code p->grid}.
     *
     * <p>Field grid coded before 260815, commented in full on 261008.
     */
    private Loc grid = Loc.zero;
    /**
     * The player's grid before leaving for an arena - the port of C's {@code p->old_grid}.
     *
     * <p>Field oldGrid coded before 260815, commented in full on 261008.
     */
    private Loc oldGrid = Loc.zero;
    /**
     * Number of sides on the player's hit die - the port of C's {@code p->hitdie}.
     *
     * <p>Field hitDie coded before 260815, commented in full on 261008.
     */
    private int hitDie;
    /**
     * Experience factor: the class/race multiplier applied to experience - the port of C's {@code p->expfact}.
     *
     * <p>Field expFact coded before 260815, commented in full on 261008.
     */
    private int expFact;
    /**
     * The character's age in years - the port of C's {@code p->age}.
     *
     * <p>Field age coded before 260815, commented in full on 261008.
     */
    private int age;
    /**
     * The character's height - the port of C's {@code p->ht}.
     *
     * <p>Field height coded before 260815, commented in full on 261008.
     */
    private int height;
    /**
     * The character's weight - the port of C's {@code p->wt}.
     *
     * <p>Field weight coded before 260815, commented in full on 261008.
     */
    private int weight;
    /**
     * Current gold - the port of C's {@code p->au}.
     *
     * <p>Field au coded before 260815, commented in full on 261008.
     */
    private long au;
    /**
     * Deepest dungeon level yet reached - the port of C's {@code p->max_depth}.
     *
     * <p>Field maxDepth coded before 260815, commented in full on 261008.
     */
    private int maxDepth;
    /**
     * Level that Word of Recall will return the player to - the port of C's {@code p->recall_depth}.
     *
     * <p>Field recallDepth coded before 260815, commented in full on 261008.
     */
    private int recallDepth;
    /**
     * Current dungeon depth - the port of C's {@code p->depth}.
     *
     * <p>Field depth coded before 260815, commented in full on 261008.
     */
    private int depth;
    /**
     * Highest character level yet attained - the port of C's {@code p->max_lev}.
     *
     * <p>Field maxLevel coded before 260815, commented in full on 261008.
     */
    private int maxLevel;
    /**
     * Current character level - the port of C's {@code p->lev}.
     *
     * <p>Field level coded before 260815, commented in full on 261008.
     */
    private int level;
    /**
     * Highest experience total yet held (never drained below) - the port of C's {@code p->max_exp}.
     *
     * <p>Field maxExp coded before 260815, commented in full on 261008.
     */
    private long maxExp;
    /**
     * Current experience - the port of C's {@code p->exp}.
     *
     * <p>Field exp coded before 260815, commented in full on 261008.
     */
    private long exp;
    /**
     * Fractional part of the current experience, scaled by 2^16 - the port of C's {@code p->exp_frac}.
     *
     * <p>Field expFrac coded before 260815, commented in full on 261008.
     */
    private int expFrac;
    /**
     * Maximum hit points - the port of C's {@code p->mhp}.
     *
     * <p>Field maxHP coded before 260815, commented in full on 261008.
     */
    private int maxHP;
    /**
     * Current hit points - the port of C's {@code p->chp}.
     *
     * <p>Field currentHP coded before 260815, commented in full on 261008.
     */
    private int currentHP;
    /**
     * Fractional part of the current hit points, scaled by 2^16 - the port of C's {@code p->chp_frac}.
     *
     * <p>Field chpFrac coded before 260815, commented in full on 261008.
     */
    private int chpFrac;
    /**
     * Maximum spell points (mana) - the port of C's {@code p->msp}.
     *
     * <p>Field maxSP coded before 260815, commented in full on 261008.
     */
    private int maxSP;
    /**
     * The player's real carried gear - the port of C's {@code p->gear}.
     *
     * <p>Field gear coded before 260815, commented in full on 261008.
     */
    private Pile gear;
    /**
     * Fractional part of the current spell points, scaled by 2^16 - the port of C's {@code p->csp_frac}.
     *
     * <p>Field cspFrac coded before 260815, commented in full on 261008.
     */
    private int cspFrac;
    /**
     * Current "maximal" stat values, before drain - the port of C's {@code p->stat_max}.
     *
     * <p>Field statMax coded before 260815, commented in full on 261008.
     */
    private HashMap<Stats, Integer> statMax;
    /**
     * Current "natural" stat values - the port of C's {@code p->stat_cur}.
     *
     * <p>Field statCur coded before 260815, commented in full on 261008.
     */
    private HashMap<Stats, Integer> statCur;
    /**
     * Tracks stats remapped by a temporary stat swap - the port of C's {@code p->stat_map}.
     *
     * <p>Field statMap coded before 260815, commented in full on 261008.
     */
    private HashMap<Stats, Stats> statMap;
    /**
     * Turns remaining on each timed effect - the port of C's {@code p->timed}.
     *
     * <p>Field timed coded before 260815, commented in full on 261008.
     */
    private Map<TimedEffect, Integer> timed;
    /**
     * Turns until a pending Word of Recall fires - the port of C's {@code p->word_recall}.
     *
     * <p>Field wordRecall coded before 260815, commented in full on 261008.
     */
    private int wordRecall;
    /**
     * Turns until a pending Deep Descent fires - the port of C's {@code p->deep_descent}.
     *
     * <p>Field deepDescent coded before 260815, commented in full on 261008.
     */
    private int deepDescent;
    /**
     * Current energy; the player acts once it reaches the action threshold - the port of C's {@code p->energy}.
     *
     * <p>Field energy coded before 260815, commented in full on 261008.
     */
    private int energy;
    /**
     * Total energy ever used, including resting - the port of C's {@code p->total_energy}.
     *
     * <p>Field totalEnergy coded before 260815, commented in full on 261008.
     */
    private long totalEnergy;
    /**
     * Number of player turns spent resting - the port of C's {@code p->resting_turn}.
     *
     * <p>Field restingTurn coded before 260815, commented in full on 261008.
     */
    private int restingTurn;
    /**
     * Current nutrition - the port of C's {@code p->food}.
     *
     * <p>Field food coded before 260815, commented in full on 261008.
     */
    private int food;
    /**
     * Non-zero while the player is temporarily showing ignored items - the port of C's {@code p->unignoring}.
     *
     * <p>Field unignoring coded before 260815, commented in full on 261008.
     */
    private int unignoring;
    /**
     * Bloodlust-coercion skip state for the next command - the port of C's {@code p->skip_cmd_coercion}.
     *
     * @see #getSkipCmdCoercion()
     *
     * <p>Field skipCmdCoercion coded before 260815, commented in full on 261008.
     */
    private int skipCmdCoercion;
    /**
     * Per-spell knowledge/learning flags - the port of C's {@code p->spell_flags}.
     *
     * <p>Field spellFlags coded before 260815, commented in full on 261008.
     */
    private List<Integer> spellFlags; // TODO: Change this once we know what we are dealing with
    /**
     * Order in which spells were learned - the port of C's {@code p->spell_order}.
     *
     * <p>Field spellOrder coded before 260815, commented in full on 261008.
     */
    private List<Integer> spellOrder; // TODO: Change this once we know what we are dealing with
    /**
     * The character's full name - the port of C's {@code p->full_name}.
     *
     * <p>Field fullName coded before 260815, commented in full on 261008.
     */
    private String fullName;
    /**
     * Cause of death - the port of C's {@code p->died_from}.
     *
     * <p>Field diedFrom coded before 260815, commented in full on 261008.
     */
    private String diedFrom;
    /**
     * The character's background history text - the port of C's {@code p->history}.
     *
     * <p>Field historyBirth coded before 260815, commented in full on 261008.
     */
    private String historyBirth;
    /**
     * The character's quest history - the port of C's {@code p->quests}.
     *
     * <p>Field quests coded before 260815, commented in full on 261008.
     */
    private ArrayList<Quest> quests;
    /**
     * Total-winner flag: set once the player has won the game - the port of C's {@code p->total_winner}.
     *
     * <p>Field totalWinner coded before 260815, commented in full on 261008.
     */
    private boolean totalWinner;
    /**
     * Cheating flags that disqualify the character from the score list - the port of C's {@code p->noscore}.
     *
     * <p>Field noScore coded before 260815, commented in full on 261008.
     */
    private int noScore;
    /**
     * True once the player has died - the port of C's {@code p->is_dead}.
     *
     * <p>Field isDead coded before 260815, commented in full on 261008.
     */
    private boolean isDead;
    /**
     * True while the player is in wizard mode - the port of C's {@code p->wizard}.
     *
     * <p>Field isWizard coded before 260815, commented in full on 261008.
     */
    private boolean isWizard;
    /**
     * Hit points gained at each level, one entry per level - the port of C's {@code p->player_hp}.
     *
     * <p>Field playerHP coded before 260815, commented in full on 261008.
     */
    private int[] playerHP;
    /**
     * Saved birth gold, used by quickstart when {@code birth_money} is off - the port of C's {@code p->au_birth}.
     *
     * <p>Field auBirth coded before 260815, commented in full on 261008.
     */
    private long auBirth;
    /**
     * Saved birth "natural" stat values, for quickstart - the port of C's {@code p->stat_birth}.
     *
     * <p>Field statsBirth coded before 260815, commented in full on 261008.
     */
    private HashMap<Stats, Integer> statsBirth;
    /**
     * Saved birth height, for quickstart - the port of C's {@code p->ht_birth}.
     *
     * <p>Field htBirth coded before 260815, commented in full on 261008.
     */
    private int htBirth;
    /**
     * Saved birth weight, for quickstart - the port of C's {@code p->wt_birth}.
     *
     * <p>Field wtBirth coded before 260815, commented in full on 261008.
     */
    private int wtBirth;
    /**
     * The player's option settings - the port of C's {@code p->opts}.
     *
     * <p>Field options coded before 260815, commented in full on 261008.
     */
    private PlayerOptions options;
    /**
     * The player's structured history log (see {@code player-history.c}) - the port of C's {@code p->hist}.
     *
     * <p>Field playerHistory coded before 260815, commented in full on 261008.
     */
    private PlayerHistory playerHistory;
    /**
     * The player's body plan, i.e. the equipment slots available - the port of C's {@code p->body}.
     *
     * <p>Field body coded before 260815, commented in full on 261008.
     */
    private PlayerBody body;
    /**
     * The player's current shape, if shapechanged - the port of C's {@code p->shape}.
     *
     * <p>Field shape coded before 260815, commented in full on 261008.
     */
    private PlayerShape shape;
    /**
     * The player's gear as currently known to the player - the port of C's {@code p->gear_k}.
     *
     * <p>Field gearKnown coded before 260815, commented in full on 261008.
     */
    private Pile gearKnown;
    /**
     * The player's known version of the current level - the port of C's {@code p->cave}.
     *
     * <p>Field cave coded before 260815, commented in full on 261008.
     */
    private Chunk cave;
    /**
     * The player's fully calculated state - the port of C's {@code p->state}.
     *
     * <p>Field state coded before 260815, commented in full on 261008.
     */
    private PlayerState state;
    /**
     * What the player can know of the calculated state - the port of C's {@code p->known_state}.
     *
     * <p>Field knownState coded before 260815, commented in full on 261008.
     */
    private PlayerState knownState;
    /**
     * Transient per-turn bookkeeping - the port of C's {@code p->upkeep}.
     *
     * <p>Field playerUpkeep coded before 260815, commented in full on 261008.
     */
    private PlayerUpkeep playerUpkeep;

    /**
     * Builds an empty player. The two comments below mark a real division: the first group is what
     * C's own initialization does — {@code init_player} ({@code player.c}) allocates the
     * upkeep and the timed-effect table and calls {@code options_init_defaults} — while the second
     * group sets fields C leaves to {@code mem_zalloc}. Java has no equivalent blanket zeroing for
     * the reference fields, and writing them out is what makes the starting state readable rather
     * than implied.
     *
     * <p>A player built here is not yet playable: the race, class, state, known state and shape
     * are null and the level is zero. Birth fills those in. {@link #itemKnowledge} is not among the
     * nulls: it is an empty {@code KnownObject}, the port of the allocation in {@code init_player}.
     *
     * <p>The race is null because C's is: {@code mem_zalloc} leaves {@code player->race} as
     * {@code NULL}, and C first sets it in {@code player_init} ({@code player-birth.c}), which
     * {@code PlayerBirth.playerInit} ports. So building a player does not depend on the race list
     * being loaded. Anything that reads the race, {@link #playerFlags} among them, needs a race set
     * first, exactly as C's {@code player_flags} needs {@code p->race}.
     *
     * <p>The body is the one exception to that independence: it is looked up in the registry, so a
     * player cannot be built before the bodies have been loaded.
     *
     * <p>Constructor Player coded before 260815, commented in full on 261010.
     *
     * @throws IllegalStateException if the player bodies have not been loaded
     */
    public Player() {
        // C initialization
        playerUpkeep = new PlayerUpkeep();
        timed = new HashMap<>();
        for (TimedEffect effect : TimedEffect.values()) {
            putTimed(effect, 0);
        }
        itemKnowledge = new KnownObject();
        options = new PlayerOptions();
        options.initDefaults();

        // Java initialization
        setBody(PlayerRegistry.lookupPlayerBody(0));
        // TO be changed to a chunk on level creation
        cave = null;
        gear = new Pile();
        gearKnown = new Pile();
        grid = Loc.zero;
        isDead = false;
        isWizard = false;
        knownState = null;
        oldGrid = Loc.zero;
        playerClass = null;
        playerHistory = new PlayerHistory();
        quests = new ArrayList<>();
        race = null;
        shape = null;
        statCur = new HashMap<>();
        statMax = new HashMap<>();
        statMap = new HashMap<>();
        statsBirth = new HashMap<>();
        for (Stats stat : Stats.values()) {
            if (stat == Stats.STAT_MAX || stat == Stats.STAT_NONE) continue;
            statsBirth.put(stat, 0);
            setStatMax(stat, 0);
            setCurrStatValue(stat, 0);
            statMap.put(stat, stat);
        }
        state = null;
        playerHP = new int[PlayerRegistry.PY_MAX_LEVEL + 1];
        spellFlags = new ArrayList<>();
        spellOrder = new ArrayList<>();
    }

    /**
     * Returns this player to a blank slate in place - the Java stand-in for the
     * {@code memset(p, 0, sizeof(struct player))} at the head of C's {@code player_init}
     * ({@code player-birth.c}), which {@code PlayerBirth.playerInit} calls first. C can wipe by
     * overwriting the struct; a Java caller holds a reference that a new object would never reach, so
     * every field is reset on the object it already has.
     *
     * <p>The body repeats the constructor's initialization - the C-initialized group, then the
     * Java-initialized reference fields - and then zeroes every other member: name, history, levels,
     * experience, hit points, spell points, gold, depths and the counters. Fields that have a setter
     * are reset through it, so the UI's status cache in {@link PlayerEventStatusUpdate} is zeroed along
     * with them.
     *
     * <p>The result is blank rather than ready. {@code playerInit} goes on to put the saved options
     * back, size the upkeep and the timed-effect table, replace the object knowledge, reset the
     * quests, and point the player at copies of C's default race and class and at the "normal"
     * shape. Until then the race, the class and the shape are {@code null} and the options are the defaults rather
     * than the player's own.
     *
     * <p>Clearing the race matches C, whose {@code memset} leaves {@code p->race} as {@code NULL}
     * for {@code player_init} to fill a few lines later. As with the constructor, the wipe does not
     * read the race list, but it does look up the body.
     *
     * <p>The object knowledge is replaced by a new, empty {@code KnownObject} rather than cleared in
     * place, so a reference taken from {@link #getItemKnowledge()} before the wipe no longer
     * belongs to the player afterwards.
     *
     * <p>Function wipe coded before 260815, commented in full on 261010.
     *
     * @throws IllegalStateException if the player bodies have not been loaded
     */
    public void wipe() {
        // C initialization
        playerUpkeep = new PlayerUpkeep();
        timed = new HashMap<>();
        for (TimedEffect effect : TimedEffect.values()) {
            putTimed(effect, 0);
        }
        itemKnowledge = new KnownObject();
        options = new PlayerOptions();
        options.initDefaults();

        // Java initialization
        setBody(PlayerRegistry.lookupPlayerBody(0));
        // TO be changed to a chunk on level creation
        cave = null;
        gear = new Pile();
        gearKnown = new Pile();
        grid = Loc.zero;
        isDead = false;
        isWizard = false;
        knownState = null;
        oldGrid = Loc.zero;
        playerClass = null;
        playerHistory = new PlayerHistory();
        quests = new ArrayList<>();
        race = null;
        shape = null;
        statCur = new HashMap<>();
        statMax = new HashMap<>();
        statMap = new HashMap<>();
        statsBirth = new HashMap<>();
        for (Stats stat : Stats.values()) {
            if (stat == Stats.STAT_MAX || stat == Stats.STAT_NONE) continue;
            statsBirth.put(stat, 0);
            setStatMax(stat, 0);
            setCurrStatValue(stat, 0);
            statMap.put(stat, stat);
        }
        state = null;
        playerHP = new int[PlayerRegistry.PY_MAX_LEVEL + 1];

        // other members
        fullName = null;
        diedFrom = null;
        historyBirth = null;
        level = 0;
        maxLevel = 0;
        this.setExp(0L);
        this.setMaxExp(0L);
        this.setMaxLevel(0);
        expFrac = 0;

        setCurrentHP(0);
        setPlayerMaxHP(0);
        chpFrac = 0;
        setCurSp(0);
        setMaxSP(0);
        cspFrac = 0;
        hitDie = 0;
        expFact = 0;

        age = 0;
        height = 0;
        weight = 0;
        setAU(0L);
        auBirth = 0;
        htBirth = 0;
        wtBirth = 0;

        maxDepth = 0;
        recallDepth = 0;
        setDepth(0);

        wordRecall = 0;
        deepDescent = 0;
        energy = 0;
        food = 0;
        unignoring = 0;
        skipCmdCoercion = 0;
        spellFlags = new ArrayList<>();
        spellOrder = new ArrayList<>();
        totalWinner = false;
        noScore = 0;

        totalEnergy = 0;
        restingTurn = 0;
    }

    /**
     * Sets the character's age in years — C's {@code p->age}.
     *
     * <p>Written at birth by {@code get_ahw} as {@code race->b_age + randint1(race->m_age)}
     * ({@code player-birth.c:356}), saved and restored across the birth "roller" by
     * {@code save_roller_data}/{@code load_roller_data} ({@code player-birth.c:153,196}), and read
     * back from a savefile by {@code rd_player} ({@code load.c:718}). Nothing in the game ages a
     * character after birth; the debug and stats-collection builds simply overwrite it
     * ({@code wiz-debug.c:31}, {@code main-stats.c:471}).
     *
     * <p>C's field is an {@code int16_t} ({@code player.h:518}) while the port uses {@code int}, so
     * the port accepts values C would wrap. No birth roll can reach that range — the largest
     * {@code b_age + m_age} in {@code p_race.txt} is the High-Elf's 130 — and no clamping is
     * applied here, because C applies none either.
     *
     * <p>Function setAge commented in full on 260902.
     *
     * @param age the age in years to store
     */
    public void setAge(int age) {
        this.age = age;
    }

    /**
     * Sets the player's remembered version of the current level - C's {@code p->cave}.
     *
     * <p>C allocates it in {@code prepare_next_level} ({@code generate.c:1241}), sized from the real
     * chunk, and replaces it on every level change; it is null before the first level is generated
     * and across the persistent-level swap. The port's level generation has not reached that point,
     * so nothing calls this yet and the field stays null - code that reads it has to cope with that.
     *
     * <p>Function setCave commented in full on 260827.
     *
     * @param cave the player's remembered level, or {@code null} between levels
     */
    public void setCave(Chunk cave) {
        this.cave = cave;
    }

    /**
     * Returns the player's current spell points - the port of reading C's {@code p->csp}: the mana
     * available to cast with now, against the ceiling of {@link #getMaxSP}. The fractional remainder
     * is held separately (see {@link #setCspFrac}) and is not included.
     *
     * <p>C holds the field as {@code int16_t} and the port as {@code int}; the writer is
     * {@link #setCurSp}.
     *
     * <p>Function getCurSp coded before 260815, commented in full on 261008.
     *
     * @return the player's current spell points
     */
    public int getCurSp() {
        return curSp;
    }

    /**
     * Sets the player's current spell points - the port of writing C's {@code p->csp}.
     *
     * <p>Nothing here clamps to the maximum. C does not either: the callers that lower the ceiling
     * are the ones that pull the current value down with it - {@code calc_mana}
     * ({@code player-calcs.c:1551}) caps it only when the maximum has just changed - so a caller
     * that writes a value above {@link #getMaxSP} gets exactly what it asked for.
     *
     * <p>Function setCurSp commented in full on 260901.
     *
     * @param curSp the new current spell points
     */
    public void setCurSp(int curSp) {
        this.curSp = curSp;

        // Cache the value
        PlayerEventStatusUpdate.updatePlayerStatusCurrentSP(this.curSp);
    }

    /**
     * Sets the fractional part of the current spell points - the port of writing C's
     * {@code p->csp_frac}.
     *
     * <p>The fraction is a sixteen-bit remainder carried alongside {@link #getCurSp} so that
     * regeneration of less than a whole point still accumulates. It is cleared, not carried, whenever
     * the current value is forced down to a new maximum.
     *
     * <p>Function setCspFrac commented in full on 260901.
     *
     * @param cspFrac the new fractional spell points, scaled by 2^16
     */
    public void setCspFrac(int cspFrac) {
        this.cspFrac = cspFrac;
    }

    /**
     * The player's race — the port of C's {@code p->race}.
     *
     * <p><b>The race is shared, not owned.</b> What comes back is the registry's own entry, held
     * once and pointed at by every character of that race, exactly as C's {@code p->race} points
     * into the {@code races} array. It is read-only in practice: writing through it would change the
     * race for every player and would outlive the character, so callers take what they need from it
     * — see {@code PlayerBirth.embody}, which copies the body rather than keeping the reference.
     *
     * <p>Can be {@code null}. A character is built in stages and the race is chosen partway through,
     * so code that runs during creation has to cope with not having one yet; C reaches the same
     * point with an {@code assert(p->race)} in {@code player_embody} ({@code player-birth.c:369}).
     *
     * <p>Function getRace commented in full on 260901.
     *
     * @return the player's race, or {@code null} before one has been chosen
     */
    public PlayerRace getRace() {
        return race;
    }

    /**
     * The shape the player is currently in — the port of C's {@code p->shape}.
     *
     * <p><b>The shape is shared, not owned.</b> What comes back is the registry's own entry, the
     * one {@link PlayerRegistry#lookupPlayerShape} hands out and every player of that form points
     * at, exactly as C's {@code p->shape} points into the {@code shapes} list. It describes the
     * form rather than this character's state, so nothing may be written through it: a shape's
     * contribution is read out and added to the calculated {@link PlayerState} by
     * {@link PlayerCalcs#calcShapechange}, never stored back.
     *
     * <p><b>"Normal" is a shape, not the absence of one.</b> C gives every character
     * {@code lookup_player_shape("normal")} in {@code player_init} ({@code player-birth.c}) and
     * returns them to it in {@code player_resume_normal_shape} ({@code player-util.c}), so the
     * question "is this player shapechanged?" is a name comparison and not a null test — ask
     * {@link #isShapeChanged}, which does exactly that.
     *
     * <p><b>Can be {@code null} in the port, where C's cannot.</b> The constructor and {@link #wipe}
     * leave the field null, and the only ported code that assigns one is
     * {@code PlayerBirth.playerInit}, which sets "normal". So a player that has been through birth
     * initialization has a shape, and one that has not — a test fixture, or a player just wiped — does
     * not. C only ever sees a null shape while loading a save, and treats that as a corrupt file
     * ({@code load.c}). Callers here have to guard, and the ported readers do — see
     * {@link PlayerCalcs#calcShapechange}, which returns the totals untouched, the shape branches of
     * {@code PlayerKnowledge.equipLearnOnDefend}, {@code equipLearnOnRangedAttack} and
     * {@code equipLearnOnMeleeAttack}, and {@link #isShapeChanged}.
     *
     * <p>Function getShape commented in full on 260901, rewritten on 261008 now that
     * {@code PlayerBirth.playerInit} assigns the normal shape.
     *
     * @return the player's current shape, or {@code null} while none has been set
     */
    public PlayerShape getShape() {
        return shape;
    }

    /**
     * Sets the player's body — the equipment slots they can wear things in, the port of C's
     * {@code p->body}.
     *
     * <p><b>The body passed in must belong to this player alone.</b> C has no equivalent setter
     * because {@code p->body} is an embedded struct rather than a pointer, so its assignment in
     * {@code player_embody} ({@code player-birth.c}) copies by construction. In Java the field
     * is a reference, and that safety has to be supplied by the caller: pass a
     * {@link PlayerBody#copy} of a race's template, never the template itself, or every character of
     * the race ends up wearing the same equipment and writing into the registry's data.
     *
     * <p>Three callers: {@code PlayerBirth.embody}, which passes a copy of the race's body once the
     * race is known, and the constructor and {@link #wipe()}, which each pass
     * {@code PlayerRegistry.lookupPlayerBody(0)} — that copies before handing the body back — so a
     * player has a body of their own before {@code embody} replaces it.
     *
     * <p><b>Side effect with no C counterpart.</b> A non-null body also has its slot count pushed to
     * the character sheet through {@link PlayerEventStatusUpdate#updatePlayerCharSheetBodyCount}; see
     * {@link PlayerBody#setSlots} for why. A {@code null} body is stored and nothing is pushed.
     *
     * <p>Function setBody commented in full on 260901, callers and sheet push corrected on 261017.
     *
     * @param body the player's own body, not a shared template, or {@code null}
     */
    public void setBody(PlayerBody body) {
        this.body = body;
        
        if (body == null)
            return;
        
        PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(body.getCount());
    }

    /**
     * Returns how many turns remain on a timed effect - the port of reading C's {@code p->timed[idx]}.
     * An effect the player is not under reads as {@code 0}, matching C's zeroed slot.
     *
     * <p>Function getTimedEffect coded before 260815, commented in full on 261008.
     *
     * @param timedEffect the timed effect to query
     * @return the turns remaining on the effect, or {@code 0} if the player is not under it
     */
    @CheckReturnValue
    @Contract(pure = true)
    public int getTimedEffect(@NotNull TimedEffect timedEffect) {
        return timed.getOrDefault(timedEffect, 0);
    }

    /**
     * Returns the player's known version of the current level - the port of reading C's
     * {@code p->cave}. It is what the player has seen and remembers, not the real level the monsters
     * and objects live in; the real one is held by
     * {@link uk.co.jackoftradesltd.middle.game.gameengine.GameState}.
     *
     * <p>Null until level generation assigns one with {@link #setCave}, which nothing does yet, so
     * code that reads it has to cope with that.
     *
     * <p>Function getCave coded before 260815, commented in full on 261008.
     *
     * @return the player's remembered level, or {@code null} before one has been assigned
     */
    public Chunk getCave() {
        return cave;
    }

    /**
     * Returns the player's transient per-turn bookkeeping - the port of reading C's {@code p->upkeep}:
     * the pending update and redraw flags, the resting counter, the running state, and the pack and
     * quiver arrays. C's own comment calls these temporary player-related values.
     *
     * <p>Never null after construction. The object is mutable and live, and {@link #setUpkeep}
     * replaces it wholesale.
     *
     * <p>Function getPlayerUpkeep coded before 260815, commented in full on 261008.
     *
     * @return the player's per-turn bookkeeping, shared with this instance
     */
    public PlayerUpkeep getPlayerUpkeep() {
        return playerUpkeep;
    }

    /**
     * Returns the player's body plan - the port of reading C's {@code p->body}: the equipment slots
     * the character can wear things in. C embeds the struct in the player; the port holds a reference,
     * so what comes back is this player's own body and not a shared template (see {@link #setBody}).
     *
     * <p>Function getPlayerBody coded before 260815, commented in full on 261008.
     *
     * @return the player's body plan
     */
    public PlayerBody getPlayerBody() {
        return body;
    }

    /**
     * Reports whether the player is currently in a non-normal shape - the port of C's
     * {@code player_is_shapechanged} ({@code player-util.c}), which is
     * {@code streq(p->shape->name, "normal") ? false : true}. A shapechanged player is confined to
     * floor items during item selection (see
     * {@link uk.co.jackoftradesltd.middle.game.gameengine.Command#getItem}).
     *
     * <p><b>Deliberate divergence: a null shape answers {@code false}.</b> C reads
     * {@code p->shape->name} with no guard, because every C player has a shape from {@code player_init}
     * onwards and a missing one is a corrupt savefile. The port's player can lack one: the constructor
     * and {@link #wipe} leave the field null and only {@code PlayerBirth.playerInit} assigns
     * "normal" (see {@link #getShape}). Without the guard this would throw on a player that has not
     * been through that call; with it, "no shape" reads as "not shapechanged", which is what a
     * normal-shaped player answers.
     *
     * <p>Function isShapeChanged coded before 260815, commented in full on 261008, rewritten after the
     * earlier text attributed a {@code p->shape &&} guard to C.
     *
     * @return {@code true} when the player has a shape whose name is anything other than
     * {@code "normal"}; {@code false} when the shape is {@code "normal"} or unset
     */
    public boolean isShapeChanged() {
        if (shape != null)
            return !shape.getName().equals("normal");
        return false;
    }

    /**
     * Tests whether a player flag is set on the player's calculated {@link PlayerState} - the port of
     * C's {@code player_has(p, flag)} macro, which is {@code pf_has(p->state.pflags, flag)}. Because the
     * flags live on the derived state, this reflects the player after race, class and equipment
     * contributions have been folded in.
     *
     * <p>Throws a {@link NullPointerException} while the state is {@code null}, that is before the
     * first bonus calculation; C's embedded state is zero-filled by then and would answer false.
     *
     * <p>Function hasPlayerFlag coded before 260815, commented in full on 261008.
     *
     * @param flag the player flag to test for
     * @return {@code true} if the flag is set on the current player state
     */
    @CheckReturnValue
    @Contract(pure = true)
    public boolean hasPlayerFlag(@NotNull PlayerFlag flag) {
        return state.hasPFlag(flag);
    }

    /**
     * Tests whether an object flag is set on the player's calculated {@link PlayerState} - the port of
     * C's {@code player_of_has} ({@code player-util.c}), which is {@code of_has(p->state.flags, flag)}.
     * The flags are the ones {@code calc_bonuses} gathered: the innate flags from {@link #playerFlags},
     * those the carried gear grants, and those duplicated by running timed effects
     * ({@link #flagsTimed}).
     *
     * <p>Throws a {@link NullPointerException} while the state is {@code null}, that is before the
     * first bonus calculation.
     *
     * <p>Function hasObjectFlag coded before 260815, commented in full on 261008.
     *
     * @param flag the object flag to test
     * @return {@code true} if the player's calculated state carries the given object flag
     */
    public boolean hasObjectFlag(@NotNull ObjectFlag flag) {
        return state.hasOFlag(flag);
    }

    /**
     * Returns the radius of the light the player currently sheds, read from the calculated
     * {@link PlayerState} - the port of C's {@code p->state.cur_light}.
     *
     * <p>Throws a {@link NullPointerException} while the state is {@code null}, that is before the
     * first bonus calculation.
     *
     * <p>Function getStateLight coded before 260815, commented in full on 261008.
     *
     * @return the current light radius
     */
    @CheckReturnValue
    @Contract(pure = true)
    public int getStateLight() {
        return state.getCurLight();
    }

    /**
     * Returns how many turns remain on a timed effect, answering with a caller-chosen figure when the
     * effect has no entry at all - the port of reading C's {@code p->timed[idx]} for a caller that
     * wants to name the value an absent slot stands for.
     *
     * <p>C's {@code timed} is a fixed array with a slot for every effect, so nothing can be missing
     * there. The port holds a {@link java.util.HashMap}, and the constructor seeds it with a zero for
     * every {@link TimedEffect}, so in a live character nothing is missing here either and
     * {@code defaultValue} is never reached. It exists for the half-built character - a test fixture
     * that populates the map itself - which would otherwise read an absent key. Passing {@code 0}, as
     * {@link PlayerTimed#playerDecTimed} does, makes this exactly {@link #getTimedEffect}.
     *
     * <p>The value is a turn count, and callers compare it against zero rather than test for
     * presence: an effect that is not running is a zero in its slot, not a missing slot.
     *
     * <p>Function getTimedEffectOrDefault coded on 260901, commented in full on 260901.
     *
     * @param timedEffect  the timed effect to query
     * @param defaultValue the figure to answer with when the effect has no entry
     * @return the turns remaining on the effect, or {@code defaultValue} when it has no entry
     */
    public int getTimedEffectOrDefault(@NotNull TimedEffect timedEffect, int defaultValue) {
        return timed.getOrDefault(timedEffect, defaultValue);
    }

    /**
     * Writes a timed effect's turn count directly - the port of C's bare
     * {@code p->timed[idx] = value} assignment, as made by {@code calc_bonuses}
     * ({@code player-calcs.c}) when a stun cancels fast casting, by {@code mon-util.c} when a hit on a
     * monster ends covered tracks, and by {@code player_generate} ({@code player-birth.c}) to start a
     * character well fed.
     *
     * <p>This is deliberately not {@link PlayerTimed#setTimed}. The C sites that assign the slot
     * outright are the ones that must not run the timed-effects machinery: no grade message, no
     * notification, no disturb, and none of the redraw or update flags the effect declares.
     * {@code calc_bonuses} is the clearest case - it is already inside an update, so announcing the
     * change or asking for another recalculation would be wrong. Every ordinary route into an effect
     * goes through {@link PlayerTimed#setTimed}, {@link PlayerTimed#incTimed} or
     * {@link PlayerTimed#playerDecTimed(Player, TimedEffect, int, boolean, boolean)}, which do all of
     * that.
     *
     * <p>Nothing is validated here, exactly as in C: the count is stored as given, and the caller owns
     * the decision that it is a sensible one. The one side effect is not C's: storing
     * {@link TimedEffect#TMD_IMAGE} also refreshes the UI's cached hallucination flag in
     * {@link PlayerEventStatusUpdate}, and no other effect has a cache entry.
     *
     * <p>Function putTimed coded before 260815, commented in full on 261008.
     *
     * @param timedEffect the timed effect to write
     * @param value       the turn count to store
     */
    public void putTimed(@NotNull TimedEffect timedEffect, int value) {
        timed.put(timedEffect, value);

        // cache hallucination value if TMD_IMAGE
        if (timedEffect == TimedEffect.TMD_IMAGE)
            PlayerEventStatusUpdate.updatePlayerStatusPlayerHallucinating(value != 0);
    }

    /**
     * Returns one of the player's current "natural" stat values - the port of reading C's
     * {@code p->stat_cur[stat]}. This is the drained value: it starts equal to the maximum and falls
     * below it while the stat is damaged, so it is the figure everything the character can actually
     * do is computed from ({@link PlayerCalcs} feeds it through
     * {@link PlayerUtils#modifyStatValue} to reach the state's {@code statUse}).
     *
     * <p>Values use the C encoding: 3 to 18 for the ordinary range, then {@code 18 + percentile} for
     * the exceptional range, up to {@code 18 + 100} (118, displayed as 18/100). Nothing is scaled or
     * clamped on the way out.
     *
     * <p>Where C subscripts a zeroed array, the port reads a map, so a stat never written at birth
     * would fail here rather than reading as zero. Every stat is populated during birth, so this is
     * a difference in failure mode, not in behaviour; the same applies to {@code STAT_NONE} and
     * {@code STAT_MAX}, which have no slot in C either.
     *
     * <p>Function getCurStatValue coded before 260815, commented in full on 261008.
     *
     * @param stat the stat to read; one of the five real stats, not {@code STAT_NONE} or
     *             {@code STAT_MAX}
     * @return the current natural value of that stat
     */
    public int getCurStatValue(Stats stat) {
        return statCur.get(stat);
    }

    /**
     * Tests whether one of the player's options is enabled - the port of C's {@code OPT(player, opt)}
     * macro, which reads the player's option table.
     *
     * <p>Function opt coded before 260815, commented in full on 261008.
     *
     * @param type the option to test
     * @return {@code true} if the option is set
     */
    @CheckReturnValue
    @Contract(pure = true)
    public boolean opt(@NotNull PlayerOptionEnum type) {
        return options.has(type);
    }

    /**
     * Returns the bloodlust-coercion skip state - the port of C's {@code p->skip_cmd_coercion}. A
     * non-zero value tells
     * {@link uk.co.jackoftradesltd.middle.game.gameengine.CommandProcessor#processCommand} to skip the
     * bloodlust attack substitution on the player's next energy-using command: {@code 1} marks it
     * tentatively (pending whether the command is cancelled), {@code 2} confirms it.
     *
     * <p>Function getSkipCmdCoercion coded before 260815, commented in full on 261008.
     *
     * @return the current skip state (0 none, 1 tentative, 2 confirmed)
     */
    public int getSkipCmdCoercion() {
        return skipCmdCoercion;
    }

    /**
     * Sets the bloodlust-coercion skip state (see {@link #getSkipCmdCoercion()}) - the port of writing
     * C's {@code p->skip_cmd_coercion}.
     *
     * <p>Function setSkipCmdCoercion coded before 260815, commented in full on 261008.
     *
     * @param skipCmdCoercion the new skip state (0 none, 1 tentative, 2 confirmed)
     */
    public void setSkipCmdCoercion(int skipCmdCoercion) {
        this.skipCmdCoercion = skipCmdCoercion;
    }

    /**
     * Returns one of the player's current "maximal" stat values - the port of reading C's
     * {@code p->stat_max[stat]}. This is the value before any drain, so it never sits below the
     * matching current value: {@link #playerStatInc} drags it up whenever a gain takes the current value
     * past it, and only a permanent drain ({@link #statDec}) lowers it. Restoring a stat means
     * copying this back over the current value.
     *
     * <p>Values use the same encoding as {@link #getCurStatValue}: 3 to 18, then
     * {@code 18 + percentile} up to {@code 18 + 100}, and the same map-versus-array caveat applies
     * to an unwritten stat.
     *
     * <p>Function getMaxStatValue coded before 260815, commented in full on 261008.
     *
     * @param stat the stat to read; one of the five real stats, not {@code STAT_NONE} or
     *             {@code STAT_MAX}
     * @return the maximal value of that stat, before drain
     */
    public int getMaxStatValue(Stats stat) {
        return statMax.get(stat);
    }

    /**
     * Returns the player's maximum spell points - the port of reading C's {@code p->msp}. Zero for a
     * character with no spell realm, which is how C tests for one: {@code calc_bonuses}
     * ({@code player-calcs.c}) raises {@code PF_NO_MANA} when it is zero. The writer is
     * {@link #setMaxSP}.
     *
     * <p>Function getMaxSP coded before 260815, commented in full on 261008.
     *
     * @return the player's maximum spell points
     */
    public int getMaxSP() {
        return maxSP;
    }

    /**
     * Sets the player's maximum spell points - the port of writing C's {@code p->msp}.
     *
     * <p>This is the ceiling only; it does not touch {@link #setCurSp} or {@link #setCspFrac}, which
     * {@code calc_mana} writes separately when the new ceiling has dropped below what the player is
     * carrying.
     *
     * <p>Function setMaxSP commented in full on 260901.
     *
     * @param maxSP the new maximum spell points
     */
    public void setMaxSP(int maxSP) {
        this.maxSP = maxSP;

        // Cache the value
        PlayerEventStatusUpdate.updatePlayerStatusMaxSP(this.maxSP);
    }

    /**
     * Returns the player's class - the port of reading C's {@code p->class}. C holds a pointer into
     * the shared class list; the port holds whatever {@link #setClass} was given, normally a private
     * copy (see {@link PlayerClass#copy}).
     *
     * <p>Null on a player that has just been constructed or wiped, until {@code PlayerBirth.playerInit}
     * or {@link #setClass} assigns one.
     *
     * <p>Function getPlayerClass coded before 260815, commented in full on 261008.
     *
     * @return the player's class, or {@code null} before one has been assigned
     */
    public PlayerClass getPlayerClass() {
        return playerClass;
    }

    /**
     * Returns the player's current energy - the port of reading C's {@code p->energy}. It builds up
     * with the player's speed each game turn, and the player acts once it reaches
     * {@code z_info->move_energy}, the test in {@code run_game_loop} ({@code game-world.c}). C holds
     * the field as {@code int16_t} and the port as {@code int}; the writer is {@link #setEnergy}.
     *
     * <p>Function getEnergy coded before 260815, commented in full on 261008.
     *
     * @return the player's current energy
     */
    public int getEnergy() {
        return energy;
    }

    /**
     * Sets the player's current energy - the port of writing C's {@code p->energy}. Nothing is clamped
     * here, as in C; the game loop and the commands that spend energy own the arithmetic.
     *
     * <p>Function setEnergy coded before 260815, commented in full on 261008.
     *
     * @param energy the new energy value
     */
    public void setEnergy(int energy) {
        this.energy = energy;
    }

    /**
     * Returns whether the player has died - the port of reading C's {@code p->is_dead}. The writer is
     * {@link #setIsDead}; a new or wiped player is alive.
     *
     * <p>Function isDead coded before 260815, commented in full on 261008.
     *
     * @return {@code true} once the player has died
     */
    public boolean isDead() {
        return isDead;
    }

    /**
     * Reports whether the timed-effect table holds an entry for an effect at all. This has no
     * counterpart in C, where {@code p->timed} is an array of {@code TMD_MAX} slots and every effect
     * therefore always has one; it is the port's guard over a {@link java.util.HashMap} which, in a
     * character assembled by hand, could be missing a key.
     *
     * <p>Presence is not the same question as "is the effect running". A seeded table contains every
     * effect with a count of zero, so this answers {@code true} for effects the player is not under.
     * The call sites in {@link PlayerTimed} pair it with a {@code getTimedEffect(...) != 0} test for
     * that reason.
     *
     * <p>Function playerTimedContains coded on 260901, commented in full on 260901.
     *
     * @param timedEffect the timed effect to look for
     * @return {@code true} when the table has an entry for the effect, whatever its count
     */
    public boolean playerTimedContains(TimedEffect timedEffect) {
        return timed.containsKey(timedEffect);
    }

    /**
     * Reports whether the player has a timed-effect table at all. Like {@link #playerTimedContains}
     * this has no counterpart in C, where {@code p->timed} is an array embedded in the player struct
     * and cannot be absent; here it is a {@link java.util.HashMap} reference, which a character built
     * without the constructor's seeding leaves null.
     *
     * <p>It is the outermost of the three guards {@link PlayerTimed} stacks - table present, then
     * entry present, then count non-zero - and answering {@code true} says nothing about whether any
     * effect is running.
     *
     * <p>Function playerHasTimed coded on 260901, commented in full on 260901.
     *
     * @return {@code true} when the timed-effect table has been created
     */
    public boolean playerHasTimed() {
        return timed != null;
    }

    /**
     * Returns the player's calculated state - the port of reading C's {@code p->state}: the figures
     * play is resolved with (blows, skills, speed, resistances, flags), as opposed to the base values
     * held on the player itself. The pass that computes it is {@link PlayerCalcs}, and the writer is
     * {@link #setState}.
     *
     * <p>Null until the first bonus calculation.
     *
     * <p>Function getPlayerState coded before 260815, commented in full on 261008.
     *
     * @return the player's calculated state, or {@code null} before the first calculation
     */
    public PlayerState getPlayerState() {
        return state;
    }

    /**
     * Returns the running total of energy the player has ever used - the port of reading C's
     * {@code p->total_energy}, which counts resting as well. C holds it as {@code uint32_t} and the
     * port as {@code long}, since an {@code int} would go negative halfway through C's range; the
     * writer is {@link #setTotalEnergy}.
     *
     * <p>Function getTotalEnergy coded before 260815, commented in full on 261008, updated on 261227
     * when the type became {@code long}.
     *
     * @return the running total of energy the player has ever used
     */
    public long getTotalEnergy() {
        return totalEnergy;
    }

    /**
     * Sets the running total of energy the player has ever used - the port of writing C's
     * {@code p->total_energy}. C adds each command's energy cost to it in
     * {@code process_player_cleanup} ({@code game-world.c}), which tracks the game's overall pace.
     *
     * <p>Function setTotalEnergy coded before 260815, commented in full on 261008.
     *
     * @param totalEnergy the new cumulative energy total
     */
    public void setTotalEnergy(long totalEnergy) {
        this.totalEnergy = totalEnergy;
    }

    /**
     * Returns the player's current grid on the level - the port of reading C's {@code p->grid}. It
     * starts at {@code Loc.zero}, which means nothing until a level has placed the player.
     *
     * <p>Function getGrid coded before 260815, commented in full on 261008.
     *
     * @return the player's current grid
     */
    public Loc getGrid() {
        return grid;
    }

    /**
     * Returns the player's current dungeon depth - the port of reading C's {@code p->depth}, in
     * levels, with {@code 0} the town. The writer is {@link #setDepth}.
     *
     * <p>Function getDepth coded before 260815, commented in full on 261008.
     *
     * @return the player's current dungeon depth (0 = town)
     */
    public int getDepth() {
        return depth;
    }

    /**
     * Sets the player's current dungeon depth - the port of writing C's {@code p->depth}. Nothing is
     * clamped, as in C; {@link #updateDungeonDepth} is what raises the deepest-reached mark once the
     * new level has been entered. The new depth is also forwarded to the UI's status cache in
     * {@link PlayerEventStatusUpdate}, which C has no counterpart for.
     *
     * <p>Function setDepth coded before 260815, commented in full on 261008.
     *
     * @param depth the new depth (0 = town)
     */
    public void setDepth(int depth) {
        this.depth = depth;

        // Update cached value
        PlayerEventStatusUpdate.updatePlayerStatusDepth(depth);
    }

    /**
     * Drains one stat by a single step, the way a monster's attack or a poison does, and optionally
     * makes the loss permanent. Ports {@code player_stat_dec} ({@code player.c:171}).
     *
     * <p>The scale is the stretched one described on {@link #playerStatInc}: 3 to 18 are the
     * ordinary values, and 19 to 118 hold the percentile tail. A drain takes ten points off the
     * tail, drops to 18 from anywhere inside the tail's bottom ten, or takes one point off the plain
     * part - so the expensive percentile points go quickly and the cheap ones slowly, which is the
     * reverse of how they were gained. Three is the floor and there is no branch that leaves it.
     *
     * <p>A temporary drain moves the current value and leaves the maximum, which is what lets the
     * character recover the ground later. A permanent one moves both, by the same rules applied
     * independently - the two need not fall by the same amount, since they can be sitting in
     * different bands.
     *
     * <p><b>The permanent flag replaces the answer rather than adding to it, and this matters.</b>
     * C computes {@code res} from the current value, then, when {@code permanent}, overwrites it
     * with the comparison on the maximum. So a permanent drain of a character whose maximum is
     * already at the floor of 3 reports no change and writes nothing back - even if the current
     * value would have moved. That looks like a bug and is not treated as one here: it is the
     * behaviour the C has, and a character with a maximum of 3 has nothing left to lose anyway,
     * since the current value cannot exceed it.
     *
     * <p>Nothing is written unless the answer is {@code true}. The two values are then stored as a
     * pair, which is harmless in the temporary case because the maximum was never modified.
     * {@code PU_BONUS} is raised so everything derived from the stat recomputes, and
     * {@code PR_STATS} so the stat panel repaints.
     *
     * <p>Unlike {@link #playerStatInc}, whose answer means "a gain was attempted", this one means
     * what it says: the stat actually moved.
     *
     * <p>Function statDec coded on 260831, commented in full on 260831.
     *
     * @param stat      the stat to drain
     * @param permanant whether the maximum falls as well as the current value
     * @return {@code true} if the stat was changed, {@code false} if it was already as low as this
     * call can take it
     */
    public boolean statDec(Stats stat, boolean permanant) {
        int cur = statCur.get(stat);
        int max = statMax.get(stat);

        if (cur > 18 + 10)
            cur -= 10;
        else if (cur > 18)
            cur = 18;
        else if (cur > 3)
            cur -= 1;

        boolean res = (cur != statCur.get(stat));

        if (permanant) {
            if (max > 18 + 10)
                max -= 10;
            else if (max > 18)
                max = 18;
            else if (max > 3)
                max -= 1;
            res = (max != statMax.get(stat));
        }
        
        if (res) {
            setCurrStatValue(stat, cur);
            setStatMax(stat, max);
            getPlayerUpkeep().updateOn(PlayerUpdateEnum.PU_BONUS);
            getPlayerUpkeep().setRedrawFlagsOn(PlayerRedraw.PR_STATS);
        }

        return res;
    }

    /**
     * Returns the player's current hit points - the port of reading C's {@code p->chp}, against the
     * ceiling of {@link #getMaxHP}. The fractional remainder is held separately (see
     * {@link #setChpFrac}) and is not included. The writer is {@link #setCurrentHP}.
     *
     * <p>Function getCurrentHP coded before 260815, commented in full on 261008.
     *
     * @return the player's current hit points
     */
    public int getCurrentHP() {
        return currentHP;
    }

    /**
     * Returns the player's current experience total, the port of C's {@code p->exp}. This is the
     * drainable figure: it is what {@link #playerExpLose} reduces and what {@link #adjustLevel} clamps
     * to {@link PlayerRegistry#PY_MAX_EXP}, and it may sit below {@code maxExp} after a drain.
     *
     * <p>The fractional part held in {@code expFrac} is not included.</p>
     *
     * <p>Function getExp coded before 260831, commented in full on 260831.</p>
     *
     * @return the player's current experience points
     */
    public long getExp() {
        return exp;
    }
    
    /**
     * Returns the player's history ledger, the port of C's {@code p->hist}. This is the running log
     * of notable events - birth, levels gained, uniques slain, artifacts found or missed, and the
     * player's own notes - and not the block of background text rolled at birth, which is C's
     * {@code p->history} and a different thing entirely.
     *
     * <p>The ledger is built by the constructor and never replaced, so this never answers
     * {@code null}; C reaches the same state the long way round, {@code history_add_full} calling
     * {@code history_init} whenever it finds no array. The ledger itself is mutable, and
     * {@link PlayerHistory#addEntry} is the only thing that writes to it.</p>
     *
     * <p>Function getPlayerHistory coded before 260901, commented in full on 260901.</p>
     *
     * @return the player's history ledger, never {@code null}
     */
    public PlayerHistory getPlayerHistory() {
        return playerHistory;
    }

    /**
     * Returns the known counterparts of the player's carried gear, the port of C's
     * {@code p->gear_k}. Each entry is the known half of an object in {@link #getGear} - the picture
     * of it the player's rune knowledge entitles them to see - and the two lists are held in step,
     * so an object and its knowledge are found at the same position.
     *
     * <p>The list is built by the constructor and never replaced, so this never answers
     * {@code null}. It is the live list rather than a copy, and the gear operations in
     * {@link uk.co.jackoftradesltd.middle.objects.ObjectUtils} write to it through this accessor:
     * {@code gearInsertEnd} appends the object's known half beside it, and the absorbing half of
     * {@code combinePack} removes a merged object's known half before dropping the object. Adding
     * to it anywhere else would put the two lists out of step, which is what C's
     * {@code obj->known} pointer makes impossible and this pairing does not.</p>
     *
     * <p>Function getGearKnown coded before 260901, commented in full on 260901.</p>
     *
     * @return the known counterparts of the carried gear, never {@code null}
     */
    public Pile getGearKnown() {
        return gearKnown;
    }

    /**
     * Re-evaluates the character level from the experience totals, the port of C's
     * {@code adjust_level} ({@code player.c}). Every route that changes experience - a gain, a
     * drain, a restore - ends here, so this is the single place the level, the maximum level and
     * the experience-related redraws are settled.
     *
     * <p>The totals are made sane first: both are floored at zero and capped at
     * {@link PlayerRegistry#PY_MAX_EXP}, and the maximum is then raised to the current total if the
     * current one is somehow the higher of the two. {@code PR_EXP} is raised and
     * {@link PlayerCalcs#handleStuff(Player)} run before any level arithmetic, so the new experience figure reaches
     * the display even when the level does not move.
     *
     * <p>Three loops follow, in C's order. The first walks the level <em>down</em> while the
     * current experience has fallen below the threshold for the level below, the second walks it
     * <em>up</em> while the experience has reached the threshold for the next level, and the third
     * walks {@code maxLevel} up against {@code maxExp} alone - which is why a drained character
     * keeps the highest level they ever reached even after the working level has fallen. Only the
     * up loop announces anything; the down loop is silent, as in C.
     *
     * <p>The thresholds come from {@link PlayerRegistry#playerExperience}, which is keyed exactly
     * as C's {@code player_exp[]} is indexed - from zero, so entry {@code 0} is the cost of
     * reaching level 2. That is why the loops read {@code level - 2}, {@code level - 1} and
     * {@code maxLevel - 1} rather than the level numbers themselves. Each threshold is scaled by
     * the character's {@code expFact} percentage, and C's integer division is preserved by doing
     * the arithmetic in {@code long}: the multiplication happens before the division by 100, so the
     * scaled figure truncates rather than rounds.
     *
     * <p>Levelling up restores all five stats unconditionally - the {@code EF_RESTORE_STAT} calls
     * sit outside the {@code verbose} gate in C, so a silent level gain still undoes any drain.
     * {@code verbose} governs only the pair of announcements: the history entry and the
     * {@code MSG_LEVEL} message.
     *
     * <p><b>Outstanding.</b> {@link EffectUtil#effectSimple} is a stub
     * (its body is a placeholder {@code TODO}), so the stat restores currently do nothing; the calls
     * are in place and will start working when the effect subsystem is ported.
     *
     * <p>Function adjustLevel coded on 260831, commented in full on 260831, Outstanding note re-checked
     * against the code on 261008.
     *
     * @param verbose whether a level gain is announced to the player and written to their history
     */
    private void adjustLevel(boolean verbose) {
        if (getExp() < 0) setExp(0);

        if (getMaxExp() < 0) setMaxExp(0L);

        if (getExp() > PlayerRegistry.PY_MAX_EXP) setExp(PlayerRegistry.PY_MAX_EXP);

        if (getMaxExp() > PlayerRegistry.PY_MAX_EXP) setMaxExp(PlayerRegistry.PY_MAX_EXP);

        if (getExp() > getMaxExp()) setMaxExp(getExp());

        getPlayerUpkeep().setRedrawFlagsOn(PlayerRedraw.PR_EXP);

        PlayerCalcs.handleStuff(this);

        while ((level > 1)
                && getExp() < PlayerRegistry.playerExperience.getOrDefault(level - 2, 0L) * expFact / 100L) {
            level--;
        }

        while (level < PlayerRegistry.PY_MAX_LEVEL
                && getExp() >= PlayerRegistry.playerExperience.getOrDefault(level - 1, 0L) * expFact / 100L) {
            level++;

            // Save the highest level
            if (level > maxLevel)
                maxLevel = level;

            if (verbose) {
                // Log level updates
                String buf = "Reached level " + level;
                PlayerHistory.historyAdd(this, buf, PlayerHistoryType.HIST_GAIN_LEVEL);

                // Message
                Message.messageType(MessageType.MSG_LEVEL, "Welcome to level %d.", level);
            }

            EffectSubTypeWrapper wrapper = new EffectSubTypeWrapper(Stats.STAT_STR);
            EffectUtil.effectSimple(EffectEnum.EF_RESTORE_STAT, Source.sourceNone(), "0",
                    wrapper, 0, 0, 0, 0, null);
            wrapper = new EffectSubTypeWrapper(Stats.STAT_INT);
            EffectUtil.effectSimple(EffectEnum.EF_RESTORE_STAT, Source.sourceNone(), "0",
                    wrapper, 0, 0, 0, 0, null);
            wrapper = new EffectSubTypeWrapper(Stats.STAT_WIS);
            EffectUtil.effectSimple(EffectEnum.EF_RESTORE_STAT, Source.sourceNone(), "0",
                    wrapper, 0, 0, 0, 0, null);
            wrapper = new EffectSubTypeWrapper(Stats.STAT_DEX);
            EffectUtil.effectSimple(EffectEnum.EF_RESTORE_STAT, Source.sourceNone(), "0",
                    wrapper, 0, 0, 0, 0, null);
            wrapper = new EffectSubTypeWrapper(Stats.STAT_CON);
            EffectUtil.effectSimple(EffectEnum.EF_RESTORE_STAT, Source.sourceNone(), "0",
                    wrapper, 0, 0, 0, 0, null);
        }

        while ((maxLevel < PlayerRegistry.PY_MAX_LEVEL)
                && (getMaxExp() >= PlayerRegistry.playerExperience.getOrDefault(maxLevel - 1, 0L) * expFact / 100L)) {
            maxLevel++;
        }

        getPlayerUpkeep().updateOn(PlayerUpdateEnum.PU_BONUS);
        getPlayerUpkeep().updateOn(PlayerUpdateEnum.PU_HP);
        getPlayerUpkeep().updateOn(PlayerUpdateEnum.PU_SPELLS);
        getPlayerUpkeep().getRedrawFlags().set(PlayerRedraw.PR_LEV, PlayerRedraw.PR_TITLE, PlayerRedraw.PR_EXP,
                PlayerRedraw.PR_STATS);

        PlayerCalcs.handleStuff(this);
    }

    /**
     * Returns the player's maximum hit points - the port of reading C's {@code p->mhp}. It is derived,
     * not rolled: {@code calc_hitpoints} ({@code player-calcs.c}) rebuilds it from the rolled table
     * (see {@link #getPlayerHP}), and the writer is {@link #setPlayerMaxHP}.
     *
     * <p>Function getMaxHP coded before 260815, commented in full on 261008.
     *
     * @return the player's maximum hit points
     */
    public int getMaxHP() {
        return maxHP;
    }

    /**
     * Reports whether the player is resting - the port of C's {@code player_is_resting}
     * ({@code player-util.c}), which is
     * {@code resting > 0 || player_resting_is_special(resting)} on the upkeep's counter: either a
     * counted rest is still running or a rest until some condition is
     * met is in progress, the latter being a negative sentinel in the same field.
     *
     * <p><b>Outstanding.</b> {@code PlayerUtils.restingIsSpecial} is a stub that always answers
     * {@code false}, so for now only a positive counter counts as resting.
     *
     * <p>Function isResting coded before 260815, commented in full on 261008.
     *
     * @return {@code true} if the player is resting, by count or by a special stop-condition rest
     */
    public boolean isResting() {
        return (playerUpkeep.getRestingCounter() > 0 || PlayerUtils.restingIsSpecial(playerUpkeep.getRestingCounter()));
    }

    /**
     * Returns the turns remaining until Word of Recall fires - the port of reading C's
     * {@code p->word_recall}. Zero means no recall is pending. C counts it down in
     * {@code process_world} ({@code game-world.c}), and not while the player is in an arena; see
     * {@link #decrementWordRecall}.
     *
     * <p>Function getWordRecall coded before 260815, commented in full on 261008.
     *
     * @return the turns remaining until Word of Recall activates (0 = inactive)
     */
    public int getWordRecall() {
        return wordRecall;
    }

    /**
     * Ticks the Word of Recall countdown down by one turn - the port of the
     * {@code player->word_recall--} in {@code process_world} ({@code game-world.c}).
     *
     * <p>There is no floor and no activation test here. C only decrements while the counter is
     * non-zero and the player is not in an arena, and tests for zero afterwards to fire the recall;
     * all of that belongs to the caller.
     *
     * <p>Function decrementWordRecall coded before 260815, commented in full on 261008.
     */
    public void decrementWordRecall() {
        wordRecall--;
    }

    /**
     * Returns the depth Word of Recall will return the player to - the port of reading C's
     * {@code p->recall_depth}. After construction or a wipe the only method here that changes it is
     * {@link #updateDungeonDepth}, which moves it with the deepest-reached mark.
     *
     * <p>Function getRecallDepth coded before 260815, commented in full on 261008.
     *
     * @return the depth Word of Recall will return the player to
     */
    public int getRecallDepth() {
        return recallDepth;
    }

    /**
     * Returns the turns remaining until a Deep Descent triggers - the port of reading C's
     * {@code p->deep_descent}. Zero means none is pending. C counts it down in {@code process_world}
     * ({@code game-world.c}); see {@link #decrementDeepDescent}.
     *
     * <p>Function getDeepDescent coded before 260815, commented in full on 261008.
     *
     * @return the turns remaining until a Deep Descent triggers (0 = inactive)
     */
    public int getDeepDescent() {
        return deepDescent;
    }

    /**
     * Ticks the Deep Descent countdown down by one turn - the port of the
     * {@code player->deep_descent--} in {@code process_world} ({@code game-world.c}).
     *
     * <p>As with {@link #decrementWordRecall} there is no floor and no activation test here: C only
     * decrements while the counter is non-zero and tests for zero afterwards to start the descent,
     * and both belong to the caller.
     *
     * <p>Function decrementDeepDescent coded before 260815, commented in full on 261008.
     */
    public void decrementDeepDescent() {
        deepDescent--;
    }

    /**
     * Returns the deepest dungeon level the player has reached - the port of reading C's
     * {@code p->max_depth}. {@link #updateDungeonDepth} is the method here that raises it.
     *
     * <p>Function getMaxDepth coded before 260815, commented in full on 261008.
     *
     * @return the deepest dungeon level the player has reached
     */
    public int getMaxDepth() {
        return maxDepth;
    }

    /**
     * Returns the player's carried gear - the port of reading C's {@code p->gear}, the "real" list of
     * every object carried: the pack, the equipment and the quiver. The list is live, not a copy.
     * {@link #getGearKnown} holds the known counterparts, kept in step with this one.
     *
     * <p>Function getGear coded before 260815, commented in full on 261008.
     *
     * @return the player's carried gear (inventory, equipment and quiver)
     */
    public Pile getGear() {
        return gear;
    }

    /**
     * Returns this player's option settings - the port of reading C's {@code player->opts}. C embeds
     * the struct; the port holds a reference to the player's own object. {@link #opt} is the shorthand
     * for testing a single option, and {@link #setOptions} replaces the lot.
     *
     * <p>Function getPlayerOptions coded before 260815, commented in full on 261008.
     *
     * @return this player's option settings, shared with this instance
     */
    public PlayerOptions getPlayerOptions() {
        return options;
    }

    /**
     * Raises the high-water mark of experience level to the current level, if the current level is
     * higher - the port of the "Track maximum player level" lines of C's {@code on_new_level}
     * ({@code game-world.c}), which are written inline there.
     *
     * <p>Function updateMaxLevel coded before 260815, commented in full on 261008.
     */
    public void updateMaxLevel() {
        this.maxLevel = Math.max(this.maxLevel, this.level);
    }

    /**
     * Raises the deepest-reached mark to the current depth, and moves the word-of-recall depth
     * down with it - the port of the "Track maximum dungeon level" lines of C's {@code on_new_level}
     * ({@code game-world.c}), where {@code player->max_depth = player->recall_depth = player->depth}
     * is written inline. The two travel together deliberately: reaching new depth is what re-targets
     * recall, so a player who then climbs back up still recalls to the deepest point rather than to
     * wherever they happen to be standing.
     *
     * <p>Function updateDungeonDepth coded before 260815, commented in full on 261008.
     */
    public void updateDungeonDepth() {
        if (maxDepth < depth) {
            maxDepth = depth;
            recallDepth = depth;
        }
    }

    /**
     * Adds to {@code flags} the object flags that the player's currently running timed effects
     * duplicate, so that a temporary status confers the same protection as the permanent flag it
     * imitates. Port of C's {@code player_flags_timed} ({@code player.c:310}).
     *
     * <p>Several timed effects are, for their duration, indistinguishable from carrying an object
     * with a particular flag: {@code TMD_OPP_CONF} is confusion protection, so it duplicates
     * {@code OF_PROT_CONF}; {@code TMD_BOLD} duplicates {@code OF_PROT_FEAR}, {@code TMD_SINVIS}
     * duplicates {@code OF_SEE_INVIS}. The pairing is data, not code — it is the
     * {@code flag-synonym} line in {@code player_timed.txt}, which loads into
     * {@link PlayerTimedEffect#getoFlagDup()}. Rather than have every consumer ask both "does the
     * gear grant this?" and "is the matching status running?", the statuses are folded into the
     * same flag set the gear contributes to and the consumer asks once. That is why the flags are
     * added to the caller's set rather than returned in a fresh one: {@code calc_bonuses}
     * ({@code player-calcs.c:2135}) passes {@code state->flags}, which already holds what the
     * equipment gave, and the character sheet ({@code ui-entry.c:886}) does the same with its
     * cache.
     *
     * <p>Only ever switches flags on, never off. A status cannot take away a flag the equipment
     * granted, and afterwards nothing can tell which of the two sources put a given flag there.
     *
     * <p>{@link TimedEffect#TMD_TRAPSAFE} is excluded even though it names a duplicate flag, and
     * that indistinguishability is exactly why. Being unable to tell the sources apart is normally
     * the point, but the trap code needs to: finding {@code OF_TRAP_IMMUNE} in the player's flags
     * has to mean a worn object granted it, because that is the cue to learn the trap-immunity
     * rune from the equipment ({@code trap.c:518}, {@code obj-chest.c:626}). Were the timed status
     * folded in, walking over a trap while merely under a potion of trap-safety would teach a rune
     * the player has no item for. C labels the exclusion a "Hack" in the comment above
     * {@code player_flags_timed} and implements it as a bare {@code i != TMD_TRAPSAFE}.
     *
     * <p>The dormant-effect test is what makes this correct rather than merely populated: the map
     * holds a zero for every effect from construction onwards, so without it every duplicable flag
     * in the game would be added at all times.
     *
     * <p>Two guards have no counterpart in C, which walks {@code 0} to {@code TMD_MAX} over a
     * static table that is always full. Iterating the map's keys covers the same population, since
     * the constructor seeds it with every {@link TimedEffect}; but a key may have no loaded
     * definition, so {@link PlayerRegistry#lookupPlayerTimedEffect} can answer null and that effect
     * is skipped. The extra {@link TimedEffect#TMD_NONE} constant, which C's enum does not have, is
     * excluded by its zero counter before that guard is reached. The map's iteration order is
     * unspecified where C's is the enum order, which is not observable here: the body only adds to
     * a set.
     *
     * <p>Function flagsTimed coded on 260818, commented in full on 260818.
     *
     * @param flags the flag set to add the duplicated flags to, mutated in place
     */
    @Contract(mutates = "param1")
    public void flagsTimed(@NotNull Flag<ObjectFlag> flags) {
        for (TimedEffect effect : timed.keySet()) {
            PlayerTimedEffect playerEffect = PlayerRegistry.lookupPlayerTimedEffect(effect);
            if (playerEffect == null) continue;

            if (timed.get(effect) != 0 && playerEffect.getoFlagDup() != ObjectFlag.OF_NONE
                    && effect != TimedEffect.TMD_TRAPSAFE) {
                flags.on(playerEffect.getoFlagDup());
            }
        }
    }

    /**
     * Fills {@code flags} with the object flags the player has innately, from race, from class, and
     * from the one class ability that grants a flag on reaching a level. Port of C's
     * {@code player_flags} ({@code player.c:290}).
     *
     * <p>These are the flags a naked player still has. The equipment's contribution is gathered
     * separately by {@code calc_bonuses}, and the flags duplicated by running statuses by
     * {@link #flagsTimed}; this is the third source, and the only one that does not depend on
     * anything the player is carrying or currently under.
     *
     * <p><b>Replaces the caller's set rather than adding to it</b>, which is the opposite of its
     * neighbour {@link #flagsTimed} and easy to misread from the shared shape of the two
     * signatures. C's first statement is a {@code memcpy} over the whole set, not an
     * {@code of_union}, so anything already in the caller's set is discarded;
     * {@link Flag#copyFrom} wipes before unioning and so agrees. Both C call sites pass a set that
     * is empty at that moment ({@code player-calcs.c:1922}, {@code player-timed.c:752}), so the
     * difference is invisible there — but it is what the method promises, and a caller that
     * gathered equipment flags first would lose them.
     *
     * <p>Race is copied and class is unioned in, so a flag from either source is enough and a flag
     * on both is held once. Which of the two is copied and which unioned has no effect on the
     * result, only on there being no need to wipe first.
     *
     * <p>{@link PlayerFlag#PF_BRAVERY_30} is the only conditional, and it is the reason this method
     * needs a {@link PlayerState} at all. The flag is data — in the shipped
     * {@code class.txt} only the Warrior carries it ({@code class.txt:158}), described as "You
     * become immune to fear at level 30" — and the level threshold is the hard-coded half of the
     * pair. Note that the flag is looked for on the calculated state, C's
     * {@code player_has} being {@code pf_has(p->state.pflags, flag)} ({@code player.h:440}), and
     * not on the class's own list: a shape or another later contribution to {@code pflags} counts
     * too. That in turn means the state must already have its player flags filled in when this is
     * called, which in C holds because {@code calc_bonuses} fills them three lines earlier
     * ({@code player-calcs.c:1917}) than it calls this ({@code player-calcs.c:1922}).
     *
     * <p><b>Deliberate divergence from the C original.</b> C takes only the player and reads
     * {@code p->state} directly; this takes the state to consult as a parameter. C can afford the
     * shortcut because a {@code struct player_state} is a value that callers copy about freely,
     * whereas the port passes references — {@code calcBonuses} builds a state that is not
     * necessarily the player's own, so reaching for the field would consult one state while filling
     * another. The divergence is also a small behaviour change, and in the port's favour: at the
     * call sites that ask a hypothetical question, such as the "pretend we are wielding this"
     * calculation behind an object's blow counts ({@code obj-info.c:888}), C answers the bravery
     * test from the real player while filling a scratch state, and the port answers it from the
     * state being filled.
     *
     * <p>Function flags coded on 260818, commented in full on 260818.
     *
     * @param state the calculated state to read {@link PlayerFlag#PF_BRAVERY_30} from, not written to
     * @param flags the flag set to fill, wiped first and mutated in place
     */
    @Contract(mutates = "param2")
    public void playerFlags(@NotNull PlayerState state, @NotNull Flag<ObjectFlag> flags) {
        flags.copyFrom(race.getoFlags());
        flags.union(playerClass.getoFlags());
        if (state.hasPFlag(PlayerFlag.PF_BRAVERY_30) && level >= 30) {
            flags.on(ObjectFlag.OF_PROT_FEAR);
        }
    }
    
    /**
     * Reads one entry of the rolled hit-point table - the port of C's {@code p->player_hp[]}.
     *
     * <p>The table is the character's whole hit-point history, rolled once at birth
     * ({@code player-birth.c:296}) and never re-rolled, so that a character's maximum is a property
     * of who they are rather than of when the calculation last ran. Entries are cumulative totals,
     * not per-level gains, and the array is indexed from zero: C reads the current level's figure as
     * {@code p->player_hp[p->lev - 1]} ({@code player-calcs.c:1577}), and the port passes that
     * subtraction in at the call site rather than hiding it here.
     *
     * <p>Function getPlayerHP commented in full on 260901.
     *
     * @param level the zero-based index into the table, one below the character level being asked
     *              about
     * @return the cumulative hit points rolled by that level
     */
    public int getPlayerHP(int level) {
        return playerHP[level];
    }

    /**
     * Sets the player's maximum hit points - the port of writing C's {@code p->mhp}.
     *
     * <p>Named for the calculation rather than the field, to keep it clear of {@link #getPlayerHP},
     * which reads the rolled table and not this derived ceiling.
     *
     * <p>Function setPlayerMaxHP commented in full on 260901.
     *
     * @param maxHP the new maximum hit points
     */
    public void setPlayerMaxHP(int maxHP) {
        this.maxHP = maxHP;

        // Cache the value
        PlayerEventStatusUpdate.updatePlayerStatusMaxHP(this.maxHP);
    }

    /**
     * Sets the player's current hit points - the port of writing C's {@code p->chp}.
     *
     * <p>Unclamped in both directions, exactly as C leaves it: death is decided by the damage code
     * rather than by this write, and {@code calc_hitpoints} ({@code player-calcs.c:1588}) is what
     * pulls the value down when the maximum falls.
     *
     * <p>Function setCurrentHP commented in full on 260901.
     *
     * @param currentHP the new current hit points
     */
    public void setCurrentHP(int currentHP) {
        this.currentHP = currentHP;

        // Cache value
        PlayerEventStatusUpdate.updatePlayerStatusCurrentHP(this.currentHP);
    }

    /**
     * Sets the fractional part of the current hit points - the port of writing C's
     * {@code p->chp_frac}.
     *
     * <p>The sixteen-bit remainder that lets regeneration of less than a whole hit point accumulate;
     * cleared whenever the current total is forced down to a new maximum.
     *
     * <p>Function setChpFrac commented in full on 260901.
     *
     * @param chpFrac the new fractional hit points, scaled by 2^16
     */
    public void setChpFrac(int chpFrac) {
        this.chpFrac = chpFrac;
    }

    /**
     * Installs the player's fully calculated state - the port of writing C's {@code p->state}.
     *
     * <p>C recalculates in place, into the live {@code p->state}; the port calculates into a copy and
     * swaps it in here at the end of {@code PlayerCalcs.updateBonuses}, because the comparisons that
     * decide what to redraw need the old state to still be readable while the new one is being
     * built. So the value handed in is taken by identity and becomes the state from that moment,
     * with no copy made.
     *
     * <p>Function setState commented in full on 260901.
     *
     * @param state the newly calculated state, kept by reference
     */
    public void setState(PlayerState state) {
        this.state = state;

        // Update light level cached value
        // TODO: Insert correct light level string
        PlayerEventStatusUpdate.updatePlayerStatusLightLevel("Light level string goes here");
    }

    /**
     * The state as the player is entitled to see it - the port of C's {@code p->known_state}.
     *
     * <p>Calculated by the same pass as {@link #getPlayerState}, but with the unknown runes of the
     * carried gear left out, so it is what the character sheet may print rather than what the game
     * actually resolves attacks with. Null until the first bonus calculation, which is what creates
     * both.
     *
     * <p>Function getKnownState commented in full on 260901.
     *
     * @return the known state, or {@code null} before the first bonus calculation
     */
    public PlayerState getKnownState() {
        return knownState;
    }

    /**
     * Installs the player's known state - the port of writing C's {@code p->known_state}.
     *
     * <p>Taken by identity and swapped in alongside {@link #setState}, for the same reason: the
     * armour-class comparison that decides whether to redraw reads the outgoing known state, so the
     * incoming one cannot be written until that has been asked.
     *
     * <p>Function setKnownState commented in full on 260901.
     *
     * @param knownState the newly calculated known state, kept by reference
     */
    public void setKnownState(PlayerState knownState) {
        this.knownState = knownState;

        // Update the cached values for AC
        if (this.knownState != null) {
            PlayerEventStatusUpdate.updatePlayerStatusArmourClass(this.knownState.getBaseAc());
            PlayerEventStatusUpdate.updatePlayerStatusSpeed(this.knownState.getSpeed());
        } else {
            PlayerEventStatusUpdate.updatePlayerStatusArmourClass(0);
            PlayerEventStatusUpdate.updatePlayerStatusSpeed(0);
        }
    }

    /**
     * Returns the player's current character level - the port of reading C's {@code p->lev}.
     *
     * <p>Distinct from {@link #getMaxLevel}, C's {@code p->max_lev}: experience drain can lower the
     * current level, but never the highest one attained.
     *
     * <p>Function getLevel commented in full on 260828, link repaired on 261008.
     *
     * @return the player's current character level
     */
    public int getLevel() {
        return level;
    }
    
    /**
     * Whether the player has temporarily switched ignoring off - the port of reading C's
     * {@code p->unignoring}.
     *
     * <p>Ignoring normally hides things: an item whose kind or quality the player has told the game
     * to ignore is dropped out of lists and off the floor display. This flag is the override that
     * suspends that, so everything shows again. It changes nothing about <em>what</em> is ignored -
     * the per-kind and per-quality settings are untouched - only whether the hiding is currently
     * being applied. C's {@code ignore_item_ok} and {@code ignore_known_item_ok} both test it before
     * anything else and answer {@code false} while it is set; the port does the same in
     * {@code middle.objects.ObjectIgnore.ignoreItemOK}.
     *
     * <p>Held as an {@code int} because C holds a {@code uint8_t}, and read as a number rather than a
     * boolean for the same reason: the value C writes is {@code !p->unignoring}, so it is only ever
     * zero or one, and callers ask {@code != 0}. The {@code is} prefix promises a boolean the return
     * type does not give; the name follows the field.
     *
     * <p>Function isUnignoring commented in full on 260901.
     *
     * @return non-zero while ignored items are being shown
     */
    public int isUnignoring() {
        return unignoring;
    }

    /**
     * This character's quest history - the port of reading C's {@code p->quests}.
     *
     * <p>Not the same list as the one in
     * {@link uk.co.jackoftradesltd.middle.game.globals.registry.WorldRegistry#getQuests}. That one is
     * the set of standard quests loaded from {@code quest.txt}, shared by the whole game and never
     * altered; this one is a per-character copy taken from it at birth, by C's
     * {@code player_quests_reset}, and it is the copy that records progress. Completing a quest sets
     * that character's entry level to zero ({@code player-quest.c:233}), which is what makes
     * {@link PlayerQuest#isQuest} a test for the quests still outstanding rather than for every
     * quest in the game.
     *
     * <p>C holds a fixed array of {@code z_info->quest_max} entries and indexes it directly. The port
     * holds a list and hands it back wrapped, so a caller can walk the quests but cannot add or
     * remove one; the {@link Quest} objects inside are the live ones, not copies.
     *
     * <p>Function getQuests commented in full on 260901.
     *
     * @return the character's quests, unmodifiable
     */
    public List<Quest> getQuests() {
        return Collections.unmodifiableList(quests);
    }

    /**
     * Raises one stat by a single point of gain, the way a potion of strength or a stat-gain effect
     * does. Ports {@code player_stat_inc} ({@code player.c:145}).
     *
     * <p>Stats in Angband are stored on a stretched scale: 3 to 18 are the ordinary values, and
     * everything above 18 is a "percentile" tail written as 18/01 to 18/100 but held internally as
     * 19 to 118. So {@code 18 + 100} is the hard ceiling and {@code 18 + 90} is the point where the
     * tail stops being earned and starts being handed over. The method reads the current value and
     * picks one of three bands.
     *
     * <p>At or above the ceiling there is nothing to give: the method answers {@code false} without
     * touching the stat and without flagging a recalculation. Below 18 the gain is a flat one point,
     * the plain part of the scale. In between, the gain is rolled, and the roll shrinks as the stat
     * climbs - {@code gain} is a quarter of the remaining distance to the ceiling, plus a little,
     * and the player receives {@code randint1(gain) + gain / 2}. The floor of one keeps the roll
     * meaningful when the distance has been divided away. Above {@code 18 + 90} the roll is skipped
     * entirely and the stat is set straight to the ceiling, so the last ten points are a gift rather
     * than a grind.
     *
     * <p>The clamp to {@code 18 + 99} after the roll is defensive rather than load-bearing. With
     * 4.2.6's constants the rolled band cannot reach it: the largest result anywhere in the band is
     * 113, at a current value of 107. It is ported because it is a branch in the C, and because it
     * is what stops the middle band from ever landing on the ceiling if those constants move.
     *
     * <p>Two side effects follow every successful gain. The maximum value is dragged up if the
     * current has passed it, which is what makes gained points survive later drain; and
     * {@code PU_BONUS} is raised so the next update recomputes everything derived from the stat.
     *
     * <p>The return value says only that a band was entered, not that the number moved. A stat at
     * 117 goes to 118 and answers {@code true}; one already at 118 answers {@code false}. Callers
     * such as {@code effect-handler-general.c:879} use it exactly that way, to decide whether to
     * print the gain message.
     *
     * <p>Where C subscripts a zeroed array, the port reads a map, so a stat never written at birth
     * would fail here rather than reading as zero. Every stat is populated during birth, so this is
     * a difference in failure mode, not in behaviour.
     *
     * <p>Function playerStatInc coded on 260831, commented in full on 260831.
     *
     * @param stat the stat to raise
     * @return {@code true} if a gain was applied, {@code false} if the stat was already at the
     * ceiling of {@code 18 + 100}
     */
    public boolean playerStatInc(Stats stat) {
        int amount = statCur.get(stat);

        if (amount >= 18 + 100)
            return false;
        if (amount < 18) {
            setCurrStatValue(stat, amount + 1);
        } else if (amount < 18 + 90) {
            int gain = (((18 + 100) - amount) / 2 + 3) / 2;
            if (gain < 1) gain = 1;
            setCurrStatValue(stat, amount + RandomValueUtils.randInt1(gain) + gain / 2);
            if (statCur.get(stat) > 18 + 99)
                setCurrStatValue(stat, 18 + 99);
        } else {
            setCurrStatValue(stat, 18 + 100);
        }
        if (statCur.get(stat) > statMax.get(stat)) {
            setStatMax(stat, statCur.get(stat));
        }

        getPlayerUpkeep().setUpdateFlagOn(PlayerUpdateEnum.PU_BONUS);
        return true;
    }

    /**
     * Awards experience to the player and re-evaluates their level, the port of C's
     * {@code player_exp_gain} ({@code player.c:269}). Everything that pays experience - killing a
     * monster, disarming a trap, opening a chest, learning a rune, casting a spell for the first
     * time - arrives here.
     *
     * <p>The current total takes the whole award. The maximum takes a tenth of it, and only while
     * the character is behind: the test is made <em>after</em> the award has landed, so a character
     * whose current total has caught up with their maximum adds nothing to the maximum here and
     * lets {@link #adjustLevel(boolean)} drag it up instead. That tenth is what makes drained
     * experience cost something permanent - earning it back a second time also lifts the ceiling
     * slightly, but the character is still climbing ground they had already covered.
     *
     * <p>The tenth is C's integer division, so any award below ten adds nothing at all to the
     * maximum while the character is behind. Java's {@code long} division truncates towards zero
     * exactly as C's does, so a negative award - which {@code cmd-wizard.c:1208} can produce - is
     * split the same way in both.
     *
     * <p>No clamping happens here. Both totals can be driven past
     * {@link PlayerRegistry#PY_MAX_EXP}, or below zero, and {@link #adjustLevel(boolean)} is what
     * settles them before the level loops read them. The call is always verbose, so a level gained
     * from an award is announced and written to the character's history.
     *
     * <p>C holds both totals in a signed 32-bit field and the port holds them in {@code long}, so
     * the intermediate overflow C would suffer on an award close to {@code PY_MAX_EXP} cannot
     * happen here. With 4.2.6's constants C does not overflow either - twice {@code PY_MAX_EXP} is
     * still inside 32 bits - so this is headroom, not a behavioural difference.
     *
     * <p>Function playerExpGain coded on 260831, commented in full on 260831.
     *
     * @param amount the experience to award
     */
    public void playerExpGain(long amount) {
        setExp(exp + amount);
        if (getExp() < getMaxExp())
            setMaxExp(getMaxExp() + amount / 10);
        adjustLevel(true);
    }

    /**
     * Drains experience from the player and re-evaluates their level, the port of C's
     * {@code player_exp_lose} ({@code player.c:278}). Everything that takes experience away arrives
     * here: the nether and dark breaths and the exp-draining monster blows
     * ({@code project-player.c}, {@code mon-blows.c:623}), the black-breath upkeep in
     * {@code game-world.c:659}, and the permanent drain in {@code effect-handler-general.c:3533}.
     *
     * <p>The loss is capped at what the character actually has before anything is subtracted, so
     * the current total can reach zero but never pass it. The cap matters twice over: because
     * {@code amount} is overwritten by the cap, a permanent drain reduces the maximum by what was
     * really taken rather than by what was asked for. A character with 400 points asked for 9999
     * loses 400 from both, not 9999 from the maximum.
     *
     * <p>Only the current total is capped, though. The maximum has no floor of its own here, and a
     * permanent drain can drive it below zero when it was already the lower of the two;
     * {@link #adjustLevel(boolean)} is what floors it at zero afterwards, along with settling both
     * levels.
     *
     * <p>The call is always verbose, but that changes nothing a player sees on the way down: C's
     * downward walk in {@code adjust_level} is silent whatever {@code verbose} says, and only a
     * level <em>gain</em> is announced or written to the character's history. A drain that costs
     * levels leaves no record. The highest level reached is not taken back either, because
     * {@code maxLevel} is driven by {@code maxExp} alone - so a temporary drain lowers the working
     * level and leaves the character's best level standing.
     *
     * <p>C takes the amount as {@code int32_t} and the port takes it as {@code long}, matching the
     * width the two experience totals are held at.
     *
     * <p>Function playerExpLose coded on 260831, commented in full on 260831.
     *
     * @param amount    the experience to remove, capped at what the character has
     * @param permanent whether the loss also reduces the maximum, putting it beyond earning back
     */
    public void playerExpLose(long amount, boolean permanent) {
        if (getExp() < amount) amount = getExp();
        setExp(getExp() - amount);
        if (permanent) setMaxExp(getMaxExp() - amount);
        adjustLevel(true);
    }

    /**
     * The character's working height in inches - the read half of C's {@code p->ht}.
     *
     * <p>C reads the field directly and only from the character sheet, which splits it into feet
     * and inches ({@code ui-player.c:829}) - nothing in play consults a character's height. The
     * save writer is the other reader ({@code save.c:437}).
     *
     * <p>See {@link #setHeight(int)} for the units, the birth roll and the range.
     *
     * <p>Function getHeight commented in full on 260902.
     *
     * @return the height in inches
     */
    public int getHeight() {
        return height;
    }

    /**
     * Sets the character's working height in inches - the port of C's {@code p->ht}.
     *
     * <p>The unit is inches, not any composite: the character sheet is the only place the value is
     * shown, and it splits it there with {@code player->ht / 12} and {@code player->ht % 12}
     * ({@code ui-player.c:829}).
     *
     * <p>Height is rolled once, at birth, from the race's height distribution, and the same roll is
     * stored to both this field and the birth copy in one statement -
     * {@code p->ht = p->ht_birth = Rand_normal(p->race->base_hgt, p->race->mod_hgt)}
     * ({@code player-birth.c:359}). Nothing in play changes it afterwards; the only other writers
     * are the save-file loader ({@code load.c:719}) and quickstart, which restores the saved birth
     * value ({@code player-birth.c:198}).
     *
     * <p>C holds the height as {@code int16_t} and the port holds it as {@code int}. The wider type
     * costs nothing: {@code Rand_normal} caps its offset at four standard deviations, so even the
     * tallest race, the Half-Troll at {@code 90} base and {@code 16} spread, is confined to
     * {@code 26 .. 154} inches.
     *
     * <p>Function setHeight commented in full on 260902.
     *
     * @param height the height in inches
     */
    public void setHeight(int height) {
        this.height = height;
    }

    /**
     * Sets the saved birth height, the quickstart copy - the port of C's {@code p->ht_birth}.
     *
     * <p>Birth writes it from the same {@code Rand_normal} roll that sets the working height
     * ({@code player-birth.c:359}), and it is left alone from then on, so it keeps the height the
     * character was born with however the working value is later reloaded.
     *
     * <p>It is read back in two places. Quickstart restores it -
     * {@code player->ht = player->ht_birth = saved->ht} ({@code player-birth.c:198}) - and its
     * being non-zero is what C uses to decide a previous character exists to quickstart from
     * ({@code player-birth.c:1061}), which is why a zero here is meaningful rather than merely
     * unset.
     *
     * <p>C holds it as {@code int16_t}; see {@link #setHeight(int)} for why {@code int} is
     * interchangeable here.
     *
     * <p>Function setHeightBirth commented in full on 260902.
     *
     * @param height the birth height in inches
     */
    public void setHeightBirth(int height) {
        this.htBirth = height;
    }

    /**
     * The character's working weight in pounds - the read half of C's {@code p->wt}.
     *
     * <p>Unlike the height, the weight is read in play: it is one of the four terms of a shield
     * bash's quality, {@code p->wt / 8} ({@code player-attack.c:929}), so a heavier character bashes
     * harder. The character sheet ({@code ui-player.c:830}) and the save writer
     * ({@code save.c:438}) are the other readers.
     *
     * <p>See {@link #setWeight(int)} for the units, the birth roll and the range.
     *
     * <p>Function getWeight commented in full on 260902.
     *
     * @return the weight in pounds
     */
    public int getWeight() {
        return weight;
    }

    /**
     * Sets the character's working weight in pounds - the port of C's {@code p->wt}.
     *
     * <p>The unit is pounds. The character sheet is where that shows: it prints stones and pounds
     * with {@code player->wt / 14} and {@code player->wt % 14} ({@code ui-player.c:830}), a stone
     * being fourteen pounds.
     *
     * <p>Weight is rolled once, at birth, from the race's weight distribution, and the same roll is
     * stored to both this field and the birth copy in one statement -
     * {@code p->wt = p->wt_birth = Rand_normal(p->race->base_wgt, p->race->mod_wgt)}
     * ({@code player-birth.c:360}). Nothing in play changes it: gear carried is tracked separately
     * as {@code upkeep->total_weight}, and the only other writers here are the save-file loader
     * ({@code load.c:720}) and quickstart, which restores the saved birth value
     * ({@code player-birth.c:197}).
     *
     * <p>The value is read in play, which the height is not - a shield bash's quality takes
     * {@code p->wt / 8} alongside the melee skill, the carried weight and the shield's own weight
     * ({@code player-attack.c:929}).
     *
     * <p>C holds the weight as {@code int16_t} and the port holds it as {@code int}. The wider type
     * costs nothing: {@code Rand_normal} caps its offset at four standard deviations, so even the
     * heaviest race, the Half-Troll at {@code 240} base and {@code 60} spread, is confined to
     * {@code 0 .. 480} pounds.
     *
     * <p>Function setWeight commented in full on 260902.
     *
     * @param weight the weight in pounds
     */
    public void setWeight(int weight) {
        this.weight = weight;
    }

    /**
     * Sets the saved birth weight, the quickstart copy - the port of C's {@code p->wt_birth}.
     *
     * <p>Birth writes it from the same {@code Rand_normal} roll that sets the working weight
     * ({@code player-birth.c:360}), and nothing changes it afterwards, so it keeps the weight the
     * character was born with however the working value is later reloaded - which for the weight
     * matters more than it does for the height, since play has no way to change {@code p->wt}
     * either.
     *
     * <p>Quickstart is the reader: it copies this field out to the saved character
     * ({@code player-birth.c:154}) and restores both weights from it on the way back in -
     * {@code player->wt = player->wt_birth = saved->wt} ({@code player-birth.c:197}). The save
     * file carries it separately from the working weight ({@code save.c:449},
     * {@code load.c:735}).
     *
     * <p>C holds it as {@code int16_t}; see {@link #setWeight(int)} for why {@code int} is
     * interchangeable here.
     *
     * <p>Function setWeightBirth commented in full on 260902.
     *
     * @param weight the birth weight in pounds
     */
    public void setWeightBirth(int weight) {
        this.wtBirth = weight;
    }

    /**
     * The character's current gold - the port of C's {@code p->au} ({@code player.h}).
     *
     * <p>The unit is the gold piece, and the field is the whole of the character's purse: Angband
     * has no bank and no second currency, so this one number is what the stores price against
     * ({@code store.c}) and what the tombstone and the high-score table print
     * ({@code ui-death.c}, {@code score.c}).
     *
     * <p>Birth opens it at {@code player:start-gold}, which the shipped {@code constants.txt} sets
     * to 600, and the starting kit is then bought out of it - {@code player_outfit} subtracts each
     * item's {@code object_value_real} and floors the result at zero
     * ({@code player-birth.c}, {@code player-birth.c}), so a character can walk into the
     * dungeon penniless but never in debt. In play it rises on gold picked up
     * ({@code cmd-pickup.c}), on a monster's dropped coin ({@code mon-util.c}) and on a
     * sale ({@code store.c}), and falls on a purchase ({@code store.c}) and on a thieving
     * monster's touch, which takes {@code au / 10 + randint1(25)} and can take no more than is
     * there ({@code mon-blows.c}).
     *
     * <p>C holds it as {@code int32_t} and the port holds it as {@code long}, so the port can hold
     * sums C's field would wrap. C's own wizard command clamps a typed amount to
     * {@code (1 << 31) - 1} ({@code cmd-wizard.c}); nothing in this class applies that clamp, so a
     * port of the command has to.
     *
     * <p>Function getAU commented in full on 260902, field width corrected on 261008.
     *
     * @return the current gold, never negative once birth has finished
     */
    public long getAU() {
        return au;
    }

    /**
     * Sets the character's current gold - the port of C's {@code p->au}.
     *
     * <p>See {@link #getAU()} for what the field holds and who moves it. No clamping is applied
     * here, because C applies none either: every C writer either adds to the field directly or
     * guards its own subtraction, and the one floor in the game - the sanity check after the
     * starting kit is bought - belongs to {@code player_outfit} rather than to the assignment
     * ({@code player-birth.c:663}).
     *
     * <p>Function setAU commented in full on 260902.
     *
     * @param currentAU the gold total to hold
     */
    public void setAU(long currentAU) {
        this.au = currentAU;

        // Cache the value
        PlayerEventStatusUpdate.updatePlayerStatusGold(this.au);
    }

    /**
     * Returns the number of sides on the player's hit die - the port of reading C's {@code p->hitdie}
     * ({@code player.h}).
     *
     * <p>It is a property of the character rather than of the moment: birth adds the race's and the
     * class's contributions once, as {@code p->hitdie = p->race->r_mhp + p->class->c_mhp}
     * ({@code player-birth.c}), and nothing in play changes it afterwards. So the die a
     * character rolls at level fifty is the die they rolled at level two.
     *
     * <p>It is a die size, not a hit point total. The rolling code reads it twice over: once as the
     * bound of the per-level roll, {@code randint1(player->hitdie)}, and once inside the window the
     * finished table has to land in, both in {@code roll_hp} ({@code player-birth.c}) - see
     * {@link PlayerBirth#rollHP(Player)}. The wizard command that re-rates a character
     * ({@code cmd-wizard.c}) reads it the same two ways.
     *
     * <p>C holds it as {@code uint8_t} and the port as {@code int}; the sum of two data-file figures
     * cannot approach a byte's ceiling, so {@code int} is interchangeable here.
     *
     * <p>Function getHitDie commented in full on 260902, field width corrected on 261008.
     *
     * @return the number of sides on the player's hit die
     */
    public int getHitDie() {
        return hitDie;
    }

    /**
     * Sets the number of sides on the player's hit die.
     *
     * <p>C computes the value at birth rather than storing it per source:
     * {@code p->hitdie = p->race->r_mhp + p->class->c_mhp} ({@code player-birth.c}), summing
     * {@link PlayerRace#getMaxHitDie} and {@link PlayerClass#getMaxHitDie}. Nothing else writes it
     * — a character's die is fixed for life the moment race and class are settled, so the only
     * caller is {@link PlayerBirth#playerGenerate}, which runs again for each choice made on the
     * birth screen.
     *
     * <p>C's field is {@code uint8_t} and the port's is an {@code int}. Both hold the shipped data
     * comfortably — the largest race and class figures (12 and 9) sum to 21 — and
     * nothing here range-checks the value, so a caller that invents one outside that range gets a
     * character C could not represent. See {@link #getHitDie} for how the die is read.
     *
     * <p>Function setHitDie commented in full on 260902, field width corrected on 261008.
     *
     * @param hitDie the summed race and class hit-die contributions
     */
    public void setHitDie(int hitDie) {
        this.hitDie = hitDie;
    }

    /**
     * Writes one entry of the rolled hit point table - the port of writing C's
     * {@code p->player_hp[i]} ({@code player.h:583}).
     *
     * <p>Entries are cumulative totals rather than per-level gains: the value stored against an
     * index is everything the character has rolled up to and including that level, which is why C
     * builds each one from the one below it, {@code player_hp[i] = player_hp[i-1] + j}
     * ({@code player-birth.c:296}). The addition belongs to the caller, not to this method, exactly
     * as it does in C.
     *
     * <p>The index is zero-based against a one-based level, so the entry for character level
     * {@code n} sits at {@code n - 1}; {@code calc_hitpoints} reads it as
     * {@code p->player_hp[p->lev - 1]} ({@code player-calcs.c:1577}). The port passes that
     * subtraction in at the call site, matching {@link #getPlayerHP(int)}.
     *
     * <p>The table is written twice in a character's life and no more: {@code player_generate} seeds
     * index zero with the whole hit die ({@code player-birth.c:1003}), and {@code roll_hp} fills
     * indices one upwards ({@code player-birth.c:296}). After that a character's maximum is fixed,
     * which is what makes it a property of who they are rather than of when the calculation last
     * ran. The wizard re-rate command ({@code cmd-wizard.c:2271-2280}) is the deliberate exception.
     *
     * <p>Unchecked in both directions, as C's bare array write is. The port's array runs to
     * {@code PY_MAX_LEVEL + 1} entries against C's {@code PY_MAX_LEVEL}
     * ({@code player.h:583}); the top slot is never written by any caller ported so far, since the
     * rolling loop stops one below it.
     *
     * <p>C holds the entries as {@code int16_t}. Fifty levels of a hit die no data file makes large
     * cannot reach that ceiling, so {@code int} is interchangeable here.
     *
     * <p>Function setPlayerHitpoint commented in full on 260902.
     *
     * @param level          the zero-based index into the table, one below the character level being
     *                       written
     * @param levelHitpoints the cumulative hit points rolled by that level
     */
    public void setPlayerHitpoint(int level, int levelHitpoints) {
        playerHP[level] = levelHitpoints;
    }

    /**
     * Writes one of the player's "maximal" stat values (see {@link #getMaxStatValue}) - the port of
     * writing C's {@code p->stat_max[stat]}.
     *
     * <p>Only three things move this value in the whole game, and all of them go through here:
     * birth sets it from the dice ({@code player-birth.c:259}), a gain that takes the current value
     * past it drags it up ({@link #playerStatInc}), and a permanent drain lowers it
     * ({@link #statDec}). Everything else reads it.
     *
     * <p>The value uses the C encoding shared with {@link #getCurStatValue}: 3 to 18, then
     * {@code 18 + percentile} up to {@code 18 + 100}. Nothing is clamped to that range here - C's
     * bare array write does not either, and the callers that need the ceiling apply it themselves
     * before calling.
     *
     * <p>Function setStatMax commented in full on 260902.
     *
     * @param stat     the stat to write; one of the five real stats, not {@code STAT_NONE} or
     *                 {@code STAT_MAX}
     * @param maxValue the maximal value to store, in the 3-to-18-then-percentile scale
     */
    public void setStatMax(Stats stat, int maxValue) {
        statMax.put(stat, maxValue);

        // Only cache the value if we have a full set of stats
        if (statMax.size() < Stats.STAT_MAX.getValue())
            return;

        // Cache the value
        int[] cachedValues = new int[Stats.STAT_MAX.getValue()];
        for (Stats statIndex : Stats.values()) {
            if (statIndex == Stats.STAT_MAX || statIndex == Stats.STAT_NONE) continue;

            cachedValues[statIndex.getValue()] = getStatMax(statIndex);
        }

        PlayerEventStatusUpdate.updatePlayerStatusMaxStats(cachedValues);
    }

    /**
     * Writes one of the player's current "natural" stat values (see {@link #getCurStatValue}) - the
     * port of writing C's {@code p->stat_cur[stat]}.
     *
     * <p>This is the drained figure, so it is the one that damage lowers and restoration copies the
     * maximum back over. At birth it is seeded equal to the maximum ({@code player-birth.c:265}),
     * which is what "start fully healed" means for stats.
     *
     * <p>The value uses the C encoding shared with {@link #getMaxStatValue}: 3 to 18, then
     * {@code 18 + percentile} up to {@code 18 + 100}. As with {@link #setStatMax}, nothing is
     * clamped or checked against the maximum here; C's array write does neither, and a caller that
     * pushes the current value above the maximum is expected to raise the maximum itself, as
     * {@link #playerStatInc} does.
     *
     * <p>Function setCurrStatValue commented in full on 260902.
     *
     * @param stat         the stat to write; one of the five real stats, not {@code STAT_NONE} or
     *                     {@code STAT_MAX}
     * @param curStatValue the current natural value to store, in the 3-to-18-then-percentile scale
     */
    public void setCurrStatValue(Stats stat, int curStatValue) {
        statCur.put(stat, curStatValue);

        // Only cache the value if we have a full set of stats
        if (statMax.size() < Stats.STAT_MAX.getValue())
            return;

        // Update the cached value
        int[] statValues = new int[Stats.STAT_MAX.getValue()];
        for (Stats statIndex : Stats.values()) {
            if (statIndex == Stats.STAT_NONE || statIndex == Stats.STAT_MAX)
                continue;

            statValues[statIndex.getValue()] = getCurStatValue(statIndex);
        }

        PlayerEventStatusUpdate.updatePlayerStatusCurrentStats(statValues);        
    }

    /**
     * Points one stat slot at the stat whose value it should display - the port of writing C's
     * {@code p->stat_map[stat]}.
     *
     * <p>The map is how scrambling works: it is a permutation of the five stats, and the game reads
     * a character's strength through whichever entry the map sends it to. Birth writes the identity
     * permutation, {@code p->stat_map[i] = i} ({@code player-birth.c:268}), which is the unscrambled
     * state.
     *
     * <p>Where C stores an index into its own array, the port stores the {@link Stats} constant
     * directly, so the identity case reads as {@code setCurrStatMap(stat, stat)} rather than as an
     * assignment of a loop counter. Taking the target as a parameter rather than assuming identity
     * is what lets the scramble path share this method.
     *
     * <p>Nothing checks that the entries across all five stats form a permutation. C has no such
     * check either, and it is the caller building the shuffle that owns the invariant.
     *
     * <p>Function setCurrStatMap commented in full on 260902.
     *
     * @param original the stat slot being written; one of the five real stats, not
     *                 {@code STAT_NONE} or {@code STAT_MAX}
     * @param mapped   the stat that slot should read through; the same stat when unscrambled
     */
    public void setCurrStatMap(Stats original, Stats mapped) {
        this.statMap.put(original, mapped);
    }

    /**
     * Returns one of the player's "maximal" stat values - the port of reading C's
     * {@code p->stat_max[stat]}, and the counterpart of {@link #setStatMax}.
     *
     * <p>Identical in behaviour to {@link #getMaxStatValue}, which was ported first from the same
     * C expression; the two are interchangeable at every call site.
     *
     * <p>Function getStatMax commented in full on 260902.
     *
     * @param stat the stat to read; one of the five real stats, not {@code STAT_NONE} or
     *             {@code STAT_MAX}
     * @return the maximal value of that stat, before drain
     */
    public int getStatMax(Stats stat) {
        return statMax.get(stat);
    }

    /**
     * Records the value a stat was born with - the port of writing C's {@code p->stat_birth[stat]}.
     *
     * <p>Written at birth from the rolled maximum ({@code player-birth.c:274}) - or, on the
     * point-based roller, from the points spent ({@code player-birth.c:689}) - and never touched
     * again by play: drain and gain move {@code stat_cur} and {@code stat_max}, leaving this as the
     * record of where the character started.
     *
     * <p>Two things read it. The roller's undo copies it out to the saved previous roll
     * ({@code player-birth.c:160}) and restores {@code stat_max} and {@code stat_cur} from it on the
     * way back ({@code player-birth.c:204}), which is what makes a re-roll reversible. The savefile
     * writes and reads it as a field of its own ({@code save.c:446}, {@code load.c:732}), so it
     * survives a session rather than being recomputed.
     *
     * <p>The value uses the same encoding as {@link #getMaxStatValue}, and as with the other stat
     * writers nothing is validated on the way in.
     *
     * <p>Function setStatBirth commented in full on 260902.
     *
     * @param stat  the stat to write; one of the five real stats, not {@code STAT_NONE} or
     *              {@code STAT_MAX}
     * @param value the value the character was born with, in the 3-to-18-then-percentile scale
     */
    public void setStatBirth(Stats stat, int value) {
        statsBirth.put(stat, value);
    }

    /**
     * Sets the character's class.
     *
     * <p>This is C's {@code p->class = c} from {@code player_generate} ({@code player-birth.c:989}),
     * which is the only assignment to the field outside loading a savefile. C stores the shared
     * pointer into the class registry, because its class records are read-only data; the port hands
     * the player a private copy instead, and {@link PlayerClass#copy} explains why. Making the copy
     * is the caller's job — this writer takes whatever it is given.
     *
     * <p>Nothing else is recomputed here. In C the class assignment is one line of
     * {@code player_generate}, which goes on to reset the level, the experience factor and the hit
     * dice in the same breath; the port keeps those as separate writers, so a class change made
     * through this method alone leaves the character carrying the previous class's derived values.
     *
     * <p>Function setClass commented in full on 260902.
     *
     * @param playerClass the class the character belongs to, normally a private copy of a registry
     *                    entry
     */
    public void setClass(PlayerClass playerClass) {
        this.playerClass = playerClass;

        // Cache the player class name
        PlayerEventStatusUpdate.updatePlayerStatusClassName(this.playerClass.getName());
    }

    /**
     * Sets the character's race.
     *
     * <p>This is C's {@code p->race = r} ({@code player-birth.c:990}), the companion to
     * {@link #setClass} and subject to the same reasoning: C aliases the registry's read-only
     * record, while the port expects a copy from {@link PlayerRace#copy} so that one character can
     * never write through to the template shared by every other member of the race.
     *
     * <p>As with the class, the values C derives from the race in the following lines of
     * {@code player_generate} — the experience factor, the hit dice, the body — are written by
     * their own methods here and are not refreshed by this call.
     *
     * <p>Function setRace commented in full on 260902.
     *
     * @param race the race the character belongs to, normally a private copy of a registry entry
     */
    public void setRace(PlayerRace race) {
        this.race = race;
    }

    /**
     * Sets the highest level the character has ever reached.
     *
     * <p>C writes {@code p->max_lev} in {@code player_generate}, where birth sets
     * {@code p->max_lev = p->lev = 1} ({@code player-birth.c:993}). Thereafter the field is C's
     * record of the character's true standing: it is driven by {@code max_exp} alone, so draining a
     * character's experience lowers {@code lev} but never {@code max_lev}, and restoring it climbs
     * back to a level already earned rather than earning it twice.
     *
     * <p>The field is {@code int16_t} in C ({@code player.h:528}) but is only ever moved by the
     * {@code PY_MAX_LEVEL}-bounded loops in {@code adjustLevel}, and raised to meet the current level
     * by {@link #updateMaxLevel}. This writer enforces nothing: it is the birth-time and
     * savefile-load path, where the value is already known good.
     *
     * <p>Function setMaxLevel commented in full on 260902.
     *
     * @param level the highest level reached, 1 at birth and never above {@code PY_MAX_LEVEL}
     */
    public void setMaxLevel(int level) {
        this.maxLevel = level;
    }

    /**
     * Sets the character's current level.
     *
     * <p>The other half of C's {@code p->max_lev = p->lev = 1} ({@code player-birth.c:993}).
     * Where {@link #setMaxLevel} records what the character has earned, {@code lev} is what they
     * have right now, and the two part company as soon as experience is drained: the working level
     * follows {@code exp} and can fall, while the maximum follows {@code max_exp} and cannot.
     *
     * <p>No invariant is imposed here. A caller writing a level above the recorded maximum leaves the
     * two out of step until {@link #updateMaxLevel} pulls the maximum up to match.
     *
     * <p>Function setLevel commented in full on 260902.
     *
     * @param level the character's current level, 1 at birth
     */
    public void setLevel(int level) {
        this.level = level;

        // Cache the new player title
        if (playerClass != null)
            PlayerEventStatusUpdate.updatePlayerStatusPlayerTitle(playerClass.getTitle(this.level));

        // Now cache the player level
        PlayerEventStatusUpdate.updatePlayerStatusLevel(this.level);
    }

    /**
     * Sets the character's experience factor.
     *
     * <p>C computes the value at birth rather than storing it per source:
     * {@code p->expfact = p->race->r_exp + p->class->c_exp} ({@code player-birth.c:997}), summing
     * {@link PlayerRace#getExpFactor} and {@link PlayerClass#getExpFactor}. It is a percentage
     * that scales the cost of every level: each threshold in
     * {@code PlayerRegistry.playerExperience} is multiplied by it and divided by 100 before being
     * compared against the character's experience, so 100 means the table price and anything above
     * it means a slower climb.
     *
     * <p>C's field is {@code uint8_t} ({@code player.h:516}) and the port's is an {@code int}. The
     * widening is safe for the shipped data — the largest race and class factors sum well short of
     * 255 — and nothing here range-checks the value, so a caller that invents one outside that
     * range gets a character C could not represent.
     *
     * <p>Function setExpFact commented in full on 260902.
     *
     * @param fact the summed race and class experience factor, as a percentage
     */
    public void setExpFact(int fact) {
        this.expFact = fact;
    }

    /**
     * Replaces the character's structured history ledger - the port of writing C's {@code p->hist},
     * the {@code struct player_history} that holds the log of notable events: birth, levels gained,
     * uniques slain, artifacts found. This is not the background text rolled at birth, which is C's
     * {@code p->history} and is written by {@link #setHistoryBirth}; see {@link #getPlayerHistory}.
     *
     * <p>No ported code calls this. The constructor and {@link #wipe} each build a fresh ledger, and
     * every ported writer adds to the existing one through {@link PlayerHistory#addEntry}. C embeds the
     * struct, so the nearest thing it has to this write is {@code history_clear}
     * ({@code player-history.c}), which empties the ledger rather than replacing it.
     *
     * <p>Function setPlayerHistory commented in full on 260902, rewritten on 261008 after the earlier
     * text described the background-text setter.
     *
     * @param history the ledger to install, kept by reference
     */
    public void setPlayerHistory(PlayerHistory history) {
        this.playerHistory = history;
    }

    /**
     * Returns the saved birth gold, the quickstart copy - the port of reading C's
     * {@code p->au_birth} ({@code player.h}), and the counterpart of {@link #setAUBirth}. See
     * that method for who writes it and when.
     *
     * <p>C reads the field directly at every call site; {@code save_roller_data} is the one that
     * matters here, copying it into the birther record the roller keeps for undo and quickstart
     * ({@code player-birth.c}). {@code PlayerBirth.saveRollerData}
     * is that method's port. The accessor returns {@code long}, as the field and
     * {@link #setAUBirth} hold it, and {@link Birther#setAu} takes a {@code long}, so the value passes
     * through without a conversion.
     *
     * <p>Function getAUBirth commented in full on 260906, field width corrected on 261008.
     *
     * @return the birth gold in gold pieces
     */
    public long getAUBirth() {
        return auBirth;
    }

    /**
     * Replaces this character's quest history - the port of writing C's {@code p->quests}
     * ({@code player.h}).
     *
     * <p>C assigns the field directly wherever a fresh array is allocated - {@code init_player}
     * ({@code player.c:494}) and {@code player_birth} ({@code player-birth.c:432}) both
     * {@code mem_zalloc} one before anything is stored in it, and {@code player_quests_reset}
     * ({@code player-quest.c:158-170}) frees the old array and {@code mem_zalloc}s its
     * replacement before copying the standard quests in. Nothing in C validates the pointer or the
     * array's length against {@code z_info->quest_max} at assignment time; the same is true here.
     * The port's only caller is {@link PlayerQuest#playerQuestsReset}, which builds the whole
     * replacement list before calling this, mirroring {@code player_quests_reset}'s
     * allocate-then-fill order without a separate free step - the old list, if any, is simply
     * dropped in favour of the new one.
     *
     * <p>Function setQuests commented in full on 260903.
     *
     * @param quests the character's new quest history
     */
    public void setQuests(ArrayList<Quest> quests) {
        this.quests = quests;
    }

    /**
     * Replaces this character's transient per-turn bookkeeping - the port of writing C's
     * {@code p->upkeep} ({@code player.h}).
     *
     * <p>C assigns the field directly wherever a fresh struct is allocated - {@code init_player}
     * ({@code player.c:494}) and {@code player_birth} ({@code player-birth.c:432}) both
     * {@code mem_zalloc} a {@code struct player_upkeep} and assign it before populating its
     * {@code inven} and {@code quiver} arrays. Assignment itself does no validation or cleanup of
     * a previous value in either language - {@code player_cleanup_members} ({@code player.c:451})
     * is the C function responsible for freeing the old struct, and it runs separately, not as
     * part of the assignment.
     *
     * <p>Function setUpkeep commented in full on 260903.
     *
     * @param upkeep the character's new transient per-turn bookkeeping
     */
    public void setUpkeep(PlayerUpkeep upkeep) {
        this.playerUpkeep = upkeep;
    }

    /**
     * Replaces this character's timed-effect durations - the port of writing C's {@code p->timed}
     * ({@code player.h}).
     *
     * <p>C assigns the field directly wherever a fresh array is allocated - {@code init_player}
     * ({@code player.c:497}) and {@code player_birth} ({@code player-birth.c:437}) both
     * {@code mem_zalloc} a {@code TMD_MAX}-length {@code int16_t} array and assign it before any
     * duration is set. Assignment itself does no validation of the map's keys or values in either
     * language.
     *
     * <p>Function setTimed commented in full on 260903.
     *
     * @param timed the character's new timed-effect durations, keyed by {@link TimedEffect}
     */
    public void setTimed(Map<TimedEffect, Integer> timed) {
        this.timed = timed;

        // Update cached hallucination value
        if (timed.containsKey(TimedEffect.TMD_IMAGE))
            PlayerEventStatusUpdate.updatePlayerStatusPlayerHallucinating(timed.get(TimedEffect.TMD_IMAGE) != 0);
    }

    /**
     * Replaces this character's object/rune knowledge - the port of writing C's {@code p->obj_k}
     * ({@code player.h}).
     *
     * <p>C assigns the field directly wherever a fresh struct is allocated - {@code init_player}
     * ({@code player.c}) allocates it via {@code object_new} and {@code player_birth}
     * ({@code player-birth.c}) via a bare {@code mem_zalloc}, and both assign it before its
     * {@code brands}/{@code slays}/{@code curses} arrays are populated. Assignment itself does no
     * validation or cleanup of a previous value in either language. Passing {@code null} is
     * accepted here and leaves the player without knowledge, after which {@link #playerKnowsBrand}
     * and {@link #playerKnowsSlay} throw; C has no equivalent state, its pointer being allocated
     * before anything can ask.
     *
     * <p>Function setItemKnowledge commented in full on 261010.
     *
     * @param itemKnowledge the character's new object/rune knowledge
     */
    public void setItemKnowledge(KnownObject itemKnowledge) {
        this.itemKnowledge = itemKnowledge;
    }

    /**
     * Replaces this character's option settings - the port of writing C's {@code p->opts}
     * ({@code player.h}). C assigns the struct directly in {@code player_generate}
     * ({@code player-birth.c:445}), copying {@code opts_save} back onto the freshly wiped player so
     * options persist across a birth/restart. Assignment itself does no validation of the incoming
     * settings in either language.
     *
     * <p>Function setOptions commented in full on 260903.
     *
     * @param options the character's new option settings
     */
    public void setOptions(PlayerOptions options) {
        this.options = options;
    }

    /**
     * Replaces the count of player turns spent resting - the port of writing C's
     * {@code p->resting_turn} ({@code player.h:554}, {@code uint32_t}). C assigns the field directly
     * at both boundaries this mirrors: {@code player_generate} zeroes it on a fresh character
     * ({@code player-birth.c:450}), and {@code rd_u32b} restores the saved count on load
     * ({@code load.c:834}). Neither language validates the incoming value here; the per-turn
     * increment lives separately in {@code resting_turn++} ({@code player-util.c:1492}).
     *
     * <p>Function setRestingTurn commented in full on 260903.
     *
     * @param restingTurn the number of player turns spent resting
     */
    public void setRestingTurn(int restingTurn) {
        this.restingTurn = restingTurn;
    }

    /**
     * Replaces the shape the player is currently in - the port of writing C's {@code p->shape}
     * ({@code player.h}). C assigns the field directly at each of its boundaries: birth sets it to
     * {@code lookup_player_shape("normal")} ({@code player-birth.c:457}), the shapechange effect
     * assigns the chosen form ({@code effect-handler-general.c:3453}), returning to normal form
     * reassigns {@code "normal"} ({@code player-util.c:1053}), and load restores the saved shape
     * ({@code load.c:685}). Assignment itself does no validation in either language; see
     * {@link #getShape} for what a {@code null} shape means in this port and why C never sees one
     * outside a corrupt save.
     *
     * <p>Function setShape commented in full on 260903.
     *
     * @param shape the player's new shape
     */
    public void setShape(PlayerShape shape) {
        this.shape = shape;
    }

    /**
     * Returns this character's object/rune knowledge - the port of reading C's {@code p->obj_k}
     * ({@code player.h}). Live, not a copy; the write path is {@link #setItemKnowledge}. Non-null
     * for a player built by the constructor or {@link #wipe()}, but null if
     * {@link #setItemKnowledge} has been given null.
     *
     * <p>Function getItemKnowledge commented in full on 261010.
     *
     * @return the character's object/rune knowledge, shared with this instance
     */
    public KnownObject getItemKnowledge() {
        return this.itemKnowledge;
    }

    /**
     * Returns the character's age in years - the port of reading C's {@code p->age}
     * ({@code player.h:518}). C has no equivalent accessor function; every C site reads the struct
     * field directly. The write path, including how the value is rolled at birth, is
     * {@link #setAge}.
     *
     * <p>Function getAge commented in full on 260906.
     *
     * @return the character's age in years
     */
    public int getAge() {
        return age;
    }

    /**
     * Sets the saved birth gold, the quickstart copy - the port of C's {@code p->au_birth}
     * ({@code player.h}).
     *
     * <p>Birth writes it from the same figure that opens the working purse, in one statement -
     * {@code p->birthAU = p->au_birth = z_info->start_gold} ({@code player-birth.c}) - and nothing
     * in play touches it afterwards, so it keeps the sum the character was born with however much
     * the working total is later spent down.
     *
     * <p>Quickstart is the reader, and it treats the two fields differently from the way it treats
     * the height and weight pair. It copies this field out to the saved character
     * ({@code player-birth.c}), but coming back in it restores only the birth copy from the
     * saved value and re-opens the working purse from the data file:
     * {@code player->au_birth = saved->birthAU; player->birthAU = z_info->start_gold}
     * ({@code player-birth.c}). The save file carries the two separately
     * ({@code save.c}, {@code load.c}).
     *
     * <p>The point-based roller writes this field a second way while the character is being built,
     * as {@code z_info->start_gold + (50 * points_left)}, so that unspent stat points show as gold
     * ({@code player-birth.c}). That figure does not reach the started game: every caller of
     * {@code recalculate_stats} sits in the point-based birth commands, and accepting the character
     * runs {@code get_money} afterwards ({@code player-birth.c}), which overwrites both fields
     * with the plain starting sum.
     *
     * <p>C holds it as {@code int32_t} and the port as {@code long}; see {@link #getAU()}.
     *
     * <p>Function setAUBirth commented in full on 260902, field width corrected on 261008.
     *
     * @param birthAU the birth gold in gold pieces
     */
    public void setAUBirth(long birthAU) {
        this.auBirth = birthAU;
    }

    /**
     * Returns the saved birth weight, the quickstart copy - the port of reading C's
     * {@code p->wt_birth}, and the counterpart of {@link #setWeightBirth}. See that method for who
     * writes it, when, and why the port's {@code int} is interchangeable with C's {@code int16_t}.
     *
     * <p>C reads the field directly at every call site; {@code save_roller_data} is the one that
     * matters here, copying it into the birther record kept for undo and quickstart
     * ({@code player-birth.c:154}). {@code PlayerBirth.saveRollerData}
     * is that method's port.
     *
     * <p>Function getWeightBirth commented in full on 260906.
     *
     * @return the birth weight in pounds
     */
    public int getWeightBirth() {
        return wtBirth;
    }

    /**
     * Returns the saved birth height, the quickstart copy - the port of reading C's
     * {@code p->ht_birth}, and the counterpart of {@link #setHeightBirth}. See that method for who
     * writes it, when, and why the port's {@code int} is interchangeable with C's {@code int16_t}.
     *
     * <p>C reads the field directly at every call site; {@code save_roller_data} is the one that
     * matters here, copying it into the birther record kept for undo and quickstart
     * ({@code player-birth.c:155}). {@code PlayerBirth.saveRollerData}
     * is that method's port.
     *
     * <p>Function getHeightBirth commented in full on 260906.
     *
     * @return the birth height in inches
     */
    public int getHeightBirth() {
        return htBirth;
    }

    /**
     * Returns one of the values a stat was born with - the port of reading C's
     * {@code p->stat_birth[stat]}, and the counterpart of {@link #setStatBirth}. See that method for
     * who writes it and when.
     *
     * <p>Identical in behaviour to {@link #getStatMax}: the same 3-to-18-then-percentile encoding,
     * the same unchecked {@code HashMap} lookup, and the same C-side loop reading each of the five
     * real stats in turn. {@code save_roller_data} is where the port has verified the loop -
     * {@code tosave->stat[i] = player->stat_birth[i]} ({@code player-birth.c:159-160}), ported as the
     * {@code Stats}-keyed loop in
     * {@code PlayerBirth.saveRollerData}.
     *
     * <p>Function getStatBirth commented in full on 260906.
     *
     * @param stat the stat to read; one of the five real stats, not {@code STAT_NONE} or
     *             {@code STAT_MAX}
     * @return the value that stat was born with, in the 3-to-18-then-percentile scale
     */
    public int getStatBirth(Stats stat) {
        return statsBirth.get(stat);
    }

    /**
     * Returns the character's full name - the port of reading C's {@code p->full_name}
     * ({@code player.h}).
     *
     * <p>C holds the name as a fixed {@code char[PLAYER_NAME_LEN]} and writes it with
     * {@code my_strcpy} at each of its several sites - birth naming ({@code ui-birth.c}), the in-play
     * rename command ({@code ui-player.c}), quickstart's roller restore ({@code player-birth.c}) and
     * the save-file loader ({@code load.c}). The port's {@code String} field has no fixed size of its
     * own, so {@link #setFullName} reproduces {@code my_strcpy}'s effective 31-character cap by
     * truncating on write instead.
     *
     * <p>{@code save_roller_data} is a read this class has a ported counterpart for -
     * {@code my_strcpy(tosave->name, player->full_name, ...)} ({@code player-birth.c}), ported as
     * {@code toSave.setName(player.getFullName())} in {@code PlayerBirth.saveRollerData} - and
     * {@code PlayerBirth.doCmdBirthInit} reads the name to bump a dynastic suffix. The writers that
     * reach {@link #setFullName} are listed on that method.
     *
     * <p>Function getFullName commented in full on 260906, updated on 260907 when {@link #setFullName}
     * gained a write path, callers refreshed on 261008.
     *
     * @return the character's full name, truncated to 31 characters by {@link #setFullName}, or
     *         {@code null} before it has been set
     */
    public String getFullName() {
        return fullName;
    }

    /**
     * Returns the character's background history text - the port of reading C's {@code p->history}
     * ({@code player.h:573}), and the counterpart of {@link #setHistoryBirth}. See that method for
     * who writes it and when.
     *
     * <p>Unlike {@link #getWeightBirth}, {@link #getHeightBirth} and {@link #getAUBirth}, there is no
     * plain {@code getHistory} alongside this accessor - C's {@code p->history} has no working/birth
     * pair the way {@code wt}/{@code wt_birth} does, so despite the name this is the only place the
     * background text lives: read directly by the character screen ({@code ui-player.c:871}) and
     * written to the save file ({@code save.c:426}), read back from it ({@code load.c:663-664}).
     *
     * <p>Function getHistoryBirth commented in full on 260906.
     *
     * @return the character's background history text, or {@code null} before one has been rolled
     */
    public String getHistoryBirth() {
        return this.historyBirth;
    }

    /**
     * Sets the character's full name - the port of writing C's {@code p->full_name}
     * ({@code player.h}), truncating the way C's {@code my_strcpy} does when it copies into the
     * fixed {@code char[PLAYER_NAME_LEN]} buffer.
     *
     * <p>C's {@code my_strcpy(buf, src, bufsize)} ({@code z-util.c}) only shortens {@code src}
     * when its length reaches {@code bufsize}, in which case it keeps the first {@code bufsize - 1}
     * characters and terminates the buffer; a shorter {@code src} is copied unchanged. With
     * {@code PLAYER_NAME_LEN} at 32 ({@code option.h}), that means names up to 31 characters pass
     * through untouched and anything from 32 characters up is cut to the first 31. The port's
     * {@code String} has no buffer to terminate, so {@code Math.min(31, name.length())} picks out
     * the same cutover directly: the full length below it, 31 at and above it.
     *
     * <p>The ported callers are {@code PlayerBirth.doCmdChooseName} (the name typed at the birth
     * screen), {@code PlayerBirth.LoadRollerData} (quickstart's roller restore, C's
     * {@code my_strcpy(player->full_name, saved->name, sizeof(player->full_name))}) and
     * {@code PlayerBirth.doCmdBirthInit} (the dynastic suffix bump, which C performs by writing through
     * the name buffer). C's in-play rename command ({@code ui-player.c}) and the save-file loader
     * ({@code load.c}) have no caller here yet.
     *
     * <p>The new name is also forwarded to the UI's status cache in {@link PlayerEventStatusUpdate}.
     *
     * <p>Function setFullName coded on 260907, commented in full on 260907, callers refreshed on 261008.
     *
     * @param name the character's full name; lengths of 31 characters or fewer are stored as given,
     *             longer ones are truncated to the first 31 characters
     */
    public void setFullName(String name) {
        int length = Math.min(31, name.length());
        this.fullName = name.substring(0, length);
        PlayerEventStatusUpdate.updatePlayerStatusPlayerName(this.fullName);
    }

    /**
     * Sets the character's background history text - the port of writing C's {@code p->history}
     * ({@code player.h}).
     *
     * <p>The ported writers are all in {@code PlayerBirth}. {@code playerGenerate} rolls a fresh text
     * from the race's history chart whenever the caller has not asked to keep the existing one, as C's
     * {@code p->history = get_history(p->race->history)} does ({@code player-birth.c}), and
     * {@code doCmdRollStats} re-rolls it the same way. {@code doCmdChooseHistory} stores text the
     * player typed. {@code saveRollerData} hands the current text to the birther snapshot and then
     * nulls this field, matching C's {@code player->history = NULL;}, and {@code LoadRollerData}
     * restores it from a snapshot.
     *
     * <p>C frees the string it is about to overwrite first, guarding the write with
     * {@code if (p->history) string_free(p->history)} ({@code player-birth.c}); the port needs no
     * equivalent guard, since the old reference is simply replaced and left for the garbage collector
     * rather than leaked.
     *
     * <p>Function setHistoryBirth commented in full on 260906, callers refreshed on 261008.
     *
     * @param historyBirth the background history text, or {@code null} to clear it
     */
    public void setHistoryBirth(String historyBirth) {
        this.historyBirth = historyBirth;
    }

    /**
     * Resets both spell-tracking lists and refills each to {@code numSpells} entries - the
     * port of C's paired {@code mem_zalloc} calls for {@code p->spell_flags} and
     * {@code p->spell_order} in {@code player_spells_init} ({@code player-spell.c}).
     * Both lists are cleared before refilling, so a repeat call reproduces C's fresh,
     * freshly-zeroed allocation rather than appending onto whatever was left from a previous
     * call. {@code spellFlags} is refilled with {@code 0} (no spell yet learned in that
     * slot); {@code spellOrder} is refilled with {@code value}, which the sole caller,
     * {@link PlayerMagic#playerSpellsInit(Player)}, always passes as {@code 99} - C's
     * sentinel for "no learned spell occupies this order slot".
     *
     * <p>Function initSpellOrder coded on 260908, commented in full on 261014.
     *
     * @param numSpells the number of spell slots to allocate, taken from the player's
     *                  class's total spell count
     * @param value     the sentinel value written into every {@code spellOrder} slot; the
     *                  only current caller always passes {@code 99}
     */
    public void initSpellOrder(int numSpells, int value) {
        spellOrder.clear();
        spellFlags.clear();

        for (int i = 0; i < numSpells; i++) {
            spellOrder.add(value);
            spellFlags.add(0);
        }
    }

    /**
     * Sets whether the player has died - the port of C's direct assignments to
     * {@code p->is_dead}, made at each place the game needs to mark death or revive the
     * player (for example {@code player_death} in {@code player-util.c}, the suicide
     * command in {@code cmd-misc.c}, and the cheat-death revive path in
     * {@code savefile.c}). C has no dedicated setter for the field; this method is the
     * single Java choke point those call sites port onto.
     *
     * <p>Function setIsDead coded on 260908, commented in full on 260908.
     *
     * @param isDead {@code true} to mark the player dead, {@code false} to revive them
     */
    public void setIsDead(boolean isDead) {
        this.isDead = isDead;
    }

    /**
     * Sets the player's current experience total - the port of writing C's {@code p->exp}.
     *
     * <p>Nothing here clamps or validates the value: C's bare assignment does not either, and
     * {@link #adjustLevel(boolean)} is what floors it at zero and caps it at
     * {@link PlayerRegistry#PY_MAX_EXP} afterwards. {@link #playerExpGain} and {@link #playerExpLose}
     * are the two callers that reach this in the ordinary course of play.
     *
     * <p>Function setExp commented in full on 260927.
     *
     * @param exp the current experience total to store
     */
    public void setExp(long exp) {
        this.exp = exp;

        // Cache the player experience
        PlayerEventStatusUpdate.updatePlayerStatusExperience(this.exp);
    }

    /**
     * Returns the player's highest experience total yet held - the port of reading C's
     * {@code p->max_exp}. Never drained below by {@link #playerExpLose} the way {@link #getExp} can
     * be; only {@link #adjustLevel(boolean)} and a permanent loss move it, and {@link #getMaxLevel}
     * is driven from it alone.
     *
     * <p>Function getMaxExp commented in full on 260927.
     *
     * @return the player's highest experience total yet held
     */
    public long getMaxExp() {
        return maxExp;
    }

    /**
     * Sets the player's highest experience total yet held - the port of writing C's
     * {@code p->max_exp}.
     *
     * <p>Nothing here clamps or validates the value, matching C's bare assignment;
     * {@link #adjustLevel(boolean)} is what floors it at zero and caps it at
     * {@link PlayerRegistry#PY_MAX_EXP} afterwards.
     *
     * <p>Function setMaxExp commented in full on 260927.
     *
     * @param maxExp the highest experience total to store
     */
    public void setMaxExp(long maxExp) {
        this.maxExp = maxExp;

        // Cache the player max experience
        PlayerEventStatusUpdate.updatePlayerStatusMaxExperience(this.maxExp);
    }

    /**
     * Returns whether the player is in wizard mode - the port of reading C's {@code p->wizard}.
     *
     * <p>Function isWizard commented in full on 260927.
     *
     * @return {@code true} while the player is in wizard mode
     */
    public boolean isWizard() {
        return this.isWizard;
    }

    /**
     * Returns whether the player has won the game - the port of reading C's
     * {@code p->total_winner}.
     *
     * <p>Function isWinner commented in full on 260927.
     *
     * @return {@code true} once the player has won the game
     */
    public boolean isWinner() {
        return totalWinner;
    }

    /**
     * Returns the highest character level the player has ever reached - the port of reading C's
     * {@code p->max_lev}, and the counterpart of {@link #setMaxLevel}. See that method for who
     * writes it and when.
     *
     * <p>Function getMaxLevel commented in full on 260927.
     *
     * @return the highest character level reached, never above {@code PY_MAX_LEVEL}
     */
    public int getMaxLevel() {
        return maxLevel;
    }

    /**
     * Returns the character's experience factor - the port of reading C's {@code p->expfact}, and
     * the counterpart of {@link #setExpFact}. See that method for how the value is derived, what
     * it scales, and why the port's {@code int} is interchangeable with C's {@code uint8_t}.
     *
     * <p>Function getExpFact commented in full on 260928.
     *
     * @return the summed race and class experience factor, as a percentage
     */
    public int getExpFact() {
        return expFact;
    }

    /**
     * Asks whether this character can read a brand — the port of C's {@code player_knows_brand},
     * a bare lookup in {@code p->obj_k->brands}.
     *
     * <p>A convenience on the player so that a caller holding a {@link Player} need not reach into
     * {@link #itemKnowledge} itself; it asks about the exact brand given, which is the same as asking
     * about its group because learning any member of a group marks every same-named brand. The static
     * {@link PlayerKnowledge#knowsBrand} answers the same question from the other side.
     *
     * <p>A player straight from the constructor or {@link #wipe()} owns an empty knowledge object,
     * so this answers {@code false} for every brand until something is learned. It throws a
     * {@code NullPointerException} only if the knowledge object has been removed with
     * {@link #setItemKnowledge(KnownObject) setItemKnowledge(null)}, as {@link #getItemKnowledge()}
     * then answers null.
     *
     * <p>Function playerKnowsBrand coded before 261003, commented in full on 261010.
     *
     * @param brand the brand to ask about
     * @return true if the character recognizes this brand
     */
    public boolean playerKnowsBrand(Brand brand) {
        return getItemKnowledge().brandIsKnown(brand);
    }

    /**
     * Asks whether this character can read a slay — the port of C's {@code player_knows_slay}, a
     * bare lookup in {@code p->obj_k->slays}.
     *
     * <p>The sibling of {@link #playerKnowsBrand}, and the same in every respect that matters:
     * learning any slay that kills the same monsters marks them all, so asking about the exact slay
     * given gives the same answer as asking about its group. A fresh player answers {@code false};
     * the call throws a {@code NullPointerException} only if the knowledge object was removed.
     * {@link PlayerKnowledge#knowsSlay} is the static counterpart.
     *
     * <p>Function playerKnowsSlay coded before 261003, commented in full on 261010.
     *
     * @param slay the slay to ask about
     * @return true if the character recognizes this slay
     */
    public boolean playerKnowsSlay(Slay slay) {
        return getItemKnowledge().slayIsKnown(slay);
    }
}