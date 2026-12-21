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

package uk.co.jackoftradesltd.backend.parser;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.playerrace.PlayerRaceGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.playerrace.PlayerRaceLexer;
import uk.co.jackoftradesltd.backend.parser.playerrace.PlayerRaceParseRecord;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what {@link PlayerRaceParseRecord} holds when the generated {@code PlayerRaceGrammar} builds
 * it, before {@code PlayerRaceAssembler} reads it. The record is a plain carrier, so the C reference
 * is the {@code parse_p_race_*} handlers and {@code init_parse_p_race} in {@code init.c}: the order
 * of the fields in each {@code parser_reg} line fixes which file column is which, and the handlers
 * show what happens when a directive is given twice (the handler simply runs again).
 *
 * <p>The tests feed text straight to the lexer and grammar, with no reader and no assembler, so what
 * they see is the raw text of each number (C converts them in the handler; the port converts them in
 * {@code PlayerRaceAssembler}) and the line each {@code name:} directive was written on. The race
 * used for the full-record test is Half-Troll, copied from the upstream {@code p_race.txt}.
 *
 * <p>Class PlayerRaceParseRecordTest coded on 261221, commented in full on 261221.
 *
 * @author Rowan Crowther
 */
class PlayerRaceParseRecordTest {

    /**
     * Runs {@code text} through {@code PlayerRaceLexer} and {@code PlayerRaceGrammar}'s {@code file}
     * rule and returns the records, in file order.
     *
     * <p>Function records coded on 261221, commented in full on 261221.
     *
     * @param text the contents of a {@code p_race.txt}-style file
     * @return the parse records the grammar built
     */
    private static List<PlayerRaceParseRecord> records(String text) {
        PlayerRaceLexer lexer = new PlayerRaceLexer(CharStreams.fromString(text));
        PlayerRaceGrammar parser = new PlayerRaceGrammar(new CommonTokenStream(lexer));
        return parser.file().races;
    }

    /**
     * Runs {@code text}, which must hold exactly one race, and returns its record.
     *
     * <p>Function only coded on 261221, commented in full on 261221.
     *
     * @param text the contents of a one-race {@code p_race.txt}-style file
     * @return the single parse record
     */
    private static PlayerRaceParseRecord only(String text) {
        List<PlayerRaceParseRecord> records = records(text);
        assertEquals(1, records.size());
        return records.get(0);
    }

    /**
     * Half-Troll, as it is in the upstream file, held field by field. {@code init_parse_p_race}
     * registers {@code stats} as {@code str, int, wis, dex, con}, so {@code 4:-4:-2:-4:3} is STR 4,
     * INT -4, WIS -2, DEX -4, CON 3. The ten {@code skill-*} lines land under the skill names C
     * assigns them ({@code skill-melee} is {@code SKILL_TO_HIT_MELEE}, and so on). Every number is
     * kept as text, and the race has no {@code player-flags:} or {@code values:} line, so those are
     * empty.
     *
     * <p>Function halfTrollIsHeldFieldByField coded on 261221, commented in full on 261221.
     */
    @Test
    void halfTrollIsHeldFieldByField() {
        PlayerRaceParseRecord r = only("name:Half-Troll\n"
                + "stats:4:-4:-2:-4:3\n"
                + "skill-disarm-phys:-5\n"
                + "skill-disarm-magic:-5\n"
                + "skill-device:-8\n"
                + "skill-save:-8\n"
                + "skill-stealth:-2\n"
                + "skill-search:-9\n"
                + "skill-melee:20\n"
                + "skill-shoot:-10\n"
                + "skill-throw:-10\n"
                + "skill-dig:0\n"
                + "hitdie:12\n"
                + "exp:120\n"
                + "infravision:3\n"
                + "history:21\n"
                + "age:20:10\n"
                + "height:90:16\n"
                + "weight:240:60\n"
                + "obj-flags:SUST_STR | REGEN\n");

        assertEquals("Half-Troll", r.name());
        assertEquals(Map.of("STAT_STR", "4", "STAT_INT", "-4", "STAT_WIS", "-2",
                "STAT_DEX", "-4", "STAT_CON", "3"), r.stats());
        assertEquals(Map.of("SKILL_DISARM_PHYS", "-5", "SKILL_DISARM_MAGIC", "-5",
                "SKILL_DEVICE", "-8", "SKILL_SAVE", "-8", "SKILL_STEALTH", "-2",
                "SKILL_SEARCH", "-9", "SKILL_TO_HIT_MELEE", "20", "SKILL_TO_HIT_BOW", "-10",
                "SKILL_TO_HIT_THROW", "-10", "SKILL_DIGGING", "0"), r.playerSkills());
        assertEquals("12", r.hitdie());
        assertEquals("120", r.exp());
        assertEquals("3", r.infraVision());
        assertEquals("21", r.history());
        assertEquals("20", r.ageBase());
        assertEquals("10", r.ageModifier());
        assertEquals("90", r.baseHeight());
        assertEquals("16", r.heightModifier());
        assertEquals("240", r.baseWeight());
        assertEquals("60", r.weightModifier());
        assertEquals(List.of("SUST_STR", "REGEN"), r.objectFlags());
        assertTrue(r.playerFlags().isEmpty());
        assertTrue(r.values().isEmpty());
        assertEquals(1, r.line());
    }

    /**
     * C's zeroed record has no stats, skills, flags or resists and every number 0 until a handler
     * sets it. The record cannot hold a missing number as 0, so a race with only a {@code name:}
     * line holds empty text, empty maps and empty lists, and nothing is {@code null}; the assembler
     * reads the empty text as 0.
     *
     * <p>Function aNameOnlyRaceHoldsEmptyValuesNeverNull coded on 261221, commented in full on 261221.
     */
    @Test
    void aNameOnlyRaceHoldsEmptyValuesNeverNull() {
        PlayerRaceParseRecord r = only("name:Plain\n");

        assertEquals("Plain", r.name());
        for (String text : List.of(r.hitdie(), r.exp(), r.infraVision(), r.history(), r.ageBase(),
                r.ageModifier(), r.baseHeight(), r.heightModifier(), r.baseWeight(), r.weightModifier())) {
            assertNotNull(text);
            assertEquals("", text);
        }
        assertTrue(r.stats().isEmpty());
        assertTrue(r.playerSkills().isEmpty());
        assertTrue(r.objectFlags().isEmpty());
        assertTrue(r.playerFlags().isEmpty());
        assertTrue(r.values().isEmpty());
    }

    /**
     * {@code parse_p_race_stats} sets the five {@code r_adj} slots from one line, in the order the
     * {@code parser_reg} line names them: STR, INT, WIS, DEX, CON. So {@code 1:2:3:4:5} must put 1
     * under STR and 2 under INT, 3 under WIS, 4 under DEX and 5 under CON. A grammar that read
     * the columns as STR, INT, DEX, CON, WIS would put 3 under DEX.
     *
     * <p>Function statsColumnsAreStrIntWisDexCon coded on 261221, commented in full on 261221.
     */
    @Test
    void statsColumnsAreStrIntWisDexCon() {
        PlayerRaceParseRecord r = only("name:Order\nstats:1:2:3:4:5\n");

        assertEquals("1", r.stats().get("STAT_STR"));
        assertEquals("2", r.stats().get("STAT_INT"));
        assertEquals("3", r.stats().get("STAT_WIS"));
        assertEquals("4", r.stats().get("STAT_DEX"));
        assertEquals("5", r.stats().get("STAT_CON"));
    }

    /**
     * A skill line the race does not give leaves C's slot 0, and the record shows it by holding no
     * entry for it, rather than an entry of 0. One line gives one key, and the other nine are
     * absent.
     *
     * <p>Function aSkillLineAddsOnlyItsOwnKey coded on 261221, commented in full on 261221.
     */
    @Test
    void aSkillLineAddsOnlyItsOwnKey() {
        PlayerRaceParseRecord r = only("name:One\nskill-dig:7\n");

        assertEquals(Set.of("SKILL_DIGGING"), r.playerSkills().keySet());
        assertEquals("7", r.playerSkills().get("SKILL_DIGGING"));
    }

    /**
     * The four skills whose directive is not named after the C constant: {@code skill-melee},
     * {@code skill-shoot}, {@code skill-throw} and {@code skill-dig} set
     * {@code SKILL_TO_HIT_MELEE}, {@code SKILL_TO_HIT_BOW}, {@code SKILL_TO_HIT_THROW} and
     * {@code SKILL_DIGGING} in {@code parse_p_race_skill_*}.
     *
     * <p>Function theFourRenamedSkillsUseCsConstantNames coded on 261221, commented in full on 261221.
     */
    @Test
    void theFourRenamedSkillsUseCsConstantNames() {
        PlayerRaceParseRecord r = only("name:Names\n"
                + "skill-melee:1\nskill-shoot:2\nskill-throw:3\nskill-dig:4\n");

        assertEquals(Map.of("SKILL_TO_HIT_MELEE", "1", "SKILL_TO_HIT_BOW", "2",
                "SKILL_TO_HIT_THROW", "3", "SKILL_DIGGING", "4"), r.playerSkills());
    }

    /**
     * Running a handler again overwrites what the first run stored, so for a scalar, a stats line, a
     * skill line or an {@code age:} line the later text wins. The earlier text is gone from the
     * record, not queued behind it.
     *
     * <p>Function aRepeatedDirectiveTakesTheLaterText coded on 261221, commented in full on 261221.
     */
    @Test
    void aRepeatedDirectiveTakesTheLaterText() {
        PlayerRaceParseRecord r = only("name:Twice\n"
                + "exp:100\nexp:150\n"
                + "stats:1:1:1:1:1\nstats:2:3:4:5:6\n"
                + "skill-save:1\nskill-save:2\n"
                + "age:1:2\nage:7:8\n");

        assertEquals("150", r.exp());
        assertEquals("2", r.stats().get("STAT_STR"));
        assertEquals("6", r.stats().get("STAT_CON"));
        assertEquals("2", r.playerSkills().get("SKILL_SAVE"));
        assertEquals("7", r.ageBase());
        assertEquals("8", r.ageModifier());
    }

    /**
     * {@code grab_flag} turns a bit on and nothing turns it off, so a second {@code obj-flags:} line
     * adds to the first. The record keeps every name from every line, in the order written, so the
     * assembler can switch each on.
     *
     * <p>Function flagLinesAccumulateInOrder coded on 261221, commented in full on 261221.
     */
    @Test
    void flagLinesAccumulateInOrder() {
        PlayerRaceParseRecord r = only("name:Many\n"
                + "obj-flags:SUST_STR | REGEN\nobj-flags:FREE_ACT\n"
                + "player-flags:SEE_ORE\nplayer-flags:KNOW_ZAPPER | FEATHER\n");

        assertEquals(List.of("SUST_STR", "REGEN", "FREE_ACT"), r.objectFlags());
        assertEquals(List.of("SEE_ORE", "KNOW_ZAPPER", "FEATHER"), r.playerFlags());
    }

    /**
     * {@code parse_p_race_obj_flags} and {@code parse_p_race_play_flags} return no error when the
     * optional {@code flags} field is absent, and set nothing. A bare {@code obj-flags:} line gives
     * the record an empty list, not a list holding an empty name.
     *
     * <p>Function anEmptyFlagLineAddsNoName coded on 261221, commented in full on 261221.
     */
    @Test
    void anEmptyFlagLineAddsNoName() {
        PlayerRaceParseRecord r = only("name:Plain\nobj-flags:\nplayer-flags:\n");

        assertTrue(r.objectFlags().isEmpty());
        assertTrue(r.playerFlags().isEmpty());
    }

    /**
     * {@code parse_p_race_values} walks the line with {@code strtok(" |")}, and the record is
     * keyed by each token's name as written, with the text inside the brackets as its figure. A
     * name without the {@code RES_} prefix is still kept as written here, because the refusal is
     * the assembler's. An empty pair of brackets arrives as {@code "0"} (the grammar's default), a
     * negative figure keeps its sign, and a repeated name takes the later figure, across lines as
     * well as within one.
     *
     * <p>Function valuesAreKeyedByNameAsWrittenWithFigureText coded on 261221, commented in full on
     * 261221.
     */
    @Test
    void valuesAreKeyedByNameAsWrittenWithFigureText() {
        PlayerRaceParseRecord r = only("name:Vals\n"
                + "values:RES_ACID[1] | RES_FIRE[-1] | RES_COLD[]\n"
                + "values:RES_ACID[2]\n"
                + "values:FIRE[3]\n");

        assertEquals(Map.of("RES_ACID", "2", "RES_FIRE", "-1", "RES_COLD", "0", "FIRE", "3"),
                r.values());
    }

    /**
     * {@code parser_getstr} for {@code name} takes the whole rest of the line, so a colon and spaces
     * stay in the name, and the record holds the name exactly as written.
     *
     * <p>Function aNameKeepsItsColonsAndSpaces coded on 261221, commented in full on 261221.
     */
    @Test
    void aNameKeepsItsColonsAndSpaces() {
        assertEquals("Half Elf: the second", only("name:Half Elf: the second\n").name());
    }

    /**
     * C converts each number in its handler ({@code parser_getint}, {@code parser_getuint}); the
     * record keeps the text the lexer cut, unconverted, which is why {@code 010} stays {@code "010"}
     * (C reads it as 8, as the assembler does later) and {@code -0} keeps its sign, which is what
     * lets the assembler refuse {@code history:-0} as C refuses a {@code uint} whose first
     * character is a minus.
     *
     * <p>Function numbersAreKeptAsTheTextTheLexerCut coded on 261221, commented in full on 261221.
     */
    @Test
    void numbersAreKeptAsTheTextTheLexerCut() {
        PlayerRaceParseRecord r = only("name:Raw\nhitdie:010\nhistory:-0\nexp:-7\n");

        assertEquals("010", r.hitdie());
        assertEquals("-0", r.history());
        assertEquals("-7", r.exp());
    }

    /**
     * {@code parse_p_race_name} makes a new record for every {@code name:} line, so two races are
     * two records, in file order, and each holds only its own directives: the second race does not
     * inherit the first's stats. {@code line} is the line of each race's own {@code name:}, 1 and 4
     * here (the first race is three lines long).
     *
     * <p>Function eachNameLineStartsAFreshRecordWithItsOwnLine coded on 261221, commented in full on
     * 261221.
     */
    @Test
    void eachNameLineStartsAFreshRecordWithItsOwnLine() {
        List<PlayerRaceParseRecord> records = records("name:First\nstats:1:2:3:4:5\nexp:100\n"
                + "name:Second\nhitdie:9\n");

        assertEquals(2, records.size());
        assertEquals("First", records.get(0).name());
        assertEquals(1, records.get(0).line());
        assertEquals("100", records.get(0).exp());
        assertEquals("Second", records.get(1).name());
        assertEquals(4, records.get(1).line());
        assertEquals("9", records.get(1).hitdie());
        assertTrue(records.get(1).stats().isEmpty());
        assertEquals("", records.get(1).exp());
    }

    /**
     * A file with no races gives no records, as C loads it with an empty race list.
     *
     * <p>Function anEmptyFileGivesNoRecords coded on 261221, commented in full on 261221.
     */
    @Test
    void anEmptyFileGivesNoRecords() {
        assertEquals(0, records("").size());
    }
}
