# Code inventory (checklist edition)

**Date:** 2026-12-27

**What this is:** A package-by-package inventory of `src/main/java` (ANTLR-generated files excluded), built by a real Java parse. Level 1 is the package (one file per package, linked below), level 2 is the class file, and level 3 is every item in it: the type itself, nested types, constructors, methods, fields, enum constants and record components. Each item has a short outline, the dates read from its provenance stamp, and four tick boxes for the review passes. It sits beside the older `docs/code_inventory.md`, which it does not replace.

## Legend

- **Outline** is the first sentence of the item's Javadoc, with the provenance stamp removed. `No Javadoc.` means there is no block attached.
- **Coded** and **Commented** are read from the stamp (`coded on YYMMDD`, `coded before YYMMDD`, `coded on or before YYMMDD`, `commented in full on YYMMDD`). `unstamped` means a Javadoc block exists but carries no stamp.
- **Later edits** lists any further `YYMMDD` dates in the stamp paragraph (for example `updated on 261010`).
- Enum constants and record components are one grouped item per type, not one item each, with a count of how many are documented.
- Initialiser blocks are items too; they cannot carry Javadoc.
- Lambdas and anonymous-class members are not listed.
- Each package in the list below has its own tick box. It is kept between regenerations, matched by package name.

## Totals

- 634 files, 7403 items.
- Checked (every one of the four boxes ticked): 217 of 634 files, 1645 of 7403 items.

## Packages

- [x] [`(source root)`](source_root.md) — 2 files, 12 items
- [x] [`backend`](backend.md) — 1 files, 4 items
- [x] [`backend/io`](backend_io.md) — 5 files, 68 items
- [x] [`backend/io/bespokeexceptions`](backend_io_bespokeexceptions.md) — 1 files, 3 items
- [x] [`backend/io/enums`](backend_io_enums.md) — 2 files, 4 items
- [x] [`backend/io/savefiles`](backend_io_savefiles.md) — 3 files, 22 items
- [x] [`backend/parser`](backend_parser.md) — 41 files, 202 items
- [x] [`backend/parser/activation`](backend_parser_activation.md) — 2 files, 15 items
- [x] [`backend/parser/artifact`](backend_parser_artifact.md) — 2 files, 7 items
- [x] [`backend/parser/bloweffect`](backend_parser_bloweffect.md) — 2 files, 20 items
- [x] [`backend/parser/blowmethod`](backend_parser_blowmethod.md) — 2 files, 7 items
- [x] [`backend/parser/body`](backend_parser_body.md) — 2 files, 8 items
- [x] [`backend/parser/brand`](backend_parser_brand.md) — 2 files, 8 items
- [x] [`backend/parser/chesttrap`](backend_parser_chesttrap.md) — 2 files, 7 items
- [x] [`backend/parser/curse`](backend_parser_curse.md) — 3 files, 9 items
- [x] [`backend/parser/dungeonprofile`](backend_parser_dungeonprofile.md) — 5 files, 23 items
- [x] [`backend/parser/egoitem`](backend_parser_egoitem.md) — 2 files, 30 items
- [x] [`backend/parser/flavour`](backend_parser_flavour.md) — 4 files, 13 items
- [x] [`backend/parser/gameconstants`](backend_parser_gameconstants.md) — 2 files, 32 items
- [x] [`backend/parser/grammars`](backend_parser_grammars.md) — 5 files, 60 items
- [x] [`backend/parser/hint`](backend_parser_hint.md) — 2 files, 4 items
- [x] [`backend/parser/history`](backend_parser_history.md) — 2 files, 5 items
- [x] [`backend/parser/itemobject`](backend_parser_itemobject.md) — 2 files, 6 items
- [x] [`backend/parser/monster`](backend_parser_monster.md) — 2 files, 16 items
- [x] [`backend/parser/monsterbase`](backend_parser_monsterbase.md) — 2 files, 5 items
- [x] [`backend/parser/monsterspell`](backend_parser_monsterspell.md) — 3 files, 9 items
- [x] [`backend/parser/names`](backend_parser_names.md) — 2 files, 5 items
- [x] [`backend/parser/objectbase`](backend_parser_objectbase.md) — 2 files, 9 items
- [x] [`backend/parser/objectproperty`](backend_parser_objectproperty.md) — 2 files, 25 items
- [x] [`backend/parser/pain`](backend_parser_pain.md) — 2 files, 6 items
- [x] [`backend/parser/pit`](backend_parser_pit.md) — 2 files, 5 items
- [x] [`backend/parser/playerclass`](backend_parser_playerclass.md) — 10 files, 28 items
- [x] [`backend/parser/playerproperty`](backend_parser_playerproperty.md) — 2 files, 6 items
- [x] [`backend/parser/playerrace`](backend_parser_playerrace.md) — 2 files, 5 items
- [x] [`backend/parser/playertimed`](backend_parser_playertimed.md) — 2 files, 10 items
- [x] [`backend/parser/projection`](backend_parser_projection.md) — 2 files, 10 items
- [x] [`backend/parser/quest`](backend_parser_quest.md) — 2 files, 12 items
- [x] [`backend/parser/realm`](backend_parser_realm.md) — 2 files, 6 items
- [x] [`backend/parser/roomprofile`](backend_parser_roomprofile.md) — 2 files, 6 items
- [x] [`backend/parser/shape`](backend_parser_shape.md) — 2 files, 6 items
- [x] [`backend/parser/slay`](backend_parser_slay.md) — 2 files, 6 items
- [x] [`backend/parser/summon`](backend_parser_summon.md) — 2 files, 6 items
- [x] [`backend/parser/terrainfeature`](backend_parser_terrainfeature.md) — 2 files, 8 items
- [x] [`backend/parser/trap`](backend_parser_trap.md) — 2 files, 6 items
- [x] [`backend/parser/vault`](backend_parser_vault.md) — 2 files, 17 items
- [x] [`backend/parser/visuals`](backend_parser_visuals.md) — 4 files, 13 items
- [x] [`backend/parser/world`](backend_parser_world.md) — 2 files, 4 items
- [x] [`channel`](channel.md) — 8 files, 20 items
- [x] [`channel/colour`](channel_colour.md) — 2 files, 17 items
- [x] [`channel/corechannel`](channel_corechannel.md) — 2 files, 8 items
- [x] [`channel/directories`](channel_directories.md) — 1 files, 29 items
- [x] [`channel/enums`](channel_enums.md) — 9 files, 47 items
- [x] [`channel/globals`](channel_globals.md) — 2 files, 15 items
- [x] [`channel/messages`](channel_messages.md) — 3 files, 20 items
- [ ] [`channel/messages/data`](channel_messages_data.md) — 22 files, 119 items
- [ ] [`channel/parser`](channel_parser.md) — 7 files, 68 items
- [ ] [`channel/strings`](channel_strings.md) — 1 files, 17 items
- [ ] [`channel/uichannel`](channel_uichannel.md) — 5 files, 14 items
- [ ] [`channel/utils`](channel_utils.md) — 6 files, 121 items
- [ ] [`channel/utils/combiners`](channel_utils_combiners.md) — 10 files, 78 items
- [ ] [`frontend`](frontend.md) — 2 files, 31 items
- [ ] [`frontend/colour`](frontend_colour.md) — 5 files, 32 items
- [ ] [`frontend/entries`](frontend_entries.md) — 4 files, 116 items
- [ ] [`frontend/entries/enums`](frontend_entries_enums.md) — 2 files, 16 items
- [ ] [`frontend/events`](frontend_events.md) — 3 files, 15 items
- [ ] [`frontend/globals`](frontend_globals.md) — 1 files, 8 items
- [ ] [`frontend/inputfromuser`](frontend_inputfromuser.md) — 2 files, 19 items
- [ ] [`frontend/screen`](frontend_screen.md) — 5 files, 151 items
- [ ] [`frontend/screen/enums`](frontend_screen_enums.md) — 2 files, 4 items
- [ ] [`frontend/screen/grid`](frontend_screen_grid.md) — 5 files, 36 items
- [ ] [`frontend/screen/handlers`](frontend_screen_handlers.md) — 3 files, 46 items
- [ ] [`frontend/screen/hooks`](frontend_screen_hooks.md) — 6 files, 25 items
- [ ] [`frontend/screen/splash`](frontend_screen_splash.md) — 1 files, 12 items
- [ ] [`frontend/sounds`](frontend_sounds.md) — 1 files, 5 items
- [ ] [`frontend/ui`](frontend_ui.md) — 4 files, 212 items
- [ ] [`frontend/ui/entry`](frontend_ui_entry.md) — 2 files, 36 items
- [ ] [`frontend/ui/entry/assembler`](frontend_ui_entry_assembler.md) — 2 files, 11 items
- [ ] [`frontend/ui/entry/assembler/helperfunctions`](frontend_ui_entry_assembler_helperfunctions.md) — 3 files, 28 items
- [ ] [`frontend/ui/entry/reader`](frontend_ui_entry_reader.md) — 1 files, 5 items
- [ ] [`frontend/ui/entrybase/assembler`](frontend_ui_entrybase_assembler.md) — 2 files, 6 items
- [ ] [`frontend/ui/entrybase/reader`](frontend_ui_entrybase_reader.md) — 1 files, 5 items
- [ ] [`frontend/ui/entryrenderer/assembler`](frontend_ui_entryrenderer_assembler.md) — 2 files, 6 items
- [ ] [`frontend/ui/entryrenderer/reader`](frontend_ui_entryrenderer_reader.md) — 1 files, 6 items
- [ ] [`frontend/ui/globals`](frontend_ui_globals.md) — 2 files, 22 items
- [ ] [`frontend/ui/output`](frontend_ui_output.md) — 1 files, 15 items
- [ ] [`frontend/ui/player`](frontend_ui_player.md) — 2 files, 31 items
- [ ] [`middle`](middle.md) — 3 files, 65 items
- [ ] [`middle/cave`](middle_cave.md) — 18 files, 531 items
- [ ] [`middle/cave/chunkbuilders`](middle_cave_chunkbuilders.md) — 11 files, 28 items
- [ ] [`middle/cave/enums`](middle_cave_enums.md) — 7 files, 41 items
- [ ] [`middle/cave/profiles/dungeon`](middle_cave_profiles_dungeon.md) — 4 files, 69 items
- [ ] [`middle/cave/profiles/room`](middle_cave_profiles_room.md) — 1 files, 22 items
- [ ] [`middle/cave/profiles/vault`](middle_cave_profiles_vault.md) — 1 files, 32 items
- [ ] [`middle/cave/roombuilders`](middle_cave_roombuilders.md) — 21 files, 55 items
- [ ] [`middle/cave/store`](middle_cave_store.md) — 1 files, 3 items
- [ ] [`middle/combat`](middle_combat.md) — 3 files, 40 items
- [ ] [`middle/combat/enums`](middle_combat_enums.md) — 3 files, 6 items
- [ ] [`middle/effect`](middle_effect.md) — 7 files, 125 items
- [ ] [`middle/enums`](middle_enums.md) — 10 files, 54 items
- [ ] [`middle/game`](middle_game.md) — 4 files, 41 items
- [ ] [`middle/game/enums`](middle_game_enums.md) — 4 files, 12 items
- [ ] [`middle/game/event`](middle_game_event.md) — 4 files, 43 items
- [ ] [`middle/game/event/birthhandlers`](middle_game_event_birthhandlers.md) — 1 files, 7 items
- [ ] [`middle/game/event/eventhandlers`](middle_game_event_eventhandlers.md) — 2 files, 21 items
- [ ] [`middle/game/event/projection`](middle_game_event_projection.md) — 4 files, 44 items
- [ ] [`middle/game/gameengine`](middle_game_gameengine.md) — 13 files, 152 items
- [ ] [`middle/game/gameengine/argumentdata`](middle_game_gameengine_argumentdata.md) — 7 files, 34 items
- [ ] [`middle/game/globals`](middle_game_globals.md) — 1 files, 115 items
- [ ] [`middle/game/globals/cached`](middle_game_globals_cached.md) — 1 files, 13 items
- [ ] [`middle/game/globals/data`](middle_game_globals_data.md) — 18 files, 218 items
- [ ] [`middle/game/globals/loaders`](middle_game_globals_loaders.md) — 7 files, 55 items
- [ ] [`middle/game/globals/registry`](middle_game_globals_registry.md) — 10 files, 299 items
- [ ] [`middle/gameinput`](middle_gameinput.md) — 4 files, 49 items
- [ ] [`middle/magic`](middle_magic.md) — 4 files, 59 items
- [ ] [`middle/monsters`](middle_monsters.md) — 23 files, 366 items
- [ ] [`middle/monsters/enums`](middle_monsters_enums.md) — 13 files, 63 items
- [ ] [`middle/numerics`](middle_numerics.md) — 6 files, 92 items
- [ ] [`middle/objects`](middle_objects.md) — 35 files, 1102 items
- [ ] [`middle/objects/enums`](middle_objects_enums.md) — 24 files, 201 items
- [ ] [`middle/player`](middle_player.md) — 32 files, 897 items
- [ ] [`middle/player/enums`](middle_player_enums.md) — 14 files, 70 items
- [ ] [`middle/strings`](middle_strings.md) — 3 files, 35 items
- [ ] [`middle/utils`](middle_utils.md) — 2 files, 18 items
- [ ] [`middle/utils/quit`](middle_utils_quit.md) — 2 files, 7 items
- [ ] [`unused`](unused.md) — 8 files, 49 items

## Last merge

- 6583 ticked boxes carried over onto matching items.
- 0 ticked items had no match in the new inventory (renamed, moved or deleted); their ticks were dropped.
- 36 ticked items matched but their outline or stamp dates have changed since they were ticked; the ticks were kept, so re-check these.

### Ticked but changed since

- channel_messages_data.md → EventDataInt.java → EventDataInt
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusView(PlayerStatusView)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.getPlayerStatusView()
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetView(PlayerCharSheetView)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.getPlayerCharSheetView()
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusMaxLevel(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusMaxExperience(long)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusArmourClass(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusCurrentStats(int\[\])
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetBodyCount(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusMaxDepth(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusTurn(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusTotalEnergy(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerStatusRestingEnergy(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetIsPlaying(boolean)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetRaceStatBonuses(int\[\])
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetClassStatBonuses(int\[\])
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetEquipStatBonuses(int\[\])
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetStatTop(int\[\])
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetStatUse(int\[\])
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetTotalWeight(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetWeightLimit(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetExpToLevel(long\[\])
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetExpFactor(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetHeight(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetWeight(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetAge(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetToA(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetMeleeToD(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetMeleeToH(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetMeleeSkill(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetShootSkill(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetMeleeDice(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetMeleeSides(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetnumBlows(int)
- channel_messages_data.md → PlayerEventStatusUpdate.java → PlayerEventStatusUpdate.updatePlayerCharSheetNumShots(int)
