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
 * and expr: lines for it; all four are lexed here and turned into effects by
 * Effect2Assembler. effect: and expr: each have modes of their own, dice: reads
 * its text in DESC_MODE, and effect-yx: stays in DEFAULT_MODE.
 *
 * Cf. src/obj-init.c: struct file_parser act_parser, whose directive table is
 * init_parse_act() and whose finish_parse_act() assigns each activation a
 * sequential index used for array-based lookups elsewhere in the engine.
 *
 * How C cuts a line (parser_parse() in src/parser.c): the directive is the text
 * up to the first colon. Each int, uint and sym field then ends at the next
 * colon, and the last field of a directive, if it is a str, takes the rest of
 * the line, colons and blanks included. The modes below follow that cut: msg:,
 * desc:, dice: and name: are str fields and take the whole line, and the
 * colon-separated fields of effect:, effect-yx: and expr: are lexed one mode at
 * a time. C also skips an empty field (strtok on a colon), which the lexer does
 * not do; that is parked, see docs/Parked.md, "An empty part after a colon on an
 * Activation line".
 *
 * The index is kept: ActivationAssembler numbers each Activation by its place
 * in the finished list (Activation.setIndex), from 0 where C counts from 1, and
 * the list is in reverse file order as C's is. Lookups elsewhere use the
 * Activation object from that List, not the index into a [] array.
 *
 * Lexer ActivationsLexer coded on or before 261208, commented in full on 261208.
 */
lexer grammar ActivationsLexer;
import CommentsAndEol;

/*
 * @author Rowan Crowther
 *
 * NAME, literal directive keyword followed by pushing into NAME_MODE. C:
 * "name str name" in init_parse_act(). cf ActivationsGrammar.g4 name rule
 *
 * Token NAME coded on or before 261208, commented in full on 261208.
 */
NAME
        :   'name:' -> pushMode(NAME_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * AIM, literal directive keyword - stays in same mode. C: "aim uint aim" in
 * init_parse_act(). cf ActivationsGrammar.g4 aim rule
 *
 * Token AIM coded on or before 261208, commented in full on 261208.
 */
AIM
        :   'aim:'
        ;

/*
 * @author Rowan Crowther
 *
 * LEVEL, literal directive keyword - stays in same mode. C: "level int level" in
 * init_parse_act(). cf ActivationsGrammar.g4 level rule
 *
 * Token LEVEL coded on or before 261208, commented in full on 261208.
 */
LEVEL
        :   'level:'
        ;

/*
 * @author Rowan Crowther
 *
 * POWER, literal directive keyword - stays in same mode. C: "power uint power" in
 * init_parse_act(). cf ActivationsGrammar.g4 power rule
 *
 * Token POWER coded on or before 261208, commented in full on 261208.
 */
POWER
        :   'power:'
        ;

/*
 * @author Rowan Crowther
 *
 * MSG, literal directive keyword followed by pushing into DESC_MODE
 * This shares DESC_MODE with DESC and DICE, as all three require a free-text
 * string grabbed up to the end of the line; C reads each as a str field
 * ("msg str msg" in init_parse_act()).
 * cf ActivationsGrammar.g4 msg rule
 *
 * Token MSG coded on or before 261208, commented in full on 261208.
 */
MSG
        :   'msg:' -> pushMode(DESC_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * DESC, literal directive keyword followed by pushing into DESC_MODE
 * This shares DESC_MODE with MSG and DICE, as all three require a free-text
 * string grabbed up to the end of the line; C reads each as a str field
 * ("desc str desc" in init_parse_act()). cf ActivationsGrammar.g4 desc
 * rule
 *
 * Token DESC coded on or before 261208, commented in full on 261208.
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
 * stop after any part. C: "effect sym eff ?sym type ?int radius ?int other" in
 * init_parse_act(). cf ActivationsGrammar.g4 effect rule
 *
 * Token EFFECT coded on or before 261208, commented in full on 261208.
 */
EFFECT
        :   'effect:' -> mode(EFFECT_TYPE_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * DICE, literal directive keyword followed by pushing into DESC_MODE, which
 * takes the dice text up to the end of the line, as C reads it as a str field
 * ("dice str dice" in init_parse_act()). cf ActivationsGrammar.g4 dice rule
 *
 * Token DICE coded on or before 261208, commented in full on 261208.
 */
DICE
        :   'dice:' -> pushMode(DESC_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR, literal directive keyword. It switches into EXPR_MODE, which reads the
 * letter, then (after a colon) the base value name in EXPR_EXPRESSION, then
 * (after another colon) the operations text in EXPR_CODE. C: "expr sym name sym
 * base str expr" in init_parse_act(). cf ActivationsGrammar.g4 expr rule
 *
 * Token EXPR coded on or before 261208, commented in full on 261208.
 */
EXPR
        :   'expr:' -> mode(EXPR_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_YX, literal directive keyword - stays in same mode, so the two
 * numbers that follow are INTEGER tokens with a COLON between them. C:
 * "effect-yx int y int x" in init_parse_act(). cf ActivationsGrammar.g4
 * effectYX rule
 *
 * Token EFFECT_YX coded on or before 261208, commented in full on 261208.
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
 *
 * Token INTEGER coded before 261208.
 */
INTEGER
        :   INT_FRAGMENT ~('\r' | '\n' | ':')*
        ;

/*
 * @author Rowan Crowther
 *
 * INT_FRAGMENT, the head of a number as C's strtol and strtoul read it in base
 * 0: an optional sign, an optional 0x prefix and one or more hexadecimal
 * digits. INTEGER, RADIUS and OTHER each start with it and add a tail of their
 * own: INTEGER and RADIUS take anything up to a colon or the end of the line,
 * and OTHER takes anything up to the end of the line, colons included. The
 * fragment holds no colon and no tail, so the colons stay available to COLON
 * and to the colon tokens of the effect: modes.
 *
 * Fragment INT_FRAGMENT coded on 261208, commented in full on 261208.
 */
fragment
    INT_FRAGMENT
        :   ('-' | '+')? ('0x' | '0X')? ('0'..'9' | 'a'..'f' | 'A'..'F')+
        ;

/*
 * @author Rowan Crowther
 *
 * COLON, the separator between the two numbers of an effect-yx: line.
 *
 * Token COLON coded before 261208.
 */
COLON
        :   ':'
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR_MODE, the first part of an expr: line: the name of the variable that
 * a dice: line writes after a $, such as B. C reads it as a sym, any text up to
 * the next colon, so it is not limited to a letter here. A line that ends here,
 * with no colon, is a syntax error in the grammar. C field: the first sym of
 * "expr sym name sym base str expr" in init_parse_act().
 *
 * Mode EXPR_MODE coded on or before 261208, commented in full on 261208.
 */
mode EXPR_MODE;

/*
 * EXPR_LETTER, the variable name: everything up to a colon or the end of the
 * line. C field {@code name}.
 *
 * Token EXPR_LETTER coded on or before 261208, commented in full on 261208.
 */
EXPR_LETTER
        :   ~('\r' | '\n' | ':')+
        ;

/*
 * LETTER_COLON, the colon after the variable name; it switches to
 * EXPR_EXPRESSION.
 *
 * Token LETTER_COLON coded on or before 261208, commented in full on 261208.
 */
LETTER_COLON
        :   ':' -> mode(EXPR_EXPRESSION)
        ;

/*
 * LETTER_EOL, the end of the line where the variable name was the last part. It
 * is skipped, so the grammar sees no token for it, and the lexer returns to
 * DEFAULT_MODE; the grammar then reports the missing colon.
 *
 * Token LETTER_EOL coded on or before 261208, commented in full on 261208.
 */
LETTER_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR_EXPRESSION, the second part of an expr: line: the base value name, such
 * as PLAYER_LEVEL, up to the next colon. C field: the second sym ({@code base})
 * of "expr sym name sym base str expr" in init_parse_act().
 *
 * Mode EXPR_EXPRESSION coded on or before 261208, commented in full on 261208.
 */
mode EXPR_EXPRESSION;

/*
 * EXPR_EXPR, the base value name: everything up to a colon or the end of the
 * line. C field {@code base}.
 *
 * Token EXPR_EXPR coded on or before 261208, commented in full on 261208.
 */
EXPR_EXPR
        :   ~('\r' | '\n' | ':')+
        ;

/*
 * EXPR_COLON, the colon after the base value name; it switches to EXPR_CODE.
 *
 * Token EXPR_COLON coded on or before 261208, commented in full on 261208.
 */
EXPR_COLON
        :   ':' -> mode(EXPR_CODE)
        ;

/*
 * EXPR_EXPR_EOL, the end of the line where the base value name was the last
 * part. It is skipped and the lexer returns to DEFAULT_MODE; the grammar then
 * reports the missing colon.
 *
 * Token EXPR_EXPR_EOL coded on or before 261208, commented in full on 261208.
 */
EXPR_EXPR_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EXPR_CODE, the last part of an expr: line: the operations text, such as
 * "* 3", to the end of the line. A colon is part of it. C field: the str
 * ({@code expr}) of "expr sym name sym base str expr" in init_parse_act(),
 * which takes the rest of the line.
 *
 * Mode EXPR_CODE coded on or before 261208, commented in full on 261208.
 */
mode EXPR_CODE;

/*
 * CODE, the operations text: everything to the end of the line, blanks and
 * colons included. C field {@code expr}.
 *
 * Token CODE coded on or before 261208, commented in full on 261208.
 */
CODE
        :   ~('\r' | '\n')+
        ;

/*
 * EXPR_EOL, the end of the line that finishes an expr: line. It is skipped and
 * the lexer returns to DEFAULT_MODE.
 *
 * Token EXPR_EOL coded on or before 261208, commented in full on 261208.
 */
EXPR_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_TYPE_MODE, the first part of an effect: line: the effect name, up to
 * a colon or the end of the line. Blanks are part of the name, as in C. C field:
 * the required sym ({@code eff}) of "effect sym eff ?sym type ?int radius ?int
 * other" in init_parse_act().
 *
 * Mode EFFECT_TYPE_MODE coded on or before 261208, commented in full on 261208.
 */
mode EFFECT_TYPE_MODE;

/*
 * TYPE, the effect name, such as CURE or BALL: everything up to a colon or the
 * end of the line. C field {@code eff}.
 *
 * Token TYPE coded on or before 261208, commented in full on 261208.
 */
TYPE
        :   ~('\n' | '\r' | ':')+
        ;

/*
 * EFFECT_TYPE_EOL, the end of the line where the effect name was the last part.
 * It is skipped and the lexer returns to DEFAULT_MODE.
 *
 * Token EFFECT_TYPE_EOL coded on or before 261208, commented in full on 261208.
 */
EFFECT_TYPE_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * EFFECT_TYPE_COLON, the colon after the effect name; it switches to
 * EFFECT_SUBTYPE_MODE.
 *
 * Token EFFECT_TYPE_COLON coded on or before 261208, commented in full on 261208.
 */
EFFECT_TYPE_COLON
        :   ':' -> mode(EFFECT_SUBTYPE_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_SUBTYPE_MODE, the second part of an effect: line: the sub-type, such
 * as POISONED for CURE, up to a colon or the end of the line. C field: the
 * optional sym {@code type} in init_parse_act().
 *
 * Mode EFFECT_SUBTYPE_MODE coded on or before 261208, commented in full on 261208.
 */
mode EFFECT_SUBTYPE_MODE;

/*
 * SUBTYPE, the effect sub-type: everything up to a colon or the end of the
 * line. C field {@code type}.
 *
 * Token SUBTYPE coded on or before 261208, commented in full on 261208.
 */
SUBTYPE
        :   ~('\n' | '\r' | ':')+
        ;

/*
 * EFFECT_SUBTYPE_EOL, the end of the line where the sub-type was the last part.
 * It is skipped and the lexer returns to DEFAULT_MODE.
 *
 * Token EFFECT_SUBTYPE_EOL coded on or before 261208, commented in full on 261208.
 */
EFFECT_SUBTYPE_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * EFFECT_SUBTYPE_COLON, the colon after the sub-type; it switches to
 * EFFECT_RADIUS_MODE.
 *
 * Token EFFECT_SUBTYPE_COLON coded on or before 261208, commented in full on 261208.
 */
EFFECT_SUBTYPE_COLON
        :   ':' -> mode(EFFECT_RADIUS_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_RADIUS_MODE, the third part of an effect: line: the radius, written
 * like INTEGER, up to a colon or the end of the line. C field: the optional int
 * {@code radius} in init_parse_act().
 *
 * Mode EFFECT_RADIUS_MODE coded on or before 261208, commented in full on 261208.
 */
mode EFFECT_RADIUS_MODE;

/*
 * RADIUS, the radius as written: INT_FRAGMENT then anything up to a colon or
 * the end of the line, read as a number later, as for INTEGER. C field
 * {@code radius}.
 *
 * Token RADIUS coded on or before 261208, commented in full on 261208.
 */
RADIUS
        :   INT_FRAGMENT  ~('\r' | '\n' | ':')*
        ;

/*
 * EFFECT_RADIUS_EOL, the end of the line where the radius was the last part. It
 * is skipped and the lexer returns to DEFAULT_MODE.
 *
 * Token EFFECT_RADIUS_EOL coded on or before 261208, commented in full on 261208.
 */
EFFECT_RADIUS_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * EFFECT_RADIUS_COLON, the colon after the radius; it switches to
 * EFFECT_OTHER_MODE.
 *
 * Token EFFECT_RADIUS_COLON coded on or before 261208, commented in full on 261208.
 */
EFFECT_RADIUS_COLON
        :   ':' -> mode(EFFECT_OTHER_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * EFFECT_OTHER_MODE, the last part of an effect: line: the other number,
 * written like INTEGER, to the end of the line. Anything after the number,
 * including more colons, is part of the token and is dropped when the number
 * is read, as C drops a field past the last one it registers. C field: the
 * optional int {@code other} in init_parse_act().
 *
 * Mode EFFECT_OTHER_MODE coded on or before 261208, commented in full on 261208.
 */
mode EFFECT_OTHER_MODE;

/*
 * OTHER, the other number as written: INT_FRAGMENT then everything to the end
 * of the line, colons included, read as a number later. C field {@code other}.
 *
 * Token OTHER coded on or before 261208, commented in full on 261208.
 */
OTHER
        :   INT_FRAGMENT  ~('\r' | '\n')*
        ;

/*
 * EFFECT_OTHER_EOL, the end of the line that finishes an effect: line. It is
 * skipped and the lexer returns to DEFAULT_MODE.
 *
 * Token EFFECT_OTHER_EOL coded on or before 261208, commented in full on 261208.
 */
EFFECT_OTHER_EOL
        :   NL -> skip, mode(DEFAULT_MODE)
        ;

/*
 * @author Rowan Crowther
 *
 * NAME_MODE a mode to pull in a NAME_STRING which consists of everything up to,
 * but not including, the end of the line, as C reads name as a str. Once that
 * has been pulled in the mode-stack is popped back to DEFAULT_MODE. C field:
 * the str in "name str name" in init_parse_act().
 *
 * Mode NAME_MODE coded on or before 261208, commented in full on 261208.
 */
mode NAME_MODE;

/*
 * @author Rowan Crowther
 *
 * NAME_STRING, a token which consists of everything up to, but not including,
 * the end of the line: lower case, inner blanks and trailing blanks all stay in
 * the name. Once that has been pulled in the mode-stack is popped back to
 * DEFAULT_MODE. cf ActivationsGrammar.g4 name rule
 *
 * Token NAME_STRING coded before 261208.
 */
NAME_STRING
        :   ~('\r' | '\n')+ -> popMode
        ;

/*
 * @author Rowan Crowther
 *
 * DESC_MODE a mode to pull in a DESC_STRING which is based on a
 * ACTIVATION_FREE_STRING_FRAGMENT wrapped in a DESC_STRING. MSG, DESC and DICE
 * all push this mode, and DESC_STRING pops it, so each returns to DEFAULT_MODE
 * with the end of the line still to come.
 *
 * The FREE_STRING_FRAGMENT has had ACTIVATION_ appended to its
 * front to ensure that it doesn't cause confusion with other
 * grammars going forward.
 *
 * Mode DESC_MODE coded on or before 261208, commented in full on 261208.
 */
mode DESC_MODE;

/*
 * @author Rowan Crowther
 *
 * Fragment which pulls everything up to, but not including, the
 * new line character.
 *
 * Fragment ACTIVATION_FREE_STRING_FRAGMENT coded before 261208.
 */
fragment ACTIVATION_FREE_STRING_FRAGMENT
        :   (~('\n' | '\r'))+
        ;

/*
 * @author Rowan Crowther
 *
 * Token wrapping ACTIVATION_FREE_STRING_FRAGMENT. cf
 * ActivationsGrammar.g4 desc and msg rules
 *
 * Token DESC_STRING coded before 261208.
 */
DESC_STRING
        :   ACTIVATION_FREE_STRING_FRAGMENT -> popMode
        ;