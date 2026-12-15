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

import java.util.List;

/**
 * Shallowly immutable extraction record for one {@code body.txt} entry: the raw, still-unresolved
 * fields (body name plus its ordered equip slots) parsed by the grammar, later turned into the
 * {@code PlayerBody} domain type by {@link BodyAssembler}.
 *
 * <p>Only the components are fixed: none can be reassigned, but {@code slots} is the list the
 * grammar built (an {@code ArrayList}), held as given and not copied, so a caller could still add
 * to or remove from it. Today nothing does: the grammar's {@code bodyType} rule hands the list over
 * once it has finished adding, and {@link BodyAssembler} only reads it. Parked on 261214: make the
 * record fully immutable later, by copying the list in a compact constructor
 * ({@code slots = List.copyOf(slots)}). See {@code docs/Parked.md}.
 *
 * <p>Record BodyParseRecord coded before 261214, commented in full on 261214, shallow
 * immutability and its parked fix noted on 261214.
 *
 * @param bodyName the body's display name
 * @param slots    the body's {@code slot:} lines, in declared order — order is significant,
 *                 since a slot's index in this list becomes its identity in the assembled
 *                 {@code PlayerBody}
 * @param line     the source line the record begins on, for error reporting
 * @author Rowan Crowther
 */
public record BodyParseRecord(String bodyName,
                              List<BodySlotRecord> slots,
                              int line) {
    /**
     * One raw {@code slot:} line within a body record: an equipment slot type paired with its
     * display name, not yet resolved to an
     * {@link uk.co.jackoftradesltd.middle.objects.enums.EquipmentSlotsEnum}.
     *
     * <p>Nothing is checked here: the type is the text exactly as the {@code slot:} line wrote it.
     * Through the grammar that is upper case only, since {@code BodyLexer}'s {@code SLOT_NAME} takes
     * just {@code A} to {@code Z} and {@code _}, and a lower-case type is a lexer error that never
     * reaches a record. It may be bare ({@code BODY_ARMOR}, as the shipped {@code body.txt} writes
     * it) or {@code EQUIP_}-prefixed. A hand-built record, as {@code BodyAssemblerTest} makes, may
     * carry any case. {@link BodyAssembler} resolves or refuses it.
     *
     * <p>Record BodySlotRecord coded before 261214, commented in full on 261214, slot type wording
     * updated on 261214.
     *
     * @param slotType the slot type name as written in the file, unresolved
     * @param slotName the slot's display name, e.g. {@code "body"} or {@code "left hand"}
     */
    public record BodySlotRecord(String slotType, String slotName) {
    }
}
