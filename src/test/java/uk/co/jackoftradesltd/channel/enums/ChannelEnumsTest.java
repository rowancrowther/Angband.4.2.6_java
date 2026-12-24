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

package uk.co.jackoftradesltd.channel.enums;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.utils.Flag;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the vocabularies the channel messages are written in — the enums that say what a
 * message <em>means</em>, as against the records that say what shapes it is.
 *
 * <p>Every one of these is a transcription of a list in the C source, and a transcription has one
 * interesting failure mode: something dropped, duplicated or mistyped in the middle, where nobody
 * looks. The counts and the boundary constants are pinned here so that a slip during a merge or a
 * hand-edit is caught at build time rather than by a display drawing the wrong thing much later.
 *
 * <p>The tests are deliberately about <b>structure</b>, not about naming every constant: listing
 * all 65 event types again would just be a second transcription, wrong in its own way. Counting
 * them, checking the ends, and checking for duplicates catches the realistic mistakes without
 * doubling the maintenance.
 *
 * @author Rowan Crowther
 */
class ChannelEnumsTest {

    /**
     * @param constants the constants to check
     */
    private static void assertNoDuplicates(Enum<?>[] constants) {
        long distinct = Arrays.stream(constants).map(Enum::name).distinct().count();

        assertEquals(constants.length, distinct, "a constant appears more than once");
        assertTrue(distinct > 0, "the enum should not be empty");
    }

    /**
     * Tests for {@link GameEventType}, the port of C's {@code game_event_type}
     * ({@code src/game-event.h}).
     *
     * @author Rowan Crowther
     */
    @Nested
    class GameEvents {

        /**
         * C's enum runs from {@code EVENT_MAP} to {@code EVENT_END} and has 65 members, plus one
         * port-only addition, {@code EVENT_PLAYER_NAME} — see that constant's own Javadoc for why
         * it has no C counterpart. A port that has drifted by more than that one has almost
         * certainly lost or gained a constant elsewhere in the middle.
         */
        @Test
        void thereAreAsManyEventTypesAsInTheCOriginalPlusOnePortOnlyAddition() {
            assertEquals(66, GameEventType.values().length,
                    "C's game_event_type has 65 members (src/game-event.h), plus this port's own "
                            + "EVENT_PLAYER_NAME");
        }

        /**
         * The ends of the list, which is where a truncated paste shows up.
         */
        @Test
        void theListStartsAndEndsWhereCsDoes() {
            GameEventType[] all = GameEventType.values();

            assertSame(GameEventType.EVENT_MAP, all[0], "C's list opens with EVENT_MAP");
            assertSame(GameEventType.EVENT_END, all[all.length - 1], "C's list closes with EVENT_END");
        }

        /**
         * The events this migration actually uses, named individually because stage 2 and stage 3
         * reference them by name and a rename would otherwise fail somewhere less obvious.
         */
        @Test
        void theEventsThisMigrationDependsOnExist() {
            assertNotNull(GameEventType.EVENT_ENTER_INIT);
            assertNotNull(GameEventType.EVENT_LEAVE_INIT);
            assertNotNull(GameEventType.EVENT_INITSTATUS);
            assertNotNull(GameEventType.EVENT_MESSAGE);
        }

        /**
         * C lists each {@code EVENT_ENTER_*} with its {@code EVENT_LEAVE_*} straight after it, for
         * init, birth, game, world, store and death ({@code game-event.h}). A constant lost or
         * swapped in that run breaks a pair.
         */
        @Test
        void everyEnterEventIsFollowedByItsLeaveEvent() {
            GameEventType[] all = GameEventType.values();
            List<GameEventType> enters = Arrays.stream(all)
                    .filter(type -> type.name().startsWith("EVENT_ENTER_"))
                    .toList();

            assertEquals(6, enters.size(), "C has six EVENT_ENTER_* constants");
            for (GameEventType enter : enters) {
                assertEquals(enter.name().replace("ENTER", "LEAVE"), all[enter.ordinal() + 1].name());
            }
        }

        /**
         * {@code EVENT_PLAYER_NAME} is sent alongside {@code EVENT_RACE_CLASS}, the event C fires for
         * {@code PR_MISC}, and sits straight after it.
         */
        @Test
        void thePortOnlyPlayerNameEventFollowsRaceClass() {
            assertEquals(GameEventType.EVENT_RACE_CLASS.ordinal() + 1,
                    GameEventType.EVENT_PLAYER_NAME.ordinal());
        }

        @Test
        void noEventTypeIsListedTwice() {
            assertNoDuplicates(GameEventType.values());
        }
    }

    /**
     * Tests for {@link ProjectionEnum}, the port of C's {@code PROJ_*} enum, which C builds by
     * including {@code list-elements.h} and then {@code list-projections.h}.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Projections {

        /**
         * C has 25 elements followed by 31 projections and no zero placeholder, giving 56, and
         * {@code proj_name_list} ends with the name {@code "MAX"}, which {@code effect_subtype}
         * accepts as a projection sub-type. This port adds {@code PROJ_NONE} at the front and
         * {@code PROJ_MAX} at the end, so it has 58 — and therefore every ordinal is one higher
         * than C's, {@code PROJ_MAX} included (57 here, C's 56).
         *
         * <p>That difference is deliberate and harmless only while nothing indexes by ordinal. C
         * does exactly that, in the place this enum is heading: {@code projections[typ]},
         * {@code proj_to_attr[typ][motion]}, {@code proj_to_char[typ][motion]}. If those tables
         * are ever ported, this test is the reminder that the index must be adjusted or resolved
         * by name.
         */
        @Test
        void theProjectionListIsCsPlusAZeroPlaceholder() {
            assertEquals(58, ProjectionEnum.values().length,
                    "25 elements + 31 projections from C, plus this port's PROJ_NONE and C's MAX");
            assertSame(ProjectionEnum.PROJ_NONE, ProjectionEnum.values()[0],
                    "PROJ_NONE is the port's own addition and sits at ordinal 0");
            assertSame(ProjectionEnum.PROJ_MAX, ProjectionEnum.values()[57],
                    "PROJ_MAX is C's count sentinel, one ordinal up like every other entry");
        }

        /**
         * The elements are the first stretch of the list, in {@code list-elements.h} order, and
         * the projection parser in C refuses to load {@code projection.txt} unless that stays
         * true. Pinned as a run rather than one by one, because it is the <em>order</em> that
         * carries the meaning.
         */
        @Test
        void theElementsComeFirstInTheirCOrder() {
            List<String> expected = List.of(
                    "PROJ_ACID", "PROJ_ELEC", "PROJ_FIRE", "PROJ_COLD", "PROJ_POIS",
                    "PROJ_LIGHT", "PROJ_DARK", "PROJ_SOUND", "PROJ_SHARD", "PROJ_NEXUS",
                    "PROJ_NETHER", "PROJ_CHAOS", "PROJ_DISEN", "PROJ_WATER", "PROJ_ICE",
                    "PROJ_GRAVITY", "PROJ_INERTIA", "PROJ_FORCE", "PROJ_TIME", "PROJ_PLASMA",
                    "PROJ_METEOR", "PROJ_MISSILE", "PROJ_MANA", "PROJ_HOLY_ORB", "PROJ_ARROW");

            List<String> actual = Arrays.stream(ProjectionEnum.values())
                    .skip(1)
                    .limit(expected.size())
                    .map(Enum::name)
                    .collect(Collectors.toList());

            assertEquals(expected, actual, "the elements must open the projection list, in "
                    + "list-elements.h order - C's parser checks this and refuses to load if it drifts");
        }

        @Test
        void noProjectionIsListedTwice() {
            assertNoDuplicates(ProjectionEnum.values());
        }

        /**
         * Every element resolves to the projection of the same name. This is the correspondence
         * C relies on positionally and this port resolves by name; if the two lists drift apart,
         * the lookup starts returning null and this is where it shows.
         */
        @Test
        void everyRealElementHasAMatchingProjection() {
            for (ElementEnum element : ElementEnum.values()) {
                if (element == ElementEnum.ELEM_NONE || element == ElementEnum.ELEM_MAX) {
                    continue;
                }

                assertNotNull(element.getProjectionEnum(),
                        element.name() + " has no matching projection - the element and projection "
                                + "lists have drifted apart");
            }
        }
    }

    /**
     * Tests for {@link UiEventType}, the port of C's {@code ui_event_type}
     * ({@code src/ui-event.h}).
     *
     * @author Rowan Crowther
     */
    @Nested
    class UiEvents {

        /**
         * C has eight kinds plus {@code EVT_NONE}. The three basic ones and {@code EVT_BUTTON}
         * come first, then the four "abstract" menu events.
         */
        @Test
        void theUiEventKindsMatchTheCOriginal() {
            assertEquals(List.of("EVT_NONE", "EVT_KBRD", "EVT_MOUSE", "EVT_RESIZE", "EVT_BUTTON",
                            "EVT_ESCAPE", "EVT_MOVE", "EVT_SELECT", "EVT_SWITCH"),
                    Arrays.stream(UiEventType.values()).map(Enum::name).collect(Collectors.toList()));
        }

        /**
         * {@code menu_select()} in {@code ui-menu.c} ORs {@code EVT_SELECT}, {@code EVT_ESCAPE} and
         * {@code EVT_SWITCH} into its {@code notify} mask. C can do that because each event is its
         * own bit; the Java set must likewise hold the three without matching any other kind.
         */
        @Test
        void theMenuNotifyMaskMatchesOnlyItsOwnThreeKinds() {
            Flag<UiEventType> notify = new Flag<>(UiEventType.class, UiEventType.EVT_SELECT,
                    UiEventType.EVT_ESCAPE, UiEventType.EVT_SWITCH);
            Set<UiEventType> expected = EnumSet.of(UiEventType.EVT_ESCAPE, UiEventType.EVT_SELECT,
                    UiEventType.EVT_SWITCH);

            for (UiEventType type : UiEventType.values()) {
                assertEquals(expected.contains(type), notify.has(type), type.name());
            }
        }
    }

    /**
     * Tests for the two lifecycle vocabularies, which are this port's own — nothing in C
     * corresponds to them, because C has no channels to send them on.
     *
     * @author Rowan Crowther
     */
    @Nested
    class Lifecycles {

        /**
         * Kept small on purpose. Every constant added here is a state the two halves have to agree
         * about, so growth should be a decision rather than a drift.
         */
        @Test
        void theLifecycleVocabulariesAreMinimal() {
            assertEquals(List.of("START", "SAVE_AND_STOP"),
                    Arrays.stream(UILifecycleEvent.values()).map(Enum::name).collect(Collectors.toList()));
            assertEquals(List.of("STOPPED"),
                    Arrays.stream(CoreLifecycleEvent.values()).map(Enum::name).collect(Collectors.toList()));
        }
    }

    /**
     * Tests for {@link ChannelEntryFlag}, the port of the unnamed flag enum in C's
     * {@code ui-entry.c} and its {@code entry_flags[]} table.
     *
     * @author Rowan Crowther
     */
    @Nested
    class EntryFlags {

        /**
         * C's enum has two members, {@code ENTRY_FLAG_TIMED_AUX} and {@code ENTRY_FLAG_TEMPLATE_ONLY}
         * ({@code ui-entry.c}).
         */
        @Test
        void thereAreAsManyEntryFlagsAsInTheCOriginal() {
            assertEquals(2, ChannelEntryFlag.values().length,
                    "C's flag enum has 2 members (ui-entry.c)");
        }

        @Test
        void noEntryFlagIsListedTwice() {
            assertNoDuplicates(ChannelEntryFlag.values());
        }

        /**
         * {@code UIEntryAssembler} and {@code UIEntryBaseAssembler} resolve a data file's
         * {@code flags:} names with {@link ChannelEntryFlag#lookupStrictNoSentinel}, the Java form of
         * the search of C's {@code entry_flags[]} table ({@code ui-entry.c}). That table has exactly
         * one row, {@code {"TIMED_AS_AUX", ENTRY_FLAG_TIMED_AUX}}.
         */
        @Test
        void theOnlySettableFlagResolvesByItsCDataFileName() {
            assertSame(ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX,
                    ChannelEntryFlag.lookupStrictNoSentinel("TIMED_AS_AUX"));
            assertSame(ChannelEntryFlag.ENTRY_FLAG_TIMED_AS_AUX,
                    ChannelEntryFlag.lookupStrict("TIMED_AS_AUX"));
        }

        /**
         * {@code ENTRY_FLAG_TEMPLATE_ONLY} is C's internal-only flag ({@code ui-entry.c}: "used
         * internally; not set from within the configuration files"). {@code entry_flags[]} has no row
         * for it, so the data-file lookup refuses it; only the plain strict lookup finds it.
         */
        @Test
        void theInternalOnlyFlagIsRefusedByTheDataFileLookup() {
            assertNull(ChannelEntryFlag.lookupStrictNoSentinel("TEMPLATE_ONLY"));
            assertSame(ChannelEntryFlag.ENTRY_FLAG_TEMPLATE_ONLY,
                    ChannelEntryFlag.lookupStrict("TEMPLATE_ONLY"));
        }

        /**
         * C's {@code parse_entry_flags} compares with {@code streq}, so a name in the wrong case, one
         * carrying the constant's prefix, C's own identifier, or an unknown name matches no row.
         */
        @Test
        void anyOtherSpellingFindsNothing() {
            for (String name : List.of("timed_as_aux", "ENTRY_FLAG_TIMED_AS_AUX", "TIMED_AUX", "BOGUS", "")) {
                assertNull(ChannelEntryFlag.lookupStrict(name), name);
                assertNull(ChannelEntryFlag.lookupStrictNoSentinel(name), name);
            }
        }

        /**
         * C's {@code streq} matches a whole name only, so a name with a blank or separator left on
         * it, a part of the name, or two names run together matches no row ({@code ui-entry.c}).
         */
        @Test
        void onlyAWholeNameMatches() {
            for (String name : List.of(" TIMED_AS_AUX", "TIMED_AS_AUX ", "TIMED_AS_AUX|", "TIMED_AS",
                    "TIMED_AS_AUX|TIMED_AS_AUX")) {
                assertNull(ChannelEntryFlag.lookupStrict(name), name);
                assertNull(ChannelEntryFlag.lookupStrictNoSentinel(name), name);
            }
        }

        /** Java only: C's {@code strtok} loop ends on a null name and never looks one up. */
        @Test
        void aNullNameFindsNothing() {
            assertNull(ChannelEntryFlag.lookupStrict(null));
            assertNull(ChannelEntryFlag.lookupStrictNoSentinel(null));
        }
    }
}
