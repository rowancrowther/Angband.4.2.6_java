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

package uk.co.jackoftradesltd.middle.objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.enums.GameEventType;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.Message;
import uk.co.jackoftradesltd.middle.enums.DamageAspect;
import uk.co.jackoftradesltd.middle.enums.ElementInfoEnum;
import uk.co.jackoftradesltd.middle.game.NameCreator;
import uk.co.jackoftradesltd.middle.game.gameengine.GameEngine;
import uk.co.jackoftradesltd.middle.game.gameengine.GameState;
import uk.co.jackoftradesltd.middle.game.globals.GameConstants;
import uk.co.jackoftradesltd.middle.game.globals.loaders.MiscDataLoader;
import uk.co.jackoftradesltd.middle.game.globals.registry.MiscRegistry;
import uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry;
import uk.co.jackoftradesltd.middle.numerics.RandomValueUtils;
import uk.co.jackoftradesltd.middle.objects.enums.*;
import uk.co.jackoftradesltd.middle.player.EquipSlot;
import uk.co.jackoftradesltd.middle.player.Player;
import uk.co.jackoftradesltd.middle.player.PlayerCalcs;
import uk.co.jackoftradesltd.middle.player.PlayerKnowledge;
import uk.co.jackoftradesltd.middle.player.enums.PlayerOptionEnum;
import uk.co.jackoftradesltd.middle.player.enums.RandnameType;
import uk.co.jackoftradesltd.middle.utils.ControlUtils;

import java.util.*;

/**
 * Free-standing helper routines for the object/inventory subsystem — the port's landing spot for
 * the gear-management corners of C's {@code obj-gear.c}, the kind-lookup, flavour and artifact-marker
 * helpers of {@code obj-util.c}, {@code object_prep} from {@code obj-make.c}, the slay, brand and
 * curse merges of {@code obj-slays.c} and {@code obj-curse.c}, and the flag and element knowledge
 * checks of {@code obj-knowledge.c}. The routines still stubbed also name {@code obj-desc.c}.
 *
 * <p>Static methods that act on objects and the player's pack without belonging to any one object's
 * data model. C reaches the player through a global and so needs no argument for it; the port has
 * no such global, which is why every method here takes the {@link Player} it works on as its first
 * parameter rather than reading one off {@code this}.
 *
 * <p><b>Where these came from.</b> The gear routines — {@link #combinePack} and the capacity
 * arithmetic beneath it, the four slot lookups, {@link #gearInsertEnd}, {@link #gearToLabel} and
 * {@link #isCarried} — were first written as instance methods on {@link Player}, following C's
 * habit of hanging anything that touches {@code p->gear} off the player. They have since moved
 * here, to sit with the objects they manipulate rather than with the player who happens to own
 * them, and became static in the process. Their neighbours moved at the same time and for the same
 * reason: the inventory and equipment rebuild to {@link PlayerCalcs}, the learning routines to
 * {@link PlayerKnowledge}. Anything that still reads as though it lives on the player is a
 * leftover of that move rather than a description of where the code is now.
 *
 * <p><b>Gear order.</b> C's {@code p->gear} runs from head to tail: {@code pile_insert} adds at the
 * head and {@code gear_insert_end} at the tail. {@link Pile} stores that list in the same order,
 * with the head at index 0 and the tail at the last index, so its {@code insertEnd} is an
 * {@code addLast} and appending never moves an earlier position. A routine here that must visit
 * the gear in C's order therefore walks {@code getIterator()}, as {@link #packSlotsUsed} does, or
 * counts its indices up from 0, as {@link PlayerCalcs#calcInventory} does; {@link #combinePack}
 * counts down from the last index because C starts at the tail.
 *
 * <p><b>Status:</b> every routine here is ported except {@link #packOverflow},
 * {@link #equipLearnAfterTime} and {@link #doCurseEffect}, which are still the stubs landed to
 * unblock the game loop, and each says so for itself. The item-description stub that used to be
 * listed here as {@code objectDesc} is now {@link ItemObject#description}.
 *
 * <p>Class ObjectUtils commented in full on 261007, stale {@code Player.slotByName()} example
 * removed on 261007, stale {@code objectDesc} reference corrected on 261017.
 *
 * @author Rowan Crowther
 */
public class ObjectUtils {
    /**
     * Logger for this class. {@link #slotByName}, {@link #quiverAbsorbNum} and
     * {@link #flavourAssignRandom} write their data-error and impossible-state failures here before
     * they throw or quit, where C asserts or calls {@code quit_fmt}.
     *
     * <p>Field logger commented in full on 261005.
     */
    private final static Logger logger = LogManager.getLogger();

    /**
     * How many scroll titles {@link #flavourInit} generates, the port of {@code MAX_TITLES} in
     * {@code obj-util.h}. It sizes {@link #scrollAdj}, so it is also the first scroll sval that
     * {@link #flavourAssignRandom} could index past the end with.
     *
     * <p>Field MAX_TITLES commented in full on 261005.
     */
    private static final int MAX_TITLES = 50;

    /**
     * The size of one title buffer in C, where {@code scroll_adj} in {@code obj-util.c} is declared
     * {@code [MAX_TITLES][18]} - eighteen bytes, the terminating NUL included. Java strings have no
     * NUL, so the figure is kept only for the arithmetic: {@link #flavourInit} stops adding words
     * once the length so far plus the next word reaches this value less three, which holds a title to
     * 14 letters plus its two quotes.
     *
     * <p>Field maxTitleLength commented in full on 261005.
     */
    private static final int maxTitleLength = 18;

    /**
     * This game's scroll titles, each with its quotes, indexed from zero. {@link #flavourInit} fills
     * every entry, and {@link #flavourAssignRandom} copies one onto a scroll flavour, picking it by
     * the scroll kind's sval. It is the port of C's static {@code scroll_adj}, so there is one set
     * per JVM, and every entry is {@code null} until the first {@code flavourInit} has run.
     *
     * <p>Field scrollAdj commented in full on 261005.
     */
    private static String[] scrollAdj;

    static {
        // One slot per title, as C's static scroll_adj array; flavourInit fills them
        scrollAdj = new String[MAX_TITLES];
    }

    /**
     * Drops an item when the pack holds more than it can carry — the port of C's
     * {@code pack_overflow} ({@code obj-gear.c}).
     *
     * <p>C returns at once unless {@code pack_slots_used} exceeds {@code carry-cap:pack-size}. When it
     * does, it disturbs the player and says "Your pack overflows!". It then takes the item named, or
     * the last occupied inventory slot when none is, describes it, excises it from the gear and drops
     * it near the player. Last come the "You drop" and "You no longer have" messages and the notice,
     * update and redraw passes.
     *
     * <p><b>Stub:</b> not yet implemented — takes no action until the gear subsystem is ported, so an
     * over-full pack is left over-full.
     *
     * <p>Function packOverflow coded before 261005 as a stub, commented in full on 261005.
     *
     * @param object the specific item to overflow, or {@code null} to overflow the last pack slot as
     *               C does with {@code pack_overflow(NULL)}
     */
    public static void packOverflow(ItemObject object) {
        // Stub class TODO: implement
    }

    /**
     * Learns the flags that only show themselves after an item has been worn for a while — the port
     * of C's {@code equip_learn_after_time} ({@code obj-knowledge.c}).
     *
     * <p>C first builds the mask of "timed" flags the player does not yet know, and returns if there
     * are none. Then, for every worn item, it takes the timed flags that item carries and learns each
     * one, printing the flag's message first if the rune was not already known. It also lets the
     * item's curses reveal their timed flags, and, if the item is not yet fully known, marks its
     * known half as having had its chance to show all of them.
     *
     * <p><b>Stub:</b> not yet implemented — takes no action until the knowledge subsystem is ported,
     * so nothing is learnt from long wear.
     *
     * <p>Function equipLearnAfterTime coded before 261005 as a stub, commented in full on 261005.
     *
     * @param player the player whose equipment is checked
     */
    public static void equipLearnAfterTime(Player player) {
        // Stub class TODO: implement
    }

    /**
     * Fire a curse's effect against the player, as the source item's curse timeout expires. The
     * port of C's {@code do_curse_effect} ({@code obj-curse.c}); the returned flag drives
     * whether the player then learns the curse's identity.
     *
     * <p>Takes the curse and the item, and nothing else. The curse's per-object
     * {@link CurseData} is not wanted: the effect is a property of the curse itself, read from the
     * template's own object ({@code curse->obj->effect} and its message), while the timeout that
     * brought us here has already been dealt with by the caller. C's signature is the same shape,
     * taking a curse index rather than the instance data.
     *
     * <p>C also notes whether the player already knows the curse, picks a random direction from 1 to
     * 8 that skips 5, prints the curse's effect message if it has one, runs the effect with the item
     * as its source, copies the curse object's effect onto its known half, and disturbs the player.
     *
     * <p>The return is a discovery, not a success: it reports whether something happened that the
     * player was not already expecting, which is what makes a previously unknown curse worth
     * revealing. C computes it as {@code !was_aware && ident}.
     *
     * <p><b>Stub:</b> not yet implemented, awaiting the effect runtime; reports {@code false}
     * (nothing happened, so the curse is not revealed).</p>
     *
     * <p>Function doCurseEffect coded before 260817, retyped from taking a {@code CurseEntry} on
     * 260817, commented in full on 261005.
     *
     * @param curse the curse whose effect is firing
     * @param item  the worn item the curse is attached to (the effect's source)
     * @return {@code true} if the effect did something the player would notice
     */
    public static boolean doCurseEffect(Curse curse, ItemObject item) {
        // Stub class TODO: implement
        return false;
    }

    /**
     * Merges every pair of stacks in the gear that can share a slot - the port of C's
     * {@code combine_pack} ({@code obj-gear.c}). Walks the gear from its tail towards its head, and
     * for each stack looks at the stacks nearer the head, starting with the head itself, for one that
     * will take it whole; failing that, for one that will take part of it. The stack nearer the head
     * is always the one that absorbs, so it is the one that survives a whole merge and the one that
     * is filled up in a partial one.
     *
     * <p>A whole merge, through {@link ItemObject#objectAbsorb}, removes the absorbed stack from
     * both {@code gear} and {@code gearKnown} and is announced to the player. A partial merge,
     * through {@link ItemObject#objectAbsorbPartial}, only shifts counts between two stacks that
     * both survive; C leaves that unannounced on the grounds that shuffling items between stacks
     * is not interesting to read about.
     *
     * <p>Both loops are indexed rather than iterators, and they run in the order C does. The head
     * is index 0 and the tail is the last index, so the outer index counts down from the last index
     * to 0 and the inner one counts up from 0 to {@code outerIndex - 1}, which is C's stop at
     * {@code obj1}. C saves {@code obj1->prev} before merging because {@code object_absorb} unlinks
     * the absorbed object; the port needs no such trick. A whole merge removes the stack at
     * {@code outerIndex}, which only moves stacks at higher indexes, so the next stack to visit is
     * at {@code outerIndex - 1} either way and the index always steps down, as C moves on to
     * {@code prev} after a merge or a miss.
     *
     * <p>The known objects are absorbed and unlinked before the real ones, so that
     * {@link ItemObject#objectAbsorb} is never handed a stack whose {@code known} half has already
     * gone. The {@code setNumber} calls afterwards - one after a whole merge, two after a partial
     * one - copy each real stack's count onto its known half, as C's "Ensure numbers align" lines
     * do. C's own comment says they should not be necessary, and in the port they should never
     * change anything.
     *
     * <p>A stack with no kind is skipped, as either stack of a pair, where C asserts it never occurs.
     * A money stack is likewise skipped as the outer stack, where C asserts the same.
     *
     * <p>Function combinePack coded on 260822, commented in full on 261007, moved here from
     * {@link Player} and made static on 260901, walk direction and index advance corrected on
     * 261005, count-alignment note corrected on 261007, loop directions rewritten for the head-at-0
     * pile on 261202.
     *
     * @param player the player whose gear is to be combined
     */
    public static void combinePack(Player player) {
        ItemObject item1;
        ItemObject item2;
        boolean displayMessage = false;
        boolean displayRepeat = false;
        ObjectStackEnum stackMode2;

        int outerIndex = player.getGear().size() - 1;
        while (outerIndex >= 0) {
            item1 = player.getGear().get(outerIndex);
            
            if (item1.getKind() == null) {
                outerIndex--;
                continue;
            }
            if (item1.gettValue().isMoney()) {
                outerIndex--;
                continue;
            }

            // use an indexed for loop to ensure that we stop at item1
            for (int innerIndex = 0; innerIndex < outerIndex; innerIndex++) {
                item2 = player.getGear().get(innerIndex);
                stackMode2 = item2.objectIsInQuiver(player) ? ObjectStackEnum.OSTACK_QUIVER
                        : ObjectStackEnum.OSTACK_PACK;

                if (item2.getKind() == null) continue;

                // Are item1 & item2 mergeable?
                Flag<ObjectStackEnum> stackModes = new Flag<>(ObjectStackEnum.class);
                stackModes.on(stackMode2);
                if (item2.mergeable(item1, stackModes)) {
                    displayMessage = true;
                    displayRepeat = true;
                    item2.getKnown().objectAbsorb(item1.getKnown());
                    // Ensure we drop the item from gearKnown before we drop it from here
                    ItemObject knownObject = item1.getKnown();
                    if (knownObject != null) {
                        player.getGearKnown().removeIf(knownObject);
                        knownObject.nullKnown();
                    }
                    player.getGear().remove(outerIndex);
                    item1.nullKnown();
                    item2.objectAbsorb(item1);

                    // Ensure numbers align - shouldn't be necessary, but just in case
                    item2.getKnown().setNumber(item2.getNumber());

                    break;
                } else {
                    ObjectStackEnum stackMode1 = item1.objectIsInQuiver(player) ? ObjectStackEnum.OSTACK_QUIVER
                            : ObjectStackEnum.OSTACK_PACK;
                    Flag<ObjectStackEnum> modes1 = new Flag<>(ObjectStackEnum.class);
                    Flag<ObjectStackEnum> modes2 = new Flag<>(ObjectStackEnum.class);
                    modes1.on(stackMode1);
                    modes2.on(stackMode2);
                    if (invenCanStackPartial(player, item2, item1, modes2, modes1)) {
                        // Don't display a message for this case: shuffling
                        // items between stacks isn't interesting to the
                        // player.
                        item2.getKnown().objectAbsorbPartial(item1.getKnown(), modes2, modes1);
                        item2.objectAbsorbPartial(item1, modes2, modes1);

                        // Ensure numbers allign - shouldn't be necessary, but just in case
                        item2.getKnown().setNumber(item2.getNumber());
                        item1.getKnown().setNumber(item1.getNumber());

                        break;
                    }
                }
            }

            outerIndex--;
        }

        PlayerCalcs.calcInventory(player);

        // Redraw gear
        GameEngine.getEventsBusHandler().eventSignal(GameEventType.EVENT_INVENTORY);
        GameEngine.getEventsBusHandler().eventSignal(GameEventType.EVENT_EQUIPMENT);

        // Message
        if (displayMessage) {
            Message.message("You combine some items in your pack.");

            // Stop "repeat last command" from working if a stack was completely
            // combined with another.
            if (displayRepeat) GameState.getCommandQueue().disableRepeat();
        }
    }

    /**
     * Tests whether at least one item could be moved from {@code item2} onto {@code item1} - the
     * port of C's {@code inven_can_stack_partial} ({@code obj-gear.c}).
     *
     * <p>The two stacks are not interchangeable. {@code item1} is the leading stack, the one whose
     * count the caller means to maximize, and only {@code stackMode1} opens the quiver branch
     * below; passing the pair the other way round asks a different question.
     *
     * <p>Stackability is settled first by {@link ItemObject#objectStackable}. Then, unless either
     * mode says {@code OSTACK_STORE} - stores have no capacity limits - the numbers have to allow
     * it:
     *
     * <ul>
     *   <li>a quiver stack is capped per slot at {@code carry-cap:quiver-slot-size}, divided by
     *       {@code carry-cap:thrown-quiver-mult} for anything that is not ammunition, and is
     *       refused outright when it already sits at that cap;</li>
     *   <li>a quiver stack being fed from outside the quiver is additionally put through
     *       {@link #quiverAbsorbNum}, to check the quiver as a whole has room. That second check
     *       exists only to avoid combining a stack that {@link PlayerCalcs#calcInventory} would then have to
     *       split apart again;</li>
     *   <li>a pack stack is capped at its kind's {@code max_stack}.</li>
     * </ul>
     *
     * <p>C tests the second bullet with {@code mode2 & ~OSTACK_QUIVER}, which is true for any mode
     * that has a bit other than quiver set. The port asks the same question through
     * {@link Flag#hasOtherThan}, which answers whether {@code stackMode2} still has a flag left once
     * {@code OSTACK_QUIVER} is taken away, so the two agree for every mode set, the empty one
     * (false in both) and quiver together with another bit (true in both) included.
     *
     * <p>The count handed back by {@link #quiverAbsorbNum} for the free pack slots is read and not
     * used again, as in C.
     *
     * <p>Function invenCanStackPartial coded on 260822, commented in full on 261007, moved here
     * from {@link Player} and made static on 260901, mode test rewritten to follow
     * {@link Flag#hasOtherThan} on 261007.
     *
     * @param player     the player whose pack and quiver capacity the numbers are checked against
     * @param item1      the leading stack, the one that is to grow
     * @param item2      the stack that would be drawn from
     * @param stackMode1 the stacking rules in force for {@code item1}
     * @param stackMode2 the stacking rules in force for {@code item2}
     * @return {@code true} if a partial absorb would move at least one item
     */
    private static boolean invenCanStackPartial(Player player, ItemObject item1, ItemObject item2, Flag<ObjectStackEnum> stackMode1,
                                                Flag<ObjectStackEnum> stackMode2) {
        Flag<ObjectStackEnum> combinedModes = new Flag<>(ObjectStackEnum.class);
        combinedModes.copyFrom(stackMode1);
        combinedModes.union(stackMode2);

        // Quick fail
        if (!item1.objectStackable(item2, combinedModes)) {
            return false;
        }

        // Now verifying numbers
        // Leading stack, item1, has to have its count maximized
        if (!combinedModes.has(ObjectStackEnum.OSTACK_STORE)) {
            // Quiver has stricter limits
            if (stackMode1.has(ObjectStackEnum.OSTACK_QUIVER)) {
                int quiverLimit = GameConstants.getCarryCapQuiverSlotSize() /
                        (item1.gettValue().isAmmo() ? 1 : GameConstants.getCarryCapThrownQuiverMult());

                // Are we already at the limit?
                if (item1.getNumber() == quiverLimit) return false;

                // Checked per-stack limits - if trying to move
                // items to the quiver, also check the overall
                // quiver limits to avoid combining and then
                // splitting in calcInventory()
                if (stackMode2.hasOtherThan(ObjectStackEnum.OSTACK_QUIVER)) {
                    int numFreeSlots = GameConstants.getCarryCapPackSize() -
                            packSlotsUsed(player);
                    int numToQuiver = 0;

                    SplitBetweenPackAndQuiver inSplit = new SplitBetweenPackAndQuiver(numToQuiver, numFreeSlots);
                    SplitBetweenPackAndQuiver outSplit = quiverAbsorbNum(player, item2, inSplit);
                    numToQuiver = outSplit.numToQuiver();
                    numFreeSlots = outSplit.noToPack();

                    if (numToQuiver <= 0) return false;
                }
            } else if (item1.getNumber() == item1.getKind().getBase().getMaxStack()) {
                // No reason to combine if we are already at the limit
                return false;
            }
        }

        return true;
    }

    /**
     * Works out how many of {@code item} the quiver could take, and how many of the offered pack
     * slots that would cost - the port of C's {@code quiver_absorb_num} ({@code obj-gear.c}).
     *
     * <p>Anything that is neither ammunition nor {@code OF_THROWING} cannot go in the quiver at
     * all, and is answered with nothing to the quiver and the offered pack slots handed back
     * untouched.
     *
     * <p>Otherwise the quiver is walked slot by slot, accumulating two figures: {@code quiverCount},
     * the total the quiver already holds in slot-size units, and {@code spaceFree}, the room this
     * particular object could use. A slot that stacks with {@code item} contributes its unused
     * remainder. An empty slot contributes a whole slot, but only if the object is ammunition or
     * this is the slot the object's inscription asks for - a thrown weapon may only go where it
     * prefers. A slot holding something else that could itself move elsewhere counts as displaced,
     * and its room is available only if some other slot is empty for the displaced pile to move
     * into, which is what the {@code displaces && numEmpty != 0} test at the foot enforces.
     *
     * <p>The room found is then trimmed to what the pack will pay for. Quiver slots are charged to
     * the pack a slot at a time, so only the part-used slot at the top of the quiver is free; every
     * further slot has to come out of {@code noToPack}. The multiplier makes a thrown weapon cost
     * {@code carry-cap:thrown-quiver-mult} times its count.
     *
     * <p>C passes {@code n_add_pack} and {@code n_to_quiver} by address and writes back through
     * them. The port cannot take an address, so the pair travels in and out as a
     * {@link SplitBetweenPackAndQuiver}.
     *
     * <p>C asserts that no slot holds more than a slot's worth; the port throws instead, because a
     * sentinel return value here would be read by the caller as an ordinary "the quiver is full".
     *
     * <p>Function quiverAbsorbNum coded on 260822, commented in full on 260824, moved here from
     * {@link Player} and made static on 260901.
     *
     * @param player  the player whose quiver is being offered the object
     * @param item    the object being offered to the quiver
     * @param splitIn the maximum number of extra pack slots the quiver may take, in
     *                {@code noToPack}; {@code numToQuiver} is not read
     * @return the number that can go to the quiver, and the offered pack slots left unspent
     */
    private static SplitBetweenPackAndQuiver quiverAbsorbNum(Player player, ItemObject item, SplitBetweenPackAndQuiver splitIn) {
        int numAddPack = splitIn.noToPack();
        int numToQuiver = splitIn.numToQuiver();

        boolean ammo = item.gettValue().isAmmo();
        int quiverCount = 0;
        int spaceFree = 0;
        int numEmpty = 0;
        int currentSlot = -1;

        if (ammo || item.hasFlag(ObjectFlag.OF_THROWING)) {
            int desiredSlot = preferredQuiverSlot(player, item);
            boolean displaces = false;

            for (ItemObject quiverItem : player.getPlayerUpkeep().getQuiver()) {
                currentSlot++;

                if (quiverItem != null) {
                    int mult = quiverItem.gettValue().isAmmo() ? 1 : GameConstants.getCarryCapThrownQuiverMult();

                    quiverCount += quiverItem.getNumber() * mult;
                    Flag<ObjectStackEnum> stackFlags = new Flag<>(ObjectStackEnum.class);
                    stackFlags.on(ObjectStackEnum.OSTACK_PACK);
                    if (quiverItem.objectStackable(item, stackFlags)) {
                        if (quiverItem.getNumber() * mult > GameConstants.getCarryCapQuiverSlotSize()) {
                            String message = "Cannot assign that many items (" + quiverItem.getNumber() * mult
                                    + ") in a quiver slot";
                            logger.error(message);
                            throw new RuntimeException(message);
                        }
                        spaceFree += GameConstants.getCarryCapQuiverSlotSize() - quiverItem.getNumber() * mult;
                    } else if (desiredSlot == currentSlot && preferredQuiverSlot(player, quiverItem) != currentSlot) {
                        // The object to be added prefers to go in this slot,
                        // but it's occupied by another object that could be
                        // displaced to a different quiver slot, if one is
                        // available.
                        displaces = true;
                        if (quiverItem.getNumber() * mult > GameConstants.getCarryCapQuiverSlotSize()) {

                            String message = "Cannot assign that many items (" + quiverItem.getNumber() * mult
                                    + ") in a quiver slot";
                            logger.error(message);
                            throw new RuntimeException(message);
                        }
                        // Avoid double counting in the ammo case since the
                        // empty slot, if any, for the displaced stack is
                        // treated as fully available.
                        if (ammo)
                            spaceFree += GameConstants.getCarryCapQuiverSlotSize() - quiverItem.getNumber() * mult;
                        else
                            spaceFree += GameConstants.getCarryCapQuiverSlotSize();
                    }
                } else {
                    numEmpty++;
                    // Ammo can fit in any empty slot, non-ammo thrown items
                    // are restricted to their preferred slots
                    if (ammo || desiredSlot == currentSlot)
                        spaceFree += GameConstants.getCarryCapQuiverSlotSize();
                }
            }

            // Only possible to add if there is space in the quiver and either
            // are displacing a pile with an empty quiver slot avaialble for it
            // or are not displacing a pile at all.
            if (spaceFree != 0 && ((displaces && numEmpty != 0) || !displaces)) {
                int mult = ammo ? 1 : GameConstants.getCarryCapThrownQuiverMult();

                // When quiver count % quiver slot size is zero, adding 
                // anything will require a pack slot
                int remainder = quiverCount % GameConstants.getCarryCapQuiverSlotSize();
                int limitFromPack = remainder != 0 ? GameConstants.getCarryCapQuiverSlotSize() - remainder : 0;

                if (numAddPack > 0)
                    limitFromPack += numAddPack * GameConstants.getCarryCapQuiverSlotSize();

                spaceFree = Math.min(spaceFree, limitFromPack);
                numToQuiver = Math.min(item.getNumber(), spaceFree / mult);
                numAddPack -= (numToQuiver * mult + GameConstants.getCarryCapQuiverSlotSize() - 1 - remainder)
                        / GameConstants.getCarryCapQuiverSlotSize();
                SplitBetweenPackAndQuiver outgoing = new SplitBetweenPackAndQuiver(numToQuiver, numAddPack);
                return outgoing;
            }
        }

        // Not suitable for the quiver or no space
        SplitBetweenPackAndQuiver outgoing = new SplitBetweenPackAndQuiver(0, numAddPack);
        return outgoing;
    }

    /**
     * Reads the quiver slot an object's inscription asks for - the port of C's
     * {@code preferred_quiver_slot} ({@code obj-gear.c}).
     *
     * <p>The inscription is scanned for an {@code @} followed by the fire or throw command key and
     * a digit, so {@code @f1} asks for slot 1. The fire key is {@code f}, or {@code t} under the
     * roguelike keyset; the throw key is {@code v} either way. Only ammunition and
     * {@code OF_THROWING} objects are considered.
     *
     * <p>The scan restarts from each {@code @} in turn rather than the first, so a later tag still
     * counts when an earlier one is something else. The digit is taken raw, as
     * {@code s.charAt(2) - '0'}, exactly as C does - a slot number outside the quiver is the
     * caller's problem, and no caller acts on one it cannot match.
     *
     * <p>C takes the keyset from its {@code player} global; the port reads it off the {@code player}
     * argument.
     *
     * <p>One input differs from C. An inscription that ends straight after the key, such as
     * {@code @f}, makes C read the string's terminating NUL as the digit and answer {@code -48}; the
     * port stops at a tag shorter than three characters and answers {@code -1}. Neither is a valid
     * slot, and every caller tests the result against a range of slots or against a slot index.
     *
     * <p>Function preferredQuiverSlot coded on 260822, commented in full on 261005, moved here
     * from {@link Player} and made static on 260901.
     *
     * @param player the player whose keyset decides which letter is the fire key
     * @param item   the object whose inscription is to be read
     * @return the slot number asked for, or {@code -1} if the inscription asks for none
     */
    public static int preferredQuiverSlot(Player player, ItemObject item) {
        int desiredSlot = -1;

        if (item.getNote() != null && (item.gettValue().isAmmo() || item.hasFlag(ObjectFlag.OF_THROWING))) {
            String s;
            char fireKey;
            char throwKey;

            if (item.getNote().contains("@")) {
                s = item.getNote().substring(item.getNote().indexOf('@'));
            } else
                s = null;

            fireKey = player.getPlayerOptions().has(PlayerOptionEnum.OP_rogue_like_commands) ? 't' : 'f';
            throwKey = 'v';

            while (true) {
                if (s == null || s.isEmpty() || !s.contains("@")) break;
                if (s.length() < 3) break;
                if (s.charAt(1) == fireKey || s.charAt(1) == throwKey) {
                    desiredSlot = s.charAt(2) - '0';
                    break;
                }
                s = s.substring(1);
                if (s.contains("@")) {
                    s = s.substring(s.indexOf("@"));
                }
            }
        }

        return desiredSlot;
    }

    /**
     * Counts the pack slots the player's gear occupies - the port of C's {@code pack_slots_used}
     * ({@code obj-gear.c}).
     *
     * <p>Equipped items occupy no pack slot and are skipped. Everything else costs one slot, except
     * what is actually in the quiver: quivered stacks are gathered into {@code quiverAmmo} in
     * slot-size units, thrown weapons counting {@code carry-cap:thrown-quiver-mult} apiece, and the
     * whole quiver is then charged as the number of full slots it fills plus one more for any
     * remainder.
     *
     * <p>Being ammunition is not enough to be charged as quiver: the item has to be found in the
     * quiver itself, which is why the inner loop compares identities rather than acting on the
     * first entry it sees.
     *
     * <p>The gear is read through {@code getIterator()} so that it is visited head to tail, as C's
     * {@code for (obj = p->gear; obj; obj = obj->next)} does. The answer is a sum, so the order
     * makes no difference to it.
     *
     * <p>Function packSlotsUsed coded on 260822, commented in full on 261005, moved here from
     * {@link Player} and made static on 260901, read-through wording corrected on 261202.
     *
     * @param player the player whose gear is counted
     * @return the number of pack slots in use, quiver included
     */
    public static int packSlotsUsed(Player player) {
        int quiverAmmo = 0;
        int packSlots = 0;

        Iterator<ItemObject> it = player.getGear().getIterator();
        while (it.hasNext()) {
            ItemObject item = it.next();
            boolean found = false;

            // Equipped items don't count
            if (!player.getPlayerBody().itemIsEquipped(item)) {
                // Is it in the quiver
                if (item.gettValue().isAmmo() || item.hasFlag(ObjectFlag.OF_THROWING)) {
                    for (ItemObject quiverItem : player.getPlayerUpkeep().getQuiver()) {
                        if (quiverItem == item) {
                            quiverAmmo += quiverItem.getNumber()
                                    * (item.gettValue().isAmmo() ? 1 : GameConstants.getCarryCapThrownQuiverMult());
                            found = true;
                            break;
                        }
                    }
                }

                if (!found)
                    packSlots++;
            }
        }

        // Full slots
        packSlots += quiverAmmo / GameConstants.getCarryCapQuiverSlotSize();

        if (quiverAmmo % GameConstants.getCarryCapQuiverSlotSize() != 0)
            packSlots++;

        return packSlots;
    }

    /**
     * Appends an object to the end of the gear, and its known half to the parallel known list - the
     * port of C's {@code gear_insert_end} ({@code obj-gear.c}).
     *
     * <p>C walks its linked list to the tail and links the object on. The port's {@link Pile} keeps
     * the list in C's order, with the tail at the last index, so {@link Pile#insertEnd(ItemObject)}
     * adds at the end of its backing list and no earlier object changes position. The two lists are
     * kept in step by every gear operation, which is what lets the pack rebuild address an object
     * and its knowledge by the same position.
     *
     * <p>Function gearInsertEnd coded before 261005, commented in full on 261005, moved here from
     * {@link Player} and made static on 260901, order wording corrected on 261202.
     *
     * @param player     the player whose gear the object joins
     * @param itemObject the object to append; its known half is appended too
     */
    public static void gearInsertEnd(Player player, ItemObject itemObject) {
        player.getGear().insertEnd(itemObject);
        player.getGearKnown().insertEnd(itemObject.getKnown());
    }

    /**
     * Finds an equipment slot of a given type, preferring an empty one - the port of C's
     * {@code slot_by_type} ({@code obj-gear.c}).
     *
     * <p>Walks the body in order and stops at the first slot of the right type that is in the state
     * asked for: empty when {@code full} is {@code false}, occupied when it is {@code true}. Failing
     * that it answers the first slot of the right type in the wrong state - the fallback - and
     * failing even that, the slot count, one past the last index, which is this code's "not found".
     *
     * <p>Two slots of the same type is the case that makes the fallback matter: with both rings on,
     * asking for an empty ring slot yields the first ring slot rather than nothing, so a caller
     * wanting to swap has somewhere to put the new one.
     *
     * <p><b>Why the counter is shaped the way it is.</b> C's loop variable outlives its loop, so a
     * completed pass leaves it equal to the slot count and the closing test can distinguish "ran off
     * the end" from "stopped somewhere". Java's cannot, so {@code outValue} stands in for it: it
     * starts at {@code -1}, is assigned at the <em>foot</em> of the body so {@code break} skips it,
     * and is incremented after the loop. A break at index <i>k</i> therefore yields <i>k</i>, a
     * completed pass yields the slot count, and an empty body yields the fallback - the three cases
     * C produces.
     *
     * <p>Function slotByType commented in full on 260827, moved here from {@link Player} and made
     * static on 260901.
     *
     * @param player the player whose body is searched
     * @param type   the slot type wanted
     * @param full   {@code true} to look for an occupied slot, {@code false} for an empty one
     * @return the index of the best matching slot, or the slot count if the body has none of that
     * type
     */
    public static int slotByType(Player player, EquipmentSlotsEnum type, boolean full) {
        int fallback = player.getPlayerBody().getSlots().size();

        int outValue = -1;

        for (int index = 0; index < player.getPlayerBody().getSlots().size(); index++) {
            EquipSlot slot = player.getPlayerBody().getSlots().get(index);
            if (slot.getType() == type) {
                if (full) {
                    if (slot.getItem() != null) break;
                } else {
                    if (slot.getItem() == null) break;
                }

                if (fallback == player.getPlayerBody().getSlots().size())
                    fallback = index;
            }
            outValue = index;
        }
        outValue++;

        return (outValue != player.getPlayerBody().getCount()) ? outValue : fallback;
    }

    /**
     * Finds the equipment slot with a given name - the port of C's {@code slot_by_name}
     * ({@code obj-gear.c}).
     *
     * <p>Names come from {@code body.txt}: {@code weapon}, {@code shooting}, {@code right hand} and
     * so on. Every caller in the power and gear code passes a literal, so a miss means a coding
     * error rather than a runtime condition.
     *
     * <p><b>A miss is a failure, as in C.</b> C stops at {@code body.count} when the loop finds no
     * match and then asserts {@code i < p->body.count}, so a wrong name ends the game in a debug
     * build and would return the one-past-the-end index in a build with asserts off. The port logs
     * and throws in both cases, because no caller here tests for the one-past value and a wrong name
     * would otherwise be read as a real slot number.
     *
     * <p>Function slotByName coded before 261005, commented in full on 261005.
     *
     * @param player the player whose body is searched
     * @param name   the slot's name as {@code body.txt} spells it
     * @return the slot's index
     * @throws IllegalArgumentException if no slot carries that name
     */
    public static int slotByName(Player player, String name) {
        for (EquipSlot slot : player.getPlayerBody().getSlots()) {
            if (slot.getName().equals(name))
                return numberFromSlot(player, slot);
        }

        String message = "Invalid slot name passed to ObjectUtils.slotByName()";
        logger.error(message);
        throw new IllegalArgumentException(message);
    }

    /**
     * Returns the equipment slot at a given index - the port of indexing C's
     * {@code p->body.slots[number]}.
     *
     * <p>Unguarded, as C's array access is: callers pass an index that came from
     * {@link #slotByName(Player, String)} or {@link #slotByType(Player, EquipmentSlotsEnum, boolean)}, and both of
     * those can answer one past the last slot, so a caller that has not checked will get an
     * exception here rather than a wrong slot.
     *
     * <p>Function slotByNumber commented in full on 260827, moved here from {@link Player} and
     * made static on 260901.
     *
     * @param player the player whose body holds the slot
     * @param number the slot index
     * @return the slot at that index
     */
    public static EquipSlot slotByNumber(Player player, int number) {
        return player.getPlayerBody().getSlots().get(number);
    }

    /**
     * Finds the index of a given equipment slot - the reverse of
     * {@link #slotByNumber(Player, int)}.
     *
     * <p>Compares by identity rather than equality, because the slots are the player's own instances
     * and two slots of the same type are still different slots.
     *
     * <p>Answers the slot count - one past the last index - for a slot this body does not hold,
     * which is C's convention for "not found" throughout the gear code.
     *
     * <p>Function numberFromSlot commented in full on 260827, moved here from {@link Player} and
     * made static on 260901.
     *
     * @param player the player whose body is searched
     * @param slot   the slot to locate
     * @return its index, or the slot count if this body does not hold it
     */
    public static int numberFromSlot(Player player, EquipSlot slot) {
        int index = -1;
        for (EquipSlot testSlot : player.getPlayerBody().getSlots()) {
            index++;
            if (testSlot == slot) return index;
        }

        return player.getPlayerBody().getSlots().size();
    }

    /**
     * Finds the letter or digit the player selects an item by, the port of C's {@code gear_to_label}
     * ({@code obj-gear.c}).
     *
     * <p>Three places an item can be, and each labels differently. Worn equipment takes its letter
     * from the slot it occupies, so a sword's label is a fact about the body rather than about the
     * sword. Quiver ammunition is numbered from {@code '0'}. Everything else in the pack takes its
     * letter from its position in the inventory list. Each label is therefore positional: moving an
     * item renames it, which is why the pack and quiver are ordered lists rather than sets.
     *
     * <p>The label alphabet skips {@code h}, {@code j}, {@code k} and {@code l}. Those are the
     * roguelike movement keys, and an item labelled with one could not be selected without the
     * player walking instead. C keeps the same string for the same reason.
     *
     * <p>Answers the null character for an item the player is not carrying, which is C's {@code '\0'}
     * fall-through rather than an error: asking for the label of something on the floor is a fair
     * question with no answer.
     *
     * <p>A {@code null} item is answered the same way, up front. C has no such guard: its
     * {@code object_is_equipped} would match {@code NULL} against any empty equipment slot and
     * label it with that slot's letter. No C caller passes {@code NULL}, so the guard only turns an
     * accident into the answer a caller would expect.
     *
     * <p>Function gearToLabel coded before 260817, commented in full on 261007, moved here from
     * {@link Player} and made static on 260901, null guard recorded on 261007.
     *
     * @param player the player whose equipment, quiver and inventory the label is read from
     * @param item   the item to label
     * @return the character the item is selected by, or {@code '\0'} if it is not in the gear
     */
    public static char gearToLabel(Player player, ItemObject item) {
        if (item == null) return '\0';

        String labels = "abcdefgimnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

        if (player.getPlayerBody().itemIsEquipped(item)) {
            return labels.charAt(player.getPlayerBody().equippedItemSlot(item));
        }

        for (int quiverIndex = 0; quiverIndex < GameConstants.getCarryCapQuiverSize(); quiverIndex++) {
            ItemObject quiverItem = player.getPlayerUpkeep().getQuiver()[quiverIndex];
            if (item.equals(quiverItem)) {
                return (char) ('0' + quiverIndex);
            }
        }

        for (int invenIndex = 0; invenIndex < GameConstants.getCarryCapPackSize(); invenIndex++) {
            ItemObject invenItem = player.getPlayerUpkeep().getInventory()[invenIndex];
            if (item.equals(invenItem)) {
                return labels.charAt(invenIndex);
            }
        }

        return '\0';
    }

    /**
     * Tests whether the player is carrying a given object, the port of C's
     * {@code object_is_carried} ({@code obj-util.c}).
     *
     * <p>Carried means anywhere in the gear: pack, quiver or worn. C's {@code p->gear} is one linked
     * list holding all three, and equipment is reached by following slot pointers into it rather than
     * by living in a separate collection, so a single containment test answers the question. The port
     * keeps that arrangement, which is why this is one line and not three.
     *
     * <p>The distinction it draws is between an object the player has and an object that is merely
     * nearby — {@code PlayerKnowledge.knowObject} uses it to pick between "You have a Long Sword (c)." and "On the
     * ground: a Long Sword." when reporting something newly recognized.
     *
     * <p>Function isCarried coded on 260816, commented in full on 260816, moved here from
     * {@link Player} and made static on 260901.
     *
     * @param player the player whose gear is searched
     * @param item   the object to look for
     * @return {@code true} if the object is in the player's gear
     */
    public static boolean isCarried(Player player, ItemObject item) {
        return player.getGear().contains(item);
    }

    /**
     * Records whether the given artifact has been created this game, the port of C's
     * {@code mark_artifact_created} ({@code obj-util.c}).
     *
     * <p>C looks the artifact up in the parallel {@code aup_info} array by {@code aidx} and
     * asserts the slot it finds agrees with that index before writing to it. The port holds each
     * artifact's {@link ArtifactUpkeep} directly on the {@link Artifact} rather than in a parallel
     * array, so there is no index to disagree and nothing for that assert to guard — see
     * {@link ArtifactUpkeep}'s class Javadoc for the fuller reasoning.
     *
     * <p>Function markArtifactCreated coded on 260903, commented in full on 260903.
     *
     * @param artifact the artifact to update
     * @param created  whether the artifact has been created
     */
    public static void markArtifactCreated(Artifact artifact, boolean created) {
        artifact.getAup().setCreated(created);
    }

    /**
     * Records whether the given artifact has been seen this game, the port of C's
     * {@code mark_artifact_seen} ({@code obj-util.c}).
     *
     * <p>Same shape as {@link #markArtifactCreated}: C writes into the parallel {@code aup_info}
     * array behind an {@code aidx} assert, and the port writes straight into the artifact's own
     * {@link ArtifactUpkeep}, for which see {@link ArtifactUpkeep}'s class Javadoc.
     *
     * <p>Function markArtifactSeen coded on 260903, commented in full on 260903.
     *
     * @param artifact the artifact to update
     * @param seen     whether the artifact has been seen this game
     */
    public static void markArtifactSeen(Artifact artifact, boolean seen) {
        artifact.getAup().setSeen(seen);
    }

    /**
     * Looks up the object kind with the given tval and numeric sval, the port of C's
     * {@code lookup_kind} ({@code obj-util.c}).
     *
     * <p>C scans {@code k_info} linearly for the first matching {@code tval}/{@code sval} pair; the
     * port dispatches to {@link ObjectRegistry#lookupObjectKind(TValue, int)}, which answers from the
     * pre-built {@code kindsByTvalSval} index instead. The two agree on every input because the game
     * data guarantees at most one kind per (tval, sval) pair — this is a performance substitution,
     * not a behavioural one.
     *
     * <p>A miss is reported through {@link Message#message}, the port of C's {@code msg}, before
     * {@code null} is returned — matching C's {@code msg(...); return NULL;} shape. Only the wording
     * differs: C's message names the tval numerically with a parenthetical name
     * ({@code "No object: %d:%d (%s)"}); the port names it by {@link TValue#getName()} alone.
     *
     * <p>Function lookupKind coded on 260904, commented in full on 260904.
     *
     * @param tVal the object's base type
     * @param sVal the object's numeric subtype
     * @return the matching object kind, or {@code null} if none is registered
     */
    public static ObjectKind lookupKind(TValue tVal, int sVal) {
        ObjectKind kind = ObjectRegistry.lookupObjectKind(tVal, sVal);
        if (kind == null)
            Message.message("No object: " + tVal.getName() + ":" + sVal);

        return kind;
    }

    /**
     * Looks up the object kind with the given tval and sval <em>name</em> — the port of the C
     * pattern {@code lookup_kind(tval, lookup_sval(tval, name))} (both {@code obj-util.c}), seen at
     * call sites in {@code obj-init.c}.
     *
     * <p>C resolves a name to a numeric sval and looks up the kind as two separate calls; the port
     * fuses both steps into {@link ObjectRegistry#lookupObjectKind(TValue, String)}, whose Javadoc
     * documents the {@code lookup_sval} semantics it reproduces (digit string parsed as a literal
     * sval, otherwise matched case-insensitively by sval name).
     *
     * <p>This overload exists because {@link uk.co.jackoftradesltd.middle.player.StartItem} keeps its
     * sval as an unresolved name rather than the numeric value C stores after resolving it once at
     * {@code class.txt} parse time ({@code init.c}, {@code parse_class_equip}). The port defers that
     * resolution to birth time, calling this method where C's already-resolved
     * {@code lookup_kind(si->tval, si->sval)} runs instead ({@code player-birth.c}); a name C
     * would have rejected at load as {@code PARSE_ERROR_UNRECOGNISED_SVAL} instead loads cleanly and
     * fails here, at birth, when the caller's own null check runs (see
     * {@link uk.co.jackoftradesltd.middle.player.PlayerBirth}).
     *
     * <p>As with the numeric overload, a miss is reported through {@link Message#message} before
     * {@code null} is returned. C matches the name against each kind's name after
     * {@code obj_desc_name_format} has stripped the {@code &} and {@code ~} markers; the port
     * matches it against {@link ObjectKind#getsValueName()}, the kind's name with those markers
     * already stripped.
     *
     * <p>Function lookupKind coded on 260904, commented in full on 261005.
     *
     * @param tVal the object's base type
     * @param sVal the object's subtype name, or a digit string naming it by number
     * @return the matching object kind, or {@code null} if none is registered
     */
    public static ObjectKind lookupKind(TValue tVal, String sVal) {
        ObjectKind kind = ObjectRegistry.lookupObjectKind(tVal, sVal);
        if (kind == null)
            Message.message("No object: " + tVal.getName() + ":" + sVal);

        return kind;
    }

    /**
     * Wipes an object and makes it a standard object of the given kind, rolling its dice-based
     * fields to a settled figure — the port of C's {@code object_prep} ({@code obj-make.c}).
     *
     * <p>{@link ItemObject#wipe} stands in for C's {@code memset(obj, 0, sizeof(*obj))}, after which
     * the kind's plain fields — tval, sval, base AC, damage dice/sides, weight — are copied across,
     * along with the kind's effect list and time dice; the effect list is stored, not copied, so
     * {@code obj} and {@code kind} end up sharing the same list, matching C's shared
     * {@code obj->effect = k->effect} pointer.
     *
     * <p>The flag copy takes only {@link ObjectKind#getFlags()}, not the kind's base's. C
     * copies both — {@code of_copy(obj->flags, k->base->flags)} then
     * {@code of_copy(obj->flags, k->flags)} — but {@code of_copy} is C's {@code flag_copy}, a
     * {@code memcpy} that overwrites rather than unions; the second call therefore erases the first
     * one's work outright, so the kind's own flags are the only ones that ever survive to reach
     * {@code obj->flags}. Copying just the kind's flags here reproduces that net effect without
     * reproducing the redundant first copy.
     *
     * <p>Every real {@link ObjectModifier} (the {@code OM_NONE}/{@code OM_MAX} placeholders are
     * skipped) is rolled from the kind's dice at {@code level}/{@code damageAspect} into a fresh
     * map, mirroring C's {@code for (i = 0; i < OBJ_MOD_MAX; i++)} loop over {@code k->modifiers}.
     *
     * <p>The pval is rolled from one of two mutually exclusive sources, matching the tval checks C
     * makes in the same order: a wand or staff ({@link TValue#canHaveCharges}) rolls it from the
     * kind's {@link ObjectKind#getCharge() charge} dice, while a potion, edible, fuel or launcher
     * rolls it from the kind's own {@link ObjectKind#getPVal() pval} dice; no kind is ever both, so
     * the two writes never contend for the same object. A light source's {@code timeout} is seeded
     * from {@link GameConstants#getObjectMakeFuelTorch()} or
     * {@link GameConstants#getObjectMakeDefaultLamp()} depending on whether the just-copied flags
     * carry {@link ObjectFlag#OF_BURNS_OUT} or {@link ObjectFlag#OF_TAKES_FUEL}.
     *
     * <p>To-hit, to-damage and to-AC are each rolled from the kind's dice, then slays, brands and
     * curses are folded on from the kind through {@link #copySlays}, {@link #copyBrands} and
     * {@link #copyCurses} — the last of these safe to call unconditionally here only because
     * {@code obj} was just wiped, so its curse map is always empty going in, matching what C's own
     * {@code if (!obj->curses)} guard settles for after a fresh {@code object_prep}.
     *
     * <p>The per-element resistances are built fresh for every real {@link ElementEnum} (again
     * skipping the {@code NONE}/{@code MAX} placeholders): each entry starts as a
     * {@linkplain ElementInfo#copy() copy} of the kind's own {@link ObjectKind#getElInfo}, whose
     * flags are then unioned — not overwritten — with the kind's base's flags for that element, via
     * {@link uk.co.jackoftradesltd.channel.utils.Flag#set(List)}, and the whole map is then stored
     * onto {@code obj} through {@link ItemObject#setElInfo}. That matches C's
     * {@code obj->el_info[i].flags = k->el_info[i].flags; obj->el_info[i].flags |= k->base->el_info[i].flags;}
     * exactly, unlike the object-flags copy above: here the base's contribution is a genuine union
     * over what the kind already set, not a second assignment that discards it. The resistance level
     * is carried across with the copy.
     *
     * <p>The dice are rolled in C's order - modifiers, charges or pval, to-hit, to-damage, to-AC, then
     * the curse timeouts - so a given random stream gives the same values in both.
     *
     * <p>Function objectPrep coded before 260904, commented in full on 261007.
     *
     * @param obj          the object to wipe and prepare
     * @param kind         the kind to prepare it as
     * @param level        the level the object's dice-based fields are rolled at
     * @param damageAspect how those dice are rolled (average, random, minimum, maximum)
     */
    public static void objectPrep(ItemObject obj, ObjectKind kind, int level, DamageAspect damageAspect) {
        // clear slate
        obj.wipe();

        obj.setKind(kind);
        obj.settValue(kind.gettValue());
        obj.setsValue(kind.getsVal());
        obj.setBaseAC(kind.getAc());
        obj.setDamageDice(kind.getDamageDice());
        obj.setDamageSides(kind.getDamageSides());
        obj.setWeight(kind.getWeight());
        obj.setEffect(kind.getEffect());
        obj.setTime(kind.getTime());

        // Default number
        obj.setNumber(1);

        // copy flags
        Flag<ObjectFlag> flags = new Flag<>(ObjectFlag.class);
        flags.copyFrom(kind.getFlags());
        obj.setFlagsTo(flags);

        // assign modifiers
        Map<ObjectModifier, Integer> modifiers = new LinkedHashMap<>();
        for (ObjectModifier modifier : ObjectModifier.values()) {
            if (modifier == ObjectModifier.OM_NONE || modifier == ObjectModifier.OM_MAX) continue;

            int value = kind.getModifier(modifier).randCalc(level, damageAspect);
            modifiers.put(modifier, value);
        }
        obj.setModifiers(modifiers);

        // Assign charged (wands & staves only)
        if (obj.gettValue().canHaveCharges()) {
            obj.setpValue(kind.getCharge().randCalc(level, damageAspect));
        }

        // Assign pval for food, oil and launchers
        if (obj.gettValue().isPotion() || obj.gettValue().isEdible()
                || obj.gettValue().isFuel() || obj.gettValue().isLauncher()) {
            obj.setpValue(kind.getPVal().randCalc(level, damageAspect));
        }

        // Default fuel
        if (obj.gettValue().isLight()) {
            if (obj.hasFlag(ObjectFlag.OF_BURNS_OUT))
                obj.setTimeout(GameConstants.getObjectMakeFuelTorch());
            else if (obj.hasFlag(ObjectFlag.OF_TAKES_FUEL))
                obj.setTimeout(GameConstants.getObjectMakeDefaultLamp());
        }

        // Default magic
        obj.setToHit(kind.getToH().randCalc(level, damageAspect));
        obj.setToDam(kind.getToD().randCalc(level, damageAspect));
        obj.setToAC(kind.getToA().randCalc(level, damageAspect));

        // Default slays/brands/curses
        copySlays(obj, kind);
        copyBrands(obj, kind);
        copyCurses(obj, kind.getCurses());

        // Default resists
        Map<ElementEnum, ElementInfo> newResists = new LinkedHashMap<>();
        for (ElementEnum elementEnum : ElementEnum.values()) {
            if (elementEnum == ElementEnum.ELEM_NONE || elementEnum == ElementEnum.ELEM_MAX)
                continue;

            Flag<ElementInfoEnum> kindElFlags;
            ElementInfo elInfo = kind.getElInfo(elementEnum).copy();
            Flag<ElementInfoEnum> elFlags = elInfo.getFlags();
            if (kind.getBase() != null && kind.getBase().getElementMap() != null
                    && kind.getBase().getElementMap().containsKey(elementEnum))
                kindElFlags = kind.getBase().getElementMap().get(elementEnum).getFlags();
            else
                kindElFlags = new Flag<>(ElementInfoEnum.class);
            elFlags.set(kindElFlags.toList());

            newResists.put(elementEnum, elInfo);
        }
        obj.setElInfo(newResists);
    }

    /**
     * Applies every curse in {@code source} onto {@code dest}, overwriting whatever that curse
     * already held there - the port of C's {@code copy_curses} ({@code obj-curse.c}).
     *
     * <p>Unlike {@link #copySlays} and {@link #copyBrands} there is no "keep the stronger one"
     * comparison: a curse present in {@code source} always wins, its power taken as-is and its
     * timeout re-rolled from the dice on the curse's own object ({@code curse.getItemObject().getTime()},
     * C's {@code curse->obj->time}) rather than carried over from any prior value. C's comment on
     * the equivalent line reads "Timeouts need to be set for new objects". A curse on {@code dest}
     * that {@code source} does not name is left exactly as it was.
     *
     * <p>{@code null} as source is C's {@code !source}, and returns immediately without touching
     * {@code dest} at all - not even to reallocate an unset curse map, matching C's own early
     * return before its allocation branch runs.
     *
     * <p>A source entry whose power is 0 means "no curse" and is skipped, as C's
     * {@code if (!source[i]) continue;} does: nothing is written for it and no timeout is rolled, so
     * the random stream is not drawn from either.
     *
     * <p><b>Accepted divergence:</b> a non-{@code null} source whose entries are all power 0, copied
     * onto a {@code dest} with no curses, leaves {@code dest} with an empty map. C has already
     * allocated {@code obj->curses}, zeroed, by the time it skips those entries, and
     * {@code curses_are_equal} treats that array as different from {@code NULL}. Java has no value
     * for "allocated but all zero": {@link ItemObject#cursesAreEqual} reads an empty map as
     * {@code NULL}, so the two objects compare equal where C says they differ. Shipped data cannot
     * reach it, since the parser never produces a power-0 curse entry; only a hand-built source
     * can.
     *
     * <p>The merge itself runs against a scratch {@link TreeMap} copy of {@code dest}'s existing
     * curses ({@code destCurseMap}), so the write to {@code dest} happens once, at the end, through
     * {@link ItemObject#setCurses}. C instead allocates {@code obj->curses} lazily and writes
     * straight into it index by index. The port needs no allocation step: {@link
     * ItemObject#getCurses()} answers an empty map for an object whose curse map has never been
     * created, so the scratch copy simply starts empty, and {@code setCurses} replaces the whole
     * field afterwards.
     *
     * <p>The scratch map is ordered by {@code ItemObject.CURSE_ORDER}, ascending curse index, which is
     * the order C's array is walked in, so the finished map lists {@code dest}'s old curses and the
     * newly added ones together in C's order whichever came first.
     *
     * <p>The curses are visited by walking {@link ObjectRegistry#getCurses()} from the front, as C
     * walks {@code curses[]} from index 0 to {@code curse_max}, and the timeout of each curse that
     * is copied is rolled as it is reached. A source with more than one curse therefore draws its
     * timeouts from the random stream in curse-table order, as C does.
     *
     * <p>Function copyCurses coded before 260904, commented in full on 261007, rewritten on 261003
     * once the {@code initCurses} call and the power-0 gap were removed, scratch map made a
     * {@code TreeMap} on 261005, walk order recorded on 261007, all-zero source divergence marked
     * accepted on 261007, timeout link repointed at the curse object's {@code getTime()} on 261008
     * once {@code Curse#getTime()} was gone and {@code CurseAssembler} began filling that object's
     * time, timeout sentence reflowed on 261010.
     *
     * @param dest   the item the curses are being attached to
     * @param source the curses to copy on, keyed by curse and each mapped to its power; {@code null}
     *               for none
     */
    public static void copyCurses(ItemObject dest, Map<Curse, CurseData> source) {
        if (source == null)
            return;

        Map<Curse, CurseData> destCurseMap = new TreeMap<>(Curse.CURSE_ORDER);
        destCurseMap.putAll(dest.getCurses());

        for (Curse curse : ObjectRegistry.getCurses()) {
            if (source.containsKey(curse)) {
                if (source.get(curse).getPower() == 0)
                    continue;

                boolean found = false;
                for (Curse destCurse : destCurseMap.keySet()) {
                    if (curse == destCurse) {
                        int power = source.get(curse).getPower();
                        int timeout = curse.getItemObject().getTime().randCalc(0, DamageAspect.RANDOMIZE);
                        CurseData destCD = new CurseData(power, timeout);
                        destCurseMap.put(destCurse, destCD);
                        found = true;
                    }
                }

                if (!found) {
                    int power = source.get(curse).getPower();
                    int timeout = curse.getItemObject().getTime().randCalc(0, DamageAspect.RANDOMIZE);
                    destCurseMap.put(curse, new CurseData(power, timeout));
                }
            }
        }

        dest.setCurses(destCurseMap);
    }

    /**
     * Adds every brand a kind carries to an item, keeping only the stronger of two brands that
     * share a name - the port of C's {@code copy_brands} ({@code obj-slays.c}).
     *
     * <p>C stores brands as one {@code bool} per index into a fixed global table, so it first ORs
     * the two arrays together and then walks every pair of set indices, clearing whichever of the
     * two has the lower multiplier when both name the same element; on an exact multiplier tie it
     * keeps whichever sits at the higher table index, a rule with no Java equivalent since a
     * {@link Brand} here is a value the object holds directly rather than a bit into a shared table.
     * The port instead scans the item's brands for a name match and keeps whichever of the pair has
     * the higher {@link Brand#getMultiplier()} outright, replacing the loser with the winner rather
     * than clearing a flag. The two land on the same brand for every combination {@code brand.txt}
     * actually defines - no two brands there share both a name and a multiplier, so the tie-break
     * neither approach can express symmetrically never has to run.
     *
     * <p>The brand sets are {@link java.util.LinkedHashSet}s, so they carry the order they were
     * filled in. The assemblers fill them in C's index order, which is the reverse of file order and
     * the order of {@link uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry#getBrands()}.
     * The merge itself does not re-sort: the item's brands stay where they stand, a loser is replaced
     * in its place, and the kind's unmatched brands are appended after them in the kind's order.
     * With an empty item, which is what {@link #objectPrep} always passes, the result is the kind's
     * order exactly, and so C's. With brands already on the item, the kind's follow them, where C
     * would walk the combined set in table order.
     *
     * <p>The tie-break is the one place a brand's table position could decide an outcome. On an exact
     * multiplier tie C keeps the brand at the higher index; here the scan keeps whichever it met
     * first, which is the item's. That cannot show today because the tie never occurs in
     * {@code brand.txt}. If a tie became possible, the position to compare is the brand's index in
     * {@code ObjectRegistry.getBrands()}, and the comparison belongs inside this method.
     *
     * <p>The replacement is {@link Brand#copy}, not the source's own reference - see that method's
     * Javadoc for why a copy is needed here where C only ever flips a bit. A source brand with no
     * same-named partner on the item is added as the kind's own instance, not a copy, so the
     * kind's set and the item's then share it.
     *
     * <p>The merge is worked out on lists taken from {@link ObjectKind#getBrands()} and
     * {@link ItemObject#getBrands()}, which are read-only views, and the result is written back
     * through {@link ItemObject#clearBrands} and {@link ItemObject#addBrand}, so the item's own set
     * is the only thing changed and the kind's is not touched. Because {@code addBrand} applies its
     * own replace-if-stronger rule, the writes cannot undo the merge.
     *
     * <p>Unlike C's {@code copy_brands}, which guards against a null source before doing anything
     * else, this has no guard of its own and does not need one for the brand sets: both getters
     * answer an empty set for a set that was never built. The kind and the item themselves are
     * assumed non-null, which the method's only caller, {@link #objectPrep}, always supplies.
     *
     * <p>Function copyBrands coded before 260904, commented in full on 261005, ordering note added
     * on 261017, rewritten for the item and kind arguments on 261017, ordering note rewritten for
     * ordered sets on 261108.
     *
     * @param dest   the item whose brands the merge writes into
     * @param source the kind whose brands are being added
     */
    private static void copyBrands(ItemObject dest, ObjectKind source) {
        List<Brand> sourceList = source.getBrands().stream().toList();
        List<Brand> destList = new ArrayList<>(dest.getBrands().stream().toList());

        for (Brand sourceBrand : sourceList) {
            boolean found = false;
            for (Brand destBrand : destList) {
                if (sourceBrand.getName().equals(destBrand.getName())) {
                    if (sourceBrand.getMultiplier() > destBrand.getMultiplier()) {
                        destList.set(destList.indexOf(destBrand), sourceBrand.copy());
                    }
                    found = true;
                }
            }

            if (!found) {
                destList.add(sourceBrand);
            }
        }

        dest.clearBrands();
        for (Brand resBrand : destList) {
            dest.addBrand(resBrand);
        }
    }

    /**
     * Adds every slay a kind carries to an item, keeping only the stronger of two slays that kill
     * the same monsters - the port of C's {@code copy_slays} ({@code obj-slays.c}).
     *
     * <p>Same shape as {@link #copyBrands}, and for the same reason: C's array-and-index dedup
     * becomes a scan of the item's slays for a {@link Slay#sameMonsterSlain} match, with the
     * stronger of the pair kept by comparing {@link Slay#getMultiplier()} directly rather than by
     * table position. The two approaches agree wherever {@code slay.txt} does not declare two slays
     * for the same race with the same multiplier, which it never does - every race's tiers (2/3, or
     * 3/5 for the ones with a "kill" tier) are distinct values, so C's index-based tie-break is never
     * the thing deciding the outcome.
     *
     * <p>The ordering rule is the one {@link #copyBrands} records: the slay sets are
     * {@link java.util.LinkedHashSet}s filled in C's index order, the merge keeps the item's slays in
     * place and appends the kind's unmatched ones after them, and the result is the kind's order
     * exactly when the item starts empty. On an exact multiplier tie C keeps the higher index and
     * this keeps the item's slay, which {@code slay.txt} never lets show. If a tie became possible,
     * the comparison belongs inside this method, on positions in
     * {@link uk.co.jackoftradesltd.middle.game.globals.registry.ObjectRegistry#getSlays()}.
     *
     * <p>The merge is read from and written back through the same read-only views and item methods
     * as {@link #copyBrands}, with {@link ItemObject#clearSlays} and {@link ItemObject#addSlay}
     * doing the writing, so the kind's set is not touched. As there, a slay with no partner is
     * added as the kind's own instance and only a replacement is a {@link Slay#copy}.
     *
     * <p>Unlike {@link #copyBrands}, this returns without doing anything if either the item or the
     * kind is {@code null}; {@link #objectPrep} never passes a null, so the early return has nothing
     * to catch. A kind or item whose slay set
     * was never built is already covered, as for brands, by the getters answering an empty set.
     *
     * <p>Function copySlays coded before 260904, commented in full on 261005, ordering note added
     * on 261017, rewritten for the item and kind arguments on 261017, ordering note rewritten for
     * ordered sets on 261108.
     *
     * @param dest   the item whose slays the merge writes into
     * @param source the kind whose slays are being added
     */
    private static void copySlays(ItemObject dest, ObjectKind source) {
        if (source == null || dest == null)
            return;
        
        List<Slay> sourceList = source.getSlays().stream().toList();
        List<Slay> destList = new ArrayList<>(dest.getSlays().stream().toList());
        
        for (Slay sourceSlay : sourceList) {
            boolean found = false;
            for (Slay destSlay : destList) {
                if (sourceSlay.sameMonsterSlain(destSlay)) {
                    if (sourceSlay.getMultiplier() > destSlay.getMultiplier()) {
                        destList.set(destList.indexOf(destSlay), sourceSlay.copy());
                    }
                    found = true;
                }
            }
            
            if (!found) destList.add(sourceSlay);
        }
        
        dest.clearSlays();
        for (Slay resSlay : destList) {
            dest.addSlay(resSlay);
        }
    }

    /**
     * Rebuilds every {@link ObjectKind}'s flavour for the current game, then assigns
     * flavours - fixed ones first, then random ones - across every flavoured item type,
     * generates this game's scroll titles, and marks every kind left unflavoured as identified.
     * This is the Java port of C's {@code flavor_init} ({@code obj-util.c}), called once at
     * birth and once on every load.
     *
     * <p>C seeds a "simple" RNG ({@code Rand_quick}/{@code Rand_value = seed_flavor}) before
     * this run and restores the "complex" one afterwards, so a given save's flavours and scroll
     * titles come out the same across loads. This port has no simple-RNG mode and skips that
     * step entirely, so flavours here are not reproducible per-seed the way C's are.
     *
     * <p>On turn 1 (a fresh game), every kind's flavour is cleared and
     * {@link MiscDataLoader#loadFlavours()} re-parses {@code flavor.txt} from scratch - this
     * port's equivalent of C's {@code cleanup_parser}/{@code run_parser} pair, which also frees
     * and rebuilds the whole {@code flavor} list, making the explicit
     * {@code f->sval = SV_UNKNOWN} loop C runs just before that redundant there (and so it has
     * no port equivalent either).
     *
     * <p>{@link #flavourResetFixed()} runs only for randarts births, then
     * {@link #flavourAssignFixed()} binds every fixed flavour unconditionally, then
     * {@link #flavourAssignRandom} runs once per random-flavour tval in the same order C calls
     * it - rings, amulets, staffs, wands, rods, mushrooms, potions.
     *
     * <p>Scroll titles are built next, one word at a time via {@link NameCreator#randnameMake},
     * each 2 to 8 letters. A word is kept only while the running length - the kept words plus one
     * space after each, the quotes not counted - plus the next word stays under
     * {@code maxTitleLength - 3}; the first word that would push it over is generated and then
     * discarded rather than committed, matching C's {@code flavor_init}, which writes a candidate
     * word into its buffer speculatively and then truncates the string back to the last word that
     * fit instead of rejecting the whole title.
     *
     * <p>Every kept word is followed by a space, so the last space is replaced by the closing quote:
     * two words "ab" and "cde" give {@code "ab cde"}, as C's {@code buf[titlelen] = '"'} does. That
     * holds a title to 14 letters and spaces between the quotes. A title that collides with one
     * already generated this pass is retried by decrementing the loop index, matching C's
     * {@code i--}. {@link #flavourAssignRandom} then runs once more for {@code TV_SCROLL}, binding
     * each title's text onto its flavour.
     *
     * <p>Finally, every named {@link ObjectKind} that still has no flavour bound - and is not a
     * special artifact kind, the one case an unflavoured kind is expected - is marked
     * {@link ObjectKind#setAware(boolean) aware}, matching C's
     * {@code kind->kidx < z_info->ordinary_kind_max} check via
     * {@link ObjectKind#isSpecialArtifactKind()}.
     *
     * <p>Function flavourInit coded on 260908, commented in full on 261007, closing quote of a scroll
     * title corrected on 261005.
     */
    public static void flavourInit() {
        // Ignore the random stuff - we are never using simple RNG

        // Scrub all flavours and re-parse for new players
        if (GameState.getTurn() == 1) {
            for (ObjectKind kind : ObjectRegistry.getObjectKinds()) {
                kind.setFlavour(null);
            }
            MiscDataLoader.loadFlavours();
        }

        if (GameState.getPlayer().opt(PlayerOptionEnum.OP_birth_randarts))
            flavourResetFixed();

        flavourAssignFixed();

        flavourAssignRandom(TValue.TV_RING);
        flavourAssignRandom(TValue.TV_AMULET);
        flavourAssignRandom(TValue.TV_STAFF);
        flavourAssignRandom(TValue.TV_WAND);
        flavourAssignRandom(TValue.TV_ROD);
        flavourAssignRandom(TValue.TV_MUSHROOM);
        flavourAssignRandom(TValue.TV_POTION);

        // Scrolls (random titles, always white)
        for (int index = 0; index < MAX_TITLES; index++) {
            int titleLen = 0;
            boolean ok = true;
            StringBuilder buffer = new StringBuilder();

            buffer.append('"');
            String wordDetails = NameCreator.randnameMake(RandnameType.RANDNAME_SCROLL, 2, 8);
            int wordLen = wordDetails.length();
            while (titleLen + wordLen < maxTitleLength - 3) {
                buffer.append(wordDetails);
                buffer.append(" ");
                titleLen += wordLen + 1;
                wordDetails = NameCreator.randnameMake(RandnameType.RANDNAME_SCROLL, 2, 8);
                wordLen = wordDetails.length();
            }

            String name = buffer.toString();
            name = name.substring(0, name.length() - 1) + "\"";

            // Check to see if the scroll name has already been generated
            for (int j = 0; j < index; j++) {
                if (name.equals(scrollAdj[j])) {
                    ok = false;
                    break;
                }
            }

            if (ok) {
                scrollAdj[index] = name;
            } else { // try again
                index--;
            }
        }
        flavourAssignRandom(TValue.TV_SCROLL);

        // analyse every object
        for (ObjectKind kind : ObjectRegistry.getObjectKinds()) {
            // skip empty objects
            if (kind.getName() == null) continue;

            // No flavour, no kind that has only one instance
            // an artifact, yields aware
            if (kind.getFlavour() == null && !kind.isSpecialArtifactKind()) {
                kind.setAware(true);
            }
        }
    }

    /**
     * Clears the resolved sval on every fixed flavour, undoing what
     * {@link #flavourInit()}'s later fixed-assignment pass has bound so far this game. Called only
     * for randarts births, so that fixed flavours for standard items (rings, amulets, and the like)
     * aren't predictable from one randart game to the next.
     *
     * <p>The One Ring keeps its flavour regardless — it lives through randarts, exactly as in C's
     * {@code flavor_reset_fixed} ({@code obj-util.c}). The boundary is a ring whose flavour text is
     * exactly {@code "Plain Gold"}: C matches with {@code strstr} (substring), the port with
     * {@link String#equals}, but the two agree because that text is unique to the One Ring's entry
     * in {@code flavor.txt}.
     *
     * <p>Resetting a flavour means calling {@link Flavour#setsVal} with {@code 0}, which is this
     * port's {@code SV_UNKNOWN} (see {@link Flavour#getsVal()}).
     *
     * <p>Function flavourResetFixed coded on 260908, commented in full on 260908.
     */
    private static void flavourResetFixed() {
        for (FlavourKind kind : MiscRegistry.getFlavours()) {
            for (Flavour flavour : kind.getFlavours()) {
                // The one ring is fixed
                if (kind.getValue().isRing() && flavour.getText().equals("Plain Gold")) continue;

                flavour.setsVal(0);
            }
        }
    }

    /**
     * Binds every fixed flavour to the object kind it names, by sub-type. Called
     * unconditionally from {@link #flavourInit()}, after {@link #flavourResetFixed()} has run
     * for randarts births — so a fixed flavour's resolved sval, once cleared there, is rebuilt
     * here on every {@link #flavourInit()} pass regardless of birth options.
     *
     * <p>This is the Java port of C's {@code flavor_assign_fixed} ({@code obj-util.c}). C walks a
     * flat linked list of {@code struct flavor}, each carrying its own {@code tval} copied in from
     * its {@code kind:} block at parse time; the port instead groups flavours under
     * {@link FlavourKind}, which holds the shared tval once, so the outer loop here walks
     * {@link FlavourKind}s and the inner one walks each kind's {@link Flavour}s. The match test
     * itself is unchanged: a flavour whose resolved sval is still {@code SV_UNKNOWN} (0, meaning
     * random rather than fixed) is skipped, and every other flavour is bound onto every object
     * kind sharing its tval and sval.
     *
     * <p>Function flavourAssignFixed coded before 260908, commented in full on 260908.
     */
    private static void flavourAssignFixed() {
        for (FlavourKind fKind : MiscRegistry.getFlavours()) {
            for (Flavour flavour : fKind.getFlavours()) {
                if (flavour.getsVal() == 0) continue;

                for (ObjectKind oKind : ObjectRegistry.getObjectKinds()) {
                    if (oKind.gettValue() == fKind.getValue() && oKind.getsVal() == flavour.getsVal()) {
                        oKind.setFlavour(flavour);
                    }
                }
            }
        }
    }

    /**
     * Gives every unflavoured {@link ObjectKind} of the given type a random flavour drawn from
     * that type's still-unbound pool. Called once per random-flavour tval (rings, amulets,
     * staffs, wands, rods, mushrooms, potions) and once more for scrolls, by {@link #flavourInit()},
     * mirroring the sequence of calls C's {@code flavor_init} makes.
     *
     * <p>This is the Java port of C's {@code flavor_assign_random} ({@code obj-util.c}). As with
     * {@link #flavourAssignFixed()}, C walks a flat linked list of {@code struct flavor} each
     * carrying its own tval; the port instead walks {@link FlavourKind}'s per-tval blocks. The
     * count of flavours on offer only considers those still unbound
     * ({@link Flavour#getsVal()} still 0, C's {@code SV_UNKNOWN}) — a {@code kind:} block in
     * {@code flavor.txt} can mix {@code fixed:} and {@code flavor:} entries (rings do), and a
     * {@code fixed:} one has already been resolved to a real sval by
     * {@link #flavourAssignFixed()} before this runs, so it must not be offered as a random
     * choice.
     *
     * <p>Each unflavoured kind of the given type draws a random index into that remaining pool and
     * walks the pool to find it. The walk starts from the last entry in the file, because C's list
     * is built newest-first. The kind and the flavour are then bound together, the flavour's sval is
     * resolved to the kind's, and the pool shrinks by one — the same shrinking-without-removing trick
     * C's loop performs by decrementing {@code flavor_count} as each candidate is claimed. Running
     * out of flavours partway through is a data-file error, not a recoverable one: C exits via
     * {@code quit_fmt}, the port logs and calls {@link ControlUtils#quitFmt}, which does not end the
     * JVM itself but throws {@link uk.co.jackoftradesltd.middle.utils.quit.Quit.GameQuitException}
     * for the thread's crash path to turn into the shutdown.
     *
     * <p>Scrolls are the one type carrying flavour text: the chosen flavour's text is overwritten
     * with the random title generated earlier into {@link #scrollAdj}, keyed by the kind's
     * resolved sval, matching C's {@code f->text = scroll_adj[k_info[i].sval]}.
     *
     * <p><b>One block per type.</b> C adds up the unbound flavours of every {@code struct flavor}
     * carrying the tval, so it does not care how many {@code kind:} blocks of one type the file has.
     * The port assigns the count once per matching {@link FlavourKind}, so the last block wins, and
     * after a draw succeeds its inner {@code break} leaves only the one block, so a later block of
     * the same type would bind the kind again with the draw still at zero. Both agree with C only
     * while {@code flavor.txt} keeps one {@code kind:} block per tval, which it does.
     *
     * <p>Function flavourAssignRandom coded before 260908, commented in full on 261007, one-block-per-type
     * condition recorded on 261007, quit behaviour corrected on 261007, pool order corrected on 261009,
     * pool-walk sentence reworded on 261010.
     *
     * @param tValue the object type to assign random flavours to
     */
    private static void flavourAssignRandom(TValue tValue) {
        int flavourCount = 0;

        // Get the number of flavours for the given tValue
        for (FlavourKind fKind : MiscRegistry.getFlavours()) {
            if (fKind.getValue() == tValue) {
                flavourCount = (int) fKind.getFlavours().stream().filter(f -> f.getsVal() == 0).count();
            }
        }
        for (ObjectKind oKind : ObjectRegistry.getObjectKinds()) {
            if (oKind.gettValue() != tValue || oKind.getFlavour() != null)
                continue;

            if (flavourCount == 0) {
                String message = "Not enough flavours for tvalue: " + tValue;
                logger.fatal(message);
                ControlUtils.quitFmt(message);
            }

            int choice = RandomValueUtils.randInt0(flavourCount);

            for (FlavourKind fKind : MiscRegistry.getFlavours()) {
                for (Flavour flavour : fKind.getFlavours()) {
                    if (fKind.getValue() != tValue || flavour.getsVal() != 0)
                        continue;

                    if (choice == 0) {
                        oKind.setFlavour(flavour);
                        flavour.setsVal(oKind.getsVal());
                        if (tValue == TValue.TV_SCROLL)
                            flavour.setText(scrollAdj[oKind.getsVal()]);
                        flavourCount--;
                        break;
                    }

                    choice--;
                }
            }
        }
    }

    /**
     * Marks every flavoured {@link ObjectKind} as aware, leaving unflavoured kinds untouched.
     * Used by the wizard/spoiler-file tooling ({@code main-spoil.c}) and by birth when the
     * "know flavors" option is set ({@code player-birth.c}), both wanting the player to already
     * know what every potion, scroll, ring and so on looks like without having to identify one.
     *
     * <p>This is the Java port of C's {@code flavor_set_all_aware} ({@code obj-util.c}). It walks
     * every {@link ObjectKind}, skips the empty slots (no name), and for the rest sets
     * {@link ObjectKind#setAware(boolean)} true only where a {@link Flavour} is bound
     * ({@link ObjectKind#getFlavour()} non-null, C's {@code kind->flavor} truthy) — matching C's
     * {@code if (kind->flavor) kind->aware = true} exactly, with no other side effects.
     *
     * <p>Function flavourSetAllAware coded before 260908, commented in full on 260908.
     */
    public static void flavourSetAllAware() {
        // Analyse every object
        for (ObjectKind kind : ObjectRegistry.getObjectKinds()) {
            // Skip empty objects
            if (kind.getName() == null) continue;

            // Flavour yields aware
            if (kind.getFlavour() != null)
                kind.setAware(true);
        }
    }

    /**
     * Checks whether the player is entitled to be told that {@code item} carries {@code flag} —
     * the port of C's {@code object_flag_is_known} ({@code obj-knowledge.c}).
     *
     * <p>Three independent routes to "yes", tried in the same order C tries them, any one of which
     * is sufficient:
     * <ol>
     *   <li>The item is {@link ItemObject#isFullyKnown() fully known}, so every flag on it is
     *   readable regardless of how it got that way.</li>
     *   <li>The flag is on the player's own rune knowledge, {@code player}'s
     *   {@link Player#getItemKnowledge()} — the port of C's {@code p->obj_k}, checked with
     *   {@link KnownObject#flagIsKnown(ObjectFlag)} (C's {@code of_has(p->obj_k->flags, flag)}).
     *   Once any item has taught the player a rune, every item shows that flag from then on.</li>
     *   <li>The item's own known-shadow, {@code item}'s {@link ItemObject#getKnown()} (the port of
     *   C's {@code obj->known}), already has the flag recorded on it — {@code of_has(obj->known
     *   ->flags, flag)} — meaning this particular item has had its own chance to display the flag
     *   even though the player-wide rune is not yet learned.</li>
     * </ol>
     * Failing all three, the flag is not known and the method answers false.
     *
     * <p>The third route reads the known half without a null test, as C does, so an item with no
     * known half throws here where C dereferences a null pointer.
     *
     * <p>Function objectFlagIsKnown coded before 260924, commented in full on 261005.
     *
     * @param player the player asking
     * @param item   the object being asked about
     * @param flag   the flag whose knowledge is in question
     * @return true if the player is currently entitled to see {@code flag} on {@code item}
     */
    public static boolean objectFlagIsKnown(Player player, ItemObject item, ObjectFlag flag) {
        if (item.isFullyKnown()) return true;

        if (player.getItemKnowledge().flagIsKnown(flag)) return true;

        return item.getKnown().getObjectFlags().has(flag);
    }

    /**
     * Checks whether the player is entitled to be told that {@code curse} carries {@code flag} —
     * the curse-shaped counterpart to {@link #objectFlagIsKnown}, itself the port of C's
     * {@code object_flag_is_known} ({@code obj-knowledge.c}). C never calls that function with a
     * curse, so this is the port's own extension of it to a {@link Curse}. A curse is not an object
     * here, but it owns one - {@link Curse#getItemObject()}, C's {@code curse->obj} - and every
     * test below is {@link #objectFlagIsKnown}'s test made against that object, in the same order:
     *
     * <ol>
     *   <li>The curse's object is {@link ItemObject#isFullyKnown() fully known}, so every flag it
     *   grants is readable regardless of how it got that way.</li>
     *   <li>The flag is on the player's own rune knowledge, {@code player}'s
     *   {@link Player#getItemKnowledge()} — the port of C's {@code p->obj_k}, checked with
     *   {@link KnownObject#flagIsKnown(ObjectFlag)} (C's {@code of_has(p->obj_k->flags, flag)}).
     *   Once any item has taught the player a rune, every curse shows that flag from then on.</li>
     *   <li>The known half of the curse's object, {@code curse.getItemObject().getKnown()} (C's
     *   {@code curse->obj->known}), already has the flag recorded on it — meaning this particular
     *   curse has had its own chance to display the flag even though the player-wide rune is not
     *   yet learned.</li>
     * </ol>
     * Failing all three, the flag is not known and the method answers false.
     *
     * <p>As in {@link #objectFlagIsKnown}, the third route reads the known half without a null
     * test, so a curse whose object has no known half throws here. C gives every curse object one
     * when it loads the curse data ({@code write_curse_kinds} in {@code obj-init.c}).
     *
     * <p>Function curseObjectFlagIsKnown coded before 260924, commented in full on 261007.
     *
     * @param player the player asking
     * @param curse  the curse being asked about
     * @param flag   the flag whose knowledge is in question
     * @return true if the player is currently entitled to see {@code flag} on {@code curse}
     */
    public static boolean curseObjectFlagIsKnown(Player player, Curse curse, ObjectFlag flag) {
        if (curse.getItemObject().isFullyKnown()) return true;

        if (player.getItemKnowledge().flagIsKnown(flag)) return true;

        return curse.getItemObject().getKnown().getObjectFlags().has(flag);
    }

    /**
     * Checks whether the player is entitled to be told that {@code curse} carries a resistance
     * (or vulnerability) to {@code element} — the curse-shaped counterpart to C's
     * {@code object_element_is_known} ({@code obj-knowledge.c}), which asks the same question of
     * an {@code obj} but is never called with a curse. A curse owns an object of its own,
     * {@link Curse#getItemObject()} (C's {@code curse->obj}), and each test below is C's test made
     * against that object. The item-shaped sibling is
     * {@link KnownObject#objectElementIsKnown(Player, ItemObject, ElementEnum)}.
     *
     * <p>The two {@code ELEM_NONE}/{@code ELEM_MAX} sentinels answer false outright, matching C's
     * {@code element < 0 || element >= ELEM_MAX} test. Past that, three independent routes to
     * "yes", tried in the same order C tries them:
     * <ol>
     *   <li>The curse's object is {@link ItemObject#isFullyKnown() fully known}.</li>
     *   <li>The player's own rune knowledge already covers this element — {@code player}'s
     *   {@link Player#getItemKnowledge()} (C's {@code p->obj_k}), read through
     *   {@link KnownObject#getElementResistInfo()} (C's
     *   {@code obj_k->el_info[element].res_level}). Once any item has taught the player the rune,
     *   every curse shows the resistance from then on.</li>
     *   <li>The known half of the curse's object, {@code curse.getItemObject().getKnown()} (C's
     *   {@code curse->obj->known}), already carries a non-zero {@link ElementInfo#getResLevel()}
     *   for this element in its {@code getElInfo()} map — meaning this particular curse has had
     *   its own chance to display the resistance even though the player-wide rune is not yet
     *   learned. A missing map entry and an entry whose level is exactly zero answer the same as
     *   each other, matching C's zero-initialized array read.</li>
     * </ol>
     * Failing all three, the element is not known and the method answers false.
     *
     * <p>The third route reads the known half without a null test, so a curse whose object has no
     * known half throws here; C gives every curse object one when it loads the curse data
     * ({@code write_curse_kinds} in {@code obj-init.c}).
     *
     * <p>Function objectElementIsKnown coded before 260924, fixed on 260924 to take the
     * {@code player} parameter and read {@link KnownObject#getElementResistInfo()} — the earlier
     * version answered only from the curse's own known-shadow and so never reflected the player's
     * rune knowledge, and its last two branches duplicated one lookup rather than reading the
     * curse's known-shadow once — commented in full on 261007, the references to {@code Curse}
     * methods that no longer exist replaced by the curse's object on 261007.
     *
     * @param player  the player asking
     * @param curse   the curse being asked about
     * @param element the element whose knowledge is in question
     * @return true if the player is currently entitled to see resistance to {@code element} on
     * {@code curse}
     */
    public static boolean objectElementIsKnown(Player player, Curse curse, ElementEnum element) {
        if (element == ElementEnum.ELEM_NONE || element == ElementEnum.ELEM_MAX)
            return false;

        // Object fully known is yes
        if (curse.getItemObject().isFullyKnown()) return true;

        // Known element means yes
        if (player.getItemKnowledge().getElementResistInfo().getOrDefault(element, false))
            return true;

        // Object has been exposed to the element
        ElementInfo elementInfo = curse.getItemObject().getKnown().getElInfo().getOrDefault(element, null);
        return elementInfo != null && elementInfo.getResLevel() != 0;
    }

    /**
     * Reports whether an object is an artifact that the player knows to be one, the port of
     * {@code obj_is_known_artifact} in {@code obj-util.c}.
     *
     * <p>Both halves must agree. The real object must carry an artifact
     * ({@link ItemObject#isArtifact}), it must have a known half, and that known half must
     * itself carry an artifact ({@link ItemObject#isKnownArtifact}). An artifact the player has not yet
     * identified is therefore not a known artifact, and nor is a known half whose real object has
     * no artifact.
     *
     * <p>This is not {@link ItemObject#isKnownArtifact}, which is the port of
     * {@code object_is_known_artifact} in {@code obj-knowledge.c} and looks only at the known half.
     * The two C functions are used at different sites, so the port keeps them apart. The
     * {@code null} test on the known half is redundant with the one inside
     * {@link ItemObject#isKnownArtifact}, and is kept so the clauses read in C's order.
     *
     * <p>Function objIsKnownArtifact coded on 261008 / commented in full on 261008.
     *
     * @param obj the object to test; not {@code null}, as C dereferences it
     * @return {@code true} if {@code obj} is an artifact and its known half records that artifact
     */
    public static boolean objIsKnownArtifact(ItemObject obj) {
        if (!obj.isArtifact()) return false;
        if (obj.getKnown() == null) return false;
        return obj.isKnownArtifact();
    }

    /**
     * The pair of counts {@link ObjectUtils#quiverAbsorbNum} takes in and hands back - how many of an object
     * can go to the quiver, and how many of the offered pack slots are left unspent.
     *
     * <p>Exists only because of a difference in how the two languages pass things. C declares two
     * {@code int}s and passes their addresses (the signature of {@code quiver_absorb_num} in
     * {@code obj-gear.c}), so
     * {@code quiver_absorb_num} writes back into the caller's own storage. The port cannot take an
     * address, so the two travel together as a value in and a value out. Compare {@link PlayerCalcs.Extras},
     * which solves the same problem for {@code calc_shapechange}.
     *
     * <p>On the way in only {@code noToPack} is read, as the maximum number of extra pack slots the
     * quiver may claim; {@code numToQuiver} is ignored. On the way out both carry answers.
     *
     * <p>Record SplitBetweenPackAndQuiver coded on 260822, commented in full on 260824.
     *
     * @param numToQuiver the number of items that can be added to the quiver
     * @param noToPack    the number of pack slots offered, and on return those left unspent
     */
    private record SplitBetweenPackAndQuiver(int numToQuiver, int noToPack) {
    }
}
