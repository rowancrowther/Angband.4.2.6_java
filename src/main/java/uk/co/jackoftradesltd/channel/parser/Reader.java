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

package uk.co.jackoftradesltd.channel.parser;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.List;

/**
 * <p><code>Reader</code> interface</p>
 * <p>
 * Interface for the ANTLR4 data-file readers. Only one function <code>List&lt;T&gt; parse(String
 * filename)</code>. This function runs the file through the generated ANTLR4 code and returns the
 * items it assembled. The calling class is a loader, which installs the list in its registry: one
 * of the classes in <code>middle/game/globals/loaders</code>, or <code>UIDataLoader</code> for the
 * three UIEntry readers. The loaders are in turn run from elsewhere (<code>GameConstants</code>,
 * <code>GameEngine</code>, <code>UILoop</code>), and none of those calls a reader that implements
 * this interface.
 * <p>
 * Not every reader implements it: <code>GameConstantsReader</code>, <code>RandomReader</code> and
 * <code>VisualsReader</code> do not.
 *
 * <p>Interface Reader coded before 261212, commented in full on 261228, description reworded on
 * 261212.
 *
 * @author Rowan Crowther
 */
public interface Reader<T> {
    /**
     * Runs the parser over one data file and returns the items it assembled.
     *
     * <p>Function parse coded before 261212, commented in full on 261228.
     *
     * @param filename the name of the file
     * @return a list of the items read from the file, never {@code null}
     * @throws IOException if the file cannot be opened or read
     */
    @NotNull
    @Contract("_ -> !null")
    List<T> parse(@NotNull String filename) throws IOException;
}
