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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.backend.parser.grammars.terrainfeature.TerrainFeatureGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.terrainfeature.TerrainFeatureLexer;
import uk.co.jackoftradesltd.backend.parser.terrainfeature.TerrainFeatureParseRecord;
import uk.co.jackoftradesltd.channel.parser.ParseErrors;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link TerrainFeatureParseRecord} as {@code TerrainFeatureGrammar} writes it, without the
 * assembler: the text of each directive with no conversion. The record has no logic, so every test
 * runs a few lines of {@code terrain.txt} through the lexer and grammar and reads the record back.
 *
 * <p>The expected values come from the {@code parse_feat_*} handlers in [C] {@code init.c}: a
 * directive that is never read leaves the zeroed member (empty here), text lines append, flags add
 * up, and the other single values are assigned, so the last line wins.
 *
 * <p>Class TerrainFeatureParseRecordTest coded on 261223, commented in full on 261223.
 *
 * @author Rowan Crowther
 */
class TerrainFeatureParseRecordTest {

    /**
     * Runs the text through the generated lexer and grammar, without the assembler.
     *
     * <p>Function records coded on 261223, commented in full on 261223.
     *
     * @param text the lines of a {@code terrain.txt}
     * @return the parse records, in file order
     */
    private static List<TerrainFeatureParseRecord> records(String text) {
        TerrainFeatureLexer lexer = new TerrainFeatureLexer(CharStreams.fromString(text));
        TerrainFeatureGrammar parser = new TerrainFeatureGrammar(new CommonTokenStream(lexer));
        List<TerrainFeatureParseRecord> records = parser.file().features;
        assertEquals(0, parser.getNumberOfSyntaxErrors());
        return records;
    }

    /**
     * The one-record form of {@link #records}.
     *
     * <p>Function record coded on 261223, commented in full on 261223.
     *
     * @param text the lines of one record
     * @return the only record in the text
     */
    private static TerrainFeatureParseRecord record(String text) {
        List<TerrainFeatureParseRecord> all = records(text);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    /**
     * Every directive lands in its own component. Each text is different, so a swap of any two shows.
     *
     * <p>Function everyDirectiveLandsInItsOwnComponent coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("every directive lands in its own component as written")
    void everyDirectiveLandsInItsOwnComponent() {
        assertEquals(new TerrainFeatureParseRecord("LAVA", "lava", "hot", "FLOOR", "10", "5",
                        List.of("LOS", "FIERY"), "#", "Red", "walk", "run", "hurt", "die", "confused",
                        "some", "in", "IM_FIRE", 1, 1),
                record("""
                        code:LAVA
                        name:lava
                        graphics:#:Red
                        mimic:FLOOR
                        priority:10
                        flags:LOS | FIERY
                        digging:5
                        walk-msg:walk
                        run-msg:run
                        hurt-msg:hurt
                        die-msg:die
                        confused-msg:confused
                        look-prefix:some
                        look-in-preposition:in
                        resist-flag:IM_FIRE
                        desc:hot
                        """));
    }

    /**
     * A bare {@code code:} is a whole record, as C leaves the rest of the slot zeroed.
     *
     * <p>Function aCodeOnlyRecordIsAllEmpty coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a bare code: gives empty text, no flags and no names")
    void aCodeOnlyRecordIsAllEmpty() {
        assertEquals(new TerrainFeatureParseRecord("FLOOR", "", "", "", "", "", List.of(), "", "",
                        "", "", "", "", "", "", "", "", 1, 0),
                record("code:FLOOR\n"));
    }

    /**
     * C reads both numbers in base 0. The base is the assembler's business, so the text keeps it.
     *
     * <p>Function numbersKeepTheirTextUnread coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("priority: and digging: keep their text, base prefix included")
    void numbersKeepTheirTextUnread() {
        TerrainFeatureParseRecord r = record("code:FLOOR\npriority:010\ndigging:0x4\n");

        assertEquals("010", r.priority());
        assertEquals("0x4", r.dig());
    }

    /**
     * The grammar strips no enum prefix. C holds the same text and refuses it at the lookup.
     *
     * <p>Function anEnumPrefixIsKept coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a FEAT_, TF_ or RF_ prefix in the file is kept")
    void anEnumPrefixIsKept() {
        TerrainFeatureParseRecord r = record(
                "code:FEAT_LAVA\nmimic:FEAT_FLOOR\nflags:TF_LOS\nresist-flag:RF_IM_FIRE\n");

        assertEquals("FEAT_LAVA", r.code());
        assertEquals("FEAT_FLOOR", r.mimic());
        assertEquals(List.of("TF_LOS"), r.flags());
        assertEquals("RF_IM_FIRE", r.resistFlag());
    }

    /**
     * Repeats fold as the handlers fold them: append, add, or assign. The lines are split by others so
     * that the joining is not only of neighbours.
     *
     * <p>Function repeatedLinesFoldAsInC coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("text joins, flags add up and single values keep the last line")
    void repeatedLinesFoldAsInC() {
        assertEquals(new TerrainFeatureParseRecord("FLOOR", "", "d1d2", "LAVA", "2", "4",
                        List.of("LOS", "PROJECT"), "#", "r", "w1w2", "r1r2", "h1h2", "k1k2", "c1c2",
                        "p1p2", "i1i2", "IM_COLD", 1, 0),
                record("""
                        code:FLOOR
                        graphics:.:w
                        mimic:GRANITE
                        priority:1
                        digging:3
                        resist-flag:IM_FIRE
                        flags:LOS
                        desc:d1
                        walk-msg:w1
                        run-msg:r1
                        hurt-msg:h1
                        die-msg:k1
                        confused-msg:c1
                        look-prefix:p1
                        look-in-preposition:i1
                        graphics:#:r
                        mimic:LAVA
                        priority:2
                        digging:4
                        resist-flag:IM_COLD
                        flags:PROJECT
                        desc:d2
                        walk-msg:w2
                        run-msg:r2
                        hurt-msg:h2
                        die-msg:k2
                        confused-msg:c2
                        look-prefix:p2
                        look-in-preposition:i2
                        """));
    }

    /**
     * C's {@code parse_feat_name()} refuses a second name, so the record has to report that there was one.
     *
     * <p>Function everyNameLineIsCounted coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("every name: line is counted, even with the same text")
    void everyNameLineIsCounted() {
        assertEquals(1, record("code:FLOOR\nname:a\n").nameCount());
        assertEquals(3, record("code:FLOOR\nname:a\nname:a\ngraphics:.:w\nname:b\n").nameCount());
    }

    /**
     * Each {@code code:} starts a fresh record, even for a code already seen: finding the shared
     * {@code f_info} slot is the assembler's job. Comments and blank lines count towards {@code line}.
     *
     * <p>Function eachCodeStartsAFreshRecordWithItsOwnLine coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("each code: starts a fresh record with its own line number")
    void eachCodeStartsAFreshRecordWithItsOwnLine() {
        List<TerrainFeatureParseRecord> all = records(
                "# comment\n\ncode:FLOOR\nname:open floor\nflags:LOS\n\ncode:FLOOR\n");

        assertEquals(2, all.size());
        assertEquals(3, all.getFirst().line());
        assertEquals(new TerrainFeatureParseRecord("FLOOR", "", "", "", "", "", List.of(), "", "",
                        "", "", "", "", "", "", "", "", 7, 0),
                all.get(1));
    }

    /**
     * C reads a colour as a {@code sym}, cut at the next colon; the record holds the whole rest of the
     * line. Parked in {@code docs/Parked.md}.
     *
     * <p>Function aColourKeepsItsColonTailHereWhereCCutsIt coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a colour keeps the text after a colon, where C cuts it")
    void aColourKeepsItsColonTailHereWhereCCutsIt() {
        assertEquals("r:junk", record("code:FLOOR\ngraphics:.:r:junk\n").colour());
    }

    /**
     * {@code priority}, {@code digging} and {@code resist-flag} are tokenised on the colon in
     * [C] {@code parser.c}, whose {@code strtok} skips a leading one, so C loads all three lines.
     * {@code TerrainFeatureLexer} gives the grammar no value, so Java refuses them.
     * Parked in {@code docs/Parked.md}.
     *
     * <p>Function aLeadingColonIsRefusedHereWhereCSkipsIt coded on 261223, commented in full on 261223.
     */
    @Test
    @DisplayName("a second colon before a number or resist flag is refused, where C skips it")
    void aLeadingColonIsRefusedHereWhereCSkipsIt() {
        for (String line : List.of("priority::2", "digging::2", "resist-flag::IM_FIRE")) {
            TerrainFeatureLexer lexer = new TerrainFeatureLexer(
                    CharStreams.fromString("code:FLOOR\n" + line + "\n"));
            TerrainFeatureGrammar parser = new TerrainFeatureGrammar(new CommonTokenStream(lexer));
            ParseErrors errors = ParseErrors.install(lexer, parser, "terrain.txt");
            parser.file();
            assertThrows(ParseCancellationException.class, errors::throwIfAny, line);
        }
    }
}
