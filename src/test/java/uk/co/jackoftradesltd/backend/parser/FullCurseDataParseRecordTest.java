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
import uk.co.jackoftradesltd.backend.parser.artifact.ArtifactParseRecord;
import uk.co.jackoftradesltd.backend.parser.curse.FullCurseDataParseRecord;
import uk.co.jackoftradesltd.backend.parser.egoitem.EgoItemParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.backend.parser.grammars.artifact.ArtifactGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.artifact.ArtifactLexer;
import uk.co.jackoftradesltd.backend.parser.grammars.egoitems.EgoItemsGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.egoitems.EgoItemsLexer;
import uk.co.jackoftradesltd.backend.parser.grammars.itemobject.ItemObjectGrammar;
import uk.co.jackoftradesltd.backend.parser.grammars.itemobject.ItemObjectLexer;
import uk.co.jackoftradesltd.backend.parser.itemobject.ItemObjectParseRecord;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of {@link FullCurseDataParseRecord}: the record's own shapes, and what each of the two
 * grammars that build it ({@code ItemObjectGrammar} and {@code ArtifactGrammar}) puts in each
 * component for a {@code curse:<name>:<power>} line. {@code EgoItemsGrammar} no longer builds
 * the record: it hands each {@code curse:} line to {@code EgoItemAssembler} as a
 * {@link Directive} holding the name and the power, and the test for that is here beside the
 * other two. The grammars are driven directly, so no registry is seeded and no curse is looked up.
 *
 * <p>The expected name and power come from the data-file line, which C reads as
 * {@code "curse sym name int power"} in {@code init_parse_object} and the matching ego and
 * artifact parsers in {@code obj-init.c}. C keeps only the power, and keeps it only when it is
 * above zero, so the record holds the line's text as it stands and leaves the number and the
 * {@code power > 0} rule to the assemblers. The {@code timeout} component is not in C: it is a
 * placeholder for a later requirement, and every grammar fills it with the fixed text
 * {@code "0"}, which these tests pin as the present behaviour.
 *
 * <p>Class FullCurseDataParseRecordTest coded on 261215, commented in full on 261215 (ego grammar
 * test moved to {@link Directive} on 261217).
 *
 * @author Rowan Crowther
 */
class FullCurseDataParseRecordTest {

    /**
     * Turns any lexer or parser complaint into an exception, so a test text the grammar cannot
     * take fails loudly instead of printing to the console and returning half a record.
     *
     * <p>Field THROWING coded on 261215, commented in full on 261215.
     */
    private static final BaseErrorListener THROWING = new BaseErrorListener() {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            throw new IllegalStateException("line " + line + ":" + charPositionInLine + " " + msg);
        }
    };

    /**
     * Runs {@code ItemObjectLexer} and {@code ItemObjectGrammar} over {@code text} and returns
     * the {@code curse:} records of the first object entry, in file order.
     *
     * <p>Function objectCurses coded on 261215, commented in full on 261215.
     *
     * @param text the object file text
     * @return the first entry's curse records
     */
    private static List<FullCurseDataParseRecord> objectCurses(String text) {
        ItemObjectLexer lexer = new ItemObjectLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        ItemObjectGrammar parser = new ItemObjectGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        List<ItemObjectParseRecord> records = parser.file().itemObjects;
        return records.getFirst().curse();
    }

    /**
     * Runs {@code EgoItemsLexer} and {@code EgoItemsGrammar} over {@code text} and returns the
     * {@code curse:} directives of the first ego entry, in file order. The ego grammar does not
     * build a {@link FullCurseDataParseRecord}: each line stays a {@link Directive} named
     * {@code curse}, whose values are the name and then the power, as written.
     *
     * <p>Function egoCurses coded on 261215, commented in full on 261215 (returns directives
     * since 261217, when the ego parse record became a list of directives).
     *
     * @param text the ego_item file text
     * @return the first entry's {@code curse} directives
     */
    private static List<Directive> egoCurses(String text) {
        EgoItemsLexer lexer = new EgoItemsLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        EgoItemsGrammar parser = new EgoItemsGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        List<EgoItemParseRecord> records = parser.file().items;
        return records.getFirst().directives().stream()
                .filter(directive -> directive.name().equals("curse"))
                .toList();
    }

    /**
     * Runs {@code ArtifactLexer} and {@code ArtifactGrammar} over {@code text} and returns the
     * {@code curse:} records of the first artifact entry, in file order.
     *
     * <p>Function artifactCurses coded on 261215, commented in full on 261215.
     *
     * @param text the artifact file text
     * @return the first entry's curse records
     */
    private static List<FullCurseDataParseRecord> artifactCurses(String text) {
        ArtifactLexer lexer = new ArtifactLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(THROWING);
        ArtifactGrammar parser = new ArtifactGrammar(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(THROWING);
        List<ArtifactParseRecord> records = parser.file().records;
        return records.getFirst().curse();
    }

    // ---- the record itself ------------------------------------------------

    /**
     * The record has exactly three components, in the order the grammars' constructor calls
     * pass them: {@code name}, {@code power}, {@code timeout}, all text. A change of order would
     * silently swap a name and a power in every grammar, so the order is pinned.
     *
     * <p>Function componentsAreNamePowerTimeoutAsText coded on 261215, commented in full on
     * 261215.
     */
    @Test
    void componentsAreNamePowerTimeoutAsText() {
        RecordComponent[] components = FullCurseDataParseRecord.class.getRecordComponents();

        assertEquals(List.of("name", "power", "timeout"),
                Arrays.stream(components).map(RecordComponent::getName).toList());
        for (RecordComponent component : components) {
            assertEquals(String.class, component.getType(),
                    component.getName() + " is kept as text");
        }
    }

    /**
     * Each accessor returns what the constructor was given, and the three do not cross: a
     * distinct value goes into each component and the same value comes back out of it.
     *
     * <p>Function accessorsReturnTheirOwnComponent coded on 261215, commented in full on 261215.
     */
    @Test
    void accessorsReturnTheirOwnComponent() {
        FullCurseDataParseRecord r = new FullCurseDataParseRecord("air swing", "30", "7");

        assertEquals("air swing", r.name());
        assertEquals("30", r.power());
        assertEquals("7", r.timeout());
    }

    /**
     * The record does no checking and no trimming: an empty string, a name with a space, a
     * power that is not a number and a {@code null} all come back as given. The number is the
     * assembler's to parse, and the record must not have refused or reshaped it first.
     *
     * <p>Function noValueIsCheckedOrReshaped coded on 261215, commented in full on 261215.
     */
    @Test
    void noValueIsCheckedOrReshaped() {
        FullCurseDataParseRecord empty = new FullCurseDataParseRecord("", "", "");
        assertEquals("", empty.name());
        assertEquals("", empty.power());
        assertEquals("", empty.timeout());

        FullCurseDataParseRecord odd = new FullCurseDataParseRecord(" air swing ", "0x1F", "-1");
        assertEquals(" air swing ", odd.name());
        assertEquals("0x1F", odd.power());
        assertEquals("-1", odd.timeout());

        FullCurseDataParseRecord nulls = new FullCurseDataParseRecord(null, null, null);
        assertNull(nulls.name());
        assertNull(nulls.power());
        assertNull(nulls.timeout());
    }

    /**
     * Two records are equal when all three components are equal, and have the same hash. A
     * difference in any one component makes them unequal. The grammar tests below and the
     * record assertions in {@code ItemObjectParseRecordTest} compare whole records, so they
     * depend on this.
     *
     * <p>Function equalityIsByAllThreeComponents coded on 261215, commented in full on 261215.
     */
    @Test
    void equalityIsByAllThreeComponents() {
        FullCurseDataParseRecord base = new FullCurseDataParseRecord("teleportation", "100", "0");

        assertEquals(base, new FullCurseDataParseRecord("teleportation", "100", "0"));
        assertEquals(base.hashCode(), new FullCurseDataParseRecord("teleportation", "100", "0").hashCode());
        assertNotEquals(base, new FullCurseDataParseRecord("vulnerability", "100", "0"));
        assertNotEquals(base, new FullCurseDataParseRecord("teleportation", "99", "0"));
        assertNotEquals(base, new FullCurseDataParseRecord("teleportation", "100", "1"));
        assertNotEquals(base, null);
    }

    /**
     * The string form lists each component by name, so a failed assertion in any of the tests
     * here shows which component differed.
     *
     * <p>Function toStringNamesEachComponent coded on 261215, commented in full on 261215.
     */
    @Test
    void toStringNamesEachComponent() {
        assertEquals("FullCurseDataParseRecord[name=air swing, power=30, timeout=0]",
                new FullCurseDataParseRecord("air swing", "30", "0").toString());
    }

    // ---- what each grammar puts in it -------------------------------------

    /**
     * An {@code object.txt} {@code curse:} line gives the name and the power as written and the
     * fixed timeout {@code "0"}. A power of 0 is still a record: C's {@code parse_object_curse}
     * drops it, and that is the assembler's job, not the grammar's. Lines accumulate in file
     * order, and an entry with no {@code curse:} line has an empty list.
     *
     * <p>Function objectGrammarFillsNamePowerAndTimeout coded on 261215, commented in full on
     * 261215.
     */
    @Test
    void objectGrammarFillsNamePowerAndTimeout() {
        assertEquals(
                List.of(new FullCurseDataParseRecord("teleportation", "100", "0"),
                        new FullCurseDataParseRecord("vulnerability", "0", "0")),
                objectCurses("name:Mixed\ntype:wand\ncurse:teleportation:100\ncurse:vulnerability:0\n"));
        assertEquals(List.of(), objectCurses("name:Plain\ntype:wand\n"));
    }

    /**
     * An {@code ego_item.txt} {@code curse:} line becomes a directive named {@code curse} whose
     * values are the name and then the power, as written. There is no timeout value, because the
     * ego grammar no longer builds a {@link FullCurseDataParseRecord}. A zero or negative power
     * is still a directive, because C's {@code parse_ego_curse} drops it and the assembler does
     * the same. Lines accumulate in file order, and an entry with no {@code curse:} line has no
     * curse directive.
     *
     * <p>Function egoGrammarGivesCurseDirectivesWithNameAndPower coded on 261217, commented in
     * full on 261217 (replaces {@code egoGrammarFillsNamePowerAndTimeout}).
     */
    @Test
    void egoGrammarGivesCurseDirectivesWithNameAndPower() {
        List<Directive> curses =
                egoCurses("name:of Many\ntype:sword\ncurse:teleportation:100\ncurse:vulnerability:-3\n");

        assertEquals(List.of(List.of("teleportation", "100"), List.of("vulnerability", "-3")),
                curses.stream().map(Directive::values).toList());
        assertEquals(List.of(3, 4), curses.stream().map(Directive::line).toList());
        assertEquals(List.of(), egoCurses("name:of Plain\ntype:sword\n"));
    }

    /**
     * An {@code artifact.txt} {@code curse:} line gives the name, with an inner space kept, and
     * the power as written, and the fixed timeout {@code "0"}. A power of 0 is still a record,
     * as C's {@code parse_artifact_curse} drops it only at assembly. Lines accumulate in file
     * order, and an entry with no {@code curse:} line has an empty list.
     *
     * <p>Function artifactGrammarFillsNamePowerAndTimeout coded on 261215, commented in full on
     * 261215.
     */
    @Test
    void artifactGrammarFillsNamePowerAndTimeout() {
        assertEquals(
                List.of(new FullCurseDataParseRecord("air swing", "30", "0"),
                        new FullCurseDataParseRecord("teleportation", "0", "0")),
                artifactCurses("name:of Many\nbase-object:light:Phial\ncurse:air swing:30\ncurse:teleportation:0\n"));
        assertEquals(List.of(), artifactCurses("name:of Bare\nbase-object:light:Phial\n"));
    }
}
