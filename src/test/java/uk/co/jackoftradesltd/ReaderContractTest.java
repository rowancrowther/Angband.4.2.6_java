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

package uk.co.jackoftradesltd;

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import uk.co.jackoftradesltd.backend.parser.*;
import uk.co.jackoftradesltd.channel.parser.Reader;
import uk.co.jackoftradesltd.frontend.ui.entry.reader.UIEntryReader;
import uk.co.jackoftradesltd.frontend.ui.entrybase.reader.UIEntryBaseReader;
import uk.co.jackoftradesltd.frontend.ui.entryrenderer.reader.UIEntryRendererReader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pins the failure half of the {@link Reader} contract on every reader that implements it, except
 * the parked {@code LoreReader} stub. The expectations are C's: {@code run_parser()}
 * ({@code datafile.c}) never carries on past a file it cannot find or a line it cannot parse.
 */
class ReaderContractTest {
    static Stream<Reader<?>> readers() {
        return Stream.of(
                new ActivationReader(),
                new ArtifactReader(),
                new BlowEffectReader(),
                new BlowMethodReader(),
                new BodyReader(),
                new BrandReader(),
                new ChestTrapReader(),
                new CurseReader(),
                new DungeonProfileReader(),
                new EgoItemReader(),
                new FlavourReader(),
                new HintReader(),
                new HistoryReader(),
                new ItemObjectReader(),
                new MonsterBaseReader(),
                new MonsterReader(),
                new MonsterSpellReader(),
                new NamesReader(),
                new ObjectBaseReader(),
                new ObjectPropertyReader(),
                new PainReader(),
                new PitReader(),
                new PlayerClassReader(),
                new PlayerPropertyReader(),
                new PlayerRaceReader(),
                new PlayerTimedReader(),
                new ProjectionReader(),
                new QuestReader(),
                new RealmReader(),
                new RoomProfileReader(),
                new ShapeReader(),
                new SlayReader(),
                new SummonReader(),
                new TerrainReader(),
                new TrapReader(),
                new VaultReader(),
                new WorldReader(),
                new UIEntryBaseReader(),
                new UIEntryReader(),
                new UIEntryRendererReader()
        );
    }

    /** C: {@code PARSE_ERROR_NO_FILE_FOUND}, which ends in a quit. */
    @ParameterizedTest
    @MethodSource("readers")
    void missingFileIsAnIOException(Reader<?> reader, @TempDir Path dir) {
        String missing = dir.resolve("missing.txt").toString();

        assertThrows(IOException.class, () -> reader.parseWithResults(missing));
    }

    /** C: {@code PARSE_ERROR_UNDEFINED_DIRECTIVE} from {@code parser_parse()}, which ends in a quit. */
    @ParameterizedTest
    @MethodSource("readers")
    void unknownDirectiveStopsTheParse(Reader<?> reader, @TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("bad.txt"), "no-such-directive:1\n");

        assertThrows(ParseCancellationException.class, () -> reader.parseWithResults(file.toString()));
    }
}
