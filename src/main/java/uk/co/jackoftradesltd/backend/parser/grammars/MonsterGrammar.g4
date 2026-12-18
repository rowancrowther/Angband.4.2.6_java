parser grammar MonsterGrammar;

options { tokenVocab = MonsterLexer; }

@header {
    import uk.co.jackoftradesltd.backend.parser.monster.MonsterParseRecord;
    import uk.co.jackoftradesltd.backend.parser.monster.MonsterParseRecord.*;
    import uk.co.jackoftradesltd.middle.monsters.MonsterSpellText.MonsterSpellMessageType;

    import java.util.List;
    import java.util.ArrayList;
    import java.util.Map;
    import java.util.HashMap;
}

name
        returns[String nameStr, int line]
        :   NAME STRING { $nameStr = $STRING.getText(); $line = $start.getLine(); }
        ;

plural
        returns[String pluralStr]
        :   PLURAL STRING { $pluralStr = $STRING.getText(); }
        ;

base
        returns[String baseStr]
        :   BASE STRING { $baseStr = $STRING.getText(); }
        ;

glyph
        returns[String glyphStr]
        :   GLYPH g=GLYPH_STRING (GLYPH_COLON (STRING)?)? 
            { $glyphStr = $g.getText(); }
        ;

colour
        returns[String colourStr]
        :   COLOUR COLOUR_LINE { $colourStr = $COLOUR_LINE.getText(); }
        ;

speed
        returns[String speedVal]
        :   SPEED INTEGER { $speedVal = $INTEGER.getText(); }
        ;

hitPoints
        returns[String hitPointsVal]
        :   HIT_POINTS INTEGER { $hitPointsVal = $INTEGER.getText(); }
        ;

light
        returns[String lightVal]
        :   LIGHT INTEGER { $lightVal = $INTEGER.getText(); }
        ;

hearing
        returns[String hearingVal]
        :   HEARING INTEGER { $hearingVal = $INTEGER.getText(); }
        ;

smell
        returns[String smellVal]
        :   SMELL INTEGER { $smellVal = $INTEGER.getText(); }
        ;

shape
        returns[String shapeStr]
        :   SHAPE STRING { $shapeStr = $STRING.getText(); }
        ;

colourCycle
        returns[String groupStr, String nameStr]
        :   COLOUR_CYCLE g=NOT_MSG_STRING NOT_MSG_COLON n=NOT_MSG_STRING {
            $groupStr = $g.getText(); $nameStr = $n.getText();
        };

armourClass
        returns[String armourClassVal]
        :   ARMOUR_CLASS INTEGER { $armourClassVal = $INTEGER.getText(); }
        ;

sleepiness
        returns[String sleepinessVal]
        :   SLEEPINESS INTEGER { $sleepinessVal = $INTEGER.getText(); }
        ;

depthLevel
        returns[String depthVal]
        :   DEPTH INTEGER { $depthVal = $INTEGER.getText(); }
        ;

rarity
        returns[String rarityVal]
        :   RARITY INTEGER { $rarityVal = $INTEGER.getText(); }
        ;

experience
        returns[String experienceVal]
        :   EXPERIENCE INTEGER { $experienceVal = $INTEGER.getText(); }
        ;

blow
        returns[String blowType, String blowSubType, String blowDice]
        :   BLOW t=BLOW_WORD { $blowType = $t.getText();
                               $blowSubType = "";
                               $blowDice = ""; }
            (BLOW_COLON s=BLOW_WORD { $blowSubType = $s.getText(); }
            (BLOW_COLON d=BLOW_DICESTRING { $blowDice = $d.getText(); })?)?
        ;

flags
        returns[List<String> flagsList]
        @init {
            $flagsList = new ArrayList<>();
        }
        :   FLAGS (FLAG_OR+
        |   f1=FLAG { $flagsList.add($f1.getText()); })?
            (FLAG_OR (f2=FLAG { $flagsList.add($f2.getText()); })?)*
        ;

flagsOff
        returns[List<String> flagsList]
        @init {
            $flagsList = new ArrayList<>();
        }
        :   FLAGS_OFF (FLAG_OR+
        |   f1=FLAG { $flagsList.add($f1.getText()); })?
            (FLAG_OR (f2=FLAG { $flagsList.add($f2.getText()); })?)*
        ;

innateFreq
        returns[String innateFreqVal]
        :   INNATE_FREQ INTEGER { $innateFreqVal = $INTEGER.getText(); }
        ;

spellFreq
        returns[String spellFreqVal]
        :   SPELL_FREQ INTEGER { $spellFreqVal = $INTEGER.getText(); }
        ;

spellPower
        returns[String spellPowerVal]
        :   SPELL_POWER MON_UINT { $spellPowerVal = $MON_UINT.getText(); }
        ;

spells
        returns[List<String> spellList]
        @init {
            $spellList = new ArrayList<>();
        }
        :   SPELLS (FLAG_OR+
        |   s1=FLAG { $spellList.add($s1.getText()); })?
            (FLAG_OR (s2=FLAG { $spellList.add($s2.getText()); })?)*
        ;

messageVis
        returns[String spell, String line]
        @init {
            $line = null;
        }
        :   MESSAGE_VIS s=DELIMITED_STRING { $spell = $s.getText(); }
            (COLON (l=SECOND_DELIMITED_STRING { $line = $l.getText(); })?)?
        ;

messageInvis
        returns[String spell, String line]
        @init {
            $line = null;
        }
        :   MESSAGE_INVIS s=DELIMITED_STRING { $spell = $s.getText(); }
            (COLON (l=SECOND_DELIMITED_STRING { $line = $l.getText(); })?)?
        ;

messageMiss
        returns[String spell, String line]
        @init {
            $line = null;
        }
        :   MESSAGE_MISS s=DELIMITED_STRING { $spell = $s.getText(); }
            (COLON (l=SECOND_DELIMITED_STRING { $line = $l.getText(); })?)?
        ;

desc
        returns[String line]
        :   DESC STRING { $line = $STRING.getText(); }
        ;

drop
        returns[String typeStr, String nameStr, String chanceVal, String min, String max]
        :   DROP t=DROP_TYPE_STRING s=DROP_NAME_STRING 
            c=DROP_UINT n=DROP_UINT 
            x=DROP_UINT {
                $typeStr   = $t.getText();
                $nameStr   = $s.getText();
                $chanceVal = $c.getText();
                $min       = $n.getText();
                $max       = $x.getText();
            }
        ;

dropBase
        returns[String typeStr, String chanceVal, String min, String max]
        :   DROP_BASE t=DROP_NAME_STRING 
            c=DROP_UINT n=DROP_UINT x=DROP_UINT {
                $typeStr   = $t.getText();
                $chanceVal = $c.getText();
                $min       = $n.getText();
                $max       = $x.getText();
            }
        ;

mimic
        returns[String tVal, String sVal]
        :   MIMIC t=NOT_MSG_STRING NOT_MSG_COLON s=NOT_MSG_STRING {
            $tVal = $t.getText();
            $sVal = $s.getText(); }
        ;

friends
        returns[String chance, String number, String nameStr, String role]
        @init {
            $chance = "";
            $number = "";
            $nameStr = "";
            $role = "";
        }
        :   FRIENDS c=FRIEND_UINT FRIEND_COLON v=FRIEND_DICE FRIEND_COLON
            n=FRIEND_NAME { $chance  = $c.getText();
                            $number  = $v.getText();
                            $nameStr = $n.getText(); }
            (FRIEND_COLON r=FRIEND_NAME { $role = $r.getText(); })?
        ;

friendsBase
        returns[String chance, String number, String nameStr, String role]
        @init {
            $chance = "";
            $number = "";
            $nameStr = "";
            $role = "";
        }
        :   FRIENDS_BASE c=FRIEND_UINT FRIEND_COLON v=FRIEND_DICE FRIEND_COLON
            n=FRIEND_NAME { $chance  = $c.getText();
                            $number  = $v.getText();
                            $nameStr = $n.getText(); }
            (FRIEND_COLON r=FRIEND_NAME { $role = $r.getText(); })?
        ;

monster
        returns[MonsterParseRecord monsterRecord]
        @init {
            String nameInit = "";
            String pluralInit = null;
            String baseInit = "";
            String glyphInit = "";
            String colourInit = "";
            String speedInit = "";
            String hitPointsInit = "";
            String lightInit = "";
            String hearingInit = "";
            String smellInit = "";
            List<String> shapeInit = new ArrayList<>();
            String colourCycleGroupInit = "";
            String colourCycleNameInit = "";
            String armourClassInit = "";
            String sleepinessInit = "";
            String depthInit = "";
            String rarityInit = "";
            String experienceInit = "";
            List<MonsterBlowParseRecord> blowsList = new ArrayList<>();
            List<String> flagsList = new ArrayList<>();
            List<String> flagsOffList = new ArrayList<>();
            String innateFreqInit = "";
            String spellFreqInit = "";
            String spellPowerInit = "";
            List<String> spellsList = new ArrayList<>();
            List<SpellMessageParseRecord> messagesInit = new ArrayList<>();
            StringBuilder descSB = new StringBuilder();
            List<MonsterDropParseRecord> dropsList = new ArrayList<>();
            List<MonsterMimicParseRecord> mimics = new ArrayList();
            List<MonsterFriendsParseRecord> friendsList = new ArrayList<>();
            List<MonsterFriendsParseRecord> friendsBaseList = new ArrayList<>();
            boolean spellPowerFromSpellLine = false;
            int line = 0;
        }
        @after {
            $monsterRecord = new MonsterParseRecord(nameInit, pluralInit, baseInit,
                glyphInit, colourInit, speedInit, hitPointsInit, lightInit, hearingInit,
                smellInit, shapeInit, colourCycleGroupInit, colourCycleNameInit,
                armourClassInit, sleepinessInit, depthInit, spellPowerFromSpellLine, rarityInit, experienceInit,
                blowsList, flagsList, flagsOffList, innateFreqInit, spellFreqInit,
                spellPowerInit, spellsList, messagesInit,
                descSB.toString(), dropsList, mimics, friendsList,
                friendsBaseList, line);
        }
        :   name { nameInit = $name.nameStr; line = $start.getLine(); }
        (   plural { pluralInit = $plural.pluralStr; }
        |   base { baseInit = $base.baseStr; }
        |   glyph { glyphInit = $glyph.glyphStr; }
        |   colour { colourInit = $colour.colourStr; }
        |   speed { speedInit = $speed.speedVal; }
        |   hitPoints { hitPointsInit = $hitPoints.hitPointsVal; }
        |   light { lightInit = $light.lightVal; }
        |   hearing { hearingInit = $hearing.hearingVal; }
        |   smell { smellInit = $smell.smellVal; }
        |   shape { shapeInit.addFirst($shape.shapeStr); }
        |   colourCycle { colourCycleGroupInit = $colourCycle.groupStr;
                          colourCycleNameInit = $colourCycle.nameStr; }
        |   armourClass { armourClassInit = $armourClass.armourClassVal; }
        |   sleepiness { sleepinessInit = $sleepiness.sleepinessVal; }
        |   depthLevel { depthInit = $depthLevel.depthVal; 
                         spellPowerInit = $depthLevel.depthVal;
                         spellPowerFromSpellLine = false; }
        |   rarity { rarityInit = $rarity.rarityVal; }
        |   experience { experienceInit = $experience.experienceVal; }
        |   blow { blowsList.add(new MonsterParseRecord.MonsterBlowParseRecord($blow.blowType,
                $blow.blowSubType, $blow.blowDice)); }
        |   flags { flagsList.addAll($flags.flagsList); }
        |   flagsOff { flagsOffList.addAll($flagsOff.flagsList); }
        |   innateFreq { innateFreqInit = $innateFreq.innateFreqVal; }
        |   spellFreq { spellFreqInit = $spellFreq.spellFreqVal; }
        |   spellPower { spellPowerInit = $spellPower.spellPowerVal; 
                         spellPowerFromSpellLine = true; }
        |   spells { spellsList.addAll($spells.spellList); }
        |   messageVis { messagesInit.addFirst(new SpellMessageParseRecord(MonsterSpellMessageType.VIS, $messageVis.spell, $messageVis.line)); }
        |   messageInvis { messagesInit.addFirst(new SpellMessageParseRecord(MonsterSpellMessageType.INVIS, $messageInvis.spell, $messageInvis.line)); }
        |   messageMiss { messagesInit.addFirst(new SpellMessageParseRecord(MonsterSpellMessageType.MISS, $messageMiss.spell, $messageMiss.line)); }
        |   desc { descSB.append($desc.line); }
        |   drop { dropsList.addFirst(new MonsterDropParseRecord($drop.typeStr,
                $drop.nameStr, $drop.chanceVal, $drop.min, $drop.max)); }
        |   dropBase  { dropsList.addFirst(new MonsterDropParseRecord($dropBase.typeStr, "",
                $dropBase.chanceVal, $dropBase.min, $dropBase.max)); }
        |   mimic { mimics.addFirst(new MonsterMimicParseRecord($mimic.tVal, $mimic.sVal)); }
        |   friends { friendsList.addFirst(new MonsterFriendsParseRecord($friends.chance,
                $friends.number, $friends.nameStr, $friends.role)); }
        |   friendsBase { friendsBaseList.addFirst(new MonsterFriendsParseRecord($friendsBase.chance,
                $friendsBase.number, $friendsBase.nameStr, $friendsBase.role)); }
        )*;

file
        returns[List<MonsterParseRecord> monsters]
        @init {
            $monsters = new ArrayList<>();
        }
        :   (monster { $monsters.add($monster.monsterRecord); })* EOF
        ;