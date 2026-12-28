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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.objects.Flavour;
import uk.co.jackoftradesltd.middle.objects.FlavourKind;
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
 * End-to-end throughput tests for {@link FlavourReader}: file text -> {@code FlavourLexer}/
 * {@code FlavourGrammar} -> {@link uk.co.jackoftradesltd.backend.parser.flavour.FlavourKindParseRecord}
 * -> {@link uk.co.jackoftradesltd.backend.parser.flavour.FlavourKindAssembler} (which delegates the
 * per-record leg to {@link uk.co.jackoftradesltd.backend.parser.flavour.FlavourAssembler}) ->
 * {@link FlavourKind}/{@link Flavour}.
 *
 * <p><b>Why the heavy seeding.</b> A {@code fixed:} line names its object sub-type by symbol
 * (e.g. {@code fixed:1:Ring of Power:...}), and the assembler resolves that symbol the way C's
 * {@code lookup_sval} does — against the loaded {@code ObjectKind} table
 * ({@link ObjectRegistry#lookupObjectKind(TValue, String)}). Crucially, none of the eight
 * {@code fixed:} sval names exist in {@code object.txt}; every one is an artifact base-object
 * ({@code base-object:ring:Ring of Power}, {@code base-object:amulet:Amulet}, ...) that
 * {@code artifact.txt} <em>synthesises</em> a kind for. So {@link #seed()} has to reproduce the
 * real {@code init()} load order up to and including artifacts — object.txt kinds registered via
 * {@code addObjectKind}, then {@code artifact.txt} run so its synthesis appends the eight special
 * kinds — before flavours can resolve. This mirrors {@code init()}, where {@code loadFlavours()}
 * runs after {@code loadArtifacts()}. Registries are restored in {@link #restore()} so no global
 * state leaks into other suites.
 *
 * <p>Test class FlavourReaderTest coded before 261105, updated on 261105 for the removal of the
 * soft-error path and the {@code record-count:} header, updated on 261211 for the
 * {@code FlavourReader} onceover (one unknown-colour pin, an empty section dropped, two pins
 * tightened).
 *
 * @author Rowan Crowther
 */
class FlavourReaderTest {

    private static final String FLAVOUR_FILE = "lib/gamedata/flavor.txt";
    private static final String PAIN_FILE = "lib/gamedata/pain.txt";
    private static final String BASE_FILE = "lib/gamedata/monster_base.txt";
    private static final String SUMMON_FILE = "lib/gamedata/summon.txt";
    private static final String SLAY_FILE = "lib/gamedata/slay.txt";
    private static final String BRAND_FILE = "lib/gamedata/brand.txt";
    private static final String OBJECT_BASE_FILE = "lib/gamedata/object_base.txt";
    private static final String OBJECT_FILE = "lib/gamedata/object.txt";
    private static final String SHAPE_FILE = "lib/gamedata/shape.txt";
    private static final String CURSE_FILE = "lib/gamedata/curse.txt";
    private static final String ACTIVATION_FILE = "lib/gamedata/activation.txt";
    private static final String ARTIFACT_FILE = "lib/gamedata/artifact.txt";

    private static Object savedPains, savedBases, savedSummons, savedSlays,
            savedBrands, savedObjectBases, savedCurses, savedActivations,
            savedObjectKinds, savedKindsByTvalSval, savedObjectBaseKindMax, savedPlayerShapes;

    /**
     * The one shared load of the real file; the happy-path tests assert against this.
     */
    private static ParseResult<FlavourKind> result;

    @TempDir
    Path tempDir;

    /**
     * Reproduces the real {@code init()} load order up to artifacts, then loads the real
     * {@code flavor.txt} once. The object-kind table must hold the artifact-synthesised special
     * kinds before flavours run, or every {@code fixed:} sval lookup returns null.
     */
    @BeforeAll
    static void seed() throws Exception {
        // Dependency order for object.txt + artifact.txt: pains <- bases <- summons/slays;
        // object bases + summons <- curses; activations for artifact act: lines.
        savedPains = setStatic("monsterPains", new PainReader().parseWithResults(PAIN_FILE).items());
        savedBases = setStatic("monsterBases", new MonsterBaseReader().parseWithResults(BASE_FILE).items());
        savedSummons = setStatic("summons", new SummonReader().parseWithResults(SUMMON_FILE).items());
        savedSlays = setStatic("slays", new SlayReader().parseWithResults(SLAY_FILE).items());
        savedBrands = setStatic("brands", new BrandReader().parseWithResults(BRAND_FILE).items());
        savedObjectBases = setStatic("objectBases", new ObjectBaseReader().parseWithResults(OBJECT_BASE_FILE).items());
        savedCurses = setStatic("curses", new CurseReader().parseWithResults(CURSE_FILE).items());
        savedActivations = setStatic("activations", new ActivationReader().parseWithResults(ACTIVATION_FILE).items());

        // object.txt's effects include EST_SHAPECHANGE, whose subtype resolves against playerShapes.
        savedPlayerShapes = setStatic("playerShapes", new ShapeReader().parseWithResults(SHAPE_FILE).items());

        // Register object.txt kinds exactly as loadItemObjects() does (addObjectKind allocates the
        // sval + kind index), record the ordinary-kind ceiling, then run artifact.txt so its
        // synthesis appends the special kinds the fixed: flavours point at.
        savedObjectKinds = setStatic("objectKinds", new ArrayList<ObjectKind>());
        savedKindsByTvalSval = setStatic("kindsByTvalSval", new HashMap<TValue, Map<Integer, ObjectKind>>());
        for (ObjectKind kind : new ItemObjectReader().parseWithResults(OBJECT_FILE).items()) {
            ObjectRegistry.addObjectKind(kind);
        }
        savedObjectBaseKindMax = setStatic("objectBaseKindMax", ObjectRegistry.getObjectKindCount());
        new ArtifactReader().parseWithResults(ARTIFACT_FILE).items();

        result = new FlavourReader().parseWithResults(FLAVOUR_FILE);
    }

    /**
     * Restores the registries mutated by {@link #seed()} so shared static state on
     * the registries do not leak into other suites.
     */
    @AfterAll
    static void restore() throws Exception {
        setStatic("monsterPains", savedPains);
        setStatic("monsterBases", savedBases);
        setStatic("summons", savedSummons);
        setStatic("slays", savedSlays);
        setStatic("brands", savedBrands);
        setStatic("objectBases", savedObjectBases);
        setStatic("curses", savedCurses);
        setStatic("activations", savedActivations);
        setStatic("objectKinds", savedObjectKinds);
        setStatic("kindsByTvalSval", savedKindsByTvalSval);
        setStatic("objectBaseKindMax", savedObjectBaseKindMax);
        setStatic("playerShapes", savedPlayerShapes);
    }

    // ---- fixture + helpers ------------------------------------------------

    /**
     * Writes {@code content} to a temp file and drives it through the reader.
     */
    private ParseResult<FlavourKind> load(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return new FlavourReader().parseWithResults(file.toString());
    }


    private static Object setStatic(String field, Object value) throws Exception {
        Field f = RegistrySeeding.resolve(field);
        f.setAccessible(true);
        Object old = f.get(null);
        f.set(null, value);
        return old;
    }

    /**
     * The kind block for {@code tval} in the shared real-file result, or null.
     */
    private static FlavourKind kind(TValue tval) {
        for (FlavourKind k : result.items()) {
            if (k.getValue() == tval) return k;
        }
        return null;
    }

    /**
     * The one flavour in {@code block} whose displayed text equals {@code text}, or null.
     */
    private static Flavour byText(FlavourKind block, String text) {
        for (Flavour f : block.getFlavours()) {
            if (text.equals(f.getText())) return f;
        }
        return null;
    }

    // =====================================================================
    // (1) HAPPY PATH
    // =====================================================================

    /**
     * A clean load is the end-to-end proof: an unresolved fixed sval or bad tval would have thrown
     * and ended the load. Eight kind blocks, 302 flavours, the right glyph on each block.
     */
    @Test
    void theRealFileLoadsEightKindsAnd302FlavoursWithNoErrors() {
        assertEquals(8, result.items().size());

        assertGlyphAndCount(TValue.TV_RING, '=', 43);
        assertGlyphAndCount(TValue.TV_AMULET, '"', 24);
        assertGlyphAndCount(TValue.TV_STAFF, '_', 35);
        assertGlyphAndCount(TValue.TV_WAND, '-', 35);
        assertGlyphAndCount(TValue.TV_ROD, '-', 35);
        assertGlyphAndCount(TValue.TV_MUSHROOM, ',', 20);
        assertGlyphAndCount(TValue.TV_POTION, '!', 59);
        assertGlyphAndCount(TValue.TV_SCROLL, '?', 51);

        int total = result.items().stream().mapToInt(k -> k.getFlavours().size()).sum();
        assertEquals(302, total);
    }

    private static void assertGlyphAndCount(TValue tval, char glyph, int count) {
        FlavourKind block = kind(tval);
        assertNotNull(block, () -> tval + " block missing");
        assertEquals(glyph, block.getGlyph(), () -> tval + " glyph");
        assertEquals(count, block.getFlavours().size(), () -> tval + " flavour count");
    }

    /**
     * {@code fixed:1:Ring of Power:Yellow:Plain Gold} — a fixed flavour keeps its sval symbol and
     * resolves it to the artifact-synthesised "Ring of Power" kind, so its numeric sval matches
     * that kind's.
     */
    @Test
    void fixedFlavourResolvesItsSvalAgainstTheSynthesisedKind() {
        Flavour plainGold = byText(kind(TValue.TV_RING), "Plain Gold");
        assertNotNull(plainGold);
        assertTrue(plainGold.isFixed());
        assertEquals(1, plainGold.getIndex());
        assertEquals("Ring of Power", plainGold.getsValStr());
        assertSame(ColourEnum.COLOUR_YELLOW, plainGold.getColour());

        ObjectKind ringOfPower = ObjectRegistry.lookupObjectKind(TValue.TV_RING, "Ring of Power");
        assertNotNull(ringOfPower, "the One Ring's base kind is synthesised from artifact.txt");
        assertEquals(ringOfPower.getsVal(), plainGold.getsVal(),
                "resolved sval must equal the synthesised kind's sval");
    }

    /**
     * {@code flavor:2:Green:Alexandrite} — a random (non-fixed) flavour carries no sval symbol and
     * its numeric sval stays 0, which is C's {@code SV_UNKNOWN}.
     */
    @Test
    void randomFlavourHasNoSvalSymbolAndUnknownSval() {
        Flavour alexandrite = byText(kind(TValue.TV_RING), "Alexandrite");
        assertNotNull(alexandrite);
        assertFalse(alexandrite.isFixed());
        assertNull(alexandrite.getsValStr());
        assertEquals(0, alexandrite.getsVal(), "SV_UNKNOWN is 0 in 4.2.6");
        assertSame(ColourEnum.COLOUR_GREEN, alexandrite.getColour());
    }

    /**
     * Scroll flavours are colour-only ({@code flavor:252:White}); their names are generated at
     * runtime from name fragments, so the optional description is absent and {@code text} is null.
     */
    @Test
    void scrollFlavoursAreWhiteAndHaveNullText() {
        FlavourKind scrolls = kind(TValue.TV_SCROLL);
        assertNotNull(scrolls);
        assertEquals(51, scrolls.getFlavours().size());
        for (Flavour f : scrolls.getFlavours()) {
            assertNull(f.getText(), () -> "scroll flavour " + f.getIndex() + " should have no text");
            assertFalse(f.isFixed());
            assertSame(ColourEnum.COLOUR_WHITE, f.getColour());
        }
    }

    // =====================================================================
    // (2) LOAD-STOPPING ERRORS  (one reachable failure per test)
    // =====================================================================

    /**
     * An unrecognised tval on a {@code kind:} line ends the load, as {@code parse_flavor_kind} in
     * {@code init.c} returns {@code PARSE_ERROR_UNRECOGNISED_TVAL} when {@code tval_find_idx} gives
     * nothing above 0.
     */
    @Test
    void unknownTvalStopsTheLoad() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("badtval.txt",
                "kind:notatval:=\nflavor:1:Green:Foo\n"));
        assertTrue(e.getMessage().contains("illegal TValue value: notatval"), e.getMessage());
    }

    /**
     * A {@code kind:} glyph must be a single character; a multi-character glyph ends the load.
     */
    @Test
    void multiCharacterGlyphStopsTheLoad() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("badglyph.txt",
                "kind:ring:==\nflavor:1:Green:Foo\n"));
        assertTrue(e.getMessage().contains("illegal glyph value: =="), e.getMessage());
    }

    /**
     * A non-numeric flavour index ends the load, as {@code PARSE_ERROR_NOT_NUMBER} does in C when
     * {@code strtoul} reads no digits. (The index lexes as a plain string, so a non-digit value
     * reaches {@code ParseUtils} rather than being a syntax error.)
     */
    @Test
    void aMalformedIndexStopsTheLoad() {
        assertThrows(DataFileParseException.class, () -> load("badindex.txt", "kind:ring:=\nflavor:abc:Green:Foo\n"));
    }

    /**
     * A {@code fixed:} sval that resolves to no object kind is not an error, as in C:
     * {@code lookup_sval} answers -1, {@code parse_flavor_flavor} stores it in the
     * {@code uint8_t} sval of the flavour, and it reads as 255. The block and its sibling flavour
     * are kept, the sibling keeping {@code SV_UNKNOWN}, 0.
     */
    @Test
    void unresolvableFixedSvalIsKeptAs255() throws IOException {
        ParseResult<FlavourKind> r = load("badsval.txt", "kind:ring:=\nfixed:1:Nonexistent Ring:Yellow:Foo\nflavor:2:Green:Bar\n");
        assertEquals(1, r.items().size(), "the block is kept");
        FlavourKind block = r.items().getFirst();
        assertEquals(2, block.getFlavours().size(), "so is the sibling flavour");
        assertEquals(255, byText(block, "Foo").getsVal());
        assertEquals(0, byText(block, "Bar").getsVal());
    }

    // =====================================================================
    // (3) READER CONTRACT  (init_parse_flavor / run_parse_flavor / finish_parse_flavor)
    // =====================================================================

    /**
     * Expected figures worked out from the upstream {@code flavor.txt} with awk, not from the port:
     * per {@code kind:} block, the flavour count, how many of them are {@code fixed:}, the sum of
     * the {@code index} column, and the {@code index} of the first and of the last line in the file.
     * {@code FlavourKind} stores a block last file line first, so the first and last are swapped
     * when read back.
     */
    @Test
    void everyShippedBlockAgreesWithTheUpstreamFile() {
        //                    tval              flavours fixed indexSum firstInFile lastInFile
        assertBlock(TValue.TV_RING,     43, 4,   946,   1,  43);
        assertBlock(TValue.TV_AMULET,   24, 4,  1332,  52,  67);
        assertBlock(TValue.TV_STAFF,    35, 0,  2975,  68, 102);
        assertBlock(TValue.TV_WAND,     35, 0,  4200, 103, 137);
        assertBlock(TValue.TV_ROD,      35, 0,  5425, 138, 172);
        assertBlock(TValue.TV_MUSHROOM, 20, 0,  3650, 173, 192);
        assertBlock(TValue.TV_POTION,   59, 0, 13098, 193, 251);
        assertBlock(TValue.TV_SCROLL,   51, 0, 14127, 252, 302);
    }

    private static void assertBlock(TValue tval, int count, int fixed, int indexSum,
                                    int firstInFile, int lastInFile) {
        FlavourKind block = kind(tval);
        assertNotNull(block, () -> tval + " block missing");
        assertEquals(count, block.getFlavours().size(), () -> tval + " flavours");
        assertEquals(fixed, block.getFlavours().stream().filter(Flavour::isFixed).count(), () -> tval + " fixed");
        assertEquals(indexSum, block.getFlavours().stream().mapToInt(Flavour::getIndex).sum(),
                () -> tval + " index sum");
        assertEquals(lastInFile, block.getFlavours().getFirst().getIndex(), () -> tval + " stored first");
        assertEquals(firstInFile, block.getFlavours().getLast().getIndex(), () -> tval + " stored last");
    }

    /**
     * C threads each {@code struct flavor} onto the head of {@code flavors}, so a block runs last file
     * line first; {@code FlavourKind} reverses what it is given to match, so the reader's items come
     * back newest-first within a block.
     */
    @Test
    void aBlockComesBackLastFileLineFirst() throws IOException {
        ParseResult<FlavourKind> r = load("order.txt", "kind:ring:=\nflavor:2:Green:First\nflavor:3:Violet:Second\nflavor:4:Red:Third\n");
        assertEquals(java.util.List.of(4, 3, 2),
                r.items().getFirst().getFlavours().stream().map(Flavour::getIndex).toList());
    }

    /**
     * Both flavours are kept, the unknown colour as white, since an unknown colour is not an error.
     */
    @Test
    void anUnknownColourKeepsItsFlavourAsInC() throws IOException {
        Path file = tempDir.resolve("parse.txt");
        Files.writeString(file, "kind:ring:=\nflavor:2:Green:Foo\nflavor:3:Notacolour:Bar\n");
        java.util.List<FlavourKind> items = new FlavourReader().parseWithResults(file.toString()).items();
        assertEquals(1, items.size());
        assertEquals(2, items.getFirst().getFlavours().size());
    }

    /**
     * C's {@code run_parse_flavor} is {@code parse_file_quit_not_found}, which quits when
     * {@code flavor.txt} is missing; the reader raises an {@link IOException} and leaves the quit to
     * the loader.
     */
    @Test
    void aMissingFileIsAnIOException() {
        assertThrows(IOException.class,
                () -> new FlavourReader().parseWithResults(tempDir.resolve("nothere.txt").toString()));
    }

    /**
     * A description is the rest of the line after the colour, so its spaces and hyphens survive:
     * {@code flavor:67:Light Slate:Mother-of-Pearl} and {@code fixed:1:Ring of Power:Yellow:Plain Gold}.
     */
    @Test
    void descriptionsKeepTheirSpacesAndHyphens() {
        assertNotNull(byText(kind(TValue.TV_AMULET), "Mother-of-Pearl"));
        assertNotNull(byText(kind(TValue.TV_RING), "Plain Gold"));
    }

    /**
     * Comment lines, blank lines and CRLF line ends are skipped, as {@code parser_parse} skips
     * them.
     */
    @Test
    void commentsBlankLinesAndCrlfAreSkipped() throws IOException {
        ParseResult<FlavourKind> r = load("crlf.txt",
                "# header\r\n\r\n# note\r\nkind:ring:=\r\n\r\nflavor:2:Green:Foo\r\n");
        assertEquals(1, r.items().size());
        assertEquals("Foo", r.items().getFirst().getFlavours().getFirst().getText());
    }

    /**
     * C keeps one flat {@code flavors} list, so two {@code kind:} lines for one tval simply add
     * flavours to it: both {@code Foo} and {@code Bar} load as ring flavours. The port makes two
     * {@code FlavourKind} blocks, each a ring block holding one of them, and neither flavour is
     * lost.
     *
     * <p>Function twoBlocksForOneTvalStayTwoBlocks coded before 261211, updated on 261211 to drop
     * the record-count header and check that both flavours are kept.
     */
    @Test
    void twoBlocksForOneTvalStayTwoBlocks() throws IOException {
        ParseResult<FlavourKind> r = load("twice.txt", "kind:ring:=\nflavor:2:Green:Foo\nkind:ring:=\nflavor:3:Violet:Bar\n");
        assertEquals(2, r.items().size());
        for (FlavourKind block : r.items()) {
            assertEquals(TValue.TV_RING, block.getValue());
            assertEquals(1, block.getFlavours().size());
        }
        assertNotNull(byText(r.items().get(0), "Foo"), "Foo is kept");
        assertNotNull(byText(r.items().get(1), "Bar"), "Bar is kept");
    }

    // =====================================================================
    // (4) WHERE THE GRAMMAR DIFFERS FROM C  (docs/grammar_issues.md)
    // =====================================================================

    private void assertHardError(String name, String body) throws IOException {
        assertThrows(ParseCancellationException.class, () -> load(name, body), () -> name + " should be rejected");
    }

    /**
     * {@code parse_flavor_kind} just sets the tval and glyph, so C accepts a {@code kind:} with no
     * flavour under it and loads no flavour for it, and so does the port. The {@code section} rule in
     * {@code FlavourGrammar.g4} builds its record straight after the {@code kind:} line, before the
     * block loop, so a bare {@code kind:} gives a record with no flavours rather than {@code null}.
     * Fixed on 26-11-19; before that the record was built only inside the block loop and the
     * reader threw a {@link NullPointerException}.
     *
     * <p>Function aKindWithNoFlavoursLoadsAsInC coded before 261211, updated on 261211 to check
     * that no flavour is loaded, not only that nothing is thrown.
     */
    @Test
    void aKindWithNoFlavoursLoadsAsInC() throws IOException {
        ParseResult<FlavourKind> r = load("emptykind.txt", "kind:ring:=\n");

        int flavours = r.items().stream().mapToInt(k -> k.getFlavours().size()).sum();
        assertEquals(0, flavours, "C loads no flavour for a bare kind:");
    }

    /**
     * Before any {@code kind:} line C's {@code flavor_tval} and {@code flavor_glyph} are zero and a
     * {@code flavor:} line is accepted with them; the {@code file} rule needs a {@code kind:} first.
     */
    @Test
    void aFlavourBeforeAnyKindIsAHardErrorHereWhereCAcceptsIt() throws IOException {
        assertHardError("nokind.txt", "flavor:2:Green:Foo\n");
    }

    /**
     * {@code desc} is a {@code str}, which {@code parser_parse} does not split on {@code :}, so C
     * keeps {@code A: B} whole; the lexer now reads everything after the third field to the end of
     * the line, so Java does too.
     */
    @Test
    void aColonInTheDescriptionIsKeptInTheTextAsInC() throws IOException {
        ParseResult<FlavourKind> result = load("colontext.txt", "kind:ring:=\nflavor:2:Green:A: B\n");

        assertEquals("A: B", result.items().getFirst().getFlavours().getFirst().getText());
    }

    /**
     * With nothing after the last colon {@code parser_parse} finds no token for the optional
     * {@code desc} and stops, so C reads {@code flavor:2:Green:} as a flavour with no description;
     * the {@code flavour} rule now takes the colon alone and leaves the text {@code null}.
     */
    @Test
    void aTrailingColonAfterTheColourLoadsWithNoTextAsInC() throws IOException {
        ParseResult<FlavourKind> result = load("trailingcolon.txt", "kind:ring:=\nflavor:2:Green:\n");

        assertNull(result.items().getFirst().getFlavours().getFirst().getText());
    }

    /**
     * C registers {@code fixed uint index sym sval sym attr ?str desc}, so a {@code fixed:} line's
     * description is optional. {@code parse_flavor_flavor} in {@code init.c} sets {@code f->text}
     * only {@code if (parser_hasval(p, "desc"))}, and {@code f} comes from {@code mem_zalloc}, so
     * with no description the text is {@code NULL}. That holds both with no colon after the colour
     * and with a trailing colon, where {@code strtok(sp, "")} in {@code parser_parse} finds nothing
     * left on the line. The {@code flavor:} line after it shows the {@code fixed:} line ended
     * cleanly and the block still has both flavours.
     *
     * <p>Function aFixedLineWithNoDescriptionHasNullTextAsInC coded on 261218, commented in full on
     * 261218.
     *
     * @param fixedLine the {@code fixed:} line under test, without its newline
     * @throws IOException if the temporary file cannot be written
     */
    @ParameterizedTest
    @ValueSource(strings = {"fixed:1:Ring of Power:Yellow", "fixed:1:Ring of Power:Yellow:"})
    void aFixedLineWithNoDescriptionHasNullTextAsInC(String fixedLine) throws IOException {
        ParseResult<FlavourKind> r = load("fixednodesc.txt",
                "kind:ring:=\n" + fixedLine + "\nflavor:2:Green:Bar\n");

        assertEquals(1, r.items().size());
        FlavourKind block = r.items().getFirst();
        assertEquals(2, block.getFlavours().size(), "the fixed: line and the flavor: line after it");

        Flavour fixed = block.getFlavours().stream().filter(Flavour::isFixed).findFirst().orElseThrow();
        assertNull(fixed.getText());
        assertEquals(1, fixed.getIndex());
        assertEquals("Ring of Power", fixed.getsValStr());
        assertSame(ColourEnum.COLOUR_YELLOW, fixed.getColour());

        assertNotNull(byText(block, "Bar"), "the flavor: line after it is read as its own line");
    }

    /**
     * {@code parser_parse} skips leading whitespace, and so does the {@code INDENT} rule in
     * {@code CommentsAndEol.g4}, so an indented directive loads as it does in C.
     *
     * <p>Function anIndentedLineLoadsAsInC coded on 261109, commented in full on 261109. It replaces
     * anIndentedLineIsAHardErrorHereWhereCSkipsLeadingWhitespace.
     */
    @Test
    void anIndentedLineLoadsAsInC() throws IOException {
        ParseResult<FlavourKind> result = load("indent.txt", "kind:ring:=\n  flavor:2:Green:Foo\n");

        assertEquals(1, result.items().getFirst().getFlavours().size());
    }

    /**
     * The {@code glyph} is a {@code char}: {@code parser_parse} takes one character and, if a colon
     * follows, skips it and ignores the rest of the line, so C reads {@code kind:ring:=:extra} as
     * glyph {@code =}. The lexer takes the whole {@code =:extra} as the glyph and
     * {@code FlavourKindAssembler} refuses it, as it does {@code ==}. Decided 261122: the assembler
     * raises the exception, not the parser.
     */
    @Test
    void textAfterTheGlyphIsRefusedByTheAssemblerHereWhereCIgnoresIt() {
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("glyphextra.txt", "kind:ring:=:extra\nflavor:2:Green:Foo\n"));
        assertTrue(e.getMessage().contains("illegal glyph value: =:extra"), e.getMessage());
    }

    /**
     * An empty file: C ends with an empty {@code flavors} list, and the {@code file} rule now takes
     * it.
     */
    @Test
    void anEmptyFileLoadsNothingAsInC() throws IOException {
        assertEquals(0, load("empty.txt", "").items().size());
    }

    /**
     * A directive C does not register is {@code PARSE_ERROR_UNDEFINED_DIRECTIVE}, which quits; here
     * the lexer has no token for it and the parse is a hard error with no items.
     */
    @Test
    void anUnknownDirectiveIsAHardError() throws IOException {
        assertHardError("unknown.txt", "kind:ring:=\nname:Foo\n");
    }

    // =====================================================================
    // (5) ASSEMBLER VALUES THAT ONCE DIFFERED FROM C  (docs/Assembler_Issues.md,
    //     closed 26-11-08; both now match C)
    // =====================================================================

    /**
     * {@code color_text_to_attr} falls back to {@code COLOUR_WHITE} for a name it does not know, so
     * C paints {@code flavor:2:Notacolour:Foo} white, and so does the port: both flavours are kept
     * and no error is raised. Rows 28 to 31 of {@code color_table[]} hold an empty name, since the
     * field is a char array, so the loop in {@code z-color.c} falls through to its default. This is
     * the one unknown-colour pin in this class.
     *
     * <p>Function anUnknownColourNameIsPaintedWhiteAsCDoes coded before 261211, updated on 261211
     * when the duplicate anUnknownColourIsKeptAsWhite was removed.
     */
    @Test
    void anUnknownColourNameIsPaintedWhiteAsCDoes() throws IOException {
        ParseResult<FlavourKind> r = load("whitefallback.txt", "kind:ring:=\nflavor:2:Notacolour:Foo\nflavor:3:Green:Bar\n");
        assertEquals(2, r.items().getFirst().getFlavours().size());
        Flavour foo = r.items().getFirst().getFlavours().stream()
                .filter(f -> f.getIndex() == 2).findFirst().orElseThrow();
        assertEquals(ColourEnum.COLOUR_WHITE, foo.getColour());
    }

    /**
     * {@code index} is a {@code uint}: {@code parser_parse} rejects a leading {@code -} with
     * {@code PARSE_ERROR_NOT_NUMBER}, which ends the load, and reads the digits with
     * {@code strtoul} base 0, so {@code 0x10} is 16.
     */
    @Test
    void aNegativeIndexStopsTheLoadAndAHexIndexIsRead() throws IOException {
        assertThrows(DataFileParseException.class, () -> load("negindex.txt", "kind:ring:=\nflavor:-5:Green:Foo\n"));

        ParseResult<FlavourKind> hex = load("hexindex.txt", "kind:ring:=\nflavor:0x10:Green:Foo\n");
        assertEquals(16, hex.items().getFirst().getFlavours().getFirst().getIndex());
    }

    // =====================================================================
    // (6) COLOUR AND INDEX VALUES, FROM z-color.c AND parse_flavor_flavor
    // =====================================================================

    private static ColourEnum colourOf(ParseResult<FlavourKind> r, int index) {
        return r.items().getFirst().getFlavours().stream()
                .filter(f -> f.getIndex() == index).findFirst().orElseThrow().getColour();
    }

    /**
     * {@code parse_flavor_flavor} sends a one-character colour to {@code color_char_to_attr}, which
     * matches {@code index_char} in {@code color_table}: {@code g} is Green and {@code z} is Blue
     * Slate. A letter no entry owns ({@code x}) is white.
     */
    @Test
    void aOneCharacterColourIsLookedUpByItsIndexCharacterAsInC() throws IOException {
        ParseResult<FlavourKind> r = load("onechar.txt",
                "kind:ring:=\nflavor:2:g:Foo\nflavor:3:z:Bar\nflavor:4:x:Baz\n");

        assertEquals(ColourEnum.COLOUR_GREEN, colourOf(r, 2));
        assertEquals(ColourEnum.COLOUR_BLUE_SLATE, colourOf(r, 3));
        assertEquals(ColourEnum.COLOUR_WHITE, colourOf(r, 4));
    }

    /**
     * {@code color_text_to_attr} compares with {@code my_stricmp}, so a colour name matches in any
     * case, and a name with a space ({@code Blue Slate}) matches whole.
     */
    @Test
    void aColourNameIsMatchedWithoutRegardToCaseAsInC() throws IOException {
        ParseResult<FlavourKind> r = load("namecase.txt",
                "kind:ring:=\nflavor:2:green:Foo\nflavor:3:BLUE SLATE:Bar\n");

        assertEquals(ColourEnum.COLOUR_GREEN, colourOf(r, 2));
        assertEquals(ColourEnum.COLOUR_BLUE_SLATE, colourOf(r, 3));
    }

    /**
     * {@code parse_flavor_flavor} stores {@code fidx} and does no uniqueness check, so two
     * {@code flavor:} lines with the same index are both kept; index 0 is an ordinary {@code uint}.
     */
    @Test
    void aRepeatedIndexAndIndexZeroAreBothKeptAsInC() throws IOException {
        ParseResult<FlavourKind> r = load("repeat.txt",
                "kind:ring:=\nflavor:0:Green:Foo\nflavor:5:Red:Bar\nflavor:5:Blue:Baz\n");

        assertEquals(3, r.items().getFirst().getFlavours().size());
        assertTrue(r.items().getFirst().getFlavours().stream().anyMatch(f -> f.getIndex() == 0));
    }
}
