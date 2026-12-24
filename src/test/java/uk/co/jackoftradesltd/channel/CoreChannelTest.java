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
import org.junit.jupiter.api.Timeout;
import uk.co.jackoftradesltd.channel.corechannel.CoreReceiver;
import uk.co.jackoftradesltd.channel.corechannel.CoreSender;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The {@link CoreChannel} view of the two queues. C has no channel to derive values from, so this
 * pins the contract the record's Javadoc states. The wiring of the two ends is pinned in
 * {@link ChannelsTest}.
 * <p>
 * Class CoreChannelTest coded on 261224, commented in full on 261224.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
class CoreChannelTest {

    /**
     * The whole component list is asserted, so handing the core anything more, such as a
     * {@link UIChannel}, fails here.
     * <p>
     * Function holdsExactlyTheCoreEnds coded on 261224, commented in full on 261224.
     */
    @Test
    @DisplayName("holds the core's receiver and sender, and nothing else")
    void holdsExactlyTheCoreEnds() {
        List<Class<?>> types = Arrays.stream(CoreChannel.class.getRecordComponents())
                .<Class<?>>map(RecordComponent::getType)
                .toList();

        assertEquals(List.of(CoreReceiver.class, CoreSender.class), types);
    }

    /**
     * The core sends first, so a core sender wired back to its own inbox would leave the event at
     * the head of that inbox, ahead of {@code START}, and fail the first assertion.
     * <p>
     * Function sendCrossesToTheUi coded on 261224, commented in full on 261224.
     */
    @Test
    @DisplayName("what the core sends reaches the UI and never its own inbox")
    void sendCrossesToTheUi() throws InterruptedException {
        Channels channels = Channels.create();
        CoreChannel core = channels.coreChannel();
        UIMessage start = new UIMessage.LifecycleUIMessage(UILifecycleEvent.START);
        CoreMessage enterInit = new CoreMessage.SimpleCoreMessage(GameEventType.EVENT_ENTER_INIT);

        core.coreSender().send(enterInit);
        channels.uiChannel().uiSender().send(start);

        assertEquals(start, core.coreReceiver().receive());
        assertEquals(enterInit, channels.uiChannel().uiReceiver().receive());
    }
}
