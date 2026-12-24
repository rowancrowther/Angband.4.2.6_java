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

package uk.co.jackoftradesltd.channel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The shape of the {@link Receiver} interface. C has no channel, so the expectation comes from the
 * interface's own promise to leave out the writing end. Blocking, waking, order and interruption
 * are pinned in {@link ChannelsTest}, which has the queues to show them.
 * <p>
 * Class ReceiverTest coded on 261224, commented in full on 261224.
 */
class ReceiverTest {

    /**
     * Any second method, a default one included, would widen what a holder can do.
     * <p>
     * Function offersOnlyTheReadingEnd coded on 261224, commented in full on 261224.
     */
    @Test
    @DisplayName("a receiver offers receive and nothing else")
    void offersOnlyTheReadingEnd() {
        List<String> methods = Arrays.stream(Receiver.class.getMethods())
                .map(Method::getName)
                .toList();

        assertEquals(List.of("receive"), methods);
    }
}
