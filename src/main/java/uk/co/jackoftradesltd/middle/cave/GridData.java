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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.middle.cave.enums.GridLightLevel;
import uk.co.jackoftradesltd.middle.cave.enums.SquareEnum;
import uk.co.jackoftradesltd.middle.cave.enums.TerrainFlags;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.game.globals.registry.TerrainRegistry;
import uk.co.jackoftradesltd.middle.monsters.Monster;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterFlag;
import uk.co.jackoftradesltd.middle.numerics.RandomValueUtils;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.middle.objects.ObjectIgnore;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionEnum;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;

import java.util.Iterator;
import java.util.List;

/**
 * The fully-resolved "what should be drawn here" view of a single dungeon grid:
 * the visible monster (or none), terrain feature, object(s), trap and lighting,
 * taking into account the player's knowledge, line of sight and hallucination.
 * This is the Java port of the C original's {@code struct grid_data} ({@code cave.h}) and its
 * filler {@code map_info()} ({@code cave-map.c}), which the display layer consults to decide
 * each cell's glyph and colour.
 *
 * <p>Two C fields change shape. {@code m_idx} is split in two: {@link #monster} holds the real
 * visible occupant, and {@link #monsterIndex} is only C's hallucination marker (1). {@code f_idx}
 * is a {@link Feature} object rather than an index into {@code f_info}. Every other field has a
 * same-meaning counterpart.
 *
 * <p>The data is all read from the live level and the player's remembered level, and
 * {@link #mapInfo(Loc)} also memorizes the grid when it is in view, so it is not a pure query.
 *
 * <p>Class GridData coded before 261127, commented in full on 261128, checked against
 * {@code map_info} on 261201.
 *
 * @author Rowan Crowther
 */
public class GridData {
    /**
     * Logger that records the one failure {@link #mapInfo(Loc)} throws for: a grid outside the
     * level.
     *
     * <p>Field logger coded before 261127, commented in full on 261128, reworded on 261128 when the
     * monster-index check was removed.
     */
    private static final Logger logger = LogManager.getLogger(GridData.class);

    /**
     * The real monster to draw on this grid, or {@code null} if none is shown. {@code null} on the
     * player's grid, on an empty grid, and when the occupant is not visible
     * ({@code MFLAG_VISIBLE} off). It is the real-occupant half of C's {@code m_idx}; C holds an
     * index, Java holds the monster.
     *
     * <p>Field monster coded before 261127, commented in full on 261128.
     */
    private Monster monster;
    /**
     * The hallucinated-monster marker: 1 when hallucination invents a monster on an otherwise
     * empty grid, 0 otherwise. It is the marker half of C's {@code m_idx}, where the value 1
     * tells {@code grid_data_as_text} ({@code ui-map.c}) to pick a random monster. It never holds
     * a real occupant's index, and {@link #mapInfo(Loc)} resets it to 0 on every call.
     *
     * <p>Field monsterIndex coded before 261127, commented in full on 261128.
     */
    private int monsterIndex;
    /**
     * The terrain feature to draw: the one the player's memory holds for the grid, with any mimic
     * resolved. C's {@code f_idx}, which is an index into {@code f_info}; here the {@link Feature}
     * itself.
     *
     * <p>Field feature coded before 261127, commented in full on 261128.
     */
    private Feature feature;
    /**
     * The kind of the first remembered object that is neither unaware nor ignored, or {@code null}
     * if there is none. While hallucinating it may be the first registered kind instead, which
     * only marks "draw some object". C's {@code first_kind}.
     *
     * <p>Field firstKind coded before 261127, commented in full on 261128.
     */
    private ObjectKind firstKind;
    /**
     * The trap shown on this grid, or {@code null} if none: the first remembered trap, glyph or web
     * that is not disabled. C's {@code trap}, a single pointer.
     *
     * <p>Field trap coded on 261128 (replacing the list field trapList), commented in full on 261128.
     */
    private Trap trap;

    /**
     * True when a second remembered object, neither unaware nor ignored, follows the first, so the
     * grid is drawn as a pile. C's {@code multiple_objects}.
     *
     * <p>Field multipleObjects coded before 261127, commented in full on 261128.
     */
    private boolean multipleObjects;
    /**
     * True when the player's memory of this grid holds an unaware object: something they know is
     * there but whose kind they have not yet seen (the unknown-item kind). C's {@code unseen_object}.
     *
     * <p>Field unseenObjects coded before 261127, commented in full on 261128.
     */
    private boolean unseenObjects;
    /**
     * True when the player's memory of this grid holds unaware money: gold they know is there but
     * have not yet seen (the unknown-gold kind). C's {@code unseen_money}.
     *
     * <p>Field unseenMoney coded before 261127, commented in full on 261128.
     */
    private boolean unseenMoney;

    /**
     * The lighting level the grid is coloured with. {@code LIGHTING_LIT} unless the grid is in view
     * (then {@code LOS}, {@code TORCH} or {@code DARK} by the rules in {@link #mapInfo(Loc)}).
     * C's {@code lighting}.
     *
     * <p>Field lighting coded before 261127, commented in full on 261128.
     */
    private GridLightLevel lighting;
    /**
     * Whether the player can currently see the grid: the live level's {@code SQUARE_SEEN} flag.
     * C's {@code in_view}.
     *
     * <p>Field inView coded before 261127, commented in full on 261128.
     */
    private boolean inView;
    /**
     * Whether the player occupies this grid: the live level's occupant marker is negative.
     * C's {@code is_player}.
     *
     * <p>Field isPlayer coded before 261127, commented in full on 261128.
     */
    private boolean isPlayer;
    /**
     * Whether the display should draw a random monster or object here. It starts as "the player
     * has {@code TMD_IMAGE}", then {@link #mapInfo(Loc)} switches it off for a grid that has
     * neither a monster nor an object and loses both hallucination draws. C's {@code hallucinate}.
     *
     * <p>Field hallucinate coded before 261127, commented in full on 261128.
     */
    private boolean hallucinate;

    /**
     * Builds a grid-data holding exactly the values given. It does not look at any cave; call
     * {@link #mapInfo(Loc)} to fill it from a grid. {@code mapInfo} resets or recomputes every
     * field, so values passed here survive only until that call. C has no constructor: its callers
     * declare a {@code grid_data} (zero-initialized in {@code is_unknown}, {@code obj-util.c}) and
     * pass it to {@code map_info}.
     *
     * <p>Function GridData coded on 261128, commented in full on 261128.
     *
     * @param feature         the terrain feature to display
     * @param firstKind       the first displayed object kind, or {@code null}
     * @param hallucinate     whether hallucination applies to this grid
     * @param inView          whether the grid is in the player's view
     * @param isPlayer        whether the player occupies the grid
     * @param lighting        the lighting level to draw with
     * @param monster         the visible monster, or {@code null}
     * @param monsterIndex    1 to mark a hallucinated monster, otherwise 0
     * @param multipleObjects whether more than one displayed object is present
     * @param trap            the displayed trap
     * @param unseenMoney     whether unaware money is present
     * @param unseenObjects   whether an unaware object is present
     */
    public GridData(Feature feature, ObjectKind firstKind, boolean hallucinate, boolean inView, boolean isPlayer, 
                    GridLightLevel lighting, Monster monster, int monsterIndex, boolean multipleObjects, 
                    Trap trap, boolean unseenMoney, boolean unseenObjects) {
        this.feature = feature;
        this.firstKind = firstKind;
        this.hallucinate = hallucinate;
        this.inView = inView;
        this.isPlayer = isPlayer;
        this.lighting = lighting;
        this.monster = monster;
        this.monsterIndex = monsterIndex;
        this.multipleObjects = multipleObjects;
        this.trap = trap;
        this.unseenMoney = unseenMoney;
        this.unseenObjects = unseenObjects;
    }

    /**
     * Fills this grid-data for one grid, the port of C's {@code map_info} ({@code cave-map.c}).
     * It works from two chunks: the live level (C's {@code cave}) and the player's memory of it
     * (C's {@code player->cave}). In order:
     * <ul>
     *   <li>Every value is cleared: no first kind, no trap, no pile, lighting {@code LIT}, nothing
     *   unseen, hallucination marker 0.</li>
     *   <li>In-view, player and hallucination flags are read, and the occupant is the live
     *   monster unless the grid is the player's.</li>
     *   <li>For a grid in view, lighting is worked out and the grid is memorized. Next to the
     *   player, a {@code PF_UNLIGHT} player with light 1 or less sees a lit grid as {@code LOS}
     *   and an unlit one as {@code DARK}; any other player sees a lit grid as {@code TORCH} with
     *   {@code view_yellow_light} on and {@code LOS} with it off. Away from the player, a lit grid
     *   is {@code LOS}. Anything else stays {@code LIT}.</li>
     *   <li>The feature drawn is always the one the player's memory holds, with any mimic
     *   resolved. The live-level read at the top, and {@code FEAT_NONE} for an unknown grid, are
     *   both overwritten by it, as in C.</li>
     *   <li>The trap is the first one in the remembered grid's list that is a trap, glyph or web
     *   with timeout 0. The scan runs only when that list is not empty and the player knows the
     *   grid's terrain. The {@code SQUARE_TRAP} flag is not consulted.</li>
     *   <li>The remembered pile is walked: unknown gold sets unseen money, an unknown item sets
     *   unseen object, an ignored known object is skipped, the first other kind is the first
     *   kind, and a second one marks a pile and ends the walk.</li>
     *   <li>A monster that is not visible is dropped.</li>
     *   <li>While hallucinating on a grid with no monster and no first kind, a
     *   {@code one_in_(128)} on a non-{@code FEAT_PERM} grid invents a monster (marker 1);
     *   failing that, a second one invents an object (the first registered kind); failing both,
     *   hallucination is switched off for the grid.</li>
     * </ul>
     *
     * <p>C's {@code else if (square_isglow(cave, grid))} branch, which only sets
     * {@code LIGHTING_LIT}, is not ported: lighting already holds {@code LIT} from the clearing
     * at the top, so the branch changes nothing. The two unaware kinds are compared by identity
     * with {@link ObjectRegistry#unknownGoldKind} and {@link ObjectRegistry#unknownItemKind}, as
     * C compares pointers; {@code ObjectKind} does not override {@code equals}.
     *
     * <p><b>Outstanding:</b> the "ignored known object" test is
     * {@link ObjectIgnore#ignoreKnownItemOk}, which is still a stub answering {@code false}, so no
     * remembered object is yet hidden as ignored. C's version also takes the player, which the
     * port's signature drops. Nothing in this method changes when the stub is filled in.
     *
     * <p>C asserts the grid is below the level's width and height; Java throws
     * {@link IndexOutOfBoundsException} for any grid outside the level, including negative
     * coordinates, which C does not assert on.
     *
     * <p>C ends with two asserts: the feature index is below {@code FEAT_MAX}, and, when not
     * hallucinating, the occupant's index is below {@code mon_max}. Neither is ported. The first
     * has no Java equivalent, since the feature is an object. The second has nothing to guard: the
     * occupant's index is never read from the square here, so outside hallucination it is always
     * {@code 0}, and the roster has no {@code mon_max} to compare it with. The real occupant
     * reaches this class only through {@code Chunk.getMonster}, which answers {@code null} for an
     * id the roster does not hold, so an invalid occupant cannot get in. Decided on 261128.
     *
     * <p>Function mapInfo coded before 261127, commented in full on 261128, assert note reworded
     * on 261128 when the monster-index check and the method's {@code throws} clause were removed,
     * dead-branch and ignore-stub notes added on 261201.
     *
     * @param grid the dungeon grid to describe
     * @throws IndexOutOfBoundsException if the grid is outside the level
     */
    public void mapInfo(Loc grid) {
        Chunk cave = GameState.getCave();
        if (!cave.inBounds(grid)) {
            String message = "Grid location out of bounds! " + grid;
            IndexOutOfBoundsException ex = new IndexOutOfBoundsException(message);
            logger.error(message, ex);
            throw ex;
        }

        Player player = GameState.getPlayer();
        Chunk playerCave = player.getCave();

        firstKind = null;
        trap = null;
        multipleObjects = false;
        lighting = GridLightLevel.LIGHTING_LIT;
        unseenObjects = false;
        unseenMoney = false;
        monsterIndex = 0;

        feature = cave.getSquare(grid).getFeature();
        feature = feature.getMimic();

        inView = cave.squareIsSeen(grid);
        isPlayer = cave.squareIsPlayer(grid);
        monster = isPlayer ? null : cave.getMonster(grid);
        hallucinate = player.getTimedEffect(TimedEffect.TMD_IMAGE) > 0;

        // Lighting
        if (inView) {
            boolean lit = cave.squareIsLit(grid);

            if (cave.squareHasInfoFlag(grid, SquareEnum.SQUARE_CLOSE_PLAYER)) {
                if (player.hasPlayerFlag(PlayerFlag.PF_UNLIGHT) && player.getStateLight() <= 1) {
                    lighting = lit
                            ? GridLightLevel.LIGHTING_LOS
                            : GridLightLevel.LIGHTING_DARK;
                } else if (lit) {
                    lighting = player.opt(PlayerOptionEnum.OP_view_yellow_light)
                            ? GridLightLevel.LIGHTING_TORCH
                            : GridLightLevel.LIGHTING_LOS;
                }
            } else if (lit) {
                lighting = GridLightLevel.LIGHTING_LOS;
            }

            cave.squareMemorize(grid);
        } else if (!cave.isKnown(grid)) {
            feature = TerrainRegistry.lookupFeature(TerrainFlags.FEAT_NONE);
        }
        // C's map_info has a branch here (else if (square_isglow(cave, grid))) which is
        // a no-op as all it does is set g->lighting to LIGHTING_LIT, which is already its value
        // (from the clearing at the top). Removed as dead code.

        // Use the known feature, resolving a mimic. C's map_info does this twice on purpose: the
        // real-feature read above (C marks it "remove later") and the FEAT_NONE set for an unknown
        // grid are both overwritten here by what the player's memory holds.
        feature = playerCave.getSquare(grid).getFeature();
        feature = feature.getMimic();
        
        // Traps
        if (playerCave.getSquare(grid).getTrap() != null && cave.isKnown(grid)) {
            List<Trap> traps = playerCave.getSquare(grid).getTraps();
            for (Trap caveTrap : traps) {
                if (caveTrap.hasTrap(TrapEnum.TRF_TRAP) || caveTrap.hasTrap(TrapEnum.TRF_GLYPH) || caveTrap.hasTrap(TrapEnum.TRF_WEB)) {
                    if (caveTrap.getTimeout() == 0) {
                        trap = caveTrap;
                        break;
                    }
                }
            }
        }

        // Objects
        Iterator<ItemObject> pileIterator = playerCave.getPileIterator(grid);
        while (pileIterator.hasNext()) {
            ItemObject item = pileIterator.next();
            if (item.getKind().equals(ObjectRegistry.unknownGoldKind)) {
                unseenMoney = true;
            } else if (item.getKind().equals(ObjectRegistry.unknownItemKind)) {
                unseenObjects = true;
            } else if (ObjectIgnore.ignoreKnownItemOk(item)) {
                // Item stays hidden
            } else if (firstKind == null) {
                firstKind = item.getKind();
            } else {
                multipleObjects = true;
                break;
            }
        }

        // Monsters
        if (monster != null && !monster.hasMonsterFlag(MonsterFlag.MFLAG_VISIBLE)) {
                monster = null;
        }

        // Hallucination
        if (hallucinate && monster == null && firstKind == null) {
            if (RandomValueUtils.oneIn(128) && !feature.isPermanent())
                monsterIndex = 1;
            else if (RandomValueUtils.oneIn(128) && !feature.isPermanent())
                // Any kind will do: a hallucinated object only needs firstKind to be non-null, and
                // the display picks a random one. C uses k_info, the first kind, as here.
                firstKind = ObjectRegistry.getObjectKinds().getFirst();
            else
                hallucinate = false;
        }
    }

    /**
     * Returns the terrain feature to draw. After {@link #mapInfo(Loc)} this is the feature the
     * player's memory holds for the grid, with any mimic resolved. C's {@code f_idx}.
     *
     * <p>Function getFeature coded on 261128, commented in full on 261128.
     *
     * @return the feature to display
     */
    public Feature getFeature() {
        return feature;
    }

    /**
     * Returns the first object kind to draw. After {@link #mapInfo(Loc)} this is the kind of the
     * first remembered object that is neither unaware nor ignored. When hallucinating it may
     * instead be the first registered kind, which only marks that an object should be shown.
     * C's {@code first_kind}.
     *
     * <p>Function getFirstKind coded on 261128, commented in full on 261128.
     *
     * @return the first displayed kind, or {@code null} if no object is shown
     */
    public ObjectKind getFirstKind() {
        return firstKind;
    }

    /**
     * Returns whether hallucination applies to this grid. After {@link #mapInfo(Loc)} it is true
     * only when the player is hallucinating and the grid shows a monster or an object, real or
     * invented. The display then draws a random one in its place. C's {@code hallucinate}.
     *
     * <p>Function isHallucinate coded on 261128, commented in full on 261128.
     *
     * @return true if the grid's contents should be drawn as hallucinations
     */
    public boolean isHallucinate() {
        return hallucinate;
    }

    /**
     * Returns whether the grid is in the player's view. C's {@code in_view}.
     *
     * <p>Function isInView coded on 261128, commented in full on 261128.
     *
     * @return true if the player can currently see the grid
     */
    public boolean isInView() {
        return inView;
    }

    /**
     * Returns whether the player occupies the grid. C's {@code is_player}.
     *
     * <p>Function isPlayer coded on 261128, commented in full on 261128.
     *
     * @return true if the player is on this grid
     */
    public boolean isPlayer() {
        return isPlayer;
    }

    /**
     * Returns the lighting level the grid is drawn with. C's {@code lighting}.
     *
     * <p>Function getLighting coded on 261128, commented in full on 261128.
     *
     * @return the lighting level
     */
    public GridLightLevel getLighting() {
        return lighting;
    }

    /**
     * Returns the real monster to draw. After {@link #mapInfo(Loc)} it is {@code null} on the
     * player's grid, on an empty grid, and when the occupant is not visible. C carries this
     * monster as an index in {@code m_idx}. Java holds the monster itself, so a hallucinated
     * monster is marked by {@link #getMonsterIndex()} instead.
     *
     * <p>Function getMonster coded on 261128, commented in full on 261128.
     *
     * @return the visible monster, or {@code null}
     */
    public Monster getMonster() {
        return monster;
    }

    /**
     * Returns the hallucinated-monster marker. After {@link #mapInfo(Loc)} it is 1 when
     * hallucination invents a monster on an otherwise empty grid, and 0 otherwise. C uses
     * {@code m_idx = 1} for the same purpose. The real occupant is {@link #getMonster()}, not
     * this value.
     *
     * <p>Function getMonsterIndex coded on 261128, commented in full on 261128.
     *
     * @return 1 for a hallucinated monster, otherwise 0
     */
    public int getMonsterIndex() {
        return monsterIndex;
    }

    /**
     * Returns whether more than one displayed object is present. After {@link #mapInfo(Loc)} it
     * is true when a second remembered object, neither unaware nor ignored, follows the first
     * one, so the grid is drawn as a pile. C's {@code multiple_objects}.
     *
     * <p>Function isMultipleObjects coded on 261128, commented in full on 261128.
     *
     * @return true if the grid shows a pile
     */
    public boolean isMultipleObjects() {
        return multipleObjects;
    }

    /**
     * Returns the trap to draw. After {@link #mapInfo(Loc)} it is the first trap, glyph or web on
     * the remembered grid whose timeout is 0, found only when the remembered grid's trap list is
     * not empty and the player knows its terrain. The {@code SQUARE_TRAP} flag plays no part, as
     * in C, which tests {@code square_trap} (the list head), not {@code square_istrap}. C's
     * {@code trap}.
     *
     * <p>Function getTrap coded on 261128, commented in full on 261128.
     *
     * @return the displayed trap, or {@code null} if none is shown
     */
    public Trap getTrap() {
        return trap;
    }

    /**
     * Returns whether unaware money is remembered on the grid. C's {@code unseen_money}.
     *
     * <p>Function isUnseenMoney coded on 261128, commented in full on 261128.
     *
     * @return true if the grid holds gold whose kind the player has not yet seen
     */
    public boolean isUnseenMoney() {
        return unseenMoney;
    }

    /**
     * Returns whether an unaware object is remembered on the grid. C's {@code unseen_object}.
     *
     * <p>Function isUnseenObjects coded on 261128, commented in full on 261128.
     *
     * @return true if the grid holds an object whose kind the player has not yet seen
     */
    public boolean isUnseenObjects() {
        return unseenObjects;
    }
}