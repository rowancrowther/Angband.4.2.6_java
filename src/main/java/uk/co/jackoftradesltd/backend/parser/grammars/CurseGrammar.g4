parser grammar CurseGrammar;

options { tokenVocab = CurseLexer; }

import EffectBlock;

@header {
    import uk.co.jackoftradesltd.backend.parser.curse.CurseParseRecord;
    import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;

    import java.util.Map;
    import java.util.List;
    import java.util.LinkedHashMap;
    import java.util.ArrayList;
}

@members {
    // EffectParseRecord is a record, so "updating" the last effect means
    // swapping in a copy with one or more fields changed
    void replaceLast(List<EffectParseRecord> list, EffectParseRecord updated) {
        list.set(list.size() - 1, updated);
    }
}

name
        returns[String nameStr, int line]
        :   NAME FREE_TEXT { $nameStr = $FREE_TEXT.getText();
                          $line = $start.getLine(); }
        ;

curseType
        returns[String typeStr]
        :   TYPE_TAG FREE_TEXT { $typeStr = $FREE_TEXT.getText(); }
        ;

weight
        returns[String weightAdj]
        :   WEIGHT EFFECT_INTEGER { $weightAdj = $EFFECT_INTEGER.getText(); }
        ;

combat
        returns[String toh, String toa, String tod]
        :   COMBAT h=EFFECT_INTEGER COLON d=EFFECT_INTEGER COLON a=EFFECT_INTEGER {
                $toh = $h.getText();
                $tod = $d.getText();
                $toa = $a.getText();
            }
        ;

// EffectBlock imported, no need to define

flags
        returns[List<String> flagList]
        :   { $flagList = new ArrayList<>(); }
            FLAGS (FLAG_OR+
        |   f1=FLAG { $flagList.add($f1.getText()); })?
            (FLAG_OR+ (f2=FLAG { $flagList.add($f2.getText()); })?)*
        ;

values
        returns[Map<String, String> valueMap]
        :   { $valueMap = new LinkedHashMap<>(); }
            VALUES VALUE_FLAG_OR*
            (vf1=VALUE_FLAG vi1=VALUE_INT {
                $valueMap.put($vf1.getText(), $vi1.getText());
            })?
            (VALUE_OR VALUE_FLAG_OR* (vf2=VALUE_FLAG vi2=VALUE_INT {
                $valueMap.put($vf2.getText(), $vi2.getText());
            })?)*
        ;

msg
        returns[String msgStr]
        :   CURSE_MSG FREE_TEXT { $msgStr = $FREE_TEXT.getText(); }
        ;

desc
        returns[String description]
        :   DESC FREE_TEXT { $description = $FREE_TEXT.getText(); }
        ;

conflict
        returns[String conflictingCurses]
        :   CONFLICT FREE_TEXT { $conflictingCurses = $FREE_TEXT.getText(); }
        ;

conflictFlags
        returns[List<String> cFlags]
        :   { $cFlags = new ArrayList<>(); }
            CONFLICT_FLAGS (FLAG_OR+ 
        |   f1=FLAG { $cFlags.add($f1.getText()); })?
            (FLAG_OR+ (f2=FLAG { $cFlags.add($f2.getText()); })?)*
        ;

time
        returns[String timeStr]
        :   TIME DICE_SIMPLE_VALUE {
                $timeStr = $DICE_SIMPLE_VALUE.getText();
            }
        ;

curseRecord
        returns[CurseParseRecord record]
        @init {
            int blockLine = 0;
            String nameInit = "";
            String tohInit = "";
            String todInit = "";
            String toaInit = "";
            String msgInit = null;
            List<String> curseTypeInit = new ArrayList<>();
            List<EffectParseRecord> effects = new ArrayList<>();
            List<String> flagsListInit = new ArrayList<>();
            Map<String, String> valuesInit = new LinkedHashMap<>();
            List<String> descInit = new ArrayList<>();
            List<String> conflictInit = new ArrayList<>();
            List<String> cFlagsInit = new ArrayList<>();
            String weightAdjustmentInit = "";
            String timeInit = "";
        }
        @after {
            $record = new CurseParseRecord(nameInit, curseTypeInit, weightAdjustmentInit,
                        tohInit, todInit, toaInit, effects, flagsListInit, valuesInit,
                        msgInit, descInit, conflictInit, cFlagsInit, timeInit, blockLine);
        }
        :   name { nameInit = $name.nameStr;
                   blockLine = $name.line; }
        (   curseType { curseTypeInit.add($curseType.typeStr); }
        |   weight { weightAdjustmentInit = $weight.weightAdj; }
        |   combat { tohInit = $combat.toh;
                     todInit = $combat.tod;
                     toaInit = $combat.toa; }
        |   effectBlock { effects.add(new EffectParseRecord($effectBlock.typeInit,
                $effectBlock.subtypeWrapperInit, $effectBlock.radius, $effectBlock.other,
                $effectBlock.diceString, $effectBlock.yVal, $effectBlock.xVal,
                $effectBlock.expressionChars, $effectBlock.expressionBase,
                $effectBlock.expressionOperation,
                null, $effectBlock.start.getLine())); }
        |   effectYX {
                if (!effects.isEmpty()) {
                    EffectParseRecord last = effects.getLast();
                    EffectParseRecord updated = last.amendYX($effectYX.y, $effectYX.x);
                    replaceLast(effects, updated);
                }
            }
        |   dice {
                if (!effects.isEmpty()) {
                    EffectParseRecord last = effects.getLast();
                    String diceStr = $dice.diceString;
                    EffectParseRecord updated = last.amendExpression(diceStr,
                                                                     $dice.exprChar,
                                                                     $dice.baseName,
                                                                     $dice.operation);
                    replaceLast(effects, updated);
                }
            }
        |   expr {
                if (!effects.isEmpty() && !effects.getLast().diceString().isEmpty()) {
                    EffectParseRecord last = effects.getLast();
                    String lastDiceStr  = last.diceString();
                    String lastExprChar = last.expressionChars().isEmpty() 
                                        ? $expr.exprChar
                                        : last.expressionChars() + "^" + $expr.exprChar;
                    String lastExprBase = last.expressionBases().isEmpty() 
                                        ? $expr.baseName
                                        : last.expressionBases() + "^" + $expr.baseName;
                    String lastExprOp   = last.expressionOperations().isEmpty() 
                                        ? $expr.operation
                                        : last.expressionOperations() + "^" + $expr.operation;
                    EffectParseRecord updated = last.amendExpression(lastDiceStr,
                                                lastExprChar,
                                                lastExprBase,
                                                lastExprOp);
                    replaceLast(effects, updated);
                }
            }
        |   flags { flagsListInit.addAll($flags.flagList); }
        |   values { valuesInit.putAll($values.valueMap); }
        |   msg { 
                if (msgInit == null) 
                    msgInit = $msg.msgStr;
                else
                    msgInit = msgInit + $msg.msgStr; }
        |   desc { descInit.add($desc.description); }
        |   conflict { conflictInit.add($conflict.conflictingCurses); }
        |   conflictFlags { cFlagsInit.addAll($conflictFlags.cFlags); }
        |   time { timeInit = $time.timeStr; })*
        ;

file
        returns[List<CurseParseRecord> records]
        :   { $records = new ArrayList<>(); }
            (curseRecord { $records.add($curseRecord.record); })* EOF
        ;