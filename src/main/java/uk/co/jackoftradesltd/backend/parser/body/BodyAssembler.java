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

package uk.co.jackoftradesltd.backend.parser.body;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.middle.objects.enums.EquipmentSlotsEnum;
import uk.co.jackoftradesltd.middle.player.EquipSlot;
import uk.co.jackoftradesltd.middle.player.PlayerBody;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns each {@link BodyParseRecord} parsed from {@code body.txt} into a {@link PlayerBody} —
 * a named, ordered set of equipment slots. This is the Java port of the two record handlers in
 * [C] {@code init.c}, {@code parse_body_body} and {@code parse_body_slot}.
 *
 * <p>Every record is one body: a name plus its {@code slot:} lines in file order. For each slot the
 * raw type string is resolved to an {@link EquipmentSlotsEnum} ({@code EquipmentSlotsEnum.lookup}) and paired
 * with its display name into an {@link EquipSlot}. The slots are kept in declared order, as C's
 * {@code parse_body_slot} appends each new slot to the tail of the body's list, and a slot's index
 * is its identity (C's gear system addresses equipment by slot number).
 *
 * <p>As C's {@code parse_body_slot} ends the whole {@code body.txt} load with
 * {@code PARSE_ERROR_INVALID_FLAG} on a slot type it cannot find, so does this assembler: the bad
 * value is logged and thrown as a {@link DataFileParseException}, and no record is skipped.
 *
 * <p>The two sentinels of the slot-type enum, {@code NONE} and {@code MAX}, are refused in every
 * spelling the lookup would accept, though the enum lookup itself finds them. See
 * {@link #assemble}.
 *
 * <p>Only the two record handlers are here. The rest of C's {@code body_parser} lives elsewhere:
 * the {@code body:} / {@code slot:} line pairing is the grammar's ({@code BodyGrammar.g4}), and
 * the scan for {@code z_info->equip_slots_max} that opens {@code finish_parse_body} is
 * {@code PlayerRegistry.setPlayerBodies}. C's {@code PARSE_ERROR_MISSING_RECORD_HEADER}, a
 * {@code slot:} line before any {@code body:} line, cannot reach this class, as a
 * {@link BodyParseRecord} always starts with its body.
 *
 * <p>Class BodyAssembler coded before 260915, commented in full on 261023, updated on 261105 for the
 * removal of the soft-error path, lookup wording updated on 261214, sentinel note added on 261214,
 * re-checked against {@code parse_body_body} and {@code parse_body_slot} on 261214.
 *
 * @author Rowan Crowther
 */
public class BodyAssembler implements Assembler<BodyParseRecord, List<PlayerBody>> {
    /**
     * The logger this assembler writes to: a fatal message, with the same text, just before each
     * {@link DataFileParseException} it throws.
     *
     * <p>Field logger coded before 260915, commented in full on 261023.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Assembles the parsed body records into {@link PlayerBody} templates, one per record, in the
     * order the records arrive. That order is already C's: {@code parse_body_body} pushes each new
     * body onto the head of its list, so {@code bodies} runs in <em>reverse</em> file order, and the
     * grammar reproduces that with {@code addFirst}; this method does not reorder them.
     *
     * <p>Each slot's type is resolved as C's {@code parse_body_slot} resolves it with
     * {@code lookup_flag} against the {@code slots[]} table built from {@code list-equip-slots.h}:
     * <ul>
     *   <li><strong>A listed type</strong> such as {@code WEAPON} or {@code BODY_ARMOR} becomes
     *       {@code EQUIP_WEAPON} or {@code EQUIP_BODY_ARMOR}, through
     *       {@link EquipmentSlotsEnum#lookup}. C compares with {@code streq}, so it is case-sensitive
     *       and takes only the bare name; the Java lookup ignores case and takes the {@code EQUIP_}
     *       prefix as optional, so {@code weapon} and {@code EQUIP_WEAPON} resolve here where C
     *       refuses them. Accepted for every enum lookup ({@code docs/Accepted_Deviations.md},
     *       "Enum lookups").</li>
     *   <li><strong>{@code NONE}</strong> ends the load. C's table does hold it, at index 0, but
     *       {@code lookup_flag} starts its search at {@code FLAG_START} (1), runs off the end and
     *       returns {@code FLAG_END} (0), which {@code parse_body_slot} rejects. The Java lookup
     *       finds {@code EQUIP_NONE}, so it is refused here after the lookup, by comparing the
     *       constant the lookup returned. The refusal has no spelling rule of its own: it follows the
     *       lookup, so {@code NONE}, {@code none}, {@code None}, {@code EQUIP_NONE} and
     *       {@code equip_none} are all refused, as is any other spelling the lookup resolves to the
     *       sentinel.</li>
     *   <li><strong>{@code MAX}</strong> ends the load. It is not in C's table at all, but
     *       the Java lookup finds {@code EQUIP_MAX}, so it too is refused after the lookup, by the
     *       constant returned, in every spelling the {@code NONE} entry above lists.</li>
     *   <li><strong>Any other type</strong> ends the load, when {@link EquipmentSlotsEnum#lookup}
     *       answers {@code null}.</li>
     * </ul>
     * A repeated type is kept as a separate slot, as C keeps it: the stock Humanoid body has two
     * {@code RING} slots. The slot count, C's {@code b->count++} per slot, is the size of the list
     * handed to {@link PlayerBody#setSlots}.
     *
     * <p>A record with no {@code slot:} lines is a body with no slots, not an error. C's
     * {@code parse_body_body} allocates the body with a count of 0 and nothing later requires a
     * slot, so here the slot loop runs zero times and {@link PlayerBody#setSlots} is handed an empty
     * list, which it accepts.
     *
     * <p>Function assemble coded before 260915, commented in full on 260915, rewritten for the
     * load-ending errors on 261023, slotless-body note added on 261214, lookup wording updated on 261214,
     * sentinel spellings described on 261214, sentinel refusal moved to follow the lookup on 261214.
     *
     * @param records  the raw {@link BodyParseRecord}s, in the order the grammar produced them
     * @param filename the name of the data file, used in the error messages
     * @return the assembled {@link PlayerBody}s, in record order, each with its slots in declared
     *         order
     * @throws DataFileParseException on a slot type that is {@code NONE} or {@code MAX} in any case,
     *                                with or without the {@code EQUIP_} prefix, or one that names
     *                                no {@link EquipmentSlotsEnum} member
     */
    @Override
    public List<PlayerBody> assemble(@NotNull List<BodyParseRecord> records,
                                     String filename) {
        List<PlayerBody> bodies = new ArrayList<>();

        for (BodyParseRecord record : records) {
            int line = record.line();
            String bodyName = record.bodyName();
            List<EquipSlot> equipSlots = new ArrayList<>();
            for (BodyParseRecord.BodySlotRecord slot : record.slots()) {
                String slotType = slot.slotType();
                String slotName = slot.slotName();
                EquipmentSlotsEnum slotEquipType = EquipmentSlotsEnum.lookup(slotType);
                if (slotEquipType == null) {
                    throw createError("an invalid equipment slot value: ", line, filename, slotType + ":" + slotName);
                }
                // Load-bearing: EquipmentSlotsEnum has EQUIP_NONE and EQUIP_MAX, so the lookup above
                // returns a real constant for both and the null check never catches them. C refuses
                // both: lookup_flag starts at FLAG_START (1), so NONE is never matched, and MAX is not
                // in slots[] at all.
                if (slotEquipType == EquipmentSlotsEnum.EQUIP_NONE || slotEquipType == EquipmentSlotsEnum.EQUIP_MAX) {
                    throw createError("an invalid sentinel equipment slot value: ", line, filename, slotType + ":" + slotName);
                }
                equipSlots.add(new EquipSlot(slotEquipType, slotName));
            }

            PlayerBody body = new PlayerBody(bodyName);
            body.setSlots(equipSlots);
            bodies.add(body);
        }

        return bodies;
    }

    /**
     * Builds the exception for a slot type the assembler refuses, and logs the same text at fatal
     * level first. The caller throws the result, so the load ends on the first bad slot, as C's does.
     *
     * <p>The message reads {@code Body starting at line: N of file: F has <errorType><value>}, where
     * {@code N} is the line of the body's {@code body:} line, not of the offending {@code slot:} line,
     * as a {@link BodyParseRecord} records only the former.
     *
     * <p>Function createError coded before 261214, commented in full on 261214.
     *
     * @param errorType the phrase that completes "has ", ending in a colon and a space
     * @param line      the line the body record begins on
     * @param filename  the data file's name
     * @param value     the offending slot as it was written, {@code TYPE:name}
     * @return the exception to throw
     */
    private static DataFileParseException createError(String errorType, int line, String filename, String value) {
        String msg = "Body starting at line: "  + line + " of file: " + filename +
                " has " + errorType + value;
        logger.fatal(msg);
        return new DataFileParseException(msg);
    }
}
