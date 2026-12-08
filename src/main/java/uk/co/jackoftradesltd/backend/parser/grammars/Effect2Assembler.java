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
 * Resolves the raw {@link EffectParseRecord}s captured from an {@code effect:} block into
 * domain {@link Effect}s. Effects are shared across many data files (objects, curses, shapes,
 * activations, …), so this assembler is a static helper the owning assemblers delegate to
 * rather than a stand-alone {@code Assembler} keyed to one grammar.
 *
 * <p>It ports the reading done by {@code grab_effect_data} in {@code init.c}, which every C
 * {@code parse_*_effect} handler calls. C matches the effect name against its effect list
 * with {@code grab_name} ({@code datafile.c}), case-exactly, with {@code NONE} and {@code MAX}
 * in the list; reads the optional second token through {@code effect_subtype}
 * ({@code effects.c}); and reads the optional radius and other parameter as plain integers. The
 * port maps the name to an {@link EffectEnum}, resolves the second token through
 *  whichever payload that effect expects (a projection, timed
 * effect, summon, shape, stat, …) wrapped in an {@link EffectSubTypeWrapper}, and parses the
 * numbers with {@code ParseUtils}. The {@code effect-yx:} pair and the {@code dice:} and
 * {@code expr:} lines are read by the sibling C handlers and are carried across here too.
 *
 * <p>Every failure stops the load with a {@link DataFileParseException}, as a C parse error does.
 *
 * <p>Two things C does at load are deliberately not done here. Dice and expressions are kept
 * as raw text and not evaluated - see the note in - and the load-time
 * refusal of a bad {@code dice:} or {@code expr:} string (C's {@code dice_parse_string},
 * {@code expression_add_operations_string} and {@code dice_bind_expression}) waits for the roll
 * engine, which will be called from this class when it exists (accepted 261025). A sub-type
 * written as a number, which C's {@code effect_subtype} reads with {@code strtol} first and
 * stores as it is, is also not accepted (accepted deviation 261025, "for the time being", entry
 * "A sub-type written as a number ..." in {@code docs/Accepted_Deviations.md}). No grammar
 * delivers an all-digit sub-type: the effect-block and trap lexers' sub-type tokens hold no
 * digits, and the player-timed lexer sends an all-digit field to its integer token, which its
 * parser refuses. So the {@code onlyDigits} branches in the per-kind {@code build...} helpers
 * that 
 * reached from a data file. They are kept for when the lexers take digits, and only the enchant
 * one has a test that calls it directly.
 *
 * <p>The radius, other parameter, {@code y} and {@code x} are read by {@code ParseUtils} as
 * {@code strtol} base 0 reads them, so {@code 010} is 8 and {@code 0x10} is 16. A number outside
 * the {@code int} range is clamped by {@code ParseUtils} where C wraps it into its 32-bit field
 * (accepted deviation 261027, "An integer too big for its C type is clamped, where C wraps it" in
 * {@code docs/Accepted_Deviations.md}).
 *
 * <p>Shapes and summons are resolved against {@link PlayerRegistry} and {@link MonsterRegistry}
 * as the effect is assembled, so both must already be loaded; an unloaded registry, or an empty
 * summon list when a summon effect gives no sub-type, throws {@link IllegalStateException} and
 * not a {@link DataFileParseException}. The timed-effect, projection, stat and monster
 * timed-effect names come from Java enums, not from a loaded file, so C's need to load
 * {@code player_timed.txt} first does not arise.
 *
 * <p>Class EffectAssembler coded before 260915, commented in full on 261029 (first on 261026),
 * updated on 261105 for the removal of the soft-error path and on 261125 for the numeric
 * sub-type note and for the split of {@code getWrapperSubType} into one helper per kind.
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
    private static final Logger logger = LogManager.getLogger(Effect2Assembler.class);
    
    public static String filename;
    
    public static Effect prevEffect = null;
    
    /**
     * Assemble every effect in one block into resolved {@link Effect}s, in the order given.
     *
     * <p>A block is only meaningful as a whole, so the first effect that fails to resolve stops
     * the load: {@link } throws a {@link DataFileParseException} naming the file and
     * the line the effect starts on, and this method lets it through. It never returns a partial
     * list and never returns {@code null}, so a caller does not need to test the result.
     *
     * <p>{@code filename} is stored in a static field for the helpers to put in their error
     * messages.
     *
     * <p>Function assemble coded before 260915, commented in full on 261029, updated on 261105 for
     * the removal of the soft-error path.
     * 
     * @return the resolved effects in order; empty if {@code records} is empty
     * @throws DataFileParseException if any effect fails to resolve
     * @author Rowan Crowther
     */
    @NotNull
    @CheckReturnValue
    public static List<Effect> assemble(@NotNull List<Directive> directives, String filename) {
        Effect2Assembler.filename = filename;
        
        List<Effect> effects = new ArrayList<>();
        prevEffect = null;
        boolean complexDiceFound = false;
        for (Directive directive : directives) {
            switch (directive.name()) {
                case "effect" -> {
                    if (prevEffect != null) {
                        effects.add(prevEffect);
                    }
                    prevEffect = new Effect();
                    parseName(directive, filename);
                }
                case "effect-yx" -> {
                    if (prevEffect != null) 
                        parseEffectYX(directive, filename);
                }
                case "dice" -> {
                    if (prevEffect != null) 
                        complexDiceFound = parseDice(directive, filename);
                }
                case "expr" -> {
                    if (prevEffect != null) {
                        parseExpr(directive, filename);
                    }
                }
            }
        }
        
        if (prevEffect != null)
            effects.add(prevEffect);
        return effects;
    }
    
    private static void checkValues(String msg, Directive directive, int correctValue) {
        if (directive.values().size() != correctValue) {
            StringBuilder names = new StringBuilder();
            for (String name : directive.values()) {
                names.append(name);
                names.append(", ");
            }

            if (!names.isEmpty()) names = new StringBuilder(names.substring(0, names.length() - 2));

            msg = msg + names;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
    }
    
    private static void parseExpr(@NotNull Directive directive, @NotNull String filename) {
        String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                "an invalid number of expression values (should be 3): ";
        checkValues(msg, directive, 3);

        if (prevEffect.getDice() == null) return;

        if (prevEffect.getDiceString() == null) {
            String fullDirective = "expr:" + directive.values().getFirst() + ":" + directive.values().get(1) +
                    ":" + directive.values().get(2);
            msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                    "a simple dice string before an expression: " + fullDirective;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }

        String exprLetter = directive.values().get(0);
        String exprName = directive.values().get(1);
        String exprValue = directive.values().get(2);
        EffectBaseType base = EffectBaseType.lookup(exprName);

        Expression expr = new Expression(exprLetter, base, exprValue);
        prevEffect.addExpression(expr);
    }
    
    private static boolean parseDice(Directive directive, String filename) {
        String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                "an invalid number of dice values (should be 1): ";
        checkValues(msg, directive, 1);
        
        String diceString = directive.values().getFirst();
        if (diceString.contains("$")) {
            prevEffect.resetExpressions();
            prevEffect.setDice(Random.Zero());
            prevEffect.setDiceString(diceString);
            return true;
        } else {
            Random dice = Random.parseStr(diceString);
            if (dice == null) {
                msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                        "an invalid dice string: " + diceString;
                logger.fatal(msg);
                throw new DataFileParseException(msg);    
            }
            prevEffect.resetExpressions();
            prevEffect.setDiceString(null);
            prevEffect.setDice(dice);
            return false;
        }
    }
    
    private static void parseName(@NotNull Directive directive, @NotNull String filename) {
        if (directive.values().size() > 4) {
            StringBuilder values = new StringBuilder();
            for (String value : directive.values()) {
                values.append(value);
                values.append(", ");
            }
            if (values.length() > 1) values = new StringBuilder(values.substring(0, values.length() - 2));

            String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                    "an incorrect number of name values (should be no more than 4): " + values;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
        
        String index = directive.values().getFirst();
        EffectEnum indexEnum = EffectEnum.lookup(index);
        if (indexEnum == null) {
            String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                    "an invalid effect index value: " + index;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
        
        EffectSubTypeEnum subtype = EffectSubTypeEnum.EST_NONE;
        
        prevEffect.setIndex(indexEnum);
        prevEffect.setSubType(subtype);
        
        if (directive.values().size() > 1) {
            subtype = indexEnum.getSubType();
            prevEffect.setSubType(subtype);
            String subtypeVal = directive.values().get(1);            

            EffectSubTypeWrapper wrapper = getWrapper(subtype, subtypeVal, directive);
            
            prevEffect.setValue(wrapper);
            prevEffect.setSubType(subtype);
        }
        
        if (directive.values().size() > 2) {
            String radius = directive.values().get(2);
            int radiusVal = ParseUtils.parseIntString("Effect", radius, directive.line(), filename, "radius");
            prevEffect.setRadius(radiusVal);
        }
        
        if (directive.values().size() > 3) {
            String parameter = directive.values().get(3);
            int paramVal = ParseUtils.parseIntString("Effect", parameter, directive.line(), filename, "parameter");
            prevEffect.setOtherParameter(paramVal);
        }
    }
    
    private static void parseEffectYX(@NotNull Directive directive, @NotNull String filename) {
        String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                "an invalid number of effect-yx values (should be 2): ";
        checkValues(msg, directive, 2);
        
        String yStr = directive.values().get(0);
        String xStr = directive.values().get(1);
        
        int y = ParseUtils.parseIntString("Effect", yStr, directive.line(), filename, "effect-yx Y");
        int x = ParseUtils.parseIntString("Effect", xStr, directive.line(), filename, "effect-yx X");
        
        prevEffect.setY(y);
        prevEffect.setX(x);
    }
    
    private static EffectSubTypeWrapper getWrapper(EffectSubTypeEnum subType, String value, Directive directive) {
        EffectSubTypeWrapper wrapper = new EffectSubTypeWrapper(subType);
        switch (subType) {
            case EST_PROJ -> {
                ProjectionEnum proj = ProjectionEnum.lookup(value);
                if (proj == null) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "an invalid projection effect value: " + directive.values().get(1);
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                
                wrapper.setValue(proj);
                return wrapper;
            }
            case EST_TMD -> {
                TimedEffect timedEffect = TimedEffect.lookup(value);
                if (timedEffect == null) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "an invalid timed effect value: " + directive.values().get(1);
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                
                wrapper.setValue(timedEffect);
                return wrapper;
            }
            case EST_NOURISH -> {
                if (value.isEmpty()) {
                    wrapper.setValue(EffectNourish.EN_INC_BY);
                    return wrapper;
                }
                
                if (ParseUtils.onlyDigits(value)) {
                    int val = ParseUtils.parseIntString("Effect", value, directive.line(), filename, "nourish effect");
                    // increment to deal with Java sentinels
                    val++;
                    if (val < 1 || val >= EffectNourish.values().length) {
                        String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                                "an out of bounds integer nourish effect value: " + directive.values().get(1);
                        logger.fatal(msg);
                        throw new DataFileParseException(msg);
                    }
                }
                EffectNourish nourish = EffectNourish.lookup(value);
                wrapper.setValue(nourish);
                return wrapper;
            }
            case EST_MON_TMD -> {
                MonTimed monTimedEffect = MonTimed.lookup(value);
                if (monTimedEffect == null) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "an invalid mon timed effect value: " + directive.values().get(1);
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                
                wrapper.setValue(monTimedEffect);
                return wrapper;
            }
            case EST_SHAPECHANGE -> {
                PlayerShape shape;
                if (value.isEmpty()) {
                    shape = PlayerRegistry.lookupPlayerShape(0);
                    if (shape == null) {
                        String msg = "Effect at line: " + directive.line() + " of file: " + filename +
                                " is null and has " +
                                "caused a null player shape violation: " + directive.values().get(1);
                        logger.fatal(msg);
                        throw new DataFileParseException(msg);
                    }
                    wrapper.setValue(shape);
                    return wrapper;
                }
                shape = PlayerRegistry.lookupPlayerShape(value);
                if (shape == null) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "caused a null player shape violation: " + directive.values().get(1);
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);                    
                }
                wrapper.setValue(shape);
                return wrapper;
            }
            case EST_SUMMON -> {
                Summon summon = MonsterRegistry.lookupSummon(value);
                if (summon == null) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "an invalid summon effect value: " + directive.values().get(1);
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                
                wrapper.setValue(summon);
                return wrapper;
            }
            case EST_STAT -> {
                Stats stat = buildStat(value, directive.line());
                
                wrapper.setValue(stat);
                return wrapper;
            }
            case EST_ENCHANT -> {
                Flag<EffectEnchant> ee = buildEnchant(value, directive.line());
                
                wrapper.setValue(ee);
                return wrapper;
            }
            case EST_EARTHQUAKE -> {
                Earthquake earthquake = Earthquake.lookup(value);
                if (earthquake == null) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "an invalid earthquake effect value: " + directive.values().get(1);
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                
                wrapper.setValue(earthquake);
                return wrapper;
            }
            case EST_GLYPH -> {
                GlyphType glyphType;
                if (value == null || value.isEmpty()) {
                    wrapper.setValue(GlyphType.GLYPH_NONE);
                    return wrapper;
                }
                
                if (ParseUtils.onlyDigits(value)) {
                    int val = ParseUtils.parseIntString("Effect", value, directive.line(), filename, "glyph effect");
                    if (val < 0 || val >= GlyphType.values().length) {
                        String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                                "an out of bounds glyph effect value: " + value;
                        logger.fatal(msg);
                        throw new DataFileParseException(msg);
                    }
                    
                    glyphType = GlyphType.values()[val];
                    wrapper.setValue(glyphType);
                    return wrapper;
                }
                
                glyphType = GlyphType.lookup(value);
                if (glyphType == null) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "an invalid glyph effect value: " + value;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                wrapper.setValue(glyphType);
                return wrapper;
            }
            case EST_TELEPORT -> {
                if (value == null || value.isEmpty()) {
                    return EffectSubTypeWrapper.teleport(false);
                }
                if ("AWAY".equals(value)) return EffectSubTypeWrapper.teleport(true);

                String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                        "an invalid teleport effect value: " + value;
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            case EST_TELEPORT_TO -> {
                if (value == null || value.isEmpty()) {
                    return EffectSubTypeWrapper.teleportTo(false);
                }
                if ("SELF".equals(value)) return EffectSubTypeWrapper.teleportTo(true);

                String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                        "an invalid teleport to effect value: " + value;
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            case EST_NONE -> {
                if (value != null && !value.equals("NONE") && !value.isEmpty()) {
                    String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                            "an invalid teleport to effect value: " + value;
                    logger.fatal(msg);
                    throw new DataFileParseException(msg);
                }
                
                return new EffectSubTypeWrapper(EffectSubTypeEnum.EST_NONE);
            }
            default -> {
                String msg = "Effect at line: " + directive.line() + " of file: " + filename + " has " +
                        "an illegal effect sub-type value: " + value;
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
        }
    }
    
    private static Stats buildStat(String value, int line) {
        Stats stat;
        
        if (value.isEmpty()) return Stats.STAT_STR;
        
        if (ParseUtils.onlyDigits(value)) {
            int statVal = ParseUtils.parseIntString("Effect", value, line, filename, "stat effect");
            // ensure NONE sentinel value is removed
            statVal++;
            
            if (statVal < 1 || statVal > Stats.values().length - 1) {
                String msg = "Effect at line: " + line + " of file: " + filename + " has " +
                        "an out of bounds stat effect value: " + value;
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
            
            return Stats.values()[statVal];
        }
        
        stat = Stats.lookup(value);
        
        if (stat == null) {
            String msg = "Effect at line: " + line + " of file: " + filename + " has " +
                    "an invalid stat effect value: " + value;
            logger.fatal(msg);
            throw new DataFileParseException(msg);
        }
        
        return stat;
    }
    
    private static Flag<EffectEnchant> buildEnchant(String value, int line) {
        Flag<EffectEnchant> enchant = new Flag<>(EffectEnchant.class);
        
        if (value == null || value.isEmpty()) return enchant;
        
        if (ParseUtils.onlyDigits(value)) {
            int valInt = ParseUtils.parseIntString("Effect", value, line, filename, "enchant effect");
            int bottomBits = Math.floorMod(valInt, 8);
            switch (bottomBits) {
                case 0 -> {}
                case 1 ->   enchant.on(EffectEnchant.EE_TOHIT);
                case 2 ->   enchant.on(EffectEnchant.EE_TODAM);
                case 3 -> { enchant.on(EffectEnchant.EE_TOHIT);
                            enchant.on(EffectEnchant.EE_TODAM); }
                case 4 ->   enchant.on(EffectEnchant.EE_TOAC);
                case 5 -> { enchant.on(EffectEnchant.EE_TOHIT);
                            enchant.on(EffectEnchant.EE_TOAC); }
                case 6 -> { enchant.on(EffectEnchant.EE_TODAM); 
                            enchant.on(EffectEnchant.EE_TOAC); }
                case 7 -> { enchant.on(EffectEnchant.EE_TOHIT); 
                            enchant.on(EffectEnchant.EE_TODAM); 
                            enchant.on(EffectEnchant.EE_TOAC); }
                
            }
        
            return enchant;
        }
        
        switch (value) {
            case "TOHIT"  ->   enchant.on(EffectEnchant.EE_TOHIT);
            case "TODAM"  ->   enchant.on(EffectEnchant.EE_TODAM);
            case "TOAC"   ->   enchant.on(EffectEnchant.EE_TOAC);
            case "TOBOTH" -> { enchant.on(EffectEnchant.EE_TOHIT);
                               enchant.on(EffectEnchant.EE_TODAM); }
            default       -> {
                String msg = "Effect at line: " + line + " of file: " + filename + " has " +
                        "an invalid enchant effect value: " + value;
                logger.fatal(msg);
                throw new DataFileParseException(msg);
            }
        }
        
        return enchant;
    }
}