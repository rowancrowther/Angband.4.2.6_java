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

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.messages.data.*;
import uk.co.jackoftradesltd.channel.strings.AngbandDisplayCharacter;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.enums.Stats;
import uk.co.jackoftradesltd.middle.game.event.EventHandlerInterface;
import uk.co.jackoftradesltd.middle.game.event.EventsHandler;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.game.globals.registry.PlayerRegistry;
import uk.co.jackoftradesltd.middle.gameinput.DefaultGameInput;
import uk.co.jackoftradesltd.middle.gameinput.GameInputHolder;
import uk.co.jackoftradesltd.middle.magic.ClassMagic;
import uk.co.jackoftradesltd.middle.monsters.Monster;
import uk.co.jackoftradesltd.middle.monsters.enums.MonTimed;
import uk.co.jackoftradesltd.middle.monsters.enums.MonsterFlag;
import uk.co.jackoftradesltd.middle.objects.ItemObject;
import uk.co.jackoftradesltd.middle.objects.ObjectKind;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;
import uk.co.jackoftradesltd.middle.player.enums.PlayerFlag;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionEnum;
import uk.co.jackoftradesltd.middle.player.enums.PlayerRedraw;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;
import uk.co.jackoftradesltd.testsupport.CalcBonusesFixture;
import uk.co.jackoftradesltd.testsupport.SeededPlayerRegistry;

import java.lang.reflect.Field;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link PlayerCalcs#redrawStuff()}, the port of C's {@code redraw_stuff}
 * ({@code player-calcs.c}).
 *
 * <p>Nothing is painted by the method, so what is worth pinning is which events reach the bus, which
 * flags are cleared, and which of C's four ways out was taken. All of it is read off the C function
 * and its {@code redraw_events} table ({@code player-calcs.c}) rather than off the port: the
 * flag-to-event pairing below is a transcription of that table, with {@code PR_MAP} - which the
 * table deliberately omits - handled separately, as C does, because it carries data. {@code PR_HP}
 * carries data too, but for a port-only reason: C's table treats it like any other flag because its
 * handler, {@code prt_hp}, reads the pair off the shared {@code player} global; the port has no such
 * global on the far side of the core-to-front-end boundary, so {@code redrawStuff} attaches the pair
 * to the signal itself instead.
 *
 * <p>Ordering is only partly checked, and deliberately so. C emits its events in table order; the
 * port iterates the flag set instead, and Rowan has chosen not to reproduce the table's order. What
 * C's structure does guarantee, and what is therefore checked here, is that the map comes after the
 * other events and {@code EVENT_END} comes last of all.
 *
 * <p>The interesting boundaries are the resting/running hack ({@code % 100}, with a pending message
 * or map overriding it) and the hidden-map narrowing to {@code PR_SUBWINDOW}. The two interact: the
 * narrowing happens first, so with the map hidden the two overrides have already been masked out of
 * the snapshot and the hack always returns - a case worth its own test because it is easy to port in
 * the wrong order and hard to notice.
 *
 * <p>Globals are involved ({@link GameState#getCharacterGenerated()}, the {@code GameInput} boundary and
 * the events bus), so all three are set explicitly here and put back afterwards.
 *
 * <p>Class PlayerRedrawStuffTest coded on 260828, commented in full on 260828, updated on 261227 for
 * the armour class sent as two figures.
 *
 * @author Rowan Crowther
 */
@ExtendWith(SeededPlayerRegistry.class)
class PlayerRedrawStuffTest {

    /**
     * C's {@code redraw_events} table, transcribed: the event each flag signals. {@code PR_MAP} is
     * absent from the C table and so absent here.
     */
    private static final Map<PlayerRedraw, GameEventType> C_TABLE = new EnumMap<>(PlayerRedraw.class);
    /**
     * C's {@code PR_SUBWINDOW} group ({@code player-calcs.h}), the only flags that survive a
     * hidden map.
     */
    private static final Set<PlayerRedraw> C_SUBWINDOW = Set.of(PlayerRedraw.PR_MONSTER,
            PlayerRedraw.PR_OBJECT, PlayerRedraw.PR_MONLIST, PlayerRedraw.PR_ITEMLIST);

    static {
        C_TABLE.put(PlayerRedraw.PR_MISC, GameEventType.EVENT_RACE_CLASS);
        C_TABLE.put(PlayerRedraw.PR_TITLE, GameEventType.EVENT_PLAYERTITLE);
        C_TABLE.put(PlayerRedraw.PR_LEV, GameEventType.EVENT_PLAYERLEVEL);
        C_TABLE.put(PlayerRedraw.PR_EXP, GameEventType.EVENT_EXPERIENCE);
        C_TABLE.put(PlayerRedraw.PR_STATS, GameEventType.EVENT_STATS);
        C_TABLE.put(PlayerRedraw.PR_ARMOR, GameEventType.EVENT_AC);
        C_TABLE.put(PlayerRedraw.PR_HP, GameEventType.EVENT_HP);
        C_TABLE.put(PlayerRedraw.PR_MANA, GameEventType.EVENT_MANA);
        C_TABLE.put(PlayerRedraw.PR_GOLD, GameEventType.EVENT_GOLD);
        C_TABLE.put(PlayerRedraw.PR_HEALTH, GameEventType.EVENT_MONSTERHEALTH);
        C_TABLE.put(PlayerRedraw.PR_DEPTH, GameEventType.EVENT_DUNGEONLEVEL);
        C_TABLE.put(PlayerRedraw.PR_SPEED, GameEventType.EVENT_PLAYERSPEED);
        C_TABLE.put(PlayerRedraw.PR_STATE, GameEventType.EVENT_STATE);
        C_TABLE.put(PlayerRedraw.PR_STATUS, GameEventType.EVENT_STATUS);
        C_TABLE.put(PlayerRedraw.PR_STUDY, GameEventType.EVENT_STUDYSTATUS);
        C_TABLE.put(PlayerRedraw.PR_DTRAP, GameEventType.EVENT_DETECTIONSTATUS);
        C_TABLE.put(PlayerRedraw.PR_FEELING, GameEventType.EVENT_FEELING);
        C_TABLE.put(PlayerRedraw.PR_LIGHT, GameEventType.EVENT_LIGHT);
        C_TABLE.put(PlayerRedraw.PR_INVEN, GameEventType.EVENT_INVENTORY);
        C_TABLE.put(PlayerRedraw.PR_EQUIP, GameEventType.EVENT_EQUIPMENT);
        C_TABLE.put(PlayerRedraw.PR_MONLIST, GameEventType.EVENT_MONSTERLIST);
        C_TABLE.put(PlayerRedraw.PR_ITEMLIST, GameEventType.EVENT_ITEMLIST);
        C_TABLE.put(PlayerRedraw.PR_MONSTER, GameEventType.EVENT_MONSTERTARGET);
        C_TABLE.put(PlayerRedraw.PR_OBJECT, GameEventType.EVENT_OBJECTTARGET);
        C_TABLE.put(PlayerRedraw.PR_MESSAGE, GameEventType.EVENT_MESSAGE);
    }

    /**
     * The player under test.
     */
    private Player player;

    /**
     * The bus installed for the test, capturing every event signalled.
     */
    private CapturingBus bus;

    /**
     * The bus that was installed before the test, put back afterwards.
     */
    private EventsHandler realBus;

    /**
     * Whether a character was generated before the test, put back afterwards.
     */
    private boolean realCharacterGenerated;

    /**
     * Writes {@link GameState}'s private {@code characterGenerated} field directly, since
     * {@link GameState} exposes no setter for it.
     *
     * @param value the value to force the field to
     * @throws ReflectiveOperationException if the field cannot be reached
     */
    private static void setCharacterGenerated(boolean value) throws ReflectiveOperationException {
        Field field = GameState.class.getDeclaredField("characterGenerated");
        field.setAccessible(true);
        field.set(null, value);
    }

    /**
     * A generated character, a visible map and a capturing bus - the ordinary mid-game conditions
     * under which every clause is reachable.
     *
     * <p>A race and class are installed too, real ones in C's own model - a player always has both
     * from the moment of birth ({@code player-birth.c}) - and load-bearing here since the
     * {@code PR_MISC}/{@code PR_TITLE} arms read {@code player.getRace()}/{@code getPlayerClass()}
     * directly; a bare {@code new Player()} would NPE the moment either flag is raised. A wiped
     * state and known state are installed too, for the same reason: C's {@code state}/
     * {@code known_state} are always valid by the time {@code redraw_stuff} can run, since it is
     * {@code update_bonuses} ({@code player-calcs.c}) that both fills them and raises
     * {@code PR_STATS}/{@code PR_ARMOR}, and the port's {@link PlayerCalcs#updateBonuses} does the
     * same (its null-guard before ever touching either) - but this test raises those flags
     * directly, bypassing that guard, so it must supply what the real path would already have set.
     * {@link PlayerState#wipe()} is what populates the per-stat maps {@code getStatUse}/etc. read;
     * a bare {@code new PlayerState()} leaves them empty and would NPE on unboxing just as readily.
     */
    @BeforeEach
    void newPlayer() throws ReflectiveOperationException {
        player = new Player();
        player.setRace(SeededPlayerRegistry.plainRace(SeededPlayerRegistry.humanoidBody()));
        player.setClass(CalcBonusesFixture.plainClass());
        PlayerState state = new PlayerState();
        state.wipe();
        player.setState(state);
        PlayerState knownState = new PlayerState();
        knownState.wipe();
        player.setKnownState(knownState);

        bus = new CapturingBus();
        realBus = GameEngine.getEventsBusHandler();
        GameEngine.setEventsBusHandler(bus);

        realCharacterGenerated = GameState.getCharacterGenerated();
        setCharacterGenerated(true);
        GameInputHolder.resetInstance();
    }

    /**
     * Puts the globals back, so nothing here decides another class's outcome.
     *
     * @throws ReflectiveOperationException if the field cannot be reached
     */
    @AfterEach
    void restoreGlobals() throws ReflectiveOperationException {
        GameEngine.setEventsBusHandler(realBus);
        setCharacterGenerated(realCharacterGenerated);
        GameInputHolder.resetInstance();
    }

    /**
     * Raises the given redraw flags on the player's upkeep.
     *
     * @param flags the flags to raise
     */
    private void raise(PlayerRedraw... flags) {
        for (PlayerRedraw flag : flags) {
            player.getPlayerUpkeep().setRedrawFlagsOn(flag);
        }
    }

    /**
     * @return the flags left raised on the upkeep
     */
    private Flag<PlayerRedraw> pending() {
        return player.getPlayerUpkeep().getRedrawFlags();
    }

    /**
     * Sets one of the upkeep's counters, neither of which has a setter.
     *
     * @param name  the field to set, {@code restingCounter} or {@code runningCounter}
     * @param value the value to set it to
     * @throws ReflectiveOperationException if the field cannot be reached
     */
    private void setCounter(String name, int value) throws ReflectiveOperationException {
        Field field = PlayerUpkeep.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(player.getPlayerUpkeep(), value);
    }

    /**
     * Captures the events signalled during the test, with the data each carried.
     *
     * @author Rowan Crowther
     */
    private static class CapturingBus implements EventsHandler {

        /**
         * Every event type signalled since the bus was installed, in order.
         */
        private final List<GameEventType> events = new ArrayList<>();

        /**
         * The data carried by each of those events, positionally.
         */
        private final List<GameEventData> data = new ArrayList<>();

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
            data.add(eventData);
        }
    }

    /**
     * A hidden map, as when a menu or the character sheet is covering it.
     *
     * @author Rowan Crowther
     */
    private static final class HiddenMapInput extends DefaultGameInput {

        @Override
        public boolean mapIsVisible() {
            return false;
        }
    }

    /**
     * The events sent for the raised flags, and the flags cleared afterwards.
     */
    @Nested
    @DisplayName("signalling")
    class Signalling {

        /**
         * With nothing stale the method returns at C's leading {@code if (!redraw) return;} and the
         * bus is never touched.
         */
        @Test
        @DisplayName("nothing stale means nothing signalled")
        void noFlagsMeansNoEvents() {
            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.isEmpty(), "no event was signalled");
        }

        /**
         * The ordinary path: one event per raised flag, taken from C's table, then the closing
         * {@code EVENT_END}.
         */
        @Test
        @DisplayName("each raised flag signals its C event, then EVENT_END")
        void raisedFlagsSignalTheirEvents() {
            raise(PlayerRedraw.PR_HP, PlayerRedraw.PR_GOLD, PlayerRedraw.PR_DEPTH);

            PlayerCalcs.redrawStuff(player);

            assertEquals(Set.of(GameEventType.EVENT_HP, GameEventType.EVENT_GOLD,
                            GameEventType.EVENT_DUNGEONLEVEL, GameEventType.EVENT_END),
                    new LinkedHashSet<>(bus.events));
            assertEquals(5, bus.events.size(),
                    "no event was signalled twice, except PR_HP's second dispatch of its own "
                            + "single EVENT_HP (the hit-point warning option after the pair)");
            assertEquals(GameEventType.EVENT_END, bus.events.get(bus.events.size() - 1),
                    "EVENT_END closes the batch");
        }

        /**
         * Every flag at once, checked against the transcribed C table so that a flag wired to the
         * wrong event is caught. {@code PR_MAP} is the extra one the table omits, and
         * {@code EVENT_PLAYER_NAME} is a second, port-only signal {@code PR_MISC} sends alongside
         * {@code EVENT_RACE_CLASS} - see that constant's own Javadoc for why C's table has no
         * equivalent entry for it. {@code PR_EXP} dispatches twice as well, but under its own
         * single event type rather than a second one - a (current, maximum) pair and a lone
         * display figure cannot share one payload shape, so
         * {@code eventSignalLongStat}/{@code eventSignalLong} each fire once under
         * {@code EVENT_EXPERIENCE} (see {@code RedrawRouter.setExperience}'s Javadoc) - one raw
         * dispatch beyond its one distinct event type. {@code PR_STATS} dispatches five times under
         * its own single {@code EVENT_STATS} - one {@code eventSignalFullStat} per stat, since C's
         * single {@code event_signal(EVENT_STATS)} fans out to five listeners on the UI side, and
         * message-passing has no fan-out to reuse (see {@code PlayerCalcs.redrawStuff}'s
         * {@code PR_STATS} clause Javadoc) - four raw dispatches beyond its one distinct event type.
         * {@code PR_HP} dispatches twice under {@code EVENT_HP} (the hit-point pair, then the
         * warning option C's {@code player_hp_attr} reads) and {@code PR_MANA} three times under
         * {@code EVENT_MANA} (the pair, the first-spell level, and whether the class has any
         * spells at all, which {@code prt_sp} reads) - one and two raw dispatches beyond their
         * single event types.
         * So the raw dispatch count is eight higher than the set of distinct event types: one from
         * {@code PR_EXP}, four from {@code PR_STATS}, one from {@code PR_HP}, two from
         * {@code PR_MANA}.
         */
        @Test
        @DisplayName("every flag maps to the event C's table gives it")
        void everyFlagMapsToItsCEvent() {
            for (PlayerRedraw flag : PlayerRedraw.values()) {
                raise(flag);
            }

            PlayerCalcs.redrawStuff(player);

            Set<GameEventType> expected = new LinkedHashSet<>(C_TABLE.values());
            expected.add(GameEventType.EVENT_MAP);
            expected.add(GameEventType.EVENT_PLAYER_NAME);
            expected.add(GameEventType.EVENT_END);

            assertEquals(expected, new LinkedHashSet<>(bus.events));
            assertEquals(expected.size() + 8, bus.events.size(),
                    "no event was signalled twice, except PR_MISC's second distinct event "
                            + "(EVENT_PLAYER_NAME alongside EVENT_RACE_CLASS), PR_EXP's second "
                            + "dispatch of its own single EVENT_EXPERIENCE, PR_STATS' five "
                            + "dispatches of its own single EVENT_STATS (one per stat), PR_HP's "
                            + "second EVENT_HP and PR_MANA's second and third EVENT_MANA");
        }

        /**
         * C signals the map after the table loop and {@code EVENT_END} after everything; that much
         * of the order is honoured, and is what this checks.
         */
        @Test
        @DisplayName("the map comes after the other events, and EVENT_END last")
        void mapThenEnd() {
            raise(PlayerRedraw.PR_MAP, PlayerRedraw.PR_HP, PlayerRedraw.PR_MESSAGE,
                    PlayerRedraw.PR_MONLIST);

            PlayerCalcs.redrawStuff(player);

            int map = bus.events.indexOf(GameEventType.EVENT_MAP);
            assertEquals(bus.events.size() - 2, map, "the map is the last event before EVENT_END");
            assertEquals(GameEventType.EVENT_END, bus.events.get(bus.events.size() - 1));
        }

        /**
         * The map event is the one carrying data: C's {@code event_signal_point(EVENT_MAP, -1, -1)},
         * its sentinel for "the whole map" rather than one grid.
         */
        @Test
        @DisplayName("the map event carries C's whole-map sentinel")
        void mapCarriesWholeMapSentinel() {
            raise(PlayerRedraw.PR_MAP);

            PlayerCalcs.redrawStuff(player);

            int map = bus.events.indexOf(GameEventType.EVENT_MAP);
            assertEquals(new EventDataGrid(-1, -1), bus.data.get(map));
        }

        /**
         * {@code PR_HP} is special-cased to carry the player's current and maximum hit points -
         * the port's substitute for C's {@code prt_hp} reading {@code p->chp}/{@code p->mhp} off
         * the shared player global, which the far side of the boundary has no access to. Chosen to
         * be distinct and non-symmetric, so a swap of the two arguments cannot pass by accident.
         */
        @Test
        @DisplayName("the HP event carries the player's current and maximum hit points")
        void hpCarriesCurrentAndMaxHitPoints() {
            player.setPlayerMaxHP(30);
            player.setCurrentHP(17);
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            int hp = bus.events.indexOf(GameEventType.EVENT_HP);
            assertEquals(new EventDataStat(17, 30), bus.data.get(hp));
        }

        /**
         * {@code PR_MANA}'s first payload is the player's current and maximum spell points, which
         * C's {@code prt_sp} ({@code [C] ui-display.c}) reads as {@code player->csp} and
         * {@code player->msp}. The two differ, so a swap of the arguments cannot pass by accident.
         *
         * <p>Function manaCarriesCurrentAndMaxSpellPoints coded on 261227, commented in full on
         * 261227.
         */
        @Test
        @DisplayName("the mana event carries the player's current and maximum spell points")
        void manaCarriesCurrentAndMaxSpellPoints() throws ReflectiveOperationException {
            Field magic = PlayerClass.class.getDeclaredField("magic");
            magic.setAccessible(true);
            magic.set(player.getPlayerClass(), new ClassMagic(5, 300, List.of()));
            player.setMaxSP(20);
            player.setCurSp(4);
            raise(PlayerRedraw.PR_MANA);

            PlayerCalcs.redrawStuff(player);

            int mana = bus.events.indexOf(GameEventType.EVENT_MANA);
            assertEquals(new EventDataStat(4, 20), bus.data.get(mana));
        }

        /**
         * {@code PR_LEV} is special-cased to carry the player's current and maximum character
         * level - the port's substitute for C's {@code prt_level} reading
         * {@code p->lev}/{@code p->max_lev} off the shared player global. Chosen distinct and
         * non-symmetric, so a swap of the two arguments cannot pass by accident.
         */
        @Test
        @DisplayName("the level event carries the player's current and maximum level")
        void levelCarriesCurrentAndMaxLevel() throws ReflectiveOperationException {
            Field level = Player.class.getDeclaredField("level");
            level.setAccessible(true);
            level.set(player, 9);
            player.setMaxLevel(12);
            raise(PlayerRedraw.PR_LEV);

            PlayerCalcs.redrawStuff(player);

            int lev = bus.events.indexOf(GameEventType.EVENT_PLAYERLEVEL);
            assertEquals(new EventDataStat(9, 12), bus.data.get(lev));
        }

        /**
         * {@code PR_STATS} is special-cased to send one payload per stat - the port's substitute for
         * C's {@code prt_stat} ({@code [C] ui-display.c}) reading {@code player->stat_cur},
         * {@code player->stat_max} and {@code player->state.stat_use} at the index it is given. The
         * indices are C's, from {@code list-stats.h}: STR 0, INT 1, WIS 2, DEX 3, CON 4. All fifteen
         * values differ, so neither a swap of two values nor one of two stats can pass by accident.
         *
         * <p>Function statsCarryIndexCurrentMaxAndUseForEachStat coded on 261226, commented in full
         * on 261226.
         */
        @Test
        @DisplayName("the stats events carry each stat's index, current, maximum and displayed value")
        void statsCarryIndexCurrentMaxAndUseForEachStat() {
            List<Stats> cOrder = List.of(Stats.STAT_STR, Stats.STAT_INT, Stats.STAT_WIS,
                    Stats.STAT_DEX, Stats.STAT_CON);
            for (int i = 0; i < cOrder.size(); i++) {
                player.setCurrStatValue(cOrder.get(i), 20 + i);
                player.setStatMax(cOrder.get(i), 30 + i);
                player.getPlayerState().setStatUse(cOrder.get(i), 40 + i);
            }
            raise(PlayerRedraw.PR_STATS);

            PlayerCalcs.redrawStuff(player);

            List<GameEventData> sent = new ArrayList<>();
            for (int i = 0; i < bus.events.size(); i++) {
                if (bus.events.get(i) == GameEventType.EVENT_STATS) sent.add(bus.data.get(i));
            }
            assertEquals(List.of(
                    new EventDataFullStat(0, 20, 30, 40),
                    new EventDataFullStat(1, 21, 31, 41),
                    new EventDataFullStat(2, 22, 32, 42),
                    new EventDataFullStat(3, 23, 33, 43),
                    new EventDataFullStat(4, 24, 34, 44)), sent);
        }

        /**
         * Picks out the single-number payloads sent under one event, in the order sent.
         *
         * <p>Function intsSentUnder coded on 261226, commented in full on 261226.
         *
         * @param eventType the event to look under
         * @return every {@link EventDataInt} that event carried
         */
        private List<GameEventData> intsSentUnder(GameEventType eventType) {
            List<GameEventData> sent = new ArrayList<>();
            for (int i = 0; i < bus.events.size(); i++) {
                if (bus.events.get(i) == eventType && bus.data.get(i) instanceof EventDataInt) {
                    sent.add(bus.data.get(i));
                }
            }
            return sent;
        }

        /**
         * Picks out every payload sent under one event, whatever its shape, in the order sent.
         *
         * <p>Function payloadsSentUnder coded on 261227, commented in full on 261227.
         *
         * @param eventType the event to look under
         * @return every payload that event carried
         */
        private List<GameEventData> payloadsSentUnder(GameEventType eventType) {
            List<GameEventData> sent = new ArrayList<>();
            for (int i = 0; i < bus.events.size(); i++) {
                if (bus.events.get(i) == eventType) {
                    sent.add(bus.data.get(i));
                }
            }
            return sent;
        }

        /**
         * Picks out the health-bar payloads sent since the bus was last cleared, in the order sent.
         *
         * <p>Function healthPayloadsSent coded on 261227, commented in full on 261227.
         *
         * @return the data every {@code EVENT_MONSTERHEALTH} carried
         */
        private List<GameEventData> healthPayloadsSent() {
            List<GameEventData> sent = new ArrayList<>();
            for (int i = 0; i < bus.events.size(); i++) {
                if (bus.events.get(i) == GameEventType.EVENT_MONSTERHEALTH) sent.add(bus.data.get(i));
            }
            return sent;
        }

        /**
         * {@code PR_HEALTH} sends one payload holding what C's {@code prt_health_aux} and
         * {@code monster_health_attr} ({@code [C] ui-display.c}) read from
         * {@code player->upkeep->health_who}: {@code mon->hp}, {@code mon->maxhp},
         * {@code monster_is_visible(mon)} and the seven {@code mon->m_timed[]} effects, plus
         * {@code player->timed[TMD_IMAGE]}. Each effect is set on its own, so one read into another's
         * place is caught, and each is tried with the monster seen and unseen and with the player
         * hallucinating and not.
         *
         * <p>Function healthCarriesEachEffectOfTheTrackedMonster coded on 261227, commented in full
         * on 261227.
         */
        @Test
        @DisplayName("the health event carries the tracked monster's hit points, visibility and effects")
        void healthCarriesEachEffectOfTheTrackedMonster() {
            List<MonTimed> effects = List.of(MonTimed.MON_TMD_FEAR, MonTimed.MON_TMD_DISEN,
                    MonTimed.MON_TMD_COMMAND, MonTimed.MON_TMD_CONF, MonTimed.MON_TMD_STUN,
                    MonTimed.MON_TMD_SLEEP, MonTimed.MON_TMD_HOLD);
            for (boolean visible : new boolean[]{true, false}) {
                for (boolean image : new boolean[]{true, false}) {
                    for (MonTimed effect : effects) {
                        Flag<MonsterFlag> flags = new Flag<>(MonsterFlag.class);
                        if (visible) flags.on(MonsterFlag.MFLAG_VISIBLE);
                        Monster monster = new Monster(null, null, null, 7, 20, Map.of(effect, 5), 0, 0, 0,
                                flags, null, null, null, null, null, null, 0, 0);
                        player.putTimed(TimedEffect.TMD_IMAGE, image ? 5 : 0);
                        player.getPlayerUpkeep().setHealthWho(monster);
                        raise(PlayerRedraw.PR_HEALTH);
                        bus.events.clear();
                        bus.data.clear();

                        PlayerCalcs.redrawStuff(player);

                        assertEquals(List.of(new EventDataMonsterInfo(7, 20, true, visible,
                                        effect == MonTimed.MON_TMD_FEAR,
                                        effect == MonTimed.MON_TMD_DISEN,
                                        effect == MonTimed.MON_TMD_COMMAND,
                                        effect == MonTimed.MON_TMD_CONF,
                                        effect == MonTimed.MON_TMD_STUN,
                                        effect == MonTimed.MON_TMD_SLEEP,
                                        effect == MonTimed.MON_TMD_HOLD,
                                        image)), healthPayloadsSent(),
                                effect + ", visible " + visible + ", hallucinating " + image);
                    }
                }
            }
        }

        /**
         * With no monster tracked, C's {@code health_who} is {@code NULL} and both functions stop
         * before reading anything else, so the monster's values are sent as {@code 0} and
         * {@code false}. The player's hallucination does not depend on a monster, so it is still
         * sent as it stands.
         *
         * <p>Function healthWithNoMonsterCarriesOnlyTheHallucination coded on 261227, commented in
         * full on 261227.
         */
        @Test
        @DisplayName("with no monster tracked the health event carries only the hallucination")
        void healthWithNoMonsterCarriesOnlyTheHallucination() {
            for (boolean image : new boolean[]{true, false}) {
                player.putTimed(TimedEffect.TMD_IMAGE, image ? 5 : 0);
                raise(PlayerRedraw.PR_HEALTH);
                bus.events.clear();
                bus.data.clear();

                PlayerCalcs.redrawStuff(player);

                assertEquals(List.of(new EventDataMonsterInfo(0, 0, false, false,
                                false, false, false, false, false, false, false, image)),
                        healthPayloadsSent(), "hallucinating " + image);
            }
        }

        /**
         * {@code PR_ARMOR} sends {@code player->known_state.ac} and {@code player->known_state.to_a}
         * apart, because C prints their sum in the sidebar ({@code prt_ac}, {@code [C] ui-display.c})
         * and the two side by side on the character sheet ({@code get_panel_combat},
         * {@code [C] ui-player.c}). They differ, so a swap is caught, and the real state holds other
         * numbers, so reading {@code player->state} instead is caught too.
         *
         * <p>Function armourCarriesKnownBaseAndBonus coded on 261226, commented in full on 261226,
         * updated on 261227 when the two figures were sent apart.
         */
        @Test
        @DisplayName("the armour event carries the known base armour and the known bonus")
        void armourCarriesKnownBaseAndBonus() {
            player.getKnownState().setBaseAc(12);
            player.getKnownState().toAcAdd(5);
            player.getPlayerState().setBaseAc(40);
            player.getPlayerState().toAcAdd(9);
            raise(PlayerRedraw.PR_ARMOR);

            PlayerCalcs.redrawStuff(player);

            assertEquals(List.of(new EventDataStat(12, 5)), payloadsSentUnder(GameEventType.EVENT_AC));
        }

        /**
         * {@code PR_HP}'s second payload is the warning option C's {@code player_hp_attr}
         * ({@code [C] player.c}) reads, {@code p->opts.hitpoint_warn}. It is set to 7 because C's
         * default is 3, which a constant would match.
         *
         * <p>Function hpCarriesTheWarningOption coded on 261226, commented in full on 261226.
         */
        @Test
        @DisplayName("the HP event also carries the hit-point warning option")
        void hpCarriesTheWarningOption() throws ReflectiveOperationException {
            Field warn = PlayerOptions.class.getDeclaredField("hitpointWarn");
            warn.setAccessible(true);
            warn.set(player.getPlayerOptions(), 7);
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertEquals(List.of(new EventDataInt(7)), intsSentUnder(GameEventType.EVENT_HP));
        }

        /**
         * {@code PR_MANA}'s single number is the first-spell level C's {@code prt_sp}
         * ({@code [C] ui-display.c}) compares the player's level with,
         * {@code player->class->magic.spell_first}. The armour allowance beside it in the
         * constructor differs, so reading the wrong one is caught.
         *
         * <p>Function manaCarriesTheFirstSpellLevel coded on 261226, commented in full on 261226.
         */
        @Test
        @DisplayName("the mana event carries the level of the class's first spell")
        void manaCarriesTheFirstSpellLevel() throws ReflectiveOperationException {
            Field magic = PlayerClass.class.getDeclaredField("magic");
            magic.setAccessible(true);
            magic.set(player.getPlayerClass(), new ClassMagic(5, 300, List.of()));
            raise(PlayerRedraw.PR_MANA);

            PlayerCalcs.redrawStuff(player);

            assertEquals(List.of(new EventDataInt(5)), intsSentUnder(GameEventType.EVENT_MANA));
        }

        /**
         * {@code PR_DEPTH} sends the level C's {@code fmt_depth} ({@code [C] ui-display.c}) reads,
         * {@code player->depth}, and not the feet: C multiplies by 50 only while drawing. The field
         * is written directly because {@link Player#setDepth} also updates a cache shared between
         * tests.
         *
         * <p>Function depthCarriesTheLevelNotTheFeet coded on 261226, commented in full on 261226.
         */
        @Test
        @DisplayName("the depth event carries the dungeon level, not the depth in feet")
        void depthCarriesTheLevelNotTheFeet() throws ReflectiveOperationException {
            Field depth = Player.class.getDeclaredField("depth");
            depth.setAccessible(true);
            depth.set(player, 6);
            raise(PlayerRedraw.PR_DEPTH);

            PlayerCalcs.redrawStuff(player);

            assertEquals(List.of(new EventDataInt(6)), intsSentUnder(GameEventType.EVENT_DUNGEONLEVEL));
        }

        /**
         * {@code PR_SPEED} sends what C's {@code prt_speed_aux} ({@code [C] ui-display.c}) reads
         * off the player: {@code player->state.speed}, raw rather than as an offset from 110, and
         * {@code OPT(player, effective_speed)}. The known state's speed differs, so reading the
         * wrong state is caught. The option set is written directly because {@link PlayerOptions}
         * has no setter for a single option.
         *
         * <p>Function speedCarriesTheRawSpeedAndTheOption coded on 261227, commented in full on
         * 261227.
         */
        @Test
        @DisplayName("the speed event carries the raw speed and the effective-speed option")
        void speedCarriesTheRawSpeedAndTheOption() throws ReflectiveOperationException {
            Field options = PlayerOptions.class.getDeclaredField("options");
            options.setAccessible(true);
            @SuppressWarnings("unchecked")
            Flag<PlayerOptionEnum> flags = (Flag<PlayerOptionEnum>) options.get(player.getPlayerOptions());
            player.getPlayerState().setSpeed(120);
            player.getKnownState().setSpeed(105);

            for (boolean effective : new boolean[]{false, true}) {
                if (effective) flags.on(PlayerOptionEnum.OP_effective_speed);
                else flags.off(PlayerOptionEnum.OP_effective_speed);
                bus.events.clear();
                bus.data.clear();
                raise(PlayerRedraw.PR_SPEED);

                PlayerCalcs.redrawStuff(player);

                int speed = bus.events.indexOf(GameEventType.EVENT_PLAYERSPEED);
                assertEquals(new EventDataPlayerSpeed(120, effective), bus.data.get(speed));
            }
        }

        /**
         * {@code PR_GOLD} sends the number C's {@code prt_gold} ({@code [C] ui-display.c}) prints,
         * {@code player->au}. The birth gold beside it differs, so reading the wrong one is caught.
         *
         * <p>Function goldCarriesTheCurrentGold coded on 261226, commented in full on 261226.
         */
        @Test
        @DisplayName("the gold event carries the player's current gold")
        void goldCarriesTheCurrentGold() {
            player.setAU(1234L);
            player.setAUBirth(600L);
            raise(PlayerRedraw.PR_GOLD);

            PlayerCalcs.redrawStuff(player);

            int gold = bus.events.indexOf(GameEventType.EVENT_GOLD);
            assertEquals(new EventDataLong(1234L), bus.data.get(gold));
        }

        /**
         * Raises {@code PR_EXP} for a player with the given level and experience and returns
         * everything {@code EVENT_EXPERIENCE} carried. The experience factor is 117, and only the
         * level-9 entry of C's {@code player_exp} ({@code [C] player.c}) is loaded, 380 at index 8,
         * so reading a neighbouring entry gives a different answer. The table is put back afterwards.
         *
         * <p>Function experienceSentAt coded on 261226, commented in full on 261226.
         *
         * @param level  the player's level
         * @param exp    the player's current experience
         * @param maxExp the player's highest experience
         * @return the payloads sent under {@code EVENT_EXPERIENCE}, in the order sent
         * @throws ReflectiveOperationException if the level field cannot be reached
         */
        private List<GameEventData> experienceSentAt(int level, long exp, long maxExp)
                throws ReflectiveOperationException {
            Map<Integer, Long> savedTable = new HashMap<>(PlayerRegistry.playerExperience);
            try {
                PlayerRegistry.playerExperience.clear();
                PlayerRegistry.playerExperience.put(8, 380L);
                Field levelField = Player.class.getDeclaredField("level");
                levelField.setAccessible(true);
                levelField.set(player, level);
                player.setExpFact(117);
                player.setExp(exp);
                player.setMaxExp(maxExp);
                raise(PlayerRedraw.PR_EXP);

                PlayerCalcs.redrawStuff(player);
            } finally {
                PlayerRegistry.playerExperience.clear();
                PlayerRegistry.playerExperience.putAll(savedTable);
            }

            List<GameEventData> sent = new ArrayList<>();
            for (int i = 0; i < bus.events.size(); i++) {
                if (bus.events.get(i) == GameEventType.EVENT_EXPERIENCE) sent.add(bus.data.get(i));
            }
            return sent;
        }

        /**
         * Below level fifty C's {@code prt_exp} ({@code [C] ui-display.c}) prints
         * {@code player_exp[lev - 1] * expfact / 100 - exp}. At level 9 that is
         * {@code 380 * 117 / 100 = 444}, the division dropping the remainder, less 300, so 144. The
         * (current, maximum) pair goes first.
         *
         * <p>Function experienceBelowLevelFiftyIsTheAmountStillNeeded coded on 261226, commented in
         * full on 261226.
         */
        @Test
        @DisplayName("below level fifty the experience event carries the amount still needed")
        void experienceBelowLevelFiftyIsTheAmountStillNeeded() throws ReflectiveOperationException {
            assertEquals(List.of(new EventDataLongStat(300L, 350L), new EventDataLong(144L)),
                    experienceSentAt(9, 300L, 350L));
        }

        /**
         * At level fifty C's {@code prt_exp} ({@code [C] ui-display.c}) skips the calculation and
         * prints {@code player->exp} itself. The maximum differs, so sending that instead is caught.
         *
         * <p>Function experienceAtLevelFiftyIsTheCurrentTotal coded on 261226, commented in full on
         * 261226.
         */
        @Test
        @DisplayName("at level fifty the experience event carries the current total")
        void experienceAtLevelFiftyIsTheCurrentTotal() throws ReflectiveOperationException {
            assertEquals(List.of(new EventDataLongStat(6_000_000L, 6_500_000L), new EventDataLong(6_000_000L)),
                    experienceSentAt(50, 6_000_000L, 6_500_000L));
        }

        /**
         * {@code PR_EQUIP} is special-cased to carry one {@link AngbandDisplayCharacter} per
         * equipment slot - the port's substitute for C's {@code prt_equippy} reading
         * {@code player->body} directly off the shared global and calling
         * {@code object_attr}/{@code object_char} on each slot's object itself. An occupied slot
         * carries its item's glyph/colour ({@link ItemObject#getItemObjectADC()}); an empty slot
         * carries a blank white space, matching C's {@code obj ? ... : (L' ', COLOUR_WHITE)}
         * fallback.
         */
        @Test
        @DisplayName("the equipment event carries one glyph per slot, blank for an empty one")
        void equipCarriesOneGlyphPerSlotBlankForEmpty() throws ReflectiveOperationException {
            ObjectKind kind = new ObjectKind();
            Field tValueField = ObjectKind.class.getDeclaredField("tValue");
            tValueField.setAccessible(true);
            tValueField.set(kind, TValue.TV_SWORD);
            Field characterField = ObjectKind.class.getDeclaredField("character");
            characterField.setAccessible(true);
            characterField.set(kind, new AngbandDisplayCharacter('|', ColourEnum.COLOUR_WHITE));

            ItemObject sword = new ItemObject();
            Field kindField = ItemObject.class.getDeclaredField("kind");
            kindField.setAccessible(true);
            kindField.set(sword, kind);

            Field itemField = EquipSlot.class.getDeclaredField("item");
            itemField.setAccessible(true);
            itemField.set(player.getPlayerBody().getSlot(0), sword);

            raise(PlayerRedraw.PR_EQUIP);

            PlayerCalcs.redrawStuff(player);

            int equip = bus.events.indexOf(GameEventType.EVENT_EQUIPMENT);
            EventDataColourString payload = (EventDataColourString) bus.data.get(equip);
            assertEquals('|', payload.string()[0].getNarrowCharacter(),
                    "the occupied slot carries the item's glyph");
            assertEquals(' ', payload.string()[1].getNarrowCharacter(), "an empty slot is blank");
            assertEquals(ColourEnum.COLOUR_WHITE, payload.string()[1].getAttributeColour());
        }

        /**
         * {@code PR_TITLE} must not throw when the player has no shape - the ordinary state today,
         * since nothing has ported the shapechange effect yet (see {@link Player#getShape}'s own
         * Javadoc). The guard sends an empty string for the shape name rather than letting
         * {@code getShape().getName()} NPE.
         */
        @Test
        @DisplayName("the title event does not NPE and sends an empty shape name when the player has no shape")
        void titleArmDoesNotNpeWithNoShape() {
            raise(PlayerRedraw.PR_TITLE);

            PlayerCalcs.redrawStuff(player);

            int title = bus.events.indexOf(GameEventType.EVENT_PLAYERTITLE);
            EventDataStrings payload = (EventDataStrings) bus.data.get(title);
            assertEquals("", payload.strings()[3], "no shape means an empty shape name, not an NPE");
        }

        /**
         * Once a shape is set, {@code PR_TITLE} carries its real name as the fourth string -
         * the port's substitute for C's {@code prt_title}/{@code fmt_title} reading
         * {@code player->shape->name} off the shared global.
         */
        @Test
        @DisplayName("the title event carries the real shape name once one is set")
        void titleArmCarriesTheRealShapeName() {
            player.setShape(new PlayerShape("bat", 0, 0, 0, Map.of(),
                    new Flag<>(ObjectFlag.class), new Flag<>(PlayerFlag.class),
                    Map.of(), Map.of(), List.of(), 1, List.of()));
            raise(PlayerRedraw.PR_TITLE);

            PlayerCalcs.redrawStuff(player);

            int title = bus.events.indexOf(GameEventType.EVENT_PLAYERTITLE);
            EventDataStrings payload = (EventDataStrings) bus.data.get(title);
            assertEquals("bat", payload.strings()[3]);
        }

        /**
         * {@code PR_TITLE} carries the title, the wizard flag, the winner flag and the shape name, in
         * that order. They are what C's {@code fmt_title} ({@code ui-display.c}) reads, and the title is
         * the one at {@code (lev - 1) / 5}, so level 6 takes the second. The two flags differ, so
         * swapping them would fail.
         *
         * <p>Function titleArmCarriesAllFourStringsInOrder coded on 261227, commented in full on 261227.
         *
         * @throws ReflectiveOperationException if the wizard flag, which has no setter, cannot be reached
         */
        @Test
        @DisplayName("the title event carries title, wizard, winner and shape name, in that order")
        void titleArmCarriesAllFourStringsInOrder() throws ReflectiveOperationException {
            player.setClass(new PlayerClass("Rogue", List.of("Vagabond", "Cutpurse"), Map.of(), Map.of(),
                    Map.of(), 0, 0, new Flag<>(ObjectFlag.class), new Flag<>(PlayerFlag.class),
                    5, 30, 5, List.of(), ClassMagic.NONE));
            player.setLevel(6);
            player.setShape(new PlayerShape("bat", 0, 0, 0, Map.of(),
                    new Flag<>(ObjectFlag.class), new Flag<>(PlayerFlag.class),
                    Map.of(), Map.of(), List.of(), 1, List.of()));
            Field wizard = Player.class.getDeclaredField("isWizard");
            wizard.setAccessible(true);
            wizard.set(player, true);
            raise(PlayerRedraw.PR_TITLE);

            PlayerCalcs.redrawStuff(player);

            int title = bus.events.indexOf(GameEventType.EVENT_PLAYERTITLE);
            EventDataStrings payload = (EventDataStrings) bus.data.get(title);
            assertArrayEquals(new String[]{"Cutpurse", "true", "false", "bat"}, payload.strings());
        }

        /**
         * {@code PR_MISC} carries the race name, the class name and whether the player is shapechanged,
         * in that order. C's {@code prt_race} draws the first and {@code prt_class} the second
         * ({@code ui-display.c}), and both draw a blank when {@code player_is_shapechanged} is true.
         *
         * <p>Function raceClassArmCarriesRaceClassAndShapechangedInOrder coded on 261227, commented in
         * full on 261227.
         */
        @Test
        @DisplayName("the race and class event carries race, class and shapechanged, in that order")
        void raceClassArmCarriesRaceClassAndShapechangedInOrder() {
            player.setShape(new PlayerShape("bat", 0, 0, 0, Map.of(),
                    new Flag<>(ObjectFlag.class), new Flag<>(PlayerFlag.class),
                    Map.of(), Map.of(), List.of(), 1, List.of()));
            raise(PlayerRedraw.PR_MISC);

            PlayerCalcs.redrawStuff(player);

            int raceClass = bus.events.indexOf(GameEventType.EVENT_RACE_CLASS);
            EventDataStrings payload = (EventDataStrings) bus.data.get(raceClass);
            assertArrayEquals(new String[]{"Test Race", "Test Class", "true"}, payload.strings());
        }

        /**
         * A player in their own form sends {@code "false"} as the third string, as C's
         * {@code player_is_shapechanged} ({@code player-util.c}) returns false for the shape
         * {@code normal}.
         *
         * <p>Function raceClassArmSendsFalseInNormalShape coded on 261227, commented in full on 261227.
         */
        @Test
        @DisplayName("the race and class event sends false for shapechanged in the normal shape")
        void raceClassArmSendsFalseInNormalShape() {
            player.setShape(new PlayerShape("normal", 0, 0, 0, Map.of(),
                    new Flag<>(ObjectFlag.class), new Flag<>(PlayerFlag.class),
                    Map.of(), Map.of(), List.of(), 1, List.of()));
            raise(PlayerRedraw.PR_MISC);

            PlayerCalcs.redrawStuff(player);

            int raceClass = bus.events.indexOf(GameEventType.EVENT_RACE_CLASS);
            EventDataStrings payload = (EventDataStrings) bus.data.get(raceClass);
            assertEquals("false", payload.strings()[2]);
        }

        /**
         * C clears exactly the flags it acted on ({@code p->upkeep->redraw &= ~redraw}).
         */
        @Test
        @DisplayName("the flags acted on are cleared")
        void actedFlagsAreCleared() {
            raise(PlayerRedraw.PR_HP, PlayerRedraw.PR_MAP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(pending().isEmpty(), "nothing is left pending");
        }

        /**
         * Because C clears the snapshot rather than the live field, a flag raised by a handler
         * during the pass survives it. Here the bus dirties the gold display on seeing the hit
         * points change.
         */
        @Test
        @DisplayName("a flag raised during the pass survives it")
        void flagRaisedDuringPassSurvives() {
            GameEngine.setEventsBusHandler(new CapturingBus() {
                @Override
                public void gameEventDispatch(GameEventType eventType, GameEventData eventData) {
                    super.gameEventDispatch(eventType, eventData);
                    if (eventType == GameEventType.EVENT_HP) {
                        player.getPlayerUpkeep().setRedrawFlagsOn(PlayerRedraw.PR_GOLD);
                    }
                }
            });
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(pending().has(PlayerRedraw.PR_GOLD), "the new flag is still pending");
            assertFalse(pending().has(PlayerRedraw.PR_HP), "the handled flag was cleared");
        }

        /**
         * The snapshot is the caller's own, so the pass cannot be derailed by the upkeep's set
         * changing under it - and asking twice gives two objects.
         */
        @Test
        @DisplayName("the snapshot is not the upkeep's own set")
        void snapshotIsACopy() {
            raise(PlayerRedraw.PR_HP);

            Flag<PlayerRedraw> first = pending();
            Flag<PlayerRedraw> second = pending();

            assertFalse(first == second, "each call gives its own snapshot");
            first.off(PlayerRedraw.PR_HP);
            assertTrue(pending().has(PlayerRedraw.PR_HP), "the upkeep kept its flag");
        }
    }

    /**
     * C's two early returns, and the narrowing that looks like one but is not.
     */
    @Nested
    @DisplayName("guards")
    class Guards {

        /**
         * Before the character exists C returns without signalling, leaving the work for the first
         * pass after birth.
         */
        @Test
        @DisplayName("no character means nothing signalled and nothing cleared")
        void ungeneratedCharacterDoesNothing() throws ReflectiveOperationException {
            setCharacterGenerated(false);
            raise(PlayerRedraw.PR_HP, PlayerRedraw.PR_MAP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.isEmpty(), "no event was signalled");
            assertTrue(pending().has(PlayerRedraw.PR_HP), "the flags are still pending");
            assertTrue(pending().has(PlayerRedraw.PR_MAP));
        }

        /**
         * A hidden map narrows the snapshot to C's {@code PR_SUBWINDOW}: the detachable panes still
         * refresh, everything else stays pending, and there is no {@code EVENT_END}.
         */
        @Test
        @DisplayName("a hidden map refreshes the subwindows only")
        void hiddenMapDoesSubwindowsOnly() {
            GameInputHolder.setInstance(new HiddenMapInput());
            for (PlayerRedraw flag : PlayerRedraw.values()) {
                raise(flag);
            }

            PlayerCalcs.redrawStuff(player);

            Set<GameEventType> expected = new LinkedHashSet<>();
            for (PlayerRedraw flag : C_SUBWINDOW) {
                expected.add(C_TABLE.get(flag));
            }
            assertEquals(expected, new LinkedHashSet<>(bus.events));
            assertFalse(bus.events.contains(GameEventType.EVENT_END),
                    "the batch is not closed when only subwindows were refreshed");

            for (PlayerRedraw flag : PlayerRedraw.values()) {
                assertEquals(!C_SUBWINDOW.contains(flag), pending().has(flag),
                        flag + " pending after a hidden-map pass");
            }
        }

        /**
         * With the map hidden and nothing in the subwindow group raised, the narrowed snapshot is
         * empty: the loop signals nothing, the clear removes nothing, and every flag is still
         * waiting for the map to come back.
         */
        @Test
        @DisplayName("a hidden map with no subwindow flags leaves everything pending")
        void hiddenMapWithNoSubwindowFlags() {
            GameInputHolder.setInstance(new HiddenMapInput());
            raise(PlayerRedraw.PR_HP, PlayerRedraw.PR_MAP, PlayerRedraw.PR_MESSAGE);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.isEmpty(), "no event was signalled");
            assertTrue(pending().has(PlayerRedraw.PR_HP));
            assertTrue(pending().has(PlayerRedraw.PR_MAP));
            assertTrue(pending().has(PlayerRedraw.PR_MESSAGE));
        }
    }

    /**
     * C's speed hack: while resting or running, refresh only every hundredth turn.
     */
    @Nested
    @DisplayName("the resting and running hack")
    class RestingHack {

        /**
         * Mid-rest, an ordinary flag waits: C returns while the resting counter is not a multiple
         * of a hundred.
         */
        @Test
        @DisplayName("mid-rest an ordinary flag is left pending")
        void midRestSkipsTheRedraw() throws ReflectiveOperationException {
            setCounter("restingCounter", 50);
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.isEmpty(), "no event was signalled");
            assertTrue(pending().has(PlayerRedraw.PR_HP), "the flag is still pending");
        }

        /**
         * The running counter is the other half of C's {@code ||} and skips the redraw on its own.
         */
        @Test
        @DisplayName("mid-run an ordinary flag is left pending")
        void midRunSkipsTheRedraw() throws ReflectiveOperationException {
            setCounter("runningCounter", 7);
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.isEmpty(), "no event was signalled");
            assertTrue(pending().has(PlayerRedraw.PR_HP));
        }

        /**
         * Every hundredth turn the hack lets a pass through - the boundary the {@code % 100} draws.
         */
        @Test
        @DisplayName("on the hundredth turn the redraw happens")
        void hundredthTurnRedraws() throws ReflectiveOperationException {
            setCounter("restingCounter", 100);
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.contains(GameEventType.EVENT_HP), "the redraw happened");
            assertTrue(pending().isEmpty());
        }

        /**
         * A "rest until healed" sentinel is negative, and C's {@code % 100} is negative with it, so
         * the hack fires exactly as it does mid-count. Java's remainder keeps the sign too, which is
         * what makes the two agree.
         */
        @Test
        @DisplayName("a negative rest sentinel counts as mid-rest")
        void negativeRestSentinelSkipsTheRedraw() throws ReflectiveOperationException {
            setCounter("restingCounter", -1);
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.isEmpty(), "no event was signalled");
            assertTrue(pending().has(PlayerRedraw.PR_HP));
        }

        /**
         * A pending message overrides the hack, and once through, everything else raised is
         * redrawn with it.
         */
        @Test
        @DisplayName("a pending message overrides the hack")
        void pendingMessageOverridesTheHack() throws ReflectiveOperationException {
            setCounter("restingCounter", 50);
            raise(PlayerRedraw.PR_MESSAGE, PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.contains(GameEventType.EVENT_MESSAGE));
            assertTrue(bus.events.contains(GameEventType.EVENT_HP),
                    "the other flags ride through with it");
            assertTrue(pending().isEmpty());
        }

        /**
         * A pending map redraw is the other override.
         */
        @Test
        @DisplayName("a pending map redraw overrides the hack")
        void pendingMapOverridesTheHack() throws ReflectiveOperationException {
            setCounter("runningCounter", 50);
            raise(PlayerRedraw.PR_MAP, PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.contains(GameEventType.EVENT_MAP));
            assertTrue(bus.events.contains(GameEventType.EVENT_HP));
            assertEquals(GameEventType.EVENT_END, bus.events.get(bus.events.size() - 1));
        }

        /**
         * The narrowing happens before the hack, so with the map hidden the two overrides have
         * already been masked out of the snapshot and cannot save the pass. Reversing the two steps
         * would let the subwindows refresh here, which is the divergence this pins.
         */
        @Test
        @DisplayName("a hidden map masks the overrides away before the hack is tested")
        void hiddenMapMasksTheOverridesFirst() throws ReflectiveOperationException {
            GameInputHolder.setInstance(new HiddenMapInput());
            setCounter("restingCounter", 50);
            raise(PlayerRedraw.PR_MESSAGE, PlayerRedraw.PR_MAP, PlayerRedraw.PR_MONLIST);

            PlayerCalcs.redrawStuff(player);

            assertTrue(bus.events.isEmpty(), "the hack returned before the subwindows refreshed");
            assertTrue(pending().has(PlayerRedraw.PR_MONLIST), "even the subwindow flag waits");
        }

        /**
         * Not resting and not running is the ordinary case: both counters are zero, both remainders
         * are zero, and the hack never fires.
         */
        @Test
        @DisplayName("standing still, the hack never fires")
        void standingStillAlwaysRedraws() {
            raise(PlayerRedraw.PR_HP);

            PlayerCalcs.redrawStuff(player);

            assertSame(GameEventType.EVENT_HP, bus.events.get(0));
        }
    }
}
