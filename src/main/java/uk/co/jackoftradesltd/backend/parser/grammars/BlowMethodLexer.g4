// Lexer for lib/gamedata/blow_methods.txt (see BlowMethodGrammar for the full file
// description). Directive keywords are matched in the default mode, and each keyword
// pushes the mode its value is read in: BOOL for the four flags (cut:/stun:/miss:/phys:),
// whose value is a number, and FREE_TEXT_MODE for the four values that are arbitrary text
// to end-of-line (name:/msg:/act:/desc:). Both modes pop at the end of the line.
//
// name:/msg: carry a bare code (HIT, MON_HIT) that the default mode could match on
// its own, but act:/desc: carry prose with spaces, braces and punctuation
// ("insults {target}!", "release spores") that no keyword rule can. All four push
// FREE_TEXT_MODE so the value shapes is uniform: everything after the colon, verbatim.
//
// NOTE the asymmetry with most of the suite: FREE_TEXT_EOL below matches a bare
// newline, so entering FREE_TEXT_MODE and immediately leaving it is legal. A valueless
// "msg:" therefore lexes cleanly rather than erroring, which is exactly what C's
// optional "msg ?str msg" registration allows - see the msg rule in BlowMethodGrammar.
//
// CommentsAndEol supplies the comment/EOL skipping used in the default mode. It applies
// in the default mode only, so a line end inside a value is matched by that mode's own
// end-of-line rule. That is what keeps a value on its own line, as C reads one line at a
// time: "cut:" alone is refused, and the next line is never read as its number.
lexer grammar BlowMethodLexer;

import CommentsAndEol;

NAME
        :   'name:' -> pushMode(FREE_TEXT_MODE)
        ;

CUT
        :   'cut:' -> pushMode(BOOL)
        ;

STUN
        :   'stun:' -> pushMode(BOOL)
        ;

MISS
        :   'miss:' -> pushMode(BOOL)
        ;

PHYS
        :   'phys:' -> pushMode(BOOL)
        ;

MSG
        :   'msg:' -> pushMode(FREE_TEXT_MODE)
        ;

ACT
        :   'act:' -> pushMode(FREE_TEXT_MODE)
        ;

DESC
        :   'desc:' -> pushMode(FREE_TEXT_MODE)
        ;

// The value of a flag directive, entered from cut:/stun:/miss:/phys: and left at end-of-line.
// C registers each flag as a "uint" field ("cut uint cut" and so on), and parser_parse in
// parser.c reads it with strtoul in base 0; the assembler stores it as val ? true : false.
mode BOOL;

// The flag's value, as raw text for the assembler. The token follows C's reading:
//  - an optional '-' or '+' sign. A '-' is kept so the assembler can refuse it, "-0"
//    included, as parser_parse refuses a uint that starts with '-'.
//  - an optional 0x or 0X prefix, then one or more digits. a-f are allowed with or without
//    the prefix, so "ff" lexes here; the assembler refuses it because strtoul finds no
//    digit in it. A decimal digit run is the same token, so 010 is read as octal by the
//    assembler, not here.
//  - any tail to the end of the line, ':' included. strtoul stops at the first character
//    it cannot use ("5xyz" is 5), and parser_parse cuts the field at the next ':' and drops
//    any field after it ("1:x" is 1). The assembler's reading stops at the same places, and
//    a trailing blank or tab before the line end is part of the tail.
// The token cannot start with ':', so "cut::5" is a lexer error where C's strtok skips the
// empty field and reads 5. That is an accepted deviation (Accepted_Deviations.md, "An empty
// ':' field before a blow-method flag's number").
BOOL_INT
        :   ('-' | '+')? ('0x' | '0X')? ('0'..'9' | 'a'..'f' | 'A'..'F')+ ~('\r' | '\n')*
        ;

// Ends the flag's value and returns to the default mode. NL takes any blanks before the
// line end, as CommentsAndEol's EOL does. A flag with no value meets this rule where
// BOOL_INT should be, so the parser reports the missing number, as C reports
// PARSE_ERROR_MISSING_FIELD.
BOOL_EOL
        :   NL -> skip, popMode
        ;

// Free-form value text, entered from name:/msg:/act:/desc: and left at end-of-line.
mode FREE_TEXT_MODE;

// Everything up to (but excluding) the line terminator. Excluding '\r' as well as '\n'
// keeps a CRLF file's carriage return out of the captured value, so the token text is
// identical on both line-ending conventions and needs no trailing trim.
STRING
        :   ~('\r' | '\n')+
        ;

// Ends the free-text run and returns to the default mode. Matching a bare newline (no
// preceding STRING) is deliberate: it makes an empty value such as "msg:" legal - see
// the mode note in the header block above.
FREE_TEXT_EOL
        :   NL -> skip, popMode
        ;
