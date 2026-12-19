// Parser for lib/gamedata/pit.txt (tokens from PitLexer). Each rule collects
// one directive's value(s) as raw text into a PitParseRecord; no validation or
// enum/registry resolution happens here - that is PitAssembler's job. See
// PitParseRecord for the field-by-field meaning of what these rules capture.
parser grammar PitGrammar;

options { tokenVocab = PitLexer; }

@header {
    import uk.co.jackoftradesltd.backend.parser.pit.PitParseRecord;

    import java.util.List;
    import java.util.ArrayList;
}

// "name:<text>" - opens a record. The source line is captured too so the
// assembler can attribute any error to the right line in the file.
name
        returns[String nameStr, int line]
        :   NAME STRING { $nameStr = $STRING.getText();
                          $line = $start.getLine(); }
        ;

// "room:<n>" - the room-type number (1, 2 or 3), kept as text.
room
        returns[String roomType]
        :   ROOM UINT { $roomType = $UINT.getText(); }
        ;

// "alloc:<rarity>:<level>" - both fields returned as text (ALLOC_COLON is the
// lexer's mid-value separator, distinct from the keyword-ending ':'). The
// level becomes the profile's average depth; C reads rarity first, then level.
alloc
        returns[String rarity, String averageLevel]
        :   ALLOC r=ALLOC_UINT
            ALLOC_COLON l=ALLOC_UINT
            { $rarity = $r.getText();
              $averageLevel = $l.getText(); }
        ;

// "obj-rarity:<n>".
objRarity
        returns[String objectRarity]
        :   OBJ_RARITY OBJ_RARITY_UINT { $objectRarity = $OBJ_RARITY_UINT.getText(); }
        ;

// "color:<code>" - the rest of the line: a colour-code character or a colour name,
// kept as text for the assembler to resolve.
colour
        returns[String colourChar]
        :   COLOUR COLOUR_LINE { $colourChar = $COLOUR_LINE.getText(); }
        ;

// "mon-base:<name>" - one allowed monster-base name (verbatim).
monBase
        returns[String monsterBase]
        :   MON_BASE STRING { $monsterBase = $STRING.getText(); }
        ;

// "flags-req:<FLAG> | ..." - the required race-flag codes on one line.
// @init allocates the list: ANTLR leaves a `returns` value null until assigned,
// so without this the first $flags.add(...) would NPE.
flagsReq
        returns[List<String> flags]
        @init {
            $flags = new ArrayList<>();
        }
        :   FLAGS_REQ (FLAG_OR+
        |   f1=FLAG { $flags.add($f1.getText()); })?
            (FLAG_OR (f2=FLAG { $flags.add($f2.getText()); })?)*
        ;

// "flags-ban:<FLAG> | ..." - the forbidden race-flag codes (same shapes).
flagsBan
        returns[List<String> flags]
        @init {
            $flags = new ArrayList<>();
        }
        :   FLAGS_BAN (FLAG_OR 
        |   f1=FLAG { $flags.add($f1.getText()); })?
            (FLAG_OR (f2=FLAG { $flags.add($f2.getText()); })?)*
        ;

// "innate-freq:<n>".
innateFreq
        returns[String innFreq]
        :   INNATE_FREQ f=PIT_INTEGER { $innFreq = $f.getText(); }
        ;

// "spell-req:<FLAG> | ..." - required spell-flag codes. @init for the same
// null-list reason as flagsReq; pitRecord accumulates across repeated lines.
spellReq
        returns[List<String> spells]
        @init {
            $spells = new ArrayList<>();
        }
        :   SPELL_REQ (FLAG_OR+
        |   s1=FLAG { $spells.add($s1.getText()); })?
            (FLAG_OR (s2=FLAG { $spells.add($s2.getText()); })?)*
        ;

// "spell-ban:<FLAG> | ..." - forbidden spell-flag codes.
spellBan
        returns[List<String> spells]
        @init {
            $spells = new ArrayList<>();
        }
        :   SPELL_BAN (FLAG_OR+
        |   s1=FLAG { $spells.add($s1.getText()); })?
            (FLAG_OR (s2=FLAG { $spells.add($s2.getText()); })?)*
        ;

// "mon-ban:<name>" - one forbidden monster name (verbatim).
monBan
        returns[String monName]
        :   MON_BAN STRING { $monName = $STRING.getText(); }
        ;

// One whole pit record: a name: line followed by its directives in any order.
// @init seeds every field to an empty/neutral default so a directive the record
// omits still has a well-formed value; the alternatives below overwrite the
// scalars (room:, alloc:, obj-rarity:, innate-freq: - a repeated line keeps the
// last, where C reads and validates both) and append to the lists (so repeated
// color:, mon-base:, mon-ban:, flags-req:, flags-ban:, spell-req: and spell-ban:
// lines all merge, in file order; PitAssembler reverses the colours, bases and
// banned monsters to match C's head-pushed chains).
// @after packs the accumulated values into the PitParseRecord in field order.
pitRecord
        returns[PitParseRecord pit]
        @init {
            String nameInit = "";
            String pitRoomTypeInit = "";
            String rarityInit = "";
            String depthInit = "";
            String objRarityInit = "";
            List<String> flags = new ArrayList<>();
            List<String> bannedFlags = new ArrayList<>();
            String innateFreqInit = "";
            List<String> spells = new ArrayList<>();
            List<String> bannedSpells = new ArrayList<>();
            List<String> colours = new ArrayList<>();
            List<String> monsterBases = new ArrayList<>();
            List<String> bannedMonsterRaces = new ArrayList<>();
            int line = 0;
        }
        @after {
            $pit = new PitParseRecord(nameInit, pitRoomTypeInit,
            rarityInit, depthInit, objRarityInit, flags,
            bannedFlags, innateFreqInit, spells, bannedSpells,
            colours, monsterBases, bannedMonsterRaces, line);
        }
        :   name { nameInit = $name.nameStr; line = $name.line; }
        (   room { pitRoomTypeInit = $room.roomType; }
        |   alloc { rarityInit = $alloc.rarity;
                    depthInit = $alloc.averageLevel; }
        |   objRarity { objRarityInit = $objRarity.objectRarity; }
        |   colour { colours.add($colour.colourChar); }
        |   monBase { monsterBases.add($monBase.monsterBase); }
        |   monBan { bannedMonsterRaces.add($monBan.monName); }
        |   flagsReq { flags.addAll($flagsReq.flags); }
        |   flagsBan { bannedFlags.addAll($flagsBan.flags); }
        |   innateFreq { innateFreqInit = $innateFreq.innFreq; }
        |   spellReq { spells.addAll($spellReq.spells); }
        |   spellBan { bannedSpells.addAll($spellBan.spells); })*
        ;

// The whole file: zero or more records, then EOF (which
// forces the parser to consume every record rather than stopping early).
file
        returns[List<PitParseRecord> pits]
        @init { $pits = new ArrayList<>(); }
        :   (pitRecord { $pits.add($pitRecord.pit); })* EOF
        ;
