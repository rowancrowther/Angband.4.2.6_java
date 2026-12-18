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

import org.antlr.v4.runtime.*;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.monster.MonsterGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.monster.MonsterLexer;
import uk.co.jackoftradesltd.backend.parser.monster.MonsterParseRecord;
import uk.co.jackoftradesltd.backend.parser.monster.MonsterParseRecord.*;
import uk.co.jackoftradesltd.middle.monsters.MonsterSpellText.MonsterSpellMessageType;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Grammar-level tests for {@link MonsterParseRecord} and its nested records: {@code monster.txt}
 * text is driven through {@code MonsterLexer}/{@code MonsterGrammar} straight into the record list the
 * {@code file} rule builds, with no assembler and no registries in the loop. They pin what the record
 * holds for each directive of C's {@code init_parse_monster} ({@code mon-init.c}), checked against the
 * {@code parse_monster_*} functions there: which line wins when C overwrites, and which order C's
 * chains end up in when it prepends or appends.
 *
 * <p>The expected values come from the C source, not from the Java: C prepends to {@code drops},
 * {@code friends}, {@code friends_base}, {@code mimic_kinds}, {@code shapes} and {@code spell_msgs},
 * appends to {@code blow}, and overwrites every scalar, so the record lists run in reverse file order
 * except {@code blows}, {@code flagsOn}, {@code flagsOff} and {@code spells}, which run in file order.
 * The two places the record is knowingly coarser than C ({@code flags:} against {@code flags-off:}
 * order, and the position of {@code base:}) are registered in {@code docs/Accepted_Deviations.md}; the
 * first is pinned here at the record level, the end result by {@code MonsterReaderTest}.
 *
 * <p>Both lexer and parser are wired to {@link #FAIL_FAST} so a hard syntax error fails the test
 * rather than being recovered from.
 *
 * <p>Class MonsterParseRecordTest coded on 261218.
 *
 * @author Rowan Crowther
 */
class MonsterParseRecordTest {

    private static final String REAL_FILE = "lib/gamedata/monster.txt";

    /** Turns any lexer or parser syntax error into an {@link AssertionError}. */
    private static final BaseErrorListener FAIL_FAST = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new AssertionError("syntax error at " + line + ":" + charPositionInLine + " - " + msg);
        }
    };

    // ---- fixture helpers -------------------------------------------------

    private static List<MonsterParseRecord> parse(CharStream stream) {
        MonsterLexer lexer = new MonsterLexer(stream);
        lexer.removeErrorListeners();
        lexer.addErrorListener(FAIL_FAST);
        MonsterGrammar parser = new MonsterGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(FAIL_FAST);
        return parser.file().monsters;
    }

    /** Parse a file that holds exactly one record and return it. */
    private static MonsterParseRecord one(String source) {
        List<MonsterParseRecord> records = parse(CharStreams.fromString(source));
        assertEquals(1, records.size());
        return records.getFirst();
    }

    // ---- the ordinary path -------------------------------------------------

    /**
     * scrawny cat's shape from the shipped file: every scalar is kept as the text written, and every
     * directive the record does not see stays empty (or {@code null} for {@code plural}).
     */
    @Test
    void scalarDirectivesAreKeptAsTheTextWritten() {
        MonsterParseRecord r = one("""
                name:scrawny cat
                base:feline
                color:U
                speed:110
                hit-points:2
                hearing:30
                smell:30
                armor-class:1
                sleepiness:10
                depth:0
                rarity:3
                experience:0
                desc:A skinny little furball.
                """);
        assertEquals("scrawny cat", r.name());
        assertEquals("feline", r.base());
        assertEquals("U", r.colour());
        assertEquals("110", r.speed());
        assertEquals("2", r.hitPoints());
        assertEquals("30", r.hearing());
        assertEquals("30", r.smell());
        assertEquals("1", r.armourClass());
        assertEquals("10", r.sleepiness());
        assertEquals("0", r.depth());
        assertEquals("3", r.rarity());
        assertEquals("0", r.experience());
        assertEquals("A skinny little furball.", r.desc());
        assertEquals(1, r.line());
    }

    /** C leaves {@code light}, {@code glyph}, {@code plural} and the rest unset when no line gives them. */
    @Test
    void directivesThatAreNotGivenStayEmptyAndPluralStaysNull() {
        MonsterParseRecord r = one("name:plain\nbase:feline\n");
        assertNull(r.plural());
        assertEquals("", r.glyph());
        assertEquals("", r.light());
        assertEquals("", r.hearing());
        assertEquals("", r.smell());
        assertEquals("", r.colourCycleGroup());
        assertEquals("", r.colourCycleName());
        assertEquals("", r.innateFreq());
        assertEquals("", r.spellFreq());
        assertEquals("", r.spellPower());
        assertEquals("", r.desc());
        assertFalse(r.spellPowerFromSpellLine());
        assertTrue(r.blows().isEmpty());
        assertTrue(r.flagsOn().isEmpty());
        assertTrue(r.flagsOff().isEmpty());
        assertTrue(r.spells().isEmpty());
        assertTrue(r.spellMessages().isEmpty());
        assertTrue(r.drops().isEmpty());
        assertTrue(r.mimics().isEmpty());
        assertTrue(r.friends().isEmpty());
        assertTrue(r.friendsBase().isEmpty());
        assertTrue(r.shapes().isEmpty());
    }

    /** The record's {@code line} is the line of {@code name:}, which is not line 1 for a later record. */
    @Test
    void lineIsTheLineOfTheNameDirective() {
        List<MonsterParseRecord> rs = parse(CharStreams.fromString(
                "name:first\nbase:feline\n\nname:second\nbase:feline\n"));
        assertEquals(2, rs.size());
        assertEquals(1, rs.get(0).line());
        assertEquals(4, rs.get(1).line());
    }

    @Test
    void pluralAndGlyphAndLightAndColourCycleAreKept() {
        MonsterParseRecord r = one("""
                name:crow of Durthang
                plural:crows of Durthang
                glyph:!
                light:2
                color-cycle:fancy:crystal
                """);
        assertEquals("crows of Durthang", r.plural());
        assertEquals("!", r.glyph());
        assertEquals("2", r.light());
        assertEquals("fancy", r.colourCycleGroup());
        assertEquals("crystal", r.colourCycleName());
    }

    /** C overwrites a scalar on every line ({@code r->speed = ...}), so the last line wins. */
    @Test
    void aRepeatedScalarKeepsTheLastLine() {
        MonsterParseRecord r = one("name:x\nspeed:110\nspeed:120\ncolor:U\ncolor:D\ncolor-cycle:a:b\ncolor-cycle:c:d\n");
        assertEquals("120", r.speed());
        assertEquals("D", r.colour());
        assertEquals("c", r.colourCycleGroup());
        assertEquals("d", r.colourCycleName());
    }

    // ---- lists in file order (C appends, or splits one line) -------------------

    /** {@code blow:} is {@code sym method ?sym effect ?rand damage}; C appends each blow to the end of the chain. */
    @Test
    void blowsKeepFileOrderWithOptionalPartsEmpty() {
        MonsterParseRecord r = one("name:x\nblow:BEG\nblow:TOUCH:EAT_GOLD\nblow:CLAW:HURT:1d1\n");
        assertEquals(List.of(new MonsterBlowParseRecord("BEG", "", ""),
                new MonsterBlowParseRecord("TOUCH", "EAT_GOLD", ""),
                new MonsterBlowParseRecord("CLAW", "HURT", "1d1")), r.blows());
    }

    /** C splits {@code flags:} on {@code " |"} and applies each code in turn, across every line. */
    @Test
    void flagsAndSpellsKeepFileOrderAcrossLinesAndSeparators() {
        MonsterParseRecord r = one("""
                name:x
                flags:RAND_25 | EVIL
                flags:ANIMAL
                flags-off:EVIL
                spells:BLINK | HEAL
                spells:SHRIEK
                """);
        assertEquals(List.of("RAND_25", "EVIL", "ANIMAL"), r.flagsOn());
        assertEquals(List.of("EVIL"), r.flagsOff());
        assertEquals(List.of("BLINK", "HEAL", "SHRIEK"), r.spells());
    }

    /**
     * C's {@code parse_monster_flags} and {@code parse_monster_flags_off} act one line at a time, so
     * {@code flags-off:X} then {@code flags:X} leaves X set. The record cannot say so: it keeps X in
     * both lists and drops which line came first. Accepted deviation, pinned so a change to the
     * record shows up here.
     */
    @Test
    void flagsAndFlagsOffAreTwoListsWithTheirInterleavingLost() {
        MonsterParseRecord offFirst = one("name:x\nflags-off:EVIL\nflags:EVIL\n");
        MonsterParseRecord onFirst = one("name:x\nflags:EVIL\nflags-off:EVIL\n");
        assertEquals(List.of("EVIL"), offFirst.flagsOn());
        assertEquals(List.of("EVIL"), offFirst.flagsOff());
        assertEquals(offFirst.flagsOn(), onFirst.flagsOn());
        assertEquals(offFirst.flagsOff(), onFirst.flagsOff());
    }

    /** C's {@code string_append} joins each {@code desc:} line to the last with no separator. */
    @Test
    void descLinesAreJoinedWithNoSeparator() {
        MonsterParseRecord r = one("name:x\ndesc:It mocks you, and you\ndesc: realise that its scorn can kill.\n");
        assertEquals("It mocks you, and you realise that its scorn can kill.", r.desc());
        MonsterParseRecord tight = one("name:x\ndesc:ab\ndesc:cd\n");
        assertEquals("abcd", tight.desc());
    }

    @Test
    void frequenciesAreKeptRaw() {
        MonsterParseRecord r = one("name:x\ninnate-freq:4\nspell-freq:9\n");
        assertEquals("4", r.innateFreq());
        assertEquals("9", r.spellFreq());
    }

    // ---- lists in reverse file order (C prepends) ----------------------------

    /** C prepends each {@code shape:} to {@code r->shapes}. */
    @Test
    void shapesRunInReverseFileOrder() {
        MonsterParseRecord r = one("name:x\nshape:Beorn, the Mountain Bear\nshape:ancient dragon\nshape:air elemental\n");
        assertEquals(List.of("air elemental", "ancient dragon", "Beorn, the Mountain Bear"), r.shapes());
    }

    @Test
    void mimicsRunInReverseFileOrder() {
        MonsterParseRecord r = one("name:x\nmimic:gold:copper\nmimic:gold:silver\n");
        assertEquals(List.of(new MonsterMimicParseRecord("gold", "silver"),
                new MonsterMimicParseRecord("gold", "copper")), r.mimics());
    }

    /**
     * {@code drop:} and {@code drop-base:} both prepend to the one {@code r->drops} chain, so they
     * interleave in reverse across the two directives; a {@code drop-base:} entry has an empty name.
     */
    @Test
    void dropsAndDropBasesShareOneReverseOrderedList() {
        MonsterParseRecord r = one("""
                name:x
                drop:scroll:Phase Door:35:1:3
                drop-base:mushroom:100:1:2
                drop:scroll:Phase Door:70:2:6
                """);
        assertEquals(List.of(new MonsterDropParseRecord("scroll", "Phase Door", "70", "2", "6"),
                new MonsterDropParseRecord("mushroom", "", "100", "1", "2"),
                new MonsterDropParseRecord("scroll", "Phase Door", "35", "1", "3")), r.drops());
    }

    /** {@code friends:} keeps its role when one is given, and an empty role when not; "Same" is kept as written. */
    @Test
    void friendsRunInReverseFileOrderWithOptionalRole() {
        MonsterParseRecord r = one("""
                name:x
                friends:50:2d1:Scrawny cat
                friends:100:3d4:Same
                friends:80:1d7:Scruffy looking hobbit:servant
                """);
        assertEquals(List.of(new MonsterFriendsParseRecord("80", "1d7", "Scruffy looking hobbit", "servant"),
                new MonsterFriendsParseRecord("100", "3d4", "Same", ""),
                new MonsterFriendsParseRecord("50", "2d1", "Scrawny cat", "")), r.friends());
        assertTrue(r.friendsBase().isEmpty());
    }

    /** {@code friends-base:} is a separate chain from {@code friends:}, and also runs in reverse. */
    @Test
    void friendsBaseIsASeparateReverseOrderedList() {
        MonsterParseRecord r = one("""
                name:x
                friends-base:20:1d3:person
                friends:50:2d1:Scrawny cat
                friends-base:40:1d3:orc:bodyguard
                """);
        assertEquals(List.of(new MonsterFriendsParseRecord("40", "1d3", "orc", "bodyguard"),
                new MonsterFriendsParseRecord("20", "1d3", "person", "")), r.friendsBase());
        assertEquals(1, r.friends().size());
    }

    /**
     * The three {@code message-*:} directives prepend to the one {@code r->spell_msgs} chain, each
     * carrying its own type; a line with no text gives a {@code null} message, as C's {@code msg}
     * pointer is NULL when {@code parser_hasval} is false.
     */
    @Test
    void spellMessagesShareOneReverseOrderedListAndCarryTheirType() {
        MonsterParseRecord r = one("""
                name:x
                message-vis:WOUND:{name} caws three times.
                message-invis:WOUND:Something caws three times.
                message-miss:WOUND
                """);
        List<SpellMessageParseRecord> m = r.spellMessages();
        assertEquals(3, m.size());
        assertEquals(new SpellMessageParseRecord(MonsterSpellMessageType.MISS, "WOUND", null), m.get(0));
        assertEquals(new SpellMessageParseRecord(MonsterSpellMessageType.INVIS, "WOUND",
                "Something caws three times."), m.get(1));
        assertEquals(new SpellMessageParseRecord(MonsterSpellMessageType.VIS, "WOUND",
                "{name} caws three times."), m.get(2));
    }

    // ---- spell power: depth seeds it, spell-power overrides it -----------------------

    /** C's {@code parse_monster_depth} sets {@code spell_power = level}, so {@code depth:} alone gives it a value. */
    @Test
    void depthAloneSeedsSpellPowerFromTheLevel() {
        MonsterParseRecord r = one("name:x\ndepth:7\n");
        assertEquals("7", r.depth());
        assertEquals("7", r.spellPower());
        assertFalse(r.spellPowerFromSpellLine());
    }

    @Test
    void aSpellPowerLineAfterDepthOverridesItAndIsFlagged() {
        MonsterParseRecord r = one("name:x\ndepth:7\nspell-power:4\n");
        assertEquals("7", r.depth());
        assertEquals("4", r.spellPower());
        assertTrue(r.spellPowerFromSpellLine());
    }

    /** {@code depth:} after {@code spell-power:} resets spell power again in C, so the flag clears. */
    @Test
    void aDepthLineAfterSpellPowerOverridesItAndClearsTheFlag() {
        MonsterParseRecord r = one("name:x\nspell-power:4\ndepth:7\n");
        assertEquals("7", r.spellPower());
        assertFalse(r.spellPowerFromSpellLine());
    }

    @Test
    void aSpellPowerLineWithNoDepthIsKeptAndFlagged() {
        MonsterParseRecord r = one("name:x\nspell-power:16\n");
        assertEquals("", r.depth());
        assertEquals("16", r.spellPower());
        assertTrue(r.spellPowerFromSpellLine());
    }

    // ---- the real file --------------------------------------------------------

    /** The shipped {@code monster.txt} parses into one record per {@code name:} line, with no syntax error. */
    @Test
    void theRealFileParsesOneRecordPerNameLine() throws IOException {
        List<MonsterParseRecord> records = parse(CharStreams.fromFileName(REAL_FILE));
        long names = java.nio.file.Files.readAllLines(java.nio.file.Path.of(REAL_FILE)).stream()
                .filter(l -> l.startsWith("name:")).count();
        assertEquals(names, records.size());
        assertEquals(624, records.size());
        MonsterParseRecord first = records.getFirst();
        assertFalse(first.name().isEmpty());
        assertFalse(first.base().isEmpty());
    }

    /** One real record end to end: the {@code crow of Durthang} lines quoted in {@code monster.txt}. */
    @Test
    void crowOfDurthangFromTheRealFileHasTheExpectedRecord() throws IOException {
        MonsterParseRecord crow = parse(CharStreams.fromFileName(REAL_FILE)).stream()
                .filter(r -> r.name().equals("crow of Durthang")).findFirst().orElseThrow();
        assertEquals("crows of Durthang", crow.plural());
        assertEquals("bird", crow.base());
        assertEquals("D", crow.colour());
        assertEquals("120", crow.speed());
        assertEquals("12", crow.hitPoints());
        assertEquals("7", crow.depth());
        assertEquals("4", crow.spellPower());
        assertTrue(crow.spellPowerFromSpellLine());
        assertEquals("9", crow.spellFreq());
        assertEquals(List.of("WOUND"), crow.spells());
        assertEquals(List.of(new MonsterBlowParseRecord("BITE", "HURT", "1d3"),
                new MonsterBlowParseRecord("BITE", "HURT", "1d2")), crow.blows());
        assertEquals(2, crow.spellMessages().size());
        assertEquals(MonsterSpellMessageType.INVIS, crow.spellMessages().get(0).messageType());
        assertEquals(MonsterSpellMessageType.VIS, crow.spellMessages().get(1).messageType());
        assertEquals("A crook-beaked bird with bedraggled black feathers.  It mocks you, and you"
                + " realise that its scorn can kill.", crow.desc());
    }
}
