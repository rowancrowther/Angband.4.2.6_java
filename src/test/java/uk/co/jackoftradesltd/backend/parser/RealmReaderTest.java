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
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseResult;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.magic.MagicRealm;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end throughput tests for {@link RealmReader}: file text -> {@code RealmLexer}/
 * {@code RealmGrammar} -> {@link uk.co.jackoftradesltd.backend.parser.realm.RealmParseRecord} ->
 * {@link uk.co.jackoftradesltd.backend.parser.realm.RealmAssembler} -> {@link MagicRealm}.
 *
 * <p>The realm assembler resolves only the primary casting {@link Stats} (via a {@code STAT_}
 * prefix); the verb, spell-noun and book-noun are kept as the free text C stores, so any book-noun
 * loads. There are no cross-file references, so no {@code GameConstants} seeding is required.
 *
 * <p>{@link MagicRealm} exposes only {@code getName()} and {@code getStat()}, so the verb, spell-noun
 * and book-noun are read reflectively via {@link #field}, as the stat is in most tests here.
 *
 * <p>Class RealmReaderTest coded before 261222, updated on 261222 to name {@code getStat()} and to add
 * the two repeated {@code stat:} tests.
 *
 * @author Rowan Crowther
 */
class RealmReaderTest {

    private static final String REAL_FILE = "lib/gamedata/realm.txt";

    @TempDir
    Path tempDir;

    // ---- fixture + reflection helpers ------------------------------------

    private ParseResult<MagicRealm> load(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content);
        return new RealmReader().parseWithResults(file.toString());
    }


    /**
     * A full realm record with every mandatory field, only the named parts substituted.
     */
    private static String realm(String name, String stat, String book) {
        return "name:" + name + "\nstat:" + stat + "\nverb:cast\n"
                + "spell-noun:spell\nbook-noun:" + book + "\n";
    }

    private static MagicRealm byName(List<MagicRealm> realms, String name) {
        return realms.stream().filter(r -> r.getName().equals(name)).findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(MagicRealm r, String name) throws Exception {
        Field f = MagicRealm.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(r);
    }

    // ---- Happy path: the real file ---------------------------------------

    @Test
    void realFileLoadsAllFourRealms() throws IOException {
        ParseResult<MagicRealm> result = new RealmReader().parseWithResults(REAL_FILE);

        assertEquals(4, result.items().size());
    }

    @Test
    void everyFieldResolvesForTheArcaneRealm() throws Exception {
        MagicRealm arcane = byName(new RealmReader().parse(REAL_FILE), "arcane");
        assertNotNull(arcane);

        assertEquals(Stats.STAT_INT, field(arcane, "stat"));
        assertEquals("cast", field(arcane, "verb"));
        assertEquals("spell", field(arcane, "spellNoun"));
        // book-noun is kept as the raw text, spaces and all, exactly as lib/gamedata/realm.txt has it.
        assertEquals("magic book", field(arcane, "bookNoun"));
    }

    @Test
    void eachRealmKeepsItsOwnStatVerbNounsFromTheRealFile() throws Exception {
        List<MagicRealm> realms = new RealmReader().parse(REAL_FILE);

        // Expected values are lib/gamedata/realm.txt in the C tree.
        assertEquals(Stats.STAT_WIS, field(byName(realms, "divine"), "stat"));
        assertEquals("recite", field(byName(realms, "divine"), "verb"));
        assertEquals("prayer", field(byName(realms, "divine"), "spellNoun"));
        assertEquals("prayer book", field(byName(realms, "divine"), "bookNoun"));
        assertEquals(Stats.STAT_WIS, field(byName(realms, "nature"), "stat"));
        assertEquals("chant", field(byName(realms, "nature"), "verb"));
        assertEquals("verse", field(byName(realms, "nature"), "spellNoun"));
        assertEquals("nature book", field(byName(realms, "nature"), "bookNoun"));
        assertEquals(Stats.STAT_INT, field(byName(realms, "shadow"), "stat"));
        assertEquals("perform", field(byName(realms, "shadow"), "verb"));
        assertEquals("ritual", field(byName(realms, "shadow"), "spellNoun"));
        assertEquals("shadow book", field(byName(realms, "shadow"), "bookNoun"));
    }

    // ---- A stat that names no stat stops the load ------------------------

    @Test
    void unknownStatStopsTheLoadAsCsParseErrorDoes() {
        // C: parse_realm_stat returns PARSE_ERROR_INVALID_SPELL_STAT, which ends the realm.txt load.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-stat.txt",
                realm("weird", "ZZZ", "magic book")));

        assertTrue(e.getMessage().endsWith("has an illegal stat value: ZZZ"), e::getMessage);
    }

    @Test
    void anyBookNounLoadsAsRawText() throws Exception {
        // C's tests/parse/realm.c (test_book_noun0) loads "exercise manual" and "hymnal"; the
        // parser stores the text and nothing in C resolves it, so neither may drop the realm.
        ParseResult<MagicRealm> result = load("free-book.txt", realm("gym", "INT", "exercise manual") + realm("choir", "WIS", "hymnal"));

        assertEquals(2, result.items().size());
        assertEquals("exercise manual", field(byName(result.items(), "gym"), "bookNoun"));
        assertEquals("hymnal", field(byName(result.items(), "choir"), "bookNoun"));
    }

    @Test
    void oneBadRealmStopsTheWholeLoadSoNoRealmIsKept() {
        // C quits on the bad stat, so the realm before it is lost with the rest.
        assertThrows(DataFileParseException.class, () -> load("mixed.txt", realm("good", "INT", "magic book") + realm("bad", "ZZZ", "magic book")));
    }

    // ---- Absent directives and hard errors -------------------------------

    @Test
    void aMissingVerbReadsAsExecuteHereWhereCHoldsNull() throws Exception {
        // Accepted deviation (docs/Accepted_Deviations.md, 261222). C: parse_realm_verb never runs, so
        // the zero-filled realm's verb stays NULL. The grammar hands over "" and the assembler makes
        // it "execute".
        ParseResult<MagicRealm> result = load("missing-field.txt", "name:weird\nstat:INT\nspell-noun:spell\nbook-noun:magic book\n");

        assertEquals(1, result.items().size());
        assertEquals("execute", field(result.items().get(0), "verb"));
    }

    @Test
    void aRecordWithOnlyANameAndASpellNounLoadsAsInC() throws IOException {
        // The realm rule needs only the name:, and the assembler only the spell-noun: besides.
        assertEquals(1, load("name-only.txt", "name:weird\nspell-noun:spell\n").items().size());
    }

    /**
     * A realm with no {@code spell-noun:} line stops the load. C loads it with a {@code NULL} noun and
     * crashes in play, when {@code calc_spells} ({@code player-calcs.c}) hands that {@code NULL} to
     * {@code my_strcpy}. See {@code docs/C_Crashes_Java_Throws.md}.
     *
     * <p>Function aRealmWithNoSpellNounIsRefusedHereWhereCCrashes coded on 261222, commented in full
     * on 261222.
     */
    @Test
    void aRealmWithNoSpellNounIsRefusedHereWhereCCrashes() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("no-spell-noun.txt",
                realm("good", "INT", "magic book") + "name:weird\nstat:INT\nverb:cast\nbook-noun:magic book\n"));

        assertTrue(e.getMessage().startsWith("Realm starting at line: 6 of file: "), e::getMessage);
        assertTrue(e.getMessage().endsWith("has an empty spell noun value"), e::getMessage);
    }

    // ---- Grammar/lexer architecture --------------------------------------

    @Test
    void commentsAndBlankLinesAreSkippedEvenMidRecord() throws IOException {
        // COMMENT/EOL (from the CommentsAndEol import) are on the skip channel, so they may fall
        // anywhere between tokens — including between two directives of the same record.
        ParseResult<MagicRealm> result = load("comments.txt",
                "# a leading comment\n\n"
                        + "name:mystic\nstat:INT\n"
                        + "# a comment between directives\n"
                        + "verb:cast\nspell-noun:spell\nbook-noun:magic book\n");

        assertEquals(1, result.items().size());
        assertEquals("mystic", result.items().get(0).getName());
    }

    @Test
    void crlfLineEndingsParseCleanly() throws IOException {
        // FREE_TEXT_EOL ('\r'* '\n') and EOL (' '* '\r'? '\n') both swallow the carriage return,
        // so a Windows-authored file must parse identically to a unix one.
        ParseResult<MagicRealm> result = load("crlf.txt",
                ""
                        + "name:arcane\r\nstat:INT\r\nverb:cast\r\n"
                        + "spell-noun:spell\r\nbook-noun:magic book\r\n");

        assertEquals(1, result.items().size());
        assertEquals("arcane", result.items().get(0).getName());
    }

    @Test
    void freeTextValuesPreserveInternalSpacesAndCase() throws Exception {
        // The FREE_TEXT-mode STRING captures the whole value verbatim — multi-word, mixed-case,
        // untrimmed of interior spacing — which is why name/verb/spell-noun are free text not FLAGs.
        ParseResult<MagicRealm> result = load("free-text.txt", "name:High Mystic\nstat:INT\nverb:solemnly intone\n"
                        + "spell-noun:arcane whisper\nbook-noun:magic book\n");

        MagicRealm r = result.items().get(0);
        assertEquals("High Mystic", r.getName());
        assertEquals("solemnly intone", field(r, "verb"));
        assertEquals("arcane whisper", field(r, "spellNoun"));
    }

    @Test
    void fieldsAreAcceptedInAnyOrderAfterName() throws Exception {
        // After name:, the four flavour directives may appear in any order; here verb precedes
        // stat, and every field must still resolve correctly.
        ParseResult<MagicRealm> result = load("reordered.txt", "name:weird\nverb:cast\nstat:INT\nspell-noun:spell\nbook-noun:magic book\n");

        assertEquals(1, result.items().size());
        MagicRealm r = result.items().get(0);
        assertEquals("weird", r.getName());
        assertEquals(Stats.STAT_INT, field(r, "stat"));
        assertEquals("cast", field(r, "verb"));
        assertEquals("magic book", field(r, "bookNoun"));
    }

    @Test
    void anEmptyValueAfterADirectiveIsAHardError() throws IOException {
        // STRING is one-or-more chars, so "verb:" with nothing after it produces no STRING token
        // and the verb rule (VERB STRING) cannot complete.
        assertThrows(ParseCancellationException.class, () -> load("empty-value.txt", "name:weird\nstat:INT\nverb:\nspell-noun:spell\nbook-noun:magic book\n"));

    }

    // ---- Added 261018: C-derived expectations (init.c parse_realm_*, finish_parse_realm) ----

    @Test
    void realFileComesBackInReverseFileOrderAsCsRealmsListDoes() throws IOException {
        // C: parse_realm_name pushes each new realm onto the head (realm->next = h) and
        // finish_parse_realm keeps that list, so realm.txt's arcane, divine, nature, shadow
        // is walked as shadow, nature, divine, arcane.
        List<MagicRealm> realms = new RealmReader().parse(REAL_FILE);

        assertEquals(List.of("shadow", "nature", "divine", "arcane"),
                realms.stream().map(MagicRealm::getName).toList());
    }

    @Test
    void realFileGivesTheFullTableOfFlavourFieldsInCsOrder() throws Exception {
        // Expected rows are lib/gamedata/realm.txt in the C tree, in C's list order.
        String[][] expected = {
                {"shadow", "STAT_INT", "perform", "ritual", "shadow book"},
                {"nature", "STAT_WIS", "chant", "verse", "nature book"},
                {"divine", "STAT_WIS", "recite", "prayer", "prayer book"},
                {"arcane", "STAT_INT", "cast", "spell", "magic book"}};
        List<MagicRealm> realms = new RealmReader().parse(REAL_FILE);

        assertEquals(expected.length, realms.size());
        for (int i = 0; i < expected.length; i++) {
            MagicRealm r = realms.get(i);
            assertEquals(expected[i][0], r.getName());
            assertEquals(expected[i][1], field(r, "stat").toString());
            assertEquals(expected[i][2], field(r, "verb"));
            assertEquals(expected[i][3], field(r, "spellNoun"));
            assertEquals(expected[i][4], field(r, "bookNoun"));
        }
    }

    @Test
    void aMissingFileIsAnIOExceptionWhereCQuits() {
        // C: run_parse_realm calls parse_file_quit_not_found, which quits the game.
        assertThrows(IOException.class,
                () -> new RealmReader().parseWithResults(tempDir.resolve("no-such-file.txt").toString()));
    }

    /**
     * {@code parse} and {@code parseWithResults} give the same realms for a clean file.
     *
     * <p>Function parseAndParseWithResultsAgree coded on 261104, commented in full on 261104. It
     * replaces parseDiscardsTheErrorsThatParseWithResultsKeeps, whose soft error went with the
     * {@code record-count:} header.
     */
    @Test
    void parseAndParseWithResultsAgree() throws IOException {
        String text = realm("good", "INT", "magic book");
        Path file = tempDir.resolve("both-forms.txt");
        Files.writeString(file, text);

        assertEquals(1, new RealmReader().parse(file.toString()).size());
        assertEquals(1, new RealmReader().parseWithResults(file.toString()).items().size());
    }

    @Test
    void theUnknownStatMessageNamesTheRecordsLineTheFileAndTheStat() {
        // Line 1 is a blank line, line 2 the name: of the bad record.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-stat-line.txt",
                "\n" + realm("weird", "ZZZ", "magic book")));

        assertEquals("Realm starting at line: 2 of file: " + tempDir.resolve("bad-stat-line.txt")
                + " has an illegal stat value: ZZZ", e.getMessage());
    }

    @Test
    void aRepeatedDirectiveKeepsTheLastValueAsCsHandlersOverwrite() throws Exception {
        // C: parse_realm_verb frees the old verb and stores the new one; the other handlers do the same.
        ParseResult<MagicRealm> result = load("repeat.txt", "name:weird\nstat:INT\nverb:cast\nverb:invoke\nspell-noun:spell\nbook-noun:magic book\n");

        assertEquals("invoke", field(result.items().get(0), "verb"));
    }

    @Test
    void anUndefinedDirectiveIsAHardErrorAsCsUndefinedDirectiveIs() {
        // C: parser_parse finds no hook for "foo" and returns PARSE_ERROR_UNDEFINED_DIRECTIVE, which
        // ends the realm.txt load. Here no RealmLexer rule matches "foo:", so it is a lexer error.
        assertThrows(ParseCancellationException.class, () -> load("undefined-directive.txt",
                "name:weird\nstat:INT\nfoo:bar\nverb:cast\nspell-noun:spell\nbook-noun:magic book\n"));
    }

    @Test
    void anEmptyNameIsAHardErrorAsCsMissingFieldIs() {
        // C: "name:" leaves nothing for strtok(sp, "") to return, so parser_parse returns
        // PARSE_ERROR_MISSING_FIELD; STRING is one-or-more here, so the name rule cannot complete.
        assertThrows(ParseCancellationException.class, () -> load("empty-name.txt",
                "name:\nstat:INT\nverb:cast\nspell-noun:spell\nbook-noun:magic book\n"));
    }

    @Test
    void aDirectiveBeforeAnyNameIsAHardErrorAsCsMissingRecordHeaderIs() throws IOException {
        // C: parse_realm_stat returns PARSE_ERROR_MISSING_RECORD_HEADER when no name: has been read.
        assertThrows(ParseCancellationException.class, () -> load("no-header.txt", "stat:INT\nname:weird\nverb:cast\nspell-noun:spell\nbook-noun:magic book\n"));

    }

    @Test
    void aFileWithNoRealmsLoadsNothingAsInC() throws IOException {
        // C ends with an empty realms list, and the file rule now takes it.
        assertEquals(0, load("empty.txt", "").items().size());
    }

    @Test
    void everyRealStatNameResolvesToItsIndex() throws Exception {
        // C: stat_name_list is STR, INT, WIS, DEX, CON and stat_name_to_idx returns the index.
        String[][] cases = {{"STR", "STAT_STR"}, {"INT", "STAT_INT"}, {"WIS", "STAT_WIS"},
                {"DEX", "STAT_DEX"}, {"CON", "STAT_CON"}};
        for (String[] c : cases) {
            ParseResult<MagicRealm> result = load("stat-" + c[0] + ".txt",
                    realm("r", c[0], "magic book"));
            assertEquals(c[1], field(result.items().get(0), "stat").toString());
        }
    }

    // ---- Stat resolution as C does it (fixed since docs/Assembler_Issues.md) ----


    @Test
    void aLowerCaseStatLoadsAsCDoesIgnoringCase() throws Exception {
        // C: stat_name_to_idx compares with my_stricmp, so "stat:int" is STAT_INT.
        ParseResult<MagicRealm> result = load("lower-stat.txt",
                realm("weird", "int", "magic book"));

        assertEquals(Stats.STAT_INT, field(result.items().get(0), "stat"));
    }

    @Test
    void statNoneStopsTheLoadAsCDoes() {
        // C: "NONE" is not in stat_name_list, so stat_name_to_idx returns -1 and the parse fails.
        assertThrows(DataFileParseException.class, () -> load("none-stat.txt",
                realm("weird", "NONE", "magic book")));
    }

    @Test
    void aRealmWithNoStatIsKeptAsStrengthAsCDoes() throws Exception {
        // C: the realm is zero-filled and parse_realm_stat is never called, so stat stays 0 (STAT_STR).
        ParseResult<MagicRealm> result = load("no-stat.txt", "name:weird\nverb:cast\nspell-noun:spell\nbook-noun:magic book\n");

        assertEquals(1, result.items().size());
        assertEquals(Stats.STAT_STR, field(result.items().get(0), "stat"));
    }

    // ---- Indentation, as C's parser_parse reads it ----


    @Test
    void anIndentedDirectiveLoadsAsInC() throws Exception {
        // C: parser_parse skips leading isspace characters before it reads the directive name, and so
        // does the INDENT rule in CommentsAndEol.
        ParseResult<MagicRealm> result = load("indented.txt", "name:weird\n  stat:INT\nverb:cast\nspell-noun:spell\nbook-noun:magic book\n");

        assertEquals(Stats.STAT_INT, field(result.items().get(0), "stat"));
    }

    // ---- stat: is a sym in C, so it is cut at the first colon ------------------------

    /** The stat each value loads as; C reads {@code stat} with {@code strtok(sp, ":")}. */
    private Stats statLoaded(String fileName, String statValue) throws Exception {
        return field(load(fileName, realm("weird", statValue, "magic book")).items().get(0), "stat");
    }

    @Test
    void textAfterASecondColonOnTheStatLineIsDroppedAsInC() throws Exception {
        // C: stat is a sym, tokenized on ':', so "stat:INT:extra" reads INT and drops the rest.
        assertEquals(Stats.STAT_INT, statLoaded("stat-colon.txt", "INT:extra"));
        assertEquals(Stats.STAT_INT, statLoaded("stat-trailing-colon.txt", "INT:"));
    }

    @Test
    void leadingColonsBeforeTheStatAreSkippedAsInC() throws Exception {
        // C: strtok skips leading delimiters, so "stat::INT" and "stat:::INT" both read INT.
        assertEquals(Stats.STAT_INT, statLoaded("stat-lead-1.txt", ":INT"));
        assertEquals(Stats.STAT_INT, statLoaded("stat-lead-2.txt", "::INT"));
    }

    @Test
    void theFirstPieceOfTheStatLineDecidesAsInC() throws Exception {
        // C: only the text before the first colon reaches stat_name_to_idx.
        assertEquals(Stats.STAT_INT, statLoaded("stat-lower-colon.txt", "int:x"));
        assertEquals(Stats.STAT_MAX, statLoaded("stat-max-colon.txt", "MAX:x"));
        for (String value : new String[]{"ZZZ:INT", "NONE:INT"}) {
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> statLoaded("stat-bad-first.txt", value), value);
            assertTrue(e.getMessage().endsWith("has an illegal stat value: " + value), e::getMessage);
        }
    }

    @Test
    void aStatWithABlankBesideTheColonIsRefusedAsInC() {
        // C: strtok keeps the blank, so " INT" and "INT " are not in stat_name_list.
        for (String value : new String[]{" INT", "INT :x"}) {
            assertThrows(DataFileParseException.class, () -> statLoaded("stat-blank.txt", value), value);
        }
    }

    @Test
    void aStatLineWithNoNameIsRefusedAsInC() {
        // C: strtok finds no token for "stat:", "stat::" or "stat:::", so parser_parse returns
        // PARSE_ERROR_MISSING_FIELD. A record with no stat: line at all is a different case and loads.
        for (String value : new String[]{"", ":", "::", ":::"}) {
            DataFileParseException e = assertThrows(DataFileParseException.class,
                    () -> statLoaded("stat-no-name.txt", value), "stat:" + value);
            assertTrue(e.getMessage().contains("stat value"), e::getMessage);
        }
    }

    @Test
    void aStatLineWithNoNameNamesTheRecordLineAsInC() {
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("second-no-name.txt",
                realm("one", "INT", "magic book") + realm("two", "::", "magic book")));

        assertTrue(e.getMessage().startsWith("Realm starting at line: 6 of file: "), e::getMessage);
    }

    // ---- Added 261212: list shapes and handler semantics from init.c (parse_realm_*) ----

    /**
     * A file of synthetic realms comes back last-first, not only the shipped one.
     *
     * <p>Function aSyntheticFileComesBackInReverseFileOrder coded on 261212, commented in full on
     * 261212.
     */
    @Test
    void aSyntheticFileComesBackInReverseFileOrder() throws IOException {
        // C: parse_realm_name sets realm->next = h and makes the new realm the head, so three
        // realms read a, b, c are walked c, b, a.
        String text = realm("a", "STR", "x") + realm("b", "DEX", "y") + realm("c", "CON", "z");

        assertEquals(List.of("c", "b", "a"),
                load("three.txt", text).items().stream().map(MagicRealm::getName).toList());
    }

    /**
     * A second {@code name:} opens a second realm, and later directives belong to it.
     *
     * <p>Function aRepeatedNameOpensAnotherRealm coded on 261212, commented in full on 261212.
     */
    @Test
    void aRepeatedNameOpensAnotherRealm() throws Exception {
        // C: parse_realm_name allocates a new realm on every name: line, so the verb after the second
        // name: is stored in the second realm and the first keeps its own.
        ParseResult<MagicRealm> result = load("two-names.txt",
                "name:first\nstat:INT\nverb:cast\nspell-noun:spell\n"
                        + "name:second\nverb:invoke\nspell-noun:rite\n");

        assertEquals(2, result.items().size());
        assertEquals("invoke", field(byName(result.items(), "second"), "verb"));
        assertEquals("cast", field(byName(result.items(), "first"), "verb"));
        assertEquals(Stats.STAT_STR, field(byName(result.items(), "second"), "stat"));
    }

    /**
     * Every directive that C overwrites keeps its last value.
     *
     * <p>Function everyRepeatedDirectiveKeepsItsLastValue coded on 261212, commented in full on
     * 261212.
     */
    @Test
    void everyRepeatedDirectiveKeepsItsLastValue() throws Exception {
        // C: parse_realm_stat assigns, and verb, spell-noun and book-noun free the old string and
        // store the new one, so the second line of each pair wins.
        ParseResult<MagicRealm> result = load("repeat-all.txt",
                "name:weird\nstat:INT\nstat:WIS\nverb:cast\nverb:invoke\n"
                        + "spell-noun:spell\nspell-noun:rite\nbook-noun:tome\nbook-noun:codex\n");

        MagicRealm r = result.items().get(0);
        assertEquals(Stats.STAT_WIS, field(r, "stat"));
        assertEquals("invoke", field(r, "verb"));
        assertEquals("rite", field(r, "spellNoun"));
        assertEquals("codex", field(r, "bookNoun"));
    }

    /**
     * C's {@code parse_realm_stat} checks each {@code stat:} line as it is read, so an unknown stat
     * stops the load ({@code PARSE_ERROR_INVALID_SPELL_STAT}) even when a good line follows. Java
     * loads the realm as {@code INT}, because the grammar keeps only the last line. Parked, see
     * {@code docs/Parked.md}.
     *
     * <p>Function aBadEarlierStatLineIsRefusedHereWhereJavaKeepsTheLastLine coded on 261222,
     * commented in full on 261222, updated on 261222 to add the spell-noun and check the message.
     */
    @Test
    @Disabled("Known divergence, parked: the record keeps only the last stat: line, so a bad earlier one is never checked")
    void aBadEarlierStatLineIsRefusedHereWhereJavaKeepsTheLastLine() {
        // The spell-noun: is there so that only the stat can stop the load.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("bad-earlier-stat.txt", "name:weird\nstat:ZZZ\nstat:INT\nspell-noun:spell\n"));

        assertTrue(e.getMessage().endsWith("has an illegal stat value: ZZZ"), e::getMessage);
    }

    /**
     * The same for a {@code stat:} line with no name, which C's {@code parser_parse} refuses with
     * {@code PARSE_ERROR_MISSING_FIELD}.
     *
     * <p>Function anEmptyEarlierStatLineIsRefusedHereWhereJavaKeepsTheLastLine coded on 261222,
     * commented in full on 261222, updated on 261222 to add the spell-noun and check the message.
     */
    @Test
    @Disabled("Known divergence, parked: the record keeps only the last stat: line, so an empty earlier one is never checked")
    void anEmptyEarlierStatLineIsRefusedHereWhereJavaKeepsTheLastLine() {
        // The spell-noun: is there so that only the stat can stop the load.
        DataFileParseException e = assertThrows(DataFileParseException.class,
                () -> load("empty-earlier-stat.txt", "name:weird\nstat:\nstat:INT\nspell-noun:spell\n"));

        assertTrue(e.getMessage().endsWith("has an empty stat value"), e::getMessage);
    }

    /**
     * Each of the four non-name directives is refused before the first {@code name:}.
     *
     * <p>Function everyDirectiveBeforeAnyNameIsAHardError coded on 261212, commented in full on
     * 261212.
     */
    @Test
    void everyDirectiveBeforeAnyNameIsAHardError() {
        // C: parse_realm_stat, _verb, _spell_noun and _book_noun each return
        // PARSE_ERROR_MISSING_RECORD_HEADER when parser_priv is still NULL.
        for (String line : new String[]{"stat:INT", "verb:cast", "spell-noun:spell", "book-noun:magic book"}) {
            assertThrows(ParseCancellationException.class,
                    () -> load("headless.txt", line + "\nname:weird\n"), line);
        }
    }

    /**
     * A file of only comments and blank lines holds no realm.
     *
     * <p>Function aFileOfOnlyCommentsLoadsNothing coded on 261212, commented in full on 261212.
     */
    @Test
    void aFileOfOnlyCommentsLoadsNothing() throws IOException {
        // C: no directive is ever parsed, so parser_priv stays NULL and realms is left NULL.
        assertEquals(0, load("comments-only.txt", "# File: realm.txt\n\n# name: realm name\n").items().size());
    }

    /**
     * A bad stat in the first realm stops the load even when a good realm follows.
     *
     * <p>Function aBadFirstRealmLosesTheGoodOneAfterIt coded on 261212, commented in full on 261212.
     */
    @Test
    void aBadFirstRealmLosesTheGoodOneAfterIt() {
        // C quits on the first PARSE_ERROR_INVALID_SPELL_STAT, so the later realm is never read.
        DataFileParseException e = assertThrows(DataFileParseException.class, () -> load("bad-first.txt",
                realm("bad", "ZZZ", "magic book") + realm("good", "INT", "magic book")));

        assertTrue(e.getMessage().startsWith("Realm starting at line: 1 of file: "), e::getMessage);
    }
}
