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

package uk.co.jackoftradesltd.backend.parser.playerrace;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.game.globals.registry.PlayerRegistry;
import uk.co.jackoftradesltd.middle.objects.ElementInfo;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.player.PlayerBody;
import uk.co.jackoftradesltd.middle.player.PlayerHistoryChart;
import uk.co.jackoftradesltd.middle.player.PlayerRace;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerSkill;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Assembles the raw {@link PlayerRaceParseRecord}s parsed from {@code p_race.txt} into the
 * finished {@link PlayerRace} domain objects (reader &rarr; ParseRecord &rarr; assembler
 * &rarr; domain).
 *
 * <p>This is the Java form of the {@code parse_p_race_*} handlers in {@code init.c}, plus the
 * numbering half of {@code finish_parse_p_race}. The grammar has already split the file into
 * records, so what is left to do here is what C's handlers do with each value: read the numbers,
 * turn the flag, skill, stat and resist names into their enums, and look up the history chart.
 *
 * <p>Where C reports a parser error, which ends the load, this class throws a
 * {@link DataFileParseException}. That covers an unreadable number, an unknown or sentinel flag,
 * skill, stat or element name, a {@code values:} name without the {@code RES_} prefix, a resist
 * figure that reaches the limit of an {@code int}, and a negative {@code history:} (C reads it as
 * a {@code uint}).
 *
 * <p>Where C does not report an error, this class does not either, and takes C's zeroed record as
 * the default. A race with no {@code stats:} line has all five stat adjustments 0, a race with
 * no {@code skill-*} line has that skill 0, a missing scalar line leaves its field 0, and a
 * {@code history:} that names no chart, or no {@code history:} line at all, gives a null history.
 *
 * <p>Class PlayerRaceAssembler coded before 260915, commented in full on 261029, updated on
 * 261221 to name the resist-figure refusal and C's list order.
 *
 * @author Rowan Crowther
 */
public class PlayerRaceAssembler implements Assembler<PlayerRaceParseRecord, List<PlayerRace>> {
    /**
     * Logger for this type; every fatal data-file error is logged here before the exception is thrown.
     *
     * <p>Field logger coded before 260915, commented in full on 261029.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles every parsed race record into a {@link PlayerRace}, in file order.
     *
     * <p>Each record's scalar fields are read with {@link ParseUtils#parseIntString}, which gives 0
     * for the empty text a missing line leaves. The stat and skill maps start with every real stat
     * and skill at 0, as C's zeroed record does, and the parsed values overwrite them; a repeated
     * line takes the later value. Object and player flags are resolved against the {@code "OF_"} and
     * {@code "PF_"} prefixes and switched on, so repeated lines accumulate. A resist name must start
     * with {@code RES_} and its remainder must be an element name; only elements the race
     * names get an entry, so the resist map is sparse, and an element left out reads as 0. The
     * figure in the brackets is read in base 10, as C's {@code find_value_arg} reads it with
     * {@code strtol}, and one that reaches {@code Integer.MIN_VALUE} or {@code Integer.MAX_VALUE}
     * is refused, because C refuses {@code INT_MIN} and {@code INT_MAX} and anything past them. An
     * empty bracket pair, which the grammar hands over as {@code "0"}, reads as 0, as it does in
     * C. A repeated element takes the later figure. C stores the level in an {@code int16_t}, so
     * a figure past 16 bits reads back narrowed ({@code 2147483646} reads as -2); that narrowing
     * is done by {@link ElementInfo#getResLevel()}, not here.
     *
     * <p>Resist names are matched exactly, as in C: the {@code RES_} prefix is checked here, and
     * {@link ElementEnum#lookupStrictNoSentinel(String)} compares the rest, so {@code RES_fire} and
     * {@code RES_ELEM_FIRE} are refused. The two flag lookups are wider than C, which compares the
     * bare name exactly: {@link ObjectFlag} also takes its {@code OF_} prefix, and
     * {@link PlayerFlag} takes its {@code PF_} prefix and ignores case. Both are accepted
     * deviations. The stat and skill lookups are lenient in the same way as {@link PlayerFlag}'s, but
     * their names come from fixed tokens in the grammar and not from the text of the file.
     *
     * <p>C's flag lookup starts past the {@code NONE} entry and its element table has neither
     * sentinel, so {@code OF_NONE}, {@code PF_NONE}, {@code RES_NONE} and {@code RES_MAX} are refused
     * here although the Java enums carry the constants. {@code OF_MAX} loads: C's object-flag table
     * ends with a {@code MAX} entry, which {@code lookup_flag} finds. The player-flag table has no
     * {@code MAX}, and {@code PF_MAX} is not in {@code PlayerFlag}, so it fails as an unknown name.
     *
     * <p>The history chart is looked up by number through {@link PlayerRegistry}. A number that
     * names no chart gives a null history, which is what C's {@code findchart} stores. A race with no
     * {@code history:} line reaches here as empty text and also gets a null history, without a
     * lookup, because C's zeroed record keeps {@code NULL} when {@code parse_p_race_history} never
     * runs. That matters only when a chart is numbered 0: {@code history:0} finds it, and an absent
     * line must not. The body is
     * always the one at index 0, a copy of the first body in {@code body.txt}, as C sets
     * {@code r->body = 0}. The race index is its position in the file, 0 for the first race, which
     * is how {@code finish_parse_p_race} numbers {@code ridx}. C builds its race list by
     * prepending each new race in {@code parse_p_race_name}, so the head of C's list is the last
     * race in the file; {@code finish_parse_p_race} counts the list and numbers it back to front,
     * so the first race in the file still gets 0. The list returned here is in file order.
     *
     * <p>Function assemble coded before 260915, updated on 261029 to match C on the race index,
     * history, sentinels, resist prefix and absent stat and skill lines, and on 261105 to accept
     * {@code OF_MAX}, commented in full on 261221 (resist figure limits, name matching and C's
     * list order added), name matching corrected on 261224.
     *
     * @param records  the raw race records, in file order
     * @param filename the file being read, named in every error message
     * @return one race per record, in file order
     * @throws DataFileParseException    for any value C's parser would reject
     * @throws IllegalStateException     if the body or history registries have not been loaded
     * @throws IndexOutOfBoundsException if no body has been loaded at index 0
     */
    @Override
    public List<PlayerRace> assemble(@NotNull List<PlayerRaceParseRecord> records,
                                    String filename) {
        List<PlayerRace> races = new ArrayList<>();
        
        int index = 0;

        for (PlayerRaceParseRecord record : records) {
            int line = record.line();
            String name = record.name();
            int hitdie = ParseUtils.parseIntString("Player race", record.hitdie(), line, filename, "hit die");
            int exp = ParseUtils.parseIntString("Player race", record.exp(), line, filename, "experience");
            int baseAge = ParseUtils.parseIntString("Player race", record.ageBase(), line, filename, "base age");
            int ageModifier = ParseUtils.parseIntString("Player race", record.ageModifier(), line, filename, "age modifier");
            int baseHeight = ParseUtils.parseIntString("Player race", record.baseHeight(), line, filename, "base height");
            int heightModifier = ParseUtils.parseIntString("Player race", record.heightModifier(), line, filename, "height modifier");
            int baseWeight = ParseUtils.parseIntString("Player race", record.baseWeight(), line, filename, "base weight");
            int weightModifier = ParseUtils.parseIntString("Player race", record.weightModifier(), line, filename, "weight modifier");
            int infravision = ParseUtils.parseIntString("Player race", record.infraVision(), line, filename, "infravision");
            PlayerBody body = PlayerRegistry.lookupPlayerBody(0);
            Map<Stats, Integer> statsAdj = new HashMap<>();
            for (Stats stat : Stats.values()) {
                if (stat == Stats.STAT_MAX || stat == Stats.STAT_NONE)
                    continue;
                statsAdj.put(stat, 0);
            }
            for (String stat : record.stats().keySet()) {
                String statValue = record.stats().get(stat);
                Stats key = Stats.lookupNoSentinel(stat);
                // Defensive: the five keys come from fixed actions in PlayerRaceGrammar.g4, so the reader
                // cannot produce an unknown stat name. C has no such check because it has no stat names to read.
                if (key == null) {
                    String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal stat value: " + stat;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                int value = ParseUtils.parseIntString("Player race", statValue, line, filename, "stat integer");
                statsAdj.put(key, value);
            }
            Map<PlayerSkill, Integer> skillsAdj = new HashMap<>();
            for (PlayerSkill skill : PlayerSkill.values()) {
                if (skill == PlayerSkill.SKILL_NONE || skill == PlayerSkill.SKILL_MAX)
                    continue;
                skillsAdj.put(skill, 0);
            }
            for (String skillName : record.playerSkills().keySet()) {
                String skillValueStr = record.playerSkills().get(skillName);
                int skillValue = ParseUtils.parseIntString("Player race", skillValueStr, line, filename, "skill"); 
                PlayerSkill skill = PlayerSkill.lookup(skillName);
                // Defensive: each skill line has one fixed token in PlayerRaceGrammar.g4, so the reader
                // cannot produce an unknown skill name. C has no such check because its handlers are per skill.
                if (skill == null) {
                    String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal skill name value: " + skillName;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                skillsAdj.put(skill, skillValue);
            }
            Flag<ObjectFlag> oFlags = new Flag<>(ObjectFlag.class);
            for (String oFlag : record.objectFlags()) {
                if (!oFlags.grab(oFlag, ObjectFlag::lookupNoSentinel))
                {
                    String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal object flag value: " + oFlag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            }
            Flag<PlayerFlag> pFlags = new Flag<>(PlayerFlag.class);
            for (String pFlag : record.playerFlags()) {
                if (!pFlags.grab(pFlag, PlayerFlag::lookupNoSentinel)) {
                    String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal player flag value: " + pFlag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            }
            // history: is a uint in C, which refuses the field when its first character is '-', so "-0"
            // is refused although its value is 0. The number readers keep the sign, so this asks the raw text.
            if (ParseUtils.minusFound(record.history())) {
                String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal negative player history value: " + record.history();
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            PlayerHistoryChart history;
            if (record.history().isEmpty()) {
                history = null;
            } else {
                int historyChart = ParseUtils.parseIntString("Player race", record.history(), line, filename, "history chart");
                history = PlayerRegistry.lookupPlayerHistoryChart(historyChart);
            }
            Map<ElementEnum, ElementInfo> resists = new HashMap<>();
            for (String resistTag : record.values().keySet()) {
                String resistValue = record.values().get(resistTag);
                // C builds "RES_" plus each element name and compares the whole token, so the prefix must be
                // present before it is cut off and the rest is looked up. Dropping four characters without
                // checking would accept a name such as "XYZ_FIRE", which C refuses.
                if (!resistTag.startsWith("RES_")) {
                    String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal resist value: " + resistTag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                int resistVal = ParseUtils.parseIntString("Player race", resistValue, line, filename, "resist integer", ParseUtils.Radix.DECIMAL);
                if (resistVal == Integer.MAX_VALUE || resistVal == Integer.MIN_VALUE) {
                    String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                            "an out of bounds resist value: " + resistTag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                ElementEnum element = ElementEnum.lookupStrictNoSentinel(resistTag.substring("RES_".length()));
                if (element == null) {
                    String msg = "Player race starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal element name: " + resistTag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                ElementInfo info = resists.computeIfAbsent(element, k -> new ElementInfo());
                info.setResLevel(resistVal);
            }

            races.add(new PlayerRace(name, index, hitdie, exp, baseAge,
                    ageModifier, baseHeight, heightModifier, baseWeight,
                    weightModifier, infravision, body, statsAdj,
                    skillsAdj, oFlags, pFlags, history, resists));
            
            index++;
        }

        return races;
    }
}
