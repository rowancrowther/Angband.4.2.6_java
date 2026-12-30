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

package uk.co.jackoftradesltd.frontend.events;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.data.EventDataBoolean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link BirthEvents}: character creation's two ends, while they are still stubs.
 *
 * <p>The same claim as {@code MainEventsTest} makes about the phase transitions - each method
 * announces its own event, and the pair are distinct - over a much smaller surface. Kept as its own
 * class rather than folded in with the other five because the split between {@code ui-birth.c} and
 * {@code ui-display.c} is one the port deliberately keeps, and a shared test would quietly argue
 * the opposite.
 *
 * <p><b>What is not tested yet.</b> C also stores the quickstart flag, builds and frees the menus,
 * and names the savefile at these two points. The methods only log so far, so each of those four
 * has a {@code @Disabled} placeholder at the foot of this class, to be written when the behaviour
 * is. Until then the flag is checked as far as the log line and no further. The questions birth asks the player belong to {@code textui_do_birth},
 * which is deferred to Chapter 5.
 *
 * <p>Class BirthEventsTest coded before 261230, commented in full on 261230.
 *
 * @author Rowan Crowther
 */
class BirthEventsTest {

    private RecordingLog log;

    private BirthEvents birthEvents;

    @BeforeEach
    void setUp() {
        log = RecordingLog.attachedTo(BirthEvents.class);
        birthEvents = new BirthEvents();
    }

    @AfterEach
    void tearDown() {
        log.detach();
    }

    /**
     * Entering the birth screen announces entering, and nothing else.
     */
    @Test
    void enteringAnnouncesEnterBirth() {
        EventDataBoolean data = new EventDataBoolean(false);
        birthEvents.enterBirth(data);

        assertEquals(List.of("Executing " + GameEventType.EVENT_ENTER_BIRTH + "\nEvent data: " + data),
                log.lines());
    }

    /**
     * A flag of {@code true} is logged as {@code true}. C's {@code do_cmd_birth_init}
     * ({@code player-birth.c}) signals {@code true} when quickstart is allowed, and the other tests
     * here only send {@code false}, so a stub that ignored its payload would pass them.
     *
     * <p>Function enteringReportsAQuickstartFlagOfTrue coded on 261230, commented in full on 261230.
     */
    @Test
    void enteringReportsAQuickstartFlagOfTrue() {
        birthEvents.enterBirth(new EventDataBoolean(true));

        assertEquals(List.of("Executing EVENT_ENTER_BIRTH\nEvent data: EventDataBoolean[value=true]"),
                log.lines());
    }

    /**
     * A missing payload is refused, and the event is not announced as if it had arrived. C's
     * {@code ui_enter_birthscreen} ({@code ui-birth.c}) reads {@code data->flag} unchecked, so a
     * null there would crash; {@code event_signal_flag} always supplies one.
     *
     * <p>Function enteringWithNoPayloadIsRefused coded on 261230, commented in full on 261230.
     */
    @Test
    void enteringWithNoPayloadIsRefused() {
        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> birthEvents.enterBirth(null));

        String message = "No GameEventData provided for the enterBirth event";
        assertEquals(message, thrown.getMessage());
        assertEquals(List.of(message), log.lines(), "only the failure should be logged");
    }

    /**
     * Leaving the birth screen announces leaving. Worth its own test next to the one above for the
     * reason two-line classes usually are: the pair is exactly where a copy-paste lands.
     */
    @Test
    void leavingAnnouncesLeaveBirth() {
        birthEvents.leaveBirth();

        assertEquals(List.of("Executing " + GameEventType.EVENT_LEAVE_BIRTH), log.lines());
    }

    /**
     * The two are not the same line. Implied by the two tests above, and stated anyway because it
     * is the actual claim: the log is how these transitions will be read while they are stubs, and
     * a log that cannot tell them apart is worse than no log.
     */
    @Test
    void theTwoEndsAreDistinct() {
        EventDataBoolean data = new EventDataBoolean(false);
        birthEvents.enterBirth(data);
        birthEvents.leaveBirth();

        assertEquals(List.of(
                        "Executing " + GameEventType.EVENT_ENTER_BIRTH + "\nEvent data: " + data,
                        "Executing " + GameEventType.EVENT_LEAVE_BIRTH),
                log.lines(),
                "the birth screen's two ends should announce themselves differently, in order");
    }

    /**
     * Placeholder. C's {@code ui_enter_birthscreen} ({@code ui-birth.c}) copies {@code data->flag}
     * into {@code quickstart_allowed}, which {@code textui_do_birth} reads later: {@code true} opens
     * birth with the quickstart question, {@code false} with the choice of race. Test both values,
     * and that the flag is still held after the message that carried it has been handled.
     *
     * <p>Function enteringKeepsTheQuickstartFlag coded on 261230, commented in full on 261230.
     */
    @Test
    @Disabled("BirthEvents.enterBirth only logs the quickstart flag; it is not stored yet")
    void enteringKeepsTheQuickstartFlag() {
        fail("write once enterBirth stores the quickstart flag");
    }

    /**
     * Placeholder. C's {@code ui_enter_birthscreen} calls {@code setup_menus()} ({@code ui-birth.c})
     * whatever the flag says. It builds three menus: every race, with the cursor on the player's race
     * or the first; every class, likewise; and the roller, holding "Point-based" then
     * "Standard roller", with the cursor on the first.
     *
     * <p>Function enteringBuildsTheBirthMenus coded on 261230, commented in full on 261230.
     */
    @Test
    @Disabled("setup_menus is not ported yet; BirthEvents.enterBirth builds no menus")
    void enteringBuildsTheBirthMenus() {
        fail("write once setup_menus is ported");
    }

    /**
     * Placeholder. C's {@code ui_leave_birthscreen} ({@code ui-birth.c}) names the savefile after
     * {@code player->full_name}, made safe for a file name and with its suffix stripped, but only
     * when no savefile name is set. Test both cases: an unset name is filled in, and a set name is
     * left alone. The naming is core work, so this test moves if the behaviour is ported there.
     *
     * <p>Function leavingNamesTheSavefileOnlyWhenUnset coded on 261230, commented in full on 261230.
     */
    @Test
    @Disabled("savefile_set_name is not called when birth ends; BirthEvents.leaveBirth only logs")
    void leavingNamesTheSavefileOnlyWhenUnset() {
        fail("write once the savefile is named at the end of birth");
    }

    /**
     * Placeholder. C's {@code ui_leave_birthscreen} calls {@code free_birth_menus()}
     * ({@code ui-birth.c}), which frees the race, class and roller menus. In Java that means none of
     * the three is still held afterwards.
     *
     * <p>Function leavingReleasesTheBirthMenus coded on 261230, commented in full on 261230.
     */
    @Test
    @Disabled("free_birth_menus is not ported yet; there are no birth menus to release")
    void leavingReleasesTheBirthMenus() {
        fail("write once the birth menus exist");
    }
}
