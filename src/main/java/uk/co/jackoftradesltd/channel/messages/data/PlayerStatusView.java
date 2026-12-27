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

package uk.co.jackoftradesltd.channel.messages.data;

/**
 * Snapshot of the player values the UI draws from — the two-channel migration's stand-in for C's
 * direct reads of the {@code player} and {@code cave} globals in the {@code prt_*} functions of
 * {@code ui-display.c} and the panel builders of {@code ui-player.c}. There is no single C struct
 * behind this shape. {@link PlayerEventStatusUpdate} holds one instance, builds a new one for each
 * value sent to it, and hands it out through
 * {@link PlayerEventStatusUpdate#getPlayerStatusView()}.
 *
 * <p>The other character-sheet values, such as the body count and the stat bonuses, are in
 * {@link PlayerCharSheetView}.
 *
 * <p>The record does not copy its three arrays. A caller that changes one after handing it over, or
 * after reading it back, changes the snapshot.
 *
 * <p>Outstanding: nothing sends {@code raceName}, {@code maxLevel}, {@code maxDepth},
 * {@code studyStatus}, {@code studyConditions}, {@code detectionStatus}, {@code levelFeeling},
 * {@code equipmentSlotCount}, {@code turn}, {@code totalEnergy} or {@code restingTurn}, so each
 * keeps the default it is given at class load.
 *
 * <p>Record PlayerStatusView coded before 260912, commented in full on 261227.
 *
 * @deprecated to be removed once every value here reaches the UI in a message from the core, held in
 * a model the UI owns, as {@code SidebarModel} already does for some of them. Add no new uses.
 * @param name                  C's {@code player->full_name}, shown on the character screen
 * @param title                 the title line, as {@code fmt_title} in {@code ui-display.c} builds
 *                              it: the wizard marker, else the winner marker, else the shape name
 *                              while shapechanged, else {@code player->class->title[(lev - 1) / 5]}
 * @param raceName              the race name, as {@code prt_race} shows it; C blanks the field
 *                              while shapechanged
 * @param className             the class name, as {@code prt_class} shows it; C blanks the field
 *                              while shapechanged
 * @param level                 the character level, C's {@code player->lev}
 * @param maxLevel              the highest level reached, C's {@code player->max_lev}; a
 *                              {@code level} below it is shown as drained
 * @param experience            the current experience, C's {@code player->exp}; {@code prt_exp}
 *                              shows it at level 50, and otherwise shows the experience still
 *                              needed for the next level
 * @param maxExperience         the highest experience reached, C's {@code player->max_exp}; an
 *                              {@code experience} below it is shown as drained
 * @param gold                  the gold carried, C's {@code player->au}
 * @param chp                   the current hit points, C's {@code player->chp}
 * @param mhp                   the maximum hit points, C's {@code player->mhp}
 * @param csp                   the current spell points, C's {@code player->csp}
 * @param msp                   the maximum spell points, C's {@code player->msp}
 * @param armourClass           the base armour class without its bonus, C's
 *                              {@code player->known_state.ac}; nothing reads it, since the sidebar
 *                              and the character sheet take both figures from {@code SidebarModel}
 * @param speed                 the speed, 110 being normal; C's {@code prt_speed} reads
 *                              {@code player->state.speed}, while {@code Player.setKnownState}
 *                              sends the known state's speed here
 * @param currentStats          the five current natural stat values in {@code STAT_STR} to
 *                              {@code STAT_CON} order, C's {@code player->stat_cur}; not
 *                              {@code player->state.stat_use}, which is
 *                              {@link PlayerCharSheetView#playerStatUse()}
 * @param maxStats              the five maximum stat values in the same order, C's
 *                              {@code player->stat_max}; a current value below its maximum is shown
 *                              as drained
 * @param statString            the five stat names in the same order, the words of C's
 *                              {@code stat_names} without the colon and space; the drained forms of
 *                              {@code stat_names_reduced} are not held here
 * @param monsterHealth         the tracked monster's current hit points, C's {@code mon->hp} for
 *                              the monster at {@code player->upkeep->health_who}; a negative value
 *                              shows the unknown bar
 * @param maxMonsterHealth      the tracked monster's maximum hit points, C's {@code mon->maxhp}
 * @param monsterVisible        C's {@code monster_is_visible(mon)}; when false the bar is the
 *                              {@code [----------]} placeholder
 * @param playerHallucinating   whether {@code player->timed[TMD_IMAGE]} is set, which also shows
 *                              the placeholder bar
 * @param monsterTracked        whether {@code player->upkeep->health_who} is set; when it is not,
 *                              {@code prt_health_aux} erases the bar
 * @param monsterTmdFear        C's {@code mon->m_timed[MON_TMD_FEAR]}; violet bar. In
 *                              {@code monster_health_attr} each of these seven flags overrides the
 *                              ones listed before it
 * @param monsterTmdDisen       C's {@code mon->m_timed[MON_TMD_DISEN]}; light umber bar
 * @param monsterTmdCommand     C's {@code mon->m_timed[MON_TMD_COMMAND]}; light purple bar
 * @param monsterTmdConf        C's {@code mon->m_timed[MON_TMD_CONF]}; umber bar
 * @param monsterTmdStun        C's {@code mon->m_timed[MON_TMD_STUN]}; light blue bar
 * @param monsterTmdSleep       C's {@code mon->m_timed[MON_TMD_SLEEP]}; blue bar
 * @param monsterTmdHold        C's {@code mon->m_timed[MON_TMD_HOLD]}; blue bar, the same as asleep
 * @param depth                 the current dungeon level, C's {@code player->depth}
 * @param maxDepth              the deepest level reached, C's {@code player->max_depth}, which
 *                              {@code show_depth} in {@code ui-player.c} formats
 * @param studyStatus           the {@code "Study (%d)"} message {@code prt_study} builds from
 *                              {@code player->upkeep->new_spells}
 * @param studyConditions       C's {@code player_book_has_unlearned_spells} test in
 *                              {@code prt_study}, which darkens the message when it fails
 * @param detectionStatus       the {@code "DTrap"} message of {@code prt_dtrap}, yellow on the edge
 *                              of a trap-detected area and light green inside it
 * @param restingRepeatingState the {@code "Rest"} or {@code "Repeat"} message of {@code prt_state}
 * @param levelFeeling          the {@code "LF:"} message {@code prt_level_feeling} builds from
 *                              {@code cave->feeling}
 * @param lightLevel            the {@code "Light %d"} message of {@code prt_light}, from
 *                              {@code square_light} on the player's grid
 * @param equipmentSlotCount    C's {@code player->body.count}, the number of characters
 *                              {@code prt_equippy} draws
 * @param turn                  the game turn, C's global {@code turn}; the character sheet's "Game"
 *                              figure
 * @param totalEnergy           the energy used, resting included, C's {@code player->total_energy};
 *                              the character sheet divides it by 100 for its "Standard" figure
 * @param restingTurn           the number of player turns spent resting, C's
 *                              {@code player->resting_turn}; the character sheet's "Resting" figure
 * @author Rowan Crowther
 */
@Deprecated
public record PlayerStatusView(// Player details
                               String name,
                               String title,
                               String raceName,
                               String className,
                               int level,
                               int maxLevel,
                               long experience,
                               long maxExperience,
                               long gold,
                               int chp,
                               int mhp,
                               int csp,
                               int msp,
                               int armourClass,
                               int speed,
                               int[] currentStats,
                               int[] maxStats,
                               String[] statString,

                               // Monster details
                               int monsterHealth,
                               int maxMonsterHealth,
                               boolean monsterVisible,
                               boolean playerHallucinating,
                               boolean monsterTracked,
                               boolean monsterTmdFear,
                               boolean monsterTmdDisen,
                               boolean monsterTmdCommand,
                               boolean monsterTmdConf,
                               boolean monsterTmdStun,
                               boolean monsterTmdSleep,
                               boolean monsterTmdHold,

                               // Dungeon details
                               int depth,
                               int maxDepth,
                               String studyStatus,
                               String studyConditions,
                               String detectionStatus,
                               String restingRepeatingState,
                               String levelFeeling,
                               String lightLevel,

                               // Current state of player/game
                               int equipmentSlotCount,
                               int turn,
                               long totalEnergy,
                               int restingTurn) {
}
