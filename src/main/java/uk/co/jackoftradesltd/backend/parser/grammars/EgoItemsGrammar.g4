parser grammar EgoItemsGrammar;

options { tokenVocab = EgoItemsLexer; }

@header {
    import uk.co.jackoftradesltd.backend.parser.grammars.Directive;
    import uk.co.jackoftradesltd.backend.parser.egoitem.EgoItemParseRecord;

    import java.util.List;
    import java.util.ArrayList;
}

name
        returns[Directive directive]
        :   NAME v=STRING {
                String value = $v.getText();
                List<String> values = new ArrayList<>();
                values.add(value);
                $directive = new Directive("name", values, $start.getLine());
            }
        ;

info
        returns[Directive directive]
        :   INFO c=INTEGER COLON r=INTEGER {
                String cost = $c.getText();
                String rating = $r.getText();
                List<String> values = new ArrayList<>();
                values.add(cost);
                values.add(rating);
                $directive = new Directive("info", values, $start.getLine());
            }
        ;

alloc
        returns[Directive directive]
        :   ALLOC c=ALLOC_INT ALLOC_COLON l=ALLOC_UINT ALLOC_TO u=ALLOC_UINT {
                String common = $c.getText();
                String lower  = $l.getText();
                String upper  = $u.getText();
                List<String> values = new ArrayList<>();
                values.add(common);
                values.add(lower);
                values.add(upper);
                $directive = new Directive("alloc", values, $start.getLine());
            }
        ;

combat
        returns[Directive directive]
        :   COMBAT h=COMBAT_DICE COMBAT_COLON d=COMBAT_DICE COMBAT_COLON a=COMBAT_DICE {
                String toh = $h.getText();
                String tod = $d.getText();
                String toa = $a.getText();
                List<String> values = new ArrayList<>();
                values.add(toh);
                values.add(tod);
                values.add(toa);
                $directive = new Directive("combat", values, $start.getLine());
            }
        ;

minCombat
        returns[Directive directive]
        :   MIN_COMBAT h=INTEGER COLON d=INTEGER COLON a=INTEGER {
                String toh = $h.getText();
                String tod = $d.getText();
                String toa = $a.getText();
                List<String> values = new ArrayList<>();
                values.add(toh);
                values.add(tod);
                values.add(toa);
                $directive = new Directive("min-combat", values, $start.getLine());
            }
        ;

type
        returns[Directive directive]
        :   TYPE STRING {
                String tVal = $STRING.getText();
                List<String> values = new ArrayList<>();
                values.add(tVal);
                $directive = new Directive("type", values, $start.getLine()); 
            }
        ;

item
        returns[Directive directive]
        :   ITEM t=ITEM_STRING ITEM_COLON s=ITEM_STRING {
                String tVal = $t.getText();
                String sVal = $s.getText();
                List<String> values = new ArrayList<>();
                values.add(tVal);
                values.add(sVal);
                $directive = new Directive("item", values, $start.getLine());
            }
        ;

flags
        returns[Directive directive]
        @init {
            List<String> flagList = new ArrayList<>();
        }
        :   FLAGS (FLAG_OR+
        |   f1=FLAG {
               flagList.add($f1.getText().trim());
            })? 
           (FLAG_OR (f2=FLAG {
               flagList.add($f2.getText().trim());
            })?)*
            {
                $directive = new Directive("flags", flagList, $start.getLine());
            }
        ;

flagsOff
        returns[Directive directive]
        @init {
            List<String> flagList = new ArrayList<>();
        }
        :   FLAGS_OFF (FLAG_OR+
        |   f1=FLAG {
               flagList.add($f1.getText().trim());
            })?
            (FLAG_OR (f2=FLAG {
               flagList.add($f2.getText().trim());
            })?)*
            {
                $directive = new Directive("flags-off", flagList, $start.getLine());
            }
        ;

values
        returns[Directive directive]
        @init {
            List<String> values = new ArrayList<>();
        }
        :   VALUES (VALUE_OR+
        |   l1=VALUE_FLAG VALUE_LBRACKET
            (   v1=(VALUE_DICE  | VALUE_INTEGER) VALUE_RBRACKET { 
                    values.add($l1.getText());
                    values.add($v1.getText()); 
                }
            |   VALUE_RBRACKET { 
                    values.add($l1.getText());
                    values.add("");
                }
            ))?
            (VALUE_OR+ (l2=VALUE_FLAG VALUE_LBRACKET 
            (   v2=(VALUE_DICE | VALUE_INTEGER) VALUE_RBRACKET { 
                    values.add($l2.getText());
                    values.add($v2.getText()); 
                }
            |   VALUE_RBRACKET {
                    values.add($l2.getText());
                    values.add("");
                }
            ))?)*
                { $directive = new Directive("values", values, $start.getLine()); }
        ;

minValues
        returns[Directive directive]
        @init {
            List<String> values = new ArrayList<>();
        }
        :   MIN_VALUES (VALUE_OR+
        |   l1=VALUE_FLAG VALUE_LBRACKET 
            (   v1=(VALUE_DICE | VALUE_INTEGER) VALUE_RBRACKET {
                    values.add($l1.getText());
                    values.add($v1.getText()); 
                }
            |   VALUE_RBRACKET {
                    values.add($l1.getText());
                    values.add("");
                }
            ))?
            (VALUE_OR+ (l2=VALUE_FLAG VALUE_LBRACKET 
            (   v2=(VALUE_DICE | VALUE_INTEGER) VALUE_RBRACKET {
                    values.add($l2.getText());
                    values.add($v2.getText()); 
                }
            |   VALUE_RBRACKET {
                    values.add($l2.getText());
                    values.add(""); 
                }
            ))?)*
                { $directive = new Directive("min-values", values, $start.getLine()); }
        ;

act
        returns[Directive directive]
        :   ACT STRING {
                String activation = $STRING.getText();
                List<String> values = new ArrayList<>();
                values.add(activation);
                $directive = new Directive("act", values, $start.getLine()); 
            }
        ;

time
        returns[Directive directive]
        :   TIME t=COMBAT_DICE {
                String timeStr = $t.getText();
                List<String> values = new ArrayList<>();
                values.add(timeStr);
                $directive = new Directive("time", values, $start.getLine()); 
            }
        ;

brand
        returns[Directive directive]
        :   BRAND STRING { 
                String brandStr = $STRING.getText();
                List<String> values = new ArrayList<>();
                values.add(brandStr);
                $directive = new Directive("brand", values, $start.getLine()); 
            }
        ;

slay
        returns[Directive directive]
        :   SLAY STRING {
                String slayStr = $STRING.getText();
                List<String> values = new ArrayList<>();
                values.add(slayStr);
                $directive = new Directive("slay", values, $start.getLine()); 
            }
        ;

curse
        returns[Directive directive]
        :   CURSE n=CURSE_NAME CURSE_COLON p=CURSE_NAME {
                String curseName = $n.getText();
                String cursePower = $p.getText();
                List<String> values = new ArrayList<>();
                values.add(curseName);
                values.add(cursePower);
                $directive = new Directive("curse", values, $start.getLine());
            }
        ;

desc
        returns[Directive directive]
        :   DESC STRING { 
                List<String> values = new ArrayList<>();
                values.add($STRING.getText());
                $directive = new Directive("desc", values, $start.getLine());
            }
        ;

egoItem
        returns[EgoItemParseRecord record]
        @init {
            List<Directive> directives = new ArrayList<>();
        }
        @after {
            $record = new EgoItemParseRecord(directives);
        }
        :   name        { directives.add($name.directive); }
        (   info        { directives.add($info.directive); }
        |   alloc       { directives.add($alloc.directive); }
        |   combat      { directives.add($combat.directive); }
        |   minCombat   { directives.add($minCombat.directive); }
        |   type        { directives.add($type.directive); }
        |   item        { directives.add($item.directive); }
        |   flags       { directives.add($flags.directive); }
        |   flagsOff    { directives.add($flagsOff.directive); }
        |   values      { directives.add($values.directive); }
        |   minValues   { directives.add($minValues.directive); }
        |   act         { directives.add($act.directive); }
        |   time        { directives.add($time.directive); }
        |   brand       { directives.add($brand.directive); }
        |   slay        { directives.add($slay.directive); }
        |   curse       { directives.add($curse.directive); }
        |   desc        { directives.add($desc.directive); })*
        ;

file
        returns[List<EgoItemParseRecord> items]
        @init {
            $items = new ArrayList<>();
        }
        :   ( egoItem { $items.add($egoItem.record); })* EOF
        ;
