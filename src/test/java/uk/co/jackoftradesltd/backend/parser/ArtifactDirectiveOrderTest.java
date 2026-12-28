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

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.objects.Artifact;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins what {@code ArtifactAssembler} does with a {@code weight:}, {@code cost:}, {@code act:},
 * {@code time:} or {@code graphics:} line that comes <em>before</em> the record's
 * {@code base-object:} line, against what C's {@code obj-init.c} does with it.
 *
 * <p>C acts on each line as it is read. Until a {@code base-object:} line has run,
 * {@code parse_artifact_name} has left the artifact's tval and sval at 0, so
 * {@code lookup_kind(a->tval, a->sval)} in {@code parse_artifact_weight}, {@code parse_artifact_cost},
 * {@code parse_artifact_act}, {@code parse_artifact_time} and {@code parse_artifact_graphics} finds a
 * kind with tval 0 and sval 0: either the zero-filled spare entry {@code finish_parse_object} leaves
 * at the end of {@code k_info}, or a tval-{@code none} kind from {@code object.txt}. Either is below
 * {@code z_info->ordinary_kind_max} and neither has {@code KF_INSTA_ART}. So in C:
 * <ul>
 *   <li>{@code weight:} and {@code cost:} set the artifact's figure and leave the later special kind
 *   alone, because the kind found is not special.</li>
 *   <li>{@code act:} and {@code time:} are kept by the artifact, because the tval is not
 *   {@code TV_LIGHT} yet.</li>
 *   <li>{@code graphics:} ends the load, {@code PARSE_ERROR_NOT_SPECIAL_ARTIFACT}.</li>
 * </ul>
 *
 * <p>The assembler is handed the whole record, with the line order gone, and applies every one of
 * those directives to the kind of the last {@code base-object:} line. So each test below pins the
 * Java answer, named {@code ...HereWhereC...}, and the matching test with the lines in the shipped
 * order pins the answer that both agree on. The difference is parked, not accepted, in
 * {@code docs/Parked.md} ("A directive-style {@code ArtifactGrammar.g4} and
 * {@code ArtifactAssembler}"). When the grammar keeps one directive per line, the {@code HereWhereC}
 * tests flip to C's answers. None of it shows on shipped data, where every record has
 * {@code base-object:} straight after {@code name:}.
 *
 * <p>Each test mints a kind under an sval of its own, so this class seeds and restores its own
 * registries, as {@code ArtifactKindLevelOrderTest} does.
 *
 * <p>Class ArtifactDirectiveOrderTest coded on 261213, commented in full on 261213.
 *
 * @author Rowan Crowther
 */
class ArtifactDirectiveOrderTest {

    private static final String[] REGISTRIES = {"monsterPains", "monsterBases", "summons", "slays",
            "brands", "objectBases", "curses", "activations", "playerShapes", "objectKinds",
            "kindsByTvalSval", "objectBaseKindMax"};
    private static final Object[] saved = new Object[REGISTRIES.length];

    @TempDir
    Path tempDir;

    /**
     * Seeds the registries the assembler resolves against, in the same dependency order as
     * {@code ArtifactKindLevelOrderTest}, with {@code object.txt}'s kinds registered so the ordinary
     * kind limit is the real one.
     */
    @BeforeAll
    static void seed() throws Exception {
        saved[0] = setStatic("monsterPains", new PainReader().parseWithResults("lib/gamedata/pain.txt").items());
        saved[1] = setStatic("monsterBases", new MonsterBaseReader().parseWithResults("lib/gamedata/monster_base.txt").items());
        saved[2] = setStatic("summons", new SummonReader().parseWithResults("lib/gamedata/summon.txt").items());
        saved[3] = setStatic("slays", new SlayReader().parseWithResults("lib/gamedata/slay.txt").items());
        saved[4] = setStatic("brands", new BrandReader().parseWithResults("lib/gamedata/brand.txt").items());
        saved[5] = setStatic("objectBases", new ObjectBaseReader().parseWithResults("lib/gamedata/object_base.txt").items());
        saved[6] = setStatic("curses", new CurseReader().parseWithResults("lib/gamedata/curse.txt").items());
        saved[7] = setStatic("activations", new ActivationReader().parseWithResults("lib/gamedata/activation.txt").items());
        saved[8] = setStatic("playerShapes", new ShapeReader().parseWithResults("lib/gamedata/shape.txt").items());
        saved[9] = setStatic("objectKinds", new ArrayList<ObjectKind>());
        saved[10] = setStatic("kindsByTvalSval", new HashMap<TValue, Map<Integer, ObjectKind>>());
        for (ObjectKind kind : new ItemObjectReader().parseWithResults("lib/gamedata/object.txt").items()) {
            ObjectRegistry.addObjectKind(kind);
        }
        saved[11] = setStatic("objectBaseKindMax", ObjectRegistry.getObjectKindCount());
    }

    /**
     * Puts back every registry {@link #seed()} replaced.
     */
    @AfterAll
    static void restore() throws Exception {
        for (int i = 0; i < REGISTRIES.length; i++) {
            setStatic(REGISTRIES[i], saved[i]);
        }
    }

    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    private static ObjectKind kind(String sVal) {
        ObjectKind kind = ObjectRegistry.lookupObjectKind(TValue.TV_LIGHT, sVal);
        assertNotNull(kind, sVal);
        return kind;
    }

    /**
     * Loads one record from {@code body} and returns its artifact, insisting on a clean load.
     */
    private Artifact loadOne(String fileName, String body) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, "name:X\n" + body);
        ParseResult<Artifact> r = new ArtifactReader().parseWithResults(file.toString());
        assertEquals(1, r.items().size());
        return r.items().get(0);
    }

    @Test
    @DisplayName("weight: after base-object: goes to the artifact and the special kind, in C and Java (shipped order)")
    void aWeightAfterBaseObjectReachesTheKindAsInC() throws Exception {
        Artifact a = loadOne("weightAfter.txt", "base-object:light:DirWeightAfter\nweight:77\n");
        assertEquals(77, a.getWeight());
        assertEquals(77, kind("DirWeightAfter").getWeight());
    }

    @Test
    @DisplayName("weight: before base-object: also reaches the special kind here, where C leaves the kind at 0")
    void aWeightBeforeBaseObjectReachesTheKindHereWhereCLeavesItAlone() throws Exception {
        Artifact a = loadOne("weightBefore.txt", "weight:77\nbase-object:light:DirWeightBefore\n");
        assertEquals(77, a.getWeight(), "the artifact takes the figure in both");
        // C: the kind found is the tval 0 / sval 0 one, not special, so the new kind's weight stays 0
        assertEquals(77, kind("DirWeightBefore").getWeight());
    }

    @Test
    @DisplayName("cost: before base-object: also reaches the special kind here, where C leaves the kind at 0")
    void aCostBeforeBaseObjectReachesTheKindHereWhereCLeavesItAlone() throws Exception {
        Artifact a = loadOne("costBefore.txt", "cost:900\nbase-object:light:DirCostBefore\n");
        assertEquals(900, a.getCost(), "the artifact takes the figure in both");
        // C: as for weight:, the kind's cost stays 0
        assertEquals(900, kind("DirCostBefore").getCost());
    }

    @Test
    @DisplayName("act: after base-object: on a special light moves to the kind, in C and Java (shipped order)")
    void anActAfterBaseObjectMovesToTheKindAsInC() throws Exception {
        Artifact a = loadOne("actAfter.txt", "base-object:light:DirActAfter\nact:CURE_POISON\n");
        assertNull(a.getActivation());
        assertEquals(1, kind("DirActAfter").getActivations().size());
    }

    @Test
    @DisplayName("act: before base-object: moves to the special light's kind here, where C keeps it on the artifact")
    void anActBeforeBaseObjectMovesToTheKindHereWhereCKeepsItOnTheArtifact() throws Exception {
        Artifact a = loadOne("actBefore.txt", "act:CURE_POISON\nbase-object:light:DirActBefore\n");
        // C: tval is still 0 at the act: line, so the artifact keeps the activation and the kind has none
        assertNull(a.getActivation());
        assertEquals(1, kind("DirActBefore").getActivations().size());
    }

    @Test
    @DisplayName("time: before base-object: moves to the special light's kind here, where C keeps it on the artifact")
    void aTimeBeforeBaseObjectMovesToTheKindHereWhereCKeepsItOnTheArtifact() throws Exception {
        Artifact a = loadOne("timeBefore.txt", "time:3d4\nbase-object:light:DirTimeBefore\n");
        // C: the artifact keeps 3d4 and the kind's time stays zero
        assertEquals(0, a.getTime().getDice());
        assertEquals(3, kind("DirTimeBefore").getTime().getDice());
        assertEquals(4, kind("DirTimeBefore").getTime().getSides());
    }

    @Test
    @DisplayName("graphics: after base-object: sets the special kind's glyph, in C and Java (shipped order)")
    void aGraphicsLineAfterBaseObjectSetsTheKindAsInC() throws Exception {
        loadOne("graphicsAfter.txt", "base-object:light:DirGraphicsAfter\ngraphics:~:y\n");
        assertEquals("~", kind("DirGraphicsAfter").getCharacter().getCharacter());
        assertEquals(ColourEnum.lookup('y'), kind("DirGraphicsAfter").getCharacter().getAttributeColour());
    }

    @Test
    @DisplayName("graphics: before base-object: loads and sets the glyph here, where C stops on NOT_SPECIAL_ARTIFACT")
    void aGraphicsLineBeforeBaseObjectLoadsHereWhereCRefusesIt() throws Exception {
        // C: the kind found is not KF_INSTA_ART, so parse_artifact_graphics ends the load
        loadOne("graphicsBefore.txt", "graphics:~:y\nbase-object:light:DirGraphicsBefore\n");
        assertEquals("~", kind("DirGraphicsBefore").getCharacter().getCharacter());
        assertEquals(ColourEnum.lookup('y'), kind("DirGraphicsBefore").getCharacter().getAttributeColour());
    }

    @Test
    @DisplayName("weight: before base-object: on an ordinary kind leaves the kind alone, in C and Java")
    void aWeightBeforeBaseObjectOnAnOrdinaryKindLeavesTheKindAsInC() throws Exception {
        int lanternWeight = kind("Lantern").getWeight();
        Artifact a = loadOne("ordinary.txt", "weight:77\nbase-object:light:Lantern\n");
        assertEquals(77, a.getWeight());
        assertEquals(lanternWeight, kind("Lantern").getWeight());
    }
}
