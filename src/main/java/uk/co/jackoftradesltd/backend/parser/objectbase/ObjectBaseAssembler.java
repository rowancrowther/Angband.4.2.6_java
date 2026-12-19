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

package uk.co.jackoftradesltd.backend.parser.objectbase;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.enums.ElementEnum;
import uk.co.jackoftradesltd.channel.parser.Assembler;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.enums.ElementInfoEnum;
import uk.co.jackoftradesltd.middle.objects.ElementInfo;
import uk.co.jackoftradesltd.middle.objects.ObjectBase;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectFlag;
import uk.co.jackoftradesltd.middle.objects.enums.ObjectKindFlag;
import uk.co.jackoftradesltd.middle.objects.enums.TValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Assembles the raw {@link ObjectBaseParseRecord}s parsed from {@code object_base.txt} into the
 * finished {@link ObjectBase} domain objects (reader &rarr; ParseRecord &rarr; assembler &rarr;
 * domain).
 *
 * <p>It stands in for the resolving half of the {@code parse_object_base_*} handlers in
 * {@code obj-init.c}: {@code parse_object_base_name} (the tval and the name),
 * {@code parse_object_base_graphics} (the colour), {@code parse_object_base_break},
 * {@code parse_object_base_max_stack} and {@code parse_object_base_flags}, together with the
 * zeroed slot {@code finish_parse_object_base} leaves in {@code kb_info} for a tval the file
 * does not mention. The other half of those handlers, copying the file-wide {@code default:}
 * values into each new record, is done by the grammar before a record reaches this class.
 *
 * <p>Every field that cannot be resolved ends the load. C's handler returns a parser error and
 * {@code init_angband} quits, so this class logs the message at fatal level and throws
 * {@link DataFileParseException} naming the record's line and the file; no record is skipped. The
 * cases are an unknown tval, a flag that is
 * neither an object flag, a kind flag nor an element flag, a {@code HATES_} or {@code IGNORE_}
 * flag whose element does not exist, the bare token {@code NONE}, and a break chance or maximum
 * stack that {@link ParseUtils#parseIntString} cannot read. An unknown colour is the one
 * unresolved field that is not an error: C falls back to white, and so does this class. A record
 * with no colour at all keeps the zero that C's copied defaults hold, which is
 * {@link ColourEnum#COLOUR_DARK}.
 *
 * <p>The checks run in a different order from C's, which meets the lines of a record in file
 * order: here the tval is checked first, then the flags, then the two numbers. A record with more
 * than one fault therefore reports a different one first, and the load ends either way.
 *
 * <p>Class ObjectBaseAssembler coded before 260915, commented in full on 261028, updated on 261105
 * for the removal of the soft-error path, checked against {@code obj-init.c} again on 261107.
 *
 * @author Rowan Crowther
 */
public class ObjectBaseAssembler implements Assembler<ObjectBaseParseRecord, List<ObjectBase>> {
    /**
     * Receives the message of each fatal path, at fatal level, just before the
     * {@link DataFileParseException} carrying the same text is thrown. Nothing else is logged.
     *
     * <p>Field logger coded before 260915, commented in full on 261028.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * Resolve every parsed {@code object_base.txt} record into an {@link ObjectBase}: the tval
     * name to {@link TValue}, the colour to {@link ColourEnum}, each flag to an element, a kind
     * flag or an object flag, and the two numeric fields to {@code int}s. An unresolvable field
     * ends the load with a {@link DataFileParseException} (see the class comment). After every
     * record is processed, a synthetic {@code TV_NONE} base is appended unconditionally; it is
     * not driven by any parsed record.
     *
     * <p><b>Tval.</b> {@link TValue#fromName} stands in for {@code tval_find_idx}, so a number, a
     * display name in any case and either spelling of "armour" all resolve, and anything else is
     * fatal. An empty plural name becomes a {@code null} name, as C's {@code name} stays
     * {@code NULL} when the optional {@code name:} argument is absent.
     *
     * <p><b>Colour.</b> {@link ColourEnum#fromCode(String)} reads a single character as an index
     * character and anything longer as a name matched without regard to case, as
     * {@code parse_object_base_graphics} chooses between {@code color_char_to_attr} and
     * {@code color_text_to_attr}. Both answer {@code null} for an unknown colour where C answers
     * white, so a {@code null} from a non-empty colour is turned into
     * {@link ColourEnum#COLOUR_WHITE} here. A single space is {@link ColourEnum#COLOUR_DARK}
     * without a search, as in {@code color_char_to_attr}.
     *
     * <p>An empty colour means the record had no {@code graphics:} line. C never calls its colour
     * handler then, so the record keeps the zero that the copied {@code default} record holds,
     * which is the dark colour, and this method gives {@link ColourEnum#COLOUR_DARK} too.
     *
     * <p>The name {@code Shade} is an unknown colour like any other, so it is white, as in C:
     * C's {@code color_table} has no row of that name, and {@link ColourEnum} has no such
     * constant.
     *
     * <p><b>Flags.</b> {@code parse_object_base_flags} offers each token to three tables, the
     * object flags, the kind flags and the element flags, and the token is valid if any of them
     * accepts it. This method does the same. Every token gets all three lookups, each table that
     * accepts it sets its bit, and a token that none accepts ends the load with the message
     * "illegal flag value". The tokens are checked in file order, so the first bad one ends the
     * load, as C's loop stops at the first one.
     *
     * <p>The object and kind lookups are exact ({@link ObjectFlag#lookupStrictNoSentinel} and
     * {@link ObjectKindFlag#lookupStrictNoSentinel}): the token must be the bare C name in upper
     * case, as {@code lookup_flag} compares it, so {@code show_dice}, {@code KF_SHOW_DICE} and
     * {@code OF_FEATHER} are refused. Both skip the placeholder at index 0 of their table, so
     * {@code NONE}, {@code OF_NONE} and {@code KF_NONE} are refused too, with the same message as
     * any other bad flag, because C has one error for all of them. {@code MAX} is the one name
     * that sits in both tables after the placeholder, so it switches on {@code KF_MAX} and
     * {@code OF_MAX} together, and no other name is in both.
     *
     * <p>A token is an element flag when it has an underscore, the text before the first
     * underscore (the tag) is a prefix of {@code HATES} or of {@code IGNORE}, and the text after
     * it names a real element. C compares only as many characters of the keyword as the tag has,
     * with {@code strncmp}, so {@code H_ACID} and {@code IGN_ACID} count. The matching hates (or
     * ignores) bit is then set on the base. {@code IGNORE} is tested before {@code HATES}, as in C,
     * which matters only for an empty tag (a prefix of both keywords, so {@code _ACID} ignores);
     * the grammar's letter-initial flag token cannot produce one.
     *
     * <p>The element name is found with {@link ElementEnum#lookupNoSentinel}, so {@code ELEM_NONE}
     * and {@code ELEM_MAX} are not elements and {@code HATES_NONE} and {@code IGNORE_MAX} are
     * refused. That lookup folds the case and takes the {@code ELEM_} prefix as optional, so
     * {@code HATES_acid} and {@code HATES_ELEM_ACID} load where C refuses them. These are accepted
     * deviations (the prefix is recorded in {@code docs/Accepted_Deviations.md} under
     * "{@code ElementEnum.lookup} takes the {@code ELEM_} prefix as optional, where C finds only
     * the bare name"; the case is pinned by
     * {@code anElementNameInOtherCaseIsAcceptedHereWhereCRefusesIt} in
     * {@code ObjectBaseAssemblerTest}).
     *
     * <p>A bad tag is not an error by itself. A token whose tag is a prefix of neither keyword,
     * but whose text after the underscore names an element, is simply not an element flag, and
     * the object and kind tables still get their turn. {@code IMPAIR_MANA} is that case: it is an
     * object flag, and its {@code MANA} is also an element. {@code LOVES_ACID} is accepted by none
     * of the three and is refused. A token with no underscore never reaches the element step.
     *
     * <p><b>Numbers.</b> {@link ParseUtils#parseIntString} reads the break chance and maximum
     * stack as {@code parser_getint} does. Empty text gives 0, which is what C stores when a
     * file supplies only one of the two {@code default:} values, and a negative value is stored
     * as given. Accepted deviation ("An integer too big for its C type is clamped, where C wraps
     * it" in {@code docs/Accepted_Deviations.md}): a value outside the range of an {@code int} is
     * clamped to it, where C keeps the low 32 bits.
     *
     * <p><b>The sentinel.</b> C's {@code finish_parse_object_base} copies each record into
     * {@code kb_info}, one slot per tval, so a tval the file does not mention is left as a
     * zeroed slot. The appended {@code TV_NONE} base is that zeroed slot for tval 0: no name,
     * {@link ColourEnum#COLOUR_DARK}, no flags, no break chance and no stack limit. The list
     * itself is in file order. C indexes by tval, so order does not matter to it, and when two
     * records name the same tval it keeps the earlier one, which a first-match search of this list
     * finds too.
     *
     * <p>Function assemble coded before 260915, commented in full on 261028, colour and flag
     * paragraphs corrected on 261107, updated on 261120 for the removal of {@code COLOUR_SHADE},
     * flag paragraphs rewritten on 261219 for the exact-match, three-table flag lookups.
     *
     * @param records  the raw object-base records from the grammar, in file order, with the
     *                 {@code default:} values already folded in
     * @param filename the file the records came from, named in the message of each failure
     * @return the assembled object bases in file order, followed by the {@code TV_NONE} sentinel
     * @throws DataFileParseException if a tval, flag, break chance or maximum stack cannot be
     *                                resolved
     */
    @Override
    public List<ObjectBase> assemble(@NotNull List<ObjectBaseParseRecord> records,
                                    String filename) {
        List<ObjectBase> results = new ArrayList<>();

        for (ObjectBaseParseRecord record : records) {
            int line = record.line();
            
            String name = record.name().isEmpty() ? null : record.name();
            String rawTVal = record.tVal();
            TValue tVal;
            tVal = TValue.fromName(rawTVal);
            if (tVal == null) {
                String msg = "Object base starting at line: " + line + " of file: " + filename + " has " +
                        "an illegal tValue value: " + rawTVal;
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            String rawColour = record.colour();
            ColourEnum colour;
            colour = ColourEnum.fromCode(rawColour);
            // A colour that names nothing is white, as in C. An empty colour means the record had no
            // graphics: line, so C never ran its handler and the copied default's zero (dark) stays.
            if (colour == null && !rawColour.isEmpty()) {
                colour = ColourEnum.COLOUR_WHITE;
            } else if (colour == null) {
                colour = ColourEnum.COLOUR_DARK;
            }
            Flag<ObjectKindFlag> kindFlag = new Flag<>(ObjectKindFlag.class);
            Flag<ObjectFlag> oFlags = new Flag<>(ObjectFlag.class);
            Map<ElementEnum, ElementInfo> elementInfoMap = new HashMap<>();
            for (String flag : record.flags()) {
                // C offers every token to all three tables, and each table that accepts it sets its
                // bit. They do not exclude each other, which is how MAX (in both the object and kind
                // tables) sets both bits. The object and kind lookups are exact and skip the NONE
                // slot at index 0, as lookup_flag does.
                String eString = stripHatesIgnores(flag);
                ElementEnum element = null;
                ObjectFlag oFlag = ObjectFlag.lookupStrictNoSentinel(flag);
                ObjectKindFlag kFlag = ObjectKindFlag.lookupStrictNoSentinel(flag);
                if (!eString.isEmpty()) {
                    element = ElementEnum.lookupNoSentinel(eString);
                }
                
                boolean flagFound = false;
                if (oFlag != null) {
                    flagFound = true;
                    oFlags.on(oFlag);
                } 
                
                if (kFlag != null) {
                    flagFound = true;
                    kindFlag.on(kFlag);
                }
                
                if (element != null) {
                    // A tag that is no prefix of HATES or IGNORE sets nothing and is not an error
                    // here: a table above may already own the token (IMPAIR_MANA is an object flag
                    // whose text after the underscore is also an element). Only a token that none
                    // of the three accepts is refused, below.
                    HatesIgnores hatesIgnores = returnHatesIgnores(flag);
                    if (hatesIgnores == HatesIgnores.HATES) {
                        flagFound = true;
                        elementInfoMap.computeIfAbsent(element, k -> new ElementInfo()).on(ElementInfoEnum.EL_INFO_HATES);
                    } else if (hatesIgnores == HatesIgnores.IGNORES) {
                        elementInfoMap.computeIfAbsent(element, k -> new ElementInfo()).on(ElementInfoEnum.EL_INFO_IGNORE);
                        flagFound = true;
                    }
                }
                
                if (!flagFound) {
                    String msg = "Object base starting at line: " + line + " of file: " + filename + " has " +
                            "an illegal flag value: " + flag;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
            }
            int breakChance = ParseUtils.parseIntString("Object base", record.breakChance(), line, filename, "break chance");
            int maxStack = ParseUtils.parseIntString("Object base", record.maxStack(), line, filename, "max stack");

            results.add(new ObjectBase(tVal, name, colour, kindFlag, elementInfoMap, breakChance, maxStack, oFlags));
        }

        // C's kb_info is zero-allocated, one slot per tval. This is the slot for tval 0, which no
        // record drives, so it is added whether or not the file had any records.
        results.add(new ObjectBase(TValue.TV_NONE, null, ColourEnum.COLOUR_DARK,
                new Flag<>(ObjectKindFlag.class), new HashMap<>(),
                0, 0, new Flag<>(ObjectFlag.class)));

        return results;
    }

    /**
     * Cut a flag token down to the text after its first underscore, which is the part that may
     * name an element. This is the first half of C's {@code grab_element_flag} in
     * {@code obj-init.c}, whose {@code strchr(flag_name, '_')} finds the underscore and whose
     * {@code under + 1} is the element name.
     *
     * <p>Only the <em>first</em> underscore counts, so {@code HATES_HOLY_ORB} gives
     * {@code HOLY_ORB} and {@code IGNORE_ELEM_ACID} gives {@code ELEM_ACID}. A token with no
     * underscore gives the empty string, which {@link #assemble} treats as "not an element flag":
     * C's {@code grab_element_flag} returns false at once for it. Nothing here checks that the
     * result is an element; {@link ElementEnum#lookupNoSentinel} does that.
     *
     * <p>Method stripHatesIgnores coded before 261219, commented in full on 261219.
     *
     * @param token one flag token from the record, such as {@code HATES_ACID}
     * @return the text after the first underscore, or {@code ""} if the token has none
     */
    private String stripHatesIgnores(String token) {
        if (!token.contains("_")) return "";
        
        return token.substring(token.indexOf("_") + 1);
    }

    /**
     * Decide whether a flag token's tag, the text before its first underscore, says "hates" or
     * "ignores". This is the {@code strncmp} half of C's {@code grab_element_flag} in
     * {@code obj-init.c}, which compares the token with {@code "IGNORE"} and then {@code "HATES"}
     * for only as many characters as the tag has.
     *
     * <p>The tag need only be a prefix of the keyword, so {@code H}, {@code HAT} and {@code HATES}
     * all answer {@link HatesIgnores#HATES}, and {@code IGN} answers {@link HatesIgnores#IGNORES}.
     * A tag longer than the keyword ({@code HATESX}) or matching neither ({@code LOVES},
     * {@code IMPAIR}) answers {@link HatesIgnores#NONE}, and so does a token with no underscore.
     * {@code IGNORE} is tested first, as in C, and that order matters for exactly one tag: the
     * empty one, which is a prefix of both keywords. {@code strncmp} with a length of 0 is always
     * equal, so {@code _ACID} answers {@link HatesIgnores#IGNORES} here as it sets
     * {@code EL_INFO_IGNORE} in C. No data file can produce an empty tag, because the grammar's
     * flag token starts with a letter; it is pinned by {@code anEmptyTagIsIgnoreAsInC} in
     * {@code ObjectBaseAssemblerTest}.
     *
     * <p>This method does not look at the element. The caller asks for it only after the text
     * after the underscore has resolved to a real element.
     *
     * <p>Method returnHatesIgnores coded before 261219, commented in full on 261219 (test order
     * changed to IGNORE first, as in C, and rewritten on 261219).
     *
     * @param token one flag token from the record, such as {@code IGN_FIRE}
     * @return {@link HatesIgnores#HATES}, {@link HatesIgnores#IGNORES} or
     *         {@link HatesIgnores#NONE} if the tag is neither
     */
    private HatesIgnores returnHatesIgnores(String token) {
        if (!token.contains("_")) return HatesIgnores.NONE;
        
        // C's strncmp compares only as many characters as the tag has, so the tag need only be a
        // prefix of the keyword (H_ACID, IGN_ACID). IGNORE is tried first, as in C, which matters
        // only for an empty tag (a prefix of both keywords), and the grammar cannot produce one.
        String tag = token.substring(0, token.indexOf("_"));

        if ("IGNORE".startsWith(tag)) return HatesIgnores.IGNORES;

        if ("HATES".startsWith(tag)) return HatesIgnores.HATES;
        
        return HatesIgnores.NONE;
    }

    /**
     * The meaning of an element flag's tag, as {@code returnHatesIgnores} reads it. C has no such
     * type: {@code grab_element_flag} in {@code obj-init.c} tests the tag with {@code strncmp}
     * and sets {@code EL_INFO_IGNORE} or {@code EL_INFO_HATES} on the spot.
     *
     * <p>Enum HatesIgnores coded before 261219, commented in full on 261219.
     */
    private enum HatesIgnores {
        /** The tag is a prefix of {@code HATES}: the base's kinds are damaged by the element. */
        HATES,
        /** The tag is a prefix of {@code IGNORE}: the base's kinds are not damaged by it. */
        IGNORES,
        /** The tag is neither, or the token has no tag: not an element flag. */
        NONE
    }
}
