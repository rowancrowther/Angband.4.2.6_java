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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.middle.cave.Chunk;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;
import uk.co.jackoftradesltd.testsupport.SeededTerrainRegistry;

import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests {@link MonsterUtils#getCommandMonster()}, the port of C's {@code get_commanded_monster()}
 * ({@code mon-util.c}): the monster the player is commanding, found by walking the level's monsters
 * for one with the {@code MON_TMD_COMMAND} timer running.
 *
 * <p>Only the case the {@code Chunk.monsters} rewrite changed is pinned here. C walked the slot
 * array and skipped each empty slot with {@code if (!mon->race) continue;}, so a level with no
 * monsters was a loop over holes. The port walks {@link Chunk#getMonsters()}, which holds only live
 * monsters, so a level with none is an empty loop and the answer is {@code null}. Before the
 * rewrite the loop dereferenced a {@code null} slot and threw.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
@ExtendWith(SeededTerrainRegistry.class)
class MonsterUtilsGetCommandMonsterTest {

    /**
     * The player the game held before.
     */
    private Player savedPlayer;

    /**
     * The cave the game held before.
     */
    private Chunk savedCave;

    /**
     * Remembers the game's player and cave so {@link #tearDown()} can put them back.
     */
    @BeforeEach
    void setUp() {
        savedPlayer = GameState.getPlayer();
        savedCave = GameState.getCave();
    }

    /**
     * Puts the player and cave back.
     */
    @AfterEach
    void tearDown() {
        GameState.setPlayer(savedPlayer);
        GameState.setCave(savedCave);
    }

    /**
     * A level that holds no monsters has nobody to be commanding, so the answer is {@code null}
     * rather than an exception.
     */
    @Test
    @DisplayName("a level with no monsters has no commanded monster")
    void emptyLevelAnswersNull() {
        Player player = new Player();
        Chunk level = new Chunk("level", 0, 0, 0, 0, 0, false, 6, 6, 0, 4, 0, 0, player);
        level.setCurrentLevel(level);
        GameState.setPlayer(player);
        GameState.setCave(level);

        assertNull(MonsterUtils.getCommandMonster());
    }
}
