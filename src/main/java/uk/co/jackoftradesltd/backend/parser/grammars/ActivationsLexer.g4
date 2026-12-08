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
 * Lexer for lib/gamedata/activation.txt: Activatable effects used by
 * objects. Includes whether it needs aiming <boolean>, difficulty level
 * <integer>, power <integer>, a message <String>, a description <String>, and
 * its effects. An effect is an effect: line followed by any effect-yx:, dice:
 * and expr: lines for it; all four are lexed here, in their own modes, and
 * turned into effects by Effect2Assembler.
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
 */
lexer grammar ActivationsLexer;
import CommentsAndEol;

/*
 * @author Rowan Crowther
 *
 * NAME, literal directive keyword followed by pushing into NAME_MODE.
 * cf ActivationsGrammar.g4 name rule
 */
NAME
        :   'name:' -> pushMode(NAME_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * AIM, literal directive keyword - stays in same mode. cf ActivationsGrammar.g4
 * aim rule
 */
AIM
        :   'aim:'
        ;

/*
 * @author Rowan Crowther
 *
 * LEVEL, literal directive keyword - stays in same mode. cf ActivationsGrammar.g4
 * level rule
 */
LEVEL
        :   'level:'
        ;

/*
 * @author Rowan Crowther
 *
 * POWER, literal directive keyword - stays in same mode. cf
 * ActivationsGrammar.g4 power rule
 */
POWER
        :   'power:'
        ;

/*
 * @author Rowan Crowther
 *
 * MSG, literal directive keyword followed by pushing into DESC_MODE
 * This shares DESC_MODE with DESC, as both require a free-text
 * string grabbed up to the end of the line.
 * cf ActivationsGrammar.g4 msg rule
 */
MSG
        :   'msg:' -> pushMode(DESC_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * DESC, literal directive keyword followed by pushing into DESC_MODE
 * This shares DESC_MODE with MSG, as both require a free-text
 * string grabbed up to the end of the line. cf ActivationsGrammar.g4 desc
 * rule
 */
DESC
        :   'desc:' -> pushMode(DESC_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT, literal directive keyword. It switches (does not push) into
 * EFFECT_TYPE_MODE, which reads the effect name and then, after each colon, the
 * sub-type, the radius and the other number in a mode of their own. The end of
 * the line in any of those modes switches back to DEFAULT_MODE, so a line may
 * stop after any part. cf ActivationsGrammar.g4 effect rule
 */
EFFECT
        :   'effect:' -> mode(EFFECT_TYPE_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * DICE, literal directive keyword followed by pushing into DESC_MODE, which
 * takes the dice text up to the end of the line. cf ActivationsGrammar.g4 dice rule
 */
DICE
        :   'dice:' -> pushMode(DESC_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR, literal directive keyword. It switches into EXPR_MODE, which reads the
 * letter, then (after a colon) the base value name in EXPR_EXPRESSION, then
 * (after another colon) the operations text in EXPR_CODE. cf ActivationsGrammar.g4
 * expr rule
 */
EXPR
        :   'expr:' -> mode(EXPR_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_YX, literal directive keyword - stays in same mode, so the two
 * numbers that follow are INTEGER tokens with a COLON between them. cf
 * ActivationsGrammar.g4 effectYX rule
 */
EFFECT_YX
        :   'effect-yx:'
        ;

/*
 * @author Rowan Crowther
 *
 * INTEGER, the value of aim:, level:, power: and the two numbers of effect-yx:.
 * An optional sign, an optional 0x prefix and one or more hexadecimal digits,
 * then anything up to a colon or the end of the line. The token holds the text
 * as written and does not work out a number: ParseUtils reads it later, as C's
 * strtol and strtoul do (base 0, stopping at the first character that does not
 * belong), so "012", "0x1f" and "12abc" all lex, and text with no digit in it
 * is refused when it is read.
 */
INTEGER
        :   ('-' | '+')? ('0x' | '0X')? ('0'..'9' | 'a'..'f' | 'A'..'F')+ ~('\r' | '\n' | ':')*
        ;

/*
 * @author Rowan Crowther
 *
 * COLON, the separator between the two numbers of an effect-yx: line.
 */
COLON
        :   ':'
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR_MODE, the first part of an expr: line: the letter that the dice: line
 * writes as $ and that letter. A line that ends here, with no colon, is a
 * syntax error in the grammar.
 */
mode EXPR_MODE;

EXPR_LETTER
        :   ~('\r' | '\n' | ':')+
        ;

LETTER_COLON
        :   ':' -> mode(EXPR_EXPRESSION)
        ;

LETTER_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR_EXPRESSION, the second part of an expr: line: the base value name, such
 * as PLAYER_LEVEL, up to the next colon.
 */
mode EXPR_EXPRESSION;

EXPR_EXPR
        :   ~('\r' | '\n' | ':')+
        ;

EXPR_COLON
        :   ':' -> mode(EXPR_CODE)
        ;

EXPR_EXPR_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR_CODE, the last part of an expr: line: the operations text, such as
 * "* 3", to the end of the line. A colon is part of it.
 */
mode EXPR_CODE;

CODE
        :   ~('\r' | '\n')+
        ;

EXPR_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_TYPE_MODE, the first part of an effect: line: the effect name, up to
 * a colon or the end of the line. Blanks are part of the name, as in C.
 */
mode EFFECT_TYPE_MODE;

TYPE
        :   ~('\n' | '\r' | ':')+
        ;

EFFECT_TYPE_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

EFFECT_TYPE_COLON
        :   ':' -> mode(EFFECT_SUBTYPE_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_SUBTYPE_MODE, the second part of an effect: line: the sub-type, such
 * as POISONED for CURE, up to a colon or the end of the line.
 */
mode EFFECT_SUBTYPE_MODE;

SUBTYPE
        :   ~('\n' | '\r' | ':')+
        ;

EFFECT_SUBTYPE_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

EFFECT_SUBTYPE_COLON
        :   ':' -> mode(EFFECT_RADIUS_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_RADIUS_MODE, the third part of an effect: line: the radius, written
 * like INTEGER, up to a colon or the end of the line.
 */
mode EFFECT_RADIUS_MODE;

RADIUS
        :   ('-' | '+')? ('0x' | '0X')? ('0'..'9' | 'a'..'f' | 'A'..'F')+ ~('\r' | '\n' | ':')*
        ;

EFFECT_RADIUS_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

EFFECT_RADIUS_COLON
        :   ':' -> mode(EFFECT_OTHER_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_OTHER_MODE, the last part of an effect: line: the other number,
 * written like INTEGER, to the end of the line. Anything after the number,
 * including more colons, is part of the token and is dropped when the number
 * is read, as C drops a field past the last one it registers.
 */
mode EFFECT_OTHER_MODE;

OTHER
        :   ('-' | '+')? ('0x' | '0X')? ('0'..'9' | 'a'..'f' | 'A'..'F')+ ~('\r' | '\n')*
        ;

EFFECT_OTHER_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * NAME_MODE a mode to pull in a NAME_STRING which consists of everything up to,
 * but not including, the end of the line, as C reads name as a str. Once that
 * has been pulled in the mode-stack is popped back to DEFAULT_MODE
 */
mode NAME_MODE;

/*
 * @author Rowan Crowther
 *
 * NAME_STRING, a token which consists of everything up to, but not including,
 * the end of the line: lower case, inner blanks and trailing blanks all stay in
 * the name. Once that has been pulled in the mode-stack is popped back to
 * DEFAULT_MODE. cf ActivationsGrammar.g4 name rule
 */
NAME_STRING
        :   ~('\r' | '\n')+ -> popMode
        ;

/*
 * @author Rowan Crowther
 *
 * DESC_MODE a mode to pull in a DESC_STRING which is based on a
 * ACTIVATION_FREE_STRING_FRAGMENT wrapped in a DESC_STRING.
 *
 * The FREE_STRING_FRAGMENT has had ACTIVATION_ appended to its
 * front to ensure that it doesn't cause confusion with other
 * grammars going forward.
 */
mode DESC_MODE;

/*
 * @author Rowan Crowther
 *
 * Fragment which pulls everything up to, but not including, the
 * new line character.
 */
fragment ACTIVATION_FREE_STRING_FRAGMENT
        :   (~('\n' | '\r'))+
        ;

/*
 * @author Rowan Crowther
 *
 * Token wrapping ACTIVATION_FREE_STRING_FRAGMENT. cf
 * ActivationsGrammar.g4 desc and msg rules
 */
DESC_STRING
        :   ACTIVATION_FREE_STRING_FRAGMENT -> popMode
        ;