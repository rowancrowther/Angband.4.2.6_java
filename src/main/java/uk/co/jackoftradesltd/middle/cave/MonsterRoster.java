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

package uk.co.jackoftradesltd.middle.cave;

import uk.co.jackoftradesltd.middle.Message;
import uk.co.jackoftradesltd.middle.game.GameWorld;
import uk.co.jackoftradesltd.middle.monsters.Monster;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * The monsters on one level, held by id and in processing order. It replaces C's fixed array
 * {@code c->monsters} and the three things that existed only because of it: the high-water mark
 * {@code c->mon_max} (read through {@code cave_monster_max()}), the slot allocator
 * {@code mon_pop()}, and {@code monster_index_move()}, which renumbered a monster to fill a hole.
 *
 * <p>In C the slot number does two jobs: it is the monster's identity (copied into squares, held
 * objects, the target and the packs) and its place in the processing order. Here the two are
 * separate. The id is the map key. {@link #add(Monster)} issues it once and never reuses it, and
 * nothing changes it, so nothing that stores an id ever needs repairing. The one exception is
 * {@link #put(int, Monster)}, which restores an id the caller chooses, even a freed one, so its
 * caller must not restore an id that is still stored somewhere. The order is the position of the
 * entry in the map's chain, which stays ascending by id until {@link #moveToFront(int)} or
 * {@link #swapPositions(int, int)} reorders it, or {@code put} is given ids out of ascending
 * order.
 *
 * <p>Deviations from C: the cap counts live monsters, where C's cap is on slot numbers so holes
 * count against it; there are no holes and no high-water mark; and {@code add} never reuses an
 * id, where C recycles a hole once the level is full.
 *
 * <p>What matches C is the size of the cap. C's slot 0 means "no monster" and is never handed out,
 * so a level of {@code level_monster_max} slots holds at most {@code level_monster_max - 1}
 * monsters. With {@code level-max:monsters:1024} that is 1023, and the 1024th {@code mon_pop()}
 * returns 0. The roster therefore refuses once it holds {@code capacity - 1} monsters, even though
 * Java has no slot 0 to leave empty.
 *
 * <p>The roster is a container only. It knows nothing of squares, packs, held objects or the
 * target, so those clean-ups are left to the caller. It never hands out its map: the list methods
 * return copies, so deleting a monster inside a loop over one is safe.
 *
 * <p>Class MonsterRoster coded on 261128, commented in full on 261128, re-commented on 261201
 * to say that {@code put} can restore a freed id and can leave the order out of id order, and
 * again on 261201 to record that the cap is {@code level-max:monsters} minus one, as in C.
 *
 * @author Rowan Crowther
 */
public final class MonsterRoster {
    /**
     * Every live monster, keyed by id. The key is the monster's identity and the position of the
     * entry in the map's chain is its place in the processing order, so the two cannot disagree.
     * Built with the plain constructor: an access-ordered map would move an entry to the tail on
     * every {@code get}, silently reshuffling the order on each lookup. Never handed out.
     *
     * <p>Field byId coded on 261128, commented in full on 261128.
     */
    private final LinkedHashMap<Integer, Monster> byId = new LinkedHashMap<>();
    /**
     * The size of C's monster array: the {@code level-max:monsters} game constant, C's
     * {@code z_info->level_monster_max}. Slot 0 is never used in C, so the roster holds at most
     * {@code capacity - 1} monsters, which is what {@link #add(Monster)} and
     * {@link #put(int, Monster)} test against. It limits live monsters, not slot numbers, so
     * unlike C a monster that has been removed frees its place at once.
     *
     * <p>Field capacity coded on 261128, commented in full on 261128, re-commented on 261201
     * for the slot-0 allowance.
     */
    private final int capacity;
    /**
     * The next id {@link #add(Monster)} will try. It starts at 1 (0 is never issued, as C reserves
     * it for "no monster") and only ever moves up, which is what keeps an id from being reused
     * after its monster is removed. It is always above every id in the map.
     *
     * <p>Field nextId coded on 261128, commented in full on 261128.
     */
    private int nextId = 1;
    
    /**
     * Create an empty roster for a level whose C array would have the given number of slots.
     * The roster holds one fewer monster than that, because C never uses slot 0.
     *
     * <p>Constructor MonsterRoster coded on 261128, commented in full on 261128, re-commented on
     * 261201 for the slot-0 allowance.
     *
     * @param capacity the slot count, normally {@code level-max:monsters}; the roster holds at
     *                 most {@code capacity - 1} live monsters
     */
    public MonsterRoster(int capacity) {
        this.capacity = capacity;
    }
    
    /**
     * Add a monster at the end of the processing order under a fresh id, and set the monster's
     * own index to match. This is the Java stand-in for C's {@code mon_pop()}, where a return of
     * 0 means no slot was available. Ids count up from 1 and are never reused. C's
     * {@code mon_pop()} only reserves the slot and bumps {@code mon_cnt}; the copy into the slot
     * and the write of {@code midx} belong to {@code place_monster()}, so the call to
     * {@code setMonIndex} here is that second step folded in.
     *
     * <p>Full means {@code capacity - 1} live monsters, as in C: with {@code level-max:monsters}
     * of 1024, C's slots run 1 to 1023, so the 1024th {@code mon_pop()} returns 0 and so does the
     * 1024th call here. A full roster also says "Too many monsters!" through
     * {@link #tooManyMonsters()}, as {@code mon_pop()} does, but only while the dungeon exists.
     *
     * <p>Method add coded on 261128, commented in full on 261128, re-commented on 261201 for the
     * slot-0 allowance and again on 261201 for the message.
     *
     * @param monster the monster to add, not {@code null}
     * @return the new id, at least 1, or 0 if the roster already holds {@code capacity - 1}
     *         monsters (nothing is changed)
     */
    public int add(Monster monster) {
        // Full: report it as C's mon_pop does, with 0, and change nothing
        if (byId.size() >= capacity - 1) {
            tooManyMonsters();
            return 0;
        }
        
        // Take the next id and move nextId on, so this id can never be issued again
        int monsterId = nextId++;

        // Guard only: nextId is always above every stored id (put keeps it so), so this loop
        // should never run. It skips a taken id rather than overwrite a monster.
        while (byId.containsKey(monsterId)) {
            monsterId = nextId++;
        }
        
        // Tell the monster its id, then append it: the new entry goes at the end of the chain
        monster.setMonIndex(monsterId);
        byId.put(monsterId, monster);
        return monsterId;
    }
    
    /**
     * Say "Too many monsters!" as a game message, if a dungeon level exists. This is the
     * {@code msg("Too many monsters!")} that C's {@code mon_pop()} makes when it finds no free
     * slot, guarded there by {@code if (character_dungeon)}: while a level is being generated the
     * flag is false and C says nothing. {@link Message#message(String, Object...)} logs the text
     * and signals the front end, then returns, so the game carries on and {@link #add(Monster)}
     * answers 0, as C returns 0 from {@code mon_pop()}. Only {@code add} calls it: C's restore
     * path never reaches {@code mon_pop()}, so a refused {@link #put(int, Monster)} stays
     * silent.
     *
     * <p>Method tooManyMonsters coded on 261201, commented in full on 261201.
     */
    private void tooManyMonsters() {
        if (GameWorld.hasCharacterDungeon())
            Message.message("Too many monsters!");
    }
    
    /**
     * Add a monster under an id the caller chooses, at the end of the processing order, and set
     * the monster's own index to match. It is for tests, the future {@code chunk_copy} and the
     * save-file loader, which need to restore known ids; ordinary play uses {@link #add(Monster)}.
     * C has no counterpart, because there the slot is the id.
     *
     * <p>It refuses, changing nothing, when the roster already holds {@code capacity - 1}
     * monsters (the same fullness as {@link #add(Monster)}), when the id is already taken, or
     * when the id is below 1. The id itself is not checked against the cap, as C's slot would be.
     * On success {@code nextId} is raised past the id, so a later
     * {@link #add(Monster)} cannot issue it. Entries are appended in call order, so putting ids out
     * of ascending order leaves the processing order out of id order too.
     *
     * <p>Method put coded on 261128, commented in full on 261128, re-commented on 261201 for the
     * slot-0 allowance.
     *
     * @param monsterId the id to store the monster under
     * @param monster   the monster to store, not {@code null}
     * @return {@code true} if the monster was stored, {@code false} if it was refused
     */
    public boolean put(int monsterId, Monster monster) {
        if (byId.size() >= capacity - 1)
            return false;
        if (byId.containsKey(monsterId))
            return false;
        if (monsterId < 1)
            return false;
        
        // Raise nextId past this id, never lower it: a low id put into a roster with gaps
        // above it must not make add reissue an id that was used and freed
        nextId = Math.max(nextId, monsterId + 1);
        
        monster.setMonIndex(monsterId);
        byId.put(monsterId, monster);
        
        return true;
    }
    
    /**
     * Take a monster out of the roster. The entries either side of it in the processing order
     * close up, and {@link #add(Monster)} never issues the id again ({@link #put(int, Monster)}
     * can, so its caller must not restore an id that is still stored elsewhere). Only the roster
     * is touched: the square the monster stood on, its pack, any object it held and the target
     * are the caller's to clear.
     *
     * <p>Method remove coded on 261128, commented in full on 261128, re-commented on 261201 to
     * say that {@code put} can restore a freed id.
     *
     * @param monsterId the id to remove
     * @return the monster that was removed, or {@code null} if the id is absent (nothing changes)
     */
    public Monster remove(int monsterId) {
        return byId.remove(monsterId);
    }
    
    /**
     * Look a monster up by id. This is the lookup behind C's {@code cave_monster()}. It never
     * changes the processing order, and no id of 0 or below is ever stored, so those answer
     * {@code null} like any other id that is not present. C answers {@code NULL} only for an
     * index of 0 or below; for any positive index it returns the slot, even an emptied one whose
     * {@code race} is {@code NULL}. Here a removed monster has no slot, so it answers {@code null}
     * where C answers an empty record.
     *
     * <p>Method get coded on 261128, commented in full on 261128, re-commented on 261201 for the
     * emptied slot.
     *
     * @param monsterId the id to look up
     * @return the monster, or {@code null} if there is none under that id
     */
    public Monster get(int monsterId) {
        return byId.get(monsterId);
    }
    
    /**
     * Whether a monster is stored under this id. A loop over a snapshot uses it to skip a monster
     * that was removed after the snapshot was taken, as C's sweep skips an emptied slot.
     *
     * <p>Method contains coded on 261128, commented in full on 261128.
     *
     * @param monsterId the id to test
     * @return {@code true} if the roster holds a monster under that id
     */
    public boolean contains(int monsterId) {
        return byId.containsKey(monsterId);
    }
    
    /**
     * The number of monsters in the roster. This is C's {@code c->mon_cnt}; there is no
     * high-water mark to differ from it.
     *
     * <p>Method size coded on 261128, commented in full on 261128.
     *
     * @return the live monster count
     */
    public int size() {
        return byId.size();
    }
    
    /**
     * A snapshot of the monsters in processing order, the head of the chain first. It is a copy
     * that cannot be modified and is not affected by a later {@link #add(Monster)} or
     * {@link #remove(int)}, so a caller may remove monsters while looping over it. A monster
     * added during such a loop is not seen.
     *
     * <p>Method inOrder coded on 261128, commented in full on 261128.
     *
     * @return the monsters, ascending by id unless the order has been changed
     */
    public List<Monster> inOrder() {
        // stream().toList() copies the values, so the snapshot is detached from the map. The
        // wrapper only makes the read-only promise explicit.
        return Collections.unmodifiableList(byId.values().stream().toList());
    }
    
    /**
     * A snapshot of the monsters in the opposite order, the tail of the chain first. This is the
     * direction of C's {@code process_monsters()} sweep, which walks the slots from
     * {@code cave_monster_max - 1} down to 1, so the head of the chain is visited last. The
     * snapshot has the same guarantees as {@link #inOrder()}.
     *
     * <p>Method inReverseOrder coded on 261128, commented in full on 261128.
     *
     * @return the monsters, most recently added first unless the order has been changed
     */
    public List<Monster> inReverseOrder() {
        // Copy first, then reverse the copy; the map itself is never reversed or exposed
        return Collections.unmodifiableList(byId.values().stream().toList().reversed());
    }
    
    /**
     * Move one monster to the head of the processing order, leaving every other monster in its
     * old relative order. Ids do not change. This is one reading of C's single combat effect,
     * {@code effect_handler_SINGLE_COMBAT()} in {@code effect-handler-attack.c}, which puts the
     * targeted monster in slot 1: the reading for when slot 1 is empty. When slot 1 is occupied
     * C exchanges two monsters, which is {@link #swapPositions(int, int)}; the previous first
     * monster ends up second here and in the target's old place there. The head is visited last
     * by the reverse sweep. C also does nothing when the target is already in slot 1, which
     * here is a move of the head to the head: the order does not change.
     *
     * <p>Method moveToFront coded on 261128, commented in full on 261128, re-commented on 261201
     * to name the C effect and again on 261201 to add the already-first case.
     *
     * @param monsterId the id of the monster to move; an absent id is ignored
     */
    public void moveToFront(int monsterId) {
        if (byId.containsKey(monsterId)) {
            Monster monster = byId.get(monsterId);
            // putFirst on a key already present relocates that entry to the head. The absent-id
            // check above matters: on an absent key putFirst would insert a new entry instead,
            // bypassing the cap and nextId.
            byId.putFirst(monsterId, monster);
        }
    }
    
    /**
     * Exchange the processing positions of two monsters. Ids do not change and every
     * {@link #get(int)} answers as before; only the order differs. This is the other reading of
     * C's single combat effect, {@code effect_handler_SINGLE_COMBAT()} (see
     * {@link #moveToFront(int)}), the one for when both slots are occupied: C's three
     * {@code monster_index_move()} calls exchange the two slots. The chain can only append, so it
     * is rebuilt: O(n) for at most {@code level-max:monsters} entries, on a rare effect.
     *
     * <p>Method swapPositions coded on 261128, commented in full on 261128, re-commented on
     * 261201 to name the C effect.
     *
     * @param idA the id of one monster
     * @param idB the id of the other; if either id is absent, or they are the same, nothing changes
     */
    public void swapPositions(int idA, int idB) {
        if ((byId.containsKey(idA) && byId.containsKey(idB)) && idA != idB) {
            // Copy the ids in chain order; the list is where the swap is worked out
            List<Integer> idSet = new ArrayList<>(byId.keySet());
            int indexA = idSet.indexOf(idA);
            int indexB = idSet.indexOf(idB);
            
            // swap takes positions, not ids, hence the two indexOf lookups above
            Collections.swap(idSet, indexA, indexB);
            
            // Rebuild the chain: taking each monster out and putting it straight back appends it
            // at the tail, so doing that for every id in the new order leaves the chain in that
            // order. Nothing can throw between a remove and its put, so no monster is lost.
            for (int id : idSet) {
                Monster monster = remove(id);
                byId.put(id, monster);
            }
        }
    }
}
