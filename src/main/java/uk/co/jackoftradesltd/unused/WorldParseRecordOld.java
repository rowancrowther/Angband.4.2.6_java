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

package uk.co.jackoftradesltd.unused;

import uk.co.jackoftradesltd.backend.parser.world.WorldAssembler;

/**
 * The raw text of one {@code level:} line of {@code lib/gamedata/world.txt}, as the World reader
 * takes it from the grammar. C has no such record: {@code parse_world_level} in {@code init.c} reads
 * the fields {@code depth}, {@code name}, {@code up} and {@code down} straight from the parser into a
 * {@code struct level}. Here {@link WorldAssembler} does that work, building a
 * {@link uk.co.jackoftradesltd.middle.cave.World} from each record.
 *
 * <p>Every field is held as the text read, the level number and line number included. Nothing is
 * interpreted or checked here: the level number is parsed by the assembler, and {@code "None"} stays
 * as text where C stores {@code NULL}.
 *
 * <p>Class WorldParseRecord coded on or before 260915, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
public class WorldParseRecordOld {
    /**
     * Holder for the line that any error occurred on
     *
     * <p>Field lineNumber coded on or before 260915, commented in full on 260915.
     */
    private final String lineNumber;

    /**
     * Holder for the level number for this level, i.e. 0
     *
     * <p>Field levelNumber coded on or before 260915, commented in full on 260915.
     */
    private final String levelNumber;

    /**
     * Holder for the level name for this level
     *
     * <p>Field levelName coded on or before 260915, commented in full on 260915.
     */
    private final String levelName;

    /**
     * Holder for the name of the level one up from this
     * one, either a level name, or the text {@code "None"}
     * for the town level
     *
     * <p>Field up coded on or before 260915, commented in full on 260915, updated on 261223 for the
     * town holding {@code "None"} and not null.
     */
    private final String up;

    /**
     * Holder for the name of the level one down from this
     * one, either a level name, or the text {@code "None"}
     * for the bottom level of the dungeon
     *
     * <p>Field down coded on or before 260915, commented in full on 260915, updated on 261223 for the
     * bottom level holding {@code "None"} and not null.
     */
    private final String down;

    /**
     * Constructor for a world level
     *
     * <p>Constructor WorldParseRecord coded on or before 260915, commented in full on 260915, updated
     * on 261223 for a missing neighbour being {@code "None"} and not null.
     *
     * @param levelNumber The number of the level, the town is
     *                    always level 0
     * @param levelName   The name of the level, i.e. 'Town',
     *                    'Angband 7'
     * @param up          The name of the level one up from this
     *                    either the level name, or the text
     *                    {@code "None"} if this level is the town
     * @param down        The name of the level one down from this
     *                    either the level name, or the text
     *                    {@code "None"} if this level is the
     *                    bottom of the dungeon
     * @param lineNumber  The line number in the world.txt file
     *                    which contains the input for this
     *                    line
     */
    public WorldParseRecordOld(String levelNumber, String levelName, String up,
                               String down, String lineNumber) {
        this.lineNumber = lineNumber;
        this.levelNumber = levelNumber;
        this.levelName = levelName;
        this.up = up;
        this.down = down;
    }

    /**
     * Accessor
     *
     * <p>Function getLineNumber coded on or before 260915, commented in full on 260915.
     *
     * @return the line number of the line in the World.txt file this
     * world was found on
     */
    public int getLineNumber() {
        return 0;//lineNumber;
    }

    /**
     * Accessor
     *
     * <p>Function getLevelNumber coded on or before 260915, commented in full on 260915.
     *
     * @return the number of this level, from 0 (town) to the maximum
     * number of levels in this dungeon - 1
     */
    public String getLevelNumber() {
        return levelNumber;
    }

    /**
     * Accessor
     *
     * <p>Function getLevelName coded on or before 260915, commented in full on 260915.
     *
     * @return the name of this level
     */
    public String getLevelName() {
        return levelName;
    }

    /**
     * Accessor
     *
     * <p>Function getUp coded on or before 260915, commented in full on 260915.
     *
     * @return the level one up from this level
     */
    public String getUp() {
        return up;
    }

    /**
     * Accessor
     *
     * <p>Function getDown coded on or before 260915, commented in full on 260915.
     *
     * @return the level one down from this level
     */
    public String getDown() {
        return down;
    }
}