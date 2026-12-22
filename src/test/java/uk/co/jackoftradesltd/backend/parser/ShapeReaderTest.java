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
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectModifier;
import uk.co.jackoftradesltd.middle.player.PlayerBlow;
import uk.co.jackoftradesltd.middle.player.PlayerShape;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerSkill;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link ShapeReader}: file text -> {@code ShapeLexer}/
 * {@code ShapeGrammar} -> {@code ShapeParseRecord} -> {@code ShapeAssembler} -> {@link PlayerShape}.
 * These pin the assembler half — the two-family split of the {@code values:} line (additive
 * {@code obj_mods} modifiers vs per-element {@code RES_} resistances), accumulation of repeatable
 * lines ({@code obj-flags}, {@code values}, {@code blow}), the name-only record, the order C builds
 * the blow chain in, and the two ways a bad file ends the load: a {@link DataFileParseException}
 * thrown by the assembler for the first number, name or effect that does not resolve (C quits on the
 * first parse error), and the hard lexer and grammar errors, which {@code GrammarDriver} throws as
 * a {@code ParseCancellationException} before the assembler runs.
 *
 * <p>Unlike {@code CurseReaderTest}, no registry seeding is required: every effect subtype used by
 * {@code shape.txt} ({@code DAMAGE}, {@code CURE}, {@code TIMED_INC}, {@code PROJECT_LOS}) resolves
 * through {@code EffectAssembler} via compile-time enums, so nothing needs {@code GameConstants}
 * loaded first.
 *
 * @author Rowan Crowther
 */
class ShapeReaderTest {

    private static final String REAL_FILE = "lib/gamedata/shape.txt";

    @TempDir
    Path tempDir;

    // ---- fixture helpers -------------------------------------------------


    /**
     * A shapes record: a name line followed by whatever body lines the test supplies.
     */
    private static String shape(String name, String body) {
        return "name:" + name + "\n" + body;
    }

    private ParseResult<PlayerShape> load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return new ShapeReader().parseWithResults(file.toString());
    }

    private static PlayerShape byName(List<PlayerShape> shapes, String name) {
        return shapes.stream().filter(s -> s.getName().equals(name)).findFirst().orElse(null);
    }

    /** The assembler fills the eight skills a shapes can set; C's zero-filled array holds 0 for an unset one. */
    private static final List<PlayerSkill> SHAPE_SKILLS = List.of(
            PlayerSkill.SKILL_DISARM_PHYS, PlayerSkill.SKILL_DISARM_MAGIC, PlayerSkill.SKILL_SAVE,
            PlayerSkill.SKILL_SEARCH, PlayerSkill.SKILL_STEALTH, PlayerSkill.SKILL_TO_HIT_MELEE,
            PlayerSkill.SKILL_TO_HIT_THROW, PlayerSkill.SKILL_DIGGING);

    private static Map<PlayerSkill, Integer> allEightSkills(Map<PlayerSkill, Integer> set) {
        Map<PlayerSkill, Integer> all = new java.util.HashMap<>();
        SHAPE_SKILLS.forEach(skill -> all.put(skill, set.getOrDefault(skill, 0)));
        return all;
    }

    private DataFileParseException loadFails(String name, String content) {
        return assertThrows(DataFileParseException.class, () -> load(name, content));
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAllNineShapesWithNoErrors() throws IOException {
        ParseResult<PlayerShape> result = new ShapeReader().parseWithResults(REAL_FILE);

        assertEquals(9, result.items().size());
    }

    @Test
    void nameOnlyNormalShapeLoadsWithEmptyContributions() throws IOException {
        // 'normal' is a bare 'name:' line — the record must load with everything at its default.
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();
        PlayerShape normal = byName(shapes, "normal");

        assertNotNull(normal);
        assertEquals(0, normal.getToHit());
        assertEquals(0, normal.getToDam());
        assertEquals(0, normal.getToAc());
        assertEquals(allEightSkills(Map.of()), normal.getSkills());
        assertTrue(normal.getObjectValueModifiers().isEmpty());
        assertTrue(normal.getElementValueModifiers().isEmpty());
        assertTrue(normal.getEffect().isEmpty());
        assertEquals(0, normal.getNumBlows());
        assertTrue(normal.getPlayerBlow().isEmpty());
    }

    @Test
    void combatAndSkillsResolveOnTheRealFile() throws IOException {
        // 'bear' combat:15:15:5 -> to-h/to-d/to-a; skills disarm-phys/-magic/melee.
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();
        PlayerShape bear = byName(shapes, "bear");

        assertEquals(15, bear.getToHit());
        assertEquals(15, bear.getToDam());
        assertEquals(5, bear.getToAc());
        assertEquals(-5, bear.getSkills().get(PlayerSkill.SKILL_DISARM_PHYS));
        assertEquals(-10, bear.getSkills().get(PlayerSkill.SKILL_DISARM_MAGIC));
        assertEquals(10, bear.getSkills().get(PlayerSkill.SKILL_TO_HIT_MELEE));
    }

    @Test
    void valuesLineSplitsIntoModifiersAndResistancesAndMergesRepeatedLines() throws IOException {
        // 'Pukel-man' has two values: lines. Line 1 mixes obj_mods and RES_; line 2 adds DAM_RED.
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();
        PlayerShape pukel = byName(shapes, "Pukel-man");

        // obj_mods half (incl. the second line's DAM_RED — proves the two lines merged).
        assertEquals(4, pukel.getObjectValueModifiers().get(ObjectModifier.OM_STR));
        assertEquals(-5, pukel.getObjectValueModifiers().get(ObjectModifier.OM_SPEED));
        assertEquals(10, pukel.getObjectValueModifiers().get(ObjectModifier.OM_DAM_RED));
        // RES_ half -> elInfo with the bracketed level preserved.
        assertEquals(3, pukel.getElementValueModifiers().get(ElementEnum.ELEM_POIS).getResLevel());
        assertEquals(1, pukel.getElementValueModifiers().get(ElementEnum.ELEM_SHARD).getResLevel());
        // Each half holds its own names and nothing else: five modifiers and two resistances.
        assertEquals(Set.of(ObjectModifier.OM_STR, ObjectModifier.OM_CON, ObjectModifier.OM_STEALTH,
                ObjectModifier.OM_SPEED, ObjectModifier.OM_DAM_RED), pukel.getObjectValueModifiers().keySet());
        assertEquals(Set.of(ElementEnum.ELEM_POIS, ElementEnum.ELEM_SHARD),
                pukel.getElementValueModifiers().keySet());
    }

    @Test
    void objectFlagsAccumulateAcrossTwoLines() throws IOException {
        // FLAG coverage (happy path): 'eagle' declares obj-flags over two lines; both must apply.
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();
        PlayerShape eagle = byName(shapes, "eagle");

        assertTrue(eagle.getFlags().has(ObjectFlag.OF_SUST_WIS));   // first line
        assertTrue(eagle.getFlags().has(ObjectFlag.OF_TRAP_IMMUNE)); // second line
    }

    @Test
    void repeatedBlowsAreAllKeptWithDuplicates() throws IOException {
        // 'bear' lists 7 blows including 'hit' twice — duplicates weight frequency, so all are kept.
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();
        PlayerShape bear = byName(shapes, "bear");

        assertEquals(7, bear.getNumBlows());
        assertEquals(7, bear.getPlayerBlow().size());
        long hits = bear.getPlayerBlow().stream()
                .map(PlayerBlow::getBlowName).filter("hit"::equals).count();
        assertEquals(2, hits);
    }

    @Test
    void effectsAreAssembledOnTheRealFile() throws IOException {
        // 'bat' fires a DAMAGE effect on taking the shapes.
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();
        PlayerShape bat = byName(shapes, "bat");

        assertFalse(bat.getEffect().isEmpty());
    }

    // ---- A name that does not resolve ends the load ----------------------
    //
    // parse_shape_obj_flags, parse_shape_play_flags and parse_shape_values return
    // PARSE_ERROR_INVALID_FLAG / PARSE_ERROR_INVALID_VALUE and C quits. The name line is line 1,
    // which is the line the message names.

    @Test
    void anUnknownObjectFlagStopsTheLoad() {
        DataFileParseException e = loadFails("bad-oflag.txt", shape("weird", "obj-flags:NOTAFLAG\n"));

        assertTrue(e.getMessage().contains("Shape starting at line: 1"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal object flag value: NOTAFLAG"), e::getMessage);
    }

    @Test
    void anUnknownPlayerFlagStopsTheLoad() {
        DataFileParseException e = loadFails("bad-pflag.txt", shape("weird", "player-flags:NOTREAL\n"));

        assertTrue(e.getMessage().contains("Shape starting at line: 1"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal player flag value: NOTREAL"), e::getMessage);
    }

    @Test
    void anUnknownModifierStopsTheLoad() {
        DataFileParseException e = loadFails("bad-mod.txt", shape("weird", "values:NOTAMOD[1]\n"));

        assertTrue(e.getMessage().contains("Shape starting at line: 1"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal object modifier name value: NOTAMOD"), e::getMessage);
    }

    @Test
    void anUnknownResistanceElementStopsTheLoad() {
        DataFileParseException e = loadFails("bad-res.txt", shape("weird", "values:RES_NOTREAL[1]\n"));

        assertTrue(e.getMessage().contains("Shape starting at line: 1"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal element name value: RES_NOTREAL"), e::getMessage);
    }

    @Test
    void theNoneNameIsRefusedForObjectAndPlayerFlags() {
        // lookup_flag starts at FLAG_START (1), past the "NONE" slot 0 of list_obj_flag_names and
        // player_info_flags, so NONE never matches.
        assertTrue(loadFails("of-none.txt", shape("a", "obj-flags:NONE\n"))
                .getMessage().contains("illegal object flag value: NONE"));
        assertTrue(loadFails("pf-none.txt", shape("a", "player-flags:NONE\n"))
                .getMessage().contains("illegal player flag value: NONE"));
    }

    @Test
    void theMaxNameLoadsForObjectFlagsAsCsTableHoldsIt() throws IOException {
        // list_obj_flag_names is "NONE", the OF() entries (OF(MAX) among them), then NULL, and
        // lookup_flag finds MAX.
        PlayerShape s = byName(load("of-max.txt", shape("a", "obj-flags:MAX\n")).items(), "a");

        assertTrue(s.getFlags().has(ObjectFlag.OF_MAX));
    }

    // ---- hard (fail-closed) errors ---------------------------------------

    @Test
    void recordNotOpeningWithNameIsAHardError() throws IOException {
        assertThrows(ParseCancellationException.class, () -> load("no-name.txt", "combat:0:0:0\n"));

    }

    // ---- Reader contract: the C parser's three entry points ---------------
    //
    // C's shape_parser is init_parse_shape (the directive table), run_parse_shape (one call to
    // parse_file_quit_not_found) and finish_parse_shape (shapes = parser_priv(p)). The tests
    // below pin the file-level behaviour of those three; the per-directive handlers are
    // parse_shape_* in init.c.

    @Test
    void aMissingFileIsAnIOExceptionWhereCQuits() {
        // run_parse_shape: parse_file_quit_not_found ends the program when shape.txt cannot be opened.
        String missing = tempDir.resolve("no-such-shape.txt").toString();

        assertThrows(IOException.class, () -> new ShapeReader().parseWithResults(missing));
        assertThrows(IOException.class, () -> new ShapeReader().parse(missing));
    }

    @Test
    void parseReturnsTheSameShapesAsParseWithResults() throws IOException {
        List<PlayerShape> viaParse = new ShapeReader().parse(REAL_FILE);
        List<PlayerShape> viaResults = new ShapeReader().parseWithResults(REAL_FILE).items();

        assertEquals(viaResults.stream().map(PlayerShape::getName).toList(),
                viaParse.stream().map(PlayerShape::getName).toList());
    }

    /**
     * A grammar error is thrown from both entry points: {@code parse} no longer hides it as an
     * empty list.
     *
     * <p>Function bothEntryPointsThrowOnAGrammarError coded on 261104, commented in full on 261104.
     * It replaces parseDiscardsTheErrorsSoAHardErrorLooksLikeAnEmptyFile.
     */
    @Test
    void bothEntryPointsThrowOnAGrammarError() throws IOException {
        Path file = tempDir.resolve("hard.txt");
        Files.writeString(file, "bogus:1\n");

        assertThrows(ParseCancellationException.class, () -> new ShapeReader().parse(file.toString()));
        assertThrows(ParseCancellationException.class, () -> new ShapeReader().parseWithResults(file.toString()));
    }

    @Test
    void shapesComeBackInReverseFileOrderAsCsListIs() throws IOException {
        // C's finish_parse_shape installs a list built by head insertion: reverse file order, with
        // each sidx counted up in file order. The Java list is in C's order, so the last shapes in
        // the file is at index 0 and each shape's sidx is its place in the FILE.
        List<String> fileOrder = List.of("normal", "fox", "Pukel-man", "bear", "eagle", "bat", "warg",
                "vampire", "werewolf");
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();

        assertEquals(fileOrder.reversed(), shapes.stream().map(PlayerShape::getName).toList());
        for (PlayerShape s : shapes) {
            assertEquals(fileOrder.indexOf(s.getName()), s.getShapeIndex(), s.getName() + " sidx");
        }
    }

    @Test
    void twoShapesWithOneNameLoadInReverseFileOrder() throws IOException {
        // C's lookup_player_shape walks the reversed list, so it finds the LAST of two same-named
        // shapes; the Java list is in C's order and PlayerRegistry looks up first-match, so the
        // later record comes first. Each keeps the sidx its place in the file gave it.
        ParseResult<PlayerShape> result = load("dup-name.txt", shape("twin", "combat:1:1:1\n") + shape("twin", "combat:2:2:2\n"));

        assertEquals(2, result.items().size());
        assertEquals(2, result.items().get(0).getToHit());
        assertEquals(1, result.items().get(1).getToHit());
        assertEquals(1, result.items().get(0).getShapeIndex());
        assertEquals(0, result.items().get(1).getShapeIndex());
    }

    /**
     * {@code init_parse_shape} sets {@code z_info->shape_max = 0} on every run, so a second load
     * numbers its shapes from 0 again. One reader instance reads the real file twice.
     *
     * <p>Function everyLoadNumbersItsShapesFromZeroAsInC coded on 261212, commented in full on 261212.
     */
    @Test
    void everyLoadNumbersItsShapesFromZeroAsInC() throws IOException {
        ShapeReader reader = new ShapeReader();

        for (int pass = 0; pass < 2; pass++) {
            List<PlayerShape> shapes = reader.parse(REAL_FILE);

            assertEquals(9, shapes.size(), "pass " + pass);
            // reverse file order: the last shapes is first in the list and holds sidx 8, the first holds 0.
            assertEquals(8, shapes.getFirst().getShapeIndex(), "pass " + pass);
            assertEquals(0, shapes.getLast().getShapeIndex(), "pass " + pass);
            assertEquals("normal", shapes.getLast().getName(), "pass " + pass);
        }
    }

    /**
     * {@code parser_priv} starts {@code NULL} and only {@code parse_shape_name} sets it, so a file of
     * comments and blank lines leaves {@code shapes} {@code NULL}: no shapes and no error.
     *
     * <p>Function aFileOfOnlyCommentsAndBlankLinesLoadsNothingAsInC coded on 261212, commented in full
     * on 261212.
     */
    @Test
    void aFileOfOnlyCommentsAndBlankLinesLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("comments.txt", "# a comment\n\n   \n# another\n").items().size());
    }

    /**
     * The first {@code name:} line is shapes 0 whatever else is in the file ({@code shapes->sidx =
     * z_info->shape_max++}), and the lone shapes is also the last, so the list holds only it.
     *
     * <p>Function aSingleShapeHoldsSidxZeroAsInC coded on 261212, commented in full on 261212.
     */
    @Test
    void aSingleShapeHoldsSidxZeroAsInC() throws IOException {
        List<PlayerShape> shapes = load("one.txt", shape("only", "combat:1:2:3\n")).items();

        assertEquals(1, shapes.size());
        assertEquals(0, shapes.getFirst().getShapeIndex());
    }

    /**
     * A three-shapes file with distinct names shows the list reversed and each {@code sidx} counted
     * up in file order: C numbers a shapes when {@code parse_shape_name} runs, and pushes it on the head.
     *
     * <p>Function threeShapesAreReversedAndNumberedInFileOrderAsInC coded on 261212, commented in full
     * on 261212.
     */
    @Test
    void threeShapesAreReversedAndNumberedInFileOrderAsInC() throws IOException {
        List<PlayerShape> shapes = load("three.txt",
                shape("a", "") + shape("b", "") + shape("c", "")).items();

        assertEquals(List.of("c", "b", "a"), shapes.stream().map(PlayerShape::getName).toList());
        assertEquals(List.of(2, 1, 0), shapes.stream().map(PlayerShape::getShapeIndex).toList());
    }

    // ---- The nine shipped shapes against shape.txt -----------------------
    //
    // Expected values are read off the upstream lib/gamedata/shape.txt, not off the Java output.

    private record Row(String name, int toh, int tod, int toa,
                       Map<PlayerSkill, Integer> skills,
                       List<ObjectFlag> objectFlags, List<PlayerFlag> playerFlags,
                       Map<ObjectModifier, Integer> mods, Map<ElementEnum, Integer> resists,
                       List<String> blows, int effects) {
    }

    private static final List<Row> TABLE = List.of(
            new Row("normal", 0, 0, 0, Map.of(), List.of(), List.of(), Map.of(), Map.of(),
                    List.of(), 0),
            new Row("fox", -3, -3, 3, Map.of(),
                    List.of(ObjectFlag.OF_FEATHER, ObjectFlag.OF_FREE_ACT), List.of(),
                    Map.of(ObjectModifier.OM_STR, -3, ObjectModifier.OM_STEALTH, 5,
                            ObjectModifier.OM_BLOWS, 1, ObjectModifier.OM_MOVES, 1),
                    Map.of(), List.of("bite", "claw"), 0),
            new Row("Pukel-man", 0, 5, 20, Map.of(PlayerSkill.SKILL_SAVE, 20),
                    List.of(ObjectFlag.OF_SUST_STR, ObjectFlag.OF_SUST_CON, ObjectFlag.OF_PROT_STUN,
                            ObjectFlag.OF_REGEN, ObjectFlag.OF_HOLD_LIFE),
                    List.of(PlayerFlag.PF_ROCK),
                    Map.of(ObjectModifier.OM_STR, 4, ObjectModifier.OM_CON, 4,
                            ObjectModifier.OM_STEALTH, -2, ObjectModifier.OM_SPEED, -5,
                            ObjectModifier.OM_DAM_RED, 10),
                    Map.of(ElementEnum.ELEM_POIS, 3, ElementEnum.ELEM_SHARD, 1),
                    List.of("punch", "crush", "thump", "strike"), 2),
            new Row("bear", 15, 15, 5,
                    Map.of(PlayerSkill.SKILL_DISARM_PHYS, -5, PlayerSkill.SKILL_DISARM_MAGIC, -10,
                            PlayerSkill.SKILL_TO_HIT_MELEE, 10),
                    List.of(ObjectFlag.OF_PROT_FEAR), List.of(),
                    Map.of(ObjectModifier.OM_STR, 3, ObjectModifier.OM_INT, -2,
                            ObjectModifier.OM_CON, 2, ObjectModifier.OM_INFRA, 1,
                            ObjectModifier.OM_STEALTH, -3, ObjectModifier.OM_BLOWS, 1),
                    Map.of(), List.of("cuff", "clout", "claw", "hit", "hit", "swipe", "slash"), 0),
            new Row("eagle", 5, 0, 10, Map.of(),
                    List.of(ObjectFlag.OF_SUST_WIS, ObjectFlag.OF_PROT_BLIND, ObjectFlag.OF_PROT_CONF,
                            ObjectFlag.OF_PROT_FEAR, ObjectFlag.OF_SEE_INVIS, ObjectFlag.OF_FREE_ACT,
                            ObjectFlag.OF_TRAP_IMMUNE),
                    List.of(), Map.of(ObjectModifier.OM_MOVES, 3), Map.of(),
                    List.of("peck", "claw", "claw", "strike", "tear"), 0),
            new Row("bat", 0, -10, 10, Map.of(),
                    List.of(ObjectFlag.OF_FEATHER, ObjectFlag.OF_SEE_INVIS, ObjectFlag.OF_PROT_BLIND),
                    List.of(),
                    Map.of(ObjectModifier.OM_SPEED, 3, ObjectModifier.OM_STEALTH, 3,
                            ObjectModifier.OM_INFRA, 5),
                    Map.of(), List.of("bite", "scratch"), 1),
            new Row("warg", 5, 5, 0, Map.of(), List.of(), List.of(),
                    Map.of(ObjectModifier.OM_BLOWS, 2), Map.of(),
                    List.of("bite", "bite", "claw", "tear"), 3),
            new Row("vampire", 3, 3, -5, Map.of(),
                    List.of(ObjectFlag.OF_SEE_INVIS, ObjectFlag.OF_HOLD_LIFE), List.of(),
                    Map.of(ObjectModifier.OM_LIGHT, -1, ObjectModifier.OM_STEALTH, 5,
                            ObjectModifier.OM_INFRA, 5, ObjectModifier.OM_SPEED, 5),
                    Map.of(), List.of("bite"), 2),
            new Row("werewolf", 5, 5, 0, Map.of(), List.of(ObjectFlag.OF_REGEN), List.of(),
                    Map.of(ObjectModifier.OM_BLOWS, 1, ObjectModifier.OM_MOVES, 1), Map.of(),
                    List.of("bite", "bite", "slash", "tear"), 3));

    /** The varargs {@code Flag} constructor refuses an empty list, so the empty set is built by hand. */
    private static <E extends Enum<E>> Flag<E> flagsOf(Class<E> type, List<E> flags) {
        Flag<E> result = new Flag<>(type);
        flags.forEach(result::on);
        return result;
    }

    @Test
    void everyShippedShapeAgreesWithTheUpstreamFile() throws IOException {
        List<PlayerShape> shapes = new ShapeReader().parseWithResults(REAL_FILE).items();

        assertEquals(TABLE.size(), shapes.size());
        for (int i = 0; i < TABLE.size(); i++) {
            Row row = TABLE.get(i);
            // TABLE is in file order; the list is in C's reverse order.
            PlayerShape got = shapes.get(TABLE.size() - 1 - i);
            String at = row.name();

            assertEquals(row.name(), got.getName(), at);
            assertEquals(i, got.getShapeIndex(), at + " sidx");
            assertEquals(row.toh(), got.getToHit(), at + " to-h");
            assertEquals(row.tod(), got.getToDam(), at + " to-d");
            assertEquals(row.toa(), got.getToAc(), at + " to-a");
            assertEquals(allEightSkills(row.skills()), got.getSkills(), at + " skills");
            assertTrue(got.getFlags().isEqual(flagsOf(ObjectFlag.class, row.objectFlags())), at + " obj-flags");
            assertTrue(got.getPflags().isEqual(flagsOf(PlayerFlag.class, row.playerFlags())), at + " player-flags");
            assertEquals(row.mods(), got.getObjectValueModifiers(), at + " modifiers");
            assertEquals(row.resists().keySet(), got.getElementValueModifiers().keySet(), at + " elements");
            row.resists().forEach((element, level) -> assertEquals(level,
                    got.getElementValueModifiers().get(element).getResLevel(), at + " " + element));
            // parse_shape_blow pushes on the head of the chain, so C holds the blow: lines reversed.
            assertEquals(row.blows().reversed(), got.getPlayerBlow().stream().map(PlayerBlow::getBlowName).toList(),
                    at + " blows");
            assertEquals(row.blows().size(), got.getNumBlows(), at + " num_blows");
            assertEquals(row.effects(), got.getEffect().size(), at + " effects");
        }
    }

    // ---- Repeated directives: what C's handlers overwrite and what they accumulate ----

    @Test
    void aRepeatedCombatOrSkillLineKeepsTheLastValueAsCDoes() throws IOException {
        // parse_shape_combat and parse_shape_skill_dig assign, so the second line wins.
        PlayerShape s = load("repeat.txt", shape("r",
                "combat:1:1:1\ncombat:2:3:4\nskill-dig:1\nskill-dig:7\n")).items().get(0);

        assertEquals(2, s.getToHit());
        assertEquals(3, s.getToDam());
        assertEquals(4, s.getToAc());
        assertEquals(7, s.getSkills().get(PlayerSkill.SKILL_DIGGING));
    }

    @Test
    void repeatedFlagAndValuesLinesAccumulate() throws IOException {
        // The flag handlers OR into shapes->flags and the values handler writes by index.
        PlayerShape s = load("accumulate.txt", shape("acc",
                "obj-flags:REGEN\nobj-flags:FREE_ACT\nplayer-flags:ROCK\n"
                        + "values:STR[1]\nvalues:INT[2] | RES_FIRE[1]\n")).items().get(0);

        assertTrue(s.getFlags().has(ObjectFlag.OF_REGEN));
        assertTrue(s.getFlags().has(ObjectFlag.OF_FREE_ACT));
        assertTrue(s.getPflags().has(PlayerFlag.PF_ROCK));
        assertEquals(Map.of(ObjectModifier.OM_STR, 1, ObjectModifier.OM_INT, 2), s.getObjectValueModifiers());
        assertEquals(1, s.getElementValueModifiers().get(ElementEnum.ELEM_FIRE).getResLevel());
    }

    @Test
    void aValueNamedTwiceKeepsTheLastAsCDoes() throws IOException {
        PlayerShape s = load("dup-key.txt", shape("d", "values:STR[1] | STR[2]\n"))
                .items().get(0);

        assertEquals(2, s.getObjectValueModifiers().get(ObjectModifier.OM_STR));
    }

    @Test
    void negativeCombatAndSkillFiguresAreAccepted() throws IOException {
        // parser_getint takes a leading minus; the shipped bear and bat rely on it.
        PlayerShape s = load("neg.txt", shape("n", "combat:-5:-3:2\nskill-dig:-10\n"))
                .items().get(0);

        assertEquals(-5, s.getToHit());
        assertEquals(-3, s.getToDam());
        assertEquals(2, s.getToAc());
        assertEquals(-10, s.getSkills().get(PlayerSkill.SKILL_DIGGING));
    }

    @Test
    void anExplicitZeroSkillIsKept() throws IOException {
        PlayerShape s = load("zero.txt", shape("z", "skill-dig:0\n")).items().get(0);

        assertEquals(0, s.getSkills().get(PlayerSkill.SKILL_DIGGING));
    }

    // ---- The first bad shapes ends the load, so a later good one is never returned ----

    @Test
    void aBadShapeEndsTheLoadBeforeTheNextOneIsBuilt() {
        // The bad shape starts on line 1; the good one after it on line 3 is never reached.
        DataFileParseException e = loadFails("one-bad.txt", shape("bad", "obj-flags:NOTAFLAG\n") + shape("good", "combat:1:2:3\n"));

        assertTrue(e.getMessage().contains("Shape starting at line: 1"), e::getMessage);
    }

    /**
     * A bad flag or value is reported against its shape's {@code name:} line. C
     * ({@code parse_file_quit_not_found}) reports the line the fault is on, which is line 6 here. The
     * bad shape is the second in the file, so the number is not just the first line. Parked in
     * {@code docs/Parked.md}.
     *
     * <p>Function aBadNameIsReportedAtTheNameLineHereWhereCReportsItsOwnLine coded on 261222, commented
     * in full on 261222.
     */
    @Test
    void aBadNameIsReportedAtTheNameLineHereWhereCReportsItsOwnLine() {
        for (String bad : List.of("obj-flags:NOTAFLAG", "player-flags:NOTREAL", "values:NOTAMOD[1]",
                "values:RES_NOTREAL[1]")) {
            DataFileParseException e = loadFails("late-bad.txt", "# a comment\n" + shape("good", "combat:1:2:3\n")
                    + shape("bad", "combat:1:2:3\n" + bad + "\n"));

            assertTrue(e.getMessage().contains("Shape starting at line: 4 "), e::getMessage);
        }
    }

    /**
     * {@code parse_shape_values} takes the entries left to right and stops at the first that names
     * nothing, so of two bad names the first on the line is the one refused.
     *
     * <p>Function theFirstBadValuesNameOnTheLineIsTheOneRefusedAsInC coded on 261222, commented in full
     * on 261222.
     */
    @Disabled("Parked 261222 in docs/Parked.md: ShapeGrammar.g4 collects values: in a HashMap, so file order is lost")
    @Test
    void theFirstBadValuesNameOnTheLineIsTheOneRefusedAsInC() {
        for (List<String> names : List.of(List.of("BOGUS", "WRONG"), List.of("WRONG", "BOGUS"))) {
            DataFileParseException e = loadFails("two-bad.txt",
                    shape("a", "values:" + names.get(0) + "[1] | " + names.get(1) + "[2]\n"));

            assertTrue(e.getMessage().contains("value: " + names.get(0)), e::getMessage);
        }
    }

    /**
     * C's {@code obj_mods} table holds the bare names and {@code grab_int_value} compares with
     * {@code streq}, so {@code OM_STR} names nothing and the load stops, wherever it falls on the line.
     *
     * <p>Function aPrefixedModifierNameIsRefusedAsInC coded on 261222, commented in full on 261222.
     */
    @Test
    void aPrefixedModifierNameIsRefusedAsInC() {
        for (String values : List.of("OM_STR[1]", "OM_STR[1] | STR[2]", "STR[1] | OM_STR[2]")) {
            DataFileParseException e = loadFails("om-prefix.txt", shape("a", "values:" + values + "\n"));

            assertTrue(e.getMessage().contains("illegal object modifier name value: OM_STR"), e::getMessage);
        }
    }

    @Test
    void anOversizedFigureClampsToIntMaxWhereCWraps() throws IOException {
        // parser_getint stores strtol's long in an int, so C wraps: 99999999999 is 1215752191 on a
        // 64-bit long. ParseUtils clamps to Integer.MAX_VALUE instead and raises no error.
        PlayerShape s = load("huge.txt", shape("h", "skill-dig:99999999999\n")).items().get(0);

        assertEquals(Integer.MAX_VALUE, s.getSkills().get(PlayerSkill.SKILL_DIGGING));
    }

    @Test
    void anUnknownEffectStopsTheLoad() {
        // grab_effect_data's error from parse_shape_effect ends the C load. The name line is
        // line 1 and the effect line 2, which is the line the message names.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-effect.txt",
                shape("e", "effect:NOTANEFFECT\n")));

        assertTrue(e.getMessage().contains("Effect starting at line: 2"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal element value: NOTANEFFECT"), e::getMessage);
    }

    @Test
    void aNonNumericResistanceLevelIsAHardErrorHere() throws IOException {
        // The value lexer takes only an integer inside the brackets, so this never reaches the assembler.
        assertThrows(ParseCancellationException.class, () -> load("res-x.txt", shape("r", "values:RES_FIRE[x]\n")));

    }

    // ---- Where the grammar and assembler differ from C (docs/grammar_issues.md, docs/Assembler_Issues.md) ----

    @Test
    void anEmptyFileLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("empty.txt", "").items().size());
    }

    // ---- Flag and value lists: C's strtok(s, " |") separator (Stage 7d) ----

    /**
     * The separators C's {@code strtok(s, " |")} collapses: any run of blanks and bars, a single
     * blank included, splits two names. {@code parse_shape_obj_flags}, {@code parse_shape_play_flags}
     * and {@code parse_shape_values} in {@code init.c} all split this way.
     *
     * <p>Field SEPARATORS coded on 261120, commented in full on 261120.
     */
    private static final List<String> SEPARATORS = List.of(" ", "    ", "|", " |", "| ", " | ", "  |  ",
            "||", " | | ", "| |", " |  | ");

    /**
     * Runs of blanks and bars with no name in them, which {@code strtok} skips at either end of a list.
     *
     * <p>Field DELIMITER_RUNS coded on 261120, commented in full on 261120.
     */
    private static final List<String> DELIMITER_RUNS = List.of(" ", "|", " | ", "||", " | | ", "|  |");

    /**
     * Loads one shapes whose only line is {@code line}, which carries its own line end (or none, for a
     * last line with no final newline).
     *
     * <p>Function shapeWith coded on 261120, commented in full on 261120.
     *
     * @param line the body line, with its line end if it has one
     * @return the one shapes loaded
     * @throws IOException if the temporary file cannot be written
     */
    private PlayerShape shapeWith(String line) throws IOException {
        return load("list.txt", shape("list", line)).items().get(0);
    }

    /**
     * {@code obj-flags} and {@code player-flags} are {@code ?str} in {@code init_parse_shape}, so a bare
     * line has no value and the handlers return {@code PARSE_ERROR_NONE} with no flags set. Checked with
     * a newline after the line and as the last line of the file.
     *
     * <p>Function aBareFlagLineLoadsWithNoFlagsAsInC coded on 261120, commented in full on 261120;
     * replaces the pin anEmptyFlagLineIsAHardErrorWhereCTakesAnOptionalString.
     */
    @Test
    void aBareFlagLineLoadsWithNoFlagsAsInC() throws IOException {
        for (String end : List.of("\n", "")) {
            assertTrue(shapeWith("obj-flags:" + end).getFlags().isEmpty(), () -> "end=" + end.replace("\n", "\\n"));
            assertTrue(shapeWith("player-flags:" + end).getPflags().isEmpty(), () -> "end=" + end.replace("\n", "\\n"));
        }
    }

    /**
     * Every run in {@link #SEPARATORS}, a single blank included, splits two flag names on
     * {@code obj-flags:} and on {@code player-flags:}.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesShapeFlagsAsInC coded on 261120, commented in full on
     * 261120; replaces the pin namesSeparatedBySpacesAreAHardErrorWhereCSplitsOnSpaceAndBar.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesShapeFlagsAsInC() throws IOException {
        for (String sep : SEPARATORS) {
            Flag<ObjectFlag> of = shapeWith("obj-flags:REGEN" + sep + "FREE_ACT\n").getFlags();
            assertTrue(of.has(ObjectFlag.OF_REGEN) && of.has(ObjectFlag.OF_FREE_ACT), () -> "sep=[" + sep + "]");

            Flag<PlayerFlag> pf = shapeWith("player-flags:SEE_ORE" + sep + "KNOW_ZAPPER\n").getPflags();
            assertTrue(pf.has(PlayerFlag.PF_SEE_ORE) && pf.has(PlayerFlag.PF_KNOW_ZAPPER), () -> "sep=[" + sep + "]");
        }
    }

    /**
     * Every run in {@link #SEPARATORS} splits two {@code values:} entries, a modifier pair and an
     * element pair alike.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesShapeValuesAsInC coded on 261120, commented in full on
     * 261120; replaces the values half of the pin namesSeparatedBySpacesAreAHardErrorWhereCSplitsOnSpaceAndBar.
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesShapeValuesAsInC() throws IOException {
        for (String sep : SEPARATORS) {
            PlayerShape mods = shapeWith("values:STR[1]" + sep + "INT[2]\n");
            assertEquals(Map.of(ObjectModifier.OM_STR, 1, ObjectModifier.OM_INT, 2), mods.getObjectValueModifiers(),
                    () -> "sep=[" + sep + "]");

            PlayerShape res = shapeWith("values:RES_ACID[1]" + sep + "RES_FIRE[2]\n");
            assertEquals(1, res.getElementValueModifiers().get(ElementEnum.ELEM_ACID).getResLevel(), () -> "sep=[" + sep + "]");
            assertEquals(2, res.getElementValueModifiers().get(ElementEnum.ELEM_FIRE).getResLevel(), () -> "sep=[" + sep + "]");
        }
    }

    @Test
    void aBarWithNoBlanksAroundItIsAccepted() throws IOException {
        PlayerShape s = load("tight.txt", shape("t", "obj-flags:REGEN|FREE_ACT\nvalues:STR[1]|INT[2]\n"))
                .items().get(0);

        assertTrue(s.getFlags().has(ObjectFlag.OF_REGEN));
        assertTrue(s.getFlags().has(ObjectFlag.OF_FREE_ACT));
        assertEquals(Map.of(ObjectModifier.OM_STR, 1, ObjectModifier.OM_INT, 2), s.getObjectValueModifiers());
    }

    /**
     * {@code strtok} skips delimiters before the first name and finds nothing after the last, so a
     * leading or trailing run in {@link #DELIMITER_RUNS} changes nothing on any of the three lists. The
     * upstream {@code shape.txt} bear line, {@code values: STR[3] | ...}, has this shapes.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnEveryShapeListLoadsAsInC coded on 261120, commented in
     * full on 261120; replaces the pin aBlankAfterValuesColonIsAHardErrorWhereCSkipsIt.
     */
    @Test
    void aLeadingOrTrailingDelimiterOnEveryShapeListLoadsAsInC() throws IOException {
        for (String run : DELIMITER_RUNS) {
            for (String line : List.of("obj-flags:" + run + "REGEN\n", "obj-flags:REGEN" + run + "\n")) {
                Flag<ObjectFlag> of = shapeWith(line).getFlags();
                assertTrue(of.has(ObjectFlag.OF_REGEN), line);
            }
            for (String line : List.of("player-flags:" + run + "SEE_ORE\n", "player-flags:SEE_ORE" + run + "\n")) {
                Flag<PlayerFlag> pf = shapeWith(line).getPflags();
                assertTrue(pf.has(PlayerFlag.PF_SEE_ORE), line);
            }
            for (String line : List.of("values:" + run + "STR[3]\n", "values:STR[3]" + run + "\n")) {
                assertEquals(Map.of(ObjectModifier.OM_STR, 3), shapeWith(line).getObjectValueModifiers(), line);
            }
        }
    }

    /**
     * A list of delimiters and no name has a value, so the handler runs, {@code strtok} finds no token,
     * and it returns {@code PARSE_ERROR_NONE} with nothing set. This holds for the required
     * {@code values} as well as the two {@code ?str} flag lists.
     *
     * <p>Function aDelimiterOnlyShapeListLoadsEmptyAsInC coded on 261120, commented in full on 261120.
     */
    @Test
    void aDelimiterOnlyShapeListLoadsEmptyAsInC() throws IOException {
        for (String run : DELIMITER_RUNS) {
            assertTrue(shapeWith("obj-flags:" + run + "\n").getFlags().isEmpty(), () -> "run=[" + run + "]");
            assertTrue(shapeWith("player-flags:" + run + "\n").getPflags().isEmpty(), () -> "run=[" + run + "]");

            PlayerShape s = shapeWith("values:" + run + "\n");
            assertTrue(s.getObjectValueModifiers().isEmpty(), () -> "run=[" + run + "]");
            assertTrue(s.getElementValueModifiers().isEmpty(), () -> "run=[" + run + "]");
        }
    }

    /**
     * {@code file_getl} hands {@code parse_file} an unterminated last line, which parses as if it had a
     * newline. Each list, split by a blank, a bar or a run of both, and a {@code values:} line ending in a
     * delimiter run, all load as the last line of the file.
     *
     * <p>Function aShapeListLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in full on 261120.
     */
    @Test
    void aShapeListLineWithNoFinalNewlineLoadsAsInC() throws IOException {
        for (String sep : List.of(" ", " | ", " | | ")) {
            Flag<ObjectFlag> of = shapeWith("obj-flags:REGEN" + sep + "FREE_ACT").getFlags();
            assertTrue(of.has(ObjectFlag.OF_REGEN) && of.has(ObjectFlag.OF_FREE_ACT), () -> "sep=[" + sep + "]");

            Flag<PlayerFlag> pf = shapeWith("player-flags:SEE_ORE" + sep + "KNOW_ZAPPER").getPflags();
            assertTrue(pf.has(PlayerFlag.PF_SEE_ORE) && pf.has(PlayerFlag.PF_KNOW_ZAPPER), () -> "sep=[" + sep + "]");

            assertEquals(Map.of(ObjectModifier.OM_STR, 1, ObjectModifier.OM_INT, 2),
                    shapeWith("values:STR[1]" + sep + "INT[2]").getObjectValueModifiers(), () -> "sep=[" + sep + "]");
        }
        for (String run : DELIMITER_RUNS) {
            assertEquals(Map.of(ObjectModifier.OM_STR, 1), shapeWith("values:STR[1]" + run).getObjectValueModifiers(),
                    () -> "run=[" + run + "]");
        }
    }

    /**
     * {@code values} is a required {@code str} in {@code init_parse_shape}, so {@code parser_parse}
     * refuses a bare {@code values:} with {@code PARSE_ERROR_MISSING_FIELD}. The Java loads it with no
     * entries, with a newline after it or as the last line of the file. Parked in {@code docs/Parked.md}
     * (the bare-against-blank item).
     *
     * <p>Function aBareValuesLineLoadsWithNoValuesHereWhereCRefusesIt coded on 261120, commented in full
     * on 261120.
     */
    @Test
    void aBareValuesLineLoadsWithNoValuesHereWhereCRefusesIt() throws IOException {
        for (String end : List.of("\n", "")) {
            PlayerShape s = shapeWith("values:" + end);
            assertTrue(s.getObjectValueModifiers().isEmpty(), () -> "end=" + end.replace("\n", "\\n"));
            assertTrue(s.getElementValueModifiers().isEmpty(), () -> "end=" + end.replace("\n", "\\n"));
        }
    }

    // ---- The number inside a values: bracket (find_value_arg in datafile.c: strtol, base 10) ----

    @Test
    void aValuesFigureIsReadInBaseTenWithOrWithoutASign() throws IOException {
        // strtol(..., 10): +3 is 3, and a leading 0 is NOT octal (010 is ten, 08 is eight).
        PlayerShape s = load("dec.txt", shape("d", "values:STR[+3] | INT[010] | WIS[08] | DEX[-0] | RES_FIRE[+1]\n"))
                .items().get(0);

        assertEquals(Map.of(ObjectModifier.OM_STR, 3, ObjectModifier.OM_INT, 10,
                ObjectModifier.OM_WIS, 8, ObjectModifier.OM_DEX, 0), s.getObjectValueModifiers());
        assertEquals(1, s.getElementValueModifiers().get(ElementEnum.ELEM_FIRE).getResLevel());
    }

    @Test
    void aHexValuesFigureIsAHardErrorAsInC() throws IOException {
        // strtol base 10 stops at the 'x' in 0x10, and find_value_arg then finds no ']' there, so C refuses
        // the token. The lexer takes decimal digits only: it used to lex 0x10 and the assembler read it as 0.
        assertThrows(ParseCancellationException.class, () -> load("hex-l.txt", shape("a", "values:STR[0x10]\n")));
        assertThrows(ParseCancellationException.class, () -> load("hex-u.txt", shape("a", "values:STR[0X10]\n")));
        assertThrows(ParseCancellationException.class, () -> load("hex-r.txt", shape("a", "values:RES_FIRE[0x1]\n")));
    }

    @Test
    void aLetterOnlyValuesFigureIsAHardErrorAsInC() throws IOException {
        // No digit at all: strtol stops on the 'a', which is not ']'. It used to reach parseIntString.
        assertThrows(ParseCancellationException.class, () -> load("abc.txt", shape("a", "values:STR[ab]\n")));
        assertThrows(ParseCancellationException.class, () -> load("abc-u.txt", shape("a", "values:STR[FF]\n")));
    }

    @Test
    void textAfterTheFigureInsideTheBracketIsAHardErrorAsInC() throws IOException {
        // *tc != ']' in find_value_arg: "3x" and "3 " both leave strtol on a character that is not ']'.
        assertThrows(ParseCancellationException.class, () -> load("3x.txt", shape("a", "values:STR[3x]\n")));
        assertThrows(ParseCancellationException.class, () -> load("3sp.txt", shape("a", "values:STR[3 ]\n")));
    }

    @Test
    void anUnclosedOrMissingBracketIsAHardErrorAsInC() throws IOException {
        // No '[' (find_value_arg returns false) and no ']' (*tc is the end of the string).
        assertThrows(ParseCancellationException.class, () -> load("no-open.txt", shape("a", "values:STR\n")));
        assertThrows(ParseCancellationException.class, () -> load("no-close.txt", shape("a", "values:STR[3\n")));
    }

    /**
     * {@code find_value_arg} in {@code datafile.c} needs a {@code '['} in the token, reads the number
     * with {@code strtol}, and refuses unless the character {@code strtol} stops at is {@code ']'}.
     * {@code STR 1} is split by {@code strtok} into {@code STR} and {@code 1}, neither of which has a
     * {@code '['}. Each is checked with a newline after it and as the last line of the file, and as the
     * second entry on the line as well as the first.
     *
     * <p>Function aValueWithAMissingOrDoubledBracketIsRefusedAsInC coded on 261120, commented in full on
     * 261120.
     */
    @Test
    void aValueWithAMissingOrDoubledBracketIsRefusedAsInC() {
        for (String value : List.of("STR[1", "STR[[1]]", "STR1", "STR1]", "STR 1")) {
            for (String line : List.of("values:" + value, "values:INT[2] | " + value)) {
                for (String end : List.of("\n", "")) {
                    assertThrows(ParseCancellationException.class, () -> shapeWith(line + end),
                            () -> line + " end=" + end.replace("\n", "\\n"));
                }
            }
        }
    }

    /**
     * {@code find_value_arg}: {@code strtol("]")} converts nothing and leaves its end pointer on the
     * {@code ']'}, so the check passes and C stores 0, for a modifier and for an element's
     * {@code res_level} alike. Each {@code []} is 0 wherever it falls on the line and does not take the
     * number of the entry before it, and a later {@code STR[]} overwrites an earlier {@code STR[1]}.
     *
     * <p>Function anEmptyValuesBracketLoadsAsZeroAsInC coded on 261120, commented in full on 261120;
     * replaces the pin anEmptyValuesBracketIsAHardErrorHereWhereCReadsZero.
     */
    @Test
    void anEmptyValuesBracketLoadsAsZeroAsInC() throws IOException {
        Map<String, Map<ObjectModifier, Integer>> mods = Map.of(
                "STR[]", Map.of(ObjectModifier.OM_STR, 0),
                " STR[]", Map.of(ObjectModifier.OM_STR, 0),
                "| STR[]", Map.of(ObjectModifier.OM_STR, 0),
                "STR[] | INT[2]", Map.of(ObjectModifier.OM_STR, 0, ObjectModifier.OM_INT, 2),
                "STR[1] | INT[5] | CON[]",
                Map.of(ObjectModifier.OM_STR, 1, ObjectModifier.OM_INT, 5, ObjectModifier.OM_CON, 0),
                "STR[1] | INT[] | CON[3]",
                Map.of(ObjectModifier.OM_STR, 1, ObjectModifier.OM_INT, 0, ObjectModifier.OM_CON, 3),
                "STR[1] | STR[]", Map.of(ObjectModifier.OM_STR, 0));

        for (Map.Entry<String, Map<ObjectModifier, Integer>> c : mods.entrySet()) {
            for (String end : List.of("\n", "")) {
                assertEquals(c.getValue(), shapeWith("values:" + c.getKey() + end).getObjectValueModifiers(),
                        () -> c.getKey() + " end=" + end.replace("\n", "\\n"));
            }
        }
        for (String end : List.of("\n", "")) {
            PlayerShape s = shapeWith("values:RES_ACID[1] | RES_COLD[5] | RES_FIRE[]" + end);
            assertEquals(1, s.getElementValueModifiers().get(ElementEnum.ELEM_ACID).getResLevel());
            assertEquals(5, s.getElementValueModifiers().get(ElementEnum.ELEM_COLD).getResLevel());
            assertEquals(0, s.getElementValueModifiers().get(ElementEnum.ELEM_FIRE).getResLevel());
        }
    }

    @Test
    void aBlankBeforeAValuesFigureIsAHardErrorHereWhereCSkipsIt() throws IOException {
        // strtol skips leading white space, so STR[ 3] is STR with 3 in C.
        assertThrows(ParseCancellationException.class, () -> load("br-blank.txt", shape("a", "values:STR[ 3]\n")));
    }

    @Test
    void textAfterTheClosingBracketIsAHardErrorHereWhereCIgnoresIt() throws IOException {
        // find_value_arg never looks past the first ']' after the figure, so STR[3]x and STR[3]] are STR
        // with 3 in C. Neither VALUE_BREAK mode rule takes the extra text here.
        assertThrows(ParseCancellationException.class, () -> load("after-x.txt", shape("a", "values:STR[3]x\n")));
        assertThrows(ParseCancellationException.class, () -> load("after-br.txt", shape("a", "values:STR[3]]\n")));
    }

    @Test
    void aValuesFigureAtOrBeyondTheIntRangeIsKeptOrClampedWhereCRefusesIt() throws IOException {
        // find_value_arg refuses lv <= INT_MIN and lv >= INT_MAX, ending the C load. ParseUtils keeps
        // -2147483648 and 2147483647 as they are and clamps anything larger.
        PlayerShape s = load("range.txt", shape("r",
                "values:STR[2147483647] | INT[-2147483648] | WIS[99999999999]\n")).items().get(0);

        assertEquals(Integer.MAX_VALUE, s.getObjectValueModifiers().get(ObjectModifier.OM_STR));
        assertEquals(Integer.MIN_VALUE, s.getObjectValueModifiers().get(ObjectModifier.OM_INT));
        assertEquals(Integer.MAX_VALUE, s.getObjectValueModifiers().get(ObjectModifier.OM_WIS));
    }

    @Test
    void aPlusSignInAFigureIsReadAsStrtolReadsIt() throws IOException {
        // The effect block's number token takes '+' and the 0x prefix since 261112.
        PlayerShape combat = load("plus.txt", shape("a", "combat:+5:0:0\n")).items().get(0);
        PlayerShape skill = load("plus-skill.txt", shape("a", "skill-dig:+5\n")).items().get(0);
        PlayerShape hex = load("hex-skill.txt", shape("a", "skill-dig:0x10\n")).items().get(0);

        assertEquals(5, combat.getToHit());
        assertEquals(5, skill.getSkills().get(PlayerSkill.SKILL_DIGGING));
        assertEquals(16, hex.getSkills().get(PlayerSkill.SKILL_DIGGING));
    }

    @Test
    void aBlankBeforeAFigureIsAHardErrorWhereStrtolSkipsIt() throws IOException {
        // Accepted deviation (261112): a blank before a number is a lexer error, strtol skips it.
        assertThrows(ParseCancellationException.class, () -> load("blank-skill.txt", shape("a", "skill-dig: 5\n")));
        assertThrows(ParseCancellationException.class, () -> load("blank-combat.txt", shape("a", "combat: 1 : 2 : 3\n")));
    }

    @Test
    void anEffectMessageBeforeTheFirstEffectIsDroppedAsInC() throws Exception {
        // The upstream werewolf record opens its effects with an effect-msg line; parse_shape_effect_msg
        // returns PARSE_ERROR_NONE when shapes->effect is NULL. The shipped copy moves that line down.
        ParseResult<PlayerShape> r = load("msg-first.txt", shape("w",
                "effect-msg:taking form\neffect:DAMAGE\ndice:5\n"));

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertNull(EffectProbe.message(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void effectYxThenDiceOnTheSameEffectBothLoadAsInC() throws Exception {
        // C: parse_shape_effect_yx and parse_shape_dice both act on the last effect.
        ParseResult<PlayerShape> r = load("yx-dice.txt", shape("w", "effect:DAMAGE\neffect-yx:1:2\ndice:5\n"));

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("1,2,5", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    /**
     * C ({@code parse_shape_dice}) frees the last effect's old dice and installs the new one, so a
     * second {@code dice:} on one effect replaces the first.
     *
     * <p>Function aSecondDiceLineOnOneEffectReplacesTheFirstAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void aSecondDiceLineOnOneEffectReplacesTheFirstAsInC() throws Exception {
        ParseResult<PlayerShape> r = load("dice-twice.txt", shape("w", "effect:DAMAGE\ndice:5\ndice:6\n"));

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("0,0,6", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void diceThenEffectYxOnTheSameEffectBothLoadAsInC() throws Exception {
        ParseResult<PlayerShape> r = load("dice-yx.txt", shape("w", "effect:DAMAGE\ndice:5\neffect-yx:1:2\n"));

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("1,2,5", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void diceBeforeTheFirstEffectIsDroppedAsInC() throws Exception {
        // parse_shape_dice returns PARSE_ERROR_NONE when the shapes has no effect yet.
        ParseResult<PlayerShape> r = load("dice-first.txt", shape("w", "dice:5\neffect:DAMAGE\n"));

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("0,0,", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void effectYxAndExprBeforeTheFirstEffectAreDroppedAsInC() throws Exception {
        ParseResult<PlayerShape> r = load("yx-expr-first.txt", shape("w",
                "effect-yx:1:2\nexpr:B:PLAYER_LEVEL:+ 0\neffect:DAMAGE\n"));

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("0,0,", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void twoEffectMessagesOnOneEffectAreAppendedAsInC() throws Exception {
        // parse_shape_effect_msg uses string_append, so two lines join in C, with nothing between them.
        ParseResult<PlayerShape> r = load("msg-twice.txt", shape("w",
                "effect:DAMAGE\ndice:5\neffect-msg:one\neffect-msg:two\n"));

        assertEquals("onetwo", EffectProbe.message(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void anEffectMessageAfterAnotherDirectiveReachesTheLastEffectAsInC() throws Exception {
        // parse_shape_effect_msg acts on the last effect of the record wherever the line falls, so a
        // message after combat: lands on DAMAGE and the later effect gets none.
        ParseResult<PlayerShape> r = load("msg-late.txt", shape("w",
                "effect:DAMAGE\ndice:5\ncombat:1:2:3\neffect-msg:late\neffect:CURE:AFRAID\n"));

        List<?> effects = r.items().getFirst().getEffect();
        assertEquals(2, effects.size());
        assertEquals("late", EffectProbe.message(effects.get(0)));
        assertNull(EffectProbe.message(effects.get(1)));
    }

    @Test
    void theNoneAndMaxNamesAreRefusedForModifiersAndElementsAsInC() {
        // C's obj_mods table (list-stats.h then list-object-modifiers.h) and list_element_names
        // contain neither NONE nor MAX, so grab_int_value and grab_index_and_int fail and the
        // handler returns PARSE_ERROR_INVALID_VALUE.
        assertTrue(loadFails("mod-none.txt", shape("n", "values:NONE[1]\n"))
                .getMessage().contains("illegal object modifier name value: NONE"));
        assertTrue(loadFails("mod-max.txt", shape("n", "values:MAX[2]\n"))
                .getMessage().contains("illegal object modifier name value: MAX"));
        assertTrue(loadFails("res-none.txt", shape("n", "values:RES_NONE[1]\n"))
                .getMessage().contains("illegal element name value: RES_NONE"));
        assertTrue(loadFails("res-max.txt", shape("n", "values:RES_MAX[2]\n"))
                .getMessage().contains("illegal element name value: RES_MAX"));
    }

    // ---- Order and shapes of what is built --------------------------------

    @Test
    void blowsAreHeldInReverseFileOrderAsCPushesThemOnTheHead() throws IOException {
        // parse_shape_blow sets blow->next = shapes->blows; shapes->blows = blow. player-attack.c walks
        // `choice` steps from the head, so index 0 is the LAST blow: line and index 2 the first.
        PlayerShape s = load("blow-order.txt", shape("b", "blow:hit\nblow:bite\nblow:claw\n"))
                .items().get(0);

        assertEquals(List.of("claw", "bite", "hit"),
                s.getPlayerBlow().stream().map(PlayerBlow::getBlowName).toList());
        assertEquals(3, s.getNumBlows());
    }

    @Test
    void aRepeatedBlowKeepsEachOccurrenceInReverseOrder() throws IOException {
        // num_blows++ per line, so a repeated verb counts twice and is picked twice as often.
        PlayerShape s = load("blow-dup.txt", shape("b", "blow:hit\nblow:bite\nblow:hit\n"))
                .items().get(0);

        assertEquals(List.of("hit", "bite", "hit"),
                s.getPlayerBlow().stream().map(PlayerBlow::getBlowName).toList());
        assertEquals(3, s.getNumBlows());
    }

    @Test
    void aShapeWithNoSkillLinesHoldsAllEightSkillsAtZero() throws IOException {
        // C's zero-filled struct holds 0 for every skill a shapes does not name.
        PlayerShape s = load("no-skills.txt", shape("n", "combat:1:2:3\n")).items().get(0);

        assertEquals(allEightSkills(Map.of()), s.getSkills());
    }

    @Test
    void eachSkillLineLandsOnItsOwnSkill() throws IOException {
        // The eight handlers write skills[SKILL_DISARM_PHYS], _DISARM_MAGIC, _SAVE, _STEALTH, _SEARCH,
        // _TO_HIT_MELEE, _TO_HIT_THROW and _DIGGING; distinct figures show none is crossed.
        PlayerShape s = load("skills.txt", shape("n",
                "skill-disarm-phys:1\nskill-disarm-magic:2\nskill-save:3\nskill-stealth:4\n"
                        + "skill-search:5\nskill-melee:6\nskill-throw:7\nskill-dig:8\n")).items().get(0);

        assertEquals(Map.of(PlayerSkill.SKILL_DISARM_PHYS, 1, PlayerSkill.SKILL_DISARM_MAGIC, 2,
                PlayerSkill.SKILL_SAVE, 3, PlayerSkill.SKILL_STEALTH, 4, PlayerSkill.SKILL_SEARCH, 5,
                PlayerSkill.SKILL_TO_HIT_MELEE, 6, PlayerSkill.SKILL_TO_HIT_THROW, 7,
                PlayerSkill.SKILL_DIGGING, 8), s.getSkills());
    }

    @Test
    void combatFiguresLandOnToHitToDamageAndToAcInTheOrderCReadsThem() throws IOException {
        // "combat int to-h int to-d int to-a": distinct figures show none is crossed.
        PlayerShape s = load("combat.txt", shape("n", "combat:1:2:3\n")).items().get(0);

        assertEquals(1, s.getToHit());
        assertEquals(2, s.getToDam());
        assertEquals(3, s.getToAc());
    }

    @Test
    void anUnsetResistanceIsAbsentWhereCHoldsLevelZero() throws IOException {
        // el_info[] is zero-filled in C, so an element the line does not name reads level 0; here
        // it is absent from the map and a named one carries its level, -1 (vulnerable) included.
        PlayerShape s = load("res.txt", shape("n", "values:RES_FIRE[-1] | RES_COLD[0]\n"))
                .items().get(0);

        assertEquals(-1, s.getElementValueModifiers().get(ElementEnum.ELEM_FIRE).getResLevel());
        assertEquals(0, s.getElementValueModifiers().get(ElementEnum.ELEM_COLD).getResLevel());
        assertFalse(s.getElementValueModifiers().containsKey(ElementEnum.ELEM_ACID));
    }

    @Test
    void aLowerCaseFlagOrValueNameFailsHereAsItDoesInC() throws IOException {
        // lookup_flag and grab_int_value compare with streq, so C rejects these too; here the lexer does.
        assertThrows(ParseCancellationException.class, () -> load("lc-flag.txt", shape("a", "obj-flags:regen\n")));
        assertThrows(ParseCancellationException.class, () -> load("lc-val.txt", shape("a", "values:str[1]\n")));
    }

    @Test
    void aDirectiveBeforeNameOrAnUnknownDirectiveIsAHardError() throws IOException {
        // C: PARSE_ERROR_MISSING_RECORD_HEADER and PARSE_ERROR_UNDEFINED_DIRECTIVE.
        assertThrows(ParseCancellationException.class, () -> load("before-name.txt", "combat:1:1:1\nname:a\n"));
        assertThrows(ParseCancellationException.class, () -> load("unknown-dir.txt", shape("a", "bogus:1\n")));
    }

    @Test
    void anIndentedDirectiveLoadsAsInC() throws IOException {
        // parser_parse skips leading white space, and the INDENT rule in CommentsAndEol does too.
        assertEquals(1, load("indent.txt", shape("a", "  combat:1:1:1\n")).items().size());
    }

    @Test
    void theShippedFileDiffersFromUpstreamInOneLineThatTheseTestsDependOn() throws IOException {
        // lib/gamedata/shape.txt drops the blank after "values:" on bear. Since 261120 the upstream form
        // loads as well (aLeadingOrTrailingDelimiterOnEveryShapeListLoadsAsInC), so the shipped line could
        // go back to it. The werewolf effect-msg is back in upstream order, above its first effect, where
        // C drops it and Java now does too.
        String text = Files.readString(Path.of(REAL_FILE));

        assertFalse(text.contains("values: "));
        assertTrue(text.indexOf("effect-msg:taking werewolf form") < text.indexOf("effect:PROJECT_LOS:TURN_ALL"));
    }

    /**
     * {@code parser_parse} converts an {@code int} field with {@code strtol} in base 0, so on the
     * {@code combat:} and {@code skill-*} lines a leading zero means octal, unlike a {@code values:}
     * figure.
     *
     * <p>Function combatAndSkillFiguresAreReadInBaseZeroAsInC coded on 261222, commented in full on
     * 261222.
     */
    @Test
    void combatAndSkillFiguresAreReadInBaseZeroAsInC() throws IOException {
        PlayerShape s = load("base0.txt", shape("a", "combat:010:-010:0x1f\nskill-save:010\nskill-dig:-0x10\n"))
                .items().get(0);

        assertEquals(8, s.getToHit());
        assertEquals(-8, s.getToDam());
        assertEquals(31, s.getToAc());
        assertEquals(8, s.getSkills().get(PlayerSkill.SKILL_SAVE));
        assertEquals(-16, s.getSkills().get(PlayerSkill.SKILL_DIGGING));
    }

    /**
     * C's tables hold the bare flag names only, so {@code OF_REGEN} and {@code PF_ROCK} stop its
     * load. The port takes the prefix as well, an accepted deviation.
     *
     * <p>Function aPrefixedFlagNameLoadsHereWhereCRefusesIt coded on 261222, commented in full on
     * 261222.
     */
    @Test
    void aPrefixedFlagNameLoadsHereWhereCRefusesIt() throws IOException {
        PlayerShape s = load("prefixed.txt", shape("a", "obj-flags:OF_REGEN\nplayer-flags:PF_ROCK\n"))
                .items().get(0);

        assertTrue(s.getFlags().has(ObjectFlag.OF_REGEN));
        assertTrue(s.getPflags().has(PlayerFlag.PF_ROCK));
    }
}
