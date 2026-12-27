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
 * Snapshot of the values the character sheet shows. C keeps no such copy: the functions in
 * {@code ui-player.c} that build the sheet read the live {@code player} struct as they draw —
 * {@code display_player}, {@code display_player_stat_info}, {@code configure_char_sheet},
 * {@code have_valid_char_sheet_config}, and the {@code get_panel_*} builders with their
 * {@code show_*} helpers. {@link uk.co.jackoftradesltd.frontend.ui.UIPlayer} holds the Java forms
 * of those functions, and reads this record instead.
 *
 * <p>It is separate from {@link PlayerStatusView}, which mirrors the {@code prt_*} sidebar functions
 * in {@code ui-display.c}, though the sheet also reads the values the two share, such as level and
 * gold, from there. {@link PlayerEventStatusUpdate} holds the current snapshot, and the UI reads it
 * through {@link PlayerEventStatusUpdate#getPlayerCharSheetView()}.
 *
 * <p>The components cannot be reassigned, but the six arrays are stored without a copy, so a caller
 * that keeps a reference to one can still change what this record holds.
 *
 * <p>Each {@code updatePlayerCharSheet*} setter in {@link PlayerEventStatusUpdate} builds a new
 * record from the current one with one component replaced. It also puts the nine components from
 * {@code saveSkill} to {@code optionEffectiveSpeed} back to {@code 0} or {@code false}: a deliberate
 * placeholder, where setting one field of C's {@code player} leaves the rest alone.
 *
 * <p><b>Outstanding:</b> only {@code bodyCount} and {@code expToLevel} are pushed from the core.
 * Every other component keeps its starting value: {@code 1} for {@code meleeDice} and
 * {@code meleeSides}, the 1d1 that {@code get_panel_combat} starts from, and {@code 0} or
 * {@code false} for the rest. Neither this record nor {@link PlayerStatusView} has a component for
 * {@code player->history}, which {@code display_player_xtra_info} ({@code ui-player.c}) prints under
 * the panels.
 *
 * <p>Record PlayerCharSheetView coded on 260925, commented in full on 261227, updated on 261227 to
 * split the melee and ranged bonuses, and for the deprecation.
 *
 * @deprecated to be removed once the character sheet's values reach the UI in messages from the core,
 * held in a model the UI owns; that model is not written yet. Add no new uses.
 * @param bodyCount              the player's body-part count, the port of
 *                               {@code player->body.count} as read by
 *                               {@code configure_char_sheet}/{@code have_valid_char_sheet_config}
 *                               ({@code src/ui-player.c}) to size the character screen's
 *                               resistance-panel column count; a separate field from
 *                               {@link PlayerStatusView#equipmentSlotCount()} even though both
 *                               trace back to the same C value, because C reads
 *                               {@code player->body.count} live at each call site and this
 *                               snapshot design has no single global to read from
 * @param playerIsPlaying        whether the player is actively in a live game, the port of C's
 *                               {@code player->upkeep->playing} check in {@code display_player}
 *                               ({@code src/ui-player.c}), which leaves the character screen blank
 *                               in a sub-window unless a game is in progress
 * @param playerRaceStatBonuses  the five racial stat-bonus values, the "RB" column in
 *                               {@code display_player_stat_info} ({@code src/ui-player.c}), which
 *                               reads {@code player->race->r_adj[stat]}
 * @param playerClassStatBonuses the five class stat-bonus values, the "CB" column in
 *                               {@code display_player_stat_info} ({@code src/ui-player.c}), which
 *                               reads {@code player->class->c_adj[stat]}
 * @param playerEquipStatBonuses the five equipment stat-bonus values, the "EB" column in
 *                               {@code display_player_stat_info} ({@code src/ui-player.c}), which
 *                               reads {@code player->state.stat_add[stat]}
 * @param playerStatTop          the five resulting-maximum stat values, the "Best" column in
 *                               {@code display_player_stat_info} ({@code src/ui-player.c}), which
 *                               reads {@code player->state.stat_top[stat]} — the natural maximum
 *                               after racial, class and equipment bonuses are applied
 * @param playerStatUse          the five current stat values after the same bonuses, C's
 *                               {@code player->state.stat_use[stat]} read in
 *                               {@code display_player_stat_info} ({@code src/ui-player.c}), shown
 *                               only for a stat currently drained below its maximum
 * @param totalWeight            the total weight the player is carrying, in tenth-pounds — C's
 *                               {@code player->upkeep->total_weight}, shown on the "Burden" line of
 *                               {@code get_panel_midleft} ({@code src/ui-player.c}) and subtracted
 *                               in {@code weight_remaining} ({@code src/player-calcs.c})
 * @param weightLimit            the strength table's entry for the player, in deca-pounds, so 5
 *                               means 50 lb — C's {@code adj_str_wgt[player->state.stat_ind[STAT_STR]]}
 *                               ({@code src/player-calcs.c}). It is held unscaled because C's
 *                               {@code weight_remaining} multiplies it by 60 itself, as
 *                               {@code UIPlayer.weightRemaining()} does. It is not
 *                               {@link uk.co.jackoftradesltd.middle.player.PlayerState#weightLimit()},
 *                               which is the same entry times 100, in tenth-pounds
 * @param expToLevel             the experience needed to finish each level before the player's
 *                               experience factor is applied, C's {@code player_exp} table
 *                               ({@code player.c}); entry 0 is level 1. Empty until
 *                               {@code PlayerDataLoader.initializeExpLevel()} fills it
 * @param expFactor              the percentage {@code expToLevel} is scaled by, C's
 *                               {@code player->expfact}: the race's and class's figures added
 *                               together
 * @param height                 the player's height in inches, C's {@code player->ht}
 * @param weight                 the player's own body weight in pounds, C's {@code player->wt}; not
 *                               what they carry, which is {@code totalWeight}
 * @param age                    the player's age, C's {@code player->age}
 * @param toA                    the known bonus to armour class, C's
 *                               {@code player->known_state.to_a}
 * @param meleeToD               the to-dam shown for melee: C's {@code player->known_state.to_d}
 *                               plus the known to-dam of the wielded weapon. {@code get_panel_combat}
 *                               ({@code src/ui-player.c}) adds up this figure and the next three as
 *                               it draws; here the sums must be done before they are pushed
 * @param meleeToH               the to-hit bonus shown for melee: C's
 *                               {@code player->known_state.to_h} plus the known to-hit of the wielded
 *                               weapon, plus 2 when {@code player->known_state.bless_wield} is set
 * @param rangedToD              the to-dam shown for shooting: the known to-dam of the launcher
 *                               alone, without {@code player->known_state.to_d}; 0 with no known
 *                               launcher
 * @param rangedToH              the to-hit bonus shown for shooting: C's
 *                               {@code player->known_state.to_h} plus the known to-hit of the launcher
 * @param meleeSkill             the melee to-hit skill, C's
 *                               {@code player->state.skills[SKILL_TO_HIT_MELEE]}, before the sheet
 *                               divides it by {@code BTH_PLUS_ADJ}
 * @param shootSkill             the shooting to-hit skill, C's
 *                               {@code player->state.skills[SKILL_TO_HIT_BOW]}, before the same
 *                               division
 * @param meleeDice              the number of damage dice of the wielded weapon as known to the
 *                               player, C's {@code obj->known->dd}; must be pushed as 1 with no known
 *                               weapon, as C defaults it
 * @param meleeSides             the sides on those dice, C's {@code obj->known->ds}; also 1 with no
 *                               known weapon
 * @param numBlows               melee blows per turn times 100, C's {@code player->state.num_blows}
 * @param numShots               shots per turn times 10, C's {@code player->state.num_shots}
 * @param saveSkill              the saving throw skill, C's {@code player->state.skills[SKILL_SAVE]},
 *                               before the sheet limits it to 0-100
 * @param stealthSkill           the stealth skill, C's {@code player->state.skills[SKILL_STEALTH]},
 *                               shown as a rating rather than a number
 * @param disarmPhysSkill        the physical disarming skill, C's
 *                               {@code player->state.skills[SKILL_DISARM_PHYS]}, before the sheet
 *                               subtracts a fifth of the depth and limits it to 2-100
 * @param disarmMagicSkill       the magical disarming skill, C's
 *                               {@code player->state.skills[SKILL_DISARM_MAGIC]}, adjusted for
 *                               display in the same way
 * @param deviceSkill            the magic device skill, C's
 *                               {@code player->state.skills[SKILL_DEVICE]}, shown without limits
 * @param searchSkill            the searching skill, C's {@code player->state.skills[SKILL_SEARCH]},
 *                               before the sheet limits it to 0-100
 * @param infra                  the infravision range in tens of feet, C's
 *                               {@code player->state.see_infra}
 * @param calcSpeed              the player's speed with temporary haste and slowness taken out, where
 *                               110 is normal: C's {@code player->state.speed}, less 10 under
 *                               {@code TMD_FAST} and plus 10 under {@code TMD_SLOW}. C makes that
 *                               adjustment as it draws; here it must be made before the value is
 *                               pushed
 * @param optionEffectiveSpeed   whether the speed line leads with the multiplier rather than the
 *                               offset from normal, C's {@code OPT(player, effective_speed)}
 * @author Rowan Crowther
 */
@Deprecated
public record PlayerCharSheetView(int bodyCount,
                                  boolean playerIsPlaying,
                                  int[] playerRaceStatBonuses,
                                  int[] playerClassStatBonuses,
                                  int[] playerEquipStatBonuses,
                                  int[] playerStatTop,
                                  int[] playerStatUse,
                                  int totalWeight,
                                  int weightLimit,
                                  long[] expToLevel,
                                  int expFactor,
                                  int height,
                                  int weight,
                                  int age,
                                  int toA,
                                  int meleeToD,
                                  int meleeToH,
                                  int rangedToD,
                                  int rangedToH,
                                  int meleeSkill,
                                  int shootSkill,
                                  int meleeDice,
                                  int meleeSides,
                                  int numBlows,
                                  int numShots,
                                  int saveSkill,
                                  int stealthSkill,
                                  int disarmPhysSkill,
                                  int disarmMagicSkill,
                                  int deviceSkill,
                                  int searchSkill,
                                  int infra,
                                  int calcSpeed,
                                  boolean optionEffectiveSpeed) {
}