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

package uk.co.jackoftradesltd.middle.player;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.data.EventDataBirthPoints;
import uk.co.jackoftradesltd.channel.messages.data.GameEventData;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.game.enums.CommandCode;
import uk.co.jackoftradesltd.middle.game.enums.CommandContext;
import uk.co.jackoftradesltd.middle.game.event.EventHandlerInterface;
import uk.co.jackoftradesltd.middle.game.event.EventsHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.Command;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link PlayerBirth#doCmdRefreshStats}, the port of C's {@code do_cmd_refresh_stats}
 * ({@code player-birth.c}).
 *
 * <p>The C:
 *
 * <pre>{@code
 * void do_cmd_refresh_stats(struct command *cmd)
 * {
 *         /* Refreshing is a no-op when using rolled stats. *\/
 *         if (rolled_stats) return;
 *         event_signal_birthpoints(points_spent, points_inc, points_left);
 * }
 * }</pre>
 *
 * <p><b>What is actually under test.</b> There is no computation here to verify beyond the
 * two-branch shapes itself: with {@code rolled_stats} true, the method must return without
 * touching the event bus at all; with it false, the method must re-signal {@code
 * EVENT_BIRTHPOINTS} carrying exactly {@link PlayerBirthStateRegistry}'s current {@code
 * pointsSpent}/{@code pointsInc}/{@code pointsLeft} - the same three values, not recomputed.
 * The {@code cmd} argument is never read in C, so one case here passes a command with a
 * {@code choice} arg set anyway, to pin down that it changes nothing.
 *
 * <p><b>The payload's arrays are pinned here too.</b> {@link EventsHandler#eventSignalBirthpoints}
 * turns the registry's two maps into arrays in C's stat order, and this command is the shortest way
 * to drive it. So these tests also cover the order, a stat with no entry, and the payload and the
 * maps being independent of each other.
 *
 * <p>Class PlayerBirthDoCmdRefreshStatsTest coded on 260907, commented in full on 260907, updated on
 * 261225 for a payload that holds arrays.
 *
 * @author Rowan Crowther
 */
class PlayerBirthDoCmdRefreshStatsTest {

    private CapturingBus bus;
    private EventsHandler realBus;

    private Map<Stats, Integer> savedRegistryPointsSpent;
    private Map<Stats, Integer> savedRegistryPointsInc;
    private int savedRegistryPointsLeft;
    private boolean savedRolledStats;

    /**
     * Builds the {@code CMD_REFRESH_STATS} command, optionally carrying a {@code choice} arg -
     * which C's {@code do_cmd_refresh_stats} never reads, so its presence should not matter.
     *
     * @param choice a {@code choice} arg to set, or {@code null} to leave the command bare
     * @return the command
     */
    private static Command refreshStatsCommand(Integer choice) {
        Command cmd = new Command(CommandContext.CTX_BIRTH, CommandCode.CMD_REFRESH_STATS, 0, 0,
                new ArrayList<>());
        if (choice != null) cmd.setArgChoice("choice", choice);
        return cmd;
    }

    /**
     * Builds a per-stat map with one entry for each real stat.
     *
     * @param str   the strength value
     * @param intel the intelligence value
     * @param wis   the wisdom value
     * @param dex   the dexterity value
     * @param con   the constitution value
     * @return the map, which the caller may change
     */
    private static Map<Stats, Integer> statsMap(int str, int intel, int wis, int dex, int con) {
        Map<Stats, Integer> stats = new HashMap<>();
        stats.put(Stats.STAT_STR, str);
        stats.put(Stats.STAT_INT, intel);
        stats.put(Stats.STAT_WIS, wis);
        stats.put(Stats.STAT_DEX, dex);
        stats.put(Stats.STAT_CON, con);
        return stats;
    }

    @BeforeEach
    void seedFixture() {
        bus = new CapturingBus();
        realBus = GameEngine.getEventsBusHandler();
        GameEngine.setEventsBusHandler(bus);

        savedRegistryPointsSpent = PlayerBirthStateRegistry.getPointsSpent();
        savedRegistryPointsInc = PlayerBirthStateRegistry.getPointsInc();
        savedRegistryPointsLeft = PlayerBirthStateRegistry.getPointsLeft();
        savedRolledStats = PlayerBirthStateRegistry.isRolledStats();
    }

    @AfterEach
    void restoreFixture() {
        GameEngine.setEventsBusHandler(realBus);

        PlayerBirthStateRegistry.setPointsSpent(savedRegistryPointsSpent);
        PlayerBirthStateRegistry.setPointsInc(savedRegistryPointsInc);
        PlayerBirthStateRegistry.setPointsLeft(savedRegistryPointsLeft);
        PlayerBirthStateRegistry.setRolledStats(savedRolledStats);
    }

    /**
     * The ordinary path: with {@code rolled_stats} false, the method must re-signal
     * {@code EVENT_BIRTHPOINTS} carrying the registry's current three values, each stat at the index
     * {@code list-stats.h} gives it: STR, INT, WIS, DEX, CON. All five values in the points array
     * differ, so any two stats changing places would show.
     */
    @Test
    @DisplayName("with point-buy stats active, re-signals EVENT_BIRTHPOINTS with the current totals")
    void pointBuyActiveResignalsCurrentTotals() {
        PlayerBirthStateRegistry.setPointsSpent(statsMap(8, 0, 3, 6, 1));
        PlayerBirthStateRegistry.setPointsInc(statsMap(4, 1, 1, 2, 1));
        PlayerBirthStateRegistry.setPointsLeft(2);
        PlayerBirthStateRegistry.setRolledStats(false);

        PlayerBirth.doCmdRefreshStats(refreshStatsCommand(null));

        assertEquals(List.of(GameEventType.EVENT_BIRTHPOINTS), bus.events);
        EventDataBirthPoints payload = bus.payloads.get(0);
        assertArrayEquals(new int[]{8, 0, 3, 6, 1}, payload.points(), "points spent, in C's stat order");
        assertArrayEquals(new int[]{4, 1, 1, 2, 1}, payload.incPoints(), "next costs, in C's stat order");
        assertEquals(2, payload.remaining());
    }

    /**
     * C's {@code points_spent} and {@code points_inc} are file-scope arrays, so a refresh before any
     * reset sends zeros. The port's maps start empty instead, and a stat with no entry must be sent
     * as 0 too. The maps must come out as they went in: C's {@code event_signal_birthpoints} takes
     * {@code const int *} and only reads.
     */
    @Test
    @DisplayName("a stat with no entry is sent as 0, and the maps are not written to")
    void missingStatIsSentAsZeroAndNotStored() {
        Map<Stats, Integer> pointsSpent = new HashMap<>();
        Map<Stats, Integer> pointsInc = new HashMap<>();
        pointsSpent.put(Stats.STAT_DEX, 6);
        PlayerBirthStateRegistry.setPointsSpent(pointsSpent);
        PlayerBirthStateRegistry.setPointsInc(pointsInc);
        PlayerBirthStateRegistry.setPointsLeft(14);
        PlayerBirthStateRegistry.setRolledStats(false);

        PlayerBirth.doCmdRefreshStats(refreshStatsCommand(null));

        EventDataBirthPoints payload = bus.payloads.get(0);
        assertArrayEquals(new int[]{0, 0, 0, 6, 0}, payload.points());
        assertArrayEquals(new int[]{0, 0, 0, 0, 0}, payload.incPoints());
        assertEquals(Map.of(Stats.STAT_DEX, 6), pointsSpent, "signalling must not add entries");
        assertTrue(pointsInc.isEmpty(), "signalling must not add entries");
    }

    /**
     * The port's own guarantee, with no C counterpart: C's handlers finish before the arrays can
     * change, but a Java handler may pass the payload to the UI thread. So a payload already sent
     * must keep its values when the registry's maps, which {@code buyStat} and {@code sellStat}
     * change in place, move on.
     */
    @Test
    @DisplayName("changing the registry's maps afterwards leaves a sent payload alone")
    void sentPayloadIsACopy() {
        Map<Stats, Integer> pointsSpent = statsMap(8, 0, 3, 6, 1);
        Map<Stats, Integer> pointsInc = statsMap(4, 1, 1, 2, 1);
        PlayerBirthStateRegistry.setPointsSpent(pointsSpent);
        PlayerBirthStateRegistry.setPointsInc(pointsInc);
        PlayerBirthStateRegistry.setPointsLeft(2);
        PlayerBirthStateRegistry.setRolledStats(false);

        PlayerBirth.doCmdRefreshStats(refreshStatsCommand(null));
        pointsSpent.put(Stats.STAT_DEX, 8);
        pointsInc.put(Stats.STAT_DEX, 4);

        EventDataBirthPoints payload = bus.payloads.get(0);
        assertArrayEquals(new int[]{8, 0, 3, 6, 1}, payload.points());
        assertArrayEquals(new int[]{4, 1, 1, 2, 1}, payload.incPoints());
    }

    /**
     * C's {@code if (rolled_stats) return;} is an unconditional early return - nothing runs
     * after it, so the event bus must see nothing at all.
     */
    @Test
    @DisplayName("with rolled stats active, is a no-op and never touches the event bus")
    void rolledStatsActiveIsNoOp() {
        PlayerBirthStateRegistry.setPointsLeft(4);
        PlayerBirthStateRegistry.setRolledStats(true);

        PlayerBirth.doCmdRefreshStats(refreshStatsCommand(null));

        assertTrue(bus.events.isEmpty(), "rolled_stats=true must return before signalling anything");
    }

    /**
     * C's {@code do_cmd_refresh_stats} never reads {@code cmd} at all - not even to check whether
     * a {@code choice} arg is present. Passing one anyway must not change the outcome.
     */
    @Test
    @DisplayName("an unused choice arg on the command changes nothing")
    void unusedChoiceArgIsIgnored() {
        Map<Stats, Integer> pointsSpent = new HashMap<>();
        Map<Stats, Integer> pointsInc = new HashMap<>();
        PlayerBirthStateRegistry.setPointsSpent(pointsSpent);
        PlayerBirthStateRegistry.setPointsInc(pointsInc);
        PlayerBirthStateRegistry.setPointsLeft(0);
        PlayerBirthStateRegistry.setRolledStats(false);

        PlayerBirth.doCmdRefreshStats(refreshStatsCommand(1));

        assertEquals(List.of(GameEventType.EVENT_BIRTHPOINTS), bus.events);
        assertEquals(0, bus.payloads.get(0).remaining());
    }

    /**
     * Captures the events and birthpoints payloads signalled during the test, in order.
     *
     * @author Rowan Crowther
     */
    private static class CapturingBus implements EventsHandler {
        private final List<GameEventType> events = new ArrayList<>();
        private final List<EventDataBirthPoints> payloads = new ArrayList<>();

        @Override
        public void eventAddHandler(GameEventType eventType, EventHandlerInterface handler) {
        }

        @Override
        public void eventRemoveHandler(GameEventType eventType, EventHandlerInterface handler) {
        }

        @Override
        public void eventRemoveHandlerType(GameEventType eventType) {
        }

        @Override
        public void gameEventDispatch(GameEventType eventType, GameEventData eventData) {
            events.add(eventType);
            payloads.add((EventDataBirthPoints) eventData);
        }
    }
}
