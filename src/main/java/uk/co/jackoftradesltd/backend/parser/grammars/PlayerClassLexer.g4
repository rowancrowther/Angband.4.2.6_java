// Lexer for class.txt (feeds PlayerClassGrammar). The default mode tokenizes the line-leading
// directives (name:, stats:, equip:, book:, spell:, ...); most directives switch into a purpose-
// built sub-mode so the remainder of the line lexes under the right rules — free text (names,
// titles, descriptions), colon-delimited fields (equip/book/spell), flag lists, book graphics and
// book properties each get their own mode, popping back at end-of-line.
lexer grammar PlayerClassLexer;

import CommentsAndEol, Flags, EffectBlockLexer, AngbandDisplayCharacter;

NAME
        :   'name:' -> pushMode(CLASS_FREE_TEXT_MODE)
        ;

STATS
        :   'stats:' // Colon delimited integers
        ;

SKILL_DISARM_PHYS
        :   'skill-disarm-phys:' // Colon delimited integers
        ;

SKILL_DISARM_MAGIC
        :   'skill-disarm-magic:' // Colon delimited integers
        ;

SKILL_DEVICE
        :   'skill-device:' // Colon delimited integers
        ;

SKILL_SAVE
        :   'skill-save:' // Colon delimited integers
        ;

SKILL_STEALTH
        :   'skill-stealth:' // Colon delimited integers
        ;

SKILL_SEARCH
        :   'skill-search:' // Colon delimited integers
        ;

SKILL_MELEE
        :   'skill-melee:' // Colon delimited integers
        ;

SKILL_SHOOT
        :   'skill-shoot:' // Colon delimited integers
        ;

SKILL_THROW
        :   'skill-throw:' // Colon delimited integers
        ;

SKILL_DIG
        :   'skill-dig:' // Colon delimited integers
        ;

HITDIE
        :   'hitdie:' // integer
        ;

EXP
        :   'exp:'  // never used
        ;

MAX_ATTACKS
        :   'max-attacks:' // integer
        ;

MIN_WEIGHT
        :   'min-weight:' // integer
        ;

STRENGTH
        :   'strength-multiplier:' // integer
        ;

TITLE
        :   'title:' -> pushMode(CLASS_FREE_TEXT_MODE)
        ;

EQUIP
        :   'equip:' -> mode(EQUIP_TVALUE_MODE) // Colon delimited TValue, string, integer, integer, string
        ;

OBJ_FLAGS
        :   'obj-flags:' -> pushMode(FLAG_MODE)
        ;

PLAYER_FLAGS
        :   'player-flags:' -> pushMode(FLAG_MODE)
        ;

MAGIC
        :   'magic:' // Colon delimited integers
        ;

BOOK
        :   'book:' -> pushMode(DELIMITED_STRINGS) // Colon delimited TValue, string, string, integer, string
        ;

BOOK_GRAPHICS
        :   'book-graphics:' -> mode(GLYPH_MODE)
        ;

BOOK_PROPERTIES
        :   'book-properties:' -> pushMode(PROPERTIES_MODE)// Colon delimited integer, integer, integer ' to ' integer
        ;

SPELL
        :   'spell:' -> pushMode(DELIMITED_STRINGS) // Colon delimited string, 4 x integer
        ;

DESC
        :   'desc:' -> pushMode(CLASS_FREE_TEXT_MODE)
        ;

COLON
        :   ':'
        ;

fragment INT_FULL
        :   ('-' | '+')? ((('0x' | '0X') ('0'..'9' | 'a'..'f' | 'A'..'F')+) | ('0'..'9')+)  ~('\r' | '\n' | ':')*
        ;

fragment INT
        :   '-'? ('0'..'9')+
        ;

mode EQUIP_TVALUE_MODE;

EQ_TVALUE_STRING
        :   ~('\r' | '\n' | ':')+
        ;

EQ_TVALUE_COLON
        :   ':' -> mode(EQUIP_SVALUE_MODE)
        ;

mode EQUIP_SVALUE_MODE;

EQ_SVALUE_STRING
        :   ~('\r' | '\n' | ':')+
        ;

EQ_SVALUE_COLON
        :   ':' -> mode(EQUIP_MIN_MODE)
        ;

mode EQUIP_MIN_MODE;

EQ_MIN_INTEGER
        :   INT_FULL
        ;

EQ_MIN_COLON
        :   ':' -> mode(EQUIP_MAX_MODE)
        ;

mode EQUIP_MAX_MODE;

EQ_MAX_INTEGER
        :   INT_FULL
        ;

EQ_MAX_COLON
        :   ':' -> mode(EQUIP_EOPTS_MODE)
        ;

mode EQUIP_EOPTS_MODE;

EQ_EOPTS_STRINGS
        :   ~('\r' | '\n' | ':')+
        ;

EQ_EOPTS_JUNK_THEN_EOL
        :   (':' ~('\r' | '\n')* NL 
        |   NL) -> skip, mode(DEFAULT_MODE)
        ;


mode PROPERTIES_MODE;

PROP_INT
        :   '-'? ('0'..'9')+
        ;

PROP_COLON
        :   ':'
        ;

PROP_TO
        :   (' ' | '\t')+ 'to' (' ' | '\t')+
        ;

PROP_EOL
        :   NL -> skip, popMode
        ;

mode DELIMITED_STRINGS;

DELIM_INTEGER
        :   INT
        ;

STRING_BETWEEN_COLONS
        :   ~('\n' | '\r' | ':')+
        ;

DELIM_COLON
        :   ':'
        ;

END_SKIP
        :   NL -> skip, popMode
        ;

mode FLAG_MODE;

FLAG
        :   FLAG_BODY
        ;

FLAG_OR
        :   ' '+ '|'* ' '*
        |   ' '* '|'+ ' '*
        ;

FLAG_EOL
        :   NL -> skip, popMode
        ;

mode CLASS_FREE_TEXT_MODE;

STRING
        :   ~('\n' | '\r')+
        ;

FREE_TEXT_EOL
        :   NL -> skip, popMode
        ;
