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

package uk.co.jackoftradesltd.backend.parser.grammars;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.NotNull;
import uk.co.jackoftradesltd.channel.enums.ProjectionEnum;
import uk.co.jackoftradesltd.channel.parser.DataFileParseException;
import uk.co.jackoftradesltd.channel.parser.ParseUtils;
import uk.co.jackoftradesltd.channel.utils.Flag;
import uk.co.jackoftradesltd.middle.effect.*;
import uk.co.jackoftradesltd.middle.enums.*;
import uk.co.jackoftradesltd.middle.game.globals.registry.MonsterRegistry;
import uk.co.jackoftradesltd.middle.game.globals.registry.PlayerRegistry;
import uk.co.jackoftradesltd.middle.monsters.Summon;
import uk.co.jackoftradesltd.middle.monsters.enums.MonTimed;
import uk.co.jackoftradesltd.middle.numerics.Random;
import uk.co.jackoftradesltd.middle.player.PlayerShape;
import uk.co.jackoftradesltd.middle.player.enums.TimedEffect;

import java.util.ArrayList;
import java.util.List;


/**
 * Resolves the {@code effect:}, {@code effect-yx:}, {@code dice:} and {@code expr:}
 * {@link Directive}s of one record into domain {@link Effect}s. It holds no state of its own, so
 * one instance can be reused. Today {@code ActivationAssembler} is the only caller; the other
 * assemblers that read effects still go through {@code EffectAssembler}.
 *
 * <p>It ports {@code grab_effect_data} ({@code init.c}), with {@code effect_subtype}
 * ({@code effects.c}), and the {@code parse_act_effect}, {@code parse_act_effect_yx},
 * {@code parse_act_dice} and {@code parse_act_expr} handlers ({@code obj-init.c}). A directive
 * is applied to the effect started by the last {@code effect:} before it. In C, and here, an {@code effect-yx:},
 * {@code dice:} or {@code expr:} with no effect before it is dropped without an error.
 *
 * <p><b>The name.</b> C matches the effect name against its effect list with {@code grab_name}
 * ({@code datafile.c}), exactly, and the list holds {@code NONE} and {@code MAX}. Java finds the
 * name with {@code EffectEnum.lookup}, which ignores case and takes an {@code EF_} prefix as
 * optional (accepted deviation 261209, "The effect name on an {@code effect:} line ignores case
 * ..." in {@code docs/Accepted_Deviations.md}); it finds {@code NONE} and {@code MAX} as C does.
 *
 * <p><b>The sub-type.</b> The second token is read as the kind of sub-type the effect takes
 * ({@code EffectEnum.getSubType}): a projection, timed effect, monster timed effect, summon,
 * shapes, earthquake, nourish mode, stat, enchant set, glyph, or a teleport flag. The payload is
 * wrapped in an {@link EffectSubTypeWrapper}. A line with no second token leaves the effect's
 * payload {@code null} and its sub-type kind {@code EST_NONE}, where C leaves the sub-type 0 (see
 * {@code Effect()}).
 *
 * <p>C reads a numeric token with {@code strtol} before it tries any name and stores the number as
 * it is. Java reads a token made only of digits as an index for the nourish, stat and glyph kinds
 * and as bits for the enchant kind; every other kind looks the text up by name, so a number there
 * is refused. A number past the end of a list is refused where C stores any {@code int} (accepted
 * deviation 261025, "for the time being", entry "A sub-type written as a number on an effect line
 * is refused, where C stores the number" in {@code docs/Accepted_Deviations.md}). The digits are
 * read in base 10, as {@code effect_subtype}'s {@code strtol(type, &pe, 10)} reads them, so
 * {@code 012} is twelve and {@code 08} is eight. That is not the base 0 used for the numbers below.
 * As in C, a figure of {@code 2147483647} ({@code INT_MAX}) or more is refused for every kind,
 * not clamped.
 *
 * <p><b>The numbers.</b> The radius, other parameter, {@code y} and {@code x} are read by
 * {@code ParseUtils} as {@code strtol} base 0 reads them, so {@code 010} is 8 and {@code 0x10} is
 * 16. A number outside the {@code int} range is clamped where C wraps it into its 32-bit field
 * (accepted deviation 261027, "An integer too big for its C type is clamped, where C wraps it"
 * in {@code docs/Accepted_Deviations.md}).
 *
 * <p><b>Dice and expressions.</b> A plain {@code dice:} string is read at once with
 * {@code Random.parseStr} and a string it cannot read stops the load, as
 * {@code dice_parse_string} does. A string with a {@code $} variable is kept as the raw text, with
 * a zero roll standing in until the roll engine exists; the load-time refusal of a bad complex
 * dice string, of a bad {@code expr:} operations string, and of an {@code expr:} letter that no
 * {@code $} binds, waits for that engine ("Load-time checks on {@code dice:} and {@code expr:}
 * text" and "{@code dice_parse_string} for a complex dice string" in {@code docs/Parked.md}). So
 * does the binding by letter: C's {@code dice_bind_expression} replaces the expression held for a
 * letter, while here each {@code expr:} is added, so a repeated letter leaves two expressions
 * (parked 261209, "A repeated {@code expr:} letter adds a second expression ..." in
 * {@code docs/Parked.md}). A
 * new {@code dice:} replaces the effect's old dice and every expression bound to them. An
 * {@code expr:} is dropped when the effect has no dice and refused when its dice are plain, as
 * C's unbound-expression refusal does. A base name that is not one of C's seven is kept, not
 * refused. C keeps it with a {@code NULL} base, which {@code expression_evaluate} reads as zero.
 * Java stores {@code EFB_NONE} in its place (see {@link #parseExpr}).
 *
 * <p><b>Failures.</b> Every bad directive stops the load with a {@link DataFileParseException}
 * naming the line, as a C parse error does. The shapes and summon kinds are resolved against
 * {@link PlayerRegistry} and {@link MonsterRegistry} as the effect is assembled, so both must
 * already be loaded; an unloaded registry throws {@link IllegalStateException}, not a
 * {@link DataFileParseException}. The timed-effect, projection, stat and monster timed-effect names
 * come from Java enums, not from a loaded file, so C's need to load {@code player_timed.txt}
 * first does not arise.
 *
 * <p>Class Effect2Assembler coded before 261209 (adapted from {@code EffectAssembler}, coded
 * before 260915, to read directives), commented in full on 261209 (numeric sub-types read in
 * base 10, the expression base corrected to {@code EFB_NONE}, and an enchant figure of
 * {@code INT_MAX} or more refused, 261218).
 *
 * @author Rowan Crowther
 */
public class Effect2Assembler {
    /**
     * Logger for this assembler. Every failure is logged at {@code fatal} just before the
     * {@link DataFileParseException} that stops the load is thrown.
     *
     * <p>Field logger coded before 261125, commented in full on 261029.
     */
    private static final Logger logger = LogManager.getLogger();
    
    /**
     * Assemble the effect directives of one record into resolved {@link Effect}s, in file order.
     * Each {@code effect:} directive starts a new effect; {@code effect-yx:}, {@code dice:} and
     * {@code expr:} are applied to the effect started last, and are dropped when no {@code effect:}
     * has come before them, as C drops them. A directive with any other name is ignored.
     *
     * <p>A record is only meaningful as a whole, so the first directive that fails to resolve stops
     * the load: its helper throws a {@link DataFileParseException} naming the file and the line of
     * the directive, and this method lets it through. It never returns a partial list and never
     * returns {@code null}, so a caller does not need to test the result.
     *
     * <p>{@code filename} is passed down to each helper for its error messages. This method keeps
     * no state between calls.
     *
     * <p>Function assemble coded before 261209 (adapted from {@code EffectAssembler.assemble},
     * coded before 260915), commented in full on 261209.
     *
     * @param directives the record's directives in file order; those named {@code effect},
     *                   {@code effect-yx}, {@code dice} and {@code expr} are read
     * @param filename   the data file the directives came from, for error messages
     * @return the resolved effects in order; empty if no {@code effect:} directive is given
     * @throws DataFileParseException if any directive fails to resolve
     * @throws IllegalStateException  if a shapes or summon sub-type is named and its registry has not
     *                                been loaded
     * @author Rowan Crowther
     */
    @NotNull
    @CheckReturnValue
    public List<Effect> assemble(@NotNull List<Directive> directives, String filename) {
        List<Effect> effects = new ArrayList<>();
        Effect prevEffect = null;
        for (Directive directive : directives) {
            // C's parse_act_effect_yx, parse_act_dice and parse_act_expr return PARSE_ERROR_NONE when the
            // record has no effect yet ("assume that this is human and not parser error"), so one of those
            // three before any effect: is dropped, not refused. The prevEffect != null tests do that.
            switch (directive.name()) {
                case "effect" -> {
                    if (prevEffect != null) {
                        effects.add(prevEffect);
                    }
                    prevEffect = new Effect();
                    parseName(directive, filename, prevEffect);
                }
                case "effect-yx" -> {
                    if (prevEffect != null) 
                        parseEffectYX(directive, filename, prevEffect);
                }
                case "dice" -> {
                    if (prevEffect != null) 
                        parseDice(directive, filename, prevEffect);
                }
                case "expr" -> {
                    if (prevEffect != null) {
                        parseExpr(directive, filename, prevEffect);
                    }
                }
            }
        }
        
        if (prevEffect != null)
            effects.add(prevEffect);
        return effects;
    }
    
    /**
     * Stops the load unless the directive has exactly {@code expected} values. The message names
     * the line and file, the kind of value by {@code noun}, the count expected, and the values the
     * directive has, joined with {@code ", "}. For example:
     * {@code Effect at line: 2 of file: F has an invalid number of effect-yx values. Expected 2
     * received: 1}. It is logged at {@code fatal} before the throw.
     *
     * <p>The grammar always gives the right count ({@code effect-yx} two, {@code dice} one,
     * {@code expr} three, as the {@code parser_reg} formats in {@code obj-init.c} say), so only a
     * hand-built {@link Directive} reaches the throw. C has no such check, because its parser
     * refuses a line with a missing field before any handler runs.
     *
     * <p>Method checkDirectiveValueCount coded on 261218 (reworked from {@code checkValues}, coded before 261209),
     * commented in full on 261218.
     *
     * @param directive the directive to count
     * @param filename  the data file, for the message
     * @param expected  the number of values the directive must have
     * @param noun      the kind of value, for the message: {@code "expression"}, {@code "dice"} or
     *                  {@code "effect-yx"}
     * @throws DataFileParseException if the count is different
     */
    private static void checkDirectiveValueCount(Directive directive, String filename, int expected, String noun) {
        if (directive.values().size() != expected) {
            String values = String.join(", ", directive.values());
            
            String message = "an invalid number of " + noun + " values. Expected " + expected + " received: ";
            throw createError(message, directive.line(), filename, values);
        }
    }
    
    /**
     * Binds one {@code expr:} directive to the effect's dice, as {@code parse_act_expr}
     * ({@code obj-init.c}) does: the letter, the base name and the operations text are kept as an
     * {@link Expression} on the effect.
     *
     * <p>C drops the line, with no error, when the effect has no dice, and so does this method.
     * C also refuses it when the dice have no {@code $} variable of that name
     * ({@code dice_bind_expression} fails). Java refuses it when the dice are plain, and does not
     * check the letter against a complex dice string (parked, see the class Javadoc).
     *
     * <p>A base name that {@code EffectBaseType.lookup} does not know is not an error, as in C:
     * {@code effect_value_base_by_name} returns {@code NULL} and the expression is kept with that
     * {@code NULL} base, which evaluates from zero. Java stores {@link EffectBaseType#EFB_NONE} in
     * its place, so an expression never holds a {@code null} base. {@code lookup} also finds the
     * port's {@code MAX} sentinel ({@code MAX}, {@code EFB_MAX}, in any case), which C has no row
     * for; that is stored as {@code EFB_NONE} too. {@code EffectAssembler} folds the same two
     * cases, so an expression from either assembler holds one of the seven real bases or
     * {@code EFB_NONE}, and the roll engine has one value to read as zero. The name {@code NONE}
     * finds {@code EFB_NONE} directly.
     *
     * <p>C also replaces the expression already bound to the same letter ({@code dice_bind_expression}
     * compares with {@code my_stricmp}, so {@code b} and {@code B} are one variable), where this
     * method adds a new one to the effect's list; a repeated letter therefore leaves two expressions
     * (parked 261209, see the class Javadoc).
     *
     * <p>Method parseExpr coded before 261209, commented in full on 261209.
     *
     * @param directive  the {@code expr:} directive: letter, base name and operations
     * @param filename   the data file, for error messages
     * @param prevEffect the effect the expression belongs to
     * @throws DataFileParseException if the directive has not three values, or the effect's dice are
     *                                a plain string
     */
    private static void parseExpr(@NotNull Directive directive, @NotNull String filename, Effect prevEffect) {
        checkDirectiveValueCount(directive, filename, 3, "expression");

        // C's parse_act_expr returns PARSE_ERROR_NONE when the effect has no dice, so the line is dropped,
        // not refused.
        if (prevEffect.getDice() == null) return;

        // Plain dice (no $ variable) leave nothing for an expression to bind to. C's dice_bind_expression
        // fails for that and parse_act_expr gives PARSE_ERROR_UNBOUND_EXPRESSION, so the load stops here.
        // A $ dice string is not checked for the letter yet (parked until the roll engine exists).
        if (prevEffect.getDiceString() == null) {
            String fullDirective = "expr:" + directive.values().getFirst() + ":" + directive.values().get(1) +
                    ":" + directive.values().get(2);
            throw createError("a simple dice string before an expression: ", 
                    directive.line(), filename, fullDirective);
        }

        String exprLetter = directive.values().get(0);
        String exprName = directive.values().get(1);
        String exprValue = directive.values().get(2);
        // C's effect_value_base_by_name returns NULL for a base name it does not know, and an expression
        // with a NULL base is evaluated from zero, so an unknown name is not an error. The null that
        // lookup returns, and the EFB_MAX sentinel it can also return, are stored as EFB_NONE, as
        // EffectAssembler does, and the roll engine must read EFB_NONE as zero.
        EffectBaseType base = EffectBaseType.lookup(exprName);
        if (base == null || base == EffectBaseType.EFB_MAX) 
            base = EffectBaseType.EFB_NONE;

        Expression expr = new Expression(exprLetter, base, exprValue);
        prevEffect.addExpression(expr);
    }
    
    /**
     * Sets the effect's dice from one {@code dice:} directive, as {@code parse_act_dice}
     * ({@code obj-init.c}) does. C builds a new dice object and, once the string reads, frees the
     * old one with every expression bound to it; here the effect's expressions are cleared and the
     * old dice and dice string are replaced.
     *
     * <p>A string with a {@code $} is kept whole as the effect's dice string, with a zero roll
     * standing in for the unrolled dice. Any other string is read by {@code Random.parseStr}, which
     * gives the effect's roll and leaves its dice string {@code null}; a string it cannot read stops
     * the load, as {@code dice_parse_string} failing does.
     *
     * <p>Method parseDice coded before 261209, commented in full on 261209.
     *
     * @param directive  the {@code dice:} directive, with one value
     * @param filename   the data file, for error messages
     * @param prevEffect the effect the dice belong to
     * @throws DataFileParseException if the directive has not one value, or a plain dice string
     *                                cannot be read
     */
    private static void parseDice(Directive directive, String filename, Effect prevEffect) {
        checkDirectiveValueCount(directive, filename, 1, "dice");
        
        String diceString = directive.values().getFirst();
        // A string with a $ variable cannot be rolled until its expr: lines are bound and the roll engine
        // exists, so it is kept whole as the dice string and a zero roll stands in for it. Any other
        // string is read now.
        if (diceString.contains("$")) {
            prevEffect.resetExpressions();
            prevEffect.setDice(Random.Zero());
            prevEffect.setDiceString(diceString);
        } else {
            Random dice = Random.parseStr(diceString);
            if (dice == null) {
                throw createError("an invalid dice string: ", directive.line(), filename, diceString);
            }
            prevEffect.resetExpressions();
            prevEffect.setDiceString(null);
            prevEffect.setDice(dice);
        }
    }
    
    /**
     * Fills a new effect from one {@code effect:} directive, as {@code grab_effect_data}
     * ({@code init.c}) does, in C's order: the name, then the sub-type, then the radius, then the
     * other parameter. The values are the name, and optionally a sub-type token, a radius and an
     * other parameter.
     *
     * <p>The name is found with {@code EffectEnum.lookup} and sets the effect's index. With a
     * second value, the effect's sub-type kind is the kind that index takes and its payload is
     * built by {@link #getWrapper}; with none, the kind is {@code EST_NONE} and the payload stays
     * {@code null}. The radius and other parameter are read as {@code strtol} base 0 reads them,
     * and an absent one stays 0.
     *
     * <p>Method parseName coded before 261209, commented in full on 261209.
     *
     * @param directive  the {@code effect:} directive
     * @param filename   the data file, for error messages
     * @param prevEffect the new, empty effect to fill
     * @throws DataFileParseException if the name is not an effect, the sub-type does not resolve,
     *                                a number is not a number, or there are more than four values
     *                                (the grammar never gives more)
     */
    private static void parseName(@NotNull Directive directive, @NotNull String filename, Effect prevEffect) {
        if (directive.values().size() > 4) {
            String valueString = String.join(", ", directive.values());
            throw createError("an incorrect number of name values (should be no more than 4): ", directive.line(), filename, valueString);
        }
        
        String index = directive.values().getFirst();
        EffectEnum indexEnum = EffectEnum.lookup(index);
        if (indexEnum == null) {
            throw createError("an invalid effect index value: ", directive.line(), filename, index);
        }
        
        // With no second value C's parser_hasval(p, "type") is false and the sub-type stays 0; here the
        // kind is EST_NONE and the payload stays null.
        EffectSubTypeEnum subtype = EffectSubTypeEnum.EST_NONE;
        prevEffect.setIndex(indexEnum);
        prevEffect.setSubType(subtype);
        
        // Has a subtype
        if (directive.values().size() > 1) {
            EffectSubTypeEnum subtypeVal = indexEnum.getSubType();
            prevEffect.setSubType(subtypeVal);
            String subtypeStr = directive.values().get(1);            

            EffectSubTypeWrapper wrapper = getWrapper(subtypeVal, subtypeStr, directive, filename);
            
            prevEffect.setValue(wrapper);
        }
        
        // Has a radius
        if (directive.values().size() > 2) {
            String radius = directive.values().get(2);
            int radiusVal = ParseUtils.parseIntString("Effect", radius, directive.line(), filename, "radius");
            prevEffect.setRadius(radiusVal);
        }
        
        // Has an other parameter
        if (directive.values().size() > 3) {
            String parameter = directive.values().get(3);
            int paramVal = ParseUtils.parseIntString("Effect", parameter, directive.line(), filename, "parameter");
            prevEffect.setOtherParameter(paramVal);
        }
    }
    
    /**
     * Sets the effect's {@code y} and {@code x} from one {@code effect-yx:} directive, as
     * {@code parse_act_effect_yx} ({@code obj-init.c}) does. Both numbers are read as
     * {@code strtol} base 0 reads them.
     *
     * <p>Method parseEffectYX coded before 261209, commented in full on 261209.
     *
     * @param directive  the {@code effect-yx:} directive, with two values: {@code y} then {@code x}
     * @param filename   the data file, for error messages
     * @param prevEffect the effect the offsets belong to
     * @throws DataFileParseException if the directive has not two values, or a value is not a number
     */
    private static void parseEffectYX(@NotNull Directive directive, @NotNull String filename, Effect prevEffect) {
        checkDirectiveValueCount(directive, filename, 2, "effect-yx");
        
        String yStr = directive.values().get(0);
        String xStr = directive.values().get(1);
        
        int y = ParseUtils.parseIntString("Effect", yStr, directive.line(), filename, "effect-yx Y");
        int x = ParseUtils.parseIntString("Effect", xStr, directive.line(), filename, "effect-yx X");
        
        prevEffect.setY(y);
        prevEffect.setX(x);
    }
    
    /**
     * Turns an effect's sub-type token into the payload for its kind, as {@code effect_subtype}
     * ({@code effects.c}) does: a projection, timed effect, monster timed effect, summon, shapes or
     * earthquake by name; a nourish mode by its four names; a stat, glyph or enchant set by name;
     * the {@code AWAY} flag for a teleport and the {@code SELF} flag for a teleport-to; and only
     * {@code NONE} for an effect that takes no sub-type. The payload is wrapped in an
     * {@link EffectSubTypeWrapper} of the given kind.
     *
     * <p>A token of digits is read as an index by the nourish, stat and glyph kinds and as bits by
     * the enchant kind (see the class Javadoc for the accepted deviation from C). The enum lookups
     * also find their {@code NONE} and {@code MAX} constants, where C refuses them (decided 261206).
     * An empty token, which the grammar never gives, resolves to a default for the kind (the first
     * nourish mode, the first shapes, {@code STR}, no glyph, no enchantment, or a teleport flag that
     * is off); only a hand-built {@link Directive} reaches that. A kind with no case here is
     * refused.
     *
     * <p>Method getWrapper coded before 261209, commented in full on 261209.
     *
     * @param subType   the kind of sub-type the effect takes
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the payload wrapped with its kind; never {@code null}
     * @throws DataFileParseException if the token does not resolve for the kind
     * @throws IllegalStateException  if the kind is shapes or summon and its registry has not been
     *                                loaded
     */
    private static EffectSubTypeWrapper getWrapper(EffectSubTypeEnum subType, String value, Directive directive, String filename) {
        EffectSubTypeWrapper wrapper = new EffectSubTypeWrapper(subType);
        switch (subType) {
            case EST_PROJ -> {
                ProjectionEnum proj = buildProjection(value, directive, filename);
                                
                wrapper.setValue(proj);
                return wrapper;
            }
            case EST_TMD -> {
                TimedEffect timedEffect = buildTimedEffect(value, directive, filename);
                
                wrapper.setValue(timedEffect);
                return wrapper;
            }
            case EST_NOURISH -> {
                EffectNourish nourish = buildNourish(value, directive, filename);
                
                wrapper.setValue(nourish);
                return wrapper;
            }
            case EST_MON_TMD -> {
                MonTimed monTimedEffect = buildMonTimedEffect(value, directive, filename);
                
                wrapper.setValue(monTimedEffect);
                return wrapper;
            }
            case EST_SHAPECHANGE -> {
                PlayerShape shape = buildPlayerShape(value, directive, filename);
                
                wrapper.setValue(shape);
                return wrapper;
            }
            case EST_SUMMON -> {
                Summon summon = buildSummon(value, directive, filename);
                
                wrapper.setValue(summon);
                return wrapper;
            }
            case EST_STAT -> {
                Stats stat = buildStat(value, directive, filename);
                
                wrapper.setValue(stat);
                return wrapper;
            }
            case EST_ENCHANT -> {
                Flag<EffectEnchant> ee = buildEnchant(value, directive, filename);
                
                wrapper.setValue(ee);
                return wrapper;
            }
            case EST_EARTHQUAKE -> {
                Earthquake earthquake = buildEarthquake(value, directive, filename);
                
                wrapper.setValue(earthquake);
                return wrapper;
            }
            case EST_GLYPH -> {
                GlyphType glyphType = buildGlyphType(value, directive, filename);
                
                wrapper.setValue(glyphType);
                return wrapper;
            }
            case EST_TELEPORT -> {
                return buildTeleport(value, directive, filename);
            }
            case EST_TELEPORT_TO -> {
                return buildTeleportTo(value, directive, filename);
            }
            case EST_NONE -> {
                return new EffectSubTypeWrapper(buildNone(value, directive, filename));
            }
            default -> {
                throw createError("an illegal effect sub-type value: ", directive.line(), filename, value);
            }
        }
    }
    
    /**
     * Checks the sub-type token of an effect that takes no sub-type of its own. The {@code default}
     * case of {@code effect_subtype} ({@code effects.c}) accepts only {@code NONE}, which it gives
     * as 0, and refuses anything else; so does this method. An empty token, which the grammar never
     * gives, is accepted as no token at all.
     *
     * <p>Method buildNone coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return {@code EST_NONE}, the kind such an effect carries
     * @throws DataFileParseException if the token is anything but {@code NONE}
     */
    private static EffectSubTypeEnum buildNone(String value, Directive directive, String filename) {
        if (value != null && !value.equals("NONE") && !value.isEmpty()) {
            throw createError("an invalid effect value: ", directive.line(), filename, value);
        }
        
        return EffectSubTypeEnum.EST_NONE;
    }
    
    /**
     * Resolves the sub-type token of a teleport-to effect: the {@code EF_TELEPORT_TO} case of
     * {@code effect_subtype} ({@code effects.c}) accepts only {@code SELF}, which it gives as 1, and
     * refuses anything else, {@code AWAY} included. The flag says whether a monster may cast the
     * effect at itself. An empty token, which the grammar never gives, leaves the flag off, as a
     * line with no token leaves the sub-type 0 in C.
     *
     * <p>Method buildTeleportTo coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the wrapper with the flag set for {@code SELF} and clear for an empty token
     * @throws DataFileParseException if the token is anything but {@code SELF}
     */
    private static EffectSubTypeWrapper buildTeleportTo(String value, Directive directive, String filename) {
        if (value == null || value.isEmpty()) {
            return EffectSubTypeWrapper.teleportTo(false);
        }
        if ("SELF".equals(value)) return EffectSubTypeWrapper.teleportTo(true);

        throw createError("an invalid teleport to effect value: ", directive.line(), filename, value);
    }
    
    /**
     * Resolves the sub-type token of a teleport effect: the {@code EF_TELEPORT} case of
     * {@code effect_subtype} ({@code effects.c}) accepts only {@code AWAY}, which it gives as 1, and
     * refuses anything else, {@code SELF} included. The flag says whether a monster may cast the
     * effect at the player. An empty token, which the grammar never gives, leaves the flag off, as a
     * line with no token leaves the sub-type 0 in C.
     *
     * <p>Method buildTeleport coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the wrapper with the flag set for {@code AWAY} and clear for an empty token
     * @throws DataFileParseException if the token is anything but {@code AWAY}
     */
    private static EffectSubTypeWrapper buildTeleport(String value, Directive directive, String filename) {
        if (value == null || value.isEmpty()) {
            return EffectSubTypeWrapper.teleport(false);
        }
        if ("AWAY".equals(value)) 
            return EffectSubTypeWrapper.teleport(true);

        throw createError("an invalid teleport effect value: ", directive.line(), filename, value);
    }

    /**
     * Resolves the sub-type token of a glyph effect: the {@code EF_GLYPH} case of
     * {@code effect_subtype} ({@code effects.c}), which knows {@code WARDING}, as 1, and
     * {@code DECOY}, as 2 ({@code GLYPH_NONE} is 0 in {@code trap.h}). A name is found with
     * {@code GlyphType.lookup}. A token of digits is read by {@link #buildNumericGlyphType} as C's
     * value, which is the ordinal of the matching {@code GlyphType} constant. An empty token, which
     * the grammar never gives, is {@code GLYPH_NONE}.
     *
     * <p>Method buildGlyphType coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the glyph; never {@code null}
     * @throws DataFileParseException if the token is neither a glyph name nor a usable index
     */
    private static GlyphType buildGlyphType(String value, Directive directive, String filename) {
        GlyphType glyphType;
        if (value == null || value.isEmpty()) {
            return GlyphType.GLYPH_NONE;
        }

        if (ParseUtils.onlyDigits(value)) {
            return buildNumericGlyphType(value, directive, filename);
        }

        glyphType = GlyphType.lookup(value);
        if (glyphType == null) {
            throw createError("an invalid glyph effect value: ", directive.line(), filename, value);
        }
        
        return glyphType;
    }
    
    /**
     * Resolves a glyph sub-type written as digits. {@code effect_subtype} ({@code effects.c}) stores
     * the number unchanged, and C's glyph constants ({@code trap.h}) run {@code GLYPH_NONE} 0,
     * {@code GLYPH_WARDING} 1, {@code GLYPH_DECOY} 2. {@code GlyphType} has the same constants in the
     * same order, so the number is the enum's own ordinal and is used as it is: {@code 0} gives
     * {@code GLYPH_NONE}, {@code 1} {@code GLYPH_WARDING} and {@code 2} {@code GLYPH_DECOY}. A number
     * past {@code GLYPH_DECOY} is refused where C stores it (accepted deviation, see the class
     * Javadoc). A leading minus never reaches this method, because the caller sends only all-digit
     * tokens here; {@code -1} is read as a name and refused, as C refuses a negative sub-type. The
     * digits are read in base 10, as {@code effect_subtype} reads them, so {@code 01} is warding and
     * {@code 08} is eight, which is refused.
     *
     * <p>Method buildNumericGlyphType coded before 261209, commented in full on 261209 (digits read in
     * base 10, 261218).
     *
     * @param value     the sub-type token, digits only
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the glyph whose C value is the number
     * @throws DataFileParseException if the number is not a glyph's value
     */
    private static GlyphType buildNumericGlyphType(String value, Directive directive, String filename) {
        int val = ParseUtils.parseIntString("Effect", value, directive.line(), filename, "glyph effect", ParseUtils.Radix.DECIMAL);
        if (val < 0 || val >= GlyphType.values().length) {
            throw createError("an out of bounds glyph effect value: ", directive.line(), filename, value);
        }

        return GlyphType.values()[val];
    }

    /**
     * Resolves the sub-type token of an earthquake effect: the {@code EF_EARTHQUAKE} case of
     * {@code effect_subtype} ({@code effects.c}) knows {@code TARGETED}, as 1, and {@code NONE}, as
     * 0. {@code Earthquake.lookup} also ignores case and takes a {@code QUAKE_} prefix as optional,
     * which C does not (accepted deviation, entry "{@code Earthquake.lookup} ignores case ..." in
     * {@code docs/Accepted_Deviations.md}).
     *
     * <p>Method buildEarthquake coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the earthquake mode; never {@code null}
     * @throws DataFileParseException if the token names neither mode
     */
    private static Earthquake buildEarthquake(String value, Directive directive, String filename) {
        Earthquake earthquake = Earthquake.lookup(value);
        if (earthquake == null) {
            throw createError("an invalid earthquake effect value: ", directive.line(), filename, value);
        }
        
        return earthquake;
    }

    /**
     * Resolves the sub-type token of a summon effect: {@code effect_subtype} ({@code effects.c})
     * calls {@code summon_name_to_idx}, which finds a summon by its name in {@code summon.txt}. The
     * name is looked up in {@code MonsterRegistry}, so the summons must already be loaded. A number
     * is looked up as a name too, and finds nothing.
     *
     * <p>Method buildSummon coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the summon; never {@code null}
     * @throws DataFileParseException if no summon has that name
     * @throws IllegalStateException  if the summons have not been loaded
     */
    private static Summon buildSummon(String value, Directive directive, String filename) {
        Summon summon = MonsterRegistry.lookupSummon(value);
        if (summon == null) {
            throw createError("an invalid summon effect value: ", directive.line(), filename, value);
        }
        
        return summon;
    }

    /**
     * Resolves the sub-type token of a shapechange effect: {@code effect_subtype}
     * ({@code effects.c}) calls {@code shape_name_to_idx}, which finds a shapes by its name in
     * {@code shape.txt}. The name is looked up in {@code PlayerRegistry}, so the shapes must already
     * be loaded. An empty token, which the grammar never gives, is the first shapes in the list.
     *
     * <p>Method buildPlayerShape coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the shapes; never {@code null}
     * @throws DataFileParseException if no shapes has that name, or an empty token finds no first shapes
     * @throws IllegalStateException  if the shapes have not been loaded
     */
    private static PlayerShape buildPlayerShape(String value, Directive directive, String filename) {
        PlayerShape shape;
        if (value.isEmpty()) {
            shape = PlayerRegistry.lookupPlayerShape(0);
            if (shape == null) {
                throw createError("caused a null player shapes violation: ", directive.line(), filename + " is null and has ", value);
            }
            return shape;
        }
        
        shape = PlayerRegistry.lookupPlayerShape(value);
        if (shape == null) {
            throw createError("caused an unknown player shapes violation: ", directive.line(), filename, value);
        }
        return shape;
    }

    /**
     * Resolves the sub-type token of a monster timed effect: {@code effect_subtype}
     * ({@code effects.c}) calls {@code mon_timed_name_to_idx}, which finds the effect by the name in
     * {@code list-mon-timed.h}. The name is looked up with {@code MonTimed.lookup}, from the Java
     * enum, so no file needs to be loaded first.
     *
     * <p>Method buildMonTimedEffect coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the monster timed effect; never {@code null}
     * @throws DataFileParseException if no effect has that name
     */
    private static MonTimed buildMonTimedEffect(String value, Directive directive, String filename) {
        MonTimed monTimedEffect = MonTimed.lookup(value);
        if (monTimedEffect == null) {
            throw createError("an invalid mon timed effect value: ", directive.line(), filename, value);
        }
        
        return monTimedEffect;
    }

    /**
     * Resolves the sub-type token of a player timed effect: {@code effect_subtype}
     * ({@code effects.c}) calls {@code timed_name_to_idx} ({@code player-timed.c}), which finds the
     * effect by name. The name is looked up with {@code TimedEffect.lookup}, from the Java enum, so
     * {@code player_timed.txt} does not need to be loaded first.
     *
     * <p>Method buildTimedEffect coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the timed effect; never {@code null}
     * @throws DataFileParseException if no effect has that name
     */
    private static TimedEffect buildTimedEffect(String value, Directive directive, String filename) {
        TimedEffect timedEffect = TimedEffect.lookup(value);
        if (timedEffect == null) {
            throw createError("an invalid timed effect value: ", directive.line(), filename, value);
        }
        
        return timedEffect;
    }

    /**
     * Resolves the sub-type token of an effect that takes a projection: {@code effect_subtype}
     * ({@code effects.c}) calls {@code proj_name_to_idx} ({@code project.c}), which finds the
     * projection by name. The name is looked up with {@code ProjectionEnum.lookup}, from the Java
     * enum, so no file needs to be loaded first.
     *
     * <p>Method buildProjection coded before 261209, commented in full on 261209.
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the projection; never {@code null}
     * @throws DataFileParseException if no projection has that name
     */
    private static ProjectionEnum buildProjection(String value, Directive directive, String filename) {
        ProjectionEnum proj = ProjectionEnum.lookup(value);
        if (proj == null) {
            throw createError("an invalid projection effect value: ", directive.line(), filename, value);
        }
        
        return proj;
    }
    
    /**
     * Resolves the sub-type token of a nourish effect: the {@code EF_NOURISH} case of
     * {@code effect_subtype} ({@code effects.c}) knows {@code INC_BY} (0), {@code DEC_BY} (1),
     * {@code SET_TO} (2) and {@code INC_TO} (3). A name is found with {@code EffectNourish.lookup}.
     * A token of digits is read as an index in that order, allowing for the {@code EN_NONE} constant
     * that Java puts before {@code INC_BY}, and an index past {@code INC_TO} is refused. The digits
     * are read in base 10, as {@code effect_subtype} reads them, so {@code 08} is eight. An empty
     * token, which the grammar never gives, is {@code INC_BY}.
     *
     * <p>A figure of {@code 2147483647} or more is refused, as C refuses it, but only by way of
     * overflow: {@code parseIntString} clamps it to {@code Integer.MAX_VALUE}, the {@code ++} wraps
     * that to {@code Integer.MIN_VALUE}, and the {@code < 1} test catches it.
     *
     * <p>Method buildNourish coded before 261209, commented in full on 261209 (digits read in base
     * 10, 261218; overflow path noted 261218).
     *
     * @param value     the sub-type token as written
     * @param directive the {@code effect:} directive, for the line in error messages
     * @param filename  the data file, for error messages
     * @return the nourish mode; never {@code null}
     * @throws DataFileParseException if the token is neither a nourish name nor a usable index
     */
    private static EffectNourish buildNourish(String value, Directive directive, String filename) {
        if (value.isEmpty()) {
            return EffectNourish.EN_INC_BY;
        }

        if (ParseUtils.onlyDigits(value)) {
            int val = ParseUtils.parseIntString("Effect", value, directive.line(), filename, "nourish effect", ParseUtils.Radix.DECIMAL);
            // increment to deal with Java sentinels
            val++;
            if (val < 1 || val >= EffectNourish.values().length) {
                throw createError("an out of bounds integer nourish effect value: ", directive.line(), filename, value);
            }
            return EffectNourish.values()[val];
        }
        
        EffectNourish nourish = EffectNourish.lookup(value);
        if (nourish == null) {
            throw createError("an unknown nourish effect value: ", directive.line(), filename, value);
        }
        
        return nourish;
    }
    
    /**
     * Resolves a stat effect's sub-type token, as {@code stat_name_to_idx} does for the
     * {@code effect_subtype} cases of the stat effects ({@code effects.c}). A name is found with
     * {@code Stats.lookup}; a token of digits is read as an index into the stats in C's order,
     * {@code STR} first, allowing for the {@code STAT_NONE} constant that Java puts before
     * {@code STR}; an empty token gives {@code STR}. The digits are read in base 10, as
     * {@code effect_subtype} reads them, so {@code 08} is eight, which is refused.
     *
     * <p>A figure of {@code 2147483647} or more is refused, as C refuses it, but only by way of
     * overflow: {@code parseIntString} clamps it to {@code Integer.MAX_VALUE}, the {@code ++} wraps
     * that to {@code Integer.MIN_VALUE}, and the {@code < 1} test catches it.
     *
     * <p>Method buildStat coded before 261209, commented in full on 261209 (digits read in base 10,
     * 261218; overflow path noted 261218).
     *
     * @param value     the sub-type token as written
     * @param directive the directive, for error messages
     * @param filename  the data file, for error messages
     * @return the stat; never {@code null}
     * @throws DataFileParseException if the token is neither a stat name nor a usable index
     */
    private static Stats buildStat(String value, Directive directive, String filename) {
        Stats stat;
        if (value.isEmpty()) return Stats.STAT_STR;
        
        int line = directive.line();
        if (ParseUtils.onlyDigits(value)) {
            int statVal = ParseUtils.parseIntString("Effect", value, line, filename, "stat effect", ParseUtils.Radix.DECIMAL);
            // C's stat 0 is STR, which is Java's index 1 after STAT_NONE. The "- 1" in the bound below
            // leaves out STAT_MAX, which, unlike the nourish list, Stats carries at its end.
            statVal++;
            
            if (statVal < 1 || statVal >= Stats.values().length - 1) {
                throw createError("an out of bounds stat effect value: ", line, filename, value);
            }
            
            return Stats.values()[statVal];
        }
        
        stat = Stats.lookup(value);
        
        if (stat == null) {
            throw createError("an invalid stat effect value: ", line, filename, value);
        }
        
        return stat;
    }
    
    /**
     * Resolves an enchant effect's sub-type token into the set of things it enchants, as the
     * {@code EF_ENCHANT} case of {@code effect_subtype} ({@code effects.c}) does. The names are
     * {@code TOHIT}, {@code TODAM}, {@code TOAC} and {@code TOBOTH} (to-hit and to-damage), matched
     * exactly. A token of digits is read as bits, as C's enchant handler tests them: {@code 1}
     * to-hit, {@code 2} to-damage, {@code 4} armour, and only the bottom three bits count, so
     * {@code 8} is an empty set. The digits are read in base 10, as {@code effect_subtype} reads
     * them, so {@code 012} is twelve, which is armour only. An empty token gives an empty set.
     *
     * <p>C keeps a number only when it lies strictly between {@code INT_MIN} and {@code INT_MAX}
     * ({@code effect_subtype} returns -1 otherwise, and {@code grab_effect_data} refuses the line).
     * {@code ParseUtils.parseIntString} clamps a figure that is too big to {@code INT_MAX}, whose
     * bottom three bits are all set, so without a check {@code 2147483647} or
     * {@code 99999999999} would be read as to-hit, to-damage and armour. The value is therefore
     * refused when it comes back as {@code Integer.MAX_VALUE}, which covers {@code INT_MAX} itself
     * and every larger figure, as C refuses them. The {@code Integer.MIN_VALUE} half of the test
     * cannot fire, because only all-digit tokens get here; it mirrors C's lower bound.
     * {@code 2147483646} is still accepted, as to-damage and armour.
     *
     * <p>Method buildEnchant coded before 261209, commented in full on 261209 (digits read in base 10,
     * 261218; {@code INT_MAX} and above refused, 261218).
     *
     * @param value     the sub-type token as written
     * @param directive the directive, for error messages
     * @param filename  the data file, for error messages
     * @return the set of enchantments; never {@code null}
     * @throws DataFileParseException if the token is not one of the four names or a number, or the
     *                                number is {@code 2147483647} or more
     */
    private static Flag<EffectEnchant> buildEnchant(String value, Directive directive, String filename) {
        Flag<EffectEnchant> enchant = new Flag<>(EffectEnchant.class);
        if (value == null || value.isEmpty()) return enchant;
        int line = directive.line();
        
        if (ParseUtils.onlyDigits(value)) {
            int valInt = ParseUtils.parseIntString("Effect", value, line, filename, "enchant effect", ParseUtils.Radix.DECIMAL);
            
            if (valInt == Integer.MIN_VALUE || valInt == Integer.MAX_VALUE) {
                throw createError("an out-of-range enchant integer value: ", line, filename, value);
            }
            
            if ((valInt & 1) != 0)
                enchant.on(EffectEnchant.EE_TOHIT);
            
            if ((valInt & 2) != 0)
                enchant.on(EffectEnchant.EE_TODAM);
            
            if ((valInt & 4) != 0)
                enchant.on(EffectEnchant.EE_TOAC);
        
            return enchant;
        }
        
        switch (value) {
            case "TOHIT"  ->   enchant.on(EffectEnchant.EE_TOHIT);
            case "TODAM"  ->   enchant.on(EffectEnchant.EE_TODAM);
            case "TOAC"   ->   enchant.on(EffectEnchant.EE_TOAC);
            case "TOBOTH" -> { enchant.on(EffectEnchant.EE_TOHIT);
                               enchant.on(EffectEnchant.EE_TODAM); }
            default       -> throw createError("an invalid enchant effect value: ", line, filename, value);
        }
        
        return enchant;
    }

    /**
     * Builds the exception for a refused directive and logs its message at {@code fatal}. The
     * message reads {@code Effect at line: N of file: F has <problem><value>}. The exception is
     * returned, not thrown, so the caller writes {@code throw createError(...)}. Without the
     * {@code throw}, the error is logged but the load goes on.
     *
     * <p>Function createError coded on 261218, commented in full on 261218.
     *
     * @param prefix   the problem, which follows "has " in the message and ends with its own
     *                 separator, for example {@code "an invalid stat effect value: "}
     * @param line     the line of the directive
     * @param filename the data file, for the message
     * @param value    the offending text, which ends the message
     * @return the exception, for the caller to throw
     */
    private static DataFileParseException createError(String prefix, int line, String filename, String value) {
        String message = "Effect at line: "  + line + " of file: " + filename + " has " +
                prefix + value;
        logger.fatal(message);
        return new DataFileParseException(message);
    }
}