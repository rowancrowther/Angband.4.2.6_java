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

/*
 * @author Rowan Crowther
 *
 * Parser grammar for lib/gamedata/activation.txt: Activatable effects used by
 * objects. Includes whether it needs aiming <boolean>, difficulty level
 * <integer>, power <integer>, a message <String>, a description <String>, and
 * its effects. An effect is an effect: line followed by any effect-yx:, dice:
 * and expr: lines for it; each directive becomes a Directive and
 * Effect2Assembler turns the effect ones into effects.
 *
 * Cf. src/obj-init.c: struct file_parser act_parser,
 * directive table in obj-init.c, and finish_parse_act
 * (obj-init.c) which assigns each activation a sequential index
 * used for array-based lookups elsewhere in the engine.
 *
 * The index is kept: ActivationAssembler numbers each Activation by its place
 * in the finished list (Activation.setIndex), from 0 where C counts from 1, and
 * the list is in reverse file order as C's is. Lookups elsewhere use the
 * Activation object from that List, not the index into a [] array.
 *
 * Grammar ActivationsGrammar coded on 261208, commented in full on 261208.
 */
parser grammar ActivationsGrammar;
options { tokenVocab = ActivationsLexer; }

/*
 * @author Rowan Crowther
 *
 * Imports of the parse record and the directive it holds, and of List and
 * ArrayList
 *
 * Header action coded on 261208, commented in full on 261208.
 */
@header {
    import uk.co.jackoftradesltd.backend.parser.activation.ActivationParseRecord;
    import uk.co.jackoftradesltd.backend.parser.grammars.Directive;

    import java.util.List;
    import java.util.ArrayList;
}

/*
 * @author Rowan Crowther
 *
 * "name:<NAME_STRING>" initial token in an activation record. This
 * string is used by other data files as a reference to get a
 * particular activation from the list of all activations.
 *
 * cf ActivationsLexer.g4 NAME & NAME_STRING tokens
 *
 * Rule name coded on 261208, commented in full on 261208.
 */
name
        returns[Directive directive]
        :   NAME v=NAME_STRING { 
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("name", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "aim:<INTEGER>" used to create a boolean to determine whether this
 * activation requires aiming. The shipped file writes 0 or 1, but C takes any
 * unsigned number and any non-zero one is true; the text is kept as written and
 * ActivationAssembler reads it.
 *
 * cf ActivationsLexer.g4 AIM token
 *
 * Rule aim coded on 261208, commented in full on 261208.
 */
aim
        returns[Directive directive]
        :   AIM v=INTEGER { 
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("aim", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "level:<INTEGER>" the difficulty of causing this activation to occur.
 *
 * cf ActivationsLexer.g4 LEVEL token
 *
 * Rule level coded on 261208, commented in full on 261208.
 */
level
        returns[Directive directive]
        :   LEVEL v=INTEGER { 
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("level", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "power:<INTEGER>" the relative power for an object-power calculation.
 *
 * cf ActivationsLexer.g4 POWER token
 *
 * Rule power coded on 261208, commented in full on 261208.
 */
power
        returns[Directive directive]
        :   POWER v=INTEGER { 
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("power", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "effect:<TYPE>[:<SUBTYPE>[:<RADIUS>[:<OTHER>]]]" an effect the activation
 * has: the effect name, then optionally a sub-type, a radius and one more
 * number, each after a colon. The values are kept as text in the Directive, in
 * that order, and Effect2Assembler resolves the name, the sub-type for that
 * effect and the numbers. An effect line may have the name alone.
 *
 * cf ActivationsLexer.g4 EFFECT token and the EFFECT_TYPE_MODE to
 * EFFECT_OTHER_MODE modes
 *
 * Rule effect coded on 261208, commented in full on 261208.
 */
effect
        returns[Directive directive]
        @init {
            List<String> values = new ArrayList<>();
        }
        :   EFFECT e1=TYPE {
                values.add($e1.getText());
            }
            (EFFECT_TYPE_COLON e2=SUBTYPE {
                values.add($e2.getText());
            }
            (EFFECT_SUBTYPE_COLON e3=RADIUS {
                values.add($e3.getText());
            }
            (EFFECT_RADIUS_COLON e4=OTHER {
                values.add($e4.getText());
            })?)?)? {
                $directive = new Directive("effect", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "dice:<String>" the dice for the effect written before it, such as "20" or
 * "$B+1d25", where a $ letter stands for an expression given by a later expr:
 * line. The text is kept whole, to the end of the line, in the Directive.
 *
 * cf ActivationsLexer.g4 DICE token (which shares DESC_MODE with desc and msg)
 *
 * Rule dice coded on 261208, commented in full on 261208.
 */
dice
        returns[Directive directive]
        :   DICE v=DESC_STRING {
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("dice", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "expr:<NAME>:<BASE>:<OPERATIONS>" gives the value of a $ variable in the
 * dice: line before it: the variable's name (such as B), a base value name
 * (such as PLAYER_LEVEL) and the operations to apply to it (such as "* 3").
 * The three parts are kept as text, in that order, in the Directive; the
 * operations run to the end of the line and may hold a colon.
 *
 * C reads the name and the base as sym fields ("expr sym name sym base str
 * expr"), each any text up to the next colon, so the name is not limited to
 * letters here: "1", "A_B" and " A" all lex. C does not refuse such a name when
 * it reads the line. It drops the line when the last effect has no dice, and
 * refuses it as unbound when the effect has dice, because a $ variable in
 * z-dice.c is upper-case letters only, matched without regard to case.
 * Effect2Assembler does the dropping; the unbound refusal is parked ("Load-time
 * checks on dice: and expr: text" in docs/Parked.md). A line with no name, base
 * or operations is a syntax error, as C's missing-field refusal.
 *
 * cf ActivationsLexer.g4 EXPR token and the EXPR_MODE, EXPR_EXPRESSION and
 * EXPR_CODE modes
 *
 * Rule expr coded on 261208, commented in full on 261208.
 */
expr
        returns[Directive directive]
        @init {
            List<String> values = new ArrayList<>();
        }
        :   EXPR l=EXPR_LETTER LETTER_COLON
            e=EXPR_EXPR EXPR_COLON
            v=CODE {
                values.add($l.getText());
                values.add($e.getText());
                values.add($v.getText());
                
                $directive = new Directive("expr", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "desc:<String>" the description shown to the player when
 * this activation is described, such as "cures blindness".
 *
 * This is a partial string and will be made part of a larger
 * string later on.
 *
 * cf ActivationsLexer.g4 DESC & DESC_STRING tokens
 *
 * Rule desc coded on 261208, commented in full on 261208.
 */
desc
        returns[Directive directive]
        :   DESC v=DESC_STRING {
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("desc", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "msg:<String>" the message shown to the player when the
 * activation is triggered, such as "Your {kind} radiate{s}
 * deep purple...". This message can include {} tags to allow
 * the message to be customized to the item which is being
 * activated.
 *
 * cf ActivationsLexer.g4 MSG & DESC_STRING tokens
 *
 * Rule msg coded on 261208, commented in full on 261208.
 */
msg
        returns[Directive directive]
        :   MSG v=DESC_STRING
            { 
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("msg", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * "effect-yx:<INTEGER>:<INTEGER>" the y and x offsets for the effect written
 * before it. Both numbers are required, and are kept as text, y first, in the
 * Directive.
 *
 * cf ActivationsLexer.g4 EFFECT_YX token
 *
 * Rule effectYX coded on 261208, commented in full on 261208.
 */
effectYX
        returns[Directive directive]
        :   EFFECT_YX y=INTEGER COLON x=INTEGER {
                List<String> values = new ArrayList<>();
                String yValue = $y.getText();
                values.add(yValue);
                String xValue = $x.getText();
                values.add(xValue);
                $directive = new Directive("effect-yx", values, $start.getLine());
            }
        ;

/*
 * @author Rowan Crowther
 *
 * A full activation record, starting with name, and then followed by a mix of
 * aim/level/power/msg/desc/effect/effect-yx/dice/expr. These 9 items are
 * allowed in any order and multiple versions of them are allowed per
 * activation, as C's parser runs a handler for each line it reads. Every
 * directive is kept, in file order, in the ActivationParseRecord, so a
 * repeated line is not lost; ActivationAssembler reads them one at a time and
 * hands the effect ones to Effect2Assembler.
 *
 * The grammar does not tie dice:, expr: or effect-yx: to an effect: line before
 * them. C quietly drops one that comes before any effect: line, and
 * Effect2Assembler does the same. C also drops an expr: when the last effect has
 * no dice; Effect2Assembler drops it when that effect has no $ dice string, so a
 * plain dice: followed by an expr: is dropped there where C refuses the unbound
 * expression (parked, "Load-time checks on dice: and expr: text" in
 * docs/Parked.md).
 *
 * Rule activation coded on 261208, commented in full on 261208.
 */
activation
        returns[ActivationParseRecord activationRecord]
        @init {
            List<Directive> directives = new ArrayList<>();
        }
        @after {
            $activationRecord =
                new ActivationParseRecord(directives);
        }
        :   name { directives.add($name.directive); }
        (   aim { directives.add($aim.directive); }
        |   level { directives.add($level.directive); }
        |   power { directives.add($power.directive); }
        |   msg { directives.add($msg.directive); }
        |   effect { directives.add($effect.directive); }
        |   effectYX { directives.add($effectYX.directive); }
        |   dice { directives.add($dice.directive); }
        |   expr { directives.add($expr.directive); }
        |   desc { directives.add($desc.directive); })*
        ;

/*
 * @author Rowan Crowther
 *
 * Top level - returns a List of ActivationParseRecord, one per activation in
 * file order, each holding that block's Directives, for ActivationReader to
 * hand to ActivationAssembler.
 *
 * Rule file coded on 261208, commented in full on 261208.
 */
file
        returns[List<ActivationParseRecord> records]
        :   {
                $records = new ArrayList<>();
            }
            (activation {
                $records.add($activation.activationRecord);
            })* EOF
        ;