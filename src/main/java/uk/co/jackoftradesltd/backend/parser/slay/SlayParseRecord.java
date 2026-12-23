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

package uk.co.jackoftradesltd.backend.parser.slay;

/**
 * The raw parse record for one entry in {@code slay.txt} - an unresolved
 * snapshot of the directive values produced by {@code SlayGrammar} and consumed
 * by {@link SlayAssembler}. It holds as text what C's {@code parse_slay_*} handlers
 * ({@code obj-init.c}) write straight into a {@code struct slay} ({@code object.h}):
 * every directive value is a raw {@link String}, and no flag or base lookup or
 * integer parsing happens here - that is the assembler's job.
 * <p>
 * The one {@code struct slay} member with no component here is {@code next}, the list
 * link: the records travel in a list instead, in file order, where C's list runs last
 * first. The one component the struct lacks is {@code line}, which C's parser tracks
 * itself.
 * <p>
 * The grammar defaults each absent directive to the empty string, so a slay that
 * targets a race flag arrives with {@code base == ""} and one that targets a
 * base arrives with {@code raceFlag == ""}. Which of the two is populated, and
 * the mutual-exclusion rule between them, are interpreted downstream in the
 * assembler, not here.
 * <p>
 * A {@code race-flag:} or {@code base:} line repeated in one record arrives as the
 * text {@code ERROR}, which {@code SlayGrammar} writes over the value, even when the
 * repeat names the same target. C refuses the second line in
 * {@code parse_slay_race_flag} and {@code parse_slay_base} ({@code obj-init.c}), and
 * {@link SlayAssembler} refuses the mark. Any other repeated directive keeps its
 * last value.
 * <p>
 * Record SlayParseRecord coded before 261223, commented in full on 261223.
 *
 * @param code      the slay's cross-reference code, e.g. {@code EVIL_2}
 * @param name      the slain-creature name used in object descriptions
 * @param raceFlag  the target monster race flag as written in the file, normally
 *                  the bare name (an {@code RF_} prefix is kept, and only the
 *                  assembler's lookup allows for it), {@code ""} if the record has no {@code race-flag:}
 *                  line, or {@code ERROR} if it has more than one
 * @param base      the target monster base name, {@code ""} if the record has no
 *                  {@code base:} line, or {@code ERROR} if it has more than one
 * @param mult      the standard-combat damage multiplier, as text
 * @param oMult     the O-combat damage multiplier, as text
 * @param power     the object-power weighting, as text
 * @param meleeVerb the verb shown when a susceptible monster is hit in melee
 * @param rangeVerb the verb shown when a susceptible monster is hit at range
 * @param line      the source line of the record's {@code code:} header, kept
 *                  so the assembler can report errors against the right record
 * @author Rowan Crowther
 */
public record SlayParseRecord(String code,
                              String name,
                              String raceFlag,
                              String base,
                              String mult,
                              String oMult,
                              String power,
                              String meleeVerb,
                              String rangeVerb,
                              int line) {
}
