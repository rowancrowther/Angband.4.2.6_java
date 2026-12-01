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

/**
 * Java port of the chunk-list bookkeeping counter from C's {@code gen-chunk.c}.
 *
 * <p>C's chunk list ({@code chunk_list}) holds the saved levels the game can return to.
 * {@code generate.c}, function {@code prepare_next_level()}, stores them through
 * {@code cave_store()} under each level's name. On a persistent-level game
 * ({@code birth_levels_persist}) every level left behind, the town included, gets two entries:
 * the level itself, and a second named "{@code <name> known}" for the player's memory of it.
 * Arena levels are never stored. On a game without persistent levels only the town is stored,
 * once, terrain only. {@link #chunkListMax} is the list's companion count of entries in use, as
 * distinct from the list's allocated capacity, which C grows ten slots at a time.
 *
 * <p>In the game itself, C changes the count in three ways: {@code chunk_list_add()} raises it by
 * one (this is also how {@code load.c} rebuilds the list from a savefile), {@code
 * chunk_list_remove()} lowers it by one, and {@code player-birth.c} resets it to {@code 0} for a
 * new character. The borg and the C test harness also reset it to {@code 0}. Java has no list
 * yet, so all of these are represented here by a plain setter.
 *
 * <p>Outstanding: only the counter is ported so far; the list itself and the functions that
 * operate on both ({@code chunk_list_add}, {@code chunk_list_remove}, {@code chunk_find_name},
 * {@code chunk_find}, all in {@code gen-chunk.c}) are not yet ported.
 *
 * <p>Class GenChunk coded before 261127, commented in full on 261201.
 *
 * @author Rowan Crowther
 */
public class GenChunk {
    /**
     * Current number of chunks held in the chunk list, as distinct from the list's allocated
     * capacity. Ported from C's {@code chunk_list_max} ({@code gen-chunk.c}), which starts at
     * {@code 0} at file scope; Java's default {@code int} value gives the same start.
     *
     * <p>C's comment calls it the "current max actual chunk index", but {@code chunk_list_add()}
     * stores at {@code chunk_list[chunk_list_max++]}, so it is one past the last used index: the
     * count, not an index.
     *
     * <p>C declares it {@code uint16_t}; this class widens it to {@code int}, the same
     * {@code uint16_t}-to-{@code int} convention already used for the cells of {@link Heatmap}
     * in this package. A value above {@code 65535} would wrap to a small number in C and is kept
     * as given in Java, but no C path comes near that bound.
     *
     * <p>Field chunkListMax coded before 261127, commented in full on 261127.
     */
    private static int chunkListMax;

    /**
     * Returns the current number of chunks held in the chunk list.
     *
     * <p>C has no getter: callers such as {@code save.c}, {@code player-util.c} and
     * {@code ui-knowledge.c} read the global {@code chunk_list_max} directly, most often as the
     * exclusive upper bound of a loop over {@code chunk_list}.
     *
     * <p>Function getChunkListMax coded on 260908, commented in full on 261127.
     *
     * @return the current chunk-list count
     */
    public static int getChunkListMax() {
        return chunkListMax;
    }

    /**
     * Sets the current number of chunks held in the chunk list.
     *
     * <p>C has no setter: it assigns the global {@code chunk_list_max} directly. The value is
     * stored as given, with no bound check; C's {@code uint16_t} would wrap anything outside
     * {@code 0} to {@code 65535}. The current caller is {@code PlayerBirth}, which resets it to
     * {@code 0} for a new character as {@code player-birth.c} does.
     *
     * <p>Function setChunkListMax coded on 260908, commented in full on 261127.
     *
     * @param chunkListMax the new chunk-list count
     */
    public static void setChunkListMax(int chunkListMax) {
        GenChunk.chunkListMax = chunkListMax;
    }
}
