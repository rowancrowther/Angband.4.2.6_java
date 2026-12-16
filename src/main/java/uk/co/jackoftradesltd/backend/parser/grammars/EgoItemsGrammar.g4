parser grammar EgoItemsGrammar;

options { tokenVocab = EgoItemsLexer; }

@header {
    import uk.co.jackoftradesltd.backend.parser.egoitem.EgoItemParseRecord;
    import uk.co.jackoftradesltd.backend.parser.egoitem.EgoItemParseRecord.ItemRef;
    import uk.co.jackoftradesltd.backend.parser.curse.FullCurseDataParseRecord;

    import java.util.Map;
    import java.util.List;
    import java.util.HashMap;
    import java.util.ArrayList;
}

name
        returns[String nameStr, int lineNo]
        :   NAME STRING { $nameStr = $STRING.getText();
                          $lineNo = $start.getLine(); }
        ;

info
        returns[String cost, String rating]
        :   INFO c=INTEGER COLON r=INTEGER {
                $cost = $c.getText();
                $rating = $r.getText();
            }
        ;

alloc
        returns[String common, String lower, String upper]
        :   ALLOC c=ALLOC_INT ALLOC_COLON l=ALLOC_UINT ALLOC_TO u=ALLOC_UINT {
                $common = $c.getText();
                $lower  = $l.getText();
                $upper  = $u.getText();
            }
        ;

combat
        returns[String toh, String tod, String toa]
        :   COMBAT h=COMBAT_DICE COMBAT_COLON d=COMBAT_DICE COMBAT_COLON a=COMBAT_DICE {
                $toh = $h.getText();
                $tod = $d.getText();
                $toa = $a.getText();
            }
        ;

minCombat
        returns[String minToh, String minTod, String minToa]
        :   MIN_COMBAT h=INTEGER COLON d=INTEGER COLON a=INTEGER {
                $minToh = $h.getText();
                $minTod = $d.getText();
                $minToa = $a.getText();
            }
        ;

type
        returns[String tVal]
        :   TYPE STRING { $tVal = $STRING.getText(); }
        ;

item
        returns[String tVal, String sVal]
        :   ITEM t=ITEM_STRING ITEM_COLON s=ITEM_STRING {
                $tVal = $t.getText();
                $sVal = $s.getText();
            }
        ;

flags
        returns[List<String> flagList]
        :   { $flagList = new ArrayList<>(); }
            FLAGS (FLAG_OR+
        |   f1=FLAG {
               $flagList.add($f1.getText().trim());
            })? 
           (FLAG_OR (f2=FLAG {
               $flagList.add($f2.getText().trim());
            })?)*
        ;

flagsOff
        returns[List<String> flagList]
        :   { $flagList = new ArrayList<>(); }
            FLAGS_OFF (FLAG_OR+
        |   f1=FLAG {
               $flagList.add($f1.getText().trim());
            })?
            (FLAG_OR (f2=FLAG {
               $flagList.add($f2.getText().trim());
            })?)*
        ;

values
        returns[Map<String, String> valueMap]
        :   { $valueMap = new HashMap<>(); }
            VALUES (VALUE_OR+
        |   l1=VALUE_FLAG VALUE_LBRACKET
            (   v1=(VALUE_DICE  | VALUE_INTEGER) VALUE_RBRACKET { $valueMap.put($l1.getText(), $v1.getText()); }
            |   VALUE_RBRACKET { $valueMap.put($l1.getText(), ""); }
            ))?
            (VALUE_OR+ (l2=VALUE_FLAG VALUE_LBRACKET 
            (   v2=(VALUE_DICE | VALUE_INTEGER) VALUE_RBRACKET { $valueMap.put($l2.getText(), $v2.getText()); }
            |   VALUE_RBRACKET { $valueMap.put($l2.getText(), ""); }))?)*
        ;

minValues
        returns[Map<String, String> valueMap]
        :   { $valueMap = new HashMap<>(); }
            MIN_VALUES (VALUE_OR+
        |   l1=VALUE_FLAG VALUE_LBRACKET 
            (   v1=(VALUE_DICE | VALUE_INTEGER) VALUE_RBRACKET {
                $valueMap.put($l1.getText(), $v1.getText()); }
            |   VALUE_RBRACKET {  $valueMap.put($l1.getText(), ""); }
            ))?
            (VALUE_OR+ (l2=VALUE_FLAG VALUE_LBRACKET 
            (   v2=(VALUE_DICE | VALUE_INTEGER) VALUE_RBRACKET {
                $valueMap.put($l2.getText(), $v2.getText()); }
            |   VALUE_RBRACKET { $valueMap.put($l2.getText(), ""); } ))?)*
        ;

act
        returns[String activation]
        :   ACT STRING { $activation = $STRING.getText(); }
        ;

time
        returns[String timeStr]
        :   TIME t=COMBAT_DICE { $timeStr = $t.getText(); }
        ;

brand
        returns[String brandStr]
        :   BRAND STRING { $brandStr = $STRING.getText(); }
        ;

slay
        returns[String slayStr]
        :   SLAY STRING { $slayStr = $STRING.getText(); }
        ;

curse
        returns[FullCurseDataParseRecord curseData]
        :   CURSE n=CURSE_NAME CURSE_COLON p=CURSE_NAME {
                String curseName = $n.getText();
                String cursePower = $p.getText();
                $curseData = new FullCurseDataParseRecord(curseName, cursePower, "0");
            }
        ;

desc
        returns[String descStr]
        :   DESC STRING { $descStr = $STRING.getText(); }
        ;

egoItem
        returns[EgoItemParseRecord record]
        @init {
            String nameInit = "";
            String costInit = "";
            String ratingInit = "";
            String commonInit = "";
            String lowerInit = "";
            String upperInit = "";
            String tohInit = "";
            String todInit = "";
            String toaInit = "";
            String minTohInit = "";
            String minTodInit = "";
            String minToaInit = "";
            List<EgoItemParseRecord.ItemRef> itemRefsInit = new ArrayList<>();
            List<String> flagsInit = new ArrayList<>();
            List<String> flagsOffInit = new ArrayList<>();
            Map<String, String> valuesInit = new HashMap<>();
            Map<String, String> minValuesInit = new HashMap<>();
            String actInit = "";
            String timeoutInit = "";
            List<String> brandsInit = new ArrayList<>();
            List<String> slaysInit = new ArrayList<>();
            List<FullCurseDataParseRecord> cursesInit = new ArrayList<>();
            String descInit = "";
            StringBuilder sb = new StringBuilder();
            int line = 0;
        }
        @after {
            descInit = sb.toString();
            $record = new EgoItemParseRecord(nameInit,
            costInit, ratingInit, commonInit, lowerInit, upperInit,
            tohInit, todInit, toaInit, minTohInit, minTodInit, minToaInit,
            itemRefsInit, flagsInit, flagsOffInit,
            valuesInit, minValuesInit, actInit, timeoutInit,
            brandsInit, slaysInit, cursesInit, descInit, line);
        }
        :   name { line = $name.lineNo;
                   nameInit = $name.nameStr; }
        (   info { costInit = $info.cost;
                   ratingInit = $info.rating; }
        |   alloc { commonInit = $alloc.common;
                    lowerInit = $alloc.lower;
                    upperInit = $alloc.upper; }
        |   combat { tohInit = $combat.toh;
                     todInit = $combat.tod;
                     toaInit = $combat.toa; }
        |   minCombat { minTohInit = $minCombat.minToh;
                        minTodInit = $minCombat.minTod;
                        minToaInit = $minCombat.minToa; }
        |   type { itemRefsInit.addFirst(new ItemRef($type.tVal, "")); }
        |   item { itemRefsInit.addFirst(new ItemRef($item.tVal, $item.sVal)); }
        |   flags { flagsInit.addAll($flags.flagList); }
        |   flagsOff { flagsOffInit.addAll($flagsOff.flagList); }
        |   values { valuesInit.putAll($values.valueMap); }
        |   minValues { minValuesInit.putAll($minValues.valueMap); }
        |   act { actInit = $act.activation; }
        |   time { timeoutInit = $time.timeStr; }
        |   brand { brandsInit.add($brand.brandStr); }
        |   slay { slaysInit.add($slay.slayStr); }
        |   curse { cursesInit.add($curse.curseData); }
        |   desc { sb.append($desc.descStr); })*
        ;

file
        returns[List<EgoItemParseRecord> items]
        @init {
            $items = new ArrayList<>();
        }
        :   ( egoItem { $items.add($egoItem.record); })* EOF
        ;
