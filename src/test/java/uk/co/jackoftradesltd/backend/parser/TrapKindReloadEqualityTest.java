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
import org.junit.jupiter.api.function.Executable;
import uk.co.jackoftradesltd.middle.cave.TrapKind;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;
import uk.co.jackoftradesltd.middle.monsters.Summon;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins that the shipped data files give equal objects when they are loaded twice: the 40 trap kinds in
 * {@code trap.txt}, the summon types in {@code summon.txt} and the monster bases in {@code monster_base.txt}.
 *
 * <p>C compares none of these by value, so the expectation is the Javadoc contract on each {@code equals}: a
 * record read from the same text equals the one read before, and equal records hash alike. This is the case that
 * motivated value equality, since a trap kind carries effects, effects carry sub-type payloads, and a
 * {@code EST_SUMMON} payload carries a {@code Summon} that carries its {@code MonsterBase} list.
 *
 * <p>Each load reads {@code pain.txt}, {@code monster_base.txt}, {@code summon.txt} and {@code trap.txt}
 * afresh, so the second load shares no object with the first and equality really is by value down the whole
 * chain, from a trap kind to the {@code MonsterPain} held by a base. {@code MonsterPain.equals} compares by
 * value, which is what lets two loads of {@code monster_base.txt} be equal.
 *
 * <p>Class TrapKindReloadEqualityTest coded on 261203, commented in full on 261203, fresh pains per load on
 * 261203.
 *
 * @author Rowan Crowther
 */
class TrapKindReloadEqualityTest {

    private static final String PAIN_FILE = "lib/gamedata/pain.txt";
    private static final String BASE_FILE = "lib/gamedata/monster_base.txt";
    private static final String SUMMON_FILE = "lib/gamedata/summon.txt";
    private static final String TRAP_FILE = "lib/gamedata/trap.txt";

    private static Object savedPains;
    private static Object savedBases;
    private static Object savedSummons;

    @BeforeAll
    static void seed() throws Exception {
        savedPains = setStatic("monsterPains", null);
        savedBases = setStatic("monsterBases", null);
        savedSummons = setStatic("summons", null);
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

    /**
     * One full load of the chain, pains then bases then summons then traps, each registered before the next is
     * read. Every call reads {@code pain.txt} afresh, so no two loads share a {@link MonsterPain} instance.
     */
    private record Loaded(List<MonsterPain> pains, List<MonsterBase> bases, List<Summon> summons,
                          List<TrapKind> traps) {
    }

    private static Loaded load() throws Exception {
        List<MonsterPain> pains = new PainReader().parseWithResults(PAIN_FILE).items();
        setStatic("monsterPains", pains);
        List<MonsterBase> bases = new MonsterBaseReader().parseWithResults(BASE_FILE).items();
        setStatic("monsterBases", bases);
        List<Summon> summons = new SummonReader().parseWithResults(SUMMON_FILE).items();
        setStatic("summons", summons);
        List<TrapKind> traps = readTraps();
        return new Loaded(pains, bases, summons, traps);
    }

    private static List<TrapKind> readTraps() throws IOException {
        return new TrapReader().parseWithResults(TRAP_FILE).items();
    }

    /**
     * Every pair at the same position must be equal, with matching hashes.
     */
    private static <T> List<Executable> pairwise(String label, List<T> first, List<T> second) {
        List<Executable> checks = new ArrayList<>();
        for (int i = 0; i < first.size(); i++) {
            int index = i;
            checks.add(() -> assertEquals(first.get(index), second.get(index), label + " " + index));
            checks.add(() -> assertEquals(first.get(index).hashCode(), second.get(index).hashCode(),
                    label + " " + index + " hash"));
        }
        return checks;
    }

    @Test
    @DisplayName("every pain set in pain.txt is equal, with equal hashes, across two loads of separate instances")
    void painsAreEqualAcrossLoads() throws Exception {
        Loaded first = load();
        Loaded second = load();

        assertEquals(12, first.pains().size());
        assertEquals(first.pains().size(), second.pains().size());
        assertNotSame(first.pains().getFirst(), second.pains().getFirst());
        assertAll(pairwise("pain set", first.pains(), second.pains()));
    }

    @Test
    @DisplayName("all 40 trap kinds in trap.txt are equal, with equal hashes, across two loads")
    void trapKindsAreEqualAcrossLoads() throws Exception {
        Loaded first = load();
        Loaded second = load();

        assertEquals(40, first.traps().size());
        assertEquals(first.traps().size(), second.traps().size());
        assertAll(pairwise("trap kind", first.traps(), second.traps()));
    }

    @Test
    @DisplayName("every summon type in summon.txt is equal, with equal hashes, across two loads")
    void summonsAreEqualAcrossLoads() throws Exception {
        Loaded first = load();
        Loaded second = load();

        assertEquals(first.summons().size(), second.summons().size());
        assertAll(pairwise("summon", first.summons(), second.summons()));
    }

    @Test
    @DisplayName("every monster base in monster_base.txt is equal, with equal hashes, across two loads")
    void monsterBasesAreEqualAcrossLoads() throws Exception {
        Loaded first = load();
        Loaded second = load();

        assertEquals(first.bases().size(), second.bases().size());
        assertAll(pairwise("monster base", first.bases(), second.bases()));
    }

    @Test
    @DisplayName("different records in the same load are not equal")
    void differentRecordsAreUnequal() throws Exception {
        Loaded loaded = load();
        List<Executable> checks = new ArrayList<>();
        for (int i = 0; i < loaded.traps().size(); i++) {
            for (int j = i + 1; j < loaded.traps().size(); j++) {
                int a = i;
                int b = j;
                checks.add(() -> assertNotEquals(loaded.traps().get(a), loaded.traps().get(b),
                        "trap kinds " + a + " and " + b));
            }
        }
        for (int i = 0; i < loaded.summons().size(); i++) {
            for (int j = i + 1; j < loaded.summons().size(); j++) {
                int a = i;
                int b = j;
                checks.add(() -> assertNotEquals(loaded.summons().get(a), loaded.summons().get(b),
                        "summons " + a + " and " + b));
            }
        }

        assertAll(checks);
    }
}
