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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.co.jackoftradesltd.backend.parser.bloweffect.BlowEffect2Assembler;
import uk.co.jackoftradesltd.backend.parser.bloweffect.BlowEffect2ParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.game.event.projection.Projection;
import uk.co.jackoftradesltd.middle.monsters.BlowEffect;
import uk.co.jackoftradesltd.middle.monsters.enums.BlowEffectType;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BlowEffect2Assembler}.
 *
 * <p>These build {@link BlowEffect2ParseRecord}s by hand, with no grammar and no reader, so a
 * {@link Directive} shapes that the lexer can never produce (no values at all, two values, a
 * directive name the grammar does not write) still reaches the assembler. End-to-end cases, which
 * go through {@code blow_effects.txt} text, live in {@code BlowEffectReaderTest}.
 *
 * <p>The expected values are worked out from C's {@code mon-init.c} and {@code parser.c}, not from
 * the Java. {@code init_parse_eff} registers every one of the ten directives with a required field
 * ({@code name str name}, {@code power int power}, {@code eval int eval}, {@code desc str desc},
 * the three {@code lore-color-* sym color}, {@code effect-type str type}, {@code resist str resist}
 * and {@code lash-type str type}), and {@code parser_parse} returns {@code PARSE_ERROR_MISSING_FIELD}
 * for a required field with no text, which ends the load. So a directive with no value is a
 * refusal in C, never a record.
 *
 * <p>Class BlowEffect2AssemblerTest coded on 261117, commented in full on 261117.
 *
 * @author Rowan Crowther
 */
class BlowEffect2AssemblerTest {

    /**
     * The file name every test passes, which the assembler quotes in each error message.
     *
     * <p>Field FILE coded on 261117, commented in full on 261117.
     */
    private static final String FILE = "blow_effects.txt";

    /**
     * The real projection table, loaded from {@code projection.txt}.
     *
     * <p>Field PROJECTION_FILE coded on 261118, commented in full on 261118.
     */
    private static final String PROJECTION_FILE = "lib/gamedata/projection.txt";

    /**
     * The registry's own projection list, kept so {@link #restore()} can put it back.
     *
     * <p>Field savedProjections coded on 261118, commented in full on 261118.
     */
    private static Object savedProjections;

    /**
     * Loads the projection table into {@code WorldRegistry} before any test runs. Every record the
     * assembler builds starts from {@code new BlowEffect()}, whose default lash looks up the ACID
     * projection (C's zeroed {@code lash_type} 0), so even a record with no {@code lash:} line needs
     * the table. The dependency is an accepted deviation, because C stores only the index.
     *
     * <p>Function seed coded on 261118, commented in full on 261118.
     *
     * @throws Exception if the projection file cannot be read or the registry field reached
     */
    @BeforeAll
    static void seed() throws Exception {
        List<Projection> projections = new ProjectionReader().parseWithResults(PROJECTION_FILE).items();
        Field field = RegistrySeeding.resolve("projections");
        field.setAccessible(true);
        savedProjections = field.get(null);
        field.set(null, projections);
    }

    /**
     * Puts the registry's projection list back, so the suite's shared statics are as they were found.
     *
     * <p>Function restore coded on 261118, commented in full on 261118.
     *
     * @throws Exception if the registry field cannot be reached by reflection
     */
    @AfterAll
    static void restore() throws Exception {
        Field field = RegistrySeeding.resolve("projections");
        field.setAccessible(true);
        field.set(null, savedProjections);
    }

    /**
     * Runs the assembler over one record made of the given directives.
     *
     * <p>Function assemble coded on 261117, commented in full on 261117.
     *
     * @param directives the record's directives, in file order
     * @return the effects the assembler built, one per record
     */
    private static List<BlowEffect> assemble(List<Directive> directives) {
        return new BlowEffect2Assembler().assemble(List.of(new BlowEffect2ParseRecord(directives)), FILE);
    }

    /**
     * Each directive name the assembler reads, with the words its refusal message uses for the
     * value count. Only the directive under test is empty; a {@code name:} line comes first on
     * line 1 so that the check for a missing name does not fire ahead of it.
     *
     * <p>Function directiveNamesAndTheirNouns coded on 261117, commented in full on 261117.
     *
     * @return one row per directive: its assembler name, then the noun phrase in its message
     */
    private static Stream<Arguments> directiveNamesAndTheirNouns() {
        return Stream.of(
                Arguments.of("name", "name"),
                Arguments.of("power", "power"),
                Arguments.of("eval", "power evaluation"),
                Arguments.of("desc", "desc"),
                Arguments.of("base-colour", "base colour"),
                Arguments.of("resist-colour", "resist colour"),
                Arguments.of("immune-colour", "immune colour"),
                Arguments.of("effect", "effect type"),
                Arguments.of("resist", "resist"),
                Arguments.of("lash", "lash"));
    }

    /**
     * A directive with no values is refused with a {@link DataFileParseException}, as C refuses a
     * required field with no text ({@code PARSE_ERROR_MISSING_FIELD}). Before the guard on the
     * message builder this threw {@link StringIndexOutOfBoundsException} instead, from
     * {@code substring(0, -2)} on an empty builder, so the fatal log line and the quoted line number
     * never appeared. The lexer cannot produce this shapes, because {@code STRING} and {@code INTEGER}
     * each need at least one character, so only a hand-built record reaches it.
     *
     * <p>Function aDirectiveWithNoValuesIsRefusedNotCrashed coded on 261117, commented in full on
     * 261117.
     *
     * @param directiveName the assembler's name for the directive
     * @param noun          the words its message uses for the value count
     */
    @ParameterizedTest(name = "{0} with no values is refused")
    @MethodSource("directiveNamesAndTheirNouns")
    @DisplayName("a directive with no values is refused with a DataFileParseException, not a crash")
    void aDirectiveWithNoValuesIsRefusedNotCrashed(String directiveName, String noun) {
        boolean opensTheRecord = directiveName.equals("name");
        int line = opensTheRecord ? 1 : 2;
        List<Directive> directives = opensTheRecord
                ? List.of(new Directive("name", List.of(), 1))
                : List.of(new Directive("name", List.of("X"), 1), new Directive(directiveName, List.of(), 2));

        DataFileParseException thrown = assertThrows(DataFileParseException.class, () -> assemble(directives));

        assertEquals("Blow Effect at line: " + line + " of file: " + FILE + " has an incorrect number of "
                + noun + " values (should be 1): ", thrown.getMessage());
    }

    /**
     * Two values, or three, are refused too, and the message lists them in file order, separated by
     * a comma and a space, with no trailing separator. C cannot reach this shapes: a {@code str} or
     * {@code sym} field takes one value, and the rest of the line is text after it.
     *
     * <p>Function moreThanOneValueIsRefusedAndListed coded on 261117, commented in full on 261117.
     */
    @Test
    @DisplayName("two or three values are refused and listed in file order without a trailing separator")
    void moreThanOneValueIsRefusedAndListed() {
        Directive name = new Directive("name", List.of("X"), 1);

        DataFileParseException two = assertThrows(DataFileParseException.class,
                () -> assemble(List.of(name, new Directive("power", List.of("a", "b"), 2))));
        DataFileParseException three = assertThrows(DataFileParseException.class,
                () -> assemble(List.of(name, new Directive("power", List.of("1", "2", "3"), 2))));

        assertTrue(two.getMessage().endsWith("(should be 1): a, b"), two.getMessage());
        assertTrue(three.getMessage().endsWith("(should be 1): 1, 2, 3"), three.getMessage());
    }

    /**
     * The one-value path is untouched by the guard: {@code name:X} then {@code power:40} loads one
     * effect with that name and power.
     *
     * <p>Function oneValueEachStillLoads coded on 261117, commented in full on 261117.
     */
    @Test
    @DisplayName("one value on each directive still loads")
    void oneValueEachStillLoads() {
        List<BlowEffect> effects = assemble(List.of(
                new Directive("name", List.of("X"), 1),
                new Directive("power", List.of("40"), 2)));

        assertEquals(1, effects.size());
        assertEquals("X", effects.get(0).getName());
        assertEquals(40, effects.get(0).getPower());
    }

    /**
     * Every directive except {@code name} with a value the assembler would accept, so that the only
     * thing wrong with the record is the missing name.
     *
     * <p>Function directivesThatNeedANameFirst coded on 261117, commented in full on 261117.
     *
     * @return one row per directive: its assembler name, then a legal value
     */
    private static Stream<Arguments> directivesThatNeedANameFirst() {
        return Stream.of(
                Arguments.of("power", "1"),
                Arguments.of("eval", "1"),
                Arguments.of("desc", "d"),
                Arguments.of("base-colour", "w"),
                Arguments.of("resist-colour", "w"),
                Arguments.of("immune-colour", "w"),
                Arguments.of("effect", "element"),
                Arguments.of("resist", "FIRE"),
                Arguments.of("lash", "FIRE"));
    }

    /**
     * A directive that arrives before any {@code name:} is refused. C's {@code parse_eff_power},
     * {@code parse_eff_eval}, {@code parse_eff_desc}, {@code parse_eff_effect_type},
     * {@code parse_eff_resist} and {@code parse_eff_lash_type} {@code assert(eff)}, and the three
     * {@code parse_eff_lore_color*} handlers return {@code PARSE_ERROR_MISSING_RECORD_HEADER}; none of
     * the nine loads a record. The grammar always writes {@code name:} first, so only a hand-built
     * record reaches this.
     *
     * <p>Function aDirectiveBeforeTheNameIsRefused coded on 261117, commented in full on 261117.
     *
     * @param directiveName the assembler's name for the directive
     * @param value         a legal value for it
     */
    @ParameterizedTest(name = "{0} before the name is refused")
    @MethodSource("directivesThatNeedANameFirst")
    @DisplayName("a directive before the name is refused")
    void aDirectiveBeforeTheNameIsRefused(String directiveName, String value) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> assemble(List.of(new Directive(directiveName, List.of(value), 1))));

        assertEquals("Blow Effect at line: 1 of file: " + FILE + " has a directive: " + directiveName
                + " before the name directive has been found", thrown.getMessage());
    }

    /**
     * A {@code name} directive whose value is the empty string leaves the effect unnamed, so the next
     * directive is refused as arriving before the name. The lexer cannot write an empty name, and C
     * refuses {@code name:} with nothing after it as a missing field, so only a hand-built record
     * reaches this.
     *
     * <p>Function anEmptyNameLeavesTheRecordUnnamed coded on 261117, commented in full on 261117.
     */
    @Test
    @DisplayName("an empty name leaves the record unnamed, so the next directive is refused")
    void anEmptyNameLeavesTheRecordUnnamed() {
        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> assemble(List.of(new Directive("name", List.of(""), 1),
                        new Directive("power", List.of("5"), 2))));

        assertEquals("Blow Effect at line: 2 of file: " + FILE + " has a directive: power"
                + " before the name directive has been found", thrown.getMessage());
    }

    /**
     * A {@code name} directive whose one value is null leaves the effect with a null name, and the
     * next directive is refused as arriving before the name, as an empty name is. The lexer cannot
     * write a null value, and C's {@code str} field cannot be null, so only a hand-built record
     * reaches this. {@code List.of} refuses a null, so the list comes from {@code Arrays.asList}.
     *
     * <p>Function aNullNameLeavesTheRecordUnnamed coded on 261213, commented in full on 261213.
     */
    @Test
    @DisplayName("a null name leaves the record unnamed, so the next directive is refused")
    void aNullNameLeavesTheRecordUnnamed() {
        List<String> nullValue = Arrays.asList((String) null);

        DataFileParseException thrown = assertThrows(DataFileParseException.class,
                () -> assemble(List.of(new Directive("name", nullValue, 1),
                        new Directive("power", List.of("5"), 2))));

        assertEquals("Blow Effect at line: 2 of file: " + FILE + " has a directive: power"
                + " before the name directive has been found", thrown.getMessage());
    }

    /**
     * A colour directive whose one value is null is {@code COLOUR_DARK}, as an empty one is: C reads
     * the {@code '\0'} of an empty string in {@code color_char_to_attr}, which answers Dark. The
     * lexer cannot write a null value, so only a hand-built record reaches this.
     *
     * <p>Function aNullColourIsDark coded on 261213, commented in full on 261213.
     */
    @Test
    @DisplayName("a null colour is Dark and overwrites an earlier colour")
    void aNullColourIsDark() {
        BlowEffect effect = assemble(List.of(
                new Directive("name", List.of("X"), 1),
                new Directive("base-colour", List.of("Light Green"), 2),
                new Directive("base-colour", Arrays.asList((String) null), 3))).get(0);

        assertEquals(ColourEnum.COLOUR_DARK, effect.getLoreAttr());
    }

    /**
     * A directive name the assembler does not read is refused, and the refusal comes ahead of the
     * name check, so it is the same with or without a name before it. The grammar never writes such
     * a name. C's parser would refuse a keyword that {@code init_parse_eff} did not register.
     *
     * <p>Function anUnknownDirectiveNameIsRefused coded on 261117, commented in full on 261117.
     */
    @Test
    @DisplayName("an unknown directive name is refused, with or without a name before it")
    void anUnknownDirectiveNameIsRefused() {
        DataFileParseException afterName = assertThrows(DataFileParseException.class,
                () -> assemble(List.of(new Directive("name", List.of("X"), 1),
                        new Directive("bogus", List.of("1"), 2))));
        DataFileParseException alone = assertThrows(DataFileParseException.class,
                () -> assemble(List.of(new Directive("bogus", List.of("1"), 1))));

        assertEquals("Blow Effect at line: 2 of file: " + FILE + " has an unknown directive: bogus",
                afterName.getMessage());
        assertEquals("Blow Effect at line: 1 of file: " + FILE + " has an unknown directive: bogus",
                alone.getMessage());
    }

    /**
     * Builds an effect from {@code name:X} and one colour directive, and reads back all three lore
     * colours.
     *
     * <p>Function loreColours coded on 261117, commented in full on 261117.
     *
     * @param directiveName one of {@code base-colour}, {@code resist-colour}, {@code immune-colour}
     * @param value         the raw colour text
     * @return the base, resist and immune colours, in that order
     */
    private static ColourEnum[] loreColours(String directiveName, String value) {
        BlowEffect effect = assemble(List.of(new Directive("name", List.of("X"), 1),
                new Directive(directiveName, List.of(value), 2))).get(0);
        return new ColourEnum[]{effect.getLoreAttr(), effect.getLoreAttrResist(), effect.getLoreAttrImmune()};
    }

    /**
     * Each colour directive sets its own field and no other, as {@code parse_eff_lore_color},
     * {@code parse_eff_lore_color_resist} and {@code parse_eff_lore_color_immune} set
     * {@code lore_attr}, {@code lore_attr_resist} and {@code lore_attr_immune}. The other two keep
     * what {@code mem_zalloc} gave them, colour 0, which is {@code COLOUR_DARK}.
     *
     * <p>Function eachColourDirectiveSetsOnlyItsOwnField coded on 261117, commented in full on 261117.
     */
    @Test
    @DisplayName("each colour directive sets its own field and leaves the other two Dark")
    void eachColourDirectiveSetsOnlyItsOwnField() {
        ColourEnum dark = ColourEnum.COLOUR_DARK;
        ColourEnum lightGreen = ColourEnum.COLOUR_LIGHT_GREEN;

        assertEquals(List.of(lightGreen, dark, dark), List.of(loreColours("base-colour", "Light Green")));
        assertEquals(List.of(dark, lightGreen, dark), List.of(loreColours("resist-colour", "Light Green")));
        assertEquals(List.of(dark, dark, lightGreen), List.of(loreColours("immune-colour", "Light Green")));
    }

    /**
     * An empty colour, or a single space, is {@code COLOUR_DARK}: {@code color_char_to_attr} returns
     * it for a {@code '\0'} or a {@code ' '}, and an empty string's first character is {@code '\0'}.
     * A second line overwrites the first, so Dark replaces Light Green. The lexer cannot write an
     * empty value, and C refuses a {@code sym} field with no text as a missing field.
     *
     * <p>Function anEmptyOrBlankColourIsDark coded on 261117, commented in full on 261117.
     */
    @Test
    @DisplayName("an empty or blank colour is Dark and overwrites an earlier colour")
    void anEmptyOrBlankColourIsDark() {
        for (String blank : List.of("", " ")) {
            BlowEffect effect = assemble(List.of(
                    new Directive("name", List.of("X"), 1),
                    new Directive("base-colour", List.of("Light Green"), 2),
                    new Directive("base-colour", List.of(blank), 3))).get(0);

            assertEquals(ColourEnum.COLOUR_DARK, effect.getLoreAttr(), "value [" + blank + "]");
        }
    }

    /**
     * A single character that matches no colour is white, including a high-bit one. C's
     * {@code color_char_to_attr} hands a negative {@code char} straight back, and
     * {@code parse_eff_lore_color} then returns {@code PARSE_ERROR_INVALID_COLOR}, so a lone byte with
     * the high bit set ends the load on a platform where {@code char} is signed. The port has no
     * negative character: the characters a decoder gives for such a byte, U+00E9 from Latin-1 or
     * U+FFFD from UTF-8, are single unknown characters, which are white. Accepted deviation, decided
     * 261117.
     *
     * <p>Function aHighBitCharacterIsWhiteWhereCRefusesOnASignedCharPlatform coded on 261117,
     * commented in full on 261117.
     */
    @Test
    @DisplayName("a single high-bit character is white where C refuses it on a signed-char platform")
    void aHighBitCharacterIsWhiteWhereCRefusesOnASignedCharPlatform() {
        for (String character : List.of("é", "�")) {
            BlowEffect effect = assemble(List.of(
                    new Directive("name", List.of("X"), 1),
                    new Directive("base-colour", List.of(character), 2))).get(0);

            assertEquals(ColourEnum.COLOUR_WHITE, effect.getLoreAttr(), "character " + character);
        }
    }

    /**
     * An empty list of records gives an empty list, and a record with no directives gives one
     * default effect with an empty name, the shapes {@code new BlowEffect()} has. The grammar cannot
     * write a record without {@code name:}, so only a hand-built record reaches the second.
     *
     * <p>Function emptyInputShapesGiveWhatTheJavadocSays coded on 261117, commented in full on
     * 261117.
     */
    @Test
    @DisplayName("no records give no effects; a record with no directives gives a default effect")
    void emptyInputShapesGiveWhatTheJavadocSays() {
        assertEquals(List.of(), new BlowEffect2Assembler().assemble(List.of(), FILE));

        List<BlowEffect> effects = assemble(List.of());

        assertEquals(1, effects.size());
        assertEquals("", effects.get(0).getName());
        assertEquals(0, effects.get(0).getPower());
    }

    /**
     * A second {@code name} directive in one record overwrites the first, where C would start a
     * second record. The grammar cannot write two, because {@code name} sits outside the repeating
     * part of its {@code blowEffect} rule.
     *
     * <p>Function aSecondNameInOneRecordOverwritesTheFirst coded on 261117, commented in full on
     * 261117.
     */
    @Test
    @DisplayName("a second name in one record overwrites the first and keeps the rest")
    void aSecondNameInOneRecordOverwritesTheFirst() {
        List<BlowEffect> effects = assemble(List.of(
                new Directive("name", List.of("A"), 1),
                new Directive("power", List.of("7"), 2),
                new Directive("name", List.of("B"), 3)));

        assertEquals(1, effects.size());
        assertEquals("B", effects.get(0).getName());
        assertEquals(7, effects.get(0).getPower());
    }

    /**
     * Repeated {@code desc:} lines join end to end with nothing between them, wherever they sit in
     * the record, as {@code parse_eff_desc} does with {@code string_append}. A line of another
     * directive between the two does not break the join, because C holds one {@code desc} string for
     * the record and each handler works on it alone.
     *
     * <p>Function repeatedDescLinesJoinEvenWhenAnotherDirectiveSitsBetweenThem coded on 261119,
     * commented in full on 261119.
     */
    @Test
    @DisplayName("repeated desc lines join, with another directive between them")
    void repeatedDescLinesJoinEvenWhenAnotherDirectiveSitsBetweenThem() {
        List<BlowEffect> effects = assemble(List.of(
                new Directive("name", List.of("X"), 1),
                new Directive("desc", List.of("one "), 2),
                new Directive("power", List.of("5"), 3),
                new Directive("desc", List.of("two"), 4)));

        assertEquals("one two", effects.get(0).getDesc());
        assertEquals(5, effects.get(0).getPower());
    }

    /**
     * Every single-value directive other than {@code desc:} overwrites its field on a repeat, so the
     * last line wins, as the {@code parse_eff_power}, {@code parse_eff_eval}, three
     * {@code parse_eff_lore_color*} and {@code parse_eff_lash_type} handlers do. Each pair here puts
     * a different value second, so a first-wins reading would show.
     *
     * <p>Function repeatedSingleValueDirectivesKeepTheLastValue coded on 261119, commented in full
     * on 261119.
     */
    @Test
    @DisplayName("a repeated power, eval, colour or lash keeps the last value")
    void repeatedSingleValueDirectivesKeepTheLastValue() {
        List<BlowEffect> effects = assemble(List.of(
                new Directive("name", List.of("X"), 1),
                new Directive("power", List.of("1"), 2),
                new Directive("eval", List.of("3"), 3),
                new Directive("base-colour", List.of("r"), 4),
                new Directive("lash", List.of("FIRE"), 5),
                new Directive("power", List.of("2"), 6),
                new Directive("eval", List.of("4"), 7),
                new Directive("base-colour", List.of("w"), 8),
                new Directive("lash", List.of("COLD"), 9)));

        BlowEffect effect = effects.get(0);
        assertEquals(2, effect.getPower());
        assertEquals(4, effect.getEval());
        assertEquals(ColourEnum.COLOUR_WHITE, effect.getLoreAttr());
        assertEquals(ProjectionEnum.PROJ_COLD, effect.getLashType().getProjection());
    }

    /**
     * The directives that do not depend on each other give the same effect in any order. The second
     * record is the first reversed apart from its {@code name:}, which has to open the record
     * because the assembler refuses anything before it. This is what C does too: each of those
     * handlers writes only its own field.
     *
     * <p>Function directivesThatDoNotDependOnEachOtherLoadInAnyOrder coded on 261119, commented in
     * full on 261119.
     */
    @Test
    @DisplayName("independent directives give the same effect in either order")
    void directivesThatDoNotDependOnEachOtherLoadInAnyOrder() {
        Directive name = new Directive("name", List.of("X"), 1);
        Directive power = new Directive("power", List.of("7"), 2);
        Directive eval = new Directive("eval", List.of("9"), 3);
        Directive desc = new Directive("desc", List.of("text"), 4);
        Directive immune = new Directive("immune-colour", List.of("b"), 5);
        Directive lash = new Directive("lash", List.of("FIRE"), 6);

        BlowEffect forward = assemble(List.of(name, power, eval, desc, immune, lash)).get(0);
        BlowEffect backward = assemble(List.of(name, lash, immune, desc, eval, power)).get(0);

        assertEquals(forward.getName(), backward.getName());
        assertEquals(forward.getPower(), backward.getPower());
        assertEquals(forward.getEval(), backward.getEval());
        assertEquals(forward.getDesc(), backward.getDesc());
        assertEquals(forward.getLoreAttrImmune(), backward.getLoreAttrImmune());
        assertEquals(forward.getLashType().getProjection(), backward.getLashType().getProjection());
        assertEquals(7, backward.getPower());
        assertEquals(ProjectionEnum.PROJ_FIRE, backward.getLashType().getProjection());
    }

    /**
     * A {@code resist:} is resolved against the {@code effect-type:} read so far, so the two are the
     * one pair whose order matters. After its type it loads; ahead of any type it is refused with
     * the {@code resist:} line quoted, where C reads a null pointer and crashes (accepted deviation,
     * decided 261117).
     *
     * <p>Function aResistNeedsAnEffectTypeAboveItInTheRecord coded on 261119, commented in full on
     * 261119.
     */
    @Test
    @DisplayName("a resist loads below its effect-type and is refused above it")
    void aResistNeedsAnEffectTypeAboveItInTheRecord() {
        Directive name = new Directive("name", List.of("X"), 1);

        BlowEffect loaded = assemble(List.of(name,
                new Directive("effect", List.of("element"), 2),
                new Directive("resist", List.of("FIRE"), 3))).get(0);
        assertEquals(ProjectionEnum.PROJ_FIRE, loaded.getProjectionResist());

        DataFileParseException thrown = assertThrows(DataFileParseException.class, () -> assemble(List.of(name,
                new Directive("resist", List.of("FIRE"), 2),
                new Directive("effect", List.of("element"), 3))));
        assertEquals("Blow Effect at line: 2 of file: " + FILE
                + " has a resist before a effect type has been found", thrown.getMessage());
    }

    /**
     * A repeated {@code resist:} under the same type keeps the last, because each line replaces the
     * one resist C holds. A repeated {@code effect-type:} of the same type, set between them, leaves
     * that resist in place, while a different type clears the fields the new type does not use
     * (accepted deviation, decided 261117), so the order of the lines decides what is kept.
     *
     * <p>Function aRepeatedResistKeepsTheLastAndATypeChangeFollowsFileOrder coded on 261119,
     * commented in full on 261119.
     */
    @Test
    @DisplayName("a repeated resist keeps the last, and a type change clears by file order")
    void aRepeatedResistKeepsTheLastAndATypeChangeFollowsFileOrder() {
        Directive name = new Directive("name", List.of("X"), 1);
        Directive element = new Directive("effect", List.of("element"), 2);

        BlowEffect last = assemble(List.of(name, element,
                new Directive("resist", List.of("FIRE"), 3),
                new Directive("resist", List.of("COLD"), 4))).get(0);
        assertEquals(ProjectionEnum.PROJ_COLD, last.getProjectionResist());
        assertEquals(ElementEnum.ELEM_COLD, last.getElementEnumResist());

        BlowEffect sameType = assemble(List.of(name, element,
                new Directive("resist", List.of("FIRE"), 3),
                new Directive("effect", List.of("element"), 4))).get(0);
        assertEquals(ProjectionEnum.PROJ_FIRE, sameType.getProjectionResist());

        BlowEffect changed = assemble(List.of(name, element,
                new Directive("resist", List.of("FIRE"), 3),
                new Directive("effect", List.of("flag"), 4))).get(0);
        assertEquals(BlowEffectType.BET_FLAG, changed.getEffectType());
        assertEquals(ProjectionEnum.PROJ_NONE, changed.getProjectionResist());
        assertEquals(ElementEnum.ELEM_NONE, changed.getElementEnumResist());
    }

    /**
     * Any record, with or without a {@code lash} directive, fails with an
     * {@link IllegalStateException} from {@code WorldRegistry} when the projections are not loaded,
     * not a {@link DataFileParseException}. The effect is built with {@code new BlowEffect()}, whose
     * default lash looks up the ACID projection, so the failure comes before the first directive is
     * read. C has no counterpart, because it stores only the projection index (accepted deviation,
     * 261118). The registry's projection list is set to null for the call and put back afterwards,
     * so the suite's shared state is left as it was found.
     *
     * <p>Function aRecordBeforeTheProjectionsAreLoadedIsAnIllegalState coded on 261117, commented
     * in full on 261118.
     *
     * @throws Exception if the registry field cannot be reached by reflection
     */
    @Test
    @DisplayName("a record with no projections loaded is an IllegalStateException")
    void aRecordBeforeTheProjectionsAreLoadedIsAnIllegalState() throws Exception {
        Field projections = RegistrySeeding.resolve("projections");
        projections.setAccessible(true);
        Object saved = projections.get(null);
        projections.set(null, null);
        try {
            assertThrows(IllegalStateException.class, () -> assemble(List.of(
                    new Directive("name", List.of("X"), 1))));
            assertThrows(IllegalStateException.class, () -> assemble(List.of(
                    new Directive("name", List.of("X"), 1),
                    new Directive("lash", List.of("FIRE"), 2))));
        } finally {
            projections.set(null, saved);
        }
    }

    /**
     * A {@code resist:} under any of the five effect types that take no resist is refused, whatever
     * the resist name, and the refusal quotes the {@code resist:} line. C's {@code parse_eff_resist}
     * compares {@code effect_type} with {@code "element"} and then {@code "flag"} and returns
     * {@code PARSE_ERROR_MISSING_BLOW_EFF_TYPE} for anything else, so {@code drain}, {@code theft},
     * {@code eat-food}, {@code eat-light} and {@code all_sustains} all end the load. The name is a
     * real element, to show the refusal is of the type and not of the name.
     *
     * <p>Function aResistUnderATypeThatTakesNoResistIsRefused coded on 261214, commented in full on
     * 261214.
     *
     * @param type one of the five spellings of an effect type that reads no resist
     */
    @ParameterizedTest(name = "resist under {0} is refused")
    @ValueSource(strings = {"drain", "theft", "eat-food", "eat-light", "all_sustains"})
    @DisplayName("a resist under an effect type that takes none is refused at its line")
    void aResistUnderATypeThatTakesNoResistIsRefused(String type) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class, () -> assemble(List.of(
                new Directive("name", List.of("X"), 1),
                new Directive("effect", List.of(type), 2),
                new Directive("resist", List.of("FIRE"), 3))));

        assertTrue(thrown.getMessage().startsWith("Blow Effect at line: 3 of file: " + FILE + " has a resist"),
                thrown.getMessage());
        assertTrue(thrown.getMessage().contains("illegal effect-type"), thrown.getMessage());
    }

    /**
     * Each record starts from a fresh zeroed effect and inherits nothing from the record before it.
     * C's {@code parse_eff_name} takes a new {@code mem_zalloc} block for every {@code name:} line,
     * so a second record that sets nothing is power 0, eval 0, no description, colour 0
     * ({@code COLOUR_DARK}) in all three slots, no effect type and lash 0 ({@code PROJ_ACID}). The
     * port's empty description stands for C's null one, and the three resist fields are the NONE
     * constants where C's zeroed {@code resist} is the index 0 (accepted deviation). The first
     * record sets every field, so any value leaking across would show.
     *
     * <p>Function eachRecordStartsFromAFreshZeroedEffect coded on 261214, commented in full on
     * 261214.
     */
    @Test
    @DisplayName("a record that sets nothing is zeroed, whatever the record before it set")
    void eachRecordStartsFromAFreshZeroedEffect() {
        BlowEffect2ParseRecord full = new BlowEffect2ParseRecord(List.of(
                new Directive("name", List.of("A"), 1),
                new Directive("power", List.of("9"), 2),
                new Directive("eval", List.of("8"), 3),
                new Directive("desc", List.of("text"), 4),
                new Directive("base-colour", List.of("r"), 5),
                new Directive("resist-colour", List.of("g"), 6),
                new Directive("immune-colour", List.of("b"), 7),
                new Directive("effect", List.of("flag"), 8),
                new Directive("resist", List.of("FREE_ACT"), 9),
                new Directive("lash", List.of("FIRE"), 10)));
        BlowEffect2ParseRecord bare = new BlowEffect2ParseRecord(List.of(new Directive("name", List.of("B"), 11)));

        List<BlowEffect> effects = new BlowEffect2Assembler().assemble(List.of(full, bare), FILE);

        assertEquals(2, effects.size());
        BlowEffect first = effects.get(0);
        assertEquals("A", first.getName());
        assertEquals(ProjectionEnum.PROJ_FIRE, first.getLashType().getProjection());
        assertEquals(BlowEffectType.BET_FLAG, first.getEffectType());

        BlowEffect second = effects.get(1);
        assertEquals("B", second.getName());
        assertEquals(0, second.getPower());
        assertEquals(0, second.getEval());
        assertEquals("", second.getDesc());
        assertEquals(ColourEnum.COLOUR_DARK, second.getLoreAttr());
        assertEquals(ColourEnum.COLOUR_DARK, second.getLoreAttrResist());
        assertEquals(ColourEnum.COLOUR_DARK, second.getLoreAttrImmune());
        assertNull(second.getEffectType());
        assertEquals(ObjectFlag.OF_NONE, second.getObjectFlagResist());
        assertEquals(ElementEnum.ELEM_NONE, second.getElementEnumResist());
        assertEquals(ProjectionEnum.PROJ_NONE, second.getProjectionResist());
        assertEquals(ProjectionEnum.PROJ_ACID, second.getLashType().getProjection());
    }

    /**
     * A {@code power:} or {@code eval:} that is not a number ends the load at its own line. C reads
     * both with {@code parser_getint}, which returns {@code PARSE_ERROR_NOT_NUMBER} for text with no
     * leading digit, so {@code abc} is refused whichever of the two carries it. The first record
     * is sound, to show the refusal quotes the line of the bad directive and not of the record.
     *
     * <p>Function aNonNumericPowerOrEvalIsRefusedAtItsLine coded on 261214, commented in full on
     * 261214.
     *
     * @param directiveName {@code power} or {@code eval}
     */
    @ParameterizedTest(name = "{0}:abc is refused")
    @ValueSource(strings = {"power", "eval"})
    @DisplayName("a power or eval that is not a number is refused at its line")
    void aNonNumericPowerOrEvalIsRefusedAtItsLine(String directiveName) {
        DataFileParseException thrown = assertThrows(DataFileParseException.class, () -> assemble(List.of(
                new Directive("name", List.of("X"), 4),
                new Directive(directiveName, List.of("abc"), 5))));

        assertTrue(thrown.getMessage().contains("line: 5"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains(FILE), thrown.getMessage());
    }
}
