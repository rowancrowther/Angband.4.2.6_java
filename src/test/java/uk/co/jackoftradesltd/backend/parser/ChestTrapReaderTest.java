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

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;
import uk.co.jackoftradesltd.middle.monsters.Summon;
import uk.co.jackoftradesltd.middle.objects.ChestTrap;
import uk.co.jackoftradesltd.middle.objects.enums.ChestTrapCode;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link ChestTrapReader}: file text -> {@code ChestTrapLexer}/
 * {@code ChestTrapGrammar} -> {@code ChestTrapParseRecord} -> {@code ChestTrapAssembler} ->
 * {@link ChestTrap}, the exact chain {@code ObjectDataLoader.loadChestTraps()} drives.
 *
 * <p>These pin both halves. On the grammar side: that {@code code:}, {@code msg:} and
 * {@code msg-death:} take the rest of the line whole (so punctuation and embedded colons survive),
 * that a record may repeat {@code effect:} and that the following {@code dice:} binds to the block
 * above it, and that every directive after {@code name:}, {@code code:} included, may come in any
 * order. On the assembler side: a record with no {@code code:}, the pval bits, and the four
 * structural rules {@code chest_trap.txt} states only in
 * prose - first record is the no-trap, codes match {@link ChestTrapCode} positionally, levels
 * ascend, and the file must be complete.
 *
 * <p>The whole-file contract is the thing most worth pinning: a structural failure ends the load
 * with a {@link DataFileParseException} from the assembler, as C's parser errors end the
 * {@code chest_trap.txt} load, rather than returning the records that happened to survive. The
 * order, count and level rules are the accepted deviation "{@code chest_trap.txt} must match
 * {@code ChestTrapCode} record for record" in {@code docs/Accepted_Deviations.md}: C checks none of
 * them. A valid prefix of the real file still ends the load, because a trap's pval bit is its
 * position and a partial load would leave {@link ChestTrapCode} constants with no trap.
 *
 * <p>The shipped {@code chest_trap.txt} uses an {@code EF_SUMMON} effect (the summoning runes),
 * which {@code EffectAssembler} resolves via {@link MonsterRegistry#lookupSummon}; loading summons
 * needs monster bases, which need monster pains. Rather than run the whole heavy {@code init()},
 * {@link #seed()} loads {@code pain.txt}, {@code monster_base.txt} and {@code summon.txt} through
 * their readers and injects them into the private static registries by reflection, restoring them
 * afterwards so no global state leaks to other suites.
 *
 * @author Rowan Crowther
 */
class ChestTrapReaderTest {

    private static final String REAL_FILE = "lib/gamedata/chest_trap.txt";
    private static final String PAIN_FILE = "lib/gamedata/pain.txt";
    private static final String BASE_FILE = "lib/gamedata/monster_base.txt";
    private static final String SUMMON_FILE = "lib/gamedata/summon.txt";

    /**
     * The real file, verbatim, as the base for fixtures that alter one thing about it. Kept here
     * rather than read from disk so a test that mutates it cannot depend on the file it is meant to
     * be varying from.
     */
    private static final String FULL_FILE = """
            name:locked
            code:NO_TRAP
            level:1
            
            name:gas trap
            code:POISON
            level:1
            effect:TIMED_INC:POISONED
            dice:10+d20
            msg:A puff of green gas surrounds you!
            
            name:poison needle
            code:LOSE_STR
            level:2
            effect:DAMAGE
            dice:1d4
            effect:DRAIN_STAT:STR
            msg:A small needle has pricked you!
            msg-death:a poison needle
            
            name:poison needle
            code:LOSE_CON
            level:3
            effect:DAMAGE
            dice:1d4
            effect:DRAIN_STAT:CON
            msg:A small needle has pricked you!
            msg-death:a poison needle
            
            name:summoning runes
            code:SUMMON
            level:15
            effect:SUMMON:ANY
            dice:2+1d3
            magic:1
            msg:You are enveloped in a cloud of smoke!
            
            name:gas trap
            code:PARALYZE
            level:19
            effect:TIMED_INC:PARALYZED
            dice:10+d20
            msg:A puff of yellow gas surrounds you!
            
            name:explosion device
            code:EXPLODE
            level:25
            effect:DAMAGE
            dice:5d8
            destroy:1
            msg:There is a sudden explosion! Everything inside the chest is destroyed!
            msg-death:an exploding chest
            """;

    private static Object savedPains;
    private static Object savedBases;
    private static Object savedSummons;

    @TempDir
    Path tempDir;

    @BeforeAll
    static void seed() throws Exception {
        // Order matters: summons resolve monster bases, bases resolve pains.
        List<MonsterPain> pains = new PainReader().parseWithResults(PAIN_FILE).items();
        savedPains = setStatic("monsterPains", pains);

        List<MonsterBase> bases = new MonsterBaseReader().parseWithResults(BASE_FILE).items();
        savedBases = setStatic("monsterBases", bases);

        List<Summon> summons = new SummonReader().parseWithResults(SUMMON_FILE).items();
        savedSummons = setStatic("summons", summons);
    }

    @AfterAll
    static void restore() throws Exception {
        setStatic("monsterPains", savedPains);
        setStatic("monsterBases", savedBases);
        setStatic("summons", savedSummons);
    }

    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    private static List<ChestTrap> loadReal() throws IOException {
        return new ChestTrapReader().parseWithResults(REAL_FILE).items();
    }

    private static ChestTrap byCode(List<ChestTrap> traps, ChestTrapCode code) {
        return traps.stream()
                .filter(t -> t.getCode() == code)
                .findFirst().orElse(null);
    }

    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    private ParseResult<ChestTrap> parse(String name, String content) throws IOException {
        return new ChestTrapReader().parseWithResults(tempFile(name, content));
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAll7TrapsWithNoErrors() throws IOException {
        ParseResult<ChestTrap> result = new ChestTrapReader().parseWithResults(REAL_FILE);

        assertEquals(7, result.items().size());
    }

    @Test
    void codesAppearInEnumOrderOnTheRealFile() throws IOException {
        // The order is load-bearing: it is what the pval bit is derived from.
        assertEquals(List.of(ChestTrapCode.values()),
                loadReal().stream().map(ChestTrap::getCode).collect(Collectors.toList()));
    }

    @Test
    void pvalsAreOneBitPerTrapInFileOrder() throws IOException {
        // C synthesises these while parsing (t->pval = h->pval * 2 in parse_chest_trap_name); here they
        // come from ChestTrapCode as 1 << ordinal(). Same numbers either way.
        List<ChestTrap> traps = loadReal();

        assertEquals(1, byCode(traps, ChestTrapCode.NO_TRAP).getPVal());
        assertEquals(2, byCode(traps, ChestTrapCode.POISON).getPVal());
        assertEquals(4, byCode(traps, ChestTrapCode.LOSE_STR).getPVal());
        assertEquals(8, byCode(traps, ChestTrapCode.LOSE_CON).getPVal());
        assertEquals(16, byCode(traps, ChestTrapCode.SUMMON).getPVal());
        assertEquals(32, byCode(traps, ChestTrapCode.PARALYZE).getPVal());
        assertEquals(64, byCode(traps, ChestTrapCode.EXPLODE).getPVal());

        // No two traps share a bit, and no bit is the sign bit of C's int16 pval.
        int all = traps.stream().mapToInt(ChestTrap::getPVal).reduce(0, (a, b) -> a | b);
        assertEquals(127, all);
    }

    @Test
    void namesAreNotUniqueButCodesAre() throws IOException {
        // Two traps are "gas trap" and two "poison needle" - the reason nothing may key on name.
        List<ChestTrap> traps = loadReal();

        assertEquals(5, traps.stream().map(ChestTrap::getName).distinct().count());
        assertEquals(7, traps.stream().map(ChestTrap::getCode).distinct().count());
    }

    @Test
    void levelsAreTakenFromTheFile() throws IOException {
        List<ChestTrap> traps = loadReal();

        assertEquals(1, byCode(traps, ChestTrapCode.NO_TRAP).getLevel());
        assertEquals(2, byCode(traps, ChestTrapCode.LOSE_STR).getLevel());
        assertEquals(15, byCode(traps, ChestTrapCode.SUMMON).getLevel());
        assertEquals(25, byCode(traps, ChestTrapCode.EXPLODE).getLevel());
    }

    @Test
    void repeatedEffectLinesAccumulateIntoOneTrap() throws IOException {
        // Both poison needles are DAMAGE followed by DRAIN_STAT - two effect: lines in one record,
        // with the dice: line between them binding to the first, as C's walk-to-tail does.
        List<ChestTrap> traps = loadReal();

        assertEquals(2, byCode(traps, ChestTrapCode.LOSE_STR).getEffect().size());
        assertEquals(2, byCode(traps, ChestTrapCode.LOSE_CON).getEffect().size());
        assertEquals(1, byCode(traps, ChestTrapCode.EXPLODE).getEffect().size());
    }

    @Test
    void theLockedEntryHasNoEffectAndNoMessages() throws IOException {
        // Record 0 exists only to occupy pval bit 1; it is the "locked but untrapped" chest.
        ChestTrap locked = byCode(loadReal(), ChestTrapCode.NO_TRAP);

        assertTrue(locked.getEffect().isEmpty());
        assertNull(locked.getMessage());
        assertNull(locked.getMessageDeath());
        assertFalse(locked.isDestroy());
        assertFalse(locked.isMagic());
    }

    @Test
    void destroyAndMagicAreSetOnlyWhereTheFileSaysSo() throws IOException {
        List<ChestTrap> traps = loadReal();

        // destroy:1 appears once, on the explosion device.
        assertEquals(List.of(ChestTrapCode.EXPLODE), traps.stream()
                .filter(ChestTrap::isDestroy).map(ChestTrap::getCode).toList());

        // magic:1 appears once, on the summoning runes.
        assertEquals(List.of(ChestTrapCode.SUMMON), traps.stream()
                .filter(ChestTrap::isMagic).map(ChestTrap::getCode).toList());
    }

    @Test
    void messagesKeepTheirPunctuationAndSpacing() throws IOException {
        // msg: pushes REST_OF_LINE, so the value is one token: spaces, '!' and all.
        List<ChestTrap> traps = loadReal();

        assertEquals("There is a sudden explosion! Everything inside the chest is destroyed!",
                byCode(traps, ChestTrapCode.EXPLODE).getMessage());
        assertEquals("an exploding chest", byCode(traps, ChestTrapCode.EXPLODE).getMessageDeath());
        assertEquals("A puff of green gas surrounds you!",
                byCode(traps, ChestTrapCode.POISON).getMessage());

        // A record with no msg-death: gets null from the grammar's @init, as C leaves NULL.
        assertNull(byCode(traps, ChestTrapCode.POISON).getMessageDeath());
    }

    // ---- Grammar-level behaviours (synthetic fixtures) --------------------

    @Test
    void messageTextMayContainColonsAndIsNotSplit() throws IOException {
        // The directive prefix is matched, then the rest of the line is one STRING - so a colon in
        // the message is just text, not a field separator.
        String path = tempFile("colons.txt",
                FULL_FILE.replace("msg:A puff of green gas surrounds you!",
                        "msg:Warning: gas! Run: now"));

        ParseResult<ChestTrap> result = new ChestTrapReader().parseWithResults(path);

        assertEquals("Warning: gas! Run: now",
                byCode(result.items(), ChestTrapCode.POISON).getMessage());
    }

    @Test
    void commentsAndBlankLinesAreSkipped() throws IOException {
        String path = tempFile("comments.txt",
                "# leading comment\n\n" + FULL_FILE.replace("name:locked",
                        "# a comment mid-file\n\nname:locked"));

        ParseResult<ChestTrap> result = new ChestTrapReader().parseWithResults(path);

        assertEquals(7, result.items().size());
    }

    @Test
    void directivesMayAppearInAnyOrderWithinARecord() throws IOException {
        // Everything after name: is an order-free repetition, matching C's per-directive parser.
        String path = tempFile("reordered.txt", FULL_FILE.replace("""
                level:25
                effect:DAMAGE
                dice:5d8
                destroy:1""", """
                destroy:1
                effect:DAMAGE
                dice:5d8
                level:25"""));

        ParseResult<ChestTrap> result = new ChestTrapReader().parseWithResults(path);

        ChestTrap explode = byCode(result.items(), ChestTrapCode.EXPLODE);
        assertEquals(25, explode.getLevel());
        assertTrue(explode.isDestroy());
        assertEquals(1, explode.getEffect().size());
    }

    /**
     * {@code parse_chest_trap_code} in {@code obj-chest.c} is the only writer of {@code t->code},
     * and nothing reads it, so C loads a record with no {@code code:} line. The grammar parses it
     * too, giving {@code ""}, and {@code ChestTrapAssembler} ends the load because the empty code
     * is not the {@link ChestTrapCode} constant at the record's position. This is part of the
     * accepted deviation "{@code chest_trap.txt} must match {@code ChestTrapCode} record for record"
     * in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Function aMissingCodeLineEndsTheLoadInTheAssemblerWhereCLoadsIt coded on 261211, commented
     * in full on 261211; replaces the older pin that expected a syntax error.
     */
    @Test
    void aMissingCodeLineEndsTheLoadInTheAssemblerWhereCLoadsIt() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("no-code.txt",
                FULL_FILE.replace("code:POISON\n", "")));

        assertTrue(e.getMessage().contains("line: 5") && e.getMessage().contains("should be POISON"),
                e::getMessage);
    }

    /**
     * C registers {@code code} as one more independent directive in {@code init_parse_chest_trap}
     * ({@code obj-chest.c}), so it may come anywhere in the record. Here {@code code:} after
     * {@code level:} loads the same trap.
     *
     * <p>Function aCodeLineAfterOtherDirectivesLoadsAsInC coded on 261211, commented in full on
     * 261211.
     */
    @Test
    void aCodeLineAfterOtherDirectivesLoadsAsInC() throws IOException {
        ParseResult<ChestTrap> result = parse("late-code.txt",
                FULL_FILE.replace("code:EXPLODE\nlevel:25", "level:25\ncode:EXPLODE"));

        ChestTrap explode = result.items().getLast();
        assertEquals(ChestTrapCode.EXPLODE, explode.getCode());
        assertEquals(25, explode.getLevel());
        assertEquals("explosion device", explode.getName());
    }

    /**
     * C ({@code obj-chest.c}) registers only {@code dice} and {@code expr} for a chest trap, so
     * {@code effect-msg} is {@code PARSE_ERROR_UNDEFINED_DIRECTIVE}. The shared effect block no
     * longer takes the line, so the load stops here too.
     *
     * <p>Function anEffectMsgIsARefusedLineAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void anEffectMsgIsARefusedLineAsInC() {
        assertThrows(ParseCancellationException.class, () -> parse("effect-msg.txt",
                "name:chatty\ncode:POISON\nlevel:1\neffect:DAMAGE\ndice:1d4\neffect-msg:hi\n"));
    }

    // ---- Structural validation: the file is accepted or rejected whole ----

    @Test
    void anUnknownCodeEndsTheLoad() throws IOException {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("bad-code.txt",
                FULL_FILE.replace("code:POISON", "code:NOT_A_TRAP")));

        assertTrue(e.getMessage().contains("invalid trap code value: NOT_A_TRAP"), e::getMessage);
    }

    @Test
    void aFirstRecordThatIsNotNoTrapEndsTheLoad() throws IOException {
        // pick_one_chest_trap draws from chest_traps->next, so record 0 must be the no-trap entry.
        String noLocked = FULL_FILE.replace("""
                name:locked
                code:NO_TRAP
                level:1
                
                """, "");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> parse("no-locked.txt", noLocked));

        assertTrue(e.getMessage().contains("should be NO_TRAP"), e::getMessage);
    }

    @Test
    void codesOutOfEnumOrderEndTheLoad() throws IOException {
        // Swapping two records keeps every code present but moves the bits: LOSE_CON would take
        // bit 4 and LOSE_STR bit 8. Silent in C; the load ends here.
        String swapped = FULL_FILE
                .replace("code:LOSE_STR", "code:PLACEHOLDER")
                .replace("code:LOSE_CON", "code:LOSE_STR")
                .replace("code:PLACEHOLDER", "code:LOSE_CON");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> parse("swapped.txt", swapped));

        assertTrue(e.getMessage().contains("LOSE_CON should be LOSE_STR"), e::getMessage);
    }

    @Test
    void aDuplicatedCodeEndsTheLoad() throws IOException {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("duplicate.txt",
                FULL_FILE.replace("code:PARALYZE", "code:EXPLODE")));

        assertTrue(e.getMessage().contains("EXPLODE should be PARALYZE"), e::getMessage);
    }

    @Test
    void levelsThatDescendEndTheLoad() throws IOException {
        // The data file's rule 2: traps appear in ascending order of level. Equal levels are fine -
        // the real file has two at level 1 - so the fixture has to actually descend.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("descending.txt",
                FULL_FILE.replace("level:15", "level:2")));

        assertTrue(e.getMessage().contains("must not descend"), e::getMessage);
    }

    @Test
    void aValidPrefixOfTheFileEndsTheLoadAsIncomplete() throws IOException {
        // Two well-formed traps in the right order, but the file is short. Accepting it would
        // leave ChestTrapCode constants with no trap behind them, so the load ends.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("short.txt", """
                name:locked
                code:NO_TRAP
                level:1
                
                name:gas trap
                code:POISON
                level:1
                effect:TIMED_INC:POISONED
                dice:10+d20
                msg:A puff of green gas surrounds you!
                """));

        assertTrue(e.getMessage().contains("Expected: 7 received: 2"), e::getMessage);
    }

    @Test
    void anUnresolvableEffectEndsTheLoad() throws IOException {
        // EffectAssembler throws for the block, naming the effect's own line, which ends the load
        // as an error from grab_effect_data ends it in C. effect:TIMED_INC:POISONED is line 8 of
        // FULL_FILE: name, code, level, a blank line, then name, code, level.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("bad-effect.txt",
                FULL_FILE.replace("effect:TIMED_INC:POISONED", "effect:NOT_A_REAL_EFFECT")));

        assertTrue(e.getMessage().contains("line: 8")
                        && e.getMessage().contains("illegal element value: NOT_A_REAL_EFFECT"),
                e::getMessage);
    }

    // ---- Where this reader differs from C's chest_trap_parser --------------

    @Test
    void theUpstreamFileLoadsAsInC() throws IOException {
        // With the record-count: header gone, the unmodified upstream chest_trap.txt loads, and
        // gives as many traps as the shipped copy.
        int upstream = new ChestTrapReader()
                .parseWithResults("/home/rowan/Desktop/Angband-4.2.6/lib/gamedata/chest_trap.txt").items().size();

        assertEquals(new ChestTrapReader().parseWithResults(REAL_FILE).items().size(), upstream);
    }

    /**
     * C's {@code run_parse_chest_trap} accepts a file with no {@code name:} lines and leaves
     * {@code chest_traps} NULL. The grammar's {@code file} rule is {@code (chestTrap)* EOF}, so an
     * empty file parses; {@code ChestTrapAssembler} then refuses it for holding 0 traps where
     * {@code ChestTrapCode} has 7, which is the accepted "must match {@code ChestTrapCode} record
     * for record" deviation in {@code docs/Accepted_Deviations.md}.
     *
     * <p>Function aFileWithNoTrapsIsRefusedByTheAssemblerHereWhereCLoadsAnEmptyList coded on 261119,
     * commented in full on 261119; replaces the older pin that expected a syntax error.
     */
    @Test
    void aFileWithNoTrapsIsRefusedByTheAssemblerHereWhereCLoadsAnEmptyList() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("empty.txt", ""));

        assertTrue(e.getMessage().contains("Expected: 7 received: 0"), e.getMessage());
    }

    /**
     * {@code parse_chest_trap_level} overwrites {@code t->level} each time, so the last
     * {@code level:} line wins in C and here.
     *
     * <p>Function aRepeatedLevelLineKeepsTheLastAsInC coded on 261119, commented in full on 261119.
     */
    @Test
    void aRepeatedLevelLineKeepsTheLastAsInC() throws IOException {
        ParseResult<ChestTrap> result = parse("two-level.txt", FULL_FILE.replace("level:25", "level:20\nlevel:25"));

        assertEquals(25, byCode(result.items(), ChestTrapCode.EXPLODE).getLevel());
    }

    /**
     * Pins the Java behaviour, which is <em>not</em> C's. {@code parse_chest_trap_destroy} only sets
     * the flag when the value is non-zero ({@code if (val)}) and never clears it, so in C a later
     * {@code destroy:0} does not undo an earlier {@code destroy:1} and {@code destroy} stays true.
     * {@code ChestTrapGrammar} keeps the last line, so here the flag is false. Parked 2026-12-15
     * until the grammar moves to one {@code Directive} per line (see {@code docs/Parked.md}); then
     * the assertion flips to {@code assertTrue}.
     *
     * <p>Function aRepeatedDestroyLineKeepsTheLastHereWhereCKeepsTrue coded on 261119, commented in full on 261215.
     */
    @Test
    void aRepeatedDestroyLineKeepsTheLastHereWhereCKeepsTrue() throws IOException {
        ParseResult<ChestTrap> result = parse("two-destroy.txt", FULL_FILE.replace("destroy:1", "destroy:1\ndestroy:0"));

        assertFalse(byCode(result.items(), ChestTrapCode.EXPLODE).isDestroy());
    }

    /**
     * Pins the Java behaviour, which is <em>not</em> C's. {@code parse_chest_trap_magic} only sets
     * the flag when the value is non-zero ({@code if (val)}) and never clears it, so in C a later
     * {@code magic:0} does not undo an earlier {@code magic:1} and {@code magic} stays true.
     * {@code ChestTrapGrammar} keeps the last line, so here the flag is false. Parked 2026-12-15
     * until the grammar moves to one {@code Directive} per line (see {@code docs/Parked.md}); then
     * the assertion flips to {@code assertTrue}.
     *
     * <p>Function aRepeatedMagicLineKeepsTheLastHereWhereCKeepsTrue coded on 261119, commented in full on 261215.
     */
    @Test
    void aRepeatedMagicLineKeepsTheLastHereWhereCKeepsTrue() throws IOException {
        ParseResult<ChestTrap> result = parse("two-magic.txt", FULL_FILE.replace("magic:1", "magic:1\nmagic:0"));

        assertFalse(byCode(result.items(), ChestTrapCode.SUMMON).isMagic());
    }

    /**
     * {@code parse_chest_trap_msg} does {@code t->msg = string_append(t->msg, text)}, so a second
     * {@code msg:} line is joined onto the first with no separator, in C and here.
     *
     * <p>Function aRepeatedMsgLineIsJoinedAsInC coded on 261119, commented in full on 261119.
     */
    @Test
    void aRepeatedMsgLineIsJoinedAsInC() throws IOException {
        ParseResult<ChestTrap> result = parse("two-msg.txt",
                FULL_FILE.replace("msg:A puff of green gas surrounds you!",
                        "msg:A puff of green gas surrounds you!\nmsg:Twice."));

        assertEquals("A puff of green gas surrounds you!Twice.",
                byCode(result.items(), ChestTrapCode.POISON).getMessage());
    }

    /**
     * {@code parse_chest_trap_msg_death} uses the same {@code string_append}, so a second
     * {@code msg-death:} line is joined onto the first with no separator, in C and here.
     *
     * <p>Function aRepeatedMsgDeathLineIsJoinedAsInC coded on 261119, commented in full on 261119.
     */
    @Test
    void aRepeatedMsgDeathLineIsJoinedAsInC() throws IOException {
        ParseResult<ChestTrap> result = parse("two-death.txt",
                FULL_FILE.replaceFirst("msg-death:a poison needle",
                        "msg-death:a poison needle\nmsg-death:now"));

        assertEquals("a poison needlenow",
                byCode(result.items(), ChestTrapCode.LOSE_STR).getMessageDeath());
    }

    /**
     * {@code init_parse_chest_trap} in {@code obj-chest.c} registers no {@code effect-yx}
     * directive, so C answers {@code PARSE_ERROR_UNDEFINED_DIRECTIVE} and the load stops. The
     * grammar shares the effect block that takes it, so here the line loads and sets the effect's
     * y and x. This is the accepted deviation "a chest trap effect takes {@code effect-yx:}" in
     * {@code docs/Accepted_Deviations.md}, and this is its one pin.
     *
     * <p>Function anEffectYxLineLoadsHereWhereCRefusesIt coded on 261211, commented in full on
     * 261211.
     */
    @Test
    void anEffectYxLineLoadsHereWhereCRefusesIt() throws Exception {
        ParseResult<ChestTrap> result = parse("effect-yx.txt",
                FULL_FILE.replace("effect:DAMAGE\ndice:5d8", "effect:DAMAGE\neffect-yx:1:2\ndice:5d8"));

        ChestTrap explode = byCode(result.items(), ChestTrapCode.EXPLODE);
        assertEquals(1, explode.getEffect().size());
        assertEquals("1,2,5d8", EffectProbe.yxBase(explode.getEffect().getFirst()));
    }

    @Test
    void aDiceLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        // parse_chest_trap_dice returns PARSE_ERROR_NONE when the trap has no effect yet ("assume
        // that this is human and not parser error"), so C loads the record without the dice. The
        // stray line sits ahead of the gas trap's own effect, whose later dice: line is kept.
        ParseResult<ChestTrap> result = parse("stray-dice.txt",
                FULL_FILE.replace("effect:TIMED_INC:POISONED\ndice:10+d20",
                        "dice:1d4\neffect:TIMED_INC:POISONED\ndice:10+d20"));

        ChestTrap gas = byCode(result.items(), ChestTrapCode.POISON);
        assertEquals(1, gas.getEffect().size());
        assertEquals("0,0,10+d20", EffectProbe.yxBase(gas.getEffect().getFirst()));
    }

    @Test
    void aDiceLineInATrapWithNoEffectAtAllIsDroppedAsInC() throws IOException {
        ParseResult<ChestTrap> result = parse("stray-dice-no-effect.txt",
                FULL_FILE.replace("level:1\n\nname:gas trap", "level:1\ndice:1d4\n\nname:gas trap"));

        assertEquals(0, byCode(result.items(), ChestTrapCode.NO_TRAP).getEffect().size());
    }

    @Test
    void aSecondDiceLineOnOneEffectReplacesTheFirstAsInC() throws Exception {
        // parse_chest_trap_dice builds a new dice and installs it on the last effect, so the second
        // dice: wins. No error.
        ParseResult<ChestTrap> result = parse("second-dice.txt",
                FULL_FILE.replace("dice:10+d20", "dice:10+d20\ndice:5"));

        ChestTrap gas = byCode(result.items(), ChestTrapCode.POISON);
        assertEquals(1, gas.getEffect().size());
        assertEquals("0,0,5", EffectProbe.yxBase(gas.getEffect().getFirst()));
    }

    @Test
    void aDiceLineSeparatedFromItsEffectByAnotherDirectiveStillBindsAsInC() throws Exception {
        // parse_chest_trap_dice acts on the tail of the effect list wherever the line falls, so a
        // msg: between effect: and dice: does not stop the dice reaching the effect.
        ParseResult<ChestTrap> result = parse("dice-after-msg.txt",
                FULL_FILE.replace("dice:10+d20\nmsg:A puff of green gas surrounds you!",
                        "msg:A puff of green gas surrounds you!\ndice:10+d20"));

        ChestTrap gas = byCode(result.items(), ChestTrapCode.POISON);
        assertEquals("0,0,10+d20", EffectProbe.yxBase(gas.getEffect().getFirst()));
        assertEquals("A puff of green gas surrounds you!", gas.getMessage());
    }

    @Test
    void anExprLineAfterAnInterveningDirectiveJoinsTheLastEffectsDiceAsInC() throws Exception {
        // parse_chest_trap_expr binds to the dice of the last effect wherever the line falls, so an
        // expr: after a msg: still joins the expr: that followed the dice.
        ParseResult<ChestTrap> result = parse("late-expr.txt",
                FULL_FILE.replace("dice:10+d20\nmsg:A puff of green gas surrounds you!",
                        "dice:$Bd$S\nexpr:S:DUNGEON_LEVEL:/ 2\n"
                                + "msg:A puff of green gas surrounds you!\nexpr:B:PLAYER_HP:* 2"));

        Object gas = byCode(result.items(), ChestTrapCode.POISON).getEffect().getFirst();
        assertEquals("0,0,$Bd$S", EffectProbe.yxBase(gas));
        assertEquals("S:EFB_DUNGEON_LEVEL:/ 2|B:EFB_PLAYER_HP:* 2", EffectProbe.expressions(gas));
    }

    @Test
    void anExprLineOnAnEffectWithNoDiceIsDroppedAsInC() throws Exception {
        // parse_chest_trap_expr returns PARSE_ERROR_NONE when the last effect has no dice yet. The
        // dice: that follows is kept, and the dropped expr: does not bind to it.
        ParseResult<ChestTrap> result = parse("expr-no-dice.txt",
                FULL_FILE.replace("effect:TIMED_INC:POISONED\ndice:10+d20",
                        "effect:TIMED_INC:POISONED\nexpr:S:DUNGEON_LEVEL:/ 2\ndice:10+d20"));

        Object gas = byCode(result.items(), ChestTrapCode.POISON).getEffect().getFirst();
        assertEquals("0,0,10+d20", EffectProbe.yxBase(gas));
        assertEquals("", EffectProbe.expressions(gas));
    }

    @Test
    void anExprLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        // parse_chest_trap_expr returns PARSE_ERROR_NONE when the trap has no effect at all yet.
        ParseResult<ChestTrap> result = parse("expr-no-effect.txt",
                FULL_FILE.replace("effect:TIMED_INC:POISONED\ndice:10+d20",
                        "expr:S:DUNGEON_LEVEL:/ 2\neffect:TIMED_INC:POISONED\ndice:10+d20"));

        Object gas = byCode(result.items(), ChestTrapCode.POISON).getEffect().getFirst();
        assertEquals("0,0,10+d20", EffectProbe.yxBase(gas));
        assertEquals("", EffectProbe.expressions(gas));
    }

    @Test
    void aNonZeroDestroyOtherThanOneIsTrueAsInC() throws IOException {
        // parse_chest_trap_destroy sets t->destroy = true for any non-zero val.
        ParseResult<ChestTrap> result = parse("destroy-2.txt",
                FULL_FILE.replace("destroy:1", "destroy:2"));

        assertTrue(byCode(result.items(), ChestTrapCode.EXPLODE).isDestroy());
    }

    @Test
    void aNonZeroMagicOtherThanOneIsTrueAsInC() throws IOException {
        // parse_chest_trap_magic, likewise: if (val) t->magic = true.
        ParseResult<ChestTrap> result = parse("magic-3.txt",
                FULL_FILE.replace("magic:1", "magic:3"));

        assertTrue(byCode(result.items(), ChestTrapCode.SUMMON).isMagic());
    }

    @Test
    void destroyAndMagicOfZeroAreFalseAsInC() throws IOException {
        ParseResult<ChestTrap> result = parse("zero-flags.txt",
                FULL_FILE.replace("destroy:1", "destroy:0").replace("magic:1", "magic:0"));

        assertTrue(result.items().stream().noneMatch(t -> t.isDestroy() || t.isMagic()));
    }

    @Test
    void aHexadecimalLevelIsReadAsInC() throws IOException {
        // parser_getint is strtol in base zero, so C reads level:0x19 as 25. The lexer takes the
        // prefix since the effect block's number token was widened (261112).
        ParseResult<ChestTrap> result = parse("hex-level.txt",
                FULL_FILE.replace("level:25", "level:0x19"));

        assertEquals(25, byCode(result.items(), ChestTrapCode.EXPLODE).getLevel());
    }

    @Test
    void aDirectiveBeforeAnyNameIsRefusedAsInC() throws IOException {
        // C answers PARSE_ERROR_MISSING_RECORD_HEADER for every directive but name:.
        assertThrows(ParseCancellationException.class, () -> parse("no-name.txt",
                "level:1\n" + FULL_FILE));
    }

    /**
     * C's {@code init_parse_chest_trap} starts with a null private pointer that only
     * {@code parse_chest_trap_name} replaces. Of the ten directives, {@code parse_chest_trap_dice}
     * and {@code parse_chest_trap_expr} are the two that read {@code t->effect} before they test
     * {@code if (!t)}, so a {@code dice:} or {@code expr:} line ahead of the first {@code name:}
     * reads through a null pointer and crashes C; the other seven answer
     * {@code PARSE_ERROR_MISSING_RECORD_HEADER}
     * ({@link #aDirectiveBeforeAnyNameIsRefusedAsInC}). Java refuses the file: the grammar lets only
     * {@code name:} open a record, so the line is a syntax error and the reader throws before the
     * assembler runs. The exception message is a fixed pointer to the error log, so only its type is
     * pinned; the log names the line. Each line is tried first in the file and after a comment and
     * a blank line, and the rest of the file is the whole shipped data, so nothing but the stray
     * line can be the cause. Entry in {@code docs/C_Crashes_Java_Throws.md}; the legal side is
     * {@link #commentsAndBlankLinesAreSkipped}.
     *
     * <p>Function aDiceOrExprBeforeTheFirstNameIsRefusedHereWhereCCrashes coded on 261215,
     * commented in full on 261215.
     */
    @Test
    void aDiceOrExprBeforeTheFirstNameIsRefusedHereWhereCCrashes() {
        for (String directive : List.of("dice:1d4", "expr:S:DUNGEON_LEVEL:/ 2")) {
            for (String lead : List.of("", "# a comment\n\n")) {
                String text = lead + directive + "\n" + FULL_FILE;
                assertThrows(ParseCancellationException.class, () -> parse("early.txt", text),
                        "\"" + lead + directive + "\" ahead of the first name:");
            }
        }
    }

    // ---- The shipped file against the upstream table ------------------------

    @Test
    void everyRecordAgreesWithTheUpstreamFile() throws IOException {
        // Values read off the upstream chest_trap.txt, one row per record:
        // name, code, level, effect count, destroy, magic, msg, msg-death.
        List<ChestTrap> traps = loadReal();

        assertEquals(7, traps.size());
        assertTrap(traps.get(0), "locked", ChestTrapCode.NO_TRAP, 1, 0, false, false, null, null);
        assertTrap(traps.get(1), "gas trap", ChestTrapCode.POISON, 1, 1, false, false,
                "A puff of green gas surrounds you!", null);
        assertTrap(traps.get(2), "poison needle", ChestTrapCode.LOSE_STR, 2, 2, false, false,
                "A small needle has pricked you!", "a poison needle");
        assertTrap(traps.get(3), "poison needle", ChestTrapCode.LOSE_CON, 3, 2, false, false,
                "A small needle has pricked you!", "a poison needle");
        assertTrap(traps.get(4), "summoning runes", ChestTrapCode.SUMMON, 15, 1, false, true,
                "You are enveloped in a cloud of smoke!", null);
        assertTrap(traps.get(5), "gas trap", ChestTrapCode.PARALYZE, 19, 1, false, false,
                "A puff of yellow gas surrounds you!", null);
        assertTrap(traps.get(6), "explosion device", ChestTrapCode.EXPLODE, 25, 1, true, false,
                "There is a sudden explosion! Everything inside the chest is destroyed!",
                "an exploding chest");
    }

    private static void assertTrap(ChestTrap trap, String name, ChestTrapCode code, int level,
                                   int effects, boolean destroy, boolean magic, String msg,
                                   String msgDeath) {
        assertEquals(name, trap.getName());
        assertEquals(code, trap.getCode());
        assertEquals(level, trap.getLevel());
        assertEquals(effects, trap.getEffect().size());
        assertEquals(destroy, trap.isDestroy());
        assertEquals(magic, trap.isMagic());
        assertEquals(msg, trap.getMessage());
        assertEquals(msgDeath, trap.getMessageDeath());
    }

    // ---- Reader surface -------------------------------------------------------

    @Test
    void parseReturnsTheSameTrapsAsParseWithResults() throws IOException {
        List<ChestTrap> viaParse = new ChestTrapReader().parse(REAL_FILE);

        assertEquals(7, viaParse.size());
        assertEquals(loadReal().stream().map(ChestTrap::getCode).toList(),
                viaParse.stream().map(ChestTrap::getCode).toList());
    }

    @Test
    void aMissingFileIsAnIOExceptionWhereCQuits() {
        // run_parse_chest_trap uses parse_file_quit_not_found.
        assertThrows(IOException.class, () ->
                new ChestTrapReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    /**
     * C declares {@code level int level}, so {@code level:abc} fails {@code parser_getint} with
     * {@code PARSE_ERROR_NOT_NUMBER} and the load stops. Here the grammar takes the text and
     * {@code ChestTrapAssembler} refuses it, so the same file ends the load as a
     * {@code DataFileParseException} naming the level, not as a syntax error.
     *
     * <p>Function aNonNumericLevelEndsTheLoadAsInC coded on 261211, commented in full on 261211.
     */
    @Test
    void aNonNumericLevelEndsTheLoadAsInC() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> parse("level-abc.txt",
                FULL_FILE.replace("level:25", "level:abc")));

        assertTrue(e.getMessage().contains("level"), e.getMessage());
    }

    /**
     * {@code code:BOGUS} loads in C, which stores the string and never reads it, but the assembler
     * here refuses it. The file also ends with an {@code effect-msg:} line, which C refuses at that
     * line. Both versions therefore stop on the later line: {@code GrammarDriver.run} throws the syntax error
     * as a {@code ParseCancellationException} before the assembler runs, so the earlier bad code is
     * never reported as a {@code DataFileParseException}.
     *
     * <p>Function aLaterSyntaxErrorIsReportedAheadOfAnEarlierRefusedCode coded on 261211, commented
     * in full on 261211.
     */
    @Test
    void aLaterSyntaxErrorIsReportedAheadOfAnEarlierRefusedCode() {
        assertThrows(ParseCancellationException.class, () -> parse("late-syntax.txt",
                FULL_FILE.replace("code:LOSE_STR", "code:BOGUS") + "effect-msg:hi\n"));
    }

    /**
     * {@code parse} only unwraps {@code parseWithResults}, so a syntax error must come out of it
     * the same way, not as an empty list.
     *
     * <p>Function parseThrowsTheSameSyntaxErrorAsParseWithResults coded on 261211, commented in
     * full on 261211.
     */
    @Test
    void parseThrowsTheSameSyntaxErrorAsParseWithResults() throws IOException {
        String file = tempFile("parse-syntax.txt", FULL_FILE + "effect-msg:hi\n");

        assertThrows(ParseCancellationException.class, () -> new ChestTrapReader().parse(file));
    }

    @Test
    void theSummonTrapNeedsSummonsLoadedFirst() throws Exception {
        // C runs summon_parser before chest_trap_parser in init_arrays; running this reader first
        // throws out of MonsterRegistry.lookupSummon rather than reporting a soft error.
        Object loaded = setStatic("summons", null);
        try {
            assertThrows(IllegalStateException.class, () -> parse("early.txt", FULL_FILE));
        } finally {
            setStatic("summons", loaded);
        }
    }
}
