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

package uk.co.jackoftradesltd.backend.parser.playerclass;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.playerclass.PlayerClassGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.playerclass.PlayerClassLexer;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what {@code PlayerClassLexer} and {@code PlayerClassGrammar} put into a
 * {@link PlayerClassParseRecord}, before {@link PlayerClassAssembler} sees it.
 *
 * <p>The expected values come from the {@code parse_class_*} handlers in {@code init.c} and the
 * header of {@code class.txt}: {@code stats:str:int:wis:dex:con}, {@code skill-<name>:base:increment}
 * for the ten skills, and one scalar per {@code hitdie:}, {@code exp:}, {@code max-attacks:},
 * {@code min-weight:} and {@code strength-multiplier:} line. C's handlers each overwrite, so a
 * repeated line takes the last value, while {@code title:}, {@code obj-flags:},
 * {@code player-flags:} and {@code equip:} add to what is there.
 *
 * <p>These tests drive the lexer and the grammar directly and never reach
 * {@link PlayerClassAssembler}, so an assembler that quietly repairs bad text cannot pass them.
 * {@code PlayerClassReaderTest} covers the same lines end to end.
 *
 * <p>Class PlayerClassParseRecordTest coded and commented in full on 261221.
 *
 * @author Rowan Crowther
 */
class PlayerClassParseRecordTest {

    /** Turns any lexer or grammar error into an exception, so a bad line cannot be skipped silently. */
    private static final BaseErrorListener THROWING = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new ParseCancellationException("line " + line + ":" + charPositionInLine + " " + msg);
        }
    };

    /** Lexes and parses {@code text} as a {@code class.txt} and returns every class record, in file order. */
    private static List<PlayerClassParseRecord> classes(String text) {
        PlayerClassLexer lexer = new PlayerClassLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        PlayerClassGrammar parser = new PlayerClassGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        parser.setErrorHandler(new BailErrorStrategy());
        return parser.file().playerClasses;
    }

    /** As {@link #classes(String)}, for a file that holds exactly one class. */
    private static PlayerClassParseRecord one(String text) {
        List<PlayerClassParseRecord> classes = classes(text);
        assertEquals(1, classes.size());
        return classes.getFirst();
    }

    @Test
    void aClassWithOnlyANameLeavesEveryOtherComponentEmpty() {
        // C zero-fills the class, so every number reads 0 and every list is empty. The record
        // carries "" for a scalar with no line (the assembler reads that as 0), empty maps and
        // lists, and a null magic.
        PlayerClassParseRecord record = one("name:Adventurer\n");

        assertEquals("Adventurer", record.name());
        assertEquals(Map.of(), record.stats());
        assertEquals(Map.of(), record.baseSkills());
        assertEquals(Map.of(), record.skillIncrements());
        assertEquals("", record.hitdie());
        assertEquals("", record.exp());
        assertEquals("", record.maxAttacks());
        assertEquals("", record.minWeight());
        assertEquals("", record.strengthMult());
        assertEquals(List.of(), record.equipment());
        assertEquals(List.of(), record.oFlags());
        assertEquals(List.of(), record.pFlags());
        assertEquals(List.of(), record.titles());
        assertNull(record.magic());
    }

    @Test
    void eachClassTakesTheLineOfItsOwnNameDirective() {
        List<PlayerClassParseRecord> classes = classes("name:A\nhitdie:1\nname:B\n");

        assertEquals(2, classes.size());
        assertEquals("A", classes.get(0).name());
        assertEquals(1, classes.get(0).line());
        assertEquals("B", classes.get(1).name());
        assertEquals(3, classes.get(1).line());
    }

    @Test
    void aStatsLineFillsAllFiveKeysInTheOrderStrIntWisDexCon() {
        // stats:str:int:wis:dex:con, signed, kept as the text written.
        PlayerClassParseRecord record = one("name:X\nstats:3:-2:-2:2:2\n");

        assertEquals(Map.of("STAT_STR", "3", "STAT_INT", "-2", "STAT_WIS", "-2",
                "STAT_DEX", "2", "STAT_CON", "2"), record.stats());
    }

    @Test
    void aRepeatedStatsLineReplacesTheEarlierOne() {
        PlayerClassParseRecord record = one("name:X\nstats:1:1:1:1:1\nstats:2:3:4:5:6\n");

        assertEquals(Map.of("STAT_STR", "2", "STAT_INT", "3", "STAT_WIS", "4",
                "STAT_DEX", "5", "STAT_CON", "6"), record.stats());
    }

    @Test
    void eachOfTheTenSkillLinesFillsTheBaseAndTheIncrementUnderOneKey() {
        // skill-<name>:base:increment. Distinct numbers per line, so a line filed under the wrong
        // key shows up as a wrong value.
        PlayerClassParseRecord record = one("name:X\n"
                + "skill-disarm-phys:10:11\n"
                + "skill-disarm-magic:20:21\n"
                + "skill-device:30:31\n"
                + "skill-save:40:41\n"
                + "skill-stealth:50:51\n"
                + "skill-search:60:61\n"
                + "skill-melee:70:71\n"
                + "skill-shoot:80:81\n"
                + "skill-throw:90:91\n"
                + "skill-dig:100:101\n");

        assertEquals(Map.of("SKILL_DISARM_PHYS", "10", "SKILL_DISARM_MAGIC", "20", "SKILL_DEVICE", "30",
                "SKILL_SAVE", "40", "SKILL_STEALTH", "50", "SKILL_SEARCH", "60",
                "SKILL_TO_HIT_MELEE", "70", "SKILL_TO_HIT_BOW", "80", "SKILL_TO_HIT_THROW", "90",
                "SKILL_DIGGING", "100"), record.baseSkills());
        assertEquals(Map.of("SKILL_DISARM_PHYS", "11", "SKILL_DISARM_MAGIC", "21", "SKILL_DEVICE", "31",
                "SKILL_SAVE", "41", "SKILL_STEALTH", "51", "SKILL_SEARCH", "61",
                "SKILL_TO_HIT_MELEE", "71", "SKILL_TO_HIT_BOW", "81", "SKILL_TO_HIT_THROW", "91",
                "SKILL_DIGGING", "101"), record.skillIncrements());
    }

    @Test
    void aSkillWithNoLineHasNoEntryInEitherMap() {
        PlayerClassParseRecord record = one("name:X\nskill-melee:70:45\n");

        assertEquals(Map.of("SKILL_TO_HIT_MELEE", "70"), record.baseSkills());
        assertEquals(Map.of("SKILL_TO_HIT_MELEE", "45"), record.skillIncrements());
    }

    @Test
    void aRepeatedSkillLineReplacesBothTheBaseAndTheIncrement() {
        PlayerClassParseRecord record = one("name:X\nskill-melee:1:2\nskill-melee:3:4\n");

        assertEquals(Map.of("SKILL_TO_HIT_MELEE", "3"), record.baseSkills());
        assertEquals(Map.of("SKILL_TO_HIT_MELEE", "4"), record.skillIncrements());
    }

    @Test
    void theFiveScalarLinesLandInTheirOwnComponentsAsWrittenText() {
        // A sign is kept: the record holds text, and C's parser_getint reads a signed value.
        PlayerClassParseRecord record = one("name:X\nhitdie:-3\nexp:20\nmax-attacks:5\n"
                + "min-weight:35\nstrength-multiplier:4\n");

        assertEquals("-3", record.hitdie());
        assertEquals("20", record.exp());
        assertEquals("5", record.maxAttacks());
        assertEquals("35", record.minWeight());
        assertEquals("4", record.strengthMult());
    }

    @Test
    void aRepeatedScalarLineTakesTheLastValue() {
        PlayerClassParseRecord record = one("name:X\nhitdie:3\nhitdie:9\n");

        assertEquals("9", record.hitdie());
    }

    @Test
    void titlesKeepFileOrder() {
        PlayerClassParseRecord record = one("name:X\ntitle:Rookie\ntitle:Soldier\ntitle:Mercenary\n");

        assertEquals(List.of("Rookie", "Soldier", "Mercenary"), record.titles());
    }

    @Test
    void flagLinesAccumulateAcrossRepeatedLinesInFileOrder() {
        // C ORs each line into the same bitset, so a second obj-flags: line adds to the first.
        PlayerClassParseRecord record = one("name:X\n"
                + "obj-flags:PROT_FEAR | SUST_STR\n"
                + "player-flags:NO_MANA\n"
                + "obj-flags:SLOW_DIGEST\n"
                + "player-flags:SHIELD_BASH\n");

        assertEquals(List.of("PROT_FEAR", "SUST_STR", "SLOW_DIGEST"), record.oFlags());
        assertEquals(List.of("NO_MANA", "SHIELD_BASH"), record.pFlags());
    }

    @Test
    void aClassLevelEquipLineAndAnInBookEquipLineShareOneListInFileOrder() {
        // C's parse_class_equip prepends to the class's start_items wherever the line sits, so a
        // line inside a book belongs to the class, not the book.
        PlayerClassParseRecord record = one("name:X\n"
                + "equip:food:Ration of Food:1:3:none\n"
                + "magic:1:100:1\n"
                + "book:magic book:town:[B]:1:arcane\n"
                + "equip:light:Wooden Torch:1:1:none\n"
                + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        assertEquals(2, record.equipment().size());
        assertEquals("food", record.equipment().get(0).tValue());
        assertEquals(2, record.equipment().get(0).line());
        assertEquals("light", record.equipment().get(1).tValue());
        assertEquals(5, record.equipment().get(1).line());
    }

    @Test
    void aMagicLineGivesANonNullMagicRecordWithItsBooksAndLine() {
        PlayerClassParseRecord record = one("name:Caster\n"
                + "magic:1:100:1\n"
                + "book:magic book:town:[B]:1:arcane\n"
                + "spell:S:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        ClassMagicParseRecord magic = record.magic();
        assertNotNull(magic);
        assertEquals("1", magic.firstSpell());
        assertEquals("100", magic.spellWeight());
        assertEquals("1", magic.numBooks());
        assertEquals(1, magic.books().size());
        assertEquals(2, magic.line());
    }

    @Test
    void aRepeatedMagicLineReplacesTheFirstWithARecordWhoseScalarsAreAllNull() {
        // C refuses the second magic: line; here the grammar hands the assembler a record to refuse.
        // The grammar keeps only the last block, so the record in the class is the repeated one.
        PlayerClassParseRecord record = one("name:Caster\n"
                + "magic:1:100:1\n"
                + "book:magic book:town:[First]:1:arcane\n"
                + "spell:A:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n"
                + "magic:2:200:1\n"
                + "book:magic book:town:[Second]:1:arcane\n"
                + "spell:B:1:1:1:1\neffect:BOLT:MISSILE\ndice:1\n");

        ClassMagicParseRecord magic = record.magic();
        assertNotNull(magic);
        assertNull(magic.firstSpell());
        assertNull(magic.spellWeight());
        assertNull(magic.numBooks());
        assertEquals(1, magic.books().size());
        assertTrue(magic.books().getFirst().name().contains("Second"), magic.books().getFirst().name());
    }
}
