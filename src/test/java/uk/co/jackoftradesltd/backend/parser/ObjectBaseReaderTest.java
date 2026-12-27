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
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.jackoftradesltd.backend.parser.grammars.objectbase.ObjectBaseGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.objectbase.ObjectBaseLexer;
import uk.co.jackoftradesltd.backend.parser.objectbase.ObjectBaseParseRecord;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.GrammarDriver;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.enums.ElementInfoEnum;
import uk.co.jackoftradesltd.middle.objects.ObjectBase;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectKindFlag;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reader/assembly tests for {@link ObjectBaseReader} (grammar-suite reader track), driving
 * {@code ObjectBaseLexer}/{@code ObjectBaseGrammar} through the shared {@link GrammarDriver} into
 * {@link ObjectBase} objects.
 *
 * <p>These pin the behaviours we fought through while porting the assembler and domain class: the
 * flag {@code Flag}-set initialization (an NPE regression), {@code dragon armor} tval resolution,
 * the file-wide break/max-stack default folding, colour resolution (not silently DARK), and the
 * stop-the-load contract of the assembler's fatal paths. Because {@link ObjectBase} exposes no accessor for its two
 * flag sets, the repeated-{@code flags:} <em>merge</em> is asserted one level down - directly on the
 * {@link ObjectBaseParseRecord} the grammar produces.
 *
 * <p>The second half of the class pins the reader's own contract against {@code obj-init.c}
 * ({@code run_parse_object_base} and {@code finish_parse_object_base}): all 34 records of the shipped
 * file, field by field, against values worked out from the upstream text; list order; the duplicate
 * tval rule; the two error channels; and each place the grammar or assembler differs from the C
 * handlers. A test whose name says "where C ..." pins a Java behaviour that differs from C, so it
 * will need to change with the fix recorded in {@code docs/grammar_issues.md} or
 * {@code docs/Assembler_Issues.md}.
 *
 * <p>Every synthetic fixture opens with {@link #DEFAULTS}, the two {@code default:} lines, so that
 * the break chance and maximum stack the records inherit are known. The {@code file} rule accepts
 * those lines but does not require them. The tests about the lines themselves are the exception.
 *
 * @author Rowan Crowther
 */
class ObjectBaseReaderTest {

    private static final String REAL_FILE = "lib/gamedata/object_base.txt";

    /**
     * The two file-wide defaults most fixtures open with. The {@code file} rule takes any number of
     * {@code default:} lines ({@code (default_value)*}), so a file may leave them out.
     */
    private static final String DEFAULTS = "default:break-chance:10\ndefault:max-stack:40\n";

    @TempDir
    Path tempDir;


    private String tempFile(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toString();
    }

    private ParseResult<ObjectBase> load(String name, String content) throws IOException {
        return new ObjectBaseReader().parseWithResults(tempFile(name, content));
    }

    /**
     * The bases actually declared by the file, i.e. everything the assembler read from records.
     *
     * <p>{@link uk.co.jackoftradesltd.backend.parser.objectbase.ObjectBaseAssembler} appends one
     * synthetic {@link TValue#TV_NONE} base to every list it builds, which object_base.txt never
     * declares — see {@link #syntheticNoneBaseIsAppendedToEveryLoad()}. These tests are about the
     * records, so they filter it out rather than carry a +1 in every count.
     */
    private static List<ObjectBase> declared(ParseResult<ObjectBase> result) {
        return result.items().stream()
                .filter(b -> b.gettVal() != TValue.TV_NONE)
                .toList();
    }

    // ---- Happy path: the real shipped file -------------------------------

    @Test
    void cleanLoadOfTheRealFileReportsNoErrorsAndAll34Bases() throws IOException {
        ParseResult<ObjectBase> result = new ObjectBaseReader().parseWithResults(REAL_FILE);

        assertEquals(34, declared(result).size(), () -> "loaded: " + declared(result).size());
    }

    /**
     * C allocates {@code kb_info} across every tval, so a zeroed base exists for {@code TV_NONE}
     * even though no record declares one. object.txt's four "non-kind" records (&lt;pile&gt;,
     * &lt;unknown item&gt;, &lt;unknown treasure&gt;, &lt;curse object&gt;) are {@code type:none} and
     * hang off it; without it they would resolve to a null base instead of C's zeroed one.
     */
    @Test
    void syntheticNoneBaseIsAppendedToEveryLoad() throws IOException {
        ParseResult<ObjectBase> result = new ObjectBaseReader().parseWithResults(REAL_FILE);

        List<ObjectBase> none = result.items().stream()
                .filter(b -> b.gettVal() == TValue.TV_NONE)
                .toList();

        assertEquals(1, none.size(), "exactly one synthetic TV_NONE base");
        ObjectBase base = none.get(0);
        assertNull(base.getName(), "C's zeroed slot has no name");
        assertEquals(ColourEnum.COLOUR_DARK, base.getAttr(), "C's zeroed attr");
        assertTrue(base.getElementMap().isEmpty(), "no HATES_ elements");
        assertEquals(0, base.getBreakPerc());
        assertEquals(0, base.getMaxStack());
    }

    // ---- Minimal record + default folding --------------------------------

    @Test
    void minimalRecordLoadsAndInheritsTheFileDefaults() throws IOException {
        // No break:/max-stack: on the record, so both come from the file-wide defaults folded in
        // by the grammar's file rule.
        ParseResult<ObjectBase> result =
                load("minimal.txt", DEFAULTS + "name:sword:Bladed weapon~\ngraphics:white\n");

        assertEquals(1, declared(result).size());
        ObjectBase base = declared(result).get(0);
        assertEquals(TValue.TV_SWORD, base.gettVal());
        assertEquals(10, base.getBreakPerc(), "break chance should fall back to the default 10");
        assertEquals(40, base.getMaxStack(), "max stack should fall back to the default 40");
    }

    @Test
    void explicitBreakAndMaxStackOverrideTheDefaults() throws IOException {
        ParseResult<ObjectBase> result = load("override.txt",
                DEFAULTS + "name:shot:Shot~\ngraphics:light umber\nbreak:0\nmax-stack:99\n");

        ObjectBase base = result.items().get(0);
        assertEquals(0, base.getBreakPerc());
        assertEquals(99, base.getMaxStack());
    }

    // ---- tval resolution edge cases --------------------------------------

    @Test
    void dragonArmorResolvesToItsTVal() throws IOException {
        // Regression for the "DRAG__ARMOR" double-underscore bug: "dragon armor" must resolve.
        ParseResult<ObjectBase> result = load("dragon.txt",
                DEFAULTS + "name:dragon armor:Dragon Armor~\ngraphics:white\n");

        assertEquals(TValue.TV_DRAG_ARMOR, result.items().get(0).gettVal());
    }

    @Test
    void noPluralNameResolvesTheTVal() throws IOException {
        // "name:gold" has no ":plural" part - exercises the second `name` alternative and the
        // T_VAL lexer rule that must stop at the newline.
        ParseResult<ObjectBase> result = load("gold.txt",
                DEFAULTS + "name:gold\ngraphics:light yellow\n");

        assertEquals(TValue.TV_GOLD, result.items().get(0).gettVal());
    }

    // ---- Colour resolution (must not collapse to DARK) -------------------

    @Test
    void colourResolvesToTheNamedColourNotTheDarkDefault() throws IOException {
        ParseResult<ObjectBase> result = load("colour.txt",
                DEFAULTS + "name:chest:Chest~\ngraphics:slate\n");

        ColourEnum attr = result.items().get(0).getAttr();
        assertEquals(ColourEnum.lookup("slate"), attr);
        assertNotEquals(ColourEnum.COLOUR_DARK, attr, "colour should resolve, not fall back to DARK");
    }

    // ---- Repeated flags: lines merge (asserted on the parse record) ------

    @Test
    void repeatedFlagsLinesMergeRatherThanReplace() {
        // The merge happens in the grammar (object_base's `(flags {...})*` addAll). ObjectBase
        // exposes no flag accessor, so assert on the ObjectBaseParseRecord the grammar builds.
        String src = DEFAULTS + "name:arrow:Arrow~\ngraphics:light umber\nflags:HATES_ACID | HATES_FIRE\nflags:SHOW_DICE\n";
        ObjectBaseLexer lexer = new ObjectBaseLexer(CharStreams.fromString(src));
        ObjectBaseGrammar parser = new ObjectBaseGrammar(new CommonTokenStream(lexer));

        List<ObjectBaseParseRecord> records = parser.file().objectBaseList;

        assertEquals(1, records.size());
        assertTrue(records.get(0).flags().containsAll(List.of("HATES_ACID", "HATES_FIRE", "SHOW_DICE")),
                () -> "expected all three flags, got: " + records.get(0).flags());
    }

    // ---- The record's line is its own name: line (asserted on the parse record) ------

    /**
     * Each record's {@code line} is the line of its own {@code name:}, not the first record's. After
     * the two {@code default:} lines of {@link #DEFAULTS} the records start on lines 3 and 5.
     */
    @Test
    void eachRecordHoldsTheLineOfItsOwnNameLine() {
        String src = DEFAULTS + "name:sword:Bladed weapon~\ngraphics:white\n"
                + "name:shot:Shot~\ngraphics:red\nbreak:2\n";
        ObjectBaseLexer lexer = new ObjectBaseLexer(CharStreams.fromString(src));
        ObjectBaseGrammar parser = new ObjectBaseGrammar(new CommonTokenStream(lexer));

        List<ObjectBaseParseRecord> records = parser.file().objectBaseList;

        assertEquals(2, records.size());
        assertEquals(3, records.get(0).line());
        assertEquals(5, records.get(1).line());
    }

    /** The error for a later bad record names that record's {@code name:} line, not an earlier one. */
    @Test
    void aBadLaterRecordIsReportedAtItsOwnNameLine() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> load("second-bad.txt", DEFAULTS
                        + "name:sword:Bladed weapon~\ngraphics:white\nname:notatval:T~\ngraphics:white\n"));

        assertTrue(thrown.getMessage().contains("line: 5"), thrown::getMessage);
        assertFalse(thrown.getMessage().contains("line: 3"), thrown::getMessage);
    }

    // ---- One test per assembler fatal branch -----------------------------

    /**
     * The load ends with a {@link DataFileParseException} naming the record's line (the
     * {@code name:} line, 3 in every fixture here, after the two {@code default:} lines) and the file, and quoting the
     * offending text. C's handler returns a parser error and {@code init_angband} quits.
     */
    private void assertFatal(String name, String content, String... expectedInMessage) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class, () -> load(name, DEFAULTS + content));
        assertTrue(thrown.getMessage().contains("line: 3"), thrown::getMessage);
        assertTrue(thrown.getMessage().contains(name), thrown::getMessage);
        for (String text : expectedInMessage) {
            assertTrue(thrown.getMessage().contains(text), thrown::getMessage);
        }
    }

    @Test
    void unknownTValEndsTheLoad() {
        // The message echoes the tval exactly as the file spelled it.
        assertFatal("bad-tval.txt", "name:notatval:Thing~\ngraphics:white\n",
                "illegal tValue value", "notatval");
    }

    @Test
    void unknownKindFlagEndsTheLoad() {
        assertFatal("bad-flag.txt",
                "name:sword:Bladed weapon~\ngraphics:white\nflags:NOTAFLAG\n",
                "illegal flag value", "NOTAFLAG");
    }

    @Test
    void unknownHatesFlagEndsTheLoad() {
        assertFatal("bad-hates.txt",
                "name:sword:Bladed weapon~\ngraphics:white\nflags:HATES_NOTANELEMENT\n",
                "illegal flag value", "HATES_NOTANELEMENT");
    }

    @Test
    void breakChanceTooBigForAnIntIsClampedWhereCWraps() throws IOException {
        // Accepted deviation (docs/Accepted_Deviations.md): C keeps the low 32 bits of the strtol
        // result, ParseUtils.parseIntString clamps, so the record loads with Integer.MAX_VALUE.
        ParseResult<ObjectBase> result = load("big-break.txt",
                DEFAULTS + "name:sword:Bladed weapon~\ngraphics:white\nbreak:99999999999999999999\n");

        assertEquals(Integer.MAX_VALUE, declared(result).get(0).getBreakPerc());
    }

    // ---- FLAG token: digit-bearing tail ----------------------------------

    @Test
    void digitBearingFlagLexesAsASingleFlagAndReachesTheAssembler() {
        // FLAG_BODY allows a digit tail; SHOW_2 is not a real KF_ or OF_ flag, so it must surface as
        // the assembler's "illegal flag value: SHOW_2" - proof it lexed as one FLAG rather than a
        // syntax error splitting on the digit.
        assertFatal("digit-flag.txt",
                "name:sword:Bladed weapon~\ngraphics:white\nflags:SHOW_2\n",
                "illegal flag value", "SHOW_2");
    }

    // ======================================================================
    // Reader contract against obj-init.c (261017)
    // ======================================================================

    /**
     * Every record of the upstream {@code object_base.txt}, worked out by reading the file, not by
     * running the reader: {@code tval | name | colour | break | max-stack | kind flags | hated
     * elements}. The two defaults are {@code break-chance:10} and {@code max-stack:40}; no record
     * sets {@code max-stack:} (the commented-out lines in the file are not directives), so every
     * stack size is 40. {@code gold} has no name part, which the assembler turns into {@code null}.
     */
    private static final String[][] UPSTREAM = {
            {"TV_CHEST", "Chest~", "slate", "10", "", "ACID,FIRE"},
            {"TV_SHOT", "Shot~", "light umber", "0", "SHOW_DICE", ""},
            {"TV_ARROW", "Arrow~", "light umber", "35", "SHOW_DICE", "ACID,FIRE"},
            {"TV_BOLT", "Bolt~", "light umber", "20", "SHOW_DICE", "ACID"},
            {"TV_BOW", "Bow~", "umber", "10", "SHOW_MULT", "ACID,FIRE"},
            {"TV_DIGGING", "Digger~", "slate", "10", "SHOW_DICE", ""},
            {"TV_HAFTED", "Hafted weapon~", "white", "10", "SHOW_DICE", "ACID,FIRE"},
            {"TV_POLEARM", "Polearm~", "white", "10", "SHOW_DICE", "ACID,FIRE"},
            {"TV_SWORD", "Bladed weapon~", "white", "10", "SHOW_DICE", "ACID"},
            {"TV_BOOTS", "Boot~", "light umber", "10", "", "ACID,FIRE"},
            {"TV_GLOVES", "Glove~", "light umber", "10", "", "ACID,FIRE"},
            {"TV_HELM", "Helm~", "light umber", "10", "", "ACID"},
            {"TV_CROWN", "Crown~", "light umber", "10", "", "ACID"},
            {"TV_SHIELD", "Shield~", "light umber", "10", "", "ACID"},
            {"TV_CLOAK", "Cloak~", "light umber", "10", "", "ACID,FIRE"},
            {"TV_SOFT_ARMOR", "Soft Armor~", "slate", "10", "", "ACID,FIRE"},
            {"TV_HARD_ARMOR", "Hard Armor~", "slate", "10", "", "ACID"},
            {"TV_DRAG_ARMOR", "Dragon Armor~", "slate", "10", "", ""},
            {"TV_LIGHT", "Light~", "yellow", "50", "", "FIRE"},
            {"TV_AMULET", "Amulet~", "orange", "10", "", ""},
            {"TV_RING", "Ring~", "red", "10", "", "ELEC"},
            {"TV_STAFF", "Staff~", "light umber", "10", "EASY_KNOW", "ACID,FIRE"},
            {"TV_WAND", "Wand~", "green", "10", "EASY_KNOW", "ELEC"},
            {"TV_ROD", "Rod~", "light purple", "10", "EASY_KNOW", "ELEC"},
            {"TV_SCROLL", "Scroll~", "white", "10", "EASY_KNOW", "ACID,FIRE"},
            {"TV_POTION", "Potion~", "light blue", "100", "EASY_KNOW", "COLD,SOUND,SHARD,ICE,FORCE"},
            {"TV_FLASK", "Flask~", "yellow", "100", "EASY_KNOW", "COLD,SOUND,SHARD,ICE,FORCE"},
            {"TV_FOOD", "Food", "light umber", "100", "EASY_KNOW", ""},
            {"TV_MUSHROOM", "Mushroom~", "light umber", "100", "EASY_KNOW", ""},
            {"TV_MAGIC_BOOK", "Magic Book~", "light red", "10", "EASY_KNOW", "FIRE"},
            {"TV_PRAYER_BOOK", "Prayer Book~", "light green", "10", "EASY_KNOW", "FIRE"},
            {"TV_NATURE_BOOK", "Nature Book~", "yellow", "10", "EASY_KNOW", "FIRE"},
            {"TV_SHADOW_BOOK", "Shadow Book~", "light purple", "10", "EASY_KNOW", "FIRE"},
            {"TV_GOLD", "", "light yellow", "10", "", ""},
    };

    private static Set<String> commaSet(String list) {
        return list.isEmpty() ? Set.of() : Set.of(list.split(","));
    }

    private static Set<String> kindFlagNames(ObjectBase base) {
        Set<String> names = new java.util.HashSet<>();
        for (ObjectKindFlag flag : base.getKindFlags()) {
            names.add(flag.name().substring("KF_".length()));
        }
        return names;
    }

    private static Set<String> hatedElementNames(ObjectBase base) {
        Set<String> names = new java.util.HashSet<>();
        base.getElementMap().forEach((element, info) -> {
            if (info.has(ElementInfoEnum.EL_INFO_HATES)) {
                names.add(element.name().substring("ELEM_".length()));
            }
        });
        return names;
    }

    /**
     * C's {@code kb_info} entry for a tval is the record's defaults, overlaid by whatever its
     * directives set. Each of the 34 shipped records is checked against the table above.
     */
    @Test
    void everyShippedRecordAgreesWithTheUpstreamFile() throws IOException {
        assertEquals(34, UPSTREAM.length, "the table must cover the whole file");
        List<ObjectBase> bases = declared(new ObjectBaseReader().parseWithResults(REAL_FILE));
        assertEquals(UPSTREAM.length, bases.size());

        for (int i = 0; i < UPSTREAM.length; i++) {
            String[] row = UPSTREAM[i];
            ObjectBase base = bases.get(i);
            String where = "record " + i + " (" + row[0] + ")";

            assertEquals(TValue.valueOf(row[0]), base.gettVal(), where + " tval");
            assertEquals(row[1].isEmpty() ? null : row[1], base.getName(), where + " name");
            assertEquals(ColourEnum.lookup(row[2]), base.getAttr(), where + " colour");
            assertEquals(Integer.parseInt(row[3]), base.getBreakPerc(), where + " break");
            assertEquals(40, base.getMaxStack(), where + " max-stack");
            assertEquals(commaSet(row[4]), kindFlagNames(base), where + " kind flags");
            assertEquals(commaSet(row[5]), hatedElementNames(base), where + " hated elements");
            assertTrue(base.getFlags().isEmpty(), where + " object flags");
            assertEquals(0, base.getNumSvals(), where + " num_svals starts at 0");
        }
    }

    /**
     * A hated element is stored as an {@code EL_INFO_HATES} entry and nothing else: no resistance
     * level, no {@code IGNORE} bit. C's {@code grab_element_flag} sets only that bit.
     */
    @Test
    void aHatedElementCarriesOnlyTheHatesBit() throws IOException {
        ObjectBase chest = declared(new ObjectBaseReader().parseWithResults(REAL_FILE)).get(0);

        assertEquals(Set.of(ElementEnum.ELEM_ACID, ElementEnum.ELEM_FIRE), chest.getElementMap().keySet());
        chest.getElementMap().values().forEach(info -> {
            assertEquals(0, info.getResLevel());
            assertEquals(List.of(ElementInfoEnum.EL_INFO_HATES), info.getFlags().toList());
        });
    }

    /**
     * The list is in file order, so it is not C's chain order, but C indexes {@code kb_info} by tval
     * and nothing reads the chain order afterwards.
     */
    @Test
    void realFileComesBackInFileOrderEndingWithTheSyntheticNone() throws IOException {
        List<ObjectBase> items = new ObjectBaseReader().parseWithResults(REAL_FILE).items();

        assertEquals(35, items.size());
        assertEquals(TValue.TV_CHEST, items.get(0).gettVal());
        assertEquals(TValue.TV_GOLD, items.get(33).gettVal());
        assertEquals(TValue.TV_NONE, items.get(34).gettVal());
    }

    @Test
    void parseReturnsTheSameItemsAsParseWithResults() throws IOException {
        ObjectBaseReader reader = new ObjectBaseReader();

        List<ObjectBase> viaParse = reader.parse(REAL_FILE);
        List<ObjectBase> viaResults = reader.parseWithResults(REAL_FILE).items();

        assertEquals(viaResults.size(), viaParse.size());
        for (int i = 0; i < viaResults.size(); i++) {
            assertEquals(viaResults.get(i).gettVal(), viaParse.get(i).gettVal());
            assertEquals(viaResults.get(i).getName(), viaParse.get(i).getName());
        }
    }

    // ---- The two error channels ------------------------------------------

    /**
     * C's {@code run_parse_object_base} calls {@code parse_file_quit_not_found}, which quits when
     * the file will not open. Java surfaces that as an {@link IOException} and lets the caller decide.
     */
    @Test
    void aMissingFileIsAnIOExceptionOnBothEntryPoints() {
        String missing = tempDir.resolve("no-such-file.txt").toString();

        assertThrows(IOException.class, () -> new ObjectBaseReader().parse(missing));
        assertThrows(IOException.class, () -> new ObjectBaseReader().parseWithResults(missing));
    }

    /** A syntax error ends the load on both entry points; {@code parse} no longer hides it. */
    @Test
    void aSyntaxErrorEndsTheLoadOnBothEntryPoints() throws IOException {
        // A record directive before any name: is a syntax error here and in C
        // (PARSE_ERROR_MISSING_RECORD_HEADER), so this stays one however the grammar loosens.
        String file = tempFile("syntax.txt", DEFAULTS + "break:5\nname:sword:S~\ngraphics:white\n");

        assertThrows(ParseCancellationException.class, () -> new ObjectBaseReader().parseWithResults(file));

        assertThrows(ParseCancellationException.class, () -> new ObjectBaseReader().parse(file));
    }

    /**
     * C's first parser error ends the whole file, so a good record after a bad one does not rescue
     * the load, and no partial list is returned.
     */
    @Test
    void aBadRecordEndsTheLoadEvenWhenALaterRecordIsGood() {
        assertThrows(DataFileParseException.class, () -> load("bad-then-good.txt", DEFAULTS + "name:notatval:T~\ngraphics:white\nname:sword:S~\ngraphics:white\n"));
    }

    // ---- Duplicate tval: C keeps the first in the file -------------------

    /**
     * C walks its chain from the last record to the first, copying each into {@code kb_info[tval]},
     * so for a repeated tval the earliest record is written last and wins. The Java list keeps both
     * in file order, and {@code ObjectRegistry.getBaseFromTVal} takes the first match, so the same
     * record wins.
     */
    @Test
    void aRepeatedTvalKeepsBothRecordsWithTheFirstOneFirst() throws IOException {
        ParseResult<ObjectBase> result = load("dup-tval.txt", DEFAULTS + "name:sword:First~\ngraphics:white\nbreak:1\nname:sword:Second~\ngraphics:red\nbreak:2\n");

        List<ObjectBase> swords = declared(result);
        assertEquals(2, swords.size());
        assertEquals("First~", swords.get(0).getName());
        assertEquals(1, swords.get(0).getBreakPerc());
        assertEquals("Second~", swords.get(1).getName());
    }

    // ---- Directives and defaults (C: parse_object_base_*) ----------------

    /**
     * {@code parse_object_base_defaults}: a later {@code default:} line overwrites an earlier one
     * for the records that follow both.
     */
    @Test
    void aLaterDefaultOverwritesAnEarlierOne() throws IOException {
        ParseResult<ObjectBase> result = load("two-defaults.txt",
                "default:break-chance:10\ndefault:break-chance:25\ndefault:max-stack:40\n"
                        + "name:sword:S~\ngraphics:white\n");

        assertEquals(25, declared(result).get(0).getBreakPerc());
    }

    /**
     * {@code parse_object_base_name} copies the defaults into a new record whole, so a record with
     * its own {@code break:} keeps it and still takes the default {@code max-stack}.
     */
    @Test
    void eachDefaultFillsOnlyTheFieldTheRecordLeftOut() throws IOException {
        ParseResult<ObjectBase> result = load("partial.txt", DEFAULTS + "name:sword:S~\ngraphics:white\nbreak:3\nname:shot:T~\ngraphics:white\nmax-stack:7\n");

        ObjectBase sword = declared(result).get(0);
        ObjectBase shot = declared(result).get(1);
        assertEquals(3, sword.getBreakPerc());
        assertEquals(40, sword.getMaxStack());
        assertEquals(10, shot.getBreakPerc());
        assertEquals(7, shot.getMaxStack());
    }

    /** {@code parse_object_base_break} stores the int as read, so a negative value is not rejected. */
    @Test
    void aNegativeBreakChanceIsStoredAsGiven() throws IOException {
        ParseResult<ObjectBase> result = load("neg-break.txt",
                DEFAULTS + "name:sword:S~\ngraphics:white\nbreak:-5\n");

        assertEquals(-5, declared(result).get(0).getBreakPerc());
    }

    /** {@code tval_find_idx} accepts a number below {@code TV_MAX}; sword is tval 9. */
    @Test
    void aNumericTvalResolvesAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("numeric-tval.txt",
                DEFAULTS + "name:9:S~\ngraphics:white\n");

        assertEquals(TValue.TV_SWORD, declared(result).get(0).gettVal());
    }

    /** {@code tval_find_idx} compares with {@code my_stricmp}, and so does the colour lookup. */
    @Test
    void tvalAndColourNamesMatchIgnoringCase() throws IOException {
        ParseResult<ObjectBase> result = load("case.txt",
                DEFAULTS + "name:SWORD:S~\ngraphics:LIGHT UMBER\n");

        assertEquals(TValue.TV_SWORD, declared(result).get(0).gettVal());
        assertEquals(ColourEnum.lookup("light umber"), declared(result).get(0).getAttr());
    }

    /**
     * {@code parse_object_base_graphics} sends a one-character colour to {@code color_char_to_attr},
     * which is case-sensitive: {@code w} is white and {@code W} is light slate.
     */
    @Test
    void aOneCharacterColourIsLookedUpByItsIndexCharacter() throws IOException {
        ParseResult<ObjectBase> result = load("char-colour.txt", DEFAULTS + "name:sword:S~\ngraphics:w\nname:shot:T~\ngraphics:W\n");

        assertEquals(ColourEnum.COLOUR_WHITE, declared(result).get(0).getAttr());
        assertEquals(ColourEnum.COLOUR_LIGHT_SLATE, declared(result).get(1).getAttr());
    }

    /**
     * {@code parse_object_base_flags} splits on spaces and pipes, so {@code A|B} with no spaces is
     * two flags. Several {@code flags:} lines accumulate; the kind flags and the hated elements
     * end up in their own sets.
     */
    @Test
    void flagsSplitOnPipesWithOrWithoutSpacesAndAccumulateAcrossLines() throws IOException {
        ParseResult<ObjectBase> result = load("flags.txt", DEFAULTS + "name:sword:S~\ngraphics:white\nflags:HATES_ACID|EASY_KNOW\nflags:HATES_COLD | SHOW_DICE\n");

        ObjectBase base = declared(result).get(0);
        assertEquals(Set.of("EASY_KNOW", "SHOW_DICE"), kindFlagNames(base));
        assertEquals(Set.of("ACID", "COLD"), hatedElementNames(base));
    }

    @Test
    void aNameWithNoPluralPartLoadsWithANullName() throws IOException {
        ParseResult<ObjectBase> result = load("no-plural.txt",
                DEFAULTS + "name:gold\ngraphics:light yellow\n");

        assertNull(declared(result).get(0).getName(), "C leaves the name NULL");
    }

    @Test
    void windowsLineEndingsLoadTheSameAsUnix() throws IOException {
        String body = DEFAULTS + "name:sword:S~\ngraphics:white\nflags:HATES_ACID\n".replace("\n", "\r\n");

        ParseResult<ObjectBase> result = load("crlf.txt", body);

        assertEquals(Set.of("ACID"), hatedElementNames(declared(result).get(0)));
    }

    // ---- Where C accepts and the grammar does not (docs/grammar_issues.md) ----

    private void assertHardError(String name, String content) throws IOException {
        assertThrows(ParseCancellationException.class, () -> load(name, content));

    }

    /**
     * C: any number of {@code default:} lines, including none. {@code init_parse_object_base}
     * {@code mem_zalloc}s the parse data, so with no {@code default:} line a record that gives no
     * {@code break:} or {@code max-stack:} takes 0 for both.
     */
    @Test
    void aFileWithNoDefaultLineLoadsWithZeroDefaultsAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("no-default.txt", "name:sword:S~\ngraphics:white\n");

        assertEquals(1, declared(result).size());
        ObjectBase base = declared(result).get(0);
        assertEquals(TValue.TV_SWORD, base.gettVal());
        assertEquals(0, base.getBreakPerc(), "no default: line, so break chance is C's zeroed 0");
        assertEquals(0, base.getMaxStack(), "no default: line, so max stack is C's zeroed 0");
    }

    /** C: giving only one of the two {@code default:} values leaves the other at the zeroed 0. */
    @Test
    void aFileWithOnlyOneDefaultLineLeavesTheOtherAtZeroAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("one-default.txt",
                "default:max-stack:40\nname:sword:S~\ngraphics:white\n");

        ObjectBase base = declared(result).get(0);
        assertEquals(0, base.getBreakPerc(), "break chance was never given, so it is 0");
        assertEquals(40, base.getMaxStack());
    }

    /**
     * C: a {@code default:} line anywhere, affecting only the records after it, so here {@code A}
     * would keep the break chance of 10 and {@code B} would take 99. The grammar takes the
     * {@code default:} lines only before the first {@code name:}, so this ends the load.
     *
     * <p>Accepted deviation ("A {@code default:} line after the first {@code name:} ends the load,
     * where C applies it to the records that follow" under "Object base" in
     * {@code docs/Accepted_Deviations.md}), parked for a later version. When the {@code file} rule
     * takes the line, this goes red: flip it to read {@code A} as 10 and {@code B} as 99 and
     * remove the entry.
     */
    @Test
    void aDefaultLineAfterARecordIsAHardErrorHereWhereCAcceptsIt() throws IOException {
        assertHardError("late-default.txt", DEFAULTS + "name:sword:A~\ngraphics:white\ndefault:break-chance:99\nname:shot:B~\ngraphics:red\n");
    }

    /**
     * C: a {@code default:} line between a {@code name:} and the record's own directives changes
     * nothing for that record, whose defaults were copied at {@code name:}, and the
     * {@code graphics:} line after it still belongs to the same record. The {@code object_base}
     * rule has no {@code default:} alternative, so this ends the load.
     *
     * <p>Accepted deviation, the second shape of the entry named on
     * {@link #aDefaultLineAfterARecordIsAHardErrorHereWhereCAcceptsIt}. When the rule takes the
     * line, this goes red: flip it to expect a white record with a break chance of 10.
     */
    @Test
    void aDefaultLineInsideARecordIsAHardErrorHereWhereCAcceptsIt() throws IOException {
        assertHardError("inner-default.txt", DEFAULTS + "name:sword:A~\ndefault:break-chance:99\ngraphics:white\n");
    }

    /**
     * C: a file with no record at all leaves {@code kb_info} zeroed, so nothing is declared and only
     * the synthetic {@code TV_NONE} base the assembler appends is left.
     */
    @Test
    void aFileWithNoRecordLoadsOnlyTheSyntheticNoneBaseAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("no-records.txt", DEFAULTS);

        assertEquals(0, declared(result).size(), "no record, so nothing is declared");
        assertEquals(1, result.items().size(), "only the synthetic TV_NONE base is left");
        assertEquals(TValue.TV_NONE, result.items().get(0).gettVal());
    }

    /**
     * C: {@code graphics:} is optional, and a record without one keeps colour 0, which is
     * {@link ColourEnum#COLOUR_DARK}. The file-wide defaults still fill the break chance and stack.
     */
    @Test
    void aRecordWithNoGraphicsLineLoadsWithDarkAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("no-graphics.txt", DEFAULTS + "name:sword:S~\n");

        assertEquals(1, declared(result).size());
        ObjectBase base = declared(result).get(0);
        assertEquals(TValue.TV_SWORD, base.gettVal());
        assertEquals(ColourEnum.COLOUR_DARK, base.getAttr(), "no graphics: line, so colour is C's zero");
        assertEquals(10, base.getBreakPerc(), "the file-wide break-chance default");
        assertEquals(40, base.getMaxStack(), "the file-wide max-stack default");
    }

    /** C: the record directives may come in any order, so {@code max-stack:} may precede {@code break:}. */
    @Test
    void maxStackBeforeBreakLoadsAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("order.txt",
                DEFAULTS + "name:sword:S~\ngraphics:white\nmax-stack:5\nbreak:3\n");

        assertEquals(1, declared(result).size());
        ObjectBase base = declared(result).get(0);
        assertEquals(3, base.getBreakPerc());
        assertEquals(5, base.getMaxStack());
        assertEquals(ColourEnum.COLOUR_WHITE, base.getAttr());
    }

    /**
     * C: a repeated {@code break:} overwrites the first, so the last one wins. The other default,
     * the max stack, is untouched.
     */
    @Test
    void aRepeatedBreakLineOverwritesAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("repeat-break.txt",
                DEFAULTS + "name:sword:S~\ngraphics:white\nbreak:3\nbreak:4\n");

        assertEquals(1, declared(result).size());
        ObjectBase base = declared(result).get(0);
        assertEquals(4, base.getBreakPerc(), "the later break: line replaces the earlier");
        assertEquals(40, base.getMaxStack(), "max stack was not given, so it keeps the file default");
    }

    /**
     * C: the directives come in any order, so {@code flags:} and {@code break:} may precede
     * {@code graphics:}. Each lands on its own field.
     */
    @Test
    void flagsAndBreakBeforeGraphicsLoadAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("flags-first.txt",
                DEFAULTS + "name:sword:S~\nflags:HATES_ACID\nbreak:3\ngraphics:white\n");

        assertEquals(1, declared(result).size());
        ObjectBase base = declared(result).get(0);
        assertEquals(ColourEnum.COLOUR_WHITE, base.getAttr());
        assertEquals(3, base.getBreakPerc());
        assertEquals(40, base.getMaxStack(), "max stack was not given, so it keeps the file default");
        assertEquals(Set.of("ACID"), hatedElementNames(base));
    }

    /** C: a repeated {@code graphics:} overwrites the first, so the last colour wins. */
    @Test
    void aRepeatedGraphicsLineOverwritesAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("repeat-graphics.txt",
                DEFAULTS + "name:sword:S~\ngraphics:white\ngraphics:red\n");

        assertEquals(ColourEnum.COLOUR_RED, declared(result).get(0).getAttr());
        assertEquals(10, declared(result).get(0).getBreakPerc(), "break was not given, so it keeps the file default");
    }

    /** C: a repeated {@code max-stack:} overwrites the first, so the last value wins. */
    @Test
    void aRepeatedMaxStackLineOverwritesAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("repeat-max-stack.txt",
                DEFAULTS + "name:sword:S~\nmax-stack:5\nmax-stack:6\n");

        assertEquals(6, declared(result).get(0).getMaxStack());
        assertEquals(10, declared(result).get(0).getBreakPerc(), "break was not given, so it keeps the file default");
    }

    /**
     * C: {@code flags:} lines accumulate wherever they sit, even with other directives between
     * them, and the other directives still land on their own fields.
     */
    @Test
    void flagsLinesSeparatedByOtherDirectivesStillAccumulateAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("interleaved.txt", DEFAULTS
                + "name:sword:S~\nflags:HATES_ACID\nbreak:3\nflags:SHOW_DICE\ngraphics:red\nflags:EASY_KNOW\n");

        ObjectBase base = declared(result).get(0);
        assertEquals(Set.of("SHOW_DICE", "EASY_KNOW"), kindFlagNames(base));
        assertEquals(Set.of("ACID"), hatedElementNames(base));
        assertEquals(3, base.getBreakPerc());
        assertEquals(ColourEnum.COLOUR_RED, base.getAttr());
    }

    /** C: a record may be a {@code name:} line and nothing else, several in a row. */
    @Test
    void consecutiveNameOnlyRecordsLoadWithTheDefaultsAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("names-only.txt",
                DEFAULTS + "name:sword:S~\nname:shot:T~\n");

        assertEquals(2, declared(result).size());
        for (ObjectBase base : declared(result)) {
            assertEquals(ColourEnum.COLOUR_DARK, base.getAttr());
            assertEquals(10, base.getBreakPerc());
            assertEquals(40, base.getMaxStack());
        }
    }

    /** A {@code graphics:} line as the last line, with no final newline, loads in C and here. */
    @Test
    void aGraphicsLineWithNoFinalNewlineLoadsAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("graphics-eof.txt",
                DEFAULTS + "name:sword:S~\ngraphics:red");

        assertEquals(ColourEnum.COLOUR_RED, declared(result).get(0).getAttr());
    }

    /**
     * C: a {@code name:} line with no plural part as the last line, with no final newline, is read
     * like any other. The second {@code name} alternative takes {@code NAME_EOL} as optional, so the
     * record loads as a {@code TV_GOLD} base with a {@code null} name and the file-wide defaults.
     *
     * <p>Function aNameLineWithNoFinalNewlineLoadsAsInC coded on 261212, commented in full on
     * 261212. Flipped on 261212 from aNameLineWithNoFinalNewlineIsAHardErrorHereWhereCAcceptsIt.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aNameLineWithNoFinalNewlineLoadsAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("name-eof.txt", DEFAULTS + "name:gold");

        assertEquals(1, declared(result).size());
        ObjectBase base = declared(result).get(0);
        assertEquals(TValue.TV_GOLD, base.gettVal());
        assertNull(base.getName(), "no plural part, so the name is null");
        assertEquals(ColourEnum.COLOUR_DARK, base.getAttr());
        assertEquals(10, base.getBreakPerc());
        assertEquals(40, base.getMaxStack());
    }

    // ---- flags: separators (Stage 7d) ------------------------------------

    /**
     * The separators C's {@code strtok(s, " |")} treats as one: any run of blanks and bars. An
     * interior tab is left out, as it is an accepted Stage 6 deviation.
     *
     * <p>Field LIST_SEPARATORS coded on 261120, commented in full on 261120.
     */
    private static final List<String> LIST_SEPARATORS = List.of(
            " ", "    ", "|", " |", "| ", " | ", " |  ", "  |  ", "||", " | | ", "| |", " |  | ");

    /**
     * Loads one {@code sword} record holding {@code flagsLine}, and returns the base it declares.
     * Mid-file, a {@code graphics:} line follows the list; as the last line, the list ends the file
     * with no final newline.
     *
     * <p>Function swordWithFlags coded on 261120, commented in full on 261120.
     *
     * @param file      the temporary file name
     * @param flagsLine the whole {@code flags:} line, without a newline
     * @param lastLine  {@code true} to end the file on the list with no final newline
     * @return the one declared base
     * @throws IOException if the temporary file cannot be written
     */
    private ObjectBase swordWithFlags(String file, String flagsLine, boolean lastLine) throws IOException {
        String tail = lastLine ? "" : "\ngraphics:white\n";
        return declared(load(file, DEFAULTS + "name:sword:S~\n" + flagsLine + tail)).get(0);
    }

    /**
     * {@code parse_object_base_flags} in {@code obj-init.c} splits with {@code strtok(s, " |")}, so
     * any run of blanks and bars between two names is one separator: {@code HATES_ACID SHOW_DICE},
     * {@code HATES_ACID||SHOW_DICE} and {@code HATES_ACID | | SHOW_DICE} all give the hated element
     * and the kind flag. Three names with mixed separators give all three.
     *
     * <p>Function anyRunOfBlanksAndBarsSeparatesFlagsAsInC coded on 261120, commented in full on
     * 261120.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void anyRunOfBlanksAndBarsSeparatesFlagsAsInC() throws IOException {
        int n = 0;
        for (String sep : LIST_SEPARATORS) {
            String line = "flags:HATES_ACID" + sep + "SHOW_DICE";
            ObjectBase base = swordWithFlags("flags-sep-" + n++ + ".txt", line, false);

            assertEquals(Set.of("ACID"), hatedElementNames(base), "[" + line + "]");
            assertEquals(Set.of("SHOW_DICE"), kindFlagNames(base), "[" + line + "]");
        }

        String three = "flags:HATES_ACID HATES_FIRE | SHOW_DICE";
        ObjectBase base = swordWithFlags("flags-three.txt", three, false);
        assertEquals(Set.of("ACID", "FIRE"), hatedElementNames(base), "[" + three + "]");
        assertEquals(Set.of("SHOW_DICE"), kindFlagNames(base), "[" + three + "]");
    }

    /**
     * C's {@code strtok} skips a run of delimiters at the start of the value and one at the end, so
     * {@code flags: SHOW_DICE}, {@code flags:| SHOW_DICE} and {@code flags:SHOW_DICE | | } each give
     * the one kind flag and nothing else.
     *
     * <p>Function aLeadingOrTrailingDelimiterOnFlagsLoadsAsInC coded on 261120, commented in full on
     * 261120.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aLeadingOrTrailingDelimiterOnFlagsLoadsAsInC() throws IOException {
        int n = 0;
        for (String shape : List.of(" %s", "  %s", "|%s", "| %s", " | | %s",
                "%s ", "%s |", "%s||", "%s | | ")) {
            String line = "flags:" + shape.formatted("SHOW_DICE");
            ObjectBase base = swordWithFlags("flags-edge-" + n++ + ".txt", line, false);

            assertEquals(Set.of("SHOW_DICE"), kindFlagNames(base), "[" + line + "]");
            assertEquals(Set.of(), hatedElementNames(base), "[" + line + "]");
        }
    }

    /**
     * A value of delimiters only, or blanks only, reaches C's handler as a non-empty {@code str};
     * {@code strtok} finds no name, the loop never runs and the handler returns
     * {@code PARSE_ERROR_NONE}. The record loads with no flags.
     *
     * <p>Function aDelimiterOrBlankOnlyFlagsLineLoadsWithNoFlagsAsInC coded on 261120, commented in
     * full on 261120.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aDelimiterOrBlankOnlyFlagsLineLoadsWithNoFlagsAsInC() throws IOException {
        int n = 0;
        for (String value : List.of("|", "||", "| |", " ", "   ", " | ")) {
            String line = "flags:" + value;
            ObjectBase base = swordWithFlags("flags-empty-" + n++ + ".txt", line, false);

            assertEquals(Set.of(), kindFlagNames(base), "[" + line + "]");
            assertEquals(Set.of(), hatedElementNames(base), "[" + line + "]");
        }
    }

    /**
     * C reads a last line that has no final newline, so a {@code flags:} line at the very end of the
     * file gives the same answer as the same line followed by a newline: the kind flag whether the
     * line ends on the name, on a trailing bar or after a leading one, both names for two, and
     * nothing for a bar alone. {@code FLAG_EOL} is skipped, so the parser never needs to see the
     * line end.
     *
     * <p>Function aFlagsLineWithNoFinalNewlineLoadsAsInC coded on 261120, commented in full on
     * 261120. Flipped on 261120 from aFlagsLineWithNoFinalNewlineIsAHardErrorHereWhereCAcceptsIt.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aFlagsLineWithNoFinalNewlineLoadsAsInC() throws IOException {
        int n = 0;
        for (String shape : List.of("%s", "%s |", "| %s")) {
            String line = "flags:" + shape.formatted("SHOW_DICE");
            ObjectBase base = swordWithFlags("flags-last-" + n++ + ".txt", line, true);

            assertEquals(Set.of("SHOW_DICE"), kindFlagNames(base), "[" + line + " last line]");
        }

        ObjectBase two = swordWithFlags("flags-last-two.txt", "flags:HATES_ACID SHOW_DICE", true);
        assertEquals(Set.of("ACID"), hatedElementNames(two), "[flags:HATES_ACID SHOW_DICE last line]");
        assertEquals(Set.of("SHOW_DICE"), kindFlagNames(two), "[flags:HATES_ACID SHOW_DICE last line]");

        ObjectBase bar = swordWithFlags("flags-last-bar.txt", "flags:|", true);
        assertEquals(Set.of(), kindFlagNames(bar), "[flags:| last line]");
        assertEquals(Set.of(), hatedElementNames(bar), "[flags:| last line]");
    }

    /**
     * {@code flags} is a required {@code str} in C's object base parser, so a bare {@code flags:}
     * is {@code PARSE_ERROR_MISSING_FIELD} and stops the load. The grammar cannot tell a bare line
     * from {@code flags: }, which C loads (the {@code NL} fragment takes the blanks before the
     * newline), and treats both as a list with no flags, in the middle of a file and on its last
     * line. Parked 2026-11-19 for every such list, in {@code docs/Parked.md} (the bare-against-blank
     * item).
     *
     * <p>Function aBareFlagsLineLoadsWithNoFlagsHereWhereCRefusesIt coded on 261120, commented in
     * full on 261120.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aBareFlagsLineLoadsWithNoFlagsHereWhereCRefusesIt() throws IOException {
        ObjectBase mid = swordWithFlags("flags-bare.txt", "flags:", false);
        assertEquals(Set.of(), kindFlagNames(mid), "[flags:]");
        assertEquals(Set.of(), hatedElementNames(mid), "[flags:]");

        ObjectBase last = swordWithFlags("flags-bare-last.txt", "flags:", true);
        assertEquals(Set.of(), kindFlagNames(last), "[flags: last line]");
        assertEquals(Set.of(), hatedElementNames(last), "[flags: last line]");
    }

    // ---- Where C and Java agree on failing -------------------------------

    /** {@code PARSE_ERROR_MISSING_RECORD_HEADER}: a record directive before any {@code name:}. */
    @Test
    void aRecordDirectiveBeforeAnyNameIsAHardError() throws IOException {
        assertHardError("before-name.txt", DEFAULTS + "break:5\nname:sword:S~\ngraphics:white\n");
        assertHardError("before-name2.txt", DEFAULTS + "graphics:white\nname:sword:S~\ngraphics:white\n");
        assertHardError("before-name3.txt", DEFAULTS + "flags:SHOW_DICE\nname:sword:S~\ngraphics:white\n");
    }

    /**
     * {@code parser_getint} gives {@code PARSE_ERROR_NOT_NUMBER} for a {@code break:},
     * {@code max-stack:} or {@code default:} value that is not a number, and for one that is missing,
     * and the load stops. Java's integer token always holds a digit, so each is a syntax error from
     * {@code GrammarDriver.run}, never an assembler error.
     *
     * <p>Function aValueThatIsNotANumberIsAHardError coded on 261212, commented in full on 261212.
     *
     * @throws IOException if a temporary file cannot be written
     */
    @Test
    void aValueThatIsNotANumberIsAHardError() throws IOException {
        String record = "name:sword:S~\ngraphics:white\n";

        assertHardError("break-word.txt", DEFAULTS + record + "break:abc\n");
        assertHardError("break-bare.txt", DEFAULTS + record + "break:\n");
        assertHardError("max-stack-word.txt", DEFAULTS + record + "max-stack:abc\n");
        assertHardError("max-stack-bare.txt", DEFAULTS + record + "max-stack:\n");
        assertHardError("default-break-word.txt",
                "default:break-chance:abc\ndefault:max-stack:40\n" + record);
        assertHardError("default-max-stack-bare.txt",
                "default:break-chance:10\ndefault:max-stack:\n" + record);
    }

    /** {@code PARSE_ERROR_UNDEFINED_DIRECTIVE}: a {@code default:} label other than the two C knows. */
    @Test
    void anUnknownDefaultLabelIsAHardError() throws IOException {
        assertHardError("bad-default.txt",
                "default:weight:5\n" + DEFAULTS + "name:sword:S~\ngraphics:white\n");
    }

    /**
     * C meets the lines in file order, so {@code name:notatval} returns
     * {@code PARSE_ERROR_UNRECOGNISED_TVAL} at line 3 and the load stops there; the {@code break:abc}
     * below it is never read. The grammar parses the whole file before the assembler runs, so here
     * the later syntax error is thrown from {@code GrammarDriver.run} as a {@code ParseCancellationException}
     * and the earlier bad tval is never reported as a {@code DataFileParseException}. The load ends
     * either way (accepted 261211, "Syntax errors reported first").
     *
     * <p>Function aLaterSyntaxErrorIsReportedAheadOfAnEarlierBadTval coded on 261212, commented in
     * full on 261212.
     */
    @Test
    void aLaterSyntaxErrorIsReportedAheadOfAnEarlierBadTval() {
        assertThrows(ParseCancellationException.class, () -> load("late-syntax.txt",
                DEFAULTS + "name:notatval:Thing~\ngraphics:white\nname:sword:S~\nbreak:abc\n"));
    }

    // ---- Where the assembler once differed from C (docs/Assembler_Issues.md) ----

    /**
     * {@code color_text_to_attr} falls back to white for a name it does not know, with no error,
     * and so does the assembler.
     */
    @Test
    void anUnknownColourIsWhiteAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("bad-colour.txt",
                DEFAULTS + "name:sword:S~\ngraphics:nosuchcolour\n");

        assertEquals(ColourEnum.COLOUR_WHITE, declared(result).get(0).getAttr());
    }

    /**
     * {@code grab_element_flag} accepts {@code IGNORE_<element>} as well as {@code HATES_<element>},
     * setting {@code EL_INFO_IGNORE} on the element and nothing else.
     */
    @Test
    void anIgnoreElementFlagSetsTheIgnoreBitAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("ignore.txt",
                DEFAULTS + "name:sword:S~\ngraphics:white\nflags:IGNORE_ACID\n");

        ObjectBase base = declared(result).get(0);
        assertEquals(Set.of(ElementEnum.ELEM_ACID), base.getElementMap().keySet());
        assertEquals(List.of(ElementInfoEnum.EL_INFO_IGNORE),
                base.getElementMap().get(ElementEnum.ELEM_ACID).getFlags().toList());
    }

    /**
     * With only one of the two defaults given, a record that leaves out the other gets "" from the
     * grammar, which {@code ParseUtils.parseIntString} reads as 0, the value C's zeroed defaults
     * give it.
     */
    @Test
    void aMissingDefaultStoresZeroAsInC() throws IOException {
        ParseResult<ObjectBase> result = load("one-default.txt",
                "default:break-chance:7\nname:sword:S~\ngraphics:white\n");

        assertEquals(7, declared(result).get(0).getBreakPerc());
        assertEquals(0, declared(result).get(0).getMaxStack());
    }
}
