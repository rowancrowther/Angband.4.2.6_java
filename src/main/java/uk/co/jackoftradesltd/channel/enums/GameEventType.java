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

/**
 * Every kind of game event the UI/event system can broadcast — display updates
 * (map, stats, HP, …), gameplay notifications (player moved, explosion, message),
 * context transitions (enter/leave birth, game, world, store, death) and
 * dungeon-generation introspection hooks. Observers register against these to be
 * notified of state changes. This is the Java port of the C original's
 * {@code game_event_type} ({@code src/game-event.h}); each constant's Javadoc
 * gives its meaning.
 *
 * <p>The constants are C's, in C's order, with one addition: {@link #EVENT_PLAYER_NAME}.
 *
 * <p>Apart from the map's, C's redraw events ({@code redraw_stuff} in {@code player-calcs.c}) carry
 * no data, because the display reads the {@code player} global. The front end here cannot, so
 * {@code PlayerCalcs.redrawStuff} sends the values with many of them. Where one event is sent with
 * more than one payload type, a handler tells them apart by the payload's class.
 *
 * <p>Class GameEventType coded before 261224, commented in full on 261224.
 *
 * @author Rowan Crowther
 */
public enum GameEventType {
    /**
     * Some part of the map has changed. Carries the affected square as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataGrid}; C signals it through
     * {@code event_signal_point}. The point (-1, -1) means the whole map rather than one square.
     *
     * <p>Constant EVENT_MAP coded before 261224, commented in full on 261224.
     */
    EVENT_MAP,

    /**
     * One or more of the stats. A redraw sends it once per stat, each time with an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataFullStat}; character creation
     * ({@code PlayerBirth}) sends it with no payload.
     *
     * <p>Constant EVENT_STATS coded before 261224, commented in full on 261224.
     */
    EVENT_STATS,
    /**
     * HP or MaxHP. A redraw sends it twice: with an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataStat} holding current and maximum
     * HP, then with an {@link uk.co.jackoftradesltd.channel.messages.data.EventDataInt} holding the
     * player's hitpoint warning option. Character creation ({@code PlayerBirth}) sends it with no
     * payload.
     *
     * <p>Constant EVENT_HP coded before 261224, commented in full on 261224.
     */
    EVENT_HP,
    /**
     * Mana or MaxMana. A redraw sends it three times: with an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataStat} holding current and maximum
     * mana, an {@link uk.co.jackoftradesltd.channel.messages.data.EventDataInt} holding the level of
     * the class's first spell, and an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataBoolean} saying whether the class
     * has any spells.
     *
     * <p>Constant EVENT_MANA coded before 261224, commented in full on 261224.
     */
    EVENT_MANA,
    /**
     * Armour Class. A redraw sends the known base and the known bonus, not added together, as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataStat}; character creation
     * ({@code PlayerBirth}) sends it with no payload.
     *
     * <p>Constant EVENT_AC coded before 261224, commented in full on 261224, updated on 261227 when
     * the two figures were sent apart.
     */
    EVENT_AC,
    /**
     * Experience or MaxExperience. A redraw sends it twice: with an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataLongStat} holding current and
     * maximum experience, then with an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataLong} holding the experience still
     * needed for the next level, or the current experience at level 50.
     *
     * <p>Constant EVENT_EXPERIENCE coded before 261224, commented in full on 261224.
     */
    EVENT_EXPERIENCE,
    /**
     * Player's level has changed. Carries the current and maximum level as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataStat}.
     *
     * <p>Constant EVENT_PLAYERLEVEL coded before 261224, commented in full on 261224.
     */
    EVENT_PLAYERLEVEL,
    /**
     * Player's title has changed. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataStrings} holding, in order, the
     * title, whether the player is a wizard, whether they are a winner (both "true" or "false"), and
     * the name of their shape, empty if there is none.
     *
     * <p>Constant EVENT_PLAYERTITLE coded before 261224, commented in full on 261224.
     */
    EVENT_PLAYERTITLE,
    /**
     * Player's gold amount. A redraw sends it as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataLong}; character creation
     * ({@code PlayerBirth}) sends it with no payload.
     *
     * <p>Constant EVENT_GOLD coded before 261224, commented in full on 261224.
     */
    EVENT_GOLD,
    /**
     * Observed monster's health level. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataMonsterInfo}, which also says
     * whether any monster is being observed.
     *
     * <p>Constant EVENT_MONSTERHEALTH coded before 261224, commented in full on 261224.
     */
    EVENT_MONSTERHEALTH,
    /**
     * Dungeon depth. Carries the level number, not feet, as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataInt}.
     *
     * <p>Constant EVENT_DUNGEONLEVEL coded before 261224, commented in full on 261224.
     */
    EVENT_DUNGEONLEVEL,
    /**
     * Player's speed. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataPlayerSpeed}.
     *
     * <p>Constant EVENT_PLAYERSPEED coded before 261224, commented in full on 261224.
     */
    EVENT_PLAYERSPEED,
    /**
     * Race or Class. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataStrings} holding, in order, the
     * race name, the class name, and "true" or "false" for whether the player is shapechanged.
     *
     * <p>Constant EVENT_RACE_CLASS coded before 261224, commented in full on 261224.
     */
    EVENT_RACE_CLASS,

    /**
     * Player's full name. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataString}.
     *
     * <p>Has no C counterpart: C's {@code redraw_events} table
     * ({@code player-calcs.c}) fires {@code EVENT_RACE_CLASS} alone for {@code PR_MISC}, and
     * {@code prt_race}/{@code prt_class} ({@code ui-display.c}) read {@code player->race->name}/
     * {@code class->name} directly rather than through the event's payload; the character screen's
     * own Name row ({@code get_panel_topleft}, {@code ui-player.c}) reads {@code player->full_name}
     * the same way, off no redraw flag at all. The front end here has no such shared {@code player}
     * global to read from, so {@code PlayerCalcs.redrawStuff}'s {@code PR_MISC} arm signals this
     * alongside {@code EVENT_RACE_CLASS} to carry the name across the boundary too.
     *
     * <p>Enum constant EVENT_PLAYER_NAME coded before 260926, commented in full on 260926.
     */
    EVENT_PLAYER_NAME,
    /**
     * "Study" availability, whether there are spells the player could learn now. Carries no data;
     * C raises it through {@code PR_STUDY}, and {@code prt_study} shows the number of new spells,
     * darker when the player carries no book they could learn from. C redraws the whole status
     * line for it ({@code update_statusline} in {@code ui-display.c}).
     *
     * <p>Constant EVENT_STUDYSTATUS coded before 261224, commented in full on 261224.
     */
    EVENT_STUDYSTATUS,
    /**
     * The player's timed effects, such as poisoning, fear, confusion and hunger, have changed.
     * Carries no data; C raises it through {@code PR_STATUS}, and {@code prt_tmd} shows the name
     * of each active effect's current grade. C redraws the whole status line for it
     * ({@code update_statusline} in {@code ui-display.c}).
     *
     * <p>Constant EVENT_STATUS coded before 261224, commented in full on 261224.
     */
    EVENT_STATUS,
    /**
     * Trap detection status, whether the player is standing inside an area where traps have been
     * detected. Carries no data; C raises it through {@code PR_DTRAP}, and {@code prt_dtrap} uses
     * a different colour on the edge of that area. C redraws the whole status line for it
     * ({@code update_statusline} in {@code ui-display.c}).
     *
     * <p>Constant EVENT_DETECTIONSTATUS coded before 261224, commented in full on 261224.
     */
    EVENT_DETECTIONSTATUS,
    /**
     * The level feeling, for both objects and monsters. Carries no data; C raises it through
     * {@code PR_FEELING}, and {@code prt_level_feeling} shows nothing in the town or when the
     * {@code birth_feelings} option is off. C redraws the whole status line for it
     * ({@code update_statusline} in {@code ui-display.c}).
     *
     * <p>Constant EVENT_FEELING coded before 261224, commented in full on 261224.
     */
    EVENT_FEELING,
    /**
     * Light level of the player's square. Carries no data; C raises it through {@code PR_LIGHT},
     * and {@code prt_light} reads the level when it draws. C redraws the whole status line for it
     * ({@code update_statusline} in {@code ui-display.c}).
     *
     * <p>Constant EVENT_LIGHT coded before 261224, commented in full on 261224.
     */
    EVENT_LIGHT,
    /**
     * The two 'R's: Resting and Repeating. Carries no data; C raises it through {@code PR_STATE},
     * and {@code prt_state} shows how long is left. C redraws the whole status line for it
     * ({@code update_statusline} in {@code ui-display.c}).
     *
     * <p>Constant EVENT_STATE coded before 261224, commented in full on 261224.
     */
    EVENT_STATE,

    /**
     * The visible part of the map may need to shift to keep the player on screen. Carries no data.
     * C signals it from {@code update_stuff} ({@code player-calcs.c}) when {@code PU_PANEL} is
     * set, and from {@code disturb} ({@code player-util.c}) when a run is cut short; the display
     * answers with {@code verify_panel}.
     *
     * <p>Constant EVENT_PLAYERMOVED coded before 261224, commented in full on 261224.
     */
    EVENT_PLAYERMOVED,
    /**
     * Tell the player what is lying on their square. Carries no data. C signals it when the player
     * arrives at a square that is not a shop, after an automatic pickup, and when they try to pick
     * up but have room for nothing there; {@code see_floor_items} ({@code ui-display.c}) scans the
     * floor and shows nothing if it is empty.
     *
     * <p>Constant EVENT_SEEFLOOR coded before 261224, commented in full on 261224.
     */
    EVENT_SEEFLOOR,
    /**
     * A projection's whole blast, such as a ball going off. Carries every affected square and its
     * distance from the centre as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataExplosion}. C's {@code project()}
     * signals it once per blast; the animation, one radius at a time, is the display's work
     * ({@code display_explosion} in {@code ui-display.c}).
     *
     * <p>Constant EVENT_EXPLOSION coded before 261224, commented in full on 261224.
     */
    EVENT_EXPLOSION,
    /**
     * One step of a bolt or beam in flight. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataBolt}. C's {@code project()}
     * ({@code project.c}) signals it once for each square of the path, unless the player is blind
     * or the projection is hidden ({@code PROJECT_HIDE}).
     *
     * <p>Constant EVENT_BOLT coded before 261224, commented in full on 261224.
     */
    EVENT_BOLT,
    /**
     * One step of a thrown or fired object in flight. The payload, {@code EventDataMissile} in
     * {@code middle.game.event}, carries what C's {@code game_event_data.missile} does: the object,
     * its visibility and its position.
     *
     * <p>Outstanding: nothing signals this yet. {@code EventsHandler.eventSignalMissile} is ready for
     * it, but the payload holds a core object, which needs flattening before it can cross the
     * boundary to the front end.
     *
     * <p>Constant EVENT_MISSILE coded before 261224, commented in full on 261224.
     */
    EVENT_MISSILE,

    /**
     * The pack has changed. Carries no data. C raises it through {@code PR_INVEN}, and also signals
     * it directly after a store transaction, after dropping an object, after combining the pack and
     * after updating what the player knows about objects.
     *
     * <p>Constant EVENT_INVENTORY coded before 261224, commented in full on 261224.
     */
    EVENT_INVENTORY,
    /**
     * What the player is wearing or wielding has changed. A redraw sends one display character per
     * body slot, a blank for an empty one, as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataColourString};
     * {@code ObjectUtils} and {@code PlayerKnowledge} send it with no payload.
     *
     * <p>Constant EVENT_EQUIPMENT coded before 261224, commented in full on 261224.
     */
    EVENT_EQUIPMENT,
    /**
     * The list of objects known to be on the level has changed. Carries no data; C raises it
     * through {@code PR_ITEMLIST}, for the item list subwindow.
     *
     * <p>Constant EVENT_ITEMLIST coded before 261224, commented in full on 261224.
     */
    EVENT_ITEMLIST,
    /**
     * The list of monsters known to be on the level has changed. Carries no data; C raises it
     * through {@code PR_MONLIST}, for the monster list subwindow.
     *
     * <p>Constant EVENT_MONSTERLIST coded before 261224, commented in full on 261224.
     */
    EVENT_MONSTERLIST,
    /**
     * The tracked monster race, the one whose recall is on show, has changed, or what is known about
     * it has. Despite the name this is not the aiming target: C raises it through {@code PR_MONSTER},
     * which {@code monster_race_track} ({@code player-calcs.c}) sets.
     *
     * <p>Constant EVENT_MONSTERTARGET coded before 261224, commented in full on 261224.
     */
    EVENT_MONSTERTARGET,
    /**
     * The tracked object or object kind, the one whose description is on show, has changed, or its
     * details have. Nothing is being aimed at: C raises it through {@code PR_OBJECT}, which
     * {@code track_object} and {@code track_object_kind} ({@code player-calcs.c}) set.
     *
     * <p>Constant EVENT_OBJECTTARGET coded before 261224, commented in full on 261224.
     */
    EVENT_OBJECTTARGET,
    /**
     * A line of text for the player. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataMessage}, whose category selects
     * the colour the front end gives it; the sound is {@link #EVENT_SOUND}'s. A redraw with
     * {@code PR_MESSAGE} set sends it with no payload, meaning only that the message list should
     * be redrawn, so a handler must allow for that: C's {@code display_message}
     * ({@code ui-input.c}) returns at once when there is no data.
     *
     * <p>Constant EVENT_MESSAGE coded before 261224, commented in full on 261224.
     */
    EVENT_MESSAGE,
    /**
     * Play the sound belonging to a message category. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataMessage} with the category and no
     * text. C signals it from {@code sound()} ({@code message.c}), and only when the
     * {@code use_sound} option is on. {@code msgt()} calls that just before {@link #EVENT_MESSAGE},
     * but {@code msg()} makes no sound, and much of the game calls {@code sound()} with no message.
     *
     * <p>Constant EVENT_SOUND coded before 261224, commented in full on 261224.
     */
    EVENT_SOUND,
    /**
     * Alert the player without words. In C it is signalled by {@code bell()} ({@code message.c})
     * with the {@code MSG_BELL} category and no text, and {@code bell_message}
     * ({@code ui-input.c}) makes the terminal's noise. Unlike {@link #EVENT_SOUND} it does not
     * depend on the {@code use_sound} option.
     *
     * <p>Constant EVENT_BELL coded before 261224, commented in full on 261224.
     */
    EVENT_BELL,
    /**
     * The player's visit to a store. Carries no data. C signals it between
     * {@link #EVENT_ENTER_STORE} and {@link #EVENT_LEAVE_STORE}, and the handler,
     * {@code use_store} ({@code ui-store.c}), runs the whole visit before it returns.
     *
     * <p>Constant EVENT_USE_STORE coded before 261224, commented in full on 261224.
     */
    EVENT_USE_STORE,
    /**
     * Triggered on a successful buy/retrieve or sell/drop. Carries no data; {@code use_store}
     * ({@code ui-store.c}) listens for it only while the store screen is open, to refresh the list
     * of stock.
     *
     * <p>Constant EVENT_STORECHANGED coded before 261224, commented in full on 261224.
     */
    EVENT_STORECHANGED,

    /**
     * Discard any input typed ahead. Carries no data. Signalled after something has happened that
     * the player could not have known about when they typed, so that a queued keypress does not
     * answer a prompt they have not read. The C handler, {@code flush} ({@code ui-input.c}), only
     * sets a flag; the keys are dropped the next time input is read.
     *
     * <p>Constant EVENT_INPUT_FLUSH coded before 261224, commented in full on 261224.
     */
    EVENT_INPUT_FLUSH,
    /**
     * Show any messages held back so far, before something is displayed that would otherwise
     * overwrite them. Carries no data. The C handler is {@code message_flush}
     * ({@code ui-input.c}), which does nothing when no message is waiting.
     *
     * <p>Constant EVENT_MESSAGE_FLUSH coded before 261224, commented in full on 261224.
     */
    EVENT_MESSAGE_FLUSH,
    /**
     * Ask whether the player has interrupted a repeated or resting action. C signals it at the start
     * of every call to {@code process_player} ({@code game-world.c}), which can be more than once in
     * a player turn: the function returns to wait for a command and is called again.
     *
     * <p>Constant EVENT_CHECK_INTERRUPT coded before 261224, commented in full on 261224.
     */
    EVENT_CHECK_INTERRUPT,
    /**
     * Bring the display up to date and put the cursor where it belongs. C signals it before each
     * command in {@code process_player}, and also from {@code run_game_loop} and
     * {@code on_new_level} (all in {@code game-world.c}).
     *
     * <p>Constant EVENT_REFRESH coded before 261224, commented in full on 261224.
     */
    EVENT_REFRESH,
    /**
     * The player has arrived on a level and the whole display should be rebuilt for it. Carries no
     * data. C signals it from {@code on_new_level} ({@code game-world.c}), just after
     * {@link #EVENT_MESSAGE_FLUSH}; that also runs when a saved game resumes, so the level need
     * not be newly generated.
     *
     * <p>Constant EVENT_NEW_LEVEL_DISPLAY coded before 261224, commented in full on 261224.
     */
    EVENT_NEW_LEVEL_DISPLAY,
    /**
     * The command about to run is a repeat of the last one rather than something the player has
     * just typed. Carries no data. C signals it from {@code process_player} ({@code game-world.c})
     * in place of {@link #EVENT_REFRESH}, and the display clears the message line.
     *
     * <p>Constant EVENT_COMMAND_REPEAT coded before 261224, commented in full on 261224.
     */
    EVENT_COMMAND_REPEAT,
    /**
     * Advance any animation the display is running, the flickering of multi-hued monsters and the
     * like. Carries no data. C signals it from {@code run_game_loop} ({@code game-world.c}) each
     * time the player has enough energy for a turn, before the faster monsters move.
     *
     * <p>Constant EVENT_ANIMATE coded before 261224, commented in full on 261224.
     */
    EVENT_ANIMATE,
    /**
     * The player would have died but is carrying on. C's {@code take_hit} ({@code player-util.c})
     * signals it when they are in wizard mode or have the {@code cheat_live} option on, and answer no
     * to "Die?". They have not been marked dead at that point.
     *
     * <p>Constant EVENT_CHEAT_DEATH coded before 261224, commented in full on 261224.
     */
    EVENT_CHEAT_DEATH,

    /**
     * New status message for initialization. Carries the line to show as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataString}. C sends a message
     * category as well: {@code note} ({@code savefile.c}) uses {@code MSG_BIRTH}, which
     * {@code splashscreen_note} ({@code ui-display.c}) prints on successive lines, where any other
     * category overwrites one centred line.
     *
     * <p>Constant EVENT_INITSTATUS coded before 261224, commented in full on 261224.
     */
    EVENT_INITSTATUS,
    /**
     * Change in the birth points. Carries an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataBirthPoints} holding the points
     * spent on each stat, the cost of raising each one again, and the points left.
     *
     * <p>Constant EVENT_BIRTHPOINTS coded before 261224, commented in full on 261224.
     */
    EVENT_BIRTHPOINTS,

    /* Changing of the game state/context. */

    /**
     * The game is starting up, and the splash screen should be shown. C signals it with no data
     * from {@code init_angband} ({@code init.c}), before any data file is loaded; here
     * {@code GameConstants.init} sends it with an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataString}.
     *
     * <p>Constant EVENT_ENTER_INIT coded before 261224, commented in full on 261224.
     */
    EVENT_ENTER_INIT,
    /**
     * Starting up has finished. Carries no data. C signals it from {@code start_game}
     * ({@code ui-game.c}) once the character has been loaded or created, so after
     * {@link #EVENT_LEAVE_BIRTH} for a new one, and not as soon as the data files are loaded.
     * {@link #EVENT_ENTER_GAME} and {@link #EVENT_ENTER_WORLD} follow at once.
     *
     * <p>Constant EVENT_LEAVE_INIT coded before 261224, commented in full on 261224.
     */
    EVENT_LEAVE_INIT,
    /**
     * Character creation is starting. Carries whether quickstart is allowed as an
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataBoolean}; C sends the same flag.
     *
     * <p>Constant EVENT_ENTER_BIRTH coded before 261224, commented in full on 261224.
     */
    EVENT_ENTER_BIRTH,
    /**
     * Character creation has finished: the player has accepted the character. Carries no data. C
     * signals it from {@code do_cmd_accept_character} ({@code player-birth.c}).
     *
     * <p>Constant EVENT_LEAVE_BIRTH coded before 261224, commented in full on 261224.
     */
    EVENT_LEAVE_BIRTH,
    /**
     * A play session is starting. Carries no data. Brackets the whole session, outside
     * {@link #EVENT_ENTER_WORLD}. In C the display starts listening for messages, the bell and the
     * two flush events here.
     *
     * <p>Constant EVENT_ENTER_GAME coded before 261224, commented in full on 261224.
     */
    EVENT_ENTER_GAME,
    /**
     * The play session is ending. Carries no data. C signals it at the end of {@code close_game}
     * ({@code ui-game.c}), after the save or the death screens, and the display stops listening
     * for the events that {@link #EVENT_ENTER_GAME} added.
     *
     * <p>Constant EVENT_LEAVE_GAME coded before 261224, commented in full on 261224.
     */
    EVENT_LEAVE_GAME,
    /**
     * The player is in the dungeon proper, with the map on screen. Carries no data. Unlike
     * {@link #EVENT_ENTER_GAME} this can happen several times in a session: entering a store
     * leaves the world and closing it enters again. In C the sidebar, status line and map start
     * listening for their events here.
     *
     * <p>Constant EVENT_ENTER_WORLD coded before 261224, commented in full on 261224.
     */
    EVENT_ENTER_WORLD,
    /**
     * The player has left the dungeon view, for a store or for the end of the session. Carries no
     * data. C signals it from {@code enter_store} ({@code ui-store.c}) and at the start of
     * {@code close_game} ({@code ui-game.c}), and the display drops the handlers that
     * {@link #EVENT_ENTER_WORLD} added.
     *
     * <p>Constant EVENT_LEAVE_WORLD coded before 261224, commented in full on 261224.
     */
    EVENT_LEAVE_WORLD,
    /**
     * The player has walked into a store. Carries no data. The first of three signals C sends in a
     * row, before {@link #EVENT_USE_STORE}; its handler, {@code enter_store} ({@code ui-store.c}),
     * plays the door sound and signals {@link #EVENT_LEAVE_WORLD}.
     *
     * <p>Constant EVENT_ENTER_STORE coded before 261224, commented in full on 261224.
     */
    EVENT_ENTER_STORE,
    /**
     * The player has left a store. Carries no data. The last of the three signals, after
     * {@link #EVENT_USE_STORE}; its handler, {@code leave_store} ({@code ui-store.c}), signals
     * {@link #EVENT_ENTER_WORLD} and asks for a full redraw.
     *
     * <p>Constant EVENT_LEAVE_STORE coded before 261224, commented in full on 261224.
     */
    EVENT_LEAVE_STORE,
    /**
     * The death screens are starting, by its name. C declares this but never signals or handles it:
     * {@code close_game} ({@code ui-game.c}) calls {@code death_screen} directly.
     *
     * <p>Constant EVENT_ENTER_DEATH coded before 261224, commented in full on 261224.
     */
    EVENT_ENTER_DEATH,
    /**
     * The death screens have finished, by its name. Like {@link #EVENT_ENTER_DEATH}, C declares this
     * but never signals or handles it.
     *
     * <p>Constant EVENT_LEAVE_DEATH coded before 261224, commented in full on 261224.
     */
    EVENT_LEAVE_DEATH,

    /* Events for introspection into dungeon generation */

    /**
     * An attempt at generating a level is starting. The event data is the profile's name, or
     * "arena" for an arena, for which
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataString} is the payload type. C
     * signals it from {@code cave_generate} ({@code generate.c}) once per attempt, so a level that
     * needs several tries sends several.
     *
     * <p>Constant EVENT_GEN_LEVEL_START coded before 261224, commented in full on 261224.
     */
    EVENT_GEN_LEVEL_START,
    /**
     * An attempt at generating a level has finished. The event data is a flag,
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataBoolean} here, saying whether it
     * succeeded: false for each attempt thrown away, then true once the level is kept
     * ({@code generate.c}).
     *
     * <p>Constant EVENT_GEN_LEVEL_END coded before 261224, commented in full on 261224.
     */
    EVENT_GEN_LEVEL_END,
    /**
     * A room is about to be tried. The event data is the room profile's name, or the vault's for a
     * level built from one, for which
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataString} is the payload type. C
     * signals it from {@code room_build} ({@code gen-room.c}) before any check that the room is
     * allowed or fits.
     *
     * <p>Constant EVENT_GEN_ROOM_START coded before 261224, commented in full on 261224.
     */
    EVENT_GEN_ROOM_START,
    /**
     * The room's size has been chosen. The event data is the height and width,
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataSize} here. C signals it from
     * the room builders ({@code gen-room.c}) but registers no handler for it.
     *
     * <p>Constant EVENT_GEN_ROOM_CHOOSE_SIZE coded before 261224, commented in full on 261224.
     */
    EVENT_GEN_ROOM_CHOOSE_SIZE,
    /**
     * The room's variety has been chosen. The event data is its name, such as the template's, the
     * vault's or the pit's, for which
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataString} is the payload type. C
     * signals it from the room builders ({@code gen-room.c}) but registers no handler for it.
     *
     * <p>Constant EVENT_GEN_ROOM_CHOOSE_SUBTYPE coded before 261224, commented in full on 261224.
     */
    EVENT_GEN_ROOM_CHOOSE_SUBTYPE,
    /**
     * The attempt at a room is over. The event data is a flag,
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataBoolean} here, saying whether
     * the room was built. Every {@link #EVENT_GEN_ROOM_START} is followed by one, on success or
     * failure.
     *
     * <p>Constant EVENT_GEN_ROOM_END coded before 261224, commented in full on 261224.
     */
    EVENT_GEN_ROOM_END,
    /**
     * A tunnel is finished. The event data is
     * {@link uk.co.jackoftradesltd.channel.messages.data.EventDataTunnel} here: the steps taken,
     * walls pierced and squares dug, the distance to the goal at the start and the end, and
     * whether the tunnel was cut short at random. C signals it from {@code gen-cave.c}, whether or
     * not the tunnel reached its goal.
     *
     * <p>Constant EVENT_GEN_TUNNEL_FINISHED coded before 261224, commented in full on 261224.
     */
    EVENT_GEN_TUNNEL_FINISHED,

    /**
     * Sent at the end of a series of events, with no payload. C's {@code redraw_stuff}
     * ({@code player-calcs.c}) signals it last, unless the map is hidden, and the minimap subwindow
     * ({@code update_minimap_subwindow} in {@code ui-display.c}) waits for it before redrawing.
     * {@code PlayerCalcs.redrawStuff} signals it in the same place. It is also the last constant, so
     * C sizes {@code N_GAME_EVENTS} from it.
     *
     * <p>Constant EVENT_END coded before 261224, commented in full on 261224.
     */
    EVENT_END
}
