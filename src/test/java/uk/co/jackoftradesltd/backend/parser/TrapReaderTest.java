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
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.middle.cave.TrapKind;
import uk.co.jackoftradesltd.middle.effect.Effect;
import uk.co.jackoftradesltd.middle.enums.TrapEnum;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.monsters.MonsterBase;
import uk.co.jackoftradesltd.middle.monsters.MonsterPain;
import uk.co.jackoftradesltd.middle.monsters.Summon;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link TrapReader}: file text -> {@code TrapLexer}/
 * {@code TrapGrammar} -> {@code TrapParseRecord} -> {@code TrapAssembler} -> {@link TrapKind},
 * the exact chain {@code TerrainDataLoader.loadTraps()} drives. The expected values are worked out
 * from the C original, {@code parse_trap_*} in {@code init.c}, and from the upstream
 * {@code lib/gamedata/trap.txt}, never from the Java output.
 *
 * <p>The suite has five parts:
 * <ol>
 *   <li><b>The real file</b> - all forty kinds load with no errors, and {@link #UPSTREAM_ROWS} (one
 *       row per kind, worked out from the upstream file and C's colour table) agrees with every
 *       field the reader fills.</li>
 *   <li><b>The assembler half</b> - the {@code name:}/{@code desc:} crossover, {@code save:} as
 *       <em>object</em> flags against {@code flags:} as <em>trap</em> flags, effect lists, and
 *       {@code trapKindIndex}.</li>
 *   <li><b>The reader's contract</b> - file order, a missing file, the two error channels, and a
 *       bad record in the middle stopping the whole load.</li>
 *   <li><b>Where Java matches C</b> - repeated lines join or overwrite as C's {@code string_append}
 *       and plain assignments do, flags accumulate, directives take any order, colour names ignore
 *       case.</li>
 *   <li><b>Edge cases against {@code init.c}</b> - lines C accepts or refuses, which the port now
 *       takes or refuses the same way (named {@code ...AsInC}), and the few places Java still
 *       differs, one test per difference named {@code ...HereWhereC...}. They are written up in
 *       {@code docs/Accepted_Deviations.md}, {@code docs/Parked.md} and
 *       {@code docs/grammar_issues.md}.</li>
 * </ol>
 *
 * <p>The shipped {@code trap.txt} uses {@code EF_SUMMON} effects (the summoning runes), which
 * {@code EffectAssembler} resolves via {@link MonsterRegistry#lookupSummon}; loading summons needs
 * monster bases, which need monster pains. Rather than run the whole heavy {@code init()},
 * {@link #seed()} loads {@code pain.txt}, {@code monster_base.txt} and {@code summon.txt} through
 * their readers and injects them into the private static registries by reflection, restoring them
 * afterwards so no global state leaks to other suites.
 *
 * <p>{@link TrapKind} exposes no getters for its colour, numbers, power or messages, so those
 * fields are read reflectively via {@link #field}.
 *
 * @author Rowan Crowther
 */
class TrapReaderTest {

    private static final String REAL_FILE = "lib/gamedata/trap.txt";
    private static final String PAIN_FILE = "lib/gamedata/pain.txt";
    private static final String BASE_FILE = "lib/gamedata/monster_base.txt";
    private static final String SUMMON_FILE = "lib/gamedata/summon.txt";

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

    private static List<TrapKind> loadReal() throws IOException {
        return new TrapReader().parseWithResults(REAL_FILE).items();
    }

    private static TrapKind byDescription(List<TrapKind> traps, String description) {
        return traps.stream()
                .filter(t -> description.equals(t.getDescription()))
                .findFirst().orElse(null);
    }

    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAll40TrapsWithNoErrors() throws IOException {
        ParseResult<TrapKind> result = new TrapReader().parseWithResults(REAL_FILE);

        assertEquals(40, result.items().size());
    }

    @Test
    void crossoverDescriptionsResolveOnTheRealFile() throws IOException {
        // description <- name:'s 2nd field; the three "pit" records share field 1 but keep
        // distinct descriptions, so resolving them by description proves it is field 2, not field 1.
        List<TrapKind> traps = loadReal();

        assertNotNull(byDescription(traps, "trap door"));
        assertNotNull(byDescription(traps, "glyph of warding"));
        assertNotNull(byDescription(traps, "pit"));
        assertNotNull(byDescription(traps, "spiked pit"));
        assertNotNull(byDescription(traps, "poison pit"));
        assertNotNull(byDescription(traps, "no trap"));
    }

    @Test
    void textHoldsDescDirectiveWhileDescriptionHoldsNameField() throws IOException {
        // The crossover, the other way round: text <- desc: directive, description <- name: field 2.
        List<TrapKind> traps = loadReal();

        TrapKind trapDoor = byDescription(traps, "trap door");
        assertEquals("trap door", trapDoor.getDescription());
        assertEquals("It looks like floor, but step incautiously and you will fall through.",
                trapDoor.getText());

        // "no trap" carries no desc: line, so text accumulates to the empty string.
        assertEquals("", byDescription(traps, "no trap").getText());
    }

    @Test
    void saveFlagsAreObjectFlagsAndTrapFlagsAreSeparate() throws IOException {
        // trap door: flags:TRAP | FLOOR | DOWN  and  save:FEATHER.
        TrapKind trapDoor = byDescription(loadReal(), "trap door");

        // save: -> object flags (OF_), not trap flags.
        assertTrue(trapDoor.getSaveFlags().has(ObjectFlag.OF_FEATHER));

        // flags: -> trap flags (TRF_); the DOWN/FLOOR/TRAP set is present, MAGICAL is not.
        assertTrue(trapDoor.getFlags().has(TrapEnum.TRF_TRAP));
        assertTrue(trapDoor.getFlags().has(TrapEnum.TRF_FLOOR));
        assertTrue(trapDoor.getFlags().has(TrapEnum.TRF_DOWN));
        assertFalse(trapDoor.getFlags().has(TrapEnum.TRF_MAGICAL));
    }

    @Test
    void effectsAndXtraEffectsAccumulatePerRecord() throws IOException {
        List<TrapKind> traps = loadReal();

        // blast trap: four back-to-back effect: lines (LIGHT/SOUND/FIRE/FORCE), no effect-xtra.
        TrapKind blast = byDescription(traps, "blast trap");
        assertEquals(4, blast.getEffect().size());
        assertEquals(0, blast.getEffectXtra().size());

        // brain smashing trap: DAMAGE + four TIMED_INC effects.
        assertEquals(5, byDescription(traps, "brain smashing trap").getEffect().size());

        // spiked pit: one primary effect, two effect-xtra (DAMAGE, TIMED_INC:CUT).
        TrapKind spiked = byDescription(traps, "spiked pit");
        assertEquals(1, spiked.getEffect().size());
        assertEquals(2, spiked.getEffectXtra().size());
    }

    @Test
    void trapKindIndicesAreDistinctAndFileOrdered() throws IOException {
        List<TrapKind> traps = loadReal();

        Set<Integer> indices = traps.stream()
                .map(TrapKind::getTrapKindIndex)
                .collect(Collectors.toSet());
        assertEquals(40, indices.size(), "indices must be distinct");
        assertEquals(0, Collections.min(indices));
        assertEquals(39, Collections.max(indices));

        // File position, 0-based: no trap first, glyph of warding second, trap door sixth.
        assertEquals(0, byDescription(traps, "no trap").getTrapKindIndex());
        assertEquals(1, byDescription(traps, "glyph of warding").getTrapKindIndex());
        assertEquals(5, byDescription(traps, "trap door").getTrapKindIndex());
    }

    // ---- Fatal assembler errors (synthetic fixtures) ---------------------

    /** C: {@code grab_flag} fails, {@code PARSE_ERROR_INVALID_FLAG} stops the load. */
    @Test
    void unknownTrapFlagStopsTheLoadAsInC() throws IOException {
        String path = tempFile("bad-flag.txt",
                "name:test:test trap\n" +
                        "graphics:^:w\n" +
                        "flags:TRAP | NOTAFLAG\n");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new TrapReader().parseWithResults(path));
        assertTrue(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    /** C: {@code grab_flag} fails, {@code PARSE_ERROR_INVALID_FLAG} stops the load. */
    @Test
    void unknownSaveFlagStopsTheLoadAsInC() throws IOException {
        String path = tempFile("bad-save.txt",
                "name:test:test trap\n" +
                        "graphics:^:w\n" +
                        "save:NOTAFLAG\n");

        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> new TrapReader().parseWithResults(path));
        assertTrue(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    // =====================================================================
    // HELPERS
    // =====================================================================

    @SuppressWarnings("unchecked")
    private static <T> T field(TrapKind kind, String name) throws Exception {
        Field f = TrapKind.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(kind);
    }


    private ParseResult<TrapKind> load(String name, String content) throws IOException {
        return new TrapReader().parseWithResults(tempFile(name, content));
    }

    /**
     * A grammar or lexer error: the load stops with a {@link ParseCancellationException}, so no kind
     * that did parse can leak out.
     *
     * <p>Function assertHardError coded before 261104, rewritten on 261104 for the removal of the
     * soft-error path: it now takes the fixture rather than a result, since a failed load has none.
     */
    private void assertHardError(String name, String content) {
        assertThrows(ParseCancellationException.class, () -> load(name, content));
    }

    private static String namesOf(List<TrapKind> traps) {
        return traps.stream().map(TrapKind::getDescription).collect(Collectors.joining(","));
    }

    private static String effectNames(List<Effect> effects) throws Exception {
        List<String> names = new java.util.ArrayList<>();
        for (Effect e : effects) {
            Field f = Effect.class.getDeclaredField("index");
            f.setAccessible(true);
            names.add(f.get(e).toString().substring("EF_".length()));
        }
        return String.join(",", names);
    }

    /**
     * Renders a kind the way {@link #UPSTREAM_ROWS} does, so one string compare covers every
     * field the reader fills. a record with no {@code visibility:} line shows {@code 0,0,0,0}, C's zero {@code random_value}.
     */
    private static String rowOf(TrapKind t) throws Exception {
        AngbandDisplayCharacter adc = field(t, "angbandDisplayCharacter");
        Random power = field(t, "power");
        StringBuilder flags = new StringBuilder();
        for (TrapEnum f : TrapEnum.values()) {
            if (f == TrapEnum.TRF_NONE || f == TrapEnum.TRF_MAX || !t.getFlags().has(f)) continue;
            if (!flags.isEmpty()) flags.append('+');
            flags.append(f.name().substring("TRF_".length()));
        }
        StringBuilder save = new StringBuilder();
        for (ObjectFlag f : ObjectFlag.values()) {
            if (f == ObjectFlag.OF_NONE || f == ObjectFlag.OF_MAX || !t.getSaveFlags().has(f)) continue;
            if (!save.isEmpty()) save.append('+');
            save.append(f.name().substring("OF_".length()));
        }
        return String.join("|",
                String.valueOf(t.getTrapKindIndex()), t.getTrapKindName(), t.getDescription(),
                String.valueOf(adc.getNarrowCharacter()), ColourEnum.attributeToString(adc.getAttributeColour()),
                String.valueOf((int) field(t, "rarity")), String.valueOf((int) field(t, "minDepth")),
                String.valueOf((int) field(t, "maxNum")),
                power.getBase() + "," + power.getDice() + ","
                        + power.getSides() + "," + power.getMBonus(),
                flags, save, t.getText(),
                field(t, "message"), field(t, "messageOnSave"), field(t, "messageOnFailure"),
                field(t, "messageOnExtraEffect"),
                effectNames(t.getEffect()), effectNames(t.getEffectXtra()));
    }

    /**
     * One row per kind of the upstream {@code trap.txt}, worked out from that file and from C's
     * {@code color_table} in {@code z-color.c}, not from the Java reader. The fields are
     * index, {@code name:} field one, {@code name:} field two, glyph, colour name, the three
     * {@code appear:} numbers, {@code base,dice,sides,m_bonus} of {@code visibility:} (all zeroes
     * where the record has no such line), trap flags, save flags, the joined {@code desc:} text,
     * then {@code msg:}, {@code msg-good:}, {@code msg-bad:}, {@code msg-xtra:}, the effect types
     * and the extra effect types.
     */
    private static final String[] UPSTREAM_ROWS = {
            "0|no trap|no trap| |White|0|0|0|0,0,0,0|||||||||",
            "1|glyph of warding|glyph of warding|;|Yellow|0|0|0|0,0,0,0|GLYPH+VISIBLE+FLOOR||A magical rune which monsters cannot pass without difficulty.||||||",
            "2|decoy|decoy|;|Light Green|0|0|0|0,0,0,0|GLYPH+VISIBLE+FLOOR||A magical decoy which sounds and looks like the player.||||||",
            "3|door lock|door lock| |White|0|0|0|0,0,0,0|INVISIBLE+LOCK||A device which makes a closed door harder to open.||||||",
            "4|web|web|%|Yellow|0|0|0|0,0,0,0|VISIBLE+WEB||A tangle of sticky spider webs.||||||",
            "5|trap door|trap door|^|White|1|2|0|0,2,10,50|TRAP+FLOOR+DOWN|FEATHER|It looks like floor, but step incautiously and you will fall through.|You fall through a trap door!|You float gently down to the next level.|||DAMAGE|",
            "6|pit|pit|^|Slate|1|2|0|90,0,0,0|TRAP+FLOOR+PIT|FEATHER|A hole dug to snare the unwary.|You fall into a pit!|You float gently to the bottom of the pit.|||DAMAGE|",
            "7|pit|spiked pit|^|Slate|1|2|0|80,0,0,0|TRAP+FLOOR+PIT|FEATHER|A hole dug to snare the unwary, with spikes.|You fall into a spiked pit!|You float gently to the bottom of the pit, neatly avoiding the spikes.||You are impaled!|DAMAGE|DAMAGE,TIMED_INC",
            "8|pit|poison pit|^|Slate|1|2|0|70,0,0,0|TRAP+FLOOR+PIT|FEATHER|A hole dug to snare the unwary, with poisoned spikes.|You fall into a spiked pit!|You float gently to the bottom of the pit, neatly avoiding the spikes.||You are impaled on poisonous spikes!|DAMAGE|TIMED_INC,TIMED_INC",
            "9|strange rune|rune of summon foe|^|Light Blue|1|3|0|0,0,0,0|TRAP+FLOOR+ONETIME+MAGICAL||A magical rune which calls a monster to attack you.|A new foe appears from nowhere!||||SUMMON|",
            "10|strange rune|rune of summoning|^|Light Blue|2|3|0|0,0,0,0|TRAP+FLOOR+ONETIME+MAGICAL||A magical rune which calls up monsters to attack you.|You are enveloped in a cloud of smoke!||||SUMMON|",
            "11|strange rune|rune of necromancy|^|Light Blue|1|20|0|0,0,0,0|TRAP+FLOOR+ONETIME+MAGICAL||A magical rune which calls the undead to attack you.|A sense of dread washes over you...||||SUMMON|",
            "12|strange rune|rune of dragonsong|^|Light Blue|1|20|0|0,0,0,0|TRAP+FLOOR+ONETIME+MAGICAL||A magical rune which calls dragons to attack you.|You hear a dragon's call!||||SUMMON|",
            "13|strange rune|hellhole|^|Light Blue|1|20|0|0,0,0,0|TRAP+FLOOR+ONETIME+MAGICAL||A magical rune which calls demons to attack you.|Demons appear!||||SUMMON|",
            "14|strange rune|teleport rune|^|Orange|1|1|0|30,1,30,0|TRAP+FLOOR+MAGICAL||A magical rune which teleports you to a random location.|You hit a teleport trap!||||TELEPORT|",
            "15|discolored spot|fire trap|^|Umber|1|2|0|20,0,0,0|TRAP+FLOOR+MAGICAL||A strange coloured spot on the ground - beware its fiery attack.|You are enveloped in flames!||||SPOT|",
            "16|discolored spot|acid trap|^|Umber|1|2|0|0,0,0,0|TRAP+FLOOR+MAGICAL||A strange coloured spot on the ground - beware its acidic attack.|You are splashed with acid!||||SPOT|",
            "17|dart trap|slow dart|^|Red|1|2|0|0,0,0,50|TRAP+FLOOR+SAVE_ARMOR||A trap which shoots slowing darts.||A small dart barely misses you.|A small dart hits you!||DAMAGE,TIMED_INC_NO_RES|",
            "18|dart trap|strength loss dart|^|Red|2|6|0|30,0,0,0|TRAP+FLOOR+SAVE_ARMOR||A trap which shoots damaging darts.||A small dart barely misses you.|A small dart hits you!||DAMAGE,DRAIN_STAT|",
            "19|dart trap|dexterity loss dart|^|Red|2|6|0|30,0,0,0|TRAP+FLOOR+SAVE_ARMOR||A trap which shoots damaging darts.||A small dart barely misses you.|A small dart hits you!||DAMAGE,DRAIN_STAT|",
            "20|dart trap|constitution loss dart|^|Red|2|6|0|30,0,0,0|TRAP+FLOOR+SAVE_ARMOR||A trap which shoots damaging darts.||A small dart barely misses you.|A small dart hits you!||DAMAGE,DRAIN_STAT|",
            "21|gas trap|blinding gas trap|^|Green|1|2|0|20,1,5,0|TRAP+FLOOR||A trap that releases gas to blind you.|You are surrounded by a black gas!||||TIMED_INC|",
            "22|gas trap|confusion gas trap|^|Green|1|1|0|20,1,5,0|TRAP+FLOOR||A trap that releases gas to confuse you.|You are surrounded by a gas of scintillating colors!||||TIMED_INC|",
            "23|gas trap|poison gas trap|^|Green|1|2|0|20,1,5,0|TRAP+FLOOR||A trap that releases gas to poison you.|You are surrounded by a pungent green gas!||||TIMED_INC|",
            "24|gas trap|sleep gas trap|^|Green|1|2|0|20,1,5,0|TRAP+FLOOR||A trap that releases gas to put you to sleep.|You are surrounded by a strange white mist!||||TIMED_INC|",
            "25|alarm|aggravation trap|^|Light Red|1|5|0|0,0,0,50|TRAP+FLOOR+MAGICAL||A trap that wakes nearby monsters and impels them toward you.|A high-pitched whistle blares through the dungeon!||||WAKE,PROJECT_LOS|",
            "26|alarm|siren|^|Light Red|1|1|0|60,1,10,0|TRAP+FLOOR+MAGICAL||A trap that wakes nearby monsters.|A horn blast sounds!||||WAKE|",
            "27|explosion|mine trap|^|Mustard|1|15|0|10,1,5,0|TRAP+FLOOR+ONETIME||A trap that blows up the floor.|The floor explodes around you!||||SPOT|",
            "28|explosion|blast trap|^|Mustard|2|25|0|0,0,0,0|TRAP+FLOOR+ONETIME||A trap that creates an explosion.|The air seems to catch fire!||||SPOT,SPOT,SPOT,SPOT|",
            "29|mind blast trap|mind blasting trap|^|Light Green|1|20|0|30,1,10,0|TRAP+FLOOR+MAGICAL+SAVE_THROW||A trap that blasts your senses.|You feel pressure on your mind.|You shake your head and are back to normal.|Your mind is blasted by psionic energy!||DAMAGE,TIMED_INC|",
            "30|mind blast trap|brain smashing trap|^|Light Green|2|40|0|30,1,10,0|TRAP+FLOOR+MAGICAL+SAVE_THROW||A trap that blasts your senses.|You feel pressure on your mind.|You shake your head and are back to normal.|Your mind is blasted by psionic energy!||DAMAGE,TIMED_INC,TIMED_INC,TIMED_INC,TIMED_INC|",
            "31|ancient mechanism|rock fall trap|^|Light Umber|1|4|0|40,1,5,0|TRAP+FLOOR+ONETIME||A trap that drops a boulder on you.|A rock falls on your head!||||DAMAGE,TIMED_INC_NO_RES,RUBBLE|",
            "32|ancient mechanism|earthquake trap|^|Light Umber|1|30|0|30,1,5,0|TRAP+FLOOR||A trap that causes an earthquake.|The ground shakes.||||DAMAGE,EARTHQUAKE|",
            "33|ancient mechanism|block fall trap|^|Light Umber|1|4|0|40,1,5,0|TRAP+FLOOR+ONETIME+DELAY||A pressure plate that drops a stone block behind you.|A section of the ceiling falls in behind you!||||GRANITE|",
            "34|ancient mechanism|area blast trap|^|Light Umber|2|40|0|20,1,5,0|TRAP+FLOOR+ONETIME||A trap that clears the surrounding area.|The trap explodes, blasting the area clear!||||BALL,BALL,RUBBLE|",
            "35|trap|blinding flash trap|^|Light Yellow|1|5|0|30,1,5,0|TRAP+FLOOR+ONETIME+MAGICAL||A trap that creates a ball of light.|A blazing light descends on you!||||BALL|",
            "36|trap|blinding trap|^|Light Slate|1|5|0|20,1,5,0|TRAP+FLOOR+ONETIME+MAGICAL||A trap that envelops you in darkness.|Everything starts to fade...||||BALL,DRAIN_LIGHT|",
            "37|trap|mana drain trap|^|Light Purple|1|5|0|50,1,10,0|TRAP+FLOOR+MAGICAL||A trap that drains your mana.|You feel your energies sap away.||||DRAIN_MANA|",
            "38|trap|knife trap|^|Yellow|1|20|0|20,1,5,0|TRAP+FLOOR||A trap designed to bleed you to death.|Blades whirl around you, slicing your skin!||||TIMED_INC,DAMAGE|",
            "39|trap|petrifying trap|^|Blue|1|5|0|20,1,5,0|TRAP+FLOOR+MAGICAL||A trap that stuns you and gives you stoneskin.|You feel yourself turning to stone!||||TIMED_INC,TIMED_INC|",
    };

    // =====================================================================
    // (1) THE REAL FILE AGAINST THE UPSTREAM TABLE
    // =====================================================================

    @Test
    void everyShippedKindAgreesWithTheRowWorkedOutFromTheUpstreamFile() throws Exception {
        List<TrapKind> traps = loadReal();

        assertEquals(UPSTREAM_ROWS.length, traps.size());
        for (int i = 0; i < UPSTREAM_ROWS.length; i++) {
            assertEquals(UPSTREAM_ROWS[i], rowOf(traps.get(i)), "kind " + i);
        }
    }

    /**
     * The shipped file is the upstream file: it carries no {@code record-count:} header, and holds
     * C's forty {@code name:} records.
     *
     * <p>Function theShippedFileHasNoRecordCountHeader coded on 261104, commented in full on 261104.
     * It replaces theShippedFileDiffersFromUpstreamOnlyByTheRecordCountHeader.
     */
    @Test
    void theShippedFileHasNoRecordCountHeader() throws IOException {
        List<String> lines = Files.readAllLines(Path.of(REAL_FILE));

        assertEquals(0, lines.stream().filter(l -> l.startsWith("record-count:")).count());
        assertEquals(40, lines.stream().filter(l -> l.startsWith("name:")).count());
    }

    // =====================================================================
    // (3) THE READER'S CONTRACT
    // =====================================================================

    @Test
    void parseReturnsTheSameTrapsAsParseWithResults() throws Exception {
        List<TrapKind> items = new TrapReader().parse(REAL_FILE);

        assertEquals(namesOf(loadReal()), namesOf(items));
    }

    /** C's {@code parse_file_quit_not_found} quits; the port throws so the loader can stop. */
    @Test
    void aMissingFileIsAnIOException() {
        assertThrows(IOException.class,
                () -> new TrapReader().parseWithResults(tempDir.resolve("absent.txt").toString()));
    }

    @Test
    void aHardGrammarErrorStopsTheLoad() throws IOException {
        assertHardError("hard.txt", "name:a:good\ngraphics:^:w\nname:b:bad\nnonsense:1\n");
    }

    /** C's list is newest first, but {@code finish_parse_trap} fills {@code trap_info} from the back. */
    @Test
    void trapsComeBackInFileOrderForASyntheticFile() throws IOException {
        ParseResult<TrapKind> r = load("order.txt", "name:z:third\ngraphics:^:w\nname:a:first\ngraphics:^:w\nname:m:second\ngraphics:^:w\n");

        assertEquals("third,first,second", namesOf(r.items()));
        assertEquals(0, r.items().get(0).getTrapKindIndex());
        assertEquals(2, r.items().get(2).getTrapKindIndex());
    }

    /** C stops the load on a bad kind, so no kind is dropped and no {@code tidx} is skipped. */
    @Test
    void aBadMiddleTrapStopsTheWholeLoadAsInC() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("dropped.txt", "name:a:first\ngraphics:^:w\n"
                                + "name:b:second\ngraphics:^:w\nflags:NOTAFLAG\n"
                                + "name:c:third\ngraphics:^:w\n"));
        assertTrue(e.getMessage().contains("NOTAFLAG"), e::getMessage);
    }

    /**
     * C's {@code parse_file} runs each line's handler as it reads, so {@code flags:NOTAFLAG} on line 3
     * is the line it quits on and the later {@code nonsense:1} is never read. The port parses the whole
     * file first, so the syntax error on line 5 is the one thrown. Accepted, see
     * {@code docs/Accepted_Deviations.md}, "Load order in every data file".
     *
     * <p>Function aSyntaxErrorBeyondARefusedValueIsTheOneReportedHereWhereCNamesTheEarlierLine coded
     * and commented in full on 261212.
     */
    @Test
    void aSyntaxErrorBeyondARefusedValueIsTheOneReportedHereWhereCNamesTheEarlierLine() {
        assertHardError("order-of-errors.txt",
                "name:a:first\ngraphics:^:w\nflags:NOTAFLAG\nname:b:second\nnonsense:1\n");
    }

    // =====================================================================
    // (4) WHERE THE GRAMMAR AND ASSEMBLER MATCH init.c
    // =====================================================================

    /** C: {@code string_append} on {@code text}, {@code msg}, {@code msg_good}, {@code msg_bad}, {@code msg_xtra}. */
    @Test
    void repeatedTextAndMessageLinesJoinAsInC() throws Exception {
        ParseResult<TrapKind> r = load("join.txt", "name:a:b\ndesc:D1\ndesc: D2\nmsg:A\nmsg:B\nmsg-good:G\nmsg-good:H\n"
                        + "msg-bad:X\nmsg-bad:Y\nmsg-xtra:P\nmsg-xtra:Q\n");

        TrapKind t = r.items().getFirst();
        assertEquals("D1 D2", t.getText());
        assertEquals("AB", field(t, "message"));
        assertEquals("GH", field(t, "messageOnSave"));
        assertEquals("XY", field(t, "messageOnFailure"));
        assertEquals("PQ", field(t, "messageOnExtraEffect"));
    }

    /** C: {@code graphics}, {@code appear} and {@code visibility} assign, so the last line wins. */
    @Test
    void aRepeatedGraphicsAppearOrVisibilityLineTakesTheLastValueAsInC() throws Exception {
        ParseResult<TrapKind> r = load("last.txt", "name:a:b\ngraphics:^:w\ngraphics:%:r\nappear:1:2:3\nappear:4:5:6\n"
                        + "visibility:10\nvisibility:20\n");

        TrapKind t = r.items().getFirst();
        AngbandDisplayCharacter adc = field(t, "angbandDisplayCharacter");
        assertEquals('%', adc.getNarrowCharacter());
        assertEquals("Red", ColourEnum.attributeToString(adc.getAttributeColour()));
        assertEquals(4, (int) field(t, "rarity"));
        assertEquals(5, (int) field(t, "minDepth"));
        assertEquals(6, (int) field(t, "maxNum"));
        Random power = field(t, "power");
        assertEquals(20, power.getBase());
    }

    /**
     * Parked difference (261223, {@code docs/Parked.md}): {@code appear} is three {@code uint}s, and
     * {@code parser_parse} ({@code parser.c}) refuses a minus on any of them as it reads the line, so C
     * stops at the bad first line. The grammar keeps only the last {@code appear:} line, so the
     * assembler never sees the bad one. When the grammar keeps every line, this changes to expect a
     * refusal.
     *
     * <p>Function aBadAppearLineBeforeAGoodOneIsLostHereWhereCRefusesIt coded on 261223, commented in
     * full on 261223.
     */
    @Test
    void aBadAppearLineBeforeAGoodOneIsLostHereWhereCRefusesIt() throws Exception {
        for (String bad : List.of("-1:2:3", "1:-2:3", "1:2:-3")) {
            // The bad line is refused on its own, so it is only the later line that hides it.
            assertThrows(DataFileParseException.class,
                    () -> load("bad-appear-alone.txt", "name:a:b\nappear:" + bad + "\n"), bad);

            TrapKind t = load("bad-appear-first.txt", "name:a:b\nappear:" + bad + "\nappear:4:5:6\n")
                    .items().getFirst();
            assertEquals(4, (int) field(t, "rarity"), bad);
            assertEquals(5, (int) field(t, "minDepth"), bad);
            assertEquals(6, (int) field(t, "maxNum"), bad);
        }
    }

    /**
     * Parked difference (261223, {@code docs/Parked.md}): C runs each line's handler as it reads it, so
     * it stops at the bad {@code flags:} on line 3 with {@code PARSE_ERROR_INVALID_FLAG}.
     * {@code TrapAssembler} checks {@code appear:} before {@code flags:} whatever order they were
     * written in, and names the record's {@code name:} line, which is line 2 here.
     *
     * <p>Function aFaultIsReportedAtTheNameLineInAFixedOrderHereWhereCNamesTheFirstBadLine coded on
     * 261223, commented in full on 261223.
     */
    @Test
    void aFaultIsReportedAtTheNameLineInAFixedOrderHereWhereCNamesTheFirstBadLine() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("fault-order.txt", "# a comment\nname:a:b\nflags:NOTAFLAG\nappear:-1:2:3\n"));

        assertTrue(e.getMessage().contains("at line: 2 of file: "), e::getMessage);
        assertTrue(e.getMessage().contains("negative rarity value: -1"), e::getMessage);
    }

    /** C: {@code grab_flag} turns bits on and never off, so repeated lines accumulate. */
    @Test
    void repeatedFlagAndSaveLinesAccumulateAsInC() throws IOException {
        ParseResult<TrapKind> r = load("accumulate.txt", "name:a:b\nflags:TRAP\nflags:FLOOR | PIT\nsave:FEATHER\nsave:FREE_ACT\n");

        TrapKind t = r.items().getFirst();
        assertTrue(t.getFlags().has(TrapEnum.TRF_TRAP));
        assertTrue(t.getFlags().has(TrapEnum.TRF_FLOOR));
        assertTrue(t.getFlags().has(TrapEnum.TRF_PIT));
        assertTrue(t.getSaveFlags().has(ObjectFlag.OF_FEATHER));
        assertTrue(t.getSaveFlags().has(ObjectFlag.OF_FREE_ACT));
    }

    /** C: every line after {@code name:} is its own handler, with no required order. */
    @Test
    void directivesAfterNameMayComeInAnyOrderAsInC() throws Exception {
        ParseResult<TrapKind> r = load("any-order.txt", "name:a:b\ndesc:T\nflags:TRAP\ngraphics:^:w\nmsg:M\nappear:1:2:3\n");

        TrapKind t = r.items().getFirst();
        assertEquals("T", t.getText());
        assertEquals("M", field(t, "message"));
        assertEquals(1, (int) field(t, "rarity"));
    }

    /** C: {@code strtok(flags, " |")} splits on a bare bar as well as on {@code " | "}. */
    @Test
    void flagsSeparatedByABareBarSplitAsInC() throws IOException {
        ParseResult<TrapKind> r = load("bare-bar.txt", "name:a:b\nflags:TRAP|FLOOR\n");

        assertTrue(r.items().getFirst().getFlags().has(TrapEnum.TRF_FLOOR));
    }

    /**
     * C: {@code NONE} is the first name in {@code trap_flags}, but {@code lookup_flag} starts at
     * {@code FLAG_START} (1), so {@code flags:NONE} is an unknown flag and stops the load.
     */
    @Test
    void flagNoneStopsTheLoadAsInC() {
        assertThrows(DataFileParseException.class,
                () -> load("flag-none.txt", "name:a:b\nflags:NONE\n"));
    }

    /** C: a record with no {@code appear:} line is zeroed. */
    @Test
    void aMissingAppearLineLeavesZeroesAsInC() throws Exception {
        TrapKind t = load("no-appear.txt", "name:a:b\ngraphics:^:w\n").items().getFirst();

        assertEquals(0, (int) field(t, "rarity"));
        assertEquals(0, (int) field(t, "minDepth"));
        assertEquals(0, (int) field(t, "maxNum"));
    }

    /** C: {@code color_text_to_attr} compares with {@code my_stricmp}; a single character is case-sensitive. */
    @Test
    void colourNamesIgnoreCaseButColourCharactersDoNotAsInC() throws Exception {
        TrapKind lower = load("c-lower.txt", "name:a:b\ngraphics:^:light yellow\n").items().getFirst();
        TrapKind mixed = load("c-mixed.txt", "name:a:b\ngraphics:^:Light Yellow\n").items().getFirst();
        TrapKind upperChar = load("c-char.txt", "name:a:b\ngraphics:^:Y\n").items().getFirst();
        TrapKind lowerChar = load("c-char2.txt", "name:a:b\ngraphics:^:y\n").items().getFirst();

        assertEquals("Light Yellow", colourOf(lower));
        assertEquals("Light Yellow", colourOf(mixed));
        assertEquals("Light Yellow", colourOf(upperChar));
        assertEquals("Yellow", colourOf(lowerChar));
    }

    private static String colourOf(TrapKind t) throws Exception {
        AngbandDisplayCharacter adc = field(t, "angbandDisplayCharacter");
        return ColourEnum.attributeToString(adc.getAttributeColour());
    }

    // =====================================================================
    // (5) EDGE CASES AGAINST init.c, AND WHERE JAVA STILL DIFFERS
    // =====================================================================

    /** C: a {@code name:} line alone allocates a zeroed kind, and nothing else is required. */
    @Test
    void aNameOnlyRecordLoadsAsInC() throws IOException {
        ParseResult<TrapKind> r = load("name-only.txt", "name:a:b\n");

        assertEquals(1, r.items().size());
        assertEquals("a", r.items().getFirst().getTrapKindName());
        assertEquals("b", r.items().getFirst().getDescription());
    }

    /** C: a file with no {@code name:} line leaves the list empty and loads without error. */
    @Test
    void aFileWithNoRecordsLoadsNothingAsInC() throws IOException {
        assertTrue(load("no-records.txt", "").items().isEmpty());
    }

    /**
     * C: {@code name} is {@code sym name str desc} ({@code init_parse_trap}), and a {@code str} takes the rest
     * of the line, so {@code name:a:b: c} stores the description {@code b: c}. {@code NAME_COLON} in
     * {@code TrapLexer.g4} moves to {@code REST_OF_LINE}, which reads to the end of the line.
     *
     * <p>Function aColonInTheNameDescriptionLoadsAsInC coded on 261122, commented in full on 261122.
     * Replaces the pin {@code aColonInTheNameDescriptionIsAHardErrorHereWhereCTakesTheRestOfTheLine}.
     */
    @Test
    void aColonInTheNameDescriptionLoadsAsInC() throws IOException {
        ParseResult<TrapKind> r = load("name-colon.txt", "name:a:b: c\ngraphics:^:w\n");

        assertEquals(1, r.items().size());
        assertEquals("a", r.items().getFirst().getTrapKindName());
        assertEquals("b: c", r.items().getFirst().getDescription());
    }

    /**
     * C: {@code desc} on the {@code name:} line is a required {@code str}. With nothing after the second colon
     * {@code strtok(NULL, "")} in {@code parser_parse} returns NULL, so the line fails as
     * {@code PARSE_ERROR_MISSING_FIELD} and the load stops. The grammar lets the text be absent and leaves it
     * {@code null}, and {@code TrapAssembler} refuses the record, naming its line. The three fixtures cover the
     * line ending ahead of another directive, a CRLF line ending, and the last line of the file with no newline.
     * The second record's line number shows that the count is the record's own line, not the first one.
     *
     * <p>Function aNameWithNoDescriptionIsRefusedAsInC coded on 261122, commented in full on 261122.
     */
    @Test
    void aNameWithNoDescriptionIsRefusedAsInC() throws IOException {
        DataFileParseException lf = assertThrows(DataFileParseException.class,
                () -> load("no-desc-lf.txt", "name:a:\ngraphics:^:w\n"));
        assertTrue(lf.getMessage().contains("line: 1"), lf::getMessage);
        assertTrue(lf.getMessage().contains("name:a:"), lf::getMessage);

        DataFileParseException crlf = assertThrows(DataFileParseException.class,
                () -> load("no-desc-crlf.txt", "name:a:\r\ngraphics:^:w\r\n"));
        assertTrue(crlf.getMessage().contains("name:a:"), crlf::getMessage);

        DataFileParseException last = assertThrows(DataFileParseException.class,
                () -> load("no-desc-last.txt", "name:a:"));
        assertTrue(last.getMessage().contains("name:a:"), last::getMessage);

        DataFileParseException second = assertThrows(DataFileParseException.class,
                () -> load("no-desc-second.txt", "name:a:b\nname:c:\n"));
        assertTrue(second.getMessage().contains("line: 2"), second::getMessage);
        assertTrue(second.getMessage().contains("name:c:"), second::getMessage);
    }

    /**
     * C: a description of blanks only is a present {@code str}. {@code parser_parse} skips leading blanks only
     * to find the directive, and then {@code strtok(NULL, "")} takes everything after the second colon, so
     * {@code name:a: } stores {@code " "}, {@code name:a:<two blanks>} stores both and {@code name:a:<tab>}
     * stores the tab. {@code REST_OF_LINE_EOL} in {@code TrapLexer.g4} ends at the line break alone, so the
     * blanks reach the {@code STRING} token instead of being swallowed with it. The fixtures cover each
     * kind of blank, a CRLF line ending and the last line of the file with no newline.
     *
     * <p>Function aBlankOnlyNameDescriptionLoadsAsInC coded on 261122, commented in full on 261122.
     */
    @Test
    void aBlankOnlyNameDescriptionLoadsAsInC() throws IOException {
        String[][] cases = {
                {"one blank", "name:a: \ngraphics:^:w\n", " "},
                {"two blanks", "name:a:  \ngraphics:^:w\n", "  "},
                {"a tab", "name:a:\t\ngraphics:^:w\n", "\t"},
                {"a CRLF line ending", "name:a: \r\ngraphics:^:w\r\n", " "},
                {"the last line with no newline", "name:a: ", " "},
        };
        for (String[] c : cases) {
            ParseResult<TrapKind> r = load("blank-desc.txt", c[1]);

            assertEquals(1, r.items().size(), c[0]);
            assertEquals("a", r.items().getFirst().getTrapKindName(), c[0]);
            assertEquals(c[2], r.items().getFirst().getDescription(), c[0]);
        }
    }

    /**
     * C: a {@code str} keeps its trailing blanks, so {@code name:a:b<two blanks>} stores {@code "b  "} and
     * {@code desc:hello<two blanks>} stores {@code "hello  "}. Both go through {@code REST_OF_LINE}, whose
     * line-ending rule used to swallow the blanks with the line break. Not pinned: trailing blanks on
     * {@code msg:}, {@code msg-good:}, {@code msg-bad:} and {@code msg-xtra:}, which share the mode.
     *
     * <p>Function trailingBlanksOnADescriptionAreKeptAsInC coded on 261122, commented in full on 261122.
     */
    @Test
    void trailingBlanksOnADescriptionAreKeptAsInC() throws IOException {
        TrapKind t = load("trailing-blanks.txt", "name:a:b  \ndesc:hello  \ngraphics:^:w\n").items().getFirst();

        assertEquals("b  ", t.getDescription());
        assertEquals("hello  ", t.getText());
    }

    /** C: a colon in a {@code msg:} line is part of the text, and the port agrees. */
    @Test
    void aColonInAMessageLoadsAsInC() throws Exception {
        TrapKind t = load("msg-colon.txt", "name:a:b\nmsg:Look: a trap\n").items().getFirst();

        assertEquals("Look: a trap", field(t, "message"));
    }

    /**
     * C: {@code parse_trap_dice} returns {@code PARSE_ERROR_NONE} before it reads the string when the record has no
     * effect yet, so {@code dice:garbage} ahead of the first {@code effect:} is dropped unread. The lexer refuses text
     * that is not a dice string in any position, so the load stops here. Accepted deviation, 2026-11-11, recorded in
     * {@code docs/Accepted_Deviations.md}.
     */
    @Test
    void aDiceLineOfGarbageBeforeAnyEffectIsAHardErrorHereWhereCIgnoresIt() throws IOException {
        assertHardError("dice-garbage-early.txt", "name:a:b\ndice:garbage\neffect:DAMAGE\n");
    }

    /** The control for the pin above: a valid dice string in the same place is dropped and the record loads. */
    @Test
    void aValidDiceLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        TrapKind t = load("dice-valid-early.txt", "name:a:b\ndice:1d4\neffect:DAMAGE\n").items().getFirst();

        assertEquals(1, t.getEffect().size());
    }

    // ---- Flag lists: C's strtok(s, " |") separator (Stage 7d) -----------

    /**
     * Separators between two names. C's {@code parse_trap_flags} and {@code parse_trap_save_flags}
     * split with {@code strtok(s, " |")}, so any run of blanks and bars is one separator.
     *
     * <p>Field SEPARATORS coded on 261120, commented in full on 261120.
     */
    private static final List<String> SEPARATORS = List.of(
            " ", "    ", "|", " |", "| ", " |  ", "||", " | | ", "| |", " |  | ");

    /**
     * Runs of delimiters on their own, used before the first name, after the last, and as the
     * whole value.
     *
     * <p>Field DELIMITER_RUNS coded on 261120, commented in full on 261120.
     */
    private static final List<String> DELIMITER_RUNS = List.of(" ", "  ", "|", " | ", "||", " | | ", "|  |");

    /**
     * A second record after the line under test, to show that line ended cleanly.
     *
     * <p>Field SECOND_RECORD coded on 261120, commented in full on 261120.
     */
    private static final String SECOND_RECORD = "name:c:second\ngraphics:^:w\n";

    /**
     * Loads a record holding {@code line} (no line end of its own) followed by
     * {@link #SECOND_RECORD}, checks both records loaded and the second carries no flag of
     * either kind, and returns the first.
     *
     * <p>Function trapWithLineMidFile coded on 261120, commented in full on 261120.
     *
     * @param line the {@code flags:} or {@code save:} line under test
     * @return the first record
     * @throws IOException if the temporary file cannot be written
     */
    private TrapKind trapWithLineMidFile(String line) throws IOException {
        List<TrapKind> items = load("list-mid.txt", "name:a:first\n" + line + "\n" + SECOND_RECORD).items();

        assertEquals(2, items.size(), line);
        assertTrue(items.get(1).getFlags().isEmpty(), line);
        assertTrue(items.get(1).getSaveFlags().isEmpty(), line);
        return items.get(0);
    }

    /**
     * C: {@code strtok(s, " |")} splits on any run of blanks and bars, a single blank included, on
     * both {@code flags:} and {@code save:}. A second name that C splits off reaches
     * {@code grab_flag} and stops the load as {@code PARSE_ERROR_INVALID_FLAG}; an unsplit line
     * could not name it.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsAndSaveAsInC coded on 261120, commented in full
     * on 261120. Replaces the pins {@code flagsSeparatedByASpaceAloneAreAHardErrorHereWhereCSplitsOnSpaceToo}
     * and {@code saveFlagsSeparatedByASpaceAloneAreAHardErrorHereWhereCSplitsOnSpaceToo}.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsAndSaveAsInC() throws IOException {
        for (String sep : SEPARATORS) {
            TrapKind f = trapWithLineMidFile("flags:TRAP" + sep + "FLOOR");
            assertTrue(f.getFlags().has(TrapEnum.TRF_TRAP), () -> "flags sep=[" + sep + "]");
            assertTrue(f.getFlags().has(TrapEnum.TRF_FLOOR), () -> "flags sep=[" + sep + "]");

            TrapKind s = trapWithLineMidFile("save:FEATHER" + sep + "FREE_ACT");
            assertTrue(s.getSaveFlags().has(ObjectFlag.OF_FEATHER), () -> "save sep=[" + sep + "]");
            assertTrue(s.getSaveFlags().has(ObjectFlag.OF_FREE_ACT), () -> "save sep=[" + sep + "]");

            assertThrows(DataFileParseException.class,
                    () -> load("flags-split.txt", "name:a:b\nflags:TRAP" + sep + "NOTAFLAG\n"),
                    () -> "flags sep=[" + sep + "]");
            assertThrows(DataFileParseException.class,
                    () -> load("save-split.txt", "name:a:b\nsave:FEATHER" + sep + "NOTAFLAG\n"),
                    () -> "save sep=[" + sep + "]");
        }
    }

    /**
     * C: {@code strtok} skips delimiters before the first name and finds nothing after the last, on
     * both directives.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnFlagsAndSaveLoadsAsInC coded on 261120, commented in
     * full on 261120.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aLeadingOrTrailingDelimiterOnFlagsAndSaveLoadsAsInC() throws IOException {
        for (String run : DELIMITER_RUNS) {
            for (String line : List.of("flags:" + run + "TRAP", "flags:TRAP" + run)) {
                TrapKind t = trapWithLineMidFile(line);
                assertTrue(t.getFlags().has(TrapEnum.TRF_TRAP), () -> "[" + line + "]");
                assertFalse(t.getFlags().has(TrapEnum.TRF_FLOOR), () -> "[" + line + "]");
            }
            for (String line : List.of("save:" + run + "FEATHER", "save:FEATHER" + run)) {
                TrapKind t = trapWithLineMidFile(line);
                assertTrue(t.getSaveFlags().has(ObjectFlag.OF_FEATHER), () -> "[" + line + "]");
                assertFalse(t.getSaveFlags().has(ObjectFlag.OF_FREE_ACT), () -> "[" + line + "]");
            }
        }
    }

    /**
     * C: {@code flags} is {@code ?str}, so {@code parse_trap_flags} returns early on a bare line.
     * {@code save} is a required {@code str}, but a value of blanks and bars is still a value, and
     * {@code strtok} finds no name in it. Either way the record loads with no flags from the line.
     *
     * <p>Function aBareFlagsOrDelimiterOnlyFlagsOrSaveLineLoadsEmptyAsInC coded on 261120,
     * commented in full on 261120. Replaces the pin {@code anEmptyFlagsLineIsAHardErrorHereWhereCAcceptsIt}.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aBareFlagsOrDelimiterOnlyFlagsOrSaveLineLoadsEmptyAsInC() throws IOException {
        assertTrue(trapWithLineMidFile("flags:").getFlags().isEmpty());
        for (String run : DELIMITER_RUNS) {
            assertTrue(trapWithLineMidFile("flags:" + run).getFlags().isEmpty(), () -> "flags run=[" + run + "]");
            assertTrue(trapWithLineMidFile("save:" + run).getSaveFlags().isEmpty(), () -> "save run=[" + run + "]");
        }
    }

    /**
     * C: {@code file_getl} hands the parser an unterminated last line as it stands, so a
     * {@code flags:} or {@code save:} line with no final newline gives the same answer as the same
     * line with a newline after it.
     *
     * <p>Function aFlagsOrSaveLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in full on
     * 261120.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aFlagsOrSaveLineWithNoFinalNewlineLoadsAsInC() throws IOException {
        List<String> namedFlags = List.of("flags:TRAP", "flags:TRAP FLOOR", "flags:TRAP | | FLOOR",
                "flags:| TRAP", "flags: TRAP", "flags:TRAP |", "flags:TRAP ||");
        List<String> emptyFlags = List.of("flags:", "flags: ", "flags:|", "flags:||", "flags: | ", "flags:| |");
        List<String> namedSave = List.of("save:FEATHER", "save:FEATHER FREE_ACT", "save:FEATHER | | FREE_ACT",
                "save:| FEATHER", "save: FEATHER", "save:FEATHER |", "save:FEATHER ||");
        List<String> emptySave = List.of("save: ", "save:|", "save:||", "save: | ", "save:| |");

        for (String line : namedFlags) {
            List<TrapKind> items = load("flags-last.txt", "name:a:b\n" + line).items();
            assertEquals(1, items.size(), line);
            assertTrue(items.get(0).getFlags().has(TrapEnum.TRF_TRAP), () -> "[" + line + "]");
            assertEquals(line.contains("FLOOR"), items.get(0).getFlags().has(TrapEnum.TRF_FLOOR),
                    () -> "[" + line + "]");
        }
        for (String line : emptyFlags) {
            List<TrapKind> items = load("flags-last.txt", "name:a:b\n" + line).items();
            assertEquals(1, items.size(), line);
            assertTrue(items.get(0).getFlags().isEmpty(), () -> "[" + line + "]");
        }
        for (String line : namedSave) {
            List<TrapKind> items = load("save-last.txt", "name:a:b\n" + line).items();
            assertEquals(1, items.size(), line);
            assertTrue(items.get(0).getSaveFlags().has(ObjectFlag.OF_FEATHER), () -> "[" + line + "]");
            assertEquals(line.contains("FREE_ACT"), items.get(0).getSaveFlags().has(ObjectFlag.OF_FREE_ACT),
                    () -> "[" + line + "]");
        }
        for (String line : emptySave) {
            List<TrapKind> items = load("save-last.txt", "name:a:b\n" + line).items();
            assertEquals(1, items.size(), line);
            assertTrue(items.get(0).getSaveFlags().isEmpty(), () -> "[" + line + "]");
        }
    }

    /**
     * C: {@code save} is registered as {@code "save str flags"}, a required {@code str}, so a bare
     * {@code save:} is {@code PARSE_ERROR_MISSING_FIELD} and the load stops. Java's {@code save}
     * rule takes the same shapes as {@code flags}, so the bare line loads with no save flags, mid-file
     * and as a last line with no final newline. This is the bare-against-blank item parked in
     * {@code docs/Parked.md}.
     *
     * <p>Function aBareSaveLineLoadsWithNoSaveFlagsHereWhereCRefusesIt coded on 261120, commented in
     * full on 261120.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aBareSaveLineLoadsWithNoSaveFlagsHereWhereCRefusesIt() throws IOException {
        assertTrue(trapWithLineMidFile("save:").getSaveFlags().isEmpty());

        List<TrapKind> items = load("save-bare-last.txt", "name:a:b\nsave:").items();
        assertEquals(1, items.size());
        assertTrue(items.get(0).getSaveFlags().isEmpty());
    }

    /** C: {@code parse_trap_effect_yx_xtra} sets the position of the last extra effect. */
    @Test
    void effectYxXtraAfterAnExtraEffectLoadsAsInC() throws Exception {
        ParseResult<TrapKind> r = load("yx-xtra.txt", "name:a:b\neffect-xtra:DAMAGE\neffect-yx-xtra:1:2\n");

        assertEquals(0, r.items().getFirst().getEffect().size());
        assertEquals(1, r.items().getFirst().getEffectXtra().size());
        assertEquals("1,2,", EffectProbe.yxBase(r.items().getFirst().getEffectXtra().getFirst()));
    }

    /** C: with no effect yet, {@code parse_trap_dice} returns {@code PARSE_ERROR_NONE} and does nothing. */
    @Test
    void aDiceLineBeforeAnyEffectIsDroppedAsInC() throws Exception {
        ParseResult<TrapKind> r = load("dice-first.txt", "name:a:b\ndice:1d4\neffect:DAMAGE\n");

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("0,0,", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void aDiceLineInATrapWithNoEffectAtAllIsDroppedAsInC() throws IOException {
        ParseResult<TrapKind> r = load("dice-no-effect.txt", "name:a:b\ndice:1d4\n");

        assertEquals(0, r.items().getFirst().getEffect().size());
    }

    /** C: with no extra effect yet, {@code parse_trap_dice_xtra} returns {@code PARSE_ERROR_NONE} and does nothing. */
    @Test
    void aDiceXtraLineBeforeAnyExtraEffectIsDroppedAsInC() throws IOException {
        ParseResult<TrapKind> r = load("dice-xtra-first.txt", "name:a:b\ndice-xtra:1d4\n");

        assertEquals(0, r.items().getFirst().getEffectXtra().size());
    }

    /** C: {@code parse_trap_expr} returns {@code PARSE_ERROR_NONE} when the last effect has no dice. */
    @Test
    void anExprLineWithNoDiceBeforeItIsIgnoredAsInC() throws Exception {
        ParseResult<TrapKind> r = load("expr-no-dice.txt", "name:a:b\neffect:DAMAGE\nexpr:S:DUNGEON_LEVEL:/ 2\n");

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("0,0,", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    /** C: {@code parse_trap_dice} walks the primary list, so it still reaches {@code effect:} after an extra effect. */
    @Test
    void aDiceLineAfterAnExtraEffectReachesThePrimaryEffectAsInC() throws Exception {
        ParseResult<TrapKind> r = load("dice-after-xtra.txt",
                "name:a:b\neffect:DAMAGE\neffect-xtra:DAMAGE\ndice:1d4\n");

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals(1, r.items().getFirst().getEffectXtra().size());
        assertEquals("0,0,1d4", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
        assertEquals("0,0,", EffectProbe.yxBase(r.items().getFirst().getEffectXtra().getFirst()));
    }

    /** C: {@code parse_trap_effect_yx} also walks the primary list, so it reaches {@code effect:} after an extra effect. */
    @Test
    void anEffectYxLineAfterAnExtraEffectReachesThePrimaryEffectAsInC() throws Exception {
        ParseResult<TrapKind> r = load("yx-after-xtra.txt",
                "name:a:b\neffect:DAMAGE\neffect-xtra:DAMAGE\neffect-yx:1:2\n");

        assertEquals("1,2,", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
        assertEquals("0,0,", EffectProbe.yxBase(r.items().getFirst().getEffectXtra().getFirst()));
    }

    /**
     * C: {@code parse_trap_expr} binds to the dice of the last primary effect wherever the line
     * falls, so an {@code expr:} after an {@code effect-xtra:} still joins the primary effect's
     * earlier {@code expr:}.
     */
    @Test
    void anExprLineAfterAnExtraEffectJoinsThePrimaryEffectsDiceAsInC() throws Exception {
        ParseResult<TrapKind> r = load("expr-after-xtra.txt",
                "name:a:b\neffect:DAMAGE\ndice:$Bd$S\nexpr:S:DUNGEON_LEVEL:/ 2\n"
                        + "effect-xtra:DAMAGE\nexpr:B:PLAYER_HP:* 2\n");

        Object primary = r.items().getFirst().getEffect().getFirst();
        assertEquals("0,0,$Bd$S", EffectProbe.yxBase(primary));
        assertEquals("S:EFB_DUNGEON_LEVEL:/ 2|B:EFB_PLAYER_HP:* 2", EffectProbe.expressions(primary));
        assertEquals("", EffectProbe.expressions(r.items().getFirst().getEffectXtra().getFirst()));
    }

    /**
     * C: {@code dice_bind_expression} returns -1 for a dice string with no variable to bind, so
     * {@code parse_trap_expr} gives {@code PARSE_ERROR_UNBOUND_EXPRESSION} and the load stops.
     * Java loads the line and keeps the expression: the check that a letter is bound by a
     * {@code $} in the dice string waits for the roll engine ({@code EffectAssembler.assembleOne},
     * which splits the expressions and does not look at the dice string).
     */
    @Test
    void anExprLineOnASimpleDiceStringLoadsHereWhereCRefusesTheUnboundExpression() throws Exception {
        ParseResult<TrapKind> r = load("expr-simple-dice.txt",
                "name:a:b\neffect:DAMAGE\ndice:1d4\nexpr:S:DUNGEON_LEVEL:/ 2\n");

        Object primary = r.items().getFirst().getEffect().getFirst();
        assertEquals("0,0,1d4", EffectProbe.yxBase(primary));
        assertEquals("S:EFB_DUNGEON_LEVEL:/ 2", EffectProbe.expressions(primary));
    }

    /** C: {@code parse_trap_dice} frees the old dice and installs the new one, so the second {@code dice:} wins. */
    @Test
    void aSecondDiceLineOnThePrimaryEffectReplacesTheFirstAsInC() throws Exception {
        ParseResult<TrapKind> r = load("dice-twice.txt", "name:a:b\neffect:DAMAGE\ndice:1d4\ndice:2d6\n");

        assertEquals("0,0,2d6", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    /** C: {@code effect-yx} and {@code dice} both act on the last effect, in either order. */
    @Test
    void effectYxThenDiceOnTheSameEffectBothLoadAsInC() throws Exception {
        ParseResult<TrapKind> r = load("yx-then-dice.txt", "name:a:b\neffect:DAMAGE\neffect-yx:1:2\ndice:5\n");

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("1,2,5", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    @Test
    void diceThenEffectYxOnTheSameEffectBothLoadAsInC() throws Exception {
        ParseResult<TrapKind> r = load("dice-then-yx.txt", "name:a:b\neffect:DAMAGE\ndice:5\neffect-yx:1:2\n");

        assertEquals(1, r.items().getFirst().getEffect().size());
        assertEquals("1,2,5", EffectProbe.yxBase(r.items().getFirst().getEffect().getFirst()));
    }

    /**
     * C: {@code init_parse_trap} registers no {@code effect-msg}, so it is an undefined directive.
     * The shared effect block no longer takes the line, so the load stops here too.
     *
     * <p>Function anEffectMsgIsARefusedLineAsInC coded on 261111, commented in full on 261111.
     */
    @Test
    void anEffectMsgIsARefusedLineAsInC() {
        assertThrows(ParseCancellationException.class,
                () -> load("effect-msg.txt", "name:a:b\neffect:DAMAGE\ndice:1d4\neffect-msg:hi\n"));
    }

    /** C: {@code appear} is three {@code uint}s, and {@code parser_parse} rejects a leading minus. */
    @Test
    void aNegativeAppearValueStopsTheLoadAsInC() {
        assertThrows(DataFileParseException.class,
                () -> load("neg-appear.txt", "name:a:b\nappear:-1:-2:-3\n"));
    }

    /** C: {@code dice_parse_string} skips whitespace, so {@code 2d10 M50} is {@code 2d10M50}. */
    @Test
    void aSpaceInsideTheVisibilityDiceIsAHardErrorHereWhereCSkipsIt() throws IOException {
        assertHardError("vis-space.txt", "name:a:b\nvisibility:2d10 M50\n");
    }

    /**
     * C: every {@code parse_trap_*} handler opens with {@code if (!t) return PARSE_ERROR_MISSING_RECORD_HEADER},
     * so a directive ahead of the first {@code name:} stops the load. The grammar's {@code file} rule is a run of
     * {@code trapRecord}s, each opening with {@code name}, so the stray line is a syntax error. The fixtures
     * cover one directive of each lexer mode: a graphics line, an {@code appear:} line, a {@code flags:} line, a
     * {@code desc:} line and an {@code effect:} line.
     *
     * <p>Function aDirectiveBeforeAnyNameStopsTheLoadAsInC coded on 261212, commented in full on 261212.
     */
    @Test
    void aDirectiveBeforeAnyNameStopsTheLoadAsInC() {
        for (String line : List.of("graphics:^:w", "appear:1:2:3", "flags:TRAP", "desc:x", "effect:DAMAGE")) {
            assertHardError("before-name.txt", line + "\nname:a:b\n");
        }
    }

    /**
     * C: {@code appear} is {@code uint rarity uint mindepth uint maxnum}, and {@code parser_parse} refuses a
     * field that is not a number as {@code PARSE_ERROR_NOT_NUMBER}, so the load stops. The lexer takes only
     * digits after {@code appear:}, so a word in any of the three places is a syntax error and the assembler
     * is never reached.
     *
     * <p>Function aNonNumericAppearValueStopsTheLoadAsInC coded on 261212, commented in full on 261212.
     */
    @Test
    void aNonNumericAppearValueStopsTheLoadAsInC() {
        for (String value : List.of("abc:2:3", "1:abc:3", "1:2:abc")) {
            assertHardError("appear-word.txt", "name:a:b\nappear:" + value + "\n");
        }
    }

    /**
     * C: {@code parse_trap_visibility} returns {@code PARSE_ERROR_NOT_RANDOM} when {@code dice_parse_string}
     * cannot read the text, so the load stops. The lexer takes only a dice string after {@code visibility:},
     * so text that is not one is a lexer error and the assembler is never reached.
     *
     * <p>Function aMalformedVisibilityStopsTheLoadAsInC coded on 261212, commented in full on 261212.
     */
    @Test
    void aMalformedVisibilityStopsTheLoadAsInC() {
        assertHardError("vis-garbage.txt", "name:a:b\nvisibility:garbage\n");
    }

    /** Asserts the power a one-kind file loads with, for the parked {@code visibility:} differences. */
    private void assertPower(String dice, int base, int count, int sides, int bonus) throws Exception {
        Random power = field(load("vis-parked.txt", "name:a:b\nvisibility:" + dice + "\n")
                .items().getFirst(), "power");
        assertEquals(List.of(base, count, sides, bonus),
                List.of(power.getBase(), power.getDice(), power.getSides(), power.getMBonus()), dice);
    }

    /**
     * C: {@code dice_parse_string} ({@code z-dice.c}) gives a minus to the one number it precedes, so
     * {@code -1d4} is -1 dice of 4 sides and {@code -5+1d4} is base -5 plus 1d4. {@code Random.parseStr}
     * follows {@code parse_random} ({@code parser.c}), which negates the whole value: the dice stay
     * positive and the base drops by their highest roll plus one. The C figures come from running
     * {@code z-dice.c} itself on 2026-12-23. Parked that day ({@code docs/Parked.md}); this pin and
     * the four after it flip when {@code visibility:} is read by the rules of {@code dice_parse_string}.
     *
     * <p>Function aMinusOnTheVisibilityNegatesTheWholeValueHereWhereCNegatesOneNumber coded on 261223,
     * commented in full on 261223.
     */
    @Test
    void aMinusOnTheVisibilityNegatesTheWholeValueHereWhereCNegatesOneNumber() throws Exception {
        assertPower("-1d4", -5, 1, 4, 0);       // C: base 0, dice -1, sides 4
        assertPower("-5+1d4", -10, 1, 4, 0);    // C: base -5, dice 1, sides 4
    }

    /**
     * C: {@code dice_parse_string} refuses {@code -M50}, so the load stops. Java negates the whole
     * value, as {@code parse_random} does, and loads it. Parked 2026-12-23 ({@code docs/Parked.md}).
     *
     * <p>Function aMinusBeforeTheVisibilityBonusLoadsHereWhereCRefusesIt coded on 261223, commented in
     * full on 261223.
     */
    @Test
    void aMinusBeforeTheVisibilityBonusLoadsHereWhereCRefusesIt() throws Exception {
        assertPower("-M50", -50, 0, 0, 50);
    }

    /**
     * C: {@code dice_parse_string} reads a leading zero as octal, so {@code 010} is 8, and skips the
     * {@code x} of {@code 0x10}, which is 8 as well. Java reads {@code 010} as decimal 10, and the
     * lexer has no token for the {@code x}. Parked 2026-12-23 ({@code docs/Parked.md}).
     *
     * <p>Function aLeadingZeroOnTheVisibilityIsDecimalHereWhereCReadsOctal coded on 261223, commented
     * in full on 261223.
     */
    @Test
    void aLeadingZeroOnTheVisibilityIsDecimalHereWhereCReadsOctal() throws Exception {
        assertPower("010", 10, 0, 0, 0);
        assertHardError("vis-hex.txt", "name:a:b\nvisibility:0x10\n");
    }

    /**
     * C: {@code dice_parse_string} takes a {@code $} variable, and {@code dice_random_value} reads one
     * with no expression bound to it as 0, so {@code $B} and {@code $Bd$S} load as 0 and
     * {@code 10+$B} as 10. Java refuses all three: the first two in {@code TrapAssembler}, the third
     * in the grammar. Parked 2026-12-23 ({@code docs/Parked.md}).
     *
     * <p>Function aVariableInTheVisibilityIsRefusedHereWhereCReadsZero coded on 261223, commented in
     * full on 261223.
     */
    @Test
    void aVariableInTheVisibilityIsRefusedHereWhereCReadsZero() {
        for (String dice : List.of("$B", "$Bd$S")) {
            assertThrows(DataFileParseException.class,
                    () -> load("vis-variable.txt", "name:a:b\nvisibility:" + dice + "\n"), dice);
        }
        assertHardError("vis-base-variable.txt", "name:a:b\nvisibility:10+$B\n");
    }

    /**
     * C: {@code dice_parse_string} keeps {@code 2147483648} in an {@code int}, where it wraps to
     * -2147483648. Java refuses a number past the {@code int} range. Parked 2026-12-23
     * ({@code docs/Parked.md}).
     *
     * <p>Function aVisibilityPastTheIntRangeIsRefusedHereWhereCWrapsIt coded on 261223, commented in
     * full on 261223.
     */
    @Test
    void aVisibilityPastTheIntRangeIsRefusedHereWhereCWrapsIt() {
        assertThrows(DataFileParseException.class,
                () -> load("vis-big.txt", "name:a:b\nvisibility:2147483648\n"));
    }

    /**
     * C: {@code color_text_to_attr} answers white for a name it does not know. The lexer takes any
     * colour text, so the load succeeds and {@code TrapAssembler} supplies the white.
     */
    @Test
    void anUnknownColourNameDrawsWhiteAsInC() throws Exception {
        ParseResult<TrapKind> r = load("colour-name.txt", "name:a:b\ngraphics:^:nonsense\n");

        AngbandDisplayCharacter adc = field(r.items().getFirst(), "angbandDisplayCharacter");
        assertEquals('^', adc.getNarrowCharacter());
        assertEquals(ColourEnum.COLOUR_WHITE, adc.getAttributeColour());
    }

    /**
     * C: {@code graphics} is {@code char glyph sym color}, and {@code parser_parse} cuts a
     * {@code sym} at the next {@code ':'} with {@code strtok}, skipping colons in front of it and
     * ignoring anything after the last field, so {@code graphics:^:r:junk} and
     * {@code graphics:^::r} are both a red {@code ^}. {@code COLOUR_VALUES} in
     * {@code imports/AngbandDisplayCharacter.g4} takes the rest of the line, so
     * {@code TrapAssembler} sees an unknown name and makes it white. The import is shared, so
     * {@code ItemObject}, {@code Artifact}, {@code TerrainFeature} and {@code PlayerClass} read it
     * the same way. Parked 2026-11-20 for a later release ({@code docs/Parked.md}); this pin flips
     * when that work lands.
     *
     * <p>Function aColonAfterTheGraphicsColourMakesItWhiteHereWhereCCutsTheValueThere coded on
     * 261120, commented in full on 261120.
     */
    @Test
    void aColonAfterTheGraphicsColourMakesItWhiteHereWhereCCutsTheValueThere() throws Exception {
        for (String value : List.of("r:junk", ":r")) {
            ParseResult<TrapKind> r = load("colour-colon.txt", "name:a:b\ngraphics:^:" + value + "\n");

            AngbandDisplayCharacter adc = field(r.items().getFirst(), "angbandDisplayCharacter");
            assertEquals('^', adc.getNarrowCharacter(), value);
            assertEquals(ColourEnum.COLOUR_WHITE, adc.getAttributeColour(), value);
        }
    }

    /**
     * C: {@code graphics:^:} has no value for the colour field, so {@code parser_parse} refuses the
     * line as a missing field. {@code COLOUR_VALUES} needs at least one character, so the lexer
     * errors at the newline, and the load must stop there: the lexer is still in colour mode, and
     * left to carry on it would take the following {@code name:} line as the colour. The line after
     * is the one that proves it is not swallowed.
     */
    @Test
    void anEmptyGraphicsColourIsAHardErrorAsInC() {
        assertHardError("empty-colour.txt", "name:a:b\ngraphics:^:\nname:c:d\n");
    }

    /** C: {@code parser_parse} skips leading whitespace on a line, as {@code INDENT} does. */
    @Test
    void anIndentedDirectiveLoadsAsInC() throws IOException {
        assertEquals(1, load("indented.txt", "name:a:b\n  graphics:^:w\n").items().size());
    }

    /**
     * C: {@code trap_flags} ({@code init.c}) holds no {@code MAX}, so {@code flags:MAX} is refused.
     * {@code list_obj_flag_names} does end with one, which {@link #saveMaxLoadsAsInC} pins.
     */
    @Test
    void flagMaxStopsTheLoadAsInC() {
        assertThrows(DataFileParseException.class,
                () -> load("flag-max.txt", "name:a:b\nflags:MAX\n"));
    }

    @Test
    void saveMaxLoadsAsInC() throws Exception {
        // save: reads list_obj_flag_names, which ends with MAX; flags: reads trap_flags, which does not.
        TrapKind t = load("save-max.txt", "name:a:b\nsave:MAX\n").items().getFirst();

        assertTrue(t.getSaveFlags().has(ObjectFlag.OF_MAX));
    }

    /**
     * C: {@code mem_zalloc} leaves {@code d_char} and {@code d_attr} at 0. The kind holds a NUL cell
     * in {@code COLOUR_DARK} rather than {@code null}, so nothing that draws it can dereference a
     * {@code null}.
     */
    @Test
    void aKindWithNoGraphicsLineHasANulDisplayCharacterInDarkAsInC() throws Exception {
        TrapKind t = load("no-graphics.txt", "name:a:b\ndesc:x\n").items().getFirst();

        AngbandDisplayCharacter adc = field(t, "angbandDisplayCharacter");
        assertEquals('\0', adc.getNarrowCharacter());
        assertEquals(0, adc.getWideCharacter());
        assertEquals(ColourEnum.COLOUR_DARK, adc.getAttributeColour());
    }

    /** C: {@code mem_zalloc} leaves {@code power} as a zero {@code random_value}, which {@code randcalc} accepts. */
    @Test
    void aKindWithNoVisibilityLineHasAZeroRandomPowerAsInC() throws Exception {
        TrapKind t = load("no-vis.txt", "name:a:b\ngraphics:^:w\n").items().getFirst();

        Random power = field(t, "power");
        assertNotNull(power);
        assertEquals(0, power.getBase());
        assertEquals(0, power.getDice());
        assertEquals(0, power.getSides());
        assertEquals(0, power.getMBonus());
    }

    /** The shipped file: no kind holds a {@code null} power, including the five with no {@code visibility:} line. */
    @Test
    void noShippedKindHasANullPowerAsInC() throws Exception {
        for (TrapKind t : loadReal()) {
            assertNotNull(field(t, "power"), t.getDescription());
        }
    }

    /** C: an absent {@code msg:} is {@code NULL}, and {@code trap.c} tests the pointer; here it is empty text. */
    @Test
    void anAbsentMessageIsEmptyTextHereWhereCHasNull() throws Exception {
        TrapKind t = load("no-msg.txt", "name:a:b\ngraphics:^:w\n").items().getFirst();

        assertEquals("", field(t, "message"));
        assertEquals("", field(t, "messageOnSave"));
        assertEquals("", field(t, "messageOnFailure"));
        assertEquals("", field(t, "messageOnExtraEffect"));
        assertEquals("", t.getText());
    }

    /**
     * C: a bad effect stops the load. {@code grab_effect_data} returns the error from
     * {@code parse_trap_effect}, and the parser quits. {@code EffectAssembler} throws the
     * {@code DataFileParseException} itself, naming the effect's own line: {@code name:} is line 1,
     * {@code graphics:} 2 and the effect 3.
     */
    @Test
    void aBadEffectStopsTheLoad() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-effect.txt",
                "name:a:b\ngraphics:^:w\neffect:NOTANEFFECT\ndice:1\n"));

        assertTrue(e.getMessage().contains("Effect starting at line: 3"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal element value: NOTANEFFECT"), e::getMessage);
    }

    @Test
    void aBadExtraEffectStopsTheLoad() {
        // parse_trap_effect_xtra returns the same grab_effect_data error as parse_trap_effect
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-xtra.txt",
                "name:a:b\ngraphics:^:w\neffect-xtra:NOTANEFFECT\ndice-xtra:1\n"));

        assertTrue(e.getMessage().contains("Effect starting at line: 3"), e::getMessage);
        assertTrue(e.getMessage().contains("illegal element value: NOTANEFFECT"), e::getMessage);
    }

    @Test
    void aBadEffectStopsTheLoadBeforeTheNextTrapIsReached() {
        // C quits at the bad effect line, so the second trap is never parsed and no index is
        // handed on; the exception names the first trap's effect, line 3.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-then-good.txt",
                "name:a:b\ngraphics:^:w\neffect:NOTANEFFECT\ndice:1\nname:c:d\ngraphics:^:w\n"));

        assertTrue(e.getMessage().contains("Effect starting at line: 3"), e::getMessage);
    }
}
